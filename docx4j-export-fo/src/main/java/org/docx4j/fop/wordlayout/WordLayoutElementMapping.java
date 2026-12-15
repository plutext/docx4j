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

/**
 * The attributes of docx4j's layout namespace, {@link #URI}, that docx4j-export-fo writes into the FO for the
 * renderer's Word layout to read: on fo:block,
 * <ul>
 * <li>{@code docx4j:line-box}: the height of the text box of each line (Word's
 * single-spacing pitch for the paragraph's font: ascent, descent and external
 * leading); the difference between the block's line-height and this is the
 * extra leading Word puts below the text, which is dropped at the bottom of a
 * page;</li>
 * <li>{@code docx4j:baseline}: where Word puts the baseline within that box
 * (ascent plus external leading for "auto" spacing);</li>
 * <li>{@code docx4j:line-rule}: auto, exact or atLeast (w:lineRule), which
 * decides where any difference between the block's line-height and the box
 * goes: below as droppable leading, above, or nowhere (clipped).</li>
 * </ul>
 * and on {@code fo:root}:
 * <ul>
 * <li>{@code docx4j:space-shrink}: how far the spaces of a justified line may be
 * compressed to pull a word in (see {@link #SPACE_SHRINK});</li>
 * <li>{@code docx4j:hyphenation-zone}, {@code docx4j:hyphen-limit} and
 * {@code docx4j:hyphenate-caps}: the document's hyphenation settings (see
 * {@link #HYPHENATION_ZONE}).</li>
 * </ul>
 *
 * <p>Until 17.3.6 this class was the FOP ElementMapping that registered the namespace, for docx4j's own copy of
 * FOP's layout managers.  Since then the docx4j FO renderer registers it, in its own
 * {@code org.apache.fop.layoutmgr.word.WordLayoutElementMapping} with these names (CR-071; a docx4j-export-fo-tests
 * test checks that the two lists agree), and docx4j writes the attributes only when the renderer carries Word
 * layout ({@link WordLayoutCustomizer#extensionNamespace()}).</p>
 *
 * @since 17.0.5
 */
public final class WordLayoutElementMapping {

	private WordLayoutElementMapping() {
	}


	public static final String URI = org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer.WORD_LAYOUT_NAMESPACE;

	public static final String LINE_BOX = "line-box";
	public static final String BASELINE = "baseline";
	/** auto | exact | atLeast: how the block's line-height relates to the box. */
	public static final String LINE_RULE = "line-rule";
	/** with line-rule auto: the paragraph's own multiple, its w:spacing w:line / 240 (1 where
	 *  the paragraph states none).  The ratio of the block's line-height to its line-box is
	 *  the same number only where both were computed from one run at one size; a block sized
	 *  from a sub- or superscript run had 15.44pt over a box at 65% of the size, a 1.77
	 *  multiple for a 1.15 paragraph.  A renderer that reads this takes each run's box at its
	 *  own declared size times this.  @since 17.3.9 */
	public static final String LINE_MULTIPLE = "line-multiple";
	/** on a list item's first block: the label's natural ascent, part of its first line */
	public static final String LABEL_ASCENT = "label-ascent";
	/** on a list item's <b>label</b> block: the {@code w:suff} separator the level puts
	 *  between the number and the text - "tab" or "space".  Absent for "nothing", and
	 *  absent from a list block docx4j did not write for a numbered paragraph.  Word
	 *  writes that separator as one space glyph in the PDF's text layer;
	 *  the renderer's list item manager puts it in ours.  @since 17.2.0 */
	public static final String LABEL_SUFFIX = "label-suffix";
	/** on a small-caps span: the fraction of the run's size its glyphs are drawn at.
	 *  Word scales a small-caps run's glyphs, not its line, so the line is sized from the
	 *  declared size; without this FOP takes a line's ascent from the 80% inline where
	 *  that inline is a block's only content.  @since 17.1.0 */
	public static final String SMALL_CAPS = "small-caps";
	/** on fo:root: how far this document's Word engine may compress the spaces of a
	 *  justified line to pull a word in, as a fraction of their natural width.  Word
	 *  only does that from compatibility mode 15 (the Word 2013 layout engine); for
	 *  an older document docx4j writes 0.  @since 17.0.5 */
	public static final String SPACE_SHRINK = "space-shrink";
	/** on fo:root: "true" below compatibility mode 15, where Word honours a custom left tab stop past a
	 *  cell's edge and does not break the line there.  @since 17.3.6 */
	public static final String TAB_PAST_CELL = "tab-past-cell";

