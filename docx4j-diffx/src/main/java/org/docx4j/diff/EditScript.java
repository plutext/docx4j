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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.pageseeder.diffx.algorithm.MatrixXMLAlgorithm;
import org.pageseeder.diffx.api.DiffHandler;
import org.pageseeder.diffx.api.Equality;
import org.pageseeder.diffx.api.Operator;
import org.pageseeder.diffx.token.XMLToken;
import org.pageseeder.diffx.token.XMLTokenType;
import org.pageseeder.diffx.xml.Sequence;

/**
 * The edit script of two token sequences, with the words of a paragraph aligned, grouped and ordered as Word's
 * compare writes them (CR-096 phase 5).  The sequences hold {@link WordTokens}' tokens; diffx's algorithm still
 * finds the alignment, but of a view of them, and its script is then written out in the tokens themselves.
 * <p>
 * <b>What Word does</b>, measured in its redlines of purpose-built pairs (CR-096 sections 3.1 to 3.6; Word 365
 * for Windows, word level):
 * <ul>
 * <li>It aligns on words, not on the spaces and punctuation between them.  A cell "romavo fitute busoti tebubu
 * mapika" against "busoti datufo nunizo zelavu tulutu" keeps "busoti "; an alignment which counted every token
 * would keep the four spaces instead (four matches against two), as docx4j did until now, alternating a word
 * inserted and a word deleted over each space.</li>
 * <li>A word matches the same word whatever follows it: "gebofa mifezi .." against "gebofa." keeps "gebofa", and
 * "sebila" at a paragraph's end against "sebila duvula .." keeps "sebila".</li>
 * <li>Everything between two matched words is one change: one deletion, then one insertion.  Spaces and
 * punctuation the two sides share inside it are not kept: "gotota, lagufe" against "bebeni, mitemo" is all
 * deleted and all inserted, comma included; 21.00 against 22.50 likewise; "alpha bravo" against "amber birch"
 * is one deletion of two words and one insertion.</li>
 * <li>Only what the two sides share at the change's start and at its end stays out of it: "January 2025"
 * against "February 2025" leaves the space unchanged; "Supplier." against "Supplier, as notified." inserts
 * ", as notified" before the full stop; "e.g." against "i.e." deletes "g." after "e.".</li>
 * <li>So words inserted between two words take the space after them ("period [for either party ]applies"), a
 * word deleted takes the space after it, and there is no tie to break for either.</li>
 * <li>Two spaces against one: the first is deleted.</li>
 * </ul>
 * <b>How.</b>
 * <ol>
 * <li>The view ({@link View}): each sequence as atoms.  In a w:t, a word and the tokens after it which aren't
 * words (its delimiters: spaces, punctuation) are one atom; delimiters with no word before them in that w:t are
 * an atom with no word.  Every other token is itself.</li>
 * <li>The alignment: diffx's {@link MatrixXMLAlgorithm} on the two views, by word: two atoms which have a word
 * are equal when their words are.  That decides the algorithm's table and walk.  Its slicing of a common start
 * and end compares tokens by their own equality, so it takes only what both equalities match.  No token is
 * hashed.</li>
 * <li>The script, in the sequences' own tokens ({@link #of}).  In a w:t in both documents: a matched word is
 * unchanged; the delimiters after it, where they differ, and the atoms deleted and inserted up to the next
 * matched word are one region, written by {@link #replaced} at the next matched word or the w:t's end.  A matched
 * atom of delimiters alone joins a region open at it, on both sides.  A region doesn't cross a w:t.</li>
 * <li>{@link #replaced}: the region's common start is unchanged, then its older tokens are deleted and its newer
 * ones inserted (in that order: {@link ChangeOrder}), then its common end is unchanged.  A region of white space only is trimmed from
 * its end alone, so that of two spaces made one the first is the one deleted.</li>
 * </ol>
 * Text in an element inserted or deleted whole is written as the algorithm gives it; adjacent runs of text
 * inserted whole and deleted whole are put in the same order as any replacement (runsInOrder).  The two sequences
 * are given the same run boundaries first ({@link RunBoundaries}), by the caller.
 * <p>
 * <b>Provisional</b> (Word not yet seen to decide): a tie the alignment itself breaks (a repeated word; an item
 * added in the middle of a list); a change across a formatting boundary, which is two regions here, one in each
 * run; a field, a tab or a break inside a changed stretch, which ends a region.  (Which kept words stay kept
 * between two changes is the text alignment's to say: RunBoundaries.keptStretches.)
 *
 * @since 17.3.8
 */
final class EditScript {

	private EditScript() {}

