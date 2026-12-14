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

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.convert.out.common.ConversionSectionWrapper;
import org.docx4j.model.properties.BorderLines;
import org.docx4j.model.structure.HeaderFooterPolicy;
import org.docx4j.model.structure.PageDimensions;
import org.docx4j.wml.CTBorder;
import org.docx4j.wml.STBorder;
import org.docx4j.wml.STPageBorderDisplay;
import org.docx4j.wml.STPageBorderOffset;
import org.docx4j.wml.STPageBorderZOrder;
import org.docx4j.wml.SectPr;
import org.plutext.jaxb.xslfo.ConditionalPageMasterReference;
import org.plutext.jaxb.xslfo.LayoutMasterSet;
import org.plutext.jaxb.xslfo.ObjectFactory;
import org.plutext.jaxb.xslfo.PageSequenceMaster;
import org.plutext.jaxb.xslfo.PagePositionType;
import org.plutext.jaxb.xslfo.RegionEnd;
import org.plutext.jaxb.xslfo.RegionStart;
import org.plutext.jaxb.xslfo.RepeatablePageMasterAlternatives;
import org.plutext.jaxb.xslfo.SimplePageMaster;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;

/**
 * A section's page border ({@code w:sectPr/w:pgBorders}) in the PDF, as Word draws it (CR-101).
 *
 * <p>A page border is page furniture: the same rectangles on every page of a section (or on its first, or on all but
 * its first), placed from the page's edges.  Each page master that shows one gets a side region of its own
 * ({@code fo:region-start} for {@code w:zOrder="back"}, {@code fo:region-end} for front, extent 0, named
 * {@code docx4j-pgborder-<master>}), whose static content is a {@code fo:block-container} with
 * {@code absolute-position="fixed"} for each rectangle.  Apache FOP and the docx4j FO renderer paint a page's regions
 * in the order before, start, body, end, after (AbstractRenderer.renderPageAreas; checked on both, CR-101 phase 1), so
 * a border in the start region is painted before the body's text and one in the end region after it, which is Word's
 * back and front.  A fixed container takes no room, and neither region is the header's or the footer's, so no
 * header's or footer's extent changes.  Standard XSL-FO 1.1: no hook of the fork is needed (CR-101 D2).</p>
 *
 * <p>Word's rule, measured (CR-101 &#xa7;1, rounds page-borders and page-borders-cont, both Words alike):</p>
 * <ul>
 * <li>offsetFrom text (the default): each rule's inner edge is {@code w:space} outside the text area; offsetFrom
 * page: each rule's outer edge is {@code w:space} from the page's edge.</li>
 * <li>Under offsetFrom text, a page with a header has its top rule placed from the header distance, not the top
 * margin, unless {@code w:bordersDoNotSurroundHeader}; the footer likewise.</li>
 * <li>Each side is drawn between the sides beside it, and each corner on its own; a side with no side beside it
 * runs to the text's edge (wpb10).</li>
 * <li>A double is three bands of {@code w:sz}, the middle one white; a corner is an L of each band (wpb04).</li>
 * <li>Each band is inked in whole dots of the device, at least one ({@link org.docx4j.convert.out.DeviceResolution}:
 * 0.48 for {@code w:sz} 4, 2.88 for 24 at 300 dpi; Word for Mac's is 300), from the edge the border is placed by: the
 * inner one under offsetFrom text, the outer one under offsetFrom page (wpb01 to wpb04).  A page border takes no room,
 * so nothing is placed by its exact width.</li>
 * <li>{@code w:display} firstPage draws on the section's first page only, notFirstPage on the others: by page
 * masters, a section without a first-page master getting a first-page twin of each of its masters (CR-101 D4).</li>
 * <li>A page shows the border of the section owning its first line, at that section's margins: where the renderer
 * picks a page's masters by its content, a merged continuous section whose border differs has masters of its own
 * ({@link ConversionSectionWrapper#getPartSectPrs()}), and its first page is the one it begins on (a part's first-page
 * master serves only a page it opens).  Elsewhere a merged run shows its first section's border.</li>
 * </ul>
 *
 * <p>Every line style is drawn, as its bands ({@link #parts}, {@link #colours}; round page-borders-2), but the two
 * waves, which Word draws as tiles of a picture; dotDash, dotDotDash, dashSmallGap and dashDotStroked are drawn
 * dashed.  What is not drawn (the waves, the art borders, CR-101 D1) is reported once per section as content left
 * out ({@link #UNSUPPORTED}), so a strict conversion stops on it; what is drawn dashed, as drawn other than Word draws
 * it ({@link #APPROXIMATE}).  {@code w:shadow} doubles a single line on the right and bottom (wpd41).</p>
 *
 * @since 17.3.9
 */
public final class PageBorders {

	private static final Logger log = LoggerFactory.getLogger(PageBorders.class);

	private PageBorders() {}

	/** Reported, once per section, for a page border (or a side of one) that is not drawn: an art border, a wave.
	 *  Content left out (Jason, 2026-12-15: "If Unsupported art-border sections are dropped from the output, they
	 *  should be reported as 'left out'"), so a strict conversion stops on it. */
	public static final String UNSUPPORTED = "render.pageborder.unsupported";

