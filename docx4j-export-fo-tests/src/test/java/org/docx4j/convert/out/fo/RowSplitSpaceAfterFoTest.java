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
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * At a table row split Word counts the space after of the last paragraph it keeps on the page, as at the cell's own
 * foot; in the body it does not (bridge round gold-w25: in a cell, modes 15 and 14, a line whose box fits but whose
 * 10pt after does not goes on with the row; in the body it stays).  So every paragraph in a cell keeps its space after
 * at a break ({@code WordLayoutFixups.retainSpaceAfterAtRowSplits}); the body's are left to FOP's default.
 */
public class RowSplitSpaceAfterFoTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final int[] ROUTES = { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL };

	private static String para(String text) {
		return "<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"200\" w:line=\"300\" w:lineRule=\"exact\"/></w:pPr>"
				+ "<w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static org.w3c.dom.Document fo(int flags) throws Exception {
		String cell = para("cell one") + para("cell two") + para("cell three");
		String body = para("body one") + para("body two")
				+ "<w:tbl><w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"9026\"/></w:tblGrid><w:tr><w:tc><w:tcPr><w:tcW w:w=\"9026\" w:type=\"dxa\"/>"
				+ "</w:tcPr>" + cell + "</w:tc></w:tr></w:tbl>" + para("body after");
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/></w:sectPr></w:body></w:document>"));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	private static boolean inCell(Element el) {
		for (Node n = el.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			if (FO.equals(n.getNamespaceURI()) && "table-cell".equals(n.getLocalName())) return true;
		}
		return false;
	}

	@Test
	public void cellParagraphsKeepTheirSpaceAfterAtABreak() throws Exception {
		for (int flags : ROUTES) {
			NodeList blocks = fo(flags).getElementsByTagNameNS(FO, "block");
			int cell = 0, body = 0;
			for (int i = 0; i < blocks.getLength(); i++) {
				Element b = (Element) blocks.item(i);
				String text = b.getTextContent().trim();
				if (!text.startsWith("cell ") && !text.startsWith("body ")) continue;
				if (b.getElementsByTagNameNS(FO, "block").getLength() > 0) continue; // a wrapper
				if (inCell(b)) {
					assertEquals(flags + " " + text, "retain", b.getAttribute("space-after.conditionality"));
					cell++;
				} else {
					assertTrue(flags + " " + text + ": the body's left to FOP's default",
							!"retain".equals(b.getAttribute("space-after.conditionality")));
					body++;
				}
			}
			assertEquals(3, cell);
			assertEquals(3, body);
		}
	}
}
