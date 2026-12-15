package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Text boxes are painted, and where Word puts them (CR-001, real documents).
 *
 * <p>A VML text box (w:pict/v:shape/v:textbox) used to be emitted as a
 * block-container with position="absolute" - not an XSL-FO property - and a top
 * but no left, width or height, nested inside an fo:inline, so FOP painted
 * nothing and letterheads built from text boxes were simply lost.  A DrawingML
 * shape's text box (wps:wsp/wps:txbx) never reached the FO at all.  Both are now
 * placed as an anchored picture is, by WordLayoutFixups.</p>
 */
public class TextBoxLayoutTest extends AbstractXSLFOTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String NS = W
			+ " xmlns:v=\"urn:schemas-microsoft-com:vml\""
			+ " xmlns:w10=\"urn:schemas-microsoft-com:office:word\""
			+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
			+ " xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"";
	private static final String FO_NS = "http://www.w3.org/1999/XSL/Format";

	/** A4 portrait, 1in margins. */
	private static final String SECT_PR = "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
			+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/></w:sectPr>";

	private static final String BOX_TEXT = "Text box content";

	/** A text box 90pt from the paragraph's top and 100pt in from the column. */
	private static final String VML_TEXT_BOX =
			"<w:p><w:r><w:pict><v:shape id=\"Text Box 2\" type=\"#_x0000_t202\" stroked=\"f\""
			+ " style=\"position:absolute;margin-left:100pt;margin-top:90pt;width:180pt;height:30pt;"
			+ "mso-position-horizontal:absolute;mso-position-horizontal-relative:text;"
			+ "mso-position-vertical:absolute;mso-position-vertical-relative:text\">"
			+ "<v:textbox inset=\"0,0,0,0\"><w:txbxContent>"
			+ "<w:p><w:r><w:t>" + BOX_TEXT + "</w:t></w:r></w:p>"
			+ "</w:txbxContent></v:textbox></v:shape></w:pict></w:r></w:p>";

	/** The same box as a DrawingML shape, positioned from the paragraph. */
	private static final String DML_TEXT_BOX =
			"<w:p><w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\""
			+ " simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\" locked=\"0\""
			+ " layoutInCell=\"1\" allowOverlap=\"1\">"
			+ "<wp:simplePos x=\"0\" y=\"0\"/>"
			+ "<wp:positionH relativeFrom=\"column\"><wp:posOffset>1270000</wp:posOffset></wp:positionH>"
			+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>1143000</wp:posOffset></wp:positionV>"
			+ "<wp:extent cx=\"2286000\" cy=\"381000\"/><wp:wrapNone/><wp:docPr id=\"1\" name=\"Text Box 1\"/>"
			+ "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">"
			+ "<wps:wsp><wps:cNvSpPr txBox=\"1\"/><wps:spPr/>"
			+ "<wps:txbx><w:txbxContent><w:p><w:r><w:t>" + BOX_TEXT + "</w:t></w:r></w:p></w:txbxContent></wps:txbx>"
			+ "<wps:bodyPr/></wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r></w:p>";

	private static WordprocessingMLPackage pkg(String box) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document)XmlUtils.unmarshalString(
				"<w:document " + NS + "><w:body>"
				+ box
				+ "<w:p><w:r><w:t>body text</w:t></w:r></w:p>"
				+ SECT_PR + "</w:body></w:document>"));
		return pkg;
	}

	private static org.w3c.dom.Document fo(String box, int flags) throws Exception {
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg(box));
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
	}

	/** The absolutely positioned container holding the box's text. */
	private static Element positionedBox(org.w3c.dom.Document doc) {
		NodeList nl = doc.getElementsByTagNameNS(FO_NS, "block-container");
		for (int i = 0; i < nl.getLength(); i++) {
			Element el = (Element)nl.item(i);
			if (el.getTextContent().contains(BOX_TEXT)
					&& el.getAttribute("absolute-position").length() > 0) return el;
		}
		return null;
	}

	private void placedAbsolutely(String box, int flags, String width, String height, String top) throws Exception {
		org.w3c.dom.Document doc = fo(box, flags);
		Element container = positionedBox(doc);
		assertNotNull("the text box was not painted (no absolutely positioned container)", container);
		assertEquals("absolute", container.getAttribute("absolute-position"));
		assertEquals("100pt", container.getAttribute("left"));
		/* FOP places top at the container's content edge, so it is the box's 90pt plus its
		 * top inset (17.3.1; textbox-inset-stroke-list: Word's text starts that far down) */
		assertEquals(top, container.getAttribute("top"));
		/* The box is 180 x 30pt.  Down the page the container's content box is that
		 * less the top and bottom insets, which are padding.  Across the line only the
		 * end inset is padding: the start inset is start-indent, because FOP measures a
		 * block-container's children from its content rectangle and would otherwise
		 * throw a padding-left away (@since 17.1.0 - Word's text starts at the shape
		 * edge plus the inset, and ours started on the edge). */
		assertEquals(width, container.getAttribute("width"));
		assertEquals(height, container.getAttribute("height"));
		// and it takes no space in the flow: the container it sits in is zero-height
		Element wrapper = (Element)container.getParentNode();
		assertEquals("0pt", wrapper.getAttribute("height"));
		// no non-FO position property survives
		assertEquals("", container.getAttribute("position"));
	}

	@Test
	public void vmlTextBoxVisitor() throws Exception {
		placedAbsolutely(VML_TEXT_BOX, Docx4J.FLAG_NONE, "180pt", "30pt", "90pt");
	}

	@Test
	public void vmlTextBoxXslt() throws Exception {
		placedAbsolutely(VML_TEXT_BOX, Docx4J.FLAG_EXPORT_PREFER_XSL, "180pt", "30pt", "90pt");
	}

	@Test
	public void drawingMLTextBoxVisitor() throws Exception {
		// no wps:bodyPr insets, so Word's defaults: 0.1in left and right, 0.05in top and bottom
		placedAbsolutely(DML_TEXT_BOX, Docx4J.FLAG_NONE, "172.8pt", "22.8pt", "93.6pt");
	}

	@Test
	public void drawingMLTextBoxXslt() throws Exception {
		placedAbsolutely(DML_TEXT_BOX, Docx4J.FLAG_EXPORT_PREFER_XSL, "172.8pt", "22.8pt", "93.6pt");
	}

	/** A box Word wraps text around that fills the column reserves its height where
	 *  Word puts it, rather than being given to fo:float (FOP's side floats throw on
	 *  documents in this corpus) or overlaying the text. */
	@Test
	public void aWideWrappedTextBoxReservesItsHeight() throws Exception {
		// 400pt of a 451.3pt column: Word has no room to flow text beside it
		String wrapped = VML_TEXT_BOX.replace("width:180pt", "width:400pt")
				.replace("</v:textbox>", "</v:textbox><w10:wrap type=\"square\"/>");
		org.w3c.dom.Document doc;
		// on a renderer which keeps a marked box on its page it is an obstacle instead (below)
		org.docx4j.convert.out.fo.CapabilitySwitches.keepOnPage(false);
		try {
			doc = fo(wrapped, Docx4J.FLAG_NONE);
		} finally {
			org.docx4j.convert.out.fo.CapabilitySwitches.keepOnPage(null);
		}
		assertTrue("a wrapped text box should not be an fo:float",
				doc.getElementsByTagNameNS(FO_NS, "float").getLength() == 0);
		// the reservation is its offset and its height, 90 + 30pt, in the flow; the box in it at its offset and x
		// (CR-086 phase 4a: in the flow the box's own start-indent had set it its inset right of Word's)
		Element wrapper = null;
		NodeList nl = doc.getElementsByTagNameNS(FO_NS, "block-container");
		for (int i = 0; i < nl.getLength(); i++) {
			Element el = (Element)nl.item(i);
			if (el.getTextContent().contains(BOX_TEXT) && el.getAttribute("height").equals("120pt")) {
				wrapper = el;
			}
		}
		assertNotNull("no container reserving the box's space", wrapper);
		assertEquals("", wrapper.getAttribute("absolute-position"));
		Element box = null;
		for (org.w3c.dom.Node n = wrapper.getFirstChild(); n != null && box == null; n = n.getNextSibling()) {
			if (n instanceof Element) box = (Element) n;
		}
		assertNotNull(box);
		assertEquals("absolute", box.getAttribute("absolute-position"));
		assertEquals("100pt", box.getAttribute("left"));
		assertTrue(box.getAttribute("top"), box.getAttribute("top").startsWith("9"));
	}

	/** Where the renderer keeps a marked box on its page (fop/CR-100), and with
	 *  docx4j.convert.out.fo.floats.narrowBoxAsObstacle (this box has 91pt beside it, room for a line), the same box
	 *  is positioned at its offset, taking no room, and is a marked square obstacle kept on its page. */
	@Test
	public void aWideWrappedTextBoxIsAKeptObstacleWhereTheRendererKeepsIt() throws Exception {
		org.junit.Assume.assumeTrue("the renderer has anchored bands and obstacles to mark",
				org.docx4j.convert.out.fo.FopCapabilities.has(org.docx4j.convert.out.fo.FopCapabilities.Capability.ANCHORED_DRAWING_BAND)
				&& org.docx4j.convert.out.fo.FopCapabilities.has(org.docx4j.convert.out.fo.FopCapabilities.Capability.OBSTACLES_IN_THE_LINE));
		String wrapped = VML_TEXT_BOX.replace("width:180pt", "width:400pt")
				.replace("</v:textbox>", "</v:textbox><w10:wrap type=\"square\"/>");
		org.w3c.dom.Document doc;
		org.docx4j.convert.out.fo.CapabilitySwitches.keepOnPage(true);
		org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.floats.narrowBoxAsObstacle", "true");
		try {
			doc = fo(wrapped, Docx4J.FLAG_NONE);
		} finally {
			org.docx4j.convert.out.fo.CapabilitySwitches.keepOnPage(null);
			org.docx4j.Docx4jProperties.getProperties().remove("docx4j.convert.out.fo.floats.narrowBoxAsObstacle");
		}
		Element box = null;
		NodeList nl = doc.getElementsByTagNameNS(FO_NS, "block-container");
		for (int i = 0; i < nl.getLength(); i++) {
			Element el = (Element)nl.item(i);
			if (el.getTextContent().contains(BOX_TEXT) && "absolute".equals(el.getAttribute("absolute-position"))) box = el;
		}
		assertNotNull("the box is positioned", box);
		assertEquals("0pt", ((Element) box.getParentNode()).getAttribute("height"));
		assertEquals("100pt", box.getAttribute("left"));
		assertEquals("square", box.getAttributeNS("http://xmlgraphics.apache.org/fop/extensions", "wrap"));
		assertEquals("word", box.getAttributeNS("http://docx4j.org/fop/word-layout", "anchored-band"));
		// the foot by the document's compatibility mode (this one states none)
		String keep = box.getAttributeNS("http://docx4j.org/fop/word-layout", "keep-on-page");
		assertTrue(keep, "body".equals(keep) || "paper".equals(keep));
	}

	private static boolean sideFloatEdges() {
		return org.docx4j.convert.out.fo.FopCapabilities.has(
				org.docx4j.convert.out.fo.FopCapabilities.Capability.SIDE_FLOAT_EDGES);
	}

	private static boolean clearAfterSideFloat() {
		return org.docx4j.convert.out.fo.FopCapabilities.has(
				org.docx4j.convert.out.fo.FopCapabilities.Capability.CLEAR_AFTER_SIDE_FLOAT);
	}

	private static boolean floatOffset() {
		return org.docx4j.convert.out.fo.FopCapabilities.has(
				org.docx4j.convert.out.fo.FopCapabilities.Capability.FLOAT_OFFSET);
	}

	private static final String FOX_NS = "http://xmlgraphics.apache.org/fop/extensions";

	/** A wide box with at least 72pt beside it, in a paragraph with text of its own: Word
	 *  sets the text beside the box (probes vml-box-beside-portrait/-landscape, six cases
	 *  at baseline 83.30; 10855's rubric heading).  On a renderer with side-float-edges the
	 *  box is positioned and its band kept clear by an empty float in the paragraph
	 *  (WordLayoutFixups.textBesideBand); on Apache FOP it reserves its height as before. */
	@Test
	public void aWideWrappedBoxWithRoomBesideKeepsABand() throws Exception {
		// 300pt at x=100 of a 451.3pt column: 91pt to its left after the 9pt wrap distance
		String wrapped = VML_TEXT_BOX.replace("width:180pt", "width:300pt")
				.replace("</v:textbox>", "</v:textbox><w10:wrap type=\"square\"/>")
				.replace("</w:pict></w:r></w:p>", "</w:pict></w:r><w:r><w:t>heading beside the box</w:t></w:r></w:p>");
		org.w3c.dom.Document doc = fo(wrapped, Docx4J.FLAG_NONE);
		NodeList floats = doc.getElementsByTagNameNS(FO_NS, "float");
		if (sideFloatEdges()) {
			assertEquals("the band", 1, floats.getLength());
			Element band = (Element) floats.item(0);
			assertEquals("the room is on the left, so the band floats right", "right", band.getAttribute("float"));
			Element inner = (Element) band.getFirstChild();
			assertEquals("a block inside the float (FOP-3331)", "block", inner.getLocalName());
			Element holder = (Element) inner.getFirstChild();
			assertEquals("block-container", holder.getLocalName());
			// the band: from the box's wrap edge (100 - 9) to the column's edge, as tall as
			// offset + height + bottom wrap distance (90 + 30 + 0); on a renderer with
			// float-offset (fork CR-023, 2.11-docx4j.6) the offset is the float's own and the
			// band is the box's height
			assertEquals(451.3 - 91, Double.parseDouble(holder.getAttribute("width").replace("pt", "")), 0.1);
			if (floatOffset()) {
				assertEquals(90.0, Double.parseDouble(band.getAttributeNS(FOX_NS, "float-offset").replace("pt", "")), 0.1);
				assertEquals(30.0, Double.parseDouble(holder.getAttribute("height").replace("pt", "")), 0.1);
			} else {
				assertEquals(120.0, Double.parseDouble(holder.getAttribute("height").replace("pt", "")), 0.1);
			}
			assertNotNull("the box is positioned, not reserved", positionedBox(doc));
		} else {
			assertEquals(0, floats.getLength());
			assertNull(positionedBox(doc));
		}
	}

	/** Word puts a table whose anchor paragraph follows the box's below the box.  A renderer
	 *  with clear-after-side-float (fork CR-022) gets clear on the table, which then starts at
	 *  the band's foot (10855's rubric table at Word's y, gate b191); one without it keeps the
	 *  band withheld where a table follows, the box reserving its height (FOP drew the table
	 *  over the box, b172). */
	@Test
	public void aTableAfterTheBoxClearsTheBandOrWithholdsIt() throws Exception {
		String wrapped = VML_TEXT_BOX.replace("width:180pt", "width:300pt")
				.replace("</v:textbox>", "</v:textbox><w10:wrap type=\"square\"/>")
				.replace("</w:pict></w:r></w:p>", "</w:pict></w:r><w:r><w:t>heading beside the box</w:t></w:r></w:p>"
						+ "<w:tbl><w:tblPr><w:tblW w:type=\"dxa\" w:w=\"9026\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"9026\"/></w:tblGrid>"
						+ "<w:tr><w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"9026\"/></w:tcPr><w:p><w:r><w:t>table below the box</w:t></w:r></w:p></w:tc></w:tr></w:tbl>");
		org.w3c.dom.Document doc = fo(wrapped, Docx4J.FLAG_NONE);
		NodeList floats = doc.getElementsByTagNameNS(FO_NS, "float");
		NodeList tables = doc.getElementsByTagNameNS(FO_NS, "table");
		assertTrue(tables.getLength() > 0);
		Element table = (Element) tables.item(0);
		Element wrapper = (Element) table.getParentNode();
		if (sideFloatEdges() && clearAfterSideFloat()) {
			assertEquals("the band", 1, floats.getLength());
			String side = ((Element) floats.item(0)).getAttribute("float");
			// clear goes on what follows the paragraph: the table's wrapper block where it
			// has one, else the table itself (WordLayoutFixups.tableAfter)
			String clear = wrapper.getAttribute("clear");
			if (clear.isEmpty()) clear = table.getAttribute("clear");
			assertEquals("clear on the table (or its wrapper block), the band's side", side, clear);
		} else {
			assertEquals("the band withheld: a table follows", 0, floats.getLength());
			assertEquals("", wrapper.getAttribute("clear"));
			assertNull("the box reserves its height", positionedBox(doc));
		}
	}

	/** A VML box of the document's own, relative to the text, is measured from its
	 *  paragraph's top before the paragraph's space-before (vml-box-anchor-space-before:
	 *  Word's box sits that much higher than one measured after it); one relative to the
	 *  line, and VML that is a DrawingML shape's mc:Fallback (Word lays out the Choice;
	 *  corpus document 9775) keep the old reading.  A DrawingML box positioned from its
	 *  paragraph kept it too until 17.3.8: it is measured as the VML box is (issue 705's
	 *  item 3, Word round dx17-i705-w1, measured on a picture), one positioned from the line
	 *  as before.  @since 17.3.1 */
	@Test
	public void aTextRelativeBoxIsMeasuredFromAboveTheSpaceBefore() throws Exception {
		String spaced = VML_TEXT_BOX.replaceFirst("<w:p>", "<w:p><w:pPr><w:spacing w:before=\"360\"/></w:pPr>");
		assertEquals("the box's 90pt less the paragraph's 18pt before", "72pt",
				positionedBox(fo(spaced, Docx4J.FLAG_NONE)).getAttribute("top"));
		assertEquals("the XSLT pathway's VML has no parents to say it is the document's own", "90pt",
				positionedBox(fo(spaced, Docx4J.FLAG_EXPORT_PREFER_XSL)).getAttribute("top"));
		String fallback = spaced.replace("<w:r><w:pict>",
				"<w:r><mc:AlternateContent xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\">"
				+ "<mc:Choice Requires=\"wps\"><w:t>choice</w:t></mc:Choice><mc:Fallback><w:pict>")
				.replace("</w:pict></w:r>", "</w:pict></mc:Fallback></mc:AlternateContent></w:r>");
		// the Fallback is drawn only with the Choice not preferred (docx4j.jaxb.mc.preferChoice wps by default
		// since 17.3.7)
		String before = org.docx4j.Docx4jProperties.getProperty(org.docx4j.jaxb.McSelection.PROPERTY,
				org.docx4j.jaxb.McSelection.PREFER_CHOICE_DEFAULT);
		org.docx4j.Docx4jProperties.setProperty(org.docx4j.jaxb.McSelection.PROPERTY, "");
		try {
			assertEquals("a DrawingML shape's VML Fallback is not moved", "90pt",
					positionedBox(fo(fallback, Docx4J.FLAG_NONE)).getAttribute("top"));
		} finally {
			org.docx4j.Docx4jProperties.setProperty(org.docx4j.jaxb.McSelection.PROPERTY, before);
		}
		String line = spaced.replace("mso-position-vertical-relative:text", "mso-position-vertical-relative:line");
		assertEquals("a box relative to the line is not moved", "90pt",
				positionedBox(fo(line, Docx4J.FLAG_NONE)).getAttribute("top"));
		String dml = DML_TEXT_BOX.replaceFirst("<w:p>", "<w:p><w:pPr><w:spacing w:before=\"360\"/></w:pPr>");
		for (int flags : new int[] { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			assertEquals("DrawingML from its paragraph: the box's 90pt and its 3.6pt inset less the 18pt before", "75.6pt",
					positionedBox(fo(dml, flags)).getAttribute("top"));
			assertEquals("DrawingML from the line is not moved", "93.6pt",
					positionedBox(fo(dml.replace("relativeFrom=\"paragraph\"", "relativeFrom=\"line\""), flags)).getAttribute("top"));
			/* HTML auto spacing before is stepped back over as a stated space is (Word round dx17-i705-w2: a wps box
			 * 14.37pt above the first baseline with 14pt stated and with w:beforeAutospacing alike); but the
			 * document's first paragraph has none of it (round dx17-i705-w3), so nothing to step back over there */
			String auto = dml.replace("w:before=\"360\"", "w:before=\"100\" w:beforeAutospacing=\"1\"");
			assertEquals("auto spacing before, the document's first paragraph: none of it", "93.6pt",
					positionedBox(fo(auto, flags)).getAttribute("top"));
			assertEquals("auto spacing before, after a paragraph with no space after: its 14pt stepped back over", "79.6pt",
					positionedBox(fo("<w:p><w:pPr><w:spacing w:after=\"0\"/></w:pPr><w:r><w:t>before</w:t></w:r></w:p>" + auto, flags))
							.getAttribute("top"));
		}
	}

	/** The paragraph's top a text-relative VML box is measured from lies below the previous
	 *  paragraph's space-after, which covers that much of this one's space-before, and above
	 *  the paragraph's top border and its padding (vml-box-anchor-reference: Word's box 6.00pt
	 *  lower after a paragraph with 6pt after, 1.95pt higher under a 1pt border 1pt off the
	 *  text).  @since 17.3.6 */
	@Test
	public void aTextRelativeBoxIsMeasuredFromWordsParagraphTop() throws Exception {
		String spaced = VML_TEXT_BOX.replaceFirst("<w:p>", "<w:p><w:pPr><w:spacing w:before=\"360\"/></w:pPr>");
		String afterSix = "<w:p><w:pPr><w:spacing w:after=\"120\"/></w:pPr><w:r><w:t>before</w:t></w:r></w:p>" + spaced;
		assertEquals("the box's 90pt less the 12pt of space-before the 6pt after leaves", "78pt",
				positionedBox(fo(afterSix, Docx4J.FLAG_NONE)).getAttribute("top"));
		String afterMore = afterSix.replace("w:after=\"120\"", "w:after=\"480\"");
		assertEquals("none of it where the space-after is the larger", "90pt",
				positionedBox(fo(afterMore, Docx4J.FLAG_NONE)).getAttribute("top"));
		String bordered = VML_TEXT_BOX.replaceFirst("<w:p>", "<w:p><w:pPr><w:pBdr><w:top w:val=\"single\" w:sz=\"8\""
				+ " w:space=\"1\" w:color=\"000000\"/></w:pBdr><w:spacing w:before=\"360\"/></w:pPr>");
		org.w3c.dom.Document doc = fo(bordered, Docx4J.FLAG_NONE);
		Element border = null;
		NodeList blocks = doc.getElementsByTagNameNS(FO_NS, "block");
		for (int i = 0; i < blocks.getLength() && border == null; i++) {
			if (((Element)blocks.item(i)).hasAttribute("border-top-width")) border = (Element)blocks.item(i);
		}
		assertNotNull("no bordered block", border);
		double width = Double.parseDouble(border.getAttribute("border-top-width").replace("pt", ""));
		double padding = Double.parseDouble(border.getAttribute("padding-top").replace("pt", ""));
		assertEquals(1.0, padding, 0.001);
		double top = Double.parseDouble(positionedBox(doc).getAttribute("top").replace("pt", ""));
		assertEquals("the box's 90pt less the 18pt before, the border and its padding", 90 - 18 - width - padding, top, 0.001);
	}

	/** A narrower one is placed where Word puts it and takes no space: Word flows the
	 *  text beside it, and several such boxes side by side (a planner built from text
	 *  boxes) would otherwise cost a page each. */
	@Test
	public void aNarrowWrappedTextBoxIsPlacedWhereWordPutsIt() throws Exception {
		String wrapped = VML_TEXT_BOX.replace("</v:textbox>",
				"</v:textbox><w10:wrap type=\"square\"/>");
		Element container = positionedBox(fo(wrapped, Docx4J.FLAG_NONE));
		assertNotNull("the narrow wrapped box was not placed", container);
		assertEquals("100pt", container.getAttribute("left"));
		assertEquals("0pt", ((Element)container.getParentNode()).getAttribute("height"));
	}

	/** The text really is painted, at the box's position: 72pt page margin + 100pt. */
	@Test
	public void theTextIsPaintedWhereWordPutsIt() throws Exception {
		org.w3c.dom.Document areaTree = areaTree(pkg(VML_TEXT_BOX), Docx4J.FLAG_NONE);
		Element viewport = null;
		NodeList blocks = areaTree.getElementsByTagName("block");
		for (int i = 0; i < blocks.getLength(); i++) {
			Element block = (Element)blocks.item(i);
			if ("absolute".equals(block.getAttribute("positioning"))
					&& block.getTextContent().contains(BOX_TEXT)) viewport = block;
		}
		assertNotNull("the text box has no area in the rendered page", viewport);
		// in millipoints, from the column's left edge and the paragraph's top
		assertEquals("100000", viewport.getAttribute("left-position"));
		assertEquals("90000", viewport.getAttribute("top-position"));
		assertEquals("180000", viewport.getAttribute("ipd"));
		assertEquals("30000", viewport.getAttribute("bpd"));
	}
}
