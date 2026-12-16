/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.wml.Document;
import org.docx4j.wml.Ftr;
import org.docx4j.wml.Hdr;
import org.junit.After;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * A header's or footer's narrow square drawing, from mode 15, on a renderer which lays the region's lines round it
 * (fop/CR-103 phase 2, {@code region-lines-wrap}): positioned where it was and marked as a body drawing is,
 * {@code docx4j:anchored-band="word"} with {@code fox:wrap="square"}: absolute in its zero-height holder at its
 * paragraph's start, or in a header fixed on the page (Word's rounds floats0 group 6, floats1 J, regionwrap1).  Not
 * a footer's placed on the page, not below mode 15, not without the capability.  The capability is switched through
 * {@code WordLayoutFixups.regionLinesWrapForTest}.
 */
public class RegionLinesWrapFoTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" "
			+ "xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" "
			+ "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" "
			+ "xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final String FOX = "http://xmlgraphics.apache.org/fop/extensions";
	private static final int[] ROUTES = { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL };
	private static final String MEASURED = "docx4j.convert.out.fo.measuredRegionExtents";

	@After
	public void reset() {
		WordLayoutFixups.regionLinesWrapForTest = null;
		Docx4jProperties.getProperties().remove(MEASURED);
	}

	/** floats0's fz49 shape: 100 x 40, wrapped square both sides, from the column and its paragraph, or from the page. */
	private static String shape(boolean onPage, int y) {
		String rel = onPage ? "page" : "paragraph";
		String relH = onPage ? "page" : "column";
		return "<w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"114300\" distR=\"114300\" simplePos=\"0\""
				+ " relativeHeight=\"251659349\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\">"
				+ "<wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"" + relH + "\"><wp:posOffset>"
				+ (onPage ? 914400 : 0) + "</wp:posOffset></wp:positionH><wp:positionV relativeFrom=\"" + rel + "\">"
				+ "<wp:posOffset>" + (y * 12700) + "</wp:posOffset></wp:positionV><wp:extent cx=\"1270000\" cy=\"508000\"/>"
				+ "<wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/><wp:wrapSquare wrapText=\"bothSides\"/>"
				+ "<wp:docPr id=\"49\" name=\"Shape 49\"/><wp:cNvGraphicFramePr/><a:graphic><a:graphicData"
				+ " uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:cNvSpPr/><wps:spPr>"
				+ "<a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"1270000\" cy=\"508000\"/></a:xfrm><a:prstGeom prst=\"rect\">"
				+ "<a:avLst/></a:prstGeom><a:solidFill><a:srgbClr val=\"FFE699\"/></a:solidFill></wps:spPr><wps:bodyPr/>"
				+ "</wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r>";
	}

	/** Four centred lines, the shape in the first. */
	private static String region(String shape) {
		StringBuilder sb = new StringBuilder();
		for (int k = 1; k <= 4; k++) {
			sb.append("<w:p><w:pPr><w:jc w:val=\"center\"/></w:pPr>").append(k == 1 ? shape : "")
					.append("<w:r><w:t>Region line ").append(k).append("</w:t></w:r></w:p>");
		}
		return sb.toString();
	}

	private static org.w3c.dom.Document fo(String header, String footer, int mode, int flags) throws Exception {
		Docx4jProperties.setProperty(MEASURED, "true"); // no extent pre-pass: the FO is all that is read
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		String refs = "";
		if (header != null) {
			HeaderPart hp = new HeaderPart(new PartName("/word/header1.xml"));
			hp.setPackage(pkg);
			hp.setJaxbElement((Hdr) XmlUtils.unmarshalString("<w:hdr " + NS + ">" + header + "</w:hdr>",
					org.docx4j.jaxb.Context.jc, Hdr.class));
			refs += "<w:headerReference w:type=\"default\" r:id=\"" + pkg.getMainDocumentPart().addTargetPart(hp).getId() + "\"/>";
		}
		if (footer != null) {
			FooterPart fp = new FooterPart(new PartName("/word/footer1.xml"));
			fp.setPackage(pkg);
			fp.setJaxbElement((Ftr) XmlUtils.unmarshalString("<w:ftr " + NS + ">" + footer + "</w:ftr>",
					org.docx4j.jaxb.Context.jc, Ftr.class));
			refs += "<w:footerReference w:type=\"default\" r:id=\"" + pkg.getMainDocumentPart().addTargetPart(fp).getId() + "\"/>";
		}
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>"
				+ "<w:p><w:r><w:t>body</w:t></w:r></w:p><w:sectPr>" + refs + "<w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\"/>"
				+ "</w:sectPr></w:body></w:document>"));
		pkg.getMainDocumentPart().getDocumentSettingsPart(true).setCompatibilityMode(mode);
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	/** The positioned block-container in static content (absolute or fixed), or null; there is at most one. */
	private static Element positioned(org.w3c.dom.Document doc) {
		Element found = null;
		NodeList all = doc.getElementsByTagNameNS(FO, "block-container");
		for (int i = 0; i < all.getLength(); i++) {
			Element c = (Element) all.item(i);
			if (c.getAttribute("absolute-position").length() == 0) continue;
			for (org.w3c.dom.Node n = c; n instanceof Element; n = n.getParentNode()) {
				if (FO.equals(n.getNamespaceURI()) && "static-content".equals(n.getLocalName())) {
					assertNull("one", found);
					found = c;
				}
			}
		}
		return found;
	}

	private static String attr(Element el, String local) {
		org.w3c.dom.NamedNodeMap m = el.getAttributes();
		for (int i = 0; i < m.getLength(); i++) {
			org.w3c.dom.Node a = m.item(i);
			if (local.equals(a.getLocalName()) && !FOX.equals(a.getNamespaceURI()) && a.getNamespaceURI() != null) {
				return a.getNodeValue();
			}
		}
		return null;
	}

	private static String route(int flags) {
		return flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT" : "visitor";
	}

	@Test
	public void aHeadersShapeFromItsParagraphIsMarked() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.regionLinesWrapForTest = true;
			Element c = positioned(fo(region(shape(false, 0)), null, 15, flags));
			assertNotNull(route(flags), c);
			assertEquals(route(flags), "absolute", c.getAttribute("absolute-position"));
			assertEquals(route(flags), "square", c.getAttributeNS(FOX, "wrap"));
			assertEquals(route(flags), "both", c.getAttributeNS(FOX, "wrap-sides"));
			assertEquals(route(flags), "0pt 0pt 9pt 9pt", c.getAttributeNS(FOX, "wrap-distances"));
			assertEquals(route(flags), "word", attr(c, "anchored-band"));
			Element holder = (Element) c.getParentNode();
			assertEquals(route(flags), "0pt", holder.getAttribute("height"));
			assertEquals(route(flags), "block", holder.getParentNode().getLocalName());
		}
	}

	@Test
	public void aHeadersShapeAboveItsParagraphIsMarked() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.regionLinesWrapForTest = true;
			Element c = positioned(fo(region(shape(false, -20)), null, 15, flags));
			assertNotNull(route(flags), c);
			assertEquals(route(flags), "-20pt", c.getAttribute("top"));
			assertEquals(route(flags), "word", attr(c, "anchored-band"));
		}
	}

	@Test
	public void aHeadersShapeOnThePageIsMarked() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.regionLinesWrapForTest = true;
			Element c = positioned(fo(region(shape(true, 40)), null, 15, flags));
			assertNotNull(route(flags), c);
			assertEquals(route(flags), "fixed", c.getAttribute("absolute-position"));
			assertEquals(route(flags), "100pt", c.getAttribute("width"));
			assertEquals(route(flags), "40pt", c.getAttribute("height"));
			assertEquals(route(flags), "word", attr(c, "anchored-band"));
		}
	}

	@Test
	public void aFootersShapeFromItsParagraphIsMarked() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.regionLinesWrapForTest = true;
			Element c = positioned(fo(null, region(shape(false, 0)), 15, flags));
			assertNotNull(route(flags), c);
			assertEquals(route(flags), "word", attr(c, "anchored-band"));
		}
	}

	@Test
	public void notAFootersShapeOnThePage() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.regionLinesWrapForTest = true;
			Element c = positioned(fo(null, region(shape(true, 765)), 15, flags));
			if (c != null) assertNull(route(flags), attr(c, "anchored-band"));
		}
	}

	@Test
	public void notBelowMode15() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.regionLinesWrapForTest = true;
			Element c = positioned(fo(region(shape(false, 0)), null, 14, flags));
			if (c != null) assertNull(route(flags), attr(c, "anchored-band"));
		}
	}

	@Test
	public void notWithoutTheCapability() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.regionLinesWrapForTest = false;
			Element c = positioned(fo(region(shape(false, 0)), null, 15, flags));
			assertNotNull(route(flags), c);
			assertNull(route(flags), attr(c, "anchored-band"));
			assertEquals(route(flags), "", c.getAttributeNS(FOX, "wrap"));
		}
	}
}
