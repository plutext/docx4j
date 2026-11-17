/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.After;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * A DrawingML shape in the body, anchored in its paragraph and wrapped top and bottom, by both routes, on fork
 * fop/CR-050's renderer (anchored-drawing-band): marked as a band Word places, and where its anchor says
 * allowOverlap="0", {@code docx4j:allow-overlap="0"}.  The capabilities are the fork's, absent or partial on this
 * classpath, so they are switched through WordLayoutFixups' test switches.
 */
public class AnchoredDrawingBandFoTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" "
			+ "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" "
			+ "xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final String FOX = "http://xmlgraphics.apache.org/fop/extensions";
	private static final int[] ROUTES = { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL };

	@After
	public void reset() {
		WordLayoutFixups.anchoredBandForTest = null;
		WordLayoutFixups.obstaclesForTest = null;
		WordLayoutFixups.lineSegmentsForTest = null;
	}

	/** A shape 200 by 100 pt at its paragraph's top, wrapped top and bottom, allowOverlap as given. */
	private static String shape(String allowOverlap) {
		return "<w:p><w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\""
				+ " relativeHeight=\"251659276\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"" + allowOverlap + "\">"
				+ "<wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"2540000\" cy=\"1270000\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/><wp:wrapTopAndBottom/>"
				+ "<wp:docPr id=\"1\" name=\"Shape 1\"/><wp:cNvGraphicFramePr/><a:graphic><a:graphicData"
				+ " uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:cNvSpPr/><wps:spPr>"
				+ "<a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"2540000\" cy=\"1270000\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/>"
				+ "</a:prstGeom><a:solidFill><a:srgbClr val=\"FFFF99\"/></a:solidFill></wps:spPr><wps:bodyPr/></wps:wsp>"
				+ "</a:graphicData></a:graphic></wp:anchor></w:drawing></w:r><w:r><w:t>Anchor paragraph.</w:t></w:r></w:p>";
	}

	private static org.w3c.dom.Document fo(String allowOverlap, int flags) throws Exception {
		WordLayoutFixups.anchoredBandForTest = true;
		WordLayoutFixups.obstaclesForTest = true;
		WordLayoutFixups.lineSegmentsForTest = true;
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>"
				+ "<w:p><w:r><w:t>Plain line.</w:t></w:r></w:p>" + shape(allowOverlap) + "<w:sectPr/></w:body></w:document>"));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	/** The one positioned container carrying fox:wrap */
	private static Element band(org.w3c.dom.Document doc) {
		Element found = null;
		NodeList all = doc.getElementsByTagNameNS(FO, "block-container");
		for (int i = 0; i < all.getLength(); i++) {
			Element c = (Element) all.item(i);
			if (c.getAttributeNS(FOX, "wrap").length() > 0) {
				assertEquals("one", null, found);
				found = c;
			}
		}
		return found;
	}

	/** A docx4j: attribute by its local name, whatever the extension namespace is; null where absent. */
	private static String attr(Element el, String local) {
		org.w3c.dom.NamedNodeMap m = el.getAttributes();
		for (int i = 0; i < m.getLength(); i++) {
			org.w3c.dom.Node a = m.item(i);
			if (local.equals(a.getLocalName()) && !FOX.equals(a.getNamespaceURI())) return a.getNodeValue();
		}
		return null;
	}

	@Test
	public void aShapeAllowingNoOverlapSaysSo() throws Exception {
		WordLayoutOn.assume();
		for (int flags : ROUTES) {
			String route = flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT" : "visitor";
			Element band = band(fo("0", flags));
			assertNotNull(route, band);
			assertEquals(route, "top-and-bottom", band.getAttributeNS(FOX, "wrap"));
			assertEquals(route, "word", attr(band, "anchored-band"));
			assertEquals(route, "0", attr(band, "allow-overlap"));
			Element may = band(fo("1", flags));
			assertNotNull(route, may);
			assertEquals(route, "word", attr(may, "anchored-band"));
			assertEquals(route + ": it may overlap", null, attr(may, "allow-overlap"));
		}
	}
}
