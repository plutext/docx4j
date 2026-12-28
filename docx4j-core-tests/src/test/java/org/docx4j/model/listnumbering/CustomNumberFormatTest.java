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
package org.docx4j.model.listnumbering;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.docx4j.XmlUtils;
import org.docx4j.anon.Anonymize;
import org.docx4j.jaxb.Context;
import org.docx4j.jaxb.McLoadMode;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.ResourceUtils;
import org.docx4j.wml.Lvl;
import org.docx4j.wml.NumFmt;
import org.docx4j.wml.NumberFormat;
import org.docx4j.wml.Numbering;
import org.docx4j.wml.P;
import org.junit.Test;

/**
 * w:numFmt w:val="custom" with its w:format, and the mc:AlternateContent Word writes around it in a w:lvl
 * (CR-088 part 3).  Until 17.3.10 load kept its Fallback, plain decimal, and a bare custom lost its w:val too.
 * The labels are Word's, from its PDFs of these documents (rounds cr088-w1 to w4).
 */
public class CustomNumberFormatTest {

	private static WordprocessingMLPackage load(String name, McLoadMode mode) throws Exception {
		return WordprocessingMLPackage.load(ResourceUtils.getResource("customNumFmt/" + name), mode);
	}

	private static byte[] save(WordprocessingMLPackage pkg) throws Exception {
		assertNotNull(numbering(pkg));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		pkg.save(out);
		return out.toByteArray();
	}

