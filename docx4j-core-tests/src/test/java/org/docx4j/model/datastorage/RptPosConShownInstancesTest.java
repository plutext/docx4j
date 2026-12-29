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
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.TextUtils;
import org.docx4j.TraversalUtil;
import org.docx4j.TraversalUtil.CallbackImpl;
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
import org.docx4j.wml.Hdr;
import org.docx4j.wml.P;
import org.docx4j.wml.SdtElement;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;
import org.xml.sax.InputSource;

/**
 * CR-097.  A position condition (od:RptPosCon) is evaluated against the repeat's instances which are shown: an
 * instance in which nothing is left to show, once its false conditions and its repeats of no items are taken away,
 * has no position and isn't counted in last().  So a list whose last item is hidden doesn't end with a separator.
 *
 * <p>Each test runs in the three binding implementations, with the reverter and without it (false conditions kept
 * as od:resultConditionFalse controls, or deleted), and with the controls removed or kept: the text is the same in
 * all twelve.
 *
 * <p>The templates are built here and bound with Docx4J.bind.  The text is given paragraph by paragraph, the empty
 * ones left out, with | between them.
 */
@RunWith(Parameterized.class)
public class RptPosConShownInstancesTest {

	private static final String REVERTER = "docx4j.model.datastorage.OpenDoPEReverter.Supported";
	private static final String IMPLEMENTATION = "docx4j.model.datastorage.BindingHandler.Implementation";

	private static final String ITEM_ID = "{7F1E6A52-0000-4000-8000-000000000097}";
	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	@Parameters(name = "{0}, reverter {1}, controls removed {2}")
	public static Collection<Object[]> modes() {
		List<Object[]> modes = new ArrayList<Object[]>();
		for (String implementation : new String[] { "BindingTraverserXSLT", "BindingTraverserNonXSLT", "BindingTraverserStAX" }) {
			for (boolean reverter : new boolean[] { true, false }) {
				for (boolean remove : new boolean[] { true, false }) {
					modes.add(new Object[] { implementation, reverter, remove });
				}
			}
		}
		return modes;
	}

	private final String implementation;
	private final boolean reverter;
	private final boolean remove;

	public RptPosConShownInstancesTest(String implementation, boolean reverter, boolean remove) {
		this.implementation = implementation;
		this.reverter = reverter;
		this.remove = remove;
	}

	private String reverterBefore;
	private String implementationBefore;
	private int ids;

