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

import static org.docx4j.diff.MovesAsWordComparesTest.A;
import static org.docx4j.diff.MovesAsWordComparesTest.B;
import static org.docx4j.diff.MovesAsWordComparesTest.C;
import static org.docx4j.diff.MovesAsWordComparesTest.D;
import static org.docx4j.diff.MovesAsWordComparesTest.F1;
import static org.docx4j.diff.MovesAsWordComparesTest.F2;
import static org.docx4j.diff.MovesAsWordComparesTest.anchor;
import static org.docx4j.diff.MovesAsWordComparesTest.assertLines;
import static org.docx4j.diff.MovesAsWordComparesTest.body;
import static org.docx4j.diff.MovesAsWordComparesTest.compared;
import static org.docx4j.diff.MovesAsWordComparesTest.p;
import static org.docx4j.diff.MovesAsWordComparesTest.randomParagraph;
import static org.docx4j.diff.MovesAsWordComparesTest.redline;
import static org.docx4j.diff.MovesAsWordComparesTest.tbl;
import static org.docx4j.diff.MovesAsWordComparesTest.text;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.wml.Body;
import org.junit.Test;

/**
 * The Word for Mac target (CR-096 phase 7; sections 3.7 and 3.18): {@link Differencer#setCompareTarget}.  Each case
 * is one Word for Mac's redlines of the purpose-built pairs showed (the case's name there is given), rebuilt small,
 * with what Word for Windows writes for it, the default, beside it where the two differ.  Every redline round-trips
 * under both targets: accepting all its changes gives the newer document and rejecting them the older, paragraph by
 * paragraph in order.  Where Mac's own redline doesn't, docx4j's form is kept (D13, D14: content controls, a
 * column's cells).
 * <p>
 * A redline is read as {@link MovesAsWordComparesTest} reads one.
 */
public class WordForMacTargetTest {

	private static final CompareTarget MAC = CompareTarget.MAC, WINDOWS = CompareTarget.WINDOWS;

	private static final String A1 = text(anchor(1)), A2 = text(anchor(2));
	private static final String EMPTY = p("");
	/** B with a word replaced, and how each target marks it */
	private static final String B_EDITED = B.replace("mirza", "xxxxx");
	private static final String B_MAC = B.replace("mirza", "[+xxxxx+][-mirza-]"), B_WINDOWS = B.replace("mirza", "[-mirza-][+xxxxx+]");

	private static List<String> mac(Body newer, Body older) throws Exception {
		return compared(newer, older, null, MAC);
	}

	private static List<String> windows(Body newer, Body older) throws Exception {
		return compared(newer, older, null, WINDOWS);
	}

	/** The lines between the two anchors */
	private static void assertBetween(List<String> view, String... expected) {
		List<String> all = new ArrayList<String>();
		all.add("kept " + A1);
		for (String line : expected) all.add(line);
		all.add("kept " + A2);
		assertLines(view, all.toArray(new String[0]));
	}

	// ------------------------------------------------------------------ the option

	/** Word for Windows unless set: by docx4j.properties' docx4j.diff.target, or on the Differencer */
	@Test public void theTargetIsWindowsUnlessSet() throws Exception {
		Differencer differencer = new Differencer();
		assertEquals(WINDOWS, differencer.getCompareTarget());
		differencer.setCompareTarget(MAC);
		assertEquals(MAC, differencer.getCompareTarget());
		assertTrue(differencer.isCompareMoves()); // one setting leaves the other
		differencer.setCompareMoves(false);
		assertEquals(MAC, differencer.getCompareTarget());
		differencer.setCompareTarget(null);
		assertEquals(WINDOWS, differencer.getCompareTarget());
		assertEquals(WINDOWS, new Differencer().getCompareTarget()); // nothing of one Differencer is another's
		assertEquals(MAC, CompareSettings.target("mac"));
		assertEquals(MAC, CompareSettings.target(" Mac "));
		assertEquals(WINDOWS, CompareSettings.target("windows"));
		assertEquals(WINDOWS, CompareSettings.target(null));
		assertEquals(WINDOWS, CompareSettings.target(""));
		assertEquals(WINDOWS, CompareSettings.target("word")); // not known: the default, logged
	}

