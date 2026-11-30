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
package org.docx4j.convert.out.common.preprocess;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * {@code BookmarkMover} and a text box (CR-089, class AS).  A text box's content lies inside the paragraph the box
 * is anchored in, and the mover moved a bookmark from among blocks only when it was in no paragraph: so a
 * {@code w:bookmarkStart} at the start of the box, or of a table cell there, stayed among the blocks (an
 * {@code fo:inline} where XSL allows blocks only: the whole PDF lost); and leaving the box's first paragraph it forgot
 * the anchor's, so what followed was moved though it was in a paragraph already.  Now the box's content is a block
 * container of its own, the anchor's paragraph set aside inside it and restored after.
 *
 * @since 17.3.8
 */
public class BookmarkMoverTextBoxTest {

	private static final String NS = "xmlns:w=\"" + Namespaces.NS_WORD12 + "\" "
			+ "xmlns:v=\"urn:schemas-microsoft-com:vml\" "
			+ "xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" "
			+ "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" "
			+ "xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\" "
			+ "xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"";

	private static final String BM = "<w:bookmarkStart w:id=\"1\" w:name=\"bm1\"/>";
	private static final String BM_END = "<w:bookmarkEnd w:id=\"1\"/>";

	/** a one-cell table whose cell begins with the bookmark, before its paragraph (the document's shape) */
	private static final String CELL_BM = "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"3000\"/></w:tblGrid>"
			+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr>" + BM
			+ "<w:p><w:r><w:t>CELL</w:t></w:r></w:p>" + BM_END + "</w:tc></w:tr></w:tbl><w:p/>";

	private static String p(String text) {
		return "<w:p><w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static String vml(String content) {
		return "<w:pict><v:shape style=\"width:200pt;height:100pt\"><v:textbox><w:txbxContent>" + content
				+ "</w:txbxContent></v:textbox></v:shape></w:pict>";
	}

	private static String wps(String content) {
		return "<w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"114300\" distR=\"114300\" simplePos=\"0\" relativeHeight=\"1\" "
				+ "behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"2540000\" cy=\"1270000\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/>"
				+ "<wp:wrapSquare wrapText=\"bothSides\"/><wp:docPr id=\"7\" name=\"Text Box\"/><wp:cNvGraphicFramePr/>"
				+ "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">"
				+ "<wps:wsp><wps:cNvSpPr txBox=\"1\"/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"2540000\" cy=\"1270000\"/>"
				+ "</a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></wps:spPr>"
				+ "<wps:txbx><w:txbxContent>" + content + "</w:txbxContent></wps:txbx><wps:bodyPr/></wps:wsp>"
				+ "</a:graphicData></a:graphic></wp:anchor></w:drawing>";
	}

	/** The paragraph a box is anchored in: ANCHOR, then the box */
	private static String anchored(String box) {
		return "<w:p><w:r><w:t>ANCHOR</w:t></w:r><w:r>" + box + "</w:r></w:p>";
	}

