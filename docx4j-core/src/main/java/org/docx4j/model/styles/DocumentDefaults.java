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
package org.docx4j.model.styles;

import java.math.BigInteger;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.wml.DocDefaults;
import org.docx4j.wml.HpsMeasure;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase.Spacing;
import org.docx4j.wml.RFonts;
import org.docx4j.wml.RPr;
import org.docx4j.wml.STLineSpacingRule;
import org.docx4j.wml.STTheme;
import org.docx4j.wml.Styles;

/**
 * The document defaults in effect: what {@code w:docDefaults} states, and Word's own defaults where the package states
 * none (CR-085).  This is the one place that rule lives; {@link org.docx4j.model.PropertyResolver}, {@link StyleTree}
 * and {@code MainDocumentPart.fontsInUse()} read the defaults through it.
 *
 * <p>The rule, measured on Word 365 for Windows and for Mac (rounds word-defaults, word-defaults-modes and
 * word-defaults-2), works per element:</p>
 * <ul>
 * <li>an <em>absent</em> {@code w:rPrDefault} takes Word's run defaults: {@code w:rFonts} asciiTheme and hAnsiTheme
 *   minorHAnsi, eastAsiaTheme minorEastAsia, cstheme minorBidi; {@code w:kern} 2; {@code w:sz} 24; {@code w:szCs} 24;
 *   no {@code w:lang};</li>
 * <li>an <em>absent</em> {@code w:pPrDefault} takes Word's paragraph defaults: {@code w:spacing} after 160, line 278,
 *   lineRule auto;</li>
 * <li>no styles part, an empty {@code w:styles}, a styles part with no {@code w:docDefaults} and an empty
 *   {@code <w:docDefaults/>} all leave both elements absent;</li>
 * <li>an element that is <em>present</em> is taken as it stands, whatever it holds: {@code <w:rPrDefault/>},
 *   {@code <w:pPrDefault/>}, an empty {@code w:rPr} or {@code w:pPr}, and an {@code w:rPrDefault} stating only
 *   {@code w:lang} give an empty (or that) {@code w:rPr} / {@code w:pPr}, for which the readers keep the standard's
 *   defaults (10 pt made explicit, Times New Roman where no font is named, single spacing with nothing after).  Word
 *   itself writes a childless {@code <w:pPrDefault/>}.</li>
 * </ul>
 *
 * <p>With no theme part the minor theme font is the 2023 Office theme's, Aptos; that is
 * {@code RunFontSelector}'s answer for a theme reference in a themeless package ({@code docx4j.fonts.defaultTheme}),
 * and it holds for Word's defaults as for stated ones.</p>
 *
 * <p>An instance is a snapshot, and what it hands out are copies: nothing a caller does to them reaches the styles
 * part.</p>
 *
 * @since 17.3.9
 */
public final class DocumentDefaults {

	/** Word's default {@code w:sz} and {@code w:szCs}, in half-points (12 pt). */
	public static final int WORD_SZ = 24;
	/** Word's default {@code w:kern}. */
	public static final int WORD_KERN = 2;
	/** Word's default {@code w:spacing w:after}, in twips (8 pt). */
	public static final int WORD_SPACING_AFTER = 160;
	/** Word's default {@code w:spacing w:line}, with lineRule auto (278/240, about 1.16). */
	public static final int WORD_SPACING_LINE = 278;

	private final RPr statedRPr;	// null where w:rPrDefault is absent
	private final PPr statedPPr;	// null where w:pPrDefault is absent
	private final boolean runDefaultsStated;
	private final boolean paragraphDefaultsStated;

	private DocumentDefaults(DocDefaults docDefaults) {
		runDefaultsStated = docDefaults != null && docDefaults.getRPrDefault() != null;
		paragraphDefaultsStated = docDefaults != null && docDefaults.getPPrDefault() != null;
		RPr r = runDefaultsStated ? docDefaults.getRPrDefault().getRPr() : null;
		PPr p = paragraphDefaultsStated ? docDefaults.getPPrDefault().getPPr() : null;
		// present but childless is an empty w:rPr / w:pPr
		statedRPr = !runDefaultsStated ? null : r == null ? new RPr() : XmlUtils.deepCopy(r);
		statedPPr = !paragraphDefaultsStated ? null : p == null ? new PPr() : XmlUtils.deepCopy(p);
	}

