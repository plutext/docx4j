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
		diffRange(newer, older, formatter, false);
	}

	private static void diffRange(List<Sequence> newer, List<Sequence> older, LegacyDiffOutput formatter, boolean recordRows) {
		int i0 = 0, j0 = 0;
		for (int[] pair : pairs(newer, older)) {
			diffStretch(newer.subList(i0, pair[0]), older.subList(j0, pair[1]), formatter);
			Sequence n = newer.get(pair[0]);
			diffElement(n, older.get(pair[1]), formatter, recordRows && isW(n, "tr"), 0, 0);
			i0 = pair[0] + 1;
			j0 = pair[1] + 1;
		}
		diffStretch(newer.subList(i0, newer.size()), older.subList(j0, older.size()), formatter);
	}

	/**
	 * Items with no pair between them, diffed as one sequence a side (guarded), as each changed range was before
	 * CR-096 phase 3; or written whole, the newer inserted and the older deleted, where the two are too large to diff,
	 * where every item on both sides is a table, none paired, or where either side holds a row or a cell: a row or
	 * cell in one document only is inserted or deleted whole, as Word marks it, never diffed as tokens with what is
	 * beside it (diffx could match its start tag with another row's and insert a cell in it, a row wider than either
	 * document).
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
			diffChildren(nr, or, formatter, columns);
		} else if ("tr".equals(kind)) {
			boolean recorded = record || !spans(nr).equals(spans(or));
			writeProperties(kind, newer.getToken(0), np, op, recorded, 0, 0, formatter);
			diffCells(nr, or, formatter, recorded);
		} else {
			writeProperties(kind, newer.getToken(0), np, op, record, absorbs, absorbsWidth, formatter);
			diffChildren(nr, or, formatter);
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
	 * body's children are, items in both written as they are, and each changed range to {@link #diffRange}.
	 */
	static void diffChildren(List<Sequence> newer, List<Sequence> older, LegacyDiffOutput formatter) {
		diffChildren(newer, older, formatter, false);
	}

	/** @param recordRows whether paired rows record their older properties (a table whose grid's columns change) */
	private static void diffChildren(List<Sequence> newer, List<Sequence> older, LegacyDiffOutput formatter, boolean recordRows) {
		if (newer.isEmpty() || older.isEmpty()) {
			diffStretch(newer, older, formatter);
			return;
		}
		RangeDifference[] rd = RangeDifferencer.findDifferences(new EventSequenceComparator(newer),
				new EventSequenceComparator(older));
		int next = 0;
		for (RangeDifference d : rd) {
			for (int k = next; k < d.leftStart(); k++) formatTokens(newer.get(k).tokens(), formatter);
			diffRange(newer.subList(d.leftStart(), d.leftEnd()), older.subList(d.rightStart(), d.rightEnd()), formatter,
					recordRows);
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
	 * measured threshold for paragraphs (CR-096 section 3.2).  Between anchors, items are paired as Word pairs rows,
	 * with no threshold ({@link #pairs}).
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

	/** Whether these two are alike enough to be an anchor */
	private static boolean anchor(Bag a, Bag b) {
		return compatible(a, b) && a.similarity(b) >= ANCHOR_SIMILARITY;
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
		java.util.Map<String, Integer> words = new java.util.HashMap<String, Integer>();
		List<Integer> ni = new ArrayList<Integer>(), oi = new ArrayList<Integer>();
		List<Bag> nb = new ArrayList<Bag>(), ob = new ArrayList<Bag>();
		for (int i = 0; i < newer.size(); i++) {
			String kind = kindOf(newer.get(i), kinds);
			if (kind != null) { ni.add(i); nb.add(new Bag(kind, newer.get(i), words)); }
		}
		for (int j = 0; j < older.size(); j++) {
			String kind = kindOf(older.get(j), kinds);
			if (kind != null) { oi.add(j); ob.add(new Bag(kind, older.get(j), words)); }
		}
		List<int[]> out = new ArrayList<int[]>();
		if (ni.isEmpty() || oi.isEmpty()) return out;
		List<int[]> anchors = align(nb, ob);
		int b0 = 0, c0 = 0, item0 = 0, olderItem0 = 0;
		for (int k = 0; k <= anchors.size(); k++) {
			boolean last = k == anchors.size();
			int b1 = last ? nb.size() : anchors.get(k)[0], c1 = last ? ob.size() : anchors.get(k)[1];
			int item1 = last ? newer.size() : ni.get(b1), olderItem1 = last ? older.size() : oi.get(c1);
			for (int[] pair : between(nb.subList(b0, b1), ob.subList(c0, c1), ni.subList(b0, b1), oi.subList(c0, c1),
					item0, item1, olderItem0, olderItem1)) {
				out.add(new int[] { ni.get(b0 + pair[0]), oi.get(c0 + pair[1]) });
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
				if (asManyAsCanBe ? compatible(a, b) : anchor(a, b)) {
					double s = below[j + 1] + each + a.similarity(b);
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

		Bag(String kind, Sequence item, java.util.Map<String, Integer> dictionary) {
			this.kind = kind;
			this.item = item;
			this.dictionary = dictionary;
			List<String> keys = new ArrayList<String>();
			int depth = 0, c = 0;
			boolean inCell = false, w = false;
			for (XMLToken token : item.tokens()) {
				XMLTokenType type = token.getType();
				if (type == XMLTokenType.TEXT && !token.isWhitespace()) {
					keys.add(token.getValue());
				} else if (type == XMLTokenType.START_ELEMENT) {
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
		 * the other none, 0: an empty row is paired with the row it was filled in as by position ({@link #between}),
		 * so only where no row sharing words is paired with it first.
		 */
		double similarity(Bag other) {
			boolean mine = words.length > 0, theirs = other.words.length > 0;
			if (mine && theirs) return dice(words, other.words);
			if (mine != theirs) return 0;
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
