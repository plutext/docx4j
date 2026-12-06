/*
 *  Copyright 2009, Plutext Pty Ltd.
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

import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.compare.EventSequenceComparator;
import org.eclipse.compare.rangedifferencer.RangeDifference;
import org.eclipse.compare.rangedifferencer.RangeDifferencer;
import org.pageseeder.diffx.DiffException;
import org.pageseeder.diffx.api.Operator;
import org.pageseeder.diffx.config.DiffConfig;
import org.pageseeder.diffx.load.DOMLoader;
import org.pageseeder.diffx.token.XMLToken;
import org.pageseeder.diffx.token.XMLTokenType;
import org.pageseeder.diffx.token.impl.XMLAttribute;
import org.pageseeder.diffx.token.impl.XMLComment;
import org.pageseeder.diffx.token.impl.XMLEndElement;
import org.pageseeder.diffx.token.impl.XMLStartElement;
import org.pageseeder.diffx.xml.Sequence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * docx4j uses the Diff-X library (org.pageseeder.diffx, previously a
 * bundled fork of its com.topologi.diffx ancestor) to determine the
 * difference between two bits of WordML.  (an xslt is then used to
 * convert the diffx output to WordML with the changes tracked)
 *
 * Historically, Diff-X's matrix-based LCS algorithms slowed down
 * dramatically as the token sequences grew (minutes for a few thousand
 * tokens), so this class divides up the problem.  The strategy is to
 * look at the children of the nodes passed in, hoping to find an LCS
 * amongst those.  If we have that LCS, then (at least in the default
 * case) we don't need to diff the things in the LCS, just the things
 * between the LCS entries.  I say 'default case' because in that case
 * the LCS entries are each the hashcode of the diffx Sequences.  (But
 * if you were operating on sdts, you might make them the sdt id.)
 *
 * This approach might work on the children of w:body (paragraphs,
 * for example), or the children of an sdt:content.
 *
 * We use the eclipse.compare package for the coarse grained
 * divide+conquer.
 *
 * @author jason
 *
 */
public class Docx4jDriver {

	protected static Logger log = LoggerFactory.getLogger(Docx4jDriver.class);

	/**
	 * The DiffConfig equivalent to the legacy fork's defaults with
	 * setIgnoreWhiteSpace(false) + setPreserveWhiteSpace(true):
	 * namespace-aware, whitespace compared, word granularity
	 * (spaces as separate tokens).
	 */
	public static DiffConfig legacyConfig() {
		return DiffConfig.legacyDefault();
	}

	/**
	 * Diff two nodes, writing the Diff-X markup (legacy topologi
	 * namespaces, dfx:ins / dfx:del wrapped text) to out.
	 *
	 * This replaces the legacy com.topologi.diffx.Main.diff(Node, Node,
	 * Writer, DiffXConfig), which used the (patched) SafeXMLFormatter.
	 */
	public static void diff(Node xml1, Node xml2, Writer out, DiffConfig config)
			throws DiffException, IOException {

		DOMLoader loader = new DOMLoader();
		if (config != null) {
			loader.setConfig(config);
		}
		Sequence seq1 = load(loader, xml1);
		Sequence seq2 = load(loader, xml2);

		LegacyDiffOutput output = new LegacyDiffOutput(out, true);
		output.addNamespaces(seq1.getNamespaces());
		output.addNamespaces(seq2.getNamespaces());

		guarded(seq1, seq2, output);
	}

	/**
	 * A node's tokens: as diffx loads them, the text of each w:t then cut as Word's compare cuts it
	 * ({@link WordTokens}, CR-096 phase 5).
	 */
	static Sequence load(DOMLoader loader, Node node) throws DiffException {
		return WordTokens.refine(loader.load(node));
	}

	/**
	 * Send this entire token sequence to the formatter, as unchanged
	 * content.
	 */
	public static void formatTokens(List<XMLToken> tokens, LegacyDiffOutput formatter) {
		for (XMLToken token : tokens) {
			formatter.handle(Operator.MATCH, token);
		}
	}

	public static void mainDiff(Sequence seq1, Sequence seq2, LegacyDiffOutput formatter) {
		formatter.addNamespaces(seq1.getNamespaces());
		formatter.addNamespaces(seq2.getNamespaces());

		guarded(seq1, seq2, formatter);
	}

	/** Whether every difference is to be found unwritable (not final: a test sets it, to take the paths of one which is) */
	static boolean noScript = false;

	/**
	 * The edit script of two sequences ({@link EditScript}: words aligned, grouped and ordered as Word writes them),
	 * added to the two lists, and what is wrong with it ({@link #problemWith}), or null.  Where the script aligned by
	 * words can't be written, the one aligned by all of each atom's text is tried, and given if it can.
	 */
	private static String script(Sequence newer, Sequence older, List<Operator> operators, List<XMLToken> tokens, CompareSettings settings) {
		return script(newer, older, operators, tokens, false, settings);
	}

	/**
	 * @param label whether the two are paragraphs paired by their typed label, of which only the label is kept
	 *        ({@link RunBoundaries#aligned(Sequence, Sequence, boolean)}); where that script can't be written, no
	 *        other is tried: another would keep what the two have in common after the label
	 * @param settings the comparison's.  A mirrored one ({@link CompareSettings#mirrored}, CR-096 phase 7) has the
	 *        script made of the two sequences the other way round and read backwards, each insertion a deletion and
	 *        each deletion an insertion: the insertion then comes first wherever text is replaced, and of two equal
	 *        things the newer's first is the one kept, as Word for Mac writes both (sections 3.7 and 3.18).  The
	 *        script is checked again as it is then written.
	 */
	private static String script(Sequence newer, Sequence older, List<Operator> operators, List<XMLToken> tokens, boolean label,
			CompareSettings settings) {
		if (!settings.mirrored()) return script0(newer, older, operators, tokens, label, settings);
		String problem = script0(older, newer, operators, tokens, label, settings);
		for (int i = 0; i < operators.size(); i++) operators.set(i, operators.get(i).flip());
		return problem != null ? problem : problemWith(operators, tokens);
	}

	private static String script0(Sequence newer, Sequence older, List<Operator> operators, List<XMLToken> tokens, boolean label,
			CompareSettings settings) {
		if (noScript) return "not made: a test asked for none";
		final Sequence givenNewer = newer, givenOlder = older;
		// the two sides' text aligned by its words: the same run boundaries on both sides, which run is which, which word
		RunBoundaries.Aligned aligned = null;
		String problem;
		try {
			if (scriptsThrown > 0) throw new java.util.NoSuchElementException("a test asked for it");
			aligned = RunBoundaries.aligned(newer, older, label, settings.tiesLate);
			EditScript.of(aligned, true, settings.mirrored(), operators, tokens);
			problem = problemWith(operators, tokens);
		} catch (RuntimeException e) {
			problem = thrown("aligned by words", e, givenNewer, givenOlder);
		}
		if (problem == null || label) return problem;
		List<Operator> operators2 = new ArrayList<Operator>();
		List<XMLToken> tokens2 = new ArrayList<XMLToken>();
		String problem2;
		try {
			if (scriptsThrown > 1 || aligned == null) throw new java.util.NoSuchElementException(aligned == null ? "the text was not aligned" : "a test asked for it");
			EditScript.of(aligned, false, settings.mirrored(), operators2, tokens2);
			problem2 = problemWith(operators2, tokens2);
		} catch (RuntimeException e) {
			problem2 = aligned == null && scriptsThrown < 2 ? "not made" : thrown("aligned by all of each word's text", e, givenNewer, givenOlder);
		}
		if (problem2 != null) {
			// the last try: diffx's own script of the two sequences as they were given, every token by its own
			// equality, as all scripts were until CR-096 phase 5 (words alternating, the insertion first)
			operators2.clear();
			tokens2.clear();
			final List<Operator> plainOperators = operators2;
			final List<XMLToken> plainTokens = tokens2;
			try {
				if (scriptsThrown > 2) throw new java.util.NoSuchElementException("a test asked for it");
				new org.pageseeder.diffx.algorithm.MatrixXMLAlgorithm().diff(givenNewer.tokens(), givenOlder.tokens(),
						new org.pageseeder.diffx.api.DiffHandler<XMLToken>() {
							@Override
							public void handle(Operator operator, XMLToken token) {
								plainOperators.add(operator.flip()); // (the newer is diffx's "from": its deletions are the newer's insertions)
								plainTokens.add(token);
							}
						});
				if (problemWith(operators2, tokens2) != null) return problem;
			} catch (RuntimeException e) {
				thrown("diffx's own", e, givenNewer, givenOlder);
				return problem;
			}
			log.info("The difference aligned by words can't be written (" + problem + "); diffx's own is written");
		}
		operators.clear();
		operators.addAll(operators2);
		tokens.clear();
		tokens.addAll(tokens2);
		return null;
	}

	/**
	 * How many of a pair's scripts throw, in the order they are tried (not final: a test sets it, to take the paths
	 * of a script which fails outright): 1 the one aligned by words, 2 the one aligned by text too, 3 diffx's own too.
	 */
	static int scriptsThrown = 0;

	/**
	 * A script which threw (CR-096 phase 5: diffx's walk threw NoSuchElementException on an alignment it could not
	 * write through the nesting): logged, with the two sequences' sizes, and the next script is tried; when the last
	 * has failed, the two are written whole.  No comparison fails outright from a script.
	 *
	 * @return the problem, as {@link #problemWith} would name one
	 */
	private static String thrown(String which, RuntimeException e, Sequence newer, Sequence older) {
		String problem = "not made: the script " + which + " threw " + e;
		StackTraceElement[] trace = e.getStackTrace();
		wholeLog.warn("A difference's script failed (" + which + "): " + e + (trace.length > 0 ? " at " + trace[0] : "")
				+ "; newer " + newer.size() + " tokens, older " + older.size() + ".  The next way of writing the two is tried.");
		return problem;
	}

	/**
	 * Runs the diff, and writes its edit script to the formatter only if the script makes well-formed, strictly
	 * nested output (CR-096 phase 2); otherwise writes the two sequences as the newer inserted and the older deleted,
	 * as a range too large to diff is written, and logs why.  diffx's walk is constrained only by end tags
	 * balancing, so it can match a token inside an inserted or deleted element: a deleted table was seen written
	 * inside an inserted paragraph's w:pPr, the paragraph never closed, which no redline can be made of (and, before
	 * CR-096 phase 1, made an empty one).  pageseeder/diffx's strict nesting option (PR #13, unreleased) rules this
	 * out at the source; this check stays as the backstop.
	 */
	static void guarded(Sequence seq1, Sequence seq2, LegacyDiffOutput formatter) {
		final List<Operator> operators = new ArrayList<Operator>();
		final List<XMLToken> tokens = new ArrayList<XMLToken>();
		String problem = script(seq1, seq2, operators, tokens, formatter.settings);
		if (problem == null) {
			for (int i = 0; i < tokens.size(); i++) {
				formatter.handle(operators.get(i), tokens.get(i));
			}
		} else {
			log.warn("The difference diffx computed for a changed range (" + seq1.size() + " + " + seq2.size()
					+ " tokens) is " + problem + "; the range is written as the newer inserted and the older deleted");
			writeWhole(seq1, seq2, formatter);
		}
	}

	private static final String W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	/** The WordprocessingML elements which are content, not properties: misnested, these become a w:del in a w:ins */
	private static final java.util.Set<String> CONTENT = new java.util.HashSet<String>(java.util.Arrays.asList(
			"p", "r", "t", "tbl", "tr", "tc", "sdt", "sdtContent", "hyperlink", "drawing", "pict", "object", "delText",
			"instrText", "fldSimple", "smartTag", "customXml", "ins", "del", "moveFrom", "moveTo", "br", "tab", "sym",
			"footnoteReference", "endnoteReference", "commentReference", "fldChar", "txbxContent"));

	/** A properties element (w:rPr, w:pPr, w:tblPr, w:trPr, w:tcPr, w:sectPr, w:sdtPr, w:tblPrEx, w:rPrChange ...) */
	private static boolean isProperties(XMLToken token) {
		String name = localName(token);
		return W_NS.equals(token.getNamespaceURI())
				&& (name.endsWith("Pr") || name.endsWith("PrEx") || name.endsWith("PrChange"));
	}

	private static String localName(XMLToken token) {
		String name = token.getName();
		int colon = name == null ? -1 : name.indexOf(':');
		return colon < 0 ? String.valueOf(name) : name.substring(colon + 1);
	}

	/**
	 * Why this edit script can't be written as a redline, or null if it can: an end tag which doesn't close the
	 * element last opened, or an element left open (not well-formed); or deleted content or text inside an
	 * inserted element, or the reverse (not strictly nested).  A deleted or inserted element inside an open
	 * properties element (w:rPr, w:pPr ...), unless it is content (a w:p, w:r, w:tbl ...), is a formatting
	 * difference, which diffx2wml writes as a w:rPrChange or w:pPrChange, never as a w:del or w:ins, wherever the
	 * properties stand, so it passes.
	 * <p>
	 * Nor may anything be matched inside an inserted or deleted element (an element, properties included, or text
	 * which isn't white space): what an inserted element holds is in the newer document alone, so a match there has
	 * taken something of the older's out of its own place.  diffx's walk does that where tags repeat: an older
	 * paragraph's w:pPr was matched with the w:pPr of a text box's paragraph, inside a run the newer inserted (its
	 * properties "deleted" there, where no w:pPrChange is written), so the paragraph's own older properties were
	 * recorded as none, and rejecting the changes lost its numbering and indents; an older empty paragraph was
	 * matched with one inside an inserted mc:AlternateContent's Fallback.  Until CR-096 phase 5 this was not
	 * checked.
	 */
	static String problemWith(List<Operator> operators, List<XMLToken> tokens) {
		java.util.Deque<XMLToken> open = new java.util.ArrayDeque<XMLToken>();
		java.util.Deque<Operator> openOperators = new java.util.ArrayDeque<Operator>();
		int inserted = 0, deleted = 0; // open elements inserted, and deleted
		int properties = 0; // open properties elements
		for (int i = 0; i < tokens.size(); i++) {
			XMLToken token = tokens.get(i);
			Operator operator = operators.get(i);
			XMLTokenType type = token.getType();
			boolean element = type == XMLTokenType.START_ELEMENT || type == XMLTokenType.ELEMENT;
			if (element || (type == XMLTokenType.TEXT && !token.isWhitespace())) {
				if (operator == Operator.MATCH && (inserted > 0 || deleted > 0)) {
					return "not strictly nested: matched " + (type == XMLTokenType.TEXT ? "text" : "<" + token.getName() + ">")
							+ " inside " + (inserted > 0 ? "an inserted" : "a deleted") + " element";
				}
				boolean formatting = element && properties > 0
						&& !(W_NS.equals(token.getNamespaceURI()) && CONTENT.contains(localName(token)));
				if (!formatting
						&& ((operator == Operator.DEL && inserted > 0) || (operator == Operator.INS && deleted > 0))) {
					return "not strictly nested: " + (operator == Operator.DEL ? "deleted " : "inserted ")
							+ (type == XMLTokenType.TEXT ? "text" : "<" + token.getName() + ">")
							+ " inside " + (operator == Operator.DEL ? "an inserted" : "a deleted") + " element";
				}
			}
			if (type == XMLTokenType.START_ELEMENT) {
				open.push(token);
				openOperators.push(operator);
				if (operator == Operator.INS) inserted++;
				else if (operator == Operator.DEL) deleted++;
				if (isProperties(token)) properties++;
			} else if (type == XMLTokenType.END_ELEMENT) {
				if (open.isEmpty()) {
					return "not well-formed: </" + token.getName() + "> with no element open";
				}
				XMLToken start = open.pop();
				Operator startOperator = openOperators.pop();
				if (startOperator == Operator.INS) inserted--;
				else if (startOperator == Operator.DEL) deleted--;
				if (isProperties(start)) properties--;
				if (!start.getName().equals(token.getName())
						|| !String.valueOf(start.getNamespaceURI()).equals(String.valueOf(token.getNamespaceURI()))) {
					return "not well-formed: </" + token.getName() + "> closing <" + start.getName() + ">";
				}
			}
		}
		if (!open.isEmpty()) {
			return "not well-formed: <" + open.peek().getName() + "> left open";
		}
		return null;
	}

	/**
	 * The older sequence (seq2) all deleted and the newer (seq1) all inserted, in Word's order
	 * ({@link EditScript#replaced}: the deletion first, or for Word for Mac the insertion, {@link CompareSettings#order};
	 * until CR-096 phase 5 the newer was always written first): a range too large to diff, or one diffx got wrong.
	 */
	static void writeWhole(Sequence seq1, Sequence seq2, LegacyDiffOutput formatter) {
		formatter.addNamespaces(seq1.getNamespaces());
		formatter.addNamespaces(seq2.getNamespaces());
		EditScript.replaced(seq2.tokens(), seq1.tokens(), formatter, formatter.settings.order());
	}

	/**
	 * A changed range at or over this many tokens (both sides) is written whole, not diffed.  The tokens counted are
	 * those the alignment sees ({@link #size}): a word with the spaces and punctuation after it is one.
	 */
	static final int LARGEST_DIFFED = 5000;

	/** A sequence's size against {@link #LARGEST_DIFFED}: the tokens the algorithm's table has of it ({@link EditScript#size}) */
	static int size(Sequence sequence) {
		return EditScript.size(sequence);
	}

	/**
	 * A changed range (CR-096 phase 3).  Its tables, or in a table its rows, are paired with the older side's
	 * ({@link #pairs}), and each pair is diffed inside ({@link #diffElement}): a table row by row, a row cell by cell, a
	 * cell's content as a body's.  What lies before, between and after the pairs is a stretch ({@link #planStretch}),
	 * so nothing is diffed across a paired table or row.  Until then a table was one item of the
	 * range: one changed cell made the whole table changed, diffed as one sequence with whatever else the range held,
	 * or, at 5,000 tokens, written deleted and reinserted.
	 *
	 * @param newer the range's items in the newer document, each an element's (or other node's) tokens
	 * @param older the range's items in the older document
	 */
	static void diffRange(List<Sequence> newer, List<Sequence> older, LegacyDiffOutput formatter) {
		List<Op> ops = new ArrayList<Op>();
		planRange(newer, older, false, false, false, ops);
		for (Op op : ops) write(op, formatter);
	}

	/** Logs each stretch with content on both sides which is written whole, not diffed, and why (CR-096 phase 4) */
	static Logger wholeLog = LoggerFactory.getLogger(Docx4jDriver.class.getName() + ".whole"); // not final: tests replace it, to read its lines

	/** What a step of a container's plan is */
	private enum Step {
		/** an item in both documents, written as it is */
		SAME,
		/** two paragraphs, paired: {@link #diffParagraph} */
		PARAGRAPHS,
		/** two tables or rows, paired: {@link #diffElement} */
		ELEMENTS,
		/** two content controls, or two w:sectPr, paired: diffed alone, as one sequence each */
		ALONE,
		/** an item of the newer document only, inserted whole */
		INSERTED,
		/** an item of the older document only, deleted whole */
		DELETED,
		/** items diffed as one sequence a side, or written whole, as every changed range was before CR-096 */
		STRETCH
	}

	/** A paired paragraph's mark: in both documents; or the newer's alone (inserted), or the older's alone (deleted) */
	private static final int MARK_KEPT = 0, MARK_INSERTED = 1, MARK_DELETED = 2;

	/** A step of a container's plan: what is written for one item, or one pair, of its children */
	private static final class Op {
		final Step step;
		final Sequence n, o; // the newer's item, the older's
		List<Sequence> ns, os; // a STRETCH's items
		String whole; // a STRETCH written whole: why (else diffed)
		boolean record; // ELEMENTS: a row which records its older properties
		int mark = MARK_KEPT; // PARAGRAPHS
		boolean parts; // PARAGRAPHS: not diffed; the older's content deleted, then the newer's inserted
		int range = -1; // the changed range it is of; -1 for an item outside them
		boolean apart; // SAME: an empty paragraph in both documents, found in a changed range, which it is no part of
		boolean cuts; // whether its container pairs a paragraph cut to its first part (plan): for a control's content
		boolean label; // PARAGRAPHS: only the typed label the two start with is kept (labelPair)

		Op(Step step, Sequence n, Sequence o) {
			this.step = step;
			this.n = n;
			this.o = o;
		}
	}

	/**
	 * The plan for two lists of sibling items (a body's children, a cell's, a table's): aligned by an LCS on their
	 * content, an item in both written as it is, and each changed range planned ({@link #planRange}).
	 * <p>
	 * Among block-level content, an empty paragraph ({@link #isBlank}) is never an anchor of that alignment (CR-096
	 * phase 4c, section 3.5): Word aligns paragraphs with text ahead of empty ones.  Older P and an empty paragraph,
	 * newer an empty paragraph and P edited: aligned on the two empty paragraphs, which are identical, P was deleted
	 * and its edited version inserted, whole; Word pairs the two, inserts the newer's empty paragraph before the pair
	 * and deletes the older's after it.  So only the other items are aligned (which also keeps the alignment's work
	 * to the items which differ, however many empty paragraphs a long document has), and each run of empty paragraphs
	 * belongs to the stretch between the two anchors around it.  Such a stretch holding empty paragraphs alone, the
	 * same in both documents, is written as it is.  Any other is a changed range, where two empty paragraphs still
	 * pair by their markup, below any pair sharing text ({@link Bag#anchored}); a pair of identical ones is written
	 * as it is, and is no part of the changed range it was found in (the range is two ranges, or, holding nothing
	 * else, none).
	 * (A range over {@link #mostCandidates} is first aligned on its items' words, {@link #align}, which no empty
	 * paragraph has: there they are anchors still.)
	 *
	 * @param recordRows whether paired rows record their older properties (a table whose grid's columns change)
	 * @param blocks whether the items are block-level content (a body's, a cell's), whose paragraphs are paired
	 * @param cuts whether a paragraph cut to its first part is paired with it ({@link Bag#sentences}): in a body, or a
	 *        block control's content there, not in a cell.  Handed down from the comparison's root, and on to a
	 *        control's content by its step: nothing of one comparison is kept where another could see it.
	 */
	private static List<Op> plan(List<Sequence> newer, List<Sequence> older, boolean recordRows, boolean blocks, boolean cuts,
			CompareSettings settings, boolean swapped) {
		if (blocks && settings.moves) {
			// a paragraph's last sentences, moved, as a paragraph of their own in the alignment (Tails)
			Tails tails = Tails.of(newer, older);
			if (tails != null) {
				List<Op> ops = plan0(tails.newer, tails.older, recordRows, blocks, cuts, settings, swapped);
				if (tails.settle(ops)) {
					for (Op op : ops) op.cuts = cuts;
					return ops;
				}
			}
		}
		return plan0(newer, older, recordRows, blocks, cuts, settings, swapped);
	}

	/**
	 * A paragraph's last sentences split off as a paragraph of their own (CR-096 phase 6, section 3.16, round w18's
	 * tail18; w16's R7).  Older "A. B." and, further on, "N."; newer "A." and "N. B.": where B holds more text than A,
	 * Word splits the older paragraph before B (A's mark is then an inserted one), and B, with the older paragraph's
	 * mark, is a paragraph of its own among the others; at its new place the paragraph it joins is merged with it
	 * (N's mark deleted).  B then takes part in the alignment as any paragraph: the side holding more text stays
	 * ({@link Anchors}), so B of 25 words moves past two paragraphs of 14, and B of 40 stays while they, and N, move
	 * to stand before it.  Where B holds no more than A (10 words after 10, 25 after 25 or 40) there is no split: the
	 * sentence is deleted at one end and inserted at the other, as before.  The same where B becomes a new paragraph
	 * of its own further on (TN): the split, and the space which joined A and B deleted with A.
	 * <p>
	 * Here: before a container is planned, such an older paragraph is replaced by two (its head, its tail) and such a
	 * newer paragraph likewise; the plan is made of those; then each step holding a head is put right
	 * ({@link #settle}): a head kept or paired has its mark inserted (the older's head, which has no mark of its own)
	 * or deleted (the newer's); a head which came out deleted or inserted whole is joined to its tail again.  Should
	 * the plan have used a piece in any other way (in a stretch diffed as one, as a part of a split), the container
	 * is planned again without any of this.
	 * <p>
	 * Only what was measured: the tail is whole sentences ({@link Sentences}) ending a paragraph of each side (or, in
	 * the newer, a paragraph of its own).  Each side's paragraph is cut by its own weights: where its tail weighs more
	 * than its head (all but white space, as the alignment weighs) and the head alone is a paragraph of the other
	 * side.  So with 25 words after 25, or after 40, the older paragraph is whole and the sentence deleted in it, while
	 * the newer's, 25 words after 10, is cut: its head's mark deleted and the sentence a paragraph inserted, no move
	 * (round w18's T25_25 and T40_25).  Paragraphs of text only.  ASSUMED: that the newer's cut depends on the newer
	 * paragraph's own head and tail alone; every far paragraph measured held 10 or 12 words before the tail, so a
	 * tail joining a longer paragraph (no cut there, by this rule) is unmeasured.  Not done: a first sentence moved to
	 * the start of a paragraph further on (unmeasured).
	 */
	private static final class Tails {
		final List<Sequence> newer = new ArrayList<Sequence>(), older = new ArrayList<Sequence>();
		/** a head, by identity: {the whole paragraph it is of, its tail} */
		private final java.util.Map<Sequence, Sequence[]> olderHeads = new java.util.IdentityHashMap<Sequence, Sequence[]>(),
				newerHeads = new java.util.IdentityHashMap<Sequence, Sequence[]>();

		/** A paragraph's text, white space and all, where it holds nothing but its properties and runs of text; else null */
		private static String text(Sequence item, List<Integer> tokenAt) {
			if (!isW(item, "p")) return null;
			int start = contentStart(item);
			if (start < 0) return null;
			List<XMLToken> tokens = item.tokens();
			StringBuilder text = new StringBuilder();
			for (int i = start; i < tokens.size() - 1; i++) {
				XMLToken token = tokens.get(i);
				if (token.getType() == XMLTokenType.TEXT) {
					for (int c = 0; c < token.getValue().length(); c++) tokenAt.add(c == 0 ? i : -1);
					text.append(token.getValue());
				} else if (token.getType() == XMLTokenType.START_ELEMENT) {
					String name = localName(token);
					if (!W_NS.equals(token.getNamespaceURI())) return null;
					if ("rPr".equals(name)) i = endOf(tokens, i);
					else if (!"r".equals(name) && !"t".equals(name)) return null;
				}
			}
			return text.toString();
		}

		private static long weight(String text) {
			long n = 0;
			for (int i = 0; i < text.length(); i++) if (!Character.isWhitespace(text.charAt(i))) n++;
			return n;
		}