	/** Reported, once per section, for a page border drawn other than as Word draws it: dotDash, dotDotDash,
	 *  dashSmallGap and dashDotStroked drawn dashed, a shadow on a side of several lines drawn without it. */
	public static final String APPROXIMATE = "render.pageborder.approximate";

	/** The prefix of the side region a page master's border is drawn in; the master's name follows */
	static final String REGION_PREFIX = "docx4j-pgborder-";

	/** The suffix of a first-page twin's name ({@code s1-default-first}) */
	static final String FIRST_SUFFIX = "-first";

	private static final String FO_NS = "http://www.w3.org/1999/XSL/Format";

	private static ObjectFactory factory;

	/** Whether page borders are drawn: {@code docx4j.convert.out.fo.pageBorders}, true unless "false". */
	public static boolean enabled() {
		return org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.pageBorders", true);
	}

	// ------------------------------------------------------------------ geometry

	/** One rectangle of a border, in points from the page's top left: a fill, or a dashed or dotted rule (the
	 *  rectangle its line covers). */
	static final class Piece {
		final double x, y, w, h;
		/** #RRGGBB */
		final String colour;
		/** null for a fill; else the FO border-style ("dashed", "dotted") the rule is drawn in */
		final String style;
		final boolean horizontal;

		Piece(double x, double y, double w, double h, String colour, String style, boolean horizontal) {
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.colour = colour;
			this.style = style;
			this.horizontal = horizontal;
		}

		@Override
		public String toString() {
			return (style == null ? "fill" : style) + " " + pt(x) + " " + pt(y) + " " + pt(x + w) + " " + pt(y + h)
					+ " " + colour;
		}
	}

	/** What a page master's border is placed from, in points: the page, its text's edges, and the header and footer
	 *  distances where the page has a header or footer that the border surrounds (else NaN). */
	static final class PageBox {
		final double width, height, left, right, top, bottom, header, footer;

		PageBox(double width, double height, double left, double right, double top, double bottom, double header,
				double footer) {
			this.width = width;
			this.height = height;
			this.left = left;
			this.right = right;
			this.top = top;
			this.bottom = bottom;
			this.header = header;
			this.footer = footer;
		}
	}

	/** A side as drawn: its bands from the outer edge in, each band's colour, and its outer and inner edges on its own
	 *  axis. */
	private static final class Side {
		final double[] parts;
		final String[] colours;
		final double width;
		/** the side's own colour (a dashed or dotted side's, a corner's beside one) */
		final String colour;
		/** null for bands of fill; else dashed or dotted, one band */
		final String style;
		/** whether band 0 is a shadow (w:shadow on a right or bottom side, wpd41) */
		final boolean shadow;
		double outer, inner;

		Side(double[] parts, String[] colours, String colour, String style, boolean shadow) {
			this.parts = parts;
			this.colours = colours;
			double sum = 0;
			for (double p : parts) sum += p;
			this.width = sum;
			this.colour = colour;
			this.style = style;
			this.shadow = shadow;
		}

		/** This side without its shadow band, placed as it is: what meets a side with none at a corner (wpd41). */
		Side withoutShadow() {
			if (!shadow) return this;
			Side s = new Side(java.util.Arrays.copyOfRange(parts, 1, parts.length),
					java.util.Arrays.copyOfRange(colours, 1, colours.length), colour, style, false);
			s.inner = inner;
			s.outer = inner - dir() * s.width;
			return s;
		}

		/** -1 or +1: the direction from the outer edge in */
		double dir() {
			return inner >= outer ? 1 : -1;
		}

		/** The span [lo, hi] of band k, on the side's axis */
		double[] band(int k) {
			double a = 0;
			for (int i = 0; i < k; i++) a += parts[i];
			double p0 = outer + dir() * a, p1 = outer + dir() * (a + parts[k]);
			return new double[] { Math.min(p0, p1), Math.max(p0, p1) };
		}

		String bandColour(int k) {
			return colours[k];
		}

		double lo() {
			return Math.min(outer, inner);
		}

		double hi() {
			return Math.max(outer, inner);
		}
	}

	/**
	 * A style's bands from the outer edge in, in points before inking, or null for a style not drawn (the waves, the art
	 * borders).  Round page-borders-2 (wpd01 to wpd36, Word for Windows on the C2255, 2026-12-15): every line style's
	 * bands are a paragraph border's ({@link BorderLines#parts}) at {@code w:sz} 6 and 36 alike, but that a 3-D style's
	 * outer bands stop at 1.5pt (wpd22, {@code w:sz} 36: 1.44 inked, where max(0.75, w/2) is 2.25); outset and inset are
	 * one band (wpd34, wpd35); dotDash, dotDotDash, dashSmallGap and dashDotStroked one band each, drawn dashed.
	 */
	static double[] parts(STBorder val, int sz) {
		if (val == null) return null;
		switch (val) {
		case THREE_D_EMBOSS: case THREE_D_ENGRAVE: {
			double w = sz / 8.0, m = Math.min(1.5, Math.max(.75, w / 2));
			return new double[] { m, w, m };
		}
		case WAVE: case DOUBLE_WAVE:
			return null; // Word draws them as tiles of a picture (wpd32, wpd33)
		default:
			return BorderLines.parts(val, sz); // null for the art borders
		}
	}

