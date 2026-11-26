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

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.xml.namespace.QName;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.XmlUtils;
import org.docx4j.chart.render.smartart.layout.SmartArtLayout.Shape;
import org.docx4j.dml.CTAngle;
import org.docx4j.dml.CTEffectList;
import org.docx4j.dml.CTEffectStyleItem;
import org.docx4j.dml.CTFixedPercentage;
import org.docx4j.dml.CTGradientFillProperties;
import org.docx4j.dml.CTLineEndProperties;
import org.docx4j.dml.CTLineProperties;
import org.docx4j.dml.CTNoFillProperties;
import org.docx4j.dml.CTPercentage;
import org.docx4j.dml.CTPoint2D;
import org.docx4j.dml.CTPositiveSize2D;
import org.docx4j.dml.CTSchemeColor;
import org.docx4j.dml.CTShapeProperties;
import org.docx4j.dml.CTShapeStyle;
import org.docx4j.dml.CTStyleMatrix;
import org.docx4j.dml.CTStyleMatrixReference;
import org.docx4j.dml.CTTransform2D;
import org.docx4j.dml.STLineEndType;
import org.docx4j.dml.STSchemeColorVal;
import org.docx4j.dml.diagram.CTCTStyleLabel;
import org.docx4j.dml.diagram.CTColorTransform;
import org.docx4j.dml.diagram.CTColors;
import org.docx4j.dml.diagram.CTElemPropSet;
import org.docx4j.dml.diagram.CTPt;
import org.docx4j.dml.diagram.CTStyleDefinition;
import org.docx4j.dml.diagram.CTStyleLabel;
import org.docx4j.dml.diagram.STClrAppMethod;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.dml.diagram2008.CTGroupShape;
import org.docx4j.dml.diagram2008.CTGroupShapeNonVisual;
import org.docx4j.dml.diagram2008.CTShape;
import org.docx4j.dml.diagram2008.CTShapeNonVisual;
import org.docx4j.model.color.DrawingMLColors;
import org.docx4j.model.color.ThemeColors;

/**
 * The drawing cache Word would write for a laid-out diagram (CR-082 phase 4, findings §13.29): a
 * {@code dsp:drawing} of the engine's shapes, in Word's z-order ({@link #zOrder}), each painted as
 * Word paints it, so that the cache's own drawing code draws it. Measured on Word's caches of the
 * gallery and the cacheless survey.
 *
 * <ul>
 * <li>Label: the presentation point's {@code presStyleLbl}, {@code presStyleIdx} and
 * {@code presStyleCnt}; with none (SmartArt made without presentation points, phase 5), as Word
 * gives them ({@link StyleLabels}).</li>
 * <li>{@code dsp:style}: the quick style's {@code dgm:style} for the label; a style set by hand
 * ({@code prSet/style} on the presentation point, else on the data point the shape takes its hand
 * edits from) instead, its references' colours used as they stand.</li>
 * <li>Fill: the theme's fill style for {@code fillRef idx} (background fills from 1001), its
 * {@code phClr} the colours part's {@code fillClrLst} colour for the shape's index followed by
 * {@code hueOff}, {@code satOff}, {@code lumOff} and {@code alphaOff}, then {@code phClr}'s own
 * transforms; the quick style's gradients with {@code rotWithShape} 0. Index 0, a layout shape with
 * {@code hideGeom}, or a 1D connector: no fill.</li>
 * <li>Line: the theme's line style for {@code lnRef idx}, its {@code phClr} the {@code linClrLst}
 * colour (the theme's transforms on {@code phClr} dropped under the quick style, kept under a hand
 * style); index 0: {@code ln} with no fill; {@code hideGeom}: the line style with no fill. A
 * connector's ends from its {@code conn} algorithm's {@code begSty} and {@code endSty}.</li>
 * <li>Effects: the theme's effect style for {@code effectRef idx}.</li>
 * <li>Hand edits: a fill, line or effects on the presentation point's {@code spPr}, else on the data
 * point the shape presents ({@link #editedPoint}), over the style's; a line attribute by
 * attribute.</li>
 * <li>Colour lists: {@code repeat} takes the index's colour, wrapping; {@code span} (the default)
 * runs from the first colour to the last over the count, and {@code cycle} to the last at the middle
 * and back, in HSL (the hue by its plain difference), as offsets on the first colour (two-colour lists measured;
 * longer ones piecewise, unmeasured).</li>
 * </ul>
 *
 * <p>Unmeasured, none in the gallery or the survey: an empty colour list under a fill or line
 * reference (no fill), under an effect reference (the theme's effects as they stand); a hand style's
 * reference with no colour (no fill); a shape presenting one point not its own other than a
 * transition (taken as {@link #editedPoint} says). Rotations are written as Word writes the text box's
 * (negative turns kept); every shape's id is 0 and its name empty, as in every cache Word writes.</p>
 */
public final class SmartArtDrawing {

	private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";

	private SmartArtDrawing() {
	}

