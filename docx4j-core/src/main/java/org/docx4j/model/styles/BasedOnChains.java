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
package org.docx4j.model.styles;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.docx4j.wml.Style;

/**
 * The style each style is in effect based on, as Word has it once it has loaded the styles: a w:basedOn chain is
 * followed for a limited number of levels, counted from its root, and a style which would be a level deeper is
 * based on the default style of its type instead.
 *
 * <p><b>Word's rule</b> (Word 16.0.20326, measured; Word's own save writes the styles so):</p>
 * <ul>
 * <li>A chain's root is at level 1: a style with no w:basedOn, or whose w:basedOn names no style.</li>
 * <li>Each style is one level below the style it is based on.</li>
 * <li>A style which would be at level {@value #MAX_LEVEL} + 1 is based on the default style of its type instead
 * (Normal for a paragraph style, Default Paragraph Font for a character style), one level below that.</li>
 * </ul>
 * <p>So a long chain is cut into pieces of at most {@value #MAX_LEVEL} levels, whatever the order of the styles in
 * the part.  Paragraph styles S1 to S60, each based on the one before and S1 on Normal: S23 and S45 are based on
 * Normal; S22 has everything S1 has, S23 nothing of S1 to S22, S44 reaches S23, and S60 reaches S45.  Character
 * styles C1 to C60, C1 based on nothing: C24 and C46 are based on Default Paragraph Font.</p>
 *
 * <p>For table and numbering styles the rule has not been measured; the same is applied to them, by type.</p>
 *
 * <p><b>What is not followed.</b> When it lays a document out, Word also works a style's formatting out at the
 * style's first use, following at most 14 styles then, and keeps the result; so what a style deeper than that gets
 * from the styles above it depends on which style was used first.  docx4j does not copy that: its output would
 * depend on the order of its own walks.  The difference shows only in a chain deeper than 14 whose deeper styles
 * are used before the shallower ones.</p>
 *
 * <p><b>Where the styles don't make a chain.</b> A cycle (styles based on each other) is broken at the one of
 * its styles which comes first in the styles part: that style is a root, and the others follow from it, so the
 * answer is the same wherever a walk starts ({@link #inCycle(String)} says which styles hang from one).  Where the
 * default style of a type is itself below the style to be based on it, or is as deep as the limit, that style is
 * a root.</p>
 *
 * <p>Each style is worked out once and kept ({@link #clear()} forgets, for styles which have changed); a chain is
 * followed in a loop, not by recursion, so a chain of any length costs its length once.  Safe for use by several
 * threads.</p>
 *
 * @since 17.3.8
 */
public final class BasedOnChains {

	/** The most levels of a w:basedOn chain, its root the first: Word's limit */
	public static final int MAX_LEVEL = 23;

	/** The styles, and the default style of each type, as the holder of the styles has them */
	public interface Source {

		/** The style of this id; null for none */
		Style style(String styleId);

		/**
		 * The id of the default style of a type ({@code paragraph}, {@code character}, {@code table},
		 * {@code numbering}); null for none
		 */
		String defaultStyleId(String type);

		/**
		 * Where the style comes in the styles part, for breaking a cycle at its first style: any number which
		 * orders the styles; asked only of the styles of a cycle
		 */
		int position(String styleId);
	}

	private static final class Entry {
		final String base; // the id of the style it is in effect based on; null for a root
		final int level;
		final boolean cyclic; // it, or a style above it, is where a cycle was broken

		Entry(String base, int level, boolean cyclic) {
			this.base = base;
			this.level = level;
			this.cyclic = cyclic;
		}
	}

	private final Source source;
	private final Map<String, Entry> known = new ConcurrentHashMap<String, Entry>();
	/** The styles a cycle was broken at: their w:basedOn is not followed */
	private final Set<String> broken = ConcurrentHashMap.newKeySet();

	public BasedOnChains(Source source) {
		this.source = source;
	}

