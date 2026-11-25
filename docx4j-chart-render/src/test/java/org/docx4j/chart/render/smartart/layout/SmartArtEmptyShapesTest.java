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
 * CR-082 phase 8: shapes the engine dropped that Word caches. A line of no height (a rule: Tab List's, Lined List's), and
 * a hidden text box with no text where the layout states no bullets (Small Dots' descText, Alternating Circle Process's
 * bigDesc); one that states them (bulletEnabled, even false; stBulletLvl) still left out, as Word leaves it.
 */
public class SmartArtEmptyShapesTest {

	private static final String NS = "xmlns:dgm=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"";

	/** Two nodes, no children: every description box empty */
	private static CTDataModel data() throws Exception {
		StringBuilder pts = new StringBuilder("<dgm:pt modelId=\"0\" type=\"doc\"><dgm:prSet/><dgm:spPr/>"
				+ "<dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></dgm:t></dgm:pt>");
		StringBuilder cxns = new StringBuilder();
		for (int i = 0; i < 2; i++) {
			pts.append("<dgm:pt modelId=\"n").append(i).append("\"><dgm:prSet/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:r>")
					.append("<a:rPr lang=\"en-US\"/><a:t>Item ").append(i).append("</a:t></a:r></a:p></dgm:t></dgm:pt>");
			pts.append("<dgm:pt modelId=\"p").append(i).append("\" type=\"parTrans\"/><dgm:pt modelId=\"s").append(i).append("\" type=\"sibTrans\"/>");
			cxns.append("<dgm:cxn modelId=\"c").append(i).append("\" srcId=\"0\" destId=\"n").append(i).append("\" srcOrd=\"").append(i)
					.append("\" destOrd=\"0\" parTransId=\"p").append(i).append("\" sibTransId=\"s").append(i).append("\"/>");
		}
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:dataModel " + NS + "><dgm:ptLst>" + pts + "</dgm:ptLst><dgm:cxnLst>"
				+ cxns + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>"));
	}

	private static String box(String name, double t, double h) {
		return "<dgm:constr type=\"l\" for=\"ch\" forName=\"" + name + "\"/>"
				+ "<dgm:constr type=\"t\" for=\"ch\" forName=\"" + name + "\" refType=\"h\" fact=\"" + t + "\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"" + name + "\" refType=\"w\"/>"
				+ (h == 0 ? "<dgm:constr type=\"h\" for=\"ch\" forName=\"" + name + "\" val=\"0\"/>"
						: "<dgm:constr type=\"h\" for=\"ch\" forName=\"" + name + "\" refType=\"h\" fact=\"" + h + "\"/>");
	}

	/** A hidden text box for the node's descendants; vars and alg params as given */
	private static String desc(String name, String vars, String params) {
		return "<dgm:layoutNode name=\"" + name + "\">" + (vars.isEmpty() ? "" : "<dgm:varLst>" + vars + "</dgm:varLst>")
				+ "<dgm:alg type=\"tx\">" + params + "</dgm:alg><dgm:shape type=\"rect\" hideGeom=\"1\"/>"
				+ "<dgm:presOf axis=\"des\" ptType=\"node\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>";
	}

	private static CTDiagramDefinition def() throws Exception {
		return def("");
	}

