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
import java.math.BigInteger;
import java.util.TreeSet;

import org.docx4j.Docx4J;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.fonts.RunFontSelector;
import org.docx4j.model.PropertyResolver;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.wml.CTLanguage;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase.Spacing;
import org.docx4j.wml.RPr;
import org.docx4j.wml.STTheme;
import org.docx4j.wml.Style;
import org.junit.Test;

/**
 * Word's defaults where a package states none (CR-085): each form of the Word rounds word-defaults (wdd01 to wdd16),
 * word-defaults-modes (wdd17 to wdd21) and word-defaults-2 (wdd22 to wdd36), resolved through {@link DocumentDefaults},
 * {@link PropertyResolver}, {@link StyleTree} and the fonts in use.  The fixtures are the rounds' own probes
 * ({@code docx4j-layout-fidelity/tools/word_defaults_probes.py}); what is expected of each is what Word drew, on
 * Windows and on the Mac (CR-085 §1): the face, the size, and whether the paragraph spacing is Word's (8 pt after,
 * lines at 278/240) or none.
 */
public class DocumentDefaultsTest {

	/** What a form resolves to */
	private static final class Form {
		final String file;
		final String face;		// the default text's face, as Word drew it
		final int sz;			// half-points
		final Integer after;	// twips; null where nothing states it
		final Integer line;		// 240ths; null where nothing states it
		final boolean runAbsent, paragraphAbsent;	// whether Word's defaults stand in

		Form(String file, String face, int sz, Integer after, Integer line, boolean runAbsent, boolean paragraphAbsent) {
			this.file = file;
			this.face = face;
			this.sz = sz;
			this.after = after;
			this.line = line;
			this.runAbsent = runAbsent;
			this.paragraphAbsent = paragraphAbsent;
		}
	}

	private static final String TNR = "Times New Roman";

	/** Both elements absent: Word's defaults */
	private static Form absent(String file, String face) {
		return new Form(file, face, 24, 160, 278, true, true);
	}

	private static final Form[] FORMS = {
		// no styles part: the 2023 theme, the 2013 theme, no theme; mode 12; no settings part; the document alone
		absent("wdd01-nostyles", "Aptos"),
		absent("wdd02-nostyles-2013", "Calibri"),
		absent("wdd03-nostyles-notheme", "Aptos"),
		absent("wdd04-nostyles-mode12", "Aptos"),
		absent("wdd05-nostyles-nosettings", "Aptos"),
		absent("wdd06-document-only", "Aptos"),
		// a styles part without w:docDefaults
		absent("wdd07-nodefaults", "Aptos"),
		absent("wdd08-nodefaults-2013", "Calibri"),
		absent("wdd09-nodefaults-notheme", "Aptos"),
		absent("wdd10-nodefaults-mode12", "Aptos"),
		absent("wdd11-empty-styles", "Aptos"),
		absent("wdd12-empty-docdefaults", "Aptos"),
		// present but empty: the standard's
		new Form("wdd13-empty-rpr-ppr", TNR, 20, null, null, false, false),
		absent("wdd14-bare-normal", "Aptos"),
		// the controls: Word 365's defaults stated, the standard's stated
		new Form("wdd15-word365", "Aptos", 24, 160, 278, false, false),
		new Form("wdd16-standard", TNR, 20, 0, 240, false, false),
		// no theme part at compatibility modes 11, 12, 14 and 15; the 2013 theme at mode 12
		absent("wdd17-nostyles-notheme-mode11", "Aptos"),
		absent("wdd18-nostyles-notheme-mode12", "Aptos"),
		absent("wdd19-nostyles-notheme-mode14", "Aptos"),
		absent("wdd20-nostyles-2013-mode12", "Calibri"),
		absent("wdd21-nostyles-notheme-mode15", "Aptos"),
		// per element: one present, the other absent
		new Form("wdd22-rpr-only", TNR, 20, 160, 278, false, true),
		new Form("wdd23-ppr-only", "Aptos", 24, null, null, true, false),
		// present means the element is there, whatever it holds
		new Form("wdd24-childless-both", TNR, 20, null, null, false, false),
		new Form("wdd25-childless-rpr", TNR, 20, null, null, false, false),
		new Form("wdd26-childless-ppr", TNR, 20, null, null, false, false),
		new Form("wdd27-lang-only", TNR, 20, 160, 278, false, true),
		// a Normal style over Word's defaults
		new Form("wdd28-normal-size", "Aptos", 28, 160, 278, true, true),
		new Form("wdd29-normal-spacing", "Aptos", 24, 0, 240, true, true),
		// theme references stated, with no theme part
		new Form("wdd30-theme-refs-notheme", "Aptos", 24, 160, 278, false, false),
		new Form("wdd31-theme-refs-nosize-notheme", "Aptos", 20, 160, 278, false, true),
		// with a header and a footer; a default table style named Normal Table
		absent("wdd32-nostyles-hf", "Aptos"),
		absent("wdd33-nodefaults-hf", "Aptos"),
		new Form("wdd34-word365-hf", "Aptos", 24, 160, 278, false, false),
		new Form("wdd35-tablenormal-bare", "Aptos", 24, 160, 278, false, false),
		new Form("wdd36-tablenormal-108", "Aptos", 24, 160, 278, false, false),
	};

