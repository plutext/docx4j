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
package org.docx4j.model.text;

import static org.docx4j.model.text.InspectTest.of;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.model.text.InspectTest.Doc;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * The inspector reads a run's, a paragraph mark's and a paragraph's properties through the package's
 * PropertyResolver, as the text model does (CR-050): the toggle properties of ECMA-376-1 17.7.3 combine
 * across the style levels, a table style's conditional formats reach the cell they apply to, and a theme
 * colour is the colour Word draws.
 */
public class InspectResolverTest {

	private static String r(String rPr, String text) {
		return "<w:r>" + (rPr.isEmpty() ? "" : "<w:rPr>" + rPr + "</w:rPr>") + "<w:t xml:space='preserve'>" + text + "</w:t></w:r>";
	}

	private static void style(WordprocessingMLPackage pkg, String type, String id, String body) throws Exception {
		pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add((org.docx4j.wml.Style) XmlUtils.unmarshalString(
				"<w:style" + InspectTest.NS + " w:type='" + type + "' w:styleId='" + id + "'><w:name w:val='" + id + "'/>" + body + "</w:style>"));
	}

	private static List<String> excerpts(Inspection i, String kind) {
		List<String> out = new ArrayList<String>();
		for (InspectFinding f : of(i, kind)) out.add(f.getExcerpt());
		return out;
	}

	private static List<String> list(String... s) {
		return java.util.Arrays.asList(s);
	}

	/**
	 * core-ts's probe: a paragraph style and a character style each stating {@code w:vanish} cancel (17.7.3's XOR), so
	 * the run shows while its paragraph's mark stays hidden. The text model writes the run, and the inspector reports no
	 * hidden text there (REQ-905's membership: nothing it calls left out of the output is in it). The mark is read the
	 * same way: in the hidden paragraph style with a plain run, the paragraph is hidden whole; with the character style
	 * on the mark too, the mark shows and only the run is hidden.
	 */
	@Test
	public void vanishTogglesAcrossTheStyleLevels() throws Exception {
		Doc d = new Doc();
		d.p("<w:pPr><w:pStyle w:val='HidP'/></w:pPr>" + r("<w:rStyle w:val='HidC'/>", "TOGGLED_BACK_ON"));
		d.p(r("", "VISIBLE"));
		d.p("<w:pPr><w:pStyle w:val='HidP'/></w:pPr>" + r("", "WHOLLY_HIDDEN"));
		d.p("<w:pPr><w:pStyle w:val='HidP'/><w:rPr><w:rStyle w:val='HidC'/></w:rPr></w:pPr>" + r("", "MARK_SHOWN"));
		WordprocessingMLPackage pkg = d.done();
		style(pkg, "paragraph", "HidP", "<w:rPr><w:vanish/></w:rPr>");
		style(pkg, "character", "HidC", "<w:rPr><w:vanish/></w:rPr>");

		String text = Texts.plainText(pkg, new TextOptions());
		assertTrue(text, text.contains("TOGGLED_BACK_ON"));
		assertTrue(text, text.contains("VISIBLE"));
		assertFalse(text, text.contains("WHOLLY_HIDDEN"));
		assertFalse(text, text.contains("MARK_SHOWN"));

		Inspection i = Inspect.of(pkg);
		assertEquals(list("MARK_SHOWN"), excerpts(i, InspectFinding.TEXT_HIDDEN));
		assertEquals(list("WHOLLY_HIDDEN"), excerpts(i, InspectFinding.PARAGRAPH_HIDDEN));
		// what the inspector says is left out of the default plain text is not in it
		for (InspectFinding f : i.findings()) {
			if (f.isIn(new TextOptions(), Inspection.Format.PLAIN, null)) continue;
			if (f.getExcerpt().isEmpty()) continue;
			assertFalse(f.getKind() + " " + f.getExcerpt(), text.contains(f.getExcerpt()));
		}
	}

