/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo.comments;

import java.util.HashMap;
import java.util.Map;

/**
 * How Word scales a page's content to make room for the markup pane when it prints with comment balloons, and where it
 * draws the pane (docx4j CR-100 &#xa7;3.2, &#xa7;3.5, &#xa7;3.6). One section's geometry: Word takes the scale per section,
 * from the section's own paper and right margin (the 118 commented ndb documents, CR-100 &#xa7;3.5).
 *
 * <p>Paper coordinates are points from the paper's top-left; page units are the document's points before the scale.
 * paper = k &#xb7; page + (tx, ty).</p>
 *
 * <ul>
 * <li><b>Word for Windows</b> (bridge rounds gold-n3, gold-n4 and gold-n7, and the 118: 21 geometries):
 *   <ul>
 *   <li>k = floor(300 Wpx / (Wpx &#x2212; mrpx + 1101)) / 300, the paper's width and the right margin in Word's 300 dpi
 *   pixels, rounded (Word's A4 is 2480px, 595.2pt, not the twips' 595.3): it holds on all 21, and no constant does
 *   with W and mr in points (A4 landscape with a 36pt margin takes 236, the points law 235);</li>
 *   <li>the content's top, in 1/300in, from the measured table where it has the paper and right margin (all 21), else
 *   floor((Hpx &#x2212; Hpx W / (W &#x2212; mr + 267)) / 2 &#x2212; 0.55), fitted to the first 11 and within 1px on all 21 (19
 *   exactly), but no law of that family fits all 21 exactly ({@link #topMeasured} false);</li>
 *   <li>the section's {@code w:right} on every page: mirror margins, gutters and gutterAtTop leave k, the top and the
 *   pane where they are (gold-n7);</li>
 *   <li>a page holding two sections takes the first's, and a page starting in the second takes the second's: the
 *   section owning the page's first line (gold-n7, sect-continuous; the Mac too), where {@link CommentMarkup} gives a
 *   merged run's part page masters of its own;</li>
 *   <li>the content from x 0;</li>
 *   <li>the pane from W &#x2212; mr + 7.16 to W &#x2212; mr + 266.7 in page units (past the paper's edge by up to 1.1pt),
 *   from 0.03 below the content's top, k H + 0.19 tall.</li>
 *   </ul></li>
 * <li><b>Word for Mac</b> (16.115.3 on 13 geometries, CR-100 &#xa7;3.8, and jubarte-redlines' table fitted to the bench's
 *   16.x PDFs):
 *   <ul>
 *   <li>k = floor(300 (W &#x2212; 8.64) / (W &#x2212; mr + 265.68)) / 300, from the table where it has the geometry; the top
 *   from the table (jubarte's and 16.115.3's), else where the unfloored fit centres the page, 0.54 lower, snapped down to
 *   1/300in (one unit off on 5 of 13);</li>
 *   <li>past the law's range the scale is held at floor(300 (W &#x2212; 8.16) / W) (296/300 on Letter: gold-n9's rm-288 and
 *   rm-360), the top centring it by the same law, the pane from its usual left to the page's right edge;</li>
 *   <li>the content from x = 0.24 floor(14 (300 &#x2212; k300) / k300): 1.44 at 201 and 210, 1.20 at 213 and 215, 0.96
 *   from 223 to 233, 0.72 from 238 to 246, 0 at 296;</li>
 *   <li>the pane from ceil((W &#x2212; mr) 300/72 + 29) of Word's 1/300in units (0.24 page units) from the page's left, to
 *   round((W &#x2212; mr) 300/72 + 29.4 + 259.4/0.24): 259.4 wide from 7.056 into the margin, its edges on the grid, so
 *   1081 units (259.44) on 16 geometries and 1080 on A5, whose (W &#x2212; mr) 300/72 is 1448.125 (CR-100 &#xa7;3.8); exactly
 *   k H tall (17 of 18 geometries).</li>
 *   </ul></li>
 * </ul>
 *
 * <p>Columns and right-to-left sections change nothing here: the pane stays on the right (gold-n7).</p>
 *
 * <p>The 300ths here are Word's on a 300 dpi printer (and Word for Mac's own): every geometry above was measured on
 * one, and none on a 600 dpi device, so these laws do not follow {@code docx4j.convert.out.fo.deviceResolution}
 * ({@link org.docx4j.convert.out.DeviceResolution}).</p>
 *
 * @since 17.3.9
 */
