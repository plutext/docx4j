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
package org.docx4j.model.datastorage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.customXmlProperties.DatastoreItem;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.junit.Test;
import org.xml.sax.InputSource;

/**
 * A bound text control whose content is more than one paragraph, a table or a cell, bound by each binder: the
 * value is written into one paragraph (in one cell, one table) with the first one's properties; one round a row is left.  Before
 * 17.3.10 the table and row forms read the cell's w:tcPr from a w:trPr, where none is, so the cell lost it; and the
 * paragraph's (and the row's, and the table's) properties were copied from every one there was, so a w:p could hold
 * two w:pPr.  Found by the Python port (its CR-049).
 */
public class BoundControlShapesTest {

	private static final String IMPLEMENTATION = "docx4j.model.datastorage.BindingHandler.Implementation";
	private static final String ITEM_ID = "{A1B2C3D4-0000-4000-8000-000000000049}";
	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:w15=\"http://schemas.microsoft.com/office/word/2012/wordml\"";

	private static String sdtPr(String alias, boolean w15) {
		String binding = "dataBinding w:xpath=\"/root/v\" w:storeItemID=\"" + ITEM_ID + "\"/>";
		return "<w:sdtPr><w:alias w:val=\"" + alias + "\"/><w:id w:val=\"" + Math.abs(alias.hashCode()) + "\"/>"
				+ (w15 ? "<w15:" + binding : "<w:" + binding) + "<w:text/></w:sdtPr>";
	}

	private static String para(String jc, String text) {
		return "<w:p><w:pPr><w:jc w:val=\"" + jc + "\"/></w:pPr><w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	/** A cell of two paragraphs, its first centred, its second right-aligned. */
	private static String cell(int width) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"" + width + "\" w:type=\"dxa\"/><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"FFFF00\"/>"
				+ "</w:tcPr>" + para("center", "STALE") + para("right", "OLD") + "</w:tc>";
	}

	private static String row(int height, int width) {
		return "<w:tr><w:trPr><w:trHeight w:val=\"" + height + "\"/></w:trPr>" + cell(width) + cell(width + 1) + "</w:tr>";
	}

	private static final String TBL_PR = "<w:tblPr><w:tblW w:w=\"6000\" w:type=\"dxa\"/></w:tblPr>"
			+ "<w:tblGrid><w:gridCol w:w=\"3000\"/><w:gridCol w:w=\"3000\"/></w:tblGrid>";

	private static String body(boolean w15) {
		String suffix = w15 ? "15" : "";
		return "<w:p/>"
				// a block-level control of two paragraphs
				+ "<w:sdt>" + sdtPr("Para" + suffix, w15) + "<w:sdtContent>" + para("center", "STALE") + para("right", "OLD")
				+ "</w:sdtContent></w:sdt>"
				// a block-level control of a table of two rows
				+ "<w:sdt>" + sdtPr("Table" + suffix, w15) + "<w:sdtContent><w:tbl>" + TBL_PR + row(400, 3000) + row(401, 3002)
				+ "</w:tbl></w:sdtContent></w:sdt><w:p/>"
				// a row-level control
				+ "<w:tbl>" + TBL_PR + "<w:sdt>" + sdtPr("Row" + suffix, w15) + "<w:sdtContent>" + row(500, 2500)
				+ "</w:sdtContent></w:sdt></w:tbl><w:p/>"
				// a cell-level control
				+ "<w:tbl>" + TBL_PR + "<w:tr><w:sdt>" + sdtPr("Cell" + suffix, w15) + "<w:sdtContent>" + cell(2000)
				+ "</w:sdtContent></w:sdt>" + cell(4000) + "</w:tr></w:tbl><w:p/>";
	}

