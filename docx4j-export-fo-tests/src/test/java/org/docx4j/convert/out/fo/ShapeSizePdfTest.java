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
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * A text box drawn at the size and place Word draws it where those aren't its stored extent and offset: the round
 * sizes1 ({@code docx4j-layout-fidelity/tools/word_float_probes.py}, fz238 to fz264; Word for Mac, 2026-12-16), on A4
 * with 72pt margins, each box filled FFE699.
 * <ul>
 * <li>its relative size ({@code wp14:sizeRelH}, {@code sizeRelV}), written 40000 or "40%" alike: 40% of the margin box
 * 180.5 wide, 20% of it 139.6 high, where docx4j drew the stored 150 x 100 (corpus ndb badc3ff7cc's text box, 40% of
 * a landscape page's margin box, 259 wide);</li>
 * <li>a box that resizes to fit its text ({@code a:spAutoFit}) stored taller than its text, as tall as its text, its
 * relative height notwithstanding, where docx4j drew the stored 100;</li>
 * <li>a wrapped box past the paper's right edge, moved left onto the paper, its effect extent with it; top and bottom
 * as square, VML as DrawingML (the round phase1b's rule).</li>
 * </ul>
 * The heights of the boxes sized by their text depend on the fonts the text is set in, and are held to a range.
 */
public class ShapeSizePdfTest {

	static byte[] render(String probe) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(ShapeSizePdfTest.class
				.getClassLoader().getResource("shape-size/" + probe + ".docx").toURI()));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		return out.toByteArray();
	}

	/** The box's fill (FFE699) on page 1: x0 y0 x1 y1, from the page's top left */
	static double[] box(String probe) throws Exception {
		List<PageBordersPdfTest.Painted> pages = PageBordersPdfTest.paint(render(probe));
		PageBordersPdfTest.Painted page = pages.get(0);
		double[] box = null;
		for (int i = 0; i < page.rects.size(); i++) {
			if (!"FFE699".equals(page.colours.get(i))) continue;
			double[] r = page.rects.get(i);
			box = box == null ? r.clone() : new double[] { Math.min(box[0], r[0]), Math.min(box[1], r[1]),
					Math.max(box[2], r[2]), Math.max(box[3], r[3]) };
		}
		assertNotNull(probe + ": the box is drawn", box);
		return box;
	}

	@Test
	public void aRelativeWidthOrHeightIsAShareOfItsBox() throws Exception {
		for (String probe : new String[] { "fz243-relh-margin-int", "fz244-relh-margin-pct" }) {
			double[] b = box(probe);
			assertEquals(probe + ": 40% of the margin box (451.3)", 180.5, b[2] - b[0], 0.3);
			assertEquals(probe + ": its stored height", 100.0, b[3] - b[1], 0.3);
		}
		double[] b = box("fz251-relv-margin");
		assertEquals("20% of the margin box's height (697.9)", 139.6, b[3] - b[1], 0.3);
		assertEquals("its stored width", 150.0, b[2] - b[0], 0.3);
	}

	@Test
	public void aBoxThatFitsItsTextIsAsTallAsItsText() throws Exception {
		// Word: 22.35, its insets (7.2), its outline (0.5) and its line
		for (String probe : new String[] { "fz238-autofit-tall-1", "fz257-relv-autofit" }) {
			double[] b = box(probe);
			double h = b[3] - b[1];
			assertTrue(probe + ": one line, not the stored 100 nor 20% of the margin box: " + h, h > 18 && h < 30);
		}
	}

	@Test
	public void badc3ff7ccsTextBox() throws Exception {
		// Letter landscape, centred in its column (72 to 720): Word draws it 259.2 wide from 266.4, 32.65 high
		double[] b = box("fz259-badc-form");
		assertEquals("40% of the margin box (648)", 259.2, b[2] - b[0], 0.3);
		assertEquals("centred", 266.4, b[0], 0.3);
		double h = b[3] - b[1];
		assertTrue("its line, its insets and its paragraph's 8pt after, not the stored 110.6: " + h, h > 28 && h < 38);
	}

	@Test
	public void aWrappedBoxPastThePaperIsMovedOntoIt() throws Exception {
		assertEquals("top and bottom as square: 543.3 wide, from 72 to 52", 52.0, box("fz264-offpaper-tab-543")[0], 0.3);
		assertEquals("its effect extent (20 at its right) on the paper too", 32.0, box("fz263-offpaper-effect-543")[0], 0.3);
		assertEquals("a VML box (Word: 51.3)", 52.0, box("fz262-offpaper-vml-543")[0], 0.3);
	}
}
