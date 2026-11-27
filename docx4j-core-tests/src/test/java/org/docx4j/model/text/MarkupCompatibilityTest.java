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
package org.docx4j.model.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.io.StringWriter;
import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.TextUtils;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.McPurpose;
import org.docx4j.jaxb.McSelection;
import org.docx4j.mce.AlternateContent;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.P;
import org.junit.Test;

/**
 * Markup compatibility for text (WD section 3; CR-046 section 2.2): {@link McPurpose#TEXT} over the
 * published understood set, matched by URI.
 */
public class MarkupCompatibilityTest {

	private static final String W14 = "http://schemas.microsoft.com/office/word/2010/wordml";

	private static String ac(String attrs, String branches) {
		return "<w:p><w:r><w:t xml:space=\"preserve\">Before </w:t></w:r><mc:AlternateContent" + attrs + ">" + branches + "</mc:AlternateContent></w:p>";
	}

	private static String choice(String requires, String text) {
		return "<mc:Choice Requires=\"" + requires + "\"><w:r><w:t>" + text + "</w:t></w:r></mc:Choice>";
	}

	private static String fallback(String text) {
		return "<mc:Fallback><w:r><w:t>" + text + "</w:t></w:r></mc:Fallback>";
	}

	private static String text(WordprocessingMLPackage pkg) {
		return PlainText.of(Texts.of(pkg, new TextOptions()));
	}

	private static AlternateContent firstAc(WordprocessingMLPackage pkg) {
		P p = (P) pkg.getMainDocumentPart().getContent().get(0);
		for (Object o : p.getContent()) {
			Object v = o instanceof JAXBElement ? ((JAXBElement<?>) o).getValue() : o;
			if (v instanceof AlternateContent) return (AlternateContent) v;
		}
		throw new AssertionError("no mc:AlternateContent");
	}

	/** REQ-301, REQ-302: one branch, the first Choice understood; the Fallback otherwise. */
	@Test
	public void firstUnderstoodChoiceElseFallback() throws Exception {
		WordprocessingMLPackage pkg = MiniDocx.body(ac(" xmlns:zz=\"urn:zz\"",
				choice("zz", "UNKNOWN") + choice("w14", "FIRST") + choice("wps", "SECOND") + fallback("FALLBACK"))).load();
		assertEquals("Before FIRST\n", text(pkg));
		pkg = MiniDocx.body(ac(" xmlns:zz=\"urn:zz\"", choice("zz", "UNKNOWN") + fallback("FALLBACK"))).load();
		assertEquals("Before FALLBACK\n", text(pkg));
		// every prefix must be understood
		pkg = MiniDocx.body(ac(" xmlns:zz=\"urn:zz\"", choice("w14 zz", "BOTH") + fallback("FALLBACK"))).load();
		assertEquals("Before FALLBACK\n", text(pkg));
	}

	/** REQ-303: by URI, through the declarations in force at the element, recorded at load. */
	@Test
	public void requiresMatchedByUri() throws Exception {
		WordprocessingMLPackage pkg = MiniDocx.body(ac(" xmlns:wordml2010=\"" + W14 + "\"", choice("wordml2010", "REBOUND") + fallback("FALLBACK"))).load();
		assertEquals("Before REBOUND\n", text(pkg));
		AlternateContent.Choice loaded = firstAc(pkg).getChoice().get(0);
		assertEquals(Arrays.asList(W14), McSelection.requiresNamespaces(loaded));
		// a w14 prefix bound to another namespace is not w14
		pkg = MiniDocx.body(ac(" xmlns:w14=\"urn:not-w14\"", choice("w14", "IMPOSTOR") + fallback("FALLBACK"))).load();
		assertEquals("Before FALLBACK\n", text(pkg));
		// with no declarations to ask (a Choice built in code), the conventional prefix table, as REQ-303 permits
		AlternateContent.Choice built = new AlternateContent.Choice();
		built.setRequires("wordml2010");
		assertEquals(Arrays.asList((String) null), McSelection.requiresNamespaces(built));
		assertFalse(McSelection.understands(built));
		built.setRequires("w14");
		assertTrue(McSelection.understands(built));
	}

