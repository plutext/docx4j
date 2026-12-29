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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.customXmlProperties.DatastoreItem;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.opendope.XPathsPart;
import org.junit.Test;
import org.opendope.xpaths.Xpaths;

/**
 * A control bound by its tag to XHTML or to a Word document, round a table cell or a row. Until 17.3.10 binding failed for
 * the whole document, with the default binder where the XHTML round a cell was empty, and with bind.xslt where it wasn't;
 * round a row it failed, or (StAX) lost the row, which is now left as it is. The XHTML is imported as an altChunk here, since
 * ImportXHTML isn't on this module's class path. Found by docx4j-core-ts.
 */
public class TagBoundCellAndRowTest {

	private static final String IMPLEMENTATION = "docx4j.model.datastorage.BindingHandler.Implementation";
	private static final String[] BINDERS = { "BindingTraverserXSLT", "BindingTraverserNonXSLT", "BindingTraverserStAX" };
	private static final String DATA = "{A1B2C3D4-0000-4000-8000-000000000060}";
	private static final String XPATHS = "{A1B2C3D4-0000-4000-8000-000000000061}";
	private static final String XHTML = "od:xpath=x1&amp;od:ContentType=application/xhtml+xml";
	private static final String WORD = "od:xpath=x1&amp;od:progid=Word.Document";

