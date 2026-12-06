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
package org.docx4j.diff;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.pageseeder.diffx.token.XMLToken;
import org.pageseeder.diffx.token.XMLTokenType;
import org.pageseeder.diffx.xml.Sequence;

/**
 * Aligns the text of two sequences by its words, whatever runs it is in, before they are diffed, and from that
 * alignment gives the two the same run boundaries, says which run is which, and which word is which (CR-096
 * phase 5 and its revision 5b).
 * <p>
 * <b>Why.</b>  The diff is of XML tokens, and its algorithm knows nothing of runs or words:
 * <ul>
 * <li>text is matched only inside elements which are themselves matched, so not across a run boundary which one
 * side alone has: an older sentence in one run, the newer with one word of it made bold (three runs), had
 * everything after the bold word deleted and inserted again;</li>
 * <li>every w:r start tag equals every other, and so do the tags inside two runs, so a run's tags were taken from
 * one run and its text from another;</li>
 * <li>among alignments as long as each other, its walk takes the first it meets, which puts a change before the
 * equal word it could follow.</li>
 * </ul>
 * <b>The text.</b>  Each side is read as a stream of entries: the tokens ({@link WordTokens}) of each run of text
 * (a w:r holding its properties and one w:t, as {@link Differencer#mergeRuns} leaves text); a run holding only a
 * w:tab or only a w:br, which is a delimiter as a space is; and a run holding only a w:softHyphen, which doesn't
 * end a word: the word runs on across it (Word replaces "data", soft hyphen, "base" whole when "base" becomes
 * "bank"; but the U+00AD character is a token of its own, WordTokens).  Anything else between two runs (a bookmark,
 * a hyperlink's tags, a paragraph's, a run of any other content) is a barrier: nothing is aligned across it but
 * other barriers.
 * <p>
 * <b>The alignment.</b>  A longest common subsequence of the words (and barriers).  Among alignments as long as
 * each other, the one keeping most delimiters beside its matched words is taken (older "; l next" keeps its "l"
 * with the newer's "l" after a semicolon, not with one in the middle of new text); then
 * the earlier of two equal words is kept, so that a change goes as late as it can, as Word puts it:
 * "siduvo siduvo tugola" against "siduvo tugola" deletes the second siduvo; "kilo kilo kilo" against "kilo lima
 * kilo" replaces the middle one (CR-096 section 3.10).  Between two matched words, what the two sides have is one
 * changed stretch, less the delimiters they share at its start and at its end, which are matched too (a space, a
 * comma, a tab).
 * <p>
 * <b>What is made of it.</b>
 * <ul>
 * <li><i>Run boundaries.</i>  For each place where one side has a boundary between two runs: the other side's run
 * of text is split once, before the match of the nearest matched token after the boundary; or, where the token
 * right before the boundary is matched and the one right after it isn't, after that one's match.  A split closes
 * the run's w:t and w:r and opens them again, with the run's own attributes and properties: the same text in two
 * runs formatted alike, which is no change.  The diff then finds a run for a run, and writes a difference in their
 * properties as it always did (a w:rPrChange).</li>
 * <li><i>A changed stretch in more than one run</i> on either side (it crosses a formatting boundary, or holds a
 * tab, a break or a soft hyphen): both sides are split at its two ends, and its runs are matched with nothing.
 * They are then deleted whole and inserted whole, the deleted first, each with its own formatting, as Word writes
 * such a stretch: older "alpha ", bold "bravo", " charlie delta" against "alpha echo foxtrot delta" is "bravo"
 * deleted, " charlie" deleted, "echo foxtrot" inserted.  Until 5b the space at the boundary was kept inside the
 * stretch, and a tab or break between two changed words was kept between them.</li>
 * <li><i>Which run is which</i> ({@link Runs}): a run's partner is the run of the other side holding most of the
 * words its own are matched with, where that is mutual; a tab's or break's, the one it is matched with.</li>
 * <li><i>Which word is which</i>: for each word, the word of the other side it is matched with.  The diff is held
 * to both ({@link EditScript}).</li>
 * </ul>
 * <b>Provisional</b>, unmeasured in Word: a boundary inside a word ("f" bold, "ox" not, against "fox") is not
 * a place the other side's word is split at; a boundary in or beside changed text splits the other side at the
 * nearest matched tokens; a tab, break or soft hyphen inside a run of text (not in a run of its own) makes that
 * run a barrier.
 *
 * @since 17.3.8
 */
final class RunBoundaries {

	private RunBoundaries() {}

	private static final String W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	/** The most cells of the alignment's table: over it, the sequences are left as they are */
	private static final long MOST_CELLS = 4000000L;

	/** A run's partner where it may be matched with no run: it lies in a changed stretch of several runs */
	static final int NONE = -2;

	private static final int TEXT = 0, TAB = 1, BREAK = 2, SOFT_HYPHEN = 3;

	private static boolean isW(XMLToken token, XMLTokenType type, String local) {
		if (token.getType() != type || !W_NS.equals(token.getNamespaceURI())) return false;
		String name = token.getName();
		return local.equals(name) || (name != null && name.endsWith(":" + local));
	}

	/** One side: its tokens, its runs, and its text as a stream of entries */
	private static final class Side {
		final List<XMLToken> tokens;
		/** each run: {its w:r's index, its first text token's, its w:t end tag's, its kind, its w:r end tag's} */
		final List<int[]> runs = new ArrayList<int[]>();
		final List<String> value = new ArrayList<String>(); // an entry's text; null for a barrier
		final List<Integer> token = new ArrayList<Integer>(); // its token's index (a tab's or break's: its run's)
		final List<Integer> run = new ArrayList<Integer>(); // its run's index in runs; -1 for a barrier
		/** the units: {first entry, entry after the last}; a word (with the soft hyphens and words it runs on to), a delimiter, a barrier */
		final List<int[]> units = new ArrayList<int[]>();
		final List<String> key = new ArrayList<String>(); // a unit's text; null for a barrier
		final List<Boolean> anchor = new ArrayList<Boolean>(); // whether it is a word or a barrier
		int[] unitMatch; // for each unit, the other side's unit it is matched with, or -1
		int[] match; // for each entry, likewise

