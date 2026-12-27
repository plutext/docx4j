/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.docx4j.chart.render.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape;
import org.docx4j.dml.wordprocessingDrawing.Anchor;
import org.docx4j.fonts.RunFontSelector;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;
import org.docx4j.model.shapes.WordArtText;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.R;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Fork fop/CR-047 §3.3, docx4j's side: WordArt's SVG text carries its run's w14:ligatures as {@code fox:gsub-features},
 * the FO output's value for the run's inline, where asked ({@link WordArtRenderer.Drawn#toSvg(boolean)}); a run asking
 * for the standard ligatures carries none, and two runs that differ are two text elements.
 */
public class WordArtLigaturesTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
			+ " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\""
			+ " xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"";
	private static final String SVG_NS = "http://www.w3.org/2000/svg";

	/** Word's own WordArt with no warp: wrap none, its text's size, its text real (CR-083 D2) */
	private static final String BODY_PR = "<wps:bodyPr rot=\"0\" vert=\"horz\" wrap=\"none\" lIns=\"91440\" tIns=\"45720\" rIns=\"91440\""
			+ " bIns=\"45720\" fromWordArt=\"0\" anchor=\"t\" anchorCtr=\"0\"><a:prstTxWarp prst=\"textNoShape\"><a:avLst/></a:prstTxWarp>"
			+ "<a:spAutoFit/></wps:bodyPr>";

	private static String run(String rPr, String text) {
		return "<w:r><w:rPr><w:sz w:val=\"72\"/>" + rPr + "</w:rPr><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static String ligatures(String val) {
		return "<w14:ligatures w14:val=\"" + val + "\"/>";
	}

	private static String anchor(String runs) {
		return "<w:p><w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\""
				+ " locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"page\"><wp:posOffset>1828800</wp:posOffset></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"page\"><wp:posOffset>3200400</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"3657600\" cy=\"1828800\"/><wp:wrapNone/><wp:docPr id=\"1\" name=\"Text Box 1\"/>"
				+ "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:cNvSpPr txBox=\"1\"/>"
				+ "<wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"3657600\" cy=\"1828800\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>"
				+ "<a:noFill/><a:ln><a:noFill/></a:ln></wps:spPr><wps:txbx><w:txbxContent><w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr>"
				+ runs + "</w:p></w:txbxContent></wps:txbx>" + BODY_PR + "</wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r></w:p>";
	}

	private static WordprocessingMLPackage pkg(String runs) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>"
				+ anchor(runs) + "</w:body></w:document>"));
		return pkg;
	}

	/** The package with this w14:ligatures in its document defaults; null for none stated, as before Word 365 */
	private static WordprocessingMLPackage defaulting(org.docx4j.w14.STLigatures val, WordprocessingMLPackage pkg) throws Exception {
		org.docx4j.w14.CTLigatures l = null;
		if (val != null) {
			l = new org.docx4j.w14.CTLigatures();
			l.setVal(val);
		}
		pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getDocDefaults().getRPrDefault().getRPr().setLigatures(l);
		return pkg;
	}

	private static WordArtRenderer.Drawn draw(WordprocessingMLPackage pkg) throws Exception {
		org.docx4j.wml.P p = (org.docx4j.wml.P) pkg.getMainDocumentPart().getContent().get(0);
		R r = (R) p.getContent().get(0);
		org.docx4j.wml.Drawing d = (org.docx4j.wml.Drawing) XmlUtils.unwrap(r.getContent().get(0));
		CTWordprocessingShape wsp = ((Anchor) d.getAnchorOrInline().get(0)).getGraphic().getGraphicData().getWordprocessingShape();
		WordArtText art = WordArtText.of(wsp, pkg);
		assertNotNull(art);
		WordArtRenderer.Drawn drawn = WordArtRenderer.draw(art, ChartFonts.of(pkg.getMainDocumentPart()), ThemeColors.of(pkg), 3657600, 1828800, null);
		assertNotNull(drawn);
		return drawn;
	}

	/** Each SVG text element's text and its fox:gsub-features ("" where it has none), in order */
	private static List<String> texts(org.w3c.dom.Document svg) {
		List<String> out = new ArrayList<String>();
		NodeList nl = svg.getElementsByTagNameNS(SVG_NS, "text");
		for (int i = 0; i < nl.getLength(); i++) {
			Element t = (Element) nl.item(i);
			out.add(t.getTextContent() + "|" + t.getAttributeNS(RunFontSelector.FOX_NS, RunFontSelector.GSUB_FEATURES));
		}
		return out;
	}

	@Test
	public void aRunAskingForNoLigaturesSaysSo() throws Exception {
		WordArtRenderer.Drawn drawn = draw(defaulting(null, pkg(run("", "office reflection"))));
		// Latin with no combining mark: no ccmp either, as on a body run's inline
		assertEquals("[office reflection|-liga -ccmp]", texts(drawn.toSvg(true)).toString());
		assertEquals("none asked for: today's SVG", "[office reflection|]", texts(drawn.toSvg(false)).toString());
		assertEquals("[office reflection|]", texts(drawn.toSvg()).toString());
		drawn = draw(pkg(run(ligatures("none"), "office reflection")));
		assertEquals("[office reflection|-liga -ccmp]", texts(drawn.toSvg(true)).toString());
		drawn = draw(pkg(run(ligatures("historicalDiscretional"), "office")));
		assertEquals("ligatures, but not the standard ones", "[office|-liga -ccmp]", texts(drawn.toSvg(true)).toString());
	}

	@Test
	public void aRunAskingForThemKeepsThem() throws Exception {
		for (String val : new String[] { "standard", "standardContextual", "all" }) {
			assertEquals(val, "[office reflection|]", texts(draw(pkg(run(ligatures(val), "office reflection"))).toSvg(true)).toString());
		}
	}

	/** Word 365 writes standardContextual in a new document's defaults: the run's effective setting counts */
	@Test
	public void theDocumentsDefaultsCount() throws Exception {
		assertEquals("[office|]", texts(draw(defaulting(org.docx4j.w14.STLigatures.STANDARD_CONTEXTUAL, pkg(run("", "office")))).toSvg(true)).toString());
		assertEquals("[office|-liga -ccmp]", texts(draw(defaulting(org.docx4j.w14.STLigatures.NONE, pkg(run("", "office")))).toSvg(true)).toString());
	}

	/** createPackage()'s styles are Word 365's (CR-103), so a new document's WordArt has the standard ligatures */
	@Test
	public void aNewDocumentHasThem() throws Exception {
		assertEquals("[office|]", texts(draw(pkg(run("", "office"))).toSvg(true)).toString());
		assertEquals("unless the run says not", "[office|-liga -ccmp]", texts(draw(pkg(run(ligatures("none"), "office"))).toSvg(true)).toString());
	}

	/** Two runs of one font, one asking for ligatures and one not: a text element each */
	@Test
	public void runsThatDifferAreTwoTexts() throws Exception {
		List<String> t = texts(draw(defaulting(null, pkg(run("", "office ") + run(ligatures("standard"), "reflection")))).toSvg(true));
		assertEquals("[office |-liga -ccmp, reflection|]", t.toString());
	}

	/** Arabic's standard ligatures Word applies whatever the setting: no delta, as on a body run (RunFontSelector) */
	@Test
	public void arabicKeepsItsLigatures() throws Exception {
		List<String> t = texts(draw(pkg(run("<w:rtl/>", "الله"))).toSvg(true));
		assertFalse(t.toString(), t.isEmpty());
		for (String s : t) assertFalse(s, s.contains("-liga"));
	}
}
