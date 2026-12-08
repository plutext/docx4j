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
package org.docx4j.fop.wordlayout;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;

import org.apache.fop.apps.FopFactoryBuilder;
import org.docx4j.Docx4jProperties;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.fo.FopCapabilities;
import org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Turns on Word-style layout (line breaking and line placement, list items, citations, tabs and leaders) in every
 * FopFactory docx4j builds, and hands it docx4j's settings.  Part of docx4j-export-fo, found through ServiceLoader
 * (META-INF/services), and on by default.  Turn it off with the docx4j property
 * docx4j.convert.out.fo.wordLayout=false, which restores plain FOP layout.
 *
 * <p>Since 17.3.6 the layout is the docx4j FO renderer's own (CR-071; the renderer's hook {@code word-layout}):
 * docx4j's copy of FOP's layout managers is gone.  On Apache FOP docx4j lays out as plain FOP does, and says so
 * once.  The tuning properties keep their names and are read as before, a system property first, then
 * docx4j.properties.</p>
 */
public class WordLayoutCustomizer implements FopFactoryCustomizer {

	private static final Logger log = LoggerFactory.getLogger(WordLayoutCustomizer.class);

	public static final String PROPERTY = "docx4j.convert.out.fo.wordLayout";

	/** How far the spaces of a justified line may be compressed to fit one more word,
	 *  as a fraction of their natural width; docx4j property or system property
	 *  docx4j.convert.out.fo.wordLayout.maxSpaceShrink.
	 *
	 *  <p>0.245, which is where the two justification-crossover probes put Word's own
	 *  floor.  Each of their cases is a two-line justified paragraph whose next word is
	 *  built, with TextMeasurer on Carlito at 11pt, to need every space at exactly one
	 *  stated fraction of nominal; Word brought the word up at 0.8010, 0.7803, 0.7797,
	 *  0.7612, 0.7607 and <b>0.7586</b>, and left it at <b>0.7500</b>, 0.7401, 0.7400,
	 *  0.7398, 0.7214, 0.7201 and below - so its floor is in (0.7500, 0.7586], and 0.245
	 *  is the middle of that band.  The same crossover for 5, 12 and 20 spaces on the
	 *  line, so the limit is per space and carries no line-length term; and Word took a
	 *  5.00 x stretch rather than compress past it, so it is a floor and not a judgement
	 *  weighing the alternative.
	 *
	 *  <p>0.24 - the previous value, measured against the justified probe, at which it
	 *  broke 98% of its lines as Word does (0.20 gives 78%, 0.30 gives 74%) - is a floor
	 *  of 0.760, which refuses the 0.7586 Word accepts.  The change is 0.005, well inside
	 *  that measurement's resolution and now pinned to under 1%.
	 *
	 *  <p>0.25 since 17.3.9: re-measured (probe justified-compression-floor, Word 16.0.20326.20318), every face took
	 *  24.5-24.9%, five of six face and size cells took 25.0, and all refused 25.5 and above; Times New Roman, Arial
	 *  and Calibri decide exactly as their clones, with exact advances.  Gated on the mode-15 documents (x624): +181
	 *  lines, 33 documents up, 3 down.  The renderer's own default moved with it (fork fop/CR-071).
	 *
	 *  <p>This is the limit for a document Word lays out with its 2013 engine
	 *  (w:compatSetting compatibilityMode 15).  Older documents get 0: docx4j writes
	 *  docx4j:space-shrink="0" on fo:root for them and the line manager caps this
	 *  value with it. */
	public static final String MAX_SPACE_SHRINK = "docx4j.convert.out.fo.wordLayout.maxSpaceShrink";

	public static final double DEFAULT_MAX_SPACE_SHRINK = 0.25;

	public static double maxSpaceShrink() {
		Double v = configuredMaxSpaceShrink();
		return v == null ? DEFAULT_MAX_SPACE_SHRINK : v.doubleValue();
	}

	/** How far the spaces of a justified line may be compressed to take a longer
	 *  <em>hyphenation fragment</em> - the part of a hyphenated word which stays on the
	 *  line.  Measured against Word 365 (the hyphenation probes' goldens): Word accepted
	 *  a fragment costing 1.2% and 6.0% of the line's spaces and rejected 13.5%, 14.5%,
	 *  22.0% and 25.6%, where it will compress by up to 20.5% to pull a whole word on
	 *  (see {@link #MAX_SPACE_SHRINK}).  docx4j property or system property
	 *  docx4j.convert.out.fo.wordLayout.maxHyphenSpaceShrink; default 0.10.
	 *  @since 17.1.0 */
	public static final String MAX_HYPHEN_SPACE_SHRINK
			= "docx4j.convert.out.fo.wordLayout.maxHyphenSpaceShrink";

