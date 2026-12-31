/*
 *  Copyright 2027, Plutext Pty Ltd.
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
package org.docx4j.model.styles;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.model.PropertyResolver;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.wml.Style;
import org.docx4j.wml.Styles;
import org.docx4j.wml.TblPr;
import org.junit.Test;

/**
 * A table style added to a document which has no Normal Table doesn't bring it: Word would give every table with no style
 * its cell margins of 108 twips, where they are 10.
 */
public class ActivateTableStyleTest {

	private static final String W = " xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'";
	private static final String NORMAL = "<w:style w:type='paragraph' w:default='1' w:styleId='Normal'><w:name w:val='Normal'/></w:style>";
	private static final String NORMAL_TABLE = "<w:style w:type='table' w:default='1' w:styleId='TableNormal'><w:name w:val='Normal Table'/></w:style>";

	private static WordprocessingMLPackage pkg(String styles) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		StyleDefinitionsPart part = pkg.getMainDocumentPart().getStyleDefinitionsPart();
		part.setJaxbElement((Styles) XmlUtils.unmarshalString("<w:styles" + W + ">" + styles + "</w:styles>"));
		pkg.getMainDocumentPart().getPropertyResolver().refresh();
		return pkg;
	}

	private static PropertyResolver resolver(WordprocessingMLPackage pkg) throws Exception {
		return pkg.getMainDocumentPart().getPropertyResolver();
	}

	/** The left cell margin of a table with this style, or with none. */
	private static int margin(WordprocessingMLPackage pkg, String styleId) throws Exception {
		TblPr tblPr = (TblPr) XmlUtils.unmarshalString("<w:tblPr" + W + ">" + (styleId == null ? "" : "<w:tblStyle w:val='" + styleId + "'/>")
				+ "</w:tblPr>", org.docx4j.jaxb.Context.jc, TblPr.class);
		return resolver(pkg).getEffectiveTableStyle(tblPr).getTblPr().getTblCellMar().getLeft().getW().intValue();
	}

	private static Style style(WordprocessingMLPackage pkg, String id) throws Exception {
		return pkg.getMainDocumentPart().getStyleDefinitionsPart().getStyleById(id);
	}

	private static List<String> tableStyles(WordprocessingMLPackage pkg) throws Exception {
		List<String> ids = new ArrayList<String>();
		for (Style s : pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle()) if ("table".equals(s.getType())) ids.add(s.getStyleId());
		return ids;
	}

	@Test
	public void otherTablesKeepTheirMargins() throws Exception {
		WordprocessingMLPackage pkg = pkg(NORMAL);
		assertEquals(10, margin(pkg, null));
		assertTrue(resolver(pkg).activateStyle("TableGrid"));
		assertEquals(Arrays.asList("TableGrid"), tableStyles(pkg));
		assertNull(style(pkg, "TableGrid").getBasedOn());
		assertEquals("no style", 10, margin(pkg, null));
		assertEquals("the style's own", 108, margin(pkg, "TableGrid"));
		// docx4j's own definition, which every document shares, isn't changed
		assertEquals("TableNormal", StyleDefinitionsPart.getKnownStyles().get("TableGrid").getBasedOn().getVal());
	}

	@Test
	public void withNormalTableItIsBasedOnThat() throws Exception {
		WordprocessingMLPackage pkg = pkg(NORMAL + NORMAL_TABLE);
		assertTrue(resolver(pkg).activateStyle("TableGrid"));
		assertEquals("TableNormal", style(pkg, "TableGrid").getBasedOn().getVal());
		assertNull(style(pkg, "TableGrid").getTblPr().getTblCellMar());
		assertEquals(108, margin(pkg, null));
		assertEquals(108, margin(pkg, "TableGrid"));
	}

	@Test
	public void aTableStyleOfTheCallersOwn() throws Exception {
		String mine = "<w:style" + W + " w:type='table' w:customStyle='1' w:styleId='Mine'><w:name w:val='Mine'/><w:basedOn w:val='TableNormal'/>%s</w:style>";
		WordprocessingMLPackage pkg = pkg(NORMAL);
		assertTrue(resolver(pkg).activateStyle((Style) XmlUtils.unmarshalString(String.format(mine, ""))));
		assertEquals(Arrays.asList("Mine"), tableStyles(pkg));
		assertEquals(10, margin(pkg, null));
		assertEquals(108, margin(pkg, "Mine"));

		pkg = pkg(NORMAL);
		assertTrue(resolver(pkg).activateStyle((Style) XmlUtils.unmarshalString(String.format(mine,
				"<w:tblPr><w:tblCellMar><w:left w:w='50' w:type='dxa'/><w:right w:w='50' w:type='dxa'/></w:tblCellMar></w:tblPr>"))));
		assertEquals("the margins it states", 50, margin(pkg, "Mine"));
	}

	@Test
	public void normalTableWhenAskedForByName() throws Exception {
		WordprocessingMLPackage pkg = pkg(NORMAL);
		assertTrue(resolver(pkg).activateStyle("TableNormal"));
		assertEquals(Arrays.asList("TableNormal"), tableStyles(pkg));
		assertEquals(108, margin(pkg, null));
	}
}
