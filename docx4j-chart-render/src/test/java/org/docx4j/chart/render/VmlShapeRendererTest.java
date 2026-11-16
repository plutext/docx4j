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
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.chart.render.api.ShapeRenderer;
import org.docx4j.model.shapes.VmlShapes;
import org.docx4j.vml.CTGroup;
import org.docx4j.vml.CTShapetype;
import org.docx4j.vml.VmlShapeElements;
import org.junit.BeforeClass;
import org.junit.Test;

import jakarta.xml.bind.JAXBElement;

/**
 * {@link ShapeRenderer#drawVml} against what Word 16.0.20326.20318's PDFs of CR-086 phase 0's probes paint
 * (shapes/cr086-word-drawn.jsonl.gz, from CR-086-notes/export_drawn.py): each probe's element read in its own document
 * as Word read it, drawn with its paint, and compared with Word's drawing by CR-080's measure
 * ({@link ShapeRendererTest#apart}: the thickness of where the two paint differently) and by its colours.
 */
public class VmlShapeRendererTest {

	/** Every probe paints within this of where Word paints, in points (CR-080's) */
	private static final double TOLERANCE = 0.1;

	/** Where phase 0 put each shape's box on the page */
	private static final double X0 = 180, Y0 = 252;

	/** The probes that don't, each with its bound (Infinity: not compared) and why */
	private static final Map<String, Object[]> KNOWN = new HashMap<String, Object[]>();
	static {
		KNOWN.put("vs15-07", new Object[] { Double.POSITIVE_INFINITY, "a perspective shadow: not drawn, reported (D6)" });
		KNOWN.put("vs14-77", new Object[] { 0.15, "a triangle head on a curve: its base meets the curve a little differently (CR-080's fp31-069)" });
		KNOWN.put("vs32-16", new Object[] { 0.45, "connector 40: Word's path starts with two curves of no length, which the measure strokes with a dot of its round join" });
		for (String id : new String[] { "vs31-178", "vs31-181", "vs31-184", "vs31-187" }) {
			KNOWN.put(id, new Object[] { 0.12, "a curved arrow, its arrow's width moved: the sharp tip's mitre lengthens the geometry's 0.02pt" });
		}
		KNOWN.put("vs15-15", new Object[] { Double.POSITIVE_INFINITY, "o:extrusion: Word draws it in 3-D, docx4j flat, reported (D9)" });
		KNOWN.put("vs17-13", new Object[] { Double.POSITIVE_INFINITY, "a rule in a table cell: the page's draws are the cell's borders too; its place is the FO's (VmlShapeFoTest)" });
		// a rule's bevel: Word's lines of 1/300 inch on its grid, the right one just outside the fill's edge (0.22pt), docx4j's inside it
		for (String id : new String[] { "vs17-01", "vs17-09", "vs17-12" }) {
			KNOWN.put(id, new Object[] { 0.25, "a standard rule's bevel lines on Word's 1/300-inch grid, the right one past the fill's edge" });
		}
	}

	/** In docx4j's PDFs, also these */
	private static final Map<String, Object[]> PDF_KNOWN = new HashMap<String, Object[]>();
	static {
		// a rule is in its line, and the label lines above it wrap otherwise in docx4j (Carlito for Aptos): its place against
		// the lines either side is CR-086-notes/rule_lines.py's
		for (int i = 1; i <= 14; i++) {
			PDF_KNOWN.put(String.format("vs17-%02d", i), new Object[] { Double.POSITIVE_INFINITY, "a rule: its line's place on the page" });
		}
		/* a turned group's members: Word's are 0.01 and 0.04 pt left of where the turn puts them (their boxes' left at
		 * 25.35 and 94.60 for 25.359 and 94.641: truncated to twips, it seems, on two points), docx4j's where it puts them;
		 * 0.079 in the drawing, 0.106 once in the PDF */
		PDF_KNOWN.put("vs18-06", new Object[] { 0.12, "a turned group's members: Word's 0.01 and 0.04 pt left of the turn's place" });
	}