	public static final double DEFAULT_MAX_HYPHEN_SPACE_SHRINK = 0.10;

	public static double maxHyphenSpaceShrink() {
		Double v = doubleProperty(MAX_HYPHEN_SPACE_SHRINK);
		return v == null ? DEFAULT_MAX_HYPHEN_SPACE_SHRINK : v.doubleValue();
	}

	/** How stretched the alternative line has to be, at least, before Word compresses
	 *  instead: a floor under {@link #COMPRESSION_TO_STRETCH}, as a fraction of the
	 *  alternative's spaces' natural width.  It was the whole rule from 17.1.0 to 17.3.0
	 *  (default 0.30, from three corpus lines where Word refused compressions of 22.5%,
	 *  15.1% and 13.3% against alternatives stretched by 38.5%, 16.1% and 12.8%); the
	 *  justified-compression-decision probe shows Word compressing far below it - 3% against
	 *  an 8% alternative - and the ratio rule fits all eleven of those lines too.  docx4j
	 *  property or system property docx4j.convert.out.fo.wordLayout.minStretchToCompress;
	 *  default 0 (no floor).
	 *  @since 17.1.0 */
	public static final String MIN_STRETCH_TO_COMPRESS
			= "docx4j.convert.out.fo.wordLayout.minStretchToCompress";

	public static final double DEFAULT_MIN_STRETCH_TO_COMPRESS = 0;

	public static double minStretchToCompress() {
		Double v = doubleProperty(MIN_STRETCH_TO_COMPRESS);
		return v == null ? DEFAULT_MIN_STRETCH_TO_COMPRESS : v.doubleValue();
	}

	/** When Word compresses a justified line to pull one more word on rather than stretch
	 *  the line it would otherwise leave: when the compression is less than this fraction of
	 *  that stretch, each as a fraction of its line's natural space width (and within
	 *  {@link #MAX_SPACE_SHRINK}).  Measured on the justified-compression-decision probe
	 *  (2026-10-04): 159 lines, a grid of compressions 3-24% against stretches 8-80% in
	 *  Carlito, Liberation Sans and Liberation Serif, with 6 to 36 spaces and numbered first
	 *  lines - Word brought the word up exactly where the compression was under half the
	 *  stretch, in every face and whatever the number of spaces; at exactly half it went
	 *  both ways.  docx4j property or system property
	 *  docx4j.convert.out.fo.wordLayout.compressionToStretch; default 0.5; 0 turns the rule
	 *  off (compress whenever within the cap and the floor).
	 *  @since 17.3.1 */
	public static final String COMPRESSION_TO_STRETCH
			= "docx4j.convert.out.fo.wordLayout.compressionToStretch";

	public static final double DEFAULT_COMPRESSION_TO_STRETCH = 0.5;

	public static double compressionToStretch() {
		Double v = doubleProperty(COMPRESSION_TO_STRETCH);
		return v == null ? DEFAULT_COMPRESSION_TO_STRETCH : v.doubleValue();
	}

	/** Whether <code>w:hyphenationZone</code> is enforced as the largest gap Word will
	 *  leave at a line end before hyphenating.  Measured on the two hyphenation probes,
	 *  whose zones are 18pt and 36pt: Word's line breaks are the same in both, and it
	 *  hyphenated lines whose gap without the hyphen was 16.71pt to 34.09pt - inside the
	 *  36pt zone - so the zone never fired.  Off by default; set the docx4j property or
	 *  system property docx4j.convert.out.fo.wordLayout.hyphenationZone to true to
	 *  restore the behaviour docx4j had in 17.0.5.
	 *  @since 17.1.0 */
	public static final String ENFORCE_HYPHENATION_ZONE
			= "docx4j.convert.out.fo.wordLayout.hyphenationZone";

	public static boolean enforceHyphenationZone() {
		String v = System.getProperty(ENFORCE_HYPHENATION_ZONE);
		if (v == null) {
			return Docx4jProperties.getProperty(ENFORCE_HYPHENATION_ZONE, false);
		}
		return Boolean.parseBoolean(v.trim());
	}

