/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo.comments;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
 * <li><b>Inks</b> go to authors from Word's palette in the order a fresh Word meets them (bridge round gold-n10): the
 * main document's revision authors first, in body order, then the comment authors in the comments part's order (the
 * labels follow the body's references). Windows' palette is 20 inks, then repeats. Word's slots follow its session;
 * docx4j takes a fresh one on both targets. With a people part, an author is known by its name less a " [n]" suffix,
 * in any case ("Erin Probe [2]" and "erin probe" are Erin Probe); without one, by the name as written. A comment
 * with no author takes grey 605E5C, a fixed ink, not a slot.</li>
 * <li><b>A tint</b> (the box's fill, the range's) is the ink at lightness 220 in Windows' HLS (21 inks, exact).</li>
 * <li><b>A resolved thread</b> (its first comment's {@code w15:done="1"}; a reply's own flag counts for nothing) is
 * faded ({@link #fade}), every balloon in it: its stroke, fill, connector and text, a run's own colour included (24
 * colours, exact). Its brackets keep the ink.</li>
 * </ul>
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

	/** Word for Windows' author inks in slot order, a fresh Word's: 20, then they repeat (gold-n10's palette probe). */
	static final int[] PALETTE = { 0xD13438, 0x0078D4, 0x5C2E91, 0x498205, 0xCC3595, 0x7160E8, 0x038387, 0x6D5700,
		0xCF0F1F, 0x4E6AED, 0xB146C2, 0x394146, 0x0B6A0B, 0xCA5010, 0x750B1C, 0x5D5A58, 0x881798, 0x69797E, 0x005B70,
		0x8E562E };

	/** Word for Mac's, as far as measured (CR-100 &#xa7;3.2: 466 balloons); it parts from Windows' at the sixth. */
	static final int[] PALETTE_MAC = { 0xD13438, 0x0078D4, 0x5C2E91, 0x498205, 0xCC3595, 0x4E6AED, 0x6D5700, 0xCF0F1F,
		0x394146, 0x0B6A0B };

	/** The ink of a comment with no author (the 118: 5 documents, in two Words, at different slot counts). */
	static final int NO_AUTHOR_INK = 0x605E5C;

	/** A resolved comment's text: black faded, grey 0.749. */
	static final int RESOLVED_TEXT = 0xBFBFBF;

	/** Windows' HLS scale (shlwapi's {@code ColorRGBToHLS} and {@code ColorHLSToRGB}): each of H, L and S 0 to 240. */
	private static final int HLSMAX = 240, RGBMAX = 255, UNDEFINED_HUE = HLSMAX * 2 / 3;

	/** {H, L, S} of a colour 0xRRGGBB, in Windows' integer arithmetic. */
	static int[] toHls(int rgb) {
		int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
		int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
		int l = ((max + min) * HLSMAX + RGBMAX) / (2 * RGBMAX);
		if (max == min) return new int[] { UNDEFINED_HUE, l, 0 };
		int s = l <= HLSMAX / 2 ? ((max - min) * HLSMAX + (max + min) / 2) / (max + min)
				: ((max - min) * HLSMAX + (2 * RGBMAX - max - min) / 2) / (2 * RGBMAX - max - min);
		int d = max - min;
		int rd = ((max - r) * (HLSMAX / 6) + d / 2) / d;
		int gd = ((max - g) * (HLSMAX / 6) + d / 2) / d;
		int bd = ((max - b) * (HLSMAX / 6) + d / 2) / d;
		int h = r == max ? bd - gd : g == max ? HLSMAX / 3 + rd - bd : 2 * HLSMAX / 3 + gd - rd;
		if (h < 0) h += HLSMAX;
		if (h > HLSMAX) h -= HLSMAX;
		return new int[] { h, l, s };
	}

	private static int hue(int n1, int n2, int h) {
		if (h < 0) h += HLSMAX;
		if (h > HLSMAX) h -= HLSMAX;
		if (h < HLSMAX / 6) return n1 + ((n2 - n1) * h + HLSMAX / 12) / (HLSMAX / 6);
		if (h < HLSMAX / 2) return n2;
		if (h < HLSMAX * 2 / 3) return n1 + ((n2 - n1) * (HLSMAX * 2 / 3 - h) + HLSMAX / 12) / (HLSMAX / 6);
		return n1;
	}

	/** The colour 0xRRGGBB of {H, L, S}, in Windows' integer arithmetic. */
	static int fromHls(int h, int l, int s) {
		if (s == 0) {
			int v = l * RGBMAX / HLSMAX;
			return (v << 16) | (v << 8) | v;
		}
		int m2 = l <= HLSMAX / 2 ? (l * (HLSMAX + s) + HLSMAX / 2) / HLSMAX : l + s - (l * s + HLSMAX / 2) / HLSMAX;
		int m1 = 2 * l - m2;
		int r = (hue(m1, m2, h + HLSMAX / 3) * RGBMAX + HLSMAX / 2) / HLSMAX;
		int g = (hue(m1, m2, h) * RGBMAX + HLSMAX / 2) / HLSMAX;
		int b = (hue(m1, m2, h - HLSMAX / 3) * RGBMAX + HLSMAX / 2) / HLSMAX;
		return (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
	}

	private static int clamp(int v) {
		return Math.max(0, Math.min(255, v));
	}

	/** An ink's tint, the box's fill and the range's: the ink at lightness 220 (all 17 inks seen, exact). */
	public static int tint(int ink) {
		int[] hls = toHls(ink);
		return fromHls(hls[0], 220, hls[2]);
	}

	/**
	 * A resolved comment's form of a colour: its lightness three quarters of the way to the top, rounded down, its hue
	 * and saturation kept (gold-n3's 118: 21 colours exact, strokes, fills, black text to BFBFBF, 0563C1 to B3D8FD).
	 */
	public static int fade(int rgb) {
		int[] hls = toHls(rgb);
		return fromHls(hls[0], hls[1] + (HLSMAX - hls[1]) * 3 / 4, hls[2]);
	}

	/**
	 * The name an author's ink is kept under. With a people part, the name less a " [n]" suffix (Word's for a second
	 * identity under one name), in any case: gold-n10's names-people, and the 118's 409867707c and ed0aa93b58. Without
	 * one, the name as written: gold-n10's names gave "Erin Probe [2]" and "erin probe" inks of their own.
	 */
	static String inkKey(String author, boolean people) {
		return people ? unsuffixed(author).toLowerCase(java.util.Locale.ROOT) : author;
	}

	/** The name less a " [n]" suffix. */
	private static String unsuffixed(String author) {
		return author.replaceFirst(" \\[\\d+\\]$", "");
	}

	/**
	 * The balloons, in the order of {@code references} (the comment ids of the main story's {@code w:commentReference}s,
	 * in document order; a comment referenced twice counts once, where first referenced). {@code comments} in the
	 * comments part's order; no revision authors and no people part.
	 */
	public static List<Balloon> of(Target target, List<Integer> references, Map<Integer, Comment> comments,
			Map<String, Extended> extended) {
		return of(target, references, comments, extended, Collections.<String>emptyList(), false);
	}

	/**
	 * The balloons, as {@link #of(Target, List, Map, Map)}, the inks given as a fresh Word gives them: first to the
	 * main document's {@code revisionAuthors} (in body order), then to the comments' authors in the order of
	 * {@code comments} (the comments part's); {@code people} where the package has a people part.
	 */
	public static List<Balloon> of(Target target, List<Integer> references, Map<Integer, Comment> comments,
			Map<String, Extended> extended, List<String> revisionAuthors, boolean people) {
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
		// the slots, as a fresh Word meets the authors (gold-n10's revisions and part-order): the revisions' first, then
		// every comment's in the comments part; the empty author takes none
		int[] palette = target == Target.MAC ? PALETTE_MAC : PALETTE;
		// With a people part a name met in another case takes a slot of its own but shows the first spelling's ink:
		// gold-n10's names-people, where "erin probe" drew Erin Probe's D13438 and Gail Probe, met after it, the 4th
		// slot's 498205 (fitted to that one probe)
		Map<String, Integer> inks = new LinkedHashMap<>();
		Set<String> spellings = new HashSet<>();
		int slot = 0;
		List<String> met = new ArrayList<>(revisionAuthors);
		for (Comment c : comments.values()) met.add(c.author);
		for (String a : met) {
			if (a == null || a.isEmpty() || !spellings.add(people ? unsuffixed(a) : a)) continue;
			inks.putIfAbsent(inkKey(a, people), palette[slot++ % palette.length]);
		}
		final int slots = slot;
		List<Balloon> out = new ArrayList<>(order.size());
		for (Comment c : order) {
			Comment r = root(c, parent);
			int ink = c.author.isEmpty() ? NO_AUTHOR_INK
					: inks.computeIfAbsent(inkKey(c.author, people), a -> palette[(slots + inks.size()) % palette.length]);
			String n;
			if (target == Target.MAC) {
				n = thread.get(r) + (r == c ? "" : "R" + (countInThread(r, c, order, parent) + 1));
			} else {
				n = number.get(c) + (parent.containsKey(c) ? "R" + number.get(parent.get(c)) : "");
			}
			// the thread's first comment's flag decides, for every balloon in it (gold-n10's resolved-mix)
			boolean resolved = done.get(r);
			int stroke = ink, fill = tint(ink), text = 0x000000;
			if (resolved) {
				stroke = fade(stroke);
				fill = fade(fill);
				text = RESOLVED_TEXT;
			}
			out.add(new Balloon(c.id, target == Target.MAC ? thread.get(r) : number.get(c),
					parent.containsKey(c) ? parent.get(c).id : -1, "Commented [" + c.initials + n + "]: ", resolved,
					ink, stroke, fill, text));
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
}
