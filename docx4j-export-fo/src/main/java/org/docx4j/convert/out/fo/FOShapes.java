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
package org.docx4j.convert.out.fo;

import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.docx4j.chart.render.api.ShapeRenderer;
import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingCanvas.CTWordprocessingCanvas;
import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingGroup.CTWordprocessingGroup;
import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.model.color.ThemeColors;
import org.docx4j.model.shapes.ShapeOutlines;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * A DrawingML shape ({@code wps:wsp}) drawn in the FO (CR-080 phase 2): its drawing, docx4j-chart-render's
 * {@link ShapeRenderer} as SVG, goes first in the shape's container, under its text, which is laid out in the
 * geometry's text rectangle.
 */
final class FOShapes {

	private static final Logger log = LoggerFactory.getLogger(FOShapes.class);

	private static final String XSL_FO = "http://www.w3.org/1999/XSL/Format";

	/**
	 * The presets Word draws no text in, though a text box be there (CR-080 phase 0): the line, the connectors and
	 * three of the chart symbols.
	 */
	static final Set<String> NO_TEXT = org.docx4j.model.shapes.ShapeText.NO_TEXT;

	private FOShapes() {}

	/** The shape's preset's name, or null for a custom geometry or none */
	static String preset(CTWordprocessingShape wsp) {
		return org.docx4j.model.shapes.ShapeText.preset(wsp);
	}

	/** Whether Word shows the shape's text: it has a text box, and its preset isn't one of {@link #NO_TEXT} */
	static boolean hasText(CTWordprocessingShape wsp) {
		return org.docx4j.model.shapes.ShapeText.hasText(wsp);
	}

	/**
	 * The shape drawn at its extent (Word draws it at its anchor's, whatever its a:xfrm says: phase 0, fp78, fp80); null
	 * where it can't be. Its gaps are logged, a code each.
	 */
	static ShapeRenderer.Drawn draw(AbstractWmlConversionContext context, CTWordprocessingShape wsp, long cx, long cy) {
		if (wsp == null || cx <= 0 && cy <= 0) return null;
		try {
			ThemeColors theme = ThemeColors.of(context.getWmlPackage());
			final Part host = context.getCurrentPart();
			ShapeRenderer.Drawn drawn = ShapeRenderer.draw(wsp.getSpPr(), wsp.getStyle(), theme, cx, cy, relId -> picture(host, relId), hasText(wsp),
					wsp.getBodyPr() != null && wsp.getBodyPr().getFlatTx() != null);
			for (String code : drawn.getProblems()) {
				log.warn(code + ": a DrawingML shape" + (drawn.getOutlines().getDetail() == null ? "" : ", " + drawn.getOutlines().getDetail())
						+ " (CR-080 D9)");
			}
			return drawn;
		} catch (RuntimeException e) {
			log.warn("render.shape.bad_geometry: a DrawingML shape couldn't be drawn: " + e, e);
			return null;
		}
	}

	/**
	 * The text box drawn as WordArt (CR-083 phases 1 and 2), at the box Word draws; null where it isn't WordArt or can't
	 * be drawn, and it stays text. Its gaps are logged, a code each (D9).
	 */
	static org.docx4j.chart.render.api.WordArtRenderer.Drawn wordArt(AbstractWmlConversionContext context, CTWordprocessingShape wsp,
			long cx, long cy) {
		if (wsp == null || context == null || context.getWmlPackage() == null) return null;
		try {
			org.docx4j.model.shapes.WordArtText art = org.docx4j.model.shapes.WordArtText.of(wsp, context.getWmlPackage());
			if (art == null) return null;
			ThemeColors theme = ThemeColors.of(context.getWmlPackage());
			final Part host = context.getCurrentPart();
			org.docx4j.chart.render.api.WordArtRenderer.Drawn drawn = org.docx4j.chart.render.api.WordArtRenderer.draw(art,
					org.docx4j.model.chart.ChartFonts.of(host), theme, cx, cy, relId -> picture(host, relId));
			if (drawn == null) return null;
			for (String code : drawn.getProblems()) log.warn(code + ": WordArt (CR-083 D9)");
			return drawn;
		} catch (RuntimeException | OutOfMemoryError e) {
			// out of memory too: the drawing is let go and the text box stays text, as a picture's adjustments are (CR-084)
			log.warn("render.wordart.content: WordArt couldn't be drawn, left as text: " + e, e);
			return null;
		}
	}

	/**
	 * The WordArt drawn as the container's first child, as {@link #addDrawing} adds a shape's, its text as the
	 * picture's alternative text for a tagged PDF (the SVG's own text, real or invisible, isn't tagged).
	 */
	static void addWordArt(Document doc, Element container, org.docx4j.chart.render.api.WordArtRenderer.Drawn drawn) {
		Rectangle2D.Double b = drawn.getBounds();
		Element abs = doc.createElementNS(XSL_FO, "fo:block-container");
		abs.setAttribute("absolute-position", "absolute");
		abs.setAttribute("top", pt(b.y));
		abs.setAttribute("left", pt(b.x));
		abs.setAttribute("width", pt(b.width));
		abs.setAttribute("height", pt(b.height));
		abs.setAttribute("overflow", "visible");
		abs.setAttribute("start-indent", "0pt");
		abs.setAttribute("end-indent", "0pt");
		Element block = doc.createElementNS(XSL_FO, "fo:block");
		block.setAttribute("font-size", "0pt");
		block.setAttribute("line-height", "0pt");
		block.setAttribute("start-indent", "0pt");
		block.setAttribute("end-indent", "0pt");
		Element ifo = doc.createElementNS(XSL_FO, "fo:instream-foreign-object");
		ifo.setAttribute("content-width", pt(b.width));
		ifo.setAttribute("content-height", pt(b.height));
		ifo.setAttribute("scaling", "non-uniform");
		if (drawn.getText() != null && !drawn.getText().isEmpty()) {
			ifo.setAttributeNS("http://xmlgraphics.apache.org/fop/extensions", "fox:alt-text", drawn.getText());
		}
		ifo.appendChild(doc.importNode(drawn.toSvg(FOConversionContext.svgGsubFeatures()).getDocumentElement(), true));
		block.appendChild(ifo);
		abs.appendChild(block);
		container.insertBefore(abs, container.getFirstChild());
	}

	// ------------------------------------------------------------------ VML WordArt (CR-083 phase 4)