	/**
	 * Over a map of the styles by id, a cycle broken at the style which comes first in the list (the styles part's
	 * order; null: by id).
	 *
	 * <p>The default styles as given; and for one not given (null), the style of that type the styles declare as
	 * the default (w:default), found among them, and for a character style, failing that, the one whose id is
	 * DefaultParagraphFont, if there is one.  Nothing is added to the styles: a styles part with no default
	 * character style has none here.  (StyleDefinitionsPart.getDefaultCharacterStyle() makes one and adds it to the
	 * part, so its answer is not one to pass in from code which only reads.)</p>
	 */
	public static BasedOnChains of(final Map<String, Style> byId, final Style defaultParagraph,
			final Style defaultCharacter, final Style defaultTable, final List<Style> inPartOrder) {
		return new BasedOnChains(new Source() {
			private Map<String, Integer> positions;

			@Override
			public Style style(String styleId) {
				return byId.get(styleId);
			}

			@Override
			public String defaultStyleId(String type) {
				Style d = "paragraph".equals(type) ? defaultParagraph
						: "character".equals(type) ? defaultCharacter
						: "table".equals(type) ? defaultTable : null;
				if (d != null) return d.getStyleId();
				if (type == null) return null;
				// the one the styles declare, found without adding anything to them
				for (Style s : inPartOrder != null ? inPartOrder : byId.values()) {
					if (s != null && type.equals(s.getType()) && s.isDefault() && s.getStyleId() != null) return s.getStyleId();
				}
				if ("character".equals(type)) {
					Style usual = byId.get("DefaultParagraphFont");
					if (usual != null && "character".equals(usual.getType())) return usual.getStyleId();
				}
				return null;
			}

			@Override
			public synchronized int position(String styleId) {
				if (inPartOrder == null) return 0;
				if (positions == null) {
					positions = new HashMap<String, Integer>();
					int i = 0;
					for (Style s : inPartOrder) {
						if (s != null && s.getStyleId() != null) positions.putIfAbsent(s.getStyleId(), i);
						i++;
					}
				}
				Integer p = positions.get(styleId);
				return p == null ? Integer.MAX_VALUE : p;
			}
		});
	}

	/**
	 * Over the styles of a styles part (of two with one id, the later, as the property resolver has them), the
	 * default styles as given, or for one not given (null) as the styles declare it, found without adding anything
	 * to them; a cycle broken at its first style in the part.
	 */
	public static BasedOnChains of(org.docx4j.wml.Styles styles, Style defaultParagraph, Style defaultCharacter,
			Style defaultTable) {
		Map<String, Style> byId = new HashMap<String, Style>();
		for (Style s : styles.getStyle()) {
			if (s.getStyleId() != null) byId.put(s.getStyleId(), s);
		}
		return of(byId, defaultParagraph, defaultCharacter, defaultTable, styles.getStyle());
	}

	/** Forgets what has been worked out: for styles added, changed or removed since */
	public void clear() {
		synchronized (this) {
			known.clear();
			broken.clear();
		}
	}

	/**
	 * The id of the style this one is in effect based on: the style its w:basedOn names, or the default style of
	 * its type where that would put it past the limit; null for a root, and for an id which names no style.
	 */
	public String effectiveBase(String styleId) {
		Entry e = entry(styleId);
		return e == null ? null : e.base;
	}

	/** The style's level, its chain's root being 1; 0 for an id which names no style */
	public int level(String styleId) {
		Entry e = entry(styleId);
		return e == null ? 0 : e.level;
	}

	/**
	 * Whether the style is one of a cycle of w:basedOn, or is based (however far up) on one: its chain was broken
	 * to give an answer.
	 */
	public boolean inCycle(String styleId) {
		Entry e = entry(styleId);
		return e != null && e.cyclic;
	}

	/**
	 * The style and the styles it is in effect based on, the style itself first: never more than
	 * {@value #MAX_LEVEL}.  Empty for an id which names no style.
	 */
	public List<Style> chain(String styleId) {
		List<Style> chain = new ArrayList<Style>();
		String id = styleId;
		// the levels fall by one at each step, so this ends; the count is a second assurance
		for (int i = 0; id != null && i <= MAX_LEVEL; i++) {
			Style s = source.style(id);
			if (s == null) break;
			chain.add(s);
			id = effectiveBase(id);
		}
		return chain;
	}

	private Entry entry(String styleId) {
		if (styleId == null) return null;
		Entry e = known.get(styleId);
		if (e != null) return e;
		synchronized (this) {
			return resolve(styleId, new HashSet<String>());
		}
	}

