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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.io.StringWriter;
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
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.Hdr;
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
 * Issue 707.  Without the reverter (docx4j.model.datastorage.OpenDoPEReverter.Supported=false), OpenDoPEHandler deletes
 * a false condition, where with it the condition is left as an od:resultConditionFalse control.  A repeat's item which
 * held only false conditions was then left with nothing, the integrity step gave it an empty paragraph, and the
 * document had an empty line for each such item.  OpenDoPEHandler now drops a block-level repeat item or condition
 * which its own processing left with nothing, so the result is what the reverter's path gives once the controls are
 * removed.
 *
 * <p>The templates are built here and bound with Docx4J.bind.  The data has six items, i1 to i6, and two groups: one
 * with members m1 and m2, one with member x.  In the outlines, [] is an empty paragraph.
 */
public class EmptiedRepeatItemWithoutReverterTest {

	private static final String REVERTER = "docx4j.model.datastorage.OpenDoPEReverter.Supported";
	private static final String IMPLEMENTATION = "docx4j.model.datastorage.BindingHandler.Implementation";

	private static final String ITEM_ID = "{7F1E6A52-0000-4000-8000-000000000707}";
	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static final String DATA = "<root>"
			+ "<item>i1</item><item>i2</item><item>i3</item><item>i4</item><item>i5</item><item>i6</item>"
			+ "<group><member>m1</member><member>m2</member></group>"
			+ "<group><member>x</member></group>"
			+ "</root>";

	private static String xpath(String id, String expression) {
		return "<xpath id=\"" + id + "\"><dataBinding xpath=\"" + expression + "\" storeItemID=\"" + ITEM_ID + "\"/></xpath>";
	}

	private static final String XPATHS = "<xpaths xmlns=\"http://opendope.org/xpaths\">"
			+ xpath("items", "/root[1]/item")
			+ xpath("groups", "/root[1]/group")
			+ xpath("members", "/root[1]/group[1]/member")
			+ xpath("isI1", "/root[1]/item[1]='i1'")
			+ xpath("isI2", "/root[1]/item[1]='i2'")
			+ xpath("isI3", "/root[1]/item[1]='i3'")
			+ xpath("isI5", "/root[1]/item[1]='i5'")
			+ xpath("isI9", "/root[1]/item[1]='i9'")
			+ xpath("isM2", "/root[1]/group[1]/member[1]='m2'")
			+ xpath("notLast", "position()&lt;last()")
			+ "</xpaths>";

	private static String condition(String id, String xpathId) {
		return "<condition id=\"" + id + "\"><xpathref id=\"" + xpathId + "\"/></condition>";
	}

	private static final String CONDITIONS = "<conditions xmlns=\"http://opendope.org/conditions\">"
			+ condition("c1", "isI1") + condition("c2", "isI2") + condition("c3", "isI3") + condition("c5", "isI5")
			+ condition("c9", "isI9") + condition("cM2", "isM2")
			+ "</conditions>";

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

	private static String p(String text) {
		return "<w:p><w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static String tbl(String cell) {
		return "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid>"
				+ "<w:tr><w:tc>" + cell + "</w:tc></w:tr></w:tbl>";
	}

	/** A repeat over the six items; each item holds one condition, true for i3 only */
	private String repeatKeepingI3() {
		return sdt("od:repeat=items", sdt("od:condition=c3", p("ITEM")));
	}

	/** A repeat over the six items; each item holds one condition, true for none */
	private String repeatKeepingNone() {
		return sdt("od:repeat=items", sdt("od:condition=c9", p("ITEM")));
	}

	/** A repeat over the six items; i3 alone is kept, a comma after it unless it is the repeat's last item */
	private String repeatKeepingI3WithAComma() {
		return sdt("od:repeat=items", sdt("od:condition=c3",
				"<w:p><w:r><w:t>ITEM</w:t></w:r>" + sdt("od:RptPosCon=notLast", "<w:r><w:t>,</w:t></w:r>") + "</w:p>"));
	}

	/** A repeat over the six items; i2 (A) and i5 (B) are kept, a comma after each unless it is the repeat's last item */
	private String repeatKeepingI2AndI5WithCommas() {
		return sdt("od:repeat=items",
				sdt("od:condition=c2", "<w:p><w:r><w:t>A</w:t></w:r>" + sdt("od:RptPosCon=notLast", "<w:r><w:t>,</w:t></w:r>") + "</w:p>")
				+ sdt("od:condition=c5", "<w:p><w:r><w:t>B</w:t></w:r>" + sdt("od:RptPosCon=notLast", "<w:r><w:t>,</w:t></w:r>") + "</w:p>"));
	}

