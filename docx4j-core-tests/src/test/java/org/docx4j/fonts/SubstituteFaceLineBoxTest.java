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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * Under the Mac target a line takes the metrics of the face drawn where the document's font is one Word for Mac
 * substitutes, as Word for Mac's lines do.  Three documents of the neurotic_docx_bench convert_1000 set (Word for
 * Mac 16.115 the oracle), each on a Mac with Word's own fonts:
 *
 * <pre>
 *   the document asks for             Word for Mac            docx4j, until 17.3.9
 *   Myriad Pro, altName Segoe UI      Arial, 12.65pt at 11    Segoe UI's line, 14.63 (+77pt by the page's foot)
 *   Noto Sans, altName Arial          Arial's line, 17.25     Noto Sans's line, 20.43 at 15pt
 *   Times                             Times New Roman, 11.5   the hhea box of the Mac's copy of it, 11.05 at 10pt
 * </pre>
 *
 * Under the Windows target nothing changes: Word for Windows has Segoe UI and Noto Sans, and the line is theirs.
 *
 * @since 17.3.9
 */
public class SubstituteFaceLineBoxTest {

	/** Word for Mac's line pitches, in points, read from its PDFs. */
	private static final double WORD_MAC_MYRIAD_PRO_11PT = 12.65, WORD_MAC_NOTO_SANS_15PT = 17.25,
			WORD_MAC_TIMES_10PT = 11.5;
	/** What docx4j made of them. */
	private static final double WAS_MYRIAD_PRO_11PT = 14.63, WAS_NOTO_SANS_15PT = 20.43;

	private static final double TOLERANCE = 0.03;

	private static final boolean MAC = true, WINDOWS = false;

	@Test
	public void wordForMacsFamilies() {
		for (String has : new String[] { "Arial", "Times New Roman", "Calibri", "Cambria", "Aptos", "Tahoma", "Verdana",
				"Arial Black", "Helvetica" /* the table's alias for Arial */ }) {
			assertTrue(has, WordLineMetrics.wordForMacHas(has));
		}
		for (String lacks : new String[] { "Segoe UI", "Noto Sans", "Lato", "No Such Font", null }) {
			assertFalse(String.valueOf(lacks), WordLineMetrics.wordForMacHas(lacks));
		}
		// the two the rule is for are families the table has a line for
		assertTrue(WordLineMetrics.hasTableEntry("Segoe UI"));
		assertTrue(WordLineMetrics.hasTableEntry("Noto Sans"));
	}

	/** Under the Mac target the answer is a name WordLineMetrics.forMac made (round fonts3: Word for Mac's line
	 *  is the hhea box, MacLineBoxTest); which family's it is, is this rule. */
	private static String mac(String family) {
		return WordLineMetrics.forMac(family);
	}

	private static final String THE_FILE_DRAWN = WordLineMetrics.forMac(null);

	@Test
	public void aFamilyWordForMacLacksIsNotTheLines() {
		final boolean NAMED = true, ALIAS = false, FETCHABLE = true, BY_ALT_NAME = false;
		// Myriad Pro's altName, Segoe UI, drawn in Arimo: the file's line (Arimo's is Arial's)
		assertEquals(THE_FILE_DRAWN, RunFontSelector.lineMetricsFamily("Segoe UI", ALIAS, BY_ALT_NAME, "Arimo", "Arimo Regular", MAC));
		// Noto Sans, drawn in the Arial its altName names: Arial's line, from the table
		assertEquals(mac("Arial"), RunFontSelector.lineMetricsFamily("Noto Sans", NAMED, BY_ALT_NAME, "Arial", "Arial", MAC));
		assertEquals(mac("Arial"), RunFontSelector.lineMetricsFamily("Noto Sans", NAMED, BY_ALT_NAME, "Arial", "Arial Bold", MAC));
		// a cloud family the run itself names is one Word for Mac fetches: its own line, whatever draws it here
		// (bench 6519f4775c, 8f05cb9991, 77dcdfd6dc, 6a583de2e9: Word's PDFs embed the named face)
		for (String cloud : new String[] { "Segoe UI", "Source Sans Pro", "Open Sans", "Kristen ITC", "Roboto", "Noto Sans" }) {
			assertTrue(cloud, WordLineMetrics.wordForMacCanFetch(cloud));
			assertEquals(cloud, WordLineMetrics.forMacNamed(cloud),
					RunFontSelector.lineMetricsFamily(cloud, NAMED, FETCHABLE, "Arimo", "Arimo Regular", MAC));
		}
		assertFalse(WordLineMetrics.wordForMacCanFetch("Myriad Pro"));
		assertFalse(WordLineMetrics.wordForMacCanFetch("No Such Font"));
		assertFalse(WordLineMetrics.wordForMacCanFetch(null));
		// a family Word for Mac lacks and cannot fetch (not in the catalogue), drawn in itself: it stays
		assertEquals(mac("Segoe UI"), RunFontSelector.lineMetricsFamily("Segoe UI", ALIAS, BY_ALT_NAME, "Segoe UI", "Segoe UI", MAC));
		// a family Word for Mac has stays whatever draws it (a metric clone, on a machine without it)
		assertEquals(WordLineMetrics.forMacNamed("Calibri"), RunFontSelector.lineMetricsFamily("Calibri", "Carlito", "Carlito Regular", MAC));
		assertEquals(WordLineMetrics.forMacNamed("Arial"), RunFontSelector.lineMetricsFamily("Arial", "Arimo", "Arimo Regular", MAC));
		assertEquals("through an alias", mac("Arial"), RunFontSelector.lineMetricsFamily("Arial", false, "Arimo", "Arimo Regular", MAC));
	}