	private static final List<Map<String, Object>> PROBES = new ArrayList<Map<String, Object>>();
	private static final Map<String, Object> DOCS = new HashMap<String, Object>();
	private static final Map<String, List<VmlShapeElements>> PAGES = new HashMap<String, List<VmlShapeElements>>();
	private static BufferedImage picture;

	@BeforeClass
	public static void read() throws Exception {
		try (InputStream in = new GZIPInputStream(VmlShapeRendererTest.class.getClassLoader().getResourceAsStream("shapes/cr086-word-drawn.jsonl.gz"));
				BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line; (line = r.readLine()) != null; ) {
				Map<String, Object> o = Json.object(Json.parse(line));
				if (o.containsKey("doc")) {
					Object doc = XmlUtils.unmarshalString((String) o.get("xml"));
					DOCS.put((String) o.get("doc"), doc);
					PAGES.put((String) o.get("doc"), elements(doc));
				} else {
					PROBES.add(o);
				}
			}
		}
		try (InputStream in = VmlShapeRendererTest.class.getClassLoader().getResourceAsStream("shapes/cr086-picture.png")) {
			picture = javax.imageio.ImageIO.read(in);
		}
		assertEquals(21, DOCS.size());
		assertEquals(707, PROBES.size());
	}

	/** The shape element (or group) of each w:pict or w:object, in document order: page n's probe is the n-th. */
	private static List<VmlShapeElements> elements(Object doc) {
		final List<VmlShapeElements> out = new ArrayList<VmlShapeElements>();
		new TraversalUtil(doc, new TraversalUtil.CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				Object u = XmlUtils.unwrap(o);
				List<Object> any = u instanceof org.docx4j.wml.Pict ? ((org.docx4j.wml.Pict) u).getAnyAndAny()
						: u instanceof org.docx4j.wml.CTObject ? ((org.docx4j.wml.CTObject) u).getAnyAndAny() : null;
				if (any == null) return null;
				VmlShapeElements found = null;
				for (Object a : any) {
					Object v = a instanceof JAXBElement ? ((JAXBElement<?>) a).getValue() : a;
					if (v instanceof VmlShapeElements && !(v instanceof CTShapetype)) {
						found = (VmlShapeElements) v;
						break;
					}
				}
				out.add(found);
				return null;
			}
		});
		return out;
	}

	static Map<String, String> style(String css) {
		Map<String, String> out = new LinkedHashMap<String, String>();
		if (css == null) return out;
		for (String decl : css.split(";")) {
			int c = decl.indexOf(':');
			if (c > 0) out.put(decl.substring(0, c).trim().toLowerCase(Locale.ROOT), decl.substring(c + 1).trim());
		}
		return out;
	}

	/** docx4j's drawing of a probe, and the transform from its frame to Word's (the page less (180, 252)) */
	private static Object[] draw(Map<String, Object> p) {
		VmlShapeElements e = PAGES.get(p.get("file")).get(Json.number(p.get("page")).intValue() - 1);
		assertNotNull(p.get("probe") + ": no element", e);
		if (e instanceof CTGroup) {
			// a group (phase 4): its members into one drawing in its frame
			CTGroup g = (CTGroup) e;
			Map<String, String> st = style(g.getStyle());
			double w = VmlShapes.length(st.get("width"), 0), h = VmlShapes.length(st.get("height"), 0);
			double x = VmlShapes.length(st.get("margin-left"), 0), y = VmlShapes.length(st.get("margin-top"), 0);
			String flip = st.getOrDefault("flip", "");
			ShapeRenderer.Drawn drawn = ShapeRenderer.drawVmlGroup(g, DOCS.get(p.get("file")), null, null, w, h,
					org.docx4j.model.shapes.VmlGroup.rotation(st.get("rotation")), flip.contains("x"), flip.contains("y"), id -> picture);
			return new Object[] { drawn, AffineTransform.getTranslateInstance(x - X0, y - Y0) };
		}
		VmlShapes.Resolved r = VmlShapes.resolve(e, DOCS.get(p.get("file")), null);
		Map<String, String> st = style(r.getStyle());
		double w = VmlShapes.length(st.get("width"), 0), h = VmlShapes.length(st.get("height"), 0);
		double x = VmlShapes.length(st.get("margin-left"), 0), y = VmlShapes.length(st.get("margin-top"), 0);
		if (isRule(e)) {
			/* a rule (phase 3): its width (o:hrpct of the column) and place (its line) are the FO's, so it is drawn at the
			 * width of Word's and at its own place; the height its style's, the drawing (fill, stroke, bevel) this test's */
			Map<String, Object> first = new HashMap<String, Object>();
			first.put("draws", Json.list(p.get("draws")).subList(0, 1));
			java.awt.geom.Rectangle2D b = ShapeRendererTest.word(first).getBounds2D();
			org.docx4j.vml.VmlAllCoreAttributes a = (org.docx4j.vml.VmlAllCoreAttributes) e;
			boolean bevel = isTrue(a.getHrstd()) && !isTrue(a.getHrnoshade());
			ShapeRenderer.Drawn drawn = ShapeRenderer.drawVmlRule(r, null, b.getWidth(), h, bevel);
			// its foot at Word's fill's, its height in Word's pixels as drawVmlRule draws it
			return new Object[] { drawn, AffineTransform.getTranslateInstance(b.getX(), b.getMaxY() - Math.round(h / 0.24) * 0.24) };
		}
		if (r.has(org.docx4j.vml.CTImageData.class)) {
			// a picture (phase 3): its box, as Word's picture is compared by its box, and its frame
			ShapeRenderer.Drawn drawn = ShapeRenderer.drawVmlFrame(r, null, w, h);
			drawn.getDrawing().add(new org.docx4j.chart.render.api.Drawing.Picture(picture, new java.awt.geom.Rectangle2D.Double(0, 0, w, h), null));
			return new Object[] { drawn, AffineTransform.getTranslateInstance(x - X0, y - Y0) };
		}
		String flip = st.getOrDefault("flip", "");
		String rot = st.get("rotation");
		double turn = rot == null ? 0 : rot.endsWith("fd") ? Double.parseDouble(rot.substring(0, rot.length() - 2)) / 65536 : Double.parseDouble(rot);
		ShapeRenderer.Drawn drawn = ShapeRenderer.drawVml(r, null, w, h, turn, flip.contains("x"), flip.contains("y"), id -> picture);
		return new Object[] { drawn, AffineTransform.getTranslateInstance(x - X0, y - Y0) };
	}

	private static boolean isRule(VmlShapeElements e) {
		return e instanceof org.docx4j.vml.VmlAllCoreAttributes && isTrue(((org.docx4j.vml.VmlAllCoreAttributes) e).getHr());
	}

	private static boolean isTrue(org.docx4j.vml.officedrawing.STTrueFalse v) {
		return v == org.docx4j.vml.officedrawing.STTrueFalse.T || v == org.docx4j.vml.officedrawing.STTrueFalse.TRUE;
	}

	@Test
	public void everyProbePaintsWhereWordDoes() {
		List<String> off = new ArrayList<String>();
		double worst = 0;
		String farthest = "";
		for (Map<String, Object> p : PROBES) {
			String id = (String) p.get("probe");
			Object[] d = draw(p);
			ShapeRenderer.Drawn drawn = (ShapeRenderer.Drawn) d[0];
			Area ours = ShapeRendererTest.ours(drawn).createTransformedArea((AffineTransform) d[1]);
			ShapeRendererTest.where = "";
			Object[] known = KNOWN.get(id);
			double bound = known == null ? TOLERANCE : (Double) known[0];
			if (Double.isInfinite(bound)) continue;
			double dist = ShapeRendererTest.apart(ShapeRendererTest.word(p), ours);
			TreeSet<String> wc = ShapeRendererTest.wordColours(p), oc = ShapeRendererTest.ourColours(drawn);
			if (known == null && dist > worst) {
				worst = dist;
				farthest = id;
			}
			if (dist > bound || !wc.equals(oc)) {
				off.add(String.format("%s %.3f %s%s (%s)", id, dist, ShapeRendererTest.where, wc.equals(oc) ? "" : " colours " + wc + ", ours " + oc,
						p.get("note")));
			}
		}
		for (String l : off) System.out.println("   " + l);
		assertTrue(off.size() + " of " + PROBES.size() + " probes off Word: " + off, off.isEmpty());
		System.out.println(PROBES.size() + " probes, the farthest " + String.format("%.3f", worst) + " pt from Word's (" + farthest + "), but for "
				+ KNOWN.keySet());
	}

	/**
	 * The end button (195): Word fills its icon, sets its shapetype fills, darkened only, not also in the shape's fill
	 * (vs30-134: one 9DC3E6 fill, the button's).
	 */
	@Test
	public void anEndButtonsIconIsDarkenedOnly() throws Exception {
		Object doc = XmlUtils.unmarshalString("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
				+ " xmlns:v=\"urn:schemas-microsoft-com:vml\"><w:body><w:p><w:r><w:pict><v:shape style=\"width:100pt;height:100pt\""
				+ " type=\"#_x0000_t195\" fillcolor=\"#9DC3E6\"/></w:pict></w:r></w:p></w:body></w:document>");
		VmlShapeElements e = elements(doc).get(0);
		ShapeRenderer.Drawn drawn = ShapeRenderer.drawVml(VmlShapes.resolve(e, doc, null), null, 100, 100, 0, false, false, null);
		int plain = 0, darkened = 0;
		for (Object o : drawn.getDrawing().getItems()) {
			if (!(o instanceof org.docx4j.chart.render.api.Drawing.Area)) continue;
			java.awt.Color c = ((org.docx4j.chart.render.api.Drawing.Area) o).getFill();
			if (c == null) continue;
			if (c.getRGB() == new java.awt.Color(0x9D, 0xC3, 0xE6).getRGB()) plain++;
			if (c.getRGB() == new java.awt.Color(0x5E, 0x75, 0x8A).getRGB()) darkened++;
		}
		assertEquals("the button's fill alone", 1, plain);
		assertEquals("the bevel's right face and the icon's two sets", 3, darkened);
	}

	/** A VML document of one w:pict holding this, its first element resolved */
	private static VmlShapes.Resolved one(String vml) throws Exception {
		Object doc = XmlUtils.unmarshalString("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
				+ " xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\"><w:body><w:p><w:r><w:pict>"
				+ vml + "</w:pict></w:r></w:p></w:body></w:document>");
		return VmlShapes.resolve(elements(doc).get(0), doc, null);
	}

	/** A picture's frame (phase 3) is its line alone: a stroked picture's fillcolor isn't drawn under it (vs16-20) */
	@Test
	public void aPicturesFrameHasNoFill() throws Exception {
		ShapeRenderer.Drawn drawn = ShapeRenderer.drawVmlFrame(one("<v:shape style=\"width:100pt;height:100pt\" type=\"#_x0000_t75\""
				+ " stroked=\"t\" strokecolor=\"red\" strokeweight=\"3pt\" filled=\"t\" fillcolor=\"yellow\"/>"), null, 100, 100);
		assertTrue(drawn.isEmpty() ? "no frame" : "drawn", !drawn.isEmpty());
		assertEquals(new TreeSet<String>(java.util.Collections.singleton("FF0000")), ShapeRendererTest.ourColours(drawn));
	}

	/** A filled shape's shadow is stroked from a 1.5pt line, not at 1.25 (cr086-phase3b's vs43-03, -04) */
	@Test
	public void aShadowIsStrokedFrom1Point5() throws Exception {
		for (String[] c : new String[][] { { "1.25", "1" }, { "1.5", "2" } }) {
			ShapeRenderer.Drawn drawn = ShapeRenderer.drawVml(one("<v:rect style=\"width:144pt;height:72pt\" fillcolor=\"#9DC3E6\""
					+ " strokecolor=\"#1F4E79\" strokeweight=\"" + c[0] + "pt\"><v:shadow on=\"t\" offset=\"4pt,4pt\"/></v:rect>"), null, 144, 72, 0,
					false, false, null);
			int shadow = 0;
			for (Object o : drawn.getDrawing().getItems()) {
				org.docx4j.chart.render.api.Drawing.Area a = (org.docx4j.chart.render.api.Drawing.Area) o;
				if ("shape.shadow".equals(a.getRole())) shadow++;
			}
			assertEquals(c[0] + "pt", Integer.parseInt(c[1]), shadow);
		}
	}

	/** A standard rule's bevel (phase 3, vs17-01): the top and left lines A0A0A0, then the right and bottom E3E3E3, last */
	@Test
	public void aRulesBevelIsInWordsOrder() throws Exception {
		ShapeRenderer.Drawn drawn = ShapeRenderer.drawVmlRule(one("<v:rect style=\"width:0;height:4pt\" o:hr=\"t\" o:hrstd=\"t\""
				+ " fillcolor=\"red\" stroked=\"f\"/>"), null, 451.2, 4, true);
		List<Object> items = drawn.getDrawing().getItems();
		String[] expected = { "FF0000", "A0A0A0", "A0A0A0", "E3E3E3", "E3E3E3" };
		assertEquals(expected.length, items.size());
		for (int i = 0; i < expected.length; i++) {
			java.awt.Color c = ((org.docx4j.chart.render.api.Drawing.Area) items.get(i)).getFill();
			assertEquals("item " + i, expected[i], String.format("%06X", c.getRGB() & 0xFFFFFF));
		}
	}

	/**
	 * CR-086 phase 2's gate on the PDF: docx4j's PDFs of phase 0's probe files, read as Word's are
	 * (CR-086-notes/read_vml_shapes.py --out, then export_drawn.py --json --out), against Word's, by the same measure.
	 * Run where -Dcr086.pdfDraws names that file; skipped otherwise, as the PDFs come from docx4j-export-fo.
	 */
	@Test
	public void docx4jsPdfsPaintWhereWordsDo() throws Exception {
		String file = System.getProperty("cr086.pdfDraws");
		org.junit.Assume.assumeTrue("no -Dcr086.pdfDraws", file != null);
		Map<String, Map<String, Object>> ours = new HashMap<String, Map<String, Object>>();
		try (InputStream in = new GZIPInputStream(new java.io.FileInputStream(file));
				BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line; (line = r.readLine()) != null; ) {
				Map<String, Object> p = Json.object(Json.parse(line));
				if (p.containsKey("probe")) ours.put((String) p.get("probe"), p);
			}
		}
		List<String> off = new ArrayList<String>(), missing = new ArrayList<String>();
		double worst = 0;
		int n = 0;
		for (Map<String, Object> p : PROBES) {
			String id = (String) p.get("probe");
			Object[] known = PDF_KNOWN.containsKey(id) ? PDF_KNOWN.get(id) : KNOWN.get(id);
			double bound = known == null ? TOLERANCE : (Double) known[0];
			if (Double.isInfinite(bound)) continue;
			Map<String, Object> o = ours.get(id);
			if (o == null) {
				if (!Json.list(p.get("draws")).isEmpty()) missing.add(id);
				continue;
			}
			n++;
			ShapeRendererTest.where = "";
			double dist = ShapeRendererTest.apart(ShapeRendererTest.word(p), ShapeRendererTest.word(o));
			TreeSet<String> wc = ShapeRendererTest.wordColours(p), oc = ShapeRendererTest.wordColours(o);
			if (known == null) worst = Math.max(worst, dist);
			if (dist > bound || !wc.equals(oc)) {
				off.add(String.format("%s %.3f %s%s (%s)", id, dist, ShapeRendererTest.where, wc.equals(oc) ? "" : " colours " + wc + ", docx4j's " + oc,
						p.get("note")));
			}
		}
		for (String l : off) System.out.println("   " + l);
		System.out.println(n + " probes in docx4j's PDFs, " + off.size() + " off Word's, " + missing.size() + " missing " + missing + "; the farthest "
				+ String.format("%.3f", worst) + " pt, but for " + KNOWN.keySet() + " and " + PDF_KNOWN.keySet());
		assertTrue(off.size() + " of " + n + " probes in docx4j's PDFs off Word's", off.isEmpty());
		assertTrue(missing + " not drawn in docx4j's PDFs", missing.isEmpty());
	}
}
