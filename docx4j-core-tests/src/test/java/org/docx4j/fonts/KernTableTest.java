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
package org.docx4j.fonts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import java.net.URL;

import org.junit.Test;

/**
 * {@link KernTable}: a TrueType file's legacy kern table, read as fontTools reads it (CR-082), on the fonts docx4j
 * ships: Liberation Sans has one (908 pairs), Carlito none.
 */
public class KernTableTest {

	private static URL font(String path) {
		URL u = KernTableTest.class.getClassLoader().getResource(path);
		assertNotNull(path, u);
		return u;
	}

	@Test
	public void liberationSansPairsAreFontToolsOnes() throws Exception {
		KernTable t = KernTable.of(font("fonts/LiberationSans-Regular.ttf").toURI());
		assertNotNull(t);
		assertEquals(2048, t.getUnitsPerEm());
		assertEquals(908, t.size());
		// glyph ids and values as fontTools gives them
		assertEquals(-152, t.pair(36, 57)); // A V
		assertEquals(-227, t.pair(55, 72)); // T e
		assertEquals(-152, t.pair(47, 55)); // L T
		assertEquals(-188, t.pair(60, 82)); // Y o
		assertEquals(0, t.pair(86, 86)); // s s
		assertEquals(0, t.pair(68, 69)); // a b
		// read once a file
		assertSame(t, KernTable.of(font("fonts/LiberationSans-Regular.ttf").toURI()));
	}

	/**
	 * Subtables as Word's fonts may hold them: a format 0 whose 16-bit length has wrapped (Aptos's), a cross-stream one
	 * (left out), one with the override bit (replacing), and a format 2, after which nothing is read
	 */
	@Test
	public void subtablesAreReadAsTheSpecSays() {
		java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(512);
		b.putInt(0, 0x00010000).putShort(4, (short) 2);
		b.putInt(12, 0x68656164).putInt(20, 64).putInt(24, 54); // head at 64
		b.putInt(28, 0x6B65726E).putInt(36, 128).putInt(40, 300); // kern at 128
		b.putShort(64 + 18, (short) 1000);
		int at = 128;
		b.putShort(at, (short) 0).putShort(at + 2, (short) 5);
		at += 4;
		at = subtable(b, at, 0x0001, 6, new int[][] { { 1, 2, -10 }, { 3, 4, 5 } }); // a length too short to hold its pairs
		at = subtable(b, at, 0x0005, -1, new int[][] { { 1, 2, -99 } }); // cross-stream
		at = subtable(b, at, 0x0009, -1, new int[][] { { 3, 4, 7 } }); // override
		at = subtable(b, at, 0x0201, -1, new int[0][]); // format 2
		subtable(b, at, 0x0001, -1, new int[][] { { 5, 6, -1 } });
		KernTable t = KernTable.read(b);
		assertNotNull(t);
		assertEquals(1000, t.getUnitsPerEm());
		assertEquals(-10, t.pair(1, 2));
		assertEquals(7, t.pair(3, 4));
		assertEquals(0, t.pair(5, 6));
	}

	/** A format 0 subtable at {@code at}, its length field {@code length} (-1: its true length); where the next starts */
	private static int subtable(java.nio.ByteBuffer b, int at, int coverage, int length, int[][] pairs) {
		int real = 14 + 6 * pairs.length;
		b.putShort(at, (short) 0).putShort(at + 2, (short) (length < 0 ? real : length)).putShort(at + 4, (short) coverage)
				.putShort(at + 6, (short) pairs.length);
		for (int i = 0; i < pairs.length; i++) {
			b.putShort(at + 14 + 6 * i, (short) pairs[i][0]).putShort(at + 16 + 6 * i, (short) pairs[i][1]).putShort(at + 18 + 6 * i,
					(short) pairs[i][2]);
		}
		return at + real;
	}

	@Test
	public void aFontWithoutOneHasNone() throws Exception {
		assertNull(KernTable.of(font("fonts/Carlito/Carlito-Regular.ttf").toURI()));
		assertNull(KernTable.of(null));
	}
}
