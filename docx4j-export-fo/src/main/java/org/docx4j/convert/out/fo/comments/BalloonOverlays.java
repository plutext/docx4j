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
import java.io.StringWriter;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.RendererHints;
import org.docx4j.convert.out.fo.FopCapabilities;
import org.docx4j.convert.out.fo.comments.AnchorPositions.Anchor;
import org.docx4j.convert.out.fo.comments.BalloonPlacement.Placed;
import org.docx4j.convert.out.fo.comments.MarkupGeometry.Target;
import org.docx4j.fonts.PhysicalFont;
import org.docx4j.fonts.RunFontSelector;
import org.docx4j.model.text.TextView;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsExtendedPart;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.wml.Comments;
import org.docx4j.wml.RFonts;
import org.docx4j.wml.RPr;
import org.docx4j.wml.Style;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * The comment balloons drawn on each page, as Word for Windows prints with markup (docx4j CR-100 &#xa7;4, phase 2b;
 * fork fop/CR-082 &#xa7;3.4, capability {@code page-overlays}).
 *
 * <p>The FO renderer calls it in three steps, around a layout of the document whose anchors it reports
 * ({@link AnchorPositions}, the markers of {@link CommentMarkers}):</p>
 * <ol>
 * <li>{@link #plan}: which comments get a balloon ({@link CommentBalloons}), their labels, inks, paragraphs and faces,
 * from the package; null where none are drawn.</li>
 * <li>{@link Plan#measuringFo}: a small document of the balloons alone, each on its own page at the box's text width,
 * whose blocks' heights the renderer reports.</li>
 * <li>{@link Plan#apply}: per page, the balloons placed ({@link BalloonPlacement}) and drawn as the page's overlay,
 * {@code <fo:static-content flow-name="docx4j-overlay-<page index>">}, in page units: the boxes, connectors and the
 * range's brackets as one SVG, each balloon's text as a fixed container; and the range's tint as
 * {@code background-color} on its inlines, which moves nothing.</li>
 * </ol>
 *
 * <p>The body is not moved: the overlays are laid out apart from it, and a tint is an inline's background. The
 * renderer checks that every anchor is on the page it was measured on ({@value #ANCHOR_MOVED}).</p>
 *
 * <p>The drawing's constants are Word for Windows', read on paper at k = 228/300 (gold-n3's live-text: Letter, 1in
 * margins) and held in page units: the box 24.04 to 256.94 right of the pane's left edge, stroke 0.36, corners 2.19,
 * text inset 3.27, a one-line box 12.41 tall; the connector dotted 0.192, its knee 1.83 left of the pane and 4.56 below
 * the box's top; the brackets 0.192 with 0.36 serifs (all on paper). The text is drawn at BalloonText's size on Word's
 * 1/300in grid and laid out at the style's own size: the first line as tall as the label's ascent or the text's,
 * whichever is greater, plus the text's descent, and later lines the text face's single line (gold-n8). The label is in
 * BalloonText's face, bold (Segoe UI where the style is absent), and the text in the CommentText style's face. A balloon
 * that doesn't fit is cut to its lines shown, with the "..." box (2c's constants, Letter with 1in margins only).</p>
 *
 * @since 17.3.9
 */
public final class BalloonOverlays {

	private static final Logger log = LoggerFactory.getLogger(BalloonOverlays.class);

	static final String FO_NS = "http://www.w3.org/1999/XSL/Format";
	static final String SVG_NS = "http://www.w3.org/2000/svg";
	static final String FOX_NS = "http://xmlgraphics.apache.org/fop/extensions";
	static final String WORD_LAYOUT_NS = org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer.WORD_LAYOUT_NAMESPACE;

	/** The measuring layout's block ids: {@code docx4j-balloon-<comment id>}. */
	public static final String BALLOON_ID_PREFIX = "docx4j-balloon-";
	/** A page's overlay: {@code docx4j-overlay-<page index>}. */
	public static final String OVERLAY_PREFIX = "docx4j-overlay-";

	/** An anchor fell on another page in the final layout than in the measured one. */
	public static final String ANCHOR_MOVED = "render.comments.anchor_moved";
	/** A comment's balloon wasn't drawn: no anchor reported, a rotated one, or no page geometry. */
	public static final String NOT_PLACED = "render.comments.not_placed";

	/** Word's scale where its constants were read. */
	private static final double K0 = 0.76;
	static final double BOX_LEFT = 24.04, BOX_RIGHT = 256.94;
	static final double BOX_STROKE = 0.36 / K0, RADIUS = 2.19 / K0, INSET = 3.27 / K0;
	/**
	 * The text's right limit inside the box, 0.8 on paper: Word's glyphs, at its device's advances, set about 0.9%
	 * narrower than the font's (gold-n4's foot-5x8: nine tokens a line where the font's advances fit eight), and
	 * gold-n3's stack-lines and multi-para bracket Word's own limit between 607.1 and 609.5 on a box ending at 611.09.
	 */
	static final double INSET_RIGHT = 0.8 / K0;
	/**
	 * A balloon's pitch less its lines, in page units: 5.500, gold-n8's stacks of one-line balloons (5.500 for
	 * Calibri, Cambria and Times New Roman, 5.505 under an Arial, Times New Roman or Tahoma label, 5.509 for Aptos and
	 * Arial) and gold-n4's (5.499). Stacks of longer balloons run to 5.546, 0.005 a line more, which is left out: Word's
	 * stack of line-30 fills its band to the unit, and the longer pad would cut an eleventh balloon there. The pitch is
	 * the box and the gap below it, so the box less its lines is this less the gap: 4.03 on Letter, as Word draws it;
	 * A4 at k 226/300 draws 4.27, its gap that much shorter (0.93 on paper, as on the 118's A4 pages), which the gap here
	 * doesn't follow.
	 */
	static final double PITCH_PAD = 5.500;
	/**
	 * The first baseline below the box's top, less the first line's ascent, in page units: gold-n8's mean 2.22. It
	 * goes with the text's face, the same on Letter and A4: 2.11 for Aptos and Arial, 2.27 for Calibri and Times New
	 * Roman, 2.33 for Cambria.
	 */
	static final double FIRST_BASELINE = 2.222;
	static final double CONNECTOR = 0.192 / K0, KNEE_LEFT = 1.83 / K0, KNEE_DOWN = 4.56 / K0;
	static final double SERIF = 0.36 / K0;
	/**
	 * The text's line and ascent as factors of the size, where the face's metrics are unknown: Aptos's,
	 * Word's default face. And the label's ascent where its face's are unknown: Segoe UI's, Word's default
	 * BalloonText face.
	 */
	static final double LINE_SPACING = 1.2207, TEXT_ASCENT = 0.939, LABEL_ASCENT = 1.0791;
	/** The "..." box of a cut balloon: 11.1 x 8.6 on paper, stroke 0.192, at the box's foot and right edge (gold-n4). */
	static final double DOTS_W = 11.1 / K0, DOTS_H = 8.6 / K0;
	/** The "..." itself: the label's face at its style's size (9pt, not rounded to the device grid: 6.84 on paper). */
	static final String DOTS = "...";

	private BalloonOverlays() {
	}

	/** Whether this render draws balloons: asked, in the markup view, markers in the FO, and the fork's hooks. */
	static boolean wanted(String fo, FOSettings settings) {
		if (settings == null || fo == null) return false;
		if (!(settings.getOpcPackage() instanceof WordprocessingMLPackage)) return false;
		if (!CommentMarkup.asked(settings) || settings.getView() != TextView.MARKUP) return false;
		if (fo.indexOf(CommentMarkers.ID_PREFIX) < 0) return false;
		return RendererHints.has(FopCapabilities.Capability.ANCHOR_POSITIONS.key())
				&& RendererHints.has(FopCapabilities.Capability.PAGE_OVERLAYS.key());
	}

	/** The balloons this render draws, or null where it draws none. */
	public static Plan plan(String fo, FOSettings settings) {
		if (!wanted(fo, settings)) return null;
		try {
			WordprocessingMLPackage pkg = (WordprocessingMLPackage) settings.getOpcPackage();
			Plan p = new Plan(pkg, CommentMarkup.target(settings), CommentMarkup.references(pkg), fo);
			return p.items.isEmpty() ? null : p;
		} catch (RuntimeException e) {
			ConversionReport.warn(log, NOT_PLACED, "comment balloons left out: " + e);
			return null;
		}
	}

	/** One balloon: its label and colours, and its comment's paragraphs as text. */
	static final class Item {
		final CommentBalloons.Balloon balloon;
		final List<String> paragraphs;

		Item(CommentBalloons.Balloon balloon, List<String> paragraphs) {
			this.balloon = balloon;
			this.paragraphs = paragraphs;
		}
	}

	/** The balloons of one render, and how they are drawn. */
	public static final class Plan {
		final Target target;
		final List<Item> items = new ArrayList<>();
		/** The FO font families of the label and the text (null: FOP's default). */
		final String labelFamily, textFamily;
		/** The document's font names behind them, which the FOP configuration must declare. */
		final Set<String> fontNames = new LinkedHashSet<>();
		/** The size drawn, the line (the text face's single line at the style's size, as Word's) and the baseline in
		 *  it, in page units. */
		final double size, lineHeight, baseline;
		/** The first line's ascent (the label's or the text's, the greater), and what the first line has over the
		 *  others, in page units. */
		final double firstAscent, firstExtra;
		/** The "..." of a cut balloon: its size, and its baseline below the "..." box's top, in page units. */
		final double dotsSize, dotsBaseline;
		/** The text's width, in page units. */
		final double textWidth;
		/** The main FO's root attributes, for the measuring FO (Word mode reads them). */
		private final Map<String[], String> rootAttributes = new LinkedHashMap<>();

		Plan(WordprocessingMLPackage pkg, Target target, List<Integer> references, String fo) {
			this.target = target;
			MainDocumentPart main = pkg.getMainDocumentPart();
			Map<Integer, CommentBalloons.Comment> comments = new HashMap<>();
			Map<Integer, List<String>> texts = new HashMap<>();
			CommentsPart cp = main.getCommentsPart();
			if (cp != null) {
				try {
					for (Comments.Comment c : cp.getContents().getComment()) {
						if (c.getId() == null) continue;
						List<String> paraIds = new ArrayList<>();
						List<String> paras = new ArrayList<>();
						for (Object o : c.getContent()) {
							Object u = XmlUtils.unwrap(o);
							if (u instanceof org.docx4j.wml.P) {
								org.docx4j.wml.P p = (org.docx4j.wml.P) u;
								if (p.getParaId() != null) paraIds.add(p.getParaId());
								paras.add(text(p));
							}
						}
						comments.put(c.getId().intValue(),
								new CommentBalloons.Comment(c.getId().intValue(), c.getAuthor(), c.getInitials(), paraIds));
						texts.put(c.getId().intValue(), paras);
					}
				} catch (Exception e) {
					log.warn("Couldn't read the comments part: " + e.getMessage());
				}
			}
			Map<String, CommentBalloons.Extended> extended = new HashMap<>();
			CommentsExtendedPart xp = main.getCommentsExtendedPart();
			if (xp != null) {
				try {
					for (org.docx4j.w15.CTCommentEx x : xp.getContents().getCommentEx()) {
						if (x.getParaId() == null) continue;
						String done = x.getDone();
						extended.put(x.getParaId(), new CommentBalloons.Extended(x.getParaIdParent(),
								"1".equals(done) || "true".equalsIgnoreCase(done) || "on".equalsIgnoreCase(done)));
					}
				} catch (Exception e) {
					log.warn("Couldn't read the comments' threads: " + e.getMessage());
				}
			}
			for (CommentBalloons.Balloon b : CommentBalloons.of(target, references, comments, extended)) {
				List<String> paras = texts.get(b.commentId);
				items.add(new Item(b, paras == null || paras.isEmpty() ? Collections.singletonList("") : paras));
			}

			// BalloonText's face and size, Segoe UI 9pt where the style is absent; the text in CommentText's face (its
			// chain to Normal and the document's defaults: gold-n8's from-normal and from-commenttext), at BalloonText's
			// size whatever the comment's own (run-size)
			String labelFont = "Segoe UI";
			double sizePt = 9;
			String textFont = null;
			try {
				org.docx4j.wml.CTLanguage lang = main.getDocumentSettingsPart() == null ? null
						: main.getDocumentSettingsPart().getContents().getThemeFontLang();
				RFonts defaults = null;
				if (main.getStyleDefinitionsPart() != null) {
					org.docx4j.wml.Styles styles = main.getStyleDefinitionsPart().getContents();
					if (styles.getDocDefaults() != null && styles.getDocDefaults().getRPrDefault() != null
							&& styles.getDocDefaults().getRPrDefault().getRPr() != null) {
						defaults = styles.getDocDefaults().getRPrDefault().getRPr().getRFonts();
					}
					String textStyle = main.getStyleDefinitionsPart().getStyleById("CommentText") != null ? "CommentText"
							: main.getPropertyResolver().getDefaultParagraphStyleId();
					RPr ct = textStyle == null ? null : main.getPropertyResolver().getEffectiveRPr(textStyle);
					if (ct != null && ct.getRFonts() != null) defaults = ct.getRFonts();
					Style bt = main.getStyleDefinitionsPart().getStyleById("BalloonText");
					if (bt != null) {
						RPr rPr = main.getPropertyResolver().getEffectiveRPr("BalloonText");
						if (rPr != null) {
							String f = RunFontSelector.defaultFontOf(rPr.getRFonts(), main.getThemePart(), lang);
							if (f != null && !f.isEmpty()) labelFont = f;
							if (rPr.getSz() != null && rPr.getSz().getVal() != null) {
								sizePt = rPr.getSz().getVal().doubleValue() / 2;
							}
						}
					}
				}
				textFont = RunFontSelector.defaultFontOf(defaults, main.getThemePart(), lang);
			} catch (Exception e) {
				log.warn("Balloon faces from the defaults: " + e.getMessage());
			}
			// rounded to Word's 1/300in grid (9pt -> 38px -> 9.12; gold-n7)
			this.size = Math.round(sizePt * 300 / 72) * 72 / 300.0;
			this.textWidth = BOX_RIGHT - BOX_LEFT - INSET - INSET_RIGHT;
			String tf = family(pkg, textFont);
			// Word's lines at the style's own size, not the size drawn (gold-n8: Calibri's 8.349 on paper at k 0.76 is
			// its single line at 9pt): each the text face's single line, its ascent above the baseline with the
			// external leading; the first as tall as the greater of the label's ascent and the text's, plus the text's
			// descent (the label's descent never counts: Segoe UI over Times New Roman, an Arial label over Calibri)
			double textAscent = TEXT_ASCENT, textLine = LINE_SPACING, labelAscent = LABEL_ASCENT;
			try {
				org.docx4j.fonts.WordLineMetrics.Metrics m = metrics(pkg, textFont);
				if (m != null) {
					textLine = m.lineHeightFactor();
					textAscent = m.winAscent + m.externalLeading;
				}
				org.docx4j.fonts.WordLineMetrics.Metrics lm = metrics(pkg, labelFont);
				if (lm != null) labelAscent = lm.winAscent + lm.externalLeading;
			} catch (RuntimeException e) {
				log.debug("Balloon line metrics: " + e.getMessage());
			}
			this.lineHeight = textLine * sizePt;
			this.baseline = textAscent * sizePt;
			this.firstAscent = Math.max(labelAscent, textAscent) * sizePt;
			this.firstExtra = firstExtra(labelAscent, textAscent, sizePt);
			// the "...": the label's face at the style's own size, its line centred in the "..." box by the face's
			// Windows metrics (gold-n4: baseline 7.11 below the box's top on paper, Segoe UI 6.84)
			this.dotsSize = sizePt;
			double db = DOTS_H / 2 + 0.41 * sizePt;
			try {
				org.docx4j.fonts.WordLineMetrics.Metrics m = metrics(pkg, labelFont);
				if (m != null) db = (DOTS_H - (m.winAscent + m.winDescent) * sizePt) / 2 + m.winAscent * sizePt;
			} catch (RuntimeException e) {
				log.debug("Balloon label metrics: " + e.getMessage());
			}
			this.dotsBaseline = db;
			String lf = family(pkg, labelFont);
			this.textFamily = tf;
			this.labelFamily = lf != null ? lf : tf;
			if (lf != null) fontNames.add(labelFont);
			if (tf != null) fontNames.add(textFont);

			// the root's attributes, so the measuring layout is in the main one's mode
			try {
				int start = fo.indexOf("<", fo.indexOf("?>") + 1);
				int end = fo.indexOf('>', start);
				if (start >= 0 && end > start) {
					String rootTag = fo.substring(start, end + 1);
					if (!rootTag.endsWith("/>")) rootTag = rootTag.substring(0, rootTag.length() - 1) + "/>";
					Element root = XmlUtils.getNewDocumentBuilder()
							.parse(new org.xml.sax.InputSource(new StringReader(rootTag))).getDocumentElement();
					for (int i = 0; i < root.getAttributes().getLength(); i++) {
						Node a = root.getAttributes().item(i);
						rootAttributes.put(new String[] { a.getNamespaceURI(), a.getNodeName() }, a.getNodeValue());
					}
				}
			} catch (Exception e) {
				log.debug("Root attributes not copied: " + e.getMessage());
			}
		}

		/** The document font names the FOP configuration must declare for the balloons. */
		public Set<String> fontNames() {
			return Collections.unmodifiableSet(fontNames);
		}

		public int size() {
			return items.size();
		}

		/**
		 * The balloons alone, each a block {@code docx4j-balloon-<id>} on a page of its own, as wide as the box's text,
		 * so that the renderer reports each one's height.
		 */
		public String measuringFo() {
			try {
				Document doc = XmlUtils.getNewDocumentBuilder().newDocument();
				Element root = doc.createElementNS(FO_NS, "fo:root");
				doc.appendChild(root);
				for (Map.Entry<String[], String> a : rootAttributes.entrySet()) {
					if (a.getKey()[0] == null) root.setAttribute(a.getKey()[1], a.getValue());
					else root.setAttributeNS(a.getKey()[0], a.getKey()[1], a.getValue());
				}
				Element lms = fo(doc, root, "layout-master-set");
				Element spm = fo(doc, lms, "simple-page-master");
				spm.setAttribute("master-name", "docx4j-balloons");
				spm.setAttribute("page-width", num(textWidth) + "pt");
				spm.setAttribute("page-height", "14400pt");
				fo(doc, spm, "region-body");
				Element ps = fo(doc, root, "page-sequence");
				ps.setAttribute("master-reference", "docx4j-balloons");
				Element flow = fo(doc, ps, "flow");
				flow.setAttribute("flow-name", "xsl-region-body");
				boolean first = true;
				for (Item item : items) {
					Element b = fo(doc, flow, "block");
					b.setAttribute("id", BALLOON_ID_PREFIX + item.balloon.commentId);
					if (!first) b.setAttribute("break-before", "page");
					first = false;
					content(doc, b, item, item.paragraphs, true);
				}
				return serialize(doc);
			} catch (Exception e) {
				throw new IllegalStateException("measuring FO: " + e.getMessage(), e);
			}
		}

		/**
		 * A balloon's paragraphs, the label bold before the first. With {@code wordMarkers} (the measuring layout), an
		 * anchor before each paragraph and each word after white space, whose line the renderer reports
		 * ({@link #kept}).
		 */
		private void content(Document doc, Element parent, Item item, List<String> paragraphs, boolean wordMarkers) {
			boolean first = true;
			for (int j = 0; j < paragraphs.size(); j++) {
				String para = paragraphs.get(j);
				Element p = fo(doc, parent, "block");
				if (textFamily != null) p.setAttribute("font-family", textFamily);
				p.setAttribute("font-size", num(size) + "pt");
				p.setAttribute("line-height", num(lineHeight) + "pt");
				// Word's line: the box, the baseline in it, no leading (fop/CR-031's hints, as body paragraphs carry)
				p.setAttributeNS(WORD_LAYOUT_NS, "docx4j:line-box", num(lineHeight) + "pt");
				p.setAttributeNS(WORD_LAYOUT_NS, "docx4j:baseline", num(baseline) + "pt");
				p.setAttributeNS(WORD_LAYOUT_NS, "docx4j:line-rule", "auto");
				if (RendererHints.has(FopCapabilities.Capability.GSUB_FEATURES.key())) {
					// no ligatures, as Word draws a balloon
					p.setAttributeNS(FOX_NS, "fox:gsub-features", "-liga -ccmp");
				}
				p.setAttribute("color", hex(item.balloon.text));
				p.setAttribute("font-weight", "normal");
				p.setAttribute("font-style", "normal");
				boolean labelled = first;
				if (first) {
					Element label = fo(doc, p, "inline");
					if (labelFamily != null) label.setAttribute("font-family", labelFamily);
					label.setAttribute("font-weight", "bold");
					// the label raises no line: its line is the text's, the first line's extra is the plan's
					// (firstExtra), and its descent never counts in Word; half the text's pitch keeps both its
					// ascent and descent inside the text's in Word's line mode, which splits a run's pitch by its
					// face's share
					label.setAttribute("line-height", num(lineHeight / 2) + "pt");
					label.appendChild(doc.createTextNode(item.balloon.label));
					first = false;
				}
				// an empty paragraph after the first is a line of its own, as in Word (the 118's 0edc50c464: a
				// comment ending with an empty w:p, two lines tall); a zero-width space alone gives FOP no line
				String text = !para.isEmpty() ? para : labelled ? "​" : " ";
				if (!wordMarkers) {
					p.appendChild(doc.createTextNode(text));
					continue;
				}
				int[] starts = wordStarts(para);
				for (int i = 0; i < starts.length; i++) {
					Element w = fo(doc, p, "wrapper");
					w.setAttribute("id", wordId(item.balloon.commentId, j, i));
					w.setAttributeNS(WORD_LAYOUT_NS, "docx4j:anchor", "true");
					p.appendChild(doc.createTextNode(text.substring(starts[i],
							i + 1 < starts.length ? starts[i + 1] : text.length())));
				}
			}
		}

		/**
		 * A cut balloon's text: its paragraphs up to the word that begins line {@code shown} in the measuring layout,
		 * the label and as many words as fit, as Word draws it (gold-n4's line-30: "C12.01 C12.02 C12.03 C12.04" and
		 * the "..."). All of them where the words' lines weren't reported, the overlay's clip then hiding the rest.
		 */
		List<String> kept(Item item, int shown, AnchorPositions heights) {
			int c = item.balloon.commentId;
			Anchor block = heights == null ? null : heights.get(BALLOON_ID_PREFIX + c);
			if (block == null || Double.isNaN(block.top)) return item.paragraphs;
			List<String> out = new ArrayList<>();
			for (int j = 0; j < item.paragraphs.size(); j++) {
				String para = item.paragraphs.get(j);
				int[] starts = wordStarts(para);
				for (int i = 0; i < starts.length; i++) {
					Anchor a = heights.get(wordId(c, j, i));
					if (a == null || Double.isNaN(a.lineContentTop) || a.pageIndex != block.pageIndex) {
						return item.paragraphs;
					}
					if (Math.round((a.lineContentTop - block.top) / lineHeight) >= shown) {
						if (i > 0) out.add(para.substring(0, starts[i]).replaceAll("\\s+$", ""));
						return out;
					}
				}
				out.add(para);
			}
			return out;
		}

		/**
		 * The FO with each page's balloons as its overlay and the ranges tinted. {@code anchors} are the markers'
		 * reports from a layout of this FO; {@code heights} the balloon blocks' from {@link #measuringFo}.
		 */
		public String apply(String fo, AnchorPositions anchors, AnchorPositions heights) {
			Document doc;
			try {
				doc = XmlUtils.getNewDocumentBuilder().parse(new org.xml.sax.InputSource(new StringReader(fo)));
			} catch (Exception e) {
				ConversionReport.warn(log, NOT_PLACED, "comment balloons left out: the FO didn't parse: " + e.getMessage());
				return fo;
			}
			Pages pages = new Pages(doc);
			Map<String, Element> markers = markers(doc);

			// each balloon's anchors, by page. Word stands a balloon on the line where its range ends, and runs its
			// connector from there (the 118: 389 connectors from a range's end, 82 from a start whose end is gone);
			// an end gone (after a table) leaves the start. A reply stands at its own end (gold-n5's corpus-shape),
			// and under its thread's earlier balloons where they share it
			Map<Integer, List<Laid>> byPage = new TreeMap<>();
			Map<Integer, Integer> index = new HashMap<>();
			for (Item item : items) index.put(item.balloon.commentId, index.size());
			Map<Integer, Integer> repliesSoFar = new HashMap<>();
			int order = 0;
			for (Item item : items) {
				int c = item.balloon.commentId;
				Anchor s = anchors.get(CommentMarkers.startId(c));
				Anchor e = anchors.get(CommentMarkers.endId(c));
				Anchor r = anchors.get(CommentMarkers.refId(c));
				// an end before its start stands on its end too: an empty range first in its paragraph, whose end
				// CommentMarkers moved to the paragraph before (the 118's 66dcec3e49 and 1672057675, AS1 and AS2R1:
				// Word's boxes on that line, the connector from its end, the "[" left on the next line)
				boolean live = s != null && e != null;
				// on the end, on whatever page (the 118's 1072677c3a: comment 68 from page 3 to 4 stands on page 4);
				// the 118's connectors from a "[" are ranges ending straight after a table, whose end is gone
				Anchor top = live ? e : (e != null && s == null ? e : (s != null ? s : r));
				Anchor from = top;
				if (top == null) {
					ConversionReport.warn(log, NOT_PLACED, "comment " + c + ": no anchor reported; no balloon");
					continue;
				}
				if (!top.upright || !from.upright) {
					ConversionReport.warn(log, NOT_PLACED, "comment " + c + ": its anchor is rotated; no balloon");
					continue;
				}
				Anchor h = heights == null ? null : heights.get(BALLOON_ID_PREFIX + c);
				int lines = 1;
				double extra = 0;
				if (h != null && !Double.isNaN(h.top) && !Double.isNaN(h.bottom)) {
					// the label's line can be taller than the text's (its face's box): the rest is that
					lines = Math.max(1, (int) Math.round((h.bottom - h.top) / lineHeight));
					extra = Math.max(0, h.bottom - h.top - lines * lineHeight);
				} else {
					log.warn("comment " + c + ": no height measured; one line");
				}
				Laid laid = new Laid(item, top, from, live ? s : null, live ? e : null, lines, extra, order++,
						lineBox(markers.get(top.id)), lineBox(markers.get(from.id)));
				// a thread's balloons together, its first first, where they share a line
				int root = rootOf(c);
				laid.thread = index.getOrDefault(root, laid.order);
				laid.inThread = root == c ? 0 : repliesSoFar.merge(root, 1, Integer::sum);
				byPage.computeIfAbsent(top.pageIndex, k -> new ArrayList<>()).add(laid);
			}

			// brackets go on their own pages, which may not be the balloon's
			Map<Integer, List<String>> svgExtra = new HashMap<>();
			for (Map.Entry<Integer, List<Laid>> page : byPage.entrySet()) {
				for (Laid l : page.getValue()) {
					if (l.start == null) continue;
					String ink = hex(l.item.balloon.ink);
					svgExtra.computeIfAbsent(l.start.pageIndex, k -> new ArrayList<>())
							.add(bracket(l.start.x, l.start.lineContentTop, lineBox(markers.get(l.start.id)), true, ink));
					svgExtra.computeIfAbsent(l.end.pageIndex, k -> new ArrayList<>())
							.add(bracket(l.end.x, l.end.lineContentTop, lineBox(markers.get(l.end.id)), false, ink));
				}
			}

			Set<Integer> overlaid = new LinkedHashSet<>(byPage.keySet());
			overlaid.addAll(svgExtra.keySet());
			for (int pageIndex : overlaid) {
				List<Laid> laid = byPage.getOrDefault(pageIndex, Collections.emptyList());
				int sequence = !laid.isEmpty() ? laid.get(0).top.pageSequence : sequenceOf(anchors, pageIndex);
				PageGeometry g = pages.geometry(sequence);
				if (g == null) {
					for (Laid l : laid) {
						ConversionReport.warn(log, NOT_PLACED, "comment " + l.item.balloon.commentId
								+ ": its page has no markup geometry; no balloon");
					}
					continue;
				}
				laid = new ArrayList<>(laid);
				// down the page, then left to right along a line
				laid.sort((a, b) -> {
					int t = Double.compare(round2(a.top.lineContentTop), round2(b.top.lineContentTop));
					if (t != 0) return t;
					t = Double.compare(a.top.x, b.top.x);
					if (t != 0) return t;
					t = Integer.compare(a.thread, b.thread);
					return t != 0 ? t : Integer.compare(a.inThread, b.inThread);
				});
				// a box is its lines, the first's extra (a taller label), and the pitch's pad less the gap below it
				BalloonPlacement.Geometry geometry = BalloonPlacement.Geometry.windows(g.height, g.textTop,
						g.bottomMargin, g.k, g.ty);
				double padding = PITCH_PAD - geometry.gap + firstExtra;
				List<BalloonPlacement.Balloon> balloons = new ArrayList<>(laid.size());
				for (Laid l : laid) {
					double[] lh = new double[l.lines];
					java.util.Arrays.fill(lh, lineHeight);
					balloons.add(new BalloonPlacement.Balloon(l.top.lineContentTop, padding, lh));
				}
				List<Placed> placed = BalloonPlacement.place(balloons, geometry);
				Element overlay = pages.overlay(sequence, pageIndex);
				drawPage(doc, overlay, g, pageIndex, laid, placed, svgExtra.get(pageIndex), heights);
			}

			// the ranges' tints
			tint(doc, byPage, markers);

			try {
				return serialize(doc);
			} catch (Exception e) {
				ConversionReport.warn(log, NOT_PLACED, "comment balloons left out: " + e.getMessage());
				return fo;
			}
		}

		/** The first comment of the thread a comment is in. */
		private int rootOf(int commentId) {
			Map<Integer, Integer> parent = new HashMap<>();
			for (Item i : items) parent.put(i.balloon.commentId, i.balloon.parentId);
			int c = commentId;
			for (int guard = 0; guard < 1000; guard++) {
				Integer p = parent.get(c);
				if (p == null || p < 0) return c;
				c = p;
			}
			return c;
		}

		/** A page's SVG (boxes, connectors, brackets) and its balloons' text. */
		private void drawPage(Document doc, Element overlay, PageGeometry g, int pageIndex, List<Laid> laid,
				List<Placed> placed, List<String> extra, AnchorPositions heights) {
			double boxLeft = g.paneX + BOX_LEFT, boxRight = g.paneX + BOX_RIGHT;
			StringBuilder svg = new StringBuilder();
			if (extra != null) for (String s : extra) svg.append(s);
			for (int i = 0; i < laid.size(); i++) {
				Laid l = laid.get(i);
				Placed p = placed.get(i);
				CommentBalloons.Balloon b = l.item.balloon;
				if (!p.drawn) continue;
				// the connector: along the bottom of the range's last line, then to the box
				if (l.from.pageIndex == pageIndex) {
					double y = l.from.lineContentTop + l.fromLineBox;
					double knee = g.paneX - KNEE_LEFT;
					svg.append("<polyline points=\"").append(num(l.from.x)).append(',').append(num(y)).append(' ')
							.append(num(knee)).append(',').append(num(y)).append(' ').append(num(boxLeft)).append(',')
							.append(num(p.top + KNEE_DOWN)).append("\" fill=\"none\" stroke=\"").append(hex(b.stroke))
							.append("\" stroke-width=\"").append(num(CONNECTOR)).append("\" stroke-dasharray=\"")
							.append(num(CONNECTOR)).append(' ').append(num(CONNECTOR)).append("\"/>");
				}
				svg.append("<rect x=\"").append(num(boxLeft)).append("\" y=\"").append(num(p.top))
						.append("\" width=\"").append(num(boxRight - boxLeft)).append("\" height=\"")
						.append(num(p.bottom - p.top)).append("\" rx=\"").append(num(RADIUS)).append("\" ry=\"")
						.append(num(RADIUS)).append("\" fill=\"").append(hex(b.fill)).append("\" stroke=\"")
						.append(hex(b.stroke)).append("\" stroke-width=\"").append(num(BOX_STROKE)).append("\"/>");
				if (p.cut()) {
					double dx = boxRight - DOTS_W, dy = p.bottom - DOTS_H;
					svg.append("<rect x=\"").append(num(dx)).append("\" y=\"").append(num(dy)).append("\" width=\"")
							.append(num(DOTS_W)).append("\" height=\"").append(num(DOTS_H))
							.append("\" fill=\"#FFFFFF\" stroke=\"#000000\" stroke-width=\"").append(num(CONNECTOR))
							.append("\"/>");
				}
			}
			double width = g.paneX + g.paneWidth;
			if (svg.length() > 0) {
				Element bc = fixed(doc, overlay, 0, 0, width, g.height);
				Element block = fo(doc, bc, "block");
				block.setAttribute("line-height", "0pt");
				block.setAttribute("font-size", "0pt");
				Element ifo = fo(doc, block, "instream-foreign-object");
				ifo.setAttribute("content-width", num(width) + "pt");
				ifo.setAttribute("content-height", num(g.height) + "pt");
				try {
					String s = "<svg xmlns=\"" + SVG_NS + "\" width=\"" + num(width) + "pt\" height=\"" + num(g.height)
							+ "pt\" viewBox=\"0 0 " + num(width) + " " + num(g.height) + "\">" + svg + "</svg>";
					Element svgEl = XmlUtils.getNewDocumentBuilder()
							.parse(new org.xml.sax.InputSource(new StringReader(s))).getDocumentElement();
					ifo.appendChild(doc.importNode(svgEl, true));
				} catch (Exception e) {
					log.warn("Balloons' strokes not drawn: " + e.getMessage());
				}
			}
			for (int i = 0; i < laid.size(); i++) {
				Placed p = placed.get(i);
				if (!p.drawn || !p.textShown) continue;
				Laid l = laid.get(i);
				// the first line's baseline where Word's label stands; the height only clips, with room for FOP's lines
				// rounded to the millipoint (a cut balloon's "extra", read off all its lines, can come out short) and
				// for a label's descent below a one-line balloon's text
				Element bc = fixed(doc, overlay, boxLeft + INSET, p.top + FIRST_BASELINE + firstAscent - baseline - l.extra,
						textWidth, p.linesShown * lineHeight + l.extra + 1);
				bc.setAttribute("overflow", "hidden");
				content(doc, bc, l.item, p.cut() ? kept(l.item, p.linesShown, heights) : l.item.paragraphs, false);
				if (p.cut()) {
					// the "..." box at the balloon's foot and right edge (gold-n4: 599.98 to 611.09, its bottom the box's)
					Element dots = fixed(doc, overlay, boxRight - DOTS_W, p.bottom - DOTS_H, DOTS_W, DOTS_H + 0.05);
					Element d = fo(doc, dots, "block");
					d.setAttribute("text-align", "center");
					if (labelFamily != null) d.setAttribute("font-family", labelFamily);
					d.setAttribute("font-size", num(dotsSize) + "pt");
					d.setAttribute("font-weight", "normal");
					d.setAttribute("color", "#000000");
					d.setAttribute("line-height", num(DOTS_H) + "pt");
					d.setAttributeNS(WORD_LAYOUT_NS, "docx4j:line-box", num(DOTS_H) + "pt");
					d.setAttributeNS(WORD_LAYOUT_NS, "docx4j:baseline", num(dotsBaseline) + "pt");
					d.setAttributeNS(WORD_LAYOUT_NS, "docx4j:line-rule", "auto");
					d.appendChild(doc.createTextNode(DOTS));
				}
			}
		}

		/** The range's inlines, start to end in document order, take the balloon's tint as their background. */
		private void tint(Document doc, Map<Integer, List<Laid>> byPage, Map<String, Element> markers) {
			List<Element> order = new ArrayList<>();
			Map<Element, Integer> index = new HashMap<>();
			collect(doc.getDocumentElement(), order, index);
			for (List<Laid> laid : byPage.values()) {
				for (Laid l : laid) {
					if (l.start == null) continue;
					Element s = markers.get(l.start.id), e = markers.get(l.end.id);
					Integer i0 = s == null ? null : index.get(s), i1 = e == null ? null : index.get(e);
					if (i0 == null || i1 == null || i1 <= i0) continue;
					String fill = hex(l.item.balloon.fill);
					for (int i = i0 + 1; i < i1; i++) {
						Element el = order.get(i);
						if (!"inline".equals(el.getLocalName()) || !FO_NS.equals(el.getNamespaceURI())) continue;
						if (!hasText(el) || el.hasAttribute("background-color")) continue;
						el.setAttribute("background-color", fill);
						tintHeight(el);
					}
				}
			}
		}
	}

	/**
	 * Word's tint covers the run's font's single-spaced height from the line's top (gold-n7); FOP's background covers
	 * the inline's own content (its ascender and descender), 8.29 against 10.58 on paper for 12pt Liberation Serif. So
	 * the inline is padded above to the line's top (the paragraph's baseline less the font's ascender) and below to
	 * the single-spaced height: padding on an inline moves no line (measured on gold-n3's live-text, every line
	 * identical), and the tint then matches Word's (182.04 to 192.61 against 182.04 to 192.62). Not under exact spacing,
	 * where Word's tint is the line box, nor where the metrics are unknown.
	 */
	private static void tintHeight(Element inline) {
		try {
			Element block = null;
			for (Node n = inline.getParentNode(); n instanceof Element; n = n.getParentNode()) {
				if ("block".equals(n.getLocalName()) && FO_NS.equals(n.getNamespaceURI())) {
					block = (Element) n;
					break;
				}
			}
			if (block == null) return;
			String baselineAttr = block.getAttributeNS(WORD_LAYOUT_NS, "baseline");
			if (baselineAttr.isEmpty() || "exact".equals(block.getAttributeNS(WORD_LAYOUT_NS, "line-rule"))) return;
			String family = inherited(inline, null, "font-family");
			String sizeAttr = inherited(inline, null, "font-size");
			if (family == null || sizeAttr == null || !sizeAttr.endsWith("pt")) return;
			String docFont = inherited(inline, WORD_LAYOUT_NS, "font");
			PhysicalFont pf = org.docx4j.convert.out.fo.ConversionFonts.physicalFontNamed(family);
			if (pf == null) return;
			org.docx4j.fonts.WordLineMetrics.Metrics m = org.docx4j.fonts.WordLineMetrics.get(docFont, pf);
			if (m == null || m.fallback) return;
			double size = length(sizeAttr), baseline = length(baselineAttr);
			double single = org.docx4j.fonts.WordLineMetrics.singleLineHeightPt(docFont, pf, size);
			double before = baseline - m.fopAscent * size, after = single - baseline - m.fopDescent * size;
			if (before > 0.005) {
				inline.setAttribute("padding-before", num(before) + "pt");
				inline.setAttribute("padding-before.conditionality", "retain");
			}
			if (after > 0.005) {
				inline.setAttribute("padding-after", num(after) + "pt");
				inline.setAttribute("padding-after.conditionality", "retain");
			}
		} catch (RuntimeException e) {
			log.debug("Tint left at the inline's height: " + e.getMessage());
		}
	}

	/** The attribute on the element or its nearest ancestor that has it. */
	private static String inherited(Element e, String ns, String name) {
		for (Node n = e; n instanceof Element; n = n.getParentNode()) {
			Element x = (Element) n;
			String v = ns == null ? x.getAttribute(name) : x.getAttributeNS(ns, name);
			if (v != null && !v.isEmpty()) return v;
		}
		return null;
	}

	/** A balloon with its anchors, as reported. */
	private static final class Laid {
		final Item item;
		final Anchor top, from, start, end;
		final int lines, order;
		final double extra, topLineBox, fromLineBox;
		/** The place of the thread's first balloon among the balloons, and this one's place in the thread. */
		int thread, inThread;

		Laid(Item item, Anchor top, Anchor from, Anchor start, Anchor end, int lines, double extra, int order,
				double topLineBox, double fromLineBox) {
			this.item = item;
			this.top = top;
			this.from = from;
			this.start = start;
			this.end = end;
			this.lines = lines;
			this.extra = extra;
			this.order = order;
			this.topLineBox = topLineBox;
			this.fromLineBox = fromLineBox;
		}
	}

	/** A page's size, text area and markup, from its page master. */
	static final class PageGeometry {
		final double height, textTop, bottomMargin, k, ty, paneX, paneWidth;

		PageGeometry(double height, double textTop, double bottomMargin, double k, double ty, double paneX,
				double paneWidth) {
			this.height = height;
			this.textTop = textTop;
			this.bottomMargin = bottomMargin;
			this.k = k;
			this.ty = ty;
			this.paneX = paneX;
			this.paneWidth = paneWidth;
		}
	}

	/** The FO's page sequences and their masters. */
	static final class Pages {
		final List<Element> sequences = new ArrayList<>();
		final Map<String, Element> masters = new HashMap<>();
		final Map<Integer, Element> overlays = new HashMap<>();

		Pages(Document doc) {
			Element root = doc.getDocumentElement();
			for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (!(n instanceof Element) || !FO_NS.equals(n.getNamespaceURI())) continue;
				Element e = (Element) n;
				if ("page-sequence".equals(e.getLocalName())) sequences.add(e);
				if ("layout-master-set".equals(e.getLocalName())) {
					for (Node m = e.getFirstChild(); m != null; m = m.getNextSibling()) {
						if (m instanceof Element && ((Element) m).hasAttribute("master-name")) {
							masters.put(((Element) m).getAttribute("master-name"), (Element) m);
						}
					}
				}
			}
		}

		/** The geometry of the sequence's first page master, or null where it carries no paint transform. */
		PageGeometry geometry(int sequence) {
			if (sequence < 0 || sequence >= sequences.size()) return null;
			Element spm = simplePageMaster(sequences.get(sequence).getAttribute("master-reference"), 0);
			if (spm == null) return null;
			String pt = spm.getAttributeNS(WORD_LAYOUT_NS, "paint-transform");
			String pane = spm.getAttributeNS(WORD_LAYOUT_NS, "markup-pane");
			if (pt.isEmpty() || pane.isEmpty()) return null;
			String[] t = pt.trim().split("\\s+"), p = pane.trim().split("\\s+");
			if (t.length != 3 || p.length != 4) return null;
			double k = Double.parseDouble(t[0]), pdfTy = Double.parseDouble(t[2]);
			double h = length(spm.getAttribute("page-height"));
			Element rb = child(spm, "region-body");
			double top = length(spm.getAttribute("margin-top")) + (rb == null ? 0 : length(rb.getAttribute("margin-top")));
			double bottom = length(spm.getAttribute("margin-bottom"))
					+ (rb == null ? 0 : length(rb.getAttribute("margin-bottom")));
			return new PageGeometry(h, top, bottom, k, h - k * h - pdfTy, Double.parseDouble(p[0]),
					Double.parseDouble(p[2]));
		}

		private Element simplePageMaster(String name, int depth) {
			Element m = masters.get(name);
			if (m == null || depth > 4) return null;
			if ("simple-page-master".equals(m.getLocalName())) return m;
			// a page-sequence-master: its first reference
			for (Element e : descendants(m)) {
				if (e.hasAttribute("master-reference")) {
					Element s = simplePageMaster(e.getAttribute("master-reference"), depth + 1);
					if (s != null) return s;
				}
			}
			return null;
		}

		/** The page's overlay, made in its sequence before the flow where it isn't there yet. */
		Element overlay(int sequence, int pageIndex) {
			Element o = overlays.get(pageIndex);
			if (o != null) return o;
			Element ps = sequences.get(sequence);
			Document doc = ps.getOwnerDocument();
			o = doc.createElementNS(FO_NS, "fo:static-content");
			o.setAttribute("flow-name", OVERLAY_PREFIX + pageIndex);
			Node before = null;
			for (Node n = ps.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (n instanceof Element && "flow".equals(n.getLocalName())) {
					before = n;
					break;
				}
			}
			ps.insertBefore(o, before);
			overlays.put(pageIndex, o);
			return o;
		}
	}

	/** The page sequence of a page some anchor was reported on. */
	private static int sequenceOf(AnchorPositions anchors, int pageIndex) {
		for (Anchor a : anchors.all().values()) {
			if (a.pageIndex == pageIndex) return a.pageSequence;
		}
		return -1;
	}

	/** "[" or "]": a stroke a line box tall, with serifs pointing into the range. */
	private static String bracket(double x, double top, double height, boolean open, String ink) {
		double s = open ? SERIF : -SERIF;
		double y1 = top + height;
		return "<path d=\"M " + num(x + s) + " " + num(top) + " Q " + num(x) + " " + num(top) + " " + num(x) + " "
				+ num(top + SERIF) + " L " + num(x) + " " + num(y1 - SERIF) + " Q " + num(x) + " " + num(y1) + " "
				+ num(x + s) + " " + num(y1) + "\" fill=\"none\" stroke=\"" + ink + "\" stroke-width=\""
				+ num(CONNECTOR) + "\"/>";
	}

	/** The single-spaced height of the paragraph a marker is in ({@code docx4j:line-box}), else 1em of 12pt. */
	private static double lineBox(Element marker) {
		for (Node n = marker; n != null; n = n.getParentNode()) {
			if (n instanceof Element && "block".equals(n.getLocalName())) {
				String v = ((Element) n).getAttributeNS(WORD_LAYOUT_NS, "line-box");
				if (!v.isEmpty()) return length(v);
			}
		}
		return 13.8;
	}

	/** The markers by id. */
	private static Map<String, Element> markers(Document doc) {
		Map<String, Element> m = new HashMap<>();
		org.w3c.dom.NodeList ws = doc.getElementsByTagNameNS(FO_NS, "wrapper");
		for (int i = 0; i < ws.getLength(); i++) {
			Element w = (Element) ws.item(i);
			String id = w.getAttribute("id");
			if (id.startsWith(CommentMarkers.ID_PREFIX)) m.put(id, w);
		}
		return m;
	}

	private static void collect(Element e, List<Element> order, Map<Element, Integer> index) {
		index.put(e, order.size());
		order.add(e);
		for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) collect((Element) n, order, index);
		}
	}

	private static boolean hasText(Element e) {
		for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n.getNodeType() == Node.TEXT_NODE && !n.getNodeValue().trim().isEmpty()) return true;
		}
		return false;
	}

	private static List<Element> descendants(Element e) {
		List<Element> out = new ArrayList<>();
		org.w3c.dom.NodeList all = e.getElementsByTagNameNS("*", "*");
		for (int i = 0; i < all.getLength(); i++) out.add((Element) all.item(i));
		return out;
	}

	private static Element child(Element e, String localName) {
		for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && localName.equals(n.getLocalName())) return (Element) n;
		}
		return null;
	}

	private static Element fo(Document doc, Element parent, String localName) {
		Element e = doc.createElementNS(FO_NS, "fo:" + localName);
		parent.appendChild(e);
		return e;
	}

	private static Element fixed(Document doc, Element parent, double left, double top, double width, double height) {
		Element bc = fo(doc, parent, "block-container");
		bc.setAttribute("absolute-position", "fixed");
		bc.setAttribute("left", num(left) + "pt");
		bc.setAttribute("top", num(top) + "pt");
		bc.setAttribute("width", num(width) + "pt");
		bc.setAttribute("height", num(height) + "pt");
		return bc;
	}

	/** Where a paragraph's words begin: 0, and each character after white space that isn't white space. */
	static int[] wordStarts(String para) {
		List<Integer> starts = new ArrayList<>();
		starts.add(0);
		for (int k = 1; k < para.length(); k++) {
			if (Character.isWhitespace(para.charAt(k - 1)) && !Character.isWhitespace(para.charAt(k))) starts.add(k);
		}
		int[] out = new int[starts.size()];
		for (int i = 0; i < out.length; i++) out[i] = starts.get(i);
		return out;
	}

	/** The measuring layout's anchor before word {@code word} of paragraph {@code para} of a comment's balloon. */
	static String wordId(int commentId, int para, int word) {
		return BALLOON_ID_PREFIX + commentId + "-" + para + "-" + word;
	}

	/** A paragraph's text: its runs' text, a tab or break as a space; deleted text left out. */
	static String text(Object content) {
		StringBuilder sb = new StringBuilder();
		new TraversalUtil(content, new TraversalUtil.CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				Object u = XmlUtils.unwrap(o);
				if (u instanceof org.docx4j.wml.Text) {
					String v = ((org.docx4j.wml.Text) u).getValue();
					if (v != null) sb.append(v);
				} else if (u instanceof org.docx4j.wml.R.Tab || u instanceof org.docx4j.wml.Br) {
					sb.append(' ');
				}
				return null;
			}
		});
		return sb.toString();
	}

	/** The physical family a document font is drawn in, as the FO names it; null where none is mapped. */
	private static String family(WordprocessingMLPackage pkg, String fontName) {
		if (fontName == null || fontName.isEmpty()) return null;
		try {
			PhysicalFont pf = pkg.getFontMapper().get(fontName);
			if (pf == null) {
				// a face the document doesn't use (BalloonText's, Segoe UI): mapped as its own fonts were
				org.docx4j.wml.Fonts table = null;
				if (pkg.getMainDocumentPart().getFontTablePart() != null) {
					table = pkg.getMainDocumentPart().getFontTablePart().getContents();
				}
				pkg.getFontMapper().populateFontMappings(Collections.singleton(fontName), table);
				pf = pkg.getFontMapper().get(fontName);
			}
			return pf == null ? null : pf.getName();
		} catch (Exception e) {
			return null;
		}
	}

	/**
	 * What a balloon's first line has over its others, in page units: the label's ascent over the text's, where it is
	 * greater (each above the baseline with its face's external leading, as fractions of the size), at the style's
	 * size. The label's descent never counts (gold-n8).
	 */
	static double firstExtra(double labelAscent, double textAscent, double sizePt) {
		return Math.max(0, labelAscent - textAscent) * sizePt;
	}

	/** Word's line metrics for a document font, mapped as {@link #family} maps it; null where they're unknown. */
	private static org.docx4j.fonts.WordLineMetrics.Metrics metrics(WordprocessingMLPackage pkg, String fontName) {
		if (family(pkg, fontName) == null) return null;
		PhysicalFont pf = pkg.getFontMapper().get(fontName);
		org.docx4j.fonts.WordLineMetrics.Metrics m = pf == null ? null : org.docx4j.fonts.WordLineMetrics.get(fontName, pf);
		return m == null || m.fallback ? null : m;
	}

	/** A length in points: pt, in, mm, cm, pc, px (at 96 dpi). */
	static double length(String v) {
		if (v == null) return 0;
		v = v.trim();
		if (v.isEmpty()) return 0;
		double f;
		String n;
		if (v.endsWith("pt")) { f = 1; n = v.substring(0, v.length() - 2); }
		else if (v.endsWith("in")) { f = 72; n = v.substring(0, v.length() - 2); }
		else if (v.endsWith("mm")) { f = 72 / 25.4; n = v.substring(0, v.length() - 2); }
		else if (v.endsWith("cm")) { f = 72 / 2.54; n = v.substring(0, v.length() - 2); }
		else if (v.endsWith("pc")) { f = 12; n = v.substring(0, v.length() - 2); }
		else if (v.endsWith("px")) { f = 0.75; n = v.substring(0, v.length() - 2); }
		else { f = 1; n = v; }
		try {
			return Double.parseDouble(n.trim()) * f;
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static double round2(double v) {
		return Math.round(v * 100) / 100.0;
	}

	static String hex(int rgb) {
		return String.format("#%06X", rgb & 0xFFFFFF);
	}

	static String num(double v) {
		return new BigDecimal(v).setScale(4, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
	}

	private static String serialize(Document doc) throws Exception {
		javax.xml.transform.Transformer t = XmlUtils.getTransformerFactory().newTransformer();
		t.setOutputProperty(javax.xml.transform.OutputKeys.INDENT, "no");
		t.setOutputProperty(javax.xml.transform.OutputKeys.ENCODING, "UTF-8");
		StringWriter out = new StringWriter();
		t.transform(new javax.xml.transform.dom.DOMSource(doc), new javax.xml.transform.stream.StreamResult(out));
		return out.toString();
	}

	/**
	 * Adds the balloons' fonts to the FOP configuration's renderers where they aren't declared, so that FOP draws the
	 * label and the text in the faces docx4j maps them to.
	 */
	public static void declareFonts(FOSettings settings, Set<String> fontNames) {
		if (fontNames.isEmpty() || settings.getFopConfig() == null) return;
		try {
			WordprocessingMLPackage pkg = (WordprocessingMLPackage) settings.getOpcPackage();
			org.docx4j.convert.out.fopconf.Fop extra = org.docx4j.fonts.fop.util.FopConfigUtil
					.createConfigurationObject(pkg.getFontMapper(), new LinkedHashSet<>(fontNames));
			org.docx4j.convert.out.fopconf.Fop config = settings.getFopConfig();
			if (extra.getRenderers() == null || config.getRenderers() == null) return;
			for (org.docx4j.convert.out.fopconf.Fop.Renderers.Renderer r : extra.getRenderers().getRenderer()) {
				if (r.getFonts() == null) continue;
				for (org.docx4j.convert.out.fopconf.Fop.Renderers.Renderer c : config.getRenderers().getRenderer()) {
					if (r.getMime() == null || !r.getMime().equals(c.getMime())) continue;
					if (c.getFonts() == null) {
						c.setFonts(r.getFonts());
						continue;
					}
					Set<String> declared = new java.util.HashSet<>();
					for (org.docx4j.convert.out.fopconf.Fonts.Font f : c.getFonts().getFont()) {
						for (org.docx4j.convert.out.fopconf.Fonts.Font.FontTriplet t : f.getFontTriplet()) {
							declared.add(t.getName() + "/" + t.getStyle() + "/" + t.getWeight());
						}
					}
					for (org.docx4j.convert.out.fopconf.Fonts.Font f : r.getFonts().getFont()) {
						boolean any = false;
						for (org.docx4j.convert.out.fopconf.Fonts.Font.FontTriplet t : f.getFontTriplet()) {
							if (!declared.contains(t.getName() + "/" + t.getStyle() + "/" + t.getWeight())) any = true;
						}
						if (any) c.getFonts().getFont().add(f);
					}
				}
			}
		} catch (Exception e) {
			log.warn("Balloons' fonts not declared: " + e.getMessage());
		}
	}

	/** Every marker's page in the final layout against the measured one; a report entry for each that moved. */
	public static int checkAnchors(AnchorPositions measured, AnchorPositions fin) {
		int moved = 0;
		for (Anchor a : measured.all().values()) {
			Anchor b = fin.get(a.id);
			if (b == null || b.pageIndex != a.pageIndex) {
				moved++;
				ConversionReport.warn(log, ANCHOR_MOVED, a.id + ": measured on page " + (a.pageIndex + 1)
						+ ", drawn on " + (b == null ? "none" : String.valueOf(b.pageIndex + 1)));
			}
		}
		return moved;
	}
}
