/*
 * Copyright 2026, Plutext Pty Ltd.
 *
 * This file is part of docx4j.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.TreeMap;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.docx4j.Docx4J;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * {@code w:contextualSpacing} on one of two neighbouring paragraphs of a style, as Word for Mac 16.115.3 drew the
 * probes of the round ctx1 (cx01 to cx10, {@code docx4j-layout-fidelity/tools/word_ctx_onesided_probes.py};
 * 2026-12-14, each in a fresh Word).  Each probe is a label line (Normal, 8 pt after, not contextual), a paragraph
 * A, a paragraph B (in cx05 and cx06 a table's first cell) and a line after.
 *
 * <p>Word composes the gap between two paragraphs as the first's space after and what the second's space before
 * exceeds it by; a paragraph's flag, against a neighbour of its style, takes away its own term only.  So A's space
 * after stays before a contextual B (cx01, cx08; an empty A, cx04; its automatic 14 pt, cx07; across a table's edge,
 * cx05 and cx06); a contextual A loses its own (cx02, cx03), and a B which is not contextual keeps what its space
 * before exceeds A's by (cx10: 18 less 12); and the label line's 8 pt stay before a contextual A (A at 108.24 in
 * every probe).  cx09, two styles, is the control.</p>
 *
 * <p>The constants are Word's baselines, in points from the page's top; each line's distance below the label line is
 * held within 0.35 pt of Word's.</p>
 */
public class ContextualSpacingOneSidedPdfTest {

	private static final double TOLERANCE = 0.35;

	private static final String[] BODY = { "cx", "A:", "B:", "Z:" };
	private static final String[] TABLE = { "cx", "A:", "B:", "second cell.", "After the table." };

	/** { probe, its lines, Word's baselines of them } */
	private static final Object[][] PROBES = {
		// A not contextual (12 pt after), B contextual: A's 12 pt kept
		{ "cx01-second-only", BODY, new double[] { 83.28, 108.24, 137.28, 154.08 } },
		// A contextual, B not: no gap
		{ "cx02-first-only", BODY, new double[] { 83.28, 108.24, 125.28, 150.24 } },
		{ "cx03-both", BODY, new double[] { 83.28, 108.24, 125.28, 142.08 } },
		// an empty paragraph, not contextual, then a contextual B: the empty paragraph's 12 pt kept
		{ "cx04-empty-then-ctx", BODY, new double[] { 83.28, 108.24, 162.24, 179.04 } },
		// the same two across a table's edge
		{ "cx05-table-second-only", TABLE, new double[] { 83.28, 108.24, 137.76, 137.76, 163.20 } },
		{ "cx06-table-empty-then-ctx", TABLE, new double[] { 83.28, 108.24, 162.72, 162.72, 188.16 } },
		// A's space after automatic (14 pt)
		{ "cx07-autospacing-then-ctx", BODY, new double[] { 83.28, 108.24, 139.20, 156.24 } },
		// B contextual with 18 pt before: A's 12 pt, none of B's
		{ "cx08-second-only-before", BODY, new double[] { 83.28, 108.24, 137.28, 154.08 } },
		// two styles: the control
		{ "cx09-different-styles", BODY, new double[] { 83.28, 108.48, 134.16, 151.20 } },
		// A contextual (12 pt after), B not, 18 pt before: 6 pt
		{ "cx10-first-only-before", BODY, new double[] { 83.28, 108.24, 131.28, 156.24 } },
	};

	/** Page 1's lines: baseline to text */
	private static TreeMap<Double, StringBuilder> lines(byte[] pdf) throws Exception {
		final TreeMap<Double, StringBuilder> lines = new TreeMap<Double, StringBuilder>();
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
							lines.put(key, new StringBuilder());
						}
						lines.get(key).append(tp.getUnicode());
					}
				}
			};
			stripper.setStartPage(1);
			stripper.setEndPage(1);
			stripper.getText(doc);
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
				String[] labels = (String[]) probe[1];
				double[] word = (double[]) probe[2];
				WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(ContextualSpacingOneSidedPdfTest.class
						.getClassLoader().getResource("contextual-spacing-onesided/" + file + ".docx").toURI()));
				org.docx4j.convert.out.FOSettings settings = Docx4J.createFOSettings();
				settings.setWmlPackage(pkg);
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toFO(settings, out, flags);
				TreeMap<Double, StringBuilder> lines = lines(out.toByteArray());

				StringBuilder ours = new StringBuilder();
				double first = 0;
				for (int i = 0; i < labels.length; i++) {
					Double y = null;
					for (java.util.Map.Entry<Double, StringBuilder> line : lines.entrySet()) {
						String text = line.getValue().toString();
						// a line's own first words, or the words wherever they are on it (a second cell)
						if (text.startsWith(labels[i]) || (y == null && i >= 3 && text.contains(labels[i]))) y = line.getKey();
					}
					assertNotNull(file + " (" + exporter + "): no line \"" + labels[i] + "\" among " + lines.values(), y);
					ours.append(String.format(java.util.Locale.ROOT, "%s%.2f", i == 0 ? "" : ", ", y));
					if (i == 0) first = y;
					if (Math.abs((y - first) - (word[i] - word[0])) > TOLERANCE) {
						wrong.append(String.format(java.util.Locale.ROOT, "%s (%s): \"%s\" %.2f below the label line, Word %.2f\n",
								file, exporter, labels[i], y - first, word[i] - word[0]));
					}
				}
				System.out.println("ContextualSpacingOneSidedPdfTest " + file + " (" + exporter + "): " + ours);
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
		assertEquals(10, PROBES.length);
	}
}
