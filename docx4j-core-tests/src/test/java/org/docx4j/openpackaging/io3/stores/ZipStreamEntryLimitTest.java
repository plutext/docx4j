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
package org.docx4j.openpackaging.io3.stores;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

import org.docx4j.openpackaging.exceptions.FileTooLargeException;
import org.docx4j.openpackaging.exceptions.PartTooLargeException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * A zip entry whose sizes are in a data descriptor (general purpose flag bit 3, as a zip written to a stream has
 * them) declares no size in its local header.  Loaded from an InputStream, docx4j read such an entry to its end before
 * MAX_BYTES.unzip.error or MAX_UNCOMPRESSED_SIZE.unzip.error was tested, so a package of a few hundred kilobytes could
 * exhaust the heap.  Now the read stops one byte past the limit and the entry is refused.  The defaults hold here
 * (50 MiB each); the entries are runs of zeros, deflated block by block.
 */
public class ZipStreamEntryLimitTest {

	private static final int MB = 1 << 20;

	/** A raw deflate stream of {@code mb} MiB of zeros: one self-contained block (a full flush), repeated, then a final empty block */
	private static byte[] zerosDeflated(int mb) {
		Deflater d = new Deflater(9, true);
		d.setInput(new byte[MB]);
		byte[] buf = new byte[64 * 1024];
		int n = d.deflate(buf, 0, buf.length, Deflater.FULL_FLUSH);
		d.end();
		assertTrue("one block, whole: " + n, n > 0 && n < buf.length);
		ByteArrayOutputStream out = new ByteArrayOutputStream(n * mb + 2);
		for (int i = 0; i < mb; i++) out.write(buf, 0, n);
		out.write(3); // a final, empty, fixed-Huffman block
		out.write(0);
		return out.toByteArray();
	}

	private static long crcOfZeros(int mb) {
		CRC32 crc = new CRC32();
		byte[] zeros = new byte[MB];
		for (int i = 0; i < mb; i++) crc.update(zeros);
		return crc.getValue();
	}

	private static void le16(ByteArrayOutputStream o, int v) { o.write(v); o.write(v >>> 8); }
	private static void le32(ByteArrayOutputStream o, long v) { le16(o, (int) v & 0xFFFF); le16(o, (int) (v >>> 16) & 0xFFFF); }

	/**
	 * An entry for each size given, in MiB of zeros, then a docx (content types, its relationships, a one-paragraph
	 * body).  The zeros are written as a stream writes them: deflated, flag bit 3, the sizes and CRC only in the data
	 * descriptor and the central directory; they come first, so that the first is read with the whole package limit
	 * left.  The small parts are stored, their sizes in their local headers.
	 */
	static byte[] docxWithZeros(int... mbs) {
		List<Object[]> entries = new ArrayList<>(); // name, data, crc, size, deflated?
		for (int i = 0; i < mbs.length; i++) {
			entries.add(new Object[] {"word/media/zeros" + i + ".bin", zerosDeflated(mbs[i]), crcOfZeros(mbs[i]), (long) mbs[i] * MB, true});
		}
		String[][] parts = {
			{"[Content_Types].xml", "<?xml version=\"1.0\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
				+ "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
				+ "<Default Extension=\"bin\" ContentType=\"application/octet-stream\"/>"
				+ "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>"},
			{"_rels/.rels", "<?xml version=\"1.0\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
				+ "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>"},
			{"word/document.xml", "<?xml version=\"1.0\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body><w:p/></w:body></w:document>"}};
		for (String[] p : parts) {
			byte[] data = p[1].getBytes(StandardCharsets.UTF_8);
			CRC32 crc = new CRC32();
			crc.update(data);
			entries.add(new Object[] {p[0], data, crc.getValue(), (long) data.length, false});
		}
		ByteArrayOutputStream zip = new ByteArrayOutputStream();
		ByteArrayOutputStream central = new ByteArrayOutputStream();
		for (Object[] e : entries) {
			byte[] name = ((String) e[0]).getBytes(StandardCharsets.UTF_8);
			byte[] data = (byte[]) e[1];
			long crc = (Long) e[2], size = (Long) e[3];
			boolean deflated = (Boolean) e[4];
			int offset = zip.size();
			le32(zip, 0x04034b50); le16(zip, 20); le16(zip, deflated ? 8 : 0); le16(zip, deflated ? 8 : 0); le32(zip, 0);
			le32(zip, deflated ? 0 : crc); le32(zip, deflated ? 0 : data.length); le32(zip, deflated ? 0 : size);
			le16(zip, name.length); le16(zip, 0);
			zip.write(name, 0, name.length);
			zip.write(data, 0, data.length);
			if (deflated) { le32(zip, 0x08074b50); le32(zip, crc); le32(zip, data.length); le32(zip, size); }
			le32(central, 0x02014b50); le16(central, 20); le16(central, 20); le16(central, deflated ? 8 : 0);
			le16(central, deflated ? 8 : 0); le32(central, 0); le32(central, crc); le32(central, data.length); le32(central, size);
			le16(central, name.length); le16(central, 0); le16(central, 0); le16(central, 0); le16(central, 0); le32(central, 0);
			le32(central, offset);
			central.write(name, 0, name.length);
		}
		int cdOffset = zip.size();
		byte[] cd = central.toByteArray();
		zip.write(cd, 0, cd.length);
		le32(zip, 0x06054b50); le16(zip, 0); le16(zip, 0); le16(zip, entries.size()); le16(zip, entries.size());
		le32(zip, cd.length); le32(zip, cdOffset); le16(zip, 0);
		return zip.toByteArray();
	}

