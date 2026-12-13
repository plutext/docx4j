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
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.model.PropertyResolver;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.P;
import org.docx4j.wml.RPr;
import org.docx4j.wml.Style;
import org.docx4j.wml.Tbl;
import org.junit.Test;

/**
 * Three rules of Word's for styles (CR-085 phase 1b), each on the probes of its Word round, as
 * {@code docx4j-layout-fidelity/tools/word_defaults_probes.py} (set normal-default, wnd01 to wnd10) and
 * {@code word_style_probes.py} (wcs01 to wcs08, wps01 to wps05) write them; what is expected is what Word 365 drew.
 * <ul>
 * <li>A, the default paragraph style: the one marked {@code w:default="1"}, else the paragraph style NAMED Normal
 *   which isn't custom.</li>
 * <li>B, the built-in Normal Table: a table style named "Normal Table" which isn't custom; a custom one applies as
 *   written.  And the 10 twips of a table that names no style, where the package has no default table style and no
 *   built-in Normal Table.</li>
 * <li>C, a {@code w:pStyle} naming a style which isn't a paragraph style gives the default paragraph style.</li>
 * </ul>
 */
public class StyleFallbacksTest {

	private static WordprocessingMLPackage load(String file) throws Exception {
		return WordprocessingMLPackage.load(new File(StyleFallbacksTest.class.getClassLoader()
				.getResource("word-defaults/" + file + ".docx").toURI()));
	}

	/** The body's second paragraph ("A short paragraph.") */
	private static P shortParagraph(WordprocessingMLPackage pkg) {
		return (P) XmlUtils.unwrap(pkg.getMainDocumentPart().getContent().get(1));
	}

	private static Tbl table(WordprocessingMLPackage pkg) {
		for (Object o : pkg.getMainDocumentPart().getContent()) {
			Object v = XmlUtils.unwrap(o);
			if (v instanceof Tbl) return (Tbl) v;
		}
		return null;
	}

	// ---------------------------------------------------------------- A

	/** { probe, the default paragraph style's id (null: none), the face and w:sz Word drew the unstyled text in } */
	private static final Object[][] DEFAULT_PARAGRAPH_STYLE = {
		{ "wnd01-normal-unmarked", "Normal", "Arial", 28 },					// not marked: by its name
		{ "wnd02-normal-unmarked-custom", null, "Times New Roman", 20 },	// .. but not a custom style
		{ "wnd03-normal-unmarked-nodefaults", "Normal", "Arial", 28 },		// .. with no w:docDefaults
		{ "wnd04-id-normal-name-other", null, "Times New Roman", 20 },		// the id Normal, another name: not it
		{ "wnd05-name-normal-id-other", "BodyCopy", "Arial", 28 },			// the name Normal, another id: it
		{ "wnd06-other-marked", "BodyCopy", "Georgia", 24 },				// a marked default wins
		{ "wnd07-other-first", "Normal", "Arial", 28 },						// the styles' order doesn't matter
		{ "wnd08-normal-marked", "Normal", "Arial", 28 },					// the control
		{ "wnd09-normal-marked-zero", "Normal", "Arial", 28 },				// w:default="0" is not marked
		{ "wnd10-normal-unmarked-mode12", "Normal", "Arial", 28 },			// nor does the mode matter
	};

