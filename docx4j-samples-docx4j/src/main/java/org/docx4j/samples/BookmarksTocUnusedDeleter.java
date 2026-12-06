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
package org.docx4j.samples;

import java.io.File;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.Docx4J;
import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.McMode;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.wml.CTBookmark;
import org.docx4j.wml.CTMarkupRange;
import org.docx4j.wml.CTSimpleField;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.FldChar;
import org.docx4j.wml.Text;

import jakarta.xml.bind.JAXBElement;

/**
 * Removes the hidden _Toc bookmarks nothing in the document cites.
 *
 * Word gives each heading a TOC lists a hidden bookmark (_Toc...) for the TOC's entry to link to and to take its page
 * number from.  "Update entire table" replaces the bookmarks the TOC cites with new ones, but a bookmark nothing cites
 * any more stays: one left by deleting a TOC, or removing its \h switch (Microsoft's KB292151), or by an earlier TOC
 * update in another program (docx4j until 17.3.9 added one to each heading at every update, issue 708).  They are
 * harmless, but they pile up: thousands of them have been reported to stop Word finishing a TOC.
 *
 * A _Toc bookmark counts as cited, and is kept, if its name appears anywhere in the package other than its own
 * bookmarkStart: a hyperlink's w:anchor (a TOC entry's link), a field's instruction (PAGEREF, REF, NOTEREF,
 * HYPERLINK \l, TOC \b, GOTOBUTTON ...), a relationship's target, a drawing's hyperlink.  A complex field's
 * instruction is read whole where it is split across runs (a name can be), deleted instructions (w:delInstrText)
 * included.  Bookmarks of any other name are never touched.
 *
 * What it can't see: a reference from another document (an INCLUDETEXT or a link elsewhere naming this one's
 * bookmark), or from a macro.  Run it after updating the TOC, so that the TOC cites the bookmarks its headings hold now.
 *
 * Usage: BookmarksTocUnusedDeleter in.docx [out.docx] [--dry-run]
 *
 * @since 17.3.9
 */
public class BookmarksTocUnusedDeleter {

	private static final Pattern TOC_NAME = Pattern.compile("_Toc[A-Za-z0-9_]+");

	/** A bookmark's own start, which doesn't cite it */
	private static final Pattern BOOKMARK_START = Pattern.compile("<w:bookmarkStart\\b[^>]*>");

	public static void main(String[] args) throws Exception {

		boolean dryRun = false;
		List<String> files = new ArrayList<String>();
		for (String a : args) {
			if (a.equals("--dry-run")) dryRun = true;
			else files.add(a);
		}
		String input = files.size() > 0 ? files.get(0) : System.getProperty("user.dir") + "/sample-docs/toc.docx";
		String output = files.size() > 1 ? files.get(1) : System.getProperty("user.dir") + "/OUT_BookmarksTocUnusedDeleter.docx";

		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(input));

		// 1. What the package cites
		Set<String> cited = new HashSet<String>();
		for (Part part : pkg.getParts().getParts().values()) {
			if (part instanceof JaxbXmlPart) namesIn(((JaxbXmlPart<?>) part).getXML(), cited);
			RelationshipsPart rels = part.getRelationshipsPart(false);
			if (rels != null) namesIn(rels.getXML(), cited); // a drawing's hyperlink to a bookmark: Target="#_Toc..."
		}
		Map<String, Story> stories = stories(pkg);
		for (Story story : stories.values()) {
			for (String token : story.instructions.toString().split("[\\s\"]+")) {
				if (token.startsWith("_Toc")) cited.add(token); // a name split across runs, read whole
			}
		}

		// 2. Remove each _Toc bookmark nothing cites, its start and its end
		int removed = 0, kept = 0;
		for (Map.Entry<String, Story> e : stories.entrySet()) {
			Story story = e.getValue();
			Set<BigInteger> ids = new HashSet<BigInteger>();
			List<String> names = new ArrayList<String>();
			for (CTBookmark start : story.starts) {
				String name = start.getName();
				if (name == null || !name.startsWith("_Toc")) continue;
				if (cited.contains(name)) {
					kept++;
				} else {
					names.add(name);
					if (!dryRun) {
						remove(start);
						ids.add(start.getId());
					}
				}
			}
			if (!dryRun) {
				for (CTMarkupRange end : story.ends) {
					if (ids.contains(end.getId())) remove(end);
				}
			}
			removed += names.size();
			if (names.size() > 0) {
				System.out.println(e.getKey() + ": " + names.size() + (dryRun ? " to remove" : " removed")
						+ (dryRun ? ": " + names : ""));
			}
		}
		System.out.println("_Toc bookmarks nothing cites: " + removed + (dryRun ? " (dry run: nothing removed)" : " removed")
				+ "; cited, kept: " + kept);

