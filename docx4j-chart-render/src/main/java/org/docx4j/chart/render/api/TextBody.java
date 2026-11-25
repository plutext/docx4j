/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.docx4j.chart.render.api;

import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.dml.CTFontReference;
import org.docx4j.dml.CTRegularTextRun;
import org.docx4j.dml.CTShapeStyle;
import org.docx4j.dml.CTTextBody;
import org.docx4j.dml.CTTextBodyProperties;
import org.docx4j.dml.CTTextCharacterProperties;
import org.docx4j.dml.CTTextField;
import org.docx4j.dml.CTTextLineBreak;
import org.docx4j.dml.CTTextListStyle;
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.CTTextParagraphProperties;
import org.docx4j.dml.CTTextSpacing;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.DrawingMLColors;
import org.docx4j.model.color.ResolvedColor;
import org.docx4j.model.color.ThemeColors;

/**
 * A DrawingML text body ({@code a:txBody}) laid out in its text rectangle as Office's text engine sets it, and drawn as
 * text (CR-082 phase 2, D3): a SmartArt cache's shapes' text, which Word draws from the cache's own rectangle
 * ({@code dsp:txXfrm}), turned by the shape's rotation and the rectangle's together (phase 0 §3.3).
 * <ul>
 * <li>The rectangle less the body's insets ({@code lIns} and {@code rIns} 0.1in, {@code tIns} and {@code bIns}
 * 0.05in where unstated); lines wrapped to its width at spaces ({@code wrap="square"}), a word wider than a line
 * broken where it reaches the edge; not wrapped for {@code wrap="none"}. A word's trailing punctuation (. , : ; ! ? ))
 * hangs past the right margin: it doesn't push the word down a line, and the line is centred with it (Word's round
 * cr082-rulewalk8, phase 5 findings §20; {@link #HANGING}).</li>
 * <li>A line's height is its line spacing ({@code lnSpc}: a percentage of its tallest run's font's ascent and descent,
 * or points), its baseline its height less its descent, but never above three quarters of its height (Aptos: from
 * a spacing of 92% down), the block reaching the last line's descent. Space before and after a paragraph
 * ({@code spcBef}, {@code spcAft}) as a percentage is of the font's single line; none before the first and after the
 * last unless {@code spcFirstLastPara}. Measured against Word's PDFs of the gallery and of a sweep of spacings from 10%
 * to 100% (phase 2 findings).</li>
 * <li>The block anchored top, centre or bottom ({@code anchor}); each line aligned left, centre or right
 * ({@code algn}) between the paragraph's margin and the rectangle's right; a bullet ({@code buChar},
 * {@code buAutoNum}) at the margin plus the indent, the first line's text after it.</li>
 * <li>Runs in their sizes, faces and colours: the run's properties over the paragraph's {@code defRPr} over the list
 * style's, over the shape style's {@code a:fontRef} (its theme face, its colour) and 18pt; an autofit's stored
 * {@code fontScale} and {@code lnSpcReduction} applied, not worked out again (D3, [MS-OI29500] 2.1.1381).</li>
 * <li>{@code vert} and {@code eaVert} turn the text a quarter turn clockwise, {@code vert270} anticlockwise (an East
 * Asian text's upright glyphs aren't set upright); the other vertical kinds are set horizontally and reported
 * ({@link #VERTICAL}).</li>
 * </ul>
 *
 * @since 17.3.7 (CR-082 phase 2)
 */
final class TextBody {

	/** A text body set in a vertical kind other than {@code vert} and {@code vert270}: set horizontally */
	static final String VERTICAL = "render.text.vertical";

	private static final double DEFAULT_SIZE = 18;

	private TextBody() {
	}

	/** A piece of a line: its text in a style, from x in the line */
	private static final class Piece {
		final String text;
		final TextStyle style;

		Piece(String text, TextStyle style) {
			this.text = text;
			this.style = style;
		}
	}

	/** A line: its pieces, where it starts (from the inner rectangle's left), its width less its trailing spaces */
	private static final class Line {
		final List<Piece> pieces = new ArrayList<Piece>();
		double start, width, ascent, descent, height, before, afterSpace, marR;
		/** from the line's top to its baseline */
		double drop;
		/** what of its width is its last word's trailing punctuation, which hangs past the right margin ({@link #HANGING}) */
		double hang;
		/** a word wider than a whole line was broken onto it */
		boolean broken;
		/** the bullet, on a paragraph's first line */
		Piece bullet;
		double bulletX;
		STAlign align = STAlign.L;

