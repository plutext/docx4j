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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.xml.datatype.DatatypeConstants;
import javax.xml.datatype.XMLGregorianCalendar;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.fonts.RunFontSelector;
import org.docx4j.wml.Comments;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * The pages Word for Mac appends after a document printed with markup, one entry for each balloon it cut (docx4j CR-100
 * &#xa7;3.8, D10 re-decided 2026-12-12; Mac runs 6 and 7, gold-n4's and gold-n7's probes). The {@code mac} target draws
 * them as a page sequence after the body's.
 *
 * <ul>
 * <li><b>Paper:</b> A4 portrait with 1in margins whatever the document's paper, orientation and margins: the Mac's own
 * (its region's) paper. {@value #PAPER_PROPERTY} = {@code A4} (the default) or {@code Letter}.</li>
 * <li><b>Order:</b> the cut balloons' numbers, page by page (BalloonOverlays numbers them).</li>
 * <li><b>The heading:</b> "Page p: [n] Commented [label]", the author on a centre tab at the text's middle, the date on a
 * right tab at the margin; BalloonText's face, bold, at its size snapped to 1/300in; shaded with the author's tint and
 * bordered in their ink, 0.48 at the top and left and 1.44 at the right and foot. A resolved comment's isn't faded.</li>
 * <li><b>The date:</b> the stored time as stored, no time-zone conversion, seconds 00 (14:05:09 prints 14:05:00); none
 * where w:date is absent. {@value #DATE_PROPERTY}, a {@code java.time} pattern, {@code dd/MM/yyyy HH:mm:'00'} by
 * default (the Mac measured, d/m/y).</li>
 * <li><b>The text:</b> the comment's paragraphs as formatted: each run's face, size (snapped), weight, slant, colour and
 * underline; each paragraph's space after.</li>
 * <li><b>The spacer:</b> an empty paragraph of BalloonText's face at 4.5pt (4.56), then the next entry.</li>
 * </ul>
 *
 * @since 17.3.9
 */
final class MacAppendix {

	private static final Logger log = LoggerFactory.getLogger(MacAppendix.class);

	/** The appended pages' paper: {@code A4} (the default) or {@code Letter}. */
	static final String PAPER_PROPERTY = "docx4j.convert.out.fo.comments.mac.paper";
	/** The heading's date, a {@code java.time.format.DateTimeFormatter} pattern; {@code dd/MM/yyyy HH:mm:'00'} by default. */
	static final String DATE_PROPERTY = "docx4j.convert.out.fo.comments.mac.dateFormat";
	static final String DEFAULT_DATE = "dd/MM/yyyy HH:mm:'00'";

	static final String FO_NS = BalloonOverlays.FO_NS;
	static final String MASTER = "docx4j-comments-appendix";
	/** Word for Mac's grid, 1/300in. */
	private static final double U = 72 / 300.0;
	/** The heading's border: 0.48 at the top and left, 1.44 at the right and foot; its text 4.32 inside the box. */
	static final double THIN = 2 * U, THICK = 6 * U, INSIDE = 18 * U;
	/** The heading's shaded box past its line (15.6 for Segoe UI 9pt's 12.0, 15.12 for Arial 10pt's 11.52). */
	static final double HEADING_PAD = 15 * U;
	/**
	 * The entry's vertical rhythm, fitted to the Mac's (comment-appendix-*: one-line entries 57.84 apart for Aptos 10pt
	 * under Segoe UI 9pt): the heading's baseline about a point below its face's ascent in the box; the text 1.09 below
	 * the box; after the text its paragraph's space after, the spacer line (its baseline 4.84 down) and 10.08; the next
	 * box 0.83 lower (none at a page's top).
	 */
	static final double HEAD_BASELINE_EXTRA = 1.0, TEXT_GAP = 1.09, SPACER_BASELINE = 4.84, BEFORE_HEADING = 0.89;

	private MacAppendix() {
	}

	/** A run of a comment's text, as formatted. */
	static final class Run {
		final String text, font;
		final int color;
		final boolean underline, bold, italic;
		/** Its size in points, or NaN for the paragraph's. */
		final double sizePt;

		Run(String text, String font, int color, boolean underline, boolean bold, boolean italic, double sizePt) {
			this.text = text;
			this.font = font;
			this.color = color;
			this.underline = underline;
			this.bold = bold;
			this.italic = italic;
			this.sizePt = sizePt;
		}
	}

	/** A comment paragraph: its runs, its own size (its mark's), its face and its space after, in points. */
	static final class Para {
		final List<Run> runs = new ArrayList<>();
		double sizePt = 10, after = 0;
		String font;
	}

	/** One comment's entry: its author, its date as stored, and its paragraphs. */
	static final class Entry {
		final String author;
		final XMLGregorianCalendar date;
		final List<Para> paras = new ArrayList<>();

		Entry(String author, XMLGregorianCalendar date) {
			this.author = author == null ? "" : author;
			this.date = date;
		}
	}

	/** A comment's entry: its paragraphs' runs with their formatting (the balloons' spans have none of it). */
	static Entry read(Comments.Comment c, RunFontSelector selector, org.docx4j.model.PropertyResolver resolver,
			org.docx4j.model.color.ThemeColors theme) {
		Entry e = new Entry(c.getAuthor(), c.getDate());
		List<org.docx4j.wml.P> ps = new ArrayList<>();
		for (Object o : c.getContent()) BalloonOverlays.paragraphsOf(o, ps);
		for (org.docx4j.wml.P p : ps) {
			Para para = new Para();
			org.docx4j.wml.PPr pPr = p.getPPr();
			try {
				org.docx4j.wml.PPr eff = resolver == null ? null : resolver.getEffectivePPr(pPr);
				if (eff != null && eff.getSpacing() != null && eff.getSpacing().getAfter() != null) {
					para.after = eff.getSpacing().getAfter().doubleValue() / 20;
				}
				org.docx4j.wml.RPr mark = resolver == null ? null : resolver.getEffectiveRPr(null, pPr);
				if (mark != null && mark.getSz() != null && mark.getSz().getVal() != null) {
					para.sizePt = mark.getSz().getVal().doubleValue() / 2;
				}
			} catch (Exception x) {
				log.debug("Appended entry's paragraph: " + x.getMessage());
			}
			List<BalloonOverlays.Span> spans = new ArrayList<>();
			StringBuilder t = new StringBuilder();
			para.font = BalloonOverlays.read(p, selector, resolver, theme, spans, t);
			// the runs again for weight, slant and size, which the balloons' spans don't keep: by the run, each span
			// cut where a run ends
			List<org.docx4j.wml.R> rs = new ArrayList<>();
			for (Object o : p.getContent()) BalloonOverlays.runsOf(o, rs);
			List<int[]> runEnds = new ArrayList<>();
			List<org.docx4j.wml.RPr> runProps = new ArrayList<>();
			int at = 0;
			for (org.docx4j.wml.R r : rs) {
				int n = BalloonOverlays.runText(r).length();
				if (n == 0) continue;
				at += n;
				runEnds.add(new int[] { at });
				org.docx4j.wml.RPr eff = null;
				try {
					eff = resolver == null ? null : resolver.getEffectiveRPr(r.getRPr(), pPr);
				} catch (Exception x) {
					eff = null;
				}
				runProps.add(eff);
			}
			int offset = 0, run = 0;
			for (BalloonOverlays.Span s : spans) {
				int from = 0;
				while (from < s.text.length()) {
					while (run < runEnds.size() - 1 && runEnds.get(run)[0] <= offset + from) run++;
					int end = run < runEnds.size() ? Math.min(s.text.length(), runEnds.get(run)[0] - offset) : s.text.length();
					if (end <= from) end = s.text.length();
					org.docx4j.wml.RPr eff = run < runProps.size() ? runProps.get(run) : null;
					boolean bold = eff != null && eff.getB() != null && eff.getB().isVal();
					boolean italic = eff != null && eff.getI() != null && eff.getI().isVal();
					double size = eff != null && eff.getSz() != null && eff.getSz().getVal() != null
							? eff.getSz().getVal().doubleValue() / 2 : Double.NaN;
					para.runs.add(new Run(s.text.substring(from, end), s.font, s.color, s.underline, bold, italic, size));
					from = end;
				}
				offset += s.text.length();
			}
			e.paras.add(para);
		}
		return e;
	}

	/** The heading's date: the stored fields as they are, through the pattern; "" where there's none. */
	static String date(XMLGregorianCalendar d, String pattern) {
		if (d == null) return "";
		try {
			int s = d.getSecond() == DatatypeConstants.FIELD_UNDEFINED ? 0 : d.getSecond();
			java.time.LocalDateTime t = java.time.LocalDateTime.of(d.getYear(), d.getMonth(), d.getDay(),
					d.getHour() == DatatypeConstants.FIELD_UNDEFINED ? 0 : d.getHour(),
					d.getMinute() == DatatypeConstants.FIELD_UNDEFINED ? 0 : d.getMinute(), s);
			return java.time.format.DateTimeFormatter.ofPattern(pattern, Locale.ROOT).format(t);
		} catch (RuntimeException e) {
			log.warn(DATE_PROPERTY + " " + pattern + ": " + e.getMessage());
			return "";
		}
	}

	/** Word's size on its 1/300in grid. */
	static double snap(double pt) {
		return Math.round(pt / U) * U;
	}

	/**
	 * Appends the pages: a page master and a page sequence after the last, an entry for each cut balloon in its
	 * number's order.
	 */
	static void append(Document doc, BalloonOverlays.Plan plan, Map<Integer, Entry> entries) {
		if (plan.cuts.isEmpty()) return;
		Element root = doc.getDocumentElement();
		Element lms = null;
		for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && "layout-master-set".equals(n.getLocalName())) lms = (Element) n;
		}
		if (lms == null) return;
		String paper = Docx4jProperties.getProperty(PAPER_PROPERTY, "A4").trim();
		boolean letter = paper.equalsIgnoreCase("letter");
		if (!letter && !paper.equalsIgnoreCase("a4")) log.warn(PAPER_PROPERTY + "=" + paper + ": not A4 or Letter; A4");
		String pattern = Docx4jProperties.getProperty(DATE_PROPERTY, DEFAULT_DATE);
		Element spm = fo(doc, lms, "simple-page-master");
		spm.setAttribute("master-name", MASTER);
		spm.setAttribute("page-width", letter ? "612pt" : "595.2pt");
		spm.setAttribute("page-height", letter ? "792pt" : "841.92pt");
		for (String side : new String[] { "top", "bottom", "left", "right" }) spm.setAttribute("margin-" + side, "72pt");
		fo(doc, spm, "region-body");
		Element ps = doc.createElementNS(FO_NS, "fo:page-sequence");
		root.appendChild(ps);
		ps.setAttribute("master-reference", MASTER);
		Element flow = fo(doc, ps, "flow");
		flow.setAttribute("flow-name", "xsl-region-body");
		double headSize = plan.size; // BalloonText's, snapped
		double headLine = snap(plan.labelLine * plan.sizePt);
		for (BalloonOverlays.Cut cut : plan.cuts) {
			CommentBalloons.Balloon b = cut.item.balloon;
			Entry e = entries.get(b.commentId);
			if (e == null) continue;
			Integer n = plan.cutNumbers.get(b.commentId);
			String label = b.label.replaceAll(":\\s*$", "");
			// the heading: shaded, bordered, its three parts on a line
			Element h = fo(doc, flow, "block");
			h.setAttribute("keep-with-next.within-page", "always");
			h.setAttribute("background-color", BalloonOverlays.hex(b.fill == b.ink ? b.fill : CommentBalloons.tint(b.ink)));
			String ink = BalloonOverlays.hex(b.ink);
			h.setAttribute("border-top", BalloonOverlays.num(THIN) + "pt solid " + ink);
			h.setAttribute("border-left", BalloonOverlays.num(THIN) + "pt solid " + ink);
			h.setAttribute("border-right", BalloonOverlays.num(THICK) + "pt solid " + ink);
			h.setAttribute("border-bottom", BalloonOverlays.num(THICK) + "pt solid " + ink);
			h.setAttribute("margin-left", "-" + BalloonOverlays.num(INSIDE + THIN) + "pt");
			h.setAttribute("margin-right", "-" + BalloonOverlays.num(INSIDE + THICK) + "pt");
			h.setAttribute("padding-left", BalloonOverlays.num(INSIDE) + "pt");
			h.setAttribute("padding-right", BalloonOverlays.num(INSIDE) + "pt");
			Element table = fo(doc, h, "table");
			table.setAttribute("table-layout", "fixed");
			table.setAttribute("width", "100%");
			for (int i = 0; i < 3; i++) fo(doc, table, "table-column").setAttribute("column-width", "proportional-column-width(1)");
			Element row = fo(doc, fo(doc, table, "table-body"), "table-row");
			String[] parts = { "Page " + (cut.pageIndex + 1) + ": [" + n + "] " + label, e.author, date(e.date, pattern) };
			String[] align = { "start", "center", "end" };
			// an author too long for the centre tab follows the label, two spaces on (dates' AW17)
			double third = ((letter ? 612 : 595.2) - 144) / 3;
			if (width(plan, parts[0]) > third || width(plan, parts[1]) > third) {
				parts = new String[] { parts[0] + "\u00A0\u00A0" + parts[1], "", parts[2] };
			}
			for (int i = 0; i < 3; i++) {
				if (i == 1 && parts[1].isEmpty()) continue;
				Element cell = fo(doc, row, "table-cell");
				if (i == 0 && parts[1].isEmpty()) cell.setAttribute("number-columns-spanned", "2");
				Element blk = fo(doc, cell, "block");
				blk.setAttribute("text-align", align[i]);
				if (plan.labelFamily != null) blk.setAttribute("font-family", plan.labelFamily);
				blk.setAttribute("font-weight", "bold");
				blk.setAttribute("font-size", BalloonOverlays.num(headSize) + "pt");
				blk.setAttribute("color", "#000000");
				blk.setAttribute("line-height", BalloonOverlays.num(headLine + HEADING_PAD) + "pt");
				lineBox(blk, headLine + HEADING_PAD, plan.labelAscent * plan.sizePt + HEAD_BASELINE_EXTRA);
				blk.setAttribute("wrap-option", "no-wrap");
				blk.appendChild(doc.createTextNode(parts[i]));
			}
			// the text, as formatted
			boolean firstPara = true;
			for (Para p : e.paras) {
				Element blk = fo(doc, flow, "block");
				BalloonOverlays.Face pf = plan.faceOf(p.font);
				if (pf.family != null) blk.setAttribute("font-family", pf.family);
				else if (plan.textFamily != null) blk.setAttribute("font-family", plan.textFamily);
				blk.setAttribute("font-size", BalloonOverlays.num(snap(p.sizePt)) + "pt");
				blk.setAttribute("line-height", BalloonOverlays.num(snap(pf.line() * p.sizePt)) + "pt");
				lineBox(blk, snap(pf.line() * p.sizePt), pf.ascent * p.sizePt);
				if (firstPara) blk.setAttribute("space-before", BalloonOverlays.num(TEXT_GAP) + "pt");
				firstPara = false;
				blk.setAttribute("space-after", BalloonOverlays.num(snap(p.after)) + "pt");
				blk.setAttribute("linefeed-treatment", "preserve");
				blk.setAttribute("color", "#000000");
				if (org.docx4j.convert.out.common.RendererHints.has(
						org.docx4j.convert.out.fo.FopCapabilities.Capability.GSUB_FEATURES.key())) {
					// no ligatures, as Word draws it
					blk.setAttributeNS(BalloonOverlays.FOX_NS, "fox:gsub-features", "-liga -ccmp");
				}
				// an empty paragraph is a line (a zero-width space alone gives FOP none)
				if (p.runs.isEmpty()) blk.appendChild(doc.createTextNode("\u00A0"));
				for (Run r : p.runs) {
					Element in = fo(doc, blk, "inline");
					BalloonOverlays.Face f = plan.faceOf(r.font);
					if (f.family != null) in.setAttribute("font-family", f.family);
					if (r.font != null) in.setAttributeNS(BalloonOverlays.WORD_LAYOUT_NS, "docx4j:font", r.font);
					in.setAttribute("line-height",
							BalloonOverlays.num(f.line() * (Double.isNaN(r.sizePt) ? p.sizePt : r.sizePt)) + "pt");
					if (!Double.isNaN(r.sizePt)) in.setAttribute("font-size", BalloonOverlays.num(snap(r.sizePt)) + "pt");
					if (r.bold) in.setAttribute("font-weight", "bold");
					if (r.italic) in.setAttribute("font-style", "italic");
					if (r.color >= 0) in.setAttribute("color", BalloonOverlays.hex(r.color));
					if (r.underline) in.setAttribute("text-decoration", "underline");
					in.appendChild(doc.createTextNode(r.text));
				}
			}
			// the spacer: BalloonText's face, bold, at 4.5pt, then the next entry 12.0 below its baseline
			Element sp = fo(doc, flow, "block");
			if (plan.labelFamily != null) sp.setAttribute("font-family", plan.labelFamily);
			sp.setAttribute("font-weight", "bold");
			sp.setAttribute("font-size", BalloonOverlays.num(snap(4.5)) + "pt");
			sp.setAttribute("line-height", BalloonOverlays.num(snap(plan.labelLine * 4.5)) + "pt");
			lineBox(sp, snap(plan.labelLine * 4.5), SPACER_BASELINE);
			// its space after and the next heading's before as one (FO would take only the greater of two)
			sp.setAttribute("space-after", BalloonOverlays.num(snap(10) + BEFORE_HEADING) + "pt");
			sp.appendChild(doc.createTextNode("\u00A0"));
		}
	}

	/** A heading part's width in the label's face, bold (its regular face's, 6% wider), in points. */
	private static double width(BalloonOverlays.Plan plan, String text) {
		try {
			if (plan.labelPhysical != null) {
				return 1.06 * org.docx4j.fonts.TextMeasurer.widthPt(text, plan.labelPhysical, plan.size);
			}
		} catch (RuntimeException e) {
			log.debug("Heading width: " + e.getMessage());
		}
		return 0.55 * plan.size * text.length();
	}

	/** Word mode's line: the box and the baseline in it (fop/CR-031's hints, as the balloons' text carries them). */
	private static void lineBox(Element blk, double box, double baseline) {
		blk.setAttributeNS(BalloonOverlays.WORD_LAYOUT_NS, "docx4j:line-box", BalloonOverlays.num(box) + "pt");
		blk.setAttributeNS(BalloonOverlays.WORD_LAYOUT_NS, "docx4j:baseline", BalloonOverlays.num(baseline) + "pt");
		blk.setAttributeNS(BalloonOverlays.WORD_LAYOUT_NS, "docx4j:line-rule", "auto");
	}

	private static Element fo(Document doc, Element parent, String localName) {
		Element e = doc.createElementNS(FO_NS, "fo:" + localName);
		parent.appendChild(e);
		return e;
	}
}
