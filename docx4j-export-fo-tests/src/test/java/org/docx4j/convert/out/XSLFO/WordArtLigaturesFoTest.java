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
package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.fo.FopCapabilities;
import org.docx4j.fonts.RunFontSelector;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.After;
import org.junit.Assume;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Fork fop/CR-047 §3.3, docx4j's side: WordArt's SVG text in the FO carries its run's w14:ligatures as
 * {@code fox:gsub-features} where the renderer reads it on SVG text (capability svg-gsub-features), by both routes;
 * docx4j.convert.out.fo.gsubFeatures=true writes it whatever the renderer and false never, as for a body run's inline.
 */
public class WordArtLigaturesFoTest extends AbstractXSLFOTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
			+ " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\""
			+ " xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"";
	private static final String SVG_NS = "http://www.w3.org/2000/svg";
	private static final String SECT_PR = "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
			+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/></w:sectPr>";
	private static final int[] BOTH = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };
	private static final String PROPERTY = "docx4j.convert.out.fo.gsubFeatures";

	/** Word's own WordArt with no warp, in Calibri (its text real), holding these runs */
	private static String wordArt(String runs) {
		return "<w:p><w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\" relativeHeight=\"1\""
				+ " behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"column\"><wp:posOffset>914400</wp:posOffset></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>457200</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"3657600\" cy=\"1828800\"/><wp:wrapNone/><wp:docPr id=\"1\" name=\"Text Box 1\"/>"
				+ "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp>"
				+ "<wps:cNvSpPr txBox=\"1\"/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"3657600\" cy=\"1828800\"/></a:xfrm>"
				+ "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:noFill/><a:ln><a:noFill/></a:ln></wps:spPr>"
				+ "<wps:txbx><w:txbxContent><w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr>" + runs
				+ "</w:p></w:txbxContent></wps:txbx>"
				+ "<wps:bodyPr wrap=\"none\" lIns=\"91440\" tIns=\"45720\" rIns=\"91440\" bIns=\"45720\" anchor=\"t\">"
				+ "<a:prstTxWarp prst=\"textNoShape\"><a:avLst/></a:prstTxWarp><a:spAutoFit/></wps:bodyPr>"
				+ "</wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r></w:p>";
	}

	private static String run(String rPr, String text) {
		return "<w:r><w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\"/><w:sz w:val=\"72\"/>" + rPr + "</w:rPr>"
				+ "<w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static WordprocessingMLPackage pkg(String body) throws Exception {
		WordprocessingMLPackage pkg = Styles1739.createPackage(); // docx4j 17.3.9's styles, as measured (CR-103)
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>" + body
				+ "<w:p><w:r><w:t>body text</w:t></w:r></w:p>" + SECT_PR + "</w:body></w:document>"));
		return pkg;
	}

	private static org.w3c.dom.Document fo(String body, int flags) throws Exception {
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg(body));
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
	}

	/** Each SVG text element's text and its fox:gsub-features ("" where none), in order */
	private static List<String> svgTexts(org.w3c.dom.Document doc) {
		List<String> out = new ArrayList<String>();
		NodeList nl = doc.getElementsByTagNameNS(SVG_NS, "text");
		for (int i = 0; i < nl.getLength(); i++) {
			Element t = (Element) nl.item(i);
			out.add(t.getTextContent() + "|" + t.getAttributeNS(RunFontSelector.FOX_NS, RunFontSelector.GSUB_FEATURES));
		}
		return out;
	}

	@After
	public void clear() {
		Docx4jProperties.setProperty(PROPERTY, "");
	}

	@Test
	public void writtenWhereAsked() throws Exception {
		Docx4jProperties.setProperty(PROPERTY, "true");
		String body = wordArt(run("", "office ") + run("<w14:ligatures w14:val=\"standard\"/>", "reflection"));
		for (int flags : BOTH) {
			assertEquals("flags " + flags, "[office |-liga -ccmp, reflection|]", svgTexts(fo(body, flags)).toString());
		}
	}

	@Test
	public void neverWhereSwitchedOff() throws Exception {
		Docx4jProperties.setProperty(PROPERTY, "false");
		for (int flags : BOTH) {
			assertEquals("flags " + flags, "[office reflection|]", svgTexts(fo(wordArt(run("", "office reflection")), flags)).toString());
		}
	}

	/** docx4j.convert.out.fo.ligatures=true applies the font's features to everything, WordArt's text too */
	@Test
	public void notWhereLigaturesAreOnEverywhere() throws Exception {
		Docx4jProperties.setProperty(PROPERTY, "true");
		Docx4jProperties.setProperty("docx4j.convert.out.fo.ligatures", "true");
		try {
			assertEquals("[office reflection|]", svgTexts(fo(wordArt(run("", "office reflection")), Docx4J.FLAG_NONE)).toString());
		} finally {
			Docx4jProperties.setProperty("docx4j.convert.out.fo.ligatures", "false");
		}
	}

	/** By default it follows the renderer: written exactly where it has svg-gsub-features */
	@Test
	public void byDefaultTheRendererDecides() throws Exception {
		Docx4jProperties.setProperty(PROPERTY, "");
		boolean hook = FopCapabilities.has(FopCapabilities.Capability.SVG_GSUB_FEATURES);
		List<String> t = svgTexts(fo(wordArt(run("", "office reflection")), Docx4J.FLAG_NONE));
		assertEquals(hook ? "[office reflection|-liga -ccmp]" : "[office reflection|]", t.toString());
	}

	/**
	 * On a renderer with the hook, the PDF's WordArt text has no ligature glyph where its run asks for none: each
	 * glyph's text is one letter. On r90 "fl" and "ffi" were single glyphs (and their neighbours' letters wrong).
	 */
	@Test
	public void inThePdfNoLigatureWhereNoneIsAsked() throws Exception {
		Docx4jProperties.setProperty(PROPERTY, "");
		Assume.assumeTrue("the renderer has no svg-gsub-features hook", FopCapabilities.has(FopCapabilities.Capability.SVG_GSUB_FEATURES));
		WordprocessingMLPackage pkg = pkg(wordArt(run("", "office reflection")));
		ByteArrayOutputStream pdf = new ByteArrayOutputStream();
		Docx4J.toPDF(pkg, pdf);
		final List<String> glyphs = new ArrayList<String>();
		final StringBuilder all = new StringBuilder();
		try (PDDocument doc = Loader.loadPDF(pdf.toByteArray())) {
			PDFTextStripper s = new PDFTextStripper() {
				@Override
				protected void processTextPosition(TextPosition text) {
					glyphs.add(text.getUnicode());
					super.processTextPosition(text);
				}
			};
			all.append(s.getText(doc));
		}
		assertTrue(all.toString(), all.toString().contains("office reflection"));
		for (String g : glyphs) assertFalse("a ligature glyph: " + glyphs, g.codePointCount(0, g.length()) > 1 || g.matches("[\\uFB00-\\uFB06\\uE000-\\uF8FF]"));
	}
}
