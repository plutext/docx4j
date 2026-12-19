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
package org.docx4j.convert.out.fo;

import java.io.File;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.docx4j.XmlUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Whole-document adjustments to the generated XSL FO that reproduce Word's
 * page-level spacing rules, applied after both the XSLT and the visitor
 * pathway have produced the FO and before FOP sees it.  Each rule below was
 * measured against Word 365 output (CR-001 harness, spacing-page-top and
 * spacing-in-table probes):
 *
 * <ol>
 * <li><b>Hard page break.</b> A paragraph consisting only of a page break
 *   (w:br type="page") was emitted as an empty block carrying break-before,
 *   which put an empty line at the top of the new page and kept the next
 *   paragraph's space-before (it was no longer at the start of the page).
 *   Word shows no such line, and it drops the space-before of the paragraph
 *   the break moves onto - in every compatibility mode, and whatever
 *   w:suppressSpBfAfterPgBrk says (CR-001 batch 43; until 17.2.0 the flag was
 *   read here and the space kept below mode 15).  The empty block is removed
 *   and its break moved to the next block, whose space-before then falls to
 *   XSL-FO's own conditionality, discard.</li>
 * <li><b>Top of the first page of a section.</b> Word applies the first
 *   paragraph's space-before there (measured: 36pt before on the first
 *   paragraph of a document is honoured).  XSL FO discards it, so the first
 *   block of each flow gets space-before.conditionality="retain".  (After a
 *   next-page section break Word measured 26pt for a 36pt space-before with
 *   a 10pt space-after on the section-break paragraph; the rule for that
 *   reduction is not yet established, so retain is an approximation there.)
 *   Natural page tops and pageBreakBefore keep the FO default, discard,
 *   which is what Word does.</li>
 * <li><b>Table cells.</b> Word applies a paragraph's space-before at the top
 *   of a cell, and (mode 15) its space-after at the bottom; FO discards both
 *   at the cell edges.  The first block of a cell gets
 *   space-before.conditionality="retain", the last space-after.conditionality
 *   ="retain" (mode 15 and later).</li>
 * <li><b>Text boxes.</b> Word applies the first paragraph's space-before at the
 *   top of a text box too; FO discards it at the container's edge
 *   (resetTextBox).</li>
 * </ol>
 *
 * Disable with docx4j property docx4j.convert.out.fo.wordLayoutFixups=false.
 *
 * @since 17.0.5
 */
public final class WordLayoutFixups {

	private static final Logger log = LoggerFactory.getLogger(WordLayoutFixups.class);

		public static final String FO_NS = "http://www.w3.org/1999/XSL/Format";

		/** Hint attributes XsltFOFunctions puts on blocks for this pass (stripped here).  Plain
	 *  names, not namespaced: Xalan drops the namespace declaration when it copies the
	 *  fragment in the XSLT pathway, leaving an unbound prefix. */
		public static final String HINT_PSTYLE = "docx4j-pstyle";
	/** On a run's fo:inline: its character style (w:rStyle), for a STYLEREF naming one ({@link StyleRefMarkers}).
	 *  @since 17.3.9 */
	public static final String HINT_RSTYLE = "docx4j-rstyle";
	public static final String HINT_CONTEXTUAL = "docx4j-contextual";
	/** On a paragraph's block: the pitch of the line grid its lines snap to (XsltFOFunctions.applyDocumentGrid),
	 *  for {@link #snapLinesToGrid}.  @since 17.3.9 */
	public static final String HINT_GRID = "docx4j-grid";
	/** After the pitch in {@link #HINT_GRID}: a table cell's paragraphs are not on the grid (the document does not
	 *  say w:adjustLineHeightInTable).  @since 17.3.9 */
	public static final String GRID_NOT_IN_CELLS = "body";
	/** "1" on a paragraph whose {@link #HINT_PSTYLE} names the document's default paragraph style (or a style
	 *  the document doesn't have): for contextual spacing it is of one style with a paragraph which states
	 *  none.  @since 17.3.9 */
	public static final String HINT_PSTYLE_DEFAULT = "docx4j-pstyle-default";
	/** Whether the paragraph's style is Normal, the style of a table row's end mark: "1" where it is, "0" where
	 *  the paragraph is of the default paragraph style and that is another style.  Where it is not written, a
	 *  paragraph stating no style is taken to be Normal.  @since 17.3.9 */
	public static final String HINT_PSTYLE_NORMAL = "docx4j-pstyle-normal";
	/** "b", "a" or "ba": which of the paragraph's spacings are HTML auto spacing. */
	public static final String HINT_AUTOSPACING = "docx4j-autospacing";
	/** "1" on the paragraph block of a list item. */
	public static final String HINT_LIST = "docx4j-list";
	/** Beside {@link #HINT_LIST}: the list the item is of (XsltFOFunctions.listKey: the abstract numbering its
	 *  w:numId counts on), for {@link #applyAutoSpacingBetweenListItems}.
	 *  @since 17.3.9 */
	public static final String HINT_LIST_ID = "docx4j-list-id";

	/** docx4j.convert.out.fo.wordLayoutFixups (default true).  When false, no hints are
	 *  stamped and the pass is skipped entirely. */
	public static boolean isEnabled() {
		return org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.wordLayoutFixups", true);
	}

	private WordLayoutFixups() {}

	/** Parse, fix, and re-serialise (without indentation, so white-space handling is unchanged). */
	public static String apply(String foDocument, int compatibilityMode) {
		return apply(foDocument, compatibilityMode, null);
	}

	/**
	 * @param hyphenation the document's hyphenation settings, which go on fo:root
	 *        for the line manager; null for a document which is not hyphenated.
	 * @since 17.1.0
	 */
	public static String apply(String foDocument, int compatibilityMode,
			org.docx4j.model.HyphenationSettings hyphenation) {
		return apply(foDocument, org.docx4j.model.CompatibilityOptions.ofMode(compatibilityMode),
				hyphenation);
	}

	/**
	 * @param compat the document's w:compat switches, each resolved to the value the
	 *        document states or, where it states none, to its compatibility mode's
	 *        default (see {@link org.docx4j.model.CompatibilityOptions}).
	 * @throws IllegalArgumentException where foDocument is not well-formed XML (since 17.3.6;
	 *         before, it was returned unchanged, and FOP failed on its hint attributes)
	 * @since 17.1.0
	 */
	public static String apply(String foDocument, org.docx4j.model.CompatibilityOptions compat,
			org.docx4j.model.HyphenationSettings hyphenation) {
		Document doc;
		try {
			doc = XmlUtils.getNewDocumentBuilder().parse(new InputSource(new StringReader(foDocument)));
		} catch (Exception e) {
			// FOP cannot read it either; passed on, it failed on the first hint attribute it met
			// ("Invalid property encountered on "fo:block": docx4j-baseline"), which hid this.  @since 17.3.6
			throw new IllegalArgumentException("The FO document is not well-formed XML: " + e.getMessage(), e);
		}
		try {
			apply(doc, compat, hyphenation);
			Transformer t = XmlUtils.getTransformerFactory().newTransformer();
			t.setOutputProperty(OutputKeys.INDENT, "no");
			t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
			StringWriter sw = new StringWriter(foDocument.length() + 1024);
			t.transform(new DOMSource(doc), new StreamResult(sw));
			return sw.toString();
		} catch (Exception e) {
			log.warn("Word layout fixups skipped: " + e.getMessage(), e);
			return foDocument;
		}
	}

	public static void apply(Document doc, int compatibilityMode) {
		apply(doc, compatibilityMode, null);
	}

	/** @since 17.1.0 */
	public static void apply(Document doc, int compatibilityMode,
			org.docx4j.model.HyphenationSettings hyphenation) {
		apply(doc, org.docx4j.model.CompatibilityOptions.ofMode(compatibilityMode), hyphenation);
	}

	/** @since 17.1.0 */
	public static void apply(Document doc, org.docx4j.model.CompatibilityOptions compat,
			org.docx4j.model.HyphenationSettings hyphenation) {
		int compatibilityMode = compat.mode();
		snapLinesToGrid(doc); // first: every pass below reads the lines' heights
		tabsAfterCheckBoxes(doc); // before lineBoxAttributes, which turns the tab hint into the line manager's
		disregardBaselineShifts(doc);
		combineLetterSpacing(doc);
		imageOnlyLineBox(doc);
		ruleLines(doc); // before lineBoxAttributes, which turns the line hints it writes into the line manager's
		inlineLabelGaps(doc);
		listLabelLines(doc);
		breakOnlyLineHeights(doc); // before lineBoxAttributes, which takes the line rule's hint off
		lineBoxAttributes(doc, compatibilityMode, hyphenation, compat);
		wrapLineBreakBlocks(doc); // before any float is made: the floats' FOP-crash checks look for this shape
		positionFrames(doc);
		anchorImages(doc, compatibilityMode);
		growTextBoxes(doc); // before anchorTextBoxes, which places and wraps a box by its height
		anchorTextBoxes(doc, compatibilityMode);
		textBoxStartIndents(doc);
		inCellTablePairs(doc); // before inCellFloatingTables, which removes the hint it reads
		inCellFloatingTables(doc); // before the passes below, which would read its tables' hints
		markTouchingTextAnchored(doc); // before the tables' hints are read and taken off
		anchorFloatingTables(doc);
		overlapTouchingTextAnchored(doc);
		breakAfterInlinePictures(doc); // after the anchoring passes: what is still in a line is an inline picture
		// after the anchoring passes: a paragraph which gains a positioned container is
		// not one whose only block-level content is soft returns
		justifySoftReturns(doc, compat);
		firstLineIndentAfterLeadingBlock(doc);
		reserveUnpaintablePictures(doc);
		columnBreaks(doc); // before emptyLineForBlockWithNoContent: what follows the break takes a line
		emptyLineForBlockWithNoContent(doc);
		emptyLineAfterLineBreak(doc);
		clearBreaks(doc); // after emptyLineAfterLineBreak, whose empty line after a trailing break moves with what follows it
		lineBeforeLeadingBreak(doc); // after clearBreaks, which gives a clearing break's paragraph its own line
		keepBreakOnlyParagraphsTogether(doc); // after emptyLineAfterLineBreak: it counts the same nested blocks
		splitInlinesAtLineBreaks(doc); // after the two above, which read a w:br's block inside its run's inline
		tocLeaderEndIndent(doc);
		leadingWhitespaceLeader(doc);
		containWhitespaceTreatment(doc);
		dropParagraphAfterNestedTable(doc);
		dropPageBreaksInTableCells(doc);
		mergePageBreakParagraphs(doc, compat);
		applyContextualSpacing(doc, compat);
		applyAutoSpacingBetweenListItems(doc);
		syncContainerSpacing(doc);
		mergeBorderContainers(doc);
		retainSpaceBeforeAtFlowStart(doc);
		spaceBeforePageNumber(doc);
		retainSpacingAtStaticContentEnd(doc);
		headerFooterPartIndent(doc);
		retainSpaceAfterInAlignedFlow(doc);
		retainSpacingAtCellEdges(doc, compatibilityMode);
		retainSpaceAfterAtRowSplits(doc);
		nestedTableAlignment(doc); // before cellLineWidth, which gives some of a cell's padding back
		tableBorderEdges(doc); // after nestedTableAlignment (it places a nested aligned table), before cellLineWidth (it reads the cell margin)
		cellLineWidth(doc);
		nestedTableGridEdge(doc);
		fixLists(doc);
		splitCellParagraphsBelowMode15(doc, compatibilityMode); // after fixLists and keepBreakOnlyParagraphsTogether, before stripHints
		spacingOutsideBorders(doc); // after syncContainerSpacing (the wrapper carries the spacing) and fixLists (which puts a numbered paragraph's onto its list-block)
		betweenBorders(doc); // after fixLists (a numbered paragraph is its list-block) and before stripHints (it reads the paragraph hint)
		listItemPageBreaks(doc); // after fixLists, which is what puts the item's space-before on the list-block
		spanWrapperBreaks(doc); // after listItemPageBreaks: the break may now be on the list-block
		retainSpaceAtSpanBoundaries(doc); // after fixLists and spacingOutsideBorders, which move space onto a list-block or wrapper
		blockForEmptyCell(doc);
		outerBordersOutsideTables(doc); // before clipExactRows, which takes the exact-row hint off
		rotatedCellMeasures(doc); // before clipExactRows (it reads the exact-row hint) and cellPaddingAtRowBreaks (padding-top)
		clipExactRows(doc);
		continuationFromTop(doc);
		cellPaddingAtRowBreaks(doc); // after every pass that reads or writes a cell's padding-top
		alignCellsOnAnchoredExtent(doc); // after every pass that reads a cell's blocks or writes their spacing
		clipTextBoxes(doc); // after every pass that reads a text box's paragraphs as its container's children
		fieldErrorWeights(doc);
		hangingIndentAfterLeadingBlock(doc); // after every pass that reads a paragraph's own inline children; before StyleRefMarkers, whose markers lead the block
		anchoredContentTakesNoTextIndent(doc); // after the two first-line passes, which take a positive indent off the block
		anchoredContentTakesNoRunFormatting(doc);
		containersTakeNoTextIndent(doc);
		StyleRefMarkers.apply(doc); // before stripHints: it reads the paragraph-style hint
		pageMastersByContent(doc); // after every fixup which moves or drops blocks
		stripHints(doc);
	}

	/**
	 * A cell's top margin again where a row continues on the next page.
	 *
	 * <p>Word lays the continuation of a split row out as a cell of its own, its top
	 * margin included: on 11657 (2393 rows of one Calibri 11 line, 28-twip margins) the
	 * step from the repeated header row to the first body line is 20.19pt on every page,
	 * a continued row's included, where FOP's was 18.71 there - XSL-FO discards padding
	 * at a break unless its conditionality is retain, and FOP honours that only on the
	 * writing-mode-relative {@code padding-before}, not on {@code padding-top}
	 * (measured: a cell with padding-top and padding-top.conditionality="retain" lost
	 * the 10pt on page 2, the same cell as padding-before kept it).  So every table
	 * cell's padding-top becomes padding-before with retain; padding-bottom becomes
	 * padding-after, discarded at the break as before.  The 1.48pt a continued row was
	 * short let docx4j fit a row more on such pages (11657's page 30: 54 rows against
	 * Word's 53), after which every page broke a row from Word's.</p>
	 *
	 * <p>The bottom margin is not retained: Word does not keep it at every split (gate
	 * b206, retain on padding-after too: 11657 -55 lines, 12363 -8, against 13383 +19 and
	 * 2451 +19), though it does refuse to <em>start</em> a row whose first line would not
	 * fit with the margin below it (11657's page 30, body foot 549.8pt on both sides by
	 * the area tree: Word stops at row 53 where row 54's first line would end at 549.3
	 * plus the 1.44pt margin; FOP sets that line).  That start rule is the renderer's to
	 * add (Enterprise CR-001 §6.6).</p>
	 *
	 * <p>Last of the table passes: the edge-row and exact-row passes read and write
	 * padding-top.  @since 17.3.2</p>
	 */
	static void cellPaddingAtRowBreaks(Document doc) {
		for (Element cell : elements(doc, "table-cell")) {
			if (cell.hasAttribute("padding-top")) {
				cell.setAttribute("padding-before", cell.getAttribute("padding-top"));
				cell.setAttribute("padding-before.conditionality", "retain");
				cell.removeAttribute("padding-top");
			}
			if (cell.hasAttribute("padding-bottom")) {
				cell.setAttribute("padding-after", cell.getAttribute("padding-bottom"));
				cell.removeAttribute("padding-bottom");
			}
		}
	}

	/**
	 * A line may break after an inline picture: a zero-width space after it, where a word follows with nothing
	 * between.  Bench convert_1000 b7f325bd51 (Word for Mac 16.115, and its re-run of 2026-12-15): a heading
	 * opens with an inline picture as wide as the text column (468pt), then "Step by step instructions"; Word sets
	 * the picture on the first line and the words, whole, on the second.  FOP has no break opportunity between a
	 * graphic and the letter after it, so "Step" was the first unbreakable unit, its "S" went onto the picture's
	 * line past the right margin and the rest of the word onto the next.  Only a letter or digit after the
	 * picture: what Word does before punctuation is not measured.  @since 17.3.9
	 */
	static void breakAfterInlinePictures(Document doc) {
		List<Element> graphics = new ArrayList<Element>(elements(doc, "external-graphic"));
		graphics.addAll(elements(doc, "instream-foreign-object"));
		for (Element g : graphics) {
			// in a line: inlines (and links) up to the paragraph's block
			Node up = g.getParentNode();
			while (up instanceof Element && (isFo((Element) up, "inline") || isFo((Element) up, "basic-link"))) {
				up = up.getParentNode();
			}
			if (!(up instanceof Element) || !isFo((Element) up, "block")) continue;
			Element block = (Element) up;
			// what comes next in the block, in document order
			Node n = g;
			Character next = null;
			walk:
			while (true) {
				while (n != block && n.getNextSibling() == null) n = n.getParentNode();
				if (n == block) break;
				n = n.getNextSibling();
				while (true) {
					if (n instanceof org.w3c.dom.Text) {
						String v = n.getNodeValue();
						if (v.length() > 0) { next = v.charAt(0); break walk; }
						break;
					}
					if (!(n instanceof Element)) break;
					Element e = (Element) n;
					if (!(isFo(e, "inline") || isFo(e, "basic-link"))) break walk; // a block, a graphic, a leader ..
					if (e.getFirstChild() == null) break;
					n = e.getFirstChild();
				}
			}
			if (next == null || !Character.isLetterOrDigit(next.charValue())) continue;
			g.getParentNode().insertBefore(doc.createTextNode("\u200b"), g.getNextSibling());
		}
	}

	// ------------------------------------------------------------ 0. superscripts

	/**
	 * A superscript or subscript does not make Word's line taller (measured:
	 * a footnote reference adds 0.5pt below a 13.8pt line, nothing above), while
	 * FOP grows the line box by the shift; XSL's line-height-shift-adjustment
	 * turns that off.
	 */
	static void disregardBaselineShifts(Document doc) {
		Element root = doc.getDocumentElement();
		if (root != null && isFo(root, "root")) {
			root.setAttribute("line-height-shift-adjustment", "disregard-shifts");
		}
	}

	/*
	 * A pass stood here which gave a numbering tab's leader the PARAGRAPH's face and size
	 * (CR-001 batch 47 item 5b).  The tab-leader-sizes golden says Word gives it the
	 * LABEL's size and Arial's face, whatever either block is set in, so the leader's font
	 * is now written where the label's own size is known - XsltFOFunctions'
	 * numberingTabLeaderFont, which carries the readings.  (CR-001 batch 48 item 1)
	 */

	// ------------------------------------------------------------ 0a1. letter-spacing

	/**
	 * Word's character spacing (<code>w:spacing</code>) and its character scaling
	 * (<code>w:w</code>, reproduced as a measured letter space, &#xa7;4.6) are both
	 * carried as <code>letter-spacing</code>, on the run's own <code>fo:inline</code> and
	 * on the per-font selection inline inside it.  <code>letter-spacing</code> is an
	 * inherited property, so the inner value <em>replaced</em> the outer one where Word
	 * applies both.
	 *
	 * <p>Measured against Word 365 on a document whose every run carries
	 * <code>w:w="94"</code> and a <code>w:spacing</code>: the FO read
	 * <code>&lt;inline letter-spacing="-0.2pt"&gt;&lt;inline docx4j:font="Arial"
	 * letter-spacing="-0.244pt"&gt;</code>, and "All payments should be made by cash or
	 * Cheque." is 57.1..294.7 = 237.6pt in Word against our 57.0..302.7 = 245.7pt - +8.1pt,
	 * which is 0.2pt over the line's 38 characters.</p>
	 *
	 * <p>Each explicit value therefore becomes the sum of itself and the nearest
	 * ancestor's.  Working in document order makes that cumulative over any depth.</p>
	 *
	 * @since 17.1.0
	 */
	static void combineLetterSpacing(Document doc) {
		List<Element> scaled = new ArrayList<>();
		collectScaledLetterSpacing(doc.getDocumentElement(), scaled);
		for (Element el : scaled) {
			el.removeAttribute(HINT_SCALED_SPACING);
			double outer = 0;
			for (Node n = el.getParentNode(); n instanceof Element; n = n.getParentNode()) {
				Element ancestor = (Element) n;
				if (ancestor.hasAttribute("letter-spacing")) {
					outer = lengthPt(ancestor.getAttribute("letter-spacing"));
					break;
				}
			}
			if (outer == 0) continue;
			double own = lengthPt(el.getAttribute("letter-spacing"));
			el.setAttribute("letter-spacing", org.docx4j.fonts.WordLineMetrics.format(own + outer));
		}
	}

	/** RunFontSelector's mark on a span whose letter-spacing is w:w scaling alone. */
	public static final String HINT_SCALED_SPACING =
			org.docx4j.fonts.RunFontSelector.HINT_SCALED_LETTER_SPACING;

	private static void collectScaledLetterSpacing(Element el, List<Element> out) {
		if (el == null) return;
		if (el.hasAttribute(HINT_SCALED_SPACING)) out.add(el);
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) collectScaledLetterSpacing((Element) n, out);
		}
	}

	// ------------------------------------------------------------ 0a2. a line holding only a picture

	/**
	 * Word gives a line holding nothing but a picture the picture's height and no
	 * descent (&#xa7;2.4).  The line box the layout manager needs is written by
	 * XsltFOFunctions.applyBlockLineHeight, which sizes it from the <em>text</em> runs on
	 * the line - so a paragraph whose only content is an inline picture gets no line box
	 * at all, and the line manager then falls back to FOP's own line, which adds the
	 * paragraph font's descent below the picture.  Measured: a 67.5pt logo above a 14pt
	 * paragraph put the next baseline 4.8pt below Word's, on every such paragraph.
	 *
	 * <p>Only an <em>inline</em> picture counts: one that is about to be lifted into a
	 * positioned container (it carries the anchor hints) takes no line of its own, and
	 * that paragraph gets the paragraph mark's line instead
	 * ({@link #emptyLineForBlockWithNoContent}).</p>
	 *
	 * @since 17.1.0
	 */
	static void imageOnlyLineBox(Document doc) {
		for (Element block : elements(doc, "block")) {
			if (!block.hasAttribute(HINT_PSTYLE)) continue;
			// an exact line rule fixes the line's height whatever is on it, picture included
			if ("exact".equals(block.getAttribute(HINT_LINE_RULE))) continue;
			double height = inlineGraphicHeight(block);
			if (height <= 0) continue;
			// applyBlockLineHeight very often does write a line box for such a paragraph
			// - from the run the picture sits in, or from the paragraph mark - and the
			// rule used to skip exactly the paragraphs it was written for, leaving the
			// picture's line the paragraph's height *plus* the picture.  Word's line is
			// the picture's own height with no descent, so the larger of the two wins.
			// @since 17.1.0
			double box = lengthPt(block.getAttribute(HINT_LINE_BOX));
			if (height <= box) continue;
			splitTrailingTabLine(block);
			// A line-spacing multiple still adds its own leading to the picture's line -
			// it does not multiply the picture.  Word's multiple m adds (m - 1) x the
			// paragraph font's *natural* pitch, not (m - 1) x the picture: measured on
			// the picture-header-cell golden, an 11pt paragraph (natural pitch 13.428pt)
			// at w:spacing line=276 lineRule=auto (m = 1.15) holding a 24pt picture puts
			// the next baseline 40.1pt below the previous one, against 26.1 for the same
			// picture on an exact 12pt line - so its line is 26.0pt = 24 + 0.15 x 13.428
			// (2.01), where cancelling the multiple outright gave 24.0 and 37.8.  An
			// exact line rule still clips the picture, and is left alone above.
			// @since 17.1.0
			double extraLeading = 0;
			double lineHeight = lengthPt(block.getAttribute("line-height"));
			if (box > 0 && lineHeight > box) extraLeading = lineHeight - box;
			block.setAttribute(HINT_LINE_BOX, org.docx4j.fonts.WordLineMetrics.format(height));
			block.setAttribute(HINT_BASELINE, org.docx4j.fonts.WordLineMetrics.format(height));
			block.setAttribute(HINT_LINE_RULE, "auto");
			block.removeAttribute(HINT_AUTO_CUT);
			// the picture's line is not the paragraph's multiple of anything (below)
			block.removeAttribute(HINT_LINE_MULTIPLE);
			// ... and the paragraph's line-spacing multiple does not apply to it: Word
			// gives the picture's line the picture's height, not 1.5 x it.  Left at the
			// text line-height, the extra leading is a fraction of the *picture*:
			// measured on a document whose 269.68pt diagrams sit in blocks of
			// line-box 13.428pt / line-height 20.142pt, the caption after each came out
			// 132.6pt below Word's (515.8 against 383.2), almost exactly half the
			// picture, and 88 Word pages came out as 105.  Only where there is a
			// multiple to cancel (line-height beyond the box): a single-spaced
			// paragraph's line-height is its box, and raising it grew a header holding
			// a picture by 10.3pt, which re-centred the picture in its cell 5.1pt below
			// Word's.  Only the multiple's *own* leading survives, as a line-height the
			// line manager reads as a factor over the (picture-sized) line box: its
			// default rule makes the line ascent + descent = the picture, then adds
			// box x (line-height / line-box - 1), which is exactly extraLeading here.
			// @since 17.1.0
			if (extraLeading > 0) {
				block.setAttribute("line-height",
						org.docx4j.fonts.WordLineMetrics.format(height + extraLeading));
			}
		}
	}

	/**
	 * The tabs after a picture-only line's last picture that run past the column go to a line of their own, a text line:
	 * the paragraph's line is the pictures' (imageOnlyLineBox), the next its paragraph mark's.  Corpus ndb d5f6c20be1's
	 * first paragraph, a tab, two pictures (193.5 x 78 and 231.7 x 74.25, to x 533.2 of a 540 column) and two tabs:
	 * the first tab reaches the stop at 540, the second wraps, and Word's paragraph is 98.9 high, the picture line
	 * (80.41) and a text line (18.51: Times 14 at 1.15); docx4j's block line-height, raised for the picture, made both
	 * lines 80.41, and the page's text stood 61.9 too low (gate median dy 55.5).  So the tabs from the first that can't
	 * reach a stop on the line go into a block after it with the paragraph's own line metrics (as written before the
	 * picture's), which takes the paragraph's space after and keeps with it.  Only where the stops are the defaults,
	 * the first line starts at the margin, everything after the wrap is tabs and the paragraph has no border, padding
	 * or background; else as before.  @since 17.3.9
	 */
	private static void splitTrailingTabLine(Element block) {
		if (!block.hasAttribute(HINT_TAB_DEFAULT) || block.getAttribute(HINT_TABS).trim().length() > 0) return;
		org.w3c.dom.NamedNodeMap attributes = block.getAttributes();
		for (int i = 0; i < attributes.getLength(); i++) {
			String name = attributes.item(i).getNodeName();
			if (name.startsWith("border") || name.startsWith("padding") || name.startsWith("background")) return;
		}
		if (inListItem(block)) return;
		String[] ind = block.getAttribute(HINT_TAB_IND).split(":");
		double left, first, interval;
		try {
			left = ind.length > 0 && ind[0].length() > 0 ? Double.parseDouble(ind[0]) / 20 : 0;
			first = ind.length > 1 && ind[1].length() > 0 ? Double.parseDouble(ind[1]) / 20 : 0;
			interval = Double.parseDouble(block.getAttribute(HINT_TAB_DEFAULT)) / 20;
		} catch (NumberFormatException e) {
			return;
		}
		if (left != 0 || first != 0 || interval <= 0) return;
		double column = columnWidthPt(block) > 0 ? columnWidthPt(block) : bodyWidthPt(block);
		if (column <= 0) return;
		double right = column - lengthPt(block.getAttribute("end-indent"));
		// the line's items, each with the block's child it stands in: a picture, a fixed leader or a tab
		List<Element> items = new ArrayList<Element>();
		if (!lineItems(block, items)) return;
		double x = 0;
		int wrap = -1, lastPicture = -1;
		for (int i = 0; i < items.size(); i++) {
			Element item = items.get(i);
			if (!isFo(item, "leader")) {
				double w = lengthPt(item.getAttribute("content-width")) + lengthPt(item.getAttribute("padding-left"))
						+ lengthPt(item.getAttribute("padding-right"));
				if (wrap >= 0 || x + w > right + 0.01) return; // a picture on the next line, or one that doesn't fit
				x += w;
				lastPicture = i;
			} else if (!"1".equals(item.getAttribute(HINT_TAB))) {
				x += lengthPt(item.getAttribute("leader-length"));
				if (x > right + 0.01) return;
			} else {
				double stop = (Math.floor(x / interval + 1e-6) + 1) * interval;
				if (stop > right + 0.01) {
					if (wrap < 0) wrap = i;
					stop = interval; // from the next line's start
				}
				x = stop;
			}
		}
		if (wrap < 0 || wrap <= lastPicture) return;
		// the block's children from the one holding the first tab that wraps: tabs only
		Node from = items.get(wrap);
		while (from.getParentNode() != block) from = from.getParentNode();
		for (Node n = from; n != null; n = n.getNextSibling()) {
			if (n instanceof Element && !onlyTabLeaders((Element) n)) return;
			if (n.getNodeType() == Node.TEXT_NODE && n.getNodeValue() != null && n.getNodeValue().trim().length() > 0) return;
		}
		Element next = (Element) block.cloneNode(false);
		for (String a : new String[] { "id", "space-before", "space-before.optimum", "space-before.minimum",
				"space-before.maximum", "space-before.conditionality", "break-before", "break-after", "keep-with-next",
				"keep-with-next.within-page", "keep-together", "keep-together.within-page" }) {
			next.removeAttribute(a);
		}
		for (String a : new String[] { "space-after", "space-after.optimum", "space-after.minimum", "space-after.maximum",
				"space-after.conditionality" }) {
			block.removeAttribute(a);
		}
		next.setAttribute("keep-with-previous.within-page", "always");
		while (from != null) {
			Node after = from.getNextSibling();
			next.appendChild(from);
			from = after;
		}
		block.getParentNode().insertBefore(next, block.getNextSibling());
	}

	/** The pictures and leaders on a block's line, in order, into items; false where it holds anything else but blank
	 *  text and out-of-flow children.  */
	private static boolean lineItems(Element el, List<Element> items) {
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				if (n.getNodeValue() != null && n.getNodeValue().trim().length() > 0) return false;
				continue;
			}
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			if (isFo(child, "block-container") || isFo(child, "float")) continue;
			if (isFo(child, "external-graphic") || isFo(child, "instream-foreign-object")) {
				if (child.hasAttribute(HINT_ANCHOR)) continue;
				items.add(child);
			} else if (isFo(child, "leader")) {
				items.add(child);
			} else if (isFo(child, "inline") || isFo(child, "wrapper")) {
				if (!lineItems(child, items)) return false;
			} else {
				return false;
			}
		}
		return true;
	}

	/** Whether this holds nothing but tab leaders (and blank text). */
	private static boolean onlyTabLeaders(Element el) {
		if (isFo(el, "leader")) return "1".equals(el.getAttribute(HINT_TAB));
		if (!isFo(el, "inline") && !isFo(el, "wrapper")) return false;
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && !onlyTabLeaders((Element) n)) return false;
			if (n.getNodeType() == Node.TEXT_NODE && n.getNodeValue() != null && n.getNodeValue().trim().length() > 0) return false;
		}
		return true;
	}

	/** The tallest inline graphic directly on this block's line, in points; 0 where the
	 *  block holds anything else that would be on the line, or no graphic at all. */
	private static double inlineGraphicHeight(Element el) {
		double[] state = { 0, 0 }; // tallest graphic, disqualified
		scanInlineGraphics(el, state);
		return state[1] != 0 ? 0 : state[0];
	}

	private static void scanInlineGraphics(Element el, double[] state) {
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength() && state[1] == 0; i++) {
			Node n = children.item(i);
			if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				String v = n.getNodeValue();
				if (v != null && v.trim().length() > 0) state[1] = 1; // text on the line too
				continue;
			}
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			if (isFo(child, "block-container") || isFo(child, "float")) continue; // out of the flow
			if (isCheckBox(child)) continue; // no picture: the line is its run's, the box lifts nothing
			if (isFo(child, "external-graphic") || isFo(child, "instream-foreign-object")) {
				/* An anchored picture is about to be lifted into a positioned container
				 * (anchorImages), so it is not on this line at all - Word floats it.  It
				 * used to disqualify the line, which cost the rule every paragraph
				 * holding an anchored picture *and* an inline one: measured on a document
				 * whose first body paragraph is [anchored 62.25pt logo][tab][inline
				 * 25.5pt logo], Word's first baseline is 63.1pt from the page top with a
				 * 29.2pt top margin - the paragraph is the inline picture's 25.5pt -
				 * where ours was 29.2, the picture plus the 13pt run's descent and line
				 * gap.  Where the anchored picture is the only one, the height stays 0
				 * and the rule still does nothing.  @since 17.1.0 */
				if (child.hasAttribute(HINT_ANCHOR)) continue;
				double h = lengthPt(child.getAttribute("content-height")) <= 0 ? 0 : pictureHeightPt(child);
				if (h <= 0) { // unsized
					state[1] = 1;
					return;
				}
				state[0] = Math.max(state[0], h);
				continue;
			}
			if (isFo(child, "inline") || isFo(child, "wrapper") || isFo(child, "basic-link")
					|| isFo(child, "bidi-override")) {
				scanInlineGraphics(child, state);
				continue;
			}
			/* A space leader reserves width and paints nothing, so it does not make
			 * Word's line taller than the picture on it: a tab, or the leading
			 * whitespace leadingWhitespaceLeader writes, in front of a logo.  Measured
			 * on a document whose first body paragraph is [1.7pt tab][bookmark][25.5pt
			 * logo]: Word's first baseline is 63.1 with a 29.2pt top margin, ie the
			 * paragraph is exactly the picture's 25.5pt, where ours was 29.2 - the
			 * picture plus the 13pt run's descent and line gap.  A leader that does
			 * paint (dots, a rule) still disqualifies the line.  @since 17.1.0 */
			if (isFo(child, "leader")
					&& (!child.hasAttribute("leader-pattern")
						|| "space".equals(child.getAttribute("leader-pattern")))) {
				continue;
			}
			/* A nested fo:block is not allowed through even when it paints nothing: the
			 * one XsltFOFunctions writes for a w:br carries
			 * linefeed-treatment="preserve" and a newline, and it is a line break, so the
			 * paragraph has a line the picture is not on.  Measured on the corpus
			 * document whose 400x311pt inline picture sits in a w:line="360"
			 * w:lineRule="auto" paragraph (J13's twin): letting it through changed
			 * nothing at all, because that paragraph's break is real.  @since 17.1.0 */
			state[1] = 1; // a painting leader, a page-number, a nested block, ...
		}
	}

	// ------------------------------------------------------------ 0a. a horizontal rule's line

	/** Marks the block a VML horizontal rule is drawn in (FOShapes.vmlRule), its value the drawing's depth below the rule's
	 *  foot in points: its line is laid out by {@link #ruleLines}. */
	public static final String HINT_RULE = "docx4j-rule";

	/**
	 * The line a VML horizontal rule is on (CR-086 phase 3): Word lays it out as one of its paragraph's lines, of that
	 * line's height, but with the line spacing's extra leading above the rule, its foot on the baseline below it, where a
	 * line of text has its leading below (vs17-01, -08, -10: an 11 pt paragraph at a multiple of 1.15, its line 15.44 pt
	 * of a 13.43 pt box, the rule's foot 12.2 to 12.7 pt below the line's top whether it is 1.5, 4 or 10 pt high, and the
	 * next line where it is after a line of text; the line manager's way, the foot on a text line's baseline, put it 2.4
	 * pt high). So the rule's line is left as FOP lays it out, the paragraph's (the line after it where Word's), and the
	 * rule moved down in it by the leading ({@code baseline-shift}), which keeps it within the line's descent; and by its
	 * stroke's half, the drawing's depth below the rule's foot, which the hint's value is (vs17-12: stroked 0.75pt, its
	 * foot 0.36pt high without). Where the paragraph has no line box hint, or no leading, or an exact line, the leading
	 * isn't added. (The rule's block
	 * given the paragraph's line box for the line manager made the line the rule's height.)
	 */
	static void ruleLines(Document doc) {
		for (Element block : elements(doc, "block")) {
			if (!block.hasAttribute(HINT_RULE)) continue;
			// the drawing's depth below the rule's foot (its stroke's half), which the foot is raised by
			double shift = -lengthPt(block.getAttribute(HINT_RULE));
			block.removeAttribute(HINT_RULE);
			Element para = null;
			for (Node n = block.getParentNode(); n instanceof Element; n = n.getParentNode()) {
				if (isFo((Element) n, "block") && ((Element) n).hasAttribute(HINT_LINE_BOX)) {
					para = (Element) n;
					break;
				}
			}
			if (para != null && !"exact".equals(para.getAttribute(HINT_LINE_RULE))) {
				double box = lengthPt(para.getAttribute(HINT_LINE_BOX));
				double lineHeight = lengthPt(para.getAttribute("line-height"));
				if (box > 0 && lineHeight > box) shift += box - lineHeight;
			}
			if (Math.abs(shift) < 0.005) continue;
			for (Node n = block.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (n instanceof Element && isFo((Element) n, "instream-foreign-object")) {
					((Element) n).setAttribute("baseline-shift", org.docx4j.fonts.WordLineMetrics.format(shift));
				}
			}
		}
	}

	// ------------------------------------------------------------ 0b. Word's line box

	/** Hints from XsltFOFunctions.applyLineBoxHints: the text box of the block's
	 *  lines and the baseline within it, in pt. */
	public static final String HINT_LINE_BOX = "docx4j-linebox";
	public static final String HINT_BASELINE = "docx4j-baseline";
	public static final String HINT_LINE_RULE = "docx4j-linerule";
	/** the paragraph's auto multiple (WordLayoutElementMapping.LINE_MULTIPLE).  @since 17.3.9 */
	public static final String HINT_LINE_MULTIPLE = "docx4j-linemultiple";
	/** what an auto multiple below 1 cuts off the top of the block's lines (their
	 *  natural ascent less the baseline), for the list label beside them; only where
	 *  there is a cut.  @since 17.3.1 */
	public static final String HINT_AUTO_CUT = "docx4j-autocut";
	/** on a list item's first paragraph block: the label's natural ascent, which
	 *  joins the runs of the first line (WordLineLayoutManager) */
	public static final String HINT_LABEL_ASCENT = "docx4j-label-ascent";

	/** on a list item's <b>label</b> block (XsltFOFunctions.createListBlock): the
	 *  {@code w:suff} separator the level puts between the number and the text - "tab"
	 *  or "space"; not written for "nothing".  Word writes that separator as a space
	 *  glyph in the PDF's text layer, and the line manager puts it in ours (see
	 *  {@code WordLayoutCustomizer.LABEL_SUFFIX_SPACE}).  @since 17.2.0 */
	public static final String HINT_LABEL_SUFFIX = "docx4j-label-suffix";

	/** on an fo:leader standing in for a w:tab (XsltFOFunctions.tabToFO): the line
	 *  manager gives it its width.  @since 17.0.5 */
	public static final String HINT_TAB = "docx4j-tab";
	/** {@link #HINT_TAB}'s value on a leading tab's fixed leader, whose length stands but beside an
	 *  obstacle (FopCapabilities.Capability.FIXED_TAB_BESIDE_OBSTACLE).  @since 17.3.7 */
	public static final String TAB_FIXED = "fixed";
	/** on the paragraph block of a paragraph holding a tab: its custom tab stops,
	 *  "pos:align:leader;..." in twips from the left margin.  @since 17.0.5 */
	public static final String HINT_TABS = "docx4j-tabs";
	/** with HINT_TABS: the default tab interval in twips (w:defaultTabStop). @since 17.0.5 */
	public static final String HINT_TAB_DEFAULT = "docx4j-tab-default";
	/** with HINT_TABS: "left:firstLineOffset" in twips, the paragraph's indents,
	 *  which put the tab stops and the running x in the same frame.  @since 17.0.5 */
	public static final String HINT_TAB_IND = "docx4j-tab-ind";

	private static final String[] TAB_HINTS = { HINT_TABS, HINT_TAB_DEFAULT, HINT_TAB_IND };

	/** on the fo:inline holding Word's error text for a REF or PAGEREF whose bookmark is
	 *  missing (FldSimpleWriter.fieldError); see {@link #fieldErrorWeights}.  @since 17.3.1 */
	public static final String HINT_FIELD_ERROR = "docx4j-field-error";

	/** on a table-of-contents entry's block (XsltFOFunctions.applyTocStopHint): the
	 *  entry's own right dot stop in twips from the left margin, which is where its
	 *  stretching leader ends.  @since 17.1.0 */
	public static final String HINT_TOC_STOP = "docx4j-toc-stop";

	/** on the <b>stretching</b> fo:leader a table-of-contents entry's tab becomes
	 *  (XsltFOFunctions.tabToFO): this leader came from a {@code w:tab} carrying a
	 *  {@code w:leader}, so the line manager puts its characters on Word's grid.  It is
	 *  deliberately not {@link #HINT_TAB}, which marks a leader the line manager lays out
	 *  against the stops and gives a width to; this one gets its width from the
	 *  justification.  Its value is the {@code w:leader} kind.  @since 17.2.0 */
	public static final String HINT_TOC_LEADER = "docx4j-toc-leader";

	/** on an fo:page-number-citation: the shape of the page number Word last wrote there
	 *  ("00" for a two-digit number), which the citation is measured by while its page is
	 *  unknown (FldSimpleWriter, WordPageNumberCitationLayoutManager).  @since 17.3.1 */
	public static final String HINT_CITATION_PLACEHOLDER = "docx4j-placeholder";

	/** on the block a {@code w:br w:type="column"} makes (BrWriter): where the section
	 *  has columns to go to, it is a column break and not a line break.  @since 17.1.0 */
	public static final String HINT_COLUMN_BREAK = "docx4j-colbreak";

	/** on the fo:leader which is the {@code w:suff} tab after an inline numbering label
	 *  (XsltFOFunctions.createInlineLabel): the label's number position to its text
	 *  position, from which the label's own measured width is taken.  @since 17.1.0 */
	public static final String HINT_LABEL_GAP = "docx4j-label-gap";

	// ------------------------------------------------------------ 0a. list labels

	/**
	 * Word sizes a list item's first line from the number or bullet as well as
	 * the text, but only by the label's ascent, and without the auto multiple:
	 * a Symbol bullet on Calibri 11pt makes the line 16.04pt, not 15.44 (Symbol's
	 * ascent exceeds Calibri's by 0.59pt), while a Courier New "o" bullet, whose
	 * descent exceeds Calibri's, leaves it at 15.45 (both measured, CR-001 §6.10).  In FO the label is a
	 * separate block, so the label block is given the combined box and baseline
	 * (its height and baseline then match the body's first line) and the body
	 * block the label's natural ascent for the line manager to fold into its
	 * first line.
	 */
	/**
	 * The gap after an inline numbering label (&#xa7;2.8): Word's tab there takes the text
	 * to the level's text position, so what the leader has to be is that distance less the
	 * label's own width.  Measured on a centred TOC entry, Word's "1." at x=129.4 and its
	 * text at 147.5, 18.1pt apart, which is the level's 18pt hanging indent.
	 *
	 * <p>Here, rather than where the label is written, because the label's font is not
	 * settled until its block is finished.  Where it cannot be measured - no font, or a
	 * font FOP does not have - the leader stays at zero and the number abuts the text,
	 * which is nearer Word than the whole gap would be.</p>
	 *
	 * @since 17.1.0
	 */
	static void inlineLabelGaps(Document doc) {
		for (Element leader : elements(doc, "leader")) {
			String gap = leader.getAttribute(HINT_LABEL_GAP);
			if (gap.length() == 0) continue;
			leader.removeAttribute(HINT_LABEL_GAP);
			double gapPt = lengthPt(gap);
			Element block = enclosingBlock(leader);
			Node prev = leader.getPreviousSibling();
			if (block == null || !(prev instanceof Element)) continue;
			double width = textWidthPt(block, (Element) prev);
			if (width < 0) continue;
			leader.setAttribute("leader-length", pt(Math.max(0, gapPt - width)));
		}
	}

	/** The width of the text under this element, in the font each part of it is set in,
	 *  or -1 where any of it cannot be measured.  The font is the document's where it embeds
	 *  one of that name (since 17.3.9: until then a drop cap in a font the document embeds
	 *  and the machine lacks stayed in the flow, issue 709; see {@link ConversionFonts}).
	 *  @since 17.1.0 */
	private static double textWidthPt(Element block, Element el) {
		String text = el.getTextContent();
		if (text == null || text.length() == 0) return 0;
		String family = null, size = null;
		for (Node p = el; p instanceof Element; p = p.getParentNode()) {
			Element e = (Element) p;
			if (family == null && e.getAttribute("font-family").length() > 0) {
				family = e.getAttribute("font-family");
			}
			if (size == null && e.getAttribute("font-size").length() > 0) {
				size = e.getAttribute("font-size");
			}
			if (e == block) break;
		}
		if (family == null || size == null) return -1;
		double sizePt = lengthPt(size);
		if (sizePt <= 0) return -1;
		org.docx4j.fonts.PhysicalFont pf = ConversionFonts.physicalFontNamed(family);
		if (pf == null) return -1;
		try {
			double w = org.docx4j.fonts.TextMeasurer.widthPt(text, pf, sizePt);
			return w >= 0 ? w : -1;
		} catch (RuntimeException e) {
			return -1;
		}
	}

	static void listLabelLines(Document doc) {
		for (Element item : elements(doc, "list-item")) {
			Element labelEl = firstChildElement(item, "list-item-label");
			Element label = labelEl == null ? null : firstChildElement(labelEl, "block");
			// read, and the hint taken off, whatever follows: the renderer takes no hint
			double labelRoom = label == null ? 0 : labelRoomAbove(label);
			Element bodyEl = firstChildElement(item, "list-item-body");
			if (label == null || bodyEl == null) continue;
			Element body = null;
			for (Element b : descendants(bodyEl, "block")) {
				if (b.getAttribute(HINT_LINE_BOX).length() > 0) { body = b; break; }
			}
			if (body == null) continue;
			double box = lengthPt(body.getAttribute(HINT_LINE_BOX));
			double base = lengthPt(body.getAttribute(HINT_BASELINE));
			double bodyLh = lengthPt(body.getAttribute("line-height"));
			if (box <= 0 || base <= 0) continue;
			String rule = body.getAttribute(HINT_LINE_RULE);
			if ("exact".equals(rule)) {
				label.setAttribute(HINT_LINE_BOX, body.getAttribute(HINT_LINE_BOX));
				label.setAttribute(HINT_BASELINE, body.getAttribute(HINT_BASELINE));
				label.setAttribute(HINT_LINE_RULE, rule);
				if (bodyLh > 0) label.setAttribute("line-height", body.getAttribute("line-height"));
				continue;
			}
			double size = 0;
			for (Element e = label; e != null && size <= 0; e = e.getParentNode() instanceof Element ? (Element) e.getParentNode() : null) {
				size = lengthPt(e.getAttribute("font-size"));
			}
			String family = label.getAttribute("font-family");
			String docFont = label.getAttribute(org.docx4j.fonts.RunFontSelector.HINT_FONT);
			if (size <= 0 || (family.length() == 0 && docFont.length() == 0)) continue;
			org.docx4j.fonts.WordLineMetrics.Metrics m = org.docx4j.fonts.WordLineMetrics.get(
					docFont.length() == 0 ? null : docFont,
					family.length() == 0 ? null : ConversionFonts.physicalFontNamed(family));
			if (m.fallback) continue;
			/* An auto multiple below 1 cuts the label by as much as the text (applyLineBoxHints'
			 * cut), so an item's first line is as short as any other: measured on the
			 * list-label-line-multiplier probe (CR-001 batch 53, corpus document 3493),
			 * numbered and bulleted items of Liberation Serif 11pt at w:line="180" auto have
			 * Word's first lines 9.48pt like every line, where docx4j gave the label its whole
			 * 10.27pt ascent over a 7.11pt baseline, +3.2pt an item.  At 240 the two agreed.
			 * @since 17.3.1 */
			double cut = "auto".equals(rule) ? lengthPt(body.getAttribute(HINT_AUTO_CUT)) : 0;
			/* And the room above the label which its mark's shadow, glow or reflection takes
			 * (TextEffectsFo.labelInline; CR-083 phase 5): Word gave a numbered line the mark's room
			 * above and none below (wb82-30: 2.88pt at 24pt under a glow of 8, the paragraph after
			 * it at the plain pitch), which is this rule's own shape, the label's ascent raising the
			 * line and its descent counting for nothing; so the room rides on the label's ascent,
			 * outside auto's multiple as the rise is, absorbed by atLeast's slack, none under exact
			 * (the round cr083-phase5b: a glow, a shadow, a reflection, 12 pt, a bullet, the level's
			 * w:rPr, each spacing rule).  @since 17.3.7 */
			double labelAscent = (m.winAscent + m.externalLeading) * size - Math.max(0, cut) + labelRoom;
			double a = Math.max(labelAscent, base);
			double d = box - base;
			label.setAttribute(HINT_LINE_BOX, pt(a + d));
			label.setAttribute(HINT_BASELINE, pt(a));
			if (rule.length() > 0) label.setAttribute(HINT_LINE_RULE, rule);
			if ("atLeast".equals(rule)) {
				if (bodyLh > 0) label.setAttribute("line-height", body.getAttribute("line-height"));
			} else if (bodyLh > 0) {
				// the text line's leading under the paragraph's auto multiple; the label's
				// excess ascent is not multiplied (16.04 = 15.44 + 0.59 for the Symbol bullet)
				label.setAttribute("line-height", pt(a + d + (bodyLh - box)));
			}
			body.setAttribute(HINT_LABEL_ASCENT, pt(labelAscent));
			/* The room above the paragraph's runs' effects take (TextEffectsFo.mark: their
			 * effect-room) lowers the text's first line in the renderer, but not the label, a block
			 * of its own on its own declared baseline; Word sets the number on the text's baseline
			 * (cr083-phase5b's wb84-09: a glow of 8 on the text, the number and the text both 2.67
			 * lower). So the label's block takes the most of the runs' room above, less what its
			 * ascent already carries (its mark's, wb84-08), as block-level room with none below,
			 * which the renderer adds to the label's line (the fork session's trace on r86: "7." and
			 * the text then both at +2.78, the next paragraph unchanged).  The runs are the
			 * paragraph's, not its first line's, which isn't known here.  @since 17.3.7 */
			double runRoom = 0;
			for (Element r : descendants(body, "inline")) runRoom = Math.max(runRoom, roomAbove(r.getAttribute(TextEffectsFo.HINT_EFFECT_ROOM)));
			if (runRoom - labelRoom > 0.005) {
				label.setAttribute(TextEffectsFo.HINT_EFFECT_ROOM, String.format(java.util.Locale.ROOT, "%.3f 0.000", runRoom - labelRoom));
			}
		}
	}

	/** The room above in an effect-room hint ("above below" in points); 0 for none or one that doesn't read */
	private static double roomAbove(String room) {
		if (room == null || room.length() == 0) return 0;
		try {
			double above = Double.parseDouble(room.trim().split("\\s+")[0]);
			return above > 0 && above < 1e4 ? above : 0;
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** The room above a list label its mark's effects take, in points, from the label block's
	 *  {@link TextEffectsFo#HINT_LABEL_ROOM} ("above below"), which is taken off the block; 0 for none.
	 *  @since 17.3.7 */
	private static double labelRoomAbove(Element label) {
		String room = label.getAttribute(TextEffectsFo.HINT_LABEL_ROOM);
		if (room.length() == 0) return 0;
		label.removeAttribute(TextEffectsFo.HINT_LABEL_ROOM);
		try {
			double above = Double.parseDouble(room.trim().split("\\s+")[0]);
			return above > 0 && above < 1e4 ? above : 0;
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** Whether any block asks to be hyphenated (XsltFOFunctions.applyHyphenation):
	 *  only then are the document's hyphenation settings worth writing on fo:root.
	 *  @since 17.1.0 */
	private static boolean anyBlockHyphenates(Document doc) {
		for (Element block : elements(doc, "block")) {
			if ("true".equals(block.getAttribute("hyphenate"))) return true;
		}
		return false;
	}

	private static Element firstChildElement(Element parent, String localName) {
		for (Node c = parent.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c instanceof Element && localName.equals(c.getLocalName()) && FO_NS.equals(c.getNamespaceURI())) return (Element) c;
		}
		return null;
	}

	private static final String XMLNS = "http://www.w3.org/2000/xmlns/";

	/**
	 * When Word layout is on (the default; org.docx4j.fop.wordlayout's
	 * FopFactoryCustomizer names the namespace its ElementMapping registers),
	 * the line-box hints become docx4j:line-box / docx4j:baseline attributes on
	 * the block, which the Word line manager reads: each line is then Word's
	 * text box with the extra leading as glue below it, dropped at the bottom of
	 * a page.  With docx4j.convert.out.fo.wordLayout=false FOP would reject the
	 * attributes, so they are left out.
	 *
	 * fo:root also gets docx4j:space-shrink for a document Word lays out with a
	 * pre-2013 engine: measured over 190 Word goldens, a justified line's spaces
	 * are compressed (to as little as 0.76 of their natural width) in compatibility
	 * mode 15 only; in modes 11, 12 and 14, and where the setting is absent, Word
	 * never compresses them, so a word that does not fit at natural width goes to
	 * the next line.
	 */
	static void lineBoxAttributes(Document doc, int compatibilityMode) {
		lineBoxAttributes(doc, compatibilityMode, null);
	}

	/**
	 * @param hyphenation the document's hyphenation settings (w:hyphenationZone,
	 *        w:consecutiveHyphenLimit, w:doNotHyphenateCaps), which the line
	 *        manager applies to the paragraphs whose block carries
	 *        hyphenate="true"; null, or a document which does not hyphenate,
	 *        writes none of them.  @since 17.1.0
	 */
	static void lineBoxAttributes(Document doc, int compatibilityMode,
			org.docx4j.model.HyphenationSettings hyphenation) {
		lineBoxAttributes(doc, compatibilityMode, hyphenation,
				org.docx4j.model.CompatibilityOptions.ofMode(compatibilityMode));
	}

	/** {@code docx4j.convert.out.fo.wordLayout.wpJustification}: the overflow a justified line under
	 *  w:wpJustification may keep, a share of the line ("3.9%", the default) or a length.  Measured: Word kept 7.96pt
	 *  and refused 9.22pt on a 234pt measure, 12.93 and 14.14 on 351pt, 17.87 and 19.11 on 468pt, whatever the face,
	 *  size, letters or spaces, and a paragraph's last line the same (probes wp-justification-capacity and
	 *  wp-justification-measure-compat14): a share of the line in (3.82%, 3.94%].  @since 17.3.9 */
	static final String WP_JUSTIFICATION_ALLOWANCE = "docx4j.convert.out.fo.wordLayout.wpJustification";

	/** The fo:root attribute the renderer reads for it (its capability {@code wp-justification}, fork fop/CR-071).
	 *  Here, not in {@link org.docx4j.fop.wordlayout.WordLayoutElementMapping}, whose names must be the released
	 *  renderer's (WordLayoutAttributesTest): it moves there when docx4j builds on 2.12-docx4j.4.  @since 17.3.9 */
	static final String WP_JUSTIFICATION_ATTRIBUTE = "wp-justification";

	/** The fo:root attribute for Word's rule on a w:cantSplit row taller than the page (its capability
	 *  {@code kept-row-overflow}, fork fop/CR-075).  Here for the reason {@link #WP_JUSTIFICATION_ATTRIBUTE} is.
	 *  @since 17.3.9 */
	static final String KEPT_ROW_OVERFLOW_ATTRIBUTE = "kept-row-overflow";

	/** The fo:root attribute for Word's rule on a page's last line above a footnote area in mode 15, its whole
	 *  height counted (its capability {@code footnote-line-leading}, fork fop/CR-078; bridge round gold-w18: modes 11
	 *  and 14 count its text).  Here for the reason {@link #WP_JUSTIFICATION_ATTRIBUTE} is.  @since 17.3.9 */
	static final String FOOTNOTE_LINE_LEADING_ATTRIBUTE = "footnote-line-leading";

	static String wpJustificationAllowance() {
		String v = System.getProperty(WP_JUSTIFICATION_ALLOWANCE);
		if (v == null) v = org.docx4j.Docx4jProperties.getProperty(WP_JUSTIFICATION_ALLOWANCE);
		return v == null || v.trim().isEmpty() ? "3.9%" : v.trim();
	}

	/** @since 17.1.0 */
	static void lineBoxAttributes(Document doc, int compatibilityMode,
			org.docx4j.model.HyphenationSettings hyphenation,
			org.docx4j.model.CompatibilityOptions compat) {
		String ns = extensionNamespace();
		boolean declared = false;
		Element root = doc.getDocumentElement();
		if (ns != null && root != null && isFo(root, "root")) {
			if (compatibilityMode < 15) {
				root.setAttributeNS(XMLNS, "xmlns:docx4j", ns);
				declared = true;
				root.setAttributeNS(ns, "docx4j:space-shrink", "0");
				// WordPerfect 6.x justification (17.3.9): below mode 15, w:wpJustification lets a justified line keep
				// a word overflowing it by up to the allowance, letters as well as spaces giving way
				if (compat != null && compat.is(org.docx4j.model.CompatibilityOptions.Flag.WP_JUSTIFICATION)
						&& FopCapabilities.has(FopCapabilities.Capability.WP_JUSTIFICATION)) {
					root.setAttributeNS(ns, "docx4j:" + WP_JUSTIFICATION_ATTRIBUTE, wpJustificationAllowance());
				}
				// a w:cantSplit row taller than the page: Word's rule below mode 15 (gold-w7), the renderer's
				// contentLoss setting deciding whether to follow it (fork fop/CR-075)
				if (FopCapabilities.has(FopCapabilities.Capability.KEPT_ROW_OVERFLOW)) {
					root.setAttributeNS(ns, "docx4j:" + KEPT_ROW_OVERFLOW_ATTRIBUTE, "true");
				}
			} else if (FopCapabilities.has(FopCapabilities.Capability.FOOTNOTE_LINE_LEADING)) {
				// above a footnote area Word fits the page's last line by its whole height in mode 15 only (gold-w18)
				root.setAttributeNS(XMLNS, "xmlns:docx4j", ns);
				declared = true;
				root.setAttributeNS(ns, "docx4j:" + FOOTNOTE_LINE_LEADING_ATTRIBUTE, "true");
			}
			if (hyphenation != null && anyBlockHyphenates(doc)) {
				if (!declared) {
					root.setAttributeNS(XMLNS, "xmlns:docx4j", ns);
					declared = true;
				}
				root.setAttributeNS(ns, "docx4j:" + org.docx4j.fop.wordlayout.WordLayoutElementMapping.HYPHENATION_ZONE,
						Integer.toString(hyphenation.getZoneTwips()));
				if (hyphenation.getConsecutiveLimit() > 0) {
					root.setAttributeNS(ns, "docx4j:" + org.docx4j.fop.wordlayout.WordLayoutElementMapping.HYPHEN_LIMIT,
							Integer.toString(hyphenation.getConsecutiveLimit()));
				}
				if (hyphenation.isDoNotHyphenateCaps()) {
					root.setAttributeNS(ns, "docx4j:" + org.docx4j.fop.wordlayout.WordLayoutElementMapping.HYPHENATE_CAPS, "false");
				}
			}
			/* w:compat/w:noTabHangInd, which the line manager reads: off in every
			 * compatibility mode, so it is written only for a document which states it.
			 * @since 17.1.0 */
			/* Below mode 15 a tab reaching a custom left stop past its cell's edge stays on its
			 * line.  Probe tab-trailing-narrow-cell (Word's goldens of 5 November 2026): "0<tab>", a
			 * stop at 720 in a cell 13pt wide inside, one line at mode 12, two at mode 15; a stop of
			 * the default grid breaks at both.  Corpus document 4083's date row, 11pt too tall.
			 * Mode 14 is not measured, nor the body.  @since 17.3.6 */
			if (compat.mode() < 15 && hook(FopCapabilities.Capability.TAB_PAST_CELL)) {
				if (!declared) {
					root.setAttributeNS(XMLNS, "xmlns:docx4j", ns);
					declared = true;
				}
				root.setAttributeNS(ns, "docx4j:"
						+ org.docx4j.fop.wordlayout.WordLayoutElementMapping.TAB_PAST_CELL, "true");
			}
			if (compat.is(org.docx4j.model.CompatibilityOptions.Flag.NO_TAB_HANG_IND)) {
				if (!declared) {
					root.setAttributeNS(XMLNS, "xmlns:docx4j", ns);
					declared = true;
				}
				root.setAttributeNS(ns, "docx4j:"
						+ org.docx4j.fop.wordlayout.WordLayoutElementMapping.NO_TAB_HANG_IND, "true");
			}
		}
		// the runs' document fonts (RunFontSelector.HINT_FONT), for the line manager's per-run metrics
		for (Element span : elements(doc, "inline")) {
			String font = span.getAttribute(org.docx4j.fonts.RunFontSelector.HINT_FONT);
			if (font.length() == 0) continue;
			span.removeAttribute(org.docx4j.fonts.RunFontSelector.HINT_FONT);
			if (ns == null) continue;
			if (!declared) {
				doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
				declared = true;
			}
			span.setAttributeNS(ns, "docx4j:font", font);
		}
		// and the small-caps spans' scale (RunFontSelector.HINT_SMALL_CAPS), so the line
		// manager can size the line from the run's declared size.  @since 17.1.0
		for (Element span : elements(doc, "inline")) {
			String scale = span.getAttribute(org.docx4j.fonts.RunFontSelector.HINT_SMALL_CAPS);
			if (scale.length() == 0) continue;
			span.removeAttribute(org.docx4j.fonts.RunFontSelector.HINT_SMALL_CAPS);
			if (ns == null) continue;
			if (!declared) {
				doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
				declared = true;
			}
			span.setAttributeNS(ns, "docx4j:" + org.docx4j.fop.wordlayout.WordLayoutElementMapping.SMALL_CAPS, scale);
		}
		// a run's text effect and the room it takes (TextEffectsFo), on its inline, the room on an empty paragraph's
		// block, for the renderer's painter and Word line (fop/CR-043); a run formatted as its previous sibling run
		// takes that run's id, Word drawing the two as one (wb80-15).  @since 17.3.7
		java.util.Map<Element, String> effectKeys = new java.util.HashMap<Element, String>();
		for (Element el : elements(doc, "inline")) {
			String key = el.getAttribute(TextEffectsFo.HINT_TEXT_EFFECT_KEY);
			if (key.length() == 0) continue;
			el.removeAttribute(TextEffectsFo.HINT_TEXT_EFFECT_KEY);
			effectKeys.put(el, key);
			Node prev = el.getPreviousSibling();
			while (prev != null && prev.getNodeType() == Node.TEXT_NODE && prev.getNodeValue().trim().isEmpty()) prev = prev.getPreviousSibling();
			if (prev instanceof Element && key.equals(effectKeys.get(prev))) {
				String id = ((Element) prev).getAttribute(TextEffectsFo.HINT_TEXT_EFFECT);
				if (id.length() > 0) el.setAttribute(TextEffectsFo.HINT_TEXT_EFFECT, id);
			}
		}
		for (String kind : new String[] { "inline", "block" }) {
			for (Element el : elements(doc, kind)) {
				for (String[] h : new String[][] {
						{ TextEffectsFo.HINT_TEXT_EFFECT, TextEffectsFo.TEXT_EFFECT },
						{ TextEffectsFo.HINT_EFFECT_ROOM, TextEffectsFo.EFFECT_ROOM } }) {
					String v = el.getAttribute(h[0]);
					if (v.length() == 0) continue;
					el.removeAttribute(h[0]);
					if (ns == null) continue;
					if (!declared) {
						doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
						declared = true;
					}
					el.setAttributeNS(ns, "docx4j:" + h[1], v);
				}
			}
		}
		// the tab leaders and, on their paragraph's block, the stops they are laid out
		// against (XsltFOFunctions.tabToFO / applyTabStopHints).  @since 17.0.5
		for (Element leader : elements(doc, "leader")) {
			String kind = leader.getAttribute(HINT_TAB);
			if (kind.length()==0) continue;
			leader.removeAttribute(HINT_TAB);
			if (ns == null) continue;
			if (!declared) {
				doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
				declared = true;
			}
			leader.setAttributeNS(ns, "docx4j:tab", kind);
		}
		// and the stretching leader of a table-of-contents entry, which the line manager
		// does not lay out but does put on Word's grid.  @since 17.2.0
		for (Element leader : elements(doc, "leader")) {
			String kind = leader.getAttribute(HINT_TOC_LEADER);
			if (kind.length()==0) continue;
			leader.removeAttribute(HINT_TOC_LEADER);
			if (ns == null) continue;
			if (!declared) {
				doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
				declared = true;
			}
			leader.setAttributeNS(ns,
					"docx4j:" + org.docx4j.fop.wordlayout.WordLayoutElementMapping.TOC_LEADER, kind);
		}
		// and the shape of a page-number citation's last known number.  @since 17.3.1
		for (Element citation : elements(doc, "page-number-citation")) {
			String shape = citation.getAttribute(HINT_CITATION_PLACEHOLDER);
			if (shape.length()==0) continue;
			citation.removeAttribute(HINT_CITATION_PLACEHOLDER);
			if (ns == null) continue;
			if (!declared) {
				doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
				declared = true;
			}
			citation.setAttributeNS(ns,
					"docx4j:" + org.docx4j.fop.wordlayout.WordLayoutElementMapping.PLACEHOLDER, shape);
		}
		// a list item's label block carries the w:suff separator, which the line manager
		// writes into the text layer as Word's space glyph.  @since 17.2.0
		for (Element block : elements(doc, "block")) {
			String suffix = block.getAttribute(HINT_LABEL_SUFFIX);
			if (suffix.length() == 0) continue;
			block.removeAttribute(HINT_LABEL_SUFFIX);
			if (ns == null) continue;
			if (!declared) {
				doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
				declared = true;
			}
			block.setAttributeNS(ns, "docx4j:"
					+ org.docx4j.fop.wordlayout.WordLayoutElementMapping.LABEL_SUFFIX, suffix);
		}
		for (Element block : elements(doc, "block")) {
			String tabs = block.getAttribute(HINT_TABS);
			boolean hasTabs = block.hasAttribute(HINT_TABS);
			String tabDefault = block.getAttribute(HINT_TAB_DEFAULT);
			String tabInd = block.getAttribute(HINT_TAB_IND);
			for (String hint : TAB_HINTS) block.removeAttribute(hint);
			if (ns != null && hasTabs) {
				if (!declared) {
					doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
					declared = true;
				}
				block.setAttributeNS(ns, "docx4j:tabs", tabs);
				block.setAttributeNS(ns, "docx4j:tab-default", tabDefault);
				block.setAttributeNS(ns, "docx4j:tab-ind", tabInd);
			}
			String box = block.getAttribute(HINT_LINE_BOX);
			String baseline = block.getAttribute(HINT_BASELINE);
			String rule = block.getAttribute(HINT_LINE_RULE);
			String multiple = block.getAttribute(HINT_LINE_MULTIPLE);
			String labelAscent = block.getAttribute(HINT_LABEL_ASCENT);
			block.removeAttribute(HINT_LINE_BOX);
			block.removeAttribute(HINT_BASELINE);
			block.removeAttribute(HINT_LINE_RULE);
			block.removeAttribute(HINT_LINE_MULTIPLE);
			block.removeAttribute(HINT_LABEL_ASCENT);
			block.removeAttribute(HINT_AUTO_CUT);
			if (ns == null || box.length() == 0) continue;
			if (!declared) {
				doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
				declared = true;
			}
			block.setAttributeNS(ns, "docx4j:line-box", box.endsWith("pt") ? box : box + "pt");
			if (baseline.length() > 0) block.setAttributeNS(ns, "docx4j:baseline", baseline.endsWith("pt") ? baseline : baseline + "pt");
			if (rule.length() > 0) block.setAttributeNS(ns, "docx4j:line-rule", rule);
			if (multiple.length() > 0 && "auto".equals(rule)) block.setAttributeNS(ns, "docx4j:"
					+ org.docx4j.fop.wordlayout.WordLayoutElementMapping.LINE_MULTIPLE, multiple);
			if (labelAscent.length() > 0) block.setAttributeNS(ns, "docx4j:label-ascent", labelAscent);
		}
	}

	private static volatile List<org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer> customizers;

	/** The extension namespace a loaded FopFactoryCustomizer supports, or null.
	 *  (The customizers are found once; each is still asked every time, since whether
	 *  it wants the attributes is a docx4j property the caller may change.) */
	public static String extensionNamespace() {
		List<org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer> loaded = customizers;
		if (loaded == null) {
			loaded = new ArrayList<>();
			try {
				for (org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer c
						: java.util.ServiceLoader.load(org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer.class)) {
					loaded.add(c);
				}
			} catch (java.util.ServiceConfigurationError e) {
				log.warn("FopFactoryCustomizer lookup failed: " + e.getMessage());
			}
			customizers = loaded;
		}
		for (org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer c : loaded) {
			String ns = c.extensionNamespace();
			if (ns != null) return ns;
		}
		return null;
	}

	// ------------------------------------------------------------ 0a. anchored pictures

	public static final String HINT_ANCHOR = "docx4j-anchor";
	/** @since 17.0.5 */
	public static final String HINT_ANCHOR_W = "docx4j-anchor-w";
	/** @since 17.0.5 */
	public static final String HINT_ANCHOR_H = "docx4j-anchor-h";
	/** @since 17.0.5 */
	public static final String HINT_ANCHOR_X = "docx4j-anchor-x";
	/** "page:" from the page top, "p:" from the anchor paragraph's top, or (a VML text box
	 *  relative to the text, 17.3.1; a DrawingML anchor relative to its paragraph, 17.3.8)
	 *  "t:" from its top before its space-before; in pt.
	 *  @since 17.0.5 */
	public static final String HINT_ANCHOR_Y = "docx4j-anchor-y";
	/** @since 17.0.5 */
	public static final String HINT_ANCHOR_COL = "docx4j-anchor-col";
	/** A VML box's mso-position-horizontal-relative, "text" where it states none.  @since 17.3.6 */
	public static final String HINT_ANCHOR_HREF = "docx4j-anchor-href";
	/** @since 17.0.5 */
	public static final String HINT_ANCHOR_ML = "docx4j-anchor-ml";

	/** On a text box's fo:block-container: its start inset (with half its stroke), which
	 *  an explicit start-indent inside it has to be moved in by.
	 *  @see #textBoxStartIndents(Document)  @since 17.3.1 */
	public static final String HINT_TEXTBOX_START = "docx4j-textbox-start";
	/** On a text box Word wraps square, tight or through - text may run beside it: its wrap
	 *  distances left, right and bottom in pt, and the side text may take ("both", "left",
	 *  "right" or "largest").  @see #textBesideBand  @since 17.3.1 */
	public static final String HINT_TEXTBOX_BESIDE = "docx4j-textbox-beside";
	/** An anchor in a table cell: where Word puts it, measured from the cell
	 *  (WordXmlPictureE20.HINT_ANCHOR_CELL; {@link #placeInCell}).  @since 17.3.3 */
	public static final String HINT_ANCHOR_CELL = "docx4j-anchor-cell";
	/** A square, tight or through wrap's side (WordXmlPictureE20.HINT_ANCHOR_SIDES).  @since 17.3.3 */
	public static final String HINT_ANCHOR_SIDES = "docx4j-anchor-sides";
	/** Which wrap text may run beside: "square", "tight" or "through" (WordXmlPictureE20.HINT_ANCHOR_WRAP).
	 *  @since 17.3.7 */
	public static final String HINT_ANCHOR_WRAP = "docx4j-anchor-wrap";
	/** An anchor its cell lays out and wraps the cell's text round: how far below its foot the
	 *  cell's text reaches (WordXmlPictureE20.HINT_ANCHOR_CELL_FOOT; {@link #growRowToContain}).
	 *  @since 17.3.3 */
	public static final String HINT_ANCHOR_CELL_FOOT = "docx4j-anchor-cell-foot";
	/** A square or top-and-bottom wrap's effect extent, "l t r b" in pt
	 *  (WordXmlPictureE20.HINT_ANCHOR_EFFECT), which Word's wrap adds to the object's box.
	 *  @since 17.3.7 */
	public static final String HINT_ANCHOR_EFFECT = "docx4j-anchor-effect";
	/** A box positioned relative to the margin: "&lt;edge&gt; &lt;top&gt; &lt;bottom&gt;", the edge of the margin box its
	 *  "page:" top was aligned to ("top", "center" or "bottom") and that box, the stated margins, in pt from the page's
	 *  top (WordXmlPictureE20.HINT_ANCHOR_MARGIN_Y; {@link FOTextBoxes#createVmlContainer}), which {@link #marginY}
	 *  writes as {@code docx4j:margin-y} and {@code docx4j:margin-box} for a renderer with
	 *  {@link FopCapabilities.Capability#MARGIN_Y}.  @since 17.3.7 */
	public static final String HINT_ANCHOR_MARGIN_Y = "docx4j-anchor-margin-y";
	/** On a header's or footer's VML group, which is anchored as one not wrapped (its height would be the region's): its
	 *  wrap all the same, "topAndBottom" or "square", for {@link #regionPlace} (FOShapes; CR-086 phase 4b).
	 *  @since 17.3.7 */
	public static final String HINT_ANCHOR_REGION_WRAP = "docx4j-anchor-region-wrap";
	/** "0" where a DrawingML anchor says allowOverlap="0" (WordXmlPictureE20.HINT_ANCHOR_OVERLAP), written on a marked
	 *  band as {@code docx4j:allow-overlap="0"} (fop/CR-050).  @since 17.3.7 */
	public static final String HINT_ANCHOR_OVERLAP = "docx4j-anchor-overlap";
	/** A tight or through wrap's polygon, "x y x y ..." in 21600ths of the extent (WordXmlPictureE20.HINT_ANCHOR_POLYGON).
	 *  @since 17.3.9 */
	public static final String HINT_ANCHOR_POLYGON = "docx4j-anchor-polygon";
	/** A DrawingML anchor's relativeHeight (WordXmlPictureE20.HINT_ANCHOR_Z), for {@link #paintKey}.  @since 17.3.9 */
	public static final String HINT_ANCHOR_Z = "docx4j-anchor-z";
	/** On a drawing's zero-height holder, from its placing until {@link #stripHints}: its {@link #paintKey}, which the
	 *  drawing's own hints no longer give once it is placed.  @since 17.3.9 */
	private static final String HINT_PAINT = "docx4j-paint";
	private static final String[] ANCHOR_HINTS = { HINT_ANCHOR, HINT_ANCHOR_W, HINT_ANCHOR_H,
			HINT_ANCHOR_X, HINT_ANCHOR_Y, "docx4j-anchor-dist", "docx4j-anchor-behind",
			HINT_ANCHOR_COL, HINT_ANCHOR_ML, HINT_TEXTBOX_BESIDE, HINT_ANCHOR_CELL, HINT_ANCHOR_SIDES,
			HINT_ANCHOR_CELL_FOOT, HINT_ANCHOR_HREF, HINT_ANCHOR_EFFECT, HINT_ANCHOR_WRAP, HINT_ANCHOR_MARGIN_Y,
			HINT_ANCHOR_REGION_WRAP, HINT_ANCHOR_OVERLAP, HINT_ANCHOR_POLYGON, HINT_ANCHOR_Z };

	/** Tests only: whether the renderer has {@link FopCapabilities.Capability#MARGIN_Y}, null to ask it.  @since 17.3.7 */
	static Boolean marginYForTest;

	/** Tests only: what {@link #obstaclesInTheLine} answers, null to ask the renderer.  @since 17.3.3 */
	static Boolean obstaclesForTest;
	/** Tests only: whether the renderer has fork CR-038's hooks, null to ask it.  @since 17.3.6 */
	static Boolean boxAndTabHooksForTest;

	private static boolean hook(FopCapabilities.Capability capability) {
		return boxAndTabHooksForTest != null ? boxAndTabHooksForTest : FopCapabilities.has(capability);
	}

	/**
	 * Whether a positioned container may carry {@code fox:wrap} (CR-032 phase 5): on fop/CR-024's
	 * renderer ({@link FopCapabilities.Capability#OBSTACLES_IN_THE_LINE}), unless
	 * {@code docx4j.convert.out.fo.wrapPageAnchored=false}.  @since 17.3.3
	 */
	static boolean obstaclesInTheLine() {
		if (obstaclesForTest != null) return obstaclesForTest;
		return FopCapabilities.has(FopCapabilities.Capability.OBSTACLES_IN_THE_LINE)
				&& org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.wrapPageAnchored", true);
	}

	/** Tests only: what {@link #staticContentWrap} answers, null to ask the renderer.  @since 17.3.9 */
	static Boolean staticContentWrapForTest;

	/**
	 * Whether a header's or footer's text frame set on the next paragraph's line may carry {@code fox:wrap}, so that
	 * the paragraph's lines are laid round it: on fop/CR-087's renderer
	 * ({@link FopCapabilities.Capability#STATIC_CONTENT_WRAP}), unless
	 * {@code docx4j.convert.out.fo.wrapPageAnchored=false}.  @since 17.3.9 (CR-099 phase 6)
	 */
	static boolean staticContentWrap() {
		if (staticContentWrapForTest != null) return staticContentWrapForTest;
		return FopCapabilities.has(FopCapabilities.Capability.STATIC_CONTENT_WRAP)
				&& org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.wrapPageAnchored", true);
	}

	/** Tests only: whether the renderer has the fork's line segments, null to ask it.  @since 17.3.7 */
	static Boolean lineSegmentsForTest;

	/**
	 * Whether a picture anchored in its paragraph and wrapped square on both sides is written as an obstacle
	 * (fork CR-024 phase B, {@link FopCapabilities.Capability#LINE_SEGMENTS}), where the fork's obstacles are
	 * written at all ({@link #obstaclesInTheLine()}).  @since 17.3.7
	 */
	static boolean lineSegments() {
		if (lineSegmentsForTest != null) return lineSegmentsForTest;
		return FopCapabilities.has(FopCapabilities.Capability.LINE_SEGMENTS) && obstaclesInTheLine();
	}

	/**
	 * Word wraps the page's text round an object it positions against the page or the margin:
	 * beside it where it leaves room ({@code square}, on the side its wrapText names) or below it
	 * ({@code top-and-bottom}), the object's rectangle grown by its distances from the text, and
	 * lines laid before its anchor on that page as well as after (probes picture-page-square and
	 * table-floating-page-after, Word 365, 2026-10-15: the lines crossing a 150 x 100pt picture at
	 * 373.3/200 stop at its left less distL, 364.3; a full-width table at tblpY 150pt after seven
	 * paragraphs has the paragraph crossing it continue below it).  On fop/CR-024's renderer the
	 * positioned container says so: {@code fox:wrap}, {@code fox:wrap-sides} and
	 * {@code fox:wrap-distances} (before after start end).  Where it did not, the text ran under
	 * the object (pictures, text boxes, frames that let text beside them) or docx4j guessed a band
	 * (a frame that does not, a table in the lower half) or left the object in the flow (a table
	 * with content before it in the upper half).  @since 17.3.3 (CR-032 phase 5)
	 */
	private static void wrapAround(Element container, String wrap, String sides,
			double before, double after, double start, double end) {
		container.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:wrap", wrap);
		if ("square".equals(wrap) && sides != null && sides.length() > 0) {
			container.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:wrap-sides", sides);
		}
		container.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:wrap-distances",
				pt(Math.max(0, before)) + " " + pt(Math.max(0, after)) + " " + pt(Math.max(0, start)) + " " + pt(Math.max(0, end)));
	}

	/** Whether the element is in a list item's label or body.  @since 17.3.7 */
	private static boolean inListItem(Element el) {
		for (Node n = el.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			if (isFo((Element) n, "list-item")) return true;
		}
		return false;
	}

	/** Whether the element is in the body's flow: not in a header or footer, a table cell, a
	 *  footnote or a float, where the fork's obstacles do not reach.  @since 17.3.3 */
	private static boolean inBodyFlow(Element el) {
		for (Node n = el.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			Element e = (Element) n;
			if (isFo(e, "flow")) return true;
			if (isFo(e, "static-content") || isFo(e, "table-cell") || isFo(e, "footnote-body")
					|| isFo(e, "float")) {
				return false;
			}
		}
		return false;
	}

	// ------------------------------------------------------------ 0d. a header's or footer's wrapped shape

	/** Tests only: what {@link #regionWrappedShapes} answers, null to ask the renderer.  @since 17.3.7 */
	static Boolean regionWrappedShapesForTest;

	/**
	 * Whether a header's or footer's wrapped shape may carry {@code fox:wrap}: on fop/CR-048's renderer
	 * ({@link FopCapabilities.Capability#REGION_WRAPPED_SHAPES}), where it measures the regions' extents
	 * ({@link LayoutMasterSetBuilder#measuredRegionExtents()}), which is what the marker reads.  @since 17.3.7
	 */
	static boolean regionWrappedShapes() {
		if (regionWrappedShapesForTest != null) return regionWrappedShapesForTest;
		return FopCapabilities.has(FopCapabilities.Capability.REGION_WRAPPED_SHAPES)
				&& LayoutMasterSetBuilder.measuredRegionExtents();
	}

	/** Tests only: what {@link #regionLinesWrap()} answers, null to ask the renderer.  @since 17.3.9 */
	static Boolean regionLinesWrapForTest;

	/** Whether the renderer lays a header's or footer's lines round its marked drawings
	 *  ({@link FopCapabilities.Capability#REGION_LINES_WRAP}, fop/CR-103 phase 2).  @since 17.3.9 */
	static boolean regionLinesWrap() {
		if (regionLinesWrapForTest != null) return regionLinesWrapForTest;
		return FopCapabilities.has(FopCapabilities.Capability.REGION_LINES_WRAP);
	}

	/**
	 * Whether a header's or footer's drawing Word wraps square, narrow enough for text beside it, is written for
	 * {@link #regionLinesWrap()}: from mode 15, where Word lays the region's own lines round it as the body's round a
	 * body drawing (round floats0 group 6: fz49's centred lines 1 to 3 in the room beside a 100 x 40 shape, fz51's lines
	 * 1 and 2 beside one 20 above its paragraph; floats1 J: two segments; regionwrap1: a header's shape placed on the
	 * page as one placed from its paragraph, fz323 and fz324 line for line; each segment centring its own text).  Below
	 * mode 15 Word lays the region's text as though the shape weren't there (regionPlace).  Not: one in a table cell
	 * (CR-087's path, anchorTextBox and anchorImage's regionCellSquare), one placed against the margin
	 * (docx4j:margin-y), a footer's placed on the page (fop/CR-103 decision 12), a wide one (regionBand reserves its
	 * band).  @since 17.3.9
	 */
	static boolean regionLinesWrapHere(Element para, Element shape, boolean pageY, int compatibilityMode) {
		if (compatibilityMode < 15 || !regionLinesWrap()) return false;
		String flow = staticContentFlowName(para);
		if (flow == null) return false;
		boolean header = flow.startsWith("xsl-region-before");
		if (!header && !flow.startsWith("xsl-region-after")) return false;
		if (ancestorCell(para) != null || (shape != null && ancestorCell(shape) != null)) return false;
		if (shape != null && shape.getAttribute(HINT_ANCHOR_MARGIN_Y).trim().length() > 0) return false;
		return !pageY || header;
	}

	/** Tests only: what {@link #regionShapeObstacles} answers, null to ask the renderer.  @since 17.3.9 */
	static Boolean regionShapeObstaclesForTest;

	/**
	 * Whether a header's or footer's wrapped shape lying in the body's area may carry {@code fox:wrap}, so that the
	 * body's lines go round it on every page: on a renderer with
	 * {@link FopCapabilities.Capability#REGION_SHAPE_OBSTACLES}, where it measures the regions' extents
	 * ({@link LayoutMasterSetBuilder#measuredRegionExtents()}), unless
	 * {@code docx4j.convert.out.fo.wrapPageAnchored=false}.  @since 17.3.9
	 */
	static boolean regionShapeObstacles() {
		if (regionShapeObstaclesForTest != null) return regionShapeObstaclesForTest;
		return FopCapabilities.has(FopCapabilities.Capability.REGION_SHAPE_OBSTACLES)
				&& LayoutMasterSetBuilder.measuredRegionExtents()
				&& org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.wrapPageAnchored", true);
	}

	/**
	 * Whether a header's or footer's wrapped shape is an obstacle in the body: one whose band (the shape grown by its
	 * distances above and below) lies in the body's area, clear of its own region's text.  Word lays the body's lines
	 * round it on every page which has that header or footer, exactly as round the same shape anchored in the body and
	 * placed there: a line its band meets is set at the band's foot, or beside it where it is wrapped square (tight,
	 * through) and leaves room; the region's own text is as without it.
	 *
	 * <p>Measured (A4, margins 72, header and footer at 35.4, Aptos 12 single, 14.65pt lines).  Round regionshape,
	 * rf06, Word for Mac and for Windows alike: a footer's shape from 720 to 750, the column's width, wrapped square: on
	 * every page a body line whose foot is at 720.0 is set (baseline 716.64) and one whose foot is at 720.4 is at the
	 * shape's foot (761.28, its top at 750); the footer's line at 803.04, as without the shape.  Round regionobst
	 * (word_region_obstacle_probes.py, Word for Mac alone, 2026-12-14; a shape from 400 to 450; body baselines): square
	 * or top and bottom, the column's width or (top and bottom) 100pt: 386.64, then 461.28 (ro01, 02, 04); 9pt above
	 * and below: 386.64, 470.40 (ro08); square, tight or through, 100pt wide at the left: the lines at their pitch,
	 * 401.28 to 459.84 from x 181 (the shape's right and its 9pt), 474.48 from 72 (ro03, 06, 07); mid-column (250 to
	 * 350): in two segments, to 241 and from 359 (ro16); not wrapped: under it (ro05).  The same shape anchored in the
	 * first body paragraph: the same lines to 0.01pt (ro09, 10, 19).  A header's the same (ro11, 12, 20), and one
	 * placed against its paragraph (a footer's 391.85 above it, ro13; a header's 364.6 below, ro14) or the margin
	 * (ro15), and in mode 14 (ro17; mode 12, a header's, p4b-08).  A footer's narrow square shape across the body's
	 * foot (750 to 790, ro18; 760 to the footer's foot, rf09): the body's lines beside it, from x 181, to the margin's
	 * foot.</p>
	 *
	 * <p>So, on a renderer which makes a marked container in static content an obstacle to the body
	 * ({@link #regionShapeObstacles()}), such a shape is positioned where it was, taking no room in its region, and
	 * marked ({@code fox:wrap}, its sides and distances) as a page-anchored one in the body is.  Without that renderer
	 * nothing changes: a footer's is drawn over the body's lines, and a header's below its own lines from mode 15 has
	 * its band reserved in the header ({@link #regionBand}), which puts the whole body below it.  Which shapes: a
	 * header's whose band begins at or below the body's top (the margin's, or the header's text's foot where that is
	 * lower); a footer's whose band ends at or above the body's foot; and, with {@code beside}, a square one narrow
	 * enough for text beside it which lies across that edge (the others across it move the edge: {@link #regionPlace},
	 * {@link #regionBandOnPage}).  Not: a shape in a table cell, a region holding anything but paragraphs.</p>
	 *
	 * @param wrap Word's wrap: "topAndBottom" or "square" (square, tight and through)
	 * @param narrow whether the shape is narrow enough for text beside it
	 * @param beside whether a narrow square shape across the body's edge counts
	 * @param off the shape's top: on the page where pageY, else from its paragraph's top
	 * @param before its band above it
	 * @param after its band below it
	 * @since 17.3.9
	 */
	static boolean regionObstacle(Element para, Element shape, String wrap, boolean narrow, boolean beside,
			boolean pageY, double off, double h, double before, double after) {
		boolean square = "square".equals(wrap);
		if (!"topAndBottom".equals(wrap) && !square) return false;
		if (!regionShapeObstacles()) return false;
		String flow = staticContentFlowName(para);
		if (flow == null) return false;
		boolean header = flow.startsWith("xsl-region-before");
		if (!header && !flow.startsWith("xsl-region-after")) return false;
		if (ancestorCell(para) != null || (shape != null && ancestorCell(shape) != null)) return false;
		Element rb = regionBody(para);
		if (rb == null || !(rb.getParentNode() instanceof Element)) return false;
		Element spm = (Element) rb.getParentNode();
		double pageH = lengthPt(spm.getAttribute("page-height"));
		if (pageH <= 0) return false;
		double above = regionHeightPt(para, true), from = regionHeightPt(para, false);
		if (Double.isNaN(above) || Double.isNaN(from)) return false;
		double regionTop = lengthPt(spm.getAttribute("margin-top"));
		double regionFoot = pageH - lengthPt(spm.getAttribute("margin-bottom"));
		// the body's area as the margins and the region's own text leave it
		double bodyTop = regionTop + lengthPt(rb.getAttribute("margin-top"));
		double bodyFoot = regionFoot - lengthPt(rb.getAttribute("margin-bottom"));
		if (header) bodyTop = Math.max(bodyTop, regionTop + above + from);
		else bodyFoot = Math.min(bodyFoot, regionFoot - above - from);
		double top = pageY ? off : header ? regionTop + above + off : regionFoot - from + off;
		double bandTop = top - before, bandFoot = top + h + after;
		if (bandFoot <= bodyTop + 0.01 || bandTop >= bodyFoot - 0.01) return false;   // not in the body's area
		boolean clear = header ? bandTop >= bodyTop - 0.01 : bandFoot <= bodyFoot + 0.01;
		return clear || (beside && square && narrow);
	}

	/**
	 * Whether a shape's box, grown by its side distances, lies wholly to one side of the column: left of its start or
	 * right of its end (Word's round regionobst2).
	 *
	 * @param x the shape's left from the column's start
	 * @param w its width
	 * @param distL its distance on the left
	 * @param distR its distance on the right
	 * @param col the column's width
	 * @since 17.3.9
	 */
	static boolean missesColumn(double x, double w, double distL, double distR, double col) {
		return x + w + distR <= 0.01 || x - distL >= col - 0.01;
	}

	/** Where {@link #regionPlace} puts a shape: fixed on the page at {@code top}, or absolute at {@code top} from its
	 *  paragraph's top.  */
	static final class RegionPlace {
		final boolean fixed;
		final double top;
		RegionPlace(boolean fixed, double top) {
			this.fixed = fixed;
			this.top = top;
		}
	}

	/**
	 * A header's or footer's shape Word wraps, square or top and bottom (CR-086 phase 4b; findings 13.2 to 13.4, 15).
	 * Word lays the region's text out as though the shape weren't there, and keeps the body clear of the shape's band
	 * (the shape grown by its wrap distances above and below): below a header's, above a footer's, a footer's shape
	 * moved up first so that its foot is on the page where it would run off it.  On fop/CR-048's renderer the shape is
	 * positioned, taking no room in its region, and marked ({@code fox:wrap}), and the renderer moves the body's edge
	 * to the band where the band reaches it ({@link #regionWrappedShapes}).  That models only a band that reaches the
	 * body's edge: Word clears a header's band below the margin too, as an obstacle on the page (p4b-04 to 08), which
	 * the region's extent can't say, so such a shape is placed as before (a VML box column-wide, reserving its height
	 * in the region, which puts the body below it and the region's text too).  docx4j estimates where the band is from
	 * the stated margins and a line for each of the region's paragraphs before the shape's (a footer's: from it on);
	 * where the region holds anything else before it (a table), it can't, and the shape is placed as before.
	 *
	 * <p>Not: a shape in a table cell (Word doesn't move the body for a box in a header table's cell, p4b-18 and 19;
	 * the renderer wouldn't count it), one positioned relative to the margin (the renderer moves it with the text's
	 * edge, fop/CR-045, and wouldn't count it; Word's isn't measured), or one in a header or footer from mode 15, where
	 * Word lays the region's text round it as the body's ({@link #regionBand}; CR-086 phase 4c).</p>
	 *
	 * @param wrap Word's wrap: "topAndBottom" or "square" (square, tight and through); anything else is not wrapped
	 * @param off the shape's top: on the page where pageY, else from its paragraph's top
	 * @param before its band above it (its distance, top and bottom's or square's)
	 * @param after its band below it
	 * @return where to put it, or null where it is placed as before
	 * @since 17.3.7
	 */
	static RegionPlace regionPlace(Element para, Element shape, String wrap, boolean pageY, double off, double h,
			double before, double after, int compatibilityMode) {
		if (!"topAndBottom".equals(wrap) && !"square".equals(wrap)) return null;
		if (!regionWrappedShapes()) return null;
		String flow = staticContentFlowName(para);
		if (flow == null) return null;
		boolean header = flow.startsWith("xsl-region-before");
		if (!header && !flow.startsWith("xsl-region-after")) return null;
		if (ancestorCell(para) != null || ancestorCell(shape) != null) return null; // (a picture is out of the tree by now)
		if (pageY && shape.getAttribute(HINT_ANCHOR_MARGIN_Y).trim().length() > 0) return null;
		if (compatibilityMode >= 15) return null; // regionBand
		Element rb = regionBody(para);
		if (rb == null || !(rb.getParentNode() instanceof Element)) return null;
		Element spm = (Element) rb.getParentNode();
		double pageH = lengthPt(spm.getAttribute("page-height"));
		if (pageH <= 0) return null;
		boolean fixed = pageY;
		double boxTop;
		if (header) {
			double regionTop = lengthPt(spm.getAttribute("margin-top"));
			double edge = regionTop + lengthPt(rb.getAttribute("margin-top"));
			if (pageY) {
				boxTop = off;
			} else {
				double above = regionHeightPt(para, true);
				if (Double.isNaN(above)) return null;
				boxTop = regionTop + above + off;
			}
			/* And a header's that would start above the page is moved down onto it, its top at the page's, the mirror
			 * of the footer's (round cr086-phase4b2, findings 16.3: a shape 110pt high, wrapped top and bottom or
			 * square, VML or DrawingML, 25pt above its paragraph at the page's top or 50pt above one at 35.4, or at
			 * -25pt from the page, drawn by Word from 0 to 110 and the body below it, as the shape at 0 is; not
			 * wrapped, it stays above the page, p4c-04; corpus 12363 the same).  */
			if (boxTop < 0) {
				fixed = true;
				off = 0;
				boxTop = 0;
			}
			// the band reaches the body's top, and ends below it
			if (boxTop - before > edge + 0.01 || boxTop + h + after <= edge) return null;
		} else {
			double regionFoot = pageH - lengthPt(spm.getAttribute("margin-bottom"));
			double edge = regionFoot - lengthPt(rb.getAttribute("margin-bottom"));
			if (pageY) {
				boxTop = off;
			} else {
				double from = regionHeightPt(para, false);
				if (Double.isNaN(from)) return null;
				boxTop = regionFoot - from + off;
				/* Word moves a wrapped footer shape that would run off the page up onto it, its foot at the page's
				 * (p4a-40, 41, 43: 200pt at its paragraph's top, 793.1, drawn from 641.9 to 841.9 in DrawingML and
				 * 640.9 to 840.9 in VML; findings 13.3 and 13.4).  Not wrapped, it runs off (p4a-42).  */
				if (boxTop + h > pageH) {
					fixed = true;
					off = pageH - h;
					boxTop = off;
				}
			}
			// the band reaches the body's foot, and begins above it
			if (boxTop + h + after < edge - 0.01 || boxTop - before >= edge) return null;
		}
		return new RegionPlace(fixed, off);
	}

	/**
	 * How far a header's paragraph is below its region's top (above, true), or a footer's top above its region's foot
	 * (false): a line, and the spaces before and after, for each of the region's paragraphs before it (from it on);
	 * NaN where one of them is anything but a paragraph.  @since 17.3.7
	 */
	private static double regionHeightPt(Element para, boolean above) {
		Element top = para;
		while (top.getParentNode() instanceof Element && !isFo((Element) top.getParentNode(), "static-content")) {
			top = (Element) top.getParentNode();
		}
		if (!(top.getParentNode() instanceof Element)) return Double.NaN;
		double sum = 0;
		for (Node n = above ? top.getPreviousSibling() : top; n != null; n = above ? n.getPreviousSibling() : n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			if (!isFo(e, "block") || e.getElementsByTagNameNS(FO_NS, "table").getLength() > 0
					|| e.getElementsByTagNameNS(FO_NS, "list-block").getLength() > 0) {
				return Double.NaN;
			}
			sum += blockHeightPt(e);
		}
		return sum;
	}

	/** Where {@link #regionBand} reserves a band: at the anchor paragraph's top ({@code before} null and not
	 *  {@code atEnd}), before a block after it, or after the region's last.  @since 17.3.7 */
	static final class RegionBand {
		final Element before;
		final boolean atEnd;
		final double height;
		/** regionBandOnPage's: the region's paragraphs and where each one's first line is, below the region's top. */
		List<Element> placed;
		double[] tops;
		RegionBand(Element before, boolean atEnd, double height) {
			this.before = before;
			this.atEnd = atEnd;
			this.height = height;
		}
		void reserve(Document doc, Element para) {
			if (height <= 0) return;
			if (placed != null) {
				/* the region is `height` high, and each of its paragraphs at its place in a positioned container
				 * (above the region's top, in it, or below its foot), in a zero-height holder at the region's top */
				Node region = placed.get(0).getParentNode();
				Element holder = doc.createElementNS(FO_NS, "fo:block-container");
				holder.setAttribute("height", "0pt");
				holder.setAttribute("overflow", "visible");
				holder.setAttribute("start-indent", "0pt");
				holder.setAttribute("end-indent", "0pt");
				region.insertBefore(holder, placed.get(0));
				for (int i = 0; i < placed.size(); i++) {
					Element block = placed.get(i);
					region.removeChild(block);
					Element abs = positioned(doc, block, 0, tops[i], 0, 0);
					abs.setAttribute("right", "0pt");
					holder.appendChild(abs);
				}
				region.appendChild(emptyBox(doc, -1, height));
				return;
			}
			Element space = emptyBox(doc, -1, height);
			if (before != null) before.getParentNode().insertBefore(space, before);
			else if (atEnd) para.getParentNode().appendChild(space);
			else insertAnchorWrapper(para, space);
		}
	}

	/**
	 * A header's or footer's shape from mode 15 that Word wraps top and bottom, or square too wide for text beside it:
	 * Word lays the region's own text round it as the body's (findings 13.1): every line that meets its band (the shape
	 * grown by its distances above and below) goes below it, the lines before it stay, and the region is as tall as
	 * that makes it (CR-086 phase 4c, round cr086-phase4c, findings 17).  Measured, all mode 15: a box at its
	 * paragraph's top takes that paragraph's line below it and the next paragraph's (p4a-51, p4b-21, p4d-01, 02, 05,
	 * 09: square as top and bottom, a narrow box as a wide one, VML, DrawingML, a group and a picture alike, p4d-13,
	 * 14); 16pt down, the line before stays and the next two go below it (p4d-07, 08); a band below the region's last
	 * line leaves its text and puts the body below the band (p4d-10; p4b-20, a box 44.6pt down: the next paragraph's
	 * line stays above it); a shape above the page isn't moved onto it, the lines going below its foot (p4c-07,
	 * p4d-06); the distances grow the band (p4d-11, 12).  A footer's is the same, the footer growing up, its shape
	 * not moved up onto the page (p4d-16, 17, 18).  Mode 14 is mode 12's (p4d-15).
	 *
	 * <p>So the shape is positioned at its offset, not floored at 0, and its band reserved in the region's flow before
	 * the first line it meets: at the anchor paragraph's top where its first line meets the band; else before the
	 * first block after it whose line would, the blocks before it estimated a line each at their pitch (the anchor
	 * paragraph its estimated lines); after the region's last where none does.  Where the band begins within a later
	 * line of the anchor paragraph, the reservation at its top is shorter by the lines above the band, which go below it
	 * instead (anchorImage's rule in the body).  The region's extent, measured by the renderer or by the pre-pass (which
	 * keeps such drawings in mode 15, FOPAreaTreeHelper), counts it, so the body starts below it.  A shape placed on
	 * the page: a footer's is {@link #regionBandOnPage}'s; a header's is taken as one placed against its paragraph at
	 * that height (since 17.3.9; the pre-pass leaves these out).  Not: a shape in a
	 * table cell, one relative to the margin (unmeasured), a square one narrow enough for text beside it
	 * (Word runs the region's text and the body's beside it, p4d-03, 04; docx4j's take no room, as before), one whose
	 * band is taller than the page's body (unmeasured; as the body's).</p>
	 *
	 * @param wrap Word's wrap: "topAndBottom" or "square" (square, tight and through)
	 * @param narrow whether the shape is narrow enough for text beside it
	 * @param off the shape's top from its paragraph's top
	 * @param before its band above it
	 * @param after its band below it
	 * @param col the column's width, for the anchor paragraph's lines
	 * @return where to reserve the band, or null where the shape is placed as before
	 * @since 17.3.7
	 */
	static RegionBand regionBand(Element para, Element shape, String wrap, boolean narrow, boolean pageY, double off,
			double h, double before, double after, double col, int compatibilityMode) {
		if (compatibilityMode < 15) return null;
		boolean square = "square".equals(wrap);
		if (!"topAndBottom".equals(wrap) && !square) return null;
		if (square && narrow) return null;
		String flow = staticContentFlowName(para);
		if (flow == null || !(flow.startsWith("xsl-region-before") || flow.startsWith("xsl-region-after"))) return null;
		if (ancestorCell(para) != null || (shape != null && ancestorCell(shape) != null)) return null;
		if (pageY) {
			/* Placed on the page (the bench's 8f36ed144a; see regionBandOnPage).  One placed
			 * against the margin goes with the body's edge as laid out, which the region's own extent moves: not
			 * measured, and left as before.  */
			if (shape != null && shape.getAttribute(HINT_ANCHOR_MARGIN_Y).trim().length() > 0) return null;
			Element rb = regionBody(para);
			if (rb == null || !(rb.getParentNode() instanceof Element)) return null;
			Element spm = (Element) rb.getParentNode();
			double pageH = lengthPt(spm.getAttribute("page-height"));
			if (pageH <= 0) return null;
			if (flow.startsWith("xsl-region-after")) {
				double regionFoot = pageH - lengthPt(spm.getAttribute("margin-bottom"));
				double bodyFoot = regionFoot - lengthPt(rb.getAttribute("margin-bottom"));   // by the margin
				return regionBandOnPage(para, off - before, off + h + after, regionFoot, bodyFoot, pageH);
			}
			// a header's: from its paragraph's top, as one placed against its paragraph (the header's text starts at
			// the region's top, whatever is on the page)
			double above = regionHeightPt(para, true);
			if (Double.isNaN(above)) return null;
			off -= lengthPt(spm.getAttribute("margin-top")) + above;
		}
		double top = off - before, foot = off + h + after;
		/* One taller than the page's body is placed as before, as the body's is (anchorImage): corpus 12502's
		 * first-page header holds a page-sized picture (mode 15, behind the text, wrapped tight), which Word draws
		 * behind its cover, where reserving it left the body no height.  Word's isn't measured.  */
		double body = bodyHeightPt(para);
		if (body > 0 && foot > body) return null;
		double pitch = linePitchPt(para);
		int above = pitch > 0 ? (int) Math.floor((top + 0.01) / pitch) : 0;
		if (above <= 0) return new RegionBand(null, false, Math.max(0, foot));
		int lines = estimatedLines(para, shape, col);
		if (above < lines) return new RegionBand(null, false, Math.max(0, foot - above * pitch));
		double used = lines * pitch + lengthPt(para.getAttribute("space-after"));
		for (Node n = para.getNextSibling(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			if (takesNoSpace(e)) continue;
			double p = linePitchPt(e);
			if (!isFo(e, "block") || p <= 0 || e.getElementsByTagNameNS(FO_NS, "table").getLength() > 0
					|| e.getElementsByTagNameNS(FO_NS, "list-block").getLength() > 0) {
				return new RegionBand(e, false, Math.max(0, foot - used)); // not estimated: below the band
			}
			double next = used + lengthPt(e.getAttribute("space-before")) + estimatedLines(e, null, col) * p;
			if (next > top + 0.01) return new RegionBand(e, false, Math.max(0, foot - used));
			used = next + lengthPt(e.getAttribute("space-after"));
		}
		return new RegionBand(null, true, Math.max(0, foot - used));
	}

	/**
	 * A footer's shape placed on the page, from mode 15, which Word wraps top and bottom, or square and too wide for
	 * text beside it.  Word lays the footer's own lines round it as the body's - a line which meets the shape's band
	 * goes below it - and a footer is set up from its foot, so a line pushed down makes the footer taller, which
	 * moves its top up, which changes which lines meet the band.  Word does not settle that: it takes three passes,
	 * and uses the second for the body and the third for the footer's text.
	 *
	 * <p>The passes, each laying the footer's lines down from a top T, a line meeting the band put at the band's
	 * foot, h(T) the lines' foot less T: T0 the body's foot by the margin; T1 = the footer's foot - h(T0);
	 * T2 = the footer's foot - h(T1).  <b>The body ends at T1</b> (or at the margin, the higher), and at the band's
	 * top where the band lies across that; <b>the footer's lines are where the pass from T2 puts them</b>, which may
	 * be above the body's foot, over its last lines, or below the footer's own foot.</p>
	 *
	 * <p>Measured (round regionshape, word_region_shape_probes.py, Word for Mac 2026-12-14; A4, the footer's foot
	 * 806.5, the margin's 769.9, 14.65pt lines, a shape 451pt wide), body's foot and the footer's baselines:
	 * a shape from 760 to the footer's foot (rf01): the body to 755.3 (T1 = 806.5 - (806.5 + 14.65 - 769.9)), the
	 * footer's line at 751.92, above the shape (T2 = 740.6, clear of it) and over the body's last 14.65pt; wrapped
	 * top and bottom the same (rf03); two footer paragraphs (rf02): the body to 740.6, the lines at 737.28 and
	 * 751.92; a shape from 780 (rf05): the body to 755.3, the line <em>below</em> the shape and the footer's foot at
	 * 817.68 (T2 = 791.85 meets it); 9pt above the shape (rf08): the body to its band's top, 751, the line at 817.68;
	 * a shape from 740 to 790 (rf07): the body to 740, the line at 801.36, below it; to the page's foot (rf10): the
	 * line off the page.  Not wrapped (rf04), or narrow (rf09): the margin's foot, the line at 803.04.  A bench
	 * document (8f36ed144a, reduced in twelve variants): a group from 756.35 to its footer's foot (828.95), the margin's
	 * 752.1, a 14.49pt line: the body to 737.6 (a line at 731.28 set, one at 746.16 carried); two paragraphs, 723.1;
	 * the group 40pt higher, the band's top, 716.35; 10pt lower, the margin's - the line from 752.1 clears a shape
	 * from 766.35 by its text (13.43pt), where its 14.49pt of line spacing would not, so a line is taken to meet the
	 * band by its font's own line, not its spacing.</p>
	 *
	 * <p>So the footer is given the height which ends the body there, and each of its paragraphs set at its place
	 * ({@link RegionBand#placed}), a line to a paragraph (its lines are not known here).  Only where the renderer
	 * measures the regions' extents; the extent pre-pass leaves such a drawing out.  Not: a band wholly above the
	 * body's foot (an obstacle in the body: rf06, where Word moves the body's own lines; {@link #regionObstacle}, which
	 * needs a renderer that makes it one), a region holding a table,
	 * a footer taller than a third of the page.</p>
	 *
	 * @param bandTop the band's top on the page (the shape's less its distance above)
	 * @param bandFoot the band's foot on the page
	 * @param regionFoot the footer's foot on the page
	 * @param bodyFoot the body's foot by the margin
	 * @since 17.3.9
	 */
	private static RegionBand regionBandOnPage(Element para, double bandTop, double bandFoot, double regionFoot,
			double bodyFoot, double pageH) {
		if (!LayoutMasterSetBuilder.measuredRegionExtents()) return null;
		Element first = para;
		while (first.getParentNode() instanceof Element && !isFo((Element) first.getParentNode(), "static-content")) {
			first = (Element) first.getParentNode();
		}
		if (!(first.getParentNode() instanceof Element)) return null;
		List<Element> blocks = new ArrayList<Element>();
		for (Element e : childElements((Element) first.getParentNode())) {
			if (takesNoSpace(e)) continue;
			if (!isFo(e, "block") || linePitchPt(e) <= 0 || e.getElementsByTagNameNS(FO_NS, "table").getLength() > 0
					|| e.getElementsByTagNameNS(FO_NS, "list-block").getLength() > 0) {
				return null;
			}
			blocks.add(e);
		}
		if (blocks.isEmpty() || bandFoot <= bandTop) return null;
		double[] tops = new double[blocks.size()];
		double h0 = footerPass(blocks, bodyFoot, bandTop, bandFoot, tops);
		double t1 = regionFoot - h0;
		double h1 = footerPass(blocks, t1, bandTop, bandFoot, tops);
		double t2 = regionFoot - h1;
		footerPass(blocks, t2, bandTop, bandFoot, tops);
		double foot = Math.min(bodyFoot, t1);
		if (bandTop < foot - 0.01 && bandFoot >= foot - 0.01) foot = bandTop;   // the band lies across it
		// as without the shape: the body to the margin (or the text), the text in its place
		double[] plain = new double[blocks.size()];
		double text = footerPass(blocks, 0, Double.NaN, Double.NaN, plain);
		boolean moved = foot < Math.min(bodyFoot, regionFoot - text) - 0.01;
		for (int i = 0; i < tops.length; i++) moved |= Math.abs(tops[i] - (regionFoot - text + plain[i])) > 0.01;
		if (!moved) return null;
		double height = regionFoot - foot;
		if (height <= 0 || height > pageH / 3) return null;
		RegionBand band = new RegionBand(null, true, height);
		band.placed = blocks;
		band.tops = tops;
		for (int i = 0; i < tops.length; i++) tops[i] -= foot;
		return band;
	}

	/** The single line height of a block's own font and size (Word's line for it), or 0 where either isn't known. */
	private static double singleLinePt(Element block) {
		String family = block.getAttribute("font-family");
		double size = lengthPt(block.getAttribute("font-size"));
		if (family.isEmpty() || size <= 0) return 0;
		try {
			org.docx4j.fonts.PhysicalFont pf = ConversionFonts.physicalFontNamed(family);
			return pf == null ? 0 : org.docx4j.fonts.WordLineMetrics.singleLineHeightPt(null, pf, size);
		} catch (RuntimeException e) {
			return 0;
		}
	}

	/**
	 * One pass of {@link #regionBandOnPage}: the paragraphs laid down from {@code top}, one meeting the band put at
	 * the band's foot; each one's place (below its space before) into {@code tops}.
	 *
	 * @return the height they come to: the last one's foot (its space after too) less {@code top}
	 */
	private static double footerPass(List<Element> blocks, double top, double bandTop, double bandFoot, double[] tops) {
		double y = top;
		for (int i = 0; i < blocks.size(); i++) {
			Element b = blocks.get(i);
			double at = y + lengthPt(b.getAttribute("space-before"));
			double pitch = linePitchPt(b);
			double text = lengthPt(b.getAttribute(HINT_LINE_BOX));
			if (text <= 0) text = singleLinePt(b);    // a paragraph of no text has no hint
			if (text <= 0 || text > pitch) text = pitch;
			if (at < bandFoot - 0.01 && at + text > bandTop + 0.01) at = bandFoot;
			tops[i] = at;
			y = at + pitch + lengthPt(b.getAttribute("space-after"));
		}
		return y - top;
	}

	/** A block's lines, estimated from its text (a character half its font's size wide) and the column; at least 1;
	 *  1 where the column isn't known.  What {@code exclude} holds (the shape's own text) isn't counted.  */
	private static int estimatedLines(Element block, Element exclude, double col) {
		if (col <= 0) return 1;
		double size = lengthPt(block.getAttribute("font-size"));
		if (size <= 0) size = 11;
		int chars = textLength(block, exclude);
		return Math.max(1, (int) Math.ceil(chars * size * 0.5 / col));
	}

	private static int textLength(Node n, Element exclude) {
		if (n == exclude) return 0;
		if (n instanceof org.w3c.dom.Text) return ((org.w3c.dom.Text) n).getData().trim().length();
		if (n instanceof Element && isFo((Element) n, "block-container")
				&& ((Element) n).getAttribute("absolute-position").length() > 0) {
			return 0; // a positioned shape's text
		}
		int sum = 0;
		for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) sum += textLength(c, exclude);
		return sum;
	}

	// ------------------------------------------------------------ 0e. text frames

	/** On a paragraph's fo:block (XsltFOFunctions.applyFrameHint): its w:framePr, as
	 *  {@code hAnchor:vAnchor:x:y:xAlign:yAlign:w:h:hRule:wrap:dropCap:hSpace:vSpace:lines}
	 *  with the lengths in twips.  @since 17.1.0 */
	public static final String HINT_FRAME = "docx4j-frame";

	/** docx4j.convert.out.fo.frames.position (default <b>true</b>): whether w:framePr is
	 *  honoured at all.  @since 17.1.0 */
	static boolean framesEnabled() {
		return isEnabled()
				&& org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.frames.position", true);
	}

	/**
	 * {@code w:pPr/w:framePr}: Word's positioned text frames (ECMA-376 17.3.1.11).  A
	 * paragraph carrying one is not in the flow: Word puts it in a box {@code w:w} wide
	 * at {@code w:x} / {@code w:y} measured from what {@code w:hAnchor} /
	 * {@code w:vAnchor} name, and flows the body text past it.  docx4j laid such a
	 * paragraph out where it fell, which is the first divergence in four corpus
	 * documents and the whole of two; 53 documents of the three corpora carry 1,238 of
	 * them.
	 *
	 * <p>Measured against Word's own PDFs:</p>
	 * <ul>
	 * <li>{@code w:w=2926 w:h=748 w:hRule=exact w:vAnchor=page w:hAnchor=page w:x=8563
	 *     w:y=1702} on a page-margin 68.05pt document: Word draws the frame's text at
	 *     x=428.3 y=95.3, i.e. its box at 428.15 / 85.1 from the page's top left corner
	 *     - w:x and w:y exactly - where docx4j drew it in the flow at x=68.1 y=81.2.</li>
	 * <li>{@code w:framePr w:w=5281 w:hAnchor=text w:x=1441 w:y=3177} on a cover whose
	 *     page margins are all 0: Word's text is at (72.0, 169.5), which is the text
	 *     column's own left edge + 72.05 and the flow position + 158.85 - so an absent
	 *     w:vAnchor is "text", the offset being taken from where the paragraph would
	 *     have been.  docx4j had it at (0.0, 10.5).</li>
	 * </ul>
	 *
	 * <p>Consecutive paragraphs carrying the same {@code w:framePr} are one frame, as
	 * Word treats them, so they go into one container.</p>
	 *
	 * <p>What is implemented here is the <b>absolute</b> case: a frame anchored to the
	 * page or to the margin becomes an absolutely positioned block-container (the
	 * machinery {@link #anchorImages} uses for a picture Word positions).  A
	 * {@code w:vAnchor="text"} frame - Word wraps the body text around it, and its
	 * vertical position is relative to the paragraph it belongs to - is left in the flow,
	 * and so is {@code w:dropCap}: both need the float route of &#xa7;9.1 and both were
	 * measured a loss without it.</p>
	 *
	 * <p>The frame Word applies is the <b>effective</b> one: a style may carry a
	 * {@code w:framePr}, and its attributes inherit one at a time, so a paragraph stating
	 * only {@code w:w="3600"} keeps its style's anchors and {@code w:x}/{@code w:y} (see
	 * {@code StyleUtil.apply(CTFramePr, CTFramePr)} and
	 * {@code PropertyResolver.hasDirectPPrFormatting}, both of which lost it before
	 * 17.1.0).  On the letterhead above, that is what puts its address block at Word's
	 * (68.1, 102.1) rather than in the flow.</p>
	 *
	 * <p>On by default ({@code docx4j.convert.out.fo.frames.position=false} turns it
	 * off).  Corpus: three documents change and none falls - 0.804 -> 0.873 on one of 25
	 * absolute frames, 0.824 -> 0.960 and Word's page count on another, 0.840 -> 0.848 on
	 * a third.  The letterhead keeps its 20 of Word's 31 lines either way while its frames
	 * move to where Word draws them (median dy 58.2 -> 22.4); its residual is its
	 * page-anchored table, which {@link #anchorFloatingTables} declines to position
	 * because content precedes it.</p>
	 *
	 * @since 17.1.0
	 */
	static void positionFrames(Document doc) {
		if (!framesEnabled()) return;
		List<Element> framed = new ArrayList<Element>();
		for (Element block : elements(doc, "block")) {
			if (block.getAttribute(HINT_FRAME).length() == 0) continue;
			// only the outermost block of a frame: a block nested in another carrying the
			// same hint would be positioned a second time, inside its own container
			if (hasFramedAncestor(block)) {
				block.removeAttribute(HINT_FRAME);
				continue;
			}
			framed.add(block);
		}
		int i = 0;
		java.util.Map<Node, Double> reservedTo = new java.util.HashMap<Node, Double>();
		while (i < framed.size()) {
			Element first = framed.get(i);
			String spec = first.getAttribute(HINT_FRAME);
			// consecutive paragraphs carrying the same w:framePr are one frame
			List<Element> group = new ArrayList<Element>();
			group.add(first);
			int j = i + 1;
			boolean positioned = framePositioned(spec);
			while (j < framed.size()) {
				Element next = framed.get(j);
				if (!sameFrame(spec, next.getAttribute(HINT_FRAME))) break;
				Element last = group.get(group.size() - 1);
				if (positioned ? nextInTheFlow(last) != next
						: next.getParentNode() != first.getParentNode() || nextElementSibling(last) != next) {
					break;
				}
				group.add(next);
				j++;
			}
			i = j;
			try {
				positionFrame(doc, group, spec, reservedTo);
			} catch (RuntimeException e) {
				log.warn("Text frame left in the flow: " + e.getMessage(), e);
			}
			for (Element block : group) block.removeAttribute(HINT_FRAME);
		}
	}

	/** Whether two paragraphs' {@link #HINT_FRAME}s make one frame: equal, but for a w:h
	 *  that a w:hRule of auto says is ignored, the height being the content's.  6603's "Our
	 *  reference" (h 567 from its style, hRule auto) and "&lt;Kurzzeichen HR&gt;" (no h) are
	 *  one frame in Word.  An omitted w:hRule is auto only where there is no w:h; beside one,
	 *  Word takes it as atLeast, so that height still counts.  @since 17.3.3 */
	private static boolean sameFrame(String a, String b) {
		if (a.equals(b)) return true;
		String[] x = a.split(":", -1), y = b.split(":", -1);
		if (x.length != y.length || x.length < 9) return false;
		for (String[] f : new String[][] { x, y }) {
			String rule = f[8];
			if (rule.isEmpty()) rule = f[7].isEmpty() || twips(f[7]) == 0 ? "auto" : "atLeast";
			if ("auto".equals(rule)) {
				f[7] = "";
				f[8] = "";
			} else {
				f[8] = rule;
			}
		}
		return java.util.Arrays.equals(x, y);
	}

	/** Whether a frame's {@link #HINT_FRAME} anchors it to the page or the margin, out of
	 *  the flow ({@link #positionFrame}).  @since 17.3.3 */
	private static boolean framePositioned(String spec) {
		String[] f = spec.split(":", -1);
		if (f.length < 11) return false;
		String vAnchor = frameVAnchor(f[1], f[5]);
		return ("page".equals(vAnchor) || "margin".equals(vAnchor)) && !"inline".equals(f[5]);
	}

	/**
	 * A frame's vertical anchor in effect.  One which states none is anchored to the text, its {@code w:y} taken
	 * from where its paragraph would have been ({@link #positionFrames}) - but aligned to the bottom
	 * ({@code w:yAlign="bottom"}) it is set at the foot of the <b>margin</b>, as one stating {@code w:vAnchor="margin"}
	 * would be.  Measured (round tier2, Word 365 for Windows, Word for Mac within 0.25pt): {@code <w:framePr
	 * w:w="2268" w:hSpace="180" w:wrap="around" w:hAnchor="page" w:x="8971" w:yAlign="bottom"/>} on an A4 page with
	 * 72pt margins, between two body paragraphs (t2f01): its two lines' baselines are 739.42 and 756.46, the last
	 * 13.46 above the bottom margin's 769.92 (the paragraph's 5.70 below its baseline and its 8pt after), at x 448.73
	 * (w:x 448.55), and the body paragraph after it follows the one before as if it were not there.  The same frame
	 * in a footer (t2f02) is at the same 756.46, the footer's other paragraph where a one-line footer's is (792.96);
	 * its first two paragraphs empty (t2f05), its three lines end at the same 756.46.  Word's re-save writes no
	 * w:vAnchor either.  Other alignments with no anchor (top, center) are not measured and stay as they were.
	 * @since 17.3.9
	 */
	private static String frameVAnchor(String vAnchor, String yAlign) {
		return vAnchor.isEmpty() && "bottom".equals(yAlign) ? "margin" : vAnchor;
	}

	/**
	 * The block after a frame's paragraph in the document's order, through the fo:blocks
	 * that paragraph shading puts round consecutive paragraphs: Word makes one frame of
	 * consecutive paragraphs with the same w:framePr whether or not their shading groups
	 * them.  6603's "Hauspost-Code" and "Internal-Code" (style Standard2, shaded) and
	 * "&lt;HPC&gt;" (no shading) are one frame in Word, the third below the first two; split
	 * by the shading's block, the third was drawn over the first.  @since 17.3.3
	 */
	private static Element nextInTheFlow(Element block) {
		Element at = block;
		Element next = nextElementSibling(at);
		while (next == null) {
			if (!(at.getParentNode() instanceof Element)) return null;
			Element p = (Element) at.getParentNode();
			if (!isFo(p, "block") || p.getAttribute(HINT_FRAME).length() > 0) return null;
			at = p;
			next = nextElementSibling(at);
		}
		while (next.getAttribute(HINT_FRAME).length() == 0 && isFo(next, "block")) {
			Element child = firstElementChild(next);
			if (child == null || !isFo(child, "block")) break;
			next = child;
		}
		return next;
	}

	/**
	 * Word's page-number frame in a header or footer, set on the next paragraph's line as Word sets it (CR-099 phase
	 * 1).  Insert Page Number writes {@code <w:framePr w:wrap="none" w:vAnchor="text" w:hAnchor="margin"
	 * w:xAlign="right" w:y="1"/>} on the PAGE paragraph, then the header's or footer's text paragraph.  The frame takes
	 * no line of its own: Word sets the number on the next paragraph's first line, at the frame's x, and the header's or
	 * footer's extent does not count it.  docx4j laid the paragraph in the flow (a text-anchored frame with no
	 * {@code w:w} stays there, and no side float is laid out in static content): the number on a line of its own at the
	 * left, the text a line lower, and under a footer the body a line shorter on every page.
	 *
	 * <p>Measured (gold-w22, Word 16.0.20326.20440; Letter, a 36pt footer, exact 14pt body lines): the number on the
	 * footer's text line (y 756.2) at x 534.2 for {@code xAlign="right"} (its right edge on the margin), 303.0 for
	 * {@code center}, 72 for {@code left} (over the text: {@code wrap="none"} makes no room) and 530.1 for
	 * {@code hAnchor="page" w:x="10599"}; {@code wrap="around"} the same as {@code "none"}; inside a docPartObj
	 * {@code w:sdt} the same; in a header, on the header's first line; with two lines of text after it, on the first.
	 * 47 body lines a page, as with a one-line footer.  The frame alone, with no paragraph after it, a line below where
	 * a footer line sits (y 769.9), the body still 47 lines.</p>
	 *
	 * <p>So the frame's paragraph goes into an absolutely positioned container in a zero-height wrapper at the start
	 * of the next block, which puts its first line where that block's first line is and adds no height to the region;
	 * its x is the frame's, against the margins ({@code w:hAnchor} margin, text or absent) or the page's edges
	 * ({@code page}).  With no block after it, the wrapper takes the frame's place at the end.  Gate x662 (r7910,
	 * against x661): the corpora +51 lines in 5 documents, none down; the number placed inside the wrapper's own flow
	 * instead drew the same but added an FOP overflow event on every page it was drawn on.</p>
	 *
	 * <p>A frame of text is set the same way (round tier2, t2f03, Word 365 for Windows and Word for Mac: a footer's
	 * {@code <w:framePr w:wrap="around" w:vAnchor="text" w:hAnchor="margin" w:xAlign="right"/>} paragraph "Footer:
	 * framed right." and the plain paragraph after it are both on the footer's line, baseline 792.96, the frame's
	 * text ending at the right margin, x 418.01; docx4j set the frame a line above, at the left).  Until that was
	 * measured only a frame holding a page number was placed (CR-099 D1 (b)).</p>
	 *
	 * <p><b>With a width, or a {@code w:y}, the same</b> (CR-099 phase 6, D1 (a); round frshapes, Word 365 for Windows,
	 * Word for Mac within 0.24pt): a frame with {@code w:w="1440"} is a box 72pt wide at its {@code w:xAlign} on the
	 * next paragraph's line, its text wrapped inside it and running on below the line without adding to the region's
	 * height (fs01: 792.96 and 810.00 at x 451.37, the next paragraph at 792.96; in a header hs02: 46.58 and 63.62,
	 * the body where a one-line header leaves it, 83.30) - docx4j left it in the flow, a line above, the header two
	 * lines; a {@code w:y} moves the frame that far from the next paragraph's line (fs02, 360: 810.96; fs03, -360:
	 * 774.96).  A frame's text of another size has its line's top on the next paragraph's line's (fs04, 16pt: 796.80
	 * against 792.96; fs05, 8pt: 789.12), as it had.  A frame of <em>two</em> paragraphs is not set beside anything:
	 * Word draws its paragraphs in the flow, at the left (fs09: 743.02, 768.00, then 792.96), as docx4j does.</p>
	 *
	 * <p>So: one paragraph, not in a table cell, and a block (not a table or another frame) after it, or nothing.
	 * Any other text-anchored frame in a header or footer stays in the flow as before.</p>
	 *
	 * <p><b>The next paragraph's lines go round a frame which wraps</b> ({@code w:wrap} around, auto, tight or
	 * through; CR-099 phase 6 step 2, fs06: Word's footer three lines, 759.10 / 776.16 / 792.96, the frame beside
	 * the first, where the unnarrowed paragraph is two): on a renderer which lays static content's lines round a
	 * marked container ({@link #staticContentWrap()}, fop/CR-087) the frame's container carries {@code fox:wrap},
	 * with no width where the frame states none (the renderer measures its lines), and the frame's block keeps its
	 * space after, which is part of the band in Word.  Without that renderer nothing is marked and the frame lies
	 * over the text where the two meet.  Off with the rest of frame handling
	 * ({@code docx4j.convert.out.fo.frames.position=false}; CR-099 D7).</p>
	 *
	 * @return whether the frame was placed
	 * @since 17.3.9
	 */
	private static boolean pageNumberFrameOnNextLine(Document doc, List<Element> group, String hAnchor, double x,
			double y, String xAlign, double w, String wrap, double hSpace, double vSpace) {
		if (group.size() != 1) return false;
		Element frame = group.get(0);
		Element staticContent = null;
		for (Node n = frame.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			if (isFo((Element) n, "static-content")) { staticContent = (Element) n; break; }
			if (isFo((Element) n, "flow")) return false;
		}
		if (staticContent == null) return false;
		if (ancestorCell(frame) != null) return false;
		// (until the round tier2 measured a frame of text, t2f03, only a frame holding a page number was placed)

		// the block whose first line the number shares: the next in the flow, past containers that take no space
		Element anchor = nextInTheFlow(frame);
		while (anchor != null && takesNoSpace(anchor)) anchor = nextElementSibling(anchor);
		if (anchor != null && (!isFo(anchor, "block") || anchor.getAttribute(HINT_FRAME).length() > 0)) {
			return false;      // a table, a list or another frame after it: not measured
		}

		// The frame's reference: the margins (w:hAnchor margin, text or absent), which are the region's own edges, so
		// the container takes no width and FOP gives it the region's, page by page (a section's own margins, mirrored
		// ones too); or the page's edges, from the margins of the page master this static content is laid out on.
		double left = 0, right = 0;
		Element spm = "page".equals(hAnchor) || w > 0 ? masterOfRegion(staticContent) : null;
		if ("page".equals(hAnchor)) {
			if (spm == null) return false;
			left = -lengthPt(spm.getAttribute("margin-left"));
			right = -lengthPt(spm.getAttribute("margin-right"));
		}
		double start = 0;
		String align;
		if ("center".equals(xAlign)) align = "center";
		else if ("right".equals(xAlign) || "outside".equals(xAlign)) align = "end";
		else if (xAlign.length() > 0) align = "start";      // left, inside
		else {
			align = "start";
			start = x;
			// the frame is as wide as its text: room for it past an x near the edge
			right -= 72;
		}
		/* w:wrap notBeside: a band of its own above the next paragraph, which runs its full width below it (round
		 * frshapes2, fn01: the frame's text at the right, baseline 751.18, the paragraph's two lines at 776.16 and
		 * 792.96; the band is the frame's line and its space after, 24.97pt, and the footer grows by it).  That is the
		 * frame's paragraph in the flow, with its own spacing, at its place across the margins.  With a width, or
		 * against the page, it is left to the frame handling which follows (inFlowFrame); its w:y is not measured. */
		if ("notBeside".equals(wrap)) {
			if (w > 0 || "page".equals(hAnchor)) return false;
			for (String a : new String[] { "margin-left", "margin-right", "text-indent", "text-align-last" }) {
				frame.removeAttribute(a);
			}
			frame.setAttribute("start-indent", pt(start));
			frame.setAttribute("end-indent", "0pt");
			frame.setAttribute("text-align", align);
			return true;
		}
		/* A frame with a width (CR-099 phase 6, round frshapes fs01 and hs02): a box that wide at its place across
		 * what it is aligned in, its text wrapped inside it by the paragraph's own alignment.  Its place needs the
		 * width of what it is aligned in, which is the page's between the page master's margins (the region's), or
		 * the page's.  */
		double boxLeft = Double.NaN;
		if (w > 0) {
			if (spm == null) return false;
			double pageWidth = lengthPt(spm.getAttribute("page-width"));
			double marginLeft = lengthPt(spm.getAttribute("margin-left"));
			double within = "page".equals(hAnchor) ? pageWidth
					: pageWidth - marginLeft - lengthPt(spm.getAttribute("margin-right"));
			if (!(within > 0)) return false;
			double at;
			if ("center".equals(align)) at = Math.max(0, (within - w) / 2);
			else if ("end".equals(align)) at = Math.max(0, within - w);
			else at = start;
			boxLeft = ("page".equals(hAnchor) ? -marginLeft : 0) + at;
		}

		// a zero-height wrapper holding an absolutely positioned container (the shape of positioned()): the number is
		// drawn at the wrapper's top and nothing in the flow overflows (a zero-height container holding the block in
		// its flow drew the same, but FOP reported its overflow on every page it was drawn on)
		Element wrapper = doc.createElementNS(FO_NS, "fo:block-container");
		wrapper.setAttribute("height", "0pt");
		wrapper.setAttribute("overflow", "visible");
		wrapper.setAttribute("start-indent", "0pt");
		wrapper.setAttribute("end-indent", "0pt");
		if (anchor != null) {
			anchor.insertBefore(wrapper, anchor.getFirstChild());
		} else {
			frame.getParentNode().insertBefore(wrapper, frame);
		}
		/* w:y: from the next paragraph's line, down or up (fs02, fs03).  From that paragraph's top, which is its top
		 * border's where it has one, the line being below the border and its space (a corpus document, 1214: a
		 * centred page-number frame, w:y 1, before an empty Footer paragraph with a 0.5pt dashed top border 1pt from
		 * its text; Word's number at 805.66, docx4j's 1.49pt lower at 807.15 until the border was counted, then
		 * 805.65), as a text-relative box is measured ({@link #textRelativeTop}).  */
		if (anchor != null) y -= topBorderAndPadding(borderOwner(anchor));
		Element abs = Double.isNaN(boxLeft) ? positioned(doc, frame, left, y, 0, 0) : positioned(doc, frame, boxLeft, y, w, 0);
		if (Double.isNaN(boxLeft)) abs.setAttribute("right", pt(right));
		abs.setAttribute("start-indent", "0pt");
		abs.setAttribute("end-indent", "0pt");
		wrapper.appendChild(abs);
		/* The next paragraph's lines laid round the frame (CR-099 phase 6 step 2, fs06), where the renderer does that
		 * in static content (fop/CR-087): the frame's container marked as a body frame's is, with the same distances.
		 * w:wrap none lets the text run under the frame (fs12) and is not marked; an absent w:wrap is around (round
		 * frshapes2, fn02: laid out as fs06); notBeside did not come this far.  Word's frame encloses its paragraph's
		 * spacing, so the band the lines keep clear of is the frame's line and its space after (fs06: 16.97 + 8pt,
		 * Normal's, which narrows the paragraph's second line too): the space after stays on the frame's block,
		 * retained.  So does its space before, on any renderer: the frame's text is that far below the frame's top
		 * (frshapes2, w:before 240: fb01's frame text at 771.12 where the paragraph's first line is 759.10, fb02's at
		 * 804.96 where the paragraph is 792.96), the paragraph's own lines where they were.  */
		boolean round = anchor != null && staticContentWrap()
				&& ("around".equals(wrap) || "auto".equals(wrap) || "tight".equals(wrap) || "through".equals(wrap)
						|| wrap.isEmpty());
		String spaceAfter = frame.getAttribute("space-after");
		String spaceBefore = frame.getAttribute("space-before");
		if (round) wrapAround(abs, "square", "both", vSpace, vSpace, hSpace, hSpace);
		for (String a : new String[] { "margin-left", "margin-right", "text-indent", "space-before",
				"space-before.conditionality", "space-after", "space-after.conditionality" }) {
			frame.removeAttribute(a);
		}
		if (round && spaceAfter.length() > 0) {
			frame.setAttribute("space-after", spaceAfter);
			frame.setAttribute("space-after.conditionality", "retain");
		}
		if (lengthPt(spaceBefore) > 0) {
			frame.setAttribute("space-before", spaceBefore);
			frame.setAttribute("space-before.conditionality", "retain");
		}
		if (Double.isNaN(boxLeft)) {
			frame.removeAttribute("text-align-last");
			frame.setAttribute("start-indent", pt(start));
			frame.setAttribute("end-indent", "0pt");
			frame.setAttribute("text-align", align);
		} else {
			frame.setAttribute("start-indent", "0pt");
			frame.setAttribute("end-indent", "0pt");
		}
		return true;
	}

	/**
	 * The simple-page-master a static content is laid out on: of the masters its page-sequence refers to (directly, or
	 * through its page-sequence-master), the one with a region of the static content's flow-name; else the first of
	 * them.  docx4j names a region the same in every section ("xsl-region-after-default"), so the name alone would
	 * find the first section's master.
	 */
	private static Element masterOfRegion(Element staticContent) {
		String flow = staticContent.getAttribute("flow-name");
		if (!(staticContent.getParentNode() instanceof Element)) return null;
		Element sequence = (Element) staticContent.getParentNode();
		if (!isFo(sequence, "page-sequence") || !(sequence.getParentNode() instanceof Element)) return null;
		Element masters = firstChildElement((Element) sequence.getParentNode(), "layout-master-set");
		if (masters == null) return null;
		String ref = sequence.getAttribute("master-reference");
		List<String> names = new ArrayList<String>();
		names.add(ref);
		Element sequenceMaster = masterNamed(masters, "page-sequence-master", ref);
		if (sequenceMaster != null) {
			for (String kind : new String[] { "conditional-page-master-reference", "single-page-master-reference",
					"repeatable-page-master-reference" }) {
				for (Element r : descendants(sequenceMaster, kind)) names.add(r.getAttribute("master-reference"));
			}
		}
		Element first = null;
		for (String name : names) {
			Element spm = masterNamed(masters, "simple-page-master", name);
			if (spm == null) continue;
			if (first == null) first = spm;
			for (Node r = spm.getFirstChild(); r != null; r = r.getNextSibling()) {
				if (r instanceof Element && flow.equals(((Element) r).getAttribute("region-name"))) return spm;
			}
		}
		return first;
	}

	/** Whether some ancestor of this block carries {@link #HINT_FRAME} too. */
	private static boolean hasFramedAncestor(Element block) {
		for (Node n = block.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			if (((Element) n).getAttribute(HINT_FRAME).length() > 0) return true;
		}
		return false;
	}

	private static void positionFrame(Document doc, List<Element> group, String spec,
			java.util.Map<Node, Double> reservedTo) {
		String[] f = spec.split(":", -1);
		if (f.length < 11) return;
		String hAnchor = f[0], xAlign = f[4], yAlign = f[5];
		String vAnchor = frameVAnchor(f[1], yAlign);
		String hRule = f[8], wrap = f[9], dropCap = f[10];
		double x = twips(f[2]), y = twips(f[3]), w = twips(f[6]), h = twips(f[7]);
		double hSpace = f.length > 11 ? twips(f[11]) : 0;
		double vSpace = f.length > 12 ? twips(f[12]) : 0;
		int capLines = f.length > 13 ? intOrZero(f[13]) : 0;
		Element first = group.get(0);

		Element rb = regionBody(first);
		double marginLeft = 0, marginTop = 0, pageWidth = 0, pageHeight = 0, marginBottom = 0;
		if (rb != null && rb.getParentNode() instanceof Element) {
			Element spm = (Element) rb.getParentNode();
			pageWidth = lengthPt(spm.getAttribute("page-width"));
			pageHeight = lengthPt(spm.getAttribute("page-height"));
			marginBottom = lengthPt(spm.getAttribute("margin-bottom")) + lengthPt(rb.getAttribute("margin-bottom"));
			marginLeft = lengthPt(spm.getAttribute("margin-left")) + lengthPt(rb.getAttribute("margin-left"));
			marginTop = lengthPt(spm.getAttribute("margin-top")) + lengthPt(rb.getAttribute("margin-top"));
		}
		double measure = pageWidth - marginLeft
				- (rb == null ? 0 : lengthPt(((Element) rb.getParentNode()).getAttribute("margin-right"))
						+ lengthPt(rb.getAttribute("margin-right")));

		// a drop cap is a frame set into the paragraph beside it, not a positioned box
		if (dropCap.length() > 0 && !"none".equals(dropCap)) {
			dropCapFrame(doc, group, dropCap, capLines, hSpace, marginLeft);
			return;
		}

		// Word's page-number frame in a header or footer: on the next paragraph's line (CR-099)
		if (!"page".equals(vAnchor) && !"margin".equals(vAnchor)
				&& pageNumberFrameOnNextLine(doc, group, hAnchor, x, y, xAlign, w, wrap, hSpace, vSpace)) {
			return;
		}

		// the frame's left edge, from the page's own left edge
		double left;
		if ("page".equals(hAnchor)) left = x;
		else left = marginLeft + x;              // "margin", "text" (the column) and the default
		if (xAlign.length() > 0) {
			double frame = "page".equals(hAnchor) ? pageWidth : Math.max(0, measure);
			double base = "page".equals(hAnchor) ? 0 : marginLeft;
			if ("center".equals(xAlign)) left = base + Math.max(0, (frame - w) / 2);
			else if ("right".equals(xAlign) || "outside".equals(xAlign)) left = base + Math.max(0, frame - w);
			else left = base;                    // left, inside
		}

		Node parent = first.getParentNode();
		if (parent == null) return;
		// the frame's place is after its last paragraph in its first's parent: a frame's
		// paragraphs may run on out of the block paragraph shading put round the first ones
		Element lastHere = first;
		for (Element block : group) if (block.getParentNode() == parent) lastHere = block;
		Node after = lastHere.getNextSibling();

		// A frame anchored to the page or to the margin is taken out of the flow into a
		// positioned container; a w:vAnchor="text" frame is positioned against the
		// paragraph it belongs to, with the body text running beside it, which is an
		// fo:float ({@link #floatFrame}).
		boolean absolute = ("page".equals(vAnchor) || "margin".equals(vAnchor))
				&& !"inline".equals(yAlign);
		/* Word does not position a frame in a table cell: the paragraph stays in its cell.
		 * Word writes w:framePr into the paragraphs of a table nested in a floating table,
		 * repeating the outer table's position (w:vAnchor="page" w:y = its w:tblpY); m1's
		 * seven such rows are laid out one below another in Word, where docx4j drew all
		 * seven at the one point and their text over itself.  The text-anchored case was
		 * already left in its cell ({@link #floatFrame}).  No corpus paragraph is both in a
		 * cell and page- or margin-anchored in effect (census 2026-10-15, styles included).
		 * @since 17.3.3 */
		if (absolute && ancestorCell(first) != null) return;
		if (!absolute) {
			if ("notBeside".equals(wrap)) {
				inFlowFrame(doc, group, w, h, hRule, left - marginLeft);
			} else {
				floatFrame(doc, group, w, "exact".equals(hRule) ? h : 0, left - marginLeft, y, measure, hSpace, vSpace, wrap);
			}
			return;
		}
		/* A frame with no width is as wide as its text, and w:xAlign places that box: the container takes the whole
		 * of what the frame is aligned in and its paragraphs the alignment, as a page number's frame does
		 * (pageNumberFrameOnNextLine).  Measured (round tier2, t2f04): <w:framePr w:wrap="none" w:vAnchor="page"
		 * w:hAnchor="margin" w:xAlign="center" w:yAlign="bottom"/>, Word's text starts at x 211.99, centred between
		 * the margins, where docx4j started it at their centre (297.65).  @since 17.3.9 */
		String alignText = null;
		if (w <= 0 && ("center".equals(xAlign) || "right".equals(xAlign) || "outside".equals(xAlign))) {
			left = "page".equals(hAnchor) ? 0 : marginLeft;
			w = "page".equals(hAnchor) ? pageWidth : Math.max(0, measure);
			alignText = "center".equals(xAlign) ? "center" : "end";
		}
		if (w <= 0) w = Math.max(0, measure - (left - marginLeft));
		if (w <= 0) return;
		/* What moves into the frame: each paragraph, or the block their shared border or shading put round them alone
		 * (frameUnits), as a text-anchored frame's do.  Until 17.3.9 a page-anchored frame took its paragraphs out of
		 * that block and left it in the flow, empty but for its borders, padding and space after: corpus ndb
		 * 584d80b6b1's "For Clerk's Use Only" frame (four bordered paragraphs, 144 x 144 at the page's top right) left
		 * a bordered box across the column's top, and the page's text 11.4pt below Word's.  @since 17.3.9 */
		List<Element> units = frameUnits(group);
		if (units.get(0).getParentNode() != null) {
			parent = units.get(0).getParentNode();
			Element lastUnit = units.get(0);
			for (Element unit : units) if (unit.getParentNode() == parent) lastUnit = unit;
			after = lastUnit.getNextSibling();
		}
		{
			double top = "page".equals(vAnchor) ? y : marginTop + y;
			/* w:yAlign bottom and center: the frame's foot, or its middle, on the page's or the margin's.  The
			 * container is the whole of what the frame is aligned in, with display-align placing the frame's
			 * paragraphs in it (as a floating table aligned on the page is placed, anchorFloatingTable), since the
			 * frame's height is not known before layout.  Measured (round tier2): t2f04's page-anchored frame has
			 * its baseline at 828.48, 13.44 above the A4 page's foot - the paragraph's 5.70 below its baseline and
			 * its 8pt space after, which counts - where docx4j, which had only the top, drew it at the top of the
			 * page (11.27); the margin's foot, frameVAnchor.  For the same reason the page's lines are not wrapped
			 * round such a frame (the obstacle would be the whole container): they run on under it.  Until 17.3.9
			 * every alignment was the top.  */
			String displayAlign = null;
			double boxHeight = 0;
			if (yAlign.length() > 0) {
				double frameTop = "page".equals(vAnchor) ? 0 : marginTop;
				top = frameTop;
				double frameHeight = "page".equals(vAnchor) ? pageHeight : pageHeight - marginTop - marginBottom;
				if (frameHeight > 0 && ("bottom".equals(yAlign) || "center".equals(yAlign))) {
					displayAlign = "bottom".equals(yAlign) ? "after" : "center";
					boxHeight = frameHeight;
				}
			}
			Element wrapper = doc.createElementNS(FO_NS, "fo:block-container");
			wrapper.setAttribute("height", "0pt");
			wrapper.setAttribute("overflow", "visible");
			wrapper.setAttribute("start-indent", "0pt");
			wrapper.setAttribute("end-indent", "0pt");
			Element abs = doc.createElementNS(FO_NS, "fo:block-container");
			abs.setAttribute("absolute-position", "fixed");
			abs.setAttribute("top", pt(top));
			abs.setAttribute("left", pt(left));
			abs.setAttribute("width", pt(w));
			/* exact: that high.  atLeast (stated, or by default beside a w:h): at least that high,
			 * growing with its text, as Word's frame and its band do (probe frame-page-bands case 11;
			 * 6603's address frame, h 121.35pt for four lines), which the fork's renderer honours on a
			 * positioned container (2.11-docx4j.7); FOP 2.11 and the .6 renderer ignore the minimum,
			 * which leaves the container its text's height as before. */
			if (displayAlign != null) {
				abs.setAttribute("height", pt(boxHeight));
				abs.setAttribute("display-align", displayAlign);
			} else if (h > 0 && "exact".equals(hRule)) {
				abs.setAttribute("height", pt(h));
			} else if (h > 0 && !"auto".equals(hRule)) {
				abs.setAttribute("block-progression-dimension.minimum", pt(h));
			}
			abs.setAttribute("overflow", "visible");
			abs.setAttribute("start-indent", "0pt");
			abs.setAttribute("end-indent", "0pt");
			wrapper.appendChild(abs);
			if (displayAlign != null) {
				// neither an obstacle nor a band in the flow: the frame is not where its paragraph was
				Element last = group.get(group.size() - 1);
				if ("after".equals(displayAlign) && last.hasAttribute("space-after")) {
					last.setAttribute("space-after.conditionality", "retain"); // the last paragraph's space after counts
				}
			} else if (obstaclesInTheLine() && inBodyFlow(first)) {
				/* On the fork's obstacles the page's lines go round the frame as Word's do (probe
				 * frame-page-bands, CR-032 section 4.5.2): w:wrap notBeside is a band of the frame's
				 * own height, the body laid above it, in the gaps between such frames and below it
				 * (top-and-bottom); around, auto, tight and through let text beside it (square);
				 * none lets the frame lie over the text, which runs on under it.  The band the
				 * hidden copy reserved is the renderer's then.  CR-032 phase 5. */
				if (!"none".equals(wrap)) {
					boolean besideIt = !"notBeside".equals(wrap);
					wrapAround(abs, besideIt ? "square" : "top-and-bottom", "both", vSpace, vSpace, hSpace, hSpace);
				}
			} else {
				reserveBand(parent, after, group, f[9], top, reservedTo);
			}
			for (Element unit : units) {
				// a paragraph as moveInto moves it; the block round some, with them in it
				if (!group.contains(unit)) {
					for (Element block : group) {
						if (!descends(block, unit)) continue;
						block.setAttribute("start-indent", "0pt");
						block.setAttribute("end-indent", "0pt");
					}
				}
				unit.getParentNode().removeChild(unit);
				unit.setAttribute("start-indent", "0pt");
				unit.setAttribute("end-indent", "0pt");
				abs.appendChild(unit);
			}
			if (alignText != null) {
				for (Element block : group) {
					block.setAttribute("text-align", alignText);
					block.removeAttribute("text-align-last");
					block.removeAttribute("text-indent");
				}
			}
			frameFill(abs, units);
			parent.insertBefore(wrapper, after); // insertBefore(w, null) appends
		}
	}

	/**
	 * A frame anchored to the text that lets no text beside it ({@code w:wrap="notBeside"}): it stays in the flow, where
	 * it is the band it is in Word, in a container of the frame's width ({@code w:w}) and, where its {@code w:hRule} is
	 * exact, its height ({@code w:h}), as a page-anchored frame's ({@link #positionFrame}); at its offset across the
	 * column only where it has a width. Word places it where the gap above its anchor paragraph begins, below the space
	 * after the paragraph before, and gives the paragraph below it only its share of that gap, max(0, before - after):
	 * round cr050-frame f01 (docx4j CR-082-notes/build_frame.py, Word 365, 2026-11-18: a frame 200 x 100 exact after a
	 * paragraph with 18pt after, the next with 24pt before; Word's frame at 114 to 214, filled with its paragraph's
	 * shading, the next paragraph at 220; docx4j's frame had been a line high, the next paragraph at 150). A frame with
	 * neither a width nor an exact height is left as it was, a paragraph in the flow (a minimum height in the flow is
	 * honoured by no renderer); so is one in a table cell, which Word does not position. Not applied, unmeasured: its
	 * {@code w:y}, and its own paragraphs' spacing against the gap.  @since 17.3.7
	 */
	private static void inFlowFrame(Document doc, List<Element> group, double w, double h, String hRule, double x) {
		Element first = group.get(0), last = group.get(group.size() - 1);
		boolean exact = h > 0 && "exact".equals(hRule);
		if (!(w > 0) && !exact) return;
		if (ancestorCell(first) != null) return;
		/* what moves: each paragraph, or the block paragraph shading put round the frame's paragraphs alone, so that
		 * its background is the frame's width (Word's fill is the frame's 200 x 100 in f01) */
		List<Element> units = frameUnits(group);
		Node parent = units.get(0).getParentNode();
		if (parent == null) return;
		// the paragraph below keeps only its share of the gap the paragraph above began
		Element before = previousElementSibling(units.get(0));
		Element below = nextInTheFlow(last);
		if (before != null && isFo(before, "block") && below != null && isFo(below, "block")
				&& below.getAttribute(HINT_FRAME).length() == 0) {
			double after = spacePt(before, "space-after");
			double spaceBefore = spacePt(below, "space-before");
			if (after > 0 && spaceBefore > 0) {
				below.removeAttribute("space-before.optimum");
				below.setAttribute("space-before", pt(Math.max(0, spaceBefore - after)));
			}
		}
		Element frame = doc.createElementNS(FO_NS, "fo:block-container");
		if (w > 0) frame.setAttribute("width", pt(w));
		if (exact) frame.setAttribute("height", pt(h));
		frame.setAttribute("overflow", "visible");
		frame.setAttribute("start-indent", pt(w > 0 ? Math.max(0, x) : 0));
		frame.setAttribute("end-indent", "0pt");
		frameFill(frame, units);
		parent.insertBefore(frame, units.get(0));
		for (Element unit : units) {
			unit.getParentNode().removeChild(unit);
			/* a paragraph's indents are Word's inside its frame, measured from the frame's edge as from the
			 * container's here; where it states none it would inherit the container's offset */
			if (!unit.hasAttribute("start-indent")) unit.setAttribute("start-indent", "0pt");
			if (!unit.hasAttribute("end-indent")) unit.setAttribute("end-indent", "0pt");
			dropPagination(unit);
			frame.appendChild(unit);
		}
	}

	/** A frame's paragraphs as they stand in the flow: each paragraph, or the block paragraph shading put round the
	 *  frame's paragraphs alone.  @since 17.3.9 */
	private static List<Element> frameUnits(List<Element> group) {
		List<Element> units = new ArrayList<>();
		for (Element block : group) {
			Element unit = block;
			while (unit.getParentNode() instanceof Element && isFo((Element) unit.getParentNode(), "block")
					&& onlyFrom((Element) unit.getParentNode(), group)) {
				unit = (Element) unit.getParentNode();
			}
			if (!units.contains(unit)) units.add(unit);
		}
		return units;
	}

	/**
	 * The shading a frame's paragraphs share fills the whole frame, as Word's does: round cr050-frame (docx4j
	 * CR-082-notes/build_frame.py, Word 365, 2026-11-18), a frame 200 x 100 exact, its one paragraph shaded, filled
	 * 200 x 100 anchored to the text (f01) and to the page (f02), where the paragraph's own background covered its line.
	 * Paragraphs shaded differently, or some not at all, keep their own.  @since 17.3.7
	 */
	private static void frameFill(Element frame, List<Element> blocks) {
		if (blocks.isEmpty()) return;
		String fill = blocks.get(0).getAttribute("background-color");
		for (Element block : blocks) if (!fill.equals(block.getAttribute("background-color"))) return;
		if (fill.length() > 0 && !"transparent".equals(fill)) frame.setAttribute("background-color", fill);
	}

	/** Whether el lies within ancestor.  @since 17.3.9 */
	private static boolean descends(Node el, Node ancestor) {
		for (Node n = el.getParentNode(); n != null; n = n.getParentNode()) if (n == ancestor) return true;
		return false;
	}

	/** Whether every element child of the block is one of the group's blocks, or holds only such blocks. */
	private static boolean onlyFrom(Element block, List<Element> group) {
		boolean any = false;
		for (Node n = block.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) {
				if (n.getTextContent().trim().length() > 0) return false;
				continue;
			}
			Element child = (Element) n;
			if (!group.contains(child) && !(isFo(child, "block") && onlyFrom(child, group))) return false;
			any = true;
		}
		return any;
	}

	/**
	 * {@code w:wrap}: whether the body text may run beside the frame.  {@code notBeside}
	 * and {@code none} say it may not, so Word skips the frame's band - the flow resumes
	 * below it.  The band is reproduced by leaving an invisible copy of the frame's own
	 * blocks where they were: they reserve exactly the height Word's frame occupies (FOP
	 * honours {@code visibility="hidden"} on a block - the area keeps its size and paints
	 * nothing - so any other element is copied inside a hidden block, {@link #hidden}),
	 * which the frame's {@code w:h} does not give, since {@code w:hRule="auto"} is the
	 * common case.
	 *
	 * <p>Measured on the corpus letterhead of {@link #positionFrames}: its seven
	 * page-anchored frames tile the top of the page, and without the reservation the body
	 * text moved up 125pt - Word starts it at y=310.2, where the frames end.  With it the
	 * frames go where Word draws them <em>and</em> the flow keeps its place.</p>
	 *
	 * <p>{@code around}, {@code tight} and {@code through} - and the default,
	 * {@code auto} - do let text run beside the frame, so they reserve nothing.</p>
	 *
	 * <p>What Word skips is the <b>union</b> of the frames' bands, not the sum of their
	 * heights: the letterhead sets its frames out in pairs, two at {@code w:y=3743} and
	 * two at {@code w:y=4821}, and Word's flow steps over each pair once.  A frame whose
	 * top is not below the last one reserved in this flow therefore shares its band and
	 * reserves nothing (reserving both put the body text 58pt too low).</p>
	 */
	private static void reserveBand(Node parent, Node after, List<Element> group, String wrap,
			double top, java.util.Map<Node, Double> reservedTo) {
		// none: the frame lies over the text, which runs on under it (probe frame-page-bands case 10)
		if (!"notBeside".equals(wrap)) return;
		Double last = reservedTo.get(parent);
		if (last != null && top <= last.doubleValue()) return;
		reservedTo.put(parent, Double.valueOf(top));
		for (Element block : group) {
			Element copy = (Element) block.cloneNode(true);
			stripIds(copy);
			parent.insertBefore(hidden(copy), after);
		}
	}

	/**
	 * The copy, made invisible where it keeps its size in the flow.  FOP honours
	 * {@code visibility="hidden"} on an fo:block only - its BlockLayoutManager sets the
	 * trait and the renderer skips a hidden block's children - and does not inherit it,
	 * so an fo:table (or fo:list-block) marked hidden is drawn in full, text and borders.
	 * Corpus document 5075's page-anchored floating table was drawn twice that way: at
	 * its position, and as the copy reserving its band in the flow (Enterprise CR-001
	 * &#xa7;6.6 item 43; XSL 1.1 &#xa7;7.30.17 applies visibility to every formatting
	 * object).  Anything other than a block therefore goes into a hidden block, which
	 * takes over the copy's keeps and breaks so that the flow keeps them; measured on
	 * 5075's FO, the copy's text goes and every other word keeps its place.
	 *
	 * @since 17.3.1
	 */
	private static Element hidden(Element copy) {
		if (isFo(copy, "block")) {
			copy.setAttribute("visibility", "hidden");
			return copy;
		}
		Element block = copy.getOwnerDocument().createElementNS(FO_NS, "fo:block");
		block.setAttribute("visibility", "hidden");
		NamedNodeMap attrs = copy.getAttributes();
		for (int i = attrs.getLength() - 1; i >= 0; i--) {
			String name = attrs.item(i).getNodeName();
			if (name.startsWith("keep-with-next") || name.startsWith("keep-with-previous")
					|| name.equals("break-before") || name.equals("break-after")) {
				block.setAttribute(name, attrs.item(i).getNodeValue());
				copy.removeAttribute(name);
			}
		}
		block.appendChild(copy);
		return block;
	}

	/** An id must not appear twice in the FO, so the invisible copy loses them all. */
	private static void stripIds(Element el) {
		el.removeAttribute("id");
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) stripIds((Element) n);
		}
	}

	/** Moves the blocks out of the flow and into the container, keeping their order. */
	private static void moveInto(Element container, List<Element> group) {
		for (Element block : group) {
			block.getParentNode().removeChild(block);
			block.setAttribute("start-indent", "0pt");
			block.setAttribute("end-indent", "0pt");
			container.appendChild(block);
		}
	}

	/** A twip string as points; 0 where it is absent or unparseable. */
	private static double twips(String v) {
		if (v == null || v.length() == 0) return 0;
		try {
			return Double.parseDouble(v.trim()) / 20d;
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** An integer string, or 0 where it is absent or unparseable. */
	private static int intOrZero(String v) {
		if (v == null || v.length() == 0) return 0;
		try {
			return Integer.parseInt(v.trim());
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** A frame taking more than this share of the column has no room for text beside it,
	 *  so it is left in the flow - which is where the text after it goes in Word too.
	 *  The same cut as a floating table's ({@code TableWriter.FLOAT_MAX_SHARE}). */
	static final double FLOAT_MAX_SHARE = 0.6;

	/**
	 * A {@code w:vAnchor="text"} frame: Word draws it at the anchor paragraph's own
	 * position offset by {@code w:x} / {@code w:y}, and flows the text that follows
	 * <em>beside</em> it, {@code w:hSpace} / {@code w:vSpace} away.  That is an
	 * {@code fo:float} at the edge the frame is nearer, exactly as &#xa7;9.1 floats a
	 * picture Word wraps text around and &#xa7;6.8 a text-anchored floating table.
	 *
	 * <p>FOP gives a float the ipd of its content and ignores the padding of the block
	 * inside it, so - as for the floating table - the float holds a <b>one-row table
	 * whose columns are the offset from the column edge, the frame, and the gap to the
	 * text</b>: that reserves exactly the band Word keeps clear and puts the frame at
	 * {@code w:x} within it.  {@code w:y} is padding above the frame inside the float,
	 * and {@code w:vSpace} padding below it.  FOP anchors a side float to a line and
	 * drops one which has none, so the float goes inside the first block after the frame
	 * - the paragraph that now begins where the framed paragraph was, which is what Word
	 * measures {@code w:y} from.</p>
	 *
	 * <p><b>Left in the flow</b>, where the text follows the frame rather than running
	 * beside it, and which is what docx4j did with every text-anchored frame before
	 * 17.1.0:</p>
	 * <ul>
	 * <li>a frame with no {@code w:w} at all, which fills the rest of the measure - the
	 *     shape of all 499 frames of the corpus document that is the acid test here
	 *     (0.954 of Word's lines in the flow, 0.573 in a container of its own width);</li>
	 * <li>one over {@value #FLOAT_MAX_SHARE} of the column, where nothing useful fits
	 *     beside it (&#xa7;6.8's cut, measured there);</li>
	 * <li>{@code w:wrap="notBeside"} or {@code "none"}, which say no text may run beside
	 *     the frame: in the flow the frame already reserves its own band;</li>
	 * <li>one whose band falls outside the column, one in a table cell, a header, a
	 *     footer or a footnote, and one in a multi-column region - FOP lays out no side
	 *     float in any of those, and paints nothing at all for one (&#xa7;10);</li>
	 * <li>one which an {@code fo:block} inside an {@code fo:inline} follows - a line
	 *     break inside a run - since that combination threw in FOP before FOP-3348
	 *     (Enterprise CR-001 &#xa7;6.6 item 36);</li>
	 * <li>one with no following block to anchor the float to.</li>
	 * </ul>
	 *
	 * <p>A shaded frame's paragraphs stand in the block their shading put round them, and the paragraph the frame is
	 * anchored before is that block's next sibling, not theirs: looked for after the paragraph alone, there was none,
	 * and the frame stayed in the flow, a line high, its {@code w:y} and its height unused.  And a frame of an exact
	 * height ({@code w:hRule="exact"}) is that high, its shading filling it, as a page-anchored one's
	 * ({@link #positionFrame}, {@link #frameFill}).  Round floats1's fz87 (Word for Windows and for Mac, 2026-12-15):
	 * {@code <w:framePr w:w="3000" w:h="2800" w:hRule="exact" w:hSpace="180" w:wrap="around" w:vAnchor="text"
	 * w:hAnchor="margin" w:y="2000"/>} on a shaded paragraph, the next paragraph's line at 587.4 (its top at 576.0):
	 * Word's fill is at 676.0 to 816.2, across the body's foot at 769.9 and not moved up, the frame's text at 687.3,
	 * and the seven lines from 675.3 to the foot start at x 231.2, beside it; docx4j drew the frame in the flow at
	 * 575.9 to 590.5 and every line after it 14.6 low.  @since 17.3.9</p>
	 *
	 * @param w      the frame's width, {@code w:w}
	 * @param h      its height where that is exact, else 0
	 * @param x      its left edge within the column
	 * @param y      {@code w:y}, the drop from the anchor paragraph's top
	 * @param measure the column's width
	 * @since 17.1.0
	 */
	private static void floatFrame(Document doc, List<Element> group, double w, double h, double x,
			double y, double measure, double hSpace, double vSpace, String wrap) {
		if (!FOConversionContext.useFloats()) return;
		// no w:w: the frame fills the rest of the measure, so nothing runs beside it
		if (w <= 0 || measure <= 0) return;
		if (w > FLOAT_MAX_SHARE * measure) return;
		// no text may run beside it: in the flow the frame reserves its own band already
		if ("notBeside".equals(wrap) || "none".equals(wrap)) return;
		Element first = group.get(0), last = group.get(group.size() - 1);
		if (!floatsAllowed(first)) return;
		if (x < -0.5 || x + w > measure + 0.5) return;
		if (blockInsideInlineAfter(doc, last)) return;
		for (Element e : group) if (holdsFootnote(e)) return;

		// the block the float anchors to: the first one after the frame that is not
		// itself framed (a following frame is moved out of the flow in its turn)
		List<Element> units = frameUnits(group);
		Element anchor = null;
		for (Node n = units.get(units.size() - 1).getNextSibling(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if (isFo(el, "block") && el.getAttribute(HINT_FRAME).length() == 0) anchor = el;
			else if (isFo(el, "block") || takesNoSpace(el)) continue;
			break;
		}
		if (anchor == null) return;

		double padLeft, padRight;
		if (x + w / 2 > measure / 2) {           // the frame is nearer the right edge
			padLeft = hSpace;
			padRight = Math.max(0, measure - x - w);
		} else {
			padLeft = Math.max(0, x);
			padRight = hSpace;
		}
		Element wrapper = doc.createElementNS(FO_NS, "fo:float");
		wrapper.setAttribute("float", x + w / 2 > measure / 2 ? "right" : "left");
		Element holder = doc.createElementNS(FO_NS, "fo:block");
		holder.setAttribute("start-indent", "0pt");
		holder.setAttribute("end-indent", "0pt");
		// the frame's offset below its anchor: on a renderer with float-offset (fork CR-023)
		// the float is drawn there and the lines above it keep the full width, as Word lays
		// them; else padding inside the float, which narrows them (§10; CR-032 phase 2)
		if (y > 0) {
			if (FopCapabilities.has(FopCapabilities.Capability.FLOAT_OFFSET)) {
				wrapper.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:float-offset", pt(y));
			} else {
				holder.setAttribute("padding-top", pt(y));
			}
		}
		if (vSpace > 0) holder.setAttribute("padding-bottom", pt(vSpace));
		wrapper.appendChild(holder);
		Element cell = bandTable(doc, holder, padLeft, w, padRight);
		for (Element block : group) dropPagination(block);
		Element into = cell;
		if (h > 0) {
			// an exact height: a container that high, the frame's shading its own
			into = doc.createElementNS(FO_NS, "fo:block-container");
			into.setAttribute("height", pt(h));
			into.setAttribute("overflow", "visible");
			into.setAttribute("start-indent", "0pt");
			into.setAttribute("end-indent", "0pt");
			frameFill(into, units);
			cell.appendChild(into);
		}
		moveInto(into, group);
		// the block their shading put round them alone holds nothing now
		for (Element unit : units) {
			if (!group.contains(unit) && unit.getParentNode() != null && unit.getTextContent().trim().length() == 0) {
				unit.getParentNode().removeChild(unit);
			}
		}
		anchor.insertBefore(wrapper, anchor.getFirstChild());
	}

	/**
	 * The one-row fixed-layout table a float uses to reserve a band: columns of
	 * {@code before}, {@code width} and {@code after}, the middle cell returned for the
	 * content.  FOP takes a float's ipd from its content and ignores the padding of the
	 * block inside it, so the gaps have to be columns (&#xa7;6.8).
	 */
	private static Element bandTable(Document doc, Element holder, double before, double width,
			double after) {
		Element outer = doc.createElementNS(FO_NS, "fo:table");
		outer.setAttribute("table-layout", "fixed");
		outer.setAttribute("width", pt(before + width + after));
		outer.setAttribute("start-indent", "0pt");
		outer.setAttribute("end-indent", "0pt");
		holder.appendChild(outer);
		Element body = doc.createElementNS(FO_NS, "fo:table-body");
		Element row = doc.createElementNS(FO_NS, "fo:table-row");
		double[] widths = { before, width, after };
		Element content = null;
		for (int i = 0; i < widths.length; i++) {
			if (widths[i] <= 0) continue;
			Element col = doc.createElementNS(FO_NS, "fo:table-column");
			col.setAttribute("column-width", pt(widths[i]));
			outer.appendChild(col);
			Element cell = doc.createElementNS(FO_NS, "fo:table-cell");
			row.appendChild(cell);
			if (i == 1) content = cell;
			else {
				Element blank = doc.createElementNS(FO_NS, "fo:block");
				blank.setAttribute("font-size", "0.1pt");
				blank.setAttribute("line-height", "0pt");
				cell.appendChild(blank);
			}
		}
		outer.appendChild(body);
		body.appendChild(row);
		return content;
	}

	/**
	 * {@code w:dropCap}: the framed paragraph <em>is</em> the cap - Word puts the
	 * paragraph's first character(s) in a frame of their own and runs the first
	 * {@code w:lines} lines of the paragraph that follows beside it.  Word writes the
	 * enlarged size into the run itself ({@code w:sz}), so nothing here computes a font
	 * size: what has to be reproduced is the band, which is {@code w:lines} lines of the
	 * following paragraph's pitch by the cap's own advance width.
	 *
	 * <p>{@code w:dropCap="drop"} sets the cap into the text, so it is an
	 * {@code fo:float} at the start edge, the same machinery as {@link #floatFrame};
	 * {@code "margin"} hangs it in the margin, which is a positioned container at the
	 * column's left edge less the cap's width, taking no space.</p>
	 *
	 * <p><b>Not measured against a Word golden</b>: no document of the three corpora
	 * (1,238 frames in 53 of them) carries a {@code w:dropCap} at all, and no probe has a
	 * golden for one, so the geometry here is the rule as ECMA-376 17.3.1.11 states it
	 * and as Word's own markup implies, not a measurement.  It changes no corpus
	 * document.</p>
	 *
	 * @since 17.1.0
	 */
	private static void dropCapFrame(Document doc, List<Element> group, String dropCap,
			int capLines, double hSpace, double marginLeft) {
		Element first = group.get(0), last = group.get(group.size() - 1);
		if (!floatsAllowed(first)) return;

		Element anchor = null;
		for (Node n = last.getNextSibling(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if (isFo(el, "block") && el.getAttribute(HINT_FRAME).length() == 0) anchor = el;
			else if (isFo(el, "block") || takesNoSpace(el)) continue;
			break;
		}
		if (anchor == null) return;

		// the cap's own advance, from the font its run is set in
		double width = 0;
		for (Element block : group) {
			NodeList inlines = block.getElementsByTagNameNS(FO_NS, "inline");
			double w = textWidthPt(block, inlines.getLength() > 0 ? (Element) inlines.item(0) : block);
			if (w < 0) return;                   // the font could not be measured
			width = Math.max(width, w);
		}
		if (width <= 0) return;

		boolean margin = "margin".equals(dropCap);
		if (!margin && (!FOConversionContext.useFloats() || blockInsideInlineAfter(doc, last))) {
			return;                              // no float to be had: leave it in the flow
		}

		// the band is w:lines lines of the paragraph the cap is set into
		double pitch = lengthPt(anchor.getAttribute("line-height"));
		if (capLines > 1 && pitch > 0) {
			for (Element block : group) block.setAttribute("line-height", pt(capLines * pitch));
		}
		for (Element block : group) dropPagination(block);

		if (margin) {
			// hung in the margin: it takes no space in the flow
			Element wrapper = doc.createElementNS(FO_NS, "fo:block-container");
			wrapper.setAttribute("height", "0pt");
			wrapper.setAttribute("overflow", "visible");
			wrapper.setAttribute("start-indent", "0pt");
			wrapper.setAttribute("end-indent", "0pt");
			Element abs = doc.createElementNS(FO_NS, "fo:block-container");
			abs.setAttribute("absolute-position", "absolute");
			abs.setAttribute("top", "0pt");
			abs.setAttribute("left", pt(-(width + hSpace)));
			abs.setAttribute("width", pt(width));
			abs.setAttribute("overflow", "visible");
			abs.setAttribute("start-indent", "0pt");
			abs.setAttribute("end-indent", "0pt");
			wrapper.appendChild(abs);
			moveInto(abs, group);
			insertAnchorWrapper(anchor, wrapper);
			return;
		}
		Element wrapper = doc.createElementNS(FO_NS, "fo:float");
		wrapper.setAttribute("float", "left");
		Element holder = doc.createElementNS(FO_NS, "fo:block");
		holder.setAttribute("start-indent", "0pt");
		holder.setAttribute("end-indent", "0pt");
		wrapper.appendChild(holder);
		Element cell = bandTable(doc, holder, 0, width, hSpace);
		moveInto(cell, group);
		anchor.insertBefore(wrapper, anchor.getFirstChild());
	}

	// ------------------------------------------------------------ 0f. floating tables

	/** On an fo:table (TableWriter): the grid edge's distance from the page's left edge.
	 *  @since 17.1.0 */
	public static final String HINT_TBLP_LEFT = "docx4j-tblp-left";
	/** On an fo:table: the top edge's distance from the page's top edge. @since 17.1.0 */
	public static final String HINT_TBLP_TOP = "docx4j-tblp-top";
	/** On an fo:table: "top height" of the box the table is aligned in, from the page's
	 *  top edge, where the docx gives a w:tblpYSpec rather than a w:tblpY. @since 17.1.0 */
	public static final String HINT_TBLP_FRAME = "docx4j-tblp-frame";
	/** With {@link #HINT_TBLP_FRAME}: before, center or after. @since 17.1.0 */
	public static final String HINT_TBLP_ALIGN = "docx4j-tblp-align";

	/** On an fo:table: "left" or "right", the edge a text-anchored floating table floats
	 *  to (TableWriter.floatBesideText).  @since 17.1.0 */
	public static final String HINT_TBLP_FLOAT = "docx4j-tblp-float";
	/** With {@link #HINT_TBLP_FLOAT}: the float holder's padding, left right top, which
	 *  is what puts the table where Word puts it.  @since 17.1.0 */
	public static final String HINT_TBLP_PAD = "docx4j-tblp-pad";
	/** The last word of {@link #HINT_TBLP_PAD} below mode 15 where w:tblpX places the cell text
	 *  (TableWriter.applyFloatingPosition): the left pad may then be negative, a grid left of
	 *  the column, and the table takes no give-back of its shift.  @since 17.3.6 */
	static final String TBLP_TEXT_EDGE = "text";

	/** On an fo:table: "true" where text could fit beside the table in its column, which
	 *  is the case in which Word's wrapping is worth reproducing.  @since 17.1.0 */
	public static final String HINT_TBLP_NARROW = "docx4j-tblp-narrow";

	/** On an fo:table: a text-anchored table's w:tblpY, where the table is (or may be) left
	 *  in the flow.  Word measures it from the top of the anchor paragraph's block, lays the
	 *  lines that fit in the gap above the table and the rest below it ({@link #inFlowOffset};
	 *  CR-032 phase 1).  @since 17.3.2 */
	public static final String HINT_TBLP_INFLOW_Y = "docx4j-tblp-inflow-y";

	/** On an fo:table anchored to the text: its w:tblpPr's position, "horzAnchor:tblpX:tblpXSpec:tblpY:vertAnchor",
	 *  so that touching tables at one position can be found ({@link #markTouchingTextAnchored}).  @since 17.3.9 */
	public static final String HINT_TBLP_TEXT = "docx4j-tblp-text";

	/** On an fo:table positioned against the page or the margin: its distances from the text,
	 *  "top bottom left right" (topFromText ...), for {@link #wrapAround}.  @since 17.3.3 */
	public static final String HINT_TBLP_DIST = "docx4j-tblp-dist";

	/** On every floating table: "vertAnchor:tblpY:horzAnchor:tblpX:tblpXSpec" as the docx states them (offsets in
	 *  twips), for {@link #inCellFloatingTables}.  @since 17.3.9 */
	public static final String HINT_TBLP_CELL = "docx4j-tblp-cell";
	private static final String[] TBLP_HINTS = { HINT_TBLP_LEFT, HINT_TBLP_TOP,
			HINT_TBLP_FRAME, HINT_TBLP_ALIGN, HINT_TBLP_FLOAT, HINT_TBLP_PAD,
			HINT_TBLP_NARROW, HINT_TBLP_INFLOW_Y, HINT_TBLP_DIST, HINT_TBLP_TEXT, HINT_TBLP_CELL };

	/**
	 * Word positions an anchored picture (wp:anchor) relative to its paragraph,
	 * column or page, and wraps the text around it; WordXmlPictureE20 stamps
	 * that geometry on the fo:external-graphic (lengths in pt, x from the
	 * column's left edge, y "p:" from the paragraph's top or "page:" from the
	 * page top) and this turns it into what FOP can do:
	 * <ul>
	 * <li>square/tight/through wrap: an fo:float at the left or right edge
	 * (whichever the picture is nearer), padded so the picture sits where Word
	 * puts it, text on the other side only (Word flows text on both sides of a
	 * picture in the middle);</li>
	 * <li>top-and-bottom wrap: a block-container as tall as the picture at the
	 * paragraph's top;</li>
	 * <li>no wrap (behind or in front of text): an absolutely positioned
	 * block-container inside a zero-height one at the paragraph's top, so it
	 * takes no space; page-relative positions use fixed positioning.</li>
	 * </ul>
	 * A float is only used where docx4j.convert.out.fo.pictures.float allows it
	 * (FOConversionContext.FLOAT_PROPERTY); the picture is laid out top-and-bottom
	 * otherwise.
	 * The picture's block uses a tiny font and zero line-height so its top is
	 * exactly the container's top (FOP otherwise offsets it by the block font's
	 * ascender).
	 * <p>Floats only work in the main flow - FOP reports "fo:float (on fo:table)
	 * isn't implemented" and paints nothing at all for one in a table cell - so
	 * where there is no float to be had a wrapped picture takes the text box's
	 * treatment ({@link #anchorTextBox}, §9.2): narrower than 60% of its measure
	 * (the cell's content width in a cell, the text column otherwise) it is
	 * positioned where Word puts it and takes no space, and wider than that it
	 * reserves its height as a top-and-bottom wrap does.  In the flow a picture is
	 * floated however wide it is, since Word wraps beside one which leaves any room
	 * at all (measured: text beside a 348pt picture on a 453.55pt column), until it
	 * leaves no room - over 90% of the measure - where Word puts the text below it
	 * and FOP would anchor the float to a line and paint the picture over the page
	 * edge.  A picture with a page-relative vertical position is fixed without
	 * wrapping.</p>
	 */
	static void anchorImages(Document doc) {
		anchorImages(doc, 12);
	}

	/** @param compatibilityMode the document's, for a header's shape ({@link #regionPlace})  @since 17.3.7 */
	static void anchorImages(Document doc, int compatibilityMode) {
		// instream-foreign-object as well as external-graphic: since 17.1.0 a WMF/EMF
		// picture is drawn as SVG inside one of those (CR-011), and it anchors the same
		List<Element> graphics = elements(doc, "external-graphic");
		graphics.addAll(elements(doc, "instream-foreign-object"));
		for (Element g : graphics) {
			String kind = g.getAttribute(HINT_ANCHOR);
			if (kind == null || kind.length() == 0) continue;
			try {
				anchorImage(doc, g, kind, compatibilityMode);
			} catch (RuntimeException e) {
				log.warn("Anchored picture left in the flow: " + e.getMessage(), e);
			}
			for (String hint : ANCHOR_HINTS) g.removeAttribute(hint);
			if (g.getParentNode() instanceof Element) ((Element) g.getParentNode()).removeAttribute(HINT_HOLDER_TOP_SPACE);
		}
	}

	/** On an anchored picture's holder block while it is placed: the part of its top that is its paragraph's
	 *  space-before, for {@link #positioned(Document, Element, double, double, double, double, boolean, double)}.
	 *  @since 17.3.8 */
	private static final String HINT_HOLDER_TOP_SPACE = "docx4j-anchor-top-space";

	private static void anchorImage(Document doc, Element g, String kind, int compatibilityMode) {
		double w = Double.parseDouble(g.getAttribute("docx4j-anchor-w"));
		double h = Double.parseDouble(g.getAttribute("docx4j-anchor-h"));
		double x = Double.parseDouble(g.getAttribute("docx4j-anchor-x"));
		double col = Double.parseDouble(g.getAttribute("docx4j-anchor-col"));
		double ml = Double.parseDouble(g.getAttribute("docx4j-anchor-ml"));
		String y = g.getAttribute("docx4j-anchor-y");
		boolean pageY = y.startsWith("page:");
		double off = Double.parseDouble(y.substring(y.indexOf(':') + 1));
		String[] dist = g.getAttribute("docx4j-anchor-dist").split(" ");
		double distL = Double.parseDouble(dist[0]), distR = Double.parseDouble(dist[1]),
				distT = Double.parseDouble(dist[2]), distB = Double.parseDouble(dist[3]);
		/* Word wraps a square or top-and-bottom object round its box with its effect extent
		 * added, then its distances: measured on CR-080 phase 4's wrap probes, where the text
		 * beside a 144pt picture or shape starts at 226.18 with r = 1pt, 225.22 with none, 228.1
		 * with 3pt on every side, and the wrap's foot a line lower with b = 3pt; a 6pt line with
		 * no effect extent wraps as a 1pt one.  Until 17.3.7 docx4j left it out (its alignment as
		 * well, which WordXmlPictureE20 now takes).  Tight and through carry no such hint: Word
		 * wraps their polygon in the extent's box.  @since 17.3.7 */
		String[] effect = g.getAttribute(HINT_ANCHOR_EFFECT).trim().split("\\s+");
		final double effectTop = effect.length == 4 ? Double.parseDouble(effect[1]) : 0;
		if (effect.length == 4) {
			distL += Double.parseDouble(effect[0]);
			distT += Double.parseDouble(effect[1]);
			distR += Double.parseDouble(effect[2]);
			distB += Double.parseDouble(effect[3]);
		}

		// in a table cell Word measures the position from the cell (@since 17.3.3)
		Element cell = ancestorCell(g);
		// a header's or footer's cell: marked for static content's lines, as anchorTextBox's (17.3.9, trial)
		boolean regionCellSquare = cell != null && "square".equals(kind) && staticContentWrap()
				&& staticContentFlowName(g) != null;
		double[] inCell = cell == null ? null : placeInCell(cell, g.getAttribute(HINT_ANCHOR_CELL), w);
		if (inCell != null) {
			if (!Double.isNaN(inCell[0])) x = inCell[0];
			if (!Double.isNaN(inCell[1])) {
				off = inCell[1];
				pageY = false;
				kind = "none";
			} else {
				inCell = null; // the vertical reading is the paragraph's, as before
			}
		}
		/* A picture or drawn shape positioned from its paragraph (relativeFrom="paragraph", "t:") is measured from the
		 * paragraph's top, which lies above its space-before by the part the previous paragraph's space-after does not
		 * cover, as a text-relative VML box is (textRelativeTop).  Issue 705's item 3, Word round dx17-i705-w1: at
		 * posOffset 0 in a paragraph with 36pt before, the picture's top is the previous paragraph's foot plus that
		 * paragraph's space-after: 26pt above the anchor's line after 10pt, 12pt after 24pt, level with it after 48pt.
		 * Until 17.3.8 docx4j measured from the wrapper, which sits below the block's space-before: 26, 12 and 0pt low.
		 * A top border's part is the VML box's measurement, not this round's.  HTML auto spacing before is stepped
		 * back over as a stated space is (round dx17-i705-w2).  @since 17.3.8 */
		Element anchorPara = enclosingParagraph(g);
		double topSpace = 0, stepBack = 0;
		if (y.startsWith("t:") && inCell == null && anchorPara != null) {
			stepBack = textRelativeTop(anchorPara);
			off -= stepBack;
			topSpace = textRelativeSpace(anchorPara);
		}
		// Word grows the row to contain it (@since 17.3.3)
		if (cell != null) {
			double top = inCell != null ? off : pageY ? Double.NaN : paragraphTopInCell(cell, g) + off;
			growRowToContain(cell, g.getAttribute(HINT_ANCHOR_CELL_FOOT), top, h);
		}

		if (inCell == null && whollyOffThePage(g, pageY, off, h)) {
			log.debug("An anchored picture is wholly off the page; Word paints none of it");
			g.getParentNode().removeChild(g);
			return;
		}

		Element para = anchorPara;
		if (para == null) return; // leave it inline

		// in a multi-column section the anchor hints' "column" is the section's whole
		// text column; Word's is the column the object is anchored in (@since 17.1.0)
		double oneColumn = columnWidthPt(para);
		if (oneColumn > 0) col = oneColumn;

		// the picture at its extent (content-width/height carry rounded pixels)
		g.setAttribute("content-width", pt(w));
		g.setAttribute("content-height", pt(h));
		Element holder = doc.createElementNS(FO_NS, "fo:block");
		holder.setAttribute("font-size", "0.1pt");
		holder.setAttribute("line-height", "0pt");
		// for positioned(): the space-before its top steps back over, which the renderer gives back at a page's top
		if (topSpace > 0) holder.setAttribute(HINT_HOLDER_TOP_SPACE, pt(topSpace));
		holder.appendChild(g); // moves it out of its run

		final String wrapKind = kind;  // Word's wrap, before the cases below override it
		/* A header's or footer's wrapped picture or shape, on fop/CR-048's renderer: positioned, the region's text as
		 * without it (the rule of corpus 17, below, for every one), and the body kept clear of its band (regionPlace;
		 * CR-086 phase 4b).  */
		final boolean narrowInRegion = col > 0 && w < 0.6 * col;
		/* A header's or footer's wrapped shape whose box, with its side distances, lies wholly outside the column (in
		 * the side margin) moves no line: Word for Mac's round regionobst2 (a shape from x 10 to 60 on a 72pt margin,
		 * square and top and bottom alike, a header's as the body's; one from 40 to 140, across the column's edge,
		 * acts from that edge).  docx4j reserved a mode-15 header's band for it (regionBand), the whole body below it
		 * on every page: three pages for Word's two.  So it is drawn where it is, as one not wrapped.  @since 17.3.9 */
		if (inCell == null && col > 0 && staticContentFlowName(para) != null && missesColumn(x, w, distL, distR, col)) {
			kind = "none";
		}
		/* One lying in the body's area is an obstacle to the body's lines on every page, where the renderer makes it
		 * one (regionObstacle): positioned where it was, and marked.  */
		boolean obstacle = inCell == null && regionObstacle(para, g, kind, narrowInRegion, false, pageY, off, h, distT, distB);
		/* Where the renderer lays the region's lines round it (fop/CR-103 phase 2), a narrow square one from mode 15 is
		 * positioned where it was and marked as a body drawing is: absolute in its zero-height holder, or, in a header,
		 * fixed on the page (regionLinesWrapHere).  */
		if (!obstacle && inCell == null && "square".equals(kind) && narrowInRegion
				&& regionLinesWrapHere(para, g, pageY, compatibilityMode)) {
			Element marked = positioned(doc, holder, x, off, w, h, pageY, ml);
			Element c = firstElementChild(marked);
			String sides = g.getAttribute(HINT_ANCHOR_SIDES).trim();
			wrapAround(c, "square", sides.isEmpty() ? "both" : sides, distT, distB, distL, distR);
			markAnchoredBand(doc, c, 0, false, noOverlap(g));
			insertAnchorWrapper(para, marked);
			return;
		}
		RegionPlace region = inCell == null && !obstacle
				? regionPlace(para, g, kind, pageY, off, h, distT, distB, compatibilityMode) : null;
		if (region != null) {
			Element positioned = positioned(doc, holder, x, region.top, w, h, region.fixed, ml);
			wrapAround(firstElementChild(positioned), "square".equals(kind) ? "square" : "top-and-bottom",
					"square".equals(kind) ? (g.getAttribute(HINT_ANCHOR_SIDES).length() > 0 ? g.getAttribute(HINT_ANCHOR_SIDES) : "both") : "",
					distT, distB, distL, distR);
			insertAnchorWrapper(para, positioned);
			return;
		}
		/* From mode 15: positioned at its offset, its band reserved in the region's flow (regionBand; CR-086 phase 4c) */
		RegionBand band15 = inCell == null && !obstacle
				? regionBand(para, null, kind, narrowInRegion, pageY, off, h, distT, distB, col, compatibilityMode)
				: null;
		if (band15 != null) {
			insertAnchorWrapper(para, positioned(doc, holder, x, off, w, h, pageY, ml));
			band15.reserve(doc, para);
			return;
		}
		// a narrow square one across the body's edge, which neither of those takes: the body's lines beside it
		if (!obstacle && inCell == null) {
			obstacle = regionObstacle(para, g, kind, narrowInRegion, true, pageY, off, h, distT, distB);
		}
		if (obstacle) {
			Element marked = positioned(doc, holder, x, off, w, h, pageY, ml);
			if (pageY) marginY(doc, firstElementChild(marked), g.getAttribute(HINT_ANCHOR_MARGIN_Y));
			boolean sq = "square".equals(kind);
			wrapAround(firstElementChild(marked), sq ? "square" : "top-and-bottom",
					sq ? (g.getAttribute(HINT_ANCHOR_SIDES).length() > 0 ? g.getAttribute(HINT_ANCHOR_SIDES) : "both") : "",
					distT, distB, distL, distR);
			insertAnchorWrapper(para, marked);
			return;
		}
		if (pageY) kind = "none"; // FOP cannot wrap text around a page-positioned object
		/* A picture Word draws behind the text (wp:anchor/@behindDoc="1") is wrapped as one in
		 * front of it is: behindDoc says where it is painted, its wrap element how the text goes
		 * round it.  On CR-080 phase 4's wrap probes (mode 15) a picture or shape behind the text
		 * wrapped square lays its paragraph out line for line as the same in front (fw10-13,
		 * fw11-13); ledger8 found wrapTight applied in mode 14 (8371); and the mode 14 document
		 * the rule of 17.1.0 to 17.3.6, that such a picture displaces nothing, was read from
		 * (4253, a 155.25pt logo at -22.85pt) has Word centring its anchor paragraph's heading in
		 * the room beside the logo, its caption below the logo's foot.  What had put the caption
		 * beside it in docx4j was the offset above the paragraph, which the float left out
		 * (placed at the paragraph's top, its foot 22.85pt low): such a picture is now drawn
		 * where its offset puts it, its band only what lies below the paragraph's top (below).
		 * @since 17.3.7 */
		if ("square".equals(kind) && !FOConversionContext.useFloats()) {
			kind = "topAndBottom"; // the property asks for the picture to be in the flow
		} else if ("square".equals(kind) && oneColumn > 0) {
			/* A multi-column region: FOP paints no float there at all, and a reservation
			 * is charged to the column the anchor is in - where Word wraps the text
			 * beside the object inside its own column, or draws it in another column
			 * altogether.  Positioning it is the closer of the two: measured on a
			 * two-column page whose 186.75pt text box sits in a 213pt column, reserving
			 * its height cost a page and took line parity from 0.478 to 0.087, and on a
			 * landscape two-column document the reservation put the title at y=323.0
			 * against Word's 37.0.  @since 17.1.0 */
			kind = "none";
		} else if ("square".equals(kind)) {
			double measure = anchorMeasure(para, col);
			if (!floatsAllowed(para)) {
				// no float to be had here (a table cell, a header or footer, a footnote):
				// the §9.2 rule, positioned where Word puts it or reserving its height
				kind = (measure > 0 && w < 0.6 * measure) ? "none" : "topAndBottom";
			} else if (measure > 0 && w > 0.9 * measure) {
				// a picture with no room for text beside it: Word puts the text below it,
				// which is what the flow does anyway, and FOP would otherwise anchor the
				// float to a line and paint the picture over the page edge
				kind = "topAndBottom";
			}
		}
		/* A picture whose horizontal position puts it in a *later* column reserves
		 * nothing in the column its anchor is in: Word lays it out in the column it
		 * occupies, and the flow beside it is untouched.  Measured on a landscape
		 * two-column document (columns 360.675pt) whose 340.15 x 246.75pt picture is
		 * anchored at 406.0pt from the margin: Word draws it at x=448.5 in column 2 and
		 * keeps its title at y=37.0, where the 278.4pt reservation at the head of
		 * column 1 put ours at 323.0.  An absolutely positioned container is measured
		 * from the same origin, so it lands where Word puts it.  @since 17.1.0 */
		if (oneColumn > 0 && x >= oneColumn && !"none".equals(kind)) kind = "none";
		/* In a header or footer, a paragraph whose only content is floating drawings takes no
		 * space for them: Word sizes the region on its in-flow paragraphs and lays out the text
		 * after such a picture as though it were not there.  Measured on corpus document 17, a
		 * header of a 54pt wrapTopAndBottom logo and then a paragraph of text: Word's text is at
		 * y=77.5, beside the logo, and its body at 97.6, where reserving the logo's height put
		 * the text at 131.9.  So the picture takes the zero-height treatment below, drawn where
		 * it was, and the region measures what the extent pre-pass measures - a copy without
		 * such drawings (FOPAreaTreeHelper.dropFloatingDrawingsFromHeadersFooters, the same
		 * paragraphs) - whether the pre-pass measures it or the renderer does (CR-031 phase 5):
		 * reserving the height, a renderer measuring the real header took 12502's first page,
		 * under a full-page picture, to a body of no height at all.  Not in a table the header
		 * holds (a cell's height is the row's), nor where
		 * docx4j.convert.out.fo.headerExtent.ignoreFloatingObjects=false asks for floating
		 * drawings to count.  @since 17.3.1 */
		if (!"none".equals(kind) && anchorOnlyHeaderFooterParagraph(para)) kind = "none";
		/* A picture taller than the page's body reserves nothing either: Word sets its
		 * paragraph's line at the top of the page and draws the picture overflowing both
		 * margins, at its offset.  Reserving its height, FOP could not place the
		 * block-container on any page and drew the picture across two - corpus document 4957,
		 * a 787.2pt wrapSquare class diagram positioned 69.6pt above its paragraph on a
		 * 697.5pt body, which Word draws once on page 54 and docx4j put on pages 56 and 57;
		 * and capping the reservation at the body still pushed the paragraph's own line onto
		 * a page of its own.  So it takes the zero-height treatment below, positioned where
		 * Word puts it.  @since 17.3.1 */
		if (!"none".equals(kind)) {
			double body = bodyHeightPt(para);
			/* One which is no taller than the body itself, and only lies too low under its anchor, stays wrapped where
			 * the renderer keeps a marked box on its page (WIDE_BOX_AS_OBSTACLE): it is written as the anchored band
			 * below, and moved up to the foot as Word moves it (fz06: a box 100 tall, 700 under an anchor whose top
			 * is at 92, drawn at 669.9 to 769.9, the body's foot; fz08: one 129.4 tall, 360 under an anchor at 458,
			 * at 640.5 to 769.9).  Only one the branch below marks: top and bottom, or square on both sides; another
			 * (square on one side, tight, through) is as before.  @since 17.3.9 */
			boolean marks = "topAndBottom".equals(kind) || ("square".equals(kind) && narrowBoxAsObstacle() && lineSegments()
					&& "square".equals(g.getAttribute(HINT_ANCHOR_WRAP))
					&& ("both".equals(g.getAttribute(HINT_ANCHOR_SIDES)) || g.getAttribute(HINT_ANCHOR_SIDES).length() == 0));
			boolean kept = marks && h <= body && wideBoxAsObstacle() && !pageY && inCell == null && inBodyFlow(para)
					&& !inListItem(para);
			if (body > 0 && Math.max(0, off) + h > body && !kept) kind = "none";
		}

		/* A picture above its paragraph's top (a negative paragraph-relative offset), wrapped
		 * square or top and bottom: Word draws it at its offset and wraps the paragraph's lines
		 * that lie beside it (4253's logo at -22.85pt, its heading centred beside it); docx4j put
		 * it at the paragraph's top, its band's foot too low by the offset.  So it is positioned
		 * as one with no wrap is, and only the band below the paragraph's top is reserved, by an
		 * empty float or block of that height.  In the body's flow only: a header or footer is
		 * sized by what is in it, and there reserving the whole band stays nearer Word's (7733's
		 * header and footer logos at -45.6 and -6.95pt: 110 lines fewer at gate b407 with the
		 * band cut).  @since 17.3.7 */
		/* A drawing anchored in its paragraph and wrapped top and bottom, or square on both sides on line segments, on the
		 * fork's anchored bands (fop/CR-050): Word places it once, from where its paragraph lies, keeps it below the body's
		 * top less its stated effect top, and sets every line its band meets below it (beside it, square), the page's first
		 * and the paragraphs before its anchor's too; drawings in turn (CR-001 section 6.6 items 78 and 79; rounds
		 * anchor-top and cr050-probes, docx4j CR-082-notes/phase1-findings.md section 5: an01 at 36 + 103, an05's -30pt
		 * at 36, the label below the band; c06 below a header past the margin at 66 + 103). So it is the obstacle, marked,
		 * at its offset whatever the offset, the clamp its stated effect top (not distT). Not in a table cell or a list
		 * item, nor wrapped tight or through.  @since 17.3.7 */
		if (anchoredBand() && !pageY && inCell == null && obstaclesInTheLine() && inBodyFlow(para) && !inListItem(para)) {
			boolean band = "topAndBottom".equals(kind);
			boolean square = "square".equals(kind) && lineSegments() && "square".equals(g.getAttribute(HINT_ANCHOR_WRAP))
					&& ("both".equals(g.getAttribute(HINT_ANCHOR_SIDES)) || g.getAttribute(HINT_ANCHOR_SIDES).length() == 0);
			if (band || square) {
				/* The renderer's band steps back over the paragraph's share of the space above it, and its top
				 * border and padding, itself (fop/CR-050 sections 13 and 14, PageBreakingAlgorithm.paragraphAboveHolder):
				 * so the offset as the docx states it, and no fox:top-space, which is for an unmarked box (fop/CR-038).
				 * Stepped back here as well, the box stood the space-before too high: round phase1's P2, the box at
				 * 375.7 and 355.7 for Word's 395.7 under 20 and 40pt before, 8 high under 20 before and 12 after the
				 * paragraph above (fz154, fz155, fz157); bench 63db0bebfc's box 20pt high.  @since 17.3.9 */
				holder.removeAttribute(HINT_HOLDER_TOP_SPACE);
				Element marked = positioned(doc, holder, x, off + stepBack, w, h, false, ml);
				if (band) wrapAround(firstElementChild(marked), "top-and-bottom", "", distT, distB, 0, 0);
				else wrapAround(firstElementChild(marked), "square", "both", distT, distB, distL, distR);
				markAnchoredBand(doc, firstElementChild(marked), effectTop, true, noOverlap(g));
				// a square one leaves room beside it (a wider one was made top and bottom above): NARROW_BOX_AS_OBSTACLE
				if (band || narrowBoxAsObstacle()) markKeepOnPage(firstElementChild(marked), compatibilityMode);
				insertAnchorWrapper(para, marked);
				return;
			}
		}
		/* The band's float covers what of the picture reaches into the column, its wrap distance beyond: a picture that
		 * starts in the left margin (or ends in the right) reserved its whole width from the column's edge.  Wrapped tight
		 * or through, what of its polygon lies in the band (the part below the paragraph's top), at its widest there.
		 * Corpus ndb 559dcf675c's logo, 90.75 wide at -57.05 and 65.85 above its paragraph, tight round a diamond: Word
		 * starts the title's line at 92.6, the diamond's edge at the paragraph's top (11.5 into the column) and the 9pt
		 * distance; docx4j's float started it at 171.8, and the title went to two lines.  @since 17.3.9 */
		if (off < 0 && floatsAllowed(para) && ("square".equals(kind) || "topAndBottom".equals(kind))) {
			double band = off + h + distB;
			Element positioned = positioned(doc, holder, x, off, w, h, false, ml);
			Element space = null;
			double left = x, right = x + w;
			double[] reach = polygonExtent(g.getAttribute(HINT_ANCHOR_POLYGON), w, h, -off, h);
			if (reach != null) {
				left = x + reach[0];
				right = x + reach[1];
			}
			boolean rightFloat = x + w / 2 > col / 2;
			boolean inColumn = rightFloat ? left - distL < col : right + distR > 0;
			if (band > 0 && "square".equals(kind) && inColumn) {
				space = doc.createElementNS(FO_NS, "fo:float");
				space.setAttribute("float", rightFloat ? "right" : "left");
				Element pad = doc.createElementNS(FO_NS, "fo:block");
				pad.setAttribute("padding-left", pt(rightFloat ? distL + Math.min(0, col - left) : Math.max(0, left)));
				pad.setAttribute("padding-right", pt(rightFloat ? Math.max(0, col - right) : distR + Math.min(0, right)));
				pad.setAttribute("start-indent", "0pt");
				pad.setAttribute("end-indent", "0pt");
				pad.appendChild(emptyBox(doc, rightFloat ? Math.max(0, Math.min(col, right) - left)
						: Math.max(0, right - Math.max(0, left)), band));
				space.appendChild(pad);
			} else if (band > 0 && "topAndBottom".equals(kind)) {
				space = emptyBox(doc, -1, band);
			}
			insertAnchorWrapper(para, positioned);
			if (space != null) insertAnchorWrapper(para, space);
			return;
		}

		Element wrapper;
		/* A picture anchored in its paragraph and wrapped square on both sides has text on both sides of it
		 * in Word: each line in the band runs in the segments left and right of it, each at least 18pt on the
		 * raw gap (docx4j CR-080-notes/bothsides-findings.md, fop/CR-024 section 12).  A side float leaves one
		 * side empty; on the fork's line segments the picture is an obstacle positioned where Word puts it
		 * instead, which the lines wrap round on both sides, as CR-032 phase 5's page-anchored ones are.
		 * wrapSquare only: Word wraps tight and through round the picture's polygon, which isn't measured on
		 * both sides (corpus 8371's seven pictures, wrapTight behind the text in mode 14, as obstacles took it
		 * from 68 pages to 81).  Not in a list item, where the fork's renderer can't yet lay one out (corpus
		 * 11741: LMiter's NoSuchElementException).  @since 17.3.7 */
		if ("square".equals(kind) && lineSegments() && inBodyFlow(para) && !inListItem(para)
				&& "square".equals(g.getAttribute(HINT_ANCHOR_WRAP))
				&& ("both".equals(g.getAttribute(HINT_ANCHOR_SIDES)) || g.getAttribute(HINT_ANCHOR_SIDES).length() == 0)) {
			wrapper = positioned(doc, holder, x, off, w, h, false, ml);
			wrapAround(firstElementChild(wrapper), "square", "both", distT, distB, distL, distR);
			insertAnchorWrapper(para, wrapper);
			return;
		}
		if ("square".equals(kind)) {
			boolean right = x + w / 2 > col / 2;
			wrapper = doc.createElementNS(FO_NS, "fo:float");
			wrapper.setAttribute("float", right ? "right" : "left");
			holder.setAttribute("padding-left", pt(right ? distL : Math.max(0, x)));
			holder.setAttribute("padding-right", pt(right ? Math.max(0, col - x - w) : distR));
			// the picture's offset below its paragraph: as the float's offset on a renderer
			// with float-offset (fork CR-023; the lines above it full width, as Word's), else
			// padding inside the float (CR-032 phase 2)
			/* Word's wrap starts distT (and the effect extent's top) above the picture: on
			 * CR-080 phase 4's wrap probes, a picture 24pt below its paragraph's top with distT
			 * 3.6pt has the paragraph's second line, whose box ends within those 3.6pt, set
			 * beside it, where docx4j's float, starting at the picture, set it full width and
			 * every line beside the picture one line late (fw10-01, fw11-01).  So the float
			 * starts that much higher and the picture is padded down to its offset.  @since 17.3.7 */
			if (FopCapabilities.has(FopCapabilities.Capability.FLOAT_OFFSET)) {
				double top = Math.max(0, off - distT);
				if (top > 0) wrapper.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:float-offset", pt(top));
				if (off - top > 0) holder.setAttribute("padding-top", pt(off - top));
			} else if (off > 0) {
				holder.setAttribute("padding-top", pt(off));
			}
			if (distB > 0) holder.setAttribute("padding-bottom", pt(distB));
			wrapper.appendChild(holder);
		} else if ("topAndBottom".equals(kind)) {
			if (bandWith(doc, para, holder, Math.max(0, x), w, Math.max(0, off), h, distB)) {
				return;   // it joined the drawing beside it; that band reserves the height
			}
			/* Word moves every line that meets the band below it, not only the anchor paragraph's: at 30pt below
			 * its paragraph the anchor's one line and the next paragraph's stand above the picture (CR-086 phase
			 * 4a, findings 13.1: p4a-32, where the rule below set the anchor's line under the band).  On the fork's
			 * obstacles the picture is positioned and the lines that meet it go below it, as a text box's do
			 * (anchorTextBox); where the band begins within the first line, the rule below.  @since 17.3.7 */
			if (obstaclesInTheLine() && inBodyFlow(para) && !inListItem(para) && !otherWrappedAnchors(para, g)
					&& linePitchPt(para) > 0 && off - distT >= linePitchPt(para) - 0.01) {
				wrapper = positioned(doc, holder, x, off, w, h, false, ml);
				wrapAround(firstElementChild(wrapper), "top-and-bottom", "", distT, distB, 0, 0);
				insertAnchorWrapper(para, wrapper);
				return;
			}
			if (floatsAllowed(para) && !otherWrappedAnchors(para, g)
					&& linePitchPt(para) > 0 && Math.floor((off - distT) / linePitchPt(para)) >= 1) {
				/* Word keeps the anchor paragraph's lines that end above a top-and-bottom picture's
				 * band (its offset less distT and the effect extent's top) above it, and sets the
				 * rest below it: on CR-080 phase 4's wrap probes a picture 24pt below its paragraph's
				 * top has the paragraph's first line above it, the second at its foot (fw10-07,
				 * fw11-07), where docx4j's band at the paragraph's top put every line below, each a
				 * line low.  docx4j can't split the paragraph round the band (a float as wide as the
				 * column set the second line beside it on the fork, one word past the column's edge),
				 * so, as inFlowOffset does for a positioned table: the picture is drawn at its offset,
				 * out of the flow, and the band at the paragraph's top is shorter by the lines that
				 * fit above it, which are set below it instead; every line after them lands where
				 * Word's does.  Where another drawing wraps in the same paragraph the shared band
				 * (bandWith) stays.  @since 17.3.7 */
				double pitch = linePitchPt(para);
				double above = Math.floor((off - distT) / pitch) * pitch;
				insertAnchorWrapper(para, positioned(doc, holder, x, off, w, h, false, ml));
				double band = off + h + distB - above;
				if (band > 0) insertAnchorWrapper(para, emptyBox(doc, -1, band));
				return;
			}
			wrapper = doc.createElementNS(FO_NS, "fo:block-container");
			wrapper.setAttribute("height", pt(Math.max(0, off) + h + distB));
			wrapper.setAttribute("start-indent", "0pt");
			wrapper.setAttribute("end-indent", "0pt");
			if (off > 0) holder.setAttribute("padding-top", pt(off));
			holder.setAttribute("start-indent", pt(Math.max(0, x)));
			wrapper.appendChild(holder);
		} else {
			wrapper = positioned(doc, holder, x, off, w, h, pageY, ml);
			// in a cell aligned to its middle or foot, the cell's content reaches the picture's foot (alignCellsOnAnchoredExtent)
			if (cell != null && inCell == null && !pageY && "none".equals(wrapKind)) {
				wrapper.setAttribute(HINT_CELL_EXTENT, pt(off + h));
			}
			if (pageY && inCell == null) marginY(doc, firstElementChild(wrapper), g.getAttribute(HINT_ANCHOR_MARGIN_Y));
			/* A page-positioned picture goes with its paragraph's first line, as a box does
			 * (anchorTextBox, K9): its holder has no height, so with no keep FOP may leave it
			 * at the foot of a page whose last line the paragraph does not fit, and a fixed
			 * container paints on its holder's page.  Bench convert_1000 30aaf19677: the
			 * paragraph's line went to page 2, the picture was drawn at page 1's margin top,
			 * over another, and page 2 had no wrap (Word: page 2).  With an obstacle band
			 * reaching below the page's last line the fork's breaker still drops the keep
			 * there (handed to the fork session, 2026-12-13).  @since 17.3.9 */
			if (pageY && inCell == null) {
				wrapper.setAttribute("keep-with-next.within-page", "always");
				wrapper.setAttribute("keep-with-next.within-column", "always");
			}
			// on the fork's obstacles the page's lines wrap round it (CR-032 phase 5), behind the
			// text as well (above)
			if (pageY && ("square".equals(wrapKind) || "topAndBottom".equals(wrapKind))
					&& obstaclesInTheLine() && inBodyFlow(para)) {
				wrapAround(firstElementChild(wrapper), "square".equals(wrapKind) ? "square" : "top-and-bottom",
						g.getAttribute(HINT_ANCHOR_SIDES), distT, distB, distL, distR);
				// top and bottom: the lines its band meets below it, those before its anchor too (fop/CR-050; an04)
				if ("topAndBottom".equals(wrapKind) && anchoredBand() && !inListItem(para)) {
					markAnchoredBand(doc, firstElementChild(wrapper), 0, false, noOverlap(g));
				}
			}
		}
		Element placed = wrapper == null ? null : firstElementChild(wrapper);
		if (regionCellSquare && inCell == null && placed != null && isFo(wrapper, "block-container")
				&& lengthPt(wrapper.getAttribute("height")) <= 0 && "absolute".equals(placed.getAttribute("absolute-position"))
				&& !placed.hasAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "wrap")) {
			String sides = g.getAttribute(HINT_ANCHOR_SIDES).trim();
			wrapAround(placed, "square", sides.isEmpty() ? "both" : sides, distT, distB, distL, distR);
		}
		if (inCell != null) insertAtCellTop(cell, wrapper);
		else insertAnchorWrapper(para, wrapper);
	}

	/** Whether another drawing in this paragraph, not yet placed, wraps square or top and bottom. */
	private static boolean otherWrappedAnchors(Element para, Element g) {
		for (String name : new String[] { "external-graphic", "instream-foreign-object" }) {
			NodeList nl = para.getElementsByTagNameNS(FO_NS, name);
			for (int i = 0; i < nl.getLength(); i++) {
				Element e = (Element) nl.item(i);
				if (e == g) continue;
				String k = e.getAttribute(HINT_ANCHOR);
				if ("square".equals(k) || "topAndBottom".equals(k)) return true;
			}
		}
		return false;
	}

	/**
	 * A page-positioned container placed relative to the margin: {@code docx4j:margin-y}, the edge of the margin box
	 * its top was aligned to ({@link #HINT_ANCHOR_MARGIN_Y}: "top", "center" or "bottom"), and {@code docx4j:margin-box},
	 * that box ("top bottom" in pt from the page's top), for a renderer with
	 * {@link FopCapabilities.Capability#MARGIN_Y}.  Word measures such a shape from the body as laid out, below a
	 * header that runs past the top margin and above a footer that runs past the bottom one, which only the renderer
	 * knows (fop/CR-018's measured extents); the top written here is the stated margins', and the renderer shifts it by
	 * as far as the named edge of the body moved (fop/CR-045; cr083-phase4b-margin, CR-083-notes/phase4-findings.md
	 * section 11: VML and DrawingML alike, wv47-14's watermark 12.4pt high without).  Not for a shape in a table cell,
	 * which Word measures from the cell.  @since 17.3.7
	 */
	private static void marginY(Document doc, Element box, String hint) {
		if (box == null || hint == null || hint.trim().length() == 0) return;
		if (!(marginYForTest != null ? marginYForTest : FopCapabilities.has(FopCapabilities.Capability.MARGIN_Y))) return;
		String ns = extensionNamespace();
		if (ns == null) return;
		String[] parts = hint.trim().split("\\s+");
		if (!doc.getDocumentElement().hasAttribute("xmlns:docx4j")) {
			doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
		}
		box.setAttributeNS(ns, "docx4j:margin-y", parts[0]);
		/* The box the top was aligned in, the stated margins, which the renderer shifts from: the page master's body
		 * can't carry a margin smaller than its header or footer distance (its region-body margin is clamped at 0;
		 * corpus 1806, a footer at 36 over a bottom margin of 13.7, shifted 11.1 too far from the master's).  */
		if (parts.length == 3) box.setAttributeNS(ns, "docx4j:margin-box", parts[1] + " " + parts[2]);
	}

	/** An anchored picture's holder positioned at (x, top) from its paragraph's top (or, pageY, fixed on the page),
	 *  taking no space: an absolutely positioned block-container in a zero-height one. */
	private static Element positioned(Document doc, Element holder, double x, double top, double w, double h,
			boolean pageY, double ml) {
		Element wrapper = doc.createElementNS(FO_NS, "fo:block-container");
		wrapper.setAttribute("height", "0pt");
		wrapper.setAttribute("overflow", "visible");
		wrapper.setAttribute("start-indent", "0pt");
		wrapper.setAttribute("end-indent", "0pt");
		Element abs = doc.createElementNS(FO_NS, "fo:block-container");
		abs.setAttribute("absolute-position", pageY ? "fixed" : "absolute");
		abs.setAttribute("top", pt(top));
		abs.setAttribute("left", pt(pageY ? x + ml : x));
		abs.setAttribute("width", pt(w));
		abs.setAttribute("height", pt(h));
		abs.setAttribute("overflow", "visible");
		/* What FO discards of the anchor's space-before where the paragraph opens a page, the renderer gives back, as
		 * for a text-relative box (anchorTextBox; hook box-top-space).  @since 17.3.8 */
		if (!pageY && holder.hasAttribute(HINT_HOLDER_TOP_SPACE) && hook(FopCapabilities.Capability.BOX_TOP_SPACE)) {
			abs.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:top-space",
					holder.getAttribute(HINT_HOLDER_TOP_SPACE));
		}
		/* The picture at the container's top: on a 0pt line of a 0.1pt font FOP sets it
		 * 0.045pt above it (a 36pt logo at 18.475 for a top of 18.52), into the border of a
		 * cell whose top it is placed at - which at screen resolutions then lost that border
		 * under it, where Word's, 0.02pt above its picture, shows.  A 0pt font puts it at
		 * 18.52; a normal line 0.014pt below, into the border under a row grown to it.
		 * Positioned, the line moves nothing else.  @since 17.3.3 */
		holder.setAttribute("font-size", "0pt");
		abs.appendChild(holder);
		wrapper.appendChild(abs);
		return wrapper;
	}

	/**
	 * A wrap polygon's horizontal extent over part of its picture's height: the least and greatest x, in pt from the
	 * picture's left, of its outline where it lies between y0 and y1 (pt from the picture's top), its edges cut there.
	 * The polygon is in 21600ths of the extent, as {@code wp:wrapPolygon} states it, and closed.  Null where there is
	 * none, it can't be read, or none of it lies in that range.  @since 17.3.9
	 */
	static double[] polygonExtent(String polygon, double w, double h, double y0, double y1) {
		if (polygon == null || polygon.trim().isEmpty() || w <= 0 || h <= 0 || y1 < y0) return null;
		String[] v = polygon.trim().split("\\s+");
		if (v.length < 6 || v.length % 2 != 0) return null;
		int n = v.length / 2;
		double[] px = new double[n], py = new double[n];
		try {
			for (int i = 0; i < n; i++) {
				px[i] = Double.parseDouble(v[2 * i]) / 21600d * w;
				py[i] = Double.parseDouble(v[2 * i + 1]) / 21600d * h;
			}
		} catch (NumberFormatException e) {
			return null;
		}
		double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
		for (int i = 0; i < n; i++) {
			double ax = px[i], ay = py[i], bx = px[(i + 1) % n], by = py[(i + 1) % n];
			double lo = Math.max(y0, Math.min(ay, by)), hi = Math.min(y1, Math.max(ay, by));
			if (lo > hi) continue;
			if (ay == by) { // a level edge lying in the range
				min = Math.min(min, Math.min(ax, bx));
				max = Math.max(max, Math.max(ax, bx));
				continue;
			}
			for (double y : new double[] { lo, hi }) { // the edge cut to the range: its x at each end
				double xAt = ax + (bx - ax) * (y - ay) / (by - ay);
				min = Math.min(min, xAt);
				max = Math.max(max, xAt);
			}
		}
		return min <= max ? new double[] { min, max } : null;
	}

	/** An empty block-container of this height (and width, unless negative), which reserves the space. */
	private static Element emptyBox(Document doc, double w, double h) {
		Element box = doc.createElementNS(FO_NS, "fo:block-container");
		if (w >= 0) box.setAttribute("width", pt(w));
		box.setAttribute("height", pt(h));
		box.setAttribute("start-indent", "0pt");
		box.setAttribute("end-indent", "0pt");
		Element empty = doc.createElementNS(FO_NS, "fo:block");
		empty.setAttribute("font-size", "0.1pt");
		empty.setAttribute("line-height", "0pt");
		box.appendChild(empty);
		return box;
	}

	/**
	 * Puts an anchored object's wrapper at the head of its paragraph, with the wrappers
	 * which take no space ahead of those which reserve height.
	 *
	 * <p>An absolutely positioned container is placed relative to its own zero-height
	 * wrapper - an fo:block-container is a reference area - so that wrapper has to sit at
	 * the paragraph's top for the docx's offset to mean what Word means by it.  Measured
	 * on a cell holding a full-width wrapped picture and a small one 10.6pt below the
	 * paragraph's top: with the reservation first, the small picture came out at 179.9
	 * where Word has it at 81.5, one reserved height (98.6pt) low.</p>
	 *
	 * @since 17.1.0
	 */
	/**
	 * Put this {@code wrapTopAndBottom} drawing <b>beside</b> one already placed in the
	 * same paragraph rather than below it, whatever its horizontal position; true where it
	 * was placed.
	 *
	 * <p>{@code wrapTopAndBottom} says that <em>text</em> does not flow beside the object,
	 * and each such drawing therefore reserves its own band of the flow.  It does not say
	 * that another <em>drawing</em> cannot sit there: Word puts two anchored in one
	 * paragraph side by side, each at its own {@code positionV}, reserving the band once.
	 *
	 * <p>Measured on the {@code anchor-side-by-side} probe against Word's own PDF, on a
	 * 451.3pt column with 200 x 100pt pictures at {@code positionV} 10pt and 12pt:
	 * <ul>
	 * <li>at {@code posOffset} 0 and 240pt Word draws them at x=72.00 and x=312.00, tops
	 *     149.20 and 151.20 - 2.00pt apart, the offsets the docx asks for - and reserves
	 *     112pt = max(offset + height), the next line's box beginning at the band's bottom;
	 * <li>at 0 and 150pt, <b>overlapping by 50pt</b>, Word bands them just the same: x=72.00
	 *     and x=222.00, tops 314.59 and 316.59, one 112pt band, the two overlapping on the
	 *     page with the later anchor painted on top;
	 * <li>at 0 and 200pt, touching exactly, likewise;
	 * <li>anchored in <b>two</b> paragraphs, with a text paragraph between, Word does
	 *     <b>not</b> band them: each takes its own band (110pt and 112pt) with the
	 *     intervening text between, even though their x values are disjoint.
	 * </ul>
	 *
	 * <p>So horizontal overlap is no bar to the band - before 17.2.0's first reading was
	 * corrected here, an overlapping pair was stacked, which reserved 222pt for Word's 112
	 * and reversed the pair's order - and the paragraph is.  Note what the rule is
	 * <b>not</b>: it is not that the two share a {@code positionV}; each member keeps its
	 * own offset.  What the band does is stop one reserving space against the other.  The
	 * band's height is the greatest extent of its members and its horizontal extent is
	 * their union; its members are positioned within it, so a member's own offset is
	 * measured from the same origin it was before, and they are appended in document
	 * order, which is the order Word paints them in.
	 *
	 * <p>Only drawings anchored in the <b>same paragraph</b> can be banded here: the
	 * wrappers are siblings at that paragraph's head, and two anchored in different
	 * paragraphs have no common origin at this point in the FO.  The probe's fourth case
	 * shows that limit is Word's own behaviour and needs no lifting.
	 *
	 * @since 17.2.0
	 */
	private static boolean bandWith(Document doc, Element para, Element holder,
			double x, double w, double off, double h, double distB) {
		for (Node n = para.getFirstChild(); n instanceof Element; n = n.getNextSibling()) {
			Element sibling = (Element) n;
			if (!isFo(sibling, "block-container") || takesNoSpace(sibling)) continue;
			if (bandExtent(sibling) == null) continue;   // not a placed topAndBottom wrapper
			Element band = asBand(doc, sibling);
			band.appendChild(positioned(doc, holder, x, off, w, h));
			double reach = off + h + distB;
			if (reach > lengthPt(band.getAttribute("height"))) band.setAttribute("height", pt(reach));
			return true;
		}
		return false;
	}

	/** The horizontal extent [start, end] a placed {@code topAndBottom} wrapper occupies -
	 *  the union of its members' - or null where it is not one, which is what
	 *  {@link #bandWith} uses it for: Word bands whatever the extents are, so the extent
	 *  itself is not a test, only a wrapper it can read one from is a band.  @since 17.2.0 */
	private static double[] bandExtent(Element wrapper) {
		double from = Double.MAX_VALUE, to = -Double.MAX_VALUE;
		for (Node n = wrapper.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			double x, w;
			if (isFo(child, "block-container") && child.hasAttribute("absolute-position")) {
				x = lengthPt(child.getAttribute("left"));
				w = lengthPt(child.getAttribute("width"));
			} else if (isFo(child, "block")) {
				x = lengthPt(child.getAttribute("start-indent"));
				w = graphicWidthPt(child);
			} else {
				return null;
			}
			if (w <= 0) return null;
			from = Math.min(from, x);
			to = Math.max(to, x + w);
		}
		return to > from ? new double[] { from, to } : null;
	}

	/** The width of the picture a holder block carries, or 0. @since 17.2.0 */
	private static double graphicWidthPt(Element holder) {
		for (Node n = holder.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && "external-graphic".equals(((Element) n).getLocalName())) {
				return pictureWidthPt((Element) n);
			}
		}
		return 0;
	}

	/** This wrapper with its members positioned rather than stacked, so another drawing
	 *  can share it.  A wrapper which already holds positioned members is returned as it
	 *  is.  @since 17.2.0 */
	private static Element asBand(Document doc, Element wrapper) {
		wrapper.setAttribute("overflow", "visible");
		List<Element> holders = new ArrayList<Element>();
		for (Node n = wrapper.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && isFo((Element) n, "block")) holders.add((Element) n);
		}
		for (Element holder : holders) {
			double x = lengthPt(holder.getAttribute("start-indent"));
			double off = lengthPt(holder.getAttribute("padding-top"));
			double w = graphicWidthPt(holder);
			double h = 0;
			for (Node c = holder.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (c instanceof Element && "external-graphic".equals(((Element) c).getLocalName())) {
					h = pictureHeightPt((Element) c);
				}
			}
			holder.removeAttribute("start-indent");
			holder.removeAttribute("padding-top");
			// the holder is put inside the new container, so it has to be replaced in the
			// wrapper by that container before it is moved into it
			Element abs = positioned(doc, null, x, off, w, h);
			wrapper.replaceChild(abs, holder);
			abs.appendChild(holder);
		}
		return wrapper;
	}

	/** One member of a band: an absolutely positioned container at its own offset and
	 *  indent, measured from the band's own reference area.  @since 17.2.0 */
	private static Element positioned(Document doc, Element holder, double x, double off,
			double w, double h) {
		Element abs = doc.createElementNS(FO_NS, "fo:block-container");
		abs.setAttribute("absolute-position", "absolute");
		abs.setAttribute("top", pt(off));
		abs.setAttribute("left", pt(x));
		if (w > 0) abs.setAttribute("width", pt(w));
		if (h > 0) abs.setAttribute("height", pt(h));
		abs.setAttribute("overflow", "visible");
		if (holder != null) abs.appendChild(holder);
		return abs;
	}

	/**
	 * Where Word puts an object anchored in a table cell, read from its
	 * {@link #HINT_ANCHOR_CELL}: Word measures the position from the cell rather than from
	 * the page or the text column - {@code relativeFrom="page"} from the cell's left edge
	 * and its top, {@code "margin"} and {@code "column"} from its text (inside the left
	 * cell margin) and its top - in mode 15 whatever {@code layoutInCell} says (the
	 * measurements are on WordXmlPictureE20.stampAnchorHints).
	 *
	 * <p>So docx4j drew m1's letterhead logo, {@code page} 0.75pt below and
	 * {@code margin} 139.25pt right, at the top of the page and 139.25pt from its margin,
	 * across the table's first cell, where Word draws it in the second.</p>
	 *
	 * @param cell the fo:table-cell the anchor is in
	 * @param hint the hint's value ("" where there is none)
	 * @param w the object's width
	 * @return {x, top}, x from the cell's content edge and top from its content top, or NaN
	 *         for a reading the hint does not give; null where it gives neither
	 * @since 17.3.3
	 */
	private static double[] placeInCell(Element cell, String hint, double w) {
		if (hint == null || hint.length() == 0) return null;
		String[] parts = hint.trim().split("\\s+");
		if (parts.length != 2) return null;
		double padL = lengthPt(cell.getAttribute("padding-left"));
		double padR = lengthPt(cell.getAttribute("padding-right"));
		double padT = lengthPt(cell.getAttribute("padding-before"));
		if (padT == 0) padT = lengthPt(cell.getAttribute("padding-top"));
		double x = Double.NaN, top = Double.NaN;
		String h = parts[0];
		if (h.startsWith("edge:") || h.startsWith("text:")) {
			boolean edge = h.startsWith("edge:");
			String v = h.substring(5);
			double content = cellContentWidthPt(cell);
			// x is from the content edge cellLineWidth leaves, the cell's text; the cell's own
			// edges are its borders' inner edges (probe table-border-geometry case 12: a picture
			// aligned left in its cell starts at the left border's inner edge, one aligned right
			// ends at the right border's), where until 17.3.3 the right-aligned one ran over the
			// whole border
			double inner = content + padL + padR, start = padL, text = content;
			Element tbl = ancestorTable(cell);
			if (tbl != null && "collapse".equals(tbl.getAttribute("border-collapse"))
					&& !"rl-tb".equals(writingMode(cell))) {
				// the paddings cellLineWidth will write: the text where Word's starts, the measure
				// the border allowance's
				boolean spans = spansRows(tbl);
				double[] border = collapsedSideBordersPt(cell, tbl, spans);
				start = textStartPaddingPt(cell, tbl, spans);
				inner -= (border[0] + border[1]) / 2;
				text = inner - padL - allowanceEndPt(cell, "padding-right", spans);
			}
			double base = edge ? -start : 0;
			if (v.startsWith("@")) {
				double room = (edge ? inner : text) - w;
				String align = v.substring(1);
				if ("center".equals(align)) x = base + room / 2;
				else if ("right".equals(align) || "outside".equals(align)) x = base + room;
				else x = base;                   // left, inside
			} else {
				x = base + lengthPt(v + "pt");
			}
		}
		if (parts[1].startsWith("top:")) top = lengthPt(parts[1].substring(4) + "pt") - padT;
		if (Double.isNaN(x) && Double.isNaN(top)) return null;
		return new double[] { x, top };
	}

	/**
	 * Word grows a table row so that an object its cell lays out and wraps the cell's text
	 * round (square, tight or through; {@link #HINT_ANCHOR_CELL_FOOT}) ends inside the cell,
	 * where docx4j's zero-height wrapper let the row end at its text: a letterhead's one-line
	 * row holding a 36pt logo ended 22pt above Word's, and everything below it on the page
	 * with it.  So the row's height - which FOP takes as a minimum for each cell's content,
	 * its padding and borders added - becomes at least the object's foot below the cell's
	 * text top, plus what the hint says below it (distB in mode 15).  An exact row keeps its
	 * height, as Word's does (probe anchor-in-cell-row-height case 13); a cell spanning rows
	 * is left, its foot being in another row.
	 *
	 * @param cell the fo:table-cell the anchor is in
	 * @param foot the hint's value ("" where Word does not grow the cell for it)
	 * @param top the object's top below the cell's text top, NaN where not known
	 * @param h the object's height
	 * @since 17.3.3
	 */
	private static void growRowToContain(Element cell, String foot, double top, double h) {
		if (foot == null || foot.length() == 0 || Double.isNaN(top)) return;
		if (!(cell.getParentNode() instanceof Element)) return;
		Element row = (Element) cell.getParentNode();
		if (!isFo(row, "table-row") || exactRow(row)) return;
		String spanned = cell.getAttribute("number-rows-spanned");
		if (spanned.length() > 0 && !"1".equals(spanned)) return;
		double need = top + h + lengthPt(foot + "pt");
		String property = row.hasAttribute("block-progression-dimension.minimum")
				? "block-progression-dimension.minimum" : "height";
		if (need > lengthPt(row.getAttribute(property))) row.setAttribute(property, pt(need));
	}

	/** On the zero-height wrapper of a picture with no wrap, anchored in a table cell and positioned from its paragraph:
	 *  the picture's foot below the paragraph's top, in pt ({@link #alignCellsOnAnchoredExtent}).  @since 17.3.8 */
	static final String HINT_CELL_EXTENT = "docx4j-anchor-cell-extent";

	/**
	 * A cell aligned to its middle or its foot ({@code w:vAlign center} or {@code bottom}) whose paragraphs hold
	 * nothing but floating pictures with no wrap: Word aligns the cell's content counting each picture's extent, to its
	 * foot below its paragraph's top, as the content's height; docx4j aligned the empty lines alone, so the pictures
	 * stood too low, out of the foot of their rows.
	 *
	 * <p>Measured on issue 705's item 1 (Word round dx17-i705-w1, Word 16.0.20326): rows of at least 42.55pt, each
	 * first cell an empty paragraph with a 36.5pt picture 1.9pt below its top (wrapNone, in front of the text,
	 * layoutInCell): the picture's top below the row's top rule is 2.4pt in a cell aligned top, 4.5 centred and 6.5
	 * bottom, the room left by a content of 1.9 + 36.5 = 38.4pt, halved and whole; docx4j until 17.3.8: 2.15, 15.65
	 * and 29.15, the room left by the empty line.</p>
	 *
	 * <p>The row's height is FOP's to settle, so the alignment has to stay the cell's display-align; what is added
	 * is the height the content lacks, as an empty block after it: the pictures' lowest foot less the paragraphs'
	 * lines.  Only where that is known: every paragraph of the cell blank but for such pictures, so each is one line of
	 * its pitch.  And no more than the row's stated least height leaves: Word does not grow a row for a picture with
	 * no wrap (probe anchor-in-cell-row-height), which a taller content would have FOP do.  Not in a row of exact
	 * height, nor a cell spanning rows; a cell holding text beside its pictures, and wrapped pictures (which grow
	 * their row, {@link #growRowToContain}) are not measured, and are left as they were; a picture behind the text
	 * is taken as one in front of it (not measured).</p>
	 *
	 * <p>Late among the passes: the paragraphs' spacing is final, and no other pass meets the block added.
	 * @since 17.3.8</p>
	 */
	static void alignCellsOnAnchoredExtent(Document doc) {
		java.util.Map<Element, Double> feet = new java.util.LinkedHashMap<Element, Double>();
		for (Element wrapper : elements(doc, "block-container")) {
			String hint = wrapper.getAttribute(HINT_CELL_EXTENT);
			if (hint.isEmpty()) continue;
			wrapper.removeAttribute(HINT_CELL_EXTENT);
			Element cell = ancestorCell(wrapper);
			if (cell == null) continue;
			String align = cell.getAttribute("display-align");
			if (!"center".equals(align) && !"after".equals(align)) continue;
			// the wrapper's paragraph, a child of the cell
			Node own = wrapper;
			while (own != null && own.getParentNode() != cell) own = own.getParentNode();
			if (!(own instanceof Element)) continue;
			double top = 0;
			boolean known = true;
			for (Node n = cell.getFirstChild(); n != null && n != own; n = n.getNextSibling()) {
				if (!(n instanceof Element) || takesNoSpace((Element) n)) continue;
				if (!blankParagraph((Element) n)) { known = false; break; }
				top += blockHeightPt((Element) n);
			}
			if (!known) { feet.put(cell, Double.NaN); continue; }
			double foot = top + spaceBeforePt((Element) own) + lengthPt(hint);
			Double sofar = feet.get(cell);
			if (sofar == null || (!Double.isNaN(sofar) && foot > sofar)) feet.put(cell, foot);
		}
		for (java.util.Map.Entry<Element, Double> e : feet.entrySet()) {
			Element cell = e.getKey();
			if (Double.isNaN(e.getValue()) || !(cell.getParentNode() instanceof Element)) continue;
			Element row = (Element) cell.getParentNode();
			if (!isFo(row, "table-row") || exactRow(row)) continue;
			String spanned = cell.getAttribute("number-rows-spanned");
			if (spanned.length() > 0 && !"1".equals(spanned)) continue;
			double least = lengthPt(row.getAttribute(row.hasAttribute("block-progression-dimension.minimum")
					? "block-progression-dimension.minimum" : "height"));
			double lines = 0;
			boolean known = true;
			for (Node n = cell.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (!(n instanceof Element) || takesNoSpace((Element) n)) continue;
				if (!blankParagraph((Element) n)) { known = false; break; }
				lines += blockHeightPt((Element) n);
			}
			if (!known) continue;
			double lacking = Math.min(e.getValue(), least) - lines;
			if (lacking > 0.01) cell.appendChild(emptyBox(doc, -1, lacking));
		}
	}

	/** Whether a cell's child is a paragraph of one line with nothing on it: no text but white space, nothing inline,
	 *  no block in it but the zero-height wrappers of what is anchored there.  @since 17.3.8 */
	private static boolean blankParagraph(Element block) {
		if (!isFo(block, "block") || linePitchPt(block) <= 0) return false;
		return blankButAnchors(block);
	}

	private static boolean blankButAnchors(Element el) {
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) {
				Element child = (Element) n;
				if (takesNoSpace(child)) continue;
				if (!isFo(child, "inline") && !isFo(child, "wrapper")) return false;
				if (!blankButAnchors(child)) return false;
			} else if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				String text = n.getNodeValue();
				for (int i = 0; i < text.length(); i++) {
					char c = text.charAt(i);
					if (!Character.isWhitespace(c) && c != 0xA0) return false;
				}
			}
		}
		return true;
	}

	/** Where the paragraph holding an anchor starts below its cell's text top, at least: a
	 *  line for each paragraph before it (the lower bound {@link #tableHeightAtLeastPt}
	 *  takes); NaN where something else comes before it.  @since 17.3.3 */
	private static double paragraphTopInCell(Element cell, Element anchor) {
		Node own = anchor;
		while (own != null && own.getParentNode() != cell) own = own.getParentNode();
		if (own == null) return Double.NaN;
		double y = 0;
		for (Node n = cell.getFirstChild(); n != null && n != own; n = n.getNextSibling()) {
			if (!(n instanceof Element) || takesNoSpace((Element) n)) continue;
			if (!isFo((Element) n, "block")) return Double.NaN;
			y += Math.max(linePitchPt((Element) n), 0);
		}
		return y;
	}

	/** Puts the wrapper of an object positioned from its cell's top at the head of the
	 *  cell, after any such wrapper already there, so they keep their document order.
	 *  @since 17.3.3 */
	private static void insertAtCellTop(Element cell, Element wrapper) {
		// among the cell's drawings, before the first Word paints over it (paintKey), after the rest as before
		Long key = takesNoSpace(wrapper) ? paintKey(wrapper) : null;
		Node at = cell.getFirstChild();
		while (at != null && (!(at instanceof Element) || takesNoSpace((Element) at))) {
			if (key != null && at instanceof Element) {
				Long k = paintKey((Element) at);
				if (k != null && k > key) break;
			}
			at = at.getNextSibling();
		}
		cell.insertBefore(wrapper, at);
	}

	private static void insertAnchorWrapper(Element para, Element wrapper) {
		Node at = para.getFirstChild();
		if (!takesNoSpace(wrapper)) {
			while (at instanceof Element && takesNoSpace((Element) at)) at = at.getNextSibling();
		} else if (isAnchoredBand(wrapper)) {
			/* after the paragraph's anchored bands already placed, whatever lies between them: the fork places a
			 * paragraph's in FO order, and Word in document order (fop/CR-050; cr050-probes c08, a second drawing at +150
			 * placed below the first's band) */
			for (Node n = para.getFirstChild(); n instanceof Element && takesNoSpace((Element) n); n = n.getNextSibling()) {
				if (isAnchoredBand((Element) n)) at = n.getNextSibling();
			}
		} else {
			/* Among the drawings already at the paragraph's start, before the first Word paints over it (paintKey): the
			 * renderer paints them in the FO's order, and each was put first, pictures before text boxes, so a paragraph's
			 * drawings were painted in reverse.  Bench 42148810f2: a header's grey band (a group, relativeHeight
			 * 251655168) and its two text boxes (251656192, 251657216), all behind the text, page-positioned in one
			 * paragraph: Word draws the boxes' text on the band, docx4j drew the band over it.  Still before the anchored
			 * bands; a drawing that says nothing of its order (a VML shape) still goes first.  @since 17.3.9 */
			Long key = paintKey(wrapper);
			if (key != null) {
				while (at instanceof Element && takesNoSpace((Element) at) && !isAnchoredBand((Element) at)) {
					Long k = paintKey((Element) at);
					if (k != null && k > key) break;
					at = at.getNextSibling();
				}
			}
		}
		para.insertBefore(wrapper, at); // insertBefore(w, null) appends
	}

	/**
	 * Where Word paints a drawing among the others of its paragraph: those behind the text (behindDoc) under those in
	 * front of it, and in each, the higher relativeHeight over the lower; null where its holder's drawing doesn't say
	 * (a VML shape, whose z-index isn't read).  The drawing is the first element in the holder with anchor hints, read
	 * before they are removed and kept on the holder ({@link #HINT_PAINT}).  @since 17.3.9
	 */
	private static Long paintKey(Element holder) {
		String kept = holder.getAttribute(HINT_PAINT);
		if (kept.length() > 0) return "-".equals(kept) ? null : Long.valueOf(kept);
		Element drawing = holder.hasAttribute(HINT_ANCHOR) ? holder : null;
		NodeList all = drawing == null ? holder.getElementsByTagName("*") : null;
		for (int i = 0; drawing == null && i < all.getLength(); i++) {
			if (((Element) all.item(i)).hasAttribute(HINT_ANCHOR)) drawing = (Element) all.item(i);
		}
		long key;
		try {
			if (drawing == null) throw new NumberFormatException();
			key = Long.parseLong(drawing.getAttribute(HINT_ANCHOR_Z).trim());
		} catch (NumberFormatException e) {
			holder.setAttribute(HINT_PAINT, "-"); // none, and not read later from a drawing it holds not yet placed
			return null;
		}
		if ("1".equals(drawing.getAttribute("docx4j-anchor-behind"))) key -= 1L << 32; // relativeHeight is unsigned 32-bit
		holder.setAttribute(HINT_PAINT, Long.toString(key));
		return key;
	}

	/**
	 * {@code docx4j.convert.out.fo.floats.wideBoxAsObstacle}, on by default where the renderer keeps a marked box on
	 * its page ({@link #keepOnPage()}); {@code false} turns it off.  A wrapped box at a paragraph offset whose band
	 * clears the column (top and bottom, or square with no room for a line on either side, {@link #clearsColumn}) is
	 * written as an anchored obstacle at its offset, with nothing reserved in the flow, however low under its anchor:
	 * the renderer sets the lines its band meets below it and, the box marked {@code docx4j:keep-on-page}, moves it up
	 * where it would pass the page's foot, as Word does (fop/CR-096 phase 1, fop/CR-100).  Without it a wide square
	 * box reserves its offset and height in the flow, and a box whose offset with its height passes the body's height
	 * is drawn where that lands, unwrapped.  A box with room for text beside it: {@link #NARROW_BOX_AS_OBSTACLE}.
	 * @since 17.3.9
	 */
	static final String WIDE_BOX_AS_OBSTACLE = "docx4j.convert.out.fo.floats.wideBoxAsObstacle";

	/** Whether {@link #WIDE_BOX_AS_OBSTACLE} applies: not turned off, on a renderer which keeps a marked box on its
	 *  page ({@link #keepOnPage()}) and has the obstacles and the anchored band that takes
	 *  ({@link #obstaclesInTheLine()}, {@link #anchoredBand()}).  @since 17.3.9 */
	static boolean wideBoxAsObstacle() {
		return keepOnPage() && obstaclesInTheLine() && anchoredBand()
				&& org.docx4j.Docx4jProperties.getProperty(WIDE_BOX_AS_OBSTACLE, true);
	}

	/**
	 * {@code docx4j.convert.out.fo.floats.narrowBoxAsObstacle}, on by default: extends {@link #WIDE_BOX_AS_OBSTACLE}
	 * to a box with room for text beside it.  With it a square band that leaves room beside it is marked
	 * {@code docx4j:keep-on-page} too (a picture or shape, which is the obstacle already); a narrow square text box is
	 * written as that obstacle, where it carries no wrap; and so is a wide one with room beside it which reserves its
	 * height.  Word keeps these on their page as it keeps one that clears the column (fz71, fz84, fz143, fz144,
	 * fz161).  It was off while docx4j-fo-renderer r157 didn't lay them out as Word does: the corpus gate of
	 * 2026-12-15 (x826 against x824) fell on them (a narrow moved band whose anchor's own line lies in it kept its
	 * anchor, where Word takes both to the next page, probe float-foot-crossing cases 4 and 6; a band left where its
	 * holder first lay, 561, 7923, 559dcf675c, 2823; an empty holder's line set between side-by-side bands took the
	 * paragraph's other boxes with it, 11783).  On the released 2.12-docx4j.5 the gate of 2026-12-17 (x908/x909
	 * against x906/x907) moved seven documents, all up, and none down.  {@code false} writes such a box as before
	 * 17.3.9, and so a wide box that clears the column where its paragraph holds other positioned boxes (6614, bench
	 * 49fe5bd42a: {@link #anchorTextBox}).  Where the renderer has no {@code obstacle-keep-on-page}, nothing changes.
	 * @since 17.3.9
	 */
	static final String NARROW_BOX_AS_OBSTACLE = "docx4j.convert.out.fo.floats.narrowBoxAsObstacle";

	/** Whether {@link #NARROW_BOX_AS_OBSTACLE} is on, where {@link #wideBoxAsObstacle()} is.  @since 17.3.9 */
	static boolean narrowBoxAsObstacle() {
		return wideBoxAsObstacle() && org.docx4j.Docx4jProperties.getProperty(NARROW_BOX_AS_OBSTACLE, true);
	}

	/** The room beside a square band, in points, under which no line is set there: the renderer's line segments
	 *  take none narrower (fop/CR-024 phase B; Word's own minimum, {@link #anchorImage}).  @since 17.3.9 */
	static final double SEGMENT_MIN_PT = 18;

	/** Whether a square band leaves no room for a line on either side of it: it clears the column, as a top and
	 *  bottom one does.  @since 17.3.9 */
	static boolean clearsColumn(double x, double w, double distL, double distR, double col) {
		return col > 0 && x - distL < SEGMENT_MIN_PT && col - x - w - distR < SEGMENT_MIN_PT;
	}

	/** Whether the paragraph holds another positioned box or picture than this one: one not yet placed (it still
	 *  carries its anchor hint) or one placed already (a container holding a positioned one).  @since 17.3.9 */
	private static boolean otherPositionedBoxes(Element para, Element box) {
		for (String name : new String[] { "block-container", "external-graphic", "instream-foreign-object" }) {
			NodeList nl = para.getElementsByTagNameNS(FO_NS, name);
			for (int i = 0; i < nl.getLength(); i++) {
				Element e = (Element) nl.item(i);
				if (e == box || isDescendantOf(e, box)) continue;
				String k = e.getAttribute(HINT_ANCHOR);
				if (k.length() > 0 && !"inline".equals(k)) return true;
				if ("block-container".equals(name) && e.getAttribute("absolute-position").length() > 0) return true;
			}
		}
		return false;
	}

	private static boolean isDescendantOf(Node n, Node ancestor) {
		for (Node p = n.getParentNode(); p != null; p = p.getParentNode()) if (p == ancestor) return true;
		return false;
	}

	/** Tests only: what {@link #keepOnPage} answers, null to ask the renderer.  @since 17.3.9 */
	static Boolean keepOnPageForTest;

	/** Whether the renderer moves a marked box up onto its page as Word does
	 *  ({@link FopCapabilities.Capability#OBSTACLE_KEEP_ON_PAGE}, fop/CR-100).  @since 17.3.9 */
	static boolean keepOnPage() {
		if (keepOnPageForTest != null) return keepOnPageForTest;
		return FopCapabilities.has(FopCapabilities.Capability.OBSTACLE_KEEP_ON_PAGE);
	}

	/**
	 * {@code docx4j:keep-on-page} on a box already marked as an anchored band ({@link #markAnchoredBand}) and placed
	 * from its paragraph: the foot Word moves it up to end on, where it would pass it.  Never on a page-placed box, a
	 * table, a frame or an unwrapped box, which Word doesn't move (fz174; fz10, fz12, fz86, fz87).
	 *
	 * <p>{@code body} from mode 15: every such box whose foot would pass the body's foot ends on it, each on its own,
	 * whether it crosses the foot, crosses the paper or lies wholly past it, the anchor staying on its page unless its
	 * own line falls in the moved band (rounds floats0, floats1 and phase1 on an A4 page whose body ends at 769.9: a
	 * box 100 tall, 30 past the foot, drawn at 669.9 to 769.9, fz04; three of fz144's four, 60 tall, all at 709.9 to 769.9).
	 * {@code paper} below mode 15: only a box past the paper's edge is moved, to end on it (741.9 to 841.9 for one 10
	 * or 40 past, fz165, fz166, fz171, fz172); one past the body's foot but short of the paper stays, drawn across the
	 * foot, the lines stopping above its top (fz162 to fz164, fz168 to fz170, fz11); one wholly between the two is
	 * ignored (fz167, fz173).  Modes 12 and 14 are the ones measured, and they are alike; a lower mode is written as
	 * they are.  Word for Windows and Word for Mac agree on all of them.</p>
	 *
	 * <p>Only where the renderer has the rule ({@link #keepOnPage()}): without it nothing is written.</p>
	 *
	 * @since 17.3.9
	 */
	private static void markKeepOnPage(Element box, int compatibilityMode) {
		String ns = extensionNamespace();
		if (ns == null || box == null || !keepOnPage() || !box.hasAttributeNS(ns, "anchored-band")) return;
		box.setAttributeNS(ns, "docx4j:keep-on-page", compatibilityMode >= 15 ? "body" : "paper");
	}

	/** Tests only: what {@link #anchoredBand} answers, null to ask the renderer.  @since 17.3.7 */
	static Boolean anchoredBandForTest;

	/** Whether the renderer places marked anchored bands as Word does (fop/CR-050), and the marker can be written: where
	 *  docx4j writes no docx4j: attributes (Word layout off) the drawings are placed as before.  @since 17.3.7 */
	static boolean anchoredBand() {
		if (anchoredBandForTest != null) return anchoredBandForTest;
		return FopCapabilities.has(FopCapabilities.Capability.ANCHORED_DRAWING_BAND) && extensionNamespace() != null;
	}

	/** Whether the drawing's anchor says it may not overlap another (allowOverlap="0").  @since 17.3.7 */
	private static boolean noOverlap(Element hinted) {
		return "0".equals(hinted.getAttribute(HINT_ANCHOR_OVERLAP));
	}

	/**
	 * Marks a positioned, wrapped drawing as one Word places (fop/CR-050): {@code docx4j:anchored-band="word"}; where
	 * it is anchored in its paragraph {@code docx4j:top-clamp}, its stated effect extent's top; and where its anchor
	 * says allowOverlap="0", {@code docx4j:allow-overlap="0"}.  @since 17.3.7
	 */
	private static void markAnchoredBand(Document doc, Element box, double effectTop, boolean clamp, boolean noOverlap) {
		String ns = extensionNamespace();
		if (ns == null || box == null) return;
		if (!doc.getDocumentElement().hasAttribute("xmlns:docx4j")) doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
		box.setAttributeNS(ns, "docx4j:anchored-band", "word");
		if (clamp) box.setAttributeNS(ns, "docx4j:top-clamp", pt(Math.max(0, effectTop)));
		if (noOverlap) box.setAttributeNS(ns, "docx4j:allow-overlap", "0");
	}

	/** Whether this wrapper's box (or the box itself) is a marked anchored band */
	private static boolean isAnchoredBand(Element el) {
		String ns = extensionNamespace();
		if (ns == null) return false;
		if (el.hasAttributeNS(ns, "anchored-band")) return true;
		Element first = firstElementChild(el);
		return first != null && first.hasAttributeNS(ns, "anchored-band");
	}

	/**
	 * The width a wrapped anchored object's width is judged against: the containing
	 * cell's content width where the object is in a table cell - Word measures a "column"
	 * position from the cell there, and the cell is what the object could have text
	 * beside it in - and the section's text column otherwise.
	 *
	 * @param para the paragraph's block
	 * @param col  the section's text column width, from the anchor hints
	 * @return the measure in points, or 0 where it is not known
	 * @since 17.1.0
	 */
	private static double anchorMeasure(Element para, double col) {
		Element cell = ancestorCell(para);
		if (cell == null) return col;
		double w = cellContentWidthPt(cell);
		return w > 0 ? w : col;
	}

	/** The nearest ancestor fo:table-cell, or null (stopping at the flow). */
	private static Element ancestorCell(Element el) {
		for (Node n = el.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			Element e = (Element) n;
			if (isFo(e, "table-cell")) return e;
			if (isFo(e, "flow") || isFo(e, "static-content")) return null;
		}
		return null;
	}

	/**
	 * A cell's content width: the fo:table-column widths its grid slots cover, less its
	 * own padding.  The cell's column index is the number of grid columns the cells
	 * before it in the row occupy (fo:table-cell carries no column index of its own here).
	 */
	private static double cellContentWidthPt(Element cell) {
		Element table = ancestorTable(cell);
		Node row = cell.getParentNode();
		if (table == null || !(row instanceof Element)) return 0;
		List<Double> columns = new ArrayList<>();
		for (Node n = table.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && isFo((Element) n, "table-column")) {
				columns.add(lengthPt(((Element) n).getAttribute("column-width")));
			}
		}
		if (columns.isEmpty()) return 0;
		int index = 0;
		for (Node n = row.getFirstChild(); n != null && n != cell; n = n.getNextSibling()) {
			if (n instanceof Element && isFo((Element) n, "table-cell")) {
				index += spanned((Element) n);
			}
		}
		double w = 0;
		for (int i = index; i < index + spanned(cell) && i < columns.size(); i++) w += columns.get(i);
		return w - lengthPt(cell.getAttribute("padding-left")) - lengthPt(cell.getAttribute("padding-right"));
	}

	/**
	 * A rotated cell ({@code w:textDirection}) is as tall as the rows it stands in, and Word sets its text along that
	 * height: d9b54326f3's "Programme Learning Outcomes (Key Skills)", merged down 17 rows of one line each, is one
	 * rotated line, as is 2319b00645's label in a row of at-least 13.45pt that its neighbour's paragraphs make 105pt
	 * tall.  TableWriter measured the rotated line by the cell's own row's stated height (11pt in the first case, 13.45pt
	 * in the second), so the text broke a few letters a line and the stack ran out of the cell (register cause
	 * cell-btlr-vmerge-measure; worse since the renderer's emergency break of 2.12-docx4j.4, which sets each word of such
	 * a measure a glyph a line).
	 *
	 * <p>Here each rotated container's measure ({@code inline-progression-dimension}) is raised to the height its rows
	 * will take, estimated from what else they hold: for each row, an exact height where it has one, else the larger
	 * of its stated height and its tallest other single-row cell (its paragraphs laid out at the cell's width,
	 * {@link #textHeightPt}, or a line for each where they are not plain text), with that cell's top and bottom
	 * padding.  Only raised: the measure TableWriter gave (the stated height, or the text's longest word) stays where
	 * the rows hold nothing taller, as does the longest word where the rows are shorter than it.  Sizing the
	 * container to the text's own length regardless of its rows was tried and rejected (b2-batch18: two documents
	 * five and three pages longer), since Word wraps rotated text to its rows rather than growing them.</p>
	 *
	 * <p>And never more than the text's widest paragraph on one line ({@link #HINT_ROTATED_LENGTH}, TableWriter's
	 * measurement): a line longer than the text gains nothing, and the rotated container is one box the renderer
	 * cannot break across a page.  Capped at the page body instead, 8362's "Knowledge processes", merged down rows that
	 * run for pages, became a page-tall box: each such group went to a new page, 11 pages to 16 (Word 10; gate x637).
	 * Where TableWriter could not measure the text, the measure is not raised.</p>
	 * @since 17.3.9
	 */
	static void rotatedCellMeasures(Document doc) {
		for (Element table : elements(doc, "table")) {
			for (Node g = table.getFirstChild(); g != null; g = g.getNextSibling()) {
				if (!(g instanceof Element)) continue;
				Element group = (Element) g;
				if (!isFo(group, "table-body") && !isFo(group, "table-header") && !isFo(group, "table-footer")) continue;
				rotatedCellMeasures(table, group);
			}
		}
		for (Element c : elements(doc, "block-container")) c.removeAttribute(HINT_ROTATED_LENGTH);
	}

	/** "docx4j-rotated-length" on a rotated cell's container (TableWriter): the text's widest paragraph on one line,
	 *  in points, which {@link #rotatedCellMeasures} does not raise the measure past.  @since 17.3.9 */
	public static final String HINT_ROTATED_LENGTH = "docx4j-rotated-length";

	private static void rotatedCellMeasures(Element table, Element group) {
		List<Element> rows = new ArrayList<>();
		for (Node n = group.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && isFo((Element) n, "table-row")) rows.add((Element) n);
		}
		if (rows.isEmpty()) return;
		List<Element> rotated = new ArrayList<>();
		for (Element row : rows) {
			for (Node c = row.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (c instanceof Element && isFo((Element) c, "table-cell") && rotatedContainer((Element) c) != null) {
					rotated.add((Element) c);
				}
			}
		}
		if (rotated.isEmpty()) return;

		List<Double> columns = new ArrayList<>();
		for (Node n = table.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element) || !isFo((Element) n, "table-column")) continue;
			int repeat = intAttribute((Element) n, "number-columns-repeated", 1);
			for (int i = 0; i < repeat; i++) columns.add(lengthPt(((Element) n).getAttribute("column-width")));
		}
		// each cell's first grid column, the columns that cells merged down from rows above still take included
		Map<Element, Integer> startColumn = new HashMap<>();
		int[] busyUntil = new int[Math.max(columns.size(), 1) + 64];
		for (int r = 0; r < rows.size(); r++) {
			int col = 0;
			for (Node c = rows.get(r).getFirstChild(); c != null; c = c.getNextSibling()) {
				if (!(c instanceof Element) || !isFo((Element) c, "table-cell")) continue;
				while (col < busyUntil.length && busyUntil[col] > r) col++;
				startColumn.put((Element) c, col);
				int span = spanned((Element) c), down = intAttribute((Element) c, "number-rows-spanned", 1);
				for (int k = col; k < col + span && k < busyUntil.length; k++) busyUntil[k] = r + down;
				col += span;
			}
		}

		double[] rowHeight = new double[rows.size()];
		for (int r = 0; r < rows.size(); r++) {
			Element row = rows.get(r);
			String exact = row.getAttribute(HINT_ROW_EXACT);
			if (exact.length() > 0) {
				rowHeight[r] = lengthPt(exact);
				continue;
			}
			double h = lengthPt(row.getAttribute("height"));
			for (Node c = row.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (!(c instanceof Element) || !isFo((Element) c, "table-cell")) continue;
				Element cell = (Element) c;
				if (intAttribute(cell, "number-rows-spanned", 1) > 1 || rotatedContainer(cell) != null) continue;
				double width = 0;
				Integer start = startColumn.get(cell);
				for (int k = start; k < start + spanned(cell) && k < columns.size(); k++) width += columns.get(k);
				width -= lengthPt(cell.getAttribute("padding-left")) + lengthPt(cell.getAttribute("padding-right"));
				double text = width > 0 ? textHeightPt(cell, width) : Double.NaN;
				if (Double.isNaN(text)) {
					text = 0;
					for (Element b : childBlocks(cell)) text += Math.max(linePitchPt(b), 0);
				}
				h = Math.max(h, text + lengthPt(cell.getAttribute("padding-top")) + lengthPt(cell.getAttribute("padding-bottom")));
			}
			rowHeight[r] = h;
		}

		for (Element cell : rotated) {
			Element container = rotatedContainer(cell);
			int r = rows.indexOf((Element) cell.getParentNode());
			int down = intAttribute(cell, "number-rows-spanned", 1);
			double height = 0;
			for (int k = r; k < r + down && k < rows.size(); k++) height += rowHeight[k];
			height -= lengthPt(cell.getAttribute("padding-top")) + lengthPt(cell.getAttribute("padding-bottom"));
			double text = lengthPt(container.getAttribute(HINT_ROTATED_LENGTH));
			if (text <= 0) continue;
			height = Math.min(height, text + 2); // 2pt over the measured line, so its last word is not wrapped
			double body = bodyHeightPt(cell);
			if (body > 0) height = Math.min(height, body);
			double given = lengthPt(container.getAttribute("inline-progression-dimension"));
			if (height > given + 0.01) {
				container.setAttribute("inline-progression-dimension", pt(height));
				if (given > 0) {
					/* The longer line is drawn, but the cell keeps the height it had: a box of the old measure with
					 * the rotated container overflowing it down the rows.  The rotated container is one box the
					 * renderer will not break across a page, where Word splits the row with the label in its first part
					 * (2319b00645's redline twin p5, gate x638: the whole row group to the next page, 150pt left empty,
					 * 21 pages to 22). */
					Element keep = container.getOwnerDocument().createElementNS(FO_NS, "fo:block-container");
					keep.setAttribute("block-progression-dimension", pt(given));
					keep.setAttribute("overflow", "visible");
					cell.replaceChild(keep, container);
					keep.appendChild(container);
				}
			}
		}
	}

	/** The cell's rotated container: its fo:block-container child turned by a reference-orientation, which TableWriter
	 *  gave a measure; or null.  @since 17.3.9 */
	private static Element rotatedContainer(Element cell) {
		for (Node n = cell.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element) || !isFo((Element) n, "block-container")) continue;
			String o = ((Element) n).getAttribute("reference-orientation").trim();
			if (o.length() > 0 && !"0".equals(o) && ((Element) n).hasAttribute("inline-progression-dimension")) {
				return (Element) n;
			}
		}
		return null;
	}

	private static int intAttribute(Element el, String name, int fallback) {
		String v = el.getAttribute(name).trim();
		if (v.isEmpty()) return fallback;
		try {
			return Math.max(1, Integer.parseInt(v));
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private static int spanned(Element cell) {
		String v = cell.getAttribute("number-columns-spanned");
		if (v == null || v.length() == 0) return 1;
		try {
			return Math.max(1, Integer.parseInt(v.trim()));
		} catch (NumberFormatException e) {
			return 1;
		}
	}

	/**
	 * A floating table (w:tblPr/w:tblpPr) whose vertical position Word measures from the
	 * page or from the margin box is placed there, out of the flow: the fo:table goes into
	 * an absolutely positioned fo:block-container, as an anchored picture does
	 * ({@link #anchorImage}), so the flow closes up over it.
	 * The container is as wide as the table, so the table keeps its columns, cell margins
	 * and borders; its start-indent is reset, since the container carries the position.
	 *
	 * <p>Where the docx states a w:tblpYSpec (top, centre or bottom of the page or of the
	 * margin box) rather than a w:tblpY, the table's height is not known before layout, so
	 * the container is the whole box with display-align on it and FOP places the table
	 * inside it. Measured: a cover-page table with tblpYSpec="bottom" on an A4 page with a
	 * 70.9pt bottom margin has its last line at y=765.4, ie its bottom edge on the bottom
	 * margin.</p>
	 *
	 * <p>Only a table that <b>opens its section's flow</b> is moved - the cover page and
	 * the letterhead, which is what the rule is for. Word flows the text after a floating
	 * table around it, and where the table is as wide as the column that means below it;
	 * XSL-FO cannot express that, and the table's height is not known before layout, so a
	 * floating table with text after it stays in the flow, where the text at least follows
	 * it. Measured on two corpus documents whose page-anchored table sits mid-flow: Word
	 * puts the table at its w:tblpY (y=94.6, first line 111.1) and the next table below it
	 * (y=257.6); positioning ours and closing the flow over it drew the two on top of each
	 * other and cost both documents ~0.09 of line parity.</p>
	 *
	 * <p>A table inside a table cell, a header or a footer is likewise left where it is
	 * (an absolutely positioned container there would leave the cell's own geometry
	 * wrong, and Word's frame rules differ inside a cell).</p>
	 *
	 * @since 17.1.0
	 */
	static void anchorFloatingTables(Document doc) {
		for (Element tbl : elements(doc, "table")) {
			boolean positioned = tbl.hasAttribute(HINT_TBLP_LEFT)
					&& (tbl.hasAttribute(HINT_TBLP_TOP) || tbl.hasAttribute(HINT_TBLP_FRAME));
			try {
				if (positioned) {
					if (!openerInTheFlow(doc, tbl) && !tallToTheNextPage(doc, tbl)) anchorFloatingTable(doc, tbl);
				} else {
					boolean floated = tbl.hasAttribute(HINT_TBLP_FLOAT) && floatFloatingTable(doc, tbl);
					if (floated) emptiesBesideFloat(tbl);
					if (!floated) {
						double moved = tbl.hasAttribute(HINT_TBLP_INFLOW_Y) ? inFlowOffset(doc, tbl) : 0;
						if (moved >= 0 && tbl.hasAttribute(HINT_TBLP_FLOAT)) emptiesBeside(doc, tbl, moved);
					}
				}
			} catch (RuntimeException e) {
				log.warn("Floating table left in the flow: " + e.getMessage(), e);
			}
			for (String hint : TBLP_HINTS) tbl.removeAttribute(hint);
		}
	}

	/**
	 * Two floating tables side by side in a table cell: A, text-anchored with no offsets, then B, text-anchored, at
	 * the right (tblpXSpec right), with room for both.  Word sets them side by side at the anchor's top, whatever B's
	 * tblpYSpec, and grows the row to the taller (round celltable2, Word for Mac, fz331 to fz339: A 73.20 to 270.00 and
	 * B 325.92 to 522.48 both from the cell's top, the row's foot A's or, with a taller B, B's; tblpYSpec center, top,
	 * bottom and none alike, B first alike); the empty paragraphs after them in the gap between (they add nothing to
	 * the row).  docx4j stacked B below A.  Bench 689964b1d8's header, a logo and "Newsletter" with its date: the page
	 * 43.7pt low.  They are laid out as one row of a borderless table of three columns, A's, the gap and B's, which
	 * gives the row the taller one's height (fop/CR-103 decision 4's trial, on released capabilities).  Text after
	 * them, which Word also sets in the gap (fz336), stays below them.  @since 17.3.9
	 */
	static void inCellTablePairs(Document doc) {
		for (Element b : elements(doc, "table")) {
			String bSpec = b.getAttribute(HINT_TBLP_CELL);
			if (bSpec.isEmpty()) continue;
			Element cell = ancestorCell(b);
			if (cell == null) continue;
			Element bUnit = cellUnit(b, cell);
			if (bUnit == null) continue;
			Element aUnit = null;
			for (Node n = bUnit.getPreviousSibling(); n != null; n = n.getPreviousSibling()) {
				if (n instanceof Element) { aUnit = (Element) n; break; }
				if (n.getTextContent().trim().length() > 0) break;
			}
			Element a = aUnit == null ? null : unitTable(aUnit);
			if (a == null || a.getAttribute(HINT_TBLP_CELL).isEmpty()) continue;
			String[] fa = a.getAttribute(HINT_TBLP_CELL).split(":", -1), fb = bSpec.split(":", -1);
			if (fa.length < 5 || fb.length < 5) continue;
			// the measured form only: both text-anchored with no offsets, A at the start, B at the right
			if (!textAnchoredNoOffset(fa) || !textAnchoredNoOffset(fb) || !(fa[4].isEmpty() || "left".equals(fa[4]))
					|| !"right".equals(fb[4])) continue;
			double measure = cellContentWidthPt(cell);
			double aStart = lengthPt(a.getAttribute("start-indent")), aW = tableWidthPt(a), bW = tableWidthPt(b);
			if (measure <= 0 || aW <= 0 || bW <= 0) continue;
			/* B at the cell's right: TableWriter wrote its tblpXSpec right from the page's column, not knowing it was
			 * in a cell (689964b1d8's B 29pt past its cell; fz331's 0.9pt right of Word's) */
			double c1 = aStart + aW, c3 = bW, c2 = measure - c1 - c3;
			if (c2 < 0) continue;
			Element layout = doc.createElementNS(FO_NS, "fo:table");
			layout.setAttribute("table-layout", "fixed");
			layout.setAttribute("width", pt(measure));
			layout.setAttribute("start-indent", "0pt");
			layout.setAttribute("end-indent", "0pt");
			for (double c : new double[] { c1, c2, c3 }) {
				Element column = doc.createElementNS(FO_NS, "fo:table-column");
				column.setAttribute("column-width", pt(c));
				layout.appendChild(column);
			}
			Element body = doc.createElementNS(FO_NS, "fo:table-body");
			body.setAttribute("start-indent", "0pt");
			body.setAttribute("end-indent", "0pt");
			Element row = doc.createElementNS(FO_NS, "fo:table-row");
			Element[] cells = new Element[3];
			for (int i = 0; i < 3; i++) {
				cells[i] = doc.createElementNS(FO_NS, "fo:table-cell");
				row.appendChild(cells[i]);
			}
			body.appendChild(row);
			layout.appendChild(body);
			cell.insertBefore(layout, aUnit);
			// the empty paragraphs after B, which Word sets in the gap (with 18pt or more there, as beside one table)
			List<Element> empties = new ArrayList<Element>();
			if (c2 >= 18) {
				for (Node n = bUnit.getNextSibling(); n != null; n = n.getNextSibling()) {
					if (!(n instanceof Element)) {
						if (n.getTextContent().trim().length() > 0) break;
						continue;
					}
					Element e = (Element) n;
					if (!isFo(e, "block") || !blankBlock(e) || paints(e) || breaks(e)) break;
					empties.add(e);
				}
			}
			cell.removeChild(aUnit);
			cells[0].appendChild(aUnit);
			for (Element e : empties) {
				cell.removeChild(e);
				e.setAttribute("start-indent", "0pt");
				e.setAttribute("end-indent", "0pt");
				cells[1].appendChild(e);
			}
			if (empties.isEmpty()) cells[1].appendChild(doc.createElementNS(FO_NS, "fo:block"));
			cell.removeChild(bUnit);
			b.setAttribute("start-indent", "0pt");
			cells[2].appendChild(bUnit);
			a.removeAttribute(HINT_TBLP_CELL);
			b.removeAttribute(HINT_TBLP_CELL);
		}
	}

	/** The table, or the blocks round it alone, as the cell's child; null where it isn't one.  @since 17.3.9 */
	private static Element cellUnit(Element tbl, Element cell) {
		Element unit = tbl;
		while (unit.getParentNode() instanceof Element && isFo((Element) unit.getParentNode(), "block")
				&& onlyChild((Element) unit.getParentNode(), unit)) {
			unit = (Element) unit.getParentNode();
		}
		return unit.getParentNode() == cell ? unit : null;
	}

	/** The table a cell's unit (cellUnit) is: itself, or the one table its blocks hold alone; null otherwise. */
	private static Element unitTable(Element unit) {
		Element e = unit;
		while (e != null && isFo(e, "block")) {
			Element only = null;
			for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (n instanceof Element) {
					if (only != null) return null;
					only = (Element) n;
				} else if (n.getTextContent().trim().length() > 0) {
					return null;
				}
			}
			e = only;
		}
		return e != null && isFo(e, "table") ? e : null;
	}

	/** Whether a HINT_TBLP_CELL spec is anchored to the text with no tblpY and no tblpX. */
	private static boolean textAnchoredNoOffset(String[] f) {
		return "text".equals(f[0]) && "0".equals(f[1]) && "0".equals(f[3]);
	}

	/**
	 * A floating table nested in a table cell, with no room beside it, anchored to the page or the margin (or to the text
	 * where it is the cell's first content): in a cell those are the cell, so Word puts the table {@code tblpY} below
	 * the cell's top, the cell's paragraphs that fit wholly above it there, and the rest below it; horizontally a
	 * page-anchored table from the cell too.  Measured on the round celltable1 (Word for Mac, fz310 to fz319): the table
	 * at the second row's top plus 0, 10, 39.05 and 80 (122.88, 132.72, 161.76, 202.8), page, margin and text anchoring
	 * alike; the cell's three one-line paragraphs, after the table in the docx, two above it at 39 and all three at 80;
	 * with a paragraph before it in the cell, still from the cell's top (fz317); horzAnchor page from the cell (fz318,
	 * 72.96 where docx4j drew it at the page's left edge).  Corpus ndb 1d80defeab's list of representatives, a table
	 * 39.05 below its cell's top with "REPRESENTANTES COSOC" above it in Word, which docx4j put at the cell's top with
	 * the heading below it.  The table moves after those paragraphs with the rest of its offset as space before.  Not a
	 * table with room beside it (18pt or more), whose lines Word sets beside it (fz316); nor where the cell's blocks
	 * before it or the paragraphs after it can't be measured.  @since 17.3.9
	 */
	static void inCellFloatingTables(Document doc) {
		for (Element tbl : elements(doc, "table")) {
			String spec = tbl.getAttribute(HINT_TBLP_CELL);
			if (spec.isEmpty()) continue;
			tbl.removeAttribute(HINT_TBLP_CELL);
			Element cell = ancestorCell(tbl);
			if (cell == null) continue;
			String[] f = spec.split(":", -1);
			if (f.length < 5) continue;
			String vAnchor = f[0], hAnchor = f[2];
			double y, x;
			try {
				y = Integer.parseInt(f[1]) / 20d;
				x = Integer.parseInt(f[3]) / 20d;
			} catch (NumberFormatException e) {
				continue;
			}
			double measure = cellContentWidthPt(cell), width = tableWidthPt(tbl);
			if (measure <= 0 || width <= 0 || measure - width >= 18) continue;
			// the table with the block round it alone, as one unit among the cell's blocks
			Element unit = tbl;
			while (unit.getParentNode() instanceof Element && isFo((Element) unit.getParentNode(), "block")
					&& onlyChild((Element) unit.getParentNode(), unit)) {
				unit = (Element) unit.getParentNode();
			}
			if (unit.getParentNode() != cell) continue;
			boolean textAnchored = !"page".equals(vAnchor) && !"margin".equals(vAnchor);
			double above = 0;
			boolean first = true;
			for (Node n = cell.getFirstChild(); n != null && n != unit; n = n.getNextSibling()) {
				if (!(n instanceof Element)) continue;
				double h = paragraphHeightPt((Element) n, measure);
				if (Double.isNaN(h)) { above = Double.NaN; break; }
				above += (first ? 0 : spaceBeforePt((Element) n)) + h + spacePt((Element) n, "space-after");
				first = false;
			}
			if (Double.isNaN(above) || (textAnchored && !first)) continue;
			Node after = unit; // the last paragraph that fits above the table
			double top = above;
			for (Node n = unit.getNextSibling(); n != null; n = n.getNextSibling()) {
				if (!(n instanceof Element)) continue;
				double h = paragraphHeightPt((Element) n, measure);
				if (Double.isNaN(h)) break;
				double bottom = top + (top == 0 ? 0 : spaceBeforePt((Element) n)) + h;
				if (bottom > y + 0.5) break;
				top = bottom + spacePt((Element) n, "space-after");
				after = n;
			}
			if (after != unit) {
				cell.removeChild(unit);
				cell.insertBefore(unit, after.getNextSibling());
			}
			if (y - top > 0) {
				unit.setAttribute("space-before", pt(y - top));
				unit.setAttribute("space-before.conditionality", "retain");
			}
			if ("page".equals(hAnchor) && f[4].isEmpty()) {
				// written from the page's left edge; in a cell, from the cell's
				Element rb = regionBody(tbl);
				if (rb != null && rb.getParentNode() instanceof Element) {
					double ml = lengthPt(((Element) rb.getParentNode()).getAttribute("margin-left"))
							+ lengthPt(rb.getAttribute("margin-left"));
					tbl.setAttribute("start-indent", pt(lengthPt(tbl.getAttribute("start-indent")) + ml));
				}
			}
			for (String hint : TBLP_HINTS) tbl.removeAttribute(hint);
		}
	}

	/** A paragraph block's height in a cell of this measure: its lines at its pitch; NaN where it isn't a plain paragraph
	 *  or can't be measured.  Its space before and after are the caller's.  @since 17.3.9 */
	private static double paragraphHeightPt(Element para, double measure) {
		if (!isFo(para, "block") || !para.hasAttribute(HINT_PSTYLE)) return Double.NaN;
		for (Node n = para.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && (isFo((Element) n, "block") || isFo((Element) n, "table")
					|| isFo((Element) n, "block-container") || isFo((Element) n, "list-block"))) return Double.NaN;
		}
		double pitch = linePitchPt(para);
		if (pitch <= 0) return Double.NaN;
		String start = para.getAttribute("start-indent").trim();
		double avail = measure - (start.isEmpty() ? 0 : lengthPt(start)) - lengthPt(para.getAttribute("end-indent"));
		int lines = para.getTextContent().trim().isEmpty() ? 1 : filledLines(para, avail, lengthPt(para.getAttribute("text-indent")));
		return lines < 0 ? Double.NaN : lines * pitch;
	}

	/** Whether child is the block's only element child (and its text is blank). */
	private static boolean onlyChild(Element block, Element child) {
		for (Node n = block.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && n != child) return false;
			if (!(n instanceof Element) && n.getTextContent().trim().length() > 0) return false;
		}
		return true;
	}

	/** On the block holding a text-anchored floating table: "group:key" while {@link #markTouchingTextAnchored} and
	 *  {@link #overlapTouchingTextAnchored} run.  @since 17.3.9 */
	static final String HINT_OVERLAP = "docx4j-overlap";

	/**
	 * Marks each run of touching text-anchored floating tables at one position - a table's blocks one after another,
	 * nothing between, the same anchor and offset - for {@link #overlapTouchingTextAnchored}, before
	 * {@link #anchorFloatingTables} reads the tables' position hints and takes them off.  @since 17.3.9
	 */
	static void markTouchingTextAnchored(Document doc) {
		List<Element> holders = new ArrayList<Element>();
		for (Element tbl : elements(doc, "table")) {
			if (!tbl.hasAttribute(HINT_TBLP_TEXT)) continue;
			holders.add(overlapUnit(tbl));
		}
		int group = 0;
		for (int i = 0; i < holders.size(); ) {
			Element first = holders.get(i);
			String key = overlapKey(overlapTable(first));
			int j = i + 1;
			while (j < holders.size() && nextElementSibling(holders.get(j - 1)) == holders.get(j)
					&& key.equals(overlapKey(overlapTable(holders.get(j))))) {
				j++;
			}
			if (j - i > 1) {
				group++;
				for (int k = i; k < j; k++) holders.get(k).setAttribute(HINT_OVERLAP, group + ":" + key);
			}
			i = j;
		}
	}

	/** What moves with a table: the block holding it and nothing else, else the table itself. */
	private static Element overlapUnit(Element tbl) {
		Node parent = tbl.getParentNode();
		if (parent instanceof Element && isFo((Element) parent, "block") && firstElementChild((Element) parent) == tbl
				&& nextElementSibling(tbl) == null) {
			return (Element) parent;
		}
		return tbl;
	}

	/** The table of an {@link #overlapUnit}, or null where it holds none. */
	private static Element overlapTable(Element unit) {
		if (isFo(unit, "table")) return unit;
		Element first = firstElementChild(unit);
		return first != null && isFo(first, "table") && nextElementSibling(first) == null ? first : null;
	}

	/** A text-anchored table's position, as its w:tblpPr states it ({@link #HINT_TBLP_TEXT}). */
	private static String overlapKey(Element tbl) {
		return tbl == null ? "" : tbl.getAttribute(HINT_TBLP_TEXT);
	}

	/**
	 * Touching text-anchored floating tables at one position, left in the flow, are drawn over one another at that
	 * position, as Word draws them, and the text after them follows the tallest.  A document compare writes them: the
	 * table it splits at its inserted rows (bridge round gold-w24, 2026-12-11, compare-text: rows 1, 2, 3 and 6 of the
	 * four parts all at 224, the text after at 379; parts-text the same).  docx4j laid them one below another.
	 *
	 * <p>The tallest, by {@link #tableContentAtLeastPt}, stays where it is; the others go into absolutely positioned
	 * containers in a zero-height wrapper just before it, at its top.  Only where none of them was floated (a float
	 * is set beside the text where it lands, which a container at the run's top would not follow), and where none but
	 * the tallest might cross a page's foot (a positioned container cannot break).  @since 17.3.9 (CR-032 step 3)</p>
	 */
	static void overlapTouchingTextAnchored(Document doc) {
		java.util.Map<String, List<Element>> groups = new java.util.LinkedHashMap<String, List<Element>>();
		List<Element> marked = new ArrayList<Element>();
		for (String kind : new String[] { "block", "table" }) {
			for (Element e : elements(doc, kind)) if (e.hasAttribute(HINT_OVERLAP)) marked.add(e);
		}
		// in document order: groups are read in the order their units stand
		marked.sort((a, b) -> (a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING) != 0 ? -1 : 1);
		for (Element unit : marked) {
			String g = unit.getAttribute(HINT_OVERLAP);
			unit.removeAttribute(HINT_OVERLAP);
			String id = g.substring(0, g.indexOf(':'));
			if (!groups.containsKey(id)) groups.put(id, new ArrayList<Element>());
			groups.get(id).add(unit);
		}
		for (List<Element> group : groups.values()) {
			try {
				overlapGroup(doc, group);
			} catch (RuntimeException e) {
				log.warn("Touching text-anchored tables left one below another: " + e.getMessage(), e);
			}
		}
	}

	private static void overlapGroup(Document doc, List<Element> group) {
		if (group.size() < 2) return;
		Node parent = group.get(0).getParentNode();
		Element tallest = null;
		double tallestH = -1;
		for (int k = 0; k < group.size(); k++) {
			Element holder = group.get(k);
			// still one after another in their parent, each holding its table: none floated or moved
			if (holder.getParentNode() != parent) return;
			if (k > 0 && nextElementSibling(group.get(k - 1)) != holder) return;
			Element tbl = overlapTable(holder);
			if (tbl == null) return;
			double h = tableContentAtLeastPt(tbl);
			if (h > tallestH) {
				tallestH = h;
				tallest = holder;
			}
		}
		double body = bodyHeightPt(group.get(0));
		for (Element holder : group) {
			if (holder != tallest && body > 0 && tableContentAtLeastPt(overlapTable(holder)) > 0.9 * body) return;
		}
		Element wrapper = doc.createElementNS(FO_NS, "fo:block-container");
		wrapper.setAttribute("height", "0pt");
		wrapper.setAttribute("overflow", "visible");
		wrapper.setAttribute("start-indent", "0pt");
		wrapper.setAttribute("end-indent", "0pt");
		parent.insertBefore(wrapper, tallest);
		for (Element holder : group) {
			if (holder == tallest) continue;
			parent.removeChild(holder);
			Element abs = positioned(doc, holder, 0, 0, 0, 0);
			abs.setAttribute("start-indent", "0pt");
			abs.setAttribute("end-indent", "0pt");
			wrapper.appendChild(abs);
		}
	}

	/**
	 * Whether a block holds a footnote (a footnote reference in its text): XSL-FO 1.1 allows no fo:footnote inside an
	 * fo:float (6.10.3), and FOP rejects the document, so a floating table or a frame holding one stays in the flow,
	 * its footnote kept.  Until 17.3.7 floated, and the whole PDF was lost (CR-089, class C: a floating table with a
	 * footnote reference in a nested table's cell).  Word floats it (the text beside it): in the flow it is set below
	 * its anchor's text, unmeasured as Word's (CR-089 U3).  @since 17.3.7
	 */
	static boolean holdsFootnote(Element e) {
		return e.getElementsByTagNameNS(FO_NS, "footnote").getLength() > 0;
	}

	/**
	 * A text-anchored floating table (the default {@code w:vertAnchor="text"}), which Word
	 * puts beside the text of the paragraph it is anchored to - the paragraph the w:tbl
	 * precedes: an fo:float inside that paragraph, holding a one-row table whose columns
	 * are the gap to the text, the table, and what is left of the column
	 * ({@link org.docx4j.convert.out.fo.TableWriter} measured them from {@code w:tblpX},
	 * {@code w:leftFromText} and {@code w:rightFromText}; {@code w:tblpY} is padding above
	 * the table).
	 *
	 * <p>The table's own indents are reset, since the one-row table carries the position.
	 * A float only lays out in the main flow, so a table in a cell, a header, a footer or
	 * a footnote is left where it is.</p>
	 *
	 * @since 17.1.0
	 */
	private static boolean floatFloatingTable(Document doc, Element tbl) {
		Node parent = tbl.getParentNode();
		if (!(parent instanceof Element) || !isFo((Element) parent, "flow")) return false;
		if (holdsFootnote(tbl)) {
			log.debug("Floating table left in the flow: it holds a footnote");
			return false;
		}
		// A float holding a table, followed by a line break inside a run, threw on Apache
		// FOP (TraitSetter.setVisibility, §6.6 item 36), so on Apache FOP the table stays
		// in the flow instead.  The docx4j renderer from 2.11-docx4j.5 carries the fix (fop/CR-011, FOP-3348; the three
		// recorded reproducers render on it), and Word floats such a table as any other
		// (probe table-floating-br-anchor: the text beside it, 70pt a page; CR-032 phase 1).
		String[] pad = tbl.getAttribute(HINT_TBLP_PAD).trim().split("\\s+");
		if (pad.length < 3) return false;
		double padLeft = lengthPt(pad[0]), padRight = lengthPt(pad[1]), padTop = lengthPt(pad[2]);
		boolean textEdge = pad.length > 3 && TBLP_TEXT_EDGE.equals(pad[3]);
		double intoMargin = Math.min(0, padLeft); // a grid left of the column: the table stands out of its cell by this
		padLeft = Math.max(0, padLeft);
		double width = tableWidthPt(tbl);
		if (width <= 0) return false;

		// The paragraph the table is anchored to - the one it precedes, which is the
		// paragraph Word measures w:tblpY from.  Two floating tables on one anchor (Word:
		// side by side, the text between them, or stacked on one side - probe
		// table-floating-pair) share the paragraph: the search skips a floating table
		// still waiting for its own turn.
		Element anchor = null;
		for (Node n = tbl.getNextSibling(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			if (isFo(e, "table") && (e.hasAttribute(HINT_TBLP_FLOAT) || e.hasAttribute(HINT_TBLP_INFLOW_Y)
					|| e.hasAttribute(HINT_TBLP_LEFT))) continue;
			if (isFo(e, "block")) anchor = e;
			break;
		}
		if (anchor == null) return false;

		/* An anchor that opens a page or a column (break-before, from w:pageBreakBefore or its style's): Word sets the
		 * table where it stands, before the break, and the anchor after it on the next page.  4083's B.7 yes/no table
		 * is anchored to the "section C" heading, whose style breaks the page: Word draws it under B.7 on page 3, and
		 * floated into that anchor it opened page 4 with it (gate b327).  In the flow it is set where Word sets it.
		 * @since 17.3.6 */
		String breakBefore = anchor.getAttribute("break-before");
		if (!breakBefore.isEmpty() && !"auto".equals(breakBefore)) {
			log.debug("Floating table left in the flow: its anchor opens a " + breakBefore);
			return false;
		}

		if (TableWriter.floatsOnAnyRoom()) {
			/* On the renderer's wide-block rule a table floats on any room beside it
			 * (TableWriter.floatsOnAnyRoom), but two kinds may still go in the flow, where the
			 * renderer sets a table too wide for the room beside a float below it.
			 * A renderer without float-table-split does not break a float across pages, where Word
			 * breaks a floating table that runs off its page: 6705's 33-row table, anchored at y 306
			 * on its first page, runs on to the next in Word, and floated, its rows past the page's
			 * foot were lost (gate b313).  Where the anchor falls is not known before layout, so on
			 * such a renderer a table that may cross a page break - one taller, at the least, than
			 * FLOAT_MAX_PAGE_SHARE of the page body - stays in the flow.  The docx4j renderer from
			 * 2.12-docx4j.1 (fork CR-034) splits it as Word does, and it floats (gate b325: 6705 at
			 * Word's 8 pages).  @since 17.3.6 */
			double body = bodyHeightPt(tbl);
			double tall = padTop + tableHeightAtLeastPt(tbl);
			if (body > 0 && tall > FLOAT_MAX_PAGE_SHARE * body
					&& !FopCapabilities.has(FopCapabilities.Capability.FLOAT_TABLE_SPLIT)) {
				log.debug("Floating table left in the flow: at least " + tall + "pt tall on a " + body + "pt page body");
				return false;
			}
			/* And a table whose anchor falls beside an earlier float with no room for it: Word
			 * draws it at its anchor, over the earlier one (probe float-gap-tables case 5), and the
			 * renderer squeezed it into the room beside (6705's second table in the 36pt beside the
			 * first, set a word to a line, gate b313).  @since 17.3.6 */
			Element earlier = earlierFloatBeside(tbl);
			double column = bodyWidthPt(tbl);
			if (earlier != null && column > 0 && padLeft + width + padRight > column - tableWidthPt(earlier) + 0.05) {
				log.debug("Floating table left in the flow: its anchor is beside an earlier float, "
						+ (column - tableWidthPt(earlier)) + "pt beside it");
				return false;
			}
		}

		if (blockInsideInlineAfter(doc, tbl)) {
			if (!FopCapabilities.has(FopCapabilities.Capability.SIDE_FLOAT_EDGES)) {
				log.debug("Floating table left in the flow: a line break inside a run follows it");
				return false;
			}
			/* The renderer survives the shape, and Word floats the table (probe
			 * table-floating-br-anchor).  But FOP anchors the float at the anchor's first
			 * line and narrows the lines above the offset (§10), which on 4083 (tblpY 51pt
			 * at the page's left) cut the question above the table into a column beside it
			 * where Word runs it full width and puts the table below: -2 lines and a
			 * garbled page where the in-flow layout with the offset (inFlowOffset) is
			 * within a line of Word's.  Until the fork's float-offset hook puts the band at
			 * the offset, this newly floated shape floats only when its offset is within a
			 * line and a half of the anchor (CR-032 phase 1, gate b181). */
			double pitch = linePitchPt(anchor);
			if (pitch > 0 && padTop > 1.5 * pitch
					&& !FopCapabilities.has(FopCapabilities.Capability.FLOAT_OFFSET)) {
				log.debug("Floating table left in the flow: a line break follows it and its offset is "
						+ padTop + "pt, more than a line and a half");
				return false;
			}
		}

		Element wrapper = doc.createElementNS(FO_NS, "fo:float");
		wrapper.setAttribute("float", tbl.getAttribute(HINT_TBLP_FLOAT));
		/* keep-together is inherited, and the float goes inside its anchor's block, so an anchor with
		 * w:keepLines (as any heading has) held every row of the table together: be1fd554f4's table, its
		 * anchor an empty Heading 1, went whole to the next page on the renderer that splits a floating
		 * table at the foot (gate x630).  Word splits it there whatever the anchor's w:keepLines and
		 * w:keepNext: probes float-anchor-keeplines-keeplines and -bare (2026-12-08), rows 1-12 on page 1 and
		 * 13-15 on page 2 with the anchor after them, as under a plain anchor.  The float resets the keep;
		 * the anchor's own lines stay together, and a row's w:cantSplit is the row's own keep.  @since 17.3.9 */
		wrapper.setAttribute("keep-together.within-page", "auto");
		wrapper.setAttribute("keep-together.within-column", "auto");
		Element holder = doc.createElementNS(FO_NS, "fo:block");
		holder.setAttribute("start-indent", "0pt");
		holder.setAttribute("end-indent", "0pt");
		/* w:tblpY, the drop from the top of the anchor paragraph to the top of Word's
		 * frame, is padding on the block inside the float.  Measured on the
		 * table-floating probe (tblpY=1440): Word's anchor paragraph begins at y=111.7
		 * and its "float a" cell line at 186.8, ours at 186.6.  (What FOP will not do is
		 * leave the lines *above* the table full width: it anchors the float at the line
		 * it sits at, so the padding narrows them too - §10.) */
		// (a second offset float on the same anchor threw in the renderer until the fork's r20,
		// which draws each float of an anchor at its own offset: 3229's two tables at 43pt and
		// 339pt, gate b196 -> b199)
		boolean pair = false;
		if (padTop > 0) {
			if (FopCapabilities.has(FopCapabilities.Capability.FLOAT_OFFSET)) {
				// fork CR-023: the float drawn tblpY below the top of its anchor block, the lines
				// above it full width, as Word lays them (CR-032 phase 2)
				wrapper.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:float-offset", pt(padTop));
			} else {
				holder.setAttribute("padding-top", pt(padTop));
			}
		}
		wrapper.appendChild(holder);

		// FOP gives the float area the ipd of its content and ignores the padding of the
		// block in it (measured: a right float's padding-right does not move the table,
		// and its padding-left pushes it past the margin), so the gaps are columns of a
		// one-row table which holds the table itself: that reserves exactly the band Word
		// keeps clear, and puts the table at w:tblpX within it.
		Element outer = doc.createElementNS(FO_NS, "fo:table");
		outer.setAttribute("table-layout", "fixed");
		outer.setAttribute("width", pt(padLeft + width + intoMargin + padRight));
		outer.setAttribute("start-indent", "0pt");
		outer.setAttribute("end-indent", "0pt");
		Element body = doc.createElementNS(FO_NS, "fo:table-body");
		Element row = doc.createElementNS(FO_NS, "fo:table-row");
		holder.appendChild(outer);
		double[] widths = { padLeft, width + intoMargin, padRight };
		for (int i = 0; i < widths.length; i++) {
			if (widths[i] <= 0) continue;
			Element col = doc.createElementNS(FO_NS, "fo:table-column");
			col.setAttribute("column-width", pt(widths[i]));
			outer.appendChild(col);
			Element cell = doc.createElementNS(FO_NS, "fo:table-cell");
			row.appendChild(cell);
			if (i != 1) {
				Element blank = doc.createElementNS(FO_NS, "fo:block");
				blank.setAttribute("font-size", "0.1pt");
				blank.setAttribute("line-height", "0pt");
				cell.appendChild(blank);
			}
		}
		outer.appendChild(body);
		body.appendChild(row);

		// FOP anchors a side float to a line, and drops one which has no line to anchor
		// to (measured: a float holding the table as a direct child of the flow rendered
		// nothing at all), so it goes inside the anchor paragraph found above.
		/* In document order the table sits between the paragraph before it and its anchor,
		 * so Word does not combine that paragraph's space-after with the anchor's space-before
		 * by "larger of" (rules §2): both apply.  Once the table is in the float the two blocks
		 * are adjacent in the FO and FOP would take the larger, so the anchor's space-before is
		 * forced to the sum.  Measured on table-floating-offset-sides case 4 (8pt after, 24pt
		 * before): Word's anchor at 131.9 and its float at 180.4; with the larger of the two the
		 * anchor sat at 123.0 and the float, measured from its block, 8.9pt high (CR-032 phase 2). */
		double before = lengthPt(anchor.getAttribute("space-before"));
		Element prevBlock = null;
		for (Node n = tbl.getPreviousSibling(); n != null; n = n.getPreviousSibling()) {
			if (n instanceof Element) { prevBlock = (Element) n; break; }
		}
		double after = prevBlock != null && isFo(prevBlock, "block") ? lengthPt(prevBlock.getAttribute("space-after")) : 0;
		if (before > 0 && after > 0) {
			anchor.setAttribute("space-before", pt(before + after));
			anchor.setAttribute("space-before.precedence", "force");
			// the renderer measures fox:float-offset from the top of the anchor's own
			// space-before, which is now the sum; Word's reference is the top of the 24pt,
			// below the 8pt, so the offset grows by the previous paragraph's space-after
			if (padTop > 0 && !pair && FopCapabilities.has(FopCapabilities.Capability.FLOAT_OFFSET)) {
				wrapper.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:float-offset", pt(padTop + after));
			}
		}
		parent.removeChild(tbl);
		tbl.setAttribute("start-indent", pt(intoMargin));
		tbl.setAttribute("end-indent", "0pt");
		if (textEdge) tbl.removeAttribute(HINT_GRID_SHIFT); // the wrapper is no cell (nestedTableGridEdge)
		cellFor(row, padLeft > 0 ? 1 : 0).appendChild(tbl);
		// after any float already in the anchor, so a pair keeps its document order
		Node at = anchor.getFirstChild();
		while (at instanceof Element && isFo((Element) at, "float")) at = at.getNextSibling();
		anchor.insertBefore(wrapper, at);
		return true;
	}

	/**
	 * A text-anchored floating table left in the flow keeps its {@code w:tblpY}, as Word
	 * lays it out: the table's top is {@code tblpY} below the top of the anchor paragraph's
	 * block (its space-before included), and the lines that fit in that gap are laid above
	 * the table, full width, the rest below it.  Measured on {@code table-floating-wide-empties}
	 * (a full-width table, tblpY 36pt, eight empty paragraphs after it: Word lays two of them
	 * above the table and six below, the text after 10.3pt lower than with no offset) and
	 * {@code -wide-anchor-text} case 2 (tblpY 30pt, a text anchor: its first two lines above
	 * the table).  docx4j can move whole empty paragraphs above the table but not split a
	 * paragraph's lines, so: the empty paragraphs following the table whose line boxes fit
	 * in {@code tblpY} go before it, the remainder is {@code space-before} on the table; a
	 * text anchor gets the whole of {@code tblpY} as space-before (the error being the lines
	 * Word fits above, 3.5pt on the probe; the fork's float-offset hook will close it).  A
	 * negative {@code tblpY} is written as a negative space-before, which FOP may or may not
	 * honour (probe {@code table-floating-negative}; phase 3).
	 *
	 * @return the height of the empty paragraphs moved above the table (0 where none was), or -1 where the table
	 *         is not in the flow or its offset is negative
	 * @since 17.3.2 (CR-032 phase 1)
	 */
	private static double inFlowOffset(Document doc, Element tbl) {
		Node parent = tbl.getParentNode();
		double y = lengthPt(tbl.getAttribute(HINT_TBLP_INFLOW_Y));
		/* A negative offset moves the block that holds nothing but the table (the wrapper a bordered or
		 * spaced table is written in) where the table itself is not the flow's child.  @since 17.3.9 */
		Element box = tbl;
		if (y < 0 && parent instanceof Element && isFo((Element) parent, "block") && onlyChildElement((Element) parent) == tbl
				&& parent.getParentNode() instanceof Element && isFo((Element) parent.getParentNode(), "flow")) {
			box = (Element) parent;
			parent = box.getParentNode();
		}
		if (!(parent instanceof Element) || !isFo((Element) parent, "flow")) return -1;
		if (y == 0) return 0;
		double moved = 0;
		double remainder = y;
		if (y > 0) {
			Element anchor = null;
			java.util.List<Element> above = new java.util.ArrayList<Element>();
			java.util.List<Element> waiting = new java.util.ArrayList<Element>();
			for (Node n = tbl.getNextSibling(); n != null; n = n.getNextSibling()) {
				if (!(n instanceof Element)) continue;
				Element b = (Element) n;
				// a floating table still waiting for its turn is anchored to the block after
				// it, and goes above with that block when it moves: 13419's address table
				// follows its body table directly (the paragraph between them is hidden) and
				// is anchored to the empty paragraph after it, which Word lays in the gap
				// above the body table, the address table at the page's top with it; left
				// after the body table, both fell at the page's foot.  Moving the empties
				// without the table (gate b187) anchored it to the text after them instead
				if (isFo(b, "table") && b.hasAttribute(HINT_TBLP_FLOAT)) {
					waiting.add(b);
					continue;
				}
				if (!isFo(b, "block")) break;
				/* A page break after the anchor's first block - the rest of the anchor after its
				 * w:br w:type="page", or a paragraph that starts a page - ends the gap: Word sets the
				 * table on the anchor's page, the break after it.  Moved above the table with the
				 * empties, the break took the table to the next page (937: a 500.4pt table at tblpY
				 * 39.3pt whose anchor holds a picture and a page break, a page more than Word's once
				 * the renderer honoured the break, gate b312).  @since 17.3.6 */
				if (anchor != null && "page".equals(b.getAttribute("break-before"))) break;
				if (anchor == null) anchor = b;
				if (!blankButFloats(b) || takesNoSpace(b)) break;
				double h = blockHeightPt(b);
				if (h <= 0 || moved + h > y + 0.05) break;
				above.addAll(waiting);
				waiting.clear();
				above.add(b);
				moved += h;
			}
			for (Element b : above) parent.insertBefore(b, tbl);
			/* The paragraphs laid in the gap are the table's anchor and what follows it, and Word starts a table
			 * on its anchor's page: where the table does not fit below them, they go to the next page with it,
			 * and the table is tblpY below that page's top (inFlowKeptWithTable).  @since 17.3.10 */
			for (Element b : above) {
				if (isFo(b, "block")) inFlowKeptWithTable(b);
			}
			remainder = y - moved;
			// the first block still after the table: a text paragraph fills the rest of the
			// gap with its lines in Word (the empties moved, or not: 3229's 339pt offset was
			// followed by two empties and a heading, and a 275pt spacer where Word fills the
			// gap with the heading and what follows)
			Element next = null;
			for (Node n = tbl.getNextSibling(); n != null; n = n.getNextSibling()) {
				if (n instanceof Element) { next = (Element) n; break; }
			}
			if (next != null && isFo(next, "block") && !blankBlock(next) && !takesNoSpace(next)) {
				// a text paragraph next: Word lays the lines that fit in the gap above the
				// table; docx4j cannot split the paragraph, so the table comes first and only
				// the part of the gap those lines would not fill is kept (the following text
				// then lands where Word's does: probe -wide-anchor-text case 2, tblpY 30pt,
				// two 13.8pt lines above in Word, so 2.4pt of gap here)
				double pitch = linePitchPt(next);
				if (pitch > 0) remainder = remainder - Math.floor(remainder / pitch) * pitch;
			}
		}
		if (remainder > 0.05) {
			// a spacer of exactly the remainder: a space-before on the table would be
			// resolved against the previous paragraph's space-after (the larger wins), where
			// Word's offset adds to it (probe -wide-empties case 2: 8pt after + 6pt offset)
			Element spacer = doc.createElementNS(FO_NS, "fo:block-container");
			spacer.setAttribute("height", pt(remainder));
			spacer.setAttribute("space-before", "0pt");
			spacer.setAttribute("space-after", "0pt");
			Element blank = doc.createElementNS(FO_NS, "fo:block");
			blank.setAttribute("font-size", "0.1pt");
			blank.setAttribute("line-height", "0pt");
			spacer.appendChild(blank);
			inFlowKeptWithTable(spacer);
			parent.insertBefore(spacer, tbl);
		} else if (remainder < -0.05) {
			// negative: Word pulls the table up into the preceding paragraph, whose lines
			// wrap below it, and into the top margin on a page's first paragraph (probe
			// table-floating-negative).  FOP honours a negative space-before as a plain
			// pull-up over the text before, which is Word's result for a small one (11398's
			// -10.9pt: +35 lines, its pages to Word's 37, gate b182) and chaos for a large
			// one (3653's -580pt: -100 lines).  So up to a line and a half of the block
			// before is pulled; more is left for phase 3.
			Element prev = null;
			for (Node n = box.getPreviousSibling(); n != null; n = n.getPreviousSibling()) {
				if (n instanceof Element) { prev = (Element) n; break; }
			}
			/* The table opens the flow: Word pulls it up into the top margin (probe table-floating-negative), and
			 * the text after it with it.  Bench convert_1000 1fac2eb255: a letterhead table at tblpY -35.9pt
			 * opening the document, Word's first line 38pt above docx4j's for the whole page.  FOP discards a
			 * space-before at a page's top unless it is retained; the pull is bounded by the body's top margin.
			 * @since 17.3.9 */
			if (prev == null) {
				Element rb = regionBody(tbl);
				// the body's top: the page master's margin and the body region's own
				double marginTop = rb == null ? 0 : lengthPt(rb.getAttribute("margin-top"))
						+ (rb.getParentNode() instanceof Element ? lengthPt(((Element) rb.getParentNode()).getAttribute("margin-top")) : 0);
				if (-remainder <= marginTop + 0.05) {
					double existing = lengthPt(box.getAttribute("space-before"));
					box.setAttribute("space-before", pt(existing + remainder));
					box.setAttribute("space-before.conditionality", "retain");
				} else {
					log.debug("Floating table opening the flow: negative tblpY " + y + "pt beyond the top margin, not applied");
				}
				return -1;
			}
			if (box != tbl) return -1; // a wrapped table after other blocks: as before
			double pitch = prev != null && isFo(prev, "block") ? linePitchPt(prev) : 0;
			if (pitch <= 0) {
				// the block before is a table's wrapper or a container with no line of its
				// own (11398: two of its three negative offsets follow a table): the anchor's
				// pitch stands in, else a line of 12pt text
				Element next = null;
				for (Node n = tbl.getNextSibling(); n != null; n = n.getNextSibling()) {
					if (n instanceof Element) { next = (Element) n; break; }
				}
				pitch = next != null && isFo(next, "block") ? linePitchPt(next) : 0;
				if (pitch <= 0) pitch = 13.8;
			}
			if (-remainder <= 1.5 * pitch) {
				double existing = lengthPt(tbl.getAttribute("space-before"));
				tbl.setAttribute("space-before", pt(existing + remainder));
			} else {
				log.debug("Floating table in the flow: negative tblpY " + y + "pt not applied");
			}
		}
		if (log.isDebugEnabled()) {
			log.debug("Floating table in the flow: tblpY " + y + "pt, " + above(moved) + " moved above it, "
					+ remainder + "pt of gap kept");
		}
		return y < 0 ? -1 : moved;
	}

	/**
	 * Keeps a block {@link #inFlowOffset} lays above a floating table left in the flow - an empty paragraph moved into
	 * the gap {@code w:tblpY} leaves, or the spacer that stands for the rest of it - on the table's page.  Word measures
	 * {@code tblpY} from the top of the anchor paragraph, the one after the table, and the table starts on that
	 * paragraph's page: a table that does not fit below its anchor at a page's foot takes the anchor to the next page,
	 * where it is {@code tblpY} below the body's top.  Left free, the page broke between the gap and the table, the
	 * gap spent at the foot of one page and the table at the very top of the next.  Measured on a bench document
	 * (Word for Mac's PDF): a table at {@code tblpY} 20.1pt whose 13.8pt anchor line and 6.3pt of gap ended 1.3pt
	 * above the body's foot; Word's first row is 20.0pt lower on the next page than docx4j's was, at the body's top.
	 * @since 17.3.10
	 */
	private static void inFlowKeptWithTable(Element block) {
		block.setAttribute("keep-with-next.within-page", "always");
		block.setAttribute("keep-with-next.within-column", "always");
	}

	/**
	 * The empty paragraphs after a text-anchored floating table left in the flow that has room beside it (TableWriter
	 * marked it to float: {@link #HINT_TBLP_FLOAT}), which Word lays beside the table: they take no height of their
	 * own until they run past its foot.  Word lays the anchor and the empty paragraphs after it from the anchor's top
	 * down beside the table, as it lays any line where there is room beside a float, however little (an empty line
	 * needs none; CR-032 &#xa7;3).  Read on real2 6705 (CR-032 phase 3's re-check, 2026-12-11): a 508.55pt table in a
	 * 540pt column, 9pt from the text on each side (13.45pt of room), tblpY 12.45pt, nine empty paragraphs of 22.5pt
	 * after it.  Word puts the next table's anchor 202.5pt below this one's, where its 145pt table ends at 157.5pt.
	 * docx4j kept the table in the flow ({@link #earlierFloatBeside}) and stacked the nine below it, and the next
	 * table went from page 2's foot to page 3.  A full-width table has no room: Word lays the empty paragraphs below
	 * it (probe table-floating-wide-empties), and TableWriter does not mark it.
	 *
	 * <p>So the empty paragraphs after the table, those moved above it into its offset counted first, whose running
	 * height stays within the offset and a lower bound on the table's height ({@link #tableContentAtLeastPt}), go into
	 * a zero-height wrapper at the table's top, as an anchored picture's holder does ({@link #positioned}): laid out,
	 * their ids and markers kept, taking no space.  The rest stay below the table.  The bound errs short, so at worst
	 * an empty paragraph more than Word's stays below.  The walk stops at text, a table, an empty paragraph that
	 * paints (a background or a border) or breaks, and an anchor that opens a page.</p>
	 *
	 * @param moved the height {@link #inFlowOffset} moved above the table
	 * @since 17.3.9 (CR-032 phase 3)
	 */
	private static void emptiesBeside(Document doc, Element tbl, double moved) {
		Node parent = tbl.getParentNode();
		if (!(parent instanceof Element) || !isFo((Element) parent, "flow")) return;
		double y = Math.max(0, lengthPt(tbl.getAttribute(HINT_TBLP_INFLOW_Y)));
		double h = tableContentAtLeastPt(tbl);
		if (h <= 0) return;
		double room = y + h - moved;
		List<Element> beside = new ArrayList<Element>();
		double used = 0;
		for (Node n = tbl.getNextSibling(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element b = (Element) n;
			if (takesNoSpace(b)) continue;
			if (!isFo(b, "block") || !blankBlock(b) || paints(b) || breaks(b)) break;
			double bh = blockHeightPt(b);
			if (bh <= 0 || used + bh > room + 0.05) break;
			beside.add(b);
			used += bh;
		}
		if (beside.isEmpty()) return;
		Element wrapper = doc.createElementNS(FO_NS, "fo:block-container");
		wrapper.setAttribute("height", "0pt");
		wrapper.setAttribute("overflow", "visible");
		wrapper.setAttribute("start-indent", "0pt");
		wrapper.setAttribute("end-indent", "0pt");
		Element abs = doc.createElementNS(FO_NS, "fo:block-container");
		abs.setAttribute("absolute-position", "absolute");
		abs.setAttribute("top", "0pt");
		abs.setAttribute("left", "0pt");
		double column = bodyWidthPt(tbl);
		if (column > 0) abs.setAttribute("width", pt(column));
		abs.setAttribute("overflow", "visible");
		for (Element b : beside) {
			/* Their spaces go: drawn at the table's top, an empty paragraph's preserved space lands on a line of the
			 * table's and joins that line's text (gate x675: 6705's "Number of premium payments ..." no longer
			 * matched Word's).  Nothing else is drawn; one with an id keeps its space, so the id has an area. */
			if (b.getElementsByTagNameNS(FO_NS, "*").getLength() == 0 && !b.hasAttribute("id")) {
				while (b.getFirstChild() != null) b.removeChild(b.getFirstChild());
			}
			abs.appendChild(b); // moves it out of the flow
		}
		wrapper.appendChild(abs);
		parent.insertBefore(wrapper, tbl);
		if (log.isDebugEnabled()) {
			log.debug("Floating table in the flow: " + beside.size() + " empty paragraphs (" + used
					+ "pt) beside it, within " + room + "pt");
		}
	}

	/**
	 * The empty paragraphs after a floated text-anchored table's anchor (and the anchor, where it holds nothing else) lose
	 * their indents: Word lays an empty line beside a float however little room its indents leave (an empty line needs
	 * none), and FOP set them below the float, which cost the table's height.  Corpus ndb 95505e5cea: a table 468.25
	 * wide in a 548.6 column (62.35 of room), the anchor and nine empty paragraphs after it with a 36pt first line and
	 * 17.6 at the right, 8.75 of room each; Word stacks them beside the table and sets the next text just past its foot,
	 * docx4j put them below it, 111.6 lower (CR-096 section 8, plan step 2).  Drawing nothing, they look the same.
	 * Stops at text, a table, a paragraph that paints or breaks.  @since 17.3.9
	 */
	private static void emptiesBesideFloat(Element tbl) {
		Element fl = null;
		for (Node n = tbl.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			if (isFo((Element) n, "float")) { fl = (Element) n; break; }
		}
		if (fl == null || !(fl.getParentNode() instanceof Element)) return;
		Element anchor = (Element) fl.getParentNode();
		if (!isFo(anchor, "block")) return;
		StringBuilder text = new StringBuilder();
		for (Node n = anchor.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n != fl) text.append(n.getTextContent());
		}
		if (text.toString().trim().isEmpty() && !paints(anchor)) dropIndents(anchor);
		for (Node n = anchor.getNextSibling(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element b = (Element) n;
			if (takesNoSpace(b)) continue;
			if (!isFo(b, "block") || !blankBlock(b) || paints(b) || breaks(b)) break;
			dropIndents(b);
		}
	}

	private static void dropIndents(Element b) {
		b.removeAttribute("text-indent");
		b.removeAttribute("start-indent");
		b.removeAttribute("end-indent");
	}

	/** Whether a block or anything in it paints: a background or a border.  @since 17.3.9 */
	private static boolean paints(Element b) {
		java.util.List<Element> all = new ArrayList<Element>();
		all.add(b);
		org.w3c.dom.NodeList d = b.getElementsByTagNameNS(FO_NS, "*");
		for (int i = 0; i < d.getLength(); i++) all.add((Element) d.item(i));
		for (Element e : all) {
			org.w3c.dom.NamedNodeMap attrs = e.getAttributes();
			for (int i = 0; i < attrs.getLength(); i++) {
				String name = attrs.item(i).getNodeName();
				String value = attrs.item(i).getNodeValue().trim();
				if (name.equals("background-color") && !value.equals("transparent") && !value.isEmpty()) return true;
				if (name.startsWith("border") && name.endsWith("style") && !value.equals("none")
						&& !value.equals("hidden") && !value.isEmpty()) {
					return true;
				}
			}
		}
		return false;
	}

	/** Whether a block breaks before or after it (a page or column break).  @since 17.3.9 */
	private static boolean breaks(Element b) {
		for (String a : new String[] { "break-before", "break-after" }) {
			String v = b.getAttribute(a);
			if (!v.isEmpty() && !"auto".equals(v)) return true;
		}
		return false;
	}

	private static String above(double moved) {
		return moved + "pt of empty paragraphs";
	}

	/** The height an empty paragraph's block takes: one line at its pitch plus its space
	 *  before and after. */
	private static double blockHeightPt(Element b) {
		return linePitchPt(b) + lengthPt(b.getAttribute("space-before")) + lengthPt(b.getAttribute("space-after"));
	}

	/** A block's line pitch: its line-height (the paragraph's line spacing, which is what
	 *  a line advances by - 1.08 times the font's box in Word's default template), else the
	 *  line-box hint. */
	private static double linePitchPt(Element b) {
		double pitch = lengthPt(b.getAttribute("line-height"));
		if (pitch <= 0) pitch = lengthPt(b.getAttribute(HINT_LINE_BOX));
		return pitch;
	}

	/**
	 * A full-width page- or margin-anchored table that opens its page is laid <b>in the
	 * flow</b> at its position, where it was drawn in a positioned container with the flow
	 * starting underneath it (CR-032 phase 4).  Word puts such a table at its {@code tblpY}
	 * and the text below it, the lines that fit in the gap above it first.  For a table that
	 * opens its page the flow's position is known - the body's top, below any empty
	 * paragraphs before it - so the gap is too.
	 *
	 * <p>Measured on Word's PDFs of the probe {@code table-floating-page-opener}: case 1
	 * ({@code tblpY} 92pt, 20pt below the body top, then a 7pt paragraph, an empty one and
	 * text) has the 7pt paragraph above the table and the text after it at 179.0, where
	 * docx4j drew that text at 96.2 over the table; case 2 ({@code tblpY} 36pt, in the top
	 * margin) the in-flow table after it at 110.2, right below it, where docx4j had it at
	 * 75.2 over it (corpus 1616: the next table over the cover table, a page); case 5 (at
	 * the page's top edge, its foot above the body top) the text at the body top; case 6,
	 * after a page break, as case 1.</p>
	 *
	 * <p>A positive gap is {@link #inFlowOffset}'s, the rule a text-anchored table's offset
	 * already takes: the empty paragraphs that fit move above the table, a spacer keeps the
	 * rest.  A negative one - the table above the body top - is a wrapper with a negative
	 * {@code margin-top}, which FOP draws that far above the body top with what follows laid
	 * after it (measured by the fork session on 2.11-docx4j.6, 2026-10-15), and at least as
	 * tall as the overhang, so the text never starts above the body top.  A narrow table,
	 * which Word runs text beside, and a {@code tblpYSpec} frame keep the positioned
	 * container.  {@code docx4j.convert.out.fo.tables.openerInFlow=false} keeps it for all.</p>
	 *
	 * @return whether the table was laid in the flow
	 * @since 17.3.3
	 */
	private static boolean openerInTheFlow(Document doc, Element tbl) {
		if (!org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.tables.openerInFlow", true)) return false;
		Node parent = tbl.getParentNode();
		if (!(parent instanceof Element) || !isFo((Element) parent, "flow")) return false;
		if ("true".equals(tbl.getAttribute(HINT_TBLP_NARROW)) || !tbl.hasAttribute(HINT_TBLP_TOP)) return false;
		Element rb = regionBody(tbl);
		if (rb == null || !(rb.getParentNode() instanceof Element)) return false;
		double bodyTop = lengthPt(((Element) rb.getParentNode()).getAttribute("margin-top"))
				+ lengthPt(rb.getAttribute("margin-top"));
		/* A header the renderer measures moves the body's top to the header's foot where that is lower (Word's
		 * rule: max(top margin, header distance + header height)).  Bench convert_1000 e11fc429b2: a 17.09pt
		 * header line at 36pt, a 36pt top margin, a table at tblpY 99.25pt opening the page; the gap was taken
		 * from the stated top, 17.1pt too much, and the page 16.9pt low.  @since 17.3.9 */
		double headerFoot = measuredHeaderFootPt(tbl, rb);
		if (headerFoot > bodyTop) bodyTop = headerFoot;
		// where the flow is when it reaches the table: the body's top, below the empty
		// paragraphs before it on its page; a page break's own paragraph takes no line on the
		// new page (mergePageBreakParagraphs folds it into what follows)
		double flowY = bodyTop;
		Element breakBlock = null;
		if (!"page".equals(tbl.getAttribute("break-before"))) {
			for (Node n = tbl.getPreviousSibling(); n != null; n = n.getPreviousSibling()) {
				if (!(n instanceof Element)) continue;
				Element el = (Element) n;
				if (takesNoSpace(el)) continue;
				if ("page".equals(el.getAttribute("break-after"))) break;
				if (!isFo(el, "block") || !blankBlock(el)) return false;
				if ("page".equals(el.getAttribute("break-before"))) {
					if (flowY == bodyTop) breakBlock = el;
					break;
				}
				flowY += blockHeightPt(el);
			}
		}
		double gap = lengthPt(tbl.getAttribute(HINT_TBLP_TOP)) - flowY;
		/* A table starting above the body top whose foot may be above it too: Word starts the
		 * text at the body top (probe case 5, a two-row table at the page's top edge), which is
		 * what the positioned container gives, and FOP has no "at least" for the in-flow form
		 * (it ignores block-progression-dimension.minimum on the wrapper: case 5's text began
		 * at 27.2 against Word's 74.6).  So the table goes in the flow only where it surely
		 * reaches below the body top. */
		if (gap < 0 && tableHeightAtLeastPt(tbl) <= -gap) return false;
		if (breakBlock != null) {
			// the page break's own paragraph takes no line on the new page: it is folded into
			// what follows it (mergePageBreakParagraphs), which is no longer the table once a
			// spacer or the empties go before it, so the break moves to what then opens the page
			Node before = breakBlock.getPreviousSibling();
			parent.removeChild(breakBlock);
			if (gap >= 0) {
				tbl.setAttribute(HINT_TBLP_INFLOW_Y, pt(gap));
				inFlowOffset(doc, tbl);
			}
			Node first = before == null ? parent.getFirstChild() : before.getNextSibling();
			while (first != null && !(first instanceof Element)) first = first.getNextSibling();
			if (first != null) ((Element) first).setAttribute("break-before", "page");
			if (gap >= 0) return true;
		} else if (gap >= 0) {
			tbl.setAttribute(HINT_TBLP_INFLOW_Y, pt(gap));
			inFlowOffset(doc, tbl);
		}
		if (gap < 0) {
			Element wrapper = doc.createElementNS(FO_NS, "fo:block-container");
			wrapper.setAttribute("margin-top", pt(gap));
			wrapper.setAttribute("block-progression-dimension.minimum", pt(-gap));
			wrapper.setAttribute("start-indent", "0pt");
			wrapper.setAttribute("end-indent", "0pt");
			if (tbl.hasAttribute("break-before")) {
				wrapper.setAttribute("break-before", tbl.getAttribute("break-before"));
				tbl.removeAttribute("break-before");
			}
			parent.insertBefore(wrapper, tbl);
			wrapper.appendChild(tbl);
		}
		if (log.isDebugEnabled()) {
			log.debug("Page-anchored table opening its page laid in the flow, " + gap + "pt from where the flow is");
		}
		return true;
	}

	/**
	 * Where a header the renderer measures ({@code fox:extent="measured"} on the page master's region-before) ends,
	 * from the page's top: the master's margin-top (the header distance) plus the header's height, estimated as the
	 * sum of its paragraphs' line boxes and spacing.  Only for a header of plain paragraphs, one line each so far as
	 * the FO says (zero-height and absolutely positioned containers take no room); -1 for any other, or where the
	 * region is not measured.  @since 17.3.9
	 */
	private static double measuredHeaderFootPt(Element el, Element rb) {
		if (!(rb.getParentNode() instanceof Element)) return -1;
		Element spm = (Element) rb.getParentNode();
		Element before = firstChildElement(spm, "region-before");
		if (before == null || !"measured".equals(before.getAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "extent"))) return -1;
		String name = before.getAttribute("region-name");
		Element sequence = null;
		for (Node n = el; n instanceof Element; n = n.getParentNode()) {
			if (isFo((Element) n, "page-sequence")) { sequence = (Element) n; break; }
		}
		if (sequence == null || name.isEmpty()) return -1;
		Element header = null;
		for (Node n = sequence.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && isFo((Element) n, "static-content") && name.equals(((Element) n).getAttribute("flow-name"))) {
				header = (Element) n;
			}
		}
		if (header == null) return -1;
		double h = 0;
		for (Node n = header.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element b = (Element) n;
			if (!isFo(b, "block")) return -1;
			for (Node c = b.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (!(c instanceof Element)) continue;
				Element ce = (Element) c;
				if (isFo(ce, "block-container") && (lengthPt(ce.getAttribute("height")) == 0 && ce.hasAttribute("height")
						|| "absolute".equals(ce.getAttribute("absolute-position")))) continue;
				if (isFo(ce, "inline") || isFo(ce, "page-number") || isFo(ce, "basic-link") || isFo(ce, "leader")) continue;
				return -1;
			}
			double bh = blockHeightPt(b);
			if (bh <= 0) return -1;
			h += bh;
		}
		return h <= 0 ? -1 : lengthPt(spm.getAttribute("margin-top")) + h;
	}

	/** The property that keeps a tall page- or margin-anchored table where it stands in the flow ({@value}=false), as
	 *  before 17.3.9, rather than at its position on the next page ({@link #tallToTheNextPage}). */
	public static final String TALL_TO_NEXT_PAGE = "docx4j.convert.out.fo.tables.tallToNextPage";

	/**
	 * A full-width page- or margin-anchored table that does not fit below its position on any page (a lower bound on
	 * its height runs past the page's foot from its {@code tblpY}) and does not open its page starts <b>on the next
	 * page, at its position</b>, in the flow, and runs on over the pages after (CR-032 phase 6).  Word measured on
	 * bridge round gold-w21 (10 December 2026):
	 * <ul>
	 * <li><b>float-page-above-flow-tall:</b> 25 paragraphs, then a 60-row table at {@code tblpY} 72pt. Word leaves
	 *   the paragraphs on page 1, starts the table on page 2 at 76 (its first row) and runs it to page 4, with the text
	 *   after it right below its end. docx4j left it in the flow at page 1 y 421: 3 pages to Word's 4.</li>
	 * <li><b>float-page-chain4-apart:</b> the third of four page-anchored tables at {@code tblpY} 114pt is 60 rows.
	 *   Word starts it on page 2 at 117, where docx4j stacked it under the first on page 1.</li>
	 * </ul>
	 * <p>Only where the flow has surely passed the table's position on its page ({@link #flowSurelyPast}): where it has
	 * not, Word draws the table there and splits it from there (probe table-floating-tall), which the flow does.</p>
	 * <p>The flow before the table ends its page there, and the page after starts with a spacer of the gap between the
	 * body's top and {@code tblpY}. Word leaves that gap empty: nothing that follows the table is laid in it, unlike an
	 * opener's ({@link #openerInTheFlow}). A position above the body's top starts the table at the body's top. A
	 * positioned container can't break across pages, which is why {@link #fitsBelowItsTop} had left such a table where
	 * it stood. A narrow table, a {@code tblpYSpec} frame and a table that opens its page are not this rule's.
	 * {@value #TALL_TO_NEXT_PAGE}=false keeps the table where it stands.</p>
	 *
	 * @return whether the table was moved to the next page
	 * @since 17.3.9
	 */
	private static boolean tallToTheNextPage(Document doc, Element tbl) {
		if (!org.docx4j.Docx4jProperties.getProperty(TALL_TO_NEXT_PAGE, true)) return false;
		Node parent = tbl.getParentNode();
		if (!(parent instanceof Element) || !isFo((Element) parent, "flow")) return false;
		if ("true".equals(tbl.getAttribute(HINT_TBLP_NARROW)) || !tbl.hasAttribute(HINT_TBLP_TOP)) return false;
		if (fitsBelowItsTop(tbl)) return false;
		Element rb = regionBody(tbl);
		if (rb == null || !(rb.getParentNode() instanceof Element)) return false;
		double bodyTop = lengthPt(((Element) rb.getParentNode()).getAttribute("margin-top"))
				+ lengthPt(rb.getAttribute("margin-top"));
		double gap = lengthPt(tbl.getAttribute(HINT_TBLP_TOP)) - bodyTop;
		Element pm = (Element) rb.getParentNode();
		double bodyHeight = lengthPt(pm.getAttribute("page-height")) - lengthPt(pm.getAttribute("margin-top"))
				- lengthPt(pm.getAttribute("margin-bottom")) - lengthPt(rb.getAttribute("margin-top"))
				- lengthPt(rb.getAttribute("margin-bottom"));
		double lineWidth = lengthPt(pm.getAttribute("page-width")) - lengthPt(pm.getAttribute("margin-left"))
				- lengthPt(pm.getAttribute("margin-right")) - lengthPt(rb.getAttribute("margin-left"))
				- lengthPt(rb.getAttribute("margin-right"));
		if (!flowSurelyPast(tbl, gap, bodyHeight, lineWidth)) return false;
		Element first = tbl;
		if (gap > 0.05) {
			// the gap above it, exactly: a space-before would be discarded at the page's start
			Element spacer = doc.createElementNS(FO_NS, "fo:block-container");
			spacer.setAttribute("height", pt(gap));
			spacer.setAttribute("space-before", "0pt");
			spacer.setAttribute("space-after", "0pt");
			Element blank = doc.createElementNS(FO_NS, "fo:block");
			blank.setAttribute("font-size", "0.1pt");
			blank.setAttribute("line-height", "0pt");
			spacer.appendChild(blank);
			parent.insertBefore(spacer, tbl);
			first = spacer;
		}
		tbl.removeAttribute("break-before");
		first.setAttribute("break-before", "page");
		if (log.isDebugEnabled()) {
			log.debug("Page-anchored table too tall for its page laid in the flow from the next page, " + gap + "pt down");
		}
		return true;
	}

	/**
	 * Whether the flow has surely passed a table's {@code tblpY} on its page when it reaches the table: the condition
	 * on {@link #tallToTheNextPage}.  Where the flow has not reached it, Word draws the table at its position on the
	 * anchor's page and splits it from there (probe table-floating-tall: a page break, one paragraph, a 40-row table at
	 * {@code tblpY} 360pt, Word's 7 pages; moved to the next page, 8).
	 * <ul>
	 * <li>At or above the body's top any content before the table on its page has passed it, and with none the page
	 *   break costs nothing.</li>
	 * <li>Below it, the content back to where its page surely starts (a page break or the flow's start) must take more
	 *   than the gap at the least (a line a paragraph, a list item's paragraphs as a paragraph's (since 17.3.9), an
	 *   in-flow table's {@link #tableHeightAtLeastPt}, nothing for a positioned container) and, by a generous estimate
	 *   (its text's lines at 0.6em a character), well under a page.
	 *   A lower bound alone isn't enough: ndb 61e3967518 (cc4c55c6f1) has a page of text whose last, empty paragraph
	 *   spills onto the next page, where the flow is above the table's 77pt and Word draws the table there.</li>
	 * </ul>
	 */
	private static boolean flowSurelyPast(Element tbl, double gap, double bodyHeight, double lineWidth) {
		if (gap <= 1) return true;
		double least = 0, likely = 0;
		for (Node n = tbl.getPreviousSibling(); n != null; n = n.getPreviousSibling()) {
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if ("page".equals(el.getAttribute("break-after"))) break; // the page starts after it
			if (takesNoSpace(el)) continue;
			if (isFo(el, "table")) {
				double h = tableHeightAtLeastPt(el);
				least += h;
				likely += 2 * h;
			} else if (isFo(el, "block-container") && lengthPt(el.getAttribute("height")) > 0) {
				least += lengthPt(el.getAttribute("height"));
				likely += lengthPt(el.getAttribute("height"));
			} else if (isFo(el, "block")) {
				least += blockHeightPt(el);
				likely += likelyBlockHeightPt(el, lineWidth);
			} else if (isFo(el, "list-block")) {
				// each item's paragraphs, as the flow's own (29379c07bf's 2773a: a list on the walk back declined
				// the rule, and its tall table stayed in the flow where Word starts it on the next page)
				double indent = lengthPt(el.getAttribute("provisional-distance-between-starts"));
				for (Element item : descendants(el, "list-item")) {
					Element body = firstChildElement(item, "list-item-body");
					if (body == null) continue;
					for (Element b : descendants(body, "block")) {
						if (firstChildElement(b, "block") != null) continue; // its own blocks are counted
						least += blockHeightPt(b);
						likely += likelyBlockHeightPt(b, lineWidth - indent);
					}
				}
			} else {
				return false; // something else not estimated
			}
			if (likely >= FLOW_PAST_PAGE_SHARE * bodyHeight) return false;
			if ("page".equals(el.getAttribute("break-before"))) break; // it starts a page
		}
		return least > gap && likely < FLOW_PAST_PAGE_SHARE * bodyHeight;
	}

	/** The share of the body that the content before a tall page-anchored table may take by the generous estimate and
	 *  still be surely on the table's page ({@link #flowSurelyPast}). */
	private static final double FLOW_PAST_PAGE_SHARE = 0.8;

	/** A generous estimate of a paragraph's height: its text's lines at 0.6em a character across the line width, at
	 *  its pitch, plus its spaces. */
	private static double likelyBlockHeightPt(Element b, double lineWidth) {
		double size = lengthPt(b.getAttribute("font-size"));
		if (size <= 0) size = 11;
		int chars = b.getTextContent() == null ? 0 : b.getTextContent().trim().length();
		int lines = lineWidth <= 0 ? 1 : Math.max(1, (int) Math.ceil(chars * 0.6 * size / lineWidth));
		double pitch = linePitchPt(b);
		if (pitch <= 0) pitch = 1.2 * size;
		return lines * pitch + lengthPt(b.getAttribute("space-before")) + lengthPt(b.getAttribute("space-after"));
	}

	/** Whether a table placed at its tblpY surely ends on its page: a positioned container
	 *  does not break across pages, so a table that runs off the page lost its later rows
	 *  positioned (probe table-floating-tall's page-anchored table: 7 pages to 5), where in
	 *  the flow it continues on the next page as Word's does.  The page's foot, not the
	 *  body's: Word draws a page-anchored table that runs into the bottom margin whole where
	 *  it is (6603's footer table, at 751pt of an 841.9pt page whose body ends at 771pt).
	 *  @since 17.3.3 */
	private static boolean fitsBelowItsTop(Element tbl) {
		Element rb = regionBody(tbl);
		if (rb == null || !(rb.getParentNode() instanceof Element)) return true;
		double pageFoot = lengthPt(((Element) rb.getParentNode()).getAttribute("page-height"));
		return lengthPt(tbl.getAttribute(HINT_TBLP_TOP)) + tableContentAtLeastPt(tbl) <= pageFoot;
	}

	/** A lower bound on a table's height before layout: each row at its stated height, or a
	 *  line for each paragraph of its tallest cell where that is more.  The tests that read it
	 *  (a float's room, an earlier float's band, the flow before a table) were set on this
	 *  measure; whether a page-anchored table fits below its position reads
	 *  {@link #tableContentAtLeastPt}.  @since 17.3.3 */
	private static double tableHeightAtLeastPt(Element tbl) {
		double h = 0;
		for (Element row : descendants(tbl, "table-row")) {
			if (ancestorTable(row) != tbl) continue;
			double rowH = lengthPt(row.getAttribute("height"));
			if (rowH <= 0) rowH = lengthPt(row.getAttribute("block-progression-dimension.minimum"));
			for (Node c = row.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (!(c instanceof Element) || !isFo((Element) c, "table-cell")) continue;
				double cellH = 0;
				for (Element b : childBlocks((Element) c)) cellH += Math.max(linePitchPt(b), 0);
				rowH = Math.max(rowH, cellH);
			}
			h += rowH;
		}
		return h;
	}

	/**
	 * A lower bound on a table's height before layout that counts what its cells hold: each row at its stated
	 * height, or its tallest cell's content ({@link #contentLeastPt}, at the cell's width as {@link #cellMeasures}
	 * finds it) where that is more; a cell merged down several rows makes those rows together at least as tall as its
	 * content (charged to its first row alone, it counted twice: real2's 8362).  Read by
	 * {@link #fitsBelowItsTop} only.  The other tests keep {@link #tableHeightAtLeastPt}: on this one, real2's
	 * 6705 lost its second float (gate x665: its first table, 33 full-width rows, 641pt at the least, put the second table's
	 * anchor 292pt on "beside" it in {@link #earlierFloatBeside}, though nothing can be beside a full-width float).
	 *
	 * @since 17.3.9
	 */
	private static double tableContentAtLeastPt(Element tbl) {
		java.util.Map<Element, Double> measures = cellMeasures(tbl);
		List<Element> rows = new ArrayList<Element>();
		for (Element row : descendants(tbl, "table-row")) {
			if (ancestorTable(row) == tbl) rows.add(row);
		}
		double[] heights = new double[rows.size()];
		// a cell merged down several rows: its content against the rows it spans together, after the rows
		List<Object[]> merged = new ArrayList<Object[]>();
		for (int i = 0; i < rows.size(); i++) {
			Element row = rows.get(i);
			double rowH = lengthPt(row.getAttribute("height"));
			if (rowH <= 0) rowH = lengthPt(row.getAttribute("block-progression-dimension.minimum"));
			for (Node c = row.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (!(c instanceof Element) || !isFo((Element) c, "table-cell")) continue;
				Element cell = (Element) c;
				Double measure = measures.get(cell);
				double content = contentLeastPt(cell, measure == null ? 0 : measure);
				int down = rowsSpanned(cell);
				if (down > 1) merged.add(new Object[] { i, Math.min(i + down, rows.size()) - 1, content });
				else rowH = Math.max(rowH, content);
			}
			heights[i] = rowH;
		}
		for (Object[] m : merged) {
			int first = (Integer) m[0], last = (Integer) m[1];
			double sum = 0;
			for (int i = first; i <= last; i++) sum += heights[i];
			double content = (Double) m[2];
			if (content > sum) heights[last] += content - sum;
		}
		double h = 0;
		for (double x : heights) h += x;
		return h;
	}

	/** How many rows a cell spans down ({@code number-rows-spanned}), at least one. */
	private static int rowsSpanned(Element cell) {
		String v = cell.getAttribute("number-rows-spanned").trim();
		if (v.isEmpty()) return 1;
		try {
			return Math.max(1, Integer.parseInt(v));
		} catch (NumberFormatException e) {
			return 1;
		}
	}

	/**
	 * Each cell's content width in this table (not a nested one's): the fo:table-column widths its grid slots cover,
	 * less its own padding, its slots found as the rows lay them, a cell merged down from a row above holding its
	 * columns in the rows it spans (FO writes no cell there, so counting the cells before it in its row, as
	 * {@link #cellContentWidthPt} does, puts a cell beside such a merge in the wrong column: in real2's 8362 a 1.7pt
	 * sliver, every word a line).  A cell's own {@code column-number} is followed where it states one.
	 */
	private static java.util.Map<Element, Double> cellMeasures(Element tbl) {
		java.util.Map<Element, Double> out = new java.util.HashMap<Element, Double>();
		List<Double> columns = new ArrayList<Double>();
		for (Node n = tbl.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element) || !isFo((Element) n, "table-column")) continue;
			int repeat = 1;
			try {
				String r = ((Element) n).getAttribute("number-columns-repeated").trim();
				if (!r.isEmpty()) repeat = Math.max(1, Integer.parseInt(r));
			} catch (NumberFormatException e) {
				repeat = 1;
			}
			for (int k = 0; k < repeat; k++) columns.add(lengthPt(((Element) n).getAttribute("column-width")));
		}
		if (columns.isEmpty()) return out;
		for (Node g = tbl.getFirstChild(); g != null; g = g.getNextSibling()) {
			if (!(g instanceof Element)) continue;
			Element group = (Element) g;
			if (!isFo(group, "table-body") && !isFo(group, "table-header") && !isFo(group, "table-footer")) continue;
			int[] busy = new int[columns.size()];
			for (Node r = group.getFirstChild(); r != null; r = r.getNextSibling()) {
				if (!(r instanceof Element) || !isFo((Element) r, "table-row")) continue;
				int col = 0;
				for (Node c = r.getFirstChild(); c != null; c = c.getNextSibling()) {
					if (!(c instanceof Element) || !isFo((Element) c, "table-cell")) continue;
					Element cell = (Element) c;
					String number = cell.getAttribute("column-number").trim();
					if (!number.isEmpty()) {
						try {
							col = Math.max(0, Integer.parseInt(number) - 1);
						} catch (NumberFormatException e) {
							// as laid
						}
					}
					while (col < busy.length && busy[col] > 0) col++;
					int across = spanned(cell), down = rowsSpanned(cell);
					double w = 0;
					for (int k = col; k < col + across && k < columns.size(); k++) {
						w += columns.get(k);
						busy[k] = Math.max(busy[k], down);
					}
					out.put(cell, w - lengthPt(cell.getAttribute("padding-left")) - lengthPt(cell.getAttribute("padding-right")));
					col += across;
				}
				for (int k = 0; k < busy.length; k++) if (busy[k] > 0) busy[k]--;
			}
		}
		return out;
	}

	/** How much wider than its measure a paragraph is filled when its lines are counted for a lower bound
	 *  ({@link #contentLeastPt}): the fonts docx4j measures with may set a word a little wider than Word's. */
	private static final double LEAST_FILL_SLACK = 1.02;

	/**
	 * A lower bound on the height of what a cell (or a block, or a list item's body) holds, set across
	 * {@code measure}: each paragraph for as many lines as its words fill ({@link #filledLines}, filled
	 * {@value #LEAST_FILL_SLACK} times wide; a line where they can't be measured), at its pitch; a list's items
	 * by their bodies, at the list's indent; a nested table at its own least; and between two of these the larger of
	 * the space after the one and the space before the other (the first's space-before and the last's space-after
	 * not counted: FOP may discard them).
	 *
	 * <p>The lower bound {@link #fitsBelowItsTop} reads ({@link #tableContentAtLeastPt}) decides whether a page-anchored table goes to the next page
	 * ({@link #tallToTheNextPage}).  Counting a line for each paragraph, list items not at all, let ndb ec4df76243's
	 * split table (three rows of a weekly plan, their cells bulleted lists and wrapping paragraphs) measure 392pt
	 * where Word's is about 610pt: it "fit" the 498pt below its 114pt, stayed positioned, and its band to the page's
	 * foot pushed the page's text and the three parts after it onto one page.  Counted as here, 606pt: the table
	 * starts the next page, as Word's does (CR-032 phase 6, step 3's diagnosis, 2026-12-11).</p>
	 *
	 * @since 17.3.9
	 */
	private static double contentLeastPt(Element container, double measure) {
		double h = 0, after = 0;
		boolean first = true;
		for (Node n = container.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			double content;
			if (isFo(e, "block")) {
				boolean nested = false;
				for (Node k = e.getFirstChild(); k != null && !nested; k = k.getNextSibling()) {
					nested = k instanceof Element && (isFo((Element) k, "block") || isFo((Element) k, "list-block")
							|| isFo((Element) k, "table"));
				}
				if (nested) {
					content = contentLeastPt(e, measure);
				} else {
					int lines = 1;
					String start = e.getAttribute("start-indent").trim();
					double avail = measure - (start.isEmpty() || start.indexOf('(') >= 0 ? 0 : lengthPt(start))
							- lengthPt(e.getAttribute("end-indent"));
					if (avail > 0) {
						int filled = filledLines(e, LEAST_FILL_SLACK * avail, lengthPt(e.getAttribute("text-indent")));
						if (filled > 1) lines = filled;
					}
					content = lines * Math.max(linePitchPt(e), 0);
				}
			} else if (isFo(e, "list-block")) {
				double indent = lengthPt(e.getAttribute("start-indent"))
						+ lengthPt(e.getAttribute("provisional-distance-between-starts"));
				content = 0;
				for (Node k = e.getFirstChild(); k != null; k = k.getNextSibling()) {
					if (!(k instanceof Element) || !isFo((Element) k, "list-item")) continue;
					Element body = firstChildElement((Element) k, "list-item-body");
					if (body != null) content += contentLeastPt(body, measure - indent);
				}
			} else if (isFo(e, "table")) {
				content = tableContentAtLeastPt(e);
			} else {
				continue;
			}
			if (!first) h += Math.max(lengthPt(e.getAttribute("space-before")), after);
			h += content;
			after = lengthPt(e.getAttribute("space-after"));
			first = false;
		}
		return h;
	}

	/** The share of the page body a floating table may take, at the least, and still float on
	 *  the renderer's wide-block rule ({@link #floatFloatingTable}).  @since 17.3.6 */
	private static final double FLOAT_MAX_PAGE_SHARE = 1.0;

	/** The one-row table of an earlier floating table whose band this table's anchor surely
	 *  falls in, or null: walking back from the table over blank paragraphs to the blank
	 *  paragraph that anchors a floated table, the anchor is beside that float where those
	 *  paragraphs, its own anchor included, take less than the float's offset and the least
	 *  its table can take.  Text on the way, or a float of another kind, ends the search.
	 *  @since 17.3.6 */
	private static Element earlierFloatBeside(Element tbl) {
		double distance = 0;
		for (Node n = tbl.getPreviousSibling(); n != null; n = n.getPreviousSibling()) {
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if (takesNoSpace(el)) continue;
			if (!isFo(el, "block") || !blankButFloats(el)) return null;
			distance += blockHeightPt(el);
			if (blankBlock(el)) continue;
			for (Node c = el.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (!(c instanceof Element) || !isFo((Element) c, "float")) continue;
				Element holder = firstChildElement((Element) c, "block");
				Element outer = holder == null ? null : firstChildElement(holder, "table");
				if (outer == null) continue;
				List<Element> inner = descendants(outer, "table");
				if (inner.isEmpty()) continue;
				double offset = lengthPt(((Element) c).getAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "float-offset"))
						+ lengthPt(holder.getAttribute("padding-top"));
				if (distance < offset + tableHeightAtLeastPt(inner.get(0))) return outer;
			}
			return null;
		}
		return null;
	}

	private static void anchorFloatingTable(Document doc, Element tbl) {
		Node parent = tbl.getParentNode();
		if (!(parent instanceof Element) || !isFo((Element) parent, "flow")) return;
		// on the fork's obstacles a table placed at its tblpY has the page's lines wrapped round
		// it wherever the flow is, so neither the decline nor the band applies (CR-032 phase 5)
		boolean obstacle = tbl.hasAttribute(HINT_TBLP_TOP) && obstaclesInTheLine() && fitsBelowItsTop(tbl);
		boolean reserve = !obstacle && !opensThePage(tbl);
		if (reserve && !reservesItsBand(tbl)) return;

		double left = lengthPt(tbl.getAttribute(HINT_TBLP_LEFT));
		double width = tableWidthPt(tbl);

		Element abs = doc.createElementNS(FO_NS, "fo:block-container");
		abs.setAttribute("absolute-position", "fixed");
		abs.setAttribute("left", pt(left));
		if (width > 0) abs.setAttribute("width", pt(width));
		abs.setAttribute("overflow", "visible");
		if (tbl.hasAttribute(HINT_TBLP_TOP)) {
			abs.setAttribute("top", pt(lengthPt(tbl.getAttribute(HINT_TBLP_TOP))));
		} else {
			String[] frame = tbl.getAttribute(HINT_TBLP_FRAME).trim().split("\\s+");
			abs.setAttribute("top", pt(lengthPt(frame[0])));
			if (frame.length > 1) abs.setAttribute("height", pt(lengthPt(frame[1])));
			String align = tbl.getAttribute(HINT_TBLP_ALIGN);
			if (align.length() > 0) abs.setAttribute("display-align", align);
		}

		// the wrapper resets the flow's indents for the container; it is left to size
		// itself (its only child is out of the flow, so it takes no space).  A wrapper
		// declared height="0pt" - which is what an anchored picture's takes - produces
		// no area, and FOP then drops a positioned container inside it whenever the
		// wrapper is the first thing in the flow and a page break follows: a cover page
		// built from one floating table came out blank.
		Element wrapper = doc.createElementNS(FO_NS, "fo:block-container");
		wrapper.setAttribute("overflow", "visible");
		wrapper.setAttribute("start-indent", "0pt");
		wrapper.setAttribute("end-indent", "0pt");
		if (tbl.hasAttribute("break-before")) { // the wrapper is in the flow, the table is not
			wrapper.setAttribute("break-before", tbl.getAttribute("break-before"));
			tbl.removeAttribute("break-before");
		}
		wrapper.appendChild(abs);

		if (obstacle) {
			String[] d = tbl.getAttribute(HINT_TBLP_DIST).trim().split("\\s+");
			wrapAround(abs, "square", "both", d.length == 4 ? lengthPt(d[0]) : 0, d.length == 4 ? lengthPt(d[1]) : 0,
					d.length == 4 ? lengthPt(d[2]) : 0, d.length == 4 ? lengthPt(d[3]) : 0);
		}
		parent.insertBefore(wrapper, tbl);
		if (reserve) {
			// the band the table occupies in the flow, so what follows is pushed down
			Element copy = (Element) tbl.cloneNode(true);
			for (String hint : TBLP_HINTS) copy.removeAttribute(hint);
			copy.removeAttribute("break-before");
			stripIds(copy);
			parent.insertBefore(hidden(copy), tbl);
		}
		parent.removeChild(tbl);
		tbl.setAttribute("start-indent", "0pt");
		tbl.setAttribute("end-indent", "0pt");
		abs.appendChild(tbl);
	}

	/**
	 * Whether a page- or margin-anchored floating table which content <em>precedes</em>
	 * is positioned at its anchor with its band reserved in the flow by an invisible copy
	 * (&#xa7;9.5's {@code w:wrap} trick: in a block with {@code visibility="hidden"}, which
	 * keeps the area's size and paints nothing, {@link #hidden}), rather than being left in the flow as
	 * 17.0.5 and b2-batch18 left it.
	 *
	 * <p>Reserving the band is right only where the flow has <b>not already passed</b>
	 * the table's anchor - there Word must put what follows below the table, which is
	 * what the reservation does.  Where the anchor is above the flow, Word draws the
	 * table over ground the flow has already covered and the reservation is pure error.
	 * The fixups cannot know where the flow has reached, and the measured cut is the
	 * anchor's own place on the page:</p>
	 * <ul>
	 * <li>a corpus letterhead whose table is anchored at {@code tblpY=15027} - 751.4pt
	 *     down an 841.9pt page, with 16 paragraphs before it and the letter's body after
	 *     it - goes from 0.645 to <b>0.839</b> of Word's lines;</li>
	 * <li>three anchored in the top quarter fall: 203.3pt of a 792pt page 0.933 to 0.853,
	 *     66.7pt of a 1190.7pt page 0.830 to 0.801, and 94.6pt of an 841.9pt page 0.839
	 *     to 0.833.</li>
	 * </ul>
	 * <p>So the band is reserved only for a table anchored in the <b>lower half</b> of
	 * the page.  A <b>narrow</b> table is left in the flow whatever its anchor: Word runs
	 * the text beside it, and reserving the whole band pushes down text Word keeps level
	 * (measured on the table-floating-anchor probe, whose page 6 has a narrow table beside
	 * the text - reserving its band cost the probe 0.84 -> 0.83 of Word's lines).</p>
	 *
	 * <p>{@code docx4j.convert.out.fo.tables.reserveBand=false} leaves every such table in
	 * the flow.</p>
	 *
	 * @since 17.1.0
	 */
	private static boolean reservesItsBand(Element tbl) {
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.tables.reserveBand", true)) {
			return false;
		}
		if ("true".equals(tbl.getAttribute(HINT_TBLP_NARROW))) return false;
		// a w:tblpYSpec gives the frame, not the table's top edge - the table's height is
		// not known before layout - so where its band falls is guesswork (measured: the
		// one corpus table with a tblpYSpec and content before it lost a line)
		if (!tbl.hasAttribute(HINT_TBLP_TOP)) return false;
		double top = lengthPt(tbl.getAttribute(HINT_TBLP_TOP));
		Element rb = regionBody(tbl);
		double pageHeight = rb != null && rb.getParentNode() instanceof Element
				? lengthPt(((Element) rb.getParentNode()).getAttribute("page-height")) : 0;
		return pageHeight > 0 && top > pageHeight / 2;
	}

	/**
	 * Whether this table is the first thing on its page: nothing but empty paragraphs and
	 * tables already taken out of the flow precedes it, back to a forced page break or to
	 * the start of the flow.
	 *
	 * <p>Word positions every page- or margin-anchored table at its anchor whatever
	 * precedes it, and flows the text around it - measured on the table-floating-anchor
	 * probe, where each such table follows a page break and Word puts the following
	 * paragraph at the top of the page (y=83.1) with the table below it (168.3 for
	 * {@code tblpY=3136}), while docx4j left the table in the flow at 108.9 and the
	 * paragraph under it at 192.4.  What cannot be reproduced is the wrapping: nothing
	 * flows beside an absolutely positioned container, so where the flow needs the band
	 * the table is drawn in, the two are drawn on top of each other.</p>
	 *
	 * <p>Hence the two cases in which the table is taken out of the flow: one which
	 * <b>opens its section</b> (the cover page, the letterhead), where the flow has
	 * nothing before it and Word starts the page with the frame in any case; and one
	 * which <b>opens a page</b> and is narrow enough for text to fit beside it, where
	 * Word puts the text that fits above the frame at the top of the page, as the flow
	 * does.  A full-width table which opens a page stays in the flow: Word can only put
	 * the following content below it, which is what the flow does anyway - measured on a
	 * corpus letter whose page-anchored full-width table ({@code tblpY=1891}, 97% of the
	 * column) has Word's next table below it at y=257.6, where positioning ours drew the
	 * two on top of each other and cost 0.08 of line parity.</p>
	 */
	private static boolean opensThePage(Element tbl) {
		boolean narrow = "true".equals(tbl.getAttribute(HINT_TBLP_NARROW));
		if ("page".equals(tbl.getAttribute("break-before"))) return narrow;
		for (Node n = tbl.getPreviousSibling(); n != null; n = n.getPreviousSibling()) {
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if (takesNoSpace(el)) continue;
			if (!isFo(el, "block") || !blankBlock(el)) return false;
			if ("page".equals(el.getAttribute("break-before"))
					|| "page".equals(el.getAttribute("break-after"))) {
				return narrow;
			}
		}
		return true; // it opens the section: the cover page, the letterhead
	}

	/** A container of <b>no height</b> holding nothing but absolutely positioned ones: a
	 *  floating table or a picture already taken out of the flow, which the page's own
	 *  layout ignores.
	 *
	 *  <p>The height is part of the test since 17.2.0, when {@link #bandWith} began
	 *  positioning the members of a band of side-by-side drawings: that container's
	 *  children are absolute too and it <em>does</em> reserve its height.  Every wrapper
	 *  written before then set {@code height="0pt"} whenever it took no space, so the
	 *  test is unchanged for all of them.</p> */
	private static boolean takesNoSpace(Element el) {
		if (!isFo(el, "block-container")) return false;
		if (lengthPt(el.getAttribute("height")) > 0) return false;
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			if (!isFo((Element) n, "block-container")
					|| !((Element) n).hasAttribute("absolute-position")) {
				return false;
			}
		}
		return true;
	}

	/** A block with nothing on its lines: an empty paragraph (which already carries the
	 *  preserved space of &#xa7;2.5) counts as nothing before the table. */
	/** A block that is blank but for the floats anchored in it.  Word lays such an empty
	 *  anchor in the gap above a floating table in the flow like any empty paragraph, and
	 *  its float with it: 13419's address table, anchored to the empty paragraph after its
	 *  full-width body table, is drawn at the page's top; left after that table because it
	 *  held the float, the anchor fell at the page's foot and the float past the body's
	 *  foot (gates b198-b201 on the fork's CR-023).  @since 17.3.2 */
	private static boolean blankButFloats(Element el) {
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) {
				if (isFo((Element) n, "float")) continue;
				if (!blankBlock((Element) n)) return false;
			} else if (n.getNodeType() == Node.TEXT_NODE && n.getNodeValue().trim().length() > 0) {
				return false;
			}
		}
		return true;
	}

	private static boolean blankBlock(Element el) {
		for (String name : new String[] { "external-graphic", "leader", "table", "page-number" }) {
			if (el.getElementsByTagNameNS(FO_NS, name).getLength() > 0) return false;
		}
		String text = el.getTextContent();
		return text == null || text.trim().length() == 0;
	}

	/**
	 * Whether an fo:block inside an fo:inline - how the visitor pathway emits a line break
	 * inside a run - comes after this element in document order.  That is the other half
	 * of the FOP float defect of Enterprise CR-001 &#xa7;6.6 item 36 (FOP-3348), which the
	 * float checks still decline.
	 */
	private static boolean blockInsideInlineAfter(Document doc, Element el) {
		return blockInsideInlineAfter(doc.getDocumentElement(), el, new boolean[1]);
	}

	private static boolean blockInsideInlineAfter(Element at, Element after, boolean[] seen) {
		if (at == after) seen[0] = true;
		else if (seen[0] && isFo(at, "block")) {
			Node parent = at.getParentNode();
			if (parent instanceof Element && isFo((Element) parent, "inline")) return true;
		}
		for (Node n = at.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && blockInsideInlineAfter((Element) n, after, seen)) return true;
		}
		return false;
	}

	private static Element cellFor(Element row, int index) {
		int i = 0;
		for (Node n = row.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && i++ == index) return (Element) n;
		}
		throw new IllegalStateException("no cell " + index);
	}

	/** The table's width: its own attribute, else the sum of its columns'. */
	private static double tableWidthPt(Element tbl) {
		double w = lengthPt(tbl.getAttribute("width"));
		if (w > 0) return w;
		double sum = 0;
		for (Node n = tbl.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && isFo((Element) n, "table-column")) {
				sum += lengthPt(((Element) n).getAttribute("column-width"));
			}
		}
		return sum;
	}

	// ------------------------------------------------------------ 0e. pictures FOP cannot paint

	/** A 1x1 fully transparent PNG as a data: URI; FOP resolves those. */
	private static final String TRANSPARENT_PNG = "data:image/png;base64,"
			+ "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

	/** The executable BinaryPartAbstractImage.convertToPNG uses; unset by default. */
	private static final String CONVERTER_PROPERTY =
			"docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage.ImageMagickExecutable";

	/** Pixels per inch the converter rasterises a metafile at. */
	private static final String CONVERTER_DENSITY_PROPERTY = "docx4j.convert.out.fo.pictures.convertDensity";

	/**
	 * Word draws every picture; FOP paints only the formats it has a loader for.  A
	 * picture it cannot paint is not just missing: FOP drops the viewport with it, so
	 * the space Word gives the picture collapses and everything below moves up.
	 *
	 * <p>The formats docx4j's dependencies cover are PNG, JPEG (baseline, progressive and
	 * CMYK alike), GIF, BMP, TIFF, EPS, SVG and WMF (that last through Batik).  EMF has a
	 * preloader but no loader, so FOP scales the viewport to the metafile's own aspect
	 * ratio and paints nothing; bytes that are no image at all (Word stores the server's
	 * 404 page when a linked picture cannot be fetched) have neither, and collapse.</p>
	 *
	 * <p>Each such picture is pointed at a transparent 1x1 PNG and scaled non-uniformly,
	 * which reserves exactly the extent the document declares - what Word's layout needs -
	 * and one line is logged for the document rather than an error per picture.  If
	 * {@value #CONVERTER_PROPERTY} names an ImageMagick/GraphicsMagick executable, a
	 * metafile is converted to PNG and painted instead.</p>
	 *
	 * @since 17.1.0
	 */
	/**
	 * A paragraph which begins with a <b>block-level child</b> - the wrapper an anchored
	 * picture, a text box or a floating table is put in - loses its first-line indent:
	 * FOP puts the inline content which follows into an anonymous block, which starts at
	 * the block's start-indent whatever {@code text-indent} says.
	 *
	 * <p>Measured on a corpus document whose "Dear Sir," paragraph is
	 * {@code <w:ind w:left="60" w:firstLine="360"/>} (3pt + 18pt) and begins with a
	 * {@code w:pict}: our FO carries both properties, Word draws the text at x=21.1 and we
	 * drew it at x=3.0.  The indent is therefore reserved by an {@code fo:leader} of
	 * exactly its width - which is what a leading tab and leading whitespace already are
	 * (&#xa7;4.4, &#xa7;4.5) - put at the head of the inline content, and the property is
	 * taken off the block so the following lines are not indented too.</p>
	 *
	 * <p>A hanging indent (a negative text-indent) has nothing to reserve; it is
	 * {@link #hangingIndentAfterLeadingBlock}'s.</p>
	 *
	 * @since 17.1.0
	 */
	static void firstLineIndentAfterLeadingBlock(Document doc) {
		if (FopCapabilities.has(FopCapabilities.Capability.FIRST_LINE_INDENT_AFTER_BLOCK)) return; // the renderer indents it
		for (Element block : elements(doc, "block")) {
			if (!block.hasAttribute(HINT_PSTYLE)) continue;
			double indent = lengthPt(block.getAttribute("text-indent"));
			if (indent <= 0) continue;
			Node at = block.getFirstChild();
			boolean leading = false;
			while (at instanceof Element && isBlockLevel((Element) at)) {
				leading = true;
				at = at.getNextSibling();
			}
			if (!leading || at == null) continue;
			block.removeAttribute("text-indent");
			Element leader = doc.createElementNS(FO_NS, "fo:leader");
			leader.setAttribute("leader-pattern", "space");
			leader.setAttribute("leader-length", pt(indent));
			block.insertBefore(leader, at);
		}
	}

	/**
	 * A paragraph with a hanging indent which begins with an anchored object's wrapper
	 * loses the hang as {@link #firstLineIndentAfterLeadingBlock} describes: FOP applies
	 * {@code text-indent} to the block's first line only where the inline content is the
	 * block's first child, so the first line starts at the start-indent, where Word starts
	 * it at the start-indent plus the (negative) indent.  Measured on corpus document 4083
	 * (Enterprise CR-001 &#xa7;6.6 item 53): its question headings, {@code w:ind} left 426
	 * hanging 426, each anchor a VML text box (a check mark), and Word draws "B.6" and "B.7"
	 * at x 42.5 where docx4j drew them at 63.8, B.7's question wrapping a line.  A leader
	 * cannot be negative, so the content after the wrappers goes into a nested block which
	 * states the indent (its first line is then a block's first line again) and carries the
	 * Word layout extension's line attributes, which are not inherited: without the tab
	 * stops the heading's tabs closed up.  On 4083's FO, all 48 such headings at Word's x.
	 *
	 * <p>Only the wrappers the anchoring passes put at a paragraph's start count: a
	 * block-container or a float.  Late among the passes: those before it read a
	 * paragraph's inline content as its block's own children.  Not done on a renderer
	 * with first-line-indent-after-block (fork CR-035), which indents the first line
	 * itself, nor is {@link #firstLineIndentAfterLeadingBlock}'s leader.</p>
	 *
	 * @since 17.3.6
	 */
	static void hangingIndentAfterLeadingBlock(Document doc) {
		if (FopCapabilities.has(FopCapabilities.Capability.FIRST_LINE_INDENT_AFTER_BLOCK)) return; // the renderer indents it
		String ns = extensionNamespace();
		for (Element block : elements(doc, "block")) {
			if (!block.hasAttribute(HINT_PSTYLE)) continue;
			String indent = block.getAttribute("text-indent");
			if (lengthPt(indent) >= 0) continue;
			Node at = block.getFirstChild();
			boolean leading = false;
			while (at != null && (!(at instanceof Element) ? at.getTextContent().trim().isEmpty()
					: isFo((Element) at, "block-container") || isFo((Element) at, "float"))) {
				if (at instanceof Element) leading = true;
				at = at.getNextSibling();
			}
			if (!leading || at == null) continue;
			Element inner = doc.createElementNS(FO_NS, "fo:block");
			inner.setAttribute("text-indent", indent);
			org.w3c.dom.NamedNodeMap attrs = block.getAttributes();
			for (int i = 0; i < attrs.getLength(); i++) {
				org.w3c.dom.Attr a = (org.w3c.dom.Attr) attrs.item(i);
				if (ns != null && ns.equals(a.getNamespaceURI())) {
					inner.setAttributeNS(ns, a.getName(), a.getValue());
				}
			}
			while (at != null) {
				Node next = at.getNextSibling();
				inner.appendChild(at); // moves it
				at = next;
			}
			block.appendChild(inner);
		}
	}

	/**
	 * An anchored object's content does not take its anchor paragraph's first-line indent:
	 * text-indent is an inherited property, so the blocks inside a paragraph's
	 * block-container or float child (an anchored picture's, a text box's, a floating
	 * table's) would indent their own first lines by it.  Seen on gate b331 (the fork's
	 * first-line-indent-after-block, with which the paragraph keeps a first-line indent
	 * that {@link #firstLineIndentAfterLeadingBlock} used to take off): corpus document
	 * 4083's floating table, anchored in a paragraph indented 36pt, overflowed a blank
	 * cell's line by 25.2pt, and 6625's zero-width picture container its line by 1.7pt.
	 * A hanging indent (kept on the block by {@link #hangingIndentAfterLeadingBlock}) was
	 * inherited the same way, as a negative indent.  A text box resets its own
	 * ({@code resetTextBox}).  Each such child states text-indent 0pt.
	 *
	 * @since 17.3.6
	 */
	/** A box's or a floating table's text is its own, in black and upright where it says
	 *  nothing, but FO inherits the colour, weight and slant of the paragraph it is anchored in.
	 *  Corpus document 4083: the check marks in its question headings' boxes, and the option
	 *  tables floated there, came out in the heading's bold crimson.  @since 17.3.6 */
	private static void takesNoRunFormatting(Element anchored) {
		if (!anchored.hasAttribute("color")) anchored.setAttribute("color", "#000000");
		if (!anchored.hasAttribute("font-weight")) anchored.setAttribute("font-weight", "normal");
		if (!anchored.hasAttribute("font-style")) anchored.setAttribute("font-style", "normal");
	}

	/** {@link #takesNoRunFormatting} for floats and positioned containers.  @since 17.3.6 */
	static void anchoredContentTakesNoRunFormatting(Document doc) {
		for (Element el : elements(doc, "float")) takesNoRunFormatting(el);
		for (Element el : elements(doc, "block-container")) {
			if (!el.hasAttribute("absolute-position")) continue;
			takesNoRunFormatting(el);
			/* A box's text starts at the box's top, but display-align is inherited, and a
			 * box in a cell of w:vAlign bottom took the cell's "after": its text sat at the
			 * box's foot, so the taller the box the lower.  Corpus document 4083's marks in
			 * its "you" and "your partner" heads, cells of w:vAlign bottom: Word's X stands
			 * 5.1pt below the head's baseline plus margin-top whatever the box's height,
			 * docx4j's 5.9, 6.35 and 8.2 in boxes 25.7, 26.15 and 28.05pt high.
			 * A floating table's container gets its own from HINT_TBLP_ALIGN. */
			if (!el.hasAttribute("display-align")) el.setAttribute("display-align", "before");
		}
	}

	static void anchoredContentTakesNoTextIndent(Document doc) {
		for (Element block : elements(doc, "block")) {
			if (!block.hasAttribute(HINT_PSTYLE)) continue;
			if (lengthPt(block.getAttribute("text-indent")) == 0) continue;
			for (Node n = block.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (!(n instanceof Element)) continue;
				Element child = (Element) n;
				if ((isFo(child, "block-container") || isFo(child, "float")) && !child.hasAttribute("text-indent")) {
					child.setAttribute("text-indent", "0pt");
				}
			}
		}
	}

	/**
	 * A borders container (or a content control's block) has no text of its own, but is
	 * built from its first paragraph's properties, text-indent among them, and whatever it
	 * holds inherits that.  Its paragraphs state their own (w:ind), so one that states none
	 * has none, and so the first one's reached it wrongly.  Three things went wrong with
	 * that: a later paragraph in the box took the first's first-line indent (the box does not
	 * divide at one: probe pbdr-group), and two on corpus document 4083, whose question
	 * headings (w:ind left 454 hanging 454) each sit in a container with a text-anchored
	 * floating table there before them:
	 * <ul>
	 * <li>FOP lays a line holding only an fo:float out as a line where its block has a
	 * text-indent (as none where it has none), so the container gained a 13pt line above
	 * its first paragraph: B.2 and B.6 13pt below Word's;</li>
	 * <li>the float's table inherited the hang, so each of its cells' first lines started
	 * 22.7pt left of Word's ("single" at x 65.1, Word's 88.6).</li>
	 * </ul>
	 * So the container's text-indent goes.  A shading container's indents are reset for the
	 * same reason ({@code XsltFOFunctions}); a borders container keeps its start-indent, which
	 * places the box.  Measured on b335's FO through RenderFo: B.2 at Word's 169.7, B.6 at its
	 * place after B.5.
	 *
	 * @since 17.3.6
	 */
	static void containersTakeNoTextIndent(Document doc) {
		for (Element block : elements(doc, "block")) {
			if (block.hasAttribute(HINT_PSTYLE) || !block.hasAttribute("text-indent")) continue;
			if (lengthPt(block.getAttribute("text-indent")) == 0) continue;
			boolean paragraphs = false;
			for (Node n = block.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (n instanceof Element && (((Element) n).hasAttribute(HINT_PSTYLE) || isFo((Element) n, "list-block"))) {
					paragraphs = true;
					break;
				}
			}
			if (paragraphs) block.removeAttribute("text-indent");
		}
	}

	/** Whether this element is one FOP lays out as a block, so that the inline content
	 *  after it becomes an anonymous block of its own.  @since 17.1.0 */
	private static boolean isBlockLevel(Element el) {
		return isFo(el, "block") || isFo(el, "block-container") || isFo(el, "float")
				|| isFo(el, "table") || isFo(el, "list-block");
	}

	static void reserveUnpaintablePictures(Document doc) {
		java.util.Map<String, String> converted = new java.util.HashMap<String, String>();
		java.util.Map<String, Integer> reserved = new java.util.TreeMap<String, Integer>();
		for (Element g : elements(doc, "external-graphic")) {
			String src = g.getAttribute("src");
			if (src == null || !src.startsWith("file:")) continue; // data:/cid: are handler output
			File f = fileOf(src);
			if (f == null || !f.isFile()) continue;
			String format = sniff(f);
			if (format == null) continue; // FOP can paint it

			String png = converted.containsKey(src) ? converted.get(src) : convertToPng(f);
			converted.put(src, png);
			if (png != null) {
				g.setAttribute("src", png);
				continue;
			}
			g.setAttribute("src", TRANSPARENT_PNG);
			if (g.hasAttribute("content-width") && g.hasAttribute("content-height")) {
				g.setAttribute("scaling", "non-uniform"); // a 1x1 image would otherwise go square
			}
			Integer n = reserved.get(format);
			reserved.put(format, n == null ? 1 : n + 1);
		}
		if (!reserved.isEmpty()) {
			int total = 0;
			for (Integer n : reserved.values()) total += n;
			log.warn("FOP cannot paint " + total + " picture(s) in this document " + reserved
					+ "; their space is reserved but they are not drawn.  Set " + CONVERTER_PROPERTY
					+ " to convert them with ImageMagick/GraphicsMagick and draw them.");
		}
	}

	private static File fileOf(String src) {
		try {
			return new File(new java.net.URI(src));
		} catch (Exception e) {
			log.debug("Not a file URI: " + src);
			return null;
		}
	}

	/**
	 * @return null if FOP can paint the file, otherwise the format's name (for the log).
	 */
	private static String sniff(File f) {
		byte[] b = new byte[64];
		int n;
		try (java.io.InputStream is = new java.io.FileInputStream(f)) {
			n = is.readNBytes(b, 0, b.length);
		} catch (java.io.IOException e) {
			return "unreadable";
		}
		if (n >= 8 && b[0] == (byte) 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return null;
		if (n >= 3 && b[0] == (byte) 0xFF && b[1] == (byte) 0xD8 && b[2] == (byte) 0xFF) return null;
		if (n >= 4 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8') return null;
		if (n >= 2 && b[0] == 'B' && b[1] == 'M') return null;
		if (n >= 4 && ((b[0] == 'I' && b[1] == 'I' && b[2] == 42 && b[3] == 0)
				|| (b[0] == 'M' && b[1] == 'M' && b[2] == 0 && b[3] == 42))) return null; // TIFF
		if (n >= 4 && b[0] == '%' && b[1] == '!' && b[2] == 'P' && b[3] == 'S') return null; // EPS
		if (n >= 4 && b[0] == (byte) 0xC5 && b[1] == (byte) 0xD0 && b[2] == (byte) 0xD3
				&& b[3] == (byte) 0xC6) return null; // DOS EPS
		// WMF: Batik's loader, which FOP uses when it is on the classpath
		if (n >= 4 && b[0] == (byte) 0xD7 && b[1] == (byte) 0xCD && b[2] == (byte) 0xC6
				&& b[3] == (byte) 0x9A) return null;
		if (n >= 4 && b[0] == 1 && b[1] == 0 && b[2] == 9 && b[3] == 0) return null;
		int from = (n >= 3 && b[0] == (byte) 0xEF && b[1] == (byte) 0xBB && b[2] == (byte) 0xBF) ? 3 : 0;
		String head = new String(b, from, Math.max(0, n - from),
				java.nio.charset.StandardCharsets.ISO_8859_1).trim();
		if (head.startsWith("<?xml") || head.startsWith("<svg")) return null;
		if (n >= 44 && b[40] == ' ' && b[41] == 'E' && b[42] == 'M' && b[43] == 'F') return "EMF";
		if (head.regionMatches(true, 0, "<!doctype html", 0, 14) || head.regionMatches(true, 0, "<html", 0, 5)) {
			return "not an image (HTML)";
		}
		if (n == 0) return "empty";
		return "unrecognised";
	}

	/**
	 * @return the URI of a PNG the picture was converted to, or null if no converter is
	 *         configured or it could not do it.
	 */
	private static String convertToPng(File f) {
		String exe = org.docx4j.Docx4jProperties.getProperty(CONVERTER_PROPERTY);
		if (exe == null || exe.trim().length() == 0) return null;
		String density = org.docx4j.Docx4jProperties.getProperty(CONVERTER_DENSITY_PROPERTY, "300");
		File png = new File(f.getPath() + ".docx4j.png");
		try {
			if (!png.isFile() || png.length() == 0) {
				Process p = new ProcessBuilder(exe.trim(), "-density", density, "-units", "PixelsPerInch",
						f.getPath(), png.getPath()).redirectErrorStream(true).start();
				p.getInputStream().readAllBytes(); // don't let the pipe fill
				if (!p.waitFor(60, java.util.concurrent.TimeUnit.SECONDS)) {
					p.destroyForcibly();
					return null;
				}
			}
			if (png.isFile() && png.length() > 0 && sniff(png) == null) {
				return png.toURI().toURL().toString();
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (Exception e) {
			log.warn("Could not convert " + f.getName() + " with " + exe + ": " + e.getMessage());
		}
		return null;
	}

	// ------------------------------------------------------------ 0c. text boxes

	/**
	 * A text box (VML w:pict/v:shape/v:textbox, or DrawingML wps:wsp/wps:txbx)
	 * reaches here as an fo:block-container carrying the same anchor hints a
	 * picture does (FOTextBoxes), still inside the run's fo:inline - which is not
	 * block-level content, so FOP would paint nothing.  It is moved to the start of
	 * its paragraph's block and placed as Word places it:
	 * <ul>
	 * <li>behind or in front of the text (or positioned relative to the page): an
	 * absolutely positioned container inside a zero-height one, so it takes no
	 * space in the flow;</li>
	 * <li>wrapped and as wide as the column: a container that reserves the box's
	 * height at the paragraph, indented to the box's x.  A narrower wrapped box is
	 * placed like the first case, since Word flows text beside it and we cannot
	 * (see FOTextBoxes).</li>
	 * </ul>
	 *
	 * @since 17.0.5
	 */
	static void anchorTextBoxes(Document doc, int compatibilityMode) {
		for (Element box : elements(doc, "block-container")) {
			String kind = box.getAttribute(HINT_ANCHOR);
			if (kind == null || kind.length() == 0) continue;
			try {
				anchorTextBox(doc, box, kind, compatibilityMode);
			} catch (RuntimeException e) {
				log.warn("Text box left in the flow: " + e.getMessage(), e);
			}
			for (String hint : ANCHOR_HINTS) box.removeAttribute(hint);
		}
	}

	private static void anchorTextBox(Document doc, Element box, String kind, int compatibilityMode) {
		double w = lengthPt(box.getAttribute(HINT_ANCHOR_W));
		double h = lengthPt(box.getAttribute(HINT_ANCHOR_H));
		double x = lengthPt(box.getAttribute(HINT_ANCHOR_X));
		double col = lengthPt(box.getAttribute(HINT_ANCHOR_COL));
		double ml = lengthPt(box.getAttribute(HINT_ANCHOR_ML));
		String y = box.getAttribute(HINT_ANCHOR_Y);
		boolean pageY = y.startsWith("page:");
		double off = lengthPt(y.substring(y.indexOf(':') + 1));

		// in a table cell Word measures the position from the cell (@since 17.3.3)
		Element cell = ancestorCell(box);
		/* In a header's or footer's table cell, a box Word wraps square has the cell's paragraph laid round it (Word's
		 * round floats0 fz52, fz53: three lines beside it from the shape's right + 9; bench 3cccdeb956, a VML picture
		 * 182.15 x 54 in a header cell, the paragraph's four lines from 258.5).  Where the renderer lays static
		 * content's lines round a marked container (fop/CR-087, staticContentWrap) it is marked, below, as a header's
		 * frame is, once it is positioned in its zero-height holder at its paragraph's start, which is the form the
		 * renderer reads.  Trial for fop/CR-103 decision 4 (2026-12-16).  @since 17.3.9 */
		boolean regionCellSquare = cell != null && "square".equals(kind) && staticContentWrap()
				&& staticContentFlowName(box) != null;
		double[] inCell = cell == null ? null : placeInCell(cell, box.getAttribute(HINT_ANCHOR_CELL), w);
		if (inCell != null) {
			if (!Double.isNaN(inCell[0])) x = inCell[0];
			if (!Double.isNaN(inCell[1])) {
				off = inCell[1];
				pageY = false;
				kind = "none";
				y = "c:" + y; // not "t:": no space-before to step back over
			} else {
				inCell = null;
			}
		}

		if (inCell == null && whollyOffThePage(box, pageY, off, h)) {
			log.debug("A positioned shape is wholly off the page; Word paints none of it");
			box.getParentNode().removeChild(box);
			return;
		}

		Element para = enclosingBlock(box);
		if (para == null) {
			log.warn("No block to place a text box in; it will not be painted");
			return;
		}
		double oneColumn = columnWidthPt(para); // the column, not the section (@since 17.1.0)
		if (oneColumn > 0) col = oneColumn;
		// a box narrow enough for Word to flow text beside it is placed where Word
		// puts it and takes no space: reserving its height would push the text below
		// it, and where several such boxes sit side by side (a planner laid out in
		// text boxes) that costs a page each.  A box that fills the column has no
		// text beside it in Word either, so it reserves its height - except in a
		// multi-column region, where a reservation is charged to the column the anchor
		// is in and Word wraps the text beside the box within its own column: measured,
		// reserving a 186.75pt box's height in a 213pt column cost a page and took line
		// parity from 0.478 to 0.087 (@since 17.1.0)
		/* Wrapped top and bottom, Word moves every line that meets the box (grown by its distances above and below)
		 * below it, whatever its width, the lines before it staying (CR-086 phase 4a, findings section 13.1: at 30pt
		 * below its paragraph the anchor's line and the next stand above the box; a box 144pt wide clears the lines as
		 * one across the column; relative to the page, the band where the box is; VML and DrawingML alike).  On the
		 * fork's obstacles that is what a positioned box with fox:wrap="top-and-bottom" does; without them the box
		 * reserves its height at its paragraph, at any width (a narrow one reserved none).  A box taller than the
		 * body keeps the reservation: Word, as docx4j, takes the paragraph and the box to the next page (p4a-24, 25).
		 * In a header or footer, a table cell or a multi-column section, as square for now.  @since 17.3.7 */
		/* A header's or footer's wrapped box, on fop/CR-048's renderer: positioned, the region's text as without it, and
		 * the body kept clear of its band (regionPlace; CR-086 phase 4b).  A group comes as one not wrapped, its wrap in
		 * a hint of its own (FOShapes).  */
		RegionPlace region = null;
		RegionBand regionBand = null; // from mode 15 (CR-086 phase 4c)
		double[] regionDist = null; // before, after, start, end
		String regionSides = "";
		boolean outsideColumn = false;
		if (inCell == null && col > 0 && staticContentFlowName(para) != null) {
			String[] d = box.getAttribute("docx4j-anchor-dist").trim().split("\\s+");
			double dl = d.length == 4 ? lengthPt(d[0] + "pt") : 0, dr = d.length == 4 ? lengthPt(d[1] + "pt") : 0;
			String[] b = box.getAttribute(HINT_TEXTBOX_BESIDE).trim().split("\\s+");
			if (b.length >= 3) {
				dl = lengthPt(b[0]);
				dr = lengthPt(b[1]);
			}
			/* A header's or footer's wrapped shape whose box, with its side distances, lies wholly outside the column (in
			 * the side margin) moves no line: Word for Mac's round regionobst2 (a shape from x 10 to 60 on a 72pt margin,
			 * square and top and bottom alike, a header's as the body's; one from 40 to 140, across the column's edge,
			 * acts from that edge).  docx4j reserved a mode-15 header's band for it (regionBand), the whole body below it
			 * on every page: three pages for Word's two.  So it is drawn where it is, as one not wrapped.  @since 17.3.9 */
			outsideColumn = missesColumn(x, w, dl, dr, col);
			if (outsideColumn) kind = "none";
		}
		if (inCell == null && !outsideColumn) {
			String regionWrap = box.hasAttribute(HINT_ANCHOR_REGION_WRAP) ? box.getAttribute(HINT_ANCHOR_REGION_WRAP) : kind;
			String[] d = box.getAttribute("docx4j-anchor-dist").trim().split("\\s+");
			regionDist = d.length == 4
					? new double[] { lengthPt(d[2] + "pt"), lengthPt(d[3] + "pt"), lengthPt(d[0] + "pt"), lengthPt(d[1] + "pt") }
					: new double[4];
			String[] b = box.getAttribute(HINT_TEXTBOX_BESIDE).trim().split("\\s+");
			if ("square".equals(regionWrap) && b.length >= 3) {
				regionDist[2] = lengthPt(b[0]);
				regionDist[3] = lengthPt(b[1]);
				regionDist[1] = lengthPt(b[2]);
				if (b.length > 3) regionSides = b[3];
			}
			/* One lying in the body's area is an obstacle to the body's lines on every page, where the renderer makes
			 * it one (regionObstacle): positioned where it was, and marked as regionPlace's is; a narrow square one
			 * across the body's edge, which neither regionPlace nor regionBand takes, the same.  */
			final boolean narrowInRegion = col > 0 && w < 0.6 * col;
			boolean obstacle = regionObstacle(para, box, regionWrap, narrowInRegion, false, pageY, off, h,
					regionDist[0], regionDist[1]);
			if (!obstacle) {
				region = regionPlace(para, box, regionWrap, pageY, off, h, regionDist[0], regionDist[1], compatibilityMode);
				if (region == null && regionBand(para, box, regionWrap, narrowInRegion, pageY, off, h,
						regionDist[0], regionDist[1], col, compatibilityMode) == null) {
					obstacle = regionObstacle(para, box, regionWrap, narrowInRegion, true, pageY, off, h,
							regionDist[0], regionDist[1]);
				}
			}
			if (obstacle) region = new RegionPlace(pageY, off);
			if (region != null) {
				kind = "none";
				if (region.fixed && !pageY) {
					pageY = true; // a footer's, moved up onto the page
					y = "page:" + region.top;
				}
				off = region.top;
				regionWrap = "topAndBottom".equals(regionWrap) ? "top-and-bottom" : "square";
				regionSides = "square".equals(regionWrap) ? (regionSides.length() > 0 ? regionSides : "both") : "";
				box.setAttribute(HINT_ANCHOR_REGION_WRAP, regionWrap);
			} else {
				/* From mode 15 positioned at its offset, its band reserved in the region's flow (regionBand) */
				regionBand = regionBand(para, box, regionWrap, col > 0 && w < 0.6 * col, pageY, off, h,
						regionDist[0], regionDist[1], col, compatibilityMode);
				if (regionBand != null) kind = "none";
			}
		}

		boolean clear = false;
		double bandT = 0, bandB = 0; // a top and bottom box's distances above and below
		if ("topAndBottom".equals(kind)) {
			String[] d = box.getAttribute("docx4j-anchor-dist").trim().split("\\s+");
			if (d.length == 4) {
				bandT = lengthPt(d[2] + "pt");
				bandB = lengthPt(d[3] + "pt");
			}
			double body = bodyHeightPt(para);
			// where the renderer keeps a marked box on its page, tall is the box itself taller than the body, not its
			// offset with it (WIDE_BOX_AS_OBSTACLE)
			boolean tall = !pageY && body > 0 && (wideBoxAsObstacle() ? h : Math.max(0, off) + h) > body;
			/* Where the band begins within the anchor's first line, that line and every one after it meet it: the
			 * box reserves its height at the paragraph's top, which is that (p4a-20, 22, 23: Word's line before
			 * the paragraph goes below as well, by 0.06pt; docx4j's stays).  Where it begins lower the first lines
			 * stand above it, which the fork's obstacle gives, held in the paragraph as a positioned box is; it
			 * isn't given where the band meets the holder's own line: the fork moves the holder, and the box,
			 * below the band (p4a-20 on an obstacle: the box 100pt low).  */
			double pitch = linePitchPt(para);
			boolean below = pageY || (pitch > 0 && off - bandT >= pitch - 0.01);
			if (oneColumn > 0 || !inBodyFlow(para)) {
				kind = "square";
			} else if (obstaclesInTheLine() && !inListItem(para) && !tall && (below || anchoredBand())) {
				clear = true;
				kind = "none";
			} else {
				kind = "reserve";
			}
		}
		if ("square".equals(kind) && oneColumn > 0) kind = "none";
		/* A narrow box wrapped square: the page's lines go beside it in Word, as beside a narrow shape or picture, which
		 * is the obstacle of anchorImage; a text box had none, so the lines ran through it (the text-box copies of
		 * fz71 and fz84, a box 100 and 150 wide at the column's left: Word's lines in its band start at x 181 and 231,
		 * docx4j's at 72, through the box).  With NARROW_BOX_AS_OBSTACLE (off by default: the renderer isn't ready for
		 * it), where the renderer keeps a marked box on its page, it is written as that obstacle, below
		 * (wideObstacle), where a shape would be: wrapSquare, on both sides (tight and through, and
		 * one side only, aren't measured for a box, and stay as they were); elsewhere as before.  @since 17.3.9 */
		boolean narrowSquare = false;
		if ("square".equals(kind) && col > 0 && w < 0.6 * col) {
			String[] b = box.getAttribute(HINT_TEXTBOX_BESIDE).trim().split("\\s+");
			narrowSquare = narrowBoxAsObstacle() && "square".equals(box.getAttribute(HINT_ANCHOR_WRAP))
					&& (b.length < 4 || "both".equals(b[3]));
			kind = "none";
		}
		// a wider box with room beside it: positioned too, and its band kept clear (@since 17.3.1)
		Element band = null;
		Element cleared = null;
		if ("square".equals(kind) && !pageY) {
			double above = y.startsWith("t:") ? textRelativeTop(para) : 0;
			band = textBesideBand(doc, box, para, x, w, h, col, off - above);
			if (band != null) {
				/* Word puts a table whose anchor paragraph follows the box's below the box, not
				 * beside it.  A renderer with clear-after-side-float (fork CR-022) honours clear on
				 * the table: it starts at the band's foot, full width (10855's rubric table at
				 * Word's 155.35pt, where without it FOP drew the table over the box, b172).  Without
				 * the capability the band is withheld where a table follows, as before. */
				cleared = tableAfter(para);
				if (cleared != null && !FopCapabilities.has(FopCapabilities.Capability.CLEAR_AFTER_SIDE_FLOAT)) {
					log.debug("A wide text box reserves its height: a table follows and the renderer has no clear");
					band = null;
					cleared = null;
				}
			}
			if (band != null) kind = "none";
		}
		/* Where the renderer keeps a marked box on its page (WIDE_BOX_AS_OBSTACLE; fop/CR-096 phase 1, fop/CR-100): the
		 * wide box which would reserve its height below is written as a narrow one is, positioned at its offset and
		 * taking no room, and as an anchored square obstacle, so that the renderer sets the lines its band meets below
		 * it and moves it up where it would pass the page's foot, as Word does (fz04 with text in its box:
		 * reserved, the box went to page 2 and its anchor to page 3 of four; Word's shape ends on page 1's foot, 769.9,
		 * its anchor above it, two pages).  The narrow one the same, its lines beside it (above).  In the body's flow only, and outside a
		 * list item, as the top and bottom box above; one taller than the body keeps its reservation, as there.
		 * @since 17.3.9 */
		boolean wideObstacle = false;
		boolean squareClears = true;
		if ("square".equals(kind) && !narrowBoxAsObstacle()) {
			/* only the box that clears the column, with no room for a line on either side (NARROW_BOX_AS_OBSTACLE):
			 * one with room beside it that reserves its height (561's figure box, 310 wide 175 from the column's
			 * left, taller than a float band is given) stays reserved */
			String[] d = box.getAttribute("docx4j-anchor-dist").trim().split("\\s+");
			double dl = d.length == 4 ? lengthPt(d[0] + "pt") : 0, dr = d.length == 4 ? lengthPt(d[1] + "pt") : 0;
			String[] b = box.getAttribute(HINT_TEXTBOX_BESIDE).trim().split("\\s+");
			if (b.length >= 3) {
				dl = lengthPt(b[0]);
				dr = lengthPt(b[1]);
			}
			/* and only the paragraph's one box.  Beside others r157 moves the holder's own line below the band and
			 * the paragraph's unmarked boxes with it (6614: five boxes 156pt low under two such bands), or lays the
			 * next paragraph over the bands (bench 49fe5bd42a: 4 pages for Word's 5); reserved, both are as before */
			squareClears = clearsColumn(x, w, dl, dr, col) && !otherPositionedBoxes(para, box);
		}
		if ((("square".equals(kind) && squareClears) || (narrowSquare && "none".equals(kind) && region == null && regionBand == null
				&& lineSegments())) && !pageY && inCell == null && wideBoxAsObstacle() && inBodyFlow(para)
				&& !inListItem(para) && !(bodyHeightPt(para) > 0 && h > bodyHeightPt(para))) {
			wideObstacle = true;
			kind = "none";
		}

		Element wrapper = doc.createElementNS(FO_NS, "fo:block-container");
		wrapper.setAttribute("start-indent", "0pt");
		wrapper.setAttribute("end-indent", "0pt");
		wrapper.setAttribute("overflow", "visible");
		if ("none".equals(kind) || pageY) {
			// out of the flow: the zero-height container takes no space
			wrapper.setAttribute("height", "0pt");
			box.setAttribute("absolute-position", pageY ? "fixed" : "absolute");
			// FOP places top at the container's CONTENT edge, its padding and border going
			// outward, so the box's top inset (and half its stroke) has to be added for the
			// text to start where Word starts it.  Measured on textbox-inset-stroke-list:
			// Word's first baseline is the box top + padding-top + 11.15 in all twelve boxes,
			// ours was the box top + 11.20 (the inset lost), and paragraph-anchored boxes the
			// same (7046: Word 107.78, ours 102.75).  @since 17.3.1
			/* A VML box positioned relative to the text (mso-position-vertical-relative:text,
			 * or nothing stated) is measured from its paragraph's top BEFORE the paragraph's
			 * space-before; the wrapper sits after it, in the paragraph's block.  Measured on
			 * vml-box-anchor-space-before (boxes at margin-top 0, -1.2 and 10pt in paragraphs
			 * with space-before 0, 6 and 18pt, in the body and as a table cell's only
			 * paragraph): Word's box-to-anchor baseline offset falls by the space-before in
			 * all eighteen cases, where ours stayed put, 6 and 18pt low.  DrawingML anchors,
			 * relativeFrom paragraph, kept the old reading ("p:") until 17.3.8: they are "t:"
			 * too, measured on a picture (issue 705's item 3, round dx17-i705-w1; anchorImage)
			 * and on a wps box (round dx17-i705-w2).
			 * @since 17.3.1
			 * Above its top border too, and only the space-before the previous paragraph's
			 * space-after does not cover (textRelativeTop).  @since 17.3.6 */
			double above = y.startsWith("t:") ? textRelativeTop(para) : 0;
			box.setAttribute("top", pt(off - above + lengthPt(box.getAttribute("padding-top"))));
			box.setAttribute("left", pt(pageY ? x + ml : x));
			if (pageY && inCell == null) marginY(doc, box, box.getAttribute(HINT_ANCHOR_MARGIN_Y));
			if (!pageY && inCell == null) {
				/* A float beside the paragraph moves a box relative to the text with its line
				 * below mode 15, and leaves it on the column from mode 15; relative to the margin
				 * or the page it stays at both.  Probe vml-box-float-edge (Word's goldens of 5
				 * November 2026), margin-left 29.4pt beside a float 204pt wide: text 305.6 at mode
				 * 12, 101.8 at mode 15; margin 101.8; page 29.8.  Mode 14 is not measured.  */
				String href = box.getAttribute(HINT_ANCHOR_HREF);
				boolean text = "text".equals(href) || "column".equals(href);
				if (("margin".equals(href) || "page".equals(href) || (text && compatibilityMode >= 15))
						&& hook(FopCapabilities.Capability.BOX_X_FROM_COLUMN)) {
					box.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:x-reference", "column");
				}
				/* A box hangs from its paragraph's top.  What FO discards of the space-before where
				 * the paragraph opens a page cannot be known here, so the renderer gives it back.
				 * Probe vml-box-page-top: Word's box at 91.7 in every case, the body's top plus
				 * margin-top 10 and its text's 9.7, whether the line stands at 99.4 (the
				 * document's first paragraph) or 81.4 (a natural break, the 18pt gone); 4083's
				 * B.7, 17.9pt high.  Not the border's part, which stays.  @since 17.3.6 */
				double space = y.startsWith("t:") ? textRelativeSpace(para) : 0;
				if (space > 0 && hook(FopCapabilities.Capability.BOX_TOP_SPACE)) {
					box.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:top-space", pt(space));
				}
			}
			if (region != null) {
				/* The renderer's band is the container's allocation, its padding included (fop/CR-048 3.2), so the
				 * distances are the box's own */
				wrapAround(box, box.getAttribute(HINT_ANCHOR_REGION_WRAP), regionSides,
						regionDist[0], regionDist[1], regionDist[2], regionDist[3]);
			}
			if (clear) {
				/* Top and bottom: the lines that meet it go below it (above).  The fork's obstacle is the container
				 * from its top, which is the box's content edge (its padding goes up from there, above), so the band
				 * is asked for a top inset higher and a top inset shorter: its edges the box's border's (CR-086
				 * phase 4a: p4a-21's lines below the box 3.1pt low, p4a-26's 2.6pt).  */
				double inset = lengthPt(box.getAttribute("padding-top"));
				wrapAround(box, "top-and-bottom", "", 0, 0, 0, 0);
				/* On the fork's anchored bands the box is placed as Word places a drawing (fop/CR-050), its band with its
				 * stated effect extent above and below, as a picture's (anchorImage), the clamp its effect top (an09: the
				 * label below a WordArt with 20pt stated, Word's 128). */
				double effectT = 0, effectB = 0;
				if (anchoredBand()) {
					String[] eff = box.getAttribute(HINT_ANCHOR_EFFECT).trim().split("\\s+");
					if (eff.length == 4) {
						effectT = Math.max(0, Double.parseDouble(eff[1]));
						effectB = Math.max(0, Double.parseDouble(eff[3]));
					}
					markAnchoredBand(doc, box, effectT, !pageY, noOverlap(box));
					/* Marked, its top is the docx's offset, unstepped, and it has no fox:top-space: the renderer's band
					 * steps back over the paragraph's space itself (fop/CR-050; anchorImage, round phase1's P2).
					 * @since 17.3.9 */
					if (!pageY && y.startsWith("t:")) {
						box.setAttribute("top", pt(lengthPt(box.getAttribute("top")) + textRelativeTop(para)));
						box.removeAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "top-space");
					}
					if (!pageY) markKeepOnPage(box, compatibilityMode);
				}
				box.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:wrap-distances",
						pt(bandT + effectT + inset) + " " + pt(bandB + effectB - inset) + " 0pt 0pt");
			}
			if (wideObstacle) {
				/* The square obstacle: the box's own distances; its edges the box's border's and its band marked as an
				 * anchored one, as the top and bottom box's above */
				String[] d = box.getAttribute("docx4j-anchor-dist").trim().split("\\s+");
				double distL = d.length == 4 ? lengthPt(d[0] + "pt") : 0, distR = d.length == 4 ? lengthPt(d[1] + "pt") : 0;
				double distT = d.length == 4 ? lengthPt(d[2] + "pt") : 0, distB = d.length == 4 ? lengthPt(d[3] + "pt") : 0;
				String sides = "both";
				String[] b = box.getAttribute(HINT_TEXTBOX_BESIDE).trim().split("\\s+");
				if (b.length >= 3) {
					distL = lengthPt(b[0]);
					distR = lengthPt(b[1]);
					distB = lengthPt(b[2]);
					if (b.length > 3) sides = b[3];
				}
				double inset = lengthPt(box.getAttribute("padding-top"));
				double effectT = 0, effectB = 0;
				String[] eff = box.getAttribute(HINT_ANCHOR_EFFECT).trim().split("\\s+");
				if (eff.length == 4) {
					effectT = Math.max(0, Double.parseDouble(eff[1]));
					effectB = Math.max(0, Double.parseDouble(eff[3]));
				}
				wrapAround(box, "square", sides, 0, 0, distL, distR);
				// the distance below may be negative by the top inset (the container's top is its content edge), so
				// it is written unclamped, as the top and bottom box's is
				box.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:wrap-distances",
						pt(distT + effectT + inset) + " " + pt(distB + effectB - inset) + " " + pt(Math.max(0, distL))
						+ " " + pt(Math.max(0, distR)));
				markAnchoredBand(doc, box, effectT, true, noOverlap(box));
				/* Marked, its top is the docx's offset, unstepped, and it has no fox:top-space, as the top and bottom
				 * box's above (round phase1's P2: stepped back here as well as by the renderer's band, a box stood its
				 * anchor's space-before too high, 375.7 for Word's 395.7 under 20pt before, fz154) */
				if (y.startsWith("t:")) {
					box.setAttribute("top", pt(lengthPt(box.getAttribute("top")) + textRelativeTop(para)));
					box.removeAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "top-space");
				}
				markKeepOnPage(box, compatibilityMode);
			}
			// a box Word wraps square, tight or through: on the fork's obstacles the page's lines
			// wrap round it (CR-032 phase 5)
			String beside = box.getAttribute(HINT_TEXTBOX_BESIDE).trim();
			if (pageY && beside.length() > 0 && obstaclesInTheLine() && inBodyFlow(para)) {
				String[] b = beside.split("\\s+");
				String[] d = box.getAttribute("docx4j-anchor-dist").trim().split("\\s+");
				double distT = d.length == 4 ? lengthPt(d[2] + "pt") : 0;
				if (b.length == 4) {
					double distL = lengthPt(b[0]), distR = lengthPt(b[1]);
					double roomStart = x - distL, roomEnd = col - x - w - distR;
					boolean bothSides = "both".equals(b[3]); // largest: Word takes one side, as the renderer does
					if (bothSides && roomStart >= TEXT_BESIDE_MIN_PT && roomEnd >= TEXT_BESIDE_MIN_PT) {
						/* Word sets a float's text on both sides of it, any line in either gap (CR-032
						 * section 3, measured on tables; a text box's is not measured).  The renderer's
						 * obstacle lays a band's lines on one side only (fop/CR-024 phase A), the wider, and
						 * where two such boxes in one band choose different sides it leaves no room, so the
						 * lines, empty ones too, go below both: 9775's two 566.9pt boxes, 105 and 125pt from
						 * the column's edges, with a third at its end, moved the table under them 34pt down and
						 * its first row's text boxes to the right of the page, 5 lines lost.  Until phase B
						 * lays a line in segments, the text runs under such a box, as before CR-032 phase 5
						 * (no text box was an obstacle on a gate before CR-080 D12).  @since 17.3.7 */
						log.debug("A text box with room on both sides is not an obstacle: the renderer lays one side");
					} else {
						wrapAround(box, "square", b[3], distT, lengthPt(b[2]), distL, distR);
					}
				}
			}
		} else {
			// wrapped: reserve the box's height where Word puts it, the box below its offset (a negative one taken as
			// 0) and, top and bottom, its distance below after it (CR-086 phase 4a)
			double reserved = Math.max(0, off) + h + bandB;
			if (reserved > 0) wrapper.setAttribute("height", pt(reserved));
			/* The box in it is placed as a positioned one is, at its offset and at x: in the flow its start-indent,
			 * its left inset (FOTextBoxes.createContainer), moved the box itself and then its text again, the box
			 * drawn its left inset and half its stroke right of Word's and its text twice that (CR-086 phase 4a,
			 * findings 13.4: the box at 79.45 for Word's 72.0, its text at 86.9 for 79.46).  A negative x puts the
			 * box out into the margin, which is where Word draws it (17.1.0: a landscape planner's text box anchored
			 * at -41.0pt, Word's box content rect at 31.0..1141.7).  @since 17.3.7 */
			box.setAttribute("absolute-position", "absolute");
			box.setAttribute("top", pt(Math.max(0, off) + lengthPt(box.getAttribute("padding-top"))));
			box.setAttribute("left", pt(x));
		}
		// (placed from its paragraph: one measured from the cell is held at the cell's top, not at a block's start)
		if (regionCellSquare && inCell == null && "absolute".equals(box.getAttribute("absolute-position"))
				&& isFo(wrapper, "block-container") && lengthPt(wrapper.getAttribute("height")) <= 0
				&& !box.hasAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "wrap")) {
			String[] d = box.getAttribute("docx4j-anchor-dist").trim().split("\\s+");
			double distL = d.length == 4 ? lengthPt(d[0] + "pt") : 0, distR = d.length == 4 ? lengthPt(d[1] + "pt") : 0;
			double distT = d.length == 4 ? lengthPt(d[2] + "pt") : 0, distB = d.length == 4 ? lengthPt(d[3] + "pt") : 0;
			String sides = "both";
			String[] b = box.getAttribute(HINT_TEXTBOX_BESIDE).trim().split("\\s+");
			if (b.length >= 3) {
				distL = lengthPt(b[0]);
				distR = lengthPt(b[1]);
				distB = lengthPt(b[2]);
				if (b.length > 3) sides = b[3];
			}
			wrapAround(box, "square", sides, distT, distB, distL, distR);
		}
		resetTextBox(box);
		box.getParentNode().removeChild(box);
		wrapper.appendChild(box);
		if (inCell != null) insertAtCellTop(cell, wrapper);
		else insertAnchorWrapper(para, wrapper);
		if (regionBand != null) regionBand.reserve(doc, para);
		/* A box goes with its paragraph's first line; FOP may break between two block-level
		 * children.  Probe vml-box-page-top's K9 (Word's goldens of 5 November 2026): the
		 * paragraph over the page's foot, Word's box beside it on the next page, docx4j's
		 * left behind at the foot of the last.  A taller box left behind ran off the page: 1616's
		 * caption stood at y 728.7 on a page 612 high, and 561's at 981.8 on one of 842, drawn
		 * past the edge.  With no text in the paragraph the keep becomes the paragraph's and the
		 * paragraph goes over: 1616's is then 101.0pt below the paragraph before, Word's 101.1,
		 * and 561's within 0.2pt of Word's.  What Word does with a box whose anchor really is
		 * too low for it is not measured.  @since 17.3.6 */
		if (inCell == null && ("none".equals(kind) || pageY)) {
			wrapper.setAttribute("keep-with-next.within-page", "always");
			wrapper.setAttribute("keep-with-next.within-column", "always");
		}
		if (band != null) para.insertBefore(band, wrapper.getNextSibling());
		if (cleared != null) cleared.setAttribute("clear", band.getAttribute("float"));
	}

	/** The table that follows this paragraph in its flow - its wrapper block (a padding
	 *  fo:block whose first element is the fo:table), or the table itself - with only blank
	 *  blocks between; null where the next thing is a paragraph, which Word sets beside the
	 *  box.  @since 17.3.2 */
	private static Element tableAfter(Element para) {
		for (Node n = para.getNextSibling(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			if (isFo(e, "table")) return e;
			if (!isFo(e, "block")) return null;
			Element first = null;
			for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (c instanceof Element) { first = (Element) c; break; }
			}
			if (first != null && isFo(first, "table")) return e;
			if (!blankBlock(e)) return null;
		}
		return null;
	}

	/** The room beside a wrapped box, in points, below which the box keeps reserving its
	 *  height ({@link #textBesideBand}).  Word set a line beside an 81pt gap
	 *  (vml-box-beside-portrait, case Pd); narrower gaps are not measured.  @since 17.3.1 */
	static final double TEXT_BESIDE_MIN_PT = 72;

	/** The tallest band (the box's offset, height and bottom wrap distance) a wrapped box is
	 *  given a float for, until a positioned box is kept on its anchor's page as Word keeps it
	 *  (561: a 292pt box off the page).  @since 17.3.2 */
	static final double TEXT_BESIDE_MAX_BAND_PT = 250;

	/**
	 * Word runs text beside a box it wraps square, tight or through wherever there is room,
	 * however wide the box: measured on the vml-box-beside probes, a 20pt box 68% or 80% of
	 * the column, flush left, flush right or offset, has its paragraph's heading set beside
	 * it (baseline 83.30) in all six cases, where docx4j - reserving the height of any box
	 * 60% of the column or wider ({@link #anchorTextBox}, §9.2: only the narrow half of that
	 * rule was ever measured) - set it below the box at 103.20.  Corpus document 561 has
	 * Word wrapping 13 lines into the 175pt left of a 318 x 292pt figure box; 10855's
	 * landscape heading was 29pt low under its 476pt box, and the page ran on.
	 *
	 * <p>So such a box is positioned where Word puts it, as a narrow one is, and its band is
	 * kept clear by an empty {@code fo:float} at the head of its paragraph: on the side away
	 * from the room (the larger side's, where both have it - FOP's floats are one-sided, where
	 * Word fills both), from the box's wrap edge to the column's edge, as tall as the box's
	 * offset, height and bottom wrap distance.  The float holds a sized block-container, not
	 * the band table a framed paragraph's float holds.  Lines above the box's top in its paragraph are narrowed too (a side float starts at
	 * its line; rules §10).</p>
	 *
	 * <p>Not where the room is under {@link #TEXT_BESIDE_MIN_PT}, where floats are not laid
	 * out ({@link #floatsAllowed}, or the float property is off), nor where the paragraph has
	 * nothing of its own to set beside the box: FOP anchors a side float to a line and drops
	 * one which has none.  Those keep reserving the box's height.</p>
	 *
	 * @param top the box's top below its paragraph's first line, in pt
	 * @return the float, to go after the box's wrapper; null where the box reserves its height
	 * @since 17.3.1
	 */
	private static Element textBesideBand(Document doc, Element box, Element para, double x,
			double w, double h, double col, double top) {
		String beside = box.getAttribute(HINT_TEXTBOX_BESIDE).trim();
		if (beside.length() == 0 || col <= 0 || w <= 0) return null;
		// only on a renderer whose side floats end where the text below them starts and never
		// inside a table (fork CR-020, 2.11-docx4j.5): on Apache FOP the band narrowed one line
		// too many and crashed on a table (§6.6 items 44, 45; b167)
		if (!FopCapabilities.has(FopCapabilities.Capability.SIDE_FLOAT_EDGES)) return null;
		if (!FOConversionContext.useFloats() || !floatsAllowed(para)) return null;
		if (!paintsBesideAnchors(para)) return null;
		String[] d = beside.split("\\s+");
		if (d.length < 3) return null;
		double distL = lengthPt(d[0]), distR = lengthPt(d[1]), distB = lengthPt(d[2]);
		String side = d.length > 3 ? d[3] : "both";
		double left = "right".equals(side) ? 0 : x - distL;
		double right = "left".equals(side) ? 0 : col - x - w - distR;
		if (Math.max(left, right) < TEXT_BESIDE_MIN_PT) return null;
		boolean floatOffset = top > 0 && FopCapabilities.has(FopCapabilities.Capability.FLOAT_OFFSET);
		double bandH = (floatOffset ? 0 : top) + h + distB;
		if (bandH <= 0) return null;
		/* A tall box near a page's foot: Word keeps the box on its anchor's page (the
		 * register's anchor-at-page-foot rule, not yet built), where docx4j's positioned
		 * container runs off the page - 561's 292pt figure box, positioned from a paragraph
		 * laid out near page 14's foot, was drawn at y 1070 and its page lost 6 lines (gates
		 * b172, b191).  Until that rule exists a band taller than this reserves the box's
		 * height as before; 10855's rubric box is well under it.  @since 17.3.2 */
		if (bandH > TEXT_BESIDE_MAX_BAND_PT) return null;
		boolean textLeft = left >= right;
		double bandW = textLeft ? col - Math.max(0, x - distL) : Math.min(col, x + w + distR);
		if (bandW <= 0) return null;
		Element fl = doc.createElementNS(FO_NS, "fo:float");
		fl.setAttribute("float", textLeft ? "right" : "left");
		// fork CR-023: the band drawn at the box's top, the paragraph's lines above it full
		// width, as Word lays them (CR-032 phase 2)
		if (floatOffset) fl.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:float-offset", pt(top));
		// the sized container inside an fo:block: Apache main since FOP-3331 (744281b1e) puts a
		// float whose own child is a block-container in the flow, text below it at full width;
		// wrapped, the text stays beside it (measured on main by the fork session, CR-020 §6)
		Element inner = doc.createElementNS(FO_NS, "fo:block");
		inner.setAttribute("start-indent", "0pt");
		inner.setAttribute("end-indent", "0pt");
		Element holder = doc.createElementNS(FO_NS, "fo:block-container");
		holder.setAttribute("width", pt(bandW));
		holder.setAttribute("height", pt(bandH));
		holder.setAttribute("start-indent", "0pt");
		holder.setAttribute("end-indent", "0pt");
		Element empty = doc.createElementNS(FO_NS, "fo:block");
		empty.setAttribute("font-size", "0.1pt");
		empty.setAttribute("line-height", "0pt");
		holder.appendChild(empty);
		inner.appendChild(holder);
		fl.appendChild(inner);
		return fl;
	}

	/**
	 * A text box is laid out from its own edges, and nothing in it is paginated.
	 *
	 * <p><b>Alignment and indents.</b> The box's blocks would otherwise inherit the
	 * anchoring paragraph's text-align and indents, which are about the paragraph, not
	 * about the box.  Measured on a 222-page letter whose letterhead is a VML box
	 * anchored in a right-aligned cell paragraph: Word starts all seven of the box's
	 * lines at x=346.0, where each of ours was right-aligned inside the box, from 312.4
	 * to 438.9.  A paragraph of the box which states its own w:jc keeps it - that goes on
	 * its own block.</p>
	 *
	 * <p><b>Pagination.</b> Word paginates nothing inside a text box: it is a frame, not
	 * part of the flow.  FOP, given break-before="page" inside an absolutely positioned
	 * container, paints only the last container of a run of them - measured on three
	 * boxes in zero-height wrappers, only the third was drawn, and without the breaks all
	 * three were.  A 335-page mail merge of 2345 boxes, every paragraph of which carries
	 * w:pageBreakBefore, came out with one line a page against Word's nine (3167
	 * reference lines against our 335).</p>
	 *
	 * <p><b>Space before.</b> Word keeps the first paragraph's space-before at the top of
	 * the box, where FO discards it at the container's edge.  Measured on corpus document
	 * 4083, whose check marks are VML boxes holding a Normal paragraph (6pt before): 14 of
	 * its 18 drew 5.3 to 6.8pt high, and with the space kept all but one lie within 0.3pt
	 * of the text round them.  (Its eight pound signs and three address lines then read 9
	 * to 10pt low: so do their table rows, whose heights are another defect.)
	 * @since 17.3.6</p>
	 *
	 * @since 17.1.0
	 */
	private static void resetTextBox(Element box) {
		box.setAttribute("text-align", "start");
		box.setAttribute("text-align-last", "relative");
		box.setAttribute("text-indent", "0pt");
		takesNoRunFormatting(box);
		// start-indent and end-indent are the box's own inset (FOTextBoxes.createContainer)
		// and must not be reset here: they are what puts the text inside the shape.
		dropPagination(box);
		Element first = firstElementChild(box);
		Element spaced = first == null ? null : spacedEdge(first, "space-before", true);
		if (spaced != null) spaced.setAttribute("space-before.conditionality", "retain");
	}

	/** The class of the svg:svg a legacy check box is drawn in (FldSimpleWriter).  @since 17.3.6 */
	static final String CHECK_BOX_CLASS = "docx4j-form-checkbox";

	/**
	 * A tab that opens a paragraph is written as a leader of a fixed length, from the line's
	 * start to the stop it reaches, and a check box before it counts for nothing there (it is
	 * no text: corpus document 7235's {@code FORMCHECKBOX<tab>text} must not become a table of
	 * contents entry).  But the box has an advance, so that length would set the text past
	 * the stop by the box's width, and a box wider than the first stop passes it.  So the
	 * tab is laid out instead, from where the box ends.
	 *
	 * <p>And FOP takes whitespace after a graphic that opens a block for leading whitespace
	 * and deletes it: corpus document 4083's labels, each a space after its box, stood 2.2pt
	 * left of Word's.  So that space becomes a leader of its width, as
	 * {@link #leadingWhitespaceLeader} makes of whitespace FOP would otherwise delete.</p>
	 *
	 * @since 17.3.6
	 */
	static void tabsAfterCheckBoxes(Document doc) {
		for (Element object : elements(doc, "instream-foreign-object")) {
			if (!isCheckBox(object)) continue;
			Element leader = leaderAfter(object);
			// a fixed leader, marked TAB_FIXED or not: laid out from the box's end as before
			if (leader != null && (!leader.hasAttribute(HINT_TAB) || TAB_FIXED.equals(leader.getAttribute(HINT_TAB)))
					&& leader.hasAttribute("leader-length")) {
				leader.setAttribute("leader-length", "0pt");
				leader.setAttribute("leader-alignment", "reference-area");
				leader.setAttribute(HINT_TAB, "1");
			}
			keepSpaceAfter(doc, object); // after: its own leader is no tab
		}
	}

	/** The spaces opening the text after a check box, as a leader of their width.  Left as
	 *  they were where the width cannot be worked out. */
	private static void keepSpaceAfter(Document doc, Element object) {
		Element block = object;
		while (block != null && !isFo(block, "block")) {
			block = block.getParentNode() instanceof Element ? (Element) block.getParentNode() : null;
		}
		if (block == null) return;
		Node n = following(object);
		while (n != null && !(n instanceof org.w3c.dom.Text)) {
			if (n instanceof Element && !isFo((Element) n, "inline")) return;
			n = n.getFirstChild() != null ? n.getFirstChild() : following(n);
		}
		if (n == null) return;
		String text = n.getNodeValue();
		int count = 0;
		while (count < text.length() && text.charAt(count) == ' ') count++;
		if (count == 0) return;
		double width = spacesWidthPt(block, n, count);
		if (width < 0) return;
		Element leader = doc.createElementNS(FO_NS, "fo:leader");
		leader.setAttribute("leader-pattern", "space");
		leader.setAttribute("leader-length", org.docx4j.fonts.WordLineMetrics.format(width));
		n.getParentNode().insertBefore(leader, n);
		n.setNodeValue(text.substring(count));
	}

	private static boolean isCheckBox(Element el) {
		if (!isFo(el, "instream-foreign-object")) return false;
		Element svg = firstElementChild(el);
		return svg != null && CHECK_BOX_CLASS.equals(svg.getAttribute("class"));
	}

	/** The fo:leader next after this element in its block, if nothing but empty inlines comes between. */
	private static Element leaderAfter(Element from) {
		Node n = following(from);
		while (n != null) {
			if (n instanceof org.w3c.dom.Text) {
				if (!n.getNodeValue().trim().isEmpty()) return null;
				n = following(n);
			} else if (!(n instanceof Element)) {
				n = following(n);
			} else if (isFo((Element) n, "leader")) {
				return (Element) n;
			} else if (isFo((Element) n, "inline")) {
				n = n.getFirstChild() != null ? n.getFirstChild() : following(n);
			} else {
				return null;
			}
		}
		return null;
	}

	/** The node after this one and its descendants, no further than the end of its block. */
	private static Node following(Node n) {
		while (n != null) {
			if (n.getNextSibling() != null) return n.getNextSibling();
			n = n.getParentNode();
			if (n instanceof Element && isFo((Element) n, "block")) return null;
		}
		return null;
	}

	/**
	 * A paragraph with an indent of its own in a text box - a list item, an indented
	 * paragraph - starts that far in from the box's text area, as every other paragraph
	 * there does.  The container carries the box's start inset as its start-indent
	 * (FOTextBoxes.createContainer), which the box's other paragraphs inherit; but an
	 * explicit start-indent is measured from the container's edge, so it replaced the
	 * inset instead of adding to it.  Measured on the textbox-inset-stroke-list probe
	 * (CR-001 batch 50): Word's list labels sit at the text area's edge and its
	 * w:ind left=720 paragraph 36pt in from it, in VML and DrawingML boxes alike, where
	 * ours were 7.2pt (the default inset) further left; on corpus documents 5123, 7046
	 * and 6614 every list paragraph in a box re-wrapped on it.  So every numeric
	 * start-indent inside the container is moved in by the inset - not inside a nested
	 * container, which is a reference area of its own (its own start-indent is moved),
	 * nor inside a table, whose cells measure from themselves.
	 *
	 * @since 17.3.1
	 */
	static void textBoxStartIndents(Document doc) {
		for (Element box : elements(doc, "block-container")) {
			String hint = box.getAttribute(HINT_TEXTBOX_START);
			box.removeAttribute(HINT_TEXTBOX_START);
			if (hint.isEmpty()) continue;
			double inset = lengthPt(hint);
			if (inset != 0) shiftStartIndents(box, inset);
		}
	}

	/** @see #textBoxStartIndents(Document) */
	private static void shiftStartIndents(Element el, double deltaPt) {
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			if (isFo(child, "table") || isFo(child, "table-and-caption")) continue;
			String v = child.getAttribute("start-indent").trim();
			if (v.matches("-?[0-9]*\\.?[0-9]+(pt|in|mm|cm|px)?")) {
				child.setAttribute("start-indent", org.docx4j.fonts.WordLineMetrics.format(lengthPt(v) + deltaPt));
			}
			if (isFo(child, "block-container")) continue;
			shiftStartIndents(child, deltaPt);
		}
	}

	/**
	 * On an anchored DrawingML shape's text container (XsltFOFunctions.createShapeTextBox), what Word does with
	 * text its box is too low for: "grow" ({@code a:spAutoFit}: the shape grows to hold it, {@link #growTextBoxes})
	 * or "clip w h" ({@code a:noAutofit}: it is clipped at the shape's bounds, its width and height in pt,
	 * {@link #clipTextBoxes}).  @since 17.3.8
	 */
	public static final String HINT_TEXTBOX_FIT = "docx4j-textbox-fit";

	/** How far past its box an {@code a:spAutoFit} shape's text has to reach before the shape is grown, or how far short
	 *  of it before it is shrunk, in pt: less is the difference between Word's line and the font's docx4j sets it in.  */
	private static final double GROW_TOLERANCE_PT = 0.5;

	/**
	 * A DrawingML shape which resizes to fit its text ({@code a:spAutoFit}) is as tall as its text needs: Word grows
	 * a shape stored too low.  Measured on issue 705's item 2 (Word round dx17-i705-w1, Word 16.0.20326): a box stored
	 * one line high (18.22pt) whose text takes two is drawn 35.3pt high, its insets and two lines of 14.05pt; its top
	 * stays.  Until 17.3.8 docx4j drew the stored box, the second line below it.  And Word shrinks one stored taller
	 * than its text (round sizes1, Word for Mac: a box stored 100 high drawn 22.35 high round one line, 51.65 round
	 * three, its insets, its outline and its lines, fz238, fz239; corpus ndb badc3ff7cc's Simple Text Box, stored 110.6
	 * high, drawn 30 high).  Until 17.3.9 docx4j only grew a box, taking one stored taller than its text as Word's.
	 *
	 * <p>FOP cannot size a drawing by the text set over it, so the lines are counted here: each paragraph's words in
	 * the fonts FOP will set them in, filled a line at a time across the box's text area, at the paragraph's pitch.
	 * Where the count can't be made (a table, a list, a line break or a picture in the box, a font not known) the
	 * stored box stands, as before.  Its drawing is stretched or shrunk to the new height: a rectangle's fill exactly;
	 * an outline's top and bottom edges, and any other geometry, scaled with it.  Before {@link #anchorTextBoxes}, so
	 * that the box is placed and wrapped at the height it is drawn.  @since 17.3.8</p>
	 */
	static void growTextBoxes(Document doc) {
		for (Element box : elements(doc, "block-container")) {
			if (box.getAttribute(HINT_TEXTBOX_FIT).startsWith("clip")) keepSpaceAtClippedTop(box);
			if (!"grow".equals(box.getAttribute(HINT_TEXTBOX_FIT))) continue;
			box.removeAttribute(HINT_TEXTBOX_FIT);
			try {
				double content = lengthPt(box.getAttribute("height"));
				double measure = lengthPt(box.getAttribute("width"));
				if (content <= 0 || measure <= 0) continue;
				double text = textHeightPt(box, measure) + lastSpaceAfterPt(box);
				if (Double.isNaN(text) || Math.abs(text - content) <= GROW_TOLERANCE_PT) continue;
				double more = text - content;
				box.setAttribute("height", pt(text));
				if (box.hasAttribute(HINT_ANCHOR_H)) {
					box.setAttribute(HINT_ANCHOR_H, pt(lengthPt(box.getAttribute(HINT_ANCHOR_H)) + more));
				}
				for (Node n = box.getFirstChild(); n != null; n = n.getNextSibling()) {
					if (!isDrawingOf(n)) continue;
					Element drawing = (Element) n;
					double h = lengthPt(drawing.getAttribute("height"));
					if (h <= 0) continue;
					drawing.setAttribute("height", pt(h + more));
					for (Element ifo : descendants(drawing, "instream-foreign-object")) {
						ifo.setAttribute("content-height", pt(h + more));
					}
				}
			} catch (RuntimeException e) {
				log.debug("A text box's lines could not be counted; it keeps its stored height: " + e);
			}
		}
	}

	/**
	 * The space after a box's last paragraph, which Word sizes a box that resizes to fit its text by and FOP drops at the
	 * box's foot (where it isn't retained, {@link #textHeightPt} counting it then): round sizes1 (Word for Mac, fz259), a
	 * box of one Normal paragraph (8pt after) drawn 32.65 high, its insets, its outline, its line and those 8pt; corpus
	 * ndb badc3ff7cc's Simple Text Box 30 high (Calibri 11, 8pt after).  Issue 705's box (round dx17-i705-w1) had none.
	 * 0 where the last child isn't a paragraph.  @since 17.3.9
	 */
	private static double lastSpaceAfterPt(Element box) {
		for (Node n = box.getLastChild(); n != null; n = n.getPreviousSibling()) {
			if (!(n instanceof Element)) continue;
			Element last = (Element) n;
			if (!isFo(last, "block") || isDrawingOf(last) || "retain".equals(last.getAttribute("space-after.conditionality"))) return 0;
			return spacePt(last, "space-after");
		}
		return 0;
	}

	/**
	 * The first paragraph of a box {@link #clipTextBoxes} will move into a container of its own keeps its space-before
	 * where it had it: FOP drops a space-before at a reference area's top, and a drawn shape's first paragraph was not
	 * there, its drawing's container coming first; alone in its new container it is.  So the space is retained, but
	 * for HTML auto spacing, which Word has none of at a box's top: measured on round dx17-i705-w3 (a filled wps box
	 * with no insets: its first baseline 24.42pt below the box's top with 14pt stated before, 10.26 with
	 * w:beforeAutospacing, as with none), and corpus document 13743's cover box, whose first paragraph has 14pt of
	 * it, has its five lines 13.96pt below Word's with the space and 0.08pt without (gate b606).
	 * Read here, while the paragraph still says its spacing is auto.  A box with no drawing is as it was (the space
	 * dropped), and so is one not clipped.  @since 17.3.8
	 */
	private static void keepSpaceAtClippedTop(Element box) {
		boolean drawn = false;
		for (Node n = box.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			if (isDrawingOf(n)) { drawn = true; continue; }
			Element first = (Element) n;
			if (drawn && isFo(first, "block") && spaceBeforePt(first) > 0 && !isAutoSpaceBefore(first)
					&& !first.hasAttribute("space-before.conditionality")) {
				first.setAttribute("space-before.conditionality", "retain");
			}
			return;
		}
	}

	/** Whether this child of a text container is its drawing (FOShapes.addDrawing): an absolutely positioned
	 *  container.  @since 17.3.8 */
	private static boolean isDrawingOf(Node n) {
		return n instanceof Element && isFo((Element) n, "block-container")
				&& ((Element) n).hasAttribute("absolute-position");
	}

	/**
	 * The height a text container's paragraphs take, set across {@code measure} (the container's content width,
	 * its start inset not yet taken off): each a line for as many times as its words fill its width, at its pitch,
	 * with the larger of the spaces between two; the first paragraph's space-before and the last one's space-after
	 * only where they are retained (the first one's also after the box's drawing, where FOP keeps it).  NaN where the
	 * container holds anything but plain paragraphs.  @since 17.3.8
	 */
	private static double textHeightPt(Element box, double measure) {
		double inset = lengthPt(box.getAttribute("start-indent"));
		List<Element> paras = new ArrayList<Element>();
		boolean drawn = false;
		for (Node n = box.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && isDrawingOf(n) && paras.isEmpty()) drawn = true; // FOP keeps the space-before of a block after it
			if (!(n instanceof Element) || isDrawingOf(n)) continue;
			if (!isFo((Element) n, "block") || !((Element) n).hasAttribute(HINT_PSTYLE)) return Double.NaN;
			paras.add((Element) n);
		}
		if (paras.isEmpty()) return Double.NaN;
		double height = 0, after = 0;
		for (int i = 0; i < paras.size(); i++) {
			Element para = paras.get(i);
			double pitch = linePitchPt(para);
			if (pitch <= 0) return Double.NaN;
			String start = para.getAttribute("start-indent").trim();
			double avail = measure - inset - (start.isEmpty() ? 0 : lengthPt(start))
					- lengthPt(para.getAttribute("end-indent"));
			int lines = filledLines(para, avail, lengthPt(para.getAttribute("text-indent")));
			if (lines < 0) return Double.NaN;
			double before = spaceBeforePt(para);
			if (i == 0) {
				if (drawn || "retain".equals(para.getAttribute("space-before.conditionality"))) height += before;
			} else {
				height += Math.max(before, after);
			}
			height += lines * pitch;
			after = spacePt(para, "space-after");
		}
		if ("retain".equals(paras.get(paras.size() - 1).getAttribute("space-after.conditionality"))) height += after;
		return height;
	}

	/**
	 * How many lines a paragraph's text fills at this width, its first line shorter by {@code firstIndent}: its words
	 * (what lies between spaces) in the font and size each is set in, a line taking words while they fit; at least
	 * one.  -1 where the paragraph holds anything but text in inlines, or a font isn't known.  @since 17.3.8
	 */
	private static int filledLines(Element para, double avail, double firstIndent) {
		if (avail <= 0) return -1;
		List<double[]> glyphs = new ArrayList<double[]>(); // width, 1 where a space
		if (!collectGlyphs(para, para, glyphs)) return -1;
		int lines = 1;
		double line = 0, word = 0, spaces = 0, room = avail - firstIndent;
		for (int i = 0; i <= glyphs.size(); i++) {
			boolean end = i == glyphs.size();
			if (!end && glyphs.get(i)[1] == 0) {
				word += glyphs.get(i)[0];
				continue;
			}
			// a word's end: on this line if it fits after the spaces before it, else the next line's first
			if (word > 0) {
				if (line > 0 && line + spaces + word > room + 0.01) {
					lines++;
					room = avail;
					line = word;
				} else {
					line += spaces + word;
				}
				spaces = 0;
				word = 0;
			}
			if (!end) spaces += glyphs.get(i)[0];
		}
		return lines;
	}

	private static boolean collectGlyphs(Element para, Node at, List<double[]> out) {
		for (Node n = at.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) {
				Element child = (Element) n;
				if (takesNoSpace(child)) continue;
				if (!isFo(child, "inline") && !isFo(child, "wrapper")) return false;
				if (!collectGlyphs(para, child, out)) return false;
			} else if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				String text = n.getNodeValue();
				if (text.isEmpty()) continue;
				String family = null, size = null, weight = null;
				for (Node p = n.getParentNode(); p instanceof Element; p = p.getParentNode()) {
					Element e = (Element) p;
					if (family == null && e.getAttribute("font-family").length() > 0) family = e.getAttribute("font-family");
					if (size == null && e.getAttribute("font-size").length() > 0) size = e.getAttribute("font-size");
					if (weight == null && e.getAttribute("font-weight").length() > 0) weight = e.getAttribute("font-weight");
					if (e == para) break;
				}
				double sizePt = size == null ? 0 : lengthPt(size);
				org.docx4j.fonts.PhysicalFont pf = family == null ? null : ConversionFonts.physicalFontNamed(family);
				if (pf == null || sizePt <= 0) return false;
				if ("bold".equals(weight) || "700".equals(weight)) {
					org.docx4j.fonts.PhysicalFont bold = org.docx4j.fonts.PhysicalFonts.getBoldForm(pf);
					if (bold != null) pf = bold;
				}
				org.docx4j.fonts.fop.fonts.Typeface tf = org.docx4j.fonts.TextMeasurer.typeface(pf);
				for (int i = 0; i < text.length(); ) {
					int cp = text.codePointAt(i);
					i += Character.charCount(cp);
					if (cp == '\n' || cp == '\r') continue;
					boolean space = cp == ' ' || cp == '\t';
					out.add(new double[] { org.docx4j.fonts.TextMeasurer.glyphWidthPt(tf, cp, sizePt), space ? 1 : 0 });
				}
			}
		}
		return true;
	}

	/**
	 * A DrawingML shape which does not fit its text ({@code a:noAutofit}) shows what of its text lies inside its
	 * bounds: Word clips the rest.  Measured on issue 705's item 2 (Word round dx17-i705-w1, Word 16.0.20326): a box one
	 * line high whose text takes two has the second line's glyphs in its PDF, under a clip at the shape's bounds;
	 * until 17.3.8 docx4j painted that line below the box, over what followed.
	 *
	 * <p>The clip is the shape's bounds, not its text area: FOP clips a container with {@code overflow="hidden"} at
	 * its content rectangle, and the text container's is the shape less its insets, where a line's descenders stand
	 * in the bottom inset as a matter of course.  So the paragraphs move into a container of their own, at the text
	 * area as before, inside one at the shape's bounds which clips; the shape's drawing, which may reach past its
	 * bounds (a line's outer half, an effect), stays outside both.  Last of the text box passes, the others reading
	 * the paragraphs as the text container's children.  @since 17.3.8</p>
	 */
	static void clipTextBoxes(Document doc) {
		for (Element box : elements(doc, "block-container")) {
			String fit = box.getAttribute(HINT_TEXTBOX_FIT);
			if (fit.isEmpty()) continue;
			box.removeAttribute(HINT_TEXTBOX_FIT);
			String[] parts = fit.trim().split("\\s+");
			if (parts.length != 3 || !"clip".equals(parts[0])) continue;
			double w = lengthPt(parts[1]), h = lengthPt(parts[2]);
			if (w <= 0 || h <= 0 || !box.hasAttribute("height") || !box.hasAttribute("width")) continue;
			List<Node> text = new ArrayList<Node>();
			for (Node n = box.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (!isDrawingOf(n)) text.add(n);
			}
			boolean any = false;
			for (Node n : text) any |= n instanceof Element;
			if (!any) continue;
			double paddingTop = lengthPt(box.getAttribute("padding-top"));
			Element clip = doc.createElementNS(FO_NS, "fo:block-container");
			clip.setAttribute("absolute-position", "absolute");
			clip.setAttribute("top", pt(-paddingTop));
			clip.setAttribute("left", "0pt");
			clip.setAttribute("width", pt(w));
			clip.setAttribute("height", pt(h));
			clip.setAttribute("overflow", "hidden");
			Element area = doc.createElementNS(FO_NS, "fo:block-container");
			area.setAttribute("absolute-position", "absolute");
			area.setAttribute("top", pt(paddingTop));
			area.setAttribute("left", "0pt");
			area.setAttribute("width", box.getAttribute("width"));
			area.setAttribute("height", box.getAttribute("height"));
			area.setAttribute("overflow", "visible");
			if (box.hasAttribute("display-align")) area.setAttribute("display-align", box.getAttribute("display-align"));
			for (Node n : text) area.appendChild(n);
			clip.appendChild(area);
			box.appendChild(clip);
		}
	}

	/** Pagination properties FOP must not see inside a positioned container. */
	private static final String[] PAGINATION = { "break-before", "break-after",
			"keep-together", "keep-together.within-page", "keep-with-next",
			"keep-with-next.within-page", "keep-with-previous", "keep-with-previous.within-page" };

	private static void dropPagination(Element el) {
		for (String name : PAGINATION) el.removeAttribute(name);
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) dropPagination((Element) n);
		}
	}

	/** The block's own space (space-before or space-after) in points (its optimum where only that is
	 *  given), 0 where it states none.  @since 17.3.5 */
	private static double spacePt(Element block, String space) {
		String v = block.getAttribute(space);
		if (v.isEmpty()) v = block.getAttribute(space + ".optimum");
		if (v.isEmpty() || !v.trim().matches("-?[0-9]*\\.?[0-9]+(pt|in|mm|cm|px)?")) return 0;
		return lengthPt(v.trim());
	}

	/** The block's own space-before in points (its optimum where only that is given), 0 where
	 *  it states none.  @since 17.3.1 */
	private static double spaceBeforePt(Element block) {
		String v = block.getAttribute("space-before");
		if (v.isEmpty()) v = block.getAttribute("space-before.optimum");
		if (v.isEmpty() || !v.trim().matches("-?[0-9]*\\.?[0-9]+(pt|in|mm|cm|px)?")) return 0;
		return lengthPt(v.trim());
	}

	/**
	 * How far above its paragraph's content top Word places the top a text-relative VML
	 * box (mso-position-vertical-relative text, or nothing stated) is measured from: the
	 * paragraph's space-before less what the previous paragraph's space-after covers of it,
	 * and the paragraph's top border with the padding inside it.  Word counts a
	 * paragraph's space-after as that paragraph's, the next one's space-before only where
	 * it is the larger, so the next paragraph's top lies below the previous one's
	 * space-after; and the border lies inside the paragraph, the text below it.
	 *
	 * <p>Measured on vml-box-anchor-reference (boxes at margin-top 10pt in paragraphs with
	 * 18pt of space-before): Word's box-to-anchor baseline offset -9.60 with no border and
	 * a previous space-after of 0; 6.00pt lower where the previous paragraph has 6pt
	 * after; 1.95pt higher with a 1pt top border 1pt off the text (the line moving down by
	 * the same); the two together add.  docx4j's was -9.62 in all eight.  Corpus document
	 * 4083's check marks, a question heading's box over the next table's first cell,
	 * after a paragraph with 6pt after: Word's X 6.0pt lower than docx4j's with no border,
	 * 4.2 with one.  Where the previous space-after is the larger, none of the
	 * space-before is counted (not measured).</p>
	 *
	 * @since 17.3.6
	 */
	private static double textRelativeTop(Element para) {
		return textRelativeSpace(para) + topBorderAndPadding(borderOwner(para));
	}

	/** The block holding the paragraph's top border: itself, or the borders/shading container
	 *  holding it first (syncContainerSpacing).  @since 17.3.6 */
	private static Element borderOwner(Element para) {
		Node parent = para.getParentNode();
		if (topBorderAndPadding(para) == 0 && parent instanceof Element && isFo((Element) parent, "block")
				&& !((Element) parent).hasAttribute(HINT_PSTYLE) && firstElementChild((Element) parent) == para) {
			return (Element) parent;
		}
		return para;
	}

	/** The space-before part of {@link #textRelativeTop}.  @since 17.3.6 */
	private static double textRelativeSpace(Element para) {
		Element outer = borderOwner(para);
		/* The document's first paragraph has none of its HTML auto spacing before (retainSpaceBeforeAtFlowStart,
		 * which runs after the anchoring passes, takes it off): there is nothing to step back over.  @since 17.3.8 */
		if (opensFlow(outer) && isAutoSpaceBefore(outer)) {
			Node flow = outer.getParentNode();
			while (flow instanceof Element && !isFo((Element) flow, "flow")) flow = flow.getParentNode();
			if (flow != null && flow == outer.getOwnerDocument().getElementsByTagNameNS(FO_NS, "flow").item(0)) return 0;
		}
		double before = Math.max(spaceBeforePt(para), outer == para ? 0 : spaceBeforePt(outer));
		return Math.max(0, before - previousSpaceAfter(outer));
	}

	/** A block's top border width and the padding inside it, in points; 0 where it has no
	 *  top border (a shading container's padding is not a border's).  @since 17.3.6 */
	private static double topBorderAndPadding(Element block) {
		String style = block.getAttribute("border-top-style").trim();
		if (style.isEmpty() || "none".equals(style) || "hidden".equals(style)) return 0;
		double width = lengthPt(block.getAttribute("border-top-width"));
		if (width <= 0) return 0;
		return width + lengthPt(block.getAttribute("padding-top"));
	}

	/** The space-after of the paragraph before this block in its flow: the previous
	 *  sibling's own, or, for a container or list-block that states none, its last
	 *  paragraph's; 0 for a table or where nothing precedes.  @since 17.3.6 */
	private static double previousSpaceAfter(Element block) {
		Node n = block.getPreviousSibling();
		while (n != null && !(n instanceof Element)) n = n.getPreviousSibling();
		if (n == null) return 0;
		Element prev = (Element) n;
		if (!isFo(prev, "block") && !isFo(prev, "list-block")) return 0;
		double after = spacePt(prev, "space-after");
		if (after > 0 || prev.hasAttribute(HINT_PSTYLE)) return after;
		Element last = null;
		for (Element b : descendants(prev, "block")) {
			if (b.hasAttribute(HINT_PSTYLE)) last = b;
		}
		return last == null ? 0 : spacePt(last, "space-after");
	}

	/** The block the text box belongs to: the nearest ancestor fo:block. */
	private static Element enclosingBlock(Element el) {
		Node n = el.getParentNode();
		while (n instanceof Element) {
			Element e = (Element) n;
			if (isFo(e, "block")) return e;
			if (isFo(e, "flow") || isFo(e, "static-content") || isFo(e, "table-cell")) return null;
			n = n.getParentNode();
		}
		return null;
	}

	/** The paragraph's fo:block (the nearest ancestor stamped with the pstyle hint). */
	private static Element enclosingParagraph(Element el) {
		Node n = el.getParentNode();
		while (n instanceof Element) {
			Element e = (Element) n;
			if (isFo(e, "block") && e.hasAttribute(HINT_PSTYLE)) return e;
			if (isFo(e, "flow") || isFo(e, "static-content")) return null;
			n = n.getParentNode();
		}
		return null;
	}

	/** Whether the paragraph is one of a header's or footer's own (not in a table it holds) and
	 *  paints nothing but floating drawings - the paragraphs the extent pre-pass empties
	 *  (FOPAreaTreeHelper.FloatingDrawingRemover: text, a field or a symbol paints; a tab, a
	 *  positional tab or a line break does not).  @since 17.3.1 */
	private static boolean anchorOnlyHeaderFooterParagraph(Element para) {
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.headerExtent.ignoreFloatingObjects", true)) return false;
		boolean inRegion = false;
		for (Node n = para.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			Element e = (Element) n;
			if (isFo(e, "table-cell") || isFo(e, "flow") || isFo(e, "footnote-body")) return false;
			if (isFo(e, "static-content")) {
				String flow = e.getAttribute("flow-name");
				inRegion = flow.startsWith("xsl-region-before") || flow.startsWith("xsl-region-after");
				break;
			}
		}
		return inRegion && !paintsBesideAnchors(para);
	}

	/** Whether anything under the node paints other than an anchored picture (one still carrying
	 *  its anchor hint, or one already positioned in a container of its own). */
	private static boolean paintsBesideAnchors(Node n) {
		for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c.getNodeType() == Node.TEXT_NODE || c.getNodeType() == Node.CDATA_SECTION_NODE) {
				if (c.getNodeValue() != null && c.getNodeValue().trim().length() > 0) return true;
				continue;
			}
			if (!(c instanceof Element)) continue;
			Element e = (Element) c;
			if (isFo(e, "external-graphic") || isFo(e, "instream-foreign-object")) {
				if (e.getAttribute(HINT_ANCHOR).length() > 0) continue; // floating
				return true;
			}
			if (isFo(e, "block-container") || isFo(e, "float")) continue; // already out of the flow
			if (isFo(e, "leader")) continue; // a tab or a positional tab
			if (isFo(e, "inline") || isFo(e, "basic-link") || isFo(e, "wrapper")
					|| isFo(e, "bidi-override") || isFo(e, "block")) {
				if (paintsBesideAnchors(e)) return true;
				continue;
			}
			return true; // page-number, citation, character, ...
		}
		return false;
	}

	/** FOP lays out side floats only in the main flow's blocks, and not in a
	 *  multi-column region, where it drops them silently ({@link #columnCount}). */
	private static boolean floatsAllowed(Element para) {
		Node n = para.getParentNode();
		while (n instanceof Element) {
			Element e = (Element) n;
			if (isFo(e, "flow")) return columnCount(para) <= 1;
			if (isFo(e, "table-cell") || isFo(e, "static-content") || isFo(e, "footnote-body")
					|| isFo(e, "float") || isFo(e, "block-container") || isFo(e, "inline-container")) return false;
			n = n.getParentNode();
		}
		return false;
	}

	/**
	 * The number of columns the region body this element is laid out in has, from the
	 * page master its page-sequence names; 1 where it cannot be worked out.
	 *
	 * <p>FOP drops an {@code fo:float} in a multi-column region silently - it paints
	 * neither the float's content nor an indent for it (&#xa7;10) - so a wrapped picture
	 * or table there takes the no-float treatment ([&#xa7;9.1]) instead.  Measured on a
	 * landscape two-column document whose 87.75 x 48pt logo is a {@code wrapTight}
	 * anchored picture: {@code mutool draw -F trace} counts two images on Word's page 1
	 * and one on ours - the float was never painted at all.</p>
	 *
	 * @since 17.1.0
	 */
	static int columnCount(Element el) {
		Element rb = regionBody(el);
		if (rb == null) return 1;
		String n = rb.getAttribute("column-count");
		try {
			return n.length() == 0 ? 1 : Math.max(1, Integer.parseInt(n.trim()));
		} catch (NumberFormatException e) {
			return 1;
		}
	}

	/**
	 * The width of one column of the region body this element is laid out in, in points:
	 * the body width less the gaps, divided by the column count.  0 where it cannot be
	 * worked out (so the caller keeps the section's text column, which is what the
	 * anchor hints carry).
	 *
	 * <p>Word measures a {@code relativeFrom="column"} offset, and decides what fits
	 * beside an object, in the column the object is anchored in - not in the section's
	 * whole text column.  It is what tells an object anchored in a <em>later</em> column
	 * from one in this one ([&#xa7;9.1]); the 60% and 90% share tests do not arise in a
	 * multi-column region, where a wrapped object is always positioned.</p>
	 *
	 * @since 17.1.0
	 */
	static double columnWidthPt(Element el) {
		Element rb = regionBody(el);
		if (rb == null) return 0;
		int columns = columnCount(el);
		if (columns <= 1) return 0;
		Node spmNode = rb.getParentNode();
		if (!(spmNode instanceof Element)) return 0;
		Element spm = (Element) spmNode;
		double width = lengthPt(spm.getAttribute("page-width"))
				- lengthPt(spm.getAttribute("margin-left")) - lengthPt(spm.getAttribute("margin-right"))
				- lengthPt(rb.getAttribute("margin-left")) - lengthPt(rb.getAttribute("margin-right"));
		if (width <= 0) return 0;
		double gap = lengthPt(rb.getAttribute("column-gap"));
		double col = (width - (columns - 1) * gap) / columns;
		return col > 0 ? col : 0;
	}

	/**
	 * A table-of-contents entry's stretching leader ends on the entry's own right dot
	 * stop, not on the paragraph's right indent.
	 *
	 * <p>{@code text-align-last="justify"} stretches the leader to the block's
	 * end-indent.  Word stretches it to the stop the tab reaches, and where that stop
	 * lies outside the text column Word lets the entry overhang the margin.  Measured on
	 * an A4 document with 72pt margins - a right edge at x=523.35 - whose TOC1 style
	 * declares a right dot stop at 9350 twips (x=539.5): all 308 of Word's entry lines
	 * end at 539.6 where ours ended at 523.3, and being 16.2pt short of Word's measure
	 * six entries took two lines where Word takes one.  9 documents of three corpora
	 * declare a TOC stop more than 2pt from their text column; in the rest the stop is
	 * the right edge and nothing changes.</p>
	 *
	 * <p>Only in the flow: inside a table cell the block's reference area is the cell,
	 * which the stop - measured from the page's left margin - says nothing about.</p>
	 *
	 * @since 17.1.0
	 */
	static void tocLeaderEndIndent(Document doc) {
		for (Element block : elements(doc, "block")) {
			String hint = block.getAttribute(HINT_TOC_STOP);
			if (hint == null || hint.length() == 0) continue;
			if (insideTableCell(block)) continue;
			double stopPt;
			try {
				stopPt = Integer.parseInt(hint) / 20d;
			} catch (NumberFormatException e) {
				continue;
			}
			double measure = textColumnWidthPt(block);
			if (measure <= 0) continue;
			double want = measure - stopPt;
			double have = lengthPt(block.getAttribute("end-indent"));
			if (want > have - 2) continue;
			/* Only ever *out*, never in.  A paragraph may declare several stops and this is
			 * the first of them; where it is well inside the text column the entry's dots
			 * still run to the right indent, because a later stop - or the right indent
			 * itself - is what the entry's tab reaches.  Measured: pulling the end-indent
			 * in fired on 72 blocks of one corpus document (end-indent="245.25pt" on a
			 * 490pt measure) and cost it 0.025 of line parity, where letting the line
			 * overhang costs nothing where the stop is inside. */
			// the entry may overhang the margin, but not run off the page
			double margin = pageMarginRightPt(block);
			block.setAttribute("end-indent", pt(Math.max(want, -margin)));
		}
	}

	/** The width of the section's text column, before any column division. */
	private static double textColumnWidthPt(Element el) {
		Element rb = regionBody(el);
		if (rb == null) return 0;
		Node spmNode = rb.getParentNode();
		if (!(spmNode instanceof Element)) return 0;
		Element spm = (Element) spmNode;
		return lengthPt(spm.getAttribute("page-width"))
				- lengthPt(spm.getAttribute("margin-left")) - lengthPt(spm.getAttribute("margin-right"))
				- lengthPt(rb.getAttribute("margin-left")) - lengthPt(rb.getAttribute("margin-right"));
	}

	/** The page master's own right margin, which is how far a line may overhang. */
	private static double pageMarginRightPt(Element el) {
		Element rb = regionBody(el);
		if (rb == null || !(rb.getParentNode() instanceof Element)) return 0;
		return lengthPt(((Element) rb.getParentNode()).getAttribute("margin-right"));
	}

	/** The fo:region-body of the page master this element's page-sequence names.
	 *
	 *  <p>Walked from the fo:layout-master-set's own children rather than looked up with
	 *  getElementsByTagNameNS: this is called once per anchored object, and a
	 *  document-wide scan is re-walked from scratch each time, since the pass that calls
	 *  it is moving elements about (Xerces invalidates its NodeList cache on every
	 *  change).  Measured on a 335-page mail merge of 2345 text boxes, the scan turned
	 *  the export from under 300s into over 600s.</p> */
	/**
	 * Whether the whole of a positioned object lies off the paper, where Word paints
	 * <b>nothing at all</b> - not a clipped edge, not a glyph.
	 *
	 * <p>Measured on the {@code footer-offpage-shape} probe, whose footer holds three bare
	 * {@code w:pict}/{@code v:rect} shapes with
	 * {@code mso-position-vertical-relative:text} at {@code margin-top} 900pt, 719.35pt
	 * and -300pt on an A4 page (595.44 x 841.92, 72pt margins).  Read page by page with
	 * {@code mutool draw -F trace} and {@code pdftotext}, Word's PDF carries <b>not one
	 * glyph</b> of the 900pt shape (past the paper's whole height) or of the 719.35pt one
	 * (past the paper's foot), on any of its three pages, while the -300pt shape - the
	 * same shape, on the page - is drawn on all three at y = 493.6, and the footer's own
	 * line at 766.52.  So the omission is about position, not about bare VML.  docx4j
	 * painted all three: the two off-page shapes at 657.1pt and 824.3pt below the page
	 * bottom, six text lines no page of Word's has.</p>
	 *
	 * <p><b>"Off" is the paper's edge</b>, not the margin: the -300pt shape is drawn where
	 * it overprints the body text, far above the footer it is anchored in, and Word draws
	 * it whole.  The test is therefore against 0 and the page height.</p>
	 *
	 * <p><b>Wholly, as a number.</b> A page-relative object is exact: its top is its own
	 * offset, so it is off when {@code top >= pageHeight} or {@code top + height <= 0}.  A
	 * <em>paragraph</em>-relative object (which is what Word writes for a footer shape) has
	 * no known y before layout - except in a header or footer, where the region bounds it:
	 * a footer's paragraph begins at or below the body's bottom edge, so the shape's top is
	 * at least {@code pageHeight - marginBottom + offset} and the shape is off the page when
	 * {@code offset >= marginBottom}; a header's begins at or above the body's top edge, so
	 * the shape's bottom is at most {@code marginTop + offset + height} and it is off when
	 * that is {@code <= 0}.  Both are bounds on the side that makes the answer certain: a
	 * shape this predicate suppresses cannot be on the page.  In the body, where no bound
	 * is available, nothing is suppressed.</p>
	 *
	 * <p><b>A partly-off shape is left alone</b>, and the golden does not settle what Word
	 * does with one - none of its three shapes straddles an edge.  Word clips (the reading
	 * of item 12 is "the fix is a clip, not a reposition"), and so does every PDF viewer:
	 * content outside the media box is not shown, so painting a straddling shape whole
	 * gives Word's picture of it.  Only the certainly-invisible are dropped.</p>
	 *
	 * @param el the object's own element, still in the tree
	 * @param pageY whether its offset is measured from the page's top
	 * @param off that offset in points
	 * @param h the object's height in points
	 * @since 17.2.0 (CR-001 batch 47 item 2)
	 */
	private static boolean whollyOffThePage(Element el, boolean pageY, double off, double h) {
		Element rb = regionBody(el);
		if (rb == null || !(rb.getParentNode() instanceof Element)) return false;
		double pageH = lengthPt(((Element) rb.getParentNode()).getAttribute("page-height"));
		if (pageH <= 0) return false;
		if (pageY) return off >= pageH || off + h <= 0;
		String flow = staticContentFlowName(el);
		if (flow == null) return false; // in the body: the paragraph's y is not known here
		if (flow.startsWith("xsl-region-after")) {
			double marginBottom = lengthPt(rb.getAttribute("margin-bottom"));
			return marginBottom > 0 && off >= marginBottom;
		}
		if (flow.startsWith("xsl-region-before")) {
			double marginTop = lengthPt(rb.getAttribute("margin-top"));
			return marginTop > 0 && marginTop + off + h <= 0;
		}
		return false;
	}

	/** The {@code flow-name} of the {@code fo:static-content} this element is in - a header
	 *  or footer region - or null where it is in the body.  @since 17.2.0 */
	private static String staticContentFlowName(Element el) {
		for (Node n = el; n instanceof Element; n = n.getParentNode()) {
			Element e = (Element) n;
			if (isFo(e, "static-content")) {
				String flow = e.getAttribute("flow-name");
				return flow.length() == 0 ? null : flow;
			}
			if (isFo(e, "flow")) return null;
		}
		return null;
	}

	/** The element's one child element, or null where it has none or more than one.  @since 17.3.9 */
	private static Element onlyChildElement(Element el) {
		Element only = null;
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			if (only != null) return null;
			only = (Element) n;
		}
		return only;
	}

	private static Element regionBody(Element el) {
		Element sequence = null;
		for (Node n = el; n instanceof Element; n = n.getParentNode()) {
			if (isFo((Element) n, "page-sequence")) { sequence = (Element) n; break; }
		}
		if (sequence == null || !(sequence.getParentNode() instanceof Element)) return null;
		Element masters = firstChildElement((Element) sequence.getParentNode(), "layout-master-set");
		if (masters == null) return null;
		String name = sequence.getAttribute("master-reference");
		for (int hop = 0; hop < 3 && name.length() > 0; hop++) {
			Element master = masterNamed(masters, "simple-page-master", name);
			if (master != null) return firstChildElement(master, "region-body");
			// a page-sequence-master: follow its first alternative
			Element sequenceMaster = masterNamed(masters, "page-sequence-master", name);
			if (sequenceMaster == null) return null;
			String next = null;
			for (String kind : new String[] { "conditional-page-master-reference",
					"single-page-master-reference", "repeatable-page-master-reference" }) {
				for (Element ref : descendants(sequenceMaster, kind)) {
					if (ref.getAttribute("master-reference").length() > 0) {
						next = ref.getAttribute("master-reference");
						break;
					}
				}
				if (next != null) break;
			}
			if (next == null) return null;
			name = next;
		}
		return null;
	}

	/** The page body's height in points, from the page master the element's page-sequence
	 *  names (its first alternative): the page height less the master's and the body's top
	 *  and bottom margins, as stated.  -1 where it cannot be worked out.  @since 17.3.1 */
	static double bodyHeightPt(Element el) {
		Element rb = regionBody(el);
		if (rb == null || !(rb.getParentNode() instanceof Element)) return -1;
		Element spm = (Element) rb.getParentNode();
		double h = lengthPt(spm.getAttribute("page-height"))
				- lengthPt(spm.getAttribute("margin-top")) - lengthPt(spm.getAttribute("margin-bottom"))
				- lengthPt(rb.getAttribute("margin-top")) - lengthPt(rb.getAttribute("margin-bottom"));
		return h > 0 ? h : -1;
	}

	/** The page body's width in points, as {@link #bodyHeightPt} works out its height: the
	 *  section's text column where it has one column.  -1 where it cannot be worked out.
	 *  @since 17.3.6 */
	static double bodyWidthPt(Element el) {
		Element rb = regionBody(el);
		if (rb == null || !(rb.getParentNode() instanceof Element)) return -1;
		Element spm = (Element) rb.getParentNode();
		double w = lengthPt(spm.getAttribute("page-width"))
				- lengthPt(spm.getAttribute("margin-left")) - lengthPt(spm.getAttribute("margin-right"))
				- lengthPt(rb.getAttribute("margin-left")) - lengthPt(rb.getAttribute("margin-right"));
		return w > 0 ? w : -1;
	}

	/** A child of fo:layout-master-set of this kind, with this master-name. */
	private static Element masterNamed(Element masters, String localName, String name) {
		for (Node n = masters.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if (isFo(el, localName) && name.equals(el.getAttribute("master-name"))) return el;
		}
		return null;
	}

	static String pt(double v) {
		String s = String.format(java.util.Locale.ROOT, "%.2f", v);
		if (s.endsWith("0")) s = s.substring(0, s.length() - 1);
		if (s.endsWith("0")) s = s.substring(0, s.length() - 1);
		if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
		if (s.equals("-0")) s = "0";
		return s + "pt";
	}

	/**
	 * Word stacks the whole width of a table's outer top and bottom borders outside its rows,
	 * where FOP's collapsing border model keeps half of each inside the table and lets the
	 * other half spill over the block before (and after) it.  Measured on the
	 * table-outer-border-stack probe (two auto-height rows of one exact 14pt line, single
	 * borders at sz 4 to 24, with and without inside borders): Word's baseline gaps are 14 + w
	 * above the first row and below the last (16.80 / 17.04 for 3pt), docx4j's were 14 + w/2
	 * (15.44), so every bordered table was one border width short; corpus document 9919, sz 6
	 * borders, was 0.33-0.37pt short above and below each table.
	 *
	 * <p>The table goes in a block whose padding is half the outer border's width, top and
	 * bottom: the table, its border with it, starts that much lower, so the border is drawn
	 * from where the block before ends, as Word draws it, and the text below it is where
	 * Word's is.  Padding on the fo:table itself is not honoured in the collapsing model
	 * (FOP warns and ignores it), and space-before would be resolved against the space-after
	 * before it.  The table's breaks, keeps and spaces move to the block, so a page break
	 * still falls before the padding.  The width is the collapsed one: the widest of the
	 * table's border and the first row's cells' (the last row's, and of cells spanning into
	 * it, below).</p>
	 *
	 * <p>Not where that row is exact: Word's exact height is the whole row, borders included
	 * ({@link #clipExactRows}), and FOP's pitch already agrees.  A row at least a height
	 * ({@code w:hRule="atLeast"}) is padded as an auto-height one is: measured on the
	 * table-outer-border-atleast probe, Word adds the whole of the top, inside and bottom
	 * borders outside the rows whether the minimum governs (rows at least 20pt holding a 14pt
	 * line: 14 + 20 + 20 + 3w before to after, 63.14 at sz 24) or the line does.  Not a table
	 * in the separate model ({@code w:tblCellSpacing}), whose borders FOP keeps inside it.
	 * Property {@code docx4j.convert.out.fo.wordLayout.tableOuterBorders}.</p>
	 *
	 * @since 17.3.1
	 */
	static void outerBordersOutsideTables(Document doc) {
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.tableOuterBorders", true)) return;
		for (Element table : elements(doc, "table")) {
			if (!"collapse".equals(table.getAttribute("border-collapse"))) continue;
			List<Element> rows = new ArrayList<>();
			Element footer = null;
			for (Element part : childElements(table)) {
				if (isFo(part, "table-header") || isFo(part, "table-body")) {
					for (Element row : childElements(part)) if (isFo(row, "table-row")) rows.add(row);
				} else if (isFo(part, "table-footer")) {
					footer = part;
				}
			}
			if (footer != null) {
				for (Element row : childElements(footer)) if (isFo(row, "table-row")) rows.add(row);
			}
			if (rows.isEmpty()) continue;
			Element first = rows.get(0), last = rows.get(rows.size() - 1);
			double top = 0, bottom = 0;
			if (!exactRow(first)) {
				top = outerBorderPt(table, "top");
				for (Element cell : childElements(first)) {
					if (isFo(cell, "table-cell")) top = Math.max(top, outerBorderPt(cell, "top"));
				}
			}
			if (!exactRow(last)) {
				bottom = outerBorderPt(table, "bottom");
				// the last row's cells, and those of earlier rows spanning down into it
				Element lastPart = (Element) last.getParentNode();
				List<Element> partRows = new ArrayList<>();
				for (Element row : childElements(lastPart)) if (isFo(row, "table-row")) partRows.add(row);
				for (int i = 0; i < partRows.size(); i++) {
					for (Element cell : childElements(partRows.get(i))) {
						if (!isFo(cell, "table-cell")) continue;
						int span = Math.max(1, intOrZero(cell.getAttribute("number-rows-spanned")));
						if (i + span >= partRows.size()) bottom = Math.max(bottom, outerBorderPt(cell, "bottom"));
					}
				}
			}
			if (top <= 0 && bottom <= 0) continue;
			Element wrapper = doc.createElementNS(FO_NS, "fo:block");
			if (top > 0) wrapper.setAttribute("padding-top", pt(top / 2));
			if (bottom > 0) wrapper.setAttribute("padding-bottom", pt(bottom / 2));
			org.w3c.dom.NamedNodeMap attrs = table.getAttributes();
			for (int i = attrs.getLength() - 1; i >= 0; i--) {
				org.w3c.dom.Attr a = (org.w3c.dom.Attr) attrs.item(i);
				String name = a.getName();
				if (name.startsWith("break-") || name.startsWith("keep-with-")
						|| name.startsWith("space-before") || name.startsWith("space-after")
						|| name.equals("margin-top") || name.equals("margin-bottom") || name.equals("span")) {
					wrapper.setAttribute(name, a.getValue());
					table.removeAttribute(name);
				}
			}
			table.getParentNode().replaceChild(wrapper, table);
			wrapper.appendChild(table);
		}
	}

	/** Whether a row's height is exact ({@link #HINT_ROW_EXACT}), borders included.  @since 17.3.1 */
	private static boolean exactRow(Element row) {
		return row.getAttribute(HINT_ROW_EXACT).length() > 0;
	}

	/** The width of a border edge an FO states, in points; 0 where its style draws nothing. */
	private static double outerBorderPt(Element el, String edge) {
		String style = el.getAttribute("border-" + edge + "-style");
		if (style.length() == 0 || "none".equals(style) || "hidden".equals(style)) return 0;
		double w = lengthPt(el.getAttribute("border-" + edge + "-width"));
		return w > 0 ? w : 0;
	}

	/** "docx4j-row-exact" on a table-row (TrHeight): the row must be exactly that tall. */
	public static final String HINT_ROW_EXACT = "docx4j-row-exact";

	// ------------------------------------------------------------ 5. exact row heights

	/**
	 * FOP grows a row to its content whatever its height says; Word keeps an
	 * "exact" row at its height and draws the overflow over the following rows.
	 * Wrap each cell's content in a block-container of that height with
	 * overflow="hidden": the overflow is clipped rather than drawn, but the row and
	 * everything below it are where Word puts them.
	 *
	 * <p><b>Word's exact height is the whole row, borders included</b>, where FOP reads
	 * {@code height} on an {@code fo:table-row} as the cell's <em>content</em> height and
	 * advances to the next row by that plus the border it charges the cell - half of each
	 * collapsed border, all of a separate one.  So the height is reduced by that border
	 * allowance, and the block-container clipped to what is then left after the cell's
	 * padding.  Measured on the page-blank probe (32 rows of {@code w:trHeight w:val="400"
	 * w:hRule="exact"}, 0.5pt collapsed borders): Word's row pitch is 20.0pt (baselines
	 * 617.5 / 637.6 / 657.5 / 677.5) and docx4j's was 20.5 (630.3 / 650.8 / 671.3), 16pt
	 * over the page; FOP's area tree put the rows 20500mp apart for a 20000mp content
	 * height, and 20000mp apart once the height was 19500mp.  The same 0.5pt is the
	 * residual of the table-rowheight probe's two exact rows.  {@code w:hRule="atLeast"}
	 * rows are not touched: Word's own atLeast pitch tracks ours to 0.1pt.</p>
	 */
	static void clipExactRows(Document doc) {
		for (Element row : elements(doc, "table-row")) {
			String h = row.getAttribute(HINT_ROW_EXACT);
			row.removeAttribute(HINT_ROW_EXACT);
			if (h == null || h.length() == 0) continue;
			double heightPt = lengthPt(h);
			if (heightPt <= 0) continue;
			Element tbl = ancestorTable(row);
			// FOP charges a collapsed border half to each of the two cells it separates,
			// a separate border wholly to its own cell
			double share = tbl != null && "separate".equals(tbl.getAttribute("border-collapse")) ? 1 : 0.5;
			NodeList cells = row.getChildNodes();
			double content = heightPt;
			for (int i = 0; i < cells.getLength(); i++) {
				if (!(cells.item(i) instanceof Element) || !isFo((Element) cells.item(i), "table-cell")) continue;
				Element cell = (Element) cells.item(i);
				double borders = share * (lengthPt(cell.getAttribute("border-top-width"))
						+ lengthPt(cell.getAttribute("border-bottom-width")));
				double inner = heightPt - borders
						- lengthPt(cell.getAttribute("padding-top")) - lengthPt(cell.getAttribute("padding-bottom"));
				content = Math.min(content, heightPt - borders);
				Element container = doc.createElementNS(FO_NS, "fo:block-container");
				container.setAttribute("block-progression-dimension", org.docx4j.fonts.WordLineMetrics.format(Math.max(0.1, inner)));
				container.setAttribute("overflow", "hidden");
				while (cell.getFirstChild() != null) container.appendChild(cell.getFirstChild());
				cell.appendChild(container);
			}
			row.setAttribute("height", org.docx4j.fonts.WordLineMetrics.format(Math.max(0.1, content)));
		}
	}

	/**
	 * An {@code fo:table-cell} must hold at least one block: its content model is
	 * {@code marker* (%block;)+}, and FOP fails the whole export with
	 * "fo:table-cell is missing child elements" where it holds none.
	 *
	 * <p>A cell whose every paragraph is hidden text produces none: &#xa7;9.3's rule that
	 * a paragraph all of whose runs and whose mark are hidden leaves no line at all is
	 * right in the flow, but empties the cell.  Word prints the row with an empty cell -
	 * its height comes from the other cells - so an empty {@code fo:block}, which
	 * generates no line and so no height, is exactly what is wanted.  Measured: one
	 * document of a 103-document corpus has eleven such cells, and lost its whole
	 * export to them.</p>
	 *
	 * <p>{@code fo:flow} and {@code fo:static-content} have the same content model, and a
	 * document whose {@code w:docDefaults/w:rPrDefault/w:rPr} carries {@code w:vanish} -
	 * every run in it hidden - produces an empty flow.  FOP then fails the export, and
	 * the header/footer extent pre-pass, which runs the same pipeline over a trimmed
	 * copy, fails with it: measured, one corpus document was rendered with the
	 * half-page default extents that failure leaves behind, 35 pages for Word's 3.</p>
	 *
	 * <p>Since 17.3.8 every other formatting object whose content model is
	 * {@code marker* (%block;)+} as well: an {@code fo:block-container} (a cell's rotated
	 * text, {@link TableWriter#interposeBlockContainer}, where {@code w:hideMark} took out the
	 * cell's only paragraph, a single space; a text box or a frame with nothing to show), an
	 * {@code fo:list-item-body} or {@code fo:list-item-label}, an {@code fo:footnote-body}, an
	 * {@code fo:float}.  CR-089 round 2, classes K and L: nine documents of 10,000 lost their
	 * PDF to "fo:block-container is missing child elements" or the list-item-body's.</p>
	 *
	 * @since 17.1.0
	 */
	static void blockForEmptyCell(Document doc) {
		blockForEmptyContainers(doc, "table-cell");
		blockForEmptyContainers(doc, "flow");
		blockForEmptyContainers(doc, "static-content");
		// 17.3.8 (CR-089 K, L)
		blockForEmptyContainers(doc, "block-container");
		blockForEmptyContainers(doc, "list-item-label");
		blockForEmptyContainers(doc, "list-item-body");
		blockForEmptyContainers(doc, "footnote-body");
		blockForEmptyContainers(doc, "float");
	}

	private static void blockForEmptyContainers(Document doc, String localName) {
		for (Element cell : elements(doc, localName)) {
			boolean hasBlock = false;
			for (Node n = cell.getFirstChild(); n != null && !hasBlock; n = n.getNextSibling()) {
				if (!(n instanceof Element)) continue;
				Element child = (Element) n;
				hasBlock = isFo(child, "block") || isFo(child, "block-container")
						|| isFo(child, "table") || isFo(child, "list-block")
						|| isFo(child, "table-and-caption");
			}
			if (hasBlock) continue;
			cell.appendChild(doc.createElementNS(FO_NS, "fo:block"));
		}
	}

	/** Remove the hint attributes whether or not the rules ran (FOP must not see them). */
	/**
	 * Word's error text for a field whose bookmark is missing is the field result's
	 * formatting with bold toggled: measured on corpus document 8695's table of contents,
	 * the error is regular beside a bold TOC1 entry and bold beside a regular TOC2 one.
	 * The weight the text would have is only known here, where the block and every inline
	 * above it are in place.  @since 17.3.1
	 */
	static void fieldErrorWeights(Document doc) {
		for (Element inline : elements(doc, "inline")) {
			if (!inline.hasAttribute(HINT_FIELD_ERROR)) continue;
			inline.removeAttribute(HINT_FIELD_ERROR);
			Element holder = firstTextHolder(inline);
			if (holder == null) holder = inline;
			holder.setAttribute("font-weight", isBold(effectiveWeight(holder)) ? "normal" : "bold");
		}
	}

	/** the element directly holding the first non-blank text under this one, or null */
	private static Element firstTextHolder(Element e) {
		for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n.getNodeType() == Node.TEXT_NODE && n.getNodeValue().trim().length() > 0) return e;
			if (n instanceof Element) {
				Element found = firstTextHolder((Element) n);
				if (found != null) return found;
			}
		}
		return null;
	}

	private static String effectiveWeight(Element e) {
		for (Node n = e; n instanceof Element; n = n.getParentNode()) {
			String w = ((Element) n).getAttribute("font-weight");
			if (w.length() > 0) return w;
		}
		return "normal";
	}

	private static boolean isBold(String weight) {
		if ("bold".equals(weight) || "bolder".equals(weight)) return true;
		try {
			return Integer.parseInt(weight.trim()) >= 600;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	public static void stripHints(Document doc) {
		for (Element block : elements(doc, "block")) {
			block.removeAttribute(HINT_PSTYLE);
			block.removeAttribute(HINT_CONTEXTUAL);
			block.removeAttribute(HINT_GRID);
			block.removeAttribute(HINT_PSTYLE_DEFAULT);
			block.removeAttribute(HINT_PSTYLE_NORMAL);
			block.removeAttribute(HINT_AUTOSPACING);
			block.removeAttribute(HINT_LIST);
			block.removeAttribute(HINT_LIST_ID);
			block.removeAttribute(HINT_LINE_BOX);
			block.removeAttribute(HINT_BASELINE);
			block.removeAttribute(HINT_LINE_RULE);
			block.removeAttribute(HINT_LINE_MULTIPLE);
			block.removeAttribute(HINT_LABEL_ASCENT);
			block.removeAttribute(HINT_AUTO_CUT);
			block.removeAttribute(HINT_LABEL_SUFFIX);
			block.removeAttribute(TextEffectsFo.HINT_LABEL_ROOM);
			block.removeAttribute(HINT_COLUMN_BREAK);
			block.removeAttribute(HINT_BREAK_RUN);
			block.removeAttribute(HINT_BREAK_DIRECT);
			block.removeAttribute(HINT_TOC_STOP);
			block.removeAttribute(HINT_FRAME);
			for (String hint : TAB_HINTS) block.removeAttribute(hint);
			block.removeAttribute(org.docx4j.fonts.RunFontSelector.HINT_FONT);
		}
		// on any element: a fixup may have copied an inline's attributes elsewhere
		org.w3c.dom.NodeList all = doc.getElementsByTagName("*");
		for (int i = 0; i < all.getLength(); i++) ((Element) all.item(i)).removeAttribute(HINT_RSTYLE);
		for (Element leader : elements(doc, "leader")) {
			leader.removeAttribute(HINT_TAB);
			leader.removeAttribute(HINT_LABEL_GAP);
		}
		for (Element g : elements(doc, "external-graphic")) {
			for (String hint : ANCHOR_HINTS) g.removeAttribute(hint);
		}
		for (Element holder : elements(doc, "block-container")) holder.removeAttribute(HINT_PAINT);
		for (Element tbl : elements(doc, "table")) {
			for (String hint : TBLP_HINTS) tbl.removeAttribute(hint);
			tbl.removeAttribute(HINT_CONTENT_SIZED);
			tbl.removeAttribute(HINT_GRID_SHIFT);
			tbl.removeAttribute(HINT_BORDER_EDGE);
		}
		for (Element span : elements(doc, "inline")) {
			span.removeAttribute(org.docx4j.fonts.RunFontSelector.HINT_FONT);
		}
	}

	// ------------------------------------------------------------ 0b. auto spacing in lists

	/**
	 * Word drops HTML auto spacing between consecutive list items (measured:
	 * 14pt before the first item and after the last, 0 between items), the way
	 * contextual spacing works.
	 *
	 * <p><b>Between two items of one list, and each side by itself</b> (17.3.9).  Measured (round tier2, Word 365
	 * for Windows, Word for Mac within 0.25pt; Normal (Web) items, 12pt Aptos, single line 14.65): two lists one
	 * after the other (two w:numId, t2l01) have the automatic 14pt between them - the first list's last item and the
	 * second's first are 28.80 apart (148.85 and 177.65), their items 14.64 - where docx4j dropped it between any
	 * two list items (14.65: 163.54).  Items with automatic space after alone, their space before 0 (t2l04), are
	 * 14.64 apart with the 14pt after the last, where docx4j dropped the space only when both sides were automatic
	 * and gave 28.65 between every two.  Items with automatic space before and a stated 24pt after (t2l03) are
	 * 38.64 apart: the stated space stays.  A list is what its numbering continues (round tier2l2, XsltFOFunctions.listKey):
	 * two w:numId over one abstract numbering are one list (ln01, ln05), in Word for Windows also where the second
	 * restarts the count (ln02; Word for Mac sets two there); an item's level does not divide a list (ln04).</p>
	 *
	 * <p>Not inside a table cell: there Word keeps the 14pt between two list items,
	 * and after the last (see {@link #retainSpacingAtCellEdges}).  Measured on the
	 * {@code spacing-autospacing-cell-list} probe: two items with auto spacing in one
	 * cell sit 14.3pt apart, and the row after each list-item row begins 14.6-14.8pt
	 * below the item's last line, where a plain auto-spaced paragraph's row is followed
	 * at 1.2pt.  A corpus document of about a hundred such rows was 13.3pt a row short
	 * ([§3.5](word-layout-rules.md)).  @since 17.2.0</p>
	 */
	static void applyAutoSpacingBetweenListItems(Document doc) {
		for (Element flow : elements(doc, "flow")) autoSpacingAmong(flow);
		for (Element span : spanAllBlocks(doc)) autoSpacingAmong(span);
	}

	private static void autoSpacingAmong(Element container) {
		List<Element> paras = paragraphBlocks(container);
		for (int i = 0; i + 1 < paras.size(); i++) {
			Element a = paras.get(i), b = paras.get(i + 1);
			if (!"1".equals(a.getAttribute(HINT_LIST)) || !"1".equals(b.getAttribute(HINT_LIST))) continue;
			if (!a.getAttribute(HINT_LIST_ID).equals(b.getAttribute(HINT_LIST_ID))) continue; // two lists
			if (a.getAttribute(HINT_AUTOSPACING).indexOf('a') >= 0) a.setAttribute("space-after", "0pt");
			if (b.getAttribute(HINT_AUTOSPACING).indexOf('b') >= 0) b.setAttribute("space-before", "0pt");
		}
	}

	// ------------------------------------------------------------ 4. lists

	/**
	 * docx4j puts the paragraph's properties on the block inside
	 * fo:list-item-body, where FOP does not apply space-before/space-after (the
	 * list showed no spacing at all: measured 13.4pt before a list item with 14pt
	 * auto spacing, against Word's 27.8).  Move them to the fo:list-block, which
	 * is the flow-level object (one list item per list-block in docx4j's output),
	 * and give the label block the body's line-height so both sit on one line.
	 */
	static void fixLists(Document doc) {
		for (Element listBlock : elements(doc, "list-block")) {
			Element body = null, label = null;
			for (Element b : descendants(listBlock, "list-item-body")) { body = firstBlock(b); break; }
			for (Element l : descendants(listBlock, "list-item-label")) { label = firstBlock(l); break; }
			if (body == null) continue;
			for (String name : new String[] { "space-before", "space-after",
					"space-before.conditionality", "space-after.conditionality" }) {
				if (body.hasAttribute(name)) {
					listBlock.setAttribute(name, body.getAttribute(name));
					body.removeAttribute(name);
				}
			}
			if (label != null && !label.hasAttribute("line-height") && body.hasAttribute("line-height")) {
				label.setAttribute("line-height", body.getAttribute("line-height"));
				if (body.hasAttribute("font-size")) label.setAttribute("font-size", body.getAttribute("font-size"));
			}
		}
	}

	// ------------------------------------------------------------ 0. contextual spacing

	/**
	 * w:contextualSpacing ("Don't add space between paragraphs of the same style"):
	 * between two paragraphs of the same style, each one's flag takes away its own part
	 * of the gap - the first's its space after, the second's what its space before adds
	 * to that - and leaves the neighbour's (ECMA-376 17.3.1.9; measured, round ctx1:
	 * {@link #contextualSpacingAlong}).
	 * Neighbours are consecutive paragraphs in document order; a list item's paragraph
	 * is the block inside its list-item-body.
	 *
	 * <p><b>A table's cells are read through, in document order, with each row's end mark
	 * as a paragraph of the style Normal</b> (since 17.3.9).  The paragraph before a table
	 * is the neighbour of the first cell's first paragraph; a cell's last paragraph of the
	 * next cell's first; the last cell's last paragraph of the row's end mark, which is the
	 * neighbour of the next row's first paragraph, or of the paragraph after the table.
	 * Measured (round tier2, t2c01..t2c05, Word 365 for Windows, Word for Mac within 0.25pt;
	 * styles Ctx and Ctx2 = 10pt before and after, exact 12pt lines, w:contextualSpacing;
	 * a paragraph, a 2x2 table of two-paragraph cells, a paragraph):
	 * all Ctx (t2c01), the first cell's first baseline is 12.48 below the paragraph before
	 * (line + border: both spaces gone), column 2 starts level with it in row 1 and 10.08
	 * <em>above</em> column 1 in row 2 (172.61 against 182.69: column 1 follows the row mark
	 * and keeps its space before, column 2 follows column 1's last paragraph and loses it),
	 * and the paragraph after is 22.58 below the last row (its space before kept).  Cells Ctx
	 * between NoCtx or Ctx2 paragraphs (t2c03, t2c05) keep the space at the table's top; Ctx
	 * paragraphs round a NoCtx table (t2c04) keep theirs, where docx4j had paired them with
	 * each other across the table.</p>
	 *
	 * <p>The row's end mark is a paragraph of the style Normal, with no flag of its own,
	 * whichever style is the document's default (round tier2rm, Word for Mac and for Windows):
	 * with Normal contextual, cells of Normal paragraphs lose their space at the mark (rm01,
	 * rm02; row 2 starts 12.48 below row 1's last line) and so does a Normal paragraph after
	 * the table (rm03); a Normal paragraph stating the flag itself does (rm06).  With a
	 * contextual style Body the default one and Normal not, unstated paragraphs (Body) keep
	 * their space at the mark (rm04: 22.56), and with Normal contextual and not the default,
	 * paragraphs stating Normal lose it (rm05).  One paragraph to a cell is no different: of a
	 * contextual style which is not Normal it keeps its space at the mark (sp01, sp02, sp04),
	 * of Normal it loses it (sp03, the planner's shape, {@link #contextualSpacingAlong}).
	 * {@link #HINT_PSTYLE_NORMAL} says which paragraphs are Normal.</p>
	 */
	static void applyContextualSpacing(Document doc) {
		applyContextualSpacing(doc, org.docx4j.model.CompatibilityOptions.ofMode(15));
	}

	/**
	 * @param compat resolved for the document; w:compat/w:allowSpaceOfSameStyleInTable
	 *        ("Allow Contextual Spacing of Paragraphs in Tables", ECMA-376-1 17.15.1)
	 *        was wired here and taken out again: the compat-breaks probe pair, identical
	 *        but for the flag, renders identically in Word 365 - the table's rows stay
	 *        at the bare 13.7pt pitch with the flag stated - where honouring it gave
	 *        every row its 10pt space-after back (23.7pt).  Word 365 ignores the flag,
	 *        so the cell-edge rule is unconditional; the parameter stays for the day a
	 *        flag is found to matter.
	 * @since 17.1.0
	 */
	static void applyContextualSpacing(Document doc, org.docx4j.model.CompatibilityOptions compat) {
		java.util.Set<Element> tablesRead = new java.util.HashSet<>();
		for (Element flow : elements(doc, "flow")) contextualSpacingAmong(flow, tablesRead);
		/* A header's and a footer's paragraphs too: w:contextualSpacing applies there as in the body.  Measured
		 * (round header-spacing, Word for Windows and for Mac, 2026-12-13): a header of two paragraphs of one
		 * style, 10pt before and after, has its baselines 17.04 apart with w:contextualSpacing (whs07: 56.66 and
		 * 73.70, the body 10pt higher at 28.58 below the margin) and 27.12 without (whs08: 56.66 and 83.78, the
		 * body at 38.66); a footer the same (whs11: 774.24 and 791.04).  The first's space before and the last's
		 * space after stay.  Until 17.3.9 only the body's flows were read, and whs07 was drawn as whs08.
		 * @since 17.3.9 */
		for (Element sc : elements(doc, "static-content")) {
			String name = sc.getAttribute("flow-name");
			if (name.startsWith("xsl-region-before") || name.startsWith("xsl-region-after")) {
				contextualSpacingAmong(sc, tablesRead);
			}
		}
		for (Element span : spanAllBlocks(doc)) contextualSpacingAmong(span, tablesRead);
		/* A table none of those reached (in a list item, a footnote, a text box ..): its cells among
		 * themselves, in document order (an outer table comes before the tables in its cells). */
		for (Element table : elements(doc, "table")) {
			if (tablesRead.contains(table)) continue;
			List<Element> seq = new ArrayList<>();
			contextualTable(table, seq, tablesRead);
			contextualSpacingAlong(seq);
		}
	}

	/**
	 * Space where a one-column stretch meets the columns after it is kept, as Word keeps it.
	 * A merged continuous section with fewer columns is an {@code fo:block span="all"}
	 * (ConversionSectionWrapperFactory), and FOP discards space at a span boundary: the
	 * space-after of the wrapper's last paragraph and the space-before of the first block
	 * after it.  Measured (ledger3 E21, ledger4): corpus document 2570's 10pt docDefaults
	 * space-after before a continuous two-column section, Word's gap 29.3pt against ours 19.2;
	 * 177's 8pt, every column-2 line 29.7pt high; 477's 8.35pt space-before opening the
	 * columns, Word's gap 34.3pt against 25.7; 9539's 6pt Table title space-after, its three
	 * columns 6.4pt high.  41 documents of the three first corpora hold 172 such wrappers.
	 *
	 * <p>Conditionality "retain" on those two spaces only.  XSL-FO's discard rule exists for
	 * the head and foot of a page, and retaining space generally (rules §10) would keep it
	 * there too; at a span boundary that is not the page's edge the space is Word's.  E21
	 * was tried in two forms in CR-001 b2-batch14 (2026-09-06) and dropped (rules §7: retain
	 * on that block cost a second document 0.20 of line parity at a page foot; space-after
	 * on the spanning block is discarded too); this is ledger4's narrower form, both sides
	 * of the boundary, gated clean on 17.3.1's code (b165).
	 * Property {@code docx4j.convert.out.fo.wordLayout.retainSpanBoundarySpace}.</p>
	 *
	 * @since 17.3.1
	 */
	static void retainSpaceAtSpanBoundaries(Document doc) {
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.retainSpanBoundarySpace", true)) return;
		for (Element span : spanAllBlocks(doc)) {
			Element next = nextElementSibling(span);
			if (next == null || "all".equals(next.getAttribute("span"))) { // no columns follow
				span.removeAttribute(HINT_SPAN_MARK_BEFORE);
				span.removeAttribute(HINT_SPAN_MARK_AFTER);
				continue;
			}
			/* Not where the wrapper ends in a paragraph whose runs paint nothing - the code of
			 * a field whose result runs on into the columns: corpus documents 13459 and 8695
			 * end the one-column part with the paragraph holding an INDEX field's code and
			 * the section break, to which Word gives neither a line nor its space-after;
			 * retaining its 10pt put 13459's index a further 10pt below Word's (that docx4j
			 * draws the paragraph's line at all is a separate defect, 21pt).  A truly empty
			 * paragraph there does keep its space (177, 79, 9454; gate b164 took it away from
			 * every blank block and lost them). */
			Element last = spacedEdge(span, "space-after", false);
			double after = 0;
			if (last != null && !(blankBlock(last) && last.getElementsByTagNameNS(FO_NS, "inline").getLength() > 0)) {
				last.setAttribute("space-after.conditionality", "retain");
				after = spacePt(last, "space-after");
			}
			/* The empty paragraph that carried the part's break is not drawn, but it still spaces the
			 * boundary (its before and after as hints on the span block; XsltFOFunctions.stampSpanMarks). */
			boolean dropped = span.hasAttribute(HINT_SPAN_MARK_BEFORE);
			Element first = spacedEdge(next, "space-before", true);
			if (first == null && dropped) { // its space comes from the dropped paragraph alone
				first = listBodyBlock(firstListBlock(next)); // a list item's body, not its label (as at a flow start)
				if (first == null) first = firstBlock(next);
			}
			double markB = dropped ? lengthPt(span.getAttribute(HINT_SPAN_MARK_BEFORE)) : 0;
			double markA = dropped ? lengthPt(span.getAttribute(HINT_SPAN_MARK_AFTER)) : 0;
			span.removeAttribute(HINT_SPAN_MARK_BEFORE);
			span.removeAttribute(HINT_SPAN_MARK_AFTER);
			if (first != null) {
				/* Across the boundary Word spaces the two paragraphs as any two: the larger of the
				 * space-after and the space-before, not their sum, which FOP cannot resolve across
				 * the reference areas once both are retained. Measured 2026-10-29 on the Enterprise
				 * licence: a one-column title part ending in an empty paragraph (after 12pt) before
				 * a two-column body opening with a paragraph with 12pt before; Word's gap is 12pt,
				 * ours was 24, and every line of the columns sat 12pt low. Where the break rides an
				 * empty paragraph Word does not draw, that paragraph still spaces the pair, its own
				 * before and after overlapping by the smaller: the gap is max(after, its before) +
				 * max(its after, before) - min(its before, its after). Measured on the span-boundary
				 * probe (Word 365, 2026-10-30, eight cases): 12 and 12 with the break in the text
				 * paragraph give 12, as do 12/4, 4/12, 0/12 and 12/0; 12 and 12 with the break in an
				 * empty paragraph with 12 before and after give 12, with 0 and 0 give 24; corpus 79's
				 * shape (an empty paragraph with 8 after, the break in an empty Heading 2 with 2
				 * before, a Heading 2 with 2 before) gives 10. @since 17.3.5 */
				double theirs = spacePt(first, "space-before");
				double total = dropped ? Math.max(after, markB) + Math.max(markA, theirs) - Math.min(markB, markA)
						: Math.max(after, theirs);
				double before = Math.max(0, total - after);
				if (before > 0) {
					first.setAttribute("space-before", org.docx4j.fonts.WordLineMetrics.format(before));
					first.setAttribute("space-before.conditionality", "retain");
				} else {
					first.setAttribute("space-before", "0pt");
					first.removeAttribute("space-before.conditionality");
				}
			}
		}
	}

	/** The block at the first (or last) edge of el, el itself or a block or list-block
	 *  nested at that edge, which carries a non-zero {@code space}; null where none does
	 *  before a table or other content.  @since 17.3.1 */
	private static Element spacedEdge(Element el, String space, boolean first) {
		Element e = first ? el : lastElementChild(el);
		while (e != null && (isFo(e, "block") || isFo(e, "list-block"))) {
			if (hasSpace(e, space)) return e;
			e = first ? firstElementChild(e) : lastElementChild(e);
		}
		return null;
	}

	/** The blocks spanning all columns of a multi-column page-sequence (a merged
	 *  continuous section, ConversionSectionWrapperFactory): their children are
	 *  flow-level paragraphs too. */
	private static List<Element> spanAllBlocks(Document doc) {
		List<Element> out = new ArrayList<>();
		for (Element b : elements(doc, "block")) {
			if ("all".equals(b.getAttribute("span"))) out.add(b);
		}
		return out;
	}

		/** The paragraph blocks of a flow or cell, in order (one per flow-level child that is a paragraph). */
	private static List<Element> paragraphBlocks(Element container) {
		List<Element> paras = new ArrayList<>();
		NodeList children = container.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			/* A borders/shading container (Containerization) holds a RUN of paragraphs
			 * in one plain block.  Reading only its first paragraph left every seam inside
			 * it, and the seam from its last paragraph to what follows, unpaired:
			 * measured on a corpus charter whose clauses are white-shaded contextual
			 * paragraphs, Word's pitch between them is the bare 14.6pt line and ours was
			 * 24.5 - the 10pt of docDefaults space-after nothing had dropped - at 91
			 * seams; 8 corpus documents hold 465 shaded or bordered contextual paragraphs.
			 * The container's paragraphs are read in order, nested containers too, and
			 * syncContainerSpacing (which runs after this) then keeps the container's own
			 * copies in step with its first and last.  @since 17.2.0 */
			if (isFo(el, "block") && !el.hasAttribute(HINT_PSTYLE) && !"all".equals(el.getAttribute("span"))) {
				List<Element> inner = paragraphBlocks(el);
				if (!inner.isEmpty()) { paras.addAll(inner); continue; }
			}
			Element p = paragraphBlock(el);
			if (p != null) paras.add(p);
		}
		return paras;
	}

	/**
	 * The paragraphs of a container in document order, its tables' cells read through, with a null
	 * for each table row's end mark.  As {@link #paragraphBlocks}, but for the tables.
	 */
	private static void contextualSequence(Element container, List<Element> seq, java.util.Set<Element> tablesRead) {
		NodeList children = container.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if (isFo(el, "table")) {
				contextualTable(el, seq, tablesRead);
				continue;
			}
			// a borders/shading container, or the block a table is wrapped in (see paragraphBlocks)
			if (isFo(el, "block") && !el.hasAttribute(HINT_PSTYLE) && !"all".equals(el.getAttribute("span"))) {
				List<Element> inner = new ArrayList<>();
				contextualSequence(el, inner, tablesRead);
				if (!inner.isEmpty()) { seq.addAll(inner); continue; }
			}
			Element p = paragraphBlock(el);
			if (p != null) seq.add(p);
		}
	}

	/** A table's part of {@link #contextualSequence}: each row's cells in order, then its end mark (null). */
	private static void contextualTable(Element table, List<Element> seq, java.util.Set<Element> tablesRead) {
		tablesRead.add(table);
		for (Element part : childElements(table)) {
			if (!isFo(part, "table-header") && !isFo(part, "table-body") && !isFo(part, "table-footer")) continue;
			for (Element row : childElements(part)) {
				if (!isFo(row, "table-row")) continue;
				for (Element cell : childElements(row)) {
					if (isFo(cell, "table-cell")) contextualSequence(cell, seq, tablesRead);
				}
				seq.add(null);
			}
		}
	}

	private static void contextualSpacingAmong(Element container, java.util.Set<Element> tablesRead) {
		List<Element> seq = new ArrayList<>();
		contextualSequence(container, seq, tablesRead);
		contextualSpacingAlong(seq);
	}

	/** Whether two neighbours are of one style: two paragraphs of the same w:pStyle, or both of the default
	 *  paragraph style, stated or not; a row's end mark (null) and a paragraph of the style Normal. */
	private static boolean sameContextualStyle(Element a, Element b) {
		if (a == null) return isNormalStyle(b);
		if (b == null) return isNormalStyle(a);
		return (isDefaultStyle(a) && isDefaultStyle(b)) || a.getAttribute(HINT_PSTYLE).equals(b.getAttribute(HINT_PSTYLE));
	}

	private static boolean isDefaultStyle(Element p) {
		return p.getAttribute(HINT_PSTYLE).isEmpty() || "1".equals(p.getAttribute(HINT_PSTYLE_DEFAULT));
	}

	private static boolean isNormalStyle(Element p) {
		String normal = p.getAttribute(HINT_PSTYLE_NORMAL);
		return normal.isEmpty() ? p.getAttribute(HINT_PSTYLE).isEmpty() : "1".equals(normal);
	}

	/**
	 * @param seq paragraphs in document order, null for a table row's end mark
	 *        ({@link #contextualSequence}).
	 *
	 * <p>Until 17.3.9 a cell's edges were boundaries: its paragraphs were paired among
	 * themselves only, and the <em>only</em> paragraph of a cell lost its space if it was
	 * contextual.  Both measurements that rule rested on are the row-mark rule's.  A
	 * compat-15 planner whose cells hold one contextual Normal paragraph each against 10pt
	 * of docDefaults space-after: Word's row pitch is 10.1pt (the 9.199pt line box plus
	 * w:trHeight 199) where docx4j's was 19.9pt, 37 Word pages coming out as 43 - each
	 * paragraph's neighbour is the next cell's Normal paragraph or the row's end mark, of
	 * the same style.  A document whose cells end in a bulleted List Paragraph with
	 * w:contextualSpacing and w:after="200": Word's row pitch is 25.0pt and suppressing the
	 * space gave 19.9 - the row's end mark is not a List Paragraph.</p>
	 */
	private static void contextualSpacingAlong(List<Element> seq) {
		for (int i = 0; i + 1 < seq.size(); i++) {
			Element a = seq.get(i), b = seq.get(i + 1);
			if (a == null && b == null) continue; // a row with no paragraph
			/* Two paragraphs which state no w:pStyle are both of the default style, so
			 * they are "of the same style" and w:contextualSpacing pairs them.  The hint
			 * is "" for such a paragraph (XsltFOFunctions), and treating "" as "unknown"
			 * meant it never did: measured on a planner whose shaded Normal cells carry
			 * w:contextualSpacing with 10pt of docDefaults space-after, Word's grid of
			 * baselines is 93.9 / 103.0 / 112.3 / 121.5 where ours split into 93.6 /
			 * 102.8 / 112.0 against 92.8 / 102.0 / 111.2 - +9.9pt - and 37 Word pages
			 * came out as 39.  @since 17.1.0 */
			if (!sameContextualStyle(a, b)) continue;
			/* Each paragraph's flag takes away its own part of the gap, and only that.  Word composes the gap
			 * between two paragraphs as the first's space after and what the second's space before exceeds it by,
			 * after + max(0, before - after); the first's w:contextualSpacing removes the first term, the second's
			 * the second.  Measured (round ctx1, word_ctx_onesided_probes.py, Word for Mac 16.115.3; a label line,
			 * A, B and a line after, Normal 12pt after and 17pt lines unless stated; baselines of A, B):
			 *   cx01  A not contextual, B contextual          108.24 137.28  A's 12pt kept (docx4j had 125.20)
			 *   cx02  A contextual, B not                     108.24 125.28  no gap
			 *   cx03  both                                    108.24 125.28  no gap
			 *   cx04  an empty A not contextual, B contextual 108.24 162.24  the empty paragraph's 12pt kept
			 *   cx05, cx06  as cx01 and cx04, B a table's first cell: 137.76, 162.72  kept across the table's edge
			 *   cx07  A w:afterAutospacing, B contextual      108.24 139.20  A's 14pt kept
			 *   cx08  as cx01, B with 18pt before             108.24 137.28  A's 12pt, none of B's 18
			 *   cx10  A contextual, B not, 18pt before        108.24 131.28  6pt: B's 18 less A's 12
			 * and the label line (not contextual, 8pt after) keeps its 8pt before a contextual A (A at 108.24 in
			 * every probe, where docx4j drew it at 100.24).  Until this round docx4j dropped the whole gap when
			 * either paragraph had the flag, on one measurement - a contextual paragraph followed by a
			 * non-contextual one of its style with 12pt before, no gap - which the rule gives too where the first
			 * has 12pt after.  A row's end mark (null) has no flag and no space of its own.  */
			boolean aContextual = a != null && "1".equals(a.getAttribute(HINT_CONTEXTUAL));
			boolean bContextual = b != null && "1".equals(b.getAttribute(HINT_CONTEXTUAL));
			if (!aContextual && !bContextual) continue;
			double after = a == null ? 0 : spacePt(a, "space-after");
			if (bContextual) {
				setSpace(b, "space-before", 0);
			} else if (b != null) {
				// A's flag alone: B keeps what its space before exceeds A's (removed) space after by
				double before = spacePt(b, "space-before");
				if (before > 0) setSpace(b, "space-before", Math.max(0, before - after));
			}
			if (aContextual) setSpace(a, "space-after", 0);
		}
	}

	/** Sets a block's space-before or space-after to a length, its components with it. */
	private static void setSpace(Element block, String space, double points) {
		for (String part : new String[] { ".minimum", ".optimum", ".maximum" }) block.removeAttribute(space + part);
		block.setAttribute(space, points == 0 ? "0pt" : pt(points));
	}

	/** The paragraph block this flow-level element stands for: itself, the block in a
	 *  list item's body, or the block inside a bidi block-container; null for tables etc. */
	private static Element paragraphBlock(Element el) {
		if (isFo(el, "block")) {
			if (el.hasAttribute(HINT_PSTYLE)) return el;
			// a borders/shading container (Containerization) wraps its paragraphs in a
			// plain block: the first paragraph inside stands for it
			Element b = firstBlock(el);
			return (b != null && b.hasAttribute(HINT_PSTYLE)) ? b : null;
		}
		if (isFo(el, "table")) return null;
		if (isFo(el, "list-block")) {
			for (Element body : descendants(el, "list-item-body")) {
				Element b = firstBlock(body);
				if (b != null) return b;
			}
			return null;
		}
		if (isFo(el, "block-container")) {
			Element b = firstBlock(el);
			return (b != null && b.hasAttribute(HINT_PSTYLE)) ? b : null;
		}
		return null;
	}

	private static List<Element> descendants(Element parent, String localName) {
		NodeList nl = parent.getElementsByTagNameNS(FO_NS, localName);
		List<Element> out = new ArrayList<>(nl.getLength());
		for (int i = 0; i < nl.getLength(); i++) out.add((Element) nl.item(i));
		return out;
	}

	/**
	 * A borders/shading container (the preprocess {@code Containerization} puts
	 * adjacent paragraphs sharing a border or shading into one) is an fo:block built
	 * from the <em>first</em> paragraph's properties, its spacing included, wrapping
	 * the paragraphs themselves.  Space-before and space-after are combined by "larger
	 * of", so carrying them twice normally costs nothing - but where a rule above
	 * removes a paragraph's spacing (contextual spacing, HTML auto spacing between
	 * list items) the wrapper's copy survives and puts the gap back.  Measured: a
	 * planner whose shaded cells carry w:contextualSpacing with 10pt of docDefaults
	 * space-after had every row 9.5pt too tall - Word's row pitch 36.5 -> 46.6 -> 57.1,
	 * ours 35.7 -> 55.6 -> 75.3 - and 37 Word pages came out as 43.
	 *
	 * <p>The wrapper's spacing is therefore made to follow the paragraphs it holds:
	 * space-before from the first, space-after from the last.</p>
	 *
	 * <p>A borders container whose paragraphs are shaded holds shading containers, not
	 * paragraphs, and was passed over until 17.3.8: it kept its first paragraph's
	 * space-after where the group's last paragraph states another.  It now follows the
	 * paragraphs at its edges through the wrappers it holds.</p>
	 *
	 * @since 17.1.0
	 */
	static void syncContainerSpacing(Document doc) {
		for (Element wrapper : elements(doc, "block")) {
			if (wrapper.hasAttribute(HINT_PSTYLE)) continue;
			Element first = edgeParagraph(wrapper, true);
			if (first == null) continue;
			copySpace(first, wrapper, "space-before");
			copySpace(edgeParagraph(wrapper, false), wrapper, "space-after");
		}
	}

	/** The first or last paragraph block of a wrapper holding nothing but paragraph blocks and wrappers of
	 *  that kind; null for any other block (one holding a list, a table or no paragraph). */
	private static Element edgeParagraph(Element wrapper, boolean first) {
		Element edge = null;
		NodeList children = wrapper.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if (!isFo(el, "block")) return null;
			Element p = el.hasAttribute(HINT_PSTYLE) ? el : edgeParagraph(el, first);
			if (p == null) return null;
			if (edge == null || !first) edge = p;
		}
		return edge;
	}

	private static void copySpace(Element from, Element to, String name) {
		if (!to.hasAttribute(name)) return; // the wrapper never had any
		if (from.hasAttribute(name)) to.setAttribute(name, from.getAttribute(name));
		else to.removeAttribute(name);
	}

	/** Prefix of the hint a borders wrapper carries for its paragraphs' {@code w:between} border: the FO attributes
	 *  of a top border (style, width, colour, the {@code w:space} padding), each under this prefix.  @since 17.3.8 */
	public static final String HINT_BETWEEN = "docx4j-between-";

	/**
	 * Marks a borders wrapper (createBlock, sdt) with the {@code w:between} border of the paragraph it is built from,
	 * for {@link #betweenBorders}: nothing where there is none, or it draws nothing.  @since 17.3.8
	 */
	public static void hintBetweenBorder(org.docx4j.wml.PPr pPr, Element wrapper) {
		if (pPr == null || pPr.getPBdr() == null) return;
		org.docx4j.wml.CTBorder between = pPr.getPBdr().getBetween();
		if (between == null || between.getVal() == null || between.getVal() == org.docx4j.wml.STBorder.NONE
				|| between.getVal() == org.docx4j.wml.STBorder.NIL) return;
		Element top = wrapper.getOwnerDocument().createElementNS(FO_NS, "fo:block");
		new org.docx4j.model.properties.paragraph.PBorderTop(between).setXslFO(top);
		NamedNodeMap attrs = top.getAttributes();
		for (int i = 0; i < attrs.getLength(); i++) {
			wrapper.setAttribute(HINT_BETWEEN + attrs.item(i).getNodeName(), attrs.item(i).getNodeValue());
		}
	}

	/**
	 * <b>A paragraph border's {@code w:between} is drawn between the paragraphs of its box.</b> Word draws it above
	 * every paragraph of a run sharing the border but the first, below the space between them (the previous
	 * paragraph's space after), with its {@code w:space} as padding on both sides, above the paragraph's text and
	 * below the previous one's, as a top and a bottom border would have it; its width and lines are a top border's. docx4j did not draw it at all, so each such paragraph stood the border and its padding high.
	 * Measured on Word round bdrml1 (2026-11-28, PBdouble-6 and PBthinThickSmallGap-6: two shaded paragraphs with
	 * top, bottom and between borders, Normal's 10pt after): the between border 10.8 under the first paragraph's
	 * line box (its 10pt after and the border's space above it), 1.20 of padding to the second's line top, its
	 * stack the top's; docx4j's pitch for the pair 4.3pt short. 5 corpus documents of the four corpora's 450 draw one.
	 *
	 * <p>The borders wrapper carries the border ({@link #hintBetweenBorder}); each paragraph block or list-block
	 * after the first, through the shading wrappers inside it, takes it as its top border and padding. The hint is
	 * removed from every block, the inner shading wrapper's (built from the same paragraph) included. Property
	 * {@code docx4j.convert.out.fo.wordLayout.betweenBorders}.</p>
	 *
	 * @since 17.3.8
	 */
	static void betweenBorders(Document doc) {
		boolean on = org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.wordLayout.betweenBorders", true);
		List<Element> hinted = new ArrayList<>();
		Map<Element, Map<String, String>> borders = new HashMap<>();
		for (Element block : elements(doc, "block")) {
			Map<String, String> border = new java.util.LinkedHashMap<>();
			NamedNodeMap attrs = block.getAttributes();
			for (int i = 0; i < attrs.getLength(); i++) {
				String name = attrs.item(i).getNodeName();
				if (name.startsWith(HINT_BETWEEN)) border.put(name.substring(HINT_BETWEEN.length()), attrs.item(i).getNodeValue());
			}
			if (border.isEmpty()) continue;
			for (String name : border.keySet()) block.removeAttribute(HINT_BETWEEN + name);
			hinted.add(block);
			borders.put(block, border);
		}
		if (!on) return;
		for (Element wrapper : hinted) {
			boolean inner = false;
			for (Node a = wrapper.getParentNode(); a instanceof Element; a = a.getParentNode()) {
				if (borders.containsKey(a)) { inner = true; break; }
			}
			if (inner) continue;
			List<Element> paragraphs = new ArrayList<>();
			paragraphsOf(wrapper, paragraphs);
			Map<String, String> border = borders.get(wrapper);
			String space = border.get("padding-top");
			for (int i = 1; i < paragraphs.size(); i++) {
				for (Map.Entry<String, String> e : border.entrySet()) {
					paragraphs.get(i).setAttribute(e.getKey(), e.getValue());
				}
				// the border's w:space below the paragraph above it too, as a bottom border's
				if (space != null) paragraphs.get(i - 1).setAttribute("padding-bottom", space);
			}
		}
	}

	/** The paragraph blocks and list-blocks of a wrapper, in order, through the wrappers (blocks that are not
	 *  paragraphs, block-containers) it holds. */
	private static void paragraphsOf(Element wrapper, List<Element> out) {
		for (Element c : blockLevelChildren(wrapper)) {
			boolean innerWrapper = isFo(c, "block-container")
					|| (isFo(c, "block") && !c.hasAttribute(HINT_PSTYLE) && !blockLevelChildren(c).isEmpty());
			if (innerWrapper) paragraphsOf(c, out);
			else out.add(c);
		}
	}

	/**
	 * <b>A bordered paragraph's space-before and space-after lie outside its border.</b>
	 * Word draws the border around the text and the {@code w:space} padding, and the
	 * paragraph's spacing above and below that box.  The borders/shading container is
	 * built from the paragraph's properties, spacing included, and wraps the paragraph's
	 * own block, which carries the spacing too.  Between siblings that costs nothing -
	 * space-before and space-after combine by "larger of" - but a wrapper <em>with a
	 * border</em> puts its border and padding between its own space and the paragraph's,
	 * so the paragraph's copy is drawn a second time, inside the box.
	 *
	 * <p>Measured on a corpus contract whose every clause is a bordered, numbered
	 * paragraph with 6pt before and after: Word's pitch from the previous line to the
	 * clause is 19.0pt (the line, one 6, the border and its 1pt space), docx4j's 26.0 -
	 * the 6pt twice - at 173 seams, and Word's 18 pages were 19.  Across the three
	 * corpora 64 documents hold 843 paragraphs with a top or bottom border (one of them
	 * 297).  The {@code pbdr-space} probe, which measures the border and its padding to
	 * 0.1pt, has no spacing on its bordered paragraphs and so never saw this.</p>
	 *
	 * <p>Where a wrapper draws a top border, the first block inside it (the paragraph's
	 * block, or a numbered paragraph's list-block, and any inner shading wrapper on the way
	 * to it) loses its space-before; where it draws a bottom border, the last loses its
	 * space-after.  The wrapper's own copies, kept in step with those paragraphs by
	 * {@link #syncContainerSpacing}, are the ones drawn.  A run of paragraphs sharing one
	 * box keeps the spacing between them.  Property
	 * {@code docx4j.convert.out.fo.wordLayout.spacingOutsideBorders}.</p>
	 *
	 * <p>The inner shading wrapper kept its copy until 17.3.8, so a paragraph with a bottom
	 * border and shading had its space-after below the border and again above it, shaded.
	 * Measured on a Word round (j12-join-borders, U8b: a 1.5pt top and bottom border at
	 * {@code w:space} 1, a yellow fill, 10pt after): Word's pitch from the bordered line to
	 * the plain one after it is 27.9pt, its box tight around the text; docx4j's was 37.9.
	 * None of the pbdr-space, pbdr-group, border-hanging and shaded-group-keeps probes has a
	 * paragraph with a top or bottom border, shading and spacing together.</p>
	 *
	 * @since 17.2.0
	 */
	static void spacingOutsideBorders(Document doc) {
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.spacingOutsideBorders", true)) return;
		for (Element wrapper : elements(doc, "block")) {
			if (wrapper.hasAttribute(HINT_PSTYLE)) continue;
			boolean top = drawsBorder(wrapper, "top"), bottom = drawsBorder(wrapper, "bottom");
			if (!top && !bottom) continue;
			List<Element> inner = blockLevelChildren(wrapper);
			if (inner.isEmpty()) continue;
			if (top) stripSpaceAtEdge(inner.get(0), true, "space-before");
			if (bottom) stripSpaceAtEdge(inner.get(inner.size() - 1), false, "space-after");
		}
	}

	private static boolean drawsBorder(Element el, String side) {
		String style = el.getAttribute("border-" + side + "-style");
		String width = el.getAttribute("border-" + side + "-width");
		if (style.isEmpty() && width.isEmpty()) return false;
		if ("none".equals(style) || "hidden".equals(style)) return false;
		return !(width.startsWith("0pt") || width.startsWith("0mm") || width.startsWith("0in"));
	}

	private static List<Element> blockLevelChildren(Element el) {
		List<Element> out = new ArrayList<>();
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (!(n instanceof Element)) continue;
			Element c = (Element) n;
			if (isFo(c, "block") || isFo(c, "list-block") || isFo(c, "table") || isFo(c, "block-container")) out.add(c);
		}
		return out;
	}

	/** Takes the space off every block at this edge of a bordered wrapper: each inner wrapper block (a shading
	 *  container inside a border container) and the paragraph block or list-block it comes down to.  An inner
	 *  wrapper is built from the same paragraph as the outer one and so states the same space, inside the border. */
	private static void stripSpaceAtEdge(Element el, boolean first, String name) {
		while (isFo(el, "block") && !el.hasAttribute(HINT_PSTYLE)) {
			List<Element> inner = blockLevelChildren(el);
			if (inner.isEmpty()) break;
			stripSpace(el, name);
			el = first ? inner.get(0) : inner.get(inner.size() - 1);
		}
		stripSpace(el, name);
	}

	private static void stripSpace(Element el, String name) {
		if (el == null) return;
		if (!(isFo(el, "block") || isFo(el, "list-block"))) return;
		el.removeAttribute(name);
		el.removeAttribute(name + ".conditionality");
	}

	/**
	 * A run of consecutive paragraphs whose borders are identical is <b>one</b> box in
	 * Word: one top border and its {@code w:space} above the first paragraph, one bottom
	 * border and its space below the last, and nothing between them - a shading change
	 * inside the run does not open a second box.
	 *
	 * <p>The {@code Containerization} preprocess groups by border and then, <em>inside</em>
	 * that group, by shading, so the nesting is already right; what was wrong is that both
	 * containers are built from the same paragraph's properties, so the inner (shading) one
	 * repeated the outer's top and bottom borders and their padding.  With a 0.5pt border
	 * at {@code w:space="1"} that is 2 x (0.51 + 1) = <b>3.02pt</b> per shading change.
	 * Measured on a planner whose cells hold three identically bordered paragraphs in three
	 * different fills: Word's row pitch is 61.0 -&gt; 70.1 -&gt; 79.2 (9.1pt, the bare Arial
	 * 8pt line box, so Word adds nothing at the change) where docx4j went 61.3 -&gt; 70.5
	 * -&gt; 82.7, and the drift reached +68pt by the foot of page 1; 16 Word pages came out
	 * as 21.  33 documents of the corpus have a bordered wrapper directly wrapping another
	 * block.  A paragraph carrying both a border and shading of its own is the same shape
	 * with one paragraph in it, and was 3.02pt too tall for the same reason.</p>
	 *
	 * <p>The inner container therefore drops the border and padding the outer one already
	 * draws.  Its left and right borders stay: they are drawn outside the text either way,
	 * so they cost no width (&#xa7;3), and the outer box's own left/right border is in the
	 * same place.</p>
	 *
	 * @since 17.1.0
	 */
	static void mergeBorderContainers(Document doc) {
		for (Element inner : elements(doc, "block")) {
			if (inner.hasAttribute(HINT_PSTYLE)) continue; // a paragraph, not a container
			Node parent = inner.getParentNode();
			if (!(parent instanceof Element) || !isFo((Element) parent, "block")) continue;
			Element outer = (Element) parent;
			if (outer.hasAttribute(HINT_PSTYLE)) continue; // not a container either
			if (!sameEdge(outer, inner, "top") || !sameEdge(outer, inner, "bottom")) continue;
			for (String side : new String[] { "top", "bottom" }) {
				if (!inner.hasAttribute("border-" + side + "-width")) continue;
				for (String property : new String[] { "border-" + side + "-width",
						"border-" + side + "-style", "border-" + side + "-color",
						"padding-" + side }) {
					inner.removeAttribute(property);
				}
			}
		}
	}

	/** True where the two blocks state the same border on this side (both may state none). */
	private static boolean sameEdge(Element a, Element b, String side) {
		for (String property : new String[] { "border-" + side + "-width",
				"border-" + side + "-style", "border-" + side + "-color" }) {
			if (!a.getAttribute(property).equals(b.getAttribute(property))) return false;
		}
		return true;
	}

	// ------------------------------------------------------------ 0e. a line for every paragraph

	/**
	 * Word gives every paragraph a line, at the paragraph mark's font and size
	 * (&#xa7;2.5), whatever its runs came to.  A paragraph with no runs at all already
	 * gets one (XsltFOFunctions.createBlock writes a preserved space), but a paragraph
	 * whose runs produced no <em>inline</em> content did not: an fo:block whose only
	 * child is an empty fo:inline builds no line area in FOP, and one whose picture has
	 * been lifted into a positioned container is left with the container and an empty
	 * inline.  Measured: a document whose first body paragraph holds only a wrapNone
	 * anchored picture had every line 15.44pt - exactly that block's line-height - above
	 * Word's, and a table whose three spacer rows each hold one paragraph with an empty
	 * w:t lost 33.7pt of row height at the third line of the document.
	 *
	 * <p>Such a block gets the same preserved space the run-less case gets; it already
	 * carries the paragraph mark's font, line-height and line-box hints.  Positioned
	 * containers (an anchored picture or a text box) do not count as content, since
	 * Word gives the paragraph its line as well as placing the object.</p>
	 *
	 * @since 17.1.0
	 */
	static void emptyLineForBlockWithNoContent(Document doc) {
		for (Element block : elements(doc, "block")) {
			if (!block.hasAttribute(HINT_PSTYLE)) continue;
			if (!block.hasChildNodes()) continue; // no children at all: createBlock handled it
			if (producesContent(block)) continue;
			block.setAttribute("white-space-treatment", "preserve");
			block.appendChild(doc.createTextNode(" "));
		}
	}

	/**
	 * Word gives a {@code w:br} its line even where nothing follows it on that line.
	 *
	 * <p>The twin of {@link #emptyLineForBlockWithNoContent}, one level down: that rule
	 * is about a whole paragraph whose runs painted nothing, this one about a
	 * <em>line</em> inside a paragraph.  {@code BrWriter} writes a line break as a nested
	 * {@code fo:block line-height="0pt" linefeed-treatment="preserve"}, so where what
	 * follows the break is empty - an empty run, a field with no result, or simply
	 * another break - nothing sizes the new line, the 0pt line-height stands, and the
	 * line vanishes.  Measured on a paragraph reading
	 * {@code 555 test <br/> asfdsdfsdf <fld/> <br/> <fld/> <br/> <fld/> <br/> <fld/>}
	 * whose fields have no result: Word runs from y=200.7 to 293.9, six line boxes,
	 * where ours ran 200.5 to 247.3 - three lines, 46.5pt, lost.  748 such breaks in 50
	 * documents of three corpora.</p>
	 *
	 * <p>Such a break's own block gives up its 0pt line-height, so it measures the
	 * paragraph's line box like any other line.  Adding content to the new line instead -
	 * the preserved space the empty-<em>paragraph</em> case gets - does not work in both
	 * pathways: where the break's block is a direct child of the paragraph's, which is
	 * the XSLT pathway's shape, the space is an anonymous block of its own and the
	 * default white-space treatment (ignore-if-surrounding-linefeed) drops it against the
	 * linefeed the break itself is.</p>
	 *
	 * <p>A break immediately followed by <em>another</em> break is already right and is
	 * left alone: the postprocessor takes the 0pt line-height off the second of a
	 * contiguous pair, so the pair measures the two lines Word draws.</p>
	 *
	 * @since 17.1.0
	 */
	/**
	 * <b>A justified line that ends in a soft return is justified</b> (&#xa7;4.2, 17.1.0).
	 *
	 * <p>Word stretches the spaces of a line ending in a <code>w:br</code> with no type,
	 * in a <code>w:jc="both"</code> paragraph, exactly as it stretches any other line of
	 * it - unless the document sets
	 * <code>w:compat/w:doNotExpandShiftReturn</code> ("Don't Justify Lines Ending in Soft
	 * Line Break", ECMA-376-1 17.15.1), which is one of the seven flags Word 2007 and
	 * earlier write and which no Word 2010 or later document carries.  docx4j had the
	 * flag-on behaviour hard-wired for every document: {@code BrWriter} writes the break as
	 * a nested {@code fo:block}, so the line before it is the last line of a line sequence
	 * and FOP aligns it by <code>text-align-last</code>, whose default for a justified
	 * block is <code>start</code>.</p>
	 *
	 * <p>The paragraph's block is marked here and
	 * {@code WordLineLayoutManager} justifies the last line of each of its line sequences
	 * bar the paragraph's own last one - which is the same rule in both exporter pathways,
	 * where the break's block is a sibling of the paragraph's content (XSLT) or nested in
	 * the run's {@code fo:inline} (visitor).  Only a paragraph whose <em>only</em>
	 * block-level content is soft returns is marked, so that a line before a positioned
	 * picture or a text box is not justified as well.</p>
	 *
	 * <p>Property {@code docx4j.convert.out.fo.wordLayout.justifySoftReturn=false}
	 * restores 17.0.5's behaviour for every document.</p>
	 *
	 * @since 17.1.0
	 */
	static void justifySoftReturns(Document doc, org.docx4j.model.CompatibilityOptions compat) {
		if (compat.is(org.docx4j.model.CompatibilityOptions.Flag.DO_NOT_EXPAND_SHIFT_RETURN)) return;
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.justifySoftReturn", true)) return;
		String ns = extensionNamespace();
		for (Element block : elements(doc, "block")) {
			if (!block.hasAttribute(HINT_PSTYLE)) continue;
			if (!"justify".equals(block.getAttribute("text-align"))) continue;
			int[] counts = new int[2]; // [0] soft returns, [1] anything else block-level
			countSoftReturns(block, counts);
			if (counts[0] == 0 || counts[1] > 0) continue;
			if (ns == null) continue; // Word layout off: FOP would reject the attribute
			doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:docx4j", ns);
			block.setAttributeNS(ns, "docx4j:"
					+ org.docx4j.fop.wordlayout.WordLayoutElementMapping.JUSTIFY_SOFT_RETURN, "1");
		}
	}

	/** The block-level content of a paragraph's block, without descending into any of it:
	 *  soft returns in counts[0], everything else in counts[1]. */
	private static void countSoftReturns(Element parent, int[] counts) {
		for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			if (isFo(e, "block")) {
				/* A column break is written as the same nested block and is turned into a
				 * break-before by columnBreaks (which runs after this pass), so it must not
				 * be read as a soft return. */
				if (isLineBreak(e) && !e.hasAttribute(HINT_COLUMN_BREAK)) counts[0]++;
				else counts[1]++;
				continue;
			}
			if (isFo(e, "block-container") || isFo(e, "float") || isFo(e, "table")
					|| isFo(e, "list-block") || isFo(e, "footnote")) {
				counts[1]++;
				continue;
			}
			countSoftReturns(e, counts); // fo:inline, fo:basic-link, ...
		}
	}

	/**
	 * <b>A paragraph of nothing but line breaks is one paragraph to Word's widow control;
	 * to FOP each of its lines is a block of its own.</b>  {@code BrWriter} writes a
	 * {@code w:br} as a nested {@code fo:block}, so the paragraph's lines are separate
	 * line sequences and the break between any two of them is a legal one - widow and
	 * orphan control, which FOP applies within a line sequence, cannot see across it.
	 * Word applies {@code w:widowControl} (on by default) to the paragraph's lines
	 * whatever made them: a paragraph of two or three lines cannot be split at all, since
	 * either part would be a single line.
	 *
	 * <p>Measured on a 311-page report whose every table is followed by a paragraph of
	 * one or two {@code w:br} and nothing else, kept with the table by its last row's
	 * {@code w:keepNext}: FOP took the keep as far as the paragraph's <em>first</em> line
	 * and broke after it, so 22 of our pages began with the rest of such a paragraph
	 * (their first text at y=127.4 or 138.6 against the page's 106.2) where Word, unable
	 * to split it, moved the table and the paragraph together and began every page with
	 * text.  On an extracted seam FOP with the paragraph marked keep-together moves the
	 * table exactly as Word does.</p>
	 *
	 * <p>The rule marks {@code keep-together.within-page="always"} on a paragraph whose
	 * block-level content is soft returns only, which paints no text (whitespace only,
	 * no graphic, leader or field), whose widow control is on, and whose line count -
	 * the breaks plus one, exact since nothing can wrap - is two or three.  A longer such
	 * paragraph Word may split two and two; it is left alone.  A paragraph <em>with</em>
	 * text between its breaks is left alone too: how many lines each part takes is not
	 * known until layout; the line manager counts its widows and orphans across the
	 * breaks (WordLineLayoutManager.linesAcrossSoftReturns, 17.3.1).
	 * Property {@code docx4j.convert.out.fo.wordLayout.keepBreakOnlyParagraph}.</p>
	 *
	 * @since 17.2.0
	 */
	static void keepBreakOnlyParagraphsTogether(Document doc) {
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.keepBreakOnlyParagraph", true)) return;
		for (Element block : elements(doc, "block")) {
			if (!block.hasAttribute(HINT_PSTYLE)) continue;
			if ("1".equals(block.getAttribute("widows")) || "1".equals(block.getAttribute("orphans"))) continue;
			int[] counts = new int[2];
			countSoftReturns(block, counts);
			if (counts[0] == 0 || counts[1] > 0) continue;
			if (counts[0] + 1 > 3) continue;
			if (paintsAnything(block)) continue;
			block.setAttribute("keep-together.within-page", "always");
		}
	}

	/** Whether anything in this paragraph paints: text other than white space, or any
	 *  element which is not an inline wrapper or a soft return's block. */
	private static boolean paintsAnything(Element el) {
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				String t = n.getNodeValue();
				if (t == null) continue;
				for (int k = 0; k < t.length(); k++) {
					char c = t.charAt(k);
					if (!Character.isWhitespace(c) && c != '\u00a0' && c != '\u200b' && c != '\ufeff') return true;
				}
				continue;
			}
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			if (isFo(child, "inline") || isFo(child, "basic-link") || isFo(child, "wrapper")
					|| isFo(child, "bidi-override") || isLineBreak(child)) {
				if (paintsAnything(child)) return true;
				continue;
			}
			return true; // external-graphic, leader, page-number, footnote, character, ...
		}
		return false;
	}

	/**
	 * <b>A line holding only a line break is as tall as the break's run makes it</b>, taller or shorter than the
	 * paragraph's other lines; a break which ends a line that text or a picture sizes adds nothing to it.
	 *
	 * <p>Measured (round tier2, Word 365 for Windows, Word for Mac within 0.25pt): a 12pt Aptos paragraph at single
	 * spacing reading text, a break in a 24pt run, another, text.  Word's baselines are 108.26 and 152.21 (t2b01):
	 * 43.95 = the first line's 3.38 descent, a 24pt line (29.30) and the 12pt ascent (11.27), so the first break
	 * leaves its line alone and the second's line is its run's.  With the breaks in 8pt runs (t2b02) 108.26 and
	 * 132.77: 24.51, the middle line an 8pt one (9.77), <em>shorter</em> than the paragraph's.  docx4j set the middle
	 * line at the paragraph's 14.65 either way (137.53).</p>
	 *
	 * <p>The second of two contiguous breaks is written as a block with no line-height of its own (the visitor's
	 * "soft-return following another", the stylesheet's and the postprocessor's the same), which makes the line
	 * between them and inherited the paragraph's line-height.  Here it takes the paragraph's line-height scaled by its
	 * run's size over the paragraph's, under automatic line spacing: the multiple of the run's single line.  Left
	 * alone: a break in a run of the paragraph's size; exact and at-least spacing (not measured); a break whose line
	 * {@link #emptyLineAfterLineBreak} makes, where what follows it is an empty run - that line is the next break's
	 * or the paragraph mark's, not this break's; and a run in another face than the paragraph's (its size is scaled,
	 * its face's own line is not looked up).  Property {@code docx4j.convert.out.fo.wordLayout.breakOnlyLineHeight}.</p>
	 *
	 * @since 17.3.9
	 */
	static void breakOnlyLineHeights(Document doc) {
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.breakOnlyLineHeight", true)) return;
		for (Element br : elements(doc, "block")) {
			if (!isLineBreak(br) || br.hasAttribute("line-height") || br.hasAttribute(HINT_COLUMN_BREAK)) continue;
			double runSize = Double.NaN;
			Element para = null;
			for (Node n = br.getParentNode(); n instanceof Element; n = n.getParentNode()) {
				Element e = (Element) n;
				if (isFo(e, "block")) {
					if (e.hasAttribute(HINT_PSTYLE)) para = e;
					break;
				}
				if (!isFo(e, "inline") && !isFo(e, "basic-link") && !isFo(e, "wrapper") && !isFo(e, "bidi-override")) break;
				if (Double.isNaN(runSize) && e.getAttribute("font-size").endsWith("pt")) {
					runSize = lengthPt(e.getAttribute("font-size"));
				}
			}
			if (para == null || Double.isNaN(runSize) || !"auto".equals(para.getAttribute(HINT_LINE_RULE))) continue;
			if (!para.getAttribute("font-size").endsWith("pt") || !para.getAttribute("line-height").endsWith("pt")) continue;
			double paraSize = lengthPt(para.getAttribute("font-size"));
			double lineHeight = lengthPt(para.getAttribute("line-height"));
			if (!(paraSize > 0) || !(lineHeight > 0) || !(runSize > 0) || Math.abs(runSize - paraSize) < 0.01) continue;
			br.setAttribute("line-height", org.docx4j.fonts.WordLineMetrics.format(lineHeight * runSize / paraSize));
		}
	}

	/**
	 * <b>A section's line grid ({@code w:docGrid w:type="lines"} or {@code "linesAndChars"}) sets its lines on the
	 * grid's pitch</b>: a line of automatic or at-least spacing is as many grid lines high as its text needs, times
	 * the paragraph's multiple, with the text in the middle of it; a line of exact spacing is as it is without the
	 * grid.
	 *
	 * <p>Measured (round tier2, Word 365 for Windows, Word for Mac within 0.25pt; Aptos; t2g01, linePitch 360 = 18pt,
	 * and t2g02, linesAndChars, the same to the hundredth; t2g03 the control without a grid): pairs of 10pt
	 * paragraphs at single and at-least 12pt spacing have their baselines 18.0 apart (113.06, 131.09, 149.09,
	 * 167.09), where they are 12.2 and 12.0 apart without the grid; 14pt ones (natural line 17.09) 18.0 too (216.55
	 * to 270.55); exact 15pt lines stay 14.9 apart with their baseline 12.0 below the line's top, as without the
	 * grid.  The text is centred in its line: the first 10pt baseline is 12.2 below its line's top, (18 - 12.21) / 2
	 * + 9.39.  A multiple scales the grid line: the probe's 12pt title at 1.16 lines takes 20.85 (18 x 1.158), its
	 * baseline 14.42 below its top, (20.85 - 14.65) / 2 + 11.27; and at linePitch 400 (t2g04) a 1.16 paragraph takes
	 * 23.17.  docx4j did not read the grid.</p>
	 *
	 * <p>The block's line-height and line box become the grid line, its baseline lower by half of what the line has
	 * over the text's own box, under the at-least rule, so that a taller run still makes its line taller; the runs
	 * which carried the block's line-height carry the new one.
	 * Not measured, and built as the rule above gives them: text taller than the pitch (the next whole number of
	 * grid lines); a line holding a run larger than the paragraph's (it grows by the run's own box, not to the
	 * grid); a multiple below 1 (left as it is).  Not built: a paragraph holding only a
	 * picture, footnotes' own grid, {@code w:type="snapToChars"}, and the page's foot, where Word is said to let a
	 * line in if its text fits though its grid line does not.</p>
	 *
	 *
	 * <p>A table cell's paragraphs are on the grid where the document says {@code w:compat/w:adjustLineHeightInTable}
	 * (XsltFOFunctions.applyDocumentGrid), and not otherwise (not measured).  Corpus ndb 2cf5d3545b, a one-page
	 * Japanese form of tables under {@code w:docGrid w:type="linesAndChars" w:linePitch="398"} with that setting:
	 * Word's lines are 19.92 apart in its cells (144.58, 164.50, 184.42 ..) and its last line is at 789.17; with the
	 * body's paragraphs alone on the grid docx4j's was at 687.24 (668.11 with no grid at all), with the cells' too
	 * 790.84, every line within 2.8 of Word's (gate x746, the one document down).</p>
	 *
	 * @since 17.3.9
	 */
	static void snapLinesToGrid(Document doc) {
		for (Element block : elements(doc, "block")) {
			String grid = block.getAttribute(HINT_GRID);
			if (grid.length() == 0) continue;
			block.removeAttribute(HINT_GRID);
			if (grid.endsWith(GRID_NOT_IN_CELLS)) {
				if (ancestorCell(block) != null) continue;
				grid = grid.substring(0, grid.length() - GRID_NOT_IN_CELLS.length()).trim();
			}
			String rule = block.getAttribute(HINT_LINE_RULE);
			if (!"auto".equals(rule) && !"atLeast".equals(rule)) continue;
			if (!block.getAttribute("line-height").endsWith("pt")) continue;
			double pitch = lengthPt(grid), box = lengthPt(block.getAttribute(HINT_LINE_BOX));
			double lineHeight = lengthPt(block.getAttribute("line-height"));
			if (!(pitch > 0) || !(box > 0) || !(lineHeight > 0)) continue;
			double cells = Math.ceil(box / pitch - 0.001) * pitch;
			/* A line of an East Asian face (1.3 x its box, WordLineMetrics.EAST_ASIAN_FACTOR) which is taller
			 * than the grid's pitch stays as it is; it does not take a second grid line.  Measured on Word for
			 * Mac's PDF of a bench document (convert_1000 61e555c547: text Word draws in Microsoft JhengHei,
			 * at-least spacing, linePitch 360): its 12pt lines are 20.76pt apart, 1.3 x 15.96, and its 16pt
			 * heading's two pitches come to 84.48 where a 36pt grid line makes them 92.64 - and the next whole
			 * number of grid lines gave four pages for Word's two, once docx4j drew that text in JhengHei
			 * (before, it had no line box to snap).  One shorter than the pitch takes the pitch, as any line
			 * (not measured for an East Asian face).  @since 17.3.9 */
			if (eastAsianLine(block, lineHeight)) {
				cells = Math.max(box, pitch);
			}
			double line;
			if ("auto".equals(rule)) {
				if (lineHeight < box - 0.001) continue; // a multiple below 1
				line = cells * (lineHeight / box);
			} else {
				line = Math.max(lineHeight, cells);
			}
			if (Math.abs(line - lineHeight) < 0.0005) {
				block.setAttribute(HINT_LINE_RULE, "atLeast");
				continue; // the line it has
			}
			String was = block.getAttribute("line-height"), now = org.docx4j.fonts.WordLineMetrics.format(line);
			double baseline = lengthPt(block.getAttribute(HINT_BASELINE));
			block.setAttribute("line-height", now);
			block.setAttribute(HINT_LINE_BOX, now);
			if (baseline > 0) {
				block.setAttribute(HINT_BASELINE, org.docx4j.fonts.WordLineMetrics.format(baseline + (line - box) / 2));
			}
			block.setAttribute(HINT_LINE_RULE, "atLeast");
			block.removeAttribute(HINT_AUTO_CUT);
			// the runs of the block's own size are the line manager's by their line-height being the block's
			gridLineOnRuns(block, lengthPt(was), now);
		}
	}

	/** Whether the block's line is an East Asian family's: a run of its own line-height names one
	 *  (RunFontSelector.HINT_FONT, which the runs still carry when the grid is applied). */
	private static boolean eastAsianLine(Element parent, double lineHeight) {
		for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			if (!isFo(e, "inline") && !isFo(e, "basic-link") && !isFo(e, "wrapper") && !isFo(e, "bidi-override")) continue;
			String font = e.getAttribute(org.docx4j.fonts.RunFontSelector.HINT_FONT);
			if (font.length() > 0 && e.getAttribute("line-height").endsWith("pt")
					&& Math.abs(lengthPt(e.getAttribute("line-height")) - lineHeight) < 0.002) {
				return org.docx4j.fonts.WordLineMetrics.isEastAsianFamily(font);
			}
			if (eastAsianLine(e, lineHeight)) return true;
		}
		return false;
	}

	private static void gridLineOnRuns(Element parent, double was, String now) {
		for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			if (!isFo(e, "inline") && !isFo(e, "basic-link") && !isFo(e, "wrapper") && !isFo(e, "bidi-override")) continue;
			if (e.getAttribute("line-height").endsWith("pt") && Math.abs(lengthPt(e.getAttribute("line-height")) - was) < 0.002) {
				e.setAttribute("line-height", now);
			}
			gridLineOnRuns(e, was, now);
		}
	}

	static void emptyLineAfterLineBreak(Document doc) {
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.emptyLineAfterBreak", true)) return;
		for (Element block : elements(doc, "block")) {
			if (!block.hasAttribute(HINT_PSTYLE)) continue;
			List<Element> breaks = new ArrayList<>();
			if (!lineBreaksWithNothingAfter(block, breaks, new boolean[2])) continue;
			for (Element br : breaks) {
				br.removeAttribute("line-height");
			}
		}
	}

	/**
	 * Collects, in reverse document order, the line breaks of this block whose new line
	 * has nothing on it and which FOP would therefore give no line.
	 *
	 * <p>A break immediately followed by another break is already right: the postprocessor
	 * takes the 0pt line-height off the second of a contiguous pair, so the pair measures
	 * two lines as Word draws them.  It is a break whose new line holds something that
	 * paints <em>nothing</em> - an empty run, a field with no result - which is lost.</p>
	 *
	 * @param state [0] content painting on the current line has been seen;
	 *              [1] the break below this one already takes a line of its own
	 * @return true where any such break was found
	 */
	private static boolean lineBreaksWithNothingAfter(Element el, List<Element> breaks, boolean[] state) {
		boolean found = false;
		NodeList children = el.getChildNodes();
		for (int i = children.getLength() - 1; i >= 0; i--) {
			Node n = children.item(i);
			if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				if (n.getNodeValue() != null && n.getNodeValue().length() > 0) {
					state[0] = true;
					state[1] = false;
				}
				continue;
			}
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			if (isFo(child, "block-container") || isFo(child, "float")) continue; // out of the flow
			if (isLineBreak(child)) {
				boolean zeroHeight = "0pt".equals(child.getAttribute("line-height"));
				if (!state[0] && !state[1] && zeroHeight) {
					breaks.add(child);
					found = true;
				}
				state[0] = false;      // a new line starts above this break
				state[1] = !zeroHeight || breaks.contains(child);
				continue;
			}
			if (isFo(child, "inline") || isFo(child, "basic-link") || isFo(child, "wrapper")
					|| isFo(child, "bidi-override")) {
				found |= lineBreaksWithNothingAfter(child, breaks, state);
				continue;
			}
			if (isFo(child, "block")) {
				// a nested block of any other kind is a break in its own right; whatever
				// it holds is not this line's
				state[0] = true;
				state[1] = false;
				continue;
			}
			state[0] = true; // external-graphic, leader, page-number, character, ...
			state[1] = false;
		}
		return found;
	}

	/**
	 * Word gives a {@code w:br} the line it ends even where nothing comes before it on that line.
	 *
	 * <p>The twin of {@link #emptyLineAfterLineBreak}, the other side of the break.  A paragraph whose first
	 * in-flow content is a line break begins in Word with an empty line at the break run's height.  FOP gives it one
	 * where nothing at all comes before the break (the XSLFO LeadingBreakLineTest, CR-001 &#xa7;4.3), but not where
	 * anchored objects do: their positioned containers come first in the paragraph's block, and the break's block,
	 * line-height 0pt, is then all the line there is, so the line vanishes.  Measured in bridge round gold-w17,
	 * br-clear K2: two square-wrapped pictures in an empty paragraph ending in a break that clears nothing, then
	 * "Call for Applications"; Word's two lines put Call at y=111.3, docx4j's one at 95.7.</p>
	 *
	 * <p>Such a break gets a no-break space before it, in the inline that holds it (the break's run, so the line
	 * takes its font), which gives the line its height.  A no-break space, not a space: white-space handling would drop
	 * a space against the linefeed the break is.  {@link #paintsAnything} does not count it, so a paragraph of
	 * nothing but breaks is still one ({@link #keepBreakOnlyParagraphsTogether}).  Property
	 * {@code docx4j.convert.out.fo.wordLayout.lineBeforeLeadingBreak}.</p>
	 *
	 * @since 17.3.9
	 */
	static void lineBeforeLeadingBreak(Document doc) {
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.lineBeforeLeadingBreak", true)) return;
		List<Element> breaks = new ArrayList<>();
		for (Element block : elements(doc, "block")) {
			if (!block.hasAttribute(HINT_PSTYLE)) continue;
			boolean[] outOfFlow = new boolean[1];
			Element br = leadingLineBreak(block, outOfFlow);
			if (br != null && outOfFlow[0]) breaks.add(br);
		}
		for (Element br : breaks) {
			br.getParentNode().insertBefore(doc.createTextNode(" "), br);
		}
	}

	/**
	 * The paragraph's first line break, where nothing in the flow comes before it: no text but white space, and no
	 * element but empty inline wrappers and out-of-flow containers.  Null where something comes first.
	 * @param outOfFlow [0] set where an out-of-flow container (an anchored object) comes before the break
	 */
	private static Element leadingLineBreak(Element el, boolean[] outOfFlow) {
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				String t = n.getNodeValue();
				if (t == null) continue;
				for (int k = 0; k < t.length(); k++) {
					if (!isXmlWhitespace(t.charAt(k))) return null;
				}
				continue;
			}
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			if (isFo(child, "block-container") || isFo(child, "float")) { // out of the flow
				outOfFlow[0] = true;
				continue;
			}
			if (isLineBreak(child)) return child;
			if (isFo(child, "inline") || isFo(child, "basic-link") || isFo(child, "wrapper")
					|| isFo(child, "bidi-override")) {
				if (paintsOrBreaks(child)) return leadingLineBreak(child, outOfFlow);
				outOfFlow[0] |= holdsOutOfFlow(child);
				continue;
			}
			return null; // a nested block, external-graphic, leader, page-number, footnote, ...
		}
		return null;
	}

	/** Whether this inline holds an out-of-flow container (an anchored object the visitor left in its run). */
	private static boolean holdsOutOfFlow(Element el) {
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			if (isFo(child, "block-container") || isFo(child, "float") || holdsOutOfFlow(child)) return true;
		}
		return false;
	}

	/** Whether this inline holds anything in the flow: text other than white space, a line break, or any element
	 *  but an empty inline wrapper or an out-of-flow container. */
	private static boolean paintsOrBreaks(Element el) {
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				String t = n.getNodeValue();
				if (t == null) continue;
				for (int k = 0; k < t.length(); k++) {
					if (!isXmlWhitespace(t.charAt(k))) return true;
				}
				continue;
			}
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			if (isFo(child, "block-container") || isFo(child, "float")) continue;
			if (isFo(child, "inline") || isFo(child, "basic-link") || isFo(child, "wrapper")
					|| isFo(child, "bidi-override")) {
				if (paintsOrBreaks(child)) return true;
				continue;
			}
			return true;
		}
		return false;
	}

	/** The nested block BrWriter writes for a {@code w:br} which is not a page break. */
	private static boolean isLineBreak(Element el) {
		return isFo(el, "block")
				&& "preserve".equals(el.getAttribute("linefeed-treatment"))
				&& !el.hasAttribute("break-before");
	}

	/**
	 * The whitespace a paragraph begins with, as a leader of exactly its width.
	 *
	 * <p>Word paints it (&#xa7;4.5) and the XSL-FO default treatment,
	 * ignore-if-surrounding-linefeed, deletes it, so
	 * {@link XsltFOFunctions#createBlockForPPr} writes
	 * {@code white-space-treatment="preserve"} on such a block.  That keeps the leading
	 * spaces - and also the space at every <em>line-break opportunity</em>, so every
	 * wrapped line starts one space to the right of Word's, and on a justified line that
	 * space is stretched too.  Measured on a document whose first body paragraph is
	 * justified and begins with ten literal spaces: Word's continuation lines all start at
	 * x=113.3 where ours ran 119.0 / 117.0 / 117.9 / 120.0 - a spread of up to 4.6pt, on 92
	 * of that document's 142 matched runs of lines and on six documents of a 103-document
	 * corpus.  Isolated on the same block in a probe FO, preserve buys the ten leading
	 * spaces (x0 144.7 against Word's 146.9, the default's 113.3) and costs one space,
	 * 2.8-3.0pt, at every wrap.</p>
	 *
	 * <p>An {@code fo:inline} carrying the property instead is not honoured - FOP reads it
	 * from the nearest ancestor block - so the whitespace itself becomes an
	 * {@code fo:leader} of its measured width, which is what a leading tab already is
	 * (&#xa7;4.4): it reserves the width, is not a break opportunity, and puts no glyphs in
	 * the PDF's text layer, where Word's own PDF has none either.  The block then goes back
	 * on the default treatment.  Where the width cannot be measured - no font, no size, or
	 * whitespace other than plain spaces - the property stands, which is 17.0.5's
	 * behaviour.</p>
	 *
	 * <p>The empty-paragraph placeholder (&#xa7;2.5), whose whole content is one space, is
	 * left alone: that space is the line, not an indent.</p>
	 *
	 * <p>Word may still break the line after that whitespace, and does where the word after it does not fit beside
	 * it: the spaces keep the first line, and the word starts the second at the paragraph's indent.  Bench ndb
	 * ee7b597379..e91ecb9efa (Word for Mac, markup inline): a 76.75pt cell with no margins holds an inserted
	 * Calibri 12 space and then a deleted Arial 12 word 76.69pt wide; Word draws the word on the cell's second
	 * line at the cell's edge (x 269.3, where the cell above, whose first word fits after its space, starts at
	 * 272.0) and the row is three lines high (45.4pt), where the leader, which is no break opportunity, kept the
	 * word on the first line past the cell's edge and the row at two (32.5pt).  So a zero-width space follows the
	 * leader where text follows it, as after an inline picture ({@link #breakAfterInlinePictures}).  A word too
	 * long for any line is still broken where it was (what Word does with one after a leading space is not
	 * measured), and so is whitespace before a picture.  @since 17.3.10</p>
	 *
	 * <p>Not in a face whose U+200B has an advance: Consolas, like most monospaced faces (Inconsolata, Noto Mono,
	 * Droid Sans Mono), maps it to a glyph a whole cell wide (1126 of 2048 units), and the renderer measures a
	 * space by its glyph where the face has one.  Corpus real2 8695, gate x916: a code paragraph's lines after a
	 * {@code w:br}, in Consolas 11, each gained 6.05pt, which showed at the end of the run (a gap before the next
	 * run where Word has none), 37 lines.  There the whitespace stays no break opportunity, as it was.</p>
	 *
	 * @since 17.1.0
	 */
	static void leadingWhitespaceLeader(Document doc) {
		for (Element block : elements(doc, "block")) {
			if (!"preserve".equals(block.getAttribute("white-space-treatment"))) continue;
			if (inFlowText(block).trim().length() == 0) continue; // the placeholder
			List<Node> at = new ArrayList<Node>();
			List<Integer> counts = new ArrayList<Integer>();
			boolean[] state = new boolean[] { true, false };
			scanLeadingWhitespace(block, state, at, counts);
			if (state[1] || at.isEmpty()) continue;
			List<Double> widths = new ArrayList<Double>();
			boolean ok = true;
			for (int i = 0; i < at.size() && ok; i++) {
				double w = spacesWidthPt(block, at.get(i), counts.get(i).intValue());
				if (w < 0) ok = false;
				else widths.add(Double.valueOf(w));
			}
			if (!ok) continue;
			for (int i = 0; i < at.size(); i++) {
				Node text0 = at.get(i);
				Element leader = doc.createElementNS(FO_NS, "fo:leader");
				leader.setAttribute("leader-pattern", "space");
				leader.setAttribute("leader-length",
						org.docx4j.fonts.WordLineMetrics.format(widths.get(i).doubleValue()));
				text0.getParentNode().insertBefore(leader, text0);
				text0.setNodeValue(text0.getNodeValue().substring(counts.get(i).intValue()));
				Character next = firstCharFrom(text0, block);
				if (next != null && !Character.isWhitespace(next.charValue()) && next.charValue() != '\u00a0'
						&& next.charValue() != '\u200b' && next.charValue() != '\ufeff'
						&& zeroWidthSpaceHasNoWidth(block, text0)) {
					text0.setNodeValue('\u200b' + text0.getNodeValue()); // the line may break after the whitespace
				}
			}
			block.removeAttribute("white-space-treatment");
		}
	}

	/** Whether a zero-width space in this text node's font takes no room: the face has no glyph for U+200B (the
	 *  renderer then gives it none), or one of no advance.  False where the font cannot be told. */
	private static boolean zeroWidthSpaceHasNoWidth(Element block, Node text) {
		String family = null;
		for (Node p = text.getParentNode(); p instanceof Element; p = p.getParentNode()) {
			Element el = (Element) p;
			if (el.getAttribute("font-family").length() > 0) {
				family = el.getAttribute("font-family");
				break;
			}
			if (el == block) break;
		}
		if (family == null) return false;
		org.docx4j.fonts.PhysicalFont pf = ConversionFonts.physicalFontNamed(family);
		if (pf == null) return false;
		try {
			org.docx4j.fonts.fop.fonts.Typeface tf = org.docx4j.fonts.TextMeasurer.typeface(pf);
			if (tf == null) return false;
			synchronized (tf) {
				if (!tf.hasChar('\u200b')) return true;
			}
			return org.docx4j.fonts.TextMeasurer.glyphWidthPt(tf, '\u200b', 1000) == 0;
		} catch (RuntimeException e) {
			return false;
		}
	}

	/** The first character of the block's text at or after this text node, in document order, through inlines and
	 *  links only: null where a block, a graphic, a leader or the block's end comes first. */
	private static Character firstCharFrom(Node text, Element block) {
		Node n = text;
		while (true) {
			if (n instanceof org.w3c.dom.Text) {
				String v = n.getNodeValue();
				if (v != null && v.length() > 0) return Character.valueOf(v.charAt(0));
			} else if (n instanceof Element) {
				Element e = (Element) n;
				if (!(isFo(e, "inline") || isFo(e, "basic-link"))) return null;
				if (e.getFirstChild() != null) {
					n = e.getFirstChild();
					continue;
				}
			}
			while (n != block && n.getNextSibling() == null) n = n.getParentNode();
			if (n == block || n == null) return null;
			n = n.getNextSibling();
		}
	}

	/** The block's own text: what an out-of-flow child (a positioned container, a float)
	 *  holds is not on this block's line. */
	private static String inFlowText(Element el) {
		StringBuilder sb = new StringBuilder();
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				if (n.getNodeValue() != null) sb.append(n.getNodeValue());
			} else if (n instanceof Element) {
				Element child = (Element) n;
				if (isFo(child, "block-container") || isFo(child, "float")) continue;
				sb.append(inFlowText(child));
			}
		}
		return sb.toString();
	}

	/** The width of n spaces in the font this text node is set in, or -1 where it cannot be
	 *  worked out.  The block is the outermost place to look for the font. */
	private static double spacesWidthPt(Element block, Node text, int count) {
		String family = null, size = null;
		for (Node p = text.getParentNode(); p instanceof Element; p = p.getParentNode()) {
			Element el = (Element) p;
			if (family == null && el.getAttribute("font-family").length() > 0) {
				family = el.getAttribute("font-family");
			}
			if (size == null && el.getAttribute("font-size").length() > 0) {
				size = el.getAttribute("font-size");
			}
			if (el == block) break;
		}
		if (family == null || size == null) return -1;
		double sizePt = lengthPt(size);
		if (sizePt <= 0) return -1;
		org.docx4j.fonts.PhysicalFont pf = ConversionFonts.physicalFontNamed(family);
		if (pf == null) return -1;
		StringBuilder spaces = new StringBuilder(count);
		for (int i = 0; i < count; i++) spaces.append(' ');
		try {
			double w = org.docx4j.fonts.TextMeasurer.widthPt(spaces.toString(), pf, sizePt);
			return w > 0 ? w : -1;
		} catch (RuntimeException e) {
			return -1;
		}
	}

	/**
	 * The text nodes which begin with whitespace FOP would delete: at the start of the
	 * block, and after each nested block (a w:br).  Mirrors
	 * XsltFOFunctions.scanLeadingWhitespace, which decides whether the property is written.
	 *
	 * @param state [0] true while the next character would be "after a linefeed" for FOP;
	 *        [1] set where such whitespace is something other than plain spaces
	 */
	private static void scanLeadingWhitespace(Node n, boolean[] state,
			List<Node> at, List<Integer> counts) {
		NodeList children = n.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node child = children.item(i);
			if (child.getNodeType() == Node.TEXT_NODE || child.getNodeType() == Node.CDATA_SECTION_NODE) {
				String v = child.getNodeValue();
				if (v == null || v.isEmpty()) continue;
				if (state[0] && isXmlWhitespace(v.charAt(0))) {
					int end = 0;
					while (end < v.length() && isXmlWhitespace(v.charAt(end))) end++;
					for (int j = 0; j < end; j++) {
						if (v.charAt(j) != ' ') state[1] = true;
					}
					at.add(child);
					counts.add(Integer.valueOf(end));
				}
				state[0] = false;
				continue;
			}
			if (!(child instanceof Element)) continue;
			Element el = (Element) child;
			if (isFo(el, "block-container") || isFo(el, "float")) continue;
			if (isFo(el, "inline") || isFo(el, "wrapper") || isFo(el, "basic-link")
					|| isFo(el, "bidi-override")) {
				scanLeadingWhitespace(el, state, at, counts);
				continue;
			}
			if (isFo(el, "block") || isFo(el, "list-block") || isFo(el, "table")) {
				state[0] = true;
				continue;
			}
			state[0] = false; // a leader, an external-graphic, a page-number, ...
		}
	}

	private static boolean isXmlWhitespace(char c) {
		return c == ' ' || c == '\t' || c == '\n' || c == '\r';
	}

	/**
	 * A {@code w:br}'s block standing directly in its paragraph's block goes into an
	 * {@code fo:inline}, as the visitor pathway writes it.  The XSLT pathway writes it as the
	 * paragraph block's own child, and FOP then lays the paragraph out as a line manager for
	 * the text before the break, the break's block, and another for the text after, so the
	 * line manager could not count the paragraph's widows and orphans across the break
	 * (WordLineLayoutManager.linesAcrossSoftReturns), which it can for a break inside an
	 * inline.  The two pathways' layouts of such a paragraph are the same otherwise.
	 * {@code WidowsAcrossSoftReturnsTest}.
	 *
	 * <p>Done before the frames, pictures and tables are floated: a block inside an inline
	 * after a float is the other half of the FOP crash of Enterprise CR-001 &#xa7;6.6 item 36,
	 * and the float checks ({@link #floatFrame}, {@link #floatFloatingTable}) look for
	 * this shape.  Run after them, it put the XSLT pathway's floats back beside the shape
	 * (AnchoredPictureFloatTest).</p>
	 *
	 * @since 17.3.1
	 */
	static void wrapLineBreakBlocks(Document doc) {
		List<Element> breaks = new ArrayList<>();
		for (Element block : elements(doc, "block")) {
			Node parent = block.getParentNode();
			if (isLineBreak(block) && parent instanceof Element && isFo((Element) parent, "block")) breaks.add(block);
		}
		for (Element br : breaks) {
			Element inline = doc.createElementNS(FO_NS, "fo:inline");
			br.getParentNode().replaceChild(inline, br);
			inline.appendChild(br);
		}
	}

	/**
	 * Text after a {@code w:br} in the same run keeps its spaces.  BrWriter writes the break
	 * as an {@code fo:block} inside the run's {@code fo:inline}, and FOP collapses the
	 * whitespace of whatever follows that nested block within the same inline - whatever the
	 * paragraph block's {@code white-space-collapse="false"} says, and whatever the nested
	 * block's own (FOP's whitespace handler takes its rules from the current block, which the
	 * nested one has become).  Measured on corpus document 7733 (ledger9 part B §5): bullet
	 * items run together in one {@code w:t} after a break, 27 to 91 spaces apart; Word draws
	 * every space, so the spaces overhang the 333pt cell and the next item starts a line, while
	 * docx4j joined the two with one 2.22pt space - 164 lines, and a page.  A FOP experiment on
	 * the same text: the nested block in a sibling inline, or the text in a later sibling
	 * inline, keeps the spaces.
	 *
	 * <p>So each inline holding such a block is split after it, and its ancestors up to the
	 * paragraph likewise: what follows the break goes into copies of the same inlines (their
	 * attributes but not their {@code id}), after the ones which end with the break.</p>
	 *
	 * @since 17.3.1
	 */
	static void splitInlinesAtLineBreaks(Document doc) {
		List<Element> breaks = new ArrayList<>();
		for (Element block : elements(doc, "block")) {
			Node parent = block.getParentNode();
			if (parent instanceof Element && isFo((Element) parent, "inline")) breaks.add(block);
		}
		for (Element br : breaks) {
			Node at = br;
			while (at.getParentNode() instanceof Element && isFo((Element) at.getParentNode(), "inline")) {
				Element inline = (Element) at.getParentNode();
				if (at.getNextSibling() != null) {
					Element tail = (Element) inline.cloneNode(false);
					tail.removeAttribute("id");
					while (at.getNextSibling() != null) tail.appendChild(at.getNextSibling());
					inline.getParentNode().insertBefore(tail, inline.getNextSibling());
				}
				at = inline;
			}
		}
	}

	/**
	 * white-space-treatment is an <em>inherited</em> property, and FOP reads it from the
	 * nearest ancestor fo:block (XMLWhiteSpaceHandler takes it from currentBlock), so a
	 * paragraph which needs its own whitespace preserved - the empty-paragraph
	 * placeholder above, or a paragraph whose text begins with a space (&#xa7;4.5) - has
	 * to carry the property on its block.  Where that block is also a <em>container</em>
	 * - a paragraph whose objects were lifted out into positioned fo:block-containers (an
	 * anchored picture, a text box) - every block inside those containers inherits
	 * "preserve" and keeps its own leading whitespace.  Measured: one such paragraph
	 * enclosing forty positioned text boxes moved every continuation line inside them
	 * from x=72.0 to 74.2, exactly one 8pt Arimo space (0.2778em = 2.22pt), and the
	 * narrower measure re-broke the text; 174 blocks in 53 of 156 corpus documents.
	 *
	 * <p>So each out-of-flow child - never part of the paragraph's own line - is put back
	 * on the XSL-FO default.  A block inside one that really wants preserved whitespace
	 * states it for itself.</p>
	 *
	 * @since 17.1.0
	 */
	static void containWhitespaceTreatment(Document doc) {
		for (Element block : elements(doc, "block")) {
			if (!"preserve".equals(block.getAttribute("white-space-treatment"))) continue;
			NodeList children = block.getChildNodes();
			for (int i = 0; i < children.getLength(); i++) {
				Node n = children.item(i);
				if (!(n instanceof Element)) continue;
				Element child = (Element) n;
				if (!isFo(child, "block-container") && !isFo(child, "float")) continue;
				if (child.hasAttribute("white-space-treatment")) continue; // it decided for itself
				child.setAttribute("white-space-treatment", "ignore-if-surrounding-linefeed");
			}
		}
	}

	/** Whether this block's own children would give FOP something to put on a line.
	 *  Only an out-of-flow child - a positioned container holding an anchored picture
	 *  or a text box, or a float - is not counted; a nested fo:block (a w:br) makes
	 *  lines of its own, so it is. */
	private static boolean producesContent(Element el) {
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				if (n.getNodeValue() != null && n.getNodeValue().length() > 0) return true;
				continue;
			}
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			if (isFo(child, "block-container") || isFo(child, "float")) {
				continue; // out of the flow: its own areas, not this block's line
			}
			if (isFo(child, "inline") || isFo(child, "basic-link") || isFo(child, "wrapper")
					|| isFo(child, "bidi-override")) {
				if (producesContent(child)) return true;
				continue;
			}
			return true; // external-graphic, leader, page-number, footnote, character, ...
		}
		return false;
	}

	// ------------------------------------------------------------ 1. hard page breaks

	/**
	 * Inside a table, Word applies w:pageBreakBefore to the <em>table</em>, not to the
	 * paragraph: a break on the paragraph that opens the table starts the table on a
	 * new page, and one anywhere else in the table is ignored.  FOP instead takes every
	 * break-before it finds in an fo:table-cell and breaks the table there.
	 *
	 * <p>Measured against Word's own PDFs: a mail-merge template with sixteen
	 * w:pageBreakBefore spread over the rows of one table came out as twelve pages
	 * against Word's four, the extra pages carrying one line each; a report with one on
	 * the first paragraph of each of two tables has five pages in Word, which are the
	 * two breaks taken at the tables.</p>
	 *
	 * <p>A {@code w:pageBreakBefore} on the opening paragraph is therefore moved to the
	 * fo:table, and any other break inside a cell is dropped.  A nested table cannot
	 * carry it (the break would land inside the outer table, which is the behaviour
	 * being removed), so there it is dropped as well.</p>
	 *
	 * <p><b>A {@code w:br w:type="page"} inside a cell is ignored outright</b>, wherever
	 * it stands and however many of them there are: Word paginates on the paragraph
	 * property, not on the break run.  Measured on {@code page-break-in-cell}, which
	 * varies the position and the count one at a time - a single break at the head of
	 * the first cell's first paragraph, two of them there, one in a later paragraph of
	 * the cell, one in a cell which is not the first, and one in the second row - and
	 * Word gives none of them a page: its table shares a page with the paragraph
	 * introducing it in every case, and its seventh and last page is the one
	 * {@code w:pageBreakBefore} opens.  17.1.0 promoted a single head break to the
	 * table and had eight pages.  A {@code w:br} reaches the FO as a block nested in the
	 * run's {@code fo:inline}, which is how it is told from a {@code w:pageBreakBefore}
	 * on the paragraph's own block.</p>
	 *
	 * @since 17.1.0
	 */
	static void dropPageBreaksInTableCells(Document doc) {
		for (Element cell : elements(doc, "table-cell")) {
			for (Element block : descendants(cell, "block")) {
				if (!"page".equals(block.getAttribute("break-before"))) continue;
				block.removeAttribute("break-before");
				if (block.hasAttribute(HINT_BREAK_RUN)) { // a w:br, which Word ignores
					emptyLineForBreakOnlyParagraph(block);
					continue;
				}
				Element table = ancestorTable(block);
				if (table != null && ancestorTable(table) == null && opensTable(table, block)) {
					table.setAttribute("break-before", "page");
				}
			}
		}
	}

	/**
	 * A cell's paragraph holding nothing but page breaks is an empty paragraph, one line of its mark: the breaks
	 * are ignored, the paragraph is not.  Its block held only the breaks' empty blocks, which have no height.
	 * Measured on corpus document ndb dc5d0f4350 (Word for Windows), a header cell whose first paragraph is two
	 * {@code w:br w:type="page"} and whose second is the heading: Word draws the heading 11.52pt, one 10pt Arial
	 * line, below where the cell's text starts (104.90 against the next cell's first line at 93.38), and docx4j had
	 * it at 93.38.  The block gets what an empty paragraph has, a preserved space.
	 *
	 * @param breakBlock the block a {@code w:br w:type="page"} became, in a table cell
	 * @since 17.3.9
	 */
	private static void emptyLineForBreakOnlyParagraph(Element breakBlock) {
		Element paragraph = null;
		for (Node n = breakBlock.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			Element e = (Element) n;
			if (isFo(e, "block")) { paragraph = e; break; }
			if (!isFo(e, "inline") && !isFo(e, "wrapper")) return;
		}
		if (paragraph == null || paragraph.getTextContent().length() > 0) return;
		// nothing but inlines, wrappers and the breaks' own empty blocks
		NodeList all = paragraph.getElementsByTagName("*");
		for (int i = 0; i < all.getLength(); i++) {
			Element e = (Element) all.item(i);
			if (isFo(e, "inline") || isFo(e, "wrapper")) continue;
			if (isFo(e, "block") && e.hasAttribute(HINT_BREAK_RUN) && !e.hasChildNodes()) continue;
			return;
		}
		paragraph.setAttribute("white-space-treatment", "preserve");
		paragraph.appendChild(paragraph.getOwnerDocument().createTextNode(" "));
	}

	/** Whether this block is the first thing the table holds, descending through any
	 *  borders/shading wrapper the first cell's content is in.  A numbered paragraph is its
	 *  fo:list-block: its break is on the block in the list-item-body, but the first block
	 *  the table holds is the label's, so the walk had never reached it, and a numbered
	 *  heading opening a table lost its w:pageBreakBefore - measured on corpus document
	 *  545, whose Heading1 paragraphs (numbered, w:pageBreakBefore) each open a one-column
	 *  table: Word starts "5 Purpose" on page 5, docx4j left it on page 4, and was a page
	 *  short from there (ledger9 F2).  @since 17.1.0; 17.3.1 for a numbered paragraph */
	private static boolean opensTable(Element table, Element block) {
		Element paragraph = block;
		for (Node n = block.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			Element e = (Element) n;
			if (isFo(e, "list-block")) { paragraph = e; break; }
			if (isFo(e, "table-cell") || isFo(e, "list-item-label")) break;
		}
		for (Element f = firstBlockOrList(table); f != null; f = firstBlockOrList(f)) {
			if (f == block || f == paragraph) return true;
		}
		return false;
	}

	/** As {@link #firstBlock}, but a list-block is answered as itself, a numbered paragraph
	 *  being one.  @since 17.3.1 */
	private static Element firstBlockOrList(Element parent) {
		NodeList children = parent.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if (isFo(el, "table")) return null;
			if (isFo(el, "block") || isFo(el, "list-block")) return el;
			Element inner = firstBlockOrList(el);
			if (inner != null) return inner;
		}
		return null;
	}

	// -------------------------------------------------- 6. the width a cell line fits in

	/** "1" on an fo:table whose columns docx4j's content-based autofit pass sized
	 *  (TableWriter.applyTableCustomAttributes). */
	public static final String HINT_CONTENT_SIZED = "docx4j-content-sized";

	/** On an fo:table whose start-indent took the compatibility-mode-14 grid-edge shift
	 *  (TableWriter.applyStartIndent): the left cell margin it was moved back by.
	 *  @since 17.1.0 */
	public static final String HINT_GRID_SHIFT = "docx4j-grid-shift";

	/** On an fo:table: which of its edges Word puts where TableWriter.applyStartIndent placed
	 *  it - "start", its left border's outer edge (mode 15: a left-aligned table, w:tblInd, a
	 *  floating table at w:tblpX); "end", its right border's outer edge (mode 15, right
	 *  aligned); "text", the first column's text (below mode 15); "text-end", the last
	 *  column's text end (below mode 15, right aligned).  None on a centred table, whose grid
	 *  Word centres, nor on a w:bidiVisual one.  @since 17.3.3 */
	public static final String HINT_BORDER_EDGE = "docx4j-border-edge";

	/**
	 * Word centres each vertical border of a table on its grid line, as FOP does, but lays the
	 * grid elsewhere (CR-044 phase 3; probes {@code table-border-geometry}, modes 15, 14, 12 and
	 * 11, and the floating-table probes' goldens):
	 *
	 * <ul>
	 * <li>in mode 15 the table's left border <em>starts</em> at the margin + {@code w:tblInd}
	 * (or a floating table's {@code w:tblpX}), so its grid is half the left border further
	 * right than the start-indent puts FOP's (0.24pt for a 0.5pt border, 1.5pt for 3pt); a
	 * right-aligned table's right border ends on the column's end, so its grid is half the
	 * right border further left;</li>
	 * <li>below mode 15 the first column's text is at the margin + {@code w:tblInd}, so the grid
	 * is the larger of the cell margin and half the left border out from it, where
	 * TableWriter took the margin: it goes out further only where the border's half is the
	 * wider (no cell margins: case 11, 1.5pt for a 3pt border); a right-aligned table's last
	 * text ends on the column's end, mirrored.  Not a nested table, whose grid Word puts on its
	 * cell's content edge ({@link #nestedTableGridEdge}).</li>
	 * </ul>
	 *
	 * <p>A centred table's grid is centred, as TableWriter has it (table-floating-offset-sides:
	 * Word's borders within 0.1pt of docx4j's).  The cell text is {@link #cellLineWidth}'s.
	 * Where the borders on one side differ from row to row, the first row's decides.  Before
	 * {@link #cellLineWidth}, which changes the margins read here.</p>
	 *
	 * @since 17.3.3
	 */
	static void tableBorderEdges(Document doc) {
		for (Element tbl : elements(doc, "table")) {
			String edge = tbl.getAttribute(HINT_BORDER_EDGE);
			tbl.removeAttribute(HINT_BORDER_EDGE);
			if (edge.length() == 0 || !"collapse".equals(tbl.getAttribute("border-collapse"))) continue;
			Element row = firstRow(tbl);
			if (row == null) continue;
			List<Element> cells = new ArrayList<>();
			for (Element c : childElements(row)) if (isFo(c, "table-cell")) cells.add(c);
			if (cells.isEmpty()) continue;
			boolean end = edge.endsWith("end");
			Element cell = cells.get(end ? cells.size() - 1 : 0);
			String side = end ? "right" : "left";
			double half = Math.max(outerBorderPt(tbl, side), cellBorderPt(cell, side)) / 2;
			double shift;
			if (edge.startsWith("text")) {
				if (insideTableCell(tbl)) continue;
				shift = Math.max(0, half - cellMarginPt(cell, side));
				if (!end) shift = -shift;
			} else {
				shift = end ? -half : half;
			}
			if (shift == 0) continue;
			double indent = lengthPt(tbl.getAttribute("start-indent"));
			tbl.setAttribute("start-indent", org.docx4j.fonts.WordLineMetrics.format(indent + shift));
		}
	}

	/** A table's first row: its header's, else its body's.  @since 17.3.3 */
	private static Element firstRow(Element tbl) {
		for (Element part : childElements(tbl)) {
			if (!isFo(part, "table-header") && !isFo(part, "table-body")) continue;
			for (Element row : childElements(part)) if (isFo(row, "table-row")) return row;
		}
		return null;
	}

	/**
	 * Word applies the mode-14 grid-edge shift to a <em>top-level</em> table only.  A
	 * table nested in a w:tc has its grid edge on the containing cell's content edge,
	 * with its own cell margin added on top: measured on a mode-14 header (page margin
	 * 28.35pt, outer w:tblInd 108, cell margin 108), Word's clip for a nested table runs
	 * from 33.9 = 28.35 + 5.4 and its text lands at 39.1, where docx4j drew it at 34.0 -
	 * one cell margin left, on every cell of every nested table.  There were 45 of them
	 * across 11 corpus documents, and it was the first divergence in four.
	 *
	 * <p>Whether a table is nested is not known where the shift is computed - in the XSLT
	 * pathway the w:tbl reaching the table writer was unmarshalled on its own, so it has
	 * no parent - but it is plain here, which also keeps the two pathways identical.</p>
	 *
	 * @since 17.1.0
	 */
	static void nestedTableGridEdge(Document doc) {
		for (Element tbl : elements(doc, "table")) {
			if (!tbl.hasAttribute(HINT_GRID_SHIFT)) continue;
			double shift = lengthPt(tbl.getAttribute(HINT_GRID_SHIFT));
			tbl.removeAttribute(HINT_GRID_SHIFT);
			if (shift == 0 || !insideTableCell(tbl)) continue;
			double indent = lengthPt(tbl.getAttribute("start-indent"));
			tbl.setAttribute("start-indent", org.docx4j.fonts.WordLineMetrics.format(indent + shift));
		}
	}

	/** "center" or "right" on an fo:table TableWriter.applyStartIndent aligned on the page's
	 *  text column; {@link #HINT_TABLE_WIDTH} its width.  @since 17.3.3 */
	public static final String HINT_TABLE_ALIGN = "docx4j-table-align";
	public static final String HINT_TABLE_WIDTH = "docx4j-table-width";

	/**
	 * A centred or right-aligned table nested in a cell is aligned within that cell's
	 * content, not the page's text column.  Measured (CR-041, probes table-align-survey
	 * and table-align-p0): a 4000-twip table centred in a full-width cell has Word's inner
	 * grid edge at 197.65pt, the cell content's centre, where docx4j, centring on the page's
	 * column from the cell's content edge, put it at 203.4; right-aligned, its end is on the
	 * cell content's end (Word's last column 417.7..517.7 on a content edge of 517.9), where
	 * docx4j drew it at the cell's start.  Nesting is only known here (see
	 * {@link #nestedTableGridEdge}).  The cell's padding is read before {@link #cellLineWidth}
	 * gives some of it back.  @since 17.3.3
	 */
	static void nestedTableAlignment(Document doc) {
		for (Element tbl : elements(doc, "table")) {
			if (!tbl.hasAttribute(HINT_TABLE_ALIGN)) continue;
			String align = tbl.getAttribute(HINT_TABLE_ALIGN);
			double width = lengthPt(tbl.getAttribute(HINT_TABLE_WIDTH));
			tbl.removeAttribute(HINT_TABLE_ALIGN);
			tbl.removeAttribute(HINT_TABLE_WIDTH);
			Element cell = ancestorCell(tbl);
			if (cell == null || width <= 0) continue;
			double content = cellContentWidthPt(cell);
			if (content <= 0) continue;
			double indent = "right".equals(align) ? content - width : (content - width) / 2;
			tbl.setAttribute("start-indent", org.docx4j.fonts.WordLineMetrics.format(indent));
		}
	}

	private static boolean insideTableCell(Element el) {
		for (Node n = el.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			if (isFo((Element) n, "table-cell")) return true;
		}
		return false;
	}

	/**
	 * A column Word's autofit pass sized holds its widest cell content on one line,
	 * because that content is what set the width: measured on {@code table-autofit-wrap},
	 * Word's three columns are the widest content plus the cell margins (127.4 = 116.1 +
	 * 10.8) and each is drawn whole, the widest bleeding 0.4pt of its right margin.  FOP
	 * takes the cell's borders off the content width as well - half of each collapsed
	 * border, all of a separate one - so exactly those lines were re-broken: all three
	 * columns of that probe wrapped, and in {@code pbdr-space} a cell's "second line 0"
	 * (47.1pt of content in a 47.1pt column) came out on two lines.
	 *
	 * <p>The border allowance is given back as a smaller end padding, which leaves the
	 * text's start - the grid edge plus half the border plus the left cell margin (§6.2)
	 * - exactly where it was, and lets the content reach as far past the right cell
	 * margin as Word lets it.
	 *
	 * <p><b>A collapsed border costs a cell's text measure nothing, in a grid-sized cell
	 * as much as in a content-sized one.</b>  Measured on {@code table-cell-measure},
	 * whose every table holds one line in a column that line's own advance sized (its
	 * advance rounded up to a whole twip, plus two twips, plus the two 108-twip cell
	 * margins) and whose three rows give their end cell margin back nothing, half the
	 * border width and the whole border width: Word wraps <em>no</em> row of the
	 * collapsed 0.5, 1.5 and 3pt tables, where FOP's half-of-each-border charge wrapped
	 * the first row of the 0.5pt table and the first two of the others.  That settles
	 * H12 and generalises 17.1.0's content-sized rule, which the {@code table-fixed} and
	 * {@code table-cellspacing} goldens had appeared to contradict - their lines had no
	 * slack at all, so all they said was that <em>something</em> was charged.
	 *
	 * <p>With <b>separate</b> borders ({@code w:tblCellSpacing}) Word charges what FOP
	 * charges: the same probe's three cell-spacing tables wrap all three rows in Word
	 * and here alike, which is two whole border widths.  Nothing is given back there.
	 *
	 * <p>Until 17.1.0 a tenth of a point of the allowance was held back where the width
	 * came from the grid, because FOP's line measure ran that much narrow - its glyph
	 * advances were truncated to 1/1000 em rather than rounded.  They are rounded now
	 * ({@code org.docx4j.fop.fonts.WordGlyphWidths}), so the whole allowance is given
	 * back, and {@code table-fixed}, {@code table-cellspacing} and
	 * {@code table-cell-measure} all keep the lines Word keeps without it.
	 *
	 * <p><b>The border FOP charges is the collapsed one</b>, the wider of the cell's own and
	 * its neighbour's, so that is what is given back (17.3.1).  Measured on
	 * {@code table-cell-measure-neighbour}: a right cell with no left border of its own, next
	 * to a left cell with a 1pt right border, keeps a line 0.48pt wider than its nominal
	 * measure on one line in Word, where docx4j, giving back only the cell's own (nil)
	 * border, charged half the neighbour's and wrapped it; the reverse pairing, and both
	 * 1pt, already matched.  Corpus document 13743's cells were 0.48pt narrow on this
	 * account (64 lines).  Not where a row-spanning cell leaves the rows' siblings out of
	 * step with the columns.</p>
	 *
	 * <p><b>Where the text starts</b> (CR-044 phase 3, 17.3.3).  Word puts a cell's text at its
	 * grid line plus the larger of its cell margin and half the collapsed border at its start,
	 * whatever the other borders are: measured on the {@code table-border-geometry} probes (modes
	 * 15, 14, 12 and 11; 0.5 to 6pt borders, a 3pt border between 0.5pt ones, no cell margins).
	 * FOP puts it at the grid line plus half that border plus the start padding, so the start
	 * padding is the larger of the margin and half the border, less half the border: the margin
	 * less half the border, as a rule.  At the table's edge the border is the wider of the cell's
	 * and the table's, as FOP collapses it.  Until 17.3.3 the start padding kept the margin,
	 * which put the text half its start border right of Word's below mode 15 (0.24pt for a 0.5pt
	 * border, 1.5pt for 3pt), and beside a start border unlike the table's left one in mode 15,
	 * where the grid was also half the left border out ({@link #tableBorderEdges}).</p>
	 *
	 * <p><b>The measure is Word's</b> (17.3.9): the column less the two margins, each read to the
	 * twip ({@link #cellMarginPt}; the margin is written in millimetres, so 108 twips came out
	 * 5.414pt), with half of each collapsed border given back as before.  Until 17.3.9 the end
	 * padding took what the start padding gave up, keeping the 17.1.0 allowance's measure, which
	 * was 0.024pt short of Word's for the default margin (and from -0.028 to +0.51pt for others).
	 * Making it Word's alone lost lines both ways (gates b279 and b614: 12301 -194, 6380 -143),
	 * because FOP's glyph advances were whole 1/1000 em, out by as much over a line; with the
	 * exact advances ({@code org.docx4j.fop.fonts.WordWidthsLazyFont}) and the two-pass render's
	 * first pass in the rendering fonts, it is Word's.  Not where the cell's start border is
	 * the table's edge or a neighbour's and wider than twice the margin (4957: a 1.5pt edge over
	 * cells with 0.25pt borders of their own), which keeps the allowance's measure, Word's there
	 * not measured.  A right-to-left table ({@code w:bidiVisual}; not measured) keeps its
	 * start padding as well.</p>
	 *
	 * @since 17.1.0
	 */
	static void cellLineWidth(Document doc) {
		java.util.Map<Element, Boolean> rowSpans = new java.util.HashMap<>();
		for (Element cell : elements(doc, "table-cell")) {
			Element tbl = ancestorTable(cell);
			if (tbl == null) continue;
			// a separate border is Word's charge as well as FOP's; only a collapsed one
			// (which FOP charges half of to each of the two cells it separates) is free
			if ("separate".equals(tbl.getAttribute("border-collapse"))) continue;
			boolean spans = rowSpans.computeIfAbsent(tbl, WordLayoutFixups::spansRows);
			// the end side is the one to take it from: the start padding places the text
			boolean rtl = "rl-tb".equals(writingMode(cell));
			String endSide = rtl ? "padding-left" : "padding-right";
			double end = allowanceEndPt(cell, endSide, spans);
			if (rtl) {
				if (end != lengthPt(cell.getAttribute(endSide))) cell.setAttribute(endSide, pt(end));
				continue;
			}
			double[] sides = collapsedSideBordersPt(cell, tbl, spans);
			if (sides[0] > cellBorderPt(cell, "left") && sides[0] / 2 > cellMarginPt(cell, "left")) {
				// a start border the cell has not got itself (the table's edge, or a neighbour's),
				// wider than twice its margin: where Word starts the text and measures the line
				// there is not measured, so the measure stays the allowance's (17.3.3), as 4957's
				// cells under a 1.5pt table edge with a 0.25pt border of their own need
				double start = textStartPaddingPt(cell, tbl, spans);
				end += lengthPt(cell.getAttribute("padding-left")) - start;
				cell.setAttribute("padding-left", org.docx4j.fonts.WordLineMetrics.format(start));
				cell.setAttribute("padding-right", org.docx4j.fonts.WordLineMetrics.format(Math.max(0, end)));
				continue;
			}
			// Word's measure: the column less the two margins, each to the twip (17.3.9); a padding
			// already that value (none at all, in a cell with no margin) is left as it is
			double start = sides[0] > 0 ? textStartPaddingPt(cell, tbl, spans) : cellMarginPt(cell, "left");
			end = wordPaddingPt(cellMarginPt(cell, "right"), sides[1]);
			setPaddingPt(cell, "padding-left", start);
			setPaddingPt(cell, "padding-right", Math.max(0, end));
		}
	}

	/**
	 * The end padding the border allowance leaves: the padding less half of each collapsed side
	 * border (the wider of the cell's own and its neighbour's), as {@link #cellLineWidth} has
	 * written it since 17.1.0.  @since 17.3.3
	 */
	private static double allowanceEndPt(Element cell, String endSide, boolean spans) {
		double left = cellBorderPt(cell, "left"), right = cellBorderPt(cell, "right");
		if (!spans) {
			Element before = siblingCell(cell, false), after = siblingCell(cell, true);
			if (before != null) left = Math.max(left, cellBorderPt(before, "right"));
			if (after != null) right = Math.max(right, cellBorderPt(after, "left"));
		}
		double give = 0.5 * (left + right);
		double padding = lengthPt(cell.getAttribute(endSide));
		// nothing to give back; FO padding cannot go negative
		if (give <= 0 || padding <= 0) return padding;
		return lengthPt(pt(Math.max(0, padding - give)));
	}

	/** The start padding that puts a left-to-right cell's text where Word's is: the larger of
	 *  its margin and half its collapsed start border, less that half.  @since 17.3.3 */
	private static double textStartPaddingPt(Element cell, Element tbl, boolean spans) {
		double border = collapsedSideBordersPt(cell, tbl, spans)[0];
		return border > 0 ? wordPaddingPt(cellMarginPt(cell, "left"), border) : lengthPt(cell.getAttribute("padding-left"));
	}

	/**
	 * The collapsed border FOP draws at a cell's left and right, in points: the wider of the
	 * cell's own and its neighbour's, or the table's at the table's edge.  The cell's own alone
	 * where a row-spanning cell leaves the rows' siblings out of step with the columns.
	 *
	 * @since 17.3.3
	 */
	private static double[] collapsedSideBordersPt(Element cell, Element tbl, boolean spansRows) {
		double left = cellBorderPt(cell, "left"), right = cellBorderPt(cell, "right");
		if (!spansRows) {
			Element before = siblingCell(cell, false), after = siblingCell(cell, true);
			left = Math.max(left, before != null ? cellBorderPt(before, "right") : outerBorderPt(tbl, "left"));
			right = Math.max(right, after != null ? cellBorderPt(after, "left") : outerBorderPt(tbl, "right"));
		}
		return new double[] { left, right };
	}

	/**
	 * A cell's margin at a side, as the docx has it: in twips.  AbstractCellMargin writes it in
	 * millimetres to two decimals, Word's default 108 twips as 1.91mm = 5.414pt, which would put
	 * the text 0.014pt right of Word's; the rounding is under half a twip, so the nearest twip is
	 * the margin.  Read before {@link #cellLineWidth} rewrites the padding.  @since 17.3.3
	 */
	private static double cellMarginPt(Element cell, String side) {
		return Math.round(lengthPt(cell.getAttribute("padding-" + side)) * 20) / 20.0;
	}

	/** A cell's padding at a side, to the millipoint, unless it is that already.  @since 17.3.9 */
	private static void setPaddingPt(Element cell, String attr, double pt) {
		if (Math.abs(lengthPt(cell.getAttribute(attr)) - pt) < 1e-9) return;
		cell.setAttribute(attr, org.docx4j.fonts.WordLineMetrics.format(pt));
	}

	/** Word's text inset at a side of a cell as FO padding: the larger of the cell margin and
	 *  half the collapsed border there, less the half FOP adds itself.  @since 17.3.3 */
	private static double wordPaddingPt(double margin, double border) {
		return Math.max(margin, border / 2) - border / 2;
	}

	/** A cell border's width in points, 0 where its style draws nothing.  @since 17.3.1 */
	private static double cellBorderPt(Element cell, String side) {
		String style = cell.getAttribute("border-" + side + "-style");
		if ("none".equals(style) || "hidden".equals(style)) return 0;
		return lengthPt(cell.getAttribute("border-" + side + "-width"));
	}

	/** The table-cell before (or after) this one in its row, or null.  @since 17.3.1 */
	private static Element siblingCell(Element cell, boolean next) {
		for (Node n = next ? cell.getNextSibling() : cell.getPreviousSibling(); n != null;
				n = next ? n.getNextSibling() : n.getPreviousSibling()) {
			if (n instanceof Element) return isFo((Element) n, "table-cell") ? (Element) n : null;
		}
		return null;
	}

	/** Whether any cell of this table spans rows.  @since 17.3.1 */
	private static boolean spansRows(Element table) {
		for (Element c : descendants(table, "table-cell")) {
			String r = c.getAttribute("number-rows-spanned");
			if (r.length() > 0 && !"1".equals(r)) return true;
		}
		return false;
	}

	/*
	 * Held back: <b>Word reserves a collapsed top border above the first row's content;
	 * FOP reserves half of it.</b>  A collapsed border is centred on the boundary it
	 * draws, so FOP charges each of the two cells it separates half - and at the top of a
	 * table the outer half falls outside the table.  Two measurements, which do not agree
	 * on how much: a table whose outer border-top-width is 0.5pt opening with a nested
	 * table carrying its own 0.5pt has Word's first header baseline at 23.5 against ours
	 * 22.2 (-1.3pt), and a body table with two stacked 0.5pt borders has Word's first four
	 * baselines 43.9 / 53.5 / 63.4 / 72.5 against ours 42.9 / 52.6 / 62.3 / 71.5 (a flat
	 * -1.0pt = 2 x 0.5).
	 *
	 * Adding the border to the first row's cells' padding-top was measured over the three
	 * corpora both ways, and neither is a clear gain: the whole width is +0.0003 and
	 * +0.0004 of mean line parity on two corpora, with a page count reached on one, but
	 * -0.0001 on the third and a page count lost there; half the width is +0.0001 and
	 * +0.0003, page count reached on one and kept everywhere, but still -0.0001 (12 of
	 * 40340 lines, no document moved by 0.005) on the third.  Which of the two Word
	 * actually reserves is what the corpus cannot settle - the two measurements above
	 * disagree - so this wants a probe golden made in Word: a two-row table with
	 * w:tblBorders all sz="4" at the very top of the body, and the row-2 first baseline
	 * compared.  padding-top on the cell is the mechanism when it lands (an fo:table-cell
	 * is a reference area, so space-before on its first block is conditional and FOP
	 * discards it); it is the block-progression counterpart of cellLineWidth, which is
	 * about the inline measure, and does not contradict it.
	 */

	/** BrWriter's mark on the fo:block a {@code w:br w:type="page"} became, which tells
	 *  it from the break a {@code w:pageBreakBefore} puts on the paragraph's own block.
	 *  @since 17.1.0 */
	public static final String HINT_BREAK_RUN = "docx4j-break-run";

	/** BrWriter's mark on the fo:block a line break {@code w:br w:clear="all|left|right"} became: the value, which
	 *  {@link #clearBreaks} turns into a continuation block carrying {@code clear}.  @since 17.3.9 */
	public static final String HINT_BREAK_CLEAR = "docx4j-break-clear";

	/**
	 * A line break that clears floating objects ({@code w:br w:type="textWrapping" w:clear="all|left|right"}):
	 * Word sets what follows it below the floats on that side (ndb a4a4ad540d: an empty centred paragraph holding two
	 * square-wrapped logos ends in a clear="all" break, and Word sets the empty line after it, and everything after,
	 * below both logos).  Bridge round gold-w17 (Word 16.0.20326.20440, two square-wrapped pictures, the right the
	 * lower): clear="all" sets what follows below both, at a paragraph's end, mid-paragraph ("after the break" starts
	 * at the band's foot) and in a paragraph of its own; clear="right" below both (the right picture is the lower, so
	 * not told from all); clear="left" clears nothing, the text after it staying beside both pictures.  The
	 * paragraph's block is split at an all or right break: what follows the break, its inline wrappers cloned, moves
	 * into a continuation block after the paragraph, which carries {@code clear} (all both, right end), the
	 * paragraph's space-after and no first-line indent; the break's own block goes.  A left break stays a plain line
	 * break.  Where nothing that draws text precedes the break, the paragraph
	 * keeps a space, so that its first line still takes its place beside the floats.  @since 17.3.9
	 */
	static void clearBreaks(Document doc) {
		List<Element> breaks = new ArrayList<Element>();
		for (Element block : elements(doc, "block")) {
			if (block.getAttribute(HINT_BREAK_CLEAR).length() > 0) breaks.add(block);
		}
		for (Element br : breaks) {
			String clear = br.getAttribute(HINT_BREAK_CLEAR);
			br.removeAttribute(HINT_BREAK_CLEAR);
			// clear="left" clears nothing in Word (gold-w17 K2: the text after it stays beside both pictures), so that
			// break stays the plain line break it was
			if ("left".equals(clear)) continue;
			Element para = enclosingParagraph(br);
			if (para == null || para == br) continue;
			String foClear = "right".equals(clear) ? "end" : "both";
			// the height breakOnlyLineHeights gave a break alone on its line (its run's), for the paragraph's line below
			String ownLine = br.getAttribute("line-height");
			// what follows the break, level by level up to the paragraph, each inline wrapper cloned for the part moved
			List<Node> level = followingSiblings(br);
			Node parent = br.getParentNode();
			parent.removeChild(br);
			while (parent != para && parent instanceof Element) {
				List<Node> next = new ArrayList<Node>();
				if (!level.isEmpty()) {
					Element clone = (Element) parent.cloneNode(false);
					clone.removeAttribute("id");
					for (Node n : level) clone.appendChild(n);
					next.add(clone);
				}
				next.addAll(followingSiblings(parent));
				level = next;
				parent = parent.getParentNode();
			}
			Element rest = (Element) para.cloneNode(false);
			rest.removeAttribute("id");
			rest.setAttribute("clear", foClear);
			rest.setAttribute("space-before", "0pt");
			if (rest.hasAttribute("text-indent")) rest.setAttribute("text-indent", "0pt");
			rest.removeAttribute("break-before");
			if (para.hasAttribute("space-after")) para.setAttribute("space-after", "0pt");
			for (Node n : level) rest.appendChild(n);
			if (!drawsText(rest)) {
				rest.setAttribute("white-space-treatment", "preserve");
				rest.appendChild(doc.createTextNode(" "));
			}
			if (!drawsText(para)) {
				para.setAttribute("white-space-treatment", "preserve");
				para.appendChild(doc.createTextNode(" "));
				/* That line is the break's, so it is as tall as the break's run makes it (breakOnlyLineHeights; the
				 * break's block, which carried the height, has gone): the paragraph's line box, baseline and
				 * line-height scaled to it.  Corpus real3 11257: a paragraph holding only <w:br w:clear="all"/> in
				 * an 11pt Arial run, its mark 12pt Times New Roman, at 1.5 lines: Word has 657.8 from the line
				 * before it to a caption 39 paragraphs on, which is an 11pt line (18.97) and the mark's 12pt one
				 * (20.70) - 657.87 - where two 11pt lines gave 656.14 and two 12pt ones 659.59.  @since 17.3.9 */
				double own = ownLine.endsWith("pt") ? lengthPt(ownLine) : 0;
				double line = para.getAttribute("line-height").endsWith("pt") ? lengthPt(para.getAttribute("line-height")) : 0;
				if (own > 0 && line > 0 && Math.abs(own - line) > 0.001) {
					double ratio = own / line;
					para.setAttribute("line-height", pt(own));
					String ns = extensionNamespace();
					if (ns != null) {
						for (String name : new String[] { "line-box", "baseline" }) {
							String v = para.getAttributeNS(ns, name);
							if (v.endsWith("pt")) para.setAttributeNS(ns, "docx4j:" + name, pt(lengthPt(v) * ratio));
						}
					}
				}
			}
			para.getParentNode().insertBefore(rest, para.getNextSibling());
		}
	}

	/** The nodes after this one among its parent's children, in order.  @since 17.3.9 */
	private static List<Node> followingSiblings(Node n) {
		List<Node> out = new ArrayList<Node>();
		for (Node s = n.getNextSibling(); s != null; s = s.getNextSibling()) out.add(s);
		return out;
	}

	/** Whether the element holds text that sets a line (a no-break space counts), outside any positioned container.
	 *  @since 17.3.9 */
	private static boolean drawsText(Element e) {
		for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c.getNodeType() == Node.TEXT_NODE) {
				String t = c.getNodeValue();
				if (t != null && (t.trim().length() > 0 || t.indexOf(' ') >= 0)) return true;
			} else if (c instanceof Element) {
				String name = ((Element) c).getLocalName();
				if ("block-container".equals(name) && ((Element) c).hasAttribute("absolute-position")) continue;
				if ("float".equals(name)) continue;
				if ("external-graphic".equals(name) || "instream-foreign-object".equals(name)) return true;
				if (drawsText((Element) c)) return true;
			}
		}
		return false;
	}

	/** XsltFOFunctions' mark on the block of a paragraph whose <em>own</em> {@code w:pPr}
	 *  carries {@code w:pageBreakBefore}, as against one its style gives it.  A
	 *  {@code w:br w:type="page"} at the head of a paragraph is turned into exactly that
	 *  by the PageBreak preprocess, so this is how a hard break is told from a style's
	 *  break once the FO is built ({@link #listItemPageBreaks}).  A {@code w:pageBreakBefore}
	 *  a user applied to the paragraph directly looks the same, and is read as a hard
	 *  break too - the one shape this cannot tell apart.
	 *  @since 17.2.0 */
	public static final String HINT_BREAK_DIRECT = "docx4j-break-direct";

	/** The nearest writing-mode in force on this element, or null. */
	private static String writingMode(Element el) {
		for (Node n = el; n instanceof Element; n = n.getParentNode()) {
			String v = ((Element) n).getAttribute("writing-mode");
			if (v != null && v.length() > 0) return v;
		}
		return null;
	}

	/** The nearest ancestor fo:table of this element, or null. */
	private static Element ancestorTable(Element el) {
		for (Node n = el.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			if (isFo((Element) n, "table")) return (Element) n;
		}
		return null;
	}

	/**
	 * A {@code w:br w:type="column"} in a section which <em>has</em> another column to go
	 * to is a column break, not the line break docx4j made of it until 17.1.0: Word takes
	 * the break there, and what follows it opens the next column (&#xa7;7.3).  The
	 * paragraph has already been divided at the break by
	 * {@code ConversionSectionWrapperFactory} (via {@code ColumnBreaks}), which leaves the
	 * break at the head of the half which follows it, so all that is left here is to move
	 * it off the inline it may sit in and onto that half's block.
	 *
	 * <p>Where the section has one column there is nowhere to break to - Word's own
	 * columns are the region body's - and the break stays the line break it was.  A break
	 * with content before it in its block is one such (nothing divided it), and is left
	 * alone as well.</p>
	 *
	 * <p>The half which follows the break takes a line even where the break ends the
	 * paragraph and nothing is left of it but its mark; that is
	 * {@link #emptyLineForBlockWithNoContent}'s doing, which is why this runs first.</p>
	 *
	 * @since 17.1.0
	 */
	static void columnBreaks(Document doc) {
		List<Element> breaks = new ArrayList<Element>();
		for (Element block : elements(doc, "block")) {
			if (block.getAttribute(HINT_COLUMN_BREAK).length() > 0) breaks.add(block);
		}
		for (Element block : breaks) {
			block.removeAttribute(HINT_COLUMN_BREAK);
			Element para = enclosingParagraph(block);
			if (para == null || columnCount(para) <= 1) continue;
			// not inside a table: a break there belongs to the table, as a page break
			// does (§3.3), and FOP would break the table where it found it
			if (insideTableCell(para)) continue;
			if (contentPrecedesInBlock(para, block)) continue;
			block.getParentNode().removeChild(block);
			String existing = para.getAttribute("break-before");
			if (existing.length() == 0 || "auto".equals(existing)) {
				para.setAttribute("break-before", "column");
			}
			// where the break ended the paragraph, all that is left of the half which
			// opens the column is its mark, which takes a line of its own (§7.3).  The
			// block was not empty when createBlock wrote it, so it has no placeholder of
			// its own and emptyLineForBlockWithNoContent leaves it alone.
			if (!para.hasChildNodes()) {
				para.setAttribute("white-space-treatment", "preserve");
				para.appendChild(doc.createTextNode(" "));
			}
		}
	}

	/** Whether anything which draws comes before this element in the block, in document
	 *  order.  (The element is a descendant of the block.)  @since 17.1.0 */
	private static boolean contentPrecedesInBlock(Element block, Element before) {
		return !scanUntil(block, before, new boolean[1]);
	}

	/** @return true where the scan reached {@code stop} without finding content; state[0]
	 *  records whether it has been reached. */
	private static boolean scanUntil(Node n, Element stop, boolean[] reached) {
		for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c == stop) {
				reached[0] = true;
				return true;
			}
			if (c.getNodeType() == Node.TEXT_NODE || c.getNodeType() == Node.CDATA_SECTION_NODE) {
				String v = c.getNodeValue();
				if (v != null && v.trim().length() > 0) return false;
				continue;
			}
			if (!(c instanceof Element)) continue;
			Element e = (Element) c;
			if (isFo(e, "inline") || isFo(e, "basic-link") || isFo(e, "wrapper")
					|| isFo(e, "bidi-override") || isFo(e, "block")) {
				if (!scanUntil(e, stop, reached)) return false;
				if (reached[0]) return true;
				continue;
			}
			if (isFo(e, "block-container") || isFo(e, "float")) continue; // out of the flow
			return false; // external-graphic, leader, page-number, ...
		}
		return true;
	}

	/**
	 * Whether the paragraph mark Word moves past a page break takes a line at the top of the
	 * next page: where the document states {@code w:splitPgBreakAndParaMark} ("Always Move
	 * Paragraph Mark to Page after a Page Break", ECMA-376-1 17.15.1) on, in any mode, and
	 * below mode 12 unless the document states it off.  Measured on the six corpus documents
	 * which state it and hold a break-only paragraph, each of whose next page Word starts that
	 * mark's line lower than docx4j did: 11657 (mode 11) 23pt, the Normal mark's 14pt line and
	 * its 9pt after, above a contents title; 4899 46pt, a 1.5-spaced line above a heading
	 * whose space-before then counts; 6693 (mode 14) 12pt; 13749 13pt; 10182 11.8pt; 4712
	 * 9.3pt.  No document leaves it unstated in mode 11, and none states it in modes 12 to 15
	 * but 6693; the documents that state nothing in those modes give the mark no line (the
	 * pagebreak-paragraph probes, and the three documents a line there once cost a page each).
	 * @since 17.3.1
	 */
	static boolean markKeepsLineAfterBreak(org.docx4j.model.CompatibilityOptions compat) {
		if (compat == null) return false;
		org.docx4j.model.CompatibilityOptions.Flag f
				= org.docx4j.model.CompatibilityOptions.Flag.SPLIT_PG_BREAK_AND_PARA_MARK;
		if (compat.isStated(f)) return compat.is(f);
		return compat.mode() < 12;
	}

	static void mergePageBreakParagraphs(Document doc, int compatibilityMode) {
		mergePageBreakParagraphs(doc, org.docx4j.model.CompatibilityOptions.ofMode(compatibilityMode));
	}

	/**
	 * @param compat the compatibility mode decides whether a numbered paragraph (an
	 *        fo:list-block) takes the break (from mode 12, 17.3.1).  Until 17.2.0
	 *        {@code w:compat/w:suppressSpBfAfterPgBrk} ("Do Not Use Space Before On First
	 *        Line After a Page Break", ECMA-376-1 17.15.1) was read here to decide whether
	 *        the paragraph the break moves onto keeps its space-before.  It does not:
	 *        Word drops it whatever the flag says and whatever the compatibility mode is
	 *        (CR-001 batch 43, M30 - the four page-top-space-before goldens are identical,
	 *        and the one which states the flag is byte-for-byte the one which does not).
	 * @since 17.1.0
	 */
	static void mergePageBreakParagraphs(Document doc, org.docx4j.model.CompatibilityOptions compat) {
		List<Element> empties = new ArrayList<>();
		for (Element block : elements(doc, "block")) {
			if (!"page".equals(block.getAttribute("break-before"))) continue;
			// A break-only paragraph whose w:br run carries w:rPr leaves an empty fo:inline
			// behind when the break moves to the block, and isEmpty - which looks for any
			// element child - then refused the block.  Where such a block *opens* its flow
			// it is the empty page a typeless w:sectPr followed by a break-only paragraph
			// makes, and refusing it lost that page: measured on a corpus document with
			// five of them, where Word has six blank pages and docx4j emitted one.  Only
			// there: the collection is otherwise unchanged, so no block that paints
			// nothing but is not a flow's first is newly moved or dropped.  @since 17.2.0
			if (isEmpty(block) || (blankBlock(block) && opensFlow(block))) {
				empties.add(block);
			}
		}
		for (Element empty : empties) {
			Element next = nextElementSibling(empty);
			// a container which takes no space - a floating table or a picture already
			// positioned out of the flow - takes the break as a block does: that is what
			// the page of a page-anchored floating table begins with, and leaving the
			// empty block there cost a line at the top of it (measured on the
			// table-floating-anchor probe: Word's first paragraph at y=83.1, docx4j's at
			// 108.6).  @since 17.1.0
			// A table takes it too, measured (17.3.1): on the pagebreak-paragraph-compat
			// probes, a break-only paragraph followed by a table, Word's first row is at the
			// top of the next page in modes 12, 14 and 15 alike, where docx4j keeps the
			// paragraph's line (and its space-after) above it, 24.2pt.  Held off at first
			// (docx4j.convert.out.fo.wordLayout.tableTakesPageBreak): the kept line had been
			// standing in for two other differences, and taking it away cost the documents
			// that rest on them - 12802 (its continuous sections' own top margins, which Word
			// applies from the next page and docx4j did not) and 4994 (the line the break
			// paragraph keeps on the page before the break, pageBreakParagraphLine, off) -
			// where it brings 2703 and 6749 to Word's page count.  On since 17.3.1, with them
			// (CR-031 phase 2 for 12802, and the page-break line on).
			// A numbered paragraph is an fo:list-block, and takes the break as a block does.
			// It had been left out, so the break stayed on the empty block in front of it and,
			// where the numbered paragraph breaks the page itself (a heading whose style has
			// w:pageBreakBefore), there were two breaks and a page with nothing on it, which
			// Word does not have: measured on corpus document 13347, a break-only paragraph and
			// then "2. processen" in a style breaking before, Word's page 4 where docx4j had an
			// empty page 4 and every page after it one late.  From compatibility mode 12 only:
			// in mode 11 Word gives the mark moved past the break a line at the top of the next
			// page, above a numbered paragraph at least - measured on corpus document 11657
			// (mode 11), a break-only Normal paragraph and then a numbered Heading 1, whose
			// heading Word sets 24.7pt below the page top (the mark's 14pt line and its 9pt
			// space-after), which the empty block standing there reproduced; taking the break
			// moved it to the top and cost the document a page of 222.  The modes the
			// page-top probes measured (12, 14, 15) are those this rule was measured in.
			// @since 17.3.1
			// Where the document states w:splitPgBreakAndParaMark, in any mode, as well (6693,
			// mode 14): see markKeepsLineAfterBreak.  @since 17.3.1
			boolean listBlockTakes = !markKeepsLineAfterBreak(compat);
			if (next == null || !(isFo(next, "block") || (isFo(next, "list-block") && listBlockTakes)
					|| (isFo(next, "table") && tableTakesPageBreak())
					|| takesNoSpace(next))) {
				// Nothing left in this section for the break to move to.  Where another
				// section follows, its own page-sequence starts a page anyway and Word
				// does not add one for the break as well: measured on the tab-toc-pageref
				// probe, whose third section ends "page break paragraph, section-break
				// paragraph" - Word 6 pages, and the section after it opens page 4 at the
				// top; ours had a page 4 holding nothing but that empty block.  At the end
				// of the document the page was taken to be Word's (the page-blank probe ends
				// in a page break and Word gave it a ninth page), so the break stayed there.
				// @since 17.1.0
				// Nor at the end of the document, from compatibility mode 12 (17.3.1): the
				// mark after the break is Word's last line, on the page before it, and
				// nothing follows to start another page.  Measured on the five
				// document-end-break probes (mode 15: one paragraph; with 12pt after; in a
				// second, nextPage section; both; and a section with an earlier break-only
				// paragraph and text after it) and on the pagebreak-paragraph probes' case F
				// in modes 12, 14 and 15: Word ends each on its last page of text, where
				// docx4j added an empty page.  The page-blank golden (2026-09-09), whose
				// ending is the same, is the one reading that disagrees.  Below mode 12 Word
				// gives the mark moved past a break a line on the next page (11657, above), so
				// the break stays there.
				// "nothing left in this section" is nothing left in the *flow*, not merely
				// nothing left beside this block: a multi-column section wraps its
				// trailing material in a span="all" block, and the test used to ask for
				// the flow as the immediate parent.  Measured on a corpus document whose
				// three-column A3 section ends in exactly this shape: its FO's first flow
				// ended <block span="all">...<fo:block break-before="page"> </fo:block>
				// </block></flow>, the break was kept, and our page 2 was a second A3 page
				// carrying nothing but its running head, which Word does not emit.
				// @since 17.2.0
				// The block goes as well where it holds nothing (CR-031 D2).  It is the
				// empty half PageBreak split off the paragraph the break ended, and its
				// preserved space still opened a page of its own: on that document a second
				// A3 page carrying nothing but its running head.  Removing it was measured
				// in 17.2.0 and held back - it took the page, but line parity fell 0.8855 ->
				// 0.8217, because Word also emits two wholly blank pages there which docx4j
				// then did not (nextPage sections restarting at the parity of the page
				// before them, with odd and even headers), and taking a third page out moved
				// every page further from its Word counterpart.  Those pages are
				// XsltFOFunctions.restartParityBlankPage's, on since 17.3.1, and with both
				// the document has Word's 22 pages (line parity 0.8880 -> 0.9145, page
				// parity 0.3410 -> 0.9048).  Not where it carries an id, which something may
				// name, nor where it opens the flow as well - it would be the flow's only
				// block, and an fo:flow must hold one.  @since 17.3.1
				if (next == null && lastInFlow(empty)
						&& (sectionFollows(empty) || !markKeepsLineAfterBreak(compat))) {
					empty.removeAttribute("break-before");
					if (blankBlock(empty) && !empty.hasAttribute("id") && !opensFlow(empty)) {
						empty.getParentNode().removeChild(empty);
					}
				}
				continue;
			}
			// Every break costs a page boundary of its own, so where the break paragraph
			// is not the only thing between two pages it keeps its page rather than
			// being folded into what follows.  Two shapes, both measured on the
			// page-empty golden, where Word has 13 pages and folding gave 11:
			//   - the next block is itself a break paragraph with nothing on it (two
			//     break-only paragraphs, or two w:br in one paragraph, which PageBreak
			//     splits into two blocks): the material between the two breaks - here
			//     nothing but this paragraph's mark - is a page with nothing on it.
			//     Only where the next block is *empty*: a w:pageBreakBefore paragraph
			//     that follows a page break is already at the top of a page and Word
			//     adds none for it (page-empty's S6, and measured on two corpus
			//     documents whose Heading 1 style carries w:pageBreakBefore, where
			//     counting it cost two spurious pages of fourteen and one of seven);
			//   - this block opens the flow, i.e. a section break has just started a
			//     page: Word puts the mark on that page and the break makes another, so
			//     a typeless w:sectPr followed by a break-only paragraph is an empty
			//     page.  Merging moved the break onto the flow's first block, where FO
			//     ignores it.  Only where the block after it does not break the page on
			//     its own account: where the section's first paragraph holds a break
			//     with text after it, PageBreak has already split it in two and the
			//     second half carries the break, which is the one page Word gives
			//     (measured on a corpus document where counting both cost it Word's
			//     page count, 22 -> 23).
			// @since 17.1.0
			boolean nextAlreadyBreaks = "page".equals(next.getAttribute("break-before"));
			boolean nextBreaks = nextAlreadyBreaks && isFo(next, "block") && isEmpty(next);
			if (nextBreaks || (opensFlow(empty) && !nextAlreadyBreaks)) {
				if (!nextBreaks) next.setAttribute("break-before", "page");
				if (!empty.hasChildNodes()) {
					// FOP builds no page for a block with no area: give it the mark's line
					empty.setAttribute("white-space-treatment", "preserve");
					empty.appendChild(doc.createTextNode(" "));
				}
				continue;
			}
			// Where the mark keeps a line on the next page it keeps the break as well, and the
			// paragraph after it is no longer first on its page.  Not where that paragraph breaks
			// the page itself: there Word gives no page to the mark alone (13749, a break-only
			// paragraph and then one opening with a break, has its "Change history" on the next
			// page, 13pt down).  @since 17.3.1
			if (markKeepsLineAfterBreak(compat) && !nextAlreadyBreaks) {
				if (empty.getTextContent().length() == 0) {
					empty.setAttribute("white-space-treatment", "preserve");
					empty.appendChild(doc.createTextNode(" "));
				}
				continue;
			}
			if (!next.hasAttribute("break-before") || "auto".equals(next.getAttribute("break-before"))) {
				next.setAttribute("break-before", "page");
			}
			// The paragraph the break moves onto is first on its page and loses its
			// space-before, in every compatibility mode and whatever w:compat says.
			// Measured on the four page-top-space-before goldens (CR-001 batch 43, M30),
			// which are IDENTICAL to the digit - modes 12, 14 and 15, and mode 15 with
			// w:suppressSpBfAfterPgBrk stated, the last byte-for-byte the mode-15 one:
			// the heading (w:spacing w:before="480" and a 1pt w:pBdr) has its first line
			// at y=76.77 where an ordinary first line is at 74.61, the 2.16pt between
			// them being its border and the border's space, and mid-page the same heading
			// sits a full 24pt lower.  XSL-FO's own conditionality - discard at the start
			// of a reference area - is that rule, so nothing is retained here now; until
			// 17.2.0 w:suppressSpBfAfterPgBrk was consulted and the space was retained in
			// modes 12 and 14, which put the heading 24pt too low on every such page.
			// (A paragraph whose OWN first run is the break is a different shape and keeps
			// its space - measured, see listItemPageBreaks - as is the first paragraph of
			// a section, which retainSpaceBeforeAtFlowStart handles.)  @since 17.2.0
			// The empty block here is the paragraph mark Word moves to the page after the
			// break, which takes no line there.  The line the break itself ends - on the
			// page before it, sized by the mark - is the empty *first* half of the
			// paragraph, which PageBreak.process(pkg, true) splits off even where nothing
			// precedes the break (PP_PDF_PAGEBREAK_PARAGRAPH_LINE); that block carries no
			// break and is not visited here.  Giving this one a line as well cost three
			// corpus documents a page each, at breaks ending a text paragraph, whose
			// continuation is this same shape.  @since 17.2.0
			// Only a block with nothing in it at all is dropped: one admitted above for
			// holding no more than an empty inline keeps its line.  @since 17.2.0
			if (isEmpty(empty)) empty.getParentNode().removeChild(empty);
		}
	}



	/**
	 * Puts the renderer's {@code fox:page-sequence-master-reference} (fork CR-017) where a
	 * merged run's page masters change, from the {@link XsltFOFunctions#HINT_PART_MASTER} the
	 * FO exporter stamped on each tagged part's FOs (CR-031 phase 2), and removes the stamps.
	 *
	 * <p>The flow's block-level FOs are read in document order, each taking the stamp of its
	 * nearest stamped ancestor-or-self, and the first one whose master differs from the one in
	 * force carries the attribute.  Only an FO CR-017 accepts carries it - a block, a
	 * list-block, a table, or a block-container not absolutely positioned (one that is takes no
	 * place in the flow, so produces no box) - and only where its ancestors up to the flow are
	 * blocks or block-containers, so nothing inside a table, a list item, a footnote, a float
	 * or an inline is looked at.  Done last, so that a fixup which drops a part's first block
	 * (a break-only paragraph, mergePageBreakParagraphs) leaves the part starting at its next:
	 * every top-level FO of a part is stamped.  An FO a fixup made around stamped ones carries
	 * no stamp of its own and the boundary falls on the stamped FO inside it.  Nothing is
	 * stamped unless {@link XsltFOFunctions#pageMasterByContent} said so.</p>
	 *
	 * @since 17.3.1
	 */
	static void pageMastersByContent(Document doc) {
		String[] state = new String[2]; // [0] the master (and restart) in force, [1] "any"
		for (Element seq : elements(doc, "page-sequence")) {
			for (Node n = seq.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (n instanceof Element && isFo((Element) n, "flow")) {
					state[0] = null; // the page-sequence's own masters
					partBoundaries((Element) n, null, null, state);
				}
			}
		}
		NodeList all = doc.getElementsByTagName("*");
		for (int i = 0; i < all.getLength(); i++) {
			((Element) all.item(i)).removeAttribute(XsltFOFunctions.HINT_PART_MASTER);
			((Element) all.item(i)).removeAttribute(XsltFOFunctions.HINT_PART_RESTART);
		}
		if (state[1] != null) {
			doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:fox", org.docx4j.fonts.RunFontSelector.FOX_NS);
		}
	}

	/** A restarting part (XsltFOFunctions.HINT_PART_RESTART: "start,part[,keep]") is a boundary
	 *  even where its master is the one in force, and its marker carries the restart (fork
	 *  CR-017.2, CR-031 phase 3).  @since 17.3.1 */
	private static void partBoundaries(Element parent, String inherited, String inheritedRestart, String[] state) {
		for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			boolean block = isFo(el, "block");
			boolean container = isFo(el, "block-container")
					&& !"absolute".equals(el.getAttribute("absolute-position"))
					&& !"fixed".equals(el.getAttribute("absolute-position"));
			if (!block && !container && !isFo(el, "list-block") && !isFo(el, "table")) continue;
			String own = el.getAttribute(XsltFOFunctions.HINT_PART_MASTER);
			String master = own.length() > 0 ? own : inherited;
			String restart = own.length() > 0 ? el.getAttribute(XsltFOFunctions.HINT_PART_RESTART) : inheritedRestart;
			String key = master == null ? null : master + "|" + (restart == null ? "" : restart);
			if (key != null && !key.equals(state[0])) {
				el.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS,
						"fox:page-sequence-master-reference", master);
				if (restart != null && restart.length() > 0) {
					String[] r = restart.split(",");
					el.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS, "fox:page-number-restart", r[0]);
					if (r.length > 2 && "keep".equals(r[2])) {
						el.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS,
								"fox:page-number-restart-parity", "keep");
					}
				}
				state[0] = key;
				state[1] = "any";
			}
			if (block || container) partBoundaries(el, master, restart, state);
		}
	}

	/** {@code docx4j.convert.out.fo.wordLayout.tableTakesPageBreak}, default true: see
	 *  {@link #mergePageBreakParagraphs}.  @since 17.3.1 */
	static boolean tableTakesPageBreak() {
		return org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.tableTakesPageBreak", true);
	}

	/** Whether this block is the first thing its fo:flow holds, so that the section's own
	 *  page has just been started for it.  (A continuous section is merged into the
	 *  page-sequence before it, so a flow start is always a page start.)  @since 17.1.0 */
	private static boolean opensFlow(Element block) {
		Node parent = block.getParentNode();
		Element child = block;
		while (parent instanceof Element) {
			for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (!(n instanceof Element)) continue;
				if (n != child) return false;
				break;
			}
			if (isFo((Element) parent, "flow")) return true;
			child = (Element) parent;
			parent = parent.getParentNode();
		}
		return false;
	}

	/** Whether nothing follows this block anywhere up to its fo:flow, so that it is the
	 *  last thing its section holds however deeply it is wrapped (a multi-column section
	 *  puts its trailing material in a span="all" block).  The mirror of
	 *  {@link #opensFlow(Element)}.  @since 17.2.0 */
	private static boolean lastInFlow(Element block) {
		Node parent = block.getParentNode();
		Element child = block;
		while (parent instanceof Element) {
			for (Node n = child.getNextSibling(); n != null; n = n.getNextSibling()) {
				if (n instanceof Element) return false;
			}
			if (isFo((Element) parent, "flow")) return true;
			child = (Element) parent;
			parent = parent.getParentNode();
		}
		return false;
	}

	/** Whether another fo:page-sequence - another Word section - follows the one this
	 *  block is in, so that a page is started for it whatever this block asks for.
	 *  @since 17.1.0 */
	private static boolean sectionFollows(Element block) {
		Node seq = block;
		while (seq instanceof Element && !isFo((Element) seq, "page-sequence")) {
			seq = seq.getParentNode();
		}
		if (!(seq instanceof Element)) return false;
		for (Node n = seq.getNextSibling(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element && isFo((Element) n, "page-sequence")) return true;
		}
		return false;
	}

	// ------------------------------------------------------------ 2. flow start

		/**
	 * At the top of the first page of a section, Word applies the first paragraph's
	 * space-before reduced by the space-after of the last paragraph of the previous
	 * section (measured: 36pt before after a section-break paragraph with 0 / 10 /
	 * 20pt after gave 36 / 26 / 16pt; 6pt before after 20pt after gave 0).  On the
	 * first page of the document there is no previous paragraph, so the full value
	 * applies.  FO would discard it, hence conditionality="retain".
	 */
	static void retainSpaceBeforeAtFlowStart(Document doc) {
		double prevAfter = 0;
		boolean documentStart = true;
		for (Element flow : elements(doc, "flow")) {
			/* A numbered first paragraph is an fo:list-block, and its spacing is still on the block
			 * in its fo:list-item-body here - fixLists, later, moves it (conditionality and all) to
			 * the list-block - where firstBlock, descending to the label's block, never looked:
			 * measured on corpus document 12301, whose flow opens with a numbered TOC Heading
			 * (w:before 480), Word's "1 Contents" is at 129.1 and docx4j's was at 103.5, and the
			 * 24pt drove its TOC a page early; 13383's numbered heading at a section start the same
			 * (ledger8 item 20).  @since 17.3.1 */
			Element first = listBodyBlock(firstListBlock(flow));
			if (first == null) first = firstBlock(flow);
			if (first != null && isAutoSpaceBefore(first) && documentStart) {
				// HTML auto spacing (w:beforeAutospacing) is a margin, and a margin
				// collapses out at the top of the body: measured on a document whose
				// first paragraph carries it, every line of page 1 was exactly +14.0pt -
				// Word 73.5 / 86.7 / 98.2 / 109.7, docx4j 87.5 / 100.7 / 112.2 / 123.7.
				// An explicit w:spacing w:before is honoured there (the spacing-page-top
				// probe: 36pt before on the first paragraph of a document), so only the
				// automatic value goes.  @since 17.1.0
				/* At the document's start only.  A later section's first paragraph has its auto spacing as a
				 * stated space of its 14pt, less the previous section's last space-after (the branch below):
				 * round dx17-i705-w3 (Word 16.0.20326), a second section on a new page whose first paragraph has
				 * w:beforeAutospacing: its first baseline at 96.50 after a last paragraph with no space after,
				 * as with 14pt stated; 86.42 after 10pt; 82.34 after auto spacing after, which uses the 14pt up.
				 * Until 17.3.8 docx4j dropped it at every section's start (82.33 in all three), so corpus
				 * document 9775's second page stood 14pt high.  @since 17.3.8 */
				first.setAttribute("space-before", "0pt");
			} else if (first != null && lengthPt(first.getAttribute("space-before")) < 0) {
				// a floating table pulled up into the top margin (inFlowOffset), already retained: Word's own
				// spacing is never negative, so this is not a paragraph's space to reduce.  @since 17.3.9
			} else if (first != null && hasSpace(first, "space-before")) {
				double before = Math.max(0, lengthPt(first.getAttribute("space-before")) - prevAfter);
				if (before > 0) {
					first.setAttribute("space-before", org.docx4j.fonts.WordLineMetrics.format(before));
					first.setAttribute("space-before.conditionality", "retain");
				} else {
					first.setAttribute("space-before", "0pt");
				}
			}
			/* The previous section's last paragraph is the one carrying its break, which is not
			 * rendered where it is empty; its space-after then comes as a hint on the flow, where
			 * the flow's last block is the paragraph before it, or a table.  Measured on corpus
			 * document 13383 (ledger9 part B §9): a section ending in an empty Normal paragraph
			 * (after 0) after BodyText (after 6) - Word sets the next section's numbered heading
			 * (before 12) 12pt down, docx4j, reading the BodyText, 6; a section ending in an empty
			 * BodyText paragraph (after 6) after a table - Word 6, docx4j 12.  @since 17.3.1 */
			documentStart = false;
			String mark = flow.getAttribute(HINT_MARK_AFTER);
			flow.removeAttribute(HINT_MARK_AFTER);
			if (mark.length() > 0) {
				prevAfter = lengthPt(mark);
			} else {
				Element last = lastBlock(flow);
				prevAfter = (last == null || !hasSpace(last, "space-after")) ? 0 : lengthPt(last.getAttribute("space-after"));
			}
		}
	}

	/** On an fo:flow: the space-after of its section's empty break paragraph, which is not
	 *  rendered (XsltFOFunctions.sectionMarkSpaceAfter).  @since 17.3.1 */
	public static final String HINT_MARK_AFTER = "docx4j-mark-after";
	/** On a merged part's fo:block span="all": the space-before and space-after of the empty
	 *  paragraph carrying the part's break, which is not rendered (XsltFOFunctions.stampSpanMarks).
	 *  @since 17.3.5 */
	public static final String HINT_SPAN_MARK_BEFORE = "docx4j-span-mark-before";
	public static final String HINT_SPAN_MARK_AFTER = "docx4j-span-mark-after";

	/**
	 * A vertically aligned section counts its last paragraph's space-after as part of
	 * the block it aligns, so a bottom-aligned section's last line sits that much above
	 * the bottom margin.  {@code space-after.conditionality} defaults to discard at the
	 * end of a reference area, so FOP dropped it and put the last line on the margin.
	 *
	 * <p>Measured on {@code section-valign-bottom}, whose sections pair a last
	 * paragraph carrying 24pt of space-after with a control carrying none: Word's
	 * bottom-aligned pages close at y=743.7 and 767.5 - 23.8pt apart - where docx4j put
	 * both at 767.4, and its centre-aligned pair is 11.8pt apart, half of the same
	 * 24pt.  The controls already matched.  A section whose <em>first</em> paragraph
	 * carries 24pt of space-before is not moved by it (Word closes it at 767.5, the
	 * same as the control), so only the end is retained.</p>
	 *
	 * <p>Not settled, and not implemented: where the section's last block is a table,
	 * Word's aligned content also holds the empty paragraph a table must be followed
	 * by - its three table sections sit 15.7pt higher than ours, and 7.9pt for the
	 * centred one - but docx4j drops a paragraph whose only content is the
	 * {@code w:sectPr}, so there is nothing here to retain.</p>
	 *
	 * @since 17.1.0
	 */
	static void retainSpaceAfterInAlignedFlow(Document doc) {
		java.util.Set<String> aligned = verticallyAlignedMasters(doc);
		if (aligned.isEmpty()) return;
		for (Element seq : elements(doc, "page-sequence")) {
			if (!aligned.contains(seq.getAttribute("master-reference"))) continue;
			for (Element flow : descendants(seq, "flow")) {
				Element last = lastBlock(flow);
				if (last != null && hasSpace(last, "space-after")) {
					last.setAttribute("space-after.conditionality", "retain");
				}
			}
		}
	}

	/** The master names whose region-body is display-aligned other than at the top,
	 *  page-sequence-masters included through the masters they reference. */
	private static java.util.Set<String> verticallyAlignedMasters(Document doc) {
		java.util.Set<String> out = new java.util.HashSet<String>();
		for (Element spm : elements(doc, "simple-page-master")) {
			for (Element rb : descendants(spm, "region-body")) {
				String da = rb.getAttribute("display-align");
				if ("center".equals(da) || "after".equals(da)) {
					out.add(spm.getAttribute("master-name"));
					break;
				}
			}
		}
		if (out.isEmpty()) return out;
		for (Element psm : elements(doc, "page-sequence-master")) {
			for (Element ref : descendants(psm, "conditional-page-master-reference")) {
				if (out.contains(ref.getAttribute("master-reference"))) {
					out.add(psm.getAttribute("master-name"));
					break;
				}
			}
			for (Element ref : descendants(psm, "single-page-master-reference")) {
				if (out.contains(ref.getAttribute("master-reference"))) {
					out.add(psm.getAttribute("master-name"));
					break;
				}
			}
		}
		return out;
	}

	/** Whether this block's space-before is HTML auto spacing (w:beforeAutospacing),
	 *  which the hint records as "b" or "ba". */
	private static boolean isAutoSpaceBefore(Element block) {
		if (!hasSpace(block, "space-before")) return false;
		if (block.getAttribute(HINT_AUTOSPACING).contains("b")) return true;
		// a borders/shading wrapper carries the first paragraph's spacing (syncContainerSpacing)
		Element inner = firstBlock(block);
		return inner != null && inner != block && hasSpace(inner, "space-before")
				&& inner.getAttribute(HINT_AUTOSPACING).contains("b");
	}

	/** The last fo:block in document order under this element, not descending into tables. */
	private static Element lastBlock(Element parent) {
		NodeList children = parent.getChildNodes();
		for (int i = children.getLength() - 1; i >= 0; i--) {
			Node n = children.item(i);
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if (isFo(el, "table")) return null;
			if (isFo(el, "block")) return el;
			Element inner = lastBlock(el);
			if (inner != null) return inner;
		}
		return null;
	}

	/** An FO length in points; 0 if unparseable. */
	/** A picture's width in the line: its content box plus any padding, which is how a
	 *  picture whose crop moves an edge out is drawn inset in its frame (CR-029).
	 *  @since 17.3.0 */
	static double pictureWidthPt(Element g) {
		return lengthPt(g.getAttribute("content-width")) + lengthPt(g.getAttribute("padding-left"))
				+ lengthPt(g.getAttribute("padding-right"));
	}

	/** A picture's height in the line: content box plus padding.  @since 17.3.0 */
	static double pictureHeightPt(Element g) {
		return lengthPt(g.getAttribute("content-height")) + lengthPt(g.getAttribute("padding-top"))
				+ lengthPt(g.getAttribute("padding-bottom"));
	}

	static double lengthPt(String v) {
		if (v == null) return 0;
		v = v.trim();
		try {
			if (v.endsWith("pt")) return Double.parseDouble(v.substring(0, v.length() - 2));
			if (v.endsWith("in")) return Double.parseDouble(v.substring(0, v.length() - 2)) * 72;
			if (v.endsWith("mm")) return Double.parseDouble(v.substring(0, v.length() - 2)) * 72 / 25.4;
			if (v.endsWith("cm")) return Double.parseDouble(v.substring(0, v.length() - 2)) * 72 / 2.54;
			if (v.endsWith("px")) return Double.parseDouble(v.substring(0, v.length() - 2)) * 0.75;
			return Double.parseDouble(v);
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** The first block of a list-block's item body - where the paragraph's spacing is until
	 *  {@link #fixLists} - or null.  @since 17.3.1 */
	private static Element listBodyBlock(Element listBlock) {
		if (listBlock == null) return null;
		for (Element body : descendants(listBlock, "list-item-body")) return firstBlock(body);
		return null;
	}

	/** The list-block that opens parent - directly, or inside the wrapper blocks that open it - or null where
	 *  something else does.  @since 17.3.1 */
	private static Element firstListBlock(Element parent) {
		for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if (isFo(el, "list-block")) return el;
			if (isFo(el, "block") && !hasSpace(el, "space-before")) return firstListBlock(el);
			return null;
		}
		return null;
	}

	/** The first fo:block in document order under this element, not descending into tables. */
	private static Element firstBlock(Element parent) {
		NodeList children = parent.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (!(n instanceof Element)) continue;
			Element el = (Element) n;
			if (isFo(el, "table")) return null;
			if (isFo(el, "block") && "all".equals(el.getAttribute("span"))) {
				/* A part of a merged page-sequence with fewer columns than the sequence is wrapped in
				 * a block spanning them all (ConversionSectionWrapperFactory, the XSLT_Cols control):
				 * the first paragraph is inside it. Measured 2026-10-29 on the Enterprise licence (a
				 * one-column title section before a two-column body): the title's 12pt space-before
				 * was discarded at the flow start, so page 1 sat 12pt above Word's. @since 17.3.5 */
				Element spanned = firstBlock(el);
				if (spanned != null) return spanned;
			}
			if (isFo(el, "block")) return el;
			Element inner = firstBlock(el); // block-container (bidi), list-block, list-item, list-item-body
			if (inner != null) return inner;
		}
		return null;
	}

	// ------------------------------------------------------------ 3. table cells

	/**
	 * OOXML requires a {@code w:p} after a {@code w:tbl} inside a {@code w:tc}, and Word
	 * gives that paragraph no line at all - the cell ends on the nested table.  docx4j
	 * writes it like any other empty paragraph (&#xa7;2.5), which is a whole line too
	 * many at the bottom of every cell holding a nested table.
	 *
	 * <p>Measured on a mode-14 first-page header whose outer row 1 holds three nested
	 * rows (baselines 23.5 / 33.8 / 43.9, pitch 10.2): Word's next outer row starts at
	 * 54.7, 10.8pt later, where docx4j went 43.7 -> 64.8.  The header table then ended
	 * 28.9pt low and the body started 35.7 to 37.0pt low, which turned Word's two pages
	 * into four.  Only the <em>cell-final</em> paragraph that follows the table: an
	 * empty paragraph anywhere else in a cell keeps its line, as Word gives it one.</p>
	 *
	 * @since 17.1.0
	 */
	static void dropParagraphAfterNestedTable(Document doc) {
		for (Element cell : elements(doc, "table-cell")) {
			Element last = null, previous = null;
			NodeList children = cell.getChildNodes();
			for (int i = 0; i < children.getLength(); i++) {
				Node n = children.item(i);
				if (!(n instanceof Element)) continue;
				previous = last;
				last = (Element) n;
			}
			if (last == null || previous == null) continue;
			if (!isFo(last, "block") || !last.hasAttribute(HINT_PSTYLE)) continue;
			if (!isFo(previous, "table")) continue;
			if (!isBlank(last)) continue;
			cell.removeChild(last);
		}
	}

	/**
	 * Whether this block would put nothing but whitespace on its line.
	 *
	 * <p>Empty inline wrappers do not count, and neither does whitespace-only text: the
	 * paragraph a nested table forces arrives here as an {@code fo:block} holding an
	 * empty {@code fo:inline} (the run whose only content was the paragraph mark) plus
	 * the preserved space {@link #emptyLineForBlockWithNoContent} appends to it, so a
	 * test that stopped at the first element child never fired on the shape it was
	 * written for.  Measured on the table-grid-edge-compat12 probe: Word's paragraph
	 * after a cell's nested table is at 283.3, 27.4pt below the nested row's baseline,
	 * where docx4j went to 294.8 - one 11.5pt line too many, twice over.</p>
	 *
	 * <p>Anything else - a graphic, a leader, a nested block or a positioned container -
	 * is content, and the block keeps its line.</p>
	 */
	private static boolean isBlank(Element el) {
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				if (n.getNodeValue() != null && n.getNodeValue().trim().length() > 0) return false;
				continue;
			}
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			if (child.hasAttribute("id")) return false; // a bookmark's anchor: keep it
			if (isFo(child, "inline") || isFo(child, "basic-link") || isFo(child, "wrapper")
					|| isFo(child, "bidi-override")) {
				if (!isBlank(child)) return false;
				continue;
			}
			return false;
		}
		return true;
	}

	/**
	 * A header's or footer's height, as Word measures it, includes the space-after of
	 * its last paragraph.  XSL-FO drops space at the end of a reference area, so the
	 * area-tree pre-pass which measures the two regions ({@link FOPAreaTreeHelper})
	 * measured one space-after short, and &#xa7;7's
	 * {@code max(top margin, header distance + header height)} then started the body
	 * that much too high (and ended it that much too low).
	 *
	 * <p>Measured on a document with {@code w:pgMar w:top="1440" w:header="709"} whose
	 * header and footer each hold two paragraphs with 10pt between them: our
	 * {@code region-before} extent was 58.867pt and {@code region-after} 32.362pt, each
	 * exactly the blocks' line boxes plus the <em>middle</em> 10pt.  Word's first body
	 * line is at y=113.6 where ours was 102.3, and Word's footer line at 722.6 where
	 * ours was 731.9 - 20.6pt more body on every one of 311 pages.</p>
	 *
	 * <p>Pinning the space rather than adding it in the helper keeps the two exporter
	 * pathways in step and needs no second source of truth for the value; the space is
	 * invisible either way, since a static-content is laid out from the region's top
	 * edge and nothing follows the last block.</p>
	 *
	 * @since 17.1.0
	 */
	/**
	 * A hard page break inside a numbered paragraph belongs to the paragraph, not to the
	 * block inside its {@code fo:list-item-body}: FOP lays the list block's space-before
	 * down on the page the break leaves, so Word's space above the heading is lost.
	 *
	 * <p>Measured on a mode-15 document whose {@code Heading1} carries
	 * {@code <w:spacing w:before="360" w:after="240"/>} and whose first run is
	 * {@code <w:br w:type="page"/>}: Word's heading is at y=85.0 = the top margin (56.7)
	 * plus 18pt of space-before plus its ascent, where docx4j's block top was 56.75 - the
	 * top margin exactly - and every line of the page carried the -18.2.  The break moves
	 * to the {@code fo:list-block}, which then needs
	 * {@code space-before.conditionality="retain"}, since XSL-FO discards space at the
	 * start of a reference area.</p>
	 *
	 * <p>Only after a <em>hard</em> break, though.  A numbered heading whose page break is
	 * its style's {@code w:pageBreakBefore} gets no space at the top of its page, in every
	 * mode: measured on a mode-12 document whose {@code Titre1} carries
	 * {@code w:before="160"}, Word's chapter headings sit at y=94.8 and ours sat at 102.8 -
	 * the 8pt retained here, on every chapter page, cascading to +40.8 and +71.5 where it
	 * pushed a line over; a mode-14 document +6.0 on six chapter pages and a mode-15 one
	 * +12.1.  That is the class's rule 2 ({@code w:pageBreakBefore} keeps the FO default,
	 * discard), which 17.1.0 contradicted for list items alone.  The two breaks arrive
	 * here as the same {@code break-before}; {@link #HINT_BREAK_DIRECT} tells them apart.
	 * (The mode-15 measurement above shows the hard break inside a paragraph keeping its
	 * space where {@code w:suppressSpBfAfterPgBrk} drops it after a break-only paragraph,
	 * &#xa7;3.3, so the compatibility flag is not consulted here.)  A column break is
	 * always a hard one - there is no paragraph property for it - and keeps its space:
	 * measured, taking it away cost a five-page document 0.02 of line parity.</p>
	 *
	 * @since 17.1.0
	 */
	static void listItemPageBreaks(Document doc) {
		for (Element block : elements(doc, "block")) {
			String br = block.getAttribute("break-before");
			if (!"page".equals(br) && !"even-page".equals(br) && !"odd-page".equals(br)
					&& !"column".equals(br)) continue;
			Element listBlock = null;
			for (Node n = block.getParentNode(); n instanceof Element; n = n.getParentNode()) {
				Element e = (Element) n;
				if (isFo(e, "list-block")) { listBlock = e; break; }
				if (isFo(e, "flow") || isFo(e, "static-content") || isFo(e, "table-cell")
						|| isFo(e, "block-container")) break;
			}
			if (listBlock == null) continue;
			block.removeAttribute("break-before");
			listBlock.setAttribute("break-before", br);
			boolean hardBreak = block.hasAttribute(HINT_BREAK_DIRECT) || "column".equals(br);
			if (hardBreak && hasSpace(listBlock, "space-before")) {
				listBlock.setAttribute("space-before.conditionality", "retain");
			}
		}
	}

	/**
	 * A page break on the first block inside a {@code span="all"} wrapper is lost: FOP
	 * changes span at the wrapper and never takes the {@code break-before} on the block
	 * which opens it.  The wrapper is what ConversionSectionWrapperFactory puts round a
	 * part of a merged continuous run which has fewer columns than the page-sequence
	 * (&#xa7;7), so the paragraph which opens such a part - a chapter heading whose style
	 * breaks before, typically - started mid-page.
	 *
	 * <p>Measured on a 179-page mode-12 document whose sections 3-6 share a two-column
	 * page-sequence (the index is two-column): its "1. Scope" heading, a
	 * {@code w:pageBreakBefore} list item and the first child of the second wrapper, sat
	 * at y=380 where Word starts the page with it, and every page after it was one off
	 * until the count recovered.  The same FO fragment with the break on the wrapper,
	 * through docx4j's own FOP set-up, gives the heading its page; so the break is moved
	 * there.  (A break on the first block of a <em>flow</em> is ignored by FO either way,
	 * and moving it onto a wrapper which opens the flow changes nothing.)</p>
	 *
	 * @since 17.2.0
	 */
	static void spanWrapperBreaks(Document doc) {
		for (Element wrapper : spanAllBlocks(doc)) {
			Element first = null;
			for (Node n = wrapper.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (n instanceof Element) { first = (Element) n; break; }
			}
			if (first == null) continue;
			if (!isFo(first, "block") && !isFo(first, "list-block") && !isFo(first, "table")) continue;
			String br = first.getAttribute("break-before");
			if (!"page".equals(br) && !"even-page".equals(br) && !"odd-page".equals(br)) continue;
			first.removeAttribute("break-before");
			wrapper.setAttribute("break-before", br);
		}
	}

	/**
	 * A space immediately in front of a page number survives.
	 *
	 * <p>FOP treats the end of an {@code fo:inline} as a place where a trailing space
	 * can be collapsed away, so {@code <w:t xml:space="preserve">Seite </w:t>} followed
	 * by a {@code PAGE} field lost its space.  Measured against Word 365 in a corpus
	 * footer: Word's "Seite ii" runs 526.1..547.6 = 21.5pt and ours read "Seiteii" at
	 * 527.6..547.4 = 19.8 - exactly the 1.81pt an 8pt Carlito space is.</p>
	 *
	 * <p>A zero-width space after it, so that the space is no longer the last character,
	 * is what keeps it - the same workaround FldSimpleWriter already uses at the other
	 * end of a {@code fo:page-number-citation-last}, and it leaves the text a reader (or
	 * a text extractor) sees unchanged.  A no-break space would keep the space too, and
	 * measured the same geometry, but it <em>is</em> the text: a footer that already had
	 * its space came out as "Page\u00a01 / 3", which is not what Word wrote.</p>
	 *
	 * @since 17.1.0
	 */
	static void spaceBeforePageNumber(Document doc) {
		// and before a STYLEREF's fo:retrieve-marker (StyleRefMarkers), for the same
		// reason: measured, "Extarct Tool - HLD 1.1" came out "HLD1.1".  @since 17.2.0
		for (String name : new String[] { "page-number", "page-number-citation",
				"page-number-citation-last", "retrieve-marker" }) {
			for (Element pn : elements(doc, name)) {
				Node text = previousTextNodeInBlock(pn);
				if (text == null) continue;
				String v = text.getNodeValue();
				if (v == null || v.length() == 0 || v.charAt(v.length() - 1) != ' ') continue;
				text.setNodeValue(v + '\u200b'); // zero-width space: the space is no longer last
			}
		}
	}

	/** The text node just before this element in document order, without leaving the
	 *  block it is in (so a page number at the start of a block picks nothing up). */
	private static Node previousTextNodeInBlock(Element el) {
		Node n = el;
		while (n != null) {
			Node prev = n.getPreviousSibling();
			if (prev == null) {
				Node parent = n.getParentNode();
				if (!(parent instanceof Element) || isFo((Element) parent, "block")
						|| isFo((Element) parent, "block-container")) return null;
				n = parent;
				continue;
			}
			Node deepest = prev;
			while (deepest.getLastChild() != null) deepest = deepest.getLastChild();
			if (deepest.getNodeType() == Node.TEXT_NODE) return deepest;
			n = prev;
		}
		return null;
	}

	/**
	 * A running header and footer whose page master was built on another part of a merged
	 * run of continuous sections takes the first part's margins, which
	 * {@link org.docx4j.convert.out.fo.LayoutMasterSetBuilder} wrote as
	 * {@code start-indent} / {@code end-indent} on the {@code fo:region-before} and
	 * {@code fo:region-after}.
	 *
	 * <p>Those properties do not apply to a region-before or region-after (XSL 1.1
	 * §6.4.15), so FOP is right to ignore them (measured: a region carrying
	 * {@code start-indent="10pt" end-indent="10pt"} has the same ipd as one carrying none),
	 * and no FOP release will make this pass redundant.  The indent is moved here onto the
	 * static content's own top-level blocks, where it does apply, and taken off the
	 * regions (CR-001 §6.6 item 25, corrected 2026-10-03) - the same shift
	 * {@code XsltFOFunctions.shiftIndents} applies to the body parts, which is why the
	 * body needs nothing here and why both export pathways are served by one pass.
	 *
	 * <p>Word draws each page's header and footer at the margins of the section which
	 * owns that page; a page-sequence has one set of static content, so this is the first
	 * part's - the section Word starts the page with, and the one that owns most of its
	 * pages.  Measured on a corpus document of five continuous sections (CR-001 batch 44):
	 * its page number's right edge is at x=571.93 on the five pages the first section
	 * owns, and the masters - built on the two-column part, whose right margin is 4.5pt
	 * narrower - put it at 576.00 on every page.
	 *
	 * @since 17.2.0
	 */
	static void headerFooterPartIndent(Document doc) {
		Map<String, double[]> byRegion = new HashMap<String, double[]>();
		for (Element region : elements(doc, "region-before")) collectRegionIndent(region, byRegion);
		for (Element region : elements(doc, "region-after")) collectRegionIndent(region, byRegion);
		if (byRegion.isEmpty()) return;
		for (Element sc : elements(doc, "static-content")) {
			double[] indent = byRegion.get(sc.getAttribute("flow-name"));
			if (indent == null) continue;
			for (Node n = sc.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (!(n instanceof Element)) continue;
				shiftIndent((Element) n, "start-indent", indent[0]);
				shiftIndent((Element) n, "end-indent", indent[1]);
			}
		}
	}

	/** @see #headerFooterPartIndent(Document) */
	private static void collectRegionIndent(Element region, Map<String, double[]> byRegion) {
		String start = region.getAttribute("start-indent");
		String end = region.getAttribute("end-indent");
		if (start.isEmpty() && end.isEmpty()) return;
		String name = region.getAttribute("region-name");
		if (!name.isEmpty()) byRegion.put(name, new double[] { lengthPt(start), lengthPt(end) });
		region.removeAttribute("start-indent");
		region.removeAttribute("end-indent");
	}

	/** @see #headerFooterPartIndent(Document) */
	private static void shiftIndent(Element block, String name, double deltaPt) {
		if (deltaPt == 0) return;
		block.setAttribute(name, org.docx4j.fonts.WordLineMetrics.format(
				lengthPt(block.getAttribute(name)) + deltaPt));
	}

	static void retainSpacingAtStaticContentEnd(Document doc) {
		for (Element sc : elements(doc, "static-content")) {
			String flow = sc.getAttribute("flow-name");
			if (!flow.startsWith("xsl-region-before") && !flow.startsWith("xsl-region-after")) {
				continue; // the footnote separator is not a header
			}
			/* An empty header or footer PART reserves its paragraphs' spacing: Word puts
			 * 4117's body top at 112.4pt under a first-page header of two empty
			 * paragraphs, the first w:before="709", and its body bottom at 750.3 over a
			 * footer of one empty paragraph w:after="709" - so the space is retained
			 * whether or not the region draws anything (17.1.0 kept it only where it
			 * did: 85.8 and 785.2 there, 83 pages to Word's 88).  A section with NO
			 * part still reserves nothing at all (§7): HeaderFooterPolicy's invented
			 * part has a 0/0 paragraph, where its docDefaults space-after once made
			 * the region 10pt tall and spilled each of 44 sections' last line onto a
			 * page of its own (24 Word pages coming out as 89).  And a paragraph
			 * emptied only because the measurement pass took out its floating
			 * drawing has its edge spacing dropped there (FOPAreaTreeHelper).
			 * @since 17.1.0, 17.3.1 for empty parts */
			/* The same at the other end: space-before.conditionality also defaults to
			 * discard at the start of a reference area, so FOP drops the first
			 * paragraph's space-before where Word applies it.  Measured against Word
			 * 365: a header whose first block has w:before="66" (3.3pt) and a 8.004pt
			 * baseline, with w:header=426 (21.3pt), puts Word's first header baseline at
			 * 21.3 + 3.3 + 8.004 = 32.6 exactly, where ours was 28.3 - -4.3pt on all 16
			 * pages; a second document, whose header style carries w:before="153"
			 * (7.65pt), has Word at 59.5 and ours at 50.9.  @since 17.1.0 */
			Element first = firstBlock(sc);
			if (first != null && flow.startsWith("xsl-region-before") && isAutoSpaceBefore(first)) {
				/* .. but not HTML auto spacing (w:beforeAutospacing): at a header's top it goes, as at the
				 * document's first paragraph (retainSpaceBeforeAtFlowStart); a stated space before stays.
				 * Measured (round header-spacing, Word for Windows and for Mac, 2026-12-13): a header whose
				 * first paragraph is Normal (Web) has its first baseline at 46.58, where the Normal control's
				 * is (whs02, whs04, whs06 against whs01), and the body under a two-paragraph header stands 14pt
				 * higher than docx4j had it (whs04: 28.34 below the margin; whs06: 31.94); the auto spacing
				 * between the header's paragraphs counts (whs04's second baseline at 75.38).  Until 17.3.9 the
				 * 14pt was kept: 60.67, and the body at 42.28 and 45.96.  A footer's first paragraph is left as
				 * it was: its baseline is right either way (whs09: Word 789.36, docx4j 789.12), the footer being
				 * set up from the page's foot.  @since 17.3.9 */
				first.setAttribute("space-before", "0pt");
			} else if (first != null && hasSpace(first, "space-before")) {
				first.setAttribute("space-before.conditionality", "retain");
			}
			Element last = lastBlock(sc);
			if (last != null && hasSpace(last, "space-after")) {
				last.setAttribute("space-after.conditionality", "retain");
			}
		}
	}

	/**
	 * Below compatibility mode 15 Word divides a table row inside a paragraph of its
	 * cells at any line: neither widow control (on by default) nor {@code w:keepLines}
	 * holds a cell paragraph's lines together, and only {@code w:cantSplit} keeps the
	 * row whole.  Measured on the table-rowsplit-3 probe (CR-001 batch 50): rows of a
	 * two-line and a three-line cell paragraph with the page bottom one or two lines in
	 * are divided 1+1, 1+2 and 2+1 at modes 11, 12 and 14 - with w:widowControl absent,
	 * stated on, and with w:keepLines - and moved whole at mode 15, as FOP's default
	 * widows and orphans of 2 move them; body paragraphs keep widow control at every
	 * mode, and a corpus document's Word 2003 compatibility flags change nothing.  So
	 * below 15 a cell's paragraphs get widows and orphans of 1 and lose the keep-together
	 * that w:keepLines (or the break-only paragraph rule, which stands for widow control)
	 * put on them.  Corpus document 11657 (mode 11) splits 37 of its 200 page boundaries
	 * this way.
	 *
	 * <p>On the paragraphs, not on the cell for them to inherit, and not inside an
	 * fo:block-container: a cell clipped to an exact row height, or turned by
	 * w:textDirection, is laid out in one, which cannot be divided across pages anyway,
	 * and FOP lets a paragraph of widows 1 re-break inside such a container - measured on
	 * corpus documents 7924 (an exact row whose overflowing line moved) and 4255 (a turned
	 * cell's text moved 70pt), where giving the cell the value lost 0.043 and 0.012.
	 * Property {@code docx4j.convert.out.fo.wordLayout.splitCellParagraphsBelowMode15}.</p>
	 *
	 * @since 17.3.1
	 */
	static void splitCellParagraphsBelowMode15(Document doc, int compatibilityMode) {
		if (compatibilityMode >= 15) return;
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.splitCellParagraphsBelowMode15", true)) return;
		for (Element cell : elements(doc, "table-cell")) {
			splitCellParagraphs(cell);
		}
	}

	/** Widows and orphans of 1, and no keep-together, on every paragraph below el (its
	 *  fo:block, or the fo:list-block a numbered one is), but not inside a container
	 *  or a nested table, whose own cells are reached on their own.
	 *  @see #splitCellParagraphsBelowMode15 */
	private static void splitCellParagraphs(Element el) {
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element child = (Element) n;
			if (isFo(child, "block-container") || isFo(child, "table")
					|| isFo(child, "table-and-caption")) {
				continue;
			}
			if ((isFo(child, "block") && child.hasAttribute(HINT_PSTYLE)) || isFo(child, "list-block")) {
				child.setAttribute("widows", "1");
				child.setAttribute("orphans", "1");
				if ("always".equals(child.getAttribute("keep-together.within-page"))) {
					child.removeAttribute("keep-together.within-page");
				}
			}
			splitCellParagraphs(child);
		}
	}

	/**
	 * Word lays out the later part of a table cell broken across pages from the top,
	 * whatever its w:vAlign; only the cell's first part keeps its alignment.  Measured on
	 * the table-rowsplit-3 probe (variant F, every cell w:vAlign bottom): on the page a row
	 * continues onto, Word sets each cell's remaining lines on one baseline (y=86.53), where
	 * FOP, keeping display-align="after" for every area the cell generates, put a one-line
	 * continuation on the longest cell's last line, 14pt lower.  XSL cannot say this, so the
	 * cell carries the docx4j FO renderer's fox:continuation-display-align="before" (fork
	 * CR-013), where that renderer has it.  Corpus document 11657 (about 2,900 bottom-aligned
	 * cells, rows split since 939025a59) has 37 such boundaries.  Gated on the renderer's
	 * CR-013 snapshot (b88, the Windows faces supplied): with the attribute off nothing moved
	 * against the renderer before it; with it on, ten documents and probes moved, none down -
	 * 13102 +12 lines, 11741 +4, 11657 +3, and the four table-rowsplit-3 modes to Word's
	 * every line.  Property {@code docx4j.convert.out.fo.wordLayout.continuationFromTop}.
	 *
	 * @since 17.3.1
	 */
	static void continuationFromTop(Document doc) {
		continuationFromTop(doc, FopCapabilities.has(FopCapabilities.Capability.CONTINUATION_DISPLAY_ALIGN));
	}

	/** @param hook whether the renderer has fox:continuation-display-align */
	static void continuationFromTop(Document doc, boolean hook) {
		if (!hook) return;
		if (!org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.continuationFromTop", true)) return;
		boolean any = false;
		for (Element cell : elements(doc, "table-cell")) {
			String align = cell.getAttribute("display-align");
			if ("center".equals(align) || "after".equals(align)) {
				cell.setAttributeNS(org.docx4j.fonts.RunFontSelector.FOX_NS,
						"fox:continuation-display-align", "before");
				any = true;
			}
		}
		if (any) {
			doc.getDocumentElement().setAttributeNS(XMLNS, "xmlns:fox", org.docx4j.fonts.RunFontSelector.FOX_NS);
		}
	}

	static void retainSpacingAtCellEdges(Document doc, int compatibilityMode) {
		for (Element cell : elements(doc, "table-cell")) {
			// A list item closing the cell is an fo:list-block, not a child block: its
			// paragraph's auto space-after is kept at the cell's foot (the
			// spacing-autospacing-cell-list probe: the next row begins 14.6-14.8pt below
			// the item's last line), and fixLists carries the conditionality up to the
			// list-block with the value.  @since 17.2.0
			Element lastChild = null;
			for (Node n = cell.getLastChild(); n != null; n = n.getPreviousSibling()) {
				if (n instanceof Element) { lastChild = (Element) n; break; }
			}
			if (lastChild != null && isFo(lastChild, "list-block")) {
				for (Element b : descendants(lastChild, "block")) {
					if ("1".equals(b.getAttribute(HINT_LIST)) && hasSpace(b, "space-after")) {
						b.setAttribute("space-after.conditionality", "retain");
						break;
					}
				}
			}
			List<Element> blocks = childBlocks(cell);
			if (blocks.isEmpty()) continue;
			/* The edges are the cell's first and last children: a paragraph after a list or a
			 * table that opens the cell isn't at its top, nor one before a list that closes it
			 * at its foot.  Taking the first child *block* for the first paragraph took the
			 * paragraph after a cell's list: measured on corpus document 1654, whose cells open
			 * with a numbered list and go on with a paragraph of auto spacing, Word keeps that
			 * paragraph's 14pt and docx4j dropped it (its 40 lines 9.7 to 14pt high), hidden
			 * until 17.3.7 behind a container its no-op borders made.  @since 17.3.7 */
			Element first = blocks.get(0) == firstElementChild(cell) ? blocks.get(0) : null;
			if (first == null) {
				// the cell opens with a list or a table: its first paragraph isn't a child block
			} else if (first.getAttribute(HINT_AUTOSPACING).indexOf('b') >= 0) {
				/* ... except at the start of a *cell*, where Word's automatic spacing is
				 * zero for the first paragraph but the cell's reference area then eats
				 * the space Word does apply, so the retained conditionality below is what
				 * carries a stated w:before through. */
				first.setAttribute("space-before", "0pt"); // auto spacing is dropped at cell edges (measured)
			} else if (hasSpace(first, "space-before")) {
				first.setAttribute("space-before.conditionality", "retain");
			}
			Element last = blocks.get(blocks.size() - 1) == lastChild ? blocks.get(blocks.size() - 1) : null;
			if (last == null) {
				// the cell closes with a list (kept above) or a table: not a child block's foot
			} else if (last.getAttribute(HINT_AUTOSPACING).indexOf('a') >= 0
					&& !"1".equals(last.getAttribute(HINT_LIST))) {
				last.setAttribute("space-after", "0pt");
			} else if (hasSpace(last, "space-after")) {
				// ...and a list item's auto spacing after it is kept at the cell's foot:
				// measured on the spacing-autospacing-cell-list probe, where the row
				// after a cell ending in an auto-spaced list item begins 14.6-14.8pt
				// below its last line (a plain auto-spaced paragraph's: 1.2pt).  The
				// value is the 14pt PropertyFactory wrote; only the conditionality is
				// needed, so that FOP keeps it at the end of the cell.  @since 17.2.0
				// Word keeps a cell's last paragraph's space-after below mode 15 too:
				// measured on a mode-14 document whose cell paragraphs carry
				// w:spacing w:before="60" w:after="60" (3pt each), Word's row pitch is
				// 119.6 -> 137.6 -> 155.6 = 18.0pt = 3 + 11.5 + 3, where ours was
				// 110.7 -> 125.7 -> 139.2 (the space-before only) and the deficit grew
				// to -25.4pt by y=360 on page 1.  @since 17.1.0
				last.setAttribute("space-after.conditionality", "retain");
			}
		}
	}

	/**
	 * Where a table row splits at a page's foot, Word counts the space after of the last paragraph it keeps on the page,
	 * as it does at the cell's own foot ({@link #retainSpacingAtCellEdges}): a line whose box fits above the foot but
	 * whose space after does not goes on with the row on the next page.  In the body it does not count (the line
	 * stays).  Measured on bridge round gold-w25 (2026-12-11): 30 paragraphs of exact 15pt lines with 10pt after, in a
	 * cell or in the body, line 25's box 1, 4, 7, 9.5, 10.5 and 13pt above the foot: in the cell, modes 15 and 14 alike,
	 * Word moves line 25 to the next page at 1 to 9.5 and keeps it at 10.5 and 13; in the body it keeps it at 4, 9.5 and
	 * 13.  FOP discards a space after at a break ({@code space-after.conditionality} discard), so it fitted the line
	 * (gold-w24's tall parts: one 25pt line more on the page than Word).  So every paragraph in a cell keeps its space
	 * after at a break; between two paragraphs, where nothing breaks, the conditionality changes nothing.
	 * @since 17.3.9 (CR-032 phase 6)
	 */
	static void retainSpaceAfterAtRowSplits(Document doc) {
		for (Element b : elements(doc, "block")) {
			if (!b.hasAttribute(HINT_PSTYLE) || !hasSpace(b, "space-after")) continue;
			if (!inCellFlow(b)) continue;
			b.setAttribute("space-after.conditionality", "retain");
		}
	}

	/** Whether a block is in a table cell's own flow: a cell its nearest, with no block-container between (a rotated
	 *  cell's text or a text box set in the cell does not split with the row, and a space after kept at its end only
	 *  overflows a container of fixed height: gate x672, block-container overflow events up 2 to 15 a corpus). */
	private static boolean inCellFlow(Element b) {
		for (Node n = b.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			Element e = (Element) n;
			if (isFo(e, "table-cell")) return true;
			if (isFo(e, "block-container") || isFo(e, "flow") || isFo(e, "static-content") || isFo(e, "float")
					|| isFo(e, "footnote-body")) {
				return false;
			}
		}
		return false;
	}

	// ------------------------------------------------------------ helpers

	private static List<Element> elements(Document doc, String localName) {
		NodeList nl = doc.getElementsByTagNameNS(FO_NS, localName);
		List<Element> out = new ArrayList<>(nl.getLength());
		for (int i = 0; i < nl.getLength(); i++) out.add((Element) nl.item(i));
		return out;
	}

	private static boolean isFo(Element el, String localName) {
		return FO_NS.equals(el.getNamespaceURI()) && localName.equals(el.getLocalName());
	}

	/** Every element child, in order.  @since 17.3.1 */
	private static List<Element> childElements(Element parent) {
		List<Element> out = new ArrayList<>();
		for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) out.add((Element) n);
		}
		return out;
	}

	private static List<Element> childBlocks(Element parent) {
		List<Element> out = new ArrayList<>();
		NodeList children = parent.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (n instanceof Element && isFo((Element) n, "block")) out.add((Element) n);
		}
		return out;
	}

	private static Element firstElementChild(Element el) {
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) return (Element) n;
		}
		return null;
	}

	private static Element lastElementChild(Element el) {
		for (Node n = el.getLastChild(); n != null; n = n.getPreviousSibling()) {
			if (n instanceof Element) return (Element) n;
		}
		return null;
	}

	private static Element nextElementSibling(Element el) {
		Node n = el.getNextSibling();
		while (n != null && !(n instanceof Element)) n = n.getNextSibling();
		return (Element) n;
	}

	private static Element previousElementSibling(Element el) {
		Node n = el.getPreviousSibling();
		while (n != null && !(n instanceof Element)) n = n.getPreviousSibling();
		return (Element) n;
	}

	/** No element children and no non-whitespace text. */
	private static boolean isEmpty(Element el) {
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (n instanceof Element) return false;
			if (n.getNodeType() == Node.TEXT_NODE && n.getNodeValue().trim().length() > 0) return false;
		}
		return true;
	}

	/** Has the attribute with a value that is not zero. */
	private static boolean hasSpace(Element el, String name) {
		String v = el.getAttribute(name);
		if (v == null || v.length() == 0) return false;
		String num = v.replaceAll("[a-zA-Z%]+$", "");
		try {
			return Double.parseDouble(num) != 0;
		} catch (NumberFormatException e) {
			return true;
		}
	}
}
