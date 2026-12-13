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
package org.docx4j.model.revisions;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.wml.Comments;
import org.docx4j.wml.Document;
import org.docx4j.wml.Hdr;
import org.junit.Test;

/**
 * The ink Word gives each author of a document's tracked changes and comments (docx4j CR-100 phase 7). The inks are
 * Word for Windows', read from its PDFs of the revision-mark probes (bridge round gold-n11, Word 16.0.20326.20440,
 * each probe in a newly launched Word) and of gold-n10's comment-ink probes.
 */
public class AuthorInksTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static String rev(String element, String author) {
		return "<w:" + element + " w:id=\"1\" w:author=\"" + author + "\" w:date=\"2026-12-14T00:00:00Z\"><w:r><w:t>x</w:t></w:r></w:"
				+ element + ">";
	}

	private static WordprocessingMLPackage pkg(String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		return pkg;
	}

	/** gold-n11's lone and lone-del: a lone author's ink is the first, D13438, whatever its only change. */
	@Test
	public void aLoneAuthorTakesTheFirstInk() throws Exception {
		assertEquals("D13438", AuthorInks.of(pkg("<w:p>" + rev("ins", "Solo Reviser") + "</w:p>")).hex("Solo Reviser"));
		assertEquals("D13438", AuthorInks.of(pkg("<w:p>" + rev("del", "Only Deleter") + "</w:p>")).hex("Only Deleter"));
	}

	/** gold-n11's authors-three: A inserts, B deletes, C makes a run bold: D13438, 0078D4, 5C2E91. */
	@Test
	public void authorsTakeSlotsInBodyOrderAFormattingChangesIncluded() throws Exception {
		String bold = "<w:r><w:rPr><w:b/><w:rPrChange w:id=\"3\" w:author=\"Author C\" w:date=\"2026-12-14T00:00:00Z\"><w:rPr/>"
				+ "</w:rPrChange></w:rPr><w:t>bold</w:t></w:r>";
		AuthorInks inks = AuthorInks.of(pkg("<w:p>" + rev("ins", "Author A") + rev("del", "Author B") + bold
				+ rev("ins", "Author B") + rev("del", "Author A") + "</w:p>"));
		assertEquals("D13438", inks.hex("Author A"));
		assertEquals("0078D4", inks.hex("Author B"));
		assertEquals("5C2E91", inks.hex("Author C"));
	}

	/** gold-n11's empty-author: the empty author's marks are 605E5C, and Named One still takes the first slot. */
	@Test
	public void theEmptyAuthorIsGreyAndTakesNoSlot() throws Exception {
		AuthorInks inks = AuthorInks.of(pkg("<w:p>" + rev("ins", "") + rev("del", "") + rev("ins", "Named One") + "</w:p>"));
		assertEquals("605E5C", inks.hex(""));
		assertEquals("605E5C", inks.hex(null));
		assertEquals("D13438", inks.hex("Named One"));
	}

	/**
	 * gold-n11's with-comments: Alice inserts, Carol inserts, Dave deletes; comments.xml lists Carol's, Bob's and
	 * Alice's comments. Word's marks: Alice D13438, Carol 0078D4, Dave 5C2E91; its balloons: Alice's D13438, Carol's
	 * 0078D4, Bob's 498205.
	 */
	@Test
	public void revisionAuthorsComeBeforeCommentAuthorsAndShareTheirSlots() throws Exception {
		WordprocessingMLPackage pkg = pkg("<w:p>" + rev("ins", "Alice Probe") + rev("ins", "Carol Probe") + rev("del", "Dave Probe")
				+ rev("del", "Alice Probe") + "</w:p>");
		CommentsPart cp = new CommentsPart();
		cp.setJaxbElement((Comments) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:comments " + W + ">"
				+ "<w:comment w:id=\"3\" w:author=\"Carol Probe\"><w:p/></w:comment>"
				+ "<w:comment w:id=\"2\" w:author=\"Bob Probe\"><w:p/></w:comment>"
				+ "<w:comment w:id=\"1\" w:author=\"Alice Probe\"><w:p/></w:comment></w:comments>")));
		pkg.getMainDocumentPart().addTargetPart(cp);
		AuthorInks inks = AuthorInks.of(pkg);
		assertEquals("D13438", inks.hex("Alice Probe"));
		assertEquals("0078D4", inks.hex("Carol Probe"));
		assertEquals("5C2E91", inks.hex("Dave Probe"));
		assertEquals("498205", inks.hex("Bob Probe"));
	}

	/**
	 * gold-n11's authors-parts: the body's Body One D13438 and Body Two 0078D4, then the header's author 5C2E91 (the
	 * footer's 498205 and the footnote's CC3595 follow in the probe).
	 */
	@Test
	public void theOtherPartsAuthorsComeAfterTheBodys() throws Exception {
		WordprocessingMLPackage pkg = pkg("<w:p>" + rev("ins", "Body One") + rev("del", "Body Two") + "</w:p>");
		HeaderPart hp = new HeaderPart();
		hp.setJaxbElement((Hdr) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:hdr " + W + "><w:p>" + rev("ins", "Head Author")
				+ "</w:p></w:hdr>")));
		pkg.getMainDocumentPart().addTargetPart(hp);
		AuthorInks inks = AuthorInks.of(pkg);
		assertEquals("D13438", inks.hex("Body One"));
		assertEquals("0078D4", inks.hex("Body Two"));
		assertEquals("5C2E91", inks.hex("Head Author"));
	}

	/** gold-n10's palette: 20 inks, then the first again; an author not met before takes the next free slot. */
	@Test
	public void thePaletteRepeatsAfterTwentyInks() {
		String[] authors = new String[21];
		for (int i = 0; i < authors.length; i++) authors[i] = "Ink Author " + i;
		AuthorInks inks = AuthorInks.of(Arrays.asList(authors), Collections.<String>emptyList(), false);
		assertEquals("D13438", inks.hex(authors[0]));
		assertEquals("8E562E", inks.hex(authors[19]));
		assertEquals("D13438", inks.hex(authors[20]));
		assertEquals(20, AuthorInks.palette().length);
		inks = AuthorInks.of(Arrays.asList("A"), Arrays.asList("B"), false);
		assertEquals("5C2E91", inks.hex("Met Later"));
		assertEquals("5C2E91", inks.hex("Met Later"));
	}

	/** gold-n10's names-people: with a people part, "Erin Probe [2]" and "erin probe" are Erin Probe. */
	@Test
	public void withAPeoplePartANameIsKnownLessItsSuffixInAnyCase() {
		AuthorInks inks = AuthorInks.of(Arrays.asList("Erin Probe"), Collections.<String>emptyList(), true);
		assertEquals(inks.hex("Erin Probe"), inks.hex("Erin Probe [2]"));
		assertEquals(inks.hex("Erin Probe"), inks.hex("erin probe"));
		inks = AuthorInks.of(Arrays.asList("Erin Probe"), Collections.<String>emptyList(), false);
		assertEquals("0078D4", inks.hex("Erin Probe [2]"));
	}
}
