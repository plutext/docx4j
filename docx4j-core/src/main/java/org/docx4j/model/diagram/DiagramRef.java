/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.docx4j.model.diagram;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.XmlUtils;
import org.docx4j.dml.CTOfficeArtExtension;
import org.docx4j.dml.CTPositiveSize2D;
import org.docx4j.dml.Graphic;
import org.docx4j.dml.GraphicData;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTRelIds;
import org.docx4j.dml.diagram2008.CTDataModelExtBlock;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.dml.wordprocessingDrawing.Anchor;
import org.docx4j.dml.wordprocessingDrawing.Inline;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart;
import org.docx4j.openpackaging.parts.DrawingML.DiagramDrawingPart;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.w3c.dom.Element;

/**
 * A SmartArt diagram placed somewhere (CR-082 phase 1): its host part, its {@code dgm:relIds}, its data part and the
 * drawing part Word caches its layout in ({@code dsp:drawing}), where it has one.
 *
 * <p>The drawing is found as Word and every producer in the load survey write it (CR-082 phase 0 §3.4, §4): the data
 * part's {@code dsp:dataModelExt relId}, a relationship of the host part (the part whose relationships hold the
 * diagram: a docx's main document, header, footer, footnotes or endnotes part; a pptx's slide). In a docx, where the
 * host has no relationship of that id at all, the main document part's is taken, as [MS-ODRAWXML] 2.1.3 has it, if it
 * is this diagram's cache (a shape's model id is one of the data's points'): ids are each part's own, and the main
 * document's of the same id may be another diagram's. Never the data part's own: an image relationship of the same id
 * there would shadow it.</p>
 *
 * <p>The host is a {@link Part}, not a WordprocessingML part, so that pptx4j can locate a slide's diagram with it
 * too (CR-087 D4).</p>
 *
 * @since 17.3.7 (CR-082 phase 1)
 */
public final class DiagramRef {

	/** Why a diagram has no drawing: its data part has no {@code dsp:dataModelExt}, as Word 2007 wrote it */
	public static final String NO_CACHE = "no_cache";

	/** Why a diagram has no drawing: its {@code dsp:dataModelExt relId} names no drawing part */
	public static final String CACHE_MISSING = "cache_missing";

	/** Why a diagram has no drawing: its {@code r:dm} names no data part */
	public static final String NO_DATA = "no_data";

	private final Part host;
	private final Object anchor;
	private final CTRelIds relIds;
	private final DiagramDataPart dataPart;
	private final DiagramDrawingPart drawingPart;
	private final String missing;
	private final Long width, height;

	private DiagramRef(Part host, Object anchor, CTRelIds relIds, DiagramDataPart dataPart, DiagramDrawingPart drawingPart,
			String missing, Long width, Long height) {
		this.host = host;
		this.anchor = anchor;
		this.relIds = relIds;
		this.dataPart = dataPart;
		this.drawingPart = drawingPart;
		this.missing = missing;
		this.width = width;
		this.height = height;
	}

	/**
	 * The diagram a {@code wp:inline} or {@code wp:anchor} places.
	 *
	 * @param host the part whose relationships hold the diagram
	 * @return null where the anchor places no diagram
	 */
	public static DiagramRef of(Part host, Object anchorOrInline) {
		Object a = XmlUtils.unwrap(anchorOrInline);
		Graphic graphic = null;
		CTPositiveSize2D ext = null;
		if (a instanceof Inline) {
			graphic = ((Inline) a).getGraphic();
			ext = ((Inline) a).getExtent();
		} else if (a instanceof Anchor) {
			graphic = ((Anchor) a).getGraphic();
			ext = ((Anchor) a).getExtent();
		}
		CTRelIds ids = relIds(graphic == null ? null : graphic.getGraphicData());
		if (ids == null) return null;
		return of(host, a, ids, ext == null ? null : ext.getCx(), ext == null ? null : ext.getCy());
	}

