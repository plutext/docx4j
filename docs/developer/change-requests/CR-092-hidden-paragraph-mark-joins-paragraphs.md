# CR-092: a hidden paragraph mark joins its paragraph to the next, in PDF and HTML output

Status: PROPOSED 2026-11-28. Nothing built. Phase 0 (a Word round) comes first: of the join, Word has been measured
on one case only (§2, L4).

Owner: Jason Harrop. Drafted with Claude Fable 5.2.

## 0. Summary

A paragraph mark carrying `w:vanish` isn't drawn, and a paragraph break that isn't drawn isn't a break: Word sets
the paragraph's text and the next paragraph's on one line. docx4j's PDF and HTML output draw two paragraphs. The
Word round hidepara1 (28 November 2026) shows the join on a numbered list: items "L4 b" (its mark hidden, its run
not) and "L4 c" are printed as "2. L4 bL4 c", with no "3.".

This is how Word makes a run-in heading: its *style separator* (Ctrl+Alt+Enter) is a paragraph mark with
`w:vanish` and `w:specVanish`. So every document with a style separator is drawn by docx4j with the heading and
its text on separate lines.

The two simpler cases of a hidden mark are already built (17.3.7, §1): a paragraph whose runs and mark are all
hidden leaves no line, except the last paragraph of a table cell, and a numbered one uses up its number. This CR is
the case left: a hidden mark on a paragraph with something to show.

Proposed: join such a paragraph to the next in the export's working copy of the document, before either route
converts it (§3), once a Word round has settled which paragraph's properties the joined paragraph takes, how it is
numbered, and where a join can't happen (§5, phase 0).

## 1. What happens today (17.3.7 working tree)