		void after(double space) {
			afterSpace += space;
		}
	}

	private enum STAlign {
		L, CTR, R
	}

	/** A paragraph's properties as they apply: its own over its level's in the list style over the list style's default */
	private static final class Para {
		final List<CTTextParagraphProperties> chain = new ArrayList<CTTextParagraphProperties>();

		Para(CTTextListStyle list, CTTextParagraphProperties own) {
			int lvl = level(own);
			if (list != null) {
				add(list.getDefPPr());
				add(level(list, lvl));
			}
			add(own);
		}

		private void add(CTTextParagraphProperties p) {
			if (p != null) chain.add(0, p);
		}

		<T> T get(java.util.function.Function<CTTextParagraphProperties, T> f) {
			for (CTTextParagraphProperties p : chain) {
				T v = f.apply(p);
				if (v != null) return v;
			}
			return null;
		}

		/**
		 * The nearest properties that say what the paragraph's bullet is ({@code buNone}, {@code buChar} or
		 * {@code buAutoNum}): its own over its level's over the default's; null where none says
		 */
		CTTextParagraphProperties bullet() {
			for (CTTextParagraphProperties p : chain) {
				if (p.getBuNone() != null || p.getBuChar() != null || p.getBuAutoNum() != null) return p;
			}
			return null;
		}

		/** The character properties, outermost first */
		List<CTTextCharacterProperties> defRPr() {
			List<CTTextCharacterProperties> out = new ArrayList<CTTextCharacterProperties>();
			for (int i = chain.size() - 1; i >= 0; i--) if (chain.get(i).getDefRPr() != null) out.add(chain.get(i).getDefRPr());
			return out;
		}
	}

	/** A paragraph's level, 0 to 8 (lvl 0 to 8; anything else taken to the nearest) */
	private static int level(CTTextParagraphProperties own) {
		int lvl = own != null && own.getLvl() != null ? own.getLvl() : 0;
		return Math.max(0, Math.min(8, lvl));
	}

	private static CTTextParagraphProperties level(CTTextListStyle l, int lvl) {
		switch (lvl) {
			case 0: return l.getLvl1PPr();
			case 1: return l.getLvl2PPr();
			case 2: return l.getLvl3PPr();
			case 3: return l.getLvl4PPr();
			case 4: return l.getLvl5PPr();
			case 5: return l.getLvl6PPr();
			case 6: return l.getLvl7PPr();
			case 7: return l.getLvl8PPr();
			default: return l.getLvl9PPr();
		}
	}

	/** EMU as points */
	private static double pt(Integer emu, double dflt) {
		return emu == null ? dflt : emu / 12700.0;
	}

	/**
	 * The body laid out in rect (points, in the drawing's frame, before its turn) and drawn into the drawing, turned by
	 * angle degrees clockwise about the rectangle's centre; what it paints, in the drawing's frame, or null where it
	 * paints nothing
	 */
	static Rectangle2D draw(Drawing drawing, CTTextBody body, CTShapeStyle style, ChartFonts fonts, ThemeColors theme, Rectangle2D.Double rect,
			double angle, List<String> problems) {
		Laid laid = layout(body, style, fonts, theme, rect, angle, problems);
		return laid == null ? null : paint(drawing, laid);
	}

	/**
	 * The body laid out in a w x h rectangle (points) as {@link #draw} lays it out, nothing drawn: {height of the
	 * text block, 1 where a line overflows its width (a word broken at the edge, or wider than the line), the inner
	 * width, the inner height, what of the height is the last line's descent below its line}; null where the body
	 * has no lines
	 */
	static double[] measure(CTTextBody body, CTShapeStyle style, ChartFonts fonts, ThemeColors theme, double w, double h) {
		Laid laid = layout(body, style, fonts, theme, new Rectangle2D.Double(0, 0, w, h), 0, new ArrayList<String>());
		return laid == null ? null : new double[] { laid.height, laid.overflow ? 1 : 0, laid.iw, laid.ih, laid.below, laid.slack };
	}