public final class MarkupGeometry {

	/** Whose rules: Word for Windows', the default, or Word for Mac's. */
	public enum Target { WINDOWS, MAC }

	public final Target target;
	/** The scale, in 300ths, and as a factor. */
	public final int k300;
	public final double k;
	/** The content's top on the paper, in 1/300in. */
	public final int topPx;
	/** Whether the top comes from a measured table rather than a law. */
	public final boolean topMeasured;
	/**
	 * Whether the law's scale was held to 1: a right margin past the pane's width (about 264pt) would enlarge the page,
	 * and Word draws it at full size (gold-n9's rm-288 and rm-360: k 1, the content at the paper's top), or the law's
	 * denominator wasn't positive.
	 */
	public final boolean scaleClamped;
	/** paper = k &#xb7; page + (tx, ty), in points from the paper's top-left. */
	public final double tx, ty;
	/** The pane on the paper, in points from its top-left. */
	public final double paneLeft, paneRight, paneTop, paneBottom;
	/** The pane in page units, from the page's top-left, as {@code docx4j:markup-pane} carries it. */
	public final double paneXPage, paneYPage, paneWidthPage, paneHeightPage;
	/** The page's height, in points. */
	public final double pageHeight;

	private MarkupGeometry(Target target, int k300, int topPx, boolean topMeasured, double tx, double paneLeftPage,
			double paneRightPage, double paneTopOffset, double paneExtraHeight, double pageHeight) {
		this(target, k300, topPx, topMeasured, tx, paneLeftPage, paneRightPage, paneTopOffset, paneExtraHeight, pageHeight,
				k300 < 1 || k300 > 300);
	}

	private MarkupGeometry(Target target, int k300, int topPx, boolean topMeasured, double tx, double paneLeftPage,
			double paneRightPage, double paneTopOffset, double paneExtraHeight, double pageHeight, boolean clamped) {
		this.target = target;
		this.scaleClamped = clamped;
		k300 = Math.max(1, Math.min(300, k300));
		this.k300 = k300;
		this.k = k300 / 300.0;
		this.topPx = topPx;
		this.topMeasured = topMeasured;
		this.tx = tx;
		this.ty = topPx * 72 / 300.0;
		this.pageHeight = pageHeight;
		this.paneXPage = paneLeftPage;
		this.paneYPage = paneTopOffset / k;
		this.paneWidthPage = paneRightPage - paneLeftPage;
		this.paneHeightPage = pageHeight + paneExtraHeight / k;
		this.paneLeft = tx + k * paneXPage;
		this.paneRight = tx + k * paneRightPage;
		this.paneTop = ty + k * paneYPage;
		this.paneBottom = ty + k * (paneYPage + paneHeightPage);
	}

	/** The content's translation as Word's PDF matrix has it ({@code k 0 0 k tx ty cm}, lower-left origin), the
	 *  {@code ty} of {@code docx4j:paint-transform}. */
	public double pdfTy() {
		return pageHeight - k * pageHeight - ty;
	}

	/** The pane's width on the paper. */
	public double paneWidth() {
		return paneRight - paneLeft;
	}