	private static WordprocessingMLPackage load(String file) throws Exception {
		return WordprocessingMLPackage.load(new File(DocumentDefaultsTest.class.getClassLoader()
				.getResource("word-defaults/" + file + ".docx").toURI()));
	}

	private static String parts(WordprocessingMLPackage pkg) {
		TreeSet<String> names = new TreeSet<String>();
		for (PartName n : pkg.getParts().getParts().keySet()) names.add(n.getName());
		return names.toString();
	}

	private static Integer i(BigInteger b) {
		return b == null ? null : Integer.valueOf(b.intValue());
	}

	@Test
	public void theRuleItself() throws Exception {
		for (Form f : FORMS) {
			MainDocumentPart mdp = load(f.file).getMainDocumentPart();
			DocumentDefaults d = mdp.getDocumentDefaults();
			assertEquals(f.file, !f.runAbsent, d.statesRunDefaults());
			assertEquals(f.file, !f.paragraphAbsent, d.statesParagraphDefaults());
			RPr rPr = d.getRPr();
			PPr pPr = d.getPPr();
			if (f.runAbsent) {
				assertEquals(f.file, STTheme.MINOR_H_ANSI, rPr.getRFonts().getAsciiTheme());
				assertEquals(f.file, STTheme.MINOR_H_ANSI, rPr.getRFonts().getHAnsiTheme());
				assertEquals(f.file, STTheme.MINOR_EAST_ASIA, rPr.getRFonts().getEastAsiaTheme());
				assertEquals(f.file, STTheme.MINOR_BIDI, rPr.getRFonts().getCstheme());
				assertEquals(f.file, 2, rPr.getKern().getVal().intValue());
				assertEquals(f.file, 24, rPr.getSz().getVal().intValue());
				assertEquals(f.file, 24, rPr.getSzCs().getVal().intValue());
				assertNull(f.file + ": the language stays unstated (D4 (a))", rPr.getLang());
			}
			if (f.paragraphAbsent) {
				assertEquals(f.file, 160, pPr.getSpacing().getAfter().intValue());
				assertEquals(f.file, 278, pPr.getSpacing().getLine().intValue());
				assertEquals(f.file, org.docx4j.wml.STLineSpacingRule.AUTO, pPr.getSpacing().getLineRule());
				assertNull(f.file, pPr.getSpacing().getBefore());
			}
			// copies: nothing a caller does reaches the next answer
			rPr.setB(new org.docx4j.wml.BooleanDefaultTrue());
			assertNull(f.file, d.getRPr().getB());
		}
	}

	@Test
	public void presentButEmptyStatesNothing() throws Exception {
		for (String file : new String[] { "wdd13-empty-rpr-ppr", "wdd24-childless-both", "wdd25-childless-rpr", "wdd26-childless-ppr" }) {
			DocumentDefaults d = load(file).getMainDocumentPart().getDocumentDefaults();
			RPr rPr = d.getRPr();
			assertNull(file, rPr.getSz());
			assertNull(file, rPr.getRFonts());
			assertNull(file, d.getPPr().getSpacing());
		}
	}