	/** A body laid out: its lines, the inner rectangle (from the centre), the block's height and placing */
	private static final class Laid {
		List<Line> lines;
		double cx, cy, iw, ih, ox, oy, turn, height;
		/** what of the height is the last line's descent below its line */
		double below;
		/** the least room a line leaves at its end (negative where one overflows) */
		double slack = Double.MAX_VALUE;
		boolean wrap, overflow, anchorCtr;
		String anchor;
	}

	private static Laid layout(CTTextBody body, CTShapeStyle style, ChartFonts fonts, ThemeColors theme, Rectangle2D.Double rect, double angle,
			List<String> problems) {
		if (body == null || fonts == null || rect == null) return null;
		CTTextBodyProperties bp = body.getBodyPr() != null ? body.getBodyPr() : new CTTextBodyProperties();
		double l = pt(bp.getLIns(), 7.2), t = pt(bp.getTIns(), 3.6), r = pt(bp.getRIns(), 7.2), b = pt(bp.getBIns(), 3.6);
		double cx = rect.getCenterX(), cy = rect.getCenterY();
		// the inner rectangle, from the centre, before a vertical kind's quarter turn
		double iw = rect.width - l - r, ih = rect.height - t - b, ox = (l - r) / 2, oy = (t - b) / 2;
		double turn = angle;
		String vert = bp.getVert() == null ? "horz" : bp.getVert().value();
		if ("vert".equals(vert) || "eaVert".equals(vert) || "vert270".equals(vert)) {
			turn += "vert270".equals(vert) ? 270 : 90;
			double s = iw;
			iw = ih;
			ih = s;
			// the inset centre turned back with the text
			double rad = Math.toRadians("vert270".equals(vert) ? -270 : -90);
			double nx = ox * Math.cos(rad) - oy * Math.sin(rad), ny = ox * Math.sin(rad) + oy * Math.cos(rad);
			ox = nx;
			oy = ny;
		} else if (!"horz".equals(vert)) {
			if (!problems.contains(VERTICAL)) problems.add(VERTICAL);
		}
		boolean wrap = bp.getWrap() == null || !"none".equals(bp.getWrap().value());
		double scale = bp.getNormAutofit() == null ? 1 : bp.getNormAutofit().getFontScale() / 100000.0;
		double reduction = bp.getNormAutofit() == null ? 0 : bp.getNormAutofit().getLnSpcReduction() / 100000.0;
		boolean firstLast = Boolean.TRUE.equals(bp.isSpcFirstLastPara());

		TextStyle base = base(style, fonts, theme);
		List<Line> lines = new ArrayList<Line>();
		List<CTTextParagraph> paras = body.getP();
		int[] autoNum = new int[9];
		for (int pi = 0; pi < paras.size(); pi++) {
			CTTextParagraph p = paras.get(pi);
			Para pp = new Para(body.getLstStyle(), p.getPPr());
			TextStyle ps = base;
			for (CTTextCharacterProperties d : pp.defRPr()) ps = ps.with(d, theme);
			// the runs, as pieces; a line break ends a line
			List<List<Piece>> segments = new ArrayList<List<Piece>>();
			List<Piece> cur = new ArrayList<Piece>();
			TextStyle endStyle = scaled(ps.with(p.getEndParaRPr(), theme), scale);
			TextStyle first = null;
			for (Object o : p.getEGTextRun()) {
				Object v = XmlUtils.unwrap(o);
				if (v instanceof CTRegularTextRun) {
					CTRegularTextRun run = (CTRegularTextRun) v;
					TextStyle rs = scaled(ps.with(run.getRPr(), theme), scale);
					if (first == null) first = rs;
					if (run.getT() != null && !run.getT().isEmpty()) cur.add(new Piece(run.getT(), rs));
				} else if (v instanceof CTTextField) {
					CTTextField f = (CTTextField) v;
					TextStyle rs = scaled(ps.with(f.getRPr(), theme), scale);
					if (first == null) first = rs;
					if (f.getT() != null && !f.getT().isEmpty()) cur.add(new Piece(f.getT(), rs));
				} else if (v instanceof CTTextLineBreak) {
					TextStyle rs = scaled(ps.with(((CTTextLineBreak) v).getRPr(), theme), scale);
					if (cur.isEmpty()) cur.add(new Piece("", rs));
					segments.add(cur);
					cur = new ArrayList<Piece>();
				}
			}
			if (cur.isEmpty()) cur.add(new Piece("", first != null ? first : endStyle));
			segments.add(cur);
			if (first == null) first = endStyle;

			int lvl = level(p.getPPr());
			double marL = pt(pp.get(CTTextParagraphProperties::getMarL), 0), marR = pt(pp.get(CTTextParagraphProperties::getMarR), 0);
			double indent = pt(pp.get(CTTextParagraphProperties::getIndent), 0);
			STAlign align = align(pp.get(CTTextParagraphProperties::getAlgn));
			// the bullet, where the paragraph has text
			Piece bullet = null;
			boolean hasText = false;
			for (List<Piece> s : segments) for (Piece x : s) if (!x.text.isEmpty()) hasText = true;
			CTTextParagraphProperties marker = pp.bullet();
			if (marker != null && marker.getBuAutoNum() != null && hasText) {
				for (int k = lvl + 1; k < autoNum.length; k++) autoNum[k] = 0;
				autoNum[lvl]++;
			} else if (hasText) {
				for (int k = lvl; k < autoNum.length; k++) autoNum[k] = 0;
			}
			if (hasText) bullet = bullet(pp, marker, first, fonts, theme, scale, autoNum[lvl]);

			// the lines
			double right = wrap ? iw - marR : Double.MAX_VALUE / 4;
			double lineSpacing = 1;
			Double points = null;
			CTTextSpacing ln = pp.get(CTTextParagraphProperties::getLnSpc);
			if (ln != null && ln.getSpcPct() != null) lineSpacing = ln.getSpcPct().getVal() / 100000.0;
			else if (ln != null && ln.getSpcPts() != null) points = ln.getSpcPts().getVal() / 100.0;
			lineSpacing = Math.max(0, lineSpacing - reduction);
			int from = lines.size();
			for (int si = 0; si < segments.size(); si++) {
				boolean firstLine = si == 0;
				double start = marL + (firstLine ? indent : 0);
				Line line = new Line();
				if (firstLine && bullet != null) {
					line.bullet = bullet;
					line.bulletX = start;
					// the text after the bullet, or at the margin where the bullet fits before it (Office goes on to the
					// next tab stop, defTabSz, where it doesn't: a long number's, not measured)
					start = Math.max(marL, start + bullet.style.width(bullet.text));
				}
				line.start = start;
				line.align = align;
				line.marR = marR;
				for (Line x : breakLines(segments.get(si), line, marL, right)) lines.add(x);
			}
			// each line's height and baseline
			for (int k = from; k < lines.size(); k++) {
				Line x = lines.get(k);
				double asc = 0, desc = 0;
				List<TextStyle> styles = new ArrayList<TextStyle>();
				for (Piece pc : x.pieces) styles.add(pc.style);
				if (x.bullet != null) styles.add(x.bullet.style);
				if (styles.isEmpty()) styles.add(endStyle);
				for (TextStyle s : styles) {
					asc = Math.max(asc, s.getAscent());
					desc = Math.max(desc, s.getLineHeight() - s.getAscent());
				}
				x.ascent = asc;
				x.descent = desc;
				x.height = points != null ? points : lineSpacing * (asc + desc);
				// the baseline: the height less the descent, but never above three quarters of the height (round
				// cr082-lnspc, Aptos at 10% to 100%: below 92% the space a spacing takes comes from above and below the
				// text in proportion); in points, the height less the descent (not measured)
				x.drop = points == null ? Math.max(x.height - desc, 0.75 * x.height) : x.height - desc;
			}
			// space before and after
			if (lines.size() > from) {
				Line firstOf = lines.get(from), lastOf = lines.get(lines.size() - 1);
				if (pi > 0 || firstLast) firstOf.before += spacing(pp.get(CTTextParagraphProperties::getSpcBef), firstOf);
				if (pi < paras.size() - 1 || firstLast) lastOf.after(spacing(pp.get(CTTextParagraphProperties::getSpcAft), lastOf));
			}
		}
		if (lines.isEmpty()) return null;

		// the block's height
		double height = 0;
		for (Line x : lines) height += x.before + x.height + x.afterSpace;
		// the block reaches the last line's descent, below its height where its baseline is three quarters down
		Line last = lines.get(lines.size() - 1);
		double below = Math.max(0, last.drop + last.descent - last.height);
		height += below;
		Laid laid = new Laid();
		laid.below = below;
		laid.lines = lines;
		laid.cx = cx;
		laid.cy = cy;
		laid.iw = iw;
		laid.ih = ih;
		laid.ox = ox;
		laid.oy = oy;
		laid.turn = turn;
		laid.height = height;
		laid.wrap = wrap;
		laid.anchor = bp.getAnchor() == null ? "t" : bp.getAnchor().value();
		laid.anchorCtr = Boolean.TRUE.equals(bp.isAnchorCtr());
		for (Line x : lines) {
			// a line's hanging punctuation stands past the margin without overflowing it
			if (x.broken || wrap && x.start + x.width - x.hang > iw - x.marR + 1e-9) laid.overflow = true;
			laid.slack = Math.min(laid.slack, iw - x.marR - x.start - x.width + x.hang);
		}
		return laid;
	}

