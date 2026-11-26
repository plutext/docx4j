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

    Translated into Java from ChristopherVR/ooxml (https://github.com/ChristopherVR/ooxml),
    src/core/diagram/engine/alg-connector.ts, connector-size.ts and connector-shape.ts at
    commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright 2025-present pptx-viewer
    contributors, licensed under the Apache License, Version 2.0. Changed by Plutext, as
    Word's rounds cr082-handedits and cr082-step3 measured it: a connector's h is its size
    across, an arrow's box the thicker of its head (hArH, else h) and its stem (stemThick, else
    0.6 h), a connector without heads its stem, read off the joined node's size before its hand scale; and where
    hand-moved nodes overlap, the arrow spans the overlap, or is of no length where they meet.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.List;

import org.docx4j.chart.render.smartart.layout.DataModel.Point;
import org.docx4j.chart.render.smartart.layout.DataModel.PointType;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Constraint;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;

/**
 * The conn algorithm (ECMA-376 Part 1, 21.4.2): a transition drawn between the two shapes it joins
 * (a sibTrans joins a node to the next, a parTrans a parent to the child). A 2-D straight
 * connector runs from the source's edge to the destination's along the centre line, less begPad
 * and endPad, and is turned to the line; connDist is published for the constraints to read.
 */
final class AlgConnector {

	private AlgConnector() {
	}

	/** Default begPad and endPad, as fractions of connDist. */
	static final double DEFAULT_BEGIN_PAD = 0.22;
	static final double DEFAULT_END_PAD = 0.25;

	private static Point[] endpoints(Point point) {
		Point parent = point.parent;
		if (parent == null) {
			return new Point[2];
		}
		int index = parent.children.indexOf(point);
		if (point.type == PointType.PAR_TRANS) {
			return new Point[] { parent, index + 1 < parent.children.size() ? parent.children.get(index + 1) : null };
		}
		java.util.List<Point> content = new java.util.ArrayList<>();
		for (Point c : parent.children) {
			if (c.isContent()) {
				content.add(c);
			}
		}
		Point before = index > 0 ? parent.children.get(index - 1) : null;
		int position = before == null ? -1 : content.indexOf(before);
		Point after = content.isEmpty() ? null : content.get((position + 1) % content.size());
		return new Point[] { before, after };
	}

	private static LayoutNode find(LayoutNode scope, Point point, String name, LayoutNode skip) {
		if (point == null) {
			return null;
		}
		LayoutNode[] found = new LayoutNode[2]; // named, fallback
		visit(scope, point, name, skip, found);
		if (found[0] == null && name != null) {
			// the named node within what is laid out for the point, whatever its own point: Numbered Dots' numCircle,
			// which presents the item's transition (its number), joined by the connector (CR-082 phase 8)
			LayoutNode named = namedWithin(scope, point, name, skip);
			if (named != null) {
				return named;
			}
		}
		return found[0] != null ? found[0] : found[1];
	}

	/** {@link #find} by name only: null where no node of the name is laid out for the point. */
	private static LayoutNode findNamed(LayoutNode scope, Point point, String name, LayoutNode skip) {
		if (point == null || name == null) {
			return null;
		}
		LayoutNode[] found = new LayoutNode[2];
		visit(scope, point, name, skip, found);
		return found[0] != null ? found[0] : namedWithin(scope, point, name, skip);
	}

	/**
	 * The connector's two ends: each the node its srcNode or dstNode names laid out for its point; where the other
	 * end's point has none of the name, the one laid out for this end's point, unless that is this end itself
	 * (Segmented Cycle's arrow from dummy1a to dummy1b, Gear's from gear1srcNode to gear1dstNode: both laid out for
	 * the source's point; Circular Bending Process's last arrow, dstNode shape, from the last item's shape to the
	 * first item, which has none: its visible shape, as before; CR-082 phase 8, findings 10.4); else the point's
	 * visible shape.
	 */
	private static LayoutNode[] ends(LayoutNode root, LayoutNode node, Point[] ends) {
		String srcName = node.alg.param("srcNode"), dstName = node.alg.param("dstNode");
		LayoutNode src = findNamed(root, ends[0], srcName, node);
		LayoutNode dst = findNamed(root, ends[1], dstName, node);
		// the destination only: a source of the name is not sought under the destination's point (an assistant's
		// rootConnector, of the name an Organization Chart's connector gives its source, would stand in for the
		// manager's, which has none: rounds oc, oc2 draw from the manager's visible shape)
		if (dst == null && dstName != null) {
			LayoutNode other = findNamed(root, ends[0], dstName, node);
			if (other != null && other != src) {
				dst = other;
			}
		}
		// a name laid out for no content point at all (Segmented Cycle's dummy1a and dummy1b, the diagram's own
		// children beside its wedges; Vertical Equation's vNodes and lastNode, its arrow's own point the diagram's):
		// that node
		if (src == null) {
			src = ownNamed(root, srcName, node);
		}
		if (dst == null) {
			dst = ownNamed(root, dstName, node);
		}
		if (src == null) {
			src = find(root, ends[0], srcName, node);
		}
		if (dst == null) {
			dst = find(root, ends[1], dstName, node);
		}
		return new LayoutNode[] { src, dst };
	}

	/** The first node of the name laid out for a point that is not content, or null where any of the name is. */
	private static LayoutNode ownNamed(LayoutNode root, String name, LayoutNode skip) {
		if (name == null) {
			return null;
		}
		LayoutNode own = null;
		for (LayoutNode n : root.flatten()) {
			if (n == skip || !n.name.equals(name) || "conn".equals(n.algType())) {
				continue;
			}
			if (n.point != null && n.point.isContent()) {
				return null;
			}
			if (own == null && n.box != null) {
				own = n;
			}
		}
		return own;
	}

	/**
	 * The first node of that name, with a box, under the first node laid out for the point (pre-order), the point's own
	 * or a transition's, not another content point's (an organization chart's child, whose own boxes bear the name)
	 */
	private static LayoutNode namedWithin(LayoutNode node, Point point, String name, LayoutNode skip) {
		if (node.point == point && node != skip) {
			return named(node, point, name, skip);
		}
		for (LayoutNode c : node.children) {
			LayoutNode n = namedWithin(c, point, name, skip);
			if (n != null) {
				return n;
			}
		}
		return null;
	}

