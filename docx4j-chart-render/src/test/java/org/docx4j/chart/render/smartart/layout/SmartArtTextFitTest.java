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
		return walkLayout(LAYOUT);
	}

	private static CTDiagramDefinition walkLayout(String layout) throws Exception {
		String rules = "<dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>";
		assertEquals(1, layout.split(java.util.regex.Pattern.quote(rules), -1).length - 1);
		String walk = layout.replace(rules, "<dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"18\" fact=\"NaN\" max=\"NaN\"/>"
				+ "<dgm:rule type=\"h\" val=\"NaN\" fact=\"1.5\" max=\"NaN\"/>"
				+ "<dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/>"
				+ "<dgm:rule type=\"h\" val=\"INF\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>").replace("test/blocks", "test/walk");
		return (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString(walk));
	}

	private static final String LONG = "Beta has a noticeably longer label than the others, long enough to need several lines";

	/** A label that needs many steps for 18 pt, and holds sizes between on the way. */
	private static final String LONGER = LONG + ", and then some more words to make it longer still";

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

	/**
	 * Word's walk with no hand scale across the run (findings section 13, round cr082-rulewalk): the
	 * largest size up to the first rule's that some step k from 0 to 32 holds, every node's height
	 * held to the box {@code frame}, at the fewest steps; {size, k}.
	 */
	private static int[] search(List<SmartArtLayout.Shape> nodes, double base, double step, double frame) {
		for (int size = 18; size >= 5; size--) {
			for (int k = 0; k <= 32; k++) {
				double h = Math.min(base * (1 + k * step), frame);
				boolean all = true;
				for (SmartArtLayout.Shape s : nodes) {
					double[] tb = SmartArtLayout.textRectSize(s.textNode, s.w, h);
					all &= TextFit.fitsAt(s.textNode, NodeText.of(s.paramsNode, s.points, s.textNode), size, tb[0], tb[1], MEASURE, null);
				}
				if (all) {
					return new int[] { size, k };
				}
			}
		}
		return null;
	}

	/**
	 * rw1-frames: where the box refuses the size a taller node would hold, Word takes the most the box
	 * allows (two steps where the box holds two), and a step past the box is held to it (rw1-07: 80.000
	 * pt where the fourth step is 80.858).
	 */
	@Test
	public void ruleWalkTakesTheLargestSizeTheBoxAllows() throws Exception {
		CTDataModel data = data(new Item("Alpha", null, null), new Item(LONGER, null, null), new Item("Gamma", null, null));
		List<SmartArtLayout.Shape> tall = nodes(SmartArtLayout.layout(data, walkLayout(), 540, 600, MEASURE));
		double base = 0.6 * tall.get(0).w;
		double step = 3.0 / 64;
		int[] free = search(tall, base, step, 600);
		assertTrue("the tall frame grows by more than one step: " + free[1], free[1] > 1);
		assertEquals(base * (1 + free[1] * step), tall.get(0).h, 1e-6);
		boolean held = false;
		boolean between = false;
		StringBuilder trace = new StringBuilder();
		for (double frame = base + 0.5; frame < tall.get(0).h + 2; frame += 1.25) {
			List<SmartArtLayout.Shape> low = nodes(SmartArtLayout.layout(data, walkLayout(), 540, frame, MEASURE));
			int[] want = search(low, base, step, frame);
			double h = Math.min(base * (1 + want[1] * step), frame);
			held |= base * (1 + want[1] * step) > frame;
			between |= want[1] > 1 && want[0] < free[0];
			trace.append(String.format(" %.2f:%d/%d", frame, want[0], want[1]));
			for (SmartArtLayout.Shape s : low) {
				assertEquals("frame " + frame, h, s.h, 1e-6);
				assertEquals("frame " + frame, want[0], (int) s.fontPt);
			}
		}
		assertTrue("a step past the box, held to it", held);
		assertTrue("more than one step where the box refuses the tall frame's size; free " + java.util.Arrays.toString(free) + " base " + base + " log " + trace, between);
	}

	/** Whether every node's text fits {@code size} in a box {@code w} by {@code h} (its own insets). */
	private static boolean allFit(List<SmartArtLayout.Shape> nodes, int size, double w, double h) {
		for (SmartArtLayout.Shape s : nodes) {
			double[] tb = SmartArtLayout.textRectSize(s.textNode, w, h);
			if (!TextFit.fitsAt(s.textNode, NodeText.of(s.paramsNode, s.points, s.textNode), size, tb[0], tb[1], MEASURE, null)) {
				return false;
			}
		}
		return true;
	}

	/** The largest size up to 18 that fits every node in {@code w} by {@code h}, or 0. */
	private static int largest(List<SmartArtLayout.Shape> nodes, double w, double h) {
		for (int size = 18; size >= 5; size--) {
			if (allFit(nodes, size, w, h)) {
				return size;
			}
		}
		return 0;
	}

	/**
	 * Findings section 14, rw6-05 to -09: a row hand-scaled across below 1 takes its step from the
	 * unscaled geometry (the search of {@link #search} with the text at the width before custScaleX and
	 * the height before custScaleY), then fits its text in the drawn box at that step.
	 */
	@Test
	public void ruleWalkScaledRowTakesTheUnscaledStep() throws Exception {
		CTDataModel data = scaledNodes(80000, 80000, "Alpha", LONGER, "Gamma");
		List<SmartArtLayout.Shape> grown = nodes(SmartArtLayout.layout(data, walkLayout(), 540, 600, MEASURE));
		double w = grown.get(0).w; // drawn, custScaleX applied
		double base = 0.6 * w / 0.8; // the unscaled height
		double step = 3.0 / 64;
		int kU = -1;
		int kD = -1;
		for (int size = 18; size >= 5 && kU < 0; size--) {
			for (int k = 0; k <= 32 && kU < 0; k++) {
				if (allFit(grown, size, w / 0.8, base * (1 + k * step))) {
					kU = k;
				}
			}
		}
		for (int size = 18; size >= 5 && kD < 0; size--) {
			for (int k = 0; k <= 32 && kD < 0; k++) {
				if (allFit(grown, size, w, 0.8 * base * (1 + k * step))) {
					kD = k;
				}
			}
		}
		assertTrue("the fixture separates the two walks: kU " + kU + ", kD " + kD, kU > 0 && kU != kD);
		double drawn = 0.8 * base * (1 + kU * step);
		for (SmartArtLayout.Shape s : grown) {
			assertEquals(drawn, s.h, 1e-6);
			assertEquals("the font the drawn box holds", largest(grown, w, drawn), (int) s.fontPt);
		}
	}

	/**
	 * rw2-scaley-03 and rw6-01 to -04: where the unscaled box holds the first rule's size ungrown and the
	 * drawn box doesn't, Word takes one step if that holds it, never two.
	 */
	@Test
	public void ruleWalkScaledRowTakesOneStepForTheFirstRuleOnly() throws Exception {
		String mid = "Beta has a noticeably longer label than the others";
		List<SmartArtLayout.Shape> plain = nodes(SmartArtLayout.layout(
				data(new Item("Alpha", null, null), new Item(mid, null, null), new Item("Gamma", null, null)), walkLayout(), 540, 400, MEASURE));
		double w = plain.get(0).w;
		double base = 0.6 * w;
		assertTrue("the first rule holds unscaled", plain.get(0).fontPt >= 18 && Math.abs(plain.get(0).h - base) < 1e-6);
		boolean one = false;
		boolean notTwo = false;
		for (int y = 99; y >= 80; y--) {
			List<SmartArtLayout.Shape> row = nodes(SmartArtLayout.layout(scaledNodes(100000, y * 1000, "Alpha", mid, "Gamma"),
					walkLayout(), 540, 400, MEASURE));
			double d0 = base * y / 100.0;
			double d1 = d0 * (1 + 3.0 / 64);
			boolean takes = !allFit(row, 18, w, d0) && allFit(row, 18, w, d1);
			one |= takes;
			notTwo |= !allFit(row, 18, w, d1) && allFit(row, 18, w, d0 * (1 + 6.0 / 64));
			double h = takes ? d1 : d0;
			for (SmartArtLayout.Shape s : row) {
				assertEquals("custScaleY " + y + "%", h, s.h, 1e-6);
				assertEquals("custScaleY " + y + "%", takes ? 18 : Math.min(18, largest(row, w, d0)), Math.min(18, (int) s.fontPt));
			}
		}
		assertTrue("a scale where one step holds 18", one);
		assertTrue("a scale where two would, and none is taken", notTwo);
	}

	/**
	 * rw6-16 to -19 (he2-04's deck): the unscaled node already held by the box, one step that gains
	 * nothing where the held box would hold a larger size at the unscaled width than the drawn box
	 * does; else none.
	 */
	@Test
	public void ruleWalkScaledRowHeldByTheBoxTakesOneStep() throws Exception {
		CTDataModel data = scaledNodes(100000, 80000, "Alpha", LONGER, "Gamma");
		CTDiagramDefinition own = ownWalkLayout();
		List<SmartArtLayout.Shape> tall = nodes(SmartArtLayout.layout(data, own, 540, 600, MEASURE));
		double w = tall.get(0).w;
		double base = 0.6 * w;
		double d0 = 0.8 * base;
		double d1 = d0 * (1 + 3.0 / 64);
		boolean step = false;
		boolean none = false;
		for (double frame = d0 + 0.5; frame < base; frame += 0.75) {
			List<SmartArtLayout.Shape> low = nodes(SmartArtLayout.layout(data, own, 540, frame, MEASURE));
			assertEquals("the run's widths stay", w, low.get(0).w, 1e-6);
			int f0 = largest(low, w, d0);
			boolean takes = d1 <= frame && largest(low, w, frame) > f0;
			step |= takes;
			none |= !takes && d1 <= frame;
			for (SmartArtLayout.Shape s : low) {
				assertEquals("frame " + frame, takes ? d1 : d0, s.h, 1e-6);
				assertEquals("frame " + frame, takes ? largest(low, w, d1) : f0, (int) s.fontPt);
			}
		}
		assertTrue("a frame where the useless step is taken", step);
		assertTrue("a frame with room for it where it isn't", none);
	}

	/**
	 * The walk layout with its size constraint stated as Basic Process states it: the node's own
	 * {@code h refType=w fact=0.6}, the run's {@code h op=equ} for its nodes.
	 */
	private static CTDiagramDefinition ownWalkLayout() throws Exception {
		String parent = "<dgm:constr type=\"h\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.6\"/>";
		String nodeOwn = "<dgm:constr type=\"primFontSz\" val=\"20\"/>";
		assertTrue(LAYOUT.contains(parent) && LAYOUT.contains(nodeOwn));
		return walkLayout(LAYOUT.replace(parent, "<dgm:constr type=\"h\" for=\"ch\" forName=\"node\" op=\"equ\"/>")
				.replace(nodeOwn, "<dgm:constr type=\"h\" refType=\"w\" fact=\"0.6\"/>" + nodeOwn));
	}

	/** The block list's nodes, each hand-scaled by its attributes (null: none). */
	private static CTDataModel handScaled(String[] texts, String... attrs) throws Exception {
		Item[] items = new Item[texts.length];
		for (int i = 0; i < texts.length; i++) {
			items[i] = new Item(texts[i], null, null);
		}
		StringBuilder pres = new StringBuilder();
		for (int i = 0; i < texts.length; i++) {
			pres.append("<dgm:pt modelId=\"r" + i + "\" type=\"pres\"><dgm:prSet presAssocID=\"n" + i
					+ "\" presName=\"node\" presStyleLbl=\"node1\" presStyleIdx=\"" + i + "\" presStyleCnt=\"" + texts.length + "\""
					+ (i < attrs.length && attrs[i] != null ? " " + attrs[i] : "") + "/><dgm:spPr/></dgm:pt>");
		}
		String xml = XmlUtils.marshaltoString(data(items)).replace("</dgm:ptLst>", pres + "</dgm:ptLst>");
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString(xml));
	}

	/**
	 * rw4 and rw7-mixed: the first node hand-scaled across, its text short, the long label unscaled. The
	 * row grows for 18 at its unscaled step, unbounded by the box: where the first node's drawn height
	 * stays within the box the others stand past it (rw4-04); else every node is its hand scale times
	 * the box (rw4-01). Either way the lin's fit is one grid step smaller (1023/1024). Another node
	 * scaled (rw7-mixed-05) is the plain search, with no step.
	 */
	@Test
	public void ruleWalkFirstNodeScaled() throws Exception {
		String[] texts = { "Alpha", LONG, "Gamma" };
		List<SmartArtLayout.Shape> free = nodes(SmartArtLayout.layout(data(new Item("Alpha", null, null), new Item(LONG, null, null),
				new Item("Gamma", null, null)), walkLayout(), 540, 600, MEASURE));
		double w = free.get(0).w;
		double base = 0.6 * w;
		int[] want = search(free, base, 3.0 / 64, 600);
		assertEquals("18 within the range unscaled", 18, want[0]);
		double grown = base * (1 + want[1] * 3.0 / 64);
		double frame = (base + grown) / 2; // the unscaled height within, its grown height past
		List<SmartArtLayout.Shape> plain = nodes(SmartArtLayout.layout(data(new Item("Alpha", null, null), new Item(LONG, null, null),
				new Item("Gamma", null, null)), walkLayout(), 540, frame, MEASURE));
		assertEquals("the unscaled row has no step", w, plain.get(0).w, 1e-6);
		double stepped = w * 1023 / 1024;
		// node 1 at 50 %: within the box at the grown height; the others past it, at 18
		List<SmartArtLayout.Shape> past = nodes(SmartArtLayout.layout(handScaled(texts, "custScaleY=\"50000\""), walkLayout(), 540, frame, MEASURE));
		double g = 0.6 * stepped * (1 + want[1] * 3.0 / 64);
		for (int i = 0; i < 3; i++) {
			assertEquals(stepped, past.get(i).w, 1e-6);
			assertEquals(i == 0 ? 0.5 * g : g, past.get(i).h, 1e-6);
		}
		// the text then fitted in the boxes so drawn (here 18 is a knife edge at the stepped width)
		assertEquals(largest(past.subList(1, 3), stepped, g), (int) past.get(1).fontPt);
		assertTrue(past.get(1).h > frame);
		// the spacing stepped with the nodes, the run centred where it was
		double gap = plain.get(1).x - plain.get(0).x - w;
		assertEquals(gap * 1023 / 1024, past.get(1).x - past.get(0).x - stepped, 1e-6);
		assertEquals(plain.get(0).x + plain.get(2).x + w, past.get(0).x + past.get(2).x + stepped, 1e-6);
		// the same row in a box that holds every grown node (rw4-11 to -14): no step
		List<SmartArtLayout.Shape> inside = nodes(SmartArtLayout.layout(handScaled(texts, "custScaleY=\"50000\""), walkLayout(), 540, 600, MEASURE));
		for (int i = 0; i < 3; i++) {
			assertEquals(w, inside.get(i).w, 1e-6);
			assertEquals(i == 0 ? 0.5 * grown : grown, inside.get(i).h, 1e-6);
		}
		// node 1 at 99 %: its grown height passes the box: the fill
		List<SmartArtLayout.Shape> fill = nodes(SmartArtLayout.layout(handScaled(texts, "custScaleY=\"99000\""), walkLayout(), 540, frame, MEASURE));
		for (int i = 0; i < 3; i++) {
			assertEquals(stepped, fill.get(i).w, 1e-6);
			assertEquals(i == 0 ? 0.99 * frame : frame, fill.get(i).h, 1e-6);
		}
		// node 3 scaled: the plain search, the run unstepped
		List<SmartArtLayout.Shape> other = nodes(SmartArtLayout.layout(handScaled(texts, null, null, "custScaleY=\"50000\""),
				walkLayout(), 540, frame, MEASURE));
		for (int i = 0; i < 3; i++) {
			assertEquals(w, other.get(i).w, 1e-6);
		}
		for (int i = 0; i < 2; i++) {
			assertEquals(plain.get(i).h, other.get(i).h, 1e-6);
			assertEquals((int) plain.get(i).fontPt, (int) other.get(i).fontPt);
		}
	}

	/** Whether one node's text fits {@code size} in a box {@code w} by {@code h} (its own insets). */
	private static boolean fit1(SmartArtLayout.Shape s, int size, double w, double h) {
		double[] tb = SmartArtLayout.textRectSize(s.textNode, w, h);
		return TextFit.fitsAt(s.textNode, NodeText.of(s.paramsNode, s.points, s.textNode), size, tb[0], tb[1], MEASURE, null);
	}

	/**
	 * The fewest steps (to 32) at which every node fits {@code size} in the unscaled geometry, or -1: the
	 * width before custScaleX, in a node scaled wider at most 18 / custScaleX (findings section 16).
	 */
	private static int unscaledSteps(List<SmartArtLayout.Shape> nodes, double[] sx, double[] base, int size) {
		return unscaledSteps(nodes, sx, base, size, Wide.UNSCALED);
	}

	/** How a node scaled wider is walked: Word's, or the readings the data refute (findings section 16). */
	private enum Wide {
		/** at the unscaled width, at most 18 / custScaleX */
		UNSCALED,
		/** at the unscaled width, at the size itself */
		UNSCALED_UNCAPPED,
		/** never narrower than drawn (47a91fffc) */
		DRAWN
	}

	private static int unscaledSteps(List<SmartArtLayout.Shape> nodes, double[] sx, double[] base, int size, Wide wide) {
		for (int k = 0; k <= 32; k++) {
			boolean all = true;
			for (int i = 0; i < nodes.size(); i++) {
				double w = nodes.get(i).w / (wide == Wide.DRAWN ? Math.min(sx[i], 1) : sx[i]);
				int at = wide == Wide.UNSCALED && sx[i] > 1 ? Math.min(size, (int) Math.floor(18 / sx[i] + 1e-9)) : size;
				all &= fit1(nodes.get(i), at, w, base[i] * (1 + k * 3.0 / 64));
			}
			if (all) {
				return k;
			}
		}
		return -1;
	}

	/** The size the collapse redoes the walk for: Word's, or the reading the data refute (findings section 17). */
	private enum Redo {
		/**
		 * the drawn box at the step read in the unscaled coordinates (a node scaled along below 1: the unscaled
		 * width, the height over custScaleX), the step kept where it holds 18 there
		 */
		UNSCALED_COORDS,
		/** the drawn box's own fit, the step kept by a {@link Keep} reading (e452f53be and before) */
		DRAWN_FIT
	}

	/** Where the walk's step is kept rather than redone under {@link Redo#DRAWN_FIT}: the readings the data refute (findings sections 16 and 17). */
	private enum Keep {
		/** where the drawn box at the step holds floor(18 x custScaleX) (e452f53be) */
		SCALED,
		/** in a row scaled alike along (custScaleX equal and below 1, custScaleY equal: 47a91fffc) */
		ALIKE_ALONG,
		/** in a row scaled the same both ways */
		ISOTROPIC,
		/** never */
		NEVER
	}

	/**
	 * Findings sections 15 and 16's walk for a row whose text is in a hand-scaled node, from the test's
	 * own primitives: {k, the walk's size, F*, k1} for the box {@code frame}; the nodes' drawn widths
	 * from {@code nodes}, their hand scales {@code sx}, {@code sy}.
	 */
	private static int[] scaledWalk(List<SmartArtLayout.Shape> nodes, double[] sx, double[] sy, double frame) {
		return scaledWalk(nodes, sx, sy, frame, Redo.UNSCALED_COORDS, Keep.NEVER, false);
	}

	/**
	 * As above; {@code redo} the coordinates the collapse's size is read in, {@code keep} where the step is
	 * kept under {@link Redo#DRAWN_FIT}, {@code boxBound} bounds the size by the box in place of the fill
	 * (the reading the data refute).
	 */
	private static int[] scaledWalk(List<SmartArtLayout.Shape> nodes, double[] sx, double[] sy, double frame, Redo redo, Keep keep,
			boolean boxBound) {
		return scaledWalk(nodes, sx, sy, frame, redo, keep, boxBound, Wide.UNSCALED);
	}

	/** As above; {@code wide} how a node scaled wider is walked. */
	private static int[] scaledWalk(List<SmartArtLayout.Shape> nodes, double[] sx, double[] sy, double frame, Redo redo, Keep keep,
			boolean boxBound, Wide wide) {
		int n = nodes.size();
		double[] base = new double[n];
		double[] drawn = new double[n];
		for (int i = 0; i < n; i++) {
			base[i] = 0.6 * nodes.get(i).w / sx[i];
			drawn[i] = base[i] * sy[i];
		}
		int f0 = 0;
		for (int size = 18; size >= 5 && f0 == 0; size--) {
			boolean all = true;
			for (int i = 0; i < n; i++) {
				all &= fit1(nodes.get(i), size, nodes.get(i).w, drawn[i]);
			}
			if (all) {
				f0 = size;
			}
		}
		int fStar = 0;
		int k1 = 0;
		for (int size = 18; size > f0 && fStar == 0; size--) {
			boolean inFill = true;
			for (int i = 0; i < n; i++) {
				inFill &= fit1(nodes.get(i), size, nodes.get(i).w, boxBound ? frame : sy[i] * frame / sy[0]);
			}
			int k = inFill ? unscaledSteps(nodes, sx, base, size, wide) : -1;
			if (k >= 0) {
				fStar = size;
				k1 = k;
			}
		}
		int k = fStar == 0 ? 0 : k1;
		int walk = fStar == 0 ? f0 : fStar;
		if (fStar == 18) {
			int f1 = f0;
			for (int size = 18; size > f0 && f1 == f0; size--) {
				boolean all = true;
				for (int i = 0; i < n; i++) {
					all &= fit1(nodes.get(i), size, nodes.get(i).w, drawn[i] * (1 + k1 * 3.0 / 64));
				}
				if (all) {
					f1 = size;
				}
			}
			walk = f1;
			int target = f1;
			boolean kept = keep != Keep.NEVER;
			if (redo == Redo.UNSCALED_COORDS) {
				// the drawn box at k1 in the unscaled coordinates: the size it holds there is the redo's target, 18 keeps
				target = f0;
				for (int size = 18; size > f0 && target == f0; size--) {
					boolean all = true;
					for (int i = 0; i < n; i++) {
						double h = drawn[i] * (1 + k1 * 3.0 / 64);
						all &= sx[i] < 1 ? fit1(nodes.get(i), size, nodes.get(i).w / sx[i], h / sx[i]) : fit1(nodes.get(i), size, nodes.get(i).w, h);
					}
					if (all) {
						target = size;
					}
				}
				kept = target >= 18;
			} else {
				for (int i = 0; i < n; i++) {
					switch (keep) {
					case SCALED:
						int scaled = (int) Math.floor(18 * sx[i] + 1e-9);
						kept &= scaled < 18 && fit1(nodes.get(i), scaled, nodes.get(i).w, drawn[i] * (1 + k1 * 3.0 / 64));
						break;
					case ALIKE_ALONG:
						kept &= sx[i] == sx[0] && sx[0] < 1 && sy[i] == sy[0];
						break;
					case ISOTROPIC:
						kept &= sx[i] == sy[i] && sx[i] < 1;
						break;
					default:
						break;
					}
				}
			}
			int k2 = target < 18 && !kept ? unscaledSteps(nodes, sx, base, target, wide) : -1;
			if (k2 >= 0) {
				k = k2;
			}
		}
		boolean room = true;
		for (int i = 0; i < n; i++) {
			room &= drawn[i] * (1 + 3.0 / 64) <= frame + 1e-6;
		}
		if (k == 0 && room) {
			boolean one = fStar == 18;
			for (int i = 0; i < n; i++) {
				one &= fit1(nodes.get(i), 18, nodes.get(i).w, drawn[i] * (1 + 3.0 / 64));
			}
			if (one || walk > f0) {
				k = 1;
			}
		}
		return new int[] { k, walk, fStar, k1 };
	}

	/**
	 * rw10-tall-01 to -11 (findings section 15): every node at custScaleY 80 %. In a box whose height
	 * doesn't hold 18 at the drawn width, the size is the largest it holds and the step that size's
	 * in the unscaled geometry; once the box holds 18, the walk is redone for the size the drawn box
	 * at 18's step holds, fewer steps: so a taller box can draw shorter nodes.
	 */
	@Test
	public void ruleWalkScaledRowCollapsesWhereTheFirstRuleIsReached() throws Exception {
		CTDataModel data = scaledNodes(100000, 80000, "Alpha", LONGER, "Gamma");
		List<SmartArtLayout.Shape> tall = nodes(SmartArtLayout.layout(data, walkLayout(), 540, 600, MEASURE));
		double base = 0.6 * tall.get(0).w;
		double[] sx = { 1, 1, 1 };
		double[] sy = { 0.8, 0.8, 0.8 };
		boolean collapsed = false;
		boolean bounded = false;
		double shortestTallH = Double.MAX_VALUE;
		double tallestShortH = 0;
		for (double frame = base + 0.5; frame < 2.6 * base; frame += 1.5) {
			List<SmartArtLayout.Shape> row = nodes(SmartArtLayout.layout(data, walkLayout(), 540, frame, MEASURE));
			assertEquals(tall.get(0).w, row.get(0).w, 1e-6);
			int[] want = scaledWalk(row, sx, sy, frame);
			double h = Math.min(0.8 * base * (1 + want[0] * 3.0 / 64), frame);
			for (SmartArtLayout.Shape s : row) {
				assertEquals("frame " + frame, h, s.h, 1e-6);
				assertEquals("frame " + frame, largest(row, s.w, h), (int) s.fontPt);
			}
			if (want[2] == 18 && want[0] < want[3]) {
				collapsed = true;
				shortestTallH = Math.min(shortestTallH, h);
			} else if (want[2] > 0 && want[2] < 18) {
				bounded = true;
				tallestShortH = Math.max(tallestShortH, h);
			}
		}
		assertTrue("a box where the walk collapses", collapsed);
		assertTrue("a box too short for 18 at the drawn width", bounded);
		assertTrue("a taller box draws shorter nodes: " + tallestShortH + " over " + shortestTallH, tallestShortH > shortestTallH);
	}

	/**
	 * rw10-tall-29 to -34 and rw7-mixed-10: the scaled node holding the text among unscaled ones, its
	 * size bounded by its height in the fill (its hand scale times the box over the first node's), not
	 * by the box; the same text in the first node, the fill its own box.
	 */
	@Test
	public void ruleWalkScaledRowIsBoundedByTheFill() throws Exception {
		String mid = "Beta has a noticeably longer label than the others";
		CTDataModel data = handScaled(new String[] { "Alpha", mid, "Gamma" }, null, "custScaleY=\"50000\"");
		List<SmartArtLayout.Shape> tall = nodes(SmartArtLayout.layout(data, walkLayout(), 432, 600, MEASURE));
		double base = 0.6 * tall.get(0).w;
		double[] sx = { 1, 1, 1 };
		double[] sy = { 1, 0.5, 1 };
		boolean byFill = false;
		for (double frame = base + 0.5; frame < 2.6 * base; frame += 1.5) {
			List<SmartArtLayout.Shape> row = nodes(SmartArtLayout.layout(data, walkLayout(), 432, frame, MEASURE));
			int[] want = scaledWalk(row, sx, sy, frame);
			double grown = base * (1 + want[0] * 3.0 / 64);
			for (int i = 0; i < 3; i++) {
				assertEquals("frame " + frame + ", node " + (i + 1), sy[i] * Math.min(grown, frame), row.get(i).h, 1e-6);
			}
			byFill |= want[0] != scaledWalk(row, sx, sy, frame, Redo.UNSCALED_COORDS, Keep.NEVER, true)[0];
		}
		assertTrue("a box where the fill, not the box, decides the step", byFill);
		// the same text in node 1 at 50 %: the fill's reference is that node, its fill the box
		CTDataModel firstData = handScaled(new String[] { mid, "Alpha", "Gamma" }, "custScaleY=\"50000\"");
		double[] sy1 = { 0.5, 1, 1 };
		boolean moved = false;
		for (double frame = base + 0.5; frame < 2.6 * base; frame += 1.5) {
			List<SmartArtLayout.Shape> second = nodes(SmartArtLayout.layout(data, walkLayout(), 432, frame, MEASURE));
			List<SmartArtLayout.Shape> first = nodes(SmartArtLayout.layout(firstData, walkLayout(), 432, frame, MEASURE));
			int k2 = scaledWalk(second, sx, sy, frame)[0];
			int k1 = scaledWalk(first, sx, sy1, frame)[0];
			// node 1 drawn at its scale of the grown height (the fill only where that passes the box),
			// the unscaled nodes held to the box
			double g1 = base * (1 + k1 * 3.0 / 64);
			assertEquals("frame " + frame, Math.min(0.5 * g1, frame), first.get(0).h, 1e-6);
			assertEquals("frame " + frame, Math.min(g1, frame), first.get(1).h, 1e-6);
			moved |= k1 != k2;
		}
		assertTrue("a box where the text's place, so the fill's reference, moves the step", moved);
	}

	/**
	 * rw13-alike and rw15-band (findings sections 16 and 17): where the walk reaches 18, the drawn box at
	 * its step is read in the unscaled coordinates (a node scaled along below 1: the text at the unscaled
	 * width in the drawn height over custScaleX) and the walk redone for the size it holds there; it is
	 * kept where that size is 18 (the text at 18 x custScaleX fits the drawn box: rw13-alike-01, X 0.8 Y
	 * 0.9; -06 and -07, X = Y). In Word's rw15-band-01 to -04 (X 0.8, Y 0.775 to 0.795) the box at k 4
	 * holds 14, 14 / 0.8 = 17.5: the walk for 17 takes k 3 and writes 13, where section 16's readings
	 * kept k 4 (floor(18 x 0.8) = 14 fits) or redid for 14 (k 1); -02 and -03 (Y 0.7 and 0.5) and every
	 * row with custScaleX 1 redo as before. The fixture's label is not the gallery's, so its band lies at
	 * other scales than Word's: the sweep over custScaleY finds a row of each kind and checks that each
	 * refuted reading gives another step on some row.
	 */
	@Test
	public void ruleWalkCollapseIsRedoneInTheUnscaledCoordinates() throws Exception {
		// rw13-alike's frame, 432 x 200; the test's long label (the block list's nodes are wider than
		// Basic Process's: the gallery's label reaches 18 with no step at most of these scales)
		String[] texts = { "Alpha", LONG, "Gamma" };
		double frame = 200;
		boolean kept = false;
		boolean redone = false;
		boolean band = false;
		boolean notScaled = false;
		boolean notYgeX = false;
		boolean notAlike = false;
		boolean notIsotropic = false;
		boolean notNever = false;
		List<double[]> rows = new ArrayList<>();
		for (int y = 99; y >= 50; y--) {
			// X 0.9: with this label the band lies at custScaleY 79 to 88 % (k 7 or 8 where the drawn fit's redo gives 1
			// or 7 and the kept step is 10); X 0.8: rw15-band's scale along
			rows.add(new double[] { 0.9, y / 100.0, y / 100.0, y / 100.0 });
			rows.add(new double[] { 0.8, y / 100.0, y / 100.0, y / 100.0 });
		}
		for (double[] r : new double[][] { { 0.9, 0.9, 0.9, 0.9 }, { 0.7, 0.7, 0.7, 0.7 }, { 0.8, 0.9, 0.7, 0.5 }, { 1, 0.8, 0.8, 0.8 } }) {
			rows.add(r);
		}
		for (double[] r : rows) {
			double[] sx = { r[0], r[0], r[0] };
			double[] sy = { r[1], r[2], r[3] };
			String[] attrs = new String[3];
			for (int i = 0; i < 3; i++) {
				attrs[i] = "custScaleX=\"" + Math.round(sx[i] * 100000) + "\" custScaleY=\"" + Math.round(sy[i] * 100000) + "\"";
			}
			List<SmartArtLayout.Shape> row = nodes(SmartArtLayout.layout(handScaled(texts, attrs), walkLayout(), 432, frame, MEASURE));
			String at = "X " + r[0] + " Y " + r[1] + "/" + r[2] + "/" + r[3];
			int[] want = scaledWalk(row, sx, sy, frame);
			if (want[2] != 18) {
				continue; // the fill does not hold 18 at this scale: no collapse to read
			}
			for (int i = 0; i < 3; i++) {
				double base = 0.6 * row.get(i).w / sx[i];
				assertEquals(at + ", node " + (i + 1), Math.min(sy[i] * base * (1 + want[0] * 3.0 / 64), frame), row.get(i).h, 1e-6);
			}
			boolean keeps = want[0] == want[3];
			kept |= keeps;
			redone |= !keeps;
			int drawnFit = scaledWalk(row, sx, sy, frame, Redo.DRAWN_FIT, Keep.NEVER, false)[0];
			// the band: a step that is neither the kept one nor the redo for the drawn box's own fit
			band |= want[0] != want[3] && want[0] != drawnFit;
			notScaled |= want[0] != scaledWalk(row, sx, sy, frame, Redo.DRAWN_FIT, Keep.SCALED, false)[0];
			notAlike |= want[0] != scaledWalk(row, sx, sy, frame, Redo.DRAWN_FIT, Keep.ALIKE_ALONG, false)[0];
			notIsotropic |= want[0] != scaledWalk(row, sx, sy, frame, Redo.DRAWN_FIT, Keep.ISOTROPIC, false)[0];
			notNever |= want[0] != drawnFit;
			// "custScaleY at least custScaleX on the text node" keeps k1, else the drawn fit's redo
			int ygex = sy[1] >= sx[1] ? want[3] : drawnFit;
			notYgeX |= want[0] != ygex;
		}
		assertTrue("a row whose step is kept", kept);
		assertTrue("a row whose walk is redone", redone);
		assertTrue("a row in the band: redone for a size between the drawn fit and 18", band);
		assertTrue("a row where floor(18 x custScaleX) in the drawn box gives another step", notScaled);
		assertTrue("a row where \"custScaleY at least custScaleX\" gives another step", notYgeX);
		assertTrue("a row where \"alike along\" gives another step", notAlike);
		assertTrue("a row where \"isotropic\" gives another step", notIsotropic);
		assertTrue("a row where the redo for the drawn fit gives another step", notNever);
	}

	/**
	 * rw14-wide-25 to -27 (findings section 16): every node scaled wider (custScaleX 120 %) and shorter,
	 * at 432 x 200: the walk is in the unscaled geometry, the width before custScaleX, at most 18 / 1.2
	 * = 15 pt: 15 pt's step at every custScaleY where the drawn box there holds 15 (with Word's measure
	 * all three of rw14's; with this test's, 95 and 90 %).
	 */
	@Test
	public void ruleWalkNodeScaledWiderWalksAtTheUnscaledWidth() throws Exception {
		// the test's long label (the block list's nodes are wider than Basic Process's)
		String mid = LONG;
		double frame = 200;
		double[] sx = { 1.2, 1.2, 1.2 };
		boolean notDrawn = false;
		boolean notUncapped = false;
		for (int y = 99; y >= 80; y--) {
			List<SmartArtLayout.Shape> row = nodes(SmartArtLayout.layout(scaledNodes(120000, y * 1000, "Alpha", mid, "Gamma"),
					walkLayout(), 432, frame, MEASURE));
			double[] sy = { y / 100.0, y / 100.0, y / 100.0 };
			double base = 0.6 * row.get(0).w / 1.2;
			double[] bases = { base, base, base };
			int[] want = scaledWalk(row, sx, sy, frame);
			// the height: the drawn box at the step, or the unscaled height where that box holds more than the
			// walk's box (the test below)
			int[] wide = wideWalk(row, sx, sy, frame, WideHeight.HOLDS_MORE, WideStep.GAIN_OR_HOLDS_MORE, WideFont.BELOW_FIT);
			for (SmartArtLayout.Shape s : row) {
				assertEquals("custScaleY " + y + "%", Math.min((wide[1] == 1 ? base : sy[0] * base) * (1 + wide[0] * 3.0 / 64), frame), s.h, 1e-6);
			}
			if (y == 95 || y == 90) {
				assertEquals("custScaleY " + y + "%: the walk reaches 18", 18, want[2]);
				assertEquals("custScaleY " + y + "%: 15 pt's step at the unscaled width",
						unscaledSteps(row, sx, bases, 15, Wide.UNSCALED_UNCAPPED), want[0]);
				assertEquals("custScaleY " + y + "%: kept", want[3], want[0]);
			}
			notDrawn |= want[0] != scaledWalk(row, sx, sy, frame, Redo.UNSCALED_COORDS, Keep.NEVER, false, Wide.DRAWN)[0];
			notUncapped |= want[0] != scaledWalk(row, sx, sy, frame, Redo.UNSCALED_COORDS, Keep.NEVER, false, Wide.UNSCALED_UNCAPPED)[0];
		}
		assertTrue("a custScaleY where the drawn width gives another step", notDrawn);
		assertTrue("a custScaleY where the size itself at the unscaled width gives another step", notUncapped);
	}

	/** Where a row every node scaled wider and shorter is drawn at the unscaled height: Word's, or the reading the data refute (findings sections 17 and 18). */
	private enum WideHeight {
		/** where the drawn box at the row's step holds more than the walk's box (round cr082-rulewalk6) */
		HOLDS_MORE,
		/** where the drawn box at the row's step holds 18 exactly (e211e3808) */
		EXACT_18
	}

	/** The one step such a row takes where the walk's size fits ungrown: Word's, or the readings the data refute. */
	private enum WideStep {
		/** where one step holds a size more than ungrown, or the ungrown drawn box holds more than the walk's box (round cr082-rulewalk6) */
		GAIN_OR_HOLDS_MORE,
		/** where one step holds a size more than ungrown only */
		GAIN,
		/** where one step holds the first rule's size only (e211e3808's first clause) */
		FIRST_RULE
	}

	/** The text of a row drawn at the unscaled height: Word's, or the reading the data refute. */
	private enum WideFont {
		/** a point below the drawn box's fit at the step (round cr082-rulewalk6) */
		BELOW_FIT,
		/** a point below the first rule's size (e211e3808) */
		SEVENTEEN
	}

	/** The largest size up to {@code cap} fitting every node of {@code nodes} in its box {@code ws[i]} x {@code hs[i]}, or 0. */
	private static int largestIn(List<SmartArtLayout.Shape> nodes, double[] ws, double[] hs, int cap) {
		for (int size = cap; size >= 5; size--) {
			boolean all = true;
			for (int i = 0; i < nodes.size(); i++) {
				all &= fit1(nodes.get(i), size, ws[i], hs[i]);
			}
			if (all) {
				return size;
			}
		}
		return 0;
	}

	/**
	 * Findings section 18's walk for a row every node scaled wider (custScaleX above 1) and shorter
	 * (custScaleY below 1), from the test's own primitives: {k, the height's kind (1: the unscaled
	 * height, 0: the drawn), the font (0: the plain fit)} for the box {@code frame}. The walk's steps and
	 * the collapse are {@link #scaledWalk}'s; the drawn box at step k (custScaleY applied) is compared
	 * with the walk's box (the unscaled width, the unscaled height grown by the step).
	 */
	private static int[] wideWalk(List<SmartArtLayout.Shape> nodes, double[] sx, double[] sy, double frame, WideHeight height, WideStep step,
			WideFont font) {
		int n = nodes.size();
		double[] w = new double[n];
		double[] wu = new double[n];
		double[] base = new double[n];
		for (int i = 0; i < n; i++) {
			w[i] = nodes.get(i).w;
			wu[i] = w[i] / sx[i];
			base[i] = 0.6 * w[i] / sx[i];
		}
		java.util.function.IntUnaryOperator d = k -> {
			double[] hs = new double[n];
			for (int i = 0; i < n; i++) {
				hs[i] = base[i] * sy[i] * (1 + k * 3.0 / 64);
			}
			return largestIn(nodes, w, hs, 19);
		};
		java.util.function.IntUnaryOperator a = k -> {
			double[] hs = new double[n];
			for (int i = 0; i < n; i++) {
				hs[i] = base[i] * (1 + k * 3.0 / 64);
			}
			return largestIn(nodes, wu, hs, 19);
		};
		int d0 = d.applyAsInt(0);
		if (d0 >= 18) {
			// the first rule holds ungrown: the unscaled height where the fit is 18 exactly and the walk's box holds less
			boolean u = d0 == 18 && (height == WideHeight.EXACT_18 || a.applyAsInt(0) < 18);
			return new int[] { 0, u ? 1 : 0, u ? 17 : 0 };
		}
		int k = scaledWalk(nodes, sx, sy, frame)[0];
		boolean room = true;
		for (int i = 0; i < n; i++) {
			room &= base[i] * sy[i] * (1 + 3.0 / 64) <= frame + 1e-6;
		}
		if (k == 0 && room) {
			int d1 = d.applyAsInt(1);
			switch (step) {
			case GAIN_OR_HOLDS_MORE:
				k = d1 > d0 || d0 > a.applyAsInt(0) ? 1 : 0;
				break;
			case GAIN:
				k = d1 > d0 ? 1 : 0;
				break;
			default:
				k = d1 >= 18 ? 1 : 0;
				break;
			}
		}
		int dk = d.applyAsInt(k);
		boolean u = k > 0 && (height == WideHeight.HOLDS_MORE ? dk > a.applyAsInt(k) : dk == 18);
		int f = u ? (font == WideFont.BELOW_FIT ? Math.min(dk, 18) - 1 : 17) : Math.min(dk, 18);
		return new int[] { k, u ? 1 : 0, f };
	}

	/**
	 * Rows every node scaled wider and shorter (findings sections 16 to 18; rounds cr082-rulewalk4 to
	 * -6: rw2-scaley-16 to -21 = rw14-wide-28 to -30, rw15-band-05 to -09 and -13 to -15, rw17-wide-01
	 * to -15, rw14-wide-25 to -27). The walk is for 18 / custScaleX in the walk's box (the unscaled
	 * width, the unscaled height). Where the drawn box at the row's step holds more than the walk's box,
	 * the row is drawn at the unscaled height at that step, custScaleY not applied, the text a point
	 * below the drawn box's fit (Word's 17 where it holds 18, 15 where 16, 16 where 17: ten rows, four
	 * frames); where it holds the walk's size, the drawn box and its fit; where less, the walk is redone
	 * for what it holds. Where the walk's size fits ungrown, one step is taken where it holds a size
	 * more than ungrown (650 x 400 at custScaleY 0.84 to 0.77 and 0.74 to 0.7) or where the ungrown drawn
	 * box holds more than the walk's box (0.8 and 600 x 200, gaining nothing), none where neither (0.76,
	 * 0.75); none where 18 fits ungrown (0.85 to 0.95: the unscaled height ungrown). Where the text fits
	 * above 18, as drawn (rw15-band-10). The fixture's label is not the gallery's, so its cases lie at
	 * other scales and frames than Word's: the sweep over custScaleY at 650 x 400 and over frames 200
	 * pt tall finds a row of each kind and checks that each refuted reading gives another row.
	 */
	@Test
	public void ruleWalkRowScaledWiderDrawsTheUnscaledHeight() throws Exception {
		String mid = LONG;
		double[] sx = { 1.2, 1.2, 1.2 };
		List<double[]> rows = new ArrayList<>(); // {custScaleY, frame w, frame h}
		for (int y = 99; y >= 70; y--) {
			rows.add(new double[] { y / 100.0, 650, 400 });
		}
		for (int w = 300; w <= 760; w += 10) {
			rows.add(new double[] { 0.9, w, 200 });
		}
		for (int y = 98; y >= 70; y -= 2) {
			rows.add(new double[] { y / 100.0, 400, 200 });
			rows.add(new double[] { y / 100.0, 480, 200 });
			rows.add(new double[] { y / 100.0, 560, 200 });
		}
		boolean ungrownU = false;
		boolean steppedU = false;
		boolean walkedU = false;
		boolean walkedD = false;
		boolean stepGain = false;
		boolean stepHoldsMore = false;
		boolean noStep = false;
		boolean redone = false;
		boolean notExact18 = false;
		boolean notGain = false;
		boolean notFirstRule = false;
		boolean notSeventeen = false;
		for (double[] r : rows) {
			double y = r[0];
			double[] sy = { y, y, y };
			List<SmartArtLayout.Shape> row = nodes(SmartArtLayout.layout(scaledNodes(120000, (int) Math.round(y * 100000), "Alpha", mid, "Gamma"),
					walkLayout(), r[1], r[2], MEASURE));
			String at = "custScaleY " + y + " at " + r[1] + " x " + r[2];
			int[] want = wideWalk(row, sx, sy, r[2], WideHeight.HOLDS_MORE, WideStep.GAIN_OR_HOLDS_MORE, WideFont.BELOW_FIT);
			double u = 0.6 * row.get(0).w / 1.2;
			double g = 1 + want[0] * 3.0 / 64;
			double h = Math.min(want[1] == 1 ? u * g : y * u * g, r[2]);
			for (SmartArtLayout.Shape s : row) {
				assertEquals(at + ": the height", h, s.h, 1e-6);
				if (want[2] > 0) {
					assertEquals(at + ": the font", want[2], (int) s.fontPt);
				}
			}
			int d0 = largestIn(row, new double[] { row.get(0).w, row.get(1).w, row.get(2).w }, new double[] { y * u, y * u, y * u }, 19);
			if (d0 >= 18) {
				ungrownU |= want[1] == 1;
				continue;
			}
			int[] walk = scaledWalk(row, sx, sy, r[2]); // {k after the collapse, the walk's size, F*, k1}
			if (walk[0] == 0) {
				int[] gain = wideWalk(row, sx, sy, r[2], WideHeight.HOLDS_MORE, WideStep.GAIN, WideFont.BELOW_FIT);
				int[] first = wideWalk(row, sx, sy, r[2], WideHeight.HOLDS_MORE, WideStep.FIRST_RULE, WideFont.BELOW_FIT);
				stepGain |= want[0] == 1 && gain[0] == 1;
				stepHoldsMore |= want[0] == 1 && gain[0] == 0;
				noStep |= want[0] == 0;
				steppedU |= want[0] == 1 && want[1] == 1;
				notGain |= want[0] != gain[0];
				notFirstRule |= want[0] != first[0];
			} else {
				redone |= walk[0] < walk[3];
				walkedU |= want[1] == 1;
				walkedD |= want[1] == 0 && want[0] > 0;
			}
			int[] exact = wideWalk(row, sx, sy, r[2], WideHeight.EXACT_18, WideStep.GAIN_OR_HOLDS_MORE, WideFont.BELOW_FIT);
			int[] seventeen = wideWalk(row, sx, sy, r[2], WideHeight.HOLDS_MORE, WideStep.GAIN_OR_HOLDS_MORE, WideFont.SEVENTEEN);
			notExact18 |= want[1] != exact[1];
			notSeventeen |= want[2] != seventeen[2];
		}
		assertTrue("a row where 18 fits ungrown: the unscaled height", ungrownU);
		assertTrue("a row where the walk's size fits ungrown and one step holds more: the unscaled height at the step", steppedU);
		assertTrue("a row whose walk takes steps and whose drawn box there holds more than the walk's box", walkedU);
		assertTrue("a row whose walk takes steps and whose drawn box there holds the walk's size", walkedD);
		assertTrue("a row whose walk is redone for the drawn box's smaller fit", redone);
		assertTrue("a row stepping where one step gains a size", stepGain);
		assertTrue("a row stepping where the ungrown drawn box holds more than the walk's box, gaining nothing", stepHoldsMore);
		assertTrue("a row taking no step", noStep);
		assertTrue("a row where \"18 exactly\" gives another height", notExact18);
		assertTrue("a row where \"a gain only\" gives another step", notGain);
		assertTrue("a row where \"the first rule's size only\" gives another step", notFirstRule);
		assertTrue("a row where 17 gives another font", notSeventeen);
		// short labels, fitting far above 18 (unmeasured): drawn as they are, the text their fit
		List<SmartArtLayout.Shape> large = nodes(SmartArtLayout.layout(scaledNodes(120000, 90000, "Alpha", "Beta", "Gamma"),
				walkLayout(), 650, 400, MEASURE));
		for (SmartArtLayout.Shape s : large) {
			assertEquals(0.9 * 0.6 * s.w / 1.2, s.h, 1e-6);
			assertTrue("the fit, above 18: " + s.fontPt, s.fontPt > 18);
		}
		// scaled wider and taller, the fit 18 exactly: the drawn height
		boolean tallerAt18 = false;
		for (String label : new String[] { LONG, LONGER }) {
			for (int y = 101; y <= 150; y++) {
				List<SmartArtLayout.Shape> taller = nodes(SmartArtLayout.layout(scaledNodes(120000, y * 1000, "Alpha", label, "Gamma"),
						walkLayout(), 650, 400, MEASURE));
				double u = 0.6 * taller.get(0).w / 1.2;
				boolean at18 = true;
				boolean at19 = true;
				for (SmartArtLayout.Shape s : taller) {
					at18 &= fit1(s, 18, s.w, u * y / 100.0);
					at19 &= fit1(s, 19, s.w, u * y / 100.0);
				}
				if (at18 && !at19) {
					tallerAt18 = true;
					for (SmartArtLayout.Shape s : taller) {
						assertEquals("custScaleY " + y + "%: the drawn height", u * y / 100.0, s.h, 1e-6);
					}
				}
			}
		}
		assertTrue("a row scaled wider and taller whose fit is 18", tallerAt18);
		// custScaleX 1: the drawn height
		List<SmartArtLayout.Shape> along = nodes(SmartArtLayout.layout(scaledNodes(100000, 90000, "Alpha", mid, "Gamma"),
				walkLayout(), 650, 400, MEASURE));
		for (SmartArtLayout.Shape s : along) {
			assertEquals(0.9 * 0.6 * s.w, s.h, 1e-6);
		}
		// node 1 alone scaled wider: its own height scaled, the others unscaled
		List<SmartArtLayout.Shape> one = nodes(SmartArtLayout.layout(handScaled(new String[] { "Alpha", mid, "Gamma" },
				"custScaleX=\"120000\" custScaleY=\"90000\""), walkLayout(), 650, 400, MEASURE));
		double u1 = 0.6 * one.get(1).w;
		assertEquals(0.9 * u1, one.get(0).h, 1e-6);
		assertEquals(u1, one.get(1).h, 1e-6);
	}


	/** The text of a hand-scaled row: Word's, or the readings the data refute (findings section 19). */
	private enum Below {
		/** a point below the drawn fit where the box before the hand scales holds less, 19 where that would be 18 (round cr082-rulewalk7) */
		ROW_HOLDS_MORE,
		/** a point below wherever the row is hand-scaled, the box before the hand scales not read */
		EVERYWHERE,
		/** 18 written where the fit is 19 (a point below with no exception) */
		EIGHTEEN,
		/** the binding node's own boxes compared, not the row's */
		OWN_NODE,
		/** the boxes compared unheld by the run's box */
		UNHELD
	}

	/**
	 * Findings section 19's text for a hand-scaled row from the test's own primitives: the drawn fit (where the row grew,
	 * at most 18, the walk's cap), a point below it where the box before the hand scales (the unscaled width, the unscaled
	 * height at the row's step, both held to {@code frameH}) holds less; 19 where that would be 18. {@code sx}, {@code sy}
	 * are the nodes' hand scales. Or one of the refuted readings.
	 */
	private static int scaledFont(List<SmartArtLayout.Shape> nodes, double[] sx, double[] sy, double frameH, Below reading) {
		int n = nodes.size();
		double[] w = new double[n];
		double[] h = new double[n];
		double[] wu = new double[n];
		double[] hu = new double[n];
		boolean grown = false;
		boolean scaled = false;
		for (int i = 0; i < n; i++) {
			SmartArtLayout.Shape s = nodes.get(i);
			w[i] = s.w;
			h[i] = s.h;
			wu[i] = s.w / sx[i];
			double base = 0.6 * wu[i];
			// the step from the drawn height (the hand scale across applied): a height between steps is a step held to
			// the frame, the first past it
			int k = Math.max(0, (int) Math.ceil((h[i] / (base * sy[i]) - 1) / (3.0 / 64) - 1e-9));
			grown |= k > 0;
			double unscaled = base * (1 + k * 3.0 / 64);
			hu[i] = reading == Below.UNHELD ? unscaled : Math.min(unscaled, frameH);
			scaled |= Math.abs(sx[i] - 1) > 1e-9 || Math.abs(sy[i] - 1) > 1e-9;
		}
		int fit = largestIn(nodes, w, h, 65);
		int d = grown ? Math.min(fit, 18) : fit;
		if (!scaled) {
			return d;
		}
		int a;
		if (reading == Below.OWN_NODE) {
			int bind = 0;
			for (int i = 1; i < n; i++) {
				if (largestIn(nodes.subList(i, i + 1), new double[] { w[i] }, new double[] { h[i] }, 65)
						< largestIn(nodes.subList(bind, bind + 1), new double[] { w[bind] }, new double[] { h[bind] }, 65)) {
					bind = i;
				}
			}
			a = largestIn(nodes.subList(bind, bind + 1), new double[] { wu[bind] }, new double[] { hu[bind] }, d);
		} else {
			a = largestIn(nodes, wu, hu, d);
		}
		if (reading != Below.EVERYWHERE && a >= d) {
			return d;
		}
		return reading == Below.EIGHTEEN || d != 19 ? d - 1 : 19;
	}

	/**
	 * Findings section 19 (Word's round cr082-rulewalk7 with rounds -rulewalk3 to -6 and the older sets, 188 of 189 rows):
	 * the text of a hand-scaled row. Where the drawn box holds more than the box before the hand scales (the unscaled
	 * width, the unscaled height, both held to the run's box), the text is a point below the drawn fit, 19 where that
	 * would be 18 (18 is never written: rw19-fit-01 to -04 take 17 where the fit is 18, rw19-fit-05 to -09 and -13 to -20
	 * 19 where it is 19, rw16-fit-03 to -11 19 where 20, rw20-font 21 to 23 where 22 to 24). Where the box before the hand
	 * scales holds the drawn fit too (three short lines bound by the height: rw19-fit-21 to -26, rw12-wide-10 to -12), the
	 * drawn fit stands. The comparison is the row's, not the binding node's (rw12-wide-19: 17 where an unscaled node's
	 * 18 binds beside a node scaled wider holding 15 at the unscaled width); both boxes are the row's as drawn, held to
	 * the run's box (rw20-font-11 to -16: 650 x 70 to 90, 21 where the node's unheld unscaled box would hold 22); a grown
	 * row alike at its step (rw9-wide-15, rw12-wide-18 and -19: 17 at 18). The fixture's labels and boxes are not Word's:
	 * node 1 scaled wider over frames finds a row of each kind, and each refuted reading gives another row.
	 */
	@Test
	public void ruleWalkHandScaledRowWritesAPointBelowTheFit() throws Exception {
		CTDiagramDefinition own = ownWalkLayout();
		double[] one = { 1, 1, 1 };
		boolean fit18 = false;
		boolean fit19 = false;
		boolean fit20 = false;
		boolean above = false;
		boolean kept = false;
		boolean held = false;
		boolean ownBinds = false;
		boolean grownBelow = false;
		boolean grownKept = false;
		boolean notEverywhere = false;
		boolean notEighteen = false;
		boolean notOwn = false;
		boolean notUnheld = false;
		List<Object[]> rows = new ArrayList<>(); // {texts, node 1's custScaleX, frame w, frame h}
		// a two-word label bound by the width, over widths: the fit 17 to 25 ungrown (the row can't grow for 18: its width binds)
		for (int w = 500; w <= 780; w += 4) {
			rows.add(new Object[] { new String[] { "Internationalisati Beta", "Beta", "Gamma" }, 1.2, (double) w, 400.0 });
		}
		// three short lines bound by the height: the box before the hand scales holds the fit too
		for (int w = 560; w <= 720; w += 8) {
			rows.add(new Object[] { new String[] { "Alpha beta gamma delta epsil", "Beta", "Gamma" }, 1.2, (double) w, 400.0 });
		}
		// the same, held to a short frame: the node's own height would hold three lines, the frame fewer
		for (int fh = 60; fh <= 100; fh += 2) {
			rows.add(new Object[] { new String[] { "Alpha beta gamma delta epsil", "Beta", "Gamma" }, 1.2, 650.0, (double) fh });
		}
		// the unscaled node binds, its neighbour scaled wider holds less at the unscaled width
		for (int w = 560; w <= 760; w += 4) {
			rows.add(new Object[] { new String[] { "Internationalisationalis Beta", "Internationalisationa Beta", "Gamma" }, 1.2, (double) w, 400.0 });
		}
		// long labels: the row grows for 18; node 1 scaled wider holds 18 at its step in the drawn box only (LONGER at 150 %),
		// or in both (a short label)
		for (int fh = 100; fh <= 400; fh += 6) {
			rows.add(new Object[] { new String[] { LONGER, LONG, "Gamma" }, 1.5, 432.0, (double) fh });
			rows.add(new Object[] { new String[] { "Alpha", LONG, "Gamma" }, 1.2, 432.0, (double) fh });
		}
		for (Object[] r : rows) {
			String[] texts = (String[]) r[0];
			double x1 = (Double) r[1];
			double fw = (Double) r[2];
			double fh = (Double) r[3];
			double[] sx = { x1, 1, 1 };
			List<SmartArtLayout.Shape> row = nodes(SmartArtLayout.layout(handScaled(texts, "custScaleX=\"" + Math.round(x1 * 100000) + "\""),
					own, fw, fh, MEASURE));
			String at = texts[0] + " | " + texts[1] + " at " + x1 + ", " + fw + " x " + fh;
			int want = scaledFont(row, sx, one, fh, Below.ROW_HOLDS_MORE);
			for (SmartArtLayout.Shape s : row) {
				assertEquals(at + ": the font", want, (int) s.fontPt);
			}
			int fit = largestIn(row, new double[] { row.get(0).w, row.get(1).w, row.get(2).w },
					new double[] { row.get(0).h, row.get(1).h, row.get(2).h }, 65);
			double base = 0.6 * row.get(1).w;
			boolean grown = row.get(1).h > base + 1e-6;
			int everywhere = scaledFont(row, sx, one, fh, Below.EVERYWHERE);
			int eighteen = scaledFont(row, sx, one, fh, Below.EIGHTEEN);
			int ownNode = scaledFont(row, sx, one, fh, Below.OWN_NODE);
			int unheld = scaledFont(row, sx, one, fh, Below.UNHELD);
			if (grown) {
				grownBelow |= want == 17;
				grownKept |= want == 18;
			} else {
				fit18 |= fit == 18 && want == 17;
				fit19 |= fit == 19 && want == 19;
				fit20 |= fit == 20 && want == 19;
				above |= fit > 20 && want == fit - 1;
				kept |= fit > 18 && want == fit;
				held |= want != unheld && fh < base;
				ownBinds |= want != ownNode;
			}
			notEverywhere |= want != everywhere;
			notEighteen |= want != eighteen;
			notOwn |= want != ownNode;
			notUnheld |= want != unheld;
		}
		assertTrue("a row whose fit is 18: 17", fit18);
		assertTrue("a row whose fit is 19: 19", fit19);
		assertTrue("a row whose fit is 20: 19", fit20);
		assertTrue("a row whose fit is above 20: a point below", above);
		assertTrue("a row whose box before the hand scales holds the fit: the fit", kept);
		assertTrue("a row held to a short frame, the boxes compared as drawn", held);
		assertTrue("a row whose unscaled node binds, a point below for its scaled neighbour", ownBinds);
		assertTrue("a grown row whose box before the hand scales holds less at its step: 17", grownBelow);
		assertTrue("a grown row whose box before the hand scales holds 18 at its step: 18", grownKept);
		assertTrue("a row where \"a point below everywhere\" gives another font", notEverywhere);
		assertTrue("a row where \"18 written\" gives another font", notEighteen);
		assertTrue("a row where the binding node's own comparison gives another font", notOwn);
		assertTrue("a row where the unheld boxes give another font", notUnheld);
		// no hand scale: the fit (the comparison is a hand-scaled row's); scaled narrower: the box before the hand scale
		// holds more, the fit
		for (String attr : new String[] { null, "custScaleX=\"80000\"" }) {
			for (int w = 500; w <= 780; w += 40) {
				List<SmartArtLayout.Shape> plain = nodes(SmartArtLayout.layout(handScaled(new String[] { "Internationalisati Beta", "Beta", "Gamma" }, attr),
						own, w, 400, MEASURE));
				int fit = largestIn(plain, new double[] { plain.get(0).w, plain.get(1).w, plain.get(2).w },
						new double[] { plain.get(0).h, plain.get(1).h, plain.get(2).h }, 65);
				assertEquals(attr + " at " + w, fit, (int) plain.get(0).fontPt);
			}
		}
	}

	/** Every node of the block list hand-scaled (thousandths of a percent). */
	private static CTDataModel scaledNodes(int custScaleX, int custScaleY, String... texts) throws Exception {
		Item[] items = new Item[texts.length];
		for (int i = 0; i < texts.length; i++) {
			items[i] = new Item(texts[i], null, null);
		}
		StringBuilder pres = new StringBuilder();
		for (int i = 0; i < texts.length; i++) {
			pres.append("<dgm:pt modelId=\"r" + i + "\" type=\"pres\"><dgm:prSet presAssocID=\"n" + i
					+ "\" presName=\"node\" presStyleLbl=\"node1\" presStyleIdx=\"" + i + "\" presStyleCnt=\"" + texts.length
					+ "\" custScaleX=\"" + custScaleX + "\" custScaleY=\"" + custScaleY + "\"/><dgm:spPr/></dgm:pt>");
		}
		String xml = XmlUtils.marshaltoString(data(items)).replace("</dgm:ptLst>", pres + "</dgm:ptLst>");
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString(xml));
	}

	/**
	 * rw3-band: the range ends at the 32nd step (h 2.5 x the constraint's 0.6 w = 1.5 w, the rule's
	 * fact): a label too long for 18 pt there takes the largest size the range holds, not the band's.
	 */
	@Test
	public void ruleWalkTakesTheLargestSizeWithinTheRange() throws Exception {
		StringBuilder longer = new StringBuilder(LONG);
		for (int i = 0; i < 3; i++) {
			longer.append(", and then some more words to make it longer still");
		}
		CTDataModel data = data(new Item("Alpha", null, null), new Item(longer.toString(), null, null), new Item("Gamma", null, null));
		List<SmartArtLayout.Shape> grown = nodes(SmartArtLayout.layout(data, walkLayout(), 540, 900, MEASURE));
		double base = 0.6 * grown.get(0).w;
		int[] want = search(grown, base, 3.0 / 64, 900);
		assertTrue("below 18 even at the range's end: " + want[0], want[0] < 18);
		assertTrue("grown far: k " + want[1], want[1] > 16 && want[1] <= 32);
		assertEquals(base * (1 + want[1] * 3.0 / 64), grown.get(1).h, 1e-6);
		assertEquals(want[0], (int) grown.get(1).fontPt);
		// a point more needs more than the range: not taken however tall the frame
		SmartArtLayout.Shape b = grown.get(1);
		double[] end = SmartArtLayout.textRectSize(b.textNode, b.w, 2.5 * base);
		assertFalse(TextFit.fitsAt(b.textNode, NodeText.of(b.paramsNode, b.points, b.textNode), want[0] + 1, end[0], end[1], MEASURE, null));
	}

	/**
	 * Vertical Process (process2) in small: a vertical run, the node's own w = 1.8 h, its rules
	 * primFontSz 18, w fact 4, primFontSz 5; the arrows half the nodes' height.
	 */
	private static final String VWALK = "<dgm:layoutDef " + NS + " uniqueId=\"test/vwalk\">"
			+ "<dgm:layoutNode name=\"linearFlow\"><dgm:alg type=\"lin\"><dgm:param type=\"linDir\" val=\"fromT\"/></dgm:alg>"
			+ "<dgm:shape/><dgm:presOf/><dgm:constrLst>"
			+ "<dgm:constr type=\"h\" for=\"ch\" ptType=\"node\" refType=\"h\"/>"
			+ "<dgm:constr type=\"h\" for=\"ch\" ptType=\"sibTrans\" refType=\"h\" refFor=\"ch\" refPtType=\"node\" fact=\"0.5\"/>"
			+ "<dgm:constr type=\"w\" for=\"ch\" ptType=\"node\" op=\"equ\"/>"
			+ "<dgm:constr type=\"primFontSz\" for=\"ch\" ptType=\"node\" op=\"equ\" val=\"65\"/>"
			+ "</dgm:constrLst><dgm:ruleLst/>"
			+ "<dgm:forEach name=\"Name0\" axis=\"ch\" ptType=\"node\">"
			+ "<dgm:layoutNode name=\"node\"><dgm:alg type=\"tx\"/><dgm:shape type=\"roundRect\"/>"
			+ "<dgm:presOf axis=\"desOrSelf\" ptType=\"node\"/><dgm:constrLst>"
			+ "<dgm:constr type=\"w\" refType=\"h\" fact=\"1.8\"/>"
			+ "<dgm:constr type=\"tMarg\" refType=\"primFontSz\" fact=\"0.3\"/>"
			+ "<dgm:constr type=\"bMarg\" refType=\"primFontSz\" fact=\"0.3\"/>"
			+ "<dgm:constr type=\"lMarg\" refType=\"primFontSz\" fact=\"0.3\"/>"
			+ "<dgm:constr type=\"rMarg\" refType=\"primFontSz\" fact=\"0.3\"/>"
			+ "</dgm:constrLst><dgm:ruleLst>"
			+ "<dgm:rule type=\"primFontSz\" val=\"18\" fact=\"NaN\" max=\"NaN\"/>"
			+ "<dgm:rule type=\"w\" val=\"NaN\" fact=\"4\" max=\"NaN\"/>"
			+ "<dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/>"
			+ "</dgm:ruleLst></dgm:layoutNode>"
			+ "<dgm:forEach name=\"Name1\" axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\">"
			+ "<dgm:layoutNode name=\"sibTrans\"><dgm:alg type=\"sp\"/><dgm:shape/><dgm:presOf/></dgm:layoutNode>"
			+ "</dgm:forEach></dgm:forEach></dgm:layoutNode></dgm:layoutDef>";

	/**
	 * rw5-vproc: Vertical Process's walk widens its nodes, in steps of (4 - 1.8) h / 32 (the rule's fact
	 * less the constraint's, of the reference), to the largest size the range holds.
	 */
	@Test
	public void ruleWalkWidensAVerticalRun() throws Exception {
		CTDiagramDefinition vwalk = (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString(VWALK));
		String label = "Twenty six characters long";
		CTDataModel data = data(new Item(label, null, null), new Item(label, null, null), new Item(label, null, null),
				new Item(label, null, null), new Item(label, null, null));
		SmartArtLayout.Result r = SmartArtLayout.layout(data, vwalk, 356.25, 159, MEASURE);
		List<SmartArtLayout.Shape> grown = nodes(r);
		assertEquals(5, grown.size());
		RuleWalk.Walk walk = RuleWalk.of(r.root.children.get(0));
		assertNotNull(walk);
		assertFalse(walk.horizontal);
		assertEquals((4 / 1.8 - 1) / 32, walk.step, 1e-12);
		SmartArtLayout.Shape b = grown.get(0);
		double base = 1.8 * b.h;
		double k = (b.w / base - 1) / walk.step;
		assertTrue("widened, by k = " + k, k > 0.5 && k < 32.5);
		assertEquals("a whole number of steps", Math.rint(k), k, 1e-6);
		NodeText t = NodeText.of(b.paramsNode, b.points, b.textNode);
		int size = b.fontPt;
		assertTrue(size < 18);
		double[] tb = SmartArtLayout.textRectSize(b.textNode, b.w, b.h);
		assertTrue(TextFit.fitsAt(b.textNode, t, size, tb[0], tb[1], MEASURE, null));
		double[] fewer = SmartArtLayout.textRectSize(b.textNode, base * (1 + (Math.rint(k) - 1) * walk.step), b.h);
		assertFalse("one step fewer doesn't hold it", TextFit.fitsAt(b.textNode, t, size, fewer[0], fewer[1], MEASURE, null));
		double[] end = SmartArtLayout.textRectSize(b.textNode, 4 * b.h, b.h);
		assertFalse("a point more needs more than the range", TextFit.fitsAt(b.textNode, t, size + 1, end[0], end[1], MEASURE, null));
		for (SmartArtLayout.Shape s : grown) {
			assertEquals(b.w, s.w, 1e-9);
			assertEquals(b.h, s.h, 1e-9);
		}
	}

	@Test
	public void ruleWalkParsed() throws Exception {
		LayoutNode node = SmartArtLayout.layout(data(new Item("A", null, null)), walkLayout(), 540, 300, MEASURE).root.children.get(0);
		assertEquals("node", node.name);
		RuleWalk.Walk walk = RuleWalk.of(node);
		assertNotNull(walk);
		assertEquals(18, walk.firstFloor);
		// the constraint's 0.6 w to the rule's 1.5 w in 32 steps: 0.9 w / 32 = 3/64 of 0.6 w (the same as
		// the rule's 1.5 / 32 here; ruleWalkWidensAVerticalRun tells the two apart)
		assertEquals((1.5 / 0.6 - 1) / 32, walk.step, 1e-12);
		assertTrue(walk.horizontal);
		assertNull(RuleWalk.of(SmartArtLayout.layout(data(new Item("A", null, null)), layout(), 540, 300, MEASURE).root.children.get(0)));
		String byName = "<dgm:constr type=\"h\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"node\" fact=\"0.6\"/>";
		// the parent's constraint for the node by its point type, as Office's layouts address children
		RuleWalk.Walk byType = RuleWalk.of(walkNode(byName,
				"<dgm:constr type=\"h\" for=\"ch\" ptType=\"node\" refType=\"w\" refFor=\"ch\" refPtType=\"node\" fact=\"0.5\"/>"));
		assertNotNull(byType);
		assertEquals((1.5 / 0.5 - 1) / 32, byType.step, 1e-12);
		// the rules without a size constraint across, or with a bound only: no walk
		assertNull(RuleWalk.of(walkNode(byName, "")));
		assertNull(RuleWalk.of(walkNode(byName,
				"<dgm:constr type=\"h\" for=\"ch\" forName=\"node\" refType=\"w\" refFor=\"ch\" refForName=\"node\" op=\"lte\" fact=\"0.6\"/>")));
	}

	/** The walk layout's first node, its size constraint {@code from} replaced by {@code to}. */
	private static LayoutNode walkNode(String from, String to) throws Exception {
		assertTrue(LAYOUT.contains(from));
		return SmartArtLayout.layout(data(new Item("A", null, null)), walkLayout(LAYOUT.replace(from, to)), 540, 300, MEASURE)
				.root.children.get(0);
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
