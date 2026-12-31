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

import org.docx4j.XmlUtils;
import org.docx4j.model.text.TextOptions;
import org.docx4j.model.text.Texts;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart;
import org.docx4j.wml.Numbering;
import org.junit.Test;

/**
 * A level with no {@code w:start} counts from 0, and a 0 in letters or roman has no numeral: every
 * expected label is Word 365's (round cr033-l, 2026-12-31; the other formats and w:isLgl, rounds wd116 and cr043-tw1).
 */
public class LevelWithoutStartTest {

	private static final String W = " xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'";

	/** @param start the level's w:start, or null for none */
	private static String lvl(int ilvl, String numFmt, String text, Integer start) {
		return "<w:lvl w:ilvl='" + ilvl + "'>" + (start == null ? "" : "<w:start w:val='" + start + "'/>")
				+ "<w:numFmt w:val='" + numFmt + "'/><w:lvlText w:val='" + text + "'/></w:lvl>";
	}

	/** The labels of paragraphs at the given levels of a list of these levels, by w:num 1. */
	private static String labels(String levels, String overrides, int... ilvls) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		NumberingDefinitionsPart ndp = new NumberingDefinitionsPart();
		ndp.setJaxbElement((Numbering) XmlUtils.unmarshalString("<w:numbering" + W + "><w:abstractNum w:abstractNumId='0'>"
				+ "<w:multiLevelType w:val='multilevel'/>" + levels + "</w:abstractNum>"
				+ "<w:num w:numId='1'><w:abstractNumId w:val='0'/>" + overrides + "</w:num></w:numbering>"));
		pkg.getMainDocumentPart().addTargetPart(ndp);
		StringBuilder labels = new StringBuilder();
		for (int ilvl : ilvls) {
			pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString("<w:p" + W + "><w:pPr><w:numPr><w:ilvl w:val='"
					+ ilvl + "'/><w:numId w:val='1'/></w:numPr></w:pPr><w:r><w:t>x</w:t></w:r></w:p>"));
			labels.append(labels.length() == 0 ? "" : " ")
					.append(Emulator.getNumber(pkg, null, "1", Integer.toString(ilvl)).getNumString());
		}
		// the text model counts for itself: it must agree
		String text = Texts.plainText(pkg, new TextOptions()).trim().replaceAll("\tx\n?", " ").trim();
		assertEquals("Emulator and text", labels.toString(), text);
		return labels.toString();
	}

	private static String two(Integer start0, Integer start1) {
		return lvl(0, "decimal", "%1.", start0) + lvl(1, "decimal", "%1.%2.", start1);
	}

	@Test
	public void decimal() throws Exception {
		assertEquals("0. 1.", labels(lvl(0, "decimal", "%1.", null), "", 0, 0));
		assertEquals("0. 1.", labels(lvl(0, "decimal", "%1.", 0), "", 0, 0));
		assertEquals("1. 2.", labels(lvl(0, "decimal", "%1.", 1), "", 0, 0));
	}

	@Test
	public void lettersAndRomanHaveNoZero() throws Exception {
		for (Integer start : new Integer[] { null, 0 }) {
			assertEquals(". A.", labels(lvl(0, "upperLetter", "%1.", start), "", 0, 0));
			assertEquals(". a.", labels(lvl(0, "lowerLetter", "%1.", start), "", 0, 0));
			assertEquals(". I.", labels(lvl(0, "upperRoman", "%1.", start), "", 0, 0));
			assertEquals(". i.", labels(lvl(0, "lowerRoman", "%1.", start), "", 0, 0));
		}
	}

	@Test
	public void otherAlphabetsHaveNoZero() throws Exception {
		assertEquals(". \u0430. \u0431.", labels(lvl(0, "russianLower", "%1.", 0), "", 0, 0, 0));
		assertEquals(". \u0410. \u0411.", labels(lvl(0, "russianUpper", "%1.", 0), "", 0, 0, 0));
		assertEquals(". \u05d0. \u05d1.", labels(lvl(0, "hebrew1", "%1.", 0), "", 0, 0, 0));
		assertEquals(". \u0e01. \u0e02.", labels(lvl(0, "thaiLetters", "%1.", 0), "", 0, 0, 0));
		assertEquals(". *. \u2020.", labels(lvl(0, "chicago", "%1.", 0), "", 0, 0, 0));
		// Word's 1 differs in these (no formatter, or a joiner beside the letter); its 0 doesn't
		for (String fmt : new String[] { "arabicAlpha", "arabicAbjad", "hebrew2", "hindiVowels", "hindiConsonants" }) {
			assertEquals(fmt, ".", labels(lvl(0, fmt, "%1.", 0), "", 0));
		}
		assertEquals("a deeper level's label", ". .1. \u0410. \u0410.1.",
				labels(lvl(0, "russianUpper", "%1.", 0) + lvl(1, "decimal", "%1.%2.", 1), "", 0, 1, 0, 1));
	}

	@Test
	public void customAlphabetsHaveNoZero() throws Exception {
		assertEquals(". \u0430. \u0431.", labels(custom("\u0430, \u0439, \u043a, ..."), "", 0, 0, 0));
		assertEquals(". a. b.", labels(custom("a, \u00e7, \u011d, ..."), "", 0, 0, 0));
	}

	private static String custom(String format) {
		return lvl(0, "custom", "%1.", 0).replace("w:val='custom'", "w:val='custom' w:format='" + format + "'");
	}

	@Test
	public void eastAsianZeros() throws Exception {
		assertEquals("\u25cb. \u4e00.", labels(lvl(0, "chineseCounting", "%1.", 0), "", 0, 0));
		assertEquals("\u3007. \u4e00.", labels(lvl(0, "chineseCountingThousand", "%1.", 0), "", 0, 0));
		assertEquals("\u3007. \u4e00.", labels(lvl(0, "japaneseCounting", "%1.", 0), "", 0, 0));
	}

	private static String legal(String numFmt0, String numFmt1, int start) {
		return lvl(0, numFmt0, "%1.", start) + lvl(1, numFmt1, "%1.%2.", start).replace("<w:lvlText", "<w:isLgl/><w:lvlText");
	}

	@Test
	public void legalNumbering() throws Exception {
		// its own capital letter is decimal too, a 0 included
		assertEquals(". 0.0. 0.1. A. 1.0.", labels(legal("upperLetter", "upperLetter", 0), "", 0, 1, 1, 0, 1));
		assertEquals("A. 1.1. 1.2.", labels(legal("upperLetter", "upperLetter", 1), "", 0, 1, 1));
		assertEquals("without it", "A. A.A. A.B.", labels(legal("upperLetter", "upperLetter", 1).replace("<w:isLgl/>", ""), "", 0, 1, 1));
		for (String fmt : new String[] { "lowerLetter", "upperRoman", "lowerRoman", "ordinal", "cardinalText", "ordinalText", "numberInDash",
				"russianUpper", "chicago", "decimalEnclosedCircle", "chineseCounting" }) {
			assertEquals(fmt, "I. 1.1. 1.2.", labels(legal("upperRoman", fmt, 1), "", 0, 1, 1));
		}
		// decimalZero stays, its own (the built-in Article / Section list) or inherited
		assertEquals("I. 1.01. 1.02.", labels(legal("upperRoman", "decimalZero", 1), "", 0, 1, 1));
		assertEquals("01. 01.1. 01.2.", labels(legal("decimalZero", "decimal", 1), "", 0, 1, 1));
		assertEquals("one level", "1. 2.", labels(legal("lowerRoman", "decimal", 1).replaceFirst("<w:lvlText", "<w:isLgl/><w:lvlText"), "", 0, 0));
	}

	@Test
	public void aSecondLevelAndItsRestart() throws Exception {
		assertEquals("1. 1.0. 1.1. 2. 2.0.", labels(two(1, null), "", 0, 1, 1, 0, 1));
		assertEquals("0. 0.0. 0.1. 1. 1.0.", labels(two(null, null), "", 0, 1, 1, 0, 1));
		assertEquals("no item of the first level before", "0.0. 0.1. 1. 1.0.", labels(two(null, null), "", 1, 1, 0, 1));
	}

	@Test
	public void overrides() throws Exception {
		String without = lvl(0, "decimal", "%1)", null);
		assertEquals("the abstract level's start is kept", "5) 6)", labels(lvl(0, "decimal", "%1.", 5),
				"<w:lvlOverride w:ilvl='0'>" + without + "</w:lvlOverride>", 0, 0));
		assertEquals("9) 10)", labels(lvl(0, "decimal", "%1.", 5),
				"<w:lvlOverride w:ilvl='0'><w:startOverride w:val='9'/>" + without + "</w:lvlOverride>", 0, 0));
		assertEquals("5. 6.", labels(lvl(0, "decimal", "%1.", null),
				"<w:lvlOverride w:ilvl='0'><w:startOverride w:val='5'/></w:lvlOverride>", 0, 0));
	}
}
