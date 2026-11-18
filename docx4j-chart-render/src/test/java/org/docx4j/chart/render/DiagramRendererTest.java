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
package org.docx4j.chart.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;

import org.docx4j.XmlUtils;
import org.docx4j.chart.render.api.Drawing;
import org.docx4j.chart.render.api.ShapeRenderer;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.dml.diagram2008.CTGroupShape;
import org.docx4j.dml.diagram2008.CTShape;
import org.docx4j.jaxb.Context;
import org.docx4j.model.color.ThemeColors;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * CR-082 phase 1: a SmartArt diagram's shapes drawn from its drawing cache ({@code dsp:drawing}) where Word draws them.
 * The oracle is phase 0's Word round: the gallery's 229 diagrams (sa10-gallery-01 to -12), the rotation sweep (sa20)
 * and docx4j's own two (sa50, sa51), each Word's save's cache beside the draws of Word's PDF of it, written by
 * CR-082-notes/export_diagrams.py. Measured as {@link GroupRendererTest} measures a group, the two drawings' painted
 * regions aligned at their top left first: where the diagram sits on the page is the FO's, and phase 1's PDF check
 * (CR-082-notes) measured that apart.
 */
public class DiagramRendererTest {

	private static final List<Map<String, Object>> PROBES = new ArrayList<Map<String, Object>>();
	private static ThemeColors theme;

