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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigInteger;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.TextUtils;
import org.docx4j.XmlUtils;
import org.docx4j.customXmlProperties.DatastoreItem;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.wml.P;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.xml.sax.InputSource;

/**
 * Without the reverter (docx4j.model.datastorage.OpenDoPEReverter.Supported=false), OpenDoPEHandler deletes a false
 * condition, and a repeat of no items.  A cell-level control (a w:sdt in a w:tr, around a w:tc) went with the cell in
 * it, so the row was left a cell short, and the cells after it stood under the wrong columns (in a template whose
 * w:tblGrid doesn't list every column, Word lays the row out from its cells, so nothing pads it).  OpenDoPEIntegrity,
 * which gives a cell to a row-level control left with none, never saw the control.  With the reverter the cell stays,
 * emptied, in an od:resultConditionFalse (od:resultRepeatZero) control which RemovalHandler takes away; now it stays
 * without the reverter too, emptied, its tcPr kept, without the control.
 *
 * <p>The templates are built here and bound with Docx4J.bind.  Each is a table of one row, cells A, B and C, B being
 * 1500 wide and the one in the control.  In the outlines, [] is an empty paragraph.
 */
public class CellLevelControlWithoutReverterTest {

	private static final String REVERTER = "docx4j.model.datastorage.OpenDoPEReverter.Supported";
	private static final String IMPLEMENTATION = "docx4j.model.datastorage.BindingHandler.Implementation";

	private static final String ITEM_ID = "{7F1E6A52-0000-4000-8000-000000000708}";
	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static final String DATA = "<root><a>yes</a></root>";

	private static String xpath(String id, String expression) {
		return "<xpath id=\"" + id + "\"><dataBinding xpath=\"" + expression + "\" storeItemID=\"" + ITEM_ID + "\"/></xpath>";
	}

	private static final String XPATHS = "<xpaths xmlns=\"http://opendope.org/xpaths\">"
			+ xpath("isYes", "/root[1]/a[1]='yes'")
			+ xpath("isNo", "/root[1]/a[1]='no'")
			+ xpath("none", "/root[1]/none")
			+ "</xpaths>";

	private static final String CONDITIONS = "<conditions xmlns=\"http://opendope.org/conditions\">"
			+ "<condition id=\"cYes\"><xpathref id=\"isYes\"/></condition>"
			+ "<condition id=\"cNo\"><xpathref id=\"isNo\"/></condition>"
			+ "</conditions>";

	private static final BigInteger WIDTH_OF_B = BigInteger.valueOf(1500);

	private String reverterBefore;
	private String implementationBefore;
	private int ids;

	@Before
	public void rememberProperties() {
		reverterBefore = Docx4jProperties.getProperties().getProperty(REVERTER);
		implementationBefore = Docx4jProperties.getProperties().getProperty(IMPLEMENTATION);
		ids = 100;
	}

	@After
	public void restoreProperties() {
		restore(REVERTER, reverterBefore);
		restore(IMPLEMENTATION, implementationBefore);
	}

	private static void restore(String key, String value) {
		if (value == null) {
			Docx4jProperties.getProperties().remove(key);
		} else {
			Docx4jProperties.setProperty(key, value);
		}
	}

	// ---- the templates

	private String sdt(String tag, String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"" + tag + "\"/><w:id w:val=\"" + (ids++) + "\"/></w:sdtPr><w:sdtContent>"
				+ content + "</w:sdtContent></w:sdt>";
	}

