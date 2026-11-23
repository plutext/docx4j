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
package org.docx4j.chart.render.smartart.layout;

import static org.junit.Assume.assumeTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.XmlUtils;
import org.docx4j.dml.CTRegularTextRun;
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.CTTransform2D;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.dml.diagram2008.CTGroupShape;
import org.docx4j.dml.diagram2008.CTShape;
import org.junit.Test;

/**
 * CR-082 phase 4 spike: the ported engine against Word's caches, shape by shape in EMU (exact,
 * within 0.01 pt or 1 pt, off; +extra when every cached shape is matched but the engine draws more;
 * shapes when a cached one is unmatched; empty; declined). Runs only
 * with -Dsmartart.gallery=&lt;a folder of pptx files, one diagram each&gt; (the gallery isn't
 * committed); writes the report to -Dsmartart.report (default target/smartart-spike.tsv).
 */
public class SmartArtLayoutSpikeTest {

	static final class Cached {
		String preset;
		long x, y, w, h;
		double rot;
		String text;
		/** dsp:txXfrm, or null */
		long[] tx;
		/** the first run's sz (points), or null */
		Double sz;
		/** a custGeom's first path, its points in EMU from the box's top left, or null */
		List<long[]> path;
	}

	private static List<long[]> path(CTShape sp) {
		org.docx4j.dml.CTCustomGeometry2D g = sp.getSpPr().getCustGeom();
		if (g == null || g.getPathLst() == null || g.getPathLst().getPath().isEmpty()) {
			return null;
		}
		List<long[]> out = new ArrayList<>();
		for (Object o : g.getPathLst().getPath().get(0).getCloseOrMoveToOrLnTo()) {
			org.docx4j.dml.CTAdjPoint2D pt = o instanceof org.docx4j.dml.CTPath2DMoveTo ? ((org.docx4j.dml.CTPath2DMoveTo) o).getPt()
					: o instanceof org.docx4j.dml.CTPath2DLineTo ? ((org.docx4j.dml.CTPath2DLineTo) o).getPt() : null;
			if (pt != null) {
				out.add(new long[] { Long.parseLong(pt.getX()), Long.parseLong(pt.getY()) });
			}
		}
		return out;
	}

