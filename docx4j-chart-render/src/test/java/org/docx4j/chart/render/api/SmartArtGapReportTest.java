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

import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.docx4j.TraversalUtil;
import org.docx4j.dml.CTTextBody;
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.dml.diagram2008.CTGroupShape;
import org.docx4j.dml.diagram2008.CTShape;
import org.docx4j.dml.wordprocessingDrawing.Anchor;
import org.docx4j.dml.wordprocessingDrawing.Inline;
import org.docx4j.finders.ClassFinder;
import org.docx4j.model.color.ThemeColors;
import org.docx4j.model.diagram.DiagramRef;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.junit.Test;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;

/**
 * CR-082 phase 6, the gap report (D9): every SmartArt diagram of every file listed is drawn as the PDF and the HTML
 * output draw it ({@link SmartArt#draw}), and what became of it is written a line each: how it was drawn (from its
 * cache, laid out by the engine, its text as a list, nothing) and the codes it was reported with. Also counted, from
 * the cache: shapes whose text is turned through an angle that isn't a right angle (D11's known departure, SVG text
 * turned to the angle where Word draws outlines), and diagrams found against the diagramData relationships of their
 * part.
 * <p>
 * Not a unit test: run with {@code -Dsmartart.gaps=<a list, a line each: set TAB path>} and
 * {@code -Dsmartart.gapReport=<out.tsv>} (default target/smartart-gaps.tsv). Its input isn't committed (Word's saves,
 * the transplanted gallery, the load survey's sample); the counts are, in CR-082-notes/phase6-findings.md.
 *
 * @since 17.3.7 (CR-082 phase 6)
 */
public class SmartArtGapReportTest {

	/** Every message SmartArt logs, while a diagram is drawn */
	static final class Capture extends AppenderBase<ILoggingEvent> {
		final List<String> messages = new ArrayList<>();

		@Override
		protected void append(ILoggingEvent e) {
			messages.add(e.getFormattedMessage());
		}
	}

	static final String[] OUTCOMES = { SmartArt.LAID_OUT, SmartArt.NO_ENGINE, SmartArt.STALE_CACHE, SmartArt.NO_NODE, SmartArt.BROKEN,
			"render.shape.bad_geometry" };