	/** Set to Word for Windows, a Differencer writes what one left alone writes, byte for byte */
	@Test public void theDefaultIsWhatWindowsWrites() throws Exception {
		Body[][] pairs = {
				{ body(anchor(1), p(B), p(A), anchor(2)), body(anchor(1), p(A), p(B), anchor(2)) },
				{ body(anchor(1), p(A), p(B_EDITED), anchor(2)), body(anchor(1), p(A + " " + B), anchor(2)) },
				{ body(anchor(1), tbl(p("one"), p("two"), p("three")), anchor(2)), body(anchor(1), tbl(p("one"), p("three")), anchor(2)) } };
		for (int k = 0; k < pairs.length; k++) {
			Body[] pair = pairs[k];
			Differencer.nextId = 0;
			String unset = redline(pair[0], pair[1], null, null);
			Differencer.nextId = 0;
			assertEquals(unset, redline(pair[0], pair[1], null, WINDOWS));
			Differencer.nextId = 0;
			String mac = redline(pair[0], pair[1], null, MAC);
			// (a column inserted, its one change: the same under either target, its cells marked, D14)
			if (k == 2) assertEquals(unset, mac);
			else assertFalse(unset.equals(mac));
		}
	}

	// ------------------------------------------------------------------ insertions first, at every level

	/** Words in a pair (rounds w1 to w12): the insertion, then the deletion it replaces */
	@Test public void wordsInsertedFirst() throws Exception {
		Body newer = body(anchor(1), p(B_EDITED), anchor(2)), older = body(anchor(1), p(B), anchor(2));
		assertBetween(mac(newer, older), "kept " + B_MAC);
		assertBetween(windows(newer, older), "kept " + B_WINDOWS);
	}

	/** Whole paragraphs (section 3.7): those inserted, then those deleted */
	@Test public void wholeParagraphsInsertedFirst() throws Exception {
		Body newer = body(anchor(1), p(A), anchor(2)), older = body(anchor(1), p(B), anchor(2));
		assertBetween(mac(newer, older), "INS [+" + A + "+]", "DEL [-" + B + "-]");
		assertBetween(windows(newer, older), "DEL [-" + B + "-]", "INS [+" + A + "+]");
	}

	/**
	 * A split and a merge (round w8's split8 K and F cases, merge8 M0; w1's structure): a split's deleted space
	 * stands after the new mark, at the second part's start; a merge's inserted space before the deleted mark, at the
	 * first part's end.  Windows writes each on the other side of the mark.
	 */
	@Test public void aMarkAgainstTheSpaceBesideIt() throws Exception {
		Body two = body(anchor(1), p(A), p(B), anchor(2)), one = body(anchor(1), p(A + " " + B), anchor(2));
		assertBetween(mac(two, one), "INS " + A, "kept [- -]" + B);
		assertBetween(windows(two, one), "INS " + A + "[- -]", "kept " + B);
		assertBetween(mac(one, two), "DEL " + A + "[+ +]", "kept " + B);
		assertBetween(windows(one, two), "DEL " + A, "kept [+ +]" + B);
	}