	static String entry(ZipFile z, String name) throws IOException {
		ZipEntry e = z.getEntry(name);
		if (e == null) {
			return null;
		}
		return new String(z.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
	}

	static Object unmarshal(String xml) throws Exception {
		return XmlUtils.unwrap(XmlUtils.unmarshal(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))));
	}

	static List<Cached> cache(CTDrawing drawing) {
		List<Cached> out = new ArrayList<>();
		collect(drawing.getSpTree(), out);
		return out;
	}

	private static void collect(CTGroupShape g, List<Cached> out) {
		for (Object o : g.getSpOrGrpSp()) {
			Object v = o instanceof JAXBElement ? ((JAXBElement<?>) o).getValue() : o;
			if (v instanceof CTGroupShape) {
				collect((CTGroupShape) v, out);
			} else if (v instanceof CTShape) {
				CTShape sp = (CTShape) v;
				CTTransform2D xf = sp.getSpPr().getXfrm();
				if (xf == null) {
					continue;
				}
				Cached c = new Cached();
				c.preset = sp.getSpPr().getPrstGeom() != null ? sp.getSpPr().getPrstGeom().getPrst().value() : "custGeom";
				c.x = xf.getOff().getX();
				c.y = xf.getOff().getY();
				c.w = xf.getExt().getCx();
				c.h = xf.getExt().getCy();
				c.rot = xf.getRot() / 60000.0;
				c.path = path(sp);
				CTTransform2D t = sp.getTxXfrm();
				if (t != null && t.getOff() != null && t.getExt() != null) {
					c.tx = new long[] { t.getOff().getX(), t.getOff().getY(), t.getExt().getCx(), t.getExt().getCy() };
				}
				StringBuilder sb = new StringBuilder();
				if (sp.getTxBody() != null) {
					for (CTTextParagraph p : sp.getTxBody().getP()) {
						for (Object r : p.getEGTextRun()) {
							Object rv = r instanceof JAXBElement ? ((JAXBElement<?>) r).getValue() : r;
							if (rv instanceof CTRegularTextRun && ((CTRegularTextRun) rv).getT() != null) {
								CTRegularTextRun run = (CTRegularTextRun) rv;
								if (c.sz == null && run.getRPr() != null && run.getRPr().getSz() != null && !run.getT().trim().isEmpty()) {
									c.sz = run.getRPr().getSz() / 100.0;
								}
								sb.append(((CTRegularTextRun) rv).getT());
							}
						}
					}
				}
				c.text = sb.toString().replaceAll("\\s+", "");
				out.add(c);
			}
		}
	}

	/** Word's EMU from the engine's points: truncated. */
	static long emu(double pt) {
		return (long) (pt * 12700);
	}

	private static final Pattern FRAME = Pattern
			.compile("<p:graphicFrame>.*?<a:ext cx=\"(\\d+)\" cy=\"(\\d+)\"/>", Pattern.DOTALL);

	/** A data model's node or assistant point (a point with no type is a node). */
	private static final Pattern NODE_POINT = Pattern.compile("<dgm:pt modelId=\"[^\"]*\"(?: type=\"(?:node|asst)\"|(?! type=))[\\s/>]");

	/** -Dsmartart.notext: geometry alone, as the spike ran. */
	private static final boolean NO_TEXT = Boolean.getBoolean("smartart.notext");

	@Test
	public void gallery() throws Exception {
		String dir = System.getProperty("smartart.gallery");
		assumeTrue("set -Dsmartart.gallery to run the spike", dir != null);
		String report = System.getProperty("smartart.report", "target/smartart-spike.tsv");
		boolean trace = Boolean.getBoolean("smartart.trace");
		if (trace) {
			// the lin fits and the text fits, logged at debug (the test module reads logback's first)
			SmartArtLayoutSpikeTest.class.getModule().addReads(org.slf4j.LoggerFactory.getILoggerFactory().getClass().getModule());
			((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(AlgLinear.class))
					.setLevel(ch.qos.logback.classic.Level.DEBUG);
			((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(TextFit.class))
					.setLevel(ch.qos.logback.classic.Level.DEBUG);
		}
		File[] files = new File(dir).listFiles((d, n) -> n.endsWith(".pptx"));
		Arrays.sort(files);
		int exact = 0, total = 0;
		try (PrintWriter out = new PrintWriter(report, "UTF-8")) {
			out.println("file\tlayout\tstatus\tcached\tproduced\tmatched\tmaxEmu\tdetail\ttxChecked\ttxExact\ttxMaxEmu\ttxDetail"
					+ "\tszChecked\tszExact\tszDetail\tszCustom\tszCustomExact");
			for (File f : files) {
				try (ZipFile z = new ZipFile(f)) {
					String data = entry(z, "ppt/diagrams/data1.xml");
					String layout = entry(z, "ppt/diagrams/layout1.xml");
					String drawing = entry(z, "ppt/diagrams/drawing1.xml");
					String slide = entry(z, "ppt/slides/slide1.xml");
					if (data == null || layout == null || drawing == null || slide == null) {
						continue;
					}
					Matcher m = FRAME.matcher(slide);
					if (!m.find()) {
						continue;
					}
					double wPt = Long.parseLong(m.group(1)) / 12700.0;
					double hPt = Long.parseLong(m.group(2)) / 12700.0;
					CTDiagramDefinition def = (CTDiagramDefinition) unmarshal(layout);
					String themeXml = entry(z, "ppt/theme/theme1.xml");
					org.docx4j.dml.Theme theme = themeXml == null ? null : (org.docx4j.dml.Theme) unmarshal(themeXml);
					SmartArtLayout.TextMeasure measure = org.docx4j.chart.render.api.DiagramTextMeasures
							.of(org.docx4j.model.chart.ChartFonts.of(theme, null), org.docx4j.model.color.ThemeColors.of(theme));
					List<Cached> cached = cache((CTDrawing) unmarshal(drawing));
					String id = def.getUniqueId() == null ? "" : def.getUniqueId().replaceAll(".*/", "");
					total++;
					if (trace) {
						System.err.println("FILE " + f.getName());
					}
					SmartArtLayout.Result r;
					try {
						r = SmartArtLayout.layout((CTDataModel) unmarshal(data), def, wPt, hPt, NO_TEXT ? null : measure);
					} catch (RuntimeException e) {
						out.println(f.getName() + "\t" + id + "\terror\t" + cached.size() + "\t\t\t\t" + e);
						continue;
					}
					if (r.declined != null) {
						out.println(f.getName() + "\t" + id + "\tdeclined\t" + cached.size() + "\t\t\t\t" + r.declined);
						continue;
					}
					// greedy match: the nearest unmatched shape of the same preset and text
					List<SmartArtLayout.Shape> left = new ArrayList<>(r.shapes);
					long worst = 0;
					int matched = 0;
					int txChecked = 0, txExact = 0;
					long txWorst = 0;
					int szChecked = 0, szExact = 0, szCustom = 0, szCustomExact = 0;
					StringBuilder szDetail = new StringBuilder();
					StringBuilder txDetail = new StringBuilder();
					StringBuilder detail = new StringBuilder();
					for (Cached c : cached) {
						SmartArtLayout.Shape best = null;
						double bestD = Double.MAX_VALUE;
						for (SmartArtLayout.Shape s : left) {
							double d = Math.abs(emu(s.x) - c.x) + Math.abs(emu(s.y) - c.y) + Math.abs(emu(s.w) - c.w)
									+ Math.abs(emu(s.h) - c.h);
							if (!s.preset.equals(c.preset)) {
								d += 1e9;
							}
							if (!s.text.replaceAll("\\s+", "").equals(c.text)) {
								d += 1e8;
							}
							if (d < bestD) {
								bestD = d;
								best = s;
							}
						}
						if (best == null || bestD >= 1e8) {
							continue;
						}
						left.remove(best);
						matched++;
						long dm = Math.max(Math.max(Math.abs(emu(best.x) - c.x), Math.abs(emu(best.y) - c.y)),
								Math.max(Math.abs(emu(best.w) - c.w), Math.abs(emu(best.h) - c.h)));
						// a line's points against Word's path (a different count is off)
						if (c.path != null && best.path != null) {
							long pd = 0;
							if (c.path.size() != best.path.length) {
								pd = 1000000;
							} else {
								for (int q = 0; q < best.path.length; q++) {
									pd = Math.max(pd, Math.max(Math.abs(emu(best.path[q][0]) - c.path.get(q)[0]),
											Math.abs(emu(best.path[q][1]) - c.path.get(q)[1])));
								}
							}
							if (pd > 1) {
								StringBuilder pts = new StringBuilder();
								for (double[] q : best.path) {
									pts.append(emu(q[0])).append(',').append(emu(q[1])).append(' ');
								}
								StringBuilder cpts = new StringBuilder();
								for (long[] q : c.path) {
									cpts.append(q[0]).append(',').append(q[1]).append(' ');
								}
								detail.append("PATH(" + pts.toString().trim() + " vs " + cpts.toString().trim() + ") ");
							}
							dm = Math.max(dm, pd);
						}
						worst = Math.max(worst, dm);
						// the text box against Word's dsp:txXfrm, where Word wrote one and the text isn't empty
						if (c.tx != null && best.textBox != null && !c.text.isEmpty()) {
							long[] e = { emu(best.textBox[0]), emu(best.textBox[1]), emu(best.textBox[2]), emu(best.textBox[3]) };
							long d = 0;
							for (int q = 0; q < 4; q++) {
								d = Math.max(d, Math.abs(e[q] - c.tx[q]));
							}
							txChecked++;
							// 2 EMU: the text rectangle is evaluated at the box's whole EMU, Word's in floats
							if (d <= 2) {
								txExact++;
							} else {
								txDetail.append(String.format(Locale.ROOT, "%s/%s(%d,%d,%d,%d vs %d,%d,%d,%d) ", best.layoutNode,
										best.preset, e[0], e[1], e[2], e[3], c.tx[0], c.tx[1], c.tx[2], c.tx[3]));
							}
							txWorst = Math.max(txWorst, d);
						}
						// the text's size against Word's first run
						if (c.sz != null && !c.text.isEmpty()) {
							szChecked++;
							boolean same = best.firstParagraphPt != null && Math.abs(best.firstParagraphPt - c.sz) < 1e-9;
							if (best.customText) {
								// custom text: the data's own size, compared with Word's copy of it
								szCustom++;
								if (same) {
									szCustomExact++;
								}
							}
							if (same) {
								szExact++;
							} else {
								szDetail.append(String.format(Locale.ROOT, "%s %s vs %s; ", best.layoutNode, best.firstParagraphPt, c.sz));
							}
						}
						if (dm > 1) {
							detail.append(String.format(Locale.ROOT, "%s(%d,%d,%d,%d vs %d,%d,%d,%d) ", c.preset,
									emu(best.x), emu(best.y), emu(best.w), emu(best.h), c.x, c.y, c.w, c.h));
						}
					}
					String status;
					if (r.shapes.isEmpty() && cached.isEmpty() && !NODE_POINT.matcher(data).find()) {
						// a diagram with no nodes, which Word cached empty too: agreement (an empty cache of
						// a diagram with nodes stays "empty")
						status = "exact";
					} else if (r.shapes.isEmpty()) {
						status = "empty";
					} else if (matched == cached.size()) {
						String band = worst <= 1 ? "exact" : worst <= 127 ? "0.01pt" : worst <= 12700 ? "1pt" : "off";
						// every cached shape matched; shapes Word doesn't cache (a hidden text carrier) aside
						status = r.shapes.size() == cached.size() ? band : band + "+extra";
						for (SmartArtLayout.Shape x : left) {
							detail.append(String.format(Locale.ROOT, "EXTRA %s/%s(%d,%d,%d,%d) ", x.layoutNode, x.preset,
									emu(x.x), emu(x.y), emu(x.w), emu(x.h)));
						}
					} else {
						status = "shapes";
					}
					if ("exact".equals(status)) {
						exact++;
					}
					out.println(f.getName() + "\t" + id + "\t" + status + "\t" + cached.size() + "\t" + r.shapes.size()
							+ "\t" + matched + "\t" + worst + "\t" + detail + "\t" + txChecked + "\t" + txExact + "\t" + txWorst
							+ "\t" + txDetail + "\t" + szChecked + "\t" + szExact + "\t" + szDetail + "\t" + szCustom + "\t" + szCustomExact);
				}
			}
			out.println("# exact " + exact + " of " + total);
		}
		System.out.println("smartart spike: exact " + exact + " of " + total + ", report " + report);
	}
}
