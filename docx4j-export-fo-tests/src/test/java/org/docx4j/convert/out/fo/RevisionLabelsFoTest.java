/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.model.text.TextView;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart;
import org.docx4j.wml.Document;
import org.docx4j.wml.Ftr;
import org.docx4j.wml.Numbering;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Tracked changes drawn by author, as Word draws them where they meet a number (17.3.9; read from the neurotic bench's
 * Word for Mac PDFs, 2026-12-16):
 * <ul>
 * <li>a numbered paragraph whose mark is inserted has its number in the author's ink, underlined (617c1284c9's inserted
 * list), and one whose mark is deleted has it struck through (048870ce18's bullets), the ink over any colour the
 * numbering level states; with the changes accepted the number is as before;</li>
 * <li>a {@code PAGE} field inside an insertion is drawn in its own look, black and not underlined, the text around it
 * in the ink (5569dce1b1's footer "Page - 1 -"); and (probe pagecount-in-revision, 2026-12-17, Word for Mac and
 * Windows alike) a {@code NUMPAGES} so, and in a header or footer a deleted one live, struck through in its own
 * colour, where a deleted one in the body is its stored result drawn as deleted text.</li>
 * </ul>
 */
public class RevisionLabelsFoTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final int[] ROUTES = { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL };
	private static final String REV = " w:id=\"1\" w:author=\"Rev One\" w:date=\"2026-12-14T00:00:00Z\"";

	/** num 1: a decimal list whose level states its own colour, 7030A0; num 2: one whose level states none */
	private static final String NUMBERING = "<w:numbering " + NS + ">"
			+ "<w:abstractNum w:abstractNumId=\"1\"><w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>"
			+ "<w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/><w:pPr><w:ind w:left=\"720\" w:hanging=\"360\"/></w:pPr>"
			+ "<w:rPr><w:color w:val=\"7030A0\"/></w:rPr></w:lvl></w:abstractNum>"
			+ "<w:abstractNum w:abstractNumId=\"2\"><w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>"
			+ "<w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/><w:pPr><w:ind w:left=\"720\" w:hanging=\"360\"/></w:pPr>"
			+ "</w:lvl></w:abstractNum>"
			+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"1\"/></w:num><w:num w:numId=\"2\"><w:abstractNumId w:val=\"2\"/></w:num>"
			+ "</w:numbering>";

	private static String numbered(int numId, String markRevision, String runs) {
		return "<w:p><w:pPr><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"" + numId + "\"/></w:numPr><w:rPr><w:"
				+ markRevision + REV + "/></w:rPr></w:pPr>" + runs + "</w:p>";
	}

	private static final String INSERTED_RUN = "<w:ins" + REV + "><w:r><w:t>Alpha</w:t></w:r></w:ins>";
	private static final String DELETED_RUN = "<w:del" + REV + "><w:r><w:delText>Alpha</w:delText></w:r></w:del>";

	private static org.w3c.dom.Document fo(String body, String footer, TextView view, int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		NumberingDefinitionsPart ndp = new NumberingDefinitionsPart();
		ndp.setJaxbElement((Numbering) XmlUtils.unmarshalString(NUMBERING));
		pkg.getMainDocumentPart().addTargetPart(ndp);
		String refs = "";
		if (footer != null) {
			FooterPart fp = new FooterPart(new PartName("/word/footer1.xml"));
			fp.setPackage(pkg);
			fp.setJaxbElement((Ftr) XmlUtils.unmarshalString("<w:ftr " + NS + ">" + footer + "</w:ftr>",
					org.docx4j.jaxb.Context.jc, Ftr.class));
			refs = "<w:footerReference w:type=\"default\" r:id=\"" + pkg.getMainDocumentPart().addTargetPart(fp).getId() + "\"/>";
		}
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>"
				+ body + "<w:sectPr>" + refs + "<w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1440\" w:right=\"1440\""
				+ " w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\"/></w:sectPr></w:body></w:document>"));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setRevisionColour("byAuthor");
		if (view != null) settings.setView(view);
		settings.setOpcPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	/** The innermost FO element whose whole text is {@code text} */
	private static Element holding(org.w3c.dom.Document doc, String text) {
		Element found = null;
		NodeList all = doc.getElementsByTagNameNS(FO, "*");
		for (int i = 0; i < all.getLength(); i++) {
			Element e = (Element) all.item(i);
			if (text.equals(e.getTextContent().trim())) found = e; // document order: a descendant comes later
		}
		return found;
	}

	/** The innermost FO element whose text starts with {@code text} (a field's text may end in a zero-width space) */
	private static Element containing(org.w3c.dom.Document doc, String text) {
		Element found = null;
		NodeList all = doc.getElementsByTagNameNS(FO, "*");
		for (int i = 0; i < all.getLength(); i++) {
			Element e = (Element) all.item(i);
			if (e.getTextContent().trim().startsWith(text)) found = e;
		}
		return found;
	}

	/** The attribute as the element has it or inherits it from its nearest FO ancestor which states it ("inherit"
	 *  taking the ancestor's); "" if none */
	private static String nearest(Element e, String attribute) {
		for (Node n = e; n instanceof Element; n = n.getParentNode()) {
			if (((Element) n).hasAttribute(attribute) && !"inherit".equals(((Element) n).getAttribute(attribute))) {
				return ((Element) n).getAttribute(attribute);
			}
		}
		return "";
	}

	private static String route(int flags) {
		return flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT" : "visitor";
	}

	/** A deleted paragraph has its number in the original, the one after it its accepted number (17.3.10; Word, round delcount-w1). */
	@Test
	public void aDeletedMarksParagraphDoesNotCount() throws Exception {
		String plain = "<w:p><w:pPr><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr></w:pPr><w:r><w:t>";
		String body = plain + "First</w:t></w:r></w:p>" + numbered(1, "del", DELETED_RUN) + plain + "Second</w:t></w:r></w:p>";
		String cell = "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid><w:tr><w:tc>" + body + "</w:tc></w:tr></w:tbl><w:p/>";
		for (int flags : ROUTES) {
			for (String b : new String[] { body, cell }) {
				String text = fo(b, null, null, flags).getDocumentElement().getTextContent().replaceAll("\\s+", "");
				assertTrue(route(flags) + " " + text, text.contains("1.First2.Alpha2.Second"));
				text = fo(b, null, TextView.ORIGINAL, flags).getDocumentElement().getTextContent().replaceAll("\\s+", "");
				assertTrue(route(flags) + " " + text, text.contains("1.First2.Alpha3.Second"));
			}
		}
	}

	@Test
	public void anInsertedMarksNumberIsInItsAuthorsInkAndUnderlined() throws Exception {
		for (int flags : ROUTES) {
			for (int numId : new int[] { 1, 2 }) {
				Element label = holding(fo(numbered(numId, "ins", INSERTED_RUN), null, null, flags), "1.");
				String what = route(flags) + " num " + numId;
				assertNotNull(what, label);
				assertEquals(what, "#D13438", nearest(label, "color").toUpperCase());
				assertTrue(what, nearest(label, "text-decoration").contains("underline"));
			}
		}
	}

	@Test
	public void aDeletedMarksNumberIsStruckThrough() throws Exception {
		for (int flags : ROUTES) {
			for (int numId : new int[] { 1, 2 }) {
				Element label = holding(fo(numbered(numId, "del", DELETED_RUN), null, null, flags), "1.");
				String what = route(flags) + " num " + numId;
				assertNotNull(what, label);
				assertEquals(what, "#D13438", nearest(label, "color").toUpperCase());
				assertTrue(what, nearest(label, "text-decoration").contains("line-through"));
			}
		}
	}

	@Test
	public void acceptedTheNumberIsAsTheLevelHasIt() throws Exception {
		for (int flags : ROUTES) {
			Element label = holding(fo(numbered(1, "ins", INSERTED_RUN), null, TextView.ACCEPTED, flags), "1.");
			assertNotNull(route(flags), label);
			assertEquals(route(flags), "#7030A0", nearest(label, "color").toUpperCase());
			assertFalse(route(flags), nearest(label, "text-decoration").contains("underline"));
		}
	}

	@Test
	public void anInsertedPageFieldsNumberKeepsItsOwnLook() throws Exception {
		String footer = "<w:p><w:ins" + REV + "><w:r><w:t xml:space=\"preserve\">Page - </w:t></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> PAGE </w:instrText></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:rPr><w:noProof/></w:rPr><w:t>1</w:t></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r><w:r><w:t xml:space=\"preserve\"> -</w:t></w:r></w:ins></w:p>";
		for (int flags : ROUTES) {
			org.w3c.dom.Document doc = fo("<w:p><w:r><w:t>body</w:t></w:r></w:p>", footer, null, flags);
			NodeList numbers = doc.getElementsByTagNameNS(FO, "page-number");
			assertEquals(route(flags), 1, numbers.getLength());
			Element number = (Element) numbers.item(0);
			assertEquals(route(flags), "black", nearest(number, "color"));
			assertEquals(route(flags), "none", nearest(number, "text-decoration"));
			Element page = containing(doc, "Page -");
			assertNotNull(route(flags), page);
			assertEquals(route(flags), "#D13438", nearest(page, "color").toUpperCase());
		}
	}

	private static String complex(String instr, String result, boolean deleted) {
		String it = deleted ? "w:delInstrText" : "w:instrText", t = deleted ? "w:delText" : "w:t";
		return "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><" + it + " xml:space=\"preserve\"> " + instr + " </" + it
				+ "></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><" + t + ">" + result + "</" + t
				+ "></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
	}

	/** A page count as written: fo:page-number-citation-last, or the two-pass conversion's placeholder */
	private static java.util.List<Element> pageCounts(org.w3c.dom.Document doc) {
		java.util.List<Element> out = new java.util.ArrayList<Element>();
		NodeList all = doc.getElementsByTagNameNS(FO, "*");
		for (int i = 0; i < all.getLength(); i++) {
			Element e = (Element) all.item(i);
			if ("page-number-citation-last".equals(e.getLocalName())) out.add(e);
			else if (e.getFirstChild() instanceof org.w3c.dom.Text
					&& e.getFirstChild().getNodeValue().startsWith("${field_numpages")) out.add(e);
		}
		return out;
	}

	/**
	 * In a header or footer a PAGE or NUMPAGES field in a revision is the live number, in its own colour: inserted,
	 * not underlined; deleted, struck through (probe pagecount-in-revision, Word for Mac and Windows alike: "Page 1 of
	 * 5" deleted, the 1 and the 5 black and struck in black, "Page" and "of" in the ink).  In the body a deleted PAGE
	 * is its stored result, drawn as deleted text.
	 */
	@Test
	public void pageAndPageCountInARevisionAreLiveInTheirOwnLook() throws Exception {
		String footer = "<w:p><w:ins" + REV + "><w:r><w:t xml:space=\"preserve\">Page </w:t></w:r>" + complex("PAGE", "1", false)
				+ "<w:r><w:t xml:space=\"preserve\"> of </w:t></w:r>" + complex("NUMPAGES", "88", false) + "</w:ins></w:p>"
				+ "<w:p><w:del" + REV + "><w:r><w:delText xml:space=\"preserve\">Was </w:delText></w:r>" + complex("PAGE", "77", true)
				+ "<w:r><w:delText xml:space=\"preserve\"> of </w:delText></w:r>" + complex("NUMPAGES", "88", true) + "</w:del></w:p>";
		String body = "<w:p><w:r><w:t xml:space=\"preserve\">body </w:t></w:r><w:del" + REV + ">" + complex("PAGE", "66", true)
				+ "</w:del></w:p>";
		for (int flags : ROUTES) {
			org.w3c.dom.Document doc = fo(body, footer, null, flags);
			String what = route(flags);
			NodeList numbers = doc.getElementsByTagNameNS(FO, "page-number");
			assertEquals(what + ": the footer's two, live; not the body's", 2, numbers.getLength());
			java.util.List<Element> counts = pageCounts(doc);
			assertEquals(what + ": both counts live", 2, counts.size());
			Element[][] pairs = { { (Element) numbers.item(0), counts.get(0) }, { (Element) numbers.item(1), counts.get(1) } };
			for (int i = 0; i < 2; i++) {
				for (Element e : pairs[i]) {
					assertEquals(what + " " + i, "black", nearest(e, "color"));
					String d = nearest(e, "text-decoration");
					assertFalse(what + " " + i + ": " + d, d.replace("no-underline", "").contains("underline"));
					assertEquals(what + " " + i + ": " + d, i == 1, d.contains("line-through"));
				}
			}
			Element was = containing(doc, "Was");
			assertNotNull(what, was);
			assertEquals(what, "#D13438", nearest(was, "color").toUpperCase());
			Element stored = holding(doc, "66");
			assertNotNull(what + ": the body's deleted PAGE prints its stored 66", stored);
			assertEquals(what, "#D13438", nearest(stored, "color").toUpperCase());
			assertTrue(what, nearest(stored, "text-decoration").contains("line-through"));
		}
	}
}
