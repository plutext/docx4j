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
 * Lines holding only a line break, and paragraphs holding only spaces, as Word 365 for Windows drew the probes of
 * the round tier2 (t2b01 to t2b05, {@code docx4j-layout-fidelity/tools/word_tier2_probes.py}; 2026-12-13; Word for
 * Mac within 0.25 pt).  Normal is Aptos 12 pt at 1.16 lines.
 * <ul>
 * <li>A break which ends a line of text adds nothing to it; a line holding only a break is as tall as the break's
 *   run makes it, taller (t2b01, 24 pt) or shorter (t2b02, 8 pt) than the paragraph's own.</li>
 * <li>A paragraph of spaces only is one line of its paragraph mark's size, whatever the size of the run holding the
 *   spaces (t2b03, 24 pt; t2b04, 8 pt: the same baselines).</li>
 * <li>A paragraph holding only a break is the break's line, at its run's size, and the mark's (t2b05).</li>
 * </ul>
 * The constants are Word's baselines, in points from the page's top, each held within 0.3 pt, in both exporters.
 */
public class BreakAndSpaceOnlyLinesPdfTest {

	private static final double TOLERANCE = 0.3;

	/** { probe, the lines' first words, Word's baselines } */
	private static final Object[][] PROBES = {
		{ "t2b01-br-big-run", new String[] { "Text at 12.", "Text after two", "The next paragraph." },
			new double[] { 108.26, 152.21, 166.85 } },
		{ "t2b02-br-small-run", new String[] { "Text at 12.", "Text after two", "The next paragraph." },
			new double[] { 108.26, 132.77, 147.41 } },
		{ "t2b03-spaces-big-run", new String[] { "Before the space-only", "After the space-only" },
			new double[] { 108.26, 142.13 } },
		{ "t2b04-spaces-small-run", new String[] { "Before the space-only", "After the space-only" },
			new double[] { 108.26, 142.13 } },
		{ "t2b05-br-only-paragraph", new String[] { "Before.", "After." },
			new double[] { 108.26, 176.21 } },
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
				WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(BreakAndSpaceOnlyLinesPdfTest.class
						.getClassLoader().getResource("break-space-only-lines/" + file + ".docx").toURI()));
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
				System.out.println("BreakAndSpaceOnlyLinesPdfTest " + file + " (" + exporter + "): " + ours
						+ "; Word " + java.util.Arrays.toString(word));
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
		assertEquals(5, PROBES.length);
	}
}