	/** A laid-out body drawn: anchored, then each line placed */
	private static Rectangle2D paint(Drawing drawing, Laid laid) {
		List<Line> lines = laid.lines;
		double cx = laid.cx, cy = laid.cy, iw = laid.iw, ih = laid.ih, ox = laid.ox, oy = laid.oy, turn = laid.turn, height = laid.height;
		boolean wrap = laid.wrap;
		String anchor = laid.anchor;
		double top = -ih / 2 + oy;
		if ("ctr".equals(anchor)) top += (ih - height) / 2;
		else if ("b".equals(anchor)) top += ih - height;
		double left = -iw / 2 + ox, width = iw;
		if (laid.anchorCtr) {
			double widest = 0;
			for (Line x : lines) widest = Math.max(widest, x.start + x.width);
			left += (iw - widest) / 2;
			width = widest;
		}
		AffineTransform at = new AffineTransform();
		at.translate(cx, cy);
		at.rotate(Math.toRadians(turn));
		Rectangle2D painted = null;
		double y = top;
		for (Line x : lines) {
			y += x.before;
			double baseline = y + x.drop;
			// a line is aligned as one, from its bullet (where it has one) to its last text, between that and the right
			// margin (g05-16, g10-04: Word centres and right-aligns a bullet with its text)
			double from = x.bullet != null ? Math.min(x.bulletX, x.start) : x.start;
			double avail = (wrap ? width - x.marR : iw) - from, used = x.start + x.width - from;
			double shift = x.align == STAlign.CTR ? (avail - used) / 2 : x.align == STAlign.R ? avail - used : 0;
			if (x.bullet != null) painted = union(painted, text(drawing, x.bullet, left + x.bulletX + shift, baseline, at, turn));
			// the line's pieces of one style drawn as one text
			double px = left + x.start + shift;
			StringBuilder run = new StringBuilder();
			TextStyle rs = null;
			double rx = px;
			for (Piece pc : x.pieces) {
				if (rs != null && !same(pc.style, rs)) {
					painted = union(painted, piece(drawing, run.toString(), rs, rx, baseline, at, turn));
					run.setLength(0);
				}
				if (run.length() == 0) {
					rs = pc.style;
					rx = px;
				}
				run.append(pc.text);
				px += pc.style.width(pc.text);
			}
			if (rs != null) painted = union(painted, piece(drawing, run.toString(), rs, rx, baseline, at, turn));
			y += x.height + x.afterSpace;
		}
		return painted;
	}