	/** The FO border style a one-band style is drawn in, or null for a fill: Word's dotted is w on, w off (wpd27); its
	 *  dashes 3w on, w off (wpb05, wpd36), dotDash and dotDotDash those with dots between (wpd29, wpd30), drawn here as
	 *  FO's dashed. */
	static String foStyle(STBorder val) {
		switch (val) {
		case DOTTED: return "dotted";
		case DASHED: case DOT_DASH: case DOT_DOT_DASH: case DASH_SMALL_GAP: case DASH_DOT_STROKED: return "dashed";
		default: return null;
		}
	}

	/** Whether this style is drawn other than as Word draws it (reported): FO has no dot-dash, and Word draws the
	 *  small-gap and stroked dashes as tiles of a picture (wpd28, wpd31). */
	static boolean approximate(STBorder val) {
		return val == STBorder.DOT_DASH || val == STBorder.DOT_DOT_DASH || val == STBorder.DASH_SMALL_GAP
				|| val == STBorder.DASH_DOT_STROKED;
	}

	/**
	 * Each band's colour, in the order of {@link #parts}: a line's the side's colour, a gap's white (wpb04's double,
	 * every compound style of page-borders-2).  A 3-D style's three bands are the colour and two shades of it, its
	 * lightness (HSL) times 0.44 and 0.35 (wpd21 to wpd24: 4472C4 gives 1C3058 and 162747; one colour measured):
	 * emboss the colour first, engrave the darkest.
	 */
	static String[] colours(STBorder val, int bands, String colour) {
		String[] c = new String[bands];
		if (val == STBorder.THREE_D_EMBOSS || val == STBorder.THREE_D_ENGRAVE) {
			String mid = shade(colour, 0.44), dark = shade(colour, 0.35);
			boolean emboss = val == STBorder.THREE_D_EMBOSS;
			c[0] = emboss ? colour : dark;
			c[1] = mid;
			c[2] = emboss ? dark : colour;
			return c;
		}
		for (int k = 0; k < bands; k++) c[k] = k % 2 == 0 ? colour : "#FFFFFF";
		return c;
	}

	/** #RRGGBB with its HSL lightness times f */
	static String shade(String colour, double f) {
		int rgb = Integer.parseInt(colour.substring(1), 16);
		double r = ((rgb >> 16) & 255) / 255.0, g = ((rgb >> 8) & 255) / 255.0, b = (rgb & 255) / 255.0;
		double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
		double l = (max + min) / 2, d = max - min;
		double s = d == 0 ? 0 : d / (1 - Math.abs(2 * l - 1));
		double h = 0;
		if (d != 0) {
			if (max == r) h = ((g - b) / d) % 6;
			else if (max == g) h = (b - r) / d + 2;
			else h = (r - g) / d + 4;
			h *= 60;
			if (h < 0) h += 360;
		}
		double l2 = l * f;
		double c = (1 - Math.abs(2 * l2 - 1)) * s, x = c * (1 - Math.abs((h / 60) % 2 - 1)), m = l2 - c / 2;
		double[] p = h < 60 ? new double[] { c, x, 0 } : h < 120 ? new double[] { x, c, 0 }
				: h < 180 ? new double[] { 0, c, x } : h < 240 ? new double[] { 0, x, c }
				: h < 300 ? new double[] { x, 0, c } : new double[] { c, 0, x };
		return String.format(Locale.ROOT, "#%02X%02X%02X", (int) Math.round((p[0] + m) * 255),
				(int) Math.round((p[1] + m) * 255), (int) Math.round((p[2] + m) * 255));
	}

	/** Whether a side is there at all: a w:val other than none and nil. */
	static boolean present(CTBorder b) {
		return b != null && b.getVal() != null && b.getVal() != STBorder.NONE && b.getVal() != STBorder.NIL;
	}

	/** w:sz, eighths of a point: absent or 0 read as 2, the narrowest Word offers (not measured). */
	private static int sz(CTBorder b) {
		BigInteger sz = b.getSz();
		return sz == null || sz.signum() <= 0 ? 2 : sz.intValue();
	}

	/** w:space, points (0 to 31) */
	private static double space(CTBorder b) {
		return b.getSpace() == null ? 0 : Math.max(0, b.getSpace().doubleValue());
	}

	/** A side's colour: w:color, black for auto or none. */
	static String colour(CTBorder b) {
		String c = b.getColor();
		if (c == null || c.length() != 6 || "auto".equalsIgnoreCase(c)) return "#000000";
		for (int i = 0; i < 6; i++) {
			if (Character.digit(c.charAt(i), 16) < 0) return "#000000";
		}
		return "#" + c.toUpperCase(Locale.ROOT);
	}

