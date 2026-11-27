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
import java.io.StringWriter;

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
import org.junit.Test;
import org.xml.sax.InputSource;

/**
 * Issue 105: a prefix bound to a namespace URI that doesn't start with a letter, as in SharePoint's
 * document properties (each column's namespace is a GUID), failed in Xalan's XPath parser
 * (JDK-6919625); fixed in xalan-interpretive 11.0.1.
 */
public class NamespaceUriNotLetterLedTest {

	private static final String IMPL_PROPERTY = "docx4j.model.datastorage.BindingHandler.Implementation";
	/** The document's own data part. */
	private static final String DATA_ID = "{A1B2C3D4-0000-4000-8000-000000000105}";
	/** SharePoint's properties part, as in the issue. */
	private static final String PROPERTIES_ID = "{F992F247-E04A-4DBD-9676-4A6E51A53BB6}";
	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static final String GUID_NS = "25863374-67c0-4723-8c21-1fb7e315143b";

	/** The shape of SharePoint's customXml properties part. */
	private static final String PROPERTIES = "<p:properties xmlns:p=\"http://schemas.microsoft.com/office/2006/metadata/properties\""
			+ " xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">"
			+ "<documentManagement>"
			+ "<Current_x0020_Version xmlns=\"" + GUID_NS + "\">1.5</Current_x0020_Version>"
			+ "<Owner xmlns=\"x" + GUID_NS + "\">Legal</Owner>"
			+ "<Code xmlns=\"-urn:dash\">A-7</Code>"
			+ "</documentManagement></p:properties>";

	/** As Word writes them for SharePoint properties. */
	private static final String PREFIX_MAPPINGS = "xmlns:ns0='http://schemas.microsoft.com/office/2006/metadata/properties'"
			+ " xmlns:ns3='" + GUID_NS + "' xmlns:ns4='x" + GUID_NS + "' xmlns:ns5='-urn:dash'";

	private static final String VERSION_XPATH = "/ns0:properties[1]/documentManagement[1]/ns3:Current_x0020_Version[1]";
	private static final String OWNER_XPATH = "/ns0:properties[1]/documentManagement[1]/ns4:Owner[1]";
	private static final String CODE_XPATH = "/ns0:properties[1]/documentManagement[1]/ns5:Code[1]";

	private static CustomXmlDataStorage data(String xml) throws Exception {
		CustomXmlDataStorage data = new CustomXmlDataStorageImpl();
		data.setDocument(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(xml))));
		return data;
	}

	/** Each way docx4j evaluates an XPath against a custom XML part. */
	@Test
	public void xmlPartEvaluatesIt() throws Exception {
		CustomXmlDataStorageImpl part = (CustomXmlDataStorageImpl) data(PROPERTIES);

		assertEquals("1.5", part.xpathGetString(VERSION_XPATH, PREFIX_MAPPINGS));
		assertEquals("1.5", part.cachedXPathGetString(VERSION_XPATH, PREFIX_MAPPINGS));
		assertEquals(1, part.xpathGetNodes(VERSION_XPATH, PREFIX_MAPPINGS).size());
		assertTrue(part.cachedXPathGetBoolean("count(" + VERSION_XPATH + ")=1", PREFIX_MAPPINGS));
		assertTrue(part.cachedXPathGetBoolean("count(//ns3:Current_x0020_Version)=1", PREFIX_MAPPINGS));

		// a letter-led URI, as before
		assertEquals("Legal", part.cachedXPathGetString(OWNER_XPATH, PREFIX_MAPPINGS));
		// another character that isn't a letter
		assertEquals("A-7", part.cachedXPathGetString(CODE_XPATH, PREFIX_MAPPINGS));
	}

	private static String control(String alias, String xpath, String prefixMappings, String itemId) {
		return "<w:p><w:sdt><w:sdtPr><w:alias w:val=\"" + alias + "\"/><w:tag w:val=\"" + alias + "\"/><w:id w:val=\"" + alias.hashCode() + "\"/>"
				+ "<w:dataBinding w:prefixMappings=\"" + prefixMappings + "\" w:xpath=\"" + xpath + "\" w:storeItemID=\"" + itemId + "\"/><w:text/></w:sdtPr>"
				+ "<w:sdtContent><w:r><w:t>STALE " + alias + "</w:t></w:r></w:sdtContent></w:sdt></w:p>";
	}

	private static String propertyControl(String alias, String xpath) {
		return control(alias, xpath, PREFIX_MAPPINGS, PROPERTIES_ID);
	}

	private static void addDataPart(MainDocumentPart main, int n, String itemId, String xml) throws Exception {
		CustomXmlDataStoragePart cx = new CustomXmlDataStoragePart(new PartName("/customXml/item" + n + ".xml"));
		cx.setData(data(xml));
		main.addTargetPart(cx);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart(new PartName("/customXml/itemProps" + n + ".xml"));
		DatastoreItem dsi = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		dsi.setItemID(itemId);
		props.setJaxbElement(dsi);
		cx.addTargetPart(props);
	}

	/**
	 * A template stored in SharePoint: its own data, and controls bound to SharePoint's properties
	 * part, which bind through their storeItemID (the selector of the document's data skips them).
	 */
	private static WordprocessingMLPackage template() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString("<w:document " + W + "><w:body>"
				+ control("Customer", "/invoice[1]/customer[1]", "", DATA_ID)
				+ propertyControl("Version", VERSION_XPATH) + propertyControl("Owner", OWNER_XPATH)
				+ propertyControl("Code", CODE_XPATH)
				+ "</w:body></w:document>"));
		addDataPart(main, 1, DATA_ID, "<invoice><customer>Acme</customer></invoice>");
		addDataPart(main, 2, PROPERTIES_ID, PROPERTIES);

		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
	}

	private static void bindsIt(String implementation) throws Exception {
		WordprocessingMLPackage pkg = template();
		Docx4jProperties.setProperty(IMPL_PROPERTY, implementation);
		try {
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
		} finally {
			Docx4jProperties.setProperty(IMPL_PROPERTY, "BindingTraverserXSLT");
		}
		StringWriter sw = new StringWriter();
		TextUtils.extractText(pkg.getMainDocumentPart().getContents(), sw);
		String text = sw.toString();
		assertTrue(implementation + ": " + text, text.contains("Acme"));
		assertTrue(implementation + ": " + text, text.contains("1.5"));
		assertTrue(implementation + ": " + text, text.contains("Legal"));
		assertTrue(implementation + ": " + text, text.contains("A-7"));
		assertFalse(implementation + ": " + text, text.contains("STALE"));
	}

	@Test
	public void bindsItXSLT() throws Exception {
		bindsIt("BindingTraverserXSLT");
	}

	@Test
	public void bindsItNonXSLT() throws Exception {
		bindsIt("BindingTraverserNonXSLT");
	}

	@Test
	public void bindsItStAX() throws Exception {
		bindsIt("BindingTraverserStAX");
	}
}
