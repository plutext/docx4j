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
		return dataWith("", points);
	}

	/** A data model with presentation points of its own (raw dgm:pt), for hand edits. */
	private static CTDataModel dataWith(String presPts, String[]... points) throws Exception {
		StringBuilder pts = new StringBuilder(presPts).append("<dgm:pt modelId=\"0\" type=\"doc\"><dgm:prSet/><dgm:spPr/>"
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

	@Test
	public void snakeHandScaledCell() throws Exception {
		// Basic Block List (findings 13.12, s1-02): a cell 150% wide enters the flow at that width, alone
		// on its line, centred; the others keep the base size, which still fits
		String pres = "<dgm:pt modelId=\"p0\" type=\"pres\"><dgm:prSet presAssocID=\"n0\" presName=\"node\""
				+ " custScaleX=\"150000\"/><dgm:spPr/></dgm:pt>";
		SmartArtLayout.Result r = SmartArtLayout.layout(dataWith(pres, flat(3)), def(snake(NODE, "")), 650, 400);
		List<SmartArtLayout.Shape> cells = named(r, "node");
		assertEquals(3905808, (long) (cells.get(1).w * EMU));
		assertEquals(1.5 * cells.get(1).w, cells.get(0).w, 1e-6);
		assertEquals(cells.get(1).h, cells.get(0).h, 1e-9);
		assertEquals(325, cells.get(0).x + cells.get(0).w / 2, 1e-6);
		// the other two share the next line
		assertEquals(cells.get(1).y, cells.get(2).y, 1e-9);
		assertTrue(cells.get(1).y > cells.get(0).y + cells.get(0).h);
	}

	@Test
	public void snakeCellLiteralScales() throws Exception {
		// Vertical Bending Process (findings 13.16): a literal size inside a snake's cell (its 1 mm
		// dummyConnPt) scales as the snake was fitted
		String cell = "<dgm:layoutNode name=\"comp\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"node\" refType=\"h\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"dot\"") + constr("type=\"t\" for=\"ch\" forName=\"dot\"")
				+ "</dgm:constrLst><dgm:ruleLst/>" + NODE
				+ "<dgm:layoutNode name=\"dot\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" val=\"1\"") + constr("type=\"h\" val=\"1\"")
				+ "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode></dgm:layoutNode>";
		String layout = snake(cell, "").replace("forName=\"node\" refType=\"w\"/>", "forName=\"comp\" refType=\"w\"/>")
				.replace("refForName=\"node\"", "refForName=\"comp\"")
				.replace("type=\"h\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"comp\"",
						"type=\"h\" for=\"ch\" forName=\"comp\" refType=\"w\" refFor=\"ch\" refForName=\"comp\"");
		SmartArtLayout.Result r = SmartArtLayout.layout(data(flat(3)), def(layout), 650, 400);
		SmartArtLayout.Shape node = named(r, "node").get(0), dot = named(r, "dot").get(0);
		assertEquals(72 / 25.4 * node.w / 650, dot.w, 1e-6);
		assertEquals(dot.w, dot.h, 1e-9);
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

	/** Basic Radial's shape: a hub of the cycle's width, three spokes as wide, sp 0.3 of a spoke apart. */
	private static SmartArtLayout.Result radial(String presPts) throws Exception {
		return radial(presPts, false);
	}

	private static SmartArtLayout.Result radialData(String[][] points) throws Exception {
		return radial("", true, points);
	}

	/** Basic Radial's shape, with arcs: Radial Cycle's curved sibTrans connectors between the spokes. */
	private static SmartArtLayout.Result radial(String presPts, boolean arcs) throws Exception {
		return radial(presPts, arcs, new String[][] { node("h", "0"), node("a", "h"), node("b", "h"), node("c", "h") });
	}

	private static SmartArtLayout.Result radial(String presPts, boolean arcs, String[][] points) throws Exception {
		String ellipse = "<dgm:alg type=\"tx\"/><dgm:shape type=\"ellipse\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ constr("type=\"h\" refType=\"w\"") + "</dgm:constrLst><dgm:ruleLst/>";
		String layout = "<dgm:layoutNode name=\"cycle\"><dgm:alg type=\"cycle\"><dgm:param type=\"ctrShpMap\" val=\"fNode\"/>"
				+ "</dgm:alg><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"centerShape\" refType=\"w\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"centerShape\" op=\"equ\"")
				+ constr("type=\"sp\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.3\"")
				+ constr("type=\"sibSp\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.3\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"hub\" axis=\"ch\" ptType=\"node\" cnt=\"1\">"
				+ "<dgm:layoutNode name=\"centerShape\">" + ellipse + "</dgm:layoutNode>"
				// the spokes in the hub's context, the hub's children
				+ "<dgm:forEach name=\"spokes\" axis=\"ch\"><dgm:forEach name=\"n\" axis=\"self\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"node\">" + ellipse + "</dgm:layoutNode>"
				+ (arcs ? "<dgm:forEach name=\"sib\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\">"
						+ "<dgm:layoutNode name=\"sibTrans\"><dgm:alg type=\"conn\"><dgm:param type=\"connRout\" val=\"curve\"/>"
						+ "<dgm:param type=\"begPts\" val=\"ctr\"/><dgm:param type=\"endPts\" val=\"ctr\"/>"
						+ "<dgm:param type=\"begSty\" val=\"noArr\"/><dgm:param type=\"endSty\" val=\"noArr\"/>"
						+ "<dgm:param type=\"dstNode\" val=\"node\"/></dgm:alg><dgm:shape type=\"conn\"/>"
						+ "<dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach>" : "")
				+ "</dgm:forEach></dgm:forEach></dgm:forEach></dgm:layoutNode>";
		if (arcs) {
			layout = layout.replace("</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"hub\"",
					constr("type=\"h\" for=\"ch\" forName=\"sibTrans\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.24\"")
							+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"hub\"");
		}
		return SmartArtLayout.layout(dataWith(presPts, points), def(layout), 650, 400);
	}

	@Test
	public void radialHubAndSpokes() throws Exception {
		// Basic Radial (findings 13.11): the hub and spokes at their constraint sizes, the spokes at the
		// hub's and a spoke's half widths and sp from the hub's centre, the whole fitted to the frame
		SmartArtLayout.Result r = radial("");
		SmartArtLayout.Shape hub = named(r, "centerShape").get(0);
		List<SmartArtLayout.Shape> spokes = named(r, "node");
		assertEquals(3, spokes.size());
		double hx = hub.x + hub.w / 2, hy = hub.y + hub.h / 2;
		for (SmartArtLayout.Shape s : spokes) {
			assertEquals(hub.w, s.w, 1e-9);
			double radius = Math.hypot(s.x + s.w / 2 - hx, s.y + s.h / 2 - hy);
			// the ring at the exact fit, the items on the grid below it: within a grid step
			assertEquals(1.3, radius / s.w, 0.002);
		}
		// height-limited: 1.5 r + d = 2.95 d fills 400 (the item a grid step under it)
		SmartArtLayout.Shape top = spokes.get(0);
		assertEquals(400 / 2.95, top.w, 0.3);
		assertTrue(top.w <= 400 / 2.95);
		// a spoke hand-scaled 150% tall grows about its centre and the drawing is centred again (c1-03)
		SmartArtLayout.Result scaled = radial("<dgm:pt modelId=\"pa\" type=\"pres\"><dgm:prSet presAssocID=\"a\" "
				+ "presName=\"node\" custScaleY=\"150000\"/><dgm:spPr/></dgm:pt>");
		SmartArtLayout.Shape top2 = named(scaled, "node").get(0), hub2 = named(scaled, "centerShape").get(0);
		assertEquals(1.5 * top.h, top2.h, 1e-6);
		// it reaches a quarter of its height higher; centred again, everything drops by half that
		assertEquals(0.125 * top.h, hub2.y - hub.y, 1e-6);
		assertEquals(0.125 * top.h, top2.y + top2.h / 2 - (top.y + top.h / 2), 1e-6);
		// the hub moved: by the fraction of the ring's diameter, either form, its spokes staying (r4)
		double ring = Math.hypot(top.x + top.w / 2 - hx, top.y + top.h / 2 - hy);
		for (String attrs : new String[] { "custLinFactNeighborX=\"30000\"", "custLinFactX=\"30000\"" }) {
			SmartArtLayout.Result moved = radial("<dgm:pt modelId=\"ph\" type=\"pres\"><dgm:prSet presAssocID=\"h\" "
					+ "presName=\"centerShape\" " + attrs + "/><dgm:spPr/></dgm:pt>");
			assertEquals(attrs, hub.x + 0.3 * 2 * ring, named(moved, "centerShape").get(0).x, 1e-6);
			assertEquals(top.x, named(moved, "node").get(0).x, 1e-9);
		}
		// custRadScaleInc 20% on a spoke: turned about the hub by 0.2 of half the step, 12 degrees (c1-10)
		SmartArtLayout.Result turned = radial("<dgm:pt modelId=\"pb\" type=\"pres\"><dgm:prSet presAssocID=\"b\" "
				+ "presName=\"node\" custRadScaleInc=\"-20000\"/><dgm:spPr/></dgm:pt>");
		SmartArtLayout.Shape b0 = spokes.get(1), b1 = named(turned, "node").get(1);
		double a0 = Math.atan2(b0.y + b0.h / 2 - hy, b0.x + b0.w / 2 - hx);
		double a1 = Math.atan2(b1.y + b1.h / 2 - hy, b1.x + b1.w / 2 - hx);
		assertEquals(-12, Math.toDegrees(a1 - a0), 1e-6);
	}

	@Test
	public void ringArcs() throws Exception {
		// Radial Cycle (findings 13.16): a curved connector between two spokes is a blockArc on the ring's
		// centre, 2r + t/2 across, t its stem (0.6 of h = 0.24 spoke), from the source's angle to the destination's
		SmartArtLayout.Result r = radial("", true);
		SmartArtLayout.Shape hub = named(r, "centerShape").get(0);
		List<SmartArtLayout.Shape> spokes = named(r, "node"), arcs = named(r, "sibTrans");
		// the arcs between neighbours (this test data's transition points don't wrap the last to the first)
		assertTrue(arcs.size() >= 2);
		double hx = hub.x + hub.w / 2, hy = hub.y + hub.h / 2;
		SmartArtLayout.Shape s0 = spokes.get(0);
		double ring = Math.hypot(s0.x + s0.w / 2 - hx, s0.y + s0.h / 2 - hy);
		for (SmartArtLayout.Shape a : arcs) {
			assertEquals("blockArc", a.preset);
			assertEquals(a.w, a.h, 1e-9);
			assertEquals(hx, a.x + a.w / 2, 1e-6);
			assertEquals(hy, a.y + a.h / 2, 1e-6);
			assertEquals(2 * ring + 0.6 * 0.24 * s0.w / 2, a.w, 1e-6);
			assertEquals(0.6 * 0.24 * s0.w / a.w, a.node.arc[2], 1e-9);
		}
		// clockwise from the source's angle to the destination's, DrawingML's degrees (y down): the top
		// spoke's arc runs from 270 to 30
		boolean fromTop = false;
		for (SmartArtLayout.Shape a : arcs) {
			if (Math.abs(a.node.arc[0] - 270) < 1e-6) {
				assertEquals(30, a.node.arc[1], 1e-6);
				fromTop = true;
			}
		}
		assertTrue(fromTop);
		// the ring drawn by curved transitions counts in the fit out to the radius plus their h (0.24 of
		// a spoke): with three spokes, none at the bottom, the drawing doesn't fill the frame (findings 13.20)
		double bottom = Math.max(hy + 0.5 * ring + s0.h / 2, arcs.get(0).y + arcs.get(0).h);
		double top = spokes.get(0).y;
		assertTrue(bottom - top < 400 - 1);
		assertEquals(400, (hy + ring + 0.24 * s0.w) - top, 1);
	}

	@Test
	public void ringLengthPerSpoke() throws Exception {
		// Radial Cycle with many spokes (findings 13.20): about twice sibSp of the ring between spokes' edges
		String[][] data = new String[11][];
		data[0] = node("h", "0");
		for (int i = 1; i <= 10; i++) {
			data[i] = node("s" + i, "h");
		}
		SmartArtLayout.Result r = radialData(data);
		SmartArtLayout.Shape hub = named(r, "centerShape").get(0), s0 = named(r, "node").get(0);
		double ring = Math.hypot(s0.x + s0.w / 2 - (hub.x + hub.w / 2), s0.y + s0.h / 2 - (hub.y + hub.h / 2));
		// the arc between neighbouring spokes' edges is 0.61 of a spoke (about twice its sibSp, 0.3)
		double edge = (2 * Math.PI / 10 - 2 * Math.asin(s0.w / (2 * ring))) * ring;
		assertEquals(AlgCycle.EDGE_ARC_SIBSP * 0.3 * s0.w, edge, 0.005 * s0.w);
	}

	/**
	 * Radial List's shape (its layout's uniqueId): a hub (connSite, a hidden ellipse 0.7 of it, and the
	 * visible one) at the cycle's own point, and n spokes, each a composite 1.5 hub wide of a title
	 * ellipse 0.4 of it, a gap of 0.04 and its children's text 0.6 wide, joined to the hub's connSite.
	 */
	private static SmartArtLayout.Result radialList(int n, boolean children) throws Exception {
		double[][] angles = { { 90, 360 }, { 70, 40 }, { 60, 60 }, { 45, 90 } };
		double[] a = angles[Math.min(n, 4) - 1];
		String sp = "<dgm:alg type=\"sp\"/><dgm:shape type=\"ellipse\"%s/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/>";
		String layout = "<dgm:layoutNode name=\"composite\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"cycle\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"cycle\" refType=\"h\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"cycle\"><dgm:alg type=\"cycle\"><dgm:param type=\"stAng\" val=\"" + a[0] + "\"/>"
				+ "<dgm:param type=\"spanAng\" val=\"" + a[1] + "\"/><dgm:param type=\"ctrShpMap\" val=\"fNode\"/></dgm:alg>"
				+ "<dgm:shape/><dgm:presOf/><dgm:constrLst>" + constr("type=\"sp\" val=\"20\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"centerShape\" refType=\"w\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"centerShape\" fact=\"1.5\"")
				+ constr("type=\"sibSp\" refType=\"w\" refFor=\"ch\" refForName=\"centerShape\" op=\"equ\" fact=\"0.08\"")
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"centerShape\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"connSite\" refType=\"w\" fact=\"0.7\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"connSite\" refType=\"w\" fact=\"0.7\"")
				+ constr("type=\"ctrX\" for=\"ch\" forName=\"connSite\" refType=\"w\" fact=\"0.5\"")
				+ constr("type=\"ctrY\" for=\"ch\" forName=\"connSite\" refType=\"h\" fact=\"0.5\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"visible\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"visible\" refType=\"w\"")
				+ constr("type=\"ctrX\" for=\"ch\" forName=\"visible\" refType=\"w\" fact=\"0.5\"")
				+ constr("type=\"ctrY\" for=\"ch\" forName=\"visible\" refType=\"h\" fact=\"0.5\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"connSite\">" + String.format(sp, " hideGeom=\"1\"") + "</dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"visible\">" + String.format(sp, "") + "</dgm:layoutNode></dgm:layoutNode>"
				+ "<dgm:forEach name=\"spokes\" axis=\"ch\"><dgm:forEach name=\"n\" axis=\"self\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"node\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"t\" for=\"ch\" forName=\"parentNode\"") + constr("type=\"l\" for=\"ch\" forName=\"parentNode\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"parentNode\" refType=\"w\" fact=\"0.4\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"parentNode\" refType=\"w\" refFor=\"ch\" refForName=\"parentNode\" op=\"equ\"")
				+ constr("type=\"ctrY\" for=\"ch\" forName=\"childNode\" refType=\"h\" refFor=\"ch\" refForName=\"parentNode\" fact=\"0.5\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"childNode\" refType=\"w\" refFor=\"ch\" refForName=\"parentNode\" op=\"equ\" fact=\"1.1\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"childNode\" refType=\"w\" fact=\"0.6\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"childNode\" refType=\"h\" refFor=\"ch\" refForName=\"parentNode\"")
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"parentNode\"><dgm:alg type=\"tx\"/><dgm:shape type=\"ellipse\"/><dgm:presOf axis=\"self\"/>"
				+ "<dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"childNode\" moveWith=\"parentNode\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/>"
				+ "<dgm:presOf axis=\"des\" ptType=\"node\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:layoutNode>"
				+ "</dgm:forEach><dgm:forEach name=\"tr\" axis=\"self\" ptType=\"parTrans\" cnt=\"1\">"
				+ "<dgm:layoutNode name=\"spoke\"><dgm:alg type=\"conn\"><dgm:param type=\"dim\" val=\"1D\"/>"
				+ "<dgm:param type=\"endSty\" val=\"noArr\"/><dgm:param type=\"begPts\" val=\"auto\"/>"
				+ "<dgm:param type=\"endPts\" val=\"auto\"/><dgm:param type=\"srcNode\" val=\"connSite\"/>"
				+ "<dgm:param type=\"dstNode\" val=\"parentNode\"/></dgm:alg><dgm:shape type=\"conn\"/><dgm:presOf axis=\"self\"/>"
				+ "<dgm:constrLst>" + constr("type=\"connDist\"") + constr("type=\"w\" val=\"1\"") + constr("type=\"h\" val=\"5\"")
				+ "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode></dgm:forEach></dgm:forEach></dgm:layoutNode></dgm:layoutNode>";
		CTDiagramDefinition def = def(layout);
		def.setUniqueId(AlgCycle.RADIAL_LIST);
		String[][] points = new String[children ? 2 * n : n][];
		for (int i = 0; i < n; i++) {
			points[i] = node("s" + i, "0");
			if (children) {
				points[n + i] = node("d" + i, "s" + i);
			}
		}
		return SmartArtLayout.layout(data(points), def, 650, 400);
	}

	@Test
	public void radialListRing() throws Exception {
		// Radial List (findings 13.21): each spoke centred on the ring by its content (title, gap and
		// text), the ring's radius its measured ratio to the hub's width for the spoke count, the
		// first spoke at stAng clockwise from 12 o'clock, the rest spanAng / (n - 1) on
		for (int n = 1; n <= 5; n++) {
			for (boolean children : new boolean[] { true, false }) {
				SmartArtLayout.Result r = radialList(n, children);
				SmartArtLayout.Shape hub = named(r, "visible").get(0);
				List<SmartArtLayout.Shape> titles = named(r, "parentNode");
				assertEquals(n, titles.size());
				// the fit, by the content's bounds and the ratio: Word's hub, 650 k / 4096 wide
				int[] k = { 1546, 1548, 1212, 929, 718 };
				assertEquals(n + " spokes, children " + children, 650.0 * k[n - 1] / 4096, hub.w, 1e-6);
				double hx = hub.x + hub.w / 2, hy = hub.y + hub.h / 2;
				double[] a = n == 1 ? new double[] { 90, 0 } : n == 2 ? new double[] { 70, 40 }
						: n == 3 ? new double[] { 60, 30 } : new double[] { 45, 90.0 / (n - 1) };
				for (int i = 0; i < n; i++) {
					SmartArtLayout.Shape t = titles.get(i);
					// the content: the title 0.4 of the composite, the gap 0.04, the text 0.6
					double cx = t.x + t.w * 1.04 / 0.4 / 2, cy = t.y + t.h / 2;
					double ang = Math.toDegrees(Math.atan2(cx - hx, hy - cy));
					assertEquals(n + " spokes, children " + children, a[0] + i * a[1], ang, 1e-6);
					// the items on Word's bisection grid, the ring at the exact fit: within a grid step (5
					// spokes' hub 718/4096 of the frame's width, a step 0.14 % of it)
					assertEquals(n + " spokes, children " + children, 1,
							Math.hypot(cx - hx, cy - hy) / hub.w / AlgCycle.RADIAL_LIST_RATIO[n - 1], 0.002);
				}
			}
		}
	}

	@Test
	public void radialListSpokesLeaveConnSiteBox() throws Exception {
		// Radial List's spokes (findings 13.21): from the hub's connSite, a hidden ellipse, at its box's
		// edge (Word's k1-spokes-04: 1163667 EMU out at 42.72 degrees where the circle would be 854924),
		// to the title's outline
		SmartArtLayout.Result r = radialList(3, true);
		SmartArtLayout.Shape hub = named(r, "visible").get(0);
		double hx = hub.x + hub.w / 2, hy = hub.y + hub.h / 2, site = 0.35 * hub.w;
		List<SmartArtLayout.Shape> lines = named(r, "spoke"), titles = named(r, "parentNode");
		assertEquals(3, lines.size());
		for (SmartArtLayout.Shape l : lines) {
			double c = Math.cos(Math.toRadians(l.rot)), s = Math.sin(Math.toRadians(l.rot));
			double mx = l.x + l.w / 2, my = l.y + l.h / 2;
			double[] p = { mx - c * l.w / 2, my - s * l.w / 2 }, q = { mx + c * l.w / 2, my + s * l.w / 2 };
			double[] beg = Math.hypot(p[0] - hx, p[1] - hy) < Math.hypot(q[0] - hx, q[1] - hy) ? p : q;
			double[] end = beg == p ? q : p;
			// the start on connSite's box: |dx| or |dy| its half width, the other within it
			double dx = Math.abs(beg[0] - hx), dy = Math.abs(beg[1] - hy);
			assertEquals(site, Math.max(dx, dy), 1e-3);
			// the end on a title's circle
			double best = Double.MAX_VALUE;
			for (SmartArtLayout.Shape t : titles) {
				best = Math.min(best, Math.abs(Math.hypot(end[0] - (t.x + t.w / 2), end[1] - (t.y + t.h / 2)) - t.w / 2));
			}
			assertEquals(0, best, 1e-3);
		}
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

	@Test
	public void pyramidHandScaledBand() throws Exception {
		// Basic Pyramid (findings 13.12, p1-03): a band's level 150% tall takes 1.5 shares of the height,
		// and each band's wide edge is where its bottom falls on the triangle
		String level = "<dgm:layoutNode name=\"level\"><dgm:alg type=\"tx\"/><dgm:shape type=\"trapezoid\"/>"
				+ "<dgm:presOf axis=\"desOrSelf\" ptType=\"node\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>";
		String band = "<dgm:layoutNode name=\"band\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"level\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"level\" refType=\"h\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ level + "</dgm:layoutNode>";
		String layout = "<dgm:layoutNode name=\"pyramid\"><dgm:alg type=\"pyra\"/><dgm:shape/><dgm:constrLst/>"
				+ "<dgm:ruleLst/><dgm:forEach name=\"nodes\" axis=\"ch\" ptType=\"node\">" + band
				+ "</dgm:forEach></dgm:layoutNode>";
		String pres = "<dgm:pt modelId=\"p1\" type=\"pres\"><dgm:prSet presAssocID=\"n1\" presName=\"level\""
				+ " custScaleY=\"150000\"/><dgm:spPr/></dgm:pt>";
		SmartArtLayout.Result r = SmartArtLayout.layout(dataWith(pres, flat(3)), def(layout), 600, 300);
		List<SmartArtLayout.Shape> bands = named(r, "level");
		double share = 300 / 3.5;
		double[] heights = { share, 1.5 * share, share }, bottoms = { 1, 2.5, 3.5 };
		double top = 0;
		for (int i = 0; i < 3; i++) {
			SmartArtLayout.Shape b = bands.get(i);
			assertEquals(heights[i], b.h, 1e-6);
			assertEquals(top, b.y, 1e-6);
			assertEquals(600 * bottoms[i] / 3.5, b.w, 1e-6);
			assertEquals(300, b.x + b.w / 2, 1e-6);
			top += heights[i];
		}
	}

	// ---- hierarchy

	/** Two levels: a root over its children's row; line, if not empty, a 1D connector to each child. */
	private static String hierarchy(String line) {
		String inner = "<dgm:layoutNode name=\"child\"><dgm:alg type=\"hierRoot\"/><dgm:shape/><dgm:constrLst/>"
				+ "<dgm:ruleLst/>" + NODE.replace("name=\"node\"", "name=\"node2\"") + "</dgm:layoutNode>";
		String kids = line.isEmpty() ? "<dgm:forEach name=\"kids\" axis=\"ch\" ptType=\"node\">" + inner + "</dgm:forEach>"
				: "<dgm:forEach name=\"kids\" axis=\"ch\"><dgm:forEach name=\"pt\" axis=\"self\" ptType=\"parTrans\">"
						+ "<dgm:layoutNode name=\"line\"><dgm:alg type=\"conn\">" + line + "</dgm:alg><dgm:shape type=\"conn\"/>"
						+ "<dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach>"
						+ "<dgm:forEach name=\"kid\" axis=\"self\" ptType=\"node\">" + inner + "</dgm:forEach></dgm:forEach>";
		return "<dgm:layoutNode name=\"top\"><dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"des\" forName=\"node\" refType=\"w\"")
				+ constr("type=\"h\" for=\"des\" forName=\"node\" refType=\"w\" fact=\"0.5\"")
				+ constr("type=\"w\" for=\"des\" forName=\"node2\" refType=\"w\"")
				+ constr("type=\"h\" for=\"des\" forName=\"node2\" refType=\"w\" fact=\"0.5\"")
				+ constr("type=\"sibSp\" for=\"des\" forName=\"row\" refType=\"w\" fact=\"0.1\"")
				+ constr("type=\"sp\" for=\"des\" forName=\"root\" refType=\"w\" fact=\"0.1\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"tops\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"root\"><dgm:alg type=\"hierRoot\"/><dgm:shape/><dgm:constrLst/><dgm:ruleLst/>"
				+ NODE + "<dgm:layoutNode name=\"row\"><dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst/>"
				+ "<dgm:ruleLst/>" + kids + "</dgm:layoutNode></dgm:layoutNode></dgm:forEach></dgm:layoutNode>";
	}

	private static final String ELBOW = "<dgm:param type=\"dim\" val=\"1D\"/><dgm:param type=\"connRout\" val=\"bend\"/>"
			+ "<dgm:param type=\"begPts\" val=\"bCtr\"/><dgm:param type=\"endPts\" val=\"tCtr\"/>"
			+ "<dgm:param type=\"endSty\" val=\"noArr\"/>";

	/** Organization Chart's and Hierarchy's elbow: bendPt end. */
	private static final String ELBOW_AT_END = ELBOW + "<dgm:param type=\"bendPt\" val=\"end\"/>";

	@Test
	public void hierarchyRootCentredOverItsChildren() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(node("a", "0"), node("b", "a"), node("c", "a")),
				def(hierarchy("")), 650, 400);
		SmartArtLayout.Shape root = named(r, "node").get(0);
		List<SmartArtLayout.Shape> kids = named(r, "node2");
		assertEquals(2, kids.size());
		// unscaled: two 650 x 325 nodes 65 apart under one, 65 below it; scaled to the frame's width,
		// on Word's bisection grid (findings 13.22)
		double scale = AlgLinear.gridScale(650 / 1365.0);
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
	public void connectorThickness() throws Exception {
		// Vertical Process: the transition's h is its slot along the flow and its size across the line;
		// its w = 0.9 h, its head hArH = w (Word's round cr082-step3, k1)
		String vertical = "<dgm:layoutNode name=\"flow\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/>"
				+ "</dgm:alg><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"h\" for=\"ch\" ptType=\"node\" refType=\"h\"")
				+ constr("type=\"h\" for=\"ch\" ptType=\"sibTrans\" refType=\"h\" refFor=\"ch\" refPtType=\"node\" fact=\"0.5\"")
				+ constr("type=\"w\" for=\"ch\" ptType=\"node\" refType=\"w\" fact=\"0.5\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"nodes\" axis=\"ch\" ptType=\"node\">" + NODE
				+ String.format(ARROW, constr("type=\"w\" refType=\"h\" fact=\"0.9\"") + constr("type=\"connDist\"")
						+ "%s")
				+ "</dgm:forEach></dgm:layoutNode>";
		String noArr = "<dgm:alg type=\"conn\"><dgm:param type=\"begSty\" val=\"noArr\"/>"
				+ "<dgm:param type=\"endSty\" val=\"noArr\"/></dgm:alg>";
		double slot = 1; // thickness() returns its ratio to the slot, half the node's height
		// as the gallery's: the head, w
		assertEquals(0.9 * slot, thickness(vertical, constr("type=\"hArH\" refType=\"w\""), false), 1e-6);
		// a head thinner than the stem's default (0.6 h): the stem
		assertEquals(0.6 * slot, thickness(vertical, constr("type=\"hArH\" refType=\"w\" fact=\"0.5\""), false), 1e-6);
		// no head stated: h
		assertEquals(slot, thickness(vertical, "", false), 1e-6);
		// no arrowheads: the stem, 0.6 h, else its stemThick
		assertEquals(0.6 * slot, thickness(vertical.replace("<dgm:alg type=\"conn\"/>", noArr), "", true), 1e-6);
		assertEquals(0.3 * 0.9 * slot, thickness(vertical.replace("<dgm:alg type=\"conn\"/>", noArr),
				constr("type=\"stemThick\" refType=\"w\" fact=\"0.3\""), true), 1e-6);
		SmartArtLayout.Result r;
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
		// both at their h, 0.62 of the transition's w, 0.1 of the cells' (unscaled) width
		double cellW = named(r, "node").get(0).w;
		assertEquals(0.62 * 0.1 * cellW, arrows.get(0).h, 1e-6);
		assertEquals(0.62 * 0.1 * cellW, arrows.get(1).h, 1e-6);
	}

	private static double thickness(String layout, String constraints, boolean line) throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(flat(2)), def(String.format(layout, constraints)), 600, 400);
		SmartArtLayout.Shape arrow = named(r, "sibTrans").get(0);
		assertEquals(90, arrow.rot, 1e-9);
		assertEquals(line ? "rect" : "rightArrow", arrow.preset);
		return arrow.h / (0.5 * named(r, "node").get(0).h);
	}

	@Test
	public void hierarchyElbowConnectors() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(node("a", "0"), node("b", "a"), node("c", "a")),
				def(hierarchy(ELBOW)), 650, 400);
		SmartArtLayout.Shape root = named(r, "node").get(0);
		List<SmartArtLayout.Shape> kids = named(r, "node2");
		List<SmartArtLayout.Shape> lines = named(r, "line");
		assertEquals(2, lines.size());
		for (int i = 0; i < 2; i++) {
			SmartArtLayout.Shape line = lines.get(i), kid = kids.get(i);
			assertEquals("custGeom", line.preset);
			double[][] p = line.path;
			assertEquals(4, p.length);
			// from the root's bottom centre down halfway across the gap, across, down to the child's top centre
			assertEquals(root.x + root.w / 2, line.x + p[0][0], 1e-6);
			assertEquals(root.y + root.h, line.y + p[0][1], 1e-6);
			assertEquals((root.y + root.h + kid.y) / 2, line.y + p[1][1], 1e-6);
			assertEquals(kid.x + kid.w / 2, line.x + p[3][0], 1e-6);
			assertEquals(kid.y, line.y + p[3][1], 1e-6);
		}
		// a child straight below: a straight drop, cached in a box 0.1 inch wide (91440 EMU)
		r = SmartArtLayout.layout(data(node("a", "0"), node("b", "a")), def(hierarchy(ELBOW)), 650, 400);
		SmartArtLayout.Shape drop = named(r, "line").get(0);
		assertEquals(2, drop.path.length);
		assertEquals(91440, Math.round(drop.w * EMU));
		assertEquals(drop.w / 2, drop.path[0][0], 1e-9);
	}

	@Test
	public void hierarchyHandScaleUnderHierRoot() throws Exception {
		// Labeled Hierarchy's level1Shape and Horizontal Multi-Level Hierarchy's text (findings 13.16): a
		// shape directly under its hierRoot is hand-scaled about its centre too
		String pres = "<dgm:pt modelId=\"pa\" type=\"pres\"><dgm:prSet presAssocID=\"a\" presName=\"node\""
				+ " custScaleX=\"150000\"/><dgm:spPr/></dgm:pt>";
		SmartArtLayout.Result r = SmartArtLayout.layout(dataWith(pres, node("a", "0"), node("b", "a"), node("c", "a")),
				def(hierarchy("")), 650, 400);
		SmartArtLayout.Shape root = named(r, "node").get(0);
		List<SmartArtLayout.Shape> kids = named(r, "node2");
		assertEquals(1.5 * kids.get(0).w, root.w, 1e-6);
		assertEquals(kids.get(0).h, root.h, 1e-6);
		assertEquals((kids.get(0).x + kids.get(1).x + kids.get(1).w) / 2, root.x + root.w / 2, 1e-6);
	}

	@Test
	public void hierarchyHandScale() throws Exception {
		// Organization Chart (Word's round cr082-step3, h1): a node scaled 150% wide, about its centre;
		// the row packs by what is drawn, sibSp (0.1 of a node) from its edge
		String pres = "<dgm:pt modelId=\"pb\" type=\"pres\"><dgm:prSet presAssocID=\"b\" presName=\"node2\""
				+ " custScaleX=\"150000\"/><dgm:spPr/></dgm:pt>";
		// each child's node in a composite, as Organization Chart's rootText in rootComposite
		String comp = "<dgm:layoutNode name=\"comp2\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"node2\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"node2\" refType=\"h\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ NODE.replace("name=\"node\"", "name=\"node2\"") + "</dgm:layoutNode>";
		String layout = hierarchy("").replace(NODE.replace("name=\"node\"", "name=\"node2\""), comp)
				.replace(constr("type=\"w\" for=\"des\" forName=\"node2\" refType=\"w\""),
						constr("type=\"w\" for=\"des\" forName=\"comp2\" refType=\"w\""))
				.replace(constr("type=\"h\" for=\"des\" forName=\"node2\" refType=\"w\" fact=\"0.5\""),
						constr("type=\"h\" for=\"des\" forName=\"comp2\" refType=\"w\" fact=\"0.5\""));
		SmartArtLayout.Result r = SmartArtLayout.layout(dataWith(pres, node("a", "0"), node("b", "a"), node("c", "a")),
				def(layout), 650, 400);
		List<SmartArtLayout.Shape> kids = named(r, "node2");
		assertEquals(1.5 * kids.get(1).w, kids.get(0).w, 1e-6);
		assertEquals(kids.get(0).h, kids.get(1).h, 1e-9);
		assertEquals(0.1 * kids.get(1).w, kids.get(1).x - (kids.get(0).x + kids.get(0).w), 1e-6);
		// shrunk to 80% tall: it keeps its row's top (h1-05)
		r = SmartArtLayout.layout(dataWith(pres.replace("custScaleX", "custScaleY").replace("150000", "80000"),
				node("a", "0"), node("b", "a"), node("c", "a")), def(layout), 650, 400);
		kids = named(r, "node2");
		assertEquals(0.8 * kids.get(1).h, kids.get(0).h, 1e-6);
		assertEquals(kids.get(1).y, kids.get(0).y, 1e-6);
	}

	/**
	 * {@link #hierarchyHandScale}'s layout with elbow lines, the root's node in a composite too, and in
	 * each child's composite a shape that moves with its node; edits (none if empty) on the presentation
	 * point of node {@code who} named {@code presName}.
	 */
	private static SmartArtLayout.Result moved(String who, String presName, String attrs) throws Exception {
		return moved(who, presName, attrs, ELBOW_AT_END);
	}

	/** {@link #moved(String, String, String)} with the lines' own conn params. */
	private static SmartArtLayout.Result moved(String who, String presName, String attrs, String line) throws Exception {
		String pres = attrs.isEmpty() ? ""
				: "<dgm:pt modelId=\"p" + who + "\" type=\"pres\"><dgm:prSet presAssocID=\"" + who + "\" presName=\""
						+ presName + "\" " + attrs + "/><dgm:spPr/></dgm:pt>";
		String follower = "<dgm:layoutNode name=\"follow2\" moveWith=\"node2\"><dgm:alg type=\"sp\"/>"
				+ "<dgm:shape type=\"ellipse\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>";
		String comp2 = "<dgm:layoutNode name=\"comp2\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"node2\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"node2\" refType=\"h\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ NODE.replace("name=\"node\"", "name=\"node2\"") + follower + "</dgm:layoutNode>";
		String comp1 = "<dgm:layoutNode name=\"comp1\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"node\" refType=\"h\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ NODE + "</dgm:layoutNode>";
		String layout = hierarchy(line).replace(NODE.replace("name=\"node\"", "name=\"node2\""), comp2)
				.replace(NODE, comp1)
				.replace(constr("type=\"w\" for=\"des\" forName=\"node2\" refType=\"w\""),
						constr("type=\"w\" for=\"des\" forName=\"comp2\" refType=\"w\""))
				.replace(constr("type=\"h\" for=\"des\" forName=\"node2\" refType=\"w\" fact=\"0.5\""),
						constr("type=\"h\" for=\"des\" forName=\"comp2\" refType=\"w\" fact=\"0.5\""))
				.replace(constr("type=\"w\" for=\"des\" forName=\"node\" refType=\"w\""),
						constr("type=\"w\" for=\"des\" forName=\"comp1\" refType=\"w\""))
				.replace(constr("type=\"h\" for=\"des\" forName=\"node\" refType=\"w\" fact=\"0.5\""),
						constr("type=\"h\" for=\"des\" forName=\"comp1\" refType=\"w\" fact=\"0.5\""));
		// a tall frame: room to move down
		return SmartArtLayout.layout(dataWith(pres, node("a", "0"), node("b", "a"), node("c", "a")), def(layout), 650,
				800);
	}

	private static SmartArtLayout.Result moved(String attrs) throws Exception {
		return moved("b", "node2", attrs);
	}

	@Test
	public void hierarchyHandMoves() throws Exception {
		// Organization Chart and Hierarchy (Word's rounds cr082-step3 and cr082-moves): custLinFact* moves
		// the node alone, by the fraction of its own unscaled width or height, the neighbour form as the
		// plain one; what moves with it follows
		SmartArtLayout.Result r0 = moved("");
		SmartArtLayout.Shape b0 = named(r0, "node2").get(0), c0 = named(r0, "node2").get(1);
		SmartArtLayout.Shape f0 = named(r0, "follow2").get(0);
		SmartArtLayout.Shape root0 = named(r0, "node").get(0), line0 = named(r0, "line").get(0);
		for (String attrs : new String[] { "custLinFactNeighborX=\"50000\"", "custLinFactX=\"50000\"" }) {
			SmartArtLayout.Result r = moved(attrs);
			SmartArtLayout.Shape b = named(r, "node2").get(0), c = named(r, "node2").get(1);
			assertEquals(attrs, b0.x + 0.5 * b0.w, b.x, 1e-6);
			assertEquals(b0.y, b.y, 1e-9);
			assertEquals(f0.x + 0.5 * b0.w, named(r, "follow2").get(0).x, 1e-6);
			assertEquals(c0.x, c.x, 1e-9);
			assertEquals(c0.x, named(r, "follow2").get(1).x, 1e-9);
			assertEquals(root0.x, named(r, "node").get(0).x, 1e-9);
			// its line still bent, to its new top centre
			SmartArtLayout.Shape line = named(r, "line").get(0);
			assertEquals(4, line.path.length);
			assertEquals(b.x + b.w / 2, line.x + line.path[3][0], 1e-6);
		}
		// hand-scaled to half its width (the tree repacked around it): it moves by half its unscaled
		// width, its whole scaled width (m1-14)
		SmartArtLayout.Shape scaled = named(moved("custScaleX=\"50000\""), "node2").get(0);
		SmartArtLayout.Result r = moved("custScaleX=\"50000\" custLinFactX=\"50000\"");
		assertEquals(scaled.x + scaled.w, named(r, "node2").get(0).x, 1e-6);
		// down by half its height: the bend keeps its distance above the node; nothing else moves
		r = moved("custLinFactNeighborY=\"50000\"");
		SmartArtLayout.Shape b = named(r, "node2").get(0);
		assertEquals(b0.y + 0.5 * b0.h, b.y, 1e-6);
		assertEquals(c0.y, named(r, "node2").get(1).y, 1e-9);
		assertEquals(root0.y, named(r, "node").get(0).y, 1e-9);
		SmartArtLayout.Shape line = named(r, "line").get(0);
		assertEquals(line0.y + line0.path[1][1] + 0.5 * b0.h, line.y + line.path[1][1], 1e-6);
		// up past its manager's bottom: no bend can reach it, the line is straight (h2-05)
		r = moved("custLinFactNeighborY=\"-150000\"");
		assertEquals(2, named(r, "line").get(0).path.length);
		// far left: held at the frame's edge (h2-02), far right likewise (m1-09)
		r = moved("custLinFactNeighborX=\"-500000\"");
		assertEquals(0, named(r, "node2").get(0).x, 1e-9);
		r = moved("c", "node2", "custLinFactNeighborX=\"500000\"");
		SmartArtLayout.Shape c = named(r, "node2").get(1);
		assertEquals(650, c.x + c.w, 1e-9);
		// the manager moved down past the bend (gap 0.2 of its height, the bend halfway): the bend is held
		// at the manager's bottom, its leg of no length dropped (m1-02)
		r = moved("a", "node", "custLinFactNeighborY=\"15000\"");
		SmartArtLayout.Shape root = named(r, "node").get(0);
		assertEquals(root0.y + 0.15 * root0.h, root.y, 1e-6);
		for (SmartArtLayout.Shape l : named(r, "line")) {
			assertEquals(3, l.path.length);
			assertEquals(root.y + root.h, l.y + l.path[1][1], 1e-6);
		}
	}

	@Test
	public void bendHalfwayAfterMovesWithoutBendPtEnd() throws Exception {
		// Labeled Hierarchy's elbow states no bendPt: the bend is halfway across the gap as the moves leave
		// it, whichever end moved (Word's round cr082-lhedit, le2-03, -09, -10)
		for (String[] edit : new String[][] { { "b", "node2", "custLinFactNeighborY=\"30000\"" },
				{ "b", "node2", "custLinFactNeighborY=\"-10000\"" }, { "a", "node", "custLinFactNeighborY=\"15000\"" },
				{ "a", "node", "custLinFactY=\"10000\"" } }) {
			SmartArtLayout.Result r = moved(edit[0], edit[1], edit[2], ELBOW);
			SmartArtLayout.Shape root = named(r, "node").get(0), b = named(r, "node2").get(0);
			SmartArtLayout.Shape line = named(r, "line").get(0);
			assertEquals(edit[2], 4, line.path.length);
			assertEquals(edit[2], (root.y + root.h + b.y) / 2, line.y + line.path[1][1], 1e-6);
		}
	}

	/** Hierarchy List's shape: a root over a column of childText shapes (its hierChild's items). */
	private static String hierarchyList() {
		String text = "<dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/>"
				+ "<dgm:ruleLst/>";
		return "<dgm:layoutNode name=\"diagram\"><dgm:alg type=\"hierChild\"><dgm:param type=\"linDir\" val=\"fromL\"/>"
				+ "</dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"des\" forName=\"rootComposite\" refType=\"w\"")
				+ constr("type=\"h\" for=\"des\" forName=\"rootComposite\" refType=\"w\" fact=\"0.5\"")
				+ constr("type=\"w\" for=\"des\" forName=\"childText\" refType=\"w\" refFor=\"des\" refForName=\"rootComposite\" fact=\"0.8\"")
				+ constr("type=\"h\" for=\"des\" forName=\"childText\" refType=\"h\" refFor=\"des\" refForName=\"rootComposite\"")
				+ constr("type=\"sibSp\" refType=\"w\" refFor=\"des\" refForName=\"rootComposite\" fact=\"0.25\"")
				+ constr("type=\"sibSp\" for=\"des\" forName=\"childShape\" refType=\"h\" refFor=\"des\" refForName=\"childText\" fact=\"0.25\"")
				+ constr("type=\"sp\" for=\"des\" forName=\"root\" refType=\"h\" refFor=\"des\" refForName=\"childText\" fact=\"0.25\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"tops\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"root\"><dgm:alg type=\"hierRoot\"><dgm:param type=\"hierAlign\" val=\"tL\"/></dgm:alg>"
				+ "<dgm:shape/><dgm:presOf/><dgm:constrLst>" + constr("type=\"alignOff\" val=\"0.2\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"rootComposite\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"rootText\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"rootText\" refType=\"h\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"rootText\">" + text + "</dgm:layoutNode></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"childShape\"><dgm:alg type=\"hierChild\"><dgm:param type=\"chAlign\" val=\"l\"/>"
				+ "<dgm:param type=\"linDir\" val=\"fromT\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/>"
				+ "<dgm:forEach name=\"kids\" axis=\"ch\" ptType=\"node\"><dgm:layoutNode name=\"childText\">" + text
				+ "</dgm:layoutNode></dgm:forEach></dgm:layoutNode></dgm:layoutNode></dgm:forEach></dgm:layoutNode>";
	}

	@Test
	public void hierarchyListColumnOfShapes() throws Exception {
		// Hierarchy List (findings 13.22): a hierChild column holding its items as plain shapes, not
		// hierRoots, hangs them below the root, alignOff of its width in, sp below it, sibSp apart
		String layout = hierarchyList();
		SmartArtLayout.Result r = SmartArtLayout.layout(data(node("a", "0"), node("b", "a"), node("c", "a"), node("d", "a")),
				def(layout), 650, 400);
		SmartArtLayout.Shape root = named(r, "rootText").get(0);
		List<SmartArtLayout.Shape> kids = named(r, "childText");
		assertEquals(3, kids.size());
		double gap = 0.25 * root.h;
		for (int i = 0; i < 3; i++) {
			SmartArtLayout.Shape k = kids.get(i);
			assertEquals(0.8 * root.w, k.w, 1e-6);
			assertEquals(root.h, k.h, 1e-6);
			assertEquals(root.x + 0.2 * root.w, k.x, 1e-6);
			assertEquals(root.y + root.h + gap + i * (k.h + gap), k.y, 1e-6);
		}
		// unscaled: 650 wide, 325 + 3 x (81.25 + 325) tall; fitted to the height on Word's grid,
		// the slack centred (the gallery's hier5: 1060/4096 exactly, as Word)
		double scale = AlgLinear.gridScale(400 / (325 + 3 * (81.25 + 325)));
		assertEquals(650 * scale, root.w, 1e-6);
		assertEquals((400 - (kids.get(2).y + kids.get(2).h - root.y)) / 2, root.y, 1e-6);
	}

	@Test
	public void hierarchyListHandEdits() throws Exception {
		// Hierarchy List (findings 13.23, round cr082-hlist): a childText hand-scaled is measured at its
		// scaled size, the column packing and left-aligning it so (h1); one moved goes by the fraction of
		// its own unscaled width after the fit, nothing refitted (h2-09)
		String[][] tree = { node("a", "0"), node("b", "a"), node("c", "a"), node("d", "a") };
		SmartArtLayout.Result plain = SmartArtLayout.layout(data(tree), def(hierarchyList()), 650, 400);
		SmartArtLayout.Shape k0 = named(plain, "childText").get(0);
		String tall = "<dgm:pt modelId=\"pb\" type=\"pres\"><dgm:prSet presAssocID=\"b\" presName=\"childText\" "
				+ "custScaleY=\"150000\"/><dgm:spPr/></dgm:pt>";
		SmartArtLayout.Result r = SmartArtLayout.layout(dataWith(tall, tree), def(hierarchyList()), 650, 400);
		SmartArtLayout.Shape root = named(r, "rootText").get(0);
		List<SmartArtLayout.Shape> kids = named(r, "childText");
		double h = root.h, gap = 0.25 * h;
		assertEquals(1.5 * h, kids.get(0).h, 1e-6);
		assertEquals(kids.get(0).y + 1.5 * h + gap, kids.get(1).y, 1e-6);
		// the taller column fitted again: a smaller scale
		assertTrue(root.w < named(plain, "rootText").get(0).w - 1);
		String wideMoved = "<dgm:pt modelId=\"pb\" type=\"pres\"><dgm:prSet presAssocID=\"b\" presName=\"childText\" "
				+ "custScaleX=\"150000\" custLinFactNeighborX=\"50000\"/><dgm:spPr/></dgm:pt>";
		r = SmartArtLayout.layout(dataWith(wideMoved, tree), def(hierarchyList()), 650, 400);
		root = named(r, "rootText").get(0);
		kids = named(r, "childText");
		// the width the fit saw (the column's widest, 1.5 of 0.8), the left edge where the column
		// starts, then the move by half its unscaled width
		assertEquals(1.5 * k0.w, kids.get(0).w, 1e-6);
		assertEquals(kids.get(1).x + 0.5 * k0.w, kids.get(0).x, 1e-6);
		assertEquals(root.x + 0.2 * root.w, kids.get(1).x, 1e-6);
		// the drawing centred on the scaled column, not the moved one
		assertEquals(650 - (kids.get(1).x + 1.5 * k0.w), root.x, 1e-6);
	}

	/** Vertical Block List's shape: a column (fromT, nodes at the left) of rows (fromL): parentText, descendantText if any. */
	private static String blockList() {
		String text = "<dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/>"
				+ "<dgm:ruleLst/>";
		return "<dgm:layoutNode name=\"column\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/>"
				+ "<dgm:param type=\"nodeHorzAlign\" val=\"l\"/></dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"h\" for=\"ch\" forName=\"row\" refType=\"h\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"row\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"sp\" refType=\"h\" fact=\"0.05\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"rows\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"row\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromL\"/></dgm:alg>"
				+ "<dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"parentText\" refType=\"w\" fact=\"0.36\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"descendantText\" refType=\"w\" fact=\"0.64\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"parentText\" refType=\"h\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"descendantText\" refType=\"h\" refFor=\"ch\" refForName=\"parentText\" fact=\"0.8\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:layoutNode name=\"parentText\">" + text + "</dgm:layoutNode>"
				+ "<dgm:choose name=\"c\"><dgm:if name=\"i\" axis=\"ch\" ptType=\"node\" func=\"cnt\" op=\"gte\" val=\"1\">"
				+ "<dgm:layoutNode name=\"descendantText\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/>"
				+ "<dgm:presOf axis=\"des\" ptType=\"node\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:if>"
				+ "<dgm:else name=\"e\"/></dgm:choose></dgm:layoutNode>"
				+ "<dgm:forEach name=\"sib\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\"><dgm:layoutNode name=\"sp\">"
				+ "<dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach>"
				+ "</dgm:forEach></dgm:layoutNode>";
	}

	@Test
	public void blockListRowsTakeTheirContent() throws Exception {
		// Vertical Block List (findings 13.27): a row nested in the column occupies its content's extent,
		// hand scales included, its parts still sized from the row's stated size. A row with no
		// descendantText keeps its parentText at the column's left (the gallery's hier5), not centred
		String[][] tree = { node("a", "0"), node("b", "a"), node("c", "0") };
		SmartArtLayout.Result r = SmartArtLayout.layout(data(tree), def(blockList()), 650, 400);
		List<SmartArtLayout.Shape> parents = named(r, "parentText");
		assertEquals(2, parents.size());
		assertEquals(0, parents.get(1).x, 1e-6);
		assertEquals(0.36 * 650, parents.get(1).w, 1e-6);
		// the widest row's descendantText at custScaleX 0.9: the rows centred by that row's content,
		// each at the band's left (s82-191bb65ce0-02)
		String narrow = "<dgm:pt modelId=\"pb\" type=\"pres\"><dgm:prSet presAssocID=\"a\" presName=\"descendantText\" "
				+ "custScaleX=\"90000\"/><dgm:spPr/></dgm:pt>";
		r = SmartArtLayout.layout(dataWith(narrow, tree), def(blockList()), 650, 400);
		parents = named(r, "parentText");
		double band = (0.36 + 0.64 * 0.9) * 650;
		assertEquals((650 - band) / 2, parents.get(0).x, 1e-6);
		assertEquals((650 - band) / 2, parents.get(1).x, 1e-6);
		assertEquals(0.36 * 650, parents.get(1).w, 1e-6);
		// two rows of parentText alone at custScaleY 0.5: the column fitted to the scaled rows, each row
		// half its stated height, plus the spacer (s82-34fb37500a-01)
		String[][] two = { node("a", "0"), node("c", "0") };
		String low = "<dgm:pt modelId=\"pa\" type=\"pres\"><dgm:prSet presAssocID=\"a\" presName=\"parentText\" "
				+ "custScaleY=\"50000\"/><dgm:spPr/></dgm:pt><dgm:pt modelId=\"pc\" type=\"pres\"><dgm:prSet "
				+ "presAssocID=\"c\" presName=\"parentText\" custScaleY=\"50000\"/><dgm:spPr/></dgm:pt>";
		r = SmartArtLayout.layout(dataWith(low, two), def(blockList()), 650, 400);
		parents = named(r, "parentText");
		double s = AlgLinear.bisect(mid -> (2 * 0.5 + 0.05) * mid <= 1 + 1e-9);
		assertEquals(0.5 * 400 * s, parents.get(0).h, 1e-6);
		assertEquals(parents.get(0).y + 0.5 * 400 * s + 0.05 * 400 * s, parents.get(1).y, 1e-6);
		// each part sized from the row's stated width, not its content's; both rows a block of their own
		// width, centred
		for (SmartArtLayout.Shape p : parents) {
			assertEquals(0.36 * 650, p.w, 1e-6);
			assertEquals((650 - 0.36 * 650) / 2, p.x, 1e-6);
		}
		// a descendantText at custScaleY 1.5 (0.8 x 1.5 = 1.2 of its row's h): its row's slot is that tall,
		// the column fitted to it, the parentText centred in it (s82-191bb65ce0-02's second row)
		String tall = "<dgm:pt modelId=\"pb\" type=\"pres\"><dgm:prSet presAssocID=\"a\" presName=\"descendantText\" "
				+ "custScaleY=\"150000\"/><dgm:spPr/></dgm:pt>";
		r = SmartArtLayout.layout(dataWith(tall, tree), def(blockList()), 650, 400);
		parents = named(r, "parentText");
		double row = 400 * AlgLinear.bisect(mid -> (1.2 + 1 + 0.05) * mid <= 1 + 1e-9);
		assertEquals(row, parents.get(0).h, 1e-6);
		assertEquals(1.2 * row, named(r, "descendantText").get(0).h, 1e-6);
		assertEquals(parents.get(0).y + (1.2 * row - row) / 2 + 0.05 * row + row, parents.get(1).y, 1e-6);
	}

	@Test
	public void hierarchyLevelsByWhatTheyDraw() throws Exception {
		// Hierarchy (findings 13.22): a composite stating h 0.667 w, its background at its top left and
		// its text 0.1 w in and 0.095 w down, reaching 0.6665 w: Word steps the levels, and fits the
		// tree, by what the composite draws
		String comp = "<dgm:layoutNode name=\"comp\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"background\" refType=\"w\" fact=\"0.9\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"background\" refType=\"w\" fact=\"0.5715\"")
				+ constr("type=\"t\" for=\"ch\" forName=\"background\"") + constr("type=\"l\" for=\"ch\" forName=\"background\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"text\" refType=\"w\" fact=\"0.9\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"text\" refType=\"w\" fact=\"0.5715\"")
				+ constr("type=\"t\" for=\"ch\" forName=\"text\" refType=\"w\" fact=\"0.095\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"text\" refType=\"w\" fact=\"0.1\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"background\"><dgm:alg type=\"sp\"/><dgm:shape type=\"roundRect\"/><dgm:presOf/>"
				+ "<dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"text\"><dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/><dgm:presOf axis=\"self\"/>"
				+ "<dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:layoutNode>";
		String layout = "<dgm:layoutNode name=\"top\"><dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"des\" forName=\"comp\" refType=\"w\"")
				+ constr("type=\"h\" for=\"des\" forName=\"comp\" refType=\"w\" fact=\"0.667\"")
				+ constr("type=\"sp\" for=\"des\" forName=\"root\" refType=\"h\" refFor=\"des\" refForName=\"comp\" fact=\"0.25\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"tops\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"root\"><dgm:alg type=\"hierRoot\"/><dgm:shape/><dgm:constrLst/><dgm:ruleLst/>" + comp
				+ "<dgm:layoutNode name=\"row\"><dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst/><dgm:ruleLst/>"
				+ "<dgm:forEach name=\"kids\" axis=\"ch\" ptType=\"node\"><dgm:layoutNode name=\"root\"><dgm:alg type=\"hierRoot\"/>"
				+ "<dgm:shape/><dgm:constrLst/><dgm:ruleLst/>" + comp + "</dgm:layoutNode></dgm:forEach>"
				+ "</dgm:layoutNode></dgm:layoutNode></dgm:forEach></dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(node("a", "0"), node("b", "a")), def(layout), 650, 400);
		List<SmartArtLayout.Shape> backs = named(r, "background");
		assertEquals(2, backs.size());
		SmartArtLayout.Shape top = backs.get(0), kid = backs.get(1);
		// the composite is 650 wide unscaled; its background 0.9 of it
		double s = top.w / (0.9 * 650);
		// the step: what the composite draws (0.6665 w) and sp (0.25 of its stated h)
		assertEquals((0.6665 + 0.25 * 0.667) * 650 * s, kid.y - top.y, 1e-6);
		// the fit by the drawn tree: 2 x 0.6665 + 0.16675 composite widths tall, on Word's grid
		assertEquals(AlgLinear.gridScale(400 / ((2 * 0.6665 + 0.25 * 0.667) * 650)), s, 1e-9);
	}

	@Test
	public void orgChartBendBelowAssistantsReports() throws Exception {
		// Organization Chart (findings 13.24): a report's elbow under an assistant band bends halfway
		// between the band's bottom, the assistant's own reports included, and the report's top
		// (the survey's s82-1908132b44-01, s82-1c6896fa8d-01)
		String box = "<dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/>";
		String sub = "<dgm:layoutNode name=\"subRow\"><dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst/><dgm:ruleLst/>"
				+ "<dgm:forEach name=\"subs\" axis=\"ch\" ptType=\"node\"><dgm:layoutNode name=\"subRoot\"><dgm:alg type=\"hierRoot\"/>"
				+ "<dgm:shape/><dgm:constrLst/><dgm:ruleLst/><dgm:layoutNode name=\"sub\">" + box + "</dgm:layoutNode>"
				+ "</dgm:layoutNode></dgm:forEach></dgm:layoutNode>";
		String layout = "<dgm:layoutNode name=\"top\"><dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"des\" forName=\"boss\" refType=\"w\"")
				+ constr("type=\"h\" for=\"des\" forName=\"boss\" refType=\"w\" fact=\"0.5\"")
				+ constr("type=\"w\" for=\"des\" forName=\"aide\" refType=\"w\"")
				+ constr("type=\"h\" for=\"des\" forName=\"aide\" refType=\"w\" fact=\"0.5\"")
				+ constr("type=\"w\" for=\"des\" forName=\"sub\" refType=\"w\"")
				+ constr("type=\"h\" for=\"des\" forName=\"sub\" refType=\"w\" fact=\"0.5\"")
				+ constr("type=\"w\" for=\"des\" forName=\"report\" refType=\"w\"")
				+ constr("type=\"h\" for=\"des\" forName=\"report\" refType=\"w\" fact=\"0.5\"")
				+ constr("type=\"sibSp\" for=\"des\" refType=\"w\" fact=\"0.1\"")
				+ constr("type=\"sp\" for=\"des\" refType=\"w\" fact=\"0.1\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"tops\" axis=\"ch\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"root\"><dgm:alg type=\"hierRoot\"/><dgm:shape/><dgm:constrLst/><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"boss\">" + box + "</dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"aides\"><dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst/><dgm:ruleLst/>"
				+ "<dgm:forEach name=\"as\" axis=\"ch\" ptType=\"asst\"><dgm:layoutNode name=\"aideRoot\"><dgm:alg type=\"hierRoot\"/>"
				+ "<dgm:shape/><dgm:constrLst/><dgm:ruleLst/><dgm:layoutNode name=\"aide\">" + box + "</dgm:layoutNode>" + sub
				+ "</dgm:layoutNode></dgm:forEach></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"reports\"><dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst/><dgm:ruleLst/>"
				+ "<dgm:forEach name=\"rs\" axis=\"ch\" ptType=\"nonAsst\">"
				+ "<dgm:forEach name=\"pt\" axis=\"precedSib\" ptType=\"parTrans\" st=\"-1\" cnt=\"1\">"
				+ "<dgm:layoutNode name=\"line\"><dgm:alg type=\"conn\">" + ELBOW + "</dgm:alg><dgm:shape type=\"conn\"/>"
				+ "<dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach>"
				+ "<dgm:layoutNode name=\"reportRoot\"><dgm:alg type=\"hierRoot\"/>"
				+ "<dgm:shape/><dgm:constrLst/><dgm:ruleLst/><dgm:layoutNode name=\"report\">" + box + "</dgm:layoutNode>"
				+ "</dgm:layoutNode></dgm:forEach></dgm:layoutNode></dgm:layoutNode></dgm:forEach></dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(node("m", "0"), new String[] { "a", "asst", "m" }, node("s", "a"),
				node("p", "m"), node("q", "m")), def(layout), 650, 400);
		SmartArtLayout.Shape aide = named(r, "aide").get(0), sub0 = named(r, "sub").get(0);
		List<SmartArtLayout.Shape> reports = named(r, "report"), lines = named(r, "line");
		assertEquals(2, reports.size());
		assertEquals(2, lines.size());
		// the assistant's own report hangs below it, and the band reaches down with it
		assertTrue(sub0.y > aide.y + aide.h);
		double bend = (sub0.y + sub0.h + reports.get(0).y) / 2;
		for (SmartArtLayout.Shape l : lines) {
			assertEquals(4, l.path.length);
			assertEquals(bend, l.y + l.path[1][1], 1e-6);
		}
	}

	/** A tree of hierRoots named lvl0, lvl1, ...: each a box over a row (linDir, secLinDir) of the next level. */
	private static String orgLevels(String[] hierAlign, String[] alignOff, String[] rowParams, int depth) {
		String inner = "";
		for (int i = depth - 1; i >= 0; i--) {
			String row = i == depth - 1 ? ""
					: "<dgm:layoutNode name=\"row" + i + "\"><dgm:alg type=\"hierChild\">" + rowParams[i] + "</dgm:alg><dgm:shape/>"
							+ "<dgm:constrLst/><dgm:ruleLst/><dgm:forEach name=\"k" + i + "\" axis=\"ch\" ptType=\"node\">" + inner
							+ "</dgm:forEach></dgm:layoutNode>";
			inner = "<dgm:layoutNode name=\"lvl" + i + "\"><dgm:alg type=\"hierRoot\">"
					+ (hierAlign[i] == null ? "" : "<dgm:param type=\"hierAlign\" val=\"" + hierAlign[i] + "\"/>") + "</dgm:alg>"
					+ "<dgm:shape/><dgm:constrLst>"
					+ (alignOff[i] == null ? "" : constr("type=\"alignOff\" val=\"" + alignOff[i] + "\"")) + "</dgm:constrLst>"
					+ "<dgm:ruleLst/><dgm:layoutNode name=\"box" + i + "\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/>"
					+ "<dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>" + row + "</dgm:layoutNode>";
		}
		StringBuilder sizes = new StringBuilder();
		for (int i = 0; i < depth; i++) {
			sizes.append(constr("type=\"w\" for=\"des\" forName=\"box" + i + "\" refType=\"w\""))
					.append(constr("type=\"h\" for=\"des\" forName=\"box" + i + "\" refType=\"w\" fact=\"0.5\""));
		}
		return "<dgm:layoutNode name=\"top\"><dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst>" + sizes
				+ constr("type=\"sibSp\" for=\"des\" refType=\"w\" fact=\"0.2\"") + constr("type=\"sp\" for=\"des\" refType=\"w\" fact=\"0.1\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"tops\" axis=\"ch\" ptType=\"node\">" + inner
				+ "</dgm:forEach></dgm:layoutNode>";
	}

	@Test
	public void orgChartLeftHangingByTheColumnsExtent() throws Exception {
		// Organization Chart's Left Hanging (findings 13.25, round cr082-orgchart o1-04): the column's whole
		// extent, its reports' own reports hung right of them included, ends alignOff of the manager's
		// width in from its right edge
		String col = "<dgm:param type=\"linDir\" val=\"fromT\"/>";
		String layout = orgLevels(new String[] { "tR", "tL", null }, new String[] { "0.25", "0.25", null },
				new String[] { col, col }, 3);
		SmartArtLayout.Result r = SmartArtLayout.layout(data(node("m", "0"), node("a", "m"), node("b", "m"), node("a1", "a"),
				node("b1", "b")), def(layout), 650, 400);
		SmartArtLayout.Shape m = named(r, "box0").get(0);
		List<SmartArtLayout.Shape> reports = named(r, "box1"), subs = named(r, "box2");
		double w = m.w;
		// each report's report hangs 0.25 of its width right of it
		assertEquals(reports.get(0).x + 0.25 * w, subs.get(0).x, 1e-6);
		// the column's right edge (its reports' reports) 0.25 w in from the manager's right edge
		assertEquals(m.x + m.w - 0.25 * w, subs.get(0).x + subs.get(0).w, 1e-6);
		assertEquals(m.x - 0.5 * w, reports.get(0).x, 1e-6);
	}

	@Test
	public void orgChartBothInRows() throws Exception {
		// Organization Chart's Both (findings 13.25, o1-07): reports alternate left and right of the
		// manager's centre line, a pair to a row; a row starts sp below the deeper of the pair above,
		// subtrees included
		String both = "<dgm:param type=\"linDir\" val=\"fromL\"/><dgm:param type=\"secLinDir\" val=\"fromT\"/>";
		String col = "<dgm:param type=\"linDir\" val=\"fromT\"/>";
		String layout = orgLevels(new String[] { null, "tL", null }, new String[] { null, "0.25", null },
				new String[] { both, col }, 3);
		SmartArtLayout.Result r = SmartArtLayout.layout(data(node("m", "0"), node("a", "m"), node("b", "m"), node("c", "m"),
				node("b1", "b")), def(layout), 650, 400);
		SmartArtLayout.Shape m = named(r, "box0").get(0);
		List<SmartArtLayout.Shape> reports = named(r, "box1");
		SmartArtLayout.Shape a = reports.get(0), b = reports.get(1), c = reports.get(2), b1 = named(r, "box2").get(0);
		double sp = 0.1 * m.w, sibSp = 0.2 * m.w, mid = m.x + m.w / 2;
		// a left, b right of the centre line, sibSp / 2 off it, in one row
		assertEquals(mid - sibSp / 2, a.x + a.w, 1e-6);
		assertEquals(mid + sibSp / 2, b.x, 1e-6);
		assertEquals(a.y, b.y, 1e-9);
		// c, left, starts below b's report, not below a
		assertEquals(b1.y + b1.h + sp, c.y, 1e-6);
		assertEquals(a.x, c.x, 1e-9);
	}

	@Test
	public void hierarchyStraightLines() throws Exception {
		// Horizontal Hierarchy (findings 13.10): a straight 1D line whose connector states its own h
		// is cached as a horizontal line down a box as long as the line and h thick (h scaled as the
		// tree was fitted), turned about its centre to the line's angle
		String straight = "<dgm:param type=\"dim\" val=\"1D\"/><dgm:param type=\"begPts\" val=\"bCtr\"/>"
				+ "<dgm:param type=\"endPts\" val=\"tCtr\"/><dgm:param type=\"endSty\" val=\"noArr\"/>";
		String layout = hierarchy(straight).replace("<dgm:presOf axis=\"self\"/><dgm:constrLst/>",
				"<dgm:presOf axis=\"self\"/><dgm:constrLst>" + constr("type=\"h\" val=\"5\"") + "</dgm:constrLst>");
		SmartArtLayout.Result r = SmartArtLayout.layout(data(node("a", "0"), node("b", "a"), node("c", "a")),
				def(layout), 650, 400);
		SmartArtLayout.Shape root = named(r, "node").get(0);
		double scale = AlgLinear.gridScale(650 / 1365.0);
		for (int i = 0; i < 2; i++) {
			SmartArtLayout.Shape line = named(r, "line").get(i), kid = named(r, "node2").get(i);
			double bx = root.x + root.w / 2, by = root.y + root.h, ex = kid.x + kid.w / 2, ey = kid.y;
			double length = Math.hypot(ex - bx, ey - by);
			assertEquals(length, line.w, 1e-6);
			assertEquals(5 * 72 / 25.4 * scale, line.h, 1e-6);
			assertEquals((bx + ex) / 2, line.x + line.w / 2, 1e-6);
			assertEquals((by + ey) / 2, line.y + line.h / 2, 1e-6);
			double angle = (Math.toDegrees(Math.atan2(ey - by, ex - bx)) + 360) % 360;
			assertEquals(angle, line.rot, 1e-3);
			assertEquals(2, line.path.length);
			assertEquals(line.h / 2, line.path[0][1], 1e-9);
			assertEquals(line.w, line.path[1][0], 1e-9);
		}
	}

	@Test
	public void hierarchyInALin() throws Exception {
		// Labeled Hierarchy (findings 13.10): a lin holding a hierarchy fits its natural size on Word's
		// bisection grid, both axes alike: unscaled 1365 x 715 (two 650 x 325 nodes under one, 65 apart)
		// in 650 x 400, so the width-limited scale 650 / 1365 on the grid
		String layout = "<dgm:layoutNode name=\"flow\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/>"
				+ "</dgm:alg><dgm:shape/><dgm:constrLst/><dgm:ruleLst/>"
				+ hierarchy("") + "</dgm:layoutNode>";
		// the hierarchy's sizes come from above it: move its constraints onto the lin
		String constraints = layout.substring(layout.indexOf("<dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst>")
				+ "<dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst>".length());
		constraints = constraints.substring(0, constraints.indexOf("</dgm:constrLst>"));
		layout = layout.replace("<dgm:shape/><dgm:constrLst/><dgm:ruleLst/><dgm:layoutNode name=\"top\">",
				"<dgm:shape/><dgm:constrLst>" + constraints + "</dgm:constrLst><dgm:ruleLst/><dgm:layoutNode name=\"top\">")
				.replace("<dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst>" + constraints + "</dgm:constrLst>",
						"<dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst/>");
		SmartArtLayout.Result r = SmartArtLayout.layout(data(node("a", "0"), node("b", "a"), node("c", "a")),
				def(layout), 650, 400);
		SmartArtLayout.Shape root = named(r, "node").get(0);
		double grid = AlgLinear.gridScale(650 / 1365.0);
		assertEquals(650 * grid, root.w, 1e-6);
		assertEquals(325 * grid, root.h, 1e-6);
		// centred along the flow, the lin's default
		assertEquals((400 - 715 * grid) / 2, root.y, 1e-6);
	}

	@Test
	public void hierarchyInALinShrunkShapeSecondStep() throws Exception {
		// Labeled Hierarchy's hand-shrunk shapes (Word's rounds cr082-lhedit 1 to 4, phase 5 findings section
		// 11): drawn top-kept, but measured at its own height centred on what it draws, and each hierRoot and
		// row centring what it measured on what it draws; the lin's fit is then cut by Word's step on the
		// frame over that measure times the frame over the drawn extent. hierarchyInALin's layout at
		// 650 x 300, height-limited: unscaled 1365 x 715
		String layout = "<dgm:layoutNode name=\"flow\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/>"
				+ "</dgm:alg><dgm:shape/><dgm:constrLst/><dgm:ruleLst/>"
				+ hierarchy("") + "</dgm:layoutNode>";
		String constraints = layout.substring(layout.indexOf("<dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst>")
				+ "<dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst>".length());
		constraints = constraints.substring(0, constraints.indexOf("</dgm:constrLst>"));
		layout = layout.replace("<dgm:shape/><dgm:constrLst/><dgm:ruleLst/><dgm:layoutNode name=\"top\">",
				"<dgm:shape/><dgm:constrLst>" + constraints + "</dgm:constrLst><dgm:ruleLst/><dgm:layoutNode name=\"top\">")
				.replace("<dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst>" + constraints + "</dgm:constrLst>",
						"<dgm:alg type=\"hierChild\"/><dgm:shape/><dgm:constrLst/>");
		String pres = "<dgm:pt modelId=\"pb\" type=\"pres\"><dgm:prSet presAssocID=\"b\" presName=\"node2\""
				+ " custScaleY=\"50000\"/><dgm:spPr/></dgm:pt>";
		SmartArtLayout.Result r = SmartArtLayout.layout(dataWith(pres, node("a", "0"), node("b", "a"), node("c", "a")),
				def(layout), 650, 300);
		SmartArtLayout.Shape root = named(r, "node").get(0);
		List<SmartArtLayout.Shape> kids = named(r, "node2");
		// the first fit, to the drawn extent (c keeps the tree 715 tall); b, a leaf in the root's row, measured
		// (1 - 0.5) / 4 of 325 taller: 755.625; the step on Word's 1/1024 grid
		double lo = AlgLinear.gridScale(300 / 715.0);
		double step = AlgLinear.gridScale((300 / (715 * lo)) * (300 / (755.625 * lo)));
		assertTrue(step < 1);
		assertEquals(325 * lo * step, root.h, 1e-6);
		assertEquals(0.5 * root.h, kids.get(0).h, 1e-6);
		assertEquals(kids.get(1).y, kids.get(0).y, 1e-9);
		// drawn centred along the flow
		assertEquals((300 - 715 * lo * step) / 2, root.y, 1e-6);
		// enlarged instead: measured at its own height inside what it draws, so no step
		r = SmartArtLayout.layout(dataWith(pres.replace("50000", "150000"), node("a", "0"), node("b", "a"),
				node("c", "a")), def(layout), 650, 300);
		assertEquals(325 * AlgLinear.gridScale(300 / 877.5), named(r, "node").get(0).h, 1e-6);
		// across, where the fit is width-limited (650 x 500): c narrowed to 50 % draws the tree 1040 wide, but
		// is measured 650 wide centred on what it draws, the row and the root centring theirs: 1202.5 (the
		// survey's s82-00e97867c4-01, three narrowed leaves)
		r = SmartArtLayout.layout(dataWith(pres.replace("presAssocID=\"b\"", "presAssocID=\"c\"")
				.replace("custScaleY", "custScaleX"), node("a", "0"), node("b", "a"), node("c", "a")), def(layout), 650, 500);
		double across = AlgLinear.gridScale(650 / 1040.0);
		double stepX = AlgLinear.gridScale((650 / (1040 * across)) * (650 / (1202.5 * across)));
		assertTrue(stepX < 1);
		assertEquals(650 * across * stepX, named(r, "node").get(0).w, 1e-6);
	}

	@Test
	public void bareUserVariableIsADeclaration() throws Exception {
		// Labeled Hierarchy's rectComp (findings 13.10): a bare <constr type="userA"/> declares the
		// variable; a value an ancestor set for it stands (here 0.25 of the frame's width)
		String inner = "<dgm:layoutNode name=\"inner\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"userA\"") + constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"userA\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"node\" refType=\"userA\"")
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"one\" axis=\"ch\" ptType=\"node\" cnt=\"1\">" + NODE
				+ "</dgm:forEach></dgm:layoutNode>";
		String layout = "<dgm:layoutNode name=\"outer\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"userA\" for=\"des\" refType=\"w\" fact=\"0.25\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ inner + "</dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(flat(1)), def(layout), 600, 400);
		SmartArtLayout.Shape n = named(r, "node").get(0);
		assertEquals(150, n.w, 1e-9);
		assertEquals(150, n.h, 1e-9);
	}

	@Test
	public void linCompositeFromUserVariable() throws Exception {
		// Horizontal Labeled Hierarchy's bands (findings 13.17): a lin's composite child sizing its part
		// from a user variable takes the part's extent along the flow, not its stated (the lin's) width
		String band = "<dgm:layoutNode name=\"band\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"userA\"") + constr("type=\"l\" for=\"ch\" forName=\"node\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"userA\" fact=\"1.2\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"node\" refType=\"h\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ NODE + "</dgm:layoutNode>";
		String layout = "<dgm:layoutNode name=\"flow\"><dgm:alg type=\"lin\"><dgm:param type=\"nodeHorzAlign\" val=\"l\"/>"
				+ "</dgm:alg><dgm:shape/><dgm:constrLst>" + constr("type=\"userA\" for=\"des\" val=\"50\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"band\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"band\" refType=\"h\"") + "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:forEach name=\"nodes\" axis=\"ch\" ptType=\"node\">" + band + "</dgm:forEach></dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(flat(2)), def(layout), 650, 400);
		List<SmartArtLayout.Shape> nodes = named(r, "node");
		// the port takes a user variable's literal as points (no layout gives one a literal and uses it as a
		// length, so Word's unit for it is unmeasured)
		double w = 1.2 * 50;
		assertEquals(w, nodes.get(0).w, 1e-6);
		// each band as wide as its node, from the lin's start, the second straight after the first
		assertEquals(0, nodes.get(0).x, 1e-6);
		assertEquals(w, nodes.get(1).x, 1e-6);
		// its part sized from the composite's own width instead: it keeps its stated width, the lin's
		r = SmartArtLayout.layout(data(flat(2)), def(layout.replace("refType=\"userA\" fact=\"1.2\"",
				"refType=\"w\" fact=\"0.5\"")), 650, 400);
		nodes = named(r, "node");
		assertEquals(nodes.get(0).w * 2, nodes.get(1).x - nodes.get(0).x, 1e-6);
	}
}
