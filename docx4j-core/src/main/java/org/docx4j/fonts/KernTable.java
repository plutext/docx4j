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
package org.docx4j.fonts;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A TrueType font's legacy {@code kern} table (Microsoft's version 0, its horizontal format 0 subtables): the pair
 * adjustments, in the font's design units. Word kerns a SmartArt diagram's text by this table rather than by the
 * font's GPOS {@code kern} feature (CR-082, Word's round cr082-orgfit: Aptos's table, 11,103 pairs, gives Word's fit
 * thresholds exactly, where GPOS has pairs the table lacks, as "ss" in "Assistant").
 *
 * <p>A subtable's pair count is read from its header, not its length (Aptos's subtable is longer than its 16-bit length
 * field can say). Minimum-value and cross-stream subtables are left out; horizontal ones are summed, one with the
 * override bit replacing the pairs before it. Reading stops at a subtable of another format (format 2), whose length
 * can't be relied on to find what follows. TrueType and CFF ({@code OTTO}) files; not collections.</p>
 *
 * @since 17.3.7
 */
public final class KernTable {

	private static final Logger log = LoggerFactory.getLogger(KernTable.class);

	/** Tables read, by font file; a file with none maps to {@link #NONE} */
	private static final Map<String, KernTable> CACHE = new ConcurrentHashMap<>();
	private static final KernTable NONE = new KernTable(new HashMap<>(), 0);

	private final Map<Integer, Integer> pairs;
	private final int unitsPerEm;

	private KernTable(Map<Integer, Integer> pairs, int unitsPerEm) {
		this.pairs = pairs;
		this.unitsPerEm = unitsPerEm;
	}

	/** The table of the TrueType file at {@code uri}, or null where it has none (or isn't a TrueType file) */
	public static KernTable of(URI uri) {
		if (uri == null) return null;
		KernTable t = CACHE.get(uri.toString());
		if (t == null) {
			// read outside the map's lock: a file can be large (a CJK face of 20 MB, with no table)
			t = load(uri);
			KernTable before = CACHE.putIfAbsent(uri.toString(), t);
			if (before != null) t = before;
		}
		return t == NONE ? null : t;
	}

	private static KernTable load(URI uri) {
		try {
			KernTable read;
			if ("file".equalsIgnoreCase(uri.getScheme())) {
				// only the directory, head and kern of a file on disk
				try (java.nio.channels.FileChannel ch = java.nio.channels.FileChannel.open(java.nio.file.Paths.get(uri))) {
					read = read(new FileTables(ch));
				}
			} else {
				try (InputStream in = uri.toURL().openStream()) {
					ByteArrayOutputStream b = new ByteArrayOutputStream();
					in.transferTo(b);
					read = read(ByteBuffer.wrap(b.toByteArray()));
				}
			}
			return read == null ? NONE : read;
		} catch (Exception e) {
			log.debug("No kern table read from " + uri + ": " + e);
			return NONE;
		}
	}

	/** A font's tables as read: the whole file's bytes, or a file's on demand */
	private interface Tables {
		/** {@code length} bytes from {@code offset} */
		ByteBuffer at(long offset, int length) throws java.io.IOException;
	}

	private static final class FileTables implements Tables {
		private final java.nio.channels.FileChannel ch;

		FileTables(java.nio.channels.FileChannel ch) {
			this.ch = ch;
		}

		@Override
		public ByteBuffer at(long offset, int length) throws java.io.IOException {
			ByteBuffer b = ByteBuffer.allocate((int) Math.max(0, Math.min(length, ch.size() - offset)));
			while (b.hasRemaining() && ch.read(b, offset + b.position()) > 0) {
			}
			b.flip();
			return b;
		}
	}

	/** The table of a font file's bytes, or null */
	static KernTable read(ByteBuffer f) {
		try {
			return read((Tables) (offset, length) -> {
				ByteBuffer d = f.duplicate();
				d.position((int) offset);
				d.limit((int) Math.min(f.limit(), offset + length));
				return d.slice();
			});
		} catch (java.io.IOException | RuntimeException e) {
			return null;
		}
	}

	private static KernTable read(Tables file) throws java.io.IOException {
		ByteBuffer h = file.at(0, 12);
		if (h.remaining() < 12) return null;
		int tag = h.getInt(0);
		// TrueType ('true' too) and CFF ('OTTO') outlines; not a collection
		if (tag != 0x00010000 && tag != 0x74727565 && tag != 0x4F54544F) return null;
		int numTables = h.getShort(4) & 0xFFFF;
		ByteBuffer dir = file.at(12, 16 * numTables);
		long head = -1, kern = -1;
		int kernLength = 0;
		for (int i = 0; i < numTables && 16 * i + 16 <= dir.remaining(); i++) {
			int rec = 16 * i;
			int t = dir.getInt(rec);
			long offset = dir.getInt(rec + 8) & 0xFFFFFFFFL;
			if (t == 0x68656164) head = offset; // head
			else if (t == 0x6B65726E) { // kern
				kern = offset;
				kernLength = dir.getInt(rec + 12);
			}
		}
		if (head < 0 || kern < 0) return null;
		ByteBuffer hd = file.at(head, 54);
		int upem = hd.remaining() < 20 ? 0 : hd.getShort(18) & 0xFFFF;
		// the kern table, read past its stated length (a wrapped subtable length leaves the directory's short too)
		ByteBuffer f = file.at(kern, Math.max(kernLength, 0) + 0x40000);
		if (upem == 0 || f.remaining() < 4 || (f.getShort(0) & 0xFFFF) != 0) return null; // Apple's version 1 tables aren't Word's
		int nTables = f.getShort(2) & 0xFFFF;
		Map<Integer, Integer> pairs = new HashMap<>();
		int at = 4;
		for (int s = 0; s < nTables && at + 14 <= f.remaining(); s++) {
			int length = f.getShort(at + 2) & 0xFFFF;
			int coverage = f.getShort(at + 4) & 0xFFFF;
			int format = coverage >> 8;
			boolean horizontal = (coverage & 1) != 0, minimum = (coverage & 2) != 0, cross = (coverage & 4) != 0,
					override = (coverage & 8) != 0;
			if (format != 0) break; // a format 2 subtable's length can't be trusted to find what follows
			int nPairs = f.getShort(at + 6) & 0xFFFF;
			if (horizontal && !minimum && !cross) {
				for (int p = 0, q = at + 14; p < nPairs && q + 6 <= f.remaining(); p++, q += 6) {
					int key = ((f.getShort(q) & 0xFFFF) << 16) | (f.getShort(q + 2) & 0xFFFF);
					int v = f.getShort(q + 4);
					if (override) pairs.put(key, v);
					else pairs.merge(key, v, Integer::sum);
				}
			}
			// the pairs' own extent, which the length field may not hold
			at += Math.max(length, 14 + 6 * nPairs);
		}
		return pairs.isEmpty() ? null : new KernTable(pairs, upem);
	}

	/** The adjustment between two glyphs, in design units (0 for none) */
	public int pair(int left, int right) {
		Integer v = pairs.get((left << 16) | (right & 0xFFFF));
		return v == null ? 0 : v;
	}

	/** The font's design units per em */
	public int getUnitsPerEm() {
		return unitsPerEm;
	}

	/** How many pairs */
	public int size() {
		return pairs.size();
	}
}
