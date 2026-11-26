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
 * The rule Word's round cr082-open4 settled (CR-082 phase 8, the twelfth step; phase8-findings.md section 17): the root
 * composite centres its children counting a nested composite by its box and by what its children take once it has
 * aligned them, a hand-scaled part past the box included (U43, Phased Process). Synthetic layouts.
 */
public class SmartArtOpen4RoundTest {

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


	// ---- U43: a nested composite's hand-scaled part past its box, at the root

	/**
	 * A root composite holding a band (80..360 of 400) and a nested composite (100..300) holding a circle, with or
	 * without a placeholder the composite's size; the circle the whole composite, or with the placeholder its top half.
	 */
	private static SmartArtLayout.Result nested(String presPts, boolean placeholder) throws Exception {
		return nested(presPts, placeholder, false);
	}

	/** As above; {@code full}: the nested composite the whole frame high. */
	private static SmartArtLayout.Result nested(String presPts, boolean placeholder, boolean full) throws Exception {
		return nested(presPts, placeholder, full, true);
	}

	/** As above; {@code ar}: the nested composite keeps its box's aspect by an ar parameter (round cr082-open5: its aspect decides, not the root's). */
	private static SmartArtLayout.Result nested(String presPts, boolean placeholder, boolean full, boolean ar) throws Exception {
		return nested(presPts, placeholder, full, ar, false);
	}

