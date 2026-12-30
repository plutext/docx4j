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

import java.io.File;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.customXmlProperties.DatastoreItem;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.opendope.XPathsPart;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.opendope.xpaths.Xpaths;

/**
 * A rich-text control linked by w15:dataBinding to a whole document in the data ({@link LinkedDocument}): left, in both
 * directions. The file is an input of docx4j's Word round delcount-w2; Word shows the document's text there.
 */
public class LinkedDocumentTest {

	private static final String IMPLEMENTATION = "docx4j.model.datastorage.BindingHandler.Implementation";
	private static final String[] BINDERS = { "BindingTraverserXSLT", "BindingTraverserNonXSLT", "BindingTraverserStAX" };
	private static final String STORE = "{B1D0F00D-0000-4000-8000-000000000001}", XPATH = "/p:root[1]/p:rich[1]", PREFIXES = "xmlns:p='urn:probe:bind'";
	private static final String AS_WORD = "od:xpath=x1&amp;od:progid=Word.Document";

	/** The document, its control given this tag, and an XPaths part for it. */
	private static WordprocessingMLPackage load(String tag) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(System.getProperty("user.dir") + "/src/test/resources/OpenDoPE/w15-linked-document.docx"));
		if (tag == null) return pkg;
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(xml(pkg).replace("w:tag w:val=\"RT1\"", "w:tag w:val=\"" + tag + "\"")));
		Xpaths.Xpath.DataBinding binding = new Xpaths.Xpath.DataBinding();
		binding.setXpath(XPATH);
		binding.setPrefixMappings(PREFIXES);
		binding.setStoreItemID(STORE);
		Xpaths.Xpath xpath = new Xpaths.Xpath();
		xpath.setId("x1");
		xpath.setDataBinding(binding);
		Xpaths xpaths = new Xpaths();
		xpaths.getXpath().add(xpath);
		XPathsPart part = new XPathsPart(new PartName("/customXml/item9.xml"));
		part.setJaxbElement(xpaths);
		pkg.getMainDocumentPart().addTargetPart(part);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart(new PartName("/customXml/itemProps9.xml"));
		DatastoreItem item = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		item.setItemID("{A1B2C3D4-0000-4000-8000-000000000050}");
		props.setJaxbElement(item);
		part.addTargetPart(props);
		return pkg;
	}

	private static String xml(WordprocessingMLPackage pkg) {
		return XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
	}

	private static String data(WordprocessingMLPackage pkg) throws Exception {
		return pkg.getCustomXmlDataStorageParts().get(STORE.toLowerCase()).xpathGetString(XPATH, PREFIXES);
	}

	private static String bound(String tag, String binder) throws Exception {
		WordprocessingMLPackage pkg = load(tag);
		String before = Docx4jProperties.getProperty(IMPLEMENTATION, "BindingTraverserNonXSLT");
		Docx4jProperties.setProperty(IMPLEMENTATION, binder);
		try {
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
		} finally {
			Docx4jProperties.setProperty(IMPLEMENTATION, before);
		}
		return xml(pkg);
	}

	@Test
	public void theControlIsLeft() throws Exception {
		for (String binder : BINDERS) {
			for (String tag : new String[] { null, "od:xpath=x1" }) {
				String xml = bound(tag, binder);
				assertFalse(binder + ", " + tag, xml.contains("&lt;pkg:package"));
				assertTrue(binder + ", " + tag, xml.contains("RT1_STALE_SURFACE"));
			}
			assertTrue(binder, bound(AS_WORD, binder).contains("altChunk"));
		}
	}

	@Test
	public void theDataIsLeft() throws Exception {
		WordprocessingMLPackage pkg = load("od:xpath=x1");
		String before = data(pkg);
		assertTrue(before, before.contains("<pkg:package"));
		new UpdateXmlFromDocumentSurface(pkg, false).updateCustomXmlParts();
		assertEquals(before, data(pkg));

		pkg = load(AS_WORD);
		new UpdateXmlFromDocumentSurface(pkg, false).updateCustomXmlParts();
		assertTrue(data(pkg), data(pkg).contains("<pkg:package") && data(pkg).contains("RT1_STALE_SURFACE"));
	}
}