	/** A paragraph's spacing before or after: points, or a percentage of the line's font's single line */
	private static double spacing(CTTextSpacing s, Line line) {
		if (s == null) return 0;
		if (s.getSpcPts() != null) return s.getSpcPts().getVal() / 100.0;
		if (s.getSpcPct() != null) return s.getSpcPct().getVal() / 100000.0 * (line.ascent + line.descent);
		return 0;
	}

	/** Two styles that draw alike: two runs of the same properties are one text */
	private static boolean same(TextStyle a, TextStyle b) {
		return a == b || a.getTypeface().equals(b.getTypeface()) && a.getSize() == b.getSize() && a.isBold() == b.isBold() && a.isItalic() == b.isItalic()
				&& a.getColour().equals(b.getColour()) && a.getKern() == b.getKern() && a.getSpacing() == b.getSpacing() && a.isCaps() == b.isCaps();
	}

	/** A text drawn from (x, baseline), its leading spaces skipped; nothing where it is spaces alone */
	private static Rectangle2D piece(Drawing drawing, String text, TextStyle style, double x, double baseline, AffineTransform at, double turn) {
		int k = 0;
		while (k < text.length() && isSpace(text.charAt(k))) k++;
		if (k == text.length()) return null;
		return text(drawing, new Piece(text.substring(k), style), x + style.width(text.substring(0, k)), baseline, at, turn);
	}