	/** The painting inputs: the quick style, the colours, the theme (its colours and format scheme). */
	public static final class Styles {
		final CTStyleDefinition quickStyle;
		final CTColorTransform colours;
		final ThemeColors theme;

		public Styles(CTStyleDefinition quickStyle, CTColorTransform colours, ThemeColors theme) {
			this.quickStyle = quickStyle;
			this.colours = colours;
			this.theme = theme;
		}

		CTStyleLabel quick(String label) {
			if (quickStyle == null || label == null) {
				return null;
			}
			for (CTStyleLabel l : quickStyle.getStyleLbl()) {
				if (label.equals(l.getName())) {
					return l;
				}
			}
			return null;
		}

		CTCTStyleLabel colour(String label) {
			if (colours == null || label == null) {
				return null;
			}
			for (CTCTStyleLabel l : colours.getStyleLbl()) {
				if (label.equals(l.getName())) {
					return l;
				}
			}
			return null;
		}
	}

	/** A shape's style label, and its index and count among that label's shapes. */
	static final class Label {
		final String name;
		final int idx;
		final int cnt;

		Label(String name, int idx, int cnt) {
			this.name = name;
			this.idx = idx;
			this.cnt = cnt;
		}
	}

	/** The diagram's drawing cache: its shapes in Word's z-order ({@link #zOrder}). */
	public static CTDrawing of(SmartArtLayout.Result r, Styles styles) {
		return of(r, styles, null);
	}

	/**
	 * The drawing cache, each shape's modelId its node's presentation point's in {@code ids} where
	 * it has one there (the presentation points phase 5 writes), else as {@link #of(SmartArtLayout.Result, Styles)}.
	 */
	static CTDrawing of(SmartArtLayout.Result r, Styles styles, Map<LayoutNode, String> ids) {
		CTDrawing d = new CTDrawing();
		CTGroupShape tree = new CTGroupShape();
		CTGroupShapeNonVisual nv = new CTGroupShapeNonVisual();
		nv.setCNvPr(nonVisual());
		nv.setCNvGrpSpPr(new org.docx4j.dml.CTNonVisualGroupDrawingShapeProps());
		tree.setNvGrpSpPr(nv);
		tree.setGrpSpPr(new org.docx4j.dml.CTGroupShapeProperties());
		d.setSpTree(tree);
		if (r == null || r.shapes == null) {
			return d;
		}
		Map<Shape, Label> labels = labels(r.shapes);
		for (Shape s : zOrder(r.shapes)) {
			CTShape sp = shape(s, labels.get(s), styles);
			String id = ids == null ? null : ids.get(s.node);
			if (id != null) {
				sp.setModelId(id);
			}
			tree.getSpOrGrpSp().add(sp);
		}
		return d;
	}

	/**
	 * The shapes in Word's z-order (findings §13.29; every diagram whose boxes are Word's, gallery and
	 * survey, in Word's order):
	 * <ol>
	 * <li>the layout tree in pre-order, each node's children stably sorted by index plus their
	 * positive {@code zOrderOff} (Picture Accent List's +4 and +2 within an item, Bubble Picture
	 * List's 99999 at the top in tree order);</li>
	 * <li>hidden nodes ({@code hideGeom}) that draw nothing left out;</li>
	 * <li>then each node's key is its place plus its negative {@code zOrderOff}, held to 0, and the
	 * nodes sorted by key, a tie the later node first (Hierarchy's connectors at -999: last first,
	 * behind everything; Vertical Box List's -2 behind its own item's parent).</li>
	 * </ol>
	 */
	static List<Shape> zOrder(List<Shape> shapes) {
		Map<LayoutNode, List<Shape>> byNode = new IdentityHashMap<>();
		LayoutNode root = null;
		for (Shape s : shapes) {
			byNode.computeIfAbsent(s.node, k -> new ArrayList<>()).add(s);
			LayoutNode r = s.node;
			while (r.parent != null) {
				r = r.parent;
			}
			root = r;
		}
		List<Shape> out = new ArrayList<>();
		if (root == null) {
			return out;
		}
		List<LayoutNode> order = new ArrayList<>();
		for (LayoutNode n : raised(root, new ArrayList<>())) {
			if (n.shape == null || !n.shape.hideGeom || byNode.containsKey(n)) {
				order.add(n);
			}
		}
		Map<LayoutNode, Integer> place = new IdentityHashMap<>();
		Map<LayoutNode, Integer> key = new IdentityHashMap<>();
		for (int i = 0; i < order.size(); i++) {
			LayoutNode n = order.get(i);
			int off = n.shape == null ? 0 : Math.min(0, n.shape.zOrderOff);
			place.put(n, i);
			key.put(n, (int) Math.max(0, (long) i + off));
		}
		List<LayoutNode> sorted = new ArrayList<>(order);
		sorted.sort((x, y) -> key.get(x).intValue() != key.get(y).intValue() ? Integer.compare(key.get(x), key.get(y))
				: Integer.compare(place.get(y), place.get(x)));
		for (LayoutNode n : sorted) {
			List<Shape> own = byNode.get(n);
			if (own != null) {
				out.addAll(own);
			}
		}
		// a shape whose node isn't in the tree (none expected) keeps its place at the end
		if (out.size() < shapes.size()) {
			java.util.Set<Shape> in = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
			in.addAll(out);
			for (Shape s : shapes) {
				if (!in.contains(s)) {
					out.add(s);
				}
			}
		}
		return out;
	}

