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
		/** the cached shape itself, and its place in the cache (z-order) */
		CTShape sp;
		int index;
	}

	/** A dsp:sp as XML, by one marshaller, for comparing painting. */
	static String spXml(CTShape sp) {
		return XmlUtils.marshaltoString(new JAXBElement<>(new javax.xml.namespace.QName(
				"http://schemas.microsoft.com/office/drawing/2008/diagram", "sp"), CTShape.class, sp), true, false);
	}

	private static final Pattern FILL = Pattern.compile(
			"</a:(?:prstGeom|custGeom)>(<a:(?:noFill|solidFill|gradFill|blipFill|pattFill|grpFill)\\b.*?)(?=<a:ln\\b|<a:effectLst|<a:effectDag|<a:scene3d|<a:sp3d|</dsp:spPr>)",
			Pattern.DOTALL);
	private static final Pattern LN = Pattern.compile("<a:ln\\b[^>]*/>|<a:ln\\b.*?</a:ln>", Pattern.DOTALL);
	private static final Pattern EFFECT = Pattern.compile("<a:effectLst/>|<a:effectLst>.*?</a:effectLst>", Pattern.DOTALL);
	private static final Pattern STYLE = Pattern.compile("<dsp:style>.*?</dsp:style>", Pattern.DOTALL);

	/** {fill, ln, effectLst, style} of a dsp:sp's XML ("" where absent) */
	static String[] paintParts(String xml) {
		String spPr = xml.replaceAll("(?s).*?(<dsp:spPr>.*?</dsp:spPr>).*", "$1");
		String[] out = new String[4];
		Pattern[] ps = { FILL, LN, EFFECT, STYLE };
		for (int i = 0; i < 4; i++) {
			Matcher m = ps[i].matcher(i == 3 ? xml : spPr);
			out[i] = m.find() ? (i == 0 ? m.group(1) : m.group()) : "";
		}
		return out;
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

	/** A preset's adjustments as name=formula, in order; "" for none. */
	private static String avList(org.docx4j.dml.CTPresetGeometry2D g) {
		StringBuilder sb = new StringBuilder();
		if (g.getAvLst() != null) {
			for (org.docx4j.dml.CTGeomGuide gd : g.getAvLst().getGd()) {
				sb.append(gd.getName()).append('=').append(gd.getFmla()).append(' ');
			}
		}
		return sb.toString().trim();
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
				c.sp = sp;
				c.index = out.size();
				c.preset = sp.getSpPr().getPrstGeom() != null ? sp.getSpPr().getPrstGeom().getPrst().value() : "custGeom";
				c.x = xf.getOff().getX();
				c.y = xf.getOff().getY();
				c.w = xf.getExt().getCx();
				c.h = xf.getExt().getCy();
				c.rot = xf.getRot() / 60000.0;
				c.path = path(sp);
				CTTransform2D t = sp.getTxXfrm();
				if (t != null && t.getOff() != null && t.getExt() != null) {
					c.tx = new long[] { t.getOff().getX(), t.getOff().getY(), t.getExt().getCx(), t.getExt().getCy(), t.getRot() };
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
		// faces Word has and docx4j doesn't ship (Aptos, whose legacy kern table Word kerns a diagram by: Akasia, the
		// clone docx4j ships, has none), registered from a folder (never committed: Microsoft's fonts)
		String fontDir = System.getProperty("smartart.fonts");
		if (fontDir != null) {
			File[] ttfs = new File(fontDir).listFiles((d, n) -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".ttf"));
			assumeTrue("-Dsmartart.fonts: no folder " + fontDir, ttfs != null);
			for (File ttf : ttfs) {
				org.docx4j.fonts.PhysicalFonts.addPhysicalFont(ttf.toURI());
			}
		}
		File[] files = new File(dir).listFiles((d, n) -> n.endsWith(".pptx"));
		Arrays.sort(files);
		int exact = 0, total = 0;
		try (PrintWriter out = new PrintWriter(report, "UTF-8")) {
			out.println("file\tlayout\tstatus\tcached\tproduced\tmatched\tmaxEmu\tdetail\ttxChecked\ttxExact\ttxMaxEmu\ttxDetail"
					+ "\tszChecked\tszExact\tszDetail\tszCustom\tszCustomExact"
					+ "\tpaintChecked\tpaintExact\tfillExact\tlnExact\teffectExact\tstyleExact\tpaintDetail"
					+ "\tlabelChecked\tlabelExact\tlabelDetail\tzInversions\tidExact\tidDetail\tavChecked\tavExact\tavDetail");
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
					String qsXml = entry(z, "ppt/diagrams/quickStyle1.xml");
					String csXml = entry(z, "ppt/diagrams/colors1.xml");
					SmartArtDrawing.Styles styles = new SmartArtDrawing.Styles(
							qsXml == null ? null : (org.docx4j.dml.diagram.CTStyleDefinition) unmarshal(qsXml),
							csXml == null ? null : (org.docx4j.dml.diagram.CTColorTransform) unmarshal(csXml),
							org.docx4j.model.color.ThemeColors.of(theme));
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
					CTDrawing ours = SmartArtDrawing.of(r, styles);
					java.util.Map<SmartArtLayout.Shape, CTShape> oursBy = new java.util.IdentityHashMap<>();
					List<SmartArtLayout.Shape> zOrdered = SmartArtDrawing.zOrder(r.shapes);
					for (int q = 0; q < zOrdered.size(); q++) {
						oursBy.put(zOrdered.get(q), (CTShape) ours.getSpTree().getSpOrGrpSp().get(q));
					}
					java.util.Map<SmartArtLayout.Shape, SmartArtDrawing.Label> computed = SmartArtDrawing.computedLabels(r.shapes);
					int paintChecked = 0, paintExact = 0, labelChecked = 0, labelExact = 0, zInv = 0, idExact = 0;
					StringBuilder idDetail = new StringBuilder();
					// a preset's adjustments (avLst) as Word caches them (CR-082 phase 5)
					int avChecked = 0, avExact = 0;
					StringBuilder avDetail = new StringBuilder();
					int[] partExact = new int[4];
					StringBuilder paintDetail = new StringBuilder();
					StringBuilder labelDetail = new StringBuilder();
					List<int[]> zPairs = new ArrayList<>();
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
							// shapes of one box (Radial Cycle's arcs) paired by their presentation point
							if (c.sp.getModelId() != null && !c.sp.getModelId().equals(oursBy.get(s).getModelId())) {
								d += 0.5;
							}
							if (d < bestD) {
								bestD = d;
								best = s;
							}
						}
						if (best == null || bestD >= 1e8) {
							// a cached shape the engine has none of: named, so a short count says what is short (phase 6)
							detail.append(String.format(Locale.ROOT, "MISSING %s(%d,%d,%d,%d)%s ", c.preset, c.x, c.y, c.w, c.h,
									c.text.isEmpty() ? "" : "+text"));
							continue;
						}
						left.remove(best);
						matched++;
						zPairs.add(new int[] { zOrdered.indexOf(best), c.index });
						// painting against Word's
						{
							String[] w = paintParts(spXml(c.sp));
							String[] o = paintParts(spXml(oursBy.get(best)));
							paintChecked++;
							if (c.sp.getSpPr() != null && c.sp.getSpPr().getPrstGeom() != null) {
								avChecked++;
								String wa = avList(c.sp.getSpPr().getPrstGeom()), oa = oursBy.get(best).getSpPr().getPrstGeom() == null ? "-"
										: avList(oursBy.get(best).getSpPr().getPrstGeom());
								if (wa.equals(oa)) {
									avExact++;
								} else if (avDetail.length() < 400) {
									avDetail.append(best.layoutNode).append(' ').append(best.preset).append(" ours ").append(oa).append(" word ").append(wa).append("; ");
								}
							}
							if (c.sp.getModelId() != null && c.sp.getModelId().equals(oursBy.get(best).getModelId())) {
								idExact++;
							} else if (idDetail.length() < 400) {
								idDetail.append(best.layoutNode).append(' ').append(oursBy.get(best).getModelId()).append(" vs ")
										.append(c.sp.getModelId()).append("; ");
							}
							boolean all = true;
							for (int q = 0; q < 4; q++) {
								if (w[q].equals(o[q])) {
									partExact[q]++;
								} else {
									all = false;
								}
							}
							if (all) {
								paintExact++;
							} else if (paintDetail.length() < 1500) {
								String[] nm = { "fill", "ln", "eff", "style" };
								for (int q = 0; q < 4; q++) {
									if (!w[q].equals(o[q])) {
										paintDetail.append(best.layoutNode).append(' ').append(nm[q]).append(" ours ")
												.append(o[q].replaceAll("\\s+", " ")).append(" word ").append(w[q].replaceAll("\\s+", " ")).append(" | ");
									}
								}
							}
						}
						// the computed label against Word's pres point
						{
							org.docx4j.dml.diagram.CTPt pt = SmartArtDrawing.presPoint(best);
							SmartArtDrawing.Label cl = computed.get(best);
							if (pt != null && pt.getPrSet() != null && pt.getPrSet().getPresStyleLbl() != null) {
								labelChecked++;
								org.docx4j.dml.diagram.CTElemPropSet ps = pt.getPrSet();
								int wi = ps.getPresStyleIdx() == null ? 0 : ps.getPresStyleIdx();
								int wc = ps.getPresStyleCnt() == null ? 0 : ps.getPresStyleCnt();
								if (ps.getPresStyleLbl().equals(cl.name) && wi == cl.idx && wc == cl.cnt) {
									labelExact++;
								} else if (labelDetail.length() < 600) {
									labelDetail.append(String.format(Locale.ROOT, "%s %s/%d/%d vs %s/%d/%d; ", best.layoutNode, cl.name, cl.idx,
											cl.cnt, ps.getPresStyleLbl(), wi, wc));
								}
							}
						}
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
							long[] e = { emu(best.textBox[0]), emu(best.textBox[1]), emu(best.textBox[2]), emu(best.textBox[3]),
									Math.round((best.textBox.length > 4 ? best.textBox[4] : 0) * 60000) };
							long d = 0;
							for (int q = 0; q < 4; q++) {
								d = Math.max(d, Math.abs(e[q] - c.tx[q]));
							}
							// the text's own turn against Word's txXfrm rot (60000ths of a degree), a whole turn apart alike
							// (Word writes 180 as -180 in some layouts, +180 in others)
							if (Math.floorMod(e[4] - c.tx[4], 21600000L) != 0) {
								d = Math.max(d, 1000000);
								txDetail.append("ROT(" + e[4] + " vs " + c.tx[4] + ") ");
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
					if (System.getProperty("smartart.zdebug") != null && f.getName().matches(System.getProperty("smartart.zdebug"))) {
						StringBuilder wz = new StringBuilder(), oz = new StringBuilder();
						zPairs.sort((p1, p2) -> Integer.compare(p1[1], p2[1]));
						for (int[] zp : zPairs) {
							wz.append(zOrdered.get(zp[0]).layoutNode).append('#').append(zp[0]).append(' ');
						}
						for (SmartArtLayout.Shape zs : zOrdered) {
							StringBuilder path = new StringBuilder();
							for (LayoutNode pn = zs.node; pn.parent != null; pn = pn.parent) {
								path.insert(0, "/" + pn.parent.name + "[" + pn.parent.children.indexOf(pn) + "]");
							}
							oz.append(zs.layoutNode).append('(').append(zs.node.shape == null ? 0 : zs.node.shape.zOrderOff).append(' ').append(path).append(") ");
						}
						System.err.println("ZDEBUG " + f.getName() + "\n  word " + wz + "\n  ours " + oz);
					}
					// z-order: pairs whose order in our drawing differs from Word's
					for (int a = 0; a < zPairs.size(); a++) {
						for (int b = a + 1; b < zPairs.size(); b++) {
							if (Integer.signum(zPairs.get(a)[0] - zPairs.get(b)[0]) != Integer.signum(zPairs.get(a)[1] - zPairs.get(b)[1])) {
								zInv++;
							}
						}
					}
					out.println(f.getName() + "\t" + id + "\t" + status + "\t" + cached.size() + "\t" + r.shapes.size()
							+ "\t" + matched + "\t" + worst + "\t" + detail + "\t" + txChecked + "\t" + txExact + "\t" + txWorst
							+ "\t" + txDetail + "\t" + szChecked + "\t" + szExact + "\t" + szDetail + "\t" + szCustom + "\t" + szCustomExact
							+ "\t" + paintChecked + "\t" + paintExact + "\t" + partExact[0] + "\t" + partExact[1] + "\t" + partExact[2]
							+ "\t" + partExact[3] + "\t" + paintDetail.toString().replace('\t', ' ') + "\t" + labelChecked + "\t" + labelExact
							+ "\t" + labelDetail + "\t" + zInv + "\t" + idExact + "\t" + idDetail + "\t" + avChecked + "\t" + avExact + "\t" + avDetail);
				}
			}
			out.println("# exact " + exact + " of " + total);
		}
		System.out.println("smartart spike: exact " + exact + " of " + total + ", report " + report);
	}
}
