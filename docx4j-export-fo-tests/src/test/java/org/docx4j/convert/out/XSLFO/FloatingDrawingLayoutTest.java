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

import java.io.ByteArrayOutputStream;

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
 * The three layout rules of issue 705, as Word was measured to follow them (round dx17-i705-w1, Word 16.0.20326), on
 * both pathways:
 * <ol>
 * <li>a floating picture with no wrap in a table cell aligned to its middle or foot counts, to its foot, in the
 * height of the content Word aligns (the picture's top 2.4, 4.5 and 6.5pt below the row's rule for top, centre and
 * bottom, where docx4j aligned the empty line: 2.15, 15.65, 29.15);</li>
 * <li>a DrawingML text box too low for its text clips it at its bounds ({@code a:noAutofit}) or grows to hold it
 * ({@code a:spAutoFit}: 18.2pt stored, 35.3pt drawn), where docx4j painted the text below the box in both;</li>
 * <li>a picture positioned from its paragraph is measured from the paragraph's top, above the part of its
 * space-before the previous paragraph's space-after does not cover (26, 12 and 0pt above the first line for 36pt
 * before after 10, 24 and 48pt), where docx4j measured from the first line.</li>
 * </ol>
 *
 * @since 17.3.8
 */
public class FloatingDrawingLayoutTest extends AbstractXSLFOTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
			+ " xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\""
			+ " xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\""
			+ " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";

	private static final String SECT_PR = "<w:sectPr><w:pgSz w:w=\"11907\" w:h=\"16839\"/>"
			+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/></w:sectPr>";

	private static final int[] FLAGS = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static byte[] png() throws Exception {
		java.awt.image.BufferedImage img =
				new java.awt.image.BufferedImage(48, 36, java.awt.image.BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	private static String anchor(String positionV, long cy, String graphic) {
		return "<w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\""
				+ " relativeHeight=\"1\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\">"
				+ "<wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>" + positionV
				+ "<wp:extent cx=\"2574284\" cy=\"" + cy + "\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/>"
				+ "<wp:wrapNone/><wp:docPr id=\"1\" name=\"Drawing 1\"/>" + graphic + "</wp:anchor></w:drawing></w:r>";
	}

	private static String positionV(String relativeFrom, long offset) {
		return "<wp:positionV relativeFrom=\"" + relativeFrom + "\"><wp:posOffset>" + offset + "</wp:posOffset></wp:positionV>";
	}

	/** A picture of the anchor's extent. */
	private static String picture(String relId, long cy) {
		return "<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">"
				+ "<pic:pic><pic:nvPicPr><pic:cNvPr id=\"2\" name=\"Picture 1\"/><pic:cNvPicPr/></pic:nvPicPr>"
				+ "<pic:blipFill><a:blip r:embed=\"" + relId + "\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>"
				+ "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"2574284\" cy=\"" + cy + "\"/></a:xfrm>"
				+ "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic>";
	}

	private static final String LABEL = "A LABEL THAT IS TOO LONG FOR ITS SHAPE: SECOND LINE";

	/** Issue 705's text box: 202.7 x 18.22pt, filled, default insets, its text needing two lines. */
	private static String textBox(String autofit, long cy) {
		return "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">"
				+ "<wps:wsp><wps:cNvSpPr txBox=\"1\"/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/>"
				+ "<a:ext cx=\"2574284\" cy=\"" + cy + "\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>"
				+ "<a:solidFill><a:srgbClr val=\"45F5F1\"/></a:solidFill><a:ln><a:noFill/></a:ln></wps:spPr>"
				+ "<wps:txbx><w:txbxContent><w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr><w:r><w:rPr><w:b/>"
				+ "<w:sz w:val=\"20\"/></w:rPr><w:t>" + LABEL + "</w:t></w:r></w:p></w:txbxContent></wps:txbx>"
				+ "<wps:bodyPr wrap=\"square\" lIns=\"91425\" tIns=\"45700\" rIns=\"91425\" bIns=\"45700\" anchor=\"t\">"
				+ autofit + "</wps:bodyPr></wps:wsp></a:graphicData></a:graphic>";
	}

	private org.w3c.dom.Document fo(WordprocessingMLPackage pkg, String body, int flags) throws Exception {
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + NS + "><w:body>" + body + SECT_PR + "</w:body></w:document>"));
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return w3cDomDocumentFromByteArray(baos.toByteArray());
	}

	private static double pt(String v) {
		return Double.parseDouble(v.replace("pt", ""));
	}

	private static Element firstElement(Node parent) {
		for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) return (Element) n;
		}
		return null;
	}

	private static Element lastElement(Node parent) {
		for (Node n = parent.getLastChild(); n != null; n = n.getPreviousSibling()) {
			if (n instanceof Element) return (Element) n;
		}
		return null;
	}

	/** The positioned container holding the picture. */
	private static Element pictureBox(org.w3c.dom.Document doc) {
		NodeList nl = doc.getElementsByTagNameNS(FO, "external-graphic");
		assertEquals("one picture", 1, nl.getLength());
		Element box = (Element) nl.item(0).getParentNode().getParentNode();
		assertEquals("absolute", box.getAttribute("absolute-position"));
		return box;
	}

	// ------------------------------------------------------------------ item 3

	private String spaced(WordprocessingMLPackage pkg, int previousAfter, String relativeFrom) throws Exception {
		String relId = org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage
				.createImagePart(pkg, png()).getSourceRelationship().getId();
		return "<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"" + previousAfter + "\"/></w:pPr><w:r><w:t>before</w:t></w:r></w:p>"
				+ "<w:p><w:pPr><w:spacing w:before=\"720\" w:after=\"0\"/></w:pPr>"
				+ anchor(positionV(relativeFrom, 0), 457200, picture(relId, 457200))
				+ "<w:r><w:t>the anchor's line</w:t></w:r></w:p>";
	}

	@Test
	public void aPictureFromItsParagraphIsMeasuredFromAboveItsSpaceBefore() throws Exception {
		for (int flags : FLAGS) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			assertEquals("36pt before, 10 of it the previous paragraph's space-after", -26.0,
					pt(pictureBox(fo(pkg, spaced(pkg, 200, "paragraph"), flags)).getAttribute("top")), 0.001);
			pkg = WordprocessingMLPackage.createPackage();
			assertEquals("24 of it", -12.0,
					pt(pictureBox(fo(pkg, spaced(pkg, 480, "paragraph"), flags)).getAttribute("top")), 0.001);
			pkg = WordprocessingMLPackage.createPackage();
			assertEquals("all of it: the paragraph's top is its first line's", 0.0,
					pt(pictureBox(fo(pkg, spaced(pkg, 960, "paragraph"), flags)).getAttribute("top")), 0.001);
			pkg = WordprocessingMLPackage.createPackage();
			assertEquals("from the line: as before", 0.0,
					pt(pictureBox(fo(pkg, spaced(pkg, 200, "line"), flags)).getAttribute("top")), 0.001);
			/* HTML auto spacing before is stepped back over as a stated space is: Word round dx17-i705-w2, a picture
			 * 24.61pt above its paragraph's first baseline with 14pt stated and with w:beforeAutospacing alike */
			pkg = WordprocessingMLPackage.createPackage();
			assertEquals("auto spacing before: its 14pt", -14.0,
					pt(pictureBox(fo(pkg, spaced(pkg, 0, "paragraph").replace("w:before=\"720\"",
							"w:before=\"100\" w:beforeAutospacing=\"1\""), flags)).getAttribute("top")), 0.001);
		}
	}

	// ------------------------------------------------------------------ a section's first paragraph

	/** Two sections, the second on a new page, its first paragraph with HTML auto spacing before (or as given). */
	private static String sections(String lastSpacing, String firstSpacing) {
		return "<w:p><w:r><w:t>Section one</w:t></w:r></w:p>"
				+ "<w:p><w:pPr><w:spacing " + lastSpacing + "/>" + SECT_PR + "</w:pPr><w:r><w:t>Section one, its last</w:t></w:r></w:p>"
				+ "<w:p><w:pPr><w:spacing " + firstSpacing + "/></w:pPr><w:r><w:t>SECTION TWO FIRST</w:t></w:r></w:p>"
				+ "<w:p><w:r><w:t>Section two, its second</w:t></w:r></w:p>";
	}

	private static final String AUTO_BEFORE = "w:before=\"100\" w:beforeAutospacing=\"1\" w:after=\"0\"";

	/** The block of section two's first paragraph. */
	private static Element sectionTwoFirst(org.w3c.dom.Document doc) {
		NodeList nl = doc.getElementsByTagNameNS(FO, "block");
		Element found = null;
		for (int i = 0; i < nl.getLength(); i++) {
			Element block = (Element) nl.item(i);
			if (block.getTextContent().startsWith("SECTION TWO FIRST") && block.hasAttribute("space-before")) found = block;
		}
		assertNotNull("section two's first paragraph", found);
		return found;
	}

	/**
	 * A section after the first, starting a new page: its first paragraph's HTML auto spacing before is a space of
	 * 14pt, less the previous section's last space-after, as a stated space is. Word round dx17-i705-w3: the first
	 * baseline at 96.50 after a last paragraph with no space after (as with 14pt stated), 86.42 after 10pt, 82.34
	 * after auto spacing after; until 17.3.8 docx4j had dropped it in all three (82.33), as it rightly does for the
	 * document's first paragraph.
	 */
	@Test
	public void aLaterSectionsFirstParagraphKeepsItsAutoSpacingBefore() throws Exception {
		for (int flags : FLAGS) {
			Element first = sectionTwoFirst(fo(WordprocessingMLPackage.createPackage(), sections("w:after=\"0\"", AUTO_BEFORE), flags));
			assertEquals("after no space after: the 14pt", 14.0, pt(first.getAttribute("space-before")), 0.001);
			assertEquals("kept at the page's top", "retain", first.getAttribute("space-before.conditionality"));
			first = sectionTwoFirst(fo(WordprocessingMLPackage.createPackage(), sections("w:after=\"200\"", AUTO_BEFORE), flags));
			assertEquals("after 10pt after: 4pt", 4.0, pt(first.getAttribute("space-before")), 0.001);
			assertEquals("retain", first.getAttribute("space-before.conditionality"));
			first = sectionTwoFirst(fo(WordprocessingMLPackage.createPackage(),
					sections("w:after=\"100\" w:afterAutospacing=\"1\"", AUTO_BEFORE), flags));
			assertEquals("after auto spacing after: none", 0.0, pt(first.getAttribute("space-before")), 0.001);
			// the control: 14pt stated
			first = sectionTwoFirst(fo(WordprocessingMLPackage.createPackage(),
					sections("w:after=\"0\"", "w:before=\"280\" w:after=\"0\""), flags));
			assertEquals("14pt stated, after no space after", 14.0, pt(first.getAttribute("space-before")), 0.001);
			// the document's first paragraph has none of its auto spacing, as before
			org.w3c.dom.Document doc = fo(WordprocessingMLPackage.createPackage(),
					"<w:p><w:pPr><w:spacing " + AUTO_BEFORE + "/></w:pPr><w:r><w:t>SECTION TWO FIRST</w:t></w:r></w:p>", flags);
			assertEquals("the document's first paragraph: dropped", 0.0, pt(sectionTwoFirst(doc).getAttribute("space-before")), 0.001);
		}
	}

	// ------------------------------------------------------------------ item 1

	/** Issue 705's table: rows of at least 42.55pt (or {@code trHeight} twips), the first cell an empty paragraph
	 *  holding a 36.5pt picture 1.9pt below its top. */
	private String table(WordprocessingMLPackage pkg, String vAlign, int trHeight, String besideThePicture) throws Exception {
		String relId = org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage
				.createImagePart(pkg, png()).getSourceRelationship().getId();
		return "<w:tbl><w:tblPr><w:tblW w:w=\"3178\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"1098\"/><w:gridCol w:w=\"2080\"/></w:tblGrid>"
				+ "<w:tr><w:trPr><w:trHeight w:val=\"" + trHeight + "\" w:hRule=\"atLeast\"/></w:trPr>"
				+ "<w:tc><w:tcPr><w:tcW w:w=\"1098\" w:type=\"dxa\"/><w:vAlign w:val=\"" + vAlign + "\"/></w:tcPr>"
				+ "<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr>"
				+ anchor(positionV("paragraph", 24130), 463550, picture(relId, 463550)) + besideThePicture + "</w:p></w:tc>"
				+ "<w:tc><w:tcPr><w:tcW w:w=\"2080\" w:type=\"dxa\"/><w:vAlign w:val=\"" + vAlign + "\"/></w:tcPr>"
				+ "<w:p><w:r><w:t>Row 1</w:t></w:r></w:p></w:tc></w:tr></w:tbl><w:p/>";
	}

	/** What follows the picture's paragraph in its cell: the block that makes up the content's height, or null. */
	private static Element made(org.w3c.dom.Document doc) {
		Node n = pictureBox(doc);
		while (n != null && !"table-cell".equals(n.getLocalName())) n = n.getParentNode();
		assertNotNull("the picture's cell", n);
		Element last = lastElement(n);
		return "block-container".equals(last.getLocalName()) ? last : null;
	}

	/** The line pitch of the picture's paragraph. */
	private static double line(org.w3c.dom.Document doc) {
		Node n = pictureBox(doc);
		while (n != null && !("block".equals(n.getLocalName()) && "table-cell".equals(n.getParentNode().getLocalName()))) {
			n = n.getParentNode();
		}
		assertNotNull("the picture's paragraph", n);
		return pt(((Element) n).getAttribute("line-height"));
	}

	@Test
	public void aFloatingPictureCountsInTheContentAnAlignedCellAligns() throws Exception {
		for (int flags : FLAGS) {
			for (String vAlign : new String[] { "center", "bottom" }) {
				WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
				org.w3c.dom.Document doc = fo(pkg, table(pkg, vAlign, 851, ""), flags);
				assertEquals("the picture stays 1.9pt below its paragraph's top", 1.9, pt(pictureBox(doc).getAttribute("top")), 0.001);
				Element made = made(doc);
				assertNotNull(vAlign + ": the content is made up to the picture's foot", made);
				assertEquals(vAlign + ": the empty line and the block after it reach the picture's foot, 1.9 + 36.5pt",
						38.4, line(doc) + pt(made.getAttribute("height")), 0.01);
				assertEquals("it paints nothing and clips nothing", "", made.getAttribute("overflow"));
			}
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			assertNull("top: nothing to make up", made(fo(pkg, table(pkg, "top", 851, ""), flags)));
			// Word does not grow a row for a picture with no wrap: no more than the row's least height
			pkg = WordprocessingMLPackage.createPackage();
			org.w3c.dom.Document low = fo(pkg, table(pkg, "center", 500, ""), flags);
			assertEquals("a row of at least 25pt: its content made up to that", 25.0, line(low) + pt(made(low).getAttribute("height")), 0.01);
			// text beside the picture: its lines are FOP's to count, and Word's rule there is not measured
			pkg = WordprocessingMLPackage.createPackage();
			assertNull("text in the cell: as before",
					made(fo(pkg, table(pkg, "center", 851, "<w:r><w:t>text</w:t></w:r>"), flags)));
		}
	}

	// ------------------------------------------------------------------ item 2

	private String boxed(String autofit) {
		return boxed(autofit, 231431);
	}

	private String boxed(String autofit, long cy) {
		return "<w:p><w:r><w:t>before</w:t></w:r></w:p><w:p>" + anchor(positionV("paragraph", 0), cy, textBox(autofit, cy))
				+ "</w:p><w:p><w:r><w:t>after</w:t></w:r></w:p>";
	}

	/** The container the label's paragraph is in. */
	private static Element textArea(org.w3c.dom.Document doc) {
		NodeList nl = doc.getElementsByTagNameNS(FO, "block");
		for (int i = 0; i < nl.getLength(); i++) {
			Element block = (Element) nl.item(i);
			if (block.getTextContent().contains(LABEL) && "block-container".equals(block.getParentNode().getLocalName())) {
				return (Element) block.getParentNode();
			}
		}
		throw new AssertionError("the box's text");
	}

	@Test
	public void aBoxThatDoesNotFitItsTextClipsItAtItsBounds() throws Exception {
		for (int flags : FLAGS) {
			org.w3c.dom.Document doc = fo(WordprocessingMLPackage.createPackage(), boxed("<a:noAutofit/>"), flags);
			Element area = textArea(doc);
			assertEquals("the text area: the box less its insets, 18.22 - 7.2pt", 11.02, pt(area.getAttribute("height")), 0.01);
			assertEquals("visible", area.getAttribute("overflow"));
			Element clip = (Element) area.getParentNode();
			assertEquals("the text is clipped", "hidden", clip.getAttribute("overflow"));
			assertEquals("at the shape's bounds: its height", 18.223, pt(clip.getAttribute("height")), 0.01);
			assertEquals("its width", 202.6995, pt(clip.getAttribute("width")), 0.01);
			assertEquals("its top, the text container's content top being its top inset lower", -3.6, pt(clip.getAttribute("top")), 0.01);
			assertEquals("and the text where it was", 3.6, pt(area.getAttribute("top")), 0.01);
			Element box = (Element) clip.getParentNode();
			assertEquals("the text container still draws what leaves it: its drawing", "visible", box.getAttribute("overflow"));
			Element drawing = firstElement(box);
			assertTrue("the shape's drawing is not in the clip", drawing != clip
					&& drawing.getElementsByTagNameNS(FO, "instream-foreign-object").getLength() == 1);
			assertEquals("the box as stored", 11.02, pt(box.getAttribute("height")), 0.01);
			/* The first paragraph, alone at the top of its new container, keeps the space-before FOP gave it after
			 * the drawing; not HTML auto spacing, which Word has none of at a box's top (corpus 13743, gate b606) */
			doc = fo(WordprocessingMLPackage.createPackage(), boxed("<a:noAutofit/>").replace("<w:spacing w:before=\"0\"",
					"<w:spacing w:before=\"240\""), flags);
			assertEquals("a stated space before is kept", "retain",
					firstElement(textArea(doc)).getAttribute("space-before.conditionality"));
			doc = fo(WordprocessingMLPackage.createPackage(), boxed("<a:noAutofit/>").replace("<w:spacing w:before=\"0\"",
					"<w:spacing w:before=\"100\" w:beforeAutospacing=\"1\""), flags);
			assertEquals("auto spacing before is not", "", firstElement(textArea(doc)).getAttribute("space-before.conditionality"));
		}
	}

	@Test
	public void aBoxThatFitsItsTextGrowsToHoldIt() throws Exception {
		// docx4j 17.3.9's styles, as measured: the sums of rounded line heights are checked to 0.01 (CR-103)
		for (int flags : FLAGS) {
			org.w3c.dom.Document doc = fo(Styles1739.createPackage(), boxed("<a:spAutoFit/>"), flags);
			Element box = textArea(doc);
			NodeList nl = box.getElementsByTagNameNS(FO, "block");
			double pitch = 0;
			for (int i = 0; i < nl.getLength(); i++) {
				if (nl.item(i).getTextContent().contains(LABEL)) pitch = pt(((Element) nl.item(i)).getAttribute("line-height"));
			}
			assertTrue("the paragraph's pitch", pitch > 0);
			assertEquals("the text area holds the label's two lines", 2 * pitch, pt(box.getAttribute("height")), 0.01);
			assertEquals("nothing is clipped", "visible", box.getAttribute("overflow"));
			Element ifo = (Element) box.getElementsByTagNameNS(FO, "instream-foreign-object").item(0);
			assertEquals("the drawing is as tall as the grown box: its insets and the two lines", 7.2 + 2 * pitch,
					pt(ifo.getAttribute("content-height")), 0.01);
			assertEquals("its container too", 7.2 + 2 * pitch, pt(((Element) ifo.getParentNode().getParentNode()).getAttribute("height")), 0.01);
			// one line needs its pitch too, which the stored 18.22pt less its insets is short of
			doc = fo(Styles1739.createPackage(), boxed("<a:spAutoFit/>").replace(LABEL, "A LABEL"), flags);
			nl = doc.getElementsByTagNameNS(FO, "instream-foreign-object");
			assertEquals("one line: its insets and the line", 7.2 + pitch, pt(((Element) nl.item(0)).getAttribute("content-height")), 0.01);
			/* a box stored taller than its text is shrunk to it, as Word draws it (round sizes1, Word for Mac: a box
			 * stored 100pt high drawn round its one line, or its three, fz238, fz239); until 17.3.9 it only grew */
			doc = fo(Styles1739.createPackage(), boxed("<a:spAutoFit/>", 635000), flags);
			nl = doc.getElementsByTagNameNS(FO, "instream-foreign-object");
			assertEquals("a box of 50pt its text fits: its insets and the two lines", 7.2 + 2 * pitch,
					pt(((Element) nl.item(0)).getAttribute("content-height")), 0.01);
			// and its last paragraph's space after counted, which FOP drops at the box's foot (fz259: 8pt after)
			doc = fo(Styles1739.createPackage(), boxed("<a:spAutoFit/>", 635000).replace(
					"<w:spacing w:before=\"0\" w:after=\"0\"/>", "<w:spacing w:before=\"0\" w:after=\"160\"/>"), flags);
			nl = doc.getElementsByTagNameNS(FO, "instream-foreign-object");
			assertEquals("with 8pt after: the insets, the two lines and the 8pt", 7.2 + 2 * pitch + 8,
					pt(((Element) nl.item(0)).getAttribute("content-height")), 0.01);
		}
	}

	/** A shape which states no autofit is not measured, and is left as it was. */
	@Test
	public void aBoxThatStatesNoAutofitIsLeft() throws Exception {
		for (int flags : FLAGS) {
			org.w3c.dom.Document doc = fo(WordprocessingMLPackage.createPackage(), boxed(""), flags);
			Element box = textArea(doc);
			assertEquals("visible", box.getAttribute("overflow"));
			assertEquals(11.02, pt(box.getAttribute("height")), 0.01);
			assertEquals("no clip around it", "", ((Element) box.getParentNode()).getAttribute("absolute-position"));
		}
	}
}
