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
import static org.junit.Assert.assertSame;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.FontTablePart;
import org.docx4j.wml.Fonts;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * The faces Word substitutes by a font's <em>name</em>, and for a symbol its face lacks.  Word for Mac 16.115.3,
 * round fonts3 ({@code docx4j-layout-fidelity/tools/word_font_probes.py}, probes fb03, fb04, fb07, fb08 and
 * fb10..fb12, each the same under an Aptos, a Calibri and a Georgia document default):
 *
 * <pre>
 *   the document asks for                              Word for Mac draws           docx4j, before
 *   Stencil Std (decorative, charset 4D)               Impact                       Calibri
 *   Kaiti TC (auto, charset 88), Han and Latin         Microsoft JhengHei, 34.56pt  Arial Unicode MS + Calibri,
 *                                                      a line at 20pt               24.48
 *   a bullet U+25CF, Noto Sans Symbols altName Calibri Calibri                      Segoe UI Symbol
 *   a bullet U+25CF, an absent face with no entry      Times New Roman              Segoe UI Symbol
 * </pre>
 *
 * The faces here are stand-ins: the two Liberation faces on the test classpath, put where the Mac has Impact,
 * Calibri, Cambria and Times New Roman.  Microsoft JhengHei's line is the table's (numbers, not a font file).
 *
 * @since 17.3.9
 */
public class WordNameSubstituteTest {

	private static final String SANS = FontsTestSupport.SANS, SERIF = FontsTestSupport.SERIF;

	/** Word for Mac's line for Kaiti TC's text at 20pt (19.92 as drawn), drawn in Microsoft JhengHei. */
	private static final double WORD_MAC_KAITI_TC_20PT = 34.56;
	/** What docx4j gave it: Calibri's. */
	private static final double WAS_KAITI_TC_20PT = 24.48;

	private static final int BULLET = 0x25CF;

	@BeforeClass
	public static void fonts() {
		new IdentityPlusMapper(); // discovery
		Assume.assumeTrue("Liberation not on the classpath", PhysicalFonts.get(SANS) != null && PhysicalFonts.get(SERIF) != null);
	}

	private static Set<String> names(String... n) {
		return new HashSet<String>(Arrays.asList(n));
	}

	@Test
	public void wordsSubstituteByName() {
		assertEquals("Impact", Mapper.wordNameSubstitute("Stencil Std"));
		assertEquals("Impact", Mapper.wordNameSubstitute(" stencil std "));
		assertEquals("Microsoft JhengHei", Mapper.wordNameSubstitute("Kaiti TC"));
		// its native name (bench 61e555c547 names both)
		assertEquals("Microsoft JhengHei", Mapper.wordNameSubstitute("\u6977\u9AD4-\u7E41"));
		// by name: the same entry under another name is the family rule's Calibri (fb03's control)
		assertNull(Mapper.wordNameSubstitute("Qzxb Stencil"));
		assertNull(Mapper.wordNameSubstitute("Stencil"));
		assertNull(Mapper.wordNameSubstitute(null));
	}

