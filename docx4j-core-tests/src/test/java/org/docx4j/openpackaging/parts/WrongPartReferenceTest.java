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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ErrorHandling;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.CTAltChunk;
import org.docx4j.wml.Document;
import org.docx4j.wml.Text;
import org.junit.Test;

/**
 * A relationship whose part is not of the class its type calls for (the main document part, named as an altChunk or
 * as a header), and a main part whose content can't be read: what can be done is done, the rest left as it is.
 */
public class WrongPartReferenceTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"";

	private static WordprocessingMLPackage pkg(String body, String relType) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		Relationship self = new org.docx4j.relationships.ObjectFactory().createRelationship();
		self.setId("rIdSelf");
		self.setType(relType);
		self.setTarget("document.xml");
		pkg.getMainDocumentPart().getRelationshipsPart().getRelationships().getRelationship().add(self);
		return pkg;
	}

	private static String html(WordprocessingMLPackage pkg) throws Exception {
		HTMLSettings settings = Docx4J.createHTMLSettings();
		settings.setOpcPackage(pkg);
		settings.setErrorHandling(ErrorHandling.STRICT);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toHTML(settings, out, Docx4J.FLAG_EXPORT_PREFER_NONXSL);
		return new String(out.toByteArray(), StandardCharsets.UTF_8);
	}

	/** An altChunk whose relationship names the main document part: left as it is; the other content kept. */
	@Test
	public void anAltChunkNamingTheMainPart() throws Exception {
		WordprocessingMLPackage pkg = pkg("<w:p><w:r><w:t>BEFORE</w:t></w:r></w:p><w:altChunk r:id=\"rIdSelf\"/>"
				+ "<w:p><w:r><w:t>AFTER</w:t></w:r></w:p>", Namespaces.AF);
		pkg.getMainDocumentPart().convertAltChunks();
		List<Object> body = pkg.getMainDocumentPart().getContent();
		assertEquals(3, body.size());
		assertTrue(XmlUtils.unwrap(body.get(1)) instanceof CTAltChunk);
	}

	/** A section's header reference naming the main document part: no header; the document converts. */
	@Test
	public void aHeaderReferenceNamingTheMainPart() throws Exception {
		WordprocessingMLPackage pkg = pkg("<w:p><w:r><w:t>BODY TEXT</w:t></w:r></w:p>"
				+ "<w:sectPr><w:headerReference w:type=\"default\" r:id=\"rIdSelf\"/>"
				+ "<w:footerReference w:type=\"default\" r:id=\"rIdSelf\"/></w:sectPr>", Namespaces.HEADER);
		String html = html(pkg);
		assertTrue(html, html.contains("BODY TEXT"));
		assertNull(pkg.getDocumentModel().getSections().get(0).getHeaderFooterPolicy().getDefaultHeader());
		assertNull(pkg.getDocumentModel().getSections().get(0).getHeaderFooterPolicy().getDefaultFooter());
	}

	/** The main part's XML can't be read: TraversalUtil.visit walks what it can (a header), not the body. */
	@Test
	public void aMainPartThatCantBeRead() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().addParagraphOfText("BODY");
		HeaderPart hp = new HeaderPart();
		hp.setJaxbElement((org.docx4j.wml.Hdr) XmlUtils.unmarshalString(
				"<w:hdr " + W + "><w:p><w:r><w:t>HEADER</w:t></w:r></w:p></w:hdr>"));
		pkg.getMainDocumentPart().addTargetPart(hp);
		ByteArrayOutputStream saved = new ByteArrayOutputStream();
		pkg.save(saved);

		// the same zip, its main part's XML cut short
		ByteArrayOutputStream broken = new ByteArrayOutputStream();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(saved.toByteArray()));
				ZipOutputStream out = new ZipOutputStream(broken)) {
			for (ZipEntry e; (e = in.getNextEntry()) != null;) {
				byte[] bytes = in.readAllBytes();
				if (e.getName().equals("word/document.xml")) bytes = "<w:document xmlns:w=\"x\"><w:body".getBytes(StandardCharsets.UTF_8);
				out.putNextEntry(new ZipEntry(e.getName()));
				out.write(bytes);
				out.closeEntry();
			}
		}
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(broken.toByteArray()));
		assertNull(loaded.getMainDocumentPart().getJaxbElement());

		final List<String> texts = new ArrayList<String>();
		TraversalUtil.visit(loaded, false, new TraversalUtil.CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				if (o instanceof Text) texts.add(((Text) o).getValue());
				return null;
			}
		});
		assertEquals("[HEADER]", texts.toString());
	}
}
