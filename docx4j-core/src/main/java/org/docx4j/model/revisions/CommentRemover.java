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

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsExtendedPart;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsExtensiblePart;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsIdsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.DocumentPart;
import org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.GlossaryDocumentPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.WordprocessingML.PeoplePart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.w15.CTPerson;
import org.docx4j.wml.CTMoveBookmark;
import org.docx4j.wml.CTTrackChange;
import org.docx4j.wml.CommentRangeEnd;
import org.docx4j.wml.CommentRangeStart;
import org.docx4j.wml.R;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Removes all the comments from a document (CR-104).
 *
 * <pre>
 * int removed = CommentRemover.removeAll(pkg);
 * pkg.save(file);
 * </pre>
 *
 * <p>Taking the comment markers out of the text ({@link org.docx4j.finders.CommentFinder}) is not enough: the
 * comments' text and authors are in parts of their own, and stay in the file.</p>
 *
 * @since 17.3.10
 */
public final class CommentRemover {

	/** The part in which Word keeps the tasks assigned in comments; docx4j has no class for it. */
	static final String DOCUMENT_TASKS = "http://schemas.microsoft.com/office/2019/05/relationships/documenttasks";

	private CommentRemover() {}

	/**
	 * Removes every comment, replies and resolved ones included: its markers in the text (the body, headers,
	 * footers, notes, text boxes, both branches of an {@code mc:AlternateContent}), the comments parts, and the
	 * tasks assigned in them; and the same in the glossary document (building blocks). A tracked insertion or
	 * deletion that held a comment's reference and nothing else goes with it.
	 *
	 * <p>The document's list of people ({@code people.xml}) keeps those who made the tracked changes it still has, as
	 * Word's own Delete All Comments leaves it, and goes where there are none.</p>
	 *
	 * <p>This is not an anonymiser: the authors of tracked changes stay. Embedded documents, and
	 * {@code w:altChunk}s not yet converted, are not looked into. See {@link org.docx4j.anon.Anonymize}.</p>
	 *
	 * <p>{@link TrackedChange}s listed before this are stale after it.</p>
	 *
	 * @return how many comments there were, each reply counted
	 * @throws Docx4JException where a part can't be read, in which case nothing has been removed; or where a
	 *     comments part can't be taken out of the package
	 */
	public static int removeAll(WordprocessingMLPackage pkg) throws Docx4JException {

		// read everything first, so that a part which can't be read stops this before it changes anything
		List<Object> roots = new ArrayList<Object>();
		List<DocumentPart<?>> documents = new ArrayList<DocumentPart<?>>();
		int comments = 0;
		for (Part part : new ArrayList<Part>(pkg.getParts().getParts().values())) {
			if (part instanceof MainDocumentPart || part instanceof GlossaryDocumentPart) documents.add((DocumentPart<?>) part);
			if (part instanceof MainDocumentPart || part instanceof GlossaryDocumentPart || part instanceof HeaderPart
					|| part instanceof FooterPart || part instanceof FootnotesPart || part instanceof EndnotesPart) {
				roots.add(((JaxbXmlPart<?>) part).getContents());
			} else if (part instanceof CommentsPart) {
				comments += ((CommentsPart) part).getContents().getComment().size();
			} else if (part instanceof PeoplePart) {
				((PeoplePart) part).getContents();
			}
		}

		for (Object root : roots) sweep(root, 0);

		Set<String> authors = authorsOfTrackedChanges(roots);
		Removals removals = new Removals(pkg);
		for (DocumentPart<?> document : documents) {
			RelationshipsPart rels = document.getRelationshipsPart(false);
			if (rels == null) continue;
			for (Relationship rel : new ArrayList<Relationship>(rels.getRelationships().getRelationship())) {
				if ("External".equals(rel.getTargetMode())) continue;
				Part part = rels.getPart(rel);
				String type = typeToDrop(part, rel, authors);
				if (type != null) removals.dropPart(document, part, type);
			}
		}
		Generation.of(pkg).advance();

		for (Part part : pkg.getParts().getParts().values()) {
			if (part instanceof CommentsPart) {
				throw new Docx4JException("Comments remain in " + part.getPartName().getName() + ", which another part refers to");
			}
		}
		return comments;
	}

