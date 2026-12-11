/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo.comments;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.convert.out.fo.comments.MarkupGeometry.Target;

/**
 * Which comments get a balloon when Word prints with markup, how they are labelled and threaded, and their colours
 * (docx4j CR-100 &#xa7;3.2, &#xa7;3.5, &#xa7;3.6).
 *
 * <ul>
 * <li><b>Every referenced comment</b> gets a balloon, on both targets: Word for Windows draws all 501 of the 118
 * commented ndb documents' references. Word for Mac's dropping of a comment whose range ends straight after a table is
 * a Word defect (WD-013), not replicated (CR-100 D10).</li>
 * <li><b>Threads</b> come from commentsExtended, each entry keyed by its comment's <em>last</em> paragraph's
 * {@code w14:paraId}; an entry keyed by another paragraph matches nothing, so its comment stands alone (gold-n3,
 * thread-key-first).</li>
 * <li><b>Labels:</b> "Commented [&lt;initials&gt;&lt;n&gt;]: ". On Windows n counts every balloon in order and a reply
 * adds R and its parent's n ([BP2R1]); on the Mac n counts threads and a reply adds R and its place in the thread
 * ([BP1R2]).</li>
 * <li><b>Inks</b> go to authors in the order they first appear, from Word's palette; a fresh Word gives the first author
 * D13438 (Word for Mac's slots follow its session; docx4j takes a fresh one on both targets).</li>
 * <li><b>A resolved comment</b> ({@code w15:done="1"}) is faded: a paler stroke and fill, text grey 0.749.</li>
 * </ul>
 *
 * <p>Open, measured by bridge round gold-n7's ink-order probe: whether the numbering and the inks follow the body's order
 * of references (taken here) or the comments part's; the two agreed in every probe so far.</p>
 *
 * @since 17.3.9
 */
public final class CommentBalloons {

	private CommentBalloons() {
	}

	/** A comment as the comments part has it: id, author, initials, and its paragraphs' {@code w14:paraId}s. */
	public static final class Comment {
		final int id;
		final String author, initials;
		final List<String> paraIds;

		public Comment(int id, String author, String initials, List<String> paraIds) {
			this.id = id;
			this.author = author == null ? "" : author;
			this.initials = initials == null ? "" : initials;
			this.paraIds = paraIds;
		}

		String lastParaId() {
			return paraIds.isEmpty() ? null : paraIds.get(paraIds.size() - 1);
		}
	}

	/** A commentsExtended entry: the paragraph it is keyed by, its parent's, and whether it is resolved. */
	public static final class Extended {
		final String paraIdParent;
		final boolean done;

		public Extended(String paraIdParent, boolean done) {
			this.paraIdParent = paraIdParent;
			this.done = done;
		}
	}

	/** One balloon: its comment, label, thread, and colours as 0xRRGGBB. */
	public static final class Balloon {
		public final int commentId;
		/** The balloon's running number on Windows, its thread's on the Mac. */
		public final int number;
		/** The parent's comment id, or -1. */
		public final int parentId;
		public final String label;
		public final boolean resolved;
		public final int ink, stroke, fill, text;

		Balloon(int commentId, int number, int parentId, String label, boolean resolved, int ink, int stroke, int fill,
				int text) {
			this.commentId = commentId;
			this.number = number;
			this.parentId = parentId;
			this.label = label;
			this.resolved = resolved;
			this.ink = ink;
			this.stroke = stroke;
			this.fill = fill;
			this.text = text;
		}

		@Override
		public String toString() {
			return String.format("%d %s ink %06X fill %06X%s", commentId, label, ink, fill, resolved ? " resolved" : "");
		}
	}

	/** Word's author inks and their tints, in slot order (CR-100 &#xa7;3.2: 466 balloons; &#xa7;3.5 the first four on
	 *  Windows). */
	static final int[][] PALETTE = {
		{ 0xD13438, 0xF8DCDD }, { 0x0078D4, 0xD5EDFF }, { 0x5C2E91, 0xEADFF4 }, { 0x498205, 0xECFDD7 },
		{ 0xCC3595, 0xF7DDED }, { 0x4E6AED, 0xD9DFFB }, { 0x6D5700, 0xFFF7D5 }, { 0xCF0F1F, 0xFCD8DB },
		{ 0x394146, 0xE8EBEC }, { 0x0B6A0B, 0xD9FBD9 } };

