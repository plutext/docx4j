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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingGroup.CTWordprocessingGroup;
import org.docx4j.dml.CTGvmlGroupShape;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * CR-082 phase 6: a locked canvas ({@code lc:lockedCanvas}) drawn as a group, scaled from its own size to its extent as
 * a picture is, its shapes' text ({@code a:txSp}) drawn; and a SmartArt diagram a group or a locked canvas holds (a
 * graphicFrame's {@code dgm:relIds}) drawn from its cache at the frame's box. Until 17.3.7 a locked canvas wasn't drawn
 * (and lost the whole PDF by the visitor route), and a group's diagram was reported, not drawn.
 */
public class LockedCanvasTest {

	private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";
	private static final String DGM = "http://schemas.openxmlformats.org/drawingml/2006/diagram";
	private static final String DSP = "http://schemas.microsoft.com/office/drawing/2008/diagram";
	private static final String R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
	private static final long PT = 12700;

	private static String xfrm(long x, long y, long cx, long cy) {
		return "<a:off x=\"" + x * PT + "\" y=\"" + y * PT + "\"/><a:ext cx=\"" + cx * PT + "\" cy=\"" + cy * PT + "\"/>";
	}

	/** A diagram's graphicFrame, in the namespace given ("a" for a locked canvas's, "wpg" for a group's), at x, y, w, h pt */
	private static String frame(String prefix, long x, long y, long w, long h) {
		String nv = "a".equals(prefix) ? "<a:nvGraphicFramePr><a:cNvPr id=\"4\" name=\"Diagram 3\"/><a:cNvGraphicFramePr/></a:nvGraphicFramePr>"
				: "<wpg:cNvPr id=\"4\" name=\"Diagram 3\"/><wpg:cNvFrPr/>";
		String box = "<" + prefix + ":xfrm>" + xfrm(x, y, w, h) + "</" + prefix + ":xfrm>";
		String graphic = "<a:graphic><a:graphicData uri=\"" + DGM + "\"><dgm:relIds xmlns:dgm=\"" + DGM + "\" xmlns:r=\"" + R
				+ "\" r:dm=\"rId1\" r:lo=\"rId2\" r:qs=\"rId3\" r:cs=\"rId4\"/></a:graphicData></a:graphic>";
		// the schemas' orders: a locked canvas's graphicFrame has its graphic before its xfrm, a group's after
		return "<" + prefix + ":graphicFrame>" + nv + ("a".equals(prefix) ? graphic + box : box + graphic) + "</" + prefix + ":graphicFrame>";
	}

	/** Its own size 400 x 200pt: a red shape, 200 x 100pt, its text "Gamma" (20pt) in its txSp's box; a diagram at 200, 0 */
	private static final String CANVAS = "<lc:lockedCanvas xmlns:lc=\"http://schemas.openxmlformats.org/drawingml/2006/lockedCanvas\" xmlns:a=\"" + A
			+ "\"><a:nvGrpSpPr><a:cNvPr id=\"0\" name=\"\"/><a:cNvGrpSpPr/></a:nvGrpSpPr><a:grpSpPr><a:xfrm>" + xfrm(0, 0, 400, 200)
			+ "<a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"" + 400 * PT + "\" cy=\"" + 200 * PT + "\"/></a:xfrm></a:grpSpPr>"
			+ frame("a", 200, 0, 200, 100)
			+ "<a:sp><a:nvSpPr><a:cNvPr id=\"5\" name=\"TextBox 4\"/><a:cNvSpPr txBox=\"1\"/></a:nvSpPr><a:spPr><a:xfrm>" + xfrm(0, 0, 200, 100)
			+ "</a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:solidFill><a:srgbClr val=\"C00000\"/></a:solidFill></a:spPr>"
			+ "<a:txSp><a:txBody><a:bodyPr wrap=\"square\"/><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-US\" sz=\"2000\"/><a:t>Gamma</a:t></a:r></a:p></a:txBody>"
			+ "<a:xfrm>" + xfrm(0, 0, 200, 100) + "</a:xfrm></a:txSp></a:sp>"
			+ "</lc:lockedCanvas>";

