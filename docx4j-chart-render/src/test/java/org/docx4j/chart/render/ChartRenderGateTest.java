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
package org.docx4j.chart.render;

import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.Docx4jProperties;
import org.docx4j.chart.render.api.Drawing;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.chart.ChartModel;
import org.docx4j.model.chart.ChartRef;
import org.docx4j.model.chart.Charts;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.junit.Assume;
import org.junit.Test;

/**
 * CR-037's gate (§5, D4): each render probe the renderer draws, laid out and drawn against
 * Office's (the oracle in charts/render/, README there): Excel's layout, Word's PDF (Excel's own
 * charts, which have no docx: the layout alone); R1's pptx against PowerPoint's layout and PDF;
 * Word's and PowerPoint's own charts (office/) against their PDFs.  Prints the
 * scoreboard; every probe drawn must be within tolerance in every element, but those
 * {@link #OPEN}, each with what is not yet Office's.
 *
 * <p><b>The gate needs the faces Office drew the oracle in</b> - Calibri, Aptos and Aptos
 * Narrow ({@link #ORACLE_FACES}) - which docx4j does not ship, being Microsoft's.  Supply them
 * with {@code -Dcharts.fonts=<folder of .ttf>}; without them the gate skips rather than fails,
 * and says why.  It is in part a text-metric gate: the geometry is laid out the same either
 * way, but every string is measured in whatever face stands in, so its box comes out a
 * fraction of a point out and the miss is reported against the renderer.  Measured on macOS
 * 2026-12-01 with the metric-compatible substitutes alone (Carlito for Calibri, nothing for
 * Aptos): nine probes outside tolerance, titles 0.69 to 1.93pt wider than Office's and data
 * labels 0.36 to 0.71pt, every box still on Office's own centre - a font difference and
 * nothing else.  With Office's faces (Calibri 6.23, Aptos 2.01; Linux, 2026-12-01) the gate
 * found one more: a text style's ascent was Java's, from the font's {@code hhea} table, where
 * Office's is from {@code OS/2} ({@link org.docx4j.fonts.VerticalMetrics}).  In Calibri the
 * two differ by 0.2 em, which put nearly every Calibri probe's text 1.7 to 2.9pt off;
 * Carlito's agree, so the substitute hid it.</p>
 */
public class ChartRenderGateTest {

	static final String DIR = "charts/render/";

	/** The probes drawn but not yet within tolerance, and why (CR-037 §11); R1's pptx as name.pptx */
	static final Map<String, String> OPEN = new LinkedHashMap<>();
	/**
	 * How far each probe of {@link #OPEN} may be off before the gate fails, so that an approximation
	 * named open can't drift unseen: its farthest measured element, in points, and how many of its
	 * elements may miss (today's, with a margin on the first)
	 */
	static final Map<String, double[]> CEILING = new LinkedHashMap<>();

	private static void open(String probe, String why, double worst, int misses) {
		OPEN.put(probe, why);
		CEILING.put(probe, new double[] { worst, misses });
	}

