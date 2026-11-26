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
    src/core/diagram/engine/pres-tree.ts and engine-node.ts at commit
    9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright 2025-present pptx-viewer
    contributors, licensed under the Apache License, Version 2.0. Changed by Plutext:
    the presentation node and the engine's state on it are one class.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.chart.render.smartart.layout.DataModel.Point;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Algorithm;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Constraint;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Rule;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Shape;

/**
 * One instance of a dgm:layoutNode, created for the data point in context when its statement is
 * reached (ECMA-376 Part 1, 21.4.2.19, 21.4.4), with the state the layout puts on it: the values
 * its own and its ancestors' constraints gave it, and its box. Lengths are in points.
 */
final class LayoutNode {

	static final class Box {
		double x;
		double y;
		double w;
		double h;

		Box(double x, double y, double w, double h) {
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
		}

		Box copy() {
			return new Box(x, y, w, h);
		}

		@Override
		public String toString() {
			return String.format("[%.4f %.4f %.4f %.4f]", x, y, w, h);
		}
	}

	/** A constraint that reads a font size, resolved once the text is fitted. */
	static final class Deferred {
		final Object source;
		final String type;
		final String op;
		final LayoutNode ref;
		final String refType;
		final double fact;

		Deferred(Object source, String type, String op, LayoutNode ref, String refType, double fact) {
			this.source = source;
			this.type = type;
			this.op = op;
			this.ref = ref;
			this.refType = refType;
			this.fact = fact;
		}
	}

	/** Nodes whose value of {@code type} must end up equal (op="equ"). */
	static final class EqualityGroup {
		final String type;
		final List<LayoutNode> members;

		EqualityGroup(String type, List<LayoutNode> members) {
			this.type = type;
			this.members = members;
		}
	}

	final String name;
	final String styleLbl;
	final String moveWith;
	/** The data point in context when this instance was made. */
	final Point point;
	Algorithm alg = new Algorithm("sp", new HashMap<>());
	Shape shape;
	/** Points whose text this node presents. */
	List<Point> presOf = new ArrayList<>();
	boolean hasPresOf;
	/** Whether presOf's last step includes the point itself (self, desOrSelf, ancstOrSelf). */
	boolean presOfAnchored;
	final List<Constraint> constraints = new ArrayList<>();
	final List<Rule> rules = new ArrayList<>();
	final Map<String, String> vars = new HashMap<>();
	/** The definition's varLst for this node, as stated, or null: Word writes it on the presentation point. */
	org.docx4j.dml.diagram.CTLayoutVariablePropertySet varLst;
	final List<LayoutNode> children = new ArrayList<>();
	final LayoutNode parent;
	/** Document order, for a stable z-order. */
	final int order;

	// ---- layout state
	final Map<String, Double> values = new HashMap<>();
	final Map<String, Double> minValues = new HashMap<>();
	final Map<String, Double> maxValues = new HashMap<>();
	final List<Deferred> deferred = new ArrayList<>();
	List<EqualityGroup> groups = new ArrayList<>();
	Box box;
	/** How far a hand move (custLinFact*) shifted this node after layout, {dx, dy}; null for none. */
	double[] handShift;
	/** The layout definition's uniqueId: on the root only. */
	String layoutId;
	/** A cycle's ring as placed, {cx, cy, r}; null for other nodes. */
	double[] ring;
	/** A curved connector drawn as a blockArc: {adj1, adj2 in degrees, adj3 a fraction}; else null. */
	double[] arc;
	/**
	 * A curved connector routed on a circle (CR-082 phase 8, findings 10): the preset it is cached as, circularArrow
	 * (clockwise) or leftCircularArrow, its adjustments in {@link #adjustments}; or custGeom for a 1D line, whose arc
	 * is {@link #curveArc}. Null for other nodes.
	 */
	String curvePreset;
	/** A 1D curved connector's arcTo, from its box's top left: {start x, start y, radius, stAng, swAng (degrees)}. */
	double[] curveArc;
	/**
	 * The preset's adjustments the algorithm gives this node, by the layout's idx (1 is the preset's first), as
	 * fractions: a pyramid band's slope (pyra); null where the layout's own stand.
	 */
	java.util.Map<Integer, Double> adjustments;
	/** Whether this node's subtree is laid out (its box final). */
	boolean placed;
	/**
	 * Where a run nested across a lin lays its content (its extent with hand scales), the box it
	 * keeps being the size its constraints state, which its parts are sized from; else null.
	 */
	Box slot;

