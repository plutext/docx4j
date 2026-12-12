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

	/** x685: an end between a list paragraph and a keep-with-next heading moved the heading 9.6pt. Word ends such a
	 *  range at the paragraph before (gold-n3's dead-body), so the end goes there; a reference is removed. */
	@Test
	public void anEndAmongBlocksGoesToTheEndOfTheParagraphBefore() throws Exception {
		assertEquals("<fo:block>list item" + w("1-end") + "</fo:block><fo:block>Heading</fo:block>",
				amongBlocks("<fo:block>list item</fo:block>" + w("1-end") + "<fo:block>Heading</fo:block>", 1));
		assertEquals("<fo:block>list item</fo:block><fo:block>Heading</fo:block>",
				amongBlocks("<fo:block>list item</fo:block>" + w("1-ref") + "<fo:block>Heading</fo:block>", 1));
	}

	/** A range ending straight after a table is dead: the balloon stands on its start (gold-n5's cell-to-body), and
	 *  its end becomes its tint end at the table's last block, Word tinting the range to the table's end. With no block
	 *  in the table, it is removed. */
	@Test
	public void anEndAmongBlocksAfterATableBecomesItsTintEnd() throws Exception {
		String table = "<fo:table><fo:table-body><fo:table-row><fo:table-cell><fo:block>a</fo:block></fo:table-cell>"
				+ "<fo:table-cell><fo:block>b</fo:block></fo:table-cell></fo:table-row></fo:table-body></fo:table>";
		assertEquals("<fo:block>" + table.replace("<fo:block>b</fo:block>", "<fo:block>b" + w("1-tint") + "</fo:block>")
				+ "</fo:block><fo:block>after</fo:block>",
				amongBlocks("<fo:block>" + table + "</fo:block>" + w("1-end") + "<fo:block>after</fo:block>", 1));
		assertEquals("<fo:block><fo:table><fo:table-body/></fo:table></fo:block><fo:block>after</fo:block>",
				amongBlocks("<fo:block><fo:table><fo:table-body/></fo:table></fo:block>" + w("1-end")
						+ "<fo:block>after</fo:block>", 1));
		assertEquals("docx4j-comment-1-tint", CommentMarkers.tintEndId(1));
	}

	/** Into a list item's last paragraph, through the list's structure. */
	@Test
	public void anEndAfterAListGoesIntoItsLastItem() throws Exception {
		assertEquals("<fo:list-block><fo:list-item><fo:list-item-label><fo:block>1.</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body><fo:block>item" + w("1-end") + "</fo:block></fo:list-item-body></fo:list-item>"
				+ "</fo:list-block><fo:block>next</fo:block>",
				amongBlocks("<fo:list-block><fo:list-item><fo:list-item-label><fo:block>1.</fo:block></fo:list-item-label>"
						+ "<fo:list-item-body><fo:block>item</fo:block></fo:list-item-body></fo:list-item></fo:list-block>"
						+ w("1-end") + "<fo:block>next</fo:block>", 1));
	}

	private static String firstInParagraph(String flowContent, int expected) throws Exception {
		DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
		f.setNamespaceAware(true);
		Document doc = f.newDocumentBuilder().parse(new InputSource(new StringReader(
				"<fo:root " + FO + "><fo:flow>" + flowContent + "</fo:flow></fo:root>")));
		assertEquals(expected, CommentMarkers.moveEndsFirstInTheirParagraph(doc));
		Transformer t = TransformerFactory.newInstance().newTransformer();
		t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
		StringWriter sw = new StringWriter();
		t.transform(new DOMSource(doc), new StreamResult(sw));
		return sw.toString().replace(" " + FO, "").replace("<fo:root>", "").replace("</fo:root>", "")
				.replace("<fo:flow>", "").replace("</fo:flow>", "");
	}

	/** gold-n3's dead-first and reply-dead-parent: an end first in its paragraph, even after a reference, is ended
	 *  at the paragraph before. */
	@Test
	public void anEndFirstInItsParagraphGoesToTheParagraphBefore() throws Exception {
		assertEquals("<fo:block>range" + w("1-end") + "</fo:block><fo:block><fo:inline>" + w("0-ref")
				+ "</fo:inline>text</fo:block>",
				firstInParagraph("<fo:block>range</fo:block><fo:block><fo:inline>" + w("0-ref") + "</fo:inline>"
						+ w("1-end") + "text</fo:block>", 1));
	}

	/** The 118's 64bdd3aded: a range holding a single (inserted) space is live; its end stays, as Word's box does. An
	 *  empty paragraph's filler, white space directly in the block, is not content. */
	@Test
	public void aRunsSpaceBeforeTheEndIsContent() throws Exception {
		String live = "<fo:block>range</fo:block><fo:block>" + w("1-start") + "<fo:inline> </fo:inline>" + w("1-end")
				+ "</fo:block>";
		assertEquals(live, firstInParagraph(live, 0));
		assertEquals("<fo:block>range" + w("1-end") + "</fo:block><fo:block> </fo:block>",
				firstInParagraph("<fo:block>range</fo:block><fo:block> " + w("1-end") + "</fo:block>", 1));
	}

	/** After a table, behind another comment's reference, it stays: Word's balloon stands on its own line (gold-n5's
	 *  corpus-shape). */
	@Test
	public void anEndFirstInTheParagraphAfterATableStays() throws Exception {
		String flow = "<fo:block><fo:table><fo:table-body/></fo:table></fo:block><fo:block><fo:inline>" + w("0-ref")
				+ "</fo:inline>" + w("1-end") + "after</fo:block>";
		assertEquals(flow, firstInParagraph(flow, 0));
	}

	/** Only a bookmark start before it, after a table: the range ends straight after the table and is dead, its end
	 *  now its tint end at the table's last block. */
	@Test
	public void anEndStraightAfterATableBecomesItsTintEnd() throws Exception {
		String table = "<fo:table><fo:table-body><fo:table-row><fo:table-cell><fo:block>cell</fo:block></fo:table-cell>"
				+ "</fo:table-row></fo:table-body></fo:table>";
		assertEquals("<fo:block>" + table.replace("cell</fo:block>", "cell" + w("1-tint") + "</fo:block>")
				+ "</fo:block><fo:block><fo:inline id=\"matrix\"/>after</fo:block>",
				firstInParagraph("<fo:block>" + table + "</fo:block><fo:block><fo:inline id=\"matrix\"/>" + w("1-end")
						+ "after</fo:block>", 1));
	}

	@Test
	public void anEndAfterTextStays() throws Exception {
		String flow = "<fo:block>before</fo:block><fo:block>a" + w("1-end") + "b</fo:block>";
		assertEquals(flow, firstInParagraph(flow, 0));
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

	/** gold-n5's before-to-cell-level: an end between two cells belongs to the end of the cell before's last paragraph
	 *  (Word's box on its line); the cell's other paragraphs and the next cell's have none. */
	@Test
	public void anEndBetweenCellsBelongsToTheCellBefore() throws Exception {
		org.docx4j.wml.Tbl tbl = (org.docx4j.wml.Tbl) org.docx4j.XmlUtils.unwrap(org.docx4j.XmlUtils.unmarshalString(
				"<w:tbl xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:tr>"
						+ "<w:tc><w:p><w:r><w:t>first</w:t></w:r></w:p><w:p><w:r><w:t>Cell text.</w:t></w:r></w:p></w:tc>"
						+ "<w:commentRangeEnd w:id=\"0\"/>"
						+ "<w:tc><w:p><w:r><w:t>Other cell.</w:t></w:r></w:p></w:tc></w:tr></w:tbl>"));
		org.docx4j.wml.Tr tr = (org.docx4j.wml.Tr) org.docx4j.XmlUtils.unwrap(tbl.getContent().get(0));
		org.docx4j.wml.Tc first = (org.docx4j.wml.Tc) org.docx4j.XmlUtils.unwrap(tr.getContent().get(0));
		org.docx4j.wml.Tc second = (org.docx4j.wml.Tc) org.docx4j.XmlUtils.unwrap(tr.getContent().get(2));
		java.util.List<Object> ends = CommentMarkers.endsAfterCell((org.docx4j.wml.P) first.getContent().get(1));
		assertEquals(1, ends.size());
		assertEquals(0, ((org.docx4j.wml.CommentRangeEnd) ends.get(0)).getId().intValue());
		assertEquals(0, CommentMarkers.endsAfterCell((org.docx4j.wml.P) first.getContent().get(0)).size());
		assertEquals(0, CommentMarkers.endsAfterCell((org.docx4j.wml.P) second.getContent().get(0)).size());
	}
}
