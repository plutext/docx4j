/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.

    docx4j is licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.
    You may obtain a copy of the License at

        http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.

 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.docx4j.Docx4J;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.junit.Test;

/**
 * Word's defaults where a package states none (CR-085), in the PDF: the main forms of the Word rounds word-defaults
 * and word-defaults-2 (absent, per element, present but empty, the controls), against what Word 365 drew of the same
 * probes, on Windows and on the Mac (CR-085 §1; the numbers here are Word for Windows', read by
 * {@code docx4j-layout-fidelity/tools/read_word_defaults.py}).
 *
 * <p>The size and the spacing after a paragraph don't depend on the face, and are held to 0.3 pt of Word's wherever
 * the test runs.  The line pitch does (Word's "auto" is a multiple of the face's own line height): where the PDF is
 * set in Word's face (Aptos, Times New Roman) or a stand-in seen to give its pitch (Carlito, Tinos: 16.97 and 11.50
 * against Word's 16.96 and 11.54), the pitch is held to 0.3 pt of Word's; on a machine with neither it is held to the
 * ratio alone, 278/240 of the same text set single, which is the rule's part of it.</p>
 */
public class WordDefaultsPdfTest {

	/** What Word drew: the size, the long paragraph's line pitch, the space after it past one line's pitch */
	private static final class Word {
		final String face;
		final double size, pitch, after;
		Word(String face, double size, double pitch, double after) {
			this.face = face;
			this.size = size;
			this.pitch = pitch;
			this.after = after;
		}
	}

	private static final Word WORDS_DEFAULTS = new Word("Aptos", 12.0, 16.96, 8.02);
	/** the standard's: Word draws 10 pt as 10.08 */
	private static final Word STANDARD = new Word("TimesNewRoman", 10.08, 11.54, -0.26);
	private static final Word STANDARD_RUN_WORDS_PARAGRAPH = new Word("TimesNewRoman", 10.08, 13.32, 7.8);
	private static final Word WORDS_RUN_STANDARD_PARAGRAPH = new Word("Aptos", 12.0, 14.65, -0.01);

	private static final Map<String, Word> FORMS = new java.util.LinkedHashMap<String, Word>();
	static {
		// absent: no styles part (with a theme, and with none), a styles part without w:docDefaults
		FORMS.put("wdd01-nostyles", WORDS_DEFAULTS);
		FORMS.put("wdd03-nostyles-notheme", WORDS_DEFAULTS);
		FORMS.put("wdd07-nodefaults", WORDS_DEFAULTS);
		FORMS.put("wdd32-nostyles-hf", WORDS_DEFAULTS);
		// per element
		FORMS.put("wdd22-rpr-only", STANDARD_RUN_WORDS_PARAGRAPH);
		FORMS.put("wdd23-ppr-only", WORDS_RUN_STANDARD_PARAGRAPH);
		// present but empty, and childless
		FORMS.put("wdd13-empty-rpr-ppr", STANDARD);
		FORMS.put("wdd24-childless-both", STANDARD);
		// a default table style named Normal Table, stating nothing
		FORMS.put("wdd35-tablenormal-bare", WORDS_DEFAULTS);
		// a Normal style's spacing over Word's run defaults
		FORMS.put("wdd29-normal-spacing", WORDS_RUN_STANDARD_PARAGRAPH);
		// the controls: Word 365's defaults stated, the standard's stated
		FORMS.put("wdd15-word365", new Word("Aptos", 12.0, 16.97, 7.99));
		FORMS.put("wdd16-standard", STANDARD);
	}

	private static final double TOLERANCE = 0.3;

	/** One line of the PDF's first page */
	private static final class Line {
		final StringBuilder text = new StringBuilder();
		final double baseline;
		String face;
		double size;
		double x;
		Line(double baseline) {
			this.baseline = baseline;
		}
	}

	private static final class Measured {
		String face;
		double size, pitch, after;
		Line header;
		Line firstCell;
		@Override
		public String toString() {
			return face + " " + size + ", pitch " + pitch + ", after " + after;
		}
	}

