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
    src/core/diagram/engine/alg-cycle.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0. Changed by Plutext: a shrunk ring item's width is on Word's bisection grid,
    the ring at the exact fit, where ooxml took the exact fit for both (CR-082 phase 4, findings section 13.6).

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.chart.render.smartart.layout.DataModel.Point;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Constraint;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;

/**
 * The cycle algorithm (ECMA-376 Part 1, 21.4.2): the children placed evenly round a ring in the
 * node's box. stAng (clockwise from 12 o'clock) places the first; spanAng sweeps a full ring when
 * |spanAng| &gt;= 360, otherwise the last lands spanAng from the first (n - 1 gaps).
 * ctrShpMap="fNode" takes the first content point off the ring to the centre (Radial Cycle's hub).
 * rotPath="alongPath" turns each item to the path's tangent.
 *
 * <p>ooxml's model: where an item is 1 wide, the ring's radius makes the chord between neighbours
 * 1 + the gap, then ring and items are scaled together by one factor to fit in the box, the slack
 * centred. Only the plain ring and the fNode hub. Changed by Plutext: where the ring shrinks
 * the item, its width is the width its constraints gave it times a scale on Word's bisection grid
 * ({@link AlgLinear#bisect}), while the ring keeps the exact fit; ooxml took the exact fit for
 * both.</p>
 */
final class AlgCycle {

	private AlgCycle() {
	}

	/** The gap between ring items, as a fraction of an item's width, where the layout states none. */
	static final double DEFAULT_GAP_RATIO = 0.5;

	/**
	 * The children presenting each content point, a group per point; a transition's label (a tx
	 * shape presenting a sibTrans) isn't a ring item.
	 */
	private static List<List<LayoutNode>> groupContentChildren(LayoutNode node) {
		Map<Point, List<LayoutNode>> byPoint = new LinkedHashMap<>();
		for (LayoutNode c : node.children) {
			if (!c.point.isContent()) {
				continue;
			}
			byPoint.computeIfAbsent(c.point, k -> new ArrayList<>()).add(c);
		}
		return new ArrayList<>(byPoint.values());
	}

	/**
	 * The ring's stated sibSp or sp, as a fraction of an item's width: the constraint's fact (its
	 * reference, an item's w, has by then been set to the node's), or a val under 1.
	 */
	private static double gapRatio(LayoutNode node) {
		for (Constraint c : node.constraints) {
			if (!"self".equals(c.rel) || (!"sibSp".equals(c.type) && !"sp".equals(c.type))) {
				continue;
			}
			if (!"none".equals(c.refType)) {
				return Math.max(0, c.fact);
			}
			if (c.hasVal) {
				return c.val < 1 ? Math.max(0, c.val) : DEFAULT_GAP_RATIO;
			}
		}
		return DEFAULT_GAP_RATIO;
	}

	/** A ring item's own h / w (a self-scoped constraint by reference); square by default. */
	private static double aspect(List<LayoutNode> group) {
		for (LayoutNode item : group) {
			for (Constraint c : item.constraints) {
				if (!"self".equals(c.rel) || "none".equals(c.refType) || c.fact <= 0) {
					continue;
				}
				if ("h".equals(c.type) && "w".equals(c.refType)) {
					return c.fact;
				}
				if ("w".equals(c.type) && "h".equals(c.refType)) {
					return 1 / c.fact;
				}
			}
		}
		return 1;
	}

	private static void place(List<LayoutNode> group, double x, double y, double w, double h) {
		for (LayoutNode item : group) {
			item.box = new Box(x, y, w, h);
		}
	}

	private static void placeCentred(List<LayoutNode> group, double cx, double cy, double w, double h) {
		place(group, cx - w / 2, cy - h / 2, w, h);
	}

	private static double normalise(double degrees) {
		return ((degrees % 360) + 360) % 360;
	}

	private static void rotate(List<LayoutNode> group, double degrees) {
		for (LayoutNode item : group) {
			item.rotation = normalise(degrees);
		}
	}

	/** A child at a point that is neither content nor a transition (the cycle's own): the hub. */
	private static List<LayoutNode> ownHub(LayoutNode node) {
		List<LayoutNode> out = new ArrayList<>();
		for (LayoutNode c : node.children) {
			if (!c.point.isContent() && !isTransition(c)) {
				out.add(c);
			}
		}
		return out.isEmpty() ? null : out;
	}