	/**
	 * Which is written first where text is replaced: what is deleted, or what is inserted.  A comparison's own
	 * ({@link CompareSettings#order()}) is for what is replaced whole, outside any script.  A script ({@link #of}) is
	 * always written the deletion first: for a target which writes the insertion first it is made of the two
	 * sequences the other way round and then read backwards ({@code Docx4jDriver.script}), which gives that order,
	 * and with it that target's choice wherever one of two equal things must be kept (CR-096 phase 7).
	 */
	enum ChangeOrder {
		/** Word for Windows: the deletion, then the insertion (CR-096 sections 3.1 and 3.4) */
		DELETION_FIRST,
		/** Word for Mac: the insertion, then the deletion (sections 3.7 and 3.18) */
		INSERTION_FIRST
	}

	/**
	 * T1 (CR-096 phase 6): whether a script's last changed region, where it runs to the script's end, keeps what the
	 * two sides share at its END first, so that the paragraph's last full stop stays and the earlier one goes with the
	 * sentence deleted or inserted: older "X edited. Y." against "X." is "X[. Y]." in Word, where a region's own rule
	 * (its common start first) gives "X.[ Y.]".  Word's rounds w15 to w16b: a paragraph with a word replaced and its
	 * last sentence deleted or inserted (K1 to K4, K9), and a sentence carried from the end to the middle (O132, S3).
	 * Only where the script has an earlier changed region and a kept word before its first change: a paragraph whose
	 * only change is its last sentence keeps the earlier stop (K0), and so does one whose first change starts it (UE).
	 * PROVISIONAL: a description of those paragraphs, not a rule derived; one measured case goes the other way (KS: a
	 * word replaced, a sentence inserted mid-paragraph, the same sentence deleted at the end: Word keeps the earlier
	 * stop there).  Not final: the one place which decides.
	 */
	static boolean lastStopKept = true;

	/**
	 * T2 (CR-096 phase 6): whether a script's last changed region, where kept words follow it and it only deletes or
	 * only inserts, takes the white space before it rather than the white space after: "fibeve[ zogedi vovade] mezefe"
	 * in Word, where a region's own rule gives "fibeve [zogedi vovade ]mezefe" (K5, KP).  Under {@link #lastStopKept}'s
	 * two conditions, and not where the script's only two changes delete and insert the same words (a phrase carried
	 * within its paragraph: Word marks the space after both, SK1 to SK5, U8 to U20, UC).  PROVISIONAL, as T1.
	 */
	static boolean spaceBeforeLast = true;

	/**
	 * A script's changed regions as a first writing of it finds them, and from them what its last one does
	 * ({@link #lastStopKept}, {@link #spaceBeforeLast}).  One per script: nothing is kept between two.
	 */
	private static final class LastRegion {
		/** each changed region: {the words it deletes, the words it inserts}, and the kept words before it */
		private final List<String[]> regions = new ArrayList<String[]>();
		private final List<Integer> wordsBefore = new ArrayList<Integer>();
		int words; // the kept words so far
		int index; // the changed regions so far
		int endFirstAt = -1; // T1: the region which keeps its common end first
		boolean spaceBefore; // T2
		private boolean decided;

		void changed(List<XMLToken> deleted, List<XMLToken> inserted) {
			if (!decided) {
				StringBuilder dw = new StringBuilder(), iw = new StringBuilder();
				for (XMLToken token : deleted) if (WordTokens.isWord(token)) dw.append(token.getValue()).append(' ');
				for (XMLToken token : inserted) if (WordTokens.isWord(token)) iw.append(token.getValue()).append(' ');
				regions.add(new String[] { dw.toString(), iw.toString() });
				wordsBefore.add(words);
			}
			index++;
		}

		/** After the first writing: what the second does */
		void decide() {
			int total = words, n = regions.size();
			decided = true;
			words = 0;
			index = 0;
			if (n < 2 || wordsBefore.get(0) == 0) return; // one change; or the first change has no kept word before it
			String[] first = regions.get(0), last = regions.get(n - 1);
			if (wordsBefore.get(n - 1) == total) {
				if (lastStopKept) endFirstAt = n - 1;
				return;
			}
			if (!spaceBeforeLast || !(last[0].isEmpty() || last[1].isEmpty())) return;
			// the same words carried elsewhere in the paragraph, its only two changes
			if (n == 2 && (first[0] + first[1]).equals(last[0] + last[1]) && first[0].isEmpty() != last[0].isEmpty()) return;
			spaceBefore = true;
		}

