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
package org.docx4j.fop.fonts;

import java.lang.reflect.Constructor;
import java.net.URI;

import org.apache.fop.apps.io.InternalResourceResolver;
import org.apache.fop.fonts.EmbedFontInfo;
import org.apache.fop.fonts.LazyFont;
import org.apache.fop.fonts.Typeface;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A FOP {@link LazyFont} whose glyph advances are rounded to the nearest
 * 1/1000 em rather than truncated ({@link WordGlyphWidths}).
 *
 * The correction is applied to the real font the first time it is loaded, so
 * a font the document never uses is never read; everything that reads a width -
 * FOP's line measure, and the <code>/Widths</code> the PDF renderer writes from
 * the same array - sees the corrected table.
 *
 * <p>Make one with {@link #create}: on the docx4j FO renderer that gives the subclass which
 * also offers the renderer {@link #getExactWidth} (the fork's interface
 * {@code org.apache.fop.fonts.ExactAdvances}), and on Apache FOP, which has no such interface,
 * this class.</p>
 *
 * @since 17.1.0
 */
public class WordWidthsLazyFont extends LazyFont {

	private static final Logger log = LoggerFactory.getLogger(WordWidthsLazyFont.class);

	/** The subclass implementing the docx4j FO renderer's {@code org.apache.fop.fonts.ExactAdvances}.  It is
	 *  compiled only against the renderer (the apache-fop profile leaves it out) and loaded only by name, so
	 *  this class links on Apache FOP too.  @since 17.3.10 */
	static final String EXACT_ADVANCES_FONT = "org.docx4j.fop.fonts.ExactWordWidthsLazyFont";

	private final URI embedURI;
	private final String subFontName;
	private volatile boolean corrected;

	public WordWidthsLazyFont(EmbedFontInfo fontInfo, InternalResourceResolver resourceResolver,
			boolean useComplexScripts) {
		super(fontInfo, resourceResolver, useComplexScripts);
		this.embedURI = fontInfo.getEmbedURI();
		this.subFontName = fontInfo.getSubFontName();
	}

	/**
	 * A font for this conversion: an {@link #EXACT_ADVANCES_FONT} where the renderer has
	 * {@code org.apache.fop.fonts.ExactAdvances} (the docx4j FO renderer from 2.12-docx4j.5), else a
	 * WordWidthsLazyFont.  17.3.9's WordWidthsLazyFont implemented the interface itself, and so failed to load
	 * on Apache FOP (NoClassDefFoundError: org/apache/fop/fonts/ExactAdvances, every PDF conversion).
	 *
	 * @since 17.3.10
	 */
	public static WordWidthsLazyFont create(EmbedFontInfo fontInfo, InternalResourceResolver resourceResolver,
			boolean useComplexScripts) {
		Constructor<? extends WordWidthsLazyFont> exact = ExactFont.CONSTRUCTOR;
		if (exact != null) {
			try {
				return exact.newInstance(fontInfo, resourceResolver, useComplexScripts);
			} catch (ReflectiveOperationException e) {
				log.warn("Couldn't make an " + EXACT_ADVANCES_FONT + ": " + e + "; the font gives no exact advances");
			}
		}
		return new WordWidthsLazyFont(fontInfo, resourceResolver, useComplexScripts);
	}

	/** Whether {@link #create} gives the renderer exact advances: false on Apache FOP.  @since 17.3.10 */
	public static boolean exactAdvancesFont() {
		return ExactFont.CONSTRUCTOR != null;
	}

	/** Looked up once, on first use.  Loading the subclass fails with a LinkageError where the renderer lacks the
	 *  interface, and with ClassNotFoundException where this module was built against Apache FOP. */
	private static final class ExactFont {
		static final Constructor<? extends WordWidthsLazyFont> CONSTRUCTOR = lookup();

		private static Constructor<? extends WordWidthsLazyFont> lookup() {
			try {
				Class<? extends WordWidthsLazyFont> c = Class.forName(EXACT_ADVANCES_FONT, true,
						WordWidthsLazyFont.class.getClassLoader()).asSubclass(WordWidthsLazyFont.class);
				return c.getConstructor(EmbedFontInfo.class, InternalResourceResolver.class, boolean.class);
			} catch (ClassNotFoundException | LinkageError | NoSuchMethodException | ClassCastException e) {
				log.debug("No exact advances for the renderer (" + e + ")");
				return null;
			}
		}
	}

	/** Each width-array entry's exact advance in 1/1000 em, NaN where not known; null for none
	 *  ({@link WordGlyphWidths#exactAdvances}).  Set with corrected.  @since 17.3.9 */
	private double[] exact;

	@Override
	public Typeface getRealFont() {
		Typeface real = super.getRealFont();
		if (!corrected) {
			synchronized (this) {
				if (!corrected) {
					WordGlyphWidths.correct(real, embedURI, subFontName);
					if (WordGlyphWidths.isExact()) exact = WordGlyphWidths.exactAdvances(real, embedURI, subFontName);
					corrected = true;
				}
			}
		}
		return real;
	}

	// The width table has to be corrected before anything reads it.  LazyFont's own
	// accessors go straight to its private realFont field, so the ones that carry a
	// width take the real font through getRealFont() first.

	/**
	 * The advance FOP lays the glyph out with: the glyph's exact advance (in the font's design
	 * units, unrounded) at this size, to the millipoint, as Word measures a line; FOP's own
	 * where that is not known.  FOP divides this by 1000 to get millipoints, so it is a whole
	 * number of millipoints times 1000.
	 *
	 * <p>The width array itself, which the PDF's {@code /Widths} is written from, stays in
	 * whole 1/1000 em, as Word's own PDF has it; so a line's glyphs can be drawn up to a few
	 * hundredths of a point from where they were laid out.  Off with
	 * {@code docx4j.convert.out.fo.glyphWidths.exact=false}.  @since 17.3.9</p>
	 */
	@Override
	public int getWidth(int i, int size) {
		Typeface real = getRealFont();
		double[] ex = exact;
		if (ex != null) {
			int idx = exactIndex(real, i);
			if (idx >= 0 && idx < ex.length && !Double.isNaN(ex[idx])) {
				return (int) Math.round(ex[idx] * size / 1000.0) * 1000;
			}
		}
		return super.getWidth(i, size);
	}

	/**
	 * The glyph's exact advance at this size, in millipoints and unrounded, for a renderer that
	 * corrects a justified line by it (fork capability {@code exact-advances}, fop/CR-090: the
	 * line takes the next word iff the spaces need at most 25% exactly, as Word does); NaN where
	 * not known, or with {@code docx4j.convert.out.fo.glyphWidths.exact=false}.  The renderer asks for it
	 * through its interface, which {@link #EXACT_ADVANCES_FONT} implements.  @since 17.3.9
	 */
	public double getExactWidth(int i, int size) {
		Typeface real = getRealFont();
		double[] ex = exact;
		if (ex != null) {
			int idx = exactIndex(real, i);
			if (idx >= 0 && idx < ex.length && !Double.isNaN(ex[idx])) {
				return ex[idx] * size / 1000.0;
			}
		}
		return Double.NaN;
	}

	/** The width-array index FOP's own getWidth(i, size) reads for glyph i, or -1. */
	private static int exactIndex(Typeface real, int i) {
		if (real instanceof org.apache.fop.fonts.MultiByteFont) {
			org.apache.fop.fonts.MultiByteFont mbf = (org.apache.fop.fonts.MultiByteFont) real;
			return mbf.isEmbeddable() ? mbf.getCIDSet().getOriginalGlyphIndex(i) : i;
		}
		if (real instanceof org.apache.fop.fonts.SingleByteFont) {
			// as SingleByteFont.getWidth: a code below 256 in the font's own encoding; the
			// additional encodings above it keep FOP's width
			return i < 256 ? i - ((org.apache.fop.fonts.SingleByteFont) real).getFirstChar() : -1;
		}
		return -1;
	}

	@Override
	public int[] getWidths() {
		getRealFont();
		return super.getWidths();
	}

	@Override
	public java.awt.Rectangle getBoundingBox(int glyphIndex, int size) {
		getRealFont();
		return super.getBoundingBox(glyphIndex, size);
	}

	@Override
	public char mapChar(char c) {
		getRealFont();
		return super.mapChar(c);
	}

}
