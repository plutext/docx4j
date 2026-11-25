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

import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.chart.render.smartart.layout.AllowedLayouts;
import org.docx4j.dml.diagram.CTCxn;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.STCxnType;
import org.docx4j.dml.diagram.STPtType;
import org.docx4j.dml.wordprocessingDrawing.Inline;
import org.docx4j.finders.ClassFinder;
import org.docx4j.model.diagram.DiagramCache;
import org.docx4j.model.diagram.DiagramRef;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.junit.Test;

/**
 * CR-082 phase 5's Word round, cr082-phase5: for each layout on the allow-list, the gallery's diagram
 * (one docx a layout, its hier5 instance where it has one) made as docx4j makes SmartArt (its data
 * model's presentation points, presentation connections and transitions taken away, its drawing
 * cache too): {@code <stem>-bare.docx} as it is, and {@code <stem>-own.docx} given its presentation
 * model and cache by {@link DiagramCache#write}. Word lays both out at open; its save of the bare one
 * is its own presentation model for docx4j's data, its save of the own one shows that ours changes
 * nothing, and its caches are the oracle for ours.
 *
 * <p>Run with {@code -Dsmartart.phase5.gallery=<the gallery's docx folder>
 * -Dsmartart.phase5.out=<an empty folder>}; writes {@code probes.tsv} there. The gallery stays on
 * the share (phase 0 §2).</p>
 */
public class SmartArtCacheProbes {

	@Test
	public void build() throws Exception {
		String gallery = System.getProperty("smartart.phase5.gallery");
		String out = System.getProperty("smartart.phase5.out");
		assumeTrue("set -Dsmartart.phase5.gallery and -Dsmartart.phase5.out to build the round", gallery != null && out != null);
		File[] files = new File(gallery).listFiles((d, n) -> n.endsWith(".docx"));
		Arrays.sort(files, (a, b) -> {
			// a layout's hier5 instance first
			boolean ha = a.getName().contains("--hier5"), hb = b.getName().contains("--hier5");
			return ha != hb ? (ha ? -1 : 1) : a.getName().compareTo(b.getName());
		});
		Set<String> seen = new HashSet<>();
		new File(out).mkdirs();
		try (PrintWriter report = new PrintWriter(new File(out, "probes.tsv"), "UTF-8")) {
			report.println("stem\tlayout\tsource\tresult");
			for (File f : files) {
				WordprocessingMLPackage pkg = WordprocessingMLPackage.load(f);
				Object inline = inline(pkg.getMainDocumentPart());
				DiagramRef ref = inline == null ? null : DiagramRef.of(pkg.getMainDocumentPart(), inline);
				if (ref == null || ref.getLayoutPart() == null || ref.getDataPart() == null) continue;
				String id = ref.getLayoutPart().getJaxbElement().getUniqueId();
				// a second-tier layout too: the data model as docx4j makes it carries no hand edit (phase 8 findings §9)
				if (!(AllowedLayouts.allows(id) || AllowedLayouts.onlyUnedited(id)) || !seen.add(id)) continue;
				String stem = "p5-" + id.substring(id.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9]+", "_");
				asDocx4jMakesIt(pkg, ref);
				pkg.save(new File(out, stem + "-bare.docx"));
				WordprocessingMLPackage own = WordprocessingMLPackage.load(new File(out, stem + "-bare.docx"));
				String why = DiagramCache.write(own.getMainDocumentPart(), inline(own.getMainDocumentPart()), true, false);
				if (why == null) own.save(new File(out, stem + "-own.docx"));
				report.println(stem + "\t" + id + "\t" + f.getName() + "\t" + (why == null ? "written" : why));
			}
		}
	}

