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

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.docx4j.vml.CTGroup;
import org.docx4j.vml.CTShapetype;
import org.docx4j.vml.VmlAllCoreAttributes;
import org.docx4j.vml.VmlShapeElements;

/**
 * A VML group ({@code v:group}) as Word draws it (CR-086 phase 4, D18): each shape in it, nested groups' too, with its
 * box in the group's frame (points from the group's box's top left, y down) and its turn and flips, so that the group is
 * one drawing.
 * <ul>
 * <li>A member's {@code left}, {@code top}, {@code width} and {@code height} are in its group's coordinates, which
 * {@code coordorigin} and {@code coordsize} map to the group's box, a nested group's in turn (vs18-01 to -03, -09: two
 * levels).</li>
 * <li>A member's own {@code rotation} turns it about its box's centre (vs18-05); the group's turns the whole about the
 * group's centre (vs18-06: each member's centre turned with the group, and its turn added), and its {@code flip}
 * mirrors the whole (vs18-07). VML turns, then mirrors (vs19-13), so under one mirror a member's turn is taken from the
 * group's, the rest of the composition as {@link Member#getRotation()} says.</li>
 * <li>A box is scaled, its drawing not: a line's width is its own (vs18-04: 2 pt in a group that halves it).</li>
 * <li>A {@code v:line}'s {@code from} and {@code to}, a {@code v:polyline}'s {@code points} and a {@code v:curve}'s
 * points are in the group's coordinates (vs18-04: {@code 0,0} to {@code 1000,500} across the group): its box is its
 * points' bounds, and it turns about its centre.</li>
 * <li>The group's {@code fillcolor} isn't inherited (vs18-08: its members white, stroked black 0.75 pt).</li>
 * <li>A group in a {@code w:object} is drawn as one in a {@code w:pict} (vs18-10).</li>
 * </ul>
 * {@code coordsize} absent is 1,000 by 1,000, as Part 4 has it for a group, and {@code coordorigin} 0,0. Past
 * {@link #MAX_DEPTH} groups deep the rest isn't walked and {@link ShapeOutlines#OVER_LIMIT} is reported (D8; the load
 * survey's deepest group is 56).
 *
 * @since 17.3.7 (CR-086 phase 4)
 */
public final class VmlGroup {

	/** Groups in a group at most (CR-086 D8) */
	public static final int MAX_DEPTH = 16;

	/** A pixel, in points: the unit {@link VmlShapes#length(String, double)} reads a bare number in */
	private static final double PIXEL = 0.75;

	/** A shape in a group, where it is drawn */
	public static final class Member {
		private final VmlShapes.Resolved resolved;
		private final Rectangle2D.Double box;
		private final double rotation;
		private final boolean flipH, flipV;
		private final AffineTransform geometry;
		private final int depth;

		Member(VmlShapes.Resolved resolved, Rectangle2D.Double box, double rotation, boolean flipH, boolean flipV,
				AffineTransform geometry, int depth) {
			this.resolved = resolved;
			this.box = box;
			this.rotation = rotation;
			this.flipH = flipH;
			this.flipV = flipV;
			this.geometry = geometry;
			this.depth = depth;
		}

		/** The shape, read with its shapetype */
		public VmlShapes.Resolved getResolved() {
			return resolved;
		}

		/** The element */
		public VmlShapeElements getElement() {
			return resolved.getElement();
		}

		/** Its box in the group's frame, before its turn and flips, which are about the box's centre */
		public Rectangle2D.Double getBox() {
			return box;
		}

		/**
		 * Its turn, clockwise, in degrees: its own and its groups', composed as VML turns, then mirrors (each turn
		 * added; under a member's own single mirror, a group's taken off)
		 */
		public double getRotation() {
			return rotation;
		}

		/** Mirrored across (its own and its groups' flips, an odd number of them), after its turn */
		public boolean isFlipH() {
			return flipH;
		}

		/** Mirrored up and down, after its turn */
		public boolean isFlipV() {
			return flipV;
		}

		/**
		 * For a {@code v:line}, {@code v:polyline} or {@code v:curve}, the map from its outlines as
		 * {@link VmlShapes.Resolved#outlines(double, double)} gives them (points from its position, a bare number a pixel)
		 * to its box's frame, its coordinates read in its group's; null for the rest, whose outlines are drawn at the
		 * box's size
		 */
		public AffineTransform getGeometry() {
			return geometry == null ? null : new AffineTransform(geometry);
		}

		/** How many groups deep it is: 1 in the group itself */
		public int getDepth() {
			return depth;
		}
	}

	/** The members, and what couldn't be walked */
	public static final class Members {
		private final List<Member> members;
		private final List<String> problems;

