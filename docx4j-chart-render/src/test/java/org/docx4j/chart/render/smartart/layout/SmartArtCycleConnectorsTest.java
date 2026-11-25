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

import java.util.ArrayList;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.junit.Test;

/**
 * CR-082 phase 8, the connectors in a cycle (phase8-findings.md section 10). The numbers asserted are the gallery's
 * caches (PowerPoint's, which Word's s82-4be82b195d-01 agrees with for Text Cycle): a cycle's spacers take ring
 * positions of their own and widen the ring (10.1), a literal sibSp is read over the item's stated width (10.2), a
 * curved connector is an arc of the circle its diam states through its two ends (10.3), found by name under the
 * source's point or among the diagram's own (10.4), its box and adjustments as Word's circularArrow (10.5), a 1D one
 * an arcTo (10.6).
 */
public class SmartArtCycleConnectorsTest {

	private static final String NS = "xmlns:dgm=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"";

	/** n nodes with one word each, their transitions in the data */
	private static CTDataModel data(int n) throws Exception {
		StringBuilder pts = new StringBuilder("<dgm:pt modelId=\"0\" type=\"doc\"><dgm:prSet/><dgm:spPr/>"
				+ "<dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></dgm:t></dgm:pt>");
		StringBuilder cxns = new StringBuilder();
		for (int i = 0; i < n; i++) {
			pts.append("<dgm:pt modelId=\"n").append(i).append("\"><dgm:prSet/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:r>")
					.append("<a:rPr lang=\"en-US\"/><a:t>Item ").append(i).append("</a:t></a:r></a:p></dgm:t></dgm:pt>");
			pts.append("<dgm:pt modelId=\"p").append(i).append("\" type=\"parTrans\"/><dgm:pt modelId=\"s").append(i).append("\" type=\"sibTrans\"/>");
			cxns.append("<dgm:cxn modelId=\"c").append(i).append("\" srcId=\"0\" destId=\"n").append(i).append("\" srcOrd=\"").append(i)
					.append("\" destOrd=\"0\" parTransId=\"p").append(i).append("\" sibTransId=\"s").append(i).append("\"/>");
		}
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:dataModel " + NS + "><dgm:ptLst>" + pts + "</dgm:ptLst><dgm:cxnLst>"
				+ cxns + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>"));
	}

	private static CTDiagramDefinition def(String root) throws Exception {
		return (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:layoutDef " + NS + " uniqueId=\"test\">" + root
				+ "</dgm:layoutDef>"));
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

	private static void assertBox(String what, SmartArtLayout.Shape s, double x, double y, double w, double h, double tol) {
		assertEquals(what + " x", x, s.x, tol);
		assertEquals(what + " y", y, s.y, tol);
		assertEquals(what + " w", w, s.w, tol);
		assertEquals(what + " h", h, s.h, tol);
	}

	private static void assertAdj(String what, SmartArtLayout.Shape s, int idx, double value, double tol) {
		assertNotNull(what, s.node.adjustments);
		assertEquals(what + " adj" + idx, value, s.node.adjustments.get(idx), tol);
	}

	private static String tx(String name, String shape, String constraints) {
		return "<dgm:layoutNode name=\"" + name + "\"><dgm:alg type=\"tx\"/><dgm:shape type=\"" + shape + "\"/>"
				+ "<dgm:presOf axis=\"desOrSelf\" ptType=\"node\"/><dgm:constrLst>" + constraints + "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>";
	}

	private static String spacer(String name) {
		return "<dgm:layoutNode name=\"" + name + "\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"h\" refType=\"w\"/></dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>";
	}

	private static String sibTrans(String params, String constraints) {
		return "<dgm:forEach name=\"sib\" axis=\"followSib\" ptType=\"sibTrans\" hideLastTrans=\"0\" cnt=\"1\">"
				+ "<dgm:layoutNode name=\"sibTrans\"><dgm:alg type=\"conn\">" + params + "</dgm:alg><dgm:shape type=\"conn\"/>"
				+ "<dgm:presOf axis=\"self\"/><dgm:constrLst>" + constraints + "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode></dgm:forEach>";
	}