	/** The tree in pre-order, each node's children stably sorted by index plus their positive zOrderOff. */
	private static List<LayoutNode> raised(LayoutNode n, List<LayoutNode> out) {
		out.add(n);
		List<LayoutNode> kids = new ArrayList<>(n.children);
		Map<LayoutNode, Integer> key = new IdentityHashMap<>();
		for (int i = 0; i < kids.size(); i++) {
			LayoutNode k = kids.get(i);
			key.put(k, i + Math.max(0, k.shape == null ? 0 : k.shape.zOrderOff));
		}
		kids.sort((a, b) -> Integer.compare(key.get(a), key.get(b)));
		for (LayoutNode k : kids) {
			raised(k, out);
		}
		return out;
	}

	private static org.docx4j.dml.CTNonVisualDrawingProps nonVisual() {
		org.docx4j.dml.CTNonVisualDrawingProps p = new org.docx4j.dml.CTNonVisualDrawingProps();
		p.setId(0);
		p.setName("");
		return p;
	}

	/** The pres point Word made for the shape's node at its data point, or null. */
	static CTPt presPoint(Shape s) {
		return s.node == null || s.node.point == null ? null : s.node.point.presPtByName.get(s.node.name);
	}

	/** Each shape's label: its pres point's, else its node's as Word gives it ({@link StyleLabels}). */
	static Map<Shape, Label> labels(List<Shape> shapes) {
		Map<Shape, Label> computed = computedLabels(shapes);
		Map<Shape, Label> out = new IdentityHashMap<>();
		for (Shape s : shapes) {
			CTPt pt = presPoint(s);
			CTElemPropSet ps = pt == null ? null : pt.getPrSet();
			if (ps != null && ps.getPresStyleLbl() != null) {
				out.put(s, new Label(ps.getPresStyleLbl(), ps.getPresStyleIdx() == null ? 0 : ps.getPresStyleIdx(),
						ps.getPresStyleCnt() == null ? 0 : ps.getPresStyleCnt()));
			} else {
				out.put(s, computed.get(s));
			}
		}
		return out;
	}

	/** A shape's computed label, its node's ({@link StyleLabels}), ignoring its pres point (to measure the rule against Word's). */
	static Map<Shape, Label> computedLabels(List<Shape> shapes) {
		Map<LayoutNode, StyleLabels.Label> byNode = new IdentityHashMap<>();
		for (Shape s : shapes) {
			if (!byNode.containsKey(s.node)) {
				byNode.putAll(StyleLabels.of(s.node.root()));
			}
		}
		Map<Shape, Label> out = new IdentityHashMap<>();
		for (Shape s : shapes) {
			StyleLabels.Label l = byNode.get(s.node);
			out.put(s, l == null ? new Label(null, 0, 0) : new Label(l.name, l.idx, l.cnt));
		}
		return out;
	}

	private static long emu(double pt) {
		return (long) (pt * 12700);
	}

	private static CTTransform2D xfrm(double x, double y, double w, double h, double rot) {
		CTTransform2D t = new CTTransform2D();
		CTPoint2D off = new CTPoint2D();
		off.setX(emu(x));
		off.setY(emu(y));
		CTPositiveSize2D ext = new CTPositiveSize2D();
		ext.setCx(Math.max(0, emu(w)));
		ext.setCy(Math.max(0, emu(h)));
		t.setOff(off);
		t.setExt(ext);
		int r = (int) Math.round(rot * 60000);
		if (r != 0) {
			t.setRot(r);
		}
		return t;
	}

	static CTShape shape(Shape s, Label label, Styles styles) {
		CTShape sp = new CTShape();
		CTPt pres = presPoint(s);
		sp.setModelId(pres != null && pres.getModelId() != null ? pres.getModelId() : modelId(s));
		CTShapeNonVisual nv = new CTShapeNonVisual();
		nv.setCNvPr(nonVisual());
		nv.setCNvSpPr(new org.docx4j.dml.CTNonVisualDrawingShapeProps());
		sp.setNvSpPr(nv);
		CTShapeProperties spPr = new CTShapeProperties();
		spPr.setXfrm(xfrm(s.x, s.y, s.w, s.h, s.rot));
		boolean line = s.path != null || s.arc != null;
		if (line) {
			spPr.setCustGeom(s.arc != null ? arc(s) : path(s));
		} else {
			org.docx4j.dml.CTPresetGeometry2D g = SmartArtLayout.presetGeometry(s.node, s.preset);
			if (g != null && g.getAvLst() == null) {
				g.setAvLst(new org.docx4j.dml.CTGeomGuideList());
			}
			spPr.setPrstGeom(g);
		}
		paint(spPr, sp, s, label, styles, line);
		sp.setSpPr(spPr);
		if (s.textBody != null && s.text != null && !s.text.trim().isEmpty()) {
			sp.setTxBody(s.textBody);
			if (s.textBox != null) {
				sp.setTxXfrm(xfrm(s.textBox[0], s.textBox[1], s.textBox[2], s.textBox[3], s.textBox.length > 4 ? s.textBox[4] : 0));
			}
		}
		return sp;
	}

