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
package org.docx4j.openpackaging.parts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.docx4j.XmlUtils;
import org.docx4j.model.datastorage.CustomXmlDataStorageImpl;
import org.junit.Test;
import org.w3c.dom.Document;

/**
 * Issue 703: XmlPart's XPath cache keeps the DTM of its document between evaluations (with
 * xalan-interpretive 11.0.1 or later, whose CachedXPathAPI caches it), so what changes the document
 * discards it. With xalan-interpretive 11.0.0 nothing was cached, and these pass either way.
 */
public class XmlPartXPathCacheTest {

	private static Document parse(String xml) throws Exception {
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
	}

	private static CustomXmlDataStorageImpl part(String xml) throws Exception {
		CustomXmlDataStorageImpl part = new CustomXmlDataStorageImpl();
		part.setDocument(parse(xml));
		return part;
	}

	@Test
	public void setNodeValueAtXPathIsSeenByTheNextEvaluation() throws Exception {
		CustomXmlDataStorageImpl part = part("<a><b>1</b><c>x</c></a>");
		assertEquals("1", part.cachedXPathGetString("/a/b", ""));
		assertTrue(part.cachedXPathGetBoolean("count(/a/b[text()='1'])=1", ""));

		assertTrue(part.setNodeValueAtXPath("/a/b", "2", ""));

		assertEquals("2", part.cachedXPathGetString("/a/b", ""));
		assertTrue(part.cachedXPathGetBoolean("count(/a/b[text()='2'])=1", ""));
	}

	@Test
	public void setDocumentIsSeenByTheNextEvaluation() throws Exception {
		CustomXmlDataStorageImpl part = part("<a><b>1</b></a>");
		assertEquals("1", part.cachedXPathGetString("/a/b", ""));

		part.setDocument(parse("<a><b>2</b><b>3</b></a>"));
		assertEquals("2", part.cachedXPathGetString("/a/b", ""));
		assertTrue(part.cachedXPathGetBoolean("count(/a/b)=2", ""));

		part.setDocument(new ByteArrayInputStream("<a><b>4</b></a>".getBytes(StandardCharsets.UTF_8)));
		assertEquals("4", part.cachedXPathGetString("/a/b", ""));
	}

	/** The documented way to change the DOM in place: discard, then evaluate. */
	@Test
	public void anInPlaceChangeIsSeenAfterADiscard() throws Exception {
		CustomXmlDataStorageImpl part = part("<a><b>1</b></a>");
		assertTrue(part.cachedXPathGetBoolean("count(/a/b)=1", ""));

		Document doc = part.getDocument();
		doc.getDocumentElement().appendChild(doc.createElement("b"));
		part.discardCacheXPathObject();

		assertTrue(part.cachedXPathGetBoolean("count(/a/b)=2", ""));
	}
}