	private static LayoutNode named(LayoutNode node, Point point, String name, LayoutNode skip) {
		if (node.point != point && node.point != null && node.point.isContent()) {
			return null;
		}
		if (node != skip && node.name.equals(name) && node.box != null && !"conn".equals(node.algType())) {
			return node;
		}
		for (LayoutNode c : node.children) {
			LayoutNode n = named(c, point, name, skip);
			if (n != null) {
				return n;
			}
		}
		return null;
	}

	private static void visit(LayoutNode node, Point point, String name, LayoutNode skip, LayoutNode[] found) {
		if (found[0] != null) {
			return;
		}
		if (node != skip && node.point == point && node.box != null && !"conn".equals(node.algType())) {
			if (name != null && node.name.equals(name)) {
				found[0] = node;
				return;
			}
			if (found[1] == null && node.shape != null && node.shape.type != null && !node.shape.hideGeom) {
				found[1] = node;
			}
		}
		for (LayoutNode c : node.children) {
			visit(c, point, name, skip, found);
		}
	}

	static void arrange(LayoutNode node) {
		Box box = node.box;
		if (box == null) {
			return;
		}
		Point[] ends = endpoints(node.point);
		LayoutNode root = node.root();
		LayoutNode[] joined = ends(root, node, ends);
		LayoutNode src = joined[0];
		LayoutNode dst = joined[1];
		Box srcExtent = src == null ? null : extent(src, dst);
		if (src != null && dst != null && curved(node, src, dst)) {
			// an arc of the circle its diam states, through its two ends (findings 10)
		} else if (src != null && dst != null && "curve".equals(node.alg.param("connRout")) && ringArc(node, src, dst)) {
			// drawn as an arc of the ring the two items lie on
		} else if (src != null && dst != null && "1D".equals(node.alg.param("dim")) && srcExtent != null) {
			// a 1D line between hierarchy nodes; elsewhere (cycles, snakes) not yet measured
			route1D(node, src.box, dst.box, srcExtent, extent(dst, null), src.handShift, dst.handShift);
		} else if (src != null && dst != null && "1D".equals(node.alg.param("dim")) && autoStraight(node)
				&& centreLine(node, src, dst)) {
			// a straight line between the shapes' edges on the line through their centres
		} else if (src != null && dst != null) {
			double sx = src.box.x + src.box.w / 2;
			double sy = src.box.y + src.box.h / 2;
			double ex = dst.box.x + dst.box.w / 2;
			double ey = dst.box.y + dst.box.h / 2;
			double length = Math.hypot(ex - sx, ey - sy);
			if (length > 0) {
				double dx = (ex - sx) / length;
				double dy = (ey - sy) / length;
				double startGap = edgeDistance(src, src.box, dx, dy);
				double endGap = edgeDistance(dst, dst.box, dx, dy);
				// where hand-moved nodes overlap, Word spans the overlap from its near end
				double near = Math.min(startGap, length - endGap);
				double connDist = Math.abs(length - startGap - endGap);
				node.values.put("connDist", connDist);
				for (Constraint c : node.constraints) {
					if ("connDist".equals(c.refType) && "self".equals(c.rel)) {
						node.values.put(c.type, connDist * c.fact);
					}
				}
				Double beg = node.values.get("begPad");
				Double end = node.values.get("endPad");
				double begPad = beg != null ? beg : connDist * DEFAULT_BEGIN_PAD;
				double endPad = end != null ? end : connDist * DEFAULT_END_PAD;
				double arrowLength = Math.max(0, connDist - begPad - endPad);
				// each pad stays at its own node's edge, so where they overlap endPad is the near one
				double mid = near + (startGap <= length - endGap ? begPad : endPad) + arrowLength / 2;
				double cx = sx + dx * mid;
				double cy = sy + dy * mid;
				double thickness = thickness(node, box.h);
				node.box = new Box(cx - arrowLength / 2, cy - thickness / 2, arrowLength, thickness);
				node.rotation = normaliseAngle(Math.toDegrees(Math.atan2(dy, dx)));
			}
		}
		for (LayoutNode c : node.children) {
			c.box = node.box.copy();
			c.rotation = node.rotation;
		}
	}

	/** The extent across of a straight line's box: 0.1 inch (91440 EMU), in points. */
	static final double MIN_LINE_BOX = 7.2;

	/** A connection point of a box (ECMA-376 Part 1, 21.4.7.18 ST_ConnectorPoint): {x, y, dx, dy}, the way out. */
	private static double[] point(Box b, String code) {
		switch (code) {
		case "tCtr":
			return new double[] { b.x + b.w / 2, b.y, 0, -1 };
		case "bCtr":
			return new double[] { b.x + b.w / 2, b.y + b.h, 0, 1 };
		case "midL":
			return new double[] { b.x, b.y + b.h / 2, -1, 0 };
		case "midR":
			return new double[] { b.x + b.w, b.y + b.h / 2, 1, 0 };
		case "tL":
			return new double[] { b.x, b.y, 0, -1 };
		case "tR":
			return new double[] { b.x + b.w, b.y, 0, -1 };
		case "bL":
			return new double[] { b.x, b.y + b.h, 0, 1 };
		case "bR":
			return new double[] { b.x + b.w, b.y + b.h, 0, 1 };
		default:
			return null;
		}
	}

	private static java.util.List<double[]> points(Box b, String codes, Box other) {
		java.util.List<double[]> out = new java.util.ArrayList<>();
		if (codes != null) {
			for (String code : codes.trim().split("[\\s,]+")) {
				double[] p = point(b, code);
				if (p != null) {
					out.add(p);
				}
			}
		}
		if (out.isEmpty()) {
			// auto: the side facing the other box's centre
			double dx = other.x + other.w / 2 - (b.x + b.w / 2);
			double dy = other.y + other.h / 2 - (b.y + b.h / 2);
			out.add(point(b, Math.abs(dy) * b.w >= Math.abs(dx) * b.h ? (dy >= 0 ? "bCtr" : "tCtr")
					: (dx >= 0 ? "midR" : "midL")));
		}
		return out;
	}

