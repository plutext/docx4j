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
package org.docx4j.model.properties;

import org.docx4j.UnitsOfMeasurement;
import org.docx4j.wml.STBorder;

/**
 * A border's lines and gaps as Word draws them, by its line style ({@code w:val}, ST_Border 17.18.2) and its
 * {@code w:sz}: the width a paragraph or table border takes, and the XSL-FO and CSS {@code border-style} that draws it
 * most nearly.
 *
 * <p>{@code w:sz} names the width of one line, not of the border: Word draws a double border as two lines of
 * {@code w:sz} with a gap of {@code w:sz} between them, three times the width docx4j gave it until 17.3.8. Measured
 * on Word round bdrml1 (2026-11-28: a shaded paragraph box and a one-cell table in each line style at {@code w:sz} 2,
 * 6, 12 and 24): with w = {@code w:sz}/8 points, outside in,</p>
 * <pre>
 *   single, thick, dotted, dashed, dotDash, dotDotDash, dashSmallGap, outset, inset   w
 *   dashDotStroked                                                                   3 (whatever w:sz)
 *   double                     w  w  w          triple                     w  w  w  w  w
 *   thinThickSmallGap          w  .75  .75      thickThinSmallGap          .75  .75  w
 *   thinThickThinSmallGap      .75  .75  w  .75  .75
 *   thinThickMediumGap         w  w/2  w/2      thickThinMediumGap         w/2  w/2  w
 *   thinThickThinMediumGap     w/2  w/2  w  w/2  w/2
 *   thinThickLargeGap          1.5  w  .75      thickThinLargeGap          .75  w  1.5
 *   thinThickThinLargeGap      .75  w  1.5  w  .75
 *   threeDEmboss, threeDEngrave   m  w  m, where m = max(.75, w/2)
 * </pre>
 * <p>Word lays the border out at the exact sum of those (173 cases: the text moves by it to 0.05pt on average, 0.16
 * at most, which is Word's own rounding of a baseline), and inks each line and gap on its 1/300 inch grid, a part
 * narrower than one cell taking one cell. docx4j writes the layout width, a single line's too ({@link #foWidthPt}).
 * {@code wave} (3pt, but 3.8 at {@code w:sz} 12) and
 * {@code doubleWave} (5.25pt) follow no {@code w:sz} rule and keep the width they had.</p>
 *
 * @since 17.3.8
 */
public final class BorderLines {

	private BorderLines() {}

	/**
	 * The lines and gaps of a border of this style at this {@code w:sz}, from the outer edge in, in points as Word
	 * lays them out; null for none, nil, a wave and the art borders.
	 */
	public static double[] parts(STBorder val, int sz) {
		if (val == null) return null;
		double w = sz / 8.0;
		switch (val) {
		case SINGLE: case THICK: case DOTTED: case DASHED: case DOT_DASH: case DOT_DOT_DASH: case DASH_SMALL_GAP:
		case OUTSET: case INSET:
			return new double[] { w };
		case DASH_DOT_STROKED: return new double[] { 3 };
		case DOUBLE: return new double[] { w, w, w };
		case TRIPLE: return new double[] { w, w, w, w, w };
		case THIN_THICK_SMALL_GAP: return new double[] { w, .75, .75 };
		case THICK_THIN_SMALL_GAP: return new double[] { .75, .75, w };
		case THIN_THICK_THIN_SMALL_GAP: return new double[] { .75, .75, w, .75, .75 };
		case THIN_THICK_MEDIUM_GAP: return new double[] { w, w / 2, w / 2 };
		case THICK_THIN_MEDIUM_GAP: return new double[] { w / 2, w / 2, w };
		case THIN_THICK_THIN_MEDIUM_GAP: return new double[] { w / 2, w / 2, w, w / 2, w / 2 };
		case THIN_THICK_LARGE_GAP: return new double[] { 1.5, w, .75 };
		case THICK_THIN_LARGE_GAP: return new double[] { .75, w, 1.5 };
		case THIN_THICK_THIN_LARGE_GAP: return new double[] { .75, w, 1.5, w, .75 };
		case THREE_D_EMBOSS: case THREE_D_ENGRAVE: {
			double m = Math.max(.75, w / 2);
			return new double[] { m, w, m };
		}
		default: return null;
		}
	}

	/** The exact width, points, Word lays a border of this style out at: the sum of its {@link #parts}, or
	 *  {@code w:sz}/8 for a style without them. */
	public static double widthPt(STBorder val, int sz) {
		if (sz <= 0 && val != STBorder.DASH_DOT_STROKED) return 0;
		double[] parts = parts(val, sz);
		if (parts == null) return sz / 8.0;
		double sum = 0;
		for (double p : parts) sum += p;
		return sum;
	}

	/**
	 * The width the XSL FO writes: the exact width Word lays the border out at ({@link #widthPt}), a single line's
	 * included. Until 17.3.8 a single line's was written as Word inks it, w:sz/8 truncated to its 1/300 inch grid
	 * ({@link UnitsOfMeasurement#eighthsToGridPt(int)}: 0.48 for w:sz 4, 0.72 for 6, 2.88 for 24); but Word places what
	 * follows by the exact width (Word round bdrml1: a w:sz 24 table 0.22pt taller than the grid width makes it, and so
	 * every bordered line and row 0.02 to 0.12pt), so the FO, which has one width for both, gave a bordered table's
	 * rows 0.02 to 0.03pt short each at the common w:sz 4 and 6. Gate b570: the probes' tables and boxes closer to Word
	 * almost everywhere (table-outer-border-stack's worst line 1.38 to 0.30pt), corpus document 8940 at Word's pages
	 * (585 of 594 paired lines closer).
	 */
	public static double foWidthPt(STBorder val, int sz) {
		return widthPt(val, sz);
	}

	/** Whether Word draws this style as more than one line. */
	public static boolean isMultiLine(STBorder val) {
		double[] parts = parts(val, 8);
		return parts != null && parts.length > 1;
	}

	/**
	 * The XSL-FO and CSS {@code border-style} that draws this style most nearly: double for every style of several
	 * lines (FOP and a browser draw two lines and a gap, each a third of the width), dashed for the dashes Word strokes,
	 * ridge and groove for the 3-D ones; null for none, nil, a wave and the art borders, which a caller draws solid.
	 */
	public static String style(STBorder val) {
		if (val == null) return null;
		switch (val) {
		case NIL: case NONE: return "none";
		case SINGLE: case THICK: return "solid";
		case DOTTED: return "dotted";
		case DASHED: case DOT_DASH: case DOT_DOT_DASH: case DASH_SMALL_GAP: case DASH_DOT_STROKED: return "dashed";
		case OUTSET: return "outset";
		case INSET: return "inset";
		case THREE_D_EMBOSS: return "ridge";
		case THREE_D_ENGRAVE: return "groove";
		default: return isMultiLine(val) ? "double" : null;
		}
	}
}
