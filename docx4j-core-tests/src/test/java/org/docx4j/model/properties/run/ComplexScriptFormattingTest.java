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
package org.docx4j.model.properties.run;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.properties.Property;
import org.docx4j.model.properties.PropertyFactory;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.PPr;
import org.docx4j.wml.RPr;
import org.docx4j.wml.Style;
import org.docx4j.wml.Styles;
import org.junit.Test;
import org.w3c.dom.Element;

/**
 * A complex-script run ({@code w:rtl} or {@code w:cs} on) is drawn with {@code w:szCs}, {@code w:bCs} and
 * {@code w:iCs}, and Latin text with {@code w:sz}, {@code w:b} and {@code w:i} as it was.
 *
 * <p>Word's numbers are from Word for Mac's PDF of a bench document (convert_1000 b8eddffd09), whose markup the
 * fixtures below repeat: a {@code w:rtl} run with no {@code w:sz} and {@code w:szCs w:val="48"} is 24pt (docx4j
 * drew 10pt, the document default), and an empty right-to-left paragraph's mark with {@code w:sz} 20 and
 * {@code w:szCs} 32 is sized at 16pt.</p>
 */
public class ComplexScriptFormattingTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	/** Word: the rtl title with w:szCs 48 and no w:sz. */
	private static final double WORD_RTL_TITLE_PT = 24;
	/** Word: the empty bidi paragraph's mark, w:sz 20 and w:szCs 32. */
	private static final double WORD_BIDI_MARK_PT = 16;

	@SuppressWarnings("unchecked")
	private static <T> T read(String xml, Class<T> type) throws Exception {
		return (T) XmlUtils.unwrap(XmlUtils.unmarshalString(xml, org.docx4j.jaxb.Context.jc, type));
	}

	private static RPr rPr(String content) throws Exception {
		return read("<w:rPr " + W + ">" + content + "</w:rPr>", RPr.class);
	}

	private static PPr pPr(String content) throws Exception {
		return read("<w:pPr " + W + ">" + content + "</w:pPr>", PPr.class);
	}

	/** The FO attributes these run properties give an fo:inline. */
	private static Element fo(RPr rPr) throws Exception {
		Element inline = XmlUtils.getNewDocumentBuilder().newDocument()
				.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:inline");
		List<Property> properties = PropertyFactory.createProperties(null, rPr);
		for (Property p : properties) p.setXslFO(inline);
		return inline;
	}

	private static double sizePt(Element inline) {
		String v = inline.getAttribute("font-size");
		assertTrue("no font-size: " + XmlUtils.w3CDomNodeToString(inline), v.endsWith("pt"));
		return Double.parseDouble(v.substring(0, v.length() - 2));
	}

	@Test
	public void anRtlRunIsDrawnAtSzCs() throws Exception {
		// the bench document's title run
		assertEquals(WORD_RTL_TITLE_PT, sizePt(fo(rPr("<w:b/><w:bCs/><w:szCs w:val=\"48\"/><w:rtl/>"))), 0.001);
		// and with the document default's 10pt resolved under it, as the exporters see it
		assertEquals(WORD_RTL_TITLE_PT, sizePt(fo(rPr("<w:sz w:val=\"20\"/><w:szCs w:val=\"48\"/><w:rtl/>"))), 0.001);
		assertEquals(WORD_RTL_TITLE_PT, sizePt(fo(rPr("<w:sz w:val=\"20\"/><w:szCs w:val=\"48\"/><w:cs/>"))), 0.001);
	}

	@Test
	public void latinTextKeepsSz() throws Exception {
		assertEquals(10, sizePt(fo(rPr("<w:sz w:val=\"20\"/><w:szCs w:val=\"48\"/>"))), 0.001);
		// off by value is off
		assertEquals(10, sizePt(fo(rPr("<w:sz w:val=\"20\"/><w:szCs w:val=\"48\"/><w:rtl w:val=\"0\"/><w:cs w:val=\"false\"/>"))), 0.001);
	}

	/** Word for Mac 16.115.3, round fonts3, document cs2 (its defaults state w:sz 24 and no w:szCs), probes cs06,
	 *  cs15 and cs18: a run saying w:sz 40 and w:rtl (Arabic or Latin) or w:cs is drawn at 10.08pt, the device's
	 *  10pt, 11.52pt a line; docx4j drew 19.92. */
	private static final double WORD_NO_SZCS_ANYWHERE_PT = 10;

	@Test
	public void noSzCsAnywhereIsTenPoint() throws Exception {
		assertEquals(WORD_NO_SZCS_ANYWHERE_PT, sizePt(fo(rPr("<w:sz w:val=\"40\"/><w:rtl/>"))), 0.001);
		assertEquals(WORD_NO_SZCS_ANYWHERE_PT, sizePt(fo(rPr("<w:sz w:val=\"40\"/><w:cs/>"))), 0.001);
		// with the document's defaults under it, as the exporters see it: no w:szCs in the chain
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getStyleDefinitionsPart().getContents().setDocDefaults(read(
				"<w:docDefaults " + W + "><w:rPrDefault><w:rPr><w:sz w:val=\"24\"/></w:rPr></w:rPrDefault></w:docDefaults>", org.docx4j.wml.DocDefaults.class));
		PropertyResolver resolver = new PropertyResolver(pkg);
		assertEquals(WORD_NO_SZCS_ANYWHERE_PT, sizePt(fo(resolver.getEffectiveRPr(rPr("<w:sz w:val=\"40\"/><w:rtl/>"), pPr("")))), 0.001);
		assertEquals(WORD_NO_SZCS_ANYWHERE_PT, sizePt(fo(resolver.getEffectiveRPr(rPr("<w:rtl/>"), pPr("")))), 0.001);
		// the same run without the flag, and Arabic in a plain run (cs11: w:sz), keep w:sz
		assertEquals(20, sizePt(fo(resolver.getEffectiveRPr(rPr("<w:sz w:val=\"40\"/>"), pPr("")))), 0.001);
		// properties which state no size at all still state none
		assertFalse(fo(rPr("<w:rtl/>")).hasAttribute("font-size"));
		// and the mark of a bidi paragraph
		assertEquals(ComplexScriptFormatting.DEFAULT_SZ_CS,
				ComplexScriptFormatting.markAsDrawn(pPr("<w:bidi/>"), rPr("<w:sz w:val=\"60\"/>")).getSz().getVal().intValue());
	}

	/**
	 * An empty paragraph's mark takes the complex-script face only where the mark says w:rtl or w:cs.  Round
	 * fonts3, probes ce02..ce06: the mark ascii Arial, cs Calibri, 20pt; three empty paragraphs are 68.96pt
	 * (Arial's 23.0 a line) left to right and in a w:bidi paragraph, and 73.28 (Calibri's 24.4) with w:rtl or
	 * w:cs on the mark, bidi or not.
	 */
	@Test
	public void theMarksFace() throws Exception {
		String fonts = "<w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\" w:cs=\"Calibri\"/><w:sz w:val=\"40\"/><w:szCs w:val=\"40\"/>";
		// ce03: a bidi paragraph's mark with neither flag keeps the ascii face
		assertEquals("Arial", ComplexScriptFormatting.markAsDrawn(pPr("<w:bidi/>"), rPr(fonts)).getRFonts().getAscii());
		// ce04, ce05, ce06
		RPr rtl = rPr(fonts + "<w:rtl/>");
		assertEquals("Calibri", ComplexScriptFormatting.markAsDrawn(pPr("<w:bidi/>"), rtl).getRFonts().getAscii());
		assertEquals("Calibri", ComplexScriptFormatting.markAsDrawn(pPr("<w:bidi/>"), rtl).getRFonts().getHAnsi());
		assertEquals("Calibri", ComplexScriptFormatting.markAsDrawn(pPr(""), rtl).getRFonts().getAscii());
		assertEquals("Calibri", ComplexScriptFormatting.markAsDrawn(pPr("<w:bidi/>"), rPr(fonts + "<w:cs/>")).getRFonts().getAscii());
		assertEquals("the mark passed is untouched", "Arial", rtl.getRFonts().getAscii());
		// Word's lines: 3 x Calibri 20pt against 3 x Arial 20pt (19.92 as drawn)
		assertEquals(73.28, 3 * org.docx4j.fonts.WordLineMetrics.get("Calibri", null).lineHeightFactor() * 19.92, 0.36);
		assertEquals(68.96, 3 * org.docx4j.fonts.WordLineMetrics.get("Arial", null).lineHeightFactor() * 19.92, 0.36);
		// a theme font: the cs theme slot
		RPr theme = rPr("<w:rFonts w:asciiTheme=\"minorHAnsi\" w:hAnsiTheme=\"minorHAnsi\" w:cstheme=\"minorBidi\"/><w:rtl/>");
		assertEquals(org.docx4j.wml.STTheme.MINOR_BIDI, ComplexScriptFormatting.markAsDrawn(pPr(""), theme).getRFonts().getAsciiTheme());
	}

	/**
	 * A list label in a w:bidi paragraph takes the complex-script set, whatever the item's text.  Round fonts3,
	 * probes cl01..cl05: a level saying ascii Arial, cs Courier New, w:b, w:sz 40 gives a 19.92pt Arial Bold
	 * number in a left-to-right paragraph and a 12pt regular Courier New one in a bidi paragraph (the
	 * document's w:szCs 24; Arabic text or Latin); a level saying w:bCs, w:szCs 40 gives a 12pt regular Arial
	 * number left to right and a 19.92pt Courier New Bold one in a bidi paragraph.
	 */
	@Test
	public void aListLabelInABidiParagraph() throws Exception {
		String cs = "<w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\" w:cs=\"Courier New\"/>";
		// the level's properties over the mark's, which carry the document's sizes
		RPr latinLevel = rPr(cs + "<w:b/><w:sz w:val=\"40\"/><w:szCs w:val=\"24\"/>");
		RPr csLevel = rPr(cs + "<w:bCs/><w:sz w:val=\"24\"/><w:szCs w:val=\"40\"/>");

		// left to right: the object passed, and the Latin set
		assertSame(latinLevel, ComplexScriptFormatting.labelAsDrawn(pPr(""), latinLevel));
		assertSame(latinLevel, ComplexScriptFormatting.labelAsDrawn(null, latinLevel));
		Element e = fo(ComplexScriptFormatting.labelAsDrawn(pPr(""), latinLevel));
		assertEquals(20, sizePt(e), 0.001);
		assertEquals("bold", e.getAttribute("font-weight"));
		e = fo(ComplexScriptFormatting.labelAsDrawn(pPr(""), csLevel));
		assertEquals(12, sizePt(e), 0.001);
		assertFalse(e.hasAttribute("font-weight"));

		// a bidi paragraph: the complex-script set
		RPr drawn = ComplexScriptFormatting.labelAsDrawn(pPr("<w:bidi/>"), latinLevel);
		assertNotSame(latinLevel, drawn);
		assertTrue(ComplexScriptFormatting.applies(drawn));
		assertFalse("the level passed is untouched", ComplexScriptFormatting.applies(latinLevel));
		e = fo(drawn);
		assertEquals(12, sizePt(e), 0.001);
		assertEquals("normal", e.getAttribute("font-weight"));
		e = fo(ComplexScriptFormatting.labelAsDrawn(pPr("<w:bidi/>"), csLevel));
		assertEquals(20, sizePt(e), 0.001);
		assertEquals("bold", e.getAttribute("font-weight"));
		// no properties at all: still a complex-script label, for the face
		assertTrue(ComplexScriptFormatting.applies(ComplexScriptFormatting.labelAsDrawn(pPr("<w:bidi/>"), null)));
	}

	@Test
	public void boldAndItalicFromTheirComplexScriptForms() throws Exception {
		Element e = fo(rPr("<w:b/><w:bCs w:val=\"0\"/><w:i/><w:iCs w:val=\"0\"/><w:rtl/>"));
		assertEquals("normal", e.getAttribute("font-weight"));
		assertEquals("normal", e.getAttribute("font-style"));

		e = fo(rPr("<w:bCs/><w:iCs/><w:rtl/>"));
		assertEquals("bold", e.getAttribute("font-weight"));
		assertEquals("italic", e.getAttribute("font-style"));

		// w:b on and no w:bCs: a complex-script run is not bold, and says so (its block may be)
		e = fo(rPr("<w:b/><w:i/><w:cs/>"));
		assertEquals("normal", e.getAttribute("font-weight"));
		assertEquals("normal", e.getAttribute("font-style"));

		// Latin text: w:b and w:i, whatever the complex-script forms say
		e = fo(rPr("<w:b/><w:bCs w:val=\"0\"/><w:i/><w:iCs w:val=\"0\"/>"));
		assertEquals("bold", e.getAttribute("font-weight"));
		assertEquals("italic", e.getAttribute("font-style"));
		e = fo(rPr("<w:bCs/><w:iCs/>"));
		assertFalse(e.hasAttribute("font-weight"));
		assertFalse(e.hasAttribute("font-style"));
	}

	/** w:szCs from the document defaults, a paragraph style and a character style reaches an rtl run. */
	@Test
	public void theStyleChain() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		Styles styles = pkg.getMainDocumentPart().getStyleDefinitionsPart().getContents();
		styles.setDocDefaults(read(
				"<w:docDefaults " + W + "><w:rPrDefault><w:rPr><w:sz w:val=\"20\"/><w:szCs w:val=\"44\"/></w:rPr></w:rPrDefault></w:docDefaults>", org.docx4j.wml.DocDefaults.class));
		styles.getStyle().add(read(
				"<w:style " + W + " w:type=\"paragraph\" w:styleId=\"CsPara\"><w:name w:val=\"Cs Para\"/>"
				+ "<w:rPr><w:b/><w:bCs w:val=\"0\"/><w:szCs w:val=\"36\"/></w:rPr></w:style>", Style.class));
		styles.getStyle().add(read(
				"<w:style " + W + " w:type=\"character\" w:styleId=\"CsChar\"><w:name w:val=\"Cs Char\"/>"
				+ "<w:rPr><w:szCs w:val=\"28\"/></w:rPr></w:style>", Style.class));
		PropertyResolver resolver = new PropertyResolver(pkg);

		// the document defaults
		Element e = fo(resolver.getEffectiveRPr(rPr("<w:rtl/>"), pPr("")));
		assertEquals(22, sizePt(e), 0.001);
		assertEquals(10, sizePt(fo(resolver.getEffectiveRPr(rPr(""), pPr("")))), 0.001);

		// the paragraph style
		PPr styled = pPr("<w:pStyle w:val=\"CsPara\"/>");
		e = fo(resolver.getEffectiveRPr(rPr("<w:rtl/>"), styled));
		assertEquals(18, sizePt(e), 0.001);
		assertEquals("normal", e.getAttribute("font-weight"));
		e = fo(resolver.getEffectiveRPr(rPr(""), styled));
		assertEquals(10, sizePt(e), 0.001);
		assertEquals("bold", e.getAttribute("font-weight"));

		// a character style over it
		assertEquals(14, sizePt(fo(resolver.getEffectiveRPr(rPr("<w:rStyle w:val=\"CsChar\"/><w:rtl/>"), styled))), 0.001);
	}

	/** The paragraph mark of a right-to-left paragraph is a complex-script character, with or without w:rtl. */
	@Test
	public void theMarkOfABidiParagraph() throws Exception {
		RPr mark = rPr("<w:b/><w:sz w:val=\"20\"/><w:szCs w:val=\"32\"/>");

		RPr drawn = ComplexScriptFormatting.markAsDrawn(pPr("<w:bidi/>"), mark);
		assertNotSame(mark, drawn);
		assertEquals(WORD_BIDI_MARK_PT, drawn.getSz().getVal().doubleValue() / 2, 0.001);
		assertFalse("w:b without w:bCs", drawn.getB().isVal());
		assertEquals("the mark passed is untouched", 20, mark.getSz().getVal().intValue());

		// a left-to-right paragraph: the object passed
		assertSame(mark, ComplexScriptFormatting.markAsDrawn(pPr(""), mark));
		assertSame(mark, ComplexScriptFormatting.markAsDrawn(pPr("<w:bidi w:val=\"0\"/>"), mark));
		assertSame(mark, ComplexScriptFormatting.markAsDrawn(null, mark));

		// its own w:rtl in a left-to-right paragraph
		RPr rtlMark = rPr("<w:sz w:val=\"30\"/><w:szCs w:val=\"32\"/><w:rtl/>");
		assertEquals(WORD_BIDI_MARK_PT, ComplexScriptFormatting.markAsDrawn(pPr(""), rtlMark).getSz().getVal().doubleValue() / 2, 0.001);
	}
}