		Side(List<XMLToken> tokens) {
			this.tokens = tokens;
			boolean barrier = true; // (nothing before the first run)
			for (int i = 0; i < tokens.size(); ) {
				int[] r = textRun(i);
				if (r == null) r = specialRun(i);
				if (r == null) {
					if (!barrier) {
						value.add(null);
						token.add(i);
						run.add(-1);
						barrier = true;
					}
					// Any other run (one holding a drawing, an object, a picture, alternate content, or text with
					// something else) is a barrier whole, all its descendants with it: the runs of a text box's
					// paragraphs inside it are no text of this level.  (Read flat, a word in a text box was matched
					// with a word of the other side's own run, a match the script can't write through the nesting:
					// diffx's walk threw NoSuchElementException.)  A text box's content is diffed on its own.
					if (isW(tokens.get(i), XMLTokenType.START_ELEMENT, "r")) {
						int depth = 0;
						for (; i < tokens.size(); i++) {
							XMLTokenType type = tokens.get(i).getType();
							if (type == XMLTokenType.START_ELEMENT) depth++;
							else if (type == XMLTokenType.END_ELEMENT && --depth == 0) break;
						}
					}
					i++;
					continue;
				}
				if (r[3] == TEXT) {
					for (int k = r[1]; k < r[2]; k++) {
						value.add(tokens.get(k).getValue());
						token.add(k);
						run.add(runs.size());
						barrier = false;
					}
				} else {
					StringBuilder v = new StringBuilder(r[3] == TAB ? "\t" : r[3] == BREAK ? "\n" : "\u00ad");
					for (int k = r[1] + 1; k < r[2]; k++) v.append(tokens.get(k).getName()).append('=').append(tokens.get(k).getValue()).append(' ');
					value.add(v.toString());
					token.add(r[0]);
					run.add(runs.size());
					barrier = false;
				}
				runs.add(r);
				i = r[4] + 1;
			}
			for (int e = 0; e < value.size(); ) {
				int end = e + 1;
				String v = value.get(e);
				boolean word = v != null && kind(e) == TEXT && WordTokens.isWord(v);
				if (word) {
					StringBuilder k = new StringBuilder(v);
					// a word runs on across a soft hyphen in a run of its own
					while (end + 1 < value.size() && kind(end) == SOFT_HYPHEN && kind(end + 1) == TEXT && WordTokens.isWord(value.get(end + 1))) {
						k.append(value.get(end)).append(value.get(end + 1));
						end += 2;
					}
					v = k.toString();
				}
				units.add(new int[] { e, end });
				key.add(v);
				anchor.add(v == null || word);
				e = end;
			}
		}

		int kind(int entry) {
			int r = run.get(entry);
			return r < 0 ? -1 : runs.get(r)[3];
		}

		/** Skips a run's start tag, its attributes and its properties: the index of what follows, from the start tag's */
		private int content(int i) {
			int n = tokens.size(), j = i + 1;
			while (j < n && tokens.get(j).getType() == XMLTokenType.ATTRIBUTE) j++;
			if (j < n && isW(tokens.get(j), XMLTokenType.START_ELEMENT, "rPr")) {
				int depth = 0;
				for (; j < n; j++) {
					XMLTokenType type = tokens.get(j).getType();
					if (type == XMLTokenType.START_ELEMENT) depth++;
					else if (type == XMLTokenType.END_ELEMENT && --depth == 0) break;
				}
				j++;
			}
			return j;
		}

		/** The run of text starting at this token, or null: a w:r start tag, its attributes, a w:rPr or none, one w:t of text */
		private int[] textRun(int i) {
			int n = tokens.size();
			if (!isW(tokens.get(i), XMLTokenType.START_ELEMENT, "r")) return null;
			int j = content(i);
			if (j >= n || !isW(tokens.get(j), XMLTokenType.START_ELEMENT, "t")) return null;
			j++;
			while (j < n && tokens.get(j).getType() == XMLTokenType.ATTRIBUTE) j++;
			int from = j;
			while (j < n && tokens.get(j).getType() == XMLTokenType.TEXT) j++;
			if (j + 1 >= n || tokens.get(j).getType() != XMLTokenType.END_ELEMENT || tokens.get(j + 1).getType() != XMLTokenType.END_ELEMENT) return null;
			return new int[] { i, from, j, TEXT, j + 1 };
		}

		/** The run starting at this token which holds only a w:tab, a w:br or a w:softHyphen, or null: [1] is that element's index, [2] its end tag's */
		private int[] specialRun(int i) {
			int n = tokens.size();
			if (!isW(tokens.get(i), XMLTokenType.START_ELEMENT, "r")) return null;
			int j = content(i);
			if (j >= n) return null;
			int kind = isW(tokens.get(j), XMLTokenType.START_ELEMENT, "tab") ? TAB : isW(tokens.get(j), XMLTokenType.START_ELEMENT, "br") ? BREAK
					: isW(tokens.get(j), XMLTokenType.START_ELEMENT, "softHyphen") ? SOFT_HYPHEN : -1;
			if (kind < 0) return null;
			int e = j + 1;
			while (e < n && tokens.get(e).getType() == XMLTokenType.ATTRIBUTE) e++;
			if (e + 1 >= n || tokens.get(e).getType() != XMLTokenType.END_ELEMENT || tokens.get(e + 1).getType() != XMLTokenType.END_ELEMENT) return null;
			return new int[] { i, j, e, kind, e + 1 };
		}
	}

