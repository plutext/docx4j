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
package org.docx4j.chart.render.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.awt.Color;
import java.awt.font.TextAttribute;

import org.docx4j.model.chart.ChartFonts;
import org.junit.Test;

/**
 * A SmartArt diagram's text kerned as Word kerns it: by the face's legacy kern table, where its file has one
 * ({@link ChartFonts#withFontKernTables}; CR-082, Word's round cr082-orgfit). Liberation Sans carries one ("AV": -152
 * of 2048 units); Akasia (docx4j's Aptos clone) none, so it is kerned as before.
 */
public class TextStyleKernTableTest {

	private static final String FACE = "Liberation Sans";

	@Test
	public void kernedByTheTableWhereTheFontsSaySo() {
		ChartFonts fonts = ChartFonts.of(FACE, FACE, null).withFontKernTables();
		assertNotNull(fonts.kernTable(FACE, false, false));
		TextStyle s = new TextStyle(fonts, FACE, 20, false, false, Color.BLACK, 1200);
		// the font is left unkerned; the table's pair is added
		assertNull(s.getFont().getAttributes().get(TextAttribute.KERNING));
		assertEquals((1366 + 1366 - 152) * 20 / 2048.0, s.width("AV"), 1e-3);
		assertEquals(1366 * 2 * 20 / 2048.0, s.width("VV"), 1e-3); // no pair
		// drawn where measured: V from A's advance less the pair
		Drawing.Text t = s.text("AV", 0, 0, s.width("AV"), 0, "test");
		assertNotNull(t.places());
		assertEquals((1366 - 152) * 20 / 2048.0, t.places()[1], 1e-3);
	}

	@Test
	public void kernedByTheFontOtherwise() {
		// the fonts as charts use them, and a size below kern: as before
		TextStyle chart = new TextStyle(ChartFonts.of(FACE, FACE, null), FACE, 20, false, false, Color.BLACK, 1200);
		assertEquals(TextAttribute.KERNING_ON, chart.getFont().getAttributes().get(TextAttribute.KERNING));
		assertNull(chart.text("AV", 0, 0, chart.width("AV"), 0, "test").places());
		TextStyle small = new TextStyle(ChartFonts.of(FACE, FACE, null).withFontKernTables(), FACE, 10, false, false, Color.BLACK, 1200);
		assertEquals(1366 * 2 * 10 / 2048.0, small.width("AV"), 1e-3);
		// Akasia, docx4j's Aptos, has no table: the font kerns itself, as before (where real Aptos isn't installed)
		ChartFonts aptos = ChartFonts.of("Aptos", "Aptos", null).withFontKernTables();
		TextStyle a = new TextStyle(aptos, "Aptos", 20, false, false, Color.BLACK, 1200);
		org.junit.Assume.assumeTrue("Aptos is not drawn in Akasia here", a.getFont().getFamily().startsWith("Akasia"));
		assertNull(aptos.kernTable("Aptos", false, false));
		assertEquals(TextAttribute.KERNING_ON, a.getFont().getAttributes().get(TextAttribute.KERNING));
	}
}