	/**
	 * Whether a list label's excess ascent is measured against the paragraph's own
	 * ascent (the {@code docx4j:baseline} the FO exporter wrote from the document
	 * font's metrics) rather than against whatever ascent the line's runs report at
	 * layout time.
	 *
	 * <p>The two differ when a substitute renders the run and its document font is
	 * not the one the span names: the run's ascent is then the substitute's own share
	 * of the pitch (Arimo 1.043/1.432 = 0.728) where the exporter measured the label
	 * against the document font's (Arial 0.938/1.150 = 0.815), so a label in the very
	 * font of the text looked 1pt taller than the line and every numbered paragraph
	 * grew by that much.  Measured on a corpus contract set in Arial 10pt with 6pt
	 * before and after: Word's gap from the last line of one item to the first of the
	 * next is 17.52pt (11.52 + 6.00) and ours was 18.51pt, 89 such boundaries in the
	 * document; with the label's excess measured against the block's baseline the
	 * first line is 11.499pt again, not 12.505pt.
	 *
	 * <p>On by default; docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.labelAscentAgainstBaseline=false restores
	 * 17.1.0's behaviour.
	 *
	 * @since 17.2.0
	 */
	public static final String LABEL_ASCENT_AGAINST_BASELINE
			= "docx4j.convert.out.fo.wordLayout.labelAscentAgainstBaseline";

	public static boolean labelAscentAgainstBaseline() {
		String v = System.getProperty(LABEL_ASCENT_AGAINST_BASELINE);
		if (v == null) {
			return Docx4jProperties.getProperty(LABEL_ASCENT_AGAINST_BASELINE, true);
		}
		return Boolean.parseBoolean(v.trim());
	}

	/**
	 * Whether a line which comes out the box {@code docx4j:line-box} declares takes the
	 * baseline {@code docx4j:baseline} declares with it, rather than the ascent its runs
	 * report.
	 *
	 * <p>The two are a pair the FO exporter measured together from the document font.  A
	 * run's ascent is a share of the pitch read from the <em>run's</em> metrics, and where
	 * the paragraph's box was grown - an East Asian face takes 1.3 times its usWin box
	 * (CR-001 batch 43) - that share is taken from a winAscent which was not grown with
	 * it, so the line keeps the declared height and loses the declared baseline.
	 *
	 * <p>Measured on a generated reproduction of a corpus document's shape, a bulleted
	 * item whose Symbol label this machine substitutes with DejaVu Serif and whose 9pt
	 * body run names Meiryo, which it lacks: the body block declares
	 * {@code docx4j:line-box="17.55pt" docx4j:baseline="9.541pt"} and its line came out
	 * {@code ascent=13689 descent=3861} - the box exactly, the baseline 4.148pt low -
	 * where the label block beside it came out {@code ascent=9540}, its own declared
	 * baseline.  The bullet therefore sat 4.15pt above its text, which is the offset that
	 * corpus document shows over 854 of its labels.
	 *
	 * <p>On by default; docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.lineBaselineFromBlock=false restores the run's
	 * ascent.
	 *
	 * @since 17.2.0
	 */
	public static final String LINE_BASELINE_FROM_BLOCK
			= "docx4j.convert.out.fo.wordLayout.lineBaselineFromBlock";

	public static boolean lineBaselineFromBlock() {
		String v = System.getProperty(LINE_BASELINE_FROM_BLOCK);
		if (v == null) {
			return Docx4jProperties.getProperty(LINE_BASELINE_FROM_BLOCK, true);
		}
		return Boolean.parseBoolean(v.trim());
	}

	/**
	 * Whether a tab leader's characters sit on <b>Word's grid</b>: anchored on the page's
	 * own left edge, stepping the character's advance rounded to the 1/300 inch Word lays
	 * out in.
	 *
	 * <p>Read out of the {@code tab-leader-kinds} golden's content stream, where every run
	 * is drawn with a character spacing that makes the step exactly that: a full stop and a
	 * middle dot advance 2.782pt in Calibri 11.04 and Word draws them
	 * {@code 0.0979 Tc} apart, a pitch of 2.8816 (twelve 1/300 inch units); a hyphen
	 * advances 3.380 and is drawn {@code -0.0182 Tc} apart, 3.3616 (fourteen - so the
	 * advance is <em>rounded</em>, not rounded up); an underscore advances 5.500 and is
	 * drawn {@code 0.0221 Tc} apart, 5.5222 (twenty-three).  And every run begins on an
	 * exact multiple of its own pitch from x=0: the hyphen runs of that golden at 151.27
	 * and 258.84 are 45 and 77 pitches, the underscore runs at 165.67 and 176.71 are 30 and
	 * 32, the dot runs at 129.65 and 221.86 are 45 and 77.
	 *
	 * <p>docx4j stepped the raw advance from the line's own start, so the blank a run opens
	 * with was not Word's - and that blank is what a PDF reader turns into the space
	 * between the text and the run.
	 *
	 * <p>On by default; docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.leaderGrid=false steps the raw advance.
	 *
	 * @since 17.2.0
	 */
	public static final String LEADER_GRID
			= "docx4j.convert.out.fo.wordLayout.leaderGrid";

