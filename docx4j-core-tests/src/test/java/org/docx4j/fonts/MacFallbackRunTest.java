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

import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Arabic in a font with no Arabic, as Word for Mac draws it: which face, and on whose line.  Word for Mac
 * 16.115.3, round fonts3 ({@code docx4j-layout-fidelity/tools/word_font_probes.py}, probes ca: two lines of Arabic
 * at 20pt, the font in every slot and in ascii and hAnsi alone, a plain run and an rtl one, with and without
 * {@code w:themeFontLang w:bidi}):
 *
 * <pre>
 *   the run's font                  Word for Mac draws    a line (at 19.92pt)   docx4j, before
 *   Aptos                           Arial                 23.04                 Arial, 24.4 (Aptos's line)
 *   Verdana                         Arial                 23.04                 Arial, 24.2 (Verdana's)
 *   Cambria                         Times New Roman       23.04                 Times New Roman, 23.4 (Cambria's)
 *   Georgia                         Times New Roman       23.04                 Times New Roman, 22.6 (Georgia's)
 *   Helvetica                       Times New Roman       23.04                 Arial
 *   an absent face, entry roman     Times New Roman       23.04                 SF Arabic, 23.4
 *   Geeza Pro                       Geeza Pro             27.12                 SF Arabic, 23.4 (it cannot read the file)
 * </pre>
 *
 * The faces are Microsoft's and Apple's, so the rule is tested on names, classes and the line tables' numbers,
 * with the Liberation faces of the test classpath standing for "a serif" and "a sans".
 *
 * @since 17.3.9
 */
public class MacFallbackRunTest {

	private static final boolean MAC = true, WINDOWS = false;

	/** Word for Mac's line for the fallback run, read from its PDF: 23.04pt at 19.92pt (a dot is 0.24). */
	private static final double WORD_MAC_ARIAL_OR_TIMES = 23.04, WORD_MAC_GEEZA_PRO = 27.12, SIZE = 19.92, DOT = 0.24;

	@BeforeClass
	public static void fonts() {
		new IdentityPlusMapper(); // discovery
		Assume.assumeTrue("Liberation not on the classpath",
				PhysicalFonts.get(FontsTestSupport.SANS) != null && PhysicalFonts.get(FontsTestSupport.SERIF) != null);
	}

	@Test
	public void theFace() {
		PhysicalFont serif = PhysicalFonts.get(FontsTestSupport.SERIF), sans = PhysicalFonts.get(FontsTestSupport.SANS);
		FontFallback.FontClass unknown = FontFallback.FontClass.UNKNOWN;
		// an absent face no table knows: the class of the face it is drawn in (Cambria for a roman entry)
		assertEquals("Times New Roman", FontFallback.arabicFallbackFamily("Qzxc Antiqua", unknown, serif, MAC));
		assertEquals("Times New Roman", FontFallback.arabicFallbackFamily("Qzxc Antiqua", unknown, serif, WINDOWS));
		assertEquals("Arial", FontFallback.arabicFallbackFamily("Qzxc03", unknown, sans, MAC));
		assertNull("nothing to go by", FontFallback.arabicFallbackFamily("Qzxc Antiqua", unknown, null, MAC));
		// by name: Verdana a sans, Georgia a serif
		assertEquals("Arial", FontFallback.arabicFallbackFamily("Verdana", FontFallback.classOf("Verdana"), null, MAC));
		assertEquals("Times New Roman", FontFallback.arabicFallbackFamily("Georgia", FontFallback.classOf("Georgia"), null, MAC));
		// Helvetica: Times New Roman in Word for Mac (its PANOSE is zeros); a sans by name for Word for Windows
		assertEquals("Times New Roman", FontFallback.arabicFallbackFamily("Helvetica", FontFallback.classOf("Helvetica"), null, MAC));
		assertEquals("Arial", FontFallback.arabicFallbackFamily("Helvetica", FontFallback.classOf("Helvetica"), null, WINDOWS));
		assertEquals("Arial", FontFallback.arabicFallbackFamily("Helvetica Neue", FontFallback.classOf("Helvetica Neue"), null, MAC));
	}

	@Test
	public void theLineIsTheDrawnFaces() {
		String aptos = WordLineMetrics.forMacNamed("Aptos"), cambria = WordLineMetrics.forMacNamed("Cambria");
		// drawn in one of Word for Mac's faces: that face's line
		String arial = RunFontSelector.fallbackLineFamily("Aptos", "Arial", "Arial", MAC, aptos);
		assertEquals(WordLineMetrics.forMac("Arial"), arial);
		assertEquals(WordLineMetrics.forMac("Arial"), RunFontSelector.fallbackLineFamily("Verdana", "Arial", "Arial Bold", MAC, "x"));
		String times = RunFontSelector.fallbackLineFamily("Cambria", "Times New Roman", "Times New Roman", MAC, cambria);
		assertEquals(WordLineMetrics.forMac("Times New Roman"), times);
		assertEquals(WORD_MAC_ARIAL_OR_TIMES, WordLineMetrics.get(arial, null).lineHeightFactor() * SIZE, DOT);
		assertEquals(WORD_MAC_ARIAL_OR_TIMES, WordLineMetrics.get(times, null).lineHeightFactor() * SIZE, DOT);
		// where the document fonts' own lines are not Word's: Aptos 24.3, Cambria 23.35
		assertEquals(24.32, WordLineMetrics.get(aptos, null).lineHeightFactor() * SIZE, 0.01);
		assertEquals(23.35, WordLineMetrics.get(cambria, null).lineHeightFactor() * SIZE, 0.01);

		// drawn in a face which is not one of Word for Mac's (this machine's last resort): the document font's
		assertEquals(aptos, RunFontSelector.fallbackLineFamily("Aptos", ".SF Arabic", ".SF Arabic", MAC, aptos));
		assertEquals(aptos, RunFontSelector.fallbackLineFamily("Aptos", "Noto Naskh Arabic", "Noto Naskh Arabic", MAC, aptos));
		// Geeza Pro draws its own Arabic in Word for Mac: its own line, whatever docx4j must draw it in
		String geeza = WordLineMetrics.forMacNamed("Geeza Pro");
		assertEquals(geeza, RunFontSelector.fallbackLineFamily("Geeza Pro", "Times New Roman", "Times New Roman", MAC, geeza));
		assertEquals(WORD_MAC_GEEZA_PRO, WordLineMetrics.get(geeza, null).lineHeightFactor() * SIZE, DOT);
		// the Windows target: the document font's line, as before
		assertEquals("Aptos", RunFontSelector.fallbackLineFamily("Aptos", "Arial", "Arial", WINDOWS, "Aptos"));
	}
}
