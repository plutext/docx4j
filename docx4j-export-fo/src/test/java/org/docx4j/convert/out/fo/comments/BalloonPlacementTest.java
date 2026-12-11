/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo.comments;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.docx4j.convert.out.fo.comments.BalloonPlacement.Balloon;
import org.docx4j.convert.out.fo.comments.BalloonPlacement.Geometry;
import org.docx4j.convert.out.fo.comments.BalloonPlacement.Placed;
import org.junit.Test;

/**
 * Word for Windows' placement of the balloons on bridge round gold-n4's pages (docx4j CR-100 &#xa7;3.5), replayed: Letter
 * with 1in margins at k = 228/300, 43 body lines of exactly 15pt; the anchors are the commented lines' tops and the
 * balloons' heights the boxes Word drew, all in page units. Positions agree within {@link #TOL} (Word places on its
 * device grid); which balloons are cut, and to how many lines, agree exactly.
 */
public class BalloonPlacementTest {

	private static final double TOL = 1.5;

	/** Letter, 1in margins, k = 0.76. */
	private static final Geometry LETTER = Geometry.windows(792, 72, 72, 0.76, 95.52);

	/** The box's insets and stroke, and the first (label) line: Word's one-line box is 16.27 (12.367 on paper). */
	private static final double PAD = 5.10, FIRST = 11.172;

	/** A balloon of {@code lines} lines whose full box is {@code full} tall, its one-line box 16.27. */
	private static Balloon balloon(double anchorTop, double full, int lines) {
		double[] h = new double[lines];
		h[0] = FIRST;
		for (int i = 1; i < lines; i++) h[i] = (full - PAD - FIRST) / (lines - 1);
		return new Balloon(anchorTop, PAD, h);
	}

	private static void assertTop(double expected, Placed p) {
		assertEquals(p.toString(), expected, p.top, TOL);
	}

	@Test
	public void fitsStandsAtTheAnchors() {
		List<Placed> p = BalloonPlacement.place(Arrays.asList(balloon(627.34, 27.13, 2), balloon(657.38, 27.13, 2),
				balloon(687.38, 27.13, 2)), LETTER);
		assertTop(627.34, p.get(0));
		assertTop(657.38, p.get(1));
		assertTop(687.38, p.get(2));
		for (Placed x : p) assertFalse(x.cut());
	}

	@Test
	public void foot5x8IsPushedUpToTheBandsFootWhole() {
		double[] anchors = { 642.25, 657.38, 672.25, 687.38, 702.25 };
		List<Balloon> bs = new ArrayList<>();
		for (double a : anchors) bs.add(balloon(a, 82.2, 7));
		List<Placed> p = BalloonPlacement.place(bs, LETTER);
		double[] tops = { 305.18, 388.74, 472.51, 556.04, 639.86 };
		for (int i = 0; i < 5; i++) {
			assertTop(tops[i], p.get(i));
			assertFalse(p.get(i).cut());
		}
		assertEquals(721.96, p.get(4).bottom, TOL);
	}

	@Test
	public void foot1x40IsPushedUpWhole() {
		Placed p = BalloonPlacement.place(Arrays.asList(balloon(672.25, 422.78, 38)), LETTER).get(0);
		assertTop(299.18, p);
		assertEquals(721.96, p.bottom, TOL);
		assertFalse(p.cut());
	}

	@Test
	public void hugeTopIsCutToTheBand() {
		Placed p = BalloonPlacement.place(Arrays.asList(balloon(72.05, 5.10 + 11.23 + 114 * 11.014, 115)), LETTER).get(0);
		assertTop(72.07, p);
		assertEquals(714.76, p.bottom, TOL);
		assertEquals(58, p.linesShown);
		assertTrue(p.cut());
	}

	@Test
	public void line30CutsTheLast19ToOneLine() {
		List<Balloon> bs = new ArrayList<>();
		for (int i = 0; i < 30; i++) bs.add(balloon(387.29, 27.13, 2));
		List<Placed> p = BalloonPlacement.place(bs, LETTER);
		for (int i = 0; i < 30; i++) {
			assertEquals("balloon " + (i + 1), i >= 11, p.get(i).cut());
			assertEquals(i >= 11 ? 1 : 2, p.get(i).linesShown);
		}
		assertTop(70.13, p.get(0));
		assertTop(386.30, p.get(11));
		assertEquals(721.96, p.get(29).bottom, TOL);
	}

	@Test
	public void everyLine3TakesNearlyThePagesHeight() {
		List<Balloon> bs = new ArrayList<>();
		for (int i = 0; i < 43; i++) bs.add(balloon(72.05 + i * 15.0, PAD + FIRST + 2 * 11.014, 3));
		List<Placed> p = BalloonPlacement.place(bs, LETTER);
		for (Placed x : p) {
			assertEquals(1, x.linesShown);
			assertTrue(x.cut());
		}
		assertTop(3.41, p.get(0));
		assertEquals(765.16, p.get(42).bottom, TOL);
	}

	/** gold-n7 many-60: two one-line comments on each of 30 lines; 52 boxes drawn down from 3.41, 45 with text. */
	@Test
	public void many60RunsOnPastThePaper() {
		List<Balloon> bs = new ArrayList<>();
		for (int i = 0; i < 60; i++) bs.add(balloon(72.05 + (i / 2) * 15.0, 27.13, 2));
		List<Placed> p = BalloonPlacement.place(bs, LETTER);
		assertTop(3.41, p.get(0));
		assertTop(908.7, p.get(51));
		int drawn = 0, text = 0;
		for (Placed x : p) {
			assertTrue(x.cut());
			if (x.drawn) drawn++;
			if (x.textShown) text++;
		}
		assertEquals(52, drawn);
		assertEquals(45, text);
	}

	@Test
	public void foot5x8NextBusyPage2StacksFromItsAnchors() {
		List<Placed> p = BalloonPlacement.place(Arrays.asList(balloon(72.05, 27.38, 2), balloon(87.20, 27.12, 2),
				balloon(102.05, 27.37, 2)), LETTER);
		assertTop(72.07, p.get(0));
		assertTop(100.87, p.get(1));
		assertTop(129.45, p.get(2));
	}

	@Test
	public void noBalloonsNoPlacements() {
		assertTrue(BalloonPlacement.place(new ArrayList<>(), LETTER).isEmpty());
	}
}