	/** Marks a walk which met a style another walk, outside it, is in the middle of */
	private static final Entry BLOCKED = new Entry(null, -1, false);

	/**
	 * Works out styleId and every style above it not yet known, and keeps them.
	 *
	 * @param outer the styles walks outside this one are in the middle of (this one is working out a default style
	 *              for one of them): meeting one means the default is below the style to be based on it
	 * @return the style's entry; null for no such style; {@link #BLOCKED} where the walk met a style in outer
	 *         (nothing is kept then)
	 */
	private Entry resolve(String styleId, Set<String> outer) {
		for (;;) { // again from the start each time a cycle is found and broken
			Entry e = known.get(styleId);
			if (e != null) return e;
			if (source.style(styleId) == null) return null;

			// up the raw chain, to a style already known, a root, or a style met before on this walk
			List<String> path = new ArrayList<String>(); // styleId first
			Map<String, Integer> onPath = new HashMap<String, Integer>();
			Entry above = null; // the entry of the style the top of the path is based on; null: the top is a root
			String aboveId = null;
			String cycleAt = null;
			String id = styleId;
			while (true) {
				if (outer.contains(id)) return BLOCKED;
				Style s = source.style(id);
				if (s == null) break; // the style below it names no style: a root
				Entry k = known.get(id);
				if (k != null) {
					above = k;
					aboveId = id;
					break;
				}
				if (onPath.containsKey(id)) {
					cycleAt = id;
					break;
				}
				onPath.put(id, path.size());
				path.add(id);
				if (broken.contains(id) || s.getBasedOn() == null || s.getBasedOn().getVal() == null) break; // a root
				id = s.getBasedOn().getVal();
			}

			if (cycleAt != null) {
				// the styles from cycleAt to the end of the path are based on each other in a ring: the one which
				// comes first in the part is made a root, and the walk begun again
				String first = null;
				int firstAt = Integer.MAX_VALUE;
				for (int i = onPath.get(cycleAt); i < path.size(); i++) {
					String member = path.get(i);
					int at = source.position(member);
					if (first == null || at < firstAt || (at == firstAt && member.compareTo(first) < 0)) {
						first = member;
						firstAt = at;
					}
				}
				broken.add(first);
				continue;
			}

			// down the path from its top, each style a level below the one above it; each is kept as it is worked
			// out (a style lower on the path may be based on it as its type's default), and until then is one this
			// walk is in the middle of
			Set<String> inProgress = new HashSet<String>(outer);
			inProgress.addAll(path);
			Entry mineLast = null;
			Entry parent = above;
			String parentId = aboveId;
			for (int i = path.size() - 1; i >= 0; i--) {
				String at = path.get(i);
				boolean cyclic = broken.contains(at) || (parent != null && parent.cyclic);
				Entry mine;
				if (parent == null) {
					mine = new Entry(null, 1, cyclic);
				} else if (parent.level + 1 <= MAX_LEVEL) {
					mine = new Entry(parentId, parent.level + 1, cyclic);
				} else {
					mine = rebased(at, inProgress, cyclic);
				}
				// kept, also where this walk is working a default style out for a walk outside it: nothing here
				// depends on that walk's unfinished styles (it would have been BLOCKED)
				known.put(at, mine);
				inProgress.remove(at);
				mineLast = mine;
				parent = mine;
				parentId = at;
			}
			return mineLast; // the path's first style, styleId, is the last worked out
		}
	}

	/** The entry of a style which would be past the limit: based on the default style of its type, if it can be */
	private Entry rebased(String styleId, Set<String> inProgress, boolean cyclic) {
		Style s = source.style(styleId);
		String defaultId = s == null || s.getType() == null ? null : source.defaultStyleId(s.getType());
		if (defaultId == null || defaultId.equals(styleId) || inProgress.contains(defaultId)) {
			return new Entry(null, 1, cyclic); // no default; or it is this style; or it is below this style
		}
		Entry d = resolve(defaultId, inProgress);
		if (d == null || d == BLOCKED || d.level + 1 > MAX_LEVEL) {
			return new Entry(null, 1, cyclic); // no such style; or it is below this one; or as deep as the limit
		}
		return new Entry(defaultId, d.level + 1, cyclic || d.cyclic);
	}
}