	/** A modelId for a shape with no pres point: stable from its node and data point. */
	private static String modelId(Shape s) {
		String key = s.layoutNode + "|" + (s.node.point == null ? "" : s.node.point.id) + "|" + s.order;
		return "{" + UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString().toUpperCase() + "}";
	}

	/**
	 * A 1D curved connector as Word caches it (Block Cycle): a custGeom of one path, a moveTo and an arcTo of the
	 * circle's radius, angles in 60,000ths of a degree (CR-082 phase 8, findings 10.6).
	 */
	private static org.docx4j.dml.CTCustomGeometry2D arc(Shape s) {
		org.docx4j.dml.CTCustomGeometry2D g = emptyGeometry();
		org.docx4j.dml.CTPath2DList lst = new org.docx4j.dml.CTPath2DList();
		org.docx4j.dml.CTPath2D p = new org.docx4j.dml.CTPath2D();
		org.docx4j.dml.CTAdjPoint2D pt = new org.docx4j.dml.CTAdjPoint2D();
		pt.setX(Long.toString(emu(s.arc[0])));
		pt.setY(Long.toString(emu(s.arc[1])));
		org.docx4j.dml.CTPath2DMoveTo m = new org.docx4j.dml.CTPath2DMoveTo();
		m.setPt(pt);
		p.getCloseOrMoveToOrLnTo().add(m);
		org.docx4j.dml.CTPath2DArcTo a = new org.docx4j.dml.CTPath2DArcTo();
		a.setWR(Long.toString(emu(s.arc[2])));
		a.setHR(Long.toString(emu(s.arc[2])));
		a.setStAng(Long.toString(Math.round(s.arc[3] * 60000)));
		a.setSwAng(Long.toString(Math.round(s.arc[4] * 60000)));
		p.getCloseOrMoveToOrLnTo().add(a);
		lst.getPath().add(p);
		g.setPathLst(lst);
		return g;
	}

	private static org.docx4j.dml.CTCustomGeometry2D emptyGeometry() {
		org.docx4j.dml.CTCustomGeometry2D g = new org.docx4j.dml.CTCustomGeometry2D();
		g.setAvLst(new org.docx4j.dml.CTGeomGuideList());
		g.setGdLst(new org.docx4j.dml.CTGeomGuideList());
		g.setAhLst(new org.docx4j.dml.CTAdjustHandleList());
		g.setCxnLst(new org.docx4j.dml.CTConnectionSiteList());
		org.docx4j.dml.CTGeomRect rect = new org.docx4j.dml.CTGeomRect();
		rect.setL("0");
		rect.setT("0");
		rect.setR("0");
		rect.setB("0");
		g.setRect(rect);
		return g;
	}

	/**
	 * A connector's line as Word caches it: a custGeom of one path, in EMU from its box; a labelled line two, cut
	 * where its text crosses it (Basic Radial's, Word's round cr090-radial2: CR-090 phase 1, U5).
	 */
	private static org.docx4j.dml.CTCustomGeometry2D path(Shape s) {
		org.docx4j.dml.CTCustomGeometry2D g = new org.docx4j.dml.CTCustomGeometry2D();
		g.setAvLst(new org.docx4j.dml.CTGeomGuideList());
		g.setGdLst(new org.docx4j.dml.CTGeomGuideList());
		g.setAhLst(new org.docx4j.dml.CTAdjustHandleList());
		g.setCxnLst(new org.docx4j.dml.CTConnectionSiteList());
		org.docx4j.dml.CTGeomRect rect = new org.docx4j.dml.CTGeomRect();
		rect.setL("0");
		rect.setT("0");
		rect.setR("0");
		rect.setB("0");
		g.setRect(rect);
		org.docx4j.dml.CTPath2DList lst = new org.docx4j.dml.CTPath2DList();
		lst.getPath().add(polyline(s.path));
		if (s.path2 != null) {
			lst.getPath().add(polyline(s.path2));
		}
		g.setPathLst(lst);
		return g;
	}

	private static org.docx4j.dml.CTPath2D polyline(double[][] points) {
		org.docx4j.dml.CTPath2D p = new org.docx4j.dml.CTPath2D();
		for (int i = 0; i < points.length; i++) {
			org.docx4j.dml.CTAdjPoint2D pt = new org.docx4j.dml.CTAdjPoint2D();
			pt.setX(Long.toString(emu(points[i][0])));
			pt.setY(Long.toString(emu(points[i][1])));
			if (i == 0) {
				org.docx4j.dml.CTPath2DMoveTo m = new org.docx4j.dml.CTPath2DMoveTo();
				m.setPt(pt);
				p.getCloseOrMoveToOrLnTo().add(m);
			} else {
				org.docx4j.dml.CTPath2DLineTo l = new org.docx4j.dml.CTPath2DLineTo();
				l.setPt(pt);
				p.getCloseOrMoveToOrLnTo().add(l);
			}
		}
		return p;
	}

