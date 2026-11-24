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

		Measure(List<double[]> sizes, double total, double cross, double spacing, List<double[]> stated) {
			this.sizes = sizes;
			this.total = total;
			this.cross = cross;
			this.spacing = spacing;
			this.stated = stated;
		}
	}

	private static Measure measure(LayoutNode node, Box box, boolean horizontal, double scale, boolean uniform) {
		// a run holding a hierarchy: sized from above, not by this node's reference; the run's natural
		// sizes are scaled whole (Labeled Hierarchy's tree, round cr082-step3, l1)
		boolean whole = holdsHierarchy(node);
		double refW = !whole && (horizontal || uniform) ? box.w * scale : box.w;
		double refH = !whole && (!horizontal || uniform) ? box.h * scale : box.h;
		LayoutDriver.evaluateWithReference(node, refW, refH);
		List<double[]> sizes = new ArrayList<>();
		List<double[]> scaled = new ArrayList<>();
		List<double[]> stated = new ArrayList<>();
		for (LayoutNode child : node.children) {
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
			sizes.add(size);
			scaled.add(new double[] { size[0] * custScale(child, true), size[1] * custScale(child, false) });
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
		return new Measure(scaled, total, cross, spacing, stated);
	}

	private static boolean flowsHorizontally(LayoutNode node) {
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
	private static double bisect(LayoutNode node, Box box, boolean horizontal, boolean crossLimited) {
		double along = horizontal ? box.w : box.h;
		double across = horizontal ? box.h : box.w;
		return bisect(mid -> fits(measure(node, box, horizontal, mid, false), along, across, crossLimited));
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
		double lo = bisect(node, box, horizontal, crossLimited);
		// a scale too small to draw (under 1 EMU along the run) fits nowhere
		if (lo * along < 1.0 / 12700) {
			lo = 0;
		}
		if (lo == 0 && crossLimited) {
			// a thickness that shrinks only to a floor still too thick: fit along the flow alone
			lo = bisect(node, box, horizontal, false);
			if (lo * along < 1.0 / 12700) {
				lo = 0;
			}
		}
		Measure fitted = measure(node, box, horizontal, lo, false);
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
				fitted = measure(node, box, horizontal, lo, false);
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
			fitted = measure(node, box, horizontal, lo, false);
		}
		return fitted;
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
			fitted = new Measure(stepped, fitted.total * RULE_LIN_STEP, fitted.cross, fitted.spacing * RULE_LIN_STEP, fitted.stated);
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
			double thickness = child.ruleUnheld ? grown : Math.min(grown, slot != null ? band : across);
			double crossOffset = bandOffset + (horizontal
					? alignOffset(band - thickness, node.alg.param("nodeVertAlign"), "t", "b")
					: alignOffset(band - thickness, node.alg.param("nodeHorzAlign"), "l", "r"));
			double start = reverse ? along - cursor - length : cursor;
			child.box = horizontal ? new Box(box.x + start, box.y + crossOffset, length, thickness)
					: new Box(box.x + crossOffset, box.y + start, thickness, length);
			child.linFitted = AlgHier.isHier(child);
			double[] st = fitted.stated.get(i);
			child.slot = st == null ? null : child.box;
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

	/** The length along the flow of the slot after child i (else before it): its transition's. */
	private static double neighbourSlot(Measure fitted, int i, boolean horizontal) {
		int j = i + 1 < fitted.sizes.size() ? i + 1 : i - 1;
		if (j < 0) {
			return 0;
		}
		double[] s = fitted.sizes.get(j);
		return horizontal ? s[0] : s[1];
	}

	/** custLinFactX/Y and custLinFactNeighborX/Y: the node moved, kept inside the run's box. */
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
		b.x = Math.max(box.x, Math.min(b.x + dx, box.x + box.w - b.w));
		b.y = Math.max(box.y, Math.min(b.y + dy, box.y + box.h - b.h));
	}
}
