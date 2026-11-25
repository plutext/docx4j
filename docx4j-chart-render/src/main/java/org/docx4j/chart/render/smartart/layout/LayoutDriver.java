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
    src/core/diagram/engine/layout-driver.ts, registry.ts and preferred-size.ts at commit
    9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright 2025-present pptx-viewer
    contributors, licensed under the Apache License, Version 2.0.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Constraint;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;

/**
 * Top-down layout. A node gets its box from its parent's algorithm, evaluates its own constraints
 * against that box (giving its children and descendants their preferred values), and runs its
 * algorithm to place its children, recursively. Connectors are placed last, once every shape they
 * join has its box.
 */
final class LayoutDriver {

	private LayoutDriver() {
	}

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(LayoutDriver.class);

	private static final Set<String> SELF_GEOMETRY = new HashSet<>(
			Arrays.asList("w", "h", "l", "t", "r", "b", "ctrX", "ctrY"));

	private static final int MAX_PASSES = 4;

	/**
	 * Evaluate {@code node}'s constraints with refW and refH as its own w and h, re-run until no
	 * value changes (a constraint may read one a later constraint sets). Self-scoped geometry is
	 * skipped: it sized the node for its parent and mustn't override the box the parent chose.
	 */
	static void evaluateWithReference(LayoutNode node, double refW, double refH) {
		for (int pass = 0; pass < MAX_PASSES; pass++) {
			node.groups = new ArrayList<>();
			node.values.put("w", refW);
			node.values.put("h", refH);
			String before = snapshot(node);
			for (Constraint c : node.constraints) {
				if ("self".equals(c.rel) && c.forName == null && SELF_GEOMETRY.contains(c.type)) {
					continue;
				}
				Constraints.apply(node, c);
			}
			node.values.put("w", refW);
			node.values.put("h", refH);
			node.selfRef = new double[] { refW, refH };
			if (pass > 0 && snapshot(node).equals(before)) {
				break;
			}
		}
	}

	private static String snapshot(LayoutNode node) {
		StringBuilder sb = new StringBuilder();
		for (LayoutNode n : node.flatten()) {
			for (Map.Entry<String, Double> e : new java.util.TreeMap<>(n.values).entrySet()) {
				sb.append(e.getKey()).append('=').append(String.format("%.4f", e.getValue())).append(',');
			}
			sb.append('|');
		}
		return sb.toString();
	}

	/** Every child takes the parent's whole box (tx, sp). */
	static void fillChildren(LayoutNode node) {
		if (node.box == null) {
			return;
		}
		for (LayoutNode c : node.children) {
			c.box = node.box.copy();
		}
	}

	static void arrange(LayoutNode node) {
		switch (node.algType()) {
		case "lin":
			AlgLinear.arrange(node);
			return;
		case "conn":
			AlgConnector.arrange(node);
			return;
		case "snake":
			AlgSnake.arrange(node);
			return;
		case "cycle":
			AlgCycle.arrange(node);
			return;
		case "pyra":
			AlgPyramid.arrange(node);
			return;
		case "hierRoot":
		case "hierChild":
			AlgHier.arrange(node);
			return;
		case "tx":
		case "sp":
			fillChildren(node);
			return;
		case "composite":
		default:
			AlgComposite.arrange(node);
		}
	}

	/** The algorithms this engine runs. */
	static final Set<String> SUPPORTED = new HashSet<>(Arrays.asList("lin", "conn", "tx", "sp", "composite", "snake",
			"cycle", "pyra", "hierRoot", "hierChild"));

	/**
	 * A pass run after the node's children and their subtrees are laid out, for a correction that
	 * needs a descendant's final box (pyra's pyraAcctRatio split and its bands' slopes).
	 */
	static void arrangePost(LayoutNode node) {
		if ("pyra".equals(node.algType())) {
			AlgPyramid.accentSplit(node);
			AlgPyramid.slopes(node);
		}
		if ("composite".equals(node.algType())) {
			AlgComposite.alignDrawn(node);
		}
	}

