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
package org.docx4j.convert.out.fo.comments;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Where the renderer put the ids it was asked about: the fork's anchor listener (fop/CR-082 &#xa7;3.3, capability
 * {@code anchor-positions}) calls {@link #accept} once per id, with its page and line, while it renders.
 *
 * <p>The keys are {@code org.apache.fop.docx4j.AnchorKeys}'s, named here as strings, since this module compiles
 * against a FOP without them. All lengths are in points on the page, from its top-left, before the page's paint
 * transform.</p>
 *
 * @since 17.3.9
 */
public final class AnchorPositions implements Consumer<Map<String, Object>> {

	/** One id's report. */
	public static final class Anchor {
		public final String id;
		/** {@code inline} or {@code block}. */
		public final String kind;
		/** 0-based across the document, and the 0-based ordinal of the page's sequence. */
		public final int pageIndex, pageSequence;
		/** The inline's start, or the block's left edge. */
		public final double x;
		/** The inline's line area with and without its space-before and space-after. */
		public final double lineTop, lineBottom, lineContentTop, lineContentBottom;
		/** A block's top and bottom. */
		public final double top, bottom;
		/** Whether the marker is the first area on its line. */
		public final boolean lineStart;
		/** False where the transform at the marker rotates or skews it. */
		public final boolean upright;

		Anchor(Map<String, Object> m) {
			this.id = String.valueOf(m.get("id"));
			this.kind = m.get("kind") == null ? "inline" : String.valueOf(m.get("kind"));
			this.pageIndex = integer(m.get("page-index"));
			this.pageSequence = integer(m.get("page-sequence"));
			this.x = number(m.get("x"));
			this.lineTop = number(m.get("line-top"));
			this.lineBottom = number(m.get("line-bottom"));
			this.lineContentTop = number(m.get("line-content-top"));
			this.lineContentBottom = number(m.get("line-content-bottom"));
			this.top = number(m.get("top"));
			this.bottom = number(m.get("bottom"));
			this.lineStart = Boolean.TRUE.equals(m.get("line-start"));
			this.upright = !Boolean.FALSE.equals(m.get("upright"));
		}

		/** For tests. */
		public Anchor(String id, int pageIndex, int pageSequence, double x, double lineContentTop,
				double lineContentBottom) {
			this.id = id;
			this.kind = "inline";
			this.pageIndex = pageIndex;
			this.pageSequence = pageSequence;
			this.x = x;
			this.lineTop = lineContentTop;
			this.lineBottom = lineContentBottom;
			this.lineContentTop = lineContentTop;
			this.lineContentBottom = lineContentBottom;
			this.top = Double.NaN;
			this.bottom = Double.NaN;
			this.lineStart = false;
			this.upright = true;
		}

		/** For tests: a block's report. */
		public static Anchor block(String id, int pageIndex, double top, double bottom) {
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("id", id);
			m.put("kind", "block");
			m.put("page-index", pageIndex);
			m.put("page-sequence", 0);
			m.put("top", top);
			m.put("bottom", bottom);
			return new Anchor(m);
		}

		/** The top of the line, or of the block. */
		public double top() {
			return "block".equals(kind) ? top : lineContentTop;
		}

		@Override
		public String toString() {
			return id + " p" + pageIndex + "/s" + pageSequence + " x " + x + " line " + lineContentTop + ".."
					+ lineContentBottom + ("block".equals(kind) ? " block " + top + ".." + bottom : "");
		}

		private static int integer(Object o) {
			return o instanceof Number ? ((Number) o).intValue() : -1;
		}

		private static double number(Object o) {
			return o instanceof Number ? ((Number) o).doubleValue() : Double.NaN;
		}
	}

	/**
	 * A line the renderer reports (fork fop/CR-088, capability {@code anchor-lines}): one a tracked change is on (kind
	 * {@code change-line}, {@link #change} its number), or one of a block marked {@code docx4j:anchor="lines"} (kind
	 * {@code line}, {@link #lineIndex} its place in the block). Lengths in points on the page, as {@link Anchor}'s.
	 */
	public static final class Line {
		/** {@code change-line} or {@code line}. */
		public final String kind;
		/** The holding block's id, or null. */
		public final String id;
		/** The change's number ({@code docx4j:change}); -1 for a block's line. */
		public final int change;
		public final int pageIndex, pageSequence, column, lineIndex;
		/** body, before, after, start or end; null where the renderer didn't say. */
		public final String region;
		public final double x, lineTop, lineBottom;
		/** The block's part on this page, its space before and after as laid out there. */
		public final double blockTop, blockBottom;

		Line(Map<String, Object> m) {
			this.kind = String.valueOf(m.get("kind"));
			this.id = m.get("id") == null ? null : String.valueOf(m.get("id"));
			Object c = m.get("change");
			int n = -1;
			try {
				if (c != null) n = c instanceof Number ? ((Number) c).intValue() : Integer.parseInt(String.valueOf(c).trim());
			} catch (NumberFormatException e) {
				n = -1;
			}
			this.change = n;
			this.pageIndex = Anchor.integer(m.get("page-index"));
			this.pageSequence = Anchor.integer(m.get("page-sequence"));
			this.column = Anchor.integer(m.get("column"));
			this.lineIndex = Anchor.integer(m.get("line-index"));
			this.region = m.get("region") == null ? null : String.valueOf(m.get("region"));
			this.x = Anchor.number(m.get("x"));
			this.lineTop = Anchor.number(m.get("line-top"));
			this.lineBottom = Anchor.number(m.get("line-bottom"));
			this.blockTop = Anchor.number(m.get("block-top"));
			this.blockBottom = Anchor.number(m.get("block-bottom"));
		}

		/** For tests: a change's line. */
		public static Line changeLine(int change, String blockId, int pageIndex, double lineTop, double lineBottom,
				double blockTop, double blockBottom) {
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("kind", "change-line");
			m.put("change", change);
			if (blockId != null) m.put("id", blockId);
			m.put("page-index", pageIndex);
			m.put("page-sequence", 0);
			m.put("line-top", lineTop);
			m.put("line-bottom", lineBottom);
			m.put("block-top", blockTop);
			m.put("block-bottom", blockBottom);
			return new Line(m);
		}

		/** For tests: a block's line. */
		public static Line blockLine(String blockId, int lineIndex, int pageIndex, double lineTop, double lineBottom) {
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("kind", "line");
			m.put("id", blockId);
			m.put("line-index", lineIndex);
			m.put("page-index", pageIndex);
			m.put("page-sequence", 0);
			m.put("line-top", lineTop);
			m.put("line-bottom", lineBottom);
			return new Line(m);
		}

		@Override
		public String toString() {
			return kind + (change >= 0 ? " " + change : "") + " " + id + " p" + pageIndex + " " + lineTop + ".." + lineBottom;
		}
	}

	private final java.util.List<Line> lines = new java.util.ArrayList<>();

	private final String[] prefixes;
	private final Map<String, Anchor> anchors = new LinkedHashMap<>();
	private final Map<Integer, String> masters = new java.util.HashMap<>();

	/** Keeps the ids that start with {@code prefix}; the listener is told every id. */
	public AnchorPositions(String prefix) {
		this.prefixes = new String[] { prefix };
	}

	/** Keeps the ids that start with any of {@code prefixes}.  @since 17.3.9 */
	public AnchorPositions(String prefix, String... more) {
		this.prefixes = new String[more.length + 1];
		this.prefixes[0] = prefix;
		System.arraycopy(more, 0, this.prefixes, 1, more.length);
	}

	private boolean kept(String id) {
		for (String p : prefixes) if (id.startsWith(p)) return true;
		return false;
	}

	@Override
	public synchronized void accept(Map<String, Object> report) {
		Object kind = report == null ? null : report.get("kind");
		if ("change-line".equals(kind) || "line".equals(kind)) {
			// a line's report, one for each line: kept whatever its block's id
			lines.add(new Line(report));
			return;
		}
		Object id = report == null ? null : report.get("id");
		if (id == null || !kept(String.valueOf(id))) return;
		anchors.putIfAbsent(String.valueOf(id), new Anchor(report));
	}

	/** The lines reported ({@code change-line} and {@code line}), in the order told. */
	public synchronized java.util.List<Line> lines() {
		return new java.util.ArrayList<>(lines);
	}

	/** For tests. */
	public synchronized void put(Line l) {
		lines.add(l);
	}

	/** For tests. */
	public synchronized void put(Anchor a) {
		anchors.put(a.id, a);
	}

	/** The page master the renderer laid the page out on, as it starts the page (0-based across the document). */
	public synchronized void pageMaster(int pageIndex, String master) {
		if (master != null) masters.put(pageIndex, master);
	}

	/** The page's master, or null where the layout didn't say. */
	public synchronized String pageMaster(int pageIndex) {
		return masters.get(pageIndex);
	}

	/** The id's report, or null where the renderer didn't report it. */
	public synchronized Anchor get(String id) {
		return anchors.get(id);
	}

	public synchronized Map<String, Anchor> all() {
		return Collections.unmodifiableMap(new LinkedHashMap<>(anchors));
	}

	public synchronized int size() {
		return anchors.size();
	}
}
