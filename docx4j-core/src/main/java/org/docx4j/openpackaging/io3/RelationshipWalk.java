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
package org.docx4j.openpackaging.io3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;

/**
 * The state of a walk through a package along its relationships, depth first, as a load, a save and a Flat OPC
 * conversion make it: the relationships parts the walk is inside, outermost first, each with the place the walk
 * has reached in it.
 *
 * <p>The walks used to call themselves once per part along a chain of relationships (a part's relationships
 * walked from inside the walk of its parent's), so a package whose parts are chained a few thousand deep ran out
 * of thread stack.  With the path kept here, a walk takes one loop however deep the package is, and visits the
 * parts in the order it always has: each relationship of a relationships part in turn, and the whole of what a
 * target's own relationships reach before the next.  The first relationship to reach a part is still the one
 * which loads or writes it.</p>
 *
 * @since 17.3.8
 */
public final class RelationshipWalk {

	/** One relationships part on the walk's path, and how far through it the walk is */
	public static final class Frame {

		private final RelationshipsPart relationshipsPart;
		private final Iterator<Relationship> relationships;

		Frame(RelationshipsPart relationshipsPart) {
			this.relationshipsPart = relationshipsPart;
			// as it is now: a caller may give the part other relationships once the frame is made
			this.relationships = relationshipsPart.getRelationships().getRelationship().iterator();
		}

		public RelationshipsPart getRelationshipsPart() {
			return relationshipsPart;
		}

		public boolean hasNext() {
			return relationships.hasNext();
		}

		public Relationship next() {
			return relationships.next();
		}
	}

	/** What says which relationships part a walk failed in */
	public interface Message {
		String of(RelationshipsPart relationshipsPart);
	}

	/** The levels named, innermost and outermost, where a walk fails very deep */
	private static final int LEVELS_NAMED = 16;

	private final ArrayDeque<Frame> path = new ArrayDeque<Frame>();

	/** The walk goes into this relationships part next, before the rest of the one it is in */
	public void push(RelationshipsPart relationshipsPart) {
		path.push(new Frame(relationshipsPart));
	}

	/** The relationships part the walk is in; null when it is done */
	public Frame peek() {
		return path.peek();
	}

	/** The walk has finished the relationships part it was in */
	public void pop() {
		path.pop();
	}

	public boolean isEmpty() {
		return path.isEmpty();
	}

	public int depth() {
		return path.size();
	}

	/**
	 * What a walk which wraps a failure at each level throws for a failure at this frame: the exception wrapped
	 * once for the frame and once for each frame outside it, each wrapper saying which relationships part it was
	 * in, the outermost last (so the exception thrown names the package's own relationships).  That is what the
	 * walks threw when each level caught and wrapped the failure of the level inside it.  Where the path is deeper
	 * than twice {@value #LEVELS_NAMED} levels, the innermost and the outermost {@value #LEVELS_NAMED} are named,
	 * and the number between them given, so that the exception's chain of causes stays one which can be printed.
	 */
	public Docx4JException failedAt(Frame frame, Exception e, Message message) {
		List<Frame> levels = new ArrayList<Frame>();
		boolean inside = true; // frames nearer the top than the one which failed (there are none, as the walks are written)
		for (Frame f : path) {
			if (f == frame) inside = false;
			if (!inside) levels.add(f);
		}
		if (levels.isEmpty()) levels.add(frame);
		int n = levels.size();
		boolean all = n <= 2 * LEVELS_NAMED;
		Exception wrapped = e;
		for (int i = 0; i < n; i++) {
			if (!all && i >= LEVELS_NAMED && i < n - LEVELS_NAMED) continue;
			String text = message.of(levels.get(i).relationshipsPart);
			if (!all && i == n - LEVELS_NAMED) {
				text += " (" + (n - 2 * LEVELS_NAMED) + " levels of relationships between it and the part below are not named)";
			}
			wrapped = new Docx4JException(text, wrapped);
		}
		return (Docx4JException) wrapped;
	}

	/**
	 * The names of the parts a walk has dealt with, compared as OPC compares part names: without regard to case
	 * (ASCII; ISO/IEC 29500-2, part name equivalence).  A HashMap of name to name, as the walks have always kept,
	 * whose keys are looked up whatever their case; the value is the name as first put.
	 *
	 * <p>So a relationship whose target differs only in case from a part already loaded reaches that part, where
	 * it was taken for another, which the package then didn't hold.</p>
	 */
	@SuppressWarnings("serial")
	public static final class NamesHandled extends HashMap<String, String> {

		private static String key(Object name) {
			return name instanceof String ? ((String) name).toLowerCase(Locale.ROOT) : null;
		}

		@Override
		public String get(Object name) {
			return super.get(key(name));
		}

		@Override
		public boolean containsKey(Object name) {
			return super.containsKey(key(name));
		}

		@Override
		public String put(String name, String value) {
			String key = key(name);
			String before = super.get(key);
			if (before != null) return before; // the name as first put stands
			super.put(key, value);
			return null;
		}

		@Override
		public String remove(Object name) {
			return super.remove(key(name));
		}
	}
}
