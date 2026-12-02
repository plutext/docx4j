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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.docx4j.convert.out.flatOpcXml.FlatOpcXmlCreator;
import org.docx4j.openpackaging.exceptions.PartContentMissingException;
import org.docx4j.openpackaging.io3.stores.UnzippedPartStore;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.XmlPart;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.wml.CTFootnotes;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * A package whose relationships name a part its zip doesn't hold.  A binary one (neurotic_docx_bench's d72fd74138:
 * _rels/.rels names docProps/thumbnail.jpeg, which isn't there; Word opens it): it saves, without the part and with
 * the relationship as it had it.  Until 17.3.8 the save failed ("part '/docProps/thumbnail.jpeg' contents not found").
 * An XML one the same (a footnotes part, a header; Word opens these too, round dx17-mp-w1): it loads, the part's
 * content null (a JAXB part, as it always was) or a PartContentMissingException (one read as DOM), and it saves as
 * the binary one does.  Until 17.3.8 a footnotes part missing so failed the save, and a header with only the xml
 * Default failed the load.
 */
public class MissingPartSaveTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	private static final String RELS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/";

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

	/** A new package of one paragraph, each named entry rewritten, and the entries given added */
	private static byte[] edited(Map<String, UnaryOperator<String>> edits, Map<String, String> added) throws Exception {
		WordprocessingMLPackage created = WordprocessingMLPackage.createPackage();
		created.getMainDocumentPart().addParagraphOfText("One paragraph.");
		byte[] plain = save(created);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		int edited = 0;
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(plain)); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
				byte[] b = in.readAllBytes();
				UnaryOperator<String> edit = edits.get(e.getName());
				if (edit != null) {
					String before = new String(b, StandardCharsets.UTF_8);
					String after = edit.apply(before);
					assertFalse(e.getName() + " not edited", before.equals(after));
					b = after.getBytes(StandardCharsets.UTF_8);
					edited++;
				}
				zip.putNextEntry(new ZipEntry(e.getName()));
				zip.write(b);
				zip.closeEntry();
			}
			if (added != null) {
				for (Map.Entry<String, String> a : added.entrySet()) {
					zip.putNextEntry(new ZipEntry(a.getKey()));
					zip.write(a.getValue().getBytes(StandardCharsets.UTF_8));
					zip.closeEntry();
				}
			}
		}
		assertEquals("entries edited", edits.size(), edited);
		return out.toByteArray();
	}

	private static UnaryOperator<String> relationship(String id, String type, String target) {
		return s -> s.replace("</Relationships>", "<Relationship Id=\"" + id + "\" Type=\"" + type + "\" Target=\"" + target + "\"/></Relationships>");
	}

	/** The Default the package needs for this extension, where it hasn't it */
	private static String withDefault(String contentTypes, String extension, String contentType) {
		if (contentTypes.contains("Extension=\"" + extension + "\"")) return contentTypes;
		return contentTypes.replace("</Types>", "<Default Extension=\"" + extension + "\" ContentType=\"" + contentType + "\"/></Types>");
	}

	/** A new package with a thumbnail relationship whose part isn't in the zip */
	private static byte[] withMissingParts() throws Exception {
		Map<String, UnaryOperator<String>> edits = new LinkedHashMap<String, UnaryOperator<String>>();
		edits.put("_rels/.rels", relationship("rIdThumb", "http://schemas.openxmlformats.org/package/2006/relationships/metadata/thumbnail", "docProps/thumbnail.jpeg"));
		edits.put("[Content_Types].xml", s -> withDefault(s, "jpeg", "image/jpeg") + "\n"); // as a package with a thumbnail declares it
		return edited(edits, null);
	}

	/**
	 * A footnotes relationship and an Override for /word/footnotes.xml, which the zip doesn't hold (the probe mp-01);
	 * referenced, the paragraph has a w:footnoteReference as well (mp-02)
	 */
	private static byte[] withMissingFootnotes(boolean referenced) throws Exception {
		Map<String, UnaryOperator<String>> edits = new LinkedHashMap<String, UnaryOperator<String>>();
		edits.put("word/_rels/document.xml.rels", relationship("rIdFn", RELS + "footnotes", "footnotes.xml"));
		edits.put("[Content_Types].xml", s -> s.replace("</Types>", "<Override PartName=\"/word/footnotes.xml\""
				+ " ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.footnotes+xml\"/></Types>"));
		if (referenced) {
			edits.put("word/document.xml", s -> s.replaceFirst("</w:p>", "<w:r><w:footnoteReference w:id=\"1\"/></w:r></w:p>"));
		}
		return edited(edits, null);
	}

	/**
	 * A header relationship to word/header9.xml, which the zip doesn't hold, its content type the xml Default's alone
	 * (the probe mp-03); referenced, the sectPr has a w:headerReference to it (mp-04)
	 */
	private static byte[] withMissingHeader(boolean referenced) throws Exception {
		Map<String, UnaryOperator<String>> edits = new LinkedHashMap<String, UnaryOperator<String>>();
		edits.put("word/_rels/document.xml.rels", relationship("rIdHdr", RELS + "header", "header9.xml"));
		edits.put("[Content_Types].xml", s -> withDefault(s, "xml", "application/xml") + "\n");
		if (referenced) {
			edits.put("word/document.xml", s -> s.replaceFirst("(<w:sectPr[^>]*>)",
					"$1<w:headerReference xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" w:type=\"default\" r:id=\"rIdHdr\"/>"));
		}
		return edited(edits, null);
	}

	/** Reads the part's content, whichever kind of part it is */
	private static Object content(Part part) throws Exception {
		if (part instanceof JaxbXmlPart) return ((JaxbXmlPart<?>) part).getContents();
		if (part instanceof CustomXmlDataStoragePart) return ((CustomXmlDataStoragePart) part).getData();
		if (part instanceof XmlPart) return ((XmlPart) part).getDocument();
		return ((BinaryPart) part).getBytes();
	}

	private static void assertContentMissing(Part part, String name) throws Exception {
		assertNotNull(name + " is a part of the package", part);
		assertTrue(part.isContentMissing());
		if (part instanceof JaxbXmlPart) {
			// a JAXB part's content is null, as it always was: its callers take null as "no such content"
			assertNull(((JaxbXmlPart<?>) part).getContents());
			return;
		}
		try {
			Object content = content(part);
			fail("no exception: " + content);
		} catch (PartContentMissingException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith(name + " has no content")
					&& e.getMessage().contains("no entry " + name.substring(1)));
		}
	}

	/**
	 * The package loads; the part is in it, its content null (a JAXB part) or a PartContentMissingException naming it
	 * (one read as DOM); the save has no entry
	 * for it, and the relationship as it was; and what was saved loads again, the same: so an Override the package had
	 * for the part is kept with the relationship, as without it the part the relationship names has no content type
	 * (refused at load), or the xml Default's (not the FootnotesPart a footnotes relationship's target has to be).
	 */
	private static void loadsAndSavesWithout(byte[] docx, String name, String relationshipTarget) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
		assertContentMissing(pkg.getParts().get(new PartName(name)), name);

		byte[] saved = save(pkg);
		assertNull(entry(saved, name.substring(1)));
		assertTrue(entry(saved, "word/_rels/document.xml.rels").contains("Target=\"" + relationshipTarget + "\""));
		assertEquals(entry(docx, "[Content_Types].xml").contains("PartName=\"" + name + "\""),
				entry(saved, "[Content_Types].xml").contains("PartName=\"" + name + "\""));

		WordprocessingMLPackage again = WordprocessingMLPackage.load(new ByteArrayInputStream(saved));
		assertNotNull(again.getMainDocumentPart().getContents());
		Part part = again.getParts().get(new PartName(name));
		assertContentMissing(part, name);
		assertEquals(pkg.getParts().get(new PartName(name)).getClass(), part.getClass());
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

	/** Until 17.3.8: getContents() null, and the save failed, "Failed to add parts from relationships of /" */
	@Test public void aMissingFootnotesPartNothingRefersTo() throws Exception {
		loadsAndSavesWithout(withMissingFootnotes(false), "/word/footnotes.xml", "footnotes.xml");
	}

	@Test public void aMissingFootnotesPartAFootnoteReferenceRefersTo() throws Exception {
		byte[] docx = withMissingFootnotes(true);
		loadsAndSavesWithout(docx, "/word/footnotes.xml", "footnotes.xml");
		assertTrue(entry(save(WordprocessingMLPackage.load(new ByteArrayInputStream(docx))), "word/document.xml").contains("footnoteReference"));
	}

	/** Until 17.3.8 the load failed: "Failed to getPart", a NullPointerException its cause */
	@Test public void aMissingHeaderNothingRefersTo() throws Exception {
		loadsAndSavesWithout(withMissingHeader(false), "/word/header9.xml", "header9.xml");
	}

	@Test public void aMissingHeaderTheSectPrRefersTo() throws Exception {
		byte[] docx = withMissingHeader(true);
		loadsAndSavesWithout(docx, "/word/header9.xml", "header9.xml");
		assertTrue(entry(save(WordprocessingMLPackage.load(new ByteArrayInputStream(docx))), "word/document.xml").contains("headerReference"));
	}

	/**
	 * A JAXB part's content (getContents(), getJaxbElement(), getReadableContents()) is null for such a part, as it
	 * always was (a missing XML part read as DOM, which failed the load, throws PartContentMissingException): the
	 * callers that take a null as "no such content" go on as they did, the conversion's copy (CR-089 R), the text
	 * model, the fonts and styles in use and the PDF and HTML exports' notes among them.  A content read that threw
	 * failed the whole PDF under strict error handling.  The part is what its content type makes it.
	 */
	@Test public void getJaxbElementOfAMissingPartIsNullAsItWas() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(withMissingFootnotes(true)));
		FootnotesPart footnotes = pkg.getMainDocumentPart().getFootnotesPart();
		assertNotNull(footnotes);
		assertTrue(footnotes.isContentMissing());
		assertNull(footnotes.getJaxbElement());
		assertNull(footnotes.getContents());
		assertNull(footnotes.getReadableContents("read"));
		assertNotNull(pkg.getMainDocumentPart().fontsInUse());
		assertNotNull(pkg.getMainDocumentPart().getStylesInUse());
	}

	/** Given content, such a part is a part like any other: written, with its Override */
	@Test public void aMissingPartGivenContentIsSaved() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(withMissingFootnotes(false)));
		FootnotesPart footnotes = pkg.getMainDocumentPart().getFootnotesPart();
		assertTrue(footnotes.isContentMissing());
		footnotes.setJaxbElement(new CTFootnotes());
		assertFalse(footnotes.isContentMissing());
		assertNotNull(footnotes.getContents());

		byte[] saved = save(pkg);
		assertTrue(entry(saved, "word/footnotes.xml"), entry(saved, "word/footnotes.xml").contains("footnotes"));
		assertTrue(entry(saved, "[Content_Types].xml").contains("PartName=\"/word/footnotes.xml\""));
		FootnotesPart again = WordprocessingMLPackage.load(new ByteArrayInputStream(saved)).getMainDocumentPart().getFootnotesPart();
		assertFalse(again.isContentMissing());
		assertNotNull(again.getContents());
	}

	/**
	 * A custom XML store whose properties part (the one holding its item id) the zip doesn't hold: the load reads the
	 * item id of each store, and here has none to read.  Until 17.3.8 the load failed, a NullPointerException.
	 */
	@Test public void aStoreWhosePropertiesPartIsMissingLoads() throws Exception {
		Map<String, UnaryOperator<String>> edits = new LinkedHashMap<String, UnaryOperator<String>>();
		edits.put("word/_rels/document.xml.rels", relationship("rIdStore", RELS + "customXml", "../customXml/item1.xml"));
		edits.put("[Content_Types].xml", s -> withDefault(s, "xml", "application/xml").replace("</Types>",
				"<Override PartName=\"/customXml/itemProps1.xml\""
				+ " ContentType=\"application/vnd.openxmlformats-officedocument.customXmlProperties+xml\"/></Types>"));
		Map<String, String> added = new LinkedHashMap<String, String>();
		added.put("customXml/item1.xml", "<data xmlns=\"urn:example\">x</data>");
		added.put("customXml/_rels/item1.xml.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
				+ "<Relationship Id=\"rId1\" Type=\"" + RELS + "customXmlProps\" Target=\"itemProps1.xml\"/></Relationships>");

		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(edited(edits, added)));
		assertContentMissing(pkg.getParts().get(new PartName("/customXml/itemProps1.xml")), "/customXml/itemProps1.xml");

		byte[] saved = save(pkg);
		assertNull(entry(saved, "customXml/itemProps1.xml"));
		assertTrue(entry(saved, "customXml/item1.xml").contains("urn:example"));
		assertTrue(entry(saved, "customXml/_rels/item1.xml.rels").contains("itemProps1.xml"));
		assertNotNull(WordprocessingMLPackage.load(new ByteArrayInputStream(saved)).getParts().get(new PartName("/customXml/item1.xml")));
	}

	/** Whatever the part store: a save to a directory leaves the parts out as a save to a zip does.  Until 17.3.8 it failed. */
	@Test public void toADirectoryMissingPartsAreNotWrittenEither() throws Exception {
		for (byte[] docx : new byte[][] { withMissingParts(), withMissingFootnotes(true), withMissingHeader(true) }) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
			File dir = tmp.newFolder();
			new Save(pkg, new UnzippedPartStore(dir)).save(null);
			assertTrue(new File(dir, "word/document.xml").isFile());
			assertFalse(new File(dir, "docProps/thumbnail.jpeg").exists());
			assertFalse(new File(dir, "word/footnotes.xml").exists());
			assertFalse(new File(dir, "word/header9.xml").exists());
		}
	}

	/** And as Flat OPC: no pkg:part for the missing part.  Until 17.3.8 it failed. */
	@Test public void asFlatOpcMissingPartsAreNotWrittenEither() throws Exception {
		for (byte[] docx : new byte[][] { withMissingParts(), withMissingFootnotes(true), withMissingHeader(true) }) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			new FlatOpcXmlCreator(pkg).marshal(out);
			String flat = new String(out.toByteArray(), StandardCharsets.UTF_8);
			assertTrue(flat.contains("pkg:name=\"/word/document.xml\""));
			assertFalse(flat.contains("pkg:name=\"/docProps/thumbnail.jpeg\""));
			assertFalse(flat.contains("pkg:name=\"/word/footnotes.xml\""));
			assertFalse(flat.contains("pkg:name=\"/word/header9.xml\""));
		}
	}
}