	static {
		for (String p : new String[] { "r11-default-h72", "r11-eight-h72" }) {
			open(p, "a plot 1pt high: the inside is Office's (nothing), but Word's PDF has each column, nothing high, as a 0.24pt sliver"
					+ " at the inside's top, and its gridline; ours draws none", 0.5, p.equals("r11-default-h72") ? 13 : 25);
		}
		open("r2-max-set", "a maximum set, the labels hanging from a zero line near the bottom: the inside 0.55pt shorter", 1, 19);
		// (r1-scatter.pptx within tolerance in Office's own Calibri, 2026-12-01)
		for (String p : new String[] { "r1-scatter", "r14-scatter-lines", "r14-scatter-smooth", "r14-sweep-scatter",
				"r15-axis-titles-scatter", "r15-labels-scatter", "r15-labels-scatter-t" }) {
			open(p, "the title \"Y-Values\": Excel kerns its \"Va\" but not its \"Y-\" in Calibri (in Aptos Narrow, p1-scatter, both),"
					+ " though Calibri's own tables have the pair as Carlito's do: the box 0.4pt narrower than Office's", 1, 1);
		}
		for (String p : new String[] { "r1-pie.pptx", "r1-doughnut.pptx" }) {
			open(p, "the title \"Sales\" in PowerPoint's chart: the box 0.78pt wider than PowerPoint's in Office's own Calibri, on its"
					+ " centre (within tolerance in Carlito); Calibri's advances are Carlito's and neither its kern table nor its GPOS"
					+ " has a pair in the word. Cause not found (2026-12-01)", 0.5, 1);
		}
		List<String> bestFit = new ArrayList<>(java.util.Arrays.asList("r6-pie-bestFit", "r15-labels-pie-everything", "r15-labels-pie-percent",
				"r15-labels-pie-twelve-bestFit", "p6-pie-data-labels"));
		// (at 105 degrees the approximation is within tolerance)
		for (int a = 0; a < 360; a += 15) if (a != 105) bestFit.add("r16-bestFit-a" + a);
		for (String share : new String[] { "3", "6", "15", "25", "40", "15-long" }) bestFit.add("r16-bestFit-share-" + share);
		// R17: best fit inside, one thing changed at a time
		for (String a : new String[] { "90", "0" }) {
			for (int share = 2; share <= 50; share += 2) bestFit.add("r17-share-" + share + "-a" + a);
			for (String t : new String[] { "1", "100", "1000", "10000", "pct", "words" }) bestFit.add("r17-text-" + t + "-a" + a);
			for (String z : new String[] { "6", "12", "18" }) bestFit.add("r17-size-" + z + "-a" + a);
		}
		for (int a = 0; a < 360; a += 30) bestFit.add("r17-wide-a" + a);
		bestFit.addAll(java.util.Arrays.asList("r17-sweep-height", "r17-adjacent", "r17-exploded"));
		// the pies of several labels are further off: R15's twelve, five of them spread apart by Excel; "3rd Qtr, 1.4, 10%",
		// which Excel keeps inside on two lines and docx4j puts outside (r15-labels-pie-everything); a label of two
		// words Excel wraps inside, docx4j keeps on one line (r17-text-words-a0)
		Map<String, double[]> bestFitCeiling = new java.util.HashMap<>();
		bestFitCeiling.put("r6-pie-bestFit", new double[] { 5, 8 });
		bestFitCeiling.put("p6-pie-data-labels", new double[] { 4.5, 4 });
		bestFitCeiling.put("r15-labels-pie-percent", new double[] { 4.5, 8 });
		bestFitCeiling.put("r15-labels-pie-everything", new double[] { 39, 11 });
		bestFitCeiling.put("r15-labels-pie-twelve-bestFit", new double[] { 47, 26 });
		bestFitCeiling.put("r17-text-words-a0", new double[] { 11, 4 });
		for (String p : bestFit) {
			double[] c = bestFitCeiling.getOrDefault(p, new double[] { 2.5, 3 });
			open(p, "a pie's labels at best fit: in or out decided as Excel does (57 of R6, R15 and R16's 58: Excel keeps"
					+ " r15-labels-pie-everything's \"3rd Qtr, 1.4, 10%\" inside on two lines, docx4j puts it outside; R17's too), but Excel's place"
					+ " inside not found: its boxes on whole pixels at 96 dpi from the chart's corner, edge by edge (Word's PDF the same), the"
					+ " farthest corner 0 to 2.9pt inside the arc by the angle (more at the axes, at the top and right) and the slice's width"
					+ " (more on wider ones), not by the radius (R17's height sweep); docx4j's corner 1.2pt inside is a median 1.0pt off."
					+ " Outside, crowded labels are spread apart with leader lines (R15's twelve), which docx4j doesn't do", c[0], (int) c[1]);
		}
		Map<String, double[]> factorCeiling = new java.util.HashMap<>();
		factorCeiling.put("r15-title-factor", new double[] { 4.5, 1 });
		factorCeiling.put("r15-legend-factor", new double[] { 9, 7 });
		factorCeiling.put("r15-plot-inner-factor", new double[] { 93.5, 63 });
		for (String p : new String[] { "r15-title-factor", "r15-legend-factor", "r15-plot-inner-factor" }) {
			open(p, "the title, legend or plot area placed in factor mode: Excel's offsets are not the spec's shares of the chart from"
					+ " Office's own place (0.10 is 39.1pt, not 43.2, for the title); edge mode, which Excel writes, is drawn exactly",
					factorCeiling.get(p)[0], (int) factorCeiling.get(p)[1]);
		}
		open("r15-labels-linked-format", "numbers linked to their source: Excel formats them as the cells (General), Word as the chart's"
				+ " cache (#,##0.00); the probe's cache and cells disagree on purpose, and docx4j draws the cache's, as Word does (a chart"
				+ " in an xlsx would be right with the cells, which docx4j-chart-render doesn't read)", 16, 9);
		for (String p : new String[] { "r14-markers-symbols", "r14-markers-sizes" }) {
			open(p, "Word's PDF puts markers on its 0.24pt grid, flooring a circle's or square's box and rounding a diamond's: up to"
					+ " 0.48pt from the marker at its size on its point (PowerPoint's PDF has them at their size, P4)", 1,
					p.equals("r14-markers-symbols") ? 38 : 2);
		}
	}

