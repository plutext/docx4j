/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;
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
		WordLayoutFixups.regionShapeObstaclesForTest = null;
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

	/** Word's page of rounds cr086-phase4a and 4b (A4, 72 pt margins, the header and footer at 35.4 pt), in this mode. */
	private static WordprocessingMLPackage pkg(String header, String footer, int mode) throws Exception {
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
		return pkg;
	}

	/** Its FO, mode 12 as Word's probes are unless stated (from mode 15 a header's shape is in its flow, below). */
	private static org.w3c.dom.Document fo(String header, String footer, int flags) throws Exception {
		return fo(header, footer, flags, 12);
	}

	private static org.w3c.dom.Document fo(String header, String footer, int flags, int mode) throws Exception {
		Docx4jProperties.setProperty(MEASURED, "true"); // no extent pre-pass: the FO is all that is read
		WordprocessingMLPackage pkg = pkg(header, footer, mode);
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

	// --------------------------------------------- CR-086 phase 4c: from mode 15, in the region's flow (findings 17)

	/** The static content's empty reservations (a block-container holding only an empty block), their heights. */
	private static java.util.List<String> reservations(org.w3c.dom.Document doc) {
		java.util.List<String> found = new java.util.ArrayList<String>();
		NodeList all = doc.getElementsByTagNameNS(FO, "block-container");
		for (int i = 0; i < all.getLength(); i++) {
			Element c = (Element) all.item(i);
			// emptyBox's form: one empty block of a 0.1pt font
			NodeList inside = c.getElementsByTagNameNS("*", "*");
			if (inside.getLength() != 1 || !"0.1pt".equals(((Element) inside.item(0)).getAttribute("font-size"))) continue;
			for (org.w3c.dom.Node n = c; n instanceof Element; n = n.getParentNode()) {
				if (FO.equals(n.getNamespaceURI()) && "static-content".equals(n.getLocalName())) found.add(c.getAttribute("height"));
			}
		}
		return found;
	}

	/** A positioned container in the static content, or null. */
	private static Element positionedIn(org.w3c.dom.Document doc) {
		NodeList all = doc.getElementsByTagNameNS(FO, "block-container");
		for (int i = 0; i < all.getLength(); i++) {
			Element c = (Element) all.item(i);
			if (c.getAttribute("absolute-position").length() == 0) continue;
			for (org.w3c.dom.Node n = c; n instanceof Element; n = n.getParentNode()) {
				if (FO.equals(n.getNamespaceURI()) && "static-content".equals(n.getLocalName())) return c;
			}
		}
		return null;
	}

	/** From mode 15 a header's VML box, group and DrawingML shape at the header's top move the header's text below them
	 *  (p4a-51, p4d-02, 13, p4b-21): positioned, not marked, their band reserved in the header (the group's distance
	 *  below included), with the renderer's hook or without it. */
	@Test
	public void aMode15HeadersShapesAreInTheHeadersFlow() throws Exception {
		for (int flags : ROUTES) {
			for (boolean on : new boolean[] { true, false }) {
				String at = route(flags) + (on ? "" : ", without the hook");
				WordLayoutFixups.regionWrappedShapesForTest = on;
				org.w3c.dom.Document box = fo(vmlBox("topAndBottom", "54") + TEXT, null, flags, 15);
				assertNull(at, marked(box));
				assertEquals(at, "absolute", positionedIn(box).getAttribute("absolute-position"));
				assertEquals(at, java.util.Collections.singletonList("54pt"), reservations(box));
				org.w3c.dom.Document group = fo(GROUP + TEXT, null, flags, 15);
				assertNull(at, marked(group));
				assertEquals(at, java.util.Collections.singletonList("66pt"), reservations(group));
				org.w3c.dom.Document shape = fo(DML + TEXT, null, flags, 15);
				assertNull(at, marked(shape));
				assertEquals(at, java.util.Collections.singletonList("54pt"), reservations(shape));
			}
		}
	}

	/** From mode 15 a footer's 200 pt box isn't moved up onto the page: the footer's line goes below it, the footer
	 *  growing up (p4d-16, 17): positioned at its paragraph's top, its band reserved in the footer, not marked. */
	@Test
	public void aMode15FootersBoxIsInTheFootersFlow() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.regionWrappedShapesForTest = true;
			org.w3c.dom.Document doc = fo(null, vmlBox("topAndBottom", "200"), flags, 15);
			assertNull(route(flags), marked(doc));
			assertEquals(route(flags), "absolute", positionedIn(doc).getAttribute("absolute-position"));
			assertEquals(route(flags), java.util.Collections.singletonList("200pt"), reservations(doc));
		}
	}

	/** A DrawingML shape in a paragraph of its own, as the extent pre-pass's copy (Apache FOP's route) has it: below
	 *  mode 15 taken out (Word doesn't size the region round it, 17.1.0); from mode 15 kept where the fixups reserve
	 *  its band (wrapped top and bottom, or square at least 0.6 of the column wide, relative to its paragraph, no taller
	 *  than the page's body). */
	@Test
	public void thePrePassKeepsAMode15HeadersWrappedDrawing() throws Exception {
		String narrow = DML.replace("<wp:wrapTopAndBottom/>", "<wp:wrapSquare wrapText=\"bothSides\"/>")
				.replace("cx=\"5731510\"", "cx=\"1828800\"");
		String square = DML.replace("<wp:wrapTopAndBottom/>", "<wp:wrapSquare wrapText=\"bothSides\"/>");
		String page = DML.replace("relativeFrom=\"paragraph\"", "relativeFrom=\"page\"");
		String tall = DML.replace("cy=\"685800\"", "cy=\"10160000\""); // 800pt, the body 697.9
		Object[][] cases = { { DML, 12, false }, { DML, 15, true }, { square, 15, true }, { narrow, 15, false },
				{ page, 15, false }, { tall, 15, false } };
		for (Object[] c : cases) {
			WordprocessingMLPackage pkg = pkg((String) c[0] + TEXT, null, (Integer) c[1]);
			FOPAreaTreeHelper.dropFloatingDrawingsFromHeadersFooters(pkg);
			HeaderPart hp = (HeaderPart) pkg.getParts().get(new PartName("/word/header1.xml"));
			boolean kept = XmlUtils.marshaltoString(hp.getJaxbElement()).contains("wp:anchor")
					|| XmlUtils.marshaltoString(hp.getJaxbElement()).contains(":anchor ");
			assertEquals(c[1] + " " + ((String) c[0]).substring(((String) c[0]).indexOf("<wp:wrap"), ((String) c[0]).indexOf("<wp:docPr")),
					c[2], kept);
		}
	}

	// ------------------- from mode 15, a shape placed on the page (the bench's 8f36ed144a and its reduced variants)

	/** The DrawingML shape placed on the page, its top at {@code top} points, {@code height} high. */
	private static String onThePage(String dml, double top, double height) {
		return dml.replace("<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset>",
				"<wp:positionV relativeFrom=\"page\"><wp:posOffset>" + Math.round(top * 12700) + "</wp:posOffset>")
				.replace("cy=\"685800\"", "cy=\"" + Math.round(height * 12700) + "\"");
	}

	/** The positioned container the footer's text is set in ({@code absolute}), or null where it is in the flow. */
	private static Element placedText(org.w3c.dom.Document doc) {
		NodeList all = doc.getElementsByTagNameNS(FO, "block");
		for (int i = 0; i < all.getLength(); i++) {
			Element b = (Element) all.item(i);
			if (!b.getTextContent().contains("Footer text")) continue;
			for (org.w3c.dom.Node n = b.getParentNode(); n instanceof Element; n = n.getParentNode()) {
				if ("block-container".equals(n.getLocalName()) && "absolute".equals(((Element) n).getAttribute("absolute-position"))) {
					return (Element) n;
				}
			}
		}
		return null;
	}

	/**
	 * From mode 15 a footer's wrapped shape placed on the page, wide (round regionshape, Word for Mac; the bench's
	 * 8f36ed144a): Word lays the footer's lines round it in three passes, the body ending where the second puts the
	 * footer's top and the lines set where the third puts them.  A shape from 760 (the margin's foot 769.9, the
	 * footer's 806.5): the footer is given a height of more than the 36.6 the margin leaves it, which ends the body
	 * above the margin's foot, and its paragraphs are set in positioned containers; square as top and bottom.  Not
	 * wrapped, or narrow enough for text beside it: nothing.  The shape stays fixed on the page.
	 */
	@Test
	public void aMode15FootersShapeOnThePageMovesTheBodysFoot() throws Exception {
		String footerText = "<w:p><w:r><w:t>Footer text</w:t></w:r></w:p>";
		String square = DML.replace("<wp:wrapTopAndBottom/>", "<wp:wrapSquare wrapText=\"bothSides\"/>");
		for (int flags : ROUTES) {
			for (boolean on : new boolean[] { true, false }) {
				String at = route(flags) + (on ? "" : ", without the hook");
				WordLayoutFixups.regionWrappedShapesForTest = on;
				org.w3c.dom.Document doc = fo(null, onThePage(DML, 760, 54) + footerText, flags, 15);
				assertNull(at, marked(doc));
				assertTrue(at + ": the shape fixed on the page", XmlUtils.w3CDomNodeToString(doc).contains("absolute-position=\"fixed\""));
				java.util.List<String> reserved = reservations(doc);
				assertEquals(at, 1, reserved.size());
				assertTrue(at + ": " + reserved, WordLayoutFixups.lengthPt(reserved.get(0)) > 36.6 + 10);
				assertNotNull(at + ": the text placed", placedText(doc));
				assertEquals(at + ": square", reserved, reservations(fo(null, onThePage(square, 760, 54) + footerText, flags, 15)));
				// not wrapped; narrow and square
				org.w3c.dom.Document none = fo(null, onThePage(DML.replace("<wp:wrapTopAndBottom/>", "<wp:wrapNone/>"), 760, 54) + footerText, flags, 15);
				assertEquals(at + ": not wrapped", 0, reservations(none).size());
				assertNull(at + ": not wrapped", placedText(none));
				assertEquals(at + ": narrow", 0, reservations(fo(null, onThePage(square.replace("cx=\"5731510\"", "cx=\"1828800\""), 760, 54)
						+ footerText, flags, 15)).size());
			}
		}
	}

	/**
	 * Where the shape's band lies across the body's foot (769.9 here: a shape from 740 to 770) the body ends at the
	 * band's top: the footer is 66.5 high (806.5 less 740).  A band wholly above the body's foot (700 to 754) is an
	 * obstacle in the body, not the footer's: nothing is reserved and the footer's text is in the flow.
	 */
	@Test
	public void aMode15FootersShapeOnThePageAcrossTheBodysFoot() throws Exception {
		String footerText = "<w:p><w:r><w:t>Footer text</w:t></w:r></w:p>";
		for (int flags : ROUTES) {
			WordLayoutFixups.regionWrappedShapesForTest = true;
			org.w3c.dom.Document across = fo(null, onThePage(DML, 740, 30) + footerText, flags, 15);
			assertEquals(route(flags), java.util.Collections.singletonList("66.5pt"), reservations(across));
			assertNotNull(route(flags), placedText(across));
			org.w3c.dom.Document above = fo(null, onThePage(DML, 700, 54) + footerText, flags, 15);
			assertEquals(route(flags) + ": above the body's foot", 0, reservations(above).size());
			assertNull(route(flags), placedText(above));
		}
	}

	/** A header's shape placed on the page is as one placed against its paragraph at that height: at the header's top
	 *  (35.4 here) the header's text goes below it, the band reserved at the paragraph's top; the shape stays fixed. */
	@Test
	public void aMode15HeadersShapeOnThePage() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.regionWrappedShapesForTest = true;
			org.w3c.dom.Document doc = fo(onThePage(DML, 35.4, 54) + TEXT, null, flags, 15);
			assertNull(route(flags), marked(doc));
			assertEquals(route(flags), "fixed", positionedIn(doc).getAttribute("absolute-position"));
			assertEquals(route(flags), java.util.Collections.singletonList("54pt"), reservations(doc));
		}
	}

	// ------------------- a header's or footer's shape in the body's area: an obstacle to the body's lines (rf06, regionobst)

	private static final String FOOTER_TEXT = "<w:p><w:r><w:t>Footer text</w:t></w:r></w:p>";
	private static final String SQUARE = DML.replace("<wp:wrapTopAndBottom/>", "<wp:wrapSquare wrapText=\"bothSides\"/>");
	private static final String NARROW = SQUARE.replace("cx=\"5731510\"", "cx=\"1270000\""); // 100pt

	/** The DrawingML shape {@code offset} points from its paragraph's top, {@code height} high. */
	private static String fromItsParagraph(String dml, double offset, double height) {
		return dml.replace("<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset>",
				"<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>" + Math.round(offset * 12700) + "</wp:posOffset>")
				.replace("cy=\"685800\"", "cy=\"" + Math.round(height * 12700) + "\"");
	}

	/**
	 * A footer's wrapped shape wholly above the body's foot (round regionshape's rf06, 720 to 750 with the margin's foot
	 * at 769.9; round regionobst's ro01 to ro08, 400 to 450) is an obstacle to the body's lines on every page, as the
	 * same shape anchored in the body is on its own: on a renderer which makes it one (region-shape-obstacles) it stays
	 * fixed where it was and carries {@code fox:wrap}, its sides and its distances; the footer reserves nothing and its
	 * text stays in the flow.  Square, top and bottom, and narrow alike; modes 12 and 15.  Not wrapped: no marker.
	 * Without the renderer's hook: no marker, as before.
	 */
	@Test
	public void aFootersShapeAboveTheBodysFootIsAnObstacle() throws Exception {
		for (int flags : ROUTES) {
			for (int mode : new int[] { 12, 15 }) {
				String at = route(flags) + ", mode " + mode;
				WordLayoutFixups.regionShapeObstaclesForTest = true;
				org.w3c.dom.Document doc = fo(null, onThePage(SQUARE, 720, 30) + FOOTER_TEXT, flags, mode);
				Element m = marked(doc);
				assertNotNull(at, m);
				assertEquals(at, "square", m.getAttributeNS(FOX, "wrap"));
				assertEquals(at, "both", m.getAttributeNS(FOX, "wrap-sides"));
				assertEquals(at, "0pt 0pt 9pt 9pt", m.getAttributeNS(FOX, "wrap-distances"));
				assertEquals(at, "fixed", m.getAttribute("absolute-position"));
				assertEquals(at, 720, WordLayoutFixups.lengthPt(m.getAttribute("top")), 0.01);
				assertEquals(at, 30, WordLayoutFixups.lengthPt(m.getAttribute("height")), 0.01);
				assertEquals(at, 0, reservations(doc).size());
				assertNull(at, placedText(doc));

				Element tb = marked(fo(null, onThePage(DML, 400, 50) + FOOTER_TEXT, flags, mode));
				assertNotNull(at + ": top and bottom", tb);
				assertEquals(at, "top-and-bottom", tb.getAttributeNS(FOX, "wrap"));
				assertEquals(at, "", tb.getAttributeNS(FOX, "wrap-sides"));

				Element narrow = marked(fo(null, onThePage(NARROW, 400, 50) + FOOTER_TEXT, flags, mode));
				assertNotNull(at + ": narrow", narrow);
				assertEquals(at, "square", narrow.getAttributeNS(FOX, "wrap"));
				assertEquals(at, 100, WordLayoutFixups.lengthPt(narrow.getAttribute("width")), 0.01);

				assertNull(at + ": not wrapped", marked(fo(null,
						onThePage(DML.replace("<wp:wrapTopAndBottom/>", "<wp:wrapNone/>"), 720, 30) + FOOTER_TEXT, flags, mode)));

				WordLayoutFixups.regionShapeObstaclesForTest = false;
				org.w3c.dom.Document without = fo(null, onThePage(SQUARE, 720, 30) + FOOTER_TEXT, flags, mode);
				assertNull(at + ", without the hook", marked(without));
				assertEquals(at + ", without the hook", "fixed", positionedIn(without).getAttribute("absolute-position"));
			}
		}
	}

	/**
	 * A footer's shape placed against its paragraph, far above it (ro13: 391.85pt above the footer's line, which is at
	 * 791.85, so from 400 to 450): the same obstacle, positioned from its paragraph as it was.
	 */
	@Test
	public void aFootersShapeFarAboveItsParagraphIsAnObstacle() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.regionShapeObstaclesForTest = true;
			org.w3c.dom.Document doc = fo(null, fromItsParagraph(SQUARE, -391.85, 50) + FOOTER_TEXT, flags, 15);
			Element m = marked(doc);
			assertNotNull(route(flags), m);
			assertEquals(route(flags), "absolute", m.getAttribute("absolute-position"));
			assertEquals(route(flags), -391.85, WordLayoutFixups.lengthPt(m.getAttribute("top")), 0.01);
			assertEquals(route(flags), 0, reservations(doc).size());
			// at its paragraph's top it is the footer's own (regionBand), as before
			assertNull(route(flags), marked(fo(null, fromItsParagraph(SQUARE, 0, 30) + FOOTER_TEXT, flags, 15)));
		}
	}

	/**
	 * Across the body's foot: a wide shape (740 to 770; rf07) ends the body at its top through the footer's height, as
	 * before, and carries no marker; a square one narrow enough for text beside it (750 to 790, ro18; rf09) has the
	 * body's lines beside it down to the margin's foot, so it is the obstacle.  One wholly below the body's foot (780 to
	 * 800, narrow) is not in the body's area: nothing.
	 */
	@Test
	public void aFootersShapeAcrossTheBodysFoot() throws Exception {
		for (int flags : ROUTES) {
			WordLayoutFixups.regionShapeObstaclesForTest = true;
			org.w3c.dom.Document wide = fo(null, onThePage(SQUARE, 740, 30) + FOOTER_TEXT, flags, 15);
			assertNull(route(flags), marked(wide));
			assertEquals(route(flags), java.util.Collections.singletonList("66.5pt"), reservations(wide));
			org.w3c.dom.Document narrow = fo(null, onThePage(NARROW, 750, 40) + FOOTER_TEXT, flags, 15);
			assertNotNull(route(flags), marked(narrow));
			assertEquals(route(flags), "both", marked(narrow).getAttributeNS(FOX, "wrap-sides"));
			assertEquals(route(flags), 0, reservations(narrow).size());
			assertNull(route(flags) + ": below the body's foot", marked(fo(null, onThePage(NARROW, 780, 20) + FOOTER_TEXT, flags, 15)));
			WordLayoutFixups.regionShapeObstaclesForTest = false;
			assertNull(route(flags) + ", without the hook", marked(fo(null, onThePage(NARROW, 750, 40) + FOOTER_TEXT, flags, 15)));
		}
	}

	/**
	 * A header's shape below the body's top (ro11, 400 to 450 on the page; ro14, 364.6 below its paragraph; p4b-08 in
	 * mode 12) is the same obstacle: marked, and from mode 15 its band is no longer reserved in the header, which put
	 * the whole body below it.  Without the renderer's hook the reservation stays, as before.  One at the header's top
	 * (35.4, above the body's top at 72) is the header's own, as before: its text below it, no marker.
	 */
	@Test
	public void aHeadersShapeBelowTheBodysTopIsAnObstacle() throws Exception {
		for (int flags : ROUTES) {
			for (int mode : new int[] { 12, 15 }) {
				String at = route(flags) + ", mode " + mode;
				WordLayoutFixups.regionShapeObstaclesForTest = true;
				org.w3c.dom.Document doc = fo(onThePage(SQUARE, 400, 50) + TEXT, null, flags, mode);
				Element m = marked(doc);
				assertNotNull(at, m);
				assertEquals(at, "fixed", m.getAttribute("absolute-position"));
				assertEquals(at, 400, WordLayoutFixups.lengthPt(m.getAttribute("top")), 0.01);
				assertEquals(at, 0, reservations(doc).size());
				org.w3c.dom.Document para = fo(fromItsParagraph(DML, 364.6, 50) + TEXT, null, flags, mode);
				assertNotNull(at + ": from its paragraph", marked(para));
				assertEquals(at, "top-and-bottom", marked(para).getAttributeNS(FOX, "wrap"));
				assertEquals(at, "absolute", marked(para).getAttribute("absolute-position"));
				assertEquals(at, 0, reservations(para).size());
			}
			WordLayoutFixups.regionShapeObstaclesForTest = true;
			org.w3c.dom.Document top = fo(onThePage(DML, 35.4, 54) + TEXT, null, flags, 15);
			assertNull(route(flags) + ": at the header's top", marked(top));
			assertEquals(route(flags), java.util.Collections.singletonList("54pt"), reservations(top));
			WordLayoutFixups.regionShapeObstaclesForTest = false;
			org.w3c.dom.Document without = fo(onThePage(SQUARE, 400, 50) + TEXT, null, flags, 15);
			assertNull(route(flags) + ", without the hook", marked(without));
			assertEquals(route(flags) + ", without the hook", 1, reservations(without).size());
		}
	}

	/** A VML text box in a footer, placed on the page above the body's foot: the obstacle too, marked as a header's box
	 *  which reaches the body is.  In a table cell: not (Word doesn't clear a box in a header table's cell, p4b-18). */
	@Test
	public void aFootersVmlBoxAboveTheBodysFootIsAnObstacle() throws Exception {
		String box = vmlBox("topAndBottom", "50").replace("margin-top:0pt", "margin-top:400pt")
				.replace("mso-position-vertical-relative:text", "mso-position-vertical-relative:page");
		String inCell = "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"9026\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"9026\" w:type=\"dxa\"/></w:tcPr>" + box + "</w:tc></w:tr></w:tbl>";
		for (int flags : ROUTES) {
			for (int mode : new int[] { 12, 15 }) {
				String at = route(flags) + ", mode " + mode;
				WordLayoutFixups.regionShapeObstaclesForTest = true;
				Element m = marked(fo(null, box + FOOTER_TEXT, flags, mode));
				assertNotNull(at, m);
				assertEquals(at, "top-and-bottom", m.getAttributeNS(FOX, "wrap"));
				assertEquals(at, "fixed", m.getAttribute("absolute-position"));
				assertNull(at + ": in a cell", marked(fo(null, inCell + FOOTER_TEXT, flags, mode)));
				WordLayoutFixups.regionShapeObstaclesForTest = false;
				assertNull(at + ", without the hook", marked(fo(null, box + FOOTER_TEXT, flags, mode)));
			}
		}
	}
}
