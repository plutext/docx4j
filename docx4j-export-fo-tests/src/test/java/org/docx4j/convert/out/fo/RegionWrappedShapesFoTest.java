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
 * A header's or footer's wrapped shape, by both routes (CR-086 phase 4b; findings 13.2 to 13.4 and 15): on fop/CR-048's
 * renderer (region-wrapped-shapes) it is positioned, taking no room in its region, and marked with {@code fox:wrap}, which
 * the renderer reads to keep the body clear of its band; a footer's that would run off the page is moved up onto it, fixed
 * with its foot at the page's.  VML text boxes and groups and DrawingML shapes alike.  The capability is the fork's, absent
 * on this classpath, so it is switched through {@code WordLayoutFixups.regionWrappedShapesForTest}.
 */
public class RegionWrappedShapesFoTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" "
			+ "xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\" "
			+ "xmlns:w10=\"urn:schemas-microsoft-com:office:word\" "
			+ "xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" "
			+ "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" "
			+ "xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final String FOX = "http://xmlgraphics.apache.org/fop/extensions";
	private static final int[] ROUTES = { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL };
	private static final String MEASURED = "docx4j.convert.out.fo.measuredRegionExtents";

	@After
	public void reset() {
		WordLayoutFixups.regionWrappedShapesForTest = null;
		Docx4jProperties.getProperties().remove(MEASURED);
	}

	private static final String TEXT = "<w:p><w:r><w:t>Header text</w:t></w:r></w:p>";

	/** p4a-10's VML text box, 451.3 by {@code h} pt at its paragraph's top, wrapped {@code wrap}. */
	private static String vmlBox(String wrap, String h) {
		return "<w:p><w:r><w:pict><v:shapetype id=\"_x0000_t202\" coordsize=\"21600,21600\" o:spt=\"202\""
				+ " path=\"m,l,21600r21600,l21600,xe\"><v:stroke joinstyle=\"miter\"/><v:path gradientshapeok=\"t\""
				+ " o:connecttype=\"rect\"/></v:shapetype><v:shape id=\"b\" type=\"#_x0000_t202\" style=\"position:absolute;"
				+ "margin-left:0;margin-top:0pt;width:451.3pt;height:" + h + "pt;z-index:1;mso-position-horizontal-relative:text;"
				+ "mso-position-vertical-relative:text\" fillcolor=\"#FFFF99\" strokeweight=\".5pt\"><v:textbox><w:txbxContent>"
				+ "<w:p><w:r><w:t>Box</w:t></w:r></w:p></w:txbxContent></v:textbox><w10:wrap type=\"" + wrap + "\"/></v:shape>"
				+ "</w:pict></w:r></w:p>";
	}

	/** A VML group 451.3 by 54 pt at its paragraph's top, wrapped top and bottom, 12 pt below it. */
	private static final String GROUP = "<w:p><w:r><w:pict><v:group style=\"position:absolute;margin-left:0;margin-top:0;"
			+ "width:451.3pt;height:54pt;z-index:1;mso-wrap-distance-bottom:12pt;mso-position-horizontal-relative:text;"
			+ "mso-position-vertical-relative:text\" coordsize=\"1000,500\"><v:rect style=\"position:absolute;left:0;top:0;"
			+ "width:1000;height:500\" fillcolor=\"red\"/><w10:wrap type=\"topAndBottom\"/></v:group></w:pict></w:r></w:p>";

	/** p4a-12's DrawingML shape, 451.3 by 54 pt at its paragraph's top, wrapped top and bottom. */
	private static final String DML = "<w:p><w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"114300\" distR=\"114300\""
			+ " simplePos=\"0\" relativeHeight=\"251659276\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\">"
			+ "<wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
			+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
			+ "<wp:extent cx=\"5731510\" cy=\"685800\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/><wp:wrapTopAndBottom/>"
			+ "<wp:docPr id=\"12\" name=\"Shape 12\"/><wp:cNvGraphicFramePr/><a:graphic><a:graphicData"
			+ " uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:cNvSpPr/><wps:spPr>"
			+ "<a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"5731510\" cy=\"685800\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/>"
			+ "</a:prstGeom><a:solidFill><a:srgbClr val=\"FFFF99\"/></a:solidFill><a:ln w=\"6350\"><a:solidFill>"
			+ "<a:srgbClr val=\"000000\"/></a:solidFill></a:ln></wps:spPr><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic>"
			+ "</wp:anchor></w:drawing></w:r></w:p>";

	/** The FO of Word's page of rounds cr086-phase4a and 4b (A4, 72 pt margins, the header and footer at 35.4 pt). */
	private static org.w3c.dom.Document fo(String header, String footer, int flags) throws Exception {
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
		// mode 12, as Word's probes are: from mode 15 a header's box is placed as before
		pkg.getMainDocumentPart().getDocumentSettingsPart(true).setCompatibilityMode(12);
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	private static org.w3c.dom.Document fo(boolean on, String header, String footer, int flags) throws Exception {
		WordLayoutFixups.regionWrappedShapesForTest = on;
		return fo(header, footer, flags);
	}

	/** The container in the static content carrying fox:wrap, or null; there is at most one. */
	private static Element marked(org.w3c.dom.Document doc) {
		Element found = null;
		NodeList all = doc.getElementsByTagNameNS(FO, "block-container");
		for (int i = 0; i < all.getLength(); i++) {
			Element c = (Element) all.item(i);
			if (c.getAttributeNS(FOX, "wrap").length() == 0) continue;
			for (org.w3c.dom.Node n = c; n instanceof Element; n = n.getParentNode()) {
				if (FO.equals(n.getNamespaceURI()) && "static-content".equals(n.getLocalName())) {
					assertNull("one", found);
					found = c;
				}
			}
		}
		return found;
	}

	private static String route(int flags) {
		return flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT" : "visitor";
	}

	/** A VML text box in a header (p4a-10): positioned at its paragraph's top, its inset in, and marked; the header's
	 *  text where it would be.  Square too (p4a-44). */
	@Test
	public void aHeadersVmlBoxIsMarked() throws Exception {
		for (int flags : ROUTES) {
			Element box = marked(fo(true, vmlBox("topAndBottom", "54") + TEXT, null, flags));
			assertNotNull(route(flags), box);
			assertEquals(route(flags), "absolute", box.getAttribute("absolute-position"));
			assertEquals(route(flags), "top-and-bottom", box.getAttributeNS(FOX, "wrap"));
			assertEquals(route(flags), "0pt 0pt 9pt 9pt", box.getAttributeNS(FOX, "wrap-distances"));
			assertEquals(route(flags), "0pt", ((Element) box.getParentNode()).getAttribute("height"));
			Element square = marked(fo(true, vmlBox("square", "54") + TEXT, null, flags));
			assertEquals(route(flags), "square", square.getAttributeNS(FOX, "wrap"));
			assertEquals(route(flags), "both", square.getAttributeNS(FOX, "wrap-sides"));
			assertEquals(route(flags) + ": VML's 9pt either side", "0pt 0pt 9pt 9pt", square.getAttributeNS(FOX, "wrap-distances"));
			assertNull(route(flags) + ": without the hook", marked(fo(false, vmlBox("topAndBottom", "54") + TEXT, null, flags)));
		}
	}

	/** A VML group in a header: as one not wrapped, as before, so taking no room in the region, and marked with its own
	 *  wrap and distances. */
	@Test
	public void aHeadersVmlGroupIsMarked() throws Exception {
		for (int flags : ROUTES) {
			Element group = marked(fo(true, GROUP + TEXT, null, flags));
			assertNotNull(route(flags), group);
			assertEquals(route(flags), "top-and-bottom", group.getAttributeNS(FOX, "wrap"));
			assertEquals(route(flags), "0pt 12pt 9pt 9pt", group.getAttributeNS(FOX, "wrap-distances"));
			assertNull(route(flags) + ": without the hook", marked(fo(false, GROUP + TEXT, null, flags)));
		}
	}

	/** A DrawingML shape in a header (p4a-12). */
	@Test
	public void aHeadersDrawingMLShapeIsMarked() throws Exception {
		for (int flags : ROUTES) {
			Element shape = marked(fo(true, DML + TEXT, null, flags));
			assertNotNull(route(flags), shape);
			assertEquals(route(flags), "absolute", shape.getAttribute("absolute-position"));
			assertEquals(route(flags), "top-and-bottom", shape.getAttributeNS(FOX, "wrap"));
		}
	}

	/** A footer's VML box 200 pt high at its paragraph's top (p4a-40): moved up onto the page, its foot at the page's
	 *  (841.9 - 200 = 641.9, its inset in), fixed, and marked. */
	@Test
	public void aFootersBoxIsMovedUpOntoThePage() throws Exception {
		for (int flags : ROUTES) {
			Element box = marked(fo(true, null, vmlBox("topAndBottom", "200"), flags));
			assertNotNull(route(flags), box);
			assertEquals(route(flags), "fixed", box.getAttribute("absolute-position"));
			assertEquals(route(flags), 641.9 + WordLayoutFixups.lengthPt(box.getAttribute("padding-top")),
					WordLayoutFixups.lengthPt(box.getAttribute("top")), 0.01);
		}
	}
}
