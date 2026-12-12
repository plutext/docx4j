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
	/** How far short of the page's right edge a box ends where the scale is held (both targets, gold-n9). */
	static final double HELD_RIGHT = 2.64;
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

	/**
	 * How a target draws a balloon, in page units. Word for Windows' are the constants above (CR-100 &#xa7;3.5). Word for
	 * Mac lays balloons out as Windows does but draws them on a grid of 0.24 page units (1/300in before the scale) and
	 * otherwise (&#xa7;3.8): corners 6.00, stroke 0.48, the box's right edge 257.04 and its foot 4.50 below its lines (the
	 * gap below it that much less, so the pitch is Windows'); the connector 0.24 wide, dashed 0.72 on and off, its knee
	 * 2.28 left of the pane and 6.12 below the box's top, from half a unit past the range's end; the brackets one path,
	 * the bar half a unit outside the range at its start and a unit and a half at its end, serifs a unit by one at the
	 * foot and one by two at the head; the label in Times New Roman where BalloonText is unset; a cut balloon's box
	 * "... [n]", rounded, 11.76 tall, as wide as its text and 9.05; a balloon's text drawn while its top is on the paper.
	 */
	static final class Decor {
		final boolean mac;
		final double boxLeft, boxRight, stroke, radius, connector, dash, kneeLeft, kneeDown, legStart;
		/** How much lower than Windows' its box's foot is drawn, its place in the stack being Windows'. */
		final double footExtra;
		final double dotsHeight, dotsRadius, dotsStroke;
		final String labelFallback;

		private Decor(boolean mac, double boxLeft, double boxRight, double stroke, double radius, double connector,
				double dash, double kneeLeft, double kneeDown, double legStart, double footExtra, double dotsHeight,
				double dotsRadius, double dotsStroke, String labelFallback) {
			this.mac = mac;
			this.boxLeft = boxLeft;
			this.boxRight = boxRight;
			this.stroke = stroke;
			this.radius = radius;
			this.connector = connector;
			this.dash = dash;
			this.kneeLeft = kneeLeft;
			this.kneeDown = kneeDown;
			this.legStart = legStart;
			this.footExtra = footExtra;
			this.dotsHeight = dotsHeight;
			this.dotsRadius = dotsRadius;
			this.dotsStroke = dotsStroke;
			this.labelFallback = labelFallback;
		}

		static final Decor WINDOWS = new Decor(false, BOX_LEFT, BOX_RIGHT, BOX_STROKE, RADIUS, CONNECTOR, CONNECTOR,
				KNEE_LEFT, KNEE_DOWN, 0, 0, DOTS_H, 0, CONNECTOR, "Segoe UI");
		/** Word for Mac's grid unit, 1/300in in page units. */
		static final double U = 0.24;
		/** The Mac's box foot: 4.50 below its lines, where Windows' is the pitch's pad less its gap at k 0.76. */
		static final Decor MAC = new Decor(true, 100 * U, 257.04, 2 * U, 25 * U, U, 3 * U, 9.5 * U, 25.5 * U, U / 2,
				4.50 - (PITCH_PAD - 1.12 / K0), 49.5 * U, 19 * U, U, "Times New Roman");

		static Decor of(Target target) {
			return target == Target.MAC ? MAC : WINDOWS;
		}

		/**
		 * The geometry balloons are placed in on a page. The Mac stacks as Windows does at Letter's k (line-30's 30
		 * boxes: its pitches within 0.01 of Windows', where its own k's gap would have cut an eleventh balloon).
		 */
		BalloonPlacement.Geometry geometry(PageGeometry g) {
			return mac ? BalloonPlacement.Geometry.mac(g.height, g.textTop, g.bottomMargin, g.k, g.ty, 1.12 / K0)
					: BalloonPlacement.Geometry.windows(g.height, g.textTop, g.bottomMargin, g.k, g.ty);
		}

		/** A box's height less its lines in that geometry (the first line's extra apart), for its place. */
		double pad(BalloonPlacement.Geometry geometry) {
			return PITCH_PAD - geometry.gap;
		}

		/**
		 * The box's left on the page. The Mac's is round((W &#x2212; mr) 300/72 + 129) of its units, where its pane starts
		 * at ceil(... + 29): Letter's box 100 units into the pane, A4's 99 (scale-a4), A4 landscape's 100.
		 */
		double boxX(PageGeometry g) {
			if (!mac || Double.isNaN(g.width) || Double.isNaN(g.rightMargin)) return g.paneX + boxLeft;
			return Math.round((g.width - g.rightMargin) * 300 / 72 + 129) * U;
		}

		/**
		 * The box's right on the page: {@code boxRight} less {@code boxLeft} from its left; where the scale is held
		 * (the pane reaching the page's right edge, past the law's range), 2.64 short of that edge on both targets, the
		 * box widened with the pane (gold-n9's rm-288 and rm-360: 609.36 on Letter, Windows at k 1 and the Mac at 296).
		 */
		double boxRightX(PageGeometry g, double x) {
			if (held(g)) return Math.max(x, g.width - HELD_RIGHT);
			return x + boxRight - boxLeft;
		}

		/** Whether the page's scale was held past the law's range: its pane ends at the page's right edge. */
		static boolean held(PageGeometry g) {
			return !Double.isNaN(g.width) && Math.abs(g.paneX + g.paneWidth - g.width) < 0.005;
		}

		/** The connector's knee: the Mac's round((W &#x2212; mr) 300/72 + 19) units and a half (a stroke's middle). */
		double kneeX(PageGeometry g) {
			if (!mac || Double.isNaN(g.width) || Double.isNaN(g.rightMargin)) return g.paneX - kneeLeft;
			return (Math.round((g.width - g.rightMargin) * 300 / 72 + 19) + 0.5) * U;
		}

		/** A y in page units as the Mac draws it, on its grid; Windows' as placed. */
		double snap(double y) {
			return mac ? Math.round(y / U) * U : y;
		}

		/** "[" or "]" at the range's start or end, on a line {@code height} tall from {@code top}. */
		String bracket(double x, double top, double height, boolean open, String ink) {
			if (!mac) return BalloonOverlays.bracket(x, top, height, open, ink);
			double bar = open ? x - U / 2 : x + 1.5 * U, serif = open ? bar + U : bar - U, y1 = top + height;
			return "<polyline points=\"" + num(serif) + "," + num(top + U / 2) + " " + num(bar) + "," + num(top + 2.5 * U) + " "
					+ num(bar) + "," + num(y1 - U / 2) + " " + num(serif) + "," + num(y1 + U / 2)
					+ "\" fill=\"none\" stroke=\"" + ink + "\" stroke-width=\"" + num(U) + "\"/>";
		}
	}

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

	/**
	 * A stretch of a comment paragraph's text in one document font (null: the comment text's default face) and one
	 * colour (0xRRGGBB, or -1 for none or auto: the balloon's text colour).
	 */
	static final class Span {
		final String text, font;
		final int color, highlight;
		final boolean underline;

		Span(String text, String font) {
			this(text, font, -1, false, -1);
		}

		Span(String text, String font, int color, boolean underline, int highlight) {
			this.text = text;
			this.font = font;
			this.color = color;
			this.underline = underline;
			this.highlight = highlight;
		}

		/** This span's formatting on other text. */
		Span with(String text) {
			return new Span(text, font, color, underline, highlight);
		}
	}

	/**
	 * One balloon: its label and colours, and its comment's paragraphs: as text, as spans by document font (each run's
	 * own face and each character's script, as the body's runs are chosen), and each paragraph mark's font.
	 */
	static final class Item {
		final CommentBalloons.Balloon balloon;
		final List<String> paragraphs;
		final List<List<Span>> spans;
		final List<String> marks;

		Item(CommentBalloons.Balloon balloon, List<String> paragraphs) {
			this(balloon, paragraphs, null, null);
		}

		Item(CommentBalloons.Balloon balloon, List<String> paragraphs, List<List<Span>> spans, List<String> marks) {
			this.balloon = balloon;
			this.paragraphs = paragraphs;
			if (spans == null || spans.size() != paragraphs.size()) {
				spans = new ArrayList<>();
				for (String p : paragraphs) {
					spans.add(p.isEmpty() ? Collections.<Span>emptyList() : Collections.singletonList(new Span(p, null)));
				}
			}
			this.spans = spans;
			this.marks = marks != null && marks.size() == paragraphs.size() ? marks
					: Collections.<String>nCopies(paragraphs.size(), null);
		}
	}

	/** A face's Word line as factors of the size: its ascent (with the external leading) and its descent. */
	static final class Face {
		final String font, family;
		final double ascent, descent;

		Face(String font, String family, double ascent, double descent) {
			this.font = font;
			this.family = family;
			this.ascent = ascent;
			this.descent = descent;
		}

		double line() {
			return ascent + descent;
		}
	}

	/**
	 * A balloon's lines as the measuring layout broke them: each line's height (Word's: the greatest ascent and the
	 * greatest descent of the faces on it, at the style's size), the first line's text ascent, and each segment's line.
	 */
	static final class Lines {
		final double[] heights;
		final double firstAscent;
		final int[][] lineOf;

		Lines(double[] heights, double firstAscent, int[][] lineOf) {
			this.heights = heights;
			this.firstAscent = firstAscent;
			this.lineOf = lineOf;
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
		/** BalloonText's own size (the layout's), in points; and the label's ascent as a factor of it. */
		final double sizePt, labelAscent;
		/** The faces the comments' text is in, by document font ("" the default face, the comment text style's). */
		final Map<String, Face> faces = new HashMap<>();
		final Face defaultFace;
		/** The main FO's root attributes, for the measuring FO (Word mode reads them). */
		private final Map<String[], String> rootAttributes = new LinkedHashMap<>();
		/** How this target draws. */
		final Decor decor;
		/** The label's face, for the width of the Mac's "... [n]"; null where it isn't found. */
		PhysicalFont labelPhysical;
		/** The Mac's cut balloons by comment id: their number, in the order Word numbers them (&#xa7;3.8). */
		final Map<Integer, Integer> cutNumbers = new LinkedHashMap<>();
		/** The Mac's cut balloons in their numbers' order, with the page each is on, for the appended pages. */
		final List<Cut> cuts = new ArrayList<>();
		/** The Mac's appended pages' entries by comment id: author, date and the text as formatted. */
		final Map<Integer, MacAppendix.Entry> entries = new HashMap<>();
		/** The label face's line (Word's: its ascent, descent and external leading) as a factor of its size. */
		double labelLine = 1.33;

		Plan(WordprocessingMLPackage pkg, Target target, List<Integer> references, String fo) {
			this.target = target;
			this.decor = Decor.of(target);
			MainDocumentPart main = pkg.getMainDocumentPart();
			// in the comments part's order, in which a fresh Word gives the comment authors their inks (gold-n10)
			Map<Integer, CommentBalloons.Comment> comments = new LinkedHashMap<>();
			Map<Integer, List<String>> texts = new HashMap<>();
			Map<Integer, List<List<Span>>> spansOf = new HashMap<>();
			Map<Integer, List<String>> marksOf = new HashMap<>();
			// each character's document font as the body's are chosen (the run's own face, through its paragraph's
			// style, its character style and its direct formatting; the script's slot): gold-n8's from-run, and the
			// 118's 115a9fa36c (a Verdana run in a Times New Roman comment)
			RunFontSelector selector = null;
			org.docx4j.model.PropertyResolver resolver = null;
			try {
				resolver = main.getPropertyResolver();
				selector = new RunFontSelector(pkg, new org.docx4j.anon.RunFontCharVisitorMinimal(),
						RunFontSelector.RunFontActionType.XHTML);
			} catch (Exception e) {
				log.debug("Balloon text in the default face: " + e.getMessage());
			}
			// a run's theme colour as Word draws it, through the document's theme (gold-n10's Hyperlink style: 467886)
			org.docx4j.model.color.ThemeColors theme = org.docx4j.model.properties.PropertyFactory.themeColors(pkg);
			CommentsPart cp = main.getCommentsPart();
			if (cp != null) {
				try {
					for (Comments.Comment c : cp.getContents().getComment()) {
						if (c.getId() == null) continue;
						List<String> paraIds = new ArrayList<>();
						List<String> paras = new ArrayList<>();
						List<List<Span>> spans = new ArrayList<>();
						List<String> marks = new ArrayList<>();
						List<org.docx4j.wml.P> ps = new ArrayList<>();
						for (Object o : c.getContent()) paragraphs(o, ps);
						for (org.docx4j.wml.P p : ps) {
							if (p.getParaId() != null) paraIds.add(p.getParaId());
							List<Span> sp = new ArrayList<>();
							StringBuilder t = new StringBuilder();
							marks.add(read(p, selector, resolver, theme, sp, t));
							paras.add(t.toString());
							spans.add(sp);
						}
						comments.put(c.getId().intValue(),
								new CommentBalloons.Comment(c.getId().intValue(), c.getAuthor(), c.getInitials(), paraIds));
						if (decor.mac) entries.put(c.getId().intValue(), MacAppendix.read(c, selector, resolver, theme));
						texts.put(c.getId().intValue(), paras);
						spansOf.put(c.getId().intValue(), spans);
						marksOf.put(c.getId().intValue(), marks);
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
			for (CommentBalloons.Balloon b : CommentBalloons.of(target, references, comments, extended, revisionAuthors(main),
					hasPeoplePart(pkg))) {
				List<String> paras = texts.get(b.commentId);
				if (paras == null || paras.isEmpty()) items.add(new Item(b, Collections.singletonList("")));
				else items.add(new Item(b, paras, spansOf.get(b.commentId), marksOf.get(b.commentId)));
			}

			// BalloonText's face and size, Segoe UI 9pt where the style is absent; the text's default face the comment
			// text style's (its chain to Normal and the document's defaults: gold-n8's from-normal and
			// from-commenttext), at BalloonText's size whatever the comment's own (run-size). The styles by Word's
			// invariant names, then by the English ids: a localised Word writes its own ids (German Kommentartext,
			// Sprechblasentext)
			// Segoe UI on Windows, Times New Roman on the Mac (CR-100 &#xa7;3.6)
			String labelFont = decor.labelFallback;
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
					String textStyle = styleId(styles, "annotation text", "CommentText");
					if (textStyle == null) textStyle = main.getPropertyResolver().getDefaultParagraphStyleId();
					RPr ct = textStyle == null ? null : main.getPropertyResolver().getEffectiveRPr(textStyle);
					if (ct != null && ct.getRFonts() != null) defaults = ct.getRFonts();
					String balloonStyle = styleId(styles, "Balloon Text", "BalloonText");
					if (balloonStyle != null) {
						RPr rPr = main.getPropertyResolver().getEffectiveRPr(balloonStyle);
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
			this.sizePt = sizePt;
			this.textWidth = decor.boxRight - decor.boxLeft - INSET - INSET_RIGHT;
			String tf = family(pkg, textFont);
			// Word's lines at the style's own size, not the size drawn (gold-n8: Calibri's 8.349 on paper at k 0.76 is
			// its single line at 9pt): each the greatest ascent above the baseline (with the external leading) and the
			// greatest descent of the faces on it; the first as tall as the greater of the label's ascent and the
			// text's, plus the text's descent (the label's descent never counts: Segoe UI over Times New Roman, an Arial
			// label over Calibri). Faces whose metrics are unknown take Aptos's, Word's default.
			this.defaultFace = face(pkg, textFont, tf);
			faces.put("", defaultFace);
			double labelAscent = LABEL_ASCENT;
			try {
				org.docx4j.fonts.WordLineMetrics.Metrics lm = metrics(pkg, labelFont);
				if (lm != null) labelAscent = lm.winAscent + lm.externalLeading;
				if (lm != null) labelLine = lm.winAscent + lm.winDescent + lm.externalLeading;
			} catch (RuntimeException e) {
				log.debug("Balloon label metrics: " + e.getMessage());
			}
			this.labelAscent = labelAscent;
			for (Item item : items) {
				for (List<Span> sp : item.spans) {
					for (Span s : sp) {
						if (s.font != null && !faces.containsKey(s.font)) faces.put(s.font, face(pkg, s.font, tf));
					}
				}
				for (String m : item.marks) {
					if (m != null && !faces.containsKey(m)) faces.put(m, face(pkg, m, tf));
				}
			}
			for (Face f : faces.values()) {
				if (f.font != null && f.family != null) fontNames.add(f.font);
			}
			this.lineHeight = defaultFace.line() * sizePt;
			this.baseline = defaultFace.ascent * sizePt;
			this.firstAscent = Math.max(labelAscent, defaultFace.ascent) * sizePt;
			this.firstExtra = firstExtra(labelAscent, defaultFace.ascent, sizePt);
			// the "...": the label's face at the style's own size, its line centred in the "..." box by the face's
			// Windows metrics (gold-n4: baseline 7.11 below the box's top on paper, Segoe UI 6.84)
			this.dotsSize = sizePt;
			double dh = decor.dotsHeight;
			double db = dh / 2 + 0.41 * sizePt;
			try {
				org.docx4j.fonts.WordLineMetrics.Metrics m = metrics(pkg, labelFont);
				if (m != null) db = (dh - (m.winAscent + m.winDescent) * sizePt) / 2 + m.winAscent * sizePt;
			} catch (RuntimeException e) {
				log.debug("Balloon label metrics: " + e.getMessage());
			}
			this.dotsBaseline = db;
			try {
				this.labelPhysical = pkg.getFontMapper() == null ? null : pkg.getFontMapper().get(labelFont);
			} catch (RuntimeException e) {
				this.labelPhysical = null;
			}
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
					content(doc, b, item, item.spans, true);
				}
				return serialize(doc);
			} catch (Exception e) {
				throw new IllegalStateException("measuring FO: " + e.getMessage(), e);
			}
		}

		/** The face a span (or a paragraph mark) is in: its document font's, else the default. */
		Face faceOf(String font) {
			Face f = font == null ? null : faces.get(font);
			return f != null ? f : defaultFace;
		}

		/**
		 * A balloon's paragraphs, the label bold before the first, each span an inline in its face with its single line
		 * as the line-height and its document font named (docx4j:font), so that Word's line mode gives each line the
		 * greatest ascent and descent of the faces on it, as Word does. With {@code wordMarkers} (the measuring layout),
		 * an anchor before each segment (each word after white space, and each span), whose line the renderer reports
		 * ({@link #lines}).
		 */
		private void content(Document doc, Element parent, Item item, List<List<Span>> paragraphs, boolean wordMarkers) {
			boolean first = true;
			for (int j = 0; j < paragraphs.size(); j++) {
				List<Span> spans = paragraphs.get(j);
				String mark = j < item.marks.size() ? item.marks.get(j) : null;
				Face pf = spans.isEmpty() ? faceOf(mark) : faceOf(spans.get(0).font);
				String family = pf.family != null ? pf.family : textFamily;
				Element p = fo(doc, parent, "block");
				if (family != null) p.setAttribute("font-family", family);
				p.setAttribute("font-size", num(size) + "pt");
				p.setAttribute("line-height", num(pf.line() * sizePt) + "pt");
				// Word's line: the box, the baseline in it, no leading (fop/CR-031's hints, as body paragraphs carry)
				p.setAttributeNS(WORD_LAYOUT_NS, "docx4j:line-box", num(pf.line() * sizePt) + "pt");
				p.setAttributeNS(WORD_LAYOUT_NS, "docx4j:baseline", num(pf.ascent * sizePt) + "pt");
				p.setAttributeNS(WORD_LAYOUT_NS, "docx4j:line-rule", "auto");
				// a w:br in the comment breaks its line
				p.setAttribute("linefeed-treatment", "preserve");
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
					// the label raises no line: its line is the text's, the first line's extra is the balloon's
					// (firstExtra), and its descent never counts in Word; half the text's pitch keeps both its
					// ascent and descent inside the text's in Word's line mode, which splits a run's pitch by its
					// face's share
					label.setAttribute("line-height", num(lineHeight / 2) + "pt");
					label.appendChild(doc.createTextNode(item.balloon.label));
					first = false;
				}
				if (spans.isEmpty()) {
					// an empty paragraph after the first is a line of its own, as in Word (the 118's 0edc50c464: a
					// comment ending with an empty w:p, two lines tall); a zero-width space alone gives FOP no line
					if (wordMarkers) marker(doc, p, wordId(item.balloon.commentId, j, 0));
					p.appendChild(doc.createTextNode(labelled ? "​" : " "));
					continue;
				}
				int[][] segs = segments(spans);
				int seg = 0, offset = 0;
				for (int s = 0; s < spans.size(); s++) {
					Span span = spans.get(s);
					Face f = faceOf(span.font);
					Element in = fo(doc, p, "inline");
					if (f.family != null) in.setAttribute("font-family", f.family);
					if (span.font != null) in.setAttributeNS(WORD_LAYOUT_NS, "docx4j:font", span.font);
					// a run's own colour, as Word draws it in the balloon (the 118: a hyperlink's 0563C1, 222222),
					// faded with a resolved comment (0563C1 to B3D8FD)
					if (span.color >= 0) {
						in.setAttribute("color", hex(item.balloon.resolved ? CommentBalloons.fade(span.color) : span.color));
					}
					// its underline, in the text's colour, and its highlight, never faded (gold-n10's resolved-mix)
					if (span.underline) in.setAttribute("text-decoration", "underline");
					if (span.highlight >= 0) in.setAttribute("background-color", hex(span.highlight));
					in.setAttribute("line-height", num(f.line() * sizePt) + "pt");
					int end = offset + span.text.length();
					if (!wordMarkers) {
						in.appendChild(doc.createTextNode(span.text));
					} else {
						while (seg < segs.length && segs[seg][0] < end) {
							int from = segs[seg][0], to = seg + 1 < segs.length ? Math.min(segs[seg + 1][0], end) : end;
							marker(doc, in, wordId(item.balloon.commentId, j, seg));
							in.appendChild(doc.createTextNode(span.text.substring(from - offset, to - offset)));
							seg++;
						}
					}
					offset = end;
				}
			}
		}

		/**
		 * A balloon's lines from the measuring layout: each segment's line (its line's top), each line's height Word's
		 * (the greatest ascent and descent of the faces on it, at the style's size; an empty paragraph's line its mark's
		 * face), and the first line's text ascent. Null where a segment's line wasn't reported.
		 */
		Lines lines(Item item, AnchorPositions heights) {
			int c = item.balloon.commentId;
			Anchor block = heights == null ? null : heights.get(BALLOON_ID_PREFIX + c);
			if (block == null || Double.isNaN(block.top)) return null;
			// by line top: the greatest ascent and descent of the faces starting a segment there, and the last such
			// segment's face (a word broken across lines carries it onto the next)
			TreeMap<Double, double[]> byTop = new TreeMap<>();
			double[][] tops = new double[item.spans.size()][];
			for (int j = 0; j < item.spans.size(); j++) {
				List<Span> spans = item.spans.get(j);
				int[][] segs = spans.isEmpty() ? new int[][] { { 0, -1 } } : segments(spans);
				tops[j] = new double[segs.length];
				for (int i = 0; i < segs.length; i++) {
					Anchor a = heights.get(wordId(c, j, i));
					if (a == null || Double.isNaN(a.lineContentTop) || a.pageIndex != block.pageIndex) return null;
					double key = round2(a.lineContentTop);
					tops[j][i] = key;
					Face f = segs[i][1] < 0 ? faceOf(item.marks.get(j)) : faceOf(spans.get(segs[i][1]).font);
					double[] m = byTop.computeIfAbsent(key, k -> new double[4]);
					m[0] = Math.max(m[0], f.ascent);
					m[1] = Math.max(m[1], f.descent);
					m[2] = f.ascent;
					m[3] = f.descent;
				}
			}
			if (byTop.isEmpty()) return null;
			// a line no segment starts on (a long word or a URL broken across it, at a hyphen or anywhere) shows as a
			// gap of more than one line to the next line reported, or to the block's foot: it is the broken word's
			List<Double> keys = new ArrayList<>(byTop.keySet());
			List<Double> heightsOut = new ArrayList<>();
			Map<Double, Integer> index = new HashMap<>();
			for (int k = 0; k < keys.size(); k++) {
				double[] m = byTop.get(keys.get(k));
				double line = (m[0] + m[1]) * sizePt;
				index.put(keys.get(k), heightsOut.size());
				heightsOut.add(line);
				double next = k + 1 < keys.size() ? keys.get(k + 1) : (Double.isNaN(block.bottom) ? Double.NaN : block.bottom);
				if (Double.isNaN(next)) continue;
				double rest = next - keys.get(k) - line, carried = (m[2] + m[3]) * sizePt;
				for (int guard = 0; rest > carried / 2 && carried > 0 && guard < 10000; guard++) {
					heightsOut.add(carried);
					rest -= carried;
				}
			}
			double[] h = new double[heightsOut.size()];
			for (int k = 0; k < h.length; k++) h[k] = heightsOut.get(k);
			int[][] lineOf = new int[tops.length][];
			for (int j = 0; j < tops.length; j++) {
				lineOf[j] = new int[tops[j].length];
				for (int i = 0; i < tops[j].length; i++) lineOf[j][i] = index.get(tops[j][i]);
			}
			return new Lines(h, byTop.firstEntry().getValue()[0] * sizePt, lineOf);
		}

		/**
		 * Where a cut balloon's text ends: {paragraph, character} of the first segment on line {@code shown} or later,
		 * the label and as many words as fit, as Word draws it (gold-n4's line-30: "C12.01 C12.02 C12.03 C12.04" and
		 * the "..."); null for all of it, as where the segments' lines weren't reported (the overlay's clip then hides
		 * the rest).
		 */
		int[] cut(Item item, int shown, Lines lines) {
			if (lines == null) return null;
			for (int j = 0; j < item.spans.size(); j++) {
				List<Span> spans = item.spans.get(j);
				int[][] segs = spans.isEmpty() ? new int[][] { { 0, -1 } } : segments(spans);
				for (int i = 0; i < segs.length; i++) {
					if (lines.lineOf[j][i] >= shown) return new int[] { j, segs[i][0] };
				}
			}
			return null;
		}

		/** A cut balloon's paragraphs as text, to its cut ({@link #cut}). */
		List<String> kept(Item item, int shown, AnchorPositions heights) {
			int[] cut = cut(item, shown, lines(item, heights));
			if (cut == null) return item.paragraphs;
			List<String> out = new ArrayList<>(item.paragraphs.subList(0, cut[0]));
			if (cut[1] > 0) out.add(item.paragraphs.get(cut[0]).substring(0, cut[1]).replaceAll("\\s+$", ""));
			return out;
		}

		/** A cut balloon's paragraphs as spans, to its cut. */
		List<List<Span>> keptSpans(Item item, int[] cut) {
			if (cut == null) return item.spans;
			List<List<Span>> out = new ArrayList<>(item.spans.subList(0, cut[0]));
			if (cut[1] > 0) {
				List<Span> part = new ArrayList<>();
				int offset = 0;
				for (Span s : item.spans.get(cut[0])) {
					if (offset >= cut[1]) break;
					String t = s.text.substring(0, Math.min(s.text.length(), cut[1] - offset));
					offset += s.text.length();
					part.add(s.with(t));
				}
				if (!part.isEmpty()) {
					Span last = part.get(part.size() - 1);
					part.set(part.size() - 1, last.with(last.text.replaceAll("\\s+$", "")));
				}
				out.add(part);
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
				// a reply is drawn over its parent's range where the parent's is live: its brackets, its connector and
				// its line are the parent's, whatever its own (gold-n10's overlap d, a reply's range wider than its
				// parent's: both connectors from the parent's end). Under a dead parent it keeps its own (gold-n5's
				// corpus-shape)
				int pid = item.balloon.parentId;
				boolean overParent = false;
				if (pid >= 0) {
					Anchor ps = anchors.get(CommentMarkers.startId(pid)), pe = anchors.get(CommentMarkers.endId(pid));
					if (ps != null && pe != null) {
						s = ps;
						e = pe;
						overParent = true;
					}
				}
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
				// a block's report (the fork's for a marker it found among blocks) has no line: its top stands in
				if (Double.isNaN(top.top()) || Double.isNaN(top.x)) {
					ConversionReport.warn(log, NOT_PLACED, "comment " + c + ": its anchor has no position; no balloon");
					continue;
				}
				// the balloon's lines: as the measuring layout broke them, each Word's height for the faces on it;
				// else its height in lines of its first face
				Lines ls = lines(item, heights);
				double[] lh;
				double textAscent;
				if (ls != null) {
					lh = ls.heights;
					textAscent = ls.firstAscent;
				} else {
					List<Span> sp0 = item.spans.isEmpty() ? Collections.<Span>emptyList() : item.spans.get(0);
					Face f0 = sp0.isEmpty() ? faceOf(item.marks.isEmpty() ? null : item.marks.get(0)) : faceOf(sp0.get(0).font);
					double line = f0.line() * sizePt;
					int n = 1;
					Anchor h = heights == null ? null : heights.get(BALLOON_ID_PREFIX + c);
					if (h != null && !Double.isNaN(h.top) && !Double.isNaN(h.bottom)) {
						n = Math.max(1, (int) Math.round((h.bottom - h.top) / line));
					} else {
						log.warn("comment " + c + ": no height measured; one line");
					}
					lh = new double[n];
					java.util.Arrays.fill(lh, line);
					textAscent = f0.ascent * sizePt;
				}
				double labelAsc = labelAscent * sizePt;
				Laid laid = new Laid(item, top, from, live ? s : null, live ? e : null, lh, textAscent,
						Math.max(labelAsc, textAscent), Math.max(0, labelAsc - textAscent), ls, order++,
						lineBox(markers.get(top.id)), lineBox(markers.get(from.id)));
				// a range ending straight after a table: Word draws its "[" and tints it to the table's end (gold-n5's
				// cell-to-body; CommentMarkers.deadEnd left its tint end there)
				if (!live && s != null && e == null && markers.containsKey(CommentMarkers.tintEndId(c))) laid.deadStart = s;
				// the Mac draws a reply's range once, in its parent's ink (reply-live); both Words draw a reference alone
				// as "[]" there, as an empty range (gold-n3's ref-only)
				laid.overParent = overParent;
				if (s == null && e == null && r != null) laid.refOnly = r;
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
					String ink = hex(l.item.balloon.ink);
					if (decor.mac && l.overParent) continue;
					if (l.refOnly != null) {
						Anchor ra = l.refOnly;
						if (!Double.isNaN(ra.top()) && !Double.isNaN(ra.x)) {
							double h = lineBox(markers.get(ra.id));
							svgExtra.computeIfAbsent(ra.pageIndex, k -> new ArrayList<>()).add(decor.bracket(ra.x, ra.top(), h, true, ink));
							svgExtra.computeIfAbsent(ra.pageIndex, k -> new ArrayList<>()).add(decor.bracket(ra.x, ra.top(), h, false, ink));
						}
						continue;
					}
					if (l.start == null) {
						Anchor d = l.deadStart;
						if (d != null && !Double.isNaN(d.top()) && !Double.isNaN(d.x)) {
							svgExtra.computeIfAbsent(d.pageIndex, k -> new ArrayList<>())
									.add(decor.bracket(d.x, d.top(), lineBox(markers.get(d.id)), true, ink));
						}
						continue;
					}
					if (!Double.isNaN(l.start.top()) && !Double.isNaN(l.start.x)) {
						svgExtra.computeIfAbsent(l.start.pageIndex, k -> new ArrayList<>())
								.add(decor.bracket(l.start.x, l.start.top(), lineBox(markers.get(l.start.id)), true, ink));
					}
					if (!Double.isNaN(l.end.top()) && !Double.isNaN(l.end.x)) {
						svgExtra.computeIfAbsent(l.end.pageIndex, k -> new ArrayList<>())
								.add(decor.bracket(l.end.x, l.end.top(), lineBox(markers.get(l.end.id)), false, ink));
					}
				}
			}

			Set<Integer> overlaid = new LinkedHashSet<>(byPage.keySet());
			overlaid.addAll(svgExtra.keySet());
			for (int pageIndex : overlaid) {
				List<Laid> laid = byPage.getOrDefault(pageIndex, Collections.emptyList());
				int sequence = !laid.isEmpty() ? laid.get(0).top.pageSequence : sequenceOf(anchors, pageIndex);
				PageGeometry g = pages.geometry(sequence, anchors.pageMaster(pageIndex));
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
					int t = Double.compare(round2(a.top.top()), round2(b.top.top()));
					if (t != 0) return t;
					t = Double.compare(a.top.x, b.top.x);
					if (t != 0) return t;
					t = Integer.compare(a.thread, b.thread);
					return t != 0 ? t : Integer.compare(a.inThread, b.inThread);
				});
				// a box is its lines, the first's extra (a taller label), and the pitch's pad less the gap below it
				BalloonPlacement.Geometry geometry = decor.geometry(g);
				List<BalloonPlacement.Balloon> balloons = new ArrayList<>(laid.size());
				for (Laid l : laid) {
					balloons.add(new BalloonPlacement.Balloon(l.top.top(), decor.pad(geometry) + l.firstExtra,
							l.lineHeights));
				}
				List<Placed> placed = BalloonPlacement.place(balloons, geometry);
				if (decor.mac) number(pageIndex, laid, placed);
				Element overlay = pages.overlay(sequence, pageIndex);
				drawPage(doc, overlay, g, pageIndex, laid, placed, svgExtra.get(pageIndex), heights);
			}

			// the ranges' tints
			tint(doc, byPage, markers);

			// Word for Mac's pages listing the balloons it cut
			if (decor.mac) {
				try {
					MacAppendix.append(doc, this, entries);
				} catch (RuntimeException e) {
					ConversionReport.warn(log, NOT_PLACED, "the appended pages of cut comments left out: " + e);
				}
			}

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

		/**
		 * Word for Mac's numbers for one page's cut balloons, after those of the pages before: by anchor line down the
		 * page, and along a line from its last balloon back to its first (CR-100 &#xa7;3.8: line-30's [1] is AP30, the
		 * stack's end; every-line-3's [1] AP1; many-60's AP1 [2], AP2 [1]), whether or not the box is on the paper.
		 */
		private void number(int pageIndex, List<Laid> laid, List<Placed> placed) {
			TreeMap<Double, List<Integer>> byLine = new TreeMap<>();
			for (int i = 0; i < laid.size(); i++) {
				if (placed.get(i).cut()) byLine.computeIfAbsent(round2(laid.get(i).top.top()), k -> new ArrayList<>()).add(i);
			}
			for (List<Integer> line : byLine.values()) {
				for (int j = line.size() - 1; j >= 0; j--) {
					Laid l = laid.get(line.get(j));
					int c = l.item.balloon.commentId;
					if (cutNumbers.containsKey(c)) continue;
					cutNumbers.put(c, cutNumbers.size() + 1);
					cuts.add(new Cut(l.item, pageIndex));
				}
			}
		}

		/** A cut balloon's "..." (Windows) or "... [n]" (the Mac). */
		String dotsText(int commentId) {
			Integer n = cutNumbers.get(commentId);
			return decor.mac && n != null ? DOTS + " [" + n + "]" : DOTS;
		}

		/**
		 * The width of a cut balloon's "..." box: Windows' 11.1 on paper; the Mac's its text and 9.05 (4.44 and 4.61 each
		 * side, line-30's "... [19]" 32.40 wide), on the Mac's grid.
		 */
		double dotsWidth(int commentId) {
			if (!decor.mac) return DOTS_W;
			String t = dotsText(commentId);
			double w;
			try {
				w = labelPhysical == null ? Double.NaN : org.docx4j.fonts.TextMeasurer.widthPt(t, labelPhysical, dotsSize);
			} catch (RuntimeException e) {
				w = Double.NaN;
			}
			if (Double.isNaN(w)) w = 0.56 * dotsSize * t.length();
			return Math.round((w + 9.05) / Decor.U) * Decor.U;
		}

		/** A page's SVG (boxes, connectors, brackets) and its balloons' text. */
		private void drawPage(Document doc, Element overlay, PageGeometry g, int pageIndex, List<Laid> laid,
				List<Placed> placed, List<String> extra, AnchorPositions heights) {
			double boxLeft = decor.boxX(g), boxRight = decor.boxRightX(g, boxLeft);
			StringBuilder svg = new StringBuilder();
			if (extra != null) for (String s : extra) svg.append(s);
			for (int i = 0; i < laid.size(); i++) {
				Laid l = laid.get(i);
				Placed p = placed.get(i);
				CommentBalloons.Balloon b = l.item.balloon;
				if (!p.drawn) continue;
				// as drawn: the Mac's on its grid, its foot lower (CR-100 &#xa7;3.8)
				double top = decor.snap(p.top), bottom = decor.snap(p.bottom + decor.footExtra);
				// the connector: along the bottom of the range's last line, then to the box
				if (l.from.pageIndex == pageIndex) {
					double y = l.from.top() + l.fromLineBox;
					double knee = decor.kneeX(g);
					svg.append("<polyline points=\"").append(num(l.from.x + decor.legStart)).append(',').append(num(y))
							.append(' ').append(num(knee)).append(',').append(num(y)).append(' ').append(num(boxLeft))
							.append(',').append(num(top + decor.kneeDown)).append("\" fill=\"none\" stroke=\"")
							.append(hex(b.stroke)).append("\" stroke-width=\"").append(num(decor.connector))
							.append("\" stroke-dasharray=\"").append(num(decor.dash)).append(' ').append(num(decor.dash))
							.append("\"/>");
				}
				svg.append("<rect x=\"").append(num(boxLeft)).append("\" y=\"").append(num(top))
						.append("\" width=\"").append(num(boxRight - boxLeft)).append("\" height=\"")
						.append(num(bottom - top)).append("\" rx=\"").append(num(decor.radius)).append("\" ry=\"")
						.append(num(decor.radius)).append("\" fill=\"").append(hex(b.fill)).append("\" stroke=\"")
						.append(hex(b.stroke)).append("\" stroke-width=\"").append(num(decor.stroke)).append("\"/>");
				if (p.cut()) {
					// on the Mac its top and foot each on the grid: 49 or 50 units tall (line-30, every-line-3)
					double dw = dotsWidth(b.commentId);
					double dx = boxRight - dw, dy = decor.snap(p.bottom + decor.footExtra - decor.dotsHeight), dh = bottom - dy;
					svg.append("<rect x=\"").append(num(dx)).append("\" y=\"").append(num(dy)).append("\" width=\"")
							.append(num(dw)).append("\" height=\"").append(num(dh));
					if (decor.dotsRadius > 0) {
						svg.append("\" rx=\"").append(num(decor.dotsRadius)).append("\" ry=\"").append(num(decor.dotsRadius));
					}
					svg.append("\" fill=\"#FFFFFF\" stroke=\"#000000\" stroke-width=\"").append(num(decor.dotsStroke))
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
				double top = decor.snap(p.top), bottom = decor.snap(p.bottom + decor.footExtra);
				// the first line's baseline where Word's label stands; the height only clips, with room for FOP's lines
				// rounded to the millipoint and for a label's descent below a one-line balloon's text
				double shownHeight = 0;
				for (int k = 0; k < Math.min(p.linesShown, l.lineHeights.length); k++) shownHeight += l.lineHeights[k];
				Element bc = fixed(doc, overlay, boxLeft + INSET, top + FIRST_BASELINE + l.firstAscent - l.textAscent,
						textWidth, shownHeight + 1);
				bc.setAttribute("overflow", "hidden");
				content(doc, bc, l.item, keptSpans(l.item, p.cut() ? cut(l.item, p.linesShown, l.lines) : null), false);
				if (p.cut()) {
					// the "..." box at the balloon's foot and right edge (gold-n4: 599.98 to 611.09, its bottom the box's);
					// the Mac's "... [n]", n its entry on the appended pages
					double dw = dotsWidth(l.item.balloon.commentId);
					double dy = decor.snap(p.bottom + decor.footExtra - decor.dotsHeight), dh = bottom - dy;
					Element dots = fixed(doc, overlay, boxRight - dw, dy, dw, dh + 0.05);
					Element d = fo(doc, dots, "block");
					d.setAttribute("text-align", "center");
					if (labelFamily != null) d.setAttribute("font-family", labelFamily);
					d.setAttribute("font-size", num(dotsSize) + "pt");
					d.setAttribute("font-weight", "normal");
					d.setAttribute("color", "#000000");
					d.setAttribute("line-height", num(dh) + "pt");
					d.setAttributeNS(WORD_LAYOUT_NS, "docx4j:line-box", num(dh) + "pt");
					d.setAttributeNS(WORD_LAYOUT_NS, "docx4j:baseline", num(dotsBaseline) + "pt");
					d.setAttributeNS(WORD_LAYOUT_NS, "docx4j:line-rule", "auto");
					d.appendChild(doc.createTextNode(dotsText(l.item.balloon.commentId)));
				}
			}
		}

		/**
		 * The ranges' tints as Word draws them where they overlap (gold-n10's overlap: nested, crossing, a shared
		 * start, three deep). Walking the text in document order: a range starting while another's tint shows leaves
		 * it showing; an end (any range's) shows the latest-started range still open; ranges starting together are
		 * taken thread first, then in the balloons' order (the resolved probe's thread, cell-to-body-reply's dead
		 * parent over its reply). A range's inlines with text take the tint as their background, and so does a picture
		 * in it; a dead range's run to its tint end.
		 */
		private void tint(Document doc, Map<Integer, List<Laid>> byPage, Map<String, Element> markers) {
			List<Element> order = new ArrayList<>();
			Map<Element, Integer> index = new HashMap<>();
			collect(doc.getDocumentElement(), order, index);
			Map<Element, List<Laid>> startsAt = new HashMap<>(), endsAt = new HashMap<>();
			for (List<Laid> laid : byPage.values()) {
				for (Laid l : laid) {
					Element s, e;
					if (l.start != null) {
						s = markers.get(l.start.id);
						e = markers.get(l.end.id);
					} else if (l.deadStart != null) {
						s = markers.get(l.deadStart.id);
						e = markers.get(CommentMarkers.tintEndId(l.item.balloon.commentId));
					} else {
						continue;
					}
					Integer i0 = s == null ? null : index.get(s), i1 = e == null ? null : index.get(e);
					if (i0 == null || i1 == null || i1 <= i0) continue;
					startsAt.computeIfAbsent(s, k -> new ArrayList<>()).add(l);
					endsAt.computeIfAbsent(e, k -> new ArrayList<>()).add(l);
				}
			}
			if (startsAt.isEmpty()) return;
			java.util.Comparator<Laid> together = (a, b) -> {
				int t = Integer.compare(a.thread, b.thread);
				return t != 0 ? t : Integer.compare(a.inThread, b.inThread);
			};
			List<Laid> open = new ArrayList<>();
			Set<Element> taken = new java.util.HashSet<>();
			Laid shown = null;
			for (int i = 0; i < order.size(); i++) {
				Element el = order.get(i);
				if (startsAt.containsKey(el) && !taken.contains(el)) {
					// the starts here and at the same place: the markers up to the next text, graphic or end
					List<Laid> group = new ArrayList<>(startsAt.get(el));
					for (int j = i + 1; j < order.size(); j++) {
						Element n = order.get(j);
						if (inked(n) || endsAt.containsKey(n)) break;
						if (startsAt.containsKey(n)) {
							group.addAll(startsAt.get(n));
							taken.add(n);
						}
					}
					group.sort(together);
					for (Laid l : group) {
						if (open.isEmpty()) shown = l;
						open.add(l);
					}
				}
				List<Laid> ends = endsAt.get(el);
				if (ends != null) {
					open.removeAll(ends);
					shown = open.isEmpty() ? null : open.get(open.size() - 1);
				}
				if (shown == null || !FO_NS.equals(el.getNamespaceURI()) || el.hasAttribute("background-color")) continue;
				String name = el.getLocalName();
				String fill = hex(shown.item.balloon.fill);
				if ("external-graphic".equals(name) || "instream-foreign-object".equals(name)) {
					// a picture in the range: Word tints its box (the 118's 409867707c, a 96pt image)
					el.setAttribute("background-color", fill);
				} else if ("inline".equals(name) && hasText(el)) {
					el.setAttribute("background-color", fill);
					tintHeight(el);
				}
			}
		}

		/** Text or a picture: what a tint is drawn on, and what parts ranges starting together. */
		private boolean inked(Element el) {
			if (!FO_NS.equals(el.getNamespaceURI())) return false;
			String name = el.getLocalName();
			return "external-graphic".equals(name) || "instream-foreign-object".equals(name)
					|| ("inline".equals(name) && hasText(el));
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

	/** A balloon Word for Mac cut, and the page (its index) it stands on: an entry on the appended pages. */
	static final class Cut {
		final Item item;
		final int pageIndex;

		Cut(Item item, int pageIndex) {
			this.item = item;
			this.pageIndex = pageIndex;
		}
	}

	/** A balloon with its anchors, as reported, and its lines. */
	private static final class Laid {
		final Item item;
		final Anchor top, from, start, end;
		final int order;
		/** Its lines' heights; its first line's text ascent, that line's ascent with the label's, and the label's over
		 *  the text's (Word's first line), in page units; its lines as measured, or null. */
		final double[] lineHeights;
		final double textAscent, firstAscent, firstExtra, topLineBox, fromLineBox;
		final Lines lines;
		/** The place of the thread's first balloon among the balloons, and this one's place in the thread. */
		int thread, inThread;
		/** A dead range's start (its end straight after a table): its "[" is drawn and its tint runs to the table's end,
		 *  though the balloon stands on the start as on a reference. */
		Anchor deadStart;
		/** A reply drawn over its parent's range; a comment with a reference and no range, and its reference. */
		boolean overParent;
		Anchor refOnly;

		Laid(Item item, Anchor top, Anchor from, Anchor start, Anchor end, double[] lineHeights, double textAscent,
				double firstAscent, double firstExtra, Lines lines, int order, double topLineBox, double fromLineBox) {
			this.item = item;
			this.top = top;
			this.from = from;
			this.start = start;
			this.end = end;
			this.lineHeights = lineHeights;
			this.textAscent = textAscent;
			this.firstAscent = firstAscent;
			this.firstExtra = firstExtra;
			this.lines = lines;
			this.order = order;
			this.topLineBox = topLineBox;
			this.fromLineBox = fromLineBox;
		}
	}

	/** A page's size, text area and markup, from its page master. */
	static final class PageGeometry {
		final double height, textTop, bottomMargin, k, ty, paneX, paneWidth;
		/** The page's width and its right margin (the page master's and its region-body's), in points. */
		double width = Double.NaN, rightMargin = Double.NaN;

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

		/**
		 * The geometry of the page master the page was laid out on ({@code master}, where the layout said: a merged
		 * run's part's, CR-100 &#xa7;3.5), else of the sequence's first; null where it carries no paint transform.
		 */
		PageGeometry geometry(int sequence, String master) {
			if (sequence < 0 || sequence >= sequences.size()) return null;
			Element spm = master == null ? null : masters.get(master);
			if (spm != null && (!"simple-page-master".equals(spm.getLocalName())
					|| !spm.hasAttributeNS(WORD_LAYOUT_NS, "paint-transform"))) {
				spm = null;
			}
			if (spm == null) spm = simplePageMaster(sequences.get(sequence).getAttribute("master-reference"), 0);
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
			PageGeometry g = new PageGeometry(h, top, bottom, k, h - k * h - pdfTy, Double.parseDouble(p[0]),
					Double.parseDouble(p[2]));
			g.width = length(spm.getAttribute("page-width"));
			// the right margin the scale was taken from (a merged run's part's own, CommentMarkup), else the master's
			String mr = spm.getAttributeNS(WORD_LAYOUT_NS, "markup-right-margin");
			g.rightMargin = !mr.isEmpty() ? length(mr) : length(spm.getAttribute("margin-right"))
					+ (rb == null ? 0 : length(rb.getAttribute("margin-right")));
			return g;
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

	/**
	 * The elements in document order, but not inside another story placed apart from the range's text: a footnote's
	 * body, a float, an absolutely positioned container (a text box). Word tints the range's own text only.
	 */
	private static void collect(Element e, List<Element> order, Map<Element, Integer> index) {
		index.put(e, order.size());
		order.add(e);
		for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element c = (Element) n;
			if (FO_NS.equals(c.getNamespaceURI())) {
				String name = c.getLocalName();
				if ("footnote-body".equals(name) || "float".equals(name)) continue;
				if ("block-container".equals(name)) {
					String ap = c.getAttribute("absolute-position");
					if ("absolute".equals(ap) || "fixed".equals(ap)) continue;
				}
			}
			collect(c, order, index);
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

	/** The revision elements whose authors take ink slots, as Word meets them in the main document. */
	private static final java.util.regex.Pattern REVISION_AUTHOR = java.util.regex.Pattern.compile(
			"<w:(?:ins|del|moveFrom|moveTo|rPrChange|pPrChange|sectPrChange|tblPrChange|tblPrExChange|trPrChange|tcPrChange"
					+ "|tblGridChange|cellIns|cellDel|cellMerge|numberingChange)\\b[^>]*?\\bw:author=\"([^\"]*)\"");

	/**
	 * The main document's revision authors in body order, each once: a fresh Word gives them ink slots before the
	 * comment authors (gold-n10's revisions: insertion, deletion and formatting authors took slots 1 to 4, the comment
	 * authors 5 to 9, a comment before an insertion included).
	 */
	static List<String> revisionAuthors(MainDocumentPart main) {
		List<String> out = new ArrayList<>();
		try {
			String xml = XmlUtils.marshaltoString(main.getJaxbElement(), true, false);
			java.util.regex.Matcher m = REVISION_AUTHOR.matcher(xml);
			while (m.find()) {
				String a = m.group(1).replace("&quot;", "\"").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">")
						.replace("&amp;", "&");
				if (!out.contains(a)) out.add(a);
			}
		} catch (RuntimeException e) {
			log.debug("Revision authors not read: " + e.getMessage());
		}
		return out;
	}

	/** Whether the package has a people part (w15:people): Word then knows authors by name less " [n]", in any case. */
	static boolean hasPeoplePart(WordprocessingMLPackage pkg) {
		for (org.docx4j.openpackaging.parts.Part p : pkg.getParts().getParts().values()) {
			if (p instanceof org.docx4j.openpackaging.parts.WordprocessingML.PeoplePart) return true;
		}
		return false;
	}

	/**
	 * A paragraph's text, as {@link #read} takes it, without the fonts: for tests.
	 */
	static String text(org.docx4j.wml.P p) {
		StringBuilder t = new StringBuilder();
		read(p, null, null, null, new ArrayList<>(), t);
		return t.toString();
	}

	/**
	 * Reads a comment paragraph into spans by document font (each character's, as the body's are chosen, where a
	 * selector is given) and by the run's colour, underline and highlight, and appends its text: each run's w:t, a w:tab
	 * as a space, a w:br or w:cr as a line feed, a non-breaking hyphen as a hyphen. A field's instruction
	 * (w:instrText), deleted text and runs inside w:del or w:moveFrom are left out; a field's result is read as text.
	 *
	 * @return the paragraph mark's document font, or null
	 */
	static String read(org.docx4j.wml.P p, RunFontSelector selector, org.docx4j.model.PropertyResolver resolver,
			org.docx4j.model.color.ThemeColors theme, List<Span> spans, StringBuilder text) {
		org.docx4j.wml.PPr pPr = p.getPPr();
		List<org.docx4j.wml.R> rs = new ArrayList<>();
		for (Object o : p.getContent()) runs(o, rs);
		for (org.docx4j.wml.R r : rs) {
			StringBuilder t = new StringBuilder();
			for (Object o : r.getContent()) {
				String name = o instanceof jakarta.xml.bind.JAXBElement
						? ((jakarta.xml.bind.JAXBElement<?>) o).getName().getLocalPart() : null;
				Object u = XmlUtils.unwrap(o);
				if (u instanceof org.docx4j.wml.Text) {
					// w:t only: w:instrText, w:delText and w:delInstrText are Text too
					if (name == null || "t".equals(name)) {
						String v = ((org.docx4j.wml.Text) u).getValue();
						if (v != null) t.append(v);
					}
				} else if (u instanceof org.docx4j.wml.R.Tab) {
					t.append(' ');
				} else if (u instanceof org.docx4j.wml.Br || u instanceof org.docx4j.wml.R.Cr) {
					t.append('\n');
				} else if (u instanceof org.docx4j.wml.R.NoBreakHyphen) {
					t.append('-');
				}
			}
			if (t.length() == 0) continue;
			org.docx4j.wml.RPr eff = null;
			if (selector != null && resolver != null) {
				try {
					eff = resolver.getEffectiveRPr(r.getRPr(), pPr);
				} catch (Exception e) {
					eff = null;
				}
			}
			String last = spans.isEmpty() ? null : spans.get(spans.size() - 1).font;
			int color = color(eff, theme);
			boolean underline = underline(eff);
			int highlight = highlight(eff);
			for (int i = 0; i < t.length(); ) {
				int cp = t.codePointAt(i);
				int n = Character.charCount(cp);
				String font = null;
				if (eff != null) {
					// white space takes the font before it: it neither raises a line nor starts a span of its own
					font = Character.isWhitespace(cp) && !spans.isEmpty() ? last : selector.documentFontFor(pPr, eff, cp, true);
				}
				String piece = t.substring(i, i + n);
				Span prev = spans.isEmpty() ? null : spans.get(spans.size() - 1);
				if (prev != null && java.util.Objects.equals(prev.font, font) && prev.color == color
						&& prev.underline == underline && prev.highlight == highlight) {
					spans.set(spans.size() - 1, new Span(prev.text + piece, font, color, underline, highlight));
				} else {
					spans.add(new Span(piece, font, color, underline, highlight));
				}
				last = font;
				i += n;
			}
			text.append(t);
		}
		if (selector == null || resolver == null) return null;
		// the mark's font: the paragraph's own run properties for its mark, through its style
		try {
			org.docx4j.wml.RPr mark = new org.docx4j.wml.RPr();
			if (pPr != null && pPr.getRPr() != null && pPr.getRPr().getRFonts() != null) mark.setRFonts(pPr.getRPr().getRFonts());
			return selector.documentFontFor(pPr, resolver.getEffectiveRPr(mark, pPr), 'x', true);
		} catch (Exception e) {
			return null;
		}
	}

	/**
	 * A run's colour from its effective properties, 0xRRGGBB, a theme colour through the document's theme as Word draws
	 * it (gold-n10's Hyperlink style: 467886, the theme's, where its value reads 0563C1); -1 where it has none, or auto.
	 */
	static int color(org.docx4j.wml.RPr eff, org.docx4j.model.color.ThemeColors theme) {
		if (eff == null || eff.getColor() == null) return -1;
		try {
			org.docx4j.model.color.ResolvedColor c = org.docx4j.model.color.WordColors.of(eff.getColor(), theme);
			return c == null ? -1 : Integer.parseInt(c.toHex(), 16);
		} catch (RuntimeException e) {
			return -1;
		}
	}

	/** Whether a run is underlined (any w:u but none): Word draws it in the balloon, in the text's colour (gold-n10). */
	static boolean underline(org.docx4j.wml.RPr eff) {
		return eff != null && eff.getU() != null && eff.getU().getVal() != null
				&& eff.getU().getVal() != org.docx4j.wml.UnderlineEnumeration.NONE;
	}

	/** Word's highlight colours by name. */
	private static final Map<String, Integer> HIGHLIGHT = new HashMap<>();

	static {
		Object[] h = { "black", 0x000000, "blue", 0x0000FF, "cyan", 0x00FFFF, "green", 0x00FF00, "magenta", 0xFF00FF, "red",
			0xFF0000, "yellow", 0xFFFF00, "white", 0xFFFFFF, "darkBlue", 0x000080, "darkCyan", 0x008080, "darkGreen", 0x008000,
			"darkMagenta", 0x800080, "darkRed", 0x800000, "darkYellow", 0x808000, "darkGray", 0x808080, "lightGray", 0xC0C0C0 };
		for (int i = 0; i < h.length; i += 2) HIGHLIGHT.put((String) h[i], (Integer) h[i + 1]);
	}

	/** A run's highlight, 0xRRGGBB, or -1: Word draws it in the balloon, unfaded when resolved (gold-n10). */
	static int highlight(org.docx4j.wml.RPr eff) {
		if (eff == null || eff.getHighlight() == null || eff.getHighlight().getVal() == null) return -1;
		Integer c = HIGHLIGHT.get(eff.getHighlight().getVal());
		return c == null ? -1 : c;
	}

	/** A paragraph's runs, as {@link #read} takes them. */
	static void runsOf(Object o, List<org.docx4j.wml.R> out) {
		runs(o, out);
	}

	/** The comment's paragraphs, as the balloons take them. */
	static void paragraphsOf(Object o, List<org.docx4j.wml.P> out) {
		paragraphs(o, out);
	}

	/** A run's text as {@link #read} takes it: w:t, a tab as a space, a break as a line feed, a no-break hyphen. */
	static String runText(org.docx4j.wml.R r) {
		StringBuilder t = new StringBuilder();
		for (Object o : r.getContent()) {
			String name = o instanceof jakarta.xml.bind.JAXBElement
					? ((jakarta.xml.bind.JAXBElement<?>) o).getName().getLocalPart() : null;
			Object u = XmlUtils.unwrap(o);
			if (u instanceof org.docx4j.wml.Text) {
				if (name == null || "t".equals(name)) {
					String v = ((org.docx4j.wml.Text) u).getValue();
					if (v != null) t.append(v);
				}
			} else if (u instanceof org.docx4j.wml.R.Tab) {
				t.append(' ');
			} else if (u instanceof org.docx4j.wml.Br || u instanceof org.docx4j.wml.R.Cr) {
				t.append('\n');
			} else if (u instanceof org.docx4j.wml.R.NoBreakHyphen) {
				t.append('-');
			}
		}
		return t.toString();
	}

	/** The runs in a paragraph's content, in order; none inside a deletion or a move away. */
	private static void runs(Object o, List<org.docx4j.wml.R> out) {
		if (o instanceof jakarta.xml.bind.JAXBElement) {
			String n = ((jakarta.xml.bind.JAXBElement<?>) o).getName().getLocalPart();
			if ("del".equals(n) || "moveFrom".equals(n)) return;
		}
		Object u = XmlUtils.unwrap(o);
		List<Object> kids = null;
		if (u instanceof org.docx4j.wml.R) {
			out.add((org.docx4j.wml.R) u);
		} else if (u instanceof org.docx4j.wml.RunDel) {
			return;
		} else if (u instanceof org.docx4j.wml.RunIns) {
			kids = ((org.docx4j.wml.RunIns) u).getCustomXmlOrSmartTagOrSdt();
		} else if (u instanceof org.docx4j.wml.RunTrackChange) {
			kids = ((org.docx4j.wml.RunTrackChange) u).getAccOrBarOrBox();
		} else if (u instanceof org.docx4j.wml.SdtElement) {
			org.docx4j.wml.SdtContent sc = ((org.docx4j.wml.SdtElement) u).getSdtContent();
			if (sc != null) kids = sc.getContent();
		} else if (u instanceof org.docx4j.wml.ContentAccessor) {
			kids = ((org.docx4j.wml.ContentAccessor) u).getContent();
		}
		if (kids != null) for (Object k : kids) runs(k, out);
	}

	/** A comment's paragraphs, in order: its own, and those in its tables and content controls. */
	private static void paragraphs(Object o, List<org.docx4j.wml.P> out) {
		Object u = XmlUtils.unwrap(o);
		List<Object> kids = null;
		if (u instanceof org.docx4j.wml.P) {
			out.add((org.docx4j.wml.P) u);
		} else if (u instanceof org.docx4j.wml.SdtElement) {
			org.docx4j.wml.SdtContent sc = ((org.docx4j.wml.SdtElement) u).getSdtContent();
			if (sc != null) kids = sc.getContent();
		} else if (u instanceof org.docx4j.wml.ContentAccessor) {
			kids = ((org.docx4j.wml.ContentAccessor) u).getContent();
		}
		if (kids != null) for (Object k : kids) paragraphs(k, out);
	}

	/**
	 * Where a paragraph's segments begin, and in which span: {character, span index} for each word after white space
	 * and each span's start, in order (the measuring layout's anchors).
	 */
	static int[][] segments(List<Span> spans) {
		StringBuilder all = new StringBuilder();
		TreeMap<Integer, Integer> starts = new TreeMap<>();
		for (int s = 0; s < spans.size(); s++) {
			starts.put(all.length(), s);
			all.append(spans.get(s).text);
		}
		for (int w : wordStarts(all.toString())) {
			if (w < all.length() || all.length() == 0) starts.putIfAbsent(w, starts.floorEntry(w).getValue());
		}
		int[][] out = new int[starts.size()][];
		int i = 0;
		for (Map.Entry<Integer, Integer> e : starts.entrySet()) out[i++] = new int[] { e.getKey(), e.getValue() };
		return out;
	}

	/** An anchor whose line the measuring layout reports. */
	private static void marker(Document doc, Element parent, String id) {
		Element w = fo(doc, parent, "wrapper");
		w.setAttribute("id", id);
		w.setAttributeNS(WORD_LAYOUT_NS, "docx4j:anchor", "true");
	}

	/** The id of the style Word knows by this invariant name (w:name), else this id where it's there; else null. */
	static String styleId(org.docx4j.wml.Styles styles, String name, String id) {
		String byId = null;
		for (Style s : styles.getStyle()) {
			if (s.getName() != null && name.equalsIgnoreCase(s.getName().getVal()) && s.getStyleId() != null) {
				return s.getStyleId();
			}
			if (id.equals(s.getStyleId())) byId = id;
		}
		return byId;
	}

	/** A document font's face: its family as mapped, else the text's; Word's line metrics, else Aptos's. */
	private static Face face(WordprocessingMLPackage pkg, String font, String fallbackFamily) {
		String family = font == null ? null : family(pkg, font);
		double ascent = TEXT_ASCENT, line = LINE_SPACING;
		try {
			org.docx4j.fonts.WordLineMetrics.Metrics m = font == null ? null : metrics(pkg, font);
			if (m != null) {
				line = m.lineHeightFactor();
				ascent = m.winAscent + m.externalLeading;
			}
		} catch (RuntimeException e) {
			log.debug("Balloon line metrics: " + e.getMessage());
		}
		return new Face(font, family != null ? family : fallbackFamily, ascent, line - ascent);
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
