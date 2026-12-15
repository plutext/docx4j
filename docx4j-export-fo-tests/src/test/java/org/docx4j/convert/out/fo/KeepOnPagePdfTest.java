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
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/**
 * A wrapped box placed from its paragraph is kept on its page as Word keeps it, on the renderer's keep-on-page
 * (fop/CR-100, serving fop/CR-096 phase 1): docx4j writes the box as an anchored obstacle at its offset, marked
 * {@code docx4j:keep-on-page}, {@code body} in mode 15 and {@code paper} below it.  The probes are rounds floats0,
 * floats1 and phase1's ({@code docx4j-layout-fidelity/tools/word_float_probes.py}; Word for Windows and Word for Mac
 * alike, 2026-12-15), on an A4 page whose body ends at 769.9 and whose paper ends at 841.9; the two with text in the
 * box are copies of fz04 and fz71 with a line of text put in the shape, which takes docx4j's text box path (Word was
 * asked about the shape).
 */
public class KeepOnPagePdfTest {

	@Before
	public void theRendererKeepsAMarkedBoxOnItsPage() {
		Assume.assumeTrue("the renderer keeps a marked box on its page (fop/CR-100)",
				FopCapabilities.has(FopCapabilities.Capability.OBSTACLE_KEEP_ON_PAGE)
						&& FopCapabilities.has(FopCapabilities.Capability.ANCHORED_DRAWING_BAND)
						&& FopCapabilities.has(FopCapabilities.Capability.OBSTACLES_IN_THE_LINE));
	}

	static List<PageBordersPdfTest.Painted> render(String probe) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(KeepOnPagePdfTest.class
				.getClassLoader().getResource("keep-on-page/" + probe + ".docx").toURI()));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		return PageBordersPdfTest.paint(out.toByteArray());
	}

	/** The boxes' fills (FFE699) on a page, each "x0 top x1 bottom", in paint order, once each */
	static List<double[]> boxes(PageBordersPdfTest.Painted page) {
		List<double[]> out = new ArrayList<double[]>();
		for (int i = 0; i < page.rects.size(); i++) {
			if (!"FFE699".equals(page.colours.get(i))) continue;
			double[] r = page.rects.get(i);
			boolean seen = false;
			for (double[] o : out) seen |= Math.abs(o[1] - r[1]) < 0.01 && Math.abs(o[3] - r[3]) < 0.01;
			if (!seen) out.add(r);
		}
		return out;
	}

	/** One box, on the first of two pages, from top to bottom */
	static void assertBox(String probe, double top, double bottom) throws Exception {
		List<PageBordersPdfTest.Painted> pages = render(probe);
		assertEquals(probe + ": pages", 2, pages.size());
		List<double[]> boxes = boxes(pages.get(0));
		assertEquals(probe + ": the box is on its anchor's page", 1, boxes.size());
		assertEquals(probe + ": top", top, boxes.get(0)[1], 0.3);
		assertEquals(probe + ": bottom", bottom, boxes.get(0)[3], 0.3);
		assertTrue(probe + ": nothing of it on page 2", boxes(pages.get(1)).isEmpty());
	}

	/**
	 * Mode 15: a box whose foot would pass the body's foot ends on it, whether it crosses the foot (fz04, 699.9 to
	 * 799.9 as written) or lies wholly past the paper (fz06, 792 to 892), its anchor staying on page 1; and so under an
	 * anchor low on the page whose own line is clear of the moved band (fz82, a box 140 tall written 100 under an anchor
	 * at 576, which had gone to page 2 with its anchor).
	 */
	@Test
	public void mode15MovesTheBoxUpToTheBodysFoot() throws Exception {
		assertBox("fz04-box-past-text", 669.9, 769.9);
		assertBox("fz06-box-beyond-text", 669.9, 769.9);
		assertBox("fz82-foot-box-100", 629.9, 769.9);
	}

	/**
	 * Modes 12 and 14: a box past the body's foot but short of the paper's edge stays where it is written, drawn across
	 * the foot (fz11, mode 14; fz162, mode 12); one past the paper ends on the paper's edge (fz72, mode 14, written at
	 * 792 to 892; fz165, mode 12, 10 past the paper).
	 */
	@Test
	public void belowMode15OnlyABoxPastThePaperIsMoved() throws Exception {
		assertBox("fz11-box-past-mode14", 699.9, 799.9);
		assertBox("fz162-mode12-past-10", 679.9, 779.9);
		assertBox("fz72-box-beyond-mode14", 741.9, 841.9);
		assertBox("fz165-mode12-paper-10", 741.9, 841.9);
	}

	/** A box with room for text beside it is kept so only with this, off by default (WordLayoutFixups) */
	static final String NARROW = "docx4j.convert.out.fo.floats.narrowBoxAsObstacle";

	@org.junit.After
	public void narrowOff() {
		org.docx4j.Docx4jProperties.getProperties().remove(NARROW);
	}

	/** Several boxes in one paragraph, each 60 tall, 0, 70, 140 and 210 under an anchor at 663.3: the one that fits
	 *  stays (663.3 to 723.3), and each of the others ends on the body's foot, stacked at 709.9 to 769.9 (fz144).
	 *  They are 100 wide, with room beside them: narrowBoxAsObstacle. */
	@Test
	public void eachBoxOfAParagraphIsMovedOnItsOwn() throws Exception {
		org.docx4j.Docx4jProperties.setProperty(NARROW, "true");
		List<PageBordersPdfTest.Painted> pages = render("fz144-several-four");
		assertEquals(2, pages.size());
		double top = Double.MAX_VALUE, bottom = 0;
		int atFoot = 0;
		for (double[] box : boxes(pages.get(0))) {
			top = Math.min(top, box[1]);
			bottom = Math.max(bottom, box[3]);
			if (Math.abs(box[1] - 709.9) <= 0.3 && Math.abs(box[3] - 769.9) <= 0.3) atFoot++;
		}
		assertEquals("the one that fits stays", 663.3, top, 0.3);
		assertEquals("none past the body's foot", 769.9, bottom, 0.3);
		assertEquals("the moved ones end on the foot, one over another", 1, atFoot);
		assertEquals("two places in all", 2, boxes(pages.get(0)).size());
		assertTrue("none on page 2", boxes(pages.get(1)).isEmpty());
	}

	/**
	 * With text in it the box is docx4j's text box, which reserved a wide square box's offset and height in the flow
	 * (fz04's copy: four pages, the box on page 2 and its anchor on page 3) and gave a narrow one no wrap at all, the
	 * page's lines running through it (fz71's copy).  Now each is the marked obstacle a shape is: at Word's place for
	 * the shape, and beside the narrow one (72 to 172, with 9pt beside it) no line starts left of 180.
	 */
	@Test
	public void aTextBoxIsKeptAsAShapeIs() throws Exception {
		assertBox("fz04-box-past-text-txbx", 669.9, 769.9);
		// the narrow one with narrowBoxAsObstacle only
		org.docx4j.Docx4jProperties.setProperty(NARROW, "true");
		assertBox("fz71-box-past-narrow-txbx", 669.9, 769.9);
		PageBordersPdfTest.Painted page = render("fz71-box-past-narrow-txbx").get(0);
		int beside = 0;
		for (double[] glyph : page.glyphs) {
			// the lines whose baselines lie in the band, below the box's own line of text
			if (glyph[1] > 700 && glyph[1] < 765) {
				assertTrue("a line runs through the box, at x " + glyph[0] + " y " + glyph[1], glyph[0] >= 180);
				beside++;
			}
		}
		assertTrue("lines beside the box", beside > 0);
	}
}
