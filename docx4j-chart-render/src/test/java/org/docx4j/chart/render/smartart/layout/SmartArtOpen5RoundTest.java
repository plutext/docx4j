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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.chart.render.api.DiagramTextMeasures;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.junit.Test;

/**
 * The rules Word's round cr082-open5 settled (CR-082 phase 8, the thirteenth step; phase8-findings.md section 18): a
 * ring's curved connector meets each item where the item's own ring crosses its box (U49); a ring's drawing is bounded
 * by its connectors' boxes, and the frame never pulls a moved item back in (U49); a run of custom rows that overflows
 * with the font size at its floor shrinks to the frame (U51). The second layout's trigger (U48) is in
 * SmartArtOpen4RoundTest. Synthetic layouts shaped like Text Cycle's and Vertical Bullet List's.
 */
public class SmartArtOpen5RoundTest {

	private static final String NS = "xmlns:dgm=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"";

	private static final SmartArtLayout.TextMeasure MEASURE = DiagramTextMeasures
			.of(ChartFonts.of("Aptos Display", "Aptos", null), ThemeColors.of((org.docx4j.dml.Theme) null));

	private static String[] node(String id, String parent) {
		return new String[] { id, parent };
	}

	/** A data model of nodes (id, parent id; text the id, or custom at {@code customSz} where listed), with presentation points. */
	private static CTDataModel data(String presPts, List<String> custom, int customSz, String[]... nodes) throws Exception {
		StringBuilder pts = new StringBuilder(presPts).append("<dgm:pt modelId=\"0\" type=\"doc\"><dgm:prSet/><dgm:spPr/>"
				+ "<dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></dgm:t></dgm:pt>");
		StringBuilder cxns = new StringBuilder();
		java.util.Map<String, Integer> ord = new java.util.HashMap<>();
		for (String[] n : nodes) {
			boolean cust = custom != null && custom.contains(n[0]);
			pts.append("<dgm:pt modelId=\"").append(n[0]).append("\"><dgm:prSet").append(cust ? " custT=\"1\"" : "")
					.append("/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-US\"")
					.append(cust ? " sz=\"" + customSz + "\"" : "").append("/><a:t>").append(n[0]).append("</a:t></a:r></a:p></dgm:t></dgm:pt>");
			pts.append("<dgm:pt modelId=\"p").append(n[0]).append("\" type=\"parTrans\"/>");
			pts.append("<dgm:pt modelId=\"s").append(n[0]).append("\" type=\"sibTrans\"/>");
			int o = ord.merge(n[1], 1, Integer::sum) - 1;
			cxns.append("<dgm:cxn modelId=\"c").append(n[0]).append("\" srcId=\"").append(n[1]).append("\" destId=\"").append(n[0])
					.append("\" srcOrd=\"").append(o).append("\" destOrd=\"0\" parTransId=\"p").append(n[0]).append("\" sibTransId=\"s")
					.append(n[0]).append("\"/>");
		}
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:dataModel " + NS + "><dgm:ptLst>" + pts
				+ "</dgm:ptLst><dgm:cxnLst>" + cxns + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>"));
	}

	private static String pres(String assoc, String name, String attrs) {
		return "<dgm:pt modelId=\"q" + assoc + name + "\" type=\"pres\"><dgm:prSet presAssocID=\"" + assoc + "\" presName=\"" + name + "\" "
				+ attrs + "/><dgm:spPr/></dgm:pt>";
	}