	@Test
	public void gaps() throws Exception {
		String list = System.getProperty("smartart.gaps");
		assumeTrue("set -Dsmartart.gaps to run the gap report", list != null);
		String report = System.getProperty("smartart.gapReport", "target/smartart-gaps.tsv");
		// the module doesn't read logback's (a test dependency only); a module may add a read for itself
		for (String c : new String[] { "ch.qos.logback.classic.Logger", "ch.qos.logback.core.AppenderBase" }) {
			SmartArtGapReportTest.class.getModule().addReads(Class.forName(c).getModule());
		}
		Logger log = (Logger) LoggerFactory.getLogger(SmartArt.class);
		// the codes it counts are logged at INFO and WARN, whatever the test logback config sets for docx4j
		Level was = log.getLevel();
		log.setLevel(Level.INFO);
		Capture capture = new Capture();
		capture.start();
		log.addAppender(capture);
		Map<String, Integer> totals = new TreeMap<>();
		try (PrintWriter out = new PrintWriter(new File(report), "UTF-8")) {
			out.println("set\tfile\tpart\tindex\tlayout\tcache\toutcome\tcodes\tshapes\tangledText\tdrawn\tms\tdetail");
			for (String line : Files.readAllLines(new File(list).toPath(), StandardCharsets.UTF_8)) {
				if (line.trim().isEmpty() || line.startsWith("#")) continue;
				String[] f = line.split("\t");
				String set = f[0], path = f[1];
				String name = new File(path).getName();
				WordprocessingMLPackage pkg;
				try {
					pkg = WordprocessingMLPackage.load(new File(path));
				} catch (Throwable e) {
					out.println(set + "\t" + name + "\t\t\t\t\tnot_loaded\t\t\t\t\t\t" + clean(String.valueOf(e)));
					totals.merge(set + " not_loaded", 1, Integer::sum);
					continue;
				}
				ThemeColors theme = ThemeColors.of(pkg);
				for (Part part : pkg.getParts().getParts().values()) {
					if (!(part instanceof JaxbXmlPart)) continue;
					int expected = diagramRels(part);
					if (expected == 0) continue;
					List<Object> found = drawings(part);
					int index = 0;
					for (Object anchorOrInline : found) {
						DiagramRef ref;
						try {
							ref = DiagramRef.of(part, anchorOrInline);
						} catch (Throwable e) {
							out.println(set + "\t" + name + "\t" + part.getPartName().getName() + "\t" + index++ + "\t\t\tref_failed\t\t\t\t\t\t" + clean(String.valueOf(e)));
							continue;
						}
						if (ref == null) continue;
						String layout = "";
						try {
							layout = ref.getLayoutPart() == null || ref.getLayoutPart().getJaxbElement() == null ? ""
									: String.valueOf(ref.getLayoutPart().getJaxbElement().getUniqueId());
						} catch (Throwable e) {
							layout = "unreadable";
						}
						String cache = ref.getMissing() == null ? "cache" : ref.getMissing();
						int shapes = 0, angled = 0;
						CTDrawing drawing = ref.getDrawing();
						if (drawing != null && drawing.getSpTree() != null) {
							int[] c = count(drawing.getSpTree());
							shapes = c[0];
							angled = c[1];
						}
						capture.messages.clear();
						long t0 = System.nanoTime();
						ShapeRenderer.Drawn drawn = null;
						String failed = null;
						try {
							drawn = SmartArt.draw(ref, theme, null);
						} catch (Throwable e) {
							failed = clean(String.valueOf(e));
						}
						long ms = (System.nanoTime() - t0) / 1000000;
						String outcome = failed != null ? "threw" : null;
						Set<String> codes = new LinkedHashSet<>();
						String detail = failed == null ? "" : failed;
						for (String m : capture.messages) {
							int colon = m.indexOf(':');
							String code = colon > 0 && m.substring(0, colon).matches("[a-z_.0-9]+") ? m.substring(0, colon) : null;
							if (code == null) continue;
							boolean isOutcome = false;
							for (String o : OUTCOMES) if (o.equals(code)) isOutcome = true;
							if (isOutcome && outcome == null) {
								outcome = code;
								int not = m.indexOf("not laid out: ");
								if (not >= 0) detail = clean(m.substring(not + 14));
							} else codes.add(code);
						}
						if (outcome == null) outcome = drawing != null ? "cache" : "none";
						String drawnState = drawn == null ? "null" : drawn.isEmpty() ? "empty" : "drawn";
						out.println(set + "\t" + name + "\t" + part.getPartName().getName() + "\t" + index++ + "\t" + layout + "\t" + cache + "\t"
								+ outcome + "\t" + String.join(",", codes) + "\t" + shapes + "\t" + angled + "\t" + drawnState + "\t" + ms + "\t" + detail);
						totals.merge(set + " " + outcome + " " + drawnState, 1, Integer::sum);
						for (String code : codes) totals.merge(set + " code " + code, 1, Integer::sum);
						if (angled > 0) totals.merge(set + " d11_angled_text", 1, Integer::sum);
					}
					// the groups, canvases and locked canvases that hold a diagram (a graphicFrame's), drawn as the outputs
					// draw them; a line each, its diagrams asked and drawn counted
					for (Object anchorOrInline : containers(part)) {
						Object g = container(anchorOrInline);
						org.docx4j.dml.CTPositiveSize2D ext = anchorOrInline instanceof Inline ? ((Inline) anchorOrInline).getExtent()
								: ((Anchor) anchorOrInline).getExtent();
						if (ext == null) continue;
						String kind = g instanceof org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingGroup.CTWordprocessingGroup ? "group"
								: g instanceof org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingCanvas.CTWordprocessingCanvas ? "canvas"
								: "locked_canvas";
						int[] n = new int[2];
						ShapeRenderer.Diagrams real = SmartArt.diagrams(part, theme, null);
						ShapeRenderer.Diagrams counting = (ids, cx, cy, painter) -> {
							n[0]++;
							boolean b = real.draw(ids, cx, cy, painter);
							if (b) n[1]++;
							return b;
						};
						capture.messages.clear();
						Set<String> codes = new LinkedHashSet<>();
						String drawnState;
						try {
							ShapeRenderer.Drawn d = g instanceof org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingGroup.CTWordprocessingGroup
									? ShapeRenderer.drawGroup((org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingGroup.CTWordprocessingGroup) g,
											theme, ext.getCx(), ext.getCy(), relId -> null, counting)
									: g instanceof org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingCanvas.CTWordprocessingCanvas
									? ShapeRenderer.drawCanvas((org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingCanvas.CTWordprocessingCanvas) g,
											theme, ext.getCx(), ext.getCy(), relId -> null, counting)
									: ShapeRenderer.drawLockedCanvas((org.docx4j.dml.CTGvmlGroupShape) g, theme, ext.getCx(), ext.getCy(), relId -> null,
											org.docx4j.model.chart.ChartFonts.of(part).withFontKernTables(), counting);
							drawnState = d.isEmpty() ? "empty" : "drawn";
							for (String c : d.getProblems()) codes.add(c);
						} catch (Throwable e) {
							drawnState = "threw " + clean(String.valueOf(e));
						}
						for (String m : capture.messages) {
							int colon = m.indexOf(':');
							if (colon > 0 && m.substring(0, colon).matches("[a-z_.0-9]+")) codes.add(m.substring(0, colon));
						}
						out.println(set + "\t" + name + "\t" + part.getPartName().getName() + "\t\t\tin_" + kind + "\tnested " + n[1] + "/" + n[0] + "\t"
								+ String.join(",", codes) + "\t\t\t" + drawnState + "\t\t");
						totals.merge(set + " in_" + kind + " diagrams", n[0], Integer::sum);
						totals.merge(set + " in_" + kind + " diagrams drawn", n[1], Integer::sum);
					}
					if (found.size() != expected) {
						out.println(set + "\t" + name + "\t" + part.getPartName().getName() + "\t\t\t\tcount_mismatch\t\t\t\t\t\tfound " + found.size()
								+ " diagram anchors, " + expected + " diagramData relationships");
						totals.merge(set + " count_mismatch", 1, Integer::sum);
					}
				}
			}
		} finally {
			log.detachAppender(capture);
			log.setLevel(was);
		}
		for (Map.Entry<String, Integer> e : totals.entrySet()) System.out.println("GAPS\t" + e.getKey() + "\t" + e.getValue());
	}