	/** One piece drawn from (x, baseline) in the text's frame; its box, in the drawing's */
	private static Rectangle2D text(Drawing drawing, Piece pc, double x, double baseline, AffineTransform at, double turn) {
		Point2D o = at.transform(new Point2D.Double(x, baseline), null);
		double w = pc.style.width(pc.text);
		drawing.add(pc.style.text(pc.text, o.getX(), o.getY(), w, turn, "shape.text"));
		Rectangle2D box = new Rectangle2D.Double(x, baseline - pc.style.getAscent(), w, pc.style.getLineHeight());
		return at.createTransformedShape(box).getBounds2D();
	}

	private static Rectangle2D union(Rectangle2D a, Rectangle2D b) {
		if (a == null) return b;
		if (b == null) return a;
		Rectangle2D u = new Rectangle2D.Double();
		Rectangle2D.union(a, b, u);
		return u;
	}

	private static STAlign align(org.docx4j.dml.STTextAlignType a) {
		if (a == null) return STAlign.L;
		switch (a.value()) {
			case "ctr": return STAlign.CTR;
			case "r": return STAlign.R;
			default: return STAlign.L;
		}
	}

	/** The text's style where nothing in the body states one: the shape style's font reference, its face and colour; 18pt */
	private static TextStyle base(CTShapeStyle style, ChartFonts fonts, ThemeColors theme) {
		CTFontReference ref = style == null ? null : style.getFontRef();
		String face = ref != null && ref.getIdx() != null && "major".equals(ref.getIdx().value()) ? "+mj-lt" : "+mn-lt";
		ResolvedColor c = ref == null ? null : DrawingMLColors.fontReference(ref, theme);
		Color colour = c == null ? null : Fills.awt(c);
		if (colour == null) {
			ResolvedColor tx1 = theme == null ? null : theme.schemeColor("tx1");
			colour = tx1 == null ? null : Fills.awt(tx1);
		}
		if (colour == null) colour = Color.BLACK;
		return new TextStyle(fonts, face, DEFAULT_SIZE, false, false, colour, 0);
	}

	private static TextStyle scaled(TextStyle s, double scale) {
		if (scale == 1) return s;
		return new TextStyle(s.getFonts(), s.getTypeface(), s.getSize() * scale, s.isBold(), s.isItalic(), s.getColour(), s.getKern(), s.getSpacing(),
				s.isCaps());
	}

	/** The paragraph's bullet, in its face, size and colour (the first run's where it states none), or null */
	private static Piece bullet(Para pp, CTTextParagraphProperties marker, TextStyle first, ChartFonts fonts, ThemeColors theme, double scale,
			int number) {
		// the nearest statement wins (Para.bullet): a buNone nearer than a buChar is no bullet
		if (marker == null || marker.getBuNone() != null) return null;
		String text = marker.getBuChar() != null ? marker.getBuChar().getChar()
				: autoNumber(marker.getBuAutoNum().getType() == null ? "arabicPeriod" : marker.getBuAutoNum().getType().value(),
						marker.getBuAutoNum().getStartAt() - 1 + number);
		if (text == null || text.isEmpty()) return null;
		String face = first.getTypeface();
		org.docx4j.dml.TextFont bf = pp.get(CTTextParagraphProperties::getBuFont);
		if (bf != null && bf.getTypeface() != null && pp.get(CTTextParagraphProperties::getBuFontTx) == null) face = bf.getTypeface();
		double size = first.getSize();
		if (pp.get(CTTextParagraphProperties::getBuSzPct) != null && pp.get(CTTextParagraphProperties::getBuSzPct).getVal() != null) {
			size = size * pp.get(CTTextParagraphProperties::getBuSzPct).getVal() / 100000.0;
		} else if (pp.get(CTTextParagraphProperties::getBuSzPts) != null) {
			size = pp.get(CTTextParagraphProperties::getBuSzPts).getVal() / 100.0 * scale;
		}
		Color colour = first.getColour();
		if (pp.get(CTTextParagraphProperties::getBuClr) != null) {
			Color c = Fills.awt(DrawingMLColors.resolve(pp.get(CTTextParagraphProperties::getBuClr), theme));
			if (c != null) colour = c;
		}
		return new Piece(text, new TextStyle(fonts, face, size, first.isBold(), first.isItalic(), colour, first.getKern()));
	}

