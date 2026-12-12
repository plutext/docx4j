/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo.comments;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.convert.out.fo.comments.CommentBalloons.Balloon;
import org.docx4j.convert.out.fo.comments.CommentBalloons.Comment;
import org.docx4j.convert.out.fo.comments.CommentBalloons.Extended;
import org.docx4j.convert.out.fo.comments.MarkupGeometry.Target;
import org.junit.Test;

/**
 * Labels, threads and colours against what Word drew on bridge round gold-n3's probes (docx4j CR-100 &#xa7;3.5) and
 * Word for Mac 16.115.3's run on the same files (&#xa7;3.6).
 */
public class CommentBalloonsTest {

	private final Map<Integer, Comment> comments = new HashMap<>();
	private final Map<String, Extended> extended = new HashMap<>();

	/** A comment of {@code paras} paragraphs, paraIds 1A&lt;id&gt;&lt;n&gt; as the probes write them. */
	private Comment comment(int id, String author, String initials, int paras) {
		List<String> ids = new ArrayList<>();
		for (int p = 1; p <= paras; p++) ids.add(String.format("1A%02X%04X", id, p));
		Comment c = new Comment(id, author, initials, ids);
		comments.put(id, c);
		return c;
	}

	/** Its commentsExtended entry, keyed by the given paragraph, with the parent's given paragraph. */
	private void extended(String key, String parentKey, boolean done) {
		extended.put(key, new Extended(parentKey, done));
	}

	private List<String> labels(Target t, Integer... refs) {
		List<String> out = new ArrayList<>();
		for (Balloon b : CommentBalloons.of(t, Arrays.asList(refs), comments, extended)) out.add(b.label);
		return out;
	}

	@Test
	public void authorsTakeThePaletteInOrder() {
		String[][] people = { { "Alice Probe", "AP" }, { "Bob Probe", "BP" }, { "Carol Probe", "CP" }, { "Dave Probe", "DP" } };
		for (int i = 1; i <= 4; i++) {
			Comment c = comment(i, people[i - 1][0], people[i - 1][1], 1);
			extended(c.lastParaId(), null, false);
		}
		List<Balloon> bs = CommentBalloons.of(Target.WINDOWS, Arrays.asList(1, 2, 3, 4), comments, extended);
		assertEquals(Arrays.asList("Commented [AP1]: ", "Commented [BP2]: ", "Commented [CP3]: ", "Commented [DP4]: "),
				labels(Target.WINDOWS, 1, 2, 3, 4));
		int[] inks = { 0xD13438, 0x0078D4, 0x5C2E91, 0x498205 };
		for (int i = 0; i < 4; i++) assertEquals(inks[i], bs.get(i).ink);
		assertEquals(0xF8DCDD, bs.get(0).fill); // (248,220,221), gold-n3
		assertEquals(0xECFDD7, bs.get(3).fill); // (236,253,215)
	}

	@Test
	public void aReplyIsLabelledPerTarget() {
		Comment parent = comment(1, "Alice Probe", "AP", 1);
		Comment reply = comment(2, "Bob Probe", "BP", 1);
		extended(parent.lastParaId(), null, false);
		extended(reply.lastParaId(), parent.lastParaId(), false);
		assertEquals(Arrays.asList("Commented [AP1]: ", "Commented [BP2R1]: "), labels(Target.WINDOWS, 1, 2));
		assertEquals(Arrays.asList("Commented [AP1]: ", "Commented [BP1R2]: "), labels(Target.MAC, 1, 2));
		assertEquals(1, CommentBalloons.of(Target.WINDOWS, Arrays.asList(1, 2), comments, extended).get(1).parentId);
	}

	@Test
	public void threadsAreKeyedByTheLastParagraph() {
		Comment parent = comment(1, "Alice Probe", "AP", 2);
		Comment reply = comment(2, "Bob Probe", "BP", 1);
		// thread-key-last: as Word writes it
		extended(parent.lastParaId(), null, false);
		extended(reply.lastParaId(), parent.lastParaId(), false);
		assertEquals(Arrays.asList("Commented [AP1]: ", "Commented [BP2R1]: "), labels(Target.WINDOWS, 1, 2));
		// thread-key-first: the parent and the link keyed by its first paragraph match nothing; the reply stands alone
		extended.clear();
		extended(parent.paraIds.get(0), null, false);
		extended(reply.lastParaId(), parent.paraIds.get(0), false);
		assertEquals(Arrays.asList("Commented [AP1]: ", "Commented [BP2]: "), labels(Target.WINDOWS, 1, 2));
	}

