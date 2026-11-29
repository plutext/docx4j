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
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.docx4j.org.apache.poi.hwmf.usermodel.HwmfPicture;
import org.junit.Test;

/**
 * CR-089 round 5, class AK: a WMF poly-polygon (META_POLYPOLYGON) is filled as GDI fills it, the polygons together by
 * the fill mode's rule, and in time linear in its polygons.  POI's copy XORed a java.awt.geom.Area per polygon: the
 * same fill under ALTERNATE, but not under WINDING (an overlap left empty), and about quadratic, so that a metafile of
 * 2,672 polygons took the conversion past 300 s.  Each WMF here is built in the test: a black brush, a null pen, the
 * fill mode, one poly-polygon of squares.
 */
public class WmfPolyPolygonTest {

	private static final int ALTERNATE = 1, WINDING = 2;

	/** two squares, 100-600 and 300-800 (logical units, 1,000 to the picture's side), drawn the same way round */
	private static final int[][] TWO = {square(100, 100, 500), square(300, 300, 500)};

	@Test
	public void windingFillsTheOverlap() throws Exception {
		BufferedImage img = render(wmf(WINDING, TWO));
		assertEquals("inside one square", 0x000000, rgb(img, 20, 20));
		assertEquals("the overlap: GDI's non-zero rule fills it (POI's XOR left it empty)", 0x000000, rgb(img, 45, 45));
		assertEquals("outside both", 0xffffff, rgb(img, 5, 5));
	}

	@Test
	public void alternateLeavesTheOverlapEmpty() throws Exception {
		BufferedImage img = render(wmf(ALTERNATE, TWO));
		assertEquals("inside one square", 0x000000, rgb(img, 20, 20));
		assertEquals("the overlap: even-odd leaves it empty, as before", 0xffffff, rgb(img, 45, 45));
		assertEquals("outside both", 0xffffff, rgb(img, 5, 5));
	}

	/** 1,200 overlapping squares: 50 s on 17.3.7's code (measured; 400 took 4.7 s); well under a second now */
	@Test(timeout = 30000)
	public void manyOverlappingPolygonsDrawInLinearTime() throws Exception {
		int n = 1200;
		int[][] many = new int[n][];
		for (int i = 0; i < n; i++) {
			many[i] = square(100 + i * 600 / n, 100 + (i * 7919 % n) * 600 / n, 300);
		}
		BufferedImage img = render(wmf(WINDING, many));
		assertEquals("inside the squares", 0x000000, rgb(img, 40, 40));
	}

	private static int rgb(BufferedImage img, int x, int y) {
		return img.getRGB(x, y) & 0xffffff;
	}

	private static int[] square(int x, int y, int s) {
		return new int[] {x, y, x + s, y, x + s, y + s, x, y + s};
	}

	private static BufferedImage render(byte[] data) throws Exception {
		HwmfPicture pic = new HwmfPicture(new ByteArrayInputStream(data));
		BufferedImage img = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		try {
			g.setColor(Color.WHITE);
			g.fillRect(0, 0, 100, 100);
			pic.draw(g, new Rectangle2D.Double(0, 0, 100, 100));
		} finally {
			g.dispose();
		}
		assertTrue(pic.getRecords().size() > 0);
		return img;
	}

	/** a placeable WMF, 1,000 by 1,000 logical units at 1,000 an inch: a solid black brush, a null pen, the fill mode
	 *  (META_SETPOLYFILLMODE) and one META_POLYPOLYGON of the polygons given (x, y pairs) */
	private static byte[] wmf(int fillMode, int[][] polys) {
		int pts = 0;
		for (int[] p : polys) pts += p.length / 2;
		int ppWords = 3 + 1 + polys.length + 2 * pts;
		ByteBuffer b = ByteBuffer.allocate(22 + 18 + 2 * (5 + 5 + 7 + 8 + 4 + 4 + 4 + ppWords + 3)).order(ByteOrder.LITTLE_ENDIAN);
		// placeable header: key, handle, bounds, units an inch, reserved, checksum
		b.putInt(0x9AC6CDD7).putShort((short) 0).putShort((short) 0).putShort((short) 0).putShort((short) 1000)
				.putShort((short) 1000).putShort((short) 1000).putInt(0).putShort((short) 0);
		// header: memory metafile, 9 words, version 3, size, 2 objects, largest record, no members
		b.putShort((short) 1).putShort((short) 9).putShort((short) 0x300).putInt(0).putShort((short) 2).putInt(ppWords)
				.putShort((short) 0);
		b.putInt(5).putShort((short) 0x020B).putShort((short) 0).putShort((short) 0); // META_SETWINDOWORG y, x
		b.putInt(5).putShort((short) 0x020C).putShort((short) 1000).putShort((short) 1000); // META_SETWINDOWEXT y, x
		b.putInt(7).putShort((short) 0x02FC).putShort((short) 0).putInt(0x000000).putShort((short) 0); // brush: BS_SOLID black
		b.putInt(8).putShort((short) 0x02FA).putShort((short) 5).putShort((short) 0).putShort((short) 0).putInt(0); // pen: PS_NULL
		b.putInt(4).putShort((short) 0x012D).putShort((short) 0); // META_SELECTOBJECT the brush
		b.putInt(4).putShort((short) 0x012D).putShort((short) 1); // META_SELECTOBJECT the pen
		b.putInt(4).putShort((short) 0x0106).putShort((short) fillMode); // META_SETPOLYFILLMODE
		b.putInt(ppWords).putShort((short) 0x0538).putShort((short) polys.length); // META_POLYPOLYGON
		for (int[] p : polys) b.putShort((short) (p.length / 2));
		for (int[] p : polys) for (int v : p) b.putShort((short) v);
		b.putInt(3).putShort((short) 0); // META_EOF
		return b.array();
	}
}
