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
package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.NodeList;

/**
 * A paragraph border's w:between is drawn between the paragraphs of its box in PDF output (17.3.8, Word round
 * bdrml1): above every paragraph but the first, with its w:space as padding on both sides.
 */
public class BetweenBorderTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final int[] FLAGS = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static String side(String name, String val) {
		return "<w:" + name + " w:val=\"" + val + "\" w:sz=\"6\" w:space=\"1\" w:color=\"000000\"/>";
	}

	private static String p(String pBdr, String text) {
		return "<w:p><w:pPr>" + pBdr + "</w:pPr><w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static org.w3c.dom.Document fo(String body, int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		org.docx4j.convert.out.FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg);
		foSettings.setApacheFopMime(org.docx4j.convert.out.FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new java.io.ByteArrayInputStream(baos.toByteArray()));
	}

	/** The innermost fo:block holding the text */
	private static Element block(org.w3c.dom.Document doc, String text) {
		NodeList nl = doc.getElementsByTagNameNS(FO, "block");
		Element found = null;
		for (int i = 0; i < nl.getLength(); i++) {
			Element e = (Element) nl.item(i);
			if (e.getTextContent().contains(text)) found = e; // document order: the last is the innermost
		}
		assertNotNull(text, found);
		return found;
	}

	@Test
	public void theBorderIsDrawnBetweenTheParagraphs() throws Exception {
		String bdr = "<w:pBdr>" + side("top", "double") + side("bottom", "double") + side("between", "double") + "</w:pBdr>";
		for (int flags : FLAGS) {
			org.w3c.dom.Document doc = fo(p(bdr, "first") + p(bdr, "second") + p(bdr, "third") + "<w:p/>", flags);
			Element first = block(doc, "first"), second = block(doc, "second"), third = block(doc, "third");
			assertFalse("flags " + flags, first.hasAttribute("border-top-style"));
			for (Element e : new Element[] { second, third }) {
				assertEquals("flags " + flags, "double", e.getAttribute("border-top-style"));
				assertEquals("flags " + flags, "2.25pt", e.getAttribute("border-top-width"));
				assertEquals("flags " + flags, "1pt", e.getAttribute("padding-top"));
			}
			assertEquals("flags " + flags, "1pt", first.getAttribute("padding-bottom"));
			assertEquals("flags " + flags, "1pt", second.getAttribute("padding-bottom"));
			assertFalse("flags " + flags, third.hasAttribute("padding-bottom"));
			// no hint reaches FOP
			NodeList all = doc.getElementsByTagNameNS(FO, "*");
			for (int i = 0; i < all.getLength(); i++) {
				NamedNodeMap attrs = all.item(i).getAttributes();
				for (int j = 0; j < attrs.getLength(); j++) {
					assertFalse(attrs.item(j).getNodeName(), attrs.item(j).getNodeName().startsWith("docx4j-between"));
				}
			}
		}
	}

	@Test
	public void aParagraphAloneHasNone() throws Exception {
		String bdr = "<w:pBdr>" + side("top", "single") + side("between", "single") + "</w:pBdr>";
		for (int flags : FLAGS) {
			org.w3c.dom.Document doc = fo(p(bdr, "alone") + "<w:p><w:r><w:t>plain</w:t></w:r></w:p>", flags);
			Element alone = block(doc, "alone"), plain = block(doc, "plain");
			assertFalse("flags " + flags, alone.hasAttribute("padding-bottom"));
			assertFalse("flags " + flags, plain.hasAttribute("border-top-style"));
		}
	}
}