		Members(List<Member> members, List<String> problems) {
			this.members = Collections.unmodifiableList(members);
			this.problems = Collections.unmodifiableList(problems);
		}

		/** The group's shapes, nested groups' included, in document order (the order Word paints them) */
		public List<Member> getMembers() {
			return members;
		}

		/** Codes: {@link ShapeOutlines#OVER_LIMIT} where the group is deeper than {@link #MAX_DEPTH} */
		public List<String> getProblems() {
			return problems;
		}
	}

	private VmlGroup() {}

	/**
	 * The group's shapes where Word draws them, in a frame of the group's box (w by h points) turned and flipped as its
	 * style says.
	 *
	 * @param w the group's width in points
	 * @param h its height
	 * @param rotation its style's {@code rotation}, degrees clockwise
	 * @param root the part's content (its JAXB root), for the shapetypes, or null to find it from the group's parents
	 * @param cache the part's shapetype indexes, or null
	 */
	public static Members members(CTGroup group, double w, double h, double rotation, boolean flipH, boolean flipV, Object root,
			Map<Object, VmlShapes.Index> cache) {
		List<Member> out = new ArrayList<Member>();
		List<String> problems = new ArrayList<String>();
		if (group != null) {
			Frame top = new Frame(0, 0, w, h, Double.isFinite(rotation) ? rotation : 0, flipH, flipV);
			top.childSpace(group);
			walk(group, top, root, cache, out, problems, 1);
		}
		return new Members(out, problems);
	}

	private static void walk(CTGroup g, Frame frame, Object root, Map<Object, VmlShapes.Index> cache, List<Member> out,
			List<String> problems, int depth) {
		for (jakarta.xml.bind.JAXBElement<?> j : g.getPathOrFormulasOrHandles()) {
			Object u = j.getValue();
			if (u instanceof CTGroup) {
				if (depth >= MAX_DEPTH) {
					if (!problems.contains(ShapeOutlines.OVER_LIMIT)) problems.add(ShapeOutlines.OVER_LIMIT);
					continue;
				}
				CTGroup inner = (CTGroup) u;
				Map<String, String> p = VmlWordArt.style(inner.getStyle());
				Frame f = frame.place(number(p.get("left")), number(p.get("top")), number(p.get("width")), number(p.get("height")),
						rotation(p.get("rotation")), flip(p, "x"), flip(p, "y"));
				f.childSpace(inner);
				walk(inner, f, root, cache, out, problems, depth + 1);
				continue;
			}
			if (!(u instanceof VmlShapeElements) || u instanceof CTShapetype || !(u instanceof VmlAllCoreAttributes)) continue;
			VmlShapes.Resolved r = VmlShapes.resolve((VmlShapeElements) u, root, cache);
			Map<String, String> p = VmlWordArt.style(r.getStyle());
			double rot = rotation(p.get("rotation"));
			boolean fh = flip(p, "x"), fv = flip(p, "y");
			switch (r.getKind()) {
			case LINE:
			case POLYLINE:
			case CURVE: {
				/* its points are offsets in the group's coordinates from its position: the outlines (in points, a bare
				 * number a pixel) scaled to the group's units, its box their bounds */
				AffineTransform g2 = new AffineTransform();
				g2.translate((number(p.get("left")) - frame.ox) * frame.sx, (number(p.get("top")) - frame.oy) * frame.sy);
				g2.scale(frame.sx / PIXEL, frame.sy / PIXEL);
				Rectangle2D b = bounds(r, g2);
				if (b == null) {
					out.add(frame.member(r, 0, 0, 0, 0, rot, fh, fv, null, depth));
					continue;
				}
				AffineTransform local = AffineTransform.getTranslateInstance(-b.getX(), -b.getY());
				local.concatenate(g2);
				Member m = frame.memberAt(r, b.getX(), b.getY(), b.getWidth(), b.getHeight(), rot, fh, fv, local, depth);
				out.add(m);
				continue;
			}
			default:
				out.add(frame.member(r, number(p.get("left")), number(p.get("top")), number(p.get("width")), number(p.get("height")),
						rot, fh, fv, null, depth));
			}
		}
	}