	/** A changed stretch: each side's entries, {newer's first, after its last, older's first, after its last} */
	private static List<int[]> align(Side a, Side b, boolean label, boolean tiesLate) {
		List<Integer> wa = new ArrayList<Integer>(), wb = new ArrayList<Integer>(); // the anchors: unit indexes
		for (int u = 0; u < a.units.size(); u++) if (a.anchor.get(u)) wa.add(u);
		for (int u = 0; u < b.units.size(); u++) if (b.anchor.get(u)) wb.add(u);
		int n = wa.size(), m = wb.size(), start = 0, end = 0;
		// A typed label kept alone (CR-096 5d, R20): the two sides' first word, which is the same, and the full stop
		// after it; nothing after them is matched but the white space which follows, as far as the two have the same.
		boolean labelled = label && n > 0 && m > 0 && wa.get(0) == 0 && wb.get(0) == 0 && a.key.get(0) != null
				&& same(a, 0, b, 0) && a.units.size() > 1 && b.units.size() > 1 && ".".equals(a.key.get(1)) && ".".equals(b.key.get(1));
		if (labelled) {
			a.unitMatch = new int[a.units.size()];
			b.unitMatch = new int[b.units.size()];
			java.util.Arrays.fill(a.unitMatch, -1);
			java.util.Arrays.fill(b.unitMatch, -1);
			int u = 0;
			while (u < a.units.size() && u < b.units.size() && a.key.get(u) != null && a.key.get(u).equals(b.key.get(u))
					&& (u < 2 || afterALabel(a.key.get(u)))) {
				a.unitMatch[u] = u;
				b.unitMatch[u] = u;
				u++;
			}
			List<int[]> rest = new ArrayList<int[]>();
			if (u < a.units.size() || u < b.units.size()) {
				rest.add(new int[] { u < a.units.size() ? a.units.get(u)[0] : a.value.size(), a.value.size(),
						u < b.units.size() ? b.units.get(u)[0] : b.value.size(), b.value.size() });
			}
			entries(a, b);
			entries(b, a);
			return rest;
		}
		// the common start and end, taken without the table: equal words with equal delimiters between them (a word
		// equal to the next but with other delimiters before it may not be the one to match: beside)
		while (start < n && start < m && same(a, wa.get(start), b, wb.get(start)) && sameBetween(a, wa.get(start), b, wb.get(start), -1)) start++;
		while (end < n - start && end < m - start && same(a, wa.get(n - 1 - end), b, wb.get(m - 1 - end))
				&& sameBetween(a, wa.get(n - 1 - end), b, wb.get(m - 1 - end), 1)) end++;
		int rows = n - start - end, columns = m - start - end;
		if ((long) rows * columns > MOST_CELLS) return null;
		List<int[]> pairs = new ArrayList<int[]>();
		for (int k = 0; k < start; k++) pairs.add(new int[] { k, k });
		// the table: the most words matched; among those, the most delimiters kept beside them (beside)
		int[][] longest = new int[rows + 1][columns + 1];
		for (int i = rows - 1; i >= 0; i--) {
			for (int j = columns - 1; j >= 0; j--) {
				int best = Math.max(longest[i + 1][j], longest[i][j + 1]);
				if (same(a, wa.get(start + i), b, wb.get(start + j))) {
					best = Math.max(best, longest[i + 1][j + 1] + WORD + beside(a, wa.get(start + i), b, wb.get(start + j)));
				}
				longest[i][j] = best;
			}
		}
		// the walk: a match as soon as one is as good as any (the earlier of two equal words)
		for (int i = 0, j = 0; i < rows && j < columns; ) {
			if (same(a, wa.get(start + i), b, wb.get(start + j))
					&& longest[i][j] == longest[i + 1][j + 1] + WORD + beside(a, wa.get(start + i), b, wb.get(start + j))) {
				pairs.add(new int[] { start + i, start + j });
				i++;
				j++;
			} else if (longest[i + 1][j] >= longest[i][j + 1]) {
				i++;
			} else {
				j++;
			}
		}
		for (int k = end; k > 0; k--) pairs.add(new int[] { n - k, m - k });
		// Ties go late: where the anchor before a matched one, on either side, is equal to it and has no match,
		// that one is matched instead (the common end taken above, and the table's walk, may have kept the later).
		for (int p = 0; tiesLate && p < pairs.size(); p++) {
			int[] pair = pairs.get(p);
			int[] before = p == 0 ? new int[] { -1, -1 } : pairs.get(p - 1);
			// (only where the other side has no word of its own there: "kilo kilo kilo" against "kilo lima kilo"
			// replaces the middle one, and keeps the last)
			// and the one before keeps as many delimiters beside it)
			while (pair[1] - 1 == before[1] && pair[0] - 1 > before[0] && same(a, wa.get(pair[0] - 1), a, wa.get(pair[0]))
					&& beside(a, wa.get(pair[0] - 1), b, wb.get(pair[1])) >= beside(a, wa.get(pair[0]), b, wb.get(pair[1]))) pair[0]--;
			while (pair[0] - 1 == before[0] && pair[1] - 1 > before[1] && same(b, wb.get(pair[1] - 1), b, wb.get(pair[1]))
					&& beside(a, wa.get(pair[0]), b, wb.get(pair[1] - 1)) >= beside(a, wa.get(pair[0]), b, wb.get(pair[1]))) pair[1]--;
		}
		for (int p = pairs.size() - 1; !tiesLate && p >= 0; p--) { // (the other way: the later of two equal words kept)
			int[] pair = pairs.get(p);
			int[] after = p == pairs.size() - 1 ? new int[] { n, m } : pairs.get(p + 1);
			while (pair[1] + 1 == after[1] && pair[0] + 1 < after[0] && same(a, wa.get(pair[0] + 1), a, wa.get(pair[0]))
					&& beside(a, wa.get(pair[0] + 1), b, wb.get(pair[1])) >= beside(a, wa.get(pair[0]), b, wb.get(pair[1]))) pair[0]++;
			while (pair[0] + 1 == after[0] && pair[1] + 1 < after[1] && same(b, wb.get(pair[1] + 1), b, wb.get(pair[1]))
					&& beside(a, wa.get(pair[0]), b, wb.get(pair[1] + 1)) >= beside(a, wa.get(pair[0]), b, wb.get(pair[1]))) pair[1]++;
		}
		if (keptStretches != KEEP_ALL) absorb(a, wa, b, wb, pairs);
		a.unitMatch = new int[a.units.size()];
		b.unitMatch = new int[b.units.size()];
		java.util.Arrays.fill(a.unitMatch, -1);
		java.util.Arrays.fill(b.unitMatch, -1);
		for (int[] pair : pairs) {
			a.unitMatch[wa.get(pair[0])] = wb.get(pair[1]);
			b.unitMatch[wb.get(pair[1])] = wa.get(pair[0]);
		}
		// each stretch between two matched anchors: the delimiters the two share at its start and end are matched
		List<int[]> stretches = new ArrayList<int[]>();
		for (int p = 0; p <= pairs.size(); p++) {
			int ua = p == 0 ? 0 : wa.get(pairs.get(p - 1)[0]) + 1, ub = p == 0 ? 0 : wb.get(pairs.get(p - 1)[1]) + 1;
			int ea = p == pairs.size() ? a.units.size() : wa.get(pairs.get(p)[0]), eb = p == pairs.size() ? b.units.size() : wb.get(pairs.get(p)[1]);
			while (ua < ea && ub < eb && !a.anchor.get(ua) && !b.anchor.get(ub) && a.key.get(ua).equals(b.key.get(ub))) {
				a.unitMatch[ua] = ub;
				b.unitMatch[ub++] = ua++;
			}
			while (ua < ea && ub < eb && !a.anchor.get(ea - 1) && !b.anchor.get(eb - 1) && a.key.get(ea - 1).equals(b.key.get(eb - 1))) {
				a.unitMatch[--ea] = --eb;
				b.unitMatch[eb] = ea;
			}
			if (ua < ea || ub < eb) {
				stretches.add(new int[] { ua < a.units.size() ? a.units.get(ua)[0] : a.value.size(), ea > ua ? a.units.get(ea - 1)[1] : (ua < a.units.size() ? a.units.get(ua)[0] : a.value.size()),
						ub < b.units.size() ? b.units.get(ub)[0] : b.value.size(), eb > ub ? b.units.get(eb - 1)[1] : (ub < b.units.size() ? b.units.get(ub)[0] : b.value.size()) });
			}
		}
		entries(a, b);
		entries(b, a);
		return stretches;
	}

