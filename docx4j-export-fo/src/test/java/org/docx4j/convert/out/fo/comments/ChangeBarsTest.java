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
import static org.junit.Assert.assertTrue;

import java.io.StringReader;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.docx4j.convert.out.fo.comments.AnchorPositions.Anchor;
import org.docx4j.convert.out.fo.comments.ChangeBars.Bar;
import org.docx4j.convert.out.fo.comments.MarkupGeometry.Target;
import org.junit.Test;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

/**
 * The bar Word draws beside each line a tracked change touches (docx4j CR-100 phase 7), from the markers' reported
 * lines. Word's figures are from its PDFs of the revision-mark probes: Word for Windows 16.0.20326.20440 (bridge round
 * gold-n11, each probe in a newly launched Word) and Word for Mac 16.115.3 (run mac-run1); where they differ the
 * constant says whose it is. Lines here are 15.84pt, Word's for 12pt Liberation Serif at 1.15, the first of a page
 * with 1in margins at 72.
 */
public class ChangeBarsTest {

	private static final String FO = "http://www.w3.org/1999/XSL/Format";

	/** A one-sequence FO: Letter with these side margins, its flow these blocks. */
	private static Document fo(double left, double right, int columns, String blocks) throws Exception {
		String s = "<fo:root xmlns:fo=\"" + FO + "\"><fo:layout-master-set><fo:simple-page-master master-name=\"m\" page-width=\"612pt\" "
				+ "page-height=\"792pt\" margin-left=\"" + left + "pt\" margin-right=\"" + right + "pt\" margin-top=\"72pt\" "
				+ "margin-bottom=\"72pt\"><fo:region-body column-count=\"" + columns + "\"/></fo:simple-page-master>"
				+ "</fo:layout-master-set><fo:page-sequence master-reference=\"m\"><fo:flow flow-name=\"xsl-region-body\">" + blocks
				+ "</fo:flow></fo:page-sequence></fo:root>";
		DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
		f.setNamespaceAware(true);
		return f.newDocumentBuilder().parse(new InputSource(new StringReader(s)));
	}

	private static String w(String id) {
		return "<fo:wrapper id=\"docx4j-revision-" + id + "\"/>";
	}

	/** Paragraph {@code p}: "text [change n] text", with this space before and after. */
	private static String para(int p, int n, double before, double after) {
		return "<fo:block space-before=\"" + before + "pt\" space-after=\"" + after + "pt\">" + w("p" + p + "-start") + "text "
				+ w(n + "-start") + "<fo:inline>changed</fo:inline>" + w(n + "-end") + " text." + w("p" + p + "-end") + "</fo:block>";
	}

	private static AnchorPositions anchors(Anchor... as) {
		AnchorPositions p = new AnchorPositions(ChangeBars.ID_PREFIX);
		for (Anchor a : as) p.put(a);
		return p;
	}

	/** A marker on the line from {@code top}, 15.84 tall. */
	private static Anchor at(String id, int page, double top) {
		return new Anchor("docx4j-revision-" + id, page, 0, 100, top, top + 15.84);
	}

	/** A one-line paragraph with a change, on the line from {@code top}. */
	private static Anchor[] oneLine(int p, int n, int page, double top) {
		return new Anchor[] { at("p" + p + "-start", page, top), at(n + "-start", page, top), at(n + "-end", page, top),
			at("p" + p + "-end", page, top) };
	}

	private static Anchor[] all(Anchor[]... groups) {
		java.util.List<Anchor> out = new java.util.ArrayList<>();
		for (Anchor[] g : groups) out.addAll(java.util.Arrays.asList(g));
		return out.toArray(new Anchor[0]);
	}

	/** lone-del: x 36.000 to 36.720 (the Mac's; Windows' 36.024 with its device offset), one line 15.84 tall. */
	@Test
	public void aChangedLinesBarIsInTheLeftMarginBlackAndALineTall() throws Exception {
		List<Bar> bars = ChangeBars.bars(fo(72, 72, 1, para(0, 0, 0, 0)), anchors(oneLine(0, 0, 0, 97.92)), false, Target.WINDOWS);
		assertEquals(1, bars.size());
		assertEquals(36.0, bars.get(0).x, 1e-6);
		assertEquals(97.92, bars.get(0).top, 1e-6);
		assertEquals(113.76, bars.get(0).bottom, 1e-6);
		assertEquals(0.72, ChangeBars.WIDTH, 0);
	}