	@Test
	public void theDefaultParagraphStyle() throws Exception {
		for (Object[] c : DEFAULT_PARAGRAPH_STYLE) {
			String file = (String) c[0];
			WordprocessingMLPackage pkg = load(file);
			Style dflt = pkg.getMainDocumentPart().getStyleDefinitionsPart().getDefaultParagraphStyle();
			assertEquals(file + ": the styles part's default paragraph style", c[1], dflt == null ? null : dflt.getStyleId());

			PropertyResolver resolver = pkg.getMainDocumentPart().getPropertyResolver();
			assertEquals(file + ": the resolver's", c[1], resolver.getDefaultParagraphStyleId());
			P p = shortParagraph(pkg);
			assertNull(file, p.getPPr());
			RPr rPr = resolver.getEffectiveRPr((RPr) null, p.getPPr());
			assertEquals(file + " face", c[2], rPr.getRFonts().getAscii());
			assertEquals(file + " w:sz", c[3], Integer.valueOf(rPr.getSz().getVal().intValue()));

			// the style tree: the paragraph tree's root is the document defaults, and the default style hangs from it
			StyleTree tree = pkg.getMainDocumentPart().getStyleTree();
			if (c[1] != null) {
				assertNotNull(file + ": " + c[1] + " in the paragraph tree", tree.getParagraphStylesTree().get((String) c[1]));
			}

			// a read: nothing is marked in the package
			for (Style s : pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle()) {
				if ("paragraph".equals(s.getType()) && (file.startsWith("wnd01") || file.startsWith("wnd09"))) {
					assertFalse(file + ": w:default written", s.isDefault());
				}
			}
		}
	}

	/** In the HTML, a paragraph with no w:pStyle has the default paragraph style's class, and not that of a style which merely has the id Normal */
	@Test
	public void theDefaultParagraphStyleInHtml() throws Exception {
		for (Object[] c : DEFAULT_PARAGRAPH_STYLE) {
			String file = (String) c[0];
			for (int flags : new int[] { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL }) {
				HTMLSettings settings = Docx4J.createHTMLSettings();
				settings.setOpcPackage(load(file));
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toHTML(settings, out, flags);
				String html = out.toString("UTF-8");
				int at = html.indexOf("A short paragraph.");
				assertTrue(file + " " + flags, at > 0);
				String p = html.substring(html.lastIndexOf("<p", at), at);
				String expected = c[1] == null ? "class=\"DocDefaults \"" : "class=\"" + c[1] + " DocDefaults \"";
				assertTrue(file + ", route " + flags + ": " + expected + " not in " + p, p.contains(expected));
			}
		}
	}

	// ---------------------------------------------------------------- B

	/** { probe, the left and right cell margin in twips that Word's text position shows } */
	private static final Object[][] CELL_MARGINS = {
		{ "wcs01-normaltable-builtin-0", 108 },		// the default, named Normal Table, stating 0: the built-in
		{ "wcs02-normaltable-custom-0", 0 },		// .. custom: as written
		{ "wcs03-normaltable-custom-300", 300 },
		{ "wcs04-normaltable-custom0-0", 108 },		// w:customStyle="0" is not custom
		{ "wcs05-named-custom-0", 0 },				// the table names a custom style named Normal Table: as written
		{ "wcs06-named-builtin-0", 108 },			// the table names the built-in, another style being the default
		{ "wcs07-alias-custom-0", 0 },				// "Table Normal", custom: as written
		{ "wcs08-no-table-style", 10 },				// no table style at all
		{ "wps01-pstyle-char", 10 },
		{ "wps02-pstyle-char-linked", 10 },
		{ "wps03-pstyle-missing", 10 },
		{ "wps04-pstyle-table", 10 },				// a table style which is neither the default nor Normal Table; the table names none
		{ "wps05-pstyle-linked", 10 },
		{ "wnd01-normal-unmarked", 10 },
		{ "wnd06-other-marked", 10 },
	};

	@Test
	public void theBuiltInNormalTableAndCustomOnes() throws Exception {
		for (Object[] c : CELL_MARGINS) {
			String file = (String) c[0];
			WordprocessingMLPackage pkg = load(file);
			Tbl tbl = table(pkg);
			assertNotNull(file, tbl);
			Style effective = pkg.getMainDocumentPart().getPropertyResolver().getEffectiveTableStyle(tbl.getTblPr());
			org.docx4j.wml.CTTblCellMar mar = effective.getTblPr().getTblCellMar();
			assertNotNull(file, mar);
			assertEquals(file + " left", c[1], Integer.valueOf(mar.getLeft().getW().intValue()));
			assertEquals(file + " right", c[1], Integer.valueOf(mar.getRight().getW().intValue()));
		}
	}

