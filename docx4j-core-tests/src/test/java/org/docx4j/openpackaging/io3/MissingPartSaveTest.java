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

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.docx4j.openpackaging.exceptions.PartContentMissingException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.junit.Test;

/**
 * A package whose relationships name a binary part its zip doesn't hold (neurotic_docx_bench's d72fd74138:
 * _rels/.rels names docProps/thumbnail.jpeg, which isn't there; Word opens it).  It saves, without the part and with
 * the relationship as it had it.  Until 17.3.8 the save failed ("part '/docProps/thumbnail.jpeg' contents not found").
 */
public class MissingPartSaveTest {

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

	/** A new package with a thumbnail relationship whose part isn't in the zip */
	private static byte[] withMissingParts() throws Exception {
		byte[] plain = save(WordprocessingMLPackage.createPackage());
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(plain)); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
				byte[] b = in.readAllBytes();
				if (e.getName().equals("_rels/.rels")) {
					b = new String(b, StandardCharsets.UTF_8).replace("</Relationships>",
							"<Relationship Id=\"rIdThumb\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/thumbnail\""
							+ " Target=\"docProps/thumbnail.jpeg\"/></Relationships>").getBytes(StandardCharsets.UTF_8);
				} else if (e.getName().equals("[Content_Types].xml") && !new String(b, StandardCharsets.UTF_8).contains("Extension=\"jpeg\"")) {
					b = new String(b, StandardCharsets.UTF_8).replace("</Types>", "<Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/></Types>")
							.getBytes(StandardCharsets.UTF_8); // as a package with a thumbnail declares it
				}
				zip.putNextEntry(new ZipEntry(e.getName()));
				zip.write(b);
				zip.closeEntry();
			}
		}
		return out.toByteArray();
	}

	@Test public void partsTheZipLacksAreNotWrittenTheirRelationshipsKept() throws Exception {
		byte[] saved = save(WordprocessingMLPackage.load(new ByteArrayInputStream(withMissingParts())));
		assertNull(entry(saved, "docProps/thumbnail.jpeg"));
		assertTrue(entry(saved, "_rels/.rels").contains("docProps/thumbnail.jpeg"));
		assertNotNull(WordprocessingMLPackage.load(new ByteArrayInputStream(saved)).getMainDocumentPart().getContents());
	}

	/** Such a part's content, asked for, is a PartContentMissingException naming it; it was a NullPointerException */
	@Test public void aMissingPartsBytesAreANamedException() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(withMissingParts()));
		BinaryPart thumbnail = (BinaryPart) pkg.getParts().get(new PartName("/docProps/thumbnail.jpeg"));
		assertNotNull(thumbnail);
		try {
			thumbnail.getBytes();
			fail("no exception");
		} catch (PartContentMissingException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("/docProps/thumbnail.jpeg has no content")
					&& e.getMessage().contains("no entry docProps/thumbnail.jpeg"));
		}
	}
}
