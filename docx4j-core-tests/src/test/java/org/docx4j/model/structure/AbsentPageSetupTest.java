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
package org.docx4j.model.structure;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Properties;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.wml.SectPr;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * CR-089 round 5, class J3, and Jason's rulings of 2026-11-30 ("No w:pgSz at all: draw a Letter page, like Word"; "No
 * w:pgMar: 1440 twips, like Word"): a section with no w:pgSz is a portrait Letter page, 12240 by 15840 twips (round
 * cr089-p7, j07), and one with no w:pgMar has margins of 1440 twips (round cr089-p5, m04), as Word draws them and its
 * save writes them, whatever the docx4j.PageSize, docx4j.PageOrientationLandscape and docx4j.PageMargins properties
 * say.  Those set a new page only, and the page of a body with no w:sectPr at all, which Word takes from the
 * machine's defaults (round cr089-p7c, j09: A4 on the VM); an empty w:sectPr is Letter and 1440 (j10).  Run here with
 * the properties at A4, landscape and NARROW, which the old reading followed.
 */
public class AbsentPageSetupTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static final String[] KEYS = {"docx4j.PageSize", "docx4j.PageOrientationLandscape", "docx4j.PageMargins"};

	private final String[] was = new String[KEYS.length];

	@Before
	public void a4LandscapeNarrow() {
		Properties p = Docx4jProperties.getProperties();
		for (int i = 0; i < KEYS.length; i++) {
			was[i] = p.getProperty(KEYS[i]);
		}
		Docx4jProperties.setProperty("docx4j.PageSize", "A4");
		Docx4jProperties.setProperty("docx4j.PageOrientationLandscape", "true");
		Docx4jProperties.setProperty("docx4j.PageMargins", "NARROW");
	}

	@After
	public void restore() {
		Properties p = Docx4jProperties.getProperties();
		for (int i = 0; i < KEYS.length; i++) {
			if (was[i] == null) {
				p.remove(KEYS[i]);
			} else {
				p.setProperty(KEYS[i], was[i]);
			}
		}
	}

	private static PageDimensions read(String sectPrContent) throws Exception {
		return new PageDimensions((SectPr) XmlUtils.unmarshalString("<w:sectPr " + W + ">" + sectPrContent + "</w:sectPr>"));
	}

	private static void assertLetter(PageDimensions pd) {
		assertEquals(12240, pd.getPgSz().getW().intValue());
		assertEquals(15840, pd.getPgSz().getH().intValue());
		assertNull("portrait", pd.getPgSz().getOrient());
	}

	@Test
	public void noPgSzIsLetterWhateverTheProperties() throws Exception {
		SectPr sectPr = (SectPr) XmlUtils.unmarshalString("<w:sectPr " + W + "><w:pgMar w:top=\"1134\" w:right=\"1134\""
				+ " w:bottom=\"1134\" w:left=\"1134\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr>");
		PageDimensions pd = new PageDimensions(sectPr);
		assertLetter(pd);
		assertEquals("the margins its own", 12240 - 2 * 1134, pd.getWritableWidthTwips());
		assertNull("the w:sectPr as it was", sectPr.getPgSz());
	}

	private static void assertMargins1440(PageDimensions pd) {
		assertEquals(1440, pd.getPgMar().getTop().intValue());
		assertEquals(1440, pd.getPgMar().getBottom().intValue());
		assertEquals(1440, pd.getPgMar().getLeft().intValue());
		assertEquals(1440, pd.getPgMar().getRight().intValue());
		assertEquals(720, pd.getHeaderMargin());
		assertEquals(720, pd.getFooterMargin());
	}

	@Test
	public void noPgMarIs1440WhateverTheProperty() throws Exception {
		SectPr sectPr = (SectPr) XmlUtils.unmarshalString("<w:sectPr " + W + "><w:pgSz w:w=\"11906\" w:h=\"16838\"/></w:sectPr>");
		PageDimensions pd = new PageDimensions(sectPr);
		assertMargins1440(pd);
		assertEquals(11906 - 2 * 1440, pd.getWritableWidthTwips());
		assertNull("the w:sectPr as it was", sectPr.getPgMar());
	}

	@Test
	public void noSectPrTakesTheProperties() {
		assertTheProperties(new PageDimensions((SectPr) null));
	}

	@Test
	public void anEmptySectPrIsLetterToo() throws Exception {
		PageDimensions pd = read("");
		assertLetter(pd);
		assertMargins1440(pd);
	}

	@Test
	public void anAbsentDimensionIsLettersEachOnItsOwn() throws Exception {
		PageDimensions pd = read("<w:pgSz w:h=\"16838\"/>");
		assertEquals(12240, pd.getPgSz().getW().intValue());
		assertEquals(16838, pd.getPgSz().getH().intValue());
	}

	@Test
	public void aNewPageStillTakesTheProperties() {
		assertTheProperties(new PageDimensions());
	}

	private static void assertTheProperties(PageDimensions pd) {
		assertEquals("docx4j's A4, landscape", 16839, pd.getPgSz().getW().intValue());
		assertEquals(11907, pd.getPgSz().getH().intValue());
		assertEquals("NARROW", 720, pd.getPgMar().getLeft().intValue());
	}
}
