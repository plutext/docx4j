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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.XmlUtils;
import org.docx4j.chart.render.api.DiagramTextMeasures;
import org.docx4j.dml.CTRegularTextRun;
import org.docx4j.dml.CTTextBody;
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.junit.Test;

/**
 * CR-082 phase 4, the port's step 2: a layout's text fitted as Word fits it, on a block list built
 * here (a lin of tx nodes, their primFontSz shared, a rule letting it shrink to 5 pt).
 */
public class SmartArtTextFitTest {

	private static final String NS = "xmlns:dgm=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"";

	/**
	 * A block list of its own: nodes in a row, each 0.6 as tall as wide; their size shared (65 pt
	 * from the diagram, op equ), with a literal 20 pt of the node's own that the diagram's overrides
	 * (Phased Process's case, there without op); margins 0.3 of the size, rMarg = lMarg (Trapezoid
	 * List's).
	 */
	private static final String LAYOUT = "<dgm:layoutDef " + NS + " uniqueId=\"test/blocks\">"
			+ "<dgm:layoutNode name=\"diagram\"><dgm:alg type=\"lin\"/><dgm:shape/>"
			+ "<dgm:constrLst>"
			+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"node\" refType=\"w\"/>"
			+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.6\"/>"
			+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"sibTrans\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.1\"/>"
			+ "<dgm:constr type=\"primFontSz\" for=\"ch\" forName=\"node\" op=\"equ\" val=\"65\"/>"
			+ "</dgm:constrLst><dgm:ruleLst/>"
			+ "<dgm:forEach name=\"Name0\" axis=\"ch\" ptType=\"node\">"
			+ "<dgm:layoutNode name=\"node\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/>"
			+ "<dgm:presOf axis=\"desOrSelf\" ptType=\"node\"/>"
			+ "<dgm:constrLst>"
			+ "<dgm:constr type=\"primFontSz\" val=\"20\"/>"
			+ "<dgm:constr type=\"tMarg\" refType=\"primFontSz\" fact=\"0.3\"/>"
			+ "<dgm:constr type=\"bMarg\" refType=\"primFontSz\" fact=\"0.3\"/>"
			+ "<dgm:constr type=\"lMarg\" refType=\"primFontSz\" fact=\"0.3\"/>"
			+ "<dgm:constr type=\"rMarg\" refType=\"lMarg\"/>"
			+ "</dgm:constrLst>"
			+ "<dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>"
			+ "</dgm:layoutNode>"
			+ "<dgm:forEach name=\"Name1\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\">"
			+ "<dgm:layoutNode name=\"sibTrans\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/></dgm:layoutNode>"
			+ "</dgm:forEach></dgm:forEach></dgm:layoutNode></dgm:layoutDef>";

	/** One node's data: its text (null: none), its child's (null: no child), custom text with a size. */
	private static final class Item {
		final String text;
		final String child;
		final Integer customSz;

		Item(String text, String child, Integer customSz) {
			this.text = text;
			this.child = child;
			this.customSz = customSz;
		}
	}

	private static String point(String id, String type, String text, Integer customSz) {
		StringBuilder sb = new StringBuilder("<dgm:pt modelId=\"" + id + "\"");
		if (type != null) {
			sb.append(" type=\"").append(type).append("\"");
		}
		sb.append(">");
		if (type == null || "doc".equals(type)) {
			sb.append(customSz != null ? "<dgm:prSet custT=\"1\"/>" : "<dgm:prSet/>").append("<dgm:spPr/>");
			sb.append("<dgm:t><a:bodyPr/><a:lstStyle/><a:p>");
			if (text != null && !text.isEmpty()) {
				sb.append("<a:r><a:rPr lang=\"en-US\"").append(customSz != null ? " sz=\"" + customSz + "\"" : "")
						.append("/><a:t>").append(text).append("</a:t></a:r>");
			} else {
				sb.append("<a:endParaRPr lang=\"en-US\"/>");
			}
			sb.append("</a:p></dgm:t>");
		}
		return sb.append("</dgm:pt>").toString();
	}