	public static boolean leaderGrid() {
		String v = System.getProperty(LEADER_GRID);
		if (v == null) {
			return Docx4jProperties.getProperty(LEADER_GRID, true);
		}
		return Boolean.parseBoolean(v.trim());
	}

	/**
	 * Whether a paragraph's widows and orphans are counted across its soft returns, as
	 * Word's widow control counts them (WordLineLayoutManager.linesAcrossSoftReturns).
	 * On by default; docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.widowsAcrossSoftReturns=false counts each run of
	 * lines between them on its own, as FOP does.
	 *
	 * @since 17.3.1
	 */
	public static final String WIDOWS_ACROSS_SOFT_RETURNS
			= "docx4j.convert.out.fo.wordLayout.widowsAcrossSoftReturns";

	public static boolean widowsAcrossSoftReturns() {
		String v = System.getProperty(WIDOWS_ACROSS_SOFT_RETURNS);
		if (v == null) {
			return Docx4jProperties.getProperty(WIDOWS_ACROSS_SOFT_RETURNS, true);
		}
		return Boolean.parseBoolean(v.trim());
	}

	/**
	 * Whether a {@code w:tab} carries a space character in the PDF's text layer, as Word's
	 * does, rather than being a jump of the pen.
	 *
	 * <p>Word writes the tab as <b>one space glyph</b>, in the paragraph mark's font and
	 * size, in a text object of its own, and then positions the text after it with a text
	 * matrix of its own.  Read out of the content streams: on the {@code tab-leader-kinds}
	 * golden, {@code P02 left none} is followed by
	 * {@code BT /F2 11.04 Tf 1 0 0 1 136.13 718.99 Tm [( )] TJ ET} and then by
	 * {@code BT /F1 12 Tf 1 0 0 1 297.24 718.99 Tm [(after none)] TJ ET}, where F2 11.04 is
	 * the paragraph mark's font and F1 12 the run's; a corpus heading's numbering suffix is
	 * {@code 1 0 0 1 40.824 665.47 Tm [( )] TJ} between the number and {@code S}; another's
	 * is {@code 1 0 0 1 134.45 723.07 Tm [( )] TJ} in a third font again; and a corpus
	 * table of contents writes one at 154.87 before its leader run and one at 564.22 after
	 * it.  Because the glyph draws no ink, {@code mutool draw -F trace} does not list it -
	 * which is how CR-001 batch 45 first came to report that Word writes nothing there, and
	 * why the claim is spelled out from the operators here.
	 *
	 * <p>docx4j's stream is continuous - the pen simply advances - so nothing tells a
	 * reader a word ended, and a numbered heading copied out of our PDF read
	 * {@code 1.1Text} where the same heading copied from Word's reads {@code 1.1 Text}.
	 * This writes the space Word writes.  One difference of form, which reads the same:
	 * Word's space is its <b>natural</b> width in the paragraph mark's font and the text
	 * after it is placed by its own text matrix, where ours is given the gap's own width
	 * by a character spacing (a PDF {@code Tc}) because the pen has to arrive at the right
	 * place by advancing.  The glyph is blank either way, so nothing moves.  A space is
	 * written only where there is a gap to fill.
	 *
	 * <p>On by default; docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.tabSpaces=false leaves the tab a jump.
	 *
	 * @since 17.2.0
	 */
	public static final String TAB_SPACES
			= "docx4j.convert.out.fo.wordLayout.tabSpaces";

	public static boolean tabSpaces() {
		String v = System.getProperty(TAB_SPACES);
		if (v == null) {
			return Docx4jProperties.getProperty(TAB_SPACES, true);
		}
		return Boolean.parseBoolean(v.trim());
	}

