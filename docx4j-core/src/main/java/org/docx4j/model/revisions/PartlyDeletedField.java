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
 * deleted, or over several paragraphs. Word deletes the field whole: its Accept All leaves nothing of it, neither code nor result, whichever of
 * its marks is deleted, and its Reject All leaves the field (round wd116, 31 December 2026, REQ-409). So the deletion
 * holding the mark takes the rest of the field with it when it is accepted ({@code Resolver}), and in the accepted
 * view ({@link ResolvedView}).
 *
 * <p>A field over several paragraphs of one list goes whole too, undeleted result and whole paragraphs included, and
 * what stands before it joins what stands after it in one paragraph, whether or not the marks between are tracked. That
 * paragraph keeps the last one's properties, as in any join (rounds cr043-mp1 and cr043-mf1). A mark moved away, and one
 * inserted, are left as they were.</p>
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
		/** The list the paragraph stands in. */
		final List<Object> blocks;
		Item(P p, List<Object> blocks, List<Object> owner, Object item, Object run, List<Object> runOwner, Object[] holders, Object del) {
			this.p = p;
			this.blocks = blocks;
			this.owner = owner;
			this.item = item;
			this.run = run;
			this.runOwner = runOwner;
			this.holders = holders;
			this.del = del;
		}
		/** The paragraph it is in now: a join may have moved it. */
		P paragraph() {
			Object parent = Trees.parentOf(holders.length > 0 ? holders[0] : run != null ? run : item);
			return parent instanceof P ? (P) parent : p;
		}
		boolean isIn(Object holder) {
			for (int h = 0; h < holders.length; h += 2) if (holders[h] == holder) return true;
			return false;
		}
	}

	private final List<Item> items;

	/** Whether it is over several paragraphs of one list. */
	private final boolean over;

	private PartlyDeletedField(List<Item> items, boolean over) {
		this.items = items;
		this.over = over;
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
				boolean over = begin.p != end.p && begin.blocks == end.blocks;
				if (begin.p != end.p && !over) {
					// its ends in different cells, or a cell or control and what is round it
					if (begin.del == null || end.del == null) continue;
					if (field[1] >= 0) last = field[1]; // its code only
				}
				List<Item> span = new ArrayList<Item>(all.subList(field[0], last + 1));
				boolean part = false;
				for (Item item : span) if (item.del == null) part = true;
				if (!part && !over) continue; // deleted whole: each w:del takes its own
				PartlyDeletedField found = new PartlyDeletedField(span, over);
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
			if (v instanceof P) collect((P) v, items, ((P) v).getContent(), new Object[0], null, out);
			else if (v != null) blocks(Trees.blockItems(v), out);
		}
	}

	private static void add(Map<Object, List<PartlyDeletedField>> out, Object del, PartlyDeletedField field) {
		List<PartlyDeletedField> list = out.get(del);
		if (list == null) out.put(del, list = new ArrayList<PartlyDeletedField>());
		list.add(field);
	}

	private static void collect(P p, List<Object> blocks, List<Object> list, Object[] holders, Object del, List<Item> out) {
		for (Object item : list) {
			Object v = Trees.unwrap(item);
			if (v instanceof R) {
				List<Object> content = ((R) v).getContent();
				for (Object o : content) out.add(new Item(p, blocks, content, o, item, list, holders, del));
				continue;
			}
			if (Trees.isRangeMarker(item)) continue; // a bookmark, a comment's range: judged by what they are round
			List<Object> inner = Trees.runItems(v);
			if (inner == null) {
				out.add(new Item(p, blocks, list, item, null, null, holders, del));
				continue;
			}
			Object[] in = Arrays.copyOf(holders, holders.length + 2);
			in[holders.length] = item;
			in[holders.length + 1] = list;
			collect(p, blocks, inner, in, Trees.revisionOf(item) == Revision.DEL ? v : del, out);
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

	/** Whether it is over several paragraphs, which it joins as it goes. */
	boolean isOverParagraphs() {
		return over;
	}

	/** Of a field over several paragraphs, what stands from its first paragraph up to its last one, range markers apart, as things are now. */
	private List<Object> blocksBeforeLast() {
		List<Object> out = new ArrayList<Object>();
		if (!over) return out;
		P first = items.get(0).paragraph(), last = items.get(items.size() - 1).paragraph();
		if (first == last) return out;
		boolean in = false;
		for (Object block : items.get(0).blocks) {
			Object v = Trees.unwrap(block);
			if (v == last) return in ? out : new ArrayList<Object>();
			if (v == first) in = true;
			if (in && !Trees.isRangeMarker(block)) out.add(block);
		}
		return new ArrayList<Object>(); // one of them is no longer in the list
	}

	/** The paragraphs that lose their marks with the field: all it is in but the last. */
	List<P> joined() {
		List<P> out = new ArrayList<P>();
		for (Object block : blocksBeforeLast()) if (Trees.unwrap(block) instanceof P) out.add((P) Trees.unwrap(block));
		return out;
	}

	/** The tables, controls and other blocks inside the field, which go with it. */
	List<Object> blocksInside() {
		List<Object> out = new ArrayList<Object>();
		for (Object block : blocksBeforeLast()) if (!(Trees.unwrap(block) instanceof P)) out.add(block);
		return out;
	}

	/** Takes the field away but for what is in {@code accepted}, the {@code w:del} being accepted, which goes by itself. */
	void remove(Resolver.Op op, Object accepted) {
		List<Object> blocks = items.get(0).blocks, before = blocksBeforeLast();
		for (Object block : before) if (!(Trees.unwrap(block) instanceof P)) op.remove(blocks, block);
		for (int i = items.size() - 1; i >= 0; i--) {
			Item item = items.get(i);
			if (item.del == accepted || (over && item.blocks != blocks)) continue; // the second: gone with its block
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
		for (Object block : before) {
			if (Trees.unwrap(block) instanceof P) op.joinWithNext(new TrackedChange.Para((P) Trees.unwrap(block), block, blocks));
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
