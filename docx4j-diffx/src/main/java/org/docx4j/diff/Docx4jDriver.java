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
import org.pageseeder.diffx.algorithm.MatrixXMLAlgorithm;
import org.pageseeder.diffx.api.DiffHandler;
import org.pageseeder.diffx.api.Operator;
import org.pageseeder.diffx.config.DiffConfig;
import org.pageseeder.diffx.core.DefaultXMLProcessor;
import org.pageseeder.diffx.load.DOMLoader;
import org.pageseeder.diffx.token.XMLToken;
import org.pageseeder.diffx.token.XMLTokenType;
import org.pageseeder.diffx.token.impl.XMLComment;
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
		Sequence seq1 = loader.load(xml1);
		Sequence seq2 = loader.load(xml2);

		LegacyDiffOutput output = new LegacyDiffOutput(out, true);
		output.addNamespaces(seq1.getNamespaces());
		output.addNamespaces(seq2.getNamespaces());

		final Sequence newer = seq1, older = seq2;
		guarded(seq1, seq2, output, new Algorithm() {
			@Override
			public void run(DiffHandler<XMLToken> handler) {
				new DefaultXMLProcessor().diff(newer.tokens(), older.tokens(), handler);
			}
		});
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

		// slices common start/end internally (as the legacy
		// SequenceSlicer + DiffXFitopsy combination did)
		final Sequence newer = seq1, older = seq2;
		guarded(seq1, seq2, formatter, new Algorithm() {
			@Override
			public void run(DiffHandler<XMLToken> handler) {
				new MatrixXMLAlgorithm().diff(newer.tokens(), older.tokens(), handler);
			}
		});
	}

	/** A diff to run: it sends its edit script, in the legacy order, to the handler it is given */
	interface Algorithm {
		void run(DiffHandler<XMLToken> handler);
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
	static void guarded(Sequence seq1, Sequence seq2, LegacyDiffOutput formatter, Algorithm algorithm) {
		final List<Operator> operators = new ArrayList<Operator>();
		final List<XMLToken> tokens = new ArrayList<XMLToken>();
		algorithm.run(flipped(new DiffHandler<XMLToken>() {
			@Override
			public void handle(Operator operator, XMLToken token) {
				operators.add(operator);
				tokens.add(token);
			}
		}));
		String problem = problemWith(operators, tokens);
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
	 * Matched content inside an inserted or deleted element is not checked here.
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

	/** The newer sequence all inserted, then the older all deleted: a range too large to diff, or one diffx got wrong */
	static void writeWhole(Sequence seq1, Sequence seq2, LegacyDiffOutput formatter) {
		formatter.addNamespaces(seq1.getNamespaces());
		for (int i1=0; i1 < seq1.size(); i1++) {
			formatter.handle(Operator.INS, seq1.getToken(i1));
		}
		formatter.addNamespaces(seq2.getNamespaces());
		for (int i2=0; i2 < seq2.size(); i2++) {
			formatter.handle(Operator.DEL, seq2.getToken(i2));
		}
	}

	/** A changed range at or over this many tokens (both sides) is written whole, not diffed */
	static final int LARGEST_DIFFED = 5000;

	/**
	 * A changed range (CR-096 phase 3).  Its tables, or in a table its rows, are paired with the older side's
	 * ({@link #pairs}), and each pair is diffed inside ({@link #diffElement}): a table row by row, a row cell by cell, a
	 * cell's content as a body's.  What lies before, between and after the pairs is diffed as every changed range was
	 * before ({@link #diffStretch}), so never across a paired table or row.  Until then a table was one item of the
	 * range: one changed cell made the whole table changed, diffed as one sequence with whatever else the range held,
	 * or, at 5,000 tokens, written deleted and reinserted.
	 *
	 * @param newer the range's items in the newer document, each an element's (or other node's) tokens
	 * @param older the range's items in the older document
	 */
	static void diffRange(List<Sequence> newer, List<Sequence> older, LegacyDiffOutput formatter) {
		int i0 = 0, j0 = 0;
		for (int[] pair : pairs(newer, older)) {
			diffStretch(newer.subList(i0, pair[0]), older.subList(j0, pair[1]), formatter);
			diffElement(newer.get(pair[0]), older.get(pair[1]), formatter);
			i0 = pair[0] + 1;
			j0 = pair[1] + 1;
		}
		diffStretch(newer.subList(i0, newer.size()), older.subList(j0, older.size()), formatter);
	}

	/**
	 * Items with no pair between them, diffed as one sequence a side (guarded), as each changed range was before
	 * CR-096 phase 3; or written whole, the newer inserted and the older deleted, where the two are too large to diff,
	 * where every item on both sides is a table, none paired, or where either side holds a row: a row in one
	 * document only is inserted or deleted whole, as Word marks it, never diffed as tokens with what is beside it
	 * (diffx could match its start tag with another row's and insert a cell in it, a row wider than either document).
	 */
	static void diffStretch(List<Sequence> newer, List<Sequence> older, LegacyDiffOutput formatter) {
		if (newer.isEmpty() && older.isEmpty()) return;
		Sequence seq1 = new Sequence();
		for (Sequence item : newer) seq1.addSequence(item); // (addSequence also merges the namespaces)
		Sequence seq2 = new Sequence();
		for (Sequence item : older) seq2.addSequence(item);
		boolean unpaired = (!newer.isEmpty() && !older.isEmpty() && allPairable(newer) && allPairable(older))
				|| holdsRow(newer) || holdsRow(older);
		if (!unpaired && seq1.size() + seq2.size() < LARGEST_DIFFED) {
			mainDiff(seq1, seq2, formatter);
		} else {
			// Too large to diff, or unpaired: the newer range (seq1) is all inserted, the older (seq2) all deleted,
			// as mainDiff's flipped operators have them.  Until 17.3.8 these two were the wrong way
			// round, so a large changed range showed the newer document's content as deleted and the
			// older's as inserted, and the newer's hyperlinks and pictures were looked up in the older
			// document's relationships.
			writeWhole(seq1, seq2, formatter);
		}
	}

	/**
	 * Two elements of one name, paired (a table, a row or a cell in both documents): the newer's start tag, its
	 * attributes (the older's where they differ, as diffx marks a changed attribute), its properties (w:tblPr and
	 * w:tblGrid, w:tblPrEx and w:trPr, w:tcPr: the newer's, as the redline has always written a matched table's;
	 * diffed, a property in one document only would make the stretch beside it mixed, and a stretch written whole
	 * would give the table two), its other children diffed against the older's (a row's cells by position, the
	 * children of a table or a cell as a body's are, {@link #diffChildren}), and its end tag.
	 */
	static void diffElement(Sequence newer, Sequence older, LegacyDiffOutput formatter) {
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
		List<Sequence> nc = children(newer, na), oc = children(older, oa);
		for (Sequence property : properties(nc, true)) formatTokens(property.tokens(), formatter);
		nc = properties(nc, false);
		oc = properties(oc, false);
		if ("tr".equals(pairedKind(newer))) {
			diffCells(nc, oc, formatter);
		} else {
			diffChildren(nc, oc, formatter);
		}
		formatter.handle(Operator.MATCH, newer.getToken(newer.size() - 1));
	}

	/**
	 * A paired row's children after its properties: its cells paired by position (two rows are paired only with as
	 * many cells, {@link #pairs}), each diffed inside, and anything else (a cell in a content control, a bookmark)
	 * diffed between them.  By position, not by an LCS on content: a cell is a column of the row's grid, so a cell
	 * emptied or filled stays one cell, where an LCS could match two identical cells across columns and leave a cell
	 * inserted beside one deleted, a row wider than either document.
	 */
	private static void diffCells(List<Sequence> newer, List<Sequence> older, LegacyDiffOutput formatter) {
		List<Integer> ni = cells(newer), oi = cells(older);
		int i0 = 0, j0 = 0;
		for (int k = 0; k < Math.min(ni.size(), oi.size()); k++) {
			int i = ni.get(k), j = oi.get(k);
			diffChildren(newer.subList(i0, i), older.subList(j0, j), formatter);
			Sequence n = newer.get(i), o = older.get(j);
			if (n.equals(o)) {
				formatTokens(n.tokens(), formatter);
			} else {
				diffElement(n, o, formatter);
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
	 * body's children are, items in both written as they are, and each changed range to {@link #diffRange}.
	 */
	static void diffChildren(List<Sequence> newer, List<Sequence> older, LegacyDiffOutput formatter) {
		if (newer.isEmpty() || older.isEmpty()) {
			diffStretch(newer, older, formatter);
			return;
		}
		RangeDifference[] rd = RangeDifferencer.findDifferences(new EventSequenceComparator(newer),
				new EventSequenceComparator(older));
		int next = 0;
		for (RangeDifference d : rd) {
			for (int k = next; k < d.leftStart(); k++) formatTokens(newer.get(k).tokens(), formatter);
			diffRange(newer.subList(d.leftStart(), d.leftEnd()), older.subList(d.rightStart(), d.rightEnd()), formatter);
			next = d.leftEnd();
		}
		for (int k = next; k < newer.size(); k++) formatTokens(newer.get(k).tokens(), formatter);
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

	/** The elements a changed range pairs and diffs inside: w:tbl and w:tr (a paired row's cells are by position) */
	private static final java.util.Set<String> PAIRED = new java.util.HashSet<String>(java.util.Arrays.asList("tbl", "tr"));

	/** The local name of the table or row whose tokens these are, or null if they are something else */
	static String pairedKind(Sequence item) {
		return isW(item, PAIRED) ? localName(item.getToken(0)) : null;
	}

	private static boolean holdsRow(List<Sequence> items) {
		for (Sequence item : items) {
			if (isW(item, "tr")) return true;
		}
		return false;
	}

	private static boolean allPairable(List<Sequence> items) {
		for (Sequence item : items) {
			if (pairedKind(item) == null) return false;
		}
		return true;
	}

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
	 * Two tables, or two rows, are paired at this similarity or more ({@link Bag#similarity}): Word's measured
	 * threshold for paragraphs (CR-096 section 3.2: above 12.5% of their words in common, at most 15%), not yet
	 * measured for tables or rows.  Two unrelated tables sharing a word or two aren't paired.
	 */
	static final double PAIRING_SIMILARITY = 0.15;

	/**
	 * Above this many candidate pairs (newer items times older), a range's items are first anchored by an LCS on
	 * their words ({@link #pairs}); below it, all are weighed.
	 */
	static long mostCandidates = 16000000L; // not final: tests set it low, to take the anchored route

	/** Whether these two may be paired: of one kind, similar enough, and, for rows, as many cells */
	private static boolean pairable(Bag a, Bag b) {
		return a.kind.equals(b.kind) && a.cells == b.cells && a.similarity(b) >= PAIRING_SIMILARITY;
	}

	/**
	 * The pairs of a changed range's tables or rows, each {newer index, older index}, increasing in both: an ordered
	 * alignment of the two sides' tables and rows (the other items between them aside), maximising the sum of the
	 * pairs' similarities, each pair {@link #pairable}.  Pairing follows similarity in order, as Word pairs paragraphs
	 * (CR-096 section 3.2): a row inserted beside an edited one is inserted whole, and the edited one paired.
	 */
	static List<int[]> pairs(List<Sequence> newer, List<Sequence> older) {
		java.util.Map<String, Integer> words = new java.util.HashMap<String, Integer>();
		List<Integer> ni = new ArrayList<Integer>(), oi = new ArrayList<Integer>();
		List<Bag> nb = new ArrayList<Bag>(), ob = new ArrayList<Bag>();
		for (int i = 0; i < newer.size(); i++) {
			String kind = pairedKind(newer.get(i));
			if (kind != null) { ni.add(i); nb.add(new Bag(kind, newer.get(i), words)); }
		}
		for (int j = 0; j < older.size(); j++) {
			String kind = pairedKind(older.get(j));
			if (kind != null) { oi.add(j); ob.add(new Bag(kind, older.get(j), words)); }
		}
		List<int[]> out = new ArrayList<int[]>();
		if (ni.isEmpty() || oi.isEmpty()) return out;
		for (int[] pair : align(nb, ob)) out.add(new int[] { ni.get(pair[0]), oi.get(pair[1]) });
		return out;
	}

	/**
	 * The pairs of two lists of tables or rows (indexes into them), by {@link #weigh}; or, above
	 * {@link #mostCandidates}, first anchored by an LCS on their words (items whose words are the same, in order),
	 * each stretch between anchors then aligned the same way.
	 */
	private static List<int[]> align(List<Bag> nb, List<Bag> ob) {
		if ((long) nb.size() * ob.size() <= mostCandidates) return weigh(nb, ob);
		List<int[]> out = new ArrayList<int[]>();
		RangeDifference[] rd = RangeDifferencer.findDifferences(new BagComparator(nb), new BagComparator(ob));
		int i = 0, j = 0;
		for (RangeDifference d : rd) {
			for (; i < d.leftStart(); i++, j++) { // the same words: an anchor
				if (pairable(nb.get(i), ob.get(j))) out.add(new int[] { i, j });
			}
			List<Bag> sn = nb.subList(d.leftStart(), d.leftEnd()), so = ob.subList(d.rightStart(), d.rightEnd());
			List<int[]> inner = (long) sn.size() * so.size() <= mostCandidates ? weigh(sn, so) : byPosition(sn, so);
			for (int[] pair : inner) out.add(new int[] { d.leftStart() + pair[0], d.rightStart() + pair[1] });
			i = d.leftEnd();
			j = d.rightEnd();
		}
		for (; i < nb.size() && j < ob.size(); i++, j++) {
			if (pairable(nb.get(i), ob.get(j))) out.add(new int[] { i, j });
		}
		return out;
	}

	/** Pairs by position, each still {@link #pairable}: a stretch too large to weigh even between anchors */
	private static List<int[]> byPosition(List<Bag> nb, List<Bag> ob) {
		List<int[]> out = new ArrayList<int[]>();
		for (int k = 0; k < Math.min(nb.size(), ob.size()); k++) {
			if (pairable(nb.get(k), ob.get(k))) out.add(new int[] { k, k });
		}
		return out;
	}

	/**
	 * The ordered pairing maximising the sum of the pairs' similarities, each pair {@link #pairable}: score(i, j), the
	 * best sum pairing newer i.. with older j.., kept a row at a time; the choice made at each (0 leave newer i, 1 leave
	 * older j, 2 pair them; a pair preferred on a tie, so that of equals the first pairs) kept whole for the walk.
	 */
	private static List<int[]> weigh(List<Bag> nb, List<Bag> ob) {
		int m = nb.size(), n = ob.size();
		byte[][] choice = new byte[m][n];
		double[] below = new double[n + 1], here = new double[n + 1];
		for (int i = m - 1; i >= 0; i--) {
			here[n] = 0;
			for (int j = n - 1; j >= 0; j--) {
				double best = below[j];
				byte c = 0;
				if (here[j + 1] > best) { best = here[j + 1]; c = 1; }
				Bag a = nb.get(i), b = ob.get(j);
				if (pairable(a, b)) {
					double s = below[j + 1] + a.similarity(b);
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
	 * A table's or row's words (its non-whitespace text tokens) as sorted ids, its other tokens likewise when needed,
	 * and, for a row, its number of cells.
	 */
	static final class Bag {
		final String kind;
		final int cells;
		private final int[] words;
		private int[] structure; // made when first wanted
		private final Sequence item;
		private final java.util.Map<String, Integer> dictionary;
		private final int hash;

		Bag(String kind, Sequence item, java.util.Map<String, Integer> dictionary) {
			this.kind = kind;
			this.item = item;
			this.dictionary = dictionary;
			List<String> keys = new ArrayList<String>();
			int depth = 0, c = 0;
			for (XMLToken token : item.tokens()) {
				XMLTokenType type = token.getType();
				if (type == XMLTokenType.TEXT && !token.isWhitespace()) {
					keys.add(token.getValue());
				} else if (type == XMLTokenType.START_ELEMENT) {
					if (depth == 1 && W_NS.equals(token.getNamespaceURI()) && "tc".equals(localName(token))) c++;
					depth++;
				} else if (type == XMLTokenType.END_ELEMENT) {
					depth--;
				}
			}
			cells = "tr".equals(kind) ? c : 0;
			words = ids(keys, "t");
			hash = java.util.Arrays.hashCode(words);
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
		 * the other none, exactly {@link #PAIRING_SIMILARITY}: an empty row pairs with the row it was filled in as, but
		 * only where no row sharing words competes for it (the other tokens' share, on another scale, would win).
		 */
		double similarity(Bag other) {
			boolean mine = words.length > 0, theirs = other.words.length > 0;
			if (mine && theirs) return dice(words, other.words);
			if (mine != theirs) return PAIRING_SIMILARITY;
			return dice(structure(), other.structure());
		}

		private static double dice(int[] a, int[] b) {
			if (a.length + b.length == 0) return 1;
			int common = 0;
			for (int i = 0, j = 0; i < a.length && j < b.length; ) {
				if (a[i] == b[j]) { common++; i++; j++; }
				else if (a[i] < b[j]) i++;
				else j++;
			}
			return 2.0 * common / (a.length + b.length);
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

	/**
	 * The legacy algorithms treated their first sequence as the newer one
	 * (its unique tokens are insertions, and at a replacement point they
	 * were formatted before the older sequence's deletions).  The new API
	 * computes the edit script from -&gt; to, so with the newer sequence
	 * as "from" the operators are the reverse of what we want, but the
	 * ordering is right: flip each operator on its way to the output.
	 */
	private static DiffHandler<XMLToken> flipped(DiffHandler<XMLToken> handler) {
		return new DiffHandler<XMLToken>() {
			@Override
			public void start() {
				handler.start();
			}
			@Override
			public void handle(Operator operator, XMLToken token) {
				handler.handle(operator.flip(), token);
			}
			@Override
			public void end() {
				handler.end();
			}
		};
	}

	public static void diff(Node xml1, Node xml2, Writer out) // swapped,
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
			if (!xml1.getNodeName().equals(xml2.getNodeName())
				|| (
					(xml1.getChildNodes().getLength() <= 3)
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
					leftES.add(loader.load( xml1.getChildNodes().item(i) ));
				}
			}
			EventSequenceComparator leftESC = new EventSequenceComparator(leftES);

			List<Sequence> rightES = new ArrayList<Sequence>();
			for (int i = 0 ; i < xml2.getChildNodes().getLength(); i++ ) {
				if (xml2.getChildNodes().item(i).getNodeType()!=3) {
					declareCommonNamespaces((Element)xml2.getChildNodes().item(i));
					rightES.add(loader.load( xml2.getChildNodes().item(i) ));
				}
			}
			EventSequenceComparator rightESC = new EventSequenceComparator(rightES);

			log.debug("top level LCS - determining top level LCS...");
			RangeDifference[] rd = RangeDifferencer.findDifferences(leftESC, rightESC);

			LegacyDiffOutput formatter = new LegacyDiffOutput(out, false);

			String rootNodeName = xml1.getNodeName();
			openResult(rootNodeName, out);

			if (rd.length==0) {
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

			// Debug: Raw output
			if (log.isDebugEnabled()) {
				for (int i=0; i<rd.length; i++ ) {
					RangeDifference rdi = rd[i];
					log.debug( rdi.kindString() + " left " + rdi.leftStart() + "," + rdi.leftLength()
							+ " right " + rdi.rightStart() + "," + rdi.rightLength() );
				}
			}

			log.debug("top level LCS done; now performing child actions ...");


			int leftIdx = 0;
			for (int i=0; i<rd.length; i++ ) {

				RangeDifference rdi = rd[i];

				// No change (findDifferences gives only changed ranges)
				for (int k = leftIdx ; k< rdi.leftStart() ; k++) {
					// This just goes straight into the output,
					// since it is the same on the left and the right.
					// Since it is the same on both side, we handle
					// it here (on the left side), and
					// ignore it on the right
					addComment("Adding same", formatter);
					formatter.addNamespaces(leftESC.getItem(k).getNamespaces());
					formatTokens(leftESC.getItem(k).tokens(), formatter);
					addComment(".. Adding same done ", formatter);
				}

				leftIdx = rdi.leftEnd();

				// ok, now perform this diff
				addComment("Differencing", formatter);
				diffRange(leftES.subList(rdi.leftStart(), rdi.leftEnd()),
						rightES.subList(rdi.rightStart(), rdi.rightEnd()), formatter);
				addComment(".. Differencing done", formatter);

			}
			// Tail, if any, goes straight into output

			addComment("Adding tail", formatter);
			if (rd.length>0) {
				for (int k = rd[rd.length-1].leftEnd(); k < leftESC.getRangeCount(); k++ ) {
					formatTokens(leftESC.getItem(k).tokens(), formatter);
				}
			}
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