	/** A resolved comment's stroke and fill on Windows, where measured (gold-n3, resolved), keyed by ink. */
	private static final Map<Integer, int[]> RESOLVED = new HashMap<>();

	static {
		RESOLVED.put(0xD13438, new int[] { 0xF3CBCC, 0xFDF7F7 });
		RESOLVED.put(0x0078D4, new int[] { 0xB5DFFF, 0xF4FBFF });
	}

	/** A resolved comment's text: grey 0.749. */
	static final int RESOLVED_TEXT = 0xBFBFBF;

	/**
	 * The balloons, in the order of {@code references} (the comment ids of the main story's {@code w:commentReference}s,
	 * in document order; a comment referenced twice counts once, where first referenced).
	 */
	public static List<Balloon> of(Target target, List<Integer> references, Map<Integer, Comment> comments,
			Map<String, Extended> extended) {
		List<Comment> order = new ArrayList<>();
		for (Integer id : references) {
			Comment c = comments.get(id);
			if (c != null && !order.contains(c)) order.add(c);
		}
		if (order.isEmpty()) return Collections.emptyList();
		// the thread: a comment's parent is the comment whose last paragraph its entry names
		Map<String, Comment> byLastPara = new HashMap<>();
		for (Comment c : comments.values()) if (c.lastParaId() != null) byLastPara.put(c.lastParaId(), c);
		Map<Comment, Comment> parent = new HashMap<>();
		Map<Comment, Boolean> done = new HashMap<>();
		for (Comment c : order) {
			Extended e = c.lastParaId() == null ? null : extended.get(c.lastParaId());
			done.put(c, e != null && e.done);
			Comment p = e == null || e.paraIdParent == null ? null : byLastPara.get(e.paraIdParent);
			if (p != null && p != c && order.contains(p)) parent.put(c, p);
		}
		// numbers and threads first, so that a reply met before its parent still finds the parent's
		Map<Comment, Integer> number = new HashMap<>();
		Map<Comment, Integer> thread = new HashMap<>();
		int threads = 0;
		for (int i = 0; i < order.size(); i++) {
			Comment c = order.get(i);
			number.put(c, i + 1);
			Comment r = root(c, parent);
			if (!thread.containsKey(r)) thread.put(r, ++threads);
		}
		Map<String, int[]> inks = new LinkedHashMap<>();
		List<Balloon> out = new ArrayList<>(order.size());
		for (Comment c : order) {
			Comment r = root(c, parent);
			int[] ink = inks.computeIfAbsent(c.author, a -> PALETTE[inks.size() % PALETTE.length]);
			String n;
			if (target == Target.MAC) {
				n = thread.get(r) + (r == c ? "" : "R" + (countInThread(r, c, order, parent) + 1));
			} else {
				n = number.get(c) + (parent.containsKey(c) ? "R" + number.get(parent.get(c)) : "");
			}
			boolean resolved = done.get(c);
			int stroke = ink[0], fill = ink[1], text = 0x000000;
			if (resolved) {
				int[] rc = RESOLVED.get(ink[0]);
				stroke = rc != null ? rc[0] : blend(ink[0], ink[1], 0.88);
				fill = rc != null ? rc[1] : blend(ink[1], 0xFFFFFF, 0.75);
				text = RESOLVED_TEXT;
			}
			out.add(new Balloon(c.id, target == Target.MAC ? thread.get(r) : number.get(c),
					parent.containsKey(c) ? parent.get(c).id : -1, "Commented [" + c.initials + n + "]: ", resolved,
					ink[0], stroke, fill, text));
		}
		return out;
	}

	/** The thread's first comment. */
	private static Comment root(Comment c, Map<Comment, Comment> parent) {
		Comment r = c;
		for (int guard = 0; parent.containsKey(r) && guard < 1000; guard++) r = parent.get(r);
		return r;
	}

	/** How many of the thread rooted at {@code root} come before {@code c} in balloon order, the root included. */
	private static int countInThread(Comment root, Comment c, List<Comment> order, Map<Comment, Comment> parent) {
		int n = 0;
		for (Comment x : order) {
			if (x == c) break;
			if (root(x, parent) == root) n++;
		}
		return n;
	}

	/** {@code from} moved {@code t} of the way to {@code to}, per channel. */
	static int blend(int from, int to, double t) {
		int r = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			int a = (from >> shift) & 0xFF, b = (to >> shift) & 0xFF;
			r |= ((int) Math.round(a + (b - a) * t)) << shift;
		}
		return r;
	}
}