	// ---- painting

	private static void paint(CTShapeProperties spPr, CTShape sp, Shape s, Label label, Styles styles, boolean line) {
		CTPt pres = presPoint(s);
		CTElemPropSet ps = pres == null ? null : pres.getPrSet();
		CTStyleLabel quick = styles == null || label == null ? null : styles.quick(label.name);
		CTCTStyleLabel colours = styles == null || label == null ? null : styles.colour(label.name);
		// a style set by hand, on the pres point or else on the data point it presents, over the quick
		// style's; its refs' colours are its own (Word copies them with no offsets)
		CTShapeStyle own = ps == null ? null : ps.getStyle();
		CTPt edited = editedPoint(s);
		if (own == null && edited != null && edited.getPrSet() != null) {
			own = edited.getPrSet().getStyle();
		}
		CTShapeStyle style = own != null ? own : quick == null ? null : quick.getStyle();
		if (style != null) {
			sp.setStyle(XmlUtils.deepCopy(style));
		}
		CTStyleMatrix fmt = styles == null || styles.theme == null ? null : styles.theme.getFormatScheme();
		boolean hide = s.node.shape != null && s.node.shape.hideGeom;
		// hand edits: the pres point's spPr, else the presented data point's
		CTShapeProperties edit = pres == null ? null : pres.getSpPr();
		CTShapeProperties pointEdit = edited == null ? null : edited.getSpPr();

		// fill
		Object editFill = fill(edit);
		if (editFill == null) {
			editFill = fill(pointEdit);
		}
		if (line) {
			// a 1D connector is a line: Word caches no fill, a hand fill on its transition too (Hierarchy 3)
			spPr.setNoFill(new CTNoFillProperties());
		} else if (editFill != null) {
			setFill(spPr, XmlUtils.deepCopy(editFill));
		} else if (hide || style == null || style.getFillRef() == null || style.getFillRef().getIdx() == 0 || fmt == null) {
			spPr.setNoFill(new CTNoFillProperties());
		} else {
			Object base = themeFill(fmt, style.getFillRef().getIdx());
			Object colour = own != null ? refColour(style.getFillRef())
					: listColour(colours == null ? null : colours.getFillClrLst(), label, styles);
			if (base == null || colour == null) {
				spPr.setNoFill(new CTNoFillProperties());
			} else {
				Object f = XmlUtils.deepCopy(base);
				replacePlaceholder(f, colour, true);
				// the quick style's gradients don't turn with the shape; a hand style's keep the theme's
				if (own == null && f instanceof CTGradientFillProperties && ((CTGradientFillProperties) f).isRotWithShape() != null) {
					((CTGradientFillProperties) f).setRotWithShape(false);
				}
				setFill(spPr, f);
			}
		}

		// line
		CTLineProperties editLn = edit != null && edit.getLn() != null ? edit.getLn() : pointEdit != null ? pointEdit.getLn() : null;
		if (style == null || style.getLnRef() == null || style.getLnRef().getIdx() == 0 || fmt == null
				|| fmt.getLnStyleLst() == null || style.getLnRef().getIdx() > fmt.getLnStyleLst().getLn().size()) {
			CTLineProperties ln = new CTLineProperties();
			ln.setNoFill(new CTNoFillProperties());
			spPr.setLn(ln);
		} else {
			CTLineProperties ln = XmlUtils.deepCopy(fmt.getLnStyleLst().getLn().get((int) style.getLnRef().getIdx() - 1));
			if (hide) {
				clearLineFill(ln);
				ln.setNoFill(new CTNoFillProperties());
			} else {
				Object colour = own != null ? refColour(style.getLnRef())
						: listColour(colours == null ? null : colours.getLinClrLst(), label, styles);
				if (colour == null) {
					clearLineFill(ln);
					ln.setNoFill(new CTNoFillProperties());
				} else {
					// the theme's transforms on phClr: kept under a hand style, dropped under the quick style
					replacePlaceholder(ln, colour, own != null);
				}
			}
			if (line) {
				ends(ln, s.node);
			}
			spPr.setLn(ln);
		}
		if (editLn != null) {
			// a hand-set line over the style's, attribute by attribute (a title box's noFill keeps the
			// theme line's width, dash and join: Name and Title Organization Chart)
			spPr.setLn(mergeLine(spPr.getLn(), editLn));
		}

		// effects
		CTEffectList editEff = edit != null && edit.getEffectLst() != null ? edit.getEffectLst()
				: pointEdit != null ? pointEdit.getEffectLst() : null;
		if (editEff != null) {
			spPr.setEffectLst(XmlUtils.deepCopy(editEff));
		} else {
			CTEffectList eff = null;
			long ei = style == null || style.getEffectRef() == null ? 0 : style.getEffectRef().getIdx();
			if (ei > 0 && fmt != null && fmt.getEffectStyleLst() != null && ei <= fmt.getEffectStyleLst().getEffectStyle().size()) {
				CTEffectStyleItem item = fmt.getEffectStyleLst().getEffectStyle().get((int) ei - 1);
				if (item.getEffectLst() != null) {
					eff = XmlUtils.deepCopy(item.getEffectLst());
					Object colour = own != null ? refColour(style.getEffectRef())
							: listColour(colours == null ? null : colours.getEffectClrLst(), label, styles);
					if (colour != null) {
						replacePlaceholder(eff, colour, true);
					}
				}
			}
			spPr.setEffectLst(eff != null ? eff : new CTEffectList());
		}
	}

