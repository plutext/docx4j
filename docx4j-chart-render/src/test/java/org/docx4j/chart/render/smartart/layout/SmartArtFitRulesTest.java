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
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.junit.Test;

/**
 * CR-082 phase 8, the text fits (phase8-findings.md §7): rules read from the gallery's PowerPoint caches where the geometry
 * was exact and the text size wasn't. A whole fill stated in time for a sibling to read it (Basic Pyramid's levelTx); the
 * pyra algorithm's slopes and turns; a margin an ancestor states winning over the node's own (Picture Organization
 * Chart); the tx algorithm's line spacing (Bubble Picture List); a size equal to a factor of another's, both ways (Bullet
 * Timeline); a secFontSz-sized node shrinking by its primFontSz rule (Numbered Dots Vertical's descText). And Word's round
 * cr082-fit8 (§8): an empty placeholder measured by its prompt, a presented transition as a paragraph (Bubble Picture
 * List), the data paragraph's defRPr (the bold titles), a lin's composite child squeezing its overflow (Bullet Timeline).
 */
public class SmartArtFitRulesTest {

	private static final String NS = "xmlns:dgm=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"";

	private static final SmartArtLayout.TextMeasure MEASURE = DiagramTextMeasures
			.of(ChartFonts.of("Aptos Display", "Aptos", null), ThemeColors.of((org.docx4j.dml.Theme) null));

	/** {@code n} top-level nodes with the given texts; the first has a child where {@code child} isn't null */
	private static CTDataModel data(String child, String... texts) throws Exception {
		return dataWith("", child, texts);
	}

	/** As above, with presentation points (hand edits) {@code pres} */
	private static CTDataModel dataWith(String pres, String child, String... texts) throws Exception {
		StringBuilder pts = new StringBuilder(pres + "<dgm:pt modelId=\"0\" type=\"doc\"><dgm:prSet/><dgm:spPr/>"
				+ "<dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></dgm:t></dgm:pt>");
		StringBuilder cxns = new StringBuilder();
		for (int i = 0; i < texts.length; i++) {
			pts.append(pt("n" + i, texts[i]));
			cxns.append(cxn("c" + i, "0", "n" + i, i, "p" + i, "s" + i));
			pts.append("<dgm:pt modelId=\"p").append(i).append("\" type=\"parTrans\"/><dgm:pt modelId=\"s").append(i).append("\" type=\"sibTrans\"/>");
		}
		if (child != null) {
			pts.append(pt("k0", child)).append("<dgm:pt modelId=\"pk\" type=\"parTrans\"/><dgm:pt modelId=\"sk\" type=\"sibTrans\"/>");
			cxns.append(cxn("ck", "n0", "k0", 0, "pk", "sk"));
		}
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:dataModel " + NS + "><dgm:ptLst>" + pts + "</dgm:ptLst><dgm:cxnLst>"
				+ cxns + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>"));
	}

	private static String pt(String id, String text) {
		return "<dgm:pt modelId=\"" + id + "\"><dgm:prSet/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-US\"/><a:t>"
				+ text + "</a:t></a:r></a:p></dgm:t></dgm:pt>";
	}

	private static String cxn(String id, String src, String dst, int ord, String par, String sib) {
		return "<dgm:cxn modelId=\"" + id + "\" srcId=\"" + src + "\" destId=\"" + dst + "\" srcOrd=\"" + ord + "\" destOrd=\"0\" parTransId=\""
				+ par + "\" sibTransId=\"" + sib + "\"/>";
	}