	/**
	 * A {@code w:pict} or {@code w:object} holding VML WordArt (a {@code v:shape} whose text path is on, read with its
	 * shapetype: {@link org.docx4j.model.shapes.VmlShapes}), drawn: placed as a VML picture is
	 * ({@link FOTextBoxes#createVmlPictureContainer}: page, margin, centred, in a cell), the drawing at its bounds in a
	 * container of the unturned box, which Word places; one with no position in its line. In a header or footer its text
	 * isn't written again (D17).
	 *
	 * Any other VML shape, a preset element or a {@code v:shape}, that isn't a picture, a text box, a horizontal rule or a
	 * group, is drawn by {@link #vmlShape} (CR-086 phase 2); a horizontal rule by {@link #vmlRule} (phase 3); a group by
	 * {@link #vmlGroup} (phase 4), here without its text boxes' text.
	 *
	 * @param pict the w:pict or w:object, as JAXB
	 * @return the fragment, empty where Word draws nothing (its geometry has no text path); null where the shape isn't
	 *         VML WordArt or a shape drawn so, for the picture route to take
	 */
	static org.w3c.dom.DocumentFragment vmlWordArt(AbstractWmlConversionContext context, org.docx4j.wml.CTPictureBase pict) {
		if (pict == null || context == null || context.getWmlPackage() == null) return null;
		org.docx4j.vml.VmlShapeElements element = null;
		for (Object o : pict.getAnyAndAny()) {
			Object u = org.docx4j.XmlUtils.unwrap(o);
			if (u instanceof org.docx4j.vml.CTGroup) {
				// a group (CR-086 phase 4); its text boxes' text is the caller's (XsltFOFunctions.createVmlGroup)
				VmlGroupFo g = vmlGroup(context, (org.docx4j.vml.CTGroup) u);
				return g == null ? null : g.frag;
			}
			if (u instanceof org.docx4j.vml.VmlShapeElements && !(u instanceof org.docx4j.vml.CTShapetype)) {
				element = (org.docx4j.vml.VmlShapeElements) u;
				break;
			}
		}
		if (element == null) return null;
		Part part0 = context.getCurrentPart();
		// a horizontal rule (CR-086 D5, phase 3); one Word draws as a picture (v:imagedata) is the picture route's
		if (isVmlRule(element) && !hasImageData(element)) return vmlRule(context, element);
		if (!(element instanceof org.docx4j.vml.CTShape)) {
			return vmlShape(context, org.docx4j.model.shapes.VmlShapes.resolve(element, root(part0), context.getVmlShapetypes()));
		}
		org.docx4j.vml.CTShape shape = (org.docx4j.vml.CTShape) element;
		try {
			Part part = context.getCurrentPart();
			Object root = root(part);
			org.docx4j.model.shapes.VmlShapes.Resolved r = org.docx4j.model.shapes.VmlShapes.resolve(shape, root, context.getVmlShapetypes());
			if (!r.isTextPath()) return vmlShape(context, r);
			org.docx4j.model.shapes.WordArtText art = org.docx4j.model.shapes.VmlWordArt.of(r, context.getWmlPackage());
			if (art == null) return null;
			java.util.Map<String, String> props = FOTextBoxes.parseStyle(r.getStyle());
			double w = FOTextBoxes.pts(props.get("width"), 0), h = FOTextBoxes.pts(props.get("height"), 0);
			String flip = props.getOrDefault("flip", "").toLowerCase(Locale.ROOT);
			boolean hf = part instanceof org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart
					|| part instanceof org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
			ShapeOutlines geometry = org.docx4j.model.shapes.VmlGeometry.outlines(r.definition(), w, h);
			org.docx4j.chart.render.api.WordArtRenderer.Drawn drawn = org.docx4j.chart.render.api.WordArtRenderer.drawVml(art, geometry,
					org.docx4j.model.chart.ChartFonts.of(part), ThemeColors.of(context.getWmlPackage()), w, h,
					rotation(props.get("rotation")), flip.contains("x"), flip.contains("y"), !hf,
				props.get("mso-position-vertical"));
			Document doc = org.docx4j.XmlUtils.neww3cDomDocument();
			org.w3c.dom.DocumentFragment frag = doc.createDocumentFragment();
			if (drawn == null) return frag;
			for (String code : drawn.getProblems()) log.warn(code + ": VML WordArt (CR-083 D9)");
			if (drawn.isEmpty()) return frag; // Word draws nothing: no text path
			if (FOTextBoxes.isEnabled() && FOTextBoxes.isPositioned(props)) {
				org.docx4j.model.structure.PageDimensions pd = context.getSections().getCurrentSection().getPageDimensions();
				Element container = FOTextBoxes.createVmlPictureContainer(doc, props, wrapType(shape), pd);
				FOTextBoxes.stampCellPlacement(container, props, org.docx4j.openpackaging.parts.WordprocessingML
						.DocumentSettingsPart.getCompatibilityMode(context.getWmlPackage()) >= 15);
				addWordArt(doc, container, drawn);
				container.appendChild(doc.createElementNS(XSL_FO, "fo:block"));
				frag.appendChild(container);
			} else {
				// in its line, at its box
				Rectangle2D.Double b = drawn.getBounds();
				Element ifo = doc.createElementNS(XSL_FO, "fo:instream-foreign-object");
				ifo.setAttribute("content-width", pt(b.width));
				ifo.setAttribute("content-height", pt(b.height));
				ifo.setAttribute("scaling", "non-uniform");
				if (drawn.getText() != null && !drawn.getText().isEmpty()) {
					ifo.setAttributeNS("http://xmlgraphics.apache.org/fop/extensions", "fox:alt-text", drawn.getText());
				}
				ifo.appendChild(doc.importNode(drawn.toSvg(FOConversionContext.svgGsubFeatures()).getDocumentElement(), true));
				frag.appendChild(ifo);
			}
			return frag;
		} catch (RuntimeException | OutOfMemoryError e) {
			log.warn("render.wordart.content: VML WordArt couldn't be drawn: " + e, e);
			return null;
		}
	}

	// ------------------------------------------------------------------ a VML shape (CR-086 phase 2)

	/**
	 * Whether the VML shape is one {@link #vmlShape} draws: a preset element ({@code v:rect}, {@code v:roundrect},
	 * {@code v:oval}, {@code v:line}, {@code v:polyline}, {@code v:arc}, {@code v:curve}) or a {@code v:shape}, but not a
	 * picture ({@code v:imagedata}, {@code v:image}: the picture route), a text box ({@code v:textbox}: the text box
	 * route, its shape CR-086 phase 3's), a horizontal rule ({@code o:hr}: phase 3) nor WordArt.
	 */
	static boolean isVmlShape(org.docx4j.model.shapes.VmlShapes.Resolved r) {
		if (r == null) return false;
		switch (r.getKind()) {
		case IMAGE:
		case OTHER:
			return false;
		default:
		}
		if (r.isTextPath() || r.hasPicture() || r.has(org.docx4j.vml.CTTextbox.class)) return false;
		org.docx4j.vml.VmlShapeElements e = r.getElement();
		if (e instanceof org.docx4j.vml.VmlAllCoreAttributes) {
			org.docx4j.vml.officedrawing.STTrueFalse hr = ((org.docx4j.vml.VmlAllCoreAttributes) e).getHr();
			if (hr == org.docx4j.vml.officedrawing.STTrueFalse.T || hr == org.docx4j.vml.officedrawing.STTrueFalse.TRUE) return false;
		}
		return true;
	}

