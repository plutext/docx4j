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
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.model.revisions.Trees.Revision;
import org.docx4j.wml.CTTrackChange;
import org.docx4j.wml.FldChar;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.STFldCharType;

/**
 * A complex field with its {@code begin} or its {@code end} in a {@code w:del}, and something in it that is not
 * deleted. Word deletes the field whole: its Accept All leaves nothing of it, neither code nor result, whichever of
 * its marks is deleted, and its Reject All leaves the field (round wd116, 31 December 2026, REQ-409). So the deletion
 * holding the mark takes the rest of the field with it when it is accepted ({@code Resolver}), and in the accepted
 * view ({@link ResolvedView}).
 *
 * <p>That was measured on a field in one paragraph. Of one over several, only the code goes, and where both its begin
 * and its end are deleted: a real document has such a field deleted but for {@code \* MERGEFORMAT}, which was left as an
 * instruction of no field. What is not deleted of its result stays, so no text goes that Word was not seen to take. A
 * mark moved away, and one inserted, are left as they were.</p>
 *
 * @since 17.3.10
 */
final class PartlyDeletedField {

	/** One thing in the paragraph: an item of a run, or a member that is no run (an equation). */
	private static final class Item {
		/** The run's content, or the list the member is in. */
		final List<Object> owner;
		final Object item;
		/** The run as it stands in its list, and that list; null for a member that is no run. */
		final Object run;
		final List<Object> runOwner;
		/** What it is in, outermost first: the members, each followed by the list it stands in. */
		final Object[] holders;
		/** The innermost {@code w:del} it is in, or null. */
		final Object del;
		final P p;
		Item(P p, List<Object> owner, Object item, Object run, List<Object> runOwner, Object[] holders, Object del) {
			this.p = p;
			this.owner = owner;
			this.item = item;
			this.run = run;
			this.runOwner = runOwner;
			this.holders = holders;
			this.del = del;
		}
		boolean isIn(Object holder) {
			for (int h = 0; h < holders.length; h += 2) if (holders[h] == holder) return true;
			return false;
		}
	}

	private final List<Item> items;

	private PartlyDeletedField(List<Item> items) {
		this.items = items;
	}

	/** A story's fields deleted in part, by the {@code w:del} (its value) that holds a begin or an end of theirs. */
	static Map<Object, List<PartlyDeletedField>> in(List<Object> story) {
		Map<Object, List<PartlyDeletedField>> out = new IdentityHashMap<Object, List<PartlyDeletedField>>();
		List<Item> all = new ArrayList<Item>();
		blocks(story, all);
		List<int[]> open = new ArrayList<int[]>(); // where each open field's begin is, and its separate
		for (int i = 0; i < all.size(); i++) {
			Object v = Trees.unwrap(all.get(i).item);
			if (!(v instanceof FldChar)) continue;
			STFldCharType type = ((FldChar) v).getFldCharType();
			if (type == STFldCharType.BEGIN) open.add(new int[] { i, -1 });
			else if (open.isEmpty()) continue;
			else if (type == STFldCharType.SEPARATE) {
				int[] field = open.get(open.size() - 1);
				if (field[1] < 0) field[1] = i;
			} else if (type == STFldCharType.END) {
				int[] field = open.remove(open.size() - 1);
				Item begin = all.get(field[0]), end = all.get(i);
				if (begin.del == null && end.del == null) continue;
				int last = i;
				if (begin.p != end.p) {
					if (begin.del == null || end.del == null) continue;
					if (field[1] >= 0) last = field[1]; // its code only
				}
				List<Item> span = new ArrayList<Item>(all.subList(field[0], last + 1));
				boolean part = false;
				for (Item item : span) if (item.del == null) part = true;
				if (!part) continue; // deleted whole: each w:del takes its own
				PartlyDeletedField found = new PartlyDeletedField(span);
				if (begin.del != null) add(out, begin.del, found);
				if (end.del != null && end.del != begin.del) add(out, end.del, found);
			}
		}
		return out;
	}

	private static void blocks(List<Object> items, List<Item> out) {
		if (items == null) return;
		for (Object item : items) {
			Object v = Trees.unwrap(item);
			if (v instanceof P) collect((P) v, ((P) v).getContent(), new Object[0], null, out);
			else if (v != null) blocks(Trees.blockItems(v), out);
		}
	}

