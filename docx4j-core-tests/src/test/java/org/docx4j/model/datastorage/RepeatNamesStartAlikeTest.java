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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.io.StringWriter;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.TextUtils;
import org.docx4j.XmlUtils;
import org.docx4j.customXmlProperties.DatastoreItem;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.opendope.ConditionsPart;
import org.docx4j.openpackaging.parts.opendope.XPathsPart;
import org.junit.Test;
import org.opendope.conditions.Condition;
import org.opendope.conditions.Conditions;
import org.opendope.conditions.Xpathref;
import org.opendope.xpaths.Xpaths;
import org.xml.sax.InputSource;

/**
 * Elements whose names start with the repeated element's name, bound inside the repeat. Until 17.3.10 their paths were
 * rewritten as if they were the repeated element's: /root[1]/itemCount[1] became /root[1]/item[2]Count[1], and binding failed;
 * /root[1]/item-total[1] became /root[1]/item[2]-total[1], a subtraction, which printed NaN. Found by docx4j-python.
 */
public class RepeatNamesStartAlikeTest {

	private static final String IMPLEMENTATION = "docx4j.model.datastorage.BindingHandler.Implementation";
	private static final String DATA = "{A1B2C3D4-0000-4000-8000-000000000070}";
	private static final String XML = "<root><item><n>A</n><sub><z>a1</z></sub><sub><z>a2</z></sub><subtotal>12</subtotal></item>"
			+ "<item><n>B</n><sub><z>b1</z></sub><subtotal>34</subtotal></item><itemCount>2</itemCount><item-total>46</item-total></root>";
	private static final String[][] XPATHS = { { "r1", "/root[1]/item" }, { "r2", "/root[1]/item[1]/sub" }, { "n", "/root[1]/item[1]/n[1]" },
			{ "count", "/root[1]/itemCount[1]" }, { "total", "/root[1]/item-total[1]" }, { "z", "/root[1]/item[1]/sub[1]/z[1]" },
			{ "subtotal", "/root[1]/item[1]/subtotal[1]" },
			{ "isB", "string(/root[1]/item[1]/n[1])='B' and number(/root[1]/itemCount[1])=2" },
			{ "either", "string(/root[1]/item[1]/n[1])='A' or string(/root[1]/item-total[1])='46'" },
			{ "both", "string(/root[1]/item[1]/n[1])='A' and string(/root[1]/itemCount[1])='2'" },
			{ "one", "string(/root[1]/item[1]/n[1])='A'" }, { "neither", "string(/root[1]/item[1]/n[1])='A' and string(/root[1]/itemCount[1])='3'" } };

	private int id = 100;

	/** A bound run-level control. */
	private String bound(String xpathId) {
		for (String[] xpath : XPATHS) {
			if (xpath[0].equals(xpathId)) {
				return "<w:sdt><w:sdtPr><w:tag w:val=\"od:xpath=" + xpathId + "\"/><w:id w:val=\"" + (id++) + "\"/><w:dataBinding w:xpath=\"" + xpath[1]
						+ "\" w:storeItemID=\"" + DATA + "\"/><w:text/></w:sdtPr><w:sdtContent><w:r><w:t>OLD</w:t></w:r></w:sdtContent></w:sdt>";
			}
		}
		throw new IllegalArgumentException(xpathId);
	}

	private String control(String tag, String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"" + tag + "\"/><w:id w:val=\"" + (id++) + "\"/></w:sdtPr><w:sdtContent>" + content + "</w:sdtContent></w:sdt>";
	}

	private static String text(String s) {
		return "<w:r><w:t xml:space=\"preserve\">" + s + "</w:t></w:r>";
	}

	private static void add(MainDocumentPart main, Part part, int n, String itemId) throws Exception {
		main.addTargetPart(part);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart(new PartName("/customXml/itemProps" + n + ".xml"));
		DatastoreItem item = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		item.setItemID(itemId);
		props.setJaxbElement(item);
		part.addTargetPart(props);
	}

