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
    src/core/diagram/engine/font-search.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0. Changed by Plutext: a size derived from another node's is taken to the whole
    point below for the fit check; with no text measure there is no search.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Constraint;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Rule;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;
import org.docx4j.chart.render.smartart.layout.LayoutNode.EqualityGroup;

/**
 * Text-driven font search (ECMA-376 Part 1, 21.4.2): where a node's geometry depends on its text's
 * size (a child's h declared as fact x primFontSz, a tx node that grows to fit its text), the size
 * decides the layout, so it can't be fitted after it. The addressed nodes start at their
 * primFontSz constraint (65 pt) and step down a whole point at a time, to the primFontSz rule's
 * val, until the whole subtree fits: every text its (perhaps grown) box, and nothing out of the
 * node. Vertical Bullet List: 5 items in 400 pt fit at 46 pt. Only the outermost font-driven node
 * searches.
 */
final class FontSearch {

	private FontSearch() {
	}

	private static final Set<String> LENGTHS = new HashSet<>(
			Arrays.asList("w", "h", "l", "t", "r", "b", "ctrX", "ctrY", "sibSp", "sp"));

	/**
	 * How far a descendant may reach past the searching node's box: points. Word's round cr082-vlist
	 * (v1-custom-09): rows 0.04 pt past their frame at 60 pt don't fit, Word takes 59; was 0.5.
	 */
	private static final double SPILL_TOLERANCE_PT = 0.01;

	/** The search a node runs: its rule and the nodes whose size it picks. */
	static final class Plan {
		final Rule rule;
		final List<LayoutNode> targets;
		final LayoutContext context;

		Plan(Rule rule, List<LayoutNode> targets, LayoutContext context) {
			this.rule = rule;
			this.targets = targets;
			this.context = context;
		}
	}

	private static Rule fontRule(LayoutNode node) {
		for (Rule r : node.rules) {
			if ("primFontSz".equals(r.type) && !"self".equals(r.rel) && Double.isFinite(r.val)) {
				return r;
			}
		}
		return null;
	}

	private static boolean hasFontLength(LayoutNode node) {
		for (LayoutNode n : node.flatten()) {
			for (Constraint c : n.constraints) {
				if (LENGTHS.contains(c.type) && Constraints.FONT_TYPES.contains(c.refType)) {
					return true;
				}
			}
		}
		return false;
	}

	/** The search {@code node} should run, or null. */
	static Plan plan(LayoutNode node) {
		LayoutContext context = LayoutContext.of(node);
		if (context == null || context.measure == null || context.searchDepth > 0) {
			return null;
		}
		Rule rule = fontRule(node);
		if (rule == null || !hasFontLength(node)) {
			return null;
		}
		List<LayoutNode> targets = Constraints.related(node, rule.rel, rule.forName, rule.ptType);
		return targets.isEmpty() ? null : new Plan(rule, targets, context);
	}

	private static int startSize(List<LayoutNode> targets) {
		double start = Double.POSITIVE_INFINITY;
		for (LayoutNode t : targets) {
			Double v = t.values.get("primFontSz");
			double size = v != null ? v : TextFit.DEFAULT_START_PT;
			Double cap = t.maxValues.get("primFontSz");
			if (cap != null && cap > 0) {
				size = Math.min(size, cap);
			}
			start = Math.min(start, size);
		}
		return Math.max(1, (int) Math.floor((Double.isFinite(start) ? start : TextFit.DEFAULT_START_PT) + 1e-9));
	}

