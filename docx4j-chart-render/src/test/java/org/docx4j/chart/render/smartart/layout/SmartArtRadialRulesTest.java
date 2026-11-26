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
 * The rule Word's round cr090-radial settled (CR-090 phase 1; CR-090-notes/phase1-findings.md): a ring whose first
 * rule lets its items' width fall to a smaller factor of the hub is laid out at the rule's state, unless its items'
 * text then fits only at a clearly smaller size (Diverging Radial). A synthetic layout shaped like Diverging Radial's.
 */
public class SmartArtRadialRulesTest {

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


	private static final String SENTENCE = "A longer label of several words that will not fit on one";

	/** Diverging Radial's ring: the spokes 1.25 of the hub, sp 0.4 of it, and (with {@code rule}) a first rule on the spokes' w of fact 1. */
	private static SmartArtLayout.Result ring(boolean rule, double w, double h, SmartArtLayout.TextMeasure measure, String... labels) throws Exception {
		return ring(rule, w, h, measure, 0, labels);
	}

	/** As above; {@code customSz} > 0: the spokes' text custom (custT) at that size, in hundredths of a point. */
	private static SmartArtLayout.Result ring(boolean rule, double w, double h, SmartArtLayout.TextMeasure measure, int customSz, String... labels)
			throws Exception {
		String ellipse = "<dgm:alg type=\"tx\"/><dgm:shape type=\"ellipse\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ constr("type=\"h\" refType=\"w\"") + constr("type=\"tMarg\" refType=\"primFontSz\" fact=\"0.05\"")
				+ constr("type=\"bMarg\" refType=\"primFontSz\" fact=\"0.05\"") + constr("type=\"lMarg\" refType=\"primFontSz\" fact=\"0.05\"")
				+ constr("type=\"rMarg\" refType=\"primFontSz\" fact=\"0.05\"")
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>";
		String layout = "<dgm:layoutNode name=\"cycle\"><dgm:alg type=\"cycle\"><dgm:param type=\"stAng\" val=\"0\"/>"
				+ "<dgm:param type=\"spanAng\" val=\"360\"/><dgm:param type=\"ctrShpMap\" val=\"fNode\"/></dgm:alg><dgm:shape/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"centerShape\" refType=\"w\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"centerShape\" op=\"equ\" fact=\"1.25\"")
				+ constr("type=\"sp\" refType=\"w\" refFor=\"ch\" refForName=\"centerShape\" op=\"equ\" fact=\"0.4\"")
				+ constr("type=\"sibSp\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.3\"")
				+ constr("type=\"primFontSz\" for=\"ch\" forName=\"centerShape\" val=\"65\"")
				+ constr("type=\"primFontSz\" for=\"des\" forName=\"node\" op=\"equ\" val=\"65\"")
				+ constr("type=\"primFontSz\" for=\"des\" forName=\"node\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"centerShape\" op=\"lte\"")
				+ "</dgm:constrLst><dgm:ruleLst>"
				+ (rule ? "<dgm:rule type=\"w\" for=\"ch\" forName=\"node\" val=\"NaN\" fact=\"1\" max=\"NaN\"/>"
						+ "<dgm:rule type=\"w\" for=\"ch\" forName=\"node\" val=\"NaN\" fact=\"0.9\" max=\"NaN\"/>" : "")
				+ "</dgm:ruleLst><dgm:forEach name=\"hub\" axis=\"ch\" ptType=\"node\" cnt=\"1\">"
				+ "<dgm:layoutNode name=\"centerShape\">" + ellipse + "</dgm:layoutNode>"
				+ "<dgm:forEach name=\"spokes\" axis=\"ch\"><dgm:forEach name=\"n\" axis=\"self\" ptType=\"node\">"
				+ "<dgm:layoutNode name=\"node\">" + ellipse + "</dgm:layoutNode>"
				+ "</dgm:forEach></dgm:forEach></dgm:forEach></dgm:layoutNode>";
		String[][] nodes = new String[labels.length + 1][];
		nodes[0] = node("Hub", "0");
		for (int i = 0; i < labels.length; i++) {
			nodes[i + 1] = node(labels[i], "Hub");
		}
		return SmartArtLayout.layout(data("", customSz > 0 ? java.util.Arrays.asList(labels) : null, customSz, nodes), def(layout), w, h, measure);
	}

	private static double share(SmartArtLayout.Result r) {
		return named(r, "node").get(0).w / named(r, "centerShape").get(0).w;
	}

	@Test
	public void aRingIsLaidOutAtItsItemsFirstWidthRule() throws Exception {
		// Diverging Radial, round cr090-radial u06-01 to -06: the spokes stated at 1.25 of the hub, the first rule 1: Word's
		// hub and spokes are one size (128.86 pt each at 650 x 400 for the 112.99 and 141.24 of the constraint), with one
		// letter, one word or a sentence a spoke
		SmartArtLayout.Result stated = ring(false, 650, 400, null, "One", "Two", "Three");
		assertEquals(1.25, share(stated), 1e-9);
		assertEquals(113.0, named(stated, "centerShape").get(0).w, 0.1);
		SmartArtLayout.Result ruled = ring(true, 650, 400, null, "One", "Two", "Three");
		assertEquals(1.0, share(ruled), 1e-9);
		assertEquals(128.9, named(ruled, "centerShape").get(0).w, 0.2);
		// the ring's radius the hub's and a spoke's half widths and sp (0.4 of the hub): 1.4 of the hub
		SmartArtLayout.Shape hub = named(ruled, "centerShape").get(0), top = named(ruled, "node").get(0);
		assertEquals(1.4 * hub.w, (hub.y + hub.h / 2) - (top.y + top.h / 2), 0.5);
		// with text measured: one word and a sentence a spoke at 650 x 400 take the rule too (the sentence at 15 pt for 16)
		assertEquals(1.0, share(ring(true, 650, 400, MEASURE, "One", "Two", "Three")), 1e-9);
		assertEquals(1.0, share(ring(true, 650, 400, MEASURE, SENTENCE + " a", SENTENCE + " b", SENTENCE + " c")), 1e-9);
	}

	@Test
	public void theRuleIsNotTakenWhereTheItemsTextWouldBeClearlySmaller() throws Exception {
		// u06-07: a sentence a spoke at 400 x 400: Word's spokes stay 1.25 of the hub (128.26 and 102.61 pt), their text
		// 15 pt where the rule's state (116.6 pt spokes) would hold it at 13
		SmartArtLayout.Result r = ring(true, 400, 400, MEASURE, SENTENCE + " a", SENTENCE + " b", SENTENCE + " c");
		assertEquals(1.25, share(r), 1e-9);
		assertEquals(102.6, named(r, "centerShape").get(0).w, 0.3);
		// one letter a spoke in the same frame takes it (u06-03: 116.60 each)
		assertEquals(1.0, share(ring(true, 400, 400, MEASURE, "A", "B", "C")), 1e-9);
	}

	@Test
	public void customTextIsJudgedByTheSizeItWouldBeFittedAt() throws Exception {
		// the survey's s82-301bc1f28f-02: every text custom (custT), Word's spokes at the constraint's 1.25 of the hub,
		// their labels long for their size. Custom text keeps its size in either state, so it is judged by the size it
		// would be fitted at: the sentence of the test above, custom at 9 pt, stays at 1.25 at 400 x 400 and takes the
		// rule at 650 x 400, as it does fitted
		assertEquals(1.25, share(ring(true, 400, 400, MEASURE, 900, SENTENCE + " a", SENTENCE + " b", SENTENCE + " c")), 1e-9);
		assertEquals(1.0, share(ring(true, 650, 400, MEASURE, 900, SENTENCE + " a", SENTENCE + " b", SENTENCE + " c")), 1e-9);
	}
}