	/**
	 * What the hierarchy node holding a shape draws: the visible shapes of its hierRoot's own parts,
	 * or null outside a hierarchy. A bend between two rows is halfway across the gap between these
	 * (Hierarchy: the background and its offset text box together, not the background alone).
	 */
	private static Box extent(LayoutNode shape, LayoutNode toward) {
		LayoutNode root = hierRoot(shape);
		if (root == null) {
			return null;
		}
		java.util.List<LayoutNode> parts = new java.util.ArrayList<>();
		for (LayoutNode part : root.children) {
			if (!"hierChild".equals(part.algType()) && !"conn".equals(part.algType())) {
				parts.add(part);
			}
		}
		// to a report below an assistant band, the band is above the gap (Word's cacheless round:
		// the bend halfway between the band's bottom and the row's top), the assistants' own reports
		// with them (the survey's s82-1908132b44-01 and s82-1c6896fa8d-01: an assistant's hung column
		// or row reaching below it)
		LayoutNode to = toward == null ? null : hierRoot(toward);
		if (to != null && to.point.type != DataModel.PointType.ASST) {
			for (LayoutNode row : root.children) {
				if (!"hierChild".equals(row.algType())) {
					continue;
				}
				for (LayoutNode item : row.children) {
					if ("hierRoot".equals(item.algType()) && item.point.type == DataModel.PointType.ASST) {
						for (LayoutNode part : item.children) {
							if (!"conn".equals(part.algType())) {
								parts.add(part);
							}
						}
					}
				}
			}
		}
		java.util.List<Box> boxes = new java.util.ArrayList<>();
		for (LayoutNode part : parts) {
			for (LayoutNode n : part.flatten()) {
				boolean draws = n.shape != null && n.shape.type != null && !n.shape.hideGeom
						&& !"conn".equals(n.algType());
				if (draws && n.box != null && n.box.w > 0 && n.box.h > 0) {
					// where the hierarchy packed it, before any hand move
					boxes.add(n.handShift == null ? n.box
							: new Box(n.box.x - n.handShift[0], n.box.y - n.handShift[1], n.box.w, n.box.h));
				}
			}
		}
		return boxes.isEmpty() ? null : HierShape.boundsOf(boxes);
	}

	private static LayoutNode hierRoot(LayoutNode shape) {
		LayoutNode root = shape.parent;
		while (root != null && !"hierRoot".equals(root.algType())) {
			root = root.parent;
		}
		return root;
	}

	static void route1D(LayoutNode node, Box src, Box dst) {
		route1D(node, src, dst, null, null, null, null);
	}

	/**
	 * A 1D connector: from the source's begPts to the destination's endPts (of those listed, the
	 * nearest pair), straight (connRout stra) or bent at right angles (bend): leaving and arriving
	 * along each point's way out, a line between two parallel ends bent halfway across the gap. Its
	 * box is the line's bounding box, its path the line's points.
	 * <p>
	 * dstShift: the destination's hand move, which a bend between rows follows (Organization Chart
	 * and Hierarchy, Word's round cr082-step3, h2 and h3); a moved source's isn't followed, but the
	 * bend is held between the line's ends, its leg of no length dropped (a manager moved down past
	 * it, round cr082-moves, m1). A bent route
	 * that would leave a point against its way out, or arrive against its way in, is drawn straight
	 * (a report moved past its child's side, or above its manager).
	 * <p>
	 * That holds for bendPt end (Organization Chart, Hierarchy). Without it (Labeled Hierarchy) the
	 * bend is halfway across the gap as both moves leave it: Word's round cr082-lhedit, le2 (a
	 * level shape moved down or up, either end).
	 */
	static void route1D(LayoutNode node, Box src, Box dst, Box srcExtent, Box dstExtent, double[] srcShift,
			double[] dstShift) {
		boolean bendAtEnd = "end".equals(node.alg.param("bendPt"));
		double[] beg = null, end = null;
		double best = Double.POSITIVE_INFINITY;
		for (double[] b : points(src, node.alg.param("begPts"), dst)) {
			for (double[] e : points(dst, node.alg.param("endPts"), src)) {
				double d = Math.hypot(e[0] - b[0], e[1] - b[1]);
				if (d < best - 1e-9) {
					best = d;
					beg = b;
					end = e;
				}
			}
		}
		java.util.List<double[]> path = new java.util.ArrayList<>();
		path.add(new double[] { beg[0], beg[1] });
		String rout = node.alg.param("connRout");
		if (("bend".equals(rout) || "curve".equals(rout)) && bendable(beg, end)) {
			boolean begVertical = beg[2] == 0;
			boolean endVertical = end[2] == 0;
			if (begVertical && endVertical) {
				if (Math.abs(beg[0] - end[0]) > 1e-9) {
					double y = (beg[1] + end[1]) / 2;
					if (srcExtent != null && dstExtent != null) {
						double a = beg[3] > 0 ? srcExtent.y + srcExtent.h : srcExtent.y;
						double b = end[3] > 0 ? dstExtent.y + dstExtent.h : dstExtent.y;
						y = (a + b) / 2 + shift(dstShift, 1, bendAtEnd ? 1 : 0.5) + shift(srcShift, 1, bendAtEnd ? 0 : 0.5);
					}
					y = between(y, beg[1], end[1]);
					path.add(new double[] { beg[0], y });
					path.add(new double[] { end[0], y });
				}
			} else if (!begVertical && !endVertical) {
				if (Math.abs(beg[1] - end[1]) > 1e-9) {
					double x = (beg[0] + end[0]) / 2;
					if (srcExtent != null && dstExtent != null) {
						double a = beg[2] > 0 ? srcExtent.x + srcExtent.w : srcExtent.x;
						double b = end[2] > 0 ? dstExtent.x + dstExtent.w : dstExtent.x;
						x = (a + b) / 2 + shift(dstShift, 0, bendAtEnd ? 1 : 0.5) + shift(srcShift, 0, bendAtEnd ? 0 : 0.5);
					}
					x = between(x, beg[0], end[0]);
					path.add(new double[] { x, beg[1] });
					path.add(new double[] { x, end[1] });
				}
			} else if (begVertical) {
				path.add(new double[] { beg[0], end[1] });
			} else {
				path.add(new double[] { end[0], beg[1] });
			}
		}
		path.add(new double[] { end[0], end[1] });
		if (path.size() == 2 && !("bend".equals(rout) || "curve".equals(rout)) && straightLine(node, beg, end)) {
			node.values.put("connDist", best);
			return;
		}
		// a leg of no length is dropped (a bend held at its end)
		for (int i = path.size() - 1; i > 0; i--) {
			double[] p = path.get(i), q = path.get(i - 1);
			if (Math.abs(p[0] - q[0]) < 1e-9 && Math.abs(p[1] - q[1]) < 1e-9 && path.size() > 2) {
				path.remove(i);
			}
		}
		double x0 = Double.POSITIVE_INFINITY, y0 = Double.POSITIVE_INFINITY;
		double x1 = Double.NEGATIVE_INFINITY, y1 = Double.NEGATIVE_INFINITY;
		for (double[] p : path) {
			x0 = Math.min(x0, p[0]);
			y0 = Math.min(y0, p[1]);
			x1 = Math.max(x1, p[0]);
			y1 = Math.max(y1, p[1]);
		}
		// a line of no extent across is cached in a box 0.1 inch across, the line down its middle
		// (Organization Chart's straight drop, Horizontal Organization Chart's level line); one
		// shorter than that takes the same box from its near end, reaching past its far end
		// (Hierarchy's drop to a report its manager was moved onto, h3: once measured)
		if (x1 - x0 < MIN_LINE_BOX) {
			x0 -= MIN_LINE_BOX / 2;
			x1 = x0 + MIN_LINE_BOX;
		}
		if (y1 - y0 < MIN_LINE_BOX) {
			y0 -= MIN_LINE_BOX / 2;
			y1 = y0 + MIN_LINE_BOX;
		}
		node.box = new Box(x0, y0, x1 - x0, y1 - y0);
		node.path = path;
		node.values.put("connDist", best);
		node.rotation = 0;
	}