	/** The bounds of a line kind's outlines mapped by g, in its group's unturned frame; null where it has none */
	private static Rectangle2D bounds(VmlShapes.Resolved r, AffineTransform g) {
		try {
			ShapeOutlines o = r.outlines(0, 0);
			Rectangle2D b = null;
			for (ShapeOutline s : o.getOutlines()) {
				Rectangle2D sb = g.createTransformedShape(s.getPath()).getBounds2D();
				if (b == null) b = sb;
				else b.add(sb);
			}
			return b;
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** A group's box in the outer group's frame (points), its turn and flips, and the child space it maps from */
	private static final class Frame {
		final double x, y, w, h, rotation;
		final boolean flipH, flipV;
		double ox, oy, sx, sy;

		Frame(double x, double y, double w, double h, double rotation, boolean flipH, boolean flipV) {
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.rotation = rotation;
			this.flipH = flipH;
			this.flipV = flipV;
		}

		/** Its members' coordinates: coordorigin and coordsize (1,000 square where absent or 0) mapped to its box */
		void childSpace(CTGroup g) {
			double[] origin = pair(g.getCoordorigin(), 0, 0), size = pair(g.getCoordsize(), 1000, 1000);
			ox = origin[0];
			oy = origin[1];
			sx = w / (size[0] > 0 ? size[0] : 1000);
			sy = h / (size[1] > 0 ? size[1] : 1000);
		}

		/** Its turn and flips about its box's centre: turned, then mirrored, as VML has a shape's (vs19-13) */
		AffineTransform turn() {
			AffineTransform t = new AffineTransform();
			if (rotation % 360 == 0 && !flipH && !flipV) return t;
			double cx = x + w / 2, cy = y + h / 2;
			t.translate(cx, cy);
			t.scale(flipH ? -1 : 1, flipV ? -1 : 1);
			t.rotate(Math.toRadians(rotation));
			t.translate(-cx, -cy);
			return t;
		}

		/** A child at left, top, width, height in this group's coordinates, turned and flipped: where it is drawn */
		Frame place(double left, double top, double width, double height, double rot, boolean fh, boolean fv) {
			return at(x + (left - ox) * sx, y + (top - oy) * sy, width * sx, height * sy, rot, fh, fv);
		}

		/** A child whose box in this group's unturned frame is bx, by, bw, bh (points), turned and flipped */
		Frame at(double bx, double by, double bw, double bh, double rot, boolean fh, boolean fv) {
			Point2D c = turn().transform(new Point2D.Double(bx + bw / 2, by + bh / 2), null);
			/* M(g) R(g) M(c) R(c): a child's single mirror (across or up and down, not both, which is a half turn) takes
			 * the group's turn off its own; the mirrors compose */
			double r = fh != fv ? rot - rotation : rot + rotation;
			return new Frame(c.getX() - bw / 2, c.getY() - bh / 2, bw, bh, r, flipH != fh, flipV != fv);
		}

		Member member(VmlShapes.Resolved r, double left, double top, double width, double height, double rot, boolean fh, boolean fv,
				AffineTransform geometry, int depth) {
			Frame f = place(left, top, width, height, rot, fh, fv);
			return new Member(r, new Rectangle2D.Double(f.x, f.y, f.w, f.h), f.rotation, f.flipH, f.flipV, geometry, depth);
		}

		Member memberAt(VmlShapes.Resolved r, double bx, double by, double bw, double bh, double rot, boolean fh, boolean fv,
				AffineTransform geometry, int depth) {
			Frame f = at(x + bx, y + by, bw, bh, rot, fh, fv);
			return new Member(r, new Rectangle2D.Double(f.x, f.y, f.w, f.h), f.rotation, f.flipH, f.flipV, geometry, depth);
		}
	}

	/** A member's coordinate: a plain number in its group's units (one with a unit read as that many points) */
	static double number(String v) {
		if (v == null) return 0;
		try {
			double d = Double.parseDouble(v.trim());
			return Double.isFinite(d) ? d : 0;
		} catch (NumberFormatException e) {
			double d = VmlShapes.length(v, 0); // unmeasured: as CR-083's WordArt groups read it
			return Double.isFinite(d) ? d : 0;
		}
	}

	private static double[] pair(String s, double a, double b) {
		double[] out = { a, b };
		if (s == null) return out;
		String[] p = s.split(",", -1);
		for (int i = 0; i < 2 && i < p.length; i++) {
			try {
				if (!p[i].trim().isEmpty()) {
					double d = Double.parseDouble(p[i].trim());
					if (Double.isFinite(d)) out[i] = d;
				}
			} catch (NumberFormatException e) {
				// as given
			}
		}
		return out;
	}

	/** A VML style's {@code rotation}: degrees clockwise, or 65,536ths with {@code fd} ({@code 1966080fd} is 30) */
	public static double rotation(String v) {
		if (v == null || v.trim().isEmpty()) return 0;
		String t = v.trim().toLowerCase(Locale.ROOT);
		try {
			double d = t.endsWith("fd") ? Double.parseDouble(t.substring(0, t.length() - 2)) / 65536 : Double.parseDouble(t);
			return Double.isFinite(d) ? d : 0;
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static boolean flip(Map<String, String> p, String axis) {
		String f = p.get("flip");
		return f != null && f.toLowerCase(Locale.ROOT).contains(axis);
	}
}
