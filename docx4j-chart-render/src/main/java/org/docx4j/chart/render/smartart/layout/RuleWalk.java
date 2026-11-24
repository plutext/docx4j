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
 * sections 12 to 14, Word's rounds cr082-scaleaxes, -grow, -scale, -handedits, -lin, -rulewalk and
 * -rulewalk2).
 *
 * <p>The size rule's range is 32 steps from the node's size constraint's value to the rule's fact
 * times the constraint's reference: Basic Process's h = 0.6 w to 1.5 w, each step 0.9 w / 32 (3/64
 * of the ungrown height); Vertical Process's w = 1.8 h to 4 h, each 2.2 h / 32. One k for the nodes
 * of one name, the drawn size base x (1 + k step) x the hand scale across, the lin's fit unchanged.
 * Where no node is hand-scaled across the run, Word takes the largest size up to the first rule's
 * that some step holds, every node held to the run's box, at the fewest steps; a step past the box
 * is held to it (it fills the box). The text is then fitted in the grown box, 18 pt at most.</p>
 *
 * <p>Rows hand-scaled across (findings section 14, round cr082-rulewalk2): where a scaled node holds
 * the text, or every node is scaled alike, Word runs that search on the unscaled geometry (the text
 * at the width before the hand scale along, the height the constraint's) and fits the text in the
 * drawn box at the step it found; two clauses, measured on both sides: the first rule's size at one
 * drawn step is taken where the unscaled box holds it ungrown (two are never taken), and one step
 * that gains nothing where the unscaled node is already held by the box and the held box would give
 * a larger size. Where the first node is scaled and its text is short, the row grows for the first
 * rule's size in the unscaled geometry, unbounded by the box: drawn as it is where the first node's
 * height stays within the box (the others then stand past it), else every node is filled to its hand
 * scale times the box; where a node reaches or passes the box, the lin's fit then steps down
 * 1023/1024 (measured, its cause open). Where another node is scaled, its text short, the plain
 * search.</p>
 *
 * <p>Not converged (section 14): tall boxes with the text in a scaled node (Word stops at fewer
 * steps than the unscaled walk); the fill's reference node where every node is scaled differently
 * (one diagram); a node scaled wider (custScaleX above 1), whose text Word wraps at neither width;
 * the 32nd step itself (31 is the most seen). Unmeasured: custom-sized text (left as fitted); a row
 * whose text doesn't fit even at the last rule's size ungrown.</p>
 */
final class RuleWalk {

	private RuleWalk() {
	}

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RuleWalk.class);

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
		/** The hand scale across the lin (custScaleY under a horizontal lin). */
		final double scaleY;
		/** The hand scale along the lin (custScaleX under a horizontal lin). */
		final double scaleX;
		/** The size across before growth and before the hand scale across: the constraint's value. */
		final double base;

		Member(Shape shape, NodeText text, double drawn, double scaleY, double scaleX) {
			this.shape = shape;
			this.node = shape.textNode;
			this.text = text;
			this.drawn = drawn;
			this.scaleY = scaleY;
			this.scaleX = scaleX;
			this.base = scaleY > 0 ? drawn / scaleY : drawn;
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
			members.add(new Member(s, text, drawn, sy, sx));
			f0 = Math.min(f0, s.fontPt);
		}
		if (members.isEmpty() || f0 >= walk.firstFloor) {
			return false; // rule 1 holds
		}
		for (Member m : members) {
			if (!fitsAt(m, f0, m.drawn, measure, refSize)) {
				return false; // nothing fits ungrown, not even the last rule's size: unmeasured
			}
		}
		// a row's hand scale is its members' (the nodes with text): a textless node scaled across grows
		// with its row, held to the box (unmeasured)
		boolean unscaled = true;
		boolean anyUnscaled = false;
		boolean scaledShort = true;
		for (Member m : members) {
			boolean one = Math.abs(m.scaleY - 1) < 1e-9;
			unscaled &= one;
			anyUnscaled |= one;
			if (!one && !fitsAt(m, walk.firstFloor, m.drawn, measure, refSize)) {
				scaledShort = false; // a hand-scaled node holds text that doesn't fit the first rule ungrown
			}
		}
		if (unscaled || anyUnscaled && scaledShort && Math.abs(members.get(0).scaleY - 1) < 1e-9) {
			// a node held to the box already: nothing grows
			if (!allowed(members, walk, 0, across)) {
				return false;
			}
			// no hand scale across (or the scaled nodes' text short and the first node unscaled: rw7-mixed
			// 05/06/13/14): the largest size up to the first rule's that some step holds, at the fewest
			// steps, each node held to the box (round cr082-rulewalk rw1 and rw3: the box's refusal leaves
			// the most it allows, an overshooting step fills it)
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
		if (anyUnscaled && scaledShort) {
			// the first node hand-scaled across, its text short, the text in unscaled nodes (rounds
			// cr082-rulewalk rw4 and -rulewalk2 rw7-mixed): the first rule's size at its step in the unscaled
			// geometry, unbounded by the box; taken where the first node's drawn height at that step is
			// within the box, the other nodes then standing past it (rw4-04: 119 pt in 73); else the fill:
			// every node its hand scale times the box, the text fitted in it. The lin's fit is then one grid
			// step smaller where a node reaches or passes the box (lead 1; LayoutNode.ruleLinStep).
			Integer k = stepsUnscaled(members, walk, walk.firstFloor, Double.POSITIVE_INFINITY, measure, refSize);
			Member head = members.get(0);
			if (k != null && head.drawn * (1 + k * walk.step) <= across + 1e-6) {
				if (log.isDebugEnabled()) {
					log.debug(String.format(java.util.Locale.ROOT, "rule walk %s: first node scaled, %d at k %d unheld, box %.3f",
							first.name, walk.firstFloor, k, across));
				}
				boolean past = false;
				for (Member m : members) {
					past |= m.drawn * (1 + k * walk.step) > across + 1e-6;
				}
				return k > 0 && apply(row, walk, k, true, past);
			}
			return fill(row, walk, across, 1);
		}
		// a hand-scaled node holds the text (every node scaled alike, or the scaled node the one whose
		// text binds; rounds cr082-scaleaxes pc1/pc3, -rulewalk rw2, -rulewalk2 rw6, rw7-long, rw7-mixed
		// 01/02/09/10): the step is the unscaled geometry's (the text at the unscaled width, the height
		// the constraint's, held to the box); the text is then fitted in the drawn box. Measured short of
		// this in tall boxes (rw6-14/15, rw7-long 05-08, rw4-05/10/15): not converged.
		int kU = 0;
		int fU = f0;
		boolean found = false;
		for (int size = walk.firstFloor; size > 0 && !found; size--) {
			for (int k = 0; k <= MAX_STEPS; k++) {
				boolean all = true;
				for (Member m : members) {
					if (!fitsAtUnscaled(m, size, Math.min(m.base * (1 + k * walk.step), across), measure, refSize)) {
						all = false;
						break;
					}
				}
				if (all) {
					kU = k;
					fU = size;
					found = true;
					break;
				}
			}
		}
		int k = kU;
		if (kU == 0 && fU >= walk.firstFloor && allowed(members, walk, 1, across)) {
			// the first rule holds unscaled and the drawn box misses it by one step: that step (rw2-scaley
			// 03 and 13, sc5-11; two steps are not taken, rw6-01 to 04)
			boolean one = true;
			for (Member m : members) {
				one &= fitsAt(m, walk.firstFloor, m.drawn * (1 + walk.step), measure, refSize);
			}
			if (one) {
				k = 1;
			}
		}
		if (kU == 0 && allowed(members, walk, 1, across)) {
			// the unscaled node held by the box and the size the held box gives above the drawn box's:
			// one step, gaining nothing (rw6-18/19 and pc1-03/06/09/11 take it, rw6-16/17 don't)
			boolean held = true;
			for (Member m : members) {
				held &= m.base > across + 1e-6;
			}
			if (held) {
				for (int size = walk.firstFloor; size > f0; size--) {
					boolean all = true;
					for (Member m : members) {
						all &= fitsAtUnscaled(m, size, across, measure, refSize);
					}
					if (all) {
						k = 1;
						break;
					}
				}
			}
		}
		Member head = members.get(0);
		if (head.drawn * (1 + k * walk.step) > across + 1e-6) {
			// the first node's drawn height past the box: the row held so that it fills the box, the others
			// following it (pc2-cross-01: the third node, scaled larger, stands past the box)
			return fill(row, walk, across, anyUnscaled ? 1 : head.scaleY);
		}
		if (log.isDebugEnabled()) {
			log.debug(String.format(java.util.Locale.ROOT, "rule walk %s: scaled row, fits ungrown at %d, unscaled walk %d at k %d, k %d, box %.3f",
					first.name, f0, fU, kU, k, across));
		}
		return k > 0 && apply(row, walk, k);
	}

	/**
	 * The fill: every node of the row drawn at its hand scale across times the box over the reference's
	 * scale ({@code refScale}: 1 where an unscaled node sets it, the first node's where every node is
	 * scaled), unheld; the lin's run one grid step smaller; its text capped at the first rule's size; true.
	 */
	private static boolean fill(List<Shape> row, Walk walk, double across, double refScale) {
		for (Shape s : row) {
			LayoutNode n = s.textNode;
			n.ruleFill = across / refScale;
			n.ruleUnheld = true;
			n.ruleCapPt = walk.firstFloor;
			n.parent.ruleLinStep = true;
		}
		return true;
	}

	/** Every node of the row grown by k steps, its text capped at the first rule's size; true. */
	private static boolean apply(List<Shape> row, Walk walk, int k) {
		return apply(row, walk, k, false, false);
	}

	/** As {@link #apply(List, Walk, int)}; {@code unheld} draws the growth past the box, {@code linStep} refits the lin one grid step smaller. */
	private static boolean apply(List<Shape> row, Walk walk, int k, boolean unheld, boolean linStep) {
		double g = 1 + k * walk.step;
		for (Shape s : row) {
			s.textNode.ruleGrowth = g;
			s.textNode.ruleCapPt = walk.firstFloor;
			s.textNode.ruleUnheld = unheld;
			if (linStep) {
				s.textNode.parent.ruleLinStep = true;
			}
		}
		return true;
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
			b.get(i).ruleUnheld = a.get(i).ruleUnheld;
			b.get(i).ruleFill = a.get(i).ruleFill;
			b.get(i).ruleLinStep = a.get(i).ruleLinStep;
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

	/**
	 * As {@link #fitsAt}, in the unscaled geometry: the box along the lin before the hand scale along
	 * it, {@code acrossU} the size across before the hand scale across. The width is never narrower
	 * than the drawn one: in a node scaled wider Word wraps at neither width (findings section 14,
	 * not converged), and the drawn width keeps rw2-scaley-19 and -20 as Word draws them.
	 */
	private static boolean fitsAtUnscaled(Member m, int size, double acrossU, TextMeasure measure, Function<LayoutNode, Integer> refSize) {
		boolean horizontal = m.node.parent == null || horizontal(m.node.parent);
		double along = (horizontal ? m.node.box.w : m.node.box.h) / (m.scaleX > 0 ? Math.min(m.scaleX, 1) : 1);
		double[] tb = horizontal ? SmartArtLayout.textRectSize(m.node, along, acrossU)
				: SmartArtLayout.textRectSize(m.node, acrossU, along);
		return TextFit.fitsAt(m.node, m.text, size, tb[0], tb[1], measure, refSize);
	}

	/** The fewest steps at which every member's text fits at {@code size} in the unscaled geometry held to {@code across}, or null. */
	private static Integer stepsUnscaled(List<Member> members, Walk walk, int size, double across, TextMeasure measure,
			Function<LayoutNode, Integer> refSize) {
		for (int k = 0; k <= MAX_STEPS; k++) {
			boolean all = true;
			for (Member m : members) {
				if (!fitsAtUnscaled(m, size, Math.min(m.base * (1 + k * walk.step), across), measure, refSize)) {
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
}
