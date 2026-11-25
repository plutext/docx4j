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
package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.model.diagram.DiagramRef;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart;
import org.docx4j.openpackaging.parts.DrawingML.DiagramDrawingPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.P;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * CR-082 phases 1 and 2: a SmartArt diagram in the PDF, its shapes and their text drawn from its drawing cache
 * ({@code dsp:drawing}) as a picture of its extent, by both routes; one with no cache shows its data model's text as a
 * list there (D1), and keeps its extent empty where it has none. Until 17.3.7 a diagram was nothing,
 * and the text after it moved up into its place. The package is made here: a data part naming its cache by the host
 * part's relationship ({@code dsp:dataModelExt relId}, as Word writes it), and the cache, two shapes; no layout part,
 * which drawing from the cache doesn't read.
 */
public class SmartArtFoTest extends AbstractXSLFOTest {

	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final String SVG = "http://www.w3.org/2000/svg";
	private static final int[] PATHWAYS = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static String pathway(int flags) {
		return (flags == Docx4J.FLAG_NONE ? "visitor" : "XSLT") + ": ";
	}

	private static final String DGM = "http://schemas.openxmlformats.org/drawingml/2006/diagram";
	private static final String DSP = "http://schemas.microsoft.com/office/drawing/2008/diagram";
	private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";

	/**
	 * The cache: a blue box at the top left, 100 x 50pt, its text "Alpha" white and centred in it (phase 2), and a red
	 * one turned 30 degrees, 80 x 40pt
	 */
	private static final String DRAWING = "<dsp:drawing xmlns:dsp=\"" + DSP + "\" xmlns:a=\"" + A + "\"><dsp:spTree>"
			+ "<dsp:nvGrpSpPr><dsp:cNvPr id=\"0\" name=\"\"/><dsp:cNvGrpSpPr/></dsp:nvGrpSpPr><dsp:grpSpPr/>"
			+ shape("{11111111-1111-1111-1111-111111111111}", "", 0, 0, 1270000, 635000, "1F4E79", "Alpha")
			+ shape("{22222222-2222-2222-2222-222222222222}", " rot=\"1800000\"", 1397000, 381000, 1016000, 508000, "C00000", null)
			+ "</dsp:spTree></dsp:drawing>";

	private static String shape(String modelId, String rot, long x, long y, long cx, long cy, String rgb, String text) {
		String box = "<a:off x=\"" + x + "\" y=\"" + y + "\"/><a:ext cx=\"" + cx + "\" cy=\"" + cy + "\"/>";
		return "<dsp:sp modelId=\"" + modelId + "\"><dsp:nvSpPr><dsp:cNvPr id=\"0\" name=\"\"/><dsp:cNvSpPr/></dsp:nvSpPr><dsp:spPr>"
				+ "<a:xfrm" + rot + ">" + box + "</a:xfrm>"
				+ "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:solidFill><a:srgbClr val=\"" + rgb + "\"/></a:solidFill>"
				+ "<a:ln><a:noFill/></a:ln></dsp:spPr>"
				+ (text == null ? "" : "<dsp:txBody><a:bodyPr anchor=\"ctr\"/><a:lstStyle/><a:p><a:pPr algn=\"ctr\"/><a:r><a:rPr lang=\"en-US\" sz=\"1800\">"
						+ "<a:solidFill><a:srgbClr val=\"FFFFFF\"/></a:solidFill></a:rPr><a:t>" + text + "</a:t></a:r></a:p></dsp:txBody>"
						+ "<dsp:txXfrm>" + box + "</dsp:txXfrm>")
				+ "</dsp:sp>";
	}

	/** A node's point in the data model, its text t */
	private static String node(String id, String t) {
		return "<dgm:pt modelId=\"" + id + "\"><dgm:prSet/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-US\"/><a:t>" + t
				+ "</a:t></a:r></a:p></dgm:t></dgm:pt>";
	}

	/** Its parent connection: src's child dest, its ord'th */
	private static String parOf(String src, String dest, int ord) {
		return "<dgm:cxn modelId=\"{C" + src.substring(2, 10) + "-" + ord + dest.substring(30) + "}\" srcId=\"" + src + "\" destId=\"" + dest
				+ "\" srcOrd=\"" + ord + "\" destOrd=\"0\"/>";
	}

	private static final String DOC = "{00000000-0000-0000-0000-000000000001}", ONE = "{00000000-0000-0000-0000-000000000002}",
			TWO = "{00000000-0000-0000-0000-000000000003}", THREE = "{00000000-0000-0000-0000-000000000004}";

	private static String data(String drawingRelId) {
		return data(drawingRelId, false);
	}

	/** The data model; with nodes, "One" (and below it "Two") and "Three", as the document's point's children */
	private static String data(String drawingRelId, boolean nodes) {
		return data(drawingRelId, nodes, true);
	}