	/**
	 * {@code w:strike} is a toggle too: a struck paragraph style under a struck character style leaves the run unstruck,
	 * so it is set apart from its struck neighbour ({@code text.formatting_join}). {@code w:dstrike} is not one of
	 * 17.7.3's twelve: stated at both levels it stays on, and the two runs are not set apart.
	 */
	@Test
	public void strikeTogglesAcrossTheStyleLevels() throws Exception {
		Doc d = new Doc();
		d.p("<w:pPr><w:pStyle w:val='StruckP'/></w:pPr>" + r("<w:rStyle w:val='StruckC'/>", "1.316") + r("", "1.335"));
		d.p("<w:pPr><w:pStyle w:val='DStruckP'/></w:pPr>" + r("<w:rStyle w:val='DStruckC'/>", "2.316") + r("", "2.335"));
		WordprocessingMLPackage pkg = d.done();
		style(pkg, "paragraph", "StruckP", "<w:rPr><w:strike/></w:rPr>");
		style(pkg, "character", "StruckC", "<w:rPr><w:strike/></w:rPr>");
		style(pkg, "paragraph", "DStruckP", "<w:rPr><w:dstrike/></w:rPr>");
		style(pkg, "character", "DStruckC", "<w:rPr><w:dstrike/></w:rPr>");
		assertEquals(list("1.3161.335"), excerpts(Inspect.of(pkg), InspectFinding.TEXT_FORMATTING_JOIN));
	}

	/**
	 * A table style's conditional format reaches the cells it applies to: the header row's black shading
	 * ({@code w:tblStylePr w:type="firstRow"}) is the background of black text in it, which is near it; the same text in
	 * the next row is on white. A conditional format's run colour reaches the header's text the same way.
	 */
	@Test
	public void aTableStylesConditionalFormatIsTheCellsBackground() throws Exception {
		Doc d = new Doc();
		String look = "<w:tblLook w:val='04A0' w:firstRow='1' w:lastRow='0' w:firstColumn='1' w:lastColumn='0' w:noHBand='0' w:noVBand='1'/>";
		d.body.append("<w:tbl><w:tblPr><w:tblStyle w:val='DarkHeader'/>").append(look).append("</w:tblPr><w:tblGrid><w:gridCol w:w='4000'/></w:tblGrid>")
				.append("<w:tr><w:tc><w:p>").append(r("<w:color w:val='000000'/>", "HEADER_DARK")).append("</w:p></w:tc></w:tr>")
				.append("<w:tr><w:tc><w:p>").append(r("<w:color w:val='000000'/>", "BODY_PLAIN")).append("</w:p></w:tc></w:tr></w:tbl>");
		d.body.append("<w:tbl><w:tblPr><w:tblStyle w:val='InkHeader'/>").append(look).append("</w:tblPr><w:tblGrid><w:gridCol w:w='4000'/></w:tblGrid>")
				.append("<w:tr><w:tc><w:p>").append(r("", "HEADER_INK")).append("</w:p></w:tc></w:tr>")
				.append("<w:tr><w:tc><w:p>").append(r("", "BODY_INK")).append("</w:p></w:tc></w:tr></w:tbl>");
		d.p(r("", "AFTER"));
		WordprocessingMLPackage pkg = d.done();
		style(pkg, "table", "DarkHeader", "<w:tblPr/><w:tblStylePr w:type='firstRow'><w:tcPr><w:shd w:val='clear' w:color='auto' w:fill='000000'/></w:tcPr></w:tblStylePr>");
		// a dark grey fill for every cell, and the header's text in the same grey
		style(pkg, "table", "InkHeader", "<w:tblPr/><w:tcPr><w:shd w:val='clear' w:color='auto' w:fill='202020'/></w:tcPr>"
				+ "<w:tblStylePr w:type='firstRow'><w:rPr><w:color w:val='202020'/></w:rPr></w:tblStylePr>");
		assertEquals(list("HEADER_DARK", "HEADER_INK"), excerpts(Inspect.of(pkg), InspectFinding.TEXT_NEAR_BACKGROUND));
	}

	/**
	 * A theme colour is the colour Word draws, not the value written beside it (CR-034): text in {@code background1}
	 * whose stale {@code w:val} says black is white on the white page; a shading's {@code w:themeFill} the same.
	 */
	@Test
	public void aThemeColourIsTheColourDrawn() throws Exception {
		Doc d = new Doc();
		d.p(r("<w:color w:val='000000' w:themeColor='background1'/>", "THEME_WHITE"));
		d.p(r("<w:color w:val='FFFFFF'/><w:shd w:val='clear' w:color='auto' w:fill='000000' w:themeFill='background1'/>", "THEME_FILL"));
		d.p(r("<w:color w:val='FFFFFF' w:themeColor='text1'/>", "THEME_BLACK"));
		Inspection i = Inspect.of(d.done());
		assertEquals(list("THEME_WHITE", "THEME_FILL"), excerpts(i, InspectFinding.TEXT_NEAR_BACKGROUND));
	}
}