	/** The part's diagramData relationships, one a diagram */
	private static int diagramRels(Part part) {
		RelationshipsPart rp = part.getRelationshipsPart(false);
		if (rp == null || rp.getRelationships() == null) return 0;
		int n = 0;
		for (Relationship r : rp.getRelationships().getRelationship()) {
			if (Namespaces.DRAWINGML_DIAGRAM_DATA.equals(r.getType())) n++;
		}
		return n;
	}

	/** The part's inlines and anchors that hold a diagram, in document order */
	private static List<Object> drawings(Part part) {
		List<Object> out = new ArrayList<>();
		Object content;
		try {
			content = ((JaxbXmlPart<?>) part).getJaxbElement();
		} catch (Throwable e) {
			return out;
		}
		if (content == null) return out;
		List<Object> all = new ArrayList<>();
		for (Class<?> c : new Class<?>[] { Inline.class, Anchor.class }) {
			ClassFinder finder = new ClassFinder(c);
			new TraversalUtil(content, finder);
			all.addAll(finder.results);
		}
		for (Object o : all) {
			org.docx4j.dml.Graphic g = o instanceof Inline ? ((Inline) o).getGraphic() : ((Anchor) o).getGraphic();
			if (g != null && DiagramRef.relIds(g.getGraphicData()) != null) out.add(o);
		}
		return out;
	}