	/** Whether a unit is white space: a space of any kind, or a tab (the element's entry, or the character) */
	private static boolean afterALabel(String key) {
		for (int i = 0; i < key.length(); ) {
			int cp = key.codePointAt(i);
			if (i == 0 && cp == '\t') return true; // (a w:tab's entry: the character, then its attributes)
			if (!Character.isWhitespace(cp) && !Character.isSpaceChar(cp)) return false;
			i += Character.charCount(cp);
		}
		return key.length() > 0;
	}

	/** {@link #keptStretches}: every kept word stays kept */
	static final int KEEP_ALL = 0;
	/** {@link #keptStretches}: each kept stretch is weighed against the changes right beside it, by its words */
	static final int EACH_STRETCH = 1;
	/** {@link #keptStretches}: the kept text between a paragraph's first change and its last is weighed as one */
	static final int CHANGED_MIDDLE = 2;

	/**
	 * What becomes of words both sides have which lie between two changes (CR-096 5c, R16).  Word doesn't keep every
	 * such word: older ".. of merchantable quality and that they conform to the specification in every respect.",
	 * newer ".. of satisfactory quality.", is one deletion and one insertion between "of " and the full stop, though
	 * "quality" is in both.  Its test is the 2/15 by which it pairs paragraphs (section 3.4), inside the paragraph.
	 * <p>
	 * {@link #CHANGED_MIDDLE}, the rule: the paragraph's changed middle (from its first change to its last, the
	 * delimiters the two sides share at its two ends left out) keeps its kept words only if what the two middles
	 * have in common, in order, is more than 2/15 of the longer; else the middle is one deletion and one insertion.
	 * Exactly 2/15 is not kept.  So a single word kept between a replaced word and a long deleted tail goes, and the
	 * single words kept through a paragraph rewritten around them stay, each a twelfth of what surrounds it, because
	 * together they are enough.  What is before the first change and after the last is never touched.
	 * <p>
	 * The unit is PROVISIONAL.  It is the pairing measure's: characters, each run of letters or digits and each
	 * punctuation mark a token, white space not counted; but with a word's letters and its digits two tokens
	 * ("alpha10" against "amber10" share "10").  Of the 69 paragraphs of Word's redlines which have kept words
	 * between two changes (rounds 1, 2, 5, 8, 11 and 12), this fits 67.  Counting words fits 66, characters of words
	 * 65, the pairing measure's tokens as they are 66, and with spaces counted 64.  The two it doesn't fit: a
	 * paragraph at exactly 2/15 which Word keeps (another at exactly 2/15 it doesn't), and a six-word paragraph
	 * rewritten but for "of", which Word pairs and this measure doesn't.
	 * <p>
	 * {@link #EACH_STRETCH}, each stretch of kept words against the changes on its two sides, by words, was the first
	 * reading: it fits the rounds made for it and contradicts 81 kept stretches of earlier rounds.  It is kept for
	 * comparison, with {@link #KEEP_ALL} (every kept word stays, as until 5c).
	 */
	static int keptStretches = CHANGED_MIDDLE;

