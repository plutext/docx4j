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
import static org.junit.Assert.assertNull;

import java.nio.ByteBuffer;

import org.junit.Test;

/**
 * A font's ascent and line height as Office reads them ({@link VerticalMetrics}), on font files of three tables
 * written here with the metrics of the faces measured (CR-037's gate with Office's own faces, 2026-12-01).
 */
public class VerticalMetricsTest {

	private static final double EPS = 1e-9;

	/** A TrueType file holding only head, hhea and OS/2, with the metrics given (OS/2 {@code os2Length} long) */
	static ByteBuffer font(int tag, int upem, int hheaAscender, int hheaDescender, int hheaLineGap, boolean useTypo,
			int typoAscender, int typoDescender, int typoLineGap, int winAscent, int winDescent, int os2Length) {
		int dir = 12 + 3 * 16, head = dir, hhea = head + 54, os2 = hhea + 36;
		ByteBuffer b = ByteBuffer.allocate(os2 + os2Length);
		b.putInt(0, tag);
		b.putShort(4, (short) 3);
		int[][] tables = { { 0x4F532F32, os2, os2Length }, { 0x68656164, head, 54 }, { 0x68686561, hhea, 36 } };
		for (int i = 0; i < 3; i++) {
			b.putInt(12 + 16 * i, tables[i][0]);
			b.putInt(12 + 16 * i + 8, tables[i][1]);
			b.putInt(12 + 16 * i + 12, tables[i][2]);
		}
		b.putShort(head + 18, (short) upem);
		b.putShort(hhea + 4, (short) hheaAscender);
		b.putShort(hhea + 6, (short) hheaDescender);
		b.putShort(hhea + 8, (short) hheaLineGap);
		if (os2Length >= 78) {
			b.putShort(os2 + 62, (short) (useTypo ? 0x80 : 0x40));
			b.putShort(os2 + 68, (short) typoAscender);
			b.putShort(os2 + 70, (short) typoDescender);
			b.putShort(os2 + 72, (short) typoLineGap);
			b.putShort(os2 + 74, (short) winAscent);
			b.putShort(os2 + 76, (short) winDescent);
		}
		return b;
	}

	@Test
	public void calibriIsReadByItsWindowsAscent() {
		// Calibri 6.23: hhea 1536/-512/452, Windows 1950/550; Java's ascent is hhea's, 0.2 em short of Office's
		VerticalMetrics m = VerticalMetrics.read(font(0x00010000, 2048, 1536, -512, 452, false, 1536, -512, 452, 1950, 550, 96));
		assertEquals(1950.0 / 2048, m.getAscent(), EPS);
		assertEquals(2500.0 / 2048, m.getLineHeight(), EPS);
	}

	@Test
	public void carlitoIsAsJavaReadsIt() {
		// Carlito: hhea 1950/-550/0, the Windows metrics; nothing moves
		VerticalMetrics m = VerticalMetrics.read(font(0x00010000, 2048, 1950, -550, 0, false, 1536, -512, 452, 1950, 550, 96));
		assertEquals(1950.0 / 2048, m.getAscent(), EPS);
		assertEquals(2500.0 / 2048, m.getLineHeight(), EPS);
	}

	@Test
	public void useTypoMetricsReadsTheTypographicMetrics() {
		// Aptos 2.01: USE_TYPO_METRICS, typo 1923/-577/0, Windows 2068/563
		VerticalMetrics m = VerticalMetrics.read(font(0x00010000, 2048, 1923, -577, 0, true, 1923, -577, 0, 2068, 563, 96));
		assertEquals(1923.0 / 2048, m.getAscent(), EPS);
		assertEquals(2500.0 / 2048, m.getLineHeight(), EPS);
	}

	@Test
	public void theLineIsHheasWhereItIsTheTaller() {
		// Liberation Sans: hhea 1854/-434/67 (2355), Windows 1854/434 (2288)
		VerticalMetrics m = VerticalMetrics.read(font(0x00010000, 2048, 1854, -434, 67, false, 1491, -431, 307, 1854, 434, 96));
		assertEquals(1854.0 / 2048, m.getAscent(), EPS);
		assertEquals(2355.0 / 2048, m.getLineHeight(), EPS);
	}

	@Test
	public void noMetricsWithoutThem() {
		// a CFF font is read as a TrueType one
		VerticalMetrics cff = VerticalMetrics.read(font(0x4F54544F, 1000, 800, -200, 0, false, 800, -200, 0, 900, 250, 96));
		assertEquals(0.9, cff.getAscent(), EPS);
		// a collection, an OS/2 table too short for the Windows metrics, no Windows ascent
		assertNull(VerticalMetrics.read(font(0x74746366, 2048, 1536, -512, 452, false, 1536, -512, 452, 1950, 550, 96)));
		assertNull(VerticalMetrics.read(font(0x00010000, 2048, 1536, -512, 452, false, 1536, -512, 452, 1950, 550, 68)));
		assertNull(VerticalMetrics.read(font(0x00010000, 2048, 1536, -512, 452, false, 1536, -512, 452, 0, 0, 96)));
		assertNull(VerticalMetrics.of(null));
	}
}