	/** The diagram's data model as docx4j makes it: no presentation points, presentation connections or transitions, and no cache. */
	static void asDocx4jMakesIt(WordprocessingMLPackage pkg, DiagramRef ref) throws Exception {
		CTDataModel data = ref.getDataPart().getJaxbElement();
		data.getPtLst().getPt().removeIf(p -> p.getType() == STPtType.PRES || p.getType() == STPtType.PAR_TRANS || p.getType() == STPtType.SIB_TRANS);
		if (data.getCxnLst() != null) {
			data.getCxnLst().getCxn().removeIf(c -> c.getType() == STCxnType.PRES_OF || c.getType() == STCxnType.PRES_PAR_OF);
			for (CTCxn c : data.getCxnLst().getCxn()) {
				c.setParTransId(null);
				c.setSibTransId(null);
			}
		}
		data.setExtLst(null);
		Part drawing = ref.getDrawingPart();
		if (drawing != null) {
			MainDocumentPart mdp = pkg.getMainDocumentPart();
			mdp.getRelationshipsPart().removePart(drawing.getPartName());
			// removePart leaves the part's content-type override behind (its "TODO"), naming a part the package lacks
			pkg.getContentTypeManager().removeContentType(drawing.getPartName());
		}
	}

	/** The first wp:inline in the main document */
	static Object inline(MainDocumentPart mdp) {
		ClassFinder finder = new ClassFinder(Inline.class);
		new TraversalUtil(mdp.getContent(), finder);
		List<Object> found = finder.results;
		return found.isEmpty() ? null : found.get(0);
	}