	@BeforeClass
	public static void read() throws Exception {
		try (InputStream in = new GZIPInputStream(DiagramRendererTest.class.getClassLoader().getResourceAsStream("shapes/cr082-word-diagrams.jsonl.gz"));
				BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line; (line = r.readLine()) != null; ) PROBES.add(Json.object(Json.parse(line)));
		}
		// the gallery's theme is Office 2023's, its colours and format scheme (export_diagrams.py)
		try (InputStream in = DiagramRendererTest.class.getClassLoader().getResourceAsStream("org/docx4j/openpackaging/parts/WordprocessingML/theme-2023.xml")) {
			theme = ThemeColors.of((org.docx4j.dml.Theme) XmlUtils.unwrap(XmlUtils.unmarshal(in)));
		}
	}

	static CTDrawing drawing(Map<String, Object> p) throws Exception {
		return (CTDrawing) XmlUtils.unwrap(XmlUtils.unmarshalString((String) p.get("graphic"), Context.jc, CTDrawing.class));
	}

	static ShapeRenderer.Drawn draw(Map<String, Object> p) throws Exception {
		String[] size = ((String) p.get("size")).split("x");
		long cx = Math.round(Double.parseDouble(size[0].trim()) * 12700), cy = Math.round(Double.parseDouble(size[1].trim()) * 12700);
		return ShapeRenderer.drawDiagram(drawing(p), null, theme, cx, cy, id -> null);
	}

	/**
	 * Whether Word draws some of the diagram's text as outlines, which are among its draws: text turned by an angle that
	 * isn't a right angle, the shape's rot plus its txXfrm's (phase 0 §3.3). docx4j draws no text until phase 2.
	 */
	static boolean textAsOutlines(CTGroupShape tree) {
		for (Object o : tree.getSpOrGrpSp()) {
			Object c = XmlUtils.unwrap(o);
			if (c instanceof CTGroupShape && textAsOutlines((CTGroupShape) c)) return true;
			if (!(c instanceof CTShape)) continue;
			CTShape sp = (CTShape) c;
			if (sp.getTxBody() == null || !hasText(sp.getTxBody())) continue;
			long rot = sp.getSpPr() != null && sp.getSpPr().getXfrm() != null ? sp.getSpPr().getXfrm().getRot() : 0;
			if (sp.getTxXfrm() != null) rot += sp.getTxXfrm().getRot();
			if (Math.floorMod(rot, 5400000L) != 0) return true;
		}
		return false;
	}

	private static boolean hasText(org.docx4j.dml.CTTextBody body) {
		for (org.docx4j.dml.CTTextParagraph para : body.getP()) {
			for (Object r : para.getEGTextRun()) {
				if (r instanceof org.docx4j.dml.CTRegularTextRun && ((org.docx4j.dml.CTRegularTextRun) r).getT() != null
						&& !((org.docx4j.dml.CTRegularTextRun) r).getT().trim().isEmpty()) return true;
			}
		}
		return false;
	}

	/**
	 * {@link ShapeRendererTest#apart}, tile by tile: it draws the region where they disagree at 40 pixels a point, but
	 * caps the picture at 12 million pixels, which a diagram's 650 by 400pt takes down to 7 a point, where one pixel
	 * reads as 0.15pt. Tiles of 60pt, overlapping by 6, keep 40; a region no thicker than the overlap is measured whole
	 * in some tile. {@link ShapeRendererTest#where} is the farthest tile's.
	 */
	static double apart(Area a, Area b) {
		Area x = new Area(a);
		x.exclusiveOr(b);
		ShapeRendererTest.where = "";
		if (x.isEmpty()) return 0;
		Rectangle2D r = x.getBounds2D();
		double worst = 0, tile = 60, overlap = 6;
		String where = "";
		for (double ty = r.getY(); ty < r.getMaxY(); ty += tile - overlap) {
			for (double tx = r.getX(); tx < r.getMaxX(); tx += tile - overlap) {
				Area t = new Area(new Rectangle2D.Double(tx, ty, tile, tile));
				t.intersect(x);
				if (t.isEmpty()) continue;
				ShapeRendererTest.where = "";
				double d = ShapeRendererTest.apart(t, new Area());
				if (d > worst) {
					worst = d;
					where = ShapeRendererTest.where;
				}
			}
		}
		ShapeRendererTest.where = where;
		return worst;
	}

	/** Word's fills alone */
	static Area fills(Map<String, Object> p) {
		List<Object> fs = new ArrayList<Object>();
		for (Object o : Json.list(p.get("draws"))) if ("F".equals(Json.object(o).get("k"))) fs.add(o);
		Map<String, Object> q = new java.util.HashMap<String, Object>(p);
		q.put("draws", fs);
		return ShapeRendererTest.word(q);
	}

	/**
	 * What docx4j paints, as {@link ShapeRendererTest#ours}, but as the PDF has it: each path's coordinates to the
	 * 1/10000 point the SVG writes (a trapezoid's apex, two corners 3e-6pt apart in the drawing, is one point there, as
	 * in Word's PDF, and its line's miter is drawn), and only what is visible (a line of alpha 0 is drawn by neither).
	 */
	static Area ours(ShapeRenderer.Drawn drawn) {
		Area out = new Area();
		for (Object o : drawn.getDrawing().getItems()) {
			if (o instanceof Drawing.Area) {
				Drawing.Area a = (Drawing.Area) o;
				java.awt.Shape shape = asWritten(a.getShape());
				if (a.getFill() != null ? a.getFill().getAlpha() > 0 : a.getGradient() != null || a.getPattern() != null || a.getPaint() != null) {
					out.add(new Area(shape));
				}
				if (a.getLine() != null && a.getLine().getAlpha() > 0 && a.getLineWidth() > 0) {
					java.awt.Stroke st = a.getStroke() != null ? a.getStroke() : new java.awt.BasicStroke((float) a.getLineWidth());
					out.add(new Area(st.createStrokedShape(shape)));
				}
			} else if (o instanceof Drawing.Picture) {
				out.add(new Area(((Drawing.Picture) o).getInto()));
			}
		}
		return out;
	}

	/** The colours docx4j paints visibly, as {@link ShapeRendererTest#ourColours} */
	static TreeSet<String> ourColours(ShapeRenderer.Drawn drawn) {
		TreeSet<String> out = new TreeSet<String>();
		for (Object o : drawn.getDrawing().getItems()) {
			if (!(o instanceof Drawing.Area)) continue;
			Drawing.Area a = (Drawing.Area) o;
			if (a.getFill() != null && a.getFill().getAlpha() > 0 && a.getGradient() == null && a.getPattern() == null && a.getPaint() == null) {
				out.add(hex(a.getFill()));
			}
			if (a.getLine() != null && a.getLine().getAlpha() > 0 && a.getLineGradient() == null && a.getLinePattern() == null) {
				out.add(hex(a.getLine()));
			}
		}
		return out;
	}

	private static String hex(java.awt.Color c) {
		return String.format("%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue());
	}

	/** The shape with its coordinates to 1/10000 point */
	static java.awt.geom.Path2D.Double asWritten(java.awt.Shape shape) {
		java.awt.geom.PathIterator it = shape.getPathIterator(null);
		java.awt.geom.Path2D.Double out = new java.awt.geom.Path2D.Double(it.getWindingRule());
		double[] c = new double[6];
		for (; !it.isDone(); it.next()) {
			int t = it.currentSegment(c);
			for (int i = 0; i < 6; i++) c[i] = Math.round(c[i] * 10000) / 10000.0;
			switch (t) {
				case java.awt.geom.PathIterator.SEG_MOVETO: out.moveTo(c[0], c[1]); break;
				case java.awt.geom.PathIterator.SEG_LINETO: out.lineTo(c[0], c[1]); break;
				case java.awt.geom.PathIterator.SEG_QUADTO: out.quadTo(c[0], c[1], c[2], c[3]); break;
				case java.awt.geom.PathIterator.SEG_CUBICTO: out.curveTo(c[0], c[1], c[2], c[3], c[4], c[5]); break;
				default: out.closePath();
			}
		}
		return out;
	}

	/** docx4j's fills alone */
	static Area fills(ShapeRenderer.Drawn drawn) {
		Area out = new Area();
		for (Object o : drawn.getDrawing().getItems()) {
			if (!(o instanceof Drawing.Area)) continue;
			Drawing.Area a = (Drawing.Area) o;
			if (a.getFill() != null || a.getGradient() != null || a.getPattern() != null || a.getPaint() != null) out.add(new Area(a.getShape()));
		}
		return out;
	}

	/** Every diagram paints within this of where Word paints, in points */
	private static final double TOLERANCE = 0.1;

	/** Word's frame is out to its 1/300 inch (0.24pt): a drawing in its place is within this of where the frame says */
	private static final double SHIFT = 0.5;

	/**
	 * The departures known, each with the most it may be off (a little over what it measured), so that it can't grow
	 * unseen:
	 * <ul>
	 * <li>g05-12, Block Cycle (0.117pt): an arrowhead at the end of an arc, which Word fills as one outline it works out
	 * itself, and docx4j strokes and fills apart; CR-080's triangle head on an arc was 0.133pt off for the same reason;</li>
	 * <li>g04-11, Interconnected Block Process (31.75pt): a {@code wedgeRectCallout} whose adjustments are both 0, its
	 * tip at the box's centre. ECMA-376's guides draw the wedge in to the centre from the left edge ({@code xl} is
	 * {@code t1}, {@code xPos}, as {@code dxPos} isn't above 0). Word draws the box without it, the wedge's three
	 * points on the left edge, and draws the other sides as the guides say. One shape, so no rule is made of it.</li>
	 * </ul>
	 */
	private static final Map<String, Double> KNOWN = new java.util.HashMap<String, Double>();
	static {
		KNOWN.put("g05-12", 0.15);
		KNOWN.put("g04-11", 32.0);
	}

	@Test
	public void everyDiagramPaintsWhereWordDoes() throws Exception {
		List<String> off = new ArrayList<String>();
		double worst = 0, worstShift = 0;
		String farthest = "";
		int n = 0, outlined = 0, placedChecked = 0;
		for (Map<String, Object> p : PROBES) {
			if (textAsOutlines(drawing(p).getSpTree())) {
				outlined++;
				continue;
			}
			n++;
			ShapeRenderer.Drawn drawn = draw(p);
			Area word = ShapeRendererTest.word(p), ours = ours(drawn);
			// aligned at the fills' top left, the geometry itself (a line's miters and caps reach past it): where the diagram
			// is on the page is the FO's
			Rectangle2D wb = fills(p).getBounds2D(), ob = fills(drawn).getBounds2D();
			if (wb.isEmpty() || ob.isEmpty()) {
				wb = word.getBounds2D();
				ob = ours.getBounds2D();
			}
			double tx = ob.getX() - wb.getX(), ty = ob.getY() - wb.getY();
			// the alignment is bounded, not absorbed: Word's draws are from its frame's top left (its invisible stroke
			// round the diagram); where the frame is the extent's size, it is the extent, out to Word's 1/300 inch, and
			// the shift must be within a step of that grid. Elsewhere Word's frame reaches past the extent by a rule not
			// measured, and the PDFs' check (phase 1 findings §2) placed them.
			List<Object> frame = Json.list(p.get("frame"));
			String[] ext = ((String) p.get("size")).split("x");
			double fw = Json.number(frame.get(2)) - Json.number(frame.get(0)), fh = Json.number(frame.get(3)) - Json.number(frame.get(1));
			if (Math.abs(fw - Double.parseDouble(ext[0].trim())) <= SHIFT && Math.abs(fh - Double.parseDouble(ext[1].trim())) <= SHIFT) {
				placedChecked++;
				worstShift = Math.max(worstShift, Math.max(Math.abs(tx), Math.abs(ty)));
				if (Math.abs(tx) > SHIFT || Math.abs(ty) > SHIFT) {
					off.add(String.format("%s placed %.2f, %.2f from Word's frame (%s)", p.get("probe"), tx, ty, p.get("note")));
				}
			}
			double ex = tx, ey = ty;
			word.transform(AffineTransform.getTranslateInstance(tx, ty));
			double dist = apart(word, ours);
			TreeSet<String> wc = ShapeRendererTest.wordColours(p), oc = ourColours(drawn);
			if (Boolean.getBoolean("cr082.report")) {
				System.out.println(String.format("   %s %.3f %s shift %.2f %.2f", p.get("probe"), dist, ShapeRendererTest.where, ex, ey));
			}
			if (!wc.equals(oc)) off.add(String.format("%s colours %s, ours %s (%s)", p.get("probe"), wc, oc, p.get("note")));
			Double known = KNOWN.get(p.get("probe"));
			if (known != null) {
				if (dist > known) off.add(String.format("%s %.3f, more than the %.2f known (%s)", p.get("probe"), dist, known, p.get("note")));
				continue;
			}
			if (dist > worst) {
				worst = dist;
				farthest = p.get("probe") + " " + ShapeRendererTest.where;
			}
			if (dist > TOLERANCE) off.add(String.format("%s %.3f %s (%s)", p.get("probe"), dist, ShapeRendererTest.where, p.get("note")));
		}
		for (String l : off) System.out.println("   " + l);
		System.out.println(n + " diagrams (" + outlined + " with text Word draws as outlines set aside until phase 2; " + KNOWN.size()
				+ " known departures), the farthest of the rest " + String.format("%.3f", worst) + " pt from Word's, " + farthest
				+ "; " + placedChecked + " placed within " + String.format("%.2f", worstShift) + " pt of Word's frame");
		assertTrue("too few diagrams whose placement is checked: " + placedChecked, placedChecked >= 50);
		assertTrue(off.size() + " of " + n + " diagrams off Word: " + off, off.isEmpty());
	}

	/** The cache's shapes are listed where they are drawn, at their xfrm (EMU from the diagram's top left), turned as they say */
	@Test
	public void theShapesAreListedWhereTheCachePutsThem() throws Exception {
		Map<String, Object> p = null;
		for (Map<String, Object> q : PROBES) if ("sa20-03".equals(q.get("probe"))) p = q;
		assertNotNull(p);
		CTDrawing d = drawing(p);
		String[] size = ((String) p.get("size")).split("x");
		List<ShapeRenderer.Placed> placed = ShapeRenderer.drawDiagram(d, null, theme, Math.round(Double.parseDouble(size[0].trim()) * 12700),
				Math.round(Double.parseDouble(size[1].trim()) * 12700), id -> null).getChildren();
		assertEquals(d.getSpTree().getSpOrGrpSp().size(), placed.size());
		CTShape first = (CTShape) XmlUtils.unwrap(d.getSpTree().getSpOrGrpSp().get(0));
		assertTrue(placed.get(0).getChild() == first);
		assertEquals(first.getSpPr().getXfrm().getOff().getX() / 12700.0, placed.get(0).getBox().getX(), 1e-9);
		assertEquals(first.getSpPr().getXfrm().getOff().getY() / 12700.0, placed.get(0).getBox().getY(), 1e-9);
		// sa20's page 3: the first node turned 30 degrees by custAng, which Word puts on the shape's xfrm (phase 0 §3.3)
		assertEquals(30, placed.get(0).getRotation(), 1e-9);
	}

	/** An empty cache draws nothing, and a missing one (null) too */
	@Test
	public void anEmptyCacheDrawsNothing() throws Exception {
		CTDrawing d = new CTDrawing();
		d.setSpTree(new CTGroupShape());
		assertTrue(ShapeRenderer.drawDiagram(d, null, theme, 12700 * 100, 12700 * 50, null).isEmpty());
		assertTrue(ShapeRenderer.drawDiagram(null, null, theme, 12700 * 100, 12700 * 50, null).isEmpty());
	}
}