	private static WordprocessingMLPackage load(String file) throws Exception {
		return WordprocessingMLPackage.load(new File(WordDefaultsPdfTest.class.getClassLoader()
				.getResource("word-defaults/" + file + ".docx").toURI()));
	}

	private static String parts(WordprocessingMLPackage pkg) {
		TreeSet<String> names = new TreeSet<String>();
		for (PartName n : pkg.getParts().getParts().keySet()) names.add(n.getName());
		return names.toString();
	}

	private static byte[] pdf(WordprocessingMLPackage pkg) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toPDF(pkg, out);
		return out.toByteArray();
	}

	private static List<Line> lines(byte[] pdf) throws Exception {
		final List<Line> lines = new ArrayList<Line>();
		try (PDDocument doc = Loader.loadPDF(pdf)) {
			PDFTextStripper stripper = new PDFTextStripper() {
				@Override
				protected void writeString(String text, List<TextPosition> positions) throws IOException {
					for (TextPosition tp : positions) {
						Line line = null;
						for (Line l : lines) {
							if (Math.abs(l.baseline - tp.getYDirAdj()) < 0.05) line = l;
						}
						if (line == null) {
							line = new Line(tp.getYDirAdj());
							line.face = tp.getFont().getName().replaceFirst("^[A-Z]{6}\\+", "");
							line.size = tp.getFontSizeInPt();
							line.x = tp.getXDirAdj();
							lines.add(line);
						}
						line.text.append(tp.getUnicode());
					}
				}
			};
			stripper.setStartPage(1);
			stripper.setEndPage(1);
			stripper.getText(doc);
		}
		lines.sort((a, b) -> Double.compare(a.baseline, b.baseline));
		return lines;
	}

	private static Line starting(List<Line> lines, String start) {
		for (Line l : lines) {
			if (l.text.toString().trim().startsWith(start)) return l;
		}
		return null;
	}

	/** As read_word_defaults.py measures Word's PDF */
	private static Measured measure(String file, byte[] pdf) throws Exception {
		List<Line> lines = lines(pdf);
		Line shortParagraph = starting(lines, "A short paragraph");
		Line afterLong = starting(lines, "The paragraph after the long one");
		assertNotNull(file + ": the short paragraph", shortParagraph);
		assertNotNull(file + ": the paragraph after the long one", afterLong);
		List<Line> longLines = new ArrayList<Line>();
		for (Line l : lines) {
			if (l.baseline > shortParagraph.baseline && l.baseline < afterLong.baseline) longLines.add(l);
		}
		assertTrue(file + ": the long paragraph has " + longLines.size() + " lines", longLines.size() >= 2);
		Measured m = new Measured();
		m.face = shortParagraph.face;
		m.size = shortParagraph.size;
		m.pitch = (longLines.get(longLines.size() - 1).baseline - longLines.get(0).baseline) / (longLines.size() - 1);
		m.after = afterLong.baseline - longLines.get(longLines.size() - 1).baseline - m.pitch;
		m.header = starting(lines, "Header:");
		m.firstCell = starting(lines, "First cell");
		return m;
	}

	/** Whether the PDF's face is Word's, or one this test has seen docx4j give Word's line pitch in its place
	 *  (Carlito or Akasia for Aptos; Tinos or Liberation Serif for Times New Roman) */
	private static boolean isWordsFace(String pdfFace, String wordFace) {
		if (pdfFace == null) return false;
		String face = pdfFace.replace(" ", "").replace("-Regular", "").replace("PSMT", "").replace("MT", "").toLowerCase();
		if (wordFace.equals("Aptos")) return face.equals("aptos") || face.equals("akasia") || face.equals("carlito");
		return face.equals("timesnewroman") || face.equals("tinos") || face.equals("liberationserif");
	}

	@Test
	public void theMainFormsAsWordDrawsThem() throws Exception {
		Map<String, Measured> measured = new HashMap<String, Measured>();
		for (Map.Entry<String, Word> form : FORMS.entrySet()) {
			String file = form.getKey();
			Word word = form.getValue();
			WordprocessingMLPackage pkg = load(file);
			String before = parts(pkg);
			boolean stylesPart = pkg.getMainDocumentPart().getStyleDefinitionsPart() != null;

			Measured m = measure(file, pdf(pkg));
			measured.put(file, m);
			System.out.println("WordDefaultsPdfTest " + file + ": " + m + ", cell x " + (m.firstCell == null ? null : m.firstCell.x) + "; Word " + word.face + " " + word.size + ", pitch " + word.pitch + ", after " + word.after);

			assertEquals(file + " size (" + m + ")", word.size, m.size, TOLERANCE);
			assertEquals(file + " space after the long paragraph (" + m + ")", word.after, m.after, TOLERANCE);
			if (isWordsFace(m.face, word.face)) {
				assertEquals(file + " line pitch in " + m.face + " (" + m + ")", word.pitch, m.pitch, TOLERANCE);
			}

			// D3 (c), REQ-204: the render adds nothing to the package, a styles part least of all
			assertEquals(file + ": the PDF render changed the package's parts", before, parts(pkg));
			if (!stylesPart) {
				assertNull(file + ": the PDF render added a styles part", pkg.getMainDocumentPart().getStyleDefinitionsPart());
			}
		}

		// The pitch, whatever the face: Word's lines (278) are 278/240 of the same text set single (240)
		double ratio = 278d / 240d;
		assertEquals("Word's run defaults: no styles part against a Normal style stating single lines", ratio,
				measured.get("wdd01-nostyles").pitch / measured.get("wdd29-normal-spacing").pitch, 0.012);
		assertEquals("the standard's run defaults: no w:pPrDefault against the standard's stated", ratio,
				measured.get("wdd22-rpr-only").pitch / measured.get("wdd16-standard").pitch, 0.012);

		// each absent form is drawn as the control which states Word's defaults
		Measured control = measured.get("wdd15-word365");
		for (String file : new String[] { "wdd01-nostyles", "wdd07-nodefaults", "wdd32-nostyles-hf" }) {
			Measured m = measured.get(file);
			assertEquals(file + " face, as the control", control.face, m.face);
			assertEquals(file + " pitch, as the control", control.pitch, m.pitch, 0.05);
			assertEquals(file + " after, as the control", control.after, m.after, 0.05);
		}
		// .. and present but empty as the control which states the standard's
		control = measured.get("wdd16-standard");
		for (String file : new String[] { "wdd13-empty-rpr-ppr", "wdd24-childless-both" }) {
			Measured m = measured.get(file);
			assertEquals(file + " face, as the control", control.face, m.face);
			assertEquals(file + " pitch, as the control", control.pitch, m.pitch, 0.05);
			assertEquals(file + " after, as the control", control.after, m.after, 0.05);
		}

		// A cell's text, where neither the table nor the cell gives a margin: 10 twips and half the 0.5 pt border
		// inside the table's edge where the package has no table style (Word 72.74), the built-in Normal Table's
		// 108 twips where a style of that name is the default (Word 77.78)
		for (String file : new String[] { "wdd01-nostyles", "wdd03-nostyles-notheme", "wdd07-nodefaults", "wdd15-word365",
				"wdd16-standard", "wdd22-rpr-only" }) {
			assertNotNull(file + ": the first cell", measured.get(file).firstCell);
			assertEquals(file + ": the first cell's text, x", 72.74, measured.get(file).firstCell.x, TOLERANCE);
		}
		assertEquals("wdd35: the first cell's text, x", 77.78, measured.get("wdd35-tablenormal-bare").firstCell.x, TOLERANCE);

		// the header takes the same defaults as the body (wdd32: no styles part)
		Measured hf = measured.get("wdd32-nostyles-hf");
		assertNotNull("wdd32's header", hf.header);
		assertEquals("wdd32 header face", hf.face, hf.header.face);
		assertEquals("wdd32 header size", 12.0, hf.header.size, TOLERANCE);
	}
}
