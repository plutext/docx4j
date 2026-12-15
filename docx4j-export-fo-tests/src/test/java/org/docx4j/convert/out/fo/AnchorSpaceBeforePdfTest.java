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

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Assume;
import org.junit.Test;

/**
 * A wrapped drawing anchored in a paragraph with space before it, on the renderer's anchored bands (fop/CR-050): placed
 * where Word places it, whatever the space-before and the space-after above.  Round phase1's P2 "fits" group (fz153 to
 * fz158, {@code docx4j-layout-fidelity/tools/word_float_probes.py}; Word for Windows and Word for Mac alike,
 * 2026-12-15): a box 100 tall at an offset of 40pt plus the anchor's space-before, the anchor's line held at one place,
 * the box's top at 395.68 in all six.  docx4j stepped back over the space-before as the renderer's band does too, and
 * the box stood that space too high (375.67 under 20pt before, 355.67 under 40, 387.67 under 20 before and 12 after
 * above): the offset of a marked drawing is now written as the docx states it.
 */
public class AnchorSpaceBeforePdfTest {

	/** Word's box top, both Words, in points from the page's top */
	static final double WORD_TOP = 395.68;

	static byte[] render(String probe) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(AnchorSpaceBeforePdfTest.class
				.getClassLoader().getResource("anchor-space/" + probe + ".docx").toURI()));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		return out.toByteArray();
	}

	/** The box's fill (FFE699) on page 1: its top */
	static double boxTop(byte[] pdf) throws Exception {
		List<PageBordersPdfTest.Painted> pages = PageBordersPdfTest.paint(pdf);
		PageBordersPdfTest.Painted page = pages.get(0);
		Double top = null;
		for (int i = 0; i < page.rects.size(); i++) {
			if ("FFE699".equals(page.colours.get(i))) {
				top = top == null ? page.rects.get(i)[1] : Math.min(top, page.rects.get(i)[1]);
			}
		}
		assertNotNull("the box is drawn", top);
		return top;
	}

	@Test
	public void boxAtWordsPlaceWhateverTheSpaceBefore() throws Exception {
		Assume.assumeTrue("the renderer places a marked drawing as Word does (fop/CR-050)",
				FopCapabilities.has(FopCapabilities.Capability.ANCHORED_DRAWING_BAND)
						&& FopCapabilities.has(FopCapabilities.Capability.OBSTACLES_IN_THE_LINE));
		String[] probes = { "fz153-space-fits-b0-a0", "fz154-space-fits-b20-a0", "fz155-space-fits-b40-a0",
				"fz156-space-fits-b0-a12", "fz157-space-fits-b20-a12", "fz158-space-fits-b40-a12" };
		for (String probe : probes) {
			assertEquals(probe, WORD_TOP, boxTop(render(probe)), 0.3);
		}
	}
}
