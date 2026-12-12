/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo.comments;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.docx4j.convert.out.fo.comments.MarkupGeometry.Target;
import org.junit.Test;

/**
 * The page scale, the content's top and the pane against what Word drew (docx4j CR-100 &#xa7;3.5, &#xa7;3.6): Word for
 * Windows on bridge rounds gold-n3 and the 118 commented ndb documents, Word for Mac 16.115.3 on the same probes.
 */
public class MarkupGeometryTest {

	/** {paper width, height, right margin (twips), k in 300ths, top in px}: every geometry Word for Windows was seen on. */
	private static final int[][] WINDOWS = {
		{ 12240, 15840, 720, 218, 451 }, { 12240, 15840, 1080, 223, 425 }, { 12240, 15840, 1418, 227, 399 },
		{ 12240, 15840, 1440, 228, 398 }, { 12240, 15840, 1800, 233, 369 }, { 12240, 15840, 2160, 238, 339 },
		{ 11906, 16838, 1440, 226, 432 }, { 11906, 16838, 1797, 231, 401 }, { 11900, 16840, 1449, 226, 431 },
		{ 16838, 11906, 1440, 244, 232 }, { 15840, 12240, 720, 232, 287 },
		// gold-n7
		{ 16838, 23811, 1440, 244, 466 }, { 16838, 11906, 720, 236, 266 }, { 11906, 16838, 2160, 237, 369 },
		{ 11906, 16838, 720, 216, 489 }, { 8391, 11906, 1440, 205, 393 }, { 12240, 20160, 1440, 228, 506 },
		{ 15840, 12240, 1440, 241, 251 }, { 12240, 15840, 2880, 250, 275 }, { 12240, 15840, 360, 213, 476 },
		{ 15840, 24480, 1440, 241, 503 } };

	@Test
	public void windowsScaleAndTopOnEveryMeasuredGeometry() {
		for (int[] g : WINDOWS) {
			MarkupGeometry m = MarkupGeometry.of(Target.WINDOWS, g[0], g[1], g[2]);
			String at = g[0] + "x" + g[1] + " mr " + g[2];
			assertEquals(at, g[3], m.k300);
			assertEquals(at, g[4], m.topPx);
			assertTrue(at, m.topMeasured);
			assertEquals(at, 0, m.tx, 0);
		}
	}

	/** The approximate law for the top, fitted to the first 11, is within 1px of all 21 and exact on 19. */
	@Test
	public void windowsTopLawIsWithinOnePixel() {
		int exact = 0;
		for (int[] g : WINDOWS) {
			int law = MarkupGeometry.windowsTopLaw(g[0] / 20.0, g[1] / 20.0, g[2] / 20.0);
			assertEquals(g[0] + "x" + g[1] + " mr " + g[2], g[4], law, 1);
			if (law == g[4]) exact++;
		}
		assertEquals(19, exact);
		// a geometry outside the table takes the law, and says so
		MarkupGeometry b5 = MarkupGeometry.of(Target.WINDOWS, 9979, 14175, 1440);
		assertFalse(b5.topMeasured);
		assertEquals(MarkupGeometry.windowsTopLaw(9979 / 20.0, 14175 / 20.0, 72), b5.topPx);
	}

	@Test
	public void windowsPaneOnLetterWithOneInchMargins() {
		MarkupGeometry m = MarkupGeometry.of(Target.WINDOWS, 12240, 15840, 1440);
		assertEquals(0.76, m.k, 1e-12);
		assertEquals(95.52, m.ty, 1e-9);
		assertEquals(415.85, m.paneLeft, 0.02);
		assertEquals(613.11, m.paneRight, 0.02);
		assertEquals(95.55, m.paneTop, 0.02);
		assertEquals(697.66, m.paneBottom, 0.02);
		// as the page master carries them: page units, and Word's PDF matrix
		assertEquals(547.16, m.paneXPage, 1e-9);
		assertEquals(259.54, m.paneWidthPage, 1e-9);
		assertEquals(94.56, m.pdfTy(), 1e-9);
	}

	/** The fork's worked example (fop/CR-082 §3.1): Word for Mac, Letter, 1in margins: k 0 0 k 0.96 100.8 cm. */
	@Test
	public void macMatrixAsWordWritesIt() {
		MarkupGeometry m = MarkupGeometry.of(Target.MAC, 12240, 15840, 1440);
		assertEquals(224 / 300.0, m.k, 1e-12);
		assertEquals(0.96, m.tx, 0);
		assertEquals(100.8, m.pdfTy(), 1e-9);
	}

	@Test
	public void macScaleAndTop() {
		// {w, h, right, k, top, from the table}: Word for Mac 16.115.3 on gold-n3's probes (CR-100 §3.6)
		// {w, h, right, k, top, from the table, x in 1/300in}: Word for Mac 16.115.3 on gold-n3's and gold-n7's probes
		// (CR-100 §3.6, §3.8)
		int[][] mac = { { 12240, 15840, 720, 215, 469, 0, 5 }, { 12240, 15840, 1440, 224, 416, 1, 4 },
			{ 12240, 15840, 1800, 229, 388, 1, 4 }, { 11906, 16838, 1440, 223, 452, 1, 4 }, { 16838, 11906, 1440, 241, 244, 1, 3 },
			{ 8391, 11906, 1440, 201, -1, 0, 6 }, { 12240, 15840, 360, 210, 493, 1, 6 }, { 11906, 16838, 720, 213, 509, 1, 5 },
			{ 16838, 23811, 1440, 241, 487, 1, 3 }, { 16838, 11906, 720, 233, 277, 1, 4 }, { 11906, 16838, 2160, 233, 390, 1, 4 },
			{ 12240, 15840, 2880, 246, -1, 0, 3 } };
		for (int[] g : mac) {
			MarkupGeometry m = MarkupGeometry.of(Target.MAC, g[0], g[1], g[2]);
			String at = g[0] + "x" + g[1] + " mr " + g[2];
			assertEquals(at, g[3], m.k300);
			if (g[4] >= 0) assertEquals(at, g[4], m.topPx);
			assertEquals(at, g[5] == 1, m.topMeasured);
			assertEquals(at, g[6] * 0.24, m.tx, 1e-9);
		}
		// jubarte's law gives the table's values on Letter and A4 with 1in margins too
		assertEquals(416, MarkupGeometry.macTopLaw(612, 792, 72));
		assertEquals(452, MarkupGeometry.macTopLaw(595.3, 841.9, 72));
	}

