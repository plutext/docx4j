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
 * Automatic (HTML) spacing of list items, as Word 365 for Windows drew the probes of the round tier2 (t2l01 to
 * t2l04, {@code docx4j-layout-fidelity/tools/word_tier2_probes.py}; 2026-12-13; Word for Mac within 0.25 pt).  The
 * items are 12 pt Aptos at single spacing (14.65), between two paragraphs of exact 12 pt lines.
 * <ul>
 * <li>Between two items of one list the automatic space is dropped, before and after (t2l02: 14.64 apart).</li>
 * <li>Between two lists it is not (t2l01: the 14 pt between the first list's last item and the second's first).
 *   A list is what its numbering continues (round tier2l2, {@code word_tier2l2_probes.py}): two {@code w:numId} on
 *   one abstract numbering are one list (ln01, ln05), and still where the second restarts the count (ln02: Word
 *   for Windows, whose numbers these are; Word for Mac sets two lists there, and docx4j with it under the Mac
 *   target); two abstract numberings are two
 *   (ln03); a level within a list does not divide it (ln04).</li>
 * <li>Each side by itself: an automatic space after is dropped though the next item's space before is not
 *   automatic (t2l04, before 0), and a stated space after stays beside an automatic space before (t2l03, 24 pt).</li>
 * </ul>
 * The constants are Word's baselines, in points from the page's top, each held within 0.55 pt (the paragraphs
 * round the lists are exact-spaced, whose baseline docx4j sets 0.4 higher than Word), in both exporters.
 */
public class ListAutoSpacingPdfTest {

	private static final double TOLERANCE = 0.55;

	private static final String[] TWO_LISTS = { "Before the lists.", "List one item 1.", "List one item 2.",
		"List two item 1.", "List two item 2.", "After the lists." };

	/** { probe, text of each line, Word's baselines } */
	private static final Object[][] PROBES = {
		{ "t2l01-two-lists", new String[] { "Before the lists.", "List one item 1.", "List one item 2.", "List two item 1.",
			"List two item 2.", "After the lists." }, new double[] { 106.58, 134.21, 148.85, 177.65, 192.29, 219.19 } },
		{ "t2l02-one-list", new String[] { "Before the list.", "List one item 1.", "List one item 2.", "List one item 3.",
			"List one item 4.", "After the list." }, new double[] { 106.58, 134.21, 148.85, 163.49, 178.13, 205.27 } },
		{ "t2l03-one-sided", new String[] { "Before the list.", "Item 1.", "Item 2.", "Item 3.", "After the list." },
			new double[] { 106.58, 134.21, 172.85, 211.51, 248.47 } },
		{ "t2l04-after-only", new String[] { "Before the list.", "Item 1.", "Item 2.", "Item 3.", "After the list." },
			new double[] { 106.58, 120.29, 134.93, 149.57, 176.45 } },
		// round tier2l2 (Word 365 for Windows): what one list is.
		// two w:numId on one abstract numbering, the count running on 1 to 4: one list
		{ "ln01-shared-abstract", TWO_LISTS, new double[] { 106.58, 134.21, 148.85, 163.49, 178.13, 205.27 } },
		// the second restarting (w:startOverride): one list still, in Word for Windows (Word for Mac sets two:
		// 134.16 148.80, 177.60 192.24; 219.12)
		{ "ln02-shared-abstract-restart", TWO_LISTS, new double[] { 106.58, 134.21, 148.85, 163.49, 178.13, 205.27 } },
		// two abstract numberings: two lists (t2l01)
		{ "ln03-two-abstracts", TWO_LISTS, new double[] { 106.58, 134.21, 148.85, 177.65, 192.29, 219.19 } },
		// one w:numId, levels 0, 1, 1, 0: one list
		{ "ln04-levels", new String[] { "Before the list.", "Level 0 item 1.", "Level 1 item 1.", "Level 1 item 2.",
			"Level 0 item 2.", "After the list." }, new double[] { 106.58, 134.21, 148.85, 163.49, 178.13, 205.27 } },
		// ln01 with automatic space after only
		{ "ln05-shared-after-only", TWO_LISTS, new double[] { 106.58, 120.29, 134.93, 149.57, 164.21, 191.33 } },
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
				WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(ListAutoSpacingPdfTest.class
						.getClassLoader().getResource("list-auto-spacing/" + file + ".docx").toURI()));
				FOSettings settings = Docx4J.createFOSettings();
				settings.setWmlPackage(pkg);
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toFO(settings, out, flags);
				TreeMap<Double, StringBuilder> lines = lines(out.toByteArray());