		/**
		 * T2: the script's last run of deleted, or of inserted, text takes the equal white space before it and leaves
		 * the one it ended with: MATCH(space) OP(t1 .. tk, space) becomes OP(space, t1 .. tk) MATCH(space).  Only
		 * inside one w:t: the tokens either side are text, and unchanged.
		 */
		void rotate(List<Operator> ops, List<XMLToken> tokens) {
			int e = ops.size() - 1;
			while (e >= 0 && !(ops.get(e) != Operator.MATCH && tokens.get(e).getType() == XMLTokenType.TEXT)) e--;
			if (e < 0) return;
			Operator op = ops.get(e);
			int b = e;
			while (b - 1 >= 0 && ops.get(b - 1) == op && tokens.get(b - 1).getType() == XMLTokenType.TEXT) b--;
			if (b - 1 < 0 || e + 1 >= ops.size()) return;
			XMLToken before = tokens.get(b - 1), lastOne = tokens.get(e), after = tokens.get(e + 1);
			if (ops.get(b - 1) != Operator.MATCH || before.getType() != XMLTokenType.TEXT || !WordTokens.isSpace(before)) return;
			if (!WordTokens.isSpace(lastOne) || !lastOne.getValue().equals(before.getValue())) return;
			if (ops.get(e + 1) != Operator.MATCH || after.getType() != XMLTokenType.TEXT) return;
			if (b - 2 >= 0 && ops.get(b - 2) != Operator.MATCH) return; // (a change right before that space: left)
			List<XMLToken> run = new ArrayList<XMLToken>(tokens.subList(b, e));
			tokens.set(b - 1, lastOne);
			ops.set(b - 1, op);
			for (int k = 0; k < run.size(); k++) tokens.set(b + k, run.get(k));
			tokens.set(e, before);
			ops.set(e, Operator.MATCH);
		}
	}

	/**
	 * What is replaced: the older tokens deleted and the newer inserted, in the order given.  The one place
	 * which writes that order, for a region of words and for content written whole inside a paragraph, a control
	 * or a fallback alike.
	 */
	static void replaced(List<? extends XMLToken> older, List<? extends XMLToken> newer, DiffHandler<XMLToken> out, ChangeOrder order) {
		if (order == ChangeOrder.INSERTION_FIRST) {
			for (XMLToken token : newer) out.handle(Operator.INS, token);
		}
		for (XMLToken token : older) out.handle(Operator.DEL, token);
		if (order != ChangeOrder.INSERTION_FIRST) {
			for (XMLToken token : newer) out.handle(Operator.INS, token);
		}
	}

	/**
	 * A sequence as the alignment sees it.  atoms.get(i) stands for the sequence's tokens from.get(i) (inclusive)
	 * to from.get(i + 1); word.get(i) is the atom's word, "" for delimiters alone, null for a token which isn't
	 * the text of a w:t.
	 */
	private static final class View {
		final List<XMLToken> tokens;
		final List<XMLToken> atoms = new ArrayList<XMLToken>();
		final List<Integer> from = new ArrayList<Integer>();
		final List<String> word = new ArrayList<String>();

		/**
		 * @param runs this side's runs of text, each {its start tag's index, its end tag's}, and partner, for each, the
		 * index of the other side's run it is aligned with or -1; or both null
		 * @param place each run's place among the matched words ({@link RunBoundaries.Runs#newerPlace}), or null: any
		 * @param inRun filled in: each text atom inside a run of text, with its run
		 * @param match for each of this side's tokens, the other side's token it is matched with
		 * ({@link RunBoundaries.Aligned}), or null
		 * @param which filled in: each word of the aligned text, with {its side, its token, its match's token}
		 * @param equality where the alignment's equality will be: the view's own tokens are equal as it has them
		 */
		View(List<XMLToken> tokens, Map<XMLToken, String> words, List<int[]> runs, int[] partner, int[] place, boolean newer,
				Map<XMLToken, Run> inRun, int[] match, Map<XMLToken, int[]> which, Equality<XMLToken>[] equality) {
			this.tokens = tokens;
			boolean inText = false;
			int next = 0; // the next run of text
			Run run = null; // the run of text which is open
			java.util.Deque<InStart> open = new java.util.ArrayDeque<InStart>(); // its open elements, itself included
			for (int i = 0; i < tokens.size(); ) {
				XMLToken token = tokens.get(i);
				XMLTokenType type = token.getType();
				from.add(i);
				if (run == null && runs != null && next < runs.size() && i == runs.get(next)[0]) run = new Run(newer, next, partner[next], place == null ? -1 : place[next]);
				if (inText && type == XMLTokenType.TEXT) {
					int j = i + 1;
					while (j < tokens.size() && tokens.get(j).getType() == XMLTokenType.TEXT && !WordTokens.isWord(tokens.get(j))) j++;
					StringBuilder all = new StringBuilder();
					for (int k = i; k < j; k++) all.append(tokens.get(k).getValue());
					// a token of its own, with all the atom's text: equal, by itself, to an atom with the same text
					XMLToken atom = new Atom(all.toString(), equality);
					String w = WordTokens.isWord(token) ? token.getValue() : "";
					if (w.length() > 0) words.put(atom, w);
					if (run != null) inRun.put(atom, run);
					// a word of the aligned text: which side's, which token, and the other side's token it is matched with
					if (w.length() > 0 && match != null && match[i] != RunBoundaries.NONE) which.put(atom, new int[] { newer ? 0 : 1, i, match[i] });
					atoms.add(atom);
					word.add(w);
					i = j;
					continue;
				}
				if (type == XMLTokenType.START_ELEMENT) inText = WordTokens.startsText(token);
				else if (type == XMLTokenType.END_ELEMENT) inText = false;
				XMLToken atom = token;
				if (run != null) {
					// the run's own tokens stand in the view as tokens which know their run
					if (type == XMLTokenType.START_ELEMENT) {
						open.push(new InStart(token, run, equality));
						atom = open.peek();
					} else if (type == XMLTokenType.END_ELEMENT && !open.isEmpty()) {
						atom = new InEnd(token, run, open.pop(), equality);
					} else if (token instanceof org.pageseeder.diffx.token.AttributeToken) {
						atom = new InAttribute((org.pageseeder.diffx.token.AttributeToken) token, run, equality);
					}
					if (i == runs.get(next)[1]) {
						run = null;
						next++;
					}
				}
				atoms.add(atom);
				word.add(null);
				i++;
			}
			from.add(tokens.size());
		}