		/** The two lists with such paragraphs in two; or null where there is none */
		static Tails of(List<Sequence> newer, List<Sequence> older) {
			java.util.Set<String> olderTexts = new java.util.HashSet<String>(), newerTexts = new java.util.HashSet<String>();
			String[] olderText = new String[older.size()], newerText = new String[newer.size()];
			List<List<Integer>> olderTokens = new ArrayList<List<Integer>>(), newerTokens = new ArrayList<List<Integer>>();
			for (int j = 0; j < older.size(); j++) {
				List<Integer> at = new ArrayList<Integer>();
				olderText[j] = text(older.get(j), at);
				olderTokens.add(at);
				if (olderText[j] != null) olderTexts.add(olderText[j].trim());
			}
			for (int i = 0; i < newer.size(); i++) {
				List<Integer> at = new ArrayList<Integer>();
				newerText[i] = text(newer.get(i), at);
				newerTokens.add(at);
				if (newerText[i] != null) newerTexts.add(newerText[i].trim());
			}
			// each side's tails, by their text with the white space before them: {index, the cut, 1 where the tail
			// outweighs its head and the head is a paragraph of the other side}; index -1 for a text two tails have
			// (a head is no paragraph of the other side for this where that paragraph is the other side's last: paired
			// with it, the head's mark would be deleted, or inserted, against the container's last mark)
			java.util.Set<String> olderHeads = new java.util.HashSet<String>(olderTexts), newerHeads = new java.util.HashSet<String>(newerTexts);
			for (int j = older.size() - 1; j >= 0; j--) {
				if (isMarker(older.get(j)) || isW(older.get(j), "sectPr")) continue;
				if (olderText[j] != null) olderHeads.remove(olderText[j].trim());
				break;
			}
			for (int i = newer.size() - 1; i >= 0; i--) {
				if (isMarker(newer.get(i)) || isW(newer.get(i), "sectPr")) continue;
				if (newerText[i] != null) newerHeads.remove(newerText[i].trim());
				break;
			}
			java.util.Map<String, int[]> olderTails = tails(olderText, olderTokens, newerTexts, newerHeads), newerTails = tails(newerText, newerTokens, olderTexts, olderHeads);
			if (olderTails.isEmpty()) return null;
			int[] olderCut = new int[older.size()], newerCut = new int[newer.size()];
			java.util.Arrays.fill(olderCut, -1);
			java.util.Arrays.fill(newerCut, -1);
			boolean any = false;
			// a tail ending a paragraph of each side: each is cut where its own tail outweighs its own head
			for (java.util.Map.Entry<String, int[]> e : olderTails.entrySet()) {
				int[] o = e.getValue(), n = newerTails.get(e.getKey());
				if (n == null || o[0] < 0 || n[0] < 0 || o[2] == 0 && n[2] == 0) continue;
				if (o[2] == 1 && olderCut[o[0]] < 0) olderCut[o[0]] = o[1];
				if (n[2] == 1 && newerCut[n[0]] < 0) newerCut[n[0]] = n[1];
				any = true;
			}
			// a tail which is a paragraph of its own in the newer (no white space before it there): the older is cut after the space
			for (int i = 0; i < newer.size(); i++) {
				String u = newerText[i];
				if (u == null || u.isEmpty() || Character.isWhitespace(u.charAt(0)) || olderTexts.contains(u.trim())) continue;
				// (looked up, not searched for: with the one space which joined it to its head)
				int[] o = olderTails.get(" " + u);
				if (o == null || o[0] < 0 || o[2] == 0 || olderCut[o[0]] >= 0) continue;
				if (olderTokens.get(o[0]).get(o[1] + 1) < 0) continue;
				olderCut[o[0]] = o[1] + 1;
				any = true;
			}
			if (!any) return null;
			// (Not a container's last paragraph: its mark is the container's last, never deleted nor inserted, and what
			// is written at a container's end is lastMark's.  Cut, its tail was deleted mark and all, and accepting left
			// an empty paragraph at the body's end.)
			for (int j = older.size() - 1; j >= 0; j--) {
				if (isMarker(older.get(j)) || isW(older.get(j), "sectPr")) continue;
				olderCut[j] = -1;
				break;
			}
			for (int i = newer.size() - 1; i >= 0; i--) {
				if (isMarker(newer.get(i)) || isW(newer.get(i), "sectPr")) continue;
				newerCut[i] = -1;
				break;
			}
			Tails out = new Tails();
			for (int j = 0; j < older.size(); j++) out.cut(older.get(j), olderCut[j] < 0 ? -1 : olderTokens.get(j).get(olderCut[j]), out.older, out.olderHeads);
			for (int i = 0; i < newer.size(); i++) out.cut(newer.get(i), newerCut[i] < 0 ? -1 : newerTokens.get(i).get(newerCut[i]), out.newer, out.newerHeads);
			return out.olderHeads.isEmpty() && out.newerHeads.isEmpty() ? null : out;
		}

		/**
		 * The tails of one side's paragraphs: for each end of a sentence but the last, what follows it, where that is
		 * whole sentences; flagged where it outweighs what stands before it and that head is a whole paragraph of the
		 * other side.  Not of a paragraph the other side has whole.
		 */
		private static java.util.Map<String, int[]> tails(String[] texts, List<List<Integer>> tokens, java.util.Set<String> otherTexts, java.util.Set<String> otherHeads) {
			java.util.Map<String, int[]> out = new java.util.HashMap<String, int[]>();
			for (int j = 0; j < texts.length; j++) {
				String t = texts[j];
				if (t == null || t.trim().isEmpty() || otherTexts.contains(t.trim()) || !Sentences.endsAt(t, t.length())) continue;
				for (int e : Sentences.endsIn(t, 0, t.length() - 1)) {
					int s2 = e;
					while (s2 < t.length() && Character.isWhitespace(t.charAt(s2))) s2++;
					if (s2 == e || s2 >= t.length() || tokens.get(j).get(e) < 0) continue;
					String head = t.substring(0, e);
					boolean cut = weight(t.substring(s2)) > weight(head) && otherHeads.contains(head.trim());
					int[] was = out.put(t.substring(e), new int[] { j, e, cut ? 1 : 0 });
					if (was != null) out.put(t.substring(e), new int[] { -1, 0, 0 });
				}
			}
			return out;
		}

		/** A paragraph as its head and its tail, cut before a token of its text; or as it is */
		private void cut(Sequence p, int token, List<Sequence> list, java.util.Map<Sequence, Sequence[]> heads) {
			int start = token < 0 ? -1 : contentStart(p);
			// (a cut inside a run of text and its w:t only: what Division cuts at too)
			if (token < 0 || start < 0 || open(p.tokens(), start, token).size() != 2) {
				list.add(p);
				return;
			}
			Sequence head = slice(p, start, start, token), tail = slice(p, start, token, p.tokens().size() - 1);
			heads.put(head, new Sequence[] { p, tail });
			list.add(head);
			list.add(tail);
		}

