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
package org.docx4j.model.properties.run;

import org.docx4j.XmlUtils;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.HpsMeasure;
import org.docx4j.wml.PPr;
import org.docx4j.wml.ParaRPr;
import org.docx4j.wml.RPr;

/**
 * Which of a run's two sets of character formatting it is drawn with.  WordprocessingML states size, bold and
 * italic twice: {@code w:sz}, {@code w:b}, {@code w:i} for Latin and East Asian text, and {@code w:szCs},
 * {@code w:bCs}, {@code w:iCs} for complex-script text (ECMA-376-1 &#xa7;17.3.2.39, 17.3.2.2, 17.3.2.17).  Word
 * draws a run with the complex-script set where {@code w:rtl} or {@code w:cs} is on (by value: {@code w:val="0"}
 * is off), whatever its characters, as it takes the cs font for such a run ({@code RunFontSelector}); and the
 * paragraph mark of a right-to-left ({@code w:bidi}) paragraph likewise, whether or not the mark says
 * {@code w:rtl}.
 *
 * <p>Measured on Word for Mac's PDF of a bench document (convert_1000 b8eddffd09): a {@code w:rtl} run with no
 * {@code w:sz} and {@code w:szCs w:val="48"} is 24pt where docx4j drew the document default's 10pt, and an empty
 * {@code w:bidi} paragraph whose mark says {@code w:sz} 20 and {@code w:szCs} 32 (and no {@code w:rtl}) is a line
 * of 18.4pt, a 16pt face's, where docx4j's was a 10pt face's 11.5pt.  Until 17.3.9 the three complex-script
 * properties were not read at all: they were commented-out lines of the 2009 listing {@code PropertyFactory}
 * began as.</p>
 *
 * <p>Two things here are Word's rule as documented and not as measured, and are on the probe list: a
 * complex-script run with {@code w:b} on and no {@code w:bCs} anywhere is drawn regular (and {@code w:i} without
 * {@code w:iCs} upright); and a complex-script run with no {@code w:szCs} anywhere keeps {@code w:sz}, which is
 * what docx4j did, where Word may well use its default of 10pt.</p>
 *
 * <p>Not done here: a complex-script <em>character</em> (Arabic, Hebrew, ...) in a run with neither flag takes
 * the complex-script set in Word too.  That is a split of the run by character range, which
 * {@code RunFontSelector} makes for the font and does not yet make for the size or weight.</p>
 *
 * @since 17.3.9
 */
public class ComplexScriptFormatting {

	private ComplexScriptFormatting() {}

	/** Whether the run is a complex-script one as a whole: {@code w:rtl} or {@code w:cs} on. */
	public static boolean applies(RPr rPr) {
		return rPr != null && (isOn(rPr.getRtl()) || isOn(rPr.getCs()));
	}

	/** As {@link #applies(RPr)}, for a paragraph mark's own properties. */
	public static boolean applies(ParaRPr rPr) {
		return rPr != null && (isOn(rPr.getRtl()) || isOn(rPr.getCs()));
	}

	/** Whether the paragraph mark is drawn with the complex-script set: its own {@code w:rtl} or {@code w:cs}, or
	 *  a right-to-left paragraph.
	 *  @param effectivePPr the paragraph's <em>effective</em> properties ({@code w:bidi} is usually a style's) */
	public static boolean appliesToMark(PPr effectivePPr, RPr mark) {
		return applies(mark) || (effectivePPr != null && isOn(effectivePPr.getBidi()));
	}

	/** The size the run is drawn at: {@code w:szCs} for a complex-script run which has one, else {@code w:sz}. */
	public static HpsMeasure size(RPr rPr) {
		if (rPr == null) return null;
		return size(applies(rPr), rPr.getSz(), rPr.getSzCs());
	}

	/** The run's weight: {@code w:bCs} for a complex-script run (off where it is absent), else {@code w:b}. */
	public static BooleanDefaultTrue bold(RPr rPr) {
		if (rPr == null) return null;
		return toggle(applies(rPr), rPr.getB(), rPr.getBCs());
	}

	/** The run's slant: {@code w:iCs} for a complex-script run (off where it is absent), else {@code w:i}. */
	public static BooleanDefaultTrue italic(RPr rPr) {
		if (rPr == null) return null;
		return toggle(applies(rPr), rPr.getI(), rPr.getICs());
	}

	/** As {@link #size(RPr)}, for a paragraph mark's own properties. */
	public static HpsMeasure size(ParaRPr rPr) {
		return rPr == null ? null : size(applies(rPr), rPr.getSz(), rPr.getSzCs());
	}

	/** As {@link #bold(RPr)}, for a paragraph mark's own properties. */
	public static BooleanDefaultTrue bold(ParaRPr rPr) {
		return rPr == null ? null : toggle(applies(rPr), rPr.getB(), rPr.getBCs());
	}

	/** As {@link #italic(RPr)}, for a paragraph mark's own properties. */
	public static BooleanDefaultTrue italic(ParaRPr rPr) {
		return rPr == null ? null : toggle(applies(rPr), rPr.getI(), rPr.getICs());
	}

	/**
	 * The paragraph mark's effective properties as it is drawn: where the complex-script set applies
	 * ({@link #appliesToMark}), a copy whose {@code w:sz}, {@code w:b} and {@code w:i} are the complex-script
	 * values, so that whatever reads the size of an empty paragraph's line reads the right one; else the object
	 * passed.
	 */
	public static RPr markAsDrawn(PPr effectivePPr, RPr mark) {
		if (mark == null || !appliesToMark(effectivePPr, mark)) return mark;
		RPr drawn = XmlUtils.deepCopy(mark);
		drawn.setSz(size(true, mark.getSz(), mark.getSzCs()));
		drawn.setB(toggle(true, mark.getB(), mark.getBCs()));
		drawn.setI(toggle(true, mark.getI(), mark.getICs()));
		return drawn;
	}

	private static HpsMeasure size(boolean complexScript, HpsMeasure sz, HpsMeasure szCs) {
		return complexScript && szCs != null && szCs.getVal() != null ? szCs : sz;
	}

	private static BooleanDefaultTrue toggle(boolean complexScript, BooleanDefaultTrue latin, BooleanDefaultTrue cs) {
		if (!complexScript) return latin;
		if (cs != null) return cs;
		if (!isOn(latin)) return latin;
		// the Latin toggle is on and the complex-script one is not stated: off, said so that it is not inherited
		BooleanDefaultTrue off = new BooleanDefaultTrue();
		off.setVal(Boolean.FALSE);
		return off;
	}

	private static boolean isOn(BooleanDefaultTrue val) {
		return val != null && val.isVal();
	}
}