	private static double shift(double[] move, int axis, double share) {
		return move == null ? 0 : move[axis] * share;
	}

	/**
	 * A straight line (connRout stra, the default) whose connector states its own h: Word caches it
	 * as a horizontal line down the middle of a box as long as the line and as thick as h, turned
	 * about its centre to the line's angle (Horizontal Hierarchy; Basic Radial's spokes alike). In a
	 * hierarchy h scales as the tree was fitted. A bent line is a polyline in its bounding box.
	 */
	private static boolean straightLine(LayoutNode node, double[] beg, double[] end) {
		Constraint own = null;
		for (Constraint c : node.constraints) {
			if (LayoutDriver.isSelfSizeConstraint(c) && "h".equals(c.type)) {
				own = c;
			}
		}
		double length = Math.hypot(end[0] - beg[0], end[1] - beg[1]);
		if (own == null || !(length > 0)) {
			return false;
		}
		Constraints.apply(node, own);
		Double h = node.values.get("h");
		if (h == null || !(h > 0)) {
			return false;
		}
		double t = h * node.hierScale;
		double cx = (beg[0] + end[0]) / 2, cy = (beg[1] + end[1]) / 2;
		node.box = new Box(cx - length / 2, cy - t / 2, length, t);
		java.util.List<double[]> path = new java.util.ArrayList<>();
		path.add(new double[] { node.box.x, cy });
		path.add(new double[] { node.box.x + length, cy });
		node.path = path;
		node.rotation = normaliseAngle(Math.toDegrees(Math.atan2(end[1] - beg[1], end[0] - beg[0])));
		return true;
	}

