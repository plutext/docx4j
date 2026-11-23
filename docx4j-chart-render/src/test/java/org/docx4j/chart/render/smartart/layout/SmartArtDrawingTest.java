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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.XmlUtils;
import org.docx4j.dml.diagram.CTColors;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.dml.diagram2008.CTShape;
import org.junit.Test;

/**
 * The drawing cache the engine writes (CR-082 phase 4, findings §13.29): the colour lists' rules on
 * the values Word cached for them, the z-order on small trees shaped as the layouts Word's caches
 * settled it on, and the fixture's painting against Word's cache.
 */
public class SmartArtDrawingTest {

	private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";
	private static final String DGM = "http://schemas.openxmlformats.org/drawingml/2006/diagram";

	private static CTColors list(String meth, String colours) throws Exception {
		org.docx4j.dml.diagram.CTColorTransform def = (org.docx4j.dml.diagram.CTColorTransform) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<dgm:colorsDef xmlns:dgm=\"" + DGM + "\" xmlns:a=\"" + A + "\"><dgm:styleLbl name=\"node1\"><dgm:fillClrLst"
						+ (meth == null ? "" : " meth=\"" + meth + "\"") + ">" + colours + "</dgm:fillClrLst></dgm:styleLbl></dgm:colorsDef>"));
		return def.getStyleLbl().get(0).getFillClrLst();
	}

	/** {the colour's value, hueOff, satOff, lumOff, alphaOff} of a list colour */
	private static Object[] offsets(Object colour) {
		String val = colour instanceof org.docx4j.dml.CTSRgbColor ? ((org.docx4j.dml.CTSRgbColor) colour).getVal()
				: colour instanceof org.docx4j.dml.CTSchemeColor ? ((org.docx4j.dml.CTSchemeColor) colour).getVal().value() : null;
		Map<String, Integer> o = new HashMap<>();
		for (JAXBElement<?> t : ((colour instanceof org.docx4j.dml.CTSRgbColor) ? ((org.docx4j.dml.CTSRgbColor) colour).getEGColorTransform()
				: ((org.docx4j.dml.CTSchemeColor) colour).getEGColorTransform())) {
			Object v = t.getValue();
			int n = v instanceof org.docx4j.dml.CTAngle ? ((org.docx4j.dml.CTAngle) v).getVal()
					: v instanceof org.docx4j.dml.CTPercentage ? ((org.docx4j.dml.CTPercentage) v).getVal()
							: v instanceof org.docx4j.dml.CTFixedPercentage ? ((org.docx4j.dml.CTFixedPercentage) v).getVal() : 0;
			o.put(t.getName().getLocalPart(), n);
		}
		return new Object[] { val, o.get("hueOff"), o.get("satOff"), o.get("lumOff"), o.get("alphaOff") };
	}

	private static Object[] at(CTColors l, int idx, int cnt) {
		return offsets(SmartArtDrawing.listColour(l, new SmartArtDrawing.Label("node1", idx, cnt), null));
	}

	@Test
	public void repeatTakesTheIndexsColourWrapping() throws Exception {
		// colorful1: 7 nodes on 5 colours, the sixth back to the first (Word's cache, s82-13e0ba3c2f-01)
		CTColors l = list("repeat", "<a:srgbClr val=\"C0504D\"/><a:srgbClr val=\"9BBB59\"/><a:srgbClr val=\"8064A2\"/>"
				+ "<a:srgbClr val=\"4BACC6\"/><a:srgbClr val=\"F79646\"/>");
		assertArrayEquals(new Object[] { "C0504D", 0, 0, 0, 0 }, at(l, 0, 7));
		assertArrayEquals(new Object[] { "C0504D", 0, 0, 0, 0 }, at(l, 5, 7));
		assertArrayEquals(new Object[] { "9BBB59", 0, 0, 0, 0 }, at(l, 6, 7));
	}

	@Test
	public void spanRunsFromTheFirstColourToTheLastByThePlainHueDifference() throws Exception {
		// colorful4 on FFC000 and 5B9BD5, 10 nodes: Word's offsets for the second, 1088988 / -4531 / 1068, and for the
		// last, 9800891 / -40777 / 9608 (s82-2058aa156d-01; Word's arithmetic differs from HSL's by a few units)
		CTColors l = list(null, "<a:srgbClr val=\"FFC000\"/><a:srgbClr val=\"5B9BD5\"/>");
		Object[] second = at(l, 1, 10), last = at(l, 9, 10);
		assertEquals(1088988, (int) second[1], 30);
		assertEquals(-4531, (int) second[2], 2);
		assertEquals(1068, (int) second[3], 2);
		assertEquals(9800891, (int) last[1], 100);
		assertEquals(-40777, (int) last[2], 2);
		assertEquals(9608, (int) last[3], 2);
		assertEquals("FFC000", last[0]);
		// accent5 to accent6 runs down the hue, the long way not wrapped: 192.68 to 27.12 (s82-205308ea6a-03)
		Object[] down = at(list(null, "<a:srgbClr val=\"4BACC6\"/><a:srgbClr val=\"F79646\"/>"), 1, 2);
		assertEquals(-165.56, (int) down[1] / 60000.0, 0.01);
	}

	@Test
	public void cycleGoesToTheLastColourAtTheMiddleAndBack() throws Exception {
		// 11 sibling arrows on accent3 shade 90 % and tint 50 %: 0 to 5 out by 1/5.5, 6 as 5, back to 1 at 10 (Word's
		// cache: lumOff 5602 a step, s82-49ad01be10-01)
		CTColors l = list("cycle", "<a:srgbClr val=\"9BBB59\"><a:shade val=\"90000\"/></a:srgbClr>"
				+ "<a:srgbClr val=\"9BBB59\"><a:tint val=\"50000\"/></a:srgbClr>");
		assertEquals(5602, (int) at(l, 1, 11)[3], 2);
		assertEquals(28011, (int) at(l, 5, 11)[3], 5);
		assertArrayEquals(at(l, 5, 11), at(l, 6, 11));
		assertArrayEquals(at(l, 1, 11), at(l, 10, 11));
		assertEquals(0, (int) at(l, 0, 11)[3]);
	}

	// ---- z-order

	private static int counter;

	private static LayoutNode node(String name, LayoutNode parent, int zOrderOff, boolean hidden) {
		LayoutNode n = new LayoutNode(name, null, null, null, parent, counter++);
		n.shape = new LayoutDefinition.Shape("rect", 0, zOrderOff, hidden, false, false, null);
		if (parent != null) {
			parent.children.add(n);
		}
		return n;
	}

	private static SmartArtLayout.Shape drawn(LayoutNode n) {
		return new SmartArtLayout.Shape(n, n.name, "rect", 0, 0, 1, 1, 0, "", n.order);
	}

	private static List<String> order(List<SmartArtLayout.Shape> shapes) {
		List<String> out = new ArrayList<>();
		for (SmartArtLayout.Shape s : SmartArtDrawing.zOrder(shapes)) {
			out.add(s.layoutNode);
		}
		return out;
	}

	@Test
	public void connectorsAtMinus999GoBehindEverythingTheLastFirst() {
		// Hierarchy: root's box, then each child's connector (-999) and box, a grandchild's under it; Word's cache puts
		// every connector first, the last made first (hierarchy--hier5)
		LayoutNode root = node("root", null, 0, false);
		LayoutNode box = node("box", root, 0, false);
		LayoutNode kids = node("kids", root, 0, false);
		LayoutNode c1 = node("c1", kids, -999, false);
		LayoutNode b1 = node("b1", kids, 0, false);
		LayoutNode g1 = node("g1", b1, -999, false);
		LayoutNode gb1 = node("gb1", b1, 0, false);
		LayoutNode c2 = node("c2", kids, -999, false);
		LayoutNode b2 = node("b2", kids, 0, false);
		List<SmartArtLayout.Shape> shapes = new ArrayList<>();
		for (LayoutNode n : new LayoutNode[] { box, c1, b1, g1, gb1, c2, b2 }) {
			shapes.add(drawn(n));
		}
		assertEquals(java.util.Arrays.asList("c2", "g1", "c1", "box", "b1", "gb1", "b2"), order(shapes));
	}

	@Test
	public void aNegativeOffsetCountsTheNodesThatDrawNothingButNotHiddenOnes() {
		// Vertical Box List: each item's parentText in parentLin (beside a hidden margin), then negativeSpace and
		// childText (-2): each childText behind its own item's parentText, not the one before (vertical-box-list--hier5)
		LayoutNode root = node("linear", null, 0, false);
		List<SmartArtLayout.Shape> shapes = new ArrayList<>();
		for (int i = 1; i <= 2; i++) {
			LayoutNode lin = node("parentLin", root, 0, false);
			node("margin", lin, 0, true);
			LayoutNode p = node("p" + i, lin, 0, false);
			node("negativeSpace", root, 0, false);
			LayoutNode c = node("c" + i, root, -2, false);
			node("space", root, 0, false);
			shapes.add(drawn(p));
			shapes.add(drawn(c));
		}
		assertEquals(java.util.Arrays.asList("c1", "p1", "c2", "p2"), order(shapes));
	}

	@Test
	public void aPositiveOffsetRaisesANodeAmongItsSiblingsOnly() {
		// Picture Accent List: an item's image (+4), child (+2) and parent drawn parent, child, image, each item above
		// the last (picture-accent-list--hier5)
		LayoutNode root = node("root", null, 0, false);
		List<SmartArtLayout.Shape> shapes = new ArrayList<>();
		for (int i = 1; i <= 2; i++) {
			LayoutNode item = node("item", root, 0, false);
			shapes.add(drawn(node("image" + i, item, 4, false)));
			shapes.add(drawn(node("child" + i, item, 2, false)));
			shapes.add(drawn(node("parent" + i, item, 0, false)));
		}
		assertEquals(java.util.Arrays.asList("parent1", "child1", "image1", "parent2", "child2", "image2"), order(shapes));
	}

	// ---- the text box's turn

	private static double textTurn(double rot) {
		LayoutNode n = node("shape", null, 0, false);
		return SmartArtLayout.textBox(new SmartArtLayout.Shape(n, "shape", "rect", 0, 0, 100, 50, rot, "text", 0))[4];
	}

	@Test
	public void uprightTextIsTurnedBackOnAQuarterTurnedShape() {
		// Word's txXfrm rot: -90 at 90 (Vertical Block List), -180 at 180 (Inverted Pyramid), 90 at 270 (Horizontal
		// Bullet List 6); none unturned
		assertEquals(-90, textTurn(90), 1e-9);
		assertEquals(-180, textTurn(180), 1e-9);
		assertEquals(90, textTurn(270), 1e-9);
		assertEquals(0, textTurn(0), 1e-9);
	}

	@Test
	public void aCarriersTextBoxTakesItsTurnRelativeToTheShape() {
		// Descending Block List: a carrier at -90 under grav, in an unturned shape: Word's txXfrm rot 270
		assertEquals(270, SmartArtLayout.turnedBy(new double[] { 0, 0, 10, 10, 0 }, -90)[4], 1e-9);
		assertEquals(0, SmartArtLayout.turnedBy(new double[] { 0, 0, 10, 10, 0 }, 360)[4], 1e-9);
	}

	@Test
	public void aHandSetLineIsMergedOverTheStylesAttributeByAttribute() throws Exception {
		// Name and Title Organization Chart: a transition's ln noFill over the theme's line keeps its width and dash
		org.docx4j.dml.CTLineProperties theme = new org.docx4j.dml.CTLineProperties();
		theme.setW(12700);
		theme.setSolidFill(new org.docx4j.dml.CTSolidColorFillProperties());
		theme.setPrstDash(new org.docx4j.dml.CTPresetLineDashProperties());
		theme.setMiter(new org.docx4j.dml.CTLineJoinMiterProperties());
		org.docx4j.dml.CTLineProperties edit = new org.docx4j.dml.CTLineProperties();
		edit.setNoFill(new org.docx4j.dml.CTNoFillProperties());
		org.docx4j.dml.CTLineProperties ln = SmartArtDrawing.mergeLine(theme, edit);
		assertEquals(Integer.valueOf(12700), ln.getW());
		assertEquals(null, ln.getSolidFill());
		org.junit.Assert.assertNotNull(ln.getNoFill());
		org.junit.Assert.assertNotNull(ln.getPrstDash());
		org.junit.Assert.assertNotNull(ln.getMiter());
	}

	// ---- the fixture against Word's cache

	@Test
	public void theFixturesShapesArePaintedAsWordsCacheIs() throws Exception {
		Map<String, String> deck = new HashMap<>();
		try (InputStream in = SmartArtDrawingTest.class.getResourceAsStream("/smartart/basic-block-list--hier5.pptx");
				ZipInputStream z = new ZipInputStream(in)) {
			for (ZipEntry e; (e = z.getNextEntry()) != null;) {
				ByteArrayOutputStream b = new ByteArrayOutputStream();
				z.transferTo(b);
				deck.put(e.getName(), new String(b.toByteArray(), StandardCharsets.UTF_8));
			}
		}
		org.docx4j.dml.Theme theme = (org.docx4j.dml.Theme) SmartArtLayoutSpikeTest.unmarshal(deck.get("ppt/theme/theme1.xml"));
		org.docx4j.model.color.ThemeColors tc = org.docx4j.model.color.ThemeColors.of(theme);
		SmartArtLayout.Result r = SmartArtLayout.layout((CTDataModel) SmartArtLayoutSpikeTest.unmarshal(deck.get("ppt/diagrams/data1.xml")),
				(CTDiagramDefinition) SmartArtLayoutSpikeTest.unmarshal(deck.get("ppt/diagrams/layout1.xml")), 8255000 / 12700.0,
				5080000 / 12700.0, org.docx4j.chart.render.api.DiagramTextMeasures.of(org.docx4j.model.chart.ChartFonts.of(theme, null), tc));
		CTDrawing ours = SmartArtDrawing.of(r, new SmartArtDrawing.Styles(
				(org.docx4j.dml.diagram.CTStyleDefinition) SmartArtLayoutSpikeTest.unmarshal(deck.get("ppt/diagrams/quickStyle1.xml")),
				(org.docx4j.dml.diagram.CTColorTransform) SmartArtLayoutSpikeTest.unmarshal(deck.get("ppt/diagrams/colors1.xml")), tc));
		CTDrawing word = (CTDrawing) SmartArtLayoutSpikeTest.unmarshal(deck.get("ppt/diagrams/drawing1.xml"));
		List<Object> o = ours.getSpTree().getSpOrGrpSp(), w = word.getSpTree().getSpOrGrpSp();
		assertEquals(w.size(), o.size());
		for (int i = 0; i < w.size(); i++) {
			CTShape a = (CTShape) XmlUtils.unwrap(w.get(i)), b = (CTShape) XmlUtils.unwrap(o.get(i));
			assertEquals("modelId " + i, a.getModelId(), b.getModelId());
			assertArrayEquals("painting " + i, SmartArtLayoutSpikeTest.paintParts(SmartArtLayoutSpikeTest.spXml(a)),
					SmartArtLayoutSpikeTest.paintParts(SmartArtLayoutSpikeTest.spXml(b)));
		}
	}
}