	/** The parts as Word inks them: each cut down to whole dots of a device of this resolution, at least one. */
	static double[] ink(double[] parts, int dpi) {
		double dot = org.docx4j.convert.out.DeviceResolution.gridPt(dpi);
		double[] inked = new double[parts.length];
		for (int i = 0; i < parts.length; i++) {
			inked[i] = Math.max(dot, org.docx4j.convert.out.DeviceResolution.wholeDots(parts[i], dpi));
		}
		return inked;
	}

	/**
	 * A side's bands from its outer edge in.  Word lays a style's bands ({@link #parts}, {@link #colours}) from the top
	 * and from the left on every side, so on the top and left the first is outermost and on the bottom and right
	 * innermost: thinThickSmallGap's thick line is outside on the top and left and inside on the bottom and right
	 * (wpd02), an emboss's colour outside on the top and left and its darkest shade outside on the bottom and right
	 * (wpd21).
	 *
	 * @param topOrLeft whether this is the top or left side
	 * @param shadowSide whether this is the right or bottom side, which w:shadow doubles: a second band of the line,
	 *        outside it (wpd41, a single line; on the top and left w:shadow draws nothing)
	 */
	private static Side side(CTBorder b, int dpi, boolean topOrLeft, boolean shadowSide) {
		if (!present(b)) return null;
		double[] parts = parts(b.getVal(), sz(b));
		if (parts == null) return null;
		parts = ink(parts, dpi);
		String colour = colour(b);
		String[] colours = colours(b.getVal(), parts.length, colour);
		if (!topOrLeft) {
			for (int i = 0, j = parts.length - 1; i < j; i++, j--) {
				double p = parts[i]; parts[i] = parts[j]; parts[j] = p;
				String c = colours[i]; colours[i] = colours[j]; colours[j] = c;
			}
		}
		boolean shadow = shadowSide && b.isShadow() && parts.length == 1;
		if (shadow) {
			parts = new double[] { parts[0], parts[0] };
			colours = new String[] { colour, colour };
		}
		return new Side(parts, colours, colour, foStyle(b.getVal()), shadow);
	}

	/**
	 * The rectangles of a page border on a page: each side between the sides beside it, each corner on its own (CR-101
	 * &#xa7;1).  Sides not drawn (null from {@link #parts}) are treated as absent.
	 *
	 * @param b the section's w:pgBorders
	 * @param page what it is placed from; {@code page.header} and {@code page.footer} are NaN where the page has no
	 *        header (footer) the border surrounds
	 * @param dpi the device the bands are inked on ({@link #ink})
	 */
	static List<Piece> layout(SectPr.PgBorders b, PageBox page, int dpi) {
		List<Piece> out = new ArrayList<Piece>();
		if (b == null) return out;
		Side top = side(b.getTop(), dpi, true, false), left = side(b.getLeft(), dpi, true, false),
				bottom = side(b.getBottom(), dpi, false, true), right = side(b.getRight(), dpi, false, true);
		if (top == null && left == null && bottom == null && right == null) return out;
		boolean fromPage = b.getOffsetFrom() == STPageBorderOffset.PAGE;

		// the edges a side with no side beside it runs to: the text's (wpb10), the header's or footer's where
		// surrounded
		double textTop = Double.isNaN(page.header) ? page.top : page.header;
		double textBottom = page.height - (Double.isNaN(page.footer) ? page.bottom : page.footer);
		double textLeft = page.left, textRight = page.width - page.right;

		if (top != null) {
			double s = space(b.getTop());
			if (fromPage) { top.outer = s; top.inner = s + top.width; }
			else { top.inner = textTop - s; top.outer = top.inner - top.width; }
		}
		if (bottom != null) {
			double s = space(b.getBottom());
			if (fromPage) { bottom.outer = page.height - s; bottom.inner = bottom.outer - bottom.width; }
			else { bottom.inner = textBottom + s; bottom.outer = bottom.inner + bottom.width; }
		}
		if (left != null) {
			double s = space(b.getLeft());
			if (fromPage) { left.outer = s; left.inner = s + left.width; }
			else { left.inner = textLeft - s; left.outer = left.inner - left.width; }
		}
		if (right != null) {
			double s = space(b.getRight());
			if (fromPage) { right.outer = page.width - s; right.inner = right.outer - right.width; }
			else { right.inner = textRight + s; right.outer = right.inner + right.width; }
		}

		// the sides, between the sides beside them; with no side beside, to the text's edge from the text (wpb10,
		// wpd55), to the page's edge from the page (wpd53, wpd54, wpd56)
		double x0 = left != null ? left.hi() : fromPage ? 0 : textLeft;
		double x1 = right != null ? right.lo() : fromPage ? page.width : textRight;
		double y0 = top != null ? top.hi() : fromPage ? 0 : textTop;
		double y1 = bottom != null ? bottom.lo() : fromPage ? page.height : textBottom;
		corner(out, top, left);
		horizontal(out, top, x0, x1);
		corner(out, top, right);
		vertical(out, left, y0, y1);
		vertical(out, right, y0, y1);
		corner(out, bottom, left);
		horizontal(out, bottom, x0, x1);
		corner(out, bottom, right);
		return out;
	}