	/** Takes out of the pairs the kept words which {@link #keptStretches} doesn't keep */
	private static void absorb(Side a, List<Integer> wa, Side b, List<Integer> wb, List<int[]> pairs) {
		boolean again = true;
		while (again) {
			again = false;
			// The stretches of kept words: {first pair, pair after the last, the newer's unmatched words before it, the
			// older's}.  A barrier ends a segment (a paragraph, where the sequence holds several): each segment has
			// its stretches, the unmatched words after its last one {newer's, older's}, and the anchors it ends at.
			int n = pairs.size();
			List<List<int[]>> segments = new ArrayList<List<int[]>>();
			List<int[]> tails = new ArrayList<int[]>(), ends = new ArrayList<int[]>();
			List<int[]> stretches = new ArrayList<int[]>();
			int[] open = null;
			for (int p = 0; p <= n; p++) {
				int[] before = p == 0 ? new int[] { -1, -1 } : pairs.get(p - 1);
				int[] pair = p == n ? new int[] { wa.size(), wb.size() } : pairs.get(p);
				int ga = pair[0] - before[0] - 1, gb = pair[1] - before[1] - 1;
				boolean barrierPair = p < n && a.key.get(wa.get(pair[0])) == null, barrierInGap = false;
				for (int k = before[0] + 1; k < pair[0]; k++) barrierInGap |= a.key.get(wa.get(k)) == null;
				for (int k = before[1] + 1; k < pair[1]; k++) barrierInGap |= b.key.get(wb.get(k)) == null;
				if (p == n || barrierPair || barrierInGap) {
					if (open != null) stretches.add(open);
					if (!stretches.isEmpty()) {
						segments.add(stretches);
						// (an unmatched barrier in the gap: what is around it is not weighed)
						tails.add(barrierInGap ? new int[] { 0, 0 } : new int[] { ga, gb });
						ends.add(pair);
					}
					stretches = new ArrayList<int[]>();
					open = p < n && !barrierPair ? new int[] { p, p + 1, 0, 0 } : null;
					continue;
				}
				if (open != null && ga == 0 && gb == 0) {
					open[1] = p + 1;
				} else {
					if (open != null) stretches.add(open);
					open = new int[] { p, p + 1, ga, gb };
				}
			}
			List<int[]> gone = new ArrayList<int[]>(); // the pairs to take out: {first, after the last}
			for (int g = 0; g < segments.size(); g++) {
				List<int[]> seg = segments.get(g);
				int[] tail = tails.get(g);
				if (keptStretches == EACH_STRETCH) {
					// the stretch with the smallest share first; then everything is measured again
					int worst = -1;
					long worstK = 0, worstL = 1;
					for (int i = 0; i < seg.size(); i++) {
						int[] st = seg.get(i);
						int[] after = i + 1 < seg.size() ? new int[] { seg.get(i + 1)[2], seg.get(i + 1)[3] } : tail;
						if (st[2] + st[3] == 0 || after[0] + after[1] == 0) continue; // a change on one side only
						long k = st[1] - st[0], l = Math.max(st[2] + k + after[0], st[3] + k + after[1]);
						if (15 * k > 2 * l) continue;
						if (worst < 0 || k * worstL < worstK * l) {
							worst = i;
							worstK = k;
							worstL = l;
						}
					}
					if (worst >= 0) {
						gone.add(new int[] { seg.get(worst)[0], seg.get(worst)[1] });
						again = true;
					}
					continue;
				}
				// from the first change to the last: the first stretch with a change before it, the last with one after
				int first = -1, last = -1;
				for (int i = 0; i < seg.size(); i++) {
					int[] after = i + 1 < seg.size() ? new int[] { seg.get(i + 1)[2], seg.get(i + 1)[3] } : tail;
					if (first < 0 && seg.get(i)[2] + seg.get(i)[3] > 0) first = i;
					if (after[0] + after[1] > 0) last = i;
				}
				if (first < 0 || last < first) continue;
				// the middle's units on each side: after the pair before it, up to the pair after it (or the segment's end)
				int pb = seg.get(first)[0] - 1, pa = seg.get(last)[1];
				int[] end = last + 1 < seg.size() ? pairs.get(pa) : ends.get(g);
				int a0 = (pb >= 0 ? wa.get(pairs.get(pb)[0]) : -1) + 1, b0 = (pb >= 0 ? wb.get(pairs.get(pb)[1]) : -1) + 1;
				int a1 = end[0] < wa.size() ? wa.get(end[0]) : a.units.size(), b1 = end[1] < wb.size() ? wb.get(end[1]) : b.units.size();
				// less the delimiters the two share at its start and its end
				while (a0 < a1 && b0 < b1 && !a.anchor.get(a0) && !b.anchor.get(b0) && a.key.get(a0).equals(b.key.get(b0))) {
					a0++;
					b0++;
				}
				while (a0 < a1 && b0 < b1 && !a.anchor.get(a1 - 1) && !b.anchor.get(b1 - 1) && a.key.get(a1 - 1).equals(b.key.get(b1 - 1))) {
					a1--;
					b1--;
				}
				List<String> ta = measured(a, a0, a1), tb = measured(b, b0, b1);
				if ((long) ta.size() * tb.size() > MOST_CELLS) continue;
				long la = 0, lb = 0;
				for (String t : ta) la += t.codePointCount(0, t.length());
				for (String t : tb) lb += t.codePointCount(0, t.length());
				if (15 * inCommon(ta, tb) <= 2 * Math.max(la, lb)) gone.add(new int[] { seg.get(first)[0], seg.get(last)[1] });
			}
			for (int g = gone.size() - 1; g >= 0; g--) {
				for (int p = gone.get(g)[1] - 1; p >= gone.get(g)[0]; p--) pairs.remove(p);
			}
		}
	}

