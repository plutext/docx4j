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
import static org.junit.Assert.assertNull;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Styles;
import org.junit.Test;

/**
 * StyleDefinitionsPart's style id and name lookups (getNameForStyleID, getIDForStyleName): the first style of an id,
 * or of a name, is the one found; two styles of the same name are no error (until 17.3.8 both lookups threw
 * IllegalArgumentException, "value already present").
 */
public class StyleNameIdTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static StyleDefinitionsPart stylesWith(String styles) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		StyleDefinitionsPart sdp = pkg.getMainDocumentPart().getStyleDefinitionsPart(true);
		Styles extra = (Styles) XmlUtils.unmarshalString("<w:styles " + W + ">" + styles + "</w:styles>");
		sdp.getJaxbElement().getStyle().addAll(extra.getStyle());
		return sdp;
	}

	@Test
	public void twoStylesOfOneName() throws Exception {
		StyleDefinitionsPart sdp = stylesWith(
				"<w:style w:type=\"paragraph\" w:styleId=\"A1\"><w:name w:val=\"Same\"/></w:style>"
				+ "<w:style w:type=\"character\" w:styleId=\"A2\"><w:name w:val=\"Same\"/></w:style>");
		assertEquals("Same", sdp.getNameForStyleID("A1"));
		assertEquals("Same", sdp.getNameForStyleID("A2"));
		assertEquals("A1", sdp.getIDForStyleName("Same"));
	}

	@Test
	public void twoStylesOfOneIdTheFirstIsFound() throws Exception {
		StyleDefinitionsPart sdp = stylesWith(
				"<w:style w:type=\"paragraph\" w:styleId=\"B\"><w:name w:val=\"First\"/></w:style>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"B\"><w:name w:val=\"Second\"/></w:style>");
		assertEquals("First", sdp.getNameForStyleID("B"));
		assertEquals("First", sdp.getStyleById("B").getName().getVal());
		assertEquals("B", sdp.getIDForStyleName("First"));
		assertEquals("B", sdp.getIDForStyleName("Second"));
	}

	@Test
	public void refreshedAfterAStyleIsAdded() throws Exception {
		StyleDefinitionsPart sdp = stylesWith("<w:style w:type=\"paragraph\" w:styleId=\"C\"><w:name w:val=\"Cee\"/></w:style>");
		assertNull(sdp.getIDForStyleName("Dee"));
		sdp.getJaxbElement().getStyle().addAll(((Styles) XmlUtils.unmarshalString("<w:styles " + W + ">"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"D\"><w:name w:val=\"Dee\"/></w:style></w:styles>")).getStyle());
		sdp.refreshNameIdBiMaps();
		assertEquals("D", sdp.getIDForStyleName("Dee"));
		assertEquals("Cee", sdp.getNameForStyleID("C"));
	}
}
