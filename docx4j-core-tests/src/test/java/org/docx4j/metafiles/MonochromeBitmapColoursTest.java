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
package org.docx4j.metafiles;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;

import org.docx4j.org.apache.poi.hemf.usermodel.HemfPicture;
import org.docx4j.org.apache.poi.hwmf.usermodel.HwmfPicture;
import org.junit.Test;

/**
 * CR-089 phase 10, AV: the colours of a bitmap of one bit a pixel, as Word draws it (rounds cr089-av1; Jason,
 * 2026-12-01: "read 1-bit SRCCOPY bitmaps in their own colours", then "Replace ruling 2 with Word's rule").
 *
 * <p>A 1-bit DIB is drawn in its own colour table, whatever the text and background colours, by META_STRETCHDIB,
 * EMR_STRETCHDIBITS, EMR_BITBLT and EMR_STRETCHBLT; and by META_DIBBITBLT and META_DIBSTRETCHBLT too, unless its table
 * is black then white, when its 0 bits take the text colour and its 1 bits the background colour (black and white
 * until they are set).  Both colours are opaque; the background mode and an EMF record's BkColorSrc change nothing.
 * POI's copy drew every 1-bit bitmap in the pen's colour, the background colour's bits transparent, in a device
 * context that begins black on black: pictures came out inverted, all black, or see-through.  And EMR_BITBLT's
 * bitmap was not drawn at all (read with a source width and height the record does not have).
 *
 * <p>The metafiles (src/test/resources/metafiles-1bit) are the Word probe's (cr089-av-1bit.docx: its gen.py writes
 * them; none is from a document), and each expectation here is what Word's PDF of that case shows.  Each is 32 by 32
 * units, its bitmap 32 by 32: the 0 bits are the left half but for its top-left 8 by 8 block, the 1 bits that block
 * and the right half.  The bitmap's table is black then white, or red then yellow; where colours are set, the text
 * colour is magenta and the background cyan.  Drawn here at 96 pixels over a pale blue ground.
 */
public class MonochromeBitmapColoursTest {

	private static final int GROUND = 0xC0E0FF, BLACK = 0x000000, WHITE = 0xFFFFFF, RED = 0xFF0000, YELLOW = 0xFFFF00,
			MAGENTA = 0xFF00FF, CYAN = 0x00FFFF;

	@Test
	public void stretchDibitsKeepsTheBitmapsOwnColours() throws Exception {
		assertBits("C1.wmf: META_STRETCHDIB, red and yellow, colours unset", RED, YELLOW);
		assertBits("C2.wmf: META_STRETCHDIB, black and white, text magenta and background cyan", BLACK, WHITE);
		assertBits("C3.wmf: C2 with the background mode transparent", BLACK, WHITE);
		assertBits("C5.emf: EMR_STRETCHDIBITS, red and yellow, colours unset", RED, YELLOW);
		assertBits("C6.emf: EMR_STRETCHDIBITS, black and white, text magenta and background cyan", BLACK, WHITE);
		assertBits("C7.emf: C6 with the background mode transparent", BLACK, WHITE);
	}

	/** EMF's BitBlt and StretchBlt: the bitmap's own table too, in Word */
	@Test
	public void emfBitBltAndStretchBltKeepTheBitmapsOwnColours() throws Exception {
		for (String blt : new String[] {"B", "S"}) {
			String record = blt.equals("B") ? "EMR_BITBLT" : "EMR_STRETCHBLT";
			assertBits(blt + "1.emf: " + record + ", black and white, text magenta and background cyan", BLACK, WHITE);
			assertBits(blt + "2.emf: " + record + ", black and white, colours unset", BLACK, WHITE);
			assertBits(blt + "3.emf: " + record + ", red and yellow, colours unset", RED, YELLOW);
			assertBits(blt + "4.emf: " + record + ", red and yellow, text magenta and background cyan", RED, YELLOW);
			assertBits(blt + "5.emf: " + blt + "1 with the background mode transparent", BLACK, WHITE);
			assertBits(blt + "6.emf: " + blt + "1 with the record's BkColorSrc black", BLACK, WHITE);
		}
	}