		if (!dryRun && removed > 0) {
			Docx4J.save(pkg, new File(output));
			System.out.println("Saved " + output);
		}
	}

	private static void namesIn(String xml, Set<String> cited) {
		Matcher m = TOC_NAME.matcher(BOOKMARK_START.matcher(xml).replaceAll(""));
		while (m.find()) cited.add(m.group());
	}

	/** A part's bookmarks, and the text of its field instructions */
	private static class Story {
		List<CTBookmark> starts = new ArrayList<CTBookmark>();
		List<CTMarkupRange> ends = new ArrayList<CTMarkupRange>();
		StringBuilder instructions = new StringBuilder();
	}

	/** The parts which hold bookmarks: the document, its headers and footers, notes and comments */
	private static Map<String, Story> stories(WordprocessingMLPackage pkg) {
		Map<String, Story> stories = new LinkedHashMap<String, Story>();
		for (Part part : pkg.getParts().getParts().values()) {
			Object content = null;
			if (part instanceof MainDocumentPart) content = ((MainDocumentPart) part).getContent();
			else if (part instanceof HeaderPart) content = ((HeaderPart) part).getContent();
			else if (part instanceof FooterPart) content = ((FooterPart) part).getContent();
			else if (part instanceof FootnotesPart) content = ((FootnotesPart) part).getJaxbElement().getFootnote();
			else if (part instanceof EndnotesPart) content = ((EndnotesPart) part).getJaxbElement().getEndnote();
			else if (part instanceof CommentsPart) content = ((CommentsPart) part).getJaxbElement().getComment();
			if (content == null) continue;
			Story story = new Story();
			new TraversalUtil(content, new StoryWalker(story), McMode.ALL); // every branch of an mc:AlternateContent
			stories.put(part.getPartName().getName(), story);
		}
		return stories;
	}

	/** A walk which sees each element's name: a bookmarkEnd is told from other range ends by it */
	private static class StoryWalker extends TraversalUtil.CallbackImpl {

		private final Story story;

		StoryWalker(Story story) {
			this.story = story;
		}

		@Override
		public List<Object> apply(Object o) {
			if (o instanceof JAXBElement) {
				String name = ((JAXBElement<?>) o).getName().getLocalPart();
				Object value = ((JAXBElement<?>) o).getValue();
				if (name.equals("bookmarkStart")) story.starts.add((CTBookmark) value);
				else if (name.equals("bookmarkEnd")) story.ends.add((CTMarkupRange) value);
				else if (name.equals("instrText") || name.equals("delInstrText")) story.instructions.append(((Text) value).getValue());
			}
			Object u = XmlUtils.unwrap(o);
			if (u instanceof CTSimpleField && ((CTSimpleField) u).getInstr() != null) {
				story.instructions.append(' ').append(((CTSimpleField) u).getInstr()).append(' ');
			} else if (u instanceof FldChar) {
				story.instructions.append(' '); // a complex field's instruction ends at its separate (or end)
			}
			return null;
		}

		@Override // apply sees each child as it stands in its parent, a JAXBElement naming it
		public void walkJAXBElements(Object parent) {
			List<Object> children = getChildren(parent);
			if (children != null) {
				for (Object o : children) {
					apply(o);
					if (shouldTraverse(o)) walkJAXBElements(o);
				}
			}
		}
	}

	/** Removes a bookmark's start or end from the list it stands in (wrapped there in a JAXBElement) */
	private static void remove(CTMarkupRange range) {
		Object parent = range.getParent();
		List<?> siblings = parent instanceof List ? (List<?>) parent
				: parent instanceof ContentAccessor ? ((ContentAccessor) parent).getContent() : null;
		if (siblings == null) {
			System.err.println("Not removed (its parent is a " + (parent == null ? "null" : parent.getClass().getName()) + "): id " + range.getId());
			return;
		}
		for (int i = 0; i < siblings.size(); i++) {
			if (XmlUtils.unwrap(siblings.get(i)) == range) {
				siblings.remove(i);
				return;
			}
		}
	}
}
