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
package org.docx4j.chart.render.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

import org.junit.Test;

/**
 * CR-089 phase 9, AO (round 6's 9090fb3884): a text outline's compound and inside bands are worked out a group of
 * glyphs at a time, on line segments, where they were worked out on the whole run's curves (a path of 120 MB, out of
 * heap).  The bands are the same: drawn at 8 pixels a point, under a pixel in a thousand is more than a pixel (an
 * eighth of a point) from the other's, and those are hairline seams where a glyph's contours overlap, which each way
 * fills some of and leaves others.  (Pixel for pixel the two differ along their edges, as the whole run's bands differ
 * from themselves worked out a group at a time on the curves: Area's arithmetic on curves is that precise.)
 */
public class TextOutlineBandsTest {

	private static Shape outline() {
		Font font = new Font(Font.SERIF, Font.PLAIN, 30);
		FontRenderContext frc = new FontRenderContext(new AffineTransform(), true, true);
		return font.createGlyphVector(frc, "WordArt, banded: Qgj%").getOutline(10, 40);
	}

	@Test
	public void theBandsAreTheWholeOutlines() {
		Shape outline = outline();
		double w = 1.5;
		String[][] cases = {{"dbl", "false"}, {"thickThin", "false"}, {"thinThick", "false"}, {"tri", "false"}, {"sng", "true"}};
		for (String[] c : cases) {
			boolean inside = Boolean.parseBoolean(c[1]);
			Shape whole = ShapeRenderer.band(outline, w, false, c[0], inside);
			Shape grouped = ShapeRenderer.textBands(outline, w, false, c[0], inside, false, BasicStroke.JOIN_ROUND,
					ShapeRenderer.TEXT_OUTLINE_FLATNESS);
			long[] d = difference(whole, grouped, outline.getBounds2D(), 8);
			assertTrue(c[0] + (inside ? " inside" : "") + ": " + d[0] + " of " + d[1] + " pixels more than a pixel off", d[1] > 1000 && d[0] * 1000 < d[1]);
		}
	}

	@Test
	public void eachGlyphApartIsAGroup() {
		Shape outline = outline();
		int contours = 0;
		for (PathIterator it = outline.getPathIterator(null); !it.isDone(); it.next()) {
			if (it.currentSegment(new double[6]) == PathIterator.SEG_MOVETO) contours++;
		}
		List<Shape> groups = ShapeRenderer.contourGroups(outline, 1.5);
		assertTrue(groups.size() + " groups of " + contours + " contours", groups.size() > 1 && groups.size() < contours);
		// grown far enough, every contour meets the next: one group
		assertEquals(1, ShapeRenderer.contourGroups(outline, 100).size());
	}

	@Test
	public void segmentsAreCountedToTheLimit() {
		Shape r = new Rectangle2D.Double(0, 0, 10, 10);
		assertEquals(6, ShapeRenderer.segments(r, 100));
		assertEquals(3, ShapeRenderer.segments(r, 2));
	}

	/**
	 * The pixels one shape paints with none the other paints within a pixel of it, either way, and the pixels either
	 * paints, at {@code scale} pixels a point
	 */
	private static long[] difference(Shape a, Shape b, Rectangle2D bounds, double scale) {
		int pad = 10;
		int wpx = (int) Math.ceil((bounds.getWidth() + 2 * pad) * scale), hpx = (int) Math.ceil((bounds.getHeight() + 2 * pad) * scale);
		BufferedImage ia = paint(a, bounds, scale, pad, wpx, hpx), ib = paint(b, bounds, scale, pad, wpx, hpx);
		long off = 0, either = 0;
		for (int y = 0; y < hpx; y++) {
			for (int x = 0; x < wpx; x++) {
				boolean pa = black(ia, x, y), pb = black(ib, x, y);
				if (pa || pb) either++;
				if (pa && !near(ib, x, y, true) || pb && !near(ia, x, y, true)
						|| !pa && !near(ib, x, y, false) || !pb && !near(ia, x, y, false)) {
					off++;
				}
			}
		}
		return new long[] {off, either};
	}

	private static boolean black(BufferedImage img, int x, int y) {
		return (img.getRGB(x, y) & 0xffffff) == 0;
	}

	/** Whether the image has a pixel of that kind (painted or not) within a pixel of (x, y) */
	private static boolean near(BufferedImage img, int x, int y, boolean painted) {
		for (int dy = -1; dy <= 1; dy++) {
			for (int dx = -1; dx <= 1; dx++) {
				int xx = x + dx, yy = y + dy;
				if (xx >= 0 && yy >= 0 && xx < img.getWidth() && yy < img.getHeight() && black(img, xx, yy) == painted) return true;
			}
		}
		return false;
	}

	private static BufferedImage paint(Shape s, Rectangle2D bounds, double scale, int pad, int wpx, int hpx) {
		BufferedImage img = new BufferedImage(wpx, hpx, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, wpx, hpx);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
		g.scale(scale, scale);
		g.translate(pad - bounds.getX(), pad - bounds.getY());
		g.setColor(Color.BLACK);
		g.fill(s);
		g.dispose();
		return img;
	}
}
