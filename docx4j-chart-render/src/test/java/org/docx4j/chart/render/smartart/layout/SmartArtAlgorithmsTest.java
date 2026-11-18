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
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.junit.Test;

/**
 * The snake, cycle, pyra and hierarchy algorithms (CR-082 phase 4, port step 3, findings section
 * 13.6), on layouts of their own shaped as the gallery's, and the rules measured against Word's
 * caches: the bisection grid of a snake's and a cycle's scale, a composite cell's aspect in a
 * snake, a connector's thickness across its placing algorithm's flow.
 */
public class SmartArtAlgorithmsTest {

	private static final String NS = "xmlns:dgm=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"";

	private static final double EMU = 12700;

	// ---- data

	/** A data model: points[i] is {id, type, parentId}; type null for a node. */
	private static CTDataModel data(String[]... points) throws Exception {
		StringBuilder pts = new StringBuilder("<dgm:pt modelId=\"0\" type=\"doc\"><dgm:prSet/><dgm:spPr/>"
				+ "<dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></dgm:t></dgm:pt>");
		StringBuilder cxns = new StringBuilder();
		java.util.Map<String, Integer> ord = new java.util.HashMap<>();
		for (String[] p : points) {
			String id = p[0];
			String type = p[1];
			String parent = p[2];
			pts.append("<dgm:pt modelId=\"").append(id).append("\"").append(type == null ? "" : " type=\"" + type + "\"")
					.append("><dgm:prSet/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-US\"/><a:t>")
					.append(id).append("</a:t></a:r></a:p></dgm:t></dgm:pt>");
			pts.append("<dgm:pt modelId=\"p").append(id).append("\" type=\"parTrans\"/>");
			pts.append("<dgm:pt modelId=\"s").append(id).append("\" type=\"sibTrans\"/>");
			int o = ord.merge(parent, 1, Integer::sum) - 1;
			cxns.append("<dgm:cxn modelId=\"c").append(id).append("\" srcId=\"").append(parent).append("\" destId=\"")
					.append(id).append("\" srcOrd=\"").append(o).append("\" destOrd=\"0\" parTransId=\"p").append(id)
					.append("\" sibTransId=\"s").append(id).append("\"/>");
		}
		String xml = "<dgm:dataModel " + NS + "><dgm:ptLst>" + pts + "</dgm:ptLst><dgm:cxnLst>" + cxns
				+ "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>";
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString(xml));
	}

	private static String[] node(String id, String parent) {
		return new String[] { id, null, parent };
	}

	private static String[][] flat(int n) {
		String[][] out = new String[n][];
		for (int i = 0; i < n; i++) {
			out[i] = node("n" + i, "0");
		}
		return out;
	}

	private static CTDiagramDefinition def(String body) throws Exception {
		return (CTDiagramDefinition) XmlUtils
				.unwrap(XmlUtils.unmarshalString("<dgm:layoutDef " + NS + " uniqueId=\"test\">" + body + "</dgm:layoutDef>"));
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

	private static String constr(String attrs) {
		return "<dgm:constr " + attrs + "/>";
	}

	private static final String NODE = "<dgm:layoutNode name=\"node\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/>"
			+ "<dgm:presOf axis=\"desOrSelf\" ptType=\"node\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>";

	private static final String ARROW = "<dgm:forEach name=\"sib\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\">"
			+ "<dgm:layoutNode name=\"sibTrans\"><dgm:alg type=\"conn\"/><dgm:shape type=\"conn\"/>"
			+ "<dgm:presOf axis=\"self\"/><dgm:constrLst>%s</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode></dgm:forEach>";

	// ---- the bisection grid

	@Test
	public void gridScaleIsWordsBisection() {
		// Basic Block List: two rows of 0.6 W cells, 0.1 W apart, in 400 pt: 969/2048 of W
		assertEquals(969 / 2048.0, AlgLinear.gridScale(400 / (1.3 * 650)), 0);
		// the grid is 2^-(9+m) for a scale in [2^-m, 2^-(m-1)): 4/4096 above a half
		assertEquals(0.75, AlgLinear.gridScale(0.7509), 0);
		assertEquals(1, AlgLinear.gridScale(1.2), 0);
	}

	// ---- snake

	/** Basic Block List's: cells W wide, 0.6 W tall, 0.1 W apart along and between lines. */
	private static String snake(String cell, String cellConstraints) {
		return "<dgm:layoutNode name=\"diagram\"><dgm:alg type=\"snake\"><dgm:param type=\"grDir\" val=\"tL\"/>"
				+ "<dgm:param type=\"flowDir\" val=\"row\"/><dgm:param type=\"contDir\" val=\"sameDir\"/>"
				+ "<dgm:param type=\"off\" val=\"ctr\"/></dgm:alg><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.6\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"sibTrans\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.1\"")
				+ constr("type=\"sp\" refType=\"w\" refFor=\"ch\" refForName=\"node\" op=\"equ\" fact=\"0.1\"")
				+ cellConstraints + "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:forEach name=\"nodes\" axis=\"ch\" ptType=\"node\">" + cell
				+ "<dgm:forEach name=\"sib\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\">"
				+ "<dgm:layoutNode name=\"sibTrans\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:constrLst/><dgm:ruleLst/>"
				+ "</dgm:layoutNode></dgm:forEach></dgm:forEach></dgm:layoutNode>";
	}

	@Test
	public void snakeScaleIsOnWordsGrid() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(flat(3)), def(snake(NODE, "")), 650, 400);
		List<SmartArtLayout.Shape> cells = named(r, "node");
		assertEquals(3, cells.size());
		// Word's cache: 3905808 x 2343484 EMU, where the exact fit is 3907692 wide
		assertEquals(3905808, (long) (cells.get(0).w * EMU));
		assertEquals(2343484, (long) (cells.get(0).h * EMU));
		// two in the first line; the short last line centred under them
		assertEquals(cells.get(0).y, cells.get(1).y, 1e-9);
		assertTrue(cells.get(2).y > cells.get(0).y + cells.get(0).h);
		double mid = (cells.get(0).x + cells.get(1).x + cells.get(1).w) / 2;
		assertEquals(mid, cells.get(2).x + cells.get(2).w / 2, 1e-6);
	}

	@Test
	public void snakeCellIsItsCompositesFrame() throws Exception {
		// Picture Caption List's cell: a composite of ar 0.943, h = 1.06 w; the pitch is the frame's
		// width (0.943 x 1.06 of the cell's) plus the gap of 0.1 of the cell's
		String cell = "<dgm:layoutNode name=\"comp\"><dgm:alg type=\"composite\"><dgm:param type=\"ar\" val=\"0.943\"/>"
				+ "</dgm:alg><dgm:shape/><dgm:constrLst>" + constr("type=\"h\" refType=\"w\" fact=\"1.06\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"node\" refType=\"h\"")
				+ "</dgm:constrLst><dgm:ruleLst/>" + NODE + "</dgm:layoutNode>";
		String layout = snake(cell, "").replace("forName=\"node\" refType=\"w\"/>",
				"forName=\"comp\" refType=\"w\"/>").replace("refForName=\"node\"", "refForName=\"comp\"")
				.replace(constr("type=\"h\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"comp\" fact=\"0.6\""), "");
		SmartArtLayout.Result r = SmartArtLayout.layout(data(flat(3)), def(layout), 650, 400);
		List<SmartArtLayout.Shape> nodes = named(r, "node");
		assertEquals(3, nodes.size());
		// Picture Caption List's cache: 2578604 EMU wide, a pitch of 2836572
		assertEquals(2578604, (long) (nodes.get(0).w * EMU));
		assertEquals(2836572, (nodes.get(1).x - nodes.get(0).x) * EMU, 1);
	}

	// ---- cycle

	@Test
	public void cycleItemIsOnWordsGrid() throws Exception {
		String layout = "<dgm:layoutNode name=\"cycle\"><dgm:alg type=\"cycle\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"node\"")
				+ constr("type=\"sibSp\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.25\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"nodes\" axis=\"ch\" ptType=\"node\">"
				+ NODE.replace("type=\"rect\"", "type=\"ellipse\"").replace("<dgm:constrLst/>",
						"<dgm:constrLst>" + constr("type=\"h\" refType=\"w\"") + "</dgm:constrLst>")
				+ "</dgm:forEach></dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(flat(3)), def(layout), 650, 400);
		List<SmartArtLayout.Shape> items = named(r, "node");
		assertEquals(3, items.size());
		double k = items.get(0).w / 650 * 4096;
		assertEquals("a whole step of the grid", Math.rint(k), k, 1e-6);
		// the first at 12 o'clock, the others below it, symmetric about the centre line
		SmartArtLayout.Shape top = items.get(0);
		assertEquals(325, top.x + top.w / 2, 1e-6);
		assertEquals(650 - (items.get(1).x + items.get(1).w), items.get(2).x, 1e-6);
		assertTrue(items.get(1).y > top.y);
	}

	// ---- pyra

	@Test
	public void pyramidBands() throws Exception {
		String layout = "<dgm:layoutNode name=\"pyramid\"><dgm:alg type=\"pyra\"/><dgm:shape/><dgm:constrLst/>"
				+ "<dgm:ruleLst/><dgm:forEach name=\"nodes\" axis=\"ch\" ptType=\"node\">"
				+ NODE.replace("type=\"rect\"", "type=\"trapezoid\"") + "</dgm:forEach></dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(flat(3)), def(layout), 600, 300);
		List<SmartArtLayout.Shape> bands = named(r, "node");
		assertEquals(3, bands.size());
		for (int i = 0; i < 3; i++) {
			SmartArtLayout.Shape b = bands.get(i);
			assertEquals(100, b.h, 1e-9);
			assertEquals(100 * i, b.y, 1e-9);
			// band i's wide edge (i + 1) / n of the base, centred
			assertEquals(600 * (i + 1) / 3.0, b.w, 1e-9);
			assertEquals(300, b.x + b.w / 2, 1e-9);
		}
	}

	// ---- hierarchy

	@Test
	public void hierarchyRootCentredOverItsChildren() throws Exception {
		String inner = "<dgm:layoutNode name=\"child\"><dgm:alg type=\"hierRoot\"/><dgm:shape/><dgm:constrLst/>"
				+ "<dgm:ruleLst/>" + NODE.replace("name=\"node\"", "name=\"node2\"") + "</dgm:layoutNode>";
		String layout = "<dgm:layoutNode name=\"top\"><dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"des\" forName=\"node\" refType=\"w\"")
				+ constr("type=\"h\" for=\"des\" forName=\"node\" refType=\"w\" fact=\"0.5\"")
				+ constr("type=\"w\" for=\"des\" forName=\"node2\" refType=\"w\"")
				+ constr("type=\"h\" for=\"des\" forName=\"node2\" refType=\"w\" fact=\"0.5\"")
				+ constr("type=\"sibSp\" for=\"des\" forName=\"row\" refType=\"w\" fact=\"0.1\"")
				+ constr("type=\"sp\" for=\"des\" forName=\"root\" refType=\"w\" fact=\"0.1\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"tops\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"root\"><dgm:alg type=\"hierRoot\"/><dgm:shape/><dgm:constrLst/><dgm:ruleLst/>"
				+ NODE + "<dgm:layoutNode name=\"row\"><dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst/>"
				+ "<dgm:ruleLst/><dgm:forEach name=\"kids\" axis=\"ch\" ptType=\"node\">" + inner
				+ "</dgm:forEach></dgm:layoutNode></dgm:layoutNode></dgm:forEach></dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(node("a", "0"), node("b", "a"), node("c", "a")),
				def(layout), 650, 400);
		SmartArtLayout.Shape root = named(r, "node").get(0);
		List<SmartArtLayout.Shape> kids = named(r, "node2");
		assertEquals(2, kids.size());
		// unscaled: two 650 x 325 nodes 65 apart under one, 65 below it; scaled to the frame's width
		double scale = 650 / 1365.0;
		assertEquals(650 * scale, root.w, 1e-6);
		assertEquals(kids.get(0).y, kids.get(1).y, 1e-9);
		assertEquals(root.y + root.h + 65 * scale, kids.get(0).y, 1e-6);
		assertEquals(65 * scale, kids.get(1).x - (kids.get(0).x + kids.get(0).w), 1e-6);
		assertEquals((kids.get(0).x + kids.get(1).x + kids.get(1).w) / 2, root.x + root.w / 2, 1e-6);
		// the drawing centred in the frame
		assertEquals(400 - (kids.get(0).y + kids.get(0).h), root.y, 1e-6);
	}

	// ---- connector thickness

	@Test
	public void connectorThicknessIsAcrossTheFlow() throws Exception {
		// Vertical Process: the transition's h is its slot along the flow, its own w = 0.9 h the
		// arrow's thickness
		String vertical = "<dgm:layoutNode name=\"flow\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/>"
				+ "</dgm:alg><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"h\" for=\"ch\" ptType=\"node\" refType=\"h\"")
				+ constr("type=\"h\" for=\"ch\" ptType=\"sibTrans\" refType=\"h\" refFor=\"ch\" refPtType=\"node\" fact=\"0.5\"")
				+ constr("type=\"w\" for=\"ch\" ptType=\"node\" refType=\"w\" fact=\"0.5\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"nodes\" axis=\"ch\" ptType=\"node\">" + NODE
				+ String.format(ARROW, constr("type=\"w\" refType=\"h\" fact=\"0.9\"") + constr("type=\"connDist\""))
				+ "</dgm:forEach></dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(flat(2)), def(vertical), 600, 400);
		SmartArtLayout.Shape node = named(r, "node").get(0);
		SmartArtLayout.Shape arrow = named(r, "sibTrans").get(0);
		assertEquals(90, arrow.rot, 1e-9);
		double across = 0.9 * 0.5 * node.h;
		assertEquals(across, arrow.h, 1e-6);
		// an arrow is as thick as its head (Process List)
		String headed = vertical.replace(constr("type=\"connDist\""),
				constr("type=\"connDist\"") + constr("type=\"hArH\" refType=\"w\" fact=\"0.5\""));
		r = SmartArtLayout.layout(data(flat(2)), def(headed), 600, 400);
		assertEquals(0.5 * across, named(r, "sibTrans").get(0).h, 1e-6);
		// a connector without heads is its stem, 0.6 of the size across where none is stated
		// (Vertical Bending Process), else its stemThick (Numbered Dots Vertical)
		String stem = vertical.replace("<dgm:alg type=\"conn\"/>", "<dgm:alg type=\"conn\">"
				+ "<dgm:param type=\"begSty\" val=\"noArr\"/><dgm:param type=\"endSty\" val=\"noArr\"/></dgm:alg>");
		r = SmartArtLayout.layout(data(flat(2)), def(stem), 600, 400);
		assertEquals("rect", named(r, "sibTrans").get(0).preset);
		assertEquals(0.6 * across, named(r, "sibTrans").get(0).h, 1e-6);
		r = SmartArtLayout.layout(data(flat(2)), def(stem.replace(constr("type=\"connDist\""),
				constr("type=\"connDist\"") + constr("type=\"stemThick\" refType=\"w\" fact=\"0.3\""))), 600, 400);
		assertEquals(0.3 * across, named(r, "sibTrans").get(0).h, 1e-6);
		// Basic Bending Process: in a row snake the arrow between the lines keeps h = 0.62 w
		String bending = snake(NODE, "")
				.replace("<dgm:layoutNode name=\"sibTrans\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:constrLst/>",
						"<dgm:layoutNode name=\"sibTrans\"><dgm:alg type=\"conn\"/><dgm:shape type=\"conn\"/>"
								+ "<dgm:constrLst>" + constr("type=\"h\" refType=\"w\" fact=\"0.62\"")
								+ constr("type=\"connDist\"") + "</dgm:constrLst>")
				.replace("val=\"sameDir\"", "val=\"revDir\"").replace("<dgm:param type=\"off\" val=\"ctr\"/>", "");
		r = SmartArtLayout.layout(data(flat(3)), def(bending), 650, 400);
		List<SmartArtLayout.Shape> arrows = named(r, "sibTrans");
		assertEquals(2, arrows.size());
		assertEquals(0, arrows.get(0).rot, 1e-9);
		assertEquals(90, arrows.get(1).rot, 1e-9);
		// both at 0.62 of the transition's w, 0.1 of the cells' (unscaled) width
		double cellW = named(r, "node").get(0).w;
		assertEquals(0.62 * 0.1 * cellW, arrows.get(0).h, 1e-6);
		assertEquals(0.62 * 0.1 * cellW, arrows.get(1).h, 1e-6);
	}
}
