/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.wml.Document;
import org.docx4j.wml.Hdr;
import org.junit.After;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * A paragraph's drawings are written in the order Word paints them (17.3.9): those behind the text under those in front
 * of it, and in each, by relativeHeight, the higher later, since the renderer paints in the FO's order.  Each was put at
 * the paragraph's start, pictures (a shape drawn as SVG among them) before text boxes, so they were painted in reverse:
 * bench 42148810f2's header, a grey band (a group, 251655168) and two text boxes (251656192, 251657216), all behind the
 * text and positioned on the page in one paragraph, had the band drawn over the boxes' text.
 */
public class AnchorPaintOrderFoTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" "
			+ "xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" "
			+ "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" "
			+ "xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final int[] ROUTES = { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL };
	private static final String MEASURED = "docx4j.convert.out.fo.measuredRegionExtents";

	@After
	public void reset() {
		Docx4jProperties.getProperties().remove(MEASURED);
	}

	/** A drawing positioned on the page, not wrapped, at y pt: a filled rectangle, or a text box holding text. */
	private static String anchor(long relativeHeight, boolean behind, int y, String text) {
		String body = text == null ? "<wps:bodyPr/>"
				: "<wps:txbx><w:txbxContent><w:p><w:r><w:t>" + text + "</w:t></w:r></w:p></w:txbxContent></wps:txbx>"
						+ "<wps:bodyPr lIns=\"0\" tIns=\"0\" rIns=\"0\" bIns=\"0\"/>";
		String fill = text == null ? "<a:solidFill><a:srgbClr val=\"E5E6E5\"/></a:solidFill>" : "<a:noFill/>";
		return "<w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"114300\" distR=\"114300\" simplePos=\"0\""
				+ " relativeHeight=\"" + relativeHeight + "\" behindDoc=\"" + (behind ? 1 : 0) + "\" locked=\"0\""
				+ " layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"page\"><wp:posOffset>676275</wp:posOffset></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"page\"><wp:posOffset>" + (y * 12700) + "</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"2811780\" cy=\"288925\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/><wp:wrapNone/>"
				+ "<wp:docPr id=\"" + (relativeHeight % 1000) + "\" name=\"Shape\"/><wp:cNvGraphicFramePr/><a:graphic>"
				+ "<a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp>"
				+ "<wps:cNvSpPr" + (text == null ? "" : " txBox=\"1\"") + "/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/>"
				+ "<a:ext cx=\"2811780\" cy=\"288925\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>" + fill
				+ "<a:ln><a:noFill/></a:ln></wps:spPr>" + body + "</wps:wsp></a:graphicData></a:graphic></wp:anchor>"
				+ "</w:drawing></w:r>";
	}

	private static WordprocessingMLPackage pkg(String header, String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		String refs = "";
		if (header != null) {
			HeaderPart hp = new HeaderPart(new PartName("/word/header1.xml"));
			hp.setPackage(pkg);
			hp.setJaxbElement((Hdr) XmlUtils.unmarshalString("<w:hdr " + NS + ">" + header + "</w:hdr>",
					org.docx4j.jaxb.Context.jc, Hdr.class));
			refs = "<w:headerReference w:type=\"default\" r:id=\"" + pkg.getMainDocumentPart().addTargetPart(hp).getId() + "\"/>";
		}
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>"
				+ body + "<w:sectPr>" + refs + "<w:pgSz w:w=\"12240\" w:h=\"15840\"/>"
				+ "<w:pgMar w:top=\"2160\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"720\" w:footer=\"720\"/>"
				+ "</w:sectPr></w:body></w:document>"));
		pkg.getMainDocumentPart().getDocumentSettingsPart(true).setCompatibilityMode(15);
		return pkg;
	}

	private static String foString(String header, String body, int flags) throws Exception {
		Docx4jProperties.setProperty(MEASURED, "true"); // no extent pre-pass: the FO is all that is read
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg(header, body));
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, flags);
		return out.toString("UTF-8");
	}

	/** The drawings' holders at the start of the block holding the "Text" run, in FO order: S for the shape, else the
	 *  box's text's first letter. */
	private static String order(String fo) throws Exception {
		org.w3c.dom.Document doc = XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(fo.getBytes("UTF-8")));
		NodeList blocks = doc.getElementsByTagNameNS(FO, "block");
		Element para = null;
		for (int i = 0; i < blocks.getLength() && para == null; i++) {
			Element b = (Element) blocks.item(i);
			for (Node n = b.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (n.getNodeType() == Node.TEXT_NODE && n.getNodeValue().contains("Text")) para = b;
				if (n instanceof Element && "inline".equals(n.getLocalName()) && n.getTextContent().contains("Text")) para = b;
			}
		}
		StringBuilder sb = new StringBuilder();
		for (Node n = para.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element) || !"block-container".equals(n.getLocalName())) continue;
			String t = n.getTextContent().trim();
			sb.append(t.isEmpty() ? "S" : t.substring(0, 1));
		}
		return sb.toString();
	}

	private static String route(int flags) {
		return flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT" : "visitor";
	}

	/** 42148810f2's header: the band lowest, then the boxes, in the docx in that order too. */
	@Test
	public void aHeadersBandUnderItsTextBoxes() throws Exception {
		String header = "<w:p>" + anchor(251655168L, true, 0, null) + anchor(251656192L, true, 31, "Alpha")
				+ anchor(251657216L, true, 52, "Bravo") + "<w:r><w:t>Text</w:t></w:r></w:p>";
		for (int flags : ROUTES) {
			String fo = foString(header, "<w:p><w:r><w:t>body</w:t></w:r></w:p>", flags);
			assertEquals(route(flags), "SAB", order(fo));
			assertFalse(route(flags), fo.contains("docx4j-paint"));
			assertFalse(route(flags), fo.contains("docx4j-anchor-z"));
		}
	}

	/** The order is relativeHeight's, not the docx's. */
	@Test
	public void byRelativeHeightNotDocumentOrder() throws Exception {
		String body = "<w:p>" + anchor(251657216L, true, 120, "Bravo") + anchor(251656192L, true, 100, "Alpha")
				+ anchor(251655168L, true, 90, null) + "<w:r><w:t>Text</w:t></w:r></w:p>";
		for (int flags : ROUTES) {
			assertEquals(route(flags), "SAB", order(foString(null, body, flags)));
		}
	}

	/** A drawing in front of the text over one behind it, whatever their relativeHeights: the box in front, though
	 *  lower, after the shape behind. */
	@Test
	public void inFrontOverBehind() throws Exception {
		String body = "<w:p>" + anchor(251655168L, false, 100, "Alpha") + anchor(251659999L, true, 90, null)
				+ "<w:r><w:t>Text</w:t></w:r></w:p>";
		for (int flags : ROUTES) {
			assertEquals(route(flags), "SA", order(foString(null, body, flags)));
		}
	}
}