	/** A repeat over the groups, in each a repeat over its members; each member holds a condition, true for m2 only */
	private String repeatOfGroupsKeepingM2() {
		return sdt("od:repeat=groups", sdt("od:repeat=members", sdt("od:condition=cM2", p("MEMBER"))));
	}

	private static CustomXmlDataStoragePart xmlPart(String name, String xml) throws Exception {
		CustomXmlDataStoragePart part = new CustomXmlDataStoragePart(new PartName(name));
		CustomXmlDataStorage data = new CustomXmlDataStorageImpl();
		data.setDocument(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(xml))));
		part.setData(data);
		return part;
	}

	/** A package with these blocks in its body (and these in a header, where given), saved and loaded again */
	private static WordprocessingMLPackage template(String blocks, String headerBlocks) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + blocks + "</w:body></w:document>"));

		CustomXmlDataStoragePart data = xmlPart("/customXml/item1.xml", DATA);
		main.addTargetPart(data);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart(new PartName("/customXml/itemProps1.xml"));
		DatastoreItem dsi = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		dsi.setItemID(ITEM_ID);
		props.setJaxbElement(dsi);
		data.addTargetPart(props);
		main.addTargetPart(xmlPart("/customXml/item2.xml", XPATHS));
		main.addTargetPart(xmlPart("/customXml/item3.xml", CONDITIONS));

		if (headerBlocks != null) {
			HeaderPart header = new HeaderPart();
			header.setJaxbElement((Hdr) XmlUtils.unmarshalString("<w:hdr " + W + ">" + headerBlocks + "</w:hdr>"));
			main.addTargetPart(header);
		}

		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
	}

	// ---- binding, and what it gave

	private static final int REMOVING = Docx4J.FLAG_BIND_BIND_XML | Docx4J.FLAG_BIND_REMOVE_SDT;
	private static final int KEEPING = Docx4J.FLAG_BIND_BIND_XML;

	private static WordprocessingMLPackage bound(String blocks, String headerBlocks, boolean reverter, int flags) throws Exception {
		Docx4jProperties.setProperty(REVERTER, reverter);
		WordprocessingMLPackage pkg = template(blocks, headerBlocks);
		Docx4J.bind(pkg, (org.w3c.dom.Document) null, flags);
		return pkg;
	}

	/** The body's outline once bound */
	private static String body(String blocks, boolean reverter, int flags) throws Exception {
		return outline(bound(blocks, null, reverter, flags).getMainDocumentPart().getContent());
	}

	/** The header's outline once bound */
	private static String header(String headerBlocks, boolean reverter, int flags) throws Exception {
		WordprocessingMLPackage pkg = bound(p("BODY"), headerBlocks, reverter, flags);
		for (Relationship r : pkg.getMainDocumentPart().getRelationshipsPart().getRelationships().getRelationship()) {
			if (r.getType().equals(Namespaces.HEADER)) {
				return outline(((HeaderPart) pkg.getMainDocumentPart().getRelationshipsPart().getPart(r)).getContent());
			}
		}
		throw new IllegalStateException("no header");
	}

	private static String outline(List<Object> content) throws Exception {
		StringBuilder sb = new StringBuilder();
		outline(content, sb);
		return sb.toString().trim();
	}

	private static void outline(List<Object> content, StringBuilder sb) throws Exception {
		for (Object o : content) {
			o = XmlUtils.unwrap(o);
			if (o instanceof P) {
				StringWriter sw = new StringWriter();
				TextUtils.extractText(o, sw);
				sb.append(sw.toString().isEmpty() ? "[]" : sw.toString()).append(' ');
			} else if (o instanceof Tbl) {
				sb.append("TBL{ ");
				for (Object row : ((Tbl) o).getContent()) {
					row = XmlUtils.unwrap(row);
					if (!(row instanceof Tr)) {
						sb.append(row.getClass().getSimpleName()).append(' ');
						continue;
					}
					for (Object cell : ((Tr) row).getContent()) {
						cell = XmlUtils.unwrap(cell);
						if (cell instanceof Tc) {
							sb.append("TC( ");
							outline(((Tc) cell).getContent(), sb);
							sb.append(") ");
						} else {
							sb.append(cell.getClass().getSimpleName()).append(' ');
						}
					}
				}
				sb.append("} ");
			} else if (o instanceof SdtElement) {
				SdtElement sdt = (SdtElement) o;
				String tag = sdt.getSdtPr().getTag() == null ? "" : sdt.getSdtPr().getTag().getVal();
				// the role alone: the ids are rewritten for each item
				sb.append(tag.replaceAll("^od:([A-Za-z]+)=.*$", "$1")).append("{ ");
				outline(sdt.getSdtContent().getContent(), sb);
				sb.append("} ");
			} else if (o instanceof ContentAccessor) {
				sb.append(o.getClass().getSimpleName()).append("{ ");
				outline(((ContentAccessor) o).getContent(), sb);
				sb.append("} ");
			} else {
				sb.append(o.getClass().getSimpleName()).append(' ');
			}
		}
	}

	/** The controls removed: this outline without the reverter, which is also what the reverter's path gives */
	private void assertWithoutReverter(String expected, String blocks) throws Exception {
		assertEquals("with the reverter", expected, body(blocks, true, REMOVING));
		assertEquals("without the reverter", expected, body(blocks, false, REMOVING));
	}

	// ---- the cases

	@Test
	public void inTheBodyNoEmptyLineForAnEmptiedItem() throws Exception {
		assertWithoutReverter("START ITEM END", p("START") + repeatKeepingI3() + p("END"));
	}

	@Test
	public void twoConditionsInEachItem() throws Exception {
		assertWithoutReverter("START A B END", p("START")
				+ sdt("od:repeat=items", sdt("od:condition=c2", p("A")) + sdt("od:condition=c5", p("B"))) + p("END"));
	}

	@Test
	public void inACellAfterAParagraph() throws Exception {
		assertWithoutReverter("START TBL{ TC( CELL ITEM ) } END", p("START") + tbl(p("CELL") + repeatKeepingI3()) + p("END"));
	}

	@Test
	public void aRepeatWhichIsAllThatACellHolds() throws Exception {
		assertWithoutReverter("START TBL{ TC( ITEM ) } END", p("START") + tbl(repeatKeepingI3()) + p("END"));
	}

	/** The cell is left with nothing: it gets the one paragraph it must end with, from the integrity step */
	@Test
	public void aCellWhoseItemsAreAllEmptiedKeepsOneParagraph() throws Exception {
		String blocks = p("START") + tbl(repeatKeepingNone()) + p("END");
		assertWithoutReverter("START TBL{ TC( [] ) } END", blocks);
		assertEquals("START TBL{ TC( [] ) } END", body(blocks, false, KEEPING));
	}

	@Test
	public void inAHeader() throws Exception {
		String blocks = p("HSTART") + repeatKeepingI3() + p("HEND");
		assertEquals("HSTART ITEM HEND", header(blocks, true, REMOVING));
		assertEquals("HSTART ITEM HEND", header(blocks, false, REMOVING));
		assertEquals("HSTART rptd{ condition{ ITEM } } HEND", header(blocks, false, KEEPING));
	}

	/** A header whose only content is emptied is left as the reverter's path leaves it */
	@Test
	public void aHeaderLeftWithNothingIsAsTheRevertersPathLeavesIt() throws Exception {
		String withTheReverter = header(repeatKeepingNone(), true, REMOVING);
		assertEquals(withTheReverter, header(repeatKeepingNone(), false, REMOVING));
	}

	/** The condition holds, its repeat's items are all emptied: the items go, and then the condition they leave empty */
	@Test
	public void aConditionAroundARepeatGoesWithItsItems() throws Exception {
		String blocks = p("START") + sdt("od:condition=c1", repeatKeepingNone()) + p("END");
		assertWithoutReverter("START END", blocks);
		assertEquals("START END", body(blocks, false, KEEPING));
	}

	/** The condition holds, and one item of its repeat is kept */
	@Test
	public void aConditionAroundARepeatStaysWithTheItemKept() throws Exception {
		String blocks = p("START") + sdt("od:condition=c1", repeatKeepingI3()) + p("END");
		assertWithoutReverter("START ITEM END", blocks);
		assertEquals("START condition{ rptd{ condition{ ITEM } } } END", body(blocks, false, KEEPING));
	}

	/** Of the first group's members m2 is kept and m1 goes; the second's only member goes, and then that group's item */
	@Test
	public void nestedRepeats() throws Exception {
		String blocks = p("START") + repeatOfGroupsKeepingM2() + p("END");
		assertWithoutReverter("START MEMBER END", blocks);
		assertEquals("START rptd{ rptd{ condition{ MEMBER } } } END", body(blocks, false, KEEPING));
	}

	/** An item which holds something besides its conditions stays, and no paragraph is added to it */
	@Test
	public void anItemWithOtherContentStays() throws Exception {
		assertWithoutReverter("START N N ITEM N N N N END",
				p("START") + sdt("od:repeat=items", sdt("od:condition=c3", p("ITEM")) + p("N")) + p("END"));
	}

	/** The controls kept (no FLAG_BIND_REMOVE_SDT): the emptied items are not there, with a paragraph or without */
	@Test
	public void withTheControlsKept() throws Exception {
		assertEquals("START rptd{ condition{ ITEM } } END",
				body(p("START") + repeatKeepingI3() + p("END"), false, KEEPING));
		assertEquals("START END", body(p("START") + repeatKeepingNone() + p("END"), false, KEEPING));
	}

	/** With the reverter nothing changes: each item stays, an od:resultConditionFalse control in it for the reverter */
	@Test
	public void withTheReverterEachItemStays() throws Exception {
		String falseItem = "rptd{ resultConditionFalse{ [] } } ";
		assertEquals("START " + falseItem + falseItem + "rptd{ condition{ ITEM } } " + falseItem + falseItem + falseItem + "END",
				body(p("START") + repeatKeepingI3() + p("END"), true, KEEPING));
	}

	/** Only a control which the processing emptied goes: one the template has empty is given its paragraph, as before */
	@Test
	public void aControlTheTemplateHasEmptyStays() throws Exception {
		assertEquals("START condition{ [] } END", body(p("START") + sdt("od:condition=c1", "") + p("END"), false, KEEPING));
	}

	/** A control which is neither a repeat's item nor a condition stays, though its content is emptied */
	@Test
	public void aPlainControlAroundARepeatStays() throws Exception {
		assertEquals("START plain{ [] } END", body(p("START") + sdt("plain", repeatKeepingNone()) + p("END"), false, KEEPING));
	}

	/** Emptied items between two tables: the tables meet, as they do on the reverter's path */
	@Test
	public void betweenTwoTables() throws Exception {
		assertWithoutReverter("START TBL{ TC( T1 ) } TBL{ TC( T2 ) } END",
				p("START") + tbl(p("T1")) + repeatKeepingNone() + tbl(p("T2")) + p("END"));
	}

	/**
	 * An od:RptPosCon control is kept or not by its item's position among the repeat's items, which the binding step
	 * counts in the document.  Without the reverter the emptied items are dropped before that, so the position is
	 * among the items which remain: item 3, the only one left of six, is the last, and has no comma.
	 */
	@Test
	public void aPositionConditionCountsTheItemsWhichRemain() throws Exception {
		assertEquals("START ITEM END", body(p("START") + repeatKeepingI3WithAComma() + p("END"), false, REMOVING));
	}

	/** Items 2 and 5 remain of six: the comma after the first of them only */
	@Test
	public void aPositionConditionWithTwoItemsRemaining() throws Exception {
		assertEquals("START A, B END", body(p("START") + repeatKeepingI2AndI5WithCommas() + p("END"), false, REMOVING));
	}

	/**
	 * With the reverter the emptied items stay, holding their od:resultConditionFalse controls, but they aren't
	 * shown, so they aren't counted either (CR-097): item 3 is the last shown, and has no comma, as without it.
	 */
	@Test
	public void withTheReverterAPositionConditionCountsTheItemsShown() throws Exception {
		assertEquals("START ITEM END", body(p("START") + repeatKeepingI3WithAComma() + p("END"), true, REMOVING));
	}

	// ---- the StAX path (the part not unmarshalled, BindingTraverserStAX)

	private static String bodyViaStAX(String blocks, int flags) throws Exception {
		Docx4jProperties.setProperty(REVERTER, false);
		Docx4jProperties.setProperty(IMPLEMENTATION, "BindingTraverserStAX");
		WordprocessingMLPackage pkg = template(blocks, null);
		assertFalse("the main part is to be read by StAX", pkg.getMainDocumentPart().isUnmarshalled());
		Docx4J.bind(pkg, (org.w3c.dom.Document) null, flags);
		return outline(pkg.getMainDocumentPart().getContent());
	}

	@Test
	public void viaStAXInTheBody() throws Exception {
		assertEquals("START ITEM END", bodyViaStAX(p("START") + repeatKeepingI3() + p("END"), REMOVING));
		assertEquals("START rptd{ condition{ ITEM } } END", bodyViaStAX(p("START") + repeatKeepingI3() + p("END"), KEEPING));
	}

	@Test
	public void viaStAXInACell() throws Exception {
		assertEquals("START TBL{ TC( CELL ITEM ) } END",
				bodyViaStAX(p("START") + tbl(p("CELL") + repeatKeepingI3()) + p("END"), REMOVING));
	}

	@Test
	public void viaStAXAConditionAroundARepeat() throws Exception {
		assertEquals("START END", bodyViaStAX(p("START") + sdt("od:condition=c1", repeatKeepingNone()) + p("END"), KEEPING));
	}

	@Test
	public void viaStAXNestedRepeats() throws Exception {
		assertEquals("START MEMBER END", bodyViaStAX(p("START") + repeatOfGroupsKeepingM2() + p("END"), REMOVING));
	}

	@Test
	public void viaStAXAPositionConditionCountsTheItemsWhichRemain() throws Exception {
		assertEquals("START ITEM END", bodyViaStAX(p("START") + repeatKeepingI3WithAComma() + p("END"), REMOVING));
	}
}
