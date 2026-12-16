/*
 * Copyright 2026, Plutext Pty Ltd.
 *
 * This file is part of docx4j.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.docx4j.convert.out.fo;

import java.io.IOException;
import java.net.URL;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which FO renderer is on the classpath, probed once per JVM: Apache FOP 2.12, or the
 * docx4j FO renderer ({@code org.docx4j:docx4j-fo-renderer}, an upstream-tracking fork of
 * it with hooks docx4j's Word-layout rules can use), and which of those hooks it carries.
 *
 * <p>Both are supported. Every rule that needs a hook asks {@link #has(Capability)} and
 * falls back (to today's reflective path where one exists, or to not applying the rule)
 * when the hook is absent, so on Apache FOP the exporter behaves as it did before the
 * fork. One line is logged at INFO the first time the probe runs, naming the renderer,
 * its version and its hooks, so a support question can start from it.</p>
 *
 * <p>Two hazards are checked at the same time, neither of which was detected before:
 * two copies of FOP on the classpath (the fork keeps Apache's packages, so the copies
 * shadow each other and classpath order decides which wins - a warning names both), and
 * a FOP of another line than the one docx4j-export-fo was built for (its layout managers
 * subclass 2.12 internals - a warning gives both versions).</p>
 *
 * <p>Design: docx4j CR-020. The fork's marker is {@code org.apache.fop.docx4j.Docx4jFop},
 * read reflectively so that this module compiles against Apache FOP.</p>
 *
 * @since 17.2.0
 */
public final class FopCapabilities {

	private static final Logger log = LoggerFactory.getLogger(FopCapabilities.class);

	/** The Apache FOP line this module is built and tested against: 2.12 from 17.3.6, 2.11 before. */
	public static final String BUILT_FOR_LINE = "2.12";

	/** The fork's marker class; its {@code version()} and {@code capabilities()} statics are the contract. */
	static final String MARKER_CLASS = "org.apache.fop.docx4j.Docx4jFop";

