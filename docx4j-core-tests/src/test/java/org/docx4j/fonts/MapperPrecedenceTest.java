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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.docx4j.XmlUtils;
import org.docx4j.wml.Fonts;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * The one order of precedence both mappers follow (CR-016 phase 3), and the passes that
 * run after it: the altName chain, Word's default for an unknown family, the alias for a
 * family with no bold face.
 */
public class MapperPrecedenceTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	private static final String SANS = "Liberation Sans";
	private static final String SERIF = "Liberation Serif";

	@BeforeClass
	public static void fonts() {
		new IdentityPlusMapper(); // discovery
		Assume.assumeTrue("Liberation not on the classpath", PhysicalFonts.get(SANS) != null && PhysicalFonts.get(SERIF) != null);
	}

	private static Fonts fontTable(String entries) throws Exception {
		return (Fonts) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<w:fonts xmlns:w=\"" + W + "\">" + entries + "</w:fonts>"));
	}

	private static Set<String> names(String... n) {
		return new HashSet<String>(Arrays.asList(n));
	}

	@Test
	public void theInstalledFontWinsOverTheEmbeddedOneInBothMappers() throws Exception {
		for (Mapper m : new Mapper[] { new IdentityPlusMapper(), new BestMatchingMapper() }) {
			// the document embeds a "Liberation Sans" which is really the Serif file
			m.registerRegularForm(SANS, PhysicalFonts.get(SERIF));
			m.populateFontMappings(names(SANS), fontTable(""));
			assertSame(m.getClass().getSimpleName(), PhysicalFonts.get(SANS), m.get(SANS));
		}
	}

	@Test
	public void theEmbeddedFormWhereTheMachineLacksTheFont() throws Exception {
		for (Mapper m : new Mapper[] { new IdentityPlusMapper(), new BestMatchingMapper() }) {
			m.registerBoldForm("Docx4j Embedded Only", PhysicalFonts.get(SERIF));
			m.populateFontMappings(names("Docx4j Embedded Only"), fontTable(""));
			assertSame(m.getClass().getSimpleName(), PhysicalFonts.get(SERIF), m.get("Docx4j Embedded Only"));
		}
	}

	@Test
	public void identityFaceOrderIsRegularBoldItalic() throws Exception {
		// a family with no plain face: bold before italic (until 17.2.0 italic won, and
		// upright text came out italic)
		PhysicalFonts.put("Docx4j Faceorder bold", PhysicalFonts.get(SANS));
		PhysicalFonts.put("Docx4j Faceorder italic", PhysicalFonts.get(SERIF));
		IdentityPlusMapper m = new IdentityPlusMapper();
		m.populateFontMappings(names("Docx4j Faceorder"), fontTable(""));
		assertSame(PhysicalFonts.get(SANS), m.get("Docx4j Faceorder"));
	}

	@Test
	public void altNameChain() throws Exception {
		IdentityPlusMapper m = new IdentityPlusMapper();
		Fonts table = fontTable(
				"<w:font w:name=\"Docx4j Alt A\"><w:altName w:val=\"Docx4j Alt B\"/></w:font>"
				+ "<w:font w:name=\"Docx4j Alt B\"><w:altName w:val=\"" + SERIF + "\"/></w:font>"
				+ "<w:font w:name=\"Docx4j Alt Loop\"><w:altName w:val=\"Docx4j Alt Loop\"/></w:font>");
		m.populateFontMappings(names("Docx4j Alt A", "Docx4j Alt Loop"), table);
		m.addAltNameSubstitutes(names("Docx4j Alt A", "Docx4j Alt Loop"), table);
		assertSame("two hops", PhysicalFonts.get(SERIF), m.get("Docx4j Alt A"));
		assertNull("a cycle resolves to nothing", m.get("Docx4j Alt Loop"));
	}

	@Test
	public void wordsDefaultForAnUnknownFamily() throws Exception {
		Fonts table = fontTable(
				"<w:font w:name=\"Docx4j Probe B\"><w:panose1 w:val=\"020B0604020202020204\"/><w:charset w:val=\"00\"/><w:family w:val=\"swiss\"/></w:font>"
				+ "<w:font w:name=\"Docx4j Probe C\"><w:charset w:val=\"00\"/><w:family w:val=\"roman\"/></w:font>"
				+ "<w:font w:name=\"Docx4j Probe E\"><w:altName w:val=\"Docx4j Probe X\"/><w:charset w:val=\"00\"/></w:font>"
				+ "<w:font w:name=\"Docx4j Probe F\"><w:altName w:val=\"Docx4j Probe Y\"/></w:font>"
				+ "<w:font w:name=\"Docx4j Probe Y\"><w:family w:val=\"swiss\"/></w:font>"
				+ "<w:font w:name=\"Docx4j Probe M\"><w:family w:val=\"modern\"/></w:font>");
		Map<String, Fonts.Font> t = Mapper.fontTable(table);
		// the golden fonts-unresolvable: (a) no entry Cambria, (b) swiss Calibri (panose
		// unread), (c) roman Cambria, (e) an entry without a family Calibri, (f) the
		// altName's family
		assertEquals("Cambria", Mapper.wordDefaultFor("Docx4j Probe A", t));
		assertEquals("Calibri", Mapper.wordDefaultFor("Docx4j Probe B", t));
		assertEquals("Cambria", Mapper.wordDefaultFor("Docx4j Probe C", t));
		assertEquals("Calibri", Mapper.wordDefaultFor("Docx4j Probe E", t));
		assertEquals("Calibri", Mapper.wordDefaultFor("Docx4j Probe F", t));
		// a modern family is Calibri like any family but roman (17.3.9, round fonts3)
		assertEquals("Calibri", Mapper.wordDefaultFor("Docx4j Probe M", t));

		assertTrue(Mapper.isKnownFamily("Arial"));
		assertTrue(Mapper.isKnownFamily("Calibri Light"));
		assertTrue(Mapper.isKnownFamily("Trebuchet MS"));
		assertFalse(Mapper.isKnownFamily("Docx4j Probe B"));

		// through the mapper: the unknown family gets what Calibri / Cambria map to
		IdentityPlusMapper m = new IdentityPlusMapper();
		m.put("Calibri", PhysicalFonts.get(SANS));
		m.put("Cambria", PhysicalFonts.get(SERIF));
		Set<String> names = names("Docx4j Probe A", "Docx4j Probe B", "Docx4j Probe C", "Docx4j Probe E", "Arial Narrow");
		m.addWordDefaultSubstitutes(names, table);
		assertSame(PhysicalFonts.get(SERIF), m.get("Docx4j Probe A"));
		assertSame(PhysicalFonts.get(SANS), m.get("Docx4j Probe B"));
		assertSame(PhysicalFonts.get(SERIF), m.get("Docx4j Probe C"));
		assertSame(PhysicalFonts.get(SANS), m.get("Docx4j Probe E"));
		assertNull("a known family is not Word-defaulted", m.get("Arial Narrow"));
		// and the line box is the face Word uses.  The alias is this mapper's since
		// 17.2.0, so it is asked for through it; RunFontSelector resolves it before any
		// name reaches WordLineMetrics (see DocumentAliasScopeTest).
		assertEquals("Cambria", m.lineMetricsFamily("Docx4j Probe A"));
		assertEquals(WordLineMetrics.get("Cambria", null).lineHeightFactor(),
				WordLineMetrics.get(m.lineMetricsFamily("Docx4j Probe A"), null).lineHeightFactor(), 0.0001);
	}

	/**
	 * Word for Mac's face for an absent font, by its fontTable entry (round fonts3, Word for Mac 16.115.3,
	 * probes fa01..fa33 and fp01..fp33, the same under an Aptos, a Calibri and a Georgia document default):
	 * Cambria for {@code w:family="roman"} and for a name with no entry, Calibri for everything else.
	 * {@code w:pitch} and {@code w:panose1} change nothing, so a modern entry of fixed pitch is Calibri - the
	 * bench document's "FS Jack" (convert_1000 c28aafcf60: modern, variable) and the one 7b5801076 had kept
	 * in Courier New alike.  Word for Windows' answer for modern + fixed is unmeasured.
	 */
	private static final String[][] WORD_FOR_MAC_FACE = {
		// name, the entry's children, the face Word for Mac drew
		{ "Qzxa01", "<w:family w:val=\"roman\"/><w:pitch w:val=\"fixed\"/>", "Cambria" },
		{ "Qzxa02", "<w:family w:val=\"roman\"/><w:pitch w:val=\"variable\"/>", "Cambria" },
		{ "Qzxa04", "<w:family w:val=\"roman\"/>", "Cambria" },
		{ "Qzxa05", "<w:family w:val=\"swiss\"/><w:pitch w:val=\"fixed\"/>", "Calibri" },
		{ "Qzxa06", "<w:family w:val=\"swiss\"/><w:pitch w:val=\"variable\"/>", "Calibri" },
		{ "Qzxa09", "<w:family w:val=\"modern\"/><w:pitch w:val=\"fixed\"/>", "Calibri" },
		{ "Qzxa10", "<w:family w:val=\"modern\"/><w:pitch w:val=\"variable\"/>", "Calibri" },
		{ "Qzxa11", "<w:family w:val=\"modern\"/><w:pitch w:val=\"default\"/>", "Calibri" },
		{ "Qzxa12", "<w:family w:val=\"modern\"/>", "Calibri" },
		{ "Qzxa13", "<w:family w:val=\"script\"/><w:pitch w:val=\"fixed\"/>", "Calibri" },
		{ "Qzxa17", "<w:family w:val=\"decorative\"/><w:pitch w:val=\"fixed\"/>", "Calibri" },
		{ "Qzxa21", "<w:family w:val=\"auto\"/><w:pitch w:val=\"fixed\"/>", "Calibri" },
		{ "Qzxa25", "<w:pitch w:val=\"fixed\"/>", "Calibri" },
		{ "Qzxa28", "", "Calibri" },
		// panose: Courier New's under family auto (fp03), Arial's under modern + fixed (fp25), Courier
		// New's under modern + variable (fp26), Times New Roman's with no family (fp28)
		{ "Qzxp03", "<w:panose1 w:val=\"02070309020205020404\"/><w:family w:val=\"auto\"/><w:pitch w:val=\"variable\"/>", "Calibri" },
		{ "Qzxp25", "<w:panose1 w:val=\"020B0604020202020204\"/><w:family w:val=\"modern\"/><w:pitch w:val=\"fixed\"/>", "Calibri" },
		{ "Qzxp26", "<w:panose1 w:val=\"02070309020205020404\"/><w:family w:val=\"modern\"/><w:pitch w:val=\"variable\"/>", "Calibri" },
		{ "Qzxp28", "<w:panose1 w:val=\"02020603050405020304\"/>", "Calibri" },
		// the bench's FS Jack entry
		{ "Qzx FS Jack", "<w:panose1 w:val=\"02000503000000020004\"/><w:family w:val=\"modern\"/><w:notTrueType/><w:pitch w:val=\"variable\"/>", "Calibri" },
	};

	/** Names with no fontTable entry, which Word for Mac drew in Cambria (fa29..fa33): a plain one, ones
	 *  with a class word in them, and a CSS list (bench d9cd734a9d). */
	private static final String[] WORD_FOR_MAC_CAMBRIA_WITHOUT_ENTRY = {
		"Qzxa29", "Qzxa Sans", "Qzxa Serif", "Qzxa Mono", "\"Calibri\", Arial, sans-serif" };

	@Test
	public void anAbsentFaceIsCambriaOrCalibriByItsFamilyAlone() throws Exception {
		StringBuilder xml = new StringBuilder();
		for (String[] row : WORD_FOR_MAC_FACE) {
			xml.append("<w:font w:name=\"").append(row[0]).append("\">").append(row[1]).append("</w:font>");
		}
		Fonts table = fontTable(xml.toString());
		Map<String, Fonts.Font> t = Mapper.fontTable(table);
		for (String[] row : WORD_FOR_MAC_FACE) {
			assertEquals(row[0] + " " + row[1], row[2], Mapper.wordDefaultFor(row[0], t));
		}
		for (String name : WORD_FOR_MAC_CAMBRIA_WITHOUT_ENTRY) {
			assertEquals(name, "Cambria", Mapper.wordDefaultFor(name, t));
			// and the passes before Word's default leave such a name to it: until 17.3.9 "Mono" as a word
			// made the name a monospaced face's (Cousine), and the "calibri" in the list a sans one's
			assertFalse(name, Mapper.isKnownFamily(name));
			assertNull(name, FontFallback.selectByClass(name));
		}
		// an installed face's class is still read from such a word
		assertEquals(FontFallback.FontClass.MONO, FontFallback.classOf("Liberation Mono"));

		// through the mapper: Calibri's face and line box for modern + fixed, Cambria's for the list
		IdentityPlusMapper m = new IdentityPlusMapper();
		m.put("Calibri", PhysicalFonts.get(SANS));
		m.put("Cambria", PhysicalFonts.get(SERIF));
		String list = "\"Calibri\", Arial, sans-serif";
		m.addClassBasedSubstitutes(names("Qzxa09", "Qzxa Mono", list));
		m.addWordDefaultSubstitutes(names("Qzxa09", "Qzxa Mono", list), table);
		assertSame(PhysicalFonts.get(SANS), m.get("Qzxa09"));
		assertSame(PhysicalFonts.get(SERIF), m.get("Qzxa Mono"));
		assertSame(PhysicalFonts.get(SERIF), m.get(list));
		assertEquals("Calibri", m.lineMetricsFamily("Qzxa09"));
		assertEquals("Cambria", m.lineMetricsFamily(list));
	}

	/**
	 * A family whose class can only be <em>guessed</em> from its name - one which merely
	 * has "Sans" or "Serif" somewhere in it - is Word-defaulted, because the passes before
	 * that one will not act on such a guess either.
	 *
	 * <p>Until 17.2.0 the guard asked {@link FontFallback#classOf}, which does make the
	 * guess, while the class pass asks {@code substitutionClass}, which does not: a font
	 * the two disagreed about fell between them and was left with no face at all - drawn
	 * in the document default's serif, with the document default's line box. Measured on a
	 * corpus document whose Normal style is such a corporate face: 9276 glyphs of it, and
	 * Word drew that document in Calibri.</p>
	 */
	@Test
	public void aNameWhoseClassIsOnlyAGuessIsWordDefaulted() throws Exception {
		assertNull("the class pass has nothing for such a name",
				FontFallback.selectByClass("Docx4j Probe Sans Light"));
		assertFalse("so this pass must not stand back from it",
				Mapper.isKnownFamily("Docx4j Probe Sans Light"));

		Fonts table = fontTable("<w:font w:name=\"Docx4j Probe Sans Light\">"
				+ "<w:panose1 w:val=\"020B0300040303060204\"/><w:family w:val=\"swiss\"/>"
				+ "<w:pitch w:val=\"variable\"/></w:font>");
		Set<String> names = names("Docx4j Probe Sans Light");

		IdentityPlusMapper m = new IdentityPlusMapper();
		m.getFontMappings().clear();
		m.put("Calibri", PhysicalFonts.get(SANS));
		m.addClassBasedSubstitutes(names);
		assertNull("nothing from the class pass", m.get("Docx4j Probe Sans Light"));

		m.addWordDefaultSubstitutes(names, table);
		assertSame("w:family swiss is Calibri", PhysicalFonts.get(SANS),
				m.get("Docx4j Probe Sans Light"));
		assertEquals("and the line box is Calibri's, as Word's is",
				"Calibri", m.lineMetricsFamily("Docx4j Probe Sans Light"));

		// the families deliberately left to the document default are still left there
		assertTrue("a condensed family", Mapper.isKnownFamily("Docx4j Probe Sans Narrow"));
		assertTrue("a PostScript name", Mapper.isKnownFamily("Docx4jProbeSans-Light"));
	}

	@Test
	public void aFamilyWithNoBoldFace() throws Exception {
		assertTrue(Mapper.hasBoldFace("Calibri"));
		assertTrue(Mapper.hasBoldFace("Arial"));
		assertFalse("a weight-named family", Mapper.hasBoldFace("Calibri Light"));
		assertFalse(Mapper.hasBoldFace("Segoe UI Semibold"));
		assertFalse("the registry entry has no bold child", Mapper.hasBoldFace("Arial Black"));
		assertTrue(Mapper.hasBoldFace("Some Unknown Family"));

		IdentityPlusMapper m = new IdentityPlusMapper();
		m.put("Calibri Light", PhysicalFonts.get(SANS));
		m.put("Calibri", PhysicalFonts.get(SANS));
		Assume.assumeTrue("Liberation Sans Bold not installed", PhysicalFonts.getBoldForm(PhysicalFonts.get(SANS)) != null);
		m.addNoBoldFaceAliases(names("Calibri Light", "Calibri"));
		PhysicalFont alias = m.get("Calibri Light");
		assertTrue(alias.isNoBoldFace());
		assertEquals(SANS + PhysicalFont.NOBOLD_SUFFIX, alias.getName());
		assertNull("FOP is to synthesise the bold", PhysicalFonts.getBoldForm(alias));
		assertNull(PhysicalFonts.getBoldItalicForm(alias));
		assertSame("the alias's name resolves to the file's own entry", PhysicalFonts.get(SANS), PhysicalFonts.get(alias.getName()));
		// the FO layer stacks its suffixes ("+nobold+noliga"); every one is stripped (found
		// on the corpus: two Sylfaen documents lost their line boxes to the double suffix)
		assertSame(PhysicalFonts.get(SANS), PhysicalFonts.get(alias.getName() + RunFontSelector.NOLIGA_SUFFIX));
		assertSame(PhysicalFonts.get(SANS), PhysicalFonts.get(alias.getName() + RunFontSelector.KERNED_SUFFIX));
		assertSame("Calibri keeps its real bold", PhysicalFonts.get(SANS), m.get("Calibri"));
		assertFalse(m.get("Calibri").isNoBoldFace());
	}

	/**
	 * The alias keeps its family's italic.  Word draws an italic Calibri Light run in Calibri
	 * Light Italic; the alias, looked up under its own name in the Microsoft fonts registry,
	 * had no italic, so FOP drew the run upright and wider (corpus document 2065).  Of the 440
	 * families with an italic in the fidelity harness's font set, 22 lost it so, Calibri Light,
	 * Cambria, Georgia and Verdana among them.  Every installed family is checked.
	 * @since 17.3.1
	 */
	@Test
	public void theNoBoldAliasKeepsItsFamilysItalic() throws Exception {
		java.util.List<String> lost = new java.util.ArrayList<String>();
		for (PhysicalFont pf : new java.util.ArrayList<PhysicalFont>(PhysicalFonts.getPhysicalFonts().values())) {
			if (pf.isNoBoldFace()) continue;
			PhysicalFont italic = PhysicalFonts.getItalicForm(pf);
			if (italic == null) continue;
			PhysicalFont aliasItalic = PhysicalFonts.getItalicForm(pf.noBoldFaceAlias());
			if (aliasItalic == null || !java.util.Objects.equals(italic.getEmbeddedURI(), aliasItalic.getEmbeddedURI())) {
				lost.add(pf.getName());
			}
		}
		assertTrue("aliases without their family's italic: " + lost, lost.isEmpty());
	}

	/**
	 * A document font with no bold face of its own gets the alias even where the
	 * substitute has no bold sibling to withhold (CR-017 phase 5).  FOP synthesises the
	 * bold either way - a family with no bold face takes the simulate-style branch of the
	 * configuration - but without the alias the decision reported the physical font's own
	 * face as the bold, where nothing of the kind is on the page.  Segoe UI Light drawn
	 * in Selawik Light is the case that showed it: Selawik Light, unlike Source Sans 3,
	 * has no bold face at all.
	 */
	@Test
	public void aFamilyWithNoBoldFaceMappedToAFaceWithNoBoldSibling() throws Exception {

		PhysicalFont lonely = null;
		for (PhysicalFont pf : PhysicalFonts.getPhysicalFonts().values()) {
			if (pf==null || pf.isNoBoldFace() || pf.getEmbeddedURI()==null) continue;
			if (PhysicalFonts.getBoldForm(pf)==null) { lonely = pf; break; }
		}
		Assume.assumeTrue("no installed face without a bold sibling", lonely != null);

		IdentityPlusMapper m = new IdentityPlusMapper();
		m.put("Calibri Light", lonely);
		// as a mapping pass would, so that there is a decision for the alias to show in
		m.decide("Calibri Light", FontDecision.Source.MEASURED_STAND_IN, null, null);
		m.addNoBoldFaceAliases(names("Calibri Light"));

		PhysicalFont alias = m.get("Calibri Light");
		assertTrue("no alias for " + lonely.getName(), alias.isNoBoldFace());
		assertEquals(lonely.getName() + PhysicalFont.NOBOLD_SUFFIX, alias.getName());
		assertNull("FOP is to synthesise the bold", m.getBoldForm("Calibri Light", alias));
		assertSame("the alias is the same file", lonely, PhysicalFonts.get(alias.getName()));
		assertEquals("the decision says the bold is synthetic", Mapper.SYNTHETIC,
				m.getDecision("Calibri Light").getBoldFace());
	}

	/**
	 * An alias a document registered (its altName, or the Word default it was mapped to)
	 * must not make that family "known": that would have the Word-default pass skipped and
	 * the font left unmapped (found by the CR-016 phase 4 gate).  Since 17.2.0 the alias
	 * is the Mapper's, so it cannot reach another document at all; the assertion that it
	 * does not make the family known stands for this one.
	 */
	@Test
	public void anAliasDoesNotMakeAFamilyKnown() {
		String family = "Zqxjk Nonesuch"; // no class word in the name (the heuristic would know "Sans")
		assertFalse(Mapper.isKnownFamily(family));
		Mapper m = new IdentityPlusMapper();
		m.registerLineMetricsAlias(family, "Calibri");
		assertEquals("Calibri", m.lineMetricsFamily(family));
		assertTrue("the line box is the alias's",
				WordLineMetrics.hasTableEntry(m.lineMetricsFamily(family)));
		assertFalse("but the family is still one Word could not find", Mapper.isKnownFamily(family));
		assertFalse("and it is not the table's own", WordLineMetrics.hasTableEntry(family));
	}

	/**
	 * A font Word could not find is substituted whole, its w:b in the substitute's real
	 * bold, so the no-bold alias (for a weight-word family Word has) does not apply to a
	 * Word-defaulted font (the phase 4 gate: "EnBW DIN Pro Light", Calibri Bold in Word).
	 */
	@Test
	public void aWordDefaultedFontKeepsTheSubstitutesBold() throws Exception {
		Assume.assumeTrue("no bold face for " + SANS, PhysicalFonts.getBoldForm(PhysicalFonts.get(SANS)) != null);
		Mapper m = new IdentityPlusMapper();
		m.getFontMappings().clear();
		m.put("Calibri", PhysicalFonts.get(SANS));
		Fonts table = fontTable("<w:font w:name=\"Docx4j Probe Light\"><w:family w:val=\"swiss\"/></w:font>");
		Set<String> names = names("Docx4j Probe Light");
		m.addWordDefaultSubstitutes(names, table);
		assertSame(PhysicalFonts.get(SANS), m.get("Docx4j Probe Light"));
		m.addNoBoldFaceAliases(names);
		assertFalse("Word substitutes Calibri whole, bold face included", m.get("Docx4j Probe Light").isNoBoldFace());
	}
}
