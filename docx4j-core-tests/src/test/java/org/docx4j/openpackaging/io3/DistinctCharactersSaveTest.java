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

import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.model.datastorage.CustomXmlDataStorageImpl;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.utils.BoundedRun;
import org.docx4j.wml.Document;
import org.junit.Test;

/**
 * Text of many distinct characters, met in descending order, is written by every save: the serializer's record of
 * which characters the output encoding holds doesn't grow deeper with each one (Xalan 11.0.2). Each save runs on a
 * 1 MB stack. One test class per JVM (the record is shared by the JVM), as surefire runs this suite.
 */
public class DistinctCharactersSaveTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	/** n distinct CJK ideographs, highest first, from U+4E00 + n - 1 down to U+4E00 */
	private static String descending(int n) {
		StringBuilder t = new StringBuilder(n);
		for (int i = 0; i < n; i++) t.append((char) (0x4E00 + n - 1 - i));
		return t.toString();
	}

	private static WordprocessingMLPackage withCustomXml(String text) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().addParagraphOfText("x");
		CustomXmlDataStoragePart part = new CustomXmlDataStoragePart(new PartName("/customXml/item1.xml"));
		CustomXmlDataStorageImpl data = new CustomXmlDataStorageImpl();
		data.setDocument(new ByteArrayInputStream(("<root xmlns=\"urn:x\"><v>" + text + "</v></root>").getBytes("UTF-8")));
		part.setData(data);
		pkg.getMainDocumentPart().addTargetPart(part);
		return pkg;
	}

	/** A paragraph of 20,000 distinct characters, descending: saved as Flat OPC XML */
	@Test
	public void flatOpcSave() throws Exception {
		final WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + W
				+ "><w:body><w:p><w:r><w:t>" + descending(20_000) + "</w:t></w:r></w:p></w:body></w:document>"));
		byte[] out = BoundedRun.completes("Flat OPC save", () -> {
			ByteArrayOutputStream os = new ByteArrayOutputStream();
			Docx4J.save(pkg, os, Docx4J.FLAG_SAVE_FLAT_XML);
			return os.toByteArray();
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertTrue(new String(out, "UTF-8").contains(descending(20_000)));
	}

	/** A custom XML part of 20,000 distinct characters, descending, in a loaded package: saved as a zip */
	@Test
	public void customXmlZipSave() throws Exception {
		ByteArrayOutputStream built = new ByteArrayOutputStream();
		BoundedRun.completes("building the input", () -> {
			withCustomXml(descending(20_000)).save(built);
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		final WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(built.toByteArray()));
		BoundedRun.completes("zip save", () -> {
			loaded.save(new ByteArrayOutputStream());
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
	}

	/**
	 * After a save of many distinct characters, a save of a few ordinary ones, below them all, on a 1 MB stack: the
	 * first leaves nothing that the second has to go through.
	 */
	@Test
	public void aLaterOrdinarySave() throws Exception {
		Thread big = new Thread(null, () -> {
			try {
				withCustomXml(descending(20_000)).save(new ByteArrayOutputStream());
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}, "big", 64L << 20);
		big.start();
		big.join();
		final WordprocessingMLPackage small = withCustomXml("あい kana, and 一");
		BoundedRun.completes("a small save", () -> {
			small.save(new ByteArrayOutputStream());
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
	}
}