	/** An automatic number's text in its scheme; Arabic with a period for the schemes not written here */
	static String autoNumber(String scheme, int n) {
		String alphaLc = alpha(n), roman = roman(n);
		switch (scheme) {
			case "arabicPlain": return Integer.toString(n);
			case "arabicParenR": return n + ")";
			case "arabicParenBoth": return "(" + n + ")";
			case "alphaLcPeriod": return alphaLc + ".";
			case "alphaUcPeriod": return alphaLc.toUpperCase(java.util.Locale.ROOT) + ".";
			case "alphaLcParenR": return alphaLc + ")";
			case "alphaUcParenR": return alphaLc.toUpperCase(java.util.Locale.ROOT) + ")";
			case "alphaLcParenBoth": return "(" + alphaLc + ")";
			case "alphaUcParenBoth": return "(" + alphaLc.toUpperCase(java.util.Locale.ROOT) + ")";
			case "romanLcPeriod": return roman.toLowerCase(java.util.Locale.ROOT) + ".";
			case "romanUcPeriod": return roman + ".";
			case "romanLcParenR": return roman.toLowerCase(java.util.Locale.ROOT) + ")";
			case "romanUcParenR": return roman + ")";
			default: return n + ".";
		}
	}

	private static String alpha(int n) {
		if (n < 1) return Integer.toString(n);
		StringBuilder sb = new StringBuilder();
		for (int k = n; k > 0; k = (k - 1) / 26) sb.insert(0, (char) ('a' + (k - 1) % 26));
		return sb.toString();
	}