	/** Text Cycle (cycle1) as the gallery has it: a dummy, the node and a curved 2D transition per item */
	private static CTDiagramDefinition textCycle() throws Exception {
		String cycle = "<dgm:layoutNode name=\"cycle\"><dgm:alg type=\"cycle\"><dgm:param type=\"stAng\" val=\"0\"/>"
				+ "<dgm:param type=\"spanAng\" val=\"360\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"diam\" val=\"1\"/><dgm:constr type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" ptType=\"sibTrans\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.5\"/>"
				+ "<dgm:constr type=\"h\" for=\"ch\" ptType=\"sibTrans\" op=\"equ\"/>"
				+ "<dgm:constr type=\"diam\" for=\"ch\" ptType=\"sibTrans\" refType=\"diam\" op=\"equ\"/>"
				+ "<dgm:constr type=\"sibSp\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.15\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"dummy\" refType=\"sibSp\" fact=\"2.8\"/>"
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"diam\" val=\"INF\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>"
				+ "<dgm:forEach name=\"nodes\" axis=\"ch\" ptType=\"node\">" + spacer("dummy")
				+ tx("node", "rect", "<dgm:constr type=\"h\" refType=\"w\"/>")
				+ sibTrans("<dgm:param type=\"connRout\" val=\"curve\"/><dgm:param type=\"begPts\" val=\"radial\"/><dgm:param type=\"endPts\" val=\"radial\"/>",
						"<dgm:constr type=\"h\" refType=\"w\" fact=\"0.65\"/><dgm:constr type=\"begPad\"/><dgm:constr type=\"endPad\"/>")
				+ "</dgm:forEach></dgm:layoutNode>";
		return def(cycle);
	}