	/**
	 * A split whose first part ends in a change (round w8's split8: F5 and X1, the last word replaced; X2, words
	 * added): the insertion with the new mark in it, then the deletion at the second part's head, the full stop the
	 * two share kept in neither.  Windows writes the same two changes before the mark, the deletion first.
	 */
	@Test public void aSplitWhoseFirstPartEndsInAChange() throws Exception {
		Body older = body(anchor(1), p(A + " " + B), anchor(2));
		String head = A.replace(" jurat.", "");
		Body replaced = body(anchor(1), p(A.replace("jurat", "kenya")), p(B), anchor(2));
		assertBetween(mac(replaced, older), "INS " + head + " [+kenya.+]", "kept [-jurat. -]" + B);
		assertBetween(windows(replaced, older), "INS " + head + " [-jurat. -][+kenya.+]", "kept " + B);
		Body added = body(anchor(1), p(A.replace(".", " kenya lorca.")), p(B), anchor(2));
		assertBetween(mac(added, older), "INS " + head + " jurat[+ kenya lorca.+]", "kept [-. -]" + B);
		assertBetween(windows(added, older), "INS " + head + " jurat[-. -][+ kenya lorca.+]", "kept " + B);
	}

	// ------------------------------------------------------------------ empty paragraphs

	/**
	 * An empty paragraph given text keeps its mark (section 3.7; round w5's Z2, w7's fill7 B1), where Windows deletes
	 * it and inserts a paragraph; and a paragraph emptied is deleted, an empty one inserted (Z1), where Windows keeps
	 * its mark: each Word writes the one as the other writes its reverse.
	 */
	@Test public void anEmptyParagraphGivenTextKeepsItsMark() throws Exception {
		Body text = body(anchor(1), p(A), anchor(2)), empty = body(anchor(1), EMPTY, anchor(2));
		assertBetween(mac(text, empty), "kept [+" + A + "+]");
		assertBetween(windows(text, empty), "DEL ", "INS [+" + A + "+]");
		assertBetween(mac(empty, text), "INS ", "DEL [-" + A + "-]");
		assertBetween(windows(empty, text), "kept [-" + A + "-]");
	}

	/**
	 * Only where nothing changed follows in the range (fill7): after an edited paragraph the empty one still keeps its
	 * mark (B3); before one, the text is a paragraph inserted and the empty one is deleted (B2, B4; w10's c14, c15).
	 */
	@Test public void anEmptyParagraphGivenTextBeforeAnEditedOne() throws Exception {
		assertBetween(mac(body(anchor(1), p(B_EDITED), p(A), anchor(2)), body(anchor(1), p(B), EMPTY, anchor(2))), "kept " + B_MAC, "kept [+" + A + "+]");
		assertBetween(mac(body(anchor(1), p(A), p(B_EDITED), anchor(2)), body(anchor(1), EMPTY, p(B), anchor(2))), "INS [+" + A + "+]", "DEL ", "kept " + B_MAC);
	}

	/**
	 * With other paragraphs beside it (fill7 B6 to B8; ext7 C7, C8; w9's p10), the empty paragraph's mark is the
	 * range's last, kept: what is inserted comes first, the last of it at the head of the first paragraph deleted.
	 */
	@Test public void theEmptyParagraphsMarkIsTheRangesLast() throws Exception {
		// B6: another paragraph inserted with the text
		assertBetween(mac(body(anchor(1), p(A), p(B), anchor(2)), body(anchor(1), EMPTY, anchor(2))), "INS [+" + A + "+]", "kept [+" + B + "+]");
		// B8: two empty paragraphs both given text
		assertBetween(mac(body(anchor(1), p(A), p(B), anchor(2)), body(anchor(1), EMPTY, EMPTY, anchor(2))), "INS [+" + A + "+]", "DEL [+" + B + "+]", "kept ");
		// C7: a paragraph replaced, then the empty one given text
		assertBetween(mac(body(anchor(1), p(C), p(A), anchor(2)), body(anchor(1), p(B), EMPTY, anchor(2))), "INS [+" + C + "+]", "DEL [+" + A + "+][-" + B + "-]", "kept ");
	}