	/**
	 * The box the layout gave the node before its hand scale (custScaleX / Y), set only where one applies; a
	 * constraint reading a placed node's size reads this (Constraints.refreshFromPlaced): Process List's header at
	 * custScaleY 70 % leaves the other columns' header w = 4 x header h at 198.05 (Word's round cr082-edit,
	 * lProcess1-04), where the scaled 34.66 would give 138.72.
	 */
	Box laidOut;
	/**
	 * The scale a hierarchy (or a radial cycle) above this node was fitted to its frame by, which
	 * a length the layout states scales by (a straight line's h); 1 outside one.
	 */
	double hierScale = 1;

	/**
	 * On the root, a cycle whose first rule lets its ring items' width fall from the factor its constraint states to the
	 * rule's (Diverging Radial: 1.25 of the hub to 1): the rule's factor where the layout is laid out at the rule's
	 * state (SmartArtLayout.layout, AlgCycle.arrangeRadial); null at the constraint's.
	 */
	Double ringItemFact;

	/**
	 * On the root: how far a nested composite keeping an aspect moved its hand-scaled content, which reached past the
	 * frame's top or bottom, to centre it (AlgComposite.movedPastFrame); 0 for none. The diagram is then laid out again
	 * smaller (SmartArtLayout.layout).
	 */
	double pastFrame;

	/** Whether a lin holding this hierarchy fitted its scale (AlgHier.placeScaled keeps it). */
	boolean linFitted;
	/** A 1D connector's line, points in the frame (points); else null. */
	List<double[]> path;
	/**
	 * Degrees: the algorithm's rotation (a connector's line, a cycle's item, a pyramid's band or accent); the shape's
	 * rot is added on output.
	 */
	double rotation;
	Double fontSize;
	/** The reference size this node's own last constraint evaluation wrote into values. */
	double[] selfRef;
	/** The minimum size a text-grown node takes. */
	Double growFloorW;
	Double growFloorH;
	/**
	 * The size across its lin's flow the lin gave this node before holding it to the lin's box
	 * (custScaleY applied, no rule growth); null outside a lin.
	 */
	Double linCross;
	/** The factor a rule walk (RuleWalk) grew this node across its lin's flow by; 1 where none did. */
	double ruleGrowth = 1;
	/** The largest size a rule walk lets this node's text take (its first font rule's), or null. */
	Integer ruleCapPt;
	/**
	 * A rule walk's growth drawn as it is, not held to the lin's box: a row with its first node
	 * hand-scaled across whose other nodes stand past the box (RuleWalk's overshoot), or the fill
	 * (every node its hand scale times the box, a node scaled larger than the reference past it).
	 */
	boolean ruleUnheld;
	/**
	 * The size across the lin's flow a rule walk's fill holds this node's row to, before the node's
	 * hand scale across (the lin's box over the reference node's scale); null outside a fill.
	 */
	Double ruleFill;
	/**
	 * On a lin: after a rule walk's fill or overshoot its run is fitted one grid step smaller along
	 * the flow (1023/1024, centred): round cr082-rulewalk's lead 1, measured in every such row,
	 * its mechanism open.
	 */
	boolean ruleLinStep;
	/** The font size (points) a running font search fixed for this node. */
	Double forcedFontPt;
	/** The font types a literal constraint of an ancestor's has set (the node's own literal yields). */
	final java.util.Set<String> ancestorFontTypes = new java.util.HashSet<>();
	/** The margins an ancestor's constraint has set (the node's own yields: Picture Organization Chart's lMarg). */
	final java.util.Set<String> ancestorMarginTypes = new java.util.HashSet<>();
	/** The tree's text context: on the root only. */
	LayoutContext context;
	/** The types holding a font-relative length set during a font search. */
	final java.util.Set<String> fontAssignedTypes = new java.util.HashSet<>();

	LayoutNode(String name, String styleLbl, String moveWith, Point point, LayoutNode parent, int order) {
		this.name = name;
		this.styleLbl = styleLbl;
		this.moveWith = moveWith;
		this.point = point;
		this.parent = parent;
		this.order = order;
	}

	String algType() {
		return alg.type;
	}

	LayoutNode root() {
		LayoutNode n = this;
		while (n.parent != null) {
			n = n.parent;
		}
		return n;
	}

	/** Every node of the subtree, pre-order. */
	List<LayoutNode> flatten() {
		List<LayoutNode> out = new ArrayList<>();
		flatten(this, out);
		return out;
	}

	private static void flatten(LayoutNode n, List<LayoutNode> out) {
		out.add(n);
		for (LayoutNode c : n.children) {
			flatten(c, out);
		}
	}

	@Override
	public String toString() {
		return name + "(" + alg.type + ")" + point + " " + box;
	}
}