	@Test
	public void aSpacerTakesARingPositionAndWidensTheRing() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(3), textCycle(), 650, 400);
		List<SmartArtLayout.Shape> nodes = named(r, "node");
		assertEquals(3, nodes.size());
		// the dummy before each node puts the nodes 60, 180 and 300 degrees from 12 o'clock; the ring's radius is the
		// chord at which the node and its dummy, slid apart along the line between their positions, are sibSp apart:
		// (1 + 0.42) / 2 / cos 30 + 0.15 = 0.9698 of the node (the gallery: 146.33 pt about (325, 178.14), the node
		// 150.76 on the grid); within 0.1 pt here
		assertBox("node 1", nodes.get(0), 376.35, 29.60, 150.76, 150.76, 0.1);
		assertBox("node 2", nodes.get(1), 249.62, 249.09, 150.76, 150.76, 0.1);
		assertBox("node 3", nodes.get(2), 122.89, 29.60, 150.76, 150.76, 0.1);
	}

	@Test
	public void aRingArcIsACircularArrowFromTheSourcesBoxToTheDestinations() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(3), textCycle(), 650, 400);
		List<SmartArtLayout.Shape> arcs = named(r, "sibTrans");
		assertEquals(3, arcs.size());
		for (SmartArtLayout.Shape a : arcs) {
			assertEquals("circularArrow", a.preset);
			// a square of the ring's diameter plus the stem (0.6 h) and the head's half width (h - 0.3 h) on the ring's
			// centre: 356.36 pt (the gallery's 4525778 EMU)
			assertBox("arrow", a, 146.82, -0.04, 356.36, 356.36, 0.15);
			assertAdj("stem", a, 1, 0.08249, 0.0002);
			assertAdj("head", a, 5, 0.09624, 0.0002);
			// the head's length is half the connector's h, as an angle at the ring's radius
			assertAdj("head angle", a, 2, 9.603, 0.03);
		}
		// the body starts where the ring leaves node 1's box (its bottom edge, 0.866 degrees) and the tip is where it
		// enters node 2's (its right edge, 58.995): adj3 is the tip less the head
		assertAdj("start 1", arcs.get(0), 4, 0.866, 0.05);
		assertAdj("end 1", arcs.get(0), 3, 49.392, 0.05);
		// the third leaves node 3 by its right edge, not its top, which the ring doesn't reach: 249.457
		assertAdj("start 3", arcs.get(2), 4, 249.457, 0.05);
		assertAdj("end 3", arcs.get(2), 3, 280.940, 0.05);
	}

	/** Block Cycle (cycle5): the node, a spacer and a 1D curved transition with pads per item */
	private static CTDiagramDefinition blockCycle(String pad) throws Exception {
		return blockCycle(pad, 0);
	}

	/** As above, the first position at stAng (the layout states -90 under three nodes) */
	private static CTDiagramDefinition blockCycle(String pad, int stAng) throws Exception {
		String cycle = "<dgm:layoutNode name=\"cycle\"><dgm:alg type=\"cycle\"><dgm:param type=\"stAng\" val=\"" + stAng + "\"/>"
				+ "<dgm:param type=\"spanAng\" val=\"360\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" ptType=\"sibTrans\" refType=\"w\" refFor=\"ch\" refForName=\"node\" op=\"equ\" fact=\"0.3\"/>"
				+ "<dgm:constr type=\"diam\" for=\"ch\" ptType=\"sibTrans\" refType=\"diam\" op=\"equ\"/>"
				+ "<dgm:constr type=\"sibSp\" refType=\"w\" refFor=\"ch\" refForName=\"node\" op=\"equ\" fact=\"0.15\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"spNode\" refType=\"sibSp\" fact=\"1.6\"/>"
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"nodes\" axis=\"ch\" ptType=\"node\">"
				+ tx("node", "roundRect", "<dgm:constr type=\"h\" refType=\"w\" fact=\"0.65\"/>") + spacer("spNode")
				+ sibTrans("<dgm:param type=\"dim\" val=\"1D\"/><dgm:param type=\"connRout\" val=\"curve\"/><dgm:param type=\"begPts\" val=\"radial\"/>"
						+ "<dgm:param type=\"endPts\" val=\"radial\"/>",
						"<dgm:constr type=\"h\" refType=\"w\" fact=\"0.65\"/><dgm:constr type=\"connDist\"/>"
								+ "<dgm:constr type=\"begPad\" refType=\"connDist\" fact=\"" + pad + "\"/>"
								+ "<dgm:constr type=\"endPad\" refType=\"connDist\" fact=\"" + pad + "\"/>")
				+ "</dgm:forEach></dgm:layoutNode>";
		return def(cycle);
	}

	@Test
	public void aOneDimensionalRingArcIsAnArcToWithItsPadsAlongTheRing() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(3), blockCycle("0.2"), 650, 400);
		List<SmartArtLayout.Shape> nodes = named(r, "node");
		assertEquals(3, nodes.size());
		// (1 + 0.24) / 2 / cos 30 + 0.15 = 0.8659 of the node: the gallery's ring 159.04 about (325, 218.80)
		assertBox("node 1", nodes.get(0), 233.28, 0.14, 183.45, 119.24, 0.15);
		assertBox("node 2", nodes.get(1), 371.01, 238.70, 183.45, 119.24, 0.15);
		List<SmartArtLayout.Shape> arcs = named(r, "sibTrans");
		assertEquals(3, arcs.size());
		for (SmartArtLayout.Shape a : arcs) {
			assertEquals("custGeom", a.preset);
			assertNotNull(a.arc);
			// the ring's own square
			assertBox("arc", a, 165.96, 59.76, 318.08, 318.08, 0.2);
			assertEquals(159.04, a.arc[2], 0.1);
		}
		// connDist is the chord between where the ring leaves node 1's box (305.23 degrees) and enters node 2's
		// (7.19); each pad, 0.2 of it, is taken along the ring: 11.79 degrees
		assertEquals(317.02, arcs.get(0).arc[3], 0.1);
		assertEquals(38.37, arcs.get(0).arc[4], 0.1);
		assertEquals(72.13, arcs.get(1).arc[3], 0.1);
		assertEquals(35.74, arcs.get(1).arc[4], 0.1);
		// Nondirectional Cycle's pads of 0.01: the same ring, the arcs nearly from box to box
		SmartArtLayout.Result n = SmartArtLayout.layout(data(3), blockCycle("0.01"), 650, 400);
		assertEquals(305.81, named(n, "sibTrans").get(0).arc[3], 0.1);
		assertEquals(60.79, named(n, "sibTrans").get(0).arc[4], 0.1);
	}

	/** Continuous Cycle (cycle3) with three nodes: a literal sibSp, the long way round from the first node's midR to its midL */
	private static CTDiagramDefinition continuousCycle() throws Exception {
		String node = "<dgm:constr type=\"h\" refType=\"w\" fact=\"0.5\"/>";
		String cycle = "<dgm:layoutNode name=\"cycle\"><dgm:alg type=\"cycle\"><dgm:param type=\"stAng\" val=\"0\"/>"
				+ "<dgm:param type=\"spanAng\" val=\"360\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"diam\" refType=\"w\"/><dgm:constr type=\"w\" for=\"ch\" ptType=\"node\" refType=\"w\"/>"
				+ "<dgm:constr type=\"sibSp\" val=\"15\"/>"
				+ "<dgm:constr type=\"userA\" for=\"ch\" ptType=\"sibTrans\" refType=\"diam\" op=\"equ\" fact=\"-1\"/>"
				+ "<dgm:constr type=\"wArH\" for=\"ch\" ptType=\"sibTrans\" refType=\"diam\" op=\"equ\" fact=\"0.05\"/>"
				+ "<dgm:constr type=\"hArH\" for=\"ch\" ptType=\"sibTrans\" refType=\"diam\" op=\"equ\" fact=\"0.1\"/>"
				+ "<dgm:constr type=\"stemThick\" for=\"ch\" ptType=\"sibTrans\" refType=\"diam\" op=\"equ\" fact=\"0.065\"/>"
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:forEach name=\"first\" axis=\"ch\" ptType=\"node\" cnt=\"1\">" + tx("nodeFirstNode", "roundRect", node)
				+ "<dgm:forEach name=\"sib\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\"><dgm:layoutNode name=\"sibTransFirstNode\">"
				+ "<dgm:alg type=\"conn\"><dgm:param type=\"connRout\" val=\"longCurve\"/><dgm:param type=\"begPts\" val=\"midR\"/>"
				+ "<dgm:param type=\"endPts\" val=\"midL\"/><dgm:param type=\"dstNode\" val=\"nodeFirstNode\"/></dgm:alg>"
				+ "<dgm:shape type=\"conn\"/><dgm:presOf axis=\"self\"/><dgm:constrLst><dgm:constr type=\"userA\"/>"
				+ "<dgm:constr type=\"diam\" refType=\"userA\" fact=\"1.01\"/><dgm:constr type=\"begPad\" refType=\"connDist\" fact=\"-0.2\"/>"
				+ "<dgm:constr type=\"endPad\" refType=\"connDist\" fact=\"0.05\"/></dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>"
				+ "</dgm:forEach></dgm:forEach>"
				+ "<dgm:forEach name=\"rest\" axis=\"ch\" ptType=\"node\" st=\"2\">" + tx("nodeFollowingNodes", "roundRect", node) + "</dgm:forEach>"
				+ "</dgm:layoutNode>";
		return def(cycle);
	}

	@Test
	public void aLiteralSibSpIsReadOverTheItemsStatedWidth() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(3), continuousCycle(), 650, 400);
		// 15 mm over the node's 650 pt: the chord between nodes 1.0654 of the node, the ring 172.96 about (325, 243.24),
		// the node 280.88 on the grid (the gallery, all three decks)
		assertBox("first node", named(r, "nodeFirstNode").get(0), 184.56, 0.06, 280.88, 140.44, 0.1);
		assertBox("second node", named(r, "nodeFollowingNodes").get(0), 334.34, 259.50, 280.88, 140.44, 0.1);
	}

	@Test
	public void aLongCurveWithANegativeDiamRunsClockwiseAboutACentreLeftOfItsChord() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(3), continuousCycle(), 650, 400);
		SmartArtLayout.Shape a = named(r, "sibTransFirstNode").get(0);
		// diam -1.01 x the ring's: a circle of 174.68 through the node's midR and midL, its centre below them (the
		// left of the chord from midR to midL), the long way round clockwise; the box 349.37 + stemThick + (hArH -
		// stemThick / 2) = 395.21 on that centre (325, 174.16), not the ring's
		assertEquals("circularArrow", a.preset);
		assertBox("arrow", a, 127.40, -23.44, 395.21, 395.21, 0.1);
		assertAdj("stem", a, 1, 0.05689, 0.0002);
		assertAdj("head", a, 5, 0.05908, 0.0002);
		// wArH 0.05 x the ring's diameter as an angle at 174.68; begPad -0.2 connDist reaches back past midR (at
		// 323.5 degrees) to 305.09; endPad 0.05 stops the tip 4.6 short of midL (216.5), the body 5.67 before that
		assertAdj("head angle", a, 2, 5.675, 0.03);
		assertAdj("start", a, 4, 305.085, 0.05);
		assertAdj("end", a, 3, 206.208, 0.05);
	}

	/**
	 * Segmented Cycle's first wedge and its arrow in a 400 pt square: dummy1a and dummy1b at two points of the wedge's
	 * circle (1 mm squares, as the layout states them), the arrow from one to the other, with the given diam factor and
	 * the given constraints of its own. The dummies are the composite's own ({@code dummiesOwn}) or laid out for the
	 * first node, as Gear's are.
	 */
	private static CTDiagramDefinition wedge(String diamFact, String own, boolean dummiesOwn) throws Exception {
		return wedge(diamFact, own, dummiesOwn, false, false);
	}

	/**
	 * As above; headAtBegin states begSty arr and endSty noArr (the layout's dir rev branch); single puts both dummies
	 * at one point (0.5 w, 0.08 h) with a longCurve, as the one-wedge branch does. The first-node variant also lays out
	 * a hidden sp site presenting the node, as Gear's gearNsrcNode does.
	 */
	private static CTDiagramDefinition wedge(String diamFact, String own, boolean dummiesOwn, boolean headAtBegin, boolean single)
			throws Exception {
		String moveWith = dummiesOwn ? " moveWith=\"wedge1\"" : "";
		String la = single ? "0.5" : "0.5173", ta = single ? "0.08" : "0.07", lb = single ? "0.5" : "0.8811", tb = single ? "0.08" : "0.7";
		String rout = single ? "longCurve" : "curve";
		String sty = headAtBegin || single ? "<dgm:param type=\"begSty\" val=\"arr\"/><dgm:param type=\"endSty\" val=\"noArr\"/>"
				: "<dgm:param type=\"begSty\" val=\"noArr\"/><dgm:param type=\"endSty\" val=\"arr\"/>";
		String mm = "<dgm:constr type=\"w\" val=\"1\"/><dgm:constr type=\"h\" val=\"1\"/>";
		String dummies = "<dgm:layoutNode name=\"dummy1a\"" + moveWith + "><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>" + mm
				+ "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"dummy1b\"" + moveWith + "><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>" + mm
				+ "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>";
		// the composite's children where it states them (no centring: the gallery's three wedges fill it)
		String root = "<dgm:layoutNode name=\"composite\"><dgm:alg type=\"composite\"><dgm:param type=\"horzAlign\" val=\"none\"/>"
				+ "<dgm:param type=\"vertAlign\" val=\"none\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"l\" for=\"ch\" forName=\"wedge1\" refType=\"w\" fact=\"0.0973\"/>"
				+ "<dgm:constr type=\"t\" for=\"ch\" forName=\"wedge1\" refType=\"w\" fact=\"0.07\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"wedge1\" refType=\"w\" fact=\"0.84\"/>"
				+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"wedge1\" refType=\"h\" fact=\"0.84\"/>"
				+ "<dgm:constr type=\"l\" for=\"" + (dummiesOwn ? "ch" : "des") + "\" forName=\"dummy1a\" refType=\"w\" fact=\"" + la + "\"/>"
				+ "<dgm:constr type=\"t\" for=\"" + (dummiesOwn ? "ch" : "des") + "\" forName=\"dummy1a\" refType=\"h\" fact=\"" + ta + "\"/>"
				+ "<dgm:constr type=\"l\" for=\"" + (dummiesOwn ? "ch" : "des") + "\" forName=\"dummy1b\" refType=\"w\" fact=\"" + lb + "\"/>"
				+ "<dgm:constr type=\"t\" for=\"" + (dummiesOwn ? "ch" : "des") + "\" forName=\"dummy1b\" refType=\"h\" fact=\"" + tb + "\"/>"
				// the arrow's h off the wedge's w, as Gear's connector1 is sized off gear1 (0.08 of the composite's w)
				+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"arrowWedge1\" refType=\"w\" refFor=\"ch\" refForName=\"wedge1\" fact=\"0.095238\"/>"
				+ "<dgm:constr type=\"diam\" for=\"ch\" forName=\"arrowWedge1\" refType=\"w\" fact=\"" + diamFact + "\"/>"
				+ "<dgm:constr type=\"l\" for=\"ch\" forName=\"arrowWedge1\" refType=\"w\" fact=\"0.5\"/>"
				+ "<dgm:constr type=\"t\" for=\"ch\" forName=\"arrowWedge1\" refType=\"w\" fact=\"0.5\"/>"
				+ (dummiesOwn ? "" : "<dgm:constr type=\"w\" for=\"ch\" forName=\"item\" refType=\"w\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"item\" refType=\"h\"/>"
						+ "<dgm:constr type=\"l\" for=\"des\" forName=\"site\" refType=\"w\" fact=\"0.3\"/><dgm:constr type=\"t\" for=\"des\" forName=\"site\" refType=\"h\" fact=\"0.3\"/>")
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"wedge1\"><dgm:alg type=\"sp\"/><dgm:shape type=\"pie\"/><dgm:presOf axis=\"ch\" ptType=\"node\" cnt=\"1\"/>"
				+ "<dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ (dummiesOwn ? dummies
						: "<dgm:forEach name=\"first\" axis=\"ch\" ptType=\"node\" cnt=\"1\"><dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\">"
								+ "<dgm:param type=\"horzAlign\" val=\"none\"/><dgm:param type=\"vertAlign\" val=\"none\"/></dgm:alg>"
								+ "<dgm:shape/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/>" + dummies
								+ "<dgm:layoutNode name=\"site\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\" hideGeom=\"1\"/><dgm:presOf axis=\"self\"/>"
								+ "<dgm:constrLst>" + mm + "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode></dgm:layoutNode></dgm:forEach>")
				+ "<dgm:forEach name=\"sib\" axis=\"ch\" ptType=\"sibTrans\" hideLastTrans=\"0\" cnt=\"1\"><dgm:layoutNode name=\"arrowWedge1\">"
				+ "<dgm:alg type=\"conn\"><dgm:param type=\"connRout\" val=\"" + rout + "\"/><dgm:param type=\"srcNode\" val=\"dummy1a\"/>"
				+ "<dgm:param type=\"dstNode\" val=\"dummy1b\"/><dgm:param type=\"begPts\" val=\"tL\"/><dgm:param type=\"endPts\" val=\"tL\"/>"
				+ sty + "</dgm:alg><dgm:shape type=\"conn\"/><dgm:presOf/>"
				+ "<dgm:constrLst><dgm:constr type=\"w\" val=\"1\"/><dgm:constr type=\"begPad\"/><dgm:constr type=\"endPad\"/>" + own
				+ "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode></dgm:forEach></dgm:layoutNode>";
		return def(root);
	}

	/** Segmented Cycle's arrowWedge1 (the gallery, in the composite's own 400 pt square): its box and adjustments */
	private static void assertWedgeArrow(SmartArtLayout.Shape a) {
		assertEquals("circularArrow", a.preset);
		// the circle of 168 through dummy1a (206.92, 28) and dummy1b (352.44, 280), its centre (206.93, 196) on the
		// right of the chord; the box 336 + 19.2 + 22.4 = 377.6 on it
		assertBox("arrow", a, 206.93 - 188.8, 196.0 - 188.8, 377.6, 377.6, 0.05);
		assertAdj("stem", a, 1, 0.05085, 0.0001);
		assertAdj("head", a, 5, 0.05932, 0.0001);
		// from dummy1a straight above the centre, clockwise to dummy1b at 30 degrees, the head (16 pt at 168) out of it
		assertAdj("start", a, 4, 270.0, 0.02);
		assertAdj("head angle", a, 2, 5.459, 0.01);
		assertAdj("end", a, 3, 24.541, 0.03);
	}

	@Test
	public void anArcThroughTwoStatedPointsFoundAmongTheDiagramsOwn() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(3), wedge("0.84", "", true), 400, 400);
		List<SmartArtLayout.Shape> arrows = named(r, "arrowWedge1");
		assertEquals(1, arrows.size());
		assertWedgeArrow(arrows.get(0));
	}

	@Test
	public void anArcsEndsFoundByNameUnderTheSourcesPoint() throws Exception {
		// Gear's gear1srcNode and gear1dstNode: both laid out for the source's point, the destination's having none
		SmartArtLayout.Result r = SmartArtLayout.layout(data(3), wedge("0.84", "", false), 400, 400);
		List<SmartArtLayout.Shape> arrows = named(r, "arrowWedge1");
		assertEquals(1, arrows.size());
		assertWedgeArrow(arrows.get(0));
	}

	@Test
	public void anAncestorsNamedSizeWinsOverTheConnectorsOwnLiteral() throws Exception {
		// Gear's connector1: h 10 mm of its own, 0.1 of gear1's w for it by name; Word's stem is 0.6 of the latter
		SmartArtLayout.Result r = SmartArtLayout.layout(data(3), wedge("0.84", "<dgm:constr type=\"h\" val=\"10\"/>", true), 400, 400);
		assertWedgeArrow(named(r, "arrowWedge1").get(0));
	}

	@Test
	public void aNegativeDiamRunsCounterClockwiseAsALeftCircularArrow() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(3), wedge("-0.84", "", true), 400, 400);
		SmartArtLayout.Shape a = named(r, "arrowWedge1").get(0);
		assertEquals("leftCircularArrow", a.preset);
		// the centre on the left of the chord, mirrored across it: (352.43, 112); from dummy1a at 210 degrees counter-
		// clockwise to dummy1b at 90, the head out of the end: adj3 the tip plus the head
		assertBox("arrow", a, 352.43 - 188.8, 112.0 - 188.8, 377.6, 377.6, 0.05);
		assertAdj("start", a, 4, 210.0, 0.02);
		assertAdj("end", a, 3, 95.459, 0.03);
		assertAdj("head angle", a, 2, 5.459, 0.01);
	}
	@Test
	public void aBlockCycleOfTwoHasNoPlainChordFloor() throws Exception {
		// Word's round cr082-cyc, cy2-blockcount-01: the nodes 0.551 of their width from the centre (the node and its
		// spacer slid apart along the 45 degree chord: half heights over sin 45 plus sibSp, 0.779), under the plain
		// chord's 0.575; the 1D arcs in the ring's 328.3 pt square
		SmartArtLayout.Result r = SmartArtLayout.layout(data(2), blockCycle("0.2", -90), 650, 400);
		List<SmartArtLayout.Shape> nodes = named(r, "node");
		assertEquals(2, nodes.size());
		// within 0.4 pt (the round: 4031 EMU; the plain chord put them 10 pt off)
		assertBox("node 1", nodes.get(0), 11.99, 103.25, 297.71, 193.51, 0.4);
		assertBox("node 2", nodes.get(1), 340.30, 103.25, 297.71, 193.51, 0.4);
		assertBox("arc", named(r, "sibTrans").get(0), 160.85, 35.85, 328.31, 328.31, 0.4);
	}

	@Test
	public void aBlockCycleOfTwelveIsSetByItsSecondPair() throws Exception {
		// cy2-blockcount-06: the second pair (the first spacer to the second node, 22.5 degrees off the horizontal:
		// 0.62 / cos 22.5 + 0.15) sets the ring, 3.15 of the node; a third pair sits nearer than sibSp by that measure,
		// which the slide over every pair (3.375) would not allow
		SmartArtLayout.Result r = SmartArtLayout.layout(data(12), blockCycle("0.2"), 650, 400);
		List<SmartArtLayout.Shape> nodes = named(r, "node");
		assertEquals(12, nodes.size());
		// within a point (the round: 0.95 pt; the ring 0.12 % under Word's 3.1495)
		assertBox("node 1", nodes.get(0), 296.67, 0.30, 56.65, 36.82, 1.0);
		assertBox("node 4", nodes.get(3), 477.97, 181.59, 56.65, 36.82, 1.0);
	}

	@Test
	public void aContinuousCycleOfSevenSlidesItsNodesApart() throws Exception {
		// cy4-continuous-05: box-shaped nodes with no spacer are sibSp apart along the chord too: half widths over
		// cos 25.7 plus the gap, 1.175 of the node for the plain chord's 1.065; the node 129.81 (409/2048 of 650)
		SmartArtLayout.Result r = SmartArtLayout.layout(data(7), continuousCycle(), 650, 400);
		// within 0.3 pt (the round: 3105 EMU; the plain chord put them 11 pt off)
		assertBox("first node", named(r, "nodeFirstNode").get(0), 260.10, 0.17, 129.81, 64.90, 0.3);
		assertBox("second node", named(r, "nodeFollowingNodes").get(0), 397.77, 66.47, 129.81, 64.90, 0.3);
	}

	@Test
	public void anArrowWithItsHeadAtTheBeginRunsTheOtherWay() throws Exception {
		// Segmented Cycle reversed (cy8-rev-04): begSty arr, endSty noArr, the same ends and diam: the arc runs from
		// dummy1b counter-clockwise to dummy1a, a leftCircularArrow about the same centre, adj4 30, the tip at 270
		SmartArtLayout.Result r = SmartArtLayout.layout(data(3), wedge("0.84", "", true, true, false), 400, 400);
		SmartArtLayout.Shape a = named(r, "arrowWedge1").get(0);
		assertEquals("leftCircularArrow", a.preset);
		assertBox("arrow", a, 206.93 - 188.8, 196.0 - 188.8, 377.6, 377.6, 0.05);
		assertAdj("start", a, 4, 30.0, 0.02);
		assertAdj("end", a, 3, 275.459, 0.03);
	}

	@Test
	public void anArcWhoseEndsCoincideRunsAllButAWidthRound() throws Exception {
		// Segmented Cycle's one wedge (cy6-segmented-01): dummy1a and dummy1b both at (0.5 w, 0.08 h), a longCurve with
		// the head at the begin: Word's circle of 168 passes through the point and a point one dummy's width (1 mm) to
		// its right, its centre (201.42, 199.99) below them; the arrow runs clockwise from the right point (270.48) all
		// but that width round to the tip at the left (269.52)
		SmartArtLayout.Result r = SmartArtLayout.layout(data(1), wedge("0.84", "", true, false, true), 400, 400);
		SmartArtLayout.Shape a = named(r, "arrowWedge1").get(0);
		assertEquals("circularArrow", a.preset);
		assertBox("arrow", a, 201.417 - 188.8, 199.994 - 188.8, 377.6, 377.6, 0.05);
		assertAdj("start", a, 4, 270.483, 0.02);
		assertAdj("end", a, 3, 264.058, 0.03);
	}

	@Test
	public void aHiddenSpWithTextIsNoShape() throws Exception {
		// Gear's gear1srcNode and gear1dstNode (hideGeom rects presenting the node): Word caches none (cy7-gear, the gallery)
		SmartArtLayout.Result r = SmartArtLayout.layout(data(3), wedge("0.84", "", false), 400, 400);
		assertEquals(0, named(r, "site").size());
		assertEquals(1, named(r, "arrowWedge1").size());
	}
}
