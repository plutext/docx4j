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
package org.docx4j.model.styles;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.model.PropertyResolver;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.wml.Numbering;
import org.docx4j.wml.Style;
import org.docx4j.wml.Styles;
import org.junit.Test;

/**
 * CR-103: docx4j's KnownStyles.xml, default styles.xml and KnownNumbering.xml are Word 365's own (Word's save of round
 * ks4), and activating a known style adds a copy, a list style with its list definition at the next free ids, as Word
 * adds it when such a style is first used.
 */
public class KnownStylesTest {

	/** The 13 list styles and the numIds KnownStyles.xml gives them: those of Word's save, which KnownNumbering.xml has */
	static final String[] LIST_STYLES = { "111111", "1ai", "ArticleSection", "ListBullet", "ListBullet2", "ListBullet3",
			"ListBullet4", "ListBullet5", "ListNumber", "ListNumber2", "ListNumber3", "ListNumber4", "ListNumber5" };

	private static BigInteger numId(Style s) {
		return s.getPPr() == null || s.getPPr().getNumPr() == null || s.getPPr().getNumPr().getNumId() == null ? null
				: s.getPPr().getNumPr().getNumId().getVal();
	}

	@Test
	public void wordsBuiltInsAndTheirLists() {
		Map<String, Style> known = StyleDefinitionsPart.getKnownStyles();
		assertEquals(413, known.size());
		Numbering numbering = StyleDefinitionsPart.getKnownNumbering();
		assertNotNull(numbering);
		assertEquals(13, numbering.getAbstractNum().size());
		assertEquals(13, numbering.getNum().size());

		List<String> withList = new ArrayList<>();
		for (Style s : known.values()) {
			if (numId(s) != null) withList.add(s.getStyleId());
		}
		java.util.Collections.sort(withList);
		List<String> expected = new ArrayList<>(java.util.Arrays.asList(LIST_STYLES));
		java.util.Collections.sort(expected);
		assertEquals(expected, withList);
		for (int i = 1; i <= 9; i++) {
			// Word's headings bring no list (KnownStyles.xml's gave them list 3 until 17.3.10)
			assertNull("Heading" + i, numId(known.get("Heading" + i)));
		}
		// Subtitle: a level and no list, as Word writes it
		assertNotNull(known.get("Subtitle").getPPr().getNumPr());
		assertNull(numId(known.get("Subtitle")));
		// The Header style's tab stops are for A4's text width (D2)
		assertEquals(BigInteger.valueOf(9026), known.get("Header").getPPr().getTabs().getTab().get(1).getPos());
	}