	@Before
	public void setProperties() {
		reverterBefore = Docx4jProperties.getProperties().getProperty(REVERTER);
		implementationBefore = Docx4jProperties.getProperties().getProperty(IMPLEMENTATION);
		Docx4jProperties.setProperty(REVERTER, reverter);
		Docx4jProperties.setProperty(IMPLEMENTATION, implementation);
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

	// ---- the data

	/** Fruit, each in stock or not: "apples+ bananas+ cherries-" has cherries out of stock */
	private static String fruit(String spec) {
		StringBuilder sb = new StringBuilder();
		for (String item : spec.split(" ")) {
			sb.append("<fruit><name>").append(item, 0, item.length() - 1).append("</name><instock>")
					.append(item.endsWith("+")).append("</instock></fruit>");
		}
		return sb.toString();
	}

	/** Groups separated by " / ", each shown or not, of members each shown or not: "+ m1+ m2- / - x-" */
	private static String groups(String spec) {
		StringBuilder sb = new StringBuilder();
		for (String group : spec.split(" / ")) {
			String[] parts = group.split(" ");
			sb.append("<group><show>").append(parts[0].equals("+")).append("</show>");
			for (int i = 1; i < parts.length; i++) {
				sb.append("<member><name>").append(parts[i], 0, parts[i].length() - 1).append("</name><show>")
						.append(parts[i].endsWith("+")).append("</show></member>");
			}
			sb.append("</group>");
		}
		return sb.toString();
	}

	private static String xpath(String id, String expression) {
		return "<xpath id=\"" + id + "\"><dataBinding xpath=\"" + expression + "\" storeItemID=\"" + ITEM_ID + "\"/></xpath>";
	}

	private static final String XPATHS = "<xpaths xmlns=\"http://opendope.org/xpaths\">"
			+ xpath("fruits", "/root[1]/fruit")
			+ xpath("fruitName", "/root[1]/fruit[1]/name")
			+ xpath("inStock", "/root[1]/fruit[1]/instock='true'")
			+ xpath("groups", "/root[1]/group")
			+ xpath("groupShown", "/root[1]/group[1]/show='true'")
			+ xpath("members", "/root[1]/group[1]/member")
			+ xpath("memberName", "/root[1]/group[1]/member[1]/name")
			+ xpath("memberShown", "/root[1]/group[1]/member[1]/show='true'")
			+ xpath("beforeSecondLast", "position()&lt;last()-1")
			+ xpath("secondLast", "position()=last()-1")
			+ xpath("notLast", "position()&lt;last()")
			+ xpath("last", "position()=last()")
			+ "</xpaths>";

	private static final String CONDITIONS = "<conditions xmlns=\"http://opendope.org/conditions\">"
			+ "<condition id=\"cInStock\"><xpathref id=\"inStock\"/></condition>"
			+ "<condition id=\"cGroupShown\"><xpathref id=\"groupShown\"/></condition>"
			+ "<condition id=\"cMemberShown\"><xpathref id=\"memberShown\"/></condition>"
			+ "</conditions>";

	// ---- the templates

	private String sdt(String tag, String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"" + tag + "\"/><w:id w:val=\"" + (ids++) + "\"/></w:sdtPr><w:sdtContent>"
				+ content + "</w:sdtContent></w:sdt>";
	}

	/** A run-level control bound to this XPath of the xpaths part */
	private String bound(String xpathId, String xpath) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"od:xpath=" + xpathId + "\"/><w:id w:val=\"" + (ids++) + "\"/>"
				+ "<w:dataBinding w:xpath=\"" + xpath + "\" w:storeItemID=\"" + ITEM_ID + "\"/><w:text/></w:sdtPr>"
				+ "<w:sdtContent><w:r><w:t>?</w:t></w:r></w:sdtContent></w:sdt>";
	}

	private static String r(String text) {
		return "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static String p(String content) {
		return "<w:p>" + content + "</w:p>";
	}

	private static String tbl(String rows) {
		return "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid>"
				+ rows + "</w:tbl>";
	}

	/** The spec's separators (OpenDoPE 8.3): ", " before the last but one, " and " after the last but one */
	private String listSeparators() {
		return sdt("od:RptPosCon=beforeSecondLast", r(", ")) + sdt("od:RptPosCon=secondLast", r(" and "));
	}

	private String fruitName() {
		return bound("fruitName", "/root[1]/fruit[1]/name");
	}