	/**
	 * An empty paragraph between a paragraph and its edited version (section 3.5; round w7's tie7).  Older P and an
	 * empty paragraph, newer an empty paragraph and P edited: Mac deletes P's mark and the older's empty paragraph
	 * keeps its own (A1), where Windows keeps P's and deletes the empty one's; of two empty paragraphs the last keeps
	 * it (A5).  Only where the range holds nothing else: with a paragraph inserted before (A7), or a second edited
	 * one after (A4), Mac too keeps P's mark and deletes the empty paragraph.
	 */
	@Test public void anEmptyParagraphBesideAnEditedOne() throws Exception {
		Body older = body(anchor(1), p(B), EMPTY, anchor(2));
		Body newer = body(anchor(1), EMPTY, p(B_EDITED), anchor(2));
		assertBetween(mac(newer, older), "INS ", "DEL " + B_MAC, "kept ");
		assertBetween(windows(newer, older), "INS ", "kept " + B_WINDOWS, "DEL ");
		assertBetween(mac(body(anchor(1), EMPTY, EMPTY, p(B_EDITED), anchor(2)), body(anchor(1), p(B), EMPTY, EMPTY, anchor(2))),
				"INS ", "INS ", "DEL " + B_MAC, "DEL ", "kept ");
		assertBetween(mac(body(anchor(1), p(C), EMPTY, p(B_EDITED), anchor(2)), older), "INS [+" + C + "+]", "INS ", "kept " + B_MAC, "DEL ");
		assertBetween(mac(body(anchor(1), EMPTY, p(B_EDITED), p(C.replace("welby", "yyyyy")), anchor(2)), body(anchor(1), p(B), EMPTY, p(C), anchor(2))),
				"INS ", "kept " + B_MAC, "DEL ", "kept " + C.replace("welby", "[+yyyyy+][-welby-]"));
	}

	// ------------------------------------------------------------------ which of two equal things stays; moves

	/** Round w15's D4: of two paragraphs swapped the newer's first stays in place, where Windows keeps the older's first */
	@Test public void ofTwoSwappedTheNewersFirstStays() throws Exception {
		Body newer = body(anchor(1), p(B), p(A), anchor(2)), older = body(anchor(1), p(A), p(B), anchor(2));
		assertBetween(mac(newer, older), "MOVEFROM {FS 1}[<" + A + "<]", "{FE 1}", "kept " + B, "MOVETO {TS 1}[>" + A + ">]", "{TE 1}");
		assertBetween(windows(newer, older), "MOVETO {TS 1}[>" + B + ">]", "{TE 1}", "kept " + A, "MOVEFROM {FS 1}[<" + B + "<]", "{FE 1}");
	}

	/**
	 * Round w16's cells (T5; w3's ratio): two cells' texts swapped.  Each cell's move out is written before the move
	 * in (w18's C1 and CL: side by side, the moved-from first), though Mac writes an insertion before a deletion.
	 */
	@Test public void sideBySideTheMovedFromIsFirst() throws Exception {
		List<String> view = mac(body(anchor(1), tbl(p(B), p(A)), anchor(2)), body(anchor(1), tbl(p(A), p(B)), anchor(2)));
		assertBetween(view, "c1 | kept {FS 1}[<" + A + "<]{TS 2}{FE 1}[>" + B + ">]{TE 2}", "c2 | kept {FS 2}[<" + B + "<]{TS 1}{FE 2}[>" + A + ">]{TE 1}");
	}

	/**
	 * A lead-in sentence moved out of a paragraph otherwise deleted to the start of a paired paragraph (met in a real
	 * document pair, CR-096 phase 7): the older's paragraph emptied, the newer's empty one in its place.  Mac writes
	 * the paragraph emptied as an empty one inserted and the older deleted, mark and all (w5's Z1), and the lead-in is
	 * still a move, as Word for Mac moves it and Windows does: I5 (a paragraph deleted whole joined to another's start
	 * is a move only where it outweighs the text it joins) is for a paragraph whose text moves whole, not a sentence.
	 */
	@Test public void aLeadInMovedOutOfAParagraphOtherwiseDeleted() throws Exception {
		// (the paragraph which receives the lead-in outweighs the one it leaves, as I5 asks)
		String lead = "Wexford rules.";
		Body newer = body(anchor(1), p(lead + " " + A + " " + B_EDITED + " " + C), EMPTY, anchor(2)),
				older = body(anchor(1), p(A + " " + B + " " + C), p(lead + " Ulmer varna welby."), anchor(2));
		for (CompareTarget target : new CompareTarget[] { MAC, WINDOWS }) {
			String redline = redline(newer, older, null, target);
			assertTrue(target + ": " + redline, redline.contains("<w:moveTo ") && redline.contains("<w:moveFrom "));
		}
		mac(newer, older);
		windows(newer, older);
	}