	/** A section's geometry: its paper's width and height and its right margin, in twips. */
	public static MarkupGeometry of(Target target, int wTwips, int hTwips, int rightTwips) {
		double W = wTwips / 20.0, H = hTwips / 20.0, mr = rightTwips / 20.0;
		String key = px(W) + "x" + px(H) + "/" + px(mr);
		if (target == Target.MAC) {
			int[] t = MAC_TABLE.get(key);
			int k300 = t != null ? t[0] : W - mr + 265.68 <= 0 ? Integer.MAX_VALUE
					: (int) Math.floor(300 * (W - 8.64) / (W - mr + 265.68));
			// past the law's range: held where the page fits 8.16pt inside the paper (gold-n9's rm-288 and rm-360)
			long wpx = px(W);
			int cap = (int) Math.max(1, (300L * (wpx - 34)) / Math.max(1, wpx));
			double paneLeft = macPaneLeft(wTwips, rightTwips);
			if (k300 > cap) {
				double k = cap / 300.0;
				int top = (int) Math.floor(((H - k * H) / 2 + 0.54) * 300 / 72);
				return new MarkupGeometry(target, cap, top, false, macX(cap), paneLeft, Math.max(W, paneLeft), 0, 0, H, true);
			}
			int top = t != null ? t[1] : macTopLaw(W, H, mr);
			// the pane exactly k H tall, H in Word's 300 dpi pixels (A4's 841.92 and, landscape, 595.2: scale-a4 and
			// scale-a4-landscape)
			double hWord = px(H) * 72 / 300.0;
			return new MarkupGeometry(target, k300, top, t != null, macX(k300), paneLeft,
					macPaneRight(wTwips, rightTwips), 0, (hWord - H) * k300 / 300.0, H);
		}
		// floor(300 Wpx / (Wpx - mrpx + 1101)) in Word's 300 dpi pixels, exactly
		long wpx = px(W), mrpx = px(mr);
		long den = wpx - mrpx + 1101L;
		int k300 = den <= 0 ? Integer.MAX_VALUE : (int) Math.min(Integer.MAX_VALUE, (300L * wpx) / den);
		if (k300 > 300) {
			// past the law's range Word draws the page at full size, its content at the paper's top, and the pane
			// from 7.08 into the right margin to the paper's edge (gold-n9's rm-288 and rm-360)
			return new MarkupGeometry(target, k300, 0, true, 0, W - mr + 7.16, Math.max(W, W - mr + 7.16), 0.03, 0.19, H);
		}
		Integer t = WINDOWS_TOPS.get(key);
		int top = t != null ? t : windowsTopLaw(W, H, mr);
		return new MarkupGeometry(target, k300, top, t != null, 0, W - mr + 7.16, W - mr + 266.7, 0.03, 0.19, H);
	}

	/** Word for Windows' top where the table lacks the geometry: fitted to its 11 (CR-100 &#xa7;3.5), unconfirmed. */
	static int windowsTopLaw(double W, double H, double mr) {
		double hpx = H * 300 / 72;
		return (int) Math.floor((hpx - hpx * W / (W - mr + 267)) / 2 - 0.55);
	}

	/** Word for Mac's pane's left in page units: ceil((W &#x2212; mr) 300/72 + 29) units of 0.24 (CR-100 &#xa7;3.8). */
	static double macPaneLeft(int wTwips, int rightTwips) {
		long n = 5L * (wTwips - rightTwips); // (W - mr) * 300/72 = twips * 5/24
		long units = Math.floorDiv(n + 23, 24) + 29;
		return units * 0.24;
	}

	/**
	 * Word for Mac's pane's right in page units: round((W &#x2212; mr) 300/72 + 29.4 + 259.4/0.24) units of 0.24, the pane
	 * 259.4 wide from 29.4 units right of the margin with its right edge on the grid: 1081 units from its left on 16 of
	 * the 17 geometries measured, 1080 on A5 (CR-100 &#xa7;3.8). In 120ths of a unit: (W &#x2212; mr) 300/72 is 25 twips,
	 * 29.4 + 259.4/0.24 is 133228, and rounding half up adds 60.
	 */
	static double macPaneRight(int wTwips, int rightTwips) {
		long units = Math.floorDiv(25L * (wTwips - rightTwips) + 133228 + 60, 120);
		return units * 0.24;
	}

