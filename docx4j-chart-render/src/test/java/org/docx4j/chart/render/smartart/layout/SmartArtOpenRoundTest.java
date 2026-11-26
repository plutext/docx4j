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
import org.docx4j.dml.CTRegularTextRun;
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.junit.Test;

/**
 * CR-082 phase 8, ninth step: Word's round cr082-open (phase8-findings.md section 14), the eighth step's open questions
 * settled: each test pins a rule with the round's numbers on a layout of the measured layout's shape, and fails on the
 * engine before the step (f09b269de).
 */
public class SmartArtOpenRoundTest {

	private static final String NS = "xmlns:dgm=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"";

	private static final SmartArtLayout.TextMeasure MEASURE = DiagramTextMeasures
			.of(ChartFonts.of("Aptos Display", "Aptos", null), ThemeColors.of((org.docx4j.dml.Theme) null));

	private static String[] node(String id, String parent) {
		return new String[] { id, parent };
	}

	/** A data model of nodes (id, parent id; text the id, or custom at 13 pt where listed), with presentation points. */
	private static CTDataModel data(String presPts, List<String> custom, String[]... nodes) throws Exception {
		StringBuilder pts = new StringBuilder(presPts).append("<dgm:pt modelId=\"0\" type=\"doc\"><dgm:prSet/><dgm:spPr/>"
				+ "<dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></dgm:t></dgm:pt>");
		StringBuilder cxns = new StringBuilder();
		java.util.Map<String, Integer> ord = new java.util.HashMap<>();
		for (String[] n : nodes) {
			boolean cust = custom != null && custom.contains(n[0]);
			pts.append("<dgm:pt modelId=\"").append(n[0]).append("\"><dgm:prSet").append(cust ? " custT=\"1\"" : "")
					.append("/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-US\"")
					.append(cust ? " sz=\"1300\"" : "").append("/><a:t>").append(n[0]).append("</a:t></a:r></a:p></dgm:t></dgm:pt>");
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

	private static SmartArtLayout.Result layout(String root, String presPts, String[]... nodes) throws Exception {
		return SmartArtLayout.layout(data(presPts, null, nodes), def(root), 650, 400);
	}

	// ---- U25: custRadScaleInc on a ring with spacers

	/** Basic Radial's shape with arcs between the spokes (Radial Cycle's blockArcs), as SmartArtHandEditsTest has it. */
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
		return SmartArtLayout.layout(data(presPts, null, node("h", "0"), node("a", "h"), node("b", "h"), node("c", "h")), def(layout), 650, 400);
	}

	private static double angle(SmartArtLayout.Shape hub, SmartArtLayout.Shape s) {
		return Math.toDegrees(Math.atan2(s.y + s.h / 2 - (hub.y + hub.h / 2), s.x + s.w / 2 - (hub.x + hub.w / 2)));
	}

	@Test
	public void incTurnsAThirdOfTheStepWhereSpacersTakePositions() throws Exception {
		// Radial Cycle, op01-02 to -04, -09, -10, -13, -14; Text Cycle op02 the same: custRadScaleInc 10 % turns the node
		// 4.0 degrees at three nodes (a third of the 120 degree step; half of it, 6, on Basic Radial's plain ring), 20 %
		// 8.0, -20 % -8.0; 3.0 and 2.4 at four and five nodes
		SmartArtLayout.Result plain = radial("");
		SmartArtLayout.Shape hub0 = named(plain, "centerShape").get(0), top0 = named(plain, "node").get(0);
		assertEquals(-90, angle(hub0, top0), 1e-6);
		SmartArtLayout.Result r = radial(pres("a", "node", "custRadScaleInc=\"10000\""));
		SmartArtLayout.Shape hub = named(r, "centerShape").get(0), top = named(r, "node").get(0);
		assertEquals(-86, angle(hub, top), 1e-6);
		SmartArtLayout.Result back = radial(pres("a", "node", "custRadScaleInc=\"-20000\""));
		assertEquals(-98, angle(named(back, "centerShape").get(0), named(back, "node").get(0)), 1e-6);
	}

	// ---- U26: a root composite's child that doesn't align its own content counts in full

	/** Upward Arrow's shape: an arrow the frame's size beside a composite the frame's size, aligning its text or not. */
	private static String upward(boolean aligns) {
		return "<dgm:layoutNode name=\"arrowDiagram\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"l\" for=\"ch\" forName=\"arrow\"") + constr("type=\"t\" for=\"ch\" forName=\"arrow\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"arrow\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"arrow\" refType=\"h\"")
				+ constr("type=\"ctrX\" for=\"ch\" forName=\"group\" refType=\"w\" fact=\"0.5\"") + constr("type=\"ctrY\" for=\"ch\" forName=\"group\" refType=\"h\" fact=\"0.5\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"group\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"group\" refType=\"h\"")
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"arrow\"><dgm:alg type=\"sp\"/><dgm:shape type=\"swooshArrow\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"group\"><dgm:alg type=\"composite\">"
				+ (aligns ? "" : "<dgm:param type=\"vertAlign\" val=\"none\"/><dgm:param type=\"horzAlign\" val=\"none\"/>")
				+ "</dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"l\" for=\"ch\" forName=\"bg\"") + constr("type=\"t\" for=\"ch\" forName=\"bg\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"bg\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"bg\" refType=\"h\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"textBox\" refType=\"w\" fact=\"0.6\"") + constr("type=\"t\" for=\"ch\" forName=\"textBox\" refType=\"h\" fact=\"0.3\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"textBox\" refType=\"w\" fact=\"0.3\"") + constr("type=\"h\" for=\"ch\" forName=\"textBox\" refType=\"h\" fact=\"0.7\"")
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"bg\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"textBox\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "</dgm:layoutNode></dgm:layoutNode>";
	}

	@Test
	public void contentPastTheFrameCentresTheDrawingWhereTheChildAlignsNothing() throws Exception {
		// op03-02: arrowDiagram3 (horzAlign and vertAlign none) with its last text box at custScaleX 200 %, 11 pt past the
		// frame's right: Word moves everything 8 pt left (the arrow 5 to -3). Here the text box, 0.6..0.9 of the frame,
		// doubles about its centre to 0.45..1.05: 32.5 pt past the right, everything 16.25 left
		SmartArtLayout.Result r = layout(upward(false), pres("0", "textBox", "custScaleX=\"200000\""), node("a", "0"));
		assertEquals(-16.25, named(r, "arrow").get(0).x, 1e-6);
		assertEquals(0.45 * 650 - 16.25, named(r, "textBox").get(0).x, 1e-6);
		assertEquals(390, named(r, "textBox").get(0).w, 1e-6);
	}

	@Test
	public void contentPastTheBoxOfAnAligningChildMovesNothing() throws Exception {
		// op04-02 to -04 (Titled Matrix, its matrix composite aligning its tiles): a tile 120 % past the frame moves nothing
		SmartArtLayout.Result r = layout(upward(true), pres("0", "textBox", "custScaleX=\"200000\""), node("a", "0"));
		assertEquals(0, named(r, "arrow").get(0).x, 1e-6);
	}

	// ---- U27: a curved connector's hand edits

	/** Segmented Cycle's shape in small: two dummies of a node and a curved arrow of the stated diameter between them. */
	private static final String WEDGES = "<dgm:layoutNode name=\"compositeShape\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
			+ constr("type=\"l\" for=\"ch\" forName=\"dummyA\" refType=\"w\" fact=\"0.5\"") + constr("type=\"t\" for=\"ch\" forName=\"dummyA\" refType=\"h\" fact=\"0.1\"")
			+ constr("type=\"w\" for=\"ch\" forName=\"dummyA\" val=\"2\"") + constr("type=\"h\" for=\"ch\" forName=\"dummyA\" val=\"2\"")
			+ constr("type=\"l\" for=\"ch\" forName=\"dummyB\" refType=\"w\" fact=\"0.8\"") + constr("type=\"t\" for=\"ch\" forName=\"dummyB\" refType=\"h\" fact=\"0.6\"")
			+ constr("type=\"w\" for=\"ch\" forName=\"dummyB\" val=\"2\"") + constr("type=\"h\" for=\"ch\" forName=\"dummyB\" val=\"2\"")
			+ constr("type=\"h\" for=\"ch\" forName=\"wedge\" refType=\"w\" fact=\"0.08\"") + constr("type=\"diam\" for=\"ch\" forName=\"wedge\" refType=\"w\" fact=\"0.84\"")
			+ constr("type=\"l\" for=\"ch\" forName=\"wedge\" refType=\"w\" fact=\"0.5\"") + constr("type=\"t\" for=\"ch\" forName=\"wedge\" refType=\"w\" fact=\"0.5\"")
			+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"n\" axis=\"ch\" ptType=\"node\" cnt=\"1\">"
			+ "<dgm:layoutNode name=\"dummyA\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
			+ "<dgm:layoutNode name=\"dummyB\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
			+ "<dgm:forEach name=\"s\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\">"
			+ "<dgm:layoutNode name=\"wedge\"><dgm:alg type=\"conn\"><dgm:param type=\"connRout\" val=\"curve\"/>"
			+ "<dgm:param type=\"srcNode\" val=\"dummyA\"/><dgm:param type=\"dstNode\" val=\"dummyB\"/>"
			+ "<dgm:param type=\"begPts\" val=\"tL\"/><dgm:param type=\"endPts\" val=\"tL\"/>"
			+ "<dgm:param type=\"begSty\" val=\"noArr\"/><dgm:param type=\"endSty\" val=\"arr\"/></dgm:alg>"
			+ "<dgm:shape type=\"conn\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
			+ "</dgm:forEach></dgm:forEach></dgm:layoutNode>";

	@Test
	public void curvedConnectorScaledAboutItsCentreAndMovedByItsOwnSize() throws Exception {
		// op05-04 to -06 (arrowWedge1 at custScaleY 90, 110, 150 %: 339.84, 415.36, 566.40 tall for 377.60, centred where it
		// was, the stem and head as they were), -07 (custScaleX 70 %: 264.32 wide), -08 and -10 (custLinFactNeighborX
		// 100 %: the box's centre held at the frame's right; custLinFactX 50 %: 188.80 right, its own half width)
		SmartArtLayout.Result plain = layout(WEDGES, "", node("a", "0"), node("b", "0"));
		SmartArtLayout.Shape was = named(plain, "wedge").get(0);
		assertTrue("routed as an arc", was.w > 100 && Math.abs(was.w - was.h) < 1e-6);
		SmartArtLayout.Shape tall = named(layout(WEDGES, pres("sa", "wedge", "custScaleY=\"150000\""), node("a", "0"), node("b", "0")), "wedge").get(0);
		assertEquals(was.w, tall.w, 1e-6);
		assertEquals(1.5 * was.h, tall.h, 1e-6);
		assertEquals(was.y + was.h / 2, tall.y + tall.h / 2, 1e-6);
		// 200 % of its width would take the centre past the frame: held at its right edge
		SmartArtLayout.Shape right = named(layout(WEDGES, pres("sa", "wedge", "custLinFactNeighborX=\"200000\""), node("a", "0"), node("b", "0")), "wedge").get(0);
		assertTrue(was.x + was.w / 2 + 2 * was.w > 650);
		assertEquals(650, right.x + right.w / 2, 1e-6);
		assertEquals(was.y, right.y, 1e-6);
		SmartArtLayout.Shape half = named(layout(WEDGES, pres("sa", "wedge", "custLinFactX=\"50000\""), node("a", "0"), node("b", "0")), "wedge").get(0);
		assertEquals(was.x + was.w / 2, half.x, 1e-6);
	}

	// ---- U28: a shape custom by any of its points

	@Test
	public void childCustomMakesTheShapeCustom() throws Exception {
		// op06-07: Framed Text Picture's child at 9 pt custom and its node not: the node's paragraph at 36 (not fitted: the
		// others were 30 fitted), the shape custom
		String list = "<dgm:layoutNode name=\"root\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"text\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"text\" refType=\"h\" fact=\"0.3\"")
				+ constr("type=\"primFontSz\" for=\"ch\" forName=\"text\" op=\"equ\" val=\"65\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"text\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"desOrSelf\" ptType=\"node\"/>"
				+ "<dgm:constrLst/><dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst></dgm:layoutNode>"
				+ "</dgm:forEach></dgm:layoutNode>";
		String[][] nodes = { node("a", "0"), node("ak", "a"), node("b", "0"), node("bk", "b") };
		SmartArtLayout.Result r = SmartArtLayout.layout(data("", java.util.Arrays.asList("ak"), nodes), def(list), 650, 400, MEASURE);
		SmartArtLayout.Shape first = named(r, "text").get(0);
		assertTrue(first.customText);
		assertEquals(36.0, first.firstParagraphPt, 1e-9);
		List<CTTextParagraph> paras = first.textBody.getP();
		assertEquals(3600, sz(paras.get(0)));
		assertEquals(1300, sz(paras.get(1)));
	}

	private static int sz(CTTextParagraph p) {
		for (Object o : p.getEGTextRun()) {
			Object v = o instanceof jakarta.xml.bind.JAXBElement ? ((jakarta.xml.bind.JAXBElement<?>) o).getValue() : o;
			if (v instanceof CTRegularTextRun) {
				return ((CTRegularTextRun) v).getRPr().getSz();
			}
		}
		throw new AssertionError("no run");
	}

	// ---- U32: a short line in a revDir snake

	@Test
	public void shortLineInARevDirSnakeHugsTheFarEnd() throws Exception {
		// op12-02 (Basic Bending Process, revDir, no off): the first node at custScaleX 150 % no longer fits beside the
		// second; alone on the first line it sits at the grid's right (250.07..624.74, where the second node ends on the
		// reversed line below), not at the left
		String snake = "<dgm:layoutNode name=\"Name0\"><dgm:alg type=\"snake\"><dgm:param type=\"grDir\" val=\"tL\"/><dgm:param type=\"flowDir\" val=\"row\"/>"
				+ "<dgm:param type=\"contDir\" val=\"revDir\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\" fact=\"0.45\"") + constr("type=\"h\" for=\"ch\" forName=\"node\" refType=\"h\" fact=\"0.35\"")
				+ constr("type=\"sp\" refType=\"w\" fact=\"0.1\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"node\"><dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "</dgm:forEach></dgm:layoutNode>";
		String[][] nodes = { node("a", "0"), node("b", "0"), node("c", "0") };
		SmartArtLayout.Result r = layout(snake, pres("a", "node", "custScaleX=\"150000\""), nodes);
		List<SmartArtLayout.Shape> cells = named(r, "node");
		String got = "cells " + cells.get(0).x + "," + cells.get(0).y + "," + cells.get(0).w + " | " + cells.get(1).x + "," + cells.get(1).y + ","
				+ cells.get(1).w + " | " + cells.get(2).x + "," + cells.get(2).y;
		assertEquals(got, 1.5 * cells.get(1).w, cells.get(0).w, 1e-6);
		assertTrue("alone on the first line: " + got, cells.get(1).y > cells.get(0).y + 1);
		assertEquals("at the far end, where the reversed line below starts", cells.get(1).x + cells.get(1).w, cells.get(0).x + cells.get(0).w, 1e-6);
		assertTrue(cells.get(2).x < cells.get(1).x);
	}

	// ---- U31: a part scaled across the run thickens its child

	@Test
	public void partScaledAcrossTheRunGrowsTheBand() throws Exception {
		// op11-02 to -04 (Process List, vertAlign mid): the first header at custScaleY 150 %: its column 74.27 tall at the
		// top, the run's band grown and everything centred again, 12.38 pt up; at 200 % 24.76; the first child at 150 %
		// the same
		String plist = "<dgm:layoutNode name=\"Name0\"><dgm:alg type=\"lin\"><dgm:param type=\"vertAlign\" val=\"mid\"/><dgm:param type=\"nodeVertAlign\" val=\"t\"/></dgm:alg>"
				+ "<dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"h\" for=\"des\" forName=\"header\" refType=\"h\"")
				+ constr("type=\"w\" for=\"des\" forName=\"header\" refType=\"h\" refFor=\"des\" refForName=\"header\" op=\"equ\" fact=\"4\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"hSp\" refType=\"w\" refFor=\"des\" refForName=\"header\" op=\"equ\" fact=\"0.14\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"vertFlow\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/><dgm:param type=\"nodeHorzAlign\" val=\"ctr\"/></dgm:alg>"
				+ "<dgm:shape/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"header\"><dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "</dgm:layoutNode>"
				+ "<dgm:choose name=\"sp\"><dgm:if name=\"more\" axis=\"self\" ptType=\"node\" func=\"revPos\" op=\"gte\" val=\"2\">"
				+ "<dgm:layoutNode name=\"hSp\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "</dgm:if><dgm:else name=\"last\"/></dgm:choose></dgm:forEach></dgm:layoutNode>";
		String[][] nodes = { node("a", "0"), node("b", "0"), node("c", "0") };
		SmartArtLayout.Result plain = layout(plist, "", nodes);
		SmartArtLayout.Result r = layout(plist, pres("a", "header", "custScaleY=\"150000\""), nodes);
		List<SmartArtLayout.Shape> was = named(plain, "header"), headers = named(r, "header");
		double h = was.get(1).h;
		assertEquals(h, headers.get(1).h, 1e-6);
		assertEquals(1.5 * h, headers.get(0).h, 1e-6);
		// the band half the growth taller, centred: every header's top a quarter of a header up
		assertEquals(was.get(1).y - 0.25 * h, headers.get(1).y, 1e-6);
		assertEquals(was.get(2).y - 0.25 * h, headers.get(2).y, 1e-6);
		assertEquals(headers.get(1).y, headers.get(0).y, 1e-6);
	}

	// ---- U30: a text scaled past the frame across the run

	@Test
	public void textScaledPastTheFrameTakesTheSearchToItsFloor() throws Exception {
		// op09-06 and -07 (Vertical Bullet List, parentText at custScaleX 101 % and 120 %; round cr082-edit vList2-04 at
		// 150 %): the search fits at no size and settles on its floor, 5 pt (46 unedited)
		String column = "<dgm:layoutNode name=\"linear\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"parentText\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"parentText\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"parentText\" fact=\"1.5\"")
				+ constr("type=\"primFontSz\" for=\"ch\" forName=\"parentText\" op=\"equ\" val=\"65\"")
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"primFontSz\" for=\"ch\" forName=\"parentText\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>"
				+ "<dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"parentText\"><dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ constr("type=\"tMarg\" refType=\"primFontSz\" fact=\"0.3\"") + constr("type=\"bMarg\" refType=\"primFontSz\" fact=\"0.3\"")
				+ "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode></dgm:forEach></dgm:layoutNode>";
		String[][] nodes = { node("a", "0"), node("b", "0"), node("c", "0") };
		SmartArtLayout.Result plain = SmartArtLayout.layout(data("", null, nodes), def(column), 650, 400, MEASURE);
		SmartArtLayout.Result r = SmartArtLayout.layout(data(pres("a", "parentText", "custScaleX=\"101000\""), null, nodes), def(column), 650, 400, MEASURE);
		Integer plainPt = named(plain, "parentText").get(0).fontPt, pt = named(r, "parentText").get(0).fontPt;
		assertTrue("unedited " + plainPt + " edited " + pt, plainPt != null && plainPt > 20);
		assertEquals("unedited " + plainPt, 5, (int) pt);
		// its box held to the frame
		assertEquals(650, named(r, "parentText").get(0).w, 1e-6);
	}
}