	/**
	 * Round w15's ME: three paragraphs moved past three shorter ones, the middle one of the three edited.  Only the
	 * paragraphs which are the same weigh: the three shorter stay, the two unedited move, and the edited one is
	 * deleted and inserted whole.  Windows keeps the edited one's block in place and pairs it.
	 */
	@Test public void anEditedParagraphDoesNotKeepItsBlockInPlace() throws Exception {
		String s1 = "Shorter one here.", s2 = "Shorter two here.", s3 = "Shorter three here.", l1 = "Longer first here now.", l3 = "Longer third here now.";
		Body newer = body(anchor(1), p(s1), p(s2), p(s3), p(l1), p(B_EDITED), p(l3), anchor(2)), older = body(anchor(1), p(l1), p(B), p(l3), p(s1), p(s2), p(s3), anchor(2));
		assertBetween(mac(newer, older), "MOVEFROM {FS 1}[<" + l1 + "<]", "{FE 1}", "DEL [-" + B + "-]", "MOVEFROM {FS 2}[<" + l3 + "<]", "{FE 2}",
				"kept " + s1, "kept " + s2, "kept " + s3,
				"MOVETO {TS 1}[>" + l1 + ">]", "{TE 1}", "INS [+" + B_EDITED + "+]", "MOVETO {TS 2}[>" + l3 + ">]", "{TE 2}");
		assertBetween(windows(newer, older), "MOVETO {TS 1}[>" + s1 + ">]", "MOVETO [>" + s2 + ">]", "MOVETO [>" + s3 + ">]", "{TE 1}",
				"kept " + l1, "kept " + B_WINDOWS, "kept " + l3,
				"MOVEFROM {FS 1}[<" + s1 + "<]", "MOVEFROM [<" + s2 + "<]", "MOVEFROM [<" + s3 + "<]", "{FE 1}");
	}

	/**
	 * Of two unequal things which change places the larger stays, as under Windows; the newer's first stays only where
	 * the two are equal ({@link #ofTwoSwappedTheNewersFirstStays}).  A paragraph moved past three holding more text,
	 * two of the three given an indent on the way (met in a real document pair, where Word for Mac keeps the larger
	 * block): a paragraph whose text is the same weighs in the plan whatever its properties, so the three stay and
	 * the one moves.  (Only an edited paragraph weighs nothing: {@link #anEditedParagraphDoesNotKeepItsBlockInPlace}.
	 * Until this was built the indented two weighed nothing either, the three were moved and the one, the newer's
	 * first, kept.)
	 */
	@Test public void theLargerBlockStaysWhateverItsParagraphsProperties() throws Exception {
		Body newer = body(anchor(1), p(D), p(A), indented(B), indented(C), anchor(2)), older = body(anchor(1), p(A), p(B), p(C), p(D), anchor(2));
		String[] expected = { "MOVETO {TS 1}[>" + D + ">]", "{TE 1}", "kept " + A, "kept {pPrChange}" + B, "kept {pPrChange}" + C,
				"MOVEFROM {FS 1}[<" + D + "<]", "{FE 1}" };
		assertBetween(mac(newer, older), expected);
		assertBetween(windows(newer, older), expected);
		// the other way round too: the three stay
		assertBetween(mac(older, newer), "MOVEFROM {FS 1}[<" + D + "<]", "{FE 1}", "kept " + A, "kept {pPrChange}" + B, "kept {pPrChange}" + C,
				"MOVETO {TS 1}[>" + D + ">]", "{TE 1}");
	}

