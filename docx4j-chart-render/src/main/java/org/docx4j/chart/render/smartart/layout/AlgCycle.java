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
			if (!c.point.isContent() || isSpacer(c)) {
				continue;
			}
			byPoint.computeIfAbsent(c.point, k -> new ArrayList<>()).add(c);
		}
		return new ArrayList<>(byPoint.values());
	}

	/**
	 * A spacer: a child drawing nothing (alg sp, no shape) laid out for a content point beside the point's own shape
	 * (Text Cycle's dummy, Block Cycle's spNode). It takes a position on the ring of its own (CR-082 phase 8, findings
	 * 10.1): Text Cycle's three nodes sit 60, 180 and 300 degrees from 12 o'clock, each a dummy's step after a dummy.
	 */
	static boolean isSpacer(LayoutNode c) {
		return "sp".equals(c.algType()) && (c.shape == null || c.shape.type == null) && c.point.isContent();
	}

	/**
	 * The ring's stated sibSp or sp, as a fraction of an item's width: the constraint's fact (its
	 * reference, an item's w, has by then been set to the node's), or a literal (millimetres) over the item's width as
	 * the constraints state it before the fit (Continuous Cycle's sibSp 15 over its node's 650 pt: the ring and the
	 * items then scale together, the gap with them; CR-082 phase 8, findings 10.2).
	 */
	private static double gapRatio(LayoutNode node, double refW) {
		for (Constraint c : node.constraints) {
			if (!"self".equals(c.rel) || (!"sibSp".equals(c.type) && !"sp".equals(c.type))) {
				continue;
			}
			if (!"none".equals(c.refType)) {
				return Math.max(0, c.fact);
			}
			if (c.hasVal) {
				if (refW > 0) {
					return Math.max(0, c.val * Constraints.POINTS_PER_MM / refW);
				}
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
		double sibSp = value(node, "sibSp");
		Double ruleFact = node.root().ringItemFact;
		if (ruleFact != null && itemW > 0) {
			// the items at their first rule's state: that factor of the hub, what is sized from them with them
			double was = itemW;
			itemW = hubW * ruleFact;
			sibSp *= itemW / was;
		}
		double itemH = itemW * hOverW;
		double sinHalf = Math.sin(Math.toRadians(Math.abs(step)) / 2);
		double radial = (Math.max(hubW, hubH) + Math.max(itemW, itemH)) / 2 + value(node, "sp");
		double chord = sinHalf > 1e-6 ? (itemW + sibSp) / (2 * sinHalf) : 0;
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
		double[] moved = handEdits(node, box, hub, groups, offsetX, offsetY, r * scale, step, drawsRing(node) ? 2 : 1);
		node.ring = new double[] { offsetX + moved[0], offsetY + moved[1], r * scale };
		node.values.put("diam", 2 * r * scale);
		placeTransitions(node, offsetX + moved[0], offsetY + moved[1], itemW * item, itemH * item);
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
		Double refW0 = groups.get(0).get(0).values.get("w");
		double gap = gapRatio(node, refW0 == null ? 0 : refW0);
		double stAng = param(node, "stAng", 0);
		double spanAng = param(node, "spanAng", 360);
		boolean rotPath = "alongPath".equals(node.alg.param("rotPath"));
		if (hub == null && n > 1 && arrangeWithSpacers(node, box, groups, gap, stAng, spanAng, rotPath)) {
			return;
		}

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
		// the chord between neighbours is (1 + gap) item widths; box-shaped items (rect, roundRect: not Basic Cycle's
		// circles, which touch at their width along any line) are also at least sibSp apart when slid along the chord
		// between the first and second positions and the second and third (Word's Continuous Cycle of seven: the
		// nodes' half widths over cos 25.7 plus the gap, 1.175 for the plain chord's 1.065; of four: the half heights
		// over sin 45, 0.77, which the plain chord overrules here, unmeasured why; round cr082-cyc, findings 11.2)
		double r0 = sinHalf > 1e-6 ? (1 + gap) / (2 * sinHalf) : 0;
		if (n > 2 && boxShaped(groups.get(0))) {
			double[] ws = new double[n], hs = new double[n], thetas = new double[n];
			for (int i = 0; i < n; i++) {
				ws[i] = 1;
				hs[i] = hOverW;
				thetas[i] = stAng + i * step - 90;
			}
			for (int i = 0; i < Math.min(2, full ? n : n - 1); i++) {
				r0 = Math.max(r0, slideRadius(ws, hs, thetas, step, gap, i, (i + 1) % n));
			}
		}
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
		double[] moved = handEdits(node, box, hub, groups, -minX * scale + offsetX, -minY * scale + offsetY, r0 * scale, step,
				drawsRing(node) ? 2 : 1);
		node.ring = new double[] { -minX * scale + offsetX + moved[0], -minY * scale + offsetY + moved[1], r0 * scale };
		node.values.put("diam", 2 * r0 * scale);
		placeTransitions(node, cx0 + moved[0], cy0 + moved[1], itemW, itemH);
	}

	/**
	 * A ring with spacers among its items (CR-082 phase 8, findings 10.1, 10.2): every child, a content point's shapes
	 * as one item and each spacer as one, takes a position in document order, spanAng over the count apart. The
	 * radius, in the content item's width: the chord between consecutive content items (1 + the gap, as the plain
	 * ring's), raised where a spacer and its neighbour, slid along the chord between their positions, would be nearer
	 * than sibSp: the chord between them is the distance at which their boxes touch along that line plus sibSp
	 * (Text Cycle: (1 + 0.42) / 2 / cos 30 + 0.15 = 0.9698 of the node, measured 0.9687 to 0.9706; Block Cycle:
	 * (1 + 0.24) / 2 / cos 30 + 0.15 = 0.8659, measured 0.8655 to 0.8669; the gallery's PowerPoint caches and Word's
	 * s82-4be82b195d-01). The whole is fitted to the box by one scale, the slack centred, the content items on Word's
	 * bisection grid of their width and the ring at the exact fit, as the plain ring. Measured with three content
	 * items only; Word's Block Cycle of twelve (s82-20533ce8a4-01) sits 5 % inside this rule's ring: unmeasured.
	 */
	private static boolean arrangeWithSpacers(LayoutNode node, Box box, List<List<LayoutNode>> groups, double gap,
			double stAng, double spanAng, boolean rotPath) {
		List<List<LayoutNode>> slots = new ArrayList<>();
		List<Boolean> spacer = new ArrayList<>();
		for (LayoutNode c : node.children) {
			if (!c.point.isContent()) {
				continue;
			}
			if (isSpacer(c)) {
				List<LayoutNode> one = new ArrayList<>();
				one.add(c);
				slots.add(one);
				spacer.add(true);
				continue;
			}
			for (List<LayoutNode> g : groups) {
				if (g.contains(c) && !slots.contains(g)) {
					slots.add(g);
					spacer.add(false);
				}
			}
		}
		if (!spacer.contains(true)) {
			return false;
		}
		Double unitV = groups.get(0).get(0).values.get("w");
		if (unitV == null || !(unitV > 0)) {
			return false;
		}
		double unit = unitV;
		int count = slots.size();
		double[] w = new double[count], h = new double[count];
		for (int i = 0; i < count; i++) {
			LayoutNode first = slots.get(i).get(0);
			double wi = value(first, "w") / unit;
			w[i] = wi > 0 ? wi : 1;
			h[i] = w[i] * Math.max(0.01, aspect(slots.get(i)));
		}
		boolean full = Math.abs(spanAng) >= 360;
		double step = full ? spanAng / count : spanAng / (count - 1);
		double[] theta = new double[count];
		for (int i = 0; i < count; i++) {
			theta[i] = stAng + i * step - 90;
		}
		double r0 = 0;
		int pairs = full ? count : count - 1;
		int firstContent = -1;
		for (int i = 0; i < count && firstContent < 0; i++) {
			if (!spacer.get(i)) {
				firstContent = i;
			}
		}
		// the first item's chord to the second and the second's to the third: with a spacer among them the plain
		// chord between content items is no floor (Word's Block Cycle of two: the nodes 0.551 of their width from the
		// centre, below the plain 0.575), and a later pair may sit nearer than sibSp (Word's Block Cycle of twelve:
		// the third pair 0.09 apart by this measure, the second 0.15; round cr082-cyc, findings 11.1)
		for (int i = 0; i < Math.min(2, pairs); i++) {
			int j = (i + 1) % count;
			r0 = Math.max(r0, slideRadius(w, h, theta, step, gap, i, j));
		}
		if (!(r0 > 0)) {
			return false;
		}
		double[] xs = new double[count], ys = new double[count];
		// the drawing fitted: the items, and a circular arrow's box out to its head (Text Cycle: the ring plus
		// 0.65 of the arrow's h, a shade past its dummy's edge, which puts the node on the grid step Word's is on)
		double reach = r0 + curvedArrowReach(node) / unit;
		double minX = -reach, maxX = reach, minY = -reach, maxY = reach;
		for (int i = 0; i < count; i++) {
			double a = Math.toRadians(theta[i]);
			xs[i] = r0 * Math.cos(a);
			ys[i] = r0 * Math.sin(a);
			minX = Math.min(minX, xs[i] - w[i] / 2);
			maxX = Math.max(maxX, xs[i] + w[i] / 2);
			minY = Math.min(minY, ys[i] - h[i] / 2);
			maxY = Math.max(maxY, ys[i] + h[i] / 2);
		}
		double boundW = Math.max(1e-6, maxX - minX), boundH = Math.max(1e-6, maxY - minY);
		double scale = Math.min(box.w / boundW, box.h / boundH);
		double itemScale = scale < unit ? AlgLinear.gridScale(scale / unit) * unit : scale;
		double cx = box.x + (box.w - boundW * scale) / 2 - minX * scale;
		double cy = box.y + (box.h - boundH * scale) / 2 - minY * scale;
		for (int i = 0; i < count; i++) {
			placeCentred(slots.get(i), cx + xs[i] * scale, cy + ys[i] * scale, w[i] * itemScale, h[i] * itemScale);
			if (rotPath) {
				rotate(slots.get(i), stAng + i * step);
			}
		}
		double[] moved = handEdits(node, box, null, groups, cx, cy, r0 * scale, step * count / groups.size(), count / groups.size());
		node.ring = new double[] { cx + moved[0], cy + moved[1], r0 * scale };
		node.values.put("diam", 2 * r0 * scale);
		placeTransitions(node, cx + moved[0], cy + moved[1], w[firstContent < 0 ? 0 : firstContent] * itemScale,
				h[firstContent < 0 ? 0 : firstContent] * itemScale);
		return true;
	}

	/**
	 * How far past the ring a 2D curved transition's circular arrow reaches, unscaled: half its stem and head
	 * (stemThick else 0.6 h, hArH else h, less half the stem: {@link AlgConnector}'s box); 0 where there is none or it
	 * is a 1D line on the ring (Block Cycle).
	 */
	private static double curvedArrowReach(LayoutNode node) {
		double reach = 0;
		for (LayoutNode c : node.children) {
			String rout = c.alg.param("connRout");
			if (!isTransition(c) || !"conn".equals(c.algType()) || !("curve".equals(rout) || "longCurve".equals(rout))
					|| "1D".equals(c.alg.param("dim"))) {
				continue;
			}
			// its own h (0.65 of its w, Text Cycle) is not evaluated until it is laid out: as an arranging algorithm
			// reads a child's size
			double h = LayoutDriver.preferredSize(c, value(c, "w"), value(c, "h"))[1];
			double th = value(c, "stemThick") > 0 ? value(c, "stemThick") : AlgConnector.DEFAULT_STEM * h;
			double head = value(c, "hArH") > 0 ? value(c, "hArH") : h;
			reach = Math.max(reach, (th + head - th / 2) / 2);
		}
		return reach;
	}

	/** Whether the group's drawn shape is a box (rect, roundRect, snip and round variants), whose corners touch first. */
	private static boolean boxShaped(List<LayoutNode> group) {
		for (LayoutNode item : group) {
			if (item.shape != null && item.shape.type != null && !item.shape.hideGeom) {
				String t = item.shape.type;
				return "rect".equals(t) || t.endsWith("RoundRect") || t.startsWith("round") || t.startsWith("snip");
			}
		}
		return false;
	}

	/**
	 * The radius at which items i and j, neighbouring positions, are sibSp apart when slid along the chord between their
	 * positions: their boxes touch at the lesser of the half widths' sum over |cos phi| and the half heights' over
	 * |sin phi|, phi the chord's direction (findings 10.2).
	 */
	private static double slideRadius(double[] w, double[] h, double[] theta, double step, double gap, int i, int j) {
		double phi = Math.toRadians(theta[i] + step / 2 + 90);
		double x = (w[i] + w[j]) / 2, y = (h[i] + h[j]) / 2;
		double cos = Math.abs(Math.cos(phi)), sin = Math.abs(Math.sin(phi));
		double touch = Math.min(cos > 1e-9 ? x / cos : Double.POSITIVE_INFINITY, sin > 1e-9 ? y / sin : Double.POSITIVE_INFINITY);
		return chordRadius(touch + gap, step);
	}

	/** The radius at which a chord subtends {@code degrees} (under 180), or 0. */
	private static double chordRadius(double chord, double degrees) {
		double d = Math.abs(degrees) % 360;
		if (d > 180) {
			d = 360 - d;
		}
		double sinHalf = Math.sin(Math.toRadians(d) / 2);
		return sinHalf > 1e-6 ? chord / (2 * sinHalf) : 0;
	}

	/**
	 * custRadScaleInc turns an item about the ring's centre by its fraction of the step between neighbouring nodes over
	 * one more than the ring positions a node takes: half the step on a plain ring (Basic Radial and Basic Cycle with 3
	 * items, round cr082-step3 c1-09, -10, c2-06: 20 % turns 12 degrees), a third of it where a spacer takes a position
	 * between nodes (Radial Cycle's arcs, Text Cycle's circular arrows: Word's round cr082-open, op01 and op02: 10 % turns
	 * 4.0 degrees at 3 nodes, 3.0 at 4, 2.4 at 5; 20 % twice that; -20 % the other way; with custRadScaleRad 120 % the
	 * same turn at 1.2 r). {@code positionsPerNode} is that count.
	 */
	static double incTurn(Integer inc, double step, int positionsPerNode) {
		return fraction(inc) * step / (1 + positionsPerNode);
	}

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
	 * with the spokes' radius or the hub's width edited); a ring item's own moves are ignored. Returns how far the
	 * drawing moved to keep its centre ({@link #drawnBounds}): the ring's connectors follow (Text Cycle's
	 * circularArrows 18.84 pt left with their nodes, round cr082-edit cycle1-03).
	 */
	/**
	 * The bounds {x0, y0, x1, y1} of what the ring draws: its items and hub, and the circle of the ring itself, which its
	 * connectors draw along (Radial Cycle's blockArcs, Text Cycle's circularArrows: boxes round the ring, below the
	 * nodes' bottoms). After an item's hand scale the drawing keeps the centre these bounds had, not the box's (Word's
	 * round cr082-edit: Radial Cycle radial6-05, the top node at custScaleY 70 %: everything 7.95 pt up, half of the
	 * 15.90 the top receded, where centring in the box would move it 2.7 down; radial6-02, a bottom node 24 % wider
	 * reaching 12.77 further left and 4.83 lower: everything 6.38 right and nothing down, the arcs' bottom being the
	 * drawing's; radial6-03 and -04, the hub or a node grown inside the bounds: nothing moves; Text Cycle cycle1-03, the
	 * top-right node 50 % wider: 18.84 left, nothing up, where the box's centre would take it 14.73 up; cycle1-04 the
	 * same node 70 % tall: nothing moves). Basic Radial's and Basic Cycle's drawings (round cr082-step3) are centred in
	 * the box to begin with, so this is the rule they were read as.
	 */
	private static double[] drawnBounds(List<List<LayoutNode>> all, double cx, double cy, double ring) {
		double x0 = Double.POSITIVE_INFINITY, y0 = Double.POSITIVE_INFINITY, x1 = Double.NEGATIVE_INFINITY, y1 = Double.NEGATIVE_INFINITY;
		if (ring > 0) {
			x0 = cx - ring;
			y0 = cy - ring;
			x1 = cx + ring;
			y1 = cy + ring;
		}
		for (List<LayoutNode> group : all) {
			for (LayoutNode item : group) {
				Box b = item.box;
				x0 = Math.min(x0, b.x);
				y0 = Math.min(y0, b.y);
				x1 = Math.max(x1, b.x + b.w);
				y1 = Math.max(y1, b.y + b.h);
			}
		}
		return new double[] { x0, y0, x1, y1 };
	}

	/**
	 * Whether the ring's connectors draw along its circle (connRout curve or longCurve: Radial Cycle's blockArcs, Text
	 * Cycle's circularArrows), so that the circle bounds the drawing; Basic Radial's straight spokes and Basic Cycle's
	 * arrows don't (round cr082-step3 c1-05, every spoke 120 %, and c2-03: nothing else moves).
	 */
	private static boolean drawsRing(LayoutNode node) {
		for (LayoutNode n : node.flatten()) {
			String rout = n.alg == null ? null : n.alg.param("connRout");
			if ("conn".equals(n.algType()) && ("curve".equals(rout) || "longCurve".equals(rout))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The ring's spacers (Text Cycle's dummy between two nodes: placed on the ring, drawn as nothing) count in the
	 * drawing's bounds with its items: {x0, y0, x1, y1} widened by them. Text Cycle's three dummies are 63.32 squares at
	 * 12, 4 and 8 o'clock, the top one's top 0.15 from the frame's and the right one's right at 483.39: the top-right
	 * node at custScaleY 150 % reaches 8.09 above the frame and Word moves everything 4.12 down, half of 8.09 + 0.15
	 * (rounds cr082-open4 s03-13, cr082-open5 t03-04 to -06; by the ring's circle, 31.81 from the top, 18.85); the same
	 * node at 40 % both ways leaves the right dummy the drawing's right, 21.86 left of the node's old edge: everything
	 * 21.86 right (t03-02, -03).
	 */
	private static double[] withSpacers(LayoutNode node, List<List<LayoutNode>> all, double[] bounds) {
		java.util.Set<LayoutNode> items = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
		for (List<LayoutNode> group : all) {
			items.addAll(group);
		}
		double[] out = bounds.clone();
		for (LayoutNode c : node.children) {
			boolean undrawn = "sp".equals(c.algType()) && (c.shape == null || c.shape.type == null || c.shape.hideGeom);
			if (c.box == null || items.contains(c) || !undrawn || !(c.box.w > 0) || !(c.box.h > 0)) {
				continue;
			}
			out[0] = Math.min(out[0], c.box.x);
			out[1] = Math.min(out[1], c.box.y);
			out[2] = Math.max(out[2], c.box.x + c.box.w);
			out[3] = Math.max(out[3], c.box.y + c.box.h);
		}
		return out;
	}

	private static double[] handEdits(LayoutNode node, Box box, List<LayoutNode> hub, List<List<LayoutNode>> groups,
			double cx, double cy, double radius, double step, int positionsPerNode) {
		double movedX = 0, movedY = 0;
		List<List<LayoutNode>> all = new ArrayList<>(groups);
		if (hub != null) {
			all.add(hub);
		}
		boolean scaled = false;
		double ring = drawsRing(node) ? radius : 0;
		double[] before = withSpacers(node, all, drawnBounds(all, cx, cy, ring));
		for (List<LayoutNode> group : all) {
			for (LayoutNode item : group) {
				Box was = item.box;
				AlgComposite.handScale(item);
				scaled |= item.box != was;
			}
		}
		if (scaled) {
			// the drawing keeps its centre: moved by half the change of its extent on each axis (keptCentre)
			double[] after = withSpacers(node, all, drawnBounds(all, cx, cy, ring));
			double dx = (before[0] + before[2] - after[0] - after[2]) / 2, dy = (before[1] + before[3] - after[1] - after[3]) / 2;
			for (List<LayoutNode> group : all) {
				for (LayoutNode item : group) {
					item.box = new Box(item.box.x + dx, item.box.y + dy, item.box.w, item.box.h);
					if (item.laidOut != null) {
						// the box before the hand scale moves with the drawing (a connector's end reads it: AlgConnector.curved)
						item.laidOut = new Box(item.laidOut.x + dx, item.laidOut.y + dy, item.laidOut.w, item.laidOut.h);
					}
				}
			}
			cx += dx;
			cy += dy;
			movedX = dx;
			movedY = dy;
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
			double turn = Math.toRadians(incTurn(inc, step, positionsPerNode));
			for (LayoutNode item : group) {
				Box b = item.box;
				double ix = b.x + b.w / 2 - cx, iy = b.y + b.h / 2 - cy;
				double tx = ix * Math.cos(turn) - iy * Math.sin(turn), ty = ix * Math.sin(turn) + iy * Math.cos(turn);
				// the box before the radial move (turned already), for a connector whose end moves with the item
				// (AlgConnector.curved); a turn alone leaves the arcs on the ring (round cr082-open, op02-02 to -04)
				if (rad != null && item.laidOut == null) {
					item.laidOut = new Box(cx + tx - b.w / 2, cy + ty - b.h / 2, b.w, b.h);
				}
				double rx = tx * f;
				double ry = ty * f;
				// the frame holds the move, never pulls the item back in: one already past the frame's edge (hand-scaled
				// out of it) moved further out stays where it is along that axis (Text Cycle's top-right node at custScaleY
				// 150 %, its top 3.97 pt above the frame, at custRadScaleRad 110, 120 and 130 %: its x moves, its top stays
				// at -3.97; Word's rounds cr082-open4 s03-07 and cr082-open5 t03-04 to -06), as a composite's moved child
				// (AlgComposite.handMove)
				double x = Math.max(Math.min(box.x, b.x), Math.min(cx + rx - b.w / 2, Math.max(box.x + box.w - b.w, b.x)));
				double y = Math.max(Math.min(box.y, b.y), Math.min(cy + ry - b.h / 2, Math.max(box.y + box.h - b.h, b.y)));
				item.box = new Box(x, y, b.w, b.h);
			}
		}
		return new double[] { movedX, movedY };
	}
}