	/** on fo:root: w:hyphenationZone in twips - the largest gap this document's Word
	 *  engine tolerates at the end of a line before it hyphenates the next word.
	 *  @since 17.1.0 */
	public static final String HYPHENATION_ZONE = "hyphenation-zone";
	/** on fo:root: w:consecutiveHyphenLimit - how many lines in a row may end in a
	 *  hyphen.  Absent, or 0, means no limit.  @since 17.1.0 */
	public static final String HYPHEN_LIMIT = "hyphen-limit";
	/** on fo:root: "false" for w:doNotHyphenateCaps - a word in all capitals is not
	 *  hyphenated.  @since 17.1.0 */
	public static final String HYPHENATE_CAPS = "hyphenate-caps";

	/** on fo:root: "true" for w:compat/w:noTabHangInd - a hanging indent makes no
	 *  implicit tab stop at the paragraph's left indent.  Off in every compatibility
	 *  mode, so it is written only for a document which states the flag.  @since 17.1.0 */
	public static final String NO_TAB_HANG_IND = "no-tab-hang-ind";
	/** on a justified paragraph's fo:block: the line that ends at each of its soft returns
	 *  is justified, as Word justifies it unless w:compat/w:doNotExpandShiftReturn is set.
	 *  @since 17.1.0 */
	public static final String JUSTIFY_SOFT_RETURN = "justify-soft-return";

	/** on an fo:leader: it stands in for a w:tab, and the renderer's line manager
	 *  gives it the width from the x it starts at to the tab stop it reaches. */
	public static final String TAB = "tab";
	/** on the <b>stretching</b> fo:leader of a table-of-contents entry: it came from a
	 *  {@code w:tab} with a {@code w:leader}, so the renderer's line manager puts its
	 *  characters on Word's grid - but it is not laid out against the stops and gets no
	 *  width from the line manager, which is why it is not {@link #TAB}.  The value is
	 *  the {@code w:leader} kind.  @since 17.2.0 */
	public static final String TOC_LEADER = "toc-leader";
	/** on an fo:page-number-citation: the shape of the number Word last wrote there,
	 *  which the renderer's page-number-citation manager measures the citation by while its
	 *  page is unknown.  @since 17.3.1 */
	public static final String PLACEHOLDER = "placeholder";
	/** on a paragraph's fo:block: its custom tab stops, "pos:align:leader;..." in
	 *  twips from the left margin (w:val="clear" stops included: they clear the
	 *  default stops before them). */
	public static final String TABS = "tabs";
	/** with {@link #TABS}: the default tab interval in twips (w:defaultTabStop). */
	public static final String TAB_DEFAULT = "tab-default";
	/** with {@link #TABS}: "left:firstLineOffset" in twips, the paragraph's indents,
	 *  which put the stops and the running x in one frame. */
	public static final String TAB_IND = "tab-ind";

	// docx4j-fo-renderer 2.12-docx4j.2's (17.3.7)