	/** bars-margins: left margins of 0.5in, 1in and 2in put the bar at 18, 36 and 108; bars-facing's 1.5in at 72. */
	@Test
	public void theBarIsTheLesserOfHalfAnInchAndHalfTheMarginOutsideTheText() throws Exception {
		double[][] cases = { { 36, 18 }, { 72, 36 }, { 108, 72 }, { 144, 108 } };
		for (double[] c : cases) {
			List<Bar> bars = ChangeBars.bars(fo(c[0], 72, 1, para(0, 0, 0, 0)), anchors(oneLine(0, 0, 0, 97.92)), false,
					Target.WINDOWS);
			assertEquals("left margin " + c[0], c[1], bars.get(0).x, 1e-6);
		}
	}

	/**
	 * bars-mirror and bars-facing (inside 1.5in, outside 0.5in): the bar on the outside, right of the text on pages 1
	 * and 3 (the Mac's 594.00, Windows' 594.24), left on page 2.
	 */
	@Test
	public void onFacingPagesTheBarIsOnTheOutside() throws Exception {
		String blocks = para(0, 0, 0, 0) + para(1, 1, 0, 0);
		Anchor[] as = all(oneLine(0, 0, 0, 97.92), oneLine(1, 1, 1, 72));
		List<Bar> mac = ChangeBars.bars(fo(108, 36, 1, blocks), anchors(as), true, Target.MAC);
		assertEquals(594.0, mac.get(0).x, 1e-6);
		assertEquals(72.0, mac.get(1).x, 1e-6);
		List<Bar> windows = ChangeBars.bars(fo(108, 36, 1, blocks), anchors(as), true, Target.WINDOWS);
		assertEquals(594.24, windows.get(0).x, 1e-6);
		assertEquals(72.0, windows.get(1).x, 1e-6);
		// not facing: both on the left
		List<Bar> plain = ChangeBars.bars(fo(108, 36, 1, blocks), anchors(as), false, Target.WINDOWS);
		assertEquals(72.0, plain.get(0).x, 1e-6);
	}

	/** lone's L1 and L2: two changed lines one after the other share a bar, 97.92 to 129.60; L4 has its own. */
	@Test
	public void barsOfLinesThatTouchAreOne() throws Exception {
		String blocks = para(0, 0, 0, 0) + para(1, 1, 0, 0) + para(2, 2, 0, 0);
		List<Bar> bars = ChangeBars.bars(fo(72, 72, 1, blocks),
				anchors(all(oneLine(0, 0, 0, 97.92), oneLine(1, 1, 0, 113.76), oneLine(2, 2, 0, 145.44))), false, Target.WINDOWS);
		assertEquals(2, bars.size());
		assertEquals(97.92, bars.get(0).top, 1e-6);
		assertEquals(129.60, bars.get(0).bottom, 1e-6);
		assertEquals(145.44, bars.get(1).top, 1e-6);
		assertEquals(161.28, bars.get(1).bottom, 1e-6);
	}

	/**
	 * bars' B3 and B4 (10pt after each) and B14 (24pt before): the bar takes in its paragraph's space after and before,
	 * so the two paragraphs 10pt apart share one; bars-parts' header, whose change isn't last on its line: its line and
	 * 10pt (Word's 25.92 has the 10pt on its device grid, 10.08).
	 */
	@Test
	public void aBarTakesInItsParagraphsSpaceBeforeAndAfter() throws Exception {
		List<Bar> bars = ChangeBars.bars(fo(72, 72, 1, para(0, 0, 0, 10)), anchors(oneLine(0, 0, 0, 35.28)), false, Target.WINDOWS);
		assertEquals(35.28, bars.get(0).top, 1e-6);
		assertEquals(35.28 + 15.84 + 10, bars.get(0).bottom, 1e-6);

		String blocks = para(0, 0, 0, 10) + para(1, 1, 24, 0);
		bars = ChangeBars.bars(fo(72, 72, 1, blocks),
				anchors(all(oneLine(0, 0, 0, 100), oneLine(1, 1, 0, 100 + 15.84 + 10 + 24))), false, Target.WINDOWS);
		assertEquals(1, bars.size());
		assertEquals(100, bars.get(0).top, 1e-6);
		assertEquals(100 + 15.84 + 10 + 24 + 15.84, bars.get(0).bottom, 1e-6);
	}