	/** As above; {@code rootAr}: the root keeps the frame's aspect (650 x 400) by an ar parameter. */
	private static SmartArtLayout.Result nested(String presPts, boolean placeholder, boolean full, boolean ar, boolean rootAr) throws Exception {
		String mid = "<dgm:layoutNode name=\"mid\"><dgm:alg type=\"composite\">" + (ar ? "<dgm:param type=\"ar\" val=\"" + (full ? "0.8125" : "1.625") + "\"/>" : "") + "</dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"circ\" refType=\"w\"")
				+ constr("type=\"h\" for=\"ch\" forName=\"circ\" refType=\"h\"" + (placeholder ? " fact=\"0.5\"" : ""))
				+ constr("type=\"w\" for=\"ch\" forName=\"ph\" refType=\"w\"") + constr("type=\"h\" for=\"ch\" forName=\"ph\" refType=\"h\"")
				+ "</dgm:constrLst><dgm:ruleLst/>" + sp("circ", "ellipse", "")
				+ (placeholder ? "<dgm:layoutNode name=\"ph\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>" : "")
				+ "</dgm:layoutNode>";
		String root = "<dgm:layoutNode name=\"root\"><dgm:alg type=\"composite\">" + (rootAr ? "<dgm:param type=\"ar\" val=\"1.625\"/>" : "") + "</dgm:alg><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ constr("type=\"w\" for=\"ch\" forName=\"band\" refType=\"w\" fact=\"0.4\"") + constr("type=\"h\" for=\"ch\" forName=\"band\" refType=\"h\" fact=\"0.7\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"band\"") + constr("type=\"t\" for=\"ch\" forName=\"band\" refType=\"h\" fact=\"0.2\"")
				+ constr("type=\"l\" for=\"ch\" forName=\"mid\" refType=\"w\" fact=\"0.5\"") + constr("type=\"t\" for=\"ch\" forName=\"mid\" refType=\"h\" fact=\"" + (full ? "0" : "0.25") + "\"")
				+ constr("type=\"w\" for=\"ch\" forName=\"mid\" refType=\"w\" fact=\"0.5\"") + constr("type=\"h\" for=\"ch\" forName=\"mid\" refType=\"h\" fact=\"" + (full ? "1" : "0.5") + "\"")
				+ "</dgm:constrLst><dgm:ruleLst/>" + sp("band", "rect", "") + mid + "</dgm:layoutNode>";
		return SmartArtLayout.layout(data(presPts, null, 0, node("a", "0")), def(root), 650, 400);
	}

	@Test
	public void theRootCountsANestedCompositesScaledPartPastItsBox() throws Exception {
		// Phased Process, round cr082-open4 s02-03 and -04: circ1 (in middleComposite) at custScaleY 150 % and 200 % reaches
		// above everything else, and Word centres the content with it (6.56 and 19.09 pt down), shrinking nothing. Here the
		// band and the composite's box take 80..360 unedited, centred 20 pt up; the circle at 200 % takes 0..400, so nothing
		// moves
		SmartArtLayout.Result plain = nested("", false);
		assertEquals(60.0, named(plain, "band").get(0).y, 1e-6);
		assertEquals(80.0, named(plain, "circ").get(0).y, 1e-6);
		SmartArtLayout.Result r = nested(pres("0", "circ", "custScaleY=\"200000\""), false);
		assertEquals(80.0, named(r, "band").get(0).y, 1e-6);
		assertEquals(0.0, named(r, "circ").get(0).y, 1e-6);
		assertEquals(400.0, named(r, "circ").get(0).h, 1e-6);
		// at 150 % (50..350) the content is 50..360, centred 5 pt up
		SmartArtLayout.Result s = nested(pres("0", "circ", "custScaleY=\"150000\""), false);
		assertEquals(75.0, named(s, "band").get(0).y, 1e-6);
		assertEquals(45.0, named(s, "circ").get(0).y, 1e-6);
		// its box counts with its content: the composite the frame's height, its circle at 50 % (100..300) inside the
		// band's 80..360: the composite's 0..400 stands and nothing moves
		SmartArtLayout.Result t = nested(pres("0", "circ", "custScaleY=\"50000\""), false, true);
		assertEquals(80.0, named(t, "band").get(0).y, 1e-6);
		assertEquals(100.0, named(t, "circ").get(0).y, 1e-6);
	}

	@Test
	public void aCompositeCentringItsOwnContentCountsAsItWillStand() throws Exception {
		// Cycle Matrix's circle centres its scaled quadrant with its placeholder (round cr082-open3 r05-10, -11): the root
		// counts the composite as it will stand, not its content before that. Here the circle (100..200, the composite's top
		// half) at 400 % takes -50..350, the composite centres it with its placeholder (0..400, 50 down), and the root moves
		// nothing; counted before the composite's own centring it would be -50..360 and everything 45 pt down
		SmartArtLayout.Result r = nested(pres("0", "circ", "custScaleY=\"400000\""), true, false, false);
		assertEquals(80.0, named(r, "band").get(0).y, 1e-6);
		assertEquals(0.0, named(r, "circ").get(0).y, 1e-6);
		assertEquals(400.0, named(r, "circ").get(0).h, 1e-6);
	}

	@Test
	public void aPartCarriedPastTheFrameLaysTheDiagramOutAgainSmaller() throws Exception {
		// Cycle Matrix, rounds cr082-open3 r05-11 and cr082-open4 s01-02 to -04, -07: the circle centres its scaled quadrant
		// with its placeholder, the placeholder goes past the frame by half the overshoot, and Word's diagram is frame /
		// (frame + that) of itself about the frame's centre (400 / 410.25, 400 / 431.90, 400 / 416). Here the composite is
		// the frame's height, its circle (0..200) at 150 % takes -50..250, centred with the placeholder 25 down: the
		// placeholder 25 past the bottom, so the second layout is 400 / 425 of the first
		double f = 400.0 / 425;
		SmartArtLayout.Result r = nested(pres("0", "circ", "custScaleY=\"150000\""), true, true);
		SmartArtLayout.Shape circ = named(r, "circ").get(0), band = named(r, "band").get(0);
		assertEquals(300 * f, circ.h, 1e-6);
		assertEquals(325.0, circ.x, 1e-6);
		assertEquals(325 * f, circ.w, 1e-6);
		assertEquals((400 - 400 * f) / 2 - 25 * f, circ.y, 1e-6);
		assertEquals(280 * f, band.h, 1e-6);
		assertEquals((650 - 650 * f) / 2, band.x, 1e-6);
		assertEquals((400 - 400 * f) / 2 + 80 * f, band.y, 1e-6);
		// under a nested composite that keeps no aspect nothing is laid out again, whatever the root keeps (Titled
		// Matrix, round cr082-open op04-03 and round cr082-open5 t02-04, -05: its tiles carried 10 and 25 pt past the
		// frame's top stay their size, under a root given an ar too)
		for (boolean rootAr : new boolean[] { false, true }) {
			SmartArtLayout.Shape free = named(nested(pres("0", "circ", "custScaleY=\"150000\""), true, true, false, rootAr), "circ").get(0);
			assertEquals(300.0, free.h, 1e-6);
			assertEquals(-25.0, free.y, 1e-6);
		}
		// the scaled content inside the frame before the composite centres it: nothing is laid out again (Cycle Matrix
		// under a root with no ar, the circle 320 of the 400: quadrant1 at 150 % 16.40 past the circle, 8.20 down; round
		// cr082-open5 t01-04). The composite half the frame's height (100..300), its circle (100..200) at 250 %: 25..275,
		// centred with the placeholder 37.5 down (62.5..337.5 with the placeholder), and the root's content, 62.5..360 with
		// the band, 11.25 up
		SmartArtLayout.Shape inside = named(nested(pres("0", "circ", "custScaleY=\"250000\""), true), "circ").get(0);
		assertEquals(250.0, inside.h, 1e-6);
		assertEquals(51.25, inside.y, 1e-6);
		// past the frame before it is centred, though nothing is past it after: laid out again by the move (t01-05: 11.04
		// past the frame, the content 25.52 down, the diagram 400 / 425.7 of itself). The circle at 400 %: -50..350, 50
		// down to 0..400, the second layout 400 / 450 of the first
		double g = 400.0 / 450;
		SmartArtLayout.Shape past = named(nested(pres("0", "circ", "custScaleY=\"400000\""), true), "circ").get(0);
		assertEquals(400 * g, past.h, 1e-6);
		assertEquals((400 - 400 * g) / 2, past.y, 1e-6);
	}
}
