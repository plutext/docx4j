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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.xml.parsers.DocumentBuilderFactory;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.relationships.Relationship;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * CR-089 phase 1: the shapes in real documents for which {@code Docx4J.toPDF} lost the whole PDF (CR-082 phase 6's run,
 * CR-089 phase 0's 1,000 catalogue documents), each built here from what the document does, with none of its text.
 * Each was FO that XSL forbids, or an NPE in docx4j; each now gives a PDF, and the FO is checked for the shape that
 * was invalid.
 */
public class PdfNotLostTest {

	private static final String FO = "http://www.w3.org/1999/XSL/Format";

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" "
			+ "xmlns:v=\"urn:schemas-microsoft-com:vml\" "
			+ "xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" "
			+ "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" "
			+ "xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"";

	/** A: a merge begun in a header row (the row's own w:tblHeader) and continued into the body.  The header takes in
	 *  the rows the merge reaches, as Word repeats them (Word probe cr089-u1, u03 and u05); a span past the
	 *  fo:table-header is invalid, and had lost the whole PDF. */
	@Test
	public void aSpanOutOfAHeaderRow() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "BEFORE the table.");
		mdp.getContent().add(el("<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"3000\"/><w:gridCol w:w=\"3000\"/></w:tblGrid>"
				+ "<w:tr><w:trPr><w:tblHeader/></w:trPr>" + tc("<w:vMerge w:val=\"restart\"/>", "MERGED") + tc("", "HEAD") + "</w:tr>"
				+ "<w:tr>" + tc("<w:vMerge/>", null) + tc("", "BODY 1") + "</w:tr>"
				+ "<w:tr>" + tc("", "BODY 2a") + tc("", "BODY 2b") + "</w:tr></w:tbl>"));
		para(mdp, "AFTER the table.");

		Document fo = fo(p);
		NodeList header = fo.getElementsByTagNameNS(FO, "table-header");
		assertEquals(1, header.getLength());
		assertEquals("the merge's rows in the header", 2, ((Element) header.item(0)).getElementsByTagNameNS(FO, "table-row").getLength());
		assertTrue(header.item(0).getTextContent().contains("BODY 1"));
		assertFalse(header.item(0).getTextContent().contains("BODY 2a"));
		assertEquals("2", cellHolding(fo, "MERGED").getAttribute("number-rows-spanned"));
		assertPdf(p);
	}

	/** A, as three of the documents have it: every row a header row, merged in pairs, the last pair reaching the last
	 *  row (the last row is taken out of the header, as fo:table-body needs one).  The header ends where no merge
	 *  crosses, the last pair the body, so FOP keeps the table together, as Word does (probe cr089-u1, u01). */
	@Test
	public void aEveryRowAHeaderRowWithAMergeToTheLast() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		StringBuilder t = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"3000\"/><w:gridCol w:w=\"3000\"/></w:tblGrid>");
		for (int r = 0; r < 6; r++) {
			t.append("<w:tr><w:trPr><w:tblHeader/></w:trPr>")
					.append(tc(r % 2 == 0 ? "<w:vMerge w:val=\"restart\"/>" : "<w:vMerge/>", r % 2 == 0 ? "PAIR " + r : null))
					.append(tc("", "ROW " + r)).append("</w:tr>");
		}
		mdp.getContent().add(el(t.append("</w:tbl>").toString()));
		para(mdp, "AFTER the table.");

		Document fo = fo(p);
		NodeList header = fo.getElementsByTagNameNS(FO, "table-header");
		assertEquals(1, header.getLength());
		assertEquals(4, ((Element) header.item(0)).getElementsByTagNameNS(FO, "table-row").getLength());
		assertTrue(fo.getElementsByTagNameNS(FO, "table-body").item(0).getTextContent().contains("PAIR 4"));
		assertPdf(p);
	}

	/** A, the header the table style's (w:tblHeader under firstRow, no row's own): fitted to its merge as a row's own
	 *  is, as Word repeats it (probe cr089-u1c, u08); until 17.3.7 docx4j repeated no header here. */
	@Test
	public void aSpanOutOfAStyleHeaderRow() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		mdp.getStyleDefinitionsPart().getContents().getStyle().add((org.docx4j.wml.Style) el(
				"<w:style w:type=\"table\" w:styleId=\"HdrGrid\"><w:name w:val=\"HdrGrid\"/>"
				+ "<w:tblStylePr w:type=\"firstRow\"><w:trPr><w:tblHeader/></w:trPr></w:tblStylePr></w:style>"));
		mdp.getContent().add(el("<w:tbl><w:tblPr><w:tblStyle w:val=\"HdrGrid\"/><w:tblW w:w=\"0\" w:type=\"auto\"/>"
				+ "<w:tblLook w:val=\"0620\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"0\" w:lastColumn=\"0\" w:noHBand=\"1\" w:noVBand=\"1\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"3000\"/><w:gridCol w:w=\"3000\"/></w:tblGrid>"
				+ "<w:tr>" + tc("<w:vMerge w:val=\"restart\"/>", "MERGED") + tc("", "HEAD") + "</w:tr>"
				+ "<w:tr>" + tc("<w:vMerge/>", null) + tc("", "BODY 1") + "</w:tr>"
				+ "<w:tr>" + tc("", "BODY 2a") + tc("", "BODY 2b") + "</w:tr></w:tbl>"));
		para(mdp, "AFTER the table.");

		Document fo = fo(p);
		NodeList header = fo.getElementsByTagNameNS(FO, "table-header");
		assertEquals(1, header.getLength());
		assertEquals("the merge's rows in the header", 2, ((Element) header.item(0)).getElementsByTagNameNS(FO, "table-row").getLength());
		assertFalse(header.item(0).getTextContent().contains("BODY 2a"));
		assertPdf(p);
	}

	/** C: a footnote reference in a floating table (text-anchored, w:tblpPr), here in a nested table's cell.  XSL
	 *  allows no fo:footnote inside an fo:float: the table stays in the flow, its footnote kept. */
	@Test
	public void cAFootnoteInAFloatingTable() throws Exception {
		Document fo = fo(floatingTable(true));
		NodeList notes = fo.getElementsByTagNameNS(FO, "footnote");
		assertEquals(1, notes.getLength());
		for (Node n = notes.item(0).getParentNode(); n != null; n = n.getParentNode()) {
			assertFalse("a footnote inside a float", n instanceof Element && FO.equals(n.getNamespaceURI())
					&& "float".equals(n.getLocalName()));
		}
		assertTrue(text(fo).contains("THE FOOTNOTE."));
		assertPdf(floatingTable(true));
	}

	/** C's control: the same table with no footnote floats, so the test above is of the floating path. */
	@Test
	public void cTheSameTableWithNoFootnoteFloats() throws Exception {
		Document fo = fo(floatingTable(false));
		assertEquals(1, fo.getElementsByTagNameNS(FO, "float").getLength());
	}

	/** D: a picture whose part has no entry in the package: its frame drawn empty, and the rest of the document. */
	@Test
	public void dAPictureWhosePartHoldsNoData() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "BEFORE the picture.");
		java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(im, "png", png);
		BinaryPartAbstractImage ip = BinaryPartAbstractImage.createImagePart(p, png.toByteArray());
		org.docx4j.wml.Drawing drawing = new org.docx4j.wml.Drawing();
		drawing.getAnchorOrInline().add(ip.createImageInline("f", "a", 1, 2, false));
		org.docx4j.wml.R r = new org.docx4j.wml.R();
		r.getContent().add(drawing);
		org.docx4j.wml.P para = new org.docx4j.wml.P();
		para.getContent().add(r);
		mdp.getContent().add(para);
		para(mdp, "AFTER the picture.");

		WordprocessingMLPackage missing = WordprocessingMLPackage.load(new ByteArrayInputStream(
				withoutEntries(save(p), "word/media/")));
		String text = text(fo(missing));
		assertTrue(text, text.contains("BEFORE the picture.") && text.contains("AFTER the picture."));
		assertPdf(missing);
	}

	/** E: a relationship whose internal target names no part (a "#bookmark" with no TargetMode, as a producer wrote
	 *  for its links): the conversion's copy of the package keeps it as it is, and goes on. */
	@Test
	public void eARelationshipToAPartThatIsNotThere() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		Relationship rel = new org.docx4j.relationships.ObjectFactory().createRelationship();
		rel.setType(Namespaces.HYPERLINK);
		rel.setTarget("#Somewhere");
		mdp.getRelationshipsPart().addRelationship(rel);
		para(mdp, "BEFORE the link.");
		mdp.getContent().add(el("<w:p><w:bookmarkStart w:id=\"1\" w:name=\"Somewhere\"/><w:bookmarkEnd w:id=\"1\"/>"
				+ "<w:hyperlink r:id=\"" + rel.getId() + "\"><w:r><w:t>THE LINK</w:t></w:r></w:hyperlink></w:p>"));
		para(mdp, "AFTER the link.");

		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(save(p)));
		assertTrue(text(fo(loaded)).contains("THE LINK"));
		assertPdf(loaded);
	}

	/** F: a link with an empty destination (here w:anchor="", in the document a HYPERLINK field whose target is a
	 *  nested field): its text, with no fo:basic-link, which needs a destination. */
	@Test
	public void fALinkWithAnEmptyDestination() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "BEFORE the link.");
		mdp.getContent().add(el("<w:p><w:hyperlink w:anchor=\"\"><w:r><w:t>THE LINK</w:t></w:r></w:hyperlink></w:p>"));
		para(mdp, "AFTER the link.");

		Document fo = fo(p);
		NodeList links = fo.getElementsByTagNameNS(FO, "basic-link");
		for (int i = 0; i < links.getLength(); i++) {
			Element link = (Element) links.item(i);
			assertFalse("a link with no destination",
					link.getAttribute("internal-destination").isEmpty() && link.getAttribute("external-destination").isEmpty());
		}
		assertTrue(text(fo).contains("THE LINK"));
		assertPdf(p);
	}

	/** G: a block-level content control holding block-level bookmarks, in a VML text box: the bookmark's anchor is an
	 *  fo:block (an fo:inline is invalid among the box's blocks).  Since 17.3.8 BookmarkMover reaches a text box's
	 *  content (class AS), and the bookmark is in the box's paragraph before the FO is written: the fo:block is what
	 *  is written where that preprocess is switched off, and both are checked. */
	@Test
	public void gABookmarkAmongTheBlocksOfAVmlTextBox() throws Exception {
		WordprocessingMLPackage p = textBox("<w:p><w:r><w:pict><v:shape id=\"_x0000_s1026\" type=\"#_x0000_t202\" "
				+ "style=\"position:absolute;margin-left:0;margin-top:0;width:150pt;height:50pt;z-index:1\">"
				+ "<v:textbox>" + TXBX_CONTENT + "</v:textbox></v:shape></w:pict></w:r></w:p>");
		assertAnchorIsABlock(foWithoutBookmarkMover(p));
		assertAnchorIsInItsParagraph(fo(p));
		assertPdf(p);
	}

	/** G, in a DrawingML text box (wps:txbx), as in the document (there in a header). */
	@Test
	public void gABookmarkAmongTheBlocksOfADrawingMLTextBox() throws Exception {
		WordprocessingMLPackage p = textBox("<w:p><w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"114300\" distR=\"114300\" "
				+ "simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\">"
				+ "<wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"1905000\" cy=\"635000\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/><wp:wrapSquare wrapText=\"bothSides\"/>"
				+ "<wp:docPr id=\"1\" name=\"Text Box 1\"/><wp:cNvGraphicFramePr/>"
				+ "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">"
				+ "<wps:wsp><wps:cNvSpPr txBox=\"1\"/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"1905000\" cy=\"635000\"/></a:xfrm>"
				+ "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></wps:spPr>"
				+ "<wps:txbx>" + TXBX_CONTENT + "</wps:txbx><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r></w:p>");
		assertAnchorIsABlock(foWithoutBookmarkMover(p));
		assertAnchorIsInItsParagraph(fo(p));
		assertPdf(p);
	}

	/** J (CR-089 round 2): page margins in a universal measure (w:pgMar w:left="10mm" ..), which Word reads (567
	 *  twips, round cr089-j1) and docx4j read as null, losing the PDF to an NPE in PageDimensions. */
	@Test
	public void jPageMarginsInMillimetres() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "TEXT at a 10mm margin.");
		org.docx4j.wml.SectPr sectPr = (org.docx4j.wml.SectPr) XmlUtils.unmarshalString("<w:sectPr " + NS + "><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
				+ "<w:pgMar w:top=\"10mm\" w:right=\"10mm\" w:bottom=\"10mm\" w:left=\"10mm\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr>",
				org.docx4j.jaxb.Context.jc, org.docx4j.wml.SectPr.class);
		mdp.getJaxbElement().getBody().setSectPr(sectPr);
		assertEquals(java.math.BigInteger.valueOf(567), sectPr.getPgMar().getLeft());
		assertTrue(text(fo(p)).contains("TEXT at a 10mm margin."));
		assertPdf(p);
	}

	/** M (CR-089 round 2): an equation holding a mathematical alphanumeric (U+1D465, a surrogate pair), whose halves
	 *  OmmlToMathML had made two tokens, each a lone surrogate, which the FO can't hold as XML: the whole PDF was lost. */
	@Test
	public void mAnEquationWithASupplementaryLetter() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">BEFORE </w:t></w:r>"
				+ "<m:oMath xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\"><m:r><m:t>\uD835\uDC65</m:t></m:r></m:oMath>"
				+ "<w:r><w:t xml:space=\"preserve\"> AFTER</w:t></w:r></w:p>"));
		assertTrue(text(fo(p)).contains("AFTER"));
		assertPdf(p);
	}

	/** N (CR-089 round 2): a hyperlink whose external target is "mailto:" alone, which FOP's PDF output can't make a URI
	 *  of (PDFFactory.getTargetUri throws), losing the whole PDF: its text is kept, with no link, as for an empty
	 *  destination (F). */
	@Test
	public void nALinkToASchemeWithNothingAfterIt() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		Relationship rel = new org.docx4j.relationships.ObjectFactory().createRelationship();
		rel.setType(Namespaces.HYPERLINK);
		rel.setTarget("mailto:");
		rel.setTargetMode("External");
		mdp.getRelationshipsPart().addRelationship(rel);
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">WRITE TO </w:t></w:r><w:hyperlink r:id=\"" + rel.getId()
				+ "\"><w:r><w:t>THE ADDRESS</w:t></w:r></w:hyperlink></w:p>"));
		para(mdp, "AFTER the link.");
		String text = text(fo(p));
		assertTrue(text, text.contains("THE ADDRESS") && text.contains("AFTER the link."));
		assertPdf(p);
	}

	/** K (CR-089 round 2): a cell turned on its side (w:textDirection btLr) whose only paragraph is a space, under
	 *  w:hideMark, which takes that paragraph out (TableWriter.hideMark): its rotated fo:block-container was left empty,
	 *  which FOP refuses; it is given an empty block, as an empty cell is. */
	@Test
	public void kARotatedCellLeftEmptyByHideMark() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		mdp.getContent().add(el("<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"715\"/><w:gridCol w:w=\"3000\"/></w:tblGrid>"
				+ "<w:tr><w:trPr><w:trHeight w:val=\"315\"/></w:trPr>"
				+ "<w:tc><w:tcPr><w:tcW w:w=\"715\" w:type=\"dxa\"/><w:textDirection w:val=\"btLr\"/><w:hideMark/></w:tcPr>"
				+ "<w:p><w:r><w:t xml:space=\"preserve\"> </w:t></w:r></w:p></w:tc>"
				+ tc("", "BESIDE") + "</w:tr></w:tbl>"));
		para(mdp, "AFTER the table.");
		assertPdf(p); // the FO toFO writes is the walk's, before WordLayoutFixups gives the container its block
	}

	/** Q (CR-089 round 3, 4 documents): a bookmark between paragraphs whose w:id is a converter's slug, not a number
	 *  (w:id="the-heading-text", its name the same), read as no id: BookmarkMover, moving it into the next paragraph,
	 *  put a null key in a TreeSet, and the document was lost before the walk.  Now moved, with no end to pair, and
	 *  written as the paragraph's anchor; complete under strict. */
	@Test
	public void qABookmarkWhoseIdIsNotANumber() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "BEFORE the heading.");
		mdp.getContent().add(el("<w:bookmarkStart w:id=\"901\" w:name=\"the-heading-text\"/>"));
		para(mdp, "THE HEADING");
		mdp.getContent().add(el("<w:bookmarkEnd w:id=\"901\"/>"));
		para(mdp, "AFTER the heading.");
		byte[] docx = replaceInEntry(save(p), "word/document.xml", "w:id=\"901\"", "w:id=\"the-heading-text\"");
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));

		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(loaded);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		settings.setErrorHandling(org.docx4j.convert.out.ErrorHandling.STRICT);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		assertTrue(settings.getReport().toString(), settings.getReport().isComplete());
		DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		Document fo = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
		Element anchor = null;
		NodeList inlines = fo.getElementsByTagNameNS(FO, "inline");
		for (int i = 0; i < inlines.getLength(); i++) {
			if ("the-heading-text".equals(((Element) inlines.item(i)).getAttribute("id"))) anchor = (Element) inlines.item(i);
		}
		assertNotNull("the bookmark, written", anchor);
		assertTrue("in the heading's paragraph", anchor.getParentNode().getTextContent().contains("THE HEADING"));
		assertPdf(loaded);
	}

	/** R (CR-089 round 3, 2 of 3 documents): a footnotes part the relationships name and the zip doesn't hold, which
	 *  loads as a part with no content: the conversion's copy deep-copied null, which threw, and the document was lost
	 *  before the walk.  Now copied as null; complete under strict. */
	@Test
	public void rAFootnotesPartTheZipDoesNotHold() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		FootnotesPart fp = new FootnotesPart();
		fp.setJaxbElement((org.docx4j.wml.CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes " + NS + ">"
				+ "<w:footnote w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r></w:p></w:footnote>"
				+ "<w:footnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>"
				+ "</w:footnotes>")));
		mdp.addTargetPart(fp);
		para(mdp, "TEXT of a document whose notes part is missing.");
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(withoutEntries(save(p), "word/footnotes.xml")));
		assertTrue(text(strictFo(loaded)).contains("TEXT of a document whose notes part is missing."));
		assertPdf(loaded);
	}

	/** R (the third document): a header whose content can't be read (CR-065 D1), which the copy deep-copied as null and
	 *  lost the document.  Now the conversion goes on without it, and reports it: under best-effort the PDF is made,
	 *  under strict it isn't, since the header's content is missing from it. */
	@Test
	public void rAHeaderThatCannotBeRead() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart hp = new org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart();
		hp.setJaxbElement((org.docx4j.wml.Hdr) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:hdr " + NS + "><w:p><w:r><w:t>THE HEADER</w:t></w:r></w:p></w:hdr>")));
		Relationship rel = mdp.addTargetPart(hp);
		para(mdp, "TEXT of a document whose header can't be read.");
		org.docx4j.wml.SectPr sectPr = (org.docx4j.wml.SectPr) XmlUtils.unmarshalString("<w:sectPr " + NS + ">"
				+ "<w:headerReference w:type=\"default\" r:id=\"" + rel.getId() + "\"/><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr>",
				org.docx4j.jaxb.Context.jc, org.docx4j.wml.SectPr.class);
		mdp.getJaxbElement().getBody().setSectPr(sectPr);
		String header = hp.getPartName().getName();
		byte[] docx = replaceInEntry(save(p), header.substring(1), "<w:p>", "<w:p><w:unclosed>");

		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(loaded);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		String fo = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
		assertTrue(fo.contains("TEXT of a document whose header can't be read."));
		assertFalse(fo.contains("THE HEADER"));
		java.util.List<org.docx4j.convert.out.ConversionReport.Entry> left = settings.getReport().getLeftOut();
		assertEquals(left.toString(), 1, left.size());
		assertEquals(org.docx4j.convert.out.ConversionReport.PREPROCESS_FAILED, left.get(0).getCode());
		assertTrue(left.get(0).getDetail(), left.get(0).getDetail().startsWith("PartialDeepCopy (PP_COMMON_DEEP_COPY), the part " + header + ": "));
		assertPdf(loaded);

		try {
			strictFo(WordprocessingMLPackage.load(new ByteArrayInputStream(docx)));
			org.junit.Assert.fail("strict, and the header can't be read");
		} catch (org.docx4j.openpackaging.exceptions.Docx4JException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("render.preprocess.failed: PartialDeepCopy (PP_COMMON_DEEP_COPY), the part " + header));
		}
	}

	/** U (CR-089 round 3): an ink part (InkML) whose channelProperty value is "INF", where the schema has a decimal:
	 *  JAXB threw a NumberFormatException from every read, and the conversion's copy lost the document.  Now a part
	 *  that can't be read (CR-065 D1), saved unchanged, which the conversion passes over (docx4j draws no ink); complete
	 *  under strict, the ink not being in the document's content. */
	@Test
	public void uAnInkPartWithAnInfiniteResolution() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		org.docx4j.openpackaging.parts.InkmlPart ink = new org.docx4j.openpackaging.parts.InkmlPart(
				new org.docx4j.openpackaging.parts.PartName("/word/ink/ink1.xml"));
		ink.setJaxbElement((org.docx4j.org.w3.x2003.inkML.InkType) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<inkml:ink xmlns:inkml=\"http://www.w3.org/2003/InkML\"><inkml:definitions><inkml:context xml:id=\"ctx0\">"
				+ "<inkml:inkSource xml:id=\"inkSrc0\"><inkml:traceFormat><inkml:channel name=\"X\" type=\"integer\"/></inkml:traceFormat>"
				+ "<inkml:channelProperties><inkml:channelProperty channel=\"X\" name=\"resolution\" value=\"1000\" units=\"1/cm\"/>"
				+ "</inkml:channelProperties></inkml:inkSource></inkml:context></inkml:definitions></inkml:ink>")));
		mdp.addTargetPart(ink);
		para(mdp, "TEXT of a document with ink.");
		byte[] docx = replaceInEntry(save(p), "word/ink/ink1.xml", "value=\"1000\"", "value=\"INF\"");

		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
		assertTrue(text(strictFo(loaded)).contains("TEXT of a document with ink."));
		org.docx4j.openpackaging.parts.InkmlPart loadedInk = (org.docx4j.openpackaging.parts.InkmlPart)
				loaded.getParts().get(new org.docx4j.openpackaging.parts.PartName("/word/ink/ink1.xml"));
		assertTrue(loadedInk.isContentUnreadable());
		assertTrue("saved unchanged", new String(entry(save(loaded), "word/ink/ink1.xml"), java.nio.charset.StandardCharsets.UTF_8)
				.contains("value=\"INF\""));
		assertPdf(loaded);
	}

	/** AA (CR-089 round 4): a paragraph of many breaks.  The visitor asks of each break whether it opens or ends its
	 *  paragraph, and collected the paragraph's leaves again for each: quadratic in its breaks (a corpus document's
	 *  16,383 breaks in 25 paragraphs took its FO past 300 s).  Now read once for the paragraph.  Here 12,000 breaks,
	 *  each after text in its own run: the FO took 19 s, in this test's settings, and takes about 2 s. */
	@Test
	public void aaAParagraphOfManyBreaks() throws Exception {
		int breaks = 12000;
		StringBuilder sb = new StringBuilder("<w:p>");
		for (int i = 0; i < breaks; i++) sb.append("<w:r><w:t>x</w:t><w:br/></w:r>");
		sb.append("<w:r><w:t>THE END of the paragraph.</w:t></w:r></w:p>");
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		p.getMainDocumentPart().getContent().add(el(sb.toString()));
		long t0 = System.nanoTime();
		Document fo = strictFo(p);
		long ms = (System.nanoTime() - t0) / 1000000;
		assertTrue(text(fo).contains("THE END of the paragraph."));
		assertTrue("the FO of " + breaks + " breaks took " + ms + " ms", ms < 10000);
	}

	/** AB (CR-089 round 4): each header's relationships a copy of the document's, so that a header names itself and
	 *  the other (a corpus document's every header and footer): the conversion's copy of the package followed the
	 *  cycle to a StackOverflowError, which lost the whole document.  Each part's relationships are copied once. */
	@Test
	public void abAHeaderWhoseRelationshipsNameItself() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart[] headers = new org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart[2];
		Relationship[] rels = new Relationship[2];
		for (int i = 0; i < 2; i++) {
			headers[i] = new org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart(
					new org.docx4j.openpackaging.parts.PartName("/word/header" + (i + 1) + ".xml"));
			headers[i].setJaxbElement((org.docx4j.wml.Hdr) el("<w:hdr><w:p><w:r><w:t>HEADER " + (i + 1)
					+ "</w:t></w:r></w:p></w:hdr>"));
			rels[i] = mdp.addTargetPart(headers[i]);
		}
		for (org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart h : headers) {
			for (int i = 0; i < 2; i++) {
				Relationship rel = new org.docx4j.relationships.ObjectFactory().createRelationship();
				rel.setType(Namespaces.HEADER);
				rel.setTarget("header" + (i + 1) + ".xml");
				h.getRelationshipsPart().addRelationship(rel);
			}
		}
		para(mdp, "TEXT of the document.");
		mdp.getContent().add(el("<w:p><w:pPr><w:sectPr><w:headerReference w:type=\"default\" r:id=\"" + rels[0].getId()
				+ "\"/><w:headerReference w:type=\"first\" r:id=\"" + rels[1].getId() + "\"/><w:titlePg/></w:sectPr></w:pPr></w:p>"));

		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(save(p)));
		String text = text(strictFo(loaded));
		assertTrue(text, text.contains("TEXT of the document.") && text.contains("HEADER 1") && text.contains("HEADER 2"));
		assertPdf(loaded);
	}

	/** AG (CR-089 round 4): a table whose w:tblStyle names a character style (a corpus document's "Heading 5 Char",
	 *  8 tables) or a paragraph style: StyleUtil refused to merge a style of another type, and the walk's guard left
	 *  the table out (17.3.7 silently).  Word reads such a w:tblStyle as naming none, the table taking the default
	 *  table style (round cr089-ag1); so does docx4j, and the table is converted, complete under strict. */
	@Test
	public void agATableStyleThatIsNotATableStyle() throws Exception {
		for (String id : new String[] { "AgChar", "AgPara" }) {
			WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
			MainDocumentPart mdp = p.getMainDocumentPart();
			boolean character = id.equals("AgChar");
			mdp.getStyleDefinitionsPart().getJaxbElement().getStyle().add((org.docx4j.wml.Style) el(
					"<w:style w:type=\"" + (character ? "character" : "paragraph") + "\" w:customStyle=\"1\" w:styleId=\""
					+ id + "\"><w:name w:val=\"" + id + "\"/>" + (character ? "" : "<w:pPr><w:keepNext/></w:pPr>")
					+ "<w:rPr><w:b/><w:sz w:val=\"28\"/></w:rPr></w:style>"));
			para(mdp, "BEFORE the table.");
			mdp.getContent().add(el("<w:tbl><w:tblPr><w:tblStyle w:val=\"" + id + "\"/><w:tblW w:w=\"4000\" w:type=\"dxa\"/>"
					+ "</w:tblPr><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid><w:tr>" + tc("", "THE CELL of " + id)
					+ "</w:tr></w:tbl>"));
			para(mdp, "AFTER the table.");
			String text = text(strictFo(p));
			assertTrue(text, text.contains("THE CELL of " + id));
			assertPdf(p);
		}
	}

	private static byte[] entry(byte[] docx, String name) throws Exception {
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(docx))) {
			for (ZipEntry e; (e = in.getNextEntry()) != null;) {
				if (e.getName().equals(name)) return in.readAllBytes();
			}
		}
		throw new AssertionError("no " + name);
	}

	/** S (CR-089 round 3): hyperlinks whose relationships have an absolute target (http://..) and no
	 *  TargetMode="External": RelationshipsPart.getPart threw (resolvePartUri, "targetUri"), from fontsInUse in
	 *  FOSettings.setOpcPackage, and the PDF was lost before the conversion began.  Now such a relationship names no
	 *  part; the link's text is converted, complete under strict. */
	@Test
	public void sALinkWithAnAbsoluteTargetAndNoTargetMode() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		Relationship rel = new org.docx4j.relationships.ObjectFactory().createRelationship();
		rel.setType(Namespaces.HYPERLINK);
		rel.setTarget("http://example.org/a/page");
		mdp.getRelationshipsPart().addRelationship(rel);
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">SEE </w:t></w:r><w:hyperlink r:id=\"" + rel.getId()
				+ "\"><w:r><w:t>THE PAGE</w:t></w:r></w:hyperlink></w:p>"));
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(save(p)));
		assertEquals(null, loaded.getMainDocumentPart().getRelationshipsPart().getPart(
				loaded.getMainDocumentPart().getRelationshipsPart().getRelationshipByID(rel.getId())));
		assertTrue(text(strictFo(loaded)).contains("THE PAGE"));
		assertPdf(loaded);
	}

	/** S2 (CR-089 round 5): hyperlink relationships to a workbook's anchors ({@code #RANGE!A1},
	 *  {@code #'SECCIÓN C'!A1}) with no TargetMode="External", a producer's copy from a spreadsheet.
	 *  RelationshipsPart.getPart took each for a part name: the second isn't a URI (its space), and PartName threw
	 *  IllegalArgumentException("partUri") from fontsInUse in FOSettings.setOpcPackage, so the PDF was lost before the
	 *  conversion began.  Now each names no part, as S's absolute target does; the links' text is converted, complete
	 *  under strict. */
	@Test
	public void s2LinksToAWorkbooksAnchorsWithNoTargetMode() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		String[] targets = {"#RANGE!A1", "#'SECCIÓN C'!A1"};
		String[] ids = new String[targets.length];
		StringBuilder xml = new StringBuilder("<w:p>");
		for (int i = 0; i < targets.length; i++) {
			Relationship rel = new org.docx4j.relationships.ObjectFactory().createRelationship();
			rel.setType(Namespaces.HYPERLINK);
			rel.setTarget(targets[i]);
			mdp.getRelationshipsPart().addRelationship(rel);
			ids[i] = rel.getId();
			xml.append("<w:hyperlink r:id=\"" + rel.getId() + "\"><w:r><w:t xml:space=\"preserve\">LINK" + i
					+ " </w:t></w:r></w:hyperlink>");
		}
		mdp.getContent().add(el(xml.append("</w:p>").toString()));
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(save(p)));
		org.docx4j.openpackaging.parts.relationships.RelationshipsPart rp = loaded.getMainDocumentPart().getRelationshipsPart();
		for (int i = 0; i < ids.length; i++) {
			assertEquals(targets[i], null, rp.getPart(rp.getRelationshipByID(ids[i])));
		}
		String text = text(strictFo(loaded));
		assertTrue(text, text.contains("LINK0") && text.contains("LINK1"));
		assertPdf(loaded);
	}

	/** M2 (CR-089 round 5): a w:sym naming a control character ({@code <w:sym w:font="Arial Unicode MS" w:char="001E"/>}),
	 *  which the symbol writer put into the FO as {@code &#30;}: not XML 1.0, the FO's parse failed and the whole PDF was
	 *  lost.  Word reads them by its old codes, whatever the font (round cr089-p7, m01 to m04): U+001E a hyphen (a
	 *  non-breaking one), U+001F nothing (an optional hyphen), another a blank.  Now so, complete under strict; the
	 *  blank reported as drawn approximately. */
	@Test
	public void m2ASymbolOfAControlCharacter() throws Exception {
		String[][] cases = {{"Arial Unicode MS", "001E", "BEFORE-AFTER"}, {"Arial", "001F", "BEFORE­AFTER"},
				{"Arial", "0001", "BEFORE AFTER"}};
		for (String[] c : cases) {
			WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
			p.getMainDocumentPart().getContent().add(el("<w:p><w:r><w:t>BEFORE</w:t></w:r><w:r><w:sym w:font=\"" + c[0]
					+ "\" w:char=\"" + c[1] + "\"/></w:r><w:r><w:t>AFTER</w:t></w:r></w:p>"));
			String text = text(strictFo(p));
			assertTrue(c[1] + ": " + text, text.contains(c[2]));
			assertPdf(p);
		}
	}

	/** AI (CR-089 round 5): a footer part whose root is w:hdr (Word for Mac 2011 wrote a document's footers so).  Word
	 *  reads the part by its relationship, as a footer (round cr089-p7, i01, i02); docx4j bound a Hdr, and the first use
	 *  threw a ClassCastException in MainDocumentPart.walkStories (fontsInUse, from FOSettings.setOpcPackage), so the PDF
	 *  was lost before the conversion began.  Now the footer is converted, complete under strict. */
	@Test
	public void aiAFooterHoldingAHeader() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		para(p.getMainDocumentPart(), "BODY TEXT");
		org.docx4j.openpackaging.parts.WordprocessingML.FooterPart fp = new org.docx4j.openpackaging.parts.WordprocessingML.FooterPart(
				new org.docx4j.openpackaging.parts.PartName("/word/footer1.xml"));
		org.docx4j.wml.Ftr ftr = org.docx4j.jaxb.Context.getWmlObjectFactory().createFtr();
		ftr.getContent().add(p.getMainDocumentPart().createParagraphOfText("FOOTER TEXT"));
		fp.setJaxbElement(ftr);
		Relationship rel = p.getMainDocumentPart().addTargetPart(fp);
		org.docx4j.wml.FooterReference ref = org.docx4j.jaxb.Context.getWmlObjectFactory().createFooterReference();
		ref.setId(rel.getId());
		ref.setType(org.docx4j.wml.HdrFtrRef.DEFAULT);
		p.getMainDocumentPart().getJaxbElement().getBody().getSectPr().getEGHdrFtrReferences().add(ref);
		byte[] docx = replaceInEntry(replaceInEntry(save(p), "word/footer1.xml", "<w:ftr ", "<w:hdr "), "word/footer1.xml",
				"</w:ftr>", "</w:hdr>");
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
		String text = text(strictFo(loaded));
		assertTrue(text, text.contains("FOOTER TEXT") && text.contains("BODY TEXT"));
		assertPdf(loaded);
	}

	/** AJ (CR-089 round 5): two sections, the last one's w:sectPr in the body's last paragraph and none in the body
	 *  itself (a producer's document has 100 sections so).  ConversionSectionWrapperFactory.getSectPrs moved it to the
	 *  body and dropped it from its list, one short, and the walk read past the list's end (IndexOutOfBoundsException)
	 *  before the conversion began; since 8.x.  Now a page sequence for each section, each at its own page size. */
	@Test
	public void ajTheLastSectionsPropertiesInTheLastParagraph() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		String mar = "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"720\" w:footer=\"720\" w:gutter=\"0\"/>";
		mdp.getContent().add(el("<w:p><w:pPr><w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>" + mar
				+ "</w:sectPr></w:pPr><w:r><w:t>SECTION ONE</w:t></w:r></w:p>"));
		mdp.getContent().add(el("<w:p><w:pPr><w:sectPr><w:pgSz w:w=\"16838\" w:h=\"11906\" w:orient=\"landscape\"/>" + mar
				+ "</w:sectPr></w:pPr><w:r><w:t>SECTION TWO</w:t></w:r></w:p>"));
		mdp.getJaxbElement().getBody().setSectPr(null);
		Document fo = strictFo(p);
		assertEquals(2, fo.getElementsByTagNameNS(FO, "page-sequence").getLength());
		String text = text(fo);
		assertTrue(text, text.contains("SECTION ONE") && text.contains("SECTION TWO"));
		java.util.Set<String> widths = new java.util.TreeSet<>();
		NodeList masters = fo.getElementsByTagNameNS(FO, "simple-page-master");
		for (int i = 0; i < masters.getLength(); i++) {
			widths.add(((Element) masters.item(i)).getAttribute("page-width"));
		}
		assertEquals("portrait and landscape: " + widths, 2, widths.size());
		assertPdf(p);
	}

	/** X (CR-089 round 3, 3 documents): a footnote holding a table, a w:br in one of its cells.  The cell's paragraphs
	 *  were converted as if not in a note, and the break was the block-in-inline idiom, which FOP refuses in an
	 *  fo:inline anywhere inside fo:footnote ("An fo:inline that is a descendant of an fo:leader or fo:footnote may not
	 *  have block-level children"): the whole PDF was lost after the walk.  Now the break is U+2028, as in a
	 *  footnote's own paragraphs. */
	@Test
	public void xABreakInATableInAFootnote() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		FootnotesPart fp = new FootnotesPart();
		fp.setJaxbElement((org.docx4j.wml.CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes " + NS + ">"
				+ "<w:footnote w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r></w:p></w:footnote>"
				+ "<w:footnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>"
				+ "<w:footnote w:id=\"1\"><w:p><w:r><w:footnoteRef/></w:r><w:r><w:t xml:space=\"preserve\"> THE NOTE</w:t></w:r></w:p>"
				+ "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"3000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr>"
				+ "<w:p><w:r><w:t>LINE ONE</w:t><w:br/><w:t>LINE TWO</w:t></w:r></w:p></w:tc></w:tr></w:tbl>"
				+ "<w:p/></w:footnote></w:footnotes>")));
		mdp.addTargetPart(fp);
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">THE TEXT</w:t></w:r>"
				+ "<w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:footnoteReference w:id=\"1\"/></w:r></w:p>"));
		String text = text(strictFo(p));
		assertTrue(text, text.contains("LINE ONE LINE TWO"));
		assertPdf(p);
	}

	/** X2 (CR-089 round 5, 2 documents): a page break in a footnote ({@code <w:br w:type="page"/>}, in its own run after
	 *  the mark, or between two runs of text), which handleBr gave BrWriter's block (break-before="page") inside the
	 *  note's fo:inline: FOP refuses it, and the whole PDF was lost.  Word draws a page or column break in a footnote or
	 *  an endnote as a line break (round cr089-p7b, x01 to x04), and so does docx4j now: U+2028 in a footnote; in an
	 *  endnote, which is in the flow, a line break where it had broken the page. */
	@Test
	public void x2APageBreakInANote() throws Exception {
		for (String type : new String[] {"page", "column"}) {
			WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
			MainDocumentPart mdp = p.getMainDocumentPart();
			FootnotesPart fp = new FootnotesPart();
			fp.setJaxbElement((org.docx4j.wml.CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes " + NS + ">"
					+ "<w:footnote w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r></w:p></w:footnote>"
					+ "<w:footnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>"
					+ "<w:footnote w:id=\"1\"><w:p><w:r><w:footnoteRef/></w:r><w:r><w:t xml:space=\"preserve\"> NOTE-A</w:t></w:r>"
					+ "<w:r><w:br w:type=\"" + type + "\"/></w:r><w:r><w:t>NOTE-B</w:t></w:r></w:p></w:footnote>"
					+ "<w:footnote w:id=\"2\"><w:p><w:r><w:footnoteRef/></w:r><w:r><w:br w:type=\"" + type + "\"/></w:r>"
					+ "<w:r><w:t>NOTE-C</w:t></w:r></w:p></w:footnote></w:footnotes>")));
			mdp.addTargetPart(fp);
			mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">THE TEXT</w:t></w:r>"
					+ "<w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:footnoteReference w:id=\"1\"/></w:r>"
					+ "<w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:footnoteReference w:id=\"2\"/></w:r></w:p>"));
			String text = text(strictFo(p));
			assertTrue(type + ": " + text, text.contains("NOTE-A NOTE-B"));
			assertTrue(type + ": " + text, text.contains(" NOTE-C"));
			assertPdf(p);
		}
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart ep = new org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart();
		ep.setJaxbElement((org.docx4j.wml.CTEndnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:endnotes " + NS + ">"
				+ "<w:endnote w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r></w:p></w:endnote>"
				+ "<w:endnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:endnote>"
				+ "<w:endnote w:id=\"1\"><w:p><w:r><w:endnoteRef/></w:r><w:r><w:t xml:space=\"preserve\"> NOTE-A</w:t></w:r>"
				+ "<w:r><w:br w:type=\"page\"/></w:r><w:r><w:t>NOTE-B</w:t></w:r></w:p></w:endnote></w:endnotes>")));
		mdp.addTargetPart(ep);
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">THE TEXT</w:t></w:r>"
				+ "<w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:endnoteReference w:id=\"1\"/></w:r></w:p>"));
		Document fo = strictFo(p);
		assertTrue(text(fo), text(fo).contains("NOTE-A") && text(fo).contains("NOTE-B"));
		NodeList blocks = fo.getElementsByTagNameNS(FO, "block");
		for (int i = 0; i < blocks.getLength(); i++) {
			assertFalse("the endnote's page break breaks no page", "page".equals(((Element) blocks.item(i)).getAttribute("break-before")));
		}
		assertPdf(p);
	}

	/** J2 (CR-089 round 3): a w:pgMar with its header and footer distances and none of its four margins. Word reads
	 *  each absent margin as 1440 twips (round cr089-p5, m01 to m03; its save writes them); docx4j's PageDimensions
	 *  read null, and the whole PDF was lost to an NPE.  Now the page is laid out as with 1440 margins.  With no
	 *  w:pgMar at all, 1440 too (m04; Jason, 2026-11-30), where docx4j took the docx4j.PageMargins property. */
	@Test
	public void j2PageMarginsAbsent() throws Exception {
		for (String pgMar : new String[] {"<w:pgMar w:header=\"720\" w:footer=\"720\"/>", "",
				"<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:header=\"720\" w:footer=\"720\" w:gutter=\"0\"/>"}) {
			Document absent = strictFo(withPgMar(pgMar));
			Document control = strictFo(withPgMar("<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" "
					+ "w:header=\"720\" w:footer=\"720\" w:gutter=\"0\"/>"));
			assertTrue(text(absent).contains("TEXT of a page whose margins are absent."));
			Element a = (Element) absent.getElementsByTagNameNS(FO, "simple-page-master").item(0);
			Element c = (Element) control.getElementsByTagNameNS(FO, "simple-page-master").item(0);
			for (String attr : new String[] {"margin-left", "margin-right", "margin-top", "margin-bottom"}) {
				assertEquals(pgMar + " " + attr, c.getAttribute(attr), a.getAttribute(attr));
			}
			Element ab = (Element) a.getElementsByTagNameNS(FO, "region-body").item(0);
			Element cb = (Element) c.getElementsByTagNameNS(FO, "region-body").item(0);
			for (String attr : new String[] {"margin-left", "margin-right", "margin-top", "margin-bottom"}) {
				assertEquals(pgMar + " region-body " + attr, cb.getAttribute(attr), ab.getAttribute(attr));
			}
		}
		WordprocessingMLPackage p = withPgMar("<w:pgMar w:header=\"720\" w:footer=\"720\"/>");
		strictFo(p);
		assertEquals("the document as it was", null, p.getMainDocumentPart().getJaxbElement().getBody().getSectPr().getPgMar().getLeft());
		assertPdf(p);
	}

	private static WordprocessingMLPackage withPgMar(String pgMar) throws Exception {
		return withSectPr("<w:pgSz w:w=\"11906\" w:h=\"16838\"/>", pgMar);
	}

	private static WordprocessingMLPackage withSectPr(String pgSz, String pgMar) throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "TEXT of a page whose margins are absent.");
		org.docx4j.wml.SectPr sectPr = (org.docx4j.wml.SectPr) XmlUtils.unmarshalString("<w:sectPr " + NS + ">"
				+ pgSz + pgMar + "</w:sectPr>", org.docx4j.jaxb.Context.jc, org.docx4j.wml.SectPr.class);
		mdp.getJaxbElement().getBody().setSectPr(sectPr);
		return p;
	}

	/** J3 (CR-089 round 5): a w:pgSz with no w:w, no w:h, or neither (the document's: {@code <w:pgSz w:code="0"/>}).
	 *  Word reads an absent w:w as 12240 twips and an absent w:h as 15840, each on its own, whatever w:code or w:orient
	 *  say (round cr089-p7, j01 to j06 and j08; its save writes them); docx4j's PageDimensions read null, and the whole
	 *  PDF was lost to an NPE in the section wrappers.  Now each page is laid out as with those values written.  With
	 *  no w:pgSz at all, a Letter page too (j07; Jason, 2026-11-30), where docx4j took the docx4j.PageSize property. */
	@Test
	public void j3PageSizeAbsent() throws Exception {
		String mar = "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"720\" w:footer=\"720\" w:gutter=\"0\"/>";
		String[][] cases = {
				{"<w:pgSz w:code=\"0\"/>", "<w:pgSz w:w=\"12240\" w:h=\"15840\"/>"},
				{"<w:pgSz/>", "<w:pgSz w:w=\"12240\" w:h=\"15840\"/>"},
				{"<w:pgSz w:code=\"9\"/>", "<w:pgSz w:w=\"12240\" w:h=\"15840\"/>"},
				{"<w:pgSz w:h=\"16838\"/>", "<w:pgSz w:w=\"12240\" w:h=\"16838\"/>"},
				{"<w:pgSz w:w=\"11906\"/>", "<w:pgSz w:w=\"11906\" w:h=\"15840\"/>"},
				{"<w:pgSz w:orient=\"landscape\"/>", "<w:pgSz w:w=\"12240\" w:h=\"15840\" w:orient=\"landscape\"/>"},
				{"", "<w:pgSz w:w=\"12240\" w:h=\"15840\"/>"}};
		for (String[] c : cases) {
			Element a = (Element) strictFo(withSectPr(c[0], mar)).getElementsByTagNameNS(FO, "simple-page-master").item(0);
			Element w = (Element) strictFo(withSectPr(c[1], mar)).getElementsByTagNameNS(FO, "simple-page-master").item(0);
			for (String attr : new String[] {"page-width", "page-height"}) {
				assertEquals(c[0] + " " + attr, w.getAttribute(attr), a.getAttribute(attr));
			}
		}
		WordprocessingMLPackage p = withSectPr("<w:pgSz w:code=\"0\"/>", mar);
		strictFo(p);
		assertEquals("the document as it was", null, p.getMainDocumentPart().getJaxbElement().getBody().getSectPr().getPgSz().getW());
		assertPdf(p);
	}

	/** J3's neighbour (round cr089-p7c, j09): a body with no w:sectPr at all.  Word lays it out on its own new document's
	 *  page, from the machine's defaults (A4 on the VM), not as an empty w:sectPr's Letter (j10); docx4j's like of those
	 *  defaults is its docx4j.PageSize and docx4j.PageMargins properties, as before 17.3.8.  Run with A4 and NARROW. */
	@Test
	public void j3NoSectPrAtAllTakesTheProperties() throws Exception {
		java.util.Properties props = org.docx4j.Docx4jProperties.getProperties();
		String[] keys = {"docx4j.PageSize", "docx4j.PageOrientationLandscape", "docx4j.PageMargins"};
		String[] was = new String[keys.length];
		for (int i = 0; i < keys.length; i++) was[i] = props.getProperty(keys[i]);
		try {
			org.docx4j.Docx4jProperties.setProperty("docx4j.PageSize", "A4");
			org.docx4j.Docx4jProperties.setProperty("docx4j.PageOrientationLandscape", "false");
			org.docx4j.Docx4jProperties.setProperty("docx4j.PageMargins", "NARROW");
			WordprocessingMLPackage none = withSectPr("", "");
			none.getMainDocumentPart().getJaxbElement().getBody().setSectPr(null);
			Element a = (Element) strictFo(none).getElementsByTagNameNS(FO, "simple-page-master").item(0);
			Element w = (Element) strictFo(withSectPr("<w:pgSz w:w=\"11907\" w:h=\"16839\"/>",
					"<w:pgMar w:top=\"720\" w:right=\"720\" w:bottom=\"720\" w:left=\"720\"/>"))
					.getElementsByTagNameNS(FO, "simple-page-master").item(0);
			for (String attr : new String[] {"page-width", "page-height", "margin-left", "margin-top"}) {
				assertEquals(attr, w.getAttribute(attr), a.getAttribute(attr));
			}
			WordprocessingMLPackage again = withSectPr("", "");
			again.getMainDocumentPart().getJaxbElement().getBody().setSectPr(null);
			assertPdf(again);
		} finally {
			for (int i = 0; i < keys.length; i++) {
				if (was[i] == null) props.remove(keys[i]); else props.setProperty(keys[i], was[i]);
			}
		}
	}

	/** AM (CR-089 round 6): a body holding a w:sectPr and no block.  docx4j refused it ("MainDocumentPart empty", since
	 *  2013), before the conversion.  Word draws one page of the section's size and margins, its header drawn, as with
	 *  one empty paragraph, which its save adds (round cr089-p9, m00 to m03); so does docx4j now, the paragraph in the
	 *  working copy only.  An empty w:body, no w:sectPr either, is a page of the properties' size. */
	@Test
	public void amABodyWithNoParagraph() throws Exception {
		WordprocessingMLPackage p = withSectPr("<w:pgSz w:w=\"10080\" w:h=\"7200\"/>",
				"<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"720\" w:footer=\"720\" w:gutter=\"0\"/>");
		MainDocumentPart mdp = p.getMainDocumentPart();
		mdp.getContent().clear();
		org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart hp = new org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart(
				new org.docx4j.openpackaging.parts.PartName("/word/header1.xml"));
		org.docx4j.wml.Hdr hdr = org.docx4j.jaxb.Context.getWmlObjectFactory().createHdr();
		hdr.getContent().add(mdp.createParagraphOfText("HEADERLINE"));
		hp.setJaxbElement(hdr);
		Relationship rel = mdp.addTargetPart(hp);
		org.docx4j.wml.HeaderReference ref = org.docx4j.jaxb.Context.getWmlObjectFactory().createHeaderReference();
		ref.setId(rel.getId());
		ref.setType(org.docx4j.wml.HdrFtrRef.DEFAULT);
		mdp.getJaxbElement().getBody().getSectPr().getEGHdrFtrReferences().add(ref);
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(save(p)));
		assertEquals(0, loaded.getMainDocumentPart().getContent().size());

		Document fo = strictFo(loaded);
		assertEquals(1, fo.getElementsByTagNameNS(FO, "page-sequence").getLength());
		Element master = (Element) fo.getElementsByTagNameNS(FO, "simple-page-master").item(0);
		Element control = (Element) strictFo(withSectPr("<w:pgSz w:w=\"10080\" w:h=\"7200\"/>", "<w:pgMar w:top=\"1440\" "
				+ "w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"720\" w:footer=\"720\" w:gutter=\"0\"/>"))
				.getElementsByTagNameNS(FO, "simple-page-master").item(0);
		for (String attr : new String[] {"page-width", "page-height", "margin-left", "margin-top"}) {
			assertEquals(attr, control.getAttribute(attr), master.getAttribute(attr));
		}
		Element flow = (Element) fo.getElementsByTagNameNS(FO, "flow").item(0);
		assertTrue("a block in the flow", flow.getElementsByTagNameNS(FO, "block").getLength() > 0);
		assertTrue(text(fo), text(fo).contains("HEADERLINE"));
		assertEquals("the document as it was", 0, loaded.getMainDocumentPart().getContent().size());
		assertPdf(loaded);
		assertEquals("the document as it was", 0, loaded.getMainDocumentPart().getContent().size());

		WordprocessingMLPackage empty = WordprocessingMLPackage.createPackage();
		empty.getMainDocumentPart().getContent().clear();
		empty.getMainDocumentPart().getJaxbElement().getBody().setSectPr(null);
		assertEquals(1, strictFo(empty).getElementsByTagNameNS(FO, "page-sequence").getLength());
		assertPdf(empty);
		assertEquals("the document as it was", 0, empty.getMainDocumentPart().getContent().size());
	}

	/** AP (CR-089 round 6): a text box too low for a line (the document's: wps 62492 by 96947 EMU, 4.9 by 7.65 pt, Word's
	 *  insets, a:noAutofit, vertOverflow="overflow", 530,000 characters; FOP timed out setting them a character or two a
	 *  line).  Word draws the box and none of its text (round cr089-p9, p01 to p03); so does docx4j now, on both FO
	 *  routes, for a DrawingML and a VML box.  A box narrower than its insets but high enough keeps its text (corpus
	 *  document 4083's check marks: 3.55 by 29.6 pt), as do a bigger box and one that grows with its text. */
	@Test
	public void apATextBoxTooLowForALine() throws Exception {
		String tiny = wpsBox(62492, 96947, "<a:noAutofit/>", "TINYBOX text");
		String grows = wpsBox(62492, 96947, "<a:spAutoFit/>", "GROWING text");
		String control = wpsBox(1270000, 508000, "<a:noAutofit/>", "CONTROLBOX text");
		String vmlTiny = vmlBox("width:4.9pt;height:7.65pt", "VMLTINY text");
		String vmlMark = vmlBox("width:3.55pt;height:29.6pt", "X");
		WordprocessingMLPackage p = textBox("<w:p><w:r>" + tiny + "</w:r><w:r>" + grows + "</w:r><w:r>" + control
				+ "</w:r><w:r>" + vmlTiny + "</w:r><w:r>" + vmlMark + "</w:r></w:p>");
		for (int flags : new int[] {Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL}) {
			FOSettings settings = Docx4J.createFOSettings();
			settings.setOpcPackage(p);
			settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toFO(settings, out, flags);
			String fo = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
			String route = flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT " : "visitor ";
			assertFalse(route + "the tiny box's text", fo.contains("TINYBOX"));
			assertFalse(route + "the tiny VML box's text", fo.contains("VMLTINY"));
			assertTrue(route + "a box that grows", fo.contains("GROWING"));
			assertTrue(route + "the control", fo.contains("CONTROLBOX"));
			assertTrue(route + "the narrow, high box", fo.contains(">X<"));
			assertTrue(route + "the paragraph after", fo.contains("AFTER the box."));
		}
		assertPdf(p);
	}

	/** AR (CR-089 round 6) and its neighbours (round cr089-nil1, the CR's U19 and U20): xsi:nil, which Word ignores on every
	 *  element.  Apache POI's {@code <w:t xsi:nil="true"/>} was a text of null the walk's guard left out with its
	 *  paragraph; a nil w:tbl or style lost the whole PDF.  Now each is read as without the mark (XsiNil), the
	 *  conversion complete under strict. */
	@Test
	public void arXsiNilAsWordReadsIt() throws Exception {
		String xsi = " xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:nil=\"true\"";
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">BEFORE </w:t></w:r><w:r><w:t>EMPTYNIL</w:t></w:r>"
				+ "<w:r><w:t xml:space=\"preserve\"> AFTER</w:t></w:r></w:p>"));
		mdp.getContent().add(el("<w:tbl><w:tblPr><w:tblW w:w=\"3000\" w:type=\"dxa\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"3000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>TABLETEXT</w:t></w:r></w:p></w:tc></w:tr></w:tbl>"));
		mdp.getContent().add(el("<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>STYLEDTEXT</w:t></w:r></w:p>"));
		mdp.getStyleDefinitionsPart().getStyleById("Heading1"); // the style in the part
		byte[] docx = save(p);
		docx = replaceInEntry(docx, "word/document.xml", "<w:t>EMPTYNIL</w:t>", "<w:t" + xsi + "/>");
		docx = replaceInEntry(docx, "word/document.xml", "<w:tbl>", "<w:tbl" + xsi + ">");
		docx = replaceInEntry(docx, "word/styles.xml", "w:styleId=\"Heading1\"", "w:styleId=\"Heading1\"" + xsi);
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
		String text = text(strictFo(loaded));
		for (String t : new String[] {"BEFORE", "AFTER", "TABLETEXT", "STYLEDTEXT"}) assertTrue(t + " in " + text, text.contains(t));
		assertPdf(loaded);
	}

	/** AS (CR-089 round 7): a bookmark before a table cell's paragraph, in a text box (the document's: a wps:txbx
	 *  holding a one-cell table, its row of an exact height, the cell beginning w:bookmarkStart, a TOC's target).
	 *  BookmarkMover took the box's content for part of the paragraph the box is anchored in and left the bookmark
	 *  among the cell's blocks, where its fo:inline is FO that XSL forbids (in the fo:table-cell, or in the
	 *  fo:block-container of an exact-height row), and FOP refused the document.  Now the mover treats the box's
	 *  content as the body's, and the bookmark is in the cell's paragraph; and with that preprocess switched off,
	 *  the anchor is an fo:block (G's, which didn't know a cell's content during the walk).  Each case under strict,
	 *  complete, a link to the bookmark finding it. */
	@Test
	public void asABookmarkBeforeACellParagraphInATextBox() throws Exception {
		String start = "<w:bookmarkStart w:id=\"1\" w:name=\"AsTarget\"/>", end = "<w:bookmarkEnd w:id=\"1\"/>";
		String direct = start + "<w:p><w:r><w:t>THE TARGET</w:t></w:r></w:p>" + end;
		String exact = "<w:trPr><w:trHeight w:val=\"400\" w:hRule=\"exact\"/></w:trPr>";
		String[][] cases = {
				{"a cell in the body", asCell("", start, end)},
				{"a VML box", asAnchored(vmlBoxHolding(direct))},
				{"a cell in a VML box", asAnchored(vmlBoxHolding(asCell("", start, end) + "<w:p/>"))},
				{"an exact-height cell in a VML box", asAnchored(vmlBoxHolding(asCell(exact, start, end) + "<w:p/>"))},
				{"a DrawingML box", asAnchored(wpsBoxHolding(direct))},
				{"a cell in a DrawingML box", asAnchored(wpsBoxHolding(asCell("", start, end) + "<w:p/>"))},
				{"an exact-height cell in a DrawingML box", asAnchored(wpsBoxHolding(asCell(exact, start, end) + "<w:p/>"))},
		};
		DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		for (String[] c : cases) {
			for (boolean mover : new boolean[] {true, false}) {
				String what = c[0] + (mover ? "" : ", BookmarkMover off");
				WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
				MainDocumentPart mdp = p.getMainDocumentPart();
				para(mdp, "BEFORE.");
				mdp.getContent().add(el(c[1]));
				mdp.getContent().add(el("<w:p><w:hyperlink w:anchor=\"AsTarget\"><w:r><w:t>THE LINK</w:t></w:r></w:hyperlink></w:p>"));

				Document fo = dbf.newDocumentBuilder().parse(
						new ByteArrayInputStream(asStrict(p, FOSettings.INTERNAL_FO_MIME, mover, what)));
				Element anchor = anchor(fo, "AsTarget");
				Element parent = (Element) anchor.getParentNode();
				if (mover) {
					assertEquals(what, "inline", anchor.getLocalName());
					assertEquals(what, "block", parent.getLocalName());
					assertTrue(what + ": in its paragraph, " + parent.getTextContent(), parent.getTextContent().contains("THE TARGET"));
				} else {
					assertEquals(what, "block", anchor.getLocalName());
					assertTrue(what + ": among blocks, in fo:" + parent.getLocalName(),
							"table-cell".equals(parent.getLocalName()) || "block-container".equals(parent.getLocalName()));
				}
				assertTrue(what, text(fo).contains("THE TARGET"));
				NodeList links = fo.getElementsByTagNameNS(FO, "basic-link");
				assertEquals(what, 1, links.getLength());
				assertEquals(what, "AsTarget", ((Element) links.item(0)).getAttribute("internal-destination"));

				byte[] pdf = asStrict(p, "application/pdf", mover, what);
				assertTrue(what + ": a PDF, " + pdf.length + " bytes",
						pdf.length > 4 && pdf[0] == '%' && pdf[1] == 'P' && pdf[2] == 'D' && pdf[3] == 'F');
			}
		}
	}

	/** Under strict, with BookmarkMover or without; the report complete */
	private static byte[] asStrict(WordprocessingMLPackage p, String mime, boolean mover, String what) throws Exception {
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(p);
		settings.setApacheFopMime(mime);
		settings.setErrorHandling(org.docx4j.convert.out.ErrorHandling.STRICT);
		if (!mover) settings.getFeatures().remove(org.docx4j.convert.out.ConversionFeatures.PP_COMMON_MOVE_BOOKMARKS);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		assertTrue(what + ": " + settings.getReport(), settings.getReport().isComplete());
		return out.toByteArray();
	}

	/** A one-cell table whose cell begins with the bookmark, before its paragraph */
	private static String asCell(String trPr, String start, String end) {
		return "<w:tbl><w:tblPr><w:tblW w:w=\"3000\" w:type=\"dxa\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"3000\"/></w:tblGrid>"
				+ "<w:tr>" + trPr + "<w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr>" + start
				+ "<w:p><w:r><w:t>THE TARGET</w:t></w:r></w:p>" + end + "</w:tc></w:tr></w:tbl>";
	}

	private static String asAnchored(String box) {
		return "<w:p><w:r><w:t>ANCHOR</w:t></w:r><w:r>" + box + "</w:r></w:p>";
	}

	private static String wpsBoxHolding(String content) {
		String marker = "<w:p><w:r><w:t>CONTENT</w:t></w:r></w:p>";
		String box = wpsBox(2540000, 1270000, "<a:noAutofit/>", "CONTENT");
		assertTrue(box.contains(marker));
		return box.replace(marker, content);
	}

	private static String vmlBoxHolding(String content) {
		String marker = "<w:p><w:r><w:t>CONTENT</w:t></w:r></w:p>";
		String box = vmlBox("width:200pt;height:100pt", "CONTENT");
		assertTrue(box.contains(marker));
		return box.replace(marker, content);
	}

	private static String wpsBox(long cx, long cy, String autofit, String text) {
		return "<w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"114300\" distR=\"114300\" simplePos=\"0\" relativeHeight=\"1\" "
				+ "behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"" + cx + "\" cy=\"" + cy + "\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/>"
				+ "<wp:wrapSquare wrapText=\"bothSides\"/><wp:docPr id=\"" + (cx + cy) + "\" name=\"Text Box\"/><wp:cNvGraphicFramePr/>"
				+ "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">"
				+ "<wps:wsp><wps:cNvSpPr txBox=\"1\"/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"" + cx + "\" cy=\"" + cy + "\"/>"
				+ "</a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></wps:spPr>"
				+ "<wps:txbx><w:txbxContent><w:p><w:r><w:t>" + text + "</w:t></w:r></w:p></w:txbxContent></wps:txbx>"
				+ "<wps:bodyPr rot=\"0\" vertOverflow=\"overflow\" horzOverflow=\"overflow\" vert=\"horz\" wrap=\"square\" lIns=\"91440\" "
				+ "tIns=\"45720\" rIns=\"91440\" bIns=\"45720\" anchor=\"t\">" + autofit + "</wps:bodyPr></wps:wsp>"
				+ "</a:graphicData></a:graphic></wp:anchor></w:drawing>";
	}

	private static String vmlBox(String size, String text) {
		return "<w:pict><v:shape id=\"_x0000_s" + Math.abs(size.hashCode()) + "\" type=\"#_x0000_t202\" "
				+ "style=\"position:absolute;margin-left:0;margin-top:0;" + size + ";z-index:1\">"
				+ "<v:textbox><w:txbxContent><w:p><w:r><w:t>" + text + "</w:t></w:r></w:p></w:txbxContent></v:textbox></v:shape></w:pict>";
	}

	/** CR-089 phase 8 (Jason, 2026-11-30: "Better for an error to finger the producer (eg "suspected cause
	 *  PHPWord")"): strict's refusal ends naming the document's producer from its docProps/app.xml, a suspected cause
	 *  where it isn't Microsoft Office, and the report holds it.  The element is round 5's AL shape, PHPWord's: a VML
	 *  picture whose size has a decimal comma, which the walk's guard leaves out. */
	@Test
	public void theRefusalNamesTheProducer() throws Exception {
		String[][] cases = {
				{"PHPWord", null, "PHPWord", " (suspected cause: PHPWord, the document's producer per its docProps/app.xml)"},
				{"Microsoft Office Word", "16.0000", "Microsoft Office Word 16.0000",
						" (the document's producer: Microsoft Office Word 16.0000, per its docProps/app.xml)"},
				{null, null, null, null}};
		for (String[] c : cases) {
			WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
			p.getDocPropsExtendedPart().getContents().setApplication(c[0]);
			p.getDocPropsExtendedPart().getContents().setAppVersion(c[1]);
			MainDocumentPart mdp = p.getMainDocumentPart();
			para(mdp, "TEXT of a document a producer wrote.");
			java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
			ByteArrayOutputStream png = new ByteArrayOutputStream();
			javax.imageio.ImageIO.write(im, "png", png);
			BinaryPartAbstractImage ip = BinaryPartAbstractImage.createImagePart(p, png.toByteArray());
			String rid = ip.getSourceRelationships().get(0).getId();
			mdp.getContent().add(el("<w:p><w:r><w:pict><v:shape type=\"#_x0000_t75\" stroked=\"f\" "
					+ "style=\"width:112,5pt; height:45,75pt;\"><v:imagedata r:id=\"" + rid + "\"/></v:shape></w:pict></w:r></w:p>"));

			FOSettings settings = Docx4J.createFOSettings();
			settings.setOpcPackage(p);
			settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
			settings.setErrorHandling(org.docx4j.convert.out.ErrorHandling.STRICT);
			try {
				Docx4J.toFO(settings, new ByteArrayOutputStream(), Docx4J.FLAG_NONE);
				org.junit.Assert.fail("strict, and the picture left out");
			} catch (org.docx4j.openpackaging.exceptions.Docx4JException e) {
				assertTrue(e.getMessage(), e.getMessage().startsWith(org.docx4j.convert.out.ConversionReport.ELEMENT_FAILED));
				if (c[3] == null) {
					assertFalse(e.getMessage(), e.getMessage().contains("producer"));
				} else {
					assertTrue(e.getMessage() + " / " + settings.getReport() + " / " + org.docx4j.convert.out.ConversionReport.producerOf(p),
							e.getMessage().endsWith(c[3]));
				}
			}
			assertEquals(c[2], settings.getReport().getProducer());
		}
	}

	/** Y (CR-089 round 3): a vertical merge begun over grid columns 4-5 whose last continuation covers column 4 alone,
	 *  w:gridAfter taking column 5.  docx4j spanned the merged cell four rows at two columns and wrote the gridAfter
	 *  cell in the column the merge held: FOP refused the row (more cells than columns), and the whole PDF was lost.
	 *  Word (round cr089-p5, y00, y01) draws the merge down through the narrow row at its width and gives the merged
	 *  content's height to the last row it spans in full; docx4j now ends the merge there, the narrow continuation a
	 *  cell of its own. */
	@Test
	public void yAMergeThatNarrowsIntoGridAfter() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		StringBuilder rows = new StringBuilder();
		rows.append("<w:tr>" + tc("", "r0 c1") + tc("", "r0 c2") + tc("", "r0 c3") + tc("<w:gridSpan w:val=\"2\"/>", "r0 c4-5") + "</w:tr>");
		rows.append("<w:tr>" + tc("", "r1 c1") + tc("<w:vMerge w:val=\"restart\"/>", "MERGED A") + tc("", "r1 c3")
				+ tc("<w:gridSpan w:val=\"2\"/><w:vMerge w:val=\"restart\"/>", "MERGED B") + "</w:tr>");
		for (int r = 2; r <= 3; r++) {
			rows.append("<w:tr>" + tc("", "r" + r + " c1") + tc("<w:vMerge/>", "") + tc("", "r" + r + " c3")
					+ tc("<w:gridSpan w:val=\"2\"/><w:vMerge/>", "") + "</w:tr>");
		}
		rows.append("<w:tr><w:trPr><w:gridAfter w:val=\"1\"/></w:trPr>" + tc("", "r4 c1") + tc("<w:vMerge/>", "") + tc("", "r4 c3")
				+ tc("<w:vMerge/>", "") + "</w:tr>");
		rows.append("<w:tr><w:trPr><w:gridAfter w:val=\"1\"/></w:trPr>" + tc("", "r5 c1") + tc("", "r5 c2") + tc("", "r5 c3")
				+ tc("", "r5 c4") + "</w:tr>");
		mdp.getContent().add(el("<w:tbl><w:tblPr><w:tblW w:w=\"8800\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"4000\"/><w:gridCol w:w=\"1500\"/><w:gridCol w:w=\"1500\"/><w:gridCol w:w=\"1500\"/>"
				+ "<w:gridCol w:w=\"300\"/></w:tblGrid>" + rows + "</w:tbl>"));
		para(mdp, "AFTER the table.");

		Document fo = strictFo(p);
		Element mergedB = cellHolding(fo, "MERGED B");
		assertNotNull(mergedB);
		assertEquals("the merge ends at the last row it spans in full", "3", mergedB.getAttribute("number-rows-spanned"));
		assertEquals("2", mergedB.getAttribute("number-columns-spanned"));
		assertEquals("MERGED A, unchanged", "4", cellHolding(fo, "MERGED A").getAttribute("number-rows-spanned"));
		assertPdf(p);
	}

	/** A negative font size (found reading round cr043-c): `font-size="-12.0pt"` in the FO, which FOP refuses, and the
	 *  whole PDF was lost.  Word draws it at its largest size, 1638 pt (65512 half-points, -24 in 16 unsigned bits), a
	 *  Word defect; docx4j draws the run at its inherited size (Jason, 2026-11-29): the paragraph's, or its character
	 *  style's.  In both forms, the integer and the universal measure. */
	@Test
	public void aNegativeFontSizeIsTheInheritedSize() throws Exception {
		for (String sz : new String[] {"-24", "-12pt"}) {
			WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
			MainDocumentPart mdp = p.getMainDocumentPart();
			org.docx4j.wml.Style big = (org.docx4j.wml.Style) XmlUtils.unmarshalString("<w:style " + NS + " w:type=\"character\" "
					+ "w:styleId=\"Big\"><w:name w:val=\"Big\"/><w:rPr><w:sz w:val=\"32\"/></w:rPr></w:style>");
			mdp.getStyleDefinitionsPart().getJaxbElement().getStyle().add(big);
			mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">PLAIN </w:t></w:r>"
					+ "<w:r><w:rPr><w:sz w:val=\"901\"/></w:rPr><w:t xml:space=\"preserve\">NEGATIVE </w:t></w:r>"
					+ "<w:r><w:rPr><w:rStyle w:val=\"Big\"/><w:sz w:val=\"902\"/></w:rPr><w:t>STYLED</w:t></w:r></w:p>"));
			byte[] docx = replaceInEntry(replaceInEntry(save(p), "word/document.xml", "w:val=\"901\"", "w:val=\"" + sz + "\""),
					"word/document.xml", "w:val=\"902\"", "w:val=\"" + sz + "\"");
			WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));

			Document fo = strictFo(loaded);
			assertEquals(sz, inlineSize(fo, "PLAIN"), inlineSize(fo, "NEGATIVE"));
			assertEquals(sz + ": the character style's 16pt", "16.0pt", inlineSize(fo, "STYLED"));
			assertPdf(loaded);
		}
	}

	/** AT (round 7): a numeric picture and a formula's numbers in a comma-decimal document's own symbols
	 *  ({@code w:decimalSymbol} ",", {@code w:listSeparator} ";"), as Word reads them on its author's machine (de-DE's,
	 *  round cr089-at2, CR-089 U21); the picture was refused ({@code FieldFormattingException}: a grouping comma after
	 *  the point) and the field left out.  And a {@code w:dirty} field, which Word updates on open, evaluated over its
	 *  stale cached result; one whose evaluation fails, its cached result, reported, not left out (CR-089 phase 10). */
	@Test
	public void atANumericPictureInTheDocumentsSymbols() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		org.docx4j.wml.CTSettings settings = mdp.getDocumentSettingsPart(true).getJaxbElement();
		org.docx4j.wml.CTSettings.DecimalSymbol d = new org.docx4j.wml.CTSettings.DecimalSymbol();
		d.setVal(",");
		settings.setDecimalSymbol(d);
		org.docx4j.wml.CTSettings.ListSeparator l = new org.docx4j.wml.CTSettings.ListSeparator();
		l.setVal(";");
		settings.setListSeparator(l);
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">AT [</w:t></w:r>"
				+ "<w:fldSimple w:instr=\" =52000000/3,4528 \\# &quot;#.##0,00&quot; \"/><w:r><w:t>]</w:t></w:r></w:p>"));
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">SUM [</w:t></w:r>"
				+ "<w:fldSimple w:instr=\" =SUM(1,5;2,25) \"/><w:r><w:t>]</w:t></w:r></w:p>"));
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">DIRTY [</w:t></w:r>"
				+ "<w:fldSimple w:instr=\" =1+1 \" w:dirty=\"true\"><w:r><w:t>stale</w:t></w:r></w:fldSimple>"
				+ "<w:r><w:t>]</w:t></w:r></w:p>"));
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">CLEAN [</w:t></w:r>"
				+ "<w:fldSimple w:instr=\" =1+1 \"><w:r><w:t>kept</w:t></w:r></w:fldSimple><w:r><w:t>]</w:t></w:r></w:p>"));
		// a complex field's dirty flag (its begin w:fldChar), carried by FieldsCombiner
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">COMPLEX [</w:t></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"begin\" w:dirty=\"true\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> =2*3 </w:instrText></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>stale</w:t></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r>"
				+ "<w:r><w:t>]</w:t></w:r></w:p>"));
		// a date picture's names in the language of the field's own run (Word round cr089-at3), not the document's
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">MONTH [</w:t></w:r>"
				+ "<w:fldSimple w:instr=\" DATE \\@ &quot;MMMM&quot; \"><w:r><w:rPr><w:lang w:val=\"de-DE\"/></w:rPr><w:t>x</w:t></w:r></w:fldSimple>"
				+ "<w:r><w:t>]</w:t></w:r></w:p>"));
		// a picture docx4j refuses ('x' before the point): the cached result, reported
		mdp.getContent().add(el("<w:p><w:r><w:t xml:space=\"preserve\">FAILS [</w:t></w:r>"
				+ "<w:fldSimple w:instr=\" =123456 \\# x#,#x \" w:dirty=\"true\"><w:r><w:t>cached</w:t></w:r></w:fldSimple>"
				+ "<w:r><w:t>]</w:t></w:r></w:p>"));

		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(p);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		foSettings.setErrorHandling(org.docx4j.convert.out.ErrorHandling.STRICT);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, out, Docx4J.FLAG_NONE);
		assertTrue(foSettings.getReport().toString(), foSettings.getReport().isComplete());
		String text = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8).replaceAll("<[^>]*>", "");
		assertTrue(text, text.contains("AT [15.060.240,96]"));
		assertTrue(text, text.contains("SUM [3,75]"));
		assertTrue(text, text.contains("DIRTY [2]"));
		assertTrue(text, text.contains("CLEAN [kept]"));
		assertTrue(text, text.contains("COMPLEX [6]"));
		assertTrue(text, text.contains("FAILS [cached]"));
		String month = new java.text.SimpleDateFormat("MMMM", java.util.Locale.GERMANY).format(new java.util.Date());
		assertTrue(text, text.contains("MONTH [" + month + "]"));
		boolean reported = false;
		for (org.docx4j.convert.out.ConversionReport.Entry e : foSettings.getReport().getEntries()) {
			if (org.docx4j.convert.out.common.writer.AbstractFldSimpleWriter.FIELD_CACHED.equals(e.getCode())) {
				reported = true;
				assertTrue(e.toString(), !e.isLeftOut());
			}
		}
		assertTrue(foSettings.getReport().toString(), reported);

		// the conversion's own symbols, whatever the document records
		foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(p);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		foSettings.setNumberSymbols(".,,");
		out = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, out, Docx4J.FLAG_NONE);
		text = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8).replaceAll("<[^>]*>", "");
		assertTrue(text, text.contains("AT [1,506.02410]")); // as en-AU's Word reads the formula
		assertPdf(p);
	}

	/** AV (CR-089 round 7's a41ba2895a, Microsoft Office Outlook 12): a WMF from a PostScript driver, which shows each
	 *  piece of a picture by drawing its bitmap twice with SRCINVERT and a black polygon in between (the bitmap where
	 *  the polygon is; 74 such pairs in the document's larger WMF, and as many of a strip below it).  docx4j's copy of
	 *  POI drew each SRCINVERT with AlphaComposite.SRC_IN, which Batik writes as a filter on BackgroundImage; FOP draws
	 *  such a filter by rasterising everything beneath it, bitmap upon bitmap, and there was no PDF in 300 s.  Now a
	 *  pair is drawn once, the bitmap clipped to the polygon, and the SVG has no filter.  Here: 40 pairs over a
	 *  picture, each with the strip's pair interleaved as the document has them, an icon the other way (SRCAND
	 *  its mask, then one SRCINVERT), and a control's picture the third way (SRCAND its mask, then SRCPAINT: one
	 *  picture, masked). */
	@Test(timeout = 120000)
	public void avAMetafilesInvertedBitmaps() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "BEFORE the picture.");
		org.docx4j.openpackaging.parts.WordprocessingML.MetafileWmfPart part =
				new org.docx4j.openpackaging.parts.WordprocessingML.MetafileWmfPart(
						new org.docx4j.openpackaging.parts.PartName("/word/media/image1.wmf"));
		part.setBinaryData(invertedBitmapsWmf(40));
		String relId = mdp.addTargetPart(part).getId();
		mdp.getContent().add(el("<w:p><w:r><w:drawing><wp:inline><wp:extent cx=\"2540000\" cy=\"2540000\"/><wp:docPr id=\"1\" name=\"p1\"/>"
				+ "<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">"
				+ "<pic:pic xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">"
				+ "<pic:nvPicPr><pic:cNvPr id=\"9\" name=\"p1\"/><pic:cNvPicPr/></pic:nvPicPr>"
				+ "<pic:blipFill><a:blip r:embed=\"" + relId + "\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>"
				+ "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"2540000\" cy=\"2540000\"/></a:xfrm>"
				+ "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic>"
				+ "</a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"));
		para(mdp, "AFTER the picture.");

		Document fo = strictFo(p);
		String svgNs = "http://www.w3.org/2000/svg";
		assertEquals("the metafile, as SVG", 1, fo.getElementsByTagNameNS(svgNs, "svg").getLength());
		assertEquals("no filter", 0, fo.getElementsByTagNameNS(svgNs, "filter").getLength());
		NodeList images = fo.getElementsByTagNameNS(svgNs, "image");
		// the picture itself, each pair's bitmap once (not twice, and the strip's not at all), the icon's mask and the
		// icon, the control's picture (its mask is its alpha)
		assertEquals("bitmaps drawn", 1 + 40 + 2 + 1, images.getLength());
		int clipped = 0;
		for (int i = 0; i < images.getLength(); i++) {
			Element image = (Element) images.item(i);
			assertFalse("a bitmap with a filter", image.hasAttribute("filter") && !"none".equals(image.getAttribute("filter")));
			if (image.hasAttribute("clip-path")) clipped++;
		}
		assertTrue("the pairs' bitmaps are clipped to their polygons: " + clipped, clipped >= 40);
		assertFalse("BackgroundImage", XmlUtils.w3CDomNodeToString(fo).contains("BackgroundImage"));
		assertTrue(text(fo).contains("AFTER the picture."));
		assertPdf(p);
	}

	/** A placeable WMF, 1,000 by 1,000 units: a bitmap over all of it (SRCCOPY); then, a number of times, that
	 *  bitmap and a strip below it with SRCINVERT, a black polygon somewhere on the picture, and the two with
	 *  SRCINVERT again; then an icon, its mask with SRCAND and its bitmap with SRCINVERT; then a control, its mask with
	 *  SRCAND and its picture with SRCPAINT. */
	private static byte[] invertedBitmapsWmf(int pairs) {
		final int SRCCOPY = 0x00CC0020, SRCINVERT = 0x00660046, SRCAND = 0x008800C6;
		ByteArrayOutputStream records = new ByteArrayOutputStream();
		int[] largest = {8};
		wmfRecord(records, largest, 0x020B, shorts(0, 0)); // META_SETWINDOWORG
		wmfRecord(records, largest, 0x020C, shorts(1000, 1000)); // META_SETWINDOWEXT
		wmfRecord(records, largest, 0x0201, shorts(0xFFFF, 0x00FF)); // META_SETBKCOLOR white
		wmfRecord(records, largest, 0x0102, shorts(1)); // META_SETBKMODE TRANSPARENT
		wmfRecord(records, largest, 0x02FC, shorts(0, 0, 0, 0)); // META_CREATEBRUSHINDIRECT: BS_SOLID, black
		wmfRecord(records, largest, 0x02FA, shorts(5, 0, 0, 0, 0)); // META_CREATEPENINDIRECT: PS_NULL
		wmfRecord(records, largest, 0x012D, shorts(0)); // META_SELECTOBJECT the brush
		wmfRecord(records, largest, 0x012D, shorts(1)); // META_SELECTOBJECT the pen
		byte[] picture = dib24(0xFF0000, 0x00FF00), strip = dib24(0x0000FF, 0x0000FF);
		wmfRecord(records, largest, 0x0F43, stretchDib(SRCCOPY, picture, 0, 0, 1000, 900));
		for (int i = 0; i < pairs; i++) {
			int x = 20 + (i % 8) * 120, y = 20 + (i / 8) * 150;
			wmfRecord(records, largest, 0x0F43, stretchDib(SRCINVERT, picture, 0, 0, 1000, 900));
			wmfRecord(records, largest, 0x0F43, stretchDib(SRCINVERT, strip, 0, 900, 1000, 10));
			wmfRecord(records, largest, 0x0324, shorts(3, x, y, x + 100, y + 20, x + 40, y + 120)); // META_POLYGON, a triangle
			wmfRecord(records, largest, 0x0F43, stretchDib(SRCINVERT, picture, 0, 0, 1000, 900));
			wmfRecord(records, largest, 0x0F43, stretchDib(SRCINVERT, strip, 0, 900, 1000, 10));
		}
		// the icon: 8 by 8, its mask's left half black, its bitmap's right half black
		ByteBuffer mask = ByteBuffer.allocate(40 + 8 + 8 * 4).order(ByteOrder.LITTLE_ENDIAN);
		mask.putInt(40).putInt(8).putInt(8).putShort((short) 1).putShort((short) 1).putInt(0).putInt(8 * 4).putInt(0).putInt(0).putInt(2)
				.putInt(0).putInt(0x00000000).putInt(0x00FFFFFF);
		for (int y = 0; y < 8; y++) mask.putInt(0x0000000F);
		wmfRecord(records, largest, 0x0F43, stretchDib(SRCAND, mask.array(), 900, 920, 80, 80));
		wmfRecord(records, largest, 0x0F43, stretchDib(SRCINVERT, dib24(0xFF00FF, 0x000000), 900, 920, 80, 80));
		// the control: the same mask, and a picture black where the mask is white, with SRCPAINT
		wmfRecord(records, largest, 0x0F43, stretchDib(SRCAND, mask.array(), 800, 920, 80, 80));
		wmfRecord(records, largest, 0x0F43, stretchDib(0x00EE0086, dib24(0x00FFFF, 0x000000), 800, 920, 80, 80));

		byte[] r = records.toByteArray();
		ByteBuffer b = ByteBuffer.allocate(22 + 18 + r.length + 6).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(0x9AC6CDD7).putShort((short) 0).putShort((short) 0).putShort((short) 0).putShort((short) 1000).putShort((short) 1000)
				.putShort((short) 1000).putInt(0).putShort((short) 0); // placeable header
		b.putShort((short) 1).putShort((short) 9).putShort((short) 0x300).putInt((18 + r.length + 6) / 2).putShort((short) 2)
				.putInt(largest[0]).putShort((short) 0); // header
		b.put(r);
		b.putInt(3).putShort((short) 0); // META_EOF
		return b.array();
	}

	private static byte[] shorts(int... words) {
		ByteBuffer b = ByteBuffer.allocate(2 * words.length).order(ByteOrder.LITTLE_ENDIAN);
		for (int v : words) b.putShort((short) v);
		return b.array();
	}

	private static void wmfRecord(ByteArrayOutputStream records, int[] largest, int function, byte[] parameters) {
		int words = 3 + parameters.length / 2;
		largest[0] = Math.max(largest[0], words);
		ByteBuffer b = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(words).putShort((short) function);
		records.write(b.array(), 0, 6);
		records.write(parameters, 0, parameters.length);
	}

	/** META_STRETCHDIB's parameters: the whole of an 8 by 8 bitmap to the rectangle */
	private static byte[] stretchDib(int rop, byte[] dib, int x, int y, int w, int h) {
		ByteBuffer b = ByteBuffer.allocate(22 + dib.length).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(rop).putShort((short) 0);
		b.putShort((short) 8).putShort((short) 8).putShort((short) 0).putShort((short) 0);
		b.putShort((short) h).putShort((short) w).putShort((short) y).putShort((short) x);
		b.put(dib);
		return b.array();
	}

	/** A bitmap of 8 by 8 at 24 bits a pixel, its left half one colour and its right half the other */
	private static byte[] dib24(int left, int right) {
		ByteBuffer b = ByteBuffer.allocate(40 + 8 * 8 * 3).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(40).putInt(8).putInt(8).putShort((short) 1).putShort((short) 24).putInt(0).putInt(8 * 8 * 3).putInt(0).putInt(0).putInt(0)
				.putInt(0);
		for (int y = 0; y < 8; y++) {
			for (int x = 0; x < 8; x++) {
				int c = x < 4 ? left : right;
				b.put((byte) c).put((byte) (c >> 8)).put((byte) (c >> 16));
			}
		}
		return b.array();
	}

	/** The font-size of the nearest element holding a text, from the text's parent up */
	private static String inlineSize(Document fo, String text) {
		NodeList inlines = fo.getElementsByTagNameNS(FO, "inline");
		for (int i = 0; i < inlines.getLength(); i++) {
			Element e = (Element) inlines.item(i);
			if (e.getTextContent().trim().equals(text)) {
				for (Node n = e; n instanceof Element; n = n.getParentNode()) {
					String fs = ((Element) n).getAttribute("font-size");
					if (!fs.isEmpty()) return fs;
				}
			}
		}
		return null;
	}

	/** The visitor route's FO under strict, its report complete */
	private static Document strictFo(WordprocessingMLPackage p) throws Exception {
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(p);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		settings.setErrorHandling(org.docx4j.convert.out.ErrorHandling.STRICT);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		assertTrue(settings.getReport().toString(), settings.getReport().isComplete());
		DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		return dbf.newDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	private static byte[] replaceInEntry(byte[] docx, String entry, String from, String to) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(docx)); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (ZipEntry e; (e = in.getNextEntry()) != null;) {
				zip.putNextEntry(new ZipEntry(e.getName()));
				if (e.getName().equals(entry)) {
					String xml = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
					assertTrue(from, xml.contains(from));
					zip.write(xml.replace(from, to).getBytes(java.nio.charset.StandardCharsets.UTF_8));
				} else {
					in.transferTo(zip);
				}
				zip.closeEntry();
			}
		}
		return out.toByteArray();
	}

	private static final String TXBX_CONTENT = "<w:txbxContent><w:sdt><w:sdtPr><w:id w:val=\"7\"/></w:sdtPr><w:sdtContent>"
			+ "<w:bookmarkStart w:id=\"3\" w:name=\"InTheBox\"/><w:p><w:r><w:t>IN THE BOX</w:t></w:r></w:p><w:bookmarkEnd w:id=\"3\"/>"
			+ "</w:sdtContent></w:sdt></w:txbxContent>";

	private static void assertAnchorIsABlock(Document fo) {
		Element anchor = anchor(fo, "InTheBox");
		assertEquals("block", anchor.getLocalName());
		assertTrue(text(fo).contains("IN THE BOX"));
	}

	/** The bookmark moved into the box's paragraph by BookmarkMover: an fo:inline in that paragraph's fo:block */
	private static void assertAnchorIsInItsParagraph(Document fo) {
		Element anchor = anchor(fo, "InTheBox");
		assertEquals("inline", anchor.getLocalName());
		assertEquals("block", anchor.getParentNode().getLocalName());
		assertTrue(anchor.getParentNode().getTextContent().contains("IN THE BOX"));
	}

	/** The one FO element with this id */
	private static Element anchor(Document fo, String id) {
		Element anchor = null;
		NodeList all = fo.getElementsByTagNameNS(FO, "*");
		for (int i = 0; i < all.getLength(); i++) {
			if (id.equals(((Element) all.item(i)).getAttribute("id"))) {
				assertEquals("the id " + id + " twice", null, anchor);
				anchor = (Element) all.item(i);
			}
		}
		assertNotNull("the bookmark's anchor " + id, anchor);
		return anchor;
	}

	// ------------------------------------------------------------------ fixtures

	private static WordprocessingMLPackage floatingTable(boolean withFootnote) throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		FootnotesPart notes = new FootnotesPart();
		mdp.addTargetPart(notes);
		notes.setJaxbElement((org.docx4j.wml.CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes " + NS + ">"
				+ "<w:footnote w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r></w:p></w:footnote>"
				+ "<w:footnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>"
				+ "<w:footnote w:id=\"1\"><w:p><w:r><w:footnoteRef/></w:r><w:r><w:t xml:space=\"preserve\"> THE FOOTNOTE.</w:t></w:r></w:p></w:footnote>"
				+ "</w:footnotes>")));
		para(mdp, "BEFORE the table.");
		String ref = withFootnote
				? "<w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:footnoteReference w:id=\"1\"/></w:r>" : "";
		String inner = "<w:tbl><w:tblPr><w:tblW w:w=\"2000\" w:type=\"dxa\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"2000\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>INNER</w:t></w:r>" + ref
				+ "</w:p></w:tc></w:tr></w:tbl>";
		mdp.getContent().add(el("<w:tbl><w:tblPr><w:tblpPr w:leftFromText=\"180\" w:rightFromText=\"180\" w:vertAnchor=\"text\" w:tblpY=\"1\"/>"
				+ "<w:tblW w:w=\"2500\" w:type=\"dxa\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"2500\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"2500\" w:type=\"dxa\"/></w:tcPr>" + inner + "<w:p/></w:tc></w:tr></w:tbl>"));
		para(mdp, "ANCHOR paragraph, beside which the table floats, long enough to run beside it on more than one line.");
		para(mdp, "AFTER the table.");
		return p;
	}

	private static WordprocessingMLPackage textBox(String paragraphWithBox) throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		para(mdp, "BEFORE the box.");
		mdp.getContent().add(el(paragraphWithBox));
		para(mdp, "AFTER the box.");
		return p;
	}

	private static String tc(String tcPr, String text) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/>" + tcPr + "</w:tcPr>"
				+ (text == null ? "<w:p/>" : "<w:p><w:r><w:t>" + text + "</w:t></w:r></w:p>") + "</w:tc>";
	}

	private static Object el(String xml) throws Exception {
		return XmlUtils.unmarshalString(xml.replaceFirst("<(w:[a-zA-Z]+)", "<$1 " + NS));
	}

	private static void para(MainDocumentPart mdp, String text) {
		mdp.getContent().add(mdp.createParagraphOfText(text));
	}

	private static byte[] save(WordprocessingMLPackage p) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		p.save(out);
		return out.toByteArray();
	}

	private static byte[] withoutEntries(byte[] docx, String prefix) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(docx)); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (ZipEntry e; (e = in.getNextEntry()) != null;) {
				if (e.getName().startsWith(prefix)) continue;
				zip.putNextEntry(new ZipEntry(e.getName()));
				in.transferTo(zip);
				zip.closeEntry();
			}
		}
		return out.toByteArray();
	}

	// ------------------------------------------------------------------ conversion

	/** The visitor route's FO (Docx4J.toFO with the internal FO mime) */
	private static Document fo(WordprocessingMLPackage p) throws Exception {
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(p);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		return dbf.newDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	/** The visitor route's FO with the BookmarkMover preprocess switched off (PP_COMMON_MOVE_BOOKMARKS): a bookmark
	 *  among blocks reaches the FO writer where it was */
	private static Document foWithoutBookmarkMover(WordprocessingMLPackage p) throws Exception {
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(p);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		settings.getFeatures().remove(org.docx4j.convert.out.ConversionFeatures.PP_COMMON_MOVE_BOOKMARKS);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		dbf.setNamespaceAware(true);
		return dbf.newDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	/** Docx4J.toPDF gives a PDF: until 17.3.7 each of these threw, and there was none */
	private static void assertPdf(WordprocessingMLPackage p) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toPDF(p, out);
		byte[] pdf = out.toByteArray();
		assertTrue("a PDF, " + pdf.length + " bytes", pdf.length > 4 && pdf[0] == '%' && pdf[1] == 'P' && pdf[2] == 'D' && pdf[3] == 'F');
	}

	private static Element cellHolding(Document fo, String text) {
		NodeList cells = fo.getElementsByTagNameNS(FO, "table-cell");
		for (int i = 0; i < cells.getLength(); i++) {
			if (cells.item(i).getTextContent().contains(text)) return (Element) cells.item(i);
		}
		return null;
	}

	private static String text(Document fo) {
		return fo.getDocumentElement().getTextContent();
	}
}
