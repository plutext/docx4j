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
		// a band's level hand-scaled taller takes that share of the height, and the triangle's edge
		// follows the bands' bottoms (Basic Pyramid, round cr082-step3, p1-03); the level's own hand
		// scale then grows it about its centre to fill its share
		double[] sy = new double[n];
		double total = 0;
		for (int i = 0; i < n; i++) {
			LayoutNode lvl = findNamed(children.get(i), lvlName);
			sy[i] = lvl == null ? 1 : AlgLinear.custScale(lvl, false);
			total += sy[i];
		}
		double bandH = Math.max(0, (box.h - gap * (n - 1)) / total);
		double bandCx = box.x + box.w / 2;
		double top = box.y;
		for (int i = 0; i < n; i++) {
			double wide = edge(sy, i + 1, inverted, total);
			double slot = bandH * sy[i];
			children.get(i).box = new Box(bandCx - box.w * wide / 2, top + (slot - bandH) / 2, box.w * wide, bandH);
			top += slot + gap;
		}
	}

	/** The triangle's width, as a fraction, at the bottom of the first k bands (apex at the top). */
	private static double edge(double[] sy, int k, boolean inverted, double total) {
		double sum = 0;
		int n = sy.length;
		for (int j = 0; j < k; j++) {
			sum += sy[j];
		}
		// apex down: band i's wide edge is its top, the share above it subtracted from the whole
		return inverted ? (total - (sum - sy[k - 1])) / total : sum / total;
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
			// the accent starts at the band's narrow corner: the level's right edge, in by half the
			// triangle's step (where the level is hand-scaled, from its scaled edge: p1-02, p1-04)
			LayoutNode lvl = findNamed(item, param(node, "pyraLvlNode", "level"));
			Box own = lvl != null && lvl.box != null ? lvl.box : itemBox;
			double wide = itemBox.w, narrow = narrowWidth(node, items, i, inverted, box);
			double left = own.x + own.w - (wide - narrow) * scale / 2;
			double right = box.x + box.w;
			for (LayoutNode a : accents) {
				a.box = new Box(left, itemBox.y, Math.max(0, right - left), itemBox.h);
			}
			// pyraAcctTxMar step: the accent's text starts past the step, at the level's edge (Word's txXfrm, Basic and
			// Inverted Pyramid in the gallery: the level's right edge to the node's; pyraAcctPos aft, the one measured)
			LayoutNode tx = findNamed(item, txName);
			if (tx != null && "step".equals(node.alg.param("pyraAcctTxMar")) && !"bef".equals(node.alg.param("pyraAcctPos"))) {
				double from = Math.min(own.x + own.w, right);
				tx.box = new Box(from, itemBox.y, right - from, itemBox.h);
			}
		}
		alignLeft(node, items, box, accentNames(node));
	}

	/**
	 * The bands' slopes and turns, as Word caches them (the gallery's Basic and Inverted Pyramid, every band): a
	 * level's trapezoid is inset on each side by half the triangle's step across its band (scaled with the band's
	 * content by pyraAcctRatio), its adj that inset over the shorter side of its box, and is turned 180 degrees where
	 * the apex points down (linDir fromT). An accent beside it (pyraAcctPos aft, the one measured) is a
	 * nonIsoscelesTrapezoid slanting the same step on its side by the level: adj1 the step and unturned where the
	 * apex points down; turned 180 degrees with adj2 the step where it points up; its text node with no slant.
	 */
	static void slopes(LayoutNode node) {
		Box box = node.box;
		if (box == null) {
			return;
		}
		Double ratio = node.values.get("pyraAcctRatio");
		double scale = ratio != null && ratio > 0 ? 1 - ratio : 1;
		boolean inverted = "fromT".equals(node.alg.param("linDir"));
		boolean aft = !"bef".equals(node.alg.param("pyraAcctPos"));
		String lvlName = param(node, "pyraLvlNode", "level");
		String bkgdName = param(node, "pyraAcctBkgdNode", "acctBkgd");
		String txName = param(node, "pyraAcctTxNode", "acctTx");
		List<LayoutNode> items = contentChildren(node);
		for (int i = 0; i < items.size(); i++) {
			LayoutNode item = items.get(i);
			if (item.box == null) {
				continue;
			}
			double inset = (item.box.w - narrowWidth(node, items, i, inverted, box)) / 2 * scale;
			LayoutNode lvl = findNamed(item, lvlName);
			if (lvl != null && lvl.box != null && "trapezoid".equals(lvl.shape == null ? null : lvl.shape.type)) {
				lvl.adjustments = adjustment(inset, lvl.box, null);
				lvl.rotation = inverted ? 180 : 0;
			}
			if (scale == 1 || !aft) {
				continue;
			}
			LayoutNode bkgd = findNamed(item, bkgdName);
			if (bkgd != null && bkgd.box != null && "nonIsoscelesTrapezoid".equals(bkgd.shape == null ? null : bkgd.shape.type)) {
				bkgd.adjustments = adjustment(inset, bkgd.box, inverted);
				bkgd.rotation = inverted ? 0 : 180;
			}
			LayoutNode tx = findNamed(item, txName);
			if (tx != null && tx.box != null && "nonIsoscelesTrapezoid".equals(tx.shape == null ? null : tx.shape.type)) {
				java.util.Map<Integer, Double> none = new java.util.LinkedHashMap<>();
				none.put(1, 0.0);
				none.put(2, 0.0);
				tx.adjustments = none;
				tx.rotation = inverted ? 0 : 180;
			}
		}
	}

	/** A trapezoid's adj (first null) or a nonIsoscelesTrapezoid's adj1 (first true) or adj2 for an inset. */
	private static java.util.Map<Integer, Double> adjustment(double inset, Box b, Boolean first) {
		double ss = Math.min(b.w, b.h);
		double a = ss > 0 ? Math.max(0, inset) / ss : 0;
		java.util.Map<Integer, Double> out = new java.util.LinkedHashMap<>();
		if (first == null) {
			out.put(1, a);
		} else {
			out.put(1, first ? a : 0.0);
			out.put(2, first ? 0.0 : a);
		}
		return out;
	}

	private static Set<String> accentNames(LayoutNode node) {
		Set<String> out = new HashSet<>();
		out.add(param(node, "pyraAcctBkgdNode", "acctBkgd"));
		out.add(param(node, "pyraAcctTxNode", "acctTx"));
		return out;
	}

	/** Band i's narrow edge before the split: the next band's wide one above it (apex up). */
	private static double narrowWidth(LayoutNode node, List<LayoutNode> items, int i, boolean inverted, Box box) {
		int j = inverted ? i + 1 : i - 1;
		return j < 0 || j >= items.size() || items.get(j).box == null ? 0 : items.get(j).box.w;
	}

	/**
	 * Hand-scaled wider, the bands' content reaches past the node's left edge: the pyramid moves
	 * right to start there again, the accents' right edges staying at the node's (p1-04: every
	 * level 120% wide, +44.20).
	 */
	private static void alignLeft(LayoutNode node, List<LayoutNode> items, Box box, Set<String> accents) {
		double minX = Double.POSITIVE_INFINITY;
		for (LayoutNode item : items) {
			for (LayoutNode d : item.flatten()) {
				if (d != item && d.box != null && !accents.contains(d.name) && d.shape != null && d.shape.type != null) {
					minX = Math.min(minX, d.box.x);
				}
			}
		}
		if (!(minX < box.x - 1e-9)) {
			return;
		}
		double dx = box.x - minX;
		for (LayoutNode item : items) {
			for (LayoutNode d : item.flatten()) {
				if (d == item || d.box == null) {
					continue;
				}
				if (accents.contains(d.name)) {
					d.box = new Box(d.box.x + dx, d.box.y, Math.max(0, d.box.w - dx), d.box.h);
				} else {
					d.box = new Box(d.box.x + dx, d.box.y, d.box.w, d.box.h);
				}
			}
		}
	}
}
