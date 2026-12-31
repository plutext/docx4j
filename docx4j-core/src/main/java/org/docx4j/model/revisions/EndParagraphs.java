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

import java.util.List;

import org.docx4j.wml.Body;
import org.docx4j.wml.CTTxbxContent;
import org.docx4j.wml.P;
import org.docx4j.wml.Tbl;

/**
 * The last paragraph of the body or of a text box whose mark was inserted, rejected. Word's Reject All takes the
 * paragraph away when nothing is left in it, after a paragraph or, in the body, a table; with text left it stays, with
 * no paragraph properties (round core-ts-last-mark, 31 December 2026). A table cell and a content control keep one
 * empty paragraph. Not measured, and left as they were: a note, a comment, a header or footer, a deleted mark accepted,
 * and a paragraph after anything else.
 *
 * @since 17.3.10
 */
final class EndParagraphs {

	private EndParagraphs() {}

	/** Whether the paragraph is directly in a body or a text box, and ends no section of its own. */
	static boolean endsStory(P p) {
		Object parent = Trees.parentOf(p);
		return (parent instanceof Body || parent instanceof CTTxbxContent) && (p.getPPr() == null || p.getPPr().getSectPr() == null);
	}

	/** Whether the emptied paragraph goes when {@code before} is the block before it: something must be left that can be last. */
	static boolean canGoAfter(Object before, P p) {
		return before instanceof P || (before instanceof Tbl && Trees.parentOf(p) instanceof Body);
	}

	/** Settles one, once everything before it is resolved. */
	static void settle(P p, Story story, Removals removals) {
		if (!endsStory(p)) return;
		List<Object> list = Resolver.listOf(Trees.parentOf(p));
		int at = -1;
		for (int i = 0; list != null && i < list.size(); i++) if (Trees.unwrap(list.get(i)) == p) at = i;
		if (at < 0) return;
		for (int i = at + 1; i < list.size(); i++) if (!Trees.isRangeMarker(list.get(i))) return; // not the last
		boolean emptied = true;
		for (Object o : p.getContent()) if (!Trees.isRangeMarker(o)) emptied = false;
		int b = at - 1;
		while (b >= 0 && Trees.isRangeMarker(list.get(b))) b--;
		Object before = b < 0 ? null : Trees.unwrap(list.get(b));
		if (emptied && !canGoAfter(before, p)) return;
		if (p.getPPr() != null) removals.discard(story, p.getPPr());
		if (!emptied) {
			p.setPPr(null);
			return;
		}
		// range markers it held, a bookmark's or a comment's end, stay where they stood
		List<Object> markers = p.getContent();
		list.remove(at);
		if (before instanceof P) {
			Trees.setParents(markers, before);
			((P) before).getContent().addAll(markers);
		} else {
			Trees.setParents(markers, Trees.parentOf(p));
			list.addAll(at, markers);
		}
	}
}