	/**
	 * The data point whose hand edits (spPr, prSet style) the shape takes: its own point where it
	 * presents it, else the one point it presents (Name and Title Organization Chart's title box, the
	 * following transition's noFill), else none (Vertical Box List's childText, presenting the
	 * point's children, keeps the style's fill).
	 */
	private static CTPt editedPoint(Shape s) {
		List<DataModel.Point> shown = s.points != null && !s.points.isEmpty() ? s.points : s.node.presOf;
		if (s.node.point != null && s.node.point.source != null && shown.contains(s.node.point)) {
			return s.node.point.source;
		}
		if (shown.size() == 1 && shown.get(0).source != null) {
			return shown.get(0).source;
		}
		return null;
	}

	/** {@code edit}'s stated parts over a copy of {@code base}: its fill, width, cap, compound, alignment, dash, join, ends. */
	static CTLineProperties mergeLine(CTLineProperties base, CTLineProperties edit) {
		CTLineProperties ln = base == null ? new CTLineProperties() : XmlUtils.deepCopy(base);
		CTLineProperties e = XmlUtils.deepCopy(edit);
		if (e.getNoFill() != null || e.getSolidFill() != null || e.getGradFill() != null || e.getPattFill() != null) {
			clearLineFill(ln);
			ln.setNoFill(e.getNoFill());
			ln.setSolidFill(e.getSolidFill());
			ln.setGradFill(e.getGradFill());
			ln.setPattFill(e.getPattFill());
		}
		if (e.getW() != null) {
			ln.setW(e.getW());
		}
		if (e.getCap() != null) {
			ln.setCap(e.getCap());
		}
		if (e.getCmpd() != null) {
			ln.setCmpd(e.getCmpd());
		}
		if (e.getAlgn() != null) {
			ln.setAlgn(e.getAlgn());
		}
		if (e.getPrstDash() != null || e.getCustDash() != null) {
			ln.setPrstDash(e.getPrstDash());
			ln.setCustDash(e.getCustDash());
		}
		if (e.getRound() != null || e.getBevel() != null || e.getMiter() != null) {
			ln.setRound(e.getRound());
			ln.setBevel(e.getBevel());
			ln.setMiter(e.getMiter());
		}
		if (e.getHeadEnd() != null) {
			ln.setHeadEnd(e.getHeadEnd());
		}
		if (e.getTailEnd() != null) {
			ln.setTailEnd(e.getTailEnd());
		}
		return ln;
	}

	/** A connector's arrowheads: its conn algorithm's begSty and endSty ("arr"). */
	private static void ends(CTLineProperties ln, LayoutNode n) {
		if (n == null || n.alg == null) {
			return;
		}
		if ("arr".equals(n.alg.param("begSty"))) {
			CTLineEndProperties e = new CTLineEndProperties();
			e.setType(STLineEndType.ARROW);
			ln.setHeadEnd(e);
		}
		if ("arr".equals(n.alg.param("endSty"))) {
			CTLineEndProperties e = new CTLineEndProperties();
			e.setType(STLineEndType.ARROW);
			ln.setTailEnd(e);
		}
	}

	private static void clearLineFill(CTLineProperties ln) {
		ln.setNoFill(null);
		ln.setSolidFill(null);
		ln.setGradFill(null);
		ln.setPattFill(null);
	}

	/** The fill stated in spPr, or null. */
	private static Object fill(CTShapeProperties p) {
		if (p == null) {
			return null;
		}
		for (Object o : new Object[] { p.getNoFill(), p.getSolidFill(), p.getGradFill(), p.getBlipFill(), p.getPattFill(), p.getGrpFill() }) {
			if (o != null) {
				return o;
			}
		}
		return null;
	}

