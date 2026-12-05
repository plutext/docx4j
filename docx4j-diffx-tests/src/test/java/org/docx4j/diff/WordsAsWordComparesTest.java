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
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.transform.stream.StreamResult;

import org.docx4j.XmlUtils;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Body;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.pageseeder.diffx.load.DOMLoader;
import org.pageseeder.diffx.xml.Sequence;

/**
 * CR-096 phase 5: the words inside a paired paragraph, as Word's compare marks them.  Each case is one string,
 * Word's own marking of a purpose-built pair (Word 365 for Windows, every Compare option on, word level; CR-096
 * sections 3.1 to 3.6), [-deleted-] and [+inserted+], each bracket one w:del or one w:ins in Word's redline.  The
 * older text is the string with its insertions left out, the newer with its deletions left out; docx4j's redline
 * of the two must be the string, bracket for bracket, and accepting and rejecting it must give the two back.
 * <p>
 * The cases Word hasn't been seen to decide are in {@link #provisional}, and say so.
 */
public class WordsAsWordComparesTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String SECT = "<w:sectPr><w:pgSz w:w=\"12240\" w:h=\"15840\"/></w:sectPr>";

	private static String p(String content) {
		return "<w:p>" + content + "</w:p>";
	}

	private static String r(String rPr, String text) {
		return "<w:r>" + (rPr == null ? "" : "<w:rPr>" + rPr + "</w:rPr>") + "<w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static String anchor(int i) {
		return p(r(null, "Anchor " + i + ": this paragraph is the same in both documents, and unlike any other."));
	}

	private static String cell(String text) {
		return "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"3000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr>" + p(r(null, text)) + "</w:tc></w:tr></w:tbl>";
	}

	private static Body body(String... blocks) throws Exception {
		StringBuilder b = new StringBuilder();
		for (String block : blocks) b.append(block);
		return ((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>" + b + SECT + "</w:body></w:document>")).getBody();
	}

	private static String redline(Body newer, Body older) {
		return redline(newer, older, null);
	}

	/** @param target which Word's redline; null for the default */
	private static String redline(Body newer, Body older, CompareTarget target) {
		StringWriter sw = new StringWriter();
		Differencer differencer = new Differencer();
		if (target != null) differencer.setCompareTarget(target);
		differencer.diff(newer, older, new StreamResult(sw), "test", GoldenOutputTest.fixedDate(), null, null);
		String out = sw.toString();
		assertFalse("diffx markup in the redline: " + out, Pattern.compile("\\sdfx:[A-Za-z]+=|<(dfx:)?(ins|del)[ >]|\\s(ins|del):[A-Za-z]+=").matcher(out).find());
		return out;
	}

	/** The redline's paragraphs, each its text: every w:del a [-bracket-], every w:ins a [+bracket+], none merged */
	private static List<String> marked(String redline) {
		List<String> out = new ArrayList<String>();
		Matcher m = Pattern.compile("(?s)<w:p(?: [^>]*)?/>|<w:p[ >].*?</w:p>").matcher(redline.substring(redline.indexOf("<w:body")));
		while (m.find()) {
			StringBuilder s = new StringBuilder();
			Matcher t = Pattern.compile("(?s)<w:(ins|del) [^>]*>|</w:(ins|del)>|<w:(t|delText)[^>]*>([^<]*)</w:(?:t|delText)>")
					.matcher(m.group().replaceFirst("(?s)<w:pPr>.*?</w:pPr>", ""));
			while (t.find()) {
				if (t.group(1) != null) s.append("ins".equals(t.group(1)) ? "[+" : "[-");
				else if (t.group(2) != null) s.append("ins".equals(t.group(2)) ? "+]" : "-]");
				else s.append(t.group(4));
			}
			out.add(s.toString());
		}
		return out;
	}

	private static String older(String marked) {
		return marked.replaceAll("\\[\\+.*?\\+\\]", "").replaceAll("\\[-(.*?)-\\]", "$1");
	}

	private static String newer(String marked) {
		return marked.replaceAll("\\[-.*?-\\]", "").replaceAll("\\[\\+(.*?)\\+\\]", "$1");
	}

	private static String text(Body body) {
		StringBuilder s = new StringBuilder();
		Matcher t = Pattern.compile("(?s)<w:p[ >/]|<w:t[^>]*>([^<]*)</w:t>").matcher(XmlUtils.marshaltoString(body, true, false));
		while (t.find()) s.append(t.group(1) == null ? "\n" : t.group(1));
		return s.toString();
	}

	/** The redline of two bodies; accepting it gives the newer's paragraphs and text, rejecting it the older's */
	private static String roundTrips(Body newer, Body older) throws Exception {
		return roundTrips(newer, older, null);
	}

	private static String roundTrips(Body newer, Body older, CompareTarget target) throws Exception {
		String redline = redline(newer, older, target);
		for (boolean accept : new boolean[] { true, false }) {
			String xml = redline.substring(redline.indexOf("<w:body")).replaceFirst("<w:body[^>]*>", "<w:body>");
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + ">" + xml + "</w:document>"));
			if (accept) TrackedChanges.acceptAll(pkg);
			else TrackedChanges.rejectAll(pkg);
			assertEquals((accept ? "accept all\n" : "reject all\n") + redline, text(accept ? newer : older),
					text(pkg.getMainDocumentPart().getJaxbElement().getBody()));
		}
		return redline;
	}

	/** docx4j's marking of the pair this marking is of: one paragraph between two anchors, or one cell */
	private static void assertMarked(String expected, boolean inCell) throws Exception {
		String o = older(expected), n = newer(expected);
		Body ob = inCell ? body(anchor(1), cell(o), anchor(2)) : body(anchor(1), p(r(null, o)), anchor(2));
		Body nb = inCell ? body(anchor(1), cell(n), anchor(2)) : body(anchor(1), p(r(null, n)), anchor(2));
		List<String> got = marked(roundTrips(nb, ob));
		assertTrue("expected " + expected + "\nbut got " + got, got.contains(expected));
	}

	/** Round 1's token pairs (K00 to K13), as Word marks them */
	@Test
	public void tokensRoundOne() throws Exception {
		for (String expected : new String[] {
				"The fee is ($1,[-250-][+750+]), payable monthly.",
				"Interest accrues at 3.[-5-][+75+]% a year.",
				"The term starts on 1 [-January-][+February+] 2025.",
				"A well-[-known-][+understood+] method is used.",
				"The Supplier [-don't-][+doesn't+] warrant fitness.",
				"Contact [-legal-][+notices+]@example.com for notices.",
				"See clause 4.2([-b-][+c+])(iii) for details.",
				"The notice period [+for either party +]applies.",
				"Payment within [-thirty-][+forty-five+] days.",
				"[+i.+]e.[-g.-] the goods",
				"Two[- -] spaces here.",
				// Japanese: a run of one script is a token
				"\u672c\u5951\u7d04\u306f[-\u65e5\u672c\u6cd5-][+\u82f1\u56fd\u6cd5+]\u306b\u6e96\u62e0\u3059\u308b\u3002",
				"[-R\u00e9sum\u00e9-][+Resume+] of the [-na\u00efve-][+naive+] approach.",
				"Section 10 [-\u2014-][+\u2013+] Remedies" }) {
			assertMarked(expected, false);
		}
	}

	/** Round 2's token pairs (Q00 to Q13), as Word marks them */
	@Test
	public void tokensRoundTwo() throws Exception {
		for (String expected : new String[] {
				"The Buyer [-and/-]or its agents may inspect.",
				"He said [-\"-][+\u201c+]approved[-\"-][+\u201d+] yesterday.",
				"The rate is 1.[-50-][+75+] per unit.",
				"Items 1, 2, [-3-][+4+] apply.",
				"A fee of [-1-][+10+],000 is due.",
				"Meetings start at [-10-][+11+]:30 sharp.",
				"See https://example.com/terms/[-a-][+b+] for details.",
				"Smith &amp; [-Jones-][+Brown+] LLP act.",
				"The goods\u2014[-all-][+most+] of them\u2014are covered.",
				"And so [-on-][+forth+]\u2026 until the end.",
				// Chinese: the sentence one token, its full stop another.  That the two are a pair at all is the
				// pairing measure counting Han by the character (provisional)
				"[-\u4e2d\u534e\u4eba\u6c11\u5171\u548c\u56fd\u6cd5\u5f8b\u9002\u7528\u4e8e\u672c\u5408\u540c-]"
						+ "[+\u4e2d\u534e\u4eba\u6c11\u5171\u548c\u56fd\u6cd5\u89c4\u9002\u7528\u4e8e\u672c\u5408\u540c+]\u3002",
				// Korean splits at its spaces
				"\ud55c\uad6d [-\ubc95\ub960\uc774-][+\ubc95\ub839\uc774+] \uc801\uc6a9\ub429\ub2c8\ub2e4.",
				"Section 12(a)([-ii-][+iii+]) applies.",
				"The [-3rd-][+4th+] party pays." }) {
			assertMarked(expected, false);
		}
	}

	/**
	 * Grouping, and what is aligned (rounds 1, 2 and 5): adjacent changed words are one deletion then one insertion;
	 * a word both keep stays between them; a comma or a number's full stop both keep inside a change doesn't; a
	 * word matches whatever follows it; only a change's common start and end stay out of it.
	 */
	@Test
	public void grouping() throws Exception {
		for (String expected : new String[] {
				"R05 k=08: [-alpha5-][+amber5+] bravo5 [-charlie5 delta5-][+cedar5 dune5+] echo5 foxtrot5 golf5 hotel5 india5 juliet5 "
						+ "[-kilo5 lima5-][+kelp5 loam5+] mike5 november5 [-oscar5-][+opal5+] papa5 [-quebec5 romeo5-][+quartz5 reed5+] sierra5 tango5.",
				"R10 k=18: [-alpha10 bravo10 charlie10 delta10-][+amber10 birch10 cedar10 dune10+] echo10 "
						+ "[-foxtrot10 golf10 hotel10 india10 juliet10 kilo10 lima10 mike10-][+fjord10 grove10 heath10 inlet10 jade10 kelp10 loam10 marsh10+]"
						+ " november10 [-oscar10 papa10 quebec10 romeo10 sierra10 tango10-][+opal10 pine10 quartz10 reed10 shale10 thyme10+].",
				// shared commas inside a change are not kept; "mipenu, " is
				"[-gidele gusolu gotota, lagufe fepeso-][+vovule vutabu bebeni, mitemo ligiza+] mipenu, [-pukoni delomi tiliva, ziluka-][+gebagu kafiro rasiki, gosazi+].",
				// numbers both keep are words
				"[-pufura fopomo-][+lalona zorede+] 17 [-terosu ponune-][+leparu daguno+] 42 [-segiru-][+ladulo+] rafofu 93 "
						+ "[-kiduti gebape dubovo poredi-][+matone dudofi zuboso novidi+].",
				// 40 words against 10: "gebofa" kept though a space follows it on one side and the full stop on the other
				"[-tiriru geligu vopage -]daviba [-pemuke bedova sivofu bakeni toneni bitubo-][+vidabi+] nosoni "
						+ "[-lipogu vupozu kovusi zunere rotika-][+kusido+] bodiva [-momasi tibibo rinibu vubufi ruguke loruke -]pokolo "
						+ "[-sedomu tekisi difasu dulusi takumo mitube-][+ziruno+] dibolu [-lebefi kumane votumu gonina mufule-][+natupe+] gebofa"
						+ "[- mifezi mivezi begono-].",
				// and 10 against 40
				"[+bezafi vitate debava +]barebu [-bevodu-][+lobase rozibu tabibe vabusi futebu fosagu+] demuti "
						+ "[-rovigu-][+makimi zokofe fuzote napipo tenuvu+] napiba [+sufazo vemifi zurofe tapuso gebodu linuza +]zekotu "
						+ "[-vipeza-][+puziti sepuli somusu minuni tebuza sabate+] femeti [-suzoda-][+megoze nimozi segota baguro vimodo+] betabe"
						+ "[+ dapalo vakodu vapebo+].",
				"(c) Late delivery of the goods by the Supplier[+, as notified+].",
				"The second paragraph, which the newer document edits [-slightly-][+a little+].",
				"Clause five: [-either party-][+the Buyer+] may [-terminate-][+cancel+] on [-ninety-][+sixty+] days [-written -]notice "
						+ "[-to the other-][+given in writing+]." }) {
			assertMarked(expected, false);
		}
	}

	/** In a cell (rounds 1 and 3): a price replaced whole; and the one word two cells share kept, not their spaces */
	@Test
	public void inACell() throws Exception {
		assertMarked("Price [-21.00-][+22.50+]", true);
		assertMarked("[-romavo fitute -]busoti [-tebubu mapika-][+datufo nunizo zelavu tulutu+]", true);
	}

	/**
	 * Two atoms equal by their words but not by all their text, at a range's very start and very end: the words are
	 * kept, and only the delimiters after them marked.  (diffx's own trimming of a common start and end compares
	 * tokens by their text; it must not decide here.)
	 */
	@Test
	public void wordsEqualAtARangesEnds() throws Exception {
		assertMarked("alpha[+,+] one two three omega[+.+]", false);
		assertMarked("alpha[-;-] one [-two-][+deux+] three omega[-!-][+?+]", false);
	}

	/**
	 * The order is the target's (CR-096 phase 7; until then one static switch): Word for Mac's, the insertion first,
	 * gives the same changes the other way round; the default is Word for Windows'.
	 */
	@Test
	public void insertionFirst() throws Exception {
		Body older = body(anchor(1), p(r(null, "The term starts on 1 January 2025, or on 2 March.")), anchor(2));
		Body newer = body(anchor(1), p(r(null, "The term starts on 1 February 2025, or on 2 April.")), anchor(2));
		assertEquals("The term starts on 1 [+February+][-January-] 2025, or on 2 [+April+][-March-].",
				marked(roundTrips(newer, older, CompareTarget.MAC)).get(1));
		assertEquals("The term starts on 1 [-January-][+February+] 2025, or on 2 [-March-][+April+].",
				marked(roundTrips(newer, older, CompareTarget.WINDOWS)).get(1));
		assertEquals(marked(redline(newer, older, CompareTarget.WINDOWS)), marked(redline(newer, older)));
	}

	/** A text merely in two runs, or three, where the other document has one: no change (round 1, K50) */
	@Test
	public void runSplitIsNoChange() throws Exception {
		Body older = body(anchor(1), p(r(null, "K50: one run holds this whole sentence.")), anchor(2));
		Body two = body(anchor(1), p(r(null, "K50: one run holds ") + r(null, "this whole sentence.")), anchor(2));
		Body three = body(anchor(1), p(r("<w:b/>", "K50: one ") + r("<w:b/>", "run holds this ") + r("<w:b/>", "whole sentence.")), anchor(2));
		Body bold = body(anchor(1), p(r("<w:b/>", "K50: one run holds this whole sentence.")), anchor(2));
		for (Body[] pair : new Body[][] { { two, older }, { older, two }, { three, bold }, { bold, three } }) {
			String redline = roundTrips(pair[0], pair[1]);
			assertFalse(redline, redline.contains("<w:ins ") || redline.contains("<w:del "));
			assertEquals(redline, "K50: one run holds this whole sentence.", marked(redline).get(1));
		}
		// a word changed beside the boundary: that word alone, and no space deleted and inserted again
		Body edited = body(anchor(1), p(r(null, "K50: one run keeps ") + r(null, "this whole sentence.")), anchor(2));
		assertEquals("K50: one run [-holds-][+keeps+] this whole sentence.", marked(roundTrips(edited, older)).get(1));
	}

	/**
	 * Ties (CR-096 5b, R10; round 11).  Among alignments keeping as many words: the one keeping most delimiters
	 * beside them; then the earlier of two equal words, so that the change goes as late as it can.
	 */
	@Test
	public void ties() throws Exception {
		for (String expected : new String[] {
				// a doubled word loses its second
				"Marbun delko vantis [-vantis -]orrin pelda sumet.",
				"the [-the -]cat sat on the mat",
				// the middle of three is the one replaced
				"Sumet orrin kesh [-kesh-][+dosk+] kesh fenn ubrik sollan.",
				// (as before: words inserted beside the words they follow take the space after them)
				"The notice period [+for either party +]applies.",
				"Items a, b, [+x, +]c apply." }) {
			assertMarked(expected, false);
		}
		// New text which holds a word of the old ("a"), put in before "; a further ..": the older's "a" stays with
		// the "; a" after the new text, which keeps the semicolon beside it, not with the "a" inside the new text
		String font = "<w:rFonts w:cs=\"Times New Roman\"/>";
		String head = "The seller delivers the goods on time, ", tail = "; a further item follows here, and no more.";
		String added = "and the buyer pays a fair price for them";
		Body older = body(anchor(1), p(r(null, head) + r(null, tail)), anchor(2));
		Body newer = body(anchor(1), p(r(null, head) + r(font, added) + r(null, tail)), anchor(2));
		assertEquals(head + "[+" + added + "+]" + tail, marked(roundTrips(newer, older)).get(1));
		assertEquals(head + "[-" + added + "-]" + tail, marked(roundTrips(older, newer)).get(1));
		// the same where the new text starts with the word after the semicolon
		String tail2 = "; orrin pelda follows here, and no more.", added2 = "orrin kesh and the buyer pays for them";
		older = body(anchor(1), p(r(null, head) + r(null, tail2)), anchor(2));
		newer = body(anchor(1), p(r(null, head) + r(font, added2) + r(null, tail2)), anchor(2));
		assertEquals(head + "[+" + added2 + "+]" + tail2, marked(roundTrips(newer, older)).get(1));
	}

	/**
	 * A tab or a break in a run of its own is a delimiter, as a space is (CR-096 5b, R11): between two changed words
	 * it is deleted and inserted with them, each side's in one stretch; beside one changed word it is kept.  (A run
	 * holding only a tab or break has no text: its w:del or w:ins shows here as empty brackets.)
	 */
	@Test
	public void aTabOrBreakIsADelimiter() throws Exception {
		for (String element : new String[] { "<w:tab/>", "<w:br/>" }) {
			String between = "<w:r>" + element + "</w:r>";
			Body older = body(anchor(1), p(r(null, "Alpha bravo") + between + r(null, "charlie delta.")), anchor(2));
			Body newer = body(anchor(1), p(r(null, "Alpha echo") + between + r(null, "foxtrot delta.")), anchor(2));
			String redline = roundTrips(newer, older);
			assertEquals(redline, "Alpha [-bravo-][--][-charlie-][+echo+][++][+foxtrot+] delta.", marked(redline).get(1));
			assertEquals(redline, 2, count(redline, element.replace("/>", "")) - 0);
			newer = body(anchor(1), p(r(null, "Alpha echo") + between + r(null, "charlie delta.")), anchor(2));
			redline = roundTrips(newer, older);
			assertEquals(redline, "Alpha [-bravo-][+echo+]charlie delta.", marked(redline).get(1));
			assertEquals(redline, 1, count(redline, element.replace("/>", "")));
		}
	}

	/**
	 * Soft hyphens (CR-096 5b, R12).  A w:softHyphen element doesn't end a word: "data", the element, "base" is one
	 * word, replaced whole when "base" becomes "bank".  The soft hyphen character (U+00AD) is a token of its own:
	 * "data" and the character are kept and "base" replaced.
	 */
	@Test
	public void softHyphens() throws Exception {
		String hyphen = "<w:r><w:softHyphen/></w:r>";
		Body older = body(anchor(1), p(r(null, "The data") + hyphen + r(null, "base is kept.")), anchor(2));
		Body newer = body(anchor(1), p(r(null, "The data") + hyphen + r(null, "bank is kept.")), anchor(2));
		assertEquals("The [-data-][--][-base-][+data+][++][+bank+] is kept.", marked(roundTrips(newer, older)).get(1));
		assertMarked("The data\u00ad[-base-][+bank+] is kept.", false);
	}

	/**
	 * A changed stretch across a formatting boundary is one change (CR-096 5b, R13): each side's text of it deleted
	 * or inserted run by run, the deleted first, and no space at the boundary kept inside it.
	 */
	@Test
	public void aChangedStretchAcrossAFormattingBoundary() throws Exception {
		Body older = body(anchor(1), p(r(null, "Fenn ubrik alpha ") + r("<w:b/>", "bravo") + r(null, " charlie delta sollan taven.")), anchor(2));
		Body newer = body(anchor(1), p(r(null, "Fenn ubrik alpha echo foxtrot delta sollan taven.")), anchor(2));
		assertEquals("Fenn ubrik alpha [-bravo-][- charlie-][+echo foxtrot+] delta sollan taven.", marked(roundTrips(newer, older)).get(1));
		assertEquals("Fenn ubrik alpha [-echo foxtrot-][+bravo+][+ charlie+] delta sollan taven.", marked(roundTrips(older, newer)).get(1));
	}

	/**
	 * A phrase which a short paragraph repeats, with a run inserted after its first occurrence and one deleted after
	 * its second: each occurrence is kept where it stands.  (One build deleted the second and wrote it again.)
	 */
	@Test
	public void aRepeatedPhraseIsKeptWhereItStands() throws Exception {
		String color = "<w:color w:val=\"000000\"/>", font = "<w:rFonts w:cs=\"Times New Roman\"/><w:color w:val=\"000000\"/>";
		String phrase = "Torvan lisk orden marbun ";
		Body older = body(anchor(1), p(r(color, phrase) + r(color, ". " + phrase) + r(font, "yeld sollan") + r(color, ".")), anchor(2));
		Body newer = body(anchor(1), p(r(color, phrase) + r(font, "quill taven") + r(color, ". " + phrase) + r(color, ".")), anchor(2));
		assertEquals(phrase + "[+quill taven+]. " + phrase + "[-yeld sollan-].", marked(roundTrips(newer, older)).get(1));
	}

	private static int count(String s, String what) {
		return s.split(what, -1).length - 1;
	}

	/** The text of the bold runs, in order */
	private static List<String> boldText(String xml) {
		List<String> out = new ArrayList<String>();
		Matcher m = Pattern.compile("<w:b/></w:rPr><w:t[^>]*>([^<]*)</w:t>").matcher(xml);
		while (m.find()) out.add(m.group(1));
		return out;
	}

	/** The redline of two paragraphs between anchors: its paragraph's marking; accept and reject give the two back, bold included */
	private static String formatted(String newer, String older, int changes) throws Exception {
		Body nb = body(anchor(1), newer, anchor(2)), ob = body(anchor(1), older, anchor(2));
		String redline = roundTrips(nb, ob);
		assertEquals(redline, changes, count(redline, "<w:rPrChange "));
		for (boolean accept : new boolean[] { true, false }) {
			String xml = redline.substring(redline.indexOf("<w:body")).replaceFirst("<w:body[^>]*>", "<w:body>");
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + ">" + xml + "</w:document>"));
			if (accept) TrackedChanges.acceptAll(pkg);
			else TrackedChanges.rejectAll(pkg);
			String after = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement().getBody(), true, false);
			assertEquals((accept ? "accepted: " : "rejected: ") + after, boldText(accept ? newer : older), boldText(after));
		}
		return marked(redline).get(1);
	}

	/**
	 * A word made bold, the text unchanged: one change of formatting on that word, and no text inserted or deleted,
	 * whichever side has the bold word, and however the text is cut into runs on either side: one run; a run for
	 * each editing session; the pieces around the word (as Word leaves a document whose formatting change was
	 * rejected).  The diff can only match text run for run, so the runs are first split where the other side has
	 * a boundary ({@link RunBoundaries}).
	 */
	@Test
	public void aWordBolded() throws Exception {
		String text = "The quick brown fox jumps.";
		String[] plain = {
				p(r(null, text)),
				p(r(null, "The qui") + r(null, "ck brown fox ") + r(null, "jumps.")),
				p(r(null, "The quick ") + r(null, "brown") + r(null, " fox jumps.")) };
		String[] bold = {
				p(r(null, "The quick ") + r("<w:b/>", "brown") + r(null, " fox jumps.")),
				p(r(null, "The ") + r(null, "quick ") + r("<w:b/>", "brown") + r(null, " fox ") + r(null, "jumps.")) };
		for (String o : plain) {
			for (String n : bold) {
				assertEquals(text, formatted(n, o, 1));
				assertEquals(text, formatted(o, n, 1));
			}
		}
		// two words bold, in two places
		String two = p(r("<w:b/>", "The") + r(null, " quick brown ") + r("<w:b/>", "fox") + r(null, " jumps."));
		assertEquals(text, formatted(two, plain[0], 2));
		assertEquals(text, formatted(plain[1], two, 2));
	}

	/** Formatting changed and words changed in one sentence: the words alone are marked, beside the bold word or away from it */
	@Test
	public void aWordBoldedAndWordsChanged() throws Exception {
		String older = p(r(null, "The quick brown fox jumps over it."));
		String bold = p(r(null, "The quick ") + r("<w:b/>", "brown") + r(null, " fox leaps over it."));
		assertEquals("The quick brown fox [-jumps-][+leaps+] over it.", formatted(bold, older, 1));
		assertEquals("The quick brown fox [-leaps-][+jumps+] over it.", formatted(older, bold, 1));
		// the bold word itself new: inserted, with its space (in its own run, so its own insertion)
		String inserted = p(r(null, "The quick brown ") + r("<w:b/>", "red") + r(null, " fox jumps over it."));
		assertEquals("The quick brown [+red+][+ +]fox jumps over it.", marked(roundTrips(body(anchor(1), inserted, anchor(2)), body(anchor(1), older, anchor(2)))).get(1));
		// the bold word replacing another
		String replaced = p(r(null, "The quick ") + r("<w:b/>", "red") + r(null, " fox jumps over it."));
		assertEquals("The quick [-brown-][+red+] fox jumps over it.", marked(roundTrips(body(anchor(1), replaced, anchor(2)), body(anchor(1), older, anchor(2)))).get(1));
		// PROVISIONAL: a boundary inside a word is not split at, and the word is deleted and inserted
		String inside = p(r(null, "The quick brown ") + r("<w:b/>", "f") + r(null, "ox jumps over it."));
		String got = marked(roundTrips(body(anchor(1), inside, anchor(2)), body(anchor(1), older, anchor(2)))).get(1);
		assertTrue(got, got.startsWith("The quick brown [-fox") || got.startsWith("The quick brown [+f+]"));
	}

	/**
	 * Runs replaced whole (their formatting and their words both differ) are written the deleted first too, whichever
	 * way round the two documents are compared: the algorithm's own order differed with the direction.
	 */
	@Test
	public void runsReplacedWholeInOrder() throws Exception {
		String u = "<w:u w:val=\"single\"/>";
		String one = p(r(null, "Over the ") + r(u, "lazy old") + r(null, " dog."));
		String other = p(r(null, "Over the ") + r("<w:b/>", "nimble") + r(null, " dog."));
		for (String[] pair : new String[][] { { one, other }, { other, one } }) {
			String got = marked(roundTrips(body(anchor(1), pair[0], anchor(2)), body(anchor(1), pair[1], anchor(2)))).get(1);
			assertTrue(got, got.contains("[-") && got.contains("[+"));
			assertFalse("an insertion before the deletion it replaces: " + got, got.contains("+][-"));
		}
	}

	/**
	 * Two runs deleted from the middle of a paragraph of four, the runs either side of them unchanged: those two are
	 * deleted and nothing else is marked; the other way round, they are inserted.  The diff can't tell one run from
	 * another by its tags, and where nothing else decided it took the newer's second run for the older's third (their
	 * tags and properties as alike as the right run's), replaced its text, and then deleted the older's fourth run,
	 * the same text again: the paragraph's unchanged tail was deleted and written again.  A run of text is now matched
	 * only with the run its text is aligned with ({@link RunBoundaries#runs}).
	 */
	@Test
	public void runsDeletedFromTheMiddleLeaveTheTail() throws Exception {
		String color = "<w:color w:val=\"000000\"/>", font = "<w:rFonts w:cs=\"Times New Roman\"/>";
		String head = "3.1 Marbun delko vantis the orrin pelda sumet ";
		String name = "\"Torvan Lisk\"";
		String middle = " means, in each case, the pelda of orrin kesh vantor miral dosk the fenn ubrik sollan and the taven quill of marbun the yeld";
		String tail = ". The Torvan Lisk ordens the marbun of delko kesh in the Marbun.";
		String four = p(r(color, head) + r(font + "<w:b/>" + color, name) + r(font + color, middle) + r(color, tail));
		String two = p(r(color, head) + r(color, tail));
		assertEquals(head + "[-" + name + "-][-" + middle + "-]" + tail, marked(roundTrips(body(anchor(1), two, anchor(2)), body(anchor(1), four, anchor(2)))).get(1));
		assertEquals(head + "[+" + name + "+][+" + middle + "+]" + tail, marked(roundTrips(body(anchor(1), four, anchor(2)), body(anchor(1), two, anchor(2)))).get(1));
		// and with a word changed late in the tail: that word alone, beside the two runs
		String edited = p(r(color, head) + r(color, tail.replace("kesh", "dosk")));
		assertEquals(head + "[-" + name + "-][-" + middle + "-]" + tail.replace("kesh", "[-kesh-][+dosk+]"),
				marked(roundTrips(body(anchor(1), edited, anchor(2)), body(anchor(1), four, anchor(2)))).get(1));
		// with the word changed near the tail's start, the few words kept between the two changes are too little of
		// what is changed around them to stay (CR-096 5c, R16): one change, to the changed word
		edited = p(r(color, head) + r(color, tail.replace("ordens", "governs")));
		assertEquals(head + "[-" + name + "-][-" + middle + "-][-. The Torvan Lisk ordens-][+. The Torvan Lisk governs+]" + tail.substring(tail.indexOf(" the marbun")),
				marked(roundTrips(body(anchor(1), edited, anchor(2)), body(anchor(1), four, anchor(2)))).get(1));
	}

	private static org.w3c.dom.Element merged(String paragraph) throws Exception {
		org.w3c.dom.Element el = XmlUtils.marshaltoW3CDomDocument(body(paragraph)).getDocumentElement();
		Differencer.withoutBookkeeping(el);
		Differencer.mergeRuns(el);
		return el;
	}

	private static int runs(org.w3c.dom.Element el) {
		return el.getElementsByTagNameNS("http://schemas.openxmlformats.org/wordprocessingml/2006/main", "r").getLength();
	}

	/** Which runs are merged: adjacent runs of text alone, equal in their properties and attributes; no others */
	@Test
	public void runsMerged() throws Exception {
		org.w3c.dom.Element three = merged(p(r("<w:b/>", "one ") + r("<w:b/>", "two ") + r("<w:b/>", "three")));
		assertEquals(1, runs(three));
		assertEquals("one two three", three.getTextContent());
		assertEquals("differing in w:rsidR alone", 1, runs(merged(p("<w:r w:rsidR=\"00AA0001\"><w:t>one </w:t></w:r><w:r w:rsidR=\"00BB0002\"><w:t>two</w:t></w:r>"))));
		assertEquals("properties differ", 2, runs(merged(p(r("<w:b/>", "one ") + r("<w:i/>", "two")))));
		assertEquals("properties on one only", 2, runs(merged(p(r("<w:b/>", "one ") + r(null, "two")))));
		assertEquals("a bookmark between", 2, runs(merged(p(r(null, "one ") + "<w:bookmarkStart w:id=\"1\" w:name=\"b\"/>" + r(null, "two")))));
		// a field: its characters' and code's runs stay, and so do the text runs beside them, though all are formatted alike
		String field = r(null, "See ") + "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> REF a \\h </w:instrText></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + r(null, "clause ") + r(null, "4") + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>" + r(null, " below.");
		assertEquals("the field's result alone is merged", 7, runs(merged(p(field))));
		assertEquals("a tab's run", 3, runs(merged(p(r(null, "one") + "<w:r><w:tab/></w:r>" + r(null, "two")))));
		assertEquals("text and a break in one run", 2, runs(merged(p(r(null, "one") + "<w:r><w:t>two</w:t><w:br/></w:r>"))));
	}

	/** A field in a paragraph whose words change: it is there after accepting, and after rejecting, with its runs */
	@Test
	public void fieldRoundTrips() throws Exception {
		String field = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> REF a \\h </w:instrText></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + r(null, "clause ") + r(null, "4") + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
		Body older = body(anchor(1), p(r(null, "As set out in ") + field + r(null, " below, the fee is 1,250.")), anchor(2));
		Body newer = body(anchor(1), p(r(null, "As set ") + r(null, "out in ") + field + r(null, " below, the fee is 1,750.")), anchor(2));
		String redline = roundTrips(newer, older);
		assertEquals("As set out in clause 4 below, the fee is 1,[-250-][+750+].", marked(redline).get(1));
		for (boolean accept : new boolean[] { true, false }) {
			String xml = redline.substring(redline.indexOf("<w:body")).replaceFirst("<w:body[^>]*>", "<w:body>");
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + ">" + xml + "</w:document>"));
			if (accept) TrackedChanges.acceptAll(pkg);
			else TrackedChanges.rejectAll(pkg);
			String after = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement().getBody(), true, false);
			assertEquals(after, 3, after.split("<w:fldChar ", -1).length - 1);
			assertTrue(after, after.contains(" REF a \\h "));
			assertTrue(after, after.indexOf("fldCharType=\"begin\"") < after.indexOf("<w:instrText") && after.indexOf("<w:instrText") < after.indexOf("fldCharType=\"separate\"")
					&& after.indexOf("fldCharType=\"separate\"") < after.indexOf("fldCharType=\"end\""));
		}
	}

	/** The tokens themselves: where a change can start and end */
	@Test
	public void tokens() {
		String[][] cases = {
				{ "($1,250), payable", "(|$|1|,|250|)|,| |payable" },
				{ "3.5% a", "3|.|5|%| |a" },
				{ "well-known", "well|-|known" },
				{ "don't 3rd", "don't| |3rd" },
				{ "legal@example.com", "legal|@|example|.|com" },
				{ "4.2(b)(iii)", "4|.|2|(|b|)|(|iii|)" },
				{ "and/or", "and|/|or" },
				{ "Two  spaces", "Two| | |spaces" },
				{ "10:30", "10|:|30" },
				{ "https://example.com/terms/a", "https|:|/|/|example|.|com|/|terms|/|a" },
				{ "Smith & Jones", "Smith| |&| |Jones" },
				{ "goods\u2014all", "goods|\u2014|all" },
				{ "on\u2026 until", "on|\u2026| |until" },
				{ "\"approved\" \u201capproved\u201d", "\"|approved|\"| |\u201c|approved|\u201d" },
				{ "\u672c\u5951\u7d04\u306f\u65e5\u672c\u6cd5\u306b\u6e96\u62e0\u3059\u308b\u3002", "\u672c\u5951\u7d04|\u306f|\u65e5\u672c\u6cd5|\u306b|\u6e96\u62e0|\u3059\u308b|\u3002" },
				{ "\ud55c\uad6d \ubc95\ub960\uc774", "\ud55c\uad6d| |\ubc95\ub960\uc774" },
				{ "co\u00adoperate", "co|\u00ad|operate" } }; // the soft hyphen character is a token of its own (round 11)
		for (String[] c : cases) assertEquals(c[0], c[1], String.join("|", WordTokens.split(c[0])));
	}

	/**
	 * PROVISIONAL, every one: Word hasn't been seen to decide these (CR-096 phase 5; candidates for a round of pairs
	 * through Word).  They say what docx4j does now.
	 */
	@Test
	public void provisional() throws Exception {
		String[][] cases = {
				{ "don\u2019t", "don\u2019t" }, // the right single quotation mark as an apostrophe
				{ "'tis the dogs'", "'|tis| |the| |dogs|'" }, // an apostrophe at a word's edge
				{ "a\u00a0b", "a|\u00a0|b" }, // a no-break space: white space
				{ "a\tb", "a|\t|b" },
				{ "10\u201320", "10|\u2013|20" }, // an unspaced en dash
				{ "snake_case", "snake|_|case" },
				{ "e\u0301t\u00e9", "e\u0301t\u00e9" }, // a combining mark stays with its letter
				{ "\u0939\u093f\u0928\u094d\u0926\u0940 \u092d\u093e\u0937\u093e", "\u0939\u093f\u0928\u094d\u0926\u0940| |\u092d\u093e\u0937\u093e" }, // Devanagari
				{ "\u0627\u0644\u0639\u0642\u062f \u0627\u0644\u062c\u062f\u064a\u062f", "\u0627\u0644\u0639\u0642\u062f| |\u0627\u0644\u062c\u062f\u064a\u062f" }, // Arabic
				{ "ok \ud83d\ude00", "ok| |\ud83d\ude00" }, // an emoji: a token alone
				// (measured, round 12) the full-width prolonged sound mark ends a katakana token: "coffee" is two; then a
				// particle, a Han verb stem, its ending.  The half-width mark doesn't end one.
				{ "\u30b3\u30fc\u30d2\u30fc\u3092\u98f2\u3080", "\u30b3\u30fc|\u30d2\u30fc|\u3092|\u98f2|\u3080" },
				{ "\uff7a\uff70\uff8b\uff70", "\uff7a\uff70\uff8b\uff70" } }; // and half-width
		for (String[] c : cases) assertEquals(c[0], c[1], String.join("|", WordTokens.split(c[0])));
		// a tie the alignment breaks: an item added to a list (repeated words are measured: ties)
		assertMarked("Items a, b, [+x, +]c apply.", false);
	}

	/**
	 * Han and kana in the pairing measure (CR-096 5c, R17; PROVISIONAL in its threshold).  A run is one token, as in
	 * the diff, so two sentences of other characters share only their full stop: they are a pair where that one
	 * character is 2/37 or more of the longer paragraph (16 characters and a stop: 1/17), and written whole below
	 * it (20 and a stop: 1/21).  With no full stop and one character changed they share nothing: whole.
	 */
	@Test
	public void hanAndKanaPairing() throws Exception {
		String a = "\u4e25\u4e30\u4e3b\u4e46\u4e51\u4e5c\u4e67\u4e72\u4e7d\u4e88\u4e93\u4e9e\u4ea9\u4eb4\u4ebf\u4eca\u3002", b = "\u4e4a\u4e55\u4e60\u4e6b\u4e76\u4e81\u4e8c\u4e97\u4ea2\u4ead\u4eb8\u4ec3\u4ece\u4ed9\u4ee4\u4eef\u3002";
		List<String> paired = marked(roundTrips(body(anchor(1), p(r(null, b)), anchor(2)), body(anchor(1), p(r(null, a)), anchor(2))));
		assertEquals(paired.toString(), Arrays.asList("[-" + a.substring(0, 16) + "-][+" + b.substring(0, 16) + "+]\u3002"), paired.subList(1, paired.size() - 1));
		String c = "\u4e6f\u4e7a\u4e85\u4e90\u4e9b\u4ea6\u4eb1\u4ebc\u4ec7\u4ed2\u4edd\u4ee8\u4ef3\u4efe\u4f09\u4f14\u4f1f\u4f2a\u4f35\u4f40\u3002", d = "\u4e94\u4e9f\u4eaa\u4eb5\u4ec0\u4ecb\u4ed6\u4ee1\u4eec\u4ef7\u4f02\u4f0d\u4f18\u4f23\u4f2e\u4f39\u4f44\u4f4f\u4f5a\u4f65\u3002";
		List<String> whole = marked(roundTrips(body(anchor(1), p(r(null, d)), anchor(2)), body(anchor(1), p(r(null, c)), anchor(2))));
		assertEquals(whole.toString(), Arrays.asList("[-" + c + "-]", "[+" + d + "+]"), whole.subList(1, 3));
		String e = "\u4eb9\u4ec4\u4ecf\u4eda\u4ee5\u4ef0\u4efb\u4f06\u4f11\u4f1c\u4f27\u4f32\u4f3d\u4f48\u4f53\u4f5e", f = "\u4eb9\u4ec4\u4ecf\u4eda\u4ee5\u4ef0\u4efb\u5b57\u4f11\u4f1c\u4f27\u4f32\u4f3d\u4f48\u4f53\u4f5e";
		whole = marked(roundTrips(body(anchor(1), p(r(null, f)), anchor(2)), body(anchor(1), p(r(null, e)), anchor(2))));
		assertEquals(whole.toString(), Arrays.asList("[-" + e + "-]", "[+" + f + "+]"), whole.subList(1, 3));
	}

	/**
	 * Katakana (CR-096 5c, R18): the full-width prolonged sound mark ends a token, so a word of two long syllables
	 * keeps its first where the second changes; a word without one is replaced whole.
	 */
	@Test
	public void katakana() throws Exception {
		assertMarked("\u3053\u308c\u306f\u30b3\u30fc[-\u30d2\u30fc-][+\u30e9+]\u3067\u3059\u3002", false);
		assertMarked("\u3053\u308c\u306f[-\u30c6\u30b9\u30c8-][+\u30c6\u30ad\u30b9\u30c8+]\u3067\u3059\u3002", false);
	}

	/**
	 * Thai (CR-096 5c, R19; PROVISIONAL): a run is broken into words by Java's dictionary breaker, so one word of a
	 * sentence is replaced and the rest kept.  (Word's own breaks differ in places.)
	 */
	@Test
	public void thai() throws Exception {
		String sentence = "\u0e2a\u0e31\u0e0d\u0e0d\u0e32\u0e09\u0e1a\u0e31\u0e1a\u0e19\u0e35\u0e49\u0e2d\u0e22\u0e39\u0e48\u0e20\u0e32\u0e22\u0e43\u0e15\u0e49\u0e01\u0e0e\u0e2b\u0e21\u0e32\u0e22\u0e44\u0e17\u0e22";
		List<String> tokens = WordTokens.split(sentence);
		assertTrue("the Thai sentence is broken into words: " + tokens, tokens.size() > 3);
		assertEquals(tokens.toString(), "\u0e44\u0e17\u0e22", tokens.get(tokens.size() - 1));
		String redline = roundTrips(body(anchor(1), p(r(null, sentence.substring(0, sentence.length() - 3) + "\u0e25\u0e32\u0e27")), anchor(2)),
				body(anchor(1), p(r(null, sentence)), anchor(2)));
		assertEquals(sentence.substring(0, sentence.length() - 3) + "[-\u0e44\u0e17\u0e22-][+\u0e25\u0e32\u0e27+]", marked(redline).get(1));
	}

	/**
	 * Kept words between two changes (CR-096 5c, R16): the paragraph's changed middle keeps its kept words only if
	 * the two middles have more than 2/15 in common (the rule, RunBoundaries.CHANGED_MIDDLE).  The measured shape,
	 * one kept word after a long unchanged start (round 2's M5; rounds 11 and 12): it goes where the changes around
	 * it are long, and stays where they are short.  A paragraph of replacements throughout keeps its single kept
	 * words, as Word keeps them: weighed stretch by stretch (the first reading, kept as a switch) they would go.
	 */
	@Test
	public void keptWordsBetweenTwoChanges() throws Exception {
		String start = "The Supplier warrants that the goods are new and of ";
		String absorbed = start + "[-merchantable quality and that they conform to the specification in every respect-][+satisfactory quality+].";
		String kept = start + "[-merchantable-][+satisfactory+] quality[- and that they conform-].";
		String olderLong = start + "merchantable quality and that they conform to the specification in every respect.", newer = start + "satisfactory quality.";
		String olderShort = start + "merchantable quality and that they conform.";
		String throughout = "[-alpha bravo-][+amber birch+] charlie [-delta echo foxtrot golf hotel-][+dune ember fjord grove heath+] india "
				+ "[-juliet kilo lima mike november oscar papa-][+jade kelp loam marsh nectar opal pine+] quebec [-romeo-][+reed+] sierra [-tango-][+thyme+].";
		int was = RunBoundaries.keptStretches;
		try {
			for (int rule : new int[] { RunBoundaries.EACH_STRETCH, RunBoundaries.CHANGED_MIDDLE }) {
				RunBoundaries.keptStretches = rule;
				assertEquals(absorbed, marked(roundTrips(body(anchor(1), p(r(null, newer)), anchor(2)), body(anchor(1), p(r(null, olderLong)), anchor(2)))).get(1));
				assertEquals(kept, marked(roundTrips(body(anchor(1), p(r(null, newer)), anchor(2)), body(anchor(1), p(r(null, olderShort)), anchor(2)))).get(1));
			}
			RunBoundaries.keptStretches = RunBoundaries.CHANGED_MIDDLE;
			assertMarked(throughout, false);
			RunBoundaries.keptStretches = RunBoundaries.EACH_STRETCH;
			String each = marked(roundTrips(body(anchor(1), p(r(null, newer(throughout))), anchor(2)), body(anchor(1), p(r(null, older(throughout))), anchor(2)))).get(1);
			assertFalse(each, each.contains("] india ["));
		} finally {
			RunBoundaries.keptStretches = was;
		}
	}

	/** The size a diff is limited by counts what the alignment sees: a word with what follows it is one */
	@Test
	public void sizeCountsAtoms() throws Exception {
		org.w3c.dom.Element el = XmlUtils.marshaltoW3CDomDocument(body(p(r(null, "one two, three.")))).getDocumentElement();
		DOMLoader loader = new DOMLoader();
		loader.setConfig(Docx4jDriver.legacyConfig());
		Sequence sequence = Docx4jDriver.load(loader, el);
		// one, space, two, comma, space, three, full stop: seven tokens, three atoms
		assertEquals(sequence.size() - 4, Docx4jDriver.size(sequence));
	}
}
