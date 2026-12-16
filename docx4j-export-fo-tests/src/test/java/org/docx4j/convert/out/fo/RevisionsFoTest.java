/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 *
 *  docx4j is licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.RendererHints;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.Document;
import org.docx4j.wml.Ftr;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * What a revision holds is read as its paragraph's content where the tracked changes are drawn (17.3.9,
 * {@code RevisionsAsRuns}): a field inside {@code w:ins} or {@code w:del}, or lying across several, is the live
 * field it is outside one; a page break there breaks the page; a line break there is the one block it is in a
 * plain run; a tab there is laid out as the tab it is.  The inputs are the constructions of the fidelity probes
 * markup-field-in-revision, markup-break-in-revision and markup-tab-leaf.  Both pathways.
 */
public class RevisionsFoTest {

	private static final String NS = "xmlns:w=\"" + Namespaces.NS_WORD12 + "\" xmlns:r=\""
			+ Namespaces.RELATIONSHIPS_OFFICEDOC + "\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";

	private static int revisionId = 900;

	private static String rev() {
		return " w:id=\"" + (revisionId++) + "\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\"";
	}

	private static String ins(String runs) {
		return "<w:ins" + rev() + ">" + runs + "</w:ins>";
	}

	private static String del(String runs) {
		return "<w:del" + rev() + ">" + runs + "</w:del>";
	}

	private static String r(String text) {
		return "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static String rDel(String text) {
		return "<w:r><w:delText xml:space=\"preserve\">" + text + "</w:delText></w:r>";
	}

	private static String p(String content) {
		return "<w:p>" + content + "</w:p>";
	}

	private static String fieldBegin(String instr, boolean deleted) {
		String it = deleted ? "w:delInstrText" : "w:instrText";
		return "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><" + it + " xml:space=\"preserve\"> " + instr
				+ " </" + it + "></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>";
	}

	private static final String FIELD_END = "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";

	/** A complex field's runs; deleted, its instruction is w:delInstrText and its result w:delText */
	private static String field(String instr, String stored, boolean deleted) {
		return fieldBegin(instr, deleted) + (deleted ? rDel(stored) : r(stored)) + FIELD_END;
	}