	/** The relationship type under which its document holds a part that goes, or null for one that stays. */
	private static String typeToDrop(Part part, Relationship rel, Set<String> authors) throws Docx4JException {
		if (part instanceof CommentsPart) return Namespaces.COMMENTS;
		if (part instanceof CommentsExtendedPart) return Namespaces.COMMENTS_EXTENDED;
		if (part instanceof CommentsIdsPart) return Namespaces.COMMENTS_IDS;
		if (part instanceof CommentsExtensiblePart) return Namespaces.COMMENTS_EXTENSIBLE;
		if (part instanceof PeoplePart) {
			List<CTPerson> people = ((PeoplePart) part).getContents().getPerson();
			people.removeIf(person -> !authors.contains(person.getAuthor()));
			return people.isEmpty() ? Namespaces.OFFICE_2011_PEOPLE : null;
		}
		return part != null && DOCUMENT_TASKS.equals(rel.getType()) ? DOCUMENT_TASKS : null;
	}

	private static Set<String> authorsOfTrackedChanges(List<Object> roots) {
		Set<String> authors = new HashSet<String>();
		for (Object root : roots) {
			Trees.walk(root, new Trees.Visitor() {
				@Override boolean enter(Object value, Object item) {
					if (value instanceof CTTrackChange) authors.add(((CTTrackChange) value).getAuthor());
					else if (value instanceof CTMoveBookmark) authors.add(((CTMoveBookmark) value).getAuthor());
					return true;
				}
			});
		}
		return authors;
	}

	// --- the markers ---------------------------------------------------------------------------------

	/** Takes the markers out of every list under the value. */
	private static void sweep(Object value, int depth) {
		value = Trees.unwrap(value);
		if (value == null || value instanceof String || depth > 400) return;
		if (value instanceof List) {
			@SuppressWarnings("unchecked")
			List<Object> list = (List<Object>) value;
			for (int i = list.size() - 1; i >= 0; i--) {
				Object item = list.get(i);
				Object v = Trees.unwrap(item);
				if (isMarker(v) || isReferenceRun(v)) {
					list.remove(i);
					continue;
				}
				// a w:ins (w:del, w:moveFrom, w:moveTo) this empties goes; one that was empty is not ours to touch
				List<Object> revised = Trees.revisionOf(item) == null ? null : Trees.runItems(v);
				boolean held = revised != null && !revised.isEmpty();
				sweep(v, depth + 1);
				if (held && revised.isEmpty()) list.remove(i);
			}
			return;
		}
		if (value instanceof Node) {
			sweepDom((Node) value);
			return;
		}
		Package p = value.getClass().getPackage();
		if (p == null || !p.getName().startsWith("org.docx4j.")) return;
		for (Field f : Trees.fieldsOf(value.getClass())) {
			try {
				sweep(f.get(value), depth + 1);
			} catch (IllegalAccessException e) {
				continue;
			}
		}
	}

	private static boolean isMarker(Object v) {
		return v instanceof CommentRangeStart || v instanceof CommentRangeEnd || v instanceof R.CommentReference
				|| (v instanceof Element && isMarkerElement((Element) v));
	}

	/** A run that holds a comment's reference and nothing else. */
	private static boolean isReferenceRun(Object v) {
		if (!(v instanceof R) || ((R) v).getContent().isEmpty()) return false;
		for (Object o : ((R) v).getContent()) {
			if (!(Trees.unwrap(o) instanceof R.CommentReference)) return false;
		}
		return true;
	}

	/** Content docx4j has no classes for, in a branch of an mc:AlternateContent say, is held as DOM. */
	private static void sweepDom(Node node) {
		for (Node child = node.getFirstChild(), next; child != null; child = next) {
			next = child.getNextSibling();
			if (child instanceof Element && isMarkerElement((Element) child)) node.removeChild(child);
			else sweepDom(child);
		}
	}

	private static boolean isMarkerElement(Element e) {
		if (!Trees.W_NS.equals(e.getNamespaceURI())) return false;
		String name = e.getLocalName();
		return "commentRangeStart".equals(name) || "commentRangeEnd".equals(name) || "commentReference".equals(name);
	}
}