		/**
		 * Puts right each step of the plan which holds a head.
		 *
		 * @return false where the plan used a head or a tail in a way this can't put right: the plan is then to be
		 *         made again of the paragraphs as they are
		 */
		boolean settle(List<Op> ops) {
			java.util.Map<Sequence, Integer> olderAt = new java.util.IdentityHashMap<Sequence, Integer>(), newerAt = new java.util.IdentityHashMap<Sequence, Integer>();
			java.util.Set<Sequence> mine = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Sequence, Boolean>());
			mine.addAll(older);
			mine.addAll(newer);
			for (int k = 0; k < ops.size(); k++) {
				Op op = ops.get(k);
				if (op.step == Step.STRETCH || op.step == Step.ELEMENTS || op.step == Step.ALONE) continue;
				if (op.o != null) olderAt.put(op.o, k);
				if (op.n != null) newerAt.put(op.n, k);
			}
			// every piece stands in a step of its own kind, with nothing made of it
			for (int side = 0; side < 2; side++) {
				for (java.util.Map.Entry<Sequence, Sequence[]> e : (side == 0 ? olderHeads : newerHeads).entrySet()) {
					for (Sequence piece : new Sequence[] { e.getKey(), e.getValue()[1] }) {
						Integer k = (side == 0 ? olderAt : newerAt).get(piece);
						if (k == null) return false;
						Op op = ops.get(k);
						if (op.parts || op.label || op.mark != MARK_KEPT) return false;
						if (op.step == Step.PARAGRAPHS && !(mine.contains(op.n) && mine.contains(op.o))) return false;
						if (op.step == Step.SAME && !isW(op.n, "p")) return false;
					}
				}
			}
			java.util.Set<Integer> gone = new java.util.HashSet<Integer>();
			for (int side = 0; side < 2; side++) {
				for (java.util.Map.Entry<Sequence, Sequence[]> e : (side == 0 ? olderHeads : newerHeads).entrySet()) {
					Sequence head = e.getKey(), whole = e.getValue()[0], tail = e.getValue()[1];
					int k = (side == 0 ? olderAt : newerAt).get(head), t = (side == 0 ? olderAt : newerAt).get(tail);
					Op op = ops.get(k), tailOp = ops.get(t);
					if (side == 0 && swappedOf(ops) && op.step == Step.SAME && tailOp.step == Step.DELETED && t == k + 1
							&& !reservedOf(ops).contains(tail)) {
						// Word for Mac (CR-096 phase 7; its redline of round w18's T25_25 and T40_25).  The plan is made
						// of the two documents the other way round (planned): this "older" paragraph is the newer
						// document's, "N. B.", where the older document has "N." and B was the last sentence of a
						// paragraph further up, no move.  Windows deletes N's mark and inserts B as a paragraph, which
						// the steps below would give here too.  Mac writes the insertion first, its mark with it: the
						// newer's paragraph whole, N kept and B inserted, its mark inserted; then the older's mark
						// deleted, on a paragraph of nothing else.
						Op now = new Op(Step.PARAGRAPHS, op.n, whole);
						now.mark = MARK_DELETED;
						now.range = op.range;
						ops.set(k, now);
						Op mark = new Op(Step.INSERTED, propertiesOnly(op.n), null);
						mark.range = tailOp.range;
						ops.set(t, mark);
						continue;
					}
					if (op.step == Step.SAME || op.step == Step.PARAGRAPHS) {
						// kept or paired: the older's head has no mark of its own (the newer's is inserted); the newer's
						// head has none either (the older's is deleted)
						Op now = new Op(Step.PARAGRAPHS, side == 0 ? op.n : head, side == 0 ? head : op.o);
						now.mark = side == 0 ? MARK_INSERTED : MARK_DELETED;
						now.range = op.range;
						ops.set(k, now);
					} else {
						// deleted (inserted) whole: it is its tail's paragraph still
						Op now;
						if (tailOp.step == Step.DELETED || tailOp.step == Step.INSERTED) {
							now = new Op(tailOp.step, side == 0 ? null : whole, side == 0 ? whole : null);
						} else {
							now = new Op(Step.PARAGRAPHS, side == 0 ? tailOp.n : whole, side == 0 ? whole : tailOp.o);
						}
						now.range = Math.max(op.range, tailOp.range);
						ops.set(t, now);
						gone.add(k);
					}
				}
			}
			for (int k = ops.size() - 1; k >= 0; k--) {
				if (gone.contains(k)) ops.remove(k);
			}
			return true;
		}
	}

	private static List<Op> plan0(List<Sequence> newer, List<Sequence> older, boolean recordRows, boolean blocks, boolean cuts,
			CompareSettings settings, boolean swapped) {
		Plan ops = new Plan();
		ops.swapped = swapped;
		ops.settings = settings;
		if (newer.isEmpty() && older.isEmpty()) return ops;
		if (newer.isEmpty() || older.isEmpty()) {
			planRange(newer, older, recordRows, blocks, cuts, ops);
			for (Op op : ops) {
				op.range = 0;
				op.cuts = cuts;
			}
			return ops;
		}
		// the items aligned: all of them or, among blocks, those which aren't empty paragraphs
		List<Integer> ni = new ArrayList<Integer>(), oi = new ArrayList<Integer>();
		List<Sequence> nf = newer, of = older;
		if (blocks) {
			nf = new ArrayList<Sequence>();
			of = new ArrayList<Sequence>();
			for (int i = 0; i < newer.size(); i++) {
				if (!isBlank(newer.get(i))) { ni.add(i); nf.add(newer.get(i)); }
			}
			for (int j = 0; j < older.size(); j++) {
				if (!isBlank(older.get(j))) { oi.add(j); of.add(older.get(j)); }
			}
		}
		// the anchors, each {newer index, older index}, and after them the two ends
		List<int[]> anchors = new ArrayList<int[]>();
		if (settings.moves && !nf.isEmpty() && !of.isEmpty()) {
			// Moves on (CR-096 phase 6, P2): the items kept in order are those holding most text, a tie keeping the
			// older's first; what is left over is deleted and inserted, and, a paragraph, may be a move
			// (Word for Mac, whose plan is made the other way round, swapped: only paragraphs whose text is the
			// same weigh.  An edited paragraph in a block moved doesn't keep its block in place, and is deleted and
			// inserted whole where Windows pairs it: phase 7, section 3.18, its redline of round w15's ME.  One
			// with the same text and other properties does weigh: three paragraphs of 135 words, two of them given
			// an indent, moved past two of 19 are the ones kept, as Windows keeps them.)
			for (int[] pair : Anchors.heaviest(nf, of, blocks, swapped)) {
				anchors.add(blocks ? new int[] { ni.get(pair[0]), oi.get(pair[1]) } : pair);
			}
		} else if (!nf.isEmpty() && !of.isEmpty()) {
			RangeDifference[] rd = RangeDifferencer.findDifferences(new EventSequenceComparator(nf), new EventSequenceComparator(of));
			int a = 0, b = 0;
			for (int d = 0; d <= rd.length; d++) {
				int to = d < rd.length ? rd[d].leftStart() : nf.size();
				for (; a < to; a++, b++) anchors.add(blocks ? new int[] { ni.get(a), oi.get(b) } : new int[] { a, b });
				if (d < rd.length) {
					a = rd[d].leftEnd();
					b = rd[d].rightEnd();
				}
			}
		}
		if (blocks && !settings.moves) byContent(anchors, newer, older);
		if (blocks && settings.moves) reserve(anchors, newer, older, ops.reserved);
		anchors.add(new int[] { newer.size(), older.size() });
		int i0 = 0, j0 = 0, r = 0;
		for (int[] anchor : anchors) {
			List<Sequence> sn = newer.subList(i0, anchor[0]), so = older.subList(j0, anchor[1]);
			if (blocks && !sn.isEmpty() && sn.equals(so) && allBlank(sn)) {
				// empty paragraphs alone, the same in both documents
				for (Sequence item : sn) ops.add(new Op(Step.SAME, item, item));
			} else if (!sn.isEmpty() || !so.isEmpty()) {
				int from = ops.size();
				planRange(sn, so, recordRows, blocks, cuts, ops);
				boolean open = false;
				for (int k = from; k < ops.size(); k++) {
					Op op = ops.get(k);
					if (op.apart) {
						if (open) r++; // what follows it is another range
						open = false;
					} else {
						op.range = r;
						open = true;
					}
				}
				if (open) r++;
			}
			if (anchor[0] < newer.size()) ops.add(new Op(Step.SAME, newer.get(anchor[0]), older.get(anchor[1]))); // (the older its own: Tails.settle finds a step by it)
			i0 = anchor[0] + 1;
			j0 = anchor[1] + 1;
		}
		for (Op op : ops) op.cuts = cuts;
		return ops;
	}

	/** A container's plan, and what its changed ranges must know of the container */
	private static final class Plan extends ArrayList<Op> {
		private static final long serialVersionUID = 1L;
		/** the paragraphs kept out of pairing, each with a partner elsewhere in the container ({@link #reserve}); by identity */
		final java.util.Set<Sequence> reserved = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Sequence, Boolean>());
		/**
		 * whether the plan is made of the two documents the other way round ({@link #planned}): "newer" is then the
		 * older document wherever this plan's code says it, and "older" the newer, until the plan is mirrored
		 */
		boolean swapped;
		/** the comparison's settings; null for a plan made without them */
		CompareSettings settings;
	}

	/** Whether a plan is being made of the two documents the other way round ({@link Plan#swapped}) */
	private static boolean swappedOf(List<Op> ops) {
		return ops instanceof Plan && ((Plan) ops).swapped;
	}

	/**
	 * A container's plan as it is written: the plan ({@link #plan}) and, for block-level content, its last paragraph
	 * mark ({@link #lastMark}).
	 * <p>
	 * A mirrored comparison (CR-096 phase 7; {@link CompareSettings#mirrored}): the plan is made of the two lists the
	 * other way round, the newer document's as the older's, and then mirrored: each step's two sides change places,
	 * what was deleted is inserted and what was inserted deleted, a mark inserted is a mark deleted.  The steps keep
	 * their order.  So every choice the plan makes is Word for Windows' choice for the pair the other way round,
	 * which is what Word for Mac writes (sections 3.7 and 3.18, measured on the 114 probe pairs of both runs):
	 * <ul>
	 * <li>whole paragraphs inserted come before those deleted, where Windows deletes first;</li>
	 * <li>a split's deleted space stands after the new mark, at the second part's start, as Windows writes a
	 * merge's inserted space; a merge's inserted space before the deleted mark, as Windows writes a split's;</li>
	 * <li>an empty paragraph given text keeps its mark, as on Windows a paragraph emptied does; an empty paragraph
	 * between a paragraph and its edited version has the marks Windows gives the reverse (section 3.5);</li>
	 * <li>where two equal paragraphs, rows or cell texts swap, the newer's first stays in place ({@link Anchors});
	 * </li>
	 * <li>a container's last mark: what Windows writes for the reverse, each side's part the other's.</li>
	 * </ul>
	 * Each step is then written with its true sides ({@link #write}): properties are the newer's and record the
	 * older's under either target.
	 */
	private static List<Op> planned(List<Sequence> newer, List<Sequence> older, boolean recordRows, boolean blocks, boolean cuts,
			CompareSettings settings) {
		if (!settings.mirrored()) {
			List<Op> ops = plan(newer, older, recordRows, blocks, cuts, settings, false);
			if (blocks) lastMark(ops, settings, false);
			return ops;
		}
		List<Op> ops = plan(older, newer, recordRows, blocks, cuts, settings, true);
		if (blocks) lastMark(ops, settings, true);
		return mirrored(ops);
	}

	/** A plan made of the two documents the other way round, as the plan of the two as they are ({@link #planned}) */
	private static List<Op> mirrored(List<Op> ops) {
		List<Op> out = new ArrayList<Op>(ops.size());
		for (Op op : ops) {
			Step step = op.step == Step.INSERTED ? Step.DELETED : op.step == Step.DELETED ? Step.INSERTED : op.step;
			Op m = new Op(step, op.o, op.n);
			m.ns = op.os;
			m.os = op.ns;
			m.whole = op.whole;
			m.record = op.record;
			m.mark = op.mark == MARK_INSERTED ? MARK_DELETED : op.mark == MARK_DELETED ? MARK_INSERTED : MARK_KEPT;
			m.parts = op.parts;
			m.range = op.range;
			m.apart = op.apart;
			m.cuts = op.cuts;
			m.label = op.label;
			out.add(m);
		}
		return out;
	}

	private static java.util.Set<Sequence> reservedOf(List<Op> ops) {
		return ops instanceof Plan ? ((Plan) ops).reserved : java.util.Collections.<Sequence>emptySet();
	}

	/**
	 * A move outranks a pairing (CR-096 phase 6, P3 and P4; section 3.14).  A paragraph of the older document which is
	 * no anchor, and whose text a paragraph of the newer which is no anchor has too, elsewhere in this container, is
	 * a paragraph moved: Word deletes it where it was and inserts it where it is (as a move), whatever else stands at
	 * either place.  Left to the pairing, it paired with a paragraph at its old place sharing three of its twenty
	 * words (C1), and was then inserted again, whole, at its new place.  So the two are reserved: no pair, no part of
	 * a split or merge; each is written whole where it stands, and {@link MoveMarkup} writes the two as a move.
	 * <p>
	 * By text alone ({@link #moveKey}): the formatting may differ (Word records the change on both sides).  One to
	 * one, the first of several the same with the first (unmeasured).  A copy isn't a move: a paragraph kept, with a
	 * copy added elsewhere, is an anchor, and has no partner here.  Two in the same changed range are left to the
	 * pairing (the same text there is a pair whose formatting changed, not a move).
	 *
	 * @param anchors each {newer index, older index}, in order
	 */
	private static void reserve(List<int[]> anchors, List<Sequence> newer, List<Sequence> older, java.util.Set<Sequence> reserved) {
		java.util.Map<String, List<int[]>> olderBy = new java.util.HashMap<String, List<int[]>>(); // each {index, its range}
		int a = 0;
		for (int j = 0; j < older.size(); j++) {
			while (a < anchors.size() && anchors.get(a)[1] < j) a++;
			if (a < anchors.size() && anchors.get(a)[1] == j) continue;
			String key = moveKey(older.get(j));
			if (key == null) continue;
			List<int[]> list = olderBy.get(key);
			if (list == null) olderBy.put(key, list = new ArrayList<int[]>());
			list.add(new int[] { j, a, 0 });
		}
		if (olderBy.isEmpty()) return;
		a = 0;
		for (int i = 0; i < newer.size(); i++) {
			while (a < anchors.size() && anchors.get(a)[0] < i) a++;
			if (a < anchors.size() && anchors.get(a)[0] == i) continue;
			String key = moveKey(newer.get(i));
			List<int[]> list = key == null ? null : olderBy.get(key);
			if (list == null) continue;
			for (int[] candidate : list) {
				if (candidate[2] != 0) continue;
				candidate[2] = 1; // taken, by the first newer paragraph of this text, a move or not
				if (candidate[1] != a && !cheaperPaired(anchors, newer, older, i, a, candidate[0], candidate[1])) {
					reserved.add(newer.get(i));
					reserved.add(older.get(candidate[0]));
				}
				break;
			}
		}
	}

	/** The most paragraphs of a changed range looked at for one a paragraph would pair with in place ({@link #cheaperPaired}) */
	private static final int PARTNERS_TRIED = 16;

	/**
	 * Whether a paragraph in both documents, at two places, marks less text paired in place at both than moved.
	 * A move outranks a pairing where the paragraph left at the old place shares some words with it (Word's C1 and C2,
	 * section 3.14: half its words at most): moved, that paragraph is inserted whole; paired, half of each is
	 * replaced and the paragraph is inserted again at its new place, which is more.  But older A, three short
	 * paragraphs, C; newer C', the three, A, where C' is A with a phrase inserted and C is A with another: Word pairs
	 * A with C' and C with A, marking the two phrases; moved, C' is inserted whole and C deleted whole (found on a
	 * real pair by a wider run; no purpose-built pair has both ends alike).  So: what moving costs (the characters of
	 * the newer paragraph which would pair with it at the old place, and of the older one which would at the new
	 * place, each then written whole) against what pairing costs (at each place the characters the pair does not
	 * share; or, with no partner there, the paragraph's own).  PROVISIONAL: the shapes between are unmeasured.
	 *
	 * @param i the newer's index of it, in the changed range before anchor a; j the older's, before anchor b
	 */
	private static boolean cheaperPaired(List<int[]> anchors, List<Sequence> newer, List<Sequence> older, int i, int a, int j, int b) {
		Sequence moved = older.get(j);
		java.util.Map<String, Integer> dictionary = new java.util.HashMap<String, Integer>();
		Bag bag = new Bag("p", moved, dictionary);
		long own = characters(moved), moving = 0, pairing = 0;
		boolean any = false;
		for (int side = 0; side < 2; side++) {
			// side 0: the old place, among the newer's paragraphs of the older one's range; side 1: the new place
			int at = side == 0 ? b : a, column = side == 0 ? 0 : 1;
			List<Sequence> items = side == 0 ? newer : older;
			int from = at == 0 ? 0 : anchors.get(at - 1)[column] + 1, to = at < anchors.size() ? anchors.get(at)[column] : items.size();
			long best = -1, partner = 0;
			for (int k = from; k < to && k < from + PARTNERS_TRIED; k++) {
				Sequence item = items.get(k);
				if (!isW(item, "p") || isBlank(item) || item.equals(moved)) continue;
				Bag other = new Bag("p", item, dictionary);
				if (!anchor(bag, other)) continue;
				long common = Math.min(bag.inOrder(other), Math.min(own, characters(item)));
				if (common > best) {
					best = common;
					partner = characters(item);
				}
			}
			if (best < 0) {
				pairing += own;
			} else {
				any = true;
				moving += partner;
				pairing += own + partner - 2 * best;
			}
		}
		return any && pairing < moving;
	}

	/**
	 * What two paragraphs must have alike to be one paragraph moved: their text, with a tab or a break as a character
	 * and anything else in a run by its name and attributes (so a picture is never the same as no picture); not their
	 * properties, their runs' properties, how the text is divided into runs, nor range markers.  Null for anything but
	 * a paragraph with {@link #MOVE_CHARACTERS} letters and digits or more in it.
	 */
	static String moveKey(Sequence item) {
		if (!isW(item, "p")) return null;
		List<XMLToken> tokens = item.tokens();
		StringBuilder key = new StringBuilder();
		int characters = 0;
		java.util.Deque<Boolean> plain = new java.util.ArrayDeque<Boolean>(); // whether each open element is a w:p, w:r or w:t
		for (int i = 0; i < tokens.size(); i++) {
			XMLToken token = tokens.get(i);
			switch (token.getType()) {
			case START_ELEMENT:
				String name = localName(token);
				boolean w = W_NS.equals(token.getNamespaceURI());
				if (w && ("pPr".equals(name) || "rPr".equals(name) || IN_A_BLANK.contains(name) && !"r".equals(name)
						|| name.endsWith("RangeStart") || name.endsWith("RangeEnd"))) {
					i = endOf(tokens, i);
					break;
				}
				boolean p = w && ("p".equals(name) || "r".equals(name) || "t".equals(name));
				plain.push(p);
				if (!p) key.append('<').append(token.getName()).append('>');
				break;
			case END_ELEMENT:
				if (!plain.isEmpty()) plain.pop();
				break;
			case ATTRIBUTE:
				if (!plain.isEmpty() && !plain.peek()) key.append(token.getName()).append('=').append(token.getValue()).append(';');
				break;
			case TEXT:
				String text = token.getValue();
				key.append(text);
				for (int c = 0; c < text.length(); c++) if (Character.isLetterOrDigit(text.charAt(c))) characters++;
				break;
			default:
				break;
			}
		}
		return characters >= MOVE_CHARACTERS ? key.toString() : null;
	}

	/**
	 * The fewest letters and digits of text which is a move.  Word moves a paragraph of one six-letter word and a full
	 * stop, and one of three two-letter words (CR-096 section 3.14, L1 and L7); a paragraph "Ab" deleted in one place
	 * and inserted in another it writes deleted and inserted (round w11's cut pair).  PROVISIONAL: where between two
	 * and six the line falls, and whether it is of characters or of tokens, is unmeasured.
	 */
	static final int MOVE_CHARACTERS = 3;

	/**
	 * The alignment of a container's items by weight (CR-096 phase 6, P2; section 3.14): of the items which are the
	 * same in both documents, those kept in order are the ones holding most text; the others are deleted where they
	 * were and inserted where they are.  Word's redlines of purpose-built pairs: two paragraphs swapped, of 5 and 30
	 * words, move the short one; three of 15 words moved past three of 14 keep the 15-word ones in place; two of the
	 * same length swapped keep the older's first, as two rows swapped do (section 3.3).  An alignment by count, as
	 * {@link RangeDifferencer} makes, kept either of two orders as long as each other.
	 * <p>
	 * The heaviest common subsequence, found among the pairs of equal items alone: a hash map gives the pairs, and a
	 * tree of maxima (a Fenwick tree) over the newer's indexes the heaviest chain after each, so n items take about
	 * n log n steps, where a table of every item against every other would take n squared.  An item weighs its
	 * text's characters, and one more (so that an item of no text counts).  Among chains as heavy, the one keeping
	 * the older's earliest item, then its next.  A value standing many times on both sides (over {@link #MOST_PAIRS}
	 * pairs) is paired in order only, its first with its first.
	 * <p>
	 * Unmeasured: whether Word weighs text or counts paragraphs first.  Every case measured fits both (none has
	 * fewer, longer paragraphs moved past more, shorter ones holding less text).
	 */
	static final class Anchors {

		private Anchors() {}

		/** The most pairs one value gives (its occurrences in the newer times those in the older) before it is paired in order only */
		static final int MOST_PAIRS = 64;

		/**
		 * @param paragraphs whether the items are block-level content.  Then a paragraph standing directly beside an
		 *        item kept, on both sides, and alike enough to pair with the one so standing on the other side
		 *        ({@link Docx4jDriver#anchor}), weighs what the two have in common, in order, while the chain is found:
		 *        of three paragraphs of 15 words moved past three of 14, the middle one with a word replaced, Word
		 *        keeps the three of 15 in place and pairs the edited one (CR-096 section 3.14, ME); by the two which
		 *        are unchanged alone, 30 words against 42, the others would stay.  Such a pair is no anchor: it
		 *        is left to the pairing of the changed range it then stands in.
		 * @return each {newer index, older index} kept, in order
		 */
		static List<int[]> heaviest(List<Sequence> newer, List<Sequence> older, boolean paragraphs) {
			return heaviest(newer, older, paragraphs, false);
		}

		/**
		 * @param sameTextOnly whether, of the paragraphs beside an item kept, only one whose text is the same as its
		 *        counterpart's weighs (its properties, or its runs, differ): Word for Mac's plan (CR-096 phase 7).
		 *        An edited paragraph then weighs nothing.
		 */
		static List<int[]> heaviest(List<Sequence> newer, List<Sequence> older, boolean paragraphs, boolean sameTextOnly) {
			int n = newer.size(), m = older.size();
			java.util.Map<Long, List<Integer>> olderBy = new java.util.HashMap<Long, List<Integer>>();
			for (int j = 0; j < m; j++) {
				Long f = fingerprint(older.get(j));
				List<Integer> list = olderBy.get(f);
				if (list == null) olderBy.put(f, list = new ArrayList<Integer>());
				list.add(j);
			}
			java.util.Map<Long, List<Integer>> newerBy = new java.util.HashMap<Long, List<Integer>>();
			for (int i = 0; i < n; i++) {
				Long f = fingerprint(newer.get(i));
				if (!olderBy.containsKey(f)) continue;
				List<Integer> list = newerBy.get(f);
				if (list == null) newerBy.put(f, list = new ArrayList<Integer>());
				list.add(i);
			}
			// the pairs, by older index: each {newer index, what it weighs, 1 for a pair of two alike only}
			List<List<long[]>> pairsAt = new ArrayList<List<long[]>>();
			java.util.Set<Long> hard = new java.util.HashSet<Long>();
			for (int j = 0; j < m; j++) pairsAt.add(null);
			for (java.util.Map.Entry<Long, List<Integer>> e : newerBy.entrySet()) {
				List<Integer> is = e.getValue(), js = olderBy.get(e.getKey());
				boolean inOrder = (long) is.size() * js.size() > MOST_PAIRS;
				for (int x = 0; x < is.size(); x++) {
					for (int y = inOrder ? x : 0; y < (inOrder ? Math.min(x + 1, js.size()) : js.size()); y++) {
						int i = is.get(x), j = js.get(y);
						if (!newer.get(i).equals(older.get(j))) continue; // (two values of one fingerprint)
						if (pairsAt.get(j) == null) pairsAt.set(j, new ArrayList<long[]>());
						pairsAt.get(j).add(new long[] { i, characters(newer.get(i)) + 1, 0 });
						hard.add((long) i * m + j);
					}
				}
			}
			if (paragraphs) {
				java.util.Map<String, Integer> dictionary = new java.util.HashMap<String, Integer>();
				java.util.Map<Long, long[]> soft = new java.util.TreeMap<Long, long[]>();
				java.util.Set<Integer> inNewer = new java.util.HashSet<Integer>(), inOlder = new java.util.HashSet<Integer>(); // the items of an identical pair
				for (long h : hard) {
					inNewer.add((int) (h / m));
					inOlder.add((int) (h % m));
				}
				for (long h : hard) {
					int i = (int) (h / m), j = (int) (h % m);
					for (int step = -1; step <= 1; step += 2) {
						int si = i + step, sj = j + step;
						long key = (long) si * m + sj;
						if (si < 0 || sj < 0 || si >= n || sj >= m || hard.contains(key) || soft.containsKey(key)) continue;
						// (Not a paragraph the other side has as it is: that one is kept, or it is moved; it is not what
						// another was edited into.  Older A, B, C; newer B, A, where C shares words with A: weighed as
						// B's edited neighbour, A stood with C, and B, of four words, stayed while A, of fifteen, moved.)
						if (inNewer.contains(si) || inOlder.contains(sj)) continue;
						Sequence a = newer.get(si), b = older.get(sj);
						if (!isW(a, "p") || !isW(b, "p")) continue;
						if (sameTextOnly && !sameText(a, b)) continue;
						Bag ba = new Bag("p", a, dictionary), bb = new Bag("p", b, dictionary);
						// (never more than the two would weigh were they the same: the measure counts punctuation, the
						// weight of a pair of identical items its text's characters)
						soft.put(key, anchor(ba, bb) ? new long[] { si, Math.min(ba.inOrder(bb), Math.min(characters(a), characters(b))), 1 } : null);
					}
				}
				for (java.util.Map.Entry<Long, long[]> e : soft.entrySet()) {
					if (e.getValue() == null || e.getValue()[1] <= 0) continue;
					int j = (int) (e.getKey() % m);
					if (pairsAt.get(j) == null) pairsAt.set(j, new ArrayList<long[]>());
					pairsAt.get(j).add(e.getValue());
				}
			}
			// from the older's end: the heaviest chain starting at each pair, and the pair it goes on to
			long[] best = new long[n + 1]; // tree over reversed newer indexes: the heaviest chain starting at a newer index above
			int[] bestPair = new int[n + 1];
			java.util.Arrays.fill(bestPair, -1);
			List<long[]> made = new ArrayList<long[]>(); // each pair: {newer index, older index, its chain's weight, the next pair, 1 if alike only}
			long top = 0;
			int topPair = -1;
			for (int j = m - 1; j >= 0; j--) {
				List<long[]> is = pairsAt.get(j);
				if (is == null) continue;
				int from = made.size();
				// (the highest newer index first, so that of pairs as heavy the one with the lowest takes the tree's place:
				// an older item which the newer has twice stays with the first of them, and the second is the copy)
				java.util.Collections.sort(is, new java.util.Comparator<long[]>() {
					@Override
					public int compare(long[] a, long[] b) {
						return Long.compare(b[0], a[0]);
					}
				});
				for (long[] candidate : is) {
					int i = (int) candidate[0];
					// the heaviest chain among pairs of a newer index above i (and an older index above j: all in the tree)
					long w = 0;
					int next = -1;
					for (int k = n - 1 - i; k > 0; k -= k & -k) {
						if (best[k] > w || best[k] == w && w > 0 && order(made, bestPair[k], n) < order(made, next, n)) {
							w = best[k];
							next = bestPair[k];
						}
					}
					made.add(new long[] { i, j, w + candidate[1], next, candidate[2] });
				}
				for (int p = from; p < made.size(); p++) {
					long[] pair = made.get(p);
					// (as heavy as one in the tree: this one's older index is the lower, so it takes its place)
					for (int k = n - (int) pair[0]; k <= n; k += k & -k) {
						if (pair[2] >= best[k]) {
							best[k] = pair[2];
							bestPair[k] = p;
						}
					}
					if (pair[2] >= top) {
						top = pair[2];
						topPair = p;
					}
				}
			}
			List<int[]> out = new ArrayList<int[]>();
			for (int p = topPair; p >= 0; p = (int) made.get(p)[3]) {
				if (made.get(p)[4] == 0) out.add(new int[] { (int) made.get(p)[0], (int) made.get(p)[1] });
			}
			return out;
		}

		/** Whether two items hold the same text, whatever its runs and their properties */
		private static boolean sameText(Sequence a, Sequence b) {
			return text(a).equals(text(b));
		}

		private static String text(Sequence item) {
			StringBuilder s = new StringBuilder();
			for (XMLToken token : item.tokens()) {
				if (token.getType() == XMLTokenType.TEXT) s.append(token.getValue());
			}
			return s.toString();
		}

		/** A pair's place among pairs as heavy: by its older index, then its newer */
		private static long order(List<long[]> made, int pair, int n) {
			return pair < 0 ? Long.MAX_VALUE : made.get(pair)[1] * (n + 1L) + made.get(pair)[0];
		}
	}

	/**
	 * Paragraphs align by their content (CR-096 5b, R14).  The alignment of a container's items counts them, and
	 * where two alignments keep as many it took either: older [.., a long paragraph X, "Ab"], newer ["Ab", X, ..]
	 * kept "Ab", two characters, and deleted and inserted X, where Word keeps X.  So each anchor is weighed against
	 * the items it stands between: where an item of the older's before it is also the newer's after it (or the
	 * other way round), and holds more text than the anchor, that item is the anchor instead.
	 */
	private static void byContent(List<int[]> anchors, List<Sequence> newer, List<Sequence> older) {
		for (int k = 0; k < anchors.size(); k++) {
			int[] anchor = anchors.get(k);
			int n0 = k == 0 ? -1 : anchors.get(k - 1)[0], o0 = k == 0 ? -1 : anchors.get(k - 1)[1];
			int n1 = k + 1 < anchors.size() ? anchors.get(k + 1)[0] : newer.size(), o1 = k + 1 < anchors.size() ? anchors.get(k + 1)[1] : older.size();
			long most = characters(newer.get(anchor[0]));
			int[] better = null;
			for (int way = 0; way < 2; way++) {
				// way 0: the newer's items before the anchor against the older's after it; way 1: the other way round
				// (by a fingerprint of their tokens: a sequence's own hash code is too weak to key a map on)
				java.util.Map<Long, Integer> before = new java.util.HashMap<Long, Integer>();
				if (way == 0) for (int i = n0 + 1; i < anchor[0]; i++) before.put(fingerprint(newer.get(i)), i);
				else for (int j = o0 + 1; j < anchor[1]; j++) before.put(fingerprint(older.get(j)), j);
				if (before.isEmpty()) continue;
				for (int x = (way == 0 ? anchor[1] : anchor[0]) + 1; x < (way == 0 ? o1 : n1); x++) {
					Sequence item = way == 0 ? older.get(x) : newer.get(x);
					Integer y = before.get(fingerprint(item));
					if (y == null || isBlank(item) || !item.equals(way == 0 ? newer.get(y) : older.get(y))) continue;
					long weight = characters(item);
					if (weight > most) {
						most = weight;
						better = way == 0 ? new int[] { y, x } : new int[] { x, y };
					}
				}
			}
			if (better != null) anchors.set(k, better);
		}
	}

	private static long fingerprint(Sequence item) {
		long h = 1125899906842597L;
		for (XMLToken token : item.tokens()) {
			h = 31 * h + token.getType().ordinal();
			h = 31 * h + String.valueOf(token.getName()).hashCode();
			h = 31 * h + String.valueOf(token.getValue()).hashCode();
		}
		return h;
	}

	/** The characters of an item's text, white space aside */
	private static long characters(Sequence item) {
		long n = 0;
		for (XMLToken token : item.tokens()) {
			if (token.getType() == XMLTokenType.TEXT && !token.isWhitespace()) n += token.getValue().length();
		}
		return n;
	}

	private static boolean allBlank(List<Sequence> items) {
		for (Sequence item : items) {
			if (!isBlank(item)) return false;
		}
		return true;
	}

	/** What an empty paragraph may hold besides its properties: runs, their properties, and range markers */
	private static final java.util.Set<String> IN_A_BLANK = new java.util.HashSet<String>(java.util.Arrays.asList("r", "rPr",
			"bookmarkStart", "bookmarkEnd", "permStart", "permEnd", "proofErr"));

	/**
	 * Whether this is an empty paragraph: one with no text and nothing else in its content, no drawing, object, field,
	 * symbol, tab, break or note reference; only its properties, range markers, and runs holding nothing but their
	 * properties.
	 */
	static boolean isBlank(Sequence item) {
		if (!isW(item, "p")) return false;
		int start = contentStart(item);
		if (start < 0) return false;
		List<XMLToken> tokens = item.tokens();
		for (int i = start; i < tokens.size() - 1; i++) {
			XMLToken token = tokens.get(i);
			if (token.getType() == XMLTokenType.TEXT) {
				if (!token.isWhitespace()) return false;
			} else if (token.getType() == XMLTokenType.START_ELEMENT) {
				String name = localName(token);
				if (!W_NS.equals(token.getNamespaceURI())) return false;
				if ("rPr".equals(name)) {
					i = endOf(tokens, i); // whatever a run's properties are
				} else if (!IN_A_BLANK.contains(name) && !name.endsWith("RangeStart") && !name.endsWith("RangeEnd")) {
					return false;
				}
			}
		}
		return true;
	}

	private static void planRange(List<Sequence> newer, List<Sequence> older, boolean recordRows, boolean blocks, boolean cuts, List<Op> ops) {
		int i0 = 0, j0 = 0;
		List<int[]> pairs = pairs(newer, older);
		for (int[] pair : pairs) {
			planStretch(newer.subList(i0, pair[0]), older.subList(j0, pair[1]), blocks, cuts, false, false, ops);
			Op op = new Op(Step.ELEMENTS, newer.get(pair[0]), older.get(pair[1]));
			op.record = recordRows && isW(op.n, "tr");
			ops.add(op);
			i0 = pair[0] + 1;
			j0 = pair[1] + 1;
		}
		planStretch(newer.subList(i0, newer.size()), older.subList(j0, older.size()), blocks, cuts, true, pairs.isEmpty(), ops);
	}

	/**
	 * The pairs which need an unchanged paragraph directly before them, checked against the pairing as it came out
	 * (CR-096 5d; section 3.12), and those of which only the label is kept.
	 * <p>
	 * Two body paragraphs are a pair by the measure ({@link Bag#anchored}, 2/15 of the longer), or where one is the
	 * other's last whole sentences, whatever stands before them.  Where one is the other's first whole sentences
	 * (R15), or the two start with the same typed label (R20, {@link #label}), they are a pair only directly after an
	 * unchanged paragraph: one in both documents with no change, an empty one too.  A paragraph edited by one word
	 * is not one, nor a rewritten, an inserted or a deleted one, nor none (the body's first paragraph): there Word
	 * writes the two whole.  {@link Bag#anchored} offers such a pair only where the paragraphs before the two are the
	 * same; here the pairing is known, and a pair whose paragraph before is not paired with the other's is taken
	 * out (the two are then written whole).
	 * <p>
	 * A pair starting with the same typed label, directly after an unchanged paragraph, keeps its label; the rest of
	 * the two is compared alone.  Where the rests are no pair of their own (by the measure, or by whole sentences),
	 * the pair is one of which only the label is kept ({@link Op#label}): the older's rest deleted and the newer's
	 * inserted, inside the one paragraph.
	 * <p>
	 * Unmeasured: an unchanged table, or anything else which is no paragraph, directly before (the plan's step for
	 * it is the same as a paragraph's, so it counts); a paragraph before which differs in its formatting only (it is
	 * not unchanged here); rests of which one is the other's first or last whole sentences (a pair of their own
	 * here, as two paragraphs are); two which are a pair by the measure as well as by their label, their rests no
	 * pair (only the label is kept here, as for a pair by the label alone).
	 */
	private static void byWhatIsBefore(List<Sequence> newer, List<Sequence> older, List<int[]> paired, boolean after, java.util.Set<int[]> labelled) {
		java.util.Map<String, Integer> dictionary = new java.util.HashMap<String, Integer>();
		for (int k = 0; k < paired.size(); k++) {
			int[] pair = paired.get(k);
			Sequence n = newer.get(pair[0]), o = older.get(pair[1]);
			if (!isW(n, "p") || !isW(o, "p") || n.equals(o)) continue;
			boolean unchangedBefore;
			if (pair[0] == 0 && pair[1] == 0) {
				unchangedBefore = after;
			} else {
				int[] before = k == 0 ? null : paired.get(k - 1);
				unchangedBefore = before != null && before[0] == pair[0] - 1 && before[1] == pair[1] - 1
						&& newer.get(before[0]).equals(older.get(before[1]));
			}
			// (only two with the same label, or one whose text starts with the other's, are weighed again: a long
			// stretch of edited paragraphs is not)
			String ln = label(n), tn = ln != null ? null : plain(n), to = ln != null ? null : plain(o);
			if (ln != null ? !ln.equals(label(o)) : !(tn.startsWith(to) || to.startsWith(tn))) continue;
			Bag a = new Bag("p", n, dictionary), b = new Bag("p", o, dictionary);
			boolean byMeasure = a.anchored(b) >= 0;
			a.side = 1;
			b.side = -1;
			boolean sameLabel = unchangedBefore && a.label() != null && a.label().equals(b.label());
			if (sameLabel && !a.restAlike(b)) labelled.add(pair);
			if (byMeasure || a.sentences(b, true) != 0) continue; // (the last sentences: whatever stands before)
			if (!unchangedBefore) {
				labelled.remove(pair);
				paired.remove(k--);
			}
		}
	}

	/** The block-level items a stretch pairs by their words: paragraphs, and content controls */
	private static final java.util.Set<String> PARAGRAPH_OR_CONTROL = new java.util.HashSet<String>(java.util.Arrays.asList("p", "sdt"));

	/** The items a stretch of blocks writes whole where they have no pair; anything else is diffed as a stretch was */
	private static final java.util.Set<String> WRITTEN_WHOLE = new java.util.HashSet<String>(java.util.Arrays.asList("p", "sdt", "tbl", "sectPr"));

	/**
	 * Items with no paired table or row between them.
	 * <p>
	 * Block-level content (CR-096 phase 4): its paragraphs are paired with the older side's as Word pairs them (sections
	 * 3.2 and 3.4): in order, one with one, two paragraphs alike enough by Word's measure ({@link Bag#anchored}), the
	 * pairing with the greatest sum of similarities; each pair is diffed alone ({@link #diffParagraph}).  Unlike rows,
	 * paragraphs less alike are not paired: one in one document only is deleted or inserted whole, its mark with it,
	 * the older's first, then the newer's, as Word writes them.  So a paragraph inserted before an edited one is
	 * inserted whole and the edited one keeps its mark, where, diffed as one sequence, the new paragraph's words pulled
	 * the alignment off and the inserted mark could land on the paragraph holding the older text; and a stretch of many
	 * paragraphs is never too large to diff.  Content controls are paired the same way, each pair diffed alone; a
	 * w:sectPr ending both sides likewise.  A table or control with no pair is written whole.  Only a gap holding
	 * something else (custom XML, an altChunk) is diffed as a stretch was before.
	 * <p>
	 * After the pairing (phases 4b and 4c): a paragraph split or paragraphs merged are written as Word marks them
	 * ({@link #division}, {@link Division}); two identical empty paragraphs, which pair here because no empty paragraph
	 * anchors the container's alignment ({@link #plan}), are written as they are; and an empty paragraph inserted
	 * right after a pair, with nothing of the older's left before the next pair, keeps the mark, the pair's being the
	 * inserted one (section 3.5).
	 * <p>
	 * Other content (a table's rows, a row's cells, a paragraph's runs): diffed as one sequence a side (guarded), as
	 * each changed range was before CR-096 phase 3; or written whole, the newer inserted and the older deleted, where
	 * the two are too large to diff, where every item on both sides is a table, none paired, or where either side
	 * holds a row or a cell: a row or cell in one document only is inserted or deleted whole, as Word marks it, never
	 * diffed as tokens with what is beside it (diffx could match its start tag with another row's and insert a cell in
	 * it, a row wider than either document).
	 */
	private static void planStretch(List<Sequence> newer, List<Sequence> older, boolean blocks, boolean cuts, boolean ends, boolean alone,
			List<Op> ops) {
		if (newer.isEmpty() && older.isEmpty()) return;
		if (holdsRow(newer) || holdsRow(older)) {
			ops.add(stretch(newer, older, "holds a row or cell"));
			return;
		}
		if (!blocks) {
			boolean unpaired = !newer.isEmpty() && !older.isEmpty() && allPairable(newer) && allPairable(older);
			ops.add(stretch(newer, older, unpaired ? "tables only, unpaired" : null));
			return;
		}
		Sequence ns = null, os = null;
		if (!newer.isEmpty() && !older.isEmpty() && isW(newer.get(newer.size() - 1), "sectPr")
				&& isW(older.get(older.size() - 1), "sectPr")) {
			ns = newer.get(newer.size() - 1);
			os = older.get(older.size() - 1);
			newer = newer.subList(0, newer.size() - 1);
			older = older.subList(0, older.size() - 1);
		}
		int i0 = 0, j0 = 0;
		// whether what stands directly before the stretch is unchanged: an item in both documents, written as it is
		// (the plan's last step; none at a container's start)
		boolean after = cuts && !ops.isEmpty() && ops.get(ops.size() - 1).step == Step.SAME;
		final java.util.Set<Sequence> reserved = reservedOf(ops);
		List<int[]> paired = pairs(newer, older, PARAGRAPH_OR_CONTROL, true, cuts, after, reserved);
		java.util.Set<int[]> labelled = new java.util.HashSet<int[]>(); // (arrays: by identity)
		if (cuts) byWhatIsBefore(newer, older, paired, after, labelled);
		java.util.Map<String, Integer> dictionary = new java.util.HashMap<String, Integer>();
		for (int k = 0; k < paired.size(); k++) {
			int[] pair = paired.get(k);
			Sequence n = newer.get(pair[0]), o = older.get(pair[1]);
			int n0 = pair[0], n1 = n0, o0 = pair[1], o1 = o0;
			Division split = null, merge = null;
			boolean paragraphs = isW(n, "p") && isW(o, "p");
			// (Not for a pair which is one only by whole sentences, Bag.sentences: Word keeps the sentences, deletes the
			// rest, and inserts the paragraphs after them whole (as moves), where they are the rest's sentences.  Nor
			// for one of which only the typed label is kept.)
			// (Nor beside a paragraph moved, CR-096 phase 6: it is no part of anything here, and stands whole.)
			int nextN = k + 1 < paired.size() ? paired.get(k + 1)[0] : newer.size(), nextO = k + 1 < paired.size() ? paired.get(k + 1)[1] : older.size();
			if (paragraphs && !n.equals(o) && !labelled.contains(pair) && alike(n, o)
					&& !holdsAny(reserved, newer, i0, nextN) && !holdsAny(reserved, older, j0, nextO)) {
				// the paragraphs with no pair beside this pair, up to the next pair, and the next pair's: are any
				// further parts of it?  (A pair whose paragraph is taken as a part is removed from the list.)
				split = division(newer, older, i0, k, paired, true, dictionary);
				if (split == null) merge = division(older, newer, j0, k, paired, false, dictionary);
				// (Word for Mac's split, which this plan, made the other way round, has as a merge: planned)
				if (merge != null && swappedOf(ops) && ops instanceof Plan && ((Plan) ops).settings != null) {
					merge.cutBeforeLastChange(((Plan) ops).settings.tiesLate);
				}
			}
			if (split != null) {
				n0 = split.first;
				n1 = split.last;
			} else if (merge != null) {
				o0 = merge.first;
				o1 = merge.last;
			}
			planGap(newer.subList(i0, n0), older.subList(j0, o0), false, ops);
			if (split != null) {
				// each newer part against its slice of the older: all but the last with its mark inserted; a paragraph
				// between two parts inserted whole
				for (int i = n0; i <= n1; i++) {
					Sequence slice = split.sliceOf(i);
					if (slice == null) {
						ops.add(new Op(Step.INSERTED, newer.get(i), null));
						continue;
					}
					Op op = new Op(Step.PARAGRAPHS, newer.get(i), slice);
					if (i < n1) op.mark = MARK_INSERTED;
					ops.add(op);
				}
			} else if (merge != null) {
				// each older part against its slice of the newer: all but the last with its mark deleted; a paragraph
				// between two parts deleted whole
				for (int j = o0; j <= o1; j++) {
					Sequence slice = merge.sliceOf(j);
					if (slice == null) {
						ops.add(new Op(Step.DELETED, null, older.get(j)));
						continue;
					}
					Op op = new Op(Step.PARAGRAPHS, slice, older.get(j));
					if (j < o1) op.mark = MARK_DELETED;
					ops.add(op);
				}
			} else if (paragraphs && n.equals(o) && isBlank(n)) {
				Op same = new Op(Step.SAME, n, n); // an empty paragraph in both documents, which was no anchor
				same.apart = true;
				ops.add(same);
			} else {
				Op op = new Op(isW(n, "p") ? Step.PARAGRAPHS : Step.ALONE, n, o);
				op.label = labelled.contains(pair);
				ops.add(op);
			}
			i0 = n1 + 1;
			j0 = o1 + 1;
			// An empty paragraph inserted right after a pair, no older block left before the next pair: the later part
			// of a split at the pair's end, as Word writes it (CR-096 section 3.5, older [empty, P], newer [P edited,
			// empty]): the pair's mark inserted, and the empty paragraph keeping the mark, with the properties the
			// older's had recorded.  (No mirror: a paragraph deleted after a pair is deleted mark and all.)
			Op ended = ops.get(ops.size() - 1);
			int nTo = k + 1 < paired.size() ? paired.get(k + 1)[0] : newer.size();
			int oTo = k + 1 < paired.size() ? paired.get(k + 1)[1] : older.size();
			if (swappedOf(ops)) {
				// Word for Mac (CR-096 phase 7; the plan is made of the two documents the other way round, planned, so
				// "inserted" here is deleted there).  Measured in Mac's redline of round w7's tie7: this form only where
				// the changed range holds nothing but the one pair and empty paragraphs (A1, A6; with a text paragraph
				// inserted before, A7, or a second pair after, A4, Mac writes the pair's mark kept and the empty
				// paragraph deleted, as any other); and of several empty paragraphs the last is the one keeping the mark,
				// those before it deleted whole (A5).
				int blanks = 0;
				while (i0 + blanks < newer.size() && isBlank(newer.get(i0 + blanks))) blanks++;
				if (ended.step == Step.PARAGRAPHS && ended.mark == MARK_KEPT && alone && paired.size() == 1 && blanks > 0
						&& i0 + blanks == newer.size() && !isBlank(ended.n) && !endsSection(ended.n) && j0 == older.size()
						&& allBlank(newer.subList(0, pair[0])) && allBlank(older.subList(0, pair[1]))) {
					ended.mark = MARK_INSERTED;
					for (int b = 0; b < blanks - 1; b++) ops.add(new Op(Step.INSERTED, newer.get(i0 + b), null));
					ops.add(new Op(Step.PARAGRAPHS, newer.get(i0 + blanks - 1), propertiesOnly(ended.o)));
					i0 += blanks;
				}
			} else if (ended.step == Step.PARAGRAPHS && ended.mark == MARK_KEPT && i0 < nTo && isBlank(newer.get(i0))
					&& !isBlank(ended.n) && !endsSection(ended.n) && onlyMarkers(older.subList(j0, oTo))) {
				ended.mark = MARK_INSERTED;
				ops.add(new Op(Step.PARAGRAPHS, newer.get(i0), propertiesOnly(ended.o)));
				i0++;
			}
		}
		planGap(newer.subList(i0, newer.size()), older.subList(j0, older.size()), ends, ops);
		if (ns != null) ops.add(new Op(Step.ALONE, ns, os));
	}

	private static boolean holdsAny(java.util.Set<Sequence> set, List<Sequence> items, int from, int to) {
		if (set.isEmpty()) return false;
		for (int i = from; i < to; i++) {
			if (set.contains(items.get(i))) return true;
		}
		return false;
	}

	private static boolean onlyMarkers(List<Sequence> items) {
		for (Sequence item : items) {
			if (!isMarker(item)) return false;
		}
		return true;
	}

	/**
	 * The division of a pair's paragraph on the other side among the pair's paragraph on this side and others of this
	 * side beside it ({@link Division}); or null.  The others are those with no pair, from an index up to the next
	 * pair; and the next pair's own paragraph (CR-096 phase 4c, section 3.6): where the pairing, which is one with
	 * one, paired a part with a changed neighbour (older X, "A B", Y; newer "A", "B", Z, where Y shares two words of
	 * ten with B: A pairs with "A B", and B with Y), Word still splits, and deletes the neighbour whole.  A pair whose
	 * paragraph is taken as a part is removed from the list, so what it was paired with is written whole.
	 *
	 * @param side the side which has the parts: the newer's for a split, the older's for a merge
	 * @param from the first of the side's items after the pair before
	 * @param k the pair's index in the list of pairs
	 */
	private static Division division(List<Sequence> side, List<Sequence> other, int from, int k, List<int[]> paired,
			boolean split, java.util.Map<String, Integer> dictionary) {
		int s = split ? 0 : 1, seed = paired.get(k)[s];
		Sequence whole = other.get(paired.get(k)[1 - s]);
		while (true) {
			int[] next = k + 1 < paired.size() ? paired.get(k + 1) : null;
			int to = next == null ? side.size() : next[s];
			Sequence partner = next != null && isW(side.get(to), "p") && isW(other.get(next[1 - s]), "p") ? other.get(next[1 - s]) : null;
			if (from == seed && seed + 1 == to && partner == null) return null; // nothing beside the pair
			Division d = Division.of(side, from, to, seed, whole, split, dictionary, partner);
			if (d == null || d.last < to) return d;
			paired.remove(k + 1);
		}
	}

	/**
	 * A part of a split or merge after its first must be found in its slice of the paragraph cut at this share or more
	 * (17/20, {@link #continues}).  PROVISIONAL: Word's value is only known to lie above 0.80 and at or below 0.90.
	 */
	static final int PART_SIMILARITY_NUMERATOR = 17, PART_SIMILARITY_DENOMINATOR = 20;

	/** The most cells (tokens of the paragraph cut, times those of two parts) weighed to place one cut */
	private static final long MOST_CUT_CELLS = 4000000L;

	/**
	 * Whether a paragraph is a later part (any but the first) of the paragraph a cut is made in, given the slice the
	 * cuts leave it: the tokens the two have in common, in order, weighed by their characters (Word's measure,
	 * {@link Bag#anchored}), are at least 17/20 of the longer one's characters, tested in whole numbers.
	 * <p>
	 * The constant is provisional.  Word's own redlines of purpose-built pairs say this much (CR-096 sections 3.4 and
	 * 3.6).  A paragraph of two sentences of ten words split in two, k words of the second half replaced: with k = 1
	 * Word marks a split (the second part measures 0.90 against its slice, 55 characters of 61); with k = 2 to 8 it
	 * doesn't (0.80 and below, 49 of 61): it pairs the older with the first part and inserts the second whole.  Two
	 * paragraphs merged, the second edited, likewise.  The first part is not held to this: with five of its ten words
	 * replaced, the second intact, Word marks a split; it need only be a pair with its own slice (2/15).  So the later
	 * parts decide, whichever part the pairing paired.
	 * <p>
	 * What is counted of the part and of its slice is {@link Division}'s to say (the measure): the two are counted
	 * alike, so that a split and the merge which mirrors it, where the part's text and the slice's change places, are
	 * decided as one.
	 *
	 * @param common the characters of the tokens the part and its slice have in common, in order
	 * @param part the part's characters, as counted
	 * @param slice its slice's characters, as counted
	 */
	static boolean continues(long common, long part, long slice) {
		return part > 0 && PART_SIMILARITY_DENOMINATOR * common >= PART_SIMILARITY_NUMERATOR * Math.max(part, slice);
	}

	/**
	 * A paragraph split into two or more, or paragraphs merged into one, as Word marks them (CR-096 phases 4b and 4c,
	 * sections 3.1, 3.4 and 3.6).  Word marks a split by inserting the first part's mark and deleting the space which
	 * joined the parts, and a merge by deleting the first paragraph's mark and inserting a space; the words edited in
	 * either half are marked as in any pair.  The pairing, which is one with one, pairs the paragraph cut with one of
	 * its parts and leaves the others with no pair, to be inserted or deleted whole (or pairs one with a changed
	 * neighbour, {@link #division}); this finds them, after the pairing.
	 * <p>
	 * The parts are tested in document order, whichever of them the pairing paired (the seed):
	 * <ul>
	 * <li>every part after the first must be found in its slice of the paragraph cut at 17/20 of the longer of the two
	 * ({@link #continues});</li>
	 * <li>the first part need only be a pair with its slice (2/15, {@link Bag#anchored}), where the second part is
	 * the next paragraph; with paragraphs between the two, it is held to 17/20 as well;</li>
	 * <li>the last part's slice runs to the paragraph's end, and a middle part's to the next cut.  So three sentences
	 * become two paragraphs, the third deleted, are not a split (the second part measures 0.5 against the two
	 * sentences left): Word writes the first paired, and the second paragraph as a move, which here is a paragraph
	 * inserted whole;</li>
	 * <li>a later part's slice starts at the first token it keeps: where several cuts are as good, the last of them.
	 * In a split that is the cut made.  In a merge the cut made is the first as good, so that text inserted where the
	 * paragraphs join heads the second paragraph; that text is not counted against the second paragraph, as text
	 * deleted where a split's parts met is not counted against the second part (it is in the first part's slice).
	 * Word marks both: a sentence deleted between a split's halves, and two words inserted where two paragraphs are
	 * merged (which, counted, would put the second at 0.84).</li>
	 * </ul>
	 * <b>The measure</b> of a later part P, stated whole.  The cut before P is placed where P and the part before it
	 * have most in common, in order, with their two slices; where several cuts are as good, the tokens of the paragraph
	 * cut between the first and the last of them are kept by neither part: the text where the parts met, J.  P's slice
	 * S is the paragraph cut from the last of those cuts (the first token P keeps) to the next part's first token kept,
	 * or to the paragraph's end; the part before P has J in its slice, whether split or merged.  With c the characters
	 * P and S have in common, in order; L the characters of P's own tokens before the first it keeps (the longest head
	 * P has as much in common without); and r the lesser of L and J's characters, P is a later part if
	 * <pre>
	 * 20 c &gt;= 17 (max(|P| - L, |S|) + r)    and    15 c &gt;= 2 max(|P|, |S| + |J|)
	 * </pre>
	 * So the part and its slice are each measured from the first token kept.  Of the text before those tokens, on the
	 * two sides, the shorter is a replacement where the parts met, and counts against both; the rest of the longer is
	 * text only deleted or only inserted there, and counts against neither (but the two must still be a pair with all
	 * of it counted, the second test: a paragraph which is nearly all new is no part for ending as the paragraph cut
	 * does).  Text after the last token kept counts on both sides.  The part and the slice are treated alike, so a split
	 * (older "A B", newer A, B') and the merge which mirrors it (older A, B, newer "A B'"), where B and B' change
	 * places as part and slice, get one number: with only the slice measured from the first token kept, as phase 4c
	 * first had it, a split whose second part had its first and last words replaced measured differently from its
	 * mirror.  Unmeasured in Word: text inserted at the head of a split's later part, and text deleted from the head of
	 * a merged paragraph, which this rule doesn't count, as the mirrors of the two cases Word was seen to mark.
	 * <p>
	 * The parts are found one at a time, from the seed: the paragraphs with no pair after the last part, in order, then
	 * those before the first, are tried, and the nearest which passes at 17/20 is a part; only if none before the first
	 * does is the paragraph right before it tried with the first part's allowance ({@link #extend}).  The cut
	 * paragraph's slice (at first, all of it) is cut where the tokens the two parts have in common with their two
	 * slices, in order, weigh most.  While a part is the last, only its own characters are counted (its slice may yet
	 * hold a later part's text); once no more are found, the last part is tested against its slice to the paragraph's
	 * end, and one which fails is no part, nor is the one before it if it then fails.  A pair is split or merged, not
	 * both.
	 * <p>
	 * Parts needn't be adjacent: paragraphs with no pair standing between two parts are written whole between them
	 * (older "A B", newer "A", X, "B": Word inserts A's mark, inserts X whole, and B keeps the mark).  That is all
	 * Word was seen to do, with both parts exact; so a first part reached across other paragraphs gets no allowance,
	 * or a new paragraph some way before a pair, sharing a little with the start of the paragraph cut, would be taken
	 * as its first part.  And X itself, right before B, is tried with the allowance only once A has failed: X sharing
	 * three short words with A's text would pass, and A be inserted whole.
	 * <p>
	 * The cut, in a split, is right before the first older token kept in the second part: so text deleted where the
	 * parts met, and the space which joined them, end the first paragraph, before its inserted mark, where Word puts
	 * the deleted space (and as it orders a replacement: what is deleted, then what is inserted, marks included,
	 * section 3.4).  In a merge it is right after the last newer token kept from the first paragraph: text inserted
	 * where they meet, and the space, start the second paragraph, after the deleted mark, where Word puts the inserted
	 * space.  Where another cut weighs as much and falls between two runs, it is taken; else the run cut is closed and
	 * opened again with its properties (accepting or rejecting then gives the text in two runs where there was one,
	 * which Word doesn't count as a change).
	 * <p>
	 * Each part is then a paragraph pair ({@link #diffParagraph}) of the part and its slice.  A split: every newer
	 * part but the last has its mark inserted and its own properties; the last keeps the mark, its properties diffed
	 * against the older paragraph's, which are recorded.  A merge: every older part but the last has its mark deleted
	 * and its own properties; the last keeps the mark, with the newer paragraph's properties, recording its own.  So
	 * accepting gives the newer document's paragraphs and rejecting the older's, each with its properties, as Word's
	 * redlines do (section 3.6).
	 * <p>
	 * Not a split or merge, so left as the pair and a paragraph inserted or deleted whole: a cut which would fall
	 * inside a text token (a;b), inside a field, or inside anything but a run and its text (a hyperlink, an inline
	 * control); a paragraph whose mark would be marked which ends a section (w:sectPr in its properties); a part with
	 * something other than paragraphs between it and the next (a range marker, a table); an empty paragraph.  Out of
	 * scope: a paragraph split into parts none of which is alike enough to pair with it (each under 2/15 of it), which
	 * has no seed.
	 */
	private static final class Division {
		/** The first and last parts' indexes in their side's list */
		int first, last;

		private final List<Sequence> side;
		private final int from, to, seed;
		private final Sequence whole;
		private final boolean split;
		private final java.util.Map<String, Integer> dictionary;
		private final Sequence partner; // what the side's paragraph at 'to' is paired with, if it may be taken as a part
		private final Bag w;
		private final long[] before; // the characters of w's tokens before each
		private final List<Bag> parts = new ArrayList<Bag>();
		private final List<Integer> at = new ArrayList<Integer>(); // each part's index in its side's list
		private final List<Integer> bounds = new ArrayList<Integer>(); // each part's slice: w's tokens bounds[k] to bounds[k + 1]
		private final List<Integer> heads = new ArrayList<Integer>(); // where each part's slice is measured from
		private final List<Long> shares = new ArrayList<Long>(); // what each part has in common with its slice
		private final List<Long> joins = new ArrayList<Long>(); // the characters of whole's tokens before each part's head which no part keeps
		private final List<Long> own = new ArrayList<Long>(); // each part's characters from the first token it keeps
		private final List<Long> swapped = new ArrayList<Long>(); // of the text before that token, what replaces text where the parts met
		private final List<Integer> cuts = new ArrayList<Integer>(); // where each bound between two parts is, in whole's tokens
		private final List<Sequence> slices = new ArrayList<Sequence>(); // paragraphs with whole's start tag, attributes and properties
		private int[] xml; // for each token of w, the index in whole of the text token it is of
		private boolean[] head, tail; // whether it is the first, the last, of that text token

		private Division(List<Sequence> side, int from, int to, int seed, Sequence whole, boolean split,
				java.util.Map<String, Integer> dictionary, Sequence partner) {
			this.side = side;
			this.from = from;
			this.to = to;
			this.seed = seed;
			this.whole = whole;
			this.split = split;
			this.dictionary = dictionary;
			this.partner = partner;
			w = new Bag("p", whole, dictionary);
			before = new long[w.sequence.length + 1];
			for (int k = 0; k < w.sequence.length; k++) before[k + 1] = before[k] + w.lengths[k];
			parts.add(new Bag("p", side.get(seed), dictionary));
			at.add(seed);
			bounds.add(0);
			bounds.add(w.sequence.length);
			heads.add(0);
			shares.add(0L);
			joins.add(0L);
			own.add((long) parts.get(0).characters);
			swapped.add(0L);
			first = last = seed;
		}

		/**
		 * The division of this paragraph among the seed (the paragraph it is paired with, at this index in its side's
		 * list) and the paragraphs beside it, from one index to another (exclusive), which have no pair, and the one
		 * at that index if it has a partner; or null if none of them is a part of it.
		 *
		 * @param split whether the side is the newer's (whole, the older's paragraph, is split); else it is merged
		 * @param partner what the side's paragraph at 'to' is paired with, where it is a paragraph which may be taken
		 *        from its pair as a part; else null
		 */
		static Division of(List<Sequence> side, int from, int to, int seed, Sequence whole, boolean split,
				java.util.Map<String, Integer> dictionary, Sequence partner) {
			Division d = new Division(side, from, to, seed, whole, split, dictionary, partner);
			if (d.w.characters == 0 || d.parts.get(0).characters == 0 || contentStart(whole) < 0) return null;
			boolean after = false, before = false;
			while (d.extend(true)) after = true;
			while (d.extend(false)) before = true;
			if (before && !after) {
				while (d.extend(true)) after = true; // the seed's slice is now a smaller one
			}
			// the last part, against its slice to the paragraph's end
			while (d.parts.size() > 1) {
				int k = d.parts.size() - 1, n = d.w.sequence.length;
				if (d.later(d.parts.get(k), d.shares.get(k), d.heads.get(k), n, n, d.joins.get(k), null)) break;
				if (d.at.get(k) == seed) return null;
				d.parts.remove(k);
				d.at.remove(k);
				d.heads.remove(k);
				d.shares.remove(k);
				d.joins.remove(k);
				d.own.remove(k);
				d.swapped.remove(k);
				d.bounds.remove(k);
				d.cuts.remove(k - 1);
				d.last = d.at.get(k - 1);
				int a = d.heads.get(k - 1); // the part before is now the last: its slice runs to the paragraph's end
				d.shares.set(k - 1, d.w.inOrder(a, n, d.parts.get(k - 1), false)[n - a]);
			}
			if (d.parts.size() < 2) return null;
			int start = contentStart(whole), x0 = start;
			for (int k = 0; k < d.parts.size(); k++) {
				int x1 = k < d.cuts.size() ? d.cuts.get(k) : whole.size() - 1;
				if (!split && k < d.cuts.size()) x1 = pastOwnSpace(whole, x1, side.get(d.at.get(k)));
				d.slices.add(slice(whole, start, x0, x1));
				x0 = x1;
			}
			return d;
		}

		/**
		 * Word for Mac's split whose first part ends in a change (CR-096 phase 7; its redline of round w8's split8:
		 * F5, X1, X2).  The plan is made of the two documents the other way round ({@link #planned}), so the split is
		 * a merge here, the paragraph cut the older document's, and each part a paragraph of the newer.
		 * <p>
		 * A merge's cut is right after the last token of the paragraph cut which the part before it keeps.  Where that
		 * part's last word is replaced ("taduni leneda. sagizu" split into "taduni gedebi." and "sagizu"), that token is
		 * the full stop the two share, and the split was written "taduni [gedebi][leneda].", the new mark, then the
		 * deleted space.  Mac writes what a change between two kept words always is, one insertion and one deletion,
		 * the insertion first with the new mark in it, nothing the two share between them kept: "taduni [gedebi.]",
		 * the new mark, "[leneda. ]sagizu".  So here the cut is moved back to where the part's last change starts:
		 * right after the last word the part keeps, and the delimiters after that word which the two have alike.  All
		 * that follows it in the paragraph cut is then the next slice's, deleted at the head of the second part.  Only
		 * where a word of either follows that last kept word; else the cut stays (F3, J1 to J3, X3: nothing changes
		 * at the first part's end but the join).
		 * <p>
		 * Windows' merge of the same shape (a first paragraph's last word replaced, the two then merged) is unmeasured;
		 * {@link Division}'s own cut stands for it.
		 */
		void cutBeforeLastChange(boolean tiesLate) {
			if (split) return;
			int start = contentStart(whole), x0 = start;
			List<Sequence> out = new ArrayList<Sequence>();
			for (int k = 0; k < parts.size(); k++) {
				int x1 = k < cuts.size() ? cuts.get(k) : whole.size() - 1;
				if (k < cuts.size()) {
					x1 = pastOwnSpace(whole, x1, side.get(at.get(k)));
					x1 = lastChange(whole, start, x0, x1, side.get(at.get(k)), tiesLate);
				}
				out.add(slice(whole, start, x0, x1));
				x0 = x1;
			}
			slices.clear();
			slices.addAll(out);
		}

		/**
		 * Where a part's last change starts in its slice of the paragraph cut (its tokens from x0 to x1), if a word
		 * of either follows the last word the two have in common; else x1 ({@link #cutBeforeLastChange}).
		 */
		private static int lastChange(Sequence whole, int start, int x0, int x1, Sequence part, boolean tiesLate) {
			List<XMLToken> tokens = whole.tokens();
			if (x1 <= x0) return x1;
			RunBoundaries.Aligned aligned;
			try {
				aligned = RunBoundaries.aligned(slice(whole, start, x0, x1), part, false, tiesLate);
			} catch (RuntimeException e) {
				return x1;
			}
			if (aligned.newerMatch == null) return x1;
			List<XMLToken> mine = aligned.newer.tokens(), theirs = aligned.older.tokens();
			int ordinal = -1, matched = -1, partner = -1; // the last matched word: which text token of the slice, and its token
			boolean after = false;
			for (int i = 0, texts = 0; i < mine.size(); i++) {
				if (mine.get(i).getType() != XMLTokenType.TEXT) continue;
				if (aligned.newerMatch[i] >= 0) {
					ordinal = texts;
					matched = i;
					partner = aligned.newerMatch[i];
					after = false;
				} else if (WordTokens.isWord(mine.get(i))) {
					after = true;
				}
				texts++;
			}
			if (matched < 0) return x1;
			for (int j = partner + 1; j < theirs.size() && !after; j++) after = WordTokens.isWord(theirs.get(j));
			if (!after) return x1;
			// that word in the paragraph cut
			int x = -1;
			for (int i = x0, texts = 0; i < x1; i++) {
				if (tokens.get(i).getType() != XMLTokenType.TEXT) continue;
				if (texts++ == ordinal) {
					x = i;
					break;
				}
			}
			if (x < 0 || !tokens.get(x).equals(mine.get(matched))) return x1;
			x++;
			// and the delimiters after it which the part has too
			for (int j = partner + 1; x < x1 && j < theirs.size() && tokens.get(x).getType() == XMLTokenType.TEXT
					&& !WordTokens.isWord(tokens.get(x)) && tokens.get(x).equals(theirs.get(j)); j++) x++;
			if (x <= x0 || x >= x1) return x1;
			List<Integer> open = open(tokens, start, x);
			if (open == null) return x1;
			// nothing of the run after the cut: cut after the run
			while (!open.isEmpty() && x < x1 && tokens.get(x).getType() == XMLTokenType.END_ELEMENT) {
				x++;
				open.remove(open.size() - 1);
			}
			return x >= x1 ? x1 : x;
		}

		/** The slice of the paragraph cut which the paragraph at this index of the side is a part of; null if it is no part */
		Sequence sliceOf(int index) {
			int k = at.indexOf(index);
			return k < 0 ? null : slices.get(k);
		}

		/** The characters of w's tokens from one to another (exclusive) */
		private long characters(int a, int b) {
			return b > a ? before[b] - before[a] : 0;
		}

		/**
		 * Whether a paragraph is a later part (any but the first), by the measure (see the class).
		 *
		 * @param common what the part has in common, in order, with whole's tokens from head to end
		 * @param head the first of whole's tokens the part keeps
		 * @param end where the tokens it was matched with end
		 * @param sliceEnd where its slice ends: the next part's head, or the paragraph's end; or -1 while the part is
		 *        the last found and a later one may yet take text from its slice: then only its own characters are
		 *        counted
		 * @param join the characters of whole's tokens before head which no part keeps
		 * @param is if not null, set to the part's characters from the first token it keeps, and those of the text
		 *        before it which replaces text where the parts met
		 */
		private boolean later(Bag part, long common, int head, int end, int sliceEnd, long join, long[] is) {
			long slice = sliceEnd < 0 ? 0 : characters(head, sliceEnd);
			// alike at all, counting everything: the part whole, and the text where the parts met
			if (15 * common < 2 * Math.max(part.characters, sliceEnd < 0 ? 0 : slice + join)) return false;
			// the part's own text before the first token it keeps: the longest head it has all in common without
			int n = part.sequence.length, k = 0;
			long[] tails = part.inOrder(0, n, w, head, end, true);
			while (k < n && tails[k] < common) k++;
			long lead = 0;
			for (int i = 0; i < n - k; i++) lead += part.lengths[i];
			long replaces = Math.min(lead, join);
			if (is != null) {
				is[0] = part.characters - lead;
				is[1] = replaces;
			}
			return continues(common, part.characters - lead + replaces, sliceEnd < 0 ? 0 : slice + replaces);
		}

		/**
		 * Finds a further part: the nearest paragraph after the last part, or before the first, which is one at 17/20;
		 * failing that, the paragraph right before the first part, if it is a pair with its slice (2/15, the first
		 * part's allowance).  So a new paragraph standing between the parts, sharing a few words with the first part's
		 * text, is not taken for the first part ahead of the paragraph before it which is that text.  (After the last
		 * part there is no allowance: every candidate is held to 17/20, and the nearest is taken, as the parts of a
		 * split in three, the second edited, must be.)  Those passed over stand between two parts, and are written
		 * whole.
		 */
		private boolean extend(boolean after) {
			if (after && endsSection(side.get(last))) return false; // its mark would be the one marked
			for (int i = after ? last + 1 : first - 1; after ? i < to || (i == to && partner != null) : i >= from; i += after ? 1 : -1) {
				Sequence item = side.get(i);
				if (!isW(item, "p")) break; // only paragraphs stand between two parts
				if (!after && endsSection(item)) continue;
				Bag u = new Bag("p", item, dictionary);
				if (u.characters > 0 && add(u, i, after, false)) return true;
			}
			if (after || first - 1 < from) return false;
			Sequence item = side.get(first - 1);
			if (!isW(item, "p") || endsSection(item)) return false;
			Bag u = new Bag("p", item, dictionary);
			return u.characters > 0 && add(u, first - 1, false, true);
		}

		/**
		 * Tries this paragraph, at this index, as the part after the last, or before the first.
		 *
		 * @param allowance before the first, and right before it: whether it need only be a pair with its slice
		 */
		private boolean add(Bag u, int index, boolean after, boolean allowance) {
			// (the bag of tokens in common is never less than those in order; a later part's own characters may not
			// all be counted, so it is only tested as a pair)
			long bag = w.bagInCommon(u);
			boolean adjacent = index == (after ? last + 1 : first - 1);
			if (after || allowance ? 15 * bag < 2L * u.characters : !continues(bag, u.characters, 0)) return false;
			int size = parts.size(), endAt = after ? size - 1 : 0;
			Bag end = parts.get(endAt);
			int a = bounds.get(endAt), b = bounds.get(endAt + 1), length = b - a;
			Bag one = after ? end : u, two = after ? u : end;
			if (length < 2 || (long) length * (one.sequence.length + two.sequence.length) > MOST_CUT_CELLS) return false;
			// cut at a + k: f[k], what the first of the two shares with the slice before it; t[k], the second with the rest
			long[] f = w.inOrder(a, b, one, false), t = w.inOrder(a, b, two, true);
			long best = -1;
			int kFirst = -1, kLast = -1;
			for (int k = 1; k < length; k++) {
				long shared = f[k] + t[length - k];
				if (shared > best) {
					best = shared;
					kFirst = k;
				}
				if (shared == best) kLast = k;
			}
			// of equals: a split's last (what is deleted where the parts met ends the first), a merge's first
			int cut = split ? kLast : kFirst;
			// the second of the two, from the first token it keeps (the last cut as good, split or merge); while it is
			// the last part, its own characters only
			long twoShares = t[length - kLast], join = characters(a + kFirst, a + kLast);
			boolean twoIsLast = after || size == 1;
			long[] twoIs = new long[2];
			if (!later(two, twoShares, a + kLast, b, twoIsLast ? -1 : heads.get(1), join, twoIs)) return false;
			if (index == to) {
				// paired with a neighbour: a part only if more of it is in its slice than in what it is paired with
				double paired = u.anchored(new Bag("p", partner, dictionary));
				if (paired * u.characters >= twoShares) return false;
			}
			// the first of the two, at each cut as good, against its slice up to the second's first token kept (split
			// or merge): the first part of all need only be a pair with its slice, if the two are adjacent
			boolean oneIsFirst = !after || endAt == 0, lenient = oneIsFirst && (after ? adjacent : allowance);
			long oneSlice = characters(after ? heads.get(endAt) : a, a + kLast);
			long oneSwapped = oneIsFirst ? 0 : swapped.get(endAt), oneOwn = oneIsFirst ? one.characters : own.get(endAt) + oneSwapped;
			boolean[] passes = new boolean[length];
			for (int k = kFirst; k <= kLast; k++) {
				if (f[k] + t[length - k] != best) continue;
				passes[k] = lenient ? 15 * f[k] >= 2 * Math.max(oneOwn, oneSlice) : continues(f[k], oneOwn, oneSlice + oneSwapped);
			}
			if (!passes[cut]) return false;
			if (xml == null && !map()) return false;
			// that cut if it falls between two runs; else the nearest as good which does; else that cut, or the
			// nearest which can be made at all
			int[] chosen = null;
			int chosenAt = -1;
			for (int distance = 0; distance < length; distance++) {
				for (int sign = -1; sign <= 1; sign += 2) {
					int k = cut + sign * distance;
					if (k < 1 || k >= length || !passes[k] || (distance == 0 && sign > 0)) continue;
					int[] place = place(a + k);
					if (place == null) continue;
					if (place[1] == 1) {
						chosen = place;
						chosenAt = k;
						distance = length; // found
						break;
					}
					if (chosen == null) {
						chosen = place;
						chosenAt = k;
					}
				}
			}
			if (chosen == null) return false;
			if (after) {
				parts.add(u);
				at.add(index);
				bounds.add(size, a + chosenAt);
				heads.add(a + kLast);
				shares.set(endAt, f[chosenAt]);
				shares.add(twoShares);
				joins.add(join);
				own.add(twoIs[0]);
				swapped.add(twoIs[1]);
				cuts.add(chosen[0]);
				last = index;
			} else {
				parts.add(0, u);
				at.add(0, index);
				bounds.add(1, a + chosenAt);
				heads.add(1, a + kLast);
				shares.set(0, twoShares);
				shares.add(0, f[chosenAt]);
				joins.set(0, join);
				joins.add(0, 0L);
				own.set(0, twoIs[0]);
				own.add(0, (long) u.characters);
				swapped.set(0, twoIs[1]);
				swapped.add(0, 0L);
				cuts.add(0, chosen[0]);
				first = index;
			}
			return true;
		}

		/** Maps w's tokens to whole's text tokens, as {@link Bag} made them; false if they can't be */
		private boolean map() {
			int n = w.sequence.length, k = 0;
			xml = new int[n];
			head = new boolean[n];
			tail = new boolean[n];
			List<XMLToken> tokens = whole.tokens();
			List<String> keys = new ArrayList<String>();
			for (int i = 0; i < tokens.size(); i++) {
				XMLToken token = tokens.get(i);
				if (token.getType() != XMLTokenType.TEXT || token.isWhitespace()) continue;
				keys.clear();
				Bag.addTokens(token.getValue(), keys);
				if (k + keys.size() > n) return false;
				for (int j = 0; j < keys.size(); j++, k++) {
					xml[k] = i;
					head[k] = j == 0;
					tail[k] = j == keys.size() - 1;
				}
			}
			return k == n;
		}

		/** Whether a token is text which isn't white space */
		private static boolean text(XMLToken token) {
			return token.getType() == XMLTokenType.TEXT && !token.isWhitespace();
		}

		/**
		 * In a merge, the cut after an older part, moved past the white space which that part itself ends with: the
		 * older "(x) " (a label and its space) merged with the paragraph after it keeps its space, which is no
		 * joining space inserted.  Until CR-096 5b the cut was always before the space, so that space was deleted
		 * from the label and inserted again at the head of the text which followed.
		 */
		private static int pastOwnSpace(Sequence whole, int x, Sequence part) {
			List<XMLToken> tokens = whole.tokens(), own = part.tokens();
			int e = own.size() - 1;
			while (e >= 0 && own.get(e).getType() == XMLTokenType.END_ELEMENT) e--;
			int spaces = 0;
			while (e - spaces >= 0 && own.get(e - spaces).getType() == XMLTokenType.TEXT && own.get(e - spaces).isWhitespace()) spaces++;
			if (spaces == 0) return x;
			for (int k = 0; k < spaces; k++) {
				if (x + k >= tokens.size() || tokens.get(x + k).getType() != XMLTokenType.TEXT || !tokens.get(x + k).equals(own.get(e - spaces + 1 + k))) return x;
			}
			int y = x + spaces;
			if (y < tokens.size() && tokens.get(y).getType() == XMLTokenType.TEXT) return y; // more text in the run: cut there
			// the run ends with that space: the cut is after the run
			int closed = 0;
			while (y < tokens.size() && tokens.get(y).getType() == XMLTokenType.END_ELEMENT && closed < 2) {
				y++;
				closed++;
			}
			return closed == 2 ? y : x;
		}

		/**
		 * Where in whole's tokens a cut before w's token c is made, and whether it falls between two runs (1, else 0);
		 * or null if it can't be made there.
		 */
		private int[] place(int c) {
			List<XMLToken> tokens = whole.tokens();
			int x;
			if (split) {
				if (!head[c]) return null;
				x = xml[c]; // white space before it is the first part's: the space which joined the two, deleted
				if (text(tokens.get(x - 1))) return null;
			} else {
				if (!tail[c - 1]) return null;
				x = xml[c - 1] + 1; // white space after it is the second part's: the space which joins them, inserted
				if (text(tokens.get(x))) return null;
			}
			// (A cut is made only at white space or between two elements, never between two tokens of one stretch of
			// text with no space between them: "(e) Text .." is not the end of a paragraph "(" and a paragraph
			// "e) Text ..".  Since CR-096 phase 5 punctuation is a token of its own, and without this a label paragraph
			// "(x) " beside a paragraph starting "(e) " was read as merged into it, the label made of the one's "(" and
			// the other's "e)".  Word deletes the label paragraph whole.)
			List<Integer> open = open(tokens, contentStart(whole), x);
			if (open == null) return null;
			if (split) {
				// nothing of the run before the cut: cut before the run
				while (!open.isEmpty() && x == inside(tokens, open.get(open.size() - 1))) x = open.remove(open.size() - 1);
			} else {
				// nothing of the run after the cut: cut after the run
				while (!open.isEmpty() && tokens.get(x).getType() == XMLTokenType.END_ELEMENT) {
					x++;
					open.remove(open.size() - 1);
				}
			}
			return new int[] { x, open.isEmpty() ? 1 : 0 };
		}
	}

	/** The index of a paragraph's first token after its start tag, attributes and properties; -1 if it has none (it is not an element with an end tag) */
	private static int contentStart(Sequence p) {
		List<XMLToken> tokens = p.tokens();
		int a = attributesEnd(p);
		if (a >= tokens.size() || tokens.get(tokens.size() - 1).getType() != XMLTokenType.END_ELEMENT) return -1;
		XMLToken token = tokens.get(a);
		if (token.getType() == XMLTokenType.START_ELEMENT && W_NS.equals(token.getNamespaceURI()) && "pPr".equals(localName(token))) {
			return endOf(tokens, a) + 1;
		}
		return a;
	}

	/** Whether a paragraph's properties hold a w:sectPr: its mark ends a section */
	private static boolean endsSection(Sequence p) {
		List<XMLToken> tokens = p.tokens();
		for (int i = attributesEnd(p), end = contentStart(p); i < end; i++) {
			XMLToken token = tokens.get(i);
			if (token.getType() == XMLTokenType.START_ELEMENT && W_NS.equals(token.getNamespaceURI()) && "sectPr".equals(localName(token))) return true;
		}
		return false;
	}

	/**
	 * The start tags (their indexes) of the elements of a paragraph's content open at an index, outermost first; or
	 * null where a paragraph can't be cut: an element other than a run (w:r) or its text (w:t) is open there, or a
	 * field begun before it has not ended.
	 */
	private static List<Integer> open(List<XMLToken> tokens, int start, int at) {
		List<Integer> open = new ArrayList<Integer>();
		int fields = 0;
		for (int i = start; i < at; i++) {
			XMLToken token = tokens.get(i);
			if (token.getType() == XMLTokenType.START_ELEMENT) {
				open.add(i);
				if (W_NS.equals(token.getNamespaceURI()) && "fldChar".equals(localName(token))) {
					String type = attributeOf(tokens, i, "fldCharType");
					if ("begin".equals(type)) fields++;
					else if ("end".equals(type)) fields--;
				}
			} else if (token.getType() == XMLTokenType.END_ELEMENT) {
				if (open.isEmpty()) return null;
				open.remove(open.size() - 1);
			}
		}
		if (fields != 0) return null;
		for (int k = 0; k < open.size(); k++) {
			XMLToken token = tokens.get(open.get(k));
			String name = localName(token);
			if (!W_NS.equals(token.getNamespaceURI()) || !(k == 0 ? "r".equals(name) : k == 1 && "t".equals(name))) return null;
		}
		return open;
	}

	/** The index after an element's start tag, its attributes and, for a run, its properties: what it is opened again with */
	private static int inside(List<XMLToken> tokens, int start) {
		int i = start + 1;
		while (i < tokens.size() && tokens.get(i).getType() == XMLTokenType.ATTRIBUTE) i++;
		XMLToken token = tokens.get(i);
		if ("r".equals(localName(tokens.get(start))) && token.getType() == XMLTokenType.START_ELEMENT
				&& W_NS.equals(token.getNamespaceURI()) && "rPr".equals(localName(token))) {
			return endOf(tokens, i) + 1;
		}
		return i;
	}

	/**
	 * A paragraph holding one slice of another's content, from one index to another: its start tag, attributes and
	 * properties (up to start); a run (and its text) open where the slice starts, opened again, with its properties;
	 * the content; one open where it ends, closed; its end tag.
	 */
	private static Sequence slice(Sequence p, int start, int from, int to) {
		List<XMLToken> tokens = p.tokens();
		int end = tokens.size() - 1;
		List<XMLToken> out = new ArrayList<XMLToken>(tokens.subList(0, start));
		if (from > start) {
			for (int s : open(tokens, start, from)) out.addAll(tokens.subList(s, inside(tokens, s)));
		}
		out.addAll(tokens.subList(from, to));
		if (to < end) {
			int closing = open(tokens, start, to).size(), depth = 0;
			for (int i = to; closing > 0 && i < end; i++) {
				XMLTokenType type = tokens.get(i).getType();
				if (type == XMLTokenType.START_ELEMENT) {
					depth++;
				} else if (type == XMLTokenType.END_ELEMENT) {
					if (depth == 0) {
						out.add(tokens.get(i));
						closing--;
					} else {
						depth--;
					}
				}
			}
		}
		out.add(tokens.get(end));
		return new Sequence(out, p.getNamespaces());
	}

	/**
	 * Blocks with no pair between them: the older's deleted whole, then the newer's inserted whole.  A range marker (a
	 * bookmark's start or end, a comment's, a permission's) is the newer's, written once, as it is: the redline is the
	 * newer document's markup, and a marker in both documents, deleted and inserted, must not stand twice.  The
	 * older's own are deleted (the redline drops a deleted marker).  A gap holding anything but paragraphs, tables,
	 * controls, block-level mc:AlternateContent, a w:sectPr and markers is diffed as a stretch was before.
	 */
	private static void planGap(List<Sequence> newer, List<Sequence> older, boolean ends, List<Op> ops) {
		if (newer.isEmpty() && older.isEmpty()) return;
		boolean other = false, tables = true, held = false, alternate = false; // held: a table or control; alternate: a block-level mc:AlternateContent
		for (int side = 0; side < 2; side++) {
			for (Sequence item : side == 0 ? newer : older) {
				if (isMarker(item)) continue;
				// (a block-level mc:AlternateContent is written whole as a table or control is, since CR-096 phase 5:
				// diffed as a stretch, the older's paragraphs were matched with paragraphs inside its branches)
				if (!isW(item, WRITTEN_WHOLE) && !isMc(item, "AlternateContent")) other = true;
				if (!isW(item, "tbl")) tables = false;
				if (isW(item, "tbl") || isW(item, "sdt")) held = true;
				if (isMc(item, "AlternateContent")) alternate = true;
			}
		}
		if (other) {
			ops.add(stretch(newer, older, null));
			return;
		}
		if ((held || alternate) && !newer.isEmpty() && !older.isEmpty()) {
			logWhole(false, tables ? "tables only, unpaired" : !alternate ? "an unpaired table or control"
					: held ? "an unpaired table or control, and block-level mc:AlternateContent" : "block-level mc:AlternateContent, unpaired", newer, older);
		}
		// A paragraph emptied: Word keeps its mark and deletes its text (CR-096 section 3.4).  (One filled is deleted,
		// and the new one inserted, as any two unalike.)
		int last = older.size() - 1, first = 0;
		while (last >= 0 && isMarker(older.get(last))) last--;
		while (first < newer.size() && isMarker(newer.get(first))) first++;
		final boolean swapped = swappedOf(ops);
		if (swapped && !ends) {
			// Word for Mac (CR-096 phase 7; this plan is of the two documents the other way round, planned, so a
			// paragraph emptied here is an empty paragraph given text there).  Mac keeps the empty paragraph's mark
			// only where nothing changed follows in the range: with an edited paragraph after it, it inserts the
			// text as a new paragraph and deletes the empty one (round w7's fill7 B2 and B4, against B1, B3 and B13;
			// w10's c14 and c15).
			whole(newer, older, ops);
			return;
		}
		if (swapped && lastKept(newer, older, ops)) return;
		if (last >= 0 && first < newer.size() && isW(older.get(last), "p") && isW(newer.get(first), "p")
				&& isEmpty(newer.get(first)) && !isEmpty(older.get(last)) && !reservedOf(ops).contains(older.get(last))) {
			whole(newer.subList(0, first), older.subList(0, last), ops);
			Op emptied = new Op(Step.PARAGRAPHS, newer.get(first), older.get(last));
			emptied.parts = true;
			ops.add(emptied);
			whole(newer.subList(first + 1, newer.size()), older.subList(last + 1, older.size()), ops);
			return;
		}
		whole(newer, older, ops);
	}

	/**
	 * Word for Mac's empty paragraph given text, where other paragraphs are replaced with it (CR-096 phase 7, sections
	 * 3.7 and 3.18).  The plan is of the two documents the other way round ({@link #planned}), so here it is the
	 * newer's stretch which ends in an empty paragraph and the older's in one with text.  In Mac's own terms: unpaired
	 * paragraphs ending a changed range, the older's last an empty one, the newer's last with text.  Mac keeps that
	 * empty paragraph's mark as the range's last, as both Words keep a container's ({@link #lastMark}), and writes what
	 * is inserted before what is deleted: the newer's paragraphs up to its last inserted whole; the newer's last
	 * content inserted at the head of the older's first paragraph, whose content and mark are deleted; the older's
	 * others deleted whole; and the empty paragraph kept, with the newer's last's properties, recording its own.
	 * Round w7: fill7 B8 (two empty paragraphs both given text), ext7 C7 and C8 and w9's p10 (a paragraph replaced,
	 * then the empty one given text).  One empty paragraph against the text is {@link #planGap}'s own step (B1, B6,
	 * B7).  Only gaps of paragraphs alone, none of them moved, no marker among them: nothing else was measured.
	 *
	 * @return whether the steps were added
	 */
	private static boolean lastKept(List<Sequence> newer, List<Sequence> older, List<Op> ops) {
		if (newer.size() < 2 || older.isEmpty()) return false;
		java.util.Set<Sequence> reserved = reservedOf(ops);
		for (int side = 0; side < 2; side++) {
			for (Sequence item : side == 0 ? newer : older) {
				if (!isW(item, "p") || alternatives(item) || reserved.contains(item)) return false;
			}
		}
		Sequence olderLast = older.get(older.size() - 1);
		if (!isEmpty(newer.get(newer.size() - 1)) || isEmpty(olderLast)) return false;
		for (Sequence item : older.subList(0, older.size() - 1)) ops.add(new Op(Step.DELETED, null, item));
		Op head = new Op(Step.PARAGRAPHS, newer.get(0), olderLast);
		head.mark = MARK_INSERTED;
		head.parts = true;
		ops.add(head);
		for (Sequence item : newer.subList(1, newer.size() - 1)) ops.add(new Op(Step.INSERTED, item, null));
		ops.add(new Op(Step.PARAGRAPHS, newer.get(newer.size() - 1), propertiesOnly(olderLast)));
		return true;
	}

	private static Op stretch(List<Sequence> newer, List<Sequence> older, String whole) {
		Op op = new Op(Step.STRETCH, null, null);
		op.ns = newer;
		op.os = older;
		op.whole = whole;
		return op;
	}

	/** Range markup standing among blocks: a bookmark's, a comment's, a permission's, a move's start or end, w:proofErr */
	private static boolean isMarker(Sequence item) {
		if (item.size() == 0) return false;
		XMLToken first = item.getToken(0);
		if (first.getType() != XMLTokenType.START_ELEMENT || !W_NS.equals(first.getNamespaceURI())) return false;
		String name = localName(first);
		return name.endsWith("RangeStart") || name.endsWith("RangeEnd") || "bookmarkStart".equals(name)
				|| "bookmarkEnd".equals(name) || "permStart".equals(name) || "permEnd".equals(name)
				|| "proofErr".equals(name);
	}

	/** Whether a step is beside the point of which paragraph ends a container: a marker, or the body's w:sectPr */
	private static boolean aside(Op op) {
		if (op.step == Step.STRETCH || op.step == Step.ELEMENTS || op.step == Step.PARAGRAPHS) return false;
		Sequence item = op.n != null ? op.n : op.o;
		return isMarker(item) || isW(item, "sectPr");
	}

	/**
	 * A container's last paragraph mark (CR-096 phase 4).  The mark which ends a body (before its w:sectPr) or a cell
	 * can be neither deleted nor inserted: with no paragraph after it to join, accepting a deleted one, or rejecting an
	 * inserted one, leaves an empty paragraph the document never had.  So where the plan ends with blocks deleted or
	 * inserted whole (its tail), the last paragraph written stands for the last paragraph of both documents, its mark
	 * kept, its properties the newer's and recording the older's:
	 * <ul>
	 * <li>paragraphs both deleted and inserted, the newer's tail one block (or not starting with a paragraph): the
	 * last of each are one paragraph, whatever they share, as Word writes a cell's only paragraph and its replacement:
	 * the older's content deleted, then the newer's inserted (diffed, if they are alike enough to be a pair);</li>
	 * <li>paragraphs both deleted and inserted, the newer's tail several blocks, its first a paragraph: the older's
	 * last paragraph's content is deleted at the head of the newer's first paragraph, whose mark is inserted, and the
	 * newer's last paragraph, its content inserted, keeps the last mark and records the older last's properties.  As
	 * Word writes them (CR-096 section 3.4): it deletes the older's content up to its last mark, then inserts the
	 * newer's, and the last mark stays;</li>
	 * <li>paragraphs only inserted, after a paragraph X in both documents (the same, or paired): X's mark is the
	 * inserted one (its content as it was, or as diffed), and the last new paragraph, its text inserted, keeps the mark
	 * X had, as Word marks paragraphs typed at the end of a document;</li>
	 * <li>paragraphs only deleted, after X: X's mark is the deleted one, and the last deleted paragraph, its text
	 * deleted, keeps its mark, with the properties the newer's X has.</li>
	 * </ul>
	 * Accepting or rejecting a mark joins its paragraph to the next, which keeps its own properties (docx4j-core, as
	 * Word): so each gives its document's paragraphs, their number, text and properties.
	 * <p>
	 * Tables and controls among the tail are deleted or inserted whole where they stand, between the paragraphs: a
	 * table's rows, and a control, go before a mark is resolved, so a paragraph whose mark goes joins the next
	 * paragraph across them.  The tail is ordered for that: the older's blocks up to its last paragraph, the newer's
	 * up to its last paragraph, the paragraph standing for both, then what followed the older's last paragraph (a table
	 * ending a body, which Word doesn't write but other producers do) and what followed the newer's.  With paragraphs
	 * on one side only, that side's blocks up to its last paragraph come first, then the other side's tables: a table
	 * which stays must not stand between X and the paragraph its content joins.
	 * <p>
	 * A stretch too large to diff, or otherwise written whole, which ends the container is planned as such a tail,
	 * rather than written as the newer inserted and then the older deleted, its last mark a deleted one.
	 * <p>
	 * Left as they were: a tail of paragraphs on one side only with no paragraph in both documents before it (the
	 * other document's container holds no paragraph there: it ends in a table, or is empty); and a container ending in
	 * a stretch diffed as one sequence (one holding custom XML or the like).
	 */
	private static void lastMark(List<Op> ops, CompareSettings settings, boolean swapped) {
		int e = ops.size() - 1;
		while (e >= 0 && aside(ops.get(e))) e--;
		if (e < 0) return;
		Op ending = ops.get(e);
		if (ending.step == Step.STRETCH && ending.whole == null && !holdsRow(ending.ns) && !holdsRow(ending.os)
				&& !ending.ns.isEmpty() && !ending.os.isEmpty() && tokens(ending.ns) + tokens(ending.os) < LARGEST_DIFFED) {
			// A stretch to be diffed as one sequence: if its difference can't be written (the guard), it would be
			// written whole where it stands, the container's last mark a deleted and an inserted one.  Found out
			// now, it is planned as a tail like any other stretch written whole.
			Sequence seq1 = new Sequence(), seq2 = new Sequence();
			for (Sequence item : ending.ns) seq1.addSequence(item);
			for (Sequence item : ending.os) seq2.addSequence(item);
			// (the script as it will be written: of the two documents as they are, whichever way round the plan is)
			String problem = swapped ? script(seq2, seq1, new ArrayList<Operator>(), new ArrayList<XMLToken>(), settings)
					: script(seq1, seq2, new ArrayList<Operator>(), new ArrayList<XMLToken>(), settings);
			if (problem != null) {
				log.warn("The difference diffx computed for the changed range ending its container (" + seq1.size() + " + "
						+ seq2.size() + " tokens) is " + problem + "; the range is written as blocks deleted and inserted");
				ending.whole = "its difference can't be written";
			}
		}
		if (ending.step == Step.STRETCH && ending.whole == null && !holdsRow(ending.ns) && !holdsRow(ending.os)
				&& (ending.ns.isEmpty() || ending.os.isEmpty())) {
			// a stretch of one side alone is all inserted or all deleted however it is written: its blocks are a tail
			ending.whole = "one side has nothing there";
		}
		if (ending.step == Step.STRETCH && ending.whole == null && !holdsRow(ending.ns) && !holdsRow(ending.os)
				&& (endsInAlternatives(ending.ns) || endsInAlternatives(ending.os))) {
			// Diffed as one sequence, the other side's last paragraph is matched with one branch's last paragraph, and
			// the other branches' are inserted or deleted, marks included: a reader of another branch has the
			// container's last mark go.  As a tail, every branch's last paragraph keeps its mark.
			ending.whole = "it ends in block-level mc:AlternateContent";
		}
		if (ending.step == Step.STRETCH && !holdsRow(ending.ns) && !holdsRow(ending.os)
				&& (ending.whole != null || tokens(ending.ns) + tokens(ending.os) >= LARGEST_DIFFED)) {
			// written whole: as a tail of blocks deleted and inserted
			if (!ending.ns.isEmpty() && !ending.os.isEmpty()) {
				logWhole(ending.whole == null, ending.whole == null ? "too large" : ending.whole, ending.ns, ending.os);
			}
			Plan whole = new Plan();
			whole.swapped = swapped;
			whole(ending.ns, ending.os, whole);
			for (Op op : whole) op.range = ending.range;
			ops.remove(e);
			ops.addAll(e, whole);
			e += whole.size() - 1;
			while (e >= 0 && aside(ops.get(e))) e--;
			if (e < 0) return;
		}
		Step lastStep = ops.get(e).step;
		if (lastStep == Step.SAME || lastStep == Step.PARAGRAPHS) return; // its last paragraph is in both documents
		if (lastStep != Step.INSERTED && lastStep != Step.DELETED) {
			if (lastStep == Step.STRETCH) log.debug("Last paragraph mark: the container ends in a stretch diffed as one sequence; left as it is");
			return; // a table or control in both documents
		}
		int t = e;
		while (t >= 0 && (ops.get(t).step == Step.INSERTED || ops.get(t).step == Step.DELETED || aside(ops.get(t)))) t--;
		t++; // the first step of the tail
		List<Op> deleted = new ArrayList<Op>(), inserted = new ArrayList<Op>(); // (a marker with the side it is of)
		int lastDeleted = -1, lastInserted = -1; // each side's last paragraph, in its list
		for (int k = t; k <= e; k++) {
			Op op = ops.get(k);
			if (op.step == Step.DELETED) {
				if (isW(op.o, "p") || alternatives(op.o)) lastDeleted = deleted.size();
				deleted.add(op);
			} else {
				if (op.step == Step.INSERTED && (isW(op.n, "p") || alternatives(op.n))) lastInserted = inserted.size();
				inserted.add(op);
			}
		}
		if (lastDeleted < 0 && lastInserted < 0) return; // tables or controls alone: no paragraph's mark is changed
		int range = ops.get(e).range;
		List<Op> tail = new ArrayList<Op>();
		if (lastDeleted >= 0 && lastInserted >= 0) {
			Sequence olderLast = deleted.get(lastDeleted).o;
			int first = 0; // the newer's first block
			while (inserted.get(first).step != Step.INSERTED || aside(inserted.get(first))) first++;
			tail.addAll(deleted.subList(0, lastDeleted));
			if (first < lastInserted && isW(inserted.get(first).n, "p") && !alternatives(inserted.get(lastInserted).n) && !alternatives(olderLast)) {
				// the newer's tail of several blocks, the first a paragraph: the older's last content deleted at its head
				Op head = new Op(Step.PARAGRAPHS, inserted.get(first).n, olderLast);
				head.mark = MARK_INSERTED;
				head.parts = true;
				head.range = range;
				Op last = new Op(Step.PARAGRAPHS, inserted.get(lastInserted).n, propertiesOnly(olderLast));
				last.range = range;
				tail.addAll(inserted.subList(0, first));
				tail.add(head);
				tail.addAll(inserted.subList(first + 1, lastInserted));
				tail.add(last);
			} else {
				Op pair = new Op(Step.PARAGRAPHS, inserted.get(lastInserted).n, olderLast);
				pair.parts = alternatives(pair.n) || alternatives(pair.o) || !alike(pair.n, pair.o);
				pair.range = range;
				tail.addAll(inserted.subList(0, lastInserted));
				tail.add(pair);
			}
			tail.addAll(deleted.subList(lastDeleted + 1, deleted.size()));
			tail.addAll(inserted.subList(lastInserted + 1, inserted.size()));
		} else {
			Op x = t == 0 ? null : ops.get(t - 1);
			if (x == null || !((x.step == Step.SAME && isW(x.n, "p")) || (x.step == Step.PARAGRAPHS && x.mark == MARK_KEPT))) {
				log.debug("Last paragraph mark: no paragraph in both documents before the paragraphs deleted or inserted at the container's end; left as it is");
				return;
			}
			Op marked = new Op(Step.PARAGRAPHS, x.n, x.o);
			marked.range = x.range;
			Op last;
			if (lastInserted >= 0) {
				marked.mark = MARK_INSERTED;
				last = new Op(Step.PARAGRAPHS, inserted.get(lastInserted).n, propertiesOnly(x.o));
				tail.addAll(inserted.subList(0, lastInserted));
				tail.add(last);
				tail.addAll(deleted);
				tail.addAll(inserted.subList(lastInserted + 1, inserted.size()));
			} else {
				marked.mark = MARK_DELETED;
				last = new Op(Step.PARAGRAPHS, propertiesOnly(x.n), deleted.get(lastDeleted).o);
				tail.addAll(deleted.subList(0, lastDeleted));
				tail.add(last);
				tail.addAll(inserted);
				tail.addAll(deleted.subList(lastDeleted + 1, deleted.size()));
			}
			last.range = range;
			ops.set(t - 1, marked);
		}
		for (int k = e; k >= t; k--) ops.remove(k);
		ops.addAll(t, tail);
	}

	/** Whether the last of these items, markers aside, is a block-level mc:AlternateContent whose branches end in paragraphs */
	private static boolean endsInAlternatives(List<Sequence> items) {
		for (int i = items.size() - 1; i >= 0; i--) {
			if (!isMarker(items.get(i))) return alternatives(items.get(i));
		}
		return false;
	}

	/** A paragraph's text: that of its text tokens, in order, without the white space at its two ends ({@link Bag#plain}) */
	private static String plain(Sequence paragraph) {
		StringBuilder b = new StringBuilder();
		for (XMLToken token : paragraph.tokens()) {
			if (token.getType() == XMLTokenType.TEXT) b.append(token.getValue());
		}
		return b.toString().trim();
	}

	/** The most digits of a typed label's number ({@link #label}) */
	static final int LABEL_DIGITS = 3;

	/**
	 * The typed label a paragraph starts with, or null (CR-096 5d, R20; sections 3.10a and 3.12): a number of up to
	 * {@link #LABEL_DIGITS} digits, or one letter, then a full stop, then white space or the paragraph's end ("2.",
	 * "b.").  Typed: text of the paragraph's own, not a list's number.  Two body paragraphs starting with the same
	 * one are a pair directly after an unchanged paragraph, whatever else they hold ({@link #byWhatIsBefore}); the
	 * label's value doesn't matter, nor whether it follows the one before.
	 * <p>
	 * No label: a bracketed one ("(b) "), or a word, which Word was seen to write whole.  Unmeasured, and no label
	 * here: a section number ("9.9."), a number of more digits, a number or letter before another mark (")", ":").
	 * A tab after the full stop (the character, or a w:tab) is taken as white space, which is unmeasured too: the
	 * measured labels had spaces.
	 */
	static String label(Sequence paragraph) {
		if (!isW(paragraph, "p")) return null;
		List<XMLToken> tokens = paragraph.tokens();
		StringBuilder s = new StringBuilder();
		boolean inText = false, ended = true;
		for (int i = 1; i < tokens.size() - 1 && s.length() < LABEL_DIGITS + 2; i++) {
			XMLToken token = tokens.get(i);
			XMLTokenType type = token.getType();
			if (type == XMLTokenType.TEXT) {
				if (inText) s.append(token.getValue());
			} else if (type == XMLTokenType.END_ELEMENT) {
				inText = false;
			} else if (type == XMLTokenType.START_ELEMENT) {
				String name = W_NS.equals(token.getNamespaceURI()) ? localName(token) : "";
				if ("pPr".equals(name) || "rPr".equals(name)) i = endOf(tokens, i);
				else if ("t".equals(name)) inText = true;
				else if ("tab".equals(name)) s.append('\t');
				else if (!IN_A_BLANK.contains(name)) { ended = false; break; } // (a run, or a range marker: gone on from)
			}
		}
		int n = s.length(), i = 0;
		if (n == 0) return null;
		if (Character.isDigit(s.charAt(0))) {
			while (i < n && i < LABEL_DIGITS && Character.isDigit(s.charAt(i))) i++;
		} else if (Character.isLetter(s.charAt(0))) {
			i = 1;
		}
		if (i == 0 || i >= n || s.charAt(i) != '.') return null;
		i++;
		if (i == n) return ended && n < LABEL_DIGITS + 2 ? s.toString() : null;
		char c = s.charAt(i);
		return Character.isWhitespace(c) || Character.isSpaceChar(c) ? s.substring(0, i) : null;
	}

	/** Whether two paragraphs are alike enough to be a pair ({@link Bag#anchored}) */
	private static boolean alike(Sequence newer, Sequence older) {
		java.util.Map<String, Integer> dictionary = new java.util.HashMap<String, Integer>();
		return new Bag("p", newer, dictionary).anchored(new Bag("p", older, dictionary)) >= 0;
	}

	/** Whether a paragraph holds nothing but its properties */
	private static boolean isEmpty(Sequence paragraph) {
		return content(children(paragraph, attributesEnd(paragraph)), paragraph).size() == 0;
	}

	private static int tokens(List<Sequence> items) {
		int n = 0;
		for (Sequence item : items) n += size(item);
		return n;
	}

	/**
	 * Blocks written whole: the older's deleted, then the newer's inserted; a range marker the newer's, written once,
	 * as it is, and the older's own deleted (the redline drops a deleted marker).
	 */
	private static void whole(List<Sequence> newer, List<Sequence> older, List<Op> ops) {
		// (A paragraph moved away, CR-096 phase 6, is written after what is inserted at its place: where a paragraph
		// sharing some of its words stands there, Word writes that one inserted and then the moved-from, section 3.14,
		// C1 and C2.  Only the moved-away paragraphs which END the older's blocks here: the older's blocks stay in the
		// older's order, whatever they are, as the newer's stay in the newer's.  Until this was so, a moved-from
		// paragraph with a deleted one after it was written after that one, and rejecting the changes gave the two the
		// wrong way round.  With nothing inserted beside it the order is as it was.)
		java.util.Set<Sequence> reserved = reservedOf(ops);
		boolean inserts = false;
		for (Sequence item : newer) inserts |= !isMarker(item);
		int last = older.size(); // the older's blocks from here on are moved away, each one
		while (inserts && last > 0 && reserved.contains(older.get(last - 1))) last--;
		// (A plan made of the two documents the other way round: the marker written once is still the newer
		// document's, which is this plan's older.)
		boolean swapped = swappedOf(ops);
		for (Sequence item : older.subList(0, last)) {
			if (swapped && isMarker(item)) ops.add(new Op(Step.SAME, item, item));
			else if (!isMarker(item) || !newer.contains(item)) ops.add(new Op(Step.DELETED, null, item));
		}
		for (Sequence item : newer) {
			if (swapped && isMarker(item)) {
				if (!older.contains(item)) ops.add(new Op(Step.INSERTED, item, null));
			} else {
				ops.add(isMarker(item) ? new Op(Step.SAME, item, item) : new Op(Step.INSERTED, item, null));
			}
		}
		for (Sequence item : older.subList(last, older.size())) ops.add(new Op(Step.DELETED, null, item));
	}

	private static final String MC_NS = "http://schemas.openxmlformats.org/markup-compatibility/2006";

	private static boolean isMc(Sequence item, String name) {
		if (item.size() == 0) return false;
		XMLToken first = item.getToken(0);
		return first.getType() == XMLTokenType.START_ELEMENT && MC_NS.equals(first.getNamespaceURI()) && name.equals(localName(first));
	}

	/**
	 * Whether a block is a block-level mc:AlternateContent each of whose branches (mc:Choice, mc:Fallback) ends in a
	 * paragraph.  Ending a container, each of those paragraphs is the container's last paragraph, in its alternative:
	 * a reader takes one branch (Word the first Choice it understands), and the mark which ends the body or cell is
	 * that branch's last.  So the container-end rule ({@link #lastMark}) holds for each of them: none of those marks
	 * can be an inserted or a deleted one ({@link #writeAlternatives}).  Until CR-096 phase 5 such a block inserted at
	 * a body's end was inserted whole, every mark in it inserted, and rejecting the changes left an empty paragraph
	 * the older document never had.
	 */
	private static boolean alternatives(Sequence block) {
		if (block == null || !isMc(block, "AlternateContent")) return false;
		List<Sequence> branches = children(block, attributesEnd(block));
		if (branches.isEmpty()) return false;
		for (Sequence branch : branches) {
			if (!isMc(branch, "Choice") && !isMc(branch, "Fallback")) return false;
			List<Sequence> blocks = children(branch, attributesEnd(branch));
			if (blocks.isEmpty() || !isW(blocks.get(blocks.size() - 1), "p")) return false;
		}
		return true;
	}

	/** A branch's blocks, or the paragraph itself as the one block of the only "branch" it has */
	private static List<Sequence> branchBlocks(Sequence branch) {
		return children(branch, attributesEnd(branch));
	}

	/**
	 * A container's last paragraphs, one side's or both sides' a block-level mc:AlternateContent
	 * ({@link #alternatives}); the other, if it isn't, a paragraph (or a paragraph's properties alone).  The block
	 * and its branches are written as they are (the newer's, if both are blocks: a tracked change can't take the
	 * wrappers away or bring them back).  In each branch the blocks before its last paragraph are inserted whole (the
	 * newer's) or deleted whole (the older's), and its last paragraph is a pair: the older's last paragraph (that
	 * branch's, or the one paragraph) with the newer's, the older's content deleted and the newer's inserted, the mark
	 * kept ({@link #diffParagraph}, in parts).  So whichever branch a reader takes, accepting leaves the newer's last
	 * paragraph there and rejecting the older's, and one mark ends the container; a plain paragraph on the other
	 * side is written once in each branch, as each alternative's last.
	 * <p>
	 * Two blocks whose branches differ in number are not matched branch for branch: the older's is deleted whole
	 * before the newer's, whose last paragraphs keep their marks against the properties of the older Fallback's (the
	 * last branch's) last paragraph.  Accepting is then exact; rejecting leaves the older's block and one empty
	 * paragraph after it (logged).  PROVISIONAL throughout: Word's own form for a compared body ending in
	 * mc:AlternateContent is not measured.
	 */
	private static void writeAlternatives(Sequence newer, Sequence older, LegacyDiffOutput formatter) {
		boolean na = alternatives(newer), oa = alternatives(older);
		formatter.addNamespaces(newer.getNamespaces());
		formatter.addNamespaces(older.getNamespaces());
		List<Sequence> nb = na ? children(newer, attributesEnd(newer)) : null, ob = oa ? children(older, attributesEnd(older)) : null;
		if (na && oa && nb.size() != ob.size()) {
			log.warn("A container ends in block-level mc:AlternateContent in both documents, of " + ob.size() + " and "
					+ nb.size() + " branches: the older's is deleted whole, and rejecting the changes leaves an empty paragraph after it");
			for (XMLToken token : older.tokens()) formatter.handle(Operator.DEL, token);
			List<Sequence> lastBranch = branchBlocks(ob.get(ob.size() - 1));
			older = propertiesOnly(lastBranch.get(lastBranch.size() - 1));
			oa = false;
		}
		Sequence block = na ? newer : older;
		List<Sequence> branches = na ? nb : ob;
		int a = attributesEnd(block);
		for (int i = 0; i < a; i++) formatter.handle(Operator.MATCH, block.getToken(i));
		for (int b = 0; b < branches.size(); b++) {
			Sequence branch = branches.get(b);
			int ba = attributesEnd(branch);
			for (int i = 0; i < ba; i++) formatter.handle(Operator.MATCH, branch.getToken(i));
			Sequence newerLast = newer, olderLast = older;
			List<XMLToken> deleted = new ArrayList<XMLToken>(), inserted = new ArrayList<XMLToken>();
			if (oa) {
				List<Sequence> blocks = branchBlocks(ob.get(b));
				for (Sequence before : blocks.subList(0, blocks.size() - 1)) deleted.addAll(before.tokens());
				olderLast = blocks.get(blocks.size() - 1);
			}
			if (na) {
				List<Sequence> blocks = branchBlocks(nb.get(b));
				for (Sequence before : blocks.subList(0, blocks.size() - 1)) inserted.addAll(before.tokens());
				newerLast = blocks.get(blocks.size() - 1);
			}
			EditScript.replaced(deleted, inserted, formatter, formatter.settings.order());
			diffParagraph(newerLast, olderLast, MARK_KEPT, true, formatter);
			formatter.handle(Operator.MATCH, branch.getToken(branch.size() - 1));
		}
		formatter.handle(Operator.MATCH, block.getToken(block.size() - 1));
	}

	/** A paragraph's start tag, attributes, properties and end tag: its mark, without its content */
	private static Sequence propertiesOnly(Sequence p) {
		int a = attributesEnd(p);
		List<XMLToken> out = new ArrayList<XMLToken>(p.tokens().subList(0, a));
		Sequence pPr = named(children(p, a), "pPr");
		if (pPr != null) out.addAll(pPr.tokens());
		out.add(p.getToken(p.size() - 1));
		return new Sequence(out, p.getNamespaces());
	}

	/** Writes a step of a plan */
	private static void write(Op op, LegacyDiffOutput formatter) {
		switch (op.step) {
		case SAME:
			formatter.addNamespaces(op.n.getNamespaces());
			formatTokens(op.n.tokens(), formatter);
			break;
		case INSERTED:
			formatter.addNamespaces(op.n.getNamespaces());
			for (XMLToken token : op.n.tokens()) formatter.handle(Operator.INS, token);
			break;
		case DELETED:
			formatter.addNamespaces(op.o.getNamespaces());
			for (XMLToken token : op.o.tokens()) formatter.handle(Operator.DEL, token);
			break;
		case ELEMENTS:
			diffElement(op.n, op.o, formatter, op.record, 0, 0);
			break;
		case PARAGRAPHS:
			if (alternatives(op.n) || alternatives(op.o)) writeAlternatives(op.n, op.o, formatter);
			else diffParagraph(op.n, op.o, op.mark, op.parts, op.label, formatter);
			break;
		case ALONE:
			if (isW(op.n, "sdt")) diffControl(op.n, op.o, formatter, op.cuts);
			else diffAlone(op.n, op.o, formatter);
			break;
		default:
			writeStretch(op.ns, op.os, op.whole, formatter);
		}
	}

	/**
	 * A stretch diffed as one sequence a side (guarded), or written whole, the newer inserted and the older deleted:
	 * for the reason given, or because the two are too large to diff.
	 */
	private static void writeStretch(List<Sequence> newer, List<Sequence> older, String whole, LegacyDiffOutput formatter) {
		Sequence seq1 = new Sequence();
		for (Sequence item : newer) seq1.addSequence(item); // (addSequence also merges the namespaces)
		Sequence seq2 = new Sequence();
		for (Sequence item : older) seq2.addSequence(item);
		if (whole == null && size(seq1) + size(seq2) < LARGEST_DIFFED) {
			mainDiff(seq1, seq2, formatter);
		} else {
			// Too large to diff, or unpaired: the older range (seq2) is all deleted, the newer (seq1) all inserted
			// (in that order since CR-096 phase 5, as Word writes them).  Until 17.3.8 these two were the wrong way
			// round, so a large changed range showed the newer document's content as deleted and the
			// older's as inserted, and the newer's hyperlinks and pictures were looked up in the older
			// document's relationships.
			if (!newer.isEmpty() && !older.isEmpty()) logWhole(whole == null, whole == null ? "too large" : whole, newer, older);
			writeWhole(seq1, seq2, formatter);
		}
	}

	/**
	 * The line saying that a stretch with content on both sides was written whole, the newer inserted and the older
	 * deleted, not diffed, and why: at warn where it was too large to diff, else at info.
	 */
	private static void logWhole(boolean tooLarge, String why, List<Sequence> newer, List<Sequence> older) {
		if (tooLarge ? !wholeLog.isWarnEnabled() : !wholeLog.isInfoEnabled()) return;
		int[] n = counts(newer), o = counts(older);
		String line = "Changed stretch written whole (" + why + "): newer " + n[0] + " tokens, older " + o[0]
				+ " tokens; w:tbl " + n[1] + "/" + o[1] + "; w:tr " + n[2] + "/" + o[2];
		if (tooLarge) wholeLog.warn(line);
		else wholeLog.info(line);
	}

	/** These items' tokens, and the w:tbl and w:tr among them, at any depth */
	private static int[] counts(List<Sequence> items) {
		int[] out = new int[3];
		for (Sequence item : items) {
			out[0] += item.size();
			for (XMLToken token : item.tokens()) {
				if (token.getType() == XMLTokenType.START_ELEMENT && W_NS.equals(token.getNamespaceURI())) {
					String name = localName(token);
					if ("tbl".equals(name)) out[1]++;
					else if ("tr".equals(name)) out[2]++;
				}
			}
		}
		return out;
	}

	/**
	 * Runs the diff of two sequences and writes it, if its edit script can be written as a redline
	 * ({@link #problemWith}) and, for two elements (rooted), keeps them one element: their start tags matched, and
	 * their end tags.  Otherwise writes nothing, logs why, and returns false: the caller writes them another way.
	 */
	private static boolean tryDiff(final Sequence newer, final Sequence older, LegacyDiffOutput formatter, boolean rooted) {
		return tryDiff(newer, older, formatter, rooted, false);
	}

	/** @param label whether only the typed label the two paragraphs (or their content) start with is kept ({@link #script}) */
	private static boolean tryDiff(final Sequence newer, final Sequence older, LegacyDiffOutput formatter, boolean rooted, boolean label) {
		final List<Operator> operators = new ArrayList<Operator>();
		final List<XMLToken> tokens = new ArrayList<XMLToken>();
		String problem = script(newer, older, operators, tokens, label, formatter.settings);
		if (problem == null && rooted && (operators.isEmpty() || operators.get(0) != Operator.MATCH
				|| operators.get(operators.size() - 1) != Operator.MATCH)) {
			problem = "two elements where there is one: the pair's start or end tags are not matched";
		}
		if (problem != null) {
			log.warn("The difference diffx computed for a pair (" + newer.size() + " + " + older.size() + " tokens) is "
					+ problem + "; the pair is written as the older's content deleted and the newer's inserted");
			return false;
		}
		formatter.addNamespaces(newer.getNamespaces());
		formatter.addNamespaces(older.getNamespaces());
		for (int i = 0; i < tokens.size(); i++) formatter.handle(operators.get(i), tokens.get(i));
		return true;
	}

	/**
	 * Two paragraphs, paired (CR-096 phase 4): one paragraph in the redline, whatever the diff makes of them.
	 * <p>
	 * A mark in both documents: the two are diffed whole, properties and content together, as a changed range of one
	 * paragraph a side always was, so a changed property is recorded (w:pPrChange) as it was.  Where that diff can't be
	 * written (the guard), gives two paragraphs, or the two are too large to diff (5,000 tokens), the paragraph is
	 * written in parts instead: its start tag; its properties diffed alone, so the older's are still recorded; its
	 * content diffed alone or, failing that, the older's deleted and then the newer's inserted, inside the one
	 * paragraph.  Written as two paragraphs, as a stretch written whole is, a pair at a container's end would have its
	 * last mark deleted or inserted.
	 * <p>
	 * A mark inserted or deleted ({@link #lastMark}): the paragraph is in one document only, though its content is in
	 * both.  Its properties are that document's (the newer's where its mark is inserted, the older's where deleted),
	 * unmarked: when the mark goes, the paragraph joins the next and its properties go too, so there is no change of
	 * properties to record.  Its content is diffed alone.  The start tag carries dfx:mark, from which the redline
	 * writes the mark's w:ins or w:del.
	 * <p>
	 * In parts: two paragraphs which are one only because of where they stand (the two which end a container, an
	 * emptied paragraph), sharing less than a pair does.  They are not diffed, which would alternate word by word on
	 * the spaces they share: the older's content is deleted, then the newer's inserted, as Word writes them.
	 */
	static void diffParagraph(Sequence newer, Sequence older, int mark, boolean parts, LegacyDiffOutput formatter) {
		diffParagraph(newer, older, mark, parts, false, formatter);
	}

	/**
	 * @param label whether the two are a pair of which only the typed label they start with is kept (CR-096 5d, R20;
	 *        {@link #byWhatIsBefore}): the label, the white space after it as each side has it, then the older's rest
	 *        deleted and the newer's inserted
	 */
	static void diffParagraph(Sequence newer, Sequence older, int mark, boolean parts, boolean label, LegacyDiffOutput formatter) {
		formatter.addNamespaces(newer.getNamespaces());
		formatter.addNamespaces(older.getNamespaces());
		boolean small = size(newer) + size(older) < LARGEST_DIFFED;
		if (mark == MARK_KEPT) {
			if (newer.equals(older)) {
				formatTokens(newer.tokens(), formatter);
				return;
			}
			if (!parts && small && tryDiff(newer, older, formatter, true, label)) return;
			if (!parts && !small) logWhole(true, "too large", java.util.Collections.singletonList(newer), java.util.Collections.singletonList(older));
		}
		int na = attributesEnd(newer), oa = attributesEnd(older);
		List<Sequence> nc = children(newer, na), oc = children(older, oa);
		Sequence np = named(nc, "pPr"), op = named(oc, "pPr");
		Sequence base = mark == MARK_DELETED ? older : newer;
		formatter.handle(Operator.MATCH, base.getToken(0));
		if (mark == MARK_KEPT) {
			for (int i = 1; i < na; i++) {
				XMLToken attribute = newer.getToken(i);
				formatter.handle(holds(older, 1, oa, attribute) ? Operator.MATCH : Operator.INS, attribute);
			}
			for (int j = 1; j < oa; j++) {
				XMLToken attribute = older.getToken(j);
				if (!holds(newer, 1, na, attribute)) formatter.handle(Operator.DEL, attribute);
			}
			if (np != null && op != null) {
				if (np.equals(op) || !tryDiff(np, op, formatter, true)) formatTokens(np.tokens(), formatter);
			} else if (np != null) {
				for (XMLToken token : np.tokens()) formatter.handle(Operator.INS, token);
			} else if (op != null) {
				for (XMLToken token : op.tokens()) formatter.handle(Operator.DEL, token);
			}
		} else {
			for (int i = 1; i < (mark == MARK_DELETED ? oa : na); i++) formatter.handle(Operator.MATCH, base.getToken(i));
			formatter.mark(mark == MARK_DELETED ? "del" : "ins");
			Sequence properties = mark == MARK_DELETED ? op : np;
			if (properties != null) formatTokens(properties.tokens(), formatter);
		}
		Sequence nr = content(nc, newer), or = content(oc, older);
		if (nr.equals(or)) {
			formatTokens(nr.tokens(), formatter);
		} else if (parts || nr.size() == 0 || or.size() == 0 || size(nr) + size(or) >= LARGEST_DIFFED
				|| !tryDiff(nr, or, formatter, false, label)) {
			// the older's content deleted, then the newer's inserted, as Word orders them
			EditScript.replaced(or.tokens(), nr.tokens(), formatter, formatter.settings.order());
		}
		formatter.handle(Operator.MATCH, base.getToken(base.size() - 1));
	}

	/** A paragraph's children but its properties, as one sequence */
	private static Sequence content(List<Sequence> children, Sequence paragraph) {
		List<XMLToken> out = new ArrayList<XMLToken>();
		for (Sequence child : children) {
			if (!isW(child, "pPr")) out.addAll(child.tokens());
		}
		return new Sequence(out, paragraph.getNamespaces());
	}

	/**
	 * Two block-level content controls, paired: the newer's start tag; what stands before its content (its
	 * properties) diffed alone, or the newer's where that can't be written; and its content's blocks compared as a
	 * body's are ({@link #plan}), its last paragraph mark kept ({@link #lastMark}): diffed as one sequence, a paragraph
	 * added at the control's end (a contents control given an entry) had its mark inserted, and rejecting the changes
	 * left it there, empty.  A control without one w:sdtContent on each side is diffed alone ({@link #diffAlone}).
	 */
	private static void diffControl(Sequence newer, Sequence older, LegacyDiffOutput formatter, boolean cuts) {
		int na = attributesEnd(newer), oa = attributesEnd(older);
		List<Sequence> nc = children(newer, na), oc = children(older, oa);
		int ni = only(nc, "sdtContent"), oi = only(oc, "sdtContent");
		if (newer.equals(older) || ni < 0 || oi < 0 || ni != nc.size() - 1 || oi != oc.size() - 1) {
			diffAlone(newer, older, formatter);
			return;
		}
		formatter.addNamespaces(newer.getNamespaces());
		formatter.addNamespaces(older.getNamespaces());
		for (int i = 0; i < na; i++) formatter.handle(Operator.MATCH, newer.getToken(i));
		Sequence np = new Sequence(), op = new Sequence();
		for (Sequence child : nc.subList(0, ni)) np.addSequence(child);
		for (Sequence child : oc.subList(0, oi)) op.addSequence(child);
		if (np.equals(op) || np.size() == 0 || op.size() == 0 || size(np) + size(op) >= LARGEST_DIFFED
				|| !tryDiff(np, op, formatter, false)) {
			formatTokens(np.tokens(), formatter);
		}
		Sequence content = nc.get(ni), olderContent = oc.get(oi);
		int ca = attributesEnd(content);
		for (int i = 0; i < ca; i++) formatter.handle(Operator.MATCH, content.getToken(i));
		diffChildren(children(content, ca), children(olderContent, attributesEnd(olderContent)), formatter, false, true, cuts);
		formatter.handle(Operator.MATCH, content.getToken(content.size() - 1));
		formatter.handle(Operator.MATCH, newer.getToken(newer.size() - 1));
	}

	/** The index of the one child of this WordprocessingML name, or -1 if there is none, or more than one */
	private static int only(List<Sequence> children, String name) {
		int at = -1;
		for (int i = 0; i < children.size(); i++) {
			if (isW(children.get(i), name)) {
				if (at >= 0) return -1;
				at = i;
			}
		}
		return at;
	}

	/**
	 * Two w:sectPr, paired, or two content controls not of the usual shape: diffed alone, as one sequence each
	 * (guarded); or, where that can't be written or they are too large to diff, the older deleted whole and the newer
	 * inserted whole.
	 */
	private static void diffAlone(Sequence newer, Sequence older, LegacyDiffOutput formatter) {
		formatter.addNamespaces(newer.getNamespaces());
		formatter.addNamespaces(older.getNamespaces());
		if (newer.equals(older)) {
			formatTokens(newer.tokens(), formatter);
			return;
		}
		boolean small = size(newer) + size(older) < LARGEST_DIFFED;
		if (small && tryDiff(newer, older, formatter, true)) return;
		if (!small) logWhole(true, "too large", java.util.Collections.singletonList(newer), java.util.Collections.singletonList(older));
		EditScript.replaced(older.tokens(), newer.tokens(), formatter, formatter.settings.order());
	}

	/**
	 * Two elements of one name, paired (a table, a row or a cell in both documents): the newer's start tag, its
	 * attributes (the older's where they differ, as diffx marks a changed attribute), its properties
	 * ({@link #writeProperties}), its other children diffed against the older's (a row's cells, {@link #diffCells},
	 * the children of a table or a cell as a body's are, {@link #diffChildren}), and its end tag.
	 */
	static void diffElement(Sequence newer, Sequence older, LegacyDiffOutput formatter) {
		diffElement(newer, older, formatter, false, 0, 0);
	}

	/**
	 * @param record whether its properties record the older's even where they are the same ({@link #writeProperties}):
	 *        a row, or a cell of a row, in a table whose grid's number of columns changes, or whose number of cells
	 *        or their spans change
	 * @param absorbs for a cell, the grid columns of the cells deleted beside it, which it takes when the changes are
	 *        accepted (Word's rule, docx4j-core's Tables.removeCell): written spanning that many fewer
	 * @param absorbsWidth their width, which it takes too (dxa), or -1 if that is not known
	 */
	private static void diffElement(Sequence newer, Sequence older, LegacyDiffOutput formatter, boolean record,
			int absorbs, long absorbsWidth) {
		formatter.addNamespaces(newer.getNamespaces());
		formatter.addNamespaces(older.getNamespaces());
		int na = attributesEnd(newer), oa = attributesEnd(older);
		formatter.handle(Operator.MATCH, newer.getToken(0));
		for (int i = 1; i < na; i++) {
			XMLToken attribute = newer.getToken(i);
			formatter.handle(holds(older, 1, oa, attribute) ? Operator.MATCH : Operator.INS, attribute);
		}
		for (int j = 1; j < oa; j++) {
			XMLToken attribute = older.getToken(j);
			if (!holds(newer, 1, na, attribute)) formatter.handle(Operator.DEL, attribute);
		}
		String kind = localName(newer.getToken(0));
		List<Sequence> nc = children(newer, na), oc = children(older, oa);
		List<Sequence> nr = properties(nc, false), or = properties(oc, false);
		List<Sequence> np = properties(nc, true), op = properties(oc, true);
		if ("tbl".equals(kind)) {
			// a table whose grid gains or loses columns records its grid, and its rows and cells, all
			boolean columns = named(np, "tblGrid") != null && named(op, "tblGrid") != null
					&& gridColumns(named(np, "tblGrid")) != gridColumns(named(op, "tblGrid"));
			writeProperties(kind, newer.getToken(0), np, op, columns, 0, 0, formatter);
			diffChildren(nr, or, formatter, columns, false, false);
		} else if ("tr".equals(kind)) {
			boolean recorded = record || !spans(nr).equals(spans(or));
			writeProperties(kind, newer.getToken(0), np, op, recorded, 0, 0, formatter);
			diffCells(nr, or, formatter, recorded);
		} else {
			writeProperties(kind, newer.getToken(0), np, op, record, absorbs, absorbsWidth, formatter);
			// a cell's content: blocks, as a body's; but no paragraph cut to its first part is paired there
			diffChildren(nr, or, formatter, false, "tc".equals(kind), false);
		}
		formatter.handle(Operator.MATCH, newer.getToken(newer.size() - 1));
	}

	/** The properties of a table, a row and a cell, in the order the schema has them */
	private static final java.util.Map<String, String[]> PROPERTY_ORDER = new java.util.HashMap<String, String[]>();
	static {
		PROPERTY_ORDER.put("tbl", new String[] { "tblPr", "tblGrid" });
		PROPERTY_ORDER.put("tr", new String[] { "tblPrEx", "trPr" });
		PROPERTY_ORDER.put("tc", new String[] { "tcPr" });
	}

	/**
	 * A paired element's properties: the newer's, as the redline has always written a matched table's (diffed, a
	 * property in one document only would make the stretch beside it mixed, and a stretch written whole would give the
	 * table two).  Some also hold the older's, deleted, last, which the redline writes as Word records them
	 * (w:tblPrChange, w:tblGridChange, w:trPrChange, w:tcPrChange; CR-096 section 3.3), so that rejecting the changes
	 * restores them:
	 * <ul>
	 * <li>a table whose grid gains or loses columns: its grid and its properties (docx4j-core, as Word, drops a grid's
	 * record alone, which has no author), and each of its paired rows and their cells;</li>
	 * <li>a row whose number of cells, or their spans, change, and each of its paired cells;</li>
	 * </ul>
	 * a row's and a cell's even where they are the same: rejecting the changes puts back the older properties of every
	 * cell and row in the change, and clears those it has none recorded for (docx4j-core's Tables.reject, Word's rule).
	 * A cell with properties in one document only, or in neither, records an empty set.  Elsewhere a changed property is
	 * the newer's alone, as before (a cell's width, a row's height, a grid's widths alone).
	 *
	 * @param start the element's start tag (named as its properties' are)
	 */
	private static void writeProperties(String kind, XMLToken start, List<Sequence> np, List<Sequence> op,
			boolean record, int absorbs, long absorbsWidth, LegacyDiffOutput formatter) {
		String[] order = PROPERTY_ORDER.get(kind);
		if (order == null) {
			for (Sequence property : np) formatTokens(property.tokens(), formatter);
			return;
		}
		for (String name : order) {
			Sequence p = named(np, name), q = named(op, name);
			boolean recorded = record && !"tblPrEx".equals(name);
			if (p != null) {
				List<XMLToken> tokens = "tcPr".equals(name) && absorbs > 0 ? absorbing(p, absorbs, absorbsWidth) : p.tokens();
				XMLToken end = tokens.get(tokens.size() - 1);
				if (recorded && (q != null || "tcPr".equals(name) || "tblPr".equals(name))) {
					formatTokens(tokens.subList(0, tokens.size() - 1), formatter);
					if (q != null) {
						for (XMLToken token : q.tokens()) formatter.handle(Operator.DEL, token);
					} else { // none in the older: an empty one
						formatter.handle(Operator.DEL, tokens.get(0));
						formatter.handle(Operator.DEL, end);
					}
					formatter.handle(Operator.MATCH, end);
				} else {
					formatTokens(tokens, formatter);
				}
			} else if (q != null && recorded && ("tcPr".equals(name) || "trPr".equals(name))) {
				// the older has them, the newer none: an empty set, holding the older's
				List<XMLToken> tokens = q.tokens();
				formatter.handle(Operator.MATCH, tokens.get(0));
				for (XMLToken token : tokens) formatter.handle(Operator.DEL, token);
				formatter.handle(Operator.MATCH, tokens.get(tokens.size() - 1));
			} else if (recorded && "tcPr".equals(name)) {
				// neither has them: an empty set holding an empty one, so that rejecting the changes clears what
				// accepting or rejecting a cell beside it gives it (a span, a width)
				String qname = start.getName(), prefix = qname.indexOf(':') < 0 ? "" : qname.substring(0, qname.indexOf(':') + 1);
				XMLToken open = new XMLStartElement(W_NS, prefix + name), close = new XMLEndElement(W_NS, prefix + name);
				formatter.handle(Operator.MATCH, open);
				formatter.handle(Operator.DEL, open);
				formatter.handle(Operator.DEL, close);
				formatter.handle(Operator.MATCH, close);
			}
		}
		for (Sequence property : np) { // any other (none in a valid document)
			if (!java.util.Arrays.asList(order).contains(localName(property.getToken(0)))) formatTokens(property.tokens(), formatter);
		}
	}

	/**
	 * A cell's properties, its w:gridSpan this many columns less (none where that leaves one) and its w:tcW (dxa) this
	 * much narrower: the cell as it stands while the cells deleted beside it, which it takes on accepting, stand too.
	 */
	private static List<XMLToken> absorbing(Sequence tcPr, int absorbs, long width) {
		List<XMLToken> in = tcPr.tokens(), out = new ArrayList<XMLToken>();
		int depth = 0;
		for (int i = 0; i < in.size(); i++) {
			XMLToken token = in.get(i);
			XMLTokenType type = token.getType();
			if (type == XMLTokenType.START_ELEMENT && depth == 1 && W_NS.equals(token.getNamespaceURI())) {
				String name = localName(token);
				if ("gridSpan".equals(name)) {
					int span = intValue(attributeOf(in, i, "val"), 1) - absorbs;
					if (span <= 1) { // the whole w:gridSpan left out
						int end = endOf(in, i);
						i = end;
						continue;
					}
					out.add(token);
					for (i++; i < in.size() && in.get(i).getType() == XMLTokenType.ATTRIBUTE; i++) {
						XMLToken a = in.get(i);
						out.add("val".equals(localName(a)) ? new XMLAttribute(a.getNamespaceURI(), a.getName(), String.valueOf(span)) : a);
					}
					i--;
					depth++; // its start tag, written
					continue;
				}
				if ("tcW".equals(name) && width > 0 && "dxa".equals(attributeOf(in, i, "type"))) {
					long w = intValue(attributeOf(in, i, "w"), -1) - width;
					out.add(token);
					for (i++; i < in.size() && in.get(i).getType() == XMLTokenType.ATTRIBUTE; i++) {
						XMLToken a = in.get(i);
						out.add("w".equals(localName(a)) && w > 0 ? new XMLAttribute(a.getNamespaceURI(), a.getName(), String.valueOf(w)) : a);
					}
					i--;
					depth++; // its start tag, written
					continue;
				}
			}
			if (type == XMLTokenType.START_ELEMENT) depth++;
			else if (type == XMLTokenType.END_ELEMENT) depth--;
			out.add(token);
		}
		return out;
	}

	/** The index of the end tag of the element starting at this index */
	private static int endOf(List<XMLToken> tokens, int start) {
		int depth = 0;
		for (int i = start; i < tokens.size(); i++) {
			XMLTokenType type = tokens.get(i).getType();
			if (type == XMLTokenType.START_ELEMENT) depth++;
			else if (type == XMLTokenType.END_ELEMENT && --depth == 0) return i;
		}
		return tokens.size() - 1;
	}

	/** The value of a WordprocessingML attribute of the element starting at this index, or null */
	private static String attributeOf(List<XMLToken> tokens, int start, String name) {
		for (int i = start + 1; i < tokens.size() && tokens.get(i).getType() == XMLTokenType.ATTRIBUTE; i++) {
			XMLToken a = tokens.get(i);
			if (name.equals(localName(a)) && W_NS.equals(a.getNamespaceURI())) return a.getValue();
		}
		return null;
	}

	private static long intValue(String value, long otherwise) {
		try {
			return value == null ? otherwise : Long.parseLong(value.trim());
		} catch (NumberFormatException e) {
			return otherwise;
		}
	}

	private static int intValue(String value, int otherwise) {
		return (int) intValue(value, (long) otherwise);
	}

	/** The number of w:gridCol in a w:tblGrid */
	private static int gridColumns(Sequence tblGrid) {
		int n = 0, depth = 0;
		for (XMLToken token : tblGrid.tokens()) {
			if (token.getType() == XMLTokenType.START_ELEMENT) {
				if (depth == 1 && W_NS.equals(token.getNamespaceURI()) && "gridCol".equals(localName(token))) n++;
				depth++;
			} else if (token.getType() == XMLTokenType.END_ELEMENT) {
				depth--;
			}
		}
		return n;
	}

	/** The spans of a row's cells, in order */
	private static List<Integer> spans(List<Sequence> rowChildren) {
		List<Integer> out = new ArrayList<Integer>();
		for (int i : cells(rowChildren)) out.add(span(rowChildren.get(i)));
		return out;
	}

	/** A cell's span (its w:gridSpan, else 1) */
	private static int span(Sequence tc) {
		return intValue(cellProperty(tc, "gridSpan", "val"), 1);
	}

	/** A cell's width in twentieths of a point (its w:tcW, of type dxa), or -1 */
	private static long width(Sequence tc) {
		return "dxa".equals(cellProperty(tc, "tcW", "type")) ? intValue(cellProperty(tc, "tcW", "w"), -1L) : -1;
	}

	/** An attribute of an element of a cell's w:tcPr, or null */
	private static String cellProperty(Sequence tc, String element, String attribute) {
		List<XMLToken> tokens = tc.tokens();
		int depth = 0;
		boolean inTcPr = false;
		for (int i = 0; i < tokens.size(); i++) {
			XMLToken token = tokens.get(i);
			if (token.getType() == XMLTokenType.START_ELEMENT) {
				depth++;
				if (depth == 2) inTcPr = W_NS.equals(token.getNamespaceURI()) && "tcPr".equals(localName(token));
				if (depth == 3 && inTcPr && W_NS.equals(token.getNamespaceURI()) && element.equals(localName(token))) {
					return attributeOf(tokens, i, attribute);
				}
			} else if (token.getType() == XMLTokenType.END_ELEMENT) {
				if (depth == 2 && inTcPr) return null; // its properties come first: none such
				depth--;
			}
		}
		return null;
	}

	/** The first of these properties with this local name, or null */
	private static Sequence named(List<Sequence> properties, String name) {
		for (Sequence property : properties) {
			if (name.equals(localName(property.getToken(0)))) return property;
		}
		return null;
	}

	private static final java.util.Set<String> CELL = java.util.Collections.singleton("tc");

	/**
	 * A paired row's children after its properties: its cells paired, each diffed inside, and anything else (a cell
	 * in a content control, a bookmark) diffed between them.  Two rows of as many cells: by position, not by an LCS
	 * on content: a cell is a column of the row's grid, so a cell emptied or filled stays one cell, where an LCS could
	 * match two identical cells across columns and leave a cell inserted beside one deleted, a row wider than either
	 * document.  Rows of different numbers of cells: as Word pairs them (CR-096 section 3.3), the cells by likeness and
	 * then by position ({@link #pairs}), so a column inserted or deleted is marked in its place; a cell left over is
	 * inserted or deleted whole, which the redline writes as w:cellIns or w:cellDel.  Each paired cell of a row that
	 * records (record) records its older properties, and one beside deleted cells stands spanning their columns less, as accepting the
	 * changes gives it their columns (Word's rule): so accepting two cells merged gives the newer's merged cell.  Where
	 * it can't span less (a column deleted), the redline's grid keeps the deleted column (diffx2wml), and accepting
	 * leaves the cell spanning it, as Word's own accepting does.
	 */
	private static void diffCells(List<Sequence> newer, List<Sequence> older, LegacyDiffOutput formatter, boolean record) {
		List<Integer> ni = cells(newer), oi = cells(older);
		List<int[]> pairs = new ArrayList<int[]>();
		boolean asMany = ni.size() == oi.size();
		if (asMany) {
			for (int k = 0; k < ni.size(); k++) pairs.add(new int[] { ni.get(k), oi.get(k) });
		} else {
			pairs = pairs(newer, older, CELL);
		}
		int[] absorbs = new int[pairs.size()];
		long[] widths = new long[pairs.size()];
		if (!asMany && !pairs.isEmpty()) {
			// each deleted cell is taken by the paired cell before it in the redline, else the first one
			int k = 0;
			for (int j : oi) {
				while (k < pairs.size() && pairs.get(k)[1] < j) k++;
				if (k < pairs.size() && pairs.get(k)[1] == j) continue; // paired
				int taker = Math.max(0, k - 1);
				absorbs[taker] += span(older.get(j));
				long w = width(older.get(j));
				widths[taker] = w < 0 || widths[taker] < 0 ? -1 : widths[taker] + w;
			}
			for (int t = 0; t < pairs.size(); t++) {
				if (span(newer.get(pairs.get(t)[0])) - absorbs[t] < 1) { absorbs[t] = 0; widths[t] = 0; }
			}
		}
		int i0 = 0, j0 = 0;
		for (int t = 0; t < pairs.size(); t++) {
			int i = pairs.get(t)[0], j = pairs.get(t)[1];
			diffChildren(newer.subList(i0, i), older.subList(j0, j), formatter);
			Sequence n = newer.get(i), o = older.get(j);
			if (n.equals(o) && !record) {
				formatTokens(n.tokens(), formatter);
			} else {
				diffElement(n, o, formatter, record, absorbs[t], widths[t]);
			}
			i0 = i + 1;
			j0 = j + 1;
		}
		diffChildren(newer.subList(i0, newer.size()), older.subList(j0, older.size()), formatter);
	}

	/** The indexes of the w:tc among a row's children */
	private static List<Integer> cells(List<Sequence> children) {
		List<Integer> out = new ArrayList<Integer>();
		for (int i = 0; i < children.size(); i++) {
			if (isW(children.get(i), "tc")) out.add(i);
		}
		return out;
	}

	/** Properties a table, row or cell holds first, which {@link #diffElement} writes as the newer's */
	private static final java.util.Set<String> PROPERTIES = new java.util.HashSet<String>(
			java.util.Arrays.asList("tblPr", "tblGrid", "tblPrEx", "trPr", "tcPr"));

	/**
	 * These children's properties (true), or the others (false), each in order.  A table's properties may follow range
	 * markup (a bookmark); written first, they stand where the schema allows them, the range markup after w:tblGrid.
	 */
	private static List<Sequence> properties(List<Sequence> children, boolean wanted) {
		List<Sequence> out = new ArrayList<Sequence>();
		for (Sequence child : children) {
			if (isW(child, PROPERTIES) == wanted) out.add(child);
		}
		return out;
	}

	/**
	 * Two lists of sibling items (a paired table's or cell's children): aligned by an LCS on their content as the
	 * body's children are, items in both written as they are, and each changed range planned and written
	 * ({@link #plan}).
	 */
	static void diffChildren(List<Sequence> newer, List<Sequence> older, LegacyDiffOutput formatter) {
		diffChildren(newer, older, formatter, false, false, false);
	}

	/**
	 * @param recordRows whether paired rows record their older properties (a table whose grid's columns change)
	 * @param blocks whether these are a cell's content: its paragraphs are paired, and its last paragraph mark kept
	 *        ({@link #lastMark})
	 */
	private static void diffChildren(List<Sequence> newer, List<Sequence> older, LegacyDiffOutput formatter,
			boolean recordRows, boolean blocks, boolean cuts) {
		for (Op op : planned(newer, older, recordRows, blocks, cuts, formatter.settings)) write(op, formatter);
	}

	/** The index after an element's start tag and its attributes (DOMLoader gives them first, then the children) */
	private static int attributesEnd(Sequence element) {
		int i = 1;
		while (i < element.size() && element.getToken(i).getType() == XMLTokenType.ATTRIBUTE) i++;
		return i;
	}

	private static boolean holds(Sequence sequence, int from, int to, XMLToken token) {
		for (int i = from; i < to; i++) {
			if (sequence.getToken(i).equals(token)) return true;
		}
		return false;
	}

	/**
	 * A table's, row's or cell's children, from the given index to its end tag: each child element's tokens, or a
	 * single token (a comment); whitespace between them, which a table, row or cell can't hold, left out.
	 */
	static List<Sequence> children(Sequence element, int from) {
		List<Sequence> out = new ArrayList<Sequence>();
		List<XMLToken> tokens = element.tokens();
		int end = tokens.size() - 1; // the element's end tag
		int i = from;
		while (i < end) {
			int start = i, depth = 0;
			do {
				XMLTokenType type = tokens.get(i).getType();
				if (type == XMLTokenType.START_ELEMENT) depth++;
				else if (type == XMLTokenType.END_ELEMENT) depth--;
				i++;
			} while (depth > 0 && i < end);
			if (i - start == 1 && tokens.get(start).getType() == XMLTokenType.TEXT && tokens.get(start).isWhitespace()) {
				continue;
			}
			out.add(new Sequence(tokens.subList(start, i), element.getNamespaces()));
		}
		return out;
	}

	/** Whether these tokens are a WordprocessingML element of this local name */
	private static boolean isW(Sequence item, String name) {
		return isW(item, java.util.Collections.singleton(name));
	}

	private static boolean isW(Sequence item, java.util.Set<String> names) {
		if (item.size() == 0) return false;
		XMLToken first = item.getToken(0);
		return first.getType() == XMLTokenType.START_ELEMENT && W_NS.equals(first.getNamespaceURI())
				&& names.contains(localName(first));
	}

	/** The elements a changed range pairs and diffs inside: w:tbl and w:tr (a paired row's cells: {@link #diffCells}) */
	private static final java.util.Set<String> PAIRED = new java.util.HashSet<String>(java.util.Arrays.asList("tbl", "tr"));

	/** The local name of the table or row whose tokens these are, or null if they are something else */
	static String pairedKind(Sequence item) {
		return isW(item, PAIRED) ? localName(item.getToken(0)) : null;
	}

	private static final java.util.Set<String> ROW_OR_CELL = new java.util.HashSet<String>(java.util.Arrays.asList("tr", "tc"));

	/** Whether these items hold a row, or a cell (a cell left over in a row whose cell count changed) */
	private static boolean holdsRow(List<Sequence> items) {
		for (Sequence item : items) {
			if (isW(item, ROW_OR_CELL)) return true;
		}
		return false;
	}

	private static boolean allPairable(List<Sequence> items) {
		for (Sequence item : items) {
			if (pairedKind(item) == null) return false;
		}
		return true;
	}

	/** The elements whose children are block-level content: their paragraphs are paired, and their last mark kept */
	private static final java.util.Set<String> BLOCK_CONTAINERS = new java.util.HashSet<String>(java.util.Arrays.asList("body", "sdtContent", "tc"));

	/** Whether the body (or control) has a table among its children */
	private static boolean hasTable(Node node) {
		for (Node c = node.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c.getNodeType() == Node.ELEMENT_NODE && W_NS.equals(c.getNamespaceURI()) && "tbl".equals(c.getLocalName())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Above this many candidate pairs (newer items times older), a range's items are first anchored by an LCS on
	 * their words ({@link #pairs}); below it, all are weighed.
	 */
	static long mostCandidates = 16000000L; // not final: tests set it low, to take the anchored route

	/**
	 * Two tables, rows or cells at least this alike ({@link Bag#similarity}) are paired first, as anchors: Word's
	 * threshold for paragraphs as first measured (CR-096 section 3.2).  Between anchors, items are paired as Word pairs
	 * rows, with no threshold ({@link #pairs}).  Paragraphs and block controls are measured as Word measures them
	 * ({@link Bag#anchored}, section 3.4).
	 */
	static final double ANCHOR_SIMILARITY = 0.15;

	/**
	 * Whether these two may be paired at all: of one kind; and two rows only with as many cells where either has a
	 * cell inside something else (a content control, custom XML), whose cells {@link #diffCells} doesn't align.
	 */
	private static boolean compatible(Bag a, Bag b) {
		if (!a.kind.equals(b.kind)) return false;
		return !"tr".equals(a.kind) || (!a.wrapped && !b.wrapped) || a.cells == b.cells;
	}

	/**
	 * Whether these two are alike enough to be an anchor ({@link Bag#anchored}): two paragraphs or block controls by
	 * Word's measure; tables, rows and cells at least {@link #ANCHOR_SIMILARITY} of their words in common.  Both are
	 * tested in whole numbers, so that a pair exactly at a threshold is one whatever a division rounds to.
	 */
	private static boolean anchor(Bag a, Bag b) {
		return compatible(a, b) && a.anchored(b) >= 0;
	}

	/**
	 * The pairs of a changed range's tables or rows (or a row's cells), each {newer index, older index}, increasing in
	 * both, as Word pairs them (CR-096 section 3.3).  First the anchors: an ordered alignment maximising the sum of the
	 * similarities of pairs at least {@link #ANCHOR_SIMILARITY} alike, so that a row inserted beside an edited one is
	 * inserted whole and the edited one paired.  Then, in each stretch between anchors, as many pairs as there can be
	 * (Word pairs every row of two tables with as many rows, even rows with nothing in common), the likelier first (a
	 * row keeping 2 of its 20 words is paired, a new row beside it inserted), then by position, first with first; only
	 * the items one side has more of are left unpaired.  Tables, in a body or a cell, are paired between anchors only
	 * where they stand in the same place in the stretch (as many items from its start, or from its end): every table
	 * Word was seen to pair with nothing in common stood between the same neighbours, and two tables far apart in one
	 * stretch, paired, would split it, the paragraphs before one written against nothing.
	 *
	 * @param kinds the local names of the elements paired (w:tbl and w:tr, or w:tc); other items are left aside
	 */
	static List<int[]> pairs(List<Sequence> newer, List<Sequence> older, java.util.Set<String> kinds) {
		return pairs(newer, older, kinds, false);
	}

	/**
	 * The fewest words of a paragraph which is paired with another as its first or last whole sentences
	 * ({@link Bag#sentences}).  Word pairs a first sentence of two words (CR-096 section 3.11).  PROVISIONAL: a
	 * sentence of one word is unmeasured.
	 */
	static final int SENTENCE_WORDS = 2;

	/**
	 * What a pair by whole sentences weighs at least, among a range's candidate pairs: the upper end of the band
	 * (2/15 to 15%) in which Word was seen to take the pair by sentences over a pair by the measure.  PROVISIONAL:
	 * one case.
	 */
	static final double SENTENCE_PAIR = 0.15;

	/**
	 * @param anchorsOnly whether only the anchors are pairs, as Word pairs paragraphs (CR-096 sections 3.2 and 3.4):
	 *        two not alike enough to be an anchor ({@link #anchor}) are not paired, however many are left over
	 */
	static List<int[]> pairs(List<Sequence> newer, List<Sequence> older, java.util.Set<String> kinds, boolean anchorsOnly) {
		return pairs(newer, older, kinds, anchorsOnly, false);
	}

	/** @param cuts whether a paragraph is paired with one which is its first or last whole sentences ({@link Bag#sentences}) */
	static List<int[]> pairs(List<Sequence> newer, List<Sequence> older, java.util.Set<String> kinds, boolean anchorsOnly, boolean cuts) {
		return pairs(newer, older, kinds, anchorsOnly, cuts, false);
	}

	/**
	 * @param after whether what stands directly before the two lists is unchanged: where it is, their first items can
	 *        be a pair which needs an unchanged paragraph before it ({@link Bag#before})
	 */
	static List<int[]> pairs(List<Sequence> newer, List<Sequence> older, java.util.Set<String> kinds, boolean anchorsOnly, boolean cuts, boolean after) {
		return pairs(newer, older, kinds, anchorsOnly, cuts, after, java.util.Collections.<Sequence>emptySet());
	}

	/** @param reserved items which are no pair with anything here (by identity): paragraphs moved ({@link #reserve}) */
	static List<int[]> pairs(List<Sequence> newer, List<Sequence> older, java.util.Set<String> kinds, boolean anchorsOnly, boolean cuts, boolean after,
			java.util.Set<Sequence> reserved) {
		java.util.Map<String, Integer> words = new java.util.HashMap<String, Integer>();
		List<Integer> ni = new ArrayList<Integer>(), oi = new ArrayList<Integer>();
		List<Bag> nb = new ArrayList<Bag>(), ob = new ArrayList<Bag>();
		for (int i = 0; i < newer.size(); i++) {
			String kind = reserved.contains(newer.get(i)) ? null : kindOf(newer.get(i), kinds);
			if (kind == null) continue;
			Bag bag = new Bag(kind, newer.get(i), words);
			bag.side = cuts ? 1 : 0;
			bag.before = i > 0 ? newer.get(i - 1) : after ? Bag.UNCHANGED : null;
			ni.add(i);
			nb.add(bag);
		}
		for (int j = 0; j < older.size(); j++) {
			String kind = reserved.contains(older.get(j)) ? null : kindOf(older.get(j), kinds);
			if (kind == null) continue;
			Bag bag = new Bag(kind, older.get(j), words);
			bag.side = cuts ? -1 : 0;
			bag.before = j > 0 ? older.get(j - 1) : after ? Bag.UNCHANGED : null;
			oi.add(j);
			ob.add(bag);
		}
		List<int[]> out = new ArrayList<int[]>();
		if (ni.isEmpty() || oi.isEmpty()) return out;
		List<int[]> anchors = align(nb, ob);
		int b0 = 0, c0 = 0, item0 = 0, olderItem0 = 0;
		for (int k = 0; k <= anchors.size(); k++) {
			boolean last = k == anchors.size();
			int b1 = last ? nb.size() : anchors.get(k)[0], c1 = last ? ob.size() : anchors.get(k)[1];
			int item1 = last ? newer.size() : ni.get(b1), olderItem1 = last ? older.size() : oi.get(c1);
			if (!anchorsOnly) {
				for (int[] pair : between(nb.subList(b0, b1), ob.subList(c0, c1), ni.subList(b0, b1), oi.subList(c0, c1),
						item0, item1, olderItem0, olderItem1)) {
					out.add(new int[] { ni.get(b0 + pair[0]), oi.get(c0 + pair[1]) });
				}
			}
			if (!last) {
				out.add(new int[] { item1, olderItem1 });
				b0 = b1 + 1;
				c0 = c1 + 1;
				item0 = item1 + 1;
				olderItem0 = olderItem1 + 1;
			}
		}
		return out;
	}

	static List<int[]> pairs(List<Sequence> newer, List<Sequence> older) {
		return pairs(newer, older, PAIRED);
	}

	/** The local name of the element these tokens are, if it is one of these WordprocessingML kinds; else null */
	private static String kindOf(Sequence item, java.util.Set<String> kinds) {
		return isW(item, kinds) ? localName(item.getToken(0)) : null;
	}

	/**
	 * The pairs (indexes into these lists) of a stretch between anchors: tables where they stand in the same place
	 * (their items' indexes, the stretch from item0 or olderItem0 to item1 or olderItem1 exclusive), the first of each
	 * side as far from its start, and the last as far from its end; rows and cells as many as can be, the likelier first, then by position ({@link #weigh}), or, a stretch too
	 * large to weigh, by position.
	 */
	private static List<int[]> between(List<Bag> nb, List<Bag> ob, List<Integer> ni, List<Integer> oi, int item0,
			int item1, int olderItem0, int olderItem1) {
		List<int[]> out = new ArrayList<int[]>();
		if (nb.isEmpty() || ob.isEmpty()) return out;
		if ("tbl".equals(nb.get(0).kind)) {
			// the first tables while they stand as far from the stretch's start, then the last while as far from its end
			int m = nb.size(), n = ob.size(), k = 0;
			while (k < Math.min(m, n) && compatible(nb.get(k), ob.get(k))
					&& ni.get(k) - item0 == oi.get(k) - olderItem0) {
				out.add(new int[] { k, k });
				k++;
			}
			List<int[]> tail = new ArrayList<int[]>();
			for (int e = 1; m - e >= k && n - e >= k; e++) {
				int a = m - e, b = n - e;
				if (!compatible(nb.get(a), ob.get(b)) || item1 - ni.get(a) != olderItem1 - oi.get(b)) break;
				tail.add(0, new int[] { a, b });
			}
			out.addAll(tail);
			return out;
		}
		if ((long) nb.size() * ob.size() <= mostCandidates) return weigh(nb, ob, true);
		for (int k = 0; k < Math.min(nb.size(), ob.size()) && compatible(nb.get(k), ob.get(k)); k++) {
			out.add(new int[] { k, k });
		}
		return out;
	}

	/**
	 * The anchors of two lists of tables, rows or cells (indexes into them), by {@link #weigh}; or, above
	 * {@link #mostCandidates}, first by an LCS on their words (items whose words are the same, in order), each stretch
	 * between those then weighed, where it is not still too large.
	 */
	private static List<int[]> align(List<Bag> nb, List<Bag> ob) {
		if ((long) nb.size() * ob.size() <= mostCandidates) return weigh(nb, ob, false);
		List<int[]> out = new ArrayList<int[]>();
		RangeDifference[] rd = RangeDifferencer.findDifferences(new BagComparator(nb), new BagComparator(ob));
		int i = 0, j = 0;
		for (RangeDifference d : rd) {
			for (; i < d.leftStart(); i++, j++) { // the same words
				if (anchor(nb.get(i), ob.get(j))) out.add(new int[] { i, j });
			}
			List<Bag> sn = nb.subList(d.leftStart(), d.leftEnd()), so = ob.subList(d.rightStart(), d.rightEnd());
			if ((long) sn.size() * so.size() <= mostCandidates) {
				for (int[] pair : weigh(sn, so, false)) out.add(new int[] { d.leftStart() + pair[0], d.rightStart() + pair[1] });
			}
			i = d.leftEnd();
			j = d.rightEnd();
		}
		for (; i < nb.size() && j < ob.size(); i++, j++) {
			if (anchor(nb.get(i), ob.get(j))) out.add(new int[] { i, j });
		}
		return out;
	}

	/**
	 * An ordered pairing: for anchors, the pairs at least {@link #ANCHOR_SIMILARITY} alike maximising the sum of their
	 * similarities; or (as many as can be) the most pairs of {@link #compatible} items, of those the greatest sum of
	 * similarities.  score(i, j), the best pairing newer i.. with older j.., kept a row at a time; the choice made at
	 * each (0 leave newer i, 1 leave older j, 2 pair them; a pair preferred on a tie, so that of equals the first
	 * pairs, first with first) kept whole for the walk.
	 */
	private static List<int[]> weigh(List<Bag> nb, List<Bag> ob, boolean asManyAsCanBe) {
		int m = nb.size(), n = ob.size();
		double each = asManyAsCanBe ? Math.min(m, n) + 1 : 0; // a pair outweighs any sum of similarities
		byte[][] choice = new byte[m][n];
		double[] below = new double[n + 1], here = new double[n + 1];
		for (int i = m - 1; i >= 0; i--) {
			here[n] = 0;
			for (int j = n - 1; j >= 0; j--) {
				double best = below[j];
				byte c = 0;
				if (here[j + 1] > best) { best = here[j + 1]; c = 1; }
				Bag a = nb.get(i), b = ob.get(j);
				double alike = !compatible(a, b) ? -1 : asManyAsCanBe ? a.similarity(b) : a.anchored(b);
				if (alike >= 0) {
					double s = below[j + 1] + each + alike;
					if (s >= best) { best = s; c = 2; }
				}
				here[j] = best;
				choice[i][j] = c;
			}
			double[] t = below; below = here; here = t;
		}
		List<int[]> out = new ArrayList<int[]>();
		int i = 0, j = 0;
		while (i < m && j < n) {
			if (choice[i][j] == 2) { out.add(new int[] { i, j }); i++; j++; }
			else if (choice[i][j] == 0) i++;
			else j++;
		}
		return out;
	}

	/**
	 * A table's, row's or cell's words (its non-whitespace text tokens) as sorted ids, and its other tokens likewise
	 * when needed; for a row, its number of cells, and whether a cell of it is inside something else (a content control).
	 */
	static final class Bag {
		final String kind;
		final int cells;
		final boolean wrapped;
		private final int[] words;
		private int[] structure; // made when first wanted
		private final Sequence item;
		private final java.util.Map<String, Integer> dictionary;
		private final int hash;
		/** which document's it is, where a cut paragraph is paired (not in a cell): 1 the newer's, -1 the older's; else 0 */
		int side = 0;
		/** what stands before the first item of a stretch which follows an unchanged item */
		static final Object UNCHANGED = new Object();
		/**
		 * the item directly before it among its siblings, or {@link #UNCHANGED} (a stretch's first item, where what
		 * stands before the stretch is unchanged); null for none, or where no pair depends on it
		 */
		Object before;
		private String label; // the typed label it starts with ("" for none), made when first wanted
		private int wordTokens; // its tokens which are words (letters and digits)
		private boolean otherScript; // whether any of them is not Han or kana
		private String plain; // a paragraph's text, made when first wanted
		/** a paragraph or a block control, measured as Word measures two paragraphs ({@link #anchored}) */
		private final boolean text;
		private int[] sequence, lengths; // its text's tokens in order, and each one's characters
		private long[] weighed; // the tokens sorted, each with its characters
		private int characters; // all its tokens' characters

		/** White space as diffx's word tokenizer has it: a table's, row's or cell's words are the text between it */
		private static final java.util.regex.Pattern WHITE_SPACE = java.util.regex.Pattern.compile("\\s+");

		/**
		 * The share two paragraphs written in Han and kana alone must have in common to be a pair: 2/37 of the longer
		 * (1/18.5), where other text needs 2/15 ({@link #anchored}).  PROVISIONAL (CR-096 5c, R17).  A run of Han, of
		 * hiragana or of katakana is one token in this measure as in the diff ({@link WordTokens}), so two sentences
		 * with one character changed share only their full stop: Word pairs them where that one character is 1/18 or
		 * more of the longer paragraph, and writes them whole at 1/19 or less (rounds 2, 11 and 12: runs of 10 to 24
		 * characters, Han and hiragana, real text and random).  One case is against it, a 19-character run paired at
		 * 1/20, and the cause of the difference from 2/15 is not known.  (Phase 5 counted Han and kana by the
		 * character, which paired every sentence Word writes whole.)
		 */
		static final int HAN_KANA_DENOMINATOR = 37;

		/** Whether a letter is Han or kana (the prolonged sound mark, which Unicode gives no script, among them) */
		private static boolean hanOrKana(int cp) {
			if (WordTokens.prolongs(cp)) return true;
			Character.UnicodeScript script = Character.UnicodeScript.of(cp);
			return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
					|| script == Character.UnicodeScript.KATAKANA;
		}

		/**
		 * A paragraph's tokens, as Word's measure has them (CR-096 section 3.4): each run of letters and digits, and
		 * each other character which isn't a space, a token of its own (a comma, a full stop, a bracket).  (The text
		 * comes token by token, so a run of Han or of kana, and a Thai word, is a token here as it is in the diff.)
		 */
		private static void addTokens(String text, List<String> keys) {
			int start = -1;
			for (int i = 0; i < text.length(); ) {
				int cp = text.codePointAt(i);
				int next = i + Character.charCount(cp);
				if (Character.isLetterOrDigit(cp)) {
					if (start < 0) start = i;
				} else {
					if (start >= 0) keys.add(text.substring(start, i));
					start = -1;
					if (!Character.isWhitespace(cp) && !Character.isSpaceChar(cp)) keys.add(text.substring(i, next));
				}
				i = next;
			}
			if (start >= 0) keys.add(text.substring(start));
		}

		Bag(String kind, Sequence item, java.util.Map<String, Integer> dictionary) {
			this.kind = kind;
			this.item = item;
			this.dictionary = dictionary;
			List<String> keys = new ArrayList<String>();
			int depth = 0, c = 0;
			boolean inCell = false, w = false;
			text = "p".equals(kind) || "sdt".equals(kind);
			StringBuilder run = new StringBuilder();
			for (XMLToken token : item.tokens()) {
				XMLTokenType type = token.getType();
				if (type == XMLTokenType.TEXT) {
					if (text) {
						if (!token.isWhitespace()) addTokens(token.getValue(), keys);
					} else {
						run.append(token.getValue()); // a text node's tokens: its words are cut below, as diffx cut them
					}
					continue;
				}
				if (run.length() > 0) {
					for (String word : WHITE_SPACE.split(run)) {
						if (word.length() > 0) keys.add(word);
					}
					run.setLength(0);
				}
				if (type == XMLTokenType.START_ELEMENT) {
					boolean tc = W_NS.equals(token.getNamespaceURI()) && "tc".equals(localName(token));
					if (depth == 1) {
						inCell = tc;
						if (tc) c++;
					} else if (depth > 1 && tc && !inCell) {
						w = true;
					}
					depth++;
				} else if (type == XMLTokenType.END_ELEMENT) {
					depth--;
				}
			}
			cells = "tr".equals(kind) ? c : 0;
			wrapped = "tr".equals(kind) && w;
			if (text) {
				int n = keys.size();
				sequence = new int[n];
				lengths = new int[n];
				weighed = new long[n];
				for (int k = 0; k < n; k++) {
					String key = keys.get(k);
					Integer id = dictionary.get("t" + key);
					if (id == null) {
						id = dictionary.size();
						dictionary.put("t" + key, id);
					}
					sequence[k] = id;
					if (Character.isLetterOrDigit(key.codePointAt(0))) {
						wordTokens++;
						if (!hanOrKana(key.codePointAt(0))) otherScript = true;
					}
					lengths[k] = key.codePointCount(0, key.length());
					weighed[k] = ((long) id << 24) | Math.min(lengths[k], 0xFFFFFF);
					characters += lengths[k];
				}
				java.util.Arrays.sort(weighed);
				words = sequence.clone();
				java.util.Arrays.sort(words);
			} else {
				words = ids(keys, "t");
			}
			hash = java.util.Arrays.hashCode(words);
		}

		/**
		 * What a pair of two paragraphs with no text weighs, at most: all the pairs of a range weighed whole (as many
		 * as {@link #mostCandidates}' square root, 4,000) weigh less than one pair sharing text (2/15 at least).
		 */
		private static final double EMPTY_PAIR = 1e-6;

		/**
		 * How alike the two are, if they are alike enough to be paired first (an anchor); else -1.
		 * <p>
		 * Two paragraphs, or two block controls, as Word pairs paragraphs (CR-096 section 3.4): the tokens they have
		 * in common, in order (a longest common subsequence, each token weighed by its characters), over the longer
		 * one's characters; a pair needs 2/15 of them (13.3%: Word didn't pair at 31 characters of 241, and paired at
		 * 25 of 181), tested in whole numbers.  So a share of the longer, not of both (40 words against 10 pair from 6
		 * shared); words in another order don't count; a repeated word counts each time; and punctuation counts, a
		 * full stop one character against a word's six.  The bag of tokens in common is never less than those in
		 * order, so two below the threshold by the bag are not measured in order.  Two with no text (empty paragraphs)
		 * are compared by their markup, and weigh next to nothing ({@link #EMPTY_PAIR}): however many of them a pair
		 * sharing text crosses, they never take its place (older P and two empty paragraphs, newer two empty
		 * paragraphs and P edited: Word pairs P, section 3.5).  One with text and one without are not paired.
		 * <p>
		 * Tables, rows and cells: {@link #alike} and {@link #similarity}, as they were (CR-096 section 3.3).
		 */
		double anchored(Bag other) {
			if (!text || !other.text) return alike(other) ? similarity(other) : -1;
			boolean sided = side != 0 && other.side == -side;
			if (sided) {
				// (the first sentences only directly after an unchanged paragraph: CR-096 5d)
				int part = sentences(other, false);
				if (part == 1 && !afterTheSame(other)) part = sentences(other, true);
				if (part != 0) {
					// (At least SENTENCE_PAIR, so that it is taken before a pair just over the measure's threshold; and
					// the first sentences a little before the last, where a paragraph could be either.)
					double share = (double) Math.min(characters, other.characters) / Math.max(characters, other.characters);
					return Math.max(share, SENTENCE_PAIR) + (part == 1 ? 1e-9 : 0);
				}
			}
			boolean mine = characters > 0, theirs = other.characters > 0;
			if (mine != theirs) return -1;
			if (!mine) return atLeast(structure(), other.structure()) ? dice(structure(), other.structure()) * EMPTY_PAIR : -1;
			long longer = Math.max(characters, other.characters);
			int denominator = wordTokens > 0 && other.wordTokens > 0 && !otherScript && !other.otherScript ? HAN_KANA_DENOMINATOR : 15;
			long common = denominator * bagInCommon(other) < 2 * longer ? 0 : inOrder(other);
			if (denominator * common >= 2 * longer) return (double) common / longer;
			// The same typed label, directly after an unchanged paragraph (CR-096 5d, R20): a pair, whatever follows
			// the label.  It weighs what a pair by whole sentences weighs at least.
			if (sided && label() != null && label().equals(other.label()) && afterTheSame(other)) return SENTENCE_PAIR;
			return -1;
		}

		/**
		 * Whether what stands directly before each of the two is the same: the two are the first of a stretch which
		 * follows an unchanged item, or the items before them are equal.  (Whether those are a pair is known only
		 * once the pairing is made: {@link Docx4jDriver#byWhatIsBefore}.)
		 */
		private boolean afterTheSame(Bag other) {
			if (before == null || other.before == null) return false;
			if (before == UNCHANGED || other.before == UNCHANGED) return before == other.before;
			return before.equals(other.before);
		}

		/** The typed label this paragraph starts with ({@link Docx4jDriver#label}), or null */
		String label() {
			if (label == null) {
				String found = "p".equals(kind) ? Docx4jDriver.label(item) : null;
				label = found == null ? "" : found;
			}
			return label.length() == 0 ? null : label;
		}

		/**
		 * Whether the rests of two paragraphs starting with the same typed label are a pair of their own: by the
		 * measure, 2/15 of the longer rest in common, in order; or one the other's first or last whole sentences.
		 * (The label is the bag's first two tokens: its number or letter, and its full stop.)
		 */
		boolean restAlike(Bag other) {
			int n = sequence.length, m = other.sequence.length;
			if (n < 2 || m < 2) return true; // (never: both start with the label)
			long mine = characters - lengths[0] - lengths[1], theirs = other.characters - other.lengths[0] - other.lengths[1];
			if (mine == 0 && theirs == 0) return true;
			if (mine == 0 || theirs == 0) return false;
			long common = inOrder(2, n, other, 2, m, false)[n - 2];
			if (15 * common >= 2 * Math.max(mine, theirs)) return true;
			if (!plain().startsWith(label()) || !other.plain().startsWith(label())) return false;
			String rest = plain().substring(label().length()).trim(), otherRest = other.plain().substring(label().length()).trim();
			boolean less = rest.length() <= otherRest.length();
			return part(less ? rest : otherRest, less ? otherRest : rest, (less ? wordTokens : other.wordTokens) - 1, false) != 0;
		}

		/** A paragraph's text: that of its text tokens, in order, without the white space at its two ends */
		private String plain() {
			if (plain == null) {
				plain = Docx4jDriver.plain(item);
			}
			return plain;
		}

		private static boolean endsSentence(char c) {
			return Sentences.ends(c); // (one reading of a sentence's end for cuts and for moves, CR-096 phase 6)
		}

		/**
		 * Whether one of these two body paragraphs is the other's first whole sentence or sentences (1), or its last
		 * (2); else 0.  Word pairs such two however little of the longer the shorter is, keeps the sentences and
		 * deletes the rest (a paragraph cut to them) or inserts it (one extended from them); by the measure alone they
		 * are no pair below 2/15 (CR-096 5c, R15 as revised; sections 3.10 and 3.11).  A sentence ends at a full stop,
		 * an exclamation mark or a question mark (or their ideographic and full-width forms) before white space or
		 * the paragraph's end.  So not a paragraph cut in the middle of a sentence, nor one cut to a sentence from its
		 * middle, nor to a word or words with no stop: Word writes those whole.  The shorter has at least
		 * {@link #SENTENCE_WORDS} words.  Not in a cell (the two bags' sides are then unknown), where Word writes the
		 * cut whole.
		 * <p>
		 * The first sentences are a pair only directly after an unchanged paragraph (CR-096 5d, section 3.12;
		 * {@link #afterTheSame}, {@link Docx4jDriver#byWhatIsBefore}); the last, whatever stands before.
		 * <p>
		 * A typed list number alone ("2.  ") extended by a sentence is no pair by this rule (the two-word minimum
		 * keeps it out): it is one by its label ({@link Docx4jDriver#label}).  Unmeasured: a section number alone
		 * ("9.9."), which is two words and a full stop, so a first sentence here.
		 */
		int sentences(Bag other) {
			return sentences(other, false);
		}

		/**
		 * @param lastOnly whether the first sentences are no pair here (CR-096 5d, section 3.12): Word pairs a paragraph
		 *        with its first whole sentences only directly after an unchanged paragraph, and with its last whatever
		 *        stands before
		 */
		int sentences(Bag other, boolean lastOnly) {
			if (!"p".equals(kind) || !"p".equals(other.kind)) return 0;
			Bag less = plain().length() <= other.plain().length() ? this : other;
			return part(less.plain(), (less == this ? other : this).plain(), less.wordTokens, lastOnly);
		}

		/** Whether a text of so many words is the first whole sentences of another (1), or its last (2); else 0 */
		private static int part(String part, String all, int words, boolean lastOnly) {
			int n = part.length();
			if (n == 0 || n >= all.length() || words < SENTENCE_WORDS || !endsSentence(part.charAt(n - 1))) return 0;
			if (!lastOnly && all.startsWith(part) && Character.isWhitespace(all.charAt(n))) return 1;
			if (all.endsWith(part)) {
				int before = all.length() - n - 1;
				if (!Character.isWhitespace(all.charAt(before))) return 0;
				while (before >= 0 && Character.isWhitespace(all.charAt(before))) before--;
				if (before >= 0 && endsSentence(all.charAt(before))) return 2;
			}
			return 0;
		}

		/** The characters of the tokens the two have in common, in whatever order: never less than those in order */
		private long bagInCommon(Bag other) {
			long bag = 0;
			for (int i = 0, j = 0; i < weighed.length && j < other.weighed.length; ) {
				if (weighed[i] == other.weighed[j]) { bag += weighed[i] & 0xFFFFFF; i++; j++; }
				else if (weighed[i] < other.weighed[j]) i++;
				else j++;
			}
			return bag;
		}

		/**
		 * What each stretch of this one's tokens, from a to b, has in common with all of the other, in order (the
		 * characters of the heaviest common subsequence): at k, the first k tokens of the stretch; or, from its end,
		 * the last k.
		 */
		private long[] inOrder(int a, int b, Bag other, boolean fromEnd) {
			return inOrder(a, b, other, 0, other.sequence.length, fromEnd);
		}

		/** As {@link #inOrder(int, int, Bag, boolean)}, against the other's tokens from oa to ob only */
		private long[] inOrder(int a, int b, Bag other, int oa, int ob, boolean fromEnd) {
			int length = b - a, n = ob - oa;
			long[] out = new long[length + 1], above = new long[n + 1], here = new long[n + 1];
			for (int k = 1; k <= length; k++) {
				int at = fromEnd ? b - k : a + k - 1, token = sequence[at], weight = lengths[at];
				for (int j = 1; j <= n; j++) {
					here[j] = token == other.sequence[fromEnd ? ob - j : oa + j - 1] ? above[j - 1] + weight : Math.max(above[j], here[j - 1]);
				}
				out[k] = here[n];
				long[] t = above; above = here; here = t;
			}
			return out;
		}

		/** The characters of the tokens the two have in common, in order: the heaviest common subsequence */
		private long inOrder(Bag other) {
			// only tokens the other has too can be in common; those, where they stand in the same order in both, are it
			long inBoth = 0;
			for (int i = 0, j = 0; ; i++, j++) {
				while (i < sequence.length && java.util.Arrays.binarySearch(other.words, sequence[i]) < 0) i++;
				while (j < other.sequence.length && java.util.Arrays.binarySearch(words, other.sequence[j]) < 0) j++;
				boolean end = i == sequence.length, otherEnd = j == other.sequence.length;
				if (end && otherEnd) return inBoth;
				if (end || otherEnd || sequence[i] != other.sequence[j]) break;
				inBoth += lengths[i];
			}
			int[] a = new int[sequence.length], aw = new int[sequence.length];
			int m = 0;
			for (int k = 0; k < sequence.length; k++) {
				if (java.util.Arrays.binarySearch(other.words, sequence[k]) >= 0) { a[m] = sequence[k]; aw[m++] = lengths[k]; }
			}
			int[] b = new int[other.sequence.length];
			int n = 0;
			for (int k = 0; k < other.sequence.length; k++) {
				if (java.util.Arrays.binarySearch(words, other.sequence[k]) >= 0) b[n++] = other.sequence[k];
			}
			long[] above = new long[n + 1], here = new long[n + 1];
			for (int i = 1; i <= m; i++) {
				int token = a[i - 1];
				for (int j = 1; j <= n; j++) {
					here[j] = token == b[j - 1] ? above[j - 1] + aw[i - 1] : Math.max(above[j], here[j - 1]);
				}
				long[] t = above; above = here; here = t;
			}
			return above[n];
		}

		private int[] ids(List<String> keys, String space) {
			int[] ids = new int[keys.size()];
			for (int k = 0; k < ids.length; k++) {
				String key = space + keys.get(k);
				Integer id = dictionary.get(key);
				if (id == null) {
					id = dictionary.size();
					dictionary.put(key, id);
				}
				ids[k] = id;
			}
			java.util.Arrays.sort(ids);
			return ids;
		}

		/** The tokens other than text: element names, attributes */
		private int[] structure() {
			if (structure == null) {
				List<String> keys = new ArrayList<String>();
				for (XMLToken token : item.tokens()) {
					if (token.getType() != XMLTokenType.TEXT) {
						keys.add(token.getType() + " " + token.getNamespaceURI() + " " + token.getName() + " " + token.getValue());
					}
				}
				structure = ids(keys, "s");
			}
			return structure;
		}

		/**
		 * The share of the two in common (Dice: twice the tokens in common over both sides' tokens) of their words,
		 * where both have words; of their other tokens where neither has (two empty rows); and where one has words and
		 * the other none, 0: an empty row is paired with the row it was filled in as by position ({@link #between}),
		 * so only where no row sharing words is paired with it first.
		 */
		double similarity(Bag other) {
			boolean mine = words.length > 0, theirs = other.words.length > 0;
			if (mine && theirs) return dice(words, other.words);
			if (mine != theirs) return 0;
			return dice(structure(), other.structure());
		}

		/**
		 * Whether the two share at least {@link #ANCHOR_SIMILARITY} (0.15 = 3/20) of what {@link #similarity} compares:
		 * 2 x common / (both sides) >= 3/20, in whole numbers.
		 */
		boolean alike(Bag other) {
			boolean mine = words.length > 0, theirs = other.words.length > 0;
			if (mine && theirs) return atLeast(words, other.words);
			if (mine != theirs) return false;
			return atLeast(structure(), other.structure());
		}

		private static boolean atLeast(int[] a, int[] b) {
			return a.length + b.length == 0 || 40L * common(a, b) >= 3L * (a.length + b.length);
		}

		private static int common(int[] a, int[] b) {
			int common = 0;
			for (int i = 0, j = 0; i < a.length && j < b.length; ) {
				if (a[i] == b[j]) { common++; i++; j++; }
				else if (a[i] < b[j]) i++;
				else j++;
			}
			return common;
		}

		private static double dice(int[] a, int[] b) {
			if (a.length + b.length == 0) return 1;
			return 2.0 * common(a, b) / (a.length + b.length);
		}

		boolean sameWords(Bag other) {
			return hash == other.hash && kind.equals(other.kind) && java.util.Arrays.equals(words, other.words);
		}
	}

	/** Tables or rows compared by their words alone, for the anchors of a range too large to weigh whole */
	private static final class BagComparator implements org.eclipse.compare.rangedifferencer.IRangeComparator {
		private final List<Bag> bags;

		BagComparator(List<Bag> bags) {
			this.bags = bags;
		}

		@Override
		public int getRangeCount() {
			return bags.size();
		}

		@Override
		public boolean rangesEqual(int thisIndex, org.eclipse.compare.rangedifferencer.IRangeComparator other, int otherIndex) {
			return bags.get(thisIndex).sameWords(((BagComparator) other).bags.get(otherIndex));
		}

		@Override
		public boolean skipRangeComparison(int length, int maxLength, org.eclipse.compare.rangedifferencer.IRangeComparator other) {
			return false;
		}
	}

	public static void diff(Node xml1, Node xml2, Writer out) // swapped,
			throws DiffException, IOException {
		diff(xml1, xml2, out, CompareSettings.fromProperties());
	}

	/** @param settings what the comparison is set to do (CR-096 phase 6) */
	static void diff(Node xml1, Node xml2, Writer out, CompareSettings settings)
			throws DiffException, IOException {

		try {
			DiffConfig diffxConfig = legacyConfig();

			log.debug(xml1.getNodeName());
			log.debug(""+ xml1.getChildNodes().getLength());
			log.debug(xml2.getNodeName());
			log.debug(""+ xml2.getChildNodes().getLength());

			// Root nodes must be the same to do divide+conquer.
			// Even then, only do it if there
			// are more than 3 children.  (If there are 3 children
			// and the first and last are the same, then diffx slice
			// would detect that anyway).
			// A body (or control) holding a table on both sides takes the divide and conquer route, however few
			// its children, so that the tables are diffed inside (CR-096 phase 3).
			// Block-level content (a body's, a block control's, a cell's) always takes it, so that its paragraphs
			// are paired and its last paragraph mark kept, however few they are (CR-096 phase 4).
			final boolean blocks = xml1.getNodeName().equals(xml2.getNodeName())
					&& W_NS.equals(xml1.getNamespaceURI()) && BLOCK_CONTAINERS.contains(xml1.getLocalName());
			if (!xml1.getNodeName().equals(xml2.getNodeName())
				|| (!blocks
					&& (xml1.getChildNodes().getLength() <= 3)
					&& (xml2.getChildNodes().getLength() <= 3)
					&& !(hasTable(xml1) && hasTable(xml2)))) {
				// Don't bother with anything tricky
				// (In due course, could try doing it on their
				// children?)

				// .. just normal diffx
				log.debug("Skipping top level LCS");
				diff(xml1, xml2, out, diffxConfig);

				out.close();
				return;
			}

			// Divide and conquer

			DOMLoader loader = new DOMLoader();
			loader.setConfig(diffxConfig);

			log.debug("top level LCS - creating Sequences...");
			List<Sequence> leftES = new ArrayList<Sequence>();
			for (int i = 0 ; i < xml1.getChildNodes().getLength(); i++ ) {

				// A text node at this level is assumed to be pretty printing
				if (xml1.getChildNodes().item(i).getNodeType()!=3) {
					declareCommonNamespaces((Element)xml1.getChildNodes().item(i));
					leftES.add(load(loader, xml1.getChildNodes().item(i)));
				}
			}

			List<Sequence> rightES = new ArrayList<Sequence>();
			for (int i = 0 ; i < xml2.getChildNodes().getLength(); i++ ) {
				if (xml2.getChildNodes().item(i).getNodeType()!=3) {
					declareCommonNamespaces((Element)xml2.getChildNodes().item(i));
					rightES.add(load(loader, xml2.getChildNodes().item(i)));
				}
			}
			log.debug("top level LCS - determining top level LCS...");
			// (a mirrored comparison, CR-096 phase 7: the plan made of the two the other way round, then mirrored: planned)
			final boolean swapped = settings.mirrored();
			final boolean cuts = blocks && !"tc".equals(xml1.getLocalName());
			List<Op> ops = swapped ? plan(rightES, leftES, false, blocks, cuts, settings, true) : plan(leftES, rightES, false, blocks, cuts, settings, false);

			LegacyDiffOutput formatter = new LegacyDiffOutput(out, false);
			formatter.settings = settings;

			String rootNodeName = xml1.getNodeName();
			openResult(rootNodeName, out);

			int lastRange = -1;
			for (Op op : ops) lastRange = Math.max(lastRange, op.range);
			if (lastRange < 0) {
				log.debug("top level LCS done; there are no differences!");
				addComment("No differences", formatter);
				// Note that our hashcode acts like a canonicaliser
				// - attribute order doesn't matter.

				// So just feed the leftESC into the formatter and return
				for(Sequence es : leftES) {
					formatter.addNamespaces(es.getNamespaces());
					formatTokens(es.tokens(), formatter);
				}
				closeResult(rootNodeName, out);
				return;
			}

			log.debug("top level LCS done; now performing child actions ...");
			if (blocks) lastMark(ops, settings, swapped);
			if (swapped) ops = mirrored(ops);

			int tailFrom = 0; // the first step after the last changed range
			for (int k = 0; k < ops.size(); k++) {
				if (ops.get(k).range == lastRange) tailFrom = k + 1;
			}
			int open = -1; // the changed range being written
			boolean tail = false;
			for (int k = 0; k < ops.size(); k++) {
				Op op = ops.get(k);
				if (op.range != open) {
					if (open >= 0) addComment(".. Differencing done", formatter);
					if (op.range >= 0) addComment("Differencing", formatter);
					open = op.range;
				}
				if (op.range >= 0) {
					write(op, formatter);
				} else if (k >= tailFrom) {
					// Tail, if any, goes straight into output
					if (!tail) {
						addComment("Adding tail", formatter);
						tail = true;
					}
					write(op, formatter);
				} else if (op.step == Step.SAME) {
					// No change: this just goes straight into the output,
					// since it is the same on the left and the right.
					addComment("Adding same", formatter);
					write(op, formatter);
					addComment(".. Adding same done ", formatter);
				} else {
					write(op, formatter); // a paragraph in both documents whose mark the container's end changes
				}
			}
			if (open >= 0) addComment(".. Differencing done", formatter);
			if (!tail) addComment("Adding tail", formatter);
			// write out parent close element
			// .. hope all our formatter output is there $
			closeResult(rootNodeName, out);

		} catch (IndexOutOfBoundsException e) {
			throw new DiffException(e.getMessage(), e);
		}
	  }

	/**
	 * The diff operates on the top level children one by one, so each
	 * needs the common OOXML namespaces declared on it.
	 */
	private static void declareCommonNamespaces(Element e) {

		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:wpc", "http://schemas.microsoft.com/office/word/2010/wordprocessingCanvas" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:a", "http://schemas.openxmlformats.org/drawingml/2006/main");
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:a14", "http://schemas.microsoft.com/office/drawing/2010/main");
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:m", "http://schemas.openxmlformats.org/officeDocument/2006/math" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:mc", "http://schemas.openxmlformats.org/markup-compatibility/2006" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:o", "urn:schemas-microsoft-com:office:office" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:pic", "http://schemas.openxmlformats.org/drawingml/2006/picture");
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:r", "http://schemas.openxmlformats.org/officeDocument/2006/relationships" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:v", "urn:schemas-microsoft-com:vml" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:w", "http://schemas.openxmlformats.org/wordprocessingml/2006/main" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:w10", "urn:schemas-microsoft-com:office:word" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:w14", "http://schemas.microsoft.com/office/word/2010/wordml" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:w15", "http://schemas.microsoft.com/office/word/2012/wordml" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:wne", "http://schemas.microsoft.com/office/word/2006/wordml" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:wp", "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:wp14", "http://schemas.microsoft.com/office/word/2010/wordprocessingDrawing" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:wpg", "http://schemas.microsoft.com/office/word/2010/wordprocessingGroup" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:wpi", "http://schemas.microsoft.com/office/word/2010/wordprocessingInk" );
		e.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:wps", "http://schemas.microsoft.com/office/word/2010/wordprocessingShape" );
	}

	// <w:sdtContent
	//	<!-- Adding same -->
	//    >
	// ie dangerous to use writer directly!!
	// so do this...
	public static void addComment(String message, LegacyDiffOutput formatter ) {
		formatter.handle(Operator.MATCH, new XMLComment(message));
	}

	public static void openResult(String nodename,  Writer out) throws IOException {
		// In general, we need to avoid writing directly to Writer out...
		// since it can happen before formatter output gets there
		out.append("<" + nodename
				+ " xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""  // w: namespace
				+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
				+ " xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\""
				+ " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
				+ " xmlns:v=\"urn:schemas-microsoft-com:vml\""
				+ " xmlns:w10=\"urn:schemas-microsoft-com:office:word\""
				+ " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\"" // 	workaround for case where RHS only contains w14
				+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
				+ " xmlns:dfx=\"" + LegacyDiffOutput.BASE_NS_URI + "\""  // Add these, since the formatter only writes them on the first fragment
				+ " xmlns:del=\"" + LegacyDiffOutput.DELETE_NS_URI + "\""
				+ " xmlns:ins=\"" + LegacyDiffOutput.BASE_NS_URI + "\""
						+ " >" );
	}
	public static void closeResult(String nodename,  Writer out) throws IOException {
		out.append("</" + nodename + ">" );
	}

}
