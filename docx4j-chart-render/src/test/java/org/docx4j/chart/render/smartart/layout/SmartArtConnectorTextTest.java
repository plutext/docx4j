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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.chart.render.api.DiagramTextMeasures;
import org.docx4j.dml.CTPath2D;
import org.docx4j.dml.CTPath2DLineTo;
import org.docx4j.dml.CTPath2DMoveTo;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.dml.diagram2008.CTShape;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.junit.Test;

/**
 * A transition's text on a 1D connector (CR-090 phase 1, U5; Word's round cr090-radial2, v08: Basic Radial with a word on
 * every transition): Word draws it on the connector's own line shape, not as a shape of its own, in a text box centred on
 * the line at the size the text node's rules let it grow to (w 0.8 and h 1 of the connector's length), and cuts the line
 * where the box crosses it. A synthetic layout shaped like Basic Radial's.
 */
public class SmartArtConnectorTextTest {

	private static final String NS = "xmlns:dgm=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"";

	private static final SmartArtLayout.TextMeasure MEASURE = DiagramTextMeasures
			.of(ChartFonts.of("Aptos Display", "Aptos", null), ThemeColors.of((org.docx4j.dml.Theme) null));

	private static String text(String t) {
		return "<dgm:t><a:bodyPr/><a:lstStyle/><a:p>" + (t == null ? "<a:endParaRPr lang=\"en-US\"/>"
				: "<a:r><a:rPr lang=\"en-US\"/><a:t>" + t + "</a:t></a:r>") + "</a:p></dgm:t>";
	}

	/** A hub and four spokes, each spoke's parent transition carrying {@code label} (none where null). */
	private static CTDataModel data(String label) throws Exception {
		StringBuilder pts = new StringBuilder("<dgm:pt modelId=\"0\" type=\"doc\"><dgm:prSet/><dgm:spPr/>" + text(null) + "</dgm:pt>");
		StringBuilder cxns = new StringBuilder();
		String[] ids = { "Hub", "One", "Two", "Three", "Four" };
		for (int i = 0; i < ids.length; i++) {
			String parent = i == 0 ? "0" : "Hub";
			pts.append("<dgm:pt modelId=\"").append(ids[i]).append("\"><dgm:prSet/><dgm:spPr/>").append(text(ids[i])).append("</dgm:pt>");
			pts.append("<dgm:pt modelId=\"p").append(ids[i]).append("\" type=\"parTrans\"><dgm:prSet/><dgm:spPr/>")
					.append(text(i == 0 ? null : label)).append("</dgm:pt>");
			pts.append("<dgm:pt modelId=\"s").append(ids[i]).append("\" type=\"sibTrans\"><dgm:prSet/><dgm:spPr/>").append(text(null))
					.append("</dgm:pt>");
			cxns.append("<dgm:cxn modelId=\"c").append(ids[i]).append("\" srcId=\"").append(parent).append("\" destId=\"").append(ids[i])
					.append("\" srcOrd=\"").append(i == 0 ? 0 : i - 1).append("\" destOrd=\"0\" parTransId=\"p").append(ids[i])
					.append("\" sibTransId=\"s").append(ids[i]).append("\"/>");
		}
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:dataModel " + NS + "><dgm:ptLst>" + pts
				+ "</dgm:ptLst><dgm:cxnLst>" + cxns + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>"));
	}

	private static String constr(String attrs) {
		return "<dgm:constr " + attrs + "/>";
	}

	private static String ellipse(String name) {
		return "<dgm:layoutNode name=\"" + name + "\"><dgm:alg type=\"tx\"/><dgm:shape type=\"ellipse\"/><dgm:presOf axis=\"self\"/>"
				+ "<dgm:constrLst>" + constr("type=\"h\" refType=\"w\"") + constr("type=\"tMarg\" refType=\"primFontSz\" fact=\"0.05\"")
				+ constr("type=\"bMarg\" refType=\"primFontSz\" fact=\"0.05\"") + constr("type=\"lMarg\" refType=\"primFontSz\" fact=\"0.05\"")
				+ constr("type=\"rMarg\" refType=\"primFontSz\" fact=\"0.05\"")
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst></dgm:layoutNode>";
	}

