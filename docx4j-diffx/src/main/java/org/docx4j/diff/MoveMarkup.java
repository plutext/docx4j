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
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/**
 * Writes moves into a finished redline, as Word's Compare writes them with Moves on (CR-096 phase 6): text deleted in
 * one place and inserted in another becomes w:moveFrom and w:moveTo, each in a named range.
 * <p>
 * <b>Why on the redline.</b>  Read as a deletion and an insertion, every move Word writes is what docx4j already
 * wrote (measured on Word's redlines of purpose-built pairs, sections 3.14 and 3.15).  And what decides how a move
 * is written is settled only in the redline: the marks at a container's end (phase 4's R2), splits, merges, cells.
 * So the comparison itself does two things only (which side stays, {@code Docx4jDriver.Anchors}; a moved paragraph
 * kept out of the pairing, {@code Docx4jDriver.reserve}), and this pass does the rest, on the DOM diffx2wml wrote.
 * <p>
 * <b>What is a move.</b>  A <i>chunk</i> is a run of deleted (or of inserted) text with nothing else between, in one
 * paragraph; its <i>core</i>, the chunk less the white space at its ends.
 * <ul>
 * <li><i>Paragraphs</i> (P1): a paragraph deleted whole and one inserted whole, in one container (a body, a cell, a
 * block control's content), with the same text ({@link #MOVE_CHARACTERS} letters and digits or more); the first of
 * several the same with the first.  Their formatting may differ: both then carry the newer's, each recording the
 * older's (w:rPrChange, w:pPrChange), as Word writes it (P7).</li>
 * <li><i>Inside paragraphs</i> (I1): a deleted and an inserted chunk with the same core; or, where a chunk holds
 * whole sentences ({@link Sentences}), each sentence alone (a paragraph of eight sentences made eight paragraphs is
 * seven moves).  And:
 *   <ul>
 *   <li>I2: on at least one side the core is whole sentences of its paragraph, or all of its paragraph's text.  A
 *   phrase carried from mid-sentence to mid-sentence is no move.</li>
 *   <li>I3: both in one container; or in two cells of one row, out of a paragraph which stays (two cells' texts
 *   swapped; words carried into a cell inserted before theirs), not out of one deleted whole (a deleted cell's
 *   text joined to the cell before is deleted and inserted).  Never between a body and a cell.  Between rows and
 *   between tables: not yet (unmeasured).</li>
 *   <li>I4: between two paragraphs, a core at the end of both, each keeping other text, is no move (Word's rounds
 *   S2, R3 to R8, K0 to K4, K9; and its references, where every such move has an end keeping nothing).</li>
 *   <li>I5 ({@link #wholeToStart}): a paragraph deleted whole whose text arrives at the start of a paragraph
 *   keeping other text is no move.  One probe (W9) has it so; four of Word's own redlines of real documents move
 *   such text, and those are followed.</li>
 *   <li>I9: a part of a paragraph deleted whole is no move into a paragraph inserted whole in the same changed
 *   range (nothing kept between the two): Word writes a paragraph cut to one of its sentences, where it pairs
 *   neither, deleted and inserted (rounds w11 to w13).  Nor is one changed stretch (what is deleted, then what
 *   replaces it) a move of its own parts.</li>
 *   </ul></li>
 * </ul>
 * <b>How it is written.</b>
 * <ul>
 * <li>A mark moves only where both marks change (P6): the from-paragraph's is deleted and the to-paragraph's is
 * inserted.  Then the marks are w:moveFrom and w:moveTo, the range starts in the first paragraph and ends after the
 * last, among the blocks; paragraphs moved together, adjacent and in one order on both sides, are one range, an
 * empty paragraph between them too (P5).  Otherwise (a move to or from a container's end, or inside a paragraph)
 * the range starts and ends inside the paragraph, and each mark stays as it was.</li>
 * <li>White space at a chunk's end is part of the move only where the other chunk, in another paragraph, has the
 * same there (I6); else, and always within one paragraph, it stays deleted or inserted.  Beside a move which is its paragraph's last change, with a change before it, the
 * white space marked is the one before the move, not after (T2, {@code EditScript.spaceBeforeLast}).</li>
 * <li>Whole sentences moved together are a range each, a sentence's white space with it (I7), the ranges in one
 * w:moveFrom (w:moveTo), the second's start and the first's end inside it, as Word writes them.  A range's runs
 * are otherwise in one wrapper, where they stand together.</li>
 * <li>Text moved in directly after text moved out is written first (I8), and a range's end directly before another's
 * start is written after that start, as Word writes both.</li>
 * <li>Each w:id is a new one ({@link Differencer#getId}), a range's end its start's; a move's name is "move" and
 * such a number, the same on its two ranges; author and date are those of the deletion or insertion rewritten.</li>
 * </ul>
 * <b>A guard.</b>  Should anything fail, or the result not hold every range twice with its end, the redline is put
 * back as diffx2wml wrote it (a redline without moves is still right) and the reason logged at WARN.
 * <p>
 * <b>Not touched:</b> notes, comments and text boxes (unmeasured); a redline which already holds move markup;
 * chunks holding anything but text, tabs and breaks (a drawing, a field), except in a paragraph moved whole.
 *
 * @since 17.3.8
 */
final class MoveMarkup {

	private static final Logger log = LoggerFactory.getLogger(MoveMarkup.class);

	private static final String W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	private static final String XML_NS = "http://www.w3.org/XML/1998/namespace";

	/** The fewest letters and digits of text which is a move ({@code Docx4jDriver.MOVE_CHARACTERS}) */
	static final int MOVE_CHARACTERS = Docx4jDriver.MOVE_CHARACTERS;

	/**
	 * I5: whether a paragraph deleted whole, its text arriving at the start of a paragraph which keeps other text, is
	 * a move only where it outweighs the text it joins (its characters, white space aside, as the alignment weighs).
	 * Word's round w18 (section 3.16): 25 words joined to the start of a paragraph of 10 move; 3 or 10 words joined
	 * to 10 or 12, near or far, up or down, are deleted and inserted (as w16's W9).  To a paragraph's end or middle a
	 * paragraph moves at any length.  Not for a paragraph which travels with the paragraphs moved before it (the
	 * range then goes on into the paragraph it joins: round w18's T10_40).  False: every such paragraph moves.
	 * Not final: the one place which decides.
	 */
	static boolean wholeToStart = true;

	private static final int KEPT = 0, INS = 1, DEL = 2;

	/** What stands for anything in a paragraph which is not text: the object replacement character */
	private static final String OBJECT = String.valueOf((char) 0xFFFC);

	/** A run of a paragraph, or something else standing among its runs (run null) */
	private static final class Seg {
		Element run, wrapper; // wrapper: the w:ins or w:del it is in, or null
		int state;
		String text;
		boolean textOnly, gapBefore; // gapBefore: a marker or other element stands between the seg before and this
		int o0 = -1, n0 = -1; // its offset in the paragraph's older text, and in its newer
	}

	private static final class Para {
		Element p, container, row, pPr, mark; // mark: the w:ins or w:del of its mark, or null
		int markState, index; // index: among its container's paragraphs
		boolean last, blank; // last: its container's last paragraph
		final List<Seg> segs = new ArrayList<Seg>();
		String older, newer;
		final List<Chunk> chunks = new ArrayList<Chunk>();
		boolean kept; // some text of it is in both documents
		int whole = KEPT; // DEL: a paragraph deleted whole; INS: inserted whole
		final List<Range> ranges = new ArrayList<Range>();

		String side(int state) {
			return state == DEL ? older : newer;
		}
	}

	/** Deleted (or inserted) text with nothing else between: from a to b of its paragraph's older (newer) text */
	private static final class Chunk {
		Para para;
		int state, a, b, order; // order: among its paragraph's chunks
		int firstSeg;
		boolean textOnly;
		final List<int[]> used = new ArrayList<int[]>(); // the stretches of it which are moves
		String text() {
			return para.side(state).substring(a, b);
		}
		boolean free(int s, int e) {
			for (int[] u : used) if (s < u[1] && u[0] < e) return false;
			return true;
		}
	}