	/**
	 * A VML shape drawn (CR-086 phase 2): its geometry and paint as Word draws them
	 * ({@link ShapeRenderer#drawVml}), placed as a VML picture is ({@link FOTextBoxes#createVmlPictureContainer}: page,
	 * margin, centred, in a cell), the drawing at its bounds in the container of its box; one with no position in its
	 * line. A host control's shell ({@code o:spt} 201) with no picture isn't drawn (D10), and is reported. Its gaps are
	 * logged, a code each (D6), once a drawing.
	 *
	 * @return the fragment, empty where Word draws nothing; null where the shape isn't one drawn so ({@link #isVmlShape})
	 *         or can't be drawn
	 */
	static org.w3c.dom.DocumentFragment vmlShape(AbstractWmlConversionContext context, org.docx4j.model.shapes.VmlShapes.Resolved r) {
		if (!isVmlShape(r)) return null;
		try {
			Document doc = org.docx4j.XmlUtils.neww3cDomDocument();
			org.w3c.dom.DocumentFragment frag = doc.createDocumentFragment();
			String kind = r.getElement().getClass().getSimpleName();
			org.docx4j.vml.CTShapetype st = r.getShapetype();
			if (st != null && st.getSpt() != null && Math.round(st.getSpt()) == 201) {
				log.warn(org.docx4j.model.shapes.VmlPaint.NOT_DRAWN + ": a VML host control (o:spt 201) with no picture (CR-086 D10)");
				return frag;
			}
			java.util.Map<String, String> props = pixels(FOTextBoxes.parseStyle(r.getStyle()));
			double w = FOTextBoxes.pts(props.get("width"), 0), h = FOTextBoxes.pts(props.get("height"), 0);
			String flip = props.getOrDefault("flip", "").toLowerCase(Locale.ROOT);
			final Part host = context.getCurrentPart();
			ShapeRenderer.Drawn drawn = ShapeRenderer.drawVml(r, ThemeColors.of(context.getWmlPackage()), w, h, rotation(props.get("rotation")),
					flip.contains("x"), flip.contains("y"), relId -> picture(host, relId));
			for (String code : drawn.getProblems()) {
				String detail = code.equals(drawn.getOutlines().getProblem()) ? drawn.getOutlines().getDetail() : null;
				log.warn(code + ": a VML shape (" + kind + ")" + (detail == null ? "" : ", " + detail) + " (CR-086 D6)");
			}
			if (paintsNothing(drawn)) return frag; // Word draws nothing
			if (FOTextBoxes.isEnabled() && FOTextBoxes.isPositioned(props)) {
				org.docx4j.model.structure.PageDimensions pd = context.getSections().getCurrentSection().getPageDimensions();
				org.docx4j.vml.VmlShapeElements e = r.getElement();
				double dx = 0, dy = 0;
				if (!(w > 0) || !(h > 0)) {
					/* a box of no size (Word's v:line, v:polyline and v:curve: from and to in the page's points, no width or
					 * height): the container is the drawing's bounds, which the fixups place, and don't take for a box
					 * off the page */
					Rectangle2D.Double b = drawn.getBounds();
					props = new java.util.HashMap<String, String>(props);
					props.put("margin-left", FOTextBoxes.pt(FOTextBoxes.pts(props.get("margin-left"), 0) + b.x));
					props.put("margin-top", FOTextBoxes.pt(FOTextBoxes.pts(props.get("margin-top"), 0) + b.y));
					props.put("width", FOTextBoxes.pt(b.width));
					props.put("height", FOTextBoxes.pt(b.height));
					dx = -b.x;
					dy = -b.y;
				}
				Element container = FOTextBoxes.createVmlPictureContainer(doc, props,
						e instanceof org.docx4j.vml.CTShape ? wrapType((org.docx4j.vml.CTShape) e) : wrapType(e), pd);
				FOTextBoxes.stampCellPlacement(container, props, org.docx4j.openpackaging.parts.WordprocessingML
						.DocumentSettingsPart.getCompatibilityMode(context.getWmlPackage()) >= 15);
				addDrawing(doc, container, drawn, dx, dy);
				container.appendChild(doc.createElementNS(XSL_FO, "fo:block"));
				frag.appendChild(container);
			} else {
				// in its line, at its bounds
				Rectangle2D.Double b = drawn.getBounds();
				Element ifo = doc.createElementNS(XSL_FO, "fo:instream-foreign-object");
				ifo.setAttribute("content-width", pt(b.width));
				ifo.setAttribute("content-height", pt(b.height));
				ifo.setAttribute("scaling", "non-uniform");
				ifo.appendChild(doc.importNode(drawn.toSvg().getDocumentElement(), true));
				frag.appendChild(ifo);
			}
			return frag;
		} catch (RuntimeException | OutOfMemoryError e) {
			log.warn("render.shape.bad_geometry: a VML shape couldn't be drawn: " + e, e);
			return null;
		}
	}

	// ------------------------------------------------------------------ a text box's shape, a picture's frame, a rule (CR-086 phase 3)

	/** The VML element read with its shapetype (the part's, else Word's built-in), for the part being converted */
	static org.docx4j.model.shapes.VmlShapes.Resolved resolve(AbstractWmlConversionContext context, org.docx4j.vml.VmlShapeElements e) {
		if (e == null || context == null) return null;
		try {
			return org.docx4j.model.shapes.VmlShapes.resolve(e, root(context.getCurrentPart()), context.getVmlShapetypes());
		} catch (RuntimeException x) {
			log.warn("render.shape.bad_geometry: a VML shape couldn't be read: " + x, x);
			return null;
		}
	}

	/**
	 * A VML text box's insets with its element's text rectangle (CR-086 phase 3): Word lays the text out in the
	 * geometry's text rectangle ({@code textboxrect}: a {@code v:roundrect}'s 1 - cos 45 of its radius in, a
	 * {@code v:oval}'s inscribed square, a shapetype's own), taken of the box less the insets (the inset and half the
	 * stroke) at that box's size, and the insets outside it: vs16-12, a {@code v:roundrect} of arcsize .3, 144 by 72 pt,
	 * its text 5.52 pt further in than a rectangle's (its radius on the 127.6 by 62.8 pt inside, 18.84 pt, not the box's
	 * 21.6); vs16-13, a {@code v:oval} 144 by 100 pt, 18.72 pt; vs11-26, a shape's {@code textboxrect} from the middle,
	 * the text at 72.0 of 144 pt, not at 72 + the inset.
	 *
	 * @param in the insets with the stroke's half, l t r b
	 * @return the insets with the text rectangle's, or {@code in} where it is the box or there is no room
	 */
	static double[] vmlTextInsets(org.docx4j.model.shapes.VmlShapes.Resolved r, double[] in, double w, double h) {
		return org.docx4j.model.shapes.VmlTextBoxes.textInsets(r, in, w, h);
	}

	/**
	 * A VML text box's shape drawn under its text (CR-086 D4, phase 3), in place of the solid border FOP's defaults
	 * drew: its element's geometry ({@code v:rect}, {@code v:roundrect}'s corners, {@code v:oval}, a shapetype's path) and
	 * its paint (white and black 0.75 pt by default, a {@code v:fill}, a {@code v:stroke}'s dash, a shadow), as any VML
	 * shape is drawn ({@link ShapeRenderer#drawVml}; vs16-01 to -15), turned and flipped as its style says, its text
	 * level. Its gaps are logged, a code each (D6).
	 *
	 * <p>A text box whose text runs down it is turned inside its unturned container ({@link FOTextBoxes#turnedText}), so
	 * the drawing is in the box's own frame.</p>
	 *
	 * @param container the text box's container ({@link FOTextBoxes#createVmlContainer}), unturned, its drawing inserted
	 *        first
	 * @param props the shape's style
	 * @return whether a drawing was added
	 */
	static boolean addVmlTextBoxShape(AbstractWmlConversionContext context, Document doc, Element container,
			org.docx4j.model.shapes.VmlShapes.Resolved r, java.util.Map<String, String> props) {
		if (r == null || container == null || props == null) return false;
		try {
			double w = FOTextBoxes.pts(props.get("width"), 0), h = FOTextBoxes.pts(props.get("height"), 0);
			if (!(w > 0) || !(h > 0)) return false;
			String flip = props.getOrDefault("flip", "").toLowerCase(Locale.ROOT);
			final Part host = context.getCurrentPart();
			ShapeRenderer.Drawn drawn = ShapeRenderer.drawVml(r, ThemeColors.of(context.getWmlPackage()), w, h, rotation(props.get("rotation")),
					flip.contains("x"), flip.contains("y"), relId -> picture(host, relId));
			for (String code : drawn.getProblems()) {
				String detail = code.equals(drawn.getOutlines().getProblem()) ? drawn.getOutlines().getDetail() : null;
				log.warn(code + ": a VML text box's shape (" + r.getElement().getClass().getSimpleName() + ")"
						+ (detail == null ? "" : ", " + detail) + " (CR-086 D6)");
			}
			if (paintsNothing(drawn)) return false;
			addDrawing(doc, container, drawn, 0, 0);
			return true;
		} catch (RuntimeException | OutOfMemoryError e) {
			log.warn("render.shape.bad_geometry: a VML text box's shape couldn't be drawn: " + e, e);
			return false;
		}
	}