	/**
	 * The hooks a rule can ask for. Each constant names one hook the docx4j FO renderer
	 * carries, by the string the fork publishes it under; one constant per hook, and a
	 * constant is never removed while the hook exists (CR-020 phase 1).
	 */
	public enum Capability {
		/** {@code LineBreakUtils.setLineBreakPairProperty}: Word's break after a hyphen before digits without a
		 *  reflective write to a private static table (Enterprise CR-001 §6.6 item 29). */
		PAIR_TABLE("pair-table"),
		/** A placed leader's unit and the leaf manager's area and width, for the leader grid (item 27). */
		LEADER_PLACEMENT("leader-placement"),
		/** What the Word line, text and list managers read of FOP's managers and positions. */
		INLINE_ACCESS("inline-access"),
		/** The subsetter's empty-last-glyph fix is in the renderer, so the font padding workaround is off (item 23). */
		GLYF_EMPTY_GLYPH("glyf-empty-glyph"),
		/** {@code fox:gsub-features}, an inherited delta over the GSUB features FOP's script processor
		 *  applies (fork CR-001), so Word's w14:ligatures reaches every font and script rather than
		 *  only the Latin text of a TrueType font with the +noliga twin.  @since 17.3.0 */
		GSUB_FEATURES("gsub-features"),
		/** The lookup fallback (script, language) to (script, dflt) to (DFLT, dflt), with the FO's
		 *  language mapped to its OpenType tag, so a font's own script table is reached whenever a
		 *  language is set (fork CR-003; 2.11-docx4j.2).  @since 17.3.0 */
		LOOKUP_FALLBACK("lookup-fallback"),
		/** A declaration's {@code kerning="false"} drops {@code kern} from GPOS as well as the legacy
		 *  table, so a plain run on the CID declaration is unkerned as Word's is (fork CR-003).  @since 17.3.0 */
		KERNING_FLAG("kerning-flag"),
		/** A glyph two code points share (a Kangxi radical and its ideograph) publishes to ToUnicode the
		 *  character the document wrote (fork CR-006), so cjkAdvancedFeatures may default on and
		 *  mustNotUseOpenTypeLayout go, once that flip is gated (CR-020).  @since 17.3.0 */
		SHARED_GLYPH_TOUNICODE("shared-glyph-tounicode"),
		/** {@code area.inline.Leader.setRuleStyle(int)}, which Apache's FOP-3325 replaced with
		 *  {@code setRuleStyle(BorderStyle)}; the fork keeps the int form (fork CR-009), so a rule
		 *  leader is styled by a direct call there.  @since 17.3.1 */
		RULE_STYLE_INT("rule-style-int"),
		/** On the complex-script path ({@code GlyphMapping.processWordMapping}) a word's counted letter
		 *  spaces are in its width, as on the plain path (fork CR-010; upstream FOP-2349).  Without it,
		 *  a FOP carrying FOP-2722 counts them and leaves them out.  @since 17.3.1 */
		LETTER_SPACE_WIDTH("letter-space-width"),
		/** {@code FOUserAgent.setPageNumberZeroAllowed}: with it on, {@code initial-page-number="0"}
		 *  is honoured (FOP makes it 1, as XSL 1.1 allows) and a page numbered 0 gets a PDF page
		 *  label, so Word's {@code w:pgNumType w:start="0"} numbers its section from 0 (fork CR-012;
		 *  Enterprise CR-001 §6.6 item 38).  @since 17.3.1 */
		PAGE_NUMBER_ZERO("page-number-zero"),
		/** {@code fox:continuation-display-align} on fo:table-cell: the display-align of a cell's
		 *  later parts, where the cell is broken across pages, so that they can be laid out from
		 *  the top as Word lays them out whatever the cell's w:vAlign (fork CR-013; Enterprise
		 *  CR-001 §6.6 item 39).  @since 17.3.1 */
		CONTINUATION_DISPLAY_ALIGN("continuation-display-align"),
		/** A font declaration's {@code <to-unicode code-point=".." unicode=".."/>} entries are the
		 *  ToUnicode text of those code points (fork CR-014), so a symbol font drawn in the real
		 *  symbol-encoded face copies out of the PDF as Unicode rather than U+F0xx.  Nothing asks
		 *  for it: FopConfigUtil writes the entries whatever the renderer, Apache FOP passing over
		 *  them.  @since 17.3.1 */
		TO_UNICODE_MAP("to-unicode-map"),
		/** {@code fox:page-sequence-master-reference} on a block-level FO in the main flow: pages
		 *  whose first line lies at or after it take their masters from the page-sequence-master it
		 *  names (fork CR-017), so the parts of a merged run of continuous sections each get the
		 *  vertical margins of the section owning a page's first line, as Word gives them (docx4j
		 *  CR-031 phase 2).  @since 17.3.1 */
		PAGE_MASTER_BY_CONTENT("page-master-by-content"),
		/** {@code fox:page-number-restart} (and {@code fox:page-number-restart-parity="keep"}) on a
		 *  marked FO: the part restarts its page numbers as Word restarts a continuous section's -
		 *  the page it starts on prints its owner's number, and with odd and even headers the count
		 *  moves to the next page where the start number's parity is not that page's (fork
		 *  CR-017.2; docx4j CR-031 phase 3, probes P3, P6, P7).  @since 17.3.1 */
		PAGE_NUMBER_RESTART("page-number-restart"),
		/** {@code fox:extent="measured"} on fo:region-before and fo:region-after: the region as tall
		 *  as its static content laid out at its width, per page-sequence and master, and the
		 *  region-body's margin on that side the larger of its stated margin and that height (fork
		 *  CR-018), so the header and footer extent pre-pass is not needed (docx4j CR-031 phase 5).
		 *  @since 17.3.1 */
		MEASURED_REGION_EXTENTS("measured-region-extents"),
		/** {@code simulate-style} per face (fork CR-021; Enterprise CR-001 §6.6 item 46): an italic
		 *  triplet is sheared only where the face's italic angle is 0, a bold one stroked only where its
		 *  weight class is below 700, the stroke 1/35 em - as Word draws synthetic styles.  docx4j-core's
		 *  {@code FopConfigUtil.boldItalicOnItalicFace} asks the marker for it directly.  @since 17.3.1 */
		SIMULATE_STYLE_PER_FACE("simulate-style-per-face"),
		/** Side floats with sound edges (fork CR-020; Enterprise CR-001 §6.6 items 44 and 45): a float
		 *  ends at the break before the first line below its foot, keeps the space there, and never ends
		 *  inside a table.  The renderer that carries it (2.11-docx4j.5) also carries fop/CR-011's fix of
		 *  the {@code TraitSetter.setVisibility} NPE a float followed by a block inside an inline threw,
		 *  so docx4j no longer declines a floating table whose anchor paragraph holds a line break
		 *  ({@link WordLayoutFixups}; CR-032 phase 1).  @since 17.3.2 */
		SIDE_FLOAT_EDGES("side-float-edges"),
		/** {@code clear} honoured on a block-level FO after a side float (fork CR-022): a block,
		 *  block-container, table or list-block with {@code clear} naming the float's side starts at
		 *  the float's foot, full width, as a table after a wrapped text box does in Word.  docx4j
		 *  writes it on the table that follows a text-box band ({@link WordLayoutFixups}); without it
		 *  the band is withheld where a table follows.  @since 17.3.2 */
		CLEAR_AFTER_SIDE_FLOAT("clear-after-side-float"),
		/** {@code fox:float-offset} on {@code fo:float} (fork CR-023): the float is drawn that far below
		 *  the top of its anchor block, space-before included, and the lines above it keep the full
		 *  width - Word's text-anchored floating table at {@code tblpY} (probe table-floating; CR-032
		 *  phase 2).  docx4j writes {@code tblpY} as the offset instead of padding inside the float.
		 *  @since 17.3.2 */
		FLOAT_OFFSET("float-offset"),
		/** A line whose content does not fit beside a side float but would fit the column is set at
		 *  the float's foot with the rest of its paragraph (fork CR-023), where FOP overflowed it; so a
		 *  table floats on any room beside it, as Word floats it, not only on 2in (CR-032 phase 2).
		 *  @since 17.3.2 */
		FLOAT_OVERFLOW_BELOW("float-overflow-below"),
		/** {@code FOUserAgent.setRowFirstPartRoom}: with it on, a table row is started at a page's
		 *  foot only where its first line fits with the padding and border its cells give up at a
		 *  split (the first part is still drawn without them), as Word starts one: 11657's page 30
		 *  ends at row 53 where FOP had set row 54's first line in the room of its bottom margin
		 *  (fork CR-025; Enterprise CR-001 §6.6 item 48).  Off by default in the renderer: Apache's
		 *  own element-list test expects the old width.  @since 17.3.2 */
		ROW_FIRST_PART_ROOM("row-first-part-room"),
		/** {@code fox:column-widths} and {@code fox:column-gaps} on fo:region-body: each column laid
		 *  at its own width, across pages (fork CR-026; Enterprise CR-001 §6.6 item 49), where XSL-FO
		 *  gives every column one width.  docx4j writes a section's w:col widths on the region body
		 *  and no longer turns such a stretch into a one-row table (which cannot flow across pages).
		 *  @since 17.3.2 */
		COLUMN_WIDTHS("column-widths"),
		/** Columns of unequal width balanced before a {@code span="all"} block, by trial (fork CR-026
		 *  phase B); with it the region body takes a section's near-equal widths too (within 5%, Word's
		 *  rounding of equal columns), which without balancing cost 11126 a page: with it 11126 is at
		 *  1.0 (r27).  @since 17.3.2 */
		COLUMN_BALANCING("column-balancing"),
		/** {@code fox:wrap}, {@code fox:wrap-sides} and {@code fox:wrap-distances} on an absolutely
		 *  positioned block-container (fork CR-024 phase A): the lines of the page it lands on wrap
		 *  around its rectangle grown by the distances - narrowed beside it, on its wider side where
		 *  the side is "both", or set below it - including lines laid before its anchor on that page,
		 *  as Word wraps text round a page-anchored picture, text box, frame or table.  docx4j writes
		 *  them on the containers it positions against the page (CR-032 phase 5).  @since 17.3.3 */
		OBSTACLES_IN_THE_LINE("obstacles-in-the-line"),
		/** Word layout in the renderer's own layout managers (fork CR-031; docx4j CR-071): Word's greedy line
		 *  breaking, line placement, list items, citations, tabs and leaders, hyphenation zone and GDI
		 *  rounding, turned on by {@code FopFactoryBuilder.setWordLayout} with docx4j's settings
		 *  ({@link org.docx4j.fop.wordlayout.WordLayoutCustomizer}).  Without it (Apache FOP) docx4j lays out
		 *  as plain FOP does: docx4j's own copy of those managers is gone.  @since 17.3.6 */
		WORD_LAYOUT("word-layout"),
		/** A block-level FO whose width is fixed and wider than the room beside a side float starts at
		 *  the float's foot, full width (fork CR-031 §11, r56/r57; CR-024 §11.20's rule for obstacles
		 *  extended to floats), as Word sets a table that does not fit beside a floating table below it
		 *  (probe float-gap-tables).  With it docx4j floats a text-anchored table on any room beside it
		 *  ({@link TableWriter}, {@link WordLayoutFixups}).  @since 17.3.6 */
		WIDE_BLOCK_BELOW_FLOAT("wide-block-below-float"),
		/** A side float whose table crosses the page's foot splits as Word splits it: the rows that fit on
		 *  the anchor's page, whole parts after, the anchor beside the last part, a header row repeated
		 *  (fork CR-034, r60).  With it docx4j floats a table taller than a page under the wide-block rule
		 *  ({@link WordLayoutFixups}).  @since 17.3.6 */
		FLOAT_TABLE_SPLIT("float-table-split"),
		/** A block's first line takes its text-indent whatever block-containers, float wrappers or empty
		 *  blocks precede it in the block (fork CR-035, r62; Enterprise CR-001 &#xa7;6.6 item 53), as Word
		 *  draws a paragraph's first line after an anchored object.  With it docx4j leaves the indent on the
		 *  block ({@link WordLayoutFixups}: no leader for a first-line indent, no nested block for a hanging
		 *  one).  @since 17.3.6 */
		FIRST_LINE_INDENT_AFTER_BLOCK("first-line-indent-after-block"),
		/** {@code fox:x-reference="column"} on a positioned box: its x takes no float's intrusion (fork
		 *  CR-038).  Word keeps a box relative to the margin or the page where it is, and one relative to
		 *  the text from mode 15; below mode 15 that one moves with its line (probe vml-box-float-edge).
		 *  {@link WordLayoutFixups}.  @since 17.3.6 */
		BOX_X_FROM_COLUMN("box-x-from-column"),
		/** {@code fox:top-space} on a positioned box: the space-before its {@code top} steps back over,
		 *  given back where the block opens the column and FO kept less of it (fork CR-038; probe
		 *  vml-box-page-top).  {@link WordLayoutFixups}.  @since 17.3.6 */
		BOX_TOP_SPACE("box-top-space"),
		/** {@code docx4j:tab-past-cell} on fo:root: a tab reaching a custom left stop past its cell's edge
		 *  is honoured, as Word does below mode 15 (fork CR-038; probe tab-trailing-narrow-cell).
		 *  {@link WordLayoutFixups}.  @since 17.3.6 */
		TAB_PAST_CELL("tab-past-cell"),
		/** Lines in segments either side of an obstacle wrapped square on both sides (fork CR-024 phase B, r74;
		 *  Enterprise CR-001 &#xa7;6.6 items 10 and 63): the band's free segments, each at least 18pt on the
		 *  raw gap, Word mode's lines running in them (a word fitting none below the object, a first-line
		 *  indent to the first segment used, a line break to the next segment, tabs from the column), a
		 *  paragraph's fill and borders per segment.  With it docx4j writes a picture anchored in its
		 *  paragraph and wrapped square on both sides as such an obstacle, not a side float
		 *  ({@link WordLayoutFixups}).  @since 17.3.7 */
		LINE_SEGMENTS("line-segments"),
		/** {@code docx4j:tab="fixed"} on a leading tab's fixed leader (fork CR-024 section 13.9; Enterprise CR-001
		 *  &#xa7;6.6 item 10): its length as written, except on a line beside an obstacle, where Word measures the
		 *  tab from the margin and skips the stops under the object (round fop-cr024-bothsides-r4, docx4j
		 *  CR-080-notes/bothsides-findings.md &#xa7;6), and the renderer does so from the block's stops.  With it
		 *  docx4j marks such a leader ({@link XsltFOFunctions}); without it the leader is written as before, since
		 *  a renderer without the hook takes any mark for a tab it lays out itself.  @since 17.3.7 */
		FIXED_TAB_BESIDE_OBSTACLE("fixed-tab-beside-obstacle"),
		/** A body run's Word 2010 text effects (fork fop/CR-043; docx4j CR-083 phase 5): {@code docx4j:effect-room} on a
		 *  run's inline (an empty paragraph's block) as room in its Word line, {@code docx4j:text-effect} an id the
		 *  renderer hands to the painter docx4j sets on the {@code FOUserAgent}, which draws the run's pictures and, where
		 *  Word draws it as paths, its glyphs, the text then drawn invisibly ({@link TextEffectsFo}).  @since 17.3.7 */
		TEXT_EFFECTS("text-effects"),
		/** {@code docx4j:margin-y="top|center|bottom"} on a page-positioned container (fork fop/CR-045; docx4j CR-083
		 *  phase 4b): which edge of the margin box its written top was aligned to, and {@code docx4j:margin-box="top
		 *  bottom"}, that box (the stated margins, in pt from the page's top), which the renderer shifts the top by as far
		 *  as that edge of the page's body as laid out is from the box's (top: the header's overflow past the top
		 *  margin, bottom: the footer's past the bottom one, center: half the two). Word positions a shape relative to the
		 *  margin against the body as laid out (cr083-phase4b-margin, CR-083-notes/phase4-findings.md section 11).
		 *  Without it the top is the stated margins', as before.  @since 17.3.7 */
		MARGIN_Y("margin-y"),
		/** {@code fox:gsub-features} on SVG {@code text}, {@code tspan} or an ancestor, nearest wins, an empty value
		 *  ending the walk (fork fop/CR-047 part B): the FO hook's delta, for SVG text in a FOP font, so WordArt's text
		 *  takes its run's w14:ligatures as body text does ({@link FOShapes}).  The renderer that has it also has part A,
		 *  the two shipping in one change: SVG text after a ligature publishes its letters to ToUnicode, and so does the
		 *  FO text in the same font.  PDF and PostScript output only: the Java2D and AFP font wrappers drop the delta, as
		 *  they drop the FO hook's.  @since 17.3.7 */
		SVG_GSUB_FEATURES("svg-gsub-features"),
		/** {@code fox:wrap} (with {@code fox:wrap-sides} and {@code fox:wrap-distances}) on an absolutely positioned or
		 *  fixed block-container in the static content of a region with {@code fox:extent="measured"} (fork fop/CR-048):
		 *  the body keeps clear of the container's band where the band reaches the body's edge, the region keeping its
		 *  text's extent.  Word puts the body below a header's wrapped shape and above a footer's, its text where it
		 *  would be without it (docx4j CR-086 phase 4b, findings 13.2 to 13.4 and 15).  The fork doesn't count a
		 *  container in a table cell, one with {@code docx4j:margin-y}, or a square band leaving room beside it.  Without
		 *  it docx4j writes no marker there: on an older renderer {@code fox:wrap} in static content made the body's
		 *  lines obstacle-aware for the whole page-sequence and moved no edge ({@link WordLayoutFixups}).
		 *  @since 17.3.7 */
		REGION_WRAPPED_SHAPES("region-wrapped-shapes"),
		/** {@code docx4j:anchored-band="word"} on a positioned block-container with {@code fox:wrap} (fork fop/CR-050): a
		 *  drawing anchored in its paragraph is placed once, where its holder first lies, and drawn there; with
		 *  {@code docx4j:top-clamp} (its stated effect top) it is moved down until its top less that is at the body's top
		 *  as laid out; and every line its band meets goes below it (beside it, square), the page's first line and the
		 *  paragraphs before the anchor's too; a paragraph's marked drawings are placed in turn, in FO order. Word's rules
		 *  (CR-001 section 6.6 items 78 and 79; docx4j CR-082-notes/phase1-findings.md section 5, rounds anchor-top and
		 *  cr050-probes). Without it docx4j writes no marker, and such a drawing is placed as before.  @since 17.3.7 */
		ANCHORED_DRAWING_BAND("anchored-drawing-band"),
		/** {@code docx4j:wp-justification} on fo:root (fork fop/CR-071): for a document with
		 *  {@code w:compat/w:wpJustification} below mode 15, a justified line keeps a word that overflows it by up to
		 *  the attribute's allowance (a length, or a percentage of the line's width), with no compression-to-stretch
		 *  test and no space-shrink cap, the excess taken from the word spaces and then the letter spacing (CR-001
		 *  section 6.6 item 104; docx4j probes wp-justification-*).  Without it docx4j writes no attribute, and such a
		 *  line is laid out as any mode-14 line.  @since 17.3.9 */
		WP_JUSTIFICATION("wp-justification"),
		/** {@code docx4j:kept-row-overflow="true"} on fo:root (fork fop/CR-075), written below mode 15: Word's rule for
		 *  a w:cantSplit row taller than the page, which Word sets whole on a fresh page and runs past the paper's
		 *  edge, losing what falls beyond it (probe table-cantsplit-taller-than-page-compat14, gold-w7; mode 15
		 *  divides it).  The renderer follows it or divides the row as docx4j.convert.out.fo.wordLayout.contentLoss
		 *  says ("word", the default, or "keep"), logging either.  Modes 12 and below are not measured for this rule
		 *  (they matched mode 14 in every reading of gold-w6).  Without it docx4j writes no attribute, and such a row
		 *  divides.  @since 17.3.9 */
		KEPT_ROW_OVERFLOW("kept-row-overflow"),
		/** {@code docx4j:footnote-line-leading="true"} on fo:root (fork fop/CR-078), written from mode 15: above a
		 *  footnote area the page's last body line is fitted by its whole height, the leading its line spacing adds
		 *  below the text counted, where below mode 15 Word fits it by its text (bridge rounds gold-f4, gold-w14 and
		 *  gold-w18, CR-001 section 6.6 item 111).  Without it docx4j writes no attribute, and the line is fitted by
		 *  its text in every mode.  @since 17.3.9 */
		FOOTNOTE_LINE_LEADING("footnote-line-leading"),
		/** {@code docx4j:paint-transform} and {@code docx4j:markup-pane} on a simple-page-master: the page's content
		 *  painted scaled, and Word's markup pane drawn beside it (fork CR-082 drop 1; docx4j CR-100 D5, D9).
		 *  @since 17.3.9 */
		PAGE_PAINT_TRANSFORM("page-paint-transform"),
		/** {@code FOUserAgent.setAnchorListener}: each id's page and line reported while rendering (fork CR-082
		 *  drop 2; docx4j CR-100 D8).  @since 17.3.9 */
		ANCHOR_POSITIONS("anchor-positions"),
		/** {@code docx4j-overlay-<page index>} static content laid out and drawn on its page (fork CR-082 drop 2;
		 *  docx4j CR-100 D8).  @since 17.3.9 */
		PAGE_OVERLAYS("page-overlays"),
		/** {@code fox:wrap="square"} (with {@code fox:wrap-sides} and {@code fox:wrap-distances}) on an absolutely
		 *  positioned block-container in a zero-height holder which is the first child of a block in static content
		 *  (fork fop/CR-087): that block's lines are laid round the container, whose extent, where it states no width,
		 *  is its laid-out lines', and the region grows by the lines that adds.  Word lays a header's or footer's
		 *  paragraph round the text frame before it (docx4j CR-099 phase 6 step 2, round frshapes, fs06).  Without it
		 *  docx4j writes no marker there, and the frame lies over the paragraph's first line.  @since 17.3.9 */
		STATIC_CONTENT_WRAP("static-content-wrap"),
		/** {@code fox:wrap} (with {@code fox:wrap-sides} and {@code fox:wrap-distances}) on an absolutely positioned or
		 *  fixed block-container in static content whose band lies in the body's area (not yet in any fork drop; the
		 *  spec is fop/CR-048's design B): the container is an obstacle to the body's lines on every page made with
		 *  that static content, as the same container anchored in the body is on its page - the lines its band meets
		 *  set below it, or beside it where a square one leaves room.  Word treats a header's or footer's wrapped
		 *  shape so wherever it lies in the body's area (rounds regionshape rf06 and regionobst, 2026-12-14).  Without
		 *  it docx4j writes no marker there and the body's lines run under the shape.  @since 17.3.9 */
		REGION_SHAPE_OBSTACLES("region-shape-obstacles"),
		/** {@code docx4j:anchored-band="word"} with {@code fox:wrap="square"} (and its sides and distances) on a
		 *  header's or footer's positioned drawing (fork fop/CR-103 phase 2): absolute in a zero-height holder at its
		 *  paragraph's start, or, in a header, fixed on the page; the region's lines are laid round it as the body's are
		 *  round a body drawing, every paragraph its band meets, in one segment or two.  Word does so from mode 15
		 *  (rounds floats0 group 6, floats1 I and J, regionwrap1).  Without it docx4j writes no marker there, and the
		 *  region's lines run under a narrow square drawing.  @since 17.3.9 */
		REGION_LINES_WRAP("region-lines-wrap"),
		/** {@code docx4j:paint-grid} on a simple-page-master: the page painted on Word for Mac's 1/300in grid (text
		 *  sizes, baselines, rule and fill edges), the layout unchanged (fork fop/CR-085); written under the mac
		 *  target only.  @since 17.3.9 */
		PAINT_GRID("paint-grid"),
		/** The anchor listener told of lines: each line a {@code docx4j:change} inline (or block) is on, as
		 *  {@code change-line}, and each line of a block marked {@code docx4j:anchor="lines"}, wherever they are drawn,
		 *  a header's and a footer's on every page (fork fop/CR-088): Word's change bars with no marker in the text
		 *  (docx4j CR-100 phase 7).  @since 17.3.9 */
		ANCHOR_LINES("anchor-lines"),
		/** {@code docx4j:decoration-rules="font"} on the root: underlines and line-throughs where the font puts them
		 *  and as thick, as Word draws them; {@code docx4j:text-decoration-style="double"} on an inline: two rules
		 *  (fork fop/CR-088; docx4j CR-100 phase 7).  @since 17.3.9 */
		DECORATION_RULES("decoration-rules"),
		/** {@code docx4j:leader-grid} on the root: the device's dot a tab leader's characters are sized and stepped
		 *  on (0.24pt, 0.12pt), or {@code none} for Word for Mac's, which steps the stated size's advance (fork
		 *  fop/CR-089; {@link LeaderGrid}).  Without it the renderer steps on its own 1/300 inch grid.
		 *  @since 17.3.9 */
		LEADER_GRID("leader-grid"),
		/** A justified line corrected by its glyphs' exact advances, which docx4j's font gives
		 *  ({@code org.apache.fop.fonts.ExactAdvances}, {@code WordWidthsLazyFont.getExactWidth}): the line takes the
		 *  next word iff its spaces need at most 25% exactly, as Word does (fork fop/CR-090).  docx4j writes nothing
		 *  for it; the renderer asks the font.  @since 17.3.9 */
		EXACT_ADVANCES("exact-advances"),
		/** {@code docx4j:keep-on-page} on an absolute block-container marked {@code docx4j:anchored-band="word"} (fork
		 *  fop/CR-100, serving fop/CR-096 phase 1): a wrapped drawing placed from its paragraph whose foot would pass
		 *  the page's is moved up to end on it, its anchor staying on its page unless the anchor's own line falls in
		 *  the moved band: {@code body}, the body's foot, Word's rule in mode 15; {@code paper}, the paper's edge, its
		 *  rule in modes 12 and 14, where a box past the body's foot but short of the paper stays, drawn across the
		 *  foot (rounds floats0, floats1 and phase1, Word for Windows and Word for Mac alike:
		 *  {@code docx4j-layout-fidelity/tools/word_float_probes.py}).  With it docx4j also writes a wide wrapped box
		 *  at a paragraph offset as such an obstacle, where it reserved the box's height in the flow
		 *  ({@link WordLayoutFixups#WIDE_BOX_AS_OBSTACLE}).  Without it docx4j writes no marker, and every box is
		 *  placed as before.  @since 17.3.9 */
		OBSTACLE_KEEP_ON_PAGE("obstacle-keep-on-page");

