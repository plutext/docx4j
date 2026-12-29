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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.model.PropertyResolver;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.ResourceUtils;
import org.docx4j.wml.P;
import org.docx4j.wml.Style;
import org.junit.Test;

/**
 * Adding a built-in style to a document which has the built-in styles under other ids, as one written by Word in
 * another language does (these documents have German Word's).  Until 17.3.10 docx4j looked for ids only, and added its
 * own Normal beside the document's: Word takes two styles of one built-in name for one, and the last definition, so
 * the whole document's text was restyled (round styleids-w1).
 */
public class ActivateStyleOtherIdsTest {

	private static WordprocessingMLPackage load(String name) throws Exception {
		return WordprocessingMLPackage.load(ResourceUtils.getResource("styleIds/" + name + ".docx"));
	}

	private static List<Style> styles(WordprocessingMLPackage pkg) throws Exception {
		return pkg.getMainDocumentPart().getStyleDefinitionsPart().getContents().getStyle();
	}

	private static List<String> ids(WordprocessingMLPackage pkg) throws Exception {
		List<String> ids = new ArrayList<String>();
		for (Style s : styles(pkg)) ids.add(s.getStyleId());
		return ids;
	}

	private static List<String> added(WordprocessingMLPackage pkg, List<String> before) throws Exception {
		List<String> ids = ids(pkg);
		assertEquals("those there before stay, in their order", before, ids.subList(0, before.size()));
		return ids.subList(before.size(), ids.size());
	}

	private static Style style(WordprocessingMLPackage pkg, String id) throws Exception {
		for (Style s : styles(pkg)) if (id.equals(s.getStyleId())) return s;
		throw new AssertionError("no style " + id);
	}

	private static void assertOneDefaultOfEachType(WordprocessingMLPackage pkg) throws Exception {
		List<String> types = new ArrayList<String>();
		for (Style s : styles(pkg)) {
			if (s.isDefault()) {
				assertFalse("two default styles: " + s.getType(), types.contains(s.getType()));
				types.add(s.getType());
			}
		}
	}

	@Test
	public void aStyledParagraphTakesTheDocumentsOwnStyle() throws Exception {
		WordprocessingMLPackage pkg = load("b0-german");
		List<String> before = ids(pkg);
		P p = pkg.getMainDocumentPart().addStyledParagraphOfText("Heading2", "x");
		assertEquals("berschrift2", p.getPPr().getPStyle().getVal());
		assertTrue(added(pkg, before).isEmpty());
	}

	/** The caller will put the id asked for on its paragraph; Word merges the two, which say the same */
	@Test
	public void activateStyleGivesTheDocumentsDefinitionUnderTheIdAskedFor() throws Exception {
		WordprocessingMLPackage pkg = load("b0-german");
		List<String> before = ids(pkg);
		PropertyResolver resolver = pkg.getMainDocumentPart().getPropertyResolver();
		assertTrue(resolver.activateStyle("Heading2"));
		assertEquals(Arrays.asList("Heading2"), added(pkg, before));

		Style own = XmlUtils.deepCopy(style(pkg, "berschrift2"));
		own.setStyleId("Heading2");
		assertEquals(XmlUtils.marshaltoString(own), XmlUtils.marshaltoString(style(pkg, "Heading2")));
		assertOneDefaultOfEachType(pkg);
		assertTrue("and again adds nothing", resolver.activateStyle("Heading2"));
		assertEquals(Arrays.asList("Heading2"), added(pkg, before));
	}

	@Test
	public void whatAnAddedStyleIsBasedOnIsTheDocuments() throws Exception {
		WordprocessingMLPackage pkg = load("b0-german");
		List<String> before = ids(pkg);
		PropertyResolver resolver = pkg.getMainDocumentPart().getPropertyResolver();

		assertEquals("TableGrid", resolver.activateStyleForId("TableGrid"));
		assertEquals("NormaleTabelle", style(pkg, "TableGrid").getBasedOn().getVal());

		assertEquals("Heading3", resolver.activateStyleForId("Heading3"));
		assertEquals("Standard", style(pkg, "Heading3").getBasedOn().getVal());
		assertEquals("Standard", style(pkg, "Heading3").getNext().getVal());
		assertEquals("Heading3Char", style(pkg, "Heading3").getLink().getVal());
		assertEquals("Heading3", style(pkg, "Heading3Char").getLink().getVal());
		assertEquals("Absatz-Standardschriftart", style(pkg, "Heading3Char").getBasedOn().getVal());

		assertEquals(Arrays.asList("TableGrid", "Heading3", "Heading3Char"), added(pkg, before));
		assertOneDefaultOfEachType(pkg);
	}

	/** Its name is German ("&#220;berschrift 2 Zchn"), so it is found through the heading it is linked to */
	@Test
	public void aLinkedCharacterStyle() throws Exception {
		assertEquals("berschrift2Zchn", load("b0-german").getMainDocumentPart().getPropertyResolver().activateStyleForId("Heading2Char"));
	}

	@Test
	public void aStyleOfTheCallersOwn() throws Exception {
		WordprocessingMLPackage pkg = load("b0-german");
		List<String> before = ids(pkg);
		Style mine = org.docx4j.jaxb.Context.getWmlObjectFactory().createStyle();
		mine.setType("paragraph");
		mine.setStyleId("Mine");
		Style.BasedOn basedOn = org.docx4j.jaxb.Context.getWmlObjectFactory().createStyleBasedOn();
		basedOn.setVal("Heading2");
		mine.setBasedOn(basedOn);
		assertTrue(pkg.getMainDocumentPart().getPropertyResolver().activateStyle(mine));
		assertSame(mine, style(pkg, "Mine"));
		assertEquals("berschrift2", mine.getBasedOn().getVal());
		assertEquals(Arrays.asList("Mine"), added(pkg, before));
	}

