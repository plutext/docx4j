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
package org.docx4j.openpackaging.parts.WordprocessingML;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.docx4j.XmlUtils;
import org.docx4j.model.PropertyResolver;
import org.docx4j.openpackaging.packages.ProtectDocument;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.toc.TocStyles;
import org.docx4j.wml.Style;
import org.docx4j.wml.Styles;
import org.junit.Test;

/**
 * A default style with no {@code w:name}, or no {@code w:type}: both attributes are optional in CT_Style.  CR-089
 * round 9's AZ (a generator's package, its default table style nameless) was lost before the PDF conversion began:
 * {@code getDefaultStyle} built its debug message from the style's name whether or not debug was on, and threw from
 * {@code FOSettings.setOpcPackage}, through {@code MainDocumentPart.fontsInUse}, outside every guard.  Restricting
 * formatting ({@code ProtectDocument.restrictFormatting}) and a TOC's styles ({@code TocStyles}) read the name too.
 */
public class NamelessDefaultStyleTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static WordprocessingMLPackage withStyles(String styles) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getStyleDefinitionsPart()
			.setJaxbElement((Styles) XmlUtils.unmarshalString("<w:styles " + W + ">" + styles + "</w:styles>"));
		pkg.getMainDocumentPart().addParagraphOfText("text");
		return pkg;
	}

	/** AZ's shape: the default table style has an id and no name. */
	@Test public void defaultTableStyleWithNoName() throws Exception {
		WordprocessingMLPackage pkg = withStyles(
				"<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>"
				+ "<w:style w:type=\"table\" w:default=\"1\" w:styleId=\"TableNormal\"><w:tblPr/></w:style>");
		StyleDefinitionsPart sdp = pkg.getMainDocumentPart().getStyleDefinitionsPart();
		assertEquals("TableNormal", sdp.getDefaultTableStyle().getStyleId());
		assertNull(sdp.getDefaultTableStyle().getName());
		assertNotNull(pkg.getMainDocumentPart().fontsInUse()); // the path AZ was lost on
		assertNotNull(new PropertyResolver(pkg));
	}

	/** The same for the default paragraph style. */
	@Test public void defaultParagraphStyleWithNoName() throws Exception {
		WordprocessingMLPackage pkg = withStyles(
				"<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:rPr><w:sz w:val=\"28\"/></w:rPr></w:style>"
				+ "<w:style w:type=\"table\" w:default=\"1\" w:styleId=\"TableNormal\"><w:name w:val=\"Normal Table\"/></w:style>");
		StyleDefinitionsPart sdp = pkg.getMainDocumentPart().getStyleDefinitionsPart();
		assertEquals("Normal", sdp.getDefaultParagraphStyle().getStyleId());
		assertNotNull(pkg.getMainDocumentPart().fontsInUse());
		assertEquals(28, new PropertyResolver(pkg).getEffectiveRPr("Normal").getSz().getVal().intValue());
	}

	/**
	 * A default style with no w:type is not taken as the default table style, and doesn't stop the search: the table
	 * style after it is found (getDefaultStyle read the type unguarded too).
	 */
	@Test public void defaultStyleWithNoType() throws Exception {
		WordprocessingMLPackage pkg = withStyles(
				"<w:style w:default=\"1\" w:styleId=\"Untyped\"/>"
				+ "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>"
				+ "<w:style w:type=\"table\" w:default=\"1\" w:styleId=\"TableNormal\"/>");
		StyleDefinitionsPart sdp = pkg.getMainDocumentPart().getStyleDefinitionsPart();
		assertEquals("TableNormal", sdp.getDefaultTableStyle().getStyleId());
		assertEquals("Normal", sdp.getDefaultParagraphStyle().getStyleId());
		assertTrue(pkg.getMainDocumentPart().fontsInUse() != null);
	}

	/**
	 * Restricting formatting to named styles: the default paragraph style is kept though it has no name (Normal is
	 * always allowed); a nameless style the document uses is kept and locked; an unused one is removed.
	 */
	@Test public void restrictFormattingWithNamelessStyles() throws Exception {
		WordprocessingMLPackage pkg = withStyles(
				"<w:latentStyles><w:lsdException w:name=\"Normal\"/><w:lsdException w:name=\"heading 1\"/></w:latentStyles>"
				+ "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"/>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"Heading1\"><w:name w:val=\"heading 1\"/></w:style>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"Used\"/>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"Unused\"/>");
		pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(
				"<w:p " + W + "><w:pPr><w:pStyle w:val=\"Used\"/></w:pPr><w:r><w:t>used</w:t></w:r></w:p>"));
		List<String> allowed = new ArrayList<>(Arrays.asList("heading 1"));
		new ProtectDocument(pkg).restrictFormatting(allowed, false, false, false, false);
		List<Style> styles = pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle();
		assertEquals(Arrays.asList("Normal", "Heading1", "Used"),
				styles.stream().map(Style::getStyleId).collect(Collectors.toList()));
		assertTrue(styles.get(2).getLocked() != null && styles.get(2).getLocked().isVal());
	}

	/** A TOC's styles where the default paragraph style has no name: toc 1 to 9 are added as usual. */
	@Test public void tocStylesWithANamelessDefaultParagraphStyle() throws Exception {
		WordprocessingMLPackage pkg = withStyles("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"/>");
		assertNotNull(TocStyles.getTocStyles(pkg.getMainDocumentPart()));
		assertNotNull(pkg.getMainDocumentPart().getStyleDefinitionsPart().getIDForStyleName("toc 1"));
	}
}
