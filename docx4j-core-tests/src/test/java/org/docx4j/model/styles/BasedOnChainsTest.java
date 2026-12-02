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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.styles.StyleTree.AugmentedStyle;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.BoundedRun;
import org.docx4j.wml.PPr;
import org.docx4j.wml.RPr;
import org.docx4j.wml.Style;
import org.docx4j.wml.Styles;
import org.junit.After;
import org.junit.Test;

/**
 * A long w:basedOn chain as Word has it once it has loaded the styles (Word 16.0.20326, measured): followed for 23
 * levels from its root, a style which would be a level deeper based on the default style of its type instead.
 * Paragraph styles S1 to S60 (S1 based on Normal): S23 and S45 are based on Normal.  Character styles C1 to C60 (C1
 * based on nothing): C24 and C46 are based on Default Paragraph Font.  The resolved formatting, the HTML classes and
 * the answers of the walks which follow a chain all go by that, whatever the order of the styles in the part.
 */
public class BasedOnChainsTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	@After
	public void asItWas() {
		Docx4jProperties.setProperty("docx4j.openpackaging.exceptions.CyclicStylesException.throw", false);
	}

	private static String style(String type, String id, String basedOn, String pPr, String rPr) {
		return "<w:style w:type=\"" + type + "\" w:styleId=\"" + id + "\"><w:name w:val=\"" + id + "\"/>"
				+ (basedOn == null ? "" : "<w:basedOn w:val=\"" + basedOn + "\"/>")
				+ (pPr == null ? "" : "<w:pPr>" + pPr + "</w:pPr>") + (rPr == null ? "" : "<w:rPr>" + rPr + "</w:rPr>")
				+ "</w:style>";
	}

	/**
	 * S1..S60 and C1..C60, with a mark on the styles at each end of a piece: S1 bold and centred, S22 italic, S23
	 * all caps and kept with the next, S45 struck; C1 bold, C23 italic, C24 all caps, C46 struck.
	 */
	private static List<String> sixty() {
		List<String> styles = new ArrayList<String>();
		styles.add("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>");
		styles.add("<w:style w:type=\"character\" w:default=\"1\" w:styleId=\"DefaultParagraphFont\"><w:name w:val=\"Default Paragraph Font\"/></w:style>");
		for (int i = 1; i <= 60; i++) {
			String rPr = i == 1 ? "<w:b/>" : i == 22 ? "<w:i/>" : i == 23 ? "<w:caps/>" : i == 45 ? "<w:strike/>" : null;
			String pPr = i == 1 ? "<w:jc w:val=\"center\"/>" : i == 23 ? "<w:keepNext/>" : null;
			styles.add(style("paragraph", "S" + i, i == 1 ? "Normal" : "S" + (i - 1), pPr, rPr));
		}
		for (int i = 1; i <= 60; i++) {
			String rPr = i == 1 ? "<w:b/>" : i == 23 ? "<w:i/>" : i == 24 ? "<w:caps/>" : i == 46 ? "<w:strike/>" : null;
			styles.add(style("character", "C" + i, i == 1 ? null : "C" + (i - 1), null, rPr));
		}
		return styles;
	}

	private static WordprocessingMLPackage pkg(List<String> styles, String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		StringBuilder sb = new StringBuilder("<w:styles " + W + "><w:docDefaults><w:rPrDefault><w:rPr><w:sz w:val=\"22\"/></w:rPr></w:rPrDefault></w:docDefaults>");
		for (String s : styles) sb.append(s);
		pkg.getMainDocumentPart().getStyleDefinitionsPart(true).setJaxbElement((Styles) XmlUtils.unmarshalString(sb.append("</w:styles>").toString()));
		if (body != null) {
			pkg.getMainDocumentPart().setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
					"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		}
		return pkg;
	}

	private static boolean on(org.docx4j.wml.BooleanDefaultTrue b) {
		return b != null && b.isVal();
	}

	private static List<String> ids(List<Style> styles) {
		List<String> ids = new ArrayList<String>();
		for (Style s : styles) ids.add(s.getStyleId());
		return ids;
	}

	// ------------------------------------------------------------------ the sixty

	private static void assertTheSixty(List<String> styles, String order) throws Exception {
		PropertyResolver pr = pkg(styles, null).getMainDocumentPart().getPropertyResolver();

		// the effective bases, and the levels
		assertEquals(order, "Normal", pr.getEffectiveBasedOn("S1"));
		assertEquals(order, "S21", pr.getEffectiveBasedOn("S22"));
		assertEquals(order, "Normal", pr.getEffectiveBasedOn("S23"));
		assertEquals(order, "S23", pr.getEffectiveBasedOn("S24"));
		assertEquals(order, "S43", pr.getEffectiveBasedOn("S44"));
		assertEquals(order, "Normal", pr.getEffectiveBasedOn("S45"));
		assertNull(order, pr.getEffectiveBasedOn("Normal"));
		assertEquals(order, 1, pr.getBasedOnLevel("Normal"));
		assertEquals(order, 23, pr.getBasedOnLevel("S22"));
		assertEquals(order, 2, pr.getBasedOnLevel("S23"));
		assertEquals(order, 23, pr.getBasedOnLevel("S44"));
		assertEquals(order, 2, pr.getBasedOnLevel("S45"));
		for (int i = 1; i <= 60; i++) {
			if (i != 23 && i != 45 && i != 1) assertEquals(order, "S" + (i - 1), pr.getEffectiveBasedOn("S" + i));
		}

		assertNull(order, pr.getEffectiveBasedOn("C1"));
		assertEquals(order, "C22", pr.getEffectiveBasedOn("C23"));
		assertEquals(order, "DefaultParagraphFont", pr.getEffectiveBasedOn("C24"));
		assertEquals(order, "C44", pr.getEffectiveBasedOn("C45"));
		assertEquals(order, "DefaultParagraphFont", pr.getEffectiveBasedOn("C46"));
		assertEquals(order, 23, pr.getBasedOnLevel("C23"));
		assertEquals(order, 2, pr.getBasedOnLevel("C24"));
		for (int i = 2; i <= 60; i++) {
			if (i != 24 && i != 46) assertEquals(order, "C" + (i - 1), pr.getEffectiveBasedOn("C" + i));
		}
		assertEquals(order, 0, pr.getBasedOnLevel("NoSuchStyle"));
		assertNull(order, pr.getEffectiveBasedOn("NoSuchStyle"));

		// the chains: root first, never more than 23 styles
		List<String> s22 = ids(pr.ancestry("S22"));
		assertEquals(order, 23, s22.size());
		assertEquals(order, "Normal", s22.get(0));
		assertEquals(order, "S1", s22.get(1));
		assertEquals(order, Arrays.asList("Normal", "S23"), ids(pr.ancestry("S23")));
		List<String> s60 = ids(pr.ancestry("S60"));
		assertEquals(order, 17, s60.size());
		assertEquals(order, Arrays.asList("Normal", "S45", "S46"), s60.subList(0, 3));
		assertEquals(order, Arrays.asList("DefaultParagraphFont", "C24"), ids(pr.ancestry("C24")));
		assertEquals(order, 23, pr.ancestry("C23").size());

		// what is resolved: S22 has everything S1 has; S23 nothing of S1..S22; S44 reaches S23; S60 reaches S45
		RPr r = pr.getEffectiveRPr("S22");
		assertTrue(order, on(r.getB()) && on(r.getI()));
		assertEquals(order, org.docx4j.wml.JcEnumeration.CENTER, pr.getEffectivePPr("S22").getJc().getVal());
		r = pr.getEffectiveRPr("S23");
		assertFalse(order, on(r.getB()) || on(r.getI()));
		assertTrue(order, on(r.getCaps()));
		PPr p = pr.getEffectivePPr("S23");
		assertNull(order, p.getJc());
		assertTrue(order, on(p.getKeepNext()));
		r = pr.getEffectiveRPr("S44");
		assertTrue(order, on(r.getCaps()));
		assertFalse(order, on(r.getB()) || on(r.getStrike()));
		assertTrue(order, on(pr.getEffectivePPr("S44").getKeepNext()));
		r = pr.getEffectiveRPr("S45");
		assertTrue(order, on(r.getStrike()));
		assertFalse(order, on(r.getCaps()));
		assertFalse(order, on(pr.getEffectivePPr("S45").getKeepNext()));
		r = pr.getEffectiveRPr("S60");
		assertTrue(order, on(r.getStrike()));
		assertFalse(order, on(r.getCaps()) || on(r.getB()));

		// the character styles, by their chains' own formatting
		assertTrue(order, marks(pr, "C23").equals("b i"));
		assertTrue(order, marks(pr, "C24").equals("caps"));
		assertTrue(order, marks(pr, "C45").equals("caps"));
		assertTrue(order, marks(pr, "C46").equals("strike"));
		assertTrue(order, marks(pr, "C60").equals("strike"));
	}

	/** Which of bold, italic, all caps and strike the styles of a character style's chain set between them */
	private static String marks(PropertyResolver pr, String styleId) throws Exception {
		boolean b = false, i = false, caps = false, strike = false;
		for (Style s : pr.ancestry(styleId)) {
			if (s.getRPr() == null) continue;
			b |= on(s.getRPr().getB());
			i |= on(s.getRPr().getI());
			caps |= on(s.getRPr().getCaps());
			strike |= on(s.getRPr().getStrike());
		}
		return ((b ? "b " : "") + (i ? "i " : "") + (caps ? "caps " : "") + (strike ? "strike " : "")).trim();
	}

	@Test
	public void chainsOfSixtyAreCutAsWordCutsThem() throws Exception {
		assertTheSixty(sixty(), "in order");
	}

	/** The cut is counted from each chain's root, not from where a walk starts, nor by the order of the part */
	@Test
	public void theOrderOfTheStylesPartMakesNoDifference() throws Exception {
		List<String> reversed = sixty();
		Collections.reverse(reversed);
		assertTheSixty(reversed, "reversed");
		List<String> shuffled = sixty();
		Collections.shuffle(shuffled, new java.util.Random(23));
		assertTheSixty(shuffled, "shuffled");
	}

	/** Asked deepest first or shallowest first, the answers are the same: nothing depends on the order of asking */
	@Test
	public void theOrderOfAskingMakesNoDifference() throws Exception {
		PropertyResolver deepestFirst = pkg(sixty(), null).getMainDocumentPart().getPropertyResolver();
		PropertyResolver shallowestFirst = pkg(sixty(), null).getMainDocumentPart().getPropertyResolver();
		for (int i = 60; i >= 1; i--) deepestFirst.ancestry("S" + i);
		for (int i = 1; i <= 60; i++) shallowestFirst.ancestry("S" + i);
		for (int i = 1; i <= 60; i++) {
			assertEquals(ids(shallowestFirst.ancestry("S" + i)), ids(deepestFirst.ancestry("S" + i)));
		}
	}

	// ------------------------------------------------------------------ the HTML classes

	private static List<String> classes(Tree<AugmentedStyle> tree, String styleId) {
		assertNotNull(styleId, tree.get(styleId));
		return Arrays.asList(StyleTree.getHtmlClassAttributeValue(tree, tree.get(styleId)).trim().split(" "));
	}

	/** A style's classes are the styles which apply to it: its piece of the chain, the default style, the defaults */
	@Test
	public void theHtmlClassesAreTheStylesWhichApply() throws Exception {
		for (boolean reversed : new boolean[] { false, true }) {
			List<String> styles = sixty();
			if (reversed) Collections.reverse(styles);
			StringBuilder body = new StringBuilder();
			for (int i : new int[] { 60, 22, 23, 44 }) {
				body.append("<w:p><w:pPr><w:pStyle w:val=\"S" + i + "\"/></w:pPr><w:r><w:rPr><w:rStyle w:val=\"C" + i
						+ "\"/></w:rPr><w:t>text</w:t></w:r></w:p>");
			}
			StyleTree st = pkg(styles, body.toString()).getMainDocumentPart().getStyleTree();

			List<String> expected = new ArrayList<String>();
			for (int i = 60; i >= 45; i--) expected.add("S" + i);
			expected.addAll(Arrays.asList("Normal", "DocDefaults"));
			assertEquals(expected, classes(st.getParagraphStylesTree(), "S60"));
			assertEquals(Arrays.asList("S23", "Normal", "DocDefaults"), classes(st.getParagraphStylesTree(), "S23"));
			assertEquals(24, classes(st.getParagraphStylesTree(), "S22").size()); // S22..S1, Normal, the defaults
			assertEquals(24, classes(st.getParagraphStylesTree(), "S44").size()); // S44..S23, Normal, the defaults
			assertEquals("S23", classes(st.getParagraphStylesTree(), "S44").get(21));

			expected = new ArrayList<String>();
			for (int i = 60; i >= 46; i--) expected.add("C" + i);
			expected.add("DefaultParagraphFont");
			assertEquals(expected, classes(st.getCharacterStylesTree(), "C60"));
			assertEquals(23, classes(st.getCharacterStylesTree(), "C23").size()); // C23..C1
			assertEquals("C1", classes(st.getCharacterStylesTree(), "C23").get(22));
		}
	}

	// ------------------------------------------------------------------ other types; odd shapes

	/** Table and numbering styles: the same rule, by type (not measured in Word) */
	@Test
	public void tableAndNumberingStylesAreCutTheSameWay() throws Exception {
		List<String> styles = new ArrayList<String>();
		styles.add("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>");
		styles.add("<w:style w:type=\"table\" w:default=\"1\" w:styleId=\"TableNormal\"><w:name w:val=\"Normal Table\"/></w:style>");
		styles.add("<w:style w:type=\"numbering\" w:default=\"1\" w:styleId=\"NoList\"><w:name w:val=\"No List\"/></w:style>");
		for (int i = 1; i <= 30; i++) styles.add(style("table", "T" + i, i == 1 ? "TableNormal" : "T" + (i - 1), null, null));
		for (int i = 1; i <= 30; i++) styles.add(style("numbering", "N" + i, i == 1 ? null : "N" + (i - 1), null, null));
		PropertyResolver pr = pkg(styles, null).getMainDocumentPart().getPropertyResolver();
		assertEquals("T21", pr.getEffectiveBasedOn("T22"));
		assertEquals("TableNormal", pr.getEffectiveBasedOn("T23"));
		assertEquals("N22", pr.getEffectiveBasedOn("N23"));
		assertEquals("NoList", pr.getEffectiveBasedOn("N24"));
	}

	/** A style past the limit whose type's default style is below it in the same chain: it is a root */
	@Test
	public void aDefaultStyleBelowTheStyleToBeRebasedIsNoBase() throws Exception {
		List<String> styles = new ArrayList<String>();
		for (int i = 1; i <= 30; i++) styles.add(style("paragraph", "S" + i, i == 1 ? null : "S" + (i - 1), null, null));
		styles.add("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/><w:basedOn w:val=\"S30\"/></w:style>");
		PropertyResolver pr = pkg(styles, null).getMainDocumentPart().getPropertyResolver();
		assertEquals(23, pr.getBasedOnLevel("S23"));
		assertNull("it would be based on Normal, which is based on it", pr.getEffectiveBasedOn("S24"));
		assertEquals(1, pr.getBasedOnLevel("S24"));
		assertEquals("S30", pr.getEffectiveBasedOn("Normal"));
		assertEquals(8, pr.getBasedOnLevel("Normal"));
		assertEquals(8, pr.ancestry("Normal").size());
	}

	/** A style added to the part afterwards is seen: it can give a style a base it lacked */
	@Test
	public void aStyleAddedLaterIsSeen() throws Exception {
		List<String> styles = new ArrayList<String>();
		styles.add("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>");
		styles.add(style("paragraph", "Waiting", "Later", null, null));
		WordprocessingMLPackage pkg = pkg(styles, null);
		PropertyResolver pr = pkg.getMainDocumentPart().getPropertyResolver();
		assertNull("based on a style which doesn't exist: a root", pr.getEffectiveBasedOn("Waiting"));
		assertEquals(1, pr.getBasedOnLevel("Waiting"));

		pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add(
				(Style) XmlUtils.unmarshalString(style("paragraph", "Later", "Normal", null, null).replace("<w:style ", "<w:style " + W + " ")));
		assertEquals("Later", pr.getEffectiveBasedOn("Waiting"));
		assertEquals(3, pr.getBasedOnLevel("Waiting"));
		assertEquals(Arrays.asList("Normal", "Later", "Waiting"), ids(pr.ancestry("Waiting")));
	}

	// ------------------------------------------------------------------ reading changes nothing

	/**
	 * A styles part with no default character style (some producers write none) is not given one by working the
	 * chains out: not by the computation itself, over the part, nor by a numbering level's indent from its style
	 * before there is a resolver, nor by the resolver's own.  With no default to be based on, a character style
	 * past the limit is a root.
	 *
	 * <p>(MainDocumentPart.fontsInUse, getStylesInUse and with it the style tree do add that style to such a part,
	 * by a call of their own to StyleDefinitionsPart.getDefaultCharacterStyle() which is older than this rule; the
	 * chains they then follow are those of the part as they have made it.)</p>
	 */
	@Test
	public void workingTheChainsOutAddsNoStyleToAPartWithNoDefaultCharacterStyle() throws Exception {
		List<String> styles = new ArrayList<String>();
		styles.add("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>");
		styles.add(style("paragraph", "Listed", "Normal", "<w:ind w:left=\"1234\"/>", null));
		for (int i = 1; i <= 30; i++) styles.add(style("character", "C" + i, i == 1 ? null : "C" + (i - 1), null, null));

		// the computation, over the styles part, its default character style left for it to find
		WordprocessingMLPackage pkg = pkg(styles, null);
		org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart sdp = pkg.getMainDocumentPart().getStyleDefinitionsPart();
		Styles part = sdp.getJaxbElement();
		String before = XmlUtils.marshaltoString(part);
		int count = part.getStyle().size();
		BasedOnChains chains = BasedOnChains.of(part, sdp.getDefaultParagraphStyle(), null, sdp.getDefaultTableStyle());
		assertEquals("C22", chains.effectiveBase("C23"));
		assertNull("no default character style to be based on: a root", chains.effectiveBase("C24"));
		assertEquals(7, chains.chain("C30").size());
		assertEquals("after the computation", count, part.getStyle().size());
		assertEquals("after the computation", before, XmlUtils.marshaltoString(part));

		// a numbering level's indent from its style, with no resolver yet
		org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart ndp = new org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart();
		ndp.setJaxbElement((org.docx4j.wml.Numbering) XmlUtils.unmarshalString("<w:numbering " + W + ">"
				+ "<w:abstractNum w:abstractNumId=\"1\"><w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>"
				+ "<w:pStyle w:val=\"Listed\"/><w:lvlText w:val=\"%1.\"/></w:lvl></w:abstractNum>"
				+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"1\"/></w:num></w:numbering>"));
		pkg.getMainDocumentPart().addTargetPart(ndp);
		assertNull("no resolver yet", pkg.getMainDocumentPart().getPropertyResolver(false));
		org.docx4j.wml.PPrBase.Ind ind = ndp.getInd("1", "0");
		assertNotNull("the level's style's indent", ind);
		assertEquals(1234, ind.getLeft().intValue());
		assertNull("still no resolver", pkg.getMainDocumentPart().getPropertyResolver(false));
		assertEquals("after the indent lookup", count, part.getStyle().size());
		assertEquals("after the indent lookup", before, XmlUtils.marshaltoString(part));

		// the resolver's own
		PropertyResolver pr = pkg.getMainDocumentPart().getPropertyResolver();
		assertNull(pr.getEffectiveBasedOn("C24"));
		assertEquals(7, pr.ancestry("C30").size());
		assertEquals("after the resolver", count, part.getStyle().size());
		assertEquals("after the resolver", before, XmlUtils.marshaltoString(part));
	}

	// ------------------------------------------------------------------ cycles

	private static List<String> ring() {
		List<String> styles = new ArrayList<String>();
		styles.add("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>");
		styles.add(style("paragraph", "Below", "A", null, null)); // based on the ring, not in it
		styles.add(style("paragraph", "B", "C", null, null));     // the ring's first style in the part
		styles.add(style("paragraph", "C", "A", null, null));
		styles.add(style("paragraph", "A", "B", null, null));
		return styles;
	}

	/** A ring of styles is broken at its first style in the part, whichever style is asked for first */
	@Test
	public void aCycleIsBrokenAtItsFirstStyleInThePart() throws Exception {
		for (String first : new String[] { "A", "B", "C", "Below" }) {
			PropertyResolver pr = pkg(ring(), null).getMainDocumentPart().getPropertyResolver();
			pr.ancestry(first);
			assertEquals("asked for " + first + " first", Arrays.asList("B"), ids(pr.ancestry("B")));
			assertEquals(Arrays.asList("B", "A"), ids(pr.ancestry("A")));
			assertEquals(Arrays.asList("B", "A", "C"), ids(pr.ancestry("C")));
			assertEquals(Arrays.asList("B", "A", "Below"), ids(pr.ancestry("Below")));
			assertNull(pr.getEffectiveBasedOn("B"));
			assertEquals(Arrays.asList("Normal"), ids(pr.ancestry("Normal")));
		}
	}

	/** And reported as before: thrown, where the properties ask for it, for a style in the ring or based on it */
	@Test
	public void aCycleIsThrownWhereThePropertiesSaySo() throws Exception {
		WordprocessingMLPackage pkg = pkg(ring(), null);
		PropertyResolver pr = pkg.getMainDocumentPart().getPropertyResolver();
		Docx4jProperties.setProperty("docx4j.openpackaging.exceptions.CyclicStylesException.throw", true);
		for (String id : new String[] { "A", "B", "C", "Below", "A" }) {
			try {
				pr.ancestry(id);
				throw new AssertionError("no exception for " + id);
			} catch (CyclicStylesException expected) {
				assertTrue(expected.getMessage(), expected.getMessage().contains("Cycle detected"));
			}
		}
		assertEquals("a style clear of the ring is as usual", 1, pr.ancestry("Normal").size());
	}

	// ------------------------------------------------------------------ cost

	/** 20,000 styles in one chain, and 20,000 in a ring: each style worked out once */
	@Test
	public void aVeryLongChainAndAVeryLongRingAreWorkedOutOnce() throws Exception {
		final int n = 20000;
		List<String> chain = new ArrayList<String>();
		chain.add("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>");
		for (int i = 1; i <= n; i++) chain.add(style("paragraph", "S" + i, i == 1 ? "Normal" : "S" + (i - 1), null, null));
		final PropertyResolver pr = pkg(chain, null).getMainDocumentPart().getPropertyResolver();
		Integer rebased = BoundedRun.completes("a chain of 20,000", () -> {
			int count = 0;
			for (int i = n; i >= 1; i--) {
				assertTrue(pr.ancestry("S" + i).size() <= 23);
				if ("Normal".equals(pr.getEffectiveBasedOn("S" + i))) count++;
			}
			return count;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertEquals("S1, and every 22nd style after it", 1 + (n - 1) / 22, rebased.intValue());

		List<String> ring = new ArrayList<String>();
		for (int i = 1; i <= n; i++) ring.add(style("paragraph", "R" + i, "R" + (i == n ? 1 : i + 1), null, null));
		final PropertyResolver ringed = pkg(ring, null).getMainDocumentPart().getPropertyResolver();
		BoundedRun.completes("a ring of 20,000", () -> {
			for (int i = 1; i <= n; i++) assertTrue(ringed.ancestry("R" + i).size() <= 23);
			assertNull("broken at its first style in the part", ringed.getEffectiveBasedOn("R1"));
			assertEquals("R1", ringed.getEffectiveBasedOn("R" + n));
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
	}
}