- **Hidden runs.** `HiddenText.isHiddenRun` tests a run's effective run properties, so by its own `w:rPr`, its
  character style, its paragraph style and the document defaults. Both routes of both outputs
  (`AbstractVisitorExporterGenerator.isHiddenRun`; `createBlockForRPr` and
  `XsltCommonFunctions.isHiddenRunWithoutRPr` from the stylesheets' `w:r` templates).
- **A wholly hidden paragraph** (its content converted to nothing, its mark's effective properties hidden) is not
  written: `XsltFOFunctions.createBlock` and `XsltHTMLFunctions.createBlock`, which both routes share. Two
  exceptions, measured in hidepara1 and built with it:
  - the last paragraph of a table cell keeps its line (`HiddenText.endsCell`, and the same test in XPath in
    `docx2fo.xslt` and `docx2xhtml-core.xslt`);
  - a numbered one is counted, so the item after it takes the next number.
- **A hidden mark on a paragraph with visible content** is ignored: the paragraph is written as its own block.
  h02-numbered's L4 comes out as "2. L4 b" and "3. L4 c" on two lines, in PDF and HTML, on both routes.
- **`w:specVanish`** is copied by the resolver and read by nothing in `org.docx4j.convert`. By the code, a style
  separator is drawn as an ordinary paragraph break; no test or fixture has one.
- **`docx4j.convert.out.printHiddenText=true`** draws hidden text and keeps every paragraph.

## 2. What Word does

Word 16.0.20326.20318 on the bridge, 28 November 2026, set hidepara1 (`h01-cells.docx`, `h02-numbered.docx`, built
with `createPackage`). Results in `bridge/portfolio/h01-cells/` and `h02-numbered/`. Positions from the PDFs' text
(mutool stext); the line pitch is 25.4 pt. "Wholly hidden": runs and mark both carry `w:vanish`.

| Case | Input | Word's PDF |
|---|---|---|
| h01 T2 | a cell: a visible paragraph, then a wholly hidden last one | two lines (77.5 pt against one visible paragraph's 51.9) |
| h01 T3 | a cell: a wholly hidden only paragraph | one line (51.9) |
| h01 T4 | a cell: a visible paragraph, then an empty last one with a hidden mark | two lines (77.3) |
| h01 T5 | a cell: a wholly hidden first paragraph, then a visible one | one line (51.9) |
| h02 L2 | list a, b, c; b wholly hidden | "1. L2 a", "3. L2 c"; no line for b |
| h02 L3 | b's run hidden, its mark not | "1.", "2." alone on its line, "3." |
| h02 L4 | b's mark hidden, its run not | "1. L4 a", then "2." at x 90 and "L4 bL4 c" at x 108 on one line; no "3."; "after L4" one pitch below |
| h02 L5 | c, the last item, wholly hidden | "1.", "2."; no line for c |

Earlier the same day, mcvanish1 (`mv02-marks-styles`): outside a table and a list, a paragraph whose runs and mark
are hidden leaves no line (M0, M1, and S3 by its paragraph style), and one whose mark isn't hidden leaves an empty
line (M2, M3).

**One reading fits every row:** a hidden mark doesn't end its paragraph, which runs on into the next. A wholly
hidden paragraph is then the join with nothing to show (no line, its number used); a cell's last paragraph has no
next paragraph to run into, so it stays (T2, T3, T4); and T5's hidden first paragraph runs into the visible second.

**Not measured, and needed before building:**

1. **The join outside a list.** Expected ("AB" on one line); not seen.
2. **Whose paragraph properties the joined paragraph takes:** its style, indent, alignment, spacing, tabs, borders
   and shading; and the height of its line where the two paragraphs' sizes differ. L4's two items have the same
   properties. (In Word the properties of a paragraph are stored with its mark, which points to the second
   paragraph's; the label in L4 is the first's.)
3. **The numbering.** L4 shows b's "2." and no "3.". Either c is not numbered at all once it is joined (a following
   item d would be "3."), or c is counted and its label not drawn (d would be "4."). L2 shows the other side: where
   b has nothing to show, c's own label "3." is drawn. Also: the two paragraphs in different lists, or at different
   levels; only one of them numbered.
4. **A chain:** A and B with hidden marks, then C.
5. **Where the next block isn't a paragraph, or there is none:** a table next; the story's last paragraph (the
   body's before its `w:sectPr`, a header's, a footnote's, a text box's, a comment's); a mark that carries a
   `w:sectPr`; a paragraph whose next begins with a page break or has `w:pageBreakBefore`; a paragraph inside a
   block-level content control whose next is outside it.
6. **`w:specVanish`**, Word's style separator (mark with `w:vanish` and `w:specVanish`): the same join, or
   differences from a plain hidden mark (which is what the user gets by formatting a mark as hidden). A style
   separator made in Word, saved, is the fixture.
7. **A hidden mark by its style:** the mark hidden through the paragraph style's `w:vanish` or a character style
   on the mark, the runs shown by their own `w:vanish w:val="0"`.
8. **Tracked:** a hidden mark that is also an inserted or deleted mark (`w:ins`, `w:del` in the mark's `w:rPr`).
   A deleted mark joins paragraphs too, when changes are not shown; docx4j's rule for that should be checked
   against whatever is built here.
9. **What a TOC and a PAGEREF see** for a run-in heading: Word's TOC lists the heading's part only. docx4j's TOC
   generation reads paragraphs, so it should be unaffected by an export-side join; to confirm.

## 3. Proposal

### 3.1 Where the join is made

In the export's preprocessing (`org.docx4j.convert.out.common.Preprocess`), on the working copy both routes of both
outputs convert: a new step, after the copy is made, that walks each story and, for a paragraph whose mark is
effectively hidden and that has a next paragraph it may join (§2 items 4, 5), moves the content of one into the
other. The exporters then see one paragraph, and nothing in them changes: line metrics, the layout fix-ups, the
paragraph ids of CR-012, the HTML block and the label all work on a paragraph as they do now.

A run takes formatting from its paragraph's style, so a run moved into a paragraph of another style is given, as
direct formatting, what differs between its effective run properties in the old paragraph and in the new one
(`PropertyResolver.getEffectiveRPr`, in the cell's context where there is one). Runs of paragraphs in the same
style, the usual run-in heading case apart, move unchanged.

Which paragraph survives, which properties it has, and what happens to the other's number follow phase 0's
measurements (§2 items 2 and 3); the step is written to them, not to a guess.

### 3.2 What is not joined

- With `docx4j.convert.out.printHiddenText=true`: the mark is drawn, so the paragraphs stay apart.
- Wherever phase 0 shows Word doesn't join (§2 item 5). The last paragraph of a table cell is already known.
- A wholly hidden paragraph: left to the rule already built (§1), which gives Word's result for it and costs
  nothing. The step may take it over if phase 0 shows the two rules are one (D3).

### 3.3 The model, load and save

Unchanged. The join is made on the export's copy only; the package the caller holds keeps its paragraphs and its
marks, and nothing is written back.

### 3.4 Unchanged

Text extraction (`org.docx4j.model.text`) follows the portfolio's working draft, and reports "2. L2 c" and two
paragraphs for L4 today. What Word's rule means for a text reading (one paragraph or two, the label) is a question
for the WD, sent there as a finding, not decided here (D4).

## 4. Decisions

- **D1. Scope of outputs.**
  - (a) PDF and HTML, every route. *Recommended:* one preprocessing step serves all four, and the routes are kept
    alike by test (`HtmlVisitorParityTest`, `HiddenTextTest`).
  - (b) PDF only, HTML later.
- **D2. Where the join is made.**
  - (a) In preprocessing, on the working copy (§3.1). *Recommended.* Everything downstream sees one paragraph. The
    cost is the formatting carried onto moved runs, and a change to `Preprocess`, which every export runs.
  - (b) At block creation: `createBlock` holds a hidden-mark paragraph's converted content in the conversion
    context and the next paragraph's block takes it in. The runs keep their formatting for nothing, but each of the
    two outputs carries the state, and what assumes a block is a paragraph (CR-012's ids and counts, the layout
    hints, the label, line metrics) has to learn otherwise.
- **D3. The wholly hidden paragraph.**
  - (a) Keep today's rule in `createBlock`, and join only paragraphs with something to show. *Recommended* until
    phase 0 says the properties and numbering come out the same either way.
  - (b) Make it the join's degenerate case and remove the rule and its two exceptions.
- **D4. The text model.**
  - (a) Out of scope: the finding goes to the portfolio's WD, and docx4j's text model follows what it rules.
    *Recommended.*
  - (b) Change `org.docx4j.model.text` here.
- **D5. `w:specVanish`.**
  - (a) In scope, measured in phase 0 with a style separator Word made. *Recommended:* it is the form real
    documents have, and the reason to do this at all.
  - (b) Plain `w:vanish` on the mark only.
- **D6. A switch.**
  - (a) None beyond `printHiddenText`. *Recommended.*
  - (b) A property to turn the join off.

## 5. Phases

- **Phase 0, the Word round.** Purpose-built inputs for §2 items 1 to 9, each case between "before" and "after"
  lines as in hidepara1, with paragraphs that differ in every property item 2 names, a fourth list item after each
  joined pair, and one file a style separator made in Word. Word's PDF and save through the bridge. The rule
  written into §2, and §3.1 completed from it. A count of hidden marks and of `w:specVanish` in the load survey's
  corpus, for the reach.
- **Phase 1, the join.** The preprocessing step, its tests (§6), the CHANGELOG line. Gate on the fidelity corpus
  for the documents the count names.
- **Phase 2, what phase 0 turns up** beyond the plain join (a tracked mark, a mark with a section break), if
  anything; otherwise none.

## 6. Tests

- `HiddenTextTest` (docx4j-export-fo-tests) and `HtmlHiddenTextTest` (docx4j-core-tests), which hold today's rules:
  the join's cases added to each, both routes, from phase 0's inputs: one block and one label where Word has one
  line, the moved runs' formatting kept, `printHiddenText` leaving the paragraphs apart.
- A unit test of the step on a package: the caller's package unchanged after an export.
- The Word-made style separator document as a fixture, its PDF's line count against Word's.
- hidepara1's L4 and phase 0's rows in the Office check that goes with the round.

## 7. Risks

- **`Preprocess` is shared by every export.** The step must do nothing, cheaply, for a document with no hidden
  mark: one resolver lookup per distinct (paragraph style, mark properties), no copy.
- **Formatting on moved runs.** A property the resolver doesn't carry would be lost on a moved run; the test
  compares the run's rendering in place and moved.
- **Numbering.** Joining before conversion removes a numbered paragraph from the count. If Word counts it (§2 item
  3), the step must leave something that counts and isn't drawn; the rule built for the wholly hidden paragraph
  shows one way.
- **Building on one measured row.** L4 is the only join Word has shown. Nothing is built before phase 0.
- **Fidelity corpus.** Documents with style separators will change, towards Word; a gate with its baseline goes in
  the fidelity register, as every gate does.

## 8. Out of scope

- The text model and Markdown output (D4).
- `w:webHidden`, which hides in Web view only.
- Word's "print hidden text" beyond the existing property.
- The ports (docx4j-python, core-ts): they take the rule from the WD once it is there.

## 9. Sources

- hidepara1: `~/vbShares/Office 2016/bridge/portfolio/h01-cells/`, `h02-numbered/` (Word's PDFs and saves); the
  inputs' builder, `BuildHidePara.java`, in the session's scratchpad (to be kept with phase 0's).
- mcvanish1: `bridge/portfolio/mv02-marks-styles/`; the fixture `docx4j-core-tests/src/test/resources/mc-rpr/`.
- 364cc44f2 (hidden by the paragraph style; HTML's wholly hidden paragraph) and the change after it (a cell's last
  paragraph; the hidden item's number), with `HiddenTextTest` and `HtmlHiddenTextTest`.
- `org.docx4j.convert.out.common.HiddenText`.