	/**
	 * A curved connector with a diameter (connRout curve or longCurve, its ends stated and not ctr; CR-082 phase 8,
	 * findings 10.3 to 10.6): an arc of the circle of radius |diam| / 2 through its begin and end points, the centre on
	 * the right of the chord from begin to end for a positive diam, on the left for a negative, run clockwise for curve
	 * with a positive diam or longCurve with a negative, else counter-clockwise (Segmented Cycle, Gear, Continuous
	 * Cycle's long way round). begPts and endPts radial are where the ring the items lie on leaves the source's box and
	 * enters the destination's, in the direction run (Text Cycle, Block Cycle). connDist is the chord between the two
	 * points; begPad and endPad are taken along the arc. A 2D one is cached as a circularArrow (leftCircularArrow run
	 * counter-clockwise) in a square of |diam| + hArH + stemThick / 2 (hArH else h; stemThick else 0.6 h) on the
	 * circle's centre: adj1 the stem, adj5 the head's half width (hArH - stemThick / 2) over the side, adj4 where the
	 * body starts, adj2 the head's length (wArH, else h / 2) as an angle at the circle's radius, adj3 the tip less it
	 * (plus it counter-clockwise). A 1D one (Block Cycle) is a custGeom arcTo in the circle's own square. The diam and
	 * the arrow's dimensions are read again off the parent's constraints once the ring is placed (a cycle publishes its
	 * diameter as diam), then the node's own off connDist and its user variables.
	 */
	private static boolean curved(LayoutNode node, LayoutNode src, LayoutNode dst) {
		String rout = node.alg.param("connRout");
		boolean longWay = "longCurve".equals(rout);
		if (!longWay && !"curve".equals(rout)) {
			return false;
		}
		String begCode = node.alg.param("begPts"), endCode = node.alg.param("endPts");
		if (begCode == null || endCode == null || "ctr".equals(begCode) || "ctr".equals(endCode) || "auto".equals(begCode)
				|| "auto".equals(endCode)) {
			return false;
		}
		LayoutNode cycle = src.parent;
		while (cycle != null && cycle.ring == null) {
			cycle = cycle.parent;
		}
		double[] ring = cycle != null && isDescendant(dst, cycle) ? cycle.ring : null;
		// the connector's size across, and its dimensions off the parent's constraints as the cycle placed them
		thickness(node, (node.laidOut != null ? node.laidOut : node.box).h);
		rederiveFromParent(node);
		Double diam0 = node.values.get("diam");
		boolean radial = "radial".equals(begCode) && "radial".equals(endCode);
		if (radial && ring == null) {
			return false;
		}
		double sign0 = diam0 == null ? 1 : Math.signum(diam0);
		boolean cw0 = (sign0 >= 0) != longWay;
		double[] beg, end;
		boolean moved = false;
		if (radial) {
			// each end where the item's own ring, the circle about the ring's centre through the item's centre as it now
			// stands, leaves or enters its box as it now stands; with both items on the ring that is the ring's crossing. An
			// item moved along its radius (custRadScaleRad), held at the frame or not, has a ring of its own, and the arc is
			// then the circle of the stated diameter through the two points. Text Cycle: Word's arrows beside a node at
			// custRadScaleRad 70 to 130 %, with its box at custScaleX 150 %, custScaleY 150 %, both at 70 or 40 %, 34 arrows
			// to 0.01 pt (rounds cr082-open3 r01, cr082-open4 s03, cr082-open5 t03); a box scaled with no move changes the
			// angle its arrows meet it at and nothing else (s03-12 to -14)
			double[] sc = { src.box.x + src.box.w / 2, src.box.y + src.box.h / 2 }, dc = { dst.box.x + dst.box.w / 2, dst.box.y + dst.box.h / 2 };
			double rs = Math.hypot(sc[0] - ring[0], sc[1] - ring[1]), rd = Math.hypot(dc[0] - ring[0], dc[1] - ring[1]);
			beg = ringCrossing(src.box, new double[] { ring[0], ring[1], rs }, cw0, true);
			end = ringCrossing(dst.box, new double[] { ring[0], ring[1], rd }, cw0, false);
			if (beg == null || end == null) {
				return false;
			}
			moved = Math.abs(rs - ring[2]) > 1e-6 || Math.abs(rd - ring[2]) > 1e-6;
		} else {
			java.util.List<double[]> b = points(src.box, begCode, dst.box), e = points(dst.box, endCode, src.box);
			beg = b.get(0);
			end = e.get(0);
			// the two ends at one point (Segmented Cycle's one wedge: dummy1a and dummy1b both at 0.5 w, 0.08 h): Word
			// takes the end a box's width to the right, and the arc runs all but that round (round cr082-cyc, findings 11.3)
			if (Math.hypot(end[0] - beg[0], end[1] - beg[1]) < 1e-9) {
				end = new double[] { end[0] + dst.box.w, end[1], end[2], end[3] };
			}
		}
		// the head at the begin (begSty arr, endSty noArr: Segmented Cycle reversed, its one wedge): the arc is run
		// from the end to the begin, the other way round (findings 11.3)
		boolean headAtBegin = "arr".equals(node.alg.param("begSty")) && "noArr".equals(node.alg.param("endSty"));
		if (headAtBegin) {
			double[] t = beg;
			beg = end;
			end = t;
		}
		double chord = Math.hypot(end[0] - beg[0], end[1] - beg[1]);
		if (!(chord > 0)) {
			return false;
		}
		node.values.put("connDist", chord);
		for (Constraint c : node.constraints) {
			if ("self".equals(c.rel) && c.forName == null && !"none".equals(c.refType)
					&& ("connDist".equals(c.refType) || Constraints.isLengthReference(c.refType) && !Constraints.LENGTH_TYPES.contains(c.refType))) {
				Double ref = node.values.get(c.refType);
				if (ref != null) {
					node.values.put(c.type, ref * c.fact);
				}
			}
		}
		Double diamV = node.values.get("diam");
		if (diamV == null || !(Math.abs(diamV) > 1e-9)) {
			return false;
		}
		if (headAtBegin) {
			// the same circle run the other way: its centre on the other side of the chord, the sense turned
			diamV = -diamV;
		}
		double radius = Math.abs(diamV) / 2;
		if (moved) {
			radius = Math.max(radius, chord / 2);
		}
		boolean cw = (diamV >= 0) != longWay;
		double cx, cy;
		// the ring's own centre only while both ends sit on the ring: a node moved along its radius by custRadScaleRad
		// takes its arcs with it, each the circle of the stated diameter through its two ends (Radial Cycle's blockArcs
		// at 120 % and Text Cycle's circular arrows at 80 %: Word's round cr082-open, op01-05 to -07, -11, -15, op02-06,
		// -07, -11, -15)
		boolean onRing = ring != null && Math.abs(Math.hypot(beg[0] - ring[0], beg[1] - ring[1]) - ring[2]) < 1
				&& Math.abs(Math.hypot(end[0] - ring[0], end[1] - ring[1]) - ring[2]) < 1;
		if (ring != null && Math.abs(radius - ring[2]) < 1e-6 && onRing) {
			cx = ring[0];
			cy = ring[1];
		} else {
			if (chord > 2 * radius + 1e-9) {
				return false;
			}
			double mx = (beg[0] + end[0]) / 2, my = (beg[1] + end[1]) / 2;
			double ux = (end[0] - beg[0]) / chord, uy = (end[1] - beg[1]) / chord;
			double off = Math.sqrt(Math.max(0, radius * radius - chord * chord / 4));
			// the right of the chord (y down): a positive diam; the left: a negative
			double side = diamV >= 0 ? 1 : -1;
			cx = mx - uy * off * side;
			cy = my + ux * off * side;
		}
		double a0 = Math.toDegrees(Math.atan2(beg[1] - cy, beg[0] - cx));
		double a1 = Math.toDegrees(Math.atan2(end[1] - cy, end[0] - cx));
		double sweep = cw ? Math.floorMod(Math.round((a1 - a0) * 1e6), 360_000_000L) / 1e6
				: Math.floorMod(Math.round((a0 - a1) * 1e6), 360_000_000L) / 1e6;
		Double begV = node.values.get("begPad"), endV = node.values.get("endPad");
		double begPad = begV != null ? begV : chord * DEFAULT_BEGIN_PAD;
		double endPad = endV != null ? endV : chord * DEFAULT_END_PAD;
		double dir = cw ? 1 : -1;
		double start = a0 + dir * Math.toDegrees(begPad / radius);
		double tip = a0 + dir * (sweep - Math.toDegrees(endPad / radius));
		node.rotation = 0;
		node.arc = null;
		node.path = null;
		if ("1D".equals(node.alg.param("dim"))) {
			node.box = new Box(cx - radius, cy - radius, 2 * radius, 2 * radius);
			double sx = radius + radius * Math.cos(Math.toRadians(start)), sy = radius + radius * Math.sin(Math.toRadians(start));
			node.curveArc = new double[] { sx, sy, radius, normaliseAngle(start), dir * (sweep - Math.toDegrees((begPad + endPad) / radius)) };
			node.curvePreset = "custGeom";
			return true;
		}
		Double hV = node.values.get("h");
		double h = hV != null && hV > 0 ? hV : node.box.h;
		Double stem = node.values.get("stemThick"), headH = node.values.get("hArH"), headW = node.values.get("wArH");
		double th = stem != null && stem > 0 ? stem : DEFAULT_STEM * h;
		double thh = (headH != null && headH > 0 ? headH : h) - th / 2;
		double side = 2 * radius + th + thh;
		double headLen = headW != null && headW > 0 ? headW : h / 2;
		double aAng = Math.toDegrees(headLen / radius);
		node.box = new Box(cx - side / 2, cy - side / 2, side, side);
		java.util.Map<Integer, Double> adj = new java.util.LinkedHashMap<>();
		adj.put(1, th / side);
		adj.put(2, aAng);
		adj.put(3, normaliseAngle(tip - dir * aAng));
		adj.put(4, normaliseAngle(start));
		adj.put(5, thh / side);
		node.adjustments = adj;
		node.curvePreset = cw ? "circularArrow" : "leftCircularArrow";
		handEdits(node);
		return true;
	}

