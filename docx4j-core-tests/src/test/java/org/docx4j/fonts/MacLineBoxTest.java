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
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * Word for Mac's single line: the hhea box (ascender - descender + lineGap) of the file it draws, with four
 * exceptions, where Word for Windows takes the usWin box.  Word for Mac 16.115.3 on macOS 26.4.1, round fonts3
 * ({@code docx4j-layout-fidelity/tools/word_font_probes.py}, probes lm: four lines at 24pt per face, the pitch per
 * em read from Word's PDF).
 *
 * <p>The faces are Apple's and Microsoft's, which no test machine but a Mac has, so nothing here draws them: the
 * rule is tested on the tables' numbers ({@code word-line-metrics.properties}, and
 * {@code word-for-mac-line-metrics.properties}, which holds the hhea tables read on that Mac), and the reading
 * of a file on a synthetic one built here from those numbers.</p>
 *
 * @since 17.3.9
 */
public class MacLineBoxTest {

	/** Word for Mac's line per em (the regular face), and what docx4j's Windows rule made of the same family. */
	private static final Object[][] WORD_FOR_MAC = {
		// family, Word for Mac, the usWin box (docx4j until 17.3.9, where it drew the face)
		{ "Palatino", 1.1008, 1.6562 },
		{ "Book Antiqua", 1.2058, 1.2427 },
		{ "Baskerville", 1.1458, 1.3052 },
		{ "Geneva", 1.3333, 1.1743 },
		{ "Monaco", 1.3333, 1.6436 },
		{ "Helvetica Neue", 1.1933, 1.1650 },
		{ "Gill Sans", 1.1483, 1.1484 },
		{ "Futura", 1.3283, 1.2983 },
		{ "Menlo", 1.1658, 1.1641 },
		{ "Avenir", 1.3658, 1.3250 },
		{ "Hoefler Text", 1.0008, 1.2500 },
		{ "Palatino Linotype", 1.3483, 1.3491 },
		// Office's own: these must not move
		{ "Arial", 1.1483, 1.1499 },
		{ "Calibri", 1.2208, 1.2207 },
		{ "Aptos", 1.2183, 1.2207 },
		{ "Cambria", 1.1733, 1.1724 },
		{ "Georgia", 1.1358, 1.1362 },
		{ "Verdana", 1.2158, 1.2153 },
		{ "Courier New", 1.1308, 1.1328 },
		{ "Garamond", 1.1233, 1.1250 },
		{ "Century Gothic", 1.2258, 1.2261 },
		{ "Arial Narrow", 1.1483, 1.1475 },
		// the exceptions: macOS's Times New Roman (hhea gap 87), not Word's copy (gap 0: 1.1074); "Times" and
		// "Courier" drawn in Times New Roman and Courier New; a number of its own; 1.3 x the box
		{ "Times New Roman", 1.1508, 1.1499 },
		{ "Times", 1.1508, 1.1499 },
		{ "Courier", 1.1308, 1.1328 },
		{ "Baskerville Old Face", 1.1533, 1.1406 },
		{ "Microsoft JhengHei", 1.7283, 1.7291 },
	};

	/** Word for Mac's Helvetica: 1.2008 where the run names it (lm01.03); 20.16pt at 19.92pt, its hhea 1.0000,
	 *  where an absent font's w:altName names it (fn04).  docx4j's Windows table makes Helvetica Arial: 1.1499. */
	private static final double WORD_MAC_HELVETICA_NAMED = 1.2008, WORD_MAC_HELVETICA_BY_ALT_NAME = 20.16 / 19.92,
			WINDOWS_HELVETICA = 1.1499;

	/** A pitch in Word's PDF is read to a 600 dpi dot over four lines of 24pt: 0.0013 em; and Word's own
	 *  rounding of the line adds as much. */
	private static final double TOLERANCE = 0.003;

	private static double mac(String family) {
		return WordLineMetrics.get(WordLineMetrics.forMac(family), null).lineHeightFactor();
	}

	@Test
	public void theLineIsTheHheaBox() {
		for (Object[] row : WORD_FOR_MAC) {
			String family = (String) row[0];
			assertTrue(family, WordLineMetrics.macKnows(family));
			assertEquals(family, (Double) row[1], mac(family), TOLERANCE);
			assertEquals(family + " named by the run", (Double) row[1],
					WordLineMetrics.get(WordLineMetrics.forMacNamed(family), null).lineHeightFactor(), TOLERANCE);
		}
	}