	/** WMF's DIBBITBLT and DIBSTRETCHBLT: a black-then-white bitmap in the text and background colours, any other in
	 *  its own */
	@Test
	public void wmfDibBltsColourABlackAndWhiteBitmapWithTheTextAndBackgroundColours() throws Exception {
		for (String blt : new String[] {"D", "E"}) {
			String record = blt.equals("D") ? "META_DIBBITBLT" : "META_DIBSTRETCHBLT";
			assertBits(blt + "1.wmf: " + record + ", black and white, text magenta and background cyan", MAGENTA, CYAN);
			assertBits(blt + "2.wmf: " + record + ", black and white, colours unset (black text, a white background)", BLACK, WHITE);
			assertBits(blt + "3.wmf: " + record + ", red and yellow, colours unset", RED, YELLOW);
			assertBits(blt + "4.wmf: " + record + ", red and yellow, text magenta and background cyan", RED, YELLOW);
			assertBits(blt + "5.wmf: " + blt + "1 with the background mode transparent", MAGENTA, CYAN);
		}
	}

	/** A SRCINVERT on its own: the bitmap's own black left alone, its own white drawn (Word: near white, the inverse
	 *  of its near-black surface), not the text colour or the background colour, magenta and cyan here */
	@Test
	public void anInvertOnItsOwnWorksOnTheBitmapsOwnColours() throws Exception {
		assertBits("C9.wmf: META_STRETCHDIB SRCINVERT, black and white, text magenta and background cyan", GROUND, WHITE);
	}

	// ------------------------------------------------------------------

	/** the 0 bits (the left half below its top-left block) and the 1 bits (that block, and the right half) */
	private static void assertBits(String what, int zeroBits, int oneBits) throws Exception {
		BufferedImage img = render(what.substring(0, what.indexOf(':')));
		assertColour(what + ", the 0 bits", zeroBits, img, 24, 60);
		assertColour(what + ", the 0 bits", zeroBits, img, 36, 84);
		assertColour(what + ", the 1 bits (the top-left block: the bitmap is the right way up)", oneBits, img, 12, 12);
		assertColour(what + ", the 1 bits", oneBits, img, 72, 24);
		assertColour(what + ", the 1 bits", oneBits, img, 72, 72);
	}

	private static void assertColour(String what, int expected, BufferedImage img, int x, int y) {
		int rgb = img.getRGB(x, y) & 0xffffff;
		int dr = Math.abs((rgb >> 16 & 255) - (expected >> 16 & 255)), dg = Math.abs((rgb >> 8 & 255) - (expected >> 8 & 255)),
				db = Math.abs((rgb & 255) - (expected & 255));
		assertTrue(what + " at " + x + "," + y + ": expected " + Integer.toHexString(expected) + ", was " + Integer.toHexString(rgb),
				dr <= 24 && dg <= 24 && db <= 24);
	}

	private static BufferedImage render(String name) throws Exception {
		byte[] data;
		try (InputStream in = MonochromeBitmapColoursTest.class.getResourceAsStream("/metafiles-1bit/" + name)) {
			assertNotNull(name, in);
			data = in.readAllBytes();
		}
		BufferedImage img = new BufferedImage(96, 96, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		try {
			g.setColor(new Color(GROUND));
			g.fillRect(0, 0, 96, 96);
			Rectangle2D bounds = new Rectangle2D.Double(0, 0, 96, 96);
			if (name.endsWith(".emf")) {
				new HemfPicture(new ByteArrayInputStream(data)).draw(g, bounds);
			} else {
				new HwmfPicture(new ByteArrayInputStream(data)).draw(g, bounds);
			}
		} finally {
			g.dispose();
		}
		return img;
	}
}