	/**
	 * A VML picture's frame (CR-086 phase 3), where its shape is stroked ({@link ShapeRenderer#drawVmlFrame}); null where
	 * it has none or it can't be drawn.
	 *
	 * @param pict the w:pict or w:object holding the picture
	 */
	static ShapeRenderer.Drawn vmlPictureFrame(AbstractWmlConversionContext context, org.docx4j.wml.CTPictureBase pict) {
		if (pict == null || context == null) return null;
		org.docx4j.vml.VmlShapeElements e = null;
		for (Object o : pict.getAnyAndAny()) {
			Object u = org.docx4j.XmlUtils.unwrap(o);
			if (u instanceof org.docx4j.vml.VmlShapeElements && !(u instanceof org.docx4j.vml.CTShapetype)) {
				e = (org.docx4j.vml.VmlShapeElements) u;
				break;
			}
		}
		if (!(e instanceof org.docx4j.vml.CTShape)) return null;
		org.docx4j.model.shapes.VmlShapes.Resolved r = resolve(context, e);
		if (r == null || !r.hasPicture() || !r.isStroked()) return null;
		try {
			java.util.Map<String, String> props = FOTextBoxes.parseStyle(r.getStyle());
			double w = FOTextBoxes.pts(props.get("width"), 0), h = FOTextBoxes.pts(props.get("height"), 0);
			if (!(w > 0) || !(h > 0)) return null;
			ShapeRenderer.Drawn drawn = ShapeRenderer.drawVmlFrame(r, ThemeColors.of(context.getWmlPackage()), w, h);
			for (String code : drawn.getProblems()) log.warn(code + ": a VML picture's frame (CR-086 D6)");
			return paintsNothing(drawn) ? null : drawn;
		} catch (RuntimeException | OutOfMemoryError x) {
			log.warn("render.shape.bad_geometry: a VML picture's frame couldn't be drawn: " + x, x);
			return null;
		}
	}

	/**
	 * The frame as an absolutely positioned block-container at its bounds in a container whose content rectangle is the
	 * picture's box, after the picture, so FOP paints it over the picture as Word does (vs16-17: the picture, then its
	 * stroke)
	 */
	static void appendFrame(Document doc, Element container, ShapeRenderer.Drawn frame) {
		addDrawing(doc, container, frame, 0, 0);
		Element abs = (Element) container.getFirstChild();
		container.removeChild(abs);
		container.appendChild(abs);
	}

	/**
	 * A picture's borders in its line as Word 2003 wrote them ({@code w10:bordertop}, {@code -left}, {@code -bottom},
	 * {@code -right}, coloured by {@code o:bordertopcolor} and the like), as the graphic's FO border: Word draws them
	 * outside the picture, taking their room in the line, the bottom one on the baseline (cr086-phase3b's vs44-01: the
	 * picture 2.88 pt right of an unbordered one's, the text after it 5.76 pt), each side alone (vs44-02); their width the
	 * {@code width}'s eighths of a point in whole pixels of 1/300 inch (24 drawn 2.88 pt, 8 drawn 0.96 pt: vs44-01, -03);
	 * their colour the side's, else ({@code this} or none) the shape's line colour, black by default (vs44-03). A
	 * positioned picture's Word draws none (vs44-04, -05; Word drops them on its save), nor a stroked picture's frame in
	 * its line (vs41). Only {@code single} is measured; {@code double}, {@code dot} and the dashes are FO's own.
	 */
	static void inlineBorders(AbstractWmlConversionContext context, org.docx4j.wml.CTPictureBase pict, Element graphic) {
		if (graphic == null || pict == null) return;
		org.docx4j.vml.CTShape shape = null;
		for (Object o : pict.getAnyAndAny()) {
			Object u = org.docx4j.XmlUtils.unwrap(o);
			if (u instanceof org.docx4j.vml.CTShape) {
				shape = (org.docx4j.vml.CTShape) u;
				break;
			}
		}
		if (shape == null) return;
		String line = org.docx4j.model.shapes.VmlColours.rgb(shape.getStrokecolor());
		for (jakarta.xml.bind.JAXBElement<?> j : shape.getEGShapeElements()) {
			if (!(j.getValue() instanceof org.docx4j.vml.wordprocessingDrawing.CTBorder)) continue;
			org.docx4j.vml.wordprocessingDrawing.CTBorder b = (org.docx4j.vml.wordprocessingDrawing.CTBorder) j.getValue();
			String side = j.getName().getLocalPart().replace("border", "");
			if (!("top".equals(side) || "left".equals(side) || "bottom".equals(side) || "right".equals(side))) continue;
			if (b.getType() == null || b.getType() == org.docx4j.vml.wordprocessingDrawing.STBorderType.NONE) continue;
			if (b.getWidth() == null || b.getWidth().signum() <= 0 || b.getWidth().bitLength() > 31) continue;
			double px = Math.max(1, Math.floor(b.getWidth().intValue() / 8.0 * 300 / 72 + 1e-9));
			String style;
			switch (b.getType()) {
				case DOUBLE: style = "double"; break;
				case DOT: style = "dotted"; break;
				case DASH: case DOT_DASH: case DASH_DOT_DOT: style = "dashed"; break;
				default: style = "solid";
			}
			String c = null;
			switch (side) {
				case "top": c = shape.getBordertopcolor(); break;
				case "left": c = shape.getBorderleftcolor(); break;
				case "bottom": c = shape.getBorderbottomcolor(); break;
				default: c = shape.getBorderrightcolor();
			}
			String rgb = c == null || "this".equalsIgnoreCase(c.trim()) ? null : org.docx4j.model.shapes.VmlColours.rgb(c);
			if (rgb == null) rgb = line == null ? "000000" : line;
			graphic.setAttribute("border-" + side + "-style", style);
			graphic.setAttribute("border-" + side + "-width", pt(px * 72 / 300));
			graphic.setAttribute("border-" + side + "-color", "#" + rgb);
		}
	}

	/**
	 * Whether the VML element is a horizontal rule ({@code o:hr="t"}: Word's Borders and Shading, Horizontal Line), which
	 * {@link #vmlRule} draws
	 */
	static boolean isVmlRule(org.docx4j.vml.VmlShapeElements e) {
		if (!(e instanceof org.docx4j.vml.VmlAllCoreAttributes)) return false;
		org.docx4j.vml.officedrawing.STTrueFalse hr = ((org.docx4j.vml.VmlAllCoreAttributes) e).getHr();
		return hr == org.docx4j.vml.officedrawing.STTrueFalse.T || hr == org.docx4j.vml.officedrawing.STTrueFalse.TRUE;
	}

	private static boolean hasImageData(org.docx4j.vml.VmlShapeElements e) {
		for (jakarta.xml.bind.JAXBElement<?> j : e.getEGShapeElements()) {
			if (j.getValue() instanceof org.docx4j.vml.CTImageData
					&& org.docx4j.model.shapes.VmlShapes.namesPicture((org.docx4j.vml.CTImageData) j.getValue())) return true;
		}
		return false;
	}

	private static boolean isTrue(org.docx4j.vml.officedrawing.STTrueFalse v) {
		return v == org.docx4j.vml.officedrawing.STTrueFalse.T || v == org.docx4j.vml.officedrawing.STTrueFalse.TRUE;
	}