	/**
	 * @param docDefaults the styles part's {@code w:docDefaults}; null where there is none
	 */
	public static DocumentDefaults of(DocDefaults docDefaults) {
		return new DocumentDefaults(docDefaults);
	}

	/**
	 * @param styles the styles part's contents; null where the package has no styles part (or it has no content)
	 */
	public static DocumentDefaults of(Styles styles) {
		return new DocumentDefaults(styles == null ? null : styles.getDocDefaults());
	}

	/**
	 * @param part the package's styles part; null where it has none
	 */
	public static DocumentDefaults of(StyleDefinitionsPart part) {
		return of(part == null ? null : part.getJaxbElement());
	}

	/** Whether the package has a {@code w:rPrDefault} (whatever it holds).  Where it has none, {@link #getRPr()}
	 *  gives Word's run defaults. */
	public boolean statesRunDefaults() {
		return runDefaultsStated;
	}

	/** Whether the package has a {@code w:pPrDefault} (whatever it holds).  Where it has none, {@link #getPPr()}
	 *  gives Word's paragraph defaults. */
	public boolean statesParagraphDefaults() {
		return paragraphDefaultsStated;
	}

	/**
	 * The default run properties: the {@code w:rPrDefault}'s {@code w:rPr} as stated (empty where the element has no
	 * {@code w:rPr}), or Word's run defaults where the element is absent.  Nothing is made explicit here: a stated
	 * {@code w:rPr} with no size has none.
	 *
	 * @return a new object each call, never null
	 */
	public RPr getRPr() {
		return runDefaultsStated ? XmlUtils.deepCopy(statedRPr) : wordRunDefaults();
	}

	/**
	 * The default paragraph properties: the {@code w:pPrDefault}'s {@code w:pPr} as stated (empty where the element
	 * has no {@code w:pPr}), or Word's paragraph defaults where the element is absent.
	 *
	 * @return a new object each call, never null
	 */
	public PPr getPPr() {
		return paragraphDefaultsStated ? XmlUtils.deepCopy(statedPPr) : wordParagraphDefaults();
	}

	/**
	 * Word 365's run defaults, as its save writes them for a package that states none, less the installation's
	 * {@code w:lang} (CR-085 D4 (a): the language stays unstated) and {@code w14:ligatures} (the control stating
	 * these without it is drawn the same).
	 *
	 * @return a new object each call
	 */
	public static RPr wordRunDefaults() {
		RPr rPr = new RPr();
		RFonts rFonts = new RFonts();
		rFonts.setAsciiTheme(STTheme.MINOR_H_ANSI);
		rFonts.setHAnsiTheme(STTheme.MINOR_H_ANSI);
		rFonts.setEastAsiaTheme(STTheme.MINOR_EAST_ASIA);
		rFonts.setCstheme(STTheme.MINOR_BIDI);
		rPr.setRFonts(rFonts);
		rPr.setKern(hps(WORD_KERN));
		rPr.setSz(hps(WORD_SZ));
		rPr.setSzCs(hps(WORD_SZ));
		return rPr;
	}

	/**
	 * Word 365's paragraph defaults: 8 pt after, lines at 278/240 of single.
	 *
	 * @return a new object each call
	 */
	public static PPr wordParagraphDefaults() {
		PPr pPr = new PPr();
		Spacing spacing = new Spacing();
		spacing.setAfter(BigInteger.valueOf(WORD_SPACING_AFTER));
		spacing.setLine(BigInteger.valueOf(WORD_SPACING_LINE));
		spacing.setLineRule(STLineSpacingRule.AUTO);
		pPr.setSpacing(spacing);
		return pPr;
	}

	private static HpsMeasure hps(int halfPoints) {
		HpsMeasure m = new HpsMeasure();
		m.setVal(BigInteger.valueOf(halfPoints));
		return m;
	}
}
