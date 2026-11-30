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

import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.docx4j.org.apache.poi.hwmf.usermodel.HwmfPicture;
import org.junit.Test;

/**
 * CR-089 phase 10, class AV (round 7's a41ba2895a): a metafile's bitmaps drawn with SRCINVERT.  A metafile shows a
 * bitmap in a shape, or through a mask, by drawing it twice with SRCINVERT (XOR) and black in between: where the black
 * is, the bitmap; elsewhere, what was there.  POI's copy drew each SRCINVERT with AlphaComposite.SRC_IN and a SRCAND
 * with AlphaComposite.SRC, composites that need what lies beneath: written to SVG as filters on the background, which
 * FOP rasterises bitmap upon bitmap (148 of them in that document, no PDF in 300 s).  Now the pair is drawn once,
 * clipped or masked, and nothing is drawn with a composite other than SRC_OVER (the SVG is checked in
 * docx4j-export-fo-tests, PdfNotLostTest.avAMetafilesInvertedBitmaps).  A SRCAND bitmap is drawn over white, which
 * is what its filter drew.
 *
 * <p>Each WMF here is built in the test, 1,000 by 1,000 units, drawn at 100 by 100 pixels over a pale blue ground,
 * so that what a raster operation leaves alone can be told from what it paints.  The bitmap is 8 by 8, its left
 * half red and its right half green (or black), and goes to (200,200)-(800,800).
 */
public class WmfInvertedBitmapTest {

	private static final int SRCINVERT = 0x00660046, SRCAND = 0x008800C6, SRCCOPY = 0x00CC0020;
	private static final int GROUND = 0xC0E0FF, RED = 0xFF0000, GREEN = 0x00FF00, BLACK = 0x000000;

