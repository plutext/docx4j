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
package org.docx4j.model.shapes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.vml.CTFill;
import org.docx4j.vml.CTShadow;
import org.docx4j.vml.CTShape;
import org.docx4j.vml.CTShapetype;
import org.docx4j.vml.CTStroke;
import org.docx4j.vml.STFillType;
import org.docx4j.vml.STShadowType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A VML shape's paint ({@code fillcolor}, {@code v:fill}, {@code strokecolor}, {@code v:stroke}, {@code v:shadow}) read
 * as Word draws it (CR-086 phase 2, phase 0 findings section 2): its fill and line as DrawingML's, which
 * docx4j-chart-render's {@code ShapeRenderer} paints as it paints a DrawingML shape's where Word draws the two alike
 * (D3), a picture fill, and its shadows. VML WordArt ({@link VmlWordArt}) shares the reading.
 * <ul>
 * <li>Fill: {@code v:fill color} over {@code fillcolor}, white by default; {@code opacity}; a gradient as CR-083 phase 4
 * measured for WordArt; a {@code tile}, {@code frame} or {@code pattern} picture ({@link Picture}).</li>
 * <li>Line: {@code v:stroke color} over {@code strokecolor}, black by default; the weight's EMU reading, drawn at least
 * {@link VmlShapes#THINNEST_LINE} (D11); {@code dashstyle} as DrawingML's {@code a:prstDash} (Word's arrays are its
 * presets', a custom array drawn {@code shortdash}); the join the stroke states, else round, but mitred on a
 * {@code v:rect} and a {@code v:arc}; the cap the stroke states, else flat; {@code linestyle} as a compound line; the
 * arrowheads as DrawingML's at the sizes Word draws ({@code block} triangle, {@code classic} stealth, {@code open}
 * arrow).</li>
 * <li>Shadows: copies of the shape's outline under it ({@link Shadow}): offset 2 pt by default, a percentage of the
 * shape's size, colour 808080; {@code double} and {@code emboss} two; a {@code perspective} one not drawn and reported
 * ({@link #SHADOW}).</li>
 * </ul>
 *
 * @since 17.3.7
 */
public final class VmlPaint {

	private static final Logger log = LoggerFactory.getLogger(VmlPaint.class);

	/** A {@code pattern} fill drawn from its picture where Word's cell isn't known, or a picture fill with no picture, in its colour (CR-086 D6) */
	public static final String FILL = "render.shape.vml_fill";

	/** A line not drawn as Word draws it (CR-086 D6) */
	public static final String LINE = "render.shape.vml_line";

	/** A shadow not drawn: {@code perspective} (CR-086 D6) */
	public static final String SHADOW = "render.shape.vml_shadow";

	/** {@code o:extrusion} on: drawn flat (CR-086 D6, D9) */
	public static final String THREE_D = "render.shape.vml_3d";

	/** A VML element this CR doesn't draw: ink, an OLE shape without a picture, a host control's shell (CR-086 D6, D10) */
	public static final String NOT_DRAWN = "render.shape.vml_not_drawn";

	private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";

	/** A picture fill ({@code v:fill type} {@code tile}, {@code pattern} or {@code frame}), drawn by the renderer. */
	public static final class Picture {
		/** The kinds Word draws. */
		public enum Kind {
			/** the picture repeated at its own size (0.75 pt a pixel) or {@code size}, from the shape's top left less {@code origin} */
			TILE,
			/** the picture tiled in two colours, its dark pixels {@code color}, its light ones {@code color2} */
			PATTERN,
			/** the picture over the fill: stretched to the box, or by {@code aspect} covering it or fitted in it, centred */
			FRAME
		}

		private final Kind kind;
		private final String relId;
		private final double sizeW, sizeH, originX, originY;
		private final String aspect, colour, colour2;
		private final double opacity;

		Picture(Kind kind, String relId, double sizeW, double sizeH, double originX, double originY, String aspect, String colour,
				String colour2, double opacity) {
			this.kind = kind;
			this.relId = relId;
			this.sizeW = sizeW;
			this.sizeH = sizeH;
			this.originX = originX;
			this.originY = originY;
			this.aspect = aspect;
			this.colour = colour;
			this.colour2 = colour2;
			this.opacity = opacity;
		}

		public Kind getKind() {
			return kind;
		}

		/** The picture's relationship id from the part ({@code r:id}, else {@code o:relid}) */
		public String getRelId() {
			return relId;
		}

		/** A tile's width in points ({@code size}), NaN for the picture's own */
		public double getSizeWidth() {
			return sizeW;
		}

		/** A tile's height in points ({@code size}), NaN for the picture's own */
		public double getSizeHeight() {
			return sizeH;
		}

		/** A tile's {@code origin} across, a fraction of the tile: the tiles start that far left of the box */
		public double getOriginX() {
			return originX;
		}

		/** A tile's {@code origin} down, a fraction of the tile */
		public double getOriginY() {
			return originY;
		}

		/** A frame's {@code aspect}: {@code ignore} (stretched), {@code atLeast} (covering the box), {@code atMost} (fitted in it) */
		public String getAspect() {
			return aspect;
		}

		/** The fill's colour, hex: a pattern's dark pixels */
		public String getColour() {
			return colour;
		}

		/** A pattern's light pixels' colour, hex ({@code color2}, white by default) */
		public String getColour2() {
			return colour2;
		}

		public double getOpacity() {
			return opacity;
		}
	}

	/** One shadow: the shape's outline, filled (stroked, where the shape has no fill), moved on the page, under it. */
	public static final class Shadow {
		private final double dx, dy, opacity;
		private final String rgb;

		Shadow(double dx, double dy, String rgb, double opacity) {
			this.dx = dx;
			this.dy = dy;
			this.rgb = rgb;
			this.opacity = opacity;
		}

		/** Across, in points */
		public double getDx() {
			return dx;
		}

		/** Down, in points */
		public double getDy() {
			return dy;
		}

		/** Hex */
		public String getRgb() {
			return rgb;
		}

		public double getOpacity() {
			return opacity;
		}
	}

	private final Object fill;
	private final Picture picture;
	private final org.docx4j.dml.CTLineProperties line;
	private final List<Shadow> shadows;
	private final List<String> problems;
	private final boolean joinStated;

	private VmlPaint(Object fill, Picture picture, org.docx4j.dml.CTLineProperties line, List<Shadow> shadows, List<String> problems,
			boolean joinStated) {
		this.joinStated = joinStated;
		this.fill = fill;
		this.picture = picture;
		this.line = line;
		this.shadows = Collections.unmodifiableList(shadows);
		this.problems = Collections.unmodifiableList(problems);
	}

	/**
	 * The fill, as DrawingML's ({@code a:solidFill}, {@code a:gradFill}); null where the shape isn't filled, and where its
	 * fill is a tile or a pattern, which is the picture's alone ({@link #getPicture()}). Under a frame's picture.
	 */
	public Object getFill() {
		return fill;
	}

	/** The picture fill, over {@link #getFill()}; null for none */
	public Picture getPicture() {
		return picture;
	}

	/** The line, as DrawingML's {@code a:ln}; null where the shape isn't stroked */
	public org.docx4j.dml.CTLineProperties getLine() {
		return line;
	}

	/** The shadows, in the order Word paints them, under the shape */
	public List<Shadow> getShadows() {
		return shadows;
	}

	/**
	 * Whether the stroke states its join ({@code v:stroke joinstyle}, the shape's or its shapetype's): where it doesn't,
	 * Word mitres a rectangle's corners whatever the shape's default (vs11-26, -33)
	 */
	public boolean isJoinStated() {
		return joinStated;
	}

	/** What isn't drawn as Word draws it, a code each ({@link #FILL}, {@link #LINE}, {@link #SHADOW}, {@link #THREE_D}) */
	public List<String> getProblems() {
		return problems;
	}

	/**
	 * The shape's paint.
	 *
	 * @param w its width in points (a shadow's percentage offset is of it)
	 * @param h its height
	 */
	public static VmlPaint of(VmlShapes.Resolved r, double w, double h) {
		List<String> problems = new ArrayList<String>();
		String fillRgb = fillColour(r);
		Object fill = null;
		Picture picture = null;
		if (r.isFilled()) {
			STFillType type = r.child(CTFill.class, CTFill::getType);
			if (type == STFillType.TILE || type == STFillType.PATTERN || type == STFillType.FRAME) {
				picture = picture(r, type, fillRgb);
				if (picture == null) {
					// no picture to draw: the fill's colour, as before
					add(problems, FILL);
					fill = solid(fillRgb, opacity(r));
				} else if (type == STFillType.FRAME) {
					// Word fills the shape first, then draws the picture over it (vs13-36 to -39)
					fill = solid(fillRgb, opacity(r));
				} else if (type == STFillType.PATTERN) {
					add(problems, FILL); // Word's pattern cell isn't the picture's (vs13-32): drawn from the picture
				}
			} else {
				fill = fill(r, fillRgb, problems, FILL);
			}
		}
		org.docx4j.dml.CTLineProperties line = line(r, fillRgb, problems, LINE, true);
		List<Shadow> shadows = new ArrayList<Shadow>();
		for (double[] s : shadows(r, w, h)) {
			shadows.add(new Shadow(s[0], s[1], String.format("%06X", (int) s[2]), s[3]));
		}
		if (r.has(CTShadow.class) && VmlShapes.isTrue(r.child(CTShadow.class, CTShadow::getOn))
				&& r.child(CTShadow.class, CTShadow::getType) == STShadowType.PERSPECTIVE) {
			add(problems, SHADOW);
		}
		if (r.has(org.docx4j.vml.officedrawing.CTExtrusion.class)) {
			org.docx4j.vml.officedrawing.STTrueFalse on = r.child(org.docx4j.vml.officedrawing.CTExtrusion.class,
					org.docx4j.vml.officedrawing.CTExtrusion::getOn);
			if (on == org.docx4j.vml.officedrawing.STTrueFalse.T || on == org.docx4j.vml.officedrawing.STTrueFalse.TRUE) add(problems, THREE_D);
		}
		return new VmlPaint(fill, picture, line, shadows, problems, r.child(CTStroke.class, CTStroke::getJoinstyle) != null);
	}

	private static void add(List<String> problems, String code) {
		if (!problems.contains(code)) problems.add(code);
	}

	// ------------------------------------------------------------------ the fill

	/** The fill's colour, hex: {@code v:fill color}, else {@code fillcolor}, else VML's default, white */
	public static String fillColour(VmlShapes.Resolved r) {
		String c = r.child(CTFill.class, CTFill::getColor);
		if (c == null) c = r.getFillcolor();
		String rgb = VmlColours.rgb(c == null ? "white" : c);
		return rgb == null ? "FFFFFF" : rgb;
	}

	/** The fill's opacity: {@code v:fill opacity}, else the shape's {@code opacity}, else 1 */
	static double opacity(VmlShapes.Resolved r) {
		double opacity = number(r.child(CTFill.class, CTFill::getOpacity), Double.NaN);
		if (Double.isNaN(opacity)) opacity = number(r.attribute(CTShape::getOpacity, CTShapetype::getOpacity), 1);
		return Math.max(0, Math.min(1, opacity));
	}

	/**
	 * {@code v:fill} as a DrawingML fill: none, solid, or a gradient (as Word draws one on WordArt: cr083-phase4's wv45;
	 * on a shape vs13-13 to -31 alike); a picture fill in its colour, reported by {@code pictureCode}.
	 */
	static Object fill(VmlShapes.Resolved r, String rgb, List<String> problems, String pictureCode) {
		if (!r.isFilled()) return new org.docx4j.dml.CTNoFillProperties();
		double opacity = opacity(r);
		STFillType type = r.child(CTFill.class, CTFill::getType);
		if (type == STFillType.GRADIENT || type == STFillType.GRADIENT_RADIAL) {
			String rgb2 = VmlColours.rgb(r.child(CTFill.class, CTFill::getColor2), rgb);
			if (rgb2 == null) rgb2 = "FFFFFF";
			double opacity2 = number(r.child(CTFill.class, CTFill::getOpacity2), opacity);
			double focus = number(r.child(CTFill.class, CTFill::getFocus), 0);
			if (Math.abs(focus) > 1) focus /= 100; // "50" as well as "50%"
			org.docx4j.vml.STFillMethod method = r.child(CTFill.class, CTFill::getMethod);
			boolean sigma = method != org.docx4j.vml.STFillMethod.NONE && method != org.docx4j.vml.STFillMethod.LINEAR;
			List<double[]> stops = VmlWordArt.stops(VmlWordArt.run(r.child(CTFill.class, CTFill::getColors), rgb, opacity, rgb2, opacity2),
					focus, sigma);
			StringBuilder x = new StringBuilder("<a:gradFill xmlns:a=\"" + A + "\" rotWithShape=\"1\"><a:gsLst>");
			for (double[] s : stops) {
				x.append("<a:gs pos=\"").append(Math.round(s[0] * 100000)).append("\">")
						.append(srgb(String.format("%06X", (int) s[1]), s[2])).append("</a:gs>");
			}
			x.append("</a:gsLst>");
			if (type == STFillType.GRADIENT_RADIAL) {
				x.append("<a:path path=\"circle\"><a:fillToRect l=\"50000\" t=\"50000\" r=\"50000\" b=\"50000\"/></a:path>");
			} else {
				java.math.BigDecimal angle = r.child(CTFill.class, CTFill::getAngle);
				double vml = angle == null ? 0 : angle.doubleValue();
				double ang = ((90 - vml) % 360 + 360) % 360; // 0 blends down (wv45-09), counterclockwise positive
				// the angle in the box's own square, as Word draws it (wv45-10: 45 degrees in a 2:1 box at 63.4 on the page)
				x.append("<a:lin ang=\"").append(Math.round(ang * 60000)).append("\" scaled=\"1\"/>");
			}
			x.append("</a:gradFill>");
			Object g = read(x.toString(), org.docx4j.dml.CTGradientFillProperties.class);
			if (g != null) return g;
		} else if (type == STFillType.TILE || type == STFillType.PATTERN || type == STFillType.FRAME) {
			if (!problems.contains(pictureCode)) problems.add(pictureCode);
		}
		return solid(rgb, opacity);
	}

	private static Object solid(String rgb, double opacity) {
		return read("<a:solidFill xmlns:a=\"" + A + "\">" + srgb(rgb, opacity) + "</a:solidFill>", org.docx4j.dml.CTSolidColorFillProperties.class);
	}

	/** The picture fill, or null where it names no picture */
	private static Picture picture(VmlShapes.Resolved r, STFillType type, String fillRgb) {
		String id = r.child(CTFill.class, CTFill::getId);
		if (id == null || id.trim().isEmpty()) id = r.child(CTFill.class, CTFill::getRelid);
		if (id == null || id.trim().isEmpty()) return null;
		double sw = Double.NaN, sh = Double.NaN;
		String size = r.child(CTFill.class, CTFill::getSize);
		if (size != null) {
			String[] p = size.split(",", -1);
			sw = VmlShapes.length(p[0], Double.NaN);
			sh = p.length > 1 ? VmlShapes.length(p[1], Double.NaN) : sw;
			if (!(sw > 0) || !(sh > 0)) sw = sh = Double.NaN;
		}
		double ox = 0, oy = 0;
		String origin = r.child(CTFill.class, CTFill::getOrigin);
		if (origin != null) {
			String[] p = origin.split(",", -1);
			ox = number(p[0], 0);
			oy = p.length > 1 ? number(p[1], 0) : 0;
		}
		org.docx4j.vml.STImageAspect aspect = r.child(CTFill.class, CTFill::getAspect);
		String c2 = VmlColours.rgb(r.child(CTFill.class, CTFill::getColor2), fillRgb);
		Picture.Kind kind = type == STFillType.TILE ? Picture.Kind.TILE : type == STFillType.PATTERN ? Picture.Kind.PATTERN : Picture.Kind.FRAME;
		return new Picture(kind, id.trim(), sw, sh, finite(ox), finite(oy), aspect == null ? "ignore" : aspect.value(), fillRgb,
				c2 == null ? "FFFFFF" : c2, opacity(r));
	}

	private static double finite(double v) {
		return Double.isFinite(v) ? v : 0;
	}

	// ------------------------------------------------------------------ the line

	/**
	 * {@code v:stroke} as a DrawingML outline, or null where it isn't stroked.
	 *
	 * @param lineCode reports a line drawn otherwise than Word draws it
	 * @param shape a shape's line (CR-086 phase 0's rules: the thinnest line, the joins, compound lines and arrowheads);
	 *        false for WordArt's glyphs (CR-083 phase 4: a compound line drawn single, the join round)
	 */
	static org.docx4j.dml.CTLineProperties line(VmlShapes.Resolved r, String fillRgb, List<String> problems, String lineCode, boolean shape) {
		if (!r.isStroked()) return null;
		String c = r.child(CTStroke.class, CTStroke::getColor);
		if (c == null) c = r.getStrokecolor();
		String rgb = VmlColours.rgb(c == null ? "black" : c, fillRgb);
		if (rgb == null) rgb = "000000";
		double opacity = Math.max(0, Math.min(1, number(r.child(CTStroke.class, CTStroke::getOpacity), 1)));
		double pt = r.strokeWeightPt();
		if (shape) pt = Math.max(pt, VmlShapes.THINNEST_LINE); // Word's thinnest line (vs14-07, -09, -10)
		long w = Math.round(pt * 12700);
		org.docx4j.vml.STStrokeLineStyle ls = r.child(CTStroke.class, CTStroke::getLinestyle);
		String cmpd = "sng";
		if (ls != null && ls != org.docx4j.vml.STStrokeLineStyle.SINGLE) {
			if (shape) {
				cmpd = compound(ls);
			} else if (!problems.contains(lineCode)) {
				problems.add(lineCode); // a compound line: drawn single
			}
		}
		org.docx4j.vml.STStrokeJoinStyle join = r.child(CTStroke.class, CTStroke::getJoinstyle);
		org.docx4j.vml.STStrokeEndCap cap = r.child(CTStroke.class, CTStroke::getEndcap);
		String capAttr = cap == org.docx4j.vml.STStrokeEndCap.ROUND ? "rnd" : cap == org.docx4j.vml.STStrokeEndCap.SQUARE ? "sq" : "flat";
		StringBuilder x = new StringBuilder("<a:ln xmlns:a=\"" + A + "\" w=\"" + w + "\" cap=\"" + capAttr + "\"");
		if (!"sng".equals(cmpd)) x.append(" cmpd=\"").append(cmpd).append('"');
		x.append('>');
		x.append("<a:solidFill>").append(srgb(rgb, opacity)).append("</a:solidFill>");
		x.append("<a:prstDash val=\"").append(dash(r.child(CTStroke.class, CTStroke::getDashstyle), shape)).append("\"/>");
		if (join == null && shape) join = defaultJoin(r);
		if (join == org.docx4j.vml.STStrokeJoinStyle.BEVEL) x.append("<a:bevel/>");
		else if (join == org.docx4j.vml.STStrokeJoinStyle.MITER) x.append("<a:miter lim=\"800000\"/>");
		else x.append("<a:round/>"); // VML's default
		if (shape) {
			x.append(end("headEnd", r.child(CTStroke.class, CTStroke::getStartarrow), r.child(CTStroke.class, CTStroke::getStartarrowwidth),
					r.child(CTStroke.class, CTStroke::getStartarrowlength)));
			x.append(end("tailEnd", r.child(CTStroke.class, CTStroke::getEndarrow), r.child(CTStroke.class, CTStroke::getEndarrowwidth),
					r.child(CTStroke.class, CTStroke::getEndarrowlength)));
		}
		x.append("</a:ln>");
		return (org.docx4j.dml.CTLineProperties) read(x.toString(), org.docx4j.dml.CTLineProperties.class);
	}

	/**
	 * The join Word strokes a shape with where its stroke states none: round (VML's default, and the 28 of Word's 142
	 * shapetypes that write no {@code joinstyle}), but mitred on a {@code v:rect}, a {@code v:image} and a {@code v:arc}
	 * (phase 0's vs10: each preset element's PDF join), as the other 114 shapetypes write it.
	 */
	private static org.docx4j.vml.STStrokeJoinStyle defaultJoin(VmlShapes.Resolved r) {
		switch (r.getKind()) {
		case RECT:
		case IMAGE:
		case ARC:
			return org.docx4j.vml.STStrokeJoinStyle.MITER;
		default:
			return org.docx4j.vml.STStrokeJoinStyle.ROUND;
		}
	}

	/** {@code linestyle} as DrawingML's {@code cmpd}: Word draws each as bands (vs14-35 to -46) */
	private static String compound(org.docx4j.vml.STStrokeLineStyle ls) {
		switch (ls) {
		case THIN_THIN: return "dbl";
		case THIN_THICK: return "thinThick";
		case THICK_THIN: return "thickThin";
		case THICK_BETWEEN_THIN: return "tri";
		default: return "sng";
		}
	}

	/** An arrowhead as DrawingML's {@code a:headEnd} or {@code a:tailEnd}, empty for none */
	private static String end(String element, org.docx4j.vml.STStrokeArrowType type, org.docx4j.vml.STStrokeArrowWidth width,
			org.docx4j.vml.STStrokeArrowLength length) {
		if (type == null || type == org.docx4j.vml.STStrokeArrowType.NONE) return "";
		String t;
		switch (type) {
		case BLOCK: t = "triangle"; break;
		case CLASSIC: t = "stealth"; break;
		case OVAL: t = "oval"; break;
		case DIAMOND: t = "diamond"; break;
		case OPEN: t = "arrow"; break;
		default: return "";
		}
		String w = width == org.docx4j.vml.STStrokeArrowWidth.NARROW ? "sm" : width == org.docx4j.vml.STStrokeArrowWidth.WIDE ? "lg" : "med";
		String l = length == org.docx4j.vml.STStrokeArrowLength.SHORT ? "sm" : length == org.docx4j.vml.STStrokeArrowLength.LONG ? "lg" : "med";
		return "<a:" + element + " type=\"" + t + "\" w=\"" + w + "\" len=\"" + l + "\"/>";
	}

	/**
	 * VML's {@code dashstyle} as DrawingML's preset dash, whose arrays Word draws exactly (vs14-18 to -28); a custom
	 * array Word draws as {@code shortdash} (vs14-29: "4 2 1 2" drawn 3 1), on a shape; solid on WordArt.
	 */
	static String dash(String v, boolean shape) {
		if (v == null) return "solid";
		switch (v.trim().toLowerCase(Locale.ROOT)) {
		case "solid": return "solid";
		case "shortdash": return "sysDash";
		case "shortdot": return "sysDot";
		case "shortdashdot": return "sysDashDot";
		case "shortdashdotdot": return "sysDashDotDot";
		case "dot": return "dot";
		case "dash": return "dash";
		case "longdash": return "lgDash";
		case "dashdot": return "dashDot";
		case "longdashdot": return "lgDashDot";
		case "longdashdotdot": return "lgDashDotDot";
		default: return shape && v.trim().matches("[0-9. ]*[0-9][0-9. ]*") ? "sysDash" : "solid";
		}
	}

	// ------------------------------------------------------------------ shadows

	/**
	 * {@code v:shadow} as Word draws it (cr083-phase4's wv45 on WordArt; CR-086 phase 0's vs15 on shapes): copies of the
	 * shape (the glyphs), each {dx, dy, rgb, opacity} in the order drawn: for a double shadow the second
	 * ({@code offset2}, {@code color2}) then the first; an offset a percentage of the shape's width and height; the
	 * defaults 2pt,2pt and 808080 (vs15-01, vs33-10). An emboss is a double shadow (wv45-35, vs15-08: a copy in
	 * CBCBCB at -2pt,-2pt, then one in its colour at 2pt,2pt). A perspective (copies Word shears and lightens) none.
	 * A {@code v:shadow} with no {@code on} is off (vs15-10).
	 */
	public static List<double[]> shadows(VmlShapes.Resolved r, double w, double h) {
		List<double[]> out = new ArrayList<double[]>();
		if (r == null || !r.has(CTShadow.class) || !VmlShapes.isTrue(r.child(CTShadow.class, CTShadow::getOn))) return out;
		STShadowType type = r.child(CTShadow.class, CTShadow::getType);
		if (type == STShadowType.PERSPECTIVE) return out;
		String fillRgb = fillColour(r);
		double opacity = Math.max(0, Math.min(1, number(r.child(CTShadow.class, CTShadow::getOpacity), 1)));
		if (type == STShadowType.DOUBLE || type == STShadowType.EMBOSS) {
			double[] o2 = offset(r.child(CTShadow.class, CTShadow::getOffset2), w, h, -2, -2);
			String c2 = VmlColours.rgb(r.child(CTShadow.class, CTShadow::getColor2), fillRgb);
			out.add(new double[] { o2[0], o2[1], Integer.parseInt(c2 == null ? "CBCBCB" : c2, 16), opacity });
		}
		double[] o = offset(r.child(CTShadow.class, CTShadow::getOffset), w, h, 2, 2);
		String c = VmlColours.rgb(r.child(CTShadow.class, CTShadow::getColor), fillRgb);
		out.add(new double[] { o[0], o[1], Integer.parseInt(c == null ? "808080" : c, 16), opacity });
		return out;
	}

	/** A shadow's offset: lengths, or percentages of the shape's width and height; the default where left out */
	static double[] offset(String v, double w, double h, double dx, double dy) {
		if (v == null || v.trim().isEmpty()) return new double[] { dx, dy };
		String[] p = v.split(",", -1);
		double[] out = { dx, dy };
		for (int i = 0; i < 2 && i < p.length; i++) {
			String s = p[i].trim();
			if (s.isEmpty()) { out[i] = 0; continue; }
			double d = s.endsWith("%") ? number(s, 0) * (i == 0 ? w : h) : VmlShapes.length(s, 0);
			out[i] = Double.isFinite(d) ? d : 0;
		}
		return out;
	}

	// ------------------------------------------------------------------ helpers

	/** A VML number: plain, 65536ths ({@code 32768f}) or a percentage */
	static double number(String s, double dflt) {
		if (s == null || s.trim().isEmpty()) return dflt;
		String v = s.trim();
		try {
			double d;
			if (v.endsWith("f")) d = Double.parseDouble(v.substring(0, v.length() - 1)) / 65536d;
			else if (v.endsWith("%")) d = Double.parseDouble(v.substring(0, v.length() - 1)) / 100d;
			else d = Double.parseDouble(v);
			return Double.isFinite(d) ? d : dflt;
		} catch (NumberFormatException e) {
			return dflt;
		}
	}

	static String srgb(String rgb, double opacity) {
		StringBuilder s = new StringBuilder("<a:srgbClr val=\"").append(rgb).append("\">");
		if (opacity < 1) s.append("<a:alpha val=\"").append(Math.max(0, Math.round(opacity * 100000))).append("\"/>");
		return s.append("</a:srgbClr>").toString();
	}

	static Object read(String xml, Class<?> as) {
		try {
			return XmlUtils.unwrap(XmlUtils.unmarshalString(xml, Context.jc, as));
		} catch (Exception e) {
			log.warn("VML paint couldn't be read: " + e.getMessage());
			return null;
		}
	}
}
