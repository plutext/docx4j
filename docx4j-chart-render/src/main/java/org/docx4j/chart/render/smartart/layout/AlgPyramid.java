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
    src/core/diagram/engine/alg-pyra.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;

/**
 * The pyra algorithm (ECMA-376 Part 1, 21.4.2): the content points stacked as bands of equal
 * height, band i's wide edge (i + 1) / n of the node's width, so the stack is a triangle;
 * linDir="fromT" points the apex down; sibSp spaces the bands. Each band's box is the bounding box
 * of its trapezoid, which the band's own shape draws.
 *
 * <p>The node pyraLvlNode names (level) has its self-scoped literal w and h dropped (Basic Pyramid
 * states h val="500" and w val="1" on it, which Word ignores), so the composite's fill decides its
 * size.</p>
 *
 * <p>pyraAcctRatio (stated where a point has a child): after the bands' subtrees are laid out,
 * every band's own content shrinks to (1 - ratio) of its width from the node's left edge, and a
 * band with an accent (pyraAcctBkgdNode, pyraAcctTxNode) has it fill from the band's scaled
 * narrow corner to the node's right edge.</p>
 */
final class AlgPyramid {

	private AlgPyramid() {
	}

	private static List<LayoutNode> contentChildren(LayoutNode node) {
		List<LayoutNode> out = new ArrayList<>();
		for (LayoutNode c : node.children) {
			if (c.point.isContent()) {
				out.add(c);
			}
		}
		return out;
	}

	private static LayoutNode findNamed(LayoutNode node, String name) {
		for (LayoutNode c : node.children) {
			if (c.name.equals(name)) {
				return c;
			}
			LayoutNode found = findNamed(c, name);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	private static String param(LayoutNode node, String name, String fallback) {
		String p = node.alg.param(name);
		return p == null ? fallback : p;
	}

	static void arrange(LayoutNode node) {
		Box box = node.box;
		List<LayoutNode> children = contentChildren(node);
		int n = children.size();
		if (box == null || n == 0) {
			return;
		}
		String lvlName = param(node, "pyraLvlNode", "level");
		for (LayoutNode item : children) {
			LayoutNode lvl = findNamed(item, lvlName);
			if (lvl != null) {
				lvl.constraints.removeIf(c -> "self".equals(c.rel) && c.forName == null
						&& ("w".equals(c.type) || "h".equals(c.type)) && "none".equals(c.refType));
			}
		}
		boolean inverted = "fromT".equals(node.alg.param("linDir"));
		Double sibSp = node.values.get("sibSp");
		Double sp = node.values.get("sp");
		double gap = Math.max(0, sibSp != null ? sibSp : sp != null ? sp : 0);
		double bandH = Math.max(0, (box.h - gap * (n - 1)) / n);
		double bandCx = box.x + box.w / 2;
		for (int i = 0; i < n; i++) {
			double top = box.y + i * (bandH + gap);
			int effective = inverted ? n - 1 - i : i;
			double halfWide = box.w * (effective + 1) / n / 2;
			children.get(i).box = new Box(bandCx - halfWide, top, halfWide * 2, bandH);
		}
	}

	private static double scaleFrom(double x, double anchor, double scale) {
		return anchor + scale * (x - anchor);
	}

	/** pyraAcctRatio's split, once the bands' subtrees have their boxes. */
	static void accentSplit(LayoutNode node) {
		Box box = node.box;
		Double ratio = node.values.get("pyraAcctRatio");
		if (box == null || ratio == null || ratio <= 0) {
			return;
		}
		double scale = 1 - ratio;
		String bkgdName = param(node, "pyraAcctBkgdNode", "acctBkgd");
		String txName = param(node, "pyraAcctTxNode", "acctTx");
		boolean inverted = "fromT".equals(node.alg.param("linDir"));
		List<LayoutNode> items = contentChildren(node);
		int n = items.size();
		double bandCx = box.x + box.w / 2;
		for (int i = 0; i < n; i++) {
			LayoutNode item = items.get(i);
			Box itemBox = item.box;
			if (itemBox == null) {
				continue;
			}
			List<LayoutNode> accents = new ArrayList<>();
			for (String name : new String[] { bkgdName, txName }) {
				LayoutNode a = findNamed(item, name);
				if (a != null) {
					accents.add(a);
				}
			}
			Set<LayoutNode> accentSubtree = new HashSet<>();
			for (LayoutNode a : accents) {
				accentSubtree.addAll(a.flatten());
			}
			// the band's own content (level, and a text overlay beside it) shrinks together
			for (LayoutNode d : item.flatten()) {
				if (d == item || accentSubtree.contains(d) || d.box == null) {
					continue;
				}
				d.box = new Box(scaleFrom(d.box.x, box.x, scale), d.box.y, d.box.w * scale, d.box.h);
			}
			// the accent starts at the band's scaled narrow corner, not its shrunk wide one
			int effective = inverted ? n - 1 - i : i;
			double halfNarrow = box.w * effective / n / 2;
			double left = scaleFrom(bandCx + halfNarrow, box.x, scale);
			double right = box.x + box.w;
			for (LayoutNode a : accents) {
				a.box = new Box(left, itemBox.y, Math.max(0, right - left), itemBox.h);
			}
		}
	}
}