	private static CTDiagramDefinition def(String root) throws Exception {
		return (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:layoutDef " + NS + " uniqueId=\"test\">" + root + "</dgm:layoutDef>"));
	}

	private static String constr(String attrs) {
		return "<dgm:constr " + attrs + "/>";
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

	private static String sp(String name, String type, String constraints) {
		return "<dgm:layoutNode name=\"" + name + "\"><dgm:alg type=\"sp\"/><dgm:shape type=\"" + type + "\"/><dgm:presOf/><dgm:constrLst>"
				+ constraints + "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>";
	}


	// ---- U49: Text Cycle's arrows at a moved node

	/** Text Cycle's layout: a dummy, a node and a curved connector with radial ends for each point. */
	private static SmartArtLayout.Result textCycle(String presPts) throws Exception {
		String layout = "<dgm:layoutNode name=\"cycle\"><dgm:alg type=\"cycle\"><dgm:param type=\"stAng\" val=\"0\"/>"
				+ "<dgm:param type=\"spanAng\" val=\"360\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"diam\" val=\"1\"") + constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\"")
				+ constr("type=\"w\" for=\"ch\" ptType=\"sibTrans\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.5\"")
				+ constr("type=\"h\" for=\"ch\" ptType=\"sibTrans\" op=\"equ\"")
				+ constr("type=\"diam\" for=\"ch\" ptType=\"sibTrans\" refType=\"diam\" op=\"equ\"")
				+ constr("type=\"sibSp\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.15\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"dummy\" refType=\"sibSp\" fact=\"2.8\"")
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"diam\" val=\"INF\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>"
				+ "<dgm:forEach name=\"nodes\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"dummy\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"h\" refType=\"w\"") + "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"node\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ constr("type=\"h\" refType=\"w\"") + "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:forEach name=\"sib\" axis=\"followSib\" ptType=\"sibTrans\" hideLastTrans=\"0\" cnt=\"1\">"
				+ "<dgm:layoutNode name=\"sibTrans\"><dgm:alg type=\"conn\"><dgm:param type=\"connRout\" val=\"curve\"/>"
				+ "<dgm:param type=\"begPts\" val=\"radial\"/><dgm:param type=\"endPts\" val=\"radial\"/></dgm:alg><dgm:shape type=\"conn\"/>"
				+ "<dgm:presOf axis=\"self\"/><dgm:constrLst>" + constr("type=\"h\" refType=\"w\" fact=\"0.65\"")
				+ constr("type=\"begPad\"") + constr("type=\"endPad\"") + "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>"
				+ "</dgm:forEach></dgm:forEach></dgm:layoutNode>";
		return SmartArtLayout.layout(data(presPts, null, 0, node("a", "0"), node("b", "0"), node("c", "0")), def(layout), 650, 400);
	}

	private static void assertAt(double x, double y, SmartArtLayout.Shape s) {
		assertEquals(x, s.x, 0.1);
		assertEquals(y, s.y, 0.1);
	}

	@Test
	public void anArrowMeetsAMovedNodeWhereItsOwnRingCrossesItsBox() throws Exception {
		// Text Cycle, rounds cr082-open3 r01-05 and cr082-open4 s03-06: the unedited arrows 356.36 squares at (146.82,
		// -0.04); the first node at custRadScaleRad 120 %: the arrow leaving it at (175.65, -13.35), the arrow entering it
		// at (180.66, -18.09), the third as it was: each the circle of the ring's radius through the points where each
		// node's own ring (about the ring's centre, through the node's centre) leaves or enters its box
		List<SmartArtLayout.Shape> plain = named(textCycle(""), "sibTrans");
		assertEquals(356.36, plain.get(0).w, 0.05);
		assertAt(146.82, -0.04, plain.get(0));
		List<SmartArtLayout.Shape> arrows = named(textCycle(pres("a", "node", "custRadScaleRad=\"120000\"")), "sibTrans");
		assertAt(175.65, -13.35, arrows.get(0));
		assertAt(146.82, -0.04, arrows.get(1));
		assertAt(180.66, -18.09, arrows.get(2));
		assertEquals(356.36, arrows.get(2).w, 0.05);
		// its box wider (custScaleX 150 %): the arrow leaving it by its bottom edge the same circle, everything 18.84
		// left with the drawing; the arrow entering it by the widened side another (164.08, -19.74)
		List<SmartArtLayout.Shape> wide = named(textCycle(pres("a", "node", "custScaleX=\"150000\" custRadScaleRad=\"120000\"")), "sibTrans");
		assertAt(156.80, -13.35, wide.get(0));
		assertAt(164.08, -19.74, wide.get(2));
	}

	@Test
	public void theArrowsBoxesBoundTheDrawingAndTheFrameNeverPullsAnItemBackIn() throws Exception {
		// round cr082-open4 s03-13: the first node at custScaleY 150 % reaches 8.09 pt above the frame, 8.05 above the
		// arrows' boxes, and everything moves 4.12 down (the second node from 249.09 to 253.22, the first at -3.97), the
		// arrows with it at (146.82, 4.08); by the bare ring it would be 18.85
		SmartArtLayout.Result tall = textCycle(pres("a", "node", "custScaleY=\"150000\""));
		assertEquals(253.22, named(tall, "node").get(1).y, 0.1);
		assertEquals(-3.97, named(tall, "node").get(0).y, 0.1);
		assertAt(146.82, 4.08, named(tall, "sibTrans").get(1));
		// round cr082-open5 t03-05: with custRadScaleRad 120 % too the node moves along x (401.70) and stays at -3.97,
		// already past the frame; its arrows at (174.30, -8.77) and (173.07, -8.88)
		SmartArtLayout.Result moved = textCycle(pres("a", "node", "custScaleY=\"150000\" custRadScaleRad=\"120000\""));
		assertAt(401.70, -3.97, named(moved, "node").get(0));
		assertAt(174.30, -8.77, named(moved, "sibTrans").get(0));
		assertAt(173.07, -8.88, named(moved, "sibTrans").get(2));
		// moved inwards it comes back freely (s03-10, 90 %: 363.68, 3.34)
		assertAt(363.68, 3.34, named(textCycle(pres("a", "node", "custScaleY=\"150000\" custRadScaleRad=\"90000\"")), "node").get(0));
	}

	// ---- U51: custom rows that overflow the run

	@Test
	public void customRowsThatOverflowWithTheSizeAtItsFloorShrinkToTheFrame() throws Exception {
		// Vertical Bullet List, round cr082-open5 t05-05 to -07: three parents custom at 72, 84 and 96 pt, each needing more
		// than a third of the frame: Word's rows 132.49 to 132.69 whatever the size, the column the frame's height. Here
		// three rows custom at 96 pt
		String column = "<dgm:layoutNode name=\"linear\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"parentText\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"parentText\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"parentText\" fact=\"0.52\"")
				+ constr("type=\"primFontSz\" for=\"ch\" forName=\"parentText\" op=\"equ\" val=\"65\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"spacer\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"parentText\" fact=\"0.08\"")
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"primFontSz\" for=\"ch\" forName=\"parentText\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>"
				+ "<dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"parentText\"><dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ constr("type=\"tMarg\" refType=\"primFontSz\" fact=\"0.3\"") + constr("type=\"bMarg\" refType=\"primFontSz\" fact=\"0.3\"")
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"h\" val=\"INF\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst></dgm:layoutNode>"
				+ "<dgm:forEach name=\"gap\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\"><dgm:layoutNode name=\"spacer\"><dgm:alg type=\"sp\"/>"
				+ "<dgm:shape/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach>"
				+ "</dgm:forEach></dgm:layoutNode>";
		String[][] nodes = { node("a", "0"), node("b", "0"), node("c", "0") };
		List<String> all = java.util.Arrays.asList("a", "b", "c");
		List<SmartArtLayout.Shape> fits = named(SmartArtLayout.layout(data("", all, 4800, nodes), def(column), 650, 400, MEASURE), "parentText");
		List<SmartArtLayout.Shape> rows = named(SmartArtLayout.layout(data("", all, 9600, nodes), def(column), 650, 400, MEASURE), "parentText");
		assertEquals(96.0, rows.get(0).firstParagraphPt, 1e-9);
		// the spacers 0.08 of the font size in mm, at the rule's floor of 5 pt (1.13 pt) and shrunk with the rows: Word's
		// rows are 1.10 to 0.81 pt apart, for the 14.74 pt of the 65 pt the search starts from
		double gap = rows.get(1).y - rows.get(0).y - rows.get(0).h;
		assertTrue("the gap " + gap, gap > 0.5 && gap < 1.2);
		double total = rows.get(0).h + rows.get(1).h + rows.get(2).h + 2 * gap;
		assertTrue("the column " + total, total <= 400 + 1e-6 && total > 400 * (1 - 1.0 / 256));
		assertEquals(rows.get(0).h, rows.get(2).h, 1e-6);
		assertTrue(rows.get(0).y >= -1e-6);
		assertEquals(132.6, rows.get(0).h, 0.6);
		// rows that fit are left as they grew
		assertTrue(fits.get(0).h * 3 < 400);
	}
}