	/** As below, more layout nodes in each item (laid out over its lower half) */
	private static CTDiagramDefinition def(String more) throws Exception {
		String item = "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ box("title", 0, 0.4) + box("rule", 0.45, 0) + box("desc", 0.5, 0.5) + box("descBullets", 0.5, 0.5)
				+ box("descBulletsFalse", 0.5, 0.5) + box("descLevel", 0.5, 0.5) + "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"title\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\" ptType=\"node\"/>"
				+ "<dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"rule\"><dgm:alg type=\"sp\"/><dgm:shape type=\"line\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/>"
				+ "</dgm:layoutNode>"
				+ desc("desc", "<dgm:chMax val=\"0\"/>", "")
				+ desc("descBullets", "<dgm:bulletEnabled val=\"1\"/>", "")
				+ desc("descBulletsFalse", "<dgm:bulletEnabled/>", "")
				+ desc("descLevel", "", "<dgm:param type=\"stBulletLvl\" val=\"1\"/>")
				+ more + "</dgm:layoutNode>";
		String root = "<dgm:layoutNode name=\"root\"><dgm:alg type=\"lin\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"item\" refType=\"w\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"item\" refType=\"h\"/>"
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">" + item + "</dgm:forEach></dgm:layoutNode>";
		return (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:layoutDef " + NS + " uniqueId=\"test\">" + root + "</dgm:layoutDef>"));
	}

	private static List<SmartArtLayout.Shape> named(SmartArtLayout.Result r, String name) {
		assertNull(r.declined, r.declined);
		List<SmartArtLayout.Shape> out = new ArrayList<>();
		for (SmartArtLayout.Shape s : r.shapes) {
			if (name.equals(s.layoutNode)) out.add(s);
		}
		return out;
	}

	@Test
	public void aRuleOfNoHeightIsDrawn() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(), def(), 400, 200);
		List<SmartArtLayout.Shape> rules = named(r, "rule");
		assertEquals(2, rules.size());
		for (SmartArtLayout.Shape s : rules) {
			assertEquals("line", s.preset);
			assertEquals(0, s.h, 1e-9);
			assertTrue(s.w > 0);
		}
	}

	@Test
	public void anEmptyHiddenTextBoxIsDrawnWhereNoBulletsAreStated() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(), def(), 400, 200);
		assertEquals(2, named(r, "title").size());
		List<SmartArtLayout.Shape> desc = named(r, "desc");
		assertEquals(2, desc.size());
		assertTrue(desc.get(0).text.trim().isEmpty());
		// a box that states bullets, as Word leaves it out
		assertEquals(0, named(r, "descBullets").size());
		assertEquals(0, named(r, "descBulletsFalse").size());
		assertEquals(0, named(r, "descLevel").size());
	}

	/** Two nodes whose transitions carry numbers ("1", "2"), as Numbered Dots' data does */
	private static CTDataModel numbered() throws Exception {
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString(XmlUtils.marshaltoString(data())
				.replace("<dgm:pt modelId=\"s0\" type=\"sibTrans\"/>", sib("s0", "1"))
				.replace("<dgm:pt modelId=\"s1\" type=\"sibTrans\"/>", sib("s1", "2"))));
	}

	private static String sib(String id, String t) {
		return "<dgm:pt modelId=\"" + id + "\" type=\"sibTrans\"><dgm:prSet/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-US\"/>"
				+ "<a:t>" + t + "</a:t></a:r></a:p></dgm:t></dgm:pt>";
	}

	/**
	 * Numbered Dots' shape: each item a composite whose number circle presents the item's transition (a forEach over the
	 * following transition), and a straight connector, no arrowheads, from one item's circle to the next's (srcNode and
	 * dstNode numCircle), its pads 0 (begPad, endPad stated with no value, as Numbered Dots states them), presenting the same
	 * transition
	 */
	private static CTDiagramDefinition dots() throws Exception {
		return dots("");
	}

	/** As below, more layout nodes beside each connector, presenting its transition */
	private static CTDiagramDefinition dots(String withConnector) throws Exception {
		String item = "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"l\" for=\"ch\" forName=\"numCircle\" refType=\"w\" fact=\"0.25\"/>"
				+ "<dgm:constr type=\"t\" for=\"ch\" forName=\"numCircle\" refType=\"h\" fact=\"0.25\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"numCircle\" refType=\"w\" fact=\"0.5\"/>"
				+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"numCircle\" refType=\"w\" fact=\"0.5\"/>"
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"num\" axis=\"followSib\" ptType=\"sibTrans\" hideLastTrans=\"0\" cnt=\"1\">"
				+ "<dgm:layoutNode name=\"numCircle\"><dgm:alg type=\"tx\"/><dgm:shape type=\"ellipse\"/><dgm:presOf axis=\"self\"/>"
				+ "<dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach></dgm:layoutNode>";
		String conn = "<dgm:forEach name=\"sibs\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\"><dgm:layoutNode name=\"connector\">"
				+ "<dgm:alg type=\"conn\"><dgm:param type=\"srcNode\" val=\"numCircle\"/><dgm:param type=\"dstNode\" val=\"numCircle\"/>"
				+ "<dgm:param type=\"begSty\" val=\"noArr\"/><dgm:param type=\"endSty\" val=\"noArr\"/><dgm:param type=\"connRout\" val=\"stra\"/></dgm:alg>"
				+ "<dgm:shape type=\"conn\"/><dgm:presOf axis=\"self\"/><dgm:constrLst><dgm:constr type=\"connDist\"/><dgm:constr type=\"begPad\"/><dgm:constr type=\"endPad\"/>"
				+ "<dgm:constr type=\"stemThick\" refType=\"h\" fact=\"0.0125\"/></dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>" + withConnector
				+ "</dgm:forEach>";
		String root = "<dgm:layoutNode name=\"root\"><dgm:alg type=\"lin\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"item\" refType=\"w\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"item\" refType=\"h\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"connector\" refType=\"w\" fact=\"0.05\"/>"
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">" + item + conn + "</dgm:forEach></dgm:layoutNode>";
		return (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:layoutDef " + NS + " uniqueId=\"test\">" + root + "</dgm:layoutDef>"));
	}

	@Test
	public void aConnectorJoinsTheNamedShapesWithinItsItems() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(numbered(), dots(), 400, 200, org.docx4j.chart.render.api.DiagramTextMeasures
				.of(org.docx4j.model.chart.ChartFonts.of("Aptos Display", "Aptos", null), org.docx4j.model.color.ThemeColors.of((org.docx4j.dml.Theme) null)));
		List<SmartArtLayout.Shape> circles = named(r, "numCircle");
		List<SmartArtLayout.Shape> conns = named(r, "connector");
		assertEquals(2, circles.size());
		// between the two circles; the last transition has no next item to reach
		assertEquals(1, conns.size());
		SmartArtLayout.Shape c = conns.get(0);
		assertEquals("rect", c.preset);
		SmartArtLayout.Shape a = circles.get(0), b = circles.get(1);
		assertEquals(a.x + a.w, c.x, 1e-6);
		assertEquals(b.x, c.x + c.w, 1e-6);
		// its text, the transition's number, at the circle's size, not fitted to a bar 2.5pt high
		assertEquals("1", c.text.trim());
		assertEquals(a.fontPt, c.fontPt);
		assertTrue(c.fontPt > 10);
	}

	@Test
	public void anEmptyCarrierOfAVisibleShapeIsNoShape() throws Exception {
		// a hidden text box carrying the text of a visible shape of its point (Phased Process's circ1Tx, lProcess2's
		// textNode): with text, folded into it; empty, no shape of its own, the visible one drawn once (review, phase 8)
		String more = "<dgm:layoutNode name=\"circle\"><dgm:alg type=\"sp\"/><dgm:shape type=\"ellipse\"/>"
				+ "<dgm:presOf axis=\"self\" ptType=\"node\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"circleTx\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\" hideGeom=\"1\"/>"
				+ "<dgm:presOf axis=\"self\" ptType=\"node\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>";
		// the second item's text deleted
		CTDataModel data = (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString(XmlUtils.marshaltoString(data())
				.replace("<a:t>Item 1</a:t>", "<a:t></a:t>")));
		SmartArtLayout.Result r = SmartArtLayout.layout(data, def(more), 400, 200);
		List<SmartArtLayout.Shape> circles = named(r, "circle");
		assertEquals(2, circles.size());
		assertEquals(0, named(r, "circleTx").size());
		// the first circle carries its item's text, folded from its carrier
		assertEquals("Item 0", circles.get(0).text.trim());
		// with no visible shape of its point to fold into, kept (Small Dots' descText)
		assertEquals(2, named(r, "desc").size());
	}

	@Test
	public void anEmptyHiddenTextBoxPresentingATransitionIsLeftOut() throws Exception {
		// a node's own text box that presents its transition (equation2's connectorText): on a transition, as Word leaves
		// it out (review, phase 8). Every item's transition shown; the last item's, where hidden, presents nothing and is
		// kept as a description with nothing to describe is (unmeasured)
		String more = "<dgm:layoutNode name=\"transText\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\" hideGeom=\"1\"/>"
				+ "<dgm:presOf axis=\"followSib\" ptType=\"sibTrans\" hideLastTrans=\"0\" cnt=\"1\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(), def(more), 400, 200);
		assertEquals(0, named(r, "transText").size());
	}

	@Test
	public void aLabelledArrowsTextIsItsCarriersAlone() throws Exception {
		// Basic Process's shape: titles joined by an arrow, its label in a hidden text box presenting the transition
		// (connectorText). The label is the carrier's: the arrow itself has no text (review, phase 8)
		String item = "<dgm:layoutNode name=\"title\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\" ptType=\"node\"/>"
				+ "<dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>";
		String arrow = "<dgm:forEach name=\"sibs\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\"><dgm:layoutNode name=\"connector\">"
				+ "<dgm:alg type=\"conn\"/><dgm:shape type=\"conn\"/><dgm:presOf axis=\"self\"/><dgm:constrLst><dgm:constr type=\"connDist\"/>"
				+ "<dgm:constr type=\"begPad\"/><dgm:constr type=\"endPad\"/></dgm:constrLst><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"connTx\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\" hideGeom=\"1\"/><dgm:presOf axis=\"self\"/>"
				+ "<dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode></dgm:forEach>";
		String root = "<dgm:layoutNode name=\"root\"><dgm:alg type=\"lin\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"title\" refType=\"w\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"title\" refType=\"h\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"connector\" refType=\"w\" fact=\"0.2\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"connTx\" refType=\"w\" fact=\"0.2\"/>"
				+ "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">" + item + arrow + "</dgm:forEach></dgm:layoutNode>";
		CTDiagramDefinition def = (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:layoutDef " + NS + " uniqueId=\"test\">" + root
				+ "</dgm:layoutDef>"));
		SmartArtLayout.Result r = SmartArtLayout.layout(numbered(), def, 400, 200, org.docx4j.chart.render.api.DiagramTextMeasures
				.of(org.docx4j.model.chart.ChartFonts.of("Aptos Display", "Aptos", null), org.docx4j.model.color.ThemeColors.of((org.docx4j.dml.Theme) null)));
		List<SmartArtLayout.Shape> conns = named(r, "connector");
		assertEquals(1, conns.size());
		assertNull(conns.get(0).fontPt);
		assertNull(conns.get(0).textBody);
		List<SmartArtLayout.Shape> labels = named(r, "connTx");
		assertTrue(labels.size() >= 1);
		assertTrue(labels.get(0).fontPt != null && "1".equals(labels.get(0).text.trim()));
	}
}
