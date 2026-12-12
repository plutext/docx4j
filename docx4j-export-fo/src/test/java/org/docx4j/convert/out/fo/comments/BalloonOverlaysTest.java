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
package org.docx4j.convert.out.fo.comments;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.StringReader;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import org.docx4j.convert.out.fo.comments.AnchorPositions.Anchor;
import org.docx4j.convert.out.fo.comments.MarkupGeometry.Target;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.wml.Comments;
import org.docx4j.wml.ObjectFactory;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * The balloons' overlay, from synthetic anchors (CR-100 phase 2b): where each box stands, what it holds, the range's
 * tint, and the overlay's place in its page sequence. Word's rules as read on gold-n3 to gold-n6 (Letter, 1in
 * margins, k 0.76).
 */
public class BalloonOverlaysTest {

	private static final String FO_NS = "http://www.w3.org/1999/XSL/Format";
	private static final double LINE = 15.869;

	/** One page sequence, Letter with 1in margins and Word's markup on its master; the given flow content. */
	private static String fo(String flow) {
		return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><fo:root xmlns:fo=\"" + FO_NS + "\" xmlns:docx4j=\""
				+ BalloonOverlays.WORD_LAYOUT_NS + "\"><fo:layout-master-set>"
				+ "<fo:simple-page-master master-name=\"s1-simple\" page-height=\"11in\" page-width=\"612pt\""
				+ " margin-top=\"35.4pt\" margin-bottom=\"35.4pt\" docx4j:paint-transform=\"0.76 0 94.56\""
				+ " docx4j:markup-pane=\"547.16 0.03947368 259.54 792.25\"><fo:region-body margin-top=\"36.6pt\""
				+ " margin-bottom=\"36.6pt\"/></fo:simple-page-master><fo:page-sequence-master master-name=\"s1\">"
				+ "<fo:repeatable-page-master-alternatives><fo:conditional-page-master-reference"
				+ " master-reference=\"s1-simple\"/></fo:repeatable-page-master-alternatives></fo:page-sequence-master>"
				+ "</fo:layout-master-set><fo:page-sequence master-reference=\"s1\"><fo:flow flow-name=\"xsl-region-body\">"
				+ flow + "</fo:flow></fo:page-sequence></fo:root>";
	}

	private static String w(String id) {
		return "<fo:wrapper docx4j:anchor=\"true\" id=\"docx4j-comment-" + id + "\"/>";
	}

	private static String para(String content) {
		return "<fo:block docx4j:line-box=\"13.799pt\" line-height=\"" + LINE + "pt\">" + content + "</fo:block>";
	}

