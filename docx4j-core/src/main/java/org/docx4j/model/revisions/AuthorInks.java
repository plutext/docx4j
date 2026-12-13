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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.wml.Comments;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The ink Word gives each author when it prints markup "by author": one map for a document, which its tracked
 * changes and its comment balloons both draw from, so that a balloon and its author's marks agree (docx4j CR-100
 * &#xa7;3.5, bridge rounds gold-n10 and gold-n11).
 *
 * <ul>
 * <li><b>The palette</b> is 20 inks, then they repeat (gold-n10's palette probe, 30 authors).</li>
 * <li><b>The slots</b> go to authors in the order a newly launched Word meets them: the main document's revision
 * authors first, in body order (an insertion's, a deletion's, a move's and a formatting change's alike), then the
 * comment authors in the comments part's order. Word carries its slots across the documents one process opens;
 * docx4j takes a fresh Word's.</li>
 * <li><b>A lone author</b> takes the first ink, D13438, whether its only change is an insertion, a deletion or
 * formatting (gold-n11's lone, lone-del).</li>
 * <li><b>The empty author</b> takes grey 605E5C, a fixed ink, and no slot.</li>
 * <li><b>With a people part</b> an author is known by its name less a " [n]" suffix, in any case; without one, by
 * the name as written (gold-n10's names and names-people).</li>
 * <li><b>The other parts' revision authors</b> (a header's, a footer's, the footnotes') come after the main
 * document's, in the order the main document relates those parts (gold-n11's authors-parts: the body's two authors,
 * then the header's, the footer's and the footnote's). Whether they come before a comment's author isn't measured;
 * here they come after.</li>
 * </ul>
 *
 * @since 17.3.9
 */
public final class AuthorInks {

	private static final Logger log = LoggerFactory.getLogger(AuthorInks.class);

	/** Word's author inks in slot order, a fresh Word's (0xRRGGBB). */
	private static final int[] PALETTE = { 0xD13438, 0x0078D4, 0x5C2E91, 0x498205, 0xCC3595, 0x7160E8, 0x038387, 0x6D5700,
		0xCF0F1F, 0x4E6AED, 0xB146C2, 0x394146, 0x0B6A0B, 0xCA5010, 0x750B1C, 0x5D5A58, 0x881798, 0x69797E, 0x005B70,
		0x8E562E };

	/** The ink of an author with no name. */
	public static final int NO_AUTHOR = 0x605E5C;

	/**
	 * The ink of moved text on Word for Windows, whoever moved it: green, the text moved away struck through twice
	 * and the text moved in underlined twice (gold-n11's marks: Rev Two's moves beside its 0078D4 insertions).
	 */
	public static final int MOVED = 0x2C6234;

	/** The palette, a copy. */
	public static int[] palette() {
		return PALETTE.clone();
	}

	private final Map<String, Integer> inks = new LinkedHashMap<>();
	private final boolean people;
	/** The next free slot. */
	private int next;

	private AuthorInks(List<String> met, boolean people) {
		this.people = people;
		// With a people part a name met in another case takes a slot of its own but shows the first spelling's ink:
		// gold-n10's names-people, where "erin probe" drew Erin Probe's D13438 and Gail Probe, met after it, the 4th
		// slot's 498205 (fitted to that one probe)
		Set<String> spellings = new HashSet<>();
		int slot = 0;
		for (String a : met) {
			if (a == null || a.isEmpty() || !spellings.add(people ? unsuffixed(a) : a)) continue;
			inks.putIfAbsent(key(a, people), PALETTE[slot++ % PALETTE.length]);
		}
		this.next = slot;
	}

	/**
	 * The inks of a document whose main story meets {@code revisionAuthors} in that order and whose comments part
	 * lists {@code commentAuthors} in that order; {@code people} where the package has a people part.
	 */
	public static AuthorInks of(List<String> revisionAuthors, List<String> commentAuthors, boolean people) {
		List<String> met = new ArrayList<>();
		if (revisionAuthors != null) met.addAll(revisionAuthors);
		if (commentAuthors != null) met.addAll(commentAuthors);
		return new AuthorInks(met, people);
	}

	/** The inks of a package as a newly launched Word gives them. */
	public static AuthorInks of(WordprocessingMLPackage pkg) {
		MainDocumentPart main = pkg == null ? null : pkg.getMainDocumentPart();
		if (main == null) return of(null, null, false);
		List<String> met = new ArrayList<>(revisionAuthors(main));
		met.addAll(commentAuthors(main));
		met.addAll(otherPartsRevisionAuthors(main));
		return new AuthorInks(met, hasPeoplePart(pkg));
	}

	/** The revision authors of the parts the main document relates (headers, footers, notes), in its relationships'
	 *  order, each part's in its own order. */
	static List<String> otherPartsRevisionAuthors(MainDocumentPart main) {
		List<String> out = new ArrayList<>();
		try {
			if (main.getRelationshipsPart(false) == null) return out;
			for (org.docx4j.relationships.Relationship r : main.getRelationshipsPart(false).getRelationships().getRelationship()) {
				org.docx4j.openpackaging.parts.Part p = main.getRelationshipsPart(false).getPart(r);
				if (p instanceof org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart
						|| p instanceof org.docx4j.openpackaging.parts.WordprocessingML.FooterPart
						|| p instanceof org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart
						|| p instanceof org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart) {
					authors(XmlUtils.marshaltoString(((org.docx4j.openpackaging.parts.JaxbXmlPart<?>) p).getJaxbElement(), true,
							false), out);
				}
			}
		} catch (Exception e) {
			log.debug("Other parts' revision authors not read: " + e.getMessage());
		}
		return out;
	}

	private static void authors(String xml, List<String> out) {
		java.util.regex.Matcher m = REVISION_AUTHOR.matcher(xml);
		while (m.find()) {
			String a = m.group(1).replace("&quot;", "\"").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">")
					.replace("&amp;", "&");
			if (!out.contains(a)) out.add(a);
		}
	}

	/** The author's ink, 0xRRGGBB: its slot's, the next free slot's for an author not met before, grey for none. */
	public synchronized int ink(String author) {
		if (author == null || author.isEmpty()) return NO_AUTHOR;
		return inks.computeIfAbsent(key(author, people), a -> PALETTE[next++ % PALETTE.length]);
	}

	/** The ink as six hex digits. */
	public String hex(String author) {
		return String.format("%06X", ink(author));
	}

	/**
	 * The name an author's ink is kept under. With a people part, the name less a " [n]" suffix (Word's for a second
	 * identity under one name), in any case; without one, the name as written.
	 */
	public static String key(String author, boolean people) {
		return people ? unsuffixed(author).toLowerCase(Locale.ROOT) : author;
	}

	private static String unsuffixed(String author) {
		return author.replaceFirst(" \\[\\d+\\]$", "");
	}

	/** The revision elements whose authors take ink slots, as Word meets them in the main document. */
	private static final java.util.regex.Pattern REVISION_AUTHOR = java.util.regex.Pattern.compile(
			"<w:(?:ins|del|moveFrom|moveTo|rPrChange|pPrChange|sectPrChange|tblPrChange|tblPrExChange|trPrChange|tcPrChange"
					+ "|tblGridChange|cellIns|cellDel|cellMerge|numberingChange)\\b[^>]*?\\bw:author=\"([^\"]*)\"");

	/**
	 * The main document's revision authors in body order, each once: a fresh Word gives them ink slots before the
	 * comment authors (gold-n10's revisions: insertion, deletion and formatting authors took slots 1 to 4, the comment
	 * authors 5 to 9, a comment before an insertion included).
	 */
	public static List<String> revisionAuthors(MainDocumentPart main) {
		List<String> out = new ArrayList<>();
		try {
			authors(XmlUtils.marshaltoString(main.getJaxbElement(), true, false), out);
		} catch (RuntimeException e) {
			log.debug("Revision authors not read: " + e.getMessage());
		}
		return out;
	}

	/** The comments' authors, in the comments part's order (one for each comment). */
	public static List<String> commentAuthors(MainDocumentPart main) {
		List<String> out = new ArrayList<>();
		CommentsPart cp = main.getCommentsPart();
		if (cp == null) return out;
		try {
			for (Comments.Comment c : cp.getContents().getComment()) {
				if (c.getId() != null) out.add(c.getAuthor() == null ? "" : c.getAuthor());
			}
		} catch (Exception e) {
			log.debug("Comment authors not read: " + e.getMessage());
		}
		return out;
	}

	/** Whether the package has a people part (w15:people): Word then knows authors by name less " [n]", in any case. */
	public static boolean hasPeoplePart(WordprocessingMLPackage pkg) {
		for (org.docx4j.openpackaging.parts.Part p : pkg.getParts().getParts().values()) {
			if (p instanceof org.docx4j.openpackaging.parts.WordprocessingML.PeoplePart) return true;
		}
		return false;
	}
}