	@Test
	public void throughThePropertyResolver() throws Exception {
		for (Form f : FORMS) {
			WordprocessingMLPackage pkg = load(f.file);
			String before = parts(pkg);
			PropertyResolver resolver = pkg.getMainDocumentPart().getPropertyResolver();

			// a paragraph with no properties of its own, as every paragraph of the probes is
			RPr rPr = resolver.getEffectiveRPr((RPr) null, (PPr) null);
			PPr pPr = resolver.getEffectivePPr((PPr) null);
			assertEquals(f.file + " w:sz", f.sz, rPr.getSz().getVal().intValue());
			Spacing spacing = pPr == null ? null : pPr.getSpacing();
			assertEquals(f.file + " w:spacing/@w:after", f.after, spacing == null ? null : i(spacing.getAfter()));
			assertEquals(f.file + " w:spacing/@w:line", f.line, spacing == null ? null : i(spacing.getLine()));

			// the face: the resolver's default rFonts, resolved as the selector resolves them
			assertEquals(f.file + " face", f.face, RunFontSelector.defaultFontOf(resolver.getDocumentDefaultRPr().getRFonts(),
					pkg.getMainDocumentPart().getThemePart(), themeFontLang(pkg)));

			assertEquals(f.file + ": resolving adds nothing to the package", before, parts(pkg));
		}
	}

	private static CTLanguage themeFontLang(WordprocessingMLPackage pkg) throws Exception {
		return pkg.getMainDocumentPart().getDocumentSettingsPart() == null ? null
				: pkg.getMainDocumentPart().getDocumentSettingsPart().getContents().getThemeFontLang();
	}

	@Test
	public void throughTheStyleTree() throws Exception {
		for (Form f : FORMS) {
			WordprocessingMLPackage pkg = load(f.file);
			String before = parts(pkg);
			StyleTree tree = pkg.getMainDocumentPart().getStyleTree();
			Style root = tree.getParagraphStylesTree().getRootElement().getData().getStyle();
			assertEquals(f.file, "DocDefaults", root.getStyleId());

			// the root is the document defaults alone; Normal's own (wdd28, wdd29) is its child's
			boolean normalStatesSize = f.file.equals("wdd28-normal-size");
			boolean normalStatesSpacing = f.file.equals("wdd29-normal-spacing");
			assertEquals(f.file + " w:sz", normalStatesSize ? 24 : f.sz, root.getRPr().getSz().getVal().intValue());
			assertEquals(f.file + " w:szCs", normalStatesSize ? 24 : f.sz, root.getRPr().getSzCs().getVal().intValue());
			Spacing spacing = root.getPPr().getSpacing();
			assertNotNull(f.file, spacing);
			// where the defaults state no spacing, the tree makes the standard's explicit: 0 after, single
			Integer after = normalStatesSpacing ? Integer.valueOf(160) : f.after == null ? Integer.valueOf(0) : f.after;
			Integer line = normalStatesSpacing ? Integer.valueOf(278) : f.line == null ? Integer.valueOf(240) : f.line;
			assertEquals(f.file + " w:spacing/@w:after", after, i(spacing.getAfter()));
			assertEquals(f.file + " w:spacing/@w:line", line, i(spacing.getLine()));

			assertEquals(f.file + ": the style tree adds nothing to the package", before, parts(pkg));
			// .. and writes nothing into the styles part: what it makes explicit is its own copy
			if (pkg.getMainDocumentPart().getStyleDefinitionsPart() != null) {
				org.docx4j.wml.DocDefaults dd = pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getDocDefaults();
				if (dd != null && dd.getRPrDefault() != null && dd.getRPrDefault().getRPr() != null && f.sz == 20
						&& !f.file.equals("wdd16-standard")) {
					assertNull(f.file + ": w:sz written into the styles part", dd.getRPrDefault().getRPr().getSz());
				}
			}
		}
	}

	@Test
	public void theFaceIsAmongTheFontsInUse() throws Exception {
		for (Form f : FORMS) {
			WordprocessingMLPackage pkg = load(f.file);
			String before = parts(pkg);
			assertTrue(f.file + ": " + f.face + " not among " + pkg.getMainDocumentPart().fontsInUse(),
					pkg.getMainDocumentPart().fontsInUse().contains(f.face));
			assertEquals(f.file, before, parts(pkg));
		}
	}

