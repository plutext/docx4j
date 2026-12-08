/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.model.images;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.Graphics2D;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

import org.junit.Test;

/**
 * A CMYK JPEG, as print workflows write them (real3 11092 and 3236: Photoshop, an embedded FOGRA27 profile), is
 * converted to RGB in one pass when it is resampled (17.3.9): Java2D's drawImage converted it a pixel at a time,
 * seconds a picture.  The JPEGs here are made by the JDK's own writer from a four-band raster, which its reader reads
 * back as CMYK with no profile.
 */
public class PictureCompressionCmykTest {

	/** A CMYK JPEG of w by h px: ink gradients across and down, so the colours are not all one. */
	private static byte[] cmykJpeg(int w, int h) throws Exception {
		WritableRaster r = Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, w, h, 4, null);
		int[] px = new int[4];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				px[0] = 255 * x / w;
				px[1] = 255 * y / h;
				px[2] = (x + y) % 256;
				px[3] = 40;
				r.setPixel(x, y, px);
			}
		}
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		try (ImageOutputStream out = ImageIO.createImageOutputStream(baos)) {
			writer.setOutput(out);
			writer.write(null, new IIOImage(r, null, null), null);
		} finally {
			writer.dispose();
		}
		return baos.toByteArray();
	}

	private static BufferedImage read(byte[] b) throws Exception {
		return ImageIO.read(new ByteArrayInputStream(b));
	}

	/** An image in an ICC colour space that is not RGB: the JDK ships no CMYK profile, so Photo YCC stands in for the
	 *  print workflow's embedded one; converted in one pass, and as the per-pixel path converts it. */
	@Test
	public void anIccColourSpaceBecomesRgbInOnePassAsThePixelPathHadIt() throws Exception {
		ColorSpace pycc = ColorSpace.getInstance(ColorSpace.CS_PYCC);
		java.awt.image.ColorModel cm = new java.awt.image.ComponentColorModel(pycc, false, false,
				java.awt.Transparency.OPAQUE, DataBuffer.TYPE_BYTE);
		WritableRaster r = cm.createCompatibleWritableRaster(240, 160);
		for (int y = 0; y < 160; y++) {
			for (int x = 0; x < 240; x++) r.setPixel(x, y, new int[] { 255 * x / 240, 255 * y / 160, (x + y) % 256 });
		}
		BufferedImage src = new BufferedImage(cm, r, false, null);
		BufferedImage rgb = PictureCompression.toRgb(src);
		assertEquals(BufferedImage.TYPE_INT_RGB, rgb.getType());
		BufferedImage byPixels = new BufferedImage(240, 160, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = byPixels.createGraphics();
		g.drawImage(src, 0, 0, null);
		g.dispose();
		long sum = 0;
		int n = 0;
		for (int y = 0; y < 160; y += 3) {
			for (int x = 0; x < 240; x += 3) {
				int p = rgb.getRGB(x, y), q = byPixels.getRGB(x, y);
				for (int k = 0; k < 24; k += 8) sum += Math.abs(((p >> k) & 255) - ((q >> k) & 255));
				n += 3;
			}
		}
		assertTrue("mean difference from the pixel path " + (double) sum / n, (double) sum / n < 12);
	}

	/** A CMYK JPEG with no embedded profile gets the JDK's SimpleCMYKColorSpace, which ColorConvertOp does not render
	 *  as the per-pixel path does: it keeps that path. */
	@Test
	public void aCmykJpegWithNoProfileKeepsThePixelPath() throws Exception {
		BufferedImage cmyk = read(cmykJpeg(64, 48));
		assertEquals("the JDK reads it as CMYK", ColorSpace.TYPE_CMYK, cmyk.getColorModel().getColorSpace().getType());
		assertSame(cmyk, PictureCompression.toRgb(cmyk));
	}

	@Test
	public void rgbAndGreyAreLeftAsTheyAre() {
		BufferedImage rgb = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
		assertSame(rgb, PictureCompression.toRgb(rgb));
		BufferedImage grey = new BufferedImage(10, 10, BufferedImage.TYPE_BYTE_GRAY);
		assertSame(grey, PictureCompression.toRgb(grey));
		BufferedImage argb = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
		assertSame(argb, PictureCompression.toRgb(argb));
	}

	/** A 2000 by 1000 px CMYK JPEG in a 2 by 1 inch frame, at Word's 200 ppi for PDF: an RGB JPEG of 400 by 200. */
	@Test
	public void aLargeCmykPictureIsResampledToAnRgbJpeg() throws Exception {
		byte[] in = cmykJpeg(2000, 1000);
		PictureCompression.Result r = PictureCompression.compress(in, null, 144, 72,
				new PictureCompression.Resolution(PictureCompression.WORD_PDF_PPI, PictureCompression.WORD_PDF_THRESHOLD));
		assertNotNull("resampled", r);
		assertEquals("image/jpeg", r.contentType);
		assertEquals(400, r.width);
		assertEquals(200, r.height);
		BufferedImage out = read(r.bytes);
		assertEquals(ColorSpace.TYPE_RGB, out.getColorModel().getColorSpace().getType());
		assertEquals(400, out.getWidth());
	}
}