	/** The diagram's cache: a blue box at its top left, half its 200 x 100pt extent, its text "Alpha" */
	private static final String CACHE = "<dsp:drawing xmlns:dsp=\"" + DSP + "\" xmlns:a=\"" + A + "\"><dsp:spTree>"
			+ "<dsp:nvGrpSpPr><dsp:cNvPr id=\"0\" name=\"\"/><dsp:cNvGrpSpPr/></dsp:nvGrpSpPr><dsp:grpSpPr/>"
			+ "<dsp:sp modelId=\"{11111111-1111-1111-1111-111111111111}\"><dsp:nvSpPr><dsp:cNvPr id=\"0\" name=\"\"/><dsp:cNvSpPr/></dsp:nvSpPr>"
			+ "<dsp:spPr><a:xfrm>" + xfrm(0, 0, 100, 50) + "</a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>"
			+ "<a:solidFill><a:srgbClr val=\"1F4E79\"/></a:solidFill></dsp:spPr>"
			+ "<dsp:txBody><a:bodyPr anchor=\"ctr\"/><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-US\" sz=\"1800\"/><a:t>Alpha</a:t></a:r></a:p></dsp:txBody>"
			+ "<dsp:txXfrm>" + xfrm(0, 0, 100, 50) + "</dsp:txXfrm></dsp:sp></dsp:spTree></dsp:drawing>";

	/** The diagrams resolved to {@link #CACHE}, the extents asked for recorded; null where none is drawn */
	private static ShapeRenderer.Diagrams diagrams(ChartFonts fonts, List<long[]> asked) throws Exception {
		CTDrawing cache = (CTDrawing) XmlUtils.unwrap(XmlUtils.unmarshalString(CACHE));
		return (relIds, cx, cy, painter) -> {
			assertEquals("rId1", relIds.getDm());
			asked.add(new long[] { cx, cy });
			painter.paint(cache, fonts, relId -> null);
			return true;
		};
	}

	private static ChartFonts fonts() throws Exception {
		return ChartFonts.of(WordprocessingMLPackage.createPackage().getMainDocumentPart());
	}

	private static List<String> texts(Drawing d) {
		List<String> out = new ArrayList<String>();
		for (Object o : d.getItems()) {
			if (o instanceof Drawing.Text) out.add(((Drawing.Text) o).getText());
		}
		return out;
	}

	private static ShapeRenderer.Placed placed(ShapeRenderer.Drawn d, Class<?> type) {
		for (ShapeRenderer.Placed p : d.getChildren()) {
			if (type.isInstance(p.getChild())) return p;
		}
		return null;
	}

	private static void assertBox(String what, double x, double y, double w, double h, Rectangle2D box) {
		assertEquals(what + " x", x, box.getX(), 0.01);
		assertEquals(what + " y", y, box.getY(), 0.01);
		assertEquals(what + " w", w, box.getWidth(), 0.01);
		assertEquals(what + " h", h, box.getHeight(), 0.01);
	}

	@Test
	public void aLockedCanvasIsDrawnAtItsOwnSizeAndScaledToItsExtent() throws Exception {
		CTGvmlGroupShape canvas = (CTGvmlGroupShape) XmlUtils.unwrap(XmlUtils.unmarshalString(CANVAS));
		List<long[]> asked = new ArrayList<long[]>();
		ChartFonts fonts = fonts();
		// its extent 200 x 100pt, half its own size
		ShapeRenderer.Drawn d = ShapeRenderer.drawLockedCanvas(canvas, ThemeColors.of((org.docx4j.dml.Theme) null), 200 * PT, 100 * PT,
				relId -> null, fonts, diagrams(fonts, asked));
		assertTrue(d.getProblems().toString(), d.getProblems().isEmpty());
		// scaled as a picture is, its text with it: the view halves what is drawn at the canvas's own size
		assertEquals(AffineTransform.getScaleInstance(0.5, 0.5), d.getDrawing().getView());
		assertEquals(200, d.getDrawing().getWidth(), 0);
		// the shape's text, and the diagram's from its cache, drawn
		List<String> texts = texts(d.getDrawing());
		assertTrue(texts.toString(), texts.contains("Gamma"));
		assertTrue(texts.toString(), texts.contains("Alpha"));
		// at its own size, Gamma at its 20pt; the view makes it 10
		for (Object o : d.getDrawing().getItems()) {
			if (o instanceof Drawing.Text && "Gamma".equals(((Drawing.Text) o).getText())) {
				assertEquals(20, ((Drawing.Text) o).getFont().getSize2D(), 0.01);
			}
		}
		// the diagram at its frame's extent in the canvas's child space, 200 x 100pt
		assertEquals(1, asked.size());
		assertEquals(200 * PT, asked.get(0)[0]);
		assertEquals(100 * PT, asked.get(0)[1]);
		// where each is, in the extent's frame: the shape the left half; the cache's box the top left quarter of the
		// right half
		assertBox("the shape", 0, 0, 100, 50, placed(d, org.docx4j.dml.CTGvmlShape.class).getBox());
		assertBox("the diagram's shape", 100, 0, 50, 25, placed(d, org.docx4j.dml.diagram2008.CTShape.class).getBox());
		// all it paints within the extent
		assertTrue(d.getBounds().toString(), d.getBounds().getMaxX() <= 200.5 && d.getBounds().getMaxY() <= 100.5);
	}