	private static String numberingXml(byte[] docx) throws Exception {
		try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(docx))) {
			for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
				if (e.getName().equals("word/numbering.xml")) return new String(z.readAllBytes(), "UTF-8");
			}
		}
		throw new AssertionError("no numbering part");
	}

	private static Numbering numbering(WordprocessingMLPackage pkg) throws Exception {
		return pkg.getMainDocumentPart().getNumberingDefinitionsPart().getContents();
	}

	private static Lvl level(WordprocessingMLPackage pkg, int n) throws Exception {
		return numbering(pkg).getAbstractNum().get(n).getLvl().get(0);
	}

	/** the numbered paragraphs' labels */
	private static List<String> labels(WordprocessingMLPackage pkg) throws Exception {
		List<String> labels = new ArrayList<String>();
		for (Object o : pkg.getMainDocumentPart().getContents().getBody().getContent()) {
			Object p = XmlUtils.unwrap(o);
			if (p instanceof P && ((P) p).getPPr() != null && ((P) p).getPPr().getNumPr() != null) {
				Emulator.ResultTriple triple = Emulator.getNumber(pkg, ((P) p).getPPr());
				labels.add(triple.getNumString());
			}
		}
		return labels;
	}

	private static final List<String> W14_LABELS = Arrays.asList(
			"001.", "002.", "003.", "009.", "010.", "011.", "099.", "100.", "101.", "999.", "1000.", "1001.",
			"001.", "002.", "003.", "01.", "02.", "03.", "99.", "100.", "101.",
			"0001.", "0002.", "0003.", "0999.", "1000.", "1001.",
			"00001.", "00002.", "00003.", "09999.", "10000.", "10001.");

	@Test
	public void wordsFormIsKeptAndNumberedInBothLoadModes() throws Exception {
		for (McLoadMode mode : McLoadMode.values()) {
			WordprocessingMLPackage pkg = load("custom-w14.docx", mode);
			for (int pass = 0; pass < 2; pass++) { // as read, then as saved
				Lvl lvl = level(pkg, 0);
				assertNull(mode.toString(), lvl.getNumFmt());
				assertEquals(1, lvl.getAlternateContent().getChoice().size());
				NumFmt custom = (NumFmt) lvl.getAlternateContent().getChoice().get(0).getAny().get(0);
				assertEquals(NumberFormat.CUSTOM, custom.getVal());
				assertEquals("001, 002, 003, ...", custom.getFormat());
				assertEquals(NumberFormat.DECIMAL, ((NumFmt) lvl.getAlternateContent().getFallback().getAny().get(0)).getVal());
				assertEquals(mode.toString(), W14_LABELS, labels(pkg));

				byte[] saved = save(pkg);
				String xml = numberingXml(saved);
				assertTrue("w14 is declared for Requires", xml.contains("xmlns:w14="));
				assertEquals("in its place in the level, all 11", 12, xml.replaceAll(">\\s+<", "><")
						.split("<w:start [^>]*/><mc:AlternateContent>.*?</mc:AlternateContent><w:lvlText", -1).length);
				pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(saved), mode);
			}
		}
	}

	@Test
	public void bareCustomIsKeptAndNumbered() throws Exception {
		WordprocessingMLPackage pkg = load("custom-bare.docx", McLoadMode.WORD);
		assertEquals(NumberFormat.CUSTOM, level(pkg, 0).getNumFmt().getVal());
		assertEquals(Arrays.asList("001.", "002.", "003.", "099.", "100.", "101."), labels(pkg));
		String xml = numberingXml(save(pkg));
		assertTrue(xml, xml.contains("w:val=\"custom\""));
		assertTrue(xml, xml.contains("w:format=\"001, 002, 003, ...\""));
	}

	/** Word draws a format it doesn't know in decimal, not as the Fallback (upperRoman in this document) */
	@Test
	public void anUnknownFormatIsDecimal() throws Exception {
		List<String> labels = labels(load("custom-unknown-w14.docx", McLoadMode.WORD));
		assertEquals(30, labels.size());
		for (int list = 0; list < 10; list++) {
			// the fourth is the CJK one, which Word knows
			assertEquals("list " + list, list == 3 ? Arrays.asList("一.", "二.", "三.") : Arrays.asList("1.", "2.", "3."), labels.subList(3 * list, 3 * list + 3));
		}
	}

	@Test
	public void noFormatBahtAndDollarTextAreDecimal() {
		assertEquals("21", NumberFormatter.getCurrentValueFormatted(NumberFormat.CUSTOM, null, 21, null));
		assertEquals("21", NumberFormatter.getCurrentValueFormatted(NumberFormat.BAHT_TEXT, 21));
		assertEquals("21", NumberFormatter.getCurrentValueFormatted(NumberFormat.DOLLAR_TEXT, 21));
	}

	private static void check(String format, Object... numbersAndLabels) {
		LabelFormatter f = CustomNumberFormats.get(format);
		assertNotNull(format, f);
		for (int i = 0; i < numbersAndLabels.length; i += 2) {
			assertEquals(format + " " + numbersAndLabels[i], numbersAndLabels[i + 1], f.format((Integer) numbersAndLabels[i]));
		}
	}

	@Test
	public void greekNumerals() {
		check("α, β, γ, ...", 1, "α", 5, "ε", 6, "στ", 7, "ζ", 10, "ι", 16, "ιστ", 19, "ιθ", 20, "κ", 70, "ο", 80, "π", 90, "ϟ",
				98, "ϟη", 100, "ρ", 101, "ρα", 200, "σ", 300, "τ", 500, "φ", 800, "ω", 900, "ϡ", 999, "ϡϟθ",
				1000, ",α", 1001, ",αα", 2000, ",β", 9999, ",θϡϟθ", 10000, "α", 19998, ",θϡϟθ", 20000, "β", 32766, ",βψξθ");
		check("Α, Β, Γ, ...", 1, "Α", 6, "ΣΤ", 90, "Ϟ", 900, "Ϡ", 1001, ",ΑΑ", 32764, ",ΒΨΞΖ");
	}

	@Test
	public void turkishAndBulgarianAlphabets() {
		check("a, ç, ĝ, ...", 1, "a", 4, "ç", 9, "ğ", 11, "ı", 12, "i", 29, "z", 30, "aa", 58, "zz", 98, "ıııı", 1000, "kkkkk");
		check("A, Ç, Ĝ, ...", 4, "Ç", 11, "I", 12, "İ", 1000, "KKKKK");
		check("а, й, к, ...", 1, "а", 10, "й", 11, "к", 27, "ъ", 28, "ю", 29, "я", 30, "аа", 1000, "ннннн");
		String last = CustomNumberFormats.get("а, й, к, ...").format(870);
		assertEquals(30, last.length());
		check("а, й, к, ...", 871, "а");
		check("001, 002, 003, ...", 0, "000");
	}

	@Test
	public void japaneseCounting() {
		check("一, 二, 三, ...", 1, "一", 10, "十", 11, "十一", 20, "二十", 99, "九十九", 100, "百", 101, "百一", 110, "百十",
				200, "二百", 999, "九百九十九", 1000, "千", 1111, "千百十一", 2000, "二千", 9999, "九千九百九十九", 10000, "一万",
				10010, "一万十", 11000, "一万一千", 11111, "一万一千百十一", 20001, "二万一", 32766, "三万二千七百六十六");
	}

	/** An instance's overriding w:lvl may have either form */
	@Test
	public void anOverridingLevel() throws Exception {
		WordprocessingMLPackage pkg = load("custom-w14.docx", McLoadMode.WORD);
		Numbering.Num num = numbering(pkg).getNum().get(0);
		Numbering.Num.LvlOverride override = Context.getWmlObjectFactory().createNumberingNumLvlOverride();
		override.setIlvl(BigInteger.ZERO);
		Lvl lvl = XmlUtils.deepCopy(level(pkg, 7)); // four digits
		lvl.setIlvl(BigInteger.ZERO);
		override.setLvl(lvl);
		num.getLvlOverride().add(override);
		String xml = numberingXml(save(pkg));
		pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(save(pkg)));
		assertTrue(xml.contains("0001, 0002, 0003, ..."));
		assertEquals("0001.", labels(pkg).get(0));
	}

	/** A w:format is any string: one Word doesn't know doesn't leave the anonymiser */
	@Test
	public void theAnonymiserDropsAnUnknownFormat() throws Exception {
		WordprocessingMLPackage pkg = load("custom-w14.docx", McLoadMode.PRESERVE);
		((NumFmt) level(pkg, 0).getAlternateContent().getChoice().get(0).getAny().get(0)).setFormat("Jane Citizen");
		new Anonymize(pkg).go();
		String xml = numberingXml(save(pkg));
		assertFalse(xml.contains("Citizen"));
		assertTrue("one Word knows stays", xml.contains("0001, 0002, 0003, ..."));
	}
}
