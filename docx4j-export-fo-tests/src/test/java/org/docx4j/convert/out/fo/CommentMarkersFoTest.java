/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.RendererHints;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.wml.Comments;
import org.docx4j.wml.SectPr;
import org.junit.After;
import org.junit.Test;

/**
 * Comment balloons' anchors in the FO (docx4j CR-100 phase 2b; fop/CR-082 &#xa7;3.3): with balloons drawn and a renderer
 * that reports anchors, each comment the main story references gets three empty {@code fo:wrapper}s, at its range's
 * start and end and its reference, on both routes; none otherwise.
 */
public class CommentMarkersFoTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	/** The renderer's probe sets the hints the first time it runs, so it runs before any test sets its own. */
	@org.junit.BeforeClass
	public static void probeFirst() {
		FopCapabilities.get();
	}

	@After
	public void restore() {
		RendererHints.set(Collections.<String>emptySet());
	}

	private static WordprocessingMLPackage pkg(String bodyXml, int comments) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		SectPr sectPr = pkg.getMainDocumentPart().getJaxbElement().getBody().getSectPr();
		sectPr.getPgSz().setW(BigInteger.valueOf(12240));
		sectPr.getPgSz().setH(BigInteger.valueOf(15840));
		sectPr.getPgSz().setCode(null);
		Object body = XmlUtils.unmarshalString("<w:body " + W + ">" + bodyXml + "</w:body>");
		for (Object o : ((org.docx4j.wml.Body) XmlUtils.unwrap(body)).getContent()) {
			pkg.getMainDocumentPart().getContent().add(o);
		}
		StringBuilder cx = new StringBuilder("<w:comments " + W + ">");
		for (int i = 1; i <= comments; i++) {
			cx.append("<w:comment w:id=\"" + i + "\" w:author=\"Alice Probe\" w:initials=\"AP\"><w:p><w:r><w:t>Comment " + i
					+ ".</w:t></w:r></w:p></w:comment>");
		}
		CommentsPart cp = new CommentsPart();
		cp.setJaxbElement((Comments) XmlUtils.unwrap(XmlUtils.unmarshalString(cx.append("</w:comments>").toString())));
		pkg.getMainDocumentPart().addTargetPart(cp);
		return pkg;
	}

	private static String r(String t) {
		return "<w:r><w:t xml:space=\"preserve\">" + t + "</w:t></w:r>";
	}

	private static final String REF1 = "<w:r><w:commentReference w:id=\"1\"/></w:r>";

	/** A comment over the middle of a line. */
	private static final String MID = "<w:p>" + r("A comment on ") + "<w:commentRangeStart w:id=\"1\"/>" + r("these words")
			+ "<w:commentRangeEnd w:id=\"1\"/>" + REF1 + r(" in a line.") + "</w:p>";

	private static String fo(WordprocessingMLPackage pkg, int flags, boolean balloons) throws Exception {
		FOSettings settings = Docx4J.createFOSettings();
		if (balloons) settings.setComments("balloons");
		settings.setOpcPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream os = new ByteArrayOutputStream();
		Docx4J.toFO(settings, os, flags);
		return os.toString("UTF-8");
	}

	private static int count(String fo, String id) {
		Matcher m = Pattern.compile("<(?:fo:)?wrapper [^>]*id=\"" + Pattern.quote(id) + "\"[^>]*/>").matcher(fo);
		int n = 0;
		while (m.find()) {
			n++;
			assertTrue(m.group(), m.group().contains("anchor=\"true\""));
		}
		return n;
	}

	private static void hooks() {
		RendererHints.set(Arrays.asList("page-paint-transform", "anchor-positions"));
	}

	@Test
	public void threeMarkersPerCommentOnBothRoutes() throws Exception {
		hooks();
		for (int flags : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String fo = fo(pkg(MID, 1), flags, true);
			assertEquals(fo, 1, count(fo, "docx4j-comment-1-start"));
			assertEquals(1, count(fo, "docx4j-comment-1-end"));
			assertEquals(1, count(fo, "docx4j-comment-1-ref"));
			// the start before the commented words, the end after them
			assertTrue(fo.indexOf("docx4j-comment-1-start") < fo.indexOf("these words"));
			assertTrue(fo.indexOf("these words") < fo.indexOf("docx4j-comment-1-end"));
		}
	}

	@Test
	public void noneWithoutTheAnchorHookOrTheSwitch() throws Exception {
		RendererHints.set(Arrays.asList("page-paint-transform"));
		String fo = fo(pkg(MID, 1), Docx4J.FLAG_NONE, true);
		assertFalse(fo, fo.contains("docx4j-comment-"));
		hooks();
		fo = fo(pkg(MID, 1), Docx4J.FLAG_NONE, false);
		assertFalse(fo, fo.contains("docx4j-comment-"));
		// and the FO is the one written before balloons existed
		RendererHints.set(Collections.<String>emptySet());
		assertEquals(fo(pkg(MID, 1), Docx4J.FLAG_NONE, false), fo);
	}

	@Test
	public void anEndAfterTheParagraphsClosingSpaceGoesBeforeIt() throws Exception {
		hooks();
		String p = "<w:p>" + r("A comment ") + "<w:commentRangeStart w:id=\"1\"/>" + r("at the end ") + "<w:commentRangeEnd w:id=\"1\"/>"
				+ REF1 + "</w:p>";
		for (int flags : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String fo = fo(pkg(p, 1), flags, true);
			int end = fo.indexOf("docx4j-comment-1-end"), ref = fo.indexOf("docx4j-comment-1-ref");
			int words = fo.indexOf("at the end");
			assertTrue(fo, words >= 0 && end > words && ref > end);
			// the words are followed by the marker, the space only after the markers
			assertEquals("the end marker straight after the words: " + fo, '<', fo.charAt(words + "at the end".length()));
			int refClose = fo.indexOf("/>", ref);
			assertEquals("the space after the reference marker: " + fo, ' ', fo.charAt(refClose + 2));
		}
	}

	@Test
	public void noMarkerAmongBlocksOrRows() throws Exception {
		hooks();
		String body = "<w:p><w:commentRangeStart w:id=\"1\"/>" + r("A range ending between paragraphs.") + "</w:p>"
				+ "<w:commentRangeEnd w:id=\"1\"/><w:p>" + REF1 + r("Its reference.") + "</w:p>"
				+ "<w:tbl><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid><w:tr><w:tc><w:p><w:commentRangeStart w:id=\"2\"/>"
				+ r("In a cell.") + "</w:p></w:tc></w:tr><w:commentRangeEnd w:id=\"2\"/><w:tr><w:tc><w:p>"
				+ "<w:r><w:commentReference w:id=\"2\"/></w:r>" + r("Next row.") + "</w:p></w:tc></w:tr></w:tbl><w:p/>";
		for (int flags : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String fo = fo(pkg(body, 2), flags, true);
			// among blocks none: FOP would make it a zero-height block, which moved a keep-with-next heading 9.6pt on the
			// fork's drop 2 (x685). Word ends such a range at the paragraph before (gold-n3's dead-body), so the end
			// goes to that paragraph's end
			assertEquals(fo, 1, count(fo, "docx4j-comment-1-end"));
			int words = fo.indexOf("A range ending between paragraphs."), end = fo.indexOf("docx4j-comment-1-end");
			int a = fo.indexOf("</fo:block>", words), b = fo.indexOf("</block>", words);
			int close = a < 0 ? b : (b < 0 ? a : Math.min(a, b));
			assertTrue(fo, words >= 0 && words < end && end < close);
			assertEquals(1, count(fo, "docx4j-comment-1-ref"));
			assertEquals(1, count(fo, "docx4j-comment-1-start"));
			assertEquals(0, count(fo, "docx4j-comment-2-end")); // among rows: none; the reference stands in
			assertEquals(1, count(fo, "docx4j-comment-2-ref"));
		}
	}

	/** gold-n5's cell-to-body (CR-100 phase 3): a range ending straight after a table is dead, its balloon on its
	 *  start, but Word tints it to the table's end: its end becomes a tint end at the table's last block, both routes. */
	@Test
	public void aRangeEndingStraightAfterATableEndsItsTintAtTheTablesEnd() throws Exception {
		hooks();
		String body = "<w:tbl><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid><w:tr><w:tc><w:p><w:commentRangeStart w:id=\"3\"/>"
				+ r("In a cell.") + "</w:p></w:tc></w:tr><w:tr><w:tc><w:p>" + r("Last cell.") + "</w:p></w:tc></w:tr></w:tbl>"
				+ "<w:commentRangeEnd w:id=\"3\"/><w:p><w:r><w:commentReference w:id=\"3\"/></w:r>" + r("After.") + "</w:p>";
		for (int flags : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String fo = fo(pkg(body, 3), flags, true);
			assertEquals(fo, 0, count(fo, "docx4j-comment-3-end"));
			// not an anchor: nothing is placed by it
			Matcher m = Pattern.compile("<(?:fo:)?wrapper [^>]*id=\"docx4j-comment-3-tint\"[^>]*/>").matcher(fo);
			assertTrue(fo, m.find());
			assertTrue(m.group(), !m.group().contains("anchor="));
			assertTrue(fo, !m.find());
			int last = fo.indexOf("Last cell."), tint = fo.indexOf("docx4j-comment-3-tint"), after = fo.indexOf("After.");
			assertTrue(fo, last >= 0 && last < tint && tint < after);
			assertEquals(1, count(fo, "docx4j-comment-3-start"));
		}
	}

	@Test
	public void theFoRendersWithItsMarkers() throws Exception {
		hooks();
		String body = MID + "<w:p><w:commentRangeStart w:id=\"2\"/>" + r("Ends between paragraphs.") + "</w:p>"
				+ "<w:commentRangeEnd w:id=\"2\"/><w:p><w:r><w:commentReference w:id=\"2\"/></w:r>" + r("Its reference.") + "</w:p>";
		FOSettings settings = Docx4J.createFOSettings();
		settings.setComments("balloons");
		settings.setOpcPackage(pkg(body, 2));
		ByteArrayOutputStream os = new ByteArrayOutputStream();
		Docx4J.toFO(settings, os, Docx4J.FLAG_NONE);
		assertTrue("a PDF", os.size() > 1000 && new String(os.toByteArray(), 0, 5, "ISO-8859-1").startsWith("%PDF"));
	}
}