	/** on a run's fo:inline: the id of the run's text effects, which docx4j's painter draws (fop/CR-043,
	 *  TextEffectsFo).  @since 17.3.7 */
	public static final String TEXT_EFFECT = "text-effect";
	/** on a run's fo:inline, in Word mode: the room the run's effects take beyond its box, "above below" in points (one
	 *  value for both), added to the run's ascent and descent (fop/CR-043).  @since 17.3.7 */
	public static final String EFFECT_ROOM = "effect-room";
	/** set by the renderer, on the intermediate format's text element: the text drawn invisibly, a text-effect painter
	 *  having drawn its glyphs (fop/CR-043).  @since 17.3.7 */
	public static final String INVISIBLE = "invisible";
	/** set by the renderer, on a text area: the run's box as Word mode measures it, "ascent descent" in millipoints,
	 *  for the text-effect painter's frame (fop/CR-043).  @since 17.3.7 */
	public static final String SPAN_BOX = "span-box";
	/** set by the renderer, on a text area: the width of the space suppressed after it at its line's break, in
	 *  millipoints, for the text-effect painter's frame (fop/CR-043).  @since 17.3.7 */
	public static final String TRAILING_SPACE = "trailing-space";
	/** on a fixed fo:block-container placed against the margin: "top", "center" or "bottom", the edge of the margin box
	 *  its written place was aligned to, which moves with that edge of the body as laid out (fop/CR-045).
	 *  @since 17.3.7 */
	public static final String MARGIN_Y = "margin-y";
	/** with {@link #MARGIN_Y}: "top bottom", the margin box the container's written place was aligned to, in points
	 *  from the page's top (fop/CR-045).  @since 17.3.7 */
	public static final String MARGIN_BOX = "margin-box";
	/** on a positioned fo:block-container with fox:wrap: "word", a drawing whose band the renderer places as Word does
	 *  (hook anchored-drawing-band, fop/CR-050; WordLayoutFixups.markAnchoredBand).  @since 17.3.7 */
	public static final String ANCHORED_BAND = "anchored-band";
	/** with {@link #ANCHORED_BAND}, on an absolute container: the drawing's stated effect extent above its box, which
	 *  its top less this length is kept at or below the flow's top by (fop/CR-050).  @since 17.3.7 */
	public static final String TOP_CLAMP = "top-clamp";
	/** with {@link #ANCHORED_BAND}: "0" where the drawing may not overlap another, Word's allowOverlap="0"
	 *  (fop/CR-050 section 16).  @since 17.3.7 */
	public static final String ALLOW_OVERLAP = "allow-overlap";
	/** on the root: Word's WordPerfect justification below mode 15, a justified line's last word kept by squeezing
	 *  letters as well as spaces (fop/CR-071).  @since 17.3.9 */
	public static final String WP_JUSTIFICATION = "wp-justification";
	/** on a row that may not split and is taller than the page: set whole on a fresh page, running past its foot,
	 *  as Word does below mode 15 (fop/CR-075).  @since 17.3.9 */
	public static final String KEPT_ROW_OVERFLOW = "kept-row-overflow";
	/** on the root: a page's last line above its footnotes fitted by its whole height in mode 15 (fop/CR-078).
	 *  @since 17.3.9 */
	public static final String FOOTNOTE_LINE_LEADING = "footnote-line-leading";
	/** on a simple-page-master: the markup page's transform, "k tx ty" (fop/CR-082; docx4j CR-100).  @since 17.3.9 */
	public static final String PAINT_TRANSFORM = "paint-transform";
	/** on a simple-page-master: the markup pane's rectangle, "x y w h" in page units (fop/CR-082; docx4j CR-100).
	 *  @since 17.3.9 */
	public static final String MARKUP_PANE = "markup-pane";
	/** on an fo:wrapper or block: "true" or "lines", a place the anchor listener is told of (fop/CR-082, CR-088).
	 *  @since 17.3.9 */
	public static final String ANCHOR = "anchor";
	/** on a simple-page-master: the grid the page is painted on, "0.24pt" (fop/CR-085).  @since 17.3.9 */
	public static final String PAINT_GRID = "paint-grid";
	/** on an inline or block: a tracked change whose lines take a change bar (fop/CR-088; docx4j CR-100 phase 7).
	 *  @since 17.3.9 */
	public static final String CHANGE = "change";
	/** with {@link #CHANGE}: the change's mark, as the listener reports it (fop/CR-088).  @since 17.3.9 */
	public static final String CHANGE_MARK = "change-mark";
	/** on the root: "font", underlines and line-throughs placed and weighted from the font (fop/CR-088).
	 *  @since 17.3.9 */
	public static final String DECORATION_RULES = "decoration-rules";
	/** on an inline: "double", a double underline or line-through (fop/CR-088).  @since 17.3.9 */
	public static final String TEXT_DECORATION_STYLE = "text-decoration-style";
	/** on the root: the device's dot a tab leader steps on, or "none" (fop/CR-089).  @since 17.3.9 */
	public static final String LEADER_GRID = "leader-grid";

	// docx4j-fo-renderer 2.12-docx4j.5's

	/** with {@link #ANCHORED_BAND}, on an absolute container: "body" or "paper", the foot a drawing placed from its
	 *  paragraph is moved up to end on where it would pass it, Word's rule in mode 15 and in modes 12 and 14
	 *  (fop/CR-100; WordLayoutFixups.markKeepOnPage).  @since 17.3.9 */
	public static final String KEEP_ON_PAGE = "keep-on-page";
}