	private static void setFill(CTShapeProperties spPr, Object f) {
		if (f instanceof CTNoFillProperties) {
			spPr.setNoFill((CTNoFillProperties) f);
		} else if (f instanceof org.docx4j.dml.CTSolidColorFillProperties) {
			spPr.setSolidFill((org.docx4j.dml.CTSolidColorFillProperties) f);
		} else if (f instanceof CTGradientFillProperties) {
			spPr.setGradFill((CTGradientFillProperties) f);
		} else if (f instanceof org.docx4j.dml.CTBlipFillProperties) {
			spPr.setBlipFill((org.docx4j.dml.CTBlipFillProperties) f);
		} else if (f instanceof org.docx4j.dml.CTPatternFillProperties) {
			spPr.setPattFill((org.docx4j.dml.CTPatternFillProperties) f);
		} else if (f instanceof org.docx4j.dml.CTGroupFillProperties) {
			spPr.setGrpFill((org.docx4j.dml.CTGroupFillProperties) f);
		}
	}

	/** The theme's fill style for a fillRef idx: 1 to 999 the fill styles, 1001 on the background fills. */
	private static Object themeFill(CTStyleMatrix fmt, long idx) {
		List<Object> l = idx >= 1001 ? fmt.getBgFillStyleLst() == null ? null : fmt.getBgFillStyleLst().getEGFillProperties()
				: fmt.getFillStyleLst() == null ? null : fmt.getFillStyleLst().getEGFillProperties();
		int i = (int) (idx >= 1001 ? idx - 1001 : idx - 1);
		return l == null || i < 0 || i >= l.size() ? null : XmlUtils.unwrap(l.get(i));
	}

	/** A style ref's own colour (a hand-set style), as Word copies it: with no offsets. */
	private static Object refColour(CTStyleMatrixReference ref) {
		for (Object o : new Object[] { ref.getSchemeClr(), ref.getSrgbClr(), ref.getScrgbClr(), ref.getHslClr(), ref.getSysClr(), ref.getPrstClr() }) {
			if (o != null) {
				return XmlUtils.deepCopy(o);
			}
		}
		return null;
	}

	// ---- colour lists

	/** The list's colour for the label's index (a copy), with Word's four offsets; null for an empty list. */
	static Object listColour(CTColors lst, Label label, Styles styles) {
		if (lst == null || label == null) {
			return null;
		}
		List<Object> cols = new ArrayList<>();
		for (Object o : lst.getEGColorChoice()) {
			cols.add(XmlUtils.unwrap(o));
		}
		if (cols.isEmpty()) {
			return null;
		}
		int idx = Math.max(0, label.idx), cnt = label.cnt;
		STClrAppMethod meth = lst.getMeth();
		if (meth == STClrAppMethod.REPEAT) {
			// the index's colour, wrapping (colorful1: 7 nodes on 5 colours)
			return withOffsets(XmlUtils.deepCopy(cols.get(idx % cols.size())), 0, 0, 0, 0);
		}
		if (cols.size() == 1 || cnt <= 1) {
			return withOffsets(XmlUtils.deepCopy(cols.get(0)), 0, 0, 0, 0);
		}
		// span: from the first colour to the last over the count; cycle: to the last at the middle and
		// back (11 sibling arrows: 0 to 5 out, 6 to 10 back, by 1/5.5); in HSL. A list of three or more
		// colours is taken piecewise, offsets on each segment's first colour: no such list in the gallery
		// or the survey, unmeasured
		double along = meth == STClrAppMethod.CYCLE ? Math.min(idx, cnt - idx) / (cnt / 2.0) : idx / (double) (cnt - 1);
		double f = Math.max(0, Math.min(1, along)) * (cols.size() - 1);
		int i = Math.min((int) Math.floor(f), cols.size() - 2);
		double t = f - i;
		Object a = cols.get(i), b = cols.get(i + 1);
		ThemeColors theme = styles == null ? null : styles.theme;
		// unrounded: the hue of a tint near white is lost to 8 bits (Continuous Picture List's 20 % tint)
		double[] ra = DrawingMLColors.resolveUnrounded(a, theme), rb = DrawingMLColors.resolveUnrounded(b, theme);
		if (ra == null || rb == null) {
			return withOffsets(XmlUtils.deepCopy(a), 0, 0, 0, 0);
		}
		double[] ha = hsl(ra), hb = hsl(rb);
		// the hue's plain difference, either way round (187.5 up, accent3 to accent4; 165.6 down, accent5 to
		// accent6): no colours part in the gallery or the survey states hueDir, unmeasured and not read
		double dh = hb[0] - ha[0];
		int hueOff = (int) Math.round(dh * t * 60000);
		int satOff = (int) Math.round((hb[1] - ha[1]) * t * 100000);
		int lumOff = (int) Math.round((hb[2] - ha[2]) * t * 100000);
		int alphaOff = (int) Math.round((rb[3] - ra[3]) * t * 100000);
		return withOffsets(XmlUtils.deepCopy(a), hueOff, satOff, lumOff, alphaOff);
	}

	/** {hue degrees, saturation 0..1, luminance 0..1} of {red, green, blue} 0..1 */
	static double[] hsl(double[] c) {
		double r = c[0], g = c[1], b = c[2];
		double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
		double l = (max + min) / 2, h = 0, s = 0;
		if (max > min) {
			double d = max - min;
			s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
			if (max == r) {
				h = (g - b) / d + (g < b ? 6 : 0);
			} else if (max == g) {
				h = (b - r) / d + 2;
			} else {
				h = (r - g) / d + 4;
			}
			h *= 60;
		}
		return new double[] { h, s, l };
	}

