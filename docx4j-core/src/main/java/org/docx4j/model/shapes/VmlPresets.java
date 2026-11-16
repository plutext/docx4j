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

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Locale;

import org.docx4j.vml.CTArc;
import org.docx4j.vml.CTCurve;
import org.docx4j.vml.CTLine;
import org.docx4j.vml.CTPolyLine;
import org.docx4j.vml.CTRoundRect;

/**
 * The VML preset elements' geometry (CR-086 phase 1): each a path in VML's own path language, written from the element's
 * attributes, so that {@link VmlGeometry} evaluates it as it does a {@code v:shape}'s. As Word draws them (CR-086 phase
 * 0 findings section 1.2):
 * <ul>
 * <li>{@code v:rect} and {@code v:image}: the box. {@code v:oval}: the ellipse in it, four quarters; its text rectangle
 * the square inscribed (Office's spt 3's, CR-086 phase 3).</li>
 * <li>{@code v:roundrect}: the corner radius {@code arcsize} of the shorter side, at most half of it; absent is 0.2, and
 * a value with {@code f} is in 65,536ths (vs10-07 to -13); its text rectangle 1 - cos 45 of the radius in (Office's spt
 * 2's, CR-086 phase 3).</li>
 * <li>{@code v:line}: {@code from} to {@code to}, offsets from the shape's own position (0 where the style gives none:
 * Word's form, the page's points), never filled (vs10-14 to -20, vs13-40).</li>
 * <li>{@code v:polyline}: {@code points} in order, not closed; a fill closes it implicitly (vs10-21 to -26).</li>
 * <li>{@code v:arc}: an arc of the ellipse in the box, its angles in degrees clockwise from 12 o'clock, swept from
 * {@code startAngle} to {@code endAngle} by their difference; no angles is 0 to 90; filled, the chord's segment
 * (vs10-27 to -36).</li>
 * <li>{@code v:curve}: one cubic, {@code from}, {@code control1}, {@code control2}, {@code to}, offsets as a line's
 * (vs10-37 to -40).</li>
 * </ul>
 * A point's coordinates are lengths ({@link VmlShapes#length(String, double)}: a bare number pixels), held to what an
 * EMU count in 32 bits can say; a {@code v:polyline} has at most {@link #MAX_POINTS} points (CR-086 D8). Past either the
 * geometry is the box with {@link ShapeOutlines#OVER_LIMIT}; one that can't be read the box with
 * {@link ShapeOutlines#BAD_GEOMETRY}.
 *
 * @since 17.3.7
 */
final class VmlPresets {

	/** A {@code v:polyline}'s points at most (CR-086 D8, as {@link GeometryReader#MAX_COMMANDS} bounds a path). */
	static final int MAX_POINTS = GeometryReader.MAX_COMMANDS;

	/** EMU a point: the fixed unit the line kinds' paths are written in. */
	private static final double EMU = 12700;

	/** The largest offset in points a line's point may have: an EMU count within 32 bits. */
	static final double MAX_OFFSET_PT = Integer.MAX_VALUE / EMU;

	private static final String BOX = "m0,0l21600,0,21600,21600,0,21600xe";
	private static final String ELLIPSE = "m10800,0qx21600,10800,10800,21600,0,10800,10800,0xe";

	/**
	 * An ellipse's text rectangle, Office's for its ellipse (spt 3): the square inscribed, 1 - cos 45 of the half side in
	 * from each edge (CR-086 phase 3; vs16-13, read in the box less the text's insets: FOPictWriterAbstract).
	 */
	private static final String ELLIPSE_TEXT = "3163,3163,18437,18437";

	/**
	 * A rounded rectangle in a 21,600 square: r (EMU) = min(arcsize of the shorter side, half of it), and its radii in the
	 * coordinate space by the box's own sides in EMU, so that the corners are round whatever the box's shape.
	 */
	private static final String ROUNDED = "m@4,0l@6,0qx21600,@5l21600,@7qy@6,21600l@4,21600qx0,@7l0,@5qy@4,0xe";

	private VmlPresets() {}

	static VmlGeometry.Definition definition(VmlShapes.Resolved r) {
		VmlGeometry.Definition d = new VmlGeometry.Definition().coordsize("21600,21600")
				.paint(r.isFilled(), r.isStroked(), r.strokeWeightPt());
		Object e = r.getElement();
		try {
			switch (r.getKind()) {
			case RECT:
			case IMAGE: return d.path(BOX);
			case OVAL: return d.path(ELLIPSE).textboxrect(ELLIPSE_TEXT);
			case ROUNDRECT: return roundrect(d, ((CTRoundRect) e).getArcsize());
			case ARC: return arc(d, (CTArc) e);
			case LINE: {
				CTLine l = (CTLine) e;
				double[] p = points(pair(l.getFrom()) + "," + pair(l.getTo()));
				return absolute(d, "nfm" + emu(p[0]) + "," + emu(p[1]) + "l" + emu(p[2]) + "," + emu(p[3]) + "e");
			}
			case POLYLINE: {
				double[] p = points(((CTPolyLine) e).getPoints());
				if (p.length < 4) return d.path(null);
				StringBuilder s = new StringBuilder("m").append(emu(p[0])).append(',').append(emu(p[1])).append('l');
				for (int i = 2; i + 1 < p.length; i += 2) {
					if (i > 2) s.append(',');
					s.append(emu(p[i])).append(',').append(emu(p[i + 1]));
				}
				return absolute(d, s.append('e').toString());
			}
			case CURVE: {
				CTCurve c = (CTCurve) e;
				double[] p = points(pair(c.getFrom()) + "," + pair(c.getControl1()) + "," + pair(c.getControl2()) + ","
						+ pair(c.getTo()));
				StringBuilder s = new StringBuilder("m").append(emu(p[0])).append(',').append(emu(p[1])).append('c');
				for (int i = 2; i < 8; i++) s.append(i > 2 ? "," : "").append(emu(p[i]));
				return absolute(d, s.append('e').toString());
			}
			default: return d.path(null);
			}
		} catch (VmlGeometry.OverLimit x) {
			return d.problem(ShapeOutlines.OVER_LIMIT, "a VML " + r.getKind().name().toLowerCase(Locale.ROOT) + ": " + x.getMessage());
		} catch (VmlGeometry.Bad x) {
			return d.problem(ShapeOutlines.BAD_GEOMETRY, "a VML " + r.getKind().name().toLowerCase(Locale.ROOT) + ": " + x.getMessage());
		}
	}

