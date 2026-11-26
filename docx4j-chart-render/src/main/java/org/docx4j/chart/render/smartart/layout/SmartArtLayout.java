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
    src/core/diagram/engine/engine.ts, engine-to-result.ts (its collection of the drawn
    nodes), engine-fonts.ts, render-filter.ts and shape-transform.ts at commit
    9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright 2025-present pptx-viewer
    contributors, licensed under the Apache License, Version 2.0. Changed by Plutext: the
    result is the list of shapes the diagram draws, in points, not ooxml's rendered nodes.

 */
package org.docx4j.chart.render.smartart.layout;

import org.docx4j.XmlUtils;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Rule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.chart.render.smartart.layout.DataModel.Point;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;
import org.docx4j.dml.CTRegularTextRun;
import org.docx4j.dml.CTTextBody;
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;

/**
 * Lays a SmartArt diagram out from its own layout definition and data, as Word would cache it in a
 * drawing part (CR-082 phase 4). With a {@link TextMeasure}, the text is fitted as Word fits it:
 * each shape's size and the text body Word caches for it.
 */
public final class SmartArtLayout {

	/** How the text Word would cache is measured: chart-render's text layout. */
	public interface TextMeasure {
		/**
		 * {@code body} laid out in a w x h rectangle (points): {the text block's height, 1 where a
		 * line overflows its width, else 0, the inner width, the inner height}, or null where it has
		 * no lines.
		 */
		double[] measure(CTTextBody body, double w, double h);
	}

	/** A shape the diagram draws, in points from the frame's top left. */
	public static final class Shape {
		public final String layoutNode;
		/** The preset geometry. */
		public final String preset;
		public final double x;
		public final double y;
		public final double w;
		public final double h;
		/** Degrees clockwise. */
		public final double rot;
		/** The presented text, paragraphs joined by newlines. */
		public String text;
		/**
		 * Where the text is laid out (dsp:txXfrm): x, y, w, h and its own turn (degrees: the opposite of
		 * the shape's quarter turns where the text is kept upright), the text rectangle of the geometry
		 * that holds the text over its box: the shape's own, or a folded text carrier's.
		 */
		public double[] textBox;
		final int order;
		final LayoutNode node;
		/** Whether a text carrier was folded into it. */
		boolean folded;
		/** Whether the carrier folded into it is a transition's text node its 1D line carries (foldIntoLine). */
		boolean lineText;
		/** The font size its text is fitted at (points), with a text measure; else null. */
		public Integer fontPt;
		/** Its first paragraph's size (a bullet's or a descendant's is smaller); null as fontPt. */
		public Double firstParagraphPt;
		/** Whether its size is custom text's own (custT), not fitted. */
		boolean customText;
		/** The text body Word would cache, at fontPt; null as fontPt. */
		public CTTextBody textBody;
		/** A 1D connector's line: points relative to x, y; else null. */
		public double[][] path;
		/**
		 * A labelled 1D connector's line beyond its text, relative to x, y: Word caches the line as two paths, cut where
		 * the text box crosses it (path the part before, this the part after); else null (CR-090 phase 1, U5).
		 */
		public double[][] path2;
		/** A 1D curved connector's arc, relative to x, y: {start x, start y, radius, stAng, swAng (degrees)}; else null. */
		public double[] arc;
		/** The points it presents, in order, those folded into it last. */
		List<Point> points = new ArrayList<>();
		/** The node whose tx parameters lay its text out (a folded carrier, else its own). */
		LayoutNode paramsNode;
		/** The node whose box and constraints size its text (a carrier, else its own). */
		LayoutNode textNode;

		Shape(LayoutNode node, String layoutNode, String preset, double x, double y, double w, double h, double rot,
				String text, int order) {
			this.node = node;
			this.layoutNode = layoutNode;
			this.preset = preset;
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.rot = rot;
			this.text = text;
			this.order = order;
		}

		@Override
		public String toString() {
			return String.format("%s %s [%.4f %.4f %.4f %.4f] rot=%.1f '%s'", layoutNode, preset, x, y, w, h, rot,
					text.replace('\n', '|'));
		}
	}

	/** The result: the shapes, or the reason the engine declined. */
	public static final class Result {
		public final List<Shape> shapes;
		/** null when laid out, else why not. */
		public final String declined;
		/** The presentation tree laid out, every layout node instance (CR-082 phase 5's presentation points); null if declined. */
		final LayoutNode root;

		Result(List<Shape> shapes, String declined) {
			this(shapes, declined, null);
		}