	static {
		// Office shows number format 14 (m/d/yyyy) in the machine's short date: the VM's is d/mm/yyyy
		Docx4jProperties.setProperty("docx4j.chart.render.shortDate", "d/mm/yyyy");
	}

	/**
	 * The faces Office drew the oracle in, as the dumps name them (Calibri in 8,003 of their font
	 * entries, Aptos Narrow in 280, Aptos in 198).  docx4j ships none of them: they are Microsoft's,
	 * registered for this JVM from -Dcharts.fonts by the static initialiser above.
	 */
	static final String[] ORACLE_FACES = { "Calibri", "Aptos", "Aptos Narrow" };

	/**
	 * The faces this machine has whose names look like the oracle's, so that a face supplied under a
	 * name {@link #ORACLE_FACES} doesn't match says so itself rather than skipping the gate in silence
	 */
	static List<String> facesLikeTheOracles() {
		List<String> like = new ArrayList<>();
		for (org.docx4j.fonts.PhysicalFont pf : org.docx4j.fonts.PhysicalFonts.getPhysicalFonts().values()) {
			if (pf.getName() == null) continue;
			String n = pf.getName().toLowerCase(java.util.Locale.ROOT);
			if (n.contains("aptos") || n.contains("calibri")) like.add(pf.getName());
		}
		java.util.Collections.sort(like);
		return like;
	}

	/** Those of {@link #ORACLE_FACES} this machine hasn't, in the oracle's own names */
	static List<String> missingOracleFaces() {
		// Discovery first, and here rather than wherever the first Mapper happens to be built: the
		// faces -Dcharts.fonts registered are in the map already, but the machine's own are not until
		// discoverPhysicalFonts has run, and it is a Mapper's static initialiser that calls it.  Asked
		// before that, every face reads as missing and the gate would skip on a machine that has them.
		new org.docx4j.fonts.IdentityPlusMapper();
		List<String> missing = new ArrayList<>();
		for (String face : ORACLE_FACES) {
			if (oracleFace(face) == null) missing.add(face);
		}
		return missing;
	}

	/**
	 * The face under the oracle's name for it, or null.  PhysicalFonts keys a face by its
	 * full name, so a copy whose name carries the style word ("Calibri Regular") is not
	 * under the bare family, and asking for the bare name alone would read as absent and
	 * skip the gate on a machine that has the faces.  Office's own copies are named exactly
	 * Calibri, Aptos and Aptos Narrow (the gate passes with them, Linux 2026-12-09), so this
	 * is the same " Regular" fallback FopConfigFamilyTripletTest.firstOf makes, against a
	 * differently named copy rather than against a measured case.
	 */
	private static org.docx4j.fonts.PhysicalFont oracleFace(String face) {
		org.docx4j.fonts.PhysicalFont pf = org.docx4j.fonts.PhysicalFonts.get(face);
		return pf != null ? pf : org.docx4j.fonts.PhysicalFonts.get(face + " Regular");
	}