	/** Whether the subtree holds every text and stays inside the node's box. */
	private static boolean fits(LayoutNode node, LayoutContext context) {
		Box box = node.box;
		if (box == null) {
			return true;
		}
		for (LayoutNode n : node.flatten()) {
			Box b = n.box;
			if (b == null || "conn".equals(n.algType()) || !(b.w > 0) || !(b.h > 0)) {
				continue;
			}
			if (b.x < box.x - SPILL_TOLERANCE_PT || b.y < box.y - SPILL_TOLERANCE_PT
					|| b.x + b.w > box.x + box.w + SPILL_TOLERANCE_PT || b.y + b.h > box.y + box.h + SPILL_TOLERANCE_PT) {
				return false;
			}
			// a run's child hand-scaled past the run across its flow fits at no size: Vertical Bullet List's parentText at
			// custScaleX 101 % or more takes the search to its floor, 5 pt (Word's rounds cr082-edit vList2-04, cr082-open
			// op09-06 and -07); the box itself is held to the run (AlgLinear.arrange)
			Box frame = n.root().box;
			if (n.linCross != null && n.parent != null && "lin".equals(n.parent.algType()) && frame != null) {
				// against the diagram's frame, as the thickness is held (AlgLinear.arrange): Vertical Box List's parentText
				// at custScaleY 150 % spills out of its row and the search settles at 28 pt (round cr082-open, op10-03)
				double across = AlgLinear.flowsHorizontally(n.parent) ? frame.h : frame.w;
				if (n.linCross > across + SPILL_TOLERANCE_PT) {
					return false;
				}
			}
			Double font = LayoutFont.of(n);
			NodeText text = font == null ? null : context.textOf(n);
			// a custom shape's text takes no part in the search (its size is the data's): Vertical Bullet List's parents
			// custom at 20 to 44 pt give one and the same column, the rows at the children's fitted size (Word's round
			// cr082-open2, q05-02 to -05)
			if (text != null && !text.customShape()) {
				// a hand-scaled node's text against the box it grew before the scale (TextGrow: grown so that the scaled
				// box holds the text with no slack, which the fit's own slack would fail)
				Box grown = n.laidOut != null ? n.laidOut : b;
				double[] tb = SmartArtLayout.textRectSize(n, grown.w, grown.h);
				int size = text.sizeAt(font);
				if (!TextFit.fitsAt(n, text, size, tb[0], tb[1], context.measure, ref -> {
					Double f = LayoutFont.of(ref);
					return f == null ? null : (int) Math.floor(f + 1e-9);
				})) {
					return false;
				}
			}
		}
		return true;
	}

	/** Record each size text grew a node to, and equalise growth across equ size groups. */
	private static void recordGrowth(LayoutNode node) {
		List<LayoutNode> nodes = node.flatten();
		for (LayoutNode n : nodes) {
			// the floor is a constraint's height, before the node's hand scale (custScaleY): Word's round
			// cr082-vlist, parentText at 150 %, else scaled twice
			double cs = AlgLinear.custScale(n, false);
			Double grown = n.box == null ? null : cs > 0 ? n.box.h / cs : n.box.h;
			if (grown != null && TextGrow.canGrow(n, "h") && (n.growFloorH == null || grown > n.growFloorH)) {
				n.growFloorH = grown;
			}
		}
		for (LayoutNode n : nodes) {
			for (EqualityGroup g : n.groups) {
				if (!"h".equals(g.type) && !"w".equals(g.type)) {
					continue;
				}
				boolean h = "h".equals(g.type);
				Double largest = null;
				for (LayoutNode m : g.members) {
					Double f = h ? m.growFloorH : m.growFloorW;
					if (f != null && (largest == null || f > largest)) {
						largest = f;
					}
				}
				if (largest == null) {
					continue;
				}
				for (LayoutNode m : g.members) {
					if (h) {
						m.growFloorH = largest;
					} else {
						m.growFloorW = largest;
					}
				}
			}
		}
	}

	/** Forget the last candidate's growth and bounds (the node's own come from above and stay). */
	private static void resetCandidate(LayoutNode node) {
		for (LayoutNode n : node.flatten()) {
			n.growFloorW = null;
			n.growFloorH = null;
			if (n != node) {
				n.minValues.clear();
				n.maxValues.clear();
			}
		}
	}

	/** Lay {@code node} out at the largest whole point its font rule allows that fits. */
	static void layout(LayoutNode node, Plan plan, Runnable layoutOnce) {
		layoutOnce.run();
		int start = startSize(plan.targets);
		int floor = Math.max(1, Math.min(start, (int) Math.ceil(plan.rule.val - 1e-9)));
		plan.context.searchDepth++;
		try {
			for (int size = start; size >= floor; size--) {
				for (LayoutNode t : plan.targets) {
					t.forcedFontPt = (double) size;
				}
				resetCandidate(node);
				// once to size every box (and learn the bounds it declares), then again so boxes placed
				// from a grown or capped one see its final size
				layoutOnce.run();
				recordGrowth(node);
				layoutOnce.run();
				if (size == floor || fits(node, plan.context)) {
					return;
				}
			}
		} finally {
			plan.context.searchDepth--;
		}
	}
}
