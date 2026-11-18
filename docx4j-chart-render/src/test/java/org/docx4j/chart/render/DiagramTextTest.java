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

import static org.junit.Assert.assertTrue;

import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import org.docx4j.XmlUtils;
import org.docx4j.chart.render.api.Drawing;
import org.docx4j.chart.render.api.ShapeRenderer;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * CR-082 phase 2: a SmartArt diagram's text drawn from its cache where Word draws it. The oracle is phase 1's
 * ({@link DiagramRendererTest}), with Word's text lines read from its PDFs (CR-082-notes/export_diagrams.py's
 * {@code texts}: each character's origin, its baseline's, from Word's frame). Each text docx4j draws (a run's piece
 * of a line, or a bullet) is paired with the characters of Word's it spells, starting where it starts; the distance
 * is between the two starting points, the diagram aligned at its fills first as phase 1's test aligns it, and the
 * two are in one colour. Every
 * character of Word's must be among docx4j's, and every text of docx4j's among Word's, but those Word draws as
 * outlines (turned by an angle that isn't a right angle, D11: docx4j draws them as text).
 */
public class DiagramTextTest {

	private static final List<Map<String, Object>> PROBES = new ArrayList<Map<String, Object>>();
	private static ThemeColors theme;
	private static ChartFonts fonts;

	@BeforeClass
	public static void read() throws Exception {
		// another round's oracle, written by export_diagrams.py --out, where cr082.oracle names it (a Word round's reading)
		String other = System.getProperty("cr082.oracle");
		try (InputStream in = new GZIPInputStream(other != null ? new java.io.FileInputStream(other)
				: DiagramTextTest.class.getClassLoader().getResourceAsStream("shapes/cr082-word-diagrams.jsonl.gz"));
				BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line; (line = r.readLine()) != null; ) PROBES.add(Json.object(Json.parse(line)));
		}
		org.docx4j.dml.Theme t;
		try (InputStream in = DiagramTextTest.class.getClassLoader().getResourceAsStream("org/docx4j/openpackaging/parts/WordprocessingML/theme-2023.xml")) {
			t = (org.docx4j.dml.Theme) XmlUtils.unwrap(XmlUtils.unmarshal(in));
		}
		theme = ThemeColors.of(t);
		fonts = ChartFonts.of(t, null);
	}

	/**
	 * Word's text is Aptos (the gallery's theme's), and the measure is of docx4j drawing it in Aptos, or in Akasia, its
	 * metric clone (docx4j-export-fo-fonts-theme2023, a test dependency: every advance and kerned width Aptos 2.01's)
	 */
	private static void assumeAptos() {
		String family = fonts.font("+mn-lt", false, false, 12).getFamily().toLowerCase(Locale.ROOT);
		Assume.assumeTrue("neither Aptos nor Akasia is to be had (" + family + ")", family.startsWith("aptos") || family.startsWith("akasia"));
	}

	static ShapeRenderer.Drawn draw(Map<String, Object> p) throws Exception {
		String[] size = ((String) p.get("size")).split("x");
		long cx = Math.round(Double.parseDouble(size[0].trim()) * 12700), cy = Math.round(Double.parseDouble(size[1].trim()) * 12700);
		return ShapeRenderer.drawDiagram(DiagramRendererTest.drawing(p), fonts, theme, cx, cy, id -> null);
	}

	/** A line of Word's: its text, and each character's origin */
	static final class WordLine {
		String text, colour;
		double[][] origins;
		boolean[] matched;
	}

	static List<WordLine> wordLines(Map<String, Object> p, double tx, double ty) {
		List<WordLine> out = new ArrayList<WordLine>();
		Object texts = p.get("texts");
		if (texts == null) return out;
		for (Object o : Json.list(texts)) {
			Map<String, Object> l = Json.object(o);
			WordLine w = new WordLine();
			w.text = (String) l.get("t");
			w.colour = (String) l.get("c");
			List<Object> os = Json.list(l.get("o"));
			w.origins = new double[os.size()][];
			for (int i = 0; i < os.size(); i++) {
				List<Object> xy = Json.list(os.get(i));
				w.origins[i] = new double[] { Json.number(xy.get(0)) + tx, Json.number(xy.get(1)) + ty };
			}
			w.matched = new boolean[w.text.length()];
			out.add(w);
		}
		return out;
	}

	/** The distance from a text of docx4j's to the Word characters it spells, or infinity where none does */
	static final class Match {
		WordLine line;
		int at;
		double distance = Double.POSITIVE_INFINITY;
	}

	static Match match(Drawing.Text t, List<WordLine> lines) {
		String s = t.getText().replaceAll("\\s+$", "");
		Match best = new Match();
		if (s.isEmpty()) return best;
		for (WordLine w : lines) {
			if (w.text.length() != w.origins.length) continue;
			for (int k = w.text.indexOf(s); k >= 0; k = w.text.indexOf(s, k + 1)) {
				double d = Math.hypot(w.origins[k][0] - t.getX(), w.origins[k][1] - t.getBaseline());
				if (d < best.distance) {
					best.distance = d;
					best.line = w;
					best.at = k;
				}
			}
		}
		return best;
	}

	/**
	 * Whether a later text is this one in the same place, drawn over it: a node's text a layout gives two shapes
	 * (Vertical Action List's tab and its panel, g02-10), which Word draws twice too
	 */
	static boolean covered(Drawing.Text t, List<Object> later) {
		for (Object o : later) {
			if (!(o instanceof Drawing.Text)) continue;
			Drawing.Text u = (Drawing.Text) o;
			if (u.getText().equals(t.getText()) && Math.abs(u.getX() - t.getX()) < 1e-6 && Math.abs(u.getBaseline() - t.getBaseline()) < 1e-6) return true;
		}
		return false;
	}

	/** The diagram's shift: docx4j's fills' top left less Word's, as phase 1's test aligns it */
	static double[] shift(Map<String, Object> p, ShapeRenderer.Drawn drawn) {
		Rectangle2D wb = DiagramRendererTest.fills(p).getBounds2D(), ob = DiagramRendererTest.fills(drawn).getBounds2D();
		if (wb.isEmpty() || ob.isEmpty()) {
			Area word = ShapeRendererTest.word(p);
			wb = word.getBounds2D();
			ob = DiagramRendererTest.ours(drawn).getBounds2D();
		}
		return new double[] { ob.getX() - wb.getX(), ob.getY() - wb.getY() };
	}

	private static boolean rightAngle(double a) {
		double m = ((a % 90) + 90) % 90;
		return m < 1e-6 || 90 - m < 1e-6;
	}

	/**
	 * Word's text is within this of docx4j's, in points: Word places its frame and its text on a grid of 1/300 inch
	 * (0.24pt), each, so the alignment and the text are each out by up to half a step; and Word's glyphs are where its
	 * own advances put them, up to 0.4pt from the font's over a word (g11-08's bold "longer label": Aptos Bold's
	 * advances, which Akasia Bold's equal, against Word's PDF), so a centred or right-aligned line's start is too.
	 */
	private static final double TOLERANCE = 1.0;

	/**
	 * Half the texts are within this of Word's, so that a systematic shift can't grow unseen: Word's text sits a constant
	 * 0.12pt (half its grid's step) below docx4j's, at every size, and the median is 0.17
	 */
	private static final double MEDIAN = 0.2;

	/**
	 * The departures known, each a probe's texts (docx4j's, and the lines of Word's they would be), with the most each
	 * may be off, in points; the probe's other texts are held to the tolerance:
	 * <ul>
	 * <li>g11-08, Small Dots Horizontal (99): "Node Two has a longer label" in bold 27pt in a line 144.81pt wide. Aptos
	 * Bold's advances make "longer label" 145.06pt and docx4j wraps it; Word's own advances make it 144.66 and keep it,
	 * the paragraph a line shorter, so each line is elsewhere. A knife edge of 0.25pt, the only break of 255 diagrams
	 * that differs (Bubble Picture List's 15% spacing, g10-04, was known too until round cr082-lnspc gave the rule,
	 * phase 2 findings).</li>
	 * </ul>
	 */
	private static final java.util.Map<String, Double> KNOWN = new java.util.HashMap<String, Double>();

	/**
	 * The diagrams whose text Word draws in a colour other than its cache's (63 texts in 11 diagrams). The cache's
	 * colour is the quick style's ({@code a:fontRef}) in every shape of the gallery. Word's isn't that, or the colour
	 * part's ({@code txFillClrLst}) either, in these. A pyramid's levels (node1: the colour part's list empty, the
	 * quick style's lt1) Word draws black, where Basic Block List's nodes, with the same label and the same two, it draws
	 * white. Vertical Chevron List's descendant text (alignAcc1, dk1) it draws white. Word's own layout decides
	 * (phase 4); docx4j draws the cache's (phase 2 findings).
	 */
	private static final java.util.Set<String> KNOWN_COLOUR = new java.util.HashSet<String>(java.util.Arrays.asList("g02-06", "g05-07", "g09-07",
			"g09-08", "g09-09", "g09-10", "g10-03", "g10-18", "g10-20", "g11-05", "g11-06"));
	static {
		for (String t : new String[] { "Node Two", "has a", "longer", "label", "longer label" }) KNOWN.put("g11-08|" + t, 99.0);
	}

	/** A known departure's ceiling for this text of this probe, or null */
	private static Double known(Map<String, Object> p, String text) {
		return KNOWN.get(p.get("probe") + "|" + text.trim());
	}

	@Test
	public void everyDiagramsTextIsWhereWordSetsIt() throws Exception {
		assumeAptos();
		boolean report = Boolean.getBoolean("cr082.report");
		List<String> off = new ArrayList<String>();
		int texts = 0, chars = 0;
		double worst = 0;
		String farthest = "";
		List<Double> all = new ArrayList<Double>();
		for (Map<String, Object> p : PROBES) {
			ShapeRenderer.Drawn drawn = draw(p);
			double[] sh = shift(p, drawn);
			List<WordLine> lines = wordLines(p, sh[0], sh[1]);
			List<Object> items = drawn.getDrawing().getItems();
			for (int i = 0; i < items.size(); i++) {
				if (!(items.get(i) instanceof Drawing.Text)) continue;
				Drawing.Text t = (Drawing.Text) items.get(i);
				if (t.getText().trim().isEmpty() || covered(t, items.subList(i + 1, items.size()))) continue;
				Match m = match(t, lines);
				Double known = known(p, t.getText());
				if (m.line == null || m.distance > 10) {
					if (rightAngle(t.getAngle()) && known == null) {
						off.add(String.format("%s: \"%s\" at %.2f, %.2f (%.0f deg) isn't Word's (%s)", p.get("probe"), t.getText(), t.getX(), t.getBaseline(),
								t.getAngle(), p.get("note")));
					}
					continue;
				}
				texts++;
				if (known == null) all.add(m.distance);
				String s = t.getText().replaceAll("\\s+$", "");
				for (int k = 0; k < s.length(); k++) m.line.matched[m.at + k] = true;
				if (report) System.out.println(String.format(Locale.ROOT, "   %s %.3f \"%s\" ours %.2f %.2f word %.2f %.2f sz %.1f angle %.0f", p.get("probe"),
						m.distance, s, t.getX(), t.getBaseline(), m.line.origins[m.at][0], m.line.origins[m.at][1], t.getFont().getSize2D(), t.getAngle()));
				String colour = String.format("%02X%02X%02X", t.getColour().getRed(), t.getColour().getGreen(), t.getColour().getBlue());
				if (!colour.equals(m.line.colour) && !KNOWN_COLOUR.contains(p.get("probe"))) {
					off.add(String.format("%s: \"%s\" in %s, Word's in %s (%s)", p.get("probe"), s, colour, m.line.colour, p.get("note")));
				}
				if (known != null) {
					if (m.distance > known) off.add(String.format("%s: \"%s\" %.2fpt from Word's, more than the %.1f known (%s)", p.get("probe"), s,
							m.distance, known, p.get("note")));
					continue;
				}
				if (m.distance > worst) {
					worst = m.distance;
					farthest = p.get("probe") + " \"" + s + "\"";
				}
				if (m.distance > TOLERANCE) {
					off.add(String.format("%s: \"%s\" %.2fpt from Word's (ours %.2f, %.2f; Word's %.2f, %.2f) (%s)", p.get("probe"), s, m.distance, t.getX(),
							t.getBaseline(), m.line.origins[m.at][0], m.line.origins[m.at][1], p.get("note")));
				}
			}
			for (WordLine w : lines) {
				if (known(p, w.text) != null) continue;
				for (int i = 0; i < w.text.length(); i++) {
					if (Character.isWhitespace(w.text.charAt(i))) continue;
					chars++;
					if (!w.matched[i]) {
						off.add(String.format("%s: Word's \"%s\" (from \"%s\") isn't docx4j's (%s)", p.get("probe"), w.text.trim(), w.text.substring(i).trim(),
								p.get("note")));
						break;
					}
				}
			}
		}
		java.util.Collections.sort(all);
		for (String l : off) System.out.println("   " + l);
		System.out.println(String.format("%d texts paired with Word's, %d characters of Word's; median %.3f, 90%% %.3f, farthest %.3f pt (%s)", texts,
				chars, all.isEmpty() ? 0 : all.get(all.size() / 2), all.isEmpty() ? 0 : all.get(all.size() * 9 / 10), worst, farthest));
		assertTrue("too few texts paired: " + texts, texts > 2000);
		assertTrue("the median is " + all.get(all.size() / 2), all.get(all.size() / 2) <= MEDIAN);
		assertTrue(off.size() + " off Word: " + off, off.isEmpty());
	}
	/** A text's glyphs as it is drawn: from its baseline's start, kerned as it is laid out, turned about that point */
	static java.awt.Shape glyphs(Drawing.Text t) {
		java.awt.font.FontRenderContext frc = new java.awt.font.FontRenderContext(null, true, true);
		char[] cs = t.getText().toCharArray();
		java.awt.font.GlyphVector gv = t.getFont().layoutGlyphVector(frc, cs, 0, cs.length, java.awt.Font.LAYOUT_LEFT_TO_RIGHT);
		java.awt.Shape g = gv.getOutline((float) t.getX(), (float) t.getBaseline());
		return java.awt.geom.AffineTransform.getRotateInstance(Math.toRadians(t.getAngle()), t.getX(), t.getBaseline()).createTransformedShape(g);
	}

	/** Word's outlines of turned text are within this of docx4j's glyphs, each edge of their bounds, in points */
	private static final double OUTLINE_TOLERANCE = 1.0;

	/**
	 * Word's fills that are the outlines of the text it draws as outlines: those in a turned text's colour that lie
	 * within 5pt of docx4j's glyphs of that text (the glyphs of a node's text lie within the node, so an area of all
	 * that is painted can't see them)
	 */
	static Area wordGlyphs(Map<String, Object> p, List<Drawing.Text> turned, double[] sh) {
		Area out = new Area();
		for (Object o : Json.list(p.get("draws"))) {
			Map<String, Object> d = Json.object(o);
			if (!"F".equals(d.get("k"))) continue;
			Map<String, Object> one = new java.util.HashMap<String, Object>(p);
			one.put("draws", java.util.Collections.singletonList(o));
			Area a = ShapeRendererTest.word(one);
			a.transform(java.awt.geom.AffineTransform.getTranslateInstance(sh[0], sh[1]));
			Rectangle2D b = a.getBounds2D();
			for (Drawing.Text t : turned) {
				String c = String.format("%02X%02X%02X", t.getColour().getRed(), t.getColour().getGreen(), t.getColour().getBlue());
				Rectangle2D g = glyphs(t).getBounds2D();
				g = new Rectangle2D.Double(g.getX() - 5, g.getY() - 5, g.getWidth() + 10, g.getHeight() + 10);
				if (c.equalsIgnoreCase(String.valueOf(d.get("fill"))) && g.contains(b)) {
					out.add(a);
					break;
				}
			}
		}
		return out;
	}

	/**
	 * Text turned by an angle that isn't a right angle, which Word draws as outlines with no text (phase 0 §3.3, D11)
	 * and docx4j as text: Word's outlines against docx4j's glyphs, the bounds of each diagram's, edge by edge
	 */
	@Test
	public void turnedTextIsWhereWordDrawsItsOutlines() throws Exception {
		assumeAptos();
		List<String> off = new ArrayList<String>();
		int n = 0;
		double worst = 0;
		String farthest = "";
		for (Map<String, Object> p : PROBES) {
			if (!DiagramRendererTest.textAsOutlines(DiagramRendererTest.drawing(p).getSpTree())) continue;
			n++;
			ShapeRenderer.Drawn drawn = draw(p);
			Area ours = new Area();
			List<Drawing.Text> turned = new ArrayList<Drawing.Text>();
			for (Object o : drawn.getDrawing().getItems()) {
				if (o instanceof Drawing.Text && !rightAngle(((Drawing.Text) o).getAngle())) {
					turned.add((Drawing.Text) o);
					ours.add(new Area(glyphs((Drawing.Text) o)));
				}
			}
			// aligned at the fills that aren't in a turned text's colour: Word's glyphs are fills too
			java.util.Set<String> colours = new java.util.HashSet<String>();
			for (Drawing.Text t : turned) colours.add(String.format("%02X%02X%02X", t.getColour().getRed(), t.getColour().getGreen(), t.getColour().getBlue()));
			Map<String, Object> shapes = new java.util.HashMap<String, Object>(p);
			List<Object> fs = new ArrayList<Object>();
			for (Object o : Json.list(p.get("draws"))) {
				Map<String, Object> d = Json.object(o);
				if (!"F".equals(d.get("k")) || !colours.contains(String.valueOf(d.get("fill")).toUpperCase(Locale.ROOT))) fs.add(o);
			}
			shapes.put("draws", fs);
			Area word = wordGlyphs(p, turned, shift(shapes, drawn));
			assertTrue(p.get("probe") + ": no outlines", !word.isEmpty() && !ours.isEmpty());
			// the glyphs' bounds, edge by edge: their outlines differ where Akasia's glyph does (its 1 has a foot, Aptos's
			// hasn't), so the regions where they disagree measure the face, not the place
			Rectangle2D wb = word.getBounds2D(), ob = ours.getBounds2D();
			double d = Math.max(Math.max(Math.abs(wb.getMinX() - ob.getMinX()), Math.abs(wb.getMaxX() - ob.getMaxX())),
					Math.max(Math.abs(wb.getMinY() - ob.getMinY()), Math.abs(wb.getMaxY() - ob.getMaxY())));
			if (Boolean.getBoolean("cr082.report")) {
				System.out.println(String.format(Locale.ROOT, "   %s %.3f word %.2f %.2f %.2f x %.2f ours %.2f %.2f %.2f x %.2f", p.get("probe"), d,
						wb.getCenterX(), wb.getCenterY(), wb.getWidth(), wb.getHeight(), ob.getCenterX(), ob.getCenterY(), ob.getWidth(), ob.getHeight()));
			}
			if (d > worst) {
				worst = d;
				farthest = (String) p.get("probe");
			}
			if (d > OUTLINE_TOLERANCE) off.add(String.format("%s %.3f (%s)", p.get("probe"), d, p.get("note")));
		}
		for (String l : off) System.out.println("   " + l);
		System.out.println(String.format("%d diagrams with text Word draws as outlines; the farthest %.3f pt (%s)", n, worst, farthest));
		assertTrue("too few: " + n, n >= 20);
		assertTrue(off.size() + " of " + n + " off Word: " + off, off.isEmpty());
	}
}
