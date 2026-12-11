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