	/** D3 (c), REQ-204: a render reads a package with no styles part through docx4j's default styles held apart, and adds nothing */
	@Test
	public void anHtmlRenderAddsNoStylesPart() throws Exception {
		for (String file : new String[] { "wdd01-nostyles", "wdd06-document-only", "wdd32-nostyles-hf" }) {
			for (int flags : new int[] { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL }) {
				WordprocessingMLPackage pkg = load(file);
				String before = parts(pkg);
				assertNull(pkg.getMainDocumentPart().getStyleDefinitionsPart());
				HTMLSettings settings = Docx4J.createHTMLSettings();
				settings.setOpcPackage(pkg);
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toHTML(settings, out, flags);
				String html = out.toString("UTF-8");
				assertTrue(file, html.contains("A short paragraph."));
				// a run with properties of its own: lost, until the writers read the styles held apart
				assertTrue(file + " " + flags, html.contains("Reference: Courier New 10 pt"));
				// Word's defaults, in the CSS of the document defaults: 12 pt
				assertTrue(file + " " + flags + ": no 12pt in " + css(html), css(html).contains("font-size: 12.0pt"));
				assertFalse(file + " " + flags + ": Word 2010's 11pt in " + css(html), css(html).contains("font-size: 11.0pt"));
				assertNull(file + ": the render added a styles part", pkg.getMainDocumentPart().getStyleDefinitionsPart());
				assertEquals(file, before, parts(pkg));

				// .. so a save afterwards writes none
				ByteArrayOutputStream saved = new ByteArrayOutputStream();
				pkg.save(saved);
				WordprocessingMLPackage again = WordprocessingMLPackage.load(new java.io.ByteArrayInputStream(saved.toByteArray()));
				assertNull(file, again.getMainDocumentPart().getStyleDefinitionsPart());
			}
		}
	}

	private static String css(String html) {
		int from = html.indexOf("<style");
		int to = html.indexOf("</style>");
		return from < 0 || to < 0 ? html : html.substring(from, to);
	}

	/**
	 * A table's cell margins where the package has no table style at all, or no styles part: 10 twips left and
	 * right, as Word's save writes them (w:tblCellMar left and right 10, every probe of the three rounds bar two);
	 * a default table style named Normal Table gives the built-in's 108, whether it states nothing (wdd35) or 108
	 * (wdd36).
	 */
	@Test
	public void cellMarginsWithoutATableStyle() throws Exception {
		int tables = 0;
		for (Form f : FORMS) {
			WordprocessingMLPackage pkg = load(f.file);
			org.docx4j.wml.Tbl tbl = null;
			for (Object o : pkg.getMainDocumentPart().getContent()) {
				Object v = org.docx4j.XmlUtils.unwrap(o);
				if (v instanceof org.docx4j.wml.Tbl) tbl = (org.docx4j.wml.Tbl) v;
			}
			if (tbl == null) continue;
			tables++;
			Style effective = pkg.getMainDocumentPart().getPropertyResolver().getEffectiveTableStyle(tbl.getTblPr());
			org.docx4j.wml.CTTblCellMar mar = effective.getTblPr().getTblCellMar();
			int expected = f.file.startsWith("wdd35") || f.file.startsWith("wdd36") ? 108 : 10;
			assertEquals(f.file + " left", expected, mar.getLeft().getW().intValue());
			assertEquals(f.file + " right", expected, mar.getRight().getW().intValue());
			assertEquals(f.file + " top", 0, mar.getTop().getW().intValue());
			assertEquals(f.file + " bottom", 0, mar.getBottom().getW().intValue());
		}
		assertTrue("probes with a table: " + tables, tables >= 30);
	}

	/**
	 * A table style added to a styles part that had none: one which is neither the default nor Normal Table leaves a
	 * table naming no style its 10 twips, as Word has it (wps04, round style-fallbacks: until CR-085 phase 1b this
	 * test held it to the built-in's 108, which was unmeasured); a style named Normal Table, added, is seen, and the
	 * built-in's 108 underlies again.
	 */
	@Test
	public void aTableStyleAddedLaterIsSeen() throws Exception {
		WordprocessingMLPackage pkg = load("wdd07-nodefaults");
		PropertyResolver resolver = pkg.getMainDocumentPart().getPropertyResolver();
		assertEquals(10, resolver.getEffectiveTableStyle(null).getTblPr().getTblCellMar().getLeft().getW().intValue());
		String w = "<w:style xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" w:type=\"table\"";
		java.util.List<Style> list = pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle();
		synchronized (list) {
			list.add((Style) org.docx4j.XmlUtils.unmarshalString(w + " w:styleId=\"Mine\"><w:name w:val=\"Mine\"/></w:style>"));
		}
		assertEquals(10, resolver.getEffectiveTableStyle(null).getTblPr().getTblCellMar().getLeft().getW().intValue());
		synchronized (list) {
			list.add((Style) org.docx4j.XmlUtils.unmarshalString(w + " w:styleId=\"TableNormal\"><w:name w:val=\"Normal Table\"/></w:style>"));
		}
		assertEquals(108, resolver.getEffectiveTableStyle(null).getTblPr().getTblCellMar().getLeft().getW().intValue());
	}

