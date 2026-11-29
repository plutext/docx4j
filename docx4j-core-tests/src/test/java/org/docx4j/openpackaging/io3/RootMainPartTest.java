/*
 * Copyright 2026, Plutext Pty Ltd.
 *
 * This file is part of docx4j.
 *
 * docx4j is licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 *
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.docx4j.openpackaging.io3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.docx4j.openpackaging.io3.stores.UnzippedPartStore;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.junit.Test;

/**
 * A package whose main part sits at the package root ({@code /document.xml}, its relationships {@code /_rels/document.xml.rels}):
 * what it relates is read, and a save keeps it (CR-089 phase 6, class AH). The package is built here.
 */
public class RootMainPartTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	private static final String R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
	private static final String PR = "http://schemas.openxmlformats.org/package/2006/relationships";
	private static final String CT = "application/vnd.openxmlformats-officedocument.wordprocessingml.";
	private static final String DECL = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";

	/** The entries of a docx with its main part, styles and a header all at the root. */
	private static Map<String, String> entries() {
		Map<String, String> e = new LinkedHashMap<String, String>();
		e.put("[Content_Types].xml", DECL + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
				+ "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
				+ "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
				+ "<Override PartName=\"/document.xml\" ContentType=\"" + CT + "document.main+xml\"/>"
				+ "<Override PartName=\"/styles.xml\" ContentType=\"" + CT + "styles+xml\"/>"
				+ "<Override PartName=\"/header1.xml\" ContentType=\"" + CT + "header+xml\"/>"
				+ "</Types>");
		e.put("_rels/.rels", DECL + "<Relationships xmlns=\"" + PR + "\">"
				+ "<Relationship Id=\"rId1\" Type=\"" + R + "/officeDocument\" Target=\"document.xml\"/>"
				+ "</Relationships>");
		e.put("_rels/document.xml.rels", DECL + "<Relationships xmlns=\"" + PR + "\">"
				+ "<Relationship Id=\"rId1\" Type=\"" + R + "/styles\" Target=\"styles.xml\"/>"
				+ "<Relationship Id=\"rId2\" Type=\"" + R + "/header\" Target=\"header1.xml\"/>"
				+ "</Relationships>");
		e.put("document.xml", DECL + "<w:document xmlns:w=\"" + W + "\" xmlns:r=\"" + R + "\"><w:body>"
				+ "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>BODY</w:t></w:r></w:p>"
				+ "<w:sectPr><w:headerReference w:type=\"default\" r:id=\"rId2\"/></w:sectPr>"
				+ "</w:body></w:document>");
		e.put("styles.xml", DECL + "<w:styles xmlns:w=\"" + W + "\">"
				+ "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"Heading1\"><w:name w:val=\"heading 1\"/><w:basedOn w:val=\"Normal\"/></w:style>"
				+ "</w:styles>");
		e.put("header1.xml", DECL + "<w:hdr xmlns:w=\"" + W + "\"><w:p><w:r><w:t>HEADER</w:t></w:r></w:p></w:hdr>");
		return e;
	}

	private static byte[] zipped() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			for (Map.Entry<String, String> e : entries().entrySet()) {
				zip.putNextEntry(new ZipEntry(e.getKey()));
				zip.write(e.getValue().getBytes(StandardCharsets.UTF_8));
				zip.closeEntry();
			}
		}
		return out.toByteArray();
	}

	private static Map<String, String> entriesOf(byte[] zip) throws Exception {
		Map<String, String> found = new LinkedHashMap<String, String>();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
				found.put(e.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
			}
		}
		return found;
	}

	/** The main part at the root, with the styles and the header its relationships name. */
	private static void assertWired(OpcPackage opc) throws Exception {
		WordprocessingMLPackage pkg = (WordprocessingMLPackage) opc;
		MainDocumentPart main = pkg.getMainDocumentPart();
		assertNotNull(main);
		assertEquals("/document.xml", main.getPartName().getName());

		RelationshipsPart rels = main.getRelationshipsPart(false);
		assertNotNull("the main part's relationships were not read", rels);
		assertEquals("/_rels/document.xml.rels", rels.getPartName().getName());
		assertEquals(2, rels.getRelationships().getRelationship().size());

		StyleDefinitionsPart styles = main.getStyleDefinitionsPart(false);
		assertNotNull("no styles part", styles);
		assertEquals("/styles.xml", styles.getPartName().getName());
		assertNotNull(styles.getStyleById("Heading1"));

		Part header = pkg.getParts().get(new PartName("/header1.xml"));
		assertTrue("no header part", header instanceof HeaderPart);
		assertTrue(rels.getPart("rId2") == header);
		assertEquals(1, ((HeaderPart) header).getContent().size());

		assertEquals(3, pkg.getParts().getParts().size());
	}

	@Test
	public void relationshipsNameOfAFolderedPart() {
		assertEquals("word/_rels/document.xml.rels", PartName.getRelationshipsPartName("word/document.xml"));
		assertEquals("/word/_rels/document.xml.rels", PartName.getRelationshipsPartName("/word/document.xml"));
		assertEquals("ppt/slides/_rels/slide1.xml.rels", PartName.getRelationshipsPartName("ppt/slides/slide1.xml"));
		assertEquals("/ppt/slides/_rels/slide1.xml.rels", PartName.getRelationshipsPartName("/ppt/slides/slide1.xml"));
	}

	/** A root part's relationships are named in the form the part was: a leading slash in, one out; none in, none out. */
	@Test
	public void relationshipsNameOfARootPart() {
		assertEquals("/_rels/document.xml.rels", PartName.getRelationshipsPartName("/document.xml"));
		assertEquals("_rels/document.xml.rels", PartName.getRelationshipsPartName("document.xml"));
	}

	@Test
	public void loadsWhatTheRootMainPartRelates() throws Exception {
		assertWired(OpcPackage.load(new ByteArrayInputStream(zipped())));
	}

	@Test
	public void saveKeepsTheRootMainPartsRelationships() throws Exception {
		OpcPackage pkg = OpcPackage.load(new ByteArrayInputStream(zipped()));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		pkg.save(out);

		Map<String, String> saved = entriesOf(out.toByteArray());
		for (String name : saved.keySet()) assertFalse("entry " + name, name.startsWith("/"));
		assertTrue(saved.keySet().toString(), saved.containsKey("document.xml"));
		assertTrue(saved.keySet().toString(), saved.containsKey("_rels/document.xml.rels"));
		assertTrue(saved.keySet().toString(), saved.containsKey("styles.xml"));
		assertTrue(saved.keySet().toString(), saved.containsKey("header1.xml"));
		assertTrue(saved.get("[Content_Types].xml"), saved.get("[Content_Types].xml").contains("PartName=\"/document.xml\""));
		assertTrue(saved.get("_rels/.rels"), saved.get("_rels/.rels").contains("Target=\"document.xml\""));

		assertWired(OpcPackage.load(new ByteArrayInputStream(out.toByteArray())));
	}

	/** The same package as a folder. */
	@Test
	public void loadsFromAnUnzippedPackage() throws Exception {
		File dir = Files.createTempDirectory("root-main-part").toFile();
		for (Map.Entry<String, String> e : entries().entrySet()) {
			File f = new File(dir, e.getKey());
			f.getParentFile().mkdirs();
			Files.write(f.toPath(), e.getValue().getBytes(StandardCharsets.UTF_8));
		}
		assertWired(new Load3(new UnzippedPartStore(dir)).get());
	}

	/** The legacy loader takes the same name. */
	@Test
	@SuppressWarnings("deprecation")
	public void legacyLoaderReadsThemToo() throws Exception {
		assertWired(new org.docx4j.openpackaging.io.LoadFromZipNG().get(new ByteArrayInputStream(zipped())));
	}
}