	/** bars' B1: a change on the second line only of a paragraph of five has a one-line bar, with no space added. */
	@Test
	public void aChangeInsideAParagraphBarsItsOwnLinesOnly() throws Exception {
		Anchor[] as = { at("p0-start", 0, 97.92), at("0-start", 0, 113.76), at("0-end", 0, 113.76), at("p0-end", 0, 161.28) };
		List<Bar> bars = ChangeBars.bars(fo(72, 72, 1, para(0, 0, 24, 10)), anchors(as), false, Target.WINDOWS);
		assertEquals(1, bars.size());
		assertEquals(113.76, bars.get(0).top, 1e-6);
		assertEquals(129.60, bars.get(0).bottom, 1e-6);
	}

	/** bars' B2: an insertion from the second line to the fourth has one bar over the three, 193.20 to 240.72. */
	@Test
	public void aChangeOverSeveralLinesOfAPageHasOneBar() throws Exception {
		Anchor[] as = { at("p0-start", 0, 177.36), at("0-start", 0, 193.20), at("0-end", 0, 224.88), at("p0-end", 0, 240.72) };
		List<Bar> bars = ChangeBars.bars(fo(72, 72, 1, para(0, 0, 0, 0)), anchors(as), false, Target.WINDOWS);
		assertEquals(1, bars.size());
		assertEquals(193.20, bars.get(0).top, 1e-6);
		assertEquals(240.72, bars.get(0).bottom, 1e-6);
	}

	/**
	 * bars-page-break's PB1: Word's bar runs to the page's last line and from the next page's first. The lines between
	 * aren't reported yet, so the first and the last line are barred (and the report says so).
	 */
	@Test
	public void aChangeOverAPageBreakIsBarredBesideItsFirstAndLastLines() throws Exception {
		Anchor[] as = { at("p0-start", 0, 637.44), at("0-start", 0, 637.44), at("0-end", 1, 119.52), at("p0-end", 1, 119.52) };
		List<Bar> bars = ChangeBars.bars(fo(72, 72, 1, para(0, 0, 0, 0)), anchors(as), false, Target.WINDOWS);
		assertEquals(2, bars.size());
		assertEquals(0, bars.get(0).pageIndex);
		assertEquals(637.44, bars.get(0).top, 1e-6);
		assertEquals(653.28, bars.get(0).bottom, 1e-6);
		assertEquals(1, bars.get(1).pageIndex);
		assertEquals(119.52, bars.get(1).top, 1e-6);
	}

	/** A revised paragraph mark has an end marker alone: its line (marks' M5, bars' B9 and B10). */
	@Test
	public void aRevisedParagraphMarkBarsItsLine() throws Exception {
		String block = "<fo:block>" + w("p0-start") + "text" + w("0-end") + w("p0-end") + "</fo:block>";
		Anchor[] as = { at("p0-start", 0, 97.92), at("0-end", 0, 113.76), at("p0-end", 0, 113.76) };
		List<Bar> bars = ChangeBars.bars(fo(72, 72, 1, block), anchors(as), false, Target.WINDOWS);
		assertEquals(1, bars.size());
		assertEquals(113.76, bars.get(0).top, 1e-6);
		assertEquals(129.60, bars.get(0).bottom, 1e-6);
	}

	/** The bars are fixed containers in their page's overlay, 0.72pt wide and black; the flow is untouched. */
	@Test
	public void theBarsAreDrawnInThePagesOverlay() throws Exception {
		Document doc = fo(72, 72, 1, para(0, 0, 0, 0));
		String fo = BalloonOverlays.serialize(doc);
		String out = ChangeBars.apply(fo, anchors(oneLine(0, 0, 0, 97.92)), null);
		assertTrue(out, out.contains("flow-name=\"docx4j-overlay-0\""));
		assertTrue(out, out.contains("background-color=\"#000000\""));
		assertTrue(out, out.contains("left=\"36pt\""));
		assertTrue(out, out.contains("width=\"0.72pt\""));
		assertTrue(out, out.contains("top=\"97.92pt\""));
		assertTrue(out, out.contains("height=\"15.84pt\""));
		assertTrue("the overlay before the flow", out.indexOf("docx4j-overlay-0") < out.indexOf("xsl-region-body"));
		// no anchors, no change
		assertEquals(fo, ChangeBars.apply(fo, anchors(), null));
	}