	private static org.w3c.dom.Document fo(String body, String footer, int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		String refs = "";
		if (footer != null) {
			FooterPart fp = new FooterPart(new PartName("/word/footer1.xml"));
			fp.setPackage(pkg);
			fp.setJaxbElement((Ftr) XmlUtils.unmarshalString("<w:ftr " + NS + ">" + footer + "</w:ftr>", Context.jc, Ftr.class));
			refs = "<w:footerReference w:type=\"default\" r:id=\"" + pkg.getMainDocumentPart().addTargetPart(fp).getId() + "\"/>";
		}
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>"
				+ body + "<w:sectPr>" + refs + "<w:pgSz w:w=\"12240\" w:h=\"15840\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\"/>"
				+ "</w:sectPr></w:body></w:document>"));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setWmlPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(settings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
	}

	// ------------------------------------------------------------------ reading the FO

	/** The innermost block holding this text */
	private static Element blockWith(org.w3c.dom.Document fo, String text) {
		NodeList blocks = fo.getElementsByTagNameNS(FO, "block");
		Element found = null;
		for (int i = 0; i < blocks.getLength(); i++) {
			Element b = (Element) blocks.item(i);
			if (b.getTextContent().contains(text)) found = b; // document order: the last is the innermost
		}
		assertNotNull("a block holding \"" + text + "\"", found);
		return found;
	}

	private static List<Element> descendants(Element e, String name) {
		List<Element> out = new ArrayList<Element>();
		NodeList list = e.getElementsByTagNameNS(FO, name);
		for (int i = 0; i < list.getLength(); i++) out.add((Element) list.item(i));
		return out;
	}

	/** The value of an inherited property at this node: its own, else its nearest ancestor's */
	private static String inherited(Node n, String attribute) {
		for (Node c = n; c instanceof Element; c = c.getParentNode()) {
			if (((Element) c).hasAttribute(attribute)) return ((Element) c).getAttribute(attribute);
		}
		return "";
	}

	/** Every text-decoration from this node up to its block (a decoration is drawn through its descendants) */
	private static String decorations(Node n) {
		StringBuilder sb = new StringBuilder();
		for (Node c = n; c instanceof Element && !"block".equals(c.getLocalName()); c = c.getParentNode()) {
			sb.append(((Element) c).getAttribute("text-decoration")).append(' ');
		}
		return sb.toString();
	}

	private static int inlinesAbove(Node n) {
		int count = 0;
		for (Node c = n.getParentNode(); c instanceof Element && !"block".equals(c.getLocalName()); c = c.getParentNode()) {
			if ("inline".equals(c.getLocalName())) count++;
		}
		return count;
	}

	private static boolean isBlue(String color) {
		return "blue".equalsIgnoreCase(color) || "#0000FF".equalsIgnoreCase(color);
	}

	private static boolean isRed(String color) {
		return "red".equalsIgnoreCase(color) || "#FF0000".equalsIgnoreCase(color);
	}

	// ------------------------------------------------------------------ fields

	private void fieldsInRevisions(int flags) throws Exception {
		// what this renderer advertises, whatever a test before this one left: several of this module's tests empty the
		// hints after they run, and with none the conversion asks for no change bars, so the revisions are drawn with
		// no options and the numbers below took their revision's ink in a full run (passing alone)
		RendererHints.set(FopCapabilities.get().getCapabilities());
		boolean bars = FopCapabilities.has(FopCapabilities.Capability.ANCHOR_POSITIONS)
				&& FopCapabilities.has(FopCapabilities.Capability.PAGE_OVERLAYS);
		String footer = p(r("a plain: ") + field("PAGE", "99", false))
				+ p(r("b ins: ") + ins(field("PAGE", "99", false)))
				+ p(r("c del: ") + del(field("PAGE", "99", true)))
				+ p(r("d result ins: ") + fieldBegin("PAGE", false) + ins(r("99")) + FIELD_END)
				+ p(r("e begin ins: ") + ins(fieldBegin("PAGE", false)) + r("99") + FIELD_END)
				// a compare's contents entry: the begin and code in one insertion, the rest in the next
				+ p(r("g two ins: ") + ins("<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> PAGE </w:instrText></w:r>")
						+ "<w:r/>" + ins("<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + r("99") + FIELD_END));
		org.w3c.dom.Document fo = fo(p(r("body")), footer, flags);

		for (String label : new String[] { "a plain:", "b ins:", "c del:", "d result ins:", "e begin ins:", "g two ins:" }) {
			Element block = blockWith(fo, label);
			assertEquals(label + " the live page number", 1, descendants(block, "page-number").size());
			assertFalse(label + " not its stored result: " + block.getTextContent(), block.getTextContent().contains("99"));
		}
		// drawn in its own look, as Word draws a page number in a revision (probe pagecount-in-revision, Word for Mac
		// and Windows): an inserted field's number black, not underlined; a deleted one's black and struck (17.3.9: with
		// the change bars, which a renderer that draws them has by default; the fixed colours with no bars mark it as
		// its revision, blue and underlined, red and struck)
		if (!bars) return;   // a renderer without the bars (Apache FOP): no options, the revision's look
		Element inserted = descendants(blockWith(fo, "b ins:"), "page-number").get(0);
		assertEquals("black", inherited(inserted, "color"));
		assertFalse(decorations(inserted), decorations(inserted).replace("no-underline", "").contains("underline"));
		Element deleted = descendants(blockWith(fo, "c del:"), "page-number").get(0);
		assertEquals("black", inherited(deleted, "color"));
		assertTrue(decorations(deleted), decorations(deleted).contains("line-through"));
		Element plain = descendants(blockWith(fo, "a plain:"), "page-number").get(0);
		assertFalse(decorations(plain), decorations(plain).contains("underline") || decorations(plain).contains("line-through"));
	}

	@Test
	public void fieldsInRevisionsVisitor() throws Exception {
		fieldsInRevisions(Docx4J.FLAG_NONE);
	}

	@Test
	public void fieldsInRevisionsXslt() throws Exception {
		fieldsInRevisions(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	private void pagerefInRevisions(int flags) throws Exception {
		String body = p(r("p1 plain: ") + field("PAGEREF target3 \\h", "99", false))
				+ p(r("p2 ins: ") + ins(field("PAGEREF target3 \\h", "99", false)))
				+ p(r("p3 del: ") + del(field("PAGEREF target3 \\h", "99", true)))
				+ p("<w:bookmarkStart w:id=\"1\" w:name=\"target3\"/>" + r("The bookmark is here.") + "<w:bookmarkEnd w:id=\"1\"/>");
		org.w3c.dom.Document fo = fo(body, null, flags);
		for (String label : new String[] { "p1 plain:", "p2 ins:" }) {
			Element block = blockWith(fo, label);
			assertEquals(label + " the bookmark's page", 1, descendants(block, "page-number-citation").size());
			assertFalse(label + " not its stored result: " + block.getTextContent(), block.getTextContent().contains("99"));
		}
		// a deleted PAGEREF is not refreshed, though a deleted PAGE is: Word prints its stored 99 (measured, the
		// probe's golden: 3, 3 and 99)
		Element deleted = blockWith(fo, "p3 del:");
		assertEquals(0, descendants(deleted, "page-number-citation").size());
		assertEquals("p3 del: 99", deleted.getTextContent().replace("​", "").trim());
	}

	@Test
	public void pagerefInRevisionsVisitor() throws Exception {
		pagerefInRevisions(Docx4J.FLAG_NONE);
	}

	@Test
	public void pagerefInRevisionsXslt() throws Exception {
		pagerefInRevisions(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** A stored result part inserted and part deleted (a compare's footer) keeps both runs, each with its mark */
	private void storedResultPartDeleted(int flags) throws Exception {
		String body = p(r("No. ") + fieldBegin("DOCPROPERTY CompilationNumber", false) + ins(r("7")) + del(rDel("24")) + FIELD_END);
		Element block = blockWith(fo(body, null, flags), "No. ");
		assertEquals("No. 724", block.getTextContent().replace("​", "").trim());
		boolean live = false, struck = false;
		for (Element inline : descendants(block, "inline")) {
			String text = inline.getTextContent();
			if ("7".equals(text) && !decorations(inline).contains("line-through")) live = true;
			if ("24".equals(text) && decorations(inline).contains("line-through")) struck = true;
		}
		assertTrue("the inserted part is not struck", live);
		assertTrue("the deleted part is", struck);
	}

	@Test
	public void storedResultPartDeletedVisitor() throws Exception {
		storedResultPartDeleted(Docx4J.FLAG_NONE);
	}

	@Test
	public void storedResultPartDeletedXslt() throws Exception {
		storedResultPartDeleted(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	// ------------------------------------------------------------------ breaks

	private static final String PAGE_BREAK = "<w:r><w:br w:type=\"page\"/></w:r>";
	private static final String LINE_BREAK = "<w:r><w:br/></w:r>";

	/** Whether the block, or a block around it up to the flow, starts a page */
	private static boolean startsPage(Element block) {
		for (Node c = block; c instanceof Element && !"flow".equals(c.getLocalName()); c = c.getParentNode()) {
			if ("page".equals(((Element) c).getAttribute("break-before"))) return true;
		}
		return false;
	}

	private void pageBreaksInRevisions(int flags) throws Exception {
		StringBuilder body = new StringBuilder();
		for (String k : new String[] { "plain", "ins", "del" }) {
			String pb = k.equals("plain") ? PAGE_BREAK : k.equals("ins") ? ins(PAGE_BREAK) : del(PAGE_BREAK);
			body.append(p(r("before alone " + k))).append(p(pb)).append(p(r("after alone " + k)));
			body.append(p(r("ends " + k + " text") + pb)).append(p(r("after end " + k)));
			body.append(p(pb + r("opens " + k + " text"))).append(p(r("after start " + k)));
		}
		org.w3c.dom.Document fo = fo(body.toString(), null, flags);
		for (String k : new String[] { "plain", "ins", "del" }) {
			// as the plain break's: the page starts at what follows the break
			assertTrue("the paragraph after a break alone in w:" + k, startsPage(blockWith(fo, "after alone " + k)));
			assertFalse(startsPage(blockWith(fo, "before alone " + k)));
			assertTrue("the paragraph after one ending w:" + k, startsPage(blockWith(fo, "after end " + k)));
			assertFalse("its text stays", startsPage(blockWith(fo, "ends " + k + " text")));
			assertTrue("the text after one opening w:" + k, startsPage(blockWith(fo, "opens " + k + " text")));
			assertFalse(startsPage(blockWith(fo, "after start " + k)));
		}
		// and no break left in an inline, where FOP ignores it
		NodeList blocks = fo.getElementsByTagNameNS(FO, "block");
		for (int i = 0; i < blocks.getLength(); i++) {
			Element b = (Element) blocks.item(i);
			if ("page".equals(b.getAttribute("break-before"))) {
				assertEquals("a page break inside an inline", 0, inlinesAbove(b));
			}
		}
	}

	@Test
	public void pageBreaksInRevisionsVisitor() throws Exception {
		pageBreaksInRevisions(Docx4J.FLAG_NONE);
	}

	@Test
	public void pageBreaksInRevisionsXslt() throws Exception {
		pageBreaksInRevisions(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** The paragraph's FO as its elements and text, without their attributes (a revision's colour and decoration) */
	private static String shape(Node n) {
		if (n instanceof org.w3c.dom.Text) return n.getNodeValue().replaceAll("L-(plain|ins|del)", "L");
		StringBuilder sb = new StringBuilder("<").append(n.getLocalName()).append('>');
		for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) sb.append(shape(c));
		return sb.append("</").append(n.getLocalName()).append('>').toString();
	}

	/** A line break in a revision is the FO a plain one is: no inline more around its block, which cost a line
	 *  (measured: a pitch of 28.97pt against Word's 17.07pt, and 25.6pt against 15.44pt) */
	private void lineBreaksInRevisions(int flags) throws Exception {
		StringBuilder body = new StringBuilder();
		for (String k : new String[] { "plain", "ins", "del" }) {
			String br = k.equals("plain") ? LINE_BREAK : k.equals("ins") ? ins(LINE_BREAK) : del(LINE_BREAK);
			body.append(p(r("L-" + k + " first line") + br + r("L-" + k + " second line")));
		}
		org.w3c.dom.Document fo = fo(body.toString(), null, flags);
		String plain = shape(blockWith(fo, "L-plain first line"));
		assertEquals("in w:ins", plain, shape(blockWith(fo, "L-ins first line")));
		assertEquals("in w:del", plain, shape(blockWith(fo, "L-del first line")));
	}

	@Test
	public void lineBreaksInRevisionsVisitor() throws Exception {
		lineBreaksInRevisions(Docx4J.FLAG_NONE);
	}

	@Test
	public void lineBreaksInRevisionsXslt() throws Exception {
		lineBreaksInRevisions(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	// ------------------------------------------------------------------ tabs

	/** A contents entry as the compares hold it: one right dot-leader stop, and a hanging indent whose implicit
	 *  stop the number's tab reaches */
	private static final String CONTENTS_PPR = "<w:pPr><w:tabs><w:tab w:val=\"right\" w:leader=\"dot\" w:pos=\"8278\"/></w:tabs>"
			+ "<w:ind w:left=\"2098\" w:hanging=\"680\"/></w:pPr>";
	private static final String TAB = "<w:r><w:tab/></w:r>";

	/** The paragraph's leaders, each as its attributes without what marks a revision */
	private static List<String> leaders(Element block) {
		List<String> out = new ArrayList<String>();
		for (Element leader : descendants(block, "leader")) {
			StringBuilder sb = new StringBuilder();
			java.util.TreeMap<String, String> attributes = new java.util.TreeMap<String, String>();
			for (int i = 0; i < leader.getAttributes().getLength(); i++) {
				Node a = leader.getAttributes().item(i);
				if (a.getNodeName().startsWith("xmlns") || "color".equals(a.getNodeName())
						|| "text-decoration".equals(a.getNodeName())) continue;
				attributes.put(a.getNodeName(), a.getNodeValue());
			}
			out.add(sb.append(attributes).toString());
		}
		return out;
	}

	/** A contents line's tabs in a revision are the tabs they are outside one: the first to its stop, the second the leader */
	private void tabsInRevisions(int flags) throws Exception {
		WordLayoutOn.assume();
		String body = p(CONTENTS_PPR + r("1.0") + TAB + r("T0 title") + TAB + r("12"))
				+ p(CONTENTS_PPR + ins(r("1.1") + TAB + r("T1 title") + TAB + r("12")))
				+ p(CONTENTS_PPR + r("1.2") + ins(TAB) + r("T2 title") + TAB + r("12"))
				+ p(CONTENTS_PPR + r("1.3") + TAB + r("T3 title") + ins(TAB) + r("12"))
				+ p(CONTENTS_PPR + del(rDel("1.4") + TAB + rDel("T4 title") + TAB + rDel("12")))
				+ p(CONTENTS_PPR + del(rDel("1.5")) + TAB + r("T5 title") + TAB + r("12"))
				+ p(CONTENTS_PPR + "<w:moveTo" + rev() + ">" + r("1.6") + TAB + r("T6 title") + TAB + r("12") + "</w:moveTo>");
		org.w3c.dom.Document fo = fo(body, null, flags);
		List<String> plain = leaders(blockWith(fo, "T0 title"));
		assertEquals("two tabs: " + plain, 2, plain.size());
		assertFalse("the first tab is not the leader: " + plain, plain.get(0).equals(plain.get(1)));
		for (int i = 1; i <= 6; i++) {
			assertEquals("T" + i, plain, leaders(blockWith(fo, "T" + i + " title")));
		}
	}

	@Test
	public void tabsInRevisionsVisitor() throws Exception {
		tabsInRevisions(Docx4J.FLAG_NONE);
	}

	@Test
	public void tabsInRevisionsXslt() throws Exception {
		tabsInRevisions(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	// ------------------------------------------------------------------ the marks

	/** Inserted text is blue and underlined, deleted text red and struck through, moved text as it was */
	private void marks(int flags) throws Exception {
		String body = p(r("plain ") + ins(r("inserted")) + del(rDel("deleted")) + "<w:moveFrom" + rev() + ">"
				+ r("moved") + "</w:moveFrom>" + ins(del(rDel("both"))));
		Element block = blockWith(fo(body, null, flags), "plain ");
		assertEquals("plain inserteddeletedmovedboth", block.getTextContent().replace("​", "").trim());
		int seen = 0;
		for (Element inline : descendants(block, "inline")) {
			if (descendants(inline, "inline").size() > 0) continue; // the innermost, which holds the text
			String text = inline.getTextContent();
			String decoration = decorations(inline);
			String color = inherited(inline, "color");
			if ("inserted".equals(text)) {
				assertTrue(color, isBlue(color));
				assertTrue(decoration, decoration.contains("underline") && !decoration.contains("line-through"));
				seen++;
			} else if ("deleted".equals(text) || "both".equals(text)) {
				assertTrue(color, isRed(color));
				assertTrue(decoration, decoration.contains("line-through") && !decoration.contains("underline"));
				seen++;
			} else if ("moved".equals(text) || "plain ".equals(text)) {
				assertFalse(color, isBlue(color) || isRed(color));
				assertEquals("", decoration.trim());
				seen++;
			}
		}
		assertEquals(5, seen);
	}

	@Test
	public void marksVisitor() throws Exception {
		marks(Docx4J.FLAG_NONE);
	}

	@Test
	public void marksXslt() throws Exception {
		marks(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}
}