	/**
	 * A curved connector's hand edits (Segmented Cycle's arrowWedge1, Word's rounds cr082-edit cycle8-02 to -05 and
	 * cr082-open op05): custScaleX / Y scale its box about its centre (150 % wide: 566.40 for 377.60; 50 to 150 % tall:
	 * 188.80 to 566.40), the arc's adjustments as they were; custLinFactX / Y and custLinFactNeighborX / Y alike move
	 * it by that fraction of its own (unscaled) width / height (30 %: 113.28; 50 %: 188.80), the box's centre held
	 * inside the diagram's frame (100 %: the centre at the frame's right edge, 461.20 + 188.80 = 650; -100 % up: at
	 * its top). Not ported: Word caches the wedge at custScaleY 50 and 70 % as a leftCircularArrow, at 90 % and above
	 * and the second wedge at 70 % as a circularArrow (phase 8 findings, section 14).
	 */
	private static void handEdits(LayoutNode node) {
		org.docx4j.dml.diagram.CTElemPropSet pr = node.point == null ? null : node.point.presByName.get(node.name);
		if (pr == null || node.box == null) {
			return;
		}
		Box b = node.box;
		double sx = AlgLinear.custScale(node, true), sy = AlgLinear.custScale(node, false);
		double w = b.w * sx, h = b.h * sy;
		double cx = b.x + b.w / 2, cy = b.y + b.h / 2;
		double fx = fraction(pr.getCustLinFactX()) + fraction(pr.getCustLinFactNeighborX());
		double fy = fraction(pr.getCustLinFactY()) + fraction(pr.getCustLinFactNeighborY());
		if (sx == 1 && sy == 1 && fx == 0 && fy == 0) {
			return;
		}
		node.laidOut = b;
		Box frame = node.root().box;
		cx += fx * b.w;
		cy += fy * b.h;
		if (frame != null) {
			cx = Math.max(frame.x, Math.min(cx, frame.x + frame.w));
			cy = Math.max(frame.y, Math.min(cy, frame.y + frame.h));
		}
		node.box = new Box(cx - w / 2, cy - h / 2, w, h);
	}

	private static double fraction(Integer v) {
		return v == null ? 0 : v / 100000.0;
	}

	/**
	 * The node's values set by its parent's constraints off the parent's diam (a cycle's diameter: the connector's
	 * diam, its userA, its arrow dimensions), read again now the parent has its diam.
	 */
	private static void rederiveFromParent(LayoutNode node) {
		LayoutNode parent = node.parent;
		if (parent == null || parent.values.get("diam") == null) {
			return;
		}
		double diam = parent.values.get("diam");
		for (Constraint c : parent.constraints) {
			if (!"diam".equals(c.refType) || !("self".equals(c.refFor) && c.refForName == null)) {
				continue;
			}
			if (Constraints.related(parent, c.rel, c.forName, c.ptType).contains(node)) {
				node.values.put(c.type, diam * c.fact);
			}
		}
	}

	/**
	 * Where a ring {cx, cy, r} crosses a box's boundary: leaving it ({@code out}) or entering it, in the direction run,
	 * nearest the box's centre along the ring: {x, y}; null where the ring misses the box.
	 */
	static double[] ringCrossing(Box b, double[] ring, boolean cw, boolean out) {
		double cx = ring[0], cy = ring[1], r = ring[2];
		double centre = Math.toDegrees(Math.atan2(b.y + b.h / 2 - cy, b.x + b.w / 2 - cx));
		java.util.List<double[]> hits = new java.util.ArrayList<>();
		double[] xs = { b.x, b.x + b.w }, ys = { b.y, b.y + b.h };
		for (double x : xs) {
			double dx = x - cx;
			if (Math.abs(dx) <= r) {
				double dy = Math.sqrt(r * r - dx * dx);
				for (double y : new double[] { cy - dy, cy + dy }) {
					if (y >= b.y - 1e-9 && y <= b.y + b.h + 1e-9) {
						hits.add(new double[] { x, y });
					}
				}
			}
		}
		for (double y : ys) {
			double dy = y - cy;
			if (Math.abs(dy) <= r) {
				double dx = Math.sqrt(r * r - dy * dy);
				for (double x : new double[] { cx - dx, cx + dx }) {
					if (x >= b.x - 1e-9 && x <= b.x + b.w + 1e-9) {
						hits.add(new double[] { x, y });
					}
				}
			}
		}
		double[] best = null;
		double bestTravel = Double.POSITIVE_INFINITY;
		for (double[] p : hits) {
			double a = Math.toDegrees(Math.atan2(p[1] - cy, p[0] - cx));
			// the travel from the centre's angle forward (leaving), or back to it (entering)
			double d = (cw == out ? a - centre : centre - a) % 360;
			if (d < -1e-9) {
				d += 360;
			}
			if (d < bestTravel) {
				bestTravel = d;
				best = p;
			}
		}
		return best;
	}

