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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.transform.stream.StreamResult;

import org.docx4j.XmlUtils;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Body;
import org.docx4j.wml.Document;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.SdtBlock;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Text;
import org.docx4j.wml.Tr;
import org.junit.Test;

/**
 * In a changed range, the newer document's paragraphs are paired with the older's before their words are diffed, as
 * Word pairs them (CR-096 phase 4, sections 3.1, 3.2 and 3.4 to 3.6): two paragraphs alike enough by Word's measure, in
 * order, one with one; a paragraph with no pair is inserted or deleted whole, its mark with it.  And the paragraph
 * mark which ends a body or a cell is never inserted or deleted.  Each case round-trips exactly: accepting all changes
 * gives the newer document and rejecting them the older, paragraph by paragraph, empty paragraphs counted, each with
 * its alignment (a paragraph property) and its table depth.
 */
public class ParagraphPairingTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String SECT = "<w:sectPr><w:pgSz w:w=\"12240\" w:h=\"15840\"/></w:sectPr>";

	private static String p(String text) {
		return p(null, text);
	}

	/** A paragraph of this alignment (none if null) and text (none if empty) */
	private static String p(String jc, String text) {
		return "<w:p>" + (jc == null ? "" : "<w:pPr><w:jc w:val=\"" + jc + "\"/></w:pPr>")
				+ (text.isEmpty() ? "" : "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>") + "</w:p>";
	}

	private static String anchor(int i) {
		return p("Anchor " + i + ": this paragraph is the same in both documents, and unlike any other.");
	}

	private static String tbl(String cellContent) {
		return "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"3000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr>" + cellContent + "</w:tc></w:tr></w:tbl>";
	}

	private static String sdt(String id, String content) {
		return "<w:sdt><w:sdtPr><w:id w:val=\"" + id + "\"/></w:sdtPr><w:sdtContent>" + content + "</w:sdtContent></w:sdt>";
	}

	/** A body of these blocks, ending with its section properties */
	private static Body body(String... blocks) throws Exception {
		StringBuilder b = new StringBuilder();
		for (String block : blocks) b.append(block);
		return ((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>" + b + SECT + "</w:body></w:document>")).getBody();
	}

	/** The redline, which must hold none of the diff's own markup */
	private static String redline(Body newer, Body older) {
		StringWriter sw = new StringWriter();
		new Differencer().diff(newer, older, new StreamResult(sw), "test", GoldenOutputTest.fixedDate(), null, null);
		String out = sw.toString();
		assertFalse("diffx markup in the redline: " + out, Pattern.compile("\\sdfx:[A-Za-z]+=|<(dfx:)?(ins|del)[ >]|\\s(ins|del):[A-Za-z]+=").matcher(out).find());
		return out;
	}

	private static WordprocessingMLPackage asPackage(String redline) throws Exception {
		String xml = redline.substring(redline.indexOf("<w:body"));
		xml = xml.replaceFirst("<w:body[^>]*>", "<w:body>");
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + ">" + xml + "</w:document>"));
		return pkg;
	}

	/**
	 * Every paragraph, empty ones too: its table depth, its alignment, its text; a mark still inserted or deleted, or a
	 * property change still recorded, shown as such; a cell's end, and a control's start and end.
	 */
	private static List<String> describe(List<Object> content, int depth, List<String> out) {
		for (Object o : content) {
			Object v = XmlUtils.unwrap(o);
			if (v instanceof P) {
				P p = (P) v;
				StringBuilder s = new StringBuilder();
				for (Object item : p.getContent()) {
					Object iv = XmlUtils.unwrap(item);
					if (!(iv instanceof R)) continue;
					for (Object c : ((R) iv).getContent()) {
						Object cv = XmlUtils.unwrap(c);
						if (cv instanceof Text) s.append(((Text) cv).getValue());
					}
				}
				String jc = p.getPPr() == null || p.getPPr().getJc() == null ? "-" : p.getPPr().getJc().getVal().value();
				boolean unresolved = p.getPPr() != null && (p.getPPr().getPPrChange() != null || (p.getPPr().getRPr() != null
						&& (p.getPPr().getRPr().getIns() != null || p.getPPr().getRPr().getDel() != null)));
				out.add(depth + ":" + jc + ":" + s + (unresolved ? " UNRESOLVED" : ""));
			} else if (v instanceof Tbl) {
				for (Object r : ((Tbl) v).getContent()) {
					Object rv = XmlUtils.unwrap(r);
					if (!(rv instanceof Tr)) continue;
					for (Object c : ((Tr) rv).getContent()) {
						Object cv = XmlUtils.unwrap(c);
						if (!(cv instanceof Tc)) continue;
						describe(((Tc) cv).getContent(), depth + 1, out);
						out.add((depth + 1) + ":</tc>");
					}
				}
			} else if (v instanceof SdtBlock) {
				out.add(depth + ":<sdt>");
				describe(((SdtBlock) v).getSdtContent().getContent(), depth, out);
				out.add(depth + ":</sdt>");
			}
		}
		return out;
	}

	private static List<String> describe(Body body) {
		return describe(body.getContent(), 0, new ArrayList<String>());
	}

	/** Accepting all the redline's changes gives the newer, rejecting them the older: exactly */
	private static String roundTrips(Body newer, Body older) throws Exception {
		String redline = redline(newer, older);
		WordprocessingMLPackage accepted = asPackage(redline);
		TrackedChanges.acceptAll(accepted);
		assertEquals("accept all\n" + redline, describe(newer), describe(accepted.getMainDocumentPart().getJaxbElement().getBody()));
		WordprocessingMLPackage rejected = asPackage(redline);
		TrackedChanges.rejectAll(rejected);
		assertEquals("reject all\n" + redline, describe(older), describe(rejected.getMainDocumentPart().getJaxbElement().getBody()));
		return redline;
	}

	/** The redline's paragraphs: each its mark (INS, DEL or kept) and its text, [+inserted+] and [-deleted-] */
	private static List<String> view(String redline) throws Exception {
		List<String> out = new ArrayList<String>();
		// (a move is read as the deletion and the insertion it is: these tests are of what is paired, split and
		// marked; MovesAsWordComparesTest is of the moves, CR-096 phase 6)
		redline = redline.replace("<w:moveFrom ", "<w:del ").replace("</w:moveFrom>", "</w:del>").replace("<w:moveTo ", "<w:ins ").replace("</w:moveTo>", "</w:ins>");
		Matcher m = Pattern.compile("(?s)<w:p(?: [^>]*)?/>|<w:p[ >].*?</w:p>").matcher(redline.substring(redline.indexOf("<w:body")));
		while (m.find()) {
			String p = m.group();
			Matcher mark = Pattern.compile("(?s)<w:pPr>(?:(?!</w:pPr>).)*?<w:rPr>\\s*<w:(ins|del) ").matcher(p);
			String state = mark.find() && !p.substring(0, mark.start(1)).contains("<w:pPrChange") ? ("ins".equals(mark.group(1)) ? "INS" : "DEL") : "kept";
			StringBuilder s = new StringBuilder();
			Matcher t = Pattern.compile("(?s)<w:(ins|del) [^>]*>|</w:(ins|del)>|<w:(t|delText)[^>]*>([^<]*)</w:(?:t|delText)>").matcher(p.replaceFirst("(?s)<w:pPr>.*?</w:pPr>", ""));
			String in = "";
			while (t.find()) {
				if (t.group(1) != null) in = "ins".equals(t.group(1)) ? "+" : "-";
				else if (t.group(2) != null) in = "";
				else s.append(in.isEmpty() ? t.group(4) : "[" + in + t.group(4) + in + "]");
			}
			out.add(state + " " + s.toString().replace("+][+", "").replace("-][-", ""));
		}
		return out;
	}

	private static int count(String s, String regex) {
		Matcher m = Pattern.compile(regex).matcher(s);
		int n = 0;
		while (m.find()) n++;
		return n;
	}

	/** n made-up words, s of them (spread evenly) the same in both paragraphs, with a closing full stop */
	private static String[] sharing(int n, int s, int k) {
		StringBuilder older = new StringBuilder(), newer = new StringBuilder();
		java.util.Set<Integer> keep = new java.util.HashSet<Integer>();
		for (int i = 0; i < s; i++) keep.add((int) Math.floor((i + 0.5) * n / s));
		for (int i = 0; i < n; i++) {
			String sep = i == 0 ? "" : " ";
			older.append(sep).append("oak").append(k).append("x").append(i);
			newer.append(sep).append(keep.contains(i) ? "oak" + k + "x" + i : "elm" + k + "x" + i);
		}
		return new String[] { older + ".", newer + "." };
	}

	/**
	 * Word's threshold (section 3.2): two paragraphs of n words pair when they share 1 of 6, 2 of 10, 3 of 20 or 6 of
	 * 40, and not when they share 0 of 6, 1 of 10, 2 of 20 or 5 of 40.  3 of 20 and 6 of 40 are exactly 15%.
	 */
	@Test
	public void theThreshold() throws Exception {
		int[][] cases = { { 6, 0, 0 }, { 6, 1, 1 }, { 10, 1, 0 }, { 10, 2, 1 }, { 20, 2, 0 }, { 20, 3, 1 }, { 40, 5, 0 }, { 40, 6, 1 } };
		for (int k = 0; k < cases.length; k++) {
			String[] texts = sharing(cases[k][0], cases[k][1], k);
			Body o = body(anchor(1), p(texts[0]), anchor(2)), n = body(anchor(1), p(texts[1]), anchor(2));
			List<String> view = view(roundTrips(n, o));
			String what = cases[k][1] + " of " + cases[k][0] + ": " + view;
			if (cases[k][2] == 1) {
				assertEquals(what, 3, view.size());
				assertTrue(what, view.get(1).startsWith("kept "));
			} else {
				assertEquals(what, 4, view.size());
				assertTrue(what, view.get(1).startsWith("DEL [-oak") && view.get(2).startsWith("INS [+elm"));
			}
		}
	}

	/** A made-up word of six letters: the tag, then the number in letters */
	private static String six(char tag, int i) {
		char[] c = new char[6];
		c[0] = tag;
		for (int k = 5; k >= 1; k--) {
			c[k] = (char) ('a' + i % 26);
			i /= 26;
		}
		return new String(c);
	}

	/**
	 * Two paragraphs of six-letter words, ending with a full stop: the older of n words, the newer of m, sharing those
	 * at these positions of the older (the newer has them at the same positions, or, reversed, in the opposite order)
	 */
	private static String[] measured(int n, int m, int[] shared, boolean reversed, int k) {
		String[] older = new String[n], newer = new String[m];
		for (int i = 0; i < n; i++) older[i] = six('k', k * 100 + i);
		for (int i = 0; i < m; i++) newer[i] = six('q', k * 100 + i);
		for (int s = 0; s < shared.length; s++) {
			int at = shared[s] * m / n; // the same place in the newer, by proportion
			newer[reversed ? shared[shared.length - 1 - s] * m / n : at] = older[shared[s]];
		}
		return new String[] { String.join(" ", older) + ".", String.join(" ", newer) + "." };
	}

	private static int[] spread(int n, int s) {
		int[] out = new int[s];
		for (int i = 0; i < s; i++) out[i] = (int) Math.floor((i + 0.5) * n / s);
		return out;
	}

	/** Whether Word's measure pairs the two: one paragraph between the anchors, its mark kept; else one deleted, one inserted */
	private static void assertPaired(String what, boolean paired, String older, String newer) throws Exception {
		for (int way = 0; way < 2; way++) { // the measure is the same either way round
			Body o = body(anchor(1), p(way == 0 ? older : newer), anchor(2)), n = body(anchor(1), p(way == 0 ? newer : older), anchor(2));
			List<String> view = view(roundTrips(n, o));
			if (paired) {
				assertEquals(what + ": " + view, 3, view.size());
				assertTrue(what + ": " + view, view.get(1).startsWith("kept "));
			} else {
				assertEquals(what + ": " + view, 4, view.size());
				assertTrue(what + ": " + view, view.get(1).startsWith("DEL [-") && view.get(2).startsWith("INS [+"));
			}
		}
	}

	/**
	 * Word's measure (section 3.4): the tokens two paragraphs have in common, in order, weighed by their characters,
	 * over the longer paragraph's characters; a pair needs 2/15.  Each case is as Word paired it, or didn't.
	 */
	@Test
	public void wordsMeasure() throws Exception {
		int k = 0;
		// equal lengths, between 12.5% and 15% of the words: all pair (25 characters of 181, the least Word paired)
		for (int[] c : new int[][] { { 30, 4 }, { 36, 5 }, { 44, 6 }, { 50, 7 } }) {
			String[] t = measured(c[0], c[0], spread(c[0], c[1]), false, k++);
			assertPaired(c[1] + " of " + c[0], true, t[0], t[1]);
		}
		// ... and 5 of 40 doesn't (31 characters of 241, the most Word didn't pair), nor 2 of 20
		String[] t = measured(40, 40, spread(40, 5), false, k++);
		assertPaired("5 of 40", false, t[0], t[1]);
		t = measured(20, 20, spread(20, 2), false, k++);
		assertPaired("2 of 20", false, t[0], t[1]);
		// unequal lengths, 40 words against 10: the share is of the longer, so 5 shared (31 of 241) don't pair, 6 do
		t = measured(40, 10, spread(40, 5), false, k++);
		assertPaired("5 shared, 40 against 10", false, t[0], t[1]);
		t = measured(40, 10, spread(40, 6), false, k++);
		assertPaired("6 shared, 40 against 10", true, t[0], t[1]);
		// order: four words of 20 shared pair in order, and don't in the opposite order
		t = measured(20, 20, spread(20, 4), false, k++);
		assertPaired("4 of 20 in order", true, t[0], t[1]);
		t = measured(20, 20, spread(20, 4), true, k++);
		assertPaired("4 of 20 reversed", false, t[0], t[1]);
		// a repeated word counts each time: one word, three times on each side, of 20
		String[] older = new String[20], newer = new String[20];
		for (int i = 0; i < 20; i++) {
			boolean repeat = i == 3 || i == 10 || i == 16;
			older[i] = repeat ? "kmoose" : six('k', 9000 + i);
			newer[i] = repeat ? "kmoose" : six('q', 9000 + i);
		}
		assertPaired("a word three times of 20", true, String.join(" ", older) + ".", String.join(" ", newer) + ".");
		// punctuation counts: one word of 10 shared doesn't pair; one word and three commas does
		assertPaired("1 of 10", false, "kaaaaa kaaaab kaaaac kaaaad kaaaae kaaaaf kaaaag kaaaah kaaaai kaaaaj.",
				"kaaaaa qaaaab qaaaac qaaaad qaaaae qaaaaf qaaaag qaaaah qaaaai qaaaaj.");
		assertPaired("1 of 10 and three commas", true, "kaaaaa, kaaaab, kaaaac, kaaaad kaaaae kaaaaf kaaaag kaaaah kaaaai kaaaaj.",
				"kaaaaa, qaaaab, qaaaac, qaaaad qaaaae qaaaaf qaaaag qaaaah qaaaai qaaaaj.");
		// numbers count as words do: one word and three numbers shared, of 10 words and 3 numbers
		assertPaired("1 of 10 and three numbers", true, "kaaaaa 1250 kaaaab 3750 kaaaac 4125 kaaaad kaaaae kaaaaf kaaaag kaaaah kaaaai kaaaaj.",
				"kaaaaa 1250 qaaaab 3750 qaaaac 4125 qaaaad qaaaae qaaaaf qaaaag qaaaah qaaaai qaaaaj.");
	}

	/**
	 * A paragraph emptied keeps its mark, its text deleted, its older properties recorded, as Word writes it; an empty
	 * one filled is deleted, and the new one inserted
	 */
	@Test
	public void aParagraphEmptiedAndOneFilled() throws Exception {
		Body full = body(anchor(1), p("left", "Kaaaaa kaaaab kaaaac kaaaad kaaaae."), anchor(2));
		Body empty = body(anchor(1), p("right", ""), anchor(2));
		String emptied = roundTrips(empty, full);
		assertEquals(java.util.Arrays.asList("kept Anchor 1: this paragraph is the same in both documents, and unlike any other.",
				"kept [-Kaaaaa kaaaab kaaaac kaaaad kaaaae.-]", "kept Anchor 2: this paragraph is the same in both documents, and unlike any other."), view(emptied));
		assertEquals(emptied, 1, count(emptied, "<w:pPrChange "));
		List<String> filled = view(roundTrips(full, empty));
		assertEquals(filled.toString(), 4, filled.size());
		assertEquals("DEL ", filled.get(1));
		assertEquals("INS [+Kaaaaa kaaaab kaaaac kaaaad kaaaae.+]", filled.get(2));
		// emptied among others: the older's last unpaired paragraph and the newer's first, empty
		Body o = body(anchor(1), p("left", "Kaaaaa kaaaab kaaaac."), p("center", "Kaaaad kaaaae kaaaaf."), anchor(2));
		Body n = body(anchor(1), p("right", ""), p("both", "Qaaaaa qaaaab qaaaac!"), anchor(2));
		assertEquals(java.util.Arrays.asList("DEL [-Kaaaaa kaaaab kaaaac.-]", "kept [-Kaaaad kaaaae kaaaaf.-]", "INS [+Qaaaaa qaaaab qaaaac!+]"),
				view(roundTrips(n, o)).subList(1, 4));
	}

	/**
	 * The last paragraph replaced by one it shares nothing with: one paragraph, the older's text deleted and then the
	 * newer's inserted, as Word writes it, not the two diffed word by word on the spaces they share
	 */
	@Test
	public void theLastParagraphReplacedIsDeletedThenInserted() throws Exception {
		Body o = body(anchor(1), p("right", "Kaaaaa kaaaab kaaaac kaaaad kaaaae kaaaaf."));
		Body n = body(anchor(1), p("center", "Qaaaaa qaaaab qaaaac qaaaad qaaaae qaaaaf!"));
		List<String> view = view(roundTrips(n, o));
		assertEquals("kept [-Kaaaaa kaaaab kaaaac kaaaad kaaaae kaaaaf.-][+Qaaaaa qaaaab qaaaac qaaaad qaaaae qaaaaf!+]", view.get(1));
		// in a cell too
		String redline = roundTrips(body(anchor(1), tbl(p("center", "Qaaaaa qaaaab qaaaac!")), anchor(2)), body(anchor(1), tbl(p("right", "Kaaaaa kaaaab kaaaac.")), anchor(2)));
		assertTrue(redline, view(redline).contains("kept [-Kaaaaa kaaaab kaaaac.-][+Qaaaaa qaaaab qaaaac!+]"));
		// two alike enough to be a pair are still diffed
		view = view(roundTrips(body(anchor(1), p("left", "Qzzzzz qzzzzy!"), p("center", "Kaaaaa kaaaab kaaaac kaaaad qaaaae!")),
				body(anchor(1), p("left", "Kzzzzz kzzzzy."), p("right", "Kaaaaa kaaaab kaaaac kaaaad kaaaae."))));
		assertTrue(view.toString(), view.get(view.size() - 1).startsWith("kept Kaaaaa kaaaab kaaaac kaaaad "));
	}

	/**
	 * Both tails changed, the newer's of several blocks: the older's last paragraph's text is deleted at the head of
	 * the newer's first paragraph, whose mark is inserted, and the newer's last keeps the mark with only its own text,
	 * as Word writes them (older P Q, newer R S: P deleted; Q's text then R's, mark inserted; S)
	 */
	@Test
	public void bothTailsChangedTheNewerOfSeveralBlocks() throws Exception {
		String P = p("left", "Kaaaaa kaaaab kaaaac."), Q = p("right", "Kaaaad kaaaae kaaaaf.");
		String R = p("center", "Qaaaaa qaaaab qaaaac!"), S = p("both", "Qaaaad qaaaae qaaaaf!");
		List<String> expected = java.util.Arrays.asList("DEL [-Kaaaaa kaaaab kaaaac.-]", "INS [-Kaaaad kaaaae kaaaaf.-][+Qaaaaa qaaaab qaaaac!+]",
				"kept [+Qaaaad qaaaae qaaaaf!+]");
		String redline = roundTrips(body(anchor(1), R, S), body(anchor(1), P, Q));
		assertEquals(expected, view(redline).subList(1, 4));
		// the first of the new keeps its own alignment; the last records the older last's
		assertTrue(redline, Pattern.compile("(?s)<w:jc [^>]*w:val=\"both\"/>\\s*<w:pPrChange [^>]*>\\s*<w:pPr>\\s*<w:jc [^>]*w:val=\"right\"/>").matcher(redline).find());
		assertEquals(redline, 1, count(redline, "<w:pPrChange "));
		// with no paragraph in both documents
		assertEquals(expected, view(roundTrips(body(R, S), body(P, Q))));
		// with a table between the new paragraphs, and three new blocks
		redline = roundTrips(body(anchor(1), R, tbl(p("Qcelll qcellm!")), S), body(anchor(1), P, Q));
		assertEquals(expected, view(redline.replaceAll("(?s)<w:tbl[ >].*?</w:tbl>", "")).subList(1, 4));
		// in a cell
		redline = roundTrips(body(anchor(1), tbl(R + S), anchor(2)), body(anchor(1), tbl(P + Q), anchor(2)));
		assertEquals(expected, view(redline).subList(1, 4));
		// the newer's tail one block: the two last are one paragraph, the older's text deleted, then the newer's inserted
		assertEquals(java.util.Arrays.asList("DEL [-Kaaaaa kaaaab kaaaac.-]", "kept [-Kaaaad kaaaae kaaaaf.-][+Qaaaaa qaaaab qaaaac!+]"),
				view(roundTrips(body(anchor(1), R), body(anchor(1), P, Q))).subList(1, 3));
	}

	/** A new paragraph before an edited one (section 2.6): inserted whole, its own mark inserted; the edited one paired */
	@Test
	public void aParagraphInsertedBeforeAnEditedOne() throws Exception {
		Body o = body(anchor(1), p("(c) Late delivery of the goods by the Supplier."), p("Section 4: Remedies"), anchor(2));
		Body n = body(anchor(1), p("(b) Any claim arising from the Buyer's specifications; and"),
				p("(c) Late delivery of the goods by the Supplier, as notified."), p("Section 4: Remedies"), anchor(2));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 5, view.size());
		assertEquals("INS [+(b) Any claim arising from the Buyer's specifications; and+]", view.get(1));
		assertTrue(view.toString(), view.get(2).startsWith("kept (c) Late delivery of the goods by the"));
	}

	/** A paragraph deleted before, or after, an edited one: deleted whole, and the edited one paired */
	@Test
	public void aParagraphDeletedBesideAnEditedOne() throws Exception {
		Body o = body(anchor(1), p("Clause one: the Supplier delivers the goods to the site."),
				p("Clause two: the Buyer pays within thirty days of delivery."), anchor(2),
				p("Clause three: risk passes on delivery to the Buyer."), p("Clause four: title passes on payment in full."), anchor(3));
		Body n = body(anchor(1), p("Clause two: the Buyer pays within forty days of delivery."), anchor(2),
				p("Clause three: risk passes on acceptance by the Buyer."), anchor(3));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 7, view.size());
		assertEquals("DEL [-Clause one: the Supplier delivers the goods to the site.-]", view.get(1));
		assertTrue(view.toString(), view.get(2).startsWith("kept Clause two: the Buyer pays within "));
		assertTrue(view.toString(), view.get(4).startsWith("kept Clause three: risk passes on "));
		assertEquals("DEL [-Clause four: title passes on payment in full.-]", view.get(5));
	}

	/** A new paragraph before a heavily edited one which it also resembles: the likelier pair is made */
	@Test
	public void aParagraphInsertedBeforeAHeavilyEditedOne() throws Exception {
		Body o = body(anchor(1), p("Clause five: either party may terminate on ninety days written notice to the other."), anchor(2));
		Body n = body(anchor(1), p("Clause 5A: the parties shall first attempt to resolve any dispute by negotiation."),
				p("Clause five: the Buyer may cancel on sixty days notice given in writing."), anchor(2));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 4, view.size());
		assertEquals("INS [+Clause 5A: the parties shall first attempt to resolve any dispute by negotiation.+]", view.get(1));
		assertTrue(view.toString(), view.get(2).startsWith("kept Clause five: "));
	}

	/** One paragraph split in two, both halves edited: the older pairs with the first, and the second is inserted whole */
	@Test
	public void aSplitWithBothHalvesEdited() throws Exception {
		Body o = body(anchor(1), p("The Supplier warrants that the goods are new and of merchantable quality and that they conform to the specification in every respect."), anchor(2));
		Body n = body(anchor(1), p("The Supplier warrants that the goods are new and of satisfactory quality."),
				p("It also warrants that they conform to the agreed specification in all material respects."), anchor(2));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 4, view.size());
		assertTrue(view.toString(), view.get(1).startsWith("kept The Supplier warrants that the goods are new and of"));
		assertEquals("INS [+It also warrants that they conform to the agreed specification in all material respects.+]", view.get(2));
	}

	// --- a paragraph split, or paragraphs merged (phase 4b) ----------------------------------------------------

	/** Three sentences of ten made-up words, each word five letters */
	private static final String S1 = "alban berol cadiz dorne elmar fosca girta holme ivrea jurat.",
			S2 = "kelso lumen mirza norba oswin pradu quila rhone salva tigre.",
			S3 = "ulmer varna welby xenia yarra zobel adige bursa corfu dalat.";

	/** A paragraph of this alignment (none if null) holding this content (runs) */
	private static String pr(String jc, String content) {
		return "<w:p>" + (jc == null ? "" : "<w:pPr><w:jc w:val=\"" + jc + "\"/></w:pPr>") + content + "</w:p>";
	}

	private static String r(String rPr, String text) {
		return "<w:r>" + (rPr == null ? "" : "<w:rPr>" + rPr + "</w:rPr>") + "<w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	/** Whether any paragraph of the redline is inserted or deleted whole: its mark, and all of its text */
	private static boolean anyWhole(List<String> view) {
		for (String line : view) {
			if (line.matches("INS \\[\\+[^\\[\\]]+\\+\\]") || line.matches("DEL \\[-[^\\[\\]]+-\\]")) return true;
		}
		return false;
	}

	/**
	 * A split and a merge, nothing else edited, as Word marks them (section 3.1): the first part's mark inserted and
	 * the space which joined the two deleted, at its end; the first paragraph's mark deleted and a space inserted, at
	 * the head of the second.  The last part keeps the mark and records the older's alignment.
	 */
	@Test
	public void aSplitAndAMergeAsWordMarksThem() throws Exception {
		Body o = body(anchor(1), p("left", "This paragraph is one sentence here. In the newer document this second sentence is its own paragraph."),
				anchor(2), p("center", "These two short paragraphs"), p("right", "become one in the newer document."), anchor(3));
		Body n = body(anchor(1), p("left", "This paragraph is one sentence here."), p("both", "In the newer document this second sentence is its own paragraph."),
				anchor(2), p("right", "These two short paragraphs become one in the newer document."), anchor(3));
		String redline = roundTrips(n, o);
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)),
				"INS This paragraph is one sentence here.[- -]", "kept In the newer document this second sentence is its own paragraph.",
				"kept " + text(anchor(2)),
				"DEL These two short paragraphs", "kept [+ +]become one in the newer document.",
				"kept " + text(anchor(3))), view(redline));
		assertEquals(redline, 1, count(redline, "<w:pPrChange ")); // the split's last part: both, was left
	}

	private static String text(String paragraph) {
		return paragraph.replaceAll("<[^>]+>", "");
	}

	/**
	 * A split and a merge with a word of one half changed (section 3.4, S1 to S4): Word marks the split or the merge,
	 * and the word; the unedited half's text is all kept.
	 */
	@Test
	public void aSplitOrMergeWithOneHalfEdited() throws Exception {
		String e1 = S1.replace("fosca", "fusco"), e2 = S2.replace("pradu", "prida");
		// S1, S2: split, the first half edited; the second
		for (int c = 0; c < 2; c++) {
			Body o = body(anchor(1), p("left", S1 + " " + S2), anchor(2));
			Body n = body(anchor(1), p("center", c == 0 ? e1 : S1), p("right", c == 0 ? S2 : e2), anchor(2));
			List<String> view = view(roundTrips(n, o));
			assertEquals(view.toString(), 4, view.size());
			if (c == 0) {
				assertTrue(view.toString(), view.get(1).startsWith("INS alban berol cadiz dorne elmar [") && view.get(1).endsWith("] girta holme ivrea jurat.[- -]"));
				assertTrue(view.toString(), view.get(1).contains("[-fosca-]") && view.get(1).contains("[+fusco+]"));
				assertEquals("kept " + S2, view.get(2));
			} else {
				assertEquals("INS " + S1 + "[- -]", view.get(1));
				assertTrue(view.toString(), view.get(2).startsWith("kept kelso lumen mirza norba oswin [") && view.get(2).endsWith("] quila rhone salva tigre."));
				assertTrue(view.toString(), view.get(2).contains("[-pradu-]") && view.get(2).contains("[+prida+]"));
			}
		}
		// S3, S4: merged, the first half edited; the second
		for (int c = 0; c < 2; c++) {
			Body o = body(anchor(1), p("center", S1), p("right", S2), anchor(2));
			Body n = body(anchor(1), p("left", (c == 0 ? e1 : S1) + " " + (c == 0 ? S2 : e2)), anchor(2));
			List<String> view = view(roundTrips(n, o));
			assertEquals(view.toString(), 4, view.size());
			if (c == 0) {
				assertTrue(view.toString(), view.get(1).startsWith("DEL alban berol cadiz dorne elmar [") && view.get(1).endsWith("] girta holme ivrea jurat."));
				assertTrue(view.toString(), view.get(1).contains("[-fosca-]") && view.get(1).contains("[+fusco+]"));
				assertEquals("kept [+ +]" + S2, view.get(2));
			} else {
				assertEquals("DEL " + S1, view.get(1));
				assertTrue(view.toString(), view.get(2).startsWith("kept [+ +]kelso lumen mirza norba oswin [") && view.get(2).endsWith("] quila rhone salva tigre."));
				assertTrue(view.toString(), view.get(2).contains("[-pradu-]") && view.get(2).contains("[+prida+]"));
			}
		}
	}

	/** A sentence with k of its ten words replaced, from its second */
	private static String edited(String sentence, int k) {
		String[] words = sentence.substring(0, sentence.length() - 1).split(" ");
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < words.length; i++) b.append(i == 0 ? "" : " ").append(i >= 1 && i <= k ? "zz" + i + "qq" : words[i]);
		return b + ".";
	}

	/**
	 * The (provisional) constant, as Word's round on splits and merges bounds it (section 3.6): a part after the first
	 * must be found in its slice at 17/20 of the longer of the two.  With 1 of its 10 five-letter words replaced, 46
	 * characters of 51 are (0.90): a split, or a merge, as Word marks it.  With 2 replaced, 41 of 51 (0.80), or 3 or
	 * 7, it stays a paragraph inserted or deleted whole beside the pair, as Word writes it.
	 */
	@Test
	public void howMuchOfALaterPartMayBeEdited() throws Exception {
		assertTrue(Docx4jDriver.continues(46, 51, 51));
		assertFalse(Docx4jDriver.continues(41, 51, 51));
		assertTrue(Docx4jDriver.continues(17, 20, 20));
		assertFalse(Docx4jDriver.continues(17, 20, 21)); // over the longer of the two
		for (int k : new int[] { 1, 2, 3, 7 }) {
			Body o = body(anchor(1), p("left", S1 + " " + S2), anchor(2));
			Body n = body(anchor(1), p("center", S1), p("right", edited(S2, k)), anchor(2));
			List<String> view = view(roundTrips(n, o));
			assertEquals(view.toString(), 4, view.size());
			if (k == 1) {
				assertEquals("INS " + S1 + "[- -]", view.get(1));
				assertTrue(view.toString(), view.get(2).startsWith("kept kelso ") && view.get(2).endsWith(" mirza norba oswin pradu quila rhone salva tigre."));
			} else {
				assertTrue(view.toString(), view.get(1).startsWith("kept " + S1.substring(0, S1.length() - 1)));
				assertEquals("INS [+" + edited(S2, k) + "+]", view.get(2));
			}
			// merged
			view = view(roundTrips(o, n));
			assertEquals(view.toString(), 4, view.size());
			if (k == 1) {
				assertEquals("DEL " + S1, view.get(1));
				assertTrue(view.toString(), view.get(2).startsWith("kept [+ +]kelso ") && view.get(2).endsWith(" mirza norba oswin pradu quila rhone salva tigre."));
			} else {
				assertTrue(view.toString(), view.get(1).startsWith("kept " + S1.substring(0, S1.length() - 1)));
				assertEquals("DEL [-" + edited(S2, k) + "-]", view.get(2));
			}
		}
	}

	/**
	 * The first part is not held to that (section 3.6): with 5 of its 10 words replaced and the second part intact,
	 * Word marks a split, and a merge likewise.  (The pairing pairs the paragraph cut with the intact part, which is
	 * the more alike: the parts are tested in document order whichever was paired.)
	 */
	@Test
	public void theFirstPartNeedOnlyPair() throws Exception {
		for (int k : new int[] { 3, 5 }) {
			Body o = body(anchor(1), p("left", S1 + " " + S2), anchor(2));
			Body n = body(anchor(1), p("center", edited(S1, k)), p("right", S2), anchor(2));
			List<String> view = view(roundTrips(n, o));
			assertEquals(view.toString(), 4, view.size());
			assertTrue(view.toString(), view.get(1).startsWith("INS alban [") && view.get(1).endsWith(" jurat.[- -]"));
			assertEquals("kept " + S2, view.get(2));
			view = view(roundTrips(o, n));
			assertEquals(view.toString(), 4, view.size());
			assertTrue(view.toString(), view.get(1).startsWith("DEL alban [") && view.get(1).endsWith(" jurat."));
			assertEquals("kept [+ +]" + S2, view.get(2));
		}
	}

	/**
	 * Three sentences become two paragraphs, the third deleted: not a split (section 3.6).  The last part's slice runs
	 * to the paragraph's end, so the second paragraph measures 0.5 against the two sentences left.  Word keeps the
	 * first sentence, writes the second paragraph as a move and deletes the third; without moves, a pair and a
	 * paragraph inserted whole.  Two paragraphs become one with a third sentence added at its end likewise.
	 */
	@Test
	public void threeSentencesIntoTwoParagraphsIsNotASplit() throws Exception {
		Body o = body(anchor(1), p("left", S1 + " " + S2 + " " + S3), anchor(2));
		Body n = body(anchor(1), p("center", S1), p("right", S2), anchor(2));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 4, view.size());
		assertTrue(view.toString(), view.get(1).startsWith("kept " + S1.substring(0, S1.length() - 1)));
		assertEquals("INS [+" + S2 + "+]", view.get(2));
		view = view(roundTrips(o, n));
		assertEquals(view.toString(), 4, view.size());
		assertTrue(view.toString(), view.get(1).startsWith("kept " + S1.substring(0, S1.length() - 1)));
		assertEquals("DEL [-" + S2 + "-]", view.get(2));
	}

	/**
	 * Text deleted where a split's parts met is the first part's, and doesn't count against the second: a sentence
	 * deleted between the halves is still a split, as Word marks it (section 3.6).  Merged, text inserted where the
	 * paragraphs join heads the second paragraph, and doesn't count against it either: Word marks a merge with two
	 * words inserted there.
	 */
	@Test
	public void textDeletedOrInsertedWhereThePartsMeet() throws Exception {
		Body o = body(anchor(1), p("left", S1 + " " + S3 + " " + S2), anchor(2));
		Body n = body(anchor(1), p("center", S1), p("right", S2), anchor(2));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "INS " + S1 + "[- " + S3 + " -]", "kept " + S2, "kept " + text(anchor(2))),
				view(roundTrips(n, o)));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "DEL " + S1, "kept [+ " + S3 + " +]" + S2, "kept " + text(anchor(2))),
				view(roundTrips(o, n)));
		o = body(anchor(1), p("center", S1), p("right", S2), anchor(2));
		n = body(anchor(1), p("left", S1 + " wyvern zephyr " + S2), anchor(2));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "DEL " + S1, "kept [+ wyvern zephyr +]" + S2, "kept " + text(anchor(2))),
				view(roundTrips(n, o)));
	}

	/**
	 * A new paragraph inserted between the parts: still a split (section 3.6).  The first part's mark is inserted, the
	 * new paragraph is inserted whole, and the second part keeps the mark.  A merge with a paragraph deleted between
	 * the two is the mirror.
	 */
	@Test
	public void aParagraphBetweenTheParts() throws Exception {
		String x = p("both", "Quite another paragraph, of its own words!");
		Body o = body(anchor(1), p("left", S1 + " " + S2), anchor(2));
		Body n = body(anchor(1), p("center", S1), x, p("right", S2), anchor(2));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "INS " + S1 + "[- -]", "INS [+" + text(x) + "+]", "kept " + S2,
				"kept " + text(anchor(2))), view(roundTrips(n, o)));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "DEL " + S1, "DEL [-" + text(x) + "-]", "kept [+ +]" + S2,
				"kept " + text(anchor(2))), view(roundTrips(o, n)));
		// three parts, a paragraph between the second and the third, and an empty one between the first two
		o = body(anchor(1), p("left", S1 + " " + S2 + " " + S3), anchor(2));
		n = body(anchor(1), p("center", S1), p(""), p("right", S2), x, p("start", S3), anchor(2));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "INS " + S1 + "[- -]", "INS ", "INS " + S2 + "[- -]",
				"INS [+" + text(x) + "+]", "kept " + S3, "kept " + text(anchor(2))), view(roundTrips(n, o)));
	}

	/**
	 * A first part reached across another paragraph gets no allowance: a new paragraph two places before the pair,
	 * sharing two words of ten with the start of the paragraph cut, is not its first part (it is inserted whole, and
	 * the older's first sentence is deleted in the pair).  Right before the pair, it is: the first part need only pair
	 * with its slice.
	 */
	@Test
	public void aFirstPartAcrossAnotherParagraph() throws Exception {
		String u = "alban berol hakim ingot jalop kapok lemur mango nadir okapi.", x = p("both", "Quite another paragraph, of its own words!");
		Body o = body(anchor(1), p("left", S1 + " " + S2), anchor(2));
		Body n = body(anchor(1), p("center", u), x, p("right", S2), anchor(2));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "INS [+" + u + "+]", "INS [+" + text(x) + "+]", "kept [-" + S1 + " -]" + S2,
				"kept " + text(anchor(2))), view(roundTrips(n, o)));
		n = body(anchor(1), p("center", u), p("right", S2), anchor(2));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 4, view.size());
		// (one deletion, then one insertion, since CR-096 phase 5: the older's words and the space which joined the parts,
		// then the newer's)
		assertEquals("INS alban berol [-cadiz dorne elmar fosca girta holme ivrea jurat. -][+hakim ingot jalop kapok lemur mango nadir okapi.+]", view.get(1));
		assertEquals("kept " + S2, view.get(2));
	}

	/**
	 * A new paragraph between the parts which shares a few words with the first part's text (three of its twelve) is
	 * not the first part: standing right before the second part it would pass as one, which need only pair with its
	 * slice, but the paragraph before it, which is that text, is the first part (section 3.6: the first part's mark
	 * inserted, the new paragraph inserted whole, the second part keeping the mark).  A merge is the mirror.  Whichever
	 * part the pairing paired: with the first part edited, it is the second.
	 */
	@Test
	public void aParagraphBetweenThePartsSharingWordsWithTheFirst() throws Exception {
		String weak = "alban berol cadiz hakim ingot jalop kapok lemur mango nadir okapi quern.", x = p("both", weak);
		for (String first : new String[] { S1, S1.replace("fosca", "fusco") }) {
			Body o = body(anchor(1), p("left", S1 + " " + S2), anchor(2));
			Body n = body(anchor(1), p("center", first), x, p("right", S2), anchor(2));
			List<String> view = view(roundTrips(n, o));
			assertEquals(view.toString(), 5, view.size());
			assertTrue(view.toString(), view.get(1).startsWith("INS alban berol cadiz dorne elmar ") && view.get(1).endsWith(" girta holme ivrea jurat.[- -]"));
			assertEquals("INS [+" + weak + "+]", view.get(2));
			assertEquals("kept " + S2, view.get(3));
			view = view(roundTrips(o, n));
			assertEquals(view.toString(), 5, view.size());
			assertTrue(view.toString(), view.get(1).startsWith("DEL alban berol cadiz dorne elmar ") && view.get(1).endsWith(" girta holme ivrea jurat."));
			assertEquals("DEL [-" + weak + "-]", view.get(2));
			assertEquals("kept [+ +]" + S2, view.get(3));
		}
		// with no paragraph before it which is the first part, the one right before the second part still is
		Body o = body(anchor(1), p("left", S1 + " " + S2), anchor(2));
		Body n = body(anchor(1), p("both", "Quite another paragraph, of its own words!"), x, p("right", S2), anchor(2));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 5, view.size());
		assertEquals("INS [+Quite another paragraph, of its own words!+]", view.get(1));
		assertTrue(view.toString(), view.get(2).startsWith("INS alban berol cadiz [-dorne ") && view.get(3).equals("kept " + S2));
	}

	private static String words(String stem, int n) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < n; i++) b.append(i == 0 ? "" : " ").append(stem).append((char) ('a' + i % 26)).append((char) ('a' + i / 26));
		return b.toString();
	}

	/**
	 * Paragraphs align by their content (CR-096 5b, R14): a two-letter paragraph on both sides of a long paragraph
	 * which both documents have doesn't take its place.  The long one stays; until then it was deleted and inserted
	 * again, to keep two letters.
	 */
	@Test
	public void aShortParagraphDoesNotTakeAnUnchangedOnesPlace() throws Exception {
		String kept = p("This long paragraph is in both documents and stands between two short ones, " + words("mid", 12) + ".");
		Body o = body(anchor(1), p("A paragraph of the older document, which the newer cuts down: " + words("gone", 20) + "."), kept, p("Ab"), anchor(2));
		Body n = body(anchor(1), p("Ab"), kept, p("Ab and a good deal added to it by the newer document, " + words("come", 12) + "."), anchor(2));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 1, java.util.Collections.frequency(view, "kept " + text(kept)));
		for (String line : view) assertFalse(view.toString(), !line.startsWith("kept ") && line.contains("stands between two short ones"));
	}

	/**
	 * Two body paragraphs are a pair where one is exactly the other's first whole sentence or sentences, or its last
	 * (CR-096 5c, R15 as revised): the sentences kept and the rest deleted (a cut) or inserted (an extension),
	 * however little of the longer the shorter is; from two words.  Not a cut in the middle of a sentence, nor to a
	 * middle sentence, nor to words with no full stop, nor in a cell: those are written whole.
	 */
	@Test
	public void aParagraphAndItsFirstOrLastSentences() throws Exception {
		String rest = " " + words("rest", 60) + ".";
		for (String first : new String[] { "Marbun delko vantis the orrin pelda sumet kesh.", "Torvan lisk orden!", "Torvan lisk." }) {
			Body cut = body(anchor(1), p(first), anchor(2)), all = body(anchor(1), p(first + rest), anchor(2));
			assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "kept " + first + "[-" + rest + "-]", "kept " + text(anchor(2))), view(roundTrips(cut, all)));
			// extended from them
			assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "kept " + first + "[+" + rest + "+]", "kept " + text(anchor(2))), view(roundTrips(all, cut)));
			// with long neighbours
			String before = p(words("fore", 70) + "."), after = p(words("aft", 70) + ".");
			assertEquals("kept " + first + "[-" + rest + "-]",
					view(roundTrips(body(anchor(1), before, p(first), after, anchor(2)), body(anchor(1), before, p(first + rest), after, anchor(2)))).get(2));
			// in a cell: whole
			List<String> cell = view(roundTrips(body(anchor(1), tbl(p(first)), anchor(2)), body(anchor(1), tbl(p(first + rest)), anchor(2))));
			assertEquals(cell.toString(), 3, cell.size());
			assertEquals("kept [-" + first + rest + "-][+" + first + "+]", cell.get(1));
		}
		// the last sentences
		String lead = words("lead", 60) + ". ", last = "Torvan lisk orden marbun.";
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "kept [-" + lead + "-]" + last, "kept " + text(anchor(2))),
				view(roundTrips(body(anchor(1), p(last), anchor(2)), body(anchor(1), p(lead + last), anchor(2)))));
		// whole: cut in the middle of a sentence (no full stop); a middle sentence; one long word; one word and its stop
		// (unmeasured); two letters
		String[][] whole = {
				{ "Marbun delko vantis the orrin pelda sumet kesh dosk", "Marbun delko vantis the orrin pelda sumet kesh dosk and" + rest },
				{ "Torvan lisk orden marbun.", words("lead", 30) + ". Torvan lisk orden marbun. " + words("trail", 30) + "." },
				{ "Marbundelkovantisorrinpeldasumetkeshdosk", "Marbundelkovantisorrinpeldasumetkeshdosk" + rest },
				{ "Stop.", "Stop." + rest },
				{ "Ab", "Ab" + rest } };
		for (String[] c : whole) {
			List<String> view = view(roundTrips(body(anchor(1), p(c[0]), anchor(2)), body(anchor(1), p(c[1]), anchor(2))));
			assertEquals(view.toString(), java.util.Arrays.asList("kept " + text(anchor(1)), "DEL [-" + c[1] + "-]", "INS [+" + c[0] + "+]", "kept " + text(anchor(2))), view);
		}
		// eight sentences, the first kept as a paragraph and the others made paragraphs of their own: the first is
		// paired (its rest deleted), the others inserted whole.  (Word writes them as moves.)  It is not a split.
		StringBuilder all = new StringBuilder();
		List<String> sentences = new ArrayList<String>();
		for (int k = 0; k < 8; k++) {
			sentences.add(words("sen" + (char) ('a' + k), 6) + ".");
			all.append(k == 0 ? "" : " ").append(sentences.get(k));
		}
		List<String> blocks = new ArrayList<String>();
		blocks.add(anchor(1));
		for (String sentence : sentences) blocks.add(p(sentence));
		blocks.add(anchor(2));
		List<String> view = view(roundTrips(body(blocks.toArray(new String[0])), body(anchor(1), p(all.toString()), anchor(2))));
		assertEquals(view.toString(), 10, view.size());
		assertTrue(view.toString(), view.get(1).startsWith("kept " + sentences.get(0) + "[- "));
		for (int k = 1; k < 8; k++) assertEquals("INS [+" + sentences.get(k) + "+]", view.get(k + 1));
	}

	/**
	 * A paragraph cut to its first whole sentences, or extended from them, is a pair only directly after an unchanged
	 * paragraph (CR-096 5d, section 3.12): one in both documents with no change, an empty one too.  After a paragraph
	 * edited by one word, a rewritten, an inserted or a deleted one, or at the body's start, the two are written
	 * whole.  One cut to its last sentences is a pair whatever stands before it.
	 */
	@Test
	public void aFirstPartNeedsAnUnchangedParagraphBefore() throws Exception {
		String first = "Torvan lisk orden.", rest = " " + words("rest", 60) + ".";
		String b = words("fore", 30) + ".", edited = b.replace("foreca", "furica"), other = words("unlike", 25) + ".";
		String[] a = { "kept " + text(anchor(1)), "kept " + text(anchor(2)) };
		// an empty paragraph before, the same in both: a pair
		assertEquals(java.util.Arrays.asList(a[0], "kept ", "kept " + first + "[-" + rest + "-]", a[1]),
				view(roundTrips(body(anchor(1), "<w:p/>", p(first), anchor(2)), body(anchor(1), "<w:p/>", p(first + rest), anchor(2)))));
		assertEquals(java.util.Arrays.asList(a[0], "kept ", "kept " + first + "[+" + rest + "+]", a[1]),
				view(roundTrips(body(anchor(1), "<w:p/>", p(first + rest), anchor(2)), body(anchor(1), "<w:p/>", p(first), anchor(2)))));
		// the paragraph before: edited by a word, rewritten, inserted, deleted, none.  Each time the cut and the
		// extension are written whole
		String[][][] before = { { { p(edited) }, { p(b) } }, { { p(other) }, { p(b) } }, { { p(b) }, {} }, { {}, { p(b) } } };
		for (int c = 0; c <= before.length; c++) {
			for (int extended = 0; extended < 2; extended++) {
				List<String> n = new ArrayList<String>(), o = new ArrayList<String>();
				if (c < before.length) {
					n.add(anchor(1));
					o.add(anchor(1));
					n.addAll(java.util.Arrays.asList(before[c][0]));
					o.addAll(java.util.Arrays.asList(before[c][1]));
				}
				n.add(p(extended == 1 ? first + rest : first));
				o.add(p(extended == 1 ? first : first + rest));
				n.add(anchor(2));
				o.add(anchor(2));
				List<String> view = view(roundTrips(body(n.toArray(new String[0])), body(o.toArray(new String[0]))));
				String label = "case " + c + (extended == 1 ? " extended: " : " cut: ") + view;
				assertTrue(label, view.contains("DEL [-" + (extended == 1 ? first : first + rest) + "-]"));
				assertTrue(label, view.contains("INS [+" + (extended == 1 ? first + rest : first) + "+]"));
			}
		}
		// the last sentences, after a paragraph edited by a word, and at the body's start: a pair
		String lead = words("lead", 60) + ". ", last = "Torvan lisk orden marbun.";
		assertEquals(java.util.Arrays.asList(a[0], "kept " + b.replace("foreca", "[-foreca-][+furica+]"), "kept [-" + lead + "-]" + last, a[1]),
				view(roundTrips(body(anchor(1), p(edited), p(last), anchor(2)), body(anchor(1), p(b), p(lead + last), anchor(2)))));
		assertEquals(java.util.Arrays.asList("kept [-" + lead + "-]" + last, a[1]),
				view(roundTrips(body(p(last), anchor(2)), body(p(lead + last), anchor(2)))));
	}

	/**
	 * Two body paragraphs starting with the same typed label are a pair directly after an unchanged paragraph (CR-096
	 * 5d, R20; sections 3.10a and 3.12).  The label is a number of up to three digits, or one letter, then a full
	 * stop, then white space or the paragraph's end.  The label is kept, with the white space after it as each side
	 * has it, and the rest is compared alone: where the rests are no pair of their own, the older's is deleted and the
	 * newer's inserted, inside the one paragraph, whatever words the two share.  No label: a bracketed one, a word, a
	 * section number ("7.7."), a number of four digits.  Nor is it a pair after a changed paragraph, at the body's
	 * start, or in a cell.
	 */
	@Test
	public void aTypedLabelIsKept() throws Exception {
		String sentence = "Marbun delko " + words("claim", 40) + ".";
		String[] a = { "kept " + text(anchor(1)), "kept " + text(anchor(2)) };
		for (String label : new String[] { "4.  ", "b.  ", "137. " }) {
			// the label alone, extended: kept, the rest inserted
			assertEquals(java.util.Arrays.asList(a[0], "kept " + label + "[+" + sentence + "+]", a[1]),
					view(roundTrips(body(anchor(1), p(label + sentence), anchor(2)), body(anchor(1), p(label), anchor(2)))));
			// and cut to it
			assertEquals(java.util.Arrays.asList(a[0], "kept " + label + "[-" + sentence + "-]", a[1]),
					view(roundTrips(body(anchor(1), p(label), anchor(2)), body(anchor(1), p(label + sentence), anchor(2)))));
			// the label and two words, extended: the label kept; the two words deleted, and inserted with the rest
			assertEquals(java.util.Arrays.asList(a[0], "kept " + label + "[-Marbun delko-][+" + sentence + "+]", a[1]),
					view(roundTrips(body(anchor(1), p(label + sentence), anchor(2)), body(anchor(1), p(label + "Marbun delko"), anchor(2)))));
			// after an empty paragraph, the same in both
			assertEquals(java.util.Arrays.asList(a[0], "kept ", "kept " + label + "[+" + sentence + "+]", a[1]),
					view(roundTrips(body(anchor(1), "<w:p/>", p(label + sentence), anchor(2)), body(anchor(1), "<w:p/>", p(label), anchor(2)))));
		}
		// the white space after the label, as each side has it
		assertEquals(java.util.Arrays.asList(a[0], "kept 4. [+ " + sentence + "+]", a[1]),
				view(roundTrips(body(anchor(1), p("4.  " + sentence), anchor(2)), body(anchor(1), p("4. "), anchor(2)))));
		// the label with no white space after it, and its text in a run of its own
		assertEquals(java.util.Arrays.asList(a[0], "kept 4.[+ " + sentence + "+]", a[1]),
				view(roundTrips(body(anchor(1), pr(null, r(null, "4.") + r("<w:b/>", " " + sentence)), anchor(2)), body(anchor(1), p("4."), anchor(2)))));
		// another label on each side: no pair
		List<String> view = view(roundTrips(body(anchor(1), p("5.  " + sentence), anchor(2)), body(anchor(1), p("4.  "), anchor(2))));
		assertEquals(view.toString(), java.util.Arrays.asList(a[0], "DEL [-4.  -]", "INS [+5.  " + sentence + "+]", a[1]), view);
		// no label.  (With a word after it: "7.7." alone is two words and a full stop, a first sentence.)
		for (String label : new String[] { "(b) ", "Ab ", "Ab. ", "7.7. ", "1234. ", "4) ", "4.x " }) {
			view = view(roundTrips(body(anchor(1), p(label + sentence), anchor(2)), body(anchor(1), p(label + "Marbun"), anchor(2))));
			assertEquals(view.toString(), java.util.Arrays.asList(a[0], "DEL [-" + label + "Marbun-]", "INS [+" + label + sentence + "+]", a[1]), view);
		}
		// a label, but: after a paragraph edited by a word; at the body's start; in a cell
		String b = words("fore", 30) + ".";
		view = view(roundTrips(body(anchor(1), p(b.replace("foreca", "furica")), p("4.  " + sentence), anchor(2)), body(anchor(1), p(b), p("4.  "), anchor(2))));
		assertTrue(view.toString(), view.contains("DEL [-4.  -]") && view.contains("INS [+4.  " + sentence + "+]"));
		view = view(roundTrips(body(p("4.  " + sentence), anchor(2)), body(p("4.  "), anchor(2))));
		assertEquals(view.toString(), java.util.Arrays.asList("DEL [-4.  -]", "INS [+4.  " + sentence + "+]", a[1]), view);
		view = view(roundTrips(body(anchor(1), tbl(anchor(3) + p("4.  " + sentence)), anchor(2)), body(anchor(1), tbl(anchor(3) + p("4.  ")), anchor(2))));
		assertTrue(view.toString(), view.contains("kept [-4.  -][+4.  " + sentence + "+]"));
		// the rests a pair of their own: diffed as any pair is
		String long1 = "4.  " + sentence, long2 = "4.  " + sentence.replace("claimca", "klimca");
		assertEquals(java.util.Arrays.asList(a[0], "kept " + long1.replace("claimca", "[-claimca-][+klimca+]"), a[1]),
				view(roundTrips(body(anchor(1), p(long2), anchor(2)), body(anchor(1), p(long1), anchor(2)))));
		// the rest's first whole sentences: kept, as a paragraph's are
		String opening = "Torvan lisk orden.";
		assertEquals(java.util.Arrays.asList(a[0], "kept 4.  " + opening + "[+ " + sentence + "+]", a[1]),
				view(roundTrips(body(anchor(1), p("4.  " + opening + " " + sentence), anchor(2)), body(anchor(1), p("4.  " + opening), anchor(2)))));
	}

	/**
	 * A label paragraph beside a paragraph which starts with a label of the same form (CR-096 5b).  Older: "(a) "
	 * alone, then "(b) Text ..".  Newer: "(a) " with a sentence after it, then the "(b)" paragraph edited.  The older
	 * label paragraph is deleted whole and the newer inserted whole, and the "(b)" paragraphs are a pair, as Word
	 * writes them.  With punctuation a token of its own, the label paragraph was read as merged into the next, its "("
	 * kept as the next paragraph's.
	 */
	@Test
	public void aLabelParagraphIsNotMergedIntoTheNext() throws Exception {
		String color = "<w:color w:val=\"000000\"/>", font = "<w:rFonts w:cs=\"Times New Roman\"/>";
		String label = pr(null, r(color, "(a) "));
		String sentence = "Tenant shall keep the " + words("prem", 40) + " in good repair.";
		String next = "(b) Landlord may enter the " + words("hall", 30) + " on notice of five days.";
		Body o = body(anchor(1), label, pr(null, r(color, next)), anchor(2));
		Body n = body(anchor(1), pr(null, r(color, "(a) ") + r(font, sentence)), pr(null, r(color, next.replace("five", "seven"))), anchor(2));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "DEL [-(a) -]", "INS [+(a) " + sentence + "+]",
				"kept " + next.replace("five", "[-five-][+seven+]"), "kept " + text(anchor(2))), view(roundTrips(n, o)));
	}

	/**
	 * A label paragraph and the paragraph after it joined, the text in a run of its own formatting (CR-096 5b).
	 * Older: "(a) " (indented), then the text.  Newer: one paragraph, "(a) " and the text, then an empty paragraph.
	 * The label's mark is deleted and nothing else of its text is touched: the label keeps its own space (no joining
	 * space is inserted where it already ends in one) and the text is kept.  Until then the space was deleted from
	 * the label and inserted before the text; one build deleted and inserted the text.
	 */
	@Test
	public void aLabelJoinedToItsTextKeepsItsSpace() throws Exception {
		String color = "<w:color w:val=\"000000\"/>", font = "<w:rFonts w:cs=\"Times New Roman\"/><w:color w:val=\"000000\"/>";
		String ind = "<w:pPr><w:ind w:left=\"432\"/></w:pPr>";
		String text = "Marbun delko vantis the orrin pelda of " + words("clause", 12) + ",";
		String after = p(words("after", 35) + ".");
		Body o = body(anchor(1), "<w:p>" + ind + r(color, "(a) ") + "</w:p>", pr(null, r(font, text)), after, anchor(2));
		Body n = body(anchor(1), "<w:p>" + ind + r(color, "(a) ") + r(font, text) + "</w:p>", "<w:p/>", after, anchor(2));
		List<String> view = view(roundTrips(n, o));
		for (String line : view) assertFalse(view.toString(), line.contains("[-") || line.contains("[+"));
		assertEquals(view.toString(), "DEL (a) ", view.get(1));
		assertTrue(view.toString(), view.get(2).endsWith(text));
	}

	/** A made-up word of this many letters (none if 0) and a space after or before it, found nowhere else */
	private static String word(String stem, int letters, boolean spaceAfter) {
		if (letters == 0) return "";
		StringBuilder b = new StringBuilder(stem);
		while (b.length() < letters) b.append('y');
		return spaceAfter ? b + " " : " " + b;
	}

	/**
	 * A split and its mirror, a merge, measure alike: older "A B" and newer A, B', against older A, B and newer
	 * "A B'", where B' is B with its first and last words replaced (or one of them inserted, or deleted).  B and B'
	 * swap roles, part and slice, so the two decisions are one; they were not, the part's first word being counted and
	 * the slice's not.  The measure of a later part: the characters it keeps (here 13 words of five letters and a full
	 * stop, 66), over the longer of the part and its slice, each from the first token kept, and the shorter of the two
	 * texts before those tokens (a replacement where the parts meet; the rest of the longer is text deleted or
	 * inserted there, which counts against neither), at 17/20.
	 */
	@Test
	public void aSplitAndItsMirrorMergeMeasureAlike() throws Exception {
		String kept = "kelso lumen mirza norba oswin pradu quila rhone salva tigre ulmer varna welby";
		int[] lengths = { 0, 2, 5, 8 };
		int engaged = 0, not = 0;
		for (int headB : lengths) for (int headB2 : lengths) for (int tailB : lengths) for (int tailB2 : lengths) {
			String b = word("ho", headB, true) + kept + word("to", tailB, false) + ".";
			String b2 = word("hn", headB2, true) + kept + word("tn", tailB2, false) + ".";
			boolean expected = 20 * 66 >= 17 * (Math.min(headB, headB2) + 66 + Math.max(tailB, tailB2));
			String what = "heads " + headB + ", " + headB2 + ", tails " + tailB + ", " + tailB2 + ": ";
			// split: B the slice, B' the part
			List<String> view = view(redline(body(anchor(1), p(S1), p(b2), anchor(2)), body(anchor(1), p(S1 + " " + b), anchor(2))));
			assertEquals(what + "split " + view, expected, view.size() == 4 && view.get(1).startsWith("INS " + S1) && !anyWhole(view));
			// merge: B the part, B' the slice
			view = view(redline(body(anchor(1), p(S1 + " " + b2), anchor(2)), body(anchor(1), p(S1), p(b), anchor(2))));
			assertEquals(what + "merge " + view, expected, view.size() == 4 && view.get(1).startsWith("DEL " + S1) && !anyWhole(view));
			if (expected) engaged++;
			else not++;
		}
		assertTrue(engaged + " engaged, " + not + " not", engaged > 30 && not > 30);
		// the case which differed: the first and last words replaced, the newer's first the longer
		String b = "to " + kept + " tower.", b2 = "whenever " + kept + " crane.";
		Body o = body(anchor(1), p("left", S1 + " " + b), anchor(2)), n = body(anchor(1), p("center", S1), p("right", b2), anchor(2));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 4, view.size());
		assertEquals(view.toString(), "INS " + S1 + "[- to -]", view.get(1));
		assertTrue(view.toString(), view.get(2).startsWith("kept [+whenever +]" + kept) && view.get(2).contains("[-tower"));
		o = body(anchor(1), p("center", S1), p("right", b), anchor(2));
		n = body(anchor(1), p("left", S1 + " " + b2), anchor(2));
		view = view(roundTrips(n, o));
		assertEquals(view.toString(), 4, view.size());
		assertEquals(view.toString(), "DEL " + S1, view.get(1));
		assertTrue(view.toString(), view.get(2).startsWith("kept [") && view.get(2).contains(kept));
	}

	/**
	 * Among paragraphs which pass as later parts the nearest is taken, not the most alike: of a split in three, the
	 * second part with a word replaced (0.90) and the third exact, the third is not taken for the second part, the
	 * second written whole between.  Whichever part the pairing paired: the edit is tried in each part in turn.
	 */
	@Test
	public void aSplitInThreeWithOnePartEdited() throws Exception {
		String[] s = { S1, S2, S3 }, word = { "fosca", "pradu", "zobel" };
		for (int e = 0; e < 3; e++) {
			String[] parts = s.clone();
			parts[e] = parts[e].replace(word[e], "qqqqq");
			Body o = body(anchor(1), p("left", S1 + " " + S2 + " " + S3), anchor(2));
			Body n = body(anchor(1), p("center", parts[0]), p("right", parts[1]), p("both", parts[2]), anchor(2));
			List<String> view = view(roundTrips(n, o));
			assertEquals(view.toString(), 5, view.size());
			assertFalse(view.toString(), anyWhole(view));
			assertTrue(view.toString(), view.get(1).startsWith("INS alban ") && view.get(2).startsWith("INS kelso ") && view.get(3).startsWith("kept ulmer "));
			view = view(roundTrips(o, n));
			assertEquals(view.toString(), 5, view.size());
			assertFalse(view.toString(), anyWhole(view));
			assertTrue(view.toString(), view.get(1).startsWith("DEL alban ") && view.get(2).startsWith("DEL [+ +]kelso ") && view.get(3).startsWith("kept [+ +]ulmer "));
		}
	}

	/**
	 * A split before a weak pair (section 3.6): the older's next paragraph is replaced, and what it was shares two
	 * words of ten with the second part, so the pairing, one with one, pairs those two.  Word still splits, deletes
	 * the older's neighbour whole and inserts the newer's.  Not so where the second paragraph is more like the
	 * neighbour than like the rest of the paragraph cut: then the two pairs stand.
	 */
	@Test
	public void aSplitBeforeAChangedNeighbour() throws Exception {
		String x = "Xavier yonder zealot abacus bodkin cipher dynamo eczema fathom gazebo.",
				y = "kelso lumen hakim ingot jalop kapok lemur mango nadir okapi.", z = "Zenith yttria xyloid wombat vellum umlaut tarsus sextan rumbas quokka.";
		Body o = body(anchor(1), p(x), p("left", S1 + " " + S2), p(y), anchor(2));
		Body n = body(anchor(1), p("center", S1), p("right", S2), p(z), anchor(2));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "DEL [-" + x + "-]", "INS " + S1 + "[- -]", "kept " + S2, "DEL [-" + y + "-]",
				"INS [+" + z + "+]", "kept " + text(anchor(2))), view(roundTrips(n, o)));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "INS [+" + x + "+]", "DEL " + S1, "kept [+ +]" + S2, "DEL [-" + z + "-]",
				"INS [+" + y + "+]", "kept " + text(anchor(2))), view(roundTrips(o, n)));
		// the second paragraph nearer the neighbour (50 characters of 51) than the slice (46 of 51): two pairs
		String e = edited(S2, 1);
		o = body(anchor(1), p("left", S1 + " " + S2), p(e.replace("tigre.", "tigre!")), anchor(2));
		n = body(anchor(1), p("center", S1), p("right", e), anchor(2));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 4, view.size());
		for (String line : view) assertTrue(view.toString(), line.startsWith("kept "));
	}

	// --- an empty paragraph is never an anchor (phase 4c) ------------------------------------------------------

	/**
	 * An empty paragraph between a paragraph and its edited version (section 3.5, A1 to A7).  Word aligns paragraphs
	 * with text ahead of empty ones: older P then an empty paragraph, newer an empty paragraph then P edited, is P
	 * paired, the newer's empty paragraph inserted before it and the older's deleted after it; where the alignment
	 * took the two empty paragraphs for an anchor, P was deleted and its edited version inserted, whole.
	 */
	@Test
	public void anEmptyParagraphIsNoAnchor() throws Exception {
		String e = p(""), c = p("center", ""), P = p("left", S1), P2 = p("left", S1.replace("fosca", "fusco")), Q = p("right", S2),
				Q2 = p("right", S2.replace("pradu", "prida")), x = p("both", "Quite another paragraph, of its own words!");
		String pEdited = "alban berol cadiz dorne elmar [+fusco+][-fosca-] girta holme ivrea jurat.";
		// A1: older P, empty; newer empty, P edited
		List<String> view = view(roundTrips(body(anchor(1), e, P2, anchor(2)), body(anchor(1), P, e, anchor(2))));
		assertEquals(view.toString(), java.util.Arrays.asList("INS ", "kept " + pEdited, "DEL "), unordered(view.subList(1, view.size() - 1)));
		// A2: older empty, P; newer P edited, empty: the pair's mark inserted, and the empty paragraph keeps the mark
		view = view(roundTrips(body(anchor(1), P2, e, anchor(2)), body(anchor(1), e, P, anchor(2))));
		assertEquals(view.toString(), java.util.Arrays.asList("DEL ", "INS " + pEdited, "kept "), unordered(view.subList(1, view.size() - 1)));
		// A3: as A1, P unchanged
		view = view(roundTrips(body(anchor(1), e, P, anchor(2)), body(anchor(1), P, e, anchor(2))));
		assertEquals(view.toString(), java.util.Arrays.asList("INS ", "kept " + S1, "DEL "), view.subList(1, view.size() - 1));
		// A4: older P, empty, Q; newer empty, P edited, Q edited
		view = view(roundTrips(body(anchor(1), e, P2, Q2, anchor(2)), body(anchor(1), P, e, Q, anchor(2))));
		assertEquals(view.toString(), 6, view.size());
		assertEquals(view.toString(), java.util.Arrays.asList("INS ", "kept " + pEdited, "DEL "), unordered(view.subList(1, 4)));
		assertTrue(view.toString(), view.get(4).startsWith("kept kelso ") && view.get(4).contains("[-pradu-]"));
		// A5: older P and two empty; newer two empty, then P edited
		view = view(roundTrips(body(anchor(1), e, e, P2, anchor(2)), body(anchor(1), P, e, e, anchor(2))));
		assertEquals(view.toString(), java.util.Arrays.asList("INS ", "INS ", "kept " + pEdited, "DEL ", "DEL "), unordered(view.subList(1, view.size() - 1)));
		// A6: as A1, the empty paragraphs centred
		view = view(roundTrips(body(anchor(1), c, P2, anchor(2)), body(anchor(1), P, c, anchor(2))));
		assertEquals(view.toString(), java.util.Arrays.asList("INS ", "kept " + pEdited, "DEL "), unordered(view.subList(1, view.size() - 1)));
		// A7: older P, empty; newer X, empty, P edited
		view = view(roundTrips(body(anchor(1), x, e, P2, anchor(2)), body(anchor(1), P, e, anchor(2))));
		assertEquals(view.toString(), java.util.Arrays.asList("INS [+" + text(x) + "+]", "INS ", "kept " + pEdited, "DEL "), unordered(view.subList(1, view.size() - 1)));
		// an older paragraph left after the pair: the empty paragraph is not a later part of the pair (it is that
		// paragraph, emptied)
		view = view(roundTrips(body(anchor(1), P2, e, anchor(2)), body(anchor(1), e, P, x, anchor(2))));
		assertEquals(view.toString(), java.util.Arrays.asList("DEL ", "kept " + pEdited, "kept [-" + text(x) + "-]"), unordered(view.subList(1, view.size() - 1)));
	}

	/** The redline's paragraphs with each replaced word's insertion and deletion in one order (their order is phase 5's) */
	private static List<String> unordered(List<String> view) {
		List<String> out = new ArrayList<String>();
		for (String line : view) out.add(line.replaceAll("\\[-([^\\[\\]]*)-\\]\\[\\+([^\\[\\]]*)\\+\\]", "[+$2+][-$1-]"));
		return out;
	}

	/**
	 * Empty paragraphs in both documents are still written as they are, though none anchors the alignment: a body of
	 * nothing else has no changes; one more of them is one paragraph inserted; and beside edited paragraphs each stays
	 * unmarked, with no property change recorded.  The same above the cap on candidate pairs, where a range is first
	 * aligned on its items' words.
	 */
	@Test
	public void emptyParagraphsInBothDocuments() throws Exception {
		String e = p(""), c = p("center", "");
		long was = Docx4jDriver.mostCandidates;
		try {
			for (int round = 0; round < 2; round++) {
				String redline = roundTrips(body(e, c, e, e), body(e, c, e, e));
				assertEquals(redline, 0, count(redline, "<w:(ins|del|pPrChange) "));
				redline = roundTrips(body(e, c, e, e, e), body(e, c, e, e));
				assertEquals(redline, 1, count(redline, "<w:(ins|del|pPrChange) "));
				redline = roundTrips(body(e, c, e), body(e, c, e, e));
				assertEquals(redline, 1, count(redline, "<w:(ins|del|pPrChange) "));
				redline = roundTrips(body(e, p(S1.replace("fosca", "fusco")), c, e, p(S2.replace("pradu", "prida")), e),
						body(e, p(S1), c, e, p(S2), e));
				assertEquals(java.util.Arrays.asList("kept ", "kept alban berol cadiz dorne elmar [+fusco+][-fosca-] girta holme ivrea jurat.", "kept ", "kept ",
						"kept kelso lumen mirza norba oswin [+prida+][-pradu-] quila rhone salva tigre.", "kept "), unordered(view(redline)));
				assertEquals(redline, 0, count(redline, "<w:pPrChange "));
				Docx4jDriver.mostCandidates = 2;
			}
		} finally {
			Docx4jDriver.mostCandidates = was;
		}
	}

	/**
	 * The word beside the cut replaced: what is deleted where the parts met ends the first paragraph, before its
	 * inserted mark (as Word orders a replacement: the deleted, then the inserted, marks included; unmeasured for a
	 * split); merged, what is inserted there starts the second paragraph, after the deleted mark.
	 */
	@Test
	public void theWordBesideTheCutReplaced() throws Exception {
		Body o = body(anchor(1), p("left", S1 + " " + S2), anchor(2));
		Body n = body(anchor(1), p("center", S1), p("right", S2.replace("kelso", "kirby")), anchor(2));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "INS " + S1 + "[- kelso -]", "kept [+kirby +]" + S2.substring(6), "kept " + text(anchor(2))),
				view(roundTrips(n, o)));
		List<String> view = view(roundTrips(o, n));
		assertEquals(view.toString(), "DEL " + S1, view.get(1));
		assertTrue(view.toString(), view.get(2).startsWith("kept [") && view.get(2).contains("[-kirby") && view.get(2).endsWith(S2.substring(6)));
	}

	/** The halves in the other order are not a split: the older is paired with one, and the other is inserted whole */
	@Test
	public void aSplitWithItsHalvesSwappedIsNotOne() throws Exception {
		Body o = body(anchor(1), p("left", S1 + " " + S2), anchor(2));
		Body n = body(anchor(1), p("center", S2), p("right", S1), anchor(2));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 4, view.size());
		assertTrue(view.toString(), anyWhole(view));
		view = view(roundTrips(o, n));
		assertEquals(view.toString(), 4, view.size());
		assertTrue(view.toString(), anyWhole(view));
	}

	/** Three parts: every part but the last has its mark inserted (split) or deleted (merge), and all the text is kept */
	@Test
	public void aSplitInThreeAndThreeMerged() throws Exception {
		Body o = body(anchor(1), p("left", S1 + " " + S2 + " " + S3), anchor(2));
		Body n = body(anchor(1), p("center", S1), p("right", S2), p("both", S3), anchor(2));
		String redline = roundTrips(n, o);
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "INS " + S1 + "[- -]", "INS " + S2 + "[- -]", "kept " + S3,
				"kept " + text(anchor(2))), view(redline));
		assertEquals(redline, 1, count(redline, "<w:pPrChange "));
		redline = roundTrips(o, n);
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "DEL " + S1, "DEL [+ +]" + S2, "kept [+ +]" + S3,
				"kept " + text(anchor(2))), view(redline));
		assertEquals(redline, 1, count(redline, "<w:pPrChange "));
	}

	/** A split and a merge at a body's end, at a cell's and in a control: the last part keeps the container's last mark */
	@Test
	public void aSplitOrMergeAtAContainersEnd() throws Exception {
		String one = p("left", S1 + " " + S2), two = p("center", S1) + p("right", S2.replace("pradu", "prida"));
		for (int c = 0; c < 6; c++) {
			String older = c % 2 == 0 ? one : two, newer = c % 2 == 0 ? two : one;
			Body o, n;
			if (c < 2) {
				o = body(anchor(1), older);
				n = body(anchor(1), newer);
			} else if (c < 4) {
				o = body(anchor(1), tbl(older), anchor(2));
				n = body(anchor(1), tbl(newer), anchor(2));
			} else {
				o = body(anchor(1), sdt("7", older), anchor(2));
				n = body(anchor(1), sdt("7", newer), anchor(2));
			}
			List<String> view = view(roundTrips(n, o));
			assertEquals(view.toString(), c < 2 ? 3 : 4, view.size());
			assertEquals(view.toString(), c % 2 == 0 ? "INS " + S1 + "[- -]" : "DEL " + S1, view.get(1));
			assertTrue(view.toString(), view.get(2).startsWith(c % 2 == 0 ? "kept kelso " : "kept [+ +]kelso "));
			assertFalse(view.toString(), anyWhole(view));
		}
	}

	/**
	 * A split followed by paragraphs appended at the body's end, and a merge by paragraphs removed there: the split's
	 * or merge's last part is the paragraph in both documents whose mark the tail takes ({@link #theBodysLastMark}).
	 */
	@Test
	public void aSplitOrMergeBeforeAChangedTail() throws Exception {
		Body o = body(anchor(1), p("left", S1 + " " + S2));
		Body n = body(anchor(1), p("center", S1), p("right", S2), p("both", "First appended!"), p("start", "Second appended!"));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "INS " + S1 + "[- -]", "INS " + S2, "INS [+First appended!+]",
				"kept [+Second appended!+]"), view(roundTrips(n, o)));
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "DEL " + S1, "DEL [+ +]" + S2, "DEL [-First appended!-]",
				"kept [-Second appended!-]"), view(roundTrips(o, n)));
	}

	/**
	 * Where the cut falls in a run, the run is closed and opened again with its properties; where it falls between
	 * two runs, nothing is: rejecting gives the two runs there were.
	 */
	@Test
	public void theCutInARunAndBetweenRuns() throws Exception {
		// one bold run, cut inside it
		Body o = body(anchor(1), pr("left", r("<w:b/>", S1 + " " + S2)), anchor(2));
		Body n = body(anchor(1), pr("center", r("<w:b/>", S1)), pr("right", r("<w:b/>", S2)), anchor(2));
		String redline = roundTrips(n, o);
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "INS " + S1 + "[- -]", "kept " + S2, "kept " + text(anchor(2))), view(redline));
		assertEquals(redline, 0, count(redline, "<w:rPrChange "));
		redline = roundTrips(o, n);
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "DEL " + S1, "kept [+ +]" + S2, "kept " + text(anchor(2))), view(redline));
		assertEquals(redline, 0, count(redline, "<w:rPrChange "));
		// two runs, the second italic, cut between them
		o = body(anchor(1), pr("left", r("<w:b/>", S1 + " ") + r("<w:i/>", S2)), anchor(2));
		n = body(anchor(1), pr("center", r("<w:b/>", S1)), pr("right", r("<w:i/>", S2)), anchor(2));
		redline = roundTrips(n, o);
		assertEquals(java.util.Arrays.asList("kept " + text(anchor(1)), "INS " + S1 + "[- -]", "kept " + S2, "kept " + text(anchor(2))), view(redline));
		assertEquals(redline, 0, count(redline, "<w:rPrChange "));
		WordprocessingMLPackage rejected = asPackage(redline);
		TrackedChanges.rejectAll(rejected);
		assertEquals(1, count(XmlUtils.marshaltoString(rejected.getMainDocumentPart().getJaxbElement().getBody().getContent().get(1)), "<w:i/>"));
	}

	/**
	 * Left as a pair and a paragraph inserted whole: a cut inside something other than a run (a smart tag, a hyperlink); inside a text token; a first part
	 * which ends a section; a bookmark between the parts; an empty paragraph beside the pair.
	 */
	@Test
	public void whatIsNotWrittenAsASplit() throws Exception {
		String link = "<w:smartTag w:uri=\"urn:x\" w:element=\"place\">", sect = "<w:pPr><w:sectPr><w:pgSz w:w=\"12240\" w:h=\"15840\"/></w:sectPr></w:pPr>";
		String[][][] cases = {
				// a smart tag (as a hyperlink would be) open at the cut
				{ { pr(null, link + r(null, S1 + " " + S2) + "</w:smartTag>") }, { pr(null, link + r(null, S1) + "</w:smartTag>"), pr(null, link + r(null, S2) + "</w:smartTag>") } },
				// the cut inside a stretch of text with no white space ("jurat;kelso": a cut is made only at white space,
				// though punctuation is a token of its own since CR-096 phase 5)
				{ { p(S1.replace("jurat.", "jurat;") + S2) }, { p(S1.replace("jurat.", "jurat;")), p(S2) } },
				// the first part ends a section
				{ { p(S1 + " " + S2) }, { "<w:p>" + sect + r(null, S1) + "</w:p>", p(S2) } },
				// a bookmark between the parts
				{ { p(S1 + " " + S2) }, { p(S1), "<w:bookmarkStart w:id=\"5\" w:name=\"here\"/><w:bookmarkEnd w:id=\"5\"/>", p(S2) } },
		};
		for (String[][] c : cases) {
			Body o = body(anchor(1), join(c[0]), anchor(2)), n = body(anchor(1), join(c[1]), anchor(2));
			List<String> view = view(roundTrips(n, o));
			assertEquals(view.toString(), 4, view.size());
			assertTrue(view.toString(), anyWhole(view));
		}
		// an empty paragraph is never a part
		Body o = body(anchor(1), p("left", S1 + " " + S2), anchor(2));
		Body n = body(anchor(1), p("center", ""), p("right", S1 + " " + S2.replace("pradu", "prida")), anchor(2));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), "INS ", view.get(1));
		assertTrue(view.toString(), view.get(2).startsWith("kept " + S1 + " kelso"));
	}

	/** A paired paragraph whose alignment changes, with a word edited: the older alignment is recorded */
	@Test
	public void aPairedParagraphsPropertiesAreRecorded() throws Exception {
		Body o = body(anchor(1), p("left", "The Buyer pays within thirty days of delivery."), anchor(2));
		Body n = body(anchor(1), p("An inserted paragraph, unlike the others."), p("right", "The Buyer pays within forty days of delivery."), anchor(2));
		String redline = roundTrips(n, o);
		assertEquals(redline, 1, count(redline, "<w:pPrChange "));
		assertTrue(redline, Pattern.compile("(?s)<w:jc [^>]*w:val=\"right\"/>\\s*<w:pPrChange [^>]*>\\s*<w:pPr>\\s*<w:jc [^>]*w:val=\"left\"/>").matcher(redline).find());
	}

	// --- a container's last paragraph mark ---------------------------------------------------------------------

	/** The six shapes at a container's end, as {older blocks, newer blocks}, each after a paragraph in both */
	private static String[][][] lastMarkCases() {
		return new String[][][] {
				// the last paragraph replaced, nothing in common
				{ { p("left", "Anchor."), p("right", "Old last paragraph.") }, { p("left", "Anchor."), p("center", "New final words!") } },
				// paragraphs inserted after the last, which is unchanged
				{ { p("left", "Anchor."), p("both", "The last stays.") },
						{ p("left", "Anchor."), p("both", "The last stays."), p("center", "First appended."), p("right", "Second appended.") } },
				// paragraphs inserted after the last, which is edited and realigned
				{ { p("left", "Anchor."), p("both", "The last one stays here.") },
						{ p("left", "Anchor."), p("distribute", "The last one remains here."), p("center", "First appended."), p("right", "Second appended.") } },
				// paragraphs deleted after the paragraph which is now the last (edited, realigned)
				{ { p("left", "Anchor."), p("both", "The last one stays here."), p("center", "First removed."), p("right", "Second removed.") },
						{ p("left", "Anchor."), p("distribute", "The last one remains here.") } },
				// paragraphs deleted after the paragraph which is now the last, unchanged
				{ { p("left", "Anchor."), p("both", "The last stays."), p("center", "First removed."), p("right", "Second removed.") },
						{ p("left", "Anchor."), p("both", "The last stays.") } },
				// both: two replaced by two, nothing in common
				{ { p("left", "Anchor."), p("start", "Old one."), p("right", "Old two.") },
						{ p("left", "Anchor."), p("center", "Fresh first!"), p("end", "Fresh second!") } },
				// both, uneven: three replaced by one
				{ { p("left", "Anchor."), p("start", "Old one."), p("right", "Old two."), p("both", "Old three.") },
						{ p("left", "Anchor."), p("center", "Fresh only!") } },
				// the container's only paragraph changes
				{ { p("right", "Old only paragraph.") }, { p("center", "New single words!") } },
				// an empty last paragraph added, and removed
				{ { p("left", "Anchor."), p("both", "The last stays.") }, { p("left", "Anchor."), p("both", "The last stays."), p("center", "") } },
				{ { p("left", "Anchor."), p("both", "The last stays."), p("center", "") }, { p("left", "Anchor."), p("both", "The last stays.") } },
		};
	}

	private static String join(String[] blocks) {
		StringBuilder b = new StringBuilder();
		for (String block : blocks) b.append(block);
		return b.toString();
	}

	/** The body's last paragraph mark (before its w:sectPr) is never inserted or deleted, and every case is exact */
	@Test
	public void theBodysLastMark() throws Exception {
		for (String[][] c : lastMarkCases()) {
			String redline = roundTrips(body(c[1]), body(c[0]));
			List<String> view = view(redline);
			assertTrue(view.toString(), view.get(view.size() - 1).startsWith("kept"));
		}
	}

	/** A cell's last paragraph mark likewise */
	@Test
	public void aCellsLastMark() throws Exception {
		for (String[][] c : lastMarkCases()) {
			Body o = body(anchor(1), tbl(join(c[0])), anchor(2)), n = body(anchor(1), tbl(join(c[1])), anchor(2));
			String redline = roundTrips(n, o);
			String cell = redline.substring(redline.indexOf("<w:tc>"), redline.indexOf("</w:tc>"));
			List<String> view = view("<w:body>" + cell);
			assertTrue(view.toString(), view.get(view.size() - 1).startsWith("kept"));
		}
	}

	/** Paragraphs added at the end as Word marks them: the mark inserted is that of the paragraph they follow */
	@Test
	public void paragraphsAppendedAreMarkedAsWordMarksThem() throws Exception {
		Body o = body(anchor(1), p("The last stays."));
		Body n = body(anchor(1), p("The last stays."), p("First appended."), p("Second appended."));
		List<String> view = view(roundTrips(n, o));
		assertEquals(java.util.Arrays.asList("kept " + "Anchor 1: this paragraph is the same in both documents, and unlike any other.",
				"INS The last stays.", "INS [+First appended.+]", "kept [+Second appended.+]"), view);
	}

	/** A body of two paragraphs is paired too (it used to be one diffx run) */
	@Test
	public void aBodyOfTwoParagraphs() throws Exception {
		Body o = body(p("(c) Late delivery of the goods by the Supplier."));
		Body n = body(p("(b) Any claim arising from the Buyer's specifications; and"), p("(c) Late delivery of the goods by the Supplier, as notified."));
		List<String> view = view(roundTrips(n, o));
		assertEquals(view.toString(), 2, view.size());
		assertEquals("INS [+(b) Any claim arising from the Buyer's specifications; and+]", view.get(0));
		assertTrue(view.toString(), view.get(1).startsWith("kept (c) Late delivery"));
	}

	/** Paragraphs deleted and inserted whole before a table, and at the body's end after one */
	@Test
	public void wholeParagraphsBesideATable() throws Exception {
		Body o = body(anchor(1), p("right", "Old words before the table."), tbl(p("In the cell.")), p("left", "Old words after it."));
		Body n = body(anchor(1), p("center", "Fresh text ahead!"), tbl(p("In the cell.")), p("both", "Fresh text behind!"));
		roundTrips(n, o);
	}

	private static String grid(int columns, String[]... rows) {
		StringBuilder b = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid>");
		for (int k = 0; k < columns; k++) b.append("<w:gridCol w:w=\"2000\"/>");
		b.append("</w:tblGrid>");
		for (String[] row : rows) {
			b.append("<w:tr>");
			for (String cell : row) b.append("<w:tc><w:tcPr><w:tcW w:w=\"2000\" w:type=\"dxa\"/></w:tcPr>" + p(cell) + "</w:tc>");
			b.append("</w:tr>");
		}
		return b.append("</w:tbl>").toString();
	}

	/**
	 * A cell inserted or deleted as a cell (a column added or removed): its text is marked, its paragraph mark is not,
	 * as Word's compare leaves it (section 3.3)
	 */
	@Test
	public void theMarkOfACellInsertedOrDeleted() throws Exception {
		Body two = body(anchor(1), grid(2, new String[] { "alpha one", "bravo one" }, new String[] { "alpha two", "bravo two" }), anchor(2));
		Body three = body(anchor(1), grid(3, new String[] { "alpha one", "bravo one", "charlie one" },
				new String[] { "alpha two", "bravo two", "charlie two" }), anchor(2));
		String inserted = roundTrips(three, two);
		assertEquals(inserted, 2, count(inserted, "<w:cellIns "));
		assertEquals(inserted, 0, count(inserted, "<w:rPr>\\s*<w:ins "));
		assertEquals(inserted, 2, count(inserted, "<w:ins [^>]*[^/]>"));
		String deleted = roundTrips(two, three);
		assertEquals(deleted, 2, count(deleted, "<w:cellDel "));
		assertEquals(deleted, 0, count(deleted, "<w:rPr>\\s*<w:del "));
		assertEquals(deleted, 2, count(deleted, "<w:del [^>]*[^/]>"));
	}

	/** Blocks of the older document alone, and of the newer alone, which share no word */
	private static String oldP(int i, String jc) {
		return p(jc, "Stale wording number" + i + " withdrawn" + i + ".");
	}

	private static String newP(int i, String jc) {
		return p(jc, "Fresh text item" + i + " added" + i + "!");
	}

	private static String oldT(int i) {
		return tbl(p("Stale cell" + i + " contents" + i + "."));
	}

	private static String newT(int i) {
		return tbl(p("Fresh box" + i + " filling" + i + "!"));
	}

	private static String oldC(int i) {
		return sdt("2" + i, p("Stale control" + i + " notice" + i + "."));
	}

	private static String newC(int i) {
		return sdt("3" + i, p("Fresh field" + i + " prompt" + i + "!"));
	}

	private static String[] with(String[] head, String... tail) {
		String[] out = java.util.Arrays.copyOf(head, head.length + tail.length);
		System.arraycopy(tail, 0, out, head.length, tail.length);
		return out;
	}

	/**
	 * A table or a control among what is deleted or inserted at the body's end, as {the older's tail, the newer's}:
	 * the last paragraph written is still in both documents, its mark kept, and every case is exact.  Each is tried
	 * after a paragraph in both documents; those with paragraphs in both tails also with nothing before them.
	 */
	@Test
	public void aTableOrControlAmongTheTail() throws Exception {
		String[][][] tails = {
				// paragraphs in both tails
				{ { oldP(1, "right"), oldT(1), oldP(2, "center") }, { newP(1, "start") } },
				{ { oldP(1, "right"), oldP(2, "center") }, { newP(1, "start"), newT(1), newP(2, "end") } },
				{ { oldP(1, "right"), oldT(1), oldP(2, "center") }, { newT(1), newP(1, "start"), newT(2), newP(2, "end") } },
				{ { oldP(1, "right"), oldC(1), oldP(2, "center") }, { newP(1, "start"), newC(1), newP(2, "end") } },
				// ... a side whose body ends in a table (Word doesn't write that; other producers do)
				{ { oldP(1, "right"), oldP(2, "center"), oldT(1) }, { newP(1, "start"), newP(2, "end") } },
				{ { oldT(1), oldP(1, "right") }, { newP(1, "start"), newT(1) } },
				// paragraphs inserted only
				{ { }, { newP(1, "start"), newT(1), newP(2, "end") } },
				{ { }, { newT(1), newP(2, "end") } },
				{ { }, { newT(1), newP(1, "start"), newT(2), newP(2, "end"), newP(3, "center") } },
				{ { }, { newP(1, "start"), newP(2, "end"), newT(1) } },
				{ { }, { newC(1), newP(2, "end") } },
				{ { }, { newP(1, "start"), newC(1), newT(1), newP(2, "end") } },
				{ { oldT(1) }, { newP(1, "start"), newP(2, "end") } },
				// paragraphs deleted only
				{ { oldP(1, "right"), oldT(1), oldP(2, "center") }, { } },
				{ { oldT(1), oldP(2, "center") }, { } },
				{ { oldP(1, "right"), oldP(2, "center"), oldT(1) }, { } },
				{ { oldC(1), oldP(2, "center") }, { } },
				{ { oldP(1, "right"), oldP(2, "center") }, { newT(1) } },
				// tables alone: no paragraph's mark changes
				{ { }, { newT(1) } },
				{ { oldT(1) }, { } },
		};
		String[] head = { anchor(1), p("both", "The last paragraph of both stays.") };
		for (int k = 0; k < tails.length; k++) {
			String[][] c = tails[k];
			String redline = roundTrips(body(with(head, c[1])), body(with(head, c[0])));
			// no paragraph of the body itself after the last one in both documents has its mark inserted or deleted
			String bodyLevel = redline.replaceAll("(?s)<w:tbl[ >].*?</w:tbl>", "").replaceAll("(?s)<w:sdt[ >].*?</w:sdt>", "");
			List<String> view = view(bodyLevel);
			assertTrue("case " + k + ": " + view, view.get(view.size() - 1).startsWith("kept"));
			if (c[0].length > 0 && c[1].length > 0 && k < 6) roundTrips(body(c[1]), body(c[0]));
		}
		// both bodies ending in a table: the two are paired, and a paragraph deleted or inserted whole before a table
		// in both documents leaves nothing behind
		roundTrips(body(with(head, newP(1, "start"), newT(1))), body(with(head, oldP(1, "right"), oldT(1))));
	}

	/**
	 * A stretch too large to diff which ends the body (it holds a custom XML block, so it is not paired): written
	 * whole, but as a tail: the older's first, the two last paragraphs paired, their mark kept
	 */
	@Test
	public void aStretchTooLargeAtTheBodysEnd() throws Exception {
		List<String> older = new ArrayList<String>(), newer = new ArrayList<String>();
		older.add(anchor(1));
		newer.add(anchor(1));
		for (int i = 0; i < 44; i++) {
			StringBuilder words = new StringBuilder();
			// (120 words: the size limit counts a word and its space as one since CR-096 phase 5; 60 were enough before)
			for (int w = 0; w < 120; w++) words.append("stale").append(i).append("x").append(w).append(' ');
			older.add(p("left", words.toString().trim() + "."));
		}
		newer.add(newP(1, "start"));
		newer.add(newP(2, "end"));
		newer.add(newT(1));
		newer.add("<w:customXml w:uri=\"urn:example\" w:element=\"note\">" + p("Fresh custom block!") + "</w:customXml>");
		final Body o = body(older.toArray(new String[0])), n = body(newer.toArray(new String[0]));
		final String[] redline = new String[1];
		List<String> events = logged(new Runnable() {
			public void run() {
				try {
					redline[0] = roundTrips(n, o);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			}
		});
		assertEquals(events.toString(), 1, events.size());
		assertTrue(events.get(0), events.get(0).startsWith("WARN Changed stretch written whole (too large): "));
		assertEquals(redline[0], 43, count(redline[0], "<w:rPr>\\s*<w:del "));
	}

	// --- content controls, markers -----------------------------------------------------------------------------

	/** A control in both documents is paired, so the paragraphs beside it are paired as anywhere else */
	@Test
	public void aControlBesideAnInsertedAndAnEditedParagraph() throws Exception {
		String contents = p("Contents") + p("1. Definitions") + p("2. Supply of the goods") + p("3. Price and payment");
		String contents2 = p("Contents") + p("1. Definitions") + p("2. Supply of the goods") + p("3. Price and payment") + p("4. Remedies");
		Body o = body(anchor(1), sdt("11", contents), p("(c) Late delivery of the goods by the Supplier."), anchor(2));
		Body n = body(anchor(1), sdt("11", contents2), p("(b) Any claim arising from the Buyer's specifications; and"),
				p("(c) Late delivery of the goods by the Supplier, as notified."), anchor(2));
		String redline = roundTrips(n, o);
		List<String> view = view(redline);
		assertTrue(view.toString(), view.contains("INS [+(b) Any claim arising from the Buyer's specifications; and+]"));
		// the entry added at the control's end: the mark inserted is the one before it, the control's last mark kept
		assertTrue(view.toString(), view.contains("INS 3. Price and payment") && view.contains("kept [+4. Remedies+]"));
		assertEquals(redline, 1, count(redline, "<w:sdt[ >]"));
	}

	/** A paragraph added at the end of a control in both documents: the control's last mark is kept, as a body's is */
	@Test
	public void aParagraphAddedAtAControlsEnd() throws Exception {
		Body o = body(anchor(1), sdt("11", p("left", "Contents") + p("both", "1. Definitions")), anchor(2));
		Body n = body(anchor(1), sdt("11", p("left", "Contents") + p("both", "1. Definitions") + p("right", "2. Remedies")), anchor(2));
		roundTrips(n, o);
		roundTrips(o, n);
	}

	/**
	 * A control with no pair is inserted or deleted whole, in Word's form for a control inserted or deleted under
	 * tracking (w:customXmlInsRange or w:customXmlDelRange markers around it and inside it): rejecting the changes takes
	 * an inserted one away, and accepting them a deleted one, control and all
	 */
	@Test
	public void aControlWithNoPair() throws Exception {
		Body o = body(anchor(1), p("Some words before the control."), anchor(2));
		Body n = body(anchor(1), p("Some words before the control."), sdt("12", p("left", "A notice in a control.") + p("right", "Its second line.")), anchor(2));
		String inserted = roundTrips(n, o);
		assertEquals(inserted, 2, count(inserted, "<w:customXmlInsRangeStart "));
		assertEquals(inserted, 2, count(inserted, "<w:customXmlInsRangeEnd "));
		String deleted = roundTrips(o, n);
		assertEquals(deleted, 2, count(deleted, "<w:customXmlDelRangeStart "));
		assertEquals(deleted, 2, count(deleted, "<w:customXmlDelRangeEnd "));
		assertEquals(deleted, 1, count(deleted, "<w:sdt[ >]"));
	}

	/** A bookmark around paragraphs deleted and inserted whole stands once in the redline, and survives both ways */
	@Test
	public void aBookmarkBesideWholeParagraphs() throws Exception {
		String start = "<w:bookmarkStart w:id=\"7\" w:name=\"clause\"/>", end = "<w:bookmarkEnd w:id=\"7\"/>";
		Body o = body(anchor(1), start, p("Old wording of the clause entirely."), end, p("And a second old paragraph."), anchor(2));
		Body n = body(anchor(1), start, p("Fresh text replaces it!"), end, anchor(2));
		String redline = roundTrips(n, o);
		assertEquals(redline, 1, count(redline, "<w:bookmarkStart "));
		assertEquals(redline, 1, count(redline, "<w:bookmarkEnd "));
		bookmarkSurvives(redline);
		// the same, the bookmark's id differing between the documents: the redline has the newer's alone
		Body o2 = body(anchor(1), "<w:bookmarkStart w:id=\"3\" w:name=\"clause\"/>", p("Old wording of the clause entirely."), "<w:bookmarkEnd w:id=\"3\"/>", anchor(2));
		redline = redline(n, o2);
		assertEquals(redline, 1, count(redline, "<w:bookmarkStart "));
		assertEquals(redline, 1, count(redline, "<w:bookmarkEnd "));
		assertEquals(redline, 1, count(redline, "<w:bookmarkStart [^>]*w:id=\"7\""));
		assertEquals(redline, 1, count(redline, "<w:bookmarkEnd [^>]*w:id=\"7\""));
		bookmarkSurvives(redline);
	}

	/** Bookmark 7 stands once, start and end, when the redline's changes are accepted, and when they are rejected */
	private static void bookmarkSurvives(String redline) throws Exception {
		for (boolean accept : new boolean[] { true, false }) {
			WordprocessingMLPackage pkg = asPackage(redline);
			if (accept) TrackedChanges.acceptAll(pkg);
			else TrackedChanges.rejectAll(pkg);
			String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
			assertEquals(xml, 1, count(xml, "<w:bookmarkStart [^>]*w:id=\"7\""));
			assertEquals(xml, 1, count(xml, "<w:bookmarkEnd [^>]*w:id=\"7\""));
		}
	}

	// --- size, the log -----------------------------------------------------------------------------------------

	/** What the driver logs of stretches written whole while this runs: each line's level and text */
	private static List<String> logged(Runnable r) {
		final List<String> lines = new ArrayList<String>();
		org.slf4j.Logger was = Docx4jDriver.wholeLog;
		Docx4jDriver.wholeLog = (org.slf4j.Logger) java.lang.reflect.Proxy.newProxyInstance(ParagraphPairingTest.class.getClassLoader(),
				new Class<?>[] { org.slf4j.Logger.class }, new java.lang.reflect.InvocationHandler() {
					public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
						String name = method.getName();
						if (name.startsWith("is")) return Boolean.TRUE;
						if (name.equals("warn") || name.equals("info")) lines.add(name.toUpperCase() + " " + args[0]);
						return null;
					}
				});
		try {
			r.run();
		} finally {
			Docx4jDriver.wholeLog = was;
		}
		return lines;
	}

	/** A run holding a drawing: a text box (a wordprocessingShape) whose content is one paragraph of this text */
	private static String textBox(String text) {
		return "<w:r><w:rPr><w:noProof/></w:rPr><w:drawing>"
				+ "<wp:anchor xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\""
				+ " simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\">"
				+ "<wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"column\"><wp:align>center</wp:align></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"2360930\" cy=\"1404620\"/><wp:wrapSquare wrapText=\"bothSides\"/><wp:docPr id=\"15\" name=\"Box\"/>"
				+ "<a:graphic xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\">"
				+ "<a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">"
				+ "<wps:wsp xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:cNvSpPr txBox=\"1\"/><wps:spPr/>"
				+ "<wps:txbx><w:txbxContent><w:p><w:r><w:t>" + text + "</w:t></w:r></w:p></w:txbxContent></wps:txbx><wps:bodyPr/></wps:wsp>"
				+ "</a:graphicData></a:graphic></wp:anchor></w:drawing></w:r>";
	}

	/** The redline as a package, its body's namespace declarations kept (a drawing's) */
	private static WordprocessingMLPackage asPackageWithItsNamespaces(String redline) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + ">" + redline.substring(redline.indexOf("<w:body")) + "</w:document>"));
		return pkg;
	}

	/**
	 * A run holding a text box is no text of its paragraph (CR-096 phase 5).  Older: a paragraph whose only run holds
	 * a drawing, a text box of one paragraph.  Newer: two runs of text, the second with properties of its own, one of
	 * its words also in the text box.  The text alignment read the runs inside the text box as the paragraph's own
	 * and matched that word; the script's algorithm could not write the match through the nesting, and threw (the
	 * comparison failed).  The run is one barrier now: the comparison is made, no script fails, and accepting and
	 * rejecting give the two paragraphs.
	 */
	@Test
	public void aWordSharedWithATextBoxInARun() throws Exception {
		final String box = "<w:p>" + textBox("Marbun ve k dosken tril.") + "</w:p>";
		String[] texts = {
				"<w:p>" + r(null, "  - m:n m:opq=rst: ") + r("<w:b w:val=\"0\"/>", "Vantis dosken") + "</w:p>", // the shape which failed
				"<w:p>" + r(null, "  - m:n m:opq=rst: ") + r("<w:b w:val=\"0\"/>", "Vantis orrin") + "</w:p>", // no shared word
				"<w:p>" + r(null, "  - m:n m:opq=rst: Vantis dosken") + "</w:p>", // one run
				"<w:p>" + r(null, "Marbun ve k ") + r("<w:b/>", "dosken tril.") + "</w:p>" }; // all its words
		for (final String text : texts) {
			for (final boolean boxIsOlder : new boolean[] { true, false }) {
				final Body n = body(anchor(1), boxIsOlder ? text : box, anchor(2)), o = body(anchor(1), boxIsOlder ? box : text, anchor(2));
				final String[] redline = new String[1];
				List<String> lines = logged(new Runnable() {
					public void run() {
						redline[0] = redline(n, o);
					}
				});
				for (String line : lines) assertFalse(line, line.contains("script failed"));
				WordprocessingMLPackage accepted = asPackageWithItsNamespaces(redline[0]);
				TrackedChanges.acceptAll(accepted);
				assertEquals("accept all\n" + redline[0], describe(n), describe(accepted.getMainDocumentPart().getJaxbElement().getBody()));
				assertEquals(redline[0], !boxIsOlder, XmlUtils.marshaltoString(accepted.getMainDocumentPart().getJaxbElement(), true, false).contains("txbxContent"));
				WordprocessingMLPackage rejected = asPackageWithItsNamespaces(redline[0]);
				TrackedChanges.rejectAll(rejected);
				assertEquals("reject all\n" + redline[0], describe(o), describe(rejected.getMainDocumentPart().getJaxbElement().getBody()));
				assertEquals(redline[0], boxIsOlder, XmlUtils.marshaltoString(rejected.getMainDocumentPart().getJaxbElement(), true, false).contains("txbxContent"));
			}
		}
	}

	/**
	 * A script which throws is no failed comparison (CR-096 phase 5): it is logged, and the next way of writing the
	 * pair is tried (the script aligned by text, then diffx's own, then the pair's content deleted and inserted).
	 */
	@Test
	public void aScriptWhichThrowsFallsBack() throws Exception {
		String text = "Marbun delko vantis the orrin pelda sumet kesh.";
		final Body n = body(anchor(1), p(text.replace("orrin", "torvan")), anchor(2)), o = body(anchor(1), p(text), anchor(2));
		String[] expected = { "kept Marbun delko vantis the [-orrin-][+torvan+] pelda sumet kesh.", null, null,
				"kept [-" + text + "-][+" + text.replace("orrin", "torvan") + "+]" };
		try {
			for (int thrown = 0; thrown <= 3; thrown++) {
				Docx4jDriver.scriptsThrown = thrown;
				final String[] redline = new String[1];
				List<String> lines = logged(new Runnable() {
					public void run() {
						try {
							redline[0] = roundTrips(n, o);
						} catch (Exception e) {
							throw new RuntimeException(e);
						}
					}
				});
				int failed = 0;
				for (String line : lines) if (line.startsWith("WARN ") && line.contains("script failed")) failed++;
				assertTrue(thrown + " thrown: " + lines, thrown == 0 ? failed == 0 : failed >= thrown);
				List<String> view = view(redline[0]);
				assertEquals(view.toString(), 3, view.size());
				if (expected[thrown] != null) assertEquals(expected[thrown], view.get(1));
				else assertTrue(view.toString(), view.get(1).startsWith("kept ") && view.get(1).contains("[-") && view.get(1).contains("[+"));
			}
		} finally {
			Docx4jDriver.scriptsThrown = 0;
		}
	}

	/** 3,000 paragraphs, every one edited, with some inserted and deleted: each paired and diffed, nothing written whole */
	@Test(timeout = 120000)
	public void manyChangedParagraphs() throws Exception {
		List<String> older = new ArrayList<String>(), newer = new ArrayList<String>();
		older.add(anchor(1));
		newer.add(anchor(1));
		for (int i = 0; i < 3000; i++) {
			if (i % 100 == 50) newer.add(p("Inserted paragraph " + i + " with fresh" + i + " wording" + i + " of its own."));
			if (i % 100 == 75) {
				older.add(p("Removed paragraph " + i + " with stale" + i + " wording" + i + " of its own."));
			}
			older.add(p("Clause " + i + ": the party" + i + " shall deliver item" + i + " within thirty days of notice" + i + "."));
			newer.add(p("Clause " + i + ": the party" + i + " shall deliver item" + i + " within forty days of notice" + i + "."));
		}
		older.add(anchor(2));
		newer.add(anchor(2));
		final Body o = body(older.toArray(new String[0])), n = body(newer.toArray(new String[0]));
		final String[] redline = new String[1];
		long start = System.currentTimeMillis();
		List<String> events = logged(new Runnable() {
			public void run() {
				redline[0] = redline(n, o);
			}
		});
		System.out.println("ParagraphPairingTest.manyChangedParagraphs: " + (System.currentTimeMillis() - start) + " ms");
		assertTrue(events.toString(), events.isEmpty());
		assertEquals(30, count(redline[0], "<w:rPr>\\s*<w:ins "));
		assertEquals(30, count(redline[0], "<w:rPr>\\s*<w:del "));
		assertEquals(3000, count(redline[0], "<w:delText[^>]*>thirty</w:delText>"));
		WordprocessingMLPackage accepted = asPackage(redline[0]);
		TrackedChanges.acceptAll(accepted);
		assertEquals(describe(n), describe(accepted.getMainDocumentPart().getJaxbElement().getBody()));
		WordprocessingMLPackage rejected = asPackage(redline[0]);
		TrackedChanges.rejectAll(rejected);
		assertEquals(describe(o), describe(rejected.getMainDocumentPart().getJaxbElement().getBody()));
	}

	/**
	 * One paragraph pair too large to diff (5,000 tokens), at the body's end: still one paragraph, its mark kept, the
	 * older text deleted and then the newer inserted, its older alignment recorded; and the log says so.
	 */
	@Test
	public void aPairTooLargeToDiff() throws Exception {
		StringBuilder older = new StringBuilder(), newer = new StringBuilder();
		for (int i = 0; i < 2600; i++) { // (1,400 until CR-096 phase 5: the size limit now counts a word and its space as one)
			older.append("word").append(i).append(' ');
			newer.append(i % 2 == 0 ? "word" : "term").append(i).append(' ');
		}
		final Body o = body(anchor(1), p("left", older.toString())), n = body(anchor(1), p("right", newer.toString()));
		final String[] redline = new String[1];
		List<String> events = logged(new Runnable() {
			public void run() {
				try {
					redline[0] = roundTrips(n, o);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			}
		});
		List<String> view = view(redline[0]);
		assertEquals(2, view.size());
		assertTrue(view.get(1).substring(0, 40), view.get(1).startsWith("kept [-word0 word1 "));
		assertEquals(1, count(redline[0], "<w:pPrChange "));
		assertFalse(events.isEmpty());
		String line = events.get(0);
		assertTrue(line, line.matches("WARN Changed stretch written whole \\(too large\\): newer \\d+ tokens, older \\d+ tokens; w:tbl 0/0; w:tr 0/0"));
	}

	/** The line for a stretch written whole for another reason: an unpaired table against paragraphs */
	@Test
	public void theLogLine() throws Exception {
		final Body o = body(anchor(1), p("Some words which the newer document drops entirely."), anchor(2));
		final Body n = body(anchor(1), tbl(p("A table's cell stands here instead!")), anchor(2));
		List<String> events = logged(new Runnable() {
			public void run() {
				try {
					roundTrips(n, o);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			}
		});
		assertFalse(events.isEmpty());
		assertEquals("INFO Changed stretch written whole (an unpaired table or control): newer N tokens, older N tokens; w:tbl 1/0; w:tr 1/0",
				events.get(0).replaceAll("\\d+ tokens", "N tokens"));
	}
}