	/** A candidate: from s to e of its paragraph's side text */
	private static final class Cand {
		final Chunk chunk;
		final int s, e;
		Cand(Chunk chunk, int s, int e) {
			this.chunk = chunk;
			this.s = s;
			this.e = e;
		}
		String text() {
			return chunk.para.side(chunk.state).substring(s, e);
		}
	}

	/** One side of a move as it is written: from a to b of its paragraph's side text */
	private static final class Range {
		Para para;
		int state, a, b;
		String name;
		boolean block; // its mark moves, and its end stands among the blocks
		Range partner;
		Element start, end;
		List<Element> wrappers = new ArrayList<Element>();
		Chunk chunk;
	}

	private final Document doc;
	private final List<Para> paras = new ArrayList<Para>();
	private final Map<Element, List<Para>> byContainer = new IdentityHashMap<Element, List<Para>>();
	private final Map<Element, Para> paraOf = new IdentityHashMap<Element, Para>();
	private final List<Range[]> moves = new ArrayList<Range[]>(); // each {from, to}
	private String where = "the redline";
	/** whether the redline is being read backwards ({@link #apply(Document, boolean)}): a "from" is then a move's to-side */
	private final boolean mirrored;

	private MoveMarkup(Document doc, boolean mirrored) {
		this.doc = doc;
		this.mirrored = mirrored;
	}

	/**
	 * Rewrites the redline's moves, for either target.
	 * <p>
	 * A mirrored comparison (CR-096 phase 7; Word for Mac, {@link CompareSettings#mirrored}): the redline is read
	 * backwards, its moves are found and written as they are for Word for Windows, and it is turned back.  Read
	 * backwards ({@link #invert}), every insertion is a deletion and every deletion an insertion, so each rule above
	 * is applied with the two documents the other way round, as the comparison itself was made
	 * ({@code Docx4jDriver.planned}), and a w:moveFrom written there is a w:moveTo here.  What follows from it is
	 * what Word for Mac writes (section 3.18): where a move's two sides stand side by side the moved-from is written
	 * first (I8 turned round; round w18's C1 and CL), though Mac writes an insertion before a deletion.  The one
	 * rule which names the documents rather than the markup, P7, is told ({@link #format}).
	 *
	 * @param mirrored whether the comparison was a mirrored one
	 * @return the number of moves written
	 */
	static int apply(Document doc, boolean mirrored) {
		if (!mirrored) return apply(doc);
		Element root = doc.getDocumentElement();
		if (root == null) return 0;
		Node backup = root.cloneNode(true);
		try {
			invert(doc);
			int moves = apply0(doc, true);
			invert(doc);
			return moves;
		} catch (RuntimeException e) {
			log.warn("Moves not written, the redline left with deletions and insertions: " + e, e);
			doc.replaceChild(backup, doc.getDocumentElement());
			return 0;
		}
	}

	private static final Map<String, String> INVERSE = new HashMap<String, String>();
	static {
		String[][] pairs = { { "ins", "del" }, { "moveTo", "moveFrom" }, { "moveToRangeStart", "moveFromRangeStart" },
				{ "moveToRangeEnd", "moveFromRangeEnd" }, { "cellIns", "cellDel" } };
		for (String[] pair : pairs) {
			INVERSE.put(pair[0], pair[1]);
			INVERSE.put(pair[1], pair[0]);
		}
	}

	private static final Map<String, String> INVERSE_TEXT = new HashMap<String, String>();
	static {
		INVERSE_TEXT.put("t", "delText");
		INVERSE_TEXT.put("delText", "t");
		INVERSE_TEXT.put("instrText", "delInstrText");
		INVERSE_TEXT.put("delInstrText", "instrText");
	}

	/**
	 * Turns a redline into the redline of its two documents the other way round, or back: each w:ins a w:del and
	 * each w:del a w:ins (a run's wrapper, a paragraph's or a row's mark), w:moveTo and w:moveFrom and their ranges
	 * likewise, w:cellIns and w:cellDel; and, in each run inside a w:ins or w:del, w:t and w:delText (w:instrText and
	 * w:delInstrText; a move's runs hold w:t on both its sides).  Names only: every element keeps its place, attributes and children, and doing it twice gives
	 * the redline as it was.  Properties and the changes recorded for them are left, so they are the wrong way round
	 * while the redline is inverted: nothing here reads which is which but {@link #format}.
	 */
	private static void invert(Document doc) {
		Element root = doc.getDocumentElement();
		List<Element> named = new ArrayList<Element>(), texts = new ArrayList<Element>();
		for (Node n = root; n != null; n = next(n, root)) {
			if (n.getNodeType() != Node.ELEMENT_NODE || !W_NS.equals(n.getNamespaceURI())) continue;
			String local = n.getLocalName();
			if (INVERSE.containsKey(local)) {
				named.add((Element) n);
			} else if (INVERSE_TEXT.containsKey(local) && isW(n.getParentNode(), "r")) {
				for (Node up = n.getParentNode().getParentNode(); up != null && up.getNodeType() == Node.ELEMENT_NODE; up = up.getParentNode()) {
					if (isW(up, "p")) break;
					if (W_NS.equals(up.getNamespaceURI()) && INVERSE.containsKey(up.getLocalName())) {
						// (moved text is w:t on both sides of a move: only a w:ins or w:del decides the name)
						if (isW(up, "ins") || isW(up, "del")) texts.add((Element) n);
						break;
					}
				}
			}
		}
		for (Element e : named) rename(doc, e, INVERSE.get(e.getLocalName()));
		for (Element e : texts) rename(doc, e, INVERSE_TEXT.get(e.getLocalName()));
	}

	private static void rename(Document doc, Element e, String local) {
		String prefix = e.getPrefix();
		doc.renameNode(e, W_NS, prefix == null ? local : prefix + ":" + local);
	}

	/**
	 * Rewrites the redline's moves.
	 *
	 * @param doc the redline as diffx2wml wrote it
	 * @return the number of moves written
	 */
	static int apply(Document doc) {
		return apply0(doc, false);
	}

	private static int apply0(Document doc, boolean mirrored) {
		Element root = doc.getDocumentElement();
		if (root == null) return 0;
		boolean deletion = false, insertion = false;
		for (Node n = root; n != null; n = next(n, root)) {
			if (n.getNodeType() != Node.ELEMENT_NODE || !W_NS.equals(n.getNamespaceURI())) continue;
			String name = n.getLocalName();
			if (name.startsWith("move")) return 0; // it holds moves of its own
			if ("del".equals(name)) deletion = true;
			if ("ins".equals(name)) insertion = true;
		}
		if (!deletion || !insertion) return 0;
		Node backup = root.cloneNode(true);
		MoveMarkup pass = new MoveMarkup(doc, mirrored);
		try {
			pass.read(root);
			pass.find();
			if (pass.moves.isEmpty()) return 0;
			pass.write();
			String wrong = pass.check(root);
			if (wrong == null) return pass.moves.size();
			log.warn("Moves not written, the redline left with deletions and insertions: in " + pass.where + ", " + wrong);
		} catch (RuntimeException e) {
			log.warn("Moves not written, the redline left with deletions and insertions: in " + pass.where + ", " + e, e);
		}
		doc.replaceChild(backup, doc.getDocumentElement());
		return 0;
	}

	/** The node after this one in document order, within root */
	private static Node next(Node n, Node root) {
		if (n.getFirstChild() != null) return n.getFirstChild();
		while (n != root) {
			if (n.getNextSibling() != null) return n.getNextSibling();
			n = n.getParentNode();
		}
		return null;
	}

	private static boolean isW(Node n, String local) {
		return n != null && n.getNodeType() == Node.ELEMENT_NODE && W_NS.equals(n.getNamespaceURI()) && local.equals(n.getLocalName());
	}

