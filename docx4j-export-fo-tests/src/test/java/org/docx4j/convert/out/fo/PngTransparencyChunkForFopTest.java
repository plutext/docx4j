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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import org.docx4j.Docx4J;
import org.docx4j.convert.out.ErrorHandling;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.junit.Test;

/**
 * CR-089 round 9, class V4: a PNG with an alpha channel (colour type 6, RGB with alpha) and a tRNS chunk, which PNG
 * forbids there.  xmlgraphics-commons' {@code PNGFile} threw a RuntimeException, FOP's image loading didn't catch it,
 * and the whole PDF was lost.  libpng ignores such a chunk; docx4j drops it from the copy it gives FOP.
 */
public class PngTransparencyChunkForFopTest {

	/** A 16 by 16 picture whose alpha runs from 0 to 255 across, written by ImageIO as {@code type} */
	private static byte[] plain(int type) throws Exception {
		BufferedImage im = new BufferedImage(16, 16, type);
		for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) im.setRGB(x, y, ((x * 17) << 24) | (y * 16) << 8 | 0xC0);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(im, "png", out);
		return out.toByteArray();
	}

	/** The picture with a 6-byte tRNS chunk (an RGB colour key) straight after IHDR, where PNG puts it */
	private static byte[] withTrns(byte[] png) {
		int afterIhdr = 8 + 12 + 13;
		assertEquals("IHDR", new String(png, 12, 4, StandardCharsets.ISO_8859_1));
		return concat(Arrays.copyOf(png, afterIhdr), chunk("tRNS", new byte[] {0, 0, 0, (byte) 0xC0, 0, 0}),
				Arrays.copyOfRange(png, afterIhdr, png.length));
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

	/** What FOP's raw PNG loader does with the picture: xmlgraphics-commons' PNGFile (package-private) parses it */
	private static void pngFile(byte[] png) throws Throwable {
		Constructor<?> c = Class.forName("org.apache.xmlgraphics.image.loader.impl.PNGFile")
				.getConstructor(InputStream.class, String.class);
		c.setAccessible(true);
		try {
			c.newInstance(new ByteArrayInputStream(png), "test.png");
		} catch (InvocationTargetException e) {
			throw e.getCause();
		}
	}

	/** The fixture is the defect: xmlgraphics-commons refuses the picture with the chunk, and reads it without */
	@Test
	public void xmlgraphicsRefusesTheChunk() throws Throwable {
		byte[] rgba = plain(BufferedImage.TYPE_INT_ARGB);
		assertEquals("colour type 6", 6, rgba[8 + 8 + 9]);
		pngFile(rgba);
		try {
			pngFile(withTrns(rgba));
			fail("xmlgraphics-commons read an RGBA picture with a tRNS chunk; if it now does, the workaround can go");
		} catch (RuntimeException expected) {
			// "I/O error reading PNG file.", caused by "PNG image already has alpha, cant have tRNS chunk."
			Throwable cause = expected.getCause() == null ? expected : expected.getCause();
			assertTrue(String.valueOf(cause), String.valueOf(cause.getMessage()).contains("alpha"));
		}
	}

	@Test
	public void theChunkIsDropped() throws Throwable {
		byte[] rgba = plain(BufferedImage.TYPE_INT_ARGB);
		byte[] bad = withTrns(rgba);
		List<String> dropped = new ArrayList<>();
		byte[] forFop = FOConversionImageHandler.pngForFop(bad, dropped);
		assertEquals(Collections.singletonList("tRNS"), dropped);
		assertTrue("the picture as it was before the chunk", Arrays.equals(rgba, forFop));
		pngFile(forFop);
		BufferedImage b = ImageIO.read(new ByteArrayInputStream(forFop));
		assertEquals("alpha kept", 0x77, b.getRGB(7, 3) >>> 24);
	}

	/** Where PNG allows a tRNS chunk (RGB, grey or a palette, with no alpha channel) it is kept */
	@Test
	public void aChunkPngAllowsIsKept() throws Throwable {
		byte[] rgb = withTrns(plain(BufferedImage.TYPE_INT_RGB));
		assertEquals("colour type 2", 2, rgb[8 + 8 + 9]);
		assertSame(rgb, FOConversionImageHandler.pngForFop(rgb));
		pngFile(rgb);
	}

	/** The document converts, complete under strict (until 17.3.8 FOP threw, and there was no PDF) */
	@Test
	public void theDocumentConverts() throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		BinaryPartAbstractImage ip = BinaryPartAbstractImage.createImagePart(p, withTrns(plain(BufferedImage.TYPE_INT_ARGB)));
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