		List<XMLToken> fine(int atom) {
			return tokens.subList(from.get(atom), from.get(atom + 1));
		}
	}

	/**
	 * A run of text, as the alignment knows it: which side's, which run, and which run of the other side its text
	 * is aligned with ({@link RunBoundaries#runs}); -1 if none.
	 */
	private static final class Run {
		final boolean newer;
		final int index, partner;
		/**
		 * where the run stands among the matched words, for a run which holds none ({@link RunBoundaries.Runs#newerPlace});
		 * -1 for any place: a run which holds one, or a script whose runs' places aren't looked at
		 */
		final int place;

		Run(boolean newer, int index, int partner, int place) {
			this.newer = newer;
			this.index = index;
			this.partner = partner;
			this.place = place;
		}

		/**
		 * Whether the two runs' tokens may be matched: partners, or two runs with no partner; one run is itself alone.
		 * Where the runs' places are given, two with no partner only if they stand between the same two matched
		 * words: older ".. delta . Echo bravo cargo delta [mango]. Gamma", newer ".. delta [mango]. Echo bravo cargo
		 * delta . Gamma", the word mango a run of its own with other properties.  Neither run has a partner, and
		 * their tags and properties are about as many tokens as the sentence between them, so the table took the
		 * two runs for each other one way round, giving up the four matched words they stand on either side of (the
		 * sentence deleted before the word and inserted after it), and kept the words the other way round.
		 */
		boolean matches(Run other) {
			if (newer == other.newer) return index == other.index;
			if (partner == RunBoundaries.NONE || other.partner == RunBoundaries.NONE) return false;
			if (partner < 0) return other.partner < 0 && (place < 0 || other.place < 0 || place == other.place);
			return partner == other.index && other.partner == index;
		}
	}

	/**
	 * A start tag inside a run of text (the run's own, its properties', its w:t's), standing in a view for the
	 * sequence's own token.  Every w:r start tag equals every other, and so do the tags inside two runs; the
	 * algorithm's table counted a path which took a run's tags from one run and its text from another, which its
	 * walk can't then write.  These tokens know their run.
	 */
	private static final class InStart implements org.pageseeder.diffx.token.StartElementToken {
		final XMLToken token;
		final Run run;
		private final Equality<XMLToken>[] equality;

		InStart(XMLToken token, Run run, Equality<XMLToken>[] equality) {
			this.token = token;
			this.run = run;
			this.equality = equality;
		}

		@Override
		public boolean equals(XMLToken other) {
			return equality[0].equals(this, other);
		}

		@Override
		public String getName() {
			return token.getName();
		}

		@Override
		public String getNamespaceURI() {
			return token.getNamespaceURI();
		}

		@Override
		public int hashCode() {
			return token.hashCode();
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof XMLToken && equals((XMLToken) o);
		}
	}

	/** An end tag inside a run of text */
	private static final class InEnd implements org.pageseeder.diffx.token.EndElementToken {
		final XMLToken token;
		final Run run;
		final InStart start;
		private final Equality<XMLToken>[] equality;