	/**
	 * The diagram these {@code dgm:relIds} name, from their host part.
	 *
	 * @param anchor what places it, or null
	 * @param cx its width in EMU, or null where the caller has none
	 * @param cy its height in EMU, or null
	 */
	public static DiagramRef of(Part host, Object anchor, CTRelIds relIds, Long cx, Long cy) {
		if (relIds == null) return null;
		Part data = related(host, relIds.getDm());
		if (!(data instanceof DiagramDataPart)) return new DiagramRef(host, anchor, relIds, null, null, NO_DATA, cx, cy);
		DiagramDataPart dataPart = (DiagramDataPart) data;
		String drawingId = drawingRelId(dataPart);
		if (drawingId == null) return new DiagramRef(host, anchor, relIds, dataPart, null, NO_CACHE, cx, cy);
		Part drawing = related(host, drawingId);
		if (drawing == null && !hasRelationship(host, drawingId)) {
			// the main document's, only where the host has no relationship of that id at all, and only a cache of this
			// diagram: ids are each part's own, and the main document's of the same id may be another diagram's
			Part main = mainDocumentFallback(host, drawingId);
			if (main instanceof DiagramDrawingPart && sameDiagram(dataPart, (DiagramDrawingPart) main)) drawing = main;
		}
		if (!(drawing instanceof DiagramDrawingPart)) return new DiagramRef(host, anchor, relIds, dataPart, null, CACHE_MISSING, cx, cy);
		return new DiagramRef(host, anchor, relIds, dataPart, (DiagramDrawingPart) drawing, null, cx, cy);
	}

	private static boolean hasRelationship(Part host, String id) {
		RelationshipsPart rp = host == null ? null : host.getRelationshipsPart();
		return rp != null && rp.getRelationshipByID(id) != null;
	}

	/** Whether a cache is this data's: a shape's model id is one of the data's points' (D4's cheap check) */
	static boolean sameDiagram(DiagramDataPart data, DiagramDrawingPart drawing) {
		CTDataModel model = data.getJaxbElement();
		CTDrawing d = drawing.getJaxbElement();
		if (model == null || model.getPtLst() == null || d == null || d.getSpTree() == null) return false;
		java.util.Set<String> ids = new java.util.HashSet<String>();
		for (org.docx4j.dml.diagram.CTPt pt : model.getPtLst().getPt()) {
			if (pt.getModelId() != null) ids.add(pt.getModelId());
		}
		return anyShapeOf(d.getSpTree(), ids);
	}

	private static boolean anyShapeOf(org.docx4j.dml.diagram2008.CTGroupShape tree, java.util.Set<String> ids) {
		for (Object o : tree.getSpOrGrpSp()) {
			Object c = XmlUtils.unwrap(o);
			if (c instanceof org.docx4j.dml.diagram2008.CTShape && ids.contains(((org.docx4j.dml.diagram2008.CTShape) c).getModelId())) return true;
			if (c instanceof org.docx4j.dml.diagram2008.CTGroupShape && anyShapeOf((org.docx4j.dml.diagram2008.CTGroupShape) c, ids)) return true;
		}
		return false;
	}

	/** The {@code dgm:relIds} in a graphicData, or null: a SmartArt's graphicData holds nothing else */
	public static CTRelIds relIds(GraphicData gd) {
		if (gd == null) return null;
		for (Object o : gd.getAny()) {
			Object v = XmlUtils.unwrap(o);
			if (v instanceof CTRelIds) return (CTRelIds) v;
		}
		return null;
	}

	/** The data part's {@code dsp:dataModelExt relId}, or null where it has none */
	static String drawingRelId(DiagramDataPart dataPart) {
		CTDataModel model = dataPart.getJaxbElement();
		if (model == null || model.getExtLst() == null) return null;
		for (CTOfficeArtExtension e : model.getExtLst().getExt()) {
			Object any = e.getAny();
			Object v = any instanceof JAXBElement ? ((JAXBElement<?>) any).getValue() : any;
			if (v instanceof CTDataModelExtBlock) {
				String id = ((CTDataModelExtBlock) v).getRelId();
				if (id != null && !id.isEmpty()) return id;
			} else if (v instanceof Element && "dataModelExt".equals(((Element) v).getLocalName())) {
				String id = ((Element) v).getAttribute("relId");
				if (!id.isEmpty()) return id;
			}
		}
		return null;
	}