	/** The group, canvas or locked canvas an inline or anchor holds, or null */
	private static Object container(Object anchorOrInline) {
		org.docx4j.dml.Graphic g = anchorOrInline instanceof Inline ? ((Inline) anchorOrInline).getGraphic() : ((Anchor) anchorOrInline).getGraphic();
		if (g == null || g.getGraphicData() == null) return null;
		for (Object o : g.getGraphicData().getAny()) {
			Object v = org.docx4j.XmlUtils.unwrap(o);
			if (v instanceof org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingGroup.CTWordprocessingGroup
					|| v instanceof org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingCanvas.CTWordprocessingCanvas
					|| v instanceof org.docx4j.dml.CTGvmlGroupShape) return v;
		}
		return null;
	}

	/** The part's inlines and anchors holding a group, canvas or locked canvas with a diagram in it */
	private static List<Object> containers(Part part) {
		List<Object> out = new ArrayList<>();
		Object content;
		try {
			content = ((JaxbXmlPart<?>) part).getJaxbElement();
		} catch (Throwable e) {
			return out;
		}
		if (content == null) return out;
		for (Class<?> c : new Class<?>[] { Inline.class, Anchor.class }) {
			ClassFinder finder = new ClassFinder(c);
			new TraversalUtil(content, finder);
			for (Object o : finder.results) {
				Object g = container(o);
				if (g == null) continue;
				if (holdsDiagram(g)) out.add(o);
			}
		}
		return out;
	}

	/** Whether a graphicFrame in this group, canvas or locked canvas, at any depth, names a diagram */
	private static boolean holdsDiagram(Object g) {
		List<Object> children = g instanceof org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingGroup.CTWordprocessingGroup
				? ((org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingGroup.CTWordprocessingGroup) g).getWspOrGrpSpOrGraphicFrame()
				: g instanceof org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingCanvas.CTWordprocessingCanvas
				? ((org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingCanvas.CTWordprocessingCanvas) g).getWspOrPicOrContentPart()
				: g instanceof org.docx4j.dml.CTGvmlGroupShape ? ((org.docx4j.dml.CTGvmlGroupShape) g).getTxSpOrSpOrCxnSp() : null;
		if (children == null) return false;
		for (Object o : children) {
			Object c = org.docx4j.XmlUtils.unwrap(o);
			org.docx4j.dml.Graphic graphic = c instanceof org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingGroup.CTGraphicFrame
					? ((org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingGroup.CTGraphicFrame) c).getGraphic()
					: c instanceof org.docx4j.dml.CTGvmlGraphicalObjectFrame ? ((org.docx4j.dml.CTGvmlGraphicalObjectFrame) c).getGraphic() : null;
			if (graphic != null && DiagramRef.relIds(graphic.getGraphicData()) != null) return true;
			if (holdsDiagram(c)) return true;
		}
		return false;
	}

	/** Shapes, and shapes whose text is turned through an angle that isn't a right angle (D11) */
	private static int[] count(CTGroupShape g) {
		int[] c = new int[2];
		for (Object o : g.getSpOrGrpSp()) {
			if (o instanceof CTGroupShape) {
				int[] d = count((CTGroupShape) o);
				c[0] += d[0];
				c[1] += d[1];
				continue;
			}
			if (!(o instanceof CTShape)) continue;
			CTShape s = (CTShape) o;
			c[0]++;
			if (!hasText(s.getTxBody())) continue;
			long rot = s.getSpPr() != null && s.getSpPr().getXfrm() != null ? s.getSpPr().getXfrm().getRot() : 0;
			if (s.getTxXfrm() != null) rot += s.getTxXfrm().getRot();
			if (s.getTxBody().getBodyPr() != null && s.getTxBody().getBodyPr().getRot() != null) rot += s.getTxBody().getBodyPr().getRot();
			if (Math.floorMod(rot, 5400000L) != 0) c[1]++;
		}
		return c;
	}

	private static boolean hasText(CTTextBody body) {
		if (body == null) return false;
		for (CTTextParagraph p : body.getP()) {
			for (Object r : p.getEGTextRun()) {
				Object u = org.docx4j.XmlUtils.unwrap(r);
				if (u instanceof org.docx4j.dml.CTRegularTextRun && ((org.docx4j.dml.CTRegularTextRun) u).getT() != null
						&& !((org.docx4j.dml.CTRegularTextRun) u).getT().trim().isEmpty()) return true;
			}
		}
		return false;
	}

	private static String clean(String s) {
		return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
	}
}
