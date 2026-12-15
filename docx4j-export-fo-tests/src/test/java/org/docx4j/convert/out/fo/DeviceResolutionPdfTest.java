/*
 * Copyright 2026, Plutext Pty Ltd.
 *
 * This file is part of docx4j.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.geom.Point2D;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.docx4j.Docx4J;
import org.docx4j.convert.out.DeviceResolution;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.RendererHints;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.After;
import org.junit.Assume;
import org.junit.Test;

/**
 * What follows the resolution of the device Word draws on, and what does not: the round dpiaudit (da01 to da05,
 * {@code docx4j-layout-fidelity/tools/word_dpi_audit_probes.py}, 2026-12-14), the same five documents on the 300 dpi
 * FX DocuPrint C2255, on the 600 dpi Microsoft Print to PDF and on Word for Mac.  {@link DeviceResolution} has the
 * findings; the constants here are Word's numbers on the two printers, in points from the page's top.
 *
 * <p><b>The layout does not follow the printer.</b>  Word's lines, in ten sizes and two faces, are within a dot of
 * where the exact line heights put them on both printers ({@link #lineHeightsAreNotRounded}); so are a table's rows
 * under cell margins of 0 to 144 twips ({@link #cellMarginsDoNotFollowThePrinter}) and paragraphs under borders of
 * 1/4 to 3 pt ({@link #whatFollowsABorderIsPlacedByItsExactWidth}).  Each is checked with the setting at 300 and at
 * 600: it moves none of them.</p>
 *
 * <p><b>The painting does</b>, where the renderer paints on a grid ({@code paint-grid}, fop/CR-085): the size text
 * is drawn at and the ink of a border ({@link #drawnSizesAndBorderInkOnTheDevicesDots}).  The pitch of a dot leader
 * follows it too, on a renderer told the device's dot ({@link #dotLeadersOnTheDevicesDots}).</p>
 */
public class DeviceResolutionPdfTest {

	private static final String PAINT_GRID = FopCapabilities.Capability.PAINT_GRID.key();

	@After
	public void reset() {
		System.clearProperty(DeviceResolution.PROPERTY);
		// what the renderer on the classpath has, not nothing: the hints are read once a JVM
		RendererHints.set(FopCapabilities.get().getCapabilities());
	}

	private static byte[] pdf(String probe) throws Exception {
		return render(probe, false);
	}