	/** As above; with cacheNodes, a cached diagram's data holds its cache's shapes as nodes, as a real file's does */
	private static String data(String drawingRelId, boolean nodes, boolean cacheNodes) {
		return "<dgm:dataModel xmlns:dgm=\"" + DGM + "\" xmlns:a=\"" + A + "\"><dgm:ptLst>"
				+ "<dgm:pt modelId=\"" + DOC + "\" type=\"doc\"><dgm:prSet/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></dgm:t></dgm:pt>"
				+ (nodes ? node(THREE, "Three") + node(TWO, "Two") + node(ONE, "One") : "")
				// a cache's shapes are its data's points (CR-082 D4: a cache beside data with no node, or whose shapes name no
				// point of it, is stale, and Word draws such data as nothing)
				+ (!nodes && cacheNodes && drawingRelId != null ? node("{11111111-1111-1111-1111-111111111111}", "Alpha")
						+ "<dgm:pt modelId=\"{22222222-2222-2222-2222-222222222222}\"><dgm:prSet/><dgm:spPr/></dgm:pt>" : "")
				+ "</dgm:ptLst>" + (nodes ? "<dgm:cxnLst>" + parOf(DOC, THREE, 1) + parOf(ONE, TWO, 0) + parOf(DOC, ONE, 0) + "</dgm:cxnLst>" : "<dgm:cxnLst/>")
				+ "<dgm:bg/><dgm:whole/>"
				+ (drawingRelId == null ? "" : "<dgm:extLst><a:ext uri=\"http://schemas.microsoft.com/office/drawing/2008/diagram\">"
						+ "<dsp:dataModelExt xmlns:dsp=\"" + DSP + "\" relId=\"" + drawingRelId + "\" minVer=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\"/>"
						+ "</a:ext></dgm:extLst>")
				+ "</dgm:dataModel>";
	}

	/** The diagram in the host part, its parts related from there; with no cache where cached is false */
	static String diagram(WordprocessingMLPackage pkg, Part host, int n, boolean cached) throws Exception {
		return diagram(pkg, host, n, cached, false);
	}

	static String diagram(WordprocessingMLPackage pkg, Part host, int n, boolean cached, boolean nodes) throws Exception {
		String drawingId = null;
		if (cached) {
			DiagramDrawingPart drawing = new DiagramDrawingPart(new PartName("/word/diagrams/drawing" + n + ".xml"));
			drawing.setJaxbElement((CTDrawing) XmlUtils.unwrap(XmlUtils.unmarshalString(DRAWING)));
			drawingId = host.addTargetPart(drawing).getId();
		}
		DiagramDataPart data = new DiagramDataPart(new PartName("/word/diagrams/data" + n + ".xml"));
		data.setJaxbElement((CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString(data(drawingId, nodes))));
		Relationship dm = host.addTargetPart(data);
		return "<w:p xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:r><w:drawing>"
				+ "<wp:inline xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">"
				+ "<wp:extent cx=\"2540000\" cy=\"1270000\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/>"
				+ "<wp:docPr id=\"" + n + "\" name=\"Diagram " + n + "\"/><wp:cNvGraphicFramePr/>"
				+ "<a:graphic xmlns:a=\"" + A + "\"><a:graphicData uri=\"" + DGM + "\">"
				+ "<dgm:relIds xmlns:dgm=\"" + DGM + "\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
				+ " r:dm=\"" + dm.getId() + "\" r:lo=\"rIdNone1\" r:qs=\"rIdNone2\" r:cs=\"rIdNone3\"/>"
				+ "</a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>";
	}