	// ------------------------------------------------------------------ no markers: docx4j:change (fork fop/CR-088)

	private static final String WL = "http://docx4j.org/fop/word-layout";

	private static AnchorPositions lines(AnchorPositions.Line... ls) {
		AnchorPositions p = new AnchorPositions(ChangeBars.ID_PREFIX);
		for (AnchorPositions.Line l : ls) p.put(l);
		return p;
	}

	/**
	 * The markers become attributes: {@code docx4j:change} on the change's inline, the block asked for its lines; a
	 * revised paragraph mark on a paragraph with text its block's {@code docx4j:change-mark}; an empty changed
	 * paragraph its block's {@code docx4j:change}; and no marker is left.
	 */
	@Test
	public void theMarkersBecomeAttributes() throws Exception {
		String mark = "<fo:block>" + w("p1-start") + "text" + w("1-end") + w("p1-end") + "</fo:block>";
		String empty = "<fo:block>" + w("p2-start") + w("2-end") + w("p2-end") + " </fo:block>";
		Document doc = fo(72, 72, 1, para(0, 0, 0, 0) + mark + empty);
		assertEquals(10, ChangeBars.markersToAttributes(doc));
		assertEquals(0, doc.getElementsByTagNameNS(FO, "wrapper").getLength());
		org.w3c.dom.NodeList blocks = doc.getElementsByTagNameNS(FO, "block");
		org.w3c.dom.Element b0 = (org.w3c.dom.Element) blocks.item(0), b1 = (org.w3c.dom.Element) blocks.item(1),
				b2 = (org.w3c.dom.Element) blocks.item(2);
		org.w3c.dom.Element inline = (org.w3c.dom.Element) doc.getElementsByTagNameNS(FO, "inline").item(0);
		assertEquals("0", inline.getAttributeNS(WL, "change"));
		assertEquals("lines", b0.getAttributeNS(WL, "anchor"));
		assertTrue(b0.getAttribute("id").startsWith("docx4j-revision-b"));
		assertEquals("", b0.getAttributeNS(WL, "change"));
		assertEquals("a paragraph mark's change, the paragraph with text", "1", b1.getAttributeNS(WL, "change-mark"));
		assertEquals("lines", b1.getAttributeNS(WL, "anchor"));
		assertEquals("an empty changed paragraph", "2", b2.getAttributeNS(WL, "change"));
		assertEquals("", b2.getAttributeNS(WL, "change-mark"));
		assertEquals("text changed text.", b0.getTextContent());
	}

	/** Nested inlines: the run's outer inline carries the change, those inside it nothing; a block's id is kept. */
	@Test
	public void theRunsOuterInlineCarriesTheChange() throws Exception {
		String block = "<fo:block id=\"own\">" + w("0-start") + "<fo:inline color=\"#0000FF\"><fo:inline>a</fo:inline></fo:inline>"
				+ "<fo:inline color=\"#0000FF\"><fo:inline>b</fo:inline></fo:inline>" + w("0-end") + "<fo:inline>c</fo:inline></fo:block>";
		Document doc = fo(72, 72, 1, block);
		ChangeBars.markersToAttributes(doc);
		org.w3c.dom.NodeList inlines = doc.getElementsByTagNameNS(FO, "inline");
		int marked = 0;
		for (int i = 0; i < inlines.getLength(); i++) {
			org.w3c.dom.Element e = (org.w3c.dom.Element) inlines.item(i);
			if (e.hasAttributeNS(WL, "change")) {
				marked++;
				assertEquals("#0000FF", e.getAttribute("color"));
			}
		}
		assertEquals(2, marked);
		assertEquals("own", ((org.w3c.dom.Element) doc.getElementsByTagNameNS(FO, "block").item(0)).getAttribute("id"));
	}

