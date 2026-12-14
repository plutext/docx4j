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

import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.convert.out.DeviceResolution;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.After;
import org.junit.Assume;
import org.junit.Test;

/**
 * Where Word rules an underline and a strikethrough, and how thick: the font's own figures, on the device's dots.
 *
 * <p>Measured on the marks probe of CR-100 phase 7 ({@code revision-mark-marks}, docx4j-layout-fidelity
 * {@code Corpus.revisionMarkProbe}: Liberation Serif 12 pt; inserted text underlined, deleted text struck), Word for
 * Windows on the 300 dpi FX DocuPrint C2255 (round gold-n11) and Word for Mac 16.115.3, each rule against its line's
 * baseline:</p>
 * <ul>
 * <li><b>an underline's top</b> is the font's {@code post.underlinePosition} below the baseline, to the nearest dot:
 * Liberation Serif's 123/2048 em is 0.721 pt at 12 pt, drawn from 0.72; at 24 pt 1.441, drawn from 1.44;</li>
 * <li><b>a strikethrough's top</b> is {@code OS/2.yStrikeoutPosition} above it, to the nearest dot: 420/2048 em is
 * 2.461 pt, drawn from 2.40 (10 dots);</li>
 * <li><b>the rule</b> is {@code post.underlineThickness} ({@code OS/2.yStrikeoutSize}) thick, to the nearest dot:
 * 100/2048 em is 0.586 pt at 12 pt, drawn 0.48 (2 dots), and 1.172 at 24 pt, drawn 1.20 (5 dots: nearest, not
 * cut down);</li>
 * <li><b>Word for Mac's are the same rule in another face</b>: it has no Liberation Serif and set the probe in Times
 * New Roman, whose underline position is 223/2048 em (1.307 pt: drawn from 1.20, 5 dots) and whose strikeout position
 * 530/2048 em (3.105: drawn from 3.12, 13 dots, which is what fixes the rounding as nearest); both 0.48 thick;</li>
 * <li><b>moved text's double strike</b> is two rules of the single's thickness, one thickness apart, about the single's
 * centre (tops 2.88 and 1.92 above the baseline; the Mac's 3.60 and 2.64); <b>its double underline</b> two rules of
 * one dot, their tops 1.20 apart (5 dots), the first at 0.48 below the baseline in Liberation Serif (one dot above the
 * single's top) and at 0.72 in the Mac's Times New Roman (two above): one size of each face does not say how the
 * first is placed.</li>
 * </ul>
 *
 * <p>XSL FO has no property for a decoration's place or weight: the renderer draws it, from the font it draws the text
 * in.  Apache FOP and the docx4j FO renderer to r142 place it by their own rule (12 pt Liberation Serif: the underline
 * from 1.13 below the baseline, the strike from 3.69 above, 0.32 thick).  From r143 the docx4j FO renderer takes them
 * from the font where the FO's root says {@code docx4j:decoration-rules="font"} ({@code DecorationRules}), on the
 * device's dots where the page has a paint grid ({@link DeviceResolution}); the test runs there.</p>
 */
public class TextDecorationRulePdfTest {

	@After
	public void reset() {
		System.clearProperty(DeviceResolution.PROPERTY);
	}

	/** { the line's first words, the rule's top below (+) or above (-) the baseline, its thickness }: Word for Windows
	 *  at 300 dpi, Liberation Serif 12 pt */
	private static final Object[][] WINDOWS_300 = {
		{ "M1 text", 0.72, 0.48 },       // inserted: underlined
		{ "M2 text", -2.40, 0.48 },      // deleted: struck
		{ "M10 a paragraph deleted", -2.40, 0.48 },
		{ "M11 a paragraph inserted", 0.72, 0.48 },
	};

	/** The same lines in Word for Mac, which set them in Times New Roman (not asserted: for the record, and for a
	 *  machine with that face) */
	static final Object[][] MAC_TIMES_NEW_ROMAN = {
		{ "M1 text", 1.20, 0.48 }, { "M2 text", -3.12, 0.48 },
		{ "M10 a paragraph deleted", -3.12, 0.48 }, { "M11 a paragraph inserted", 1.20, 0.48 },
	};

	/** Where the FO renderer draws the font's rules (the docx4j FO renderer's capability {@code decoration-rules}, fork
	 *  fop/CR-088, from r143); on another the rule's place and weight are the renderer's own, and nothing is asserted. */
	@Test
	public void underlineAndStrikeFromTheFontOnTheDevicesDots() throws Exception {
		Assume.assumeTrue("the FO renderer draws its own decoration rules", org.docx4j.convert.out.fo.FopCapabilities.get()
				.getCapabilities().contains(org.docx4j.convert.out.fo.FopCapabilities.Capability.DECORATION_RULES.key()));
		System.setProperty(DeviceResolution.PROPERTY, "300");
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(TextDecorationRulePdfTest.class
				.getClassLoader().getResource("device-resolution/revision-mark-marks.docx").toURI()));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setWmlPackage(pkg);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		List<DeviceResolutionPdfTest.Line> lines = DeviceResolutionPdfTest.lines(out.toByteArray());
		List<double[]> rules = DeviceResolutionPdfTest.rules(out.toByteArray(), 20);
		StringBuilder wrong = new StringBuilder();
		for (Object[] w : WINDOWS_300) {
			DeviceResolutionPdfTest.Line line = DeviceResolutionPdfTest.starting(lines, (String) w[0]);
			if (line == null) { wrong.append("no line " + w[0] + "\n"); continue; }
			double top = (Double) w[1], thick = (Double) w[2];
			double[] rule = null;     // the rule of this line nearest where Word's is
			for (double[] r : rules) {
				double offset = r[0] - line.y;
				if (offset > -8 && offset < 4 && (rule == null || Math.abs(offset - top) < Math.abs(rule[0] - line.y - top))) rule = r;
			}
			if (rule == null) { wrong.append(w[0] + ": no rule\n"); continue; }
			if (Math.abs(rule[0] - line.y - top) > 0.03 || Math.abs(rule[1] - thick) > 0.012) {
				wrong.append(String.format(java.util.Locale.ROOT, "%s: the rule from %+.3f of the baseline, %.3f thick; Word %+.2f, %.2f\n",
						w[0], rule[0] - line.y, rule[1], top, thick));
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
	}
}