	private static VmlGeometry.Definition absolute(VmlGeometry.Definition d, String path) {
		return d.coordsize(null).units(1 / EMU).path(path);
	}

	/** {@code arcsize}: a fraction of the shorter side, or 65,536ths with {@code f}; absent 0.2 (Part 4, vs10-07). */
	private static VmlGeometry.Definition roundrect(VmlGeometry.Definition d, String arcsize) {
		double a = 0.2;
		if (arcsize != null && !arcsize.trim().isEmpty()) {
			String t = arcsize.trim().toLowerCase(Locale.ROOT);
			try {
				if (t.endsWith("f")) a = Double.parseDouble(t.substring(0, t.length() - 1)) / 65536;
				else if (t.endsWith("%")) a = Double.parseDouble(t.substring(0, t.length() - 1)) / 100;
				else a = Double.parseDouble(t);
			} catch (NumberFormatException e) {
				a = 0.2; // what can't be read: VML's default
			}
		}
		if (!(a > 0)) a = 0; // negative or NaN: square corners
		long fixed = Math.round(Math.min(a, 1) * 65536);
		return d.path(ROUNDED).formulas(Arrays.asList(
				"min emuWidth emuHeight",       // @0 the shorter side, EMU
				"prod @0 " + fixed + " 65536",  // @1 arcsize of it
				"prod @0 1 2",                  // @2 half of it
				"min @1 @2",                    // @3 the radius, EMU
				"prod @3 21600 emuWidth",       // @4 the radius across
				"prod @3 21600 emuHeight",      // @5 the radius down
				"sum 21600 0 @4",               // @6
				"sum 21600 0 @5",               // @7
				"prod @4 2929 10000",           // @8 the text rectangle's inset across: 1 - cos 45 of the radius
				"prod @5 2929 10000",           // @9 and down
				"sum 21600 0 @8",               // @10
				"sum 21600 0 @9"))              // @11
				.textboxrect("@8,@9,@10,@11");
	}

	/**
	 * An arc: VML's angles (degrees clockwise from 12 o'clock) as {@code ae}'s (fd, counterclockwise from 3 o'clock); the
	 * sweep at most a turn. Not closed: a fill closes it with the chord, as Word fills it (vs10-35).
	 */
	private static VmlGeometry.Definition arc(VmlGeometry.Definition d, CTArc a) {
		double s = angle(a.getStartAngle(), 0), e = angle(a.getEndAngle(), 90); // none: 0 to 90 (vs10-36)
		double start = ((90 - s) % 360 + 360) % 360;
		double sweep = Math.max(-360, Math.min(360, -(e - s)));
		return d.path("ae10800,10800,10800,10800," + Math.round(start * VmlGeometry.FD) + "," + Math.round(sweep * VmlGeometry.FD) + "e");
	}

	private static double angle(BigDecimal v, double dflt) {
		if (v == null) return dflt;
		if (v.abs().compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) throw new VmlGeometry.OverLimit("an angle of " + v);
		return v.doubleValue();
	}

	/** A point attribute, or 0,0 where it is absent. */
	private static String pair(String s) {
		return s == null || s.trim().isEmpty() ? "0,0" : s;
	}

	/** The lengths of a list of points, in points, two a point. */
	private static double[] points(String list) {
		if (list == null) return new double[0];
		if (list.length() > GeometryReader.MAX_TEXT) throw new VmlGeometry.OverLimit("points of " + list.length() + " characters");
		String[] t = list.trim().split("[\\s,]+");
		if (t.length / 2 > MAX_POINTS) throw new VmlGeometry.OverLimit((t.length / 2) + " points");
		double[] out = new double[t.length - t.length % 2];
		for (int i = 0; i < out.length; i++) {
			double v = VmlShapes.length(t[i], Double.NaN);
			if (Double.isNaN(v)) throw new VmlGeometry.Bad("a point's coordinate \"" + t[i] + "\"");
			if (Math.abs(v) > MAX_OFFSET_PT) throw new VmlGeometry.OverLimit("a point's coordinate of " + t[i]);
			out[i] = v;
		}
		return out;
	}

	private static long emu(double pt) {
		return Math.round(pt * EMU);
	}
}
