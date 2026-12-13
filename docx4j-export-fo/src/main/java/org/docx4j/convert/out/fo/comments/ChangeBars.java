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

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ConversionFeatures;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.convert.out.common.RendererHints;
import org.docx4j.convert.out.common.preprocess.RevisionsAsRuns;
import org.docx4j.convert.out.fo.FopCapabilities;
import org.docx4j.convert.out.fo.comments.AnchorPositions.Anchor;
import org.docx4j.convert.out.fo.comments.MarkupGeometry.Target;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Tracked changes as Word prints them with All Markup (docx4j CR-100 phase 7; bridge round gold-n11 on Word for
 * Windows, run mac-run1 on Word for Mac 16.115.3): the two options, and the bar Word draws in the margin beside each
 * line a change touches.
 *
 * <p><b>The options</b>, each on its own:</p>
 * <ul>
 * <li>{@code docx4j.convert.out.fo.revisions.colour} ({@link FOSettings#setRevisionColour}): {@code fixed}, the
 * default, as every release has drawn them, or {@code byAuthor}: each author's marks in that author's ink
 * ({@link org.docx4j.model.revisions.AuthorInks}, the inks the comment balloons take).</li>
 * <li>{@code docx4j.convert.out.fo.revisions.changeBars} ({@link FOSettings#setChangeBars}): {@code true}, the
 * default, or {@code false}.</li>
 * </ul>
 *
 * <p><b>The bar</b>, as measured (the same on both Words unless said):</p>
 * <ul>
 * <li><b>Black</b>, 0.72pt wide, whoever made the change.</li>
 * <li><b>Where:</b> in the page's left margin, its left edge the lesser of 36pt and half the margin outside the
 * text's edge (margins of 0.5in, 1in, 1.5in and 2in: 18, 36, 36, 36pt). Where the document has mirror margins or
 * different odd and even headers, on the page's outside: right of the text on an odd page, by the same rule on the
 * right margin (Word for Windows 0.24pt further out), and left on an even one. Always against the page's margin: a change in a table cell, an indented
 * paragraph, a second column or a footnote has its bar there too.</li>
 * <li><b>How tall:</b> each changed line's own height, its paragraph's space before and after included; bars of
 * lines that touch are one bar, so the lines of a changed paragraph, and changed paragraphs that follow one another,
 * share one.</li>
 * <li><b>Which lines:</b> one with inserted, deleted or moved text; the last line of a paragraph whose mark is
 * inserted, deleted or moved (an empty inserted paragraph's own line); the lines of an inserted or deleted row's
 * cells and of an inserted or deleted cell. A formatting change brings a bar on Word for Mac and none on Word for
 * Windows; a comment brings none on either.</li>
 * <li><b>On a page scaled for the markup pane</b> the bar is scaled with the page.</li>
 * </ul>
 *
 * <p><b>How it is drawn:</b> the preprocess step that writes the revisions as runs
 * ({@link RevisionsAsRuns}) leaves a marker at each change's start and end (a {@code w:bookmarkEnd} of an id no
 * bookmark has, which the conversion's rules take for nothing), written to the FO as the comments' anchors are
 * ({@link CommentMarkers}), and out of the FO while the Word layout rules run ({@link #hideMarkers}); the renderer
 * reports each marker's page and line (the fork's
 * {@code anchor-positions}); each page's bars are then fixed containers in its overlay ({@code page-overlays}), as
 * the balloons' brackets are, so the layout doesn't change. On a renderer without those hooks no marker is written
 * and no bar drawn.</p>
 *
 * <p><b>Not drawn yet</b>, for want of the renderer's reports: the lines between a change's first and last where
 * they are on different pages, or on a page of several columns (the first and the last line are; the conversion's
 * report says so, {@link #BAR_PARTIAL}); and a header's or a footer's bar on the pages after the first that shows
 * it.</p>
 *
 * @since 17.3.9
 */
public final class ChangeBars {

	private static final Logger log = LoggerFactory.getLogger(ChangeBars.class);

	/** {@code fixed} (the default) or {@code byAuthor}. */
	public static final String COLOUR_PROPERTY = "docx4j.convert.out.fo.revisions.colour";

	/** {@code true} (the default) or {@code false}. */
	public static final String BARS_PROPERTY = "docx4j.convert.out.fo.revisions.changeBars";

	/** The markers' ids: {@code docx4j-revision-<n>-start} and {@code -end}. */
	public static final String ID_PREFIX = "docx4j-revision-";

	/** A changed paragraph's own start and end: {@code docx4j-revision-p<n>-start} and {@code -end}. */
	static final String PARAGRAPH_ID_PREFIX = ID_PREFIX + "p";

	/** A change's bar is drawn beside its first and last lines only: they are on different pages or columns. */
	public static final String BAR_PARTIAL = "render.revisions.bar_partial";

	/** A change's bar wasn't drawn: no anchor reported, a rotated one, or no page geometry. */
	public static final String BAR_NOT_PLACED = "render.revisions.bar_not_placed";

	/** The bar's width, and how far outside the text its left edge is at most. */
	static final double WIDTH = 0.72, OFFSET = 36;

	/** Bars this close are one: a row's rule or a rounding apart. */
	static final double JOIN = 1.0;

	/** How much further right than Word for Mac's Word for Windows draws a bar on the right of the text. */
	static final double RIGHT_EXTRA_WINDOWS = 0.24;

	private static final String FO_NS = BalloonOverlays.FO_NS;

	private ChangeBars() {
	}

	/** Whether this conversion draws tracked changes in their authors' inks. */
	public static boolean byAuthor(FOSettings settings) {
		String v = settings == null ? null : settings.getRevisionColour();
		if (v == null) v = Docx4jProperties.getProperty(COLOUR_PROPERTY, "fixed");
		v = v.trim().toLowerCase(Locale.ROOT);
		if (v.equals("byauthor")) return true;
		if (!v.equals("fixed") && !v.isEmpty()) log.warn(COLOUR_PROPERTY + "=" + v + ": not fixed or byAuthor; taken as fixed");
		return false;
	}

	/**
	 * The colour of a {@code w:delText}'s own inline, for both routes: {@code red}, as before, or {@code inherit}
	 * where the marks are drawn by author, so that it takes its run's (the deleting author's ink, which
	 * {@link RevisionsAsRuns} gave the run).
	 */
	public static String deletedColour(AbstractWmlConversionContext context) {
		return context != null && context.getConversionSettings() instanceof FOSettings
				&& byAuthor((FOSettings) context.getConversionSettings()) ? "inherit" : "red";
	}

	/** Whether this conversion asks for change bars. */
	public static boolean asked(FOSettings settings) {
		Boolean b = settings == null ? null : settings.getChangeBars();
		if (b != null) return b.booleanValue();
		return Docx4jProperties.getProperty(BARS_PROPERTY, true);
	}

	/**
	 * The preprocess features of this conversion: {@code features} itself where neither option changes anything, else
	 * a copy with what the revisions' step is to do ({@link RevisionsAsRuns.Options#of}). Markers are asked for only
	 * where the renderer can report them and draw overlays.
	 */
	public static Set<String> features(FOSettings settings, Set<String> features) {
		if (features == null || !features.contains(ConversionFeatures.PP_COMMON_REVISIONS_AS_RUNS)) return features;
		boolean byAuthor = byAuthor(settings);
		boolean markers = false;
		if (asked(settings)) {
			FopCapabilities.get();
			markers = RendererHints.has(FopCapabilities.Capability.ANCHOR_POSITIONS.key())
					&& RendererHints.has(FopCapabilities.Capability.PAGE_OVERLAYS.key());
		}
		if (!byAuthor && !markers) return features;
		Set<String> out = new TreeSet<String>(features);
		if (byAuthor) out.add(ConversionFeatures.PP_FO_REVISIONS_BY_AUTHOR);
		if (markers) out.add(ConversionFeatures.PP_FO_CHANGE_BAR_MARKERS);
		if (CommentMarkup.target(settings) == Target.MAC) out.add(ConversionFeatures.PP_FO_REVISIONS_AS_WORD_FOR_MAC);
		return out;
	}

	/** Whether the JAXB object is a change marker ({@link RevisionsAsRuns#isMarker}). */
	public static boolean isMarker(Object o) {
		return RevisionsAsRuns.isMarker(o);
	}

	/** Whether an FO id is a change marker's. */
	static boolean isMarkerId(String id) {
		return id != null && id.startsWith(ID_PREFIX);
	}

	/**
	 * The FO id of the change marker whose {@code w:bookmarkEnd} has this id, claimed; null where none is written: in
	 * a text box or a field's instruction (Word's bars there aren't measured).
	 */
	static String claim(AbstractWmlConversionContext context, int id) {
		if (id < RevisionsAsRuns.MARKER_ID_BASE) return null;
		if (context.isInTextBox() || context.isInComplexFieldDefinition()) return null;
		boolean paragraph = id >= RevisionsAsRuns.PARAGRAPH_MARKER_ID_BASE;
		int n = id - (paragraph ? RevisionsAsRuns.PARAGRAPH_MARKER_ID_BASE : RevisionsAsRuns.MARKER_ID_BASE);
		String markerId = (paragraph ? PARAGRAPH_ID_PREFIX : ID_PREFIX) + (n / 2) + (n % 2 == 0 ? "-start" : "-end");
		return context.claimId(markerId) ? markerId : null;
	}

	/** Whether the FO node is a change marker: an empty fo:wrapper with a marker's id. The rules that ask whether a
	 *  paragraph's content is empty ask this first, so that a marker doesn't make an empty paragraph a full one. */
	public static boolean isMarkerElement(Node n) {
		return n instanceof Element && "wrapper".equals(n.getLocalName()) && !n.hasChildNodes()
				&& isMarkerId(((Element) n).getAttribute("id"));
	}

	private static final java.util.regex.Pattern MARKER = java.util.regex.Pattern.compile(
			"<(?:fo:)?wrapper [^>]*\\bid=\"(" + ID_PREFIX + "p?\\d+-(?:start|end))\"[^>]*/>");
	private static final java.util.regex.Pattern HIDDEN = java.util.regex.Pattern.compile(
			"<!--(" + ID_PREFIX + "p?\\d+-(?:start|end))-->");

	/**
	 * The FO with each change marker as an XML comment naming it, for the Word layout rules' pass
	 * ({@code WordLayoutFixups}): the rules read the FO's structure (whether a block is empty, what a block's first
	 * and last children are, what follows a break), and a marker element in a block changed their answers: a
	 * break-only changed paragraph was a page of its own, an empty changed paragraph took another line (gate x766).
	 * {@link #showMarkers} puts them back.
	 */
	public static String hideMarkers(String fo) {
		if (fo == null || fo.indexOf(ID_PREFIX) < 0) return fo;
		return MARKER.matcher(fo).replaceAll("<!--$1-->");
	}

	/** The markers {@link #hideMarkers} hid, written again where their comments are now. */
	public static String showMarkers(String fo) {
		if (fo == null || fo.indexOf("<!--" + ID_PREFIX) < 0) return fo;
		return HIDDEN.matcher(fo).replaceAll("<fo:wrapper xmlns:fo=\"" + FO_NS + "\" xmlns:docx4j=\""
				+ CommentMarkers.WORD_LAYOUT_NS + "\" id=\"$1\" docx4j:anchor=\"true\"/>");
	}

	/** Whether the result fragment of a paragraph's content holds change markers and nothing else. */
	public static boolean holdsOnlyMarkers(Node n) {
		if (n == null) return false;
		int markers = 0;
		for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c.getNodeType() == Node.TEXT_NODE && c.getNodeValue().isEmpty()) continue;
			if (!(c instanceof Element) || !"wrapper".equals(c.getLocalName()) || c.hasChildNodes()
					|| !isMarkerId(((Element) c).getAttribute("id"))) {
				return false;
			}
			markers++;
		}
		return markers > 0;
	}

	/** The fragment's change markers, written anew as the block's first children (in its own document). */
	public static void copyMarkers(Node n, Element block) {
		Node first = block.getFirstChild();
		for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (!(c instanceof Element)) continue;
			Element w = block.getOwnerDocument().createElementNS(FO_NS, "fo:wrapper");
			w.setAttribute("id", ((Element) c).getAttribute("id"));
			w.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:docx4j", CommentMarkers.WORD_LAYOUT_NS);
			w.setAttributeNS(CommentMarkers.WORD_LAYOUT_NS, "docx4j:anchor", "true");
			block.insertBefore(w, first);
		}
	}

	/** Whether this render draws bars: asked, markers in the FO, and the renderer's hooks. */
	public static boolean wanted(String fo, FOSettings settings) {
		if (settings == null || fo == null || fo.indexOf(ID_PREFIX) < 0) return false;
		if (!asked(settings)) return false;
		return RendererHints.has(FopCapabilities.Capability.ANCHOR_POSITIONS.key())
				&& RendererHints.has(FopCapabilities.Capability.PAGE_OVERLAYS.key());
	}

	/** One bar: its page, its left edge and its extent down the page, in points on the page. */
	static final class Bar {
		final int pageIndex, pageSequence;
		double top, bottom;
		double x = Double.NaN;

		Bar(int pageIndex, int pageSequence, double top, double bottom) {
			this.pageIndex = pageIndex;
			this.pageSequence = pageSequence;
			this.top = top;
			this.bottom = bottom;
		}

		@Override
		public String toString() {
			return String.format(Locale.ROOT, "p%d x %.3f y %.3f..%.3f", pageIndex, x, top, bottom);
		}
	}

	/**
	 * The FO with each page's bars in its overlay; the FO as it was where there are none, or on any failure (the
	 * document is then drawn without them).
	 */
	public static String apply(String fo, AnchorPositions anchors, FOSettings settings) {
		try {
			Document doc = XmlUtils.getNewDocumentBuilder().parse(new org.xml.sax.InputSource(new StringReader(fo)));
			boolean facing = facing(settings);
			List<Bar> bars = bars(doc, anchors, facing, CommentMarkup.target(settings));
			if (bars.isEmpty()) return fo;
			BalloonOverlays.Pages pages = new BalloonOverlays.Pages(doc);
			for (Bar b : bars) {
				if (b.pageSequence < 0 || b.pageSequence >= pages.sequences.size() || Double.isNaN(b.x)) continue;
				Element overlay = pages.overlay(b.pageSequence, b.pageIndex);
				Element bc = doc.createElementNS(FO_NS, "fo:block-container");
				bc.setAttribute("absolute-position", "fixed");
				bc.setAttribute("left", BalloonOverlays.num(b.x) + "pt");
				bc.setAttribute("top", BalloonOverlays.num(b.top) + "pt");
				bc.setAttribute("width", BalloonOverlays.num(WIDTH) + "pt");
				bc.setAttribute("height", BalloonOverlays.num(b.bottom - b.top) + "pt");
				bc.setAttribute("background-color", "#000000");
				bc.setAttribute("id", "docx4j-change-bar-" + b.pageIndex + "-" + BalloonOverlays.num(b.top));
				Element block = doc.createElementNS(FO_NS, "fo:block");
				block.setAttribute("line-height", "0pt");
				block.setAttribute("font-size", "0pt");
				bc.appendChild(block);
				overlay.appendChild(bc);
			}
			return BalloonOverlays.serialize(doc);
		} catch (Exception e) {
			ConversionReport.warn(log, BAR_NOT_PLACED, "change bars left out: " + e);
			return fo;
		}
	}

	/** Whether the document's pages face one another: mirror margins, or different odd and even headers. */
	static boolean facing(FOSettings settings) {
		try {
			if (settings == null || !(settings.getOpcPackage() instanceof WordprocessingMLPackage)) return false;
			WordprocessingMLPackage pkg = (WordprocessingMLPackage) settings.getOpcPackage();
			org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart dsp
					= pkg.getMainDocumentPart().getDocumentSettingsPart();
			if (dsp == null) return false;
			org.docx4j.wml.CTSettings s = dsp.getContents();
			return s != null && ((s.getMirrorMargins() != null && s.getMirrorMargins().isVal())
					|| (s.getEvenAndOddHeaders() != null && s.getEvenAndOddHeaders().isVal()));
		} catch (Exception e) {
			log.debug("Facing pages not read: " + e.getMessage());
			return false;
		}
	}

	/**
	 * The bars of a laid-out document: each change's lines from its markers' reports, joined where they touch, each at
	 * its page's margin. Package visible for its test.
	 */
	static List<Bar> bars(Document doc, AnchorPositions anchors, boolean facing, Target target) {
		Map<String, Element> markers = new HashMap<>();
		org.w3c.dom.NodeList ws = doc.getElementsByTagNameNS(FO_NS, "wrapper");
		for (int i = 0; i < ws.getLength(); i++) {
			Element w = (Element) ws.item(i);
			if (isMarkerId(w.getAttribute("id"))) markers.put(w.getAttribute("id"), w);
		}
		// the changes, by their number
		Set<Integer> numbers = new TreeSet<>();
		for (String id : markers.keySet()) {
			try {
				numbers.add(Integer.parseInt(id.substring(ID_PREFIX.length(), id.lastIndexOf('-'))));
			} catch (RuntimeException e) {
				// not one of ours
			}
		}
		// each changed paragraph's first and last lines, from its own markers
		Map<Element, Anchor[]> extents = new HashMap<>();
		for (Map.Entry<String, Element> m : markers.entrySet()) {
			if (!m.getKey().startsWith(PARAGRAPH_ID_PREFIX)) continue;
			Element block = block(m.getValue());
			if (block == null) continue;
			Anchor[] x = extents.computeIfAbsent(block, k -> new Anchor[2]);
			x[m.getKey().endsWith("-start") ? 0 : 1] = line(anchors.get(m.getKey()));
		}
		BalloonOverlays.Pages pages = new BalloonOverlays.Pages(doc);
		Map<Integer, List<Bar>> byPage = new TreeMap<>();
		for (int n : numbers) {
			String sid = ID_PREFIX + n + "-start", eid = ID_PREFIX + n + "-end";
			Anchor s = line(anchors.get(sid)), e = line(anchors.get(eid));
			double before = spaceBefore(markers.get(sid), s, extents), after = spaceAfter(markers.get(eid), e, extents);
			if (s == null && e == null) {
				// a marker FOP made no area for (hidden text, a block it dropped): nothing is drawn there either
				log.debug("change " + n + ": no anchor reported; no bar");
				continue;
			}
			if (s != null && e != null && s.pageIndex == e.pageIndex && e.lineBottom >= s.lineTop
					&& (sameOrNextLine(s, e) || columns(pages, s.pageSequence, anchors.pageMaster(s.pageIndex)) <= 1)) {
				add(byPage, s, s.lineTop - before, e.lineBottom + after);
				continue;
			}
			if (s != null && e != null) {
				ConversionReport.warn(log, BAR_PARTIAL, "a change runs over pages " + (s.pageIndex + 1) + " to "
						+ (e.pageIndex + 1) + " or over columns: its bar is drawn beside its first and last lines only");
			}
			if (s != null) add(byPage, s, s.lineTop - before, s.lineBottom + (e == null ? spaceAfter(markers.get(sid), s, extents) : 0));
			if (e != null) add(byPage, e, e.lineTop - (s == null ? spaceBefore(markers.get(eid), e, extents) : 0), e.lineBottom + after);
		}
		List<Bar> out = new ArrayList<>();
		for (Map.Entry<Integer, List<Bar>> page : byPage.entrySet()) {
			List<Bar> bs = page.getValue();
			Collections.sort(bs, (a, b) -> Double.compare(a.top, b.top));
			List<Bar> joined = new ArrayList<>();
			for (Bar b : bs) {
				Bar last = joined.isEmpty() ? null : joined.get(joined.size() - 1);
				if (last != null && b.top <= last.bottom + JOIN) {
					last.bottom = Math.max(last.bottom, b.bottom);
				} else {
					joined.add(b);
				}
			}
			int pageIndex = page.getKey();
			double[] g = margins(pages, joined.get(0).pageSequence, anchors.pageMaster(pageIndex));
			if (g == null) {
				ConversionReport.warn(log, BAR_NOT_PLACED, "page " + (pageIndex + 1) + ": no page geometry; no change bars");
				continue;
			}
			// the outside of facing pages: the right of an odd page
			boolean right = facing && pageIndex % 2 == 0;
			double x = right ? g[0] - g[2] + Math.min(OFFSET, g[2] / 2) : g[1] - Math.min(OFFSET, g[1] / 2);
			// Word for Windows draws a bar on the right one device unit (1/300in) further out than Word for Mac does
			// (gold-n11's bars-mirror and bars-facing, 594.24 on five pages against the Mac's 594.00; its bars on the left
			// are where the Mac's are)
			if (right && target != Target.MAC) x += RIGHT_EXTRA_WINDOWS;
			for (Bar b : joined) {
				b.x = x;
				out.add(b);
			}
		}
		return out;
	}

	private static void add(Map<Integer, List<Bar>> byPage, Anchor a, double top, double bottom) {
		byPage.computeIfAbsent(a.pageIndex, k -> new ArrayList<>()).add(new Bar(a.pageIndex, a.pageSequence, top, bottom));
	}

	/** The anchor where it has a line and stands upright; else null. */
	private static Anchor line(Anchor a) {
		if (a == null || !a.upright || Double.isNaN(a.lineTop) || Double.isNaN(a.lineBottom)) return null;
		return a;
	}

	private static boolean sameOrNextLine(Anchor s, Anchor e) {
		return Math.abs(e.lineTop - s.lineTop) < 0.01 || Math.abs(e.lineTop - s.lineBottom) < 0.01;
	}

	/** {page width, left margin, right margin} of the page's master, in points; null where it isn't found. */
	static double[] margins(BalloonOverlays.Pages pages, int sequence, String master) {
		Element spm = simplePageMaster(pages, sequence, master);
		if (spm == null) return null;
		Element rb = child(spm, "region-body");
		double left = BalloonOverlays.length(spm.getAttribute("margin-left"))
				+ (rb == null ? 0 : BalloonOverlays.length(rb.getAttribute("margin-left")));
		double right = BalloonOverlays.length(spm.getAttribute("margin-right"))
				+ (rb == null ? 0 : BalloonOverlays.length(rb.getAttribute("margin-right")));
		return new double[] { BalloonOverlays.length(spm.getAttribute("page-width")), left, right };
	}

	private static int columns(BalloonOverlays.Pages pages, int sequence, String master) {
		Element spm = simplePageMaster(pages, sequence, master);
		Element rb = spm == null ? null : child(spm, "region-body");
		if (rb == null) return 1;
		try {
			return rb.getAttribute("column-count").isEmpty() ? 1 : Integer.parseInt(rb.getAttribute("column-count").trim());
		} catch (NumberFormatException e) {
			return 1;
		}
	}

	private static Element simplePageMaster(BalloonOverlays.Pages pages, int sequence, String master) {
		if (sequence < 0 || sequence >= pages.sequences.size()) return null;
		Element spm = master == null ? null : pages.masters.get(master);
		if (spm != null && !"simple-page-master".equals(spm.getLocalName())) spm = null;
		if (spm == null) spm = pages.simplePageMaster(pages.sequences.get(sequence).getAttribute("master-reference"), 0);
		return spm;
	}

	private static Element child(Element e, String localName) {
		for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && localName.equals(n.getLocalName())) return (Element) n;
		}
		return null;
	}

	/** The paragraph's space before, where the marker's line is its paragraph's first: Word's bar covers it
	 *  (gold-n11's bars B14). */
	private static double spaceBefore(Element marker, Anchor a, Map<Element, Anchor[]> extents) {
		Element block = block(marker);
		Anchor[] x = block == null ? null : extents.get(block);
		if (a == null || x == null || !sameLine(a, x[0])) return 0;
		return space(block.getAttribute("space-before"));
	}

	/** The paragraph's space after, where the marker's line is its paragraph's last: Word's bar covers it (gold-n11's
	 *  bars B3, and bars-parts' header, whose change isn't the last thing on its line). */
	private static double spaceAfter(Element marker, Anchor a, Map<Element, Anchor[]> extents) {
		Element block = block(marker);
		Anchor[] x = block == null ? null : extents.get(block);
		if (a == null || x == null || !sameLine(a, x[1])) return 0;
		return space(block.getAttribute("space-after"));
	}

	private static boolean sameLine(Anchor a, Anchor b) {
		return b != null && a.pageIndex == b.pageIndex && Math.abs(a.lineTop - b.lineTop) < 0.01;
	}

	private static double space(String v) {
		if (v == null || v.trim().isEmpty()) return 0;
		double d = BalloonOverlays.length(v);
		return Double.isNaN(d) || d < 0 ? 0 : d;
	}

	/** The fo:block the marker's line is in. */
	private static Element block(Element marker) {
		for (Node n = marker == null ? null : marker.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			if (FO_NS.equals(n.getNamespaceURI()) && "block".equals(n.getLocalName())) return (Element) n;
		}
		return null;
	}
}
