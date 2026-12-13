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

import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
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
 * Where Word sets the baseline of a line of exact spacing: 0.80 of the way down the line, whatever the face and the
 * text's size, as Word 365 for Windows drew the round exactgrid (ex01 to ex08,
 * {@code docx4j-layout-fidelity/tools/word_exact_grid_probes.py}; 2026-12-14). Each probe is one face (Aptos,
 * Calibri, Times New Roman, Arial, Cambria, Courier New, Georgia, Segoe UI); every measured paragraph starts a page,
 * so its first baseline less the 72 pt top margin is the baseline's place in the line. Pairs (text, line), in points:
 * 10/15, 14/15, 12/12, 12/18, 12/24, 12/36, 24/20 (a line shorter than its text), 8/30; ex01 adds a 12 pt line of
 * mixed 10 and 20 pt text and a two-line paragraph at 12/18. Word's baselines are 0.8 of the line and 0.02 (its PDFs'
 * offset; the 24/20 line's first character 0.10). Held within 0.15 pt, both exporters.
 */
public class ExactLineBaselinePdfTest {

	private static final double TOLERANCE = 0.15;

	private static final String[] FILES = { "ex01-aptos", "ex02-calibri", "ex03-timesnewroman", "ex04-arial",
		"ex05-cambria", "ex06-couriernew", "ex07-georgia", "ex08-segoeui" };

	/** Word's first baseline less 72 on pages 2 to 9: the eight pairs */
	private static final double[] PAIRS = { 12.02, 12.02, 9.62, 14.42, 19.22, 28.82, 16.10, 24.02 };

	/** ex01's pages 10 and 11: the mixed line; the two-line paragraph's two baselines */
	private static final double[] APTOS_MORE = { 9.62, 14.42, 32.42 };

	/** Each page's baselines, in order */
	private static TreeMap<Integer, TreeMap<Double, StringBuilder>> pages(byte[] pdf) throws Exception {
		final TreeMap<Integer, TreeMap<Double, StringBuilder>> pages = new TreeMap<Integer, TreeMap<Double, StringBuilder>>();
		try (PDDocument doc = Loader.loadPDF(pdf)) {
			PDFTextStripper stripper = new PDFTextStripper() {
				@Override
				protected void writeString(String text, List<TextPosition> positions) throws IOException {
					TreeMap<Double, StringBuilder> lines = pages.get(getCurrentPageNo());
					if (lines == null) pages.put(getCurrentPageNo(), lines = new TreeMap<Double, StringBuilder>());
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
			stripper.getText(doc);
		}
		return pages;
	}

	@Test
	public void eightTenthsOfTheLine() throws Exception {
		StringBuilder wrong = new StringBuilder();
		for (int flags : new int[] { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String exporter = flags == Docx4J.FLAG_NONE ? "visitor" : "XSLT";
			for (String file : FILES) {
				WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(ExactLineBaselinePdfTest.class
						.getClassLoader().getResource("exact-lines/" + file + ".docx").toURI()));
				FOSettings settings = Docx4J.createFOSettings();
				settings.setWmlPackage(pkg);
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toFO(settings, out, flags);
				TreeMap<Integer, TreeMap<Double, StringBuilder>> pages = pages(out.toByteArray());

				// { page, index of the baseline on it, Word's baseline less 72 }
				java.util.List<double[]> expect = new java.util.ArrayList<double[]>();
				for (int i = 0; i < PAIRS.length; i++) expect.add(new double[] { i + 2, 0, PAIRS[i] });
				if (file.equals("ex01-aptos")) {
					expect.add(new double[] { 10, 0, APTOS_MORE[0] });
					expect.add(new double[] { 11, 0, APTOS_MORE[1] });
					expect.add(new double[] { 11, 1, APTOS_MORE[2] });
				}
				StringBuilder ours = new StringBuilder();
				for (double[] e : expect) {
					TreeMap<Double, StringBuilder> lines = pages.get((int) e[0]);
					if (lines == null || lines.size() <= (int) e[1]) {
						wrong.append(file + " (" + exporter + "): page " + (int) e[0] + " has no baseline " + (int) e[1]
								+ ": " + (lines == null ? "no page" : lines.values().toString()) + "\n");
						continue;
					}
					Map.Entry<Double, StringBuilder> line = (Map.Entry<Double, StringBuilder>) lines.entrySet().toArray()[(int) e[1]];
					double y = line.getKey() - 72;
					ours.append(String.format(java.util.Locale.ROOT, "%s%.2f", ours.length() == 0 ? "" : ", ", y));
					if (Math.abs(y - e[2]) > TOLERANCE) {
						wrong.append(String.format(java.util.Locale.ROOT, "%s (%s) page %d: \"%s\" at %.2f below the top, Word %.2f\n",
								file, exporter, (int) e[0], line.getValue().toString().trim(), y, e[2]));
					}
				}
				System.out.println("ExactLineBaselinePdfTest " + file + " (" + exporter + "): " + ours);
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
	}
}