	/**
	 * A curved connector between two items of one ring (Radial Cycle, connRout curve, ends ctr): Word
	 * caches a blockArc from the source's angle to the destination's, clockwise, its thickness the
	 * connector's stem (0.6 h without arrowheads), in a square on the ring's centre 2r + half that thickness across
	 * (329.20 pt in the gallery's hier5, 307.72 in flat3).
	 */
	private static boolean ringArc(LayoutNode node, LayoutNode src, LayoutNode dst) {
		LayoutNode cycle = src.parent;
		while (cycle != null && cycle.ring == null) {
			cycle = cycle.parent;
		}
		if (cycle == null || !isDescendant(dst, cycle)) {
			return false;
		}
		double cx = cycle.ring[0], cy = cycle.ring[1], r = cycle.ring[2];
		// a ring item moved along its radius by custRadScaleRad takes its arcs with it: each arc is the circle of the ring's
		// radius through both its items' centres, at least a semicircle (the radius half the chord where the ring's can't
		// reach), its centre on the ring's side (Radial Cycle, Word's round cr082-open2: a spoke at 80, 120 and 140 % of
		// the radius; two spokes moved; at 3, 4 and 5 spokes: q01). With both items on the ring it is the ring.
		double[] through = throughBoth(src.box, dst.box, cx, cy, r);
		if (through != null) {
			cx = through[0];
			cy = through[1];
			r = through[2];
		}
		// the connector's h, its stem without arrowheads (0.6 h: flat3's 14.28 pt of 23.81)
		boolean heads = "arr".equals(node.alg.param("begSty")) || !"noArr".equals(
				node.alg.param("endSty") == null ? "arr" : node.alg.param("endSty"));
		double t = thickness(node, node.box.h) * (heads ? 1 : DEFAULT_STEM);
		if (!(r > 0) || !(t > 0)) {
			return false;
		}
		double d = 2 * r + t / 2;
		node.box = new Box(cx - d / 2, cy - d / 2, d, d);
		node.arc = new double[] { angle(src.box, cx, cy), angle(dst.box, cx, cy), t / d };
		node.values.put("connDist", r);
		node.rotation = 0;
		return true;
	}

	/**
	 * The circle {cx, cy, r} of radius {@code r} (or half the chord, where larger) through the centres of two boxes,
	 * its centre the one nearer the ring's; null where both centres sit on the ring already (within 1 pt).
	 */
	static double[] throughBoth(Box a, Box b, double ringX, double ringY, double r) {
		double ax = a.x + a.w / 2, ay = a.y + a.h / 2, bx = b.x + b.w / 2, by = b.y + b.h / 2;
		boolean aOn = Math.abs(Math.hypot(ax - ringX, ay - ringY) - r) < 1, bOn = Math.abs(Math.hypot(bx - ringX, by - ringY) - r) < 1;
		if (aOn && bOn) {
			return null;
		}
		double chord = Math.hypot(bx - ax, by - ay);
		if (!(chord > 1e-9)) {
			return null;
		}
		double radius = Math.max(r, chord / 2);
		double mx = (ax + bx) / 2, my = (ay + by) / 2;
		double ux = (bx - ax) / chord, uy = (by - ay) / chord;
		double off = Math.sqrt(Math.max(0, radius * radius - chord * chord / 4));
		double c1x = mx - uy * off, c1y = my + ux * off, c2x = mx + uy * off, c2y = my - ux * off;
		boolean first = Math.hypot(c1x - ringX, c1y - ringY) <= Math.hypot(c2x - ringX, c2y - ringY);
		return new double[] { first ? c1x : c2x, first ? c1y : c2y, radius };
	}

	private static double angle(Box b, double cx, double cy) {
		double a = Math.toDegrees(Math.atan2(b.y + b.h / 2 - cy, b.x + b.w / 2 - cx));
		return ((Math.round(a * 1000) / 1000.0) % 360 + 360) % 360;
	}

	private static boolean isDescendant(LayoutNode n, LayoutNode ancestor) {
		for (LayoutNode a = n.parent; a != null; a = a.parent) {
			if (a == ancestor) {
				return true;
			}
		}
		return false;
	}

	/** A 1D line whose ends are auto (or unstated) and which isn't bent. */
	private static boolean autoStraight(LayoutNode node) {
		String rout = node.alg.param("connRout");
		String beg = node.alg.param("begPts"), end = node.alg.param("endPts");
		return (rout == null || "stra".equals(rout)) && (beg == null || "auto".equals(beg))
				&& (end == null || "auto".equals(end));
	}

	/**
	 * Basic Radial's spokes: a 1D line from the source's edge to the destination's on the line
	 * through their centres, cached as {@link #straightLine} does; false where it can't be.
	 */
	private static boolean centreLine(LayoutNode node, LayoutNode src, LayoutNode dst) {
		double sx = src.box.x + src.box.w / 2, sy = src.box.y + src.box.h / 2;
		double ex = dst.box.x + dst.box.w / 2, ey = dst.box.y + dst.box.h / 2;
		double length = Math.hypot(ex - sx, ey - sy);
		if (!(length > 0)) {
			return false;
		}
		double dx = (ex - sx) / length, dy = (ey - sy) / length;
		double a = edgeDistance(src, src.box, dx, dy), b = length - edgeDistance(dst, dst.box, dx, dy);
		// where the shapes overlap (a hub moved onto a spoke) the line still runs from the source's
		// edge to the destination's, backwards (round cr082-radial, r4-03: rot 241.98, 35.33 long)
		if (Math.abs(b - a) < 1e-9) {
			return false;
		}
		double[] beg = { sx + dx * a, sy + dy * a }, end = { sx + dx * b, sy + dy * b };
		if (!straightLine(node, beg, end)) {
			return false;
		}
		node.values.put("connDist", Math.abs(b - a));
		return true;
	}

	/** v held between the two ends a and b. */
	private static double between(double v, double a, double b) {
		return Math.max(Math.min(a, b), Math.min(Math.max(a, b), v));
	}