		private final String key;

		Capability(String key) {
			this.key = key;
		}

		/** The name the fork publishes this hook under. */
		public String key() {
			return key;
		}
	}

	private static volatile FopCapabilities instance;

	private final boolean docx4jRenderer;
	private final String version;
	private final String line;
	private final Set<String> capabilities;
	private final List<String> warnings;
	private final String description;

	private FopCapabilities(boolean docx4jRenderer, String version, String line, Set<String> capabilities,
			List<String> warnings) {
		this.docx4jRenderer = docx4jRenderer;
		this.version = version;
		this.line = line;
		this.capabilities = Collections.unmodifiableSet(new LinkedHashSet<String>(capabilities));
		this.warnings = Collections.unmodifiableList(new ArrayList<String>(warnings));
		this.description = describe(docx4jRenderer, version, capabilities);
	}

	/** The probe's result, computed and logged on the first call. */
	public static FopCapabilities get() {
		FopCapabilities c = instance;
		if (c == null) {
			synchronized (FopCapabilities.class) {
				c = instance;
				if (c == null) {
					c = probe(FopCapabilities.class.getClassLoader());
					log.info(c.description);
					for (String w : c.warnings) {
						log.warn(w);
					}
					instance = c;
					// the parts of the conversion in docx4j-core ask by name (RendererHints)
					org.docx4j.convert.out.common.RendererHints.set(c.capabilities);
				}
			}
		}
		return c;
	}

