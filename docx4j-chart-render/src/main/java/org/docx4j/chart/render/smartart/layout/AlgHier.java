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
    src/core/diagram/engine/alg-hier.ts, hier-measure.ts, hier-node-size.ts, hier-hang.ts and
    hier-assistants.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright
    2025-present pptx-viewer contributors, licensed under the Apache License, Version 2.0.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.docx4j.chart.render.smartart.layout.DataModel.PointType;
import org.docx4j.chart.render.smartart.layout.HierShape.Rect;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Constraint;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;

/**
 * The hierRoot and hierChild algorithms (ECMA-376 Part 1, 21.4.2): the hierarchy and org-chart
 * family. A definition unrolls the recursion by hand: a hierChild fans out its points, one
 * hierRoot each; a hierRoot holds its own node (a composite) and hierChild rows one generation
 * deeper (an org chart adds a row for assistants).
 *
 * <p>ooxml's model, measured on the gallery's Hierarchy and Organization Chart caches: the tree is
 * laid out once, bottom up, in the definition's unscaled space (every node at the w and h its
 * composite was given, sibSp between siblings, sp between a node and its rows; subtrees packed by
 * outline), then scaled uniformly to fit the frame and centred on what it draws. The outermost
 * hierarchy node places every one below it; the nested ones keep those boxes.</p>
 *
 * <ul>
 * <li>hierAlign puts the node on one side of its rows (t, b, l, r), aligned along it (CtrCh /
 * CtrDes centred, L / T start, R / B end).</li>
 * <li>A tL / tR node over vertical columns (hierChild linDir fromT) hangs them, inset by its
 * alignOff of its width (else 0.25), one sp below it.</li>
 * <li>Assistants pair up in a band one sp below their manager, above the other rows, either side
 * of the manager's centre line, sibSp / 2 from it; a row with secLinDir splits its items the same
 * way.</li>
 * </ul>
 */
final class AlgHier {

	private AlgHier() {
	}

	private static final Set<String> HIER_ALGS = new HashSet<>(Arrays.asList("hierRoot", "hierChild"));

	/** A hanging column's inset from the parent's near edge, as a fraction of its width. */
	static final double HANG_OFFSET_RATIO = 0.25;

	static boolean isHier(LayoutNode node) {
		return HIER_ALGS.contains(node.algType());
	}