	/** The Mac's pane: ceil((W - mr) 300/72 + 29) units of 0.24 from the page's left, 1081 wide (CR-100 §3.8). */
	@Test
	public void macPaneOnTheGrid() {
		// Letter 1in: 2279 units; A4 1in: (2180.417 + 29) up to 2210; A4 landscape 1in: 3237; with 0.5in: 3387
		assertEquals(2279 * 0.24, MarkupGeometry.macPaneLeft(12240, 1440), 1e-9);
		assertEquals(2210 * 0.24, MarkupGeometry.macPaneLeft(11906, 1440), 1e-9);
		assertEquals(3237 * 0.24, MarkupGeometry.macPaneLeft(16838, 1440), 1e-9);
		assertEquals(3387 * 0.24, MarkupGeometry.macPaneLeft(16838, 720), 1e-9);
		MarkupGeometry a4 = MarkupGeometry.of(Target.MAC, 11906, 16838, 1440);
		assertEquals(1081 * 0.24, a4.paneWidthPage, 1e-9);
		// exactly k H tall, H Word's A4 841.92 (scale-a4: 108.48 to 734.31 on paper)
		assertEquals(734.31, a4.paneBottom, 0.005);
	}

	/**
	 * The Mac's pane's right: 259.4 wide from 29.4 units into the margin, its right edge on the grid, so 1081 units from
	 * its left, and 1080 on A5, whose (W - mr) 300/72 is 1448.125 (gold-n7's geo-a5: 1478 to 2558; CR-100 §3.8).
	 */
	@Test
	public void macPaneRightOnTheGrid() {
		assertEquals(3360 * 0.24, MarkupGeometry.macPaneRight(12240, 1440), 1e-9);
		assertEquals(3291 * 0.24, MarkupGeometry.macPaneRight(11906, 1440), 1e-9);
		assertEquals(4468 * 0.24, MarkupGeometry.macPaneRight(16838, 720), 1e-9);
		assertEquals(3585 * 0.24, MarkupGeometry.macPaneRight(12240, 360), 1e-9);
		assertEquals(2558 * 0.24, MarkupGeometry.macPaneRight(8391, 1440), 1e-9);
		MarkupGeometry a5 = MarkupGeometry.of(Target.MAC, 8391, 11906, 1440);
		assertEquals(201, a5.k300);
		assertEquals(1080 * 0.24, a5.paneWidthPage, 1e-9);
		// on paper, as Word for Mac draws it: 239.1024 to 412.7664
		assertEquals(239.1024, a5.paneLeft, 1e-6);
		assertEquals(412.7664, a5.paneRight, 1e-6);
		for (int[] g : new int[][] { { 12240, 1440 }, { 11906, 1440 }, { 16838, 720 }, { 12240, 360 }, { 11906, 720 },
				{ 15840, 1440 }, { 11906, 2160 } }) {
			assertEquals(1081 * 0.24, MarkupGeometry.macPaneRight(g[0], g[1]) - MarkupGeometry.macPaneLeft(g[0], g[1]), 1e-9);
		}
	}

	/** Past the law's range the Mac holds the scale at 296/300 on Letter, the content at x 0 (gold-n9's rm-288). */
	@Test
	public void macScaleHeldAt296() {
		MarkupGeometry m = MarkupGeometry.of(Target.MAC, 12240, 15840, 5760);
		assertEquals(296, m.k300);
		assertEquals(0, m.tx, 0);
		assertEquals(24, m.topPx);
		assertTrue(m.scaleClamped);
		assertEquals(603.84, m.paneRight, 0.005);
	}

	@Test
	public void macPaneEndsInsideThePaper() {
		MarkupGeometry m = MarkupGeometry.of(Target.MAC, 12240, 15840, 1440);
		assertEquals(603.07, m.paneRight, 0.05);
		assertEquals(193.71, m.paneWidth(), 0.05);
		assertEquals(m.ty + m.k * 792, m.paneBottom, 1e-9);
	}

	/** Fable's review: a right margin past the pane's width would give k over 1, an enlarged page; the scale is held
	 *  to 300/300 and said so. Word's own answer there is unmeasured (gold-n9's rm-288 and rm-360). */
	@Test
	public void aScalePastOneIsHeldToOne() {
		for (int right : new int[] { 5760, 7200, 11000, 12240 }) {
			MarkupGeometry m = MarkupGeometry.of(Target.WINDOWS, 12240, 15840, right);
			assertEquals("right " + right, 300, m.k300);
			assertTrue("right " + right, m.scaleClamped);
			// gold-n9: the content at the paper's top, the pane to the paper's edge
			assertEquals("right " + right, 0, m.topPx);
			assertEquals("right " + right, 612, m.paneRight, 0.5);
		}
		assertEquals(331.16, MarkupGeometry.of(Target.WINDOWS, 12240, 15840, 5760).paneLeft, 0.01);
		assertFalse(MarkupGeometry.of(Target.WINDOWS, 12240, 15840, 1440).scaleClamped);
	}
}