	private static final QName HUE_OFF = new QName(A, "hueOff");
	private static final QName SAT_OFF = new QName(A, "satOff");
	private static final QName LUM_OFF = new QName(A, "lumOff");
	private static final QName ALPHA_OFF = new QName(A, "alphaOff");

	/** The colour with hueOff, satOff, lumOff, alphaOff appended after its own transforms. */
	private static Object withOffsets(Object colour, int hue, int sat, int lum, int alpha) {
		List<Object> t = transforms(colour);
		if (t == null) {
			return colour;
		}
		CTAngle h = new CTAngle();
		h.setVal(hue);
		CTPercentage s = new CTPercentage();
		s.setVal(sat);
		CTPercentage l = new CTPercentage();
		l.setVal(lum);
		CTFixedPercentage a = new CTFixedPercentage();
		a.setVal(alpha);
		t.add(new JAXBElement<>(HUE_OFF, CTAngle.class, h));
		t.add(new JAXBElement<>(SAT_OFF, CTPercentage.class, s));
		t.add(new JAXBElement<>(LUM_OFF, CTPercentage.class, l));
		t.add(new JAXBElement<>(ALPHA_OFF, CTFixedPercentage.class, a));
		return colour;
	}

	@SuppressWarnings("unchecked")
	private static List<Object> transforms(Object colour) {
		try {
			Method m = colour.getClass().getMethod("getEGColorTransform");
			return (List<Object>) m.invoke(colour);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}

	// ---- phClr

	private static final String[] COLOUR_PROPS = { "ScrgbClr", "SrgbClr", "HslClr", "SysClr", "SchemeClr", "PrstClr" };

	/**
	 * Every {@code phClr} under {@code o} replaced by {@code colour} (a copy each time), the
	 * placeholder's own transforms appended after the colour's where {@code keep}, else dropped.
	 */
	static void replacePlaceholder(Object o, Object colour, boolean keep) {
		walk(o, colour, keep, new IdentityHashMap<>());
	}

	private static void walk(Object o, Object colour, boolean keep, Map<Object, Boolean> seen) {
		if (o == null || seen.put(o, Boolean.TRUE) != null) {
			return;
		}
		if (o instanceof JAXBElement) {
			walk(((JAXBElement<?>) o).getValue(), colour, keep, seen);
			return;
		}
		if (o instanceof List) {
			for (Object x : (List<?>) o) {
				walk(x, colour, keep, seen);
			}
			return;
		}
		Class<?> c = o.getClass();
		if (c.getPackage() == null || !c.getPackage().getName().startsWith("org.docx4j.dml")) {
			return;
		}
		// a colour holder: its schemeClr phClr replaced
		try {
			Method get = c.getMethod("getSchemeClr");
			Object v = get.invoke(o);
			if (v instanceof CTSchemeColor && ((CTSchemeColor) v).getVal() == STSchemeColorVal.PH_CLR) {
				Object n = XmlUtils.deepCopy(colour);
				List<Object> nt = transforms(n);
				if (keep && nt != null) {
					for (Object x : ((CTSchemeColor) v).getEGColorTransform()) {
						nt.add(XmlUtils.deepCopy(x));
					}
				}
				for (String p : COLOUR_PROPS) {
					Method set = setter(c, p);
					if (set != null) {
						set.invoke(o, new Object[] { null });
					}
				}
				String name = n.getClass().getSimpleName();
				String prop = name.equals("CTSchemeColor") ? "SchemeClr" : name.equals("CTSRgbColor") ? "SrgbClr"
						: name.equals("CTScRgbColor") ? "ScrgbClr" : name.equals("CTHslColor") ? "HslClr"
								: name.equals("CTSystemColor") ? "SysClr" : "PrstClr";
				Method set = setter(c, prop);
				if (set != null) {
					set.invoke(o, n);
				}
				return;
			}
		} catch (NoSuchMethodException e) {
			// not a colour holder
		} catch (ReflectiveOperationException | RuntimeException e) {
			return;
		}
		for (Method m : c.getMethods()) {
			if (m.getParameterCount() != 0 || !m.getName().startsWith("get") || m.getName().equals("getParent")
					|| m.getName().equals("getClass")) {
				continue;
			}
			Class<?> rt = m.getReturnType();
			if (rt.isPrimitive() || rt == String.class || rt.isEnum() || Number.class.isAssignableFrom(rt) || rt == Boolean.class) {
				continue;
			}
			try {
				walk(m.invoke(o), colour, keep, seen);
			} catch (ReflectiveOperationException | RuntimeException e) {
				// skip
			}
		}
	}

	private static Method setter(Class<?> c, String prop) {
		for (Method m : c.getMethods()) {
			if (m.getName().equals("set" + prop) && m.getParameterCount() == 1) {
				return m;
			}
		}
		return null;
	}
}
