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
package org.docx4j.openpackaging;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.docx4j.TextUtils;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.BoundedRun;
import org.docx4j.utils.XmlParserLimits;
import org.docx4j.wml.SdtBlock;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.junit.Test;

/**
 * A part nested as deeply as the parsers' limit allows (512) is read on a thread with the JVM's default 1 MB stack,
 * whichever route its unmarshal takes: a Strict package's parts, and a transitional part holding content the first
 * unmarshal doesn't expect, go through the preprocessing stylesheet, whose recursion took more stack than that
 * thread has from a depth of about 300, and now runs on a thread sized for the limit.  One level deeper is refused
 * by the parser, as it was.
 *
 * <p>Each document is built here, as a zip of three parts.</p>
 */
public class DeepStrictLoadTest {

	static final String W_STRICT = "http://purl.oclc.org/ooxml/wordprocessingml/main";
	static final String W_TRANSITIONAL = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	/** The depth of the w:t in {@link #tables}: w:document, w:body, three a table, then w:p, w:r, w:t */
	static int depthOfTables(int nests) {
		return 2 + 3 * nests + 3;
	}

	/** Tables nested in tables, "DEEP" in the innermost cell; then innermost, a paragraph of the caller's */
	static String tables(int nests, String innermost) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < nests; i++) sb.append("<w:tbl><w:tr><w:tc>");
		sb.append("<w:p><w:r><w:t>DEEP</w:t></w:r></w:p>").append(innermost);
		for (int i = 0; i < nests; i++) sb.append("<w:p/></w:tc></w:tr></w:tbl>");
		return sb.append("<w:p/>").toString();
	}

	/** Block content controls nested in each other, "DEEP" in the innermost: two levels a control */
	static String controls(int nests) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < nests; i++) sb.append("<w:sdt><w:sdtContent>");
		sb.append("<w:p><w:r><w:t>DEEP</w:t></w:r></w:p>");
		for (int i = 0; i < nests; i++) sb.append("</w:sdtContent></w:sdt>");
		return sb.append("<w:p/>").toString();
	}

	/** A package of a main document part alone, Strict or transitional */
	static byte[] docx(boolean strict, String body) throws Exception {
		String type = strict ? "http://purl.oclc.org/ooxml/officeDocument/relationships/officeDocument"
				: "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument";
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			put(zip, "[Content_Types].xml", "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
					+ "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
					+ "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
					+ "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
					+ "</Types>");
			put(zip, "_rels/.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
					+ "<Relationship Id=\"rId1\" Type=\"" + type + "\" Target=\"word/document.xml\"/></Relationships>");
			put(zip, "word/document.xml", "<w:document xmlns:w=\"" + (strict ? W_STRICT : W_TRANSITIONAL) + "\""
					+ (strict ? " w:conformance=\"strict\"" : "") + "><w:body>" + body + "</w:body></w:document>");
		}
		return out.toByteArray();
	}

	private static void put(ZipOutputStream zip, String name, String xml) throws Exception {
		zip.putNextEntry(new ZipEntry(name));
		zip.write(("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" + xml).getBytes(StandardCharsets.UTF_8));
		zip.closeEntry();
	}

	/** Loads and reads the main part on a 1 MB thread, and returns its body's content */
	private static java.util.List<Object> read(String what, final byte[] docx) {
		return BoundedRun.completes(what, () -> {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
			return pkg.getMainDocumentPart().getContents().getBody().getContent();
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
	}

	/** Goes down the nested tables without recursing: how many there are, and the innermost cell's text */
	private static String downTheTables(java.util.List<Object> content, int[] nests) {
		Object o = XmlUtils.unwrap(content.get(0));
		while (o instanceof Tbl) {
			Tr tr = (Tr) XmlUtils.unwrap(((Tbl) o).getContent().get(0));
			Tc tc = (Tc) XmlUtils.unwrap(tr.getContent().get(0));
			nests[0]++;
			Object first = XmlUtils.unwrap(tc.getContent().get(0));
			if (!(first instanceof Tbl)) {
				StringBuilder sb = new StringBuilder();
				for (Object block : tc.getContent()) sb.append(TextUtils.getText(block)).append('|');
				return sb.toString();
			}
			o = first;
		}
		return null;
	}

	@Test
	public void theLimitIsTheDefault() {
		assertEquals(Integer.valueOf(512), XmlParserLimits.maxElementDepth());
		assertEquals(512, depthOfTables(169));
	}

	/** Strict, tables in tables to depth 512: read, every table there */
	@Test
	public void aStrictPartAsDeepAsTheLimitIsRead() throws Exception {
		int[] nests = new int[1];
		String text = downTheTables(read("strict, 169 tables", docx(true, tables(169, ""))), nests);
		assertEquals(169, nests[0]);
		assertEquals("DEEP||", text);
	}

	/** Strict, block content controls in each other to depth 511 (two levels a control) */
	@Test
	public void strictContentControlsAsDeepAsTheLimitAreRead() throws Exception {
		Object o = XmlUtils.unwrap(read("strict, 253 controls", docx(true, controls(253))).get(0));
		int nests = 0;
		while (o instanceof SdtBlock) {
			nests++;
			o = XmlUtils.unwrap(((SdtBlock) o).getSdtContent().getContent().get(0));
		}
		assertEquals(253, nests);
		assertEquals("DEEP", TextUtils.getText(o));
	}

	/** An element the first unmarshal doesn't expect, so that the part is preprocessed and unmarshalled again */
	static final String UNEXPECTED = "<w:unknownToDocx4j/>";

	/**
	 * Transitional, as deep, with an element in the innermost cell which the first unmarshal doesn't expect, so
	 * that the part goes through the preprocessing stylesheet too: read, every table there.
	 */
	@Test
	public void aTransitionalPartAsDeepWithUnexpectedContentIsRead() throws Exception {
		int[] nests = new int[1];
		String text = downTheTables(read("transitional, 169 tables, an unknown element",
				docx(false, tables(169, UNEXPECTED))), nests);
		assertEquals(169, nests[0]);
		assertNotNull(text);
		assertTrue(text, text.startsWith("DEEP|"));
	}

	/** One level past the limit: the parser refuses the part, on either route, and nothing runs out of stack */
	@Test
	public void oneLevelDeeperIsRefusedByTheParser() throws Exception {
		for (boolean strict : new boolean[] { true, false }) {
			final byte[] docx = docx(strict, controls(254)); // the w:t at depth 513
			Docx4JException e = BoundedRun.fails((strict ? "strict" : "transitional") + ", 254 controls",
					Docx4JException.class, () -> {
						WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
						return pkg.getMainDocumentPart().getContents();
					}, BoundedRun.DEFAULT_TIMEOUT_MS);
			StringBuilder messages = new StringBuilder();
			int guard = 0;
			for (Throwable t = e; t != null && guard < 64; t = t.getCause() == t ? null : t.getCause(), guard++) {
				messages.append(t.getMessage()).append(" / ");
			}
			assertTrue(messages.toString(), messages.indexOf("maxElementDepth") > -1);
		}
	}
}