	@Test
	public void theDefaultStylesAreWord365s() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		Styles styles = pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement();
		List<String> ids = new ArrayList<>();
		for (Style s : styles.getStyle()) ids.add(s.getStyleId());
		assertEquals(23, ids.size());
		assertTrue(ids.toString(), ids.contains("NoList")); // D5
		assertEquals(376, styles.getLatentStyles().getLsdException().size());
		// Word 365's document defaults (D4): 12pt, 8pt after, line 278, with docx4j's en-US
		assertEquals(BigInteger.valueOf(24), styles.getDocDefaults().getRPrDefault().getRPr().getSz().getVal());
		assertEquals(BigInteger.valueOf(160), styles.getDocDefaults().getPPrDefault().getPPr().getSpacing().getAfter());
		assertEquals(BigInteger.valueOf(278), styles.getDocDefaults().getPPrDefault().getPPr().getSpacing().getLine());
		assertEquals("en-US", styles.getDocDefaults().getRPrDefault().getRPr().getLang().getVal());
		// Each is KnownStyles.xml's, as Word writes it
		for (Style s : styles.getStyle()) {
			assertEquals(s.getStyleId(), XmlUtils.marshaltoString(StyleDefinitionsPart.getKnownStyles().get(s.getStyleId())),
					XmlUtils.marshaltoString(s));
		}
		// Heading 1: Word 365's, 16pt and not bold
		Style h1 = pkg.getMainDocumentPart().getStyleDefinitionsPart().getStyleById("Heading1");
		assertEquals(BigInteger.valueOf(32), h1.getRPr().getSz().getVal());
		assertNull(h1.getRPr().getB());
	}

	@Test
	public void aListStyleBringsItsListAtTheNextFreeIds() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		NumberingDefinitionsPart ndp = new NumberingDefinitionsPart();
		ndp.setJaxbElement(Context.getWmlObjectFactory().createNumbering());
		main.addTargetPart(ndp);
		// the document's own lists 1-5
		Numbering known = StyleDefinitionsPart.getKnownNumbering();
		for (int i = 0; i < 5; i++) {
			Numbering.AbstractNum own = XmlUtils.deepCopy(known.getAbstractNum().get(0));
			for (org.docx4j.wml.Lvl lvl : own.getLvl()) lvl.setPStyle(null);
			ndp.addAbstractListNumberingDefinition(own);
		}
		assertEquals(5, ndp.getJaxbElement().getNum().size());
		List<String> before = new ArrayList<>();
		for (Object o : ndp.getJaxbElement().getAbstractNum()) before.add(XmlUtils.marshaltoString(o));
		for (Object o : ndp.getJaxbElement().getNum()) before.add(XmlUtils.marshaltoString(o));

		main.addStyledParagraphOfText("ListBullet", "a bullet");
		Style bullet = main.getStyleDefinitionsPart().getStyleById("ListBullet");
		assertEquals(BigInteger.valueOf(6), numId(bullet));
		assertEquals(6, ndp.getJaxbElement().getNum().size());
		Numbering.Num num = ndp.getJaxbElement().getNum().get(5);
		assertEquals(BigInteger.valueOf(6), num.getNumId());
		Numbering.AbstractNum abs = null;
		for (Numbering.AbstractNum a : ndp.getJaxbElement().getAbstractNum()) {
			if (a.getAbstractNumId().equals(num.getAbstractNumId().getVal())) abs = a;
		}
		assertNotNull(abs);
		assertEquals("ListBullet", abs.getLvl().get(0).getPStyle().getVal());
		// the document's own lists untouched
		List<String> after = new ArrayList<>();
		for (Object o : ndp.getJaxbElement().getAbstractNum().subList(0, 5)) after.add(XmlUtils.marshaltoString(o));
		for (Object o : ndp.getJaxbElement().getNum().subList(0, 5)) after.add(XmlUtils.marshaltoString(o));
		assertEquals(before, after);

		// once a document: List Bullet again adds nothing
		main.addStyledParagraphOfText("ListBullet", "another");
		assertEquals(6, ndp.getJaxbElement().getNum().size());

		// a heading, with the document's own list 3 there, is not numbered by it
		main.addStyledParagraphOfText("Heading5", "a heading");
		assertNull(numId(main.getStyleDefinitionsPart().getStyleById("Heading5")));
	}

	@Test
	public void aDocumentWithNoNumberingPartGetsOne() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		assertNull(main.getNumberingDefinitionsPart());
		main.addStyledParagraphOfText("ListNumber2", "a number");
		main.addStyledParagraphOfText("1ai", "x"); // a list style, linked to its list by w:styleLink
		NumberingDefinitionsPart ndp = main.getNumberingDefinitionsPart();
		assertNotNull(ndp);
		assertEquals(2, ndp.getJaxbElement().getNum().size());
		assertEquals(BigInteger.ONE, numId(main.getStyleDefinitionsPart().getStyleById("ListNumber2")));
		assertEquals(BigInteger.valueOf(2), numId(main.getStyleDefinitionsPart().getStyleById("1ai")));
		Numbering.AbstractNum linked = ndp.getJaxbElement().getAbstractNum().get(1);
		assertEquals("1ai", linked.getStyleLink().getVal());
		// and the resolver sees the part it added: the paragraph is a list item
		PropertyResolver resolver = main.getPropertyResolver();
		assertNotNull(resolver.getEffectivePPr("ListNumber2").getNumPr());

		// saved and loaded, the lists are the document's
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		pkg.save(out);
		WordprocessingMLPackage back = WordprocessingMLPackage.load(new java.io.ByteArrayInputStream(out.toByteArray()));
		assertEquals(2, back.getMainDocumentPart().getNumberingDefinitionsPart().getJaxbElement().getNum().size());
	}

	@Test
	public void anActivatedStyleIsTheDocumentsOwn() throws Exception {
		Style known = StyleDefinitionsPart.getKnownStyles().get("Quote");
		String knownXml = XmlUtils.marshaltoString(known);

		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().addStyledParagraphOfText("Quote", "a quote");
		Style mine = pkg.getMainDocumentPart().getStyleDefinitionsPart().getStyleById("Quote");
		assertNotSame(known, mine);
		mine.getRPr().setI(null);
		mine.setUiPriority(null);
		assertEquals(knownXml, XmlUtils.marshaltoString(StyleDefinitionsPart.getKnownStyles().get("Quote")));

		WordprocessingMLPackage other = WordprocessingMLPackage.createPackage();
		other.getMainDocumentPart().addStyledParagraphOfText("Quote", "another quote");
		assertEquals(knownXml, XmlUtils.marshaltoString(other.getMainDocumentPart().getStyleDefinitionsPart().getStyleById("Quote")));
	}

	@Test
	public void everyKnownStyleActivates() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		PropertyResolver resolver = pkg.getMainDocumentPart().getPropertyResolver();
		for (String id : StyleDefinitionsPart.getKnownStyles().keySet()) {
			assertTrue(id, resolver.activateStyle(id));
			assertNotNull(id, pkg.getMainDocumentPart().getStyleDefinitionsPart().getStyleById(id));
		}
		assertEquals(413, pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().size());
		// the 13 lists, one each
		assertEquals(13, pkg.getMainDocumentPart().getNumberingDefinitionsPart().getJaxbElement().getNum().size());
		assertFalse(XmlUtils.marshaltoString(pkg.getMainDocumentPart().getNumberingDefinitionsPart().getJaxbElement()).contains("durableId"));
	}
}