	/**
	 * A word moved from the end of one sentence to the end of the one before, the two sentences ending alike, the
	 * word a run of its own with other properties (met in a real document pair; both Words mark the word alone, once
	 * inserted and once deleted).  The word's two runs have no partner, and a run's tags and properties are about
	 * as many tokens as the sentence between them: the script took the two runs for each other, kept the word, and
	 * deleted the sentence before it and inserted it after, ten tokens marked for two.  Two runs with no partner are
	 * now matched only where they stand between the same two matched words, under either target (the default had the
	 * fault the other way round; Jason: "Yes, default too").
	 */
	@Test public void aWordInARunOfItsOwnMovedPastASentence() throws Exception {
		String plain = "<w:color w:val=\"000000\"/><w:sz w:val=\"18\"/>",
				other = "<w:rFonts w:cs=\"Times New Roman\"/><w:color w:val=\"000000\"/><w:sz w:val=\"18\"/><w:szCs w:val=\"18\"/>";
		String lead = "Lead words stand here before. Alpha bravo cargo delta ", sentence = ". Echo bravo cargo delta ", tail = ". Gamma words stand after it all.";
		Body newer = body(anchor(1), "<w:p>" + run(plain, lead) + run(other, "mango") + run(plain, sentence) + run(plain, tail) + "</w:p>", anchor(2)),
				older = body(anchor(1), "<w:p>" + run(plain, lead) + run(plain, sentence) + run(other, "mango") + run(plain, tail) + "</w:p>", anchor(2));
		assertBetween(mac(newer, older), "kept " + lead + "[+mango+]" + sentence + "[-mango-]" + tail);
		assertBetween(mac(older, newer), "kept " + lead + "[-mango-]" + sentence + "[+mango+]" + tail);
		assertBetween(windows(newer, older), "kept " + lead + "[+mango+]" + sentence + "[-mango-]" + tail);
		assertBetween(windows(older, newer), "kept " + lead + "[-mango-]" + sentence + "[+mango+]" + tail);
	}

	private static String run(String properties, String text) {
		return "<w:r><w:rPr>" + properties + "</w:rPr><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static String indented(String text) {
		return "<w:p><w:pPr><w:ind w:left=\"432\"/></w:pPr>" + MovesAsWordComparesTest.r(text) + "</w:p>";
	}

	/**
	 * Round w16's whole16: text taken out to a paragraph of its own is a move only where it is whole sentences of the
	 * paragraph it leaves (W1, W2); a phrase from the middle of a sentence is deleted and inserted (W3, W4), which
	 * Windows writes as a move.
	 */
	@Test public void aPhraseTakenToANewParagraphIsNoMove() throws Exception {
		String phrase = "holme ivrea jurat alban berol", before = "Kelso lumen mirza norba oswin ", after = "pradu quila rhone salva tigre abner bixby.";
		Body newer = body(anchor(1), p(before + after), p(F1), p(F2), p(phrase), anchor(2)), older = body(anchor(1), p(before + phrase + " " + after), p(F1), p(F2), anchor(2));
		assertBetween(mac(newer, older), "kept " + before + "[-" + phrase + " -]" + after, "kept " + F1, "kept " + F2, "INS [+" + phrase + "+]");
		assertBetween(windows(newer, older), "kept " + before + "{FS 1}[<" + phrase + "<]{FE 1}[- -]" + after, "kept " + F1, "kept " + F2, "INS {TS 1}[>" + phrase + ">]{TE 1}");
		assertBetween(mac(body(anchor(1), p(A + " " + C), p(F1), p(F2), p(B), anchor(2)), body(anchor(1), p(A + " " + B + " " + C), p(F1), p(F2), anchor(2))),
				"kept " + A + " {FS 1}[<" + B + "<]{FE 1}[- -]" + C, "kept " + F1, "kept " + F2, "INS {TS 1}[>" + B + ">]{TE 1}");
	}