	private static boolean isTransition(LayoutNode c) {
		return c.point.type == DataModel.PointType.SIB_TRANS || c.point.type == DataModel.PointType.PAR_TRANS;
	}

	/** Transitions (a conn and its label) get a box at the centre: the connector pass re-places them. */
	private static void placeTransitions(LayoutNode node, double cx, double cy, double fallbackW, double fallbackH) {
		for (LayoutNode c : node.children) {
			if (c.point.isContent() || !isTransition(c)) {
				continue;
			}
			double[] size = LayoutDriver.preferredSize(c, fallbackW, fallbackH);
			double w = Math.max(1, size[0]);
			double h = Math.max(1, size[1]);
			c.box = new Box(cx - w / 2, cy - h / 2, w, h);
		}
	}

	private static double param(LayoutNode node, String name, double fallback) {
		String p = node.alg.param(name);
		if (p == null) {
			return fallback;
		}
		try {
			double v = Double.parseDouble(p);
			return Double.isFinite(v) ? v : fallback;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	/** Radial List's layout. */
	static final String RADIAL_LIST = "urn:microsoft.com/office/officeart/2005/8/layout/radial2";

	/**
	 * Radial List's ring radius over its hub's width, by spoke count (1 to 5, its chMax), measured in
	 * Word's caches and the same at every frame (round cr082-radiallist): only one spoke follows the
	 * radial rule (hub and content half widths and the literal sp, to 0.5 pt); no rule found for 2 to 5.
	 */
	static final double[] RADIAL_LIST_RATIO = { 1.3694, 1.4532, 1.4787, 1.4931, 2.0556 };

	/**
	 * Where curved transitions draw the ring, the arc between neighbouring spokes' edges, in sibSp:
	 * measured 0.61 of a spoke's width against sibSp's 0.3 for 6 to 10 spokes, constant to 0.002 where
	 * the arc per spoke drifts from 1.628 to 1.618 (Fable's review, round cr082-radialcycle): twice
	 * sibSp and Word's usual 1 to 2 % radius excess; exactly twice puts one probe of 16 off.
	 */
	static final double EDGE_ARC_SIBSP = 0.61 / 0.3;

	/** The radius at which n spokes of width w leave arcs of gap between their edges: bisected. */
	static double edgeArcRadius(int n, double w, double gap) {
		double lo = w / 2, hi = n * (w + gap);
		for (int i = 0; i < 100; i++) {
			double r = (lo + hi) / 2;
			double edge = (2 * Math.PI / n - 2 * Math.asin(Math.min(1, w / (2 * r)))) * r;
			if (edge < gap) {
				lo = r;
			} else {
				hi = r;
			}
		}
		return hi;
	}

	/** The h of the cycle's curved transitions (connRout curve), unscaled; -1 where it has none. */
	private static double curvedTransitionH(LayoutNode node) {
		for (LayoutNode c : node.children) {
			if (isTransition(c) && "conn".equals(c.algType()) && "curve".equals(c.alg.param("connRout"))) {
				return value(c, "h");
			}
		}
		return -1;
	}

	private static boolean sized(List<LayoutNode> group) {
		Double w = group.get(0).values.get("w");
		return w != null && w > 0;
	}

	private static double value(LayoutNode node, String type) {
		Double v = node.values.get(type);
		return v == null ? 0 : Math.max(0, v);
	}

	/**
	 * A ring round a hub whose size its constraints state (Basic Radial, Radial Cycle): every item
	 * at the size its constraints give it, the ring's radius the hub's and an item's half widths
	 * and sp apart, or, where more, the chord between neighbours an item's width and sibSp; the
	 * whole fitted to the box by one scale, the slack centred; the items on Word's bisection grid
	 * of their size, the ring at the exact fit (as {@link #arrange}'s plain ring).
	 */
	private static void arrangeRadial(LayoutNode node, Box box, List<LayoutNode> hub, List<List<LayoutNode>> groups,
			double stAng, double step, double hOverW, boolean rotPath) {
		int n = groups.size();
		double hubW = value(hub.get(0), "w");
		double hubH = hubW * Math.max(0.01, aspect(hub));
		double itemW = value(groups.get(0).get(0), "w");
		double itemH = itemW * hOverW;
		double sinHalf = Math.sin(Math.toRadians(Math.abs(step)) / 2);
		double radial = (Math.max(hubW, hubH) + Math.max(itemW, itemH)) / 2 + value(node, "sp");
		double chord = sinHalf > 1e-6 ? (itemW + value(node, "sibSp")) / (2 * sinHalf) : 0;
		double r = Math.max(radial, chord);
		// a ring drawn by curved transitions (Radial Cycle's arcs): Word leaves twice sibSp of the
		// ring between neighbouring spokes' edges ({@link #EDGE_ARC_SIBSP}), and counts the ring itself,
		// out to the radius plus the transitions' h, in the drawing it fits (3 and 5 spokes: 954/4096
		// at 650 x 400), round cr082-radialcycle
		double arcH = curvedTransitionH(node);
		// Radial List: its spokes count as their composite's content (title, gap and text, 1.56 of the
		// hub where the composite states 1.5), and the ring's radius is measured per spoke count, no
		// rule found (round cr082-radiallist, constant across frames)
		double boundW = itemW, boundH = itemH;
		if (RADIAL_LIST.equals(node.root().layoutId) && n <= RADIAL_LIST_RATIO.length
				&& "composite".equals(groups.get(0).get(0).algType())) {
			double[] content = AlgLinear.contentSize(groups.get(0).get(0), itemW, itemH);
			if (content[0] > 0 && content[1] > 0) {
				boundW = content[0];
				boundH = content[1];
			}
			r = RADIAL_LIST_RATIO[n - 1] * hubW;
		}
		if (arcH >= 0 && Math.abs(step) * n >= 359.999) {
			r = Math.max(r, edgeArcRadius(n, itemW, EDGE_ARC_SIBSP * value(node, "sibSp")));
		}
		double[] xs = new double[n], ys = new double[n];
		double minX = -hubW / 2, maxX = hubW / 2, minY = -hubH / 2, maxY = hubH / 2;
		if (arcH >= 0) {
			minX = Math.min(minX, -(r + arcH));
			maxX = Math.max(maxX, r + arcH);
			minY = Math.min(minY, -(r + arcH));
			maxY = Math.max(maxY, r + arcH);
		}
		for (int i = 0; i < n; i++) {
			double a = Math.toRadians(stAng + i * step - 90);
			xs[i] = r * Math.cos(a);
			ys[i] = r * Math.sin(a);
			minX = Math.min(minX, xs[i] - boundW / 2);
			maxX = Math.max(maxX, xs[i] + boundW / 2);
			minY = Math.min(minY, ys[i] - boundH / 2);
			maxY = Math.max(maxY, ys[i] + boundH / 2);
		}
		double scale = Math.min(box.w / (maxX - minX), box.h / (maxY - minY));
		double item = AlgLinear.gridScale(Math.min(1, scale));
		// a length the layout states (a spoke's 5 mm thickness) scales with the ring
		for (LayoutNode c : node.flatten()) {
			c.hierScale = scale;
		}
		double offsetX = box.x + (box.w - (maxX - minX) * scale) / 2 - minX * scale;
		double offsetY = box.y + (box.h - (maxY - minY) * scale) / 2 - minY * scale;
		for (int i = 0; i < n; i++) {
			placeCentred(groups.get(i), offsetX + xs[i] * scale, offsetY + ys[i] * scale, itemW * item, itemH * item);
			if (rotPath) {
				rotate(groups.get(i), stAng + i * step);
			}
		}
		placeCentred(hub, offsetX, offsetY, hubW * item, hubH * item);
		handEdits(node, box, hub, groups, offsetX, offsetY, r * scale, step);
		node.ring = new double[] { offsetX, offsetY, r * scale };
		placeTransitions(node, offsetX, offsetY, itemW * item, itemH * item);
	}

	static void arrange(LayoutNode node) {
		Box box = node.box;
		if (box == null) {
			return;
		}
		List<List<LayoutNode>> groups = groupContentChildren(node);
		if (groups.isEmpty()) {
			return;
		}
		List<LayoutNode> hub = null;
		if ("fNode".equals(node.alg.param("ctrShpMap"))) {
			// a hub at the diagram's own point, presenting the first child (Radial List's centerShape),
			// else the first content point's
			hub = ownHub(node);
			if (hub == null) {
				hub = groups.remove(0);
			}
		}
		int n = groups.size();
		double cx0 = box.x + box.w / 2;
		double cy0 = box.y + box.h / 2;
		if (n == 0) {
			if (hub != null) {
				place(hub, box.x, box.y, box.w, box.h);
			}
			placeTransitions(node, cx0, cy0, box.w, box.h);
			return;
		}
		double hOverW = Math.max(0.01, aspect(groups.get(0)));
		double gap = gapRatio(node);
		double stAng = param(node, "stAng", 0);
		double spanAng = param(node, "spanAng", 360);
		boolean rotPath = "alongPath".equals(node.alg.param("rotPath"));

		// Radial List's one spoke round its sized hub is a ring of one (round cr082-radiallist: the
		// spoke at stAng, the radius its measured ratio); other layouts' one spoke is unmeasured
		boolean ringOfOne = RADIAL_LIST.equals(node.root().layoutId) && Math.abs(spanAng) >= 360 && hub != null
				&& sized(hub) && sized(groups.get(0));
		if (n == 1 && !ringOfOne) {
			double w0 = box.w;
			double h0 = Math.min(box.h, box.w * hOverW);
			placeCentred(groups.get(0), cx0, cy0, w0, h0);
			if (rotPath) {
				rotate(groups.get(0), stAng);
			}
			if (hub != null) {
				placeCentred(hub, cx0, cy0, w0 / 4, h0 / 4);
			}
			placeTransitions(node, cx0, cy0, w0, h0);
			return;
		}

		boolean full = Math.abs(spanAng) >= 360;
		double step = full ? spanAng / n : spanAng / (n - 1);
		if (hub != null && sized(hub) && sized(groups.get(0))) {
			arrangeRadial(node, box, hub, groups, stAng, step, hOverW, rotPath);
			return;
		}
		double sinHalf = Math.sin(Math.toRadians(Math.abs(step)) / 2);
		// the chord between neighbours is (1 + gap) item widths
		double r0 = sinHalf > 1e-6 ? (1 + gap) / (2 * sinHalf) : 0;
		double[] xs = new double[n];
		double[] ys = new double[n];
		double minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY;
		double minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
		double halfW = 0.5, halfH = hOverW / 2;
		for (int i = 0; i < n; i++) {
			double a = Math.toRadians(stAng + i * step - 90);
			xs[i] = r0 * Math.cos(a);
			ys[i] = r0 * Math.sin(a);
			minX = Math.min(minX, xs[i] - halfW);
			maxX = Math.max(maxX, xs[i] + halfW);
			minY = Math.min(minY, ys[i] - halfH);
			maxY = Math.max(maxY, ys[i] + halfH);
		}
		double boundW = Math.max(1e-6, maxX - minX);
		double boundH = Math.max(1e-6, maxY - minY);
		// one scale for both axes, the slack centred. The ring stays at that scale; the item is
		// on Word's bisection grid of the width its constraints gave it (Basic Cycle: 548/2048 of
		// 650 pt; the cached centres lie on the exact ring to 0.003 pt)
		double scale = Math.min(box.w / boundW, box.h / boundH);
		double itemScale = scale;
		Double refW = groups.get(0).get(0).values.get("w");
		if (refW != null && refW > 0 && scale < refW) {
			itemScale = AlgLinear.gridScale(scale / refW) * refW;
		}
		double offsetX = box.x + (box.w - boundW * scale) / 2;
		double offsetY = box.y + (box.h - boundH * scale) / 2;
		double itemW = itemScale;
		double itemH = hOverW * itemScale;
		for (int i = 0; i < n; i++) {
			double cx = (xs[i] - minX) * scale + offsetX;
			double cy = (ys[i] - minY) * scale + offsetY;
			placeCentred(groups.get(i), cx, cy, itemW, itemH);
			if (rotPath) {
				rotate(groups.get(i), stAng + i * step);
			}
		}
		if (hub != null) {
			double hubCx = -minX * scale + offsetX;
			double hubCy = -minY * scale + offsetY;
			// the largest hub clearing every ring item's edge
			double naturalHub = Math.max(0, r0 - Math.max(halfW, halfH));
			double hubSize = Math.max(1, naturalHub * scale * 2);
			placeCentred(hub, hubCx, hubCy, hubSize, hubSize);
		}
		handEdits(node, box, hub, groups, -minX * scale + offsetX, -minY * scale + offsetY, r0 * scale, step);
		node.ring = new double[] { -minX * scale + offsetX, -minY * scale + offsetY, r0 * scale };
		placeTransitions(node, cx0, cy0, itemW, itemH);
	}

	/**
	 * custRadScaleInc turns an item about the ring's centre by its fraction of half the step between items
	 * (Basic Radial and Basic Cycle with 3 items, round cr082-step3 c1-09, -10, c2-06: 20% turns 12 degrees; the
	 * survey's 5- and 7-spoke radials confirm half the step, not a fixed angle).
	 */
	static final double INC_UNIT = 0.5;

	private static double fraction(Integer v) {
		return v == null ? 0 : v / 100000.0;
	}

	private static org.docx4j.dml.diagram.CTElemPropSet prSet(LayoutNode item) {
		return item.point.presByName.get(item.name);
	}

	/**
	 * A ring's hand edits (Word's round cr082-step3, c1 Basic Radial and c2 Basic Cycle): an item's
	 * custScaleX / Y scales it about its centre and the drawing is centred in the box again, not
	 * refitted; then an item's custRadScaleRad moves its centre along its radius from the ring's
	 * centre by that factor and its custRadScaleInc turns it about that centre ({@link #INC_UNIT}),
	 * held inside the box, nothing else moving. The hub's custLinFactX / Y and
	 * custLinFactNeighborX / Y alike move it by that fraction of the ring's diameter as laid out,
	 * held inside the box (Basic Radial, round cr082-radial, r4: 10, 30, 50, -30 % of 2r; the same
	 * with the spokes' radius or the hub's width edited); a ring item's own moves are ignored.
	 */
	private static void handEdits(LayoutNode node, Box box, List<LayoutNode> hub, List<List<LayoutNode>> groups,
			double cx, double cy, double radius, double step) {
		List<List<LayoutNode>> all = new ArrayList<>(groups);
		if (hub != null) {
			all.add(hub);
		}
		boolean scaled = false;
		for (List<LayoutNode> group : all) {
			for (LayoutNode item : group) {
				Box before = item.box;
				AlgComposite.handScale(item);
				scaled |= item.box != before;
			}
		}
		if (scaled) {
			double x0 = Double.POSITIVE_INFINITY, y0 = Double.POSITIVE_INFINITY;
			double x1 = Double.NEGATIVE_INFINITY, y1 = Double.NEGATIVE_INFINITY;
			for (List<LayoutNode> group : all) {
				for (LayoutNode item : group) {
					Box b = item.box;
					x0 = Math.min(x0, b.x);
					y0 = Math.min(y0, b.y);
					x1 = Math.max(x1, b.x + b.w);
					y1 = Math.max(y1, b.y + b.h);
				}
			}
			double dx = box.x + (box.w - (x1 - x0)) / 2 - x0, dy = box.y + (box.h - (y1 - y0)) / 2 - y0;
			for (List<LayoutNode> group : all) {
				for (LayoutNode item : group) {
					item.box = new Box(item.box.x + dx, item.box.y + dy, item.box.w, item.box.h);
				}
			}
			cx += dx;
			cy += dy;
		}
		org.docx4j.dml.diagram.CTElemPropSet hubPr = hub == null ? null : prSet(hub.get(0));
		if (hubPr != null) {
			double fx = fraction(hubPr.getCustLinFactX()) + fraction(hubPr.getCustLinFactNeighborX());
			double fy = fraction(hubPr.getCustLinFactY()) + fraction(hubPr.getCustLinFactNeighborY());
			if (fx != 0 || fy != 0) {
				for (LayoutNode item : hub) {
					Box b = item.box;
					double x = Math.max(box.x, Math.min(b.x + fx * 2 * radius, box.x + box.w - b.w));
					double y = Math.max(box.y, Math.min(b.y + fy * 2 * radius, box.y + box.h - b.h));
					item.box = new Box(x, y, b.w, b.h);
				}
			}
		}
		for (List<LayoutNode> group : groups) {
			org.docx4j.dml.diagram.CTElemPropSet pr = prSet(group.get(0));
			Integer rad = pr == null ? null : pr.getCustRadScaleRad();
			Integer inc = pr == null ? null : pr.getCustRadScaleInc();
			if (rad == null && inc == null) {
				continue;
			}
			double f = rad == null ? 1 : rad / 100000.0;
			double turn = Math.toRadians(fraction(inc) * step * INC_UNIT);
			for (LayoutNode item : group) {
				Box b = item.box;
				double ix = b.x + b.w / 2 - cx, iy = b.y + b.h / 2 - cy;
				double rx = (ix * Math.cos(turn) - iy * Math.sin(turn)) * f;
				double ry = (ix * Math.sin(turn) + iy * Math.cos(turn)) * f;
				double x = Math.max(box.x, Math.min(cx + rx - b.w / 2, box.x + box.w - b.w));
				double y = Math.max(box.y, Math.min(cy + ry - b.h / 2, box.y + box.h - b.h));
				item.box = new Box(x, y, b.w, b.h);
			}
		}
	}
}