	/**
	 * The measure's tokens of a side's units: of a word, each run of letters and each run of digits; each punctuation
	 * mark; no white space (nor a tab, a break or a soft hyphen).
	 */
	private static List<String> measured(Side side, int from, int to) {
		List<String> out = new ArrayList<String>();
		for (int u = from; u < to; u++) {
			for (int e = side.units.get(u)[0]; e < side.units.get(u)[1]; e++) {
				String v = side.value.get(e);
				if (v == null || side.kind(e) != TEXT) continue;
				int start = -1;
				boolean digits = false;
				for (int i = 0; i < v.length(); ) {
					int cp = v.codePointAt(i), next = i + Character.charCount(cp);
					if (Character.isLetterOrDigit(cp)) {
						boolean digit = Character.isDigit(cp);
						if (start >= 0 && digit != digits) {
							out.add(v.substring(start, i));
							start = -1;
						}
						if (start < 0) {
							start = i;
							digits = digit;
						}
					} else {
						if (start >= 0) out.add(v.substring(start, i));
						start = -1;
						if (!Character.isWhitespace(cp) && !Character.isSpaceChar(cp)) out.add(v.substring(i, next));
					}
					i = next;
				}
				if (start >= 0) out.add(v.substring(start));
			}
		}
		return out;
	}

	/** The characters of the tokens two lists have in common, in order (the heaviest common subsequence) */
	private static long inCommon(List<String> x, List<String> y) {
		long[] row = new long[y.size() + 1];
		for (int i = x.size() - 1; i >= 0; i--) {
			long diagonal = 0; // row[j + 1] of the row below
			for (int j = y.size() - 1; j >= 0; j--) {
				long below = row[j];
				long best = Math.max(row[j], row[j + 1]);
				if (x.get(i).equals(y.get(j))) best = Math.max(best, diagonal + x.get(i).codePointCount(0, x.get(i).length()));
				diagonal = below;
				row[j] = best;
			}
		}
		return row[0];
	}

	/** Whether the delimiters between a unit and the anchor before it (step -1) or after it (1) are the same on the two sides */
	private static boolean sameBetween(Side a, int ua, Side b, int ub, int step) {
		for (int k = step; ; k += step) {
			boolean endA = ua + k < 0 || ua + k >= a.units.size() || a.anchor.get(ua + k);
			boolean endB = ub + k < 0 || ub + k >= b.units.size() || b.anchor.get(ub + k);
			if (endA || endB) return endA && endB;
			if (!a.key.get(ua + k).equals(b.key.get(ub + k))) return false;
		}
	}

	/**
	 * What a matched word weighs in the alignment's table: more than all the delimiters beside all the words, so
	 * that no number of delimiters makes up for a word.  The table has at most {@link #MOST_CELLS} cells, so at most
	 * 2,000 words are matched in it (2,000 by 2,000), each with at most 2 x {@link #MOST_BESIDE} = 8 delimiters
	 * counted: 16,000 in all, under 16,384.  The greatest sum, 2,000 x (16,384 + 8), is about 33 million: an int.
	 */
	private static final int WORD = 1 << 14;

	/** The most delimiters counted on one side of a word */
	private static final int MOST_BESIDE = 4;

	/**
	 * How many delimiters two equal words would keep beside them: those right before the two which are equal, counted
	 * from the words outwards, and those right after.  Two alignments with as many words are told apart by it: older
	 * "..; l next", newer "..[new text with an l in it]; l next", where the older's "l" is as well matched with either
	 * of the newer's, and Word matches the one after the semicolon, keeping "; l" (CR-096 5b, R10).  Spaces count as
	 * punctuation does: both are delimiters of the same standing wherever else they are compared (a changed stretch's
	 * common start and end), and counting them leaves two words with only spaces around them equal, as it must
	 * (there the earlier is kept).
	 */
	private static int beside(Side a, int ua, Side b, int ub) {
		if (a.key.get(ua) == null) return 0; // (barriers)
		int n = 0;
		for (int k = 1; k <= MOST_BESIDE && ua - k >= 0 && ub - k >= 0 && !a.anchor.get(ua - k) && !b.anchor.get(ub - k)
				&& a.key.get(ua - k).equals(b.key.get(ub - k)); k++) n++;
		for (int k = 1; k <= MOST_BESIDE && ua + k < a.units.size() && ub + k < b.units.size() && !a.anchor.get(ua + k) && !b.anchor.get(ub + k)
				&& a.key.get(ua + k).equals(b.key.get(ub + k)); k++) n++;
		return n;
	}

	/** A side's entries' matches, from its units' (a unit and its match have as many entries: their text is equal) */
	private static void entries(Side side, Side other) {
		side.match = new int[side.value.size()];
		java.util.Arrays.fill(side.match, -1);
		for (int u = 0; u < side.units.size(); u++) {
			if (side.unitMatch[u] < 0) continue;
			int[] mine = side.units.get(u), theirs = other.units.get(side.unitMatch[u]);
			for (int k = 0; k < mine[1] - mine[0] && k < theirs[1] - theirs[0]; k++) side.match[mine[0] + k] = theirs[0] + k;
		}
	}