	private static Part related(Part host, String id) {
		if (host == null || id == null || id.isEmpty()) return null;
		RelationshipsPart rp = host.getRelationshipsPart();
		// asked only where it has one: getPart warns of an id it doesn't have
		return rp == null || rp.getRelationshipByID(id) == null ? null : rp.getPart(id);
	}

	/** A docx's main document part's relationship of that id, where the host isn't the main document */
	private static Part mainDocumentFallback(Part host, String id) {
		OpcPackage pkg = host == null ? null : host.getPackage();
		if (!(pkg instanceof WordprocessingMLPackage)) return null;
		Part main = ((WordprocessingMLPackage) pkg).getMainDocumentPart();
		return main == null || main == host ? null : related(main, id);
	}

	/** The part whose relationships hold the diagram */
	public Part getHost() {
		return host;
	}

	/** What places it (a {@code wp:inline} or {@code wp:anchor}), or null */
	public Object getAnchor() {
		return anchor;
	}

	public CTRelIds getRelIds() {
		return relIds;
	}

	/** Its data part, or null where {@code r:dm} names none */
	public DiagramDataPart getDataPart() {
		return dataPart;
	}

	/**
	 * The diagram's layout definition part ({@code dgm:relIds r:lo}), or null where the host doesn't hold it:
	 * what a layout engine lays a diagram with no cache out by (CR-082 phase 4)
	 *
	 * @since 17.3.7
	 */
	public org.docx4j.openpackaging.parts.DrawingML.DiagramLayoutPart getLayoutPart() {
		Part p = relIds == null ? null : related(host, relIds.getLo());
		return p instanceof org.docx4j.openpackaging.parts.DrawingML.DiagramLayoutPart
				? (org.docx4j.openpackaging.parts.DrawingML.DiagramLayoutPart) p : null;
	}

	/**
	 * The diagram's quick style part ({@code r:qs}), or null where the host doesn't hold it
	 *
	 * @since 17.3.7
	 */
	public org.docx4j.openpackaging.parts.DrawingML.DiagramStylePart getStylePart() {
		Part p = relIds == null ? null : related(host, relIds.getQs());
		return p instanceof org.docx4j.openpackaging.parts.DrawingML.DiagramStylePart
				? (org.docx4j.openpackaging.parts.DrawingML.DiagramStylePart) p : null;
	}

	/**
	 * The diagram's colours part ({@code r:cs}), or null where the host doesn't hold it
	 *
	 * @since 17.3.7
	 */
	public org.docx4j.openpackaging.parts.DrawingML.DiagramColorsPart getColorsPart() {
		Part p = relIds == null ? null : related(host, relIds.getCs());
		return p instanceof org.docx4j.openpackaging.parts.DrawingML.DiagramColorsPart
				? (org.docx4j.openpackaging.parts.DrawingML.DiagramColorsPart) p : null;
	}

	/** The part Word caches its layout in, or null where there is none ({@link #getMissing()} says why) */
	public DiagramDrawingPart getDrawingPart() {
		return drawingPart;
	}

	/** The cached layout, or null where there is none */
	public CTDrawing getDrawing() {
		return drawingPart == null ? null : drawingPart.getJaxbElement();
	}

	/** Why there is no drawing ({@link #NO_CACHE}, {@link #CACHE_MISSING}, {@link #NO_DATA}), or null where there is one */
	public String getMissing() {
		return missing;
	}

	/** Its width in EMU, the anchor's extent, or null */
	public Long getWidth() {
		return width;
	}

	/** Its height in EMU, or null */
	public Long getHeight() {
		return height;
	}
}