	/** Word reads "Heading 2" and "Caption" as the built-ins; "heading 2,h2" it doesn't, but calls it heading 2 on a save */
	@Test
	public void namesInAnotherCaseOrWithAliases() throws Exception {
		PropertyResolver resolver = load("p1-case").getMainDocumentPart().getPropertyResolver();
		assertEquals("X2", resolver.activateStyleForId("Heading2"));
		assertEquals("XC", resolver.activateStyleForId("Caption"));
		assertEquals("X2", load("p3-comma-and-aliases").getMainDocumentPart().getPropertyResolver().activateStyleForId("Heading2"));
	}

	/** Word doesn't take a character style named "heading 2" for the built-in */
	@Test
	public void aStyleOfTheNameButAnotherType() throws Exception {
		WordprocessingMLPackage pkg = load("p4-another-type");
		assertEquals("Heading2", pkg.getMainDocumentPart().getPropertyResolver().activateStyleForId("Heading2"));
		assertEquals("Standard", style(pkg, "Heading2").getBasedOn().getVal());
	}

	/** The id Heading2 is a custom style's, "My Heading"; the document's heading 2 is Heading21 */
	@Test
	public void theIdIsAnotherStyles() throws Exception {
		WordprocessingMLPackage pkg = load("q4-id-taken");
		List<String> before = ids(pkg);
		PropertyResolver resolver = pkg.getMainDocumentPart().getPropertyResolver();
		assertEquals("an id the document has is that style", "Heading2", resolver.activateStyleForId("Heading2"));
		assertTrue(added(pkg, before).isEmpty());
	}

	/** The list level names the document's own id (w:lvl/w:pStyle), and the copy under the English one is numbered too */
	@Test
	public void aCopiedListStyleKeepsItsBullet() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		PropertyResolver resolver = pkg.getMainDocumentPart().getPropertyResolver();
		resolver.activateStyle("ListBullet");
		style(pkg, "ListBullet").setStyleId("Aufzhlungszeichen"); // as German Word has it
		for (org.docx4j.wml.Numbering.AbstractNum a : pkg.getMainDocumentPart().getNumberingDefinitionsPart().getContents().getAbstractNum()) {
			for (org.docx4j.wml.Lvl lvl : a.getLvl()) {
				if (lvl.getPStyle() != null && "ListBullet".equals(lvl.getPStyle().getVal())) lvl.getPStyle().setVal("Aufzhlungszeichen");
			}
		}
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		pkg.save(out);
		pkg = WordprocessingMLPackage.load(new java.io.ByteArrayInputStream(out.toByteArray()));
		assertEquals("Aufzhlungszeichen", pkg.getMainDocumentPart().getPropertyResolver().activateStyleForId("ListBullet"));

		pkg.getMainDocumentPart().getPropertyResolver().activateStyle("ListBullet");
		for (String id : new String[] { "Aufzhlungszeichen", "ListBullet" }) {
			org.docx4j.wml.PPr pPr = org.docx4j.jaxb.Context.getWmlObjectFactory().createPPr();
			org.docx4j.wml.PPrBase.PStyle pStyle = org.docx4j.jaxb.Context.getWmlObjectFactory().createPPrBasePStyle();
			pStyle.setVal(id);
			pPr.setPStyle(pStyle);
			assertNotNull(id, org.docx4j.model.listnumbering.Emulator.getNumber(pkg, pPr));
			P p = pkg.getMainDocumentPart().createParagraphOfText(id + " text");
			p.setPPr(pPr);
			pkg.getMainDocumentPart().getContent().add(p);
		}
		for (org.docx4j.model.text.TextBlock b : org.docx4j.model.text.Texts.of(pkg,
				new org.docx4j.model.text.TextOptions().listLabels(true)).blocks()) {
			if (b.getText().endsWith(" text")) assertNotNull(b.getText(), b.getListLabel());
		}
	}

	/** Two of one name: the later is the definition Word uses */
	@Test
	public void theLaterOfTwo() throws Exception {
		WordprocessingMLPackage pkg = load("b0-german");
		Style second = XmlUtils.deepCopy(style(pkg, "berschrift2"));
		second.setStyleId("Zweite");
		styles(pkg).add(second);
		assertEquals("Zweite", pkg.getMainDocumentPart().getPropertyResolver().activateStyleForId("Heading2"));
	}

	@Test
	public void noSuchStyle() throws Exception {
		PropertyResolver resolver = load("b0-german").getMainDocumentPart().getPropertyResolver();
		assertNull(resolver.activateStyleForId("NoSuchStyle"));
		assertFalse(resolver.activateStyle("NoSuchStyle"));
	}

	/** In a document with the English ids, as before: the id asked for, and docx4j's chain */
	@Test
	public void englishIds() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		P p = pkg.getMainDocumentPart().addStyledParagraphOfText("Quote", "x");
		assertEquals("Quote", p.getPPr().getPStyle().getVal());
		assertEquals("Normal", style(pkg, "Quote").getBasedOn().getVal());
		assertNotNull(style(pkg, "QuoteChar"));
		assertOneDefaultOfEachType(pkg);
	}
}