	@Test
	public void aNameTheTableLacksTakesTheDrawnFamilysLine() {
		// "Times" is one Word for Mac draws in Times New Roman: its line, whatever draws it here
		assertEquals(WordLineMetrics.forMacNamed("Times"), RunFontSelector.lineMetricsFamily("Times", "Times New Roman", "Times New Roman", MAC));
		assertEquals(WordLineMetrics.get("Times New Roman", null).lineHeightFactor(),
				WordLineMetrics.get(WordLineMetrics.forMacNamed("Times"), null).lineHeightFactor(), 0.0001);
		assertEquals(mac("Times New Roman"), RunFontSelector.lineMetricsFamily("No Such Font", "Times New Roman", "Times New Roman Italic", MAC));
		// by the face's own name before its family: Arial Black's line is not Arial's
		assertEquals(mac("Arial Black"), RunFontSelector.lineMetricsFamily("No Such Font", "Arial", "Arial Black", MAC));
		// a face which is not one of its family's four, and has no line of its own in the table: the file's
		assertEquals(THE_FILE_DRAWN, RunFontSelector.lineMetricsFamily("No Such Font", "Arial", "Arial Fancy Poster", MAC));
		// a face Word for Mac lacks, or the table: the file's, as before
		assertEquals(THE_FILE_DRAWN, RunFontSelector.lineMetricsFamily("No Such Font", "Noto Sans", "Noto Sans", MAC));
		assertEquals(THE_FILE_DRAWN, RunFontSelector.lineMetricsFamily("No Such Font", "Arimo", "Arimo Regular", MAC));
		assertEquals(THE_FILE_DRAWN, RunFontSelector.lineMetricsFamily("No Such Font", null, null, MAC));
	}

	@Test
	public void theWindowsTargetIsUnchanged() {
		assertEquals("Segoe UI", RunFontSelector.lineMetricsFamily("Segoe UI", "Arimo", "Arimo Regular", WINDOWS));
		assertEquals("Noto Sans", RunFontSelector.lineMetricsFamily("Noto Sans", "Arial", "Arial", WINDOWS));
		assertEquals("Times", RunFontSelector.lineMetricsFamily("Times", "Times New Roman", "Times New Roman", WINDOWS));
		assertNull(RunFontSelector.lineMetricsFamily(null, "Arial", "Arial", WINDOWS));
	}

	/** The pitches, with Arimo (on the test classpath; Arial's metric clone) the face drawn. */
	@Test
	public void wordForMacsPitches() throws Exception {

		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		Mapper mapper = pkg.getFontMapper();
		PhysicalFont arimo = PhysicalFonts.get("Arimo Regular");
		assertNotNull("Arimo Regular (docx4j-export-fo-fonts-croscore)", arimo);
		// as addAltNameSubstitutes leaves a document whose fontTable says Myriad Pro, altName Segoe UI
		mapper.put("Myriad Pro", arimo);
		mapper.registerLineMetricsAlias("Myriad Pro", "Segoe UI");
		mapper.put("Noto Sans", arimo);

		RunFontSelector selector = FontsTestSupport.xslFoSelector(pkg);

		// Noto Sans as bench b7f325bd51 has it: resolved through its own w:altName, Arial
		mapper.decide("Noto Sans", FontDecision.Source.ALT_NAME, "w:altName Arial", null);
		// and Segoe UI named by the run, no alternate (bench 6519f4775c): Word for Mac fetches it
		mapper.put("Segoe UI", arimo);

		selector.setTarget("mac");
		assertEquals(WORD_MAC_MYRIAD_PRO_11PT, pitch(selector, "Myriad Pro", arimo, 11), TOLERANCE);
		assertEquals(WORD_MAC_NOTO_SANS_15PT, pitch(selector, "Noto Sans", arimo, 15), TOLERANCE);
		assertEquals("Segoe UI's own line", WAS_MYRIAD_PRO_11PT, pitch(selector, "Segoe UI", arimo, 11), TOLERANCE);
		assertEquals("the single-argument form asks the mapper for the face",
				selector.lineMetricsFamily("Myriad Pro", arimo), selector.lineMetricsFamily("Myriad Pro"));

		selector.setTarget("windows");
		assertEquals(WAS_MYRIAD_PRO_11PT, pitch(selector, "Myriad Pro", arimo, 11), TOLERANCE);
		assertEquals(WAS_NOTO_SANS_15PT, pitch(selector, "Noto Sans", arimo, 15), TOLERANCE);

		// Times New Roman's line in the table, which "Times" takes under the Mac target
		assertEquals(WORD_MAC_TIMES_10PT, WordLineMetrics.get("Times New Roman", arimo).lineHeightFactor() * 10, TOLERANCE);
		selector.setTarget("mac");
		assertEquals(WORD_MAC_TIMES_10PT, pitch(selector, "Times", arimo, 10), TOLERANCE);
	}

	private static double pitch(RunFontSelector selector, String documentFont, PhysicalFont drawn, double sizePt) {
		return WordLineMetrics.get(selector.lineMetricsFamily(documentFont, drawn), drawn).lineHeightFactor() * sizePt;
	}
}