	private static void horizontal(List<Piece> out, Side s, double x0, double x1) {
		if (s == null || x1 <= x0) return;
		for (int k = 0; k < s.parts.length; k++) {
			double[] y = s.band(k);
			out.add(new Piece(x0, y[0], x1 - x0, y[1] - y[0], s.bandColour(k), s.style, true));
		}
	}

	private static void vertical(List<Piece> out, Side s, double y0, double y1) {
		if (s == null || y1 <= y0) return;
		for (int k = 0; k < s.parts.length; k++) {
			double[] x = s.band(k);
			out.add(new Piece(x[0], y0, x[1] - x[0], y1 - y0, s.bandColour(k), s.style, false));
		}
	}

	/**
	 * The corner of a horizontal side h and a vertical side v, where both are there.  Of two sides with as many bands,
	 * an L of each band, band k of the one meeting band k of the other whatever their widths (wpb04's double, wpd02's
	 * thinThick, whose thick top meets a thin right; a single line's corner is the square, twice, as Word draws it); a
	 * dashed or dotted corner is a solid square (wpb05).  Of two sides of different bands, the horizontal side's bands
	 * across it (wpd40).
	 */
	private static void corner(List<Piece> out, Side h, Side v) {
		if (h == null || v == null) return;
		// a shadow turns a corner only where both sides have one (wpd41's bottom right); elsewhere the side meets its
		// neighbour as it would without it
		if (h.shadow != v.shadow) {
			h = h.withoutShadow();
			v = v.withoutShadow();
		}
		if (h.style != null || v.style != null) {
			out.add(new Piece(v.lo(), h.lo(), v.hi() - v.lo(), h.hi() - h.lo(), h.colour, null, true));
			return;
		}
		if (h.parts.length == v.parts.length) {
			for (int k = 0; k < h.parts.length; k++) {
				double[] hb = h.band(k), vb = v.band(k);
				// the vertical leg: v's band k, from h's band k's outer edge to h's inner edge
				double hOuter = h.dir() > 0 ? hb[0] : hb[1];
				out.add(new Piece(vb[0], Math.min(hOuter, h.inner), vb[1] - vb[0], Math.abs(h.inner - hOuter),
						v.bandColour(k), null, false));
				// the horizontal leg: h's band k, from v's band k's outer edge to v's inner edge
				double vOuter = v.dir() > 0 ? vb[0] : vb[1];
				out.add(new Piece(Math.min(vOuter, v.inner), hb[0], Math.abs(v.inner - vOuter), hb[1] - hb[0],
						h.bandColour(k), null, true));
			}
			return;
		}
		for (int k = 0; k < h.parts.length; k++) {
			double[] y = h.band(k);
			out.add(new Piece(v.lo(), y[0], v.hi() - v.lo(), y[1] - y[0], h.bandColour(k), null, true));
		}
	}

	// ------------------------------------------------------------------ page masters

	/** A merged part's page-sequence-master, {@code s<section>-p<part>} (LayoutMasterSetBuilder.addPartMasters) */
	private static final Pattern PART = Pattern.compile("s(\\d+)-p(\\d+)");

