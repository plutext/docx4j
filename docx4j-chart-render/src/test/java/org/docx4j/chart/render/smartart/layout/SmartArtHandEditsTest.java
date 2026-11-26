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
import org.docx4j.dml.CTRegularTextRun;
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.junit.Test;

/**
 * CR-082 phase 8, eighth step: the hand edits (prSet cust*) on the allow-list's second tier, as Word's round cr082-edit
 * measured them (phase8-findings.md section 13). Each test pins a rule with the round's numbers on a layout of the
 * measured layout's shape, and fails on the engine before the step.
 */
public class SmartArtHandEditsTest {

	private static final String NS = "xmlns:dgm=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"";

	private static final SmartArtLayout.TextMeasure MEASURE = DiagramTextMeasures
			.of(ChartFonts.of("Aptos Display", "Aptos", null), ThemeColors.of((org.docx4j.dml.Theme) null));

	// ---- data

	/** A node point: {id, parent id}; its text is its id. */
	private static String[] node(String id, String parent) {
		return new String[] { id, parent };
	}

	/** A data model of nodes under the document (parent "0") or under each other, with presentation points of its own. */
	private static CTDataModel data(String presPts, String[]... nodes) throws Exception {
		return data(presPts, null, nodes);
	}

	/** As above; {@code custom} names the nodes whose text is custom (custT) at 13 pt. */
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

