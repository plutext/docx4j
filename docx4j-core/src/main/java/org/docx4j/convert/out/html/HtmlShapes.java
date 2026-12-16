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
package org.docx4j.convert.out.html;

import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingCanvas.CTWordprocessingCanvas;
import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingGroup.CTWordprocessingGroup;
import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.dml.wordprocessingDrawing.Anchor;
import org.docx4j.dml.wordprocessingDrawing.Inline;
import org.docx4j.model.color.ThemeColors;
import org.docx4j.model.shapes.ShapeDrawer;
import org.docx4j.model.shapes.ShapeGeometry;
import org.docx4j.model.shapes.ShapeOutlines;
import org.docx4j.model.shapes.ShapeText;
import org.docx4j.model.shapes.SvgIds;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * A DrawingML shape (wps:wsp), group (wpg:wgp) or canvas (wpc:wpc) in the HTML output, by the visitor and the XSLT
 * alike (CR-080 phase 5, D5): a box of its extent, holding its drawing, the SVG docx4j-chart-render draws for the PDF
 * (through {@link ShapeDrawer}), and over it each shape's text where Word lays it out, in the geometry's text
 * rectangle, inset, anchored top, middle or foot. Until 17.3.7 the visitor wrote a shape's text as paragraphs in its
 * anchor's paragraph and drew nothing; the XSLT wrote nothing at all.
 *
 * <p>The box is a {@code span} with {@code display:inline-block}, in its line as a picture's {@code img} is, its
 * lengths in points, its size against the text (as a picture's {@code img} is since 17.3.7, its points as 4/3 as many
 * CSS pixels: CR-080 D14). The drawing is an {@code svg} of the box, a user unit a point, its overflow visible, so that what
 * it paints past the box (half its line, arrowheads, a callout's leader) shows. A shape's paragraphs are written as
 * {@code span}s with {@code display:block} ({@link #phrasing}): the box is inside its anchor's {@code p}, which an
 * HTML parser would end at a nested {@code p}, breaking the box. Its paragraph styles are class selectors, which a
 * {@code span} takes as a {@code p} does.</p>
 *
 * @since 17.3.7
 */
public final class HtmlShapes {

	private static final Logger log = LoggerFactory.getLogger(HtmlShapes.class);

	static final String SVG_NS = "http://www.w3.org/2000/svg";

	/** The class of a shape's box, and of the container of its text */
	public static final String BOX_CLASS = "docx4j-shape", TEXT_CLASS = "docx4j-shape-text";

	/** The least extent a drawing is given, in pt: a line has no height (or width), and an SVG of none paints nothing */
	private static final double LEAST_EXTENT_PT = 0.01;

	private HtmlShapes() {}

	/** A shape in HTML: its box, and each of its shapes with a text box with the element its text goes in */
	public static final class Box {
		public final Element element;
		/** Every shape with a text box, in document order ({@link ShapeText#textBoxes}) */
		public final List<CTWordprocessingShape> shapes;
		/** Each one's container, or null where Word shows no text (a line, a connector) or it has no box */
		public final List<Element> texts;

		Box(Element element, List<CTWordprocessingShape> shapes, List<Element> texts) {
			this.element = element;
			this.shapes = shapes;
			this.texts = texts;
		}
	}

	/** The shape, group, canvas or locked canvas (CR-082 phase 6) a wp:anchor or wp:inline holds, or null */
	public static Object graphic(Object anchorOrInline) {
		org.docx4j.dml.Graphic g = anchorOrInline instanceof Anchor ? ((Anchor) anchorOrInline).getGraphic()
				: anchorOrInline instanceof Inline ? ((Inline) anchorOrInline).getGraphic() : null;
		if (g == null || g.getGraphicData() == null) return null;
		if (g.getGraphicData().getWordprocessingShape() != null) return g.getGraphicData().getWordprocessingShape();
		for (Object o : g.getGraphicData().getAny()) {
			Object v = o instanceof jakarta.xml.bind.JAXBElement ? ((jakarta.xml.bind.JAXBElement<?>) o).getValue() : o;
			if (v instanceof CTWordprocessingShape || v instanceof CTWordprocessingGroup || v instanceof CTWordprocessingCanvas
					|| v instanceof org.docx4j.dml.CTGvmlGroupShape) return v;
		}
		return null;
	}

	/**
	 * The shape's box, its drawing in it where a {@link ShapeDrawer} draws it, and an empty container for each shape's
	 * text, which the caller fills (and then passes to {@link #phrasing}). Null where it has no extent, or neither paints
	 * nor shows text nor takes space (anchored with no wrap).
	 */
	public static Box create(AbstractWmlConversionContext context, Object anchorOrInline, Document document) {
		Object graphic = graphic(anchorOrInline);
		org.docx4j.dml.CTPositiveSize2D extent = anchorOrInline instanceof Anchor ? ((Anchor) anchorOrInline).getExtent()
				: anchorOrInline instanceof Inline ? ((Inline) anchorOrInline).getExtent() : null;
		if (graphic == null || extent == null || extent.getCx() <= 0 && extent.getCy() <= 0) return null;
		double w = Math.max(LEAST_EXTENT_PT, extent.getCx() / 12700d);
		double h = Math.max(LEAST_EXTENT_PT, extent.getCy() / 12700d);

		// a text box drawn as WordArt: its box Word's, its text drawn (CR-083)
		if (graphic instanceof CTWordprocessingShape) {
			Box art = wordArt(context, (CTWordprocessingShape) graphic, extent.getCx(), extent.getCy(), document, anchorOrInline);
			if (art != null) return art;
		}

		ShapeDrawer.Drawing drawn = draw(context, graphic, extent.getCx(), extent.getCy());
		boolean paints = drawn != null && !drawn.isEmpty();

		// each shape with a text box, where Word shows its text: its box in the drawing's frame and its geometry
		List<CTWordprocessingShape> shapes = ShapeText.textBoxes(graphic);
		Map<Object, Rectangle2D> boxes = new IdentityHashMap<Object, Rectangle2D>();
		Map<Object, ShapeOutlines> outlines = new IdentityHashMap<Object, ShapeOutlines>();
		if (graphic instanceof CTWordprocessingShape) {
			boxes.put(graphic, new Rectangle2D.Double(0, 0, extent.getCx() / 12700d, extent.getCy() / 12700d));
			outlines.put(graphic, drawn != null ? drawn.getOutlines() : outlines((CTWordprocessingShape) graphic, extent.getCx(), extent.getCy()));
		} else if (drawn != null) {
			for (ShapeDrawer.Child c : drawn.getChildren()) {
				boxes.put(c.getChild(), c.getBox());
				outlines.put(c.getChild(), c.getOutlines());
			}
		}
		boolean text = false;
		for (CTWordprocessingShape wsp : shapes) {
			if (ShapeText.hasText(wsp) && boxes.containsKey(wsp)) text = true;
		}
		if (!paints && !text && anchorOrInline instanceof Anchor && takesNoSpace((Anchor) anchorOrInline)) return null;

		Element box = document.createElement("span");
		box.setAttribute("class", BOX_CLASS);
		box.setAttribute("style", "display:inline-block;position:relative;vertical-align:bottom;width:" + pt(w) + ";height:" + pt(h));
		if (!text) {
			box.setAttribute("role", "img");
			box.setAttribute("aria-label", label(anchorOrInline));
		}
		if (paints) {
			Element svg = (Element) document.importNode(drawn.toSvg().getDocumentElement(), true);
			svg.setAttribute("width", pt(w));
			svg.setAttribute("height", pt(h));
			// a user unit a point from the box's top left, as the drawing's frame is: what it paints past the box shows
			svg.setAttribute("viewBox", "0 0 " + num(w) + " " + num(h));
			svg.setAttribute("preserveAspectRatio", "none");
			svg.setAttribute("overflow", "visible");
			svg.setAttribute("style", "position:absolute;left:0;top:0;overflow:visible");
			svg.setAttribute("aria-hidden", "true");
			SvgIds.prefix(svg, idPrefix(context, anchorOrInline));
			box.appendChild(svg);
		}
		List<Element> texts = new ArrayList<Element>();
		for (CTWordprocessingShape wsp : shapes) {
			Rectangle2D b = boxes.get(wsp);
			if (b == null || !ShapeText.hasText(wsp)) {
				texts.add(null);
				continue;
			}
			Element t = textContainer(document, wsp, b, outlines.get(wsp));
			box.appendChild(t);
			texts.add(t);
		}
		return new Box(box, shapes, texts);
	}

	/** The class a SmartArt diagram's box has besides {@link #BOX_CLASS} */
	public static final String DIAGRAM_CLASS = "docx4j-smartart";

	/**
	 * A SmartArt diagram (a:graphicData's dgm:relIds; CR-082 phase 3): a box of its extent in its line, as a shape's
	 * ({@link #create}), holding the diagram as the PDF draws it ({@link ShapeDrawer#drawDiagram}): from its drawing
	 * cache, its shapes and their text, the text SVG text a reader can find and select; one with no cache, its data
	 * model's text as a list, cut off at the extent. What a cached drawing paints past its extent (a turned node) shows.
	 * The box is empty, and reported, where no {@link ShapeDrawer} on the classpath draws SmartArt
	 * (docx4j-chart-render's does), or the package is broken. Null where the anchor holds no diagram or it has no extent, or, anchored with no wrap, it
	 * paints nothing. Until 17.3.7 a diagram was nothing at all in HTML.
	 *
	 * @since 17.3.7 (CR-082 phase 3)
	 */
	public static Element diagram(AbstractWmlConversionContext context, Object anchorOrInline, Document document) {
		Part host = context == null ? null : context.getCurrentPart();
		org.docx4j.model.diagram.DiagramRef ref = org.docx4j.model.diagram.DiagramRef.of(host, anchorOrInline);
		if (ref == null || ref.getWidth() == null || ref.getHeight() == null || ref.getWidth() <= 0 && ref.getHeight() <= 0) return null;
		long cx = ref.getWidth(), cy = ref.getHeight();
		double w = Math.max(LEAST_EXTENT_PT, cx / 12700d);
		double h = Math.max(LEAST_EXTENT_PT, cy / 12700d);
		ShapeDrawer drawer = ShapeDrawer.getDrawer();
		ShapeDrawer.Drawing drawn = null;
		if (drawer == null) {
			ConversionReport.warn(log, "render.smartart.not_drawn", "a SmartArt diagram isn't drawn in HTML: no ShapeDrawer (docx4j-chart-render) on the classpath, its extent left empty (CR-082)");
		} else {
			try {
				// the drawer logs its gaps (render.smartart.*, render.shape.*), as the PDF's
				drawn = drawer.drawDiagram(ref, ThemeColors.of(context.getWmlPackage()));
			} catch (UnsupportedOperationException e) {
				ConversionReport.warn(log, "render.smartart.not_drawn", "a SmartArt diagram isn't drawn in HTML: " + drawer.getClass().getName() + " doesn't draw SmartArt, its extent left empty (CR-082)");
			} catch (RuntimeException e) {
				ConversionReport.warnLeftOut(log, "render.shape.bad_geometry", "a SmartArt diagram couldn't be drawn in HTML: " + e, e);
			}
		}
		boolean paints = drawn != null && !drawn.isEmpty();
		if (!paints && anchorOrInline instanceof Anchor && takesNoSpace((Anchor) anchorOrInline)) return null;

		Element box = document.createElement("span");
		box.setAttribute("class", BOX_CLASS + " " + DIAGRAM_CLASS);
		box.setAttribute("style", "display:inline-block;position:relative;vertical-align:bottom;width:" + pt(w) + ";height:" + pt(h));
		// a figure, named as the document names it; its text, in the svg, is the diagram's own (not aria-hidden)
		box.setAttribute("role", "figure");
		box.setAttribute("aria-label", label(anchorOrInline, "Diagram"));
		if (paints) {
			Element svg = (Element) document.importNode(drawn.toSvg().getDocumentElement(), true);
			svg.setAttribute("width", pt(w));
			svg.setAttribute("height", pt(h));
			svg.setAttribute("viewBox", "0 0 " + num(w) + " " + num(h));
			svg.setAttribute("preserveAspectRatio", "none");
			// a cache's drawing shows what it paints past its extent, as the PDF's; a list (no cache) is cut off at it
			String overflow = ref.getDrawing() == null ? "hidden" : "visible";
			svg.setAttribute("overflow", overflow);
			svg.setAttribute("style", "position:absolute;left:0;top:0;overflow:" + overflow);
			SvgIds.prefix(svg, idPrefix(context, anchorOrInline));
			box.appendChild(svg);
		}
		return box;
	}

	/** For the XSLT's wp:inline|wp:anchor template, a dgm:relIds: {@link #diagram}, or nothing */
	public static org.w3c.dom.DocumentFragment diagramXslt(org.docx4j.convert.out.html.HTMLConversionContext context,
			org.w3c.dom.traversal.NodeIterator anchorIt) {
		try {
			Node anchorNode = anchorIt == null ? null : anchorIt.nextNode();
			if (anchorNode == null) return null;
			jakarta.xml.bind.Unmarshaller u = org.docx4j.jaxb.Context.jc.createUnmarshaller();
			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
			Object anchorOrInline = org.docx4j.XmlUtils.unwrap(u.unmarshal(anchorNode));
			Document document = org.docx4j.XmlUtils.getNewDocumentBuilder().newDocument();
			Element box = diagram(context, anchorOrInline, document);
			if (box == null) return null;
			document.appendChild(box);
			org.w3c.dom.DocumentFragment f = document.createDocumentFragment();
			f.appendChild(document.getDocumentElement());
			return f;
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return null;
		}
	}

	/**
	 * A w:pict or w:object holding VML WordArt (CR-083 phase 4), drawn: the SVG the PDF has, in its line at its box,
	 * where HTML writes a VML picture (it positions none). Not written from a header or footer (D17).
	 *
	 * @return the fragment, empty where nothing is written (a header's or footer's, or one Word draws nothing of); null
	 *         where it isn't VML WordArt, for the picture route
	 * @since 17.3.7
	 */
	public static org.w3c.dom.DocumentFragment vmlWordArt(AbstractWmlConversionContext context, Object pictOrIterator) {
		org.docx4j.wml.CTPictureBase pict = null;
		if (pictOrIterator instanceof org.docx4j.wml.CTPictureBase) {
			pict = (org.docx4j.wml.CTPictureBase) pictOrIterator;
		} else if (pictOrIterator instanceof org.w3c.dom.traversal.NodeIterator) {
			org.w3c.dom.Node n = ((org.w3c.dom.traversal.NodeIterator) pictOrIterator).nextNode();
			if (n == null) return null;
			try {
				Object jaxb = org.docx4j.XmlUtils.unwrap(org.docx4j.XmlUtils.unmarshal(n, org.docx4j.jaxb.Context.jc,
						"object".equals(n.getLocalName()) ? org.docx4j.wml.CTObject.class : org.docx4j.wml.Pict.class));
				if (jaxb instanceof org.docx4j.wml.CTPictureBase) pict = (org.docx4j.wml.CTPictureBase) jaxb;
			} catch (Exception e) {
				log.warn("VML WordArt couldn't be read: " + e.getMessage());
				return null;
			}
		}
		if (pict == null || context == null || context.getWmlPackage() == null) return null;
		org.docx4j.vml.CTShape shape = null;
		for (Object o : pict.getAnyAndAny()) {
			Object u = org.docx4j.XmlUtils.unwrap(o);
			if (u instanceof org.docx4j.vml.CTShape) {
				shape = (org.docx4j.vml.CTShape) u;
				break;
			}
		}
		if (shape == null) return null;
		Document document = org.docx4j.XmlUtils.neww3cDomDocument();
		org.w3c.dom.DocumentFragment frag = document.createDocumentFragment();
		try {
			Part part = context.getCurrentPart();
			Object root = part instanceof org.docx4j.openpackaging.parts.JaxbXmlPart
					? ((org.docx4j.openpackaging.parts.JaxbXmlPart<?>) part).getJaxbElement() : null;
			org.docx4j.model.shapes.VmlShapes.Resolved r = org.docx4j.model.shapes.VmlShapes.resolve(shape, root, context.getVmlShapetypes());
			if (!r.isTextPath()) return null;
			// D17: VML WordArt in a header or footer isn't written in HTML
			if (part instanceof org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart
					|| part instanceof org.docx4j.openpackaging.parts.WordprocessingML.FooterPart) return frag;
			ShapeDrawer drawer = ShapeDrawer.getDrawer();
			org.docx4j.model.shapes.WordArtText art = org.docx4j.model.shapes.VmlWordArt.of(r, context.getWmlPackage());
			if (drawer == null || art == null) return frag;
			java.util.Map<String, String> props = style(r.getStyle());
			double w = org.docx4j.model.shapes.VmlShapes.length(props.get("width"), 0);
			double h = org.docx4j.model.shapes.VmlShapes.length(props.get("height"), 0);
			String flip = props.getOrDefault("flip", "").toLowerCase(java.util.Locale.ROOT);
			double rotation = 0;
			try {
				String rot = props.getOrDefault("rotation", "0").trim().toLowerCase(java.util.Locale.ROOT);
				rotation = rot.endsWith("fd") ? Double.parseDouble(rot.substring(0, rot.length() - 2)) / 65536 : Double.parseDouble(rot);
			} catch (NumberFormatException e) {
				rotation = 0;
			}
			ShapeOutlines geometry = org.docx4j.model.shapes.VmlGeometry.outlines(r.definition(), w, h);
			ShapeDrawer.WordArtDrawing d = drawer.drawVmlWordArt(art, geometry, part, ThemeColors.of(context.getWmlPackage()), w, h,
					rotation, flip.contains("x"), flip.contains("y"), true);
			if (d == null) return frag;
			for (String code : d.getProblems()) ConversionReport.warn(log, code, "VML WordArt in HTML (CR-083 D9)");
			Element box = document.createElement("span");
			box.setAttribute("class", BOX_CLASS);
			box.setAttribute("style", "display:inline-block;position:relative;vertical-align:bottom;width:" + pt(w) + ";height:" + pt(h));
			box.setAttribute("role", "img");
			box.setAttribute("aria-label", d.getText() == null ? "" : d.getText());
			Element svg = (Element) document.importNode(d.toSvg().getDocumentElement(), true);
			svg.setAttribute("width", pt(w));
			svg.setAttribute("height", pt(h));
			svg.setAttribute("viewBox", "0 0 " + num(w) + " " + num(h));
			svg.setAttribute("preserveAspectRatio", "none");
			svg.setAttribute("overflow", "visible");
			svg.setAttribute("style", "position:absolute;left:0;top:0;overflow:visible");
			svg.setAttribute("aria-hidden", "true");
			SvgIds.prefix(svg, "vml-" + Integer.toHexString(System.identityHashCode(shape)) + "-");
			box.appendChild(svg);
			frag.appendChild(box);
			return frag;
		} catch (RuntimeException | OutOfMemoryError e) {
			ConversionReport.warnLeftOut(log, "render.wordart.content", "VML WordArt couldn't be drawn in HTML: " + e, e);
			return frag;
		}
	}

	/** For the XSLT's w:pict template, which has found a text path: the drawing, or nothing */
	public static org.w3c.dom.DocumentFragment vmlWordArtXslt(org.docx4j.convert.out.html.HTMLConversionContext context,
			org.w3c.dom.traversal.NodeIterator pict) {
		org.w3c.dom.DocumentFragment frag = vmlWordArt(context, pict);
		return frag != null ? frag : org.docx4j.XmlUtils.neww3cDomDocument().createDocumentFragment();
	}

	// ------------------------------------------------------------------ VML shapes (CR-086 phase 5)

	/**
	 * A VML drawing in HTML (CR-086 phase 5): its fragment (a box in its line, or a rule's block), and its text boxes with
	 * the element each one's text goes in, which the caller fills (and then passes to {@link #phrasing}).
	 *
	 * @since 17.3.7
	 */
	public static final class VmlBox {
		/** The drawing; empty where Word draws nothing */
		public final org.w3c.dom.DocumentFragment fragment;
		/** Every text box with content, nested groups' too, in document order (the XSLT's {@code box}es) */
		public final List<org.docx4j.vml.CTTextbox> boxes;
		/** Each one's container, or null where its shape has no room for it */
		public final List<Element> texts;

		VmlBox(org.w3c.dom.DocumentFragment fragment, List<org.docx4j.vml.CTTextbox> boxes, List<Element> texts) {
			this.fragment = fragment;
			this.boxes = boxes;
			this.texts = texts;
		}
	}

	/** A w:pict's or w:object's first VML element, a v:shapetype aside (a v:group is one), or null */
	public static org.docx4j.vml.VmlShapeElements vmlElement(org.docx4j.wml.CTPictureBase pict) {
		if (pict == null) return null;
		for (Object o : pict.getAnyAndAny()) {
			Object u = org.docx4j.XmlUtils.unwrap(o);
			if (u instanceof org.docx4j.vml.VmlShapeElements && !(u instanceof org.docx4j.vml.CTShapetype)) {
				return (org.docx4j.vml.VmlShapeElements) u;
			}
		}
		return null;
	}

	/**
	 * A w:pict or w:object holding VML that this draws (CR-086 phase 5, D7), in its line as a DrawingML shape is
	 * ({@link #create}), by the visitor and the XSLT alike:
	 * <ul>
	 * <li>a group ({@code v:group}): its shapes in one drawing ({@link ShapeDrawer#drawVmlGroup}), its WordArt and
	 * pictures over it at their boxes, and each text box's text at its shape's box;</li>
	 * <li>a horizontal rule ({@code o:hr}, no picture): its rectangle at {@code o:hrpct} of the column, aligned by
	 * {@code o:hralign}, in a block of its own ({@link ShapeDrawer#drawVmlRule});</li>
	 * <li>a text box ({@code v:textbox} in any element): its shape drawn under its text, the text set in by its inset,
	 * half its stroke and its element's text rectangle
	 * ({@link org.docx4j.model.shapes.VmlTextBoxes}), as in the PDF;</li>
	 * <li>any other preset element or {@code v:shape}: drawn ({@link ShapeDrawer#drawVml}).</li>
	 * </ul>
	 * A picture ({@code v:imagedata}) and WordArt (a text path) are left to their routes ({@link #vmlPicture},
	 * {@link #vmlWordArt}). A shape in a header or footer is written where a DrawingML one is (HTML writes a header only
	 * for paged media); its WordArt isn't (CR-083 D17). Turned text boxes' text stays level, as a DrawingML shape's does.
	 * Without a {@link ShapeDrawer} nothing is drawn, and a text box's or a group's text is still written at its box.
	 *
	 * @return null where the VML isn't one this draws
	 * @since 17.3.7
	 */
	public static VmlBox vml(AbstractWmlConversionContext context, org.docx4j.wml.CTPictureBase pict, Document document) {
		if (pict == null || context == null || context.getWmlPackage() == null) return null;
		org.docx4j.vml.VmlShapeElements e = vmlElement(pict);
		if (e == null) return null;
		try {
			if (e instanceof org.docx4j.vml.CTGroup) return vmlGroup(context, (org.docx4j.vml.CTGroup) e, document);
			org.docx4j.model.shapes.VmlShapes.Resolved r = resolve(context, e);
			if (r == null || r.isTextPath() || r.hasPicture()) return null;
			switch (r.getKind()) {
			case IMAGE:
			case OTHER:
				return null;
			default:
			}
			if (isRule(e)) return vmlRule(context, e, r, document);
			org.docx4j.vml.CTTextbox t = org.docx4j.model.shapes.VmlTextBoxes.textBox(e);
			if (t != null) return vmlTextBox(context, e, t, r, document);
			return vmlShape(context, r, document);
		} catch (RuntimeException | OutOfMemoryError x) {
			ConversionReport.warnLeftOut(log, "render.shape.bad_geometry", "VML couldn't be drawn in HTML: " + x, x);
			return null;
		}
	}

	/**
	 * For the XSLT's w:pict and w:object templates: the VML drawn ({@link #vml}), each text box's converted content
	 * (a {@code box} each, in document order, as {@link VmlBox#boxes} has them) copied into its container; empty where nothing is
	 * drawn.
	 */
	public static org.w3c.dom.DocumentFragment vmlXslt(AbstractWmlConversionContext context, org.w3c.dom.traversal.NodeIterator pictIt,
			org.w3c.dom.traversal.NodeIterator childResultsIt) {
		Document document = org.docx4j.XmlUtils.neww3cDomDocument();
		org.w3c.dom.DocumentFragment empty = document.createDocumentFragment();
		org.docx4j.wml.CTPictureBase pict = unmarshal(pictIt);
		if (pict == null) return empty;
		VmlBox box = vml(context, pict, document);
		if (box == null) {
			// WordArt in a w:object, as the visitor takes it (the w:pict template has found a w:pict's)
			org.w3c.dom.DocumentFragment art = vmlWordArt(context, pict);
			if (art != null) return art;
			log.warn("Couldn't render w:pict content (VML neither drawn nor a picture)");
			return empty;
		}
		org.w3c.dom.Node results = childResultsIt == null ? null : childResultsIt.nextNode();
		List<Node> boxes = new ArrayList<Node>();
		if (results != null) {
			for (Node n = results.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (n.getNodeType() == Node.ELEMENT_NODE && "box".equals(n.getLocalName())) boxes.add(n);
			}
		}
		for (int i = 0; i < box.texts.size() && i < boxes.size(); i++) {
			Element container = box.texts.get(i);
			if (container == null) continue;
			for (Node n = boxes.get(i).getFirstChild(); n != null; n = n.getNextSibling()) org.docx4j.XmlUtils.treeCopy(n, container);
			phrasing(container);
		}
		return box.fragment;
	}

	private static org.docx4j.wml.CTPictureBase unmarshal(org.w3c.dom.traversal.NodeIterator it) {
		Node n = it == null ? null : it.nextNode();
		if (n == null) return null;
		try {
			Object jaxb = org.docx4j.XmlUtils.unwrap(org.docx4j.XmlUtils.unmarshal(n, org.docx4j.jaxb.Context.jc,
					"object".equals(n.getLocalName()) ? org.docx4j.wml.CTObject.class : org.docx4j.wml.Pict.class));
			return jaxb instanceof org.docx4j.wml.CTPictureBase ? (org.docx4j.wml.CTPictureBase) jaxb : null;
		} catch (Exception e) {
			log.warn("VML couldn't be read: " + e.getMessage());
			return null;
		}
	}

	/**
	 * A VML picture ({@code v:imagedata}) by the picture route ({@link org.docx4j.model.images.WordXmlPictureE10}), with
	 * its frame over it where its shape is stroked ({@link ShapeDrawer#drawVmlFrame}, CR-086 phase 3), as in the PDF
	 *
	 * @param pictOrIterator the w:pict or w:object, as JAXB or (from the XSLT) a NodeIterator
	 * @since 17.3.7
	 */
	public static org.w3c.dom.DocumentFragment vmlPicture(AbstractWmlConversionContext context, Object pictOrIterator) {
		org.docx4j.wml.CTPictureBase pict = pictOrIterator instanceof org.w3c.dom.traversal.NodeIterator
				? unmarshal((org.w3c.dom.traversal.NodeIterator) pictOrIterator) : (org.docx4j.wml.CTPictureBase) pictOrIterator;
		org.w3c.dom.DocumentFragment picture = org.docx4j.model.images.WordXmlPictureE10.createHtmlImgE10(context, pict);
		if (picture == null || !picture.hasChildNodes() || pict == null) return picture;
		ShapeDrawer drawer = ShapeDrawer.getDrawer();
		org.docx4j.vml.VmlShapeElements e = vmlElement(pict);
		if (drawer == null || !(e instanceof org.docx4j.vml.CTShape)) return picture;
		try {
			org.docx4j.model.shapes.VmlShapes.Resolved r = resolve(context, e);
			if (r == null || !r.hasPicture() || !r.isStroked()) return picture;
			java.util.Map<String, String> props = style(r.getStyle());
			double w = org.docx4j.model.shapes.VmlShapes.length(props.get("width"), 0);
			double h = org.docx4j.model.shapes.VmlShapes.length(props.get("height"), 0);
			if (!(w > 0) || !(h > 0)) return picture;
			ShapeDrawer.Drawing frame = drawer.drawVmlFrame(r, ThemeColors.of(context.getWmlPackage()), w, h);
			if (frame == null) return picture;
			for (String code : frame.getProblems()) ConversionReport.warn(log, code, "a VML picture's frame in HTML (CR-086 D6)");
			if (paintsNothing(frame)) return picture;
			Document document = picture.getOwnerDocument();
			Element box = document.createElement("span");
			box.setAttribute("class", BOX_CLASS);
			box.setAttribute("style", "display:inline-block;position:relative;vertical-align:bottom;width:" + pt(w) + ";height:" + pt(h));
			while (picture.getFirstChild() != null) {
				Node n = picture.getFirstChild();
				if (n instanceof Element) {
					/* at the box's top left, under its frame: the picture route copies the shape's style into the img's,
					 * its position and margins with it (position:absolute;margin-left:180pt), which in the box would put
					 * the picture that far from its frame */
					Element img = (Element) n;
					String s = img.getAttribute("style");
					img.setAttribute("style", (s.isEmpty() ? "" : s + ";") + "position:absolute;left:0;top:0;margin:0;width:" + pt(w)
							+ ";height:" + pt(h));
				}
				box.appendChild(n);
			}
			// the frame over the picture, as Word paints it (vs16-17)
			box.appendChild(svg(document, frame, 0, 0, w, h, vmlIdPrefix(context, e)));
			picture.appendChild(box);
			return picture;
		} catch (RuntimeException | OutOfMemoryError x) {
			ConversionReport.warn(log, "render.shape.bad_geometry", "a VML picture's frame couldn't be drawn in HTML: " + x, x);
			return picture;
		}
	}

	/** A single VML shape drawn, in its line at its box (a box of no size, a line's: at what it paints) */
	private static VmlBox vmlShape(AbstractWmlConversionContext context, org.docx4j.model.shapes.VmlShapes.Resolved r, Document document) {
		org.w3c.dom.DocumentFragment frag = document.createDocumentFragment();
		VmlBox none = new VmlBox(frag, new ArrayList<org.docx4j.vml.CTTextbox>(), new ArrayList<Element>());
		org.docx4j.vml.CTShapetype st = r.getShapetype();
		if (st != null && st.getSpt() != null && Math.round(st.getSpt()) == 201) {
			ConversionReport.warn(log, org.docx4j.model.shapes.VmlPaint.NOT_DRAWN, "a VML host control (o:spt 201) with no picture (CR-086 D10)");
			return none;
		}
		ShapeDrawer drawer = ShapeDrawer.getDrawer();
		if (drawer == null) return none;
		java.util.Map<String, String> props = style(r.getStyle());
		double w = org.docx4j.model.shapes.VmlShapes.length(props.get("width"), 0);
		double h = org.docx4j.model.shapes.VmlShapes.length(props.get("height"), 0);
		ShapeDrawer.Drawing drawn = drawVml(context, drawer, r, props, w, h, "a VML shape");
		if (paintsNothing(drawn)) return none; // Word draws nothing
		Element box;
		if (w > 0 && h > 0) {
			box = vmlBoxElement(document, w, h);
			box.appendChild(svg(document, drawn, 0, 0, w, h, vmlIdPrefix(context, r.getElement())));
		} else {
			// Word's v:line, v:polyline and v:curve: from and to, no width or height
			Rectangle2D b = drawn.getBounds();
			box = vmlBoxElement(document, b.getWidth(), b.getHeight());
			box.appendChild(svg(document, drawn, b.getX(), b.getY(), b.getWidth(), b.getHeight(), vmlIdPrefix(context, r.getElement())));
		}
		box.setAttribute("role", "img");
		box.setAttribute("aria-label", vmlLabel(r.getElement()));
		frag.appendChild(box);
		return none;
	}

	/** A VML text box: its shape drawn, its text over it at its insets */
	private static VmlBox vmlTextBox(AbstractWmlConversionContext context, org.docx4j.vml.VmlShapeElements e, org.docx4j.vml.CTTextbox t,
			org.docx4j.model.shapes.VmlShapes.Resolved r, Document document) {
		org.w3c.dom.DocumentFragment frag = document.createDocumentFragment();
		List<org.docx4j.vml.CTTextbox> boxes = new ArrayList<org.docx4j.vml.CTTextbox>();
		List<Element> texts = new ArrayList<Element>();
		boxes.add(t);
		java.util.Map<String, String> props = style(r.getStyle());
		double w = org.docx4j.model.shapes.VmlShapes.length(props.get("width"), 0);
		double h = org.docx4j.model.shapes.VmlShapes.length(props.get("height"), 0);
		if (!(w > 0) || !(h > 0)) {
			// no box to set it in: its text in its line, so that none is lost
			Element text = document.createElement("span");
			text.setAttribute("class", TEXT_CLASS);
			text.setAttribute("style", "display:inline-block");
			frag.appendChild(text);
			texts.add(text);
			return new VmlBox(frag, boxes, texts);
		}
		Element box = vmlBoxElement(document, w, h);
		ShapeDrawer drawer = ShapeDrawer.getDrawer();
		if (drawer != null) {
			ShapeDrawer.Drawing drawn = drawVml(context, drawer, r, props, w, h, "a VML text box's shape");
			if (!paintsNothing(drawn)) box.appendChild(svg(document, drawn, 0, 0, w, h, vmlIdPrefix(context, e)));
		}
		Element text = vmlTextContainer(document, new Rectangle2D.Double(0, 0, w, h),
				org.docx4j.model.shapes.VmlTextBoxes.insets(e, t, r, w, h));
		box.appendChild(text);
		texts.add(text);
		frag.appendChild(box);
		return new VmlBox(frag, boxes, texts);
	}

	/**
	 * A VML group: its box, its shapes drawn as one, its WordArt (not from a header or footer: D17) and pictures over it
	 * at their boxes, unturned as the PDF's pictures are; each text box's container at its shape's box
	 */
	private static VmlBox vmlGroup(AbstractWmlConversionContext context, org.docx4j.vml.CTGroup group, Document document) {
		Part part = context.getCurrentPart();
		Object root = part instanceof org.docx4j.openpackaging.parts.JaxbXmlPart
				? ((org.docx4j.openpackaging.parts.JaxbXmlPart<?>) part).getJaxbElement() : null;
		java.util.Map<String, String> gp = style(group.getStyle());
		double gw = org.docx4j.model.shapes.VmlShapes.length(gp.get("width"), 0);
		double gh = org.docx4j.model.shapes.VmlShapes.length(gp.get("height"), 0);
		String flip = gp.getOrDefault("flip", "").toLowerCase(Locale.ROOT);
		double rotation = org.docx4j.model.shapes.VmlGroup.rotation(gp.get("rotation"));
		org.docx4j.model.shapes.VmlGroup.Members members = org.docx4j.model.shapes.VmlGroup.members(group, gw, gh, rotation,
				flip.contains("x"), flip.contains("y"), root, context.getVmlShapetypes());
		org.w3c.dom.DocumentFragment frag = document.createDocumentFragment();
		List<org.docx4j.vml.CTTextbox> boxes = new ArrayList<org.docx4j.vml.CTTextbox>();
		List<Element> texts = new ArrayList<Element>();
		boolean sized = gw > 0 && gh > 0;
		Element box = sized ? vmlBoxElement(document, gw, gh) : null;
		ShapeDrawer drawer = ShapeDrawer.getDrawer();
		ThemeColors theme = ThemeColors.of(context.getWmlPackage());
		boolean paints = false;
		if (drawer != null && sized) {
			final Part host = part;
			ShapeDrawer.Drawing drawn = drawer.drawVmlGroup(group, root, context.getVmlShapetypes(), theme, gw, gh, rotation,
					flip.contains("x"), flip.contains("y"), relId -> picture(host, relId));
			if (drawn != null) {
				for (String code : drawn.getProblems()) ConversionReport.warn(log, code, "a VML group in HTML (CR-086 D6)");
				if (!paintsNothing(drawn)) {
					box.appendChild(svg(document, drawn, 0, 0, gw, gh, vmlIdPrefix(context, group)));
					paints = true;
				}
			}
		}
		boolean hf = part instanceof org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart
				|| part instanceof org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
		boolean text = false;
		for (org.docx4j.model.shapes.VmlGroup.Member m : members.getMembers()) {
			org.docx4j.vml.VmlShapeElements e = m.getElement();
			Rectangle2D.Double b = m.getBox();
			org.docx4j.model.shapes.VmlShapes.Resolved r = m.getResolved();
			org.docx4j.vml.CTTextbox t = org.docx4j.model.shapes.VmlTextBoxes.textBox(e);
			if (sized && b.width > 0 && b.height > 0 && r != null && t == null) {
				if (r.isTextPath()) {
					if (!hf && drawer != null) {
						Element art = groupWordArt(context, drawer, theme, r, m, document);
						if (art != null) box.appendChild(art);
					}
				} else if (r.hasPicture() && e instanceof org.docx4j.vml.CTShape) {
					Element pic = groupPicture(context, (org.docx4j.vml.CTShape) e, b, document);
					if (pic != null) box.appendChild(pic);
				}
			}
			if (t == null) continue;
			boxes.add(t);
			Element container = null;
			if (sized && b.width > 0 && b.height > 0) {
				container = vmlTextContainer(document, b, org.docx4j.model.shapes.VmlTextBoxes.insets(e, t, r, b.width, b.height));
				box.appendChild(container);
				text = true;
			} else if (!sized) {
				// no box to set it in: its text in its line, so that none is lost
				container = document.createElement("span");
				container.setAttribute("class", TEXT_CLASS);
				container.setAttribute("style", "display:inline-block");
				frag.appendChild(container);
			}
			texts.add(container);
		}
		if (box != null && (paints || box.hasChildNodes())) {
			if (!text) {
				box.setAttribute("role", "img");
				box.setAttribute("aria-label", vmlLabel(group));
			}
			frag.insertBefore(box, frag.getFirstChild());
		}
		return new VmlBox(frag, boxes, texts);
	}

	/** A group's WordArt at its box, turned as the group turns it, or null */
	private static Element groupWordArt(AbstractWmlConversionContext context, ShapeDrawer drawer, ThemeColors theme,
			org.docx4j.model.shapes.VmlShapes.Resolved r, org.docx4j.model.shapes.VmlGroup.Member m, Document document) {
		org.docx4j.model.shapes.WordArtText art = org.docx4j.model.shapes.VmlWordArt.of(r, context.getWmlPackage());
		if (art == null) return null;
		Rectangle2D.Double b = m.getBox();
		ShapeOutlines geometry = org.docx4j.model.shapes.VmlGeometry.outlines(r.definition(), b.width, b.height);
		ShapeDrawer.WordArtDrawing d = drawer.drawVmlWordArt(art, geometry, context.getCurrentPart(), theme, b.width, b.height,
				m.getRotation(), m.isFlipH(), m.isFlipV(), true);
		if (d == null) return null;
		for (String code : d.getProblems()) ConversionReport.warn(log, code, "VML WordArt in a group in HTML (CR-083 D9)");
		Element at = document.createElement("span");
		at.setAttribute("style", "position:absolute;left:" + pt(b.x) + ";top:" + pt(b.y) + ";width:" + pt(b.width) + ";height:"
				+ pt(b.height));
		at.setAttribute("role", "img");
		at.setAttribute("aria-label", d.getText() == null ? "" : d.getText());
		Element svg = (Element) document.importNode(d.toSvg().getDocumentElement(), true);
		place(svg, 0, 0, b.width, b.height);
		SvgIds.prefix(svg, vmlIdPrefix(context, m.getElement()));
		at.appendChild(svg);
		return at;
	}

	/** A group's picture at its box, by the picture route, unturned (as the PDF draws it), or null */
	private static Element groupPicture(AbstractWmlConversionContext context, org.docx4j.vml.CTShape e, Rectangle2D.Double b,
			Document document) {
		org.docx4j.vml.CTShape pic = org.docx4j.XmlUtils.deepCopy(e);
		pic.setStyle("width:" + num(b.width) + "pt;height:" + num(b.height) + "pt");
		org.docx4j.wml.Pict tmp = new org.docx4j.wml.Pict();
		tmp.getAnyAndAny().add(new org.docx4j.vml.ObjectFactory().createShape(pic));
		org.w3c.dom.DocumentFragment f = org.docx4j.model.images.WordXmlPictureE10.createHtmlImgE10(context, tmp);
		if (f == null || !f.hasChildNodes()) return null;
		Element at = document.createElement("span");
		at.setAttribute("style", "position:absolute;line-height:0;left:" + pt(b.x) + ";top:" + pt(b.y) + ";width:" + pt(b.width)
				+ ";height:" + pt(b.height));
		for (Node n = f.getFirstChild(); n != null; n = n.getNextSibling()) {
			Node copy = document.importNode(n, true);
			if (copy instanceof Element) {
				Element c = (Element) copy;
				c.removeAttribute("width");
				c.removeAttribute("height");
				String s = c.getAttribute("style");
				c.setAttribute("style", (s.isEmpty() ? "" : s + ";") + "width:" + pt(b.width) + ";height:" + pt(b.height));
			}
			at.appendChild(copy);
		}
		return at;
	}

	/**
	 * A horizontal rule: a block of its own (it takes the paragraph's line in Word), the rule {@code o:hrpct} tenths of a
	 * percent of the column wide (absent, all of it), its style's height high, aligned by {@code o:hralign}, bevelled
	 * where it is Word's standard one and shaded (CR-086 D5, phase 3)
	 */
	private static VmlBox vmlRule(AbstractWmlConversionContext context, org.docx4j.vml.VmlShapeElements e,
			org.docx4j.model.shapes.VmlShapes.Resolved r, Document document) {
		org.w3c.dom.DocumentFragment frag = document.createDocumentFragment();
		VmlBox none = new VmlBox(frag, new ArrayList<org.docx4j.vml.CTTextbox>(), new ArrayList<Element>());
		ShapeDrawer drawer = ShapeDrawer.getDrawer();
		if (drawer == null) return none;
		org.docx4j.vml.VmlAllCoreAttributes a = (org.docx4j.vml.VmlAllCoreAttributes) e;
		java.util.Map<String, String> props = style(a.getStyle());
		double h = org.docx4j.model.shapes.VmlShapes.length(props.get("height"), 0);
		if (!(h > 0)) return none;
		double col = 451.3; // A4 with Word's margins, where the section can't be had
		try {
			col = context.getSections().getCurrentSection().getPageDimensions().getWritableWidthTwips() / 20d;
		} catch (RuntimeException x) {
			log.debug("No section for a VML rule's column: " + x);
		}
		double pct = a.getHrpct() == null ? 1 : Math.max(0, Math.min(1000, a.getHrpct())) / 1000d;
		boolean bevel = isTrue(a.getHrstd()) && !isTrue(a.getHrnoshade());
		ShapeDrawer.Drawing drawn = drawer.drawVmlRule(r, ThemeColors.of(context.getWmlPackage()), col * pct, h, bevel);
		if (drawn == null) return none;
		for (String code : drawn.getProblems()) ConversionReport.warn(log, code, "a VML horizontal rule in HTML (CR-086 D6)");
		if (paintsNothing(drawn)) return none;
		Rectangle2D b = drawn.getBounds();
		String align = a.getHralign() == null ? "left" : a.getHralign().value();
		Element block = document.createElement("span");
		block.setAttribute("class", BOX_CLASS + "-rule");
		block.setAttribute("style", "display:block;line-height:0;text-indent:0;text-align:"
				+ ("center".equals(align) ? "center" : "right".equals(align) ? "right" : "left"));
		Element box = vmlBoxElement(document, b.getWidth(), b.getHeight());
		box.setAttribute("role", "separator");
		box.appendChild(svg(document, drawn, b.getX(), b.getY(), b.getWidth(), b.getHeight(), vmlIdPrefix(context, e)));
		block.appendChild(box);
		frag.appendChild(block);
		return none;
	}

	private static ShapeDrawer.Drawing drawVml(AbstractWmlConversionContext context, ShapeDrawer drawer,
			org.docx4j.model.shapes.VmlShapes.Resolved r, java.util.Map<String, String> props, double w, double h, String what) {
		String flip = props.getOrDefault("flip", "").toLowerCase(Locale.ROOT);
		final Part host = context.getCurrentPart();
		ShapeDrawer.Drawing drawn = drawer.drawVml(r, ThemeColors.of(context.getWmlPackage()), w, h,
				org.docx4j.model.shapes.VmlGroup.rotation(props.get("rotation")), flip.contains("x"), flip.contains("y"),
				relId -> picture(host, relId));
		if (drawn != null) {
			for (String code : drawn.getProblems()) {
				ShapeOutlines o = drawn.getOutlines();
				String detail = o != null && code.equals(o.getProblem()) ? o.getDetail() : null;
				ConversionReport.warn(log, code, "" + what + " (" + r.getElement().getClass().getSimpleName() + ")" + (detail == null ? "" : ", " + detail)
						+ " in HTML (CR-086 D6)");
			}
		}
		return drawn;
	}

	/** The VML element read with its shapetype (the part's, else Word's built-in), for the part being converted */
	private static org.docx4j.model.shapes.VmlShapes.Resolved resolve(AbstractWmlConversionContext context,
			org.docx4j.vml.VmlShapeElements e) {
		Part part = context.getCurrentPart();
		Object root = part instanceof org.docx4j.openpackaging.parts.JaxbXmlPart
				? ((org.docx4j.openpackaging.parts.JaxbXmlPart<?>) part).getJaxbElement() : null;
		return org.docx4j.model.shapes.VmlShapes.resolve(e, root, context.getVmlShapetypes());
	}

	private static boolean isRule(org.docx4j.vml.VmlShapeElements e) {
		return e instanceof org.docx4j.vml.VmlAllCoreAttributes && isTrue(((org.docx4j.vml.VmlAllCoreAttributes) e).getHr());
	}

	private static boolean isTrue(org.docx4j.vml.officedrawing.STTrueFalse v) {
		return v == org.docx4j.vml.officedrawing.STTrueFalse.T || v == org.docx4j.vml.officedrawing.STTrueFalse.TRUE;
	}

	private static boolean paintsNothing(ShapeDrawer.Drawing d) {
		if (d == null || d.isEmpty()) return true;
		Rectangle2D b = d.getBounds();
		return !(b.getWidth() > 0 && b.getHeight() > 0);
	}

	private static Element vmlBoxElement(Document document, double w, double h) {
		Element box = document.createElement("span");
		box.setAttribute("class", BOX_CLASS);
		box.setAttribute("style", "display:inline-block;position:relative;vertical-align:bottom;width:" + pt(Math.max(LEAST_EXTENT_PT, w))
				+ ";height:" + pt(Math.max(LEAST_EXTENT_PT, h)));
		return box;
	}

	/** The drawing as an svg over the box, its viewBox (x, y, w, h) in the drawing's frame, what it paints past it shown */
	private static Element svg(Document document, ShapeDrawer.Drawing drawn, double x, double y, double w, double h, String ids) {
		Element svg = (Element) document.importNode(drawn.toSvg().getDocumentElement(), true);
		place(svg, x, y, Math.max(LEAST_EXTENT_PT, w), Math.max(LEAST_EXTENT_PT, h));
		SvgIds.prefix(svg, ids);
		return svg;
	}

	private static void place(Element svg, double x, double y, double w, double h) {
		svg.setAttribute("width", pt(w));
		svg.setAttribute("height", pt(h));
		svg.setAttribute("viewBox", num(x) + " " + num(y) + " " + num(w) + " " + num(h));
		svg.setAttribute("preserveAspectRatio", "none");
		svg.setAttribute("overflow", "visible");
		svg.setAttribute("style", "position:absolute;left:0;top:0;overflow:visible");
		svg.setAttribute("aria-hidden", "true");
	}

	/** A VML text box's text: at its box in the drawing's frame, set in by its insets, from the top (as the PDF has it) */
	private static Element vmlTextContainer(Document document, Rectangle2D b, double[] in) {
		if (in == null) in = org.docx4j.model.shapes.VmlTextBoxes.defaultInset();
		Element t = document.createElement("span");
		t.setAttribute("class", TEXT_CLASS);
		t.setAttribute("style", "position:absolute;box-sizing:border-box;display:flex;flex-direction:column;overflow:visible"
				+ ";left:" + pt(b.getX()) + ";top:" + pt(b.getY()) + ";width:" + pt(b.getWidth()) + ";height:" + pt(b.getHeight())
				+ ";padding:" + pt(in[1]) + " " + pt(in[2]) + " " + pt(in[3]) + " " + pt(in[0]) + ";justify-content:flex-start");
		return t;
	}

	/** A VML shape's alternative text: its {@code alt}, else its {@code title}, else "Shape" */
	private static String vmlLabel(org.docx4j.vml.VmlShapeElements e) {
		if (e instanceof org.docx4j.vml.VmlAllCoreAttributes) {
			org.docx4j.vml.VmlAllCoreAttributes a = (org.docx4j.vml.VmlAllCoreAttributes) e;
			if (a.getAlt() != null && !a.getAlt().trim().isEmpty()) return a.getAlt().trim();
			if (a.getTitle() != null && !a.getTitle().trim().isEmpty()) return a.getTitle().trim();
		}
		return "Shape";
	}

	/** A prefix for the drawing's ids: its part's name and the element */
	private static String vmlIdPrefix(AbstractWmlConversionContext context, Object e) {
		String part = "";
		if (context != null && context.getCurrentPart() != null) {
			String n = context.getCurrentPart().getPartName().getName();
			part = n.substring(n.lastIndexOf('/') + 1).replace(".xml", "");
		}
		return ("docx4j-vml-" + part + "-" + Integer.toHexString(System.identityHashCode(e)) + "-").replaceAll("[^A-Za-z0-9_-]", "_");
	}

	/** A style attribute's properties */
	private static java.util.Map<String, String> style(String css) {
		java.util.Map<String, String> out = new java.util.LinkedHashMap<String, String>();
		if (css == null) return out;
		for (String decl : css.split(";")) {
			int colon = decl.indexOf(':');
			if (colon > 0) out.put(decl.substring(0, colon).trim().toLowerCase(java.util.Locale.ROOT), decl.substring(colon + 1).trim());
		}
		return out;
	}

	/**
	 * A text box drawn as WordArt (CR-083 phase 1): a box of the size Word draws ({@code wrap="none"}: as wide as its
	 * text; {@code a:spAutoFit}: as tall), holding the SVG the PDF has, its text in it real or invisible as Word's PDF has
	 * it; no text container, the text being in the drawing. Null where it isn't WordArt or can't be drawn: then it is a
	 * text box as any other.
	 */
	private static Box wordArt(AbstractWmlConversionContext context, CTWordprocessingShape wsp, long cx, long cy, Document document,
			Object anchorOrInline) {
		ShapeDrawer drawer = ShapeDrawer.getDrawer();
		if (drawer == null || context == null || context.getWmlPackage() == null) return null;
		try {
			org.docx4j.model.shapes.WordArtText art = org.docx4j.model.shapes.WordArtText.of(wsp, context.getWmlPackage());
			if (art == null) return null;
			ThemeColors theme = ThemeColors.of(context.getWmlPackage());
			final Part host = context.getCurrentPart();
			ShapeDrawer.WordArtDrawing d = drawer.drawWordArt(art, host, theme, cx, cy, relId -> picture(host, relId));
			if (d == null) return null;
			for (String code : d.getProblems()) ConversionReport.warn(log, code, "WordArt in HTML (CR-083 D9)");
			double w = Math.max(LEAST_EXTENT_PT, d.getWidth()), h = Math.max(LEAST_EXTENT_PT, d.getHeight());
			Element box = document.createElement("span");
			box.setAttribute("class", BOX_CLASS);
			box.setAttribute("style", "display:inline-block;position:relative;vertical-align:bottom;width:" + pt(w) + ";height:" + pt(h));
			box.setAttribute("role", "img");
			box.setAttribute("aria-label", d.getText() == null || d.getText().isEmpty() ? label(anchorOrInline) : d.getText());
			Element svg = (Element) document.importNode(d.toSvg().getDocumentElement(), true);
			svg.setAttribute("width", pt(w));
			svg.setAttribute("height", pt(h));
			svg.setAttribute("viewBox", "0 0 " + num(w) + " " + num(h));
			svg.setAttribute("preserveAspectRatio", "none");
			svg.setAttribute("overflow", "visible");
			svg.setAttribute("style", "position:absolute;left:0;top:0;overflow:visible");
			svg.setAttribute("aria-hidden", "true");
			SvgIds.prefix(svg, idPrefix(context, anchorOrInline));
			box.appendChild(svg);
			List<CTWordprocessingShape> shapes = new ArrayList<CTWordprocessingShape>();
			shapes.add(wsp);
			List<Element> texts = new ArrayList<Element>();
			texts.add(null);
			return new Box(box, shapes, texts);
		} catch (RuntimeException | OutOfMemoryError e) {
			// out of memory too: the drawing is let go and the text box stays text, as a picture's adjustments are (CR-084)
			ConversionReport.warnLeftOut(log, "render.wordart.content", "WordArt couldn't be drawn in HTML, left as text: " + e, e);
			return null;
		}
	}

	/**
	 * A shape's text: positioned at its box in the shape's box, set in by its text rectangle and its insets with half
	 * its line, anchored as its bodyPr says.  Turned shapes' text stays level, as in the PDF (CR-080 D3).
	 */
	private static Element textContainer(Document document, CTWordprocessingShape wsp, Rectangle2D b, ShapeOutlines o) {
		double[] in = ShapeText.textInsets(ShapeText.withLine(ShapeText.bodyInsets(wsp), ShapeText.linePt(wsp)), o, wsp,
				b.getWidth(), b.getHeight());
		if (in == null) in = ShapeText.DEFAULT_INSETS;
		String anchor = ShapeText.anchor(wsp);
		Element t = document.createElement("span");
		t.setAttribute("class", TEXT_CLASS);
		t.setAttribute("style", "position:absolute;box-sizing:border-box;display:flex;flex-direction:column;overflow:visible"
				+ ";left:" + pt(b.getX()) + ";top:" + pt(b.getY()) + ";width:" + pt(b.getWidth()) + ";height:" + pt(b.getHeight())
				+ ";padding:" + pt(in[1]) + " " + pt(in[2]) + " " + pt(in[3]) + " " + pt(in[0])
				+ ";justify-content:" + ("ctr".equals(anchor) ? "center" : "b".equals(anchor) ? "flex-end" : "flex-start"));
		return t;
	}

	/**
	 * A shape's converted text as phrasing content: each {@code p} (and {@code div}) under the container becomes a
	 * {@code span} with {@code display:block}, its attributes kept, so that the box stays whole inside its anchor's
	 * {@code p} when an HTML parser reads it.
	 */
	public static void phrasing(Element container) {
		List<Element> blocks = new ArrayList<Element>();
		collectBlocks(container, blocks);
		for (Element e : blocks) {
			Element span = e.getOwnerDocument().createElementNS(e.getNamespaceURI(), e.getPrefix() == null ? "span" : e.getPrefix() + ":span");
			for (int i = 0; i < e.getAttributes().getLength(); i++) {
				org.w3c.dom.Attr a = (org.w3c.dom.Attr) e.getAttributes().item(i);
				span.setAttributeNS(a.getNamespaceURI(), a.getName(), a.getValue());
			}
			String style = span.getAttribute("style");
			span.setAttribute("style", "display:block;" + style);
			while (e.getFirstChild() != null) span.appendChild(e.getFirstChild());
			e.getParentNode().replaceChild(span, e);
		}
	}

	private static void collectBlocks(Node n, List<Element> out) {
		for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (!(c instanceof Element)) continue;
			String name = c.getLocalName() == null ? c.getNodeName() : c.getLocalName();
			if ("table".equals(name)) continue; // a table in a text box stays one (rare)
			if ("p".equals(name) || "div".equals(name)) out.add((Element) c);
			collectBlocks(c, out);
		}
	}

	private static ShapeDrawer.Drawing draw(AbstractWmlConversionContext context, Object graphic, long cx, long cy) {
		ShapeDrawer drawer = ShapeDrawer.getDrawer();
		if (drawer == null) return null;
		try {
			ThemeColors theme = ThemeColors.of(context.getWmlPackage());
			final Part host = context.getCurrentPart();
			ShapeDrawer.Drawing d = drawer.draw(graphic, host, theme, cx, cy, relId -> picture(host, relId));
			if (d != null) {
				for (String code : d.getProblems()) ConversionReport.warn(log, code, "a DrawingML shape in HTML (CR-080 D9)");
			}
			return d;
		} catch (RuntimeException e) {
			ConversionReport.warnLeftOut(log, "render.shape.bad_geometry", "a DrawingML shape couldn't be drawn in HTML: " + e, e);
			return null;
		}
	}

	/** A shape's geometry with no drawer to hand, for its text rectangle; null where it can't be had */
	private static ShapeOutlines outlines(CTWordprocessingShape wsp, long cx, long cy) {
		try {
			return wsp.getSpPr() == null ? null : ShapeGeometry.outlines(wsp.getSpPr(), cx, cy);
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** A picture fill's picture, by its relationship from the part being converted; null where ImageIO can't read it */
	private static BufferedImage picture(Part host, String relId) {
		try {
			if (host == null || host.getRelationshipsPart() == null) return null;
			Part p = host.getRelationshipsPart().getPart(relId);
			if (!(p instanceof BinaryPart)) return null;
			java.nio.ByteBuffer b = ((BinaryPart) p).getBuffer();
			byte[] bytes = new byte[b.remaining()];
			b.duplicate().get(bytes);
			// in sRGB: a CMYK JPEG drawn into the shape's SVG was an empty image (17.3.9, Bitmaps.rgb)
			return org.docx4j.model.images.Bitmaps.rgb(javax.imageio.ImageIO.read(new ByteArrayInputStream(bytes)));
		} catch (Exception e) {
			log.debug("A picture fill's picture couldn't be read: " + e);
			return null;
		}
	}

	private static boolean takesNoSpace(Anchor a) {
		return a.getWrapSquare() == null && a.getWrapTight() == null && a.getWrapThrough() == null && a.getWrapTopAndBottom() == null;
	}

	/** The shape's alternative text: its docPr's description, else its name, else "Shape" */
	private static String label(Object anchorOrInline) {
		return label(anchorOrInline, "Shape");
	}

	/** The drawing's alternative text: its docPr's description, else its name, else the fallback */
	private static String label(Object anchorOrInline, String fallback) {
		org.docx4j.dml.CTNonVisualDrawingProps pr = anchorOrInline instanceof Anchor ? ((Anchor) anchorOrInline).getDocPr()
				: anchorOrInline instanceof Inline ? ((Inline) anchorOrInline).getDocPr() : null;
		if (pr != null && pr.getDescr() != null && !pr.getDescr().trim().isEmpty()) return pr.getDescr().trim();
		if (pr != null && pr.getName() != null && !pr.getName().trim().isEmpty()) return pr.getName().trim();
		return fallback;
	}

	/** A prefix unique to this drawing in the document: its part's name and its docPr id */
	private static String idPrefix(AbstractWmlConversionContext context, Object anchorOrInline) {
		org.docx4j.dml.CTNonVisualDrawingProps pr = anchorOrInline instanceof Anchor ? ((Anchor) anchorOrInline).getDocPr()
				: anchorOrInline instanceof Inline ? ((Inline) anchorOrInline).getDocPr() : null;
		String part = "";
		if (context != null && context.getCurrentPart() != null) {
			String n = context.getCurrentPart().getPartName().getName();
			part = n.substring(n.lastIndexOf('/') + 1).replace(".xml", "");
		}
		return ("docx4j-shape-" + part + "-" + (pr == null ? "0" : Long.toString(pr.getId())) + "-").replaceAll("[^A-Za-z0-9_-]", "_");
	}

	private static String pt(double v) {
		return num(v) + "pt";
	}

	private static String num(double v) {
		String s = String.format(Locale.ROOT, "%.2f", v);
		while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) s = s.substring(0, s.length() - 1);
		return "-0".equals(s) ? "0" : s;
	}
}