	private static byte[] render(String probe, boolean fo) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(DeviceResolutionPdfTest.class
				.getClassLoader().getResource("device-resolution/" + probe + ".docx").toURI()));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setWmlPackage(pkg);
		if (fo) settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		return out.toByteArray();
	}

	/** A line: its page, baseline, text and the size it is drawn at */
	static final class Line {
		int page; double y; StringBuilder text = new StringBuilder(); double size;
	}

	static List<Line> lines(byte[] pdf) throws Exception {
		final List<Line> all = new ArrayList<Line>();
		try (PDDocument doc = Loader.loadPDF(pdf)) {
			for (int p = 1; p <= doc.getNumberOfPages(); p++) {
				final int page = p;
				final TreeMap<Double, Line> lines = new TreeMap<Double, Line>();
				PDFTextStripper stripper = new PDFTextStripper() {
					@Override
					protected void writeString(String text, List<TextPosition> positions) throws IOException {
						for (TextPosition tp : positions) {
							Double key = null;
							for (Double k : lines.keySet()) {
								if (Math.abs(k - tp.getYDirAdj()) < 0.05) key = k;
							}
							if (key == null) {
								key = Double.valueOf(tp.getYDirAdj());
								Line line = new Line();
								line.page = page; line.y = key; line.size = tp.getYScale();
								lines.put(key, line);
							}
							lines.get(key).text.append(tp.getUnicode());
						}
					}
				};
				stripper.setSortByPosition(true);
				stripper.setStartPage(p);
				stripper.setEndPage(p);
				stripper.getText(doc);
				all.addAll(lines.values());
			}
		}
		return all;
	}

	static Line starting(List<Line> lines, String words) {
		for (Line line : lines) if (line.text.toString().startsWith(words)) return line;
		return null;
	}

	/** Checks each labelled line's page and baseline against Word's on the two printers, at both settings. */
	private void placed(String probe, Object[][] word, double tolerance) throws Exception {
		StringBuilder wrong = new StringBuilder();
		for (String dpi : new String[] { "300", "600" }) {
			System.setProperty(DeviceResolution.PROPERTY, dpi);
			List<Line> lines = lines(pdf(probe));
			for (Object[] w : word) {
				Line line = starting(lines, (String) w[0]);
				if (line == null) { wrong.append(probe + " at " + dpi + ": no line \"" + w[0] + "\"\n"); continue; }
				for (int printer = 0; printer < 2; printer++) {
					double y = (Double) w[2 + printer];
					if (line.page != (Integer) w[1] || Math.abs(line.y - y) > tolerance) {
						wrong.append(String.format(java.util.Locale.ROOT, "%s at %s: \"%s\" on page %d at %.2f, Word (%s) page %d at %.2f\n",
								probe, dpi, w[0], line.page, line.y, printer == 0 ? "300 dpi" : "600 dpi", w[1], y));
					}
				}
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
	}

	private static Object[] at(String words, int page, double c2255, double printToPdf) {
		return new Object[] { words, page, c2255, printToPdf };
	}

	/** da04: each paragraph's first baseline and how many lines Word wraps it to on that page (the thirteenth runs
	 *  on to page 2); single spacing, no space between */
	private static final Object[][] LINE_HEIGHTS = {
		at("H Aptos 7 line", 1, 103.70, 103.58), at("H Aptos 8 line", 1, 130.37, 130.10),
		at("H Aptos 9 line", 1, 160.37, 160.34), at("H Aptos 10 line", 1, 194.21, 194.30),
		at("H Aptos 10.5 line", 1, 243.67, 243.50), at("H Aptos 11 line", 1, 295.30, 295.37),
		at("H Aptos 12 line", 1, 350.02, 349.97), at("H Aptos 13 line", 1, 424.20, 424.25),
		at("H Aptos 14 line", 1, 504.62, 504.43), at("H Aptos 15 line", 1, 591.05, 590.83),
		at("H Times New Roman 7 line", 1, 675.07, 674.86), at("H Times New Roman 8 line", 1, 700.06, 700.06),
		at("H Times New Roman 9 line", 1, 737.74, 737.74), at("H Times New Roman 10 line", 2, 102.02, 102.02),
		at("H Times New Roman 10.5 line", 2, 148.61, 148.46), at("H Times New Roman 11 line", 2, 209.35, 209.30),
		at("H Times New Roman 12 line", 2, 273.43, 273.53), at("H Times New Roman 13 line", 2, 343.30, 343.49),
		at("H Times New Roman 14 line", 2, 434.04, 434.09), at("H Times New Roman 15 line", 2, 531.53, 531.67),
	};

	private static final int[] WORDS_LINES = { 3, 3, 3, 4, 4, 4, 5, 5, 5, 5, 3, 4, 2, 4, 5, 5, 5, 6, 6, 6 };

	/**
	 * Word does not round a line's height to the device: fifty lines down the page its paragraphs are where the exact
	 * heights put them, to a dot, on the 300 dpi printer and on the 600 dpi one (heights rounded to the 300 dpi dot
	 * would be up to 1.0 pt away; rounded up or down, 5 to 6 pt).  Where this machine's faces wrap a paragraph
	 * to more or fewer lines than Word's, what follows it on the page is expected that many of its own lines lower or
	 * higher; page 2 is compared only where page 1 wrapped as Word's.
	 */
	@Test
	public void lineHeightsAreNotRounded() throws Exception {
		StringBuilder wrong = new StringBuilder();
		for (String dpi : new String[] { "300", "600" }) {
			System.setProperty(DeviceResolution.PROPERTY, dpi);
			List<Line> lines = lines(pdf("da04-line-heights"));
			int compared = 0;
			double correction = 0;
			boolean asWord = true;
			for (int i = 0; i < LINE_HEIGHTS.length; i++) {
				Object[] w = LINE_HEIGHTS[i];
				int page = (Integer) w[1];
				if (page == 2 && !asWord) break;
				Line line = starting(lines, (String) w[0]);
				if (line == null) { wrong.append("at " + dpi + ": no line " + w[0] + "\n"); continue; }
				if (line.page != page) break;
				compared++;
				for (int printer = 0; printer < 2; printer++) {
					double y = (Double) w[2 + printer] + correction;
					if (Math.abs(line.y - y) > 0.4) {
						wrong.append(String.format(java.util.Locale.ROOT, "at %s: %s at %.2f, Word (%s) %.2f%s\n", dpi, w[0], line.y,
								printer == 0 ? "300 dpi" : "600 dpi", (Double) w[2 + printer],
								correction == 0 ? "" : String.format(java.util.Locale.ROOT, " and %.2f for this machine's wrapping", correction)));
					}
				}
				// this paragraph's lines on its page here: up to the next paragraph's first, or the page's last
				int first = lines.indexOf(line), last = first;
				Line next = i + 1 < LINE_HEIGHTS.length ? starting(lines, (String) LINE_HEIGHTS[i + 1][0]) : null;
				while (last + 1 < lines.size() && lines.get(last + 1).page == line.page && lines.get(last + 1) != next) last++;
				int n = last - first + 1;
				if (n != WORDS_LINES[i]) {
					asWord = false;
					if (n > 1) correction += (n - WORDS_LINES[i]) * (lines.get(last).y - line.y) / (n - 1);
				}
			}
			assertTrue("at " + dpi + ": paragraphs compared: " + compared, compared >= 12);
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
	}

	/** da03: one-row tables with cell margins of 0 to 144 twips top and bottom, a paragraph after each */
	private static final Object[][] CELL_MARGINS = {
		at("C margin 0", 1, 108.74, 108.74), at("after 0", 1, 123.89, 123.86),
		at("C margin 15", 1, 139.73, 139.82), at("after 15", 1, 155.81, 155.66),
		at("C margin 45", 1, 173.09, 173.06), at("after 45", 1, 190.61, 190.46),
		at("C margin 57", 1, 208.63, 208.46), at("after 57", 1, 226.63, 226.46),
		at("C margin 85", 1, 246.07, 245.90), at("after 85", 1, 265.27, 265.37),
		at("C margin 100", 1, 285.46, 285.53), at("after 100", 1, 305.62, 305.69),
		at("C margin 113", 1, 326.50, 326.45), at("after 113", 1, 347.38, 347.21),
		at("C margin 144", 1, 369.72, 369.53), at("after 144", 1, 392.04, 391.97),
	};

	@Test
	public void cellMarginsDoNotFollowThePrinter() throws Exception {
		placed("da03-cell-margins", CELL_MARGINS, 0.35);
	}

	/** da01's paragraphs: a bottom border of w:sz 2 to 24, single and double, 12 pt after each */
	private static final Object[][] BORDERED = {
		at("P single sz 2", 1, 108.26, 108.26), at("P single sz 3", 1, 138.53, 138.50),
		at("P single sz 4", 1, 168.77, 168.86), at("P single sz 6", 1, 199.27, 199.22),
		at("P single sz 8", 1, 229.99, 229.94), at("P single sz 12", 1, 260.95, 260.90),
		at("P single sz 18", 1, 292.42, 292.49), at("P single sz 24", 1, 324.82, 324.65),
		at("P double sz 4", 1, 357.70, 357.65), at("P double sz 12", 1, 389.16, 389.09),
	};

	/** The ink of a border is cut to the device's dots; what follows it is placed by its exact width on both. */
	@Test
	public void whatFollowsABorderIsPlacedByItsExactWidth() throws Exception {
		placed("da01-borders", BORDERED, 0.35);
	}

	/** da05, Word's drawn size of each stated size: on the 300 dpi printer, on the 600 dpi one */
	private static final double[][] SIZES = {
		{ 7, 6.96, 6.96 }, { 8, 7.92, 8.04 }, { 9, 9.12, 9.00 }, { 10, 10.08, 9.96 }, { 10.5, 10.56, 10.56 },
		{ 11, 11.04, 11.04 }, { 11.5, 11.52, 11.52 }, { 12, 12.00, 12.00 }, { 14, 13.92, 14.04 }, { 16, 16.08, 15.96 },
	};

	/** da01, Word's ink of the paragraphs' single bottom borders, w:sz 2, 4, 6, 8, 12, 18, 24: 300 dpi, 600 dpi.
	 *  (w:sz 3 is left out: Word inks it as its quarter-point line, 0.24, on both printers, which is not the grid's
	 *  doing; and the double borders, whose lines the renderer does not cut one by one at 600 dpi: 1.48 for 1.44.) */
	private static final double[][] INK = {
		{ 2, 0.24, 0.24 }, { 4, 0.48, 0.48 }, { 6, 0.72, 0.72 }, { 8, 0.96, 0.96 }, { 12, 1.44, 1.44 },
		{ 18, 2.16, 2.16 }, { 24, 2.88, 3.00 },
	};

	private static String size(double pt) {
		return pt == Math.rint(pt) ? String.valueOf((int) pt) : String.valueOf(pt);
	}

	/**
	 * With the device named, on a renderer which paints on a grid: text is drawn at its size to the nearest dot and a
	 * border inked in whole dots, Word's numbers on each printer.  Skipped on a renderer without the paint grid (the
	 * released 2.12-docx4j.3 before 17.3.9, Apache FOP).
	 */
	@Test
	public void drawnSizesAndBorderInkOnTheDevicesDots() throws Exception {
		Assume.assumeTrue("the renderer paints on a grid (fop/CR-085)", FopCapabilities.has(FopCapabilities.Capability.PAINT_GRID));
		RendererHints.set(FopCapabilities.get().getCapabilities());   // whatever a test before this one left
		StringBuilder wrong = new StringBuilder();
		for (int printer = 0; printer < 2; printer++) {
			String dpi = printer == 0 ? "300" : "600";
			System.setProperty(DeviceResolution.PROPERTY, dpi);
			List<Line> lines = lines(pdf("da05-font-sizes"));
			for (String face : new String[] { "Aptos", "Times New Roman", "Calibri" }) {
				for (double[] s : SIZES) {
					Line line = starting(lines, "S " + face + " " + size(s[0]));
					if (line == null) { wrong.append("no line S " + face + " " + size(s[0]) + "\n"); continue; }
					if (Math.abs(line.size - s[1 + printer]) > 0.006) {
						wrong.append(String.format(java.util.Locale.ROOT, "at %s dpi %s %s is drawn at %.3f, Word %.2f\n",
								dpi, face, size(s[0]), line.size, s[1 + printer]));
					}
				}
			}
			byte[] borders = pdf("da01-borders");
			List<Line> text = lines(borders);
			List<double[]> rules = rules(borders);
			for (double[] ink : INK) {
				Line label = starting(text, "P single sz " + (int) ink[0]);
				double[] rule = null;   // the first rule below the paragraph's baseline
				for (double[] r : rules) {
					if (label != null && r[0] > label.y && (rule == null || r[0] < rule[0])) rule = r;
				}
				if (rule == null) { wrong.append("at " + dpi + " dpi no rule under P single sz " + (int) ink[0] + "\n"); continue; }
				if (Math.abs(rule[1] - ink[1 + printer]) > 0.012) {
					wrong.append(String.format(java.util.Locale.ROOT, "at %s dpi the border of w:sz %d is inked %.3f, Word %.2f\n",
							dpi, (int) ink[0], rule[1], ink[1 + printer]));
				}
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
	}

	/**
	 * The FO: under the Windows target the page masters ask for the paint grid only where the device is named, in its
	 * dots; under the Mac target always, in Word for Mac's own 300 dpi whatever the property says.
	 */
	@Test
	public void thePaintGridIsTheDevicesWhereItIsNamed() throws Exception {
		RendererHints.set(Arrays.asList(PAINT_GRID));
		String unset = new String(render("da05-font-sizes", true), "UTF-8");
		assertFalse("unset, the Windows target: no grid", unset.contains("paint-grid"));
		System.setProperty(DeviceResolution.PROPERTY, "300");
		RendererHints.set(Arrays.asList(PAINT_GRID));
		assertTrue(new String(render("da05-font-sizes", true), "UTF-8").contains("docx4j:paint-grid=\"0.24pt\""));
		System.setProperty(DeviceResolution.PROPERTY, "600");
		RendererHints.set(Arrays.asList(PAINT_GRID));
		assertTrue(new String(render("da05-font-sizes", true), "UTF-8").contains("docx4j:paint-grid=\"0.12pt\""));
		// the Mac target: 300, whatever the property says
		RendererHints.set(Arrays.asList(PAINT_GRID));
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(DeviceResolutionPdfTest.class
				.getClassLoader().getResource("device-resolution/da05-font-sizes.docx").toURI()));
		FOSettings mac = Docx4J.createFOSettings();
		mac.setWmlPackage(pkg);
		mac.setTarget("mac");
		mac.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(mac, out, Docx4J.FLAG_NONE);
		assertTrue(out.toString("UTF-8").contains("docx4j:paint-grid=\"0.24pt\""));
	}

	/** da02, Word's pitch of the dots of a right tab's leader: { face, size, 300 dpi, 600 dpi, Word for Mac } */
	static final Object[][] LEADERS = {
		{ "Aptos", 10, 2.880, 2.880, 2.857 }, { "Aptos", 11, 3.120, 3.120, 3.142 }, { "Aptos", 12, 3.360, 3.480, 3.427 },
		{ "Times New Roman", 11, 2.880, 2.760, 2.750 }, { "Times New Roman", 12, 3.120, 3.000, 3.000 },
	};

	/**
	 * A dot leader's pitch is the dot's advance at the size it is drawn at, to the nearest dot of the device (a half
	 * up): Times New Roman 11, drawn at 11.04, 2.76 pt, is 2.88 at 300 dpi (11.5 dots, so 12) and 2.76 at 600; Word for
	 * Mac steps the advance at the stated size on no grid (2.750).  The step is the renderer's, told the device's dot
	 * by {@code docx4j:leader-grid} ({@link LeaderGrid}; fork fop/CR-089): skipped on a renderer without it, which
	 * steps the stated size's advance on a 1/300 inch grid (2.64 for Times New Roman 11).
	 */
	@Test
	public void dotLeadersOnTheDevicesDots() throws Exception {
		Assume.assumeTrue("the renderer steps leaders on the device's dots (fop/CR-089)",
				FopCapabilities.has(FopCapabilities.Capability.LEADER_GRID));
		RendererHints.set(FopCapabilities.get().getCapabilities());
		StringBuilder wrong = new StringBuilder();
		for (int printer = 0; printer < 2; printer++) {
			System.setProperty(DeviceResolution.PROPERTY, printer == 0 ? "300" : "600");
			byte[] leaders = pdf("da02-leaders");
			Map<String, Double> pitches = dotPitches(leaders);
			// Aptos's rows only where Aptos, or its metric clone, is what was drawn (a substitute's full stop is
			// another width); Times New Roman's clones have its advances
			boolean aptos = false;
			try (PDDocument doc = Loader.loadPDF(leaders)) {
				for (COSName name : doc.getPage(0).getResources().getFontNames()) {
					String font = doc.getPage(0).getResources().getFont(name).getName();
					aptos |= font != null && (font.contains("Aptos") || font.contains("Akasia"));
				}
			}
			for (Object[] w : LEADERS) {
				if (!aptos && "Aptos".equals(w[0])) continue;
				Double pitch = pitches.get(("Entry 1 " + w[0] + " " + w[1] + "7").replace(" ", ""));  // its page number, 7
				double word = (Double) w[2 + printer];
				if (pitch == null || Math.abs(pitch - word) > 0.012) {
					wrong.append(String.format(java.util.Locale.ROOT, "at %s dpi %s %s: pitch %s, Word %.3f\n",
							printer == 0 ? "300" : "600", w[0], w[1], pitch, word));
				}
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
	}

	/** The FO: the leader grid is the device's dot under the Windows target, set or not, and none under the Mac's;
	 *  nothing on a renderer which does not read it. */
	@Test
	public void theLeaderGridOnTheRoot() throws Exception {
		String key = FopCapabilities.Capability.LEADER_GRID.key();
		RendererHints.set(Collections.<String>emptySet());
		assertFalse(new String(render("da02-leaders", true), "UTF-8").contains("leader-grid"));
		RendererHints.set(Arrays.asList(key));
		assertTrue(new String(render("da02-leaders", true), "UTF-8").contains("docx4j:leader-grid=\"0.24pt\""));
		System.setProperty(DeviceResolution.PROPERTY, "600");
		RendererHints.set(Arrays.asList(key));
		assertTrue(new String(render("da02-leaders", true), "UTF-8").contains("docx4j:leader-grid=\"0.12pt\""));
		RendererHints.set(Arrays.asList(key));
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(DeviceResolutionPdfTest.class
				.getClassLoader().getResource("device-resolution/da02-leaders.docx").toURI()));
		FOSettings mac = Docx4J.createFOSettings();
		mac.setWmlPackage(pkg);
		mac.setTarget("mac");
		mac.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(mac, out, Docx4J.FLAG_NONE);
		assertTrue(out.toString("UTF-8").contains("docx4j:leader-grid=\"none\""));
	}

	/** The median step between the full stops of each line: the line's other text, spaces out, to the pitch */
	private static Map<String, Double> dotPitches(byte[] pdf) throws Exception {
		final Map<String, List<Double>> dots = new LinkedHashMap<String, List<Double>>();
		final TreeMap<Double, StringBuilder> text = new TreeMap<Double, StringBuilder>();
		final TreeMap<Double, List<Double>> xs = new TreeMap<Double, List<Double>>();
		try (PDDocument doc = Loader.loadPDF(pdf)) {
			PDFTextStripper stripper = new PDFTextStripper() {
				@Override
				protected void writeString(String s, List<TextPosition> positions) throws IOException {
					for (TextPosition tp : positions) {
						Double key = null;
						for (Double k : text.keySet()) if (Math.abs(k - tp.getYDirAdj()) < 0.05) key = k;
						if (key == null) {
							key = Double.valueOf(tp.getYDirAdj());
							text.put(key, new StringBuilder());
							xs.put(key, new ArrayList<Double>());
						}
						if (".".equals(tp.getUnicode())) xs.get(key).add(Double.valueOf(tp.getXDirAdj()));
						else text.get(key).append(tp.getUnicode());
					}
				}
			};
			stripper.setSortByPosition(true);
			stripper.setStartPage(1);
			stripper.setEndPage(1);
			stripper.getText(doc);
		}
		Map<String, Double> out = new LinkedHashMap<String, Double>();
		for (Double y : text.keySet()) {
			List<Double> x = xs.get(y);
			if (x.size() < 3) continue;
			Collections.sort(x);
			List<Double> steps = new ArrayList<Double>();
			for (int i = 0; i + 1 < x.size(); i++) steps.add(x.get(i + 1) - x.get(i));
			Collections.sort(steps);
			String line = text.get(y).toString();
			out.put(line.replaceAll("\\s", ""), steps.get(steps.size() / 2));
		}
		return out;
	}

	/** Page 1's horizontal rules more than 100 pt wide, filled or stroked: { top from the page's top, thickness } */
	private static List<double[]> rules(byte[] pdf) throws Exception {
		return rules(pdf, 100);
	}

	/** Page 1's horizontal rules wider than {@code minWidth}, filled or stroked: { top from the page's top,
	 *  thickness } */
	static List<double[]> rules(byte[] pdf, final double minWidth) throws Exception {
		final List<double[]> rules = new ArrayList<double[]>();
		try (PDDocument doc = Loader.loadPDF(pdf)) {
			final PDPage page = doc.getPage(0);
			final double height = page.getMediaBox().getHeight();
			PDFGraphicsStreamEngine engine = new PDFGraphicsStreamEngine(page) {
				private final List<Point2D> path = new ArrayList<Point2D>();
				private Point2D current = new Point2D.Double();

				private void add(Point2D p) {
					path.add(p);
					current = p;
				}

				@Override
				public void appendRectangle(Point2D p0, Point2D p1, Point2D p2, Point2D p3) {
					add(p0); add(p1); add(p2); add(p3);
				}

				@Override
				public void moveTo(float x, float y) {
					add(new Point2D.Float(x, y));
				}

				@Override
				public void lineTo(float x, float y) {
					add(new Point2D.Float(x, y));
				}

				@Override
				public void curveTo(float x1, float y1, float x2, float y2, float x3, float y3) {
					add(new Point2D.Float(x3, y3));
				}

				@Override
				public Point2D getCurrentPoint() {
					return current;
				}

				@Override
				public void closePath() {
				}

				@Override
				public void endPath() {
					path.clear();
				}

				private double[] box() {
					double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y0 = Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
					for (Point2D p : path) {
						x0 = Math.min(x0, p.getX()); x1 = Math.max(x1, p.getX());
						y0 = Math.min(y0, p.getY()); y1 = Math.max(y1, p.getY());
					}
					return new double[] { x0, y0, x1, y1 };
				}

				@Override
				public void strokePath() {
					if (!path.isEmpty()) {
						double[] b = box();
						double width = getGraphicsState().getLineWidth()
								* Math.abs(getGraphicsState().getCurrentTransformationMatrix().getScalingFactorY());
						if (b[2] - b[0] > minWidth && b[3] - b[1] < 0.01) rules.add(new double[] { height - b[3] - width / 2, width });
					}
					path.clear();
				}

				@Override
				public void fillPath(int windingRule) {
					if (!path.isEmpty()) {
						double[] b = box();
						if (b[2] - b[0] > minWidth && b[3] - b[1] > 0 && b[3] - b[1] < 5) rules.add(new double[] { height - b[3], b[3] - b[1] });
					}
					path.clear();
				}

				@Override
				public void fillAndStrokePath(int windingRule) {
					fillPath(windingRule);
				}

				@Override
				public void clip(int windingRule) {
				}

				@Override
				public void shadingFill(COSName shadingName) {
				}

				@Override
				public void drawImage(PDImage pdImage) {
				}
			};
			engine.processPage(page);
		}
		return rules;
	}

	@Test
	public void theProbesAreFive() {
		assertEquals(20, LINE_HEIGHTS.length);
		assertEquals(5, LEADERS.length);
	}
}