	private static CTDiagramDefinition def(String root) throws Exception {
		return (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:layoutDef " + NS + " uniqueId=\"test\">" + root + "</dgm:layoutDef>"));
	}

	/** The nodes laid out in a row, each item a composite holding {@code item} */
	private static String row(String constraints, String item) {
		return "<dgm:layoutNode name=\"root\"><dgm:alg type=\"lin\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"item\" refType=\"w\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"item\" refType=\"h\"/>"
				+ constraints + "</dgm:constrLst><dgm:ruleLst/><dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">" + item
				+ "</dgm:forEach></dgm:layoutNode>";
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

	/** The one shape of {@code shapes} with text (the second item's L2 is an empty box) */
	private static SmartArtLayout.Shape withText(List<SmartArtLayout.Shape> shapes) {
		SmartArtLayout.Shape out = null;
		for (SmartArtLayout.Shape s : shapes) {
			if (!s.text.trim().isEmpty()) {
				assertNull("one with text", out);
				out = s;
			}
		}
		assertNotNull(out);
		return out;
	}

	private static LayoutNode node(LayoutNode root, String name, int nth) {
		int i = 0;
		for (LayoutNode n : root.flatten()) {
			if (name.equals(n.name) && i++ == nth) {
				return n;
			}
		}
		throw new AssertionError("no " + name + " #" + nth);
	}

	// ---- a whole fill (§7.1), a node placed from a sibling (§7.7)

	/**
	 * Basic Pyramid's level states ctrX, ctrY, w and h of 1 (the fill and centre idiom) and its text box, levelTx, 0.65
	 * of level's w at level's centre: Word's text box is 0.65 of the band, centred in it.
	 */
	private static final String FILL_ITEM = "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"ctrX\" for=\"ch\" forName=\"level\" val=\"1\"/><dgm:constr type=\"ctrY\" for=\"ch\" forName=\"level\" val=\"1\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"level\" val=\"1\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"level\" val=\"1\"/>"
				+ "<dgm:constr type=\"ctrX\" for=\"ch\" forName=\"levelTx\" refType=\"ctrX\" refFor=\"ch\" refForName=\"level\"/>"
				+ "<dgm:constr type=\"ctrY\" for=\"ch\" forName=\"levelTx\" refType=\"ctrY\" refFor=\"ch\" refForName=\"level\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"levelTx\" refType=\"w\" refFor=\"ch\" refForName=\"level\" fact=\"0.65\"/>"
				+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"levelTx\" refType=\"h\" refFor=\"ch\" refForName=\"level\"/>"
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"level\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"levelTx\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/>"
				+ "</dgm:layoutNode></dgm:layoutNode>";

	@Test
	public void aWholeFillIsStatedInTimeForASiblingToReadIt() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(null, "One"), def(row("", FILL_ITEM)), 400, 200);
		SmartArtLayout.Shape level = named(r, "level").get(0);
		assertEquals(0, level.x, 1e-6);
		assertEquals(400, level.w, 1e-6);
		SmartArtLayout.Shape tx = named(r, "levelTx").get(0);
		assertEquals(260, tx.w, 1e-6);
		assertEquals(70, tx.x, 1e-6);
		assertEquals(200, tx.h, 1e-6);
	}

	/**
	 * A node placed only from one sibling follows its hand edits as a moveWith node does (Basic Pyramid's levelTx, at
	 * level's centre: Word's rounds cr082-step3 p1-02 to p1-04, cr082-moves m4-other-10 and -11): level at 50% wide and
	 * moved 0.2 of its unscaled width right, the text box 0.65 of the scaled width at the moved centre.
	 */
	@Test
	public void aNodePlacedFromASiblingFollowsItsHandEdits() throws Exception {
		String pres = "<dgm:pt modelId=\"q0\" type=\"pres\"><dgm:prSet presAssocID=\"n0\" presName=\"level\""
				+ " custScaleX=\"50000\" custLinFactX=\"20000\"/><dgm:spPr/></dgm:pt>";
		SmartArtLayout.Result r = SmartArtLayout.layout(dataWith(pres, null, "One"), def(row("", FILL_ITEM)), 400, 200);
		SmartArtLayout.Shape level = named(r, "level").get(0);
		assertEquals(200, level.w, 1e-6);
		assertEquals(180, level.x, 1e-6);
		SmartArtLayout.Shape tx = named(r, "levelTx").get(0);
		assertEquals(130, tx.w, 1e-6);
		assertEquals(level.x + level.w / 2, tx.x + tx.w / 2, 1e-6);
	}

	/** One moved by hand itself moves by its own edit only (vList4's box and img, each moved: a survey diagram). */
	@Test
	public void aFollowerMovedByHandMovesByItsOwnEditOnly() throws Exception {
		String pres = "<dgm:pt modelId=\"q0\" type=\"pres\"><dgm:prSet presAssocID=\"n0\" presName=\"level\""
				+ " custScaleX=\"50000\" custLinFactX=\"20000\"/><dgm:spPr/></dgm:pt>"
				+ "<dgm:pt modelId=\"q1\" type=\"pres\"><dgm:prSet presAssocID=\"n0\" presName=\"levelTx\""
				+ " custLinFactX=\"10000\"/><dgm:spPr/></dgm:pt>";
		SmartArtLayout.Result r = SmartArtLayout.layout(dataWith(pres, null, "One"), def(row("", FILL_ITEM)), 400, 200);
		SmartArtLayout.Shape level = named(r, "level").get(0);
		SmartArtLayout.Shape tx = named(r, "levelTx").get(0);
		// scaled with level about its centre (135), then moved 0.1 of its own 130 pt: 13 pt, not level's 80 as well
		assertEquals(135 + 13, tx.x, 1e-6);
		assertEquals(180, level.x, 1e-6);
	}

	/** One scaled by hand itself takes its own scale only, not its sibling's as well (review). */
	@Test
	public void aFollowerScaledByHandTakesItsOwnScaleOnly() throws Exception {
		String pres = "<dgm:pt modelId=\"q0\" type=\"pres\"><dgm:prSet presAssocID=\"n0\" presName=\"level\""
				+ " custScaleX=\"50000\"/><dgm:spPr/></dgm:pt>"
				+ "<dgm:pt modelId=\"q1\" type=\"pres\"><dgm:prSet presAssocID=\"n0\" presName=\"levelTx\""
				+ " custScaleX=\"50000\"/><dgm:spPr/></dgm:pt>";
		SmartArtLayout.Result r = SmartArtLayout.layout(dataWith(pres, null, "One"), def(row("", FILL_ITEM)), 400, 200);
		assertEquals(200, named(r, "level").get(0).w, 1e-6);
		assertEquals(130, named(r, "levelTx").get(0).w, 1e-6);
	}

	// ---- the pyra algorithm's slopes (§7.2)

	/** A pyramid of the items' levels, an accent beside each where pyraAcctRatio is stated */
	private static CTDiagramDefinition pyramid(String linDir, boolean accent) throws Exception {
		String alg = "<dgm:alg type=\"pyra\"><dgm:param type=\"linDir\" val=\"" + linDir + "\"/><dgm:param type=\"pyraAcctPos\" val=\"aft\"/>"
				+ "<dgm:param type=\"pyraAcctTxMar\" val=\"step\"/></dgm:alg>";
		String fill = "";
		for (String n : new String[] { "acctBkgd", "acctTx", "level" }) {
			fill += "<dgm:constr type=\"ctrX\" for=\"ch\" forName=\"" + n + "\" val=\"1\"/><dgm:constr type=\"ctrY\" for=\"ch\" forName=\"" + n + "\" val=\"1\"/>"
					+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"" + n + "\" val=\"1\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"" + n + "\" val=\"1\"/>";
		}
		String accents = !accent ? ""
				: "<dgm:layoutNode name=\"acctBkgd\"><dgm:alg type=\"sp\"/><dgm:shape type=\"nonIsoscelesTrapezoid\"/><dgm:presOf axis=\"des\" ptType=\"node\"/>"
						+ "<dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
						+ "<dgm:layoutNode name=\"acctTx\"><dgm:alg type=\"tx\"/><dgm:shape type=\"nonIsoscelesTrapezoid\" hideGeom=\"1\"/>"
						+ "<dgm:presOf axis=\"des\" ptType=\"node\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>";
		String item = "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>" + fill
				+ "</dgm:constrLst><dgm:ruleLst/>" + accents
				+ "<dgm:layoutNode name=\"level\"><dgm:alg type=\"tx\"/><dgm:shape type=\"trapezoid\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/>"
				+ "<dgm:ruleLst/></dgm:layoutNode></dgm:layoutNode>";
		String root = "<dgm:layoutNode name=\"root\">" + alg + "<dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ (accent ? "<dgm:constr type=\"pyraAcctRatio\" val=\"0.32\"/>" : "") + "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:forEach name=\"each\" axis=\"ch\" ptType=\"node\">" + item + "</dgm:forEach></dgm:layoutNode>";
		return def(root);
	}

	/**
	 * Word's Basic Pyramid, three bands in 650 x 400: each level's trapezoid inset half the step (650 / 6) on each side,
	 * its adj 108.33 / 133.33 = 0.8125 (Word's 81250); upright where the apex points up, turned 180 where down.
	 */
	@Test
	public void aBandSlopesByHalfTheStepAndTurnsWithTheApex() throws Exception {
		for (String dir : new String[] { "fromB", "fromT" }) {
			SmartArtLayout.Result r = SmartArtLayout.layout(data(null, "One", "Two", "Three"), pyramid(dir, false), 650, 400);
			List<SmartArtLayout.Shape> levels = named(r, "level");
			assertEquals(3, levels.size());
			for (SmartArtLayout.Shape s : levels) {
				assertNotNull(dir, s.node.adjustments);
				assertEquals(dir, 0.8125, s.node.adjustments.get(1), 1e-9);
				assertEquals(dir, "fromT".equals(dir) ? 180 : 0, s.rot, 1e-9);
			}
		}
	}

	/**
	 * Word's Basic Pyramid with an accent (pyraAcctRatio 0.32): the levels' step scaled with them (adj 0.5525, Word's
	 * 55250); the accent a nonIsoscelesTrapezoid turned 180 with adj2 the step, its text box from the level's edge to
	 * the right (pyraAcctTxMar step), no slant of its own; where the apex points down, unturned with adj1 the step.
	 */
	@Test
	public void anAccentSlantsByTheStepAndItsTextStartsAtTheLevel() throws Exception {
		for (String dir : new String[] { "fromB", "fromT" }) {
			boolean down = "fromT".equals(dir);
			SmartArtLayout.Result r = SmartArtLayout.layout(data("Child", "One", "Two", "Three"), pyramid(dir, true), 650, 400);
			for (SmartArtLayout.Shape s : named(r, "level")) {
				assertEquals(dir, 0.5525, s.node.adjustments.get(1), 1e-9);
			}
			// the first band (a triangle) and the second; Word's 55250 for each, the short side the band's height
			for (int band = 0; band < 2; band++) {
				LayoutNode bkgd = node(r.root, "acctBkgd", band);
				LayoutNode tx = node(r.root, "acctTx", band);
				LayoutNode level = node(r.root, "level", band);
				assertEquals(dir, down ? 0 : 180, bkgd.rotation, 1e-9);
				assertEquals(dir, down ? 0.5525 : 0, bkgd.adjustments.get(1), 1e-9);
				assertEquals(dir, down ? 0 : 0.5525, bkgd.adjustments.get(2), 1e-9);
				assertEquals(dir, 0, tx.adjustments.get(1), 1e-9);
				assertEquals(dir, 0, tx.adjustments.get(2), 1e-9);
				assertEquals(dir, bkgd.rotation, tx.rotation, 1e-9);
				assertEquals(dir, level.box.x + level.box.w, tx.box.x, 1e-6);
				assertEquals(dir, bkgd.box.x + bkgd.box.w, tx.box.x + tx.box.w, 1e-6);
				assertTrue(dir, bkgd.box.x < tx.box.x);
			}
		}
	}

	// ---- a margin an ancestor states (§7.3)

	/**
	 * Picture Organization Chart's rootText1: its parent leaves room for the picture (lMarg 1.05 x w, a length read in
	 * millimetres), the node states 0.05 x primFontSz on every side. Word's lIns is the parent's, the others the node's.
	 */
	@Test
	public void aMarginAnAncestorStatesWinsOverTheNodesOwn() throws Exception {
		String item = "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"text\" refType=\"w\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"text\" refType=\"h\"/>"
				+ "<dgm:constr type=\"lMarg\" for=\"ch\" forName=\"text\" refType=\"w\" fact=\"1.05\"/></dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"text\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ "<dgm:constr type=\"primFontSz\" val=\"20\"/>"
				+ "<dgm:constr type=\"lMarg\" refType=\"primFontSz\" fact=\"0.05\"/><dgm:constr type=\"rMarg\" refType=\"primFontSz\" fact=\"0.05\"/>"
				+ "<dgm:constr type=\"tMarg\" refType=\"primFontSz\" fact=\"0.05\"/><dgm:constr type=\"bMarg\" refType=\"primFontSz\" fact=\"0.05\"/>"
				+ "</dgm:constrLst><dgm:ruleLst/></dgm:layoutNode></dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(null, "One"), def(row("", item)), 200, 100, MEASURE);
		SmartArtLayout.Shape s = named(r, "text").get(0);
		assertEquals(20, (int) s.fontPt);
		// 1.05 x 200 pt read as millimetres: 74.08 pt
		assertEquals(Math.round(1.05 * 200 / Constraints.POINTS_PER_MM * 12700), (long) s.textBody.getBodyPr().getLIns());
		assertEquals(12700L, (long) s.textBody.getBodyPr().getRIns());
		assertEquals(12700L, (long) s.textBody.getBodyPr().getTIns());
	}

	// ---- line spacing (§7.4)

	/** Bubble Picture List's lnSpCh 15: its bullet paragraphs at 15% line spacing; lnSpPar the node's own paragraphs. */
	@Test
	public void theTxAlgorithmsLineSpacingIsCached() throws Exception {
		String item = "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"text\" refType=\"w\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"text\" refType=\"h\"/>"
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"text\"><dgm:alg type=\"tx\"><dgm:param type=\"lnSpCh\" val=\"15\"/><dgm:param type=\"lnSpPar\" val=\"100\"/>"
				+ "</dgm:alg><dgm:shape type=\"rect\"/><dgm:presOf axis=\"desOrSelf\" ptType=\"node\"/><dgm:constrLst>"
				+ "<dgm:constr type=\"primFontSz\" val=\"20\"/></dgm:constrLst><dgm:ruleLst/></dgm:layoutNode></dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data("Child", "One"), def(row("", item)), 400, 200, MEASURE);
		SmartArtLayout.Shape s = named(r, "text").get(0);
		List<CTTextParagraph> ps = s.textBody.getP();
		assertEquals(2, ps.size());
		assertEquals(0, (int) ps.get(0).getPPr().getLvl());
		assertEquals(100000, ps.get(0).getPPr().getLnSpc().getSpcPct().getVal());
		assertEquals(1, (int) ps.get(1).getPPr().getLvl());
		assertEquals(15000, ps.get(1).getPPr().getLnSpc().getSpcPct().getVal());
	}

	// ---- a size equal to a factor of another's (§7.5)

	/**
	 * Bullet Timeline's L2 = 0.75 x L1, op equ: the target at the factor of the reference, rounded (Word's 11 beside 15),
	 * not pulled into one size with it; where the target fits only smaller, the reference comes down for it.
	 */
	private static CTDiagramDefinition twoLevels(double secondH) throws Exception {
		String item = "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"L1\" refType=\"w\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"L1\" refType=\"h\" fact=\"0.5\"/>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"L2\" refType=\"w\"/><dgm:constr type=\"t\" for=\"ch\" forName=\"L2\" refType=\"h\" fact=\"0.5\"/>"
				+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"L2\" refType=\"h\" fact=\"" + secondH + "\"/></dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"L1\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ "<dgm:constr type=\"lMarg\"/><dgm:constr type=\"rMarg\"/><dgm:constr type=\"tMarg\"/><dgm:constr type=\"bMarg\"/>"
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"L2\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"des\" ptType=\"node\"/><dgm:constrLst>"
				+ "<dgm:constr type=\"lMarg\"/><dgm:constr type=\"rMarg\"/><dgm:constr type=\"tMarg\"/><dgm:constr type=\"bMarg\"/>"
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst></dgm:layoutNode>"
				+ "</dgm:layoutNode>";
		return def(row("<dgm:constr type=\"primFontSz\" for=\"des\" forName=\"L1\" val=\"20\"/>"
				+ "<dgm:constr type=\"primFontSz\" for=\"des\" forName=\"L2\" refType=\"primFontSz\" refFor=\"des\" refForName=\"L1\" op=\"equ\" fact=\"0.75\"/>"
				+ "<dgm:constr type=\"primFontSz\" for=\"des\" forName=\"L1\" op=\"equ\"/><dgm:constr type=\"primFontSz\" for=\"des\" forName=\"L2\" op=\"equ\"/>",
				item));
	}

	@Test
	public void aSizeAtAFactorOfAnothersIsThatShare() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data("Child", "One", "Two"), twoLevels(0.5), 400, 200, MEASURE);
		for (SmartArtLayout.Shape s : named(r, "L1")) {
			assertEquals(20, (int) s.fontPt);
		}
		assertEquals(15, (int) withText(named(r, "L2")).fontPt);
	}

	@Test
	public void aReferenceComesDownForATargetThatFitsOnlySmaller() throws Exception {
		// L2's box 4 pt high: its text fits only at a few points, and L1 comes down to the size whose share that is
		SmartArtLayout.Result r = SmartArtLayout.layout(data("Child", "One", "Two"), twoLevels(0.02), 400, 200, MEASURE);
		int l2 = withText(named(r, "L2")).fontPt;
		assertTrue(String.valueOf(l2), l2 < 15);
		for (SmartArtLayout.Shape s : named(r, "L1")) {
			assertEquals(l2, Math.round(s.fontPt * 0.75));
			assertTrue(String.valueOf(s.fontPt), Math.round((s.fontPt + 1) * 0.75) > l2);
		}
	}

	// ---- a secFontSz-sized node's floor (§7.6)

	/**
	 * Numbered Dots Vertical's descText: secFontSz 14, primFontSz from it, its rule primFontSz down to 7. Its text shrinks
	 * where it doesn't fit at 14 (Word's 11), not left at 14.
	 */
	@Test
	public void aSecondarySizedNodeShrinksByItsPrimaryRule() throws Exception {
		String item = "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"desc\" refType=\"w\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"desc\" refType=\"h\"/>"
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"desc\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst>"
				+ "<dgm:constr type=\"secFontSz\" val=\"14\"/><dgm:constr type=\"primFontSz\" refType=\"secFontSz\"/>"
				+ "<dgm:constr type=\"lMarg\"/><dgm:constr type=\"rMarg\"/><dgm:constr type=\"tMarg\"/><dgm:constr type=\"bMarg\"/>"
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"7\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst></dgm:layoutNode>"
				+ "</dgm:layoutNode>";
		// 12 pt high: one line of 14 pt doesn't fit, one of 11 does
		SmartArtLayout.Result r = SmartArtLayout.layout(data(null, "Node"), def(row("", item)), 200, 12, MEASURE);
		int size = named(r, "desc").get(0).fontPt;
		assertTrue(String.valueOf(size), size < 14 && size >= 7);
	}

	// ---- Word's round cr082-fit8 (§8): placeholder prompts, transitions as paragraphs, the data's defRPr, a lin child's
	// overflow

	/**
	 * One parent, n0, with children k0, k1...: a child's text starting with "?" is an empty placeholder whose prompt is
	 * the rest (prSet phldr="1" phldrT); one starting with "*" is bold (its paragraph's defRPr b="1"). Every transition
	 * point is in the data.
	 */
	private static CTDataModel family(String parent, String... children) throws Exception {
		StringBuilder pts = new StringBuilder("<dgm:pt modelId=\"0\" type=\"doc\"><dgm:prSet/><dgm:spPr/>"
				+ "<dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></dgm:t></dgm:pt>");
		StringBuilder cxns = new StringBuilder();
		pts.append(point("n0", parent)).append("<dgm:pt modelId=\"p0\" type=\"parTrans\"/><dgm:pt modelId=\"s0\" type=\"sibTrans\"/>");
		cxns.append(cxn("c0", "0", "n0", 0, "p0", "s0"));
		for (int i = 0; i < children.length; i++) {
			pts.append(point("k" + i, children[i]));
			cxns.append(cxn("ck" + i, "n0", "k" + i, i, "pk" + i, "sk" + i));
			pts.append("<dgm:pt modelId=\"pk").append(i).append("\" type=\"parTrans\"/><dgm:pt modelId=\"sk").append(i).append("\" type=\"sibTrans\"/>");
		}
		return (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:dataModel " + NS + "><dgm:ptLst>" + pts + "</dgm:ptLst><dgm:cxnLst>"
				+ cxns + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>"));
	}

	private static String point(String id, String text) {
		if (text.startsWith("?")) {
			return "<dgm:pt modelId=\"" + id + "\"><dgm:prSet phldrT=\"" + text.substring(1) + "\" phldr=\"1\"/><dgm:spPr/>"
					+ "<dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></dgm:t></dgm:pt>";
		}
		String ppr = text.startsWith("*") ? "<a:pPr><a:defRPr b=\"1\"/></a:pPr>" : "";
		return "<dgm:pt modelId=\"" + id + "\"><dgm:prSet/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/><a:p>" + ppr
				+ "<a:r><a:rPr lang=\"en-US\"/><a:t>" + text.replace("*", "") + "</a:t></a:r></a:p></dgm:t></dgm:pt>";
	}

	/** A composite item holding one text node of the given presOf, filling {@code wFact} x {@code hFact} of the item */
	private static String textItem(String presOf, String params, double wFact, double hFact) {
		return "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"text\" refType=\"w\" fact=\"" + wFact + "\"/>"
				+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"text\" refType=\"h\" fact=\"" + hFact + "\"/></dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"text\"><dgm:alg type=\"tx\">" + params + "</dgm:alg><dgm:shape type=\"rect\"/>" + presOf + "<dgm:constrLst>"
				+ "<dgm:constr type=\"primFontSz\" val=\"20\"/>"
				+ "<dgm:constr type=\"lMarg\"/><dgm:constr type=\"rMarg\"/><dgm:constr type=\"tMarg\"/><dgm:constr type=\"bMarg\"/>"
				+ "</dgm:constrLst><dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"5\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst></dgm:layoutNode>"
				+ "</dgm:layoutNode>";
	}

	private static final String PROMPT = "Write a description of the significance of this event";

	/**
	 * Bullet Timeline's L2TextContainer with the gallery data: every event has an empty placeholder child whose prompt is
	 * "Write a description of the significance of this event". Word fits the body as if the prompt were its text (15 and
	 * 11 with the placeholders, 20 and 15 without them: Word's round cr082-fit8, bt1-gallery) and caches the paragraph
	 * empty.
	 */
	@Test
	public void anEmptyPlaceholderIsMeasuredByItsPromptAndCachedEmpty() throws Exception {
		CTDiagramDefinition def = def(row("", textItem("<dgm:presOf axis=\"des\" ptType=\"node\"/>", "", 1, 1)));
		// 400 x 60: "Child" and an empty line fit at 20; "Child" and the prompt on two lines don't
		SmartArtLayout.Shape prompted = named(SmartArtLayout.layout(family("One", "Child", "?" + PROMPT), def, 400, 60, MEASURE), "text").get(0);
		SmartArtLayout.Shape plain = named(SmartArtLayout.layout(family("One", "Child", "?"), def, 400, 60, MEASURE), "text").get(0);
		assertEquals(20, (int) plain.fontPt);
		assertTrue(String.valueOf(prompted.fontPt), prompted.fontPt < 20);
		List<CTTextParagraph> ps = prompted.textBody.getP();
		assertEquals(2, ps.size());
		assertTrue(ps.get(1).getEGTextRun().isEmpty());
		assertNotNull(ps.get(1).getEndParaRPr());
		assertEquals(prompted.fontPt * 100, (int) ps.get(1).getEndParaRPr().getSz());
	}

	/**
	 * Bubble Picture List's parent_text presents desOrSelf with no point type: Word caches a bullet paragraph for each
	 * child's parTrans and for every sibTrans but the last, empty, at the child size, and fits the block with them (30, 22,
	 * 17 and 12 for one to five children, Word's round cr082-fit8 bp2-kids; 35 for 31 in the gallery without them).
	 */
	@Test
	public void aPresentedTransitionIsAParagraphOfItsOwn() throws Exception {
		CTDiagramDefinition def = def(row("", textItem("<dgm:presOf axis=\"desOrSelf\"/>", "<dgm:param type=\"lnSpCh\" val=\"15\"/>", 1, 1)));
		SmartArtLayout.Shape s = named(SmartArtLayout.layout(family("One", "A", "B"), def, 400, 400, MEASURE), "text").get(0);
		List<CTTextParagraph> ps = s.textBody.getP();
		String[] texts = { "One", "", "A", "", "", "B" };
		assertEquals(texts.length, ps.size());
		for (int i = 0; i < texts.length; i++) {
			CTTextParagraph p = ps.get(i);
			assertEquals(i == 0 ? 0 : 1, (int) p.getPPr().getLvl());
			if (texts[i].isEmpty()) {
				assertTrue(p.getEGTextRun().isEmpty());
				assertEquals(15000, p.getPPr().getLnSpc().getSpcPct().getVal());
				assertNotNull(p.getPPr().getBuChar());
				assertEquals(Math.round(s.fontPt * NodeText.DESCENDANT_SCALE) * 100, (long) p.getEndParaRPr().getSz());
			} else {
				assertEquals(texts[i], ((org.docx4j.dml.CTRegularTextRun) p.getEGTextRun().get(0)).getT());
			}
		}
	}

	/**
	 * The gallery's titles are bold by their data paragraph's defRPr (Bullet Timeline's and twenty more layouts'): Word
	 * caches the defRPr in the paragraph and measures the text by it (Small Dots Horizontal's titleText 27 for the
	 * engine's 28 until then; Word's round cr082-fit8 bt2-l1len-07: one long word, 13 for a plain 14).
	 */
	@Test
	public void aDataParagraphsDefaultRunPropertiesAreCachedAndMeasured() throws Exception {
		CTDiagramDefinition def = def(row("", textItem("<dgm:presOf axis=\"self\"/>", "", 1, 1)));
		// 210 x 48: the word is 200.7 pt wide upright at 14 (Akasia, Aptos's clone), 214.4 bold; 199 bold at 13
		SmartArtLayout.Shape bold = named(SmartArtLayout.layout(family("*Supercalifragilisticexpialidocious"), def, 210, 48, MEASURE), "text").get(0);
		SmartArtLayout.Shape plain = named(SmartArtLayout.layout(family("Supercalifragilisticexpialidocious"), def, 210, 48, MEASURE), "text").get(0);
		assertEquals(14, (int) plain.fontPt);
		assertEquals(13, (int) bold.fontPt);
		assertEquals(Boolean.TRUE, bold.textBody.getP().get(0).getPPr().getDefRPr().isB());
		assertNull(plain.textBody.getP().get(0).getPPr().getDefRPr());
	}

	/**
	 * A composite with a pin 0.16h square at the origin, a text at the pin's right 0.83w wide (Bullet Timeline's event) and
	 * a block from 0.9h to 1.1h (Bullet Timeline Inverted's ConnectorPoint below its composite).
	 */
	private static final String OVERFLOWING = "<dgm:constrLst>"
			+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"pin\" refType=\"h\" fact=\"0.16\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"pin\" refType=\"h\" fact=\"0.16\"/>"
			+ "<dgm:constr type=\"l\" for=\"ch\" forName=\"pin\"/><dgm:constr type=\"t\" for=\"ch\" forName=\"pin\"/>"
			+ "<dgm:constr type=\"l\" for=\"ch\" forName=\"text\" refType=\"r\" refFor=\"ch\" refForName=\"pin\"/>"
			+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"text\" refType=\"w\" fact=\"0.83\"/>"
			+ "<dgm:constr type=\"t\" for=\"ch\" forName=\"text\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"text\" refType=\"h\" fact=\"0.5\"/>"
			+ "<dgm:constr type=\"l\" for=\"ch\" forName=\"tall\"/><dgm:constr type=\"w\" for=\"ch\" forName=\"tall\" refType=\"w\" fact=\"0.5\"/>"
			+ "<dgm:constr type=\"t\" for=\"ch\" forName=\"tall\" refType=\"h\" fact=\"0.9\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"tall\" refType=\"h\" fact=\"0.2\"/>"
			+ "</dgm:constrLst><dgm:ruleLst/>"
			+ "<dgm:layoutNode name=\"pin\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
			+ "<dgm:layoutNode name=\"text\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
			+ "<dgm:layoutNode name=\"tall\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>";

	/**
	 * Bullet Timeline at 650 x 400: each event's L1 and L2 reach 0.16h + 0.83w, 7 pt past the composite the lin gave
	 * them. Word keeps the composites where the lin put them and squeezes each one's content along x by w over that:
	 * every position from the composite's left and every width, the ConnectLine's 0.01h too, the heights as they were
	 * (0.9737 at 650; 0.8696 to 0.9905 at 400 to 700 wide and 2 to 8 nodes: Word's round cr082-fit8). Bullet Timeline
	 * Inverted's ConnectorPoint reaches 0.026h below: the same along y, 0.974659, x as it was.
	 */
	@Test
	public void aLinsCompositeChildSqueezesItsOverflowBackAlongThatAxis() throws Exception {
		String item = "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/>" + OVERFLOWING + "</dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(null, "One"), def(row("", item)), 200, 400);
		// 64 + 166 = 230 wide for 200, 360 + 80 = 440 high for 400
		double sx = 200 / 230.0, sy = 400 / 440.0;
		SmartArtLayout.Shape pin = named(r, "pin").get(0), text = named(r, "text").get(0), tall = named(r, "tall").get(0);
		assertEquals(0, pin.x, 1e-9);
		assertEquals(64 * sx, pin.w, 1e-9);
		assertEquals(64 * sy, pin.h, 1e-9);
		assertEquals(64 * sx, text.x, 1e-9);
		assertEquals(166 * sx, text.w, 1e-9);
		assertEquals(200 * sy, text.h, 1e-9);
		assertEquals(200, text.x + text.w, 1e-9);
		assertEquals(360 * sy, tall.y, 1e-9);
		assertEquals(80 * sy, tall.h, 1e-9);
		assertEquals(100 * sx, tall.w, 1e-9);
		assertEquals(400, tall.y + tall.h, 1e-9);
	}

	/**
	 * The squeeze is a lin child's (measured there): a root composite's children keep their stated boxes (Basic Venn's
	 * circles past its edges, Increasing Arrows Process's and Ascending Picture Accent Process's children past the bottom,
	 * the gallery's caches), as do a cycle's (Radial List).
	 */
	@Test
	public void aRootCompositeKeepsItsChildrenWhereTheyOverflow() throws Exception {
		SmartArtLayout.Result r = SmartArtLayout.layout(data(null, "One"),
				def("<dgm:layoutNode name=\"root\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/>" + OVERFLOWING + "</dgm:layoutNode>"), 200, 400);
		assertEquals(64, named(r, "pin").get(0).w, 1e-9);
		assertEquals(166, named(r, "text").get(0).w, 1e-9);
		assertEquals(80, named(r, "tall").get(0).h, 1e-9);
	}

	/**
	 * Not along an axis a child may grow along (Horizontal Bullet List's parTx and desTx, rule h INF: the item grows past
	 * the lin's h with its text and the lin takes the height; the survey's s82-21f1a076c3-02 was exact before the squeeze
	 * and 22 for 16 with it unguarded).
	 */
	@Test
	public void aCompositeWhoseChildMayGrowIsNotSqueezedAlongThatAxis() throws Exception {
		String grown = OVERFLOWING.replace("<dgm:layoutNode name=\"tall\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/>",
				"<dgm:layoutNode name=\"tall\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf/><dgm:constrLst/>"
						+ "<dgm:ruleLst><dgm:rule type=\"h\" val=\"INF\" fact=\"NaN\" max=\"NaN\"/></dgm:ruleLst>");
		assertTrue(!grown.equals(OVERFLOWING));
		String item = "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/>" + grown + "</dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(null, "One"), def(row("", item)), 200, 400);
		// x squeezed as before, y not: the heights as stated
		assertEquals(166 * 200 / 230.0, named(r, "text").get(0).w, 1e-9);
		assertEquals(80, named(r, "tall").get(0).h, 1e-9);
		assertEquals(200, named(r, "text").get(0).h, 1e-9);
	}

	/** A child past the left or top edge is left where its constraints put it (Word's factor there not read: §8.2). */
	@Test
	public void aChildPastTheLeftOrTopEdgeIsNotSqueezed() throws Exception {
		String item = "<dgm:layoutNode name=\"item\"><dgm:alg type=\"composite\"/><dgm:shape/><dgm:presOf/><dgm:constrLst>"
				+ "<dgm:constr type=\"w\" for=\"ch\" forName=\"pin\" refType=\"h\" fact=\"0.16\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"pin\" refType=\"h\" fact=\"0.16\"/>"
				+ "<dgm:constr type=\"l\" for=\"ch\" forName=\"pin\" refType=\"w\" fact=\"-0.1\"/><dgm:constr type=\"t\" for=\"ch\" forName=\"pin\" refType=\"h\" fact=\"-0.1\"/>"
				+ "<dgm:constr type=\"l\" for=\"ch\" forName=\"text\" refType=\"w\" fact=\"0.2\"/><dgm:constr type=\"w\" for=\"ch\" forName=\"text\" refType=\"w\" fact=\"0.5\"/>"
				+ "<dgm:constr type=\"t\" for=\"ch\" forName=\"text\"/><dgm:constr type=\"h\" for=\"ch\" forName=\"text\" refType=\"h\" fact=\"0.5\"/>"
				+ "</dgm:constrLst><dgm:ruleLst/>"
				+ "<dgm:layoutNode name=\"pin\"><dgm:alg type=\"sp\"/><dgm:shape type=\"rect\"/><dgm:presOf/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "<dgm:layoutNode name=\"text\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/><dgm:constrLst/><dgm:ruleLst/></dgm:layoutNode>"
				+ "</dgm:layoutNode>";
		SmartArtLayout.Result r = SmartArtLayout.layout(data(null, "One"), def(row("", item)), 200, 400);
		assertEquals(64, named(r, "pin").get(0).w, 1e-9);
		assertEquals(64, named(r, "pin").get(0).h, 1e-9);
		assertEquals(100, named(r, "text").get(0).w, 1e-9);
		assertEquals(200, named(r, "text").get(0).h, 1e-9);
	}
}
