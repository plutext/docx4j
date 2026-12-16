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
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.wml.Document;
import org.docx4j.wml.Hdr;
import org.junit.After;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * A drawing Word wraps square in a header's or footer's table cell has the cell's paragraph laid round it (Word's round
 * floats0 fz52 and fz53: three lines beside a 60 x 40 shape from its right + 9; bench 3cccdeb956's header picture).  On a
 * renderer which lays static content's lines round a marked container (fop/CR-087, {@code static-content-wrap}) it is
 * marked {@code fox:wrap="square"}, positioned in its zero-height holder at the paragraph's start; a VML box or picture
 * and a DrawingML shape alike.  Not without the capability, and not in the body's cells (17.3.9, fop/CR-103 decision
 * 4's trial).  The capability is switched through {@code WordLayoutFixups.staticContentWrapForTest}.
 */
public class RegionCellWrapFoTest {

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
	private static final String LONG = "The quick brown fox jumps over the lazy dog, and the lazy dog lets it, so that this"
			+ " paragraph runs on past the end of its first line and onto a second.";

	@After
	public void reset() {
		WordLayoutFixups.staticContentWrapForTest = null;
		Docx4jProperties.getProperties().remove(MEASURED);
	}

	/** A VML text box 60 x 40 at its paragraph's top left, wrapped square. */
	private static final String VML = "<w:r><w:pict><v:shapetype id=\"_x0000_t202\" coordsize=\"21600,21600\" o:spt=\"202\""
			+ " path=\"m,l,21600r21600,l21600,xe\"><v:stroke joinstyle=\"miter\"/><v:path gradientshapeok=\"t\""
			+ " o:connecttype=\"rect\"/></v:shapetype><v:shape id=\"b\" type=\"#_x0000_t202\" style=\"position:absolute;"
			+ "margin-left:0;margin-top:0;width:60pt;height:40pt;z-index:1;mso-position-horizontal-relative:text;"
			+ "mso-position-vertical-relative:text\" fillcolor=\"#FFFF99\"><v:textbox><w:txbxContent><w:p><w:r><w:t>Box"
			+ "</w:t></w:r></w:p></w:txbxContent></v:textbox><w10:wrap type=\"square\"/></v:shape></w:pict></w:r>";

	/** floats0's fz53: a DrawingML shape 60 x 40 at its column's left, wrapped square. */
	private static final String DML = "<w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"114300\" distR=\"114300\""
			+ " simplePos=\"0\" relativeHeight=\"251659353\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\">"
			+ "<wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
			+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
			+ "<wp:extent cx=\"762000\" cy=\"508000\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/>"
			+ "<wp:wrapSquare wrapText=\"bothSides\"/><wp:docPr id=\"53\" name=\"Shape 53\"/><wp:cNvGraphicFramePr/><a:graphic>"
			+ "<a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:cNvSpPr/>"
			+ "<wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"762000\" cy=\"508000\"/></a:xfrm><a:prstGeom prst=\"rect\">"
			+ "<a:avLst/></a:prstGeom><a:solidFill><a:srgbClr val=\"FFE699\"/></a:solidFill></wps:spPr><wps:bodyPr/></wps:wsp>"
			+ "</a:graphicData></a:graphic></wp:anchor></w:drawing></w:r>";

	/** A two-cell table whose first cell's paragraph opens with the drawing and runs on. */
	private static String cellTable(String drawing) {
		String cell = "<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>";
		return "<w:tbl><w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"4513\"/><w:gridCol w:w=\"4513\"/></w:tblGrid><w:tr>" + cell
				+ "<w:p>" + drawing + "<w:r><w:t>Header cell. " + LONG + "</w:t></w:r></w:p></w:tc>" + cell
				+ "<w:p><w:r><w:t>HB</w:t></w:r></w:p></w:tc></w:tr></w:tbl><w:p><w:r><w:t>After the table.</w:t></w:r></w:p>";
	}

	private static org.w3c.dom.Document fo(String header, String body, int flags) throws Exception {
		Docx4jProperties.setProperty(MEASURED, "true"); // no extent pre-pass: the FO is all that is read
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
				+ body + "<w:sectPr>" + refs + "<w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\"/>"
				+ "</w:sectPr></w:body></w:document>"));
		pkg.getMainDocumentPart().getDocumentSettingsPart(true).setCompatibilityMode(15);
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	/** The block-container carrying fox:wrap, or null; there is at most one. */
	private static Element marked(org.w3c.dom.Document doc) {
		Element found = null;
		NodeList all = doc.getElementsByTagNameNS(FO, "block-container");
		for (int i = 0; i < all.getLength(); i++) {
			Element c = (Element) all.item(i);
			if (c.getAttributeNS(FOX, "wrap").length() == 0) continue;
			assertNull("one", found);
			found = c;
		}
		return found;
	}

	private static String route(int flags) {
		return flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT" : "visitor";
	}

	private static final String BODY = "<w:p><w:r><w:t>body</w:t></w:r></w:p>";

	/** Marked, positioned in a zero-height holder that opens the cell's paragraph, its sides 9 pt. */
	private static void assertMarkedInItsParagraph(String what, Element c) {
		assertNotNull(what, c);
		assertEquals(what, "square", c.getAttributeNS(FOX, "wrap"));
		assertEquals(what, "absolute", c.getAttribute("absolute-position"));
		assertEquals(what, "0pt 0pt 9pt 9pt", c.getAttributeNS(FOX, "wrap-distances"));
		Element holder = (Element) c.getParentNode();
		assertEquals(what, "block-container", holder.getLocalName());
		assertEquals(what, "0pt", holder.getAttribute("height"));
		assertEquals(what, "block", holder.getParentNode().getLocalName());
	}

	@Test
	public void aHeaderCellsVmlBoxIsMarked() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.staticContentWrapForTest = true;
			assertMarkedInItsParagraph("VML " + route(flags), marked(fo(cellTable(VML), BODY, flags)));
		}
	}

	@Test
	public void aHeaderCellsDrawingMLShapeIsMarked() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.staticContentWrapForTest = true;
			assertMarkedInItsParagraph("DML " + route(flags), marked(fo(cellTable(DML), BODY, flags)));
		}
	}

	@Test
	public void notWithoutTheCapability() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.staticContentWrapForTest = false;
			assertNull("VML " + route(flags), marked(fo(cellTable(VML), BODY, flags)));
			assertNull("DML " + route(flags), marked(fo(cellTable(DML), BODY, flags)));
		}
	}

	@Test
	public void notInTheBodysCells() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.staticContentWrapForTest = true;
			assertNull("VML " + route(flags), marked(fo(null, cellTable(VML), flags)));
			assertNull("DML " + route(flags), marked(fo(null, cellTable(DML), flags)));
		}
	}
}
