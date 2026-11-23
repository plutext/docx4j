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
package org.docx4j.chart.render.api;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

import org.docx4j.chart.render.smartart.layout.AllowedLayouts;
import org.docx4j.chart.render.smartart.layout.SmartArtDrawing;
import org.docx4j.chart.render.smartart.layout.SmartArtLayout;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.docx4j.model.diagram.DiagramRef;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A SmartArt diagram drawn for an output, as each of docx4j's outputs draws it (CR-082): from its drawing cache where
 * it has one ({@link ShapeRenderer#drawDiagram}, its text included), unless the cache is stale (D4: a text of its data
 * isn't in it), when it is laid out afresh as below where the engine reproduces its layout, as Word lays every diagram
 * out at open, else drawn as it is and reported ({@link #STALE_CACHE}; {@link #CACHE_PROPERTY} {@code ignore} leaves its
 * extent empty); with no cache, laid out from its own layout definition by
 * the layout engine, where its layout is one the engine reproduces (phase 4, D1, D8), and drawn as that cache; else
 * its data model's text as a list in its extent ({@link ShapeRenderer#drawDiagramList}, D1), reported; else nothing,
 * reported. The PDF (both routes) and the HTML output (through {@code ShapeSvgDrawer}) call this, so that a diagram is
 * drawn, and its gaps reported, alike.
 *
 * @since 17.3.7 (CR-082 phase 3: from docx4j-export-fo's FOShapes, phases 1 and 2)
 */
public final class SmartArt {

	private static final Logger log = LoggerFactory.getLogger(SmartArt.class);

	/**
	 * A SmartArt diagram not drawn as Word would draw it, for want of a layout engine: one with no cache, or a cache its
	 * data names and the package doesn't hold, whose layout the engine doesn't reproduce (CR-082 D9; phase 4 lays out
	 * the rest), drawn as its text, a list
	 */
	public static final String NO_ENGINE = "render.smartart.no_engine";

	/**
	 * A SmartArt diagram with no cache laid out by the layout engine, as Word lays it out at open (CR-082 phase 4): not a
	 * gap, logged at info
	 */
	public static final String LAID_OUT = "render.smartart.laid_out";

	/**
	 * A SmartArt diagram whose drawing cache is stale (CR-082 D4: a text of its data model isn't in it, or a shape of it
	 * is no point of the data) and whose layout the engine doesn't reproduce: drawn as the cache it is, or with
	 * {@link #CACHE_PROPERTY} {@code ignore} its extent left empty, where Word lays it out afresh
	 */
	public static final String STALE_CACHE = "render.smartart.stale_cache";

	/**
	 * A SmartArt diagram whose data model has no node beside a cache that holds shapes: drawn as nothing, as Word draws
	 * it (CR-082 D4, phase 0's sa41); not a gap, logged at info
	 */
	public static final String NO_NODE = "render.smartart.no_node";

	/**
	 * {@code docx4j.convert.out.smartart.cache}: {@code ignore} leaves a stale cache's extent empty rather than drawing
	 * it (CR-082 D4); unset, it is drawn and reported
	 */
	public static final String CACHE_PROPERTY = "docx4j.convert.out.smartart.cache";

	private static final String IGNORE = "ignore";

	/** Why a diagram is drawn as having no cache: its cache holds no shape though its data has nodes */
	private static final String EMPTY_CACHE = "empty_cache";

	/** A SmartArt diagram whose data part isn't there, or whose cache can't be read: a broken package, not drawn */
	public static final String BROKEN = "render.smartart.broken";

	private SmartArt() {}

	/**
	 * The diagram drawn at its extent ({@link DiagramRef#getWidth()} by {@link DiagramRef#getHeight()}, EMU): from its
	 * drawing cache, its pictures through the drawing part's relationships, its fonts its host part's
	 * ({@link DiagramRef#getHost()}); a stale cache laid out afresh where its layout is listed, else drawn as it is
	 * ({@link #STALE_CACHE}); one with no cache (or one its data names and the package lacks, or one holding no shape)
	 * laid out where its layout is listed, else as its data model's text, a list, reported once ({@link #NO_ENGINE}),
	 * with what became of it. Null where it has no extent, a stale cache is ignored ({@link #CACHE_PROPERTY}), its
	 * package is broken ({@link #BROKEN}), or it can't be drawn ({@code render.shape.bad_geometry}). Its gaps are logged,
	 * a code each, at warn.
	 *
	 * @param output what it is drawn for, for the log ("PDF", "HTML"), or null
	 */
	public static ShapeRenderer.Drawn draw(DiagramRef ref, ThemeColors theme, String output) {
		if (ref == null || ref.getWidth() == null || ref.getHeight() == null) return null;
		long cx = ref.getWidth(), cy = ref.getHeight();
		if (cx <= 0 && cy <= 0) return null;
		Part host = ref.getHost();
		String in = output == null ? "" : " in " + output;
		org.docx4j.dml.diagram2008.CTDrawing drawing = ref.getDrawing();
		String missing = ref.getMissing();
		org.docx4j.dml.diagram.CTDataModel model = null;
		try {
			model = ref.getDataPart() == null ? null : ref.getDataPart().getJaxbElement();
		} catch (RuntimeException e) {
			log.debug("The data model couldn't be read", e);
		}
		// a cache holding no shape beside a data model with nodes is no cache (8 of the load survey's 9 stale diagrams)
		if (drawing != null && StaleCache.holdsNoShape(drawing) && StaleCache.hasNodes(model)) {
			drawing = null;
			missing = EMPTY_CACHE;
		}
		if (drawing == null) {
			if (DiagramRef.NO_CACHE.equals(missing) || DiagramRef.CACHE_MISSING.equals(missing) || EMPTY_CACHE.equals(missing)) {
				// D1: laid out by its layout definition where the engine reproduces its layout (phase 4)
				String notLaidOut;
				try {
					Object laid = layOut(ref, theme, host, cx, cy);
					if (laid instanceof ShapeRenderer.Drawn) {
						ShapeRenderer.Drawn drawn = (ShapeRenderer.Drawn) laid;
						log.info(LAID_OUT + ": a SmartArt diagram with no drawing cache (" + missing + ")" + in
								+ ", laid out from its layout definition (CR-082 phase 4)");
						for (String code : drawn.getProblems()) log.warn(code + ": a SmartArt diagram laid out" + in + " (CR-082 D9)");
						return drawn;
					}
					notLaidOut = laid == null ? "nothing drawn" : (String) laid;
				} catch (RuntimeException e) {
					log.debug("The layout engine failed", e);
					notLaidOut = "the layout engine failed: " + e;
				}
				// else its data model's text, as a list in its extent; reported once, with what became of it and why
				ShapeRenderer.Drawn list = null;
				RuntimeException failed = null;
				try {
					org.docx4j.dml.diagram.CTDataModel data = ref.getDataPart() == null ? null : ref.getDataPart().getJaxbElement();
					if (data != null) list = ShapeRenderer.drawDiagramList(data, ChartFonts.of(host), theme, cx, cy);
				} catch (RuntimeException e) {
					failed = e;
				}
				String what = failed != null ? "its extent left empty, its text not drawn as a list: " + failed
						: list == null || list.isEmpty() ? "its extent left empty (no text)" : "its text drawn as a list in its extent";
				String message = NO_ENGINE + ": a SmartArt diagram with no drawing cache (" + missing + ")" + in + ", " + what + "; not laid out: "
						+ notLaidOut + " (CR-082 D1, D9)";
				if (failed != null) log.warn(message, failed);
				else log.warn(message);
				if (list != null) for (String code : list.getProblems()) log.warn(code + ": a SmartArt diagram's list" + in + " (CR-082 D9)");
				return list;
			}
			log.warn(BROKEN + ": a SmartArt diagram " + (missing == null ? "whose drawing cache can't be read" : "whose data part isn't there ("
					+ missing + ")") + in + ", its extent left empty (CR-082 D9)");
			return null;
		}
		// D4: a stale cache (a data text it lacks) is laid out afresh where the engine reproduces its layout, as Word
		// lays every diagram out at open; else drawn as it is and reported, or with cache=ignore its extent left empty
		String stale = null;
		try {
			stale = StaleCache.check(model, drawing);
		} catch (RuntimeException e) {
			log.debug("The stale-cache check failed", e);
		}
		if (stale != null && !StaleCache.hasNodes(model)) {
			// a data model with no node: Word draws nothing, whatever the cache holds (phase 0's sa41)
			log.info(NO_NODE + ": a SmartArt diagram whose cache is stale (" + stale + ")" + in
					+ ", its data with no node drawn as nothing, as Word does (CR-082 D4)");
			return null;
		}
		if (stale != null) {
			String notLaidOut;
			try {
				Object laid = layOut(ref, theme, host, cx, cy);
				if (laid instanceof ShapeRenderer.Drawn) {
					ShapeRenderer.Drawn drawn = (ShapeRenderer.Drawn) laid;
					log.info(LAID_OUT + ": a SmartArt diagram whose cache is stale (" + stale + ")" + in
							+ ", laid out from its layout definition, as Word does at open (CR-082 D4)");
					for (String code : drawn.getProblems()) log.warn(code + ": a SmartArt diagram laid out" + in + " (CR-082 D9)");
					return drawn;
				}
				notLaidOut = laid == null ? "nothing drawn" : (String) laid;
			} catch (RuntimeException e) {
				log.debug("The layout engine failed", e);
				notLaidOut = "the layout engine failed: " + e;
			}
			String option = org.docx4j.Docx4jProperties.getProperty(CACHE_PROPERTY);
			if (option != null && IGNORE.equalsIgnoreCase(option.trim())) {
				log.warn(STALE_CACHE + ": a SmartArt diagram whose cache is stale (" + stale + ")" + in + ", its extent left empty ("
						+ CACHE_PROPERTY + "=" + IGNORE + "); not laid out: " + notLaidOut + " (CR-082 D4)");
				return null;
			}
			log.warn(STALE_CACHE + ": a SmartArt diagram whose cache is stale (" + stale + ")" + in
					+ ", drawn as it is, not as Word draws it; not laid out: " + notLaidOut + " (CR-082 D4, D9)");
		}
		try {
			final Part cache = ref.getDrawingPart();
			ShapeRenderer.Drawn drawn = ShapeRenderer.drawDiagram(drawing, ChartFonts.of(host), theme, cx, cy, relId -> picture(cache, relId));
			for (String code : drawn.getProblems()) log.warn(code + ": a SmartArt diagram" + in + " (CR-082 D9)");
			return drawn;
		} catch (RuntimeException e) {
			log.warn("render.shape.bad_geometry: a SmartArt diagram couldn't be drawn" + in + ": " + e, e);
			return null;
		}
	}

	/**
	 * A diagram with no cache laid out by the engine (CR-082 phase 4): its layout definition run on its data, the shapes
	 * painted from its quick style and colours ({@code SmartArtDrawing}), and drawn as a cache is. The drawing, or why
	 * the engine didn't lay it out (a String).
	 */
	private static Object layOut(DiagramRef ref, ThemeColors theme, Part host, long cx, long cy) {
		org.docx4j.dml.diagram.CTDataModel data = ref.getDataPart() == null ? null : ref.getDataPart().getJaxbElement();
		if (data == null) return "no data model";
		org.docx4j.openpackaging.parts.DrawingML.DiagramLayoutPart lp = ref.getLayoutPart();
		org.docx4j.dml.diagram.CTDiagramDefinition def = lp == null ? null : lp.getJaxbElement();
		if (def == null) return "no layout definition";
		if (!AllowedLayouts.allows(def.getUniqueId())) return "its layout (" + def.getUniqueId() + ") isn't one the engine reproduces";
		ChartFonts fonts = ChartFonts.of(host);
		SmartArtLayout.Result r = SmartArtLayout.layout(data, def, cx / 12700.0, cy / 12700.0, DiagramTextMeasure.of(fonts, theme));
		if (r.declined != null) return "the engine declined it (" + r.declined + ")";
		if (r.shapes.isEmpty()) return "the engine laid out no shapes";
		org.docx4j.openpackaging.parts.DrawingML.DiagramStylePart sp = ref.getStylePart();
		org.docx4j.openpackaging.parts.DrawingML.DiagramColorsPart cp = ref.getColorsPart();
		org.docx4j.dml.diagram2008.CTDrawing drawing = SmartArtDrawing.of(r, new SmartArtDrawing.Styles(sp == null ? null : sp.getJaxbElement(),
				cp == null ? null : cp.getJaxbElement(), theme));
		// no picture: a layout's picture placeholders draw as their shapes
		return ShapeRenderer.drawDiagram(drawing, fonts, theme, cx, cy, relId -> null);
	}

	/** A picture fill's picture, by a relationship of the drawing part; null where ImageIO can't read it */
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
}