	/**
	 * Round w18's pre18 (w16's W9): a paragraph joined to the start of another is a move only where it outweighs the
	 * text it joins, as on Windows and the same way round; to another's end it moves at any length (W5).
	 */
	@Test public void aParagraphJoinedToAnothersStart() throws Exception {
		assertBetween(mac(body(anchor(1), p(F1), p(F2), p(A + " " + B), anchor(2)), body(anchor(1), p(A), p(F1), p(F2), p(B), anchor(2))),
				"DEL [-" + A + "-]", "kept " + F1, "kept " + F2, "kept [+" + A + " +]" + B);
		String longer = A.replace(".", "") + " " + C.replace(".", "").toLowerCase() + " " + D.replace(".", "").toLowerCase() + "."; // one sentence of 30 words
		assertBetween(mac(body(anchor(1), p(F1), p(F2), p(longer + " " + B), anchor(2)), body(anchor(1), p(longer), p(F1), p(F2), p(B), anchor(2))),
				"DEL {FS 1}[<" + longer + "<]{FE 1}", "kept " + F1, "kept " + F2, "kept {TS 1}[>" + longer + ">]{TE 1}[+ +]" + B);
		assertBetween(mac(body(anchor(1), p(F1), p(F2), p(B + " " + A), anchor(2)), body(anchor(1), p(A), p(F1), p(F2), p(B), anchor(2))),
				"DEL {FS 1}[<" + A + "<]{FE 1}", "kept " + F1, "kept " + F2, "kept " + B + "[+ +]{TS 1}[>" + A + ">]{TE 1}");
	}

	/**
	 * Round w18's tail18, T25_25 and T40_25: a last sentence joined to the end of a paragraph further on, no move
	 * (it holds no more than what stays of its paragraph).  The paragraph it joins has it inserted with the new mark,
	 * and the older mark is then deleted, on a paragraph of nothing else.  Windows deletes the older mark first, and
	 * inserts the sentence as a paragraph.
	 */
	@Test public void aLastSentenceJoinedFurtherOn() throws Exception {
		String n = "Toloto fepake nukuru neduku rokura senima dobesu kalune reluda degaku.";
		String b = A.replace(".", "") + " " + C.replace(".", "").toLowerCase() + " egbert farol gamma hindo istra.";
		String a = B.replace(".", "") + " " + D.replace(".", "").toLowerCase() + " ulmer varna welby xenia yarde.";
		Body newer = body(anchor(1), p(a), p(F1), p(F2), p(n + " " + b), anchor(2)), older = body(anchor(1), p(a + " " + b), p(F1), p(F2), p(n), anchor(2));
		assertBetween(mac(newer, older), "kept " + a + "[- " + b + "-]", "kept " + F1, "kept " + F2, "INS " + n + "[+ " + b + "+]", "DEL ");
		assertBetween(windows(newer, older), "kept " + a + "[- " + b + "-]", "kept " + F1, "kept " + F2, "DEL " + n, "INS [+ " + b + "+]");
	}

	// ------------------------------------------------------------------ tables

	/**
	 * Rounds w3 (tables, columns), w5 (cells5) and w8 (cells8): in a table whose grid changes, Word for Mac marks
	 * the cells of a column inserted or deleted with no w:cellIns or w:cellDel, only a w:tcPrChange, so that its
	 * redline rejected keeps an inserted column's cells, emptied, and accepted a deleted one's.  That isn't copied
	 * (D14, Jason: "Keep docx4j's marks"): the cell is marked under either target, and the redline round-trips
	 * exactly.
	 */
	@Test public void aColumnsCellsAreMarkedUnderEitherTarget() throws Exception {
		Body newer = body(anchor(1), tbl(p("one"), p("two"), p("three")), anchor(2)), older = body(anchor(1), tbl(p("one"), p("three")), anchor(2));
		for (CompareTarget target : new CompareTarget[] { MAC, WINDOWS }) {
			String redline = redline(newer, older, null, target);
			assertTrue(target + ": " + redline, redline.contains("<w:cellIns"));
		}
		mac(newer, older); // each round-trips exactly, both ways round
		windows(newer, older);
		mac(older, newer);
		windows(older, newer);
	}