	private static CTDataModel data(Item... items) throws Exception {
		StringBuilder pts = new StringBuilder(point("0", "doc", null, null));
		StringBuilder cxns = new StringBuilder();
		int n = 0;
		for (int i = 0; i < items.length; i++) {
			String id = "n" + i;
			pts.append(point(id, null, items[i].text, items[i].customSz));
			pts.append(point("p" + i, "parTrans", null, null)).append(point("s" + i, "sibTrans", null, null));
			cxns.append("<dgm:cxn modelId=\"c" + (n++) + "\" srcId=\"0\" destId=\"" + id + "\" srcOrd=\"" + i
					+ "\" destOrd=\"0\" parTransId=\"p" + i + "\" sibTransId=\"s" + i + "\"/>");
			if (items[i].child != null) {
				String cid = "k" + i;
				pts.append(point(cid, null, items[i].child, null));
				pts.append(point("kp" + i, "parTrans", null, null)).append(point("ks" + i, "sibTrans", null, null));
				cxns.append("<dgm:cxn modelId=\"c" + (n++) + "\" srcId=\"" + id + "\" destId=\"" + cid
						+ "\" srcOrd=\"0\" destOrd=\"0\" parTransId=\"kp" + i + "\" sibTransId=\"ks" + i + "\"/>");
			}
		}
		String xml = "<dgm:dataModel " + NS + "><dgm:ptLst>" + pts + "</dgm:ptLst><dgm:cxnLst>" + cxns
				+ "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>";
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString(xml));
	}

	private static CTDiagramDefinition layout() throws Exception {
		return (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString(LAYOUT));
	}

	private static final SmartArtLayout.TextMeasure MEASURE = DiagramTextMeasures
			.of(ChartFonts.of("Aptos Display", "Aptos", null), ThemeColors.of((org.docx4j.dml.Theme) null));

	private static List<SmartArtLayout.Shape> nodes(SmartArtLayout.Result r) {
		assertNull(r.declined);
		List<SmartArtLayout.Shape> out = new ArrayList<>();
		for (SmartArtLayout.Shape s : r.shapes) {
			if ("node".equals(s.layoutNode)) {
				out.add(s);
			}
		}
		return out;
	}

	/** Whether a node's text fits its text box at a size (its body rebuilt at that size). */
	private static boolean fits(SmartArtLayout.Shape s, int size) {
		NodeText t = NodeText.of(s.paramsNode, s.points, s.textNode);
		return TextFit.fitsAt(s.textNode, t, size, s.textBox[2], s.textBox[3], MEASURE, null);
	}

	@Test
	public void oneSizeTheLargestThatFits() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(
				data(new Item("Alpha", null, null), new Item("Beta has a noticeably longer label than the others", null, null),
						new Item("Gamma", null, null)),
				layout(), 540, 300, MEASURE);
		List<SmartArtLayout.Shape> nodes = nodes(r);
		assertEquals(3, nodes.size());
		int size = nodes.get(0).fontPt;
		for (SmartArtLayout.Shape s : nodes) {
			assertEquals("one size for the shared primFontSz", size, (int) s.fontPt);
			assertTrue(fits(s, size));
		}
		// the long label binds: a point more doesn't fit it
		assertFalse(fits(nodes.get(1), size + 1));
		// the diagram's 65 pt for the node, not the node's own 20 pt, is where the fit starts
		SmartArtLayout.Result shortOnes = SmartArtLayout.layout(
				data(new Item("A", null, null), new Item("B", null, null), new Item("C", null, null)), layout(), 540, 300, MEASURE);
		assertTrue(nodes(shortOnes).get(0).fontPt > 20);
	}

	@Test
	public void theCachedBody() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(
				data(new Item("Alpha", "", null), new Item("Beta", null, null)), layout(), 540, 300, MEASURE);
		SmartArtLayout.Shape alpha = nodes(r).get(0);
		CTTextBody body = alpha.textBody;
		assertNotNull(body);
		// rMarg = lMarg = 0.3 x the size
		int ins = (int) Math.round(0.3 * alpha.fontPt * 12700);
		assertEquals(ins, (int) body.getBodyPr().getLIns());
		assertEquals(ins, (int) body.getBodyPr().getRIns());
		// the empty child is cached, a bullet paragraph of its own at 0.78 of the size
		assertEquals(2, body.getP().size());
		CTTextParagraph child = body.getP().get(1);
		assertEquals(1, (int) child.getPPr().getLvl());
		assertNotNull(child.getPPr().getBuChar());
		assertEquals(Math.round(alpha.fontPt * 0.78) * 100, (long) child.getEndParaRPr().getSz());
		CTTextParagraph own = body.getP().get(0);
		assertNotNull(own.getPPr().getBuNone());
		assertEquals(35000, own.getPPr().getSpcAft().getSpcPct().getVal());
		assertEquals((int) Math.round(3.5 * alpha.fontPt * 12700), (int) own.getPPr().getDefTabSz());
	}

	@Test
	public void customTextKeepsItsSize() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(
				data(new Item("Alpha", null, 1400), new Item("Beta", null, null)), layout(), 540, 300, MEASURE);
		List<SmartArtLayout.Shape> nodes = nodes(r);
		assertEquals(14.0, nodes.get(0).firstParagraphPt, 0);
		Object run = XmlUtils.unwrap(nodes.get(0).textBody.getP().get(0).getEGTextRun().get(0));
		assertEquals(1400, (int) ((CTRegularTextRun) (run instanceof JAXBElement ? ((JAXBElement<?>) run).getValue() : run))
				.getRPr().getSz());
		// the other is fitted, not held to the custom size
		assertTrue(nodes.get(1).fontPt > 14);
	}

	/**
	 * Vertical Bullet List's (vList2) frame: rows 0.52 x primFontSz high (in mm), growing to their
	 * text, 0.08 x primFontSz apart, primFontSz 65 down to 5.
	 */
	private static final String ROWS = "<dgm:layoutDef " + NS + " uniqueId=\"test/rows\">"
			+ "<dgm:layoutNode name=\"linear\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/>"
			+ "<dgm:param type=\"vertAlign\" val=\"mid\"/></dgm:alg><dgm:shape/>"
			+ "<dgm:constrLst>"
			+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"parentText\" refType=\"w\"/>"
			+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"parentText\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"parentText\" fact=\"0.52\"/>"
			+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"parentText\" op=\"equ\"/>"
			+ "<dgm:constr type=\"primFontSz\" for=\"ch\" forName=\"parentText\" op=\"equ\" val=\"65\"/>"
			+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"spacer\" refType=\"primFontSz\" refFor=\"ch\" refForName=\"parentText\" fact=\"0.08\"/>"
			+ "</dgm:constrLst>"
			+ "<dgm:ruleLst><dgm:rule type=\"primFontSz\" for=\"ch\" forName=\"parentText\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>"
			+ "<dgm:forEach name=\"Name0\" axis=\"ch\" ptType=\"node\">"
			+ "<dgm:layoutNode name=\"parentText\"><dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/>"
			+ "<dgm:presOf axis=\"self\"/>"
			+ "<dgm:constrLst>"
			+ "<dgm:constr type=\"tMarg\" refType=\"primFontSz\" fact=\"0.3\"/>"
			+ "<dgm:constr type=\"bMarg\" refType=\"primFontSz\" fact=\"0.3\"/>"
			+ "<dgm:constr type=\"lMarg\" refType=\"primFontSz\" fact=\"0.3\"/>"
			+ "<dgm:constr type=\"rMarg\" refType=\"primFontSz\" fact=\"0.3\"/>"
			+ "</dgm:constrLst>"
			+ "<dgm:ruleLst><dgm:rule type=\"h\" val=\"INF\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>"
			+ "</dgm:layoutNode>"
			+ "<dgm:forEach name=\"Name1\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\">"
			+ "<dgm:layoutNode name=\"spacer\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/></dgm:layoutNode>"
			+ "</dgm:forEach></dgm:forEach></dgm:layoutNode></dgm:layoutDef>";

	/** Rows of custom text at 14 pt, each parentText hand-scaled to custScaleY (thousandths of a percent). */
	private static CTDataModel scaledRows(int custScaleY, String... texts) throws Exception {
		Item[] items = new Item[texts.length];
		for (int i = 0; i < texts.length; i++) {
			items[i] = new Item(texts[i], null, 1400);
		}
		CTDataModel data = data(items);
		StringBuilder pres = new StringBuilder();
		for (int i = 0; i < texts.length; i++) {
			pres.append("<dgm:pt modelId=\"r" + i + "\" type=\"pres\"><dgm:prSet presAssocID=\"n" + i
					+ "\" presName=\"parentText\" presStyleLbl=\"node1\" presStyleIdx=\"" + i + "\" presStyleCnt=\"" + texts.length
					+ "\" custScaleY=\"" + custScaleY + "\"/><dgm:spPr/></dgm:pt>");
		}
		String xml = XmlUtils.marshaltoString(data).replace("</dgm:ptLst>", pres + "</dgm:ptLst>");
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString(xml));
	}

	private static List<SmartArtLayout.Shape> rows(SmartArtLayout.Result r) {
		assertNull(r.declined);
		List<SmartArtLayout.Shape> out = new ArrayList<>();
		for (SmartArtLayout.Shape s : r.shapes) {
			if ("parentText".equals(s.layoutNode)) {
				out.add(s);
			}
		}
		return out;
	}

	/**
	 * Word's round cr082-vlist: custom text in hand-scaled rows. Word lays the rows out at
	 * primFontSz 65, as if unscaled, then scales each row (the spacing unscaled): the custom text,
	 * inset by its own size, fits. Rows scaled past the frame step primFontSz down whole points,
	 * the rows' heights scaled once.
	 */
	@Test
	public void handScaledRowsOfCustomText() throws Exception {
		CTDiagramDefinition rows = (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString(ROWS));
		double mm = 72 / 25.4;
		// 35 %: v1-custom-03, the rows 0.35 x 0.52 x 65 mm, 0.08 x 65 mm apart, centred in 400 pt
		List<SmartArtLayout.Shape> small = rows(SmartArtLayout.layout(scaledRows(35000, "Alpha", "Beta", "Gamma"), rows, 650, 400, MEASURE));
		assertEquals(3, small.size());
		assertEquals(0.35 * 0.52 * 65 * mm, small.get(0).h, 0.01);
		assertEquals(0.08 * 65 * mm, small.get(1).y - small.get(0).y - small.get(0).h, 0.01);
		assertEquals(400, 2 * small.get(0).y + 3 * small.get(0).h + 2 * 0.08 * 65 * mm, 0.01);
		// the custom text's own 14 pt, inset 0.3 x 14 pt (not x 65)
		assertEquals(14, (int) small.get(0).fontPt);
		assertEquals(Math.round(0.3 * 14 * 12700), (long) small.get(0).textBody.getBodyPr().getLIns());
		// 150 %: v1-custom-05, 3 x 1.5 x 0.52 x 57 mm and their spacing pass 400 pt; at 56 they fit
		List<SmartArtLayout.Shape> large = rows(SmartArtLayout.layout(scaledRows(150000, "Alpha", "Beta", "Gamma"), rows, 650, 400, MEASURE));
		assertEquals(3, large.size());
		assertEquals(1.5 * 0.52 * 56 * mm, large.get(0).h, 0.01);
		assertEquals(0.08 * 56 * mm, large.get(1).y - large.get(0).y - large.get(0).h, 0.01);
		// 432 x 120 pt: v1-custom-09, at 60 the rows pass the frame by 0.075 pt in all (0.0375 at each end), so 59
		List<SmartArtLayout.Shape> tight = rows(SmartArtLayout.layout(scaledRows(35000, "Alpha", "Beta", "Gamma"), rows, 432, 120, MEASURE));
		assertEquals(3, tight.size());
		assertEquals(0.35 * 0.52 * 59 * mm, tight.get(0).h, 0.01);
	}

	/** The block list with Basic Process's node rules: primFontSz 18, h fact 1.5, primFontSz 5, h INF. */
	private static CTDiagramDefinition walkLayout() throws Exception {
		String rules = "<dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>";
		assertEquals(1, LAYOUT.split(java.util.regex.Pattern.quote(rules), -1).length - 1);
		String walk = LAYOUT.replace(rules, "<dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"18\" fact=\"NaN\" max=\"NaN\"/>"
				+ "<dgm:rule type=\"h\" val=\"NaN\" fact=\"1.5\" max=\"NaN\"/>"
				+ "<dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/>"
				+ "<dgm:rule type=\"h\" val=\"INF\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>").replace("test/blocks", "test/walk");
		return (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString(walk));
	}

	private static final String LONG = "Beta has a noticeably longer label than the others, long enough to need several lines";

	/**
	 * Phase 5 findings section 12 (Word's rounds cr082-scaleaxes, -grow, -scale, -handedits, -lin): a
	 * label that doesn't fit at the first font rule's 18 pt makes every node taller by whole steps of
	 * 3/64 of its height before the text shrinks below 18; the run's widths and spacing stay, the
	 * taller nodes centred; the text then fitted in the grown box, 18 pt at most.
	 */
	@Test
	public void ruleWalkGrowsTheNodesBetweenItsFontRules() throws Exception {
		CTDataModel data = data(new Item("Alpha", null, null), new Item(LONG, null, null), new Item("Gamma", null, null));
		List<SmartArtLayout.Shape> plain = nodes(SmartArtLayout.layout(data, layout(), 540, 300, MEASURE));
		List<SmartArtLayout.Shape> grown = nodes(SmartArtLayout.layout(data, walkLayout(), 540, 300, MEASURE));
		assertEquals(3, grown.size());
		assertTrue("the long label doesn't fit at 18 ungrown", plain.get(0).fontPt < 18);
		double base = 0.6 * plain.get(0).w;
		double k = (grown.get(0).h / base - 1) * 64 / 3;
		assertTrue("grown, by k = " + k, k > 0.5);
		assertEquals("a whole number of steps", Math.rint(k), k, 1e-6);
		for (int i = 0; i < 3; i++) {
			SmartArtLayout.Shape g = grown.get(i), p = plain.get(i);
			assertEquals("the run's fit stays", p.x, g.x, 1e-6);
			assertEquals(p.w, g.w, 1e-6);
			assertEquals("one height for the row", grown.get(0).h, g.h, 1e-9);
			assertEquals("centred", 300, 2 * g.y + g.h, 1e-6);
			assertTrue(g.fontPt <= 18);
			assertEquals((int) grown.get(0).fontPt, (int) g.fontPt);
		}
		int size = grown.get(1).fontPt;
		assertTrue(size > plain.get(1).fontPt);
		assertTrue(fits(grown.get(1), size));
		// one step fewer, the size taken doesn't fit
		SmartArtLayout.Shape b = grown.get(1);
		double[] fewer = SmartArtLayout.textRectSize(b.textNode, b.w, base * (1 + 3 * (Math.rint(k) - 1) / 64));
		assertFalse(TextFit.fitsAt(b.textNode, NodeText.of(b.paramsNode, b.points, b.textNode), size, fewer[0], fewer[1], MEASURE, null));
	}

	@Test
	public void ruleWalkGrowsNothingWhereTheFirstRuleHolds() throws Exception {
		CTDataModel data = data(new Item("A", null, null), new Item("B", null, null), new Item("C", null, null));
		List<SmartArtLayout.Shape> nodes = nodes(SmartArtLayout.layout(data, walkLayout(), 540, 300, MEASURE));
		assertTrue(nodes.get(0).fontPt > 18);
		assertEquals(0.6 * nodes.get(0).w, nodes.get(0).h, 1e-6);
	}

	/** Where the band's height would pass the run's box, Word takes one step if it fits, else none. */
	@Test
	public void ruleWalkRefusedByTheBoxTakesOneStep() throws Exception {
		CTDataModel data = data(new Item("Alpha", null, null), new Item(LONG, null, null), new Item("Gamma", null, null));
		List<SmartArtLayout.Shape> tall = nodes(SmartArtLayout.layout(data, walkLayout(), 540, 300, MEASURE));
		double base = 0.6 * tall.get(0).w;
		assertTrue(tall.get(0).h > base * (1 + 3.0 / 64) + 1e-6);
		double frame = base * (1 + 3.0 / 64) + 0.5;
		List<SmartArtLayout.Shape> low = nodes(SmartArtLayout.layout(data, walkLayout(), 540, frame, MEASURE));
		assertEquals(base * (1 + 3.0 / 64), low.get(0).h, 1e-6);
		// no room for even one step: none
		List<SmartArtLayout.Shape> none = nodes(SmartArtLayout.layout(data, walkLayout(), 540, base + 0.5, MEASURE));
		assertEquals(base, none.get(0).h, 1e-6);
	}

	/** Needs (points) by size, 0 below {@code from}: {@code perPt} times the size, a line added where it changes. */
	private static double[] needs(int from, double... byPt) {
		double[] n = new double[19];
		for (int size = from; size <= 18; size++) {
			n[size] = byPt[size - from];
		}
		return n;
	}

	/**
	 * The band (findings section 12), per point of size. he1-process1-scale-01's node 1, 170.75 pt wide: 38.73
	 * pt at 13, then 4.1464 pt a point from 14 to 17, a line added at 14 that is only 0.189 of its 102.45 pt
	 * height; pc3-tall-02's 69.08, 74.39 at 13 and 14 (5.313 a point), a line at 15 (6.48).
	 */
	@Test
	public void ruleWalkBandEndsWhereALineIsAdded() {
		double[] he1 = needs(13, 38.73, 14 * 4.1464, 15 * 4.1464, 16 * 4.1464, 17 * 4.1464, 18 * 4.1464);
		assertEquals("13, not past the line added at 14", 13, RuleWalk.bandTop(12, 18, new double[][] { he1 }));
		assertEquals("from 14, one band up to the cap", 18, RuleWalk.bandTop(13, 18, new double[][] { he1 }));
		double[] pc3 = needs(13, 69.08, 74.39, 97.2, 103.68, 110.16, 116.64);
		assertEquals(14, RuleWalk.bandTop(12, 18, new double[][] { pc3 }));
		// any member's added line ends the row's band
		assertEquals(14, RuleWalk.bandTop(13, 18, new double[][] { he1, pc3 }));
		// a size no height holds ends it too
		double[] wide = needs(13, 69.08, 74.39, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY,
				Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
		assertEquals(14, RuleWalk.bandTop(12, 18, new double[][] { wide }));
		assertEquals("the size above the fit, at the cap", 18, RuleWalk.bandTop(17, 18, new double[][] { he1 }));
	}

	@Test
	public void ruleWalkParsed() throws Exception {
		LayoutNode node = SmartArtLayout.layout(data(new Item("A", null, null)), walkLayout(), 540, 300, MEASURE).root.children.get(0);
		assertEquals("node", node.name);
		RuleWalk.Walk walk = RuleWalk.of(node);
		assertNotNull(walk);
		assertEquals(18, walk.firstFloor);
		assertEquals(1.5 / 32, walk.step, 0);
		assertNull(RuleWalk.of(SmartArtLayout.layout(data(new Item("A", null, null)), layout(), 540, 300, MEASURE).root.children.get(0)));
	}

	@Test
	public void withoutAMeasureTheTextIsUnsized() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(new Item("Alpha", null, null)), layout(), 540, 300);
		assertNull(nodes(r).get(0).fontPt);
		assertNull(nodes(r).get(0).textBody);
	}

	@Test
	public void bulletMarginSteps() {
		assertEquals(4.5, NodeTextBody.bulletMargin(11), 0);
		assertEquals(9, NodeTextBody.bulletMargin(12), 0);
		assertEquals(13.5, NodeTextBody.bulletMargin(19), 0);
		assertEquals(18, NodeTextBody.bulletMargin(27), 0);
		assertEquals(22.5, NodeTextBody.bulletMargin(28), 0);
	}
}