	private static boolean hasHierAncestor(LayoutNode node) {
		for (LayoutNode a = node.parent; a != null; a = a.parent) {
			if (isHier(a)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * An assistant this port can't place: the band is modelled below a manager heading its rows
	 * from the top; one aligned to another side (a horizontal org chart) is declined.
	 */
	static boolean isUnplacedAssistant(LayoutNode node) {
		if (!"hierRoot".equals(node.algType()) || node.point.type != PointType.ASST) {
			return false;
		}
		LayoutNode manager = node.parent == null ? null : node.parent.parent;
		if (manager == null || !"hierRoot".equals(manager.algType())) {
			return true;
		}
		String hierAlign = manager.alg.param("hierAlign") == null ? "tCtrCh" : manager.alg.param("hierAlign");
		return !hierAlign.startsWith("t");
	}

	static void arrange(LayoutNode node) {
		if (hasHierAncestor(node)) {
			return;
		}
		placeScaled(node, "hierRoot".equals(node.algType()) ? measureRoot(node) : measureChild(node));
	}

	/** Every hierarchy container below node gets the bounds of what it holds. */
	private static Box fitContainers(LayoutNode node) {
		List<Box> boxes = new ArrayList<>();
		for (LayoutNode c : node.children) {
			Box inner = isHier(c) ? fitContainers(c) : c.box;
			if (inner != null && inner.w > 0 && inner.h > 0) {
				boxes.add(inner);
			}
		}
		if (boxes.isEmpty()) {
			return null;
		}
		Box bounds = HierShape.boundsOf(boxes);
		if (isHier(node) && hasHierAncestor(node)) {
			node.box = bounds;
		}
		return bounds;
	}

	/** A hierarchy's extent in the definition's unscaled space, or null for none. */
	static Box naturalSize(LayoutNode node) {
		HierShape shape = "hierRoot".equals(node.algType()) ? measureRoot(node) : measureChild(node);
		Box b = shape.bounds();
		return b != null && b.w > 0 && b.h > 0 ? b : null;
	}

	/**
	 * The extent Word measures a top-down hierarchy as along one axis, where a shape directly under a
	 * hierRoot is shrunk by a hand scale on it (custScaleY, or custScaleX across): Word draws the shape
	 * top-kept, its subtree below its scaled bottom (the drawn extent, {@link #naturalSize}), but measures the
	 * shape at its own size centred on what it draws, and every hierRoot and row then centres what it
	 * measured on what it draws. Each level halves a shrink's growth: (1 - s)/2 for the root, (1 - s)/4 for a
	 * leaf in the root's row, (1 - s)/8 below it; growths in sibling branches overlap rather than add, and an
	 * enlarged parent takes in its child's. Word's rounds cr082-lhedit 1 to 4 (phase 5 findings section
	 * 11), Labeled Hierarchy; across, the survey's s82-00e97867c4-01 (three narrowed leaves, the fit
	 * width-limited). In the definition's unscaled space; null for a hierarchy that doesn't grow (no shape
	 * shrunk on the axis, or not top-down).
	 */
	static Double measuredExtent(LayoutNode node, boolean x) {
		HierShape shape = "hierRoot".equals(node.algType()) ? measureRoot(node) : measureChild(node);
		java.util.Map<LayoutNode, Rect> at = new java.util.IdentityHashMap<>();
		for (Rect r : shape.rects) {
			if (r.node != null) {
				at.put(r.node, r);
			}
		}
		boolean[] grows = { false };
		double[] m = "hierRoot".equals(node.algType()) ? measuredRoot(node, at, x, grows) : measuredRow(node, at, x, grows);
		return m == null || !grows[0] ? null : m[2];
	}

	/** {drawn start, drawn end, measured extent} of a hierRoot on the axis, or null where it isn't top-down. */
	private static double[] measuredRoot(LayoutNode root, java.util.Map<LayoutNode, Rect> at, boolean x, boolean[] grows) {
		String hierAlign = root.alg.param("hierAlign") == null ? "tCtrCh" : root.alg.param("hierAlign");
		if (!hierAlign.startsWith("t")) {
			return null;
		}
		double[] acc = { Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
				Double.NEGATIVE_INFINITY };
		for (LayoutNode part : partsOf(root)) {
			add(acc, measuredShape(part, at.get(part), x, grows));
		}
		for (LayoutNode row : rowsOf(root)) {
			double[] r = measuredRow(row, at, x, grows);
			if (r == null) {
				return null;
			}
			add(acc, r);
		}
		return acc[0] > acc[1] ? null : new double[] { acc[0], acc[1], acc[3] - acc[2] };
	}

	/** {drawn start, drawn end, measured extent} of a row of items, each centred on what it draws. */
	private static double[] measuredRow(LayoutNode row, java.util.Map<LayoutNode, Rect> at, boolean x, boolean[] grows) {
		double[] acc = { Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
				Double.NEGATIVE_INFINITY };
		for (LayoutNode item : itemsOf(row)) {
			// a plain-shape item (Hierarchy List's childText) is packed at its scaled size (round cr082-hlist,
			// h1: no growth), its rect already scaled (measureItem): as it stands
			double[] r = "hierRoot".equals(item.algType()) ? measuredRoot(item, at, x, grows)
					: asItStands(at.get(item), x);
			if (r == null) {
				return null;
			}
			add(acc, r);
		}
		return acc[0] > acc[1] ? null : new double[] { acc[0], acc[1], acc[3] - acc[2] };
	}

	/** Takes in {drawn start, drawn end, measured extent}, the measure centred on what is drawn. */
	private static void add(double[] acc, double[] r) {
		if (r == null) {
			return;
		}
		double c = (r[0] + r[1]) / 2;
		acc[0] = Math.min(acc[0], r[0]);
		acc[1] = Math.max(acc[1], r[1]);
		acc[2] = Math.min(acc[2], c - r[2] / 2);
		acc[3] = Math.max(acc[3], c + r[2] / 2);
	}

	/** {drawn start, drawn end, measured extent} of a rect drawn as measured, or null for none. */
	private static double[] asItStands(Rect r, boolean x) {
		double len = r == null ? 0 : x ? r.w : r.h;
		if (!(len > 0)) {
			return null;
		}
		double from = x ? r.x : r.y;
		return new double[] { from, from + len, len };
	}

	/**
	 * {drawn start, drawn end, measured extent} of a part: its rect is its own (unscaled) box, centred on what
	 * it draws (nodeSize); a shape scaled by s draws s of its size about that centre and is measured at its
	 * own size either way, so that an enlarged parent takes in a shrunk child's growth (cr082-lhedit4, lv2-04:
	 * Node Two at 150 % over Node Five at 50 %, no step). A composite part as it stands.
	 */
	private static double[] measuredShape(LayoutNode part, Rect r, boolean x, boolean[] grows) {
		double len = r == null ? 0 : x ? r.w : r.h;
		if (!(len > 0)) {
			return null;
		}
		double s = "composite".equals(part.algType()) || part.shape == null || part.shape.type == null ? 1
				: AlgLinear.custScale(part, x);
		double c = (x ? r.x : r.y) + len / 2;
		if (s < 1) {
			grows[0] = true;
		}
		return new double[] { c - s * len / 2, c + s * len / 2, len };
	}

	/** The shape scaled uniformly into the node's box, centred on what it draws. */
	private static void placeScaled(LayoutNode node, HierShape shape) {
		Box box = node.box;
		Box bounds = shape.bounds();
		if (box == null || !(bounds.w > 0) || !(bounds.h > 0)) {
			return;
		}
		double exact = Math.min(box.w / bounds.w, box.h / bounds.h);
		// on Word's bisection grid, as a lin's and a snake's (Hierarchy List, the outermost node a
		// hierChild: the gallery's hier5 at 1060/4096, the exact fit 1061.3)
		// a lin holding the hierarchy has fitted it already, on its own grid and Word's second step
		// (Labeled Hierarchy, measuredExtent): its scale is kept
		double scale = exact < 1 && !node.linFitted ? AlgLinear.gridScale(exact) : exact;
		for (LayoutNode n : node.flatten()) {
			n.hierScale = scale;
		}
		double ox = box.x + (box.w - bounds.w * scale) / 2 - bounds.x * scale;
		double oy = box.y + (box.h - bounds.h * scale) / 2 - bounds.y * scale;
		for (Rect r : shape.rects) {
			if (r.node != null) {
				r.node.box = new Box(ox + r.x * scale, oy + r.y * scale, r.w * scale, r.h * scale);
				if (r.node.parent != null && "hierRoot".equals(r.node.parent.algType()) && !isHier(r.node)
						&& !"composite".equals(r.node.algType()) && !"conn".equals(r.node.algType())) {
					AlgComposite.handScale(r.node);
				}
			}
		}
		fitContainers(node);
	}

	// ---- measuring (hier-measure.ts)

	/**
	 * The node's items: its hierRoot children, else the shapes it holds directly, each an item of
	 * its own (Hierarchy List's childShape column holds its childText boxes and their connectors).
	 */
	static List<LayoutNode> itemsOf(LayoutNode node) {
		List<LayoutNode> out = new ArrayList<>();
		for (LayoutNode c : node.children) {
			if ("hierRoot".equals(c.algType())) {
				out.add(c);
			}
		}
		if (out.isEmpty() && "hierChild".equals(node.algType())) {
			for (LayoutNode c : node.children) {
				if (!isHier(c) && !"conn".equals(c.algType()) && value(c, "w") > 0 && value(c, "h") > 0) {
					out.add(c);
				}
			}
		}
		return out;
	}

	/**
	 * An item measured: a hierRoot's tree, or a shape at the size its constraints give it, hand
	 * scale applied (Hierarchy List's childText: the column packs and aligns it at its scaled size,
	 * its left edge kept, round cr082-hlist h1).
	 */
	private static HierShape measureItem(LayoutNode item) {
		if ("hierRoot".equals(item.algType())) {
			return measureRoot(item);
		}
		double w = value(item, "w") * AlgLinear.custScale(item, true), h = value(item, "h") * AlgLinear.custScale(item, false);
		List<Rect> rects = new ArrayList<>();
		rects.add(new Rect(item, 0, 0, w, h));
		return new HierShape(rects, new Box(0, 0, w, h));
	}

	private static List<LayoutNode> rowsOf(LayoutNode root) {
		List<LayoutNode> out = new ArrayList<>();
		for (LayoutNode c : root.children) {
			if ("hierChild".equals(c.algType()) && !itemsOf(c).isEmpty()) {
				out.add(c);
			}
		}
		return out;
	}

	/** The node's own parts: everything but a nested row or a connector. */
	private static List<LayoutNode> partsOf(LayoutNode root) {
		List<LayoutNode> out = new ArrayList<>();
		for (LayoutNode c : root.children) {
			if (!"hierChild".equals(c.algType()) && !"conn".equals(c.algType())) {
				out.add(c);
			}
		}
		return out;
	}

	private static double value(LayoutNode node, String type) {
		Double v = node.values.get(type);
		return v == null ? 0 : Math.max(0, v);
	}

	/** Shapes packed one after another along an axis, gap apart by outline. */
	private static HierShape pack(List<HierShape> shapes, boolean vertical, double gap, boolean end) {
		List<Rect> rects = new ArrayList<>();
		List<Box> heads = new ArrayList<>();
		double thickness = 0;
		for (HierShape s : shapes) {
			thickness = Math.max(thickness, vertical ? s.bounds().w : s.bounds().h);
		}
		for (HierShape shape : shapes) {
			Box b = shape.bounds();
			double across = vertical ? b.w : b.h;
			// aligned across the axis: start by default, end for chAlign b / r
			double crossShift = end ? thickness - across : 0;
			HierShape placed = vertical ? shape.shift(crossShift - b.x, 0) : shape.shift(0, crossShift - b.y);
			if (!rects.isEmpty() && vertical) {
				// a column stacks whole subtrees: Left Hanging's next report drops below the
				// previous one's deepest child
				Box above = HierShape.boundsOfRects(rects);
				placed = placed.shift(0, above.y + above.h + gap - placed.bounds().y);
			} else if (!rects.isEmpty()) {
				double offset = HierShape.packOffset(rects, placed.rects, gap, vertical);
				if (offset == Double.NEGATIVE_INFINITY) {
					Box prev = heads.get(heads.size() - 1);
					offset = vertical ? prev.y + prev.h + gap - placed.head.y : prev.x + prev.w + gap - placed.head.x;
				}
				placed = vertical ? placed.shift(0, offset) : placed.shift(offset, 0);
			}
			rects.addAll(placed.rects);
			heads.add(placed.head);
		}
		return new HierShape(rects, HierShape.boundsOf(heads));
	}

	/** A hierChild row: its items along linDir, packed sibSp apart, aligned across by chAlign. */
	static HierShape measureChild(LayoutNode node) {
		String linDir = node.alg.param("linDir") == null ? "fromL" : node.alg.param("linDir");
		boolean vertical = "fromT".equals(linDir) || "fromB".equals(linDir);
		boolean reversed = "fromR".equals(linDir) || "fromB".equals(linDir);
		List<HierShape> items = new ArrayList<>();
		for (LayoutNode item : itemsOf(node)) {
			items.add(measureItem(item));
		}
		if (reversed) {
			java.util.Collections.reverse(items);
		}
		String chAlign = node.alg.param("chAlign") == null ? "" : node.alg.param("chAlign");
		return pack(items, vertical, value(node, "sibSp"), "b".equals(chAlign) || "r".equals(chAlign));
	}

	/** Shift along the alignment axis lining the rows' heads up with the node. */
	private static double alignShift(Box node, Box heads, String align, boolean vertical) {
		double n0 = vertical ? node.x : node.y, nLen = vertical ? node.w : node.h;
		double g0 = vertical ? heads.x : heads.y, gLen = vertical ? heads.w : heads.h;
		if ("start".equals(align)) {
			return n0 - g0;
		}
		if ("end".equals(align)) {
			return n0 + nLen - (g0 + gLen);
		}
		return n0 + nLen / 2 - (g0 + gLen / 2);
	}

	/**
	 * How far a hanging column sits in from the node's aligned edge, as a fraction of its width:
	 * the node's own alignOff as stated (the org charts state 0.25, or 0.65 once the node has an
	 * assistant), else 0.25.
	 */
	private static double hangInset(LayoutNode root) {
		Double declared = null;
		for (Constraint c : root.constraints) {
			if ("alignOff".equals(c.type) && "self".equals(c.rel) && "none".equals(c.refType) && c.hasVal) {
				declared = c.val;
				break;
			}
		}
		if (declared == null) {
			declared = root.values.get("alignOff");
		}
		return declared != null && declared > 0 ? declared : HANG_OFFSET_RATIO;
	}

	private static boolean isColumn(LayoutNode row) {
		String linDir = row.alg.param("linDir");
		return "fromT".equals(linDir) || "fromB".equals(linDir);
	}

	private static boolean isAssistantRow(LayoutNode row) {
		List<LayoutNode> items = itemsOf(row);
		if (items.isEmpty() || !"hierChild".equals(row.algType())) {
			return false;
		}
		for (LayoutNode item : items) {
			if (item.point.type != PointType.ASST) {
				return false;
			}
		}
		return true;
	}

	private static boolean isTwoColumnRow(LayoutNode row) {
		return row.alg.param("secLinDir") != null;
	}

	/** The items of the rows, measured. */
	private static List<HierShape> measuredItems(List<LayoutNode> rows) {
		List<HierShape> out = new ArrayList<>();
		for (LayoutNode row : rows) {
			for (LayoutNode item : itemsOf(row)) {
				out.add(measureItem(item));
			}
		}
		return out;
	}

	/**
	 * Shapes in two columns either side of the line centre from top: items alternate left, right,
	 * a pair to a row; each row starts sp below the deeper of the pair above, subtrees included
	 * (Organization Chart's Both, Word's round cr082-orgchart, o1-07); left-aligned in each
	 * column, the left column ending and the right starting gap / 2 from the line. Returns the
	 * bottom.
	 */
	private static double placeTwoColumns(List<HierShape> shapes, double centre, double top, double gap, double sp,
			List<Rect> out) {
		double[] left = new double[2];
		for (int side = 0; side < 2; side++) {
			double width = 0;
			for (int i = side; i < shapes.size(); i += 2) {
				width = Math.max(width, shapes.get(i).bounds().w);
			}
			left[side] = side == 0 ? centre - gap / 2 - width : centre + gap / 2;
		}
		double y = top, bottom = top;
		for (int i = 0; i < shapes.size(); i += 2) {
			double rowBottom = y;
			for (int k = i; k < Math.min(i + 2, shapes.size()); k++) {
				HierShape s = shapes.get(k);
				Box b = s.bounds();
				out.addAll(s.shift(left[k - i] - b.x, y - b.y).rects);
				rowBottom = Math.max(rowBottom, y + b.h);
			}
			bottom = rowBottom;
			y = rowBottom + sp;
		}
		return bottom;
	}

	/**
	 * A hierRoot: its own node and, on the side hierAlign names, its rows (stacked sp apart), the
	 * node aligned against the rows' own nodes. A tL / tR node over vertical columns hangs them.
	 */
	static HierShape measureRoot(LayoutNode root) {
		List<LayoutNode> parts = partsOf(root);
		double[] size = nodeSize(parts);
		double w = size[0], h = size[1], partW = size[2], partH = size[3], dx0 = size[4], dy0 = size[5];
		Box head = new Box(0, 0, w, h);
		List<Rect> own = new ArrayList<>();
		// where a hand scale makes what the node draws differ from its parts, the drawn extent is its
		// outline and the parts only place (Word's round cr082-step3, h1: a shrunk report keeps its
		// row's top, and the tree narrows around it)
		boolean drawn = size[6] != 0
				&& (Math.abs(w - partW) > 1e-9 || Math.abs(h - partH) > 1e-9 || dx0 != 0 || dy0 != 0);
		for (LayoutNode part : parts) {
			own.add(new Rect(part, dx0, dy0, partW, partH, drawn));
		}
		if (drawn) {
			own.add(new Rect(null, 0, 0, w, h));
		}
		List<LayoutNode> rowNodes = rowsOf(root);
		if (rowNodes.isEmpty()) {
			return new HierShape(own, head);
		}
		double sp = value(root, "sp");
		String hierAlign = root.alg.param("hierAlign") == null ? "tCtrCh" : root.alg.param("hierAlign");
		String side = hierAlign.isEmpty() ? "" : hierAlign.substring(0, 1);
		String rest = hierAlign.isEmpty() ? "" : hierAlign.substring(1);
		String align = rest.startsWith("Ctr") ? "center" : "L".equals(rest) || "T".equals(rest) ? "start" : "end";
		boolean vertical = "t".equals(side) || "b".equals(side);
		List<LayoutNode> assistantRows = new ArrayList<>();
		List<LayoutNode> rows = new ArrayList<>();
		for (LayoutNode row : rowNodes) {
			("t".equals(side) && isAssistantRow(row) ? assistantRows : rows).add(row);
		}
		double top = h + sp;
		double centre = dx0 + partW / 2;
		List<Rect> all = new ArrayList<>(own);
		if (!assistantRows.isEmpty()) {
			double bottom = placeTwoColumns(measuredItems(assistantRows), centre, top,
					value(assistantRows.get(0), "sibSp"), sp, all);
			top = bottom + sp;
		}
		if (rows.isEmpty()) {
			return new HierShape(all, head);
		}
		boolean twoColumns = "t".equals(side);
		for (LayoutNode row : rows) {
			twoColumns &= isTwoColumnRow(row);
		}
		if (twoColumns) {
			placeTwoColumns(measuredItems(rows), centre, top, value(rows.get(0), "sibSp"), sp, all);
			return new HierShape(all, head);
		}
		List<HierShape> measured = new ArrayList<>();
		for (LayoutNode row : rows) {
			measured.add(measureChild(row));
		}
		HierShape group = pack(measured, vertical, sp, false);
		Box gb = group.bounds();
		HierShape placed;
		if (vertical) {
			double dy = "t".equals(side) ? top - gb.y : -sp - (gb.y + gb.h);
			double dx = alignShift(head, group.head, align, true);
			boolean columns = true;
			for (LayoutNode row : rows) {
				columns &= isColumn(row);
			}
			if ("t".equals(side) && !"center".equals(align) && columns) {
				// the column's whole extent, its items' own subtrees included, held the inset in from the
				// node's edge (Organization Chart, Left Hanging over reports with reports: Word's round
				// cr082-orgchart, o1-04)
				double inset = hangInset(root) * w;
				dx = "start".equals(align) ? head.x + inset - gb.x : head.x + head.w - inset - (gb.x + gb.w);
			}
			placed = group.shift(dx, dy);
		} else {
			double dx = "l".equals(side) ? w + sp - gb.x : -sp - (gb.x + gb.w);
			placed = group.shift(dx, alignShift(head, group.head, align, false));
		}
		all.addAll(placed.rects);
		return new HierShape(all, head);
	}

	/**
	 * A node's drawn extent: its parts' own w and h, widened to whatever their children reach once
	 * the composite lays them out (Name and Title Organization Chart's title box runs from 0.2 w to
	 * 1.1 w). {w, h, partW, partH, dx, dy, drawn}: the part's offset inside the extent, and 1 where the
	 * extent is what the parts draw (a child hand-scaled, or the children drawing within the part).
	 */
	static double[] nodeSize(List<LayoutNode> parts) {
		double partW = 0, partH = 0;
		for (LayoutNode p : parts) {
			Double w = p.values.get("w");
			Double h = p.values.get("h");
			partW = Math.max(partW, w == null ? 0 : w);
			partH = Math.max(partH, h == null ? 0 : h);
		}
		// the extent is what the parts draw: a hand-scaled shape narrower or wider than its part
		// changes it (Word's round cr082-step3, h1)
		boolean handScaled = false;
		double x0 = Double.POSITIVE_INFINITY, y0 = Double.POSITIVE_INFINITY;
		double x1 = Double.NEGATIVE_INFINITY, y1 = Double.NEGATIVE_INFINITY;
		for (LayoutNode p : parts) {
			if (!(partW > 0) || !(partH > 0)) {
				continue;
			}
			if (!"composite".equals(p.algType())) {
				// a shape directly under the hierRoot (Labeled Hierarchy's level1Shape, Horizontal
				// Hierarchy's text) hand-scaled about its centre
				double sx = AlgLinear.custScale(p, true), sy = AlgLinear.custScale(p, false);
				if (p.shape == null || p.shape.type == null || (sx == 1 && sy == 1)) {
					continue;
				}
				handScaled = true;
				double w = partW * sx, h = partH * sy;
				x0 = Math.min(x0, (partW - w) / 2);
				y0 = Math.min(y0, (partH - h) / 2);
				x1 = Math.max(x1, (partW + w) / 2);
				y1 = Math.max(y1, (partH + h) / 2);
				continue;
			}
			p.box = new Box(0, 0, partW, partH);
			LayoutDriver.evaluateWithReference(p, partW, partH);
			AlgComposite.arrange(p);
			for (LayoutNode c : p.children) {
				Box b = c.box;
				if (b == null || !(b.w > 0) || !(b.h > 0)) {
					continue;
				}
				handScaled |= AlgLinear.custScale(c, true) != 1 || AlgLinear.custScale(c, false) != 1;
				x0 = Math.min(x0, b.x);
				y0 = Math.min(y0, b.y);
				x1 = Math.max(x1, b.x + b.w);
				y1 = Math.max(y1, b.y + b.h);
			}
		}
		// the extent is what the composite's children draw where they draw anything: Hierarchy's
		// composite states h 0.667 w, its text reaches 0.6665 w, and Word steps the levels and fits
		// the tree by the latter (the gallery's hier5 at 1080/4096)
		boolean drawnOnly = x0 <= x1 && !handScaled;
		if (!drawnOnly && (x0 > x1 || !handScaled)) {
			x0 = Math.min(0, x0);
			y0 = Math.min(0, y0);
			x1 = Math.max(partW, x1);
			y1 = Math.max(partH, y1);
		}
		if (x0 > x1) {
			x0 = 0;
			y0 = 0;
			x1 = partW;
			y1 = partH;
		}
		return new double[] { x1 - x0, y1 - y0, partW, partH, -x0, -y0, handScaled || drawnOnly ? 1 : 0 };
	}
}
