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
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.chart.render.smartart.layout.DataModel.Point;
import org.docx4j.chart.render.smartart.layout.DataModel.PointType;

/**
 * The style label Word gives a layout node instance where the data model has no presentation point
 * for it (CR-082 phase 5: SmartArt docx4j makes has none), with its index and count: what Word writes
 * as the presentation point's {@code presStyleLbl}, {@code presStyleIdx} and {@code presStyleCnt}.
 *
 * <ul>
 * <li>The label: the layout node's own {@code styleLbl}; else that of the nearest ancestor presenting
 * the same point (a connector's text takes its connector's); else, where the node has a geometry, by
 * the point it presents: a node (or the doc) {@code node} and its depth (1 to 4), an assistant
 * {@code asst} and its depth (unmeasured), a parent transition {@code parChTrans1D} and its child's
 * depth, a sibling transition {@code sibTrans1D1} or {@code sibTrans2D1} by its connector's
 * {@code dim}; else none. On the gallery's 229 diagrams, 1,936 of the 1,945 drawn layout nodes'
 * labels as PowerPoint's presentation points have them.</li>
 * <li>The index and count: among the instances with the label that have a geometry, in tree order,
 * each counting as the point it is placed for where it presents text, else as itself (Basic Target's
 * line and dot, 6 for 3 points); a second presentation of a point counts as the first where it has
 * the first's label (a connector's text), else not (Basic Pyramid's levelTx, Hier2Level's
 * rootConnector1). One not counted has index 0 and count 0. As Word wrote them for docx4j's own
 * Hier2Level and Vertical Process Pair (phase 0's sa50 and sa51).</li>
 * </ul>
 */
final class StyleLabels {

	/** A layout node's style label, and its index and count among the points presented with it. */
	static final class Label {
		final String name;
		final int idx;
		final int cnt;

		Label(String name, int idx, int cnt) {
			this.name = name;
			this.idx = idx;
			this.cnt = cnt;
		}

		@Override
		public String toString() {
			return name + "/" + idx + "/" + cnt;
		}
	}

	private StyleLabels() {
	}

	/** Every instance of the tree with its label (a label of null name where it has none), tree order. */
	static Map<LayoutNode, Label> of(LayoutNode root) {
		Map<LayoutNode, Label> out = new IdentityHashMap<>();
		if (root == null) {
			return out;
		}
		List<LayoutNode> nodes = root.flatten();
		Map<LayoutNode, String> names = new IdentityHashMap<>();
		// what each counted instance counts as: the point it is placed for, or (presenting nothing) itself
		Map<LayoutNode, Object> keys = new IdentityHashMap<>();
		Map<String, List<Object>> counted = new HashMap<>();
		// the label of each point's first presentation
		Map<Point, String> first = new IdentityHashMap<>();
		for (LayoutNode n : nodes) {
			String l = name(n);
			names.put(n, l);
			List<Point> shown = presented(n);
			boolean again = shown.contains(n.point) && first.containsKey(n.point);
			for (Point p : shown) {
				if (!first.containsKey(p)) {
					first.put(p, l);
				}
			}
			if (l == null || !hasGeometry(n)) {
				continue;
			}
			// a second presentation of its point with another label than the first's: not counted
			if (again && !l.equals(first.get(n.point))) {
				continue;
			}
			Object key = shown.isEmpty() ? n : n.point;
			keys.put(n, key);
			List<Object> list = counted.computeIfAbsent(l, k -> new ArrayList<>());
			if (!list.contains(key)) {
				list.add(key);
			}
		}
		for (LayoutNode n : nodes) {
			String l = names.get(n);
			Object key = keys.get(n);
			if (key != null) {
				List<Object> list = counted.get(l);
				out.put(n, new Label(l, list.indexOf(key), list.size()));
			} else {
				out.put(n, new Label(l, 0, 0));
			}
		}
		return out;
	}

	/**
	 * The points the instance presents as Word records it (a {@code presOf} connection each): the root
	 * the doc; another instance its {@code presOf}'s points where it has a geometry, else none (a
	 * composite's {@code presOf axis="self"} gives none). On the gallery, 3,653 of 3,719 presentation
	 * points; the rest presOf statements in nested branches the count's parse misread.
	 */
	static List<Point> presented(LayoutNode n) {
		if (n.parent == null) {
			return java.util.Collections.singletonList(n.point);
		}
		return n.hasPresOf && hasGeometry(n) ? n.presOf : java.util.Collections.emptyList();
	}

	/** The instance's label, or null. */
	static String name(LayoutNode n) {
		if (n.styleLbl != null && !n.styleLbl.isEmpty()) {
			return n.styleLbl;
		}
		for (LayoutNode m = n.parent; m != null && m.point == n.point; m = m.parent) {
			if (m.styleLbl != null && !m.styleLbl.isEmpty()) {
				return m.styleLbl;
			}
		}
		if (!hasGeometry(n) || n.point == null) {
			return null;
		}
		switch (n.point.type) {
		case DOC:
		case NODE:
			return "node" + clamp(depth(n.point));
		case ASST:
			return "asst" + clamp(depth(n.point));
		case PAR_TRANS:
			return "parChTrans1D" + clamp(depth(n.point));
		case SIB_TRANS:
			return "1D".equals(dim(n)) ? "sibTrans1D1" : "sibTrans2D1";
		default:
			return null;
		}
	}

	/** Whether the instance has a geometry: a shape whose type is a preset or a connector. */
	static boolean hasGeometry(LayoutNode n) {
		return n.shape != null && n.shape.type != null && !n.shape.type.isEmpty() && !"none".equals(n.shape.type);
	}

	/**
	 * A point's depth below the doc: a top-level node 1, the doc 0; a transition its child's (its
	 * parent's plus one).
	 */
	static int depth(Point p) {
		int d = p.type == PointType.PAR_TRANS || p.type == PointType.SIB_TRANS ? 1 : 0;
		Point q = p.type == PointType.PAR_TRANS || p.type == PointType.SIB_TRANS ? p.parent : p;
		while (q != null && q.type != PointType.DOC) {
			d++;
			q = q.parent;
		}
		return d;
	}

	private static int clamp(int d) {
		return Math.max(1, Math.min(4, d));
	}

	/** The dim of the connector presenting the instance's point: its own, else an ancestor's. */
	private static String dim(LayoutNode n) {
		for (LayoutNode m = n; m != null && m.point == n.point; m = m.parent) {
			if ("conn".equals(m.algType())) {
				return m.alg.params.get("dim");
			}
		}
		return null;
	}
}