	/**
	 * Gives the page masters of each section whose page border is drawn a side region for it, and records what is
	 * drawn there for {@link #staticContent}.  Called on the finished masters, after the extents and the mirrored
	 * twins: a section with {@code w:display} firstPage or notFirstPage and no first-page master gets a first-page twin
	 * of each master it has (a copy, its extents and region names kept, {@code <master>-first}), chosen by
	 * {@code page-position="first"} before the others (CR-101 D4).
	 */
	static void addToMasters(LayoutMasterSet lms, AbstractWmlConversionContext context) {
		if (!(context instanceof FOConversionContext)) return;
		Map<ConversionSectionWrapper, Map<String, List<Piece>>> record =
				((FOConversionContext) context).getPageBorderRegions();
		record.clear();
		if (!enabled()) return;

		boolean gutterAtTop = LayoutMasterSetBuilder.settingIsOn(context, "gutterAtTop");
		boolean mirrorMargins = LayoutMasterSetBuilder.settingIsOn(context, "mirrorMargins");
		boolean[] notSurround = notSurround(context);
		int dpi = inkDpi(context);

		List<Object> items = lms.getSimplePageMasterOrPageSequenceMaster();
		Map<String, SimplePageMaster> byName = new HashMap<String, SimplePageMaster>();
		for (Object o : items) {
			if (o instanceof SimplePageMaster) byName.put(((SimplePageMaster) o).getMasterName(), (SimplePageMaster) o);
		}
		List<Object> added = new ArrayList<Object>();
		List<ConversionSectionWrapper> sections = context.getSections().getList();
		for (int i = 0; i < sections.size(); i++) {
			ConversionSectionWrapper section = sections.get(i);
			String sectionName = "s" + (i + 1);
			Map<String, List<Piece>> regions = new LinkedHashMap<String, List<Piece>>();
			for (Object o : items) {
				if (!(o instanceof PageSequenceMaster)) continue;
				PageSequenceMaster psm = (PageSequenceMaster) o;
				Integer part = null;
				if (!sectionName.equals(psm.getMasterName())) {
					Matcher m = PART.matcher(psm.getMasterName());
					if (!m.matches() || !m.group(1).equals(String.valueOf(i + 1))) continue;
					part = Integer.valueOf(m.group(2));
				}
				SectPr sectPr = part == null ? ownSectPr(section) : section.getPartSectPrs().get(part);
				if (sectPr == null || sectPr.getPgBorders() == null) continue;
				SectPr.PgBorders b = sectPr.getPgBorders();
				reportUnsupported((FOConversionContext) context, b,
						part == null ? "section " + (i + 1) : "section " + (i + 1) + ", part " + part);
				if (!drawn(b)) continue;
				HeaderFooterPolicy hf = part == null ? section.getHeaderFooterPolicy()
						: section.getPartHeaderFooterPolicies().containsKey(part)
								? section.getPartHeaderFooterPolicies().get(part) : section.getHeaderFooterPolicy();
				STPageBorderDisplay display = b.getDisplay() == null ? STPageBorderDisplay.ALL_PAGES : b.getDisplay();
				boolean front = b.getZOrder() != STPageBorderZOrder.BACK;
				for (Object alt : psm.getSinglePageMasterReferenceOrRepeatablePageMasterReferenceOrRepeatablePageMasterAlternatives()) {
					if (!(alt instanceof RepeatablePageMasterAlternatives)) continue;
					List<ConditionalPageMasterReference> refs =
							((RepeatablePageMasterAlternatives) alt).getConditionalPageMasterReference();
					boolean hasFirst = false;
					for (ConditionalPageMasterReference ref : refs) {
						if (ref.getPagePosition() == PagePositionType.FIRST) hasFirst = true;
					}
					// a merged part's first page is the one it begins on, which its first line opens only where it
					// begins a page: no twin for it (round page-borders-cont's wpc06 and wpc07)
					if (part == null && !hasFirst && display != STPageBorderDisplay.ALL_PAGES) {
						List<ConditionalPageMasterReference> twins = new ArrayList<ConditionalPageMasterReference>();
						for (ConditionalPageMasterReference ref : refs) {
							SimplePageMaster src = byName.get(ref.getMasterReference());
							if (src == null) continue;
							String name = src.getMasterName() + FIRST_SUFFIX;
							if (!byName.containsKey(name)) {
								SimplePageMaster copy = LayoutMasterSetBuilder.copyOf(src, name, false);
								added.add(copy);
								byName.put(name, copy);
							}
							ConditionalPageMasterReference twin = getFactory().createConditionalPageMasterReference();
							twin.setMasterReference(name);
							twin.setPagePosition(PagePositionType.FIRST);
							twin.setOddOrEven(ref.getOddOrEven());
							twins.add(twin);
						}
						refs.addAll(0, twins);
					}
					for (ConditionalPageMasterReference ref : refs) {
						boolean first = ref.getPagePosition() == PagePositionType.FIRST;
						if (display == STPageBorderDisplay.FIRST_PAGE && !first) continue;
						if (display == STPageBorderDisplay.NOT_FIRST_PAGE && first) continue;
						SimplePageMaster spm = byName.get(ref.getMasterReference());
						if (spm == null) continue;
						String region = REGION_PREFIX + spm.getMasterName();
						if (regions.containsKey(region)) continue;
						String kind = kind(spm.getMasterName(), psm.getMasterName());
						boolean evenPage = "evenpage".equals(kind) || spm.getMasterName().contains("-mirrored");
						PageBox box = pageBox(section, sectPr, gutterAtTop, mirrorMargins, evenPage,
								hasHeader(hf, kind) && !notSurround[0], hasFooter(hf, kind) && !notSurround[1]);
						regions.put(region, layout(b, box, dpi));
						addRegion(spm, region, front);
					}
				}
			}
			if (!regions.isEmpty()) record.put(section, regions);
		}
		items.addAll(added);
	}

	/** The w:sectPr the page-sequence's own masters stand for: a merged run's first part's, else the section's. */
	private static SectPr ownSectPr(ConversionSectionWrapper section) {
		SectPr first = section.getFirstPartSectPr();
		return first != null ? first : section.getSectPr();
	}

	/** Whether anything of this border is drawn. */
	private static boolean drawn(SectPr.PgBorders b) {
		for (CTBorder s : new CTBorder[] { b.getTop(), b.getLeft(), b.getBottom(), b.getRight() }) {
			if (present(s) && parts(s.getVal(), sz(s)) != null) return true;
		}
		return false;
	}