		InEnd(XMLToken token, Run run, InStart start, Equality<XMLToken>[] equality) {
			this.token = token;
			this.run = run;
			this.start = start;
			this.equality = equality;
		}

		@Override
		public boolean equals(XMLToken other) {
			return equality[0].equals(this, other);
		}

		@Override
		public String getName() {
			return token.getName();
		}

		@Override
		public String getNamespaceURI() {
			return token.getNamespaceURI();
		}

		@Override
		public org.pageseeder.diffx.token.StartElementToken getStartElement() {
			return start;
		}

		@Override
		public boolean match(org.pageseeder.diffx.token.StartElementToken other) {
			return other == start || start.equals((XMLToken) other);
		}

		@Override
		public int hashCode() {
			return token.hashCode();
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof XMLToken && equals((XMLToken) o);
		}
	}

	/** An attribute inside a run of text */
	private static final class InAttribute implements org.pageseeder.diffx.token.AttributeToken {
		final org.pageseeder.diffx.token.AttributeToken token;
		final Run run;
		private final Equality<XMLToken>[] equality;

		InAttribute(org.pageseeder.diffx.token.AttributeToken token, Run run, Equality<XMLToken>[] equality) {
			this.token = token;
			this.run = run;
			this.equality = equality;
		}

		@Override
		public boolean equals(XMLToken other) {
			return equality[0].equals(this, other);
		}

		@Override
		public String getName() {
			return token.getName();
		}

		@Override
		public String getValue() {
			return token.getValue();
		}

		@Override
		public String getNamespaceURI() {
			return token.getNamespaceURI();
		}

		@Override
		public int hashCode() {
			return token.hashCode();
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof XMLToken && equals((XMLToken) o);
		}
	}

	/**
	 * A text atom in a view: a word and the delimiters after it, or delimiters alone.  It is equal to another, by
	 * itself, as the alignment's equality has the two (so that the algorithm's slicing of a common start and end,
	 * which asks the tokens, agrees with its table, which asks the equality).
	 */
	private static final class Atom implements org.pageseeder.diffx.token.TextToken {
		private final String text;
		private final Equality<XMLToken>[] equality;

		Atom(String text, Equality<XMLToken>[] equality) {
			this.text = text;
			this.equality = equality;
		}

		@Override
		public String getCharacters() {
			return text;
		}

		@Override
		public boolean equals(XMLToken other) {
			return equality[0].equals(this, other);
		}

		/**
		 * Of its text.  NOT consistent with equals, which is the alignment's (two atoms equal by their word may hold
		 * other delimiters, and hash apart): nothing hashes atoms, and nothing may; the maps here which they key are
		 * identity maps.
		 */
		@Override
		public int hashCode() {
			return text.hashCode();
		}

		@Override
		public boolean equals(Object o) {
			return o instanceof XMLToken && equals((XMLToken) o);
		}
	}

	/** Two tokens by what they are: two atoms by their text, any others by their own equality (the sequence's own tokens') */
	private static boolean plain(XMLToken x, XMLToken y) {
		if (x instanceof Atom || y instanceof Atom) {
			return x.getType() == XMLTokenType.TEXT && y.getType() == XMLTokenType.TEXT && x.getValue().equals(y.getValue());
		}
		return own(x).equals(own(y));
	}

	/** The sequence's own token a view's token stands for */
	private static XMLToken own(XMLToken token) {
		return token instanceof InStart ? ((InStart) token).token : token instanceof InEnd ? ((InEnd) token).token
				: token instanceof InAttribute ? ((InAttribute) token).token : token;
	}

	/**
	 * An equality with runs of text told apart: a token inside a run of text equals only a token of the run's partner
	 * (or, the run having no partner, one of another run which has none, or one outside any run of text), and then
	 * as the given equality has it; any two outside runs of text as given.
	 */
	private static Equality<XMLToken> withRuns(final Equality<XMLToken> eq, final Map<XMLToken, Run> inRun) {
		return new Equality<XMLToken>() {
			private Run run(XMLToken token) {
				return token instanceof InStart ? ((InStart) token).run : token instanceof InEnd ? ((InEnd) token).run
						: token instanceof InAttribute ? ((InAttribute) token).run : inRun.get(token);
			}

			@Override
			public boolean equals(XMLToken x, XMLToken y) {
				Run rx = run(x), ry = run(y);
				if (rx != null && ry != null ? !rx.matches(ry) : (rx != null ? rx : ry) != null && (rx != null ? rx : ry).partner != -1) return false;
				XMLToken ox = own(x), oy = own(y);
				return ox == x && oy == y ? eq.equals(x, y) : ox.equals(oy);
			}
		};
	}

