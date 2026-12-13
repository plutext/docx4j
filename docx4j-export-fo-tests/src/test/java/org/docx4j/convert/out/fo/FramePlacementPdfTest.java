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
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.docx4j.Docx4J;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * Text frames ({@code w:framePr}) aligned to the foot of the page or of the margin, and a frame of text in a
 * footer, as Word 365 for Windows drew the probes of the round tier2 (t2f01 to t2f05,
 * {@code docx4j-layout-fidelity/tools/word_tier2_probes.py}; 2026-12-13; Word for Mac within 0.25 pt).  A4, 72 pt
 * margins; Normal is Aptos 12 pt at 1.16 lines with 8 pt after.
 * <ul>
 * <li>{@code w:yAlign="bottom"} with no {@code w:vAnchor} sets the frame at the foot of the margin, its last
 *   paragraph's space after counted, in the body (t2f01), in a footer (t2f02) and with empty paragraphs first
 *   (t2f05); the body's paragraphs follow one another as if it were not there.</li>
 * <li>A footer's text-anchored frame with no width is set on the next paragraph's line, at its {@code w:xAlign}
 *   (t2f03).</li>
 * <li>{@code w:vAnchor="page" w:yAlign="bottom"} sets the frame at the page's foot, and a frame with no width and
 *   {@code w:xAlign="center"} centres its text between the margins (t2f04).</li>
 * </ul>
 * The constants are Word's baselines and x positions, in points from the page's top left.  A baseline is held within
 * 0.35 pt; a line's start, middle or end (whichever the frame fixes: the faces differ between machines, and with them
 * a line's width) within 0.5 pt.  Both exporters.
 */
public class FramePlacementPdfTest {

	private static final double TOLERANCE = 0.35, X_TOLERANCE = 0.5;

	private static final int START = 0, MIDDLE = 1, END = 2;

	/** Word's lines: { the line's first words, its baseline, which x is fixed, that x } */
	private static Object[] line(String text, double baseline, int which, double x) {
		return new Object[] { text, baseline, which, x };
	}

	/** { probe, Word's lines } */
	private static final Object[][] PROBES = {
		{ "t2f01-frame-bench-body", new Object[][] {
			line("Body text before the frame.", 125.33, START, 72.02),
			line("Body text after the frame.", 150.29, START, 72.02),
			line("Framed text at the", 739.42, START, 448.73),
			line("foot.", 756.46, START, 448.73) } },
		{ "t2f02-frame-bench-footer", new Object[][] {
			line("Body text.", 108.26, START, 72.02),
			line("Footer: framed.", 756.46, START, 448.73),
			line("Footer: plain second paragraph.", 792.96, START, 72.02) } },
		// Word's frame text starts at 418.01 and ends on the right margin, 523.3
		{ "t2f03-frame-right-footer", new Object[][] {
			line("Footer: plain second paragraph.", 792.96, START, 72.02),
			line("Footer: framed right.", 792.96, END, 523.3) } },
		// Word's text starts at 211.99, centred between the margins on 297.64
		{ "t2f04-frame-centre-page", new Object[][] {
			line("Body text.", 108.26, START, 72.02),
			line("Body text after.", 133.25, START, 72.02),
			line("Framed, centred at the page foot.", 828.48, MIDDLE, 297.64) } },
		{ "t2f05-frame-leading-empty", new Object[][] {
			line("Body text before.", 108.26, START, 72.02),
			line("Body text after.", 133.25, START, 72.02),
			line("Framed after two", 722.38, START, 448.73),
			line("empty framed", 739.42, START, 448.73),
			line("paragraphs.", 756.46, START, 448.73) } },
	};

