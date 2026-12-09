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
import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.XmlUtils;
import org.docx4j.dml.diagram.CTCxn;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.dml.diagram.CTPt;
import org.docx4j.dml.diagram.STCxnType;
import org.docx4j.dml.diagram.STPtType;
import org.junit.Test;

/**
 * CR-082 phase 5: the presentation model {@link SmartArtCache} writes, against Word's save of docx4j's
 * own Hier2Level (phase 0's sa50, AddGloxToDocx over the CC-BY glox, Word 365 2026-11-15); Word's
 * naming of a layout definition; a connection whose transitions are absent.
 */
public class SmartArtCacheModelTest {

	private static final String DGM = "http://schemas.openxmlformats.org/drawingml/2006/diagram";

	/**
	 * Word's presentation points for sa50, in order: presName, presAssocID (the doc, a node by its place,
	 * or a parent transition by its child's place), label/index/count.
	 */
	private static final List<String> WORDS_SA50 = Arrays.asList(
			"hierChild1 doc -/-/0", "hierRoot1 n0 -/-/0", "rootComposite1 n0 -/-/0", "rootText1 n0 node0/0/1",
			"rootConnector1 n0 node1/0/0", "hierChild2 n0 -/-/0", "Name31 parTrans(n1) parChTrans1D2/0/2", "hierRoot2 n1 -/-/0",
			"rootText n1 node2/0/2", "Name31 parTrans(n2) parChTrans1D2/1/2", "hierRoot2 n2 -/-/0", "rootText n2 node2/1/2");

	/** Word's presOf and presParOf connections for sa50 (Word's set, in the order written): type src dest srcOrd destOrd */
	private static final List<String> WORDS_SA50_CXNS = Arrays.asList(
			"presOf doc p0 0 0", "presOf n0 p3 0 0", "presOf n0 p4 1 0", "presOf parTrans(n1) p6 0 0", "presOf n1 p8 0 0",
			"presOf parTrans(n2) p9 0 0", "presOf n2 p11 0 0",
			"presParOf p0 p1 0 0", "presParOf p1 p2 0 0", "presParOf p1 p5 1 0", "presParOf p2 p3 0 0", "presParOf p2 p4 1 0",
			"presParOf p5 p6 0 0", "presParOf p5 p7 1 0", "presParOf p5 p9 2 0", "presParOf p5 p10 3 0", "presParOf p7 p8 0 0",
			"presParOf p10 p11 0 0");

	@Test
	public void hier2LevelsPresentationModelIsWords() throws Exception {
		File glox = new File("../docx4j-samples-glox4j/sample-docs/Hier2Level.glox");
		assumeTrue("docx4j-samples-glox4j's Hier2Level.glox not found", glox.isFile());
		org.glox4j.openpackaging.packages.GloxPackage g = org.glox4j.openpackaging.packages.GloxPackage.load(glox);
		CTDiagramDefinition def = g.getDiagramLayoutPart().getJaxbElement();
		CTDataModel data = XmlUtils.deepCopy(def.getSampData().getDataModel());
		SmartArtCache.Written w = SmartArtCache.write(data, def, 432, 252, null, null, false);
		assertNull(w.declined);
		assertNotNull(w.drawing);

		Map<String, String> name = new HashMap<>();
		int n = 0;
		for (CTPt p : data.getPtLst().getPt()) {
			if (p.getType() == STPtType.DOC) name.put(p.getModelId(), "doc");
			else if (p.getType() == STPtType.NODE || p.getType() == null) name.put(p.getModelId(), "n" + n++);
		}
		for (CTCxn c : data.getCxnLst().getCxn()) {
			if (c.getType() == STCxnType.PAR_OF) name.put(c.getParTransId(), "parTrans(" + name.get(c.getDestId()) + ")");
		}
		List<String> pres = new ArrayList<>();
		int k = 0;
		for (CTPt p : data.getPtLst().getPt()) {
			if (p.getType() != STPtType.PRES) continue;
			name.put(p.getModelId(), "p" + k++);
			org.docx4j.dml.diagram.CTElemPropSet ps = p.getPrSet();
			pres.add(ps.getPresName() + " " + name.get(ps.getPresAssocID()) + " " + (ps.getPresStyleLbl() == null ? "-" : ps.getPresStyleLbl())
					+ "/" + (ps.getPresStyleIdx() == null ? "-" : ps.getPresStyleIdx()) + "/" + ps.getPresStyleCnt());
		}
		assertEquals(WORDS_SA50, pres);
		List<String> cxns = new ArrayList<>();
		for (CTCxn c : data.getCxnLst().getCxn()) {
			if (c.getType() == STCxnType.PRES_OF || c.getType() == STCxnType.PRES_PAR_OF) {
				cxns.add(c.getType().value() + " " + name.get(c.getSrcId()) + " " + name.get(c.getDestId()) + " " + c.getSrcOrd() + " " + c.getDestOrd());
			}
		}
		assertEquals(WORDS_SA50_CXNS, cxns);
		// the five shapes Word cached, each with a presentation point's id
		assertEquals(5, w.drawing.getSpTree().getSpOrGrpSp().size());
	}