	private static Element child(Element e, String local) {
		for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (isW(c, local)) return (Element) c;
		}
		return null;
	}

	private static Element nextElement(Node n) {
		for (n = n.getNextSibling(); n != null; n = n.getNextSibling()) {
			if (n.getNodeType() == Node.ELEMENT_NODE) return (Element) n;
		}
		return null;
	}

	private static Element previousElement(Node n) {
		for (n = n.getPreviousSibling(); n != null; n = n.getPreviousSibling()) {
			if (n.getNodeType() == Node.ELEMENT_NODE) return (Element) n;
		}
		return null;
	}

	// ---------------------------------------------------------------- reading

	private void read(Element root) {
		for (Node n = root; n != null; n = next(n, root)) {
			if (!isW(n, "p")) continue;
			Element p = (Element) n;
			Node parent = p.getParentNode();
			Element container;
			if (p == root) container = p;
			else if (parent == root || isW(parent, "body") || isW(parent, "tc") || isW(parent, "sdtContent")) container = (Element) parent;
			else continue;
			boolean aside = false;
			for (Node up = parent; up != null && up.getNodeType() == Node.ELEMENT_NODE; up = up.getParentNode()) {
				String name = up.getLocalName();
				if (isW(up, "p") || "txbxContent".equals(name) || "footnote".equals(name) || "endnote".equals(name) || "comment".equals(name)) aside = true;
			}
			if (aside) continue;
			Para para = new Para();
			para.p = p;
			para.container = container;
			para.row = isW(container, "tc") && isW(container.getParentNode(), "tr") ? (Element) container.getParentNode() : null;
			List<Para> list = byContainer.get(container);
			if (list == null) byContainer.put(container, list = new ArrayList<Para>());
			para.index = list.size();
			list.add(para);
			paras.add(para);
			paraOf.put(p, para);
			readParagraph(para);
		}
		for (List<Para> list : byContainer.values()) {
			if (!list.isEmpty()) list.get(list.size() - 1).last = true;
		}
		for (Para para : paras) index(para);
	}

	private void readParagraph(Para para) {
		boolean gap = false;
		for (Node c = para.p.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c.getNodeType() != Node.ELEMENT_NODE) continue;
			Element e = (Element) c;
			if (isW(e, "pPr")) {
				para.pPr = e;
				Element rPr = child(e, "rPr");
				if (rPr != null) {
					Element ins = child(rPr, "ins"), del = child(rPr, "del");
					para.mark = del != null ? del : ins;
					para.markState = del != null ? DEL : ins != null ? INS : KEPT;
				}
			} else if (isW(e, "r")) {
				gap = add(para, e, null, KEPT, gap);
			} else if (isW(e, "ins") || isW(e, "del")) {
				int state = isW(e, "ins") ? INS : DEL;
				for (Node r = e.getFirstChild(); r != null; r = r.getNextSibling()) {
					if (r.getNodeType() != Node.ELEMENT_NODE) continue;
					gap = add(para, isW(r, "r") ? (Element) r : null, e, state, gap);
				}
			} else if (e.getLocalName().endsWith("RangeStart") || e.getLocalName().endsWith("RangeEnd") || isW(e, "bookmarkStart")
					|| isW(e, "bookmarkEnd") || isW(e, "proofErr") || isW(e, "permStart") || isW(e, "permEnd")) {
				gap = true;
			} else {
				gap = add(para, null, null, KEPT, gap); // a hyperlink, a field, an inline control: in both documents, as far as this pass goes
			}
		}
	}

	/** Adds a seg; a run of nothing but its properties is none */
	private boolean add(Para para, Element run, Element wrapper, int state, boolean gap) {
		Seg seg = new Seg();
		seg.run = run;
		seg.wrapper = wrapper;
		seg.state = state;
		seg.gapBefore = gap;
		if (run == null) {
			seg.text = OBJECT;
		} else {
			StringBuilder text = new StringBuilder();
			seg.textOnly = true;
			for (Node c = run.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (c.getNodeType() != Node.ELEMENT_NODE || isW(c, "rPr")) continue;
				seg.textOnly &= isW(c, "t") || isW(c, "delText") || isW(c, "tab") || isW(c, "br") || isW(c, "cr");
				text.append(textOf((Element) c));
			}
			seg.text = text.toString();
			if (seg.text.isEmpty() && seg.textOnly) return gap;
		}
		para.segs.add(seg);
		return false;
	}

	/** What a child of a run is, as text: its text; a tab, a break; else the object replacement character */
	private static String textOf(Element c) {
		if (isW(c, "t") || isW(c, "delText")) return c.getTextContent();
		if (isW(c, "tab")) return "\t";
		if (isW(c, "br") || isW(c, "cr")) return "\n";
		return OBJECT;
	}

	/** A paragraph's two texts, its segs' offsets in them, and its chunks */
	private void index(Para para) {
		StringBuilder older = new StringBuilder(), newer = new StringBuilder();
		para.chunks.clear();
		para.kept = false;
		Chunk open = null;
		boolean textual = true;
		for (int i = 0; i < para.segs.size(); i++) {
			Seg seg = para.segs.get(i);
			seg.o0 = seg.state != INS ? older.length() : -1;
			seg.n0 = seg.state != DEL ? newer.length() : -1;
			if (seg.run == null || !seg.textOnly) textual = false;
			if (seg.state == KEPT) {
				open = null;
				if (seg.text.trim().length() > 0) para.kept = true;
			} else {
				if (open == null || open.state != seg.state || seg.gapBefore) {
					open = new Chunk();
					open.para = para;
					open.state = seg.state;
					open.a = seg.state == DEL ? older.length() : newer.length();
					open.firstSeg = i;
					open.textOnly = true;
					open.order = para.chunks.size();
					para.chunks.add(open);
				}
				open.textOnly &= seg.run != null && seg.textOnly;
				open.b = (seg.state == DEL ? older.length() : newer.length()) + seg.text.length();
			}
			if (seg.state != INS) older.append(seg.text);
			if (seg.state != DEL) newer.append(seg.text);
		}
		para.older = older.toString();
		para.newer = newer.toString();
		para.blank = para.segs.isEmpty();
		// deleted (inserted) whole: all its text the one side's, and its mark too, or it is its container's last
		para.whole = KEPT;
		if (!para.segs.isEmpty()) {
			int state = para.segs.get(0).state;
			boolean all = state != KEPT;
			for (Seg seg : para.segs) all &= seg.state == state;
			if (all && (para.markState == state || para.last && para.markState == KEPT)) para.whole = state;
		}
	}

	// ---------------------------------------------------------------- finding

	private static int letters(String text) {
		int n = 0;
		for (int i = 0; i < text.length(); i++) if (Character.isLetterOrDigit(text.charAt(i))) n++;
		return n;
	}

	private void find() {
		// P1: paragraphs deleted whole against paragraphs inserted whole, in one container, by their content
		for (List<Para> list : byContainer.values()) {
			Map<String, List<Para>> inserted = new HashMap<String, List<Para>>();
			for (Para para : list) {
				if (para.whole != INS) continue;
				String key = key(para);
				if (key == null) continue;
				List<Para> same = inserted.get(key);
				if (same == null) inserted.put(key, same = new ArrayList<Para>());
				same.add(para);
			}
			if (inserted.isEmpty()) continue;
			for (Para para : list) {
				if (para.whole != DEL) continue;
				String key = key(para);
				List<Para> same = key == null ? null : inserted.get(key);
				if (same == null || same.isEmpty()) continue;
				Para to = same.remove(0);
				Range f = range(para, DEL, 0, para.older.length(), null), t = range(to, INS, 0, to.newer.length(), null);
				f.block = t.block = para.markState == DEL && to.markState == INS;
				pair(f, t);
			}
		}
		// I1: chunks by their cores, then by their sentences
		List<Chunk> deleted = new ArrayList<Chunk>(), insertedChunks = new ArrayList<Chunk>();
		for (Para para : paras) {
			if (!para.ranges.isEmpty()) continue; // moved whole
			for (Chunk chunk : para.chunks) {
				// (A paragraph deleted or inserted whole which starts with white space is a paragraph's last sentences
				// split off, Docx4jDriver.Tails: it moves as a paragraph or not at all.  Round w18's 25/25 and 40/25: the
				// sentence deleted at one end, and at the other a paragraph inserted, no move.)
				if (para.whole != KEPT && !para.side(para.whole).isEmpty() && Character.isWhitespace(para.side(para.whole).charAt(0))) continue;
				if (chunk.textOnly) (chunk.state == DEL ? deleted : insertedChunks).add(chunk);
			}
		}
		if (deleted.isEmpty() || insertedChunks.isEmpty()) return;
		for (int round = 0; round < 2; round++) {
			Map<String, List<Cand>> offered = new HashMap<String, List<Cand>>();
			for (Chunk chunk : insertedChunks) {
				for (Cand cand : candidates(chunk, round == 1)) {
					String text = cand.text();
					List<Cand> same = offered.get(text);
					if (same == null) offered.put(text, same = new ArrayList<Cand>());
					same.add(cand);
				}
			}
			for (Chunk chunk : deleted) {
				for (Cand from : candidates(chunk, round == 1)) {
					List<Cand> same = offered.get(from.text());
					if (same == null) continue;
					for (int k = 0; k < same.size(); k++) {
						Cand to = same.get(k);
						if (!from.chunk.free(from.s, from.e) || !to.chunk.free(to.s, to.e) || !isMove(from, to)) continue;
						same.remove(k);
						inline(from, to);
						break;
					}
				}
			}
		}
	}

	/** What two paragraphs moved whole must have alike: their text, and anything else in their runs but the properties */
	private static String key(Para para) {
		StringBuilder key = new StringBuilder();
		int letters = 0;
		for (Seg seg : para.segs) {
			if (seg.run == null) return null;
			if (seg.textOnly) {
				key.append(seg.text);
				letters += letters(seg.text);
				continue;
			}
			for (Node c = seg.run.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (c.getNodeType() != Node.ELEMENT_NODE || isW(c, "rPr")) continue;
				if (isW(c, "t") || isW(c, "delText")) {
					key.append(c.getTextContent());
					letters += letters(c.getTextContent());
				} else {
					signature(c, key, true);
				}
			}
		}
		return letters >= MOVE_CHARACTERS ? key.toString() : null;
	}

	/** An element written out, its attributes in order, for comparing; a deleted instruction as an instruction */
	private static void signature(Node n, StringBuilder out, boolean deep) {
		if (n.getNodeType() == Node.TEXT_NODE) {
			out.append(n.getNodeValue());
			return;
		}
		if (n.getNodeType() != Node.ELEMENT_NODE) return;
		String local = n.getLocalName();
		out.append('<').append(n.getNamespaceURI()).append('}').append("delInstrText".equals(local) ? "instrText" : local);
		TreeMap<String, String> attributes = new TreeMap<String, String>();
		NamedNodeMap map = n.getAttributes();
		for (int i = 0; i < map.getLength(); i++) {
			Attr a = (Attr) map.item(i);
			if ("http://www.w3.org/2000/xmlns/".equals(a.getNamespaceURI()) || W_NS.equals(a.getNamespaceURI()) && "id".equals(a.getLocalName())) continue;
			attributes.put(a.getNamespaceURI() + "}" + a.getLocalName(), a.getValue());
		}
		out.append(attributes).append('>');
		if (deep) for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) signature(c, out, true);
		out.append("</>");
	}

	/**
	 * A chunk's candidates: its core; or (second round) each whole sentence of its core, where it holds more than its
	 * core alone is; each with {@link #MOVE_CHARACTERS} or more.
	 */
	private static List<Cand> candidates(Chunk chunk, boolean sentences) {
		List<Cand> out = new ArrayList<Cand>();
		String text = chunk.para.side(chunk.state);
		int s = chunk.a, e = chunk.b;
		while (s < e && Character.isWhitespace(text.charAt(s))) s++;
		while (e > s && Character.isWhitespace(text.charAt(e - 1))) e--;
		if (s == e) return out;
		if (sentences) {
			int from = s;
			for (int end : Sentences.endsIn(text, s, e)) {
				while (from < end && Character.isWhitespace(text.charAt(from))) from++;
				if (Sentences.startsAt(text, from) && (from > s || end < e) && letters(text.substring(from, end)) >= MOVE_CHARACTERS
						&& chunk.free(from, end)) {
					out.add(new Cand(chunk, from, end));
				}
				from = end;
			}
		}
		if (letters(text.substring(s, e)) >= MOVE_CHARACTERS && chunk.free(s, e)) out.add(new Cand(chunk, s, e));
		return out;
	}

	/**
	 * I2 to I5, as Word for Mac has them (CR-096 phase 7, section 3.18), in a redline read backwards
	 * ({@link #apply(Document, boolean)}): there "from" is the newer document's text, the move's to-side, and "to" the
	 * older's, its from-side.  Measured in Mac's redlines of rounds w3, w16 and w18; what differs from Windows:
	 * <ul>
	 * <li>I2: the text moved from must be whole sentences of its paragraph, or all of it.  A phrase taken from the
	 * middle of a sentence to a paragraph of its own is deleted and inserted (w16's W3 and W4), which Windows writes
	 * as a move; a sentence taken out likewise is a move on both (W1, W2).</li>
	 * <li>I3: between two cells of a row, only out of a paragraph which stays and into one which stays (two cells'
	 * texts swapped, w16's cells).  Words carried into a cell inserted before theirs are deleted and inserted (w3's
	 * columns, D5), which Windows moves; the text of a cell deleted, joined to the cell before, as on Windows (D6).
	 * </li>
	 * <li>I5 is Windows' own, the same way round: a paragraph deleted whole whose text arrives at the start of a
	 * paragraph keeping other text is a move only where it outweighs the text it joins (w18's pre18: P3, P10, P1B, PE,
	 * PF and PU deleted and inserted, P25 moved; w16's W9).  It is not the rule turned round with the rest.</li>
	 * </ul>
	 * I4 and I9 treat the two sides alike.
	 */
	private boolean isMoveMirrored(Cand from, Cand to) {
		Para pd = from.chunk.para, pi = to.chunk.para; // pd: of the newer document (the to-side); pi: of the older
		// I3
		if (pd.container != pi.container) {
			if (pd.row == null || pd.row != pi.row) return false;
			if (pd.whole == DEL || pi.whole == INS) return false;
		}
		if (pd == pi && adjacent(from.chunk, to.chunk)) return false;
		// I9
		if (pd.whole == DEL && pi.whole == INS && sameRange(pd, pi)) return false;
		// I2
		if (!unit(pi.newer, to.s, to.e)) return false;
		// I4
		if (pd != pi && pd.kept && pi.kept && pd.older.substring(from.e).trim().isEmpty() && pi.newer.substring(to.e).trim().isEmpty()) return false;
		// I5, only where the text moved is all of the paragraph's: what pre18 measured.  A sentence moved out of a
		// paragraph Mac deletes whole, the rest of it deleted (a paragraph emptied, which Mac writes as an empty one
		// inserted and the older deleted, mark and all: w5's Z1), is a move by I2 to I4 alone, as Word for Mac moves it
		// (a lead-in sentence moved out to a paired paragraph's start, met in a real document pair: CR-096 phase 7)
		if (wholeToStart && pi.whole == INS && pd.kept && pd.older.substring(0, from.s).trim().isEmpty() && !travels(pi, pd)
				&& pi.newer.substring(0, to.s).trim().isEmpty() && pi.newer.substring(to.e).trim().isEmpty()
				&& weight(pi.newer) <= weight(pd.older) - weight(from.text())) return false;
		return true;
	}

	/** I2 to I5 */
	private boolean isMove(Cand from, Cand to) {
		if (mirrored) return isMoveMirrored(from, to);
		Para pd = from.chunk.para, pi = to.chunk.para;
		// I3
		if (pd.container != pi.container) {
			if (pd.row == null || pd.row != pi.row) return false;
			// (Between two cells Word was seen to move text out of a paragraph which stays: two cells' texts swapped,
			// and words carried into a cell inserted before theirs.  The text of a cell deleted, its words joined to
			// the cell before, it writes deleted and inserted: sections 3.3 and 3.15.)
			if (pd.whole == DEL) return false;
		}
		// one changed stretch (what is deleted, then what replaces it) is no move of its own parts
		if (pd == pi && adjacent(from.chunk, to.chunk)) return false;
		// I9: in one changed range, what is deleted whole and what is inserted whole are no move of each other's parts
		if (pd.whole == DEL && pi.whole == INS && sameRange(pd, pi)) return false;
		// I2
		if (!unit(pd.older, from.s, from.e) && !unit(pi.newer, to.s, to.e)) return false;
		// I4
		if (pd != pi && pd.kept && pi.kept && pd.older.substring(from.e).trim().isEmpty() && pi.newer.substring(to.e).trim().isEmpty()) return false;
		// I5
		if (wholeToStart && pd.whole == DEL && pi.kept && pi.newer.substring(0, to.s).trim().isEmpty() && !travels(pd, pi)
				&& weight(pd.older) <= weight(pi.newer) - weight(to.text())) return false;
		return true;
	}

	/**
	 * Whether two paragraphs of a container, one deleted whole and one inserted whole, stand in one changed range:
	 * nothing but paragraphs deleted or inserted whole between them.  Word writes a paragraph cut to a sentence of
	 * it, where it pairs neither, as the one deleted and the other inserted, the sentence no move (rounds w11 to w13).
	 */
	private boolean sameRange(Para a, Para b) {
		if (a.container != b.container) return false;
		Para first = a.index < b.index ? a : b, lastOne = first == a ? b : a;
		for (Element e = nextElement(first.p); e != null; e = nextElement(e)) {
			if (e == lastOne.p) return true;
			Para between = paraOf.get(e);
			if (between == null || between.whole == KEPT && !between.blank) {
				String name = e.getLocalName();
				if (!name.endsWith("RangeStart") && !name.endsWith("RangeEnd") && !name.startsWith("bookmark")) return false;
			}
		}
		return false;
	}

	private static int weight(String text) {
		int n = 0;
		for (int i = 0; i < text.length(); i++) if (!Character.isWhitespace(text.charAt(i))) n++;
		return n;
	}

	/** Whether the paragraph before one deleted whole is moved, with its mark, to stand right before the paragraph this one's text joins */
	private boolean travels(Para from, Para to) {
		Element before = previousElement(from.p);
		Para moved = before == null ? null : paraOf.get(before);
		if (moved == null || moved.ranges.isEmpty()) return false;
		Range r = moved.ranges.get(0);
		return r.chunk == null && r.block && r.partner != null && nextElement(r.partner.para.p) == to.p;
	}

	/** Whether two chunks of one paragraph stand together, nothing kept between them */
	private static boolean adjacent(Chunk a, Chunk b) {
		Chunk first = a.firstSeg < b.firstSeg ? a : b, second = first == a ? b : a;
		for (int i = first.firstSeg; i < second.firstSeg; i++) {
			if (first.para.segs.get(i).state != first.state) return false;
		}
		return !first.para.segs.get(second.firstSeg).gapBefore;
	}

	/** Whether a stretch of a paragraph's text is whole sentences of it, or all of it but white space */
	private static boolean unit(String text, int s, int e) {
		return Sentences.whole(text, s, e) || text.substring(0, s).trim().isEmpty() && text.substring(e).trim().isEmpty();
	}

	private Range range(Para para, int state, int a, int b, Chunk chunk) {
		Range r = new Range();
		r.para = para;
		r.state = state;
		r.a = a;
		r.b = b;
		r.chunk = chunk;
		para.ranges.add(r);
		return r;
	}

	private void pair(Range from, Range to) {
		from.partner = to;
		to.partner = from;
		moves.add(new Range[] { from, to });
	}

	/** A move inside paragraphs: I6 (the white space the two chunks share at its ends), I7 (a range a sentence) */
	private void inline(Cand from, Cand to) {
		String ft = from.chunk.para.older, tt = to.chunk.para.newer;
		int fs = from.s, fe = from.e, ts = to.s, te = to.e;
		// (I6 between two paragraphs only: within one, Word marks the white space beside each range, O213 and O1324)
		boolean apart = from.chunk.para != to.chunk.para;
		while (apart && fe < from.chunk.b && te < to.chunk.b && ft.charAt(fe) == tt.charAt(te) && Character.isWhitespace(ft.charAt(fe))
				&& from.chunk.free(fe, fe + 1) && to.chunk.free(te, te + 1)) { fe++; te++; }
		while (apart && fs > from.chunk.a && ts > to.chunk.a && ft.charAt(fs - 1) == tt.charAt(ts - 1) && Character.isWhitespace(ft.charAt(fs - 1))
				&& from.chunk.free(fs - 1, fs) && to.chunk.free(ts - 1, ts)) { fs--; ts--; }
		from.chunk.used.add(new int[] { fs, fe });
		to.chunk.used.add(new int[] { ts, te });
		// a range a sentence, each sentence with the white space after it
		List<Integer> cuts = new ArrayList<Integer>();
		if (Sentences.whole(ft, from.s, from.e) && Sentences.whole(tt, to.s, to.e)) {
			for (int end : Sentences.endsIn(ft, from.s, from.e)) {
				int cut = end;
				while (cut < from.e && Character.isWhitespace(ft.charAt(cut))) cut++;
				if (cut < from.e) cuts.add(cut - fs);
			}
		}
		cuts.add(fe - fs);
		int at = 0;
		for (int cut : cuts) {
			pair(range(from.chunk.para, DEL, fs + at, fs + cut, from.chunk), range(to.chunk.para, INS, ts + at, ts + cut, to.chunk));
			at = cut;
		}
	}

	// ---------------------------------------------------------------- writing

	private void write() {
		// P7 first: it rebuilds the runs of paragraphs moved whole
		for (Range[] move : moves) {
			if (move[0].chunk == null) {
				where = describe(move[0].para);
				format(move[0], move[1]);
			}
		}
		// T2: the white space beside a move which is its paragraph's last change
		for (Range[] move : moves) {
			for (Range r : move) {
				if (r.chunk != null) spaceBefore(r);
			}
		}
		for (Range[] move : moves) {
			String name = "move" + Differencer.getId();
			for (Range r : move) {
				where = describe(r.para);
				r.name = name;
				wrap(r);
			}
		}
		blockRanges();
		// I8, and a range's end directly before another's start
		for (Range[] move : moves) {
			Range f = move[0];
			if (f.block || f.end == null) continue;
			Element after = nextElement(f.end);
			if (after != null && isW(after, "moveToRangeStart") && after.getParentNode() == f.start.getParentNode()) {
				Range t = null;
				for (Range[] other : moves) if (other[1].start == after) t = other[1];
				if (t != null && !t.block && t.end != null && t.end.getParentNode() == f.start.getParentNode()) {
					Node parent = f.start.getParentNode();
					List<Node> carried = new ArrayList<Node>();
					for (Node n = t.start; n != null; n = n.getNextSibling()) {
						carried.add(n);
						if (n == t.end) break;
					}
					for (Node n : carried) parent.insertBefore(n, f.start);
				}
			}
		}
		for (Range[] move : moves) {
			for (Range r : move) {
				if (r.end == null) continue;
				Element after = nextElement(r.end);
				if (after == null) continue;
				if (isW(after, "moveFromRangeStart") || isW(after, "moveToRangeStart")) {
					after.getParentNode().insertBefore(r.end, after.getNextSibling());
				} else if (r.block && isW(after, "p")) {
					Element first = null;
					for (Node c = after.getFirstChild(); c != null && first == null; c = c.getNextSibling()) {
						if (c.getNodeType() == Node.ELEMENT_NODE && !isW(c, "pPr")) first = (Element) c;
					}
					if (first != null && (isW(first, "moveFromRangeStart") || isW(first, "moveToRangeStart"))) {
						after.insertBefore(r.end, first.getNextSibling());
					}
				}
			}
		}
		shareWrappers();
	}

	/** One wrapper takes the content of the next, which goes */
	private static void absorb(Para para, Element first, Element second) {
		while (second.getFirstChild() != null) first.appendChild(second.getFirstChild());
		second.getParentNode().removeChild(second);
		for (Seg seg : para.segs) if (seg.wrapper == second) seg.wrapper = first;
	}

	/**
	 * Two ranges of one side standing together in a paragraph (two sentences moved together, I7) share one wrapper,
	 * the second range's start and the first's end inside it, between their runs: Word's own form (section 3.15,
	 * UT), which core resolves as one (Resolver.Moves).  After the markers are in their final order: the first
	 * range's wrapper, then only the second's start and the first's end, then the second's wrapper.
	 */
	private void shareWrappers() {
		Map<Element, Range> startsWith = new IdentityHashMap<Element, Range>();
		for (Range[] move : moves) {
			for (Range r : move) if (r.start != null && !r.block && !r.wrappers.isEmpty()) startsWith.put(r.start, r);
		}
		for (Range[] move : moves) {
			for (Range r : move) {
				if (r.start == null || r.block || r.wrappers.isEmpty()) continue;
				Element wrapper = r.wrappers.get(r.wrappers.size() - 1);
				while (true) {
					Element one = nextElement(wrapper), two = one == null ? null : nextElement(one), next = two == null ? null : nextElement(two);
					Range following = one == null ? null : startsWith.get(one);
					if (following == null || following.state != r.state || two != r.end || next != following.wrappers.get(0)) break;
					wrapper.appendChild(one);
					wrapper.appendChild(two);
					absorb(r.para, wrapper, next);
					following.wrappers.set(0, wrapper);
					if (following.wrappers.size() > 1) break;
					r = following;
				}
			}
		}
	}

	private static String describe(Para para) {
		String text = para.older.length() >= para.newer.length() ? para.older : para.newer;
		return "a paragraph of w:" + para.container.getLocalName() + " (its paragraph " + (para.index + 1) + ", \""
				+ (text.length() > 40 ? text.substring(0, 40) + ".." : text) + "\")";
	}

	private Element element(String local) {
		Element root = doc.getDocumentElement();
		String prefix = root.lookupPrefix(W_NS);
		return doc.createElementNS(W_NS, (prefix == null ? "w" : prefix) + ":" + local);
	}

	private void set(Element e, String local, String value) {
		String prefix = e.getPrefix();
		e.setAttributeNS(W_NS, (prefix == null ? "w" : prefix) + ":" + local, value);
	}

	private static String get(Element e, String local) {
		return e == null ? "" : e.getAttributeNS(W_NS, local);
	}

	/** A copy of an element under another name, its children moved into it, standing in its place; with a new w:id */
	private Element renamed(Element e, String local) {
		Element out = element(local);
		NamedNodeMap map = e.getAttributes();
		for (int i = 0; i < map.getLength(); i++) {
			Attr a = (Attr) map.item(i);
			if ("http://www.w3.org/2000/xmlns/".equals(a.getNamespaceURI())) continue;
			if (a.getNamespaceURI() == null) out.setAttribute(a.getName(), a.getValue());
			else out.setAttributeNS(a.getNamespaceURI(), a.getName(), a.getValue());
		}
		while (e.getFirstChild() != null) out.appendChild(e.getFirstChild());
		e.getParentNode().replaceChild(out, e);
		return out;
	}

	/** Splits a run after so many characters of its text; the run made stands after it and is returned */
	private Element split(Element run, int at) {
		Element second = (Element) run.cloneNode(false);
		Element rPr = child(run, "rPr");
		if (rPr != null) second.appendChild(rPr.cloneNode(true));
		int seen = 0;
		Node c = run.getFirstChild();
		while (c != null) {
			Node following = c.getNextSibling();
			if (c.getNodeType() == Node.ELEMENT_NODE && !isW(c, "rPr")) {
				Element e = (Element) c;
				int length = textOf(e).length();
				if (seen >= at) {
					second.appendChild(e);
				} else if (seen + length > at) {
					String text = e.getTextContent();
					Element rest = (Element) e.cloneNode(false);
					e.setTextContent(text.substring(0, at - seen));
					rest.setTextContent(text.substring(at - seen));
					e.setAttributeNS(XML_NS, "xml:space", "preserve");
					rest.setAttributeNS(XML_NS, "xml:space", "preserve");
					second.appendChild(rest);
				}
				seen += length;
			}
			c = following;
		}
		run.getParentNode().insertBefore(second, run.getNextSibling());
		return second;
	}

	/** Makes a seg boundary at an offset of a paragraph's older (DEL) or newer (INS) text, in a seg of that state */
	private void cut(Para para, int state, int offset) {
		for (int i = 0; i < para.segs.size(); i++) {
			Seg seg = para.segs.get(i);
			if (seg.state != state) continue;
			int s0 = state == DEL ? seg.o0 : seg.n0;
			if (offset <= s0 || offset >= s0 + seg.text.length()) continue;
			cutSeg(para, i, offset - s0);
			return;
		}
	}

	private void cutSeg(Para para, int i, int at) {
		Seg seg = para.segs.get(i);
		if (seg.run == null || !seg.textOnly) throw new IllegalStateException("a cut in something which is not text");
		Seg second = new Seg();
		second.run = split(seg.run, at);
		second.wrapper = seg.wrapper;
		second.state = seg.state;
		second.textOnly = true;
		second.text = seg.text.substring(at);
		seg.text = seg.text.substring(0, at);
		para.segs.add(i + 1, second);
		reoffset(para);
	}

	private static void reoffset(Para para) {
		int o = 0, n = 0;
		for (Seg seg : para.segs) {
			seg.o0 = seg.state != INS ? o : -1;
			seg.n0 = seg.state != DEL ? n : -1;
			if (seg.state != INS) o += seg.text.length();
			if (seg.state != DEL) n += seg.text.length();
		}
	}

	/**
	 * T2 beside a move: the move ends its chunk but for white space, the chunk is its paragraph's last change and
	 * not its first, and the text kept right before the chunk ends in the same white space: that one is marked
	 * instead, and the one after the move kept.
	 */
	private void spaceBefore(Range r) {
		if (!EditScript.spaceBeforeLast) return;
		Para para = r.para;
		Chunk chunk = r.chunk;
		if (chunk.order == 0 || chunk.order != para.chunks.size() - 1 || r.a != chunk.a || r.b >= chunk.b) return;
		String text = para.side(r.state), space = text.substring(r.b, chunk.b);
		if (!space.trim().isEmpty()) return;
		for (Range other : para.ranges) if (other != r && other.chunk == chunk) return;
		int first = -1, lastOne = -1;
		for (int i = 0; i < para.segs.size(); i++) {
			Seg seg = para.segs.get(i);
			if (seg.state != r.state) continue;
			int s0 = r.state == DEL ? seg.o0 : seg.n0;
			if (s0 >= chunk.a && s0 < chunk.b) {
				if (first < 0) first = i;
				lastOne = i;
			}
		}
		if (first <= 0 || lastOne + 1 >= para.segs.size()) return; // (nothing kept after it: it is at the paragraph's end)
		Seg before = para.segs.get(first - 1);
		if (before.state != KEPT || before.run == null || !before.textOnly || para.segs.get(first).gapBefore || !before.text.endsWith(space)
				|| before.text.length() == space.length()) return;
		Seg after = para.segs.get(lastOne + 1);
		if (after.state != KEPT || after.gapBefore) return;
		where = describe(para);
		// the kept space before: into the chunk's first wrapper, as its first run
		cutSeg(para, first - 1, before.text.length() - space.length());
		Seg moved = para.segs.get(first);
		Seg head = para.segs.get(first + 1);
		head.wrapper.insertBefore(moved.run, head.wrapper.getFirstChild());
		moved.wrapper = head.wrapper;
		moved.state = r.state;
		if (r.state == DEL) retag(moved.run, "t", "delText");
		// the chunk's own space after the move: out of its wrapper, kept
		// (the side's text is as it was: the space now marked stood right before the chunk in it already)
		reoffset(para);
		cut(para, r.state, r.b);
		reoffset(para);
		List<Seg> tail = new ArrayList<Seg>();
		for (Seg seg : para.segs) {
			if (seg.state != r.state) continue;
			int s0 = r.state == DEL ? seg.o0 : seg.n0;
			if (s0 >= r.b && s0 < chunk.b) tail.add(seg);
		}
		for (int k = tail.size() - 1; k >= 0; k--) {
			Seg seg = tail.get(k);
			Element wrapper = seg.wrapper;
			if (seg.run.getNextSibling() != null && hasRunAfter(seg.run)) throw new IllegalStateException("white space not at its wrapper's end");
			wrapper.getParentNode().insertBefore(seg.run, wrapper.getNextSibling());
			if (child(wrapper, "r") == null) wrapper.getParentNode().removeChild(wrapper);
			seg.wrapper = null;
			seg.state = KEPT;
			if (r.state == DEL) retag(seg.run, "delText", "t");
		}
		reoffset(para);
		chunk.a -= space.length();
		chunk.b = r.b;
	}

	private static boolean hasRunAfter(Node run) {
		for (Node n = run.getNextSibling(); n != null; n = n.getNextSibling()) {
			if (isW(n, "r")) return true;
		}
		return false;
	}

	/** Renames a run's text elements: w:t to w:delText, or back */
	private void retag(Element run, String from, String to) {
		for (Node c = run.getFirstChild(); c != null; ) {
			Node following = c.getNextSibling();
			if (isW(c, from)) renamed((Element) c, to);
			c = following;
		}
	}

	/** Writes one side of a move: its text's wrappers renamed, its range's start and end */
	private void wrap(Range r) {
		Para para = r.para;
		cut(para, r.state, r.a);
		reoffset(para);
		cut(para, r.state, r.b);
		reoffset(para);
		List<Seg> covered = new ArrayList<Seg>();
		for (Seg seg : para.segs) {
			if (seg.state != r.state) continue;
			int s0 = r.state == DEL ? seg.o0 : seg.n0;
			if (s0 >= r.a && s0 + seg.text.length() <= r.b && (seg.text.length() > 0 || r.block)) covered.add(seg);
		}
		if (covered.isEmpty() && !r.block) throw new IllegalStateException("a move of no text");
		String moved = r.state == DEL ? "moveFrom" : "moveTo";
		Element author = null;
		// each wrapper holding some of it: the runs before and after go to wrappers of their own
		for (int k = 0; k < covered.size(); ) {
			Element wrapper = covered.get(k).wrapper;
			if (wrapper == null) throw new IllegalStateException("moved text outside a deletion or insertion");
			int to = k;
			while (to + 1 < covered.size() && covered.get(to + 1).wrapper == wrapper) to++;
			Element firstRun = covered.get(k).run, lastRun = covered.get(to).run;
			Element beforeW = null, afterW = null;
			for (Node c = wrapper.getFirstChild(); c != null && c != firstRun; ) {
				Node following = c.getNextSibling();
				if (c.getNodeType() == Node.ELEMENT_NODE) {
					if (beforeW == null) {
						beforeW = (Element) wrapper.cloneNode(false);
						set(beforeW, "id", String.valueOf(Differencer.getId()));
						wrapper.getParentNode().insertBefore(beforeW, wrapper);
					}
					beforeW.appendChild(c);
				}
				c = following;
			}
			for (Node c = lastRun.getNextSibling(); c != null; ) {
				Node following = c.getNextSibling();
				if (c.getNodeType() == Node.ELEMENT_NODE) {
					if (afterW == null) {
						afterW = (Element) wrapper.cloneNode(false);
						set(afterW, "id", String.valueOf(Differencer.getId()));
						wrapper.getParentNode().insertBefore(afterW, wrapper.getNextSibling());
					}
					afterW.appendChild(c);
				}
				c = following;
			}
			for (Seg seg : para.segs) {
				if (seg.wrapper != wrapper || seg.run == null) continue;
				if (seg.run.getParentNode() == beforeW) seg.wrapper = beforeW;
				else if (seg.run.getParentNode() == afterW) seg.wrapper = afterW;
			}
			Element now = renamed(wrapper, moved);
			for (Seg seg : para.segs) if (seg.wrapper == wrapper) seg.wrapper = now;
			if (r.state == DEL) {
				for (Node c = now.getFirstChild(); c != null; c = c.getNextSibling()) {
					if (!isW(c, "r")) continue;
					retag((Element) c, "delText", "t");
					retag((Element) c, "delInstrText", "instrText");
				}
			}
			r.wrappers.add(now);
			if (author == null) author = now;
			k = to + 1;
		}
		if (author == null) author = para.mark;
		// a range's wrappers which stand together are one, as Word writes them (three runs moved are one w:moveTo)
		for (int k = r.wrappers.size() - 1; k > 0; k--) {
			Element first = r.wrappers.get(k - 1), second = r.wrappers.get(k);
			if (nextElement(first) != second) continue;
			absorb(para, first, second);
			r.wrappers.remove(k);
		}
		String id = String.valueOf(Differencer.getId());
		r.start = element(moved + "RangeStart");
		set(r.start, "id", id);
		set(r.start, "author", get(author, "author"));
		set(r.start, "date", get(author, "date"));
		set(r.start, "name", r.name);
		r.end = element(moved + "RangeEnd");
		set(r.end, "id", id);
		if (r.block) {
			// its mark moves; the range starts the paragraph, and ends after it (blockRanges)
			Element now = renamed(para.mark, moved);
			para.mark = now;
			para.p.insertBefore(r.start, para.pPr.getNextSibling());
			para.p.getParentNode().insertBefore(r.end, para.p.getNextSibling());
		} else {
			Element first = r.wrappers.get(0), lastOne = r.wrappers.get(r.wrappers.size() - 1);
			first.getParentNode().insertBefore(r.start, first);
			lastOne.getParentNode().insertBefore(r.end, lastOne.getNextSibling());
		}
	}

	/**
	 * P5: paragraphs moved with their marks which stand together, in one order, on both sides are one range; an empty
	 * paragraph deleted between two of them and inserted between the same two is in it.
	 */
	private void blockRanges() {
		Map<Element, Range> fromAt = new IdentityHashMap<Element, Range>();
		for (Range[] move : moves) if (move[0].block) fromAt.put(move[0].para.p, move[0]);
		for (Range[] move : moves) {
			Range f = move[0];
			if (!f.block || f.end == null) continue;
			while (true) {
				// the next moved-from paragraph, past empty paragraphs deleted; and the same on the moved-to side
				List<Para> blanksF = new ArrayList<Para>(), blanksT = new ArrayList<Para>();
				Element nf = nextElement(f.end);
				while (nf != null && blank(paraOf.get(nf), DEL)) { blanksF.add(paraOf.get(nf)); nf = nextElement(nf); }
				Range g = nf == null ? null : fromAt.get(nf);
				if (g == null && nf != null && blanksF.isEmpty()) {
					// the paragraph after is deleted whole and its text moved to the start of the paragraph which
					// follows the moved-to ones (its mark stays a deletion): the range goes on to that text's end
					Range h = startsWith(paraOf.get(nf), DEL);
					Element nt = nextElement(f.partner.end);
					if (h != null && nt != null && h.partner == startsWith(paraOf.get(nt), INS)) {
						join(f, h);
						join(f.partner, h.partner);
					}
					break;
				}
				if (g == null || g == f || g.end == null || g.para.container != f.para.container) break;
				Element nt = nextElement(f.partner.end);
				while (nt != null && blank(paraOf.get(nt), INS)) { blanksT.add(paraOf.get(nt)); nt = nextElement(nt); }
				if (nt != g.partner.para.p || blanksF.size() != blanksT.size()) break;
				// one range: f's ends go after g's paragraph, g's markers go, g takes f's name by having none of its own
				for (Para blank : blanksF) blank.mark = renamed(blank.mark, "moveFrom");
				for (Para blank : blanksT) blank.mark = renamed(blank.mark, "moveTo");
				join(f, g);
				join(f.partner, g.partner);
			}
		}
	}

	/** The range which starts a paragraph's content (not one of a mark moved), or null */
	private static Range startsWith(Para para, int state) {
		if (para == null) return null;
		for (Range r : para.ranges) {
			if (r.block || r.state != state || r.start == null || r.start.getParentNode() != para.p) continue;
			Element before = previousElement(r.start);
			if (before == null || before == para.pPr) return r;
		}
		return null;
	}

	private static boolean blank(Para para, int state) {
		return para != null && para.blank && para.markState == state && para.mark != null && para.ranges.isEmpty();
	}

	/** g's paragraph joins f's range */
	private static void join(Range f, Range g) {
		g.start.getParentNode().removeChild(g.start);
		f.end.getParentNode().removeChild(f.end);
		Node parent = g.end.getParentNode();
		parent.replaceChild(f.end, g.end);
		g.start = null;
		g.end = null;
	}

	// ---------------------------------------------------------------- P7

	/** A run's properties as text, for comparing; "" for none */
	private static String properties(Element owner, boolean paragraph) {
		StringBuilder out = new StringBuilder();
		if (owner == null) return "";
		for (Node c = owner.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c.getNodeType() != Node.ELEMENT_NODE) continue;
			String local = c.getLocalName();
			if ("rPrChange".equals(local) || "pPrChange".equals(local)) continue;
			if (paragraph && ("rPr".equals(local) || "sectPr".equals(local))) continue;
			signature(c, out, true);
		}
		return out.toString();
	}

	/**
	 * P7: a paragraph moved whole whose formatting changed.  Both sides get the newer's runs and properties, each
	 * recording the older's.  Text only; a paragraph ending a section keeps its properties as they are.
	 * <p>
	 * (In a redline read backwards, {@link #apply(Document, boolean)}, the "from" paragraph is the newer document's
	 * and the "to" the older's: here, the one place which is about the documents, the newer's are then the from's.)
	 */
	private void format(Range from, Range to) {
		Para pf = from.para, pt = to.para;
		for (Seg seg : pf.segs) if (seg.run == null || !seg.textOnly) return;
		for (Seg seg : pt.segs) if (seg.run == null || !seg.textOnly) return;
		if (!pf.older.equals(pt.newer)) return;
		String author = get(pt.segs.get(0).wrapper, "author"), date = get(pt.segs.get(0).wrapper, "date");
		// the runs: cut both at each other's boundaries, then piece by piece
		boolean runsDiffer = false;
		for (Seg seg : pt.segs) cut(pf, DEL, seg.n0);
		reoffset(pf);
		for (Seg seg : new ArrayList<Seg>(pf.segs)) cut(pt, INS, seg.o0);
		reoffset(pt);
		if (pf.segs.size() != pt.segs.size()) throw new IllegalStateException("the two sides of a paragraph moved don't divide alike");
		for (int k = 0; k < pf.segs.size(); k++) {
			Element oldProps = child((mirrored ? pt : pf).segs.get(k).run, "rPr"), newProps = child((mirrored ? pf : pt).segs.get(k).run, "rPr");
			if (properties(oldProps, false).equals(properties(newProps, false))) continue;
			runsDiffer = true;
			for (int side = 0; side < 2; side++) {
				Element run = side == 0 ? pf.segs.get(k).run : pt.segs.get(k).run;
				Element rPr = element("rPr");
				if (newProps != null) {
					for (Node c = newProps.getFirstChild(); c != null; c = c.getNextSibling()) {
						if (c.getNodeType() == Node.ELEMENT_NODE && !isW(c, "rPrChange")) rPr.appendChild(c.cloneNode(true));
					}
				}
				Element change = element("rPrChange");
				set(change, "id", String.valueOf(Differencer.getId()));
				set(change, "author", author);
				set(change, "date", date);
				Element was = element("rPr");
				if (oldProps != null) {
					for (Node c = oldProps.getFirstChild(); c != null; c = c.getNextSibling()) {
						if (c.getNodeType() == Node.ELEMENT_NODE && !isW(c, "rPrChange")) was.appendChild(c.cloneNode(true));
					}
				}
				change.appendChild(was);
				rPr.appendChild(change);
				Element mine = child(run, "rPr");
				if (mine != null) run.replaceChild(rPr, mine);
				else run.insertBefore(rPr, run.getFirstChild());
			}
		}
		// the paragraphs' properties
		if (pf.pPr == null || pt.pPr == null || child(pf.pPr, "sectPr") != null || child(pt.pPr, "sectPr") != null) return;
		if (properties(pf.pPr, true).equals(properties(pt.pPr, true))) return;
		List<Node> older = new ArrayList<Node>(), newer = new ArrayList<Node>();
		for (Node c = (mirrored ? pt : pf).pPr.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c.getNodeType() == Node.ELEMENT_NODE && !isW(c, "rPr") && !isW(c, "pPrChange")) older.add(c);
		}
		for (Node c = (mirrored ? pf : pt).pPr.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c.getNodeType() == Node.ELEMENT_NODE && !isW(c, "rPr") && !isW(c, "pPrChange")) newer.add(c);
		}
		for (int side = 0; side < 2; side++) {
			Element pPr = side == 0 ? pf.pPr : pt.pPr;
			Element was = element("pPr");
			for (Node c : older) was.appendChild(c.cloneNode(true));
			List<Node> now = new ArrayList<Node>();
			for (Node c : newer) now.add(c.cloneNode(true));
			for (Node c = pPr.getFirstChild(); c != null; ) {
				Node following = c.getNextSibling();
				if (c.getNodeType() == Node.ELEMENT_NODE && !isW(c, "rPr")) pPr.removeChild(c);
				c = following;
			}
			Node rPr = child(pPr, "rPr");
			for (Node c : now) pPr.insertBefore(c, rPr);
			Element change = element("pPrChange");
			set(change, "id", String.valueOf(Differencer.getId()));
			set(change, "author", author);
			set(change, "date", date);
			change.appendChild(was);
			pPr.appendChild(change);
		}
	}

	// ---------------------------------------------------------------- the guard's check

	/** What is wrong with the moves as written, or null: each name on two ranges, one each way, each with its end */
	private static String check(Element root) {
		Map<String, int[]> names = new HashMap<String, int[]>();
		Map<String, Integer> open = new HashMap<String, Integer>();
		java.util.Set<String> ids = new java.util.HashSet<String>();
		for (Node n = root; n != null; n = next(n, root)) {
			if (n.getNodeType() != Node.ELEMENT_NODE || !W_NS.equals(n.getNamespaceURI())) continue;
			String local = n.getLocalName();
			if (!local.startsWith("move")) continue;
			Element e = (Element) n;
			String id = get(e, "id");
			if (local.endsWith("RangeStart")) {
				String name = get(e, "name");
				int[] count = names.get(name);
				if (count == null) names.put(name, count = new int[2]);
				count["moveFromRangeStart".equals(local) ? 0 : 1]++;
				if (!ids.add(id)) return "the w:id " + id + " is on two ranges";
				open.put(local.substring(0, local.length() - 5) + id, 1);
			} else if (local.endsWith("RangeEnd")) {
				if (open.remove(local.substring(0, local.length() - 3) + id) == null) return "a range end with no start before it (w:id " + id + ")";
			} else if (child(e, "r") == null && !isW(e.getParentNode(), "rPr")) {
				return "an empty w:" + local;
			}
		}
		if (!open.isEmpty()) return "a range with no end (" + open.keySet().iterator().next() + ")";
		for (Map.Entry<String, int[]> e : names.entrySet()) {
			if (e.getValue()[0] != 1 || e.getValue()[1] != 1) return "the move " + e.getKey() + " has not one range each way";
		}
		return null;
	}
}
