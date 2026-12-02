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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.docx4j.Docx4J;
import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.customXmlProperties.DatastoreItem;
import org.docx4j.model.datastorage.RemovalHandler.Quantifier;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.utils.BoundedRun;
import org.docx4j.wml.Tr;
import org.junit.Test;
import org.xml.sax.InputSource;

/**
 * A table row keeps its attributes (the rsids Word writes on it, its w14:paraId and w14:textId) through an OpenDoPE
 * bind and through the removal of content controls, as a paragraph keeps its own.  Until 17.3.8 the removal's
 * stylesheet wrote each row from a variable it had converted the row into, and the attributes were lost on the
 * way; a save then gave every such row a new w14:paraId, so a caller which addressed rows by that id lost them.
 * Rows which a bind repeats carry one id between them: the save leaves the first its id and gives the others new
 * ones, as it does for repeated paragraphs.
 */
public class OpenDoPERowAttributesTest {

	private static final String ITEM_ID = "{A1B2C3D4-0000-4000-8000-0000000000D7}";
	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\"";

	private static final String XPATHS = "<xpaths xmlns=\"http://opendope.org/xpaths\">"
			+ "<xpath id=\"xt\"><dataBinding xpath=\"count(/root[1]/x[1])&gt;0\" storeItemID=\"" + ITEM_ID + "\"/></xpath>"
			+ "<xpath id=\"items\"><dataBinding xpath=\"/root[1]/item\" storeItemID=\"" + ITEM_ID + "\"/></xpath>"
			+ "</xpaths>";
	private static final String CONDITIONS = "<conditions xmlns=\"http://opendope.org/conditions\">"
			+ "<condition id=\"t\"><xpathref id=\"xt\"/></condition></conditions>";
	private static final String DATA = "<root><x>1</x><item>i1</item><item>i2</item><item>i3</item></root>";

	private static final String TABLE_START = "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid>";

	/** A row with every attribute a row takes, its w14:paraId this one */
	private static String row(String paraId, String cells) {
		return "<w:tr w:rsidR=\"00A10001\" w:rsidRPr=\"00A10002\" w:rsidDel=\"00A10003\" w:rsidTr=\"00A10004\" w14:paraId=\"" + paraId
				+ "\" w14:textId=\"77777777\">" + cells + "</w:tr>";
	}