	/** Reports, once for the section, each style not drawn (CR-101 D1: art borders are reported), each drawn dashed
	 *  where Word draws it otherwise, and a shadow not drawn (one on a side of several bands). */
	private static void reportUnsupported(FOConversionContext context, SectPr.PgBorders b, String where) {
		// once a conversion: a two-pass conversion builds its masters twice
		if (!context.getPageBordersReported().add(where)) return;
		java.util.Set<String> styles = new java.util.TreeSet<String>(), approx = new java.util.TreeSet<String>();
		boolean shadow = false;
		CTBorder[] sides = { b.getTop(), b.getLeft(), b.getBottom(), b.getRight() };
		for (int i = 0; i < 4; i++) {
			CTBorder s = sides[i];
			if (!present(s)) continue;
			double[] parts = parts(s.getVal(), sz(s));
			if (parts == null) styles.add(s.getVal().value());
			else if (approximate(s.getVal())) approx.add(s.getVal().value());
			if (parts != null && parts.length > 1 && s.isShadow() && i >= 2) shadow = true;
		}
		if (!styles.isEmpty()) {
			ConversionReport.warnLeftOut(log, UNSUPPORTED, where + ": a page border in " + String.join(", ", styles)
					+ ", not drawn" + (artOnly(styles) ? " (an art border)" : ""));
		}
		if (!approx.isEmpty()) {
			ConversionReport.warn(log, APPROXIMATE, where + ": a page border in " + String.join(", ", approx)
					+ ", drawn dashed");
		}
		if (shadow) {
			ConversionReport.warn(log, APPROXIMATE, where + ": a page border's shadow (w:shadow) on a side of several"
					+ " lines, drawn without it");
		}
	}

	/** Whether these styles are all art borders: none is a line style BorderLines knows, nor a wave. */
	private static boolean artOnly(java.util.Set<String> styles) {
		for (String s : styles) {
			STBorder v = STBorder.fromValue(s);
			if (BorderLines.parts(v, 8) != null || v == STBorder.WAVE || v == STBorder.DOUBLE_WAVE) return false;
		}
		return true;
	}

	/** The device Word inks on: Word for Mac's own 300 dpi under the mac target, else the stated device's
	 *  ({@link org.docx4j.convert.out.DeviceResolution}, 300 unless set). */
	static int inkDpi(AbstractWmlConversionContext context) {
		boolean mac = context.getConversionSettings() instanceof org.docx4j.convert.out.FOSettings
				&& org.docx4j.convert.out.fo.comments.CommentMarkup.target(
						(org.docx4j.convert.out.FOSettings) context.getConversionSettings())
						== org.docx4j.convert.out.fo.comments.MarkupGeometry.Target.MAC;
		return mac ? org.docx4j.convert.out.DeviceResolution.DEFAULT_DPI : org.docx4j.convert.out.DeviceResolution.dpi();
	}

	/** bordersDoNotSurroundHeader, bordersDoNotSurroundFooter (w:settings) */
	private static boolean[] notSurround(AbstractWmlConversionContext context) {
		boolean[] r = new boolean[2];
		try {
			org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart dsp =
					context.getWmlPackage().getMainDocumentPart().getDocumentSettingsPart();
			if (dsp == null || dsp.getContents() == null) return r;
			org.docx4j.wml.CTSettings settings = dsp.getContents();
			r[0] = settings.getBordersDoNotSurroundHeader() != null && settings.getBordersDoNotSurroundHeader().isVal();
			r[1] = settings.getBordersDoNotSurroundFooter() != null && settings.getBordersDoNotSurroundFooter().isVal();
		} catch (Exception e) {
			log.debug("settings not read for the page borders: " + e.getMessage());
		}
		return r;
	}

	/** A master's kind (firstpage, evenpage, default, simple), from its name: the page-sequence-master's name, a
	 *  hyphen, the kind, then -mirrored and -first where it is a twin. */
	static String kind(String master, String psm) {
		String k = master;
		if (k.endsWith(FIRST_SUFFIX)) k = k.substring(0, k.length() - FIRST_SUFFIX.length());
		if (k.endsWith("-mirrored")) k = k.substring(0, k.length() - "-mirrored".length());
		return k.startsWith(psm + "-") ? k.substring(psm.length() + 1) : k;
	}

	/** Whether a page of this kind has a header part: a real one, empty or not (wpd46 surrounds an empty one), not the
	 *  dummy docx4j invents for a title page with no first header (wpd61: Word surrounds no header there). */
	private static boolean hasHeader(HeaderFooterPolicy hf, String kind) {
		if (hf == null) return false;
		switch (kind) {
		case "firstpage": return !HeaderFooterPolicy.isAbsent(hf.getFirstHeader());
		case "evenpage": return !HeaderFooterPolicy.isAbsent(hf.getEvenHeader());
		case "default": return !HeaderFooterPolicy.isAbsent(hf.getDefaultHeader());
		default: return false;
		}
	}

	private static boolean hasFooter(HeaderFooterPolicy hf, String kind) {
		if (hf == null) return false;
		switch (kind) {
		case "firstpage": return !HeaderFooterPolicy.isAbsent(hf.getFirstFooter());
		case "evenpage": return !HeaderFooterPolicy.isAbsent(hf.getEvenFooter());
		case "default": return !HeaderFooterPolicy.isAbsent(hf.getDefaultFooter());
		default: return false;
		}
	}