	/**
	 * docx4j's own SmartArt, both routes, with text: AddGloxToDocx's (the glox's sample data, its points
	 * given text) for each glox in {@code -Dsmartart.phase5.glox} (docx4j-samples-glox4j/sample-docs), and
	 * CreateDocxWithSmartArt's (Hier2Level's data as the OpenDoPE hierarchy its XSLT reads), each with
	 * its cache.
	 */
	@Test
	public void docx4jsOwn() throws Exception {
		String glox = System.getProperty("smartart.phase5.glox");
		String out = System.getProperty("smartart.phase5.out");
		assumeTrue("set -Dsmartart.phase5.glox and -Dsmartart.phase5.out to build the round", glox != null && out != null);
		new File(out).mkdirs();
		String[] texts = { "Alpha", "Beta", "Gamma", "Delta", "Epsilon", "Zeta", "Eta", "Theta", "Iota" };
		try (PrintWriter report = new PrintWriter(new File(out, "own.tsv"), "UTF-8")) {
			for (String name : new String[] { "Hier2Level", "VerticalProcessPair" }) {
				org.glox4j.openpackaging.packages.GloxPackage g = org.glox4j.openpackaging.packages.GloxPackage.load(new File(glox, name + ".glox"));
				org.docx4j.dml.diagram.CTDiagramDefinition def = g.getDiagramLayoutPart().getJaxbElement();
				def.setUniqueId("mylayout");
				CTDataModel data = XmlUtils.deepCopy(def.getSampData().getDataModel());
				int k = 0;
				for (org.docx4j.dml.diagram.CTPt pt : data.getPtLst().getPt()) {
					if (pt.getType() == null || pt.getType() == STPtType.NODE) {
						pt.setT(text(texts[k++ % texts.length]));
						if (pt.getPrSet() != null) pt.getPrSet().setPhldr(null);
					}
				}
				WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
				org.docx4j.openpackaging.parts.DrawingML.DiagramLayoutPart layout = new org.docx4j.openpackaging.parts.DrawingML.DiagramLayoutPart();
				layout.setJaxbElement(def);
				org.docx4j.openpackaging.parts.DrawingML.DiagramColorsPart colors = new org.docx4j.openpackaging.parts.DrawingML.DiagramColorsPart();
				colors.unmarshal("colorsDef-accent1_2.xml");
				org.docx4j.openpackaging.parts.DrawingML.DiagramStylePart style = new org.docx4j.openpackaging.parts.DrawingML.DiagramStylePart();
				style.unmarshal("quickStyle-simple1.xml");
				org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart dp = new org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart();
				org.docx4j.dml.diagram.CTElemPropSet prSet = new org.docx4j.dml.diagram.CTElemPropSet();
				prSet.setLoTypeId("mylayout");
				prSet.setQsTypeId(style.getJaxbElement().getUniqueId());
				prSet.setCsTypeId(colors.getJaxbElement().getUniqueId());
				data.getPtLst().getPt().get(0).setPrSet(prSet);
				dp.setJaxbElement(data);
				MainDocumentPart mdp = pkg.getMainDocumentPart();
				String lo = mdp.addTargetPart(layout).getId(), dm = mdp.addTargetPart(dp).getId(), cs = mdp.addTargetPart(colors).getId(),
						qs = mdp.addTargetPart(style).getId();
				org.docx4j.wml.P p = org.docx4j.openpackaging.parts.DrawingML.CreateDocxWithSmartArt.createSmartArt(lo, dm, cs, qs, "5486400", "3200400");
				mdp.addObject(p);
				String why = DiagramCache.write(mdp, inline(mdp), true, false);
				String stem = "p5-glox-" + name;
				if (why == null) pkg.save(new File(out, stem + "-own.docx"));
				report.println(stem + "\t" + (why == null ? "written" : why));
			}
			// CreateDocxWithSmartArt: Hier2Level's layout, its data as the OpenDoPE hierarchy
			org.glox4j.openpackaging.packages.GloxPackage g = org.glox4j.openpackaging.packages.GloxPackage.load(new File(glox, "Hier2Level.glox"));
			org.docx4j.dml.diagram.CTDiagramDefinition def = g.getDiagramLayoutPart().getJaxbElement();
			org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart flat = new org.docx4j.openpackaging.parts.DrawingML.DiagramDataPart();
			CTDataModel sample = XmlUtils.deepCopy(def.getSampData().getDataModel());
			int k = 0;
			for (org.docx4j.dml.diagram.CTPt pt : sample.getPtLst().getPt()) {
				if (pt.getType() == null || pt.getType() == STPtType.NODE) pt.setT(text(texts[k++]));
			}
			org.docx4j.dml.diagram.CTElemPropSet docSet = new org.docx4j.dml.diagram.CTElemPropSet();
			docSet.setLoTypeId(def.getUniqueId());
			sample.getPtLst().getPt().get(0).setPrSet(docSet);
			flat.setJaxbElement(sample);
			org.w3c.dom.Document hierarchy = XmlUtils.marshaltoW3CDomDocument(new org.docx4j.openpackaging.parts.DrawingML.DiagramDataUnflatten(flat).convert());
			javax.xml.transform.Templates tree = org.docx4j.openpackaging.parts.DrawingML.DiagramLayoutPart.generateLayoutTreeXSLT(def);
			javax.xml.transform.Templates toData = XmlUtils.getTransformerTemplate(new javax.xml.transform.stream.StreamSource(
					org.docx4j.utils.ResourceUtils.getResource("org/docx4j/openpackaging/parts/DrawingML/DiagramLayoutTree4AlgHier.xslt")));
			org.docx4j.openpackaging.parts.DrawingML.CreateDocxWithSmartArt creator = new org.docx4j.openpackaging.parts.DrawingML.CreateDocxWithSmartArt(def, tree, toData);
			creator.setCacheAnyLayout(true);
			WordprocessingMLPackage pkg = creator.createSmartArtDocx(org.docx4j.model.structure.PageSizePaper.A4, false,
					org.docx4j.model.structure.MarginsWellKnown.NORMAL, hierarchy);
			DiagramRef ref = DiagramRef.of(pkg.getMainDocumentPart(), inline(pkg.getMainDocumentPart()));
			boolean cached = ref != null && ref.getDrawing() != null;
			pkg.save(new File(out, cached ? "p5-xslt-Hier2Level-own.docx" : "p5-xslt-Hier2Level-uncached.docx"));
			report.println("p5-xslt-Hier2Level\t" + (cached ? "written" : "no cache"));
		}
	}

	private static org.docx4j.dml.CTTextBody text(String s) {
		org.docx4j.dml.CTTextBody b = new org.docx4j.dml.CTTextBody();
		b.setBodyPr(new org.docx4j.dml.CTTextBodyProperties());
		b.setLstStyle(new org.docx4j.dml.CTTextListStyle());
		org.docx4j.dml.CTTextParagraph para = new org.docx4j.dml.CTTextParagraph();
		org.docx4j.dml.CTRegularTextRun r = new org.docx4j.dml.CTRegularTextRun();
		r.setT(s);
		org.docx4j.dml.CTTextCharacterProperties rPr = new org.docx4j.dml.CTTextCharacterProperties();
		rPr.setLang("en-AU");
		r.setRPr(rPr);
		para.getEGTextRun().add(r);
		b.getP().add(para);
		return b;
	}
}