	/**
	 * How many tokens the alignment sees of this sequence: what a size limit on the diff counts, since the
	 * algorithm's table is this many by the other side's.
	 */
	static int size(Sequence sequence) {
		List<XMLToken> tokens = sequence.tokens();
		boolean inText = false;
		int n = 0;
		for (int i = 0; i < tokens.size(); ) {
			XMLToken token = tokens.get(i);
			XMLTokenType type = token.getType();
			n++;
			i++;
			if (inText && type == XMLTokenType.TEXT) {
				while (i < tokens.size() && tokens.get(i).getType() == XMLTokenType.TEXT && !WordTokens.isWord(tokens.get(i))) i++;
			} else if (type == XMLTokenType.START_ELEMENT) {
				inText = WordTokens.startsText(token);
			} else if (type == XMLTokenType.END_ELEMENT) {
				inText = false;
			}
		}
		return n;
	}

	/**
	 * The edit script turning the older sequence into the newer, added to the two lists: an operator and its token,
	 * the tokens being the sequences' own.  Not yet checked ({@link Docx4jDriver#problemWith}).
	 *
	 * @param text the two sequences, with their text aligned ({@link RunBoundaries#aligned})
	 * @param byWord false to align every atom by all its text, a word and its delimiters together: the script to
	 * fall back on where the one aligned by words can't be written
	 */
	static void of(RunBoundaries.Aligned text, boolean byWord, List<Operator> operators, List<XMLToken> tokens) {
		of(text, byWord, false, operators, tokens);
	}

	/**
	 * @param placed whether two runs with no partner are matched only where they stand between the same two matched
	 *        words ({@link Run#matches}).  Word for Mac's scripts only (CR-096 phase 7): the default's are as they were.
	 *        TODO the default has the same fault the other way round (the pair there with older and newer exchanged
	 *        deletes and inserts the sentence around the word); to be the rule for both once the default may change.
	 */
	static void of(RunBoundaries.Aligned text, boolean byWord, boolean placed, List<Operator> operators, List<XMLToken> tokens) {
		Sequence newer = text.newer, older = text.older;
		RunBoundaries.Runs runs = text.runs;
		final Map<XMLToken, String> words = new IdentityHashMap<XMLToken, String>();
		final Map<XMLToken, Run> inRun = new IdentityHashMap<XMLToken, Run>();
		final Map<XMLToken, int[]> which = new IdentityHashMap<XMLToken, int[]>();
		@SuppressWarnings("unchecked")
		final Equality<XMLToken>[] equality = new Equality[1];
		View a = new View(newer.tokens(), words, runs == null ? null : runs.newer, runs == null ? null : runs.newerPartner,
				runs == null || !placed ? null : runs.newerPlace, true, inRun, byWord ? text.newerMatch : null, which, equality);
		View b = new View(older.tokens(), words, runs == null ? null : runs.older, runs == null ? null : runs.olderPartner,
				runs == null || !placed ? null : runs.olderPlace, false, inRun, byWord ? text.olderMatch : null, which, equality);
		final List<Operator> aligned = new ArrayList<Operator>();
		Equality<XMLToken> eq = byWord ? byWord(words, which) : BY_TEXT;
		equality[0] = runs == null ? eq : withRuns(eq, inRun);
		MatrixXMLAlgorithm algorithm = new MatrixXMLAlgorithm(equality[0]);
		// The slicer takes the two sequences' common start and end out of the table.  It compares tokens by their
		// own equals, so it takes only atoms equal in all their text, which ours matches too; where two atoms are
		// equal by their words alone it stops, and the table decides.  It is on (it was off in this class's first
		// version): it holds the alignment to the two sequences' ends.  Without it, where nothing else decides, the
		// walk matched an older paragraph's tags with those of a paragraph inside an inserted block rather than the
		// range's first paragraph, and the words then deleted from it were deleted inside an inserted element.
		algorithm.setSlice(true);
		algorithm.diff(a.atoms, b.atoms, new DiffHandler<XMLToken>() {
			@Override
			public void handle(Operator operator, XMLToken token) {
				aligned.add(operator.flip()); // the newer sequence is diffx's "from": what it deletes is what the newer inserts
			}
		});
		List<Operator> written = new ArrayList<Operator>();
		List<XMLToken> writtenTokens = new ArrayList<XMLToken>();
		// The script's last changed region may give up other delimiters than the rest (LastRegion): which region that
		// is, and whether it does, is known only once all are; so the regions are found first, then the script written
		LastRegion last = new LastRegion();
		if (lastStopKept || spaceBeforeLast) {
			write(a, b, aligned, text.label, new ArrayList<Operator>(), new ArrayList<XMLToken>(), last);
			last.decide();
		}
		write(a, b, aligned, text.label, written, writtenTokens, last);
		if (last.spaceBefore) last.rotate(written, writtenTokens);
		runsInOrder(written, writtenTokens, operators, tokens);
	}

