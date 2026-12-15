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
 * The line holding an inline picture under a line-spacing multiple, as Word 365 for Windows drew the probes of the
 * round tier2 (t2p01 to t2p05, {@code docx4j-layout-fidelity/tools/word_tier2_probes.py}; 2026-12-13; Word for Mac
 * within 0.25 pt): a 72 pt picture in a three-line 12 pt Aptos paragraph (single line 14.65), then a paragraph.
 *
 * <p>The multiple's leading is the text's, not the picture's: the line after the picture's line is one ordinary line
 * of the paragraph below its baseline - 14.64 at 1.0 lines (t2p01), 16.80 at 1.15 (t2p02; t2p04, text before the
 * picture on its line), 29.28 at 2.0 (t2p03) - and the picture's line itself, whose foot is the baseline, is where it
 * is at single spacing.  A paragraph holding only the picture (t2p05) is followed 13.6 below the picture's foot at
 * 1.15.</p>
 *
 * <p>The constants are Word's baselines, in points from the page's top, each held within 0.3 pt, in both exporters:
 * the paragraph's lines in order from the picture's, then the paragraph after.</p>
 */
public class PictureLineSpacingPdfTest {

	private static final double TOLERANCE = 0.3;

	/** { probe, the first words of the first line measured and of the last, Word's baselines from one to the other } */
	private static final Object[][] PROBES = {
		{ "t2p01-pic-first-100", "text beside the picture", "The next paragraph.", new double[] { 169.01, 183.65, 198.29, 212.95 } },
		{ "t2p02-pic-first-115", "text beside the picture", "The next paragraph.", new double[] { 169.01, 185.81, 202.63, 219.67 } },
		{ "t2p03-pic-first-200", "text beside the picture", "The next paragraph.", new double[] { 169.01, 198.29, 227.59, 256.87 } },
		{ "t2p04-pic-last", "Text before the picture", "The next paragraph.", new double[] { 169.01, 185.81, 202.63, 219.67 } },
		{ "t2p05-pic-alone", "Above the picture.", "Below the picture.", new double[] { 108.26, 199.51 } },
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
				String first = (String) probe[1], last = (String) probe[2];
				double[] word = (double[]) probe[3];
				WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(PictureLineSpacingPdfTest.class
						.getClassLoader().getResource("picture-lines/" + file + ".docx").toURI()));
				FOSettings settings = Docx4J.createFOSettings();
				settings.setWmlPackage(pkg);
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toFO(settings, out, flags);
				TreeMap<Double, StringBuilder> lines = lines(out.toByteArray());

				List<Double> ours = new ArrayList<Double>();
				boolean in = false;
				for (java.util.Map.Entry<Double, StringBuilder> line : lines.entrySet()) {
					String text = line.getValue().toString().trim();
					if (!in && text.contains(first)) in = true;
					if (in) ours.add(line.getKey());
					if (in && text.startsWith(last)) break;
				}
				System.out.println("PictureLineSpacingPdfTest " + file + " (" + exporter + "): " + ours
						+ "; Word " + java.util.Arrays.toString(word));
				if (ours.size() != word.length) {
					wrong.append(file + " (" + exporter + "): " + ours.size() + " lines " + ours + ", Word " + word.length + "\n");
					continue;
				}
				for (int i = 0; i < word.length; i++) {
					if (Math.abs(ours.get(i) - word[i]) > TOLERANCE) {
						wrong.append(String.format(java.util.Locale.ROOT, "%s (%s): line %d at %.2f, Word %.2f\n",
								file, exporter, i + 1, ours.get(i), word[i]));
					}
				}
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
		assertEquals(5, PROBES.length);
	}
}