	/** XOR the bitmap, a black rectangle (reaching left of the bitmap), XOR again: the bitmap in the rectangle, the
	 *  rectangle black outside the bitmap, the rest as it was */
	@Test
	public void theBitmapShowsWhereBlackWasDrawnBetweenItsTwoInverts() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCINVERT, bitmap(RED, GREEN), 200, 200, 600, 600);
		w.blackRectangle(100, 300, 600, 700);
		w.stretchDib(SRCINVERT, bitmap(RED, GREEN), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("in the rectangle and the bitmap: the bitmap (its red half)", RED, d, 35, 50);
		assertColour("in the rectangle and the bitmap: the bitmap (its green half)", GREEN, d, 55, 50);
		assertColour("in the rectangle, left of the bitmap: black stays", BLACK, d, 15, 50);
		assertColour("in the bitmap, above the rectangle: as it was", GROUND, d, 35, 25);
		assertColour("in the bitmap, right of the rectangle: as it was", GROUND, d, 70, 50);
		assertColour("outside both", GROUND, d, 5, 5);
	}

	/** The idiom's other form: XOR the bitmap, AND a mask (black where the bitmap is to show), XOR again */
	@Test
	public void theBitmapShowsWhereAMaskIsBlack() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCINVERT, bitmap(RED, GREEN), 200, 200, 600, 600);
		w.stretchDib(SRCAND, mask(), 200, 200, 600, 600);
		w.stretchDib(SRCINVERT, bitmap(RED, GREEN), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("the mask's black half: the bitmap", RED, d, 35, 50);
		assertColour("the mask's white half: as it was", GROUND, d, 65, 50);
		assertColour("outside", GROUND, d, 10, 50);
	}

	/** The same in a metafile that never sets its background colour: the mask is read in its own black and white,
	 *  not in the pen's and the background's colours, which POI's device context begins with as black and black (the
	 *  mask came out inverted, and round 7's catalogue has pictures lost to it) */
	@Test
	public void theMaskIsReadInItsOwnColours() throws Exception {
		Wmf w = new Wmf(false);
		w.stretchDib(SRCINVERT, bitmap(RED, GREEN), 200, 200, 600, 600);
		w.stretchDib(SRCAND, mask(), 200, 200, 600, 600);
		w.stretchDib(SRCINVERT, bitmap(RED, GREEN), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("the mask's black half: the bitmap", RED, d, 35, 50);
		assertColour("the mask's white half: as it was", GROUND, d, 65, 50);
	}

	/** Two inverts with nothing between cancel */
	@Test
	public void twoInvertsWithNothingBetweenDrawNothing() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCINVERT, bitmap(RED, GREEN), 200, 200, 600, 600);
		w.stretchDib(SRCINVERT, bitmap(RED, GREEN), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("the bitmap's place", GROUND, d, 35, 50);
		assertColour("the bitmap's place", GROUND, d, 65, 50);
	}

	/** An icon: AND its mask (black where the icon is), then XOR the icon (black where it is not).  The icon's black is
	 *  not drawn (it was, in the SVG: a black box round every icon). */
	@Test
	public void anInvertOnItsOwnLeavesItsBlackAlone() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCAND, mask(), 200, 200, 600, 600);
		w.stretchDib(SRCINVERT, bitmap(RED, BLACK), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("the icon", RED, d, 35, 50);
		assertColour("beside the icon, where its bitmap is black: the mask's white (a SRCAND bitmap is drawn over white)", 0xFFFFFF,
				d, 65, 50);


		// and with no mask at all
		w = new Wmf();
		w.stretchDib(SRCINVERT, bitmap(RED, BLACK), 200, 200, 600, 600);
		d = render(w);
		assertColour("the bitmap", RED, d, 35, 50);
		assertColour("the bitmap's black: as it was", GROUND, d, 65, 50);
	}

	/** Two bitmaps' pairs interleaved, as the PostScript driver's metafiles have them (the document's own: a picture
	 *  and a strip below it, both inverted, a polygon over the picture, both inverted again): the strip, which no
	 *  black reaches, is not drawn, and the polygon is not left black. */
	@Test
	public void interleavedPairs() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCINVERT, bitmap(RED, GREEN), 200, 200, 600, 400);
		w.stretchDib(SRCINVERT, bitmap(GREEN, GREEN), 200, 600, 600, 100);
		w.blackRectangle(200, 200, 800, 600);
		w.stretchDib(SRCINVERT, bitmap(RED, GREEN), 200, 200, 600, 400);
		w.stretchDib(SRCINVERT, bitmap(GREEN, GREEN), 200, 600, 600, 100);
		Drawn d = render(w);
		assertColour("the picture", RED, d, 35, 40);
		assertColour("the picture", GREEN, d, 65, 40);
		assertColour("the strip: as it was", GROUND, d, 50, 65);
	}

	/** A bitmap drawn as SRCCOPY and one as SRCAND are drawn as they were */
	@Test
	public void copyAndAndAreDrawnOver() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCCOPY, bitmap(RED, GREEN), 200, 200, 600, 300);
		w.stretchDib(SRCAND, bitmap(GREEN, RED), 200, 500, 600, 300);
		Drawn d = render(w);
		assertColour("SRCCOPY", RED, d, 35, 35);
		assertColour("SRCAND", GREEN, d, 35, 65);
	}

	// ------------------------------------------------------------------ drawing

	private static void assertColour(String what, int expected, Drawn d, int x, int y) {
		int rgb = d.image.getRGB(x, y) & 0xffffff;
		int dr = Math.abs((rgb >> 16 & 255) - (expected >> 16 & 255)), dg = Math.abs((rgb >> 8 & 255) - (expected >> 8 & 255)),
				db = Math.abs((rgb & 255) - (expected & 255));
		assertTrue(what + " at " + x + "," + y + ": expected " + Integer.toHexString(expected) + ", was " + Integer.toHexString(rgb),
				dr <= 24 && dg <= 24 && db <= 24);
	}

	private static final class Drawn {
		BufferedImage image;
	}

	private static Drawn render(Wmf w) throws Exception {
		HwmfPicture pic = new HwmfPicture(new ByteArrayInputStream(w.bytes()));
		Drawn d = new Drawn();
		d.image = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = d.image.createGraphics();
		try {
			g.setColor(new Color(GROUND));
			g.fillRect(0, 0, 100, 100);
			pic.draw(g, new Rectangle2D.Double(0, 0, 100, 100));
		} finally {
			g.dispose();
		}
		return d;
	}

	// ------------------------------------------------------------------ the metafile

	/** 8 by 8, 24 bits a pixel: the left half one colour, the right half the other */
	static byte[] bitmap(int left, int right) {
		ByteBuffer b = ByteBuffer.allocate(40 + 8 * 8 * 3).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(40).putInt(8).putInt(8).putShort((short) 1).putShort((short) 24).putInt(0).putInt(8 * 8 * 3).putInt(0).putInt(0)
				.putInt(0).putInt(0);
		for (int y = 0; y < 8; y++) {
			for (int x = 0; x < 8; x++) {
				int c = x < 4 ? left : right;
				b.put((byte) c).put((byte) (c >> 8)).put((byte) (c >> 16));
			}
		}
		return b.array();
	}

	/** 8 by 8, 1 bit a pixel, black and white: the left half black */
	static byte[] mask() {
		ByteBuffer b = ByteBuffer.allocate(40 + 8 + 8 * 4).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(40).putInt(8).putInt(8).putShort((short) 1).putShort((short) 1).putInt(0).putInt(8 * 4).putInt(0).putInt(0)
				.putInt(2).putInt(0);
		b.putInt(0x00000000).putInt(0x00FFFFFF);
		for (int y = 0; y < 8; y++) b.putInt(0x0000000F); // the first byte 0000 1111: four black, four white
		return b.array();
	}

	/** A placeable WMF, 1,000 by 1,000 units; a solid black brush and a null pen selected */
	static final class Wmf {
		private final ByteArrayOutputStream records = new ByteArrayOutputStream();
		private int largest = 8;

		Wmf() {
			this(true);
		}

		Wmf(boolean whiteBackground) {
			record(0x020B, 0, 0); // META_SETWINDOWORG y, x
			record(0x020C, 1000, 1000); // META_SETWINDOWEXT y, x
			if (whiteBackground) {
				record(0x0201, 0xFFFF, 0x00FF); // META_SETBKCOLOR white, as a device context begins (POI's begins black)
			}
			record(0x02FC, 0, 0, 0, 0); // META_CREATEBRUSHINDIRECT: BS_SOLID, black
			record(0x02FA, 5, 0, 0, 0, 0); // META_CREATEPENINDIRECT: PS_NULL
			record(0x012D, 0); // META_SELECTOBJECT the brush
			record(0x012D, 1); // META_SELECTOBJECT the pen
		}

		void blackRectangle(int x0, int y0, int x1, int y1) {
			record(0x0324, 4, x0, y0, x1, y0, x1, y1, x0, y1); // META_POLYGON
		}

		/** META_STRETCHDIB: the whole bitmap (8 by 8) to the rectangle */
		void stretchDib(int rop, byte[] dib, int x, int y, int w, int h) {
			ByteBuffer b = ByteBuffer.allocate(22 + dib.length).order(ByteOrder.LITTLE_ENDIAN);
			b.putInt(rop).putShort((short) 0); // DIB_RGB_COLORS
			b.putShort((short) 8).putShort((short) 8).putShort((short) 0).putShort((short) 0); // source height, width, y, x
			b.putShort((short) h).putShort((short) w).putShort((short) y).putShort((short) x);
			b.put(dib);
			record(0x0F43, b.array());
		}

		private void record(int function, int... words) {
			ByteBuffer b = ByteBuffer.allocate(2 * words.length).order(ByteOrder.LITTLE_ENDIAN);
			for (int v : words) b.putShort((short) v);
			record(function, b.array());
		}

		private void record(int function, byte[] parameters) {
			int words = 3 + parameters.length / 2;
			largest = Math.max(largest, words);
			ByteBuffer b = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN);
			b.putInt(words).putShort((short) function);
			records.write(b.array(), 0, 6);
			records.write(parameters, 0, parameters.length);
		}

		byte[] bytes() {
			byte[] r = records.toByteArray();
			ByteBuffer b = ByteBuffer.allocate(22 + 18 + r.length + 6).order(ByteOrder.LITTLE_ENDIAN);
			// placeable header: key, handle, bounds, units an inch, reserved, checksum
			b.putInt(0x9AC6CDD7).putShort((short) 0).putShort((short) 0).putShort((short) 0).putShort((short) 1000)
					.putShort((short) 1000).putShort((short) 1000).putInt(0).putShort((short) 0);
			// header: memory metafile, 9 words, version 3, size in words, 2 objects, largest record, no members
			b.putShort((short) 1).putShort((short) 9).putShort((short) 0x300).putInt((18 + r.length + 6) / 2).putShort((short) 2)
					.putInt(largest).putShort((short) 0);
			b.put(r);
			b.putInt(3).putShort((short) 0); // META_EOF
			return b.array();
		}
	}
}