	@Test
	public void officesFacesDoNotMove() {
		for (String family : new String[] { "Arial", "Calibri", "Aptos", "Cambria", "Times New Roman", "Georgia",
				"Verdana", "Tahoma", "Courier New", "Trebuchet MS", "Garamond", "Impact", "Century Gothic",
				"Palatino Linotype", "Microsoft JhengHei", "Aptos Display", "Calibri Light" }) {
			assertEquals(family, WordLineMetrics.get(family, null).lineHeightFactor(), mac(family), 0.0001);
		}
		// the baseline too: ascent plus leading above it
		WordLineMetrics.Metrics windows = WordLineMetrics.get("Arial", null), mac = WordLineMetrics.get(WordLineMetrics.forMac("Arial"), null);
		assertEquals(windows.winAscent + windows.externalLeading, mac.winAscent + mac.externalLeading, 0.0001);
		// where the usWin box is the taller the two targets part: half a line of Palatino
		assertEquals(1.2427, WordLineMetrics.get("Book Antiqua", null).lineHeightFactor(), 0.0001);
		assertEquals(1.2056, mac("Book Antiqua"), 0.0001);
	}

	@Test
	public void helveticaIsOnePointTwoWhereTheRunNamesIt() {
		assertEquals(WORD_MAC_HELVETICA_NAMED, WordLineMetrics.get(WordLineMetrics.forMacNamed("Helvetica"), null).lineHeightFactor(), TOLERANCE);
		assertEquals(WORD_MAC_HELVETICA_BY_ALT_NAME, mac("Helvetica"), 0.013); // two lines at 20pt: a dot is 0.012 em
		assertEquals(WINDOWS_HELVETICA, WordLineMetrics.get("Helvetica", null).lineHeightFactor(), 0.0001);
		// 9pt Helvetica: 10.8 a line under the Mac target, 10.35 (Arial's) under the Windows one
		assertEquals(10.8, WordLineMetrics.singleLineHeightPt(WordLineMetrics.forMacNamed("Helvetica"), null, 9), 0.01);
		assertEquals(10.35, WordLineMetrics.singleLineHeightPt("Helvetica", null, 9), 0.01);
	}

	@Test
	public void unmeasuredFamiliesStayAsTheWindowsTargetHasThem() {
		// an hhea box of exactly the em beside a usWin box which is not (Helvetica's and Baskerville Old Face's
		// shape, which Word for Mac did not take as it is): left alone until measured
		for (String family : new String[] { "Britannic Bold", "Mistral", "Stencil", "Wide Latin" }) {
			assertEquals(family, WordLineMetrics.get(family, null).lineHeightFactor(), mac(family), 0.0001);
		}
		// East Asian families (1.3 x the usWin box) and USE_TYPO_METRICS ones (the typo box)
		for (String family : new String[] { "MS Gothic", "SimSun", "Yu Gothic", "Bierstadt", "Georgia Pro" }) {
			if (!WordLineMetrics.hasTableEntry(family)) continue;
			assertEquals(family, WordLineMetrics.get(family, null).lineHeightFactor(), mac(family), 0.0001);
		}
	}

	@Test
	public void theNames() {
		assertTrue(WordLineMetrics.isForMac(WordLineMetrics.forMac("Palatino")));
		assertTrue(WordLineMetrics.isForMac(WordLineMetrics.forMacNamed("Palatino")));
		assertTrue(WordLineMetrics.isForMac(WordLineMetrics.forMac(null)));
		assertFalse(WordLineMetrics.isForMac("Palatino"));
		assertFalse(WordLineMetrics.isForMac(null));
		assertEquals("no double mark", WordLineMetrics.forMac("Arial"), WordLineMetrics.forMac(WordLineMetrics.forMac("Arial")));
		assertTrue("the hint is written for every Mac name", WordLineMetrics.hasTableEntry(WordLineMetrics.forMac("No Such Font")));
		assertFalse(WordLineMetrics.macKnows("No Such Font"));
		assertFalse("Word for Mac lacks it", WordLineMetrics.macKnows("Segoe UI"));
		assertFalse(WordLineMetrics.macKnows(null));
		// Palatino is not a family of the Windows table, so the Windows target has no line for the name
		assertFalse(WordLineMetrics.hasTableEntry("Palatino"));
	}

