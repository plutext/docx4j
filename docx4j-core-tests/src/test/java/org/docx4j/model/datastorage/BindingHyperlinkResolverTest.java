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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.customXmlProperties.DatastoreItem;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.P.Hyperlink;
import org.docx4j.wml.R;
import org.docx4j.wml.Text;
import org.junit.Test;
import org.xml.sax.InputSource;

/**
 * A hyperlink made from bound text whose url holds '&amp;' (a query string's second parameter) or '&lt;'.  Until
 * 17.3.8 BindingHyperlinkResolver put the url into XML text and unmarshalled it, so such a url failed with an
 * UnmarshalException and the bind with it (PR #378).
 */
public class BindingHyperlinkResolverTest {

	private static final String URL = "https://example.com/?a=1&b=2&c=<3>";

	private static String textOf(Hyperlink hyperlink) {
		R run = (R) hyperlink.getContent().get(0);
		return ((Text) XmlUtils.unwrap(run.getContent().get(0))).getValue();
	}

	@Test
	public void aUrlWithAnAmpersandOrAngleBrackets() throws Exception {
		BindingHyperlinkResolver resolver = new BindingHyperlinkResolver();
		resolver.setHyperlinkStyle("Hyperlink");
		Hyperlink hyperlink = resolver.generateHyperlink("rId9", URL);

		assertEquals("rId9", hyperlink.getId());
		assertEquals(URL, textOf(hyperlink));
		assertEquals("Hyperlink", ((R) hyperlink.getContent().get(0)).getRPr().getRStyle().getVal());

		String xml = XmlUtils.marshaltoString(hyperlink, true, false);
		assertTrue(xml, xml.contains("?a=1&amp;b=2&amp;c=&lt;3&gt;</w:t>"));
		// and it reads back as it was
		Hyperlink again = (Hyperlink) XmlUtils.unmarshalString(xml);
		assertEquals(URL, textOf(again));
	}

	/** No style set: no style named (it was written as w:val="null") */
	@Test
	public void noStyleWhereNoneIsSet() throws Exception {
		Hyperlink hyperlink = new BindingHyperlinkResolver().generateHyperlink("rId9", URL);
		assertNull(((R) hyperlink.getContent().get(0)).getRPr());
		assertFalse(XmlUtils.marshaltoString(hyperlink, true, false).contains("null"));
	}

	/** The OpenAPI 3 resolver's internal link to a component, by its anchor */
	@Test
	public void anOpenAPI3ComponentReference() throws Exception {
		BindingHyperlinkResolverForOpenAPI3 resolver = new BindingHyperlinkResolverForOpenAPI3();
		resolver.setHyperlinkStyle("Hyperlink");
		String ref = "#/components/schemas/Terms&Conditions";
		Hyperlink hyperlink = resolver.generateHyperlink("_Terms_Conditions", ref);

		assertEquals("_Terms_Conditions", hyperlink.getAnchor());
		assertNull(hyperlink.getId());
		assertEquals(ref, textOf(hyperlink));

		// any other url goes to the superclass, as a relationship's id
		hyperlink = resolver.generateHyperlink("rId9", URL);
		assertEquals("rId9", hyperlink.getId());
		assertEquals(URL, textOf(hyperlink));
	}

	// a whole bind, through each binding implementation

	private static final String ITEM_ID = "{A1B2C3D4-0000-4000-8000-000000000378}";
	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String BOUND_URL = "https://example.com/?a=1&b=2";

	private static CustomXmlDataStoragePart xmlPart(String name, String xml) throws Exception {
		CustomXmlDataStoragePart part = new CustomXmlDataStoragePart(new PartName(name));
		CustomXmlDataStorage data = new CustomXmlDataStorageImpl();
		data.setDocument(XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(xml))));
		part.setData(data);
		return part;
	}

	/** A text control bound to text which holds a url with '&', saved and loaded again as a template is */
	private static WordprocessingMLPackage template() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		main.setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString("<w:document " + W + "><w:body>"
				+ "<w:sdt><w:sdtPr><w:tag w:val=\"od:xpath=x1\"/><w:id w:val=\"378\"/>"
				+ "<w:dataBinding w:xpath=\"/root[1]/link[1]\" w:storeItemID=\"" + ITEM_ID + "\"/><w:text/></w:sdtPr>"
				+ "<w:sdtContent><w:p><w:r><w:t>PLACEHOLDER</w:t></w:r></w:p></w:sdtContent></w:sdt>"
				+ "</w:body></w:document>"));

		CustomXmlDataStoragePart data = xmlPart("/customXml/item1.xml",
				"<root><link>See " + BOUND_URL.replace("&", "&amp;") + " for terms</link></root>");
		main.addTargetPart(data);
		CustomXmlDataStoragePropertiesPart props = new CustomXmlDataStoragePropertiesPart(new PartName("/customXml/itemProps1.xml"));
		DatastoreItem dsi = new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		dsi.setItemID(ITEM_ID);
		props.setJaxbElement(dsi);
		data.addTargetPart(props);
		main.addTargetPart(xmlPart("/customXml/item2.xml", "<xpaths xmlns=\"http://opendope.org/xpaths\">"
				+ "<xpath id=\"x1\"><dataBinding xpath=\"/root[1]/link[1]\" storeItemID=\"" + ITEM_ID + "\"/></xpath></xpaths>"));

		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(bos.toByteArray()));
	}

	@Test
	public void aBoundUrlWithAnAmpersand() throws Exception {
		final String implProperty = "docx4j.model.datastorage.BindingHandler.Implementation";
		String implBefore = Docx4jProperties.getProperties().getProperty(implProperty);
		String styleBefore = BindingHandler.getHyperlinkStyleId();
		BindingHandler.setHyperlinkStyle("Hyperlink"); // a bound url becomes a hyperlink only where a style is set
		try {
			for (String implementation : new String[] { "BindingTraverserXSLT", "BindingTraverserNonXSLT", "BindingTraverserStAX" }) {
				Docx4jProperties.setProperty(implProperty, implementation);
				WordprocessingMLPackage pkg = template();
				Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);

				String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
				assertTrue(implementation + ": " + xml, xml.contains("<w:hyperlink "));
				assertTrue(implementation + ": " + xml, xml.contains("?a=1&amp;b=2</w:t>"));

				List<String> targets = new ArrayList<String>();
				for (Relationship rel : pkg.getMainDocumentPart().getRelationshipsPart().getRelationships().getRelationship()) {
					if (rel.getType().endsWith("/hyperlink")) targets.add(rel.getTarget());
				}
				assertEquals(implementation, 1, targets.size());
				assertEquals(implementation, BOUND_URL, targets.get(0));
			}
		} finally {
			if (implBefore == null) {
				Docx4jProperties.getProperties().remove(implProperty);
			} else {
				Docx4jProperties.setProperty(implProperty, implBefore);
			}
			BindingHandler.setHyperlinkStyle(styleBefore);
		}
	}
}