	// ------------------------------------------------------------------ every redline round-trips

	/**
	 * Random documents rearranged, both ways round (paragraphs moved, copied, deleted, inserted, edited, emptied,
	 * split, a split part's last word replaced, merged, sentences carried from one to another): every Mac redline
	 * round-trips, each side's paragraphs in order.
	 */
	@Test(timeout = 300000) public void randomRearrangementsRoundTrip() throws Exception {
		java.util.Random random = new java.util.Random(20261206L);
		for (int round = 0, rounds = Integer.getInteger("moves.rounds", 150); round < rounds; round++) {
			List<String> older = new ArrayList<String>();
			int n = 4 + random.nextInt(10);
			for (int i = 0; i < n; i++) older.add(randomParagraph(random, round * 100 + i));
			List<String> newer = new ArrayList<String>(older);
			for (int edits = 1 + random.nextInt(4); edits > 0; edits--) {
				int at = random.nextInt(newer.size()), kind = random.nextInt(10);
				if (kind == 0 && newer.size() > 2) {
					newer.remove(at);
				} else if (kind == 1) {
					newer.add(at, randomParagraph(random, round * 100 + 50 + edits));
				} else if (kind == 2) {
					newer.set(at, newer.get(at).replaceFirst(" [a-z]+ ", " changed "));
				} else if (kind == 3) {
					newer.add(random.nextInt(newer.size() + 1), newer.get(at)); // a copy
				} else if (kind == 4) {
					newer.add(at, "");
				} else if (kind == 5 && newer.get(at).contains(". ")) {
					// its last sentence carried to the end of another paragraph
					String t = newer.get(at);
					int cut = t.lastIndexOf(". ") + 1, to = random.nextInt(newer.size());
					if (to != at && !newer.get(to).isEmpty()) {
						newer.set(to, newer.get(to) + t.substring(cut));
						newer.set(at, t.substring(0, cut));
					}
				} else if (kind == 6 && newer.get(at).contains(". ")) {
					// split before its last sentence, the first part's last word replaced now and then
					String t = newer.get(at);
					int cut = t.lastIndexOf(". ") + 1;
					String head = t.substring(0, cut);
					if (random.nextBoolean()) head = head.replaceFirst(" [a-z0-9]+\\.$", " changed.");
					newer.set(at, head);
					newer.add(at + 1, t.substring(cut + 1));
				} else if (kind == 7) {
					newer.set(at, ""); // emptied
				} else if (kind == 8 && at + 1 < newer.size() && !newer.get(at).isEmpty() && !newer.get(at + 1).isEmpty()) {
					newer.set(at, newer.get(at) + " " + newer.get(at + 1)); // merged
					newer.remove(at + 1);
				} else {
					// a block of one to three moved
					int length = Math.min(1 + random.nextInt(3), newer.size() - at);
					List<String> block = new ArrayList<String>(newer.subList(at, at + length));
					for (int k = 0; k < length; k++) newer.remove(at);
					newer.addAll(random.nextInt(newer.size() + 1), block);
				}
			}
			if (newer.isEmpty()) newer.add("");
			String[] o = new String[older.size()], nw = new String[newer.size()];
			for (int i = 0; i < o.length; i++) o[i] = p(older.get(i));
			for (int i = 0; i < nw.length; i++) nw[i] = p(newer.get(i));
			try {
				mac(body(nw), body(o));
				mac(body(o), body(nw));
				compared(body(nw), body(o), Boolean.FALSE, MAC);
			} catch (AssertionError e) {
				throw new AssertionError("round " + round + ": older " + older + "\nnewer " + newer + "\n" + e.getMessage(), e);
			}
		}
	}
}
