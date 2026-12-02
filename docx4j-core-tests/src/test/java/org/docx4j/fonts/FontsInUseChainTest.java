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
package org.docx4j.fonts;

import static org.junit.Assert.assertTrue;

import java.util.Set;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.BoundedRun;
import org.docx4j.wml.Document;
import org.docx4j.wml.Styles;
import org.junit.Test;

/**
 * MainDocumentPart.fontsInUse with a long w:basedOn chain whose every style is used: each style is read once, so the
 * time grows with the chain, not with its square.
 */
public class FontsInUseChainTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	@Test
	public void aLongChainOfUsedStyles() throws Exception {
		final int n = 20_000;
		StringBuilder st = new StringBuilder("<w:styles " + W + ">"
				+ "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>");
		StringBuilder body = new StringBuilder("<w:document " + W + "><w:body>");
		for (int i = 0; i < n; i++) {
			st.append("<w:style w:type=\"paragraph\" w:styleId=\"S").append(i).append("\"><w:name w:val=\"S").append(i)
					.append("\"/><w:basedOn w:val=\"").append(i == 0 ? "Normal" : "S" + (i - 1)).append("\"/>");
			if (i == 0) st.append("<w:rPr><w:rFonts w:ascii=\"Base Face\" w:hAnsi=\"Base Face\"/></w:rPr>");
			if (i == n - 1) st.append("<w:rPr><w:rFonts w:ascii=\"Top Face\" w:hAnsi=\"Top Face\"/></w:rPr>");
			st.append("</w:style>");
			body.append("<w:p><w:pPr><w:pStyle w:val=\"S").append(i).append("\"/></w:pPr><w:r><w:t>p</w:t></w:r></w:p>");
		}
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getStyleDefinitionsPart(true).setJaxbElement(
				(Styles) XmlUtils.unmarshalString(st.append("</w:styles>").toString()));
		pkg.getMainDocumentPart().setJaxbElement(
				(Document) XmlUtils.unmarshalString(body.append("</w:body></w:document>").toString()));

		Set<String> fonts = BoundedRun.completes("fontsInUse", () -> pkg.getMainDocumentPart().fontsInUse(), 30_000);
		assertTrue(fonts.toString(), fonts.contains("Base Face"));
		assertTrue(fonts.toString(), fonts.contains("Top Face"));
	}
}