		Result(List<Shape> shapes, String declined, LayoutNode root) {
			this.shapes = shapes;
			this.declined = declined;
			this.root = root;
		}
	}

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SmartArtLayout.class);

	private SmartArtLayout() {
	}

	/**
	 * The text rectangle of a shape's geometry (its preset with the layout's adjustments) over its
	 * box, in points, turned with the shape by quarter turns: Word's dsp:txXfrm. Quarter turns only
	 * (Word also snaps upright text at other angles: Converging Arrows, not ported).
	 */
	static double[] textBox(Shape s) {
		org.docx4j.dml.CTPresetGeometry2D prst = presetGeometry(s.node, s.preset);
		if (prst == null || !(s.w > 0) || !(s.h > 0)) {
			return new double[] { s.x, s.y, s.w, s.h, 0 };
		}
		java.awt.geom.Rectangle2D.Double r = org.docx4j.model.shapes.ShapeGeometry
				.outlines(prst, Math.round(s.w * 12700), Math.round(s.h * 12700)).getTextRectangle();
		double x = s.x + r.x, y = s.y + r.y, w = r.width, h = r.height;
		// the text is kept upright by autoTxRot upr (the default; every cached sp with text is upright)
		// at any quarter turn, by grav only upside down (measured at 90 and 270, not at 180)
		long quarters = Math.round(s.rot / 90);
		String autoTxRot = s.node.alg.param("autoTxRot") == null ? "upr" : s.node.alg.param("autoTxRot");
		boolean upright = "upr".equals(autoTxRot) || ("grav".equals(autoTxRot) && Math.floorMod(quarters, 4) == 2);
		// either way the text rectangle's centre turns with the shape; upright text also swaps its sides, and is
		// turned back by the opposite quarter turns (Word's txXfrm rot: 90 on a shape at 270, Horizontal Bullet List 6)
		double textRot = 0;
		if (Math.abs(s.rot - quarters * 90) < 1e-6 && quarters % 4 != 0) {
			if (upright) {
				// held to [-180, 180): -90 on a shape at 90 (Vertical Block List), -180 at 180 (Inverted Pyramid),
				// 90 at 270 (Horizontal Bullet List 6)
				textRot = Math.floorMod(-quarters * 90 + 180, 360) - 180;
			}
			double cx = s.x + s.w / 2, cy = s.y + s.h / 2;
			double dx = x + w / 2 - cx, dy = y + h / 2 - cy;
			double rad = Math.toRadians(quarters * 90);
			double ndx = dx * Math.cos(rad) - dy * Math.sin(rad), ndy = dx * Math.sin(rad) + dy * Math.cos(rad);
			if (upright && quarters % 2 != 0) {
				double t = w;
				w = h;
				h = t;
			}
			x = cx + ndx - w / 2;
			y = cy + ndy - h / 2;
		}
		return new double[] { x, y, w, h, textRot };
	}

	/**
	 * A carrier's text box in the shape that draws it: its turn plus the carrier's own turn relative to
	 * the shape, in [0, 360) (Descending Block List's carrier at -90 under grav: Word's txXfrm rot 270).
	 */
	static double[] turnedBy(double[] textBox, double rot) {
		double[] out = java.util.Arrays.copyOf(textBox, 5);
		double r = ((rot % 360) + 360) % 360;
		if (Math.abs(r) > 1e-9 && Math.abs(r - 360) > 1e-9) {
			out[4] = textBox.length > 4 ? textBox[4] + r : r;
		}
		return out;
	}

	/** Angle adjustments whose default (0) doesn't show them to be angles, and the rest, by name. */
	private static final java.util.Set<String> ANGLE_GUIDES = new java.util.HashSet<>(java.util.Arrays.asList(
			"pie.adj1", "pie.adj2", "arc.adj1", "arc.adj2", "blockArc.adj1", "blockArc.adj2", "chord.adj1",
			"chord.adj2", "circularArrow.adj2", "circularArrow.adj3", "circularArrow.adj4", "leftCircularArrow.adj2",
			"leftCircularArrow.adj3", "leftCircularArrow.adj4", "leftRightCircularArrow.adj2",
			"leftRightCircularArrow.adj3", "leftRightCircularArrow.adj4", "mathNotEqual.adj2"));

	/** The preset with the layout's adjustments, a layout's idx n being the preset's nth. */
	static org.docx4j.dml.CTPresetGeometry2D presetGeometry(LayoutNode n, String preset) {
		org.docx4j.dml.STShapeType type;
		try {
			type = org.docx4j.dml.STShapeType.fromValue(preset);
		} catch (IllegalArgumentException e) {
			return null;
		}
		org.docx4j.dml.CTPresetGeometry2D g = new org.docx4j.dml.CTPresetGeometry2D();
		g.setPrst(type);
		java.util.Map<Integer, Double> adj = n.adjustments != null ? n.adjustments : n.shape == null ? null : n.shape.adj;
		if (n.arc != null) {
			// a ring's arc: its start and end angles and its thickness, the node's own
			adj = new java.util.LinkedHashMap<>();
			adj.put(1, n.arc[0]);
			adj.put(2, n.arc[1]);
			adj.put(3, n.arc[2]);
		}
		if (adj == null || adj.isEmpty()) {
			return g;
		}
		// the preset's adjustments in order: a layout's idx n is the nth (adj, or hexagon's vf)
		java.util.List<String> names = new java.util.ArrayList<>();
		java.util.Map<String, Double> defaults = new java.util.HashMap<>();
		org.docx4j.dml.CTCustomGeometry2D def = org.docx4j.model.shapes.PresetGeometries.getInstance().get(preset);
		if (def != null && def.getAvLst() != null) {
			for (org.docx4j.dml.CTGeomGuide gd : def.getAvLst().getGd()) {
				names.add(gd.getName());
				String f = gd.getFmla() == null ? "" : gd.getFmla().trim();
				try {
					defaults.put(gd.getName(), f.startsWith("val ") ? Double.parseDouble(f.substring(4).trim()) : 0);
				} catch (NumberFormatException e) {
					defaults.put(gd.getName(), 0.0);
				}
			}
		}
		org.docx4j.dml.CTGeomGuideList av = new org.docx4j.dml.CTGeomGuideList();
		for (java.util.Map.Entry<Integer, Double> e : adj.entrySet()) {
			int i = e.getKey();
			String name = i >= 1 && i <= names.size() ? names.get(i - 1) : "adj" + i;
			Double d = defaults.get(name);
			// a layout gives an angle in degrees (60,000ths in DrawingML), a length as a fraction
			boolean angle = ANGLE_GUIDES.contains(preset + "." + name) || (d != null && Math.abs(d) >= 1_000_000);
			org.docx4j.dml.CTGeomGuide gd = new org.docx4j.dml.CTGeomGuide();
			gd.setName(name);
			gd.setFmla("val " + Math.round(e.getValue() * (angle ? 60000 : 100000)));
			av.getGd().add(gd);
		}
		g.setAvLst(av);
		return g;
	}

	/** Lay out {@code data} with {@code layout} in a frame of {@code w} x {@code h} points, its text unsized. */
	public static Result layout(CTDataModel data, CTDiagramDefinition layout, double w, double h) {
		return layout(data, layout, w, h, null);
	}

	/**
	 * Lay out {@code data} with {@code layout} in a frame of {@code w} x {@code h} points, its text
	 * fitted with {@code measure} (null: unsized, and nothing sized by text).
	 */
	public static Result layout(CTDataModel data, CTDiagramDefinition layout, double w, double h, TextMeasure measure) {
		LayoutDefinition def = LayoutDefinition.of(layout);
		if (def == null) {
			return new Result(Collections.emptyList(), "no layout node");
		}
		DataModel model = DataModel.of(data);
		String dir = null;
		if (model.doc.source != null && model.doc.source.getPrSet() != null) {
			String d = LayoutDefinition.variables(model.doc.source.getPrSet().getPresLayoutVars()).get("dir");
			dir = "rev".equals(d) ? "rev" : null;
		}
		LayoutNode root = PresentationTree.build(def, model.doc, dir);
		if (root == null) {
			return new Result(Collections.emptyList(), "empty tree");
		}
		for (LayoutNode n : root.flatten()) {
			if (!LayoutDriver.SUPPORTED.contains(n.algType())) {
				return new Result(Collections.emptyList(), "algorithm " + n.algType());
			}
			if (AlgHier.isUnplacedAssistant(n)) {
				return new Result(Collections.emptyList(), "assistant beside its manager");
			}
		}
		root.context = new LayoutContext(measure);
		root.layoutId = def.uniqueId;
		List<Shape> shapes = layoutAndFit(root, w, h, measure, 0, 0);
		double fw = w, fh = h, dx = 0, dy = 0;
		if (root.pastFrame > 1e-6 && h > 0 && !hasConnector(root)) {
			// a nested composite centred content that reached past the frame (AlgComposite.movedPastFrame): once more, in
			// a frame smaller by h / (h + that), centred; what the second layout carries past it stands
			LayoutNode again = PresentationTree.build(def, model.doc, dir);
			if (again != null) {
				double f = h / (h + root.pastFrame);
				fw = w * f;
				fh = h * f;
				dx = (w - fw) / 2;
				dy = (h - fh) / 2;
				again.context = new LayoutContext(measure);
				again.layoutId = def.uniqueId;
				root = again;
				shapes = layoutAndFit(root, fw, fh, measure, dx, dy);
			}
		}
		Rule widthRule = ringItemWidthRule(root);
		if (widthRule != null && root.pastFrame <= 1e-6) {
			// a ring whose first rule lets its items' width fall to a smaller factor of the hub (Diverging Radial: the
			// spokes 1.25 of the hub, the rule 1): Word lays it out at the rule's state, hub and spokes one size, whatever
			// the text (one letter, one word, a sentence a spoke; 3 and 5 spokes; 650 x 400 and 400 x 400), unless the
			// spokes' text then fits only at a clearly smaller size: a sentence a spoke at 400 x 400 stays at the
			// constraint's 1.25, 15 pt for the 13 it would have (3 spokes) and 13 or 14 for 12 (5), while 16 to 15, 38 to
			// 35 and 33 to 30 take the rule, and a survey deck's 10 to 9 does not. The line is above 0.900 and at most
			// 0.909 of the size: more than 0.9 here (Word's round cr090-radial, u06; CR-090 phase 1). Further rules of
			// the list (0.9 to 0.5) were never seen taken
			LayoutNode again = PresentationTree.build(def, model.doc, dir);
			if (again != null) {
				again.context = new LayoutContext(measure);
				again.layoutId = def.uniqueId;
				again.ringItemFact = widthRule.fact;
				List<Shape> ruled = layoutAndFit(again, fw, fh, measure, dx, dy);
				Integer before = smallestFont(shapes, widthRule.forName), after = smallestFont(ruled, widthRule.forName);
				if (measure != null && hasCustomText(shapes, widthRule.forName)) {
					// the two states again with the custom text fitted as any other, for the sizes alone
					CTDataModel fitted = XmlUtils.deepCopy(data);
					if (fitted.getPtLst() != null) {
						for (org.docx4j.dml.diagram.CTPt pt : fitted.getPtLst().getPt()) {
							if (pt.getPrSet() != null) {
								pt.getPrSet().setCustT(null);
							}
						}
					}
					DataModel plain = DataModel.of(fitted);
					Integer[] sizes = new Integer[2];
					for (int i = 0; i < 2; i++) {
						LayoutNode tree = PresentationTree.build(def, plain.doc, dir);
						if (tree != null) {
							tree.context = new LayoutContext(measure);
							tree.layoutId = def.uniqueId;
							tree.ringItemFact = i == 0 ? null : widthRule.fact;
							sizes[i] = smallestFont(layoutAndFit(tree, fw, fh, measure, dx, dy), widthRule.forName);
						}
					}
					before = sizes[0];
					after = sizes[1];
				}
				// custom text (custT) is judged by the size it would be fitted at, not the size it keeps (the survey's
				// s82-301bc1f28f-02: every text custom at 9 and 10 pt, long labels in small spokes, Word's spokes at the
				// constraint's 1.25 of the hub before their hand scales; s82-2196321fce-01, custom too, takes the rule)
				if (before == null || after == null || after > RING_RULE_FONT_SHARE * before + 1e-9) {
					root = again;
					shapes = ruled;
				}
			}
		}
		if (measure != null && RuleWalk.grow(shapes, measure)) {
			// a node grew between its font rules: a fresh tree (a laid-out one keeps state) laid out
			// around it, its text fitted there
			LayoutNode again = PresentationTree.build(def, model.doc, dir);
			if (again != null && RuleWalk.carry(root, again)) {
				again.context = new LayoutContext(measure);
				again.layoutId = def.uniqueId;
				root = again;
				shapes = layoutAndFit(root, fw, fh, measure, dx, dy);
			} else {
				log.warn("diagram {}: its tree built again differs; its nodes not grown", def.uniqueId);
			}
		}
		return new Result(shapes, null, root);
	}

	/** The share of the constraint state's text size the ring items' text must exceed for their first w rule to be taken. */
	static final double RING_RULE_FONT_SHARE = 0.9;

	/**
	 * The root cycle's first rule where it is one on its ring items' width with a factor (no value), below the factor
	 * the cycle's constraint sizes those items by from another child (the hub); else null.
	 */
	private static Rule ringItemWidthRule(LayoutNode root) {
		if (!"cycle".equals(root.algType()) || root.rules.isEmpty()) {
			return null;
		}
		Rule r = root.rules.get(0);
		if (!"w".equals(r.type) || !"ch".equals(r.rel) || r.forName == null || Double.isNaN(r.fact) || !Double.isNaN(r.val)) {
			return null;
		}
		for (LayoutDefinition.Constraint c : root.constraints) {
			if ("w".equals(c.type) && "ch".equals(c.rel) && r.forName.equals(c.forName) && "ch".equals(c.refFor)
					&& c.refForName != null && !c.refForName.equals(c.forName) && "w".equals(c.refType) && c.fact > r.fact + 1e-9) {
				return r;
			}
		}
		return null;
	}

	/** Whether a shape of the layout node named presents custom text (custT). */
	private static boolean hasCustomText(List<Shape> shapes, String name) {
		for (Shape s : shapes) {
			if (name.equals(s.layoutNode) && customSize(s.points) != null) {
				return true;
			}
		}
		return false;
	}

	/** The smallest fitted text size among the shapes of the layout node named; null where none has one. */
	private static Integer smallestFont(List<Shape> shapes, String name) {
		Integer least = null;
		for (Shape s : shapes) {
			if (name.equals(s.layoutNode) && s.fontPt != null && (least == null || s.fontPt < least)) {
				least = s.fontPt;
			}
		}
		return least;
	}

	private static boolean hasConnector(LayoutNode root) {
		for (LayoutNode n : root.flatten()) {
			if ("conn".equals(n.algType())) {
				return true;
			}
		}
		return false;
	}

	/** Lays the tree out in a w x h frame and moves it by (dx, dy), then collects and fits its shapes. */
	private static List<Shape> layoutAndFit(LayoutNode root, double w, double h, TextMeasure measure, double dx, double dy) {
		LayoutDriver.layoutTree(root, w, h);
		if (dx != 0 || dy != 0) {
			java.util.Set<Box> moved = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
			for (LayoutNode n : root.flatten()) {
				if (n.box != null && moved.add(n.box)) {
					n.box.x += dx;
					n.box.y += dy;
				}
			}
		}
		List<Shape> shapes = new ArrayList<>();
		collect(Collections.singletonList(root), shapes);
		foldTextCarriers(shapes);
		if (measure != null) {
			fitText(shapes, measure);
		}
		return shapes;
	}

	/**
	 * Every shape's text fitted (ooxml's engine-fonts.ts): each node's text, then the sizes resolved
	 * together (FontGroups). An sp shape presenting the point a tx shape presents shows its text at
	 * the tx shape's size (Vertical Action List's bgOutline at parentText's).
	 */
	private static void fitText(List<Shape> shapes, TextMeasure measure) {
		java.util.Map<LayoutNode, NodeText> texts = new java.util.LinkedHashMap<>();
		java.util.Map<LayoutNode, double[]> boxes = new java.util.IdentityHashMap<>();
		java.util.Map<Point, LayoutNode> txBySource = new java.util.HashMap<>();
		for (Shape s : shapes) {
			// a connector's text isn't fitted here (below), but for a text node folded into a line (foldIntoLine)
			if (s.textNode == null || s.textBox == null || "conn".equals(s.node.algType()) && !s.lineText) {
				continue;
			}
			NodeText t = NodeText.of(s.paramsNode, s.points, s.textNode);
			if (t == null || t.isEmpty()) {
				continue;
			}
			texts.put(s.textNode, t);
			boxes.put(s.textNode, new double[] { s.textBox[2], s.textBox[3] });
			if ("tx".equals(s.textNode.algType()) && !s.points.isEmpty()) {
				txBySource.putIfAbsent(s.points.get(0), s.textNode);
			}
		}
		// custom text (custT): the points' own sizes, not fitted
		java.util.Map<LayoutNode, Double> custom = new java.util.IdentityHashMap<>();
		for (Shape s : shapes) {
			Double sz = s.textNode == null || !texts.containsKey(s.textNode) ? null : customSize(s.points);
			if (sz != null) {
				custom.put(s.textNode, sz);
			}
		}
		java.util.Map<LayoutNode, LayoutNode> twinOf = new java.util.IdentityHashMap<>();
		List<FontGroups.Entry> entries = new ArrayList<>();
		for (Shape s : shapes) {
			NodeText t = s.textNode == null ? null : texts.get(s.textNode);
			if (t == null || twinOf.containsKey(s.textNode) || custom.containsKey(s.textNode)) {
				continue;
			}
			LayoutNode twin = "tx".equals(s.textNode.algType()) || s.points.isEmpty() ? null : txBySource.get(s.points.get(0));
			if (twin != null && twin != s.textNode && texts.containsKey(twin)) {
				twinOf.put(s.textNode, twin);
			} else {
				double[] b = boxes.get(s.textNode);
				entries.add(new FontGroups.Entry(s.textNode, t, b[0], b[1]));
			}
		}
		java.util.Map<LayoutNode, Integer> sizes = FontGroups.resolve(entries, measure);
		for (java.util.Map.Entry<LayoutNode, Double> e : custom.entrySet()) {
			sizes.put(e.getKey(), (int) Math.round(e.getValue()));
		}
		for (java.util.Map.Entry<LayoutNode, LayoutNode> e : twinOf.entrySet()) {
			Integer size = sizes.get(e.getValue());
			if (size != null) {
				sizes.put(e.getKey(), size);
			}
		}
		for (Shape s : shapes) {
			NodeText t = s.textNode == null ? null : texts.get(s.textNode);
			Integer size = t == null ? null : sizes.get(s.textNode);
			if (size == null) {
				continue;
			}
			s.fontPt = size;
			Double own = custom.get(s.textNode);
			s.firstParagraphPt = own != null ? t.firstParagraphPt(own) : (double) t.size(t.paragraphs.get(0), size);
			s.customText = own != null;
			s.textBody = TextFit.body(s.textNode, t, size, sizes::get);
		}
		// a connector's text at the size of the visible shape that presents the same point, not fitted to the connector:
		// Numbered Dots' connector, a bar 2.5pt high caching its transition's number at the number circle's 36 (CR-082
		// phase 8). Where a hidden text box of the point draws the text (a labelled arrow's connectorText: Basic Process
		// and others), the connector has none of its own (review)
		for (Shape s : shapes) {
			// its own text only, not a carrier's merged into it (MoveWithMerge), which stays as it was
			if (!"conn".equals(s.node.algType()) || s.textNode != s.node || s.points.isEmpty()) {
				continue;
			}
			NodeText t = NodeText.of(s.paramsNode, s.points, s.textNode);
			if (t == null || t.isEmpty()) {
				continue;
			}
			Point p = s.points.get(0);
			boolean carried = false;
			for (Shape o : shapes) {
				if (o != s && o.node.shape != null && o.node.shape.hideGeom && "tx".equals(o.node.algType()) && o.points.contains(p)) {
					carried = true;
				}
			}
			for (Shape o : carried ? java.util.Collections.<Shape>emptyList() : shapes) {
				if (o != s && o.fontPt != null && !"conn".equals(o.node.algType()) && o.node.shape != null && !o.node.shape.hideGeom
						&& o.points.contains(p)) {
					int size = o.fontPt;
					s.fontPt = size;
					s.firstParagraphPt = (double) t.size(t.paragraphs.get(0), size);
					s.textBody = TextFit.body(s.textNode, t, size, n -> size);
					break;
				}
			}
		}
	}

	/**
	 * Where any point with text the shape presents is custom text (prSet custT, ECMA-376 Part 1, 21.4.3.7: its
	 * formatting set by hand), Word fits none of the shape's text (NodeText.customShape): the first custom point's
	 * first run size (points; 36 where it states none), or null where no point is custom. Points without text of their
	 * own (a transition the shape also presents) don't count. Measured with every point custom (Word's round
	 * cr082-vlist), with the node custom and its child not (round cr082-edit, FramedTextPicture-02, vProcess5-03) and
	 * with the child custom and the node not (round cr082-open, op06-07).
	 */
	static Double customSize(List<Point> points) {
		for (Point p : points) {
			if (p.source == null || p.source.getT() == null || p.source.getT().getP().isEmpty()) {
				continue;
			}
			if (p.source.getPrSet() == null || !Boolean.TRUE.equals(p.source.getPrSet().isCustT())) {
				continue;
			}
			for (org.docx4j.dml.CTTextParagraph para : p.source.getT().getP()) {
				for (Object o : para.getEGTextRun()) {
					Object v = o instanceof JAXBElement ? ((JAXBElement<?>) o).getValue() : o;
					if (v instanceof CTRegularTextRun && ((CTRegularTextRun) v).getRPr() != null
							&& ((CTRegularTextRun) v).getRPr().getSz() != null) {
						return ((CTRegularTextRun) v).getRPr().getSz() / 100.0;
					}
				}
			}
			return (double) NodeText.UNFITTED_PT;
		}
		return null;
	}

	/**
	 * The size (points, w and h) of a node's text rectangle over a w x h box: the preset's, in the
	 * shape's own frame (a quarter-turned shape's sides swapped), read back upright where autoTxRot
	 * keeps the text upright (ooxml's textBoxAt).
	 */
	static double[] textRectSize(LayoutNode n, double boxW, double boxH) {
		double rot = n.shape == null ? 0 : n.shape.rot;
		long quarter = Math.round(rot / 90);
		boolean sideways = Math.abs(quarter) % 2 == 1 && Math.abs(rot - quarter * 90) < 1e-6;
		double w = sideways ? boxH : boxW;
		double h = sideways ? boxW : boxH;
		org.docx4j.dml.CTPresetGeometry2D prst = n.shape == null || n.shape.type == null ? null
				: presetGeometry(n, n.shape.type);
		double tw = w, th = h;
		if (prst != null && w > 0 && h > 0) {
			java.awt.geom.Rectangle2D.Double r = org.docx4j.model.shapes.ShapeGeometry
					.outlines(prst, Math.round(w * 12700), Math.round(h * 12700)).getTextRectangle();
			tw = Math.max(0, r.width);
			th = Math.max(0, r.height);
		}
		String autoTxRot = n.alg.param("autoTxRot") == null ? "upr" : n.alg.param("autoTxRot");
		return sideways && "upr".equals(autoTxRot) ? new double[] { th, tw } : new double[] { tw, th };
	}

	/**
	 * A transition's text node held by a 1D connector (Basic Radial's connTx, a hidden tx node under the conn node) is
	 * no shape of its own in Word's cache: the line carries the text (Word's round cr090-radial2, v08; CR-090 phase 1
	 * findings 7.2, U5). Its text box is centred on the line, at the size the node's rules let it grow to (connTx: w 0.8
	 * and h 1 of the connector's length), turned with the line as a shape of its own would be (grav: upright at 180
	 * only), and the line is cut where the box crosses it (two paths, the gap the box's width).
	 *
	 * <p>Word's measured boxes: the first connector's at the rules' limits; the others' only as large as their text
	 * needs at the size the first set (0.777 and 0.911 of the length for "to" at 26 pt), which isn't ported: their
	 * boxes and gaps here are the limits' (the gap 0.37 pt wider each side).</p>
	 */
	private static boolean foldIntoLine(List<Shape> shapes, Shape c) {
		LayoutNode conn = c.node.parent;
		if (conn == null || !"conn".equals(conn.algType()) || !"tx".equals(c.node.algType())) {
			return false;
		}
		Shape line = null;
		for (Shape t : shapes) {
			if (t.node == conn && t.path != null && t.path.length == 2 && t.arc == null && !t.folded) {
				line = t;
				break;
			}
		}
		Double w = grown(c.node, "w"), h = grown(c.node, "h");
		if (line == null || w == null || h == null || !(w > 0) || !(h > 0)) {
			return false;
		}
		double cx = line.x + line.w / 2, cy = line.y + line.h / 2;
		Shape box = new Shape(c.node, c.layoutNode, "rect", cx - w / 2, cy - h / 2, w, h, line.rot, c.text, c.order);
		line.text = c.text;
		line.textBox = textBox(box);
		line.folded = true;
		line.lineText = true;
		line.points = c.points;
		line.paramsNode = c.node;
		line.textNode = c.node;
		// the line's own frame is the box's: the gap is the text box's width along it, about its middle
		double[] a = line.path[0], b = line.path[1];
		double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
		if (w < len) {
			double t0 = 0.5 - w / (2 * len), t1 = 0.5 + w / (2 * len);
			double[] p0 = { a[0] + (b[0] - a[0]) * t0, a[1] + (b[1] - a[1]) * t0 };
			double[] p1 = { a[0] + (b[0] - a[0]) * t1, a[1] + (b[1] - a[1]) * t1 };
			line.path = new double[][] { a, p0 };
			line.path2 = new double[][] { p1, b };
		}
		return true;
	}

	/**
	 * A text node's w or h at the factor the first rule on the node itself lets it grow to (a rule of fact only:
	 * connTx's w from 0.05 to 0.8 of its userA), of the reference its constraint names; a reference the parent states
	 * for its children (the conn node's userA = connDist) read from the parent, the node's own being resolved before
	 * the connector is placed. Null where the node's size isn't stated so.
	 */
	static Double grown(LayoutNode n, String type) {
		LayoutDefinition.Constraint own = null;
		for (LayoutDefinition.Constraint k : n.constraints) {
			if (type.equals(k.type) && "self".equals(k.rel) && k.refType != null && !"none".equals(k.refType) && k.fact > 0) {
				own = k;
			}
		}
		if (own == null) {
			return null;
		}
		Double ref = null;
		if (n.parent != null) {
			for (LayoutDefinition.Constraint k : n.parent.constraints) {
				if (own.refType.equals(k.type) && "ch".equals(k.rel) && (k.forName == null || k.forName.equals(n.name)) && k.refType != null
						&& n.parent.values.get(k.refType) != null) {
					ref = n.parent.values.get(k.refType) * (k.fact > 0 ? k.fact : 1);
				}
			}
		}
		if (ref == null) {
			ref = n.values.get(own.refType);
		}
		if (ref == null || !(ref > 0)) {
			return null;
		}
		double fact = own.fact;
		for (Rule r : n.rules) {
			if (type.equals(r.type) && "self".equals(r.rel) && Double.isNaN(r.val) && !Double.isNaN(r.fact) && r.fact > 0) {
				fact = Math.max(fact, r.fact);
				break;
			}
		}
		return fact * ref;
	}

	/**
	 * A hidden text carrier (hideGeom, with text) that presents everything a visible shape made for
	 * the same data point presents is no shape of its own in Word's cache: its text is drawn by that
	 * shape, laid out in the carrier's box (the shape's dsp:txXfrm). Basic Venn's circ1Tx goes into
	 * its circle. moveWith's rule without the attribute; the nearest such shape before the carrier is
	 * taken, else the nearest after.
	 *
	 * <p>A transition's text node held by a 1D connector folds into the line instead (foldIntoLine).
	 * Not measured: a carrier covering two visible shapes of its point (the nearest in document
	 * order is taken); a carrier of a transition's text held by a 2D connector (an arrow), which
	 * isn't folded, so a labelled arrow would be drawn twice.</p>
	 */
	private static void foldTextCarriers(List<Shape> shapes) {
		for (int i = 0; i < shapes.size(); i++) {
			Shape c = shapes.get(i);
			if (c.textBox == null) {
				c.textBox = textBox(c);
			}
			// an empty one is here only where Word keeps it (keptEmpty); it folds as one with text would, and is then
			// simply no shape (review, phase 8)
			boolean empty = c.text.trim().isEmpty();
			if (c.node.shape == null || !c.node.shape.hideGeom || empty && !keptEmpty(c.node)
					|| "conn".equals(c.node.algType())) {
				continue;
			}
			if (!empty && foldIntoLine(shapes, c)) {
				shapes.remove(i--);
				continue;
			}
			Shape target = null;
			for (int d = 1; target == null && d < shapes.size(); d++) {
				for (int j : new int[] { i - d, i + d }) {
					if (j < 0 || j >= shapes.size()) {
						continue;
					}
					Shape t = shapes.get(j);
					List<Point> own = MoveWithMerge.sources(t.node);
					if (t.node.point == c.node.point && !t.node.shape.hideGeom && !own.isEmpty()
							&& MoveWithMerge.sources(c.node).containsAll(own) && !"conn".equals(t.node.algType())) {
						target = t;
						break;
					}
				}
			}
			if (empty) {
				// nothing to give the target: the carrier is no shape, the target as it was
				if (target != null) {
					shapes.remove(i--);
				}
				continue;
			}
			if (target == null || target.folded) {
				// a second carrier for one shape: the first is kept (none in the gallery)
				if (target != null) {
					log.warn("SmartArt: a second text carrier, " + c.layoutNode + ", for " + target.layoutNode);
				}
				continue;
			}
			target.text = c.text;
			// a carrier placed from the shape by its constraints followed the shape's hand scale already (AlgComposite.follows:
			// Basic Pyramid's levelTx, round cr082-step3 p1-02); one placed on its own is scaled with the shape here
			boolean followed = target.node.name != null && target.node.name.equals(AlgComposite.follows(c.node));
			target.textBox = turnedBy(followed ? c.textBox : withHandScaleOf(c.textBox, target), c.rot - target.rot);
			target.folded = true;
			target.points = c.points;
			target.paramsNode = c.node;
			target.textNode = c.node;
			shapes.remove(i--);
		}
	}

	/**
	 * A carrier's text box scaled with the shape it folds into, about the shape's centre, by the shape's custScaleX / Y:
	 * Word's round cr082-edit, Basic Venn venn1-04 (circ1 at custScaleY 70 %: its txXfrm 176 x 75.60 for 176 x 108, its
	 * centre 16.80 above the circle's for 24.00) and Staggered Process vProcess5-05 (ThreeNodes_1 at 70 %: the carrier's
	 * 0..120 to 18..102, the text then 26 pt for 37) and -02 (ThreeNodes_3 at 40.208 x 36.531 %: 171.19 wide for 425.76).
	 * The carrier's own place in the layout is the unscaled one (the hand edits come after it).
	 */
	private static double[] withHandScaleOf(double[] tb, Shape target) {
		double sx = AlgLinear.custScale(target.node, true), sy = AlgLinear.custScale(target.node, false);
		if (tb == null || sx == 1 && sy == 1 || !(sx > 0) || !(sy > 0)) {
			return tb;
		}
		double cx = target.x + target.w / 2, cy = target.y + target.h / 2;
		double[] out = tb.clone();
		out[0] = cx + (tb[0] - cx) * sx;
		out[1] = cy + (tb[1] - cy) * sy;
		out[2] = tb[2] * sx;
		out[3] = tb[3] * sy;
		return out;
	}

	/** Each sibling group in document order, with its moveWith merge applied. */
	private static void collect(List<LayoutNode> siblings, List<Shape> out) {
		MoveWithMerge merge = MoveWithMerge.of(siblings);
		for (LayoutNode n : siblings) {
			if (!merge.suppressed.contains(n)) {
				Shape s = shape(n, merge.extraByTarget.get(n.name));
				if (s != null) {
					LayoutNode carrier = merge.carrierByTarget.get(n.name);
					// the carrier's box holds the text only where it is a text node: Organization Chart's
					// rootConnector (an sp, a fifth of rootText's width) leaves the text in rootText's box
					Shape from = carrier == null || !"tx".equals(carrier.algType()) ? null : shape(carrier, null);
					s.textBox = from != null ? turnedBy(textBox(from), from.rot - s.rot) : textBox(s);
					// the carrier sizes the text where it is a tx node (engine-to-result.ts)
					if (carrier != null && "tx".equals(carrier.algType())) {
						s.textNode = carrier;
					}
					out.add(s);
				}
			}
			collect(n.children, out);
		}
	}

	private static Shape shape(LayoutNode n, List<Point> folded) {
		if (n.shape == null || n.shape.type == null || n.box == null) {
			return null;
		}
		// a connector between hand-moved nodes that meet is cached with no length
		boolean conn = "conn".equals(n.algType());
		// a line shape, a rule (Tab List's, Lined List's: Word caches it with a height of 0), is one-dimensional too
		// (CR-082 phase 8)
		boolean line = "line".equals(n.shape.type) || "straightConnector1".equals(n.shape.type);
		if (conn && (n.path != null || n.curveArc != null) || line) {
			// a 1D line: one of its sides may be of no length
			if (!(n.box.w > 0 || n.box.h > 0)) {
				return null;
			}
		} else if (!(n.box.h > 0) || !(n.box.w > 0 || (conn && n.box.w == 0))) {
			return null;
		}
		String text = text(n, folded);
		// the points the node presents, in presOf order: its content points (MoveWithMerge.sources), and a transition it
		// presents, a paragraph of its own as a node is: one with text of its own (Text Card's numbers: numberText
		// presents its sibTrans, whose text is "01") fitted as a point's is, one without text an empty paragraph (Bubble
		// Picture List's parent_text, presOf desOrSelf: Word caches a bullet paragraph for each child's parTrans and for
		// every sibTrans but the last, and fits the block with them: 30, 22, 17 and 12 for one to five children, Word's
		// round cr082-fit8; CR-082 phase 8 findings 8.3). A transition the data has no point for is none (not measured)
		List<Point> points = new ArrayList<>();
		for (Point p : n.presOf) {
			if ((p.isContent() || p.source != null) && !points.contains(p)) {
				points.add(p);
			}
		}
		if (folded != null) {
			for (Point p : folded) {
				if (!points.contains(p)) {
					points.add(p);
				}
			}
		}
		Shape s = shape(n, folded, text);
		if (s != null && n.path != null) {
			s.path = new double[n.path.size()][];
			for (int i = 0; i < n.path.size(); i++) {
				s.path[i] = new double[] { n.path.get(i)[0] - s.x, n.path.get(i)[1] - s.y };
			}
		}
		if (s != null && n.curveArc != null && "custGeom".equals(n.curvePreset)) {
			s.arc = n.curveArc.clone();
		}
		if (s != null) {
			s.points = points;
			s.paramsNode = n;
			s.textNode = n;
		}
		return s;
	}

	/**
	 * A hidden text node with no text that Word caches all the same (CR-082 phase 8): a node's own text box (its point a
	 * node, not a transition) where the layout states no bullets (Small Dots' descText, Alternating Circle Process's
	 * bigDesc and mediumDesc: the gallery's every such node). Where it states them, a bulletEnabled variable (even
	 * {@code <bulletEnabled/>}, val false: Vertical Action List's descendantText) or a stBulletLvl parameter (Process
	 * Arrows' childTextHidden), as in Basic Chevron Process's desTx and nine more, and where it presents a transition
	 * (connectorText, connTx), Word leaves it out. Where it carries the text of a visible shape of its point, it folds
	 * into that shape (foldTextCarriers). The variables are the definition's, and where the data holds Word's
	 * presentation points, their presLayoutVars (which Word writes as the definition states them).
	 */
	private static boolean keptEmpty(LayoutNode n) {
		if (!"tx".equals(n.algType()) || n.vars.containsKey("bulletEnabled") || n.alg.param("stBulletLvl") != null || n.point == null
				|| !n.point.isContent()) {
			return false;
		}
		for (Point p : n.presOf) {
			if (!p.isContent()) {
				return false;
			}
		}
		return true;
	}

	private static Shape shape(LayoutNode n, List<Point> folded, String text) {
		String preset;
		if ("conn".equals(n.algType())) {
			preset = AlgConnector.preset(n);
			if (preset == null) {
				return null;
			}
		} else {
			// a hidden sp with text (Gear's gear1srcNode and gear1dstNode, connection sites presenting the node, which
			// the gear shows) is no shape of Word's cache either (round cr082-cyc, findings 11.4)
			if (n.shape.hideGeom && (text.trim().isEmpty() && !keptEmpty(n) || "sp".equals(n.algType()))) {
				return null;
			}
			preset = n.shape.type;
		}
		double rotation = (((n.shape.rot + n.rotation) % 360) + 360) % 360;
		Box box = n.box;
		long quarter = Math.round(n.shape.rot / 90);
		if (Math.abs(quarter) % 2 == 1 && Math.abs(n.shape.rot - quarter * 90) < 1e-6) {
			double cx = box.x + box.w / 2;
			double cy = box.y + box.h / 2;
			return new Shape(n, n.name, preset, cx - box.h / 2, cy - box.w / 2, box.h, box.w, rotation, text, n.order);
		}
		return new Shape(n, n.name, preset, box.x, box.y, box.w, box.h, rotation, text, n.order);
	}

	/** The text a node presents: each presented content point's paragraphs. */
	static String text(LayoutNode n, List<Point> folded) {
		List<Point> points = new ArrayList<>(n.presOf);
		if (folded != null) {
			for (Point p : folded) {
				if (!points.contains(p)) {
					points.add(p);
				}
			}
		}
		StringBuilder sb = new StringBuilder();
		for (Point p : points) {
			if (p.source == null || p.source.getT() == null) {
				continue;
			}
			String t = text(p.source.getT());
			if (!t.isEmpty()) {
				if (sb.length() > 0) {
					sb.append('\n');
				}
				sb.append(t);
			}
		}
		return sb.toString();
	}

	private static String text(CTTextBody body) {
		StringBuilder sb = new StringBuilder();
		for (CTTextParagraph p : body.getP()) {
			StringBuilder para = new StringBuilder();
			for (Object o : p.getEGTextRun()) {
				Object v = o instanceof JAXBElement ? ((JAXBElement<?>) o).getValue() : o;
				if (v instanceof CTRegularTextRun && ((CTRegularTextRun) v).getT() != null) {
					para.append(((CTRegularTextRun) v).getT());
				}
			}
			if (para.length() > 0) {
				if (sb.length() > 0) {
					sb.append('\n');
				}
				sb.append(para);
			}
		}
		return sb.toString();
	}
}