	/**
	 * Activating a style is an edit: through the resolver of a package with no styles part, it adds the part and
	 * the style goes into the package, so a save writes it (as an editor outside docx4j expects, which calls
	 * getPropertyResolver().activateStyle(..) and nothing else).
	 */
	@Test
	public void activatingAStyleAddsTheStylesPart() throws Exception {
		for (String styleId : new String[] { "Heading1", "Quote" }) { // in docx4j's default styles; in KnownStyles only
			WordprocessingMLPackage pkg = load("wdd01-nostyles");
			MainDocumentPart main = pkg.getMainDocumentPart();
			PropertyResolver reading = main.getPropertyResolver();
			StyleTree treeBefore = main.getStyleTree();
			assertNull(main.getStyleDefinitionsPart());

			assertTrue(styleId, reading.activateStyle(styleId));
			assertNotNull(styleId + ": the part is in the package", main.getStyleDefinitionsPart());
			assertNotNull(styleId, main.getStyleDefinitionsPart().getStyleById(styleId));
			// the package's resolver and style tree are now over its own part
			assertTrue(main.getPropertyResolver() != reading);
			assertEquals(main.getPropertyResolver(), main.getPropertyResolverAddingNothing());
			assertNotNull(main.getPropertyResolver().getStyle(styleId));
			assertTrue("the style tree built over the styles held apart is made again", main.getStyleTree() != treeBefore);
			assertTrue(main.getStyleTree() == main.getStyleTree());
			// a second activation through the resolver from before still lands in the package
			assertTrue(reading.activateStyle("Subtitle"));
			assertNotNull(main.getStyleDefinitionsPart().getStyleById("Subtitle"));

			ByteArrayOutputStream saved = new ByteArrayOutputStream();
			pkg.save(saved);
			WordprocessingMLPackage again = WordprocessingMLPackage.load(new java.io.ByteArrayInputStream(saved.toByteArray()));
			assertNotNull(styleId + ": saved", again.getMainDocumentPart().getStyleDefinitionsPart());
			assertNotNull(styleId + ": saved", again.getMainDocumentPart().getStyleDefinitionsPart().getStyleById(styleId));
			assertNotNull(again.getMainDocumentPart().getStyleDefinitionsPart().getStyleById("Subtitle"));
		}

		// a style of the caller's own, the same
		WordprocessingMLPackage pkg = load("wdd06-document-only");
		Style mine = (Style) org.docx4j.XmlUtils.unmarshalString("<w:style xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
				+ " w:type=\"paragraph\" w:styleId=\"Mine\"><w:name w:val=\"Mine\"/><w:pPr><w:jc w:val=\"center\"/></w:pPr></w:style>");
		assertTrue(pkg.getMainDocumentPart().getPropertyResolver().activateStyle(mine));
		assertNotNull(pkg.getMainDocumentPart().getStyleDefinitionsPart().getStyleById("Mine"));
	}

	/** An edit still gets the styles part it needs: asked for, docx4j's default one is added, and the resolver is over it */
	@Test
	public void aStylesPartAskedForIsAddedAndResolvedOver() throws Exception {
		WordprocessingMLPackage pkg = load("wdd01-nostyles");
		PropertyResolver reading = pkg.getMainDocumentPart().getPropertyResolver();
		assertEquals(24, reading.getEffectiveRPr((RPr) null, (PPr) null).getSz().getVal().intValue());
		assertNull(pkg.getMainDocumentPart().getStyleDefinitionsPart());

		pkg.getMainDocumentPart().addStyledParagraphOfText("Heading1", "A heading");
		assertNotNull("a styled paragraph needs its style in the package", pkg.getMainDocumentPart().getStyleDefinitionsPart());
		assertNotNull(pkg.getMainDocumentPart().getStyleDefinitionsPart().getStyleById("Heading1"));
		PropertyResolver over = pkg.getMainDocumentPart().getPropertyResolver();
		assertTrue("the resolver is now over the package's styles part", over != reading);
		// docx4j's default styles part states Word 365's defaults since 17.3.10, 12pt (createPackage's; Word 2010's 11pt
		// until then; CR-103 D4)
		assertEquals(24, over.getEffectiveRPr((RPr) null, (PPr) null).getSz().getVal().intValue());
	}
}
