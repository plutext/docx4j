/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.fidelity.extract;

import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.graphics.color.PDColor;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import org.apache.pdfbox.util.Matrix;

/**
 * Word's <b>markup pane</b> on a page, and the scale Word put the page's content under to make room for it, so that
 * the content can be read back in the document's own units.
 *
 * <p>When Word for Windows prints or exports a document with markup and a comment gets a balloon, it scales every
 * page's content by {@code k} and draws a grey pane down the right side, with the balloons in it (docx4j CR-100
 * &#xa7;3.5, measured on bridge rounds gold-n3 and gold-n4). The content is written already scaled: there is no
 * {@code cm} to undo, the glyphs are simply smaller and closer together. Compared line for line with docx4j's render,
 * which has no pane, every line of such a golden is out of place, so the commented documents could not be scored.</p>
 *
 * <p>What the page tells us, per page:</p>
 * <ul>
 * <li><b>The pane:</b> a fill in grey 0.949 (RGB 242), from right of the page's middle to the paper's right edge (it
 * passes it by up to 1.1pt), as tall as the scaled page plus about 0.2pt.</li>
 * <li><b>{@code k}</b> from its height, {@code (h - 0.25) / H}, on the 1/300 grid Word's scale lies on (CR-100: the law
 * is {@code floor(300 W / (W - mr + 265)) / 300}); where the height is not within 0.3pt of the grid, as on Word for
 * Mac, it is kept as measured.</li>
 * <li><b>The content's top</b> {@code ty}: the pane's top, on the 1/300in grid Word puts it on where it is within 0.1pt
 * of it.</li>
 * <li><b>The content's left</b> {@code tx}: 0. Word for Windows starts the scaled content at x 0.004 to 0.007; Word for
 * Mac at 0.96 (CR-100 &#xa7;3.6), which this does not model.</li>
 * </ul>
 *
 * <p>The extractor then reads the page under the inverse transform, so every glyph and box comes out in the
 * document's units, where docx4j's render has them, and leaves out what the markup view added: everything from just
 * left of the pane rightwards (the pane, the balloons, their labels and text, the "..." boxes, the connectors' second
 * legs), the thin strokes in a balloon's ink (the range's brackets, the connectors' first legs) and the fills in a
 * balloon's tint (the range's highlight). Inks and tints are taken from the balloons themselves, over the whole
 * document, since a range's highlight can continue onto a page its balloon is not on.</p>
 *
 * <p>The brackets matter beyond tidiness: each is a vertical stroke a line tall at the range's start and end, which
 * the extractor would read as a table rule and split the line at.</p>
 *
 * <p>A page without a pane is read as before, so nothing changes for a document without comments, or for docx4j's
 * render. {@code -Dfidelity.descale=false} turns it off.</p>
 *
 * @since 17.3.9
 */
final class MarkupPane {

	/** Whether a page with Word's markup pane is read back in the document's units. */
	static final boolean DESCALE = !"false".equalsIgnoreCase(System.getProperty("fidelity.descale", "true"));

	/** Grey 0.949, as {@link PDColor#toRGB()} gives it. */
	private static final int PANE_RGB = 0xF2F2F2;

	/** Strokes thinner than this, in an ink colour, are a range's brackets and connectors; a balloon's outline is
	 *  0.36pt, so it is what an ink is read from. */
	private static final double THIN = 0.3;

	/** How far left of the pane a connector's second leg starts (1.83pt measured), with a margin. */
	private static final double CONNECTOR_REACH = 2.5;

	/** The scale; paper = k * page + (tx, ty), in top-left coordinates. */
	final double k, tx, ty;

	/** The pane's left edge on the paper. */
	final double paneX0;

	/** The paper's height. */
	final double pageHeight;

	private MarkupPane(double k, double tx, double ty, double paneX0, double pageHeight) {
		this.k = k;
		this.tx = tx;
		this.ty = ty;
		this.paneX0 = paneX0;
		this.pageHeight = pageHeight;
	}

	/** The matrix which, concatenated to the page's initial CTM, takes the paper's user space to the document's. */
	Matrix toPageUnits() {
		// paper Y (bottom-up) = k y + (H - k H - ty); paper X = k x + tx
		float a = (float) (1 / k);
		return new Matrix(a, 0, 0, a, (float) (-tx / k), (float) (-(pageHeight - k * pageHeight - ty) / k));
	}