	/** What a page of this section, with this w:sectPr's margins, places its border from. */
	static PageBox pageBox(ConversionSectionWrapper section, SectPr sectPr, boolean gutterAtTop, boolean mirrorMargins,
			boolean evenPage, boolean surroundHeader, boolean surroundFooter) {
		PageDimensions run = section.getPageDimensions();
		SectPr.PgMar pgMar = sectPr.getPgMar() != null ? sectPr.getPgMar() : run.getPgMar();
		PageDimensions dims = new PageDimensions(run.getPgSz(), pgMar);
		double width = run.getPgSz().getW().intValue() / 20.0;
		double height = run.getPgSz().getH().intValue() / 20.0;
		int[] lr = LayoutMasterSetBuilder.horizontalMarginsTwips(dims, gutterAtTop, mirrorMargins, evenPage);
		int top = Math.abs(twips(pgMar.getTop(), 1440)) + (gutterAtTop ? dims.getGutter() : 0);
		int bottom = Math.abs(twips(pgMar.getBottom(), 1440));
		return new PageBox(width, height, lr[0] / 20.0, lr[1] / 20.0, top / 20.0, bottom / 20.0,
				surroundHeader ? dims.getHeaderMargin() / 20.0 : Double.NaN,
				surroundFooter ? dims.getFooterMargin() / 20.0 : Double.NaN);
	}

	private static int twips(BigInteger v, int absent) {
		return v == null ? absent : v.intValue();
	}

	/** The side region the border is drawn in, extent 0: start (painted before the body) for back, end for front. */
	private static void addRegion(SimplePageMaster spm, String name, boolean front) {
		if (front) {
			RegionEnd r = getFactory().createRegionEnd();
			r.setRegionName(name);
			r.setExtent("0pt");
			spm.setRegionEnd(r);
		} else {
			RegionStart r = getFactory().createRegionStart();
			r.setRegionName(name);
			r.setExtent("0pt");
			spm.setRegionStart(r);
		}
	}

	private static ObjectFactory getFactory() {
		if (factory == null) factory = new ObjectFactory();
		return factory;
	}

	// ------------------------------------------------------------------ static content

	/** The current section's page borders' static content, for docx2fo.xslt; empty where there are none. */
	public static DocumentFragment staticContent(FOConversionContext context) {
		return staticContent(context, context.getSections().getCurrentSection());
	}

	/**
	 * A section's page borders' static content: an {@code fo:static-content} for each region {@link #addToMasters}
	 * gave its masters, holding a fixed {@code fo:block-container} for each rectangle.  Empty where there are none.
	 */
	public static DocumentFragment staticContent(FOConversionContext context, ConversionSectionWrapper section) {
		Document doc = XmlUtils.getNewDocumentBuilder().newDocument();
		DocumentFragment frag = doc.createDocumentFragment();
		Map<String, List<Piece>> regions = section == null ? null : context.getPageBorderRegions().get(section);
		if (regions == null) return frag;
		for (Map.Entry<String, List<Piece>> region : regions.entrySet()) {
			Element sc = doc.createElementNS(FO_NS, "fo:static-content");
			sc.setAttribute("flow-name", region.getKey());
			for (Piece p : region.getValue()) {
				sc.appendChild(container(doc, p));
			}
			frag.appendChild(sc);
		}
		return frag;
	}

	/**
	 * A fixed block-container drawing one piece.  A fill is the container's background.  A dashed or dotted rule is
	 * the container's border on one side, which FOP draws outside a fixed container's content rectangle (measured:
	 * {@code top="20pt"} with a 1.5pt border-top strokes 18.5 to 20), so the content rectangle is placed at the
	 * rule's far edge, 0 thick.
	 */
	private static Element container(Document doc, Piece p) {
		Element bc = doc.createElementNS(FO_NS, "fo:block-container");
		bc.setAttribute("absolute-position", "fixed");
		if (p.style == null) {
			bc.setAttribute("left", pt(p.x));
			bc.setAttribute("top", pt(p.y));
			bc.setAttribute("width", pt(p.w));
			bc.setAttribute("height", pt(p.h));
			bc.setAttribute("background-color", p.colour);
		} else if (p.horizontal) {
			bc.setAttribute("left", pt(p.x));
			bc.setAttribute("top", pt(p.y + p.h));
			bc.setAttribute("width", pt(p.w));
			bc.setAttribute("height", "0pt");
			bc.setAttribute("border-top", pt(p.h) + " " + p.style + " " + p.colour);
		} else {
			bc.setAttribute("left", pt(p.x + p.w));
			bc.setAttribute("top", pt(p.y));
			bc.setAttribute("width", "0pt");
			bc.setAttribute("height", pt(p.h));
			bc.setAttribute("border-left", pt(p.w) + " " + p.style + " " + p.colour);
		}
		bc.appendChild(doc.createElementNS(FO_NS, "fo:block"));
		return bc;
	}

	/** A length in points, to the thousandth */
	static String pt(double v) {
		String s = String.format(Locale.ROOT, "%.3f", v);
		s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
		return ("-0".equals(s) ? "0" : s) + "pt";
	}
}
