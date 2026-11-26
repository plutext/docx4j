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
    src/core/diagram/engine/alg-linear.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0. Changed by Plutext: the run is fitted as Word fits it, by a bisection on
    the reference scale that stops within 1/512 of its lower bound, where ooxml solved for
    the exact scale; a run that fits nowhere while its thickness is chased is fitted along
    the flow alone; and the hand edits custScaleX/Y and custLinFact* are applied as Word
    applies them (CR-082 phase 4: findings sections 11 and 12, Word's rounds cr082-lin and
    cr082-handedits).

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;
import org.docx4j.dml.diagram.CTElemPropSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The lin algorithm (ECMA-376 Part 1, 21.4.2): children one after another along linDir (fromL by
 * default, fromR, fromT, fromB) at their constraint sizes plus sibSp. A run longer than the node
 * shrinks the node's reference size along the flow, its constraints re-evaluated, so every size
 * derived from it shrinks together. The run is then aligned by nodeHorzAlign / nodeVertAlign.
 *
 * <p>Word's scale is a bisection on [0, 1] that stops once the interval is within
 * {@link #STOP} of its lower bound, which it takes. So the grid is 2^-(9+m) for a scale in
 * [2^-m, 2^-(m-1)): 4/4096 above 1/2, 2/4096 from 1/4 (Basic Process: 1076/4096 of the frame's
 * width, where the exact fit is 1077.9), 1/4096 from 1/8, 1/8192 from 1/16 (Basic Process with 7
 * nodes: 435.5). Measured on Word's round cr082-lin: 70 of 70 probes.</p>
 *
 * <p>Hand edits (ECMA-376 Part 1, 21.4.3.7 prSet), measured on Word's round cr082-handedits: a
 * node's custScaleX / custScaleY scale its size; the scale along the flow takes part in the fit,
 * the transition slots stay unscaled, and a size across the flow is scaled, then held to the
 * node's box. custLinFactX / Y move the node by that fraction of its own width / height;
 * custLinFactNeighborX / Y by that fraction of the neighbouring slot along the flow, or of its
 * own size across it; a node moved is kept inside the run's box.</p>
 */
final class AlgLinear {

	private AlgLinear() {
	}

	private static final Logger log = LoggerFactory.getLogger(AlgLinear.class);

	/** Word's bisection stops once hi - lo is within this fraction of lo. */
	static final double STOP = 1.0 / 512;

	/** A bound on the bisection's steps (the stop is reached in about 12). */
	static final int MAX_STEPS = 64;

	private static CTElemPropSet prSet(LayoutNode child) {
		return child.point.presByName.get(child.name);
	}

	/** The grid step a run fitted again after a rule walk's fill or overshoot takes along the flow (LayoutNode.ruleLinStep). */
	static final double RULE_LIN_STEP = 1023 / 1024.0;

	/** A node's custScaleX (x) or custScaleY, as a factor. */
	static double custScale(LayoutNode child, boolean x) {
		CTElemPropSet pr = prSet(child);
		Integer v = pr == null ? null : x ? pr.getCustScaleX() : pr.getCustScaleY();
		return v == null ? 1 : v / 100000.0;
	}

	private static double factor(Integer v) {
		return v == null ? 0 : v / 100000.0;
	}

	static final class Measure {
		final List<double[]> sizes;
		final double total;
		final double cross;
		final double spacing;
		/** A nested run's stated size, where sizes holds its content's extent; else null. */
		final List<double[]> stated;
		/** Each child's size before its own hand scale (the layout's). */
		final List<double[]> raw;
		/**
		 * Where a child's parts, not the child, are hand-scaled ({@link #partsHandExtent}): the start of their scaled
		 * extent along the flow from the child's own start (negative where they reach before it); else null.
		 */
		final List<Double> partLo;

		Measure(List<double[]> sizes, double total, double cross, double spacing, List<double[]> stated, List<double[]> raw,
				List<Double> partLo) {
			this.sizes = sizes;
			this.total = total;
			this.cross = cross;
			this.spacing = spacing;
			this.stated = stated;
			this.raw = raw;
			this.partLo = partLo;
		}
	}

	private static Measure measure(LayoutNode node, Box box, boolean horizontal, double scale, boolean uniform) {
		return measure(node, box, horizontal, scale, uniform, null);
	}

	/**
	 * Word's rounds cr082-edit (Vertical Box List list1-04, a row's parentText at custScaleX 150 %: the row's margin and
	 * text both 3720/4096 of their stated widths, 29.52 and 619.85 pt, the heights as they were; Grouped List
	 * lProcess2-02, the inner list's childNode at custScaleY 141.443 %: 259.65 pt = 260 x 1.41443 x 723/1024): a child's
	 * size along the flow that this node's reference doesn't reach (an ancestor's constraint states it: {@code des}
	 * parentLeftMargin and parentText 0.05 and 0.7 of the list's w; compChildNode's childNode h) shrinks with the
	 * bisection's scale as one the reference sizes does. Along the flow only: the row's heights stayed. Not measured: a
	 * literal size (val) in a run that overflows.
	 */
	private static double unreachedAlong(double along, double fullAlong, double scale) {
		return Double.isFinite(along) && Math.abs(along - fullAlong) < 1e-9 ? along * scale : along;
	}

	/**
	 * Whether an ancestor of the run (not the run itself) states the child's size of that type from a length (refType w
	 * or h), the run stating none: the sizes {@link #unreachedAlong} shrinks. Not one from a font size (Vertical Box
	 * List's heights from primFontSz, Vertical Bullet List's: both exact unedited and refitted by their font search), nor
	 * one the run's own constraints state from its other axis (Process List's header h = the list's h, fitted on both
	 * axes at once). Applied only where every child of the run is stated so (Table Hierarchy's columns, whose rows hold
	 * a measured sub-tree beside stated heights, keep their fit: the survey's s82-3f0b728414-02).
	 */
	private static boolean statedAbove(LayoutNode node, LayoutNode child, String type) {
		for (LayoutDefinition.Constraint c : node.constraints) {
			if (type.equals(c.type) && child.name != null && child.name.equals(c.forName)) {
				return false;
			}
		}
		for (LayoutNode a = node.parent; a != null; a = a.parent) {
			for (LayoutDefinition.Constraint c : a.constraints) {
				if (type.equals(c.type) && child.name != null && child.name.equals(c.forName) && !"self".equals(c.rel)
						&& ("w".equals(c.refType) || "h".equals(c.refType))) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * The extent along an axis of a composite's or a nested run's hand-scaled parts, laid out in a w x h box, as {lo, hi}
	 * from the box's start along that axis (lo negative where a part reaches before it); null where no part is
	 * hand-scaled, or the child is a leaf. Word's round cr082-edit: Process List lProcess1-03 (vertFlow's header at
	 * custScaleX 150 %: the run refitted at 15.12 h for 13.12, 42.97 pt, the first column's slot 257.81 wide and the
	 * column itself 171.87 wide centred in it, its header scaled about its centre to 257.81), Grouped List lProcess2-03
	 * (compNode's childNode at 150 %: the aNodes 193.92 = 206.30 x 3850/4096, the first slot 232.71 = 1.2 x 193.92 with
	 * aNode 19.39 in from its start), Segmented Process process4-05 (arrowAndChildren's parentTextArrow at custScaleY
	 * 70 %: the run refitted larger, the arrow 171.52 for 152.00, the slot 120.07). The parts' scales across the flow
	 * don't enter (not measured).
	 */
	static double[] partsHandExtent(LayoutNode child, double w, double h, boolean horizontal) {
		boolean comp = "composite".equals(child.algType()), lin = "lin".equals(child.algType());
		if (!(comp || lin) || child.children.isEmpty() || !(w > 0) || !(h > 0) || Double.isInfinite(w) || Double.isInfinite(h)
				|| !handScaledPart(child)) {
			return null;
		}
		List<LayoutNode> nodes = child.flatten();
		List<Map<String, Double>> saved = new ArrayList<>();
		List<double[]> selfRefs = new ArrayList<>();
		for (LayoutNode n : nodes) {
			saved.add(new HashMap<>(n.values));
			selfRefs.add(n.selfRef);
		}
		Box keep = child.box, keepSlot = child.slot;
		double lo = Double.POSITIVE_INFINITY, hi = Double.NEGATIVE_INFINITY;
		try {
			child.box = new Box(0, 0, w, h);
			child.slot = null;
			LayoutDriver.evaluateWithReference(child, w, h);
			if (comp) {
				AlgComposite.childBoxes(child, child.box);
				for (LayoutNode c : child.children) {
					if (c.box != null && c.box.w > 0 && c.box.h > 0) {
						double[] e = partExtent(c, horizontal);
						lo = Math.min(lo, e[0]);
						hi = Math.max(hi, e[1]);
					}
				}
			} else {
				arrange(child);
				boolean same = flowsHorizontally(child) == horizontal;
				for (LayoutNode c : child.children) {
					if (c.box == null || !(c.box.w > 0) || !(c.box.h > 0)) {
						continue;
					}
					if (same) {
						double[] e = partExtent(c, horizontal);
						lo = Math.min(lo, e[0]);
						hi = Math.max(hi, e[1]);
					} else {
						// across its own flow a part is held to the run's band; its scaled thickness about its centre
						double centre = horizontal ? c.box.x + c.box.w / 2 : c.box.y + c.box.h / 2;
						double thick = c.linCross != null ? c.linCross : horizontal ? c.box.w : c.box.h;
						lo = Math.min(lo, centre - thick / 2);
						hi = Math.max(hi, centre + thick / 2);
					}
				}
			}
		} finally {
			for (int i = 0; i < nodes.size(); i++) {
				nodes.get(i).values.clear();
				nodes.get(i).values.putAll(saved.get(i));
				nodes.get(i).selfRef = selfRefs.get(i);
			}
			child.box = keep;
			child.slot = keepSlot;
		}
		return hi > lo ? new double[] { lo, hi } : null;
	}

	/** A laid-out part's extent along the axis: its box's, or, holding hand-scaled parts of its own, theirs (Grouped
	 * List's childNode three levels down its compNode). */
	private static double[] partExtent(LayoutNode c, boolean horizontal) {
		double start = horizontal ? c.box.x : c.box.y, len = horizontal ? c.box.w : c.box.h;
		double[] inner = partsHandExtent(c, c.box.w, c.box.h, horizontal);
		return inner == null ? new double[] { start, start + len } : new double[] { start + inner[0], start + inner[1] };
	}

	/** Whether a descendant of the node (not the node) carries a custScaleX / Y. */
	static boolean handScaledPart(LayoutNode node) {
		for (LayoutNode n : node.flatten()) {
			if (n != node && (custScale(n, true) != 1 || custScale(n, false) != 1)) {
				return true;
			}
		}
		return false;
	}

	private static Measure measure(LayoutNode node, Box box, boolean horizontal, double scale, boolean uniform, Measure full) {
		// a run holding a hierarchy: sized from above, not by this node's reference; the run's natural
		// sizes are scaled whole (Labeled Hierarchy's tree, round cr082-step3, l1)
		boolean whole = holdsHierarchy(node);
		double refW = !whole && (horizontal || uniform) ? box.w * scale : box.w;
		double refH = !whole && (!horizontal || uniform) ? box.h * scale : box.h;
		LayoutDriver.evaluateWithReference(node, refW, refH);
		List<double[]> sizes = new ArrayList<>();
		List<double[]> scaled = new ArrayList<>();
		List<double[]> stated = new ArrayList<>();
		List<Double> partLo = new ArrayList<>();
		// the sizes an ancestor states shrink with the fit only in a run whose every child is stated so (statedAbove)
		boolean allStated = full != null && !whole && scale > 0 && scale < 1 - 1e-12;
		for (LayoutNode child : node.children) {
			allStated &= statedAbove(node, child, horizontal ? "w" : "h");
		}
		for (int i = 0; i < node.children.size(); i++) {
			LayoutNode child = node.children.get(i);
			double[] preferred = LayoutDriver.preferredSize(child, horizontal ? 0 : refW, horizontal ? refH : 0);
			double[] size = bounded(child, preferred, horizontal);
			size = contentExtent(child, size, horizontal);
			if (whole) {
				if (AlgHier.isHier(child) && !child.values.containsKey("w") && !child.values.containsKey("h")) {
					Box natural = AlgHier.naturalSize(child);
					size = natural == null ? new double[] { 0, 0 } : new double[] { natural.w, natural.h };
				}
				size = new double[] { size[0] * scale, size[1] * scale };
			}
			boolean run = !whole && isCrossRun(child, horizontal);
			// a nested run's stated size is its constraints' (preferred), not bounded's (Vertical Bracket
			// List's rows: the per-shape gate)
			double[] own = run && Double.isFinite(preferred[0]) && Double.isFinite(preferred[1]) ? preferred : size;
			double[] content = run ? runContent(child, own) : null;
			stated.add(content == null ? null : own);
			size = content == null ? size : content;
			if (allStated && i < full.raw.size()) {
				// a size the reference doesn't reach shrinks with the scale (unreachedAlong)
				double[] f = full.raw.get(i);
				size = horizontal ? new double[] { unreachedAlong(size[0], f[0], scale), size[1] }
						: new double[] { size[0], unreachedAlong(size[1], f[1], scale) };
			}
			double sx = custScale(child, true), sy = custScale(child, false);
			if (sx == 1 && sy == 1 && content == null) {
				// a part scaled across the flow thickens its child: Process List's header at custScaleY 150 and 200 %, the
				// column 74.27 and 99.02 tall at the top, the run's band grown and everything centred again, 12.38 and
				// 24.76 pt up (Word's round cr082-open, op11-02 to -04; the child at 150 % the same)
				double[] across = partsHandExtent(child, horizontal ? size[0] : box.w, horizontal ? box.h : size[1], !horizontal);
				if (across != null) {
					double ext = across[1] - across[0];
					size = horizontal ? new double[] { size[0], Math.max(size[1], ext) } : new double[] { Math.max(size[0], ext), size[1] };
				}
			}
			sizes.add(size);
			double[] parts = sx == 1 && sy == 1 && content == null ? partsHandExtent(child, size[0], size[1], horizontal) : null;
			if (parts != null) {
				// the parts' scaled extent takes the slot; the child itself keeps its size in it
				partLo.add(parts[0]);
				scaled.add(horizontal ? new double[] { parts[1] - parts[0], size[1] } : new double[] { size[0], parts[1] - parts[0] });
			} else {
				partLo.add(null);
				scaled.add(new double[] { size[0] * sx, size[1] * sy });
			}
		}
		Double sibSp = node.values.get("sibSp");
		double spacing = sibSp == null ? 0 : whole ? sibSp * scale : sibSp;
		double total = spacing * Math.max(0, sizes.size() - 1);
		double cross = 0;
		boolean runs = false;
		for (double[] st : stated) {
			runs |= st != null;
		}
		for (int i = 0; i < sizes.size(); i++) {
			// the hand-scaled length takes part in the fit; the thickness Word chases is the layout's
			total += horizontal ? scaled.get(i)[0] : scaled.get(i)[1];
			// beside nested runs, a spacer (alg sp, drawing nothing) doesn't widen the band
			if (!(runs && "sp".equals(node.children.get(i).algType()))) {
				cross = Math.max(cross, horizontal ? sizes.get(i)[1] : sizes.get(i)[0]);
			}
		}
		return new Measure(scaled, total, cross, spacing, stated, sizes, partLo);
	}

	static boolean flowsHorizontally(LayoutNode node) {
		String dir = node.alg.param("linDir") == null ? "fromL" : node.alg.param("linDir");
		return "fromL".equals(dir) || "fromR".equals(dir);
	}

	/**
	 * A row nested in a column: a horizontal lin in a vertical one (Vertical Block List's linNode,
	 * fromL in fromT). Not a column in a row: measured on its own, such a run loses the sizes its
	 * ancestors state for its parts (Continuous Arrow Process's linV, its heights from linH), and
	 * the per-shape gate moved Detailed Process and Stacked List closer but two process layouts
	 * further off; unmeasured.
	 */
	private static boolean isCrossRun(LayoutNode child, boolean horizontal) {
		return "lin".equals(child.algType()) && !child.children.isEmpty() && !holdsHierarchy(child)
				&& !horizontal && flowsHorizontally(child);
	}

	/**
	 * The extent {w, h} a nested run's content takes at its stated size, its parts' hand scales
	 * applied: what it occupies in the run holding it (Word's round-trip caches: s82-34fb37500a-01,
	 * rows of parentText at custScaleY 0.31 to 0.34, the column fitted to the scaled rows;
	 * s82-191bb65ce0-02, a row's descendantText at custScaleX 0.98, the rows centred by the widest;
	 * the gallery's Vertical Block List, a row with no descendantText at the column's left).
	 */
	private static double[] runContent(LayoutNode run, double[] size) {
		if (!(size[0] > 0) || !(size[1] > 0)) {
			return null;
		}
		List<LayoutNode> nodes = run.flatten();
		List<Map<String, Double>> saved = new ArrayList<>();
		List<double[]> selfRefs = new ArrayList<>();
		for (LayoutNode n : nodes) {
			saved.add(new HashMap<>(n.values));
			selfRefs.add(n.selfRef);
		}
		Box keep = run.box;
		boolean h = flowsHorizontally(run);
		Measure m;
		try {
			run.box = new Box(0, 0, size[0], size[1]);
			m = fit(run, run.box, h);
		} finally {
			for (int i = 0; i < nodes.size(); i++) {
				nodes.get(i).values.clear();
				nodes.get(i).values.putAll(saved.get(i));
				nodes.get(i).selfRef = selfRefs.get(i);
			}
			run.box = keep;
		}
		// across, each part held to the row's stated size, then its hand scale: a part hand-scaled past
		// the row widens the row's slot (s82-191bb65ce0-02's second row: descendantText 0.8 x 1.5163 of
		// the row's h, the column fitted to it)
		double limit = h ? size[1] : size[0];
		double across = 0;
		for (int i = 0; i < m.sizes.size(); i++) {
			double cs = custScale(run.children.get(i), !h);
			double[] s = m.sizes.get(i);
			across = Math.max(across, cs > 0 ? Math.min((h ? s[1] : s[0]) / cs, limit) * cs : 0);
		}
		double along = Math.min(m.total, h ? size[0] : size[1]);
		return h ? new double[] { along, across } : new double[] { across, along };
	}

	/**
	 * A child sized INF along either axis takes its content's own extent; so does a nested
	 * arrangement no constraint sizes along the flow.
	 */
	private static double[] bounded(LayoutNode child, double[] size, boolean horizontal) {
		boolean nested = !child.children.isEmpty()
				&& ("lin".equals(child.algType()) || "composite".equals(child.algType()));
		boolean unsizedAlong = nested && !child.values.containsKey(horizontal ? "w" : "h");
		boolean unsizedAcross = nested && "lin".equals(child.algType()) && !isAssigned(child, horizontal ? "h" : "w");
		if (Double.isFinite(size[0]) && Double.isFinite(size[1]) && !unsizedAlong && !unsizedAcross) {
			return size;
		}
		boolean unsizedW = horizontal ? unsizedAlong : unsizedAcross;
		boolean unsizedH = horizontal ? unsizedAcross : unsizedAlong;
		boolean measured = unsizedAlong || unsizedAcross;
		double w = Double.isFinite(size[0]) && !unsizedW ? size[0]
				: measured ? measuredExtent(child, size, true) : contentExtent(child, true);
		double h = Double.isFinite(size[1]) && !unsizedH ? size[1]
				: measured ? measuredExtent(child, size, false) : contentExtent(child, false);
		return new double[] { w, h };
	}

	/** Whether an ancestor assigned the node's type, rather than its own last layout. */
	private static boolean isAssigned(LayoutNode node, String type) {
		Double v = node.values.get(type);
		if (v == null) {
			return false;
		}
		return node.selfRef == null || v != node.selfRef["w".equals(type) ? 0 : 1];
	}

	private static double measuredExtent(LayoutNode node, double[] size, boolean horizontal) {
		Map<String, Double> saved = new HashMap<>(node.values);
		LayoutDriver.evaluateWithReference(node, size[0], size[1]);
		double extent = contentExtent(node, horizontal);
		node.values.clear();
		node.values.putAll(saved);
		return extent;
	}

	private static double contentExtent(LayoutNode node, boolean horizontal) {
		String dir = node.alg.param("linDir") == null ? "fromL" : node.alg.param("linDir");
		boolean flowsHorizontally = "fromL".equals(dir) || "fromR".equals(dir);
		if (node.children.isEmpty()) {
			return 0;
		}
		double sum = 0, max = 0;
		for (LayoutNode child : node.children) {
			double[] s = LayoutDriver.preferredSize(child, 0, 0);
			double v = horizontal ? s[0] : s[1];
			v = Double.isFinite(v) ? v : 0;
			sum += v;
			max = Math.max(max, v);
		}
		if ("lin".equals(node.algType()) && flowsHorizontally == horizontal) {
			Double sibSp = node.values.get("sibSp");
			return sum + (sibSp == null ? 0 : sibSp) * (node.children.size() - 1);
		}
		return Math.max(0, max);
	}

	private static boolean fits(Measure m, double along, double across, boolean crossLimited) {
		return m.total <= along + 1e-9 && (!crossLimited || m.cross <= across + 1e-9);
	}

	/**
	 * A composite child sizing its parts from a user variable, whose parts don't depend on its own
	 * size along the flow, takes their extent along it, not its stated size (Labeled Hierarchy's
	 * rectComp and spComp: w or h the lin's, the band 1.2 of the tree's level, the spacer userB: round
	 * cr082-labeled, the bands spaced a band plus a spacer apart from the lin's start): laid out at its
	 * size and at half of it, the same extent means the parts are their own. Not wider: chevron and
	 * picture lists' composites, their content as independent, keep their stated size.
	 */
	private static double[] contentExtent(LayoutNode child, double[] size, boolean horizontal) {
		if (!"composite".equals(child.algType()) || child.children.isEmpty() || !(size[0] > 0) || !(size[1] > 0)
				|| !sizesFromUserVariable(child)) {
			return size;
		}
		List<LayoutNode> nodes = child.flatten();
		List<java.util.Map<String, Double>> saved = new ArrayList<>();
		for (LayoutNode n : nodes) {
			saved.add(new java.util.HashMap<>(n.values));
		}
		Box keep = child.box;
		double a = extentAlong(child, size[0], size[1], horizontal);
		double b = horizontal ? extentAlong(child, size[0] / 2, size[1], true) : extentAlong(child, size[0], size[1] / 2, false);
		for (int i = 0; i < nodes.size(); i++) {
			nodes.get(i).values.clear();
			nodes.get(i).values.putAll(saved.get(i));
		}
		child.box = keep;
		double along = horizontal ? size[0] : size[1];
		if (a > 0 && Math.abs(a - b) < 1e-6 && a < along - 1e-6) {
			return horizontal ? new double[] { a, size[1] } : new double[] { size[0], a };
		}
		return size;
	}

	/** Whether the composite sizes a part from a user variable (userA to userZ), not from itself. */
	private static boolean sizesFromUserVariable(LayoutNode comp) {
		for (LayoutDefinition.Constraint c : comp.constraints) {
			if (("w".equals(c.type) || "h".equals(c.type)) && c.refType != null && c.refType.matches("user[A-Z]")) {
				return true;
			}
		}
		return false;
	}

	/** A composite's parts' extent {w, h} laid out at w x h, its and its parts' values kept. */
	static double[] contentSize(LayoutNode comp, double w, double h) {
		List<LayoutNode> nodes = comp.flatten();
		List<java.util.Map<String, Double>> saved = new ArrayList<>();
		for (LayoutNode n : nodes) {
			saved.add(new java.util.HashMap<>(n.values));
		}
		Box keep = comp.box;
		double cw = extentAlong(comp, w, h, true), ch = extentAlong(comp, w, h, false);
		for (int i = 0; i < nodes.size(); i++) {
			nodes.get(i).values.clear();
			nodes.get(i).values.putAll(saved.get(i));
		}
		comp.box = keep;
		return new double[] { cw, ch };
	}

	private static double extentAlong(LayoutNode comp, double w, double h, boolean horizontal) {
		Box box = new Box(0, 0, w, h);
		comp.box = box;
		LayoutDriver.evaluateWithReference(comp, w, h);
		AlgComposite.childBoxes(comp, box);
		double lo = Double.POSITIVE_INFINITY, hi = Double.NEGATIVE_INFINITY;
		for (LayoutNode c : comp.children) {
			if (c.box == null) {
				continue;
			}
			lo = Math.min(lo, horizontal ? c.box.x : c.box.y);
			hi = Math.max(hi, horizontal ? c.box.x + c.box.w : c.box.y + c.box.h);
		}
		return hi > lo ? hi - lo : 0;
	}

	/** Whether a child of the run is a hierarchy (hierRoot, hierChild). */
	static boolean holdsHierarchy(LayoutNode node) {
		for (LayoutNode c : node.children) {
			if (AlgHier.isHier(c)) {
				return true;
			}
		}
		return false;
	}

	/** Whether one of the node's own constraints sizes its children across the flow from a reference. */
	private static boolean sizesCross(LayoutNode node, boolean horizontal) {
		String type = horizontal ? "h" : "w";
		for (LayoutDefinition.Constraint c : node.constraints) {
			if (type.equals(c.type) && !"self".equals(c.rel) && !"none".equals(c.refType)) {
				return true;
			}
		}
		return false;
	}

	/** Word's bisection: the scale it settles on, or 0 when none fits. */
	private static double bisect(LayoutNode node, Box box, boolean horizontal, boolean crossLimited, Measure full) {
		double along = horizontal ? box.w : box.h;
		double across = horizontal ? box.h : box.w;
		return bisect(mid -> fits(measure(node, box, horizontal, mid, false, full), along, across, crossLimited));
	}

	/**
	 * Word's bisection on a scale in [0, 1]: the lower bound once the interval is within
	 * {@link #STOP} of it, or 0 when no scale tried fits. Word fits snake and cycle the same way
	 * (findings section 13.6).
	 */
	static double bisect(java.util.function.DoublePredicate fits) {
		double lo = 0, hi = 1;
		for (int i = 0; i < MAX_STEPS && !(lo > 0 && hi - lo <= lo * STOP); i++) {
			double mid = (lo + hi) / 2;
			if (fits.test(mid)) {
				lo = mid;
			} else {
				hi = mid;
			}
		}
		return lo;
	}

	/** The largest scale on Word's bisection grid not over {@code exact}, where exact &lt; 1. */
	static double gridScale(double exact) {
		if (!(exact < 1)) {
			return 1;
		}
		return bisect(mid -> mid <= exact + 1e-12);
	}

	/** Fit the run: Word's bisection on the flow reference's scale. */
	static Measure fit(LayoutNode node, Box box, boolean horizontal) {
		double along = horizontal ? box.w : box.h;
		double across = horizontal ? box.h : box.w;
		Measure full = measure(node, box, horizontal, 1, false);
		// thickness is chased only when this node's constraints size it from a reference that
		// shrinks with the flow's (Linear Venn's h = w); a child's own aspect (Basic Process's
		// h = 0.6 w) is held to the box instead (cr082-lin's lin5-cross)
		boolean crossLimited = full.cross > across + 1e-9 && (holdsHierarchy(node) || sizesCross(node, horizontal)
				&& measure(node, box, horizontal, 0.5, false).cross < full.cross - 1e-6);
		if (fits(full, along, across, crossLimited)) {
			return measure(node, box, horizontal, 1, false);
		}
		double lo = bisect(node, box, horizontal, crossLimited, full);
		// a scale too small to draw (under 1 EMU along the run) fits nowhere
		if (lo * along < 1.0 / 12700) {
			lo = 0;
		}
		if (lo == 0 && crossLimited) {
			// a thickness that shrinks only to a floor still too thick: fit along the flow alone
			lo = bisect(node, box, horizontal, false, full);
			if (lo * along < 1.0 / 12700) {
				lo = 0;
			}
		}
		Measure fitted = measure(node, box, horizontal, lo, false, full);
		if (!horizontal && lo > 0 && holdsHierarchy(node)) {
			// Word's second step (Labeled Hierarchy, rounds cr082-lhedit 1 to 4: phase 5 findings section 11):
			// where a hand scale shrinks a shape, the tree is measured larger than it draws
			// (AlgHier.measuredExtent), and the scale is cut by the bisection's step on the frame over that
			// measure times the frame over the drawn extent, the tighter of the two axes
			double grownH = 0, grownW = 0;
			for (LayoutNode c : node.children) {
				if (AlgHier.isHier(c) && !c.values.containsKey("w") && !c.values.containsKey("h")) {
					Box n = AlgHier.naturalSize(c);
					Double mh = n == null ? null : AlgHier.measuredExtent(c, false);
					Double mw = n == null ? null : AlgHier.measuredExtent(c, true);
					grownH += mh != null && mh > n.h ? (mh - n.h) * lo : 0;
					grownW = Math.max(grownW, mw != null && mw > n.w ? (mw - n.w) * lo : 0);
				}
			}
			double step = 1;
			if (grownH > 0 && fitted.total > 0) {
				step = (along / fitted.total) * (along / (fitted.total + grownH));
			}
			if (grownW > 0 && fitted.cross > 0) {
				step = Math.min(step, (across / fitted.cross) * (across / (fitted.cross + grownW)));
			}
			if (step < 1) {
				lo *= gridScale(step);
				fitted = measure(node, box, horizontal, lo, false, full);
			}
		}
		if (log.isDebugEnabled()) {
			log.debug(String.format("lin %s %s along=%.4f k=%.3f total=%.4f slack=%.5f full=%.4f", node.name,
					horizontal ? "H" : "V", along, lo * 4096, fitted.total, along - fitted.total, full.total));
		}
		if (lo == 0) {
			Measure uniform = fitUniform(node, box, horizontal, fitted);
			if (uniform != null) {
				return uniform;
			}
			fitted = measure(node, box, horizontal, lo, false, full);
		}
		if (fitted.total > along + 1e-6) {
			Measure shrunk = shrunkAlong(node, fitted, along, horizontal);
			if (shrunk != null) {
				fitted = shrunk;
			}
		}
		return fitted;
	}

	/** Whether the child holds custom text (custT) and may grow along the flow to hold it. */
	private static boolean customTextGrows(LayoutNode c, boolean horizontal) {
		LayoutContext context = LayoutContext.of(c);
		NodeText text = context == null ? null : context.textOf(c);
		return text != null && text.customShape() && TextGrow.canGrow(c, horizontal ? "w" : "h");
	}

	/**
	 * A run that rows grown to their custom text overflow with the font size already at its rule's floor, so that no
	 * search can lower it further: every size along the flow by the frame over the total, on the bisection's grid; null
	 * where the run isn't one (a child with text that isn't custom, no custom row, or a size above the floor, which the
	 * search lowers first). Vertical Bullet List's three parents custom at 72, 84 and 96 pt, in the theme's face and in
	 * Arial, and 48-word parents at 24 and 36 pt: Word's rows 132.49 to 132.95 whatever the text needs (139 to 350 pt),
	 * 1.10 to 0.81 pt apart: the spacers 0.08 of the font size in mm, 14.74 pt at 65 pt and 1.13 at the rule's 5, times
	 * the shrink. At 60 pt, which fits, the rows 113.78 and the spacers 14.73, the size not lowered (Word's round
	 * cr082-open5, t05-04 to -07, -10 to -13, -16, -17).
	 */
	private static Measure shrunkAlong(LayoutNode node, Measure m, double along, boolean horizontal) {
		if (m.sizes.size() != node.children.size() || !(m.total > 0)) {
			return null;
		}
		boolean custom = false;
		for (LayoutNode c : node.children) {
			if (customTextGrows(c, horizontal)) {
				Double font = LayoutFont.of(c);
				double floor = Double.NaN;
				for (LayoutDefinition.Rule r : node.rules) {
					if ("primFontSz".equals(r.type) && "ch".equals(r.rel) && (r.forName == null || r.forName.equals(c.name))
							&& r.val > 0 && !Double.isInfinite(r.val)) {
						floor = r.val;
					}
				}
				if (font == null || Double.isNaN(floor) || font > floor + 1e-9) {
					return null;
				}
				custom = true;
			} else {
				LayoutContext context = LayoutContext.of(c);
				NodeText text = context == null ? null : context.textOf(c);
				if (text != null && !text.isEmpty()) {
					return null;
				}
			}
		}
		if (!custom) {
			return null;
		}
		double k = gridScale(along / m.total);
		List<double[]> sizes = new ArrayList<>();
		for (double[] size : m.sizes) {
			sizes.add(horizontal ? new double[] { size[0] * k, size[1] } : new double[] { size[0], size[1] * k });
		}
		return new Measure(sizes, m.total * k, m.cross, m.spacing * k, m.stated, m.raw, m.partLo);
	}

	/** Shrink both reference axes, for a run the flow reference can't shorten. */
	private static Measure fitUniform(LayoutNode node, Box box, boolean horizontal, Measure stuck) {
		double along = horizontal ? box.w : box.h;
		double scale = 1;
		Measure current = measure(node, box, horizontal, 1, true);
		for (int i = 0; i < 12 && current.total > along + 1e-3; i++) {
			Measure next = measure(node, box, horizontal, scale * (along / current.total), true);
			if (next.total >= current.total - 1e-6) {
				break;
			}
			scale *= along / current.total;
			current = next;
		}
		return current.total >= stuck.total - 1e-6 ? null : current;
	}

	private static double alignOffset(double free, String align, String start, String end) {
		return AlgComposite.alignStart(free, align, start, end);
	}

	static void arrange(LayoutNode node) {
		Box box = node.box;
		if (box == null || node.children.isEmpty()) {
			return;
		}
		String dir = node.alg.param("linDir") == null ? "fromL" : node.alg.param("linDir");
		boolean horizontal = "fromL".equals(dir) || "fromR".equals(dir);
		boolean reverse = "fromR".equals(dir) || "fromB".equals(dir);
		Measure fitted = fit(node, box, horizontal);
		if (node.ruleLinStep) {
			// the run one grid step smaller along the flow after a rule walk's fill or overshoot
			// (LayoutNode.ruleLinStep): each length and the spacing by 1023/1024, the group centred as before
			List<double[]> stepped = new ArrayList<>();
			for (double[] sz : fitted.sizes) {
				// both axes: a node's size across follows its size along (Basic Process's h = 0.6 w)
				stepped.add(new double[] { sz[0] * RULE_LIN_STEP, sz[1] * RULE_LIN_STEP });
			}
			fitted = new Measure(stepped, fitted.total * RULE_LIN_STEP, fitted.cross, fitted.spacing * RULE_LIN_STEP, fitted.stated,
					fitted.raw, fitted.partLo);
		}
		double along = horizontal ? box.w : box.h;
		double across = horizontal ? box.h : box.w;
		double groupOffset = horizontal
				? alignOffset(along - fitted.total, node.alg.param("nodeHorzAlign"), "l", "r")
				: alignOffset(along - fitted.total, node.alg.param("nodeVertAlign"), "t", "b");
		double band = Math.min(across, fitted.cross);
		double bandOffset = horizontal ? alignOffset(across - band, node.alg.param("vertAlign"), "t", "b")
				: alignOffset(across - band, node.alg.param("horzAlign"), "l", "r");
		Box slot = node.slot;
		if (slot != null) {
			// a nested run lays its content in the slot the run holding it gave it
			double from = horizontal ? slot.x - box.x : slot.y - box.y;
			groupOffset = reverse ? along - fitted.total - from : from;
			band = horizontal ? slot.h : slot.w;
			bandOffset = horizontal ? slot.y - box.y : slot.x - box.x;
		}
		double cursor = groupOffset;
		for (int i = 0; i < node.children.size(); i++) {
			LayoutNode child = node.children.get(i);
			double[] size = fitted.sizes.get(i);
			double length = horizontal ? size[0] : size[1];
			// a size across the flow (hand-scaled or not) is held to the run's box, or a nested run's
			// to its slot
			// a rule walk's growth (RuleWalk: Basic Process's h fact 1.5 between its font rules) is drawn,
			// not fitted: the run's scale stays
			child.linCross = horizontal ? size[1] : size[0];
			double grown = child.ruleFill != null ? child.ruleFill * custScale(child, !horizontal)
					: (horizontal ? size[1] : size[0]) * child.ruleGrowth;
			double limit = slot != null ? band : across;
			Box frame = node.root().box;
			if (custScale(child, !horizontal) != 1 && frame != null) {
				// a hand-scaled thickness is held to the diagram's frame, not to a nested run's band: Process List's
				// header at custScaleX 150 % is 257.81 wide in a column 171.87 wide, centred on it (Word's round cr082-edit,
				// lProcess1-03); Grouped List's childNode 232.71 in its 155.14 inner list (lProcess2-03)
				limit = Math.max(limit, horizontal ? frame.h : frame.w);
			}
			double thickness = child.ruleUnheld ? grown : Math.min(grown, limit);
			double crossOffset = bandOffset + (horizontal
					? alignOffset(band - thickness, node.alg.param("nodeVertAlign"), "t", "b")
					: alignOffset(band - thickness, node.alg.param("nodeHorzAlign"), "l", "r"));
			double start = reverse ? along - cursor - length : cursor;
			double own = length, slotStart = start;
			Double lo = i < fitted.partLo.size() ? fitted.partLo.get(i) : null;
			if (lo != null && i < fitted.raw.size()) {
				// the slot is the parts' scaled extent (partsHandExtent); the child keeps its own size in it, where its
				// parts' extent starts lo before its own
				double step = node.ruleLinStep ? RULE_LIN_STEP : 1;
				own = (horizontal ? fitted.raw.get(i)[0] : fitted.raw.get(i)[1]) * step;
				start -= lo * step;
			}
			child.box = horizontal ? new Box(box.x + start, box.y + crossOffset, own, thickness)
					: new Box(box.x + crossOffset, box.y + start, thickness, own);
			child.laidOut = null;
			if ((custScale(child, true) != 1 || custScale(child, false) != 1) && i < fitted.raw.size()) {
				// the layout's own sizes, for a constraint reading them (LayoutNode.laidOut)
				double[] raw = fitted.raw.get(i);
				double step = node.ruleLinStep ? RULE_LIN_STEP : 1;
				child.laidOut = new Box(child.box.x, child.box.y, raw[0] * step, raw[1] * step);
			}
			child.linFitted = AlgHier.isHier(child);
			double[] st = fitted.stated.get(i);
			child.slot = st == null ? null : child.box;
			if (lo != null && "composite".equals(child.algType())) {
				// a composite aligns its parts in the slot their scaled extent takes (AlgComposite.align)
				child.slot = horizontal ? new Box(box.x + slotStart, child.box.y, length, child.box.h)
						: new Box(child.box.x, box.y + slotStart, child.box.w, length);
			}
			if (st != null) {
				// the run keeps its stated size, inside this box, its content going to the slot
				double w = Math.min(st[0], box.w), h = Math.min(st[1], box.h);
				Box s = child.box;
				child.box = new Box(Math.max(box.x, Math.min(s.x, box.x + box.w - w)),
						Math.max(box.y, Math.min(s.y, box.y + box.h - h)), w, h);
			}
			cursor += length + fitted.spacing;
		}
		for (int i = 0; i < node.children.size(); i++) {
			moveByHandEdits(node.children.get(i), box, horizontal, neighbourSlot(fitted, i, horizontal));
		}
	}

	/**
	 * The length along the flow of the slot after child i (else before it): its transition's, as a length (Linear Venn's
	 * circles overlap by a negative sibTrans of 49.96 pt: custLinFactNeighborX 30 % moves the first 14.98 pt to the
	 * right, Word's round cr082-edit venn3-05); a lone child's own (Grouped List's inner list, one childNode:
	 * custLinFactNeighborY -30 % moves it up 78.00 = 0.3 x 260, lProcess2-06).
	 */
	private static double neighbourSlot(Measure fitted, int i, boolean horizontal) {
		int j = i + 1 < fitted.sizes.size() ? i + 1 : i - 1;
		double[] s = fitted.sizes.get(j < 0 ? i : j);
		return Math.abs(horizontal ? s[0] : s[1]);
	}

	/**
	 * custLinFactX/Y and custLinFactNeighborX/Y: the node moved, kept inside the diagram's frame (not the run's box: a
	 * row's parentText at custLinFactNeighborY -13.146 % moves up 11.31 = 0.13146 x 86.00 out of its row, the first row's
	 * to the frame's top, Vertical Box List list1-03 and -07; Grouped List's childNode to the frame's top at -100 % and
	 * -80.7 %, lProcess2-02; Word's round cr082-edit. Basic Process, the rule's first measure, is its own frame).
	 */
	private static void moveByHandEdits(LayoutNode child, Box box, boolean horizontal, double slot) {
		CTElemPropSet pr = prSet(child);
		if (pr == null || child.box == null) {
			return;
		}
		Box b = child.box;
		double dx = factor(pr.getCustLinFactX()) * b.w
				+ factor(pr.getCustLinFactNeighborX()) * (horizontal ? slot : b.w);
		double dy = factor(pr.getCustLinFactY()) * b.h
				+ factor(pr.getCustLinFactNeighborY()) * (horizontal ? b.h : slot);
		if (dx == 0 && dy == 0) {
			return;
		}
		Box frame = child.root().box == null ? box : child.root().box;
		b.x = Math.max(frame.x, Math.min(b.x + dx, frame.x + frame.w - b.w));
		b.y = Math.max(frame.y, Math.min(b.y + dy, frame.y + frame.h - b.h));
	}
}
