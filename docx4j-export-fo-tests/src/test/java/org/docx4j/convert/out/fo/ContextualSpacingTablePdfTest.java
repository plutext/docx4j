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
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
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
 * {@code w:contextualSpacing} across a table's and its cells' edges, as Word 365 for Windows drew the probes of the
 * round tier2 (t2c01 to t2c05, {@code docx4j-layout-fidelity/tools/word_tier2_probes.py}; 2026-12-13; Word for Mac
 * within 0.25 pt).  Each probe is a paragraph, a 2x2 table whose cells hold two paragraphs each, a paragraph and a
 * reference line; the styles Ctx and Ctx2 have 10 pt before and after, exact 12 pt lines and contextual spacing,
 * NoCtx the same without it.
 *
 * <p>Word pairs each paragraph with its neighbour in document order, through the cells, with a row's end mark as a
 * paragraph between the row's last cell and what follows: so the paragraph before a table and the first cell's
 * first paragraph lose the space between them where they are of one style (t2c01), a cell's first paragraph loses
 * its space before against the previous cell's last (column 2 starts 10 pt above column 1 in t2c01's second row and
 * in both rows of t2c03), and paragraphs either side of a table are not each other's neighbours (t2c04).</p>
 *
 * <p>The constants are Word's baselines, in points from the page's top.  Each line's distance below the paragraph
 * before the table is held within 0.35 pt of Word's: where that paragraph itself lies depends on the probe's title
 * line above it, which is in the document's default font and wraps (t2c01's does in Word) or not with the face the
 * machine has for it; every line measured is an exact 12 pt one.</p>
 */
public class ContextualSpacingTablePdfTest {

	private static final double TOLERANCE = 0.35;

	private static final String[] LINES = { "Before the table.", "r1c1 a", "r1c2 a", "r1c1 b", "r1c2 b",
		"r2c1 a", "r2c2 a", "r2c1 b", "r2c2 b", "After the table.", "Reference:" };

	private static final double[] CONTROL = { 108.50, 141.17, 141.17, 163.01, 163.01,
		195.65, 195.65, 217.75, 217.75, 250.15, 272.23 };

	private static final double[] CELLS_ONLY = { 108.50, 141.17, 131.09, 153.17, 143.09,
		175.73, 165.65, 187.73, 177.65, 210.31, 232.15 };

	/** { probe, Word's baselines of {@link #LINES} } */
	private static final Object[][] PROBES = {
		// all Ctx: nothing between the paragraph before and r1c1 a; a row's last cell keeps its space after, and the
		// next row's first cell its space before (the row's end mark is between them)
		{ "t2c01-ctx-everywhere", new double[] { 125.57, 138.05, 138.05, 150.05, 150.05,
			182.69, 172.61, 194.69, 184.61, 217.27, 239.11 } },
		{ "t2c02-noctx-control", CONTROL },
		// NoCtx outside, Ctx cells: the space at the table's top and bottom stays
		{ "t2c03-ctx-cells-only", CELLS_ONLY },
		// Ctx outside, NoCtx cells: as the control (the paragraphs round the table are not neighbours)
		{ "t2c04-ctx-outside-only", CONTROL },
		// Ctx2 outside, Ctx cells: two styles, so as t2c03
		{ "t2c05-ctx-other-style", CELLS_ONLY },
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
		for (Object[] probe : PROBES) {
			String file = (String) probe[0];
			double[] word = (double[]) probe[1];
			WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(ContextualSpacingTablePdfTest.class
					.getClassLoader().getResource("contextual-spacing-tables/" + file + ".docx").toURI()));
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toPDF(pkg, out);
			TreeMap<Double, StringBuilder> lines = lines(out.toByteArray());

			StringBuilder ours = new StringBuilder();
			double before = 0;
			for (int i = 0; i < LINES.length; i++) {
				Double y = null;
				for (java.util.Map.Entry<Double, StringBuilder> line : lines.entrySet()) {
					if (line.getValue().toString().contains(LINES[i])) y = line.getKey();
				}
				assertNotNull(file + ": no line \"" + LINES[i] + "\" among " + lines.values(), y);
				ours.append(String.format(java.util.Locale.ROOT, "%s%.2f", i == 0 ? "" : ", ", y));
				if (i == 0) before = y;
				if (Math.abs((y - before) - (word[i] - word[0])) > TOLERANCE) {
					wrong.append(String.format(java.util.Locale.ROOT, "%s: \"%s\" %.2f below the paragraph before the table, Word %.2f\n",
							file, LINES[i], y - before, word[i] - word[0]));
				}
			}
			System.out.println("ContextualSpacingTablePdfTest " + file + ": " + ours
					+ "; Word " + java.util.Arrays.toString(word));
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
		assertEquals(5, PROBES.length);
	}
}
