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
    src/core/diagram/engine/font-groups.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0. Changed by Plutext: each entry carries its text box.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.docx4j.chart.render.smartart.layout.LayoutNode.Deferred;
import org.docx4j.chart.render.smartart.layout.LayoutNode.EqualityGroup;

/**
 * Font sizes across nodes (ECMA-376 Part 1, 21.4.2): a primFontSz constraint with op equ makes the
 * nodes it addresses (and its reference, at fact 1) share one size, the size the worst-fitting member still fits at; op lte with a
 * primFontSz reference caps a node at another's final size times fact. Each node is first fitted
 * alone, then groups take their minimum and references cap their dependants, until nothing changes
 * (every step lowers a size). A margin reading another node's size is fitted against that node's
 * size from the round before, so the whole runs again until the sizes it reads are those it made.
 * An equ reference at another fact is exact: the target the share of the reference, rounded (Bullet Timeline's 11 beside
 * 15), and where the target fits only smaller, the reference down for it (that direction not measured: CR-082 phase 8
 * findings 7.5).
 */
final class FontGroups {

	private FontGroups() {
	}

	/** A drawn node with text, awaiting its size. */
	static final class Entry {
		final LayoutNode node;
		final NodeText text;
		/** Its text box (dsp:txXfrm): points. */
		final double w;
		final double h;

		Entry(LayoutNode node, NodeText text, double w, double h) {
			this.node = node;
			this.text = text;
			this.w = w;
			this.h = h;
		}
	}

	private static final class UnionFind {
		final Map<LayoutNode, LayoutNode> parent = new IdentityHashMap<>();

		LayoutNode find(LayoutNode n) {
			LayoutNode root = n;
			while (parent.containsKey(root) && parent.get(root) != root) {
				root = parent.get(root);
			}
			return root;
		}

		void union(LayoutNode a, LayoutNode b) {
			LayoutNode ra = find(a);
			LayoutNode rb = find(b);
			if (ra != rb) {
				parent.put(ra, rb);
			}
		}
	}

	private static final class Cap {
		final LayoutNode target;
		final LayoutNode ref;
		final double fact;
		/** op equ: the target is fact x the reference, rounded, and the reference shrinks for the target. */
		final boolean exact;

		Cap(LayoutNode target, LayoutNode ref, double fact, boolean exact) {
			this.target = target;
			this.ref = ref;
			this.fact = fact;
			this.exact = exact;
		}
	}

	/** Every size, whole points, by node. */
	static Map<LayoutNode, Integer> resolve(List<Entry> entries, SmartArtLayout.TextMeasure measure) {
		UnionFind groups = new UnionFind();
		List<Cap> caps = new java.util.ArrayList<>();
		java.util.Set<LayoutNode> roots = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
		for (Entry e : entries) {
			roots.add(e.node.root());
		}
		for (LayoutNode root : roots) {
			for (LayoutNode n : root.flatten()) {
				for (EqualityGroup g : n.groups) {
					if (!"primFontSz".equals(g.type)) {
						continue;
					}
					for (int i = 1; i < g.members.size(); i++) {
						groups.union(g.members.get(0), g.members.get(i));
					}
				}
				for (Deferred d : n.deferred) {
					if ("primFontSz".equals(d.type) && "primFontSz".equals(d.refType) && !"gte".equals(d.op) && d.ref != n) {
						caps.add(new Cap(n, d.ref, d.fact, "equ".equals(d.op) && d.fact != 1));
					}
				}
			}
		}
		// one layout node, one size: 510 of 514 cached (fixture, presName) groups with text are drawn at
		// one size where the layout states no equ for them (Organization Chart's rootText boxes)
		Map<String, LayoutNode> firstByName = new LinkedHashMap<>();
		for (Entry e : entries) {
			LayoutNode first = firstByName.putIfAbsent(e.node.name, e.node);
			if (first != null) {
				groups.union(first, e.node);
			}
		}
		Map<LayoutNode, Integer> starts = new IdentityHashMap<>();
		for (Entry e : entries) {
			starts.put(e.node, TextFit.bounds(e.node).start);
		}
		Map<LayoutNode, Integer> resolved = new IdentityHashMap<>();
		for (int round = 0; round < 4; round++) {
			Map<LayoutNode, Integer> previous = resolved;
			Function<LayoutNode, Integer> refSize = ref -> previous.containsKey(ref) ? previous.get(ref) : starts.get(ref);
			Map<LayoutNode, Integer> sizes = new LinkedHashMap<>();
			for (Entry e : entries) {
				sizes.put(e.node, TextFit.fit(e.node, e.text, TextFit.bounds(e.node), e.w, e.h, measure, refSize));
			}
			equalise(sizes, starts, groups, caps);
			resolved = sizes;
			boolean same = true;
			for (Map.Entry<LayoutNode, Integer> s : sizes.entrySet()) {
				if (!s.getValue().equals(previous.get(s.getKey()))) {
					same = false;
				}
			}
			if (same) {
				break;
			}
		}
		return resolved;
	}

	private static void equalise(Map<LayoutNode, Integer> sizes, Map<LayoutNode, Integer> starts, UnionFind groups, List<Cap> caps) {
		for (int pass = 0; pass < 8; pass++) {
			boolean changed = false;
			Map<LayoutNode, Integer> groupMin = new IdentityHashMap<>();
			for (Map.Entry<LayoutNode, Integer> e : sizes.entrySet()) {
				groupMin.merge(groups.find(e.getKey()), e.getValue(), Math::min);
			}
			for (Map.Entry<LayoutNode, Integer> e : sizes.entrySet()) {
				int min = groupMin.get(groups.find(e.getKey()));
				if (min < e.getValue()) {
					e.setValue(min);
					changed = true;
				}
			}
			for (Cap cap : caps) {
				Integer current = sizes.get(cap.target);
				Integer refSize = sizes.get(cap.ref);
				if (current == null || refSize == null) {
					continue;
				}
				if (cap.exact) {
					// equ at a factor binds both ways (Bullet Timeline: L2 0.75 x L1, Word's 15 and 11; Vertical Circle
					// List: txLvl2 0.78 x txLvl1, 19 and 15): the target at fact x the reference, rounded, and where the
					// target fits only smaller, the reference down to the largest size whose share it fits
					int share = (int) Math.max(1, Math.round(refSize * cap.fact));
					if (current < share) {
						int ref = refSize;
						while (ref > 1 && Math.round(ref * cap.fact) > current) {
							ref--;
						}
						if (ref < refSize) {
							sizes.put(cap.ref, ref);
							changed = true;
						}
					} else if (current > share) {
						sizes.put(cap.target, share);
						changed = true;
					}
					continue;
				}
				// only a reference that shrank binds: Vertical Action List's descendantText keeps its 24 pt
				// beside lte 0.82 x parentText, parentText staying at 28 pt
				Integer start = starts.get(cap.ref);
				if (start != null && refSize >= start) {
					continue;
				}
				int limit = (int) Math.max(1, Math.round(refSize * cap.fact));
				if (limit < current) {
					sizes.put(cap.target, limit);
					changed = true;
				}
			}
			if (!changed) {
				return;
			}
		}
	}
}
