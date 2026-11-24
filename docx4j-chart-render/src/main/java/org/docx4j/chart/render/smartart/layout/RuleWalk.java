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
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Rule;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;
import org.docx4j.chart.render.smartart.layout.SmartArtLayout.Shape;
import org.docx4j.chart.render.smartart.layout.SmartArtLayout.TextMeasure;

/**
 * A rule list that grows a node between two font rules (ECMA-376 Part 1, 21.4.2.20: the rules are
 * tried in order). Basic Process's node states primFontSz 18, h fact 1.5, primFontSz 5, h INF;
 * Vertical Process's primFontSz 18, w fact 4, primFontSz 5. Where the text doesn't fit at 18 pt,
 * Word makes the node larger across the run before it shrinks the text below 18 (phase 5 findings
 * sections 12 and 13, Word's rounds cr082-scaleaxes, -grow, -scale, -handedits, -lin and -rulewalk).
 *
 * <p>The size rule's range is 32 steps from the node's size constraint's value to the rule's fact
 * times the constraint's reference: Basic Process's h = 0.6 w to 1.5 w, each step 0.9 w / 32 (3/64
 * of the ungrown height); Vertical Process's w = 1.8 h to 4 h, each 2.2 h / 32. One k for the nodes
 * of one name, the drawn size base x (1 + k step) x the hand scale across, the lin's fit unchanged.
 * Where no node is hand-scaled across the run, Word takes the largest size up to the first rule's
 * that some step holds, every node held to the run's box, at the fewest steps; a step past the box
 * is held to it (it fills the box). The text is then fitted in the grown box, 18 pt at most.</p>
 *
 * <p>Fitted, not converged (findings sections 12 and 13): a row hand-scaled across below 1 grows to
 * the band above the size that fits ungrown (the sizes whose text keeps its line count), takes one
 * step where the box refuses that (and none where 0.6 x the drawn width passes the box, he2-04),
 * and grows for 18 pt only where one step holds it; a row whose nodes' scales across differ takes
 * one step at most (Word fills the box there, and the lin's fit steps down 1023/1024, unported).
 * Unmeasured: a size above the ungrown fit whose text is wider than its box at any height (no growth
 * taken); a row whose text doesn't fit even at the last rule's size ungrown (left as fitted).</p>
 */
final class RuleWalk {