	/**
	 * A VML horizontal rule drawn (CR-086 D5, phase 3), as Word lays it out (phase 0 findings section 3, vs17): a line
	 * of its own in its paragraph, of the paragraph's height, the rule on its baseline (vs17-01, -08, -10: the rule's
	 * foot at the same place at 1.5, 4 and 10 pt high, the line after unmoved), {@code o:hrpct} tenths of a percent of
	 * the column wide (absent, 100%; 0, no
	 * width; the style's {@code width} not read: vs17-07, -14), its style's {@code height} high, aligned by
	 * {@code o:hralign} (left, center, right; absent, left), drawn by {@link ShapeRenderer#drawVmlRule}. In a table cell
	 * the rule is still the column's width, aligned in the cell (vs17-13).
	 *
	 * @return the fragment; null where the element isn't a rule
	 */
	static org.w3c.dom.DocumentFragment vmlRule(AbstractWmlConversionContext context, org.docx4j.vml.VmlShapeElements e) {
		if (!isVmlRule(e)) return null;
		org.docx4j.model.shapes.VmlShapes.Resolved r = resolve(context, e);
		if (r == null) return null;
		try {
			org.docx4j.vml.VmlAllCoreAttributes a = (org.docx4j.vml.VmlAllCoreAttributes) e;
			java.util.Map<String, String> props = FOTextBoxes.parseStyle(a.getStyle());
			double h = FOTextBoxes.pts(props.get("height"), 0);
			double col = context.getSections().getCurrentSection().getPageDimensions().getWritableWidthTwips() / 20d;
			double pct = 1;
			if (a.getHrpct() != null) pct = Math.max(0, Math.min(1000, a.getHrpct())) / 1000d;
			double w = col * pct;
			Document doc = org.docx4j.XmlUtils.neww3cDomDocument();
			org.w3c.dom.DocumentFragment frag = doc.createDocumentFragment();
			if (!(h > 0)) return frag;
			boolean bevel = isTrue(a.getHrstd()) && !isTrue(a.getHrnoshade());
			// in Word's pixels; a rule of no width one of them (vs17-06)
			ShapeRenderer.Drawn drawn = ShapeRenderer.drawVmlRule(r, ThemeColors.of(context.getWmlPackage()), w, h, bevel);
			for (String code : drawn.getProblems()) log.warn(code + ": a VML horizontal rule (CR-086 D6)");
			Element block = doc.createElementNS(XSL_FO, "fo:block");
			String align = a.getHralign() == null ? "left" : a.getHralign().value();
			block.setAttribute("text-align", "center".equals(align) ? "center" : "right".equals(align) ? "end" : "start");
			block.setAttribute("text-align-last", "center".equals(align) ? "center" : "right".equals(align) ? "end" : "start");
			block.setAttribute("text-indent", "0pt");
			// its line, the paragraph's with its leading above the rule, and its foot the rule's, not its stroke's
			// (WordLayoutFixups.ruleLines)
			Rectangle2D.Double b = drawn.getBounds();
			double foot = Math.max(1, Math.round(h / 0.24)) * 0.24; // drawVmlRule's height, in Word's pixels
			if (FOTextBoxes.isEnabled()) block.setAttribute(WordLayoutFixups.HINT_RULE, pt(Math.max(0, b.getMaxY() - foot)));
			Element ifo = doc.createElementNS(XSL_FO, "fo:instream-foreign-object");
			ifo.setAttribute("content-width", pt(b.width));
			ifo.setAttribute("content-height", pt(b.height));
			ifo.setAttribute("scaling", "non-uniform");
			ifo.appendChild(doc.importNode(drawn.toSvg().getDocumentElement(), true));
			block.appendChild(ifo);
			frag.appendChild(block);
			return frag;
		} catch (RuntimeException | OutOfMemoryError x) {
			log.warn("render.shape.bad_geometry: a VML horizontal rule couldn't be drawn: " + x, x);
			return null;
		}
	}

	/** The style's lengths of the box */
	private static final String[] BOX ={ "width", "height", "margin-left", "margin-top", "left", "top" };

	/**
	 * The style with each of its box's bare lengths in points, read as pixels, as Word reads them (CR-086 phase 0's
	 * vs33-06: {@code width:144;height:72} drawn 108 by 54 pt; {@link org.docx4j.model.shapes.VmlShapes#length}), where
	 * {@link FOTextBoxes#pts} reads them as points
	 */
	static java.util.Map<String, String> pixels(java.util.Map<String, String> props) {
		java.util.Map<String, String> out = null;
		for (String k : BOX) {
			String v = props.get(k);
			if (v == null || !v.trim().matches("[+-]?(\\d+\\.?\\d*|\\.\\d+)")) continue;
			if (out == null) out = new java.util.HashMap<String, String>(props);
			out.put(k, FOTextBoxes.pt(org.docx4j.model.shapes.VmlShapes.length(v, 0)));
		}
		return out == null ? props : out;
	}

	/** A preset element's {@code w10:wrap} type, or "none" */
	private static String wrapType(org.docx4j.vml.VmlShapeElements e) {
		for (jakarta.xml.bind.JAXBElement<?> j : e.getEGShapeElements()) {
			if (j.getValue() instanceof org.docx4j.vml.wordprocessingDrawing.CTWrap) {
				org.docx4j.vml.wordprocessingDrawing.CTWrap wr = (org.docx4j.vml.wordprocessingDrawing.CTWrap) j.getValue();
				if (wr.getType() != null) return wr.getType().value();
			}
		}
		return "none";
	}

	private static Object root(Part part) {
		return part instanceof org.docx4j.openpackaging.parts.JaxbXmlPart
				? ((org.docx4j.openpackaging.parts.JaxbXmlPart<?>) part).getJaxbElement() : null;
	}

	/** A VML WordArt drawn at a size, turned and flipped so, or null where it can't be */
	private static org.docx4j.chart.render.api.WordArtRenderer.Drawn drawVml(AbstractWmlConversionContext context,
			org.docx4j.model.shapes.VmlShapes.Resolved r, double w, double h, double rotation, boolean flipH, boolean flipV,
			java.util.Map<String, String> props) {
		org.docx4j.model.shapes.WordArtText art = org.docx4j.model.shapes.VmlWordArt.of(r, context.getWmlPackage());
		if (art == null) return null;
		Part part = context.getCurrentPart();
		boolean hf = part instanceof org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart
				|| part instanceof org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
		ShapeOutlines geometry = org.docx4j.model.shapes.VmlGeometry.outlines(r.definition(), w, h);
		org.docx4j.chart.render.api.WordArtRenderer.Drawn drawn = org.docx4j.chart.render.api.WordArtRenderer.drawVml(art, geometry,
				org.docx4j.model.chart.ChartFonts.of(part), ThemeColors.of(context.getWmlPackage()), w, h,
				rotation, flipH, flipV, !hf, props.get("mso-position-vertical"));
		if (drawn != null) for (String code : drawn.getProblems()) log.warn(code + ": VML WordArt (CR-083 D9)");
		return drawn;
	}

	/** A VML group in the FO: its fragment, and its text boxes with the containers their text goes in */
	static final class VmlGroupFo {
		/** The group placed: positioned, or in its line; empty where nothing is drawn */
		final org.w3c.dom.DocumentFragment frag;
		/** Every text box with content in it, nested groups' too, in document order (the XSLT's {@code box}es) */
		final List<org.docx4j.vml.CTTextbox> boxes;
		/** Each one's container, or null where its shape has no room for it */
		final List<Element> texts;

		VmlGroupFo(org.w3c.dom.DocumentFragment frag, List<org.docx4j.vml.CTTextbox> boxes, List<Element> texts) {
			this.frag = frag;
			this.boxes = boxes;
			this.texts = texts;
		}
	}

	/** The first VML group a w:pict or w:object holds, or null */
	static org.docx4j.vml.CTGroup group(org.docx4j.wml.CTPictureBase pict) {
		if (pict == null) return null;
		for (Object o : pict.getAnyAndAny()) {
			Object u = org.docx4j.XmlUtils.unwrap(o);
			if (u instanceof org.docx4j.vml.CTGroup) return (org.docx4j.vml.CTGroup) u;
			if (u instanceof org.docx4j.vml.VmlShapeElements && !(u instanceof org.docx4j.vml.CTShapetype)) return null;
		}
		return null;
	}

	/** A VML element's text box with content, or null */
	static org.docx4j.vml.CTTextbox textBox(org.docx4j.vml.VmlShapeElements e) {
		return org.docx4j.model.shapes.VmlTextBoxes.textBox(e);
	}