	/** A package with these comments (id, author, initials, text); comment i replies to parents[i] where >= 0. */
	private static WordprocessingMLPackage pkg(String[][] comments) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		ObjectFactory of = new ObjectFactory();
		CommentsPart cp = new CommentsPart();
		Comments cs = of.createComments();
		for (String[] c : comments) {
			Comments.Comment comment = of.createCommentsComment();
			comment.setId(new BigInteger(c[0]));
			comment.setAuthor(c[1]);
			comment.setInitials(c[2]);
			org.docx4j.wml.P p = of.createP();
			p.setParaId("0000000" + c[0]);
			org.docx4j.wml.R r = of.createR();
			org.docx4j.wml.Text t = of.createText();
			t.setValue(c[3]);
			r.getContent().add(t);
			p.getContent().add(r);
			comment.getContent().add(p);
			cs.getComment().add(comment);
		}
		cp.setJaxbElement(cs);
		pkg.getMainDocumentPart().addTargetPart(cp);
		return pkg;
	}

	private static Document parse(String fo) throws Exception {
		DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
		f.setNamespaceAware(true);
		return f.newDocumentBuilder().parse(new InputSource(new StringReader(fo)));
	}

	/** The boxes drawn ({@code rect}s 232.9 wide), in document order: x, y, height. */
	private static List<double[]> boxes(Document doc) {
		List<double[]> out = new ArrayList<>();
		NodeList rects = doc.getElementsByTagNameNS("http://www.w3.org/2000/svg", "rect");
		for (int i = 0; i < rects.getLength(); i++) {
			Element r = (Element) rects.item(i);
			if (Math.abs(Double.parseDouble(r.getAttribute("width")) - 232.9) > 0.01) continue;
			out.add(new double[] { Double.parseDouble(r.getAttribute("x")), Double.parseDouble(r.getAttribute("y")),
					Double.parseDouble(r.getAttribute("height")) });
		}
		return out;
	}

	private static AnchorPositions anchors(Anchor... as) {
		AnchorPositions p = new AnchorPositions(CommentMarkers.ID_PREFIX);
		for (Anchor a : as) p.put(a);
		return p;
	}

	private static AnchorPositions heights(double lineHeight, int... linesByComment) {
		AnchorPositions p = new AnchorPositions(BalloonOverlays.BALLOON_ID_PREFIX);
		for (int c = 0; c < linesByComment.length; c++) {
			p.put(Anchor.block(BalloonOverlays.BALLOON_ID_PREFIX + c, 0, 0, linesByComment[c] * lineHeight));
		}
		return p;
	}

	/** gold-n3's shape-exact: a range over two lines; Word's box stands on the line where it ends. */
	@Test
	public void theBoxStandsOnTheLineWhereTheRangeEnds() throws Exception {
		String fo = fo(para("<fo:inline>before </fo:inline>" + w("0-start") + "<fo:inline>the range</fo:inline>"
				+ w("0-end") + w("0-ref") + "<fo:inline> after</fo:inline>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "A comment." } }),
				Target.WINDOWS, Arrays.asList(0), fo);
		String out = plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 120, 113.84, 129.7),
				new Anchor(CommentMarkers.endId(0), 0, 0, 90, 129.7, 145.6),
				new Anchor(CommentMarkers.refId(0), 0, 0, 90, 129.7, 145.6)), heights(plan.lineHeight, 1));
		Document doc = parse(out);
		List<double[]> boxes = boxes(doc);
		assertEquals(1, boxes.size());
		assertEquals("on the end's line", 129.7, boxes.get(0)[1], 0.001);
		assertEquals("24.04 right of the pane", 547.16 + 24.04, boxes.get(0)[0], 0.001);
		// Segoe UI over Aptos (their metrics where the faces are absent): 12.37 on paper (gold-n4's mean 12.367,
		// gold-n8's aptos-letter 12.38)
		assertEquals("a one-line box, 12.37 on paper", 12.37 / 0.76, boxes.get(0)[2], 0.02);
		assertTrue(out, out.contains("Commented [AP1]: "));
		assertTrue(out, out.contains("A comment."));
	}

	/**
	 * gold-n3's ref-only: a comment with a reference and no range gets "[]" at the reference, as an empty range, from
	 * both Words (Jason, 2026-12-12: "yes, fix the Windows ref-only brackets as a follow-up").
	 */
	@Test
	public void aReferenceAloneIsBracketed() throws Exception {
		String fo = fo(para("<fo:inline>a reference </fo:inline>" + w("0-ref") + "<fo:inline> and no range</fo:inline>"));
		for (Target target : Target.values()) {
			BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "No range." } }),
					target, Arrays.asList(0), fo);
			Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.refId(0), 0, 0, 150, 113.84, 129.7)),
					heights(plan.lineHeight, 1)));
			NodeList marks = doc.getElementsByTagNameNS("http://www.w3.org/2000/svg", target == Target.MAC ? "polyline" : "path");
			List<String> brackets = new ArrayList<>();
			for (int i = 0; i < marks.getLength(); i++) {
				Element m = (Element) marks.item(i);
				if (m.getAttribute("stroke-dasharray").isEmpty()) brackets.add(m.getAttribute(target == Target.MAC ? "points" : "d"));
			}
			assertEquals(target + ": " + brackets, 2, brackets.size());
			// Windows' bars at the reference; the Mac's "[" half a unit before it, its "]" a unit and a half after
			for (String b : brackets) {
				assertTrue(target + ": " + b, target == Target.MAC ? b.contains("149.88,") || b.contains("150.36,") : b.contains("150 "));
			}
		}
	}

	/** The drawn boxes' left and right edges, by their stroke's width (the "..." box's apart). */
	private static List<double[]> boxEdges(Element root) {
		List<double[]> out = new ArrayList<>();
		NodeList rects = root.getElementsByTagNameNS("http://www.w3.org/2000/svg", "rect");
		for (int i = 0; i < rects.getLength(); i++) {
			Element r = (Element) rects.item(i);
			if (!r.hasAttribute("rx")) continue;
			double x = Double.parseDouble(r.getAttribute("x"));
			out.add(new double[] { x, x + Double.parseDouble(r.getAttribute("width")) });
		}
		return out;
	}

	/**
	 * A page takes the geometry of the master the layout put it on: a merged run's later part's ({@code s1-p2-simple},
	 * its right margin 36pt) on page 1, the sequence's own on page 0 (CR-100 &#xa7;3.5, gold-n7's sect-continuous).
	 */
	@Test
	public void aPageTakesItsOwnMastersGeometry() throws Exception {
		String fo = fo(para(w("0-start") + "<fo:inline>one</fo:inline>" + w("0-end") + w("0-ref"))
				+ para(w("1-start") + "<fo:inline>two</fo:inline>" + w("1-end") + w("1-ref")));
		fo = fo.replace("</fo:layout-master-set>", "<fo:simple-page-master master-name=\"s1-p2-simple\""
				+ " page-height=\"11in\" page-width=\"612pt\" margin-top=\"35.4pt\" margin-bottom=\"35.4pt\""
				+ " docx4j:paint-transform=\"0.72666667 0 108.24\" docx4j:markup-pane=\"583.16 0.04128440 259.54 792.26\""
				+ " docx4j:markup-right-margin=\"36pt\"><fo:region-body margin-top=\"36.6pt\" margin-bottom=\"36.6pt\"/>"
				+ "</fo:simple-page-master></fo:layout-master-set>");
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "One." },
				{ "1", "Alice", "AP", "Two." } }), Target.WINDOWS, Arrays.asList(0, 1), fo);
		AnchorPositions measured = anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 72, 200, 215.9),
				new Anchor(CommentMarkers.endId(0), 0, 0, 110, 200, 215.9),
				new Anchor(CommentMarkers.startId(1), 1, 0, 72, 200, 215.9),
				new Anchor(CommentMarkers.endId(1), 1, 0, 110, 200, 215.9));
		measured.pageMaster(0, "s1-simple");
		measured.pageMaster(1, "s1-p2-simple");
		Document doc = parse(plan.apply(fo, measured, heights(plan.lineHeight, 1, 1)));
		NodeList overlays = doc.getElementsByTagNameNS(FO_NS, "static-content");
		List<Double> lefts = new ArrayList<>();
		for (int i = 0; i < overlays.getLength(); i++) {
			Element o = (Element) overlays.item(i);
			if (!o.getAttribute("flow-name").startsWith(BalloonOverlays.OVERLAY_PREFIX)) continue;
			for (double[] e : boxEdges(o)) lefts.add(e[0]);
		}
		assertEquals(lefts.toString(), 2, lefts.size());
		java.util.Collections.sort(lefts);
		assertEquals(lefts.toString(), 547.16 + BalloonOverlays.BOX_LEFT, lefts.get(0), 1e-9);
		assertEquals(lefts.toString(), 583.16 + BalloonOverlays.BOX_LEFT, lefts.get(1), 1e-9);
	}

	/**
	 * Past the law's range the scale is held and the box widened with the pane, to 2.64 short of the page's right edge,
	 * on both targets (gold-n9's rm-288: 609.36 on Letter); its left as usual.
	 */
	@Test
	public void aHeldScaleWidensTheBox() throws Exception {
		String held = fo(para(w("0-start") + "<fo:inline>words</fo:inline>" + w("0-end") + w("0-ref")))
				.replace("docx4j:paint-transform=\"0.76 0 94.56\"", "docx4j:paint-transform=\"1 0 0\"")
				.replace("docx4j:markup-pane=\"547.16 0.03947368 259.54 792.25\"",
						"docx4j:markup-pane=\"331.16 0.03 280.84 792.19\" docx4j:markup-right-margin=\"288pt\"");
		for (Target target : Target.values()) {
			BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "Note." } }),
					target, Arrays.asList(0), held);
			Document doc = parse(plan.apply(held, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 72, 200, 215.9),
					new Anchor(CommentMarkers.endId(0), 0, 0, 110, 200, 215.9)), heights(plan.lineHeight, 1)));
			List<double[]> boxes = boxEdges(doc.getDocumentElement());
			assertEquals(target.toString(), 1, boxes.size());
			assertEquals(target.toString(), 612 - 2.64, boxes.get(0)[1], 1e-9);
			// the left: Windows' 24.04 into the pane; the Mac's round((W - mr) 300/72 + 129) units
			assertEquals(target.toString(), target == Target.MAC ? 1479 * 0.24 : 331.16 + BalloonOverlays.BOX_LEFT,
					boxes.get(0)[0], 1e-9);
		}
	}

	/** The overlay is the page's static content, named by its index, before the flow. */
	@Test
	public void theOverlayIsItsPagesStaticContentBeforeTheFlow() throws Exception {
		String fo = fo(para(w("0-start") + "<fo:inline>words</fo:inline>" + w("0-end") + w("0-ref")));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "Note." } }),
				Target.WINDOWS, Arrays.asList(0), fo);
		Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 2, 0, 72, 200, 215.9),
				new Anchor(CommentMarkers.endId(0), 2, 0, 110, 200, 215.9)), heights(plan.lineHeight, 1)));
		Element ps = (Element) doc.getElementsByTagNameNS(FO_NS, "page-sequence").item(0);
		Element first = null;
		for (org.w3c.dom.Node n = ps.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) {
				first = (Element) n;
				break;
			}
		}
		assertNotNull(first);
		assertEquals("static-content", first.getLocalName());
		assertEquals("docx4j-overlay-2", first.getAttribute("flow-name"));
	}

	/** The range's inlines take the balloon's tint; those outside it don't. */
	@Test
	public void theRangeIsTinted() throws Exception {
		String fo = fo(para("<fo:inline>before </fo:inline>" + w("0-start") + "<fo:inline>tinted</fo:inline>"
				+ w("0-end") + "<fo:inline> after</fo:inline>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "Note." } }),
				Target.WINDOWS, Arrays.asList(0), fo);
		Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 100, 113.84, 129.7),
				new Anchor(CommentMarkers.endId(0), 0, 0, 140, 113.84, 129.7)), heights(plan.lineHeight, 1)));
		NodeList inlines = doc.getElementsByTagNameNS(FO_NS, "inline");
		int tinted = 0;
		for (int i = 0; i < inlines.getLength(); i++) {
			Element e = (Element) inlines.item(i);
			if (e.getTextContent().equals("tinted")) {
				assertEquals("#F8DCDD", e.getAttribute("background-color"));
				tinted++;
			} else if (e.getTextContent().equals("before ") || e.getTextContent().equals(" after")) {
				assertEquals("", e.getAttribute("background-color"));
			}
		}
		assertEquals(1, tinted);
	}

	/** gold-n3's reply-dead-parent: the reply's end shares its parent's, and its box stacks under the parent's,
	 *  1.1 apart on paper, whatever the order the references come in. */
	@Test
	public void aReplySharingItsParentsEndStacksUnderIt() throws Exception {
		String fo = fo(para(w("0-start") + w("1-start") + "<fo:inline>range</fo:inline>" + w("0-end") + w("1-end")));
		WordprocessingMLPackage pkg = pkg(new String[][] { { "0", "Alice", "AP", "Parent." },
				{ "1", "Bob", "BP", "Reply." } });
		org.docx4j.openpackaging.parts.WordprocessingML.CommentsExtendedPart xp
				= new org.docx4j.openpackaging.parts.WordprocessingML.CommentsExtendedPart();
		org.docx4j.w15.CTCommentsEx ex = new org.docx4j.w15.CTCommentsEx();
		org.docx4j.w15.CTCommentEx reply = new org.docx4j.w15.CTCommentEx();
		reply.setParaId("00000001");
		reply.setParaIdParent("00000000");
		ex.getCommentEx().add(reply);
		xp.setJaxbElement(ex);
		pkg.getMainDocumentPart().addTargetPart(xp);
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg, Target.WINDOWS, Arrays.asList(1, 0), fo);
		Anchor end = new Anchor(CommentMarkers.endId(0), 0, 0, 140, 206.0, 221.9);
		Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 72, 182, 197.9),
				new Anchor(CommentMarkers.startId(1), 0, 0, 72, 182, 197.9), end,
				new Anchor(CommentMarkers.endId(1), 0, 0, 140, 206.0, 221.9)), heights(plan.lineHeight, 1, 1)));
		List<double[]> boxes = boxes(doc);
		assertEquals(2, boxes.size());
		assertEquals(206.0, boxes.get(0)[1], 0.001);
		// a one-line pitch of Segoe UI over Aptos: gold-n8's aptos-letter, 13.494 on paper
		assertEquals(206.0 + 13.494 / 0.76, boxes.get(1)[1], 0.01);
		// the parent's box first, though the reply was referenced first ([BP1R2], then [AP2])
		String text = doc.getDocumentElement().getTextContent();
		assertTrue(text, text.indexOf("Commented [AP2]") >= 0 && text.indexOf("Commented [AP2]") < text.indexOf("Commented [BP1R2]"));
	}

	/** gold-n5's cell-to-body: the end is gone (a range ending straight after a table); the start stands in. */
	@Test
	public void withNoEndTheBoxStandsOnTheStart() throws Exception {
		String fo = fo(para(w("0-start") + "<fo:inline>cell text</fo:inline>") + para(w("0-ref") + "<fo:inline>after</fo:inline>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "Note." } }),
				Target.WINDOWS, Arrays.asList(0), fo);
		Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 59, 113.84, 129.7),
				new Anchor(CommentMarkers.refId(0), 0, 0, 54, 166.6, 182.5)), heights(plan.lineHeight, 1)));
		assertEquals(113.84, boxes(doc).get(0)[1], 0.001);
	}

	/** gold-n5's cell-to-body (CR-100 phase 3): a range ending straight after a table still has its "[" and its tint,
	 *  from its start to the table's end, where CommentMarkers left its tint end; the balloon stands on the start. */
	@Test
	public void aDeadRangeKeepsItsOpeningBracketAndTintToTheTablesEnd() throws Exception {
		String fo = fo(para(w("0-start") + "<fo:inline>cell text</fo:inline>")
				+ para("<fo:inline>other cell</fo:inline><fo:wrapper id=\"" + CommentMarkers.tintEndId(0) + "\"/>")
				+ para(w("0-ref") + "<fo:inline>after</fo:inline>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "Note." } }),
				Target.WINDOWS, Arrays.asList(0), fo);
		Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 59, 113.84, 129.7),
				new Anchor(CommentMarkers.refId(0), 0, 0, 54, 166.6, 182.5)), heights(plan.lineHeight, 1)));
		assertEquals(113.84, boxes(doc).get(0)[1], 0.001);
		NodeList inlines = doc.getElementsByTagNameNS(FO_NS, "inline");
		for (int i = 0; i < inlines.getLength(); i++) {
			Element e = (Element) inlines.item(i);
			String t = e.getTextContent();
			if (t.equals("cell text") || t.equals("other cell")) assertEquals(t, "#F8DCDD", e.getAttribute("background-color"));
			if (t.equals("after")) assertEquals(t, "", e.getAttribute("background-color"));
		}
		// one bracket, the opening one, at the start, in the ink
		NodeList paths = doc.getElementsByTagNameNS("http://www.w3.org/2000/svg", "path");
		assertEquals(1, paths.getLength());
		Element bracket = (Element) paths.item(0);
		assertEquals("#D13438", bracket.getAttribute("stroke"));
		assertTrue(bracket.getAttribute("d"), bracket.getAttribute("d").startsWith("M " + BalloonOverlays.num(59 + BalloonOverlays.SERIF)));
	}

	/** The tint each inline takes, by its text. */
	private static Map<String, String> tints(Document doc) {
		Map<String, String> out = new java.util.LinkedHashMap<>();
		NodeList inlines = doc.getElementsByTagNameNS(FO_NS, "inline");
		for (int i = 0; i < inlines.getLength(); i++) {
			Element e = (Element) inlines.item(i);
			if (e.getElementsByTagNameNS(FO_NS, "inline").getLength() == 0) out.put(e.getTextContent(), e.getAttribute("background-color"));
		}
		return out;
	}

	/** gold-n10's overlap f, three ranges nested: the outer's tint shows until the innermost ends; then the middle's,
	 *  which started last of those still open; then the outer's. And c: two ranges starting together, the later in the
	 *  balloons' order's start written first; the earlier's tint shows until it ends. */
	@Test
	public void overlappingTintsAreDrawnAsWordDrawsThem() throws Exception {
		String fo = fo(para("<fo:inline>f: </fo:inline>" + w("0-start") + "<fo:inline>one </fo:inline>" + w("1-start")
				+ "<fo:inline>two </fo:inline>" + w("2-start") + "<fo:inline>three</fo:inline>" + w("2-end")
				+ "<fo:inline> two-b</fo:inline>" + w("1-end") + "<fo:inline> one-b</fo:inline>" + w("0-end"))
				+ para("<fo:inline>c: </fo:inline>" + w("4-start") + w("3-start") + "<fo:inline>shared start</fo:inline>"
						+ w("3-end") + "<fo:inline> longer</fo:inline>" + w("4-end")));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "one" },
				{ "1", "Bob", "BP", "two" }, { "2", "Carol", "CP", "three" }, { "3", "Alice", "AP", "short" },
				{ "4", "Bob", "BP", "long" } }), Target.WINDOWS, Arrays.asList(2, 1, 0, 3, 4), fo);
		List<Anchor> as = new ArrayList<>();
		for (int c = 0; c <= 4; c++) {
			double top = c < 3 ? 113.84 : 129.7;
			as.add(new Anchor(CommentMarkers.startId(c), 0, 0, 72 + c, top, top + 15.9));
			as.add(new Anchor(CommentMarkers.endId(c), 0, 0, 140 + c, top, top + 15.9));
		}
		Document doc = parse(plan.apply(fo, anchors(as.toArray(new Anchor[0])), heights(plan.lineHeight, 1, 1, 1, 1, 1)));
		Map<String, String> t = tints(doc);
		String alice = "#F8DCDD", bob = "#D5EDFF";
		assertEquals("", t.get("f: "));
		assertEquals(alice, t.get("one "));
		assertEquals(alice, t.get("two "));
		assertEquals(alice, t.get("three"));
		assertEquals(bob, t.get(" two-b"));
		assertEquals(alice, t.get(" one-b"));
		assertEquals(alice, t.get("shared start"));
		assertEquals(bob, t.get(" longer"));
	}

	/** gold-n10's resolved-mix: a run's theme colour through the document's theme, its underline and its highlight
	 *  (the highlight not faded with a resolved comment). */
	@Test
	public void aRunsUnderlineAndHighlightAreDrawn() throws Exception {
		String fo = fo(para(w("0-start") + "<fo:inline>a</fo:inline>" + w("0-end")));
		WordprocessingMLPackage pkg = pkg(new String[][] { { "0", "Alice", "AP", "Plain " } });
		org.docx4j.wml.P p = (org.docx4j.wml.P) pkg.getMainDocumentPart().getCommentsPart().getContents().getComment().get(0)
				.getContent().get(0);
		p.getContent().add(org.docx4j.XmlUtils.unmarshalString("<w:r xmlns:w=\"http://schemas.openxmlformats.org/"
				+ "wordprocessingml/2006/main\"><w:rPr><w:u w:val=\"single\"/></w:rPr><w:t xml:space=\"preserve\">under </w:t></w:r>"));
		p.getContent().add(org.docx4j.XmlUtils.unmarshalString("<w:r xmlns:w=\"http://schemas.openxmlformats.org/"
				+ "wordprocessingml/2006/main\"><w:rPr><w:highlight w:val=\"yellow\"/></w:rPr><w:t>lit</w:t></w:r>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg, Target.WINDOWS, Arrays.asList(0), fo);
		Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 72, 113.84, 129.7),
				new Anchor(CommentMarkers.endId(0), 0, 0, 80, 113.84, 129.7)), heights(plan.lineHeight, 1)));
		NodeList inlines = doc.getElementsByTagNameNS(FO_NS, "inline");
		boolean under = false, lit = false;
		for (int i = 0; i < inlines.getLength(); i++) {
			Element e = (Element) inlines.item(i);
			if (e.getTextContent().equals("under ")) under = "underline".equals(e.getAttribute("text-decoration"));
			if (e.getTextContent().equals("lit")) lit = "#FFFF00".equals(e.getAttribute("background-color"));
		}
		assertTrue(under);
		assertTrue(lit);
	}

	/** gold-n10's revisions: the main document's revision authors, in body order, each once. */
	@Test
	public void revisionAuthorsInBodyOrder() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		String w = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
		pkg.getMainDocumentPart().getContent().add(org.docx4j.XmlUtils.unmarshalString("<w:p " + w + "><w:ins w:id=\"1\""
				+ " w:author=\"Rev One\"><w:r><w:t>a</w:t></w:r></w:ins><w:del w:id=\"2\" w:author=\"Rev &amp; Two\"><w:r>"
				+ "<w:delText>b</w:delText></w:r></w:del><w:ins w:id=\"3\" w:author=\"Rev One\"><w:r><w:t>c</w:t></w:r></w:ins>"
				+ "<w:r><w:rPr><w:b/><w:rPrChange w:id=\"4\" w:author=\"Rev Three\"><w:rPr/></w:rPrChange></w:rPr><w:t>d</w:t>"
				+ "</w:r></w:p>"));
		assertEquals(Arrays.asList("Rev One", "Rev & Two", "Rev Three"),
				BalloonOverlays.revisionAuthors(pkg.getMainDocumentPart()));
		assertFalse(BalloonOverlays.hasPeoplePart(pkg));
	}

	/** The 118's 409867707c (CR-100 phase 3): a picture in the range; Word tints its box. */
	@Test
	public void aPictureInTheRangeIsTinted() throws Exception {
		String fo = fo(para(w("0-start") + "<fo:inline><fo:external-graphic src=\"x.png\" content-width=\"96pt\"/>" + w("0-end")
				+ "</fo:inline>" + w("0-ref") + "<fo:inline>after</fo:inline>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "Note." } }),
				Target.WINDOWS, Arrays.asList(0), fo);
		Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 196, 113.84, 210),
				new Anchor(CommentMarkers.endId(0), 0, 0, 292, 113.84, 210)), heights(plan.lineHeight, 1)));
		Element graphic = (Element) doc.getElementsByTagNameNS(FO_NS, "external-graphic").item(0);
		assertEquals("#F8DCDD", graphic.getAttribute("background-color"));
	}

	/** The 118's 29e129626a and 409867707c (CR-100 phase 3): Word draws a run's own colour in the balloon, faded with
	 *  a resolved comment (0563C1 to B3D8FD); auto and no colour take the balloon's text colour. */
	@Test
	public void aRunsColourIsDrawnAndFadesWhenResolved() throws Exception {
		String fo = fo(para(w("0-start") + "<fo:inline>a</fo:inline>" + w("0-end") + w("1-start") + "<fo:inline>b</fo:inline>"
				+ w("1-end")));
		WordprocessingMLPackage pkg = pkg(new String[][] { { "0", "Alice", "AP", "Plain " }, { "1", "Alice", "AP", "Plain " } });
		ObjectFactory of = new ObjectFactory();
		for (Comments.Comment c : pkg.getMainDocumentPart().getCommentsPart().getContents().getComment()) {
			org.docx4j.wml.P p = (org.docx4j.wml.P) c.getContent().get(0);
			String[][] runs = { { "0563C1", "linked " }, { "auto", "auto" } };
			for (String[] run : runs) {
				org.docx4j.wml.R r = of.createR();
				org.docx4j.wml.RPr rPr = of.createRPr();
				org.docx4j.wml.Color color = of.createColor();
				color.setVal(run[0]);
				rPr.setColor(color);
				r.setRPr(rPr);
				org.docx4j.wml.Text t = of.createText();
				t.setValue(run[1]);
				r.getContent().add(t);
				p.getContent().add(r);
			}
		}
		org.docx4j.openpackaging.parts.WordprocessingML.CommentsExtendedPart xp
				= new org.docx4j.openpackaging.parts.WordprocessingML.CommentsExtendedPart();
		org.docx4j.w15.CTCommentsEx ex = new org.docx4j.w15.CTCommentsEx();
		org.docx4j.w15.CTCommentEx done = new org.docx4j.w15.CTCommentEx();
		done.setParaId("00000001");
		done.setDone("1");
		ex.getCommentEx().add(done);
		xp.setJaxbElement(ex);
		pkg.getMainDocumentPart().addTargetPart(xp);
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg, Target.WINDOWS, Arrays.asList(0, 1), fo);
		Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 72, 113.84, 129.7),
				new Anchor(CommentMarkers.endId(0), 0, 0, 80, 113.84, 129.7),
				new Anchor(CommentMarkers.startId(1), 0, 0, 72, 300, 315.9),
				new Anchor(CommentMarkers.endId(1), 0, 0, 80, 300, 315.9)), heights(plan.lineHeight, 1, 1)));
		List<String> linked = new ArrayList<>(), auto = new ArrayList<>();
		NodeList inlines = doc.getElementsByTagNameNS(FO_NS, "inline");
		for (int i = 0; i < inlines.getLength(); i++) {
			Element e = (Element) inlines.item(i);
			if (e.getTextContent().equals("linked ")) linked.add(e.getAttribute("color"));
			if (e.getTextContent().equals("auto")) auto.add(e.getAttribute("color"));
		}
		assertEquals(Arrays.asList("#0563C1", "#B3D8FD"), linked);
		assertEquals(Arrays.asList("", ""), auto);
	}

	/** The 118's 66dcec3e49: an empty range opening its paragraph, whose end CommentMarkers moved to the paragraph
	 *  before, so that it comes before its start. Word's box stands on the end's line. */
	@Test
	public void anEndBeforeItsStartStandsOnTheEnd() throws Exception {
		String fo = fo(para("<fo:inline>file</fo:inline>" + w("0-end"))
				+ para(w("0-start") + "<fo:inline>" + w("0-ref") + "</fo:inline><fo:inline>next</fo:inline>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "Note." } }),
				Target.WINDOWS, Arrays.asList(0), fo);
		Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 72, 129.7, 145.6),
				new Anchor(CommentMarkers.endId(0), 0, 0, 101, 113.84, 129.7),
				new Anchor(CommentMarkers.refId(0), 0, 0, 72, 129.7, 145.6)), heights(plan.lineHeight, 1)));
		assertEquals("on the end's line", 113.84, boxes(doc).get(0)[1], 0.001);
	}

	/** The 118's 0edc50c464: a comment ending with an empty paragraph is two lines tall in Word; the empty paragraph
	 *  is a line in the measuring layout (a zero-width space alone gave FOP none). */
	@Test
	public void anEmptyParagraphIsALineOfTheBalloon() throws Exception {
		String fo = fo(para("<fo:inline>text</fo:inline>"));
		WordprocessingMLPackage pkg = pkg(new String[][] { { "0", "Alice", "AP", "ugabuga" } });
		pkg.getMainDocumentPart().getCommentsPart().getContents().getComment().get(0).getContent()
				.add(new ObjectFactory().createP());
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg, Target.WINDOWS, Arrays.asList(0), fo);
		Document doc = parse(plan.measuringFo());
		Element balloon = null;
		NodeList blocks = doc.getElementsByTagNameNS(FO_NS, "block");
		for (int i = 0; i < blocks.getLength(); i++) {
			if ("docx4j-balloon-0".equals(((Element) blocks.item(i)).getAttribute("id"))) balloon = (Element) blocks.item(i);
		}
		assertNotNull(balloon);
		NodeList paras = balloon.getElementsByTagNameNS(FO_NS, "block");
		assertEquals(2, paras.getLength());
		assertEquals(" ", paras.item(1).getTextContent());
	}

	/** No anchor reported: no balloon, and the FO otherwise as it was. */
	@Test
	public void noAnchorNoBalloon() throws Exception {
		String fo = fo(para("<fo:inline>text</fo:inline>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "Note." } }),
				Target.WINDOWS, Arrays.asList(0), fo);
		Document doc = parse(plan.apply(fo, anchors(), heights(plan.lineHeight, 1)));
		assertEquals(0, doc.getElementsByTagNameNS(FO_NS, "static-content").getLength());
	}

	@Test
	public void lengths() {
		assertEquals(792, BalloonOverlays.length("11in"), 1e-9);
		assertEquals(72, BalloonOverlays.length("25.4mm"), 1e-9);
		assertEquals(35.4, BalloonOverlays.length("35.4pt"), 1e-9);
		assertEquals(0, BalloonOverlays.length("0mm"), 1e-9);
	}

	/** The measuring layout: one block a balloon, each on its own page, at the text's width. */
	@Test
	public void theMeasuringLayoutHasABlockABalloon() throws Exception {
		String fo = fo(para("<fo:inline>text</fo:inline>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "One." },
				{ "1", "Alice", "AP", "Two." } }), Target.WINDOWS, Arrays.asList(0, 1), fo);
		Document doc = parse(plan.measuringFo());
		NodeList blocks = doc.getElementsByTagNameNS(FO_NS, "block");
		List<String> ids = new ArrayList<>();
		for (int i = 0; i < blocks.getLength(); i++) {
			String id = ((Element) blocks.item(i)).getAttribute("id");
			if (!id.isEmpty()) ids.add(id);
		}
		assertEquals(Arrays.asList("docx4j-balloon-0", "docx4j-balloon-1"), ids);
		Element spm = (Element) doc.getElementsByTagNameNS(FO_NS, "simple-page-master").item(0);
		assertEquals(BalloonOverlays.num(plan.textWidth) + "pt", spm.getAttribute("page-width"));
	}

	@Test
	public void wordStarts() {
		assertEquals("[0, 3, 7]", Arrays.toString(BalloonOverlays.wordStarts("C1 C2  C3")));
		assertEquals("[0]", Arrays.toString(BalloonOverlays.wordStarts("")));
		assertEquals("[0, 1]", Arrays.toString(BalloonOverlays.wordStarts(" lead")));
	}

	/** gold-n4: a cut balloon shows the label and the words of its kept lines, as the measuring layout broke them;
	 *  where a word's line wasn't reported, all its text (the overlay's clip hides the rest). */
	@Test
	public void aCutBalloonKeepsTheWordsOfItsShownLines() throws Exception {
		String fo = fo(para("<fo:inline>text</fo:inline>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP",
				"w0 w1 w2 w3 w4 w5" } }), Target.WINDOWS, Arrays.asList(0), fo);
		double lh = plan.lineHeight;
		AnchorPositions heights = heights(lh, 2);
		for (int i = 0; i < 6; i++) {
			double top = i < 3 ? 0 : lh;
			heights.put(new Anchor(BalloonOverlays.wordId(0, 0, i), 0, 0, 10 * i, top, top + lh));
		}
		BalloonOverlays.Item item = plan.items.get(0);
		assertEquals(Arrays.asList("w0 w1 w2"), plan.kept(item, 1, heights));
		assertEquals(Arrays.asList("w0 w1 w2 w3 w4 w5"), plan.kept(item, 2, heights));
		assertEquals(item.paragraphs, plan.kept(item, 1, heights(lh, 2)));
		// the measuring layout carries the words' anchors
		String measuring = plan.measuringFo();
		assertTrue(measuring, measuring.contains("id=\"" + BalloonOverlays.wordId(0, 0, 5) + "\""));
	}

	/** gold-n4's huge-top: a balloon taller than the band is cut, its "..." box at the box's foot and right edge. */
	@Test
	public void theDotsBoxStandsAtTheCutBoxsFootAndRightEdge() throws Exception {
		String fo = fo(para(w("0-start") + "<fo:inline>words</fo:inline>" + w("0-end") + w("0-ref")));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "Long." } }),
				Target.WINDOWS, Arrays.asList(0), fo);
		Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 72, 72, 87.9),
				new Anchor(CommentMarkers.endId(0), 0, 0, 110, 72, 87.9)), heights(plan.lineHeight, 200)));
		double[] box = boxes(doc).get(0);
		Element dots = null;
		NodeList rects = doc.getElementsByTagNameNS("http://www.w3.org/2000/svg", "rect");
		for (int i = 0; i < rects.getLength(); i++) {
			Element r = (Element) rects.item(i);
			if (Math.abs(Double.parseDouble(r.getAttribute("width")) - BalloonOverlays.DOTS_W) < 0.01) dots = r;
		}
		assertNotNull("a cut balloon", dots);
		assertEquals("flush right", box[0] + 232.9, Double.parseDouble(dots.getAttribute("x")) + BalloonOverlays.DOTS_W,
				0.01);
		assertEquals("at the foot", box[1] + box[2], Double.parseDouble(dots.getAttribute("y"))
				+ Double.parseDouble(dots.getAttribute("height")), 0.01);
	}

	/**
	 * gold-n8's stacks of one-line balloons on Letter at k 0.76: the pitch is the pad, the first line's extra (the
	 * label's ascent over the text's) and the text face's single line at the style's size. The faces' Word metrics
	 * (ascent with external leading, single line), the size, and Word's mean one-line pitch on paper.
	 */
	@Test
	public void aOneLinePitchIsTheTextsLineAndTheLabelsAscentOverIt() {
		double[][] cases = {
			// label ascent, text ascent, text line, size, Word's pitch on paper
			{ 1.0791, 0.9390, 1.2207, 9, 13.494 }, // Segoe UI over Aptos
			{ 1.0791, 0.9521, 1.2207, 9, 13.398 }, // Segoe UI over Calibri
			{ 1.0791, 0.9336, 1.1499, 9, 13.041 }, // Segoe UI over Times New Roman
			{ 1.0791, 0.9380, 1.1499, 9, 13.017 }, // Segoe UI over Arial
			{ 1.0791, 0.9502, 1.1724, 9, 13.081 }, // Segoe UI over Cambria
			{ 0.9380, 0.9521, 1.2207, 9, 12.534 }, // Arial over Calibri: the label's ascent doesn't count
			{ 0.9336, 0.9521, 1.2207, 9, 12.534 }, // Times New Roman over Calibri
			{ 1.0005, 0.9521, 1.2207, 8, 11.900 }, // Tahoma 8pt over Calibri
		};
		for (double[] c : cases) {
			double pitch = (BalloonOverlays.PITCH_PAD + BalloonOverlays.firstExtra(c[0], c[1], c[3]) + c[2] * c[3]) * 0.76;
			assertEquals(java.util.Arrays.toString(c), c[4], pitch, 0.02);
		}
	}

	/** A comment paragraph as Word writes it. */
	private static org.docx4j.wml.P wml(String xml) throws Exception {
		return (org.docx4j.wml.P) org.docx4j.XmlUtils.unmarshalString("<w:p xmlns:w=\"http://schemas.openxmlformats.org/"
				+ "wordprocessingml/2006/main\">" + xml + "</w:p>");
	}

	/** Fable's review: a field's instruction, deleted text and a deletion's runs aren't drawn; a field's result, a
	 *  hyperlink's and an insertion's runs are; a w:br breaks the line. */
	@Test
	public void aBalloonDrawsWhatWordShows() throws Exception {
		org.docx4j.wml.P p = wml("<w:r><w:t xml:space=\"preserve\">See </w:t></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> HYPERLINK "
				+ "\"mailto:a@example.org\" </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>"
				+ "<w:r><w:t>@Alice</w:t></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r>"
				+ "<w:del w:id=\"1\" w:author=\"x\"><w:r><w:delText>gone</w:delText></w:r></w:del>"
				+ "<w:ins w:id=\"2\" w:author=\"x\"><w:r><w:t xml:space=\"preserve\"> now</w:t></w:r></w:ins>"
				+ "<w:hyperlink><w:r><w:t xml:space=\"preserve\"> linked</w:t></w:r></w:hyperlink>"
				+ "<w:r><w:br/><w:t>next</w:t></w:r>");
		assertEquals("See @Alice now linked\nnext", BalloonOverlays.text(p));
	}

	/** Fable's review: Word knows its comment styles by their names; a localised Word writes its own ids. */
	@Test
	public void theCommentStylesAreFoundByName() throws Exception {
		org.docx4j.wml.Styles styles = new org.docx4j.wml.Styles();
		for (String[] st : new String[][] { { "Sprechblasentext", "Balloon Text" }, { "Kommentartext", "annotation text" } }) {
			org.docx4j.wml.Style s = new org.docx4j.wml.Style();
			s.setStyleId(st[0]);
			org.docx4j.wml.Style.Name n = new org.docx4j.wml.Style.Name();
			n.setVal(st[1]);
			s.setName(n);
			styles.getStyle().add(s);
		}
		assertEquals("Sprechblasentext", BalloonOverlays.styleId(styles, "Balloon Text", "BalloonText"));
		assertEquals("Kommentartext", BalloonOverlays.styleId(styles, "annotation text", "CommentText"));
		assertEquals(null, BalloonOverlays.styleId(new org.docx4j.wml.Styles(), "Balloon Text", "BalloonText"));
	}

	/** A paragraph's segments: each word and each span begins one. */
	@Test
	public void segmentsBeginAtWordsAndSpans() {
		List<BalloonOverlays.Span> spans = Arrays.asList(new BalloonOverlays.Span("C1 one ", null),
				new BalloonOverlays.Span("Verdana", "Verdana"), new BalloonOverlays.Span(" word", null));
		int[][] segs = BalloonOverlays.segments(spans);
		StringBuilder sb = new StringBuilder();
		for (int[] s : segs) sb.append(s[0]).append('/').append(s[1]).append(' ');
		assertEquals("0/0 3/0 7/1 14/2 15/2 ", sb.toString());
	}

	/** 115a9fa36c and gold-n9's line2: each line's height is the greatest ascent and descent of the faces on it, so a
	 *  line holding a Verdana word is Verdana's height, and the others the text's. */
	@Test
	public void eachLineIsAsTallAsTheFacesOnIt() throws Exception {
		String fo = fo(para("<fo:inline>text</fo:inline>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "x" } }),
				Target.WINDOWS, Arrays.asList(0), fo);
		BalloonOverlays.Item base = plan.items.get(0);
		List<List<BalloonOverlays.Span>> spans = new ArrayList<>();
		spans.add(Arrays.asList(new BalloonOverlays.Span("a b ", null), new BalloonOverlays.Span("V", "Verdana"),
				new BalloonOverlays.Span(" c", null)));
		BalloonOverlays.Item item = new BalloonOverlays.Item(base.balloon, Arrays.asList("a b V c"), spans, null);
		plan.faces.put("Verdana", new BalloonOverlays.Face("Verdana", null, 1.0054, 0.2104));
		double lh = plan.lineHeight;
		AnchorPositions heights = heights(lh, 3);
		// segments: "a ", "b ", "V", " ", "c"; lines: a | b V | c
		double[] tops = { 0, 10, 10, 10, 20 };
		for (int i = 0; i < tops.length; i++) heights.put(new Anchor(BalloonOverlays.wordId(0, 0, i), 0, 0, i, tops[i], tops[i] + 10));
		BalloonOverlays.Lines lines = plan.lines(item, heights);
		assertNotNull(lines);
		assertEquals(3, lines.heights.length);
		assertEquals(plan.defaultFace.line() * plan.sizePt, lines.heights[0], 1e-9);
		assertEquals(Math.max(1.0054, plan.defaultFace.ascent) * plan.sizePt + Math.max(0.2104, plan.defaultFace.descent)
				* plan.sizePt, lines.heights[1], 1e-9);
		assertEquals(plan.defaultFace.line() * plan.sizePt, lines.heights[2], 1e-9);
		// cut after one line: "a"
		assertEquals(Arrays.asList(Arrays.asList("a")), texts(plan.keptSpans(item, plan.cut(item, 1, lines))));
	}

	private static List<List<String>> texts(List<List<BalloonOverlays.Span>> spans) {
		List<List<String>> out = new ArrayList<>();
		for (List<BalloonOverlays.Span> sp : spans) {
			List<String> t = new ArrayList<>();
			for (BalloonOverlays.Span s : sp) t.add(s.text);
			out.add(t);
		}
		return out;
	}

	/** Fable's review: the tint stays in the range's own text, not a footnote's body or a float inside it. */
	@Test
	public void theTintStaysOutOfAFootnotesBody() throws Exception {
		String fo = fo(para(w("0-start") + "<fo:inline>tinted</fo:inline><fo:footnote><fo:inline>1</fo:inline>"
				+ "<fo:footnote-body><fo:block><fo:inline>the note</fo:inline></fo:block></fo:footnote-body></fo:footnote>"
				+ w("0-end")));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "Note." } }),
				Target.WINDOWS, Arrays.asList(0), fo);
		Document doc = parse(plan.apply(fo, anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 100, 113.84, 129.7),
				new Anchor(CommentMarkers.endId(0), 0, 0, 140, 113.84, 129.7)), heights(plan.lineHeight, 1)));
		NodeList inlines = doc.getElementsByTagNameNS(FO_NS, "inline");
		for (int i = 0; i < inlines.getLength(); i++) {
			Element e = (Element) inlines.item(i);
			if (e.getTextContent().equals("the note")) assertEquals("", e.getAttribute("background-color"));
			if (e.getTextContent().equals("tinted") || e.getTextContent().equals("1")) {
				assertEquals("#F8DCDD", e.getAttribute("background-color"));
			}
		}
	}

	/** Fable's review: an anchor reported with no line (a block's report) stands on its block's top, and one with no
	 *  position at all gets no balloon, the rest still drawn. */
	@Test
	public void anAnchorWithoutALineStillPlacesOrIsLeftOut() throws Exception {
		String fo = fo(para(w("0-start") + "<fo:inline>words</fo:inline>" + w("0-end") + w("1-start") + w("1-end")));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP", "One." },
				{ "1", "Alice", "AP", "Two." } }), Target.WINDOWS, Arrays.asList(0, 1), fo);
		// the fork's report for a marker among blocks: kind block, the block's left edge, top and bottom
		java.util.Map<String, Object> m = new java.util.HashMap<>();
		m.put("id", CommentMarkers.endId(0));
		m.put("kind", "block");
		m.put("page-index", 0);
		m.put("page-sequence", 0);
		m.put("x", 72.0);
		m.put("top", 300.0);
		m.put("bottom", 320.0);
		AnchorPositions as = anchors(new Anchor(CommentMarkers.startId(0), 0, 0, 72, 200, 215.9));
		as.put(new Anchor(m));
		as.put(new Anchor(CommentMarkers.startId(1), 0, 0, Double.NaN, Double.NaN, Double.NaN));
		as.put(new Anchor(CommentMarkers.endId(1), 0, 0, Double.NaN, Double.NaN, Double.NaN));
		Document doc = parse(plan.apply(fo, as, heights(plan.lineHeight, 1, 1)));
		List<double[]> boxes = boxes(doc);
		assertEquals(1, boxes.size());
		assertEquals(300, boxes.get(0)[1], 0.001);
	}

	/** 29e129626a's WW2R1: a URL broken across lines starts no segment on its second line; the lines are still
	 *  counted, from the gap to the next line reported and to the balloon's foot. */
	@Test
	public void aWordBrokenAcrossLinesKeepsItsLines() throws Exception {
		String fo = fo(para("<fo:inline>text</fo:inline>"));
		BalloonOverlays.Plan plan = new BalloonOverlays.Plan(pkg(new String[][] { { "0", "Alice", "AP",
				"See https://example.org/a-very-long-address-broken-across-two-lines then" } }), Target.WINDOWS,
				Arrays.asList(0), fo);
		BalloonOverlays.Item item = plan.items.get(0);
		double lh = plan.lineHeight;
		// "See " on line 0 with the URL's start, the URL runs on over line 1, "then" on line 2; the foot after line 3
		AnchorPositions heights = new AnchorPositions(BalloonOverlays.BALLOON_ID_PREFIX);
		heights.put(Anchor.block(BalloonOverlays.BALLOON_ID_PREFIX + 0, 0, 0, 4 * lh));
		heights.put(new Anchor(BalloonOverlays.wordId(0, 0, 0), 0, 0, 0, 0, lh));
		heights.put(new Anchor(BalloonOverlays.wordId(0, 0, 1), 0, 0, 20, 0, lh));
		heights.put(new Anchor(BalloonOverlays.wordId(0, 0, 2), 0, 0, 0, 2 * lh, 3 * lh));
		BalloonOverlays.Lines lines = plan.lines(item, heights);
		assertEquals(4, lines.heights.length);
		assertEquals(2, lines.lineOf[0][2]);
		// cut after two lines: "See" and the URL, whose second line is shown
		assertEquals(Arrays.asList("See https://example.org/a-very-long-address-broken-across-two-lines"),
				plan.kept(item, 2, heights));
	}
}