	static void layoutSubtree(LayoutNode node) {
		if (node.box == null) {
			return;
		}
		FontSearch.Plan plan = FontSearch.plan(node);
		if (plan != null) {
			FontSearch.layout(node, plan, () -> layoutSubtreeOnce(node));
			return;
		}
		layoutSubtreeOnce(node);
	}

	private static void layoutSubtreeOnce(LayoutNode node) {
		Box box = node.box;
		if (box == null) {
			return;
		}
		Constraints.refreshFromPlaced(node);
		evaluateWithReference(node, box.w, box.h);
		if ("conn".equals(node.algType())) {
			return; // routed once every shape it joins has its box
		}
		arrange(node);
		for (LayoutNode c : node.children) {
			if (c.box == null) {
				c.box = new Box(box.x, box.y, 0, 0);
			}
			layoutSubtree(c);
		}
		arrangePost(node);
		node.placed = true;
	}

	private static void connectors(LayoutNode node, List<LayoutNode> out) {
		if ("conn".equals(node.algType())) {
			out.add(node);
		}
		for (LayoutNode c : node.children) {
			connectors(c, out);
		}
	}

	/** Lay the tree out in a frame of {@code w} x {@code h} points. */
	static void layoutTree(LayoutNode root, double w, double h) {
		root.box = new Box(0, 0, w, h);
		layoutSubtree(root);
		AlgComposite.handMoves(root);
		List<LayoutNode> conns = new ArrayList<>();
		connectors(root, conns);
		for (LayoutNode c : conns) {
			AlgConnector.arrange(c);
			for (LayoutNode child : c.children) {
				layoutSubtree(child);
			}
		}
		if (log.isDebugEnabled()) {
			StringBuilder sb = new StringBuilder("tree:");
			dump(root, 0, sb);
			log.debug(sb.toString());
		}
	}

	private static void dump(LayoutNode n, int depth, StringBuilder sb) {
		sb.append('\n');
		for (int i = 0; i < depth; i++) {
			sb.append("  ");
		}
		sb.append(n);
		for (LayoutNode c : n.children) {
			dump(c, depth + 1, sb);
		}
	}

	// ---- preferred size

	static boolean isSelfSizeConstraint(Constraint c) {
		return "self".equals(c.rel) && ("w".equals(c.type) || "h".equals(c.type));
	}

	/**
	 * Re-apply {@code node}'s own self-scoped w and h constraints over what its ancestors gave it. A
	 * bare literal one only sets a default: it yields to a value a font search assigned.
	 */
	static void applySelfSizeConstraints(LayoutNode node) {
		for (Constraint c : node.constraints) {
			if (!isSelfSizeConstraint(c)) {
				continue;
			}
			boolean literal = "none".equals(c.refType) && "none".equals(c.op);
			if (literal && Constraints.fontAssigned(node, c.type)) {
				continue;
			}
			Constraints.apply(node, c);
		}
	}

	/** A child's size as an arranging algorithm sees it; an unset dimension is {@code fallback}. */
	static double[] preferredSize(LayoutNode child, double fallbackW, double fallbackH) {
		applySelfSizeConstraints(child);
		Double w = child.values.get("w");
		Double h = child.values.get("h");
		// text growth is bounded by the node's own lte constraints: Horizontal Bullet List's parTx may
		// grow to fit its label but not past 0.4 x w, where a second line shrinks the font instead
		double[] grown = TextGrow.grown(child, clamp(child, "w", w == null ? fallbackW : w),
				clamp(child, "h", h == null ? fallbackH : h));
		return new double[] { clamp(child, "w", grown[0]), clamp(child, "h", grown[1]) };
	}

	private static double clamp(LayoutNode node, String type, double value) {
		Double min = node.minValues.get(type);
		Double max = node.maxValues.get(type);
		double out = value;
		if (max != null && out > max) {
			out = max;
		}
		if (min != null && out < min) {
			out = min;
		}
		return out;
	}
}
