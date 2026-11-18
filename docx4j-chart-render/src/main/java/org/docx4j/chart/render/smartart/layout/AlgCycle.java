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

	/** Transitions (a conn and its label) get a box at the centre: the connector pass re-places them. */
	private static void placeTransitions(LayoutNode node, double cx, double cy, double fallbackW, double fallbackH) {
		for (LayoutNode c : node.children) {
			if (c.point.isContent()) {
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

	static void arrange(LayoutNode node) {
		Box box = node.box;
		if (box == null) {
			return;
		}
		List<List<LayoutNode>> groups = groupContentChildren(node);
		if (groups.isEmpty()) {
			return;
		}
		List<LayoutNode> hub = "fNode".equals(node.alg.param("ctrShpMap")) ? groups.remove(0) : null;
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

		if (n == 1) {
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
		placeTransitions(node, cx0, cy0, itemW, itemH);
	}
}