	private static boolean same(Side a, int ua, Side b, int ub) {
		String x = a.key.get(ua), y = b.key.get(ub);
		return x == null ? y == null : x.equals(y);
	}

	/** Whether a changed stretch is in more than one run on a side, or holds a tab, a break or a soft hyphen; and no barrier */
	private static boolean severalRuns(Side a, Side b, int[] stretch) {
		boolean several = false;
		for (int s = 0; s < 2; s++) {
			Side side = s == 0 ? a : b;
			int from = stretch[2 * s], to = stretch[2 * s + 1];
			for (int e = from; e < to; e++) {
				if (side.run.get(e) < 0) return false;
				if (side.kind(e) != TEXT || !side.run.get(e).equals(side.run.get(from))) several = true;
			}
		}
		return several;
	}

	/** What {@link #aligned} gives */
	static final class Aligned {
		/** the two sequences, their runs of text split where they are to be */
		Sequence newer, older;
		/** which run is which, or null where there is nothing to tell apart */
		Runs runs;
		/**
		 * for each token of the newer, and of the older: the index of the other side's token it is matched with, where
		 * it is a word of the aligned text; -1 where it is one with no match; {@link #NONE} for any other token.  Null
		 * where the text was not aligned.
		 */
		int[] newerMatch, olderMatch;
		/** whether only the typed label the two start with is kept ({@link #aligned(Sequence, Sequence, boolean)}) */
		boolean label;
	}

	/** Each side's runs and, for each, the run of the other side its text is aligned with */
	static final class Runs {
		/** each run of the newer's, and of the older's: {its w:r start tag's index, its end tag's} */
		final List<int[]> newer = new ArrayList<int[]>(), older = new ArrayList<int[]>();
		/** for each run, the index (in the other list) of its partner; -1 for none; {@link #NONE} where it may have none */
		int[] newerPartner, olderPartner;
		/**
		 * for each run, how many matched words (tabs and breaks too) its side has before it, where it holds none
		 * itself; -1 where it holds one.  Two runs holding none stand between the same two matched words where
		 * their counts are equal ({@link #places}).
		 */
		int[] newerPlace, olderPlace;
	}

	/**
	 * The two sequences aligned: each with its runs of text split where the other has a run boundary in the text
	 * they share, and at the ends of a changed stretch of several runs; which run is which; which word is which.
	 */
	static Aligned aligned(Sequence newer, Sequence older) {
		return aligned(newer, older, false, true);
	}

	/**
	 * @param label whether the two are paragraphs paired by the typed label they start with (CR-096 5d, R20), the
	 *        rest of the two not alike: only the label is kept, with the white space after it which the two share,
	 *        and all the rest is one changed stretch, whatever words the two have in common there
	 * @param tiesLate which of two equal words is kept where either could be: the earlier (true), so that the change
	 *        goes as late as it can ({@link CompareSettings#tiesLate})
	 */
	static Aligned aligned(Sequence newer, Sequence older, boolean label, boolean tiesLate) {
		Aligned out = new Aligned();
		out.label = label;
		out.newer = newer;
		out.older = older;
		Side a = new Side(newer.tokens()), b = new Side(older.tokens());
		if (a.runs.isEmpty() || b.runs.isEmpty()) return out;
		List<int[]> stretches = align(a, b, label, tiesLate);
		if (stretches == null) return out;
		Map<Integer, int[]> cutsB = cuts(a, b), cutsA = cuts(b, a);
		for (int[] stretch : stretches) {
			if (!severalRuns(a, b, stretch)) continue;
			cut(a, stretch[0], cutsA);
			cut(a, stretch[1], cutsA);
			cut(b, stretch[2], cutsB);
			cut(b, stretch[3], cutsB);
		}
		if (!cutsA.isEmpty() || !cutsB.isEmpty()) {
			if (!cutsA.isEmpty()) out.newer = split(newer, a, cutsA);
			if (!cutsB.isEmpty()) out.older = split(older, b, cutsB);
			a = new Side(out.newer.tokens());
			b = new Side(out.older.tokens());
			stretches = align(a, b, label, tiesLate);
			if (stretches == null) return out; // (never: the text is as it was)
		}
		out.newerMatch = tokens(a, b);
		out.olderMatch = tokens(b, a);
		if (a.runs.size() > 1 || b.runs.size() > 1) out.runs = runs(a, b, stretches);
		return out;
	}

	/** For each of a side's tokens: its match's token, for a word of the aligned text; -1 for one unmatched; NONE otherwise */
	private static int[] tokens(Side side, Side other) {
		int[] out = new int[side.tokens.size()];
		java.util.Arrays.fill(out, NONE);
		for (int e = 0; e < side.value.size(); e++) {
			if (side.kind(e) != TEXT || !WordTokens.isWord(side.value.get(e))) continue;
			out[side.token.get(e)] = side.match[e] < 0 ? -1 : other.token.get(side.match[e]);
		}
		return out;
	}