	/** The body after BookmarkMover, as DOM */
	private static org.w3c.dom.Document moved(String bodyContent) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + NS + "><w:body>" + bodyContent + "</w:body></w:document>"));
		BookmarkMover.process(pkg);
		return XmlUtils.marshaltoW3CDomDocument(pkg.getMainDocumentPart().getJaxbElement());
	}

	private static List<Element> starts(org.w3c.dom.Document d, String name) {
		List<Element> found = new ArrayList<>();
		NodeList all = d.getElementsByTagNameNS(Namespaces.NS_WORD12, "bookmarkStart");
		for (int i = 0; i < all.getLength(); i++) {
			Element e = (Element) all.item(i);
			if (name.equals(e.getAttributeNS(Namespaces.NS_WORD12, "name"))) found.add(e);
		}
		return found;
	}

	/** The bookmark is there once, the first thing in a paragraph, and that paragraph's text (a box's included) is
	 *  this */
	private static void assertInParagraph(org.w3c.dom.Document d, String name, String paragraphText) {
		List<Element> found = starts(d, name);
		assertEquals(name + " in " + XmlUtils.w3CDomNodeToString(d), 1, found.size());
		assertStartsParagraph(found.get(0), paragraphText);
	}

	private static void assertStartsParagraph(Element start, String paragraphText) {
		Element parent = (Element) start.getParentNode();
		assertEquals("the bookmark's parent", "p", parent.getLocalName());
		assertEquals(paragraphText, text(parent));
		Element next = (Element) start.getNextSibling();
		assertNotNull(next);
		assertEquals("its end follows it", "bookmarkEnd", next.getLocalName());
		assertEquals(start.getAttributeNS(Namespaces.NS_WORD12, "id"), next.getAttributeNS(Namespaces.NS_WORD12, "id"));
		assertEquals("one end only", 1, parent.getOwnerDocument().getElementsByTagNameNS(Namespaces.NS_WORD12, "bookmarkEnd").getLength());
	}

	/** The text of the w:t elements in this one (a paragraph's, with that of a box anchored in it) */
	private static String text(Element e) {
		StringBuilder sb = new StringBuilder();
		NodeList ts = e.getElementsByTagNameNS(Namespaces.NS_WORD12, "t");
		for (int i = 0; i < ts.getLength(); i++) sb.append(ts.item(i).getTextContent());
		return sb.toString();
	}

	/** The control: in the body, a cell's bookmark moves into the cell's paragraph (as it always did) */
	@Test
	public void beforeACellParagraphInTheBody() throws Exception {
		assertInParagraph(moved(CELL_BM), "bm1", "CELL");
	}

	/** At the start of a box: into the box's first paragraph (it stayed among the box's blocks) */
	@Test
	public void atTheStartOfAVmlTextBox() throws Exception {
		assertInParagraph(moved(anchored(vml(BM + p("INBOX") + BM_END))), "bm1", "INBOX");
	}

	@Test
	public void atTheStartOfADrawingMLTextBox() throws Exception {
		assertInParagraph(moved(anchored(wps(BM + p("INBOX") + BM_END))), "bm1", "INBOX");
	}

	/** AS: before a cell's paragraph, in a table in a box */
	@Test
	public void beforeACellParagraphInAVmlTextBox() throws Exception {
		assertInParagraph(moved(anchored(vml(CELL_BM))), "bm1", "CELL");
	}

	@Test
	public void beforeACellParagraphInADrawingMLTextBox() throws Exception {
		assertInParagraph(moved(anchored(wps(CELL_BM))), "bm1", "CELL");
	}

	/** Between a box's paragraphs.  In a wp:anchor's box this one was moved and left behind too (the walk's children
	 *  of a wp:anchor are a copy, from which nothing is removed): there twice. */
	@Test
	public void betweenTheParagraphsOfABox() throws Exception {
		String content = p("ONE") + BM + p("TWO") + BM_END;
		assertInParagraph(moved(anchored(vml(content))), "bm1", "TWO");
		assertInParagraph(moved(anchored(wps(content))), "bm1", "TWO");
	}

	/** In a content control in a box (CR-089's class G) */
	@Test
	public void inAContentControlInABox() throws Exception {
		String content = "<w:sdt><w:sdtPr><w:id w:val=\"7\"/></w:sdtPr><w:sdtContent>" + BM + p("INBOX") + BM_END
				+ "</w:sdtContent></w:sdt>";
		assertInParagraph(moved(anchored(vml(content))), "bm1", "INBOX");
		assertInParagraph(moved(anchored(wps(content))), "bm1", "INBOX");
	}

	/** After a box's last paragraph there is no paragraph in the box to take it: the anchor's does */
	@Test
	public void afterTheLastParagraphOfABox() throws Exception {
		String content = p("ONE") + BM + BM_END;
		assertInParagraph(moved(anchored(vml(content))), "bm1", "ANCHORONE");
		assertInParagraph(moved(anchored(wps(content))), "bm1", "ANCHORONE");
	}

	/** A bookmark waiting in the body for its paragraph goes to the anchor's paragraph, not into the box (it went to
	 *  the box's first paragraph) */
	@Test
	public void oneBeforeTheAnchorParagraphStaysOutOfTheBox() throws Exception {
		assertInParagraph(moved(BM + anchored(vml(p("INBOX"))) + BM_END), "bm1", "ANCHORINBOX");
		assertInParagraph(moved(BM + anchored(wps(p("INBOX"))) + BM_END), "bm1", "ANCHORINBOX");
	}

	/** A bookmark in the anchor's paragraph, after the box, is in a paragraph already and stays where it is (having
	 *  left the box's paragraph, the mover took it for one among blocks, and moved it to the next paragraph) */
	@Test
	public void oneInTheAnchorParagraphAfterTheBoxStays() throws Exception {
		for (String box : new String[] {vml(p("INBOX")), wps(p("INBOX"))}) {
			org.w3c.dom.Document d = moved("<w:p><w:r>" + box + "</w:r>" + BM + "<w:r><w:t>TAIL</w:t></w:r>" + BM_END + "</w:p>" + p("NEXT"));
			List<Element> found = starts(d, "bm1");
			assertEquals(1, found.size());
			Element parent = (Element) found.get(0).getParentNode();
			assertEquals("INBOXTAIL", text(parent));
			assertEquals("where it was, before the run that follows the box", "TAIL", found.get(0).getNextSibling().getTextContent());
			assertEquals("its own end kept", 1, d.getElementsByTagNameNS(Namespaces.NS_WORD12, "bookmarkEnd").getLength());
		}
	}

	/** A box in a box: each level's bookmark in that level's paragraph */
	@Test
	public void aBoxInABox() throws Exception {
		String inner = "<w:p><w:r><w:t>OUTERBOX</w:t></w:r><w:r>" + vml(BM + p("INNERBOX") + BM_END) + "</w:r></w:p>"
				+ "<w:bookmarkStart w:id=\"2\" w:name=\"bm2\"/>" + p("LAST") + "<w:bookmarkEnd w:id=\"2\"/>";
		org.w3c.dom.Document d = moved(anchored(wps(inner)));
		List<Element> bm1 = starts(d, "bm1");
		assertEquals(1, bm1.size());
		assertEquals("INNERBOX", bm1.get(0).getParentNode().getTextContent());
		List<Element> bm2 = starts(d, "bm2");
		assertEquals(1, bm2.size());
		assertEquals("LAST", bm2.get(0).getParentNode().getTextContent());
	}

	/** mc:AlternateContent, as Word writes a text box (wps in the Choice, VML in the Fallback): the mover walks every
	 *  branch, and the bookmark moves in each */
	@Test
	public void inBothBranchesOfAlternateContent() throws Exception {
		org.w3c.dom.Document d = moved("<w:p><w:r><w:t>ANCHOR</w:t></w:r><w:r><mc:AlternateContent><mc:Choice Requires=\"wps\">"
				+ wps(CELL_BM) + "</mc:Choice><mc:Fallback>" + vml(CELL_BM) + "</mc:Fallback></mc:AlternateContent></w:r></w:p>");
		List<Element> found = starts(d, "bm1");
		assertEquals(XmlUtils.w3CDomNodeToString(d), 2, found.size());
		for (Element start : found) {
			Element parent = (Element) start.getParentNode();
			assertEquals("p", parent.getLocalName());
			assertEquals("CELL", parent.getTextContent());
			assertEquals("bookmarkEnd", start.getNextSibling().getLocalName());
		}
		assertEquals(2, d.getElementsByTagNameNS(Namespaces.NS_WORD12, "bookmarkEnd").getLength());
		assertFalse(found.get(0).getParentNode() == found.get(1).getParentNode());
		assertTrue(found.get(0).getParentNode().getParentNode().getLocalName().equals("tc"));
	}
}