	/** REQ-304: an empty or whitespace-only Requires is not understood. */
	@Test
	public void emptyRequiresNotUnderstood() throws Exception {
		WordprocessingMLPackage pkg = MiniDocx.body(ac("", choice("", "EMPTY") + choice("   ", "BLANK") + fallback("FALLBACK"))).load();
		assertEquals("Before FALLBACK\n", text(pkg));
		AlternateContent.Choice built = new AlternateContent.Choice();
		built.setRequires(" ");
		assertTrue(McSelection.requiresNamespaces(built).isEmpty());
		assertFalse(McSelection.understands(built));
	}

	/** REQ-305 at block level in word mode: the element is taken out, as Word's save leaves it out, recorded, and still warned of. */
	@Test
	public void nothingSelectedIsTakenOutAtBlockLevel() throws Exception {
		String hidden = "<mc:AlternateContent xmlns:zz=\"urn:zz\"><mc:Choice Requires=\"zz\"><w:p><w:r><w:t>HIDDEN</w:t></w:r></w:p></mc:Choice></mc:AlternateContent>";
		WordprocessingMLPackage pkg = MiniDocx.body("<w:p><w:r><w:t>Before</w:t></w:r></w:p>" + hidden + "<w:p><w:r><w:t>After</w:t></w:r></w:p>").load();
		assertEquals("Before\nAfter\n", text(pkg));
		assertEquals(2, pkg.getMainDocumentPart().getContent().size());
		assertFalse(XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false).contains("HIDDEN"));
		assertEquals(1, pkg.getMainDocumentPart().getResolvedAlternateContent().size());
		assertNull(pkg.getMainDocumentPart().getResolvedAlternateContent().get(0).getBranch());
		List<TextWarning> warnings = Texts.of(pkg, new TextOptions()).warnings();
		assertEquals(warnings.toString(), 1, warnings.size());
		assertEquals(TextWarning.MCE_NOTHING_SELECTED, warnings.get(0).getKind());
		assertEquals("body/1", warnings.get(0).getAddress());
		assertEquals("urn:zz", warnings.get(0).getDetail());
		// a body it left empty: nothing there to find it by, so no address, and the warning stands
		pkg = MiniDocx.body(hidden).load();
		warnings = Texts.of(pkg, new TextOptions()).warnings();
		assertEquals(warnings.toString(), 1, warnings.size());
		assertEquals(TextWarning.MCE_NOTHING_SELECTED, warnings.get(0).getKind());
		assertNull(warnings.get(0).getAddress());
		assertEquals("/word/document.xml", warnings.get(0).getSelector());
		assertTrue(Texts.of(pkg, new TextOptions().warnings(false)).warnings().isEmpty());
	}

	/**
	 * In run properties, a Choice Word understands, else nothing (no Fallback): until 17.3.7 the stylesheet resolved
	 * it, the schema not admitting it there; now the schema does, and the load resolves it as Word reads it (CR-091,
	 * McRunPropertiesTest).
	 */
	@Test
	public void notAdmittedTakesAChoiceWordUnderstandsElseNothing() throws Exception {
		String run = "<w:p><w:r><w:rPr><mc:AlternateContent%s><mc:Choice Requires=\"%s\"><w:b/></mc:Choice></mc:AlternateContent></w:rPr><w:t>X</w:t></w:r></w:p>";
		WordprocessingMLPackage pkg = MiniDocx.body(String.format(run, "", "w14")).load();
		assertNotNull(firstRun(pkg).getRPr().getB());
		pkg = MiniDocx.body(String.format(run, " xmlns:zz=\"urn:zz\"", "zz")).load();
		assertTrue(firstRun(pkg).getRPr() == null || firstRun(pkg).getRPr().getB() == null);
	}

	private static org.docx4j.wml.R firstRun(WordprocessingMLPackage pkg) {
		P p = (P) pkg.getMainDocumentPart().getContent().get(0);
		return (org.docx4j.wml.R) XmlUtils.unwrap(p.getContent().get(0));
	}

	/** REQ-306: a namespace Word was measured to understand, in the published set, takes its Choice over the Fallback, by URI. */
	@Test
	public void namespacesWordUnderstandsTakeTheChoice() throws Exception {
		String[][] measured = {
				{ "wpi", "http://schemas.microsoft.com/office/word/2010/wordprocessingInk" },
				{ "oel", "http://schemas.microsoft.com/office/2019/extlst" },
				{ "cx3", "http://schemas.microsoft.com/office/drawing/2016/5/9/chartex" },
				{ "cx4", "http://schemas.microsoft.com/office/drawing/2016/5/10/chartex" },
				{ "cx6", "http://schemas.microsoft.com/office/drawing/2016/5/12/chartex" },
				{ "cx7", "http://schemas.microsoft.com/office/drawing/2016/5/13/chartex" },
				{ "c16r2", "http://schemas.microsoft.com/office/drawing/2015/06/chart" },
				{ "ax", "http://schemas.microsoft.com/office/2006/activeX" },
				{ "xsi", "http://www.w3.org/2001/XMLSchema-instance" } };
		for (String[] ns : measured) {
			assertTrue(ns[0], McSelection.understoodNamespaces().contains(ns[1]));
			WordprocessingMLPackage pkg = MiniDocx.body(ac(" xmlns:" + ns[0] + "=\"" + ns[1] + "\"", choice(ns[0], "CHOICE") + fallback("FALLBACK"))).load();
			assertEquals(ns[0], "Before CHOICE\n", text(pkg));
			AlternateContent ac = firstAc(pkg);
			assertTrue(ns[0], McSelection.selectedBranch(McPurpose.DRAW, ac) == ac.getFallback()); // drawing keeps its own rule
		}
		// measured as ones Word doesn't understand, cx5 and cx8 though it declares them on its roots: the Fallback
		for (String uri : new String[] { "http://schemas.microsoft.com/office/drawing/2016/5/11/chartex", "http://schemas.microsoft.com/office/drawing/2016/5/14/chartex",
				"http://schemas.microsoft.com/office/mac/office/2008/main", "http://schemas.microsoft.com/office/word/2006/arto", "http://purl.org/dc/dcmitype/",
				// and three of the 13 a reader can traverse in their own parts
				"http://purl.org/dc/elements/1.1/", "urn:schemas-microsoft-com:office:excel", "http://schemas.openxmlformats.org/officeDocument/2006/extended-properties" }) {
			assertFalse(uri, McSelection.understoodNamespaces().contains(uri));
			assertEquals(uri, "Before FALLBACK\n", text(MiniDocx.body(ac(" xmlns:qq=\"" + uri + "\"", choice("qq", "CHOICE") + fallback("FALLBACK"))).load()));
		}
		// a different prefix for the same namespace is the same namespace, and the same prefix for another isn't (REQ-303)
		WordprocessingMLPackage pkg = MiniDocx.body(ac(" xmlns:qq=\"" + measured[0][1] + "\"", choice("qq", "CHOICE") + fallback("FALLBACK"))).load();
		assertEquals("Before CHOICE\n", text(pkg));
		pkg = MiniDocx.body(ac(" xmlns:wpi=\"urn:zz\"", choice("wpi", "CHOICE") + fallback("FALLBACK"))).load();
		assertEquals("Before FALLBACK\n", text(pkg));
	}

	/** REQ-305: Choices only, none understood: nothing is selected, for text or drawing, and the element is kept whole at load. */
	@Test
	public void choicesOnlyNoneUnderstoodSelectNothing() throws Exception {
		WordprocessingMLPackage pkg = MiniDocx.body(ac(" xmlns:zz=\"urn:zz\" xmlns:yy=\"urn:yy\"", choice("zz", "FIRST") + choice("yy", "SECOND"))).load();
		assertEquals("Before \n", text(pkg));
		AlternateContent kept = firstAc(pkg);
		assertEquals(2, kept.getChoice().size());
		assertNull(kept.getFallback());
		assertNull(McSelection.selectedBranch(McPurpose.TEXT, kept));
		assertNull(McSelection.selectedBranch(McPurpose.DRAW, kept));
		assertTrue(McSelection.select(McPurpose.TEXT, kept).isEmpty());
		StringWriter legacy = new StringWriter();
		TextUtils.extractText(pkg.getMainDocumentPart().getJaxbElement(), legacy);
		assertFalse(legacy.toString(), legacy.toString().contains("FIRST") || legacy.toString().contains("SECOND"));
		// mce.nothing_selected: the part's name, and what was required
		List<TextWarning> warnings = Texts.of(pkg, new TextOptions()).warnings();
		assertEquals(warnings.toString(), 1, warnings.size());
		TextWarning w = warnings.get(0);
		assertEquals(TextWarning.MCE_NOTHING_SELECTED, w.getKind());
		assertEquals("body/0", w.getAddress());
		assertEquals("/word/document.xml", w.getSelector());
		assertEquals("urn:zz urn:yy", w.getDetail());
		assertTrue(Texts.of(pkg, new TextOptions().warnings(false)).warnings().isEmpty());
		// an element named twice over asks once, and a prefix that binds to nothing leaves the detail empty
		pkg = MiniDocx.body(ac(" xmlns:zz=\"urn:zz\"", choice("zz", "FIRST") + choice("zz", "SECOND"))).load();
		assertEquals("urn:zz", Texts.of(pkg, new TextOptions()).warnings().get(0).getDetail());
		// a Choice Word understands, after one it doesn't, is read and drawn: Word's own boxes come this way
		pkg = MiniDocx.body(ac(" xmlns:zz=\"urn:zz\"", choice("zz", "UNKNOWN") + choice("w14", "KNOWN"))).load();
		assertEquals("Before KNOWN\n", text(pkg));
		kept = firstAc(pkg);
		assertTrue(McSelection.selectedBranch(McPurpose.DRAW, kept) == kept.getChoice().get(1));
		for (TextWarning other : Texts.of(pkg, new TextOptions()).warnings()) assertFalse(TextWarning.MCE_NOTHING_SELECTED.equals(other.getKind()));
		legacy = new StringWriter();
		TextUtils.extractText(pkg.getMainDocumentPart().getJaxbElement(), legacy);
		assertTrue(legacy.toString(), legacy.toString().contains("KNOWN") && !legacy.toString().contains("UNKNOWN"));
	}

	/** REQ-307: both branches hold text and differ: a warning at the address, naming the branch, and no text (REQ-802). */
	@Test
	public void branchesDiffer() throws Exception {
		WordprocessingMLPackage pkg = MiniDocx.body(ac("", choice("w14", "CHOICE_TEXT") + fallback("FALLBACK_TEXT"))).load();
		List<TextWarning> warnings = Texts.of(pkg, new TextOptions()).warnings();
		assertEquals(1, warnings.size());
		TextWarning w = warnings.get(0);
		assertEquals(TextWarning.MCE_BRANCHES_DIFFER, w.getKind());
		assertEquals("body/0", w.getAddress());
		assertEquals("mc:Choice Requires=\"w14\"", w.getBranch());
		assertFalse(w.toString().contains("CHOICE_TEXT") || w.toString().contains("FALLBACK_TEXT"));
		// texts equal after REQ-1201's normalisation: no warning
		pkg = MiniDocx.body(ac("", choice("w14", "SAME_TEXT") + fallback("SAME TEXT"))).load();
		assertTrue(Texts.of(pkg, new TextOptions()).warnings().isEmpty());
		// a branch with no text: no warning
		pkg = MiniDocx.body(ac("", choice("w14", "ONLY") + "<mc:Fallback/>")).load();
		assertTrue(Texts.of(pkg, new TextOptions()).warnings().isEmpty());
		// warnings: false may skip the comparison
		pkg = MiniDocx.body(ac("", choice("w14", "CHOICE_TEXT") + fallback("FALLBACK_TEXT"))).load();
		assertTrue(Texts.of(pkg, new TextOptions().warnings(false)).warnings().isEmpty());
	}

	private static final String W16SE = " xmlns:w16se=\"http://schemas.microsoft.com/office/word/2015/wordml/symex\"";

	private static final String EMOJI_FONT = "<w:rFonts w:ascii=\"Segoe UI Emoji\" w:eastAsia=\"Segoe UI Emoji\" w:hAnsi=\"Segoe UI Emoji\" w:cs=\"Segoe UI Emoji\"/>";

	/** A run in Word's form for an emoji: a w16se Choice holding a w16se:symEx for each code, and a Fallback holding text. */
	private static String symExRun(String rPr, String codes, String fallback) {
		StringBuilder choice = new StringBuilder();
		for (String code : codes.split(" ", -1)) choice.append("<w16se:symEx w16se:font=\"Segoe UI Emoji\" w16se:char=\"").append(code).append("\"/>");
		return "<w:r>" + rPr + "<mc:AlternateContent><mc:Choice Requires=\"w16se\">" + choice + "</mc:Choice><mc:Fallback><w:t>"
				+ fallback + "</w:t></mc:Fallback></mc:AlternateContent></w:r>";
	}

	private static String bracketed(String run) {
		return "<w:p" + W16SE + "><w:r><w:t>[</w:t></w:r>" + run + "<w:r><w:t>]</w:t></w:r></w:p>";
	}

	/**
	 * A w16se:symEx gives the code point of its w16se:char, as a w:sym does (REQ-601). Word's own text of bridge
	 * set symex1's s03 (2026-11-28), whose Fallbacks held other text: the Choice every time, the hex in either case
	 * and with leading zeros, two in one Choice in order, a symbol font's private-use code point as it is. Until
	 * 17.3.7 the Choice was taken and gave nothing, so the emoji was lost from the text.
	 */
	@Test
	public void symExGivesItsCharacter() throws Exception {
		String[][] measured = {
				{ "1F600", "😀" },
				{ "1f600", "😀" },
				{ "0001F600", "😀" },
				{ "2764", "❤" },
				{ "1F44D 1F3FD", "👍🏽" },
				{ "F04A", "" },
				// no character: nothing (a surrogate, past 10FFFF, not hex, empty)
				{ "D800", "" },
				{ "DFFF", "" },
				{ "110000", "" },
				{ "ZZ", "" },
				{ "", "" } };
		for (String[] m : measured) {
			WordprocessingMLPackage pkg = MiniDocx.body(bracketed(symExRun("<w:rPr>" + EMOJI_FONT + "</w:rPr>", m[0], "fb"))).load();
			assertEquals(m[0], "[" + m[1] + "]\n", text(pkg));
		}
		// no w16se:char at all: nothing
		String noChar = symExRun("", "1F600", "fb").replace(" w16se:char=\"1F600\"", "");
		assertEquals("[]\n", text(MiniDocx.body(bracketed(noChar)).load()));
		// Word's own save of one (s03's): the Fallback the same character, and the run's fonts in an
		// mc:AlternateContent of their own in w:rPr, which the load resolves; the branches agree, so no warning
		String wordsRPr = "<w:rPr><mc:AlternateContent><mc:Choice Requires=\"w16se\">" + EMOJI_FONT + "</mc:Choice><mc:Fallback>"
				+ EMOJI_FONT + "</mc:Fallback></mc:AlternateContent></w:rPr>";
		WordprocessingMLPackage pkg = MiniDocx.body(bracketed(symExRun(wordsRPr, "1F600", "😀"))).load();
		assertEquals("[😀]\n", text(pkg));
		assertTrue(Texts.of(pkg, new TextOptions()).warnings().toString(), Texts.of(pkg, new TextOptions()).warnings().isEmpty());
		// a Fallback with other text differs, as any other branch with text would (REQ-307)
		pkg = MiniDocx.body(bracketed(symExRun("", "1F600", "fb"))).load();
		List<TextWarning> warnings = Texts.of(pkg, new TextOptions()).warnings();
		assertEquals(warnings.toString(), 1, warnings.size());
		assertEquals(TextWarning.MCE_BRANCHES_DIFFER, warnings.get(0).getKind());
		// drawing keeps its own rule: the Fallback, w16se not being in docx4j.jaxb.mc.preferChoice
		AlternateContent ac = null;
		for (Object o : ((org.docx4j.wml.R) XmlUtils.unwrap(((P) pkg.getMainDocumentPart().getContent().get(0)).getContent().get(1))).getContent()) {
			if (XmlUtils.unwrap(o) instanceof AlternateContent) ac = (AlternateContent) XmlUtils.unwrap(o);
		}
		assertNotNull(ac);
		assertTrue(McSelection.selectedBranch(McPurpose.DRAW, ac) == ac.getFallback());
	}

	/** Drawing keeps its own rule: the Fallback, with docx4j.jaxb.mc.preferChoice empty (CR-021). */
	@Test
	public void drawingUnchanged() throws Exception {
		WordprocessingMLPackage pkg = MiniDocx.body(ac("", choice("w14", "CHOICE") + fallback("FALLBACK"))).load();
		AlternateContent ac = firstAc(pkg);
		assertTrue(McSelection.selectedBranch(McPurpose.DRAW, ac) == ac.getFallback());
		assertTrue(McSelection.selectedBranch(ac) == ac.getFallback());
		assertTrue(McSelection.selectedBranch(McPurpose.TEXT, ac) == ac.getChoice().get(0));
		assertEquals(2, McSelection.branches(McPurpose.ALL, ac).size());
	}
}