	/**
	 * Whether an underscore or hyphen tab leader is drawn as a run of that character, as
	 * Word draws it, rather than as the ruled line XSL FO offers.
	 *
	 * <p>XSL FO's {@code leader-pattern} has {@code dots} and {@code rule} and no other
	 * repeating glyph, so {@code w:leader="underscore"}, {@code "hyphen"} and
	 * {@code "heavy"} asked FOP for a rule.  The line is the right length and in the right
	 * place, but a rule is a <em>drawn path</em>: the PDF's text layer has nothing in it,
	 * where Word's carries the characters.  Measured on a corpus document's table of
	 * contents, whose stops are {@code 440:left:none;10502:right:underscore}: Word writes
	 * {@code _} in Calibri-BoldItalic 12 at 132.05, 138.05, 144.05 ... - its own 5.976pt
	 * advance on the 1/300 inch grid - to the entry's page number, on all 21 entries of
	 * the page, and our line of the same geometry (50.40..575.50 against Word's
	 * 50.42..575.82) extracted with the leader simply absent.
	 *
	 * <p>The {@code tab-leader-kinds} golden says which character each kind is, and that
	 * <b>every</b> kind is one: {@code dot} a full stop, {@code middleDot} U+00B7 on a
	 * 2.88pt grid, {@code hyphen} a hyphen on 3.36, and <b>both</b> {@code underscore} and
	 * {@code heavy} an underscore on 5.52 - its page carries no stroked or filled path at
	 * all.  They are drawn in the <b>paragraph mark's</b> font and size (Calibri 11.04
	 * there, where the runs are Liberation Serif 12).
	 *
	 * <p>On by default; docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.leaderCharacters=false restores the rule.
	 *
	 * @since 17.2.0
	 */
	public static final String LEADER_CHARACTERS
			= "docx4j.convert.out.fo.wordLayout.leaderCharacters";

	public static boolean leaderCharacters() {
		String v = System.getProperty(LEADER_CHARACTERS);
		if (v == null) {
			return Docx4jProperties.getProperty(LEADER_CHARACTERS, true);
		}
		return Boolean.parseBoolean(v.trim());
	}

	/**
	 * Whether the {@code w:suff} separator between a list item's number and its text is
	 * written into the PDF's text layer as a space glyph, as Word writes it.
	 *
	 * <p>Word writes the separator as <b>one space glyph</b>, in the paragraph mark's font
	 * and size, in a text object of its own, and then positions the text after it with a
	 * text matrix of its own.  Read out of the content streams: one corpus report's first
	 * heading is {@code 1 0 0 1 127.49 723.07 Tm [(1)] TJ}, then
	 * {@code /F4 13.92 Tf 1 0 0 1 134.45 723.07 Tm [( )] TJ} - a third font, the mark's -
	 * then the text at 138.53; another's is {@code 1 0 0 1 40.824 665.47 Tm [( )] TJ}
	 * between {@code 1.1} and {@code S}.  Because the glyph draws no ink,
	 * {@code mutool draw -F trace} does not list it.
	 *
	 * <p>docx4j lays the label out as an {@code fo:list-item-label} beside an
	 * {@code fo:list-item-body} and wrote nothing between them, so the same headings copied
	 * out as {@code 1.1Text}, run together, where Word's copy as {@code 1.1 Text}.  This
	 * writes the space Word writes.  The {@code styles-numpr-ilvl-only} golden probe carries Word's own
	 * answer: its item extracted as {@code 1.1.(b) L, direct w:numPr of w:ilvl 1 only}
	 * where Word's golden reads {@code 1.1. (b) L, ...}, and it goes from 50% to 100%
	 * line parity.  847 lines over the three real-document corpora differ from Word's by
	 * that one space (CR-001 batch 45, ledger5 section 1f).
	 *
	 * <p>The space is appended to the label's line area with the gap's own width, so no
	 * glyph moves: the body block is positioned from {@code body-start()}, not from the
	 * label's width.
	 *
	 * <p>On by default; docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.labelSuffixSpace=false leaves the gap empty.
	 *
	 * @since 17.2.0
	 */
	public static final String LABEL_SUFFIX_SPACE
			= "docx4j.convert.out.fo.wordLayout.labelSuffixSpace";