	/**
	 * Whether a right-angled route can leave beg along its way out and arrive at end along its way
	 * in: each leg runs from the one point toward the other.
	 */
	private static boolean bendable(double[] beg, double[] end) {
		double dx = end[0] - beg[0], dy = end[1] - beg[1];
		boolean begVertical = beg[2] == 0, endVertical = end[2] == 0;
		double leave = begVertical ? dy * beg[3] : dx * beg[2];
		double arrive = endVertical ? -dy * end[3] : -dx * end[2];
		return leave >= -1e-9 && arrive >= -1e-9;
	}

	private static double normaliseAngle(double degrees) {
		double rounded = Math.round(degrees * 1000) / 1000.0;
		return ((rounded % 360) + 360) % 360;
	}

	/**
	 * The connector's thickness: a parent constraint that sizes it off a content node is
	 * re-derived from that node's final box, then the connector's own size constraints apply.
	 */
	static double thickness(LayoutNode node, double fallback) {
		LayoutNode parent = node.parent;
		boolean resized = false;
		java.util.Set<String> named = new java.util.HashSet<>();
		if (parent != null) {
			for (Constraint c : parent.constraints) {
				if (!isSize(c.type) || !isSize(c.refType) || ("self".equals(c.refFor) && c.refForName == null)) {
					continue;
				}
				List<LayoutNode> targets = Constraints.related(parent, c.rel, c.forName, c.ptType);
				if (!targets.contains(node)) {
					continue;
				}
				List<LayoutNode> refs = Constraints.related(parent, c.refFor, c.refForName, c.refPtType);
				LayoutNode ref = refs.isEmpty() ? null : refs.get(0);
				if (ref == null || ref.box == null || "conn".equals(ref.algType())) {
					continue;
				}
				// the node's size before its hand scale (custScaleX/Y)
				double base = "w".equals(c.refType) ? ref.box.w / AlgLinear.custScale(ref, true)
						: ref.box.h / AlgLinear.custScale(ref, false);
				if (base > 0) {
					node.values.put(c.type, base * c.fact);
					resized = true;
					if (c.forName != null) {
						named.add(c.type);
					}
				}
			}
		}
		if (resized) {
			for (Constraint c : node.constraints) {
				// a size an ancestor states for the node by name wins over the node's own literal (Gear's connector1:
				// h 10 mm of its own, 0.1 of gear1's w for it by name; Word's stem is 0.6 of the 22 pt), as a margin
				// and a font size do (Constraints.yieldsToAncestor; CR-082 phase 8, findings 10.5)
				boolean literal = "none".equals(c.refType) && "none".equals(c.op);
				if (LayoutDriver.isSelfSizeConstraint(c) && !(literal && named.contains(c.type))) {
					Constraints.apply(node, c);
				}
			}
			// the arrow's own dimensions follow its re-derived size
			for (Constraint c : node.constraints) {
				if ("self".equals(c.rel) && ARROW_DIMENSIONS.contains(c.type)) {
					Constraints.apply(node, c);
				}
			}
		}
		// h is the size across the line, whichever way the line runs (Word's round cr082-step3, k1)
		Double v = node.values.get("h");
		double across = resized && v != null && v > 0 ? v : fallback;
		// an arrow's box holds its head and its stem: the thicker of hArH (else h) and stemThick (else
		// 0.6 h); a connector without heads is its stem (Process List: hArH = 0.5 h; Numbered Dots
		// Vertical: stemThick = 0.3 h; Vertical Bending Process, none stated: 0.6 h)
		Double head = node.values.get("hArH");
		Double stated = node.values.get("stemThick");
		double stem = stated != null && stated > 0 ? stated : DEFAULT_STEM * across;
		String preset = preset(node);
		if (preset != null && !"rect".equals(preset)) {
			return Math.max(head != null && head > 0 ? head : across, stem);
		}
		if ("rect".equals(preset) && "conn".equals(node.shape.type)) {
			return stem;
		}
		return across;
	}

	/** A stem's thickness where none is stated, as a fraction of the size across the flow. */
	static final double DEFAULT_STEM = 0.6;

	private static final java.util.Set<String> ARROW_DIMENSIONS = new java.util.HashSet<>(
			java.util.Arrays.asList("wArH", "hArH", "stemThick"));

	private static boolean isSize(String type) {
		return "w".equals(type) || "h".equals(type);
	}

	/**
	 * From a shape's centre to its outline along (dx, dy). A hidden geometry (hideGeom) is its box:
	 * Radial List's spokes leave the hub's connSite, a hidden ellipse, at its box's edge (round
	 * cr082-radiallist).
	 */
	static double edgeDistance(LayoutNode shape, Box box, double dx, double dy) {
		double halfW = box.w / 2;
		double halfH = box.h / 2;
		if (shape.shape != null && "ellipse".equals(shape.shape.type) && !shape.shape.hideGeom && halfW > 0
				&& halfH > 0) {
			return (halfW * halfH) / Math.hypot(halfH * dx, halfW * dy);
		}
		double tx = dx == 0 ? Double.POSITIVE_INFINITY : halfW / Math.abs(dx);
		double ty = dy == 0 ? Double.POSITIVE_INFINITY : halfH / Math.abs(dy);
		return Math.min(tx, ty);
	}

	/** The preset a placed conn node draws, or null when it draws none. */
	static String preset(LayoutNode node) {
		String type = node.shape == null ? null : node.shape.type;
		if (type == null || node.shape.hideGeom || !node.values.containsKey("connDist")) {
			return null;
		}
		if (node.path != null) {
			return "conn".equals(type) ? "custGeom" : type;
		}
		if (node.curvePreset != null) {
			return node.curvePreset;
		}
		if (node.arc != null) {
			return "blockArc";
		}
		if (!"conn".equals(type)) {
			return type;
		}
		String dim = node.alg.param("dim");
		String rout = node.alg.param("connRout");
		if (!"2D".equals(dim == null ? "2D" : dim) || !"stra".equals(rout == null ? "stra" : rout)) {
			return null;
		}
		String begSty = node.alg.param("begSty");
		String endSty = node.alg.param("endSty");
		boolean begin = "arr".equals(begSty == null ? "noArr" : begSty);
		boolean end = "arr".equals(endSty == null ? "arr" : endSty);
		if (begin && end) {
			return "leftRightArrow";
		}
		if (begin) {
			return "leftArrow";
		}
		return end ? "rightArrow" : "rect";
	}
}