	/** The fixture: a small entry of zeros loads from a stream, so the zip is well formed */
	@Test public void theFixtureLoads() throws Exception {
		byte[] zip = docxWithZeros(1);
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(zip));
		assertEquals(1, pkg.getMainDocumentPart().getContent().size());
	}

	/**
	 * An entry of 2,100 MiB (a 2.2 MB package) from a stream: refused as over MAX_BYTES.unzip.error, having inflated
	 * 50 MiB and a byte.  Until 17.3.8 the whole entry was read first, past what a Java array can hold.
	 */
	@Test public void aStreamEntryOverThePartLimitIsRefusedWithoutBeingRead() throws Exception {
		byte[] zip = docxWithZeros(2100);
		assertTrue("a small package: " + zip.length, zip.length < 3 * MB);
		long t0 = System.nanoTime();
		try {
			WordprocessingMLPackage.load(new ByteArrayInputStream(zip));
			fail("loaded");
		} catch (PartTooLargeException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().startsWith("word/media/zeros0.bin, length 52428801 "));
		}
		assertTrue("stopped early", System.nanoTime() - t0 < 20_000_000_000L);
	}

	/**
	 * Two entries of 30 MiB each from a stream, each within MAX_BYTES.unzip.error, together over
	 * MAX_UNCOMPRESSED_SIZE.unzip.error: the guard's own FileTooLargeException, as from a File (until 17.3.8 a stream
	 * wrapped it as "Error processing zip file (is it a zip file?)").
	 */
	@Test public void streamEntriesOverThePackageLimitAreRefused() throws Exception {
		try {
			WordprocessingMLPackage.load(new ByteArrayInputStream(docxWithZeros(30, 30)));
			fail("loaded");
		} catch (FileTooLargeException expected) {
		}
	}

	/** The same package from a File: refused on the central directory's sizes, before any entry is inflated */
	@Test public void fromAFileTheDeclaredSizeRefusesIt() throws Exception {
		File f = File.createTempFile("zip-entry-limit", ".docx");
		try {
			Files.write(f.toPath(), docxWithZeros(2100));
			WordprocessingMLPackage.load(f);
			fail("loaded");
		} catch (PartTooLargeException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("word/media/zeros0.bin, length 2202009600 "));
		} finally {
			f.delete();
		}
	}

	/** The read itself: with no declared size it stops one byte past the limit, from a stream that never ends */
	@Test public void anUndeclaredSizeIsReadToTheLimitAndAByte() throws Exception {
		InputStream endless = new InputStream() {
			@Override public int read() { return 0; }
			@Override public int read(byte[] b, int off, int len) { java.util.Arrays.fill(b, off, off + len, (byte) 0); return len; }
		};
		assertEquals(1001, ZipPartStore.readEntry(endless, -1, 1000).length);
		assertEquals(10, ZipPartStore.readEntry(endless, 10, 1000).length);
		assertEquals(52428800, ZipPartStore.entryLimit(0));
		assertEquals(1000, ZipPartStore.entryLimit(52428800 - 1000));
		assertEquals(0, ZipPartStore.entryLimit(52428800 + 5));
	}
}