	/**
	 * Copies a script, with each stretch of adjacent runs of text inserted whole or deleted whole written in the
	 * order of any replacement ({@link #replaced}): the deleted runs, then the inserted.  The algorithm writes a run
	 * inserted before one deleted or after it as its walk goes (the two directions of one comparison differed).
	 * The runs of each kind keep their own order, so accepting and rejecting give what they gave.
	 */
	private static void runsInOrder(List<Operator> operators, List<XMLToken> tokens, final List<Operator> outOperators, final List<XMLToken> outTokens) {
		DiffHandler<XMLToken> out = new DiffHandler<XMLToken>() {
			@Override
			public void handle(Operator operator, XMLToken token) {
				outOperators.add(operator);
				outTokens.add(token);
			}
		};
		int n = operators.size();
		for (int i = 0; i < n; ) {
			int end = wholeRun(operators, tokens, i);
			if (end < 0) {
				out.handle(operators.get(i), tokens.get(i));
				i++;
				continue;
			}
			List<XMLToken> deleted = new ArrayList<XMLToken>(), inserted = new ArrayList<XMLToken>();
			for (; end >= 0; end = i < n ? wholeRun(operators, tokens, i) : -1) {
				(operators.get(i) == Operator.DEL ? deleted : inserted).addAll(tokens.subList(i, end));
				i = end;
			}
			replaced(deleted, inserted, out, ChangeOrder.DELETION_FIRST);
		}
	}

	/**
	 * Where the run starting at this token ends (the index after its end tag), if it is a w:r inserted whole or deleted
	 * whole which holds only its properties and text; else -1.
	 */
	private static int wholeRun(List<Operator> operators, List<XMLToken> tokens, int i) {
		Operator operator = operators.get(i);
		if (operator == Operator.MATCH || !WordTokens.starts(tokens.get(i), "r")) return -1;
		int depth = 0;
		boolean properties = false;
		for (int k = i; k < tokens.size(); k++) {
			if (operators.get(k) != operator) return -1;
			XMLToken token = tokens.get(k);
			if (token.getType() == XMLTokenType.START_ELEMENT) {
				if (depth == 1) {
					properties = WordTokens.starts(token, "rPr");
					if (!properties && !WordTokens.starts(token, "t") && !WordTokens.starts(token, "tab") && !WordTokens.starts(token, "br")
							&& !WordTokens.starts(token, "softHyphen")) return -1;
				}
				depth++;
			} else if (token.getType() == XMLTokenType.END_ELEMENT) {
				if (--depth == 0) return k + 1;
			} else if (token.getType() != XMLTokenType.ATTRIBUTE && token.getType() != XMLTokenType.TEXT && !(properties && depth > 1)) {
				return -1;
			}
		}
		return -1;
	}

	/** Two atoms with a word are equal when their words are; any other two tokens when they are equal */
	private static Equality<XMLToken> byWord(final Map<XMLToken, String> words, final Map<XMLToken, int[]> which) {
		return new Equality<XMLToken>() {
			@Override
			public boolean equals(XMLToken x, XMLToken y) {
				// a word of the aligned text equals the word it is matched with there, and no other: the alignment of
				// the text is made once (RunBoundaries), and where two are as long this algorithm's walk doesn't choose
				int[] ax = which.get(x), ay = which.get(y);
				if (ax != null || ay != null) {
					if (ax == null || ay == null) return false;
					return ax[0] == ay[0] ? ax[1] == ay[1] : ax[2] == ay[1];
				}
				String wx = words.get(x), wy = words.get(y);
				if (wx != null || wy != null) return wx != null && wx.equals(wy);
				return plain(x, y);
			}
		};
	}

	/** Every token by its own equality: an atom holds all its text, so a word and its delimiters together */
	private static final Equality<XMLToken> BY_TEXT = new Equality<XMLToken>() {
		@Override
		public boolean equals(XMLToken x, XMLToken y) {
			return plain(x, y);
		}
	};