	/** The pane's left edge in the document's units: a glyph from here rightwards is a balloon's. */
	double paneX0InPageUnits() {
		return (paneX0 - tx) / k;
	}

	/** Where the dropped band starts, in the document's units: a box from here rightwards is the markup's. */
	double dropFromX() {
		return (paneX0 - CONNECTOR_REACH - tx) / k;
	}

	@Override
	public String toString() {
		return String.format("k=%.5f (%.2f/300) tx=%.3f ty=%.3f (%.2fpx) pane x0=%.2f", k, k * 300, tx, ty,
				ty * 300 / 72, paneX0);
	}

	/** A document's panes, one per page (null where a page has none), and its balloons' inks and tints. */
	static final class Markup {
		final MarkupPane[] pages;
		final Set<Integer> inks = new HashSet<>();
		final Set<Integer> tints = new HashSet<>();

		Markup(int n) {
			pages = new MarkupPane[n];
		}

		boolean any() {
			for (MarkupPane p : pages) if (p != null) return true;
			return false;
		}

		/** Whether a box painted on a page with a pane is the markup's, not the document's: its left and right
		 *  edges in the document's units. */
		boolean dropped(MarkupPane pane, String kind, int rgb, double lineWidth, double x0Page, double x1Page) {
			if (x0Page >= pane.dropFromX()) return true;
			// a connector's first leg runs along the line to just left of the pane
			if ("stroke".equals(kind) && lineWidth < THIN && x1Page >= pane.dropFromX()) return true;
			if ("stroke".equals(kind)) return lineWidth < THIN && inks.contains(rgb);
			if ("fill".equals(kind)) return tints.contains(rgb);
			return false;
		}
	}

	/** Finds the pane on each page; null where {@link #DESCALE} is off or no page has one. */
	static Markup find(PDDocument doc) throws IOException {
		if (!DESCALE) return null;
		Markup m = new Markup(doc.getNumberOfPages());
		List<List<Paint>> paints = new ArrayList<>();
		int i = 0;
		for (PDPage page : doc.getPages()) {
			PaintCollector c = new PaintCollector(page);
			c.run();
			paints.add(c.paints);
			double W = page.getMediaBox().getWidth(), H = page.getMediaBox().getHeight();
			for (Paint p : c.paints) {
				MarkupPane pane = pane(p, W, H);
				if (pane != null) {
					m.pages[i] = pane;
					break;
				}
			}
			i++;
		}
		if (!m.any()) return null;
		for (i = 0; i < m.pages.length; i++) {
			MarkupPane pane = m.pages[i];
			if (pane == null) continue;
			List<Paint> thin = new ArrayList<>();
			for (Paint p : paints.get(i)) {
				if ("stroke".equals(p.kind) && p.lineWidth < THIN && p.rgb > 0) thin.add(p);
				if (p.x0 < pane.paneX0 - 0.01 || p.rgb == PANE_RGB || p.rgb < 0) continue;
				if ("stroke".equals(p.kind) && p.lineWidth >= THIN && p.rgb != 0) m.inks.add(p.rgb);
				if ("fill".equals(p.kind) && p.rgb != 0xFFFFFF) m.tints.add(p.rgb);
			}
			brackets(thin, m.inks);
		}
		return m;
	}

	/**
	 * Adds the colours of the range brackets among these thin strokes. A bracket is drawn as three strokes of one
	 * colour: a vertical a line tall, and a serif under 0.6pt square at each end. Its colour is the author's ink
	 * even where the comment is resolved and its balloon is drawn faded (gold-n3, comment-balloon-resolved), so the
	 * balloons alone don't give every ink.
	 */
	static void brackets(List<Paint> thin, Set<Integer> inks) {
		for (Paint v : thin) {
			if (v.x1 - v.x0 > 0.05 || v.y1 - v.y0 < 3 || inks.contains(v.rgb)) continue;
			for (Paint s : thin) {
				if (s == v || s.rgb != v.rgb || s.x1 - s.x0 > 0.8 || s.y1 - s.y0 > 0.8) continue;
				boolean atAnEnd = Math.abs(s.y1 - v.y0) <= 0.6 || Math.abs(s.y0 - v.y1) <= 0.6;
				boolean beside = s.x0 <= v.x1 + 0.6 && s.x1 >= v.x0 - 0.6;
				if (atAnEnd && beside) {
					inks.add(v.rgb);
					break;
				}
			}
		}
	}

