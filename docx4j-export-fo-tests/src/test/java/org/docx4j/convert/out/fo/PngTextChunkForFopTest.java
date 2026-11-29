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
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;

import org.docx4j.Docx4J;
import org.docx4j.convert.out.ErrorHandling;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.junit.Test;

/**
 * CR-089 round 3, class V: a PNG whose zTXt chunk names a compression method PNG doesn't define (9; only 0 is).  The
 * JDK reads it, but can't give its metadata as a tree, which xmlgraphics-commons asks for before FOP draws the
 * picture: the whole PDF was lost.  docx4j drops such a chunk from the copy it gives FOP.
 */
public class PngTextChunkForFopTest {

	/** A 1-bit palette PNG, as the document's, with a zTXt chunk of compression method {@code method} before IEND */
	private static byte[] png(int method) throws Exception {
		IndexColorModel two = new IndexColorModel(1, 2, new byte[] {0, (byte) 255}, new byte[] {0, (byte) 255},
				new byte[] {0, (byte) 255});
		BufferedImage im = new BufferedImage(16, 16, BufferedImage.TYPE_BYTE_BINARY, two);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(im, "png", out);
		byte[] plain = out.toByteArray();
		byte[] data = concat("Description".getBytes(StandardCharsets.ISO_8859_1), new byte[] {0, (byte) method, 0x78, (byte) 0x9C, 3, 0, 0, 0, 0, 1});
		byte[] chunk = chunk("zTXt", data);
		int iend = plain.length - 12; // IEND is the last chunk, 12 bytes
		return concat(java.util.Arrays.copyOf(plain, iend), chunk, java.util.Arrays.copyOfRange(plain, iend, plain.length));
	}

	private static byte[] chunk(String type, byte[] data) {
		byte[] t = type.getBytes(StandardCharsets.ISO_8859_1);
		CRC32 crc = new CRC32();
		crc.update(t);
		crc.update(data);
		long c = crc.getValue();
		return concat(new byte[] {(byte) (data.length >>> 24), (byte) (data.length >>> 16), (byte) (data.length >>> 8), (byte) data.length},
				t, data, new byte[] {(byte) (c >>> 24), (byte) (c >>> 16), (byte) (c >>> 8), (byte) c});
	}

	private static byte[] concat(byte[]... parts) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (byte[] p : parts) out.write(p, 0, p.length);
		return out.toByteArray();
	}

	/** What xmlgraphics-commons asks of the picture: its metadata as the reader's native tree */
	private static void nativeTree(byte[] png) throws Exception {
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(png))) {
			ImageReader r = ImageIO.getImageReaders(in).next();
			r.setInput(in);
			IIOMetadata m = r.getImageMetadata(0);
			m.getAsTree(m.getNativeMetadataFormatName());
		}
	}

	/** The fixture is the defect: the JDK reads the picture, and can't give its tree */
	@Test
	public void theJdkCannotPresentTheChunk() throws Exception {
		byte[] bad = png(9);
		assertEquals(16, ImageIO.read(new ByteArrayInputStream(bad)).getWidth());
		try {
			nativeTree(bad);
			fail("the JDK presented a zTXt of method 9; if it now does, the workaround can go");
		} catch (ArrayIndexOutOfBoundsException expected) {
		}
		nativeTree(png(0));
	}

	@Test
	public void theChunkIsDropped() throws Exception {
		byte[] bad = png(9);
		byte[] forFop = FOConversionImageHandler.withoutUndefinedTextCompression(bad);
		assertEquals("one zTXt chunk the shorter", bad.length - 12 - 21, forFop.length);
		nativeTree(forFop);
		BufferedImage a = ImageIO.read(new ByteArrayInputStream(bad)), b = ImageIO.read(new ByteArrayInputStream(forFop));
		for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) assertEquals(a.getRGB(x, y), b.getRGB(x, y));
	}

	/** A PNG with nothing to drop, and bytes that aren't a PNG, come back as they were */
	@Test
	public void anythingElseIsUntouched() throws Exception {
		byte[] good = png(0);
		assertSame(good, FOConversionImageHandler.withoutUndefinedTextCompression(good));
		byte[] jpegish = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17};
		assertSame(jpegish, FOConversionImageHandler.withoutUndefinedTextCompression(jpegish));
		byte[] truncated = java.util.Arrays.copyOf(png(9), 40);
		assertArrayEquals(truncated, FOConversionImageHandler.withoutUndefinedTextCompression(truncated));
	}

	/** The document converts, complete under strict (until 17.3.8 FOP threw, and there was no PDF) */
	@Test
	public void theDocumentConverts() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		BinaryPartAbstractImage ip = BinaryPartAbstractImage.createImagePart(p, png(9));
		org.docx4j.wml.Drawing drawing = new org.docx4j.wml.Drawing();
		drawing.getAnchorOrInline().add(ip.createImageInline("f", "a", 1, 2, false));
		org.docx4j.wml.P para = mdp.createParagraphOfText("BEFORE the picture ");
		org.docx4j.wml.R r = new org.docx4j.wml.R();
		r.getContent().add(drawing);
		para.getContent().add(r);
		mdp.getContent().add(para);

		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(p);
		settings.setErrorHandling(ErrorHandling.STRICT);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		byte[] pdf = out.toByteArray();
		assertTrue("a PDF, " + pdf.length + " bytes", pdf.length > 4 && pdf[0] == '%' && pdf[1] == 'P');
		assertTrue(settings.getReport().toString(), settings.getReport().isComplete());
	}
}
