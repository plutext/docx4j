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
 * Paragraph spacing in headers and footers, as Word 365 for Windows and for Mac drew the probes of the round
 * header-spacing (whs01 to whs11, {@code docx4j-layout-fidelity/tools/word_page_probes.py}; 2026-12-13):
 * <ul>
 * <li>a header's first paragraph loses its HTML auto spacing before ({@code w:beforeAutospacing}), as the document's
 *   first paragraph does, and the auto spacing between the header's paragraphs counts (whs02 to whs06);</li>
 * <li>{@code w:contextualSpacing} applies between a header's paragraphs and between a footer's (whs07, whs11),
 *   as it does not without it (whs08).</li>
 * </ul>
 * The constants are Word for Windows' baselines, in points from the page's top; the Mac's are within 0.24 of them.
 * Each is held within 0.3 pt (a footer's within 0.45), and so is the body's first baseline, which the header's
 * height sets.
 */
public class HeaderSpacingPdfTest {

	private static final double TOLERANCE = 0.3;

	/** A footer's lines: Word has whs11's two baselines 16.80 apart, where the same two paragraphs in a header are
	 *  17.04 apart (whs07) and docx4j's are 16.97 in both; so its first is 0.41 from Word for Windows' (774.24) and
	 *  0.17 from Word for Mac's (774.00) */
	private static final double FOOTER_TOLERANCE = 0.45;

	/** { probe, the header's (or footer's) baselines, the body's first baseline below the 72 pt top margin } as Word drew them */
	private static final Object[][] PROBES = {
		{ "whs01-control", "Header:", new double[] { 46.58 }, 11.3 },				// one Normal paragraph
		{ "whs02-auto-text", "Header:", new double[] { 46.58 }, 11.3 },				// one Normal (Web) paragraph: its auto space before goes
		{ "whs03-auto-empty", "Header:", new double[] { }, 11.3 },					// an empty Normal (Web) paragraph
		{ "whs04-auto-first-of-two", "Header:", new double[] { 46.58, 75.38 }, 28.34 },
		{ "whs05-auto-last-of-two", "Header:", new double[] { 46.58, 77.78 }, 34.34 },
		{ "whs06-auto-both", "Header:", new double[] { 46.58, 75.38 }, 31.94 },
		{ "whs07-ctx", "Header:", new double[] { 56.66, 73.70 }, 28.58 },			// contextual spacing: no gap between
		{ "whs08-noctx", "Header:", new double[] { 56.66, 83.78 }, 38.66 },			// .. and without it
		{ "whs09-footer-auto", "Footer:", new double[] { 789.36 }, 11.3 },
		{ "whs10-footer-control", "Footer:", new double[] { 792.96 }, 11.3 },
		{ "whs11-footer-ctx", "Footer:", new double[] { 774.24, 791.04 }, 11.3 },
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
			String label = (String) probe[1];
			double[] word = (double[]) probe[2];
			WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(HeaderSpacingPdfTest.class.getClassLoader()
					.getResource("header-spacing/" + file + ".docx").toURI()));
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toPDF(pkg, out);
			TreeMap<Double, StringBuilder> lines = lines(out.toByteArray());

			List<Double> ours = new ArrayList<Double>();
			Double body = null;
			for (java.util.Map.Entry<Double, StringBuilder> line : lines.entrySet()) {
				String text = line.getValue().toString().trim();
				if (text.startsWith(label)) ours.add(line.getKey());
				if (text.startsWith(file.substring(0, 5) + ":")) body = line.getKey();
			}
			assertNotNull(file + ": the body's first line among " + lines.values(), body);
			System.out.println("HeaderSpacingPdfTest " + file + ": " + label + " " + ours + ", body " + (body - 72)
					+ "; Word " + java.util.Arrays.toString(word) + ", body " + probe[3]);

			if (ours.size() != word.length) {
				wrong.append(file + ": " + ours.size() + " lines of " + label + " " + ours + ", Word " + word.length + "\n");
			} else {
				for (int i = 0; i < word.length; i++) {
					if (Math.abs(ours.get(i) - word[i]) > (label.startsWith("Footer") ? FOOTER_TOLERANCE : TOLERANCE)) {
						wrong.append(file + ": " + label + " line " + (i + 1) + " at " + ours.get(i) + ", Word " + word[i] + "\n");
					}
				}
			}
			if (Math.abs(body - 72 - (Double) probe[3]) > TOLERANCE) {
				wrong.append(file + ": the body's first baseline " + (body - 72) + " below the margin, Word " + probe[3] + "\n");
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
		assertEquals(11, PROBES.length);
	}
}