	/**
	 * A VML group ({@code v:group}) drawn (CR-086 phase 4, D18): its shapes into one drawing in its frame
	 * ({@link ShapeRenderer#drawVmlGroup}: members mapped through {@code coordorigin} and {@code coordsize}, nested
	 * groups', the group's turn and flips composed with each member's), placed by its own style as a VML picture is
	 * ({@link FOTextBoxes#createVmlPictureContainer}: page, margin, centred, in a cell; one with no position in its
	 * line). Over the drawing, each WordArt in a container at its box, turned as the group turns it (CR-083 D18 drew it
	 * unturned), and each picture through the picture route at its box, unturned; then each text box's text in a
	 * container at its shape's box, set in by its insets, half its stroke and its element's text rectangle as a single
	 * text box's is (phase 3), level (vs18-11: the box drawn with its shape). Its gaps are logged, a code each (D6).
	 *
	 * @return null where it can't be drawn
	 */
	static VmlGroupFo vmlGroup(AbstractWmlConversionContext context, org.docx4j.vml.CTGroup group) {
		try {
			Part part = context.getCurrentPart();
			Object root = root(part);
			java.util.Map<String, String> gp = pixels(FOTextBoxes.parseStyle(group.getStyle()));
			double gw = FOTextBoxes.pts(gp.get("width"), 0), gh = FOTextBoxes.pts(gp.get("height"), 0);
			String flip = gp.getOrDefault("flip", "").toLowerCase(Locale.ROOT);
			final Part host = part;
			ShapeRenderer.Drawn drawn = ShapeRenderer.drawVmlGroup(group, root, context.getVmlShapetypes(),
					ThemeColors.of(context.getWmlPackage()), gw, gh, rotation(gp.get("rotation")), flip.contains("x"), flip.contains("y"),
					relId -> picture(host, relId));
			for (String code : drawn.getProblems()) log.warn(code + ": a VML group (CR-086 D6)");
			Document doc = org.docx4j.XmlUtils.neww3cDomDocument();
			org.w3c.dom.DocumentFragment frag = doc.createDocumentFragment();
			List<org.docx4j.vml.CTTextbox> boxes = new ArrayList<org.docx4j.vml.CTTextbox>();
			List<Element> texts = new ArrayList<Element>();
			if (!(gw > 0) || !(gh > 0)) {
				for (ShapeRenderer.Placed p : drawn.getChildren()) {
					org.docx4j.vml.CTTextbox t = textBox((org.docx4j.vml.VmlShapeElements) p.getChild());
					if (t != null) {
						boxes.add(t);
						texts.add(null);
					}
				}
				return new VmlGroupFo(frag, boxes, texts);
			}
			boolean positioned = FOTextBoxes.isEnabled() && FOTextBoxes.isPositioned(gp);
			/* in a header or footer, not wrapped: a wrapped container reserves its height in its flow, and in a footer that
			 * is the footer's extent, the body's foot moved up by the group (a load-survey document's footer group, 81.65 pt
			 * wrapped through: 16 pages where Word has 10) */
			boolean hf = part instanceof org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart
					|| part instanceof org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
			Element container = positioned ? FOTextBoxes.createVmlPictureContainer(doc, gp, hf ? "none" : groupWrapType(group),
					context.getSections().getCurrentSection().getPageDimensions())
					: FOTextBoxes.createContainer(doc, "inline", gw, gh, 0, "p:0", 0, 0, new double[] { 0, 0, 0, 0 });
			/* What its wrap is all the same: where the renderer can keep the body clear of a header's or footer's shape
			 * without the region taking its height, the fixups do (WordLayoutFixups.regionPlace; CR-086 phase 4b) */
			if (positioned && hf && !"none".equals(groupWrapType(group))) {
				container.setAttribute(WordLayoutFixups.HINT_ANCHOR_REGION_WRAP,
						"topAndBottom".equals(groupWrapType(group)) ? "topAndBottom" : "square");
				container.setAttribute(org.docx4j.model.images.WordXmlPictureE20.HINT_ANCHOR_DIST,
						FOTextBoxes.fmt(FOTextBoxes.pts(gp.get("mso-wrap-distance-left"), 9)) + " "
						+ FOTextBoxes.fmt(FOTextBoxes.pts(gp.get("mso-wrap-distance-right"), 9)) + " "
						+ FOTextBoxes.fmt(FOTextBoxes.pts(gp.get("mso-wrap-distance-top"), 0)) + " "
						+ FOTextBoxes.fmt(FOTextBoxes.pts(gp.get("mso-wrap-distance-bottom"), 0)));
			}
			if (positioned) {
				FOTextBoxes.stampCellPlacement(container, gp, org.docx4j.openpackaging.parts.WordprocessingML
						.DocumentSettingsPart.getCompatibilityMode(context.getWmlPackage()) >= 15);
			}
			boolean more = false; // anything over the drawing
			for (ShapeRenderer.Placed m : drawn.getChildren()) {
				org.docx4j.vml.VmlShapeElements e = (org.docx4j.vml.VmlShapeElements) m.getChild();
				Rectangle2D.Double box = m.getBox();
				org.docx4j.vml.CTTextbox t = textBox(e);
				org.docx4j.model.shapes.VmlShapes.Resolved r = m.getOutlines() == null || t != null ? resolve(context, e) : null;
				if (m.getOutlines() == null && r != null && (r.isTextPath() || r.hasPicture())) {
					Element at = doc.createElementNS(XSL_FO, "fo:block-container");
					at.setAttribute("absolute-position", "absolute");
					at.setAttribute("left", pt(box.x));
					at.setAttribute("top", pt(box.y));
					at.setAttribute("width", pt(box.width));
					at.setAttribute("height", pt(box.height));
					at.setAttribute("overflow", "visible");
					if (r.isTextPath()) {
						org.docx4j.chart.render.api.WordArtRenderer.Drawn art = drawVml(context, r, box.width, box.height, m.getRotation(),
								m.isFlipH(), m.isFlipV(), FOTextBoxes.parseStyle(r.getStyle()));
						if (art == null || art.isEmpty()) continue;
						addWordArt(doc, at, art);
						at.appendChild(doc.createElementNS(XSL_FO, "fo:block"));
					} else if (e instanceof org.docx4j.vml.CTShape) {
						// a picture: through the picture route, at its box (unturned: the route draws a picture so)
						org.docx4j.vml.CTShape pic = org.docx4j.XmlUtils.deepCopy((org.docx4j.vml.CTShape) e);
						pic.setStyle("width:" + FOTextBoxes.fmt(box.width) + "pt;height:" + FOTextBoxes.fmt(box.height) + "pt");
						org.docx4j.wml.Pict tmp = new org.docx4j.wml.Pict();
						tmp.getAnyAndAny().add(new org.docx4j.vml.ObjectFactory().createShape(pic));
						org.w3c.dom.DocumentFragment f = org.docx4j.model.images.WordXmlPictureE10.createXslFoImgE10(context, tmp);
						if (f == null) continue;
						Element block = doc.createElementNS(XSL_FO, "fo:block");
						block.setAttribute("font-size", "0.1pt");
						block.setAttribute("line-height", "0pt");
						for (org.w3c.dom.Node n = f.getFirstChild(); n != null; n = n.getNextSibling()) {
							org.w3c.dom.Node copy = doc.importNode(n, true);
							if (copy instanceof Element) {
								((Element) copy).setAttribute("content-width", pt(box.width));
								((Element) copy).setAttribute("content-height", pt(box.height));
							}
							block.appendChild(copy);
						}
						at.appendChild(block);
					} else {
						continue;
					}
					container.appendChild(at);
					more = true;
				}
				if (t != null) {
					boxes.add(t);
					Element text = null;
					if (box.width > 0 && box.height > 0) {
						// as a single text box's (FOPictWriterAbstract.textBoxNode): its inset, half its stroke, its text rectangle
						double[] in = FOTextBoxes.withStroke(FOTextBoxes.inset(t.getInset()), FOTextBoxes.vmlStrokePt(e));
						in = vmlTextInsets(r, in == null ? FOTextBoxes.defaultInset() : in, box.width, box.height);
						text = FOTextBoxes.createContainer(doc, "inline", box.width, box.height, 0, "p:0", 0, 0, in);
						text.setAttribute("absolute-position", "absolute");
						text.setAttribute("left", pt(box.x));
						text.setAttribute("top", pt(box.y + WordLayoutFixups.lengthPt(text.getAttribute("padding-top"))));
						container.appendChild(text);
						more = true;
					}
					texts.add(text);
				}
			}
			if (paintsNothing(drawn) && !more) return new VmlGroupFo(frag, boxes, texts); // Word draws nothing
			if (!positioned && !more) {
				// in its line, at its bounds
				Rectangle2D.Double b = drawn.getBounds();
				Element ifo = doc.createElementNS(XSL_FO, "fo:instream-foreign-object");
				ifo.setAttribute("content-width", pt(b.width));
				ifo.setAttribute("content-height", pt(b.height));
				ifo.setAttribute("scaling", "non-uniform");
				ifo.appendChild(doc.importNode(drawn.toSvg().getDocumentElement(), true));
				frag.appendChild(ifo);
				return new VmlGroupFo(frag, boxes, texts);
			}
			if (!paintsNothing(drawn)) addDrawing(doc, container, drawn);
			container.appendChild(doc.createElementNS(XSL_FO, "fo:block"));
			frag.appendChild(positioned ? container : inLine(doc, container, gw, gh));
			return new VmlGroupFo(frag, boxes, texts);
		} catch (RuntimeException | OutOfMemoryError e) {
			log.warn("render.shape.bad_geometry: a VML group couldn't be drawn: " + e, e);
			return null;
		}
	}