	/** Page 1's glyphs by baseline, each line's in x order */
	private static TreeMap<Double, List<TextPosition>> lines(byte[] pdf) throws Exception {
		final TreeMap<Double, List<TextPosition>> lines = new TreeMap<Double, List<TextPosition>>();
		try (PDDocument doc = Loader.loadPDF(pdf)) {
			PDFTextStripper stripper = new PDFTextStripper() {
				@Override
				protected void writeString(String text, List<TextPosition> positions) throws IOException {
					for (TextPosition tp : positions) {
						Double key = null;
						for (Double k : lines.keySet()) {
							if (Math.abs(k - tp.getYDirAdj()) < 0.05) key = k;
						}
						if (key == null) {
							key = Double.valueOf(tp.getYDirAdj());
							lines.put(key, new ArrayList<TextPosition>());
						}
						lines.get(key).add(tp);
					}
				}
			};
			stripper.setStartPage(1);
			stripper.setEndPage(1);
			stripper.getText(doc);
		}
		for (List<TextPosition> glyphs : lines.values()) {
			Collections.sort(glyphs, new Comparator<TextPosition>() {
				public int compare(TextPosition a, TextPosition b) {
					return Float.compare(a.getXDirAdj(), b.getXDirAdj());
				}
			});
		}
		return lines;
	}

	@Test
	public void asWordDrawsThem() throws Exception {
		StringBuilder wrong = new StringBuilder();
		for (int flags : new int[] { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String exporter = flags == Docx4J.FLAG_NONE ? "visitor" : "XSLT";
			for (Object[] probe : PROBES) {
				String file = (String) probe[0];
				WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(FramePlacementPdfTest.class
						.getClassLoader().getResource("frames/" + file + ".docx").toURI()));
				FOSettings settings = Docx4J.createFOSettings();
				settings.setWmlPackage(pkg);
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toFO(settings, out, flags);
				TreeMap<Double, List<TextPosition>> lines = lines(out.toByteArray());

				StringBuilder ours = new StringBuilder();
				for (Object[] word : (Object[][]) probe[1]) {
					String text = (String) word[0];
					double baseline = (Double) word[1], x = (Double) word[3];
					int which = (Integer) word[2];
					Double y = null;
					double start = 0, end = 0;
					for (java.util.Map.Entry<Double, List<TextPosition>> line : lines.entrySet()) {
						StringBuilder sb = new StringBuilder();
						List<TextPosition> glyphs = new ArrayList<TextPosition>();
						for (TextPosition tp : line.getValue()) {
							for (int i = 0; i < tp.getUnicode().length(); i++) glyphs.add(tp);
							sb.append(tp.getUnicode());
						}
						int at = sb.indexOf(text);
						// the line's own first words: not the same words further along another line
						if (at < 0 || (at > 0 && sb.charAt(at - 1) != '.' && !Character.isWhitespace(sb.charAt(at - 1)))) continue;
						y = line.getKey();
						start = glyphs.get(at).getXDirAdj();
						// to the end of the frame's line: the text's last glyph on this baseline from there
						int last = at + text.length() - 1;
						if (which != START) {
							while (last + 1 < glyphs.size() && glyphs.get(last + 1).getXDirAdj() - (glyphs.get(last).getXDirAdj()
									+ glyphs.get(last).getWidthDirAdj()) < 20) last++;
							while (last > at && glyphs.get(last).getUnicode().trim().isEmpty()) last--;
						}
						end = glyphs.get(last).getXDirAdj() + glyphs.get(last).getWidthDirAdj();
					}
					if (y == null) {
						wrong.append(file + " (" + exporter + "): no line \"" + text + "\"\n");
						continue;
					}
					double ourX = which == START ? start : which == END ? end : (start + end) / 2;
					ours.append(String.format(java.util.Locale.ROOT, " [%s] %.2f x %.2f;", text, y, ourX));
					if (Math.abs(y - baseline) > TOLERANCE) {
						wrong.append(String.format(java.util.Locale.ROOT, "%s (%s): \"%s\" at %.2f, Word %.2f\n",
								file, exporter, text, y, baseline));
					}
					if (Math.abs(ourX - x) > X_TOLERANCE) {
						wrong.append(String.format(java.util.Locale.ROOT, "%s (%s): \"%s\" %s at x %.2f, Word %.2f\n",
								file, exporter, text, which == START ? "starts" : which == END ? "ends" : "is centred", ourX, x));
					}
				}
				System.out.println("FramePlacementPdfTest " + file + " (" + exporter + "):" + ours);
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
		assertEquals(5, PROBES.length);
	}
}