	private static void write(View a, View b, List<Operator> aligned, boolean label, final List<Operator> operators, final List<XMLToken> tokens,
			LastRegion last) {
		DiffHandler<XMLToken> out = new DiffHandler<XMLToken>() {
			@Override
			public void handle(Operator operator, XMLToken token) {
				operators.add(operator);
				tokens.add(token);
			}
		};
		int ia = 0, ib = 0;
		Deque<Operator> open = new ArrayDeque<Operator>(); // each open element's operator
		Deque<Boolean> text = new ArrayDeque<Boolean>(); // whether it is a w:t in both documents
		List<XMLToken> deleted = new ArrayList<XMLToken>(), inserted = new ArrayList<XMLToken>(); // the open region
		for (Operator operator : aligned) {
			int n = operator != Operator.DEL ? ia++ : -1, o = operator != Operator.INS ? ib++ : -1;
			String word = n >= 0 ? a.word.get(n) : b.word.get(o);
			if (word == null) {
				region(deleted, inserted, label, out, last);
				XMLToken token = o >= 0 ? b.atoms.get(o) : a.atoms.get(n); // a match: the older's, as diffx gives it
				if (token.getType() == XMLTokenType.START_ELEMENT) {
					open.push(operator);
					text.push(operator == Operator.MATCH && WordTokens.startsText(token));
				} else if (token.getType() == XMLTokenType.END_ELEMENT && !open.isEmpty()) {
					open.pop();
					text.pop();
				}
				out.handle(operator, own(token));
			} else if (text.isEmpty() || !text.peek()) {
				// text of an element inserted or deleted, or not a w:t's: as the algorithm gives it
				List<XMLToken> fine = operator == Operator.DEL || (operator == Operator.MATCH && !open.isEmpty() && open.peek() == Operator.DEL)
						? b.fine(o) : a.fine(n);
				for (XMLToken token : fine) out.handle(operator, token);
			} else if (operator == Operator.DEL) {
				deleted.addAll(b.fine(o));
			} else if (operator == Operator.INS) {
				inserted.addAll(a.fine(n));
			} else {
				List<XMLToken> nf = a.fine(n), of = b.fine(o);
				if (word.length() == 0 || !b.word.get(o).equals(word)) {
					// delimiters alone, or (aligned by all their text) a word and its delimiters: equal throughout
					if (deleted.isEmpty() && inserted.isEmpty()) {
						for (XMLToken token : nf) out.handle(Operator.MATCH, token);
					} else {
						deleted.addAll(of);
						inserted.addAll(nf);
					}
				} else {
					region(deleted, inserted, label, out, last);
					last.words++;
					out.handle(Operator.MATCH, nf.get(0));
					List<XMLToken> od = of.subList(1, of.size()), nd = nf.subList(1, nf.size());
					if (od.equals(nd)) {
						for (XMLToken token : nd) out.handle(Operator.MATCH, token);
					} else {
						deleted.addAll(od);
						inserted.addAll(nd);
					}
				}
			}
		}
		region(deleted, inserted, label, out, last);
	}

	/** Writes the open region, if any, and closes it: its common start, what is replaced, its common end */
	private static void region(List<XMLToken> deleted, List<XMLToken> inserted, boolean label, DiffHandler<XMLToken> out, LastRegion last) {
		if (deleted.isEmpty() && inserted.isEmpty()) return;
		boolean space = true;
		for (XMLToken token : deleted) space &= WordTokens.isSpace(token);
		for (XMLToken token : inserted) space &= WordTokens.isSpace(token);
		int d = deleted.size(), i = inserted.size(), start = 0, end = 0;
		if (label) {
			// Two paragraphs of which only the typed label is kept (CR-096 5d, R20): after the label, its full stop
			// and the white space the two share; nothing else the two have in common, at the start or the end
			while (start < d && start < i && deleted.get(start).equals(inserted.get(start))
					&& (WordTokens.isSpace(deleted.get(start)) || ".".equals(deleted.get(start).getValue()))) start++;
		} else {
			if (!space && last.endFirstAt == last.index) {
				// T1: the paragraph's last full stop is kept, and the earlier one goes with what is deleted or inserted
				while (end < d && end < i && deleted.get(d - 1 - end).equals(inserted.get(i - 1 - end))) end++;
			}
			if (!space) {
				while (start < d - end && start < i - end && deleted.get(start).equals(inserted.get(start))) start++;
			}
			while (end < d - start && end < i - start && deleted.get(d - 1 - end).equals(inserted.get(i - 1 - end))) end++;
		}
		if (start + end < d || start + end < i) last.changed(deleted, inserted);
		for (XMLToken token : inserted.subList(0, start)) out.handle(Operator.MATCH, token);
		replaced(deleted.subList(start, d - end), inserted.subList(start, i - end), out, ChangeOrder.DELETION_FIRST);
		for (XMLToken token : inserted.subList(i - end, i)) out.handle(Operator.MATCH, token);
		deleted.clear();
		inserted.clear();
	}
}
