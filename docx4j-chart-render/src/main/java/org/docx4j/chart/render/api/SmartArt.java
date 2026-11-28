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
import org.docx4j.convert.out.ConversionReport;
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
	 * A SmartArt diagram whose data model has no node, beside a cache that holds shapes or none: drawn as nothing, as Word
	 * draws it (CR-082 D4, phase 0's sa41; phase 6 with no cache); not a gap, logged at info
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

	/** Why a diagram is drawn as having no cache: its cache part can't be read (CR-089 U7) */
	private static final String CACHE_UNREADABLE = "cache_unreadable";

	/** A SmartArt diagram whose data part isn't there, or whose cache can't be read: a broken package, not drawn */
	public static final String BROKEN = "render.smartart.broken";

	private SmartArt() {}

	/**
	 * The diagram drawn at its extent ({@link DiagramRef#getWidth()} by {@link DiagramRef#getHeight()}, EMU): from its
	 * drawing cache, its pictures through the drawing part's relationships, its fonts its host part's
	 * ({@link DiagramRef#getHost()}); a stale cache laid out afresh where its layout is listed, else drawn as it is
	 * ({@link #STALE_CACHE}); one with no cache (or one its data names and the package lacks, or one holding no shape)
	 * laid out where its layout is listed, else as its data model's text, a list, reported once ({@link #NO_ENGINE}),
	 * with what became of it. Null where it has no extent, its data model has no node ({@link #NO_NODE}), a stale cache is ignored ({@link #CACHE_PROPERTY}), its
	 * package is broken ({@link #BROKEN}), or it can't be drawn ({@code render.shape.bad_geometry}). Its gaps are logged,
	 * a code each, at warn.
	 *
	 * @param output what it is drawn for, for the log ("PDF", "HTML"), or null
	 */
	public static ShapeRenderer.Drawn draw(DiagramRef ref, ThemeColors theme, String output) {
		if (ref == null || ref.getWidth() == null || ref.getHeight() == null) return null;
		final long cx = ref.getWidth(), cy = ref.getHeight();
		if (cx <= 0 && cy <= 0) return null;
		Object drawn = draw(ref, theme, output == null ? "" : " in " + output,
				(drawing, fonts, pictures) -> ShapeRenderer.drawDiagram(drawing, fonts, theme, cx, cy, pictures), true);
		return drawn instanceof ShapeRenderer.Drawn ? (ShapeRenderer.Drawn) drawn : null;
	}

	/** What is drawn: a diagram's cache, or the engine's */
	private interface Painter {
		/** The drawing; null where nothing is drawn */
		ShapeRenderer.Drawn paint(org.docx4j.dml.diagram2008.CTDrawing drawing, ChartFonts fonts, ShapeRenderer.Pictures pictures);
	}

	/** A diagram drawn as nothing, as Word draws it: not a gap */
	private static final Object NOTHING = new Object();

	/**
	 * The SmartArt diagrams a group, a canvas or a locked canvas holds (a graphicFrame's {@code dgm:relIds}), resolved
	 * through the relationships of the part that holds the drawing, each drawn as {@link #draw} draws one placed by an
	 * anchor, at the frame's extent, and its gaps reported alike: from its cache; a stale cache, or none, laid out where
	 * its layout is listed. One that would be drawn as its text, a list, isn't drawn in a group, and is reported
	 * ({@link #NO_ENGINE}); so is a broken one ({@link #BROKEN}). For {@link ShapeRenderer#drawGroup},
	 * {@link ShapeRenderer#drawCanvas} and {@link ShapeRenderer#drawLockedCanvas}.
	 *
	 * @param host the part whose relationships hold the diagrams
	 * @param output what it is drawn for, for the log ("PDF", "HTML"), or null
	 * @since 17.3.7 (CR-082 phase 6)
	 */
	public static ShapeRenderer.Diagrams diagrams(Part host, ThemeColors theme, String output) {
		final String in = (output == null ? "" : " in " + output) + ", in a group";
		return (relIds, cx, cy, painter) -> {
			DiagramRef ref = DiagramRef.of(host, null, relIds, cx, cy);
			if (ref == null) return false;
			// the painter draws into the group's drawing; a stand-in, empty, says it was drawn
			final ShapeRenderer.Drawn drawnThere = ShapeRenderer.drawDiagram(null, null, theme, cx, cy, relId -> null);
			Object drawn = draw(ref, theme, in, (drawing, fonts, pictures) -> {
				painter.paint(drawing, fonts, pictures);
				return drawnThere;
			}, false);
			return drawn != null;
		};
	}

	/**
	 * The diagram drawn by the painter, as {@link #draw(DiagramRef, ThemeColors, String)} describes, its gaps logged: the
	 * painter's drawing, a list (where lists are drawn), {@link #NOTHING} where Word draws nothing; else null.
	 *
	 * @param lists whether a diagram not laid out is drawn as its text, a list; else it is reported, not drawn
	 */
	private static Object draw(DiagramRef ref, ThemeColors theme, String in, Painter painter, boolean lists) {
		long cx = ref.getWidth(), cy = ref.getHeight();
		Part host = ref.getHost();
		org.docx4j.dml.diagram2008.CTDrawing drawing = ref.getDrawing();
		String missing = ref.getMissing();
		org.docx4j.dml.diagram.CTDataModel model = null;
		try {
			model = ref.getDataPart() == null ? null : ref.getDataPart().getJaxbElement();
		} catch (RuntimeException e) {
			log.debug("The data model couldn't be read", e);
		}
		if (model == null && ref.getDataPart() != null) {
			// its data part named but unreadable (no entry in the package, or not well-formed): Word offers to repair
			// the document, and a good cache beside it doesn't help (round cr089-brk1, s01: Word couldn't save it)
			ConversionReport.warn(log, BROKEN, "a SmartArt diagram whose data part can't be read" + in
					+ ", its extent left empty (CR-082 D9; CR-089 U7)");
			return null;
		}
		// a cache holding no shape beside a data model with nodes is no cache (8 of the load survey's 9 stale diagrams)
		if (drawing != null && StaleCache.holdsNoShape(drawing) && StaleCache.hasNodes(model)) {
			drawing = null;
			missing = EMPTY_CACHE;
		}
		if (drawing == null && missing == null && model != null) {
			// a cache part named and there, but unreadable (not well-formed, or no entry in the package): Word lays the
			// diagram out from its data, silently, and its save writes the cache back as it was (round cr089-brk1, s03
			// and s04); so does docx4j, where its engine reproduces the layout.  Until 17.3.8, render.smartart.broken
			missing = CACHE_UNREADABLE;
		}
		if (drawing == null) {
			if ((DiagramRef.NO_CACHE.equals(missing) || DiagramRef.CACHE_MISSING.equals(missing) || CACHE_UNREADABLE.equals(missing))
					&& model != null && !StaleCache.hasNodes(model)) {
				// a data model with no node and no cache: Word draws nothing, and saves an empty cache (phase 6: the load
				// survey's s82 rounds, three org charts); not a gap
				log.info(NO_NODE + ": a SmartArt diagram with no drawing cache (" + missing + ")" + in
						+ ", its data with no node drawn as nothing, as Word does (CR-082 D4, phase 6)");
				return NOTHING;
			}
			if (DiagramRef.NO_CACHE.equals(missing) || DiagramRef.CACHE_MISSING.equals(missing) || EMPTY_CACHE.equals(missing)
					|| CACHE_UNREADABLE.equals(missing)) {
				// D1: laid out by its layout definition where the engine reproduces its layout (phase 4)
				String notLaidOut;
				try {
					Object laid = layOut(ref, theme, host, cx, cy, painter);
					if (laid instanceof ShapeRenderer.Drawn) {
						ShapeRenderer.Drawn drawn = (ShapeRenderer.Drawn) laid;
						log.info(LAID_OUT + ": a SmartArt diagram with no drawing cache (" + missing + ")" + in
								+ ", laid out from its layout definition (CR-082 phase 4)");
						for (String code : drawn.getProblems()) ConversionReport.warn(log, code, "a SmartArt diagram laid out" + in + " (CR-082 D9)");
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
					if (data != null && lists) list = ShapeRenderer.drawDiagramList(data, ChartFonts.of(host), theme, cx, cy);
				} catch (RuntimeException e) {
					failed = e;
				}
				String what = !lists ? "not drawn (a list isn't drawn in a group)"
						: failed != null ? "its extent left empty, its text not drawn as a list: " + failed
						: list == null || list.isEmpty() ? "its extent left empty (no text)" : "its text drawn as a list in its extent";
				String detail = "a SmartArt diagram with no drawing cache (" + missing + ")" + in + ", " + what + "; not laid out: "
						+ notLaidOut + " (CR-082 D1, D9)";
				if (failed != null) ConversionReport.warn(log, NO_ENGINE, detail, failed);
				else ConversionReport.warn(log, NO_ENGINE, detail);
				if (list != null) for (String code : list.getProblems()) ConversionReport.warn(log, code, "a SmartArt diagram's list" + in + " (CR-082 D9)");
				return list;
			}
			ConversionReport.warn(log, BROKEN, "a SmartArt diagram " + (missing == null ? "whose drawing cache can't be read" : "whose data part isn't there ("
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
			return NOTHING;
		}
		if (stale != null) {
			String notLaidOut;
			try {
				Object laid = layOut(ref, theme, host, cx, cy, painter);
				if (laid instanceof ShapeRenderer.Drawn) {
					ShapeRenderer.Drawn drawn = (ShapeRenderer.Drawn) laid;
					log.info(LAID_OUT + ": a SmartArt diagram whose cache is stale (" + stale + ")" + in
							+ ", laid out from its layout definition, as Word does at open (CR-082 D4)");
					for (String code : drawn.getProblems()) ConversionReport.warn(log, code, "a SmartArt diagram laid out" + in + " (CR-082 D9)");
					return drawn;
				}
				notLaidOut = laid == null ? "nothing drawn" : (String) laid;
			} catch (RuntimeException e) {
				log.debug("The layout engine failed", e);
				notLaidOut = "the layout engine failed: " + e;
			}
			String option = org.docx4j.Docx4jProperties.getProperty(CACHE_PROPERTY);
			if (option != null && IGNORE.equalsIgnoreCase(option.trim())) {
				ConversionReport.warnLeftOut(log, STALE_CACHE, "a SmartArt diagram whose cache is stale (" + stale + ")" + in + ", its extent left empty ("
						+ CACHE_PROPERTY + "=" + IGNORE + "); not laid out: " + notLaidOut + " (CR-082 D4)");
				return NOTHING;
			}
			ConversionReport.warn(log, STALE_CACHE, "a SmartArt diagram whose cache is stale (" + stale + ")" + in
					+ ", drawn as it is, not as Word draws it; not laid out: " + notLaidOut + " (CR-082 D4, D9)");
		}
		try {
			final Part cache = ref.getDrawingPart();
			// its text kerned as Word kerns a diagram's, by the face's legacy kern table where it has one (CR-082)
			ShapeRenderer.Drawn drawn = painter.paint(drawing, ChartFonts.of(host).withFontKernTables(), relId -> picture(cache, relId));
			if (drawn != null) for (String code : drawn.getProblems()) ConversionReport.warn(log, code, "a SmartArt diagram" + in + " (CR-082 D9)");
			return drawn;
		} catch (RuntimeException e) {
			ConversionReport.warnLeftOut(log, "render.shape.bad_geometry", "a SmartArt diagram couldn't be drawn" + in + ": " + e, e);
			return null;
		}
	}

	/**
	 * A diagram with no cache laid out by the engine (CR-082 phase 4): its layout definition run on its data, the shapes
	 * painted from its quick style and colours ({@code SmartArtDrawing}), and drawn as a cache is. The drawing, or why
	 * the engine didn't lay it out (a String).
	 */
	private static Object layOut(DiagramRef ref, ThemeColors theme, Part host, long cx, long cy, Painter painter) {
		org.docx4j.dml.diagram.CTDataModel data = ref.getDataPart() == null ? null : ref.getDataPart().getJaxbElement();
		if (data == null) return "no data model";
		org.docx4j.openpackaging.parts.DrawingML.DiagramLayoutPart lp = ref.getLayoutPart();
		org.docx4j.dml.diagram.CTDiagramDefinition def = lp == null ? null : lp.getJaxbElement();
		if (def == null) return "no layout definition";
		if (!AllowedLayouts.allows(def.getUniqueId(), data)) return notListed(def.getUniqueId(), data);
		ChartFonts fonts = ChartFonts.of(host).withFontKernTables();
		SmartArtLayout.Result r = SmartArtLayout.layout(data, def, cx / 12700.0, cy / 12700.0, DiagramTextMeasure.of(fonts, theme));
		if (r.declined != null) return "the engine declined it (" + r.declined + ")";
		if (r.shapes.isEmpty()) return "the engine laid out no shapes";
		org.docx4j.openpackaging.parts.DrawingML.DiagramStylePart sp = ref.getStylePart();
		org.docx4j.openpackaging.parts.DrawingML.DiagramColorsPart cp = ref.getColorsPart();
		org.docx4j.dml.diagram2008.CTDrawing drawing = SmartArtDrawing.of(r, new SmartArtDrawing.Styles(sp == null ? null : sp.getJaxbElement(),
				cp == null ? null : cp.getJaxbElement(), theme));
		// no picture: a layout's picture placeholders draw as their shapes
		return painter.paint(drawing, fonts, relId -> null);
	}

	/** Why a diagram on this layout isn't laid out: its layout not listed, or listed only for a diagram with no hand edit */
	private static String notListed(String uniqueId, org.docx4j.dml.diagram.CTDataModel data) {
		if (AllowedLayouts.onlyUnedited(uniqueId)) return "its layout (" + uniqueId + ") is one the engine reproduces only with no hand edit, and it has one ("
				+ AllowedLayouts.handEdit(data) + ")";
		return "its layout (" + uniqueId + ") isn't one the engine reproduces";
	}

	/**
	 * {@code smartart.cache.unlisted}: a drawing cache written for a diagram whose layout isn't one the engine is known
	 * to reproduce as Word does (phase 4's allow-list), or a hand-edited one whose layout is listed only for a diagram
	 * with no hand edit (phase 8 findings §9), on the caller's word (CR-082 phase 5); logged at info
	 */
	public static final String CACHE_UNLISTED = "smartart.cache.unlisted";

	private static final String DIAGRAM_EXT = "http://schemas.microsoft.com/office/drawing/2008/diagram";
	private static final String DIAGRAM_NS = "http://schemas.openxmlformats.org/drawingml/2006/diagram";

	/**
	 * What Word saves beside a diagram once it has laid it out, written for one docx4j made (CR-082 phase 5, D10): the
	 * diagram laid out by the engine ({@code SmartArtCache}), its presentation model written into its data part (its
	 * layout part's unnamed elements named as Word names them), and
	 * its drawing cache as a {@code DiagramDrawingPart} of its host, named by a {@code dsp:dataModelExt} in its data
	 * model, so that a reader that draws only the cache draws it too. Its text is fitted in its host's theme fonts.
	 * Prefer {@link org.docx4j.model.diagram.DiagramCache#write}, which needs no dependency on this module.
	 *
	 * @param anyLayout whether a layout not on the allow-list is written too, and a hand-edited diagram on a layout listed
	 *            only for one with no hand edit ({@link #CACHE_UNLISTED})
	 * @param replacePresentation whether presentation points its data model holds are replaced
	 * @return null where written, else why not
	 */
	public static String writeCache(DiagramRef ref, boolean anyLayout, boolean replacePresentation) {
		if (ref == null) return "no diagram";
		if (ref.getMissing() == null) return "it has a drawing cache already";
		if (!DiagramRef.NO_CACHE.equals(ref.getMissing())) return "its data part names no drawing cache it has (" + ref.getMissing() + ")";
		if (ref.getWidth() == null || ref.getHeight() == null || ref.getWidth() <= 0 || ref.getHeight() <= 0) return "it has no extent";
		org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart dp = ref.getDataPart();
		org.docx4j.dml.diagram.CTDataModel data = dp == null ? null : dp.getJaxbElement();
		if (data == null) return "no data model";
		org.docx4j.openpackaging.parts.DrawingML.DiagramLayoutPart lp = ref.getLayoutPart();
		org.docx4j.dml.diagram.CTDiagramDefinition def = lp == null ? null : lp.getJaxbElement();
		if (def == null) return "no layout definition";
		boolean listed = AllowedLayouts.allows(def.getUniqueId(), data);
		if (!listed && !anyLayout) return notListed(def.getUniqueId(), data);
		// as they were, should the drawing part not be added after the data model is written
		org.docx4j.dml.diagram.CTPtList ptLst = data.getPtLst();
		org.docx4j.dml.diagram.CTCxnList cxnLst = data.getCxnLst();
		Part host = ref.getHost();
		ThemeColors theme = ThemeColors.of(host);
		ChartFonts fonts = ChartFonts.of(host).withFontKernTables();
		org.docx4j.openpackaging.parts.DrawingML.DiagramStylePart sp = ref.getStylePart();
		org.docx4j.openpackaging.parts.DrawingML.DiagramColorsPart cp = ref.getColorsPart();
		org.docx4j.chart.render.smartart.layout.SmartArtCache.Written w = org.docx4j.chart.render.smartart.layout.SmartArtCache.write(data, def,
				ref.getWidth() / 12700.0, ref.getHeight() / 12700.0, DiagramTextMeasure.of(fonts, theme),
				new SmartArtDrawing.Styles(sp == null ? null : sp.getJaxbElement(), cp == null ? null : cp.getJaxbElement(), theme),
				replacePresentation);
		if (w.declined != null) return w.declined;
		// the presentation points name the layout's nodes as Word names them
		lp.setJaxbElement(w.layout);
		try {
			org.docx4j.openpackaging.parts.DrawingML.DiagramDrawingPart drawing = new org.docx4j.openpackaging.parts.DrawingML.DiagramDrawingPart(
					new org.docx4j.openpackaging.parts.PartName(drawingPartName(dp)));
			drawing.setJaxbElement(w.drawing);
			org.docx4j.relationships.Relationship rel = host.addTargetPart(drawing,
					org.docx4j.openpackaging.parts.relationships.RelationshipsPart.AddPartBehaviour.RENAME_IF_NAME_EXISTS);
			org.docx4j.dml.diagram2008.CTDataModelExtBlock block = new org.docx4j.dml.diagram2008.CTDataModelExtBlock();
			block.setRelId(rel.getId());
			block.setMinVer(DIAGRAM_NS);
			org.docx4j.dml.CTOfficeArtExtension ext = new org.docx4j.dml.CTOfficeArtExtension();
			ext.setUri(DIAGRAM_EXT);
			ext.setAny(new org.docx4j.dml.diagram2008.ObjectFactory().createDataModelExt(block));
			if (data.getExtLst() == null) data.setExtLst(new org.docx4j.dml.CTOfficeArtExtensionList());
			data.getExtLst().getExt().removeIf(e -> DIAGRAM_EXT.equals(e.getUri()));
			data.getExtLst().getExt().add(ext);
		} catch (org.docx4j.openpackaging.exceptions.InvalidFormatException e) {
			data.setPtLst(ptLst);
			data.setCxnLst(cxnLst);
			lp.setJaxbElement(def);
			return "its drawing part couldn't be added: " + e;
		}
		if (!listed) {
			log.info(CACHE_UNLISTED + ": a drawing cache written for a SmartArt diagram whose layout (" + def.getUniqueId()
					+ (AllowedLayouts.onlyUnedited(def.getUniqueId()) ? ") is on the allow-list only with no hand edit, and it has one (" + AllowedLayouts.handEdit(data) + ")"
							: ") isn't on the allow-list") + " (CR-082 phase 5)");
		}
		return null;
	}

	/** The drawing part's name beside the data part's: /word/diagrams/data3.xml gives drawing3.xml */
	private static String drawingPartName(Part data) {
		String name = data.getPartName().getName();
		int slash = name.lastIndexOf('/');
		String dir = name.substring(0, slash + 1), file = name.substring(slash + 1);
		return dir + (file.startsWith("data") ? "drawing" + file.substring(4) : "drawing1.xml");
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