	public static boolean labelSuffixSpace() {
		String v = System.getProperty(LABEL_SUFFIX_SPACE);
		if (v == null) {
			return Docx4jProperties.getProperty(LABEL_SUFFIX_SPACE, true);
		}
		return Boolean.parseBoolean(v.trim());
	}

	/**
	 * Whether a word too long for a line of its own is broken inside it, at the last
	 * character that fits - Word's last resort, and the only way such a word does not
	 * run off the page.  UAX #14, which FOP follows, offers no break inside a word like
	 * {@code KONS_ADATOK_SZERZODO_ADATAI_TERM_SZEMELY_LAKCIM_VAROS}, so FOP paints the
	 * whole of it: measured over the three corpora, 1959 lines are painted outside their
	 * page in 73 documents against Word's 207 in 20, and Word's are deliberate overhangs.
	 *
	 * <p>Measured on a corpus golden (an insurance template of long placeholder tokens in
	 * a 279pt cell): Word moves such a word to a line of its own first - a preceding line
	 * with 85pt of slack is left short rather than filled with the word's head - and then
	 * breaks it wherever the measure falls, mid-token and with no hyphen
	 * ({@code ...THEN(m} / {@code egegyezik}).
	 *
	 * <p>On by default; docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.emergencyBreak=false turns it off.
	 *
	 * @since 17.1.0
	 */
	public static final String EMERGENCY_BREAK
			= "docx4j.convert.out.fo.wordLayout.emergencyBreak";

	public static boolean emergencyBreak() {
		String v = System.getProperty(EMERGENCY_BREAK);
		if (v == null) {
			return Docx4jProperties.getProperty(EMERGENCY_BREAK, true);
		}
		return Boolean.parseBoolean(v.trim());
	}

	/**
	 * How far past the measure, in points, a word may run before it is broken rather
	 * than left to overflow.
	 *
	 * <p>The rule has to be conservative, because a word which does not fit is often a
	 * measure <em>we</em> got wrong rather than a word Word breaks, and breaking it then
	 * hides the real defect and costs a line.  See
	 * {@code WordLineLayoutManager.overrunTolerance} for what was measured at each value.
	 *
	 * <p>docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.emergencyBreakTolerance sets it.
	 *
	 * @since 17.2.0
	 */
	public static final String EMERGENCY_BREAK_TOLERANCE
			= "docx4j.convert.out.fo.wordLayout.emergencyBreakTolerance";

	public static double emergencyBreakTolerance(double dflt) {
		Double v = doubleProperty(EMERGENCY_BREAK_TOLERANCE);
		return v == null ? dflt : v.doubleValue();
	}

	/**
	 * The same inside a table cell, in points: how far past the cell's measure a word may
	 * run before it is broken.  Word breaks a word as soon as it exceeds the cell it is in
	 * - measured, a 21.55pt column breaks {@code Categorizador/Período} down 15 lines of
	 * one or two characters - so the default is one twip (0.05pt), Word's own unit of
	 * layout, rather than the inch body text gets.  Since 17.2.0 the body's tolerance is
	 * the same twip (CR-001 batch 47 item 4), so this property differs from
	 * {@link #EMERGENCY_BREAK_TOLERANCE} only where one of the two is set.
	 *
	 * <p>A workaround for FOP, which has no intra-word break at all (docx4j's own line
	 * manager splits the word, see {@code WordLineLayoutManager.emergencyBreaks}); it
	 * goes when FOP grows one.  72 breaks in cells as sparingly as in body text, which is
	 * 17.1.0's behaviour.
	 *
	 * <p>docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.cellEmergencyBreakTolerance sets it.
	 *
	 * @since 17.2.0
	 */
	public static final String CELL_EMERGENCY_BREAK_TOLERANCE
			= "docx4j.convert.out.fo.wordLayout.cellEmergencyBreakTolerance";

	public static double cellEmergencyBreakTolerance(double dflt) {
		Double v = doubleProperty(CELL_EMERGENCY_BREAK_TOLERANCE);
		return v == null ? dflt : v.doubleValue();
	}