	@Test
	public void aLockedCanvasAtItsOwnSizeIsNotScaled() throws Exception {
		CTGvmlGroupShape canvas = (CTGvmlGroupShape) XmlUtils.unwrap(XmlUtils.unmarshalString(CANVAS));
		ChartFonts fonts = fonts();
		ShapeRenderer.Drawn d = ShapeRenderer.drawLockedCanvas(canvas, ThemeColors.of((org.docx4j.dml.Theme) null), 400 * PT, 200 * PT,
				relId -> null, fonts, diagrams(fonts, new ArrayList<long[]>()));
		assertNull(d.getDrawing().getView());
		assertBox("the diagram's shape", 200, 0, 100, 50, placed(d, org.docx4j.dml.diagram2008.CTShape.class).getBox());
	}

	@Test
	public void aDiagramNotResolvedIsReportedNotDrawn() throws Exception {
		CTGvmlGroupShape canvas = (CTGvmlGroupShape) XmlUtils.unwrap(XmlUtils.unmarshalString(CANVAS));
		ThemeColors theme = ThemeColors.of((org.docx4j.dml.Theme) null);
		ShapeRenderer.Drawn none = ShapeRenderer.drawLockedCanvas(canvas, theme, 200 * PT, 100 * PT, relId -> null, fonts(), null);
		assertTrue(none.getProblems().contains(ShapeRenderer.CHILD_NOT_DRAWN));
		assertFalse(texts(none.getDrawing()).contains("Alpha"));
		ShapeRenderer.Drawn declined = ShapeRenderer.drawLockedCanvas(canvas, theme, 200 * PT, 100 * PT, relId -> null, fonts(),
				(relIds, cx, cy, painter) -> false);
		assertTrue(declined.getProblems().contains(ShapeRenderer.CHILD_NOT_DRAWN));
		// the shape's text still drawn
		assertTrue(texts(declined.getDrawing()).contains("Gamma"));
	}