	/**
	 * The diagram (cached) in a locked canvas (lc:lockedCanvas, an object pasted from PowerPoint) whose own size, 400 x
	 * 200pt, is twice its extent: the diagram's frame the whole canvas, a shape with text "Gamma" (a:txSp), and a
	 * picture whose a:blip names no part (until 17.3.7, by the visitor route, an NPE that lost the whole document)
	 */
	static String lockedCanvas(WordprocessingMLPackage pkg, Part host, int n) throws Exception {
		String relIds = diagram(pkg, host, n, true).replaceAll("(?s).*(<dgm:relIds .*?/>).*", "$1");
		String box = "<a:off x=\"0\" y=\"0\"/><a:ext cx=\"5080000\" cy=\"2540000\"/>";
		return "<w:p xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:r><w:drawing>"
				+ "<wp:inline xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">"
				+ "<wp:extent cx=\"2540000\" cy=\"1270000\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/>"
				+ "<wp:docPr id=\"" + n + "\" name=\"Object " + n + "\"/><wp:cNvGraphicFramePr/>"
				+ "<a:graphic xmlns:a=\"" + A + "\"><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/lockedCanvas\">"
				+ "<lc:lockedCanvas xmlns:lc=\"http://schemas.openxmlformats.org/drawingml/2006/lockedCanvas\">"
				+ "<a:nvGrpSpPr><a:cNvPr id=\"0\" name=\"\"/><a:cNvGrpSpPr/></a:nvGrpSpPr><a:grpSpPr><a:xfrm>" + box
				+ "<a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"5080000\" cy=\"2540000\"/></a:xfrm></a:grpSpPr>"
				+ "<a:graphicFrame><a:nvGraphicFramePr><a:cNvPr id=\"4\" name=\"Diagram 3\"/><a:cNvGraphicFramePr/></a:nvGraphicFramePr>"
				+ "<a:graphic><a:graphicData uri=\"" + DGM + "\">" + relIds + "</a:graphicData></a:graphic><a:xfrm>" + box + "</a:xfrm></a:graphicFrame>"
				+ "<a:sp><a:nvSpPr><a:cNvPr id=\"5\" name=\"TextBox 4\"/><a:cNvSpPr txBox=\"1\"/></a:nvSpPr><a:spPr><a:xfrm>"
				+ "<a:off x=\"2540000\" y=\"1270000\"/><a:ext cx=\"2540000\" cy=\"1270000\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>"
				+ "<a:noFill/></a:spPr><a:txSp><a:txBody><a:bodyPr wrap=\"square\"/><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-US\" sz=\"2000\"/>"
				+ "<a:t>Gamma</a:t></a:r></a:p></a:txBody><a:useSpRect/></a:txSp></a:sp>"
				+ "<a:pic><a:nvPicPr><a:cNvPr id=\"6\" name=\"Picture 5\"/><a:cNvPicPr/></a:nvPicPr><a:blipFill>"
				+ "<a:blip xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" r:embed=\"rIdNoPicture\"/>"
				+ "<a:stretch><a:fillRect/></a:stretch></a:blipFill><a:spPr><a:xfrm><a:off x=\"0\" y=\"2286000\"/><a:ext cx=\"254000\" cy=\"254000\"/></a:xfrm>"
				+ "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></a:spPr></a:pic>"
				+ "</lc:lockedCanvas></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>";
	}

	/** BEFORE, the diagram (200 x 100pt), AFTER */
	static WordprocessingMLPackage doc(boolean cached) throws Exception {
		return doc(cached, false);
	}

