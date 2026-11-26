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
    src/core/diagram/engine/constraint-eval.ts, constraint-units.ts,
    constraint-fill-idiom.ts, font-length.ts and layout-font.ts at commit
    9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright 2025-present pptx-viewer
    contributors, licensed under the Apache License, Version 2.0. Changed by Plutext, from Word's
    caches (CR-082 phase 4 findings §13.3): a margin stated as a margin that waits on a font size
    waits with it (Trapezoid List's rMarg = lMarg); a node's own literal font size yields to one
    an ancestor states for it (Phased Process's circ1Tx).

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Constraint;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Deferred;
import org.docx4j.chart.render.smartart.layout.LayoutNode.EqualityGroup;

/**
 * Constraint evaluation (ECMA-376 Part 1, 21.4.2 dgm:constr). A node's constrLst assigns values to
 * itself, its children or its descendants, filtered by layout node name and point type: a literal
 * val, or another node's value times fact. A literal length is millimetres, converted here to
 * points. A constraint that reads a font size is deferred until the text is fitted.
 */
final class Constraints {

	private Constraints() {
	}

	static final double POINTS_PER_MM = 72 / 25.4;

	/** Types that are lengths: a literal is millimetres. */
	static final Set<String> LENGTH_TYPES = new HashSet<>(Arrays.asList("w", "h", "l", "t", "r", "b", "ctrX",
			"ctrY", "lOff", "tOff", "rOff", "bOff", "ctrXOff", "ctrYOff", "wOff", "hOff", "sp", "sibSp", "secSibSp",
			"begPad", "endPad", "connDist", "bendDist", "diam", "stemThick"));

	/**
	 * Text margins are points, not millimetres: a literal rMarg val="20" is a 20 pt inset, and one
	 * read off a length is that length in millimetres, as points.
	 */
	static final Set<String> MARGIN_TYPES = new HashSet<>(Arrays.asList("lMarg", "rMarg", "tMarg", "bMarg"));

	static final Set<String> FONT_TYPES = new HashSet<>(Arrays.asList("primFontSz", "secFontSz"));

	/** Types an algorithm computes itself; a bare constraint mustn't zero them. */
	static final Set<String> COMPUTED_TYPES = Collections.singleton("connDist");

	private static final Pattern USER_VAR = Pattern.compile("user[A-Z]");

	/** A geometry type, or a userA to userZ variable, which the layouts only give lengths. */
	static boolean isLengthReference(String refType) {
		return LENGTH_TYPES.contains(refType) || USER_VAR.matcher(refType).matches();
	}

	/** Store a value on {@code target}, or a bound for gte/lte. */
	static void assign(LayoutNode target, Constraint c, double value) {
		switch (c.op) {
		case "gte":
			target.minValues.merge(c.type, value, Math::max);
			return;
		case "lte":
			target.maxValues.merge(c.type, value, Math::min);
			return;
		default:
			target.values.put(c.type, value);
		}
	}

	/** The nodes a constraint addresses from {@code node}. */
	static List<LayoutNode> related(LayoutNode node, String rel, String name, String ptType) {
		List<LayoutNode> out = new ArrayList<>();
		if ("self".equals(rel)) {
			if (name == null || node.name.equals(name)) {
				out.add(node);
			}
			return out;
		}
		if ("ch".equals(rel)) {
			for (LayoutNode c : node.children) {
				if (matches(c, name, ptType)) {
					out.add(c);
				}
			}
			return out;
		}
		descendants(node, name, ptType, out);
		return out;
	}

	private static void descendants(LayoutNode node, String name, String ptType, List<LayoutNode> out) {
		for (LayoutNode c : node.children) {
			if (matches(c, name, ptType)) {
				out.add(c);
			}
			descendants(c, name, ptType, out);
		}
	}

	private static boolean matches(LayoutNode c, String name, String ptType) {
		return (name == null || c.name.equals(name)) && (Axis.matches(c.point, ptType)
				|| (!c.presOf.isEmpty() && Axis.matches(c.presOf.get(0), ptType)));
	}

	// ---- values, solved per axis

	private static final String[] HORIZONTAL = { "l", "r", "ctrX", "w" };
	private static final String[] VERTICAL = { "t", "b", "ctrY", "h" };

	/** Any two of start, end, centre and size determine the others; want is 0..3 as the arrays. */
	private static Double axisValue(LayoutNode node, String[] keys, int want) {
		Double start = node.values.get(keys[0]);
		Double end = node.values.get(keys[1]);
		Double center = node.values.get(keys[2]);
		Double size = node.values.get(keys[3]);
		if (size == null) {
			if (start != null && end != null) {
				size = end - start;
			} else if (center != null && start != null) {
				size = (center - start) * 2;
			} else if (center != null && end != null) {
				size = (end - center) * 2;
			} else if (node.box != null) {
				size = "w".equals(keys[3]) ? node.box.w : node.box.h;
			}
		}
		if (want == 3) {
			return size;
		}
		Double origin = start;
		if (origin == null && size != null) {
			if (end != null) {
				origin = end - size;
			} else if (center != null) {
				origin = center - size / 2;
			}
		}
		if (origin == null || size == null) {
			return null;
		}
		switch (want) {
		case 0:
			return origin;
		case 1:
			return origin + size;
		default:
			return origin + size / 2;
		}
	}

	/**
	 * A node's value of {@code type}: one assigned (within its bounds and its text-grown floor), or
	 * one derived from the others on its axis, or its box's size.
	 */
	private static final Set<String> GEOMETRY = new java.util.HashSet<>(
			java.util.Arrays.asList("w", "h", "l", "t", "r", "b", "ctrX", "ctrY"));

	/**
	 * Before node is laid out: its ancestors' op="equ" constraints whose reference node is already
	 * laid out read the size it was laid out at, where that differs from what their targets hold,
	 * and the equalities after them in the same list follow. Labeled Hierarchy's bands are 1.2 of
	 * the tree's level height as the lin fitted it, the spacers between them its scaled sp (round
	 * cr082-step3, l1).
	 */
	static void refreshFromPlaced(LayoutNode node) {
		java.util.Deque<LayoutNode> ancestors = new java.util.ArrayDeque<>();
		for (LayoutNode a = node.parent; a != null; a = a.parent) {
			ancestors.push(a);
		}
		for (LayoutNode a : ancestors) {
			boolean changed = false;
			for (Constraint c : a.constraints) {
				if (!"equ".equals(c.op) || "none".equals(c.refType) || "self".equals(c.rel)
						|| FONT_TYPES.contains(c.refType)) {
					continue;
				}
				List<LayoutNode> refs = related(a, c.refFor, c.refForName, c.refPtType);
				LayoutNode ref = "self".equals(c.refFor) && c.refForName == null ? a : refs.isEmpty() ? null : refs.get(0);
				if (ref == null) {
					continue;
				}
				boolean laid = ref.placed && ref.box != null && ("w".equals(c.refType) || "h".equals(c.refType));
				if (!laid && !changed) {
					continue;
				}
				// a placed node's size as the layout made it, before its hand scale (LayoutNode.laidOut)
			Box placed = ref.laidOut != null ? ref.laidOut : ref.box;
			Double base = laid ? Double.valueOf("w".equals(c.refType) ? placed.w : placed.h) : valueOf(ref, c.refType);
				if (base == null) {
					continue;
				}
				double v = base * c.fact;
				for (LayoutNode t : related(a, c.rel, c.forName, c.ptType)) {
					if (t.placed && GEOMETRY.contains(c.type)) {
						continue;
					}
					Double old = t.values.get(c.type);
					if (old == null || Math.abs(old - v) > 1e-9) {
						assign(t, c, v);
						changed = true;
					}
				}
			}
		}
	}

	static Double valueOf(LayoutNode node, String type) {
		Double direct = node.values.get(type);
		if (direct != null) {
			return bounded(node, type, direct);
		}
		for (int i = 0; i < 4; i++) {
			if (HORIZONTAL[i].equals(type)) {
				return axisValue(node, HORIZONTAL, i);
			}
			if (VERTICAL[i].equals(type)) {
				return axisValue(node, VERTICAL, i);
			}
		}
		return null;
	}

	private static double bounded(LayoutNode node, String type, double value) {
		double out = value;
		Double max = node.maxValues.get(type);
		Double min = node.minValues.get(type);
		if (max != null && out > max) {
			out = max;
		}
		if (min != null && out < min) {
			out = min;
		}
		Double grown = "w".equals(type) ? node.growFloorW : "h".equals(type) ? node.growFloorH : null;
		return grown != null && grown > out ? grown : out;
	}

	// ---- the fill and centre idiom (Basic Pyramid's level: ctrX and w both bare literals)

	private static String peerOf(String type) {
		switch (type) {
		case "ctrX":
			return "w";
		case "w":
			return "ctrX";
		case "ctrY":
			return "h";
		case "h":
			return "ctrY";
		default:
			return null;
		}
	}

	private static boolean hasFillIdiomPeer(LayoutNode node, Constraint c) {
		String peer = peerOf(c.type);
		if (peer == null) {
			return false;
		}
		for (Constraint o : node.constraints) {
			if (o != c && o.type.equals(peer) && o.rel.equals(c.rel) && java.util.Objects.equals(o.forName, c.forName)
					&& o.ptType.equals(c.ptType) && "none".equals(o.refType) && o.hasVal) {
				return true;
			}
		}
		return false;
	}

	private static Double fillIdiomFraction(LayoutNode node, Constraint c) {
		if (c.val < 0 || c.val > 1) {
			return null;
		}
		boolean horizontal = "ctrX".equals(c.type) || "w".equals(c.type);
		Double ref = node.values.get(horizontal ? "w" : "h");
		if (ref == null) {
			return null;
		}
		// a whole one fills: the composite's own size, centred in it, stated now so that a sibling's reference to it
		// reads it (Basic Pyramid's levelTx, at level's centre and 0.65 of its w: Word's text box, phase 8). The centre
		// was the origin: a child of its own size (a literal of its own, grown text) is now centred, not measured
		boolean centre = "ctrX".equals(c.type) || "ctrY".equals(c.type);
		return c.val == 1 && centre ? ref / 2 : c.val * ref;
	}

	private static Double literal(LayoutNode node, Constraint c) {
		if (hasFillIdiomPeer(node, c)) {
			return fillIdiomFraction(node, c);
		}
		return LENGTH_TYPES.contains(c.type) ? c.val * POINTS_PER_MM : c.val;
	}

	// ---- font-relative lengths

	static boolean fontAssigned(LayoutNode node, String type) {
		return node.fontAssignedTypes.contains(type);
	}

	/** A length that reads a font size is fact x size millimetres, known only during a font search. */
	private static void resolveFontLength(List<LayoutNode> targets, Constraint c, LayoutNode ref) {
		if (!LENGTH_TYPES.contains(c.type)) {
			return;
		}
		Double font = LayoutFont.ref(ref, c.refType);
		if (font == null) {
			return;
		}
		for (LayoutNode t : targets) {
			assign(t, c, font * c.fact * POINTS_PER_MM);
			if ("none".equals(c.op) || "equ".equals(c.op)) {
				t.fontAssignedTypes.add(c.type);
			}
		}
	}

	/**
	 * A reference bound beside a font-relative assignment of the same value from the same node
	 * doesn't bind (Vertical Box List's negativeSpace).
	 */
	private static boolean isShadowedBound(LayoutNode node, Constraint c) {
		if ((!"lte".equals(c.op) && !"gte".equals(c.op)) || "none".equals(c.refType)) {
			return false;
		}
		for (Constraint o : node.constraints) {
			if (o != c && o.type.equals(c.type) && o.rel.equals(c.rel) && java.util.Objects.equals(o.forName, c.forName)
					&& ("none".equals(o.op) || "equ".equals(o.op)) && FONT_TYPES.contains(o.refType)) {
				return true;
			}
		}
		return false;
	}

	/** Whether {@code node}'s margin {@code type} waits on a font size (deferred). */
	static boolean fontMargin(LayoutNode node, String type) {
		for (Deferred d : node.deferred) {
			if (d.type.equals(type) && (FONT_TYPES.contains(d.refType) || MARGIN_TYPES.contains(d.refType))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A node's own margin yields to one an ancestor states for it (Picture Organization Chart's rootText1: its parent
	 * leaves room for the picture, lMarg 1.05 x w, beside the node's own 0.05 x primFontSz; Word's lIns is the
	 * parent's, the other sides the node's). As a node's own literal font size yields (apply).
	 */
	private static boolean yieldsToAncestor(LayoutNode node, LayoutNode t, Constraint c) {
		// the one measured states it for the node by name; an ancestor's for every child (no forName) or for all
		// descendants is left as it was
		return t == node && MARGIN_TYPES.contains(c.type) && ("none".equals(c.op) || "equ".equals(c.op))
				&& t.ancestorMarginTypes.contains(c.type);
	}

	private static void stateAncestorMargin(LayoutNode node, LayoutNode t, Constraint c) {
		if (t != node && c.forName != null && "ch".equals(c.rel) && MARGIN_TYPES.contains(c.type)
				&& ("none".equals(c.op) || "equ".equals(c.op))) {
			t.ancestorMarginTypes.add(c.type);
			// a margin the node's own constraint deferred to its size yields too: its own runs after the ancestor's in
			// a pass, but where the ancestor's didn't resolve in the pass the node's own ran, it is there already
			t.deferred.removeIf(d -> d.type.equals(c.type) && d.source != c && d.ref == t);
		}
	}

	/** Apply one constraint declared on {@code node}. */
	static void apply(LayoutNode node, Constraint c) {
		List<LayoutNode> targets = related(node, c.rel, c.forName, c.ptType);
		if (targets.isEmpty() || isShadowedBound(node, c)) {
			return;
		}
		if ("equ".equals(c.op)) {
			node.groups.add(new EqualityGroup(c.type, targets));
		}
		if (!"none".equals(c.refType)) {
			LayoutNode ref;
			if ("self".equals(c.refFor) && c.refForName == null) {
				ref = node;
			} else {
				List<LayoutNode> refs = related(node, c.refFor, c.refForName, c.refPtType);
				ref = refs.isEmpty() ? null : refs.get(0);
			}
			if (ref == null) {
				return;
			}
			if (FONT_TYPES.contains(c.refType)) {
				for (LayoutNode t : targets) {
					t.deferred.removeIf(d -> d.source == c);
					if (!yieldsToAncestor(node, t, c)) {
						stateAncestorMargin(node, t, c);
						t.deferred.add(new Deferred(c, c.type, c.op, ref, c.refType, c.fact));
					}
				}
				// equal to the reference only at fact 1: at another the targets equal each other, fact x the reference
				// (FontGroups: Bullet Timeline's L2TextContainer 0.75 x L1TextContainer, Word's 11 beside 15)
				if ("equ".equals(c.op) && c.fact == 1) {
					List<LayoutNode> members = new ArrayList<>(targets);
					members.add(ref);
					node.groups.add(new EqualityGroup(c.type, members));
				}
				resolveFontLength(targets, c, ref);
				return;
			}
			Double base = valueOf(ref, c.refType);
			if (base == null && MARGIN_TYPES.contains(c.type) && MARGIN_TYPES.contains(c.refType) && fontMargin(ref, c.refType)) {
				// a margin from a margin that reads a font size: resolved with it once the text is fitted
				// (Trapezoid List's rMarg = lMarg = 0.5 x primFontSz)
				for (LayoutNode t : targets) {
					t.deferred.removeIf(d -> d.source == c);
					if (!yieldsToAncestor(node, t, c)) {
						stateAncestorMargin(node, t, c);
						t.deferred.add(new Deferred(c, c.type, c.op, ref, c.refType, c.fact));
					}
				}
				return;
			}
			if (base == null) {
				return;
			}
			double unit = MARGIN_TYPES.contains(c.type) && isLengthReference(c.refType) ? 1 / POINTS_PER_MM : 1;
			for (LayoutNode t : targets) {
				if (!yieldsToAncestor(node, t, c)) {
					assign(t, c, base * c.fact * unit);
					stateAncestorMargin(node, t, c);
				}
			}
			return;
		}
		if (!c.hasVal && (!"none".equals(c.op) || COMPUTED_TYPES.contains(c.type))) {
			return;
		}
		Double value = literal(node, c);
		if (value == null) {
			return;
		}
		boolean declaration = !c.hasVal && "none".equals(c.op) && USER_VAR.matcher(c.type).matches();
		for (LayoutNode t : targets) {
			// a bare user variable declares it: a value set from above stands (Labeled Hierarchy's
			// rectComp declares userA, which its mainComposite sets)
			if (declaration && t.values.containsKey(c.type)) {
				continue;
			}
			// a node's own literal font size is a default: one an ancestor states for it wins (Phased
			// Process's circ1Tx states 20, its ancestor 65 for it by name; Word fits from 65)
			if (t == node && FONT_TYPES.contains(c.type) && "none".equals(c.op) && t.ancestorFontTypes.contains(c.type)) {
				continue;
			}
			if (t != node && FONT_TYPES.contains(c.type) && ("none".equals(c.op) || "equ".equals(c.op))) {
				t.ancestorFontTypes.add(c.type);
			}
			if (yieldsToAncestor(node, t, c)) {
				continue;
			}
			assign(t, c, value);
			stateAncestorMargin(node, t, c);
		}
	}
}
