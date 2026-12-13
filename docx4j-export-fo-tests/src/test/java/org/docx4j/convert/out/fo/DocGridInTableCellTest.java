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
import org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart;
import org.docx4j.wml.CTSettings;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * The section's line grid in a table cell: a cell's paragraphs are set on the grid where the document says
 * {@code w:compat/w:adjustLineHeightInTable}, as Word sets them, and not otherwise.  Seen on corpus ndb 2cf5d3545b
 * (a one-page form of tables, {@code w:docGrid w:type="linesAndChars" w:linePitch="398"}, with the setting): Word's
 * cell lines are 19.92 apart, and with the cells left off the grid the page's last line was 102 pt above Word's
 * (gate x746).  The body's paragraphs are on the grid either way ({@link DocGridAndLineUnitsPdfTest}).
 */
public class DocGridInTableCellTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";

	/** A grid of 30 pt lines: taller than any line of the default text */
	private static double[] lineHeights(boolean adjustInTable, int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body><w:p><w:r><w:t>in the body</w:t></w:r></w:p>"
				+ "<w:tbl><w:tblPr><w:tblW w:w=\"5000\" w:type=\"dxa\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"5000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"5000\" w:type=\"dxa\"/></w:tcPr>"
				+ "<w:p><w:r><w:t>in the cell</w:t></w:r></w:p></w:tc></w:tr></w:tbl><w:p/>"
				+ "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/>"
				+ "<w:docGrid w:type=\"lines\" w:linePitch=\"600\"/></w:sectPr></w:body></w:document>"));
		DocumentSettingsPart settings = new DocumentSettingsPart();
		settings.setJaxbElement((CTSettings) XmlUtils.unmarshalString("<w:settings " + W + "><w:compat>"
				+ (adjustInTable ? "<w:adjustLineHeightInTable/>" : "")
				+ "<w:compatSetting w:name=\"compatibilityMode\" w:uri=\"http://schemas.microsoft.com/office/word\" w:val=\"15\"/>"
				+ "</w:compat></w:settings>", org.docx4j.jaxb.Context.jc, CTSettings.class));
		pkg.getMainDocumentPart().addTargetPart(settings);

		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		org.w3c.dom.Document doc = XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
		double[] heights = new double[2];
		NodeList blocks = doc.getElementsByTagNameNS(FO, "block");
		for (int i = 0; i < blocks.getLength(); i++) {
			Element b = (Element) blocks.item(i);
			String lh = b.getAttribute("line-height");
			if (!lh.endsWith("pt") || b.getElementsByTagNameNS(FO, "block").getLength() > 0) continue;
			double pt = Double.parseDouble(lh.substring(0, lh.length() - 2));
			if (b.getTextContent().contains("in the body")) heights[0] = pt;
			if (b.getTextContent().contains("in the cell")) heights[1] = pt;
		}
		return heights;
	}

	@Test
	public void cellsAreOnTheGridUnderAdjustLineHeightInTable() throws Exception {
		for (int flags : new int[] { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			double[] with = lineHeights(true, flags);
			assertTrue("the body's line is a grid line (times its multiple): " + with[0], with[0] >= 30);
			assertEquals("the cell's line is the body's", with[0], with[1], 0.01);
			double[] without = lineHeights(false, flags);
			assertEquals("the body's line is on the grid either way", with[0], without[0], 0.01);
			assertTrue("without the setting the cell's line is its text's: " + without[1], without[1] > 0 && without[1] < 30);
		}
	}
}
