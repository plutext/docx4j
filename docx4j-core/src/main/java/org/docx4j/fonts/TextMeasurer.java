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

import org.docx4j.fonts.fop.fonts.MultiByteFont;
import org.docx4j.fonts.fop.fonts.Typeface;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Advance width of text in a physical font, from the font's own metrics (the
 * same glyph widths FOP will use), for layout decisions docx4j has to make
 * before FOP sees the document: table autofit (CR-001 Phase 3).
 *
 * Kerning and ligatures are not applied, which matches Word's defaults; complex
 * script shaping is not applied either, so widths for Arabic or Indic text are
 * approximate.  A character the font lacks, or a font that cannot be loaded,
 * counts half an em.
 *
 * @since 17.0.5
 */
public final class TextMeasurer {

	private static final Logger log = LoggerFactory.getLogger(TextMeasurer.class);

	private TextMeasurer() {}

	/** Width in points of the string set in this font at this size. */
	public static double widthPt(String text, PhysicalFont pf, double sizePt) {
		if (text == null || text.isEmpty()) return 0;
		Typeface tf = typeface(pf);
		double w = 0;
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			i += Character.charCount(cp);
			w += glyphWidthPt(tf, cp, sizePt);
		}
		return w;
	}

	/**
	 * Width in points of one code point (tab counts as a space).
	 *
	 * <p>Safe from several threads at once on one Typeface (GlyphCheck shares a
	 * font's between every conversion in the JVM): a MultiByteFont is read without
	 * mapping the character, and mapChar on any other kind holds the typeface's
	 * lock, as SymbolWriter's does.</p>
	 */
	public static double glyphWidthPt(Typeface tf, int cp, double sizePt) {
		if (cp == '\t') cp = ' ';
		if (tf == null || cp > 0xFFFF) return 0.5 * sizePt;
		// FontMetrics.getWidth(i, size) is widths[i] (1/1000 em) times size
		if (tf instanceof MultiByteFont) {
			if (!tf.hasChar((char) cp)) return 0.5 * sizePt;
			return ((MultiByteFont) tf).getCharWidth((char) cp, 1000) * sizePt / 1_000_000.0;
		}
		// another kind's hasChar can read what mapChar changes (a SingleByteFont's unencoded characters): both
		// under the typeface's lock (Fable's code review, 2026-12-12)
		synchronized (tf) {
			if (!tf.hasChar((char) cp)) return 0.5 * sizePt;
			return tf.getWidth(tf.mapChar((char) cp), 1000) * sizePt / 1_000_000.0;
		}
	}

	public static Typeface typeface(PhysicalFont pf) {
		if (pf == null) return null;
		try {
			return GlyphCheck.getTypeface(pf);
		} catch (Exception e) {
			log.warn("Can't load " + pf.getName() + " for measuring: " + e.getMessage());
			return null;
		}
	}
}