	private static String tc(int width, String text) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"" + width + "\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>" + text + "</w:t></w:r></w:p></w:tc>";
	}

	/** A table of one row: A, then what is given in B's place, then C */
	private static String row(String middle) {
		return "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"1000\"/><w:gridCol w:w=\"1500\"/><w:gridCol w:w=\"2000\"/></w:tblGrid>"
				+ "<w:tr>" + tc(1000, "A") + middle + tc(2000, "C") + "</w:tr></w:tbl>";
	}

	private static String b() {
		return tc(WIDTH_OF_B.intValue(), "B");
	}

	private static CustomXmlDataStoragePart xmlPart(String name, String xml) throws Exception {
		CustomXmlDataStoragePart part = new CustomXmlDataStoragePart(new PartName(name));
		CustomXmlDataStorage data = new CustomXmlDataStorageImpl();
		data.setDocument(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(xml))));
		part.setData(data);
		return part;
	}

	/** A package with this table in its body, saved and loaded again */
	private static WordprocessingMLPackage template(String table) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + table + "<w:p/></w:body></w:document>"));

		CustomXmlDataStoragePart data = xmlPart("/customXml/item1.xml", DATA);
		main.addTargetPart(data);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart(new PartName("/customXml/itemProps1.xml"));
		DatastoreItem dsi = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		dsi.setItemID(ITEM_ID);
		props.setJaxbElement(dsi);
		data.addTargetPart(props);
		main.addTargetPart(xmlPart("/customXml/item2.xml", XPATHS));
		main.addTargetPart(xmlPart("/customXml/item3.xml", CONDITIONS));

		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
	}

	// ---- binding, and what it gave

	private static final int REMOVING = Docx4J.FLAG_BIND_BIND_XML | Docx4J.FLAG_BIND_REMOVE_SDT;
	private static final int KEEPING = Docx4J.FLAG_BIND_BIND_XML;

	/** The row once bound */
	private static Tr bound(String table, boolean reverter, int flags) throws Exception {
		Docx4jProperties.setProperty(REVERTER, reverter);
		WordprocessingMLPackage pkg = template(table);
		Docx4J.bind(pkg, (org.w3c.dom.Document) null, flags);
		return theRow(pkg);
	}

	private static Tr boundViaStAX(String table, int flags) throws Exception {
		Docx4jProperties.setProperty(REVERTER, false);
		Docx4jProperties.setProperty(IMPLEMENTATION, "BindingTraverserStAX");
		WordprocessingMLPackage pkg = template(table);
		assertFalse("the main part is to be read by StAX", pkg.getMainDocumentPart().isUnmarshalled());
		Docx4J.bind(pkg, (org.w3c.dom.Document) null, flags);
		return theRow(pkg);
	}

	private static Tr theRow(WordprocessingMLPackage pkg) {
		for (Object o : pkg.getMainDocumentPart().getContent()) {
			o = XmlUtils.unwrap(o);
			if (o instanceof Tbl) {
				return (Tr) XmlUtils.unwrap(((Tbl) o).getContent().get(0));
			}
		}
		throw new IllegalStateException("no table");
	}

	/** The row's cells, a control among them shown by its role */
	private static String outline(Tr row) throws Exception {
		StringBuilder sb = new StringBuilder();
		outline(row.getContent(), sb);
		return sb.toString().trim();
	}

	private static void outline(List<Object> content, StringBuilder sb) throws Exception {
		for (Object o : content) {
			o = XmlUtils.unwrap(o);
			if (o instanceof Tc) {
				sb.append("TC( ");
				for (Object block : ((Tc) o).getContent()) {
					block = XmlUtils.unwrap(block);
					if (block instanceof P) {
						StringWriter sw = new StringWriter();
						TextUtils.extractText(block, sw);
						sb.append(sw.toString().isEmpty() ? "[]" : sw.toString()).append(' ');
					} else {
						sb.append(block.getClass().getSimpleName()).append(' ');
					}
				}
				sb.append(") ");
			} else if (o instanceof SdtElement) {
				SdtElement sdt = (SdtElement) o;
				String tag = sdt.getSdtPr().getTag() == null ? "" : sdt.getSdtPr().getTag().getVal();
				sb.append(tag.replaceAll("^od:([A-Za-z]+)=.*$", "$1")).append("{ ");
				outline(sdt.getSdtContent().getContent(), sb);
				sb.append("} ");
			} else {
				sb.append(o.getClass().getSimpleName()).append(' ');
			}
		}
	}

	/** The width of the row's second cell, a cell at the row's level (no control around it) */
	private static BigInteger widthOfTheSecondCell(Tr row) {
		Object second = XmlUtils.unwrap(row.getContent().get(1));
		return ((Tc) second).getTcPr().getTcW().getW();
	}

	private void assertEmptiedB(Tr row) throws Exception {
		assertEquals("TC( A ) TC( [] ) TC( C )", outline(row));
		assertEquals("B's tcPr kept", WIDTH_OF_B, widthOfTheSecondCell(row));
	}

	// ---- the cases

	@Test
	public void aFalseConditionAroundACellLeavesTheCellEmptied() throws Exception {
		assertEmptiedB(bound(row(sdt("od:condition=cNo", b())), false, REMOVING));
	}

	/** The controls removed, the reverter's path gives the same row */
	@Test
	public void withTheReverterTheRowIsTheSame() throws Exception {
		assertEmptiedB(bound(row(sdt("od:condition=cNo", b())), true, REMOVING));
	}

	/** The controls kept (no FLAG_BIND_REMOVE_SDT): the false condition is not there, its cell is */
	@Test
	public void withTheControlsKept() throws Exception {
		assertEmptiedB(bound(row(sdt("od:condition=cNo", b())), false, KEEPING));
	}

	@Test
	public void aTrueConditionAroundACellStays() throws Exception {
		assertEquals("TC( A ) condition{ TC( B ) } TC( C )", outline(bound(row(sdt("od:condition=cYes", b())), false, KEEPING)));
	}

	/**
	 * A false condition inside a true one: the true one keeps the emptied cell, its tcPr with it (the integrity step
	 * gave the true one, left with nothing, a cell of its own, which had no tcPr to copy)
	 */
	@Test
	public void aFalseConditionInsideATrueOne() throws Exception {
		Tr row = bound(row(sdt("od:condition=cYes", sdt("od:condition=cNo", b()))), false, KEEPING);
		assertEquals("TC( A ) condition{ TC( [] ) } TC( C )", outline(row));
		Tc cell = (Tc) XmlUtils.unwrap(((SdtElement) XmlUtils.unwrap(row.getContent().get(1))).getSdtContent().getContent().get(0));
		assertNotNull("B's tcPr kept", cell.getTcPr());
		assertEquals("B's tcPr kept", WIDTH_OF_B, cell.getTcPr().getTcW().getW());
	}

	@Test
	public void aRepeatOfNoItemsAroundACellLeavesTheCellEmptied() throws Exception {
		assertEmptiedB(bound(row(sdt("od:repeat=none", b())), false, REMOVING));
		assertEmptiedB(bound(row(sdt("od:repeat=none", b())), true, REMOVING));
	}

	@Test
	public void viaStAX() throws Exception {
		assertEmptiedB(boundViaStAX(row(sdt("od:condition=cNo", b())), REMOVING));
		assertEmptiedB(boundViaStAX(row(sdt("od:condition=cNo", b())), KEEPING));
		assertEmptiedB(boundViaStAX(row(sdt("od:repeat=none", b())), REMOVING));
	}

	// ---- a control around more than one cell (17.3.10): every cell stays, emptied, not only the first,
	// with the reverter and without

	private static String twoCells() {
		return tc(700, "B1") + tc(800, "B2");
	}

	/** The width of the row's cell at this index, a cell at the row's level */
	private static BigInteger widthOfCell(Tr row, int index) {
		return ((Tc) XmlUtils.unwrap(row.getContent().get(index))).getTcPr().getTcW().getW();
	}

	private void assertBothEmptied(Tr row) throws Exception {
		assertEquals("TC( A ) TC( [] ) TC( [] ) TC( C )", outline(row));
		assertEquals("B1's tcPr kept", BigInteger.valueOf(700), widthOfCell(row, 1));
		assertEquals("B2's tcPr kept", BigInteger.valueOf(800), widthOfCell(row, 2));
	}

	@Test
	public void aFalseConditionAroundTwoCellsLeavesBoth() throws Exception {
		assertBothEmptied(bound(row(sdt("od:condition=cNo", twoCells())), false, REMOVING));
		assertBothEmptied(bound(row(sdt("od:condition=cNo", twoCells())), true, REMOVING));
		assertBothEmptied(bound(row(sdt("od:condition=cNo", twoCells())), false, KEEPING));
		assertEquals("TC( A ) resultConditionFalse{ TC( [] ) TC( [] ) } TC( C )",
				outline(bound(row(sdt("od:condition=cNo", twoCells())), true, KEEPING)));
	}

	@Test
	public void aRepeatOfNoItemsAroundTwoCellsLeavesBoth() throws Exception {
		assertBothEmptied(bound(row(sdt("od:repeat=none", twoCells())), false, REMOVING));
		assertBothEmptied(bound(row(sdt("od:repeat=none", twoCells())), true, REMOVING));
	}

	/** Cells in nested cell-level controls, or in a w:customXml, are taken out of them, emptied */
	@Test
	public void aFalseConditionAroundNestedCellControls() throws Exception {
		String nested = sdt("od:condition=cYes", tc(700, "B1")) + sdt("od:condition=cYes", tc(800, "B2"));
		assertBothEmptied(bound(row(sdt("od:condition=cNo", nested)), false, REMOVING));
		assertBothEmptied(bound(row(sdt("od:condition=cNo", nested)), true, REMOVING));
		String customXml = "<w:customXml w:uri=\"u\" w:element=\"e\">" + tc(700, "B1") + "</w:customXml>" + tc(800, "B2");
		assertBothEmptied(bound(row(sdt("od:condition=cNo", customXml)), false, REMOVING));
		assertBothEmptied(bound(row(sdt("od:condition=cNo", customXml)), true, REMOVING));
	}

	@Test
	public void twoCellsViaStAX() throws Exception {
		assertBothEmptied(boundViaStAX(row(sdt("od:condition=cNo", twoCells())), REMOVING));
		assertBothEmptied(boundViaStAX(row(sdt("od:repeat=none", twoCells())), REMOVING));
	}
}