	/** Whether the renderer carries the hook; the question every hook-dependent rule asks. */
	public static boolean has(Capability capability) {
		return get().capabilities.contains(capability.key());
	}

	/** Whether the renderer is the docx4j FO renderer rather than Apache FOP. */
	public boolean isDocx4jRenderer() {
		return docx4jRenderer;
	}

	/** The renderer's version as it reports it: {@code 2.12}, {@code 2.12-docx4j.1}, or {@code unknown}. */
	public String getVersion() {
		return version;
	}

	/** The Apache FOP line ({@code major.minor}) of the renderer, or {@code unknown}. */
	public String getLine() {
		return line;
	}

	/** The hook names the renderer published (empty on Apache FOP). */
	public Set<String> getCapabilities() {
		return capabilities;
	}

	/** The warnings the probe raised (two FOPs, another line); empty when all is well. */
	public List<String> getWarnings() {
		return warnings;
	}

	/** The one line logged at start-up, for a report to quote. */
	public String describe() {
		return description;
	}

	@Override
	public String toString() {
		return description;
	}

	// -----------------------------------------------------------------------------------

	/** The probe itself, package-private so a test can run it against a class loader of its own. */
	static FopCapabilities probe(ClassLoader loader) {
		return probe(loader, fopVersion());
	}