	/** The group's own {@code w10:wrap} type, or "none" */
	private static String groupWrapType(org.docx4j.vml.CTGroup g) {
		for (jakarta.xml.bind.JAXBElement<?> j : g.getPathOrFormulasOrHandles()) {
			if (j.getValue() instanceof org.docx4j.vml.wordprocessingDrawing.CTWrap) {
				org.docx4j.vml.wordprocessingDrawing.CTWrap wr = (org.docx4j.vml.wordprocessingDrawing.CTWrap) j.getValue();
				if (wr.getType() != null) return wr.getType().value();
			}
		}
		return "none";
	}

	/**
	 * A container of w by h in its line: an fo:inline-container of its size holding it, absolutely positioned at its
	 * top left, as an inline DrawingML group is ({@link XsltFOFunctions#placeInline})
	 */
	private static Element inLine(Document doc, Element container, double w, double h) {
		Element holder = doc.createElementNS(XSL_FO, "fo:inline-container");
		holder.setAttribute("width", pt(w));
		holder.setAttribute("height", pt(h));
		holder.setAttribute("alignment-adjust", "after-edge");
		holder.setAttribute("overflow", "visible");
		Element box = doc.createElementNS(XSL_FO, "fo:block-container");
		box.setAttribute("width", pt(w));
		box.setAttribute("height", pt(h));
		box.setAttribute("start-indent", "0pt");
		box.setAttribute("end-indent", "0pt");
		box.setAttribute("overflow", "visible");
		container.setAttribute("absolute-position", "absolute");
		container.setAttribute("left", "0pt");
		container.setAttribute("top", "0pt");
		box.appendChild(container);
		holder.appendChild(box);
		return holder;
	}

