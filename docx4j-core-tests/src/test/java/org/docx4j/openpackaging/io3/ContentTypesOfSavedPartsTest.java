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
package org.docx4j.openpackaging.io3;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.junit.Test;

/**
 * A saved package's [Content_Types].xml has an Override only for the parts the save writes, those its relationships
 * reach.  Until 17.3.8 it kept one for a part no relationship reached, naming a part the package didn't hold
 * (neurotic_docx_bench: a styles.xml the input held but nothing pointed to; a redline's pictures, whose relationships
 * the compare sample replaces).
 */
public class ContentTypesOfSavedPartsTest {

	private static byte[] save(WordprocessingMLPackage pkg) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		pkg.save(out);
		return out.toByteArray();
	}

	private static String entry(byte[] zip, String name) throws Exception {
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
				if (e.getName().equals(name)) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
			}
		}
		return null;
	}

	/** A part whose relationship was removed: no Override for it, and the package's own content types as they were */
	@Test public void noOverrideForAPartNothingReaches() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		EndnotesPart endnotes = new EndnotesPart();
		endnotes.setJaxbElement(org.docx4j.jaxb.Context.getWmlObjectFactory().createCTEndnotes());
		pkg.getMainDocumentPart().addTargetPart(endnotes);
		assertTrue(entry(save(pkg), "[Content_Types].xml").contains("PartName=\"/word/endnotes.xml\""));

		pkg.getMainDocumentPart().getRelationshipsPart().removeRelationshipsByType(Namespaces.ENDNOTES);
		byte[] saved = save(pkg);
		assertFalse(entry(saved, "[Content_Types].xml").contains("/word/endnotes.xml"));
		assertTrue(entry(saved, "[Content_Types].xml").contains("PartName=\"/word/document.xml\""));
		assertNotNull("the package's content types untouched by the save",
				pkg.getContentTypeManager().getOverrideContentType().get(new URI("/word/endnotes.xml")));
		WordprocessingMLPackage.load(new ByteArrayInputStream(saved)); // still a package
	}

	/** A part the input held, with its Override, that no relationship points to: the saved package has neither */
	@Test public void noOverrideForAnUnreferencedPartOfTheInput() throws Exception {
		byte[] plain = save(WordprocessingMLPackage.createPackage());
		ByteArrayOutputStream withExtra = new ByteArrayOutputStream();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(plain)); ZipOutputStream out = new ZipOutputStream(withExtra)) {
			for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
				byte[] b = in.readAllBytes();
				if (e.getName().equals("[Content_Types].xml")) {
					b = new String(b, StandardCharsets.UTF_8).replace("</Types>",
							"<Override PartName=\"/word/styles2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/></Types>")
							.getBytes(StandardCharsets.UTF_8);
				}
				out.putNextEntry(new ZipEntry(e.getName()));
				out.write(b);
				out.closeEntry();
			}
			out.putNextEntry(new ZipEntry("word/styles2.xml"));
			out.write("<w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"/>".getBytes(StandardCharsets.UTF_8));
			out.closeEntry();
		}
		byte[] saved = save(WordprocessingMLPackage.load(new ByteArrayInputStream(withExtra.toByteArray())));
		assertFalse(entry(saved, "[Content_Types].xml").contains("styles2.xml"));
		assertTrue(entry(saved, "word/styles2.xml") == null);
	}
}