	private static String roman(int n) {
		if (n < 1 || n > 3999) return Integer.toString(n);
		int[] v = { 1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1 };
		String[] s = { "M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I" };
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < v.length; i++) for (; n >= v[i]; n -= v[i]) sb.append(s[i]);
		return sb.toString();
	}

	/**
	 * The punctuation a word ends with that hangs past the right margin where the word is the line's last (Word's round
	 * cr082-rulewalk8, rw23-punct: "the others" with each of these appended breaks as the bare label does where the bare
	 * label fills its line; CR-082 phase 5 findings §20). Other characters are not measured, nor more than one of these
	 * (a run of them is let hang here).
	 */
	static final String HANGING = ".,:;!?)";

	/**
	 * The width of the trailing punctuation of a word ({@link #HANGING}), which hangs past the right margin where the
	 * word ends its line; 0 where the word is punctuation alone (not measured: kept on the line).
	 */
	private static double hang(List<Piece> wd) {
		double w = 0;
		boolean letters = false;
		for (int p = wd.size() - 1; p >= 0 && !letters; p--) {
			String s = wd.get(p).text;
			int k = s.length();
			while (k > 0 && HANGING.indexOf(s.charAt(k - 1)) >= 0) k--;
			letters = k > 0;
			if (k < s.length()) w += wd.get(p).style.width(s.substring(k));
		}
		return letters ? w : 0;
	}

	/**
	 * A segment's pieces broken into lines between start (the first line's, the bullet's after it) and right, later
	 * lines from marL: at spaces, a space's width counted only where a word follows it on the line; a word's trailing
	 * punctuation let hang past the right margin ({@link #hang}), the line's width still counting it (Word centres the
	 * line with it); a word wider than a whole line broken at the character that reaches the edge
	 */
	private static List<Line> breakLines(List<Piece> pieces, Line firstLine, double marL, double right) {
		// the segment as words, each its pieces, and the spaces after each
		List<List<Piece>> words = new ArrayList<List<Piece>>();
		List<List<Piece>> spaces = new ArrayList<List<Piece>>();
		List<Piece> word = new ArrayList<Piece>(), space = new ArrayList<Piece>();
		for (Piece pc : pieces) {
			String s = pc.text;
			int i = 0;
			while (i < s.length()) {
				int j = i;
				boolean sp = isSpace(s.charAt(i));
				while (j < s.length() && isSpace(s.charAt(j)) == sp) j++;
				String part = s.substring(i, j);
				if (sp) {
					space.add(new Piece(part, pc.style));
				} else {
					if (!space.isEmpty()) {
						words.add(word);
						spaces.add(space);
						word = new ArrayList<Piece>();
						space = new ArrayList<Piece>();
					}
					word.add(new Piece(part, pc.style));
				}
				i = j;
			}
		}
		words.add(word);
		spaces.add(space);

		List<Line> out = new ArrayList<Line>();
		Line line = firstLine;
		double x = 0; // the line's width with its trailing spaces
		List<Piece> pendingSpaces = new ArrayList<Piece>();
		for (int w = 0; w < words.size(); w++) {
			List<Piece> wd = new ArrayList<Piece>(words.get(w));
			double ww = width(wd), sw = width(pendingSpaces), hg = hang(wd);
			if (!line.pieces.isEmpty() && !wd.isEmpty() && line.start + x + sw + ww - hg > right) {
				out.add(line);
				line = next(line, marL);
				x = 0;
				pendingSpaces.clear();
				sw = 0;
			}
			// a word wider than a whole line: broken at the edge
			while (!wd.isEmpty() && line.pieces.isEmpty() && line.start + ww - hg > right && length(wd) > 1) {
				List<Piece> head = fit(wd, right - line.start);
				line.broken = true;
				line.pieces.addAll(head);
				line.width = width(head);
				out.add(line);
				line = next(line, marL);
				wd = rest(wd, length(head));
				ww = width(wd);
				hg = hang(wd);
			}
			if (!line.pieces.isEmpty()) line.pieces.addAll(pendingSpaces);
			x += line.pieces.isEmpty() ? 0 : sw;
			line.pieces.addAll(wd);
			x += ww;
			line.width = x;
			if (!wd.isEmpty()) line.hang = hg;
			pendingSpaces = new ArrayList<Piece>(spaces.get(w));
			if (wd.isEmpty() && line.pieces.isEmpty() && !pendingSpaces.isEmpty()) {
				// leading spaces: on the line, with their width
				line.pieces.addAll(pendingSpaces);
				x += width(pendingSpaces);
				line.width = x;
				pendingSpaces.clear();
			}
		}
		// trailing spaces stay on the line, past its width
		line.pieces.addAll(pendingSpaces);
		if (line.pieces.isEmpty() && !pieces.isEmpty()) line.pieces.add(new Piece("", pieces.get(0).style));
		out.add(line);
		return out;
	}

	private static Line next(Line prev, double marL) {
		Line l = new Line();
		l.start = marL;
		l.align = prev.align;
		l.marR = prev.marR;
		return l;
	}

	/** A space a line breaks at: a space or a tab (a no-break space doesn't break) */
	private static boolean isSpace(char c) {
		return c == ' ' || c == '\t';
	}

	private static double width(List<Piece> ps) {
		double w = 0;
		for (Piece p : ps) w += p.style.width(p.text);
		return w;
	}

	private static int length(List<Piece> ps) {
		int n = 0;
		for (Piece p : ps) n += p.text.length();
		return n;
	}

	/** The word's first characters that fit in max, at least one; never half of a surrogate pair */
	private static List<Piece> fit(List<Piece> wd, double max) {
		StringBuilder all = new StringBuilder();
		for (Piece p : wd) all.append(p.text);
		int total = all.length(), n = Character.isHighSurrogate(all.charAt(0)) && total > 1 ? 2 : 1;
		for (int k = n + 1; k < total; k++) {
			if (Character.isHighSurrogate(all.charAt(k - 1))) continue;
			if (width(head(wd, k)) > max) break;
			n = k;
		}
		return head(wd, n);
	}

	private static List<Piece> head(List<Piece> wd, int n) {
		List<Piece> out = new ArrayList<Piece>();
		for (Piece p : wd) {
			if (n <= 0) break;
			String s = p.text.length() <= n ? p.text : p.text.substring(0, n);
			out.add(new Piece(s, p.style));
			n -= s.length();
		}
		return out;
	}

	private static List<Piece> rest(List<Piece> wd, int n) {
		List<Piece> out = new ArrayList<Piece>();
		for (Piece p : wd) {
			if (n >= p.text.length()) {
				n -= p.text.length();
				continue;
			}
			out.add(new Piece(p.text.substring(n), p.style));
			n = 0;
		}
		return out;
	}
}
