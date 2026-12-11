/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo.comments;

import static org.junit.Assert.assertEquals;

import java.io.StringReader;
import java.io.StringWriter;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.junit.Test;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

/**
 * An end or reference marker after the white space that ends its paragraph goes before it (fop/CR-082 &#xa7;3.3, the
 * review's S4): written after it, Word mode draws the space and the marker can land on the next line.
 */
public class CommentMarkersMoveTest {

	private static final String FO = "xmlns:fo=\"http://www.w3.org/1999/XSL/Format\"";

	private static String w(String id) {
		return "<fo:wrapper id=\"docx4j-comment-" + id + "\"/>";
	}

	/** The block after the move, without the namespace noise. */
	private static String moved(String blockContent, int expectedMoves) throws Exception {
		DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
		f.setNamespaceAware(true);
		Document doc = f.newDocumentBuilder().parse(new InputSource(new StringReader(
				"<fo:root " + FO + "><fo:block>" + blockContent + "</fo:block></fo:root>")));
		assertEquals(expectedMoves, CommentMarkers.moveBeforeTrailingSpace(doc));
		Transformer t = TransformerFactory.newInstance().newTransformer();
		t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
		StringWriter sw = new StringWriter();
		t.transform(new DOMSource(doc), new StreamResult(sw));
		return sw.toString().replace(" " + FO, "").replace("<fo:root>", "").replace("</fo:root>", "")
				.replace("<fo:block>", "").replace("</fo:block>", "");
	}

	@Test
	public void endAndReferenceAfterTheParagraphsClosingSpaceGoBeforeIt() throws Exception {
		assertEquals("<fo:inline>the words" + w("1-end") + w("1-ref") + " </fo:inline>",
				moved("<fo:inline>the words </fo:inline>" + w("1-end") + w("1-ref"), 2));
	}

	@Test
	public void aBlankRunOfItsOwnLeavesTheTextWhole() throws Exception {
		// after the text, inside its run's inline: the same place on the line
		assertEquals("<fo:inline>the words" + w("1-end") + "</fo:inline><fo:inline>  </fo:inline>",
				moved("<fo:inline>the words</fo:inline><fo:inline>  </fo:inline>" + w("1-end"), 1));
	}

	@Test
	public void markersRightAfterTheTextStay() throws Exception {
		String block = "<fo:inline>the words</fo:inline>" + w("1-end") + w("1-ref");
		assertEquals(block, moved(block, 0));
	}

	@Test
	public void markersMidParagraphStay() throws Exception {
		String block = "<fo:inline>the words </fo:inline>" + w("1-end") + "<fo:inline>and more.</fo:inline>";
		assertEquals(block, moved(block, 0));
	}

	@Test
	public void aStartMarkerIsNeverMoved() throws Exception {
		assertEquals("<fo:inline>a" + w("2-end") + " </fo:inline>" + w("3-start"),
				moved("<fo:inline>a </fo:inline>" + w("2-end") + w("3-start"), 1));
	}

	@Test
	public void thePrefixIsBoundOnTheRootOnce() {
		String fo = "<?xml version=\"1.0\"?><fo:root xmlns:fo=\"http://www.w3.org/1999/XSL/Format\"><fo:wrapper docx4j:anchor=\"true\"/></fo:root>";
		String bound = CommentMarkers.bindWordLayoutPrefix(fo);
		assertEquals("<?xml version=\"1.0\"?><fo:root xmlns:fo=\"http://www.w3.org/1999/XSL/Format\" xmlns:docx4j=\""
				+ CommentMarkers.WORD_LAYOUT_NS + "\"><fo:wrapper docx4j:anchor=\"true\"/></fo:root>", bound);
		assertEquals(bound, CommentMarkers.bindWordLayoutPrefix(bound));
	}

	private static String amongBlocks(String flowContent, int expected) throws Exception {
		DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
		f.setNamespaceAware(true);
		Document doc = f.newDocumentBuilder().parse(new InputSource(new StringReader(
				"<fo:root " + FO + "><fo:flow>" + flowContent + "</fo:flow></fo:root>")));
		assertEquals(expected, CommentMarkers.leaveNoneAmongBlocks(doc));
		Transformer t = TransformerFactory.newInstance().newTransformer();
		t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
		StringWriter sw = new StringWriter();
		t.transform(new DOMSource(doc), new StreamResult(sw));
		return sw.toString().replace(" " + FO, "").replace("<fo:root>", "").replace("</fo:root>", "")
				.replace("<fo:flow>", "").replace("</fo:flow>", "");
	}

	/** x685: an end between a list paragraph and a keep-with-next heading moved the heading 9.6pt. */
	@Test
	public void anEndOrReferenceAmongBlocksIsRemoved() throws Exception {
		assertEquals("<fo:block>list item</fo:block><fo:block>Heading</fo:block>",
				amongBlocks("<fo:block>list item</fo:block>" + w("1-end") + "<fo:block>Heading</fo:block>", 1));
	}

	@Test
	public void aStartAmongBlocksGoesToTheNextBlocksFirstLine() throws Exception {
		assertEquals("<fo:block>before</fo:block><fo:block><fo:block>" + w("2-start") + "first line</fo:block></fo:block>",
				amongBlocks("<fo:block>before</fo:block>" + w("2-start") + "<fo:block><fo:block>first line</fo:block></fo:block>", 1));
		assertEquals("<fo:block>last</fo:block>", amongBlocks("<fo:block>last</fo:block>" + w("3-start"), 1));
	}

	@Test
	public void markersInLinesStay() throws Exception {
		String flow = "<fo:block>a " + w("1-start") + "b" + w("1-end") + "</fo:block>";
		assertEquals(flow, amongBlocks(flow, 0));
	}

	@Test
	public void somethingElseAtTheEndLeavesTheLineAlone() throws Exception {
		String block = "<fo:inline>the words </fo:inline><fo:leader/>" + w("1-end");
		assertEquals(block, moved(block, 0));
	}
}
