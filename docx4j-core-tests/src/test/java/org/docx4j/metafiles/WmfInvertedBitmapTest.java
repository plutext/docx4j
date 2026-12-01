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

import static org.junit.Assert.assertEquals;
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
 * docx4j-export-fo-tests, PdfNotLostTest.avAMetafilesInvertedBitmaps).  And SRCAND and SRCPAINT: a SRCAND mask and
 * its SRCPAINT picture are drawn as the picture, masked; on its own a SRCAND is drawn without its white and a SRCPAINT
 * without its black; and a SRCAND onto nothing nearly black, as Word draws it.
 *
 * <p>Each WMF here is built in the test, 1,000 by 1,000 units, drawn at 100 by 100 pixels over a pale blue ground,
 * so that what a raster operation leaves alone can be told from what it paints.  The bitmap is 8 by 8, its left
 * half red and its right half green (or black), and goes to (200,200)-(800,800).
 */
public class WmfInvertedBitmapTest {

	private static final int SRCINVERT = 0x00660046, SRCAND = 0x008800C6, SRCCOPY = 0x00CC0020, SRCPAINT = 0x00EE0086;
	private static final int GROUND = 0xC0E0FF, RED = 0xFF0000, GREEN = 0x00FF00, BLACK = 0x000000, BLUE = 0x0000FF,
			YELLOW = 0xFFFF00;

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
	 *  not drawn (it was, in the SVG: a black box round every icon), nor the mask's white. */
	@Test
	public void anInvertOnItsOwnLeavesItsBlackAlone() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCAND, mask(), 200, 200, 600, 600);
		w.stretchDib(SRCINVERT, bitmap(RED, BLACK), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("the icon", RED, d, 35, 50);
		assertColour("beside the icon, where its bitmap is black and its mask white: as it was", GROUND, d, 65, 50);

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

	/** A top-down bitmap (its height negative, its first row the top one) is drawn, and the right way up: POI's copy
	 *  gave no BMP data for one, so that it was a placeholder of one transparent pixel (36 plain pictures missing in
	 *  a sample of the catalogue).  6 by 4 pixels, so that a row of 24 bits a pixel is padded (18 bytes to 20); its
	 *  quarters red and green above, blue and yellow below.  The bottom-up twin gives the same pixels. */
	@Test
	public void aTopDownBitmapIsDrawnTheRightWayUp() throws Exception {
		for (int bits : new int[] {24, 8}) {
			Wmf w = new Wmf();
			w.stretchDib(SRCCOPY, quarters(bits, true), 6, 4, 200, 200, 600, 600);
			Drawn topDown = render(w);
			assertColour(bits + " bits, top left", RED, topDown, 30, 30);
			assertColour(bits + " bits, top right", GREEN, topDown, 70, 30);
			assertColour(bits + " bits, bottom left", BLUE, topDown, 30, 70);
			assertColour(bits + " bits, bottom right", YELLOW, topDown, 70, 70);
			assertColour(bits + " bits, outside", GROUND, topDown, 10, 10);

			w = new Wmf();
			w.stretchDib(SRCCOPY, quarters(bits, false), 6, 4, 200, 200, 600, 600);
			assertSamePixels(bits + " bits", render(w), topDown);
		}
	}

	/** A top-down bitmap between its two inverts, as the PostScript driver's metafiles have it (64 of the catalogue's
	 *  253 WMFs with SRCINVERT): the bitmap in the black rectangle, the right way up */
	@Test
	public void aTopDownBitmapShowsWhereBlackWasDrawnBetweenItsTwoInverts() throws Exception {
		Drawn[] drawn = new Drawn[2];
		for (int i = 0; i < 2; i++) {
			Wmf w = new Wmf();
			w.stretchDib(SRCINVERT, quarters(24, i == 0), 6, 4, 200, 200, 600, 600);
			w.blackRectangle(200, 200, 450, 800);
			w.stretchDib(SRCINVERT, quarters(24, i == 0), 6, 4, 200, 200, 600, 600);
			drawn[i] = render(w);
		}
		assertColour("in the rectangle, above", RED, drawn[0], 30, 30);
		assertColour("in the rectangle, below", BLUE, drawn[0], 30, 70);
		assertColour("in the bitmap, right of the rectangle: as it was", GROUND, drawn[0], 70, 30);
		assertColour("in the bitmap, right of the rectangle: as it was", GROUND, drawn[0], 70, 70);
		assertSamePixels("the pair", drawn[1], drawn[0]);
	}

	/** The other masked-bitmap idiom: AND a mask (black where the picture is to show), then OR the picture (black where
	 *  it is not).  One picture, where its mask is black; the rest as it was.  POI's copy drew the picture whole, its
	 *  black too: black corners round every control drawn so. */
	@Test
	public void aPictureShowsThroughItsMask() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCAND, mask(), 200, 200, 600, 600);
		w.stretchDib(SRCPAINT, bitmap(RED, BLACK), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("the mask's black half: the picture", RED, d, 35, 50);
		assertColour("the mask's white half, the picture black: as it was", GROUND, d, 65, 50);
		assertColour("outside", GROUND, d, 10, 50);

		// the picture's own black shows where the mask is black (0 OR 0)
		w = new Wmf();
		w.stretchDib(SRCAND, mask(), 200, 200, 600, 600);
		w.stretchDib(SRCPAINT, bitmap(BLACK, BLACK), 200, 200, 600, 600);
		d = render(w);
		assertColour("the mask's black half, the picture black: black", BLACK, d, 35, 50);
		assertColour("the mask's white half: as it was", GROUND, d, 65, 50);

		// in a metafile that never sets its background colour, the mask still read in its own black and white
		w = new Wmf(false);
		w.stretchDib(SRCAND, mask(), 200, 200, 600, 600);
		w.stretchDib(SRCPAINT, bitmap(RED, BLACK), 200, 200, 600, 600);
		d = render(w);
		assertColour("the mask's black half: the picture", RED, d, 35, 50);
		assertColour("the mask's white half: as it was", GROUND, d, 65, 50);
	}

	/** The pair with a top-down mask (its upper half black) and a top-down picture, and their bottom-up twins: the
	 *  picture's upper half, red and green */
	@Test
	public void aPictureShowsThroughATopDownMask() throws Exception {
		Drawn[] drawn = new Drawn[2];
		for (int i = 0; i < 2; i++) {
			Wmf w = new Wmf();
			w.stretchDib(SRCAND, maskOfUpperHalf(i == 0), 200, 200, 600, 600);
			w.stretchDib(SRCPAINT, quarters(24, i == 0), 6, 4, 200, 200, 600, 600);
			drawn[i] = render(w);
		}
		assertColour("above, left", RED, drawn[0], 30, 30);
		assertColour("above, right", GREEN, drawn[0], 70, 30);
		assertColour("below, where the mask is white: as it was", GROUND, drawn[0], 30, 70);
		assertColour("below, where the mask is white: as it was", GROUND, drawn[0], 70, 70);
		assertSamePixels("the pair", drawn[1], drawn[0]);
	}

	/** Something drawn between a mask and its picture: the mask is drawn then (its black), and the picture after as a
	 *  SRCPAINT on its own; to the eye the same */
	@Test
	public void aMaskAndItsPictureWithDrawingBetween() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCAND, mask(), 200, 200, 600, 600);
		w.blackRectangle(50, 50, 150, 150);
		w.stretchDib(SRCPAINT, bitmap(RED, BLACK), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("the rectangle", BLACK, d, 10, 10);
		assertColour("the mask's black half: the picture", RED, d, 35, 50);
		assertColour("the mask's white half: as it was", GROUND, d, 65, 50);
	}

	/** A SRCAND onto nothing, as Word draws it (round cr089-av1, L7): its white leaves what is there, and the rest is
	 *  ANDed with the near-black, (13,11,12), that Word's surface begins as: red is (13,0,0), blue (0,0,12).  A 1-bit
	 *  bitmap's black is black either way. */
	@Test
	public void anAndOntoNothingIsNearlyBlack() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCAND, bitmap(0xFFFFFF, RED), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("the bitmap's white: as it was", GROUND, d, 35, 50);
		assertColour("the bitmap's red, ANDed with the surface", 0x0D0000, d, 65, 50);

		w = new Wmf();
		w.stretchDib(SRCAND, quarters(24, false), 6, 4, 200, 200, 600, 600);
		d = render(w);
		assertColour("red", 0x0D0000, d, 30, 30);
		assertColour("green (0,255,0)", 0x000B00, d, 70, 30);
		assertColour("blue", 0x00000C, d, 30, 70);
		assertColour("yellow", 0x0D0B00, d, 70, 70);

		// a 1-bit DIB in its own two colours, whatever the pen's and the background's are (here POI's first: black, black)
		w = new Wmf(false);
		w.stretchDib(SRCAND, mask(), 200, 200, 600, 600);
		d = render(w);
		assertColour("a 1-bit bitmap's black", BLACK, d, 35, 50);
		assertColour("a 1-bit bitmap's white: as it was", GROUND, d, 65, 50);
	}

	/** A SRCAND over what has been painted keeps its colours (exact over white): here over a white rectangle, and
	 *  over one that reaches only its left half (the right half then as onto nothing) */
	@Test
	public void anAndOverSomethingPaintedKeepsItsColours() throws Exception {
		Wmf w = new Wmf();
		w.whiteRectangle(150, 150, 850, 850);
		w.stretchDib(SRCAND, bitmap(RED, GREEN), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("the bitmap", RED, d, 35, 50);
		assertColour("the bitmap", GREEN, d, 65, 50);
		assertColour("the rectangle beside it", 0xFFFFFF, d, 17, 50);

		w = new Wmf();
		w.whiteRectangle(150, 150, 500, 850);
		w.stretchDib(SRCAND, bitmap(RED, GREEN), 200, 200, 600, 600);
		d = render(w);
		assertColour("over the rectangle: the bitmap", RED, d, 35, 50);
		assertColour("beyond it: green ANDed with the surface", 0x000B00, d, 65, 50);
	}

	/** The sequence Word was asked about (round cr089-av1, L1; a catalogue logo's): SRCAND a mask, SRCPAINT the same
	 *  bits with an all-black table (which paints nothing), SRCAND the picture.  Word: black where the mask is, and
	 *  the picture nearly black where it is not white, nothing having been painted for it. */
	@Test
	public void aMaskAnAllBlackPaintAndThePicture() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCAND, mask(), 200, 200, 600, 600);
		w.stretchDib(SRCPAINT, maskInColours(BLACK, BLACK), 200, 200, 600, 600);
		w.stretchDib(SRCAND, bitmap(0xFFFFFF, RED), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("the mask's black, the picture white: black", BLACK, d, 35, 50);
		assertColour("the mask's white, the picture red: red ANDed with the surface", 0x0D0000, d, 65, 50);
		assertColour("outside", GROUND, d, 10, 50);
	}

	/** A SRCPAINT on its own: its black leaves what is there (d OR 0), the rest is drawn (exact over black; over
	 *  white GDI leaves white) */
	@Test
	public void aPaintOnItsOwnLeavesItsBlackAlone() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCPAINT, bitmap(RED, BLACK), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("the bitmap", RED, d, 35, 50);
		assertColour("the bitmap's black: as it was", GROUND, d, 65, 50);
	}

	/** The commonest use of the two (four in five of the catalogue's SRCPAINTs): SRCPAINT a 1-bit bitmap, white where
	 *  the picture is to go, then SRCAND the picture, white elsewhere.  The picture, on the white made for it;
	 *  nothing black.  (When SRCAND was first drawn with no white under it, the SRCPAINT's black, which POI's copy
	 *  drew, showed: pages of black.) */
	@Test
	public void whiteMadeForAPictureThenThePicture() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCPAINT, mask(), 200, 200, 600, 600); // its left half black, its right half white
		w.stretchDib(SRCAND, bitmap(0xFFFFFF, RED), 200, 200, 600, 600);
		Drawn d = render(w);
		assertColour("where the first is black and the picture white: as it was", GROUND, d, 35, 50);
		assertColour("the picture", RED, d, 65, 50);

		// the white the first makes is painted: a 1-bit DIB's own white (POI hands it over transparent), and a 24-bit one's
		for (int i = 0; i < 2; i++) {
			w = new Wmf(false);
			w.stretchDib(SRCPAINT, i == 0 ? mask() : bitmap(BLACK, 0xFFFFFF), 200, 200, 600, 600);
			w.stretchDib(SRCAND, bitmap(0xFFFFFF, 0xFFFFFF), 200, 200, 600, 600);
			d = render(w);
			assertColour("where the first is black: as it was", GROUND, d, 35, 50);
			assertColour("where the first is white, the picture white too: white", 0xFFFFFF, d, 65, 50);
		}
	}

	/** A bitmap drawn as SRCCOPY is drawn as it was; one drawn as SRCAND onto nothing as Word draws it */
	@Test
	public void copyAndAndAreDrawnOver() throws Exception {
		Wmf w = new Wmf();
		w.stretchDib(SRCCOPY, bitmap(RED, GREEN), 200, 200, 600, 300);
		w.stretchDib(SRCAND, bitmap(GREEN, RED), 200, 500, 600, 300);
		Drawn d = render(w);
		assertColour("SRCCOPY", RED, d, 35, 35);
		assertColour("SRCAND, onto nothing: green ANDed with Word's near-black surface", 0x000B00, d, 35, 65);
	}

	// ------------------------------------------------------------------ drawing

	private static void assertColour(String what, int expected, Drawn d, int x, int y) {
		int rgb = d.image.getRGB(x, y) & 0xffffff;
		int dr = Math.abs((rgb >> 16 & 255) - (expected >> 16 & 255)), dg = Math.abs((rgb >> 8 & 255) - (expected >> 8 & 255)),
				db = Math.abs((rgb & 255) - (expected & 255));
		assertTrue(what + " at " + x + "," + y + ": expected " + Integer.toHexString(expected) + ", was " + Integer.toHexString(rgb),
				dr <= 24 && dg <= 24 && db <= 24);
	}

	private static void assertSamePixels(String what, Drawn bottomUp, Drawn topDown) {
		for (int y = 0; y < 100; y++) {
			for (int x = 0; x < 100; x++) {
				assertEquals(what + ": the top-down bitmap's pixel and its bottom-up twin's at " + x + "," + y,
						Integer.toHexString(bottomUp.image.getRGB(x, y)), Integer.toHexString(topDown.image.getRGB(x, y)));
			}
		}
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

	/** 6 by 4, at 24 bits a pixel or 8 (a palette of four): red and green above, blue and yellow below; top-down
	 *  (height -4, the top row first) or bottom-up (height 4, the bottom row first).  A row is padded to 4 bytes. */
	static byte[] quarters(int bits, boolean topDown) {
		int[] colours = {RED, GREEN, BLUE, YELLOW};
		int palette = bits == 8 ? 4 : 0, stride = bits == 8 ? 8 : 20;
		ByteBuffer b = ByteBuffer.allocate(40 + 4 * palette + 4 * stride).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(40).putInt(6).putInt(topDown ? -4 : 4).putShort((short) 1).putShort((short) bits).putInt(0).putInt(4 * stride).putInt(0)
				.putInt(0).putInt(palette).putInt(0);
		for (int i = 0; i < palette; i++) b.putInt(colours[i]);
		for (int row = 0; row < 4; row++) {
			int y = topDown ? row : 3 - row;
			int start = b.position();
			for (int x = 0; x < 6; x++) {
				int c = (y < 2 ? 0 : 2) + (x < 3 ? 0 : 1);
				if (bits == 8) b.put((byte) c);
				else b.put((byte) colours[c]).put((byte) (colours[c] >> 8)).put((byte) (colours[c] >> 16));
			}
			b.position(start + stride);
		}
		return b.array();
	}

	/** 8 by 8, 1 bit a pixel, black and white: the upper half black; top-down or bottom-up */
	static byte[] maskOfUpperHalf(boolean topDown) {
		ByteBuffer b = ByteBuffer.allocate(40 + 8 + 8 * 4).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(40).putInt(8).putInt(topDown ? -8 : 8).putShort((short) 1).putShort((short) 1).putInt(0).putInt(8 * 4).putInt(0).putInt(0)
				.putInt(2).putInt(0);
		b.putInt(0x00000000).putInt(0x00FFFFFF);
		for (int row = 0; row < 8; row++) {
			int y = topDown ? row : 7 - row;
			b.putInt(y < 4 ? 0x00000000 : 0x000000FF);
		}
		return b.array();
	}

	/** 8 by 8, 1 bit a pixel, black and white: the left half black */
	static byte[] mask() {
		return maskInColours(BLACK, 0xFFFFFF);
	}

	/** 8 by 8, 1 bit a pixel: the left half its 0 bits, in the first colour, the right half its 1 bits, in the second */
	static byte[] maskInColours(int zeroBits, int oneBits) {
		ByteBuffer b = ByteBuffer.allocate(40 + 8 + 8 * 4).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(40).putInt(8).putInt(8).putShort((short) 1).putShort((short) 1).putInt(0).putInt(8 * 4).putInt(0).putInt(0)
				.putInt(2).putInt(0);
		b.putInt(zeroBits).putInt(oneBits);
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

		private int objects = 2;

		/** a rectangle filled white: a white brush made and selected, the polygon, the black brush selected again */
		void whiteRectangle(int x0, int y0, int x1, int y1) {
			record(0x02FC, 0, 0xFFFF, 0x00FF, 0); // META_CREATEBRUSHINDIRECT: BS_SOLID, white
			record(0x012D, objects++); // META_SELECTOBJECT it
			record(0x0324, 4, x0, y0, x1, y0, x1, y1, x0, y1); // META_POLYGON
			record(0x012D, 0); // META_SELECTOBJECT the black brush
		}

		/** META_STRETCHDIB: the whole bitmap (8 by 8) to the rectangle */
		void stretchDib(int rop, byte[] dib, int x, int y, int w, int h) {
			stretchDib(rop, dib, 8, 8, x, y, w, h);
		}

		/** META_STRETCHDIB: the whole bitmap (of the width and height given) to the rectangle */
		void stretchDib(int rop, byte[] dib, int bitmapWidth, int bitmapHeight, int x, int y, int w, int h) {
			ByteBuffer b = ByteBuffer.allocate(22 + dib.length).order(ByteOrder.LITTLE_ENDIAN);
			b.putInt(rop).putShort((short) 0); // DIB_RGB_COLORS
			b.putShort((short) bitmapHeight).putShort((short) bitmapWidth).putShort((short) 0).putShort((short) 0); // source height, width, y, x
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