	/** BEFORE, the diagram (200 x 100pt; its data with nodes), AFTER */
	static WordprocessingMLPackage doc(boolean cached, boolean nodes) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		List<Object> body = pkg.getMainDocumentPart().getContent();
		body.add(pkg.getMainDocumentPart().createParagraphOfText("BEFORE the diagram."));
		body.add(XmlUtils.unmarshalString(diagram(pkg, pkg.getMainDocumentPart(), 1, cached, nodes)));
		body.add(pkg.getMainDocumentPart().createParagraphOfText("AFTER the diagram."));
		return pkg;
	}

	private static org.w3c.dom.Document fo(WordprocessingMLPackage pkg, int flags) throws Exception {
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
	}

	/** The diagram's picture: one fo:instream-foreign-object of the extent, holding one SVG */
	private static Element svg(org.w3c.dom.Document fo, int flags) {
		NodeList ifos = fo.getElementsByTagNameNS(FO, "instream-foreign-object");
		assertEquals(pathway(flags), 1, ifos.getLength());
		Element ifo = (Element) ifos.item(0);
		assertEquals(pathway(flags), "200pt", ifo.getAttribute("content-width"));
		assertEquals(pathway(flags), "100pt", ifo.getAttribute("content-height"));
		NodeList svg = ifo.getElementsByTagNameNS(SVG, "svg");
		assertEquals(pathway(flags), 1, svg.getLength());
		Element s = (Element) svg.item(0);
		assertEquals(pathway(flags), "0 0 200 100", s.getAttribute("viewBox"));
		return s;
	}

	/** The fills an SVG paints, lower-case hex (the SVG writes rgb(r,g,b)) */
	static String fills(Element svg) {
		StringBuilder out = new StringBuilder();
		NodeList all = svg.getElementsByTagNameNS(SVG, "*");
		for (int i = 0; i < all.getLength(); i++) {
			String f = hex(((Element) all.item(i)).getAttribute("fill"));
			if (f.startsWith("#") && out.indexOf(f) < 0) out.append(f).append(' ');
		}
		return out.toString().trim();
	}

	@Test
	public void theCacheIsDrawnInTheDiagramsExtent() throws Exception {
		for (int flags : PATHWAYS) {
			Element svg = svg(fo(doc(true), flags), flags);
			String f = fills(svg);
			assertTrue(pathway(flags) + f, f.contains("#1f4e79"));
			assertTrue(pathway(flags) + f, f.contains("#c00000"));
			// where the cache puts them, in points from the extent's top left: the blue box at 0, 0 to 100, 50; the red
			// one's centre, turned or not, at 150, 50
			double[] blue = box(svg, "#1f4e79"), red = box(svg, "#c00000");
			assertEquals(pathway(flags), 0, blue[0], 0.01);
			assertEquals(pathway(flags), 0, blue[1], 0.01);
			assertEquals(pathway(flags), 100, blue[2], 0.01);
			assertEquals(pathway(flags), 50, blue[3], 0.01);
			assertEquals(pathway(flags), 150, (red[0] + red[2]) / 2, 0.01);
			assertEquals(pathway(flags), 50, (red[1] + red[3]) / 2, 0.01);
			// turned 30 degrees: 80 x 40 makes a box 89.3 x 74.6
			assertEquals(pathway(flags), 80 * Math.cos(Math.PI / 6) + 40 * Math.sin(Math.PI / 6), red[2] - red[0], 0.01);
			// the blue box's text, as text (phase 2), white, within the box
			Map<String, double[]> texts = texts(svg);
			assertTrue(pathway(flags) + texts.keySet(), texts.containsKey("Alpha"));
			double[] alpha = texts.get("Alpha");
			assertTrue(pathway(flags) + java.util.Arrays.toString(alpha), alpha[0] > 0 && alpha[0] < 50 && alpha[1] > 25 && alpha[1] < 50);
		}
	}

	/**
	 * A diagram in a locked canvas (phase 6): the canvas drawn as one picture of its extent by both routes, at half its
	 * own size, as Word scales it; the diagram drawn from its cache, the shape's text drawn, and the picture whose part
	 * is missing reported, the document not lost
	 */
	@Test
	public void aLockedCanvassDiagramIsDrawnByBothRoutes() throws Exception {
		for (int flags : PATHWAYS) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			List<Object> body = pkg.getMainDocumentPart().getContent();
			body.add(pkg.getMainDocumentPart().createParagraphOfText("BEFORE the canvas."));
			body.add(XmlUtils.unmarshalString(lockedCanvas(pkg, pkg.getMainDocumentPart(), 1)));
			body.add(pkg.getMainDocumentPart().createParagraphOfText("AFTER the canvas."));
			Element svg = svg(fo(pkg, flags), flags);
			String f = fills(svg);
			assertTrue(pathway(flags) + f, f.contains("#1f4e79"));
			assertTrue(pathway(flags) + f, f.contains("#c00000"));
			Map<String, double[]> texts = texts(svg);
			assertTrue(pathway(flags) + texts.keySet(), texts.containsKey("Alpha"));
			assertTrue(pathway(flags) + texts.keySet(), texts.containsKey("Gamma"));
			// drawn at the canvas's own size, scaled by half to the extent
			NodeList all = svg.getElementsByTagNameNS(SVG, "*");
			boolean halved = false;
			for (int i = 0; i < all.getLength(); i++) {
				if (((Element) all.item(i)).getAttribute("transform").replace(" ", "").startsWith("matrix(0.5,0,0,0.5,")) halved = true;
			}
			assertTrue(pathway(flags), halved);
			String text = pdfText(pkg, flags);
			assertTrue(pathway(flags) + text, text.contains("AFTER the canvas.") && text.contains("Gamma"));
		}
	}

	/**
	 * With the Word layout fixups off, a group isn't drawn, and the visitor route walks into it: a picture's a:blip in a
	 * locked canvas, which holds no pic:pic, is passed by (until 17.3.7 an NPE that lost the whole document; phase 6)
	 */
	@Test
	public void aLockedCanvasNotDrawnLosesNothingElse() throws Exception {
		String was = org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.wordLayoutFixups");
		org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.wordLayoutFixups", "false");
		try {
			for (int flags : PATHWAYS) {
				WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
				List<Object> body = pkg.getMainDocumentPart().getContent();
				body.add(XmlUtils.unmarshalString(lockedCanvas(pkg, pkg.getMainDocumentPart(), 1)));
				body.add(pkg.getMainDocumentPart().createParagraphOfText("AFTER the canvas."));
				FOSettings foSettings = Docx4J.createFOSettings();
				foSettings.setOpcPackage(pkg);
				foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
				ByteArrayOutputStream baos = new ByteArrayOutputStream();
				Docx4J.toFO(foSettings, baos, flags);
				assertTrue(pathway(flags), baos.toString("UTF-8").contains("AFTER the canvas."));
			}
		} finally {
			org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.wordLayoutFixups", was == null ? "true" : was);
		}
	}

	/** The cached text is text in the PDF, searchable, by both routes (D3, D11) */
	@Test
	public void theCachedTextIsTextInThePdf() throws Exception {
		for (int flags : PATHWAYS) {
			assertTrue(pathway(flags), pdfText(doc(true), flags).contains("Alpha"));
		}
	}

	/**
	 * A diagram with no cache: its data model's text as a list in its extent (D1), in the order the parent connections
	 * give, not the points' order; a level down indented
	 */
	@Test
	public void aDiagramWithNoCacheShowsItsTextAsAList() throws Exception {
		for (int flags : PATHWAYS) {
			Element svg = svg(fo(doc(false, true), flags), flags);
			Map<String, double[]> texts = texts(svg);
			assertEquals(pathway(flags) + texts.keySet(), java.util.Arrays.asList("One", "Two", "Three"), new ArrayList<String>(texts.keySet()));
			double[] one = texts.get("One"), two = texts.get("Two"), three = texts.get("Three");
			assertTrue(pathway(flags), one[1] < two[1] && two[1] < three[1] && three[1] < 100);
			assertEquals(pathway(flags), 18, two[0] - one[0], 0.01);
			assertEquals(pathway(flags), one[0], three[0], 0.01);
			assertTrue(pathway(flags), pdfText(doc(false, true), flags).contains("Two"));
		}
	}

	/** The SVG's texts, in order, each with its x and y (Batik writes them as text elements' x and y, or a transform) */
	static Map<String, double[]> texts(Element svg) {
		Map<String, double[]> out = new java.util.LinkedHashMap<String, double[]>();
		NodeList ts = svg.getElementsByTagNameNS(SVG, "text");
		for (int i = 0; i < ts.getLength(); i++) {
			Element t = (Element) ts.item(i);
			String x = t.getAttribute("x"), y = t.getAttribute("y");
			out.put(t.getTextContent().trim(), new double[] { x.isEmpty() ? Double.NaN : Double.parseDouble(x.split("[ ,]")[0]),
					y.isEmpty() ? Double.NaN : Double.parseDouble(y.split("[ ,]")[0]) });
		}
		return out;
	}

	/** The PDF's text */
	private static String pdfText(WordprocessingMLPackage pkg, int flags) throws Exception {
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		try (PDDocument d = Loader.loadPDF(baos.toByteArray())) {
			return new PDFTextStripper().getText(d);
		}
	}

	/** An SVG colour as lower-case hex: the SVG writes rgb(r,g,b) */
	static String hex(String fill) {
		String f = fill.toLowerCase(java.util.Locale.ROOT).replace(" ", "");
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("rgb\\((\\d+),(\\d+),(\\d+)\\)").matcher(f);
		return m.matches() ? String.format("#%02x%02x%02x", Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))) : f;
	}

	/** The box of the points of the paths an SVG fills with this colour (straight lines: a rectangle's) */
	static double[] box(Element svg, String colour) {
		double[] b = { Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE };
		NodeList paths = svg.getElementsByTagNameNS(SVG, "path");
		for (int i = 0; i < paths.getLength(); i++) {
			Element e = (Element) paths.item(i);
			// its fill, its own or a group's round it
			String fill = "";
			for (org.w3c.dom.Node n = e; n instanceof Element && fill.isEmpty(); n = n.getParentNode()) fill = ((Element) n).getAttribute("fill");
			if (!colour.equals(hex(fill))) continue;
			java.util.regex.Matcher m = java.util.regex.Pattern.compile("(-?[0-9.]+)[ ,](-?[0-9.]+)").matcher(e.getAttribute("d"));
			while (m.find()) {
				double x = Double.parseDouble(m.group(1)), y = Double.parseDouble(m.group(2));
				b[0] = Math.min(b[0], x);
				b[1] = Math.min(b[1], y);
				b[2] = Math.max(b[2], x);
				b[3] = Math.max(b[3], y);
			}
		}
		assertTrue(colour + " not painted", b[0] < Double.MAX_VALUE);
		return b;
	}

	/** A diagram with no cache and no text keeps its extent, empty */
	@Test
	public void aDiagramWithNoCacheKeepsItsExtentEmpty() throws Exception {
		for (int flags : PATHWAYS) {
			Element svg = svg(fo(doc(false), flags), flags);
			assertEquals(pathway(flags), "", fills(svg));
			assertEquals(pathway(flags), 0, svg.getElementsByTagNameNS(SVG, "path").getLength());
		}
	}

	/**
	 * A {@code dsp:cxnSp} in a cache (phase 3): [MS-ODRAWXML]'s spTree holds only {@code dsp:sp} and {@code dsp:grpSp},
	 * PowerPoint and Word draw a diagram's connectors as {@code dsp:sp}, and no cache seen has one (phase 0: the gallery,
	 * the probes, 4,766 caches of the load survey). One a producer writes all the same is dropped as the part is read
	 * (JaxbXmlPart's strict first pass fails, logged as an error with its stack trace; the second, lenient pass warns and
	 * drops it); the shapes either side of it are drawn.
	 */
	@Test
	public void aConnectorTheSchemaLacksLosesNoOtherShape() throws Exception {
		String cxn = "<dsp:cxnSp modelId=\"{99999999-9999-9999-9999-999999999999}\"><dsp:nvCxnSpPr><dsp:cNvPr id=\"5\" name=\"\"/>"
				+ "<dsp:cNvCxnSpPr/></dsp:nvCxnSpPr><dsp:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"1270000\" cy=\"0\"/></a:xfrm>"
				+ "<a:prstGeom prst=\"line\"><a:avLst/></a:prstGeom></dsp:spPr></dsp:cxnSp>";
		int at = DRAWING.indexOf("<dsp:sp modelId=\"{22222222");
		String xml = DRAWING.substring(0, at) + cxn + DRAWING.substring(at);
		for (int flags : PATHWAYS) {
			WordprocessingMLPackage pkg = doc(true);
			DiagramDrawingPart part = DiagramRef.of(pkg.getMainDocumentPart(), inlineOf(pkg)).getDrawingPart();
			part.unmarshal(new ByteArrayInputStream(xml.getBytes("UTF-8")));
			assertEquals(pathway(flags), 2, part.getJaxbElement().getSpTree().getSpOrGrpSp().size());
			String f = fills(svg(fo(pkg, flags), flags));
			assertTrue(pathway(flags) + f, f.contains("#1f4e79") && f.contains("#c00000"));
		}
	}

	/** The text after the diagram is below it, as Word sets it, cached or not (until 17.3.7 it moved up into its place) */
	@Test
	public void theTextAfterIsBelowTheDiagram() throws Exception {
		for (boolean cached : new boolean[] { true, false }) {
			for (int flags : PATHWAYS) {
				Map<String, Float> y = lineTops(doc(cached), flags);
				assertNotNull(pathway(flags) + y, y.get("BEFORE"));
				assertNotNull(pathway(flags) + y, y.get("AFTER"));
				float gap = y.get("AFTER") - y.get("BEFORE");
				// the diagram's 100pt, BEFORE's line and Normal's spacing
				assertTrue(pathway(flags) + (cached ? "cached " : "no cache ") + gap, gap > 100 && gap < 150);
			}
		}
	}

	/** A diagram in a header: its parts are the header's relationships, as Word writes them (phase 0 §3.4) */
	@Test
	public void aHeadersDiagramIsDrawnFromTheHeadersRelationships() throws Exception {
		for (int flags : PATHWAYS) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			pkg.getMainDocumentPart().getContent().add(pkg.getMainDocumentPart().createParagraphOfText("Body."));
			HeaderPart header = new HeaderPart();
			Relationship rel = pkg.getMainDocumentPart().addTargetPart(header);
			org.docx4j.wml.Hdr hdr = new org.docx4j.wml.Hdr();
			hdr.getContent().add(XmlUtils.unmarshalString(diagram(pkg, header, 1, true)));
			header.setJaxbElement(hdr);
			org.docx4j.wml.HeaderReference ref = new org.docx4j.wml.HeaderReference();
			ref.setId(rel.getId());
			ref.setType(org.docx4j.wml.HdrFtrRef.DEFAULT);
			pkg.getDocumentModel().getSections().get(0).getSectPr().getEGHdrFtrReferences().add(ref);
			pkg.getDocumentModel().refresh();
			String f = fills(svg(fo(pkg, flags), flags));
			assertTrue(pathway(flags) + f, f.contains("#1f4e79"));
		}
	}

	/**
	 * A footnote's and an endnote's diagram: their parts are the notes part's relationships, as Word writes them (phase 0
	 * §3.4), and the notes part is current while a note is converted (until 17.3.7 it wasn't, and the diagram was lost)
	 */
	@Test
	public void aNotesDiagramIsDrawnFromTheNotesPartsRelationships() throws Exception {
		for (boolean endnote : new boolean[] { false, true }) {
			for (int flags : PATHWAYS) {
				WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
				org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart mdp = pkg.getMainDocumentPart();
				String w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
				String kind = endnote ? "endnote" : "footnote";
				String seps = "<w:" + kind + " w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r></w:p></w:" + kind + ">"
						+ "<w:" + kind + " w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:" + kind + ">";
				Part notes;
				if (endnote) {
					org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart ep = new org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart();
					ep.setJaxbElement((org.docx4j.wml.CTEndnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:endnotes xmlns:w=\"" + w + "\">" + seps + "</w:endnotes>")));
					mdp.addTargetPart(ep);
					notes = ep;
				} else {
					org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart fp = new org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart();
					fp.setJaxbElement((org.docx4j.wml.CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes xmlns:w=\"" + w + "\">" + seps + "</w:footnotes>")));
					mdp.addTargetPart(fp);
					notes = fp;
				}
				org.docx4j.wml.CTFtnEdn note = (org.docx4j.wml.CTFtnEdn) XmlUtils.unwrap(XmlUtils.unmarshalString(
						"<w:" + kind + " xmlns:w=\"" + w + "\" w:id=\"1\"><w:p><w:r><w:" + kind + "Ref/></w:r></w:p></w:" + kind + ">",
						org.docx4j.jaxb.Context.jc, org.docx4j.wml.CTFtnEdn.class));
				note.getContent().add(XmlUtils.unmarshalString(diagram(pkg, notes, 1, true)));
				if (endnote) ((org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart) notes).getJaxbElement().getEndnote().add(note);
				else ((org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart) notes).getJaxbElement().getFootnote().add(note);
				mdp.getContent().add(XmlUtils.unmarshalString("<w:p xmlns:w=\"" + w + "\"><w:r><w:t>Body.</w:t></w:r><w:r><w:" + kind
						+ "Reference w:id=\"1\"/></w:r></w:p>"));
				String f = fills(svg(fo(pkg, flags), flags));
				assertTrue(pathway(flags) + kind + ": " + f, f.contains("#1f4e79"));
			}
		}
	}

	/** The diagram's wp:inline and its cache, in doc(true) */
	private static org.docx4j.dml.wordprocessingDrawing.Inline inlineOf(WordprocessingMLPackage pkg) {
		return (org.docx4j.dml.wordprocessingDrawing.Inline) inline((P) pkg.getMainDocumentPart().getContent().get(1));
	}

	private static double padding(org.w3c.dom.Document fo, String side) {
		Element ifo = (Element) fo.getElementsByTagNameNS(FO, "instream-foreign-object").item(0);
		String v = ifo.getAttribute("padding-" + side);
		return v.isEmpty() ? 0 : Double.parseDouble(v.replace("pt", ""));
	}

	/**
	 * A diagram whose effect extent is stated 0 on every side (a producer that doesn't work it out) is laid out with its
	 * drawing's overhang where that is more than 8pt, as Word lays it out (rounds inline-overflow-2): a cache whose box
	 * reaches 20pt above the extent is laid out 20pt down. A stated extent other than 0 is kept (Word's own, in a
	 * Word-saved file: round sa-effect-extent-survey); a small overhang with 0 stated stays 0, as Word's saves state.
	 */
	@Test
	public void aDiagramStatedZeroIsLaidOutWithItsDrawingsOverhang() throws Exception {
		for (int flags : PATHWAYS) {
			// the blue box moved 20pt above the extent; nothing stated
			WordprocessingMLPackage up = doc(true);
			DiagramRef ref = DiagramRef.of(up.getMainDocumentPart(), inlineOf(up));
			org.docx4j.dml.diagram2008.CTShape blue = (org.docx4j.dml.diagram2008.CTShape) XmlUtils.unwrap(
					ref.getDrawing().getSpTree().getSpOrGrpSp().get(0));
			blue.getSpPr().getXfrm().getOff().setY(-254000);
			org.w3c.dom.Document upFo = fo(up, flags);
			assertEquals(pathway(flags), 20, padding(upFo, "top"), 0.01);
			for (String side : new String[] { "bottom", "left", "right" }) assertEquals(pathway(flags) + side, 0, padding(upFo, side), 0.01);

			// the same, 1pt stated above: stated, so kept, though the drawing reaches 20pt (Word's saves keep theirs)
			WordprocessingMLPackage one = doc(true);
			DiagramRef oref = DiagramRef.of(one.getMainDocumentPart(), inlineOf(one));
			((org.docx4j.dml.diagram2008.CTShape) XmlUtils.unwrap(oref.getDrawing().getSpTree().getSpOrGrpSp().get(0)))
					.getSpPr().getXfrm().getOff().setY(-254000);
			inlineOf(one).getEffectExtent().setT(12700L);
			assertEquals(pathway(flags), 1, padding(fo(one, flags), "top"), 0.01);

			// the boundary: 7.9pt above, nothing stated, stays 0; 8.1pt is taken
			for (double pt : new double[] { 7.9, 8.1 }) {
				WordprocessingMLPackage edge = doc(true);
				DiagramRef eref = DiagramRef.of(edge.getMainDocumentPart(), inlineOf(edge));
				((org.docx4j.dml.diagram2008.CTShape) XmlUtils.unwrap(eref.getDrawing().getSpTree().getSpOrGrpSp().get(0)))
						.getSpPr().getXfrm().getOff().setY(-Math.round(pt * 12700));
				assertEquals(pathway(flags) + pt, pt < 8 ? 0 : pt, padding(fo(edge, flags), "top"), 0.01);
			}

			// 5pt above, nothing stated: within what Word's own saves state as 0
			WordprocessingMLPackage small = doc(true);
			DiagramRef sref = DiagramRef.of(small.getMainDocumentPart(), inlineOf(small));
			((org.docx4j.dml.diagram2008.CTShape) XmlUtils.unwrap(sref.getDrawing().getSpTree().getSpOrGrpSp().get(0)))
					.getSpPr().getXfrm().getOff().setY(-63500);
			assertEquals(pathway(flags), 0, padding(fo(small, flags), "top"), 0.01);

			// 40pt stated above, with nothing there: stated, so kept
			WordprocessingMLPackage made = doc(true);
			inlineOf(made).getEffectExtent().setT(508000L);
			assertEquals(pathway(flags), 40, padding(fo(made, flags), "top"), 0.01);
		}
	}

	/** The locator: the drawing part from the data part's relId, a relationship of the host; why there is none */
	@Test
	public void theLocatorFindsTheCacheFromTheHost() throws Exception {
		WordprocessingMLPackage pkg = doc(true);
		Object inline = inline((P) pkg.getMainDocumentPart().getContent().get(1));
		DiagramRef ref = DiagramRef.of(pkg.getMainDocumentPart(), inline);
		assertNotNull(ref);
		assertNotNull(ref.getDrawing());
		assertNull(ref.getMissing());
		assertEquals(Long.valueOf(2540000), ref.getWidth());
		assertEquals(2, ref.getDrawing().getSpTree().getSpOrGrpSp().size());

		WordprocessingMLPackage none = doc(false);
		DiagramRef nr = DiagramRef.of(none.getMainDocumentPart(), inline((P) none.getMainDocumentPart().getContent().get(1)));
		assertNull(nr.getDrawing());
		assertEquals(DiagramRef.NO_CACHE, nr.getMissing());

		// a picture's anchor isn't a diagram
		assertNull(DiagramRef.of(pkg.getMainDocumentPart(), new org.docx4j.dml.wordprocessingDrawing.Inline()));
	}

	/**
	 * A header's diagram whose cache isn't a relationship of the header: the main document's relationship of that id is
	 * taken only where it is this diagram's cache (a shape's model id one of the data's points'); ids are each part's
	 * own, and another diagram's would be drawn in its place.
	 */
	@Test
	public void theMainDocumentsCacheIsTakenOnlyWhereItIsThisDiagrams() throws Exception {
		for (boolean same : new boolean[] { true, false }) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			DiagramDrawingPart drawing = new DiagramDrawingPart(new PartName("/word/diagrams/drawing1.xml"));
			String xml = DRAWING.replace("{11111111-1111-1111-1111-111111111111}",
					same ? "{00000000-0000-0000-0000-000000000001}" : "{33333333-3333-3333-3333-333333333333}");
			drawing.setJaxbElement((CTDrawing) XmlUtils.unwrap(XmlUtils.unmarshalString(xml)));
			String drawingId = pkg.getMainDocumentPart().addTargetPart(drawing).getId();
			HeaderPart header = new HeaderPart();
			pkg.getMainDocumentPart().addTargetPart(header);
			DiagramDataPart data = new DiagramDataPart(new PartName("/word/diagrams/data1.xml"));
			// the data holds only the document's point: the cache is this diagram's only where a shape names it
			data.setJaxbElement((CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString(data(drawingId, false, false))));
			Relationship dm = header.addTargetPart(data);
			assertNull(header.getRelationshipsPart().getRelationshipByID(drawingId));
			org.docx4j.dml.diagram.CTRelIds ids = new org.docx4j.dml.diagram.CTRelIds();
			ids.setDm(dm.getId());
			DiagramRef ref = DiagramRef.of(header, null, ids, 2540000L, 1270000L);
			if (same) {
				assertTrue(ref.getDrawingPart() == drawing);
			} else {
				assertNull(ref.getDrawing());
				assertEquals(DiagramRef.CACHE_MISSING, ref.getMissing());
			}
		}
	}

	private static Object inline(P p) {
		org.docx4j.wml.R r = (org.docx4j.wml.R) p.getContent().get(0);
		org.docx4j.wml.Drawing d = (org.docx4j.wml.Drawing) XmlUtils.unwrap(r.getContent().get(0));
		return d.getAnchorOrInline().get(0);
	}

	/** The y (from the page top, points) of the first line starting with each of BEFORE and AFTER */
	private static Map<String, Float> lineTops(WordprocessingMLPackage pkg, int flags) throws Exception {
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		Map<String, Float> y = new HashMap<>();
		try (PDDocument d = Loader.loadPDF(baos.toByteArray())) {
			PDFTextStripper s = new PDFTextStripper() {
				@Override
				protected void writeString(String text, List<TextPosition> positions) {
					for (String word : new String[] { "BEFORE", "AFTER" }) {
						if (text.startsWith(word) && !y.containsKey(word)) {
							y.put(word, positions.get(0).getYDirAdj());
						}
					}
				}
			};
			s.getText(d);
		}
		return y;
	}
}