	/** Basic Radial's shape: a ring of spokes about a hub, each joined to it by a 1D line holding its transition's text node. */
	private static CTDiagramDefinition def() throws Exception {
		String line = "<dgm:layoutNode name=\"line\"><dgm:alg type=\"conn\"><dgm:param type=\"dim\" val=\"1D\"/>"
				+ "<dgm:param type=\"begPts\" val=\"auto\"/><dgm:param type=\"endPts\" val=\"auto\"/><dgm:param type=\"begSty\" val=\"noArr\"/>"
				+ "<dgm:param type=\"endSty\" val=\"noArr\"/></dgm:alg><dgm:shape type=\"conn\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ constr("type=\"connDist\"") + constr("type=\"userA\" for=\"ch\" refType=\"connDist\"") + constr("type=\"w\" val=\"1\"")
				+ constr("type=\"h\" val=\"5\"") + constr("type=\"begPad\"") + constr("type=\"endPad\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"lineText\"><dgm:alg type=\"tx\"><dgm:param type=\"autoTxRot\" val=\"grav\"/></dgm:alg>"
				+ "<dgm:shape type=\"rect\" hideGeom=\"1\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>" + constr("type=\"userA\"")
				+ constr("type=\"w\" refType=\"userA\" fact=\"0.05\"") + constr("type=\"h\" refType=\"userA\" fact=\"0.05\"")
				+ constr("type=\"lMarg\" val=\"1\"") + constr("type=\"rMarg\" val=\"1\"") + constr("type=\"tMarg\"") + constr("type=\"bMarg\"")
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"w\" val=\"NaN\" fact=\"0.8\" max=\"NaN\"/>"
				+ "<dgm:rule type=\"h\" val=\"NaN\" fact=\"1\" max=\"NaN\"/><dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/>"
				+ "</dgm:ruleLst></dgm:layoutNode></dgm:layoutNode>";
		String root = "<dgm:layoutNode name=\"ring\"><dgm:alg type=\"cycle\"><dgm:param type=\"stAng\" val=\"0\"/>"
				+ "<dgm:param type=\"spanAng\" val=\"360\"/><dgm:param type=\"ctrShpMap\" val=\"fNode\"/></dgm:alg><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"hub\" refType=\"w\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"spoke\" refType=\"w\" refFor=\"ch\" refForName=\"hub\" op=\"equ\"")
				+ constr("type=\"sp\" refType=\"w\" refFor=\"ch\" refForName=\"spoke\" fact=\"0.3\"")
				+ constr("type=\"sibSp\" refType=\"w\" refFor=\"ch\" refForName=\"spoke\" fact=\"0.3\"")
				+ constr("type=\"primFontSz\" for=\"ch\" forName=\"hub\" val=\"65\"")
				+ constr("type=\"primFontSz\" for=\"des\" forName=\"spoke\" op=\"equ\" val=\"65\"")
				+ constr("type=\"primFontSz\" for=\"des\" forName=\"lineText\" val=\"55\"")
				+ constr("type=\"primFontSz\" for=\"des\" forName=\"lineText\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"hub\" op=\"lte\" fact=\"0.8\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"h\" axis=\"ch\" ptType=\"node\" cnt=\"1\">" + ellipse("hub")
				+ "<dgm:forEach name=\"each\" axis=\"ch\"><dgm:forEach name=\"t\" axis=\"self\" ptType=\"parTrans\">" + line
				+ "</dgm:forEach><dgm:forEach name=\"n\" axis=\"self\" ptType=\"node\">" + ellipse("spoke")
				+ "</dgm:forEach></dgm:forEach></dgm:forEach></dgm:layoutNode>";
		return (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:layoutDef " + NS + " uniqueId=\"test\">" + root + "</dgm:layoutDef>"));
	}

	private static List<SmartArtLayout.Shape> named(SmartArtLayout.Result r, String name) {
		assertNull(r.declined, r.declined);
		List<SmartArtLayout.Shape> out = new ArrayList<>();
		for (SmartArtLayout.Shape s : r.shapes) {
			if (name.equals(s.layoutNode)) {
				out.add(s);
			}
		}
		return out;
	}

	@Test
	public void aTransitionsTextIsDrawnOnItsLineNotAsAShapeOfItsOwn() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data("to"), def(), 650, 384, null);
		// Word's v08: 9 shapes (the hub, four spokes, four lines), not 13
		assertEquals(9, r.shapes.size());
		assertTrue(named(r, "lineText").isEmpty());
		List<SmartArtLayout.Shape> lines = named(r, "line");
		assertEquals(4, lines.size());
		for (SmartArtLayout.Shape s : lines) {
			assertEquals("to", s.text);
		}
	}

	@Test
	public void itsBoxIsCentredOnTheLineAtTheRulesLimits() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data("to"), def(), 650, 384, null);
		int upright = 0;
		for (SmartArtLayout.Shape s : named(r, "line")) {
			double len = s.w;
			double[] tb = s.textBox;
			assertNotNull(tb);
			// centred on the line (v08-04's first line: 3966090 + 322818 / 2 = 3925738 + 403522 / 2)
			// (to the EMU: the text rectangle comes back through the geometry in EMU)
			assertEquals(s.x + s.w / 2, tb[0] + tb[2] / 2, 1e-4);
			assertEquals(s.y + s.h / 2, tb[1] + tb[3] / 2, 1e-4);
			// w 0.8 and h 1 of the line's length, in the line's frame (v08-04's first: 322818 x 403522 for 403522)
			assertEquals(0.8 * len, tb[2], 1e-4);
			assertEquals(1.0 * len, tb[3], 1e-4);
			// grav: the text kept upright on the line turned 180 only (Word's txXfrm rot 10800000 there)
			if (Math.abs(Math.round(s.rot) - 180) < 1) {
				assertEquals(180, Math.abs(tb[4]), 1e-9);
				upright++;
			} else {
				assertEquals(0, tb.length > 4 ? tb[4] : 0, 1e-9);
			}
		}
		assertEquals(1, upright);
	}

	@Test
	public void theLineIsCutWhereItsTextCrossesIt() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data("to"), def(), 650, 384, null);
		for (SmartArtLayout.Shape s : named(r, "line")) {
			double len = s.w;
			// Word's two paths: 0 to (L - 0.8 L) / 2 and (L + 0.8 L) / 2 to L (v08-04's first: 0..40352, 363170..403522)
			assertEquals(2, s.path.length);
			assertEquals(0, s.path[0][0], 1e-6);
			assertEquals(0.1 * len, s.path[1][0], 1e-6);
			assertEquals(s.h / 2, s.path[1][1], 1e-6);
			assertNotNull(s.path2);
			assertEquals(0.9 * len, s.path2[0][0], 1e-6);
			assertEquals(len, s.path2[1][0], 1e-6);
		}
		// with no text on the transitions (v08-01), one line, no text
		SmartArtLayout.Result plain = SmartArtLayout.layout(data(null), def(), 650, 384, null);
		assertEquals(9, plain.shapes.size());
		for (SmartArtLayout.Shape s : named(plain, "line")) {
			assertEquals(s.w, s.path[1][0], 1e-6);
			assertNull(s.path2);
			assertTrue(s.text == null || s.text.trim().isEmpty());
		}
	}

	@Test
	public void itsTextIsFittedToTheBox() throws Exception {
		// Word: 26 pt at 380 to 383 pt of frame, 27 from 384 (the hub's text 38 / 39); within a point here
		SmartArtLayout.Result r = SmartArtLayout.layout(data("to"), def(), 650, 384, MEASURE);
		SmartArtLayout.Shape hub = named(r, "hub").get(0);
		for (SmartArtLayout.Shape s : named(r, "line")) {
			assertNotNull(s.fontPt);
			assertTrue(s.fontPt + " for the hub's " + hub.fontPt, s.fontPt <= 0.8 * hub.fontPt);
			assertEquals(27, s.fontPt, 1.0);
		}
	}

	@Test
	public void theDrawingCachesTheTextOnTheLineAndTheLineInTwoPaths() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data("to"), def(), 650, 384, MEASURE);
		CTDrawing d = SmartArtDrawing.of(r, null);
		int lines = 0;
		for (Object o : d.getSpTree().getSpOrGrpSp()) {
			CTShape sp = (CTShape) XmlUtils.unwrap(o);
			if (sp.getSpPr().getCustGeom() == null) {
				continue;
			}
			lines++;
			List<CTPath2D> paths = sp.getSpPr().getCustGeom().getPathLst().getPath();
			assertEquals(2, paths.size());
			for (CTPath2D p : paths) {
				assertTrue(p.getCloseOrMoveToOrLnTo().get(0) instanceof CTPath2DMoveTo);
				assertTrue(p.getCloseOrMoveToOrLnTo().get(1) instanceof CTPath2DLineTo);
			}
			assertNotNull(sp.getTxBody());
			assertNotNull(sp.getTxXfrm());
		}
		assertEquals(4, lines);
		assertEquals(9, d.getSpTree().getSpOrGrpSp().size());
	}
}
