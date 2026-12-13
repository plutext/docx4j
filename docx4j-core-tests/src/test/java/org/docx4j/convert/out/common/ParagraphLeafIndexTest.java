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
package org.docx4j.convert.out.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.convert.out.common.XsltCommonFunctions.ParagraphLeafIndex;
import org.docx4j.wml.Br;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.junit.Test;

/**
 * CR-089 round 4, class AA: {@link ParagraphLeafIndex} reads a paragraph's leaves once, and answers for each tab and
 * break as the walk of the leaves for each did (kept here as the oracle, as it was in 17.3.7).
 */
public class ParagraphLeafIndexTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	/** leading tabs, text, a tab after it, a break ending the paragraph; a break opening it; a break alone; a break
	 *  before an empty text; a field's code before a tab; links, content controls, bookmarks and run properties;
	 *  a symbol and a non-breaking hyphen */
	private static final String[] PARAGRAPHS = {
		"<w:r><w:tab/><w:tab/><w:t>a</w:t><w:tab/><w:br/></w:r>",
		"<w:r><w:br/></w:r><w:r><w:t>x</w:t></w:r><w:r><w:br/><w:br/></w:r>",
		"<w:r><w:br/></w:r>",
		"<w:r><w:br/></w:r><w:r><w:t></w:t></w:r>",
		"<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> FORMCHECKBOX </w:instrText></w:r>"
			+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r><w:r><w:tab/><w:t>b</w:t></w:r>",
		"<w:hyperlink><w:r><w:tab/></w:r></w:hyperlink><w:sdt><w:sdtContent><w:r><w:br/><w:t>c</w:t></w:r></w:sdtContent>"
			+ "</w:sdt><w:r><w:tab/></w:r>",
		"<w:bookmarkStart w:id=\"0\" w:name=\"b\"/><w:r><w:rPr><w:b/></w:rPr><w:tab/></w:r><w:bookmarkEnd w:id=\"0\"/>"
			+ "<w:r><w:br/></w:r>",
		"<w:r><w:sym w:font=\"Wingdings\" w:char=\"F0FC\"/><w:tab/><w:br/></w:r><w:r><w:noBreakHyphen/></w:r>",
		"<w:r><w:t>d</w:t><w:tab/><w:tab/></w:r><w:r><w:br/><w:tab/><w:t>e</w:t><w:br/></w:r>",
	};

	@Test
	public void theIndexAnswersAsTheWalkDid() throws Exception {
		int asked = 0;
		for (String xml : PARAGRAPHS) {
			P p = p(xml);
			asked += assertAsTheWalk(p, xml);
		}
		assertEquals(22, asked);
	}

	/** One object at two places (a caller's code may add one w:br twice): read by a walk, as before. */
	@Test
	public void aLeafHeldTwiceIsReadAsBefore() throws Exception {
		P p = p("<w:r><w:br/><w:tab/></w:r><w:r><w:t>x</w:t></w:r><w:r><w:tab/></w:r>");
		R first = (R) p.getContent().get(0);
		R last = (R) p.getContent().get(2);
		Object br = XmlUtils.unwrap(first.getContent().get(0));
		Object tab = XmlUtils.unwrap(first.getContent().get(1));
		last.getContent().add(br);
		last.getContent().add(tab);
		assertEquals(5, assertAsTheWalk(p, "held twice"));
		ParagraphLeafIndex index = ParagraphLeafIndex.of(p);
		assertFalse("the text after its first place", index.isTrailingBreak((Br) br));
		assertEquals(1, index.followingTabs((R.Tab) tab));
	}

	/**
	 * A tab or break inside a revision is a leaf of its paragraph (17.3.9): w:ins, w:del and the moves are not
	 * ContentAccessors, so the walk passed them, and a contents line's first tab in a w:ins had no ordinal and
	 * drew the leader.  Deleted text is drawn where the revisions are, so a tab after it does not open the line.
	 */
	@Test
	public void aRevisionsLeavesAreTheParagraphs() throws Exception {
		String rev = " w:id=\"1\" w:author=\"a\" w:date=\"2026-12-08T00:00:00Z\"";
		String runs = "<w:r><w:t>1.2</w:t></w:r><w:r><w:tab/></w:r><w:r><w:t>Title</w:t></w:r><w:r><w:tab/></w:r><w:r><w:br/></w:r>";
		for (String wrapper : new String[] { "ins", "del", "moveFrom", "moveTo" }) {
			P p = p("<w:" + wrapper + rev + ">" + runs + "</w:" + wrapper + ">");
			List<Object> leaves = XsltCommonFunctions.paragraphLeaves(p);
			assertEquals(wrapper, 5, leaves.size());
			ParagraphLeafIndex index = ParagraphLeafIndex.of(p);
			R.Tab first = (R.Tab) leaves.get(1), second = (R.Tab) leaves.get(3);
			assertEquals(wrapper, 0, index.tabOrdinal(first));
			assertEquals(wrapper, 1, index.followingTabs(first));
			assertEquals(wrapper + ": text before it", -1, index.leadingTabOrdinal(first));
			assertEquals(wrapper, 1, index.tabOrdinal(second));
			assertEquals(wrapper, 0, index.followingTabs(second));
			assertTrue(wrapper, index.isTrailingBreak((Br) leaves.get(4)));
			assertEquals(wrapper, 0, XsltCommonFunctions.tabOrdinal(first));
		}
		P p = p("<w:del" + rev + "><w:r><w:delText>1.2</w:delText></w:r></w:del><w:r><w:tab/><w:t>Title</w:t></w:r>");
		R.Tab tab = (R.Tab) XsltCommonFunctions.paragraphLeaves(p).get(1);
		assertEquals("deleted text is before it", -1, ParagraphLeafIndex.of(p).leadingTabOrdinal(tab));
	}

	/** A w:cr is a line break as a w:br is: visible, and the one opening or ending its paragraph. */
	@Test
	public void carriageReturns() throws Exception {
		P p = p("<w:r><w:cr/><w:t>a</w:t><w:br/><w:cr/></w:r>");
		List<Object> leaves = XsltCommonFunctions.paragraphLeaves(p);
		assertEquals(4, leaves.size());
		ParagraphLeafIndex index = ParagraphLeafIndex.of(p);
		R.Cr first = (R.Cr) leaves.get(0), last = (R.Cr) leaves.get(3);
		assertTrue(XsltCommonFunctions.isVisibleLeaf(first));
		assertTrue(index.isLeadingBreak(first));
		assertFalse(index.isTrailingBreak(first));
		assertFalse(index.isLeadingBreak(last));
		assertTrue(index.isTrailingBreak(last));
		assertFalse("a w:cr follows it", index.isTrailingBreak((Br) leaves.get(2)));
	}

	/** A leaf of another paragraph: what the walk answered for a leaf it didn't meet. */
	@Test
	public void aLeafOfAnotherParagraph() throws Exception {
		P p = p("<w:r><w:tab/><w:t>a</w:t><w:tab/></w:r>");
		P other = p("<w:r><w:tab/><w:br/></w:r>");
		R.Tab tab = (R.Tab) XmlUtils.unwrap(((R) other.getContent().get(0)).getContent().get(0));
		Br br = (Br) XmlUtils.unwrap(((R) other.getContent().get(0)).getContent().get(1));
		ParagraphLeafIndex index = ParagraphLeafIndex.of(p);
		assertFalse(index.contains(tab));
		assertEquals(-1, index.leadingTabOrdinal(tab));
		assertEquals(2, index.tabOrdinal(tab));
		assertEquals(0, index.followingTabs(tab));
		assertFalse(index.isTrailingBreak(br));
		assertFalse(index.isLeadingBreak(br));
	}

	/**
	 * A paragraph of many breaks is read once: the corpus document had 16,383 breaks in 25 paragraphs, and the walk of
	 * the leaves for each break took its conversion to 293 s (27 s read once).  Here 20,000 breaks, each after text in
	 * its own run, each asked whether it opens and whether it ends the paragraph: the walk for each ran past 13
	 * minutes, in this test's settings; read once, the whole test takes a quarter of a second.
	 */
	@Test
	public void aParagraphOfManyBreaksIsReadOnce() throws Exception {
		int n = 20000;
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < n; i++) sb.append("<w:r><w:t>x</w:t><w:br/></w:r>");
		P p = p(sb.toString());
		List<Br> breaks = new ArrayList<Br>();
		for (Object o : p.getContent()) breaks.add((Br) XmlUtils.unwrap(((R) o).getContent().get(1)));
		long t0 = System.nanoTime();
		ParagraphLeafIndex index = ParagraphLeafIndex.of(p);
		int leading = 0, trailing = 0;
		for (Br br : breaks) {
			if (index.isLeadingBreak(br)) leading++;
			if (index.isTrailingBreak(br)) trailing++;
		}
		long ms = (System.nanoTime() - t0) / 1000000;
		assertEquals(0, leading);
		assertEquals(1, trailing);
		assertTrue("the paragraph's " + n + " breaks took " + ms + " ms", ms < 2000);
	}

	// ------------------------------------------------------------------ the walk, as in 17.3.7

	/** Each tab and break of the paragraph: the index's answer, and the static reader's, the walk's.
	 *  @return how many leaves were asked */
	private static int assertAsTheWalk(P p, String what) {
		ParagraphLeafIndex index = ParagraphLeafIndex.of(p);
		int asked = 0;
		for (Object leaf : XsltCommonFunctions.paragraphLeaves(p)) {
			if (leaf instanceof R.Tab) {
				R.Tab tab = (R.Tab) leaf;
				assertEquals(what, walkLeadingTabOrdinal(p, tab), index.leadingTabOrdinal(tab));
				assertEquals(what, walkTabOrdinal(p, tab), index.tabOrdinal(tab));
				assertEquals(what, walkFollowingTabs(p, tab), index.followingTabs(tab));
				assertEquals(what, walkLeadingTabOrdinal(p, tab), XsltCommonFunctions.leadingTabOrdinal(tab));
				assertEquals(what, walkTabOrdinal(p, tab), XsltCommonFunctions.tabOrdinal(tab));
				assertEquals(what, walkFollowingTabs(p, tab), XsltCommonFunctions.followingTabs(tab));
				asked++;
			} else if (leaf instanceof Br) {
				Br br = (Br) leaf;
				assertEquals(what, walkIsTrailingBreak(p, br), index.isTrailingBreak(br));
				assertEquals(what, walkIsLeadingBreak(p, br), index.isLeadingBreak(br));
				assertEquals(what, walkIsTrailingBreak(p, br), XsltCommonFunctions.isTrailingBreak(br));
				assertEquals(what, walkIsLeadingBreak(p, br), XsltCommonFunctions.isLeadingBreak(br));
				asked++;
			}
		}
		return asked;
	}

	private static int walkLeadingTabOrdinal(P p, R.Tab tab) {
		int tabs = 0;
		for (Object leaf : XsltCommonFunctions.paragraphLeaves(p)) {
			if (leaf == tab) return tabs;
			if (leaf instanceof R.Tab) tabs++;
			else if (XsltCommonFunctions.isVisibleLeaf(leaf)) return -1;
		}
		return -1;
	}

	private static int walkTabOrdinal(P p, R.Tab tab) {
		int tabs = 0;
		for (Object leaf : XsltCommonFunctions.paragraphLeaves(p)) {
			if (leaf == tab) return tabs;
			if (leaf instanceof R.Tab) tabs++;
		}
		return tabs;
	}

	private static int walkFollowingTabs(P p, R.Tab tab) {
		int tabs = 0;
		boolean seen = false;
		for (Object leaf : XsltCommonFunctions.paragraphLeaves(p)) {
			if (leaf == tab) { seen = true; continue; }
			if (seen && leaf instanceof R.Tab) tabs++;
		}
		return tabs;
	}

	private static boolean walkIsTrailingBreak(P p, Br br) {
		boolean seen = false;
		for (Object leaf : XsltCommonFunctions.paragraphLeaves(p)) {
			if (leaf == br) { seen = true; continue; }
			if (seen && XsltCommonFunctions.isVisibleLeaf(leaf)) return false;
		}
		return seen;
	}

	private static boolean walkIsLeadingBreak(P p, Br br) {
		boolean seen = false;
		for (Object leaf : XsltCommonFunctions.paragraphLeaves(p)) {
			if (leaf == br) { seen = true; continue; }
			if (!XsltCommonFunctions.isVisibleLeaf(leaf)) continue;
			if (!seen) return false;
		}
		return seen;
	}

	private static P p(String content) throws Exception {
		return (P) XmlUtils.unmarshalString("<w:p " + W + ">" + content + "</w:p>");
	}
}
