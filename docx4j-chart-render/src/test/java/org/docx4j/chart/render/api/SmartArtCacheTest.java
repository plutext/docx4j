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
package org.docx4j.chart.render.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.docx4j.XmlUtils;
import org.docx4j.dml.CTRegularTextRun;
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.Theme;
import org.docx4j.dml.diagram.CTColorTransform;
import org.docx4j.dml.diagram.CTCxn;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.dml.diagram.CTPt;
import org.docx4j.dml.diagram.CTStyleDefinition;
import org.docx4j.dml.diagram.STCxnType;
import org.docx4j.dml.diagram.STPtType;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.dml.diagram2008.CTShape;
import org.docx4j.model.color.ThemeColors;
import org.docx4j.model.diagram.DiagramCache;
import org.docx4j.model.diagram.DiagramRef;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.ThemePart;
import org.docx4j.openpackaging.parts.DrawingML.DiagramColorsPart;
import org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart;
import org.docx4j.openpackaging.parts.DrawingML.DiagramLayoutPart;
import org.docx4j.openpackaging.parts.DrawingML.DiagramStylePart;
import org.junit.Test;

/**
 * CR-082 phase 5: the presentation model and drawing cache docx4j writes for SmartArt it made
 * ({@link DiagramCache#write}, {@link SmartArt#writeCache}), on ooxml's Basic Block List (the
 * fixture of {@link CachelessSmartArtTest}), its data taken down to what docx4j makes; the oracle is
 * the deck's own presentation points and Word's (PowerPoint's) cache.
 */
public class SmartArtCacheTest {

	private static final String DGM = "http://schemas.openxmlformats.org/drawingml/2006/diagram";
	private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";
	private static final long CX = 8255000, CY = 5080000;

	private static Map<String, String> deck() throws Exception {
		Map<String, String> out = new HashMap<>();
		try (InputStream in = SmartArtCacheTest.class.getResourceAsStream("/smartart/basic-block-list--hier5.pptx");
				ZipInputStream z = new ZipInputStream(in)) {
			for (ZipEntry e; (e = z.getNextEntry()) != null;) {
				if (e.getName().endsWith(".xml")) {
					ByteArrayOutputStream b = new ByteArrayOutputStream();
					z.transferTo(b);
					out.put(e.getName(), new String(b.toByteArray(), StandardCharsets.UTF_8));
				}
			}
		}
		return out;
	}

	private static Object xml(String s) throws Exception {
		return XmlUtils.unwrap(XmlUtils.unmarshalString(s));
	}