	/**
	 * The probe, given the version the loaded {@code org.apache.fop.Version} reports: the FOP whose
	 * layout managers will run. The marker class lives only in the docx4j FO renderer's jar, so with
	 * Apache FOP's jars ahead of it on the classpath the marker is still found while Apache's classes
	 * do the layout; its hooks would then be written into the FO and ignored (a page-anchored table's
	 * wrap, the measured region extents), which breaks the page. So the hooks are trusted only when
	 * the loaded version is the marker's.
	 */
	static FopCapabilities probe(ClassLoader loader, String loadedVersion) {
		List<String> warnings = new ArrayList<String>();

		String version = loadedVersion;
		String line = lineOf(version);

		boolean fork = false;
		String markerVersion = null;
		Set<String> caps = new LinkedHashSet<String>();
		try {
			Class<?> marker = Class.forName(MARKER_CLASS, true, loader);
			fork = true;
			Object v = marker.getMethod("version").invoke(null);
			if (v != null) {
				markerVersion = v.toString();
				version = markerVersion;
				line = lineOf(version);
			}
			Object c = marker.getMethod("capabilities").invoke(null);
			if (c instanceof Iterable) {
				for (Object o : (Iterable<?>) c) {
					if (o != null) caps.add(o.toString());
				}
			}
		} catch (ClassNotFoundException e) {
			// Apache FOP: no marker
		} catch (Throwable t) {
			// a marker that does not honour the contract is reported, not fatal
			warnings.add("FO renderer: the docx4j FO renderer's marker " + MARKER_CLASS
					+ " could not be read (" + t + "); its hooks are treated as absent");
		}

		List<String> copies = fopCopies(loader);
		if (fork && markerVersion != null && !"unknown".equals(loadedVersion) && !loadedVersion.equals(markerVersion)) {
			warnings.add("FO renderer: the docx4j FO renderer " + markerVersion + " is on the classpath, but the FOP whose"
					+ " classes load first is Apache FOP " + loadedVersion + (copies.size() > 1 ? " (" + copies + ")" : "")
					+ "; its layout managers ignore the renderer's hooks, so the hooks are treated as absent and the"
					+ " output is Apache FOP's. Remove org.apache.xmlgraphics:fop, fop-core, fop-events and fop-util"
					+ " (the docx4j FO renderer, org.docx4j:docx4j-fo-renderer, replaces them).");
			fork = false;
			caps.clear();
			version = loadedVersion;
			line = lineOf(version);
		}
		if (copies.size() > 1) {
			warnings.add("FO renderer: " + copies.size() + " copies of FOP are on the classpath; classpath order"
					+ " decides which one is used, and a class from the other can still be loaded. Remove one of: "
					+ copies + " (the docx4j FO renderer, org.docx4j:docx4j-fo-renderer, replaces"
					+ " org.apache.xmlgraphics:fop, fop-core, fop-events and fop-util).");
		}

		if (!"unknown".equals(line) && !BUILT_FOR_LINE.equals(line)) {
			warnings.add("FO renderer: docx4j-export-fo was built for the Apache FOP " + BUILT_FOR_LINE
					+ " line, but the renderer found is " + version + " (line " + line + "); its layout managers"
					+ " subclass " + BUILT_FOR_LINE + " internals, so PDF output may differ or fail.");
		}

		return new FopCapabilities(fork, version, line, caps, warnings);
	}