	private static void add(Map<Object, List<PartlyDeletedField>> out, Object del, PartlyDeletedField field) {
		List<PartlyDeletedField> list = out.get(del);
		if (list == null) out.put(del, list = new ArrayList<PartlyDeletedField>());
		list.add(field);
	}

	private static void collect(P p, List<Object> list, Object[] holders, Object del, List<Item> out) {
		for (Object item : list) {
			Object v = Trees.unwrap(item);
			if (v instanceof R) {
				List<Object> content = ((R) v).getContent();
				for (Object o : content) out.add(new Item(p, content, o, item, list, holders, del));
				continue;
			}
			if (Trees.isRangeMarker(item)) continue; // a bookmark, a comment's range: judged by what they are round
			List<Object> inner = Trees.runItems(v);
			if (inner == null) {
				out.add(new Item(p, list, item, null, null, holders, del));
				continue;
			}
			Object[] in = Arrays.copyOf(holders, holders.length + 2);
			in[holders.length] = item;
			in[holders.length + 1] = list;
			collect(p, inner, in, Trees.revisionOf(item) == Revision.DEL ? v : del, out);
		}
	}

	/** What goes with the field, by identity: the values of the run items and other members in it that {@code w:del}s don't take. */
	List<Object> undeleted() {
		List<Object> out = new ArrayList<Object>();
		for (Item item : items) if (item.del == null) out.add(Trees.unwrap(item.item));
		return out;
	}

	/** The runs that go with the field whole: nothing in them is outside it, and no {@code w:del} takes them. */
	List<Object> undeletedRuns() {
		Map<Object, Integer> count = new IdentityHashMap<Object, Integer>();
		for (Item item : items) if (item.run != null && item.del == null) count.merge(Trees.unwrap(item.run), 1, Integer::sum);
		List<Object> out = new ArrayList<Object>();
		for (Map.Entry<Object, Integer> e : count.entrySet()) {
			if (((R) e.getKey()).getContent().size() == e.getValue()) out.add(e.getKey());
		}
		return out;
	}

	/** Takes the field away but for what is in {@code accepted}, the {@code w:del} being accepted, which goes by itself. */
	void remove(Resolver.Op op, Object accepted) {
		for (int i = items.size() - 1; i >= 0; i--) {
			Item item = items.get(i);
			if (item.del == accepted) continue;
			if (item.run == null) {
				op.remove(item.owner, item.item);
				continue;
			}
			// a run goes whole, unless something else is in it
			if (Trees.indexOf(item.owner, item.item) < 0) continue;
			op.removals.discard(op.story, item.item);
			Resolver.removeQuietly(item.owner, item.item);
			if (item.owner.isEmpty()) op.remove(item.runOwner, item.run);
		}
		// what the field was all of goes too: a revision, and a link or control that is inside the field
		Item begin = items.get(0), end = items.get(items.size() - 1);
		for (Item item : items) {
			for (int h = item.holders.length - 2; h >= 0; h -= 2) {
				Object holder = item.holders[h], v = Trees.unwrap(holder);
				List<Object> inner = Trees.runItems(v);
				if (v == accepted || inner == null || !inner.isEmpty()) continue;
				if (Trees.revisionOf(holder) == null && (begin.isIn(holder) || end.isIn(holder))) continue;
				@SuppressWarnings("unchecked")
				List<Object> owner = (List<Object>) item.holders[h + 1];
				op.remove(owner, holder);
			}
		}
	}

	/** The deletion a run item or member of a paragraph goes with, not being in one itself, by identity of its value. */
	static Map<Object, CTTrackChange> goingWith(List<Object> story) {
		Map<Object, CTTrackChange> out = new IdentityHashMap<Object, CTTrackChange>();
		for (Map.Entry<Object, List<PartlyDeletedField>> e : in(story).entrySet()) {
			for (PartlyDeletedField field : e.getValue()) {
				for (Object v : field.undeleted()) if (!out.containsKey(v)) out.put(v, (CTTrackChange) e.getKey());
			}
		}
		return out;
	}
}