	/** The rule's choice of family, by RunFontSelector: a macOS family keeps its line whatever draws it. */
	@Test
	public void whichFamilysLine() {
		final boolean MAC = true;
		// Palatino drawn in Palatino, or in a stand-in on a machine without it
		assertEquals(WordLineMetrics.forMacNamed("Palatino"), RunFontSelector.lineMetricsFamily("Palatino", "Palatino", "Palatino", MAC));
		assertEquals(WordLineMetrics.forMacNamed("Palatino"), RunFontSelector.lineMetricsFamily("Palatino", "P052", "P052 Roman", MAC));
		// Geneva and Helvetica, which the benched renderer cannot draw yet: their own line all the same
		assertEquals(WordLineMetrics.forMacNamed("Geneva"), RunFontSelector.lineMetricsFamily("Geneva", "Arial", "Arial", MAC));
		assertEquals(WordLineMetrics.forMacNamed("Helvetica"), RunFontSelector.lineMetricsFamily("Helvetica", "Arimo", "Arimo Regular", MAC));
		// an absent font whose altName is Helvetica: Helvetica's hhea line, not the named one
		assertEquals(WordLineMetrics.forMac("Helvetica"), RunFontSelector.lineMetricsFamily("Helvetica", false, "Helvetica", "Helvetica", MAC));
		// an absent font drawn in a macOS face: that face's
		assertEquals(WordLineMetrics.forMac("Palatino"), RunFontSelector.lineMetricsFamily("No Such Font", "Palatino", "Palatino", MAC));
		// the Windows target: the names alone, as ever
		assertEquals("Palatino", RunFontSelector.lineMetricsFamily("Palatino", "P052", "P052 Roman", false));
	}