	private static WordprocessingMLPackage bound(String implementation, boolean w15) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString("<w:document " + W + "><w:body>" + body(w15)
				+ "</w:body></w:document>"));
		CustomXmlDataStoragePart cx = new CustomXmlDataStoragePart();
		CustomXmlDataStorage data = new CustomXmlDataStorageImpl();
		data.setDocument(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader("<root><v>NEW</v></root>"))));
		cx.setData(data);
		main.addTargetPart(cx);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart();
		DatastoreItem dsi = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		dsi.setItemID(ITEM_ID);
		props.setJaxbElement(dsi);
		cx.addTargetPart(props);
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
		// bind.xslt is BindingTraverserXSLT's; the default since 17.0.4 is BindingTraverserNonXSLT
		String before = Docx4jProperties.getProperty(IMPLEMENTATION, "BindingTraverserNonXSLT");
		Docx4jProperties.setProperty(IMPLEMENTATION, implementation);
		try {
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
		} finally {
			Docx4jProperties.setProperty(IMPLEMENTATION, before);
		}
		return pkg;
	}

	/** The control's content, by its alias. */
	private static String content(String xml, String alias) {
		Matcher m = Pattern.compile("<w:alias w:val=\"" + alias + "\"/>.*?<w:sdtContent>(.*?)</w:sdtContent>", Pattern.DOTALL)
				.matcher(xml);
		assertTrue("control " + alias + " in " + xml, m.find());
		return m.group(1);
	}

	private static int count(String s, String of) {
		int n = 0;
		for (int i = s.indexOf(of); i >= 0; i = s.indexOf(of, i + 1)) n++;
		return n;
	}

	/** One paragraph holding the value, with the first paragraph's properties only. */
	private static void oneParagraph(String alias, String content) {
		assertEquals(alias + ": one paragraph: " + content, 1, count(content, "<w:p>") + count(content, "<w:p "));
		assertEquals(alias + ": one w:pPr: " + content, 1, count(content, "<w:pPr>"));
		assertTrue(alias + ": the first paragraph's: " + content, content.contains("<w:jc w:val=\"center\"/>"));
		assertFalse(alias + ": not the second's: " + content, content.contains("<w:jc w:val=\"right\"/>"));
		assertTrue(alias + ": the value: " + content, content.contains(">NEW</w:t>"));
		assertFalse(alias + ": not the old text: " + content, content.contains("STALE") || content.contains("OLD"));
	}

	/** One cell, with the first cell's w:tcPr. */
	private static void oneCell(String alias, String content, int width) {
		assertEquals(alias + ": one cell: " + content, 1, count(content, "<w:tc>"));
		assertEquals(alias + ": one w:tcPr: " + content, 1, count(content, "<w:tcPr>"));
		assertTrue(alias + ": the first cell's width: " + content, content.contains("<w:tcW w:w=\"" + width + "\" w:type=\"dxa\"/>"));
		assertTrue(alias + ": and shading: " + content, content.contains("w:fill=\"FFFF00\""));
	}

	/** One row, with the first row's w:trPr. */
	private static void oneRow(String alias, String content, int height) {
		assertEquals(alias + ": one row: " + content, 1, count(content, "<w:tr>"));
		assertEquals(alias + ": one w:trPr: " + content, 1, count(content, "<w:trPr>"));
		assertTrue(alias + ": the first row's height: " + content, content.contains("<w:trHeight w:val=\"" + height + "\"/>"));
	}

	private static void check(String implementation, boolean w15) throws Exception {
		String suffix = w15 ? "15" : "";
		String xml = XmlUtils.marshaltoString(bound(implementation, w15).getMainDocumentPart().getJaxbElement(), true, false);

		oneParagraph("Para" + suffix, content(xml, "Para" + suffix));

		String table = content(xml, "Table" + suffix);
		assertEquals("one table: " + table, 1, count(table, "<w:tbl>"));
		assertEquals("one w:tblPr: " + table, 1, count(table, "<w:tblPr>"));
		assertEquals("one w:tblGrid: " + table, 1, count(table, "<w:tblGrid>"));
		oneRow("Table" + suffix, table, 400);
		oneCell("Table" + suffix, table, 3000);
		oneParagraph("Table" + suffix, table);

		// a control round a row is left as it is, since Word can't read one without repairing it (CR-106)
		String row = content(xml, "Row" + suffix);
		assertEquals("Row" + suffix + ": both cells: " + row, 2, count(row, "<w:tc>"));
		assertTrue("Row" + suffix + ": their text: " + row, row.contains("STALE") && row.contains("OLD") && !row.contains("NEW"));

		String cell = content(xml, "Cell" + suffix);
		oneCell("Cell" + suffix, cell, 2000);
		oneParagraph("Cell" + suffix, cell);
	}

	@Test
	public void xsltDataBinding() throws Exception {
		check("BindingTraverserXSLT", false);
	}

	@Test
	public void xsltW15DataBinding() throws Exception {
		check("BindingTraverserXSLT", true);
	}

	/**
	 * The default binder writes what bind.xslt writes.  Until 17.3.10 it kept a control's later blocks after the
	 * value: a block control of two paragraphs came out with both, the second unchanged, and Word won't open a
	 * document whose bound block control holds more than one paragraph (Jason's runs of 2026-10-23; core-ts's check 56).
	 */
	@Test
	public void nonXsltDataBinding() throws Exception {
		check("BindingTraverserNonXSLT", false);
	}

	@Test
	public void nonXsltW15DataBinding() throws Exception {
		check("BindingTraverserNonXSLT", true);
	}

	@Test
	public void staxDataBinding() throws Exception {
		check("BindingTraverserStAX", false);
	}
}