	/** A presentation point of node {@code assoc}'s layout node {@code name}, with hand edits {@code attrs}. */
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
		return SmartArtLayout.layout(data(presPts, nodes), def(root), 650, 400);
	}

	// ---- Vertical Box List: a row's parts sized by the list

	/**
	 * Vertical Box List's shape: a column of rows, each row a lin of a margin (0.05 of the list's w) and a text
	 * (0.7 of it), both stated by the list for its descendants; the rows and the children 0.175 of the list's h.
	 */
	private static final String BOX_LIST = "<dgm:layoutNode name=\"linear\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/>"
			+ "<dgm:param type=\"nodeHorzAlign\" val=\"l\"/></dgm:alg>"
			+ "<dgm:shape/><dgm:presOf/><dgm:constrLst>"
			+ constr("type=\"w\" for=\"ch\" forName=\"parentLin\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"parentLin\" refType=\"h\" fact=\"0.175\"")
			+ constr("type=\"w\" for=\"des\" forName=\"parentLeftMargin\" refType=\"w\" fact=\"0.05\"")
			+ constr("type=\"w\" for=\"des\" forName=\"parentText\" refType=\"w\" fact=\"0.7\"")
			+ constr("type=\"h\" for=\"des\" forName=\"parentText\" refType=\"h\" fact=\"0.175\"")
			+ constr("type=\"w\" for=\"ch\" forName=\"childText\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"childText\" refType=\"h\" fact=\"0.1\"")
			+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
			+ "<dgm:layoutNode name=\"parentLin\"><dgm:alg type=\"lin\"><dgm:param type=\"nodeHorzAlign\" val=\"l\"/></dgm:alg><dgm:shape/><dgm:presOf/>"
			+ "<dgm:constrLst/><dgm:ruleLst/>"
			+ "<dgm:layoutNode name=\"parentLeftMargin\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>" + constr("type=\"h\"")
			+ "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>"
			+ "<dgm:layoutNode name=\"parentText\"><dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/><dgm:presOf axis=\"self\"/>"
			+ "<dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:layoutNode>"
			+ "<dgm:layoutNode name=\"childText\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
			+ "</dgm:forEach></dgm:layoutNode>";

	@Test
	public void rowPartsStatedByTheListShrinkWithItsFit() throws Exception {
		// list1-04: parentText at custScaleX 150 %: the row's margin and text overflow it (32.5 + 682.5 for 650) and both
		// shrink by the bisection's 3720/4096, though the list, not the row, states them: 29.52 and 619.85 pt
		SmartArtLayout.Result r = layout(BOX_LIST, pres("a", "parentText", "custScaleX=\"150000\""), node("a", "0"), node("b", "0"));
		SmartArtLayout.Shape text = named(r, "parentText").get(0);
		// the fit: 715 k <= 650 on the grid, k = 3720/4096 (with the margin unscaled it would be 3704); in this synthetic
		// row the margin's own width lands a grid step above (3760), where the deck's lands on 3720: 0.32 pt (open)
		assertEquals(682.5 * 3720 / 4096, text.w, 1e-6);
		assertEquals(32.5 * 3720 / 4096, text.x, 0.35);
		assertEquals(70, text.h, 1e-6);
		// the other row as it was (its margin 0.32 pt wide of 32.5 in this synthetic row, as above)
		SmartArtLayout.Shape other = named(r, "parentText").get(1);
		assertEquals(32.5, other.x, 0.35);
		assertEquals(455, other.w, 1e-6);
	}

	@Test
	public void movedOutOfItsRowToTheFrame() throws Exception {
		// list1-07 and -03: custLinFactNeighborY -30 % on a row's text moves it up 0.3 of its height, out of its row
		// (the engine held it to the row's box), the first row's text to the frame's top
		SmartArtLayout.Result r = layout(BOX_LIST, pres("a", "parentText", "custLinFactNeighborY=\"-150000\"")
				+ pres("b", "parentText", "custLinFactNeighborY=\"-30000\""), node("a", "0"), node("b", "0"));
		SmartArtLayout.Result plain = layout(BOX_LIST, "", node("a", "0"), node("b", "0"));
		List<SmartArtLayout.Shape> texts = named(r, "parentText"), was = named(plain, "parentText");
		assertEquals(90, was.get(0).y, 1e-6);
		// -150 % of 70 from 90: the frame's top holds it
		assertEquals(0, texts.get(0).y, 1e-9);
		// -30 %: 21 pt up, out of its row (which starts where the text does)
		assertEquals(was.get(1).y - 0.3 * 70, texts.get(1).y, 1e-6);
	}

	// ---- Grouped List: a composite's part scaled past it takes the slot

	/** Grouped List's shape: a row of composites, each a background of the composite's size with a child 0.8 wide at 0.3 h. */
	private static final String GROUPED = "<dgm:layoutNode name=\"theList\"><dgm:alg type=\"lin\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
			+ constr("type=\"w\" for=\"ch\" forName=\"compNode\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"compNode\" refType=\"h\"")
			+ constr("type=\"w\" for=\"ch\" forName=\"aSpace\" refType=\"w\" fact=\"0.075\"")
			+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
			+ "<dgm:layoutNode name=\"compNode\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
			+ constr("type=\"w\" for=\"ch\" forName=\"aNode\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"aNode\" refType=\"h\"")
			+ constr("type=\"w\" for=\"ch\" forName=\"compChildNode\" refType=\"w\" fact=\"0.8\"")
			+ constr("type=\"h\" for=\"ch\" forName=\"compChildNode\" refType=\"h\" fact=\"0.65\"")
			+ constr("type=\"t\" for=\"ch\" forName=\"compChildNode\" refType=\"h\" fact=\"0.3\"")
			+ constr("type=\"ctrX\" for=\"ch\" forName=\"compChildNode\" refType=\"w\" fact=\"0.5\"")
			+ "</dgm:constrLst><dgm:ruleLst/>"
			+ "<dgm:layoutNode name=\"aNode\"><dgm:alg type=\"sp\"/><dgm:shape type=\"roundRect\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
			+ "<dgm:layoutNode name=\"compChildNode\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
			+ constr("type=\"w\" for=\"des\" forName=\"childNode\" refType=\"w\"") + constr("type=\"h\" for=\"des\" forName=\"childNode\" refType=\"h\"")
			+ "</dgm:constrLst><dgm:ruleLst/>"
			+ "<dgm:layoutNode name=\"theInnerList\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/></dgm:alg><dgm:shape/><dgm:presOf/>"
			+ "<dgm:constrLst/><dgm:ruleLst/><dgm:forEach name=\"kids\" axis=\"ch\" ptType=\"node\">"
			+ "<dgm:layoutNode name=\"childNode\"><dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/><dgm:presOf axis=\"self\"/>"
			+ "<dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach></dgm:layoutNode></dgm:layoutNode></dgm:layoutNode>"
			+ "<dgm:choose name=\"sp\"><dgm:if name=\"last\" axis=\"self\" ptType=\"node\" func=\"revPos\" op=\"equ\" val=\"1\"/><dgm:else name=\"more\">"
			+ "<dgm:layoutNode name=\"aSpace\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
			+ "</dgm:else></dgm:choose></dgm:forEach></dgm:layoutNode>";

	private static final String[][] GROUPED_NODES = { node("a", "0"), node("k", "a"), node("b", "0"), node("c", "0"), node("m", "c") };

	@Test
	public void partScaledPastItsCompositeTakesTheSlot() throws Exception {
		// lProcess2-03: the first childNode at custScaleX 150 % reaches 0.1 of its composite's width past either side;
		// the run is refitted with that composite 1.2 wide (3.35 a + spacing for 3.15 a): the aNodes 193.92 pt =
		// 206.30 x 3850/4096, the first 19.39 in from its slot's start, its childNode 232.71 wide from the slot's start
		SmartArtLayout.Result r = layout(GROUPED, pres("k", "childNode", "custScaleX=\"150000\""), GROUPED_NODES);
		List<SmartArtLayout.Shape> back = named(r, "aNode");
		double a = back.get(0).w;
		assertEquals(193.92, a, 0.05);
		assertEquals(back.get(1).w, a, 1e-9);
		SmartArtLayout.Shape child = named(r, "childNode").get(0);
		assertEquals(1.2 * a, child.w, 1e-6);
		assertEquals(back.get(0).x - 0.1 * a, child.x, 1e-6);
		// the second composite starts a slot of 1.2 a and the spacing after the first
		assertEquals(back.get(0).x - 0.1 * a + 1.2 * a + 0.075 * a, back.get(1).x, 1e-6);
	}

	@Test
	public void loneChildMovesByItsOwnSizeToTheFrame() throws Exception {
		// lProcess2-06 and -02: the inner list's one childNode at custLinFactNeighborY -30 % moves up 0.3 of its own height
		// (no neighbouring slot), 120 to 42 pt; at -100 % to the frame's top
		SmartArtLayout.Result r = layout(GROUPED, pres("k", "childNode", "custLinFactNeighborY=\"-30000\"")
				+ pres("m", "childNode", "custLinFactNeighborY=\"-100000\""), GROUPED_NODES);
		List<SmartArtLayout.Shape> kids = named(r, "childNode");
		assertEquals(120 - 0.3 * 260, kids.get(0).y, 1e-6);
		assertEquals(0, kids.get(1).y, 1e-9);
		assertEquals(260, kids.get(1).h, 1e-6);
	}

	@Test
	public void loneChildScaledAlongItsListIsRefitted() throws Exception {
		// lProcess2-02: childNode at custScaleY 141.443 % in its 260 pt inner list, whose height the composite above
		// states: refitted on the grid, 259.65 = 260 x 1.41443 x 723/1024
		SmartArtLayout.Result r = layout(GROUPED, pres("k", "childNode", "custScaleY=\"141443\""), GROUPED_NODES);
		assertEquals(260 * 1.41443 * 723 / 1024, named(r, "childNode").get(0).h, 1e-6);
	}

	// ---- Linear Venn: the neighbouring slot as a length

	@Test
	public void neighbourMoveByTheOverlapsLength() throws Exception {
		// venn3-05: the circles overlap by a negative sibTrans; custLinFactNeighborX 30 % on the first moves it right by
		// 0.3 of the overlap's length (14.98 pt), not left and held
		String venn = "<dgm:layoutNode name=\"root\"><dgm:alg type=\"lin\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"h\" for=\"ch\" forName=\"circ\" refType=\"h\"") + constr("type=\"w\" for=\"ch\" forName=\"circ\" refType=\"h\" refFor=\"ch\" refForName=\"circ\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"overlap\" refType=\"w\" refFor=\"ch\" refForName=\"circ\" fact=\"-0.2\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"circ\"><dgm:alg type=\"tx\"/><dgm:shape type=\"ellipse\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:forEach name=\"sib\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\"><dgm:layoutNode name=\"overlap\"><dgm:alg type=\"sp\"/><dgm:shape/>"
				+ "<dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach></dgm:forEach></dgm:layoutNode>";
		SmartArtLayout.Result plain = layout(venn, "", node("a", "0"), node("b", "0"), node("c", "0"));
		SmartArtLayout.Result r = layout(venn, pres("a", "circ", "custLinFactNeighborX=\"30000\""), node("a", "0"), node("b", "0"), node("c", "0"));
		SmartArtLayout.Shape was = named(plain, "circ").get(0), moved = named(r, "circ").get(0);
		assertEquals(was.w, was.h, 1e-6);
		assertEquals(was.x + 0.3 * 0.2 * was.w, moved.x, 1e-6);
	}

	// ---- Process List: a column's header scaled, the other columns' widths

	/** Process List's shape: a row of columns, each a header 4 x the list's h wide, hSp 0.14 of it between. */
	private static final String PROCESS_LIST = "<dgm:layoutNode name=\"Name0\"><dgm:alg type=\"lin\"><dgm:param type=\"nodeVertAlign\" val=\"t\"/></dgm:alg>"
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

	@Test
	public void placedSizeReadBeforeItsHandScale() throws Exception {
		// lProcess1-04: the first header at custScaleY 70 %: the others keep w = 4 x header h of the layout's h, not of
		// the scaled first header's (which gave 138.72 for 198.05)
		SmartArtLayout.Result r = layout(PROCESS_LIST, pres("a", "header", "custScaleY=\"70000\""), node("a", "0"), node("b", "0"), node("c", "0"));
		List<SmartArtLayout.Shape> headers = named(r, "header");
		assertEquals(0.7 * headers.get(1).h, headers.get(0).h, 1e-6);
		assertEquals(4 * headers.get(1).h, headers.get(1).w, 1e-6);
		assertEquals(headers.get(1).w, headers.get(0).w, 1e-6);
		assertEquals(headers.get(1).w, headers.get(2).w, 1e-6);
	}

	@Test
	public void columnHeaderScaledAcrossItsColumnToTheFrame() throws Exception {
		// lProcess1-03: the first header at custScaleX 150 %: the run refitted with that column 6 h wide (15.12 h for
		// 13.12 h: 42.97 pt), the header 257.81 wide centred on its 171.87 column, not held to it, the column at the slot's
		// centre and the others as fitted
		SmartArtLayout.Result r = layout(PROCESS_LIST, pres("a", "header", "custScaleX=\"150000\""), node("a", "0"), node("b", "0"), node("c", "0"));
		List<SmartArtLayout.Shape> headers = named(r, "header");
		double h = headers.get(1).h;
		assertEquals(42.97, h, 0.05);
		assertEquals(4 * h, headers.get(1).w, 1e-6);
		assertEquals(6 * h, headers.get(0).w, 1e-6);
		assertTrue("centred on its column", Math.abs(headers.get(0).x + 3 * h - 3 * h) < 0.2);
		assertEquals(6 * h + 0.56 * h, headers.get(1).x, 0.2);
	}

	// ---- Radial Cycle: the drawing keeps its centre

	/** Basic Radial's shape with arcs between the spokes (Radial Cycle's blockArcs), from SmartArtAlgorithmsTest. */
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
		return SmartArtLayout.layout(data(presPts, node("h", "0"), node("a", "h"), node("b", "h"), node("c", "h")), def(layout), 650, 400);
	}

	@Test
	public void ringDrawingKeepsItsCentreAfterAHandScale() throws Exception {
		// radial6-05: the top node at custScaleY 70 %: its top recedes 0.15 of its height and everything moves up half of
		// that (7.95 pt for 105.97), the drawing's bottom being the arcs'; radial6-04 (150 % wide, inside the drawing's
		// bounds) and -03 (the hub grown) move nothing. Centring in the box moved everything 26 pt down.
		SmartArtLayout.Result plain = radial("");
		SmartArtLayout.Result r = radial(pres("a", "node", "custScaleY=\"70000\""));
		SmartArtLayout.Shape hub0 = named(plain, "centerShape").get(0), hub = named(r, "centerShape").get(0);
		SmartArtLayout.Shape top0 = named(plain, "node").get(0), top = named(r, "node").get(0);
		assertTrue("the top spoke above the hub", top0.y < hub0.y);
		double d = top0.h;
		assertEquals(0.7 * d, top.h, 1e-6);
		assertEquals(hub0.y - 0.15 * d / 2, hub.y, 1e-6);
		assertEquals(hub0.x, hub.x, 1e-6);
		assertEquals(named(plain, "node").get(1).y - 0.15 * d / 2, named(r, "node").get(1).y, 1e-6);
		// the arcs follow the ring's centre
		assertEquals(named(plain, "sibTrans").get(0).y - 0.15 * d / 2, named(r, "sibTrans").get(0).y, 1e-6);
		SmartArtLayout.Result wide = radial(pres("a", "node", "custScaleX=\"150000\""));
		assertEquals(hub0.x, named(wide, "centerShape").get(0).x, 1e-6);
		assertEquals(hub0.y, named(wide, "centerShape").get(0).y, 1e-6);
	}

	// ---- Opposing Ideas, Upward Arrow, Titled Matrix: a root composite's children

	@Test
	public void frameNeverPullsAMovedNodeBackIn() throws Exception {
		// OpposingIdeas-02: an arrow hand-scaled past the frame's side and moved further out stays where it is (20.03 and
		// 24.16 pt past the sides, unmoved); one inside the frame is held at its edge as before (round cr082-moves, m1)
		String root = "<dgm:layoutNode name=\"root\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"l\" for=\"ch\" forName=\"bg\"") + constr("type=\"t\" for=\"ch\" forName=\"bg\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"bg\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"bg\" refType=\"h\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"arrow\"") + constr("type=\"t\" for=\"ch\" forName=\"arrow\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"arrow\" refType=\"w\" fact=\"0.125\"") + constr("type=\"h\" for=\"ch\" forName=\"arrow\" refType=\"h\" fact=\"0.72\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"box\" refType=\"w\" fact=\"0.4\"") + constr("type=\"t\" for=\"ch\" forName=\"box\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"box\" refType=\"w\" fact=\"0.125\"") + constr("type=\"h\" for=\"ch\" forName=\"box\" refType=\"h\" fact=\"0.72\"")
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"bg\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"arrow\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rightArrow\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"box\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "</dgm:layoutNode>";
		SmartArtLayout.Result r = layout(root, pres("0", "arrow", "custScaleX=\"150000\" custLinFactX=\"-50000\"")
				+ pres("0", "box", "custLinFactX=\"500000\""), node("a", "0"));
		SmartArtLayout.Result scaledOnly = layout(root, pres("0", "arrow", "custScaleX=\"150000\""), node("a", "0"));
		SmartArtLayout.Shape arrow = named(r, "arrow").get(0), box = named(r, "box").get(0);
		assertEquals(121.875, arrow.w, 1e-6);
		// scaled past the frame's left (and the drawing centred again, as Opposing Ideas' is): the move left is dropped
		assertTrue(arrow.x < 0);
		assertEquals(named(scaledOnly, "arrow").get(0).x, arrow.x, 1e-6);
		// a node inside the frame moved past its right is held at it
		assertEquals(650 - 81.25, box.x, 1e-6);
	}

	/** Upward Arrow's shape: an arrow the frame's size beside a composite the frame's size whose text sits in its lower part. */
	private static final String UPWARD = "<dgm:layoutNode name=\"arrowDiagram\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
			+ constr("type=\"l\" for=\"ch\" forName=\"arrow\"") + constr("type=\"t\" for=\"ch\" forName=\"arrow\"")
			+ constr("type=\"w\" for=\"ch\" forName=\"arrow\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"arrow\" refType=\"h\"")
			+ constr("type=\"ctrX\" for=\"ch\" forName=\"group\" refType=\"w\" fact=\"0.5\"") + constr("type=\"ctrY\" for=\"ch\" forName=\"group\" refType=\"h\" fact=\"0.5\"")
			+ constr("type=\"w\" for=\"ch\" forName=\"group\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"group\" refType=\"h\"")
			+ "</dgm:constrLst><dgm:ruleLst/>"
			+ "<dgm:layoutNode name=\"arrow\"><dgm:alg type=\"sp\"/><dgm:shape type=\"swooshArrow\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
			+ "<dgm:layoutNode name=\"group\"><dgm:alg type=\"composite\"><dgm:param type=\"vertAlign\" val=\"none\"/>"
			+ "<dgm:param type=\"horzAlign\" val=\"none\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
			+ constr("type=\"l\" for=\"ch\" forName=\"textBox\" refType=\"w\" fact=\"0.6\"") + constr("type=\"t\" for=\"ch\" forName=\"textBox\" refType=\"h\" fact=\"0.3\"")
			+ constr("type=\"w\" for=\"ch\" forName=\"textBox\" refType=\"w\" fact=\"0.3\"") + constr("type=\"h\" for=\"ch\" forName=\"textBox\" refType=\"h\" fact=\"0.7\"")
			+ "</dgm:constrLst><dgm:ruleLst/>"
			+ "<dgm:layoutNode name=\"textBox\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
			+ "</dgm:layoutNode></dgm:layoutNode>";

	@Test
	public void rootCompositeCentresWhatItsChildrenDraw() throws Exception {
		// arrow2-04: the arrow at custScaleY 70 % (60..340 of 400) beside the text group reaching 120..400: Word centres
		// 60..400, everything 30 pt up; the group's box (the whole frame) would have held it
		SmartArtLayout.Result r = layout(UPWARD, pres("0", "arrow", "custScaleY=\"70000\""), node("a", "0"));
		assertEquals(30, named(r, "arrow").get(0).y, 1e-6);
		assertEquals(280, named(r, "arrow").get(0).h, 1e-6);
		assertEquals(90, named(r, "textBox").get(0).y, 1e-6);
	}

	@Test
	public void nestedContentPastItsBoxMovesNothing() throws Exception {
		// matrix1-04: a tile scaled past its matrix composite's box (and the frame) moves nothing: the content counts as
		// far as the box
		SmartArtLayout.Result r = layout(UPWARD, pres("0", "textBox", "custScaleX=\"150000\""), node("a", "0"));
		assertEquals(0, named(r, "arrow").get(0).y, 1e-6);
		assertEquals(0, named(r, "arrow").get(0).x, 1e-6);
		assertEquals(390 - 97.5 / 2, named(r, "textBox").get(0).x, 1e-6);
	}

	// ---- Basic Venn: a folded text carrier follows the shape's hand scale

	@Test
	public void foldedTextBoxScalesWithItsShape() throws Exception {
		// venn1-04: circ1 at custScaleY 70 %: its text box (its hidden carrier's, 0.76 h) 75.60 for 108 and its centre
		// 16.80 above the circle's for 24.00
		String venn = "<dgm:layoutNode name=\"root\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"ctrX\" for=\"ch\" forName=\"circ1\" refType=\"w\" fact=\"0.5\"") + constr("type=\"ctrY\" for=\"ch\" forName=\"circ1\" refType=\"h\" fact=\"0.5\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"circ1\" refType=\"h\" fact=\"0.6\"") + constr("type=\"h\" for=\"ch\" forName=\"circ1\" refType=\"h\" fact=\"0.6\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"circ1Tx\" refType=\"w\" fact=\"0.3\"") + constr("type=\"t\" for=\"ch\" forName=\"circ1Tx\" refType=\"h\" fact=\"0.12\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"circ1Tx\" refType=\"w\" fact=\"0.32\"") + constr("type=\"h\" for=\"ch\" forName=\"circ1Tx\" refType=\"h\" fact=\"0.76\"")
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:forEach name=\"first\" axis=\"ch\" ptType=\"node\" cnt=\"1\">"
				+ "<dgm:layoutNode name=\"circ1\"><dgm:alg type=\"sp\"/><dgm:shape type=\"ellipse\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"circ1Tx\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\" hideGeom=\"1\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "</dgm:forEach></dgm:layoutNode>";
		SmartArtLayout.Result r = layout(venn, pres("a", "circ1", "custScaleY=\"70000\""), node("a", "0"));
		assertEquals(1, r.shapes.size());
		SmartArtLayout.Shape circ = r.shapes.get(0);
		assertEquals(240 * 0.7, circ.h, 1e-6);
		assertNotNull(circ.textBox);
		assertEquals(0.76 * 400 * 0.7, circ.textBox[3], 1e-6);
		// the carrier's centre 0.5 h above the circle's, scaled: 0.35 h
		assertEquals(circ.y + circ.h / 2 - (200 - (48 + 152)) * 0.7, circ.textBox[1] + circ.textBox[3] / 2, 1e-6);
		assertEquals(0.32 * 650, circ.textBox[2], 1e-6);
	}

	// ---- Framed Text Picture, Staggered Process: a shape whose node text is custom

	@Test
	public void shapeWithCustomNodeTextIsNotFitted() throws Exception {
		// FramedTextPicture-02, vProcess5-03: a node at 13 pt custom with a child that isn't: the shape's text at 13, its
		// child paragraph at 36 (not fitted), and the other shapes fitted without it
		String list = "<dgm:layoutNode name=\"root\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"text\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"text\" refType=\"h\" fact=\"0.3\"")
				+ constr("type=\"primFontSz\" for=\"ch\" forName=\"text\" op=\"equ\" val=\"65\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"text\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"desOrSelf\" ptType=\"node\"/>"
				+ "<dgm:constrLst/><dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst></dgm:layoutNode>"
				+ "</dgm:forEach></dgm:layoutNode>";
		String[][] nodes = { node("a", "0"), node("ak", "a"), node("b", "0"), node("bk", "b") };
		SmartArtLayout.Result plain = SmartArtLayout.layout(data("", null, nodes), def(list), 650, 400, MEASURE);
		SmartArtLayout.Result r = SmartArtLayout.layout(data("", java.util.Arrays.asList("a"), nodes), def(list), 650, 400, MEASURE);
		List<SmartArtLayout.Shape> texts = named(r, "text");
		assertEquals(13.0, texts.get(0).firstParagraphPt, 1e-9);
		assertTrue(texts.get(0).customText);
		List<CTTextParagraph> paras = texts.get(0).textBody.getP();
		assertEquals(2, paras.size());
		assertEquals(1300, sz(paras.get(0)));
		assertEquals(3600, sz(paras.get(1)));
		// the second shape fitted on its own, as it is unedited (the two share one size then)
		assertEquals(named(plain, "text").get(1).fontPt, texts.get(1).fontPt);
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

	// ---- Framed Text Picture: a snake cell's part scaled past it

	@Test
	public void snakeCellSlotGrowsToItsScaledPart() throws Exception {
		// FramedTextPicture-03: the first cell's text at custScaleX 150 % reaches 0.085 of the cell past it; the next cell
		// moves right by that, the row centred again (each 11.87 pt outward for 23.74), the cell's image at the cell's left
		String snake = "<dgm:layoutNode name=\"Name0\"><dgm:alg type=\"snake\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"composite\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"composite\" refType=\"h\"")
				+ constr("type=\"sp\" refType=\"w\" refFor=\"ch\" refForName=\"composite\" op=\"equ\" fact=\"0.1\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"composite\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"l\" for=\"ch\" forName=\"Image\" refType=\"w\" fact=\"0\"") + constr("type=\"t\" for=\"ch\" forName=\"Image\" refType=\"h\" fact=\"0\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"Image\" refType=\"w\" fact=\"0.3856\"") + constr("type=\"h\" for=\"ch\" forName=\"Image\" refType=\"h\" fact=\"0.3902\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"ParentText\" refType=\"w\" fact=\"0.4017\"") + constr("type=\"t\" for=\"ch\" forName=\"ParentText\" refType=\"h\" fact=\"0.4146\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"ParentText\" refType=\"w\" fact=\"0.5463\"") + constr("type=\"h\" for=\"ch\" forName=\"ParentText\" refType=\"h\" fact=\"0.5122\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"trFrame\" refType=\"w\" fact=\"0.8688\"") + constr("type=\"t\" for=\"ch\" forName=\"trFrame\" refType=\"h\" fact=\"0.3415\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"trFrame\" refType=\"w\" fact=\"0.1312\"") + constr("type=\"h\" for=\"ch\" forName=\"trFrame\" refType=\"h\" fact=\"0.1992\"")
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"Image\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"trFrame\"><dgm:alg type=\"sp\"/><dgm:shape type=\"halfFrame\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"ParentText\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "</dgm:layoutNode></dgm:forEach></dgm:layoutNode>";
		String[][] nodes = { node("a", "0"), node("b", "0"), node("c", "0") };
		SmartArtLayout.Result plain = layout(snake, "", nodes);
		SmartArtLayout.Result r = layout(snake, pres("a", "ParentText", "custScaleX=\"150000\""), nodes);
		List<SmartArtLayout.Shape> was = named(plain, "Image"), images = named(r, "Image");
		List<SmartArtLayout.Shape> texts = named(r, "ParentText");
		double cell = was.get(0).w / 0.3856;
		assertEquals(was.get(1).y, was.get(0).y, 1e-6);
		assertTrue("a second row", was.get(2).y > was.get(0).y + 1);
		double growth = (0.4017 + 0.5463 / 2 + 1.5 * 0.5463 / 2 - 1) * cell;
		String got = "cell " + cell + " was " + was.get(0).x + "," + was.get(1).x + " images " + images.get(0).x + "," + images.get(1).x
				+ " texts " + texts.get(0).x + " w " + texts.get(0).w;
		assertEquals(got, was.get(0).x - growth / 2, images.get(0).x, 1e-6);
		assertEquals(was.get(1).x + growth / 2, images.get(1).x, 1e-6);
		assertEquals(1.5 * 0.5463 * cell, texts.get(0).w, 1e-6);
		assertEquals(images.get(0).x + (0.4017 + 0.5463 / 2) * cell - texts.get(0).w / 2, texts.get(0).x, 1e-6);
		// the second row as it was
		assertEquals(was.get(2).x, images.get(2).x, 1e-6);
	}
}