				StringBuilder ours = new StringBuilder();
				for (int i = 0; i < texts.length; i++) {
					Double y = null;
					for (java.util.Map.Entry<Double, StringBuilder> line : lines.entrySet()) {
						if (line.getValue().toString().trim().endsWith(texts[i])) y = line.getKey();
					}
					assertNotNull(file + " (" + exporter + "): no line \"" + texts[i] + "\" among " + lines.values(), y);
					ours.append(String.format(java.util.Locale.ROOT, "%s%.2f", i == 0 ? "" : ", ", y));
					if (Math.abs(y - word[i]) > TOLERANCE) {
						wrong.append(String.format(java.util.Locale.ROOT, "%s (%s): \"%s\" at %.2f, Word %.2f\n",
								file, exporter, texts[i], y, word[i]));
					}
				}
				System.out.println("ListAutoSpacingPdfTest " + file + " (" + exporter + "): " + ours
						+ "; Word " + java.util.Arrays.toString(word));
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
		assertEquals(9, PROBES.length);
	}

	/** Word for Mac's baselines of the round tier2l2: as Word for Windows' within 0.05 pt, but for ln02, where the
	 *  second w:num's restart makes a second list (WD-014) */
	private static final Object[][] MAC_PROBES = {
		{ "ln01-shared-abstract", TWO_LISTS, new double[] { 106.56, 134.16, 148.80, 163.44, 178.08, 205.20 } },
		{ "ln02-shared-abstract-restart", TWO_LISTS, new double[] { 106.56, 134.16, 148.80, 177.60, 192.24, 219.12 } },
		{ "ln03-two-abstracts", TWO_LISTS, new double[] { 106.56, 134.16, 148.80, 177.60, 192.24, 219.12 } },
		{ "ln04-levels", new String[] { "Before the list.", "Level 0 item 1.", "Level 1 item 1.", "Level 1 item 2.",
			"Level 0 item 2.", "After the list." }, new double[] { 106.56, 134.16, 148.80, 163.44, 178.08, 205.20 } },
		{ "ln05-shared-after-only", TWO_LISTS, new double[] { 106.56, 120.24, 134.88, 149.52, 164.16, 191.28 } },
	};

	/**
	 * Under the Mac target (the conversion's target, {@code docx4j.convert.out.fo.comments.target=mac}) a w:num which
	 * restarts the count is a list of its own, as Word for Mac sets it (ln02); the rest as for Word for Windows.
	 */
	@Test
	public void asWordForMacDrawsThemUnderTheMacTarget() throws Exception {
		StringBuilder wrong = new StringBuilder();
		String was = org.docx4j.Docx4jProperties.getProperty(org.docx4j.convert.out.fo.comments.CommentMarkup.TARGET_PROPERTY);
		org.docx4j.Docx4jProperties.setProperty(org.docx4j.convert.out.fo.comments.CommentMarkup.TARGET_PROPERTY, "mac");
		try {
		for (int flags : new int[] { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String exporter = flags == Docx4J.FLAG_NONE ? "visitor" : "XSLT";
			for (Object[] probe : MAC_PROBES) {
				String file = (String) probe[0];
				String[] texts = (String[]) probe[1];
				double[] word = (double[]) probe[2];
				WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(ListAutoSpacingPdfTest.class
						.getClassLoader().getResource("list-auto-spacing/" + file + ".docx").toURI()));
				FOSettings settings = Docx4J.createFOSettings();
				settings.setWmlPackage(pkg);
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toFO(settings, out, flags);
				TreeMap<Double, StringBuilder> lines = lines(out.toByteArray());

				StringBuilder ours = new StringBuilder();
				for (int i = 0; i < texts.length; i++) {
					Double y = null;
					for (java.util.Map.Entry<Double, StringBuilder> line : lines.entrySet()) {
						if (line.getValue().toString().trim().endsWith(texts[i])) y = line.getKey();
					}
					assertNotNull(file + " (" + exporter + "): no line \"" + texts[i] + "\" among " + lines.values(), y);
					ours.append(String.format(java.util.Locale.ROOT, "%s%.2f", i == 0 ? "" : ", ", y));
					if (Math.abs(y - word[i]) > TOLERANCE) {
						wrong.append(String.format(java.util.Locale.ROOT, "%s (%s): \"%s\" at %.2f, Word %.2f\n",
								file, exporter, texts[i], y, word[i]));
					}
				}
				System.out.println("ListAutoSpacingPdfTest (Mac target) " + file + " (" + exporter + "): " + ours
						+ "; Word " + java.util.Arrays.toString(word));
			}
		}
		} finally {
			org.docx4j.Docx4jProperties.setProperty(org.docx4j.convert.out.fo.comments.CommentMarkup.TARGET_PROPERTY,
					was == null ? "windows" : was);
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
		assertEquals(5, MAC_PROBES.length);
	}
}
