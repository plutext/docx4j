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
 * <p>Measured since on Word for Mac 16.115.3 (round fonts3, {@code docx4j-layout-fidelity/tools/
 * word_font_probes.py}, probes cs, ce and cl; a document whose defaults state {@code w:szCs} and one whose do
 * not):</p>
 *
 * <ul>
 * <li>a {@code w:rtl} or {@code w:cs} run, Arabic or Latin, takes {@code w:bCs}, {@code w:iCs} and
 * {@code w:szCs} alone: {@code w:b} without {@code w:bCs} is regular, as built;</li>
 * <li><b>where nothing states {@code w:szCs}</b> - not the run, its styles or the document defaults - such a
 * run is <b>10pt</b>, whatever {@code w:sz} says: {@code w:sz w:val="40"} alone on an rtl run is drawn at
 * 10.08pt, 11.52pt a line, where docx4j took the 20pt (cs06, cs15, cs18);</li>
 * <li>an <b>empty paragraph's mark</b> which says {@code w:rtl} or {@code w:cs} takes the complex-script
 * <em>face</em> too: Arial in ascii, Calibri in cs, 20pt, is three lines of 24.4pt, Calibri's, where the mark
 * of a {@code w:bidi} paragraph with neither is Arial's 23.0 (ce02..ce06); the size is {@code w:szCs} in any
 * bidi paragraph, as built;</li>
 * <li>a <b>list label in a {@code w:bidi} paragraph</b> is drawn with the complex-script set, whatever the
 * item's text: a level saying ascii Arial, cs Courier New, {@code w:b}, {@code w:sz} 40 has a 12pt regular
 * Courier New number there (the document's {@code w:szCs}), and a 20pt bold Arial one in a left-to-right
 * paragraph (cl01..cl10); {@link #labelAsDrawn}.</li>
 * </ul>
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
	 * values, so that whatever reads the size of an empty paragraph's line reads the right one - and, where the
	 * mark itself says {@code w:rtl} or {@code w:cs}, whose ascii and hAnsi fonts are the complex-script one,
	 * so that the line is that face's; else the object passed.
	 */
	public static RPr markAsDrawn(PPr effectivePPr, RPr mark) {
		if (mark == null || !appliesToMark(effectivePPr, mark)) return mark;
		RPr drawn = XmlUtils.deepCopy(mark);
		drawn.setSz(size(true, mark.getSz(), mark.getSzCs()));
		drawn.setB(toggle(true, mark.getB(), mark.getBCs()));
		drawn.setI(toggle(true, mark.getI(), mark.getICs()));
		// the face is the complex-script one only where the mark itself says w:rtl or w:cs (a bidi paragraph's
		// mark with neither keeps the ascii face: ce03 against ce04..ce06)
		org.docx4j.wml.RFonts fonts = drawn.getRFonts();
		if (applies(mark) && fonts != null && (fonts.getCs() != null || fonts.getCstheme() != null)) {
			fonts.setAscii(fonts.getCs());
			fonts.setHAnsi(fonts.getCs());
			fonts.setAsciiTheme(fonts.getCstheme());
			fonts.setHAnsiTheme(fonts.getCstheme());
		}
		return drawn;
	}

	/** Word's size for complex-script text where nothing states {@code w:szCs}: 10pt, in half-points. */
	static final int DEFAULT_SZ_CS = 20;

	private static HpsMeasure size(boolean complexScript, HpsMeasure sz, HpsMeasure szCs) {
		if (!complexScript) return sz;
		if (szCs != null && szCs.getVal() != null) return szCs;
		// No w:szCs: 10pt, not w:sz.  Only where the properties state a size at all - effective properties, as
		// every caller that draws text passes, always do (the document defaults', or Word's own) - so that
		// properties which state neither still say nothing.
		if (sz == null || sz.getVal() == null) return sz;
		HpsMeasure ten = new HpsMeasure();
		ten.setVal(java.math.BigInteger.valueOf(DEFAULT_SZ_CS));
		return ten;
	}

	/**
	 * A numbering label's properties as it is drawn: in a right-to-left ({@code w:bidi}) paragraph a copy which
	 * says {@code w:cs}, so that the label takes the complex-script face, {@code w:szCs}, {@code w:bCs} and
	 * {@code w:iCs} (whatever the item's text); else the object passed.
	 *
	 * @param effectivePPr the paragraph's effective properties
	 * @param label the label's properties: the level's, the mark's, or the two merged; may be null
	 */
	public static RPr labelAsDrawn(PPr effectivePPr, RPr label) {
		if (effectivePPr == null || !isOn(effectivePPr.getBidi()) || applies(label)) return label;
		RPr drawn = label == null ? new RPr() : XmlUtils.deepCopy(label);
		drawn.setCs(new BooleanDefaultTrue());
		return drawn;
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
