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
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * A section's line grid ({@code w:docGrid}) and paragraph spacing in line units ({@code w:beforeLines},
 * {@code w:afterLines}), as Word 365 for Windows drew the probes of the round tier2 (t2g01 to t2g05,
 * {@code docx4j-layout-fidelity/tools/word_tier2_probes.py}; 2026-12-13; Word for Mac within 0.25 pt).  Aptos.
 * <ul>
 * <li>With a grid of type lines (t2g01, pitch 18 pt) or linesAndChars (t2g02, the same to the hundredth), lines of
 *   automatic and at-least spacing are a grid line high, their text in the middle of it, 10 pt and 14 pt alike;
 *   lines of exact spacing are as without the grid (t2g03, the control).  A multiple scales the grid line (the
 *   probes' title, 1.16 lines).</li>
 * <li>{@code w:beforeLines} / {@code w:afterLines} above 0 are the space, in hundredths of a line, whatever
 *   {@code w:before} / {@code w:after} say; a line is 12 pt without a grid (t2g05) and the grid's pitch with one
 *   (t2g04, 20 pt).</li>
 * <li>A {@code w:docGrid} with no {@code w:type} (gn01, gn03) or type default (gn02) is no grid: the lines and the
 *   line units are t2g03's and t2g05's (round exactgrid, 2026-12-14); gn04 repeats t2g01 as that round's control.</li>
 * </ul>
 * The constants are Word's baselines, in points from the page's top, each held within 0.3 pt (an exact line's
 * baseline 0.8 of the line, as Word, ExactLineBaselinePdfTest).  Both exporters.
 */
public class DocGridAndLineUnitsPdfTest {

	private static final double TOLERANCE = 0.3;

	private static final String[] PAIRS = { "10 pt auto line one", "10 pt auto line two", "10 pt atLeast line one", "10 pt atLeast line two", "10 pt exact line one", "10 pt exact line two", "14 pt auto line one", "14 pt auto line two", "14 pt atLeast line one", "14 pt atLeast line two", "14 pt exact line one", "14 pt exact line two" };

	private static final double[] GRID_18 = { 113.06, 131.09, 149.09, 167.09, 184.85, 199.75,
		216.55, 234.55, 252.55, 270.55, 286.90, 301.78 };

	private static final double[] NO_GRID = { 106.34, 118.61, 130.85, 142.85, 157.73, 172.61,
		188.93, 206.23, 223.27, 240.31, 256.15, 271.03 };

	private static final double[] LINES_12 = { 108.26, 134.93, 163.97, 186.77, 203.83, 226.87 };

	private static final String[] LINE_UNITS = { "Lines start.", "before=240 beforeLines=0.", "before=0 beforeLines=100.",
		"before=480 beforeLines=50.", "after=480 afterLines=50 then.", "Lines end." };

	/** { probe, the lines' first words, Word's baselines } */
	private static final Object[][] PROBES = {
		{ "t2g01-grid-lines", PAIRS, GRID_18 },
		{ "t2g02-grid-linesandchars", PAIRS, GRID_18 },
		{ "t2g03-grid-none", PAIRS, NO_GRID },
		// a line is the grid's 20 pt: before 12 (the points, beforeLines 0), 20, 10; after 10
		{ "t2g04-lines-grid", LINE_UNITS, new double[] { 117.14, 150.77, 193.97, 227.11, 250.39, 281.86 } },
		// a line is 12 pt: before 12, 12, 6; after 6
		{ "t2g05-lines-nogrid", LINE_UNITS, LINES_12 },
		// no w:type, type default: no grid (round exactgrid)
		{ "gn01-grid-notype", PAIRS, NO_GRID },
		{ "gn02-grid-default", PAIRS, NO_GRID },
		{ "gn03-lines-notype", LINE_UNITS, LINES_12 },
		{ "gn04-grid-lines", PAIRS, GRID_18 },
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
				String[] texts = (String[]) probe[1];
				double[] word = (double[]) probe[2];
				WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(DocGridAndLineUnitsPdfTest.class
						.getClassLoader().getResource("doc-grid/" + file + ".docx").toURI()));
				FOSettings settings = Docx4J.createFOSettings();
				settings.setWmlPackage(pkg);
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toFO(settings, out, flags);
				TreeMap<Double, StringBuilder> lines = lines(out.toByteArray());

				StringBuilder ours = new StringBuilder();
				for (int i = 0; i < texts.length; i++) {
					Double y = null;
					for (java.util.Map.Entry<Double, StringBuilder> line : lines.entrySet()) {
						if (line.getValue().toString().trim().startsWith(texts[i])) y = line.getKey();
					}
					assertNotNull(file + " (" + exporter + "): no line \"" + texts[i] + "\" among " + lines.values(), y);
					ours.append(String.format(java.util.Locale.ROOT, "%s%.2f", i == 0 ? "" : ", ", y));
					if (Math.abs(y - word[i]) > TOLERANCE) {
						wrong.append(String.format(java.util.Locale.ROOT, "%s (%s): \"%s\" at %.2f, Word %.2f\n",
								file, exporter, texts[i], y, word[i]));
					}
				}
				System.out.println("DocGridAndLineUnitsPdfTest " + file + " (" + exporter + "): " + ours
						+ "; Word " + java.util.Arrays.toString(word));
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
		assertEquals(9, PROBES.length);
	}
}