	@Test
	public void aGroupsDiagramIsDrawnAtItsFramesBox() throws Exception {
		// a group 200 x 100pt whose child space is twice that: its diagram's frame at 200, 0, 200 x 100 in it
		String group = "<wpg:wgp xmlns:wpg=\"http://schemas.microsoft.com/office/word/2010/wordprocessingGroup\" xmlns:a=\"" + A + "\">"
				+ "<wpg:cNvGrpSpPr/><wpg:grpSpPr><a:xfrm>" + xfrm(0, 0, 200, 100) + "<a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"" + 400 * PT
				+ "\" cy=\"" + 200 * PT + "\"/></a:xfrm></wpg:grpSpPr>" + frame("wpg", 200, 0, 200, 100) + "</wpg:wgp>";
		CTWordprocessingGroup g = (CTWordprocessingGroup) XmlUtils.unwrap(XmlUtils.unmarshalString(group));
		ThemeColors theme = ThemeColors.of((org.docx4j.dml.Theme) null);
		List<long[]> asked = new ArrayList<long[]>();
		ChartFonts fonts = fonts();
		ShapeRenderer.Drawn d = ShapeRenderer.drawGroup(g, theme, 200 * PT, 100 * PT, relId -> null, diagrams(fonts, asked));
		assertTrue(d.getProblems().toString(), d.getProblems().isEmpty());
		// a group scales its children's boxes, not their drawing (CR-080): no view
		assertNull(d.getDrawing().getView());
		assertBox("the diagram's shape", 100, 0, 50, 25, placed(d, org.docx4j.dml.diagram2008.CTShape.class).getBox());
		// its text drawn (at its own size, as a group's shapes' text is: unscaled, "Alpha" here wraps in its box)
		assertFalse(texts(d.getDrawing()).isEmpty());
		// unscaled, the text whole
		String flat = group.replace("<a:chExt cx=\"" + 400 * PT + "\" cy=\"" + 200 * PT + "\"/>", "<a:chExt cx=\"" + 200 * PT + "\" cy=\"" + 100 * PT + "\"/>")
				.replace(frame("wpg", 200, 0, 200, 100), frame("wpg", 0, 0, 200, 100));
		ShapeRenderer.Drawn unscaled = ShapeRenderer.drawGroup((CTWordprocessingGroup) XmlUtils.unwrap(XmlUtils.unmarshalString(flat)), theme,
				200 * PT, 100 * PT, relId -> null, diagrams(fonts, asked));
		assertBox("the diagram's shape, unscaled", 0, 0, 100, 50, placed(unscaled, org.docx4j.dml.diagram2008.CTShape.class).getBox());
		assertTrue(texts(unscaled.getDrawing()).toString(), texts(unscaled.getDrawing()).contains("Alpha"));
		// as before 17.3.7, with nothing to resolve it: reported
		ShapeRenderer.Drawn before = ShapeRenderer.drawGroup(g, theme, 200 * PT, 100 * PT, relId -> null);
		assertEquals(java.util.Collections.singletonList(ShapeRenderer.CHILD_NOT_DRAWN), before.getProblems());
		assertNotNull(before.getDrawing());
	}

	@Test
	public void aPaintTakenBackLeavesNothing() throws Exception {
		// a diagram painted and then given up (its paint failed part way, SmartArt.draw caught it and declined), or
		// painted again another way (the engine's failed, the stale cache drawn as it is): what the first paint left is
		// taken back, as a drawing of its own would have been dropped (review, phase 6)
		CTGvmlGroupShape canvas = (CTGvmlGroupShape) XmlUtils.unwrap(XmlUtils.unmarshalString(CANVAS));
		ThemeColors theme = ThemeColors.of((org.docx4j.dml.Theme) null);
		ChartFonts fonts = fonts();
		CTDrawing cache = (CTDrawing) XmlUtils.unwrap(XmlUtils.unmarshalString(CACHE));
		CTDrawing green = (CTDrawing) XmlUtils.unwrap(XmlUtils.unmarshalString(CACHE.replace("1F4E79", "00B050").replace("Alpha", "Beta")));
		ShapeRenderer.Drawn declined = ShapeRenderer.drawLockedCanvas(canvas, theme, 400 * PT, 200 * PT, relId -> null, fonts,
				(relIds, cx, cy, painter) -> {
					painter.paint(cache, fonts, relId -> null);
					return false;
				});
		assertFalse(texts(declined.getDrawing()).contains("Alpha"));
		assertNull(placed(declined, org.docx4j.dml.diagram2008.CTShape.class));
		assertTrue(texts(declined.getDrawing()).contains("Gamma"));
		assertTrue(declined.getProblems().contains(ShapeRenderer.CHILD_NOT_DRAWN));
		ShapeRenderer.Drawn again = ShapeRenderer.drawLockedCanvas(canvas, theme, 400 * PT, 200 * PT, relId -> null, fonts,
				(relIds, cx, cy, painter) -> {
					painter.paint(cache, fonts, relId -> null);
					painter.paint(green, fonts, relId -> null);
					return true;
				});
		List<String> texts = texts(again.getDrawing());
		assertTrue(texts.toString(), texts.contains("Beta") && !texts.contains("Alpha") && texts.contains("Gamma"));
		int diagramShapes = 0;
		for (ShapeRenderer.Placed p : again.getChildren()) {
			if (p.getChild() instanceof org.docx4j.dml.diagram2008.CTShape) diagramShapes++;
		}
		assertEquals(1, diagramShapes);
	}
}
