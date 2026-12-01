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
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A TrueType font's ascent and line height as Office lays a chart's text out by them. Where the font's {@code OS/2}
 * table sets USE_TYPO_METRICS (fsSelection bit 7), they are its typographic ascender, and ascender less descender
 * plus line gap. Otherwise the ascent is the Windows ascent ({@code usWinAscent}), and the line height the larger of
 * the Windows ascent plus descent and {@code hhea}'s ascender less descender plus line gap.
 *
 * <p>Java's {@link java.awt.font.LineMetrics} reads {@code hhea} alone. Where a face's {@code hhea} ascender and its
 * Windows ascent differ, Java places each baseline above Office's. Calibri's are 1536 and 1950 of 2048, so its
 * baselines sat 0.2 em high, while its line height (2500) is the same either way. Carlito, docx4j's substitute for
 * Calibri, has an {@code hhea} ascender of 1950, so it was right. Aptos sets USE_TYPO_METRICS, and its {@code hhea}
 * equals its typographic metrics. Measured by CR-037's gate (ChartRenderGateTest) with Office's own faces,
 * 2026-12-01.</p>
 *
 * <p>TrueType and CFF ({@code OTTO}) files; not collections. A font without an {@code OS/2} table long enough to
 * hold the Windows metrics has none.</p>
 *
 * @since 17.3.8
 */
public final class VerticalMetrics {

	private static final Logger log = LoggerFactory.getLogger(VerticalMetrics.class);

	/** Metrics read, by font file; a file that has none maps to empty */
	private static final Map<String, Optional<VerticalMetrics>> CACHE = new ConcurrentHashMap<>();

	private final double ascent;
	private final double lineHeight;

	private VerticalMetrics(double ascent, double lineHeight) {
		this.ascent = ascent;
		this.lineHeight = lineHeight;
	}

	/** The metrics of the font file at {@code uri}, or null where it isn't a TrueType or CFF file that has them */
	public static VerticalMetrics of(URI uri) {
		if (uri == null) return null;
		Optional<VerticalMetrics> m = CACHE.get(uri.toString());
		if (m == null) {
			m = Optional.ofNullable(load(uri));
			Optional<VerticalMetrics> before = CACHE.putIfAbsent(uri.toString(), m);
			if (before != null) m = before;
		}
		return m.orElse(null);
	}

	private static VerticalMetrics load(URI uri) {
		try {
			if ("file".equalsIgnoreCase(uri.getScheme())) {
				// the directory and three short tables of a file on disk, not the whole file
				try (java.nio.channels.FileChannel ch = java.nio.channels.FileChannel.open(java.nio.file.Paths.get(uri))) {
					return read((offset, length) -> {
						ByteBuffer b = ByteBuffer.allocate((int) Math.max(0, Math.min(length, ch.size() - offset)));
						while (b.hasRemaining() && ch.read(b, offset + b.position()) > 0) {
						}
						b.flip();
						return b;
					});
				}
			}
			try (InputStream in = uri.toURL().openStream()) {
				ByteArrayOutputStream b = new ByteArrayOutputStream();
				in.transferTo(b);
				return read(ByteBuffer.wrap(b.toByteArray()));
			}
		} catch (Exception e) {
			log.debug("No vertical metrics read from " + uri + ": " + e);
			return null;
		}
	}

	/** {@code length} bytes from {@code offset} of a font's file */
	private interface Tables {
		ByteBuffer at(long offset, int length) throws java.io.IOException;
	}

	/** The metrics of a font file's bytes, or null */
	static VerticalMetrics read(ByteBuffer f) {
		try {
			return read((offset, length) -> {
				ByteBuffer d = f.duplicate();
				d.position((int) Math.min(offset, f.limit()));
				d.limit((int) Math.min(f.limit(), offset + length));
				return d.slice();
			});
		} catch (java.io.IOException | RuntimeException e) {
			return null;
		}
	}

	private static VerticalMetrics read(Tables file) throws java.io.IOException {
		ByteBuffer h = file.at(0, 12);
		if (h.remaining() < 12) return null;
		int tag = h.getInt(0);
		// TrueType ('true' too) and CFF ('OTTO') outlines; not a collection
		if (tag != 0x00010000 && tag != 0x74727565 && tag != 0x4F54544F) return null;
		int numTables = h.getShort(4) & 0xFFFF;
		ByteBuffer dir = file.at(12, 16 * numTables);
		long head = -1, hhea = -1, os2 = -1;
		for (int i = 0; i < numTables && 16 * i + 16 <= dir.remaining(); i++) {
			int t = dir.getInt(16 * i);
			long offset = dir.getInt(16 * i + 8) & 0xFFFFFFFFL;
			if (t == 0x68656164) head = offset; // head
			else if (t == 0x68686561) hhea = offset; // hhea
			else if (t == 0x4F532F32) os2 = offset; // OS/2
		}
		if (head < 0 || hhea < 0 || os2 < 0) return null;
		ByteBuffer hd = file.at(head, 20);
		ByteBuffer hh = file.at(hhea, 10);
		ByteBuffer os = file.at(os2, 78);
		if (hd.remaining() < 20 || hh.remaining() < 10 || os.remaining() < 78) return null;
		int upem = hd.getShort(18) & 0xFFFF;
		int hheaLine = hh.getShort(4) - hh.getShort(6) + hh.getShort(8);
		boolean useTypo = (os.getShort(62) & 0x80) != 0;
		int typoAscender = os.getShort(68), typoDescender = os.getShort(70), typoLineGap = os.getShort(72);
		int winAscent = os.getShort(74) & 0xFFFF, winDescent = os.getShort(76) & 0xFFFF;
		int ascent, line;
		if (useTypo) {
			ascent = typoAscender;
			line = typoAscender - typoDescender + typoLineGap;
		} else {
			ascent = winAscent;
			line = Math.max(winAscent + winDescent, hheaLine);
		}
		if (upem == 0 || ascent <= 0 || line <= ascent) return null;
		return new VerticalMetrics((double) ascent / upem, (double) line / upem);
	}

	/** The ascent, in ems: the baseline's distance below a line's top */
	public double getAscent() {
		return ascent;
	}

	/** The line height, in ems: ascent, descent and line gap */
	public double getLineHeight() {
		return lineHeight;
	}
}