	private RuleWalk() {
	}

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RuleWalk.class);

	/**
	 * Where one size's text needs this much more height per point of its size (points per point) than
	 * the size below, a line was added: the band ends (Word's growth target). Inside a band the height
	 * a node's text needs is its size times a constant (he1-process1-scale-01: 4.146 from 14 to 17 pt;
	 * pc1-survey-01: 5.313 from 13 to 15); a line adds 1.17 or more (2.98 to 4.15, 4.15 to 5.31).
	 * Per point, so that a wide node's added line isn't read as inside the band.
	 */
	static final double BAND_JUMP = 0.5;

	/**
	 * The size rule's range is 32 steps from the constraint's value to the rule's fact times the
	 * constraint's reference (Basic Process: 0.6 w to 1.5 w; Vertical Process: 1.8 h to 4 h): no
	 * step past the 32nd (round cr082-rulewalk: k 31 taken, 34 and 39 never).
	 */
	private static final int MAX_STEPS = 32;

	/** A node's walk: the first font rule's size and a step (of the ungrown size across the lin). */
	static final class Walk {
		final int firstFloor;
		final double step;
		final boolean horizontal;

		Walk(int firstFloor, double step, boolean horizontal) {
			this.firstFloor = firstFloor;
			this.step = step;
			this.horizontal = horizontal;
		}
	}

	/**
	 * The walk {@code node}'s own rules state (a finite size fact across its lin between two font
	 * rules) and its size constraint across, or null.
	 */
	static Walk of(LayoutNode node) {
		LayoutNode lin = node.parent;
		if (!"tx".equals(node.algType()) || lin == null || !"lin".equals(lin.algType())) {
			return null;
		}
		boolean horizontal = horizontal(lin);
		String across = horizontal ? "h" : "w";
		String along = horizontal ? "w" : "h";
		Double first = null;
		Double fact = null;
		for (Rule r : node.rules) {
			if (!"self".equals(r.rel) || r.forName != null) {
				continue;
			}
			if ("primFontSz".equals(r.type) && Double.isFinite(r.val)) {
				if (first == null) {
					first = r.val;
				} else if (fact != null && r.val < first) {
					// the constraint the rule relaxes: across = constraintFact x along; the rule lets
					// it reach fact x along, in 32 steps
					Double c = sizeFact(node, across, along);
					return c != null && fact > c ? new Walk((int) Math.ceil(first - 1e-9), (fact / c - 1) / 32, horizontal) : null;
				}
			} else if (across.equals(r.type) && first != null && fact == null && Double.isNaN(r.val)
					&& Double.isFinite(r.fact) && r.fact > 1) {
				fact = r.fact;
			}
		}
		return null;
	}

	/**
	 * The fact of the constraint sizing {@code node} across the lin from its own size along it: its
	 * own ({@code h refType=w}, Basic Process; {@code w refType=h}, Vertical Process) or its parent's
	 * for it ({@code for=ch}, by name or point type, the reference the node itself); the own one
	 * first. A bound ({@code op} lte or gte) is not the size. Null without one.
	 */
	private static Double sizeFact(LayoutNode node, String across, String along) {
		for (LayoutDefinition.Constraint c : node.constraints) {
			if (sizes(c, across, along) && "self".equals(c.rel) && c.forName == null && "self".equals(c.refFor)) {
				return c.fact;
			}
		}
		for (LayoutDefinition.Constraint c : node.parent.constraints) {
			if (sizes(c, across, along) && "ch".equals(c.rel) && "ch".equals(c.refFor)
					&& (c.forName != null ? node.name.equals(c.forName) : !"all".equals(c.ptType) && Axis.matches(node.point, c.ptType))
					&& (c.refForName != null ? node.name.equals(c.refForName) : Axis.matches(node.point, c.refPtType))) {
				return c.fact;
			}
		}
		return null;
	}

	private static boolean sizes(LayoutDefinition.Constraint c, String across, String along) {
		return across.equals(c.type) && along.equals(c.refType) && ("none".equals(c.op) || "equ".equals(c.op))
				&& Double.isFinite(c.fact) && c.fact > 0;
	}

	private static boolean horizontal(LayoutNode lin) {
		String dir = lin.alg.param("linDir");
		return dir == null || "fromL".equals(dir) || "fromR".equals(dir);
	}

	private static final class Member {
		final Shape shape;
		final LayoutNode node;
		final NodeText text;
		/** The drawn size across the run before growth: base x the hand scale across. */
		final double drawn;
		/** The node's constraint size across (before its hand scale) times its hand scale along: the gate's measure. */
		final double gate;
		/** The hand scale across the lin (custScaleY under a horizontal lin). */
		final double scaleY;

		Member(Shape shape, NodeText text, double drawn, double gate, double scaleY) {
			this.shape = shape;
			this.node = shape.textNode;
			this.text = text;
			this.drawn = drawn;
			this.gate = gate;
			this.scaleY = scaleY;
		}
	}

	/**
	 * Grow the nodes whose walk passes its first font rule; true where a node grew (the tree is then
	 * to be laid out and its text fitted again).
	 */
	static boolean grow(List<Shape> shapes, TextMeasure measure) {
		Map<LayoutNode, Integer> sizes = new IdentityHashMap<>();
		for (Shape s : shapes) {
			if (s.textNode != null && s.fontPt != null) {
				sizes.put(s.textNode, s.fontPt);
			}
		}
		Function<LayoutNode, Integer> refSize = sizes::get;
		// a row: the nodes of one name under one lin
		Map<LayoutNode, Map<String, List<Shape>>> rows = new LinkedHashMap<>();
		for (Shape s : shapes) {
			if (s.textNode != null && s.textNode == s.node && of(s.textNode) != null) {
				rows.computeIfAbsent(s.textNode.parent, x -> new LinkedHashMap<>())
						.computeIfAbsent(s.textNode.name, x -> new ArrayList<>()).add(s);
			}
		}
		boolean grew = false;
		for (Map<String, List<Shape>> byName : rows.values()) {
			for (List<Shape> row : byName.values()) {
				grew |= growRow(row, measure, refSize);
			}
		}
		return grew;
	}

	private static boolean growRow(List<Shape> row, TextMeasure measure, Function<LayoutNode, Integer> refSize) {
		LayoutNode first = row.get(0).textNode;
		Walk walk = of(first);
		LayoutNode lin = first.parent;
		Box frame = lin.slot != null ? lin.slot : lin.box;
		if (walk == null || frame == null) {
			return false;
		}
		// the run's box across the flow, as AlgLinear.arrange holds a node to it (a nested run's slot)
		double across = walk.horizontal ? frame.h : frame.w;
		int f0 = Integer.MAX_VALUE;
		List<Member> members = new ArrayList<>();
		for (Shape s : row) {
			if (s.customText || s.textNode.linCross == null || s.textNode.box == null) {
				return false;
			}
			NodeText text = s.fontPt == null ? null : NodeText.of(s.paramsNode, s.points, s.textNode);
			if (text == null || text.isEmpty()) {
				continue; // grows with its row, but has no text to hold
			}
			double sy = AlgLinear.custScale(s.textNode, !walk.horizontal);
			double sx = AlgLinear.custScale(s.textNode, walk.horizontal);
			double drawn = s.textNode.linCross;
			double base = sy > 0 ? drawn / sy : drawn;
			members.add(new Member(s, text, drawn, base * sx, sy));
			f0 = Math.min(f0, s.fontPt);
		}
		if (members.isEmpty() || f0 >= walk.firstFloor) {
			return false; // rule 1 holds
		}
		// a node held to the box already: nothing grows
		if (!allowed(members, walk, 0, across)) {
			return false;
		}
		for (Member m : members) {
			if (!fitsAt(m, f0, m.drawn, measure, refSize)) {
				return false; // nothing fits ungrown, not even the last rule's size: unmeasured
			}
		}
		// a row's hand scale is its members' (the nodes with text): a textless node scaled across grows
		// with its row, held to the box (unmeasured)
		boolean unscaled = true;
		for (Member m : members) {
			unscaled &= Math.abs(m.scaleY - 1) < 1e-9;
		}
		if (unscaled) {
			// no hand scale across: the largest size up to the first rule's that some step holds, at the
			// fewest steps, each node held to the box (round cr082-rulewalk rw1 and rw3: the box's refusal
			// leaves the most it allows, an overshooting step fills it)
			for (int size = walk.firstFloor; size > f0; size--) {
				for (int k = 0; k <= MAX_STEPS; k++) {
					boolean all = true;
					for (Member m : members) {
						if (!fitsAt(m, size, Math.min(m.drawn * (1 + k * walk.step), across), measure, refSize)) {
							all = false;
							break;
						}
					}
					if (all) {
						if (log.isDebugEnabled()) {
							log.debug(String.format(java.util.Locale.ROOT, "rule walk %s: fits ungrown at %d, reaches %d at k %d, box %.3f",
									first.name, f0, size, k, across));
						}
						return k > 0 && apply(row, walk, k);
					}
				}
			}
			return false;
		}
		double[][] needs = new double[members.size()][];
		for (int i = 0; i < members.size(); i++) {
			needs[i] = new double[walk.firstFloor + 1];
			for (int size = f0 + 1; size <= walk.firstFloor; size++) {
				needs[i][size] = need(members.get(i), size, measure, refSize);
			}
		}
		int target = bandTop(f0, walk.firstFloor, needs);
		boolean reachable = true;
		for (double[] n : needs) {
			reachable &= Double.isFinite(n[target]);
		}
		// a size above the fit too wide for its box at any height: no step gains it (unmeasured)
		if (!reachable) {
			return false;
		}
		// the band's top past the range's 32 steps: the box's refusal below still leaves one step where
		// the box is shorter than the range; in a box that holds the whole range, none (unmeasured)
		Integer k = steps(members, walk, target, measure, refSize);
		if (k == null && allowed(members, walk, MAX_STEPS, across)) {
			return false;
		}
		boolean gate = true;
		boolean scaledDown = false;
		boolean mixed = false;
		for (Member m : members) {
			gate &= m.gate <= across + 1e-6;
			scaledDown |= m.scaleY < 1 - 1e-9;
			mixed |= Math.abs(m.scaleY - members.get(0).scaleY) > 1e-9;
		}
		if (k == null || !allowed(members, walk, k, across)) {
			// the box refuses the target: one step where it fits, and where 0.6 x the drawn width is
			// inside the box (he2-04, which takes none, has room for two), else none
			k = gate && allowed(members, walk, 1, across) ? 1 : 0;
		}
		if (mixed) {
			// a row whose nodes are scaled differently across: one step at most (pc3-tall-01; not converged)
			k = Math.min(k, 1);
		} else if (scaledDown && target == walk.firstFloor && k > 1) {
			// scaled below 1 across, growing for the first rule's size: only where one step holds it
			// (sc5-11 one step; he1-10 and sc5-09, four wanted, none taken; not converged)
			k = 0;
		}
		if (log.isDebugEnabled()) {
			log.debug(String.format(java.util.Locale.ROOT, "rule walk %s: fits ungrown at %d, band to %d, k %d, box %.3f",
					first.name, f0, target, k, across));
		}
		return k > 0 && apply(row, walk, k);
	}

	/** Every node of the row grown by k steps, its text capped at the first rule's size; true. */
	private static boolean apply(List<Shape> row, Walk walk, int k) {
		double g = 1 + k * walk.step;
		for (Shape s : row) {
			s.textNode.ruleGrowth = g;
			s.textNode.ruleCapPt = walk.firstFloor;
		}
		return true;
	}

	/**
	 * The band's top: from the size above the ungrown fit ({@code f0}), up to {@code cap}, while no
	 * member's text adds a line ({@link #BAND_JUMP}); {@code needs[member][size]} the height (points)
	 * its text needs at that size, infinite where no height holds it.
	 */
	static int bandTop(int f0, int cap, double[][] needs) {
		int target = f0 + 1;
		while (target < cap) {
			for (double[] n : needs) {
				double a = n[target], b = n[target + 1];
				if (!Double.isFinite(a) || !Double.isFinite(b) || b / (target + 1) - a / target > BAND_JUMP) {
					return target;
				}
			}
			target++;
		}
		return target;
	}

	/**
	 * The growth {@code from}'s nodes took, onto the same nodes of a tree built again ({@code to}):
	 * false where the trees differ (then nothing is carried).
	 */
	static boolean carry(LayoutNode from, LayoutNode to) {
		List<LayoutNode> a = from.flatten();
		List<LayoutNode> b = to.flatten();
		if (a.size() != b.size()) {
			return false;
		}
		for (int i = 0; i < a.size(); i++) {
			if (!a.get(i).name.equals(b.get(i).name)) {
				return false;
			}
		}
		for (int i = 0; i < a.size(); i++) {
			b.get(i).ruleGrowth = a.get(i).ruleGrowth;
			b.get(i).ruleCapPt = a.get(i).ruleCapPt;
		}
		return true;
	}

	private static boolean allowed(List<Member> members, Walk walk, int k, double across) {
		for (Member m : members) {
			if (m.drawn * (1 + k * walk.step) > across + 1e-6) {
				return false;
			}
		}
		return true;
	}

	private static boolean fitsAt(Member m, int size, double across, TextMeasure measure, Function<LayoutNode, Integer> refSize) {
		boolean horizontal = m.node.parent == null || horizontal(m.node.parent);
		double[] tb = horizontal ? SmartArtLayout.textRectSize(m.node, m.node.box.w, across)
				: SmartArtLayout.textRectSize(m.node, across, m.node.box.h);
		return TextFit.fitsAt(m.node, m.text, size, tb[0], tb[1], measure, refSize);
	}

	/** The fewest steps at which every member's text fits at {@code size}, or null. */
	private static Integer steps(List<Member> members, Walk walk, int size, TextMeasure measure,
			Function<LayoutNode, Integer> refSize) {
		for (int k = 0; k <= MAX_STEPS; k++) {
			boolean all = true;
			for (Member m : members) {
				if (!fitsAt(m, size, m.drawn * (1 + k * walk.step), measure, refSize)) {
					all = false;
					break;
				}
			}
			if (all) {
				return k;
			}
		}
		return null;
	}

	/** The height (points) a member's text needs at {@code size}; infinite where no height up to 16 times its own holds it. */
	private static double need(Member m, int size, TextMeasure measure, Function<LayoutNode, Integer> refSize) {
		double hi = 16 * m.drawn;
		if (!fitsAt(m, size, hi, measure, refSize)) {
			return Double.POSITIVE_INFINITY;
		}
		double lo = 0;
		for (int i = 0; i < 40 && hi - lo > 1e-4; i++) {
			double mid = (lo + hi) / 2;
			if (fitsAt(m, size, mid, measure, refSize)) {
				hi = mid;
			} else {
				lo = mid;
			}
		}
		return hi;
	}
}