	static String text(String path) throws IOException {
		try (InputStream is = ChartRenderGateTest.class.getClassLoader().getResourceAsStream(DIR + path)) {
			if (is == null) return null;
			return new String(is.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	static ChartRef chart(String probe) throws Exception {
		return chart(probe, ".xlsx");
	}

	/**
	 * A chart still refused (CR-037 section 4.6: secondary axes are left for later): R1's clustered
	 * column with a second value axis, made in memory
	 */
	static ChartRef refused() throws Exception {
		ChartRef c = chart("r1-column-clustered");
		org.docx4j.dml.chart.CTPlotArea plot = ((org.docx4j.openpackaging.parts.DrawingML.Chart) c.getChartPart()).getContents().getChart().getPlotArea();
		for (Object o : new ArrayList<>(plot.getValAxOrCatAxOrDateAx())) {
			if (!(o instanceof org.docx4j.dml.chart.CTValAx)) continue;
			org.docx4j.dml.chart.CTValAx second = org.docx4j.XmlUtils.deepCopy((org.docx4j.dml.chart.CTValAx) o, org.docx4j.jaxb.Context.jc);
			second.getAxId().setVal(4242);
			plot.getValAxOrCatAxOrDateAx().add(second);
			break;
		}
		return c;
	}

	static {
		// faces Office has and docx4j doesn't ship (Aptos, Calibri), which have the legacy kern tables Word kerns chart text
		// by (Aptos measured, round cr082-kernsrc), registered from a folder (never committed: Microsoft's fonts). The
		// registration is for the JVM: run with -Dtest=ChartRenderGateTest, so other test classes don't see the faces
		String dir = System.getProperty("charts.fonts");
		if (dir != null) {
			java.io.File[] ttfs = new java.io.File(dir).listFiles((d, n) -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".ttf"));
			if (ttfs == null) throw new IllegalArgumentException("-Dcharts.fonts: no folder " + dir);
			for (java.io.File f : ttfs) {
				org.docx4j.fonts.PhysicalFonts.addPhysicalFont(f.toURI());
			}
		}
	}

	/**
	 * The host's fonts as ChartImages draws a chart in them: kerned by a face's legacy kern table where its file has
	 * one (CR-082, Word's round cr082-kernsrc); -Dcharts.kernTables=false kerns by the font's GPOS, as before
	 */
	static ChartFonts fonts(org.docx4j.openpackaging.parts.Part host) {
		ChartFonts f = ChartFonts.of(host);
		return "false".equals(System.getProperty("charts.kernTables")) ? f : f.withFontKernTables();
	}

	static ChartRef chart(String probe, String ext) throws Exception {
		try (InputStream is = ChartRenderGateTest.class.getClassLoader().getResourceAsStream(DIR + "probes/" + probe + ext)) {
			return Charts.in(OpcPackage.load(is)).get(0);
		}
	}

	/** Each drawn probe's result, against Excel's layout and Word's PDF */
	static List<RenderGate.Result> run() throws Exception {
		ClassicChartRenderer renderer = new ClassicChartRenderer();
		List<RenderGate.Result> results = new ArrayList<>();
		String[] rows = text("probes.tsv").split("\r?\n");
		for (int i = 1; i < rows.length; i++) {
			String[] r = rows[i].split("\t", -1);
			// R10: the chart once Excel applied its gallery style (Excel's save of it)
			ChartRef ref = r[6].isEmpty() ? chart(r[0]) : chart(r[0] + "-styled");
			ChartModel m = ref.read();
			if (!renderer.check(m, ref.getHostTheme()).isDrawn()) continue;
			double w = Double.parseDouble(r[2]), h = Double.parseDouble(r[3]);
			Drawing d = renderer.layout(m, ref.getHostTheme(), fonts(ref.getHost()), w, h);
			String dump = text("excel-layout/" + r[0] + ".json"), trace = text("word-pdf/" + r[0] + ".json");
			// Excel's own charts (R14's copies of CR-036's) have no docx: their layout alone
			boolean xlsxOnly = "xlsx".equals(r[4]);
			if (dump == null || (trace == null && !xlsxOnly)) continue;
			results.add(RenderGate.compare(r[0], d, Json.object(Json.parse(dump)), trace == null ? null : Json.object(Json.parse(trace))));
			// R1's pptx: PowerPoint's chart (its template's: no title, larger text), its layout and PDF
			String pptDump = text("powerpoint-layout/" + r[0] + ".json"), pptTrace = text("powerpoint-pdf/" + r[0] + ".json");
			if (r[4].contains("pptx") && pptDump != null && pptTrace != null) {
				ChartRef p = chart(r[0], ".pptx");
				ChartModel pm = p.read();
				if (!renderer.check(pm, p.getHostTheme()).isDrawn()) continue;
				Drawing pd = renderer.layout(pm, p.getHostTheme(), fonts(p.getHost()), w, h);
				results.add(RenderGate.compare(r[0] + ".pptx", pd, Json.object(Json.parse(pptDump)), Json.object(Json.parse(pptTrace))));
			}
		}
		// Office's own charts (CR-036's P3, Word's Insert Chart, and P4, PowerPoint's): the drawing
		// against their PDFs (they have no layout dump)
		String[] office = text("office/office.tsv").split("\r?\n");
		for (int i = 1; i < office.length; i++) {
			String[] r = office[i].split("\t", -1);
			ChartRef ref;
			try (InputStream is = ChartRenderGateTest.class.getClassLoader().getResourceAsStream(DIR + "office/" + r[1])) {
				ref = Charts.in(OpcPackage.load(is)).get(0);
			}
			ChartModel m = ref.read();
			if (!renderer.check(m, ref.getHostTheme()).isDrawn()) continue;
			Drawing d = renderer.layout(m, ref.getHostTheme(), fonts(ref.getHost()), Double.parseDouble(r[2]), Double.parseDouble(r[3]));
			String trace = text("office/" + (r[1].endsWith(".pptx") ? "powerpoint-pdf/" : "word-pdf/") + r[0] + ".json");
			results.add(RenderGate.drawing(r[0], d, Json.object(Json.parse(trace))));
		}
		return results;
	}

	@Test
	public void gate() throws Exception {
		List<String> missing = missingOracleFaces();
		if (!missing.isEmpty()) {
			// said out loud: a gate that did not run must not read, in a build log, as one that passed
			System.out.println("CR-037 gate NOT RUN: this machine hasn't " + String.join(", ", missing)
					+ " - the faces Office drew the oracle in.  Supply them with -Dcharts.fonts=<folder of .ttf>"
					+ " (Microsoft's fonts, which docx4j doesn't ship).  Without them each string is measured in"
					+ " a substitute's metrics, and the gate reports the difference against the renderer: on"
					+ " macOS 2026-12-01, nine probes with titles up to 1.93pt wider than Office's.");
			// a face supplied but registered under another name is the one way this skips wrongly
			String dir = System.getProperty("charts.fonts");
			if (dir != null) {
				System.out.println("  -Dcharts.fonts=" + dir + " was given; faces registered from it, or found on"
						+ " this machine, whose names look like the oracle's: " + facesLikeTheOracles()
						+ ".  A face there under a name ORACLE_FACES doesn't hold is this skip's only wrong cause.");
			}
		}
		Assume.assumeTrue("the oracle's faces are not on this machine: " + String.join(", ", missing)
				+ " (see -Dcharts.fonts)", missing.isEmpty());
		List<RenderGate.Result> results = run();
		int checked = 0, within = 0, passing = 0;
		List<String> failed = new ArrayList<>();
		for (RenderGate.Result r : results) {
			System.out.println(r);
			checked += r.checked;
			within += r.within;
			if (r.passes()) passing++;
			if (!OPEN.containsKey(r.probe) && !r.passes()) failed.add(r.toString());
			if (OPEN.containsKey(r.probe) && r.passes()) failed.add(r.probe + " passes now: take it off OPEN");
			double[] c = CEILING.get(r.probe);
			if (c != null && !r.passes() && (r.worst > c[0] || r.misses.size() > c[1])) {
				failed.add(String.format("%s is further off than its ceiling (worst %.2fpt, %d misses; ceiling %.2fpt, %d): %s", r.probe, r.worst,
						r.misses.size(), c[0], (int) c[1], r));
			}
		}
		System.out.println(String.format("CR-037 gate: %d probes drawn, %d within tolerance in every element; elements %d/%d (%.1f%%)",
				results.size(), passing, within, checked, checked == 0 ? 0 : 100.0 * within / checked));
		assertTrue(String.join("\n", failed), failed.isEmpty());
	}

	public static void main(String[] args) throws Exception {
		new ChartRenderGateTest().gate();
	}
}