	private static Runs runs(Side a, Side b, List<int[]> stretches) {
		Runs runs = new Runs();
		for (int[] r : a.runs) runs.newer.add(new int[] { r[0], r[4] });
		for (int[] r : b.runs) runs.older.add(new int[] { r[0], r[4] });
		int[] bestA = best(a, b), bestB = best(b, a);
		runs.newerPartner = new int[bestA.length];
		runs.olderPartner = new int[bestB.length];
		java.util.Arrays.fill(runs.olderPartner, -1);
		for (int i = 0; i < bestA.length; i++) {
			runs.newerPartner[i] = bestA[i] >= 0 && bestB[bestA[i]] == i ? bestA[i] : -1;
			if (runs.newerPartner[i] >= 0) runs.olderPartner[runs.newerPartner[i]] = i;
		}
		for (int[] stretch : stretches) {
			if (!severalRuns(a, b, stretch)) continue;
			for (int e = stretch[0]; e < stretch[1]; e++) runs.newerPartner[a.run.get(e)] = NONE;
			for (int e = stretch[2]; e < stretch[3]; e++) runs.olderPartner[b.run.get(e)] = NONE;
		}
		runs.newerPlace = places(a);
		runs.olderPlace = places(b);
		return runs;
	}

	/**
	 * For each of a side's runs which holds no matched word (nor a matched tab or break), how many the side has
	 * before it; -1 for a run which holds one, or has no entry.  The matched words are the same on both sides and in
	 * the same order, so two such runs, one of each side, with the same count stand between the same two matched
	 * words; with different counts, a matched word stands between them, and to take one for the other is to give
	 * that word up ({@link EditScript}'s runs, CR-096 phase 7).
	 */
	private static int[] places(Side side) {
		int[] out = new int[side.runs.size()];
		java.util.Arrays.fill(out, -1);
		boolean[] seen = new boolean[out.length], holds = new boolean[out.length];
		int count = 0;
		for (int e = 0; e < side.value.size(); e++) {
			int r = side.run.get(e);
			boolean matched = side.match[e] >= 0 && (side.kind(e) != TEXT || WordTokens.isWord(side.value.get(e)));
			if (r >= 0) {
				if (!seen[r]) {
					seen[r] = true;
					out[r] = count;
				}
				if (matched) holds[r] = true;
			}
			if (matched) count++;
		}
		for (int r = 0; r < out.length; r++) if (holds[r]) out[r] = -1;
		return out;
	}

	/**
	 * For each of a side's runs, the other side's run holding most of the words its own are matched with (a tab's,
	 * break's or soft hyphen's: the run of its match), or -1.  Words alone: a space or a full stop both sides have
	 * may be either of two, and says nothing of the runs.
	 */
	private static int[] best(Side side, Side other) {
		int[] best = new int[side.runs.size()];
		java.util.Arrays.fill(best, -1);
		Map<Integer, Integer> counts = new TreeMap<Integer, Integer>();
		for (int k = 0; k <= side.value.size(); k++) {
			int r = k < side.value.size() ? side.run.get(k) : -1;
			if (k > 0 && side.run.get(k - 1) >= 0 && side.run.get(k - 1) != r) { // the run before has ended
				int most = 0;
				for (Map.Entry<Integer, Integer> e : counts.entrySet()) {
					if (e.getValue() > most) {
						most = e.getValue();
						best[side.run.get(k - 1)] = e.getKey();
					}
				}
				counts.clear();
			}
			if (r >= 0 && side.match[k] >= 0 && other.run.get(side.match[k]) >= 0
					&& (side.kind(k) != TEXT || WordTokens.isWord(side.value.get(k)))) {
				Integer n = counts.get(other.run.get(side.match[k]));
				counts.put(other.run.get(side.match[k]), n == null ? 1 : n + 1);
			}
		}
		return best;
	}

	/**
	 * Where the other side's runs are to be split, for this side's boundaries: each the index of the text token to
	 * split before, with its run.
	 */
	private static Map<Integer, int[]> cuts(Side side, Side other) {
		Map<Integer, int[]> cuts = new TreeMap<Integer, int[]>();
		int[] match = side.match;
		for (int k = 0; k + 1 < side.value.size(); k++) {
			int r = side.run.get(k), next = side.run.get(k + 1);
			if (r < 0 || next < 0 || r == next) continue; // not a boundary between two runs
			// the nearest matched text before the boundary, and after it, with no barrier between
			int before = k, after = k + 1;
			while (before >= 0 && side.run.get(before) >= 0 && match[before] < 0) before--;
			while (after < side.value.size() && side.run.get(after) >= 0 && match[after] < 0) after++;
			boolean matchedBefore = before >= 0 && side.run.get(before) >= 0;
			boolean matchedAfter = after < side.value.size() && side.run.get(after) >= 0;
			// One split.  What the other side has between the two matches goes with the run before the split, as this
			// side's changed text before the boundary does; unless this side has none there, and some after it.
			if (matchedBefore && before == k && !(matchedAfter && after == k + 1)) cut(other, match[before] + 1, cuts);
			else if (matchedAfter) cut(other, match[after], cuts);
		}
		return cuts;
	}

	/** A split before this entry, if it and the entry before it are text of one run */
	private static void cut(Side side, int entry, Map<Integer, int[]> cuts) {
		if (entry <= 0 || entry >= side.value.size()) return;
		int r = side.run.get(entry);
		if (r < 0 || side.run.get(entry - 1) != r || side.runs.get(r)[3] != TEXT) return;
		cuts.put(side.token.get(entry), side.runs.get(r));
	}

	private static Sequence split(Sequence sequence, Side side, Map<Integer, int[]> cuts) {
		Sequence out = new Sequence(sequence.getNamespaces());
		List<XMLToken> tokens = side.tokens;
		for (int i = 0; i < tokens.size(); i++) {
			int[] run = cuts.get(i);
			if (run != null) {
				out.addToken(tokens.get(run[2])); // </w:t>
				out.addToken(tokens.get(run[2] + 1)); // </w:r>
				for (int k = run[0]; k < run[1]; k++) out.addToken(tokens.get(k)); // <w:r>, its properties, <w:t>
			}
			out.addToken(tokens.get(i));
		}
		return out;
	}
}