	/** The pane this paint is, or null. */
	static MarkupPane pane(Paint p, double W, double H) {
		if (!"fill".equals(p.kind) || p.rgb != PANE_RGB) return null;
		double h = p.y1 - p.y0;
		if (p.x0 < 0.4 * W || p.x1 < W - 3 || h < 0.5 * H || h > 0.99 * H || p.y0 < 0) return null;
		double k = (h - 0.25) / H;
		double grid = Math.round(300 * k) / 300.0;
		if (Math.abs(grid - k) * H <= 0.3) k = grid;
		double ty = p.y0;
		double tyGrid = Math.round(ty * 300 / 72) * 72 / 300.0;
		if (Math.abs(tyGrid - ty) <= 0.1) ty = tyGrid;
		return new MarkupPane(k, 0, ty, p.x0, H);
	}

	/** A filled or stroked path on the paper: its kind, colour, line width and box (top-left coordinates). */
	static final class Paint {
		String kind;
		int rgb;
		double lineWidth, x0, y0, x1, y1;
	}

	/** Records every painted path's box, colour and line width, on the paper. */
	private static final class PaintCollector extends PDFGraphicsStreamEngine {
		final List<Paint> paints = new ArrayList<>();
		private final double pageHeight;
		private GeneralPath path = new GeneralPath();

		PaintCollector(PDPage page) {
			super(page);
			pageHeight = page.getMediaBox().getHeight();
		}

		void run() throws IOException {
			processPage(getPage());
		}

		private void record(String kind) {
			Rectangle2D r = path.getBounds2D();
			path = new GeneralPath();
			if (r == null || (r.getWidth() == 0 && r.getHeight() == 0)) return;
			Paint p = new Paint();
			p.kind = kind;
			p.rgb = rgb(kind);
			p.lineWidth = getGraphicsState().getLineWidth();
			p.x0 = r.getX();
			p.x1 = r.getX() + r.getWidth();
			p.y0 = pageHeight - (r.getY() + r.getHeight());
			p.y1 = pageHeight - r.getY();
			paints.add(p);
		}

		private int rgb(String kind) {
			try {
				PDColor c = "stroke".equals(kind) ? getGraphicsState().getStrokingColor()
						: getGraphicsState().getNonStrokingColor();
				return c.toRGB() & 0xFFFFFF;
			} catch (Exception e) {
				return -1;
			}
		}

		@Override
		public void appendRectangle(Point2D p0, Point2D p1, Point2D p2, Point2D p3) {
			path.moveTo((float) p0.getX(), (float) p0.getY());
			path.lineTo((float) p1.getX(), (float) p1.getY());
			path.lineTo((float) p2.getX(), (float) p2.getY());
			path.lineTo((float) p3.getX(), (float) p3.getY());
			path.closePath();
		}

		@Override
		public void drawImage(PDImage pdImage) {
		}

		@Override
		public void clip(int windingRule) {
			path = new GeneralPath();
		}

		@Override
		public void moveTo(float x, float y) {
			path.moveTo(x, y);
		}

		@Override
		public void lineTo(float x, float y) {
			path.lineTo(x, y);
		}

		@Override
		public void curveTo(float x1, float y1, float x2, float y2, float x3, float y3) {
			path.curveTo(x1, y1, x2, y2, x3, y3);
		}

		@Override
		public Point2D getCurrentPoint() {
			return path.getCurrentPoint() == null ? new Point2D.Float(0, 0) : path.getCurrentPoint();
		}

		@Override
		public void closePath() {
			path.closePath();
		}

		@Override
		public void endPath() {
			path = new GeneralPath();
		}

		@Override
		public void strokePath() {
			record("stroke");
		}

		@Override
		public void fillPath(int windingRule) {
			record("fill");
		}

		@Override
		public void fillAndStrokePath(int windingRule) {
			GeneralPath keep = (GeneralPath) path.clone();
			record("fill");
			path = keep;
			record("stroke");
		}

		@Override
		public void shadingFill(COSName shadingName) {
		}
	}
}