	@Test
	public void layingOutLeavesTheDefinitionAsItWas() throws Exception {
		File glox = new File("../docx4j-samples-glox4j/sample-docs/Hier2Level.glox");
		assumeTrue("docx4j-samples-glox4j's Hier2Level.glox not found", glox.isFile());
		CTDiagramDefinition def = org.glox4j.openpackaging.packages.GloxPackage.load(glox).getDiagramLayoutPart().getJaxbElement();
		String before = XmlUtils.marshaltoString(def);
		CTDataModel data = XmlUtils.deepCopy(def.getSampData().getDataModel());
		SmartArtLayout.layout(data, def, 432, 252);
		// JAXB's list getters (axis, hideLastTrans, ...) make an empty list of an absent attribute, written as attr=""
		assertEquals(before, XmlUtils.marshaltoString(def));
		SmartArtCache.Written w = SmartArtCache.write(data, def, 432, 252, null, null, false);
		assertEquals(before, XmlUtils.marshaltoString(def));
		// the named copy holds no empty attribute the definition doesn't (the glox's own presId="")
		String named = XmlUtils.marshaltoString(w.layout);
		assertEquals(before.split("=\"\"", -1).length, named.split("=\"\"", -1).length);
	}

	@Test
	public void unnamedElementsAreNamedAsWordNamesThem() throws Exception {
		CTDiagramDefinition def = (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<dgm:layoutDef xmlns:dgm=\"" + DGM + "\"><dgm:layoutNode>"
						+ "<dgm:choose><dgm:if func=\"var\" arg=\"dir\" op=\"equ\" val=\"norm\"><dgm:alg type=\"lin\"/></dgm:if></dgm:choose>"
						+ "<dgm:forEach axis=\"ch\" ptType=\"node\"><dgm:layoutNode name=\"kept\"/><dgm:layoutNode/></dgm:forEach>"
						+ "<dgm:forEach name=\"named\" axis=\"ch\"/>"
						+ "</dgm:layoutNode></dgm:layoutDef>"));
		CTDiagramDefinition named = SmartArtCache.namedAsWord(def);
		assertEquals("", def.getLayoutNode().getName());
		org.docx4j.dml.diagram.CTLayoutNode root = named.getLayoutNode();
		assertEquals("Name0", root.getName());
		org.docx4j.dml.diagram.CTChoose choose = (org.docx4j.dml.diagram.CTChoose) root.getAlgOrShapeOrPresOf().get(0);
		assertEquals("Name1", choose.getName());
		assertEquals("Name2", choose.getIf().get(0).getName());
		// Word gives a choose with no else an empty one, which takes the next number
		assertEquals("Name3", choose.getElse().getName());
		org.docx4j.dml.diagram.CTForEach each = (org.docx4j.dml.diagram.CTForEach) root.getAlgOrShapeOrPresOf().get(1);
		assertEquals("Name4", each.getName());
		assertEquals("kept", ((org.docx4j.dml.diagram.CTLayoutNode) each.getAlgOrShapeOrPresOf().get(0)).getName());
		assertEquals("Name5", ((org.docx4j.dml.diagram.CTLayoutNode) each.getAlgOrShapeOrPresOf().get(1)).getName());
		assertEquals("named", ((org.docx4j.dml.diagram.CTForEach) root.getAlgOrShapeOrPresOf().get(2)).getName());
	}

	@Test
	public void aPointWithNoParentIsDeclinedAndTheDataLeftAsItWas() throws Exception {
		CTDataModel data = (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:dataModel xmlns:dgm=\"" + DGM + "\"><dgm:ptLst>"
				+ "<dgm:pt modelId=\"0\" type=\"doc\"/><dgm:pt modelId=\"1\"/><dgm:pt modelId=\"2\"/></dgm:ptLst><dgm:cxnLst>"
				+ "<dgm:cxn modelId=\"3\" srcId=\"0\" destId=\"1\" srcOrd=\"0\" destOrd=\"0\"/></dgm:cxnLst></dgm:dataModel>"));
		CTDiagramDefinition def = (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<dgm:layoutDef xmlns:dgm=\"" + DGM + "\" uniqueId=\"x\"><dgm:layoutNode name=\"root\"/></dgm:layoutDef>"));
		SmartArtCache.Written w = SmartArtCache.write(data, def, 100, 100, null, null, false);
		assertEquals("its point 2 has no parent connection", w.declined);
		assertEquals(3, data.getPtLst().getPt().size());
		assertEquals(1, data.getCxnLst().getCxn().size());
	}

	/**
	 * A node presenting a transition that has text of its own (Text Card's numberText, its sibTrans "01") holds that
	 * transition among its points, so that its text is fitted and drawn
	 */
	@Test
	public void aTransitionsTextIsAPointOfTheNodePresentingIt() throws Exception {
		CTDiagramDefinition def = (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<dgm:layoutDef xmlns:dgm=\"" + DGM + "\" uniqueId=\"x\"><dgm:layoutNode name=\"root\"><dgm:alg type=\"lin\"/>"
						+ "<dgm:shape/><dgm:presOf/><dgm:constrLst><dgm:constr type=\"w\" for=\"ch\" forName=\"n\" refType=\"w\" fact=\"0.3\"/>"
						+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"n\" refType=\"h\"/><dgm:constr type=\"w\" for=\"ch\" forName=\"num\" refType=\"w\" fact=\"0.1\"/>"
						+ "<dgm:constr type=\"h\" for=\"ch\" forName=\"num\" refType=\"h\"/></dgm:constrLst><dgm:forEach axis=\"ch\" ptType=\"node\">"
						+ "<dgm:layoutNode name=\"n\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/></dgm:layoutNode>"
						+ "<dgm:forEach axis=\"followSib\" ptType=\"sibTrans\" cnt=\"1\"><dgm:layoutNode name=\"num\"><dgm:alg type=\"tx\"/>"
						+ "<dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\" ptType=\"sibTrans\"/></dgm:layoutNode></dgm:forEach>"
						+ "</dgm:forEach></dgm:layoutNode></dgm:layoutDef>"));
		String A = "http://schemas.openxmlformats.org/drawingml/2006/main";
		String t = "<dgm:t><a:bodyPr xmlns:a=\"" + A + "\"/><a:p xmlns:a=\"" + A + "\"><a:r><a:t>%s</a:t></a:r></a:p></dgm:t>";
		CTDataModel data = (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:dataModel xmlns:dgm=\"" + DGM + "\"><dgm:ptLst>"
				+ "<dgm:pt modelId=\"0\" type=\"doc\"/><dgm:pt modelId=\"1\">" + String.format(t, "One") + "</dgm:pt>"
				+ "<dgm:pt modelId=\"2\">" + String.format(t, "Two") + "</dgm:pt>"
				+ "<dgm:pt modelId=\"p1\" type=\"parTrans\" cxnId=\"c1\"/><dgm:pt modelId=\"s1\" type=\"sibTrans\" cxnId=\"c1\">"
				+ String.format(t, "01") + "</dgm:pt><dgm:pt modelId=\"p2\" type=\"parTrans\" cxnId=\"c2\"/>"
				+ "<dgm:pt modelId=\"s2\" type=\"sibTrans\" cxnId=\"c2\"/></dgm:ptLst><dgm:cxnLst>"
				+ "<dgm:cxn modelId=\"c1\" srcId=\"0\" destId=\"1\" srcOrd=\"0\" destOrd=\"0\" parTransId=\"p1\" sibTransId=\"s1\"/>"
				+ "<dgm:cxn modelId=\"c2\" srcId=\"0\" destId=\"2\" srcOrd=\"1\" destOrd=\"0\" parTransId=\"p2\" sibTransId=\"s2\"/>"
				+ "</dgm:cxnLst></dgm:dataModel>"));
		SmartArtLayout.Result r = SmartArtLayout.layout(data, def, 400, 100);
		assertNull(r.declined);
		SmartArtLayout.Shape number = null;
		for (SmartArtLayout.Shape s : r.shapes) {
			if ("num".equals(s.layoutNode) && "01".equals(s.text)) number = s;
		}
		assertNotNull("the number's shape: " + r.shapes, number);
		assertEquals(1, number.points.size());
		assertEquals(DataModel.PointType.SIB_TRANS, number.points.get(0).type);
		// a transition with no text adds nothing (the second's)
		for (SmartArtLayout.Shape s : r.shapes) {
			if ("num".equals(s.layoutNode) && s != number) assertEquals(0, s.points.size());
		}
	}

	/**
	 * A node given a secFontSz and no primFontSz (Radial List's childNode: secFontSz 65 from its root, its own
	 * secFontSz rule down to 5) is sized by secFontSz, so its text is fitted by that rule; one given a primFontSz is
	 * sized by it, as before
	 */
	@Test
	public void aNodeGivenOnlyASecFontSzIsSizedByIt() throws Exception {
		CTDiagramDefinition def = (CTDiagramDefinition) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<dgm:layoutDef xmlns:dgm=\"" + DGM + "\" uniqueId=\"x\"><dgm:layoutNode name=\"root\"><dgm:alg type=\"lin\"/>"
						+ "<dgm:shape/><dgm:presOf/><dgm:constrLst><dgm:constr type=\"w\" for=\"ch\" refType=\"w\" fact=\"0.4\"/>"
						+ "<dgm:constr type=\"h\" for=\"ch\" refType=\"h\"/>"
						+ "<dgm:constr type=\"secFontSz\" for=\"ch\" forName=\"c\" op=\"equ\" val=\"65\"/>"
						+ "<dgm:constr type=\"primFontSz\" for=\"ch\" forName=\"p\" op=\"equ\" val=\"65\"/></dgm:constrLst>"
						+ "<dgm:forEach axis=\"ch\" ptType=\"node\">"
						+ "<dgm:layoutNode name=\"p\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"self\"/>"
						+ "<dgm:ruleLst><dgm:rule type=\"primFontSz\" val=\"5\"/></dgm:ruleLst></dgm:layoutNode>"
						+ "<dgm:layoutNode name=\"c\"><dgm:alg type=\"tx\"/><dgm:shape type=\"rect\"/><dgm:presOf axis=\"des\" ptType=\"node\"/>"
						+ "<dgm:ruleLst><dgm:rule type=\"secFontSz\" val=\"5\"/></dgm:ruleLst></dgm:layoutNode>"
						+ "</dgm:forEach></dgm:layoutNode></dgm:layoutDef>"));
		CTDataModel data = (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:dataModel xmlns:dgm=\"" + DGM + "\"><dgm:ptLst>"
				+ "<dgm:pt modelId=\"0\" type=\"doc\"/><dgm:pt modelId=\"1\"/></dgm:ptLst><dgm:cxnLst>"
				+ "<dgm:cxn modelId=\"c1\" srcId=\"0\" destId=\"1\" srcOrd=\"0\" destOrd=\"0\"/></dgm:cxnLst></dgm:dataModel>"));
		SmartArtLayout.Result r = SmartArtLayout.layout(data, def, 400, 100);
		assertNull(r.declined);
		Map<String, String> variable = new HashMap<>();
		for (LayoutNode n : r.root.flatten()) {
			if (n.name.equals("p") || n.name.equals("c")) variable.put(n.name, LayoutFont.sizingVariable(n));
		}
		assertEquals("primFontSz", variable.get("p"));
		assertEquals("secFontSz", variable.get("c"));
		LayoutNode c = null;
		for (LayoutNode n : r.root.flatten()) if (n.name.equals("c")) c = n;
		TextFit.Bounds b = TextFit.bounds(c);
		assertEquals(65, b.start);
		assertEquals(5, b.floor);
	}

	@Test
	public void anAbsentTransitionIdIsNotTheDocsOwn() throws Exception {
		// a parOf connection without parTransId reads its default, "0": here the doc's own modelId
		CTDataModel data = (CTDataModel) XmlUtils.unwrap(XmlUtils.unmarshalString("<dgm:dataModel xmlns:dgm=\"" + DGM + "\"><dgm:ptLst>"
				+ "<dgm:pt modelId=\"0\" type=\"doc\"/><dgm:pt modelId=\"1\"/><dgm:pt modelId=\"2\"/></dgm:ptLst><dgm:cxnLst>"
				+ "<dgm:cxn modelId=\"3\" srcId=\"0\" destId=\"1\" srcOrd=\"0\" destOrd=\"0\"/>"
				+ "<dgm:cxn modelId=\"4\" srcId=\"0\" destId=\"2\" srcOrd=\"1\" destOrd=\"0\"/></dgm:cxnLst></dgm:dataModel>"));
		assertEquals("0", data.getCxnLst().getCxn().get(0).getParTransId());
		DataModel model = DataModel.of(data);
		assertEquals(DataModel.PointType.DOC, model.byId.get("0").type);
		assertEquals(6, model.doc.children.size());
		assertEquals(DataModel.PointType.PAR_TRANS, model.doc.children.get(0).type);
		assertEquals("1#parTrans", model.doc.children.get(0).id);
	}
}