	/** Through a selector, as the FO writer asks: the line of 24pt Palatino and of 11pt Book Antiqua. */
	@Test
	public void throughTheSelector() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		new IdentityPlusMapper(); // discovery
		PhysicalFont standIn = PhysicalFonts.get(FontsTestSupport.SERIF);
		org.junit.Assume.assumeTrue("Liberation Serif not on the classpath", standIn != null);
		pkg.getFontMapper().put("Palatino", standIn);
		pkg.getFontMapper().put("Book Antiqua", standIn);
		RunFontSelector selector = FontsTestSupport.xslFoSelector(pkg);
		selector.setTarget("mac");
		String palatino = selector.lineMetricsFamily("Palatino", standIn);
		assertEquals(26.40, WordLineMetrics.singleLineHeightPt(palatino, standIn, 24), 0.03);   // Word for Mac: 26.40
		assertEquals(13.26, WordLineMetrics.singleLineHeightPt(selector.lineMetricsFamily("Book Antiqua", standIn), standIn, 11), 0.03);
		selector.setTarget("windows");
		assertEquals(13.67, WordLineMetrics.singleLineHeightPt(selector.lineMetricsFamily("Book Antiqua", standIn), standIn, 11), 0.03);
	}

	/**
	 * A list written as the name ("Helvetica, Arial, sans-serif", the CSS value an HTML converter copies) whose
	 * fontTable entry has w:altName Helvetica is on Helvetica's line through the alternate, 1.0 em, not the
	 * 1.2 em of Helvetica named by the run.  Word for Mac 16.115, bench convert_1000 5396ca3671 (also 181e161e94,
	 * 82928b2e05): 22.56pt a line at 11pt, 1.15 x, after 10pt; docx4j at 38b9ee6f3 had 25.20.  The same list
	 * with no fontTable entry keeps the named line, as Roboto's does (1cd4f9ee6c).
	 */
	@Test
	public void aListWithAnAltNameTakesTheAlternatesLine() throws Exception {
		String list = "Helvetica, Arial, sans-serif";
		new IdentityPlusMapper(); // discovery
		PhysicalFont standIn = PhysicalFonts.get(FontsTestSupport.SANS);
		org.junit.Assume.assumeTrue("Liberation Sans not on the classpath", standIn != null);
		for (boolean altName : new boolean[] { true, false }) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			if (altName) {
				org.docx4j.openpackaging.parts.WordprocessingML.FontTablePart ftp
						= new org.docx4j.openpackaging.parts.WordprocessingML.FontTablePart();
				ftp.setJaxbElement((org.docx4j.wml.Fonts) org.docx4j.XmlUtils.unmarshalString(
						"<w:fonts xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
						+ "<w:font w:name=\"" + list + "\"><w:altName w:val=\"Helvetica\"/></w:font></w:fonts>"));
				pkg.getMainDocumentPart().addTargetPart(ftp);
			}
			pkg.getFontMapper().put(list, standIn);
			pkg.getFontMapper().registerLineMetricsAlias(list, "Helvetica");
			RunFontSelector selector = FontsTestSupport.xslFoSelector(pkg);
			selector.setTarget("mac");
			double perEm = WordLineMetrics.singleLineHeightPt(selector.lineMetricsFamily(list, standIn), standIn, 100) / 100;
			assertEquals(altName ? "through w:altName" : "named", altName ? WORD_MAC_HELVETICA_BY_ALT_NAME : WORD_MAC_HELVETICA_NAMED,
					perEm, altName ? 0.015 : TOLERANCE);
		}
	}

	/**
	 * The file drawn, for a face no table knows: its hhea box under the Mac target, its usWin box under the
	 * Windows one.  A synthetic font file of three tables, with Palatino's numbers (macOS's Palatino.ttc: hhea
	 * 1685, -568, 0; usWin 2403, 989; unitsPerEm 2048), read as a face of another name.
	 */
	@Test
	public void theFileDrawn() throws Exception {
		WordLineMetrics.Metrics m = WordLineMetrics.readMetrics(new ByteArrayInputStream(font(2048, 1685, -568, 0, 2403, 989, 1685, -568, 0, 0)));
		assertNotNull(m);
		assertEquals("the Windows rule: usWin", 1.6562, m.lineHeightFactor(), 0.0001);
		assertEquals("Word for Mac: hhea", 1.1001, m.hheaAscent + m.hheaDescent + m.hheaLineGap, 0.0001);
		// Geneva's (hhea 2048, -512, gap 171): the gap counts
		WordLineMetrics.Metrics geneva = WordLineMetrics.readMetrics(new ByteArrayInputStream(font(2048, 2048, -512, 171, 1900, 505, 1638, -410, 171, 0)));
		assertEquals(1.3335, geneva.hheaAscent + geneva.hheaDescent + geneva.hheaLineGap, 0.0001);
	}

	/** A TrueType file of head, hhea and OS/2 alone, which is all WordLineMetrics reads. */
	private static byte[] font(int upem, int hheaAsc, int hheaDesc, int hheaGap, int winAsc, int winDesc,
			int typoAsc, int typoDesc, int typoGap, int fsSelection) throws Exception {
		byte[] head = new byte[54];
		head[18] = (byte) (upem >> 8); head[19] = (byte) upem;
		ByteArrayOutputStream hb = new ByteArrayOutputStream();
		DataOutputStream h = new DataOutputStream(hb);
		h.writeInt(0x00010000); h.writeShort(hheaAsc); h.writeShort(hheaDesc); h.writeShort(hheaGap);
		h.write(new byte[26]);
		byte[] hhea = hb.toByteArray();
		byte[] os2 = new byte[86];
		put(os2, 62, fsSelection); put(os2, 68, typoAsc); put(os2, 70, typoDesc); put(os2, 72, typoGap);
		put(os2, 74, winAsc); put(os2, 76, winDesc);
		String[] tags = { "OS/2", "head", "hhea" };
		byte[][] tables = { os2, head, hhea };
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		DataOutputStream d = new DataOutputStream(out);
		d.writeInt(0x00010000); d.writeShort(tables.length); d.writeShort(0); d.writeShort(0); d.writeShort(0);
		int offset = 12 + 16 * tables.length;
		for (int i = 0; i < tables.length; i++) {
			d.writeBytes(tags[i]); d.writeInt(0); d.writeInt(offset); d.writeInt(tables[i].length);
			offset += tables[i].length;
		}
		for (byte[] t : tables) d.write(t);
		return out.toByteArray();
	}

	private static void put(byte[] b, int at, int value) {
		b[at] = (byte) (value >> 8); b[at + 1] = (byte) value;
	}
}
