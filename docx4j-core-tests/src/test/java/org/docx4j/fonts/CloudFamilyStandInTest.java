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
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * A family of Office's cloud fonts is not an absent font to Word, which downloads it and draws it; where docx4j
 * lacks the file it draws a stand-in of the face's own class, not Word's Cambria or Calibri for a font it cannot
 * find.  And a list of families written as the name names its first.
 *
 * <p>Measured: bench 1cd4f9ee6c (neurotic_docx_bench convert_1000), whose runs name {@code Roboto, sans-serif}
 * with no fontTable entry - Word for Mac's PDF and Word for Windows' are in Roboto; on gate x800 (Linux, Word for
 * Windows' goldens) its line parity was 1.0 drawn in Arimo and 0.5 in Cambria.  The bench's oracle Mac draws the
 * named face for Roboto (10 documents), Lato, Open Sans, Source Sans Pro and Segoe UI.  The classes are the
 * catalogue's PANOSE, in {@code word-for-mac-cloud-families.txt}.</p>
 *
 * <p>The stand-ins here are the Liberation faces of the test classpath, put where a machine has Arial, Times New
 * Roman, Courier New and Calibri.</p>
 *
 * @since 17.3.9
 */
public class CloudFamilyStandInTest {

	private static PhysicalFont arial, times, courier, calibri;

	@BeforeClass
	public static void fonts() {
		new IdentityPlusMapper(); // discovery
		arial = PhysicalFonts.get("Liberation Sans");
		times = PhysicalFonts.get("Liberation Serif");
		courier = PhysicalFonts.get("Liberation Mono");
		calibri = PhysicalFonts.get("Liberation Sans Narrow") != null ? PhysicalFonts.get("Liberation Sans Narrow") : times;
		Assume.assumeTrue("Liberation not on the classpath", arial != null && times != null);
		if (courier == null) courier = times;
	}

	private static Set<String> names(String... n) {
		return new HashSet<String>(Arrays.asList(n));
	}

	private static IdentityPlusMapper mapper() {
		IdentityPlusMapper m = new IdentityPlusMapper();
		m.put("Arial", arial);
		m.put("Times New Roman", times);
		m.put("Courier New", courier);
		m.put("Calibri", calibri);
		m.put("Cambria", times);
		return m;
	}

	@Test
	public void theCataloguesClasses() {
		assertEquals("sans", WordLineMetrics.cloudFamilyClass("Lato"));
		assertEquals("sans", WordLineMetrics.cloudFamilyClass("Source Sans Pro"));
		assertEquals("sans", WordLineMetrics.cloudFamilyClass(" open sans "));
		assertEquals("serif", WordLineMetrics.cloudFamilyClass("Georgia Pro"));
		assertEquals("serif", WordLineMetrics.cloudFamilyClass("Source Serif Pro"));
		assertEquals("mono", WordLineMetrics.cloudFamilyClass("Roboto Mono"));
		assertEquals("script", WordLineMetrics.cloudFamilyClass("Kristen ITC"));
		// Roboto's PANOSE in the catalogue is 2 0 0 0 ..: no class there, a sans by docx4j's names
		assertEquals("other", WordLineMetrics.cloudFamilyClass("Roboto"));
		assertNull(WordLineMetrics.cloudFamilyClass("Qzxa29"));
		assertNull(WordLineMetrics.cloudFamilyClass(null));
		assertTrue(WordLineMetrics.wordForMacCanFetch("Roboto"));
	}

	@Test
	public void theFirstFamilyOfAList() {
		assertEquals("Roboto", Mapper.wordFamilyOf("Roboto, sans-serif"));
		assertEquals("Roboto", Mapper.wordFamilyOf("Roboto"));
		// as written: the quotation marks are part of the name, and it is a font nobody has
		assertEquals("\"Calibri\"", Mapper.wordFamilyOf("\"Calibri\", Arial, sans-serif"));
		assertNull(Mapper.wordFamilyOf(null));
	}

	@Test
	public void aCloudFamilyIsDrawnInAStandInOfItsClass() throws Exception {
		Assume.assumeTrue("the machine has none of them", PhysicalFonts.get("Roboto") == null && PhysicalFonts.get("Lato") == null
				&& PhysicalFonts.get("Georgia Pro") == null && PhysicalFonts.get("Quire Sans") == null
				&& PhysicalFonts.get("Bierstadt") == null && PhysicalFonts.get("Walbaum Display") == null
				&& PhysicalFonts.get("Dreaming Outloud Pro") == null);
		IdentityPlusMapper m = mapper();
		Set<String> fonts = names("Roboto", "Lato", "Quire Sans", "Bierstadt", "Georgia Pro", "Walbaum Display", "Dreaming Outloud Pro",
				"Roboto, sans-serif", "Qzxa29", "\"Calibri\", Arial, sans-serif", "Qzx Other, sans-serif");
		m.addCloudFamilySubstitutes(fonts);

		// sans: Arial's stand-in.  (Roboto is a sans by docx4j's own names too: a face of that class.)
		for (String sans : new String[] { "Roboto", "Quire Sans", "Bierstadt", "Roboto, sans-serif" }) {
			PhysicalFont pf = m.get(sans);
			assertNotNull(sans, pf);
			assertEquals(sans + " -> " + pf.getName(), FontFallback.FontClass.SANS, FontFallback.classOf(pf.getName()));
		}
		assertSame("the catalogue's class, where docx4j's names say nothing", arial, m.get("Quire Sans"));
		// serif: Times New Roman's
		// (Georgia Pro by docx4j's own tables, which know Georgia: a serif of theirs)
		assertNotNull(m.get("Georgia Pro"));
		assertEquals(FontFallback.FontClass.SERIF, FontFallback.classOf(m.get("Georgia Pro").getName()));
		assertSame(times, m.get("Walbaum Display"));
		// script: Calibri's
		// (not Kristen ITC, which Office installs on Windows: a machine with it needs no stand-in)
		assertSame(calibri, m.get("Dreaming Outloud Pro"));

		// the list's line is its first family's
		assertEquals("Roboto", m.lineMetricsFamily("Roboto, sans-serif"));

		// neither installed nor a cloud family: not this pass's, and Word's absent-face rule stands
		assertNull(m.get("Qzxa29"));
		assertNull(m.get("\"Calibri\", Arial, sans-serif"));
		assertNull(m.get("Qzx Other, sans-serif"));
		m.addWordDefaultSubstitutes(fonts, null);
		assertSame("Cambria, with no fontTable entry", times, m.get("Qzxa29"));
		assertSame(times, m.get("\"Calibri\", Arial, sans-serif"));
		assertSame(times, m.get("Qzx Other, sans-serif"));
		assertEquals("Cambria", m.lineMetricsFamily("Qzxa29"));
		// Lato is a cloud sans which docx4j leaves to the document default on purpose (measured: Arial's widths set
		// a Lato document a page longer than the default did, FontFallback.leaveUnmapped): neither pass takes it
		assertNull(m.get("Lato"));
		// and the cloud families are not Word-defaulted afterwards
		assertSame(arial, m.get("Quire Sans"));
	}

	/**
	 * Cloud families the pass leaves where they were.  Gate x802 (Linux, Word for Windows' PDFs, line parity)
	 * with f9bb973a4, which drew every cloud sans in Arial's stand-in: Gill Sans MT in Arimo for the document
	 * default's Carlito took ndb dd9c48af48 from 0.9375 to 0.8036, ed65623ab9 0.9503 to 0.8199, e937906728
	 * 0.9225 to 0.8592 and a3e81bfee9 0.9348 to 0.8938; Haettenschweiler real 5427 from 0.963 to 0.9167;
	 * Agency FB real2 11807; MS Mincho, monospaced by the catalogue's PANOSE, put Cousine into ndb a4ebc0e89c;
	 * DM Sans Medium, a sans only by the word in its name, moved 6f5247c921.
	 */
	@Test
	public void theFamiliesLeftAsTheyWere() throws Exception {
		IdentityPlusMapper m = mapper();
		String[] left = { "Gill Sans MT", "Gill Sans", "Haettenschweiler", "Agency FB", "Source Sans Pro", "Lato",
				"MS Mincho", "MS Gothic", "DM Sans Medium", "Montserrat" };
		for (String name : left) Assume.assumeTrue(name + " is on this machine", PhysicalFonts.get(name) == null || name.equals("Source Sans Pro"));
		m.addCloudFamilySubstitutes(names(left));
		for (String name : left) {
			if (PhysicalFonts.get(name) != null) continue;
			assertNotNull(name + " is a cloud family", WordLineMetrics.cloudFamilyClass(name));
			assertNull(name, m.get(name));
		}
		// what the metric pass has mapped is not this pass's either: Calibri stays Carlito, whatever the catalogue says
		assertEquals("sans", WordLineMetrics.cloudFamilyClass("Calibri"));
		IdentityPlusMapper mapped = new IdentityPlusMapper();
		mapped.put("Calibri", times);
		mapped.put("Arial", arial);
		mapped.addCloudFamilySubstitutes(names("Calibri"));
		assertSame(times, mapped.get("Calibri"));
	}

	@Test
	public void aListWhoseFirstFamilyTheMapperHas() throws Exception {
		IdentityPlusMapper m = mapper();
		m.addCloudFamilySubstitutes(names("Arial, Helvetica, sans-serif", "Times New Roman,serif"));
		assertSame(arial, m.get("Arial, Helvetica, sans-serif"));
		assertSame(times, m.get("Times New Roman,serif"));
		assertEquals("Arial", m.lineMetricsFamily("Arial, Helvetica, sans-serif"));
	}

	/** Under the Mac target a list naming a cloud family keeps that family's own line, as the name alone does. */
	@Test
	public void theLineOfAListNamingACloudFamily() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		Mapper m = pkg.getFontMapper();
		m.put("Arial", arial);
		m.addCloudFamilySubstitutes(names("Roboto, sans-serif"));
		PhysicalFont drawn = m.get("Roboto, sans-serif");
		assertNotNull(drawn);
		RunFontSelector selector = FontsTestSupport.xslFoSelector(pkg);
		selector.setTarget("mac");
		assertEquals(WordLineMetrics.forMacNamed("Roboto"), selector.lineMetricsFamily("Roboto, sans-serif", drawn));
		// Roboto's line: 23.52pt at 19.92pt in Word for Mac's PDF (round fonts3, fn08), its hhea 1.1719
		assertEquals(23.52, WordLineMetrics.get(selector.lineMetricsFamily("Roboto, sans-serif", drawn), drawn).lineHeightFactor() * 19.92, 0.24);
		selector.setTarget("windows");
		assertEquals("Roboto", selector.lineMetricsFamily("Roboto, sans-serif", drawn));
	}
}
