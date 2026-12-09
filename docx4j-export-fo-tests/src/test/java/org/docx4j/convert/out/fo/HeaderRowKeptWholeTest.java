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

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Tbl;
import org.junit.After;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * A repeated header row is kept whole, as w:cantSplit keeps a row, because Word never divides one
 * ({@link TableWriter#HEADER_ROW_KEPT_WHOLE}, 17.3.9; gold-w16's table-header-row-at-foot, gold-w13's 5fbd8a7228).
 */
public class HeaderRowKeptWholeTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	@After
	public void restore() {
		Docx4jProperties.setProperty(TableWriter.HEADER_ROW_KEPT_WHOLE, "true");
	}

	/** keep-together.within-page of each fo:table-row, header rows first, by the path given */
	private static List<String> rowKeeps(int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		String p = "<w:p><w:r><w:t>%s</w:t></w:r></w:p>";
		String tc = "<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>%s</w:tc>";
		String header = "<w:tr><w:trPr><w:tblHeader/></w:trPr>"
				+ String.format(tc, String.format(p, "header line 1") + String.format(p, "header line 2")
						+ String.format(p, "header line 3"))
				+ String.format(tc, String.format(p, "header")) + "</w:tr>";
		StringBuilder rows = new StringBuilder(header);
		for (int r = 1; r <= 2; r++) {
			rows.append("<w:tr>").append(String.format(tc, String.format(p, "row " + r)))
					.append(String.format(tc, String.format(p, "r" + r))).append("</w:tr>");
		}
		Tbl tbl = (Tbl) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:tbl xmlns:w=\"" + W + "\"><w:tblPr>"
				+ "<w:tblW w:w=\"9026\" w:type=\"dxa\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"4513\"/>"
				+ "<w:gridCol w:w=\"4513\"/></w:tblGrid>" + rows + "</w:tbl>"));
		pkg.getMainDocumentPart().getContent().add(tbl);
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		Element root = XmlUtils.getNewDocumentBuilder()
				.parse(new java.io.ByteArrayInputStream(baos.toByteArray())).getDocumentElement();
		List<String> keeps = new ArrayList<>();
		for (String part : new String[] { "table-header", "table-body" }) {
			NodeList containers = root.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", part);
			for (int c = 0; c < containers.getLength(); c++) {
				NodeList trs = ((Element) containers.item(c)).getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "table-row");
				for (int i = 0; i < trs.getLength(); i++) {
					keeps.add(part + ":" + ((Element) trs.item(i)).getAttribute("keep-together.within-page"));
				}
			}
		}
		return keeps;
	}

	@Test
	public void headerRowKeptWholeVisitor() throws Exception {
		assertEquals("[table-header:always, table-body:, table-body:]", rowKeeps(Docx4J.FLAG_EXPORT_PREFER_NONXSL).toString());
	}

	@Test
	public void headerRowKeptWholeXslt() throws Exception {
		assertEquals("[table-header:always, table-body:, table-body:]", rowKeeps(Docx4J.FLAG_EXPORT_PREFER_XSL).toString());
	}

	@Test
	public void propertyOffLeavesItUnkept() throws Exception {
		Docx4jProperties.setProperty(TableWriter.HEADER_ROW_KEPT_WHOLE, "false");
		assertEquals("[table-header:, table-body:, table-body:]", rowKeeps(Docx4J.FLAG_EXPORT_PREFER_NONXSL).toString());
	}
}