	/** A docx holding the deck's diagram with no cache, its data as given; the host and the inline. */
	private static Object[] docx(Map<String, String> deck, CTDataModel model, String layoutId) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		Part main = pkg.getMainDocumentPart();
		ThemePart theme = new ThemePart(new PartName("/word/theme/theme1.xml"));
		theme.setJaxbElement((Theme) xml(deck.get("ppt/theme/theme1.xml")));
		main.addTargetPart(theme);
		DiagramDataPart data = new DiagramDataPart(new PartName("/word/diagrams/data1.xml"));
		data.setJaxbElement(model);
		DiagramLayoutPart layout = new DiagramLayoutPart(new PartName("/word/diagrams/layout1.xml"));
		CTDiagramDefinition def = (CTDiagramDefinition) xml(deck.get("ppt/diagrams/layout1.xml"));
		if (layoutId != null) def.setUniqueId(layoutId);
		layout.setJaxbElement(def);
		DiagramStylePart style = new DiagramStylePart(new PartName("/word/diagrams/quickStyle1.xml"));
		style.setJaxbElement((CTStyleDefinition) xml(deck.get("ppt/diagrams/quickStyle1.xml")));
		DiagramColorsPart colours = new DiagramColorsPart(new PartName("/word/diagrams/colors1.xml"));
		colours.setJaxbElement((CTColorTransform) xml(deck.get("ppt/diagrams/colors1.xml")));
		String inline = "<wp:inline xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\">"
				+ "<wp:extent cx=\"" + CX + "\" cy=\"" + CY + "\"/><wp:docPr id=\"1\" name=\"Diagram 1\"/>"
				+ "<a:graphic xmlns:a=\"" + A + "\"><a:graphicData uri=\"" + DGM + "\">"
				+ "<dgm:relIds xmlns:dgm=\"" + DGM + "\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
				+ " r:dm=\"" + main.addTargetPart(data).getId() + "\" r:lo=\"" + main.addTargetPart(layout).getId() + "\" r:qs=\""
				+ main.addTargetPart(style).getId() + "\" r:cs=\"" + main.addTargetPart(colours).getId() + "\"/>"
				+ "</a:graphicData></a:graphic></wp:inline>";
		return new Object[] { main, XmlUtils.unmarshalString(inline) };
	}

	/** The deck's data model as Word saved it, its cache's relationship taken out */
	private static CTDataModel wordsData(Map<String, String> deck) throws Exception {
		CTDataModel m = (CTDataModel) xml(deck.get("ppt/diagrams/data1.xml"));
		m.setExtLst(null);
		return m;
	}

	/** The deck's data model as docx4j makes it: no presentation points or connections, no transitions */
	private static CTDataModel docx4jsData(Map<String, String> deck) throws Exception {
		CTDataModel m = wordsData(deck);
		m.getPtLst().getPt().removeIf(p -> p.getType() == STPtType.PRES || p.getType() == STPtType.PAR_TRANS || p.getType() == STPtType.SIB_TRANS);
		m.getCxnLst().getCxn().removeIf(c -> c.getType() == STCxnType.PRES_OF || c.getType() == STCxnType.PRES_PAR_OF);
		for (CTCxn c : m.getCxnLst().getCxn()) {
			c.setParTransId(null);
			c.setSibTransId(null);
		}
		return m;
	}

	private static List<String> presentation(CTDataModel m) {
		List<String> out = new ArrayList<>();
		for (CTPt p : m.getPtLst().getPt()) {
			if (p.getType() == STPtType.PRES) {
				out.add(p.getPrSet().getPresName() + " " + p.getPrSet().getPresStyleLbl() + "/" + p.getPrSet().getPresStyleIdx() + "/"
						+ p.getPrSet().getPresStyleCnt());
			}
		}
		java.util.Collections.sort(out);
		return out;
	}

	/** Every id the data model's connections and presentation points name is one of its points' */
	private static void resolves(CTDataModel m) {
		Set<String> ids = new HashSet<>();
		for (CTPt p : m.getPtLst().getPt()) assertTrue("unique " + p.getModelId(), ids.add(p.getModelId()));
		for (CTPt p : m.getPtLst().getPt()) {
			if (p.getType() == STPtType.PRES) assertTrue(ids.contains(p.getPrSet().getPresAssocID()));
		}
		for (CTCxn c : m.getCxnLst().getCxn()) {
			assertTrue(ids.contains(c.getSrcId()) && ids.contains(c.getDestId()));
			if (c.getType() == STCxnType.PAR_OF) assertTrue(ids.contains(c.getParTransId()) && ids.contains(c.getSibTransId()));
		}
	}

	private static String text(CTShape s) {
		StringBuilder sb = new StringBuilder();
		if (s.getTxBody() != null) {
			for (CTTextParagraph p : s.getTxBody().getP()) {
				for (Object r : p.getEGTextRun()) {
					if (XmlUtils.unwrap(r) instanceof CTRegularTextRun) sb.append(((CTRegularTextRun) XmlUtils.unwrap(r)).getT());
				}
			}
		}
		return sb.toString();
	}

	@Test
	public void docx4jsDiagramIsGivenWordsPresentationModelAndACacheAsWords() throws Exception {
		Map<String, String> deck = deck();
		CTDataModel data = docx4jsData(deck);
		Object[] d = docx(deck, data, null);
		assertNull(DiagramCache.write((Part) d[0], d[1], false, false));

		DiagramRef ref = DiagramRef.of((Part) d[0], d[1]);
		assertNull("its cache is found", ref.getMissing());
		CTDrawing cache = ref.getDrawing();
		assertNotNull(cache);
		// the presentation points as Word's save has them: names, labels, indices and counts
		assertEquals(presentation(wordsData(deck)), presentation(ref.getDataPart().getJaxbElement()));
		// transitions: one parTrans and one sibTrans a parent connection, named by it
		Set<String> ids = new HashSet<>();
		int transitions = 0;
		for (CTPt p : data.getPtLst().getPt()) {
			ids.add(p.getModelId());
			if (p.getType() == STPtType.PAR_TRANS || p.getType() == STPtType.SIB_TRANS) transitions++;
		}
		int parents = 0;
		for (CTCxn c : data.getCxnLst().getCxn()) {
			if (c.getType() == STCxnType.PAR_OF) {
				parents++;
				assertTrue(ids.contains(c.getParTransId()) && ids.contains(c.getSibTransId()));
			}
		}
		assertEquals(2 * parents, transitions);
		resolves(data);
		// each shape a presentation point's, and the cache fresh (D4)
		assertNull(StaleCache.check(data, cache));
		Set<String> pres = new HashSet<>();
		for (CTPt p : data.getPtLst().getPt()) {
			if (p.getType() == STPtType.PRES) pres.add(p.getModelId());
		}
		CTDrawing word = (CTDrawing) xml(deck.get("ppt/diagrams/drawing1.xml"));
		Map<String, CTShape> wordByText = new HashMap<>();
		for (Object o : word.getSpTree().getSpOrGrpSp()) {
			CTShape s = (CTShape) XmlUtils.unwrap(o);
			wordByText.put(text(s), s);
		}
		assertEquals(word.getSpTree().getSpOrGrpSp().size(), cache.getSpTree().getSpOrGrpSp().size());
		for (Object o : cache.getSpTree().getSpOrGrpSp()) {
			CTShape s = (CTShape) XmlUtils.unwrap(o);
			assertTrue(pres.contains(s.getModelId()));
			assertEquals(0, s.getNvSpPr().getCNvPr().getId());
			CTShape w = wordByText.get(text(s));
			assertNotNull("Word has a shape with the text " + text(s), w);
			assertEquals(w.getSpPr().getXfrm().getOff().getX(), s.getSpPr().getXfrm().getOff().getX(), 12700);
			assertEquals(w.getSpPr().getXfrm().getOff().getY(), s.getSpPr().getXfrm().getOff().getY(), 12700);
			assertEquals(w.getSpPr().getXfrm().getExt().getCx(), s.getSpPr().getXfrm().getExt().getCx(), 12700);
			assertEquals(w.getSpPr().getXfrm().getExt().getCy(), s.getSpPr().getXfrm().getExt().getCy(), 12700);
		}
		// drawn from its cache now, as any cached diagram is
		assertNotNull(SmartArt.draw(ref, ThemeColors.of((Theme) xml(deck.get("ppt/theme/theme1.xml"))), "test"));
		// and not written twice
		assertEquals("it has a drawing cache already", DiagramCache.write((Part) d[0], d[1], false, false));
	}

	@Test
	public void presentationPointsAreReplacedOnlyOnRequest() throws Exception {
		Map<String, String> deck = deck();
		Object[] d = docx(deck, wordsData(deck), null);
		assertEquals("its data model has presentation points already", DiagramCache.write((Part) d[0], d[1], false, false));
		assertNull(DiagramRef.of((Part) d[0], d[1]).getDrawing());
		assertNull(DiagramCache.write((Part) d[0], d[1], false, true));
		CTDataModel replaced = DiagramRef.of((Part) d[0], d[1]).getDataPart().getJaxbElement();
		assertEquals(presentation(wordsData(deck)), presentation(replaced));
		resolves(replaced);
		int pres = 0;
		for (CTPt p : replaced.getPtLst().getPt()) if (p.getType() == STPtType.PRES) pres++;
		assertEquals(presentation(wordsData(deck)).size(), pres);
	}

	@Test
	public void anUnlistedLayoutIsWrittenOnlyOnRequest() throws Exception {
		Map<String, String> deck = deck();
		String unlisted = "urn:example.com/not/a/listed/layout";
		Object[] d = docx(deck, docx4jsData(deck), unlisted);
		assertEquals("its layout (" + unlisted + ") isn't one the engine reproduces", DiagramCache.write((Part) d[0], d[1], false, false));
		assertEquals(DiagramRef.NO_CACHE, DiagramRef.of((Part) d[0], d[1]).getMissing());
		assertNull(DiagramCache.write((Part) d[0], d[1], true, false));
		assertNull(DiagramRef.of((Part) d[0], d[1]).getMissing());
	}
}