	/**
	 * The cell tolerance as a fraction of the cell's measure, the larger of it and
	 * {@link #CELL_EMERGENCY_BREAK_TOLERANCE} applying.  Written for the hypothesis that
	 * a word within a couple of per cent of its column is inside our own measurement
	 * error (substitute fonts, the column sizer against FOP); measured at 0.02 over the
	 * three corpora it recovers no page count the twip loses, because the words those
	 * documents break are 5 to 60 points over their columns, not a few per cent
	 * (word-layout-rules.md &#xa7;6.11).  Kept at 0 so the measurement can be repeated.
	 *
	 * <p>docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.cellEmergencyBreakToleranceRatio sets it.
	 *
	 * @since 17.2.0
	 */
	public static final String CELL_EMERGENCY_BREAK_TOLERANCE_RATIO
			= "docx4j.convert.out.fo.wordLayout.cellEmergencyBreakToleranceRatio";

	public static double cellEmergencyBreakToleranceRatio(double dflt) {
		Double v = doubleProperty(CELL_EMERGENCY_BREAK_TOLERANCE_RATIO);
		return v == null ? dflt : v.doubleValue();
	}

	/**
	 * The text FOP measures an {@code fo:page-number-citation} as while the page it cites
	 * is still unknown - a page number cited <em>forward</em>, which is every entry of a
	 * table of contents.
	 *
	 * <p>FOP's own placeholder is {@code "MMM"}
	 * ({@code AbstractPageNumberCitationLayoutManager.determineCitationString}), three
	 * capital Ms, and a page number is digits: measured in Times 12pt, {@code "MMM"} is
	 * 32.0pt where {@code "23"} is 12.0pt and {@code "133"} 18.0pt.  The difference is
	 * charged to the line while it is being broken, so a word which fits the measure can
	 * be pushed onto the next line by a page number that is 20pt narrower than the space
	 * reserved for it.  The default keeps FOP's three characters and makes them digits.
	 *
	 * <p>The width is corrected when the citation resolves
	 * ({@code UnresolvedPageNumber.resolveIDRef}, and
	 * {@code WordLineLayoutManager.TabPageNumberWidth} for the tab that aligns it), so
	 * the placeholder decides only where the line breaks.  Set it to {@code MMM} for
	 * FOP's own behaviour.
	 *
	 * <p>docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.pageNumberPlaceholder sets it.
	 *
	 * @since 17.2.0
	 */
	public static final String PAGE_NUMBER_PLACEHOLDER
			= "docx4j.convert.out.fo.wordLayout.pageNumberPlaceholder";

	public static String pageNumberPlaceholder(String dflt) {
		String v = System.getProperty(PAGE_NUMBER_PLACEHOLDER);
		if (v == null) v = Docx4jProperties.getProperty(PAGE_NUMBER_PLACEHOLDER);
		return v == null ? dflt : v.trim();
	}

	/**
	 * Whether the line manager adds the break opportunity FOP lacks at the seam of two
	 * runs - {@code foo-} in one {@code fo:inline} and {@code bar} in the next - where
	 * UAX #14 and Word's rules allow one between those two characters
	 * ({@code WordBreakOpportunities.breakAtSeam}; word-layout-rules.md &#xa7;10).
	 *
	 * <p>On by default; docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.seamBreak=false turns it off.
	 *
	 * @since 17.2.0
	 */
	public static final String SEAM_BREAK = "docx4j.convert.out.fo.wordLayout.seamBreak";

	public static boolean seamBreak() {
		String v = System.getProperty(SEAM_BREAK);
		if (v == null) {
			return Docx4jProperties.getProperty(SEAM_BREAK, true);
		}
		return Boolean.parseBoolean(v.trim());
	}

	/**
	 * Whether Word's two corrections to UAX #14's pair table are applied: a break
	 * <b>after</b> a hyphen followed by digits, which rule LB25 ({@code HY x NU})
	 * forbids and Word takes, and <b>no</b> break between a letter and a per-cent sign,
	 * which FOP's pre-Unicode-8 table allows and Word does not
	 * ({@code WordBreakOpportunities}; word-layout-rules.md &#xa7;4.3).
	 *
	 * <p>On by default; docx4j property or system property
	 * docx4j.convert.out.fo.wordLayout.breakOpportunities=false turns both off.</p>
	 *
	 * @since 17.2.0
	 */
	public static final String BREAK_OPPORTUNITIES
			= "docx4j.convert.out.fo.wordLayout.breakOpportunities";

	public static boolean breakOpportunities() {
		String v = System.getProperty(BREAK_OPPORTUNITIES);
		if (v == null) {
			return Docx4jProperties.getProperty(BREAK_OPPORTUNITIES, true);
		}
		return Boolean.parseBoolean(v.trim());
	}

