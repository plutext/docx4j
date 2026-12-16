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
package org.docx4j.model.images;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import javax.imageio.ImageIO;

import org.junit.Test;

/**
 * A CMYK JPEG made fit to draw into an SVG (17.3.9): the fixture {@code images/cmyk-red-cyan.jpg} is 16 by 8 px, its
 * left half red (C 0, M 100, Y 100, K 0) and its right half cyan, as a Photoshop or Pillow CMYK JPEG is written. The
 * JDK decodes it to a four-channel image which no PNG can hold, so a shape's picture fill drawn from it was an empty
 * image (the neurotic bench's 617c1284c9, a shape filled with a photograph).
 */
public class BitmapsTest {

	private static BufferedImage cmyk() throws Exception {
		try (InputStream in = BitmapsTest.class.getClassLoader().getResourceAsStream("images/cmyk-red-cyan.jpg")) {
			return ImageIO.read(in);
		}
	}

	private static boolean writesAsPng(BufferedImage image) throws Exception {
		return ImageIO.write(image, "png", new ByteArrayOutputStream());
	}

	@Test
	public void aCmykJpegBecomesRgbAndAPngHoldsIt() throws Exception {
		BufferedImage cmyk = cmyk();
		assertEquals("the JDK reads it as CMYK", ColorSpace.TYPE_CMYK, cmyk.getColorModel().getColorSpace().getType());
		assertFalse("which no PNG can hold: the cause", writesAsPng(cmyk));

		BufferedImage rgb = Bitmaps.rgb(cmyk);
		assertEquals(ColorSpace.TYPE_RGB, rgb.getColorModel().getColorSpace().getType());
		assertEquals(16, rgb.getWidth());
		assertEquals(8, rgb.getHeight());
		assertTrue(writesAsPng(rgb));
		int left = rgb.getRGB(3, 4), right = rgb.getRGB(12, 4);
		int lr = (left >> 16) & 0xFF, lg = (left >> 8) & 0xFF, lb = left & 0xFF;
		int rr = (right >> 16) & 0xFF, rg = (right >> 8) & 0xFF, rb = right & 0xFF;
		assertTrue("red on the left: " + Integer.toHexString(left), lr > 180 && lg < 90 && lb < 90);
		assertTrue("cyan on the right: " + Integer.toHexString(right), rr < 90 && rg > 140 && rb > 180);
	}

	@Test
	public void anRgbOrGreyPictureIsReturnedAsItIs() throws Exception {
		BufferedImage rgb = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
		assertSame(rgb, Bitmaps.rgb(rgb));
		BufferedImage argb = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
		assertSame(argb, Bitmaps.rgb(argb));
		BufferedImage grey = new BufferedImage(4, 4, BufferedImage.TYPE_BYTE_GRAY);
		assertSame(grey, Bitmaps.rgb(grey));
		assertNull(Bitmaps.rgb(null));
	}
}