	@Test
	public void resolvedCommentsAreFaded() {
		Comment open = comment(1, "Alice Probe", "AP", 1);
		Comment done = comment(2, "Alice Probe", "AP", 1);
		Comment parent = comment(3, "Alice Probe", "AP", 1);
		Comment reply = comment(4, "Bob Probe", "BP", 1);
		extended(open.lastParaId(), null, false);
		extended(done.lastParaId(), null, true);
		extended(parent.lastParaId(), null, true);
		extended(reply.lastParaId(), parent.lastParaId(), true);
		assertEquals(Arrays.asList("Commented [AP1]: ", "Commented [AP2]: ", "Commented [AP3]: ", "Commented [BP4R3]: "),
				labels(Target.WINDOWS, 1, 2, 3, 4));
		assertEquals(Arrays.asList("Commented [AP1]: ", "Commented [AP2]: ", "Commented [AP3]: ", "Commented [BP3R2]: "),
				labels(Target.MAC, 1, 2, 3, 4));
		List<Balloon> bs = CommentBalloons.of(Target.WINDOWS, Arrays.asList(1, 2, 3, 4), comments, extended);
		assertFalse(bs.get(0).resolved);
		assertEquals(0xD13438, bs.get(0).stroke);
		assertEquals(0x000000, bs.get(0).text);
		assertTrue(bs.get(1).resolved);
		assertEquals(0xF3CBCC, bs.get(1).stroke); // (243,203,204)
		assertEquals(0xFDF7F7, bs.get(1).fill); // (253,247,247)
		assertEquals(0xBFBFBF, bs.get(1).text); // grey 0.749
		assertEquals(0xB5DFFF, bs.get(3).stroke); // (181,223,255)
		assertEquals(0xF4FBFF, bs.get(3).fill); // (244,251,255)
	}

	/** Every ink Word drew in gold-n3's 118 with the tint it drew for it: the ink at lightness 220 in Windows' HLS. */
	@Test
	public void aTintIsItsInkAtLightness220() {
		int[][] seen = { { 0xD13438, 0xF8DCDD }, { 0x0078D4, 0xD5EDFF }, { 0x5C2E91, 0xEADFF4 }, { 0x498205, 0xECFDD7 },
			{ 0xCC3595, 0xF7DDED }, { 0x4E6AED, 0xD9DFFB }, { 0x6D5700, 0xFFF7D5 }, { 0xCF0F1F, 0xFCD8DB },
			{ 0x394146, 0xE8EBEC }, { 0x0B6A0B, 0xD9FBD9 }, { 0x750B1C, 0xFCD8DD }, { 0x605E5C, 0xEAEAEA },
			{ 0x005B70, 0xD5F7FF }, { 0xB146C2, 0xF2DFF4 }, { 0x69797E, 0xE8EBEC }, { 0x881798, 0xF5DAFA },
			{ 0x5D5A58, 0xEBEAE9 } };
		for (int[] s : seen) assertEquals(String.format("%06X", s[0]), s[1], CommentBalloons.tint(s[0]));
	}

