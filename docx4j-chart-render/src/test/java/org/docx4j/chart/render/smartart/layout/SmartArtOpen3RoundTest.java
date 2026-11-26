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
 * The rules Word's round cr082-open3 settled (CR-082 phase 8, the eleventh step; phase8-findings.md section 16): a
 * composite child placed by its r or b moves by its rOff or bOff (U42); a nested composite centres the hand-scaled
 * content of a child group aligning nothing (U37); a hand scale on a row its custom text grew
 * scales the grown row whole (U41). Synthetic layouts shaped like Cycle Matrix's and Vertical Bullet List's.
 */
public class SmartArtOpen3RoundTest {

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

	// ---- U42: rOff and bOff

	@Test
	public void aChildPlacedByItsRightOrBottomMovesByItsOffset() throws Exception {
		// Cycle Matrix's circle, round cr082-open3 r05-01 to -09: quadrant1 at r = 0.5w, rOff = -0.01w and b = 0.5h, bOff =
		// -0.01h sits at (147.80, 22.80) in a 400 pt circle at x 125, 4 pt left and up of r and b alone; quadrant3 by its l
		// and t with lOff and tOff at (329.00, 204.00), the gap between them 8 pt
		String circle = "<dgm:layoutNode name=\"circle\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"q1\" refType=\"w\" fact=\"0.433\"") + constr("type=\"h\" for=\"ch\" forName=\"q1\" refType=\"h\" fact=\"0.433\"")
				+ constr("type=\"b\" for=\"ch\" forName=\"q1\" refType=\"h\" fact=\"0.5\"") + constr("type=\"bOff\" for=\"ch\" forName=\"q1\" refType=\"h\" fact=\"-0.01\"")
				+ constr("type=\"r\" for=\"ch\" forName=\"q1\" refType=\"w\" fact=\"0.5\"") + constr("type=\"rOff\" for=\"ch\" forName=\"q1\" refType=\"w\" fact=\"-0.01\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"q3\" refType=\"w\" fact=\"0.433\"") + constr("type=\"h\" for=\"ch\" forName=\"q3\" refType=\"h\" fact=\"0.433\"")
				+ constr("type=\"t\" for=\"ch\" forName=\"q3\" refType=\"h\" fact=\"0.5\"") + constr("type=\"tOff\" for=\"ch\" forName=\"q3\" refType=\"h\" fact=\"0.01\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"q3\" refType=\"w\" fact=\"0.5\"") + constr("type=\"lOff\" for=\"ch\" forName=\"q3\" refType=\"w\" fact=\"0.01\"")
				+ "</dgm:constrLst><dgm:ruleLst/>" + sp("q1", "pieWedge", "") + sp("q3", "pieWedge", "") + "</dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data("", null, 0, node("a", "0")), def(circle), 400, 400);
		SmartArtLayout.Shape q1 = named(r, "q1").get(0), q3 = named(r, "q3").get(0);
		assertEquals(173.2, q1.w, 1e-6);
		assertEquals(22.8, q1.x, 1e-6);
		assertEquals(22.8, q1.y, 1e-6);
		assertEquals(204.0, q3.x, 1e-6);
		assertEquals(204.0, q3.y, 1e-6);
	}

	// ---- U37: a nested composite's content, hand-scaled in a group aligning nothing

	/** Cycle Matrix's children composite: a group aligning nothing holding the box, and a placeholder the whole composite. */
	private static SmartArtLayout.Result children(String presPts, boolean groupAtRight) throws Exception {
		String group = "<dgm:layoutNode name=\"grp\"><dgm:alg type=\"composite\"><dgm:param type=\"horzAlign\" val=\"none\"/>"
				+ "<dgm:param type=\"vertAlign\" val=\"none\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"box\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"box\" refType=\"h\"")
				+ "</dgm:constrLst><dgm:ruleLst/>" + sp("box", "roundRect", "") + "</dgm:layoutNode>";
		String inner = "<dgm:layoutNode name=\"inner\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"grp\" refType=\"w\" fact=\"0.38\"") + constr("type=\"h\" for=\"ch\" forName=\"grp\" refType=\"h\" fact=\"0.32\"")
				+ (groupAtRight ? constr("type=\"r\" for=\"ch\" forName=\"grp\" refType=\"w\"") : constr("type=\"l\" for=\"ch\" forName=\"grp\""))
				+ constr("type=\"t\" for=\"ch\" forName=\"grp\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"ph\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"ph\" refType=\"h\"")
				+ "</dgm:constrLst><dgm:ruleLst/>" + group
				+ "<dgm:layoutNode name=\"ph\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "</dgm:layoutNode>";
		String root = "<dgm:layoutNode name=\"root\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"l\" for=\"ch\" forName=\"inner\" refType=\"w\" fact=\"0.1\"") + constr("type=\"w\" for=\"ch\" forName=\"inner\" refType=\"w\" fact=\"0.8\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"inner\" refType=\"h\"")
				+ "</dgm:constrLst><dgm:ruleLst/>" + inner + "</dgm:layoutNode>";
		return SmartArtLayout.layout(data(presPts, null, 0, node("a", "0")), def(root), 650, 400);
	}

	@Test
	public void aNestedCompositeCentresTheScaledContentOfAGroupAligningNothing() throws Exception {
		// Cycle Matrix, round cr082-open3 r05-12: child1 (197.60 wide at x 65, in child1group aligning nothing, in the
		// children composite 520 wide at x 65) at custScaleX 150 %: 296.40 wide at 40.30, the content past the composite's
		// left centred with the placeholder (24.70 right); r05-13: child3 at the right past it, everything 24.70 left
		SmartArtLayout.Shape plain = named(children("", false), "box").get(0);
		assertEquals(65.0, plain.x, 1e-6);
		assertEquals(197.6, plain.w, 1e-6);
		SmartArtLayout.Shape box = named(children(pres("0", "box", "custScaleX=\"150000\""), false), "box").get(0);
		assertEquals(296.4, box.w, 1e-6);
		assertEquals(40.3, box.x, 1e-6);
		SmartArtLayout.Shape right = named(children(pres("0", "box", "custScaleX=\"150000\""), true), "box").get(0);
		assertEquals(650 - 40.3 - 296.4, right.x, 1e-6);
	}

	// ---- U41: a custom-text row's growth and its hand scale

	/** Vertical Bullet List's column, as SmartArtOpen2RoundTest has it, the parent rows growing to their text. */
	private static SmartArtLayout.Result column(String presPts, List<String> custom, int customSz) throws Exception {
		String column = "<dgm:layoutNode name=\"linear\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"parentText\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"parentText\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"parentText\" fact=\"1.5\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"childText\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"childText\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"parentText\" fact=\"1.5\"")
				+ constr("type=\"primFontSz\" for=\"ch\" forName=\"parentText\" op=\"equ\" val=\"65\"")
				+ constr("type=\"primFontSz\" for=\"ch\" forName=\"childText\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"parentText\" op=\"equ\"")
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"primFontSz\" for=\"ch\" forName=\"parentText\" val=\"5\" fact=\"NaN\" max=\"NaN\"/>"
				+ "<dgm:rule type=\"h\" for=\"ch\" forName=\"parentText\" val=\"INF\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>"
				+ "<dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"parentText\"><dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ constr("type=\"tMarg\" refType=\"primFontSz\" fact=\"0.3\"") + constr("type=\"bMarg\" refType=\"primFontSz\" fact=\"0.3\"")
				+ "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:forEach name=\"kids\" axis=\"ch\" ptType=\"node\"><dgm:layoutNode name=\"childText\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/>"
				+ "<dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach>"
				+ "</dgm:forEach></dgm:layoutNode>";
		String[][] nodes = { node("a", "0"), node("ak", "a"), node("b", "0"), node("bk", "b"), node("c", "0") };
		return SmartArtLayout.layout(data(presPts, custom, customSz, nodes), def(column), 650, 400, MEASURE);
	}

	@Test
	public void aHandScaleOnACustomRowScalesTheRowItsTextGrew() throws Exception {
		// Vertical Bullet List, round cr082-open3 r04-02: the parents custom at 60 pt (text taller than any row the search
		// gives) in rows of 114.24; r04-04: the first parentText at custScaleY 70 % 79.97 tall, 0.7 of the grown row, not
		// grown again to hold its text, and the children at 24 pt for 16 in the room it frees
		List<String> parents = java.util.Arrays.asList("a", "b", "c");
		SmartArtLayout.Result r = column("", parents, 6000);
		List<SmartArtLayout.Shape> rows = named(r, "parentText");
		assertEquals(60.0, rows.get(0).firstParagraphPt, 1e-9);
		double grown = rows.get(0).h;
		assertTrue(grown > 100);
		SmartArtLayout.Result s = column(pres("a", "parentText", "custScaleY=\"70000\""), parents, 6000);
		List<SmartArtLayout.Shape> scaled = named(s, "parentText");
		assertEquals(grown * 0.7, scaled.get(0).h, 1e-3);
		assertEquals(grown, scaled.get(1).h, 1e-3);
		assertTrue(named(s, "childText").get(0).fontPt > named(r, "childText").get(0).fontPt);
	}
}
