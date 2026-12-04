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
package org.docx4j.diff;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.stream.StreamResult;

import org.docx4j.XmlUtils;
import org.docx4j.wml.Body;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

/**
 * CR-096: a newer body which ends in block-level mc:AlternateContent, each branch one paragraph: the body's last
 * paragraph is then the last of whichever branch a reader takes.  The shape is that of a pair of real documents
 * (the text here is invented): the older a one-word paragraph and an empty one; the newer a paragraph, a paragraph
 * with run-level mc:AlternateContent, a one-cell table with cell-level mc:AlternateContent, and two block-level
 * mc:AlternateContent ending the body, the last with two Choices and a Fallback.
 * <p>
 * Accepting and rejecting are read here as Word reads them, through one branch of each mc:AlternateContent at a
 * time: inserted text goes when rejecting and deleted text when accepting; a paragraph whose mark goes joins the
 * next; a row inserted or deleted goes whole.  A mark which goes with no paragraph after it to join is an error
 * (in Word it leaves an empty paragraph the document never had), and fails the comparison.
 */
public class LastMarkInAlternateContentTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	private static final String MC = "http://schemas.openxmlformats.org/markup-compatibility/2006";
	private static final String NS = "xmlns:w=\"" + W + "\" xmlns:mc=\"" + MC + "\""
			+ " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\" xmlns:w15=\"http://schemas.microsoft.com/office/word/2012/wordml\"";
	private static final String SECT = "<w:sectPr><w:pgSz w:w=\"12240\" w:h=\"15840\"/></w:sectPr>";

	private static String p(String text) {
		return "<w:p>" + (text.isEmpty() ? "" : "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>") + "</w:p>";
	}

	/** An mc:AlternateContent: each branch {Requires (null for the Fallback), content} */
	private static String alternate(String[]... branches) {
		StringBuilder s = new StringBuilder("<mc:AlternateContent>");
		for (String[] b : branches) {
			s.append(b[0] == null ? "<mc:Fallback>" + b[1] + "</mc:Fallback>" : "<mc:Choice Requires=\"" + b[0] + "\">" + b[1] + "</mc:Choice>");
		}
		return s.append("</mc:AlternateContent>").toString();
	}

	private static final String NEWER = p("Heading of the newer document")
			+ "<w:p><w:r><w:t xml:space=\"preserve\">A picture: </w:t></w:r><w:r>"
			+ alternate(new String[] { "w14", "<w:t>new shape</w:t>" }, new String[] { null, "<w:t>old shape</w:t>" }) + "</w:r></w:p>"
			+ "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"3000\"/></w:tblGrid><w:tr><w:tc>"
			+ "<w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr>"
			+ alternate(new String[] { "w14", p("Cell text, the newer form") }, new String[] { null, p("Cell text, the fallback form") })
			+ "</w:tc></w:tr></w:tbl>"
			+ alternate(new String[] { "w14", p("First block, the newer form") }, new String[] { null, p("First block, the fallback form") })
			+ alternate(new String[] { "w15", p("Last block, for w15") }, new String[] { "w14", p("Last block, for w14") },
					new String[] { null, p("Last block, the fallback") });

	private static Body body(String content) throws Exception {
		return ((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>" + content + SECT + "</w:body></w:document>")).getBody();
	}

	private static String redline(Body newer, Body older) {
		StringWriter sw = new StringWriter();
		new Differencer().diff(newer, older, new StreamResult(sw), "test", GoldenOutputTest.fixedDate(), null, null);
		return sw.toString();
	}

	private static Element child(Element e, String ns, String local) {
		for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c instanceof Element && ns.equals(c.getNamespaceURI()) && local.equals(c.getLocalName())) return (Element) c;
		}
		return null;
	}

	/** The revision (ins, del or null) which marks this properties element (a paragraph's w:rPr, a row's w:trPr) */
	private static String revision(Element properties) {
		if (properties == null) return null;
		return child(properties, W, "ins") != null ? "ins" : child(properties, W, "del") != null ? "del" : null;
	}

	/**
	 * A body's paragraphs as a reader has them after accepting (gone = "del") or rejecting (gone = "ins") every
	 * change, or as they stand (gone = null), taking the branch-th branch of each mc:AlternateContent (the last, if
	 * it has fewer; -1 for the Fallback).  Each is its text; a table's are in a cell's brackets.
	 */
	private static List<String> read(String bodyXml, String gone, int branch) throws Exception {
		DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
		f.setNamespaceAware(true);
		Element body = f.newDocumentBuilder().parse(new InputSource(new StringReader(bodyXml))).getDocumentElement();
		List<String> out = new ArrayList<String>();
		StringBuilder joining = new StringBuilder();
		boolean[] pending = { false };
		blocks(body, gone, branch, out, joining, pending);
		if (pending[0]) out.add("<A MARK GONE WITH NO PARAGRAPH AFTER IT: " + joining + ">");
		return out;
	}

	private static void blocks(Element container, String gone, int branch, List<String> out, StringBuilder joining, boolean[] pending) {
		for (Node c = container.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (!(c instanceof Element)) continue;
			Element e = (Element) c;
			String name = e.getLocalName();
			if (MC.equals(e.getNamespaceURI()) && "AlternateContent".equals(name)) {
				blocks(taken(e, branch), gone, branch, out, joining, pending);
			} else if (W.equals(e.getNamespaceURI()) && "p".equals(name)) {
				StringBuilder text = new StringBuilder();
				text(e, gone, branch, text);
				Element pPr = child(e, W, "pPr");
				String mark = pPr == null ? null : revision(child(pPr, W, "rPr"));
				joining.append(text);
				if (gone != null && gone.equals(mark)) {
					pending[0] = true;
				} else {
					out.add(joining.toString());
					joining.setLength(0);
					pending[0] = false;
				}
			} else if (W.equals(e.getNamespaceURI()) && "tr".equals(name)) {
				if (gone != null && gone.equals(revision(child(e, W, "trPr")))) continue;
				blocks(e, gone, branch, out, joining, pending);
			} else if (W.equals(e.getNamespaceURI()) && "tc".equals(name)) {
				out.add("[cell");
				blocks(e, gone, branch, out, joining, pending);
				out.add("cell]");
			} else if (!(W.equals(e.getNamespaceURI()) && ("sectPr".equals(name) || name.endsWith("Pr") || "tblGrid".equals(name)))) {
				blocks(e, gone, branch, out, joining, pending);
			}
		}
	}

	private static Element taken(Element alternateContent, int branch) {
		List<Element> branches = new ArrayList<Element>();
		for (Node c = alternateContent.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c instanceof Element) branches.add((Element) c);
		}
		return branches.get(branch < 0 || branch >= branches.size() ? branches.size() - 1 : branch);
	}

	private static void text(Element e, String gone, int branch, StringBuilder out) {
		for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (!(c instanceof Element)) continue;
			Element x = (Element) c;
			String name = x.getLocalName();
			if (MC.equals(x.getNamespaceURI()) && "AlternateContent".equals(name)) text(taken(x, branch), gone, branch, out);
			else if (W.equals(x.getNamespaceURI()) && ("ins".equals(name) || "del".equals(name))) {
				if (!name.equals(gone)) text(x, gone, branch, out);
			} else if (W.equals(x.getNamespaceURI()) && ("t".equals(name) || "delText".equals(name))) out.append(x.getTextContent());
			else if (!(W.equals(x.getNamespaceURI()) && name.endsWith("Pr"))) text(x, gone, branch, out);
		}
	}

	private static String xml(Body body) {
		return XmlUtils.marshaltoString(body, true, false);
	}

	/** Accepting gives the newer's paragraphs and rejecting the older's, exactly, whichever branch is read */
	private static void assertRoundTrips(String redline, Body newer, Body older, int... branches) throws Exception {
		String body = redline.substring(redline.indexOf("<w:body"));
		for (int branch : branches) {
			assertEquals("accepted, branch " + branch + "\n" + redline, read(xml(newer), null, branch), read(body, "del", branch));
			assertEquals("rejected, branch " + branch + "\n" + redline, read(xml(older), null, branch), read(body, "ins", branch));
		}
	}

	private static final String CUSTOM = "<w:customXml w:uri=\"urn:example\" w:element=\"note\">" + p("A custom block.") + "</w:customXml>";

	/**
	 * The pair (CR-096 phase 5's regression).  Its blocks are planned one by one: the older's paragraphs deleted, the
	 * newer's blocks inserted, and each branch of the last block ending in a paragraph which keeps its mark.  Until
	 * then the range was diffed as one sequence a side, because it held block-level mc:AlternateContent: the older's
	 * paragraphs were matched with paragraphs inside the inserted block's branches (the empty one with the Fallback's
	 * alone, so that a reader of a Choice had the last mark inserted), and phase 5's first build, matching the
	 * one-word paragraph's tags there too, deleted its word inside an inserted element: the guard refused that, and
	 * the range was written whole, the body's last mark deleted and inserted.
	 */
	@Test
	public void thePair() throws Exception {
		Body older = body(p("Title") + p("")), newer = body(NEWER);
		String redline = redline(newer, older);
		assertRoundTrips(redline, newer, older, 0, 1, -1);
		String last = redline.substring(redline.lastIndexOf("<mc:AlternateContent"));
		assertFalse(last, last.matches("(?s).*<w:rPr>\\s*<w:(ins|del) .*"));
	}

	/**
	 * Where such a range is still diffed as one sequence (it holds custom XML too, and doesn't end its body), the
	 * older's one-word paragraph, whose word the newer has nowhere, is matched with the newer's first paragraph, at
	 * the sequences' common start, not with a paragraph inside the inserted block: nothing is deleted inside an
	 * inserted element, and the range is not written whole.  Ending the body, the same range is planned as a tail.
	 */
	@Test
	public void aStretchHoldingTheBlock() throws Exception {
		String block = alternate(new String[] { "w14", p("A block, the newer form") }, new String[] { null, p("A block, the fallback form") });
		String same = p("This paragraph is the same in both documents, and unlike any other.");
		Body older = body(same + p("Title") + same), newer = body(same + p("Heading of the newer document") + CUSTOM + block + same);
		String redline = redline(newer, older);
		assertFalse("the older's paragraph is deleted whole: " + redline, redline.matches("(?s).*<w:rPr>\\s*<w:del .*"));
		assertTrue(redline, redline.matches("(?s).*<w:delText[^>]*>Title</w:delText>.*"));
		// the deletion first: the script aligned by words is the one written, not diffx's own, the last try
		assertTrue(redline, redline.indexOf(">Title</w:delText>") < redline.indexOf(">Heading of the newer document</w:t>"));
		assertRoundTrips(redline, newer, older, 0, -1);
		older = body(same + p("Title") + p(""));
		newer = body(same + p("Heading of the newer document") + CUSTOM + block);
		assertRoundTrips(redline(newer, older), newer, older, 0, -1);
	}

	/**
	 * The pair where its difference can't be written, or is too large to diff: a tail of blocks deleted and
	 * inserted, in which each branch's last paragraph stands for the older's last paragraph, its mark kept.
	 * Accepting and rejecting are exact through every branch.  Until CR-096 phase 5 a difference which couldn't be
	 * written had the body's last mark deleted and every newer mark inserted, and a tail too large to diff had the
	 * block inserted whole after the pair of last paragraphs, its marks inserted.
	 */
	@Test
	public void thePairWrittenWhole() throws Exception {
		Body newer = body(NEWER);
		// the difference can't be written
		Docx4jDriver.noScript = true;
		try {
			for (String olderContent : new String[] { p("Title") + p(""), p("Title") + p("Last words of the older."), p("Only this.") }) {
				Body older = body(olderContent);
				assertRoundTrips(redline(newer, older), newer, older, 0, 1, -1);
			}
		} finally {
			Docx4jDriver.noScript = false;
		}
		// too large to diff (the size limit): 60 paragraphs of 100 words against the newer's few
		StringBuilder large = new StringBuilder();
		for (int i = 0; i < 60; i++) {
			StringBuilder words = new StringBuilder();
			for (int w = 0; w < 100; w++) words.append("stale").append(i).append("x").append(w).append(' ');
			large.append(p(words.toString().trim() + "."));
		}
		for (String end : new String[] { p("Title") + p(""), p("Title") }) {
			Body older = body(large + end);
			String redline = redline(newer, older);
			assertRoundTrips(redline, newer, older, 0, 1, -1);
			// each branch's last paragraph keeps its mark
			String last = redline.substring(redline.lastIndexOf("<mc:AlternateContent"));
			assertFalse(last, last.matches("(?s).*<w:rPr>\\s*<w:(ins|del) .*"));
		}
	}

	/**
	 * The validity pair's variants (shape only): each planned block by block since a block-level
	 * mc:AlternateContent is written whole like a table, so nothing is matched into its branches, the guard has
	 * nothing to refuse, and accepting and rejecting are exact through every branch.
	 */
	@Test
	public void theVariants() throws Exception {
		String two = alternate(new String[] { "w14", p("A block, the newer form") }, new String[] { null, p("A block, the fallback form") });
		String one = alternate(new String[] { "w14", p("A block with one Choice") }, new String[] { null, p("Its fallback") });
		String[][] pairs = {
				{ p("Title") + p(""), NEWER }, // the shape
				{ p("QX") + p(""), NEWER },
				{ p("Title") + p(""), p("Heading of the newer document") + two + one }, // the last block with one Choice
				{ p("Title") + p(""), p("One body paragraph of the newer document.") + two }, // minimal
				{ p("Title"), p("One body paragraph of the newer document.") + two }, // and without the older's empty paragraph
				{ p("Title") + p(""), NEWER.substring(0, NEWER.indexOf("</w:tbl>") + 8) + p("") }, // without the body-level blocks
		};
		for (String[] pair : pairs) {
			Body older = body(pair[0]), newer = body(pair[1]);
			String redline = redline(newer, older);
			assertRoundTrips(redline, newer, older, 0, 1, -1);
		}
	}

	/** The older's body ends in the block, the newer's in a paragraph; and both in blocks, alike in branches or not */
	@Test
	public void theBlockOnTheOlderSideOrBoth() throws Exception {
		String olderBlock = alternate(new String[] { "w14", p("Older text before.") + p("Older last, for w14") }, new String[] { null, p("Older last, the fallback") });
		String newerBlock = alternate(new String[] { "w14", p("Newer last, for w14") }, new String[] { null, p("Newer text before.") + p("Newer last, the fallback") });
		String three = alternate(new String[] { "w15", p("Newer last, for w15") }, new String[] { "w14", p("Newer last, for w14") }, new String[] { null, p("Newer last, the fallback") });
		String[][] exact = {
				{ p("Same start.") + p("Older words here.") + olderBlock, p("Same start.") + p("Newer wording, quite unlike.") + p("And a last paragraph.") },
				{ p("Same start.") + olderBlock, p("Same start.") },
				{ p("Same start.") + olderBlock, p("Same start.") + p("A paragraph added.") },
				{ p("Same start.") + p("Older words here.") + olderBlock, p("Same start.") + p("Newer wording, quite unlike.") + newerBlock },
				{ p("Same start.") + olderBlock, p("Same start.") + newerBlock },
				// not at the end: deleted whole and inserted whole
				{ p("Same start.") + olderBlock + p("Same end."), p("Same start.") + newerBlock + p("Same end.") },
				{ p("Same start.") + olderBlock + p("Same end."), p("Same start.") + three + p("Same end.") },
		};
		for (String[] pair : exact) {
			Body older = body(pair[0]), newer = body(pair[1]);
			assertRoundTrips(redline(newer, older), newer, older, 0, -1);
		}
		// branches differing in number, at the end: accepting is exact; rejecting leaves an empty paragraph after the older's block
		Body older = body(p("Same start.") + olderBlock), newer = body(p("Same start.") + three);
		String redline = redline(newer, older);
		String bodyXml = redline.substring(redline.indexOf("<w:body"));
		for (int branch : new int[] { 0, 1, -1 }) {
			assertEquals(redline, read(xml(newer), null, branch), read(bodyXml, "del", branch));
			List<String> rejected = new ArrayList<String>(read(xml(older), null, branch));
			rejected.add("");
			assertEquals(redline, rejected, read(bodyXml, "ins", branch));
		}
	}

	/** A paragraph inserted before a block-level mc:AlternateContent which ends both bodies: the block is as it was */
	@Test
	public void theBlockInBoth() throws Exception {
		String block = alternate(new String[] { "w14", p("Last block, for w14") }, new String[] { null, p("Last block, the fallback") });
		Body older = body(p("One paragraph.") + block), newer = body(p("One paragraph.") + p("Another, new.") + block);
		assertRoundTrips(redline(newer, older), newer, older, 0, -1);
	}
}