	/** Word for Mac's content x: 0.24 floor(14 (300 &#x2212; k300) / k300), on all 13 scales measured (CR-100 &#xa7;3.8). */
	static double macX(int k300) {
		if (k300 <= 0 || k300 >= 300) return 0;
		return 72 / 300.0 * ((14L * (300 - k300)) / k300);
	}

	/** jubarte's law for Word for Mac's top: the unfloored fit centring the page, 0.54pt lower, snapped down. */
	static int macTopLaw(double W, double H, double mr) {
		double fit = (W - 8.64) / (W - mr + 265.68);
		return (int) Math.floor(((H - fit * H) / 2 + 0.54) * 300 / 72);
	}

	private static long px(double pt) {
		return Math.round(pt * 300 / 72);
	}

	/** Word for Windows' measured tops (gold-n3 and the 118), in 1/300in, keyed "Wpx x Hpx / mr px". */
	private static final Map<String, Integer> WINDOWS_TOPS = new HashMap<>();
	/** Word for Mac's measured scales and tops (jubarte-redlines' table; 16.115.3 agrees on the five it saw, and gives the
	 *  last five, where jubarte's law for the top is a unit off: CR-100 &#xa7;3.8). */
	private static final Map<String, int[]> MAC_TABLE = new HashMap<>();

	static {
		int[][] windows = {
			// Letter: right margins 18, 36, 54, 70.9, 72, 90, 108, 144pt
			{ 2550, 3300, 75, 476 }, { 2550, 3300, 150, 451 }, { 2550, 3300, 225, 425 }, { 2550, 3300, 295, 399 },
			{ 2550, 3300, 300, 398 }, { 2550, 3300, 375, 369 }, { 2550, 3300, 450, 339 }, { 2550, 3300, 600, 275 },
			// A4 with 36, 72, 89.85 and 108pt; the 11900x16840 page with 72.45pt
			{ 2480, 3508, 150, 489 }, { 2480, 3508, 300, 432 }, { 2480, 3508, 374, 401 }, { 2480, 3508, 450, 369 },
			{ 2479, 3508, 302, 431 },
			// A4 landscape with 36 and 72pt; Letter landscape with 36 and 72pt
			{ 3508, 2480, 150, 266 }, { 3508, 2480, 300, 232 }, { 3300, 2550, 150, 287 }, { 3300, 2550, 300, 251 },
			// A5, Legal, A3, Tabloid with 72pt
			{ 1748, 2480, 300, 393 }, { 2550, 4200, 300, 506 }, { 3508, 4961, 300, 466 }, { 3300, 5100, 300, 503 } };
		for (int[] r : windows) WINDOWS_TOPS.put(r[0] + "x" + r[1] + "/" + r[2], r[3]);
		int[][] mac = {
			{ 2480, 3508, 189, 215, 494 }, { 2480, 3508, 236, 218, 476 }, { 2480, 3508, 300, 223, 452 },
			{ 2480, 3508, 319, 224, 444 }, { 2480, 3508, 354, 226, 430 }, { 2480, 3508, 374, 228, 422 },
			{ 2480, 3508, 501, 237, 367 }, { 2479, 3508, 302, 223, 451 },
			{ 2550, 3300, 225, 219, 443 }, { 2550, 3300, 295, 224, 417 }, { 2550, 3300, 300, 224, 416 },
			{ 2550, 3300, 375, 229, 388 }, { 2550, 3300, 450, 235, 358 }, { 3508, 2480, 300, 241, 244 },
			// 16.115.3, gold-n7: A3; A4 landscape with 36pt; A4 with 108pt and 36pt; Letter with 18pt
			{ 3508, 4961, 300, 241, 487 }, { 3508, 2480, 150, 233, 277 }, { 2480, 3508, 450, 233, 390 },
			{ 2480, 3508, 150, 213, 509 }, { 2550, 3300, 75, 210, 493 } };
		for (int[] r : mac) MAC_TABLE.put(r[0] + "x" + r[1] + "/" + r[2], new int[] { r[3], r[4] });
	}
}
