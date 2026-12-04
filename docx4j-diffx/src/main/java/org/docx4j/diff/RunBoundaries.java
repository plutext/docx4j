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
 * Gives two sequences the same run boundaries inside the text they share, before they are diffed (CR-096 phase 5).
 * <p>
 * <b>Why.</b>  The diff is of XML tokens, and text is matched only inside elements which are themselves matched:
 * text can't be matched across a run boundary which one side alone has.  An older sentence in one run, the newer
 * with one word of it made bold (three runs): the older run is matched with the newer's first, and everything
 * after the bold word was deleted from it and inserted again in the newer's runs.  Where both documents happened
 * to have boundaries at the same places the runs lined up, and the change was written as a change of formatting
 * (w:rPrChange); {@link Differencer#mergeRuns} takes away the boundaries which are only an editing session's, so
 * that is no longer left to chance.
 * <p>
 * <b>What.</b>  The two sides' text is aligned by its words, whatever runs they are in (a longest common
 * subsequence of the word tokens of {@link WordTokens}; the delimiters right after and right before a matched word
 * are matched while they are equal).  Then, for each place where one side has a boundary between two runs of text:
 * the other side's run is split once, before the match of the nearest matched token after the boundary; or, where
 * the token right before the boundary is matched and the one right after it isn't, after that one's match.  (In
 * text both have, the two are one place.  In changed text, what the other side has between the two matches stays
 * with the run on the side of the boundary where this side's changed text is.)  A split closes the
 * run's w:t and w:r and opens them again, with the run's own attributes and properties: the same text in two runs
 * formatted alike, which is no change.  Both sides are done, each from the other's boundaries as they were.  The
 * diff then finds a run for a run, and writes a difference in their properties as it always did.
 * <p>
 * <b>Which runs.</b>  Only a run holding its properties and one w:t, as mergeRuns leaves a run of text; a run with
 * anything else (a tab, a break, a field's characters, a drawing ..) is neither split nor a boundary to split
 * the other side at, and anything else between two runs (a bookmark, a hyperlink's tags, a paragraph's) keeps the
 * runs either side of it apart: no boundary is found there.
 * <p>
 * <b>Provisional</b>, unmeasured in Word: a boundary inside a word ("f" bold, "ox" not, against "fox") is not
 * a place the other side's word is split at (the word is set apart in a run of its own, and is deleted and
 * inserted); and a boundary in or beside changed text splits the other side at the nearest matched tokens, which
 * may not be where Word would put the formatting change.
 *
 * @since 17.3.8
 */
final class RunBoundaries {

	private RunBoundaries() {}

	private static final String W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	/** The most cells of the alignment's table: over it, the sequences are left as they are */
	private static final long MOST_CELLS = 4000000L;

	private static boolean isW(XMLToken token, XMLTokenType type, String local) {
		if (token.getType() != type || !W_NS.equals(token.getNamespaceURI())) return false;
		String name = token.getName();
		return local.equals(name) || (name != null && name.endsWith(":" + local));
	}

	/** One side: its tokens, its runs of text, and its text as a stream of entries (a text token, or a barrier) */
	private static final class Side {
		final List<XMLToken> tokens;
		/** each run of text: {its w:r's index, its first text token's, its w:t end tag's} (the w:r's end tag follows) */
		final List<int[]> runs = new ArrayList<int[]>();
		final List<String> value = new ArrayList<String>(); // an entry's text; null for a barrier
		final List<Integer> token = new ArrayList<Integer>(); // its token's index
		final List<Integer> run = new ArrayList<Integer>(); // its run's index in runs
		boolean boundaries; // whether two runs of text stand next to each other

		Side(List<XMLToken> tokens) {
			this.tokens = tokens;
			boolean barrier = true; // (nothing before the first run)
			for (int i = 0; i < tokens.size(); ) {
				int[] r = textRun(i);
				if (r == null) {
					if (!barrier) {
						value.add(null);
						token.add(i);
						run.add(-1);
						barrier = true;
					}
					i++;
					continue;
				}
				if (!barrier && r[2] > r[1]) boundaries = true;
				for (int k = r[1]; k < r[2]; k++) {
					value.add(tokens.get(k).getValue());
					token.add(k);
					run.add(runs.size());
					barrier = false;
				}
				runs.add(r);
				i = r[2] + 2;
			}
		}

		/** The run of text starting at this token, or null: a w:r start tag, its attributes, a w:rPr or none, one w:t of text */
		private int[] textRun(int i) {
			int n = tokens.size();
			if (!isW(tokens.get(i), XMLTokenType.START_ELEMENT, "r")) return null;
			int j = i + 1;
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
			if (j >= n || !isW(tokens.get(j), XMLTokenType.START_ELEMENT, "t")) return null;
			j++;
			while (j < n && tokens.get(j).getType() == XMLTokenType.ATTRIBUTE) j++;
			int from = j;
			while (j < n && tokens.get(j).getType() == XMLTokenType.TEXT) j++;
			if (j + 1 >= n || tokens.get(j).getType() != XMLTokenType.END_ELEMENT || tokens.get(j + 1).getType() != XMLTokenType.END_ELEMENT) return null;
			return new int[] { i, from, j };
		}

		boolean anchor(int entry) {
			String v = value.get(entry);
			return v == null || WordTokens.isWord(v);
		}
	}

	/**
	 * The two sequences, each with its runs of text split where the other has a run boundary in the text they
	 * share; or the two as they are, where there is nothing to split.
	 *
	 * @return {newer, older}
	 */
	static Sequence[] aligned(Sequence newer, Sequence older) {
		Side a = new Side(newer.tokens()), b = new Side(older.tokens());
		if ((!a.boundaries && !b.boundaries) || a.runs.isEmpty() || b.runs.isEmpty()) return new Sequence[] { newer, older };
		int[] matchA = new int[a.value.size()], matchB = new int[b.value.size()];
		java.util.Arrays.fill(matchA, -1);
		java.util.Arrays.fill(matchB, -1);
		if (!match(a, b, matchA, matchB)) return new Sequence[] { newer, older };
		Map<Integer, int[]> cutsB = cuts(a, b, matchA), cutsA = cuts(b, a, matchB);
		return new Sequence[] { cutsA.isEmpty() ? newer : split(newer, a, cutsA), cutsB.isEmpty() ? older : split(older, b, cutsB) };
	}

	/**
	 * Which run of text is which: for two sequences (as {@link #aligned} leaves them), each side's runs of text and,
	 * for each, the run of the other side its text is aligned with.
	 */
	static final class Runs {
		/** each run of the newer's, and of the older's: {its w:r start tag's index, its end tag's} */
		final List<int[]> newer = new ArrayList<int[]>(), older = new ArrayList<int[]>();
		/** for each run, the index (in the other list) of the run it is aligned with, or -1 */
		int[] newerPartner, olderPartner;
	}

	/**
	 * The two sequences' runs of text and their partners; or null where there is nothing to tell apart (a side has no
	 * run of text, or each has one), or the alignment is too large to make.  A run's partner is the run of the other
	 * side which holds most of the words its own are matched with, where that run's is this one in turn; a run with
	 * no word matched has none.
	 * <p>
	 * The diff itself can't tell runs apart: every w:r start tag equals every other, and where the older has runs the
	 * newer doesn't (R1, R2, R3, R4 against R1, R4) its walk took the first it could, matching the newer's second run
	 * with the older's R3 and replacing its text, and then deleting R4, the same text.  With partners, a run of text
	 * is matched with its partner or not at all ({@link EditScript}).
	 */
	static Runs runs(Sequence newer, Sequence older) {
		if (atMostOneRun(newer) && atMostOneRun(older)) return null; // (found without reading the text: most pairs)
		Side a = new Side(newer.tokens()), b = new Side(older.tokens());
		if (a.runs.isEmpty() || b.runs.isEmpty() || (a.runs.size() == 1 && b.runs.size() == 1)) return null;
		int[] matchA = new int[a.value.size()], matchB = new int[b.value.size()];
		java.util.Arrays.fill(matchA, -1);
		java.util.Arrays.fill(matchB, -1);
		if (!match(a, b, matchA, matchB)) return null;
		Runs runs = new Runs();
		for (int[] r : a.runs) runs.newer.add(new int[] { r[0], r[2] + 1 });
		for (int[] r : b.runs) runs.older.add(new int[] { r[0], r[2] + 1 });
		int[] bestA = best(a, b, matchA), bestB = best(b, a, matchB);
		runs.newerPartner = new int[bestA.length];
		runs.olderPartner = new int[bestB.length];
		java.util.Arrays.fill(runs.olderPartner, -1);
		for (int i = 0; i < bestA.length; i++) {
			runs.newerPartner[i] = bestA[i] >= 0 && bestB[bestA[i]] == i ? bestA[i] : -1;
			if (runs.newerPartner[i] >= 0) runs.olderPartner[runs.newerPartner[i]] = i;
		}
		return runs;
	}

	private static boolean atMostOneRun(Sequence sequence) {
		int n = 0;
		for (XMLToken token : sequence.tokens()) {
			if (isW(token, XMLTokenType.START_ELEMENT, "r") && ++n > 1) return false;
		}
		return true;
	}

	/** For each of a side's runs, the other side's run holding most of the entries its own are matched with, or -1 */
	private static int[] best(Side side, Side other, int[] match) {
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
			// (words alone: a space or a full stop both sides have may be either of two, and says nothing of the runs)
			if (r >= 0 && match[k] >= 0 && other.run.get(match[k]) >= 0 && WordTokens.isWord(side.value.get(k))) {
				Integer n = counts.get(other.run.get(match[k]));
				counts.put(other.run.get(match[k]), n == null ? 1 : n + 1);
			}
		}
		return best;
	}

	/** Matches the two sides' entries: their words (and barriers) in order, then the equal delimiters beside them */
	private static boolean match(Side a, Side b, int[] matchA, int[] matchB) {
		List<Integer> wa = new ArrayList<Integer>(), wb = new ArrayList<Integer>();
		for (int i = 0; i < a.value.size(); i++) if (a.anchor(i)) wa.add(i);
		for (int j = 0; j < b.value.size(); j++) if (b.anchor(j)) wb.add(j);
		int n = wa.size(), m = wb.size(), start = 0, end = 0;
		while (start < n && start < m && same(a, wa.get(start), b, wb.get(start))) start++;
		while (end < n - start && end < m - start && same(a, wa.get(n - 1 - end), b, wb.get(m - 1 - end))) end++;
		int rows = n - start - end, columns = m - start - end;
		if ((long) rows * columns > MOST_CELLS) return false;
		List<int[]> pairs = new ArrayList<int[]>();
		for (int k = 0; k < start; k++) pairs.add(new int[] { wa.get(k), wb.get(k) });
		int[][] longest = new int[rows + 1][columns + 1];
		for (int i = rows - 1; i >= 0; i--) {
			for (int j = columns - 1; j >= 0; j--) {
				longest[i][j] = same(a, wa.get(start + i), b, wb.get(start + j)) ? longest[i + 1][j + 1] + 1
						: Math.max(longest[i + 1][j], longest[i][j + 1]);
			}
		}
		for (int i = 0, j = 0; i < rows && j < columns; ) {
			if (same(a, wa.get(start + i), b, wb.get(start + j))) {
				pairs.add(new int[] { wa.get(start + i), wb.get(start + j) });
				i++;
				j++;
			} else if (longest[i + 1][j] >= longest[i][j + 1]) {
				i++;
			} else {
				j++;
			}
		}
		for (int k = end; k > 0; k--) pairs.add(new int[] { wa.get(n - k), wb.get(m - k) });
		for (int[] pair : pairs) {
			matchA[pair[0]] = pair[1];
			matchB[pair[1]] = pair[0];
		}
		for (int[] pair : pairs) { // the delimiters after a matched word
			for (int i = pair[0] + 1, j = pair[1] + 1; delimiters(a, i, b, j, matchA, matchB); i++, j++) {
				matchA[i] = j;
				matchB[j] = i;
			}
		}
		for (int[] pair : pairs) { // and before it
			for (int i = pair[0] - 1, j = pair[1] - 1; delimiters(a, i, b, j, matchA, matchB); i--, j--) {
				matchA[i] = j;
				matchB[j] = i;
			}
		}
		return true;
	}

	private static boolean same(Side a, int i, Side b, int j) {
		String x = a.value.get(i), y = b.value.get(j);
		return x == null ? y == null : x.equals(y);
	}

	/** Whether these two entries are equal delimiters, neither yet matched */
	private static boolean delimiters(Side a, int i, Side b, int j, int[] matchA, int[] matchB) {
		return i >= 0 && j >= 0 && i < matchA.length && j < matchB.length && matchA[i] < 0 && matchB[j] < 0
				&& !a.anchor(i) && !b.anchor(j) && a.value.get(i).equals(b.value.get(j));
	}

	/**
	 * Where the other side's runs are to be split, for this side's boundaries: each the index of the text token to
	 * split before, with its run.
	 */
	private static Map<Integer, int[]> cuts(Side side, Side other, int[] match) {
		Map<Integer, int[]> cuts = new TreeMap<Integer, int[]>();
		for (int k = 0; k + 1 < side.value.size(); k++) {
			int r = side.run.get(k), next = side.run.get(k + 1);
			if (r < 0 || next < 0 || r == next) continue; // not a boundary between two runs of text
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
	private static void cut(Side other, int entry, Map<Integer, int[]> cuts) {
		if (entry <= 0 || entry >= other.value.size()) return;
		int r = other.run.get(entry);
		if (r < 0 || other.run.get(entry - 1) != r) return;
		cuts.put(other.token.get(entry), other.runs.get(r));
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