	/** The text of the document made from this body. */
	private String generate(String binder, String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"
						+ body + "<w:p/></w:body></w:document>"));
		CustomXmlDataStorage storage = new CustomXmlDataStorageImpl();
		storage.setDocument(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(XML))));
		CustomXmlDataStoragePart data = new CustomXmlDataStoragePart(new PartName("/customXml/item1.xml"));
		data.setData(storage);
		add(main, data, 1, DATA);

		Xpaths xpaths = new Xpaths();
		for (String[] entry : XPATHS) {
			Xpaths.Xpath.DataBinding binding = new Xpaths.Xpath.DataBinding();
			binding.setXpath(entry[1]);
			binding.setStoreItemID(DATA);
			Xpaths.Xpath xpath = new Xpaths.Xpath();
			xpath.setId(entry[0]);
			xpath.setDataBinding(binding);
			xpaths.getXpath().add(xpath);
		}
		XPathsPart xpathsPart = new XPathsPart(new PartName("/customXml/item2.xml"));
		xpathsPart.setJaxbElement(xpaths);
		add(main, xpathsPart, 2, "{A1B2C3D4-0000-4000-8000-000000000071}");

		ConditionsPart conditionsPart = new ConditionsPart(new PartName("/customXml/item3.xml"));
		Conditions conditions = new Conditions();
		for (String xpathId : new String[] { "isB", "either", "both", "one", "neither" }) {
			Xpathref ref = new Xpathref();
			ref.setId(xpathId);
			Condition condition = new Condition();
			condition.setId("c-" + xpathId);
			condition.setParticle(ref);
			conditions.getCondition().add(condition);
		}
		conditionsPart.setJaxbElement(conditions);
		add(main, conditionsPart, 3, "{A1B2C3D4-0000-4000-8000-000000000072}");

		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
		String before = Docx4jProperties.getProperty(IMPLEMENTATION, "BindingTraverserNonXSLT");
		Docx4jProperties.setProperty(IMPLEMENTATION, binder);
		try {
			Docx4J.bind(pkg, new ByteArrayInputStream(XML.getBytes("UTF-8")), Docx4J.FLAG_BIND_INSERT_XML | Docx4J.FLAG_BIND_BIND_XML);
		} finally {
			Docx4jProperties.setProperty(IMPLEMENTATION, before);
		}
		StringWriter out = new StringWriter();
		TextUtils.extractText(pkg.getMainDocumentPart().getJaxbElement(), out);
		return out.toString().replaceAll("\\s+", " ").trim();
	}

	/** What a repeat over the items gives, holding this content. */
	private void check(String expected, String content) throws Exception {
		checkBody(expected, control("od:repeat=r1", content));
	}

	private void checkBody(String expected, String body) throws Exception {
		for (String binder : new String[] { "BindingTraverserXSLT", "BindingTraverserNonXSLT", "BindingTraverserStAX" }) {
			assertEquals(binder, expected, generate(binder, body));
		}
	}

	@Test
	public void besideTheRepeatedElement() throws Exception {
		check("A of 2, 46; B of 2, 46;", "<w:p>" + bound("n") + text(" of ") + bound("count") + text(", ") + bound("total") + text("; ") + "</w:p>");
	}

	@Test
	public void inARepeatInARepeat() throws Exception {
		check("A: a1 12 a2 12 B: b1 34", "<w:p>" + bound("n") + text(": ") + "</w:p>"
				+ control("od:repeat=r2", "<w:p>" + bound("z") + text(" ") + bound("subtotal") + text(" ") + "</w:p>"));
	}

	@Test
	public void inACondition() throws Exception {
		String[][] expected = { { "isB", "A B yes" }, { "either", "A yes B yes" }, { "one", "A yes B" }, { "neither", "A B" } };
		for (String[] e : expected) {
			check(e[1], "<w:p>" + bound("n") + text(" ") + "</w:p>" + control("od:condition=c-" + e[0], "<w:p>" + text("yes ") + "</w:p>"));
		}
	}

	/** Until 17.3.10 a string(..)='..' followed by an "and" or an "or" was always false, in a repeat or not. */
	@Test
	public void aConditionOfTwoParts() throws Exception {
		checkBody("start both", "<w:p>" + text("start ") + "</w:p>"
				+ control("od:condition=c-both", "<w:p>" + text("both ") + "</w:p>") + control("od:condition=c-neither", "<w:p>" + text("neither ") + "</w:p>"));
	}
}
