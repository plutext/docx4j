package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * A floating table (w:tblPr/w:tblpPr), as Word places it (CR-001, measured against
 * Word 365 goldens):
 *
 * <ul>
 * <li>the grid edge goes at w:tblpX within the frame w:horzAnchor names (the page, or
 *   the text column), or where w:tblpXSpec says; measured on the table-floating probe,
 *   Word's first cell text is at margin + tblpX + one cell margin;</li>
 * <li>a vertical position measured from the page (w:vertAnchor="page") or from the
 *   margin box (w:vertAnchor="margin", or any w:tblpYSpec) takes the table out of the
 *   flow into an absolutely positioned container, which is what a Word cover page or a
 *   letterhead needs;</li>
 * <li>w:tblpY against the default w:vertAnchor="text" is an offset from the paragraph
 *   the table is anchored to, and leaves the table in the flow (XSL-FO cannot wrap
 *   text around it), with only the horizontal position applied.</li>
 * </ul>
 *
 * Both FO pathways (the table FO is built in Java for each).
 */
public class FloatingTablePositionTest extends AbstractXSLFOTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String FO_NS = "http://www.w3.org/1999/XSL/Format";

	/** A4 portrait with 1in margins: a 9026 twip (451.3pt) text column, 13958 twips
	 *  (697.9pt) of margin box down the page. */
	private static final String SECT_PR = "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
			+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/></w:sectPr>";

	private static final double COLUMN_PT = (11906 - 2880) / 20.0;
	private static final double TABLE_PT = 4000 / 20.0;

	/** A 4000 twip fixed-layout table carrying the given w:tblpPr. */
	private static String table(String tblpPr) {
		return "<w:tbl><w:tblPr>" + tblpPr + "<w:tblLayout w:type=\"fixed\"/>"
				+ "<w:tblW w:type=\"dxa\" w:w=\"4000\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"2000\"/><w:gridCol w:w=\"2000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"2000\"/></w:tcPr>"
				+ "<w:p><w:r><w:t>one</w:t></w:r></w:p></w:tc>"
				+ "<w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"2000\"/></w:tcPr>"
				+ "<w:p><w:r><w:t>two</w:t></w:r></w:p></w:tc></w:tr></w:tbl>";
	}

	/** the cover-page shape: the floating table opens the flow */
	private static String body(String tblpPr) {
		return table(tblpPr) + "<w:p><w:r><w:t>after</w:t></w:r></w:p>";
	}

	private static org.w3c.dom.Document fo(String body, int flags) throws Exception {
		return fo(body, flags, "15");
	}

	private static org.w3c.dom.Document fo(String body, int flags, String mode) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getDocumentSettingsPart().setWordCompatSetting("compatibilityMode", mode);
		pkg.getMainDocumentPart().setJaxbElement((Document)XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + SECT_PR + "</w:body></w:document>"));
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new java.io.ByteArrayInputStream(baos.toByteArray()));
	}

	private static Element foTable(org.w3c.dom.Document doc) {
		NodeList nl = doc.getElementsByTagNameNS(FO_NS, "table");
		assertTrue("no fo:table", nl.getLength() > 0);
		return (Element) nl.item(0);
	}

	/** The absolutely positioned container the table was moved into, or null. */
	private static Element positioningContainer(org.w3c.dom.Document doc) {
		Element table = foTable(doc);
		for (Node n = table.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			Element e = (Element) n;
			if (FO_NS.equals(e.getNamespaceURI()) && "block-container".equals(e.getLocalName())
					&& e.hasAttribute("absolute-position")) {
				return e;
			}
		}
		return null;
	}

	private static double pt(String length) {
		if (length == null || length.length() == 0) return Double.NaN;
		if (length.endsWith("pt")) return Double.parseDouble(length.substring(0, length.length() - 2));
		if (length.endsWith("in")) return Double.parseDouble(length.substring(0, length.length() - 2)) * 72;
		throw new IllegalArgumentException(length);
	}

	/** Word's cover-page geometry: anchored to the page, centred on the text column. */
	private void checkPageAnchored(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(body("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\""
				+ " w:tblpXSpec=\"center\" w:tblpY=\"2880\"/>"), flags);
		Element abs = positioningContainer(doc);
		assertNotNull("the table should be positioned out of the flow", abs);
		assertEquals("fixed", abs.getAttribute("absolute-position"));
		assertEquals(144.0, pt(abs.getAttribute("top")), 0.01);          // tblpY from the page top
		assertEquals(72 + (COLUMN_PT - TABLE_PT) / 2, pt(abs.getAttribute("left")), 0.01);
		assertEquals(TABLE_PT, pt(abs.getAttribute("width")), 0.01);
		// the container carries the position, so the table starts at its edge
		assertEquals(0.0, pt(foTable(doc).getAttribute("start-indent")), 0.01);
	}

	/** The height (millipoints) of the body flow FOP laid out. */
	private static double flowHeight(org.w3c.dom.Document areaTree) {
		NodeList flows = areaTree.getElementsByTagName("flow");
		assertTrue("no flow in the area tree", flows.getLength() > 0);
		return Double.parseDouble(((Element) flows.item(0)).getAttribute("bpd"));
	}

	/** The positioned table takes no space: the flow is as tall as it would be if the
	 *  table were not there at all. */
	private void positionedTableTakesNoSpace(int flags) throws Exception {
		double withTable = flowHeight(areaTree(pkg("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\""
				+ " w:tblpXSpec=\"center\" w:tblpY=\"2880\"/>"), flags));
		WordprocessingMLPackage bare = WordprocessingMLPackage.createPackage();
		bare.getMainDocumentPart().getDocumentSettingsPart().setWordCompatSetting("compatibilityMode", "15");
		bare.getMainDocumentPart().setJaxbElement((Document)XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>"
				+ "<w:p><w:r><w:t>after</w:t></w:r></w:p>" + SECT_PR + "</w:body></w:document>"));
		double withoutTable = flowHeight(areaTree(bare, flags));
		assertEquals("the positioned table should take no space in the flow",
				withoutTable, withTable, 10);
	}

	@Test public void takesNoSpaceVisitor() throws Exception {
		positionedTableTakesNoSpace(Docx4J.FLAG_NONE);
	}

	@Test public void takesNoSpaceXslt() throws Exception {
		positionedTableTakesNoSpace(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** w:tblpYSpec: the table's height is not known before layout, so the container is
	 *  the whole box with display-align on it. */
	private void checkBottomOfMarginBox(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(body("<w:tblpPr w:tblpYSpec=\"bottom\"/>"), flags);
		Element abs = positioningContainer(doc);
		assertNotNull("the table should be positioned out of the flow", abs);
		assertEquals(72.0, pt(abs.getAttribute("top")), 0.01);
		assertEquals((16838 - 2880) / 20.0, pt(abs.getAttribute("height")), 0.01);
		assertEquals("after", abs.getAttribute("display-align"));
		assertEquals(72.0, pt(abs.getAttribute("left")), 0.01);
	}

	/** w:vertAnchor="page" with w:tblpYSpec="center": centred on the page, not the box. */
	private void checkCentreOfPage(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(body("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"page\""
				+ " w:tblpYSpec=\"center\" w:tblpXSpec=\"right\"/>"), flags);
		Element abs = positioningContainer(doc);
		assertNotNull(abs);
		assertEquals(0.0, pt(abs.getAttribute("top")), 0.01);
		assertEquals(16838 / 20.0, pt(abs.getAttribute("height")), 0.01);
		assertEquals("center", abs.getAttribute("display-align"));
		assertEquals(11906 / 20.0 - TABLE_PT, pt(abs.getAttribute("left")), 0.01);
	}

	/** The fo:float the table was moved into, or null. */
	private static Element floatContainer(org.w3c.dom.Document doc) {
		Element table = foTable(doc);
		for (Node n = table.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			Element e = (Element) n;
			if (FO_NS.equals(e.getNamespaceURI()) && "float".equals(e.getLocalName())) return e;
		}
		return null;
	}

	/** The widths of the columns of the one-row table which holds a floated table: the
	 *  gap to the text, the table, and the gap to the edge. */
	private static double[] floatColumns(org.w3c.dom.Document doc) {
		Element fl = floatContainer(doc);
		assertNotNull("the table should have been floated", fl);
		Element outer = null; // the float's own one-row table, not the document's
		for (Node n = fl.getFirstChild(); n != null && outer == null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (c instanceof Element && FO_NS.equals(c.getNamespaceURI())
						&& "table".equals(c.getLocalName())) {
					outer = (Element) c;
					break;
				}
			}
		}
		assertNotNull("the float should hold a one-row table", outer);
		java.util.List<Double> widths = new java.util.ArrayList<Double>();
		for (Node n = outer.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && FO_NS.equals(n.getNamespaceURI())
					&& "table-column".equals(n.getLocalName())) {
				widths.add(pt(((Element) n).getAttribute("column-width")));
			}
		}
		double[] result = new double[widths.size()];
		for (int i = 0; i < result.length; i++) result[i] = widths.get(i);
		return result;
	}

	/** The common case (69 of the 74 w:tblpPr of the corpora): an offset from the
	 *  paragraph the table is anchored to, with the text flowing beside it.  Measured on
	 *  the table-floating probe: Word's first cell text is at 302.7 = 72 + tblpX 225 +
	 *  a 5.4pt cell margin, its top edge 72pt (tblpY) below the top of the paragraph the
	 *  w:tbl precedes, and that paragraph's next lines stop one w:leftFromText short of
	 *  it.  The float goes in the anchor paragraph, since FOP drops a float with no line
	 *  to anchor to. */
	private void checkTextAnchoredFloats(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(body("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\""
				+ " w:leftFromText=\"180\" w:rightFromText=\"180\""
				+ " w:tblpX=\"4500\" w:tblpY=\"1440\"/>"), flags);
		Element fl = floatContainer(doc);
		assertNotNull("a text-anchored table floats", fl);
		assertEquals("right", fl.getAttribute("float"));
		assertNull("and is not positioned as well", positioningContainer(doc));

		// the gap to the text, the table, and what is left to the column's edge
		double[] columns = floatColumns(doc);
		assertEquals(3, columns.length);
		assertEquals(9.0, columns[0], 0.01);
		assertEquals(TABLE_PT, columns[1], 0.01);
		assertEquals(COLUMN_PT - 225 - TABLE_PT, columns[2], 0.01);

		// tblpY is the distance from the anchor paragraph's top to the table's top edge: the
		// float's own offset on a renderer with float-offset (fork CR-023, 2.11-docx4j.6),
		// else padding on the block inside the float
		NodeList blocks = ((Element) fl).getElementsByTagNameNS(FO_NS, "block");
		if (floatOffset()) {
			assertEquals(72.0, pt(fl.getAttributeNS(FOX_NS, "float-offset")), 0.01);
			assertEquals("", ((Element) fl.getFirstChild()).getAttribute("padding-top"));
		} else {
			assertEquals(72.0, pt(((Element) fl.getFirstChild()).getAttribute("padding-top")), 0.01);
		}
		assertTrue("the float holds the table", blocks.getLength() > 0);

		// the float carries the position, so the table starts at its cell's edge
		assertEquals(0.0, pt(foTable(doc).getAttribute("start-indent")), 0.01);
		// and it is anchored in the paragraph it precedes
		Element para = (Element) fl.getParentNode();
		assertTrue("the float belongs to the following paragraph: " + para.getTextContent(),
				para.getTextContent().contains("after"));
	}

	/** horzAnchor="page": tblpX is measured from the paper's edge, so the table sits 1in
	 *  less than that into the text column. */
	/** Below mode 15 w:tblpX places the cell text: the grid stands one cell margin left of it and
	 *  w:tblInd is added; in mode 15 the grid stands on it and w:tblInd is ignored (probe
	 *  table-floating-x).  The default cell margin is 5.4pt.  @since 17.3.6 */
	private void checkFloatPositionByMode(int flags) throws Exception {
		String anchored = "<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpX=\"1000\" w:tblpY=\"300\"/>";
		String body = body(anchored);
		assertEquals("mode 15: the grid on tblpX", 50, floatColumns(fo(body, flags, "15"))[0], 0.01);
		assertEquals("mode 12: a cell margin left of it", 44.6, floatColumns(fo(body, flags, "12"))[0], 0.01);
		assertEquals("mode 14 likewise", 44.6, floatColumns(fo(body, flags, "14"))[0], 0.01);
		String indented = body(anchored + "<w:tblInd w:w=\"200\" w:type=\"dxa\"/>");
		assertEquals("mode 12: w:tblInd added", 54.6, floatColumns(fo(indented, flags, "12"))[0], 0.01);
		assertEquals("mode 15: w:tblInd ignored", 50, floatColumns(fo(indented, flags, "15"))[0], 0.01);
		assertEquals("no cell margin given back: the wrapper is no cell", 0,
				pt(innerTable(fo(body, flags, "12")).getAttribute("start-indent")), 0.01);
		/* no w:tblpX is 0, so the grid stands a cell margin left of the column: the band keeps the
		 * table's width less that, and the table stands out of its cell (float-foot-edges). */
		org.w3c.dom.Document margin = fo(body("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpY=\"300\"/>"), flags, "12");
		assertEquals(-5.4, pt(innerTable(margin).getAttribute("start-indent")), 0.01);
		assertEquals("the table's column", TABLE_PT - 5.4, floatColumns(margin)[0], 0.01);
	}

	/** w:tblpXSpec below mode 15 (probe table-floating-xspec): centre is the grid centred, with
	 *  no shift given back, half a w:tblInd added, which mode 15 ignores; left is no w:tblpX.
	 *  @since 17.3.6 */
	private void checkXSpecByMode(int flags) throws Exception {
		String centre = "<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpXSpec=\"center\" w:tblpY=\"300\"/>";
		double centred = (COLUMN_PT - TABLE_PT) / 2;
		org.w3c.dom.Document doc = fo(body(centre), flags, "12");
		assertEquals("mode 12: the grid centred", centred, floatColumns(doc)[0], 0.06);
		assertEquals("and no cell margin given back", 0, pt(innerTable(doc).getAttribute("start-indent")), 0.01);
		assertEquals("mode 15 likewise", centred, floatColumns(fo(body(centre), flags, "15"))[0], 0.06);
		String indented = body(centre + "<w:tblInd w:w=\"200\" w:type=\"dxa\"/>");
		// past the column's middle now, so a float on the right: the pad is on that side
		assertEquals("mode 12: half a w:tblInd added", COLUMN_PT - (centred + 5) - TABLE_PT,
				floatColumns(fo(indented, flags, "12"))[1], 0.06);
		assertEquals("mode 15: w:tblInd ignored", centred, floatColumns(fo(indented, flags, "15"))[0], 0.06);
		doc = fo(body("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpXSpec=\"left\" w:tblpY=\"300\"/>"), flags, "12");
		assertEquals("mode 12: left is the text on the column", -5.4, pt(innerTable(doc).getAttribute("start-indent")), 0.01);
	}

	@Test public void xSpecByModeVisitor() throws Exception {
		checkXSpecByMode(Docx4J.FLAG_NONE);
	}

	@Test public void xSpecByModeXslt() throws Exception {
		checkXSpecByMode(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** The table a float's one-row wrapper holds. */
	private static Element innerTable(org.w3c.dom.Document doc) {
		return (Element) doc.getElementsByTagNameNS(FO_NS, "table").item(1);
	}

	@Test public void floatPositionByModeVisitor() throws Exception {
		checkFloatPositionByMode(Docx4J.FLAG_NONE);
	}

	@Test public void floatPositionByModeXslt() throws Exception {
		checkFloatPositionByMode(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	private void checkPageHorizontalAnchor(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(body("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"page\""
				+ " w:tblpX=\"2880\" w:tblpY=\"20\"/>"), flags);
		assertNull(positioningContainer(doc));
		Element fl = floatContainer(doc);
		assertNotNull(fl);
		assertEquals("left", fl.getAttribute("float"));
		double[] columns = floatColumns(doc);
		assertEquals(144.0 - 72.0, columns[0], 0.01); // tblpX from the page, less the margin
		assertEquals(TABLE_PT, columns[1], 0.01);
	}

	/** A table with no room for text beside it is left in the flow, where the text
	 *  follows it - which is where Word's wrapping puts it too. */
	private void aWideTableStaysInFlow(int flags) throws Exception {
		String wide = "<w:tbl><w:tblPr>"
				+ "<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpX=\"100\"/>"
				+ "<w:tblLayout w:type=\"fixed\"/><w:tblW w:type=\"dxa\" w:w=\"8000\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"8000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"8000\"/></w:tcPr>"
				+ "<w:p><w:r><w:t>one</w:t></w:r></w:p></w:tc></w:tr></w:tbl>"
				+ "<w:p><w:r><w:t>after</w:t></w:r></w:p>";
		org.w3c.dom.Document doc = fo(wide, flags);
		// 9026 - 8000 - 180 - 180 twips of room (33pt): Word puts words in a sliver that narrow
		// (probe -offset-sides case 3), and so does the docx4j renderer's Word layout with its
		// wide-block rule, which sets there only the words that fit and below the float a table
		// that does not (step 2, gate b325); elsewhere a float needs 2in, since FOP overflows what
		// does not fit (gate b182)
		if (sideFloatEdges() && floatsOnAnyRoom()) {
			assertNotNull("33pt of room on the Word layout: floats", floatContainer(doc));
		} else {
			assertNull("nothing fits beside it", floatContainer(doc));
			assertEquals(5.0, pt(foTable(doc).getAttribute("start-indent")), 0.01);
		}
		// a 5500 twip table leaves 3166 twips (2.2in): it floats on a renderer with sound
		// float edges, and stays in the flow on Apache FOP (over 60%)
		doc = fo(wide.replace("8000", "5500"), flags);
		if (sideFloatEdges()) assertNotNull("2in of room: floats", floatContainer(doc));
		else assertNull("over 60% on Apache FOP", floatContainer(doc));
		// a table as wide as the column stays in the flow on both renderers, where Word's
		// layout is the in-flow one (probe table-floating-wide-empties case 1)
		doc = fo(wide.replace("8000", "9026").replace("w:tblpX=\"100\"", "w:tblpX=\"0\""), flags);
		assertNull("no room beside a full-width table", floatContainer(doc));
	}

	/** Whether a text-anchored table floats on any room beside it (TableWriter.floatsOnAnyRoom,
	 *  step 2): the docx4j renderer's Word layout with its rule for a block wider than the room
	 *  beside a float. */
	private static boolean floatsOnAnyRoom() {
		return org.docx4j.convert.out.fo.WordLayoutFixups.extensionNamespace() != null
				&& org.docx4j.convert.out.fo.FopCapabilities.has(org.docx4j.convert.out.fo.FopCapabilities.Capability.WORD_LAYOUT)
				&& org.docx4j.convert.out.fo.FopCapabilities.has(org.docx4j.convert.out.fo.FopCapabilities.Capability.WIDE_BLOCK_BELOW_FLOAT);
	}

	/** A floating table 8000 twips wide (33pt of room beside it) whose rows are exactly 20pt. */
	private static String wideFloatingTable(int rows, String text) {
		StringBuilder sb = new StringBuilder("<w:tbl><w:tblPr>"
				+ "<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpX=\"100\"/>"
				+ "<w:tblLayout w:type=\"fixed\"/><w:tblW w:type=\"dxa\" w:w=\"8000\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"8000\"/></w:tblGrid>");
		for (int i = 0; i < rows; i++) {
			sb.append("<w:tr><w:trPr><w:trHeight w:val=\"400\" w:hRule=\"exact\"/></w:trPr>"
					+ "<w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"8000\"/></w:tcPr>"
					+ "<w:p><w:r><w:t>" + text + " " + i + "</w:t></w:r></w:p></w:tc></w:tr>");
		}
		return sb.append("</w:tbl>").toString();
	}

	/** The fo:float of each table holding the text, or null where it is in the flow, in document
	 *  order; a floated table's wrapper (the one-row table holding it) is not counted. */
	private static List<Element> floatsOf(org.w3c.dom.Document doc, String text) {
		List<Element> out = new ArrayList<>();
		NodeList tables = doc.getElementsByTagNameNS(FO_NS, "table");
		for (int i = 0; i < tables.getLength(); i++) {
			Element t = (Element) tables.item(i);
			if (!t.getTextContent().contains(text + " 0")) continue;
			if (t.getElementsByTagNameNS(FO_NS, "table").getLength() > 0) continue;   // a wrapper
			Element fl = null;
			for (Node n = t.getParentNode(); n instanceof Element; n = n.getParentNode()) {
				if (FO_NS.equals(n.getNamespaceURI()) && "float".equals(n.getLocalName())) { fl = (Element) n; break; }
			}
			out.add(fl);
		}
		return out;
	}

	/** Step 2's page limit: on the Word layout's wide-block rule a table taller than the page
	 *  body floats where the renderer splits a floating table at the page's foot, as Word does
	 *  (float-table-split, the renderer's CR-034); without that the rows past the foot are lost,
	 *  so it stays in the flow (6705, gate b313). */
	private void aTallTableFloatsWhereItSplits(int flags) throws Exception {
		// 50 rows of exactly 20pt: 1000pt, taller than the 697.9pt page body
		org.w3c.dom.Document doc = fo(wideFloatingTable(50, "TALL") + "<w:p><w:r><w:t>after</w:t></w:r></w:p>", flags);
		boolean floats = sideFloatEdges() && floatsOnAnyRoom()
				&& org.docx4j.convert.out.fo.FopCapabilities.has(org.docx4j.convert.out.fo.FopCapabilities.Capability.FLOAT_TABLE_SPLIT);
		Element fl = floatContainer(doc);
		if (floats) assertNotNull("taller than the page, on a renderer that splits it: floats", fl);
		else assertNull("taller than the page: in the flow", fl);
		// three rows (60pt) float wherever 33pt of room will do
		doc = fo(wideFloatingTable(3, "SHORT") + "<w:p><w:r><w:t>after</w:t></w:r></w:p>", flags);
		if (sideFloatEdges() && floatsOnAnyRoom()) assertNotNull("a short wide table floats", floatContainer(doc));
	}

	/** Step 2's other limit: a table whose anchor falls beside an earlier float with less room
	 *  than the table's width stays in the flow, where the renderer sets it below the float
	 *  (Word draws it at its anchor, over the earlier one, probe float-gap-tables case 5; the
	 *  renderer had squeezed it into the room beside, 6705's second table, gate b313). */
	private void aTableBesideAnEarlierFloatStaysInFlow(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(wideFloatingTable(3, "FIRST") + "<w:p/>"
				+ wideFloatingTable(3, "SECOND") + "<w:p><w:r><w:t>after</w:t></w:r></w:p>", flags);
		if (!(sideFloatEdges() && floatsOnAnyRoom())) return;
		assertNotNull("the first floats", floatsOf(doc, "FIRST").get(0));
		assertNull("the second, beside the first in 33pt, stays in the flow", floatsOf(doc, "SECOND").get(0));
	}

	/** The empty paragraphs after a table kept in the flow with room beside it lie beside it in Word, taking no height
	 *  until they pass its foot (real2 6705, CR-032 phase 3's re-check): those whose running height stays within the
	 *  table's least height go into a zero-height wrapper at its top, the rest stay below it.  A full-width table has
	 *  no room, and its empty paragraphs stay below it (probe table-floating-wide-empties). */
	private void emptiesBesideATableKeptInTheFlow(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(wideFloatingTable(3, "FIRST") + "<w:p/>"
				+ wideFloatingTable(3, "SECOND") + "<w:p/><w:p/><w:p/><w:p/><w:p/><w:p/>"
				+ "<w:p><w:r><w:t>after</w:t></w:r></w:p>", flags);
		if (!(sideFloatEdges() && floatsOnAnyRoom())) return;
		assertNull("the second stays in the flow", floatsOf(doc, "SECOND").get(0));
		Element second = null;
		NodeList tables = doc.getElementsByTagNameNS(FO_NS, "table");
		for (int i = 0; i < tables.getLength(); i++) {
			Element t = (Element) tables.item(i);
			if (t.getTextContent().contains("SECOND 0") && t.getElementsByTagNameNS(FO_NS, "table").getLength() == 0) {
				second = t;
			}
		}
		assertNotNull(second);
		// the wrapper may sit before the table itself or before the block holding it
		Element at = second;
		while (at.getPreviousSibling() == null && at.getParentNode() instanceof Element
				&& !"flow".equals(at.getParentNode().getLocalName())) {
			at = (Element) at.getParentNode();
		}
		java.util.List<Element> before = siblingsBefore(at);
		Element wrapper = before.get(before.size() - 1);
		assertEquals("block-container", wrapper.getLocalName());
		assertEquals("0pt", wrapper.getAttribute("height"));
		Element abs = (Element) wrapper.getElementsByTagNameNS(FO_NS, "block-container").item(0);
		assertEquals("absolute", abs.getAttribute("absolute-position"));
		double beside = 0;
		double one = 0;
		int n = 0;
		for (Node c = abs.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (!(c instanceof Element)) continue;
			Element empty = (Element) c;
			assertEquals("block", empty.getLocalName());
			assertEquals("an empty paragraph", "", empty.getTextContent().trim());
			one = pt(empty.getAttribute("line-height")) + len(empty.getAttribute("space-before"))
					+ len(empty.getAttribute("space-after"));
			beside += one;
			n++;
		}
		assertTrue("at least one empty paragraph beside the 60pt table", n >= 1);
		assertTrue("within the table's 60pt, and the next would not be: " + beside, beside <= 60.05 && beside + one > 60);
		// the rest after the table, then "after"
		int below = 0;
		for (Node c = at.getNextSibling(); c != null; c = c.getNextSibling()) {
			if (!(c instanceof Element)) continue;
			if (((Element) c).getTextContent().contains("after")) break;
			below++;
		}
		assertEquals("the rest stay below the table", 6 - n, below);

		// no room beside a full-width table: its empty paragraphs stay after it
		doc = fo(fullWidthTable("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpX=\"0\"/>", "wide")
				+ "<w:p/><w:p/><w:p/><w:p><w:r><w:t>after</w:t></w:r></w:p>", flags);
		Element table = foTable(doc);
		for (Element b : siblingsBefore(table)) {
			assertFalse("no zero-height wrapper before a full-width table",
					"block-container".equals(b.getLocalName()) && "0pt".equals(b.getAttribute("height")));
		}
	}

	/** The empty paragraphs after a floated table's anchor lose their indents, which left them too little room beside
	 *  the float, so FOP set them below it: Word stacks them beside it, an empty line needing no room (corpus ndb
	 *  95505e5cea: a 36pt first line and 17.6 at the right, 8.75 of room each; the next text 111.6 low).  A paragraph
	 *  with text keeps its indents.  @since 17.3.9 */
	private void emptiesBesideAFloatLoseTheirIndents(int flags) throws Exception {
		String empty = "<w:p><w:pPr><w:ind w:right=\"352\" w:firstLine=\"720\"/></w:pPr></w:p>";
		org.w3c.dom.Document doc = fo(wideFloatingTable(3, "FLOATED") + empty + empty + empty
				+ "<w:p><w:pPr><w:ind w:right=\"352\" w:firstLine=\"720\"/></w:pPr><w:r><w:t>after</w:t></w:r></w:p>", flags);
		if (!(sideFloatEdges() && floatsOnAnyRoom())) return;
		Element fl = floatContainer(doc);
		assertNotNull("a short wide table floats", fl);
		Element anchor = (Element) fl.getParentNode();
		int seen = 0;
		for (Node n = anchor.getNextSibling(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element b = (Element) n;
			if (b.getTextContent().contains("after")) {
				assertEquals("a paragraph with text keeps its first-line indent", "36pt", b.getAttribute("text-indent"));
				break;
			}
			assertEquals("an empty paragraph: no first-line indent", "", b.getAttribute("text-indent"));
			assertEquals("nor a right one", "", b.getAttribute("end-indent"));
			seen++;
		}
		assertTrue("the empty paragraphs after the anchor: " + seen, seen >= 2);
	}

	@Test public void emptiesBesideAFloatVisitor() throws Exception { emptiesBesideAFloatLoseTheirIndents(Docx4J.FLAG_NONE); }
	@Test public void emptiesBesideAFloatXslt() throws Exception { emptiesBesideAFloatLoseTheirIndents(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	@Test public void emptiesBesideVisitor() throws Exception { emptiesBesideATableKeptInTheFlow(Docx4J.FLAG_NONE); }
	@Test public void emptiesBesideXslt() throws Exception { emptiesBesideATableKeptInTheFlow(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/** A floating table whose anchor opens a page (w:pageBreakBefore) stays in the flow, before the break, where Word
	 *  sets it (4083's B.7 table under its heading, the anchor "section C" on the next page; gate b327). */
	private void anAnchorThatOpensAPageKeepsTheTableBefore(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(table("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpY=\"20\"/>")
				+ "<w:p><w:pPr><w:pageBreakBefore/></w:pPr><w:r><w:t>the anchor, on the next page</w:t></w:r></w:p>", flags);
		assertNull("the table stays before the break", floatContainer(doc));
		// the same table before an anchor that does not break floats, as before
		doc = fo(body("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpY=\"20\"/>"), flags);
		if (sideFloatEdges()) assertNotNull("an anchor in the page: floats", floatContainer(doc));
	}

	private static boolean sideFloatEdges() {
		return org.docx4j.convert.out.fo.FopCapabilities.has(
				org.docx4j.convert.out.fo.FopCapabilities.Capability.SIDE_FLOAT_EDGES);
	}

	/** Whether the renderer lays the page's lines round a positioned table
	 *  (FopCapabilities OBSTACLES_IN_THE_LINE, the docx4j renderer from 2.11-docx4j.7). */
	private static boolean obstacles() {
		return org.docx4j.convert.out.fo.FopCapabilities.has(
				org.docx4j.convert.out.fo.FopCapabilities.Capability.OBSTACLES_IN_THE_LINE)
				&& org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.wrapPageAnchored", true);
	}

	private static boolean floatOffset() {
		return org.docx4j.convert.out.fo.FopCapabilities.has(
				org.docx4j.convert.out.fo.FopCapabilities.Capability.FLOAT_OFFSET);
	}

	private static final String FOX_NS = "http://xmlgraphics.apache.org/fop/extensions";

	private static final String DOCX4J_NS = "http://docx4j.org/fop/word-layout";

	/** A length in pt or in (docx4j writes "0in" for a zero space), else 0. */
	private static double len(String v) {
		if (v == null || v.isEmpty()) return 0;
		if (v.endsWith("in")) return Double.parseDouble(v.substring(0, v.length() - 2)) * 72;
		if (v.endsWith("pt")) return Double.parseDouble(v.substring(0, v.length() - 2));
		return 0;
	}

	private static String fullWidthTable(String tblpPr, String cellText) {
		return "<w:tbl><w:tblPr>" + tblpPr
				+ "<w:tblLayout w:type=\"fixed\"/><w:tblW w:type=\"dxa\" w:w=\"9026\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"9026\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"9026\"/></w:tcPr>"
				+ "<w:p><w:r><w:t>" + cellText + "</w:t></w:r></w:p></w:tc></w:tr></w:tbl>";
	}

	/** The element siblings before the fo:table in its flow, in order. */
	private static java.util.List<Element> siblingsBefore(Element table) {
		java.util.List<Element> out = new java.util.ArrayList<Element>();
		for (Node n = table.getPreviousSibling(); n != null; n = n.getPreviousSibling()) {
			if (n instanceof Element) out.add(0, (Element) n);
		}
		return out;
	}

	/** A full-width text-anchored table keeps its w:tblpY in the flow, as Word lays it out:
	 *  the empty paragraphs after it that fit in the gap go above it, the rest of the gap is
	 *  a spacer before it (probe table-floating-wide-empties case 3: tblpY 36pt, eight empties,
	 *  Word lays two above and six below; CR-032 phase 1). */
	private void inFlowOffsetMovesEmptiesAbove(int flags) throws Exception {
		org.w3c.dom.Document doc = fo("<w:p><w:r><w:t>before</w:t></w:r></w:p>"
				+ fullWidthTable("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpX=\"0\" w:tblpY=\"720\"/>", "wide")
				+ "<w:p/><w:p/><w:p/><w:p><w:r><w:t>after</w:t></w:r></w:p>", flags);
		Element table = foTable(doc);
		assertNull(floatContainer(doc));
		java.util.List<Element> before = siblingsBefore(table);
		// "before", the empties that fit in 36pt, the spacer
		Element spacer = before.get(before.size() - 1);
		assertEquals("block-container", spacer.getLocalName());
		double moved = 0;
		int empties = 0;
		for (int i = 1; i < before.size() - 1; i++) {
			Element empty = before.get(i);
			assertEquals("block", empty.getLocalName());
			assertEquals("an empty paragraph", "", empty.getTextContent().trim());
			moved += pt(empty.getAttribute("line-height")) + len(empty.getAttribute("space-before"))
					+ len(empty.getAttribute("space-after"));
			empties++;
		}
		assertTrue("at least one empty paragraph fits in 36pt", empties >= 1);
		assertTrue("the next would not have fitted: " + moved, moved <= 36 && moved + moved / empties > 36);
		assertEquals(36.0 - moved, pt(spacer.getAttribute("height")), 0.05);
		// the empties not moved are still after the table, then "after"
		Element next = (Element) table.getNextSibling();
		assertEquals("", next.getTextContent().trim());
	}

	@Test public void inFlowOffsetVisitor() throws Exception { inFlowOffsetMovesEmptiesAbove(Docx4J.FLAG_NONE); }
	@Test public void inFlowOffsetXslt() throws Exception { inFlowOffsetMovesEmptiesAbove(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/** A text anchor: Word lays the lines that fit in the gap above the table; docx4j keeps
	 *  only the part of the gap those lines would not fill, so the following text lands
	 *  where Word's does (probe -wide-anchor-text case 2: tblpY 30pt, two 13.8pt lines above
	 *  in Word, the next paragraph within 1.1pt). */
	private void textAnchorKeepsTheGapsRemainder(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(fullWidthTable("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpX=\"0\" w:tblpY=\"600\"/>", "wide")
				+ "<w:p><w:r><w:t>anchor paragraph with text</w:t></w:r></w:p>", flags);
		Element table = foTable(doc);
		Element anchor = (Element) table.getNextSibling();
		double pitch = pt(anchor.getAttribute("line-height"));
		assertTrue(pitch > 10);
		Element spacer = (Element) table.getPreviousSibling();
		assertEquals("block-container", spacer.getLocalName());
		assertEquals(30.0 - Math.floor(30.0 / pitch) * pitch, pt(spacer.getAttribute("height")), 0.05);
	}

	@Test public void textAnchorOffsetVisitor() throws Exception { textAnchorKeepsTheGapsRemainder(Docx4J.FLAG_NONE); }
	@Test public void textAnchorOffsetXslt() throws Exception { textAnchorKeepsTheGapsRemainder(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/** A page break in the anchor stays after the table: Word sets the table on the anchor's
	 *  page, the break after it.  Moved above the table with the empties, the break took the
	 *  table to the next page (937: a page more than Word's once the renderer honoured the
	 *  break, gate b312).  The gap, 72pt, holds the anchor and its break's own block. */
	private void anchorsPageBreakStaysAfterTheTable(int flags) throws Exception {
		org.w3c.dom.Document doc = fo("<w:p><w:r><w:t>before</w:t></w:r></w:p>"
				+ fullWidthTable("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpX=\"0\" w:tblpY=\"1440\"/>", "wide")
				+ "<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p><w:p/><w:p><w:r><w:t>page two</w:t></w:r></w:p>", flags);
		Element table = foTable(doc);
		assertNull(floatContainer(doc));
		for (Element b : siblingsBefore(table)) {
			assertFalse("no page break before the table", "page".equals(b.getAttribute("break-before")));
		}
		boolean after = false;
		for (Node n = table.getNextSibling(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && "page".equals(((Element) n).getAttribute("break-before"))) after = true;
		}
		assertTrue("the page break after the table", after);
	}

	@Test public void anchorsPageBreakVisitor() throws Exception { anchorsPageBreakStaysAfterTheTable(Docx4J.FLAG_NONE); }
	@Test public void anchorsPageBreakXslt() throws Exception { anchorsPageBreakStaysAfterTheTable(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/** Two floating tables on one anchor paragraph go into it side by side (Word: probe
	 *  table-floating-pair case 1, the text between them); the first used to be left in the
	 *  flow because its next sibling was the second table, not the paragraph. */
	private void aPairSharesTheAnchor(int flags) throws Exception {
		String narrow = "<w:tbl><w:tblPr>%s<w:tblLayout w:type=\"fixed\"/><w:tblW w:type=\"dxa\" w:w=\"2000\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid><w:tr><w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"2000\"/></w:tcPr>"
				+ "<w:p><w:r><w:t>%s</w:t></w:r></w:p></w:tc></w:tr></w:tbl>";
		org.w3c.dom.Document doc = fo(
				String.format(narrow, "<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpX=\"0\" w:tblpY=\"0\"/>", "left")
				+ String.format(narrow, "<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpXSpec=\"right\" w:tblpY=\"0\"/>", "right")
				+ "<w:p><w:r><w:t>anchor of both</w:t></w:r></w:p>", flags);
		NodeList floats = doc.getElementsByTagNameNS(FO_NS, "float");
		assertEquals(2, floats.getLength());
		assertSame("both in the one paragraph", floats.item(0).getParentNode(), floats.item(1).getParentNode());
		assertEquals("left", ((Element) floats.item(0)).getAttribute("float"));
		assertEquals("right", ((Element) floats.item(1)).getAttribute("float"));
	}

	@Test public void pairVisitor() throws Exception { aPairSharesTheAnchor(Docx4J.FLAG_NONE); }
	@Test public void pairXslt() throws Exception { aPairSharesTheAnchor(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/** No w:vertAnchor is the margin box (probe table-floating-anchor case 5: Word at
	 *  y=173 = 72 + 100), not the text - taken where the positioned container reserves its
	 *  band, the lower half of the page; in the upper half the old text-anchored treatment
	 *  stands (3387 and 7490 lost a page and 26 lines to an unreserved container, gate b182). */
	private void noVertAnchorIsTheMargin(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(body("<w:tblpPr w:horzAnchor=\"margin\" w:tblpX=\"1000\" w:tblpY=\"8000\"/>"), flags);
		Element abs = positioningContainer(doc);
		assertNotNull("anchored to the margin box", abs);
		assertEquals(472.0, pt(abs.getAttribute("top")), 0.01);
		doc = fo(body("<w:tblpPr w:horzAnchor=\"margin\" w:tblpX=\"1000\" w:tblpY=\"2000\"/>"), flags);
		assertNull("upper half: not positioned", positioningContainer(doc));
	}

	@Test public void noVertAnchorVisitor() throws Exception { noVertAnchorIsTheMargin(Docx4J.FLAG_NONE); }
	@Test public void noVertAnchorXslt() throws Exception { noVertAnchorIsTheMargin(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	@Test public void wideTableVisitor() throws Exception { aWideTableStaysInFlow(Docx4J.FLAG_NONE); }
	@Test public void anchorOpensAPageVisitor() throws Exception { anAnchorThatOpensAPageKeepsTheTableBefore(Docx4J.FLAG_NONE); }
	@Test public void anchorOpensAPageXslt() throws Exception { anAnchorThatOpensAPageKeepsTheTableBefore(Docx4J.FLAG_EXPORT_PREFER_XSL); }
	@Test public void tallTableVisitor() throws Exception { aTallTableFloatsWhereItSplits(Docx4J.FLAG_NONE); }
	@Test public void tallTableXslt() throws Exception { aTallTableFloatsWhereItSplits(Docx4J.FLAG_EXPORT_PREFER_XSL); }
	@Test public void besideAnEarlierFloatVisitor() throws Exception { aTableBesideAnEarlierFloatStaysInFlow(Docx4J.FLAG_NONE); }
	@Test public void besideAnEarlierFloatXslt() throws Exception { aTableBesideAnEarlierFloatStaysInFlow(Docx4J.FLAG_EXPORT_PREFER_XSL); }
	@Test public void wideTableXslt() throws Exception {
		aWideTableStaysInFlow(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** FOP drops a float from a multi-column region silently, so such a table is left in
	 *  the flow. */
	private void aTableInColumnsStaysInFlow(int flags) throws Exception {
		String twoColumns = "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/>"
				+ "<w:cols w:num=\"2\" w:space=\"720\"/></w:sectPr>";
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getDocumentSettingsPart().setWordCompatSetting("compatibilityMode", "15");
		pkg.getMainDocumentPart().setJaxbElement((Document)XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>"
				+ body("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpX=\"1000\"/>")
				+ twoColumns + "</w:body></w:document>"));
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		org.w3c.dom.Document doc = XmlUtils.getNewDocumentBuilder()
				.parse(new java.io.ByteArrayInputStream(baos.toByteArray()));
		assertNull("no float in a multi-column region", floatContainer(doc));
	}

	@Test public void tableInColumnsVisitor() throws Exception {
		aTableInColumnsStaysInFlow(Docx4J.FLAG_NONE);
	}

	@Test public void tableInColumnsXslt() throws Exception {
		aTableInColumnsStaysInFlow(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** Apache FOP throws when a float shares a flow with a block inside an inline - the shape
	 *  a line break inside a run takes - and renders nothing at all when the float holding a
	 *  table is moved to flow level to avoid that (both measured).  So on Apache FOP such a
	 *  table is left in the flow rather than lost.  The docx4j renderer from 2.11-docx4j.5
	 *  (capability side-float-edges) carries the fix of that NPE (fop/CR-011), and Word floats
	 *  the table as any other (probe table-floating-br-anchor), so there it is floated
	 *  (CR-032 phase 1). */
	private void aTableBeforeALineBreak(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(body("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\""
						+ " w:tblpX=\"4500\"/>")
				+ "<w:p><w:r><w:t>a</w:t><w:br/><w:t>b</w:t></w:r></w:p>", flags);
		if (sideFloatEdges()) {
			assertNotNull("floated on a renderer whose float survives the line break", floatContainer(doc));
		} else {
			assertNull("the float would be lost", floatContainer(doc));
			assertEquals(225.0, pt(foTable(doc).getAttribute("start-indent")), 0.01);
		}
		// with an offset of more than a line and a half it stays in the flow, the offset kept
		// as a spacer, until the fork's float-offset puts the band at the offset (4083: the
		// lines above the table were cut into a column beside it); with float-offset
		// (2.11-docx4j.6) it floats, the offset on the float
		doc = fo(body("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpX=\"4500\" w:tblpY=\"1000\"/>")
				+ "<w:p><w:r><w:t>a</w:t><w:br/><w:t>b</w:t></w:r></w:p>", flags);
		if (sideFloatEdges() && floatOffset()) {
			Element fl = floatContainer(doc);
			assertNotNull("a large offset: floated at it", fl);
			assertEquals(50.0, pt(fl.getAttributeNS(FOX_NS, "float-offset")), 0.01);
		} else {
			assertNull("a large offset: in the flow", floatContainer(doc));
			Element spacer = (Element) foTable(doc).getPreviousSibling();
			assertEquals("block-container", spacer.getLocalName());
			assertTrue("the offset's remainder as a spacer", pt(spacer.getAttribute("height")) > 0);
		}
	}

	@Test public void tableBeforeALineBreakVisitor() throws Exception {
		aTableBeforeALineBreak(Docx4J.FLAG_NONE);
	}

	@Test public void tableBeforeALineBreakXslt() throws Exception {
		aTableBeforeALineBreak(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** A page-anchored table which opens a page - after a hard page break - is positioned
	 *  there, as one which opens the section is: Word puts the following text at the top
	 *  of the page and the table at its anchor (measured, table-floating-anchor probe:
	 *  the paragraph at y=83.1, the table at 168.3). */
	private void aTableAfterAPageBreakIsPositioned(int flags) throws Exception {
		org.w3c.dom.Document doc = fo("<w:p><w:r><w:t>page one</w:t></w:r></w:p>"
				+ "<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>"
				+ body("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\""
						+ " w:tblpXSpec=\"center\" w:tblpY=\"2880\"/>"), flags);
		Element abs = positioningContainer(doc);
		assertNotNull("a table which opens a page is positioned", abs);
		assertEquals(144.0, pt(abs.getAttribute("top")), 0.01);
	}

	@Test public void afterAPageBreakVisitor() throws Exception {
		aTableAfterAPageBreakIsPositioned(Docx4J.FLAG_NONE);
	}

	@Test public void afterAPageBreakXslt() throws Exception {
		aTableAfterAPageBreakIsPositioned(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** A page-anchored table with text before it is mid-flow, where Word wraps the text
	 *  after it around (in practice below) the table: it stays in the flow, since taking
	 *  it out would draw it over that text.  Measured on two corpus documents.  On the docx4j
	 *  renderer from 2.11-docx4j.7 the page's lines go round it (fox:wrap), so it is placed at
	 *  its anchor wherever the flow is (CR-032 phase 5). */
	private void midFlowTableStaysInFlow(int flags) throws Exception {
		org.w3c.dom.Document doc = fo("<w:p><w:r><w:t>before</w:t></w:r></w:p>"
				+ body("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\""
						+ " w:tblpXSpec=\"center\" w:tblpY=\"2880\"/>"), flags);
		if (obstacles()) {
			Element abs = positioningContainer(doc);
			assertNotNull("placed at its anchor, the lines round it", abs);
			assertEquals("square", abs.getAttributeNS(FOX_NS, "wrap"));
			assertEquals("tblpY from the page top", 144.0, pt(abs.getAttribute("top")), 0.01);
			// the horizontal position is Word's, from the page's edge
			assertEquals(72 + (COLUMN_PT - TABLE_PT) / 2, pt(abs.getAttribute("left")), 0.01);
			return;
		}
		assertNull("a table with text before it stays in the flow", positioningContainer(doc));
		// the horizontal position is still Word's
		assertEquals((COLUMN_PT - TABLE_PT) / 2, pt(foTable(doc).getAttribute("start-indent")), 0.01);
	}

	@Test public void midFlowVisitor() throws Exception { midFlowTableStaysInFlow(Docx4J.FLAG_NONE); }
	@Test public void midFlowXslt() throws Exception { midFlowTableStaysInFlow(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/**
	 * A page-anchored table too wide for anything to fit beside it, with content before
	 * it: Word draws it at its anchor and puts what follows below it, so it is positioned
	 * <em>and</em> its band is reserved in the flow by an invisible copy left where it
	 * was (&#xa7;9.5's w:wrap trick, &#xa7;6.8).  Before 17.1.0 it was left in the flow
	 * entirely, because the flow closing over it drew the two on top of each other.  The
	 * copy is in an fo:block with visibility="hidden", since FOP honours the property on a
	 * block only: marked on the table itself, the copy was drawn too (corpus document 5075,
	 * its table twice; Enterprise CR-001 &#xa7;6.6 item 43).  @since 17.3.1 for the block
	 *
	 * <p>On the docx4j renderer from 2.11-docx4j.7 the band is the renderer's: the one table
	 * carries fox:wrap and nothing is copied (CR-032 phase 5).</p>
	 */
	private void aWideMidFlowTableIsPositionedAndReserved(int flags) throws Exception {
		String wide = "<w:tbl><w:tblPr>"
				+ "<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\" w:tblpX=\"0\" w:tblpY=\"12000\"/>"
				+ "<w:tblLayout w:type=\"fixed\"/><w:tblW w:type=\"dxa\" w:w=\"8800\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"8800\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"8800\"/></w:tcPr>"
				+ "<w:p><w:r><w:t>one</w:t></w:r></w:p></w:tc></w:tr></w:tbl>";
		org.w3c.dom.Document doc = fo("<w:p><w:r><w:t>before</w:t></w:r></w:p>"
				+ wide + "<w:p><w:r><w:t>after</w:t></w:r></w:p>", flags);
		NodeList tables = doc.getElementsByTagNameNS(FO_NS, "table");
		if (obstacles()) {
			assertEquals("one table: no invisible band", 1, tables.getLength());
			Element abs = positioningContainer(doc);
			assertNotNull("positioned at the anchor", abs);
			assertEquals("tblpY from the page top", 600.0, pt(abs.getAttribute("top")), 0.01);
			assertEquals("the lines round it", "square", abs.getAttributeNS(FOX_NS, "wrap"));
			return;
		}
		assertEquals("the table and its invisible band", 2, tables.getLength());
		int hidden = 0, positioned = 0;
		for (int i = 0; i < tables.getLength(); i++) {
			Element t = (Element) tables.item(i);
			assertEquals("FOP ignores visibility on a table", "", t.getAttribute("visibility"));
			Node parent = t.getParentNode();
			if (parent instanceof Element && "block".equals(parent.getLocalName())
					&& "hidden".equals(((Element) parent).getAttribute("visibility"))) hidden++;
			for (Node n = t.getParentNode(); n instanceof Element; n = n.getParentNode()) {
				Element e = (Element) n;
				if (FO_NS.equals(e.getNamespaceURI()) && "block-container".equals(e.getLocalName())
						&& e.hasAttribute("absolute-position")) {
					positioned++;
					assertEquals("tblpY from the page top", 600.0, pt(e.getAttribute("top")), 0.01);
					break;
				}
			}
		}
		assertEquals("one copy in a hidden block reserves the band", 1, hidden);
		assertEquals("one copy is positioned at the anchor", 1, positioned);
	}

	@Test public void wideMidFlowVisitor() throws Exception {
		aWideMidFlowTableIsPositionedAndReserved(Docx4J.FLAG_NONE);
	}

	@Test public void wideMidFlowXslt() throws Exception {
		aWideMidFlowTableIsPositionedAndReserved(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** docx4j.convert.out.fo.tables.reserveBand=false leaves it in the flow, as b2-batch18
	 *  did.  The band is only reserved where the renderer does not wrap the lines round the
	 *  table, so that is turned off too (docx4j.convert.out.fo.wrapPageAnchored=false). */
	@Test public void reserveBandCanBeTurnedOff() throws Exception {
		org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.tables.reserveBand", false);
		org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.wrapPageAnchored", false);
		try {
			org.w3c.dom.Document doc = fo("<w:p><w:r><w:t>before</w:t></w:r></w:p>"
					+ "<w:tbl><w:tblPr><w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\""
					+ " w:tblpX=\"0\" w:tblpY=\"12000\"/><w:tblLayout w:type=\"fixed\"/>"
					+ "<w:tblW w:type=\"dxa\" w:w=\"8800\"/></w:tblPr>"
					+ "<w:tblGrid><w:gridCol w:w=\"8800\"/></w:tblGrid>"
					+ "<w:tr><w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"8800\"/></w:tcPr>"
					+ "<w:p><w:r><w:t>one</w:t></w:r></w:p></w:tc></w:tr></w:tbl>"
					+ "<w:p><w:r><w:t>after</w:t></w:r></w:p>", Docx4J.FLAG_NONE);
			assertEquals("one table, in the flow", 1,
					doc.getElementsByTagNameNS(FO_NS, "table").getLength());
			assertNull(positioningContainer(doc));
		} finally {
			org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.tables.reserveBand", true);
			org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.wrapPageAnchored", true);
		}
	}

	/** An empty paragraph before it is still the cover-page shape. */
	private void emptyParagraphBeforeIsStillTheStart(int flags) throws Exception {
		org.w3c.dom.Document doc = fo("<w:p/>"
				+ body("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\""
						+ " w:tblpXSpec=\"center\" w:tblpY=\"2880\"/>"), flags);
		assertNotNull(positioningContainer(doc));
	}

	@Test public void emptyParagraphBeforeVisitor() throws Exception {
		emptyParagraphBeforeIsStillTheStart(Docx4J.FLAG_NONE);
	}

	@Test public void emptyParagraphBeforeXslt() throws Exception {
		emptyParagraphBeforeIsStillTheStart(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	// ------------------------------------------- CR-032 phase 4: openers in the flow

	/** A full-width (8800 of 9026 twips) table carrying the given w:tblpPr, with the given
	 *  number of one-line rows. */
	private static String wideTable(String tblpPr, int rows) {
		StringBuilder sb = new StringBuilder("<w:tbl><w:tblPr>" + tblpPr + "<w:tblLayout w:type=\"fixed\"/>"
				+ "<w:tblW w:type=\"dxa\" w:w=\"8800\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"8800\"/></w:tblGrid>");
		for (int i = 1; i <= rows; i++) {
			sb.append("<w:tr><w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"8800\"/></w:tcPr>"
					+ "<w:p><w:r><w:t>row " + i + "</w:t></w:r></w:p></w:tc></w:tr>");
		}
		return sb.append("</w:tbl>").toString();
	}

	private static final String AFTER = "<w:p/><w:p/><w:p><w:r><w:t>after</w:t></w:r></w:p>";

	/** The element before the table in the flow (its spacer, a moved empty paragraph). */
	private static Element before(Element table) {
		for (Node n = table.getPreviousSibling(); n != null; n = n.getPreviousSibling()) {
			if (n instanceof Element) return (Element) n;
		}
		return null;
	}

	/**
	 * A full-width page-anchored table that opens its section, 20pt below the body top (the
	 * probe table-floating-page-opener's case 1, m1.docx's letterhead): laid in the flow at
	 * that offset, not positioned with the flow starting underneath it.  Word draws the text
	 * after it below it (case 1: 179.0, where the positioned table had it at 96.2 over it).
	 * @since 17.3.3 (CR-032 phase 4)
	 */
	private void aWideOpenerIsInTheFlow(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(wideTable("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\""
				+ " w:tblpX=\"0\" w:tblpY=\"1840\"/>", 3) + AFTER, flags);
		assertNull("a full-width opener is laid in the flow", positioningContainer(doc));
		Element table = foTable(doc);
		assertEquals("in the flow", "flow", table.getParentNode().getLocalName());
		// the 20pt gap: the empty paragraphs that fit go above the table, a spacer keeps the rest
		double above = 0;
		for (Element e = before(table); e != null; e = before(e)) {
			above += "block-container".equals(e.getLocalName()) ? len(e.getAttribute("height"))
					: len(e.getAttribute("line-height")) + len(e.getAttribute("space-before"))
							+ len(e.getAttribute("space-after"));
		}
		assertEquals("what goes before it fills the gap", 20.0, above, 0.5);
	}

	@Test public void wideOpenerVisitor() throws Exception { aWideOpenerIsInTheFlow(Docx4J.FLAG_NONE); }
	@Test public void wideOpenerXslt() throws Exception { aWideOpenerIsInTheFlow(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/**
	 * Above the body top (1616's shape, the probe's case 2: tblpY 36pt): in the flow inside a
	 * wrapper pulled up by the 36pt, so what follows comes right after the table (Word: the
	 * next table at 110.2, right below it, where docx4j drew it at 75.2 over it).
	 * @since 17.3.3 (CR-032 phase 4)
	 */
	private void aWideOpenerAboveTheBodyTopIsPulledUp(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(wideTable("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\""
				+ " w:tblpX=\"0\" w:tblpY=\"720\"/>", 4) + AFTER, flags);
		assertNull("in the flow", positioningContainer(doc));
		Element wrapper = (Element) foTable(doc).getParentNode();
		assertEquals("block-container", wrapper.getLocalName());
		assertEquals("pulled up by the gap", -36.0, pt(wrapper.getAttribute("margin-top")), 0.01);
		assertEquals("flow", wrapper.getParentNode().getLocalName());
	}

	@Test public void openerAboveTheBodyTopVisitor() throws Exception { aWideOpenerAboveTheBodyTopIsPulledUp(Docx4J.FLAG_NONE); }
	@Test public void openerAboveTheBodyTopXslt() throws Exception { aWideOpenerAboveTheBodyTopIsPulledUp(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/**
	 * A one-row opener at the page's top edge, its foot above the body top: positioned as
	 * before, which starts the text at the body top, as Word does (the probe's case 5).  Word
	 * writes no w:tblpY for 0, which is read as 0 for a page anchor, not as a text anchor.
	 * @since 17.3.3 (CR-032 phase 4)
	 */
	private void aWideOpenerWhoseFootIsAboveTheBodyIsPositioned(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(wideTable("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\"/>", 1)
				+ AFTER, flags);
		Element abs = positioningContainer(doc);
		assertNotNull("positioned", abs);
		assertEquals("no w:tblpY is 0", 0.0, pt(abs.getAttribute("top")), 0.01);
	}

	@Test public void openerFootAboveTheBodyVisitor() throws Exception { aWideOpenerWhoseFootIsAboveTheBodyIsPositioned(Docx4J.FLAG_NONE); }
	@Test public void openerFootAboveTheBodyXslt() throws Exception { aWideOpenerWhoseFootIsAboveTheBodyIsPositioned(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/**
	 * After a page break: in the flow too (the probe's case 6), and the page break moves to
	 * what now opens the page, so the break's own paragraph takes no line there.
	 * @since 17.3.3 (CR-032 phase 4)
	 */
	private void aWideOpenerAfterAPageBreak(int flags) throws Exception {
		org.w3c.dom.Document doc = fo("<w:p><w:r><w:t>page one</w:t></w:r></w:p><w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>"
				+ wideTable("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\" w:tblpX=\"0\" w:tblpY=\"1840\"/>", 3)
				+ AFTER, flags);
		assertNull("in the flow", positioningContainer(doc));
		// the table's place in the flow (by now inside the wrapper its outer borders get)
		Element at = foTable(doc);
		while (!"flow".equals(((Element) at.getParentNode()).getLocalName())) at = (Element) at.getParentNode();
		Element breaks = "page".equals(at.getAttribute("break-before")) ? at : null;
		for (Element e = before(at); breaks == null && e != null && !e.getTextContent().contains("page one"); e = before(e)) {
			if ("page".equals(e.getAttribute("break-before"))) breaks = e;
		}
		assertNotNull("a page break opens the table's page", breaks);
		assertTrue("on the table or on what was put before it (its spacer), not on an empty paragraph: "
				+ breaks.getLocalName(), breaks == at || "block-container".equals(breaks.getLocalName()));
	}

	@Test public void openerAfterAPageBreakVisitor() throws Exception { aWideOpenerAfterAPageBreak(Docx4J.FLAG_NONE); }
	@Test public void openerAfterAPageBreakXslt() throws Exception { aWideOpenerAfterAPageBreak(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/** docx4j.convert.out.fo.tables.openerInFlow=false keeps the positioned container. */
	@Test public void openerInFlowCanBeTurnedOff() throws Exception {
		org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.tables.openerInFlow", false);
		try {
			org.w3c.dom.Document doc = fo(wideTable("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\""
					+ " w:tblpX=\"0\" w:tblpY=\"1840\"/>", 3) + AFTER, Docx4J.FLAG_NONE);
			assertNotNull(positioningContainer(doc));
		} finally {
			org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.tables.openerInFlow", true);
		}
	}

	private static final String TEN_BEFORE;
	static {
		StringBuilder sb = new StringBuilder();
		for (int i = 1; i <= 10; i++) sb.append("<w:p><w:r><w:t>before ").append(i).append("</w:t></w:r></w:p>");
		TEN_BEFORE = sb.toString();
	}

	/** Where the flow has not reached the table's position, Word draws it there and splits it from there (probe
	 *  table-floating-tall: a page break, one paragraph, a 40-row table at tblpY 360pt; Word's 7 pages): no break. */
	@Test public void tallTableTheFlowHasNotReached() throws Exception {
		org.w3c.dom.Document doc = fo("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p><w:p><w:r><w:t>one paragraph</w:t></w:r></w:p>"
				+ wideTable(PAGE_114.replace("2280", "7200"), 40) + AFTER, Docx4J.FLAG_NONE);
		NodeList all = doc.getElementsByTagNameNS(FO_NS, "*");
		int breaks = 0;
		for (int i = 0; i < all.getLength(); i++) {
			if ("page".equals(((Element) all.item(i)).getAttribute("break-before"))) breaks++;
		}
		assertEquals("only the document's own page break", 1, breaks);
	}

	/** The page-anchored table of gold-w21's float-page-chain4-apart: tblpY 114pt, centred in the margins. */
	private static final String PAGE_114 = "<w:tblpPr w:leftFromText=\"180\" w:rightFromText=\"180\" w:vertAnchor=\"page\""
			+ " w:horzAnchor=\"margin\" w:tblpXSpec=\"center\" w:tblpY=\"2280\"/>";

	/** A page-anchored table taller than the page below its tblpY, with text before it, starts on the next page at its
	 *  tblpY, in the flow (CR-032 phase 6; gold-w21 float-page-above-flow-tall and chain4-apart: Word puts such a table
	 *  on the next page at its position and runs it on, where docx4j left it in the flow where it stood): a spacer of
	 *  tblpY less the body's top (114 - 72 = 42pt) carries the page break, then the table.  A short one is untouched. */
	private void aTallTableAfterTextStartsTheNextPage(int flags) throws Exception {
		// ten paragraphs before it, as in chain4-apart: the flow surely past 114pt
		org.w3c.dom.Document doc = fo(TEN_BEFORE + wideTable(PAGE_114, 60) + AFTER, flags);
		assertNull("in the flow", positioningContainer(doc));
		Element table = foTable(doc);
		assertFalse("the break is on the spacer", "page".equals(table.getAttribute("break-before")));
		Node n = table.getPreviousSibling();
		while (n != null && !(n instanceof Element)) n = n.getPreviousSibling();
		Element spacer = (Element) n;
		assertEquals("block-container", spacer.getLocalName());
		assertEquals("page", spacer.getAttribute("break-before"));
		assertEquals("tblpY less the body's top", 42.0, pt(spacer.getAttribute("height")), 0.05);
		// a short one fits below its tblpY: as before, no break
		doc = fo(TEN_BEFORE + wideTable(PAGE_114, 3) + AFTER, flags);
		NodeList all = doc.getElementsByTagNameNS(FO_NS, "*");
		for (int i = 0; i < all.getLength(); i++) {
			assertFalse("no page break for a short one", "page".equals(((Element) all.item(i)).getAttribute("break-before")));
		}
	}

	@Test public void tallTableAfterTextVisitor() throws Exception { aTallTableAfterTextStartsTheNextPage(Docx4J.FLAG_NONE); }
	@Test public void tallTableAfterTextXslt() throws Exception { aTallTableAfterTextStartsTheNextPage(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/** A full-width table whose rows hold paragraphs that wrap: three rows, each two paragraphs of 920 characters. */
	private static String wrappingTable(String tblpPr) {
		StringBuilder words = new StringBuilder();
		for (int i = 0; i < 40; i++) words.append("alpha beta gamma delta ");
		StringBuilder sb = new StringBuilder("<w:tbl><w:tblPr>" + tblpPr + "<w:tblLayout w:type=\"fixed\"/>"
				+ "<w:tblW w:type=\"dxa\" w:w=\"8800\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"8800\"/></w:tblGrid>");
		for (int i = 1; i <= 3; i++) {
			sb.append("<w:tr><w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"8800\"/></w:tcPr>");
			for (int p = 0; p < 2; p++) sb.append("<w:p><w:r><w:t>").append(words.toString().trim()).append("</w:t></w:r></w:p>");
			sb.append("</w:tc></w:tr>");
		}
		return sb.append("</w:tbl>").toString();
	}

	/** A table tall by what its cells hold, not by its rows' number or stated heights, starts the next page too: its
	 *  height's lower bound counts each paragraph's lines as its words fill the cell (ndb ec4df76243, whose bulleted
	 *  cells made Word's table about 610pt where the bound counted 392pt, a line a paragraph, and kept it positioned).
	 *  Here six paragraphs that wrap to some ten lines each: about 800pt, where a line a paragraph is under 100pt. */
	private void aTableTallByItsTextStartsTheNextPage(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(TEN_BEFORE + wrappingTable(PAGE_114) + AFTER, flags);
		assertNull("in the flow", positioningContainer(doc));
		Element spacer = before(foTable(doc));
		assertEquals("block-container", spacer.getLocalName());
		assertEquals("the spacer carries the page break", "page", spacer.getAttribute("break-before"));
	}

	/** Touching text-anchored tables at one position, kept apart (one fixed, the next autofit: the parts of a table a
	 *  compare split at its inserted rows), are drawn over one another there, as Word draws them (gold-w24
	 *  compare-text, parts-text): the shorter in a zero-height wrapper just before the taller, the text after
	 *  following the taller.  CR-032 phase 6 step 3. */
	private void touchingTextAnchoredOverlap(int flags) throws Exception {
		String text = "<w:tblpPr w:leftFromText=\"180\" w:rightFromText=\"180\" w:vertAnchor=\"text\" w:horzAnchor=\"margin\""
				+ " w:tblpXSpec=\"center\" w:tblpY=\"1\"/>";
		String shortOne = wideTable(text, 2);
		String tallOne = wideTable(text, 5).replace("<w:tblLayout w:type=\"fixed\"/>", "");
		org.w3c.dom.Document doc = fo(TEN_BEFORE + shortOne + tallOne + AFTER, flags);
		NodeList tables = doc.getElementsByTagNameNS(FO_NS, "table");
		assertEquals(2, tables.getLength());
		Element shortTable = (Element) tables.item(0), tallTable = (Element) tables.item(1);
		Element abs = shortTable;
		while (abs != null && !"absolute".equals(abs.getAttribute("absolute-position"))) {
			abs = abs.getParentNode() instanceof Element ? (Element) abs.getParentNode() : null;
		}
		assertNotNull("the shorter in an absolutely positioned container", abs);
		Element wrapper = (Element) abs.getParentNode();
		assertEquals("0pt", wrapper.getAttribute("height"));
		Node n = wrapper.getNextSibling();
		while (n != null && !(n instanceof Element)) n = n.getNextSibling();
		assertTrue("the taller right after the wrapper", n == tallTable || n == tallTable.getParentNode());
		for (Node p = tallTable.getParentNode(); p instanceof Element; p = p.getParentNode()) {
			assertFalse("the taller stays in the flow", "absolute".equals(((Element) p).getAttribute("absolute-position")));
		}
	}

	@Test public void touchingTextAnchoredOverlapVisitor() throws Exception { touchingTextAnchoredOverlap(Docx4J.FLAG_NONE); }
	@Test public void touchingTextAnchoredOverlapXslt() throws Exception { touchingTextAnchoredOverlap(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	@Test public void tableTallByItsTextVisitor() throws Exception { aTableTallByItsTextStartsTheNextPage(Docx4J.FLAG_NONE); }
	@Test public void tableTallByItsTextXslt() throws Exception { aTableTallByItsTextStartsTheNextPage(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/** At the body's top (tblpY 72pt, gold-w21 float-page-above-flow-tall): no spacer, the table opens the next page. */
	@Test public void tallTableAtTheBodyTop() throws Exception {
		org.w3c.dom.Document doc = fo("<w:p><w:r><w:t>before</w:t></w:r></w:p>"
				+ wideTable(PAGE_114.replace("2280", "1440"), 60) + AFTER, Docx4J.FLAG_NONE);
		assertNull(positioningContainer(doc));
		assertEquals("page", foTable(doc).getAttribute("break-before"));
	}

	/** docx4j.convert.out.fo.tables.tallToNextPage=false leaves it where it stands. */
	@Test public void tallToNextPageCanBeTurnedOff() throws Exception {
		org.docx4j.Docx4jProperties.setProperty(org.docx4j.convert.out.fo.WordLayoutFixups.TALL_TO_NEXT_PAGE, false);
		try {
			org.w3c.dom.Document doc = fo(TEN_BEFORE + wideTable(PAGE_114, 60) + AFTER, Docx4J.FLAG_NONE);
			NodeList all = doc.getElementsByTagNameNS(FO_NS, "*");
			for (int i = 0; i < all.getLength(); i++) {
				assertFalse("no page break", "page".equals(((Element) all.item(i)).getAttribute("break-before")));
			}
		} finally {
			org.docx4j.Docx4jProperties.setProperty(org.docx4j.convert.out.fo.WordLayoutFixups.TALL_TO_NEXT_PAGE, true);
		}
	}

	/** A table with no w:tblpPr is untouched. */
	private void checkPlainTableUnaffected(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(body(""), flags);
		assertNull(positioningContainer(doc));
		assertEquals(0.0, pt(foTable(doc).getAttribute("start-indent")), 0.01);
	}

	@Test public void pageAnchoredVisitor() throws Exception { checkPageAnchored(Docx4J.FLAG_NONE); }
	@Test public void pageAnchoredXslt() throws Exception { checkPageAnchored(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	@Test public void bottomOfMarginBoxVisitor() throws Exception { checkBottomOfMarginBox(Docx4J.FLAG_NONE); }
	@Test public void bottomOfMarginBoxXslt() throws Exception { checkBottomOfMarginBox(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	@Test public void centreOfPageVisitor() throws Exception { checkCentreOfPage(Docx4J.FLAG_NONE); }
	@Test public void centreOfPageXslt() throws Exception { checkCentreOfPage(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	/** keep-together is inherited and the float goes inside its anchor's block, so an anchor with w:keepLines
	 *  held every row of the table together (be1fd554f4, gate x630); Word splits a floating table at the foot
	 *  whatever its anchor's w:keepLines and w:keepNext (probes float-anchor-keeplines-*, 2026-12-08).  The
	 *  float resets the keep; the anchor still keeps its own lines together.  @since 17.3.9 */
	private void aKeptAnchorDoesNotHoldTheTable(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(table("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\""
				+ " w:leftFromText=\"180\" w:rightFromText=\"180\" w:tblpX=\"4500\" w:tblpY=\"1440\"/>")
				+ "<w:p><w:pPr><w:keepNext/><w:keepLines/></w:pPr><w:r><w:t>anchor</w:t></w:r></w:p>", flags);
		Element fl = floatContainer(doc);
		assertNotNull("a text-anchored table floats", fl);
		Element anchor = (Element) fl.getParentNode();
		assertEquals("the anchor keeps its lines together", "always", anchor.getAttribute("keep-together.within-page"));
		assertEquals("the float does not inherit it", "auto", fl.getAttribute("keep-together.within-page"));
		assertEquals("auto", fl.getAttribute("keep-together.within-column"));
	}

	@Test public void keptAnchorVisitor() throws Exception { aKeptAnchorDoesNotHoldTheTable(Docx4J.FLAG_NONE); }
	@Test public void keptAnchorXslt() throws Exception { aKeptAnchorDoesNotHoldTheTable(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	@Test public void textAnchoredVisitor() throws Exception { checkTextAnchoredFloats(Docx4J.FLAG_NONE); }
	@Test public void textAnchoredXslt() throws Exception { checkTextAnchoredFloats(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	@Test public void pageHorizontalAnchorVisitor() throws Exception { checkPageHorizontalAnchor(Docx4J.FLAG_NONE); }
	@Test public void pageHorizontalAnchorXslt() throws Exception { checkPageHorizontalAnchor(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	@Test public void plainTableVisitor() throws Exception { checkPlainTableUnaffected(Docx4J.FLAG_NONE); }
	@Test public void plainTableXslt() throws Exception { checkPlainTableUnaffected(Docx4J.FLAG_EXPORT_PREFER_XSL); }

	private static WordprocessingMLPackage pkg(String tblpPr) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getDocumentSettingsPart().setWordCompatSetting("compatibilityMode", "15");
		pkg.getMainDocumentPart().setJaxbElement((Document)XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body(tblpPr) + SECT_PR + "</w:body></w:document>"));
		return pkg;
	}

	/** FOP must lay the positioned table out where the container puts it: the fixed
	 *  viewport is at (197.65pt, 144pt) from the page's top left corner. */
	private void fopPlacesThePositionedTable(int flags) throws Exception {
		org.w3c.dom.Document at = areaTree(pkg("<w:tblpPr w:vertAnchor=\"page\" w:horzAnchor=\"margin\""
				+ " w:tblpXSpec=\"center\" w:tblpY=\"2880\"/>"), flags);
		boolean found = false;
		StringBuilder seen = new StringBuilder();
		NodeList blocks = at.getElementsByTagName("block");
		for (int i = 0; i < blocks.getLength(); i++) {
			Element b = (Element) blocks.item(i);
			if (!"fixed".equals(b.getAttribute("positioning"))) continue;
			seen.append(b.getAttribute("left-position")).append('/')
					.append(b.getAttribute("top-position")).append(' ');
			double left = Double.parseDouble(b.getAttribute("left-position")) / 1000;
			double top = Double.parseDouble(b.getAttribute("top-position")) / 1000;
			if (Math.abs(left - (72 + (COLUMN_PT - TABLE_PT) / 2)) < 0.5 && Math.abs(top - 144) < 0.5) {
				found = true;
			}
		}
		assertTrue("no fixed viewport at the table's position; saw " + seen, found);
		assertTrue("nothing was laid out", lineCount(at) >= 3);
	}

	@Test public void fopPlacesTheTableVisitor() throws Exception {
		fopPlacesThePositionedTable(Docx4J.FLAG_NONE);
	}

	@Test public void fopPlacesTheTableXslt() throws Exception {
		fopPlacesThePositionedTable(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** FOP must flow the text beside the floated table: the lines next to it are shorter
	 *  than the column by the table and its w:leftFromText (measured on the table-floating
	 *  probe, where Word's lines beside the table stop at 285.8 in a column which runs to
	 *  523.3, and the table's own text is at 302.7). */
	private void fopFlowsTextBesideTheFloat(int flags) throws Exception {
		String prose = "Pagination is the process of dividing a document into discrete pages,"
				+ " either electronic pages or printed pages. Ut enim ad minim veniam, quis"
				+ " nostrud exercitation ullamco laboris nisi ut aliquip ex ea commodo.";
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getDocumentSettingsPart().setWordCompatSetting("compatibilityMode", "15");
		pkg.getMainDocumentPart().setJaxbElement((Document)XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>"
				+ table("<w:tblpPr w:vertAnchor=\"text\" w:horzAnchor=\"margin\""
						+ " w:leftFromText=\"180\" w:tblpX=\"4500\"/>")
				+ "<w:p><w:r><w:t>" + prose + "</w:t></w:r></w:p>"
				+ SECT_PR + "</w:body></w:document>"));
		org.w3c.dom.Document at = areaTree(pkg, flags);

		double narrowest = Double.MAX_VALUE;
		int proseLines = 0;
		NodeList lines = at.getElementsByTagName("lineArea");
		for (int i = 0; i < lines.getLength(); i++) {
			Element line = (Element) lines.item(i);
			if (line.getTextContent().trim().length() < 20) continue; // not the table's
			proseLines++;
			narrowest = Math.min(narrowest, Double.parseDouble(line.getAttribute("ipd")) / 1000);
		}
		assertTrue("no line was laid out", proseLines > 0);
		// the column is 451.3 wide; the float takes 9 (leftFromText) + 200 (the table) +
		// 26.3 (what is left of the column beyond it), leaving 216 for the lines beside it
		assertEquals("the lines beside the table should stop short of it",
				216.0, narrowest, 1.0);
	}

	@Test public void fopFlowsTextBesideVisitor() throws Exception {
		fopFlowsTextBesideTheFloat(Docx4J.FLAG_NONE);
	}

	@Test public void fopFlowsTextBesideXslt() throws Exception {
		fopFlowsTextBesideTheFloat(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}
}
