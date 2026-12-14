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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.fonts.Mapper;
import org.docx4j.fonts.PhysicalFont;
import org.docx4j.fonts.PhysicalFonts;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * The FO's line box for a font Word for Mac substitutes is the box of the face drawn, under the Mac target: a
 * document asking for Myriad Pro whose fontTable gives it {@code w:altName} Segoe UI is drawn by Word for Mac
 * (which has neither) in Arial, 12.65pt a line at 11pt, where docx4j wrote Segoe UI's 14.631pt box around the
 * Arimo it drew, and was 77pt down by the page's foot (bench convert_1000, 214f17788e).  Under the Windows
 * target the box stays Segoe UI's, which Word for Windows has and draws.
 *
 * @since 17.3.9
 */
public class SubstituteFaceLineBoxFoTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	/** Word for Mac's line pitch at 11pt, from its PDF; and Segoe UI's line, which docx4j wrote. */
	private static final double WORD_MAC_PITCH = 12.65, SEGOE_UI_PITCH = 14.631;

	private static WordprocessingMLPackage pkg() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		String p = "<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>"
				+ "<w:r><w:rPr><w:rFonts w:ascii=\"Myriad Pro\" w:hAnsi=\"Myriad Pro\"/><w:sz w:val=\"22\"/></w:rPr>"
				+ "<w:t>A line of text in a face neither Word for Mac nor this machine has.</w:t></w:r></w:p>";
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + p + p
				+ "<w:sectPr><w:pgSz w:w=\"12240\" w:h=\"15840\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/>"
				+ "</w:sectPr></w:body></w:document>"));
		// as the mapper leaves such a document on a Mac with Word's fonts: Myriad Pro drawn in what Segoe UI
		// maps to there (Arimo, Arial's metric clone), its line Segoe UI's by the altName
		Mapper mapper = pkg.getFontMapper();
		PhysicalFont arimo = PhysicalFonts.get("Arimo Regular");
		assertNotNull("Arimo Regular (docx4j-export-fo-fonts-croscore)", arimo);
		mapper.put("Myriad Pro", arimo);
		mapper.registerLineMetricsAlias("Myriad Pro", "Segoe UI");
		return pkg;
	}

	/** The docx4j:line-box of the first body block which has one. */
	private static double lineBox(String target, int flags) throws Exception {
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg());
		foSettings.setTarget(target);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		org.w3c.dom.Document fo = XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
		NodeList blocks = fo.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block");
		for (int i = 0; i < blocks.getLength(); i++) {
			Element block = (Element) blocks.item(i);
			String box = block.getAttributeNS("http://docx4j.org/fop/word-layout", "line-box");
			if (box.endsWith("pt") && block.getTextContent().startsWith("A line of text")) {
				assertTrue("drawn in Arimo: " + block.getAttribute("font-family"),
						block.getAttribute("font-family").startsWith("Arimo"));
				return Double.parseDouble(box.substring(0, box.length() - 2));
			}
		}
		throw new AssertionError("no block with a line box: " + baos.toString("UTF-8"));
	}

	private void check(int flags) throws Exception {
		assertEquals("Mac target: the drawn face's line, Word for Mac's", WORD_MAC_PITCH, lineBox("mac", flags), 0.05);
		assertEquals("Windows target: Segoe UI's line, as it was", SEGOE_UI_PITCH, lineBox("windows", flags), 0.05);
	}

	@Test
	public void visitorPathway() throws Exception {
		check(Docx4J.FLAG_NONE);
	}

	@Test
	public void xsltPathway() throws Exception {
		check(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}
}