	/** A VML style's {@code rotation}: degrees clockwise, or fd ({@code 20643840fd}) */
	static double rotation(String v) {
		if (v == null || v.trim().isEmpty()) return 0;
		String t = v.trim().toLowerCase(Locale.ROOT);
		try {
			if (t.endsWith("fd")) return Double.parseDouble(t.substring(0, t.length() - 2)) / 65536;
			return Double.parseDouble(t);
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** The shape's {@code w10:wrap} type, or "none" */
	private static String wrapType(org.docx4j.vml.CTShape shape) {
		for (jakarta.xml.bind.JAXBElement<?> j : shape.getPathOrFormulasOrHandles()) {
			if (j.getValue() instanceof org.docx4j.vml.wordprocessingDrawing.CTWrap) {
				org.docx4j.vml.wordprocessingDrawing.CTWrap wr = (org.docx4j.vml.wordprocessingDrawing.CTWrap) j.getValue();
				if (wr.getType() != null) return wr.getType().value();
			}
		}
		return "none";
	}

	/** A picture fill's picture, by its relationship from the part being converted; null where it isn't one ImageIO reads */
	private static BufferedImage picture(Part host, String relId) {
		try {
			if (host == null || host.getRelationshipsPart() == null) return null;
			Part p = host.getRelationshipsPart().getPart(relId);
			if (!(p instanceof BinaryPart)) return null;
			java.nio.ByteBuffer b = ((BinaryPart) p).getBuffer();
			byte[] bytes = new byte[b.remaining()];
			b.duplicate().get(bytes);
			return javax.imageio.ImageIO.read(new ByteArrayInputStream(bytes));
		} catch (Exception e) {
			log.debug("A picture fill's picture couldn't be read: " + e);
			return null;
		}
	}

	/**
	 * The text's insets with the geometry's text rectangle added, as Word lays out a shape's text in it: each edge's
	 * distance in from the box. A shape whose a:xfrm is omitted has no text rectangle ([MS-OI29500] 2.1.1315), its
	 * text in the box.
	 *
	 * @param insets the bodyPr's, or null for Word's defaults
	 */
	static double[] textInsets(double[] insets, ShapeRenderer.Drawn drawn, CTWordprocessingShape wsp, double w, double h) {
		return drawn == null ? insets : textInsets(insets, drawn.getOutlines(), wsp, w, h);
	}

	/** As {@link #textInsets(double[], ShapeRenderer.Drawn, CTWordprocessingShape, double, double)}, from the geometry */
	static double[] textInsets(double[] insets, ShapeOutlines outlines, CTWordprocessingShape wsp, double w, double h) {
		return org.docx4j.model.shapes.ShapeText.textInsets(insets, outlines, wsp, w, h);
	}

	/**
	 * The text where the shape's bodyPr anchors it in the text rectangle ({@code anchor}: t, ctr, b), as the
	 * container's display-align. {@code just} and {@code dist} are read as top. Without it docx4j set every shape's text
	 * at its top, where Word sets an inserted shape's, whose anchor is ctr, in its middle.
	 */
	static void anchorText(Element container, CTWordprocessingShape wsp) {
		if (wsp == null || wsp.getBodyPr() == null || wsp.getBodyPr().getAnchor() == null) return;
		switch (wsp.getBodyPr().getAnchor().value()) {
			case "ctr": container.setAttribute("display-align", "center"); break;
			case "b": container.setAttribute("display-align", "after"); break;
			default: container.setAttribute("display-align", "before");
		}
	}

	/**
	 * The drawing as the container's first child, under its text: an absolutely positioned block-container at the
	 * drawing's bounds, measured from the container's content rectangle, which starts below its padding-top. FOP
	 * paints it before the text that follows it.
	 */
	static void addDrawing(Document doc, Element container, ShapeRenderer.Drawn drawn) {
		addDrawing(doc, container, drawn, 0, 0);
	}

	/**
	 * Whether a drawing paints nothing: no item, or bounds of no area (a v:line of no length with flat caps: its SVG of no
	 * width, which FOP scales by NaN, leaving the page unreadable; CR-086 phase 4, seen once a group's text box's own
	 * w:pict was converted)
	 */
	static boolean paintsNothing(ShapeRenderer.Drawn drawn) {
		if (drawn == null || drawn.isEmpty()) return true;
		Rectangle2D.Double b = drawn.getBounds();
		return !(b.width > 0 && b.height > 0);
	}

	/** As {@link #addDrawing(Document, Element, ShapeRenderer.Drawn)}, the drawing moved by (dx, dy) in the container */
	static void addDrawing(Document doc, Element container, ShapeRenderer.Drawn drawn, double dx, double dy) {
		if (paintsNothing(drawn)) return;
		Rectangle2D.Double b = drawn.getBounds();
		double paddingTop = WordLayoutFixups.lengthPt(container.getAttribute("padding-top"));
		Element abs = doc.createElementNS(XSL_FO, "fo:block-container");
		abs.setAttribute("absolute-position", "absolute");
		abs.setAttribute("top", pt(b.y + dy - paddingTop));
		abs.setAttribute("left", pt(b.x + dx));
		abs.setAttribute("width", pt(b.width));
		abs.setAttribute("height", pt(b.height));
		abs.setAttribute("overflow", "visible");
		abs.setAttribute("start-indent", "0pt");
		abs.setAttribute("end-indent", "0pt");
		Element block = doc.createElementNS(XSL_FO, "fo:block");
		block.setAttribute("font-size", "0pt");
		block.setAttribute("line-height", "0pt");
		block.setAttribute("start-indent", "0pt");
		block.setAttribute("end-indent", "0pt");
		Element ifo = doc.createElementNS(XSL_FO, "fo:instream-foreign-object");
		ifo.setAttribute("content-width", pt(b.width));
		ifo.setAttribute("content-height", pt(b.height));
		ifo.setAttribute("scaling", "non-uniform");
		ifo.appendChild(doc.importNode(drawn.toSvg().getDocumentElement(), true));
		block.appendChild(ifo);
		abs.appendChild(block);
		container.insertBefore(abs, container.getFirstChild());
	}

	// ------------------------------------------------------------------ groups and canvases (CR-080 phase 3)

	/** The group (wpg:wgp) or canvas (wpc:wpc) a drawing's graphicData holds, or null */
	static Object group(org.docx4j.dml.GraphicData gd) {
		if (gd == null) return null;
		for (Object o : gd.getAny()) {
			Object v = o instanceof jakarta.xml.bind.JAXBElement ? ((jakarta.xml.bind.JAXBElement<?>) o).getValue() : o;
			if (v instanceof CTWordprocessingGroup || v instanceof CTWordprocessingCanvas) return v;
		}
		return null;
	}

	/** The group or canvas drawn at its extent; null where it can't be. Its gaps are logged, a code each. */
	static ShapeRenderer.Drawn drawGroup(AbstractWmlConversionContext context, Object group, long cx, long cy) {
		if (group == null || cx <= 0 && cy <= 0) return null;
		try {
			ThemeColors theme = ThemeColors.of(context.getWmlPackage());
			final Part host = context.getCurrentPart();
			ShapeRenderer.Drawn drawn = group instanceof CTWordprocessingGroup
					? ShapeRenderer.drawGroup((CTWordprocessingGroup) group, theme, cx, cy, relId -> picture(host, relId))
					: ShapeRenderer.drawCanvas((CTWordprocessingCanvas) group, theme, cx, cy, relId -> picture(host, relId));
			for (String code : drawn.getProblems()) {
				log.warn(code + ": a DrawingML " + (group instanceof CTWordprocessingGroup ? "group" : "canvas") + " (CR-080 D9)");
			}
			return drawn;
		} catch (RuntimeException e) {
			log.warn("render.shape.bad_geometry: a DrawingML group or canvas couldn't be drawn: " + e, e);
			return null;
		}
	}

	// ------------------------------------------------------------------ SmartArt (CR-082 phase 1)

	/**
	 * A SmartArt diagram not drawn, as Word would draw it, for want of a layout engine: one with no cache, or a cache its
	 * data names and the package doesn't hold (CR-082 D9; phase 4 lays it out)
	 */
	static final String SMARTART_NO_ENGINE = "render.smartart.no_engine";

	/** A SmartArt diagram whose data part isn't there, or whose cache can't be read: a broken package, not drawn */
	static final String SMARTART_BROKEN = "render.smartart.broken";

	/**
	 * The SmartArt diagram drawn from its drawing cache at its extent ({@link ShapeRenderer#drawDiagram}), its text
	 * included (phase 2), its pictures through the drawing part's relationships. One with no cache is its data model's
	 * text as a list ({@link ShapeRenderer#drawDiagramList}, D1), reported ({@link #SMARTART_NO_ENGINE}); null where its
	 * package is broken ({@link #SMARTART_BROKEN}) or it can't be drawn. Its gaps are logged, a code each.
	 */
	static ShapeRenderer.Drawn drawDiagram(AbstractWmlConversionContext context, org.docx4j.model.diagram.DiagramRef ref, long cx, long cy) {
		if (ref == null || cx <= 0 && cy <= 0) return null;
		org.docx4j.dml.diagram2008.CTDrawing drawing = ref.getDrawing();
		if (drawing == null) {
			String missing = ref.getMissing();
			if (org.docx4j.model.diagram.DiagramRef.NO_CACHE.equals(missing) || org.docx4j.model.diagram.DiagramRef.CACHE_MISSING.equals(missing)) {
				// D1: its data model's text, as a list in its extent, until a layout engine draws it (phase 4); reported
				// once, with what became of it
				ShapeRenderer.Drawn list = null;
				RuntimeException failed = null;
				try {
					org.docx4j.dml.diagram.CTDataModel data = ref.getDataPart() == null ? null : ref.getDataPart().getJaxbElement();
					if (data != null) {
						list = ShapeRenderer.drawDiagramList(data, org.docx4j.model.chart.ChartFonts.of(context.getCurrentPart()),
								ThemeColors.of(context.getWmlPackage()), cx, cy);
					}
				} catch (RuntimeException e) {
					failed = e;
				}
				String what = failed != null ? "its extent left empty, its text not drawn as a list: " + failed
						: list == null || list.isEmpty() ? "its extent left empty (no text)" : "its text drawn as a list in its extent";
				if (failed != null) log.warn(SMARTART_NO_ENGINE + ": a SmartArt diagram with no drawing cache (" + missing + "), " + what + " (CR-082 D1, D9)", failed);
				else log.warn(SMARTART_NO_ENGINE + ": a SmartArt diagram with no drawing cache (" + missing + "), " + what + " (CR-082 D1, D9)");
				if (list != null) for (String code : list.getProblems()) log.warn(code + ": a SmartArt diagram's list (CR-082 D9)");
				return list;
			} else {
				log.warn(SMARTART_BROKEN + ": a SmartArt diagram " + (missing == null ? "whose drawing cache can't be read" : "whose data part isn't there ("
						+ missing + ")") + ", its extent left empty (CR-082 D9)");
			}
			return null;
		}
		try {
			final Part cache = ref.getDrawingPart();
			ShapeRenderer.Drawn drawn = ShapeRenderer.drawDiagram(drawing, org.docx4j.model.chart.ChartFonts.of(context.getCurrentPart()),
					ThemeColors.of(context.getWmlPackage()), cx, cy,
					relId -> picture(cache, relId));
			for (String code : drawn.getProblems()) log.warn(code + ": a SmartArt diagram (CR-082 D9)");
			return drawn;
		} catch (RuntimeException e) {
			log.warn("render.shape.bad_geometry: a SmartArt diagram couldn't be drawn: " + e, e);
			return null;
		}
	}

	/**
	 * The shapes in a group or canvas with a text box (wps:txbx/w:txbxContent), nested groups' included, in document
	 * order: the order the XSLT pathway converts their text in
	 */
	static List<CTWordprocessingShape> textBoxes(Object group) {
		if (!(group instanceof CTWordprocessingGroup || group instanceof CTWordprocessingCanvas)) return new ArrayList<CTWordprocessingShape>();
		return org.docx4j.model.shapes.ShapeText.textBoxes(group);
	}

	/**
	 * A group's or canvas's shape's text: a container at the shape's box in the group's container (which has no
	 * padding), absolutely positioned, set in by its text rectangle and its insets, anchored as its bodyPr says. A
	 * turned shape's text stays level, as a single shape's does (phase 2).
	 *
	 * @param insets the shape's bodyPr insets with its line's half, or null for Word's defaults
	 */
	static Element childText(Document doc, ShapeRenderer.Placed placed, CTWordprocessingShape wsp, double[] insets) {
		Rectangle2D.Double b = placed.getBox();
		double[] in = textInsets(insets, placed.getOutlines(), wsp, b.width, b.height);
		Element container = FOTextBoxes.createContainer(doc, "inline", b.width, b.height, 0, "p:0", 0, 0, in);
		container.setAttribute("absolute-position", "absolute");
		container.setAttribute("left", pt(b.x));
		double paddingTop = WordLayoutFixups.lengthPt(container.getAttribute("padding-top"));
		container.setAttribute("top", pt(b.y + paddingTop));
		anchorText(container, wsp);
		return container;
	}

	private static String pt(double v) {
		String s = String.format(Locale.ROOT, "%.4f", v);
		while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) s = s.substring(0, s.length() - 1);
		return s + "pt";
	}
}