	private static CustomXmlDataStoragePart xmlPart(String name, String xml) throws Exception {
		CustomXmlDataStoragePart part = new CustomXmlDataStoragePart(new PartName(name));
		CustomXmlDataStorage data = new CustomXmlDataStorageImpl();
		data.setDocument(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(xml))));
		part.setData(data);
		return part;
	}

	/** A package with these blocks in its body (and these in a header, where given), saved and loaded again */
	private static WordprocessingMLPackage template(String data, String blocks, String headerBlocks) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + blocks + "</w:body></w:document>"));

		CustomXmlDataStoragePart dataPart = xmlPart("/customXml/item1.xml", "<root>" + data + "</root>");
		main.addTargetPart(dataPart);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart(new PartName("/customXml/itemProps1.xml"));
		DatastoreItem dsi = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		dsi.setItemID(ITEM_ID);
		props.setJaxbElement(dsi);
		dataPart.addTargetPart(props);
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

	private WordprocessingMLPackage bind(String data, String blocks, String headerBlocks) throws Exception {
		WordprocessingMLPackage pkg = template(data, blocks, headerBlocks);
		Docx4J.bind(pkg, (org.w3c.dom.Document) null,
				remove ? Docx4J.FLAG_BIND_BIND_XML | Docx4J.FLAG_BIND_REMOVE_SDT : Docx4J.FLAG_BIND_BIND_XML);
		return pkg;
	}

	/** The text of the body once bound */
	private String textOf(String data, String blocks) throws Exception {
		return text(bind(data, blocks, null).getMainDocumentPart().getContent());
	}

	/** The text of the paragraphs, wherever they stand, the empty ones left out, | between them */
	private static String text(List<Object> content) throws Exception {
		final List<Object> paragraphs = new ArrayList<Object>();
		new TraversalUtil(content, new CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				if (o instanceof P) paragraphs.add(o);
				return null;
			}
		});
		StringBuilder sb = new StringBuilder();
		for (Object paragraph : paragraphs) {
			StringWriter sw = new StringWriter();
			TextUtils.extractText(paragraph, sw);
			if (sw.toString().isEmpty()) continue;
			if (sb.length() > 0) sb.append('|');
			sb.append(sw.toString());
		}
		return sb.toString();
	}

	// ---- the spec's list at run level: each instance's content in a condition (CR-097 section 1.3)

	/** One paragraph; the repeat's instances are runs in it */
	private String runLevelList() {
		return p(sdt("od:repeat=fruits", sdt("od:condition=cInStock", fruitName() + listSeparators())));
	}

	@Test
	public void runLevelNothingHidden() throws Exception {
		assertEquals("apples, bananas and cherries", textOf(fruit("apples+ bananas+ cherries+"), runLevelList()));
	}

	@Test
	public void runLevelLastHidden() throws Exception {
		assertEquals("apples and bananas", textOf(fruit("apples+ bananas+ cherries-"), runLevelList()));
	}

	@Test
	public void runLevelMiddleHidden() throws Exception {
		assertEquals("apples and cherries", textOf(fruit("apples+ bananas- cherries+"), runLevelList()));
	}

	@Test
	public void runLevelFirstHidden() throws Exception {
		assertEquals("bananas and cherries", textOf(fruit("apples- bananas+ cherries+"), runLevelList()));
	}

	@Test
	public void runLevelAllButOneHidden() throws Exception {
		assertEquals("bananas", textOf(fruit("apples- bananas+ cherries-"), runLevelList()));
	}

	// ---- the same at block level: each instance is a paragraph in a condition

	private String blockLevelList() {
		return sdt("od:repeat=fruits", sdt("od:condition=cInStock", p(fruitName() + listSeparators())));
	}

	@Test
	public void blockLevelNothingHidden() throws Exception {
		assertEquals("apples, |bananas and |cherries", textOf(fruit("apples+ bananas+ cherries+"), blockLevelList()));
	}

	@Test
	public void blockLevelLastHidden() throws Exception {
		assertEquals("apples and |bananas", textOf(fruit("apples+ bananas+ cherries-"), blockLevelList()));
	}

	@Test
	public void blockLevelMiddleHidden() throws Exception {
		assertEquals("apples and |cherries", textOf(fruit("apples+ bananas- cherries+"), blockLevelList()));
	}

	@Test
	public void blockLevelFirstHidden() throws Exception {
		assertEquals("bananas and |cherries", textOf(fruit("apples- bananas+ cherries+"), blockLevelList()));
	}

	// ---- what makes an instance shown

	/** An empty paragraph the template has in the instance, outside the condition: every instance is shown */
	@Test
	public void anEmptyParagraphOutsideTheConditionMakesTheInstanceShown() throws Exception {
		String blocks = sdt("od:repeat=fruits", sdt("od:condition=cInStock", p(fruitName() + listSeparators())) + p(""));
		assertEquals("apples, |bananas and ", textOf(fruit("apples+ bananas+ cherries-"), blocks));
	}

	/** A bookmark around the condition is a mark with nothing to show: the instance it is left alone in isn't shown */
	@Test
	public void aBookmarkAloneDoesNotMakeTheInstanceShown() throws Exception {
		String blocks = sdt("od:repeat=fruits", "<w:bookmarkStart w:id=\"1\" w:name=\"b\"/>"
				+ sdt("od:condition=cInStock", p(fruitName() + listSeparators())) + "<w:bookmarkEnd w:id=\"1\"/>");
		assertEquals("apples and |bananas", textOf(fruit("apples+ bananas+ cherries-"), blocks));
	}

	/** A condition which holds, holding only a condition which doesn't: looked through, nothing is left to show */
	@Test
	public void aTrueConditionHoldingOnlyAFalseOneDoesNotMakeTheInstanceShown() throws Exception {
		String blocks = sdt("od:repeat=groups", sdt("od:condition=cGroupShown",
				sdt("od:condition=cMemberShown", p(bound("memberName", "/root[1]/group[1]/member[1]/name")
						+ sdt("od:RptPosCon=notLast", r(","))))));
		// the condition on the member reads each group's first member
		assertEquals("a,|b", textOf(groups("+ a+ / + b+ / + c-"), blocks));
	}

	// ---- nested repeats

	/**
	 * Groups, their members in an inner repeat, and a rule after each group but the last.  A member hidden isn't
	 * counted among its group's members; a group whose members are all hidden, its rule's condition false, isn't
	 * counted among the groups.
	 */
	@Test
	public void nestedRepeats() throws Exception {
		String blocks = sdt("od:repeat=groups",
				sdt("od:repeat=members", sdt("od:condition=cMemberShown",
						p(bound("memberName", "/root[1]/group[1]/member[1]/name") + sdt("od:RptPosCon=notLast", r(",")))))
				+ sdt("od:condition=cGroupShown", sdt("od:RptPosCon=notLast", p(r("----")))));
		assertEquals("m1,|m2|----|y", textOf(groups("+ m1+ m2+ m3- / + y+ / - x-"), blocks));
	}

	// ---- in a table

	/** A repeat of rows, each row in a condition: a row hidden isn't counted */
	@Test
	public void rowLevel() throws Exception {
		String blocks = tbl(sdt("od:repeat=fruits", sdt("od:condition=cInStock",
				"<w:tr><w:tc>" + p(fruitName() + sdt("od:RptPosCon=notLast", r(","))) + "</w:tc></w:tr>")));
		assertEquals("apples,|bananas", textOf(fruit("apples+ bananas+ cherries-"), blocks));
	}

	/**
	 * A repeat of cells, each cell in a condition.  With the reverter the false condition is kept as a placeholder
	 * holding an emptied cell, for the table's shape: the instance isn't shown, though that cell is drawn (D3).
	 */
	@Test
	public void cellLevelPlaceholder() throws Exception {
		Assume.assumeTrue("with the reverter only", reverter);
		String blocks = tbl("<w:tr>" + sdt("od:repeat=fruits", sdt("od:condition=cInStock",
				"<w:tc>" + p(fruitName() + sdt("od:RptPosCon=notLast", r(","))) + "</w:tc>")) + "</w:tr>");
		assertEquals("apples,|bananas", textOf(fruit("apples+ bananas+ cherries-"), blocks));
	}

	/**
	 * Without the reverter the false condition is deleted, the instance is left with nothing, and OpenDoPEIntegrity
	 * gives it a cell, which a row needs: by then it is an instance holding a cell, as one the template made so
	 * would be, and it is counted.  Here the two modes differ.
	 */
	@Test
	public void cellLevelWithoutTheReverterTheCellGivenIsCounted() throws Exception {
		Assume.assumeFalse("without the reverter only", reverter);
		String blocks = tbl("<w:tr>" + sdt("od:repeat=fruits", sdt("od:condition=cInStock",
				"<w:tc>" + p(fruitName() + sdt("od:RptPosCon=notLast", r(","))) + "</w:tc>")) + "</w:tr>");
		assertEquals("apples,|bananas,", textOf(fruit("apples+ bananas+ cherries-"), blocks));
	}

	// ---- the reverter still makes the template of an instance (it goes by the controls' ids, which are kept)

	@Test
	public void theReverterRestoresTheTemplate() throws Exception {
		Assume.assumeTrue("with the reverter and the controls kept only", reverter && !remove);
		String data = fruit("apples+ bananas+ cherries-");
		String blocks = runLevelList();
		WordprocessingMLPackage template = template(data, blocks, null);
		WordprocessingMLPackage instance = template(data, blocks, null);
		Docx4J.bind(instance, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
		assertEquals("apples and bananas", text(instance.getMainDocumentPart().getContent()));

		assertTrue("revert() reported failure", new OpenDoPEReverter(template, instance).revert());

		assertEquals(tags(template), tags(instance));
		assertEquals("[od:repeat=fruits, od:condition=cInStock, od:xpath=fruitName, od:RptPosCon=beforeSecondLast, od:RptPosCon=secondLast]",
				tags(instance).toString());
	}

	/** The tag of each content control, in document order */
	private static List<String> tags(WordprocessingMLPackage pkg) throws Exception {
		final List<String> tags = new ArrayList<String>();
		new TraversalUtil(pkg.getMainDocumentPart().getContent(), new CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				if (o instanceof SdtElement && ((SdtElement) o).getSdtPr().getTag() != null) {
					tags.add(((SdtElement) o).getSdtPr().getTag().getVal());
				}
				return null;
			}
		});
		return tags;
	}

	// ---- in a header

	@Test
	public void inAHeader() throws Exception {
		WordprocessingMLPackage pkg = bind(fruit("apples+ bananas+ cherries-"), p(r("BODY")), runLevelList());
		for (Relationship rel : pkg.getMainDocumentPart().getRelationshipsPart().getRelationships().getRelationship()) {
			if (rel.getType().equals(Namespaces.HEADER)) {
				assertEquals("apples and bananas",
						text(((HeaderPart) pkg.getMainDocumentPart().getRelationshipsPart().getPart(rel)).getContent()));
				return;
			}
		}
		throw new IllegalStateException("no header");
	}

	// ---- a position condition with a w:dataBinding, as authoring tools write it, round rows, cells or a table

	private String lastLinked(String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"od:RptPosCon=last\"/><w:id w:val=\"" + (ids++) + "\"/>"
				+ "<w:dataBinding w:xpath=\"position()=last()\" w:storeItemID=\"" + ITEM_ID + "\"/></w:sdtPr>"
				+ "<w:sdtContent>" + content + "</w:sdtContent></w:sdt>";
	}

	private static String tc(String content) {
		return "<w:tc>" + p(content) + "</w:tc>";
	}

	/** Its w:dataBinding is a condition, not a value, so it isn't a bound control round a row or several cells (CR-106). */
	@Test
	public void aLinkedPositionConditionRoundRowsCellsOrATable() throws Exception {
		String data = fruit("apples+ bananas+ cherries+");
		assertEquals("row", "apples;|bananas;|cherries;|the |end", textOf(data, tbl(sdt("od:repeat=fruits",
				"<w:tr>" + tc(fruitName() + r(";")) + "</w:tr>" + lastLinked("<w:tr>" + tc(r("the ")) + tc(r("end")) + "</w:tr>")))));
		assertEquals("cells", "apples;|bananas;|cherries;|the |end", textOf(data, tbl(sdt("od:repeat=fruits",
				"<w:tr>" + tc(fruitName() + r(";")) + lastLinked(tc(r("the ")) + tc(r("end"))) + "</w:tr>"))));
		assertEquals("table", "apples;|bananas;|cherries;|the end |cherries", textOf(data, sdt("od:repeat=fruits",
				p(fruitName() + r(";")) + lastLinked(tbl("<w:tr>" + tc(r("the end ")) + tc(fruitName()) + "</w:tr>")))));
	}

	// ---- two repeats in one paragraph: each counts its own instances

	@Test
	public void twoRepeatsSideBySide() throws Exception {
		String blocks = p(sdt("od:repeat=fruits", sdt("od:condition=cInStock", fruitName() + listSeparators()))
				+ r("; ")
				+ sdt("od:repeat=fruits", fruitName() + listSeparators()));
		assertEquals("apples and bananas; apples, bananas and cherries", textOf(fruit("apples+ bananas+ cherries-"), blocks));
	}

	// ---- speed: the count is worked out once for the part, not at each position condition

	/** 1,000 instances, every third hidden, three controls in each */
	@Test(timeout = 60000)
	public void aRepeatOfAThousand() throws Exception {
		StringBuilder spec = new StringBuilder();
		StringBuilder expected = new StringBuilder();
		int shown = 0;
		for (int i = 1; i <= 1000; i++) {
			spec.append(i > 1 ? " " : "").append("f").append(i).append(i % 3 == 0 ? "-" : "+");
			if (i % 3 != 0) shown++;
		}
		int n = 0;
		for (int i = 1; i <= 1000; i++) {
			if (i % 3 == 0) continue;
			n++;
			expected.append("f").append(i).append(n < shown - 1 ? ", " : n == shown - 1 ? " and " : "");
		}
		long start = System.currentTimeMillis();
		String text = textOf(fruit(spec.toString()), runLevelList());
		long took = System.currentTimeMillis() - start;
		assertEquals(expected.toString(), text);
		assertTrue("took " + took + " ms", took < 30000);
	}
}