	private static String cell(String content) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"2000\" w:type=\"dxa\"/></w:tcPr>" + content + "</w:tc>";
	}

	private static String p(String text) {
		return "<w:p><w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static String sdt(String tag, int id, String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"" + tag + "\"/><w:id w:val=\"" + id + "\"/></w:sdtPr><w:sdtContent>" + content
				+ "</w:sdtContent></w:sdt>";
	}

	/**
	 * A table of three rows: one with a conditional paragraph in its cell; one whose cell is in a conditional
	 * control; and one in a repeat (three items in the data).
	 */
	private static final String TABLE = TABLE_START
			+ row("0A000001", cell(sdt("od:condition=t", 11, p("HOLDS")) + p("ONE")))
			+ row("0A000002", sdt("od:condition=t", 12, cell(p("TWO"))))
			+ sdt("od:repeat=items", 13, row("0A000003", cell(p("REPEATED"))))
			+ "</w:tbl>";

	private static CustomXmlDataStoragePart xmlPart(String name, String xml) throws Exception {
		CustomXmlDataStoragePart part = new CustomXmlDataStoragePart(new PartName(name));
		CustomXmlDataStorage data = new CustomXmlDataStorageImpl();
		data.setDocument(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(xml))));
		part.setData(data);
		return part;
	}

	private static WordprocessingMLPackage reloaded(WordprocessingMLPackage pkg) throws Exception {
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
	}

	/** The table in a document; with the data, the XPaths and the conditions where it is to be bound */
	private static WordprocessingMLPackage document(boolean withData) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + p("START") + TABLE + p("END") + "</w:body></w:document>"));
		if (!withData) return pkg;

		CustomXmlDataStoragePart data = xmlPart("/customXml/item1.xml", DATA);
		main.addTargetPart(data);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart(new PartName("/customXml/itemProps1.xml"));
		DatastoreItem dsi = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		dsi.setItemID(ITEM_ID);
		props.setJaxbElement(dsi);
		data.addTargetPart(props);
		main.addTargetPart(xmlPart("/customXml/item2.xml", XPATHS));
		main.addTargetPart(xmlPart("/customXml/item3.xml", CONDITIONS));

		WordprocessingMLPackage loaded = reloaded(pkg);
		assertNotNull("the conditions part is read as one", loaded.getMainDocumentPart().getConditionsPart());
		assertNotNull("the xpaths part is read as one", loaded.getMainDocumentPart().getXPathsPart());
		return loaded;
	}

	private static List<Tr> rows(WordprocessingMLPackage pkg) throws Exception {
		final List<Tr> rows = new ArrayList<Tr>();
		new TraversalUtil(pkg.getMainDocumentPart().getContent(), new TraversalUtil.CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				if (o instanceof Tr) rows.add((Tr) o);
				return null;
			}
		});
		return rows;
	}

	private static String text(Tr row) {
		return org.docx4j.TextUtils.getText(row);
	}

	/** Everything but the w14:paraId, which is each test's own business */
	private static void assertRsidsAndTextId(String what, Tr row) {
		assertEquals(what, "00A10001", row.getRsidR());
		assertEquals(what, "00A10002", row.getRsidRPr());
		assertEquals(what, "00A10003", row.getRsidDel());
		assertEquals(what, "00A10004", row.getRsidTr());
		assertEquals(what, "77777777", row.getTextId());
	}

	private static void bind(final WordprocessingMLPackage pkg, final int flags) throws Exception {
		BoundedRun.completes("bind", () -> {
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, flags);
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
	}

	// ------------------------------------------------------------------

	/** Content controls removed from a document, with no bind: each row has what it had */
	@Test
	public void removalAloneKeepsARowsAttributes() throws Exception {
		WordprocessingMLPackage pkg = document(false);
		new RemovalHandler().removeSDTs(pkg, Quantifier.ALL);
		String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
		assertFalse(xml, xml.contains("<w:sdt>"));

		List<Tr> rows = rows(pkg);
		assertEquals(xml, 3, rows.size());
		String[] ids = { "0A000001", "0A000002", "0A000003" };
		for (int i = 0; i < 3; i++) {
			assertRsidsAndTextId("row " + (i + 1), rows.get(i));
			assertEquals("row " + (i + 1), ids[i], rows.get(i).getParaId());
		}
	}

	/** A bind which keeps the controls (the integrity step among its steps): each row has what it had, the repeated ones too */
	@Test
	public void aBindKeepsARowsAttributes() throws Exception {
		WordprocessingMLPackage pkg = document(true);
		bind(pkg, Docx4J.FLAG_BIND_BIND_XML);

		List<Tr> rows = rows(pkg);
		assertEquals(5, rows.size());
		assertTrue(text(rows.get(0)).contains("HOLDS") && text(rows.get(0)).contains("ONE"));
		assertEquals("TWO", text(rows.get(1)));
		// the two the repeat added carry the template row's id until one of the bind's steps or a save gives them their own
		String[] ids = { "0A000001", "0A000002", "0A000003" };
		for (int i = 0; i < 5; i++) {
			assertRsidsAndTextId("row " + (i + 1), rows.get(i));
			if (i < 3) assertEquals("row " + (i + 1), ids[i], rows.get(i).getParaId());
			else assertNotNull("row " + (i + 1), rows.get(i).getParaId());
		}
	}

	/** A bind which removes the controls as well: the same */
	@Test
	public void aBindWhichRemovesTheControlsKeepsARowsAttributes() throws Exception {
		WordprocessingMLPackage pkg = document(true);
		bind(pkg, Docx4J.FLAG_BIND_BIND_XML | Docx4J.FLAG_BIND_REMOVE_SDT);
		String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
		assertFalse(xml, xml.contains("<w:sdt>"));

		List<Tr> rows = rows(pkg);
		assertEquals(xml, 5, rows.size());
		// the two the repeat added carry the template row's id until one of the bind's steps or a save gives them their own
		String[] ids = { "0A000001", "0A000002", "0A000003" };
		for (int i = 0; i < 5; i++) {
			assertRsidsAndTextId("row " + (i + 1), rows.get(i));
			if (i < 3) assertEquals("row " + (i + 1), ids[i], rows.get(i).getParaId());
			else assertNotNull("row " + (i + 1), rows.get(i).getParaId());
		}
	}

	/**
	 * Bound, the controls removed, and saved: the rows which weren't repeated have their ids; of the three the
	 * repeat made, the first has the template row's id and the others new ones, each row's id its own; and the
	 * rsids and the w14:textId are on all five.
	 */
	@Test
	public void afterASaveTheRepeatedRowsHaveIdsOfTheirOwn() throws Exception {
		WordprocessingMLPackage pkg = document(true);
		bind(pkg, Docx4J.FLAG_BIND_BIND_XML | Docx4J.FLAG_BIND_REMOVE_SDT);

		List<Tr> rows = rows(reloaded(pkg));
		assertEquals(5, rows.size());
		assertEquals("0A000001", rows.get(0).getParaId());
		assertEquals("0A000002", rows.get(1).getParaId());
		assertEquals("the first of the repeated rows keeps the id", "0A000003", rows.get(2).getParaId());
		Set<String> ids = new HashSet<String>();
		for (Tr row : rows) {
			assertRsidsAndTextId(text(row), row);
			assertNotNull(row.getParaId());
			assertTrue("an id used twice: " + row.getParaId(), ids.add(row.getParaId().toUpperCase()));
		}
		assertEquals(5, ids.size());
		for (int i = 2; i < 5; i++) assertEquals("REPEATED", text(rows.get(i)));
	}
}
