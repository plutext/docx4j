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

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * A paragraph's and a table's border of several lines take the width of all of them in PDF output (17.3.8): Word draws
 * a double border at w:sz 6 as two 0.75pt lines with 0.75pt between (Word round bdrml1), where docx4j gave the whole
 * border 0.72pt and moved every line after it up.
 */
public class MultiLineBorderTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final int[] FLAGS = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static String sides(String val, int sz, int space, String... names) {
		StringBuilder sb = new StringBuilder();
		for (String n : names) {
			sb.append("<w:" + n + " w:val=\"" + val + "\" w:sz=\"" + sz + "\" w:space=\"" + space + "\" w:color=\"000000\"/>");
		}
		return sb.toString();
	}

	private static WordprocessingMLPackage pkg() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>"
				+ "<w:p><w:pPr><w:pBdr>" + sides("double", 6, 1, "top", "left", "bottom", "right") + "</w:pBdr></w:pPr>"
				+ "<w:r><w:t>boxed</w:t></w:r></w:p>"
				+ "<w:tbl><w:tblPr><w:tblW w:w=\"4800\" w:type=\"dxa\"/><w:tblBorders>"
				+ sides("thickThinSmallGap", 24, 0, "top", "left", "bottom", "right") + sides("double", 6, 0, "insideH")
				+ "</w:tblBorders><w:tblLayout w:type=\"fixed\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"4800\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"4800\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>cell one</w:t></w:r></w:p></w:tc></w:tr>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"4800\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>cell two</w:t></w:r></w:p></w:tc></w:tr>"
				+ "</w:tbl><w:p/></w:body></w:document>"));
		return pkg;
	}

	private static org.w3c.dom.Document fo(WordprocessingMLPackage pkg, int flags) throws Exception {
		org.docx4j.convert.out.FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg);
		foSettings.setApacheFopMime(org.docx4j.convert.out.FOSettings.INTERNAL_FO_MIME);
		java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new java.io.ByteArrayInputStream(baos.toByteArray()));
	}

	/** The nearest ancestor-or-self of the text's element that states this attribute */
	private static Element carrying(org.w3c.dom.Document doc, String localName, String text, String attribute) {
		NodeList nl = doc.getElementsByTagNameNS(FO, localName);
		for (int i = 0; i < nl.getLength(); i++) {
			Element e = (Element) nl.item(i);
			if (e.getTextContent().contains(text) && e.hasAttribute(attribute)) return e;
		}
		return null;
	}

	@Test
	public void aDoubleBorderedParagraphIsBoxedAtTheWholeWidth() throws Exception {
		for (int flags : FLAGS) {
			org.w3c.dom.Document doc = fo(pkg(), flags);
			Element box = carrying(doc, "block", "boxed", "border-top-width");
			assertNotNull("flags " + flags, box);
			assertEquals("flags " + flags, "double", box.getAttribute("border-top-style"));
			assertEquals("flags " + flags, "2.25pt", box.getAttribute("border-top-width"));
			assertEquals("flags " + flags, "2.25pt", box.getAttribute("border-left-width"));
		}
	}

	@Test
	public void aTablesBordersOfSeveralLinesTakeTheirWholeWidth() throws Exception {
		for (int flags : FLAGS) {
			org.w3c.dom.Document doc = fo(pkg(), flags);
			Element one = carrying(doc, "table-cell", "cell one", "border-top-width");
			Element two = carrying(doc, "table-cell", "cell two", "border-top-width");
			assertNotNull("flags " + flags, one);
			assertNotNull("flags " + flags, two);
			// thickThinSmallGap at sz 24: .75 + .75 + 3, drawn as two lines and a gap
			assertEquals("flags " + flags, "4.5pt", one.getAttribute("border-top-width"));
			assertEquals("flags " + flags, "double", one.getAttribute("border-top-style"));
			assertEquals("flags " + flags, "4.5pt", one.getAttribute("border-start-width").isEmpty()
					? one.getAttribute("border-left-width") : one.getAttribute("border-start-width"));
			// the inside border between the rows: double at sz 6
			assertEquals("flags " + flags, "2.25pt", one.getAttribute("border-bottom-width"));
			assertEquals("flags " + flags, "2.25pt", two.getAttribute("border-top-width"));
			assertTrue("flags " + flags, two.getAttribute("border-top-style").equals("double"));
		}
	}
}