	@Test
	public void theSubstituteIsTheFaceAndTheLine() {
		IdentityPlusMapper m = new IdentityPlusMapper();
		// a machine with Impact (the Mac: macOS's own) and without Microsoft JhengHei
		Assume.assumeTrue(PhysicalFonts.get("Microsoft JhengHei") == null && PhysicalFonts.get("Stencil Std") == null
				&& PhysicalFonts.get("Kaiti TC") == null);
		m.put("Impact", PhysicalFonts.get(SANS));
		m.put("Calibri", PhysicalFonts.get(SERIF));
		m.addWordNameSubstitutes(names("Stencil Std", "Kaiti TC", "Qzxb Stencil"));
		assertSame(PhysicalFonts.get(SANS), m.get("Stencil Std"));
		assertEquals("Impact", m.lineMetricsFamily("Stencil Std"));
		assertNull("not a name Word substitutes", m.get("Qzxb Stencil"));

		// Kaiti TC: no face here, so the later passes give it one; the line is JhengHei's all the same
		assertNull(m.get("Kaiti TC"));
		assertEquals("Microsoft JhengHei", m.lineMetricsFamily("Kaiti TC"));
		m.addWordDefaultSubstitutes(names("Stencil Std", "Kaiti TC"), null);
		assertEquals("Word's default does not take the line back", "Microsoft JhengHei", m.lineMetricsFamily("Kaiti TC"));
		double line = WordLineMetrics.get(m.lineMetricsFamily("Kaiti TC"), null).lineHeightFactor() * 19.92;
		assertEquals(WORD_MAC_KAITI_TC_20PT, line, 0.13); // Word's PDF is read to 0.24pt (a 300 dpi dot)
		assertEquals(WAS_KAITI_TC_20PT, WordLineMetrics.get("Calibri", null).lineHeightFactor() * 19.92, 0.2);

		// a font the mapper already has a face for is left alone
		IdentityPlusMapper has = new IdentityPlusMapper();
		has.put("Stencil Std", PhysicalFonts.get(SERIF));
		has.put("Impact", PhysicalFonts.get(SANS));
		has.addWordNameSubstitutes(names("Stencil Std"));
		assertSame(PhysicalFonts.get(SERIF), has.get("Stencil Std"));
	}

	@Test
	public void aSymbolTheFaceLacks() throws Exception {
		PhysicalFont sans = PhysicalFonts.get(SANS), serif = PhysicalFonts.get(SERIF);
		int[] bullet = { BULLET };
		Assume.assumeTrue("the stand-ins have U+25CF", FontFallback.covers(sans, bullet) && FontFallback.covers(serif, bullet));

		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		FontTablePart part = pkg.getMainDocumentPart().getFontTablePart();
		if (part == null) {
			part = new FontTablePart();
			pkg.getMainDocumentPart().addTargetPart(part);
		}
		part.setJaxbElement((Fonts) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:fonts xmlns:w=\"" + FontsTestSupport.W + "\">"
				// bench a3d29116c7's entry
				+ "<w:font w:name=\"Noto Sans Symbols\"><w:altName w:val=\"Calibri\"/><w:charset w:val=\"00\"/>"
				+ "<w:family w:val=\"auto\"/><w:pitch w:val=\"default\"/></w:font>"
				// an alternate the machine lacks: nothing to draw the symbol in
				+ "<w:font w:name=\"Qzxb Alt\"><w:altName w:val=\"Qzxb No Such Face\"/></w:font>"
				+ "</w:fonts>")));
		Mapper mapper = pkg.getFontMapper();
		mapper.put("Calibri", sans);            // where the Mac has Word's Calibri
		mapper.put("Times New Roman", serif);   // and its Times New Roman
		mapper.put("Qzxb08", serif);            // an absent face with no entry: Cambria, a serif
		mapper.put("Qzxb Swiss", sans);         // one whose entry says swiss: Calibri

		RunFontSelector selector = FontsTestSupport.xslFoSelector(pkg);
		for (String target : new String[] { "mac", "windows" }) {
			selector.setTarget(target);
			assertSame(target + ": the document's alternate, which has the bullet", sans,
					selector.wordSymbolFace("Noto Sans Symbols", bullet));
			assertNull(target, selector.wordSymbolFace("Qzxb Alt", bullet));
			assertNull(target + ": a sans face's missing symbol is the symbol faces'", selector.wordSymbolFace("Qzxb Swiss", bullet));
		}
		selector.setTarget("mac");
		assertSame("Times New Roman for a serif face's missing symbol", serif, selector.wordSymbolFace("Qzxb08", bullet));
		assertNull("where Times New Roman has it", selector.wordSymbolFace("Qzxb08", new int[] { 0x10FFFD }));
		selector.setTarget("windows");
		assertNull("Word for Windows: Segoe UI Symbol, as before", selector.wordSymbolFace("Qzxb08", bullet));
	}
}