	private static String describe(boolean fork, String version, Set<String> caps) {
		StringBuilder sb = new StringBuilder("FO renderer: ");
		if (fork) {
			sb.append("docx4j-fo-renderer ").append(version);
		} else {
			sb.append("Apache FOP ").append(version);
		}
		sb.append(", hooks: ");
		if (caps.isEmpty()) {
			sb.append("none");
			if (!fork) sb.append(" (Apache FOP; rules that need a hook of the docx4j FO renderer are off)");
		} else {
			boolean first = true;
			for (String c : caps) {
				if (!first) sb.append(", ");
				sb.append(c);
				first = false;
			}
		}
		return sb.toString();
	}

	/** FOP's own version string, from its jar manifest; {@code unknown} outside a jar or without FOP. */
	private static String fopVersion() {
		try {
			String v = org.apache.fop.Version.getVersion();
			// outside a jar FOP answers "SVN" or "SVN <path>", which is no version
			if (v == null || v.trim().isEmpty() || v.startsWith("SVN")) return "unknown";
			return v.trim();
		} catch (Throwable t) {
			return "unknown";
		}
	}

	private static final Pattern LINE = Pattern.compile("^(\\d+\\.\\d+)");

	/** {@code major.minor} of a version string, or {@code unknown}. */
	static String lineOf(String version) {
		if (version == null) return "unknown";
		Matcher m = LINE.matcher(version);
		return m.find() ? m.group(1) : "unknown";
	}

	/** Every location the class loader can find FOP's entry class at: one per copy of FOP. */
	private static List<String> fopCopies(ClassLoader loader) {
		List<String> out = new ArrayList<String>();
		try {
			Enumeration<URL> urls = loader.getResources("org/apache/fop/apps/Fop.class");
			while (urls.hasMoreElements()) {
				out.add(jarOf(urls.nextElement()));
			}
		} catch (IOException e) {
			// nothing to report
		}
		if (out.isEmpty()) {
			// the module path: getResources finds nothing, but the class has a code source
			try {
				CodeSource cs = org.apache.fop.apps.Fop.class.getProtectionDomain().getCodeSource();
				if (cs != null && cs.getLocation() != null) out.add(cs.getLocation().toString());
			} catch (Throwable t) {
				// nothing to report
			}
		}
		return out;
	}

	private static String jarOf(URL url) {
		String s = url.toString();
		int bang = s.indexOf("!/");
		if (bang > 0) s = s.substring(0, bang);
		if (s.startsWith("jar:")) s = s.substring(4);
		return s;
	}
}
