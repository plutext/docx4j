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
 * CR-082 phase 8, tenth step: Word's round cr082-open2 (phase8-findings.md section 15), the ninth step's open questions:
 * each test pins a rule with the round's numbers on a layout of the measured layout's shape, and fails on the engine
 * before the step (0b107f9cb).
 */
public class SmartArtOpen2RoundTest {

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

	// ---- U33: a ring's arc beside a node moved along its radius

	/** Basic Radial's shape with arcs between the spokes (Radial Cycle's blockArcs), as SmartArtOpenRoundTest has it. */
	private static SmartArtLayout.Result radial(String presPts) throws Exception {
		String ellipse = "<dgm:alg type=\"tx\"/><dgm:shape type=\"ellipse\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ constr("type=\"h\" refType=\"w\"") + "</dgm:constrLst><dgm:ruleLst/>";
		String layout = "<dgm:layoutNode name=\"cycle\"><dgm:alg type=\"cycle\"><dgm:param type=\"ctrShpMap\" val=\"fNode\"/>"
				+ "</dgm:alg><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"centerShape\" refType=\"w\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"centerShape\" op=\"equ\" fact=\"0.7\"")
				+ constr("type=\"sp\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.3\"")
				+ constr("type=\"sibSp\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.3\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"sibTrans\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.24\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"hub\" axis=\"ch\" ptType=\"node\" cnt=\"1\">"
				+ "<dgm:layoutNode name=\"centerShape\">" + ellipse + "</dgm:layoutNode>"
				+ "<dgm:forEach name=\"spokes\" axis=\"ch\"><dgm:forEach name=\"n\" axis=\"self\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"node\">" + ellipse + "</dgm:layoutNode>"
				+ "<dgm:forEach name=\"sib\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\">"
				+ "<dgm:layoutNode name=\"sibTrans\"><dgm:alg type=\"conn\"><dgm:param type=\"connRout\" val=\"curve\"/>"
				+ "<dgm:param type=\"begPts\" val=\"ctr\"/><dgm:param type=\"endPts\" val=\"ctr\"/>"
				+ "<dgm:param type=\"begSty\" val=\"noArr\"/><dgm:param type=\"endSty\" val=\"noArr\"/>"
				+ "<dgm:param type=\"dstNode\" val=\"node\"/></dgm:alg><dgm:shape type=\"conn\"/>"
				+ "<dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach>"
				+ "</dgm:forEach></dgm:forEach></dgm:forEach></dgm:layoutNode>";
		return SmartArtLayout.layout(data(presPts, null, 0, node("h", "0"), node("a", "h"), node("b", "h"), node("c", "h")), def(layout), 650, 400);
	}

	private static double[] centre(SmartArtLayout.Shape s) {
		return new double[] { s.x + s.w / 2, s.y + s.h / 2 };
	}

	@Test
	public void arcBesideAMovedNodeIsTheRingsCircleThroughBothCentres() throws Exception {
		// Radial Cycle, round cr082-open2 q01-03 (the second spoke at custRadScaleRad 120 %): the two arcs touching it move
		// (176.85, 89.60 and 203.49, 43.46 for 160.40, 49.34), each the circle of the ring's radius through its two spokes'
		// centres, the third arc as it was; q01-04 (140 %): the chord longer than the ring's diameter, the arc a
		// semicircle, its box 343.36 for 329.20
		SmartArtLayout.Result plain = radial("");
		SmartArtLayout.Result r = radial(pres("b", "node", "custRadScaleRad=\"120000\""));
		List<SmartArtLayout.Shape> nodes = named(r, "node"), arcs = named(r, "sibTrans"), arcs0 = named(plain, "sibTrans");
		double[] hub = centre(named(r, "centerShape").get(0)), moved = centre(nodes.get(1));
		double ring = Math.hypot(centre(nodes.get(0))[0] - hub[0], centre(nodes.get(0))[1] - hub[1]);
		assertEquals(1.2 * ring, Math.hypot(moved[0] - hub[0], moved[1] - hub[1]), 1e-6);
		// the arc from the first spoke to the second and from the second to the third: through both centres at the ring's radius
		int touched = 0;
		for (int i = 0; i < arcs.size(); i++) {
			SmartArtLayout.Shape arc = arcs.get(i), was = arcs0.get(i);
			if (Math.abs(arc.x - was.x) < 1e-6 && Math.abs(arc.y - was.y) < 1e-6) {
				continue;
			}
			touched++;
			double[] c = centre(arc);
			assertEquals(arc.w, was.w, 1e-6);
			assertEquals("through the moved spoke's centre", ring, Math.hypot(moved[0] - c[0], moved[1] - c[1]), 1e-6);
			// its centre on the ring's side of the chord (Word's 43.5 pt from the hub for a radius of 160.78), not the far one
			assertTrue("the centre near the hub", Math.hypot(c[0] - hub[0], c[1] - hub[1]) < ring / 2);
			boolean other = false;
			for (int j = 0; j < nodes.size(); j++) {
				if (j != 1) {
					double[] n = centre(nodes.get(j));
					other |= Math.abs(Math.hypot(n[0] - c[0], n[1] - c[1]) - ring) < 1e-6;
				}
			}
			assertTrue("through its other spoke's centre", other);
		}
		assertEquals(2, touched);
		// at 140 % the chord exceeds the diameter: a semicircle on the two centres, the box grown with it
		SmartArtLayout.Result far = radial(pres("b", "node", "custRadScaleRad=\"140000\""));
		List<SmartArtLayout.Shape> farArcs = named(far, "sibTrans"), farNodes = named(far, "node");
		double chord = Math.hypot(centre(farNodes.get(1))[0] - centre(farNodes.get(0))[0], centre(farNodes.get(1))[1] - centre(farNodes.get(0))[1]);
		assertTrue(chord > 2 * ring);
		boolean grown = false;
		for (SmartArtLayout.Shape arc : farArcs) {
			grown |= Math.abs(arc.w - (arcs0.get(0).w + (chord - 2 * ring))) < 1e-6;
		}
		assertTrue("a semicircle's box", grown);
	}

	// ---- U36: custom text takes no part in the font search

	@Test
	public void customTextTakesNoPartInTheSearch() throws Exception {
		// Vertical Bullet List, round cr082-open2 q05-02 to -05: the parents custom at 20, 28, 35 or 44 pt give one and the
		// same column, the rows at the children's fitted size (45); here the parents custom at 60 pt, which no row holds
		String column = "<dgm:layoutNode name=\"linear\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"parentText\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"parentText\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"parentText\" fact=\"1.5\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"childText\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"childText\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"parentText\" fact=\"1.5\"")
				+ constr("type=\"primFontSz\" for=\"ch\" forName=\"parentText\" op=\"equ\" val=\"65\"")
				+ constr("type=\"primFontSz\" for=\"ch\" forName=\"childText\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"parentText\" op=\"equ\"")
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"primFontSz\" for=\"ch\" forName=\"parentText\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>"
				+ "<dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"parentText\"><dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ constr("type=\"tMarg\" refType=\"primFontSz\" fact=\"0.3\"") + constr("type=\"bMarg\" refType=\"primFontSz\" fact=\"0.3\"")
				+ "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:forEach name=\"kids\" axis=\"ch\" ptType=\"node\"><dgm:layoutNode name=\"childText\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/>"
				+ "<dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach>"
				+ "</dgm:forEach></dgm:layoutNode>";
		String[][] nodes = { node("a", "0"), node("ak", "a"), node("b", "0"), node("bk", "b") };
		SmartArtLayout.Result plain = SmartArtLayout.layout(data("", null, 0, nodes), def(column), 650, 400, MEASURE);
		SmartArtLayout.Result r = SmartArtLayout.layout(data("", java.util.Arrays.asList("a", "b"), 6000, nodes), def(column), 650, 400, MEASURE);
		List<SmartArtLayout.Shape> kids0 = named(plain, "childText"), kids = named(r, "childText");
		assertTrue(kids0.get(0).fontPt > 10);
		// the children's size and rows as without the custom parents: the search didn't shrink for their 60 pt
		assertEquals(kids0.get(0).fontPt, kids.get(0).fontPt);
		assertEquals(kids0.get(0).h, kids.get(0).h, 1e-6);
		assertEquals(60.0, named(r, "parentText").get(0).firstParagraphPt, 1e-9);
	}
}
