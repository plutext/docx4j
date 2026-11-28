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
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * A table stating w:tblCellSpacing w:w="0" w:type="dxa" has its borders drawn separately, the table's and each cell's,
 * as Word draws them, and so does one on the rows alone (17.3.8, Word rounds bdrml1 ml03 and bdrcs1); with no
 * w:tblCellSpacing, or one of w:type auto, nil or pct at 0 or above, they collapse.
 */
public class ZeroCellSpacingTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final int[] FLAGS = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static String box(String val, int sz) {
		StringBuilder sb = new StringBuilder();
		for (String n : new String[] { "top", "left", "bottom", "right" }) {
			sb.append("<w:" + n + " w:val=\"" + val + "\" w:sz=\"" + sz + "\" w:space=\"0\" w:color=\"000000\"/>");
		}
		return sb.toString();
	}

	/** A one-row, two-cell table, inset sz 8 on the table and its cells; spacing the w:tblCellSpacing element or "" */
	private static WordprocessingMLPackage pkg(String spacing) throws Exception {
		return pkg(spacing, "");
	}

	/** rowSpacing: a w:tblCellSpacing for each row's w:trPr, or "" */
	private static WordprocessingMLPackage pkg(String spacing, String rowSpacing) throws Exception {
		String cell = "<w:tc><w:tcPr><w:tcW w:w=\"2400\" w:type=\"dxa\"/><w:tcBorders>" + box("inset", 8) + "</w:tcBorders></w:tcPr>"
				+ "<w:p><w:pPr><w:spacing w:after=\"0\"/></w:pPr><w:r><w:t>cell</w:t></w:r></w:p></w:tc>";
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>"
				+ "<w:tbl><w:tblPr><w:tblW w:w=\"4800\" w:type=\"dxa\"/>" + spacing + "<w:tblBorders>" + box("inset", 8)
				+ "</w:tblBorders><w:tblLayout w:type=\"fixed\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"2400\"/><w:gridCol w:w=\"2400\"/></w:tblGrid>"
				+ "<w:tr>" + (rowSpacing.isEmpty() ? "" : "<w:trPr>" + rowSpacing + "</w:trPr>") + cell + cell
				+ "</w:tr></w:tbl><w:p/></w:body></w:document>"));
		return pkg;
	}

	private static Element table(WordprocessingMLPackage pkg, int flags) throws Exception {
		org.docx4j.convert.out.FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg);
		foSettings.setApacheFopMime(org.docx4j.convert.out.FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		NodeList nl = XmlUtils.getNewDocumentBuilder().parse(new java.io.ByteArrayInputStream(baos.toByteArray()))
				.getElementsByTagNameNS(FO, "table");
		assertEquals(1, nl.getLength());
		return (Element) nl.item(0);
	}

	@Test
	public void zeroSpacingSeparatesTheBorders() throws Exception {
		for (int flags : FLAGS) {
			Element t = table(pkg("<w:tblCellSpacing w:w=\"0\" w:type=\"dxa\"/>"), flags);
			assertEquals("flags " + flags, "separate", t.getAttribute("border-collapse"));
			assertTrue("flags " + flags + ": " + t.getAttribute("border-separation"),
					t.getAttribute("border-separation").matches("0(\\.0+)?(mm|pt|in)?"));
		}
	}

	/** A 0 of no type is dxa (Word's save writes it so), and a 0 stated on the rows alone separates too (bdrcs1) */
	@Test
	public void noTypeAndRowsSeparateToo() throws Exception {
		for (int flags : FLAGS) {
			assertEquals("flags " + flags, "separate",
					table(pkg("<w:tblCellSpacing w:w=\"0\"/>"), flags).getAttribute("border-collapse"));
			assertEquals("flags " + flags, "separate",
					table(pkg("", "<w:tblCellSpacing w:w=\"0\" w:type=\"dxa\"/>"), flags).getAttribute("border-collapse"));
		}
	}

	@Test
	public void noSpacingCollapsesThem() throws Exception {
		for (int flags : FLAGS) {
			assertEquals("flags " + flags, "collapse", table(pkg(""), flags).getAttribute("border-collapse"));
			assertEquals("flags " + flags, "collapse",
					table(pkg("<w:tblCellSpacing w:w=\"0\" w:type=\"nil\"/>"), flags).getAttribute("border-collapse"));
			// a spacing of type auto, nil or pct is none, at 0 or above (Word round bdrcs1; corpus documents 12363, 10528)
			for (String type : new String[] { "auto", "nil", "pct" }) {
				for (String w : new String[] { "0", "15" }) {
					assertEquals("flags " + flags + " " + w + " " + type, "collapse", table(pkg(
							"<w:tblCellSpacing w:w=\"" + w + "\" w:type=\"" + type + "\"/>"), flags).getAttribute("border-collapse"));
				}
			}
		}
	}

	@Test
	public void htmlSeparatesThemToo() throws Exception {
		for (int flags : FLAGS) {
			HTMLSettings settings = Docx4J.createHTMLSettings();
			settings.setOpcPackage(pkg("<w:tblCellSpacing w:w=\"0\" w:type=\"dxa\"/>"));
			ByteArrayOutputStream os = new ByteArrayOutputStream();
			Docx4J.toHTML(settings, os, flags);
			String html = os.toString("UTF-8");
			int at = html.indexOf("<table");
			assertTrue("flags " + flags, at >= 0);
			String tag = html.substring(at, html.indexOf('>', at)).replace(" ", "");
			assertTrue("flags " + flags + ": " + tag, tag.contains("border-collapse:separate"));
		}
	}
}