	/** Every faded colour Word drew in gold-n3's 118 and probes and gold-n10, from its colour: strokes (inks), fills
	 *  (tints), black text and runs' own colours. */
	@Test
	public void theFadedFormIsThreeQuartersOfTheWayToWhite() {
		int[][] seen = { { 0xD13438, 0xF3CBCC }, { 0xF8DCDD, 0xFDF7F7 }, { 0x0078D4, 0xB5DFFF }, { 0xD5EDFF, 0xF4FBFF },
			{ 0x498205, 0xD5FCA5 }, { 0xECFDD7, 0xFBFFF4 }, { 0x394146, 0xCAD0D5 }, { 0xE8EBEC, 0xFAFAFA },
			{ 0x0B6A0B, 0xA5F5A5 }, { 0xD9FBD9, 0xF5FEF5 }, { 0x5D5A58, 0xD7D6D5 }, { 0xEBEAE9, 0xFAFAFA },
			{ 0x005B70, 0x9BEBFF }, { 0xD5F7FF, 0xF4FDFF }, { 0xCA5010, 0xFAD0BA }, { 0xFDE7DA, 0xFEF9F5 },
			{ 0x7160E8, 0xDBD7F9 }, { 0x0563C1, 0xB3D8FD }, { 0x000000, 0xBFBFBF },
			// gold-n10's resolved-mix: runs in FF0000, the theme's hyperlink 467886, 00B050
			{ 0xFF0000, 0xFFBFBF }, { 0x467886, 0xCDDFE4 }, { 0x00B050, 0xAAFFD0 } };
		for (int[] s : seen) assertEquals(String.format("%06X", s[0]), s[1], CommentBalloons.fade(s[0]));
	}

	/** gold-n10's names and names-people: a comment with no author takes 605E5C and leaves the slots alone; with a
	 *  people part, "Erin Probe [2]" and "erin probe" are Erin Probe and "Finn Probe [3]" is Finn Probe; without one,
	 *  each takes a slot of its own. */
	@Test
	public void theEmptyAuthorIsGreyAndNamesAreMatchedAsThePeoplePartHasThem() {
		String[] authors = { "", "Erin Probe", "Erin Probe [2]", "Finn Probe [3]", "Finn Probe", "erin probe", "Gail Probe" };
		List<Integer> refs = new ArrayList<>();
		for (int i = 1; i <= authors.length; i++) {
			comment(i, authors[i - 1], "", 1);
			refs.add(i);
		}
		int[] without = { 0x605E5C, 0xD13438, 0x0078D4, 0x5C2E91, 0x498205, 0xCC3595, 0x7160E8 };
		// "erin probe" shows Erin Probe's ink but takes the 3rd slot: Gail Probe takes the 4th (fitted)
		int[] with = { 0x605E5C, 0xD13438, 0xD13438, 0x0078D4, 0x0078D4, 0xD13438, 0x498205 };
		List<Balloon> bs = CommentBalloons.of(Target.WINDOWS, refs, comments, extended, new ArrayList<String>(), false);
		for (int i = 0; i < authors.length; i++) assertEquals(authors[i], without[i], bs.get(i).ink);
		bs = CommentBalloons.of(Target.WINDOWS, refs, comments, extended, new ArrayList<String>(), true);
		for (int i = 0; i < authors.length; i++) assertEquals(authors[i], with[i], bs.get(i).ink);
		assertEquals(0xEAEAEA, bs.get(0).fill);
	}

	/** gold-n10's palette: a fresh Word's 20 inks, then the first again. */
	@Test
	public void windowsPaletteIsTwentyInksThenRepeats() {
		List<Integer> refs = new ArrayList<>();
		for (int i = 1; i <= 22; i++) {
			comment(i, String.format("Ink Author %02d", i), "I", 1);
			refs.add(i);
		}
		int[] seen = { 0xD13438, 0x0078D4, 0x5C2E91, 0x498205, 0xCC3595, 0x7160E8, 0x038387, 0x6D5700, 0xCF0F1F, 0x4E6AED,
			0xB146C2, 0x394146, 0x0B6A0B, 0xCA5010, 0x750B1C, 0x5D5A58, 0x881798, 0x69797E, 0x005B70, 0x8E562E, 0xD13438,
			0x0078D4 };
		List<Balloon> bs = CommentBalloons.of(Target.WINDOWS, refs, comments, extended);
		for (int i = 0; i < seen.length; i++) assertEquals("author " + (i + 1), seen[i], bs.get(i).ink);
		// the four inks gold-n10 added, tinted as Word drew them
		assertEquals(0xDEDAFA, CommentBalloons.tint(0x7160E8));
		assertEquals(0xD6FDFE, CommentBalloons.tint(0x038387));
		assertEquals(0xFCE4D8, CommentBalloons.tint(0xCA5010));
		assertEquals(0xF4E9DF, CommentBalloons.tint(0x8E562E));
	}