	private static String cell(String text) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"FFFF00\"/></w:tcPr>"
				+ "<w:p><w:r><w:t>" + text + "</w:t></w:r></w:p></w:tc>";
	}

	private static String control(String tag, String content) {
		return "<w:sdt><w:sdtPr><w:alias w:val=\"Remarks\"/><w:tag w:val=\"" + tag + "\"/><w:id w:val=\"7001\"/></w:sdtPr><w:sdtContent>"
				+ content + "</w:sdtContent></w:sdt>";
	}

	private static final String TBL = "<w:tbl><w:tblPr><w:tblW w:w=\"6000\" w:type=\"dxa\"/></w:tblPr>"
			+ "<w:tblGrid><w:gridCol w:w=\"3000\"/><w:gridCol w:w=\"3000\"/></w:tblGrid>";

	private static String roundCells(String tag, String cells) {
		return TBL + "<w:tr>" + control(tag, cells) + cell("NEXT") + "</w:tr></w:tbl>";
	}

	private static String roundRow(String tag) {
		return TBL + "<w:tr>" + cell("A") + cell("B") + "</w:tr>" + control(tag, "<w:tr>" + cell("OLD1") + cell("OLD2") + "</w:tr>") + "</w:tbl>";
	}

	private static CustomXmlDataStoragePropertiesPart props(String name, String id) throws Exception {
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart(new PartName(name));
		DatastoreItem item = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		item.setItemID(id);
		props.setJaxbElement(item);
		return props;
	}

	private static WordprocessingMLPackage template(String table, String value) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" + table + "<w:p/></w:body></w:document>"));

		org.w3c.dom.Document data = XmlUtils.getNewDocumentBuilder().newDocument();
		data.appendChild(data.createElement("root")).appendChild(data.createElement("v")).setTextContent(value);
		CustomXmlDataStorage storage = new CustomXmlDataStorageImpl();
		storage.setDocument(data);
		CustomXmlDataStoragePart part = new CustomXmlDataStoragePart(new PartName("/customXml/item1.xml"));
		part.setData(storage);
		main.addTargetPart(part);
		part.addTargetPart(props("/customXml/itemProps1.xml", DATA));

		Xpaths.Xpath.DataBinding binding = new Xpaths.Xpath.DataBinding();
		binding.setXpath("/root[1]/v[1]");
		binding.setStoreItemID(DATA);
		Xpaths.Xpath xpath = new Xpaths.Xpath();
		xpath.setId("x1");
		xpath.setDataBinding(binding);
		Xpaths xpaths = new Xpaths();
		xpaths.getXpath().add(xpath);
		XPathsPart xpathsPart = new XPathsPart(new PartName("/customXml/item2.xml"));
		xpathsPart.setJaxbElement(xpaths);
		main.addTargetPart(xpathsPart);
		xpathsPart.addTargetPart(props("/customXml/itemProps2.xml", XPATHS));
		return reload(pkg);
	}

	private static WordprocessingMLPackage reload(WordprocessingMLPackage pkg) throws Exception {
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
	}

	/** Bound, saved and loaded again: the control's content. unmarshalled: whether the main part is, before binding. */
	private static String bound(String binder, String table, String value, boolean unmarshalled) throws Exception {
		WordprocessingMLPackage pkg = template(table, value);
		if (unmarshalled) pkg.getMainDocumentPart().getJaxbElement();
		String before = Docx4jProperties.getProperty(IMPLEMENTATION, "BindingTraverserNonXSLT");
		Docx4jProperties.setProperty(IMPLEMENTATION, binder);
		try {
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
		} finally {
			Docx4jProperties.setProperty(IMPLEMENTATION, before);
		}
		String xml = XmlUtils.marshaltoString(reload(pkg).getMainDocumentPart().getJaxbElement(), true, false);
		assertTrue(binder + ": the cell beside it: " + xml, xml.contains(">NEXT<"));
		Matcher m = Pattern.compile("<w:alias w:val=\"Remarks\"/>.*?<w:sdtContent>(.*?)</w:sdtContent>", Pattern.DOTALL).matcher(xml);
		assertTrue(xml, m.find());
		return m.group(1).replaceAll(">\\s+<", "><");
	}

	private static int count(String s, String of) {
		return s.split(Pattern.quote(of), -1).length - 1;
	}

	private static void oneCell(String message, String content) {
		assertEquals(message + ": " + content, 1, count(content, "<w:tc>"));
		assertTrue(message + ", its properties: " + content, content.startsWith("<w:tc><w:tcPr>") && content.contains("w:fill=\"FFFF00\""));
		assertFalse(message + ", not the old text: " + content, content.contains("OLD"));
	}

	/** An empty value gives the cell the placeholder. */
	@Test
	public void emptyXhtmlRoundACell() throws Exception {
		for (String binder : BINDERS) {
			for (boolean unmarshalled : new boolean[] { true, false }) {
				String content = bound(binder, roundCells(XHTML, cell("OLD1")), "", unmarshalled);
				oneCell(binder, content);
				assertEquals(binder + ", one paragraph: " + content, 1, count(content, "<w:p>") + count(content, "<w:p "));
				assertTrue(binder + ", the placeholder: " + content, content.contains("PlaceholderText"));
			}
		}
	}

	@Test
	public void roundACell() throws Exception {
		for (String binder : BINDERS) {
			for (String tag : new String[] { XHTML, WORD }) {
				for (boolean unmarshalled : new boolean[] { true, false }) {
					String content = bound(binder, roundCells(tag, cell("OLD1")), "<p>NEW</p>", unmarshalled);
					oneCell(binder + " " + tag, content);
					assertEquals(binder + " " + tag + ": " + content, 1, count(content, "<w:altChunk "));
				}
			}
		}
	}

	/** XHTML round several cells goes into the first; the others keep their text, with each binder. */
	@Test
	public void roundSeveralCells() throws Exception {
		for (String binder : BINDERS) {
			for (String value : new String[] { "", "<p>NEW</p>" }) {
				String content = bound(binder, roundCells(XHTML, cell("OLD1") + cell("OLD2")), value, true);
				assertEquals(binder + ": " + content, 2, count(content, "<w:tc>"));
				assertTrue(binder + ": " + content, content.contains(">OLD2<") && !content.contains(">OLD1<"));
			}
		}
	}

	/** Neither can take a row's place, so the row is left as it is, whatever the data, and the rest of the document is bound. */
	@Test
	public void roundARow() throws Exception {
		for (String binder : BINDERS) {
			for (String tag : new String[] { XHTML, WORD }) {
				for (String value : new String[] { "", "<p>NEW</p>" }) {
					for (boolean unmarshalled : new boolean[] { true, false }) {
						String content = bound(binder, roundRow(tag) + roundCells(tag, cell("OTHER")), value, unmarshalled);
						assertEquals(binder + " " + tag + ": " + content, 2, count(content, "<w:tc>"));
						assertTrue(binder + " " + tag + ": " + content, content.contains(">OLD1<") && content.contains(">OLD2<") && !content.contains("altChunk"));
					}
				}
			}
		}
	}

	/** Plain text linked by the tag alone: round one cell it is bound; round more than one value's place it is left (CR-106). */
	@Test
	public void plainText() throws Exception {
		String tag = "od:xpath=x1", tbl = TBL + "<w:tr>" + cell("OLD1") + cell("OLD2") + "</w:tr></w:tbl>";
		for (String binder : BINDERS) {
			String one = bound(binder, roundCells(tag, cell("OLD1")), "NEW", true);
			oneCell(binder, one);
			assertTrue(binder + ": " + one, one.contains(">NEW<"));
			String next = roundCells("some=tag", cell("x"));
			for (String shape : new String[] { roundRow(tag) + next, roundCells(tag, cell("OLD1") + cell("OLD2")), control(tag, tbl) + next }) {
				String content = bound(binder, shape, "NEW", true);
				assertTrue(binder + ": " + content, content.contains(">OLD1<") && content.contains(">OLD2<") && !content.contains(">NEW<"));
			}
			// a control inside it is bound
			String inner = "<w:sdt><w:sdtPr><w:tag w:val=\"od:xpath=x1\"/><w:id w:val=\"7002\"/></w:sdtPr><w:sdtContent><w:r><w:t>INNER</w:t></w:r></w:sdtContent></w:sdt>";
			String content = bound(binder, control(tag, "<w:p><w:r><w:t>LABEL</w:t></w:r>" + inner + "</w:p>") + next, "NEW", true);
			assertTrue(binder + ": " + content, content.contains(">LABEL<") && content.contains(">NEW<") && !content.contains(">INNER<"));
		}
	}
}
