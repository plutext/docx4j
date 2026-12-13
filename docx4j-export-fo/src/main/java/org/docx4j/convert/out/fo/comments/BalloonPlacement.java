/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo.comments;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Where Word for Windows puts the comment balloons of one page, as it prints with markup (docx4j CR-100 &#xa7;3.5,
 * measured on bridge round gold-n4): pure arithmetic on the anchors' line tops and the balloons' line heights, all in
 * the page's own units (points before the page is scaled for the pane).
 *
 * <p>The rules, in the order Word applies them:</p>
 * <ol>
 * <li><b>No balloon leaves its anchor's page.</b> The caller gives one page's balloons, in the order Word stacks them:
 * down the page, then left to right along a line.</li>
 * <li><b>A balloon taller than the band</b> (the text area, top margin to bottom margin, give or take
 * {@link Geometry#bandSlack}) is cut to as many whole lines as fit in it, with the "..." box at its foot.</li>
 * <li><b>Stacked down</b>: each box's top is its anchor line's top, or {@link Geometry#gap} below the box above,
 * whichever is lower.</li>
 * <li><b>Pushed up</b>: where the stack's last box would end below the band, the stack is moved up until it ends at the
 * band's foot, each box keeping its gap to the one below.</li>
 * <li><b>Cut</b>: where the pushed-up stack starts above the band, balloons are cut to one line (the label and as many
 * words as fit, and the "..." box), from the end of the stack backwards, until it fits.</li>
 * <li><b>Past the band</b>: where even every balloon cut to one line doesn't fit, the stack runs down from
 * {@link Geometry#fallbackTop}, near the page's top, one box under another, whatever the anchors (gold-n4 every-line-3:
 * 43 one-line balloons from 3.41 to 765.2 on a Letter page; gold-n7 many-60 and many-90: the same start, and on down
 * past the paper's foot). Word draws a box only while its top is on the paper ({@link Placed#drawn}), and its text only
 * while its top is within the pane ({@link Placed#textShown}): 52 boxes, 45 with text, of many-60's 60 and many-90's
 * 90. The rest are drawn nowhere.</li>
 * </ol>
 *
 * <p>Measured on Letter with 1in margins only: {@code bandSlack}, {@code fallbackTop} and the one-line height are that
 * geometry's.</p>
 *
 * @since 17.3.9
 */
public final class BalloonPlacement {

	private BalloonPlacement() {
	}

	/** One balloon: its anchor line's top, and its box's height for each number of lines shown. */
	public static final class Balloon {
		final double anchorTop;
		final double padding;
		final double[] lineHeights;

		/**
		 * @param anchorTop the top of the line where the comment's range starts (its reference's line where the range
		 *     is dead), in page units from the page's top
		 * @param padding the box's height less its lines' (insets and stroke)
		 * @param lineHeights the height of each of the balloon's lines, the label's first
		 */
		public Balloon(double anchorTop, double padding, double... lineHeights) {
			if (lineHeights.length == 0) throw new IllegalArgumentException("a balloon has at least its label's line");
			this.anchorTop = anchorTop;
			this.padding = padding;
			this.lineHeights = lineHeights.clone();
		}

		/** The box's height with its first {@code lines} lines. */
		double height(int lines) {
			double h = padding;
			for (int i = 0; i < lines; i++) h += lineHeights[i];
			return h;
		}

		int lines() {
			return lineHeights.length;
		}
	}

	/** Where a balloon went: its box's top and bottom, how many of its lines are shown, and whether Word draws it. */
	public static final class Placed {
		public final double top, bottom;
		public final int linesShown, lines;
		/** Whether the box is drawn: its top is on the paper. */
		public final boolean drawn;
		/** Whether its text is drawn: its top is within the pane. */
		public final boolean textShown;

		Placed(double top, double bottom, int linesShown, int lines, boolean drawn, boolean textShown) {
			this.top = top;
			this.bottom = bottom;
			this.linesShown = linesShown;
			this.lines = lines;
			this.drawn = drawn;
			this.textShown = textShown;
		}

		/** Whether the balloon is cut, and so carries the "..." box. */
		public boolean cut() {
			return linesShown < lines;
		}

		@Override
		public String toString() {
			return String.format("%.2f..%.2f %d/%d%s%s", top, bottom, linesShown, lines, cut() ? " cut" : "",
					drawn ? (textShown ? "" : " empty") : " not drawn");
		}
	}

	/** A page's band and the stacking constants, in page units. */
	public static final class Geometry {
		/** The text area's top and bottom: the top margin and the page's height less the bottom margin. */
		public final double textTop, textBottom;
		/** How far the band reaches past the text area at each end: 8 of Word's 1/300in units (a 300 dpi printer's;
		 *  not measured at 600 dpi, and not following docx4j.convert.out.fo.deviceResolution), 1.92 (gold-n4's
		 *  line-30 fills 292 to 3008 of them on Letter with 1in margins; 1.9 until gold-n8). */
		public final double bandSlack;
		/** The gap between stacked boxes: 1.12pt on paper at k = 0.76 (gold-n4's means 1.115 to 1.126; 1.1 until
		 *  phase 2c). */
		public final double gap;
		/** Where a stack of one-line balloons that doesn't fit the band starts (3.41 on Letter, 1in margins). */
		public final double fallbackTop;
		/** The pane's foot and the paper's, in page units: a box below the one has no text, below the other none. */
		public final double paneBottom, paperBottom;

		public Geometry(double textTop, double textBottom, double bandSlack, double gap, double fallbackTop,
				double paneBottom, double paperBottom) {
			this.textTop = textTop;
			this.textBottom = textBottom;
			this.bandSlack = bandSlack;
			this.gap = gap;
			this.fallbackTop = fallbackTop;
			this.paneBottom = paneBottom;
			this.paperBottom = paperBottom;
		}

		double bandTop() {
			return textTop - bandSlack;
		}

		double bandBottom() {
			return textBottom + bandSlack;
		}

		/**
		 * Word for Windows' values for a page of the given height and margins, scaled by {@code k} with its content's
		 * top at {@code ty} on the paper: the band 1.92 past the margins; boxes 1.12pt apart on paper; the fallback from
		 * 3.41 (one geometry measured); the pane's foot 0.22pt on paper below the scaled page's.
		 */
		public static Geometry windows(double pageHeight, double topMargin, double bottomMargin, double k, double ty) {
			return new Geometry(topMargin, pageHeight - bottomMargin, 8 * 72 / 300.0, 1.12 / k, 3.41, pageHeight + 0.22 / k,
					(pageHeight - ty) / k);
		}

		/**
		 * Word for Mac's (CR-100 &#xa7;3.8): Windows' band and fallback, the boxes {@code gap} apart in page units (its
		 * boxes are taller than Windows' by what its gap is shorter, so the pitch is Windows'), and a balloon's text drawn
		 * while its top is on the paper, below the pane's foot too (gold-n7's many-60 and many-90).
		 */
		public static Geometry mac(double pageHeight, double topMargin, double bottomMargin, double k, double ty,
				double gap) {
			double paper = (pageHeight - ty) / k;
			return new Geometry(topMargin, pageHeight - bottomMargin, 8 * 72 / 300.0, gap, 3.41, paper, paper);
		}
	}

	/** Places one page's balloons, given in Word's stacking order. */
	public static List<Placed> place(List<Balloon> balloons, Geometry g) {
		int n = balloons.size();
		if (n == 0) return Collections.emptyList();
		int[] shown = new int[n];
		double bandHeight = g.bandBottom() - g.bandTop();
		for (int i = 0; i < n; i++) {
			Balloon b = balloons.get(i);
			int lines = b.lines();
			// a balloon taller than the band is cut to it (at least its first line)
			while (lines > 1 && b.height(lines) > bandHeight) lines--;
			shown[i] = lines;
		}
		double[] tops = stack(balloons, shown, g.gap, g.bandBottom());
		// cut from the end of the stack backwards, one balloon at a time, until the stack starts within the band
		for (int i = n - 1; i >= 0 && tops[0] < g.bandTop(); i--) {
			if (shown[i] > 1) {
				shown[i] = 1;
				tops = stack(balloons, shown, g.gap, g.bandBottom());
			}
		}
		if (tops[0] < g.bandTop()) {
			// even cut to one line each, the stack is taller than the band: it runs down from near the page's top
			double y = g.fallbackTop;
			for (int i = 0; i < n; i++) {
				tops[i] = y;
				y += balloons.get(i).height(shown[i]) + g.gap;
			}
		}
		List<Placed> out = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			Balloon b = balloons.get(i);
			out.add(new Placed(tops[i], tops[i] + b.height(shown[i]), shown[i], b.lines(), tops[i] < g.paperBottom,
					tops[i] < g.paneBottom));
		}
		return out;
	}

	/** Stacks down from the anchors, then pushes the stack up as far as needed to end at {@code bottom}. */
	private static double[] stack(List<Balloon> balloons, int[] shown, double gap, double bottom) {
		int n = balloons.size();
		double[] tops = new double[n];
		double below = Double.NEGATIVE_INFINITY;
		for (int i = 0; i < n; i++) {
			Balloon b = balloons.get(i);
			tops[i] = Math.max(b.anchorTop, below);
			below = tops[i] + b.height(shown[i]) + gap;
		}
		double limit = bottom;
		for (int i = n - 1; i >= 0; i--) {
			double h = balloons.get(i).height(shown[i]);
			if (tops[i] + h > limit) tops[i] = limit - h;
			limit = tops[i] - gap;
		}
		return tops;
	}
}
