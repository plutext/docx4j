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
    Word's round cr082-handedits and the gallery's caches measured it: an arrow is as thick
    as its head (hArH), a connector without heads as its stem (stemThick, else 0.6 of the size
    across), where unstated the size across the placing algorithm's flow (w in a vertical lin,
    else h), read off the joined node's size before its hand scale; and where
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
		return found[0] != null ? found[0] : found[1];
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
		LayoutNode src = find(root, ends[0], node.alg.param("srcNode"), node);
		LayoutNode dst = find(root, ends[1], node.alg.param("dstNode"), node);
		if (src != null && dst != null) {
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
				// the size across is across the parent algorithm's flow, whichever way this line
				// runs: a vertical lin's w, a row snake's h even between its lines (Basic Bending
				// Process), a cycle's h (Basic Cycle)
				boolean vertical = flowsVertically(node.parent);
				double thickness = thickness(node, vertical ? box.w : box.h, vertical);
				node.box = new Box(cx - arrowLength / 2, cy - thickness / 2, arrowLength, thickness);
				node.rotation = normaliseAngle(Math.toDegrees(Math.atan2(dy, dx)));
			}
		}
		for (LayoutNode c : node.children) {
			c.box = node.box.copy();
			c.rotation = node.rotation;
		}
	}

	/** Whether the algorithm placing the connector is a lin flowing down the page (fromT, fromB). */
	static boolean flowsVertically(LayoutNode parent) {
		if (parent == null) {
			return false;
		}
		if ("lin".equals(parent.algType())) {
			String dir = parent.alg.param("linDir");
			return "fromT".equals(dir) || "fromB".equals(dir);
		}
		// a column snake's transitions keep h (Vertical Bending Process)
		return false;
	}

	private static double normaliseAngle(double degrees) {
		double rounded = Math.round(degrees * 1000) / 1000.0;
		return ((rounded % 360) + 360) % 360;
	}

	/**
	 * The connector's thickness: a parent constraint that sizes it off a content node is
	 * re-derived from that node's final box, then the connector's own size constraints apply.
	 */
	static double thickness(LayoutNode node, double fallback, boolean vertical) {
		LayoutNode parent = node.parent;
		boolean resized = false;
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
				}
			}
		}
		if (resized) {
			for (Constraint c : node.constraints) {
				if (LayoutDriver.isSelfSizeConstraint(c)) {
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
		// across the flow: h, or w where a lin places it down the page
		Double v = node.values.get(vertical ? "w" : "h");
		double across = resized && v != null && v > 0 ? v : fallback;
		// an arrow is as thick as its head (Process List: hArH = 0.5 h, where the slot is h); a
		// connector without heads is its stem (Numbered Dots Vertical: stemThick = 0.3 h; Vertical
		// Bending Process, none stated: 0.6 of the size across)
		String preset = preset(node);
		if (preset != null && !"rect".equals(preset)) {
			Double head = node.values.get("hArH");
			return head != null && head > 0 ? head : across;
		}
		if ("rect".equals(preset) && "conn".equals(node.shape.type)) {
			Double stem = node.values.get("stemThick");
			return stem != null && stem > 0 ? stem : DEFAULT_STEM * across;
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

	/** From a shape's centre to its outline along (dx, dy). */
	static double edgeDistance(LayoutNode shape, Box box, double dx, double dy) {
		double halfW = box.w / 2;
		double halfH = box.h / 2;
		if (shape.shape != null && "ellipse".equals(shape.shape.type) && halfW > 0 && halfH > 0) {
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
