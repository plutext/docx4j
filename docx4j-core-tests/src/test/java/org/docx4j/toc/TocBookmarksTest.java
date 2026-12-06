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
package org.docx4j.toc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.wml.CTBookmark;
import org.docx4j.wml.CTMarkupRange;
import org.docx4j.wml.P;
import org.junit.Test;

/**
 * The bookmark a TOC entry cites (issue 708).  Until 17.3.9 each TOC update gave every heading it listed a new _Toc
 * bookmark and kept the ones it had: the reuse it meant looked for a CTBookmark in the paragraph's content, where a
 * bookmarkStart is a JAXBElement, so it found none.  Now an update reuses a heading's _Toc bookmark if the TOC it
 * replaces cites it, as Word's "Update entire table" replaces its own TOC's bookmarks and leaves the rest (measured
 * 2026-12-07 on the Getting Started guide: the 101 the TOC cited were replaced, the 950 obsolete ones kept).  A TOC
 * generated afresh gets bookmarks of its own, as in Word; an obsolete _Toc bookmark, one another TOC cites, and a
 * bookmark of any other name are left as they are.  A \c entry (a caption numbered by a SEQ field) is bookmarked in
 * the document, not in the copy the entry's text is made from.
 */
public class TocBookmarksTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static final String INSTRUCTION = "TOC \\o \"1-3\" \\h \\z \\u";

	private static WordprocessingMLPackage pkg() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		for (int i = 1; i < 10; i++) {
			mdp.getPropertyResolver().activateStyle(String.format(TocHelper.TOC_STYLE_MASK, i));
		}
		mdp.getPropertyResolver().activateStyle("Heading1");
		mdp.getPropertyResolver().activateStyle("Caption");
		return pkg;
	}

	private static P p(String xml) throws Exception {
		return (P) XmlUtils.unmarshalString(xml.replace("<w:p>", "<w:p " + W + ">"));
	}

	/** A heading as Word writes one with its _Toc bookmark, or with any bookmark: start first, end last */
	private static P heading(String text, String bookmark, int id) throws Exception {
		return (P) XmlUtils.unmarshalString("<w:p " + W + "><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr>"
				+ "<w:bookmarkStart w:id=\"" + id + "\" w:name=\"" + bookmark + "\"/>"
				+ "<w:r><w:t>" + text + "</w:t></w:r><w:bookmarkEnd w:id=\"" + id + "\"/></w:p>");
	}

	/** The paragraph's bookmark starts, in order */
	private static List<CTBookmark> starts(P p) {
		List<CTBookmark> starts = new ArrayList<CTBookmark>();
		for (Object o : p.getContent()) {
			if (XmlUtils.unwrap(o) instanceof CTBookmark) starts.add((CTBookmark) XmlUtils.unwrap(o));
		}
		return starts;
	}

	/** The ids of the paragraph's bookmark ends */
	private static Set<BigInteger> endIds(P p) {
		Set<BigInteger> ids = new HashSet<BigInteger>();
		for (Object o : p.getContent()) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof CTMarkupRange && !(u instanceof CTBookmark)) ids.add(((CTMarkupRange) u).getId());
		}
		return ids;
	}

	private static List<String> tocNames(P p) {
		List<String> names = new ArrayList<String>();
		for (CTBookmark b : starts(p)) {
			if (b.getName().startsWith("_Toc")) names.add(b.getName());
		}
		return names;
	}

	/** The anchors the TOC's entries link to, in order */
	private static List<String> anchors(WordprocessingMLPackage pkg) throws Exception {
		List<String> anchors = new ArrayList<String>();
		Matcher m = Pattern.compile("w:anchor=\"([^\"]+)\"").matcher(pkg.getMainDocumentPart().getXML());
		while (m.find()) anchors.add(m.group(1));
		return anchors;
	}

	/** The bookmarks the PAGEREF fields name, in order */
	private static List<String> pagerefs(WordprocessingMLPackage pkg) throws Exception {
		List<String> names = new ArrayList<String>();
		Matcher m = Pattern.compile("PAGEREF (\\S+)").matcher(pkg.getMainDocumentPart().getXML());
		while (m.find()) names.add(m.group(1));
		return names;
	}

	private static void assertPaired(P p) {
		Set<BigInteger> startIds = new HashSet<BigInteger>();
		for (CTBookmark b : starts(p)) startIds.add(b.getId());
		assertEquals("each bookmark start has its end", startIds, endIds(p));
	}

	/** Updated twice, a TOC's headings keep the bookmarks the first generation gave them, and gain none */
	@Test
	public void anUpdateAddsNoBookmark() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		P alpha = mdp.addStyledParagraphOfText("Heading1", "Alpha Chapter");
		mdp.addParagraphOfText("Body text.");
		P beta = mdp.addStyledParagraphOfText("Heading1", "Beta Chapter");

		new TocGenerator(pkg).generateToc(0, INSTRUCTION, true);
		List<String> first = new ArrayList<String>(tocNames(alpha));
		first.addAll(tocNames(beta));
		assertEquals("one _Toc bookmark for each heading: " + first, 2, first.size());
		assertEquals(first, anchors(pkg));

		Docx4J.updateToc(pkg, true);
		Docx4J.updateToc(pkg, true);
		List<String> after = new ArrayList<String>(tocNames(alpha));
		after.addAll(tocNames(beta));
		assertEquals("the same bookmarks, no more", first, after);
		assertEquals("the entries cite them", first, anchors(pkg));
		assertPaired(alpha);
		assertPaired(beta);
	}

	/**
	 * A TOC as Word writes one, a bare field with no \h, its entry citing the heading's bookmark through a PAGEREF
	 * whose instruction is split across two runs; the heading also holds an obsolete _Toc bookmark, first, as a heading
	 * Word has updated does (Word adds its new one last).  The update reuses the one the TOC cites, name and id, and
	 * leaves the obsolete one
	 */
	@Test
	public void anUpdateReusesTheBookmarkItsTocCites() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		mdp.getContent().add(p("<w:p><w:pPr><w:pStyle w:val=\"TOC1\"/></w:pPr>"
				+ "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> TOC \\o \"1-3\" \\z \\u </w:instrText></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>"
				+ "<w:r><w:t>Alpha Chapter</w:t></w:r><w:r><w:tab/></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> PAGEREF _Toc2180</w:instrText></w:r>"
				+ "<w:r><w:instrText xml:space=\"preserve\">34567 \\h </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>"
				+ "<w:r><w:t>1</w:t></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>"));
		mdp.getContent().add(p("<w:p><w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>"));
		P h = p("<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr>"
				+ "<w:bookmarkStart w:id=\"39\" w:name=\"_Toc111111111\"/><w:bookmarkStart w:id=\"40\" w:name=\"_Toc218034567\"/>"
				+ "<w:r><w:t>Alpha Chapter</w:t></w:r><w:bookmarkEnd w:id=\"39\"/><w:bookmarkEnd w:id=\"40\"/></w:p>");
		mdp.getContent().add(h);

		assertTrue(Docx4J.updateToc(pkg, true));
		assertEquals(List.of("_Toc111111111", "_Toc218034567"), tocNames(h));
		assertEquals(BigInteger.valueOf(40), starts(h).get(1).getId());
		assertPaired(h);
		assertEquals(List.of("_Toc218034567"), pagerefs(pkg));
	}

	/** A TOC generated afresh gets bookmarks of its own: a heading's _Toc bookmark no TOC cites is left as it is */
	@Test
	public void aNewTocGetsBookmarksOfItsOwn() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		P h = heading("Alpha Chapter", "_Toc218034567", 40);
		pkg.getMainDocumentPart().getContent().add(h);

		new TocGenerator(pkg).generateToc(0, INSTRUCTION, true);
		List<String> names = tocNames(h);
		assertEquals(names.toString(), 2, names.size());
		assertTrue(names.contains("_Toc218034567"));
		assertEquals(BigInteger.valueOf(40), starts(h).get(names.indexOf("_Toc218034567")).getId());
		assertPaired(h);
		assertEquals(1, anchors(pkg).size());
		assertNotEquals("_Toc218034567", anchors(pkg).get(0));
		assertTrue(names.contains(anchors(pkg).get(0)));
	}

	/**
	 * A bookmark of the author's (a REF field may cite it) is left as it is, name and id, and the heading is given a
	 * _Toc bookmark of its own
	 */
	@Test
	public void anAuthorsBookmarkIsLeftAlone() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		P h = heading("Alpha Chapter", "chapter_one", 41);
		pkg.getMainDocumentPart().getContent().add(h);

		new TocGenerator(pkg).generateToc(0, INSTRUCTION, true);
		Set<String> names = new LinkedHashSet<String>();
		for (CTBookmark b : starts(h)) names.add(b.getName());
		assertTrue(names.toString(), names.contains("chapter_one"));
		for (CTBookmark b : starts(h)) {
			if (b.getName().equals("chapter_one")) assertEquals(BigInteger.valueOf(41), b.getId());
		}
		assertEquals(1, tocNames(h).size());
		assertPaired(h);
		assertEquals(tocNames(h), anchors(pkg));
	}

	/**
	 * A heading copied with its bookmark, so that two headings hold the _Toc name the TOC cites: on update the first
	 * keeps it, the copy is given a bookmark of its own
	 */
	@Test
	public void aNameTwoHeadingsHoldIsUsedOnce() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		P a = mdp.addStyledParagraphOfText("Heading1", "Alpha Chapter");
		new TocGenerator(pkg).generateToc(0, INSTRUCTION, true);
		String name = tocNames(a).get(0);

		P b = (P) XmlUtils.deepCopy(a);
		for (Object o : b.getContent()) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof CTMarkupRange) ((CTMarkupRange) u).setId(BigInteger.valueOf(500)); // the copy's start and end
		}
		mdp.getContent().add(b);

		Docx4J.updateToc(pkg, true);
		List<String> anchors = anchors(pkg);
		assertEquals(2, anchors.size());
		assertEquals(name, anchors.get(0));
		assertNotEquals(anchors.get(0), anchors.get(1));
		assertEquals(List.of(name), tocNames(a));
		assertTrue("the copy holds what its entry cites", tocNames(b).contains(anchors.get(1)));
		assertPaired(a);
		assertPaired(b);
	}

	/** A TOC field as Word writes one, bare, with no \h: one entry paragraph for each of names, each citing its bookmark */
	private static List<P> wordToc(String instruction, String... entries) throws Exception {
		List<P> ps = new ArrayList<P>();
		for (int i = 0; i < entries.length; i += 2) {
			String start = i > 0 ? "" : "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> "
					+ instruction + " </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>";
			ps.add(p("<w:p><w:pPr><w:pStyle w:val=\"TOC1\"/></w:pPr>" + start + "<w:r><w:t>" + entries[i] + "</w:t></w:r><w:r><w:tab/></w:r>"
					+ "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> PAGEREF " + entries[i + 1]
					+ " \\h </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>1</w:t></w:r>"
					+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>"));
		}
		ps.add(p("<w:p><w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>"));
		return ps;
	}

	/** A heading holding two _Toc bookmarks, a second TOC's first */
	private static P heading(String text, String first, String second, int id) throws Exception {
		return p("<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr>"
				+ "<w:bookmarkStart w:id=\"" + id + "\" w:name=\"" + first + "\"/><w:bookmarkStart w:id=\"" + (id + 1) + "\" w:name=\"" + second + "\"/>"
				+ "<w:r><w:t>" + text + "</w:t></w:r><w:bookmarkEnd w:id=\"" + id + "\"/><w:bookmarkEnd w:id=\"" + (id + 1) + "\"/></w:p>");
	}

	/**
	 * Two TOCs over the same headings (Word's; docx4j writes one), each citing bookmarks of its own, the second TOC's
	 * standing first in each heading.  An update of the first keeps its own and doesn't take over the second's: were it
	 * to, Word's update of either would delete the bookmarks the other cites
	 */
	@Test
	public void twoTocsKeepTheirOwnBookmarks() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		mdp.getContent().addAll(wordToc("TOC \\o \"1-3\" \\z \\u", "Alpha Chapter", "_Toc100000001", "Beta Chapter", "_Toc100000002"));
		mdp.getContent().addAll(wordToc("TOC \\o \"1-1\" \\z \\u", "Alpha Chapter", "_Toc200000001", "Beta Chapter", "_Toc200000002"));
		P alpha = heading("Alpha Chapter", "_Toc200000001", "_Toc100000001", 50);
		P beta = heading("Beta Chapter", "_Toc200000002", "_Toc100000002", 52);
		mdp.getContent().add(alpha);
		mdp.getContent().add(beta);

		assertTrue(Docx4J.updateToc(pkg, true));
		List<String> cited = pagerefs(pkg);
		assertEquals(List.of("_Toc100000001", "_Toc100000002", "_Toc200000001", "_Toc200000002"), cited);
		assertEquals(List.of("_Toc200000001", "_Toc100000001"), tocNames(alpha));
		assertEquals(List.of("_Toc200000002", "_Toc100000002"), tocNames(beta));
		assertPaired(alpha);
		assertPaired(beta);
	}

	/** A table of figures (\c): the caption in the document holds the bookmark its entry cites */
	@Test
	public void aCaptionIsBookmarkedInTheDocument() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		P caption = (P) XmlUtils.unmarshalString("<w:p " + W + "><w:pPr><w:pStyle w:val=\"Caption\"/></w:pPr>"
				+ "<w:r><w:t xml:space=\"preserve\">Figure </w:t></w:r>"
				+ "<w:fldSimple w:instr=\" SEQ Figure \\* ARABIC \"><w:r><w:t>1</w:t></w:r></w:fldSimple>"
				+ "<w:r><w:t xml:space=\"preserve\"> Turbines</w:t></w:r></w:p>");
		pkg.getMainDocumentPart().getContent().add(caption);

		new TocGenerator(pkg).generateToc(0, "TOC \\h \\z \\c \"Figure\"", true);
		List<String> anchors = anchors(pkg);
		assertEquals(1, anchors.size());
		assertEquals("the caption holds the bookmark its entry cites", List.of(anchors.get(0)), tocNames(caption));
		assertPaired(caption);

		Docx4J.updateToc(pkg, true);
		assertEquals("and keeps it", List.of(anchors.get(0)), tocNames(caption));
		assertEquals(anchors, anchors(pkg));
	}
}
