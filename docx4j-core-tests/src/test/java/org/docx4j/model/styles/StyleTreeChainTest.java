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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.convert.out.html.CssIdentifiers;
import org.docx4j.model.styles.StyleTree.AugmentedStyle;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.BoundedRun;
import org.docx4j.wml.Document;
import org.docx4j.wml.Style;
import org.docx4j.wml.Styles;
import org.junit.Test;

/**
 * The style tree (the HTML export's CSS classes) with a long w:basedOn chain: built and walked without a deep Java
 * stack, every style in it, and each style's class attribute listing only the styles that apply, as PropertyResolver
 * applies them: its piece of the chain as Word cuts it ({@link BasedOnChains}: at most
 * {@link StyleUtil#BASED_ON_CHAIN_LIMIT} levels from a root), the default style, and the document defaults.
 */
public class StyleTreeChainTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	/**
	 * The i-th style's id: two characters whose hash codes are consecutive and below the capacity of a HashSet of
	 * this many ids, so that the HashSet of styles in use (MainDocumentPart.getStylesInUse) iterates them base first.
	 * Each style then finds the one it is based on in the tree already, and the tree is as deep as the chain.
	 */
	private static String id(int i) {
		return "A" + (char) (0x100 + i);
	}

	/** n paragraph styles in one chain, the first based on Normal; each sets a font size of its own. */
	private static String styles(int n) {
		StringBuilder sb = new StringBuilder("<w:styles " + W + ">"
				+ "<w:docDefaults><w:rPrDefault><w:rPr><w:sz w:val=\"22\"/></w:rPr></w:rPrDefault></w:docDefaults>"
				+ "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>");
		for (int i = 0; i < n; i++) {
			sb.append("<w:style w:type=\"paragraph\" w:styleId=\"").append(id(i)).append("\"><w:name w:val=\"")
					.append(id(i)).append("\"/><w:basedOn w:val=\"").append(i == 0 ? "Normal" : id(i - 1))
					.append("\"/><w:rPr><w:sz w:val=\"").append(20 + 2 * (i % 10)).append("\"/></w:rPr></w:style>");
		}
		return sb.append("</w:styles>").toString();
	}

	/**
	 * Every style used by a paragraph, base first in the document. (Deepest first, the class attributes would bring
	 * the ids' characters to the HTML serializer in descending order, which its encoding check handles by a
	 * recursion as deep as the number of characters.)
	 */
	private static WordprocessingMLPackage chain(int n) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getStyleDefinitionsPart(true).setJaxbElement(
				(Styles) XmlUtils.unmarshalString(styles(n)));
		StringBuilder body = new StringBuilder("<w:document " + W + "><w:body>");
		for (int i = 0; i < n; i++) {
			body.append("<w:p><w:pPr><w:pStyle w:val=\"").append(id(i)).append("\"/></w:pPr><w:r><w:t>p").append(i)
					.append("</w:t></w:r></w:p>");
		}
		pkg.getMainDocumentPart().setJaxbElement(
				(Document) XmlUtils.unmarshalString(body.append("</w:body></w:document>").toString()));
		return pkg;
	}

	private static StyleTree tree(int n, List<String> inUse) throws Exception {
		Styles styles = (Styles) XmlUtils.unmarshalString(styles(n));
		Map<String, Style> all = new HashMap<String, Style>();
		for (Style s : styles.getStyle()) all.put(s.getStyleId(), s);
		return new StyleTree(new LinkedHashSet<String>(inUse), all, styles.getDocDefaults(), all.get("Normal"));
	}

	private static List<String> classes(StyleTree st, String styleId) {
		Tree<AugmentedStyle> t = st.getParagraphStylesTree();
		Node<AugmentedStyle> n = t.get(styleId);
		assertNotNull(styleId, n);
		return Arrays.asList(StyleTree.getHtmlClassAttributeValue(t, n).trim().split(" "));
	}

	/**
	 * The styles that apply to style i's paragraphs, nearest first, then the defaults.  Normal is level 1 and style 0
	 * level 2, so style 22 would be level 24 and is based on Normal instead, and so is every 22nd style after it: a
	 * style's piece of the chain runs down to the last such style at or before it.
	 */
	private static List<String> applied(int i) {
		List<String> expected = new ArrayList<String>();
		for (int j = i; j >= i - i % 22; j--) expected.add(id(j));
		expected.add("Normal");
		expected.add("DocDefaults");
		return expected;
	}

	/** The tree's own walks: a chain of nodes 100,000 deep, listed and climbed. */
	@Test
	public void aTreeOfAnyDepthIsWalkedAndClimbed() {
		final int n = 100_000;
		Tree<String> t = new Tree<String>();
		t.setRootElement(new Node<String>(t, "root", "root"));
		Node<String> last = t.getRootElement();
		for (int i = 0; i < n; i++) {
			Node<String> next = new Node<String>(t, "n" + i, "n" + i);
			last.addChild(next);
			last = next;
		}
		final Node<String> deepest = last;
		List<Node<String>> walked = BoundedRun.completes("toList", () -> t.toList(), BoundedRun.DEFAULT_TIMEOUT_MS);
		assertEquals(n + 1, walked.size());
		assertEquals("root", walked.get(0).styleId);
		assertEquals("n" + (n - 1), walked.get(n).styleId);
		List<Node<String>> climbed = BoundedRun.completes("climb", () -> t.climb(deepest), BoundedRun.DEFAULT_TIMEOUT_MS);
		assertEquals(n + 1, climbed.size());
		assertEquals(t.getRootElement(), climbed.get(n));
	}

	/** The walk is in pre-order, children in their order. */
	@Test
	public void theWalkIsInPreOrder() {
		Tree<String> t = new Tree<String>();
		t.setRootElement(new Node<String>(t, "r", "r"));
		Node<String> a = new Node<String>(t, "a", "a"), b = new Node<String>(t, "b", "b");
		Node<String> a1 = new Node<String>(t, "a1", "a1"), a2 = new Node<String>(t, "a2", "a2");
		Node<String> b1 = new Node<String>(t, "b1", "b1");
		t.getRootElement().addChild(a);
		t.getRootElement().addChild(b);
		a.addChild(a1);
		a.addChild(a2);
		b.addChild(b1);
		List<String> ids = new ArrayList<String>();
		for (Node<String> x : t.toList()) ids.add(x.styleId);
		assertEquals(Arrays.asList("r", "a", "a1", "a2", "b", "b1"), ids);
	}

	/**
	 * 2,000 styles in one chain, every one used: the tree is as deep as the chain. Each paragraph's class attribute
	 * lists the styles that apply, not the whole chain (the HTML was 6.8 MB from a 40 KB docx), and every style has
	 * its CSS rule.
	 */
	@Test
	public void aLongChainExportsToHtml() throws Exception {
		final int n = 2_000;
		WordprocessingMLPackage pkg = chain(n);
		String html = BoundedRun.completes("toHTML", () -> {
			HTMLSettings settings = Docx4J.createHTMLSettings();
			settings.setOpcPackage(pkg);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toHTML(settings, out, Docx4J.FLAG_EXPORT_PREFER_NONXSL);
			return new String(out.toByteArray(), StandardCharsets.UTF_8);
		}, BoundedRun.DEFAULT_TIMEOUT_MS);

		Matcher m = Pattern.compile("class=\"([^\"]*)\"").matcher(html);
		int attributes = 0, widest = 0;
		while (m.find()) {
			attributes++;
			widest = Math.max(widest, m.group(1).trim().split("\\s+").length);
		}
		assertTrue("class attributes " + attributes, attributes >= n);
		assertTrue("widest class attribute " + widest, widest <= StyleUtil.BASED_ON_CHAIN_LIMIT + 1);
		assertTrue(html.contains("." + CssIdentifiers.escape(id(0)) + " {"));
		assertTrue(html.contains("." + CssIdentifiers.escape(id(n - 1)) + " {"));
	}

	/**
	 * Styles added deepest first: each chain is climbed to its base before any of it is in the tree. Every style is
	 * in the tree, reachable from the root (the CSS is written from the root down).
	 */
	@Test
	public void everyStyleOfALongChainIsInTheTree() throws Exception {
		final int n = 40;
		List<String> inUse = new ArrayList<String>();
		for (int i = n - 1; i >= 0; i--) inUse.add(id(i));
		StyleTree st = tree(n, inUse);
		Set<String> walked = new LinkedHashSet<String>();
		for (Node<AugmentedStyle> node : st.getParagraphStylesTree().toList()) walked.add(node.styleId);
		for (int i = 0; i < n; i++) assertTrue(id(i) + " not reachable", walked.contains(id(i)));
		assertTrue(walked.contains("Normal"));
	}

	/** Whatever order the styles are added in, each style's classes are its piece of the chain. */
	@Test
	public void eachClassAttributeListsTheStylesThatApply() throws Exception {
		final int n = 40;
		List<String> deepestFirst = new ArrayList<String>();
		for (int i = n - 1; i >= 0; i--) deepestFirst.add(id(i));
		List<String> baseFirst = new ArrayList<String>(deepestFirst);
		java.util.Collections.reverse(baseFirst);
		List<String> middleOut = new ArrayList<String>();
		for (int i = n / 2; i < n; i++) middleOut.add(id(i));
		for (int i = 0; i < n / 2; i++) middleOut.add(id(i));

		for (List<String> order : Arrays.asList(deepestFirst, baseFirst, middleOut)) {
			StyleTree st = tree(n, order);
			for (int i = 0; i < n; i++) {
				assertEquals("style " + i + ", added " + order.get(0) + " first", applied(i), classes(st, id(i)));
			}
		}
	}

	/**
	 * A cycle (A basedOn B basedOn A) still hangs from the root: broken at its first style in the styles part (the
	 * map's order), which is at the top whichever style is asked for.
	 */
	@Test
	public void aCycleHangsFromTheRoot() throws Exception {
		Styles styles = (Styles) XmlUtils.unmarshalString("<w:styles " + W + ">"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"B\"><w:name w:val=\"B\"/><w:basedOn w:val=\"A\"/></w:style>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"A\"><w:name w:val=\"A\"/><w:basedOn w:val=\"B\"/></w:style>"
				+ "</w:styles>");
		Map<String, Style> all = new java.util.LinkedHashMap<String, Style>();
		for (Style s : styles.getStyle()) all.put(s.getStyleId(), s);
		for (String asked : new String[] { "A", "B" }) {
			StyleTree st = new StyleTree(new LinkedHashSet<String>(Arrays.asList(asked)), all, null, null);
			Tree<AugmentedStyle> t = st.getParagraphStylesTree();
			if (asked.equals("A")) {
				assertEquals(Arrays.asList("A", "B", "DocDefaults"), Arrays.asList(StyleTree.getHtmlClassAttributeValue(t, t.get("A")).trim().split(" ")));
			}
			assertEquals(Arrays.asList("B", "DocDefaults"), Arrays.asList(StyleTree.getHtmlClassAttributeValue(t, t.get("B")).trim().split(" ")));
			assertEquals(t.getRootElement(), t.get("B").getParent());
		}
		// the document's own style is untouched: the tree's top holds a copy based on the defaults
		assertEquals("A", all.get("B").getBasedOn().getVal());
	}
}