	@Test
	public void customIsWhatMakesAStyleNamedNormalTableAStyle() throws Exception {
		String w = " xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
		String name = "<w:name w:val=\"Normal Table\"/></w:style>";
		assertTrue(PropertyResolver.isBuiltInNormalTable((Style) XmlUtils.unmarshalString("<w:style" + w + " w:type=\"table\" w:styleId=\"a\">" + name)));
		assertTrue(PropertyResolver.isBuiltInNormalTable((Style) XmlUtils.unmarshalString("<w:style" + w + " w:type=\"table\" w:customStyle=\"0\" w:styleId=\"a\">" + name)));
		assertFalse(PropertyResolver.isBuiltInNormalTable((Style) XmlUtils.unmarshalString("<w:style" + w + " w:type=\"table\" w:customStyle=\"1\" w:styleId=\"a\">" + name)));
		assertFalse(PropertyResolver.isBuiltInNormalTable((Style) XmlUtils.unmarshalString("<w:style" + w + " w:type=\"table\" w:styleId=\"TableNormal\"><w:name w:val=\"Table Normal\"/></w:style>")));
		assertFalse(PropertyResolver.isBuiltInNormalTable((Style) XmlUtils.unmarshalString("<w:style" + w + " w:type=\"table\" w:styleId=\"TableNormal\"/>")));
	}

	// ---------------------------------------------------------------- C

	/** { probe, the paragraph style its paragraphs resolve to, the face, w:sz, bold, italic Word drew } */
	private static final Object[][] PSTYLE = {
		{ "wps01-pstyle-char", "Normal", "Arial", 28, false, false },			// a character style
		{ "wps02-pstyle-char-linked", "Normal", "Arial", 28, false, false },	// .. linked to a paragraph style
		{ "wps03-pstyle-missing", "Normal", "Arial", 28, false, false },		// no such style
		{ "wps04-pstyle-table", "Normal", "Arial", 28, false, false },			// a table style
		{ "wps05-pstyle-linked", "Big", "Courier New", 32, false, true },		// the paragraph style itself
	};

	@Test
	public void aPStyleNamingNoParagraphStyleIsTheDefault() throws Exception {
		for (Object[] c : PSTYLE) {
			String file = (String) c[0];
			WordprocessingMLPackage pkg = load(file);
			PropertyResolver resolver = pkg.getMainDocumentPart().getPropertyResolver();
			P p = shortParagraph(pkg);
			assertNotNull(file, p.getPPr().getPStyle());
			assertEquals(file, c[1], resolver.paragraphStyleIdFor(p.getPPr().getPStyle().getVal()));

			RPr rPr = resolver.getEffectiveRPr((RPr) null, p.getPPr());
			assertEquals(file + " face", c[2], rPr.getRFonts().getAscii());
			assertEquals(file + " w:sz", c[3], Integer.valueOf(rPr.getSz().getVal().intValue()));
			assertEquals(file + " bold", c[4], Boolean.valueOf(rPr.getB() != null && rPr.getB().isVal()));
			assertEquals(file + " italic", c[5], Boolean.valueOf(rPr.getI() != null && rPr.getI().isVal()));

			// the paragraph's own properties are the default style's too (Normal: no space after)
			assertEquals(file + " after", 0, resolver.getEffectivePPr(p.getPPr()).getSpacing().getAfter().intValue());
		}
	}

	@Test
	public void paragraphStyleIdFor() throws Exception {
		PropertyResolver resolver = load("wps05-pstyle-linked").getMainDocumentPart().getPropertyResolver();
		assertEquals("Normal", resolver.paragraphStyleIdFor(null));
		assertEquals("Normal", resolver.paragraphStyleIdFor(""));
		assertEquals("Big", resolver.paragraphStyleIdFor("Big"));
		assertEquals("Normal", resolver.paragraphStyleIdFor("BigChar"));
		assertEquals("Normal", resolver.paragraphStyleIdFor("NoSuchStyle"));
		// no default paragraph style: none
		assertNull(load("wnd04-id-normal-name-other").getMainDocumentPart().getPropertyResolver().paragraphStyleIdFor(null));
	}
}
