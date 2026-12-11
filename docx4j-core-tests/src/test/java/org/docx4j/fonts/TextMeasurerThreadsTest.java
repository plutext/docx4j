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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.docx4j.fonts.fop.fonts.CMapSegment;
import org.docx4j.fonts.fop.fonts.MultiByteFont;
import org.docx4j.fonts.fop.fonts.Typeface;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * TextMeasurer measures with the Typeface GlyphCheck caches, one per font for the
 * whole JVM, so conversions on several threads measure with the same object.
 *
 * <p>It measured with getWidth(mapChar(c)), and mapChar adds the glyph to the font's
 * embedding subset (CIDSubset's HashMaps, no lock): a thread reading the subset while
 * another resized it got -1 for the glyph, an ArrayIndexOutOfBoundsException, and the
 * conversion skipped its table autofit or other fixup ("Autofit skipped", "Floating
 * table left in the flow").  The fidelity harness's 12 threads hit it on about one
 * run in five (ndb o681: three documents).  A MultiByteFont is now measured without
 * mapping the character.</p>
 */
public class TextMeasurerThreadsTest {

	private static PhysicalFont pf;
	private static List<Character> chars;

	@BeforeClass
	public static void load() throws Exception {
		URI uri = TextMeasurerThreadsTest.class.getResource(
				"/fonts/noto-naskh-arabic/NotoNaskhArabic-Regular.ttf").toURI();
		List<PhysicalFont> faces = PhysicalFonts.getPhysicalFont(null, uri);
		assertNotNull("the fixture font did not load", faces);
		assertTrue("the fixture font did not load", !faces.isEmpty());
		pf = faces.get(0);

		MultiByteFont mbf = fresh();
		chars = new ArrayList<Character>();
		for (CMapSegment seg : mbf.getCMap()) {
			for (int cp = seg.getUnicodeStart(); cp <= seg.getUnicodeEnd() && cp <= 0xFFFF; cp++) {
				if (mbf.hasChar((char) cp)) chars.add((char) cp);
			}
		}
		assertTrue("too few characters to grow the subset: " + chars.size(), chars.size() > 200);
	}

	/** A Typeface of its own, so its subset starts empty (not GlyphCheck's). */
	private static MultiByteFont fresh() {
		Typeface tf = pf.loadTypeface();
		assertTrue("expected a MultiByteFont, got " + tf, tf instanceof MultiByteFont);
		MultiByteFont mbf = (MultiByteFont) tf;
		assertTrue("the subset is only kept for an embeddable font", mbf.isEmbeddable());
		return mbf;
	}

	/** The read-only width is the one mapping the character gives. */
	@Test
	public void charWidthIsTheMappedWidth() {
		MultiByteFont mapped = fresh();
		MultiByteFont unmapped = fresh();
		for (char c : chars) {
			assertEquals("U+" + Integer.toHexString(c),
					mapped.getWidth(mapped.mapChar(c), 1000), unmapped.getCharWidth(c, 1000));
		}
		assertEquals("measuring added to the subset", 1, unmapped.getCIDSet().getNumberOfGlyphs());
	}

	/** Eight threads measuring every character, each in its own order, on one font. */
	@Test
	public void measuringFromThreadsAtOnce() throws Exception {
		final double size = 11;
		MultiByteFont reference = fresh();
		final double[] expected = new double[0x10000];
		for (char c : chars) expected[c] = TextMeasurer.glyphWidthPt(reference, c, size);

		final int threads = 8;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		try {
			for (int round = 0; round < 40; round++) {
				final MultiByteFont shared = fresh();
				final CountDownLatch start = new CountDownLatch(1);
				List<Future<String>> results = new ArrayList<Future<String>>();
				for (int t = 0; t < threads; t++) {
					final List<Character> order = new ArrayList<Character>(chars);
					Collections.shuffle(order, new Random(round * 31 + t));
					results.add(pool.submit(new Callable<String>() {
						public String call() throws Exception {
							start.await();
							for (char c : order) {
								double w = TextMeasurer.glyphWidthPt(shared, c, size);
								if (w != expected[c]) {
									return "U+" + Integer.toHexString(c) + " " + w + " != " + expected[c];
								}
							}
							return null;
						}
					}));
				}
				start.countDown();
				for (Future<String> f : results) {
					assertEquals("round " + round, null, f.get(60, TimeUnit.SECONDS));
				}
			}
		} finally {
			pool.shutdownNow();
		}
	}
}