	private static Double doubleProperty(String name) {
		String v = System.getProperty(name);
		if (v == null) v = Docx4jProperties.getProperty(name);
		if (v == null) return null;
		try {
			return Double.valueOf(v.trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** The value the caller set, or null: an explicit setting applies to every document,
	 *  where the default is capped by the document's own docx4j:space-shrink. */
	public static Double configuredMaxSpaceShrink() {
		return doubleProperty(MAX_SPACE_SHRINK);
	}

	/** The namespace of the attributes the renderer's Word layout reads, when Word layout is on and the renderer
	 *  carries it (otherwise docx4j leaves them out: FOP rejects a namespace no ElementMapping registers). */
	@Override
	public String extensionNamespace() {
		return Docx4jProperties.getProperty(PROPERTY, true) && FopCapabilities.has(FopCapabilities.Capability.WORD_LAYOUT)
				? WordLayoutElementMapping.URI : null;
	}

	private static final AtomicBoolean WARNED = new AtomicBoolean();

	@Override
	public void customize(FopFactoryBuilder builder, FOSettings settings) {
		if (!Docx4jProperties.getProperty(PROPERTY, true)) {
			log.debug("Word layout disabled by " + PROPERTY);
			return;
		}
		if (!FopCapabilities.has(FopCapabilities.Capability.WORD_LAYOUT)) {
			if (WARNED.compareAndSet(false, true)) {
				log.warn("Word layout (" + PROPERTY + ") needs the docx4j FO renderer (org.docx4j:docx4j-fo-renderer),"
						+ " which carries it; " + FopCapabilities.get().getVersion() + " lays the PDF out as plain FOP"
						+ " does: its own line breaking, line placement, list items, tabs and leaders");
			}
			return;
		}
		try {
			// by reflection: docx4j-export-fo also compiles against Apache FOP (CR-071 D3)
			builder.getClass().getMethod("setWordLayout", Map.class).invoke(builder, settings());
			builder.getClass().getMethod("setWordLayoutFontMetrics", BiFunction.class).invoke(builder, ASCENT_SHARE);
			log.debug("Word layout enabled");
		} catch (ReflectiveOperationException | RuntimeException e) {
			log.warn("The FO renderer advertises word-layout but its settings could not be passed (" + e
					+ "); the PDF is laid out as plain FOP lays it out");
		}
	}

	/**
	 * Every docx4j.convert.out.fo.wordLayout.* setting, by its full name, with the value docx4j resolves for it: the
	 * system property where one is set, else docx4j.properties'.  The renderer reads the ones its layout uses (23,
	 * fork CR-031), each absent one taking its default, and ignores the rest (those docx4j's FO writer reads).
	 */
	static Map<String, String> settings() {
		String prefix = PROPERTY + ".";
		Map<String, String> m = new TreeMap<>();
		java.util.Properties docx4j = Docx4jProperties.getProperties();
		for (String k : docx4j.stringPropertyNames()) {
			if (k.startsWith(prefix)) m.put(k, docx4j.getProperty(k));
		}
		for (String k : System.getProperties().stringPropertyNames()) {
			if (k.startsWith(prefix)) m.put(k, System.getProperty(k));
		}
		return m;
	}

	/**
	 * For the renderer's Word line ({@code setWordLayoutFontMetrics}): a run's share of its line's pitch above the
	 * baseline, {@code (winAscent + externalLeading) / lineHeightFactor()} of the document font's Word metrics
	 * (WordLineMetrics), given the run's document font ({@code docx4j:font}, may be null) and the full name of the
	 * physical font that renders it; null where those metrics are unknown or a fallback, and the renderer takes the
	 * block font's ratio.  The renderer keeps the rule for the block's own text.  The physical font is the document's
	 * where it embeds one of that name (ConversionFonts, 17.3.9; before, such a run took the block font's ratio).
	 */
	static final BiFunction<String, String, Double> ASCENT_SHARE = (documentFont, physicalFullName) -> {
		org.docx4j.fonts.PhysicalFont pf = org.docx4j.convert.out.fo.ConversionFonts.physicalFontNamed(physicalFullName);
		if (pf == null && documentFont == null) return null;
		org.docx4j.fonts.WordLineMetrics.Metrics m = org.docx4j.fonts.WordLineMetrics.get(documentFont, pf);
		return m != null && !m.fallback && m.lineHeightFactor() > 0
				? (m.winAscent + m.externalLeading) / m.lineHeightFactor() : null;
	};
}