	/** gold-n10's revisions and part-order: the revision authors take the first slots, in body order, then the
	 *  comment authors in the comments part's order; the labels follow the body's references. */
	@Test
	public void revisionAuthorsFirstThenTheCommentsPartsOrder() {
		Map<Integer, Comment> partOrder = new java.util.LinkedHashMap<>();
		partOrder.put(3, comment(3, "Carol Probe", "CP", 1));
		partOrder.put(2, comment(2, "Bob Probe", "BP", 1));
		partOrder.put(1, comment(1, "Alice Probe", "AP", 1));
		List<Balloon> bs = CommentBalloons.of(Target.WINDOWS, Arrays.asList(1, 2, 3), partOrder, extended);
		assertEquals("Commented [AP1]: ", bs.get(0).label);
		assertEquals(0x5C2E91, bs.get(0).ink); // Alice, last in comments.xml
		assertEquals(0x0078D4, bs.get(1).ink);
		assertEquals(0xD13438, bs.get(2).ink); // Carol, first
		bs = CommentBalloons.of(Target.WINDOWS, Arrays.asList(1, 2, 3), partOrder, extended,
				Arrays.asList("Rev One", "Rev Two", "Rev Three", "Rev Four"), false);
		assertEquals(0x038387, bs.get(0).ink); // Alice: the 7th slot, after 4 revision authors, Carol and Bob
		assertEquals(0x7160E8, bs.get(1).ink);
		assertEquals(0xCC3595, bs.get(2).ink);
	}

	/** gold-n10's resolved-mix: a thread's first comment decides; a resolved parent fades its open reply, and a
	 *  resolved reply under an open parent is drawn as open. */
	@Test
	public void theThreadsFirstCommentDecidesWhetherItIsResolved() {
		Comment p1 = comment(1, "Alice Probe", "AP", 1), r1 = comment(2, "Bob Probe", "BP", 1);
		Comment p2 = comment(3, "Alice Probe", "AP", 1), r2 = comment(4, "Bob Probe", "BP", 1);
		extended(p1.lastParaId(), null, true);
		extended(r1.lastParaId(), p1.lastParaId(), false);
		extended(p2.lastParaId(), null, false);
		extended(r2.lastParaId(), p2.lastParaId(), true);
		List<Balloon> bs = CommentBalloons.of(Target.WINDOWS, Arrays.asList(1, 2, 3, 4), comments, extended);
		assertTrue(bs.get(0).resolved);
		assertTrue(bs.get(1).resolved);
		assertEquals(0xB5DFFF, bs.get(1).stroke);
		assertFalse(bs.get(2).resolved);
		assertFalse(bs.get(3).resolved);
		assertEquals(0x0078D4, bs.get(3).stroke);
	}

	@Test
	public void everyReferencedCommentOnceAndOnlyThose() {
		comment(1, "Alice Probe", "AP", 1);
		comment(2, "Alice Probe", "AP", 1);
		comment(3, "Alice Probe", "AP", 1); // in the comments part, never referenced
		List<Balloon> bs = CommentBalloons.of(Target.WINDOWS, Arrays.asList(2, 1, 2, 99), comments, extended);
		assertEquals(2, bs.size());
		assertEquals(2, bs.get(0).commentId);
		assertEquals("Commented [AP1]: ", bs.get(0).label);
		assertEquals(1, bs.get(1).commentId);
		assertTrue(CommentBalloons.of(Target.WINDOWS, new ArrayList<Integer>(), comments, extended).isEmpty());
	}

	@Test
	public void aReplyMetBeforeItsParent() {
		Comment parent = comment(1, "Alice Probe", "AP", 1);
		Comment reply = comment(2, "Bob Probe", "BP", 1);
		extended(parent.lastParaId(), null, false);
		extended(reply.lastParaId(), parent.lastParaId(), false);
		assertEquals(Arrays.asList("Commented [BP1R2]: ", "Commented [AP2]: "), labels(Target.WINDOWS, 2, 1));
	}
}
