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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.docx4j.Docx4J;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * Three rules of Word's for styles (CR-085 phase 1b), in the PDF: the default paragraph style where none is marked
 * (wnd01 to wnd10), the built-in Normal Table against a custom style of its name (wcs01 to wcs08), and a
 * {@code w:pStyle} naming a style which isn't a paragraph style (wps01 to wps05).  Each probe's text size, its face
 * (by kind: the machine may have a stand-in for Arial, Times New Roman or Courier New) and the x of its first cell's
 * text are held to what Word 365 drew, within 0.3 pt: Word for Windows' numbers for the wnd probes (the Mac agrees
 * within 0.03), Word for Mac's for the others.
 */
public class StyleFallbacksPdfTest {

	private static final double TOLERANCE = 0.3;

	private static final String SANS = "sans", SERIF = "serif", MONO = "mono", GEORGIA = "georgia";

	/** { probe, the face's kind, the size, the first cell's text x (null: not held), italic } as Word drew them */
	private static final Object[][] PROBES = {
		// A: the default paragraph style
		{ "wnd01-normal-unmarked", SANS, 13.92, 72.74, false },
		{ "wnd02-normal-unmarked-custom", SERIF, 10.08, 72.74, false },
		{ "wnd03-normal-unmarked-nodefaults", SANS, 13.92, 72.74, false },
		{ "wnd04-id-normal-name-other", SERIF, 10.08, 72.74, false },
		{ "wnd05-name-normal-id-other", SANS, 13.92, 72.74, false },
		{ "wnd06-other-marked", GEORGIA, 12.0, 72.74, false },
		{ "wnd07-other-first", SANS, 13.92, 72.74, false },
		{ "wnd08-normal-marked", SANS, 13.92, 72.74, false },
		{ "wnd09-normal-marked-zero", SANS, 13.92, 72.74, false },
		// mode 12: Word has the text at 72.5, the table set out by its (10 twip) margin; that offset is not built,
		// so the x is not held here
		{ "wnd10-normal-unmarked-mode12", SANS, 13.92, null, false },
		// B: the built-in Normal Table, and custom styles of its name
		{ "wcs01-normaltable-builtin-0", SANS, 13.92, 77.76, false },
		{ "wcs02-normaltable-custom-0", SANS, 13.92, 72.48, false },
		{ "wcs03-normaltable-custom-300", SANS, 13.92, 87.36, false },
		{ "wcs04-normaltable-custom0-0", SANS, 13.92, 77.76, false },
		{ "wcs05-named-custom-0", SANS, 13.92, 72.48, false },
		{ "wcs06-named-builtin-0", SANS, 13.92, 77.76, false },
		{ "wcs07-alias-custom-0", SANS, 13.92, 72.48, false },
		{ "wcs08-no-table-style", SANS, 13.92, 72.72, false },
		// C: a w:pStyle naming a character style, a linked character style, no style, a table style; a paragraph style
		{ "wps01-pstyle-char", SANS, 13.92, 72.72, false },
		{ "wps02-pstyle-char-linked", SANS, 13.92, 72.72, false },
		{ "wps03-pstyle-missing", SANS, 13.92, 72.72, false },
		{ "wps04-pstyle-table", SANS, 13.92, 72.72, false },
		{ "wps05-pstyle-linked", MONO, 16.08, 72.72, true },
	};

	private static String kind(String pdfFace) {
		String f = pdfFace.toLowerCase().replace(" ", "");
		if (f.contains("arial") || f.contains("arimo") || f.contains("liberationsans")) return SANS;
		if (f.contains("timesnewroman") || f.contains("tinos") || f.contains("liberationserif")) return SERIF;
		if (f.contains("couriernew") || f.contains("cousine") || f.contains("liberationmono")) return MONO;
		if (f.contains("georgia") || f.contains("gelasio")) return GEORGIA;
		return null; // some other stand-in: the face is not held
	}

	/** { face, size, x } of the first glyph of the line starting so; null if there is none */
	private static Object[] lineStarting(byte[] pdf, final String start) throws Exception {
		final StringBuilder all = new StringBuilder();
		final List<TextPosition> glyphs = new java.util.ArrayList<TextPosition>();
		try (PDDocument doc = Loader.loadPDF(pdf)) {
			PDFTextStripper stripper = new PDFTextStripper() {
				@Override
				protected void writeString(String text, List<TextPosition> positions) throws IOException {
					for (TextPosition tp : positions) {
						String u = tp.getUnicode();
						if (u == null || u.length() != 1) continue;
						all.append(u);
						glyphs.add(tp);
					}
				}
			};
			stripper.setStartPage(1);
			stripper.setEndPage(1);
			stripper.getText(doc);
		}
		int at = all.indexOf(start);
		if (at < 0) return null;
		TextPosition tp = glyphs.get(at);
		return new Object[] { tp.getFont().getName().replaceFirst("^[A-Z]{6}\\+", ""), Double.valueOf(tp.getFontSizeInPt()),
				Double.valueOf(tp.getXDirAdj()) };
	}

	@Test
	public void asWordDrawsThem() throws Exception {
		StringBuilder wrong = new StringBuilder();
		for (Object[] probe : PROBES) {
			String file = (String) probe[0];
			WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(StyleFallbacksPdfTest.class.getClassLoader()
					.getResource("word-defaults/" + file + ".docx").toURI()));
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toPDF(pkg, out);
			byte[] pdf = out.toByteArray();

			Object[] text = lineStarting(pdf, "A short paragraph");
			Object[] cell = lineStarting(pdf, "First cell");
			assertNotNull(file + ": the short paragraph", text);
			assertNotNull(file + ": the first cell", cell);
			String face = (String) text[0];
			double size = (Double) text[1];
			double x = (Double) cell[2];
			System.out.println("StyleFallbacksPdfTest " + file + ": " + face + " " + size + ", cell x " + x
					+ "; Word " + probe[1] + " " + probe[2] + ", cell x " + probe[3]);

			if (Math.abs(size - (Double) probe[2]) > TOLERANCE) wrong.append(file + ": size " + size + ", Word " + probe[2] + "\n");
			String kind = kind(face);
			if (kind != null && !kind.equals(probe[1])) wrong.append(file + ": face " + face + ", Word " + probe[1] + "\n");
			if (kind != null && face.toLowerCase().contains("bold")) wrong.append(file + ": bold " + face + "\n");
			boolean italic = face.toLowerCase().contains("italic") || face.toLowerCase().contains("oblique");
			if (kind != null && italic != (Boolean) probe[4]) wrong.append(file + ": italic " + face + "\n");
			if (probe[3] != null && Math.abs(x - (Double) probe[3]) > TOLERANCE) wrong.append(file + ": cell x " + x + ", Word " + probe[3] + "\n");
			// the cell's text is in the same face and size as the body's
			assertEquals(file + ": the cell's size", size, (Double) cell[1], 0.01);
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
		assertFalse(PROBES.length == 0);
	}
}