	/**
	 * From the renderer's reports: one bar a line, joined where they touch; bars-page-break's PB1, nine lines over two
	 * pages, has the five on page 1 (637.44 to 716.64) and the four on page 2 (72.00 to 135.36), which the markers
	 * alone could not say.
	 */
	@Test
	public void aChangeOverAPageBreakIsBarredBesideEveryLine() throws Exception {
		List<AnchorPositions.Line> ls = new java.util.ArrayList<>();
		for (int i = 0; i < 5; i++) {
			double top = 637.44 + i * 15.84;
			ls.add(AnchorPositions.Line.changeLine(0, "b0", 0, top, top + 15.84, 637.44, 716.64));
		}
		for (int i = 0; i < 4; i++) {
			double top = 72 + i * 15.84;
			ls.add(AnchorPositions.Line.changeLine(0, "b0", 1, top, top + 15.84, 72, 135.36));
		}
		List<Bar> bars = ChangeBars.barsFromLines(fo(72, 72, 1, ""), lines(ls.toArray(new AnchorPositions.Line[0])), false,
				Target.WINDOWS);
		assertEquals(2, bars.size());
		assertEquals(637.44, bars.get(0).top, 1e-6);
		assertEquals(716.64, bars.get(0).bottom, 1e-6);
		assertEquals(36.0, bars.get(0).x, 1e-6);
		assertEquals(1, bars.get(1).pageIndex);
		assertEquals(72.0, bars.get(1).top, 1e-6);
		assertEquals(135.36, bars.get(1).bottom, 1e-6);
	}

	/**
	 * The block's first and last lines take its space before and after (the block's part of the page, as reported):
	 * bars-parts' header, a one-line paragraph with 10pt after, 35.28 to 61.28; bars' B1, the second line of five, its
	 * own line only.
	 */
	@Test
	public void fromReportsABarTakesInTheBlocksSpacesAtItsFirstAndLastLines() throws Exception {
		List<Bar> bars = ChangeBars.barsFromLines(fo(72, 72, 1, ""), lines(
				AnchorPositions.Line.blockLine("h", 0, 0, 35.28, 51.12),
				AnchorPositions.Line.changeLine(0, "h", 0, 35.28, 51.12, 35.28, 61.12)), false, Target.WINDOWS);
		assertEquals(1, bars.size());
		assertEquals(35.28, bars.get(0).top, 1e-6);
		assertEquals(61.12, bars.get(0).bottom, 1e-6);

		List<AnchorPositions.Line> ls = new java.util.ArrayList<>();
		for (int i = 0; i < 5; i++) ls.add(AnchorPositions.Line.blockLine("b1", i, 0, 97.92 + i * 15.84, 113.76 + i * 15.84));
		ls.add(AnchorPositions.Line.changeLine(0, "b1", 0, 113.76, 129.60, 73.92, 187.12));
		bars = ChangeBars.barsFromLines(fo(72, 72, 1, ""), lines(ls.toArray(new AnchorPositions.Line[0])), false, Target.WINDOWS);
		assertEquals(113.76, bars.get(0).top, 1e-6);
		assertEquals(129.60, bars.get(0).bottom, 1e-6);
	}

	/** A header's change is reported on every page the header is painted on: a bar on each. */
	@Test
	public void aHeadersBarIsOnEveryPage() throws Exception {
		List<Bar> bars = ChangeBars.barsFromLines(fo(72, 72, 1, ""), lines(
				AnchorPositions.Line.changeLine(0, null, 0, 35.28, 51.12, 35.28, 61.12),
				AnchorPositions.Line.changeLine(0, null, 1, 35.28, 51.12, 35.28, 61.12),
				AnchorPositions.Line.changeLine(0, null, 2, 35.28, 51.12, 35.28, 61.12)), false, Target.WINDOWS);
		assertEquals(3, bars.size());
		for (int i = 0; i < 3; i++) {
			assertEquals(i, bars.get(i).pageIndex);
			assertEquals("its paragraph's 10pt after, the line being the block's only one", 61.12, bars.get(i).bottom, 1e-6);
		}
	}

	/** With change-line reports the bars come from them, not from markers; the overlay is written the same. */
	@Test
	public void applyDrawsFromTheLineReports() throws Exception {
		String fo = BalloonOverlays.serialize(fo(72, 72, 1, "<fo:block>text</fo:block>"));
		String out = ChangeBars.apply(fo, lines(AnchorPositions.Line.changeLine(0, null, 0, 97.92, 113.76, 97.92, 113.76)), null);
		assertTrue(out, out.contains("flow-name=\"docx4j-overlay-0\""));
		assertTrue(out, out.contains("top=\"97.92pt\""));
		assertTrue(out, out.contains("height=\"15.84pt\""));
	}
}
