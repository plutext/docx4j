# CR-092: a hidden paragraph mark joins its paragraph to the next, in PDF and HTML output

Status: ACCEPTED 2026-11-28 (Jason: "CR-092 decisions as recommended"): D1 (a) PDF and HTML on every route, D2 (a)
the join made in preprocessing on the working copy, D3 (a) the wholly hidden paragraph's rule kept (settled by
measurement, hidepara3), D4 (a) the text model out of scope (with the WD), D5 (a) `w:specVanish` in scope, D6 (a) no
switch beyond `printHiddenText`. Phase 0 done the same day (§2.1, the Word rounds hidepara2 and hidepara3, on Jason's
"commit the cell and numbering fixes and the CR-092 draft, then do the Word round" and "do the two-case Word round"):
the join measured in 29 cases. Phase 1 (the join) built the same day (Jason: "start CR-092 phase 1"; §5.1):
`HiddenMarkJoin`, under `PP_COMMON_JOIN_AT_HIDDEN_MARKS`; the probes render as Word's; gate b562 against b561, one
mover, 3310 +2, to Word's. Then the round hidepara4 (Jason: "Rules that Word hasn't been measured on: please probe
it"; §2.2) settled §10's U1 to U8, and the step follows it (into content controls, frames alike, a hidden mark's
section break dropped, a numbered cell-ender counted, Times New Roman for unnamed fonts; PDF's `no-underline`): gate b563
against b562, no movers. Committed 126c67392. Then (Jason: "start with the space-after fix") a paragraph whose hidden
mark meets a table or a frame has no space after (E1, U3b): gate b564, no movers. Proposed the same day. **29 November**
(CR-089 round 4's Z): a table's context made once per table, not once per cell, which made the step quadratic in a
table's cells (§5.1, the last follow-up).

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

### 2.1 Phase 0: the Word round hidepara2 (28 November 2026)

Word 16.0.20326.20318 on the bridge; six purpose-built files (`BuildJoin.java`, `createPackage`), each case between
"before" and "after" lines; all opened silently. Results in `bridge/portfolio/j01-join-props/` to `j06-specvanish/`,
read from the PDFs (mutool stext; plain line pitch 25.4 pt). A "hidden mark" is `w:vanish` on the mark, the runs shown.
The bridge's PDF is the markup view (j05 R0 prints a deleted run).

| Item | Case | Word's PDF |
|---|---|---|
| 1 | J1: A (hidden mark), B | joined, "J1 AJ1 B" |
| 2 | J2: A centred, 1 in indent, 24 pt before, 10 pt; B right, 36 pt after, 20 pt | joined; the line centred within A's indent (centre 333.9 of 144 to 523.3); each run keeps its size; the gap before fits A's 24 pt, the gap after B's 36 pt (inferred) |
| 4 | J3: A, B (hidden marks), C | one line, "J3 AJ3 BJ3 C" |
| 7 | J4: the mark hidden by its paragraph style, the run shown by `w:vanish w:val="0"`; J5: the mark hidden by a character style on it | both joined |
| 3 | K1: a, b (hidden mark), c, d | "1.", "2. K1 bK1 c", "4. K1 d": the joined line takes b's label, and c still uses up its number |
| 3 | K2: b numbered, c not | "2. K2 bK2 c unnumbered", "3. K2 d" |
| 3 | K3: b not numbered, c numbered | "K3 b unnumberedK3 c" with no label, at the margin; "3. K3 d": c uses up 2 |
| 3 | K4: c at level 1; K5: c in another list | joined under b's label; K4's d "3."; K5's d "2." in list Y (c used up Y's 1) |
| — | C1: a numbered, wholly hidden last paragraph in a cell | the line kept, its label "2." drawn, its text not |
| 5 | E1: A, then a table | no join: A keeps its line (A's space after seemingly not applied: 15.8 pt to the cell's text) |
| 5 | E3: A, then B beginning with a page break | A ends page 1, B tops page 2 |
| 5 | E4: A, then B with `w:pageBreakBefore` | no join: A on its page, B on the next |
| 5 | E5: A's mark carries a section break (A's `w:sectPr` says continuous; the break to B is the next section's, the body's, a next page: see §2.2) | joined, "E5 A section breakE5 B"; no new page |
| 5 | E6: A in a block content control, B outside | joined |
| 5 | j04: a header's A (hidden mark), B | joined, "H aH b" |
| 5 | j04: a footnote's A (hidden mark), B | joined, "1 F1 aF1 b" |
| 5 | j04: a footnote's wholly hidden last paragraph | no line (unlike a cell's last) |
| 5 | j04: the body's last paragraph, a hidden mark, before the `w:sectPr` | drawn on its own line: nothing to join |
| 8 | R1: an inserted, hidden mark; R3: a deleted, hidden mark | joined |
| 8 | R2: a deleted mark, not hidden | two lines (in the markup view) |
| 6 | S1: a Heading 1 whose mark has `w:vanish` and `w:specVanish`; S2: `w:vanish` only | both joined, heading 13.92 pt and body 11.04 pt on one line |
| 6 | S3: `w:specVanish` alone | no join |

**The rule, from every row:** a paragraph whose mark is hidden (by any route: its own `w:rPr`, its paragraph style,
a character style on the mark) doesn't end there: its runs and the next paragraph's are set as one paragraph, which
takes the first paragraph's properties for its line (alignment, indent, the space before; the second's space after)
and the first's label; the second paragraph still uses up its number in its own list. It does so across a continuous
section break, out of a content control, in a header and a footnote, and in a chain. It doesn't when the next block
is a table or begins a new page by `w:pageBreakBefore`, nor at a story's end. `w:specVanish` adds nothing visible:
`w:vanish` makes the join.

**The wholly hidden paragraph is not simply the join with nothing to show (D3).** The label differs: where the first
paragraph has text, the joined line takes the first's label (K1, "2. K1 bK1 c"); where it is wholly hidden, the next
paragraph's own label is drawn (hidepara1 L2, "3. L2 c", not "2."). One reading covers both, the label of the first
joined paragraph with something to show (K1's b; K3's b, unnumbered, so none; L2's c), but the properties a wholly
hidden first paragraph would carry (its spacing, indent, alignment, where they differ from the next's) are not
measured in hidepara2: J2's first paragraph had text. The story ends differ too: a cell's wholly hidden last paragraph
keeps its line, a footnote's leaves none.

**hidepara3 measured it (Jason: "do the two-case Word round"; `h03-hidden-props.docx`, `BuildHiddenProps.java`):** a
wholly hidden paragraph passes nothing to the next. W1: A wholly hidden (24 pt before, 1 in indent, centred), then B
(36 pt after, right-aligned, 20 pt): B is right-aligned at the margin, its own, with none of A's indent or centring;
the gap before fits B's taller line and no 24 pt; the gap after is B's 36 pt. W2: a list a, b (wholly hidden, its own
1.5 in indent, centred, 24 pt before), c, d: "3. W2 c" at the list's own indent, left, one plain pitch after a; d is
"4.". docx4j at cc42b9997 draws every line where Word does (baselines within 0.2 pt). So the two rules are two: a
hidden mark joins, and the joined line takes the first paragraph's properties and label; a wholly hidden paragraph
leaves no trace but its number. D3 is settled as (a), by measurement.

**docx4j today** (at cc42b9997): no join anywhere, two lines in every joined case above; the cases without a join
already match Word (C1's label on its kept line, the footnote's hidden last paragraph, the body's last).

### 2.2 Phase 1: the Word round hidepara4 (28 November 2026)

Jason, after phase 1 was built: "Rules that Word hasn't been measured on: please probe it" (§10's U1 to U8). Word
16.0.20326.20318 on the bridge, six purpose-built files (`BuildJoin2.java`), each case between "before" and "after"
lines, all opened silently; results in `bridge/portfolio/j07-join-into-r2/` to `j12-join-borders-r2/` (the first run
waited on a Word the bridge hadn't started and was re-run). Read from the PDFs with mutool (lines, and each span's
font, size and colour), with the portfolio session's reading alongside.

| | Case | Word's PDF |
|---|---|---|
| U1 | A (hidden mark), then a block content control holding B; holding B1, B2; A in one control, B in the next; both in one | joined every time: "U1a AU1a B in control"; U1b B1 only, B2 its own line; across two controls |
| U3 | A framed (hidden mark), B not; A not, B framed; A and B framed alike | no join where one is framed: A stays in its frame beside B's first line, or keeps its own line; alike: joined in one frame |
| U2 | A's mark (hidden) carries a section break; the section after is a next page, odd page, continuous, landscape, two columns; a control with A's mark shown | the shown mark breaks the page; past a hidden one every case is joined, and the section after starts on no new page, in portrait, in one column: it takes the properties of the section the hidden mark ended, its own `w:sectPr` not applied even to its last line |
| U4 | a cell: a, b (hidden mark), c numbered and the cell's last; d after the table | "2. U4a bU4a c last in cell", the cell two lines; d is "4.": c uses up its number |
| U6 | joins in a cell (onto its last paragraph), a numbered list in a cell, a VML text box | joined as in the body; "4. U6b d" |
| U5 | numbered b (hidden mark, red 18 pt) and c (blue 8 pt); the reverse; unnumbered, the second's mark 18 pt; the first's | the label takes the first's mark: "2." red 18 pt, then blue 8 pt; the second's mark doesn't raise the line (pitch 25.44); the first's hidden 18 pt mark 25.68 |
| U7 | defaults with no font or size; a heading style (Courier New, bold, caps, red, 14 pt, underlined, highlighted) over Normal; the reverse | each run keeps its own paragraph style's run properties: the body text Times New Roman 10.08, plain, in the heading's line; the styled text Courier caps red underlined highlighted in Normal's line |
| U8 | B bordered and shaded; A bordered and shaded; contextual spacing with A or B in a contextual style | borders and shading the first's: U8a plain, U8b A's red borders and yellow fill across the width; X ctx to [A ctx + B Normal] 0, [A+B] to C ctx 8.2 (unexplained); X ctx to [A Normal + B ctx] 17.8, [A+B] to C ctx 18.2 |

**E5, read again.** hidepara2's E5 carried `w:type continuous` on A's own `w:sectPr`, which is how A's section began;
the break between A and B is the type of the section after it, which there was the body's `w:sectPr`, stating none, a
next page. Word joined and started no page (as U2 shows for every type). §5.1's first reading of the docx4j difference
("a twip from the body's A4") was wrong: both `w:pgSz` are 11907 x 16839.

**A Word defect, not a rule:** j04's footnote 3, after footnote 2's wholly hidden last paragraph, is drawn twice in
Word's PDF ("3 F3 one" at y 721.3 and 746.7); Word's save holds it once. Offered to Jason for the Word defects register.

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
  - **Settled by measurement: (a)** (hidepara3, §2.1). The properties and the label come out differently: a wholly
    hidden paragraph passes nothing to the next and leaves only its number, where a join takes the first's.
- **D4. The text model.**
  - (a) Out of scope: the finding goes to the portfolio's WD, and docx4j's text model follows what it rules.
    *Recommended.*
  - (b) Change `org.docx4j.model.text` here.
- **D5. `w:specVanish`.**
  - (a) In scope, measured in phase 0 with a style separator Word made. *Recommended:* it is the form real
    documents have, and the reason to do this at all.
  - **Decided (a).** Phase 0 measured a built one (j06 S1: `w:vanish` with `w:specVanish` on a Heading 1's mark), which
    Word joins as it does a plain hidden mark; a separator made in Word itself remains to check in phase 1.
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
- **Phase 2, what phase 1 left** (the tracked mark and the section break, first named here, were done in phase 1):
  the contextual spacing after a joined line (U8c), `w:keepNext` and `w:keepLines` across a join, a hidden section
  break's headers and footers, a style separator made in Word itself (D5), and the load-survey count of hidden marks.

### 5.1 Phase 1, as built (28 November 2026)

`org.docx4j.convert.out.common.preprocess.HiddenMarkJoin`, run by `Preprocess` under the new feature
`PP_COMMON_JOIN_AT_HIDDEN_MARKS` (in `DEFAULT_PDF_FEATURES` and `DEFAULT_HTML_FEATURES`, and in the feature group whose
parts the deep copy takes: body, headers, footers, notes, comments). It runs after `PP_COMMON_MOVE_BOOKMARKS`, so that a
bookmark moved into the second paragraph moves on with its content, and before `PP_COMMON_MOVE_PAGEBREAK`, so that a
page break in the joined paragraph splits it as Word's paragraph is split (E3). D6: the feature is a step's name in the
default sets, as every preprocessing step's is, not a property; `printHiddenText` is the switch.

- **Stories:** the body, each header, footer, footnote and endnote, each table cell, each text box (DrawingML and VML,
  through `mc:AlternateContent` both branches). A story is flattened to its paragraphs in order, through block-level
  content controls and custom XML, into them and out of them (U1); a table, an `w:altChunk` or an unresolved
  `mc:AlternateContent` is a barrier no join crosses; markup between paragraphs (bookmarks, ranges) is not.
- **The first paragraph:** its mark hidden (direct `w:vanish` decides where the mark states it; otherwise the resolver's
  `getEffectiveParagraphMarkRPr`, in the cell's context, cached per paragraph style, mark character style and table
  level), and something to show: a run not hidden holding text, deleted text, a tab, a break, a symbol, a picture, an
  object or a note reference, or an equation. A first paragraph that is wholly hidden is left to the 17.3.7 rule (D3).
- **The join:** the next paragraph's content (runs, bookmarks, fields, everything but its `w:pPr`) moves to the end of
  the first. Where the two paragraphs' styles differ, each moved run is given as direct formatting every property whose
  effective value the move changes (`PropertyCatalogue.RUN`, compared in the old and the new paragraph): the value it
  had, or, where it had none and the new style gives one, the value of none (off for a toggle and the other Boolean
  properties, `auto` colour, 10 pt, no underline, highlight, shading, border, effect or emphasis, baseline, no
  spacing, kerning or position, 100% width; Times New Roman in each font slot nothing named, U7). The first paragraph keeps its `w:pPr` (style, numbering, indent,
  alignment, space before, its mark) and takes the last joined paragraph's effective space after (`w:after`,
  `w:afterLines` where stated, `w:afterAutospacing`) as direct formatting.
- **The second paragraph** stays, empty, with `w:vanish` set on its mark: a wholly hidden paragraph, so the exporters
  draw nothing for it and count its number (K1's "4."), and its `w:sectPr` where it has one still ends its section.
  The last paragraph of a table cell is the exception, since a wholly hidden one keeps its line there (hidepara1 T2):
  unnumbered, it goes; numbered, it stays and an empty block-level content control is put after it, which draws
  nothing and makes it not the cell's last, so that its number is used up (U4).
- **A section break on a hidden mark** (the first's, or a chained paragraph's) goes: its `w:sectPr` takes the place of
  the next one in the body (or the body's own), so the section after has the first's properties (U2).
- **A chain:** where the second's own mark is hidden, the third joins the first too, and so on (J3).
- **Not joined:** where the next block is a barrier; where the next paragraph has an effective `w:pageBreakBefore`
  (E4); where one of the two is framed and the other isn't, or they are framed differently (U3); at a story's end;
  with `printHiddenText`.
- **No space after where a table or a frame stops the join:** the paragraph runs on past its hidden mark (the first's,
  or the last chained one's) though what follows can't take it, and Word sets it with no space after, its style's
  included: 15.9 pt to a table's first line (E1) and 15.6 pt to the next line before a frame (U3b), where a shown mark
  gives 25.9 (hidepara4 j09, "before U4a") and 25.5 (j07, "before U3a"). Direct `w:after` 0, `w:afterLines` 0,
  `w:afterAutospacing` off.
- **PDF output, `TextDecoration`:** a run stating `w:u w:val="none"` writes `no-underline`, which takes off the
  underline of an enclosing block (its paragraph style's, written on the `fo:block`); it wrote nothing, so a run moved
  into an underlined style's paragraph was underlined (U7a).

`org.docx4j.model.pagination.Paginate` (CR-012) runs the same preprocessing, so its layout is the PDF's; but it keys
page breaks by the document's paragraphs, and a break that falls in the joined-in text is reported against the first
paragraph's key with an offset past its own text, while the second paragraph's key gets none. Left as it is: a joined
paragraph is mostly one line.

Word's results reproduced, rendered with the candidate and read with `lines.py` against the bridge's PDFs: j01 to j06
and h02 line for line (baselines within 0.2 pt; J2's centred line 3.6 pt right of Word's, the width of its text in the
substituted font); every label as Word's (K1 "2." then "4.", K2, K3 unlabelled, K4, K5's "2." in list Y); j05's
tracked marks; j06's S1 and S2 joined, S3 not. E1's cell, 10 pt lower than Word's in the first build and at 17.3.7,
and E5's "after E5", on a new page, are where Word has them since the rules for a stopped join and for a section
break (U2).

After hidepara4 (§2.2): j07 to j12 line for line as Word's, labels, fonts, sizes and colours included, but for three
things. Two were there at 17.3.7, with the join off: the inline VML text box is given no height (the lines after it
98 pt high); a paragraph style's highlight fills the whole line (`fo:block` background), where Word highlights the
text. One is the join's: U8c's [A ctx + B Normal] to C ctx gap is 0 in docx4j, 8.2 pt in Word, which no rule here
explains. (U3b's 10 pt, first read as not the join's, was the stopped join's space after; it and E1 are Word's since
the follow-up below.)

**Follow-up, the stopped join's space after** (Jason: "start with the space-after fix"; 28 November 2026): E1 and
U3b, both read at first as differences that weren't the join's, are one rule (the bullet above), measured against the
shown-mark controls already in hidepara4. Built in `HiddenMarkJoin`; j03 and j07 render as Word's (E1's cell at 149.1
against Word's 149.1, U3b's next line at 571.2 against 571.4), the other probes unchanged. Gate b564 against b563: the
four corpora's scoreboards and events identical; the probes equal b562's in all 326 (b563's five table-probe movers
were noise, as their re-run had shown).

**Follow-up, a large table's context** (CR-089 round 4, class Z; Jason: "yes" to "fix Z now, with a test"; 29 November
2026). Round 4's 50,000 catalogue documents found the step quadratic in a table's cells: each `Cell` made its own
`TableContext`, a walk of the whole table, the first time one of its paragraphs' marks was resolved (where a style
carries `w:vanish` and the mark states none). A document with one table of 33,048 cells timed out at 300 s, where
17.3.7 converts it in 16 s. A table's context is now made once and shared by its cells (`HiddenMarkJoin.Table`): it
reads the table's rows and cells, keyed by identity, and a join, which is within a cell's story, changes neither. The
document converts under strict in 15.6 s. Test: `HiddenMarkJoinTest.aLargeTableIsWalkedOnce`, 4,000 cells whose marks
a character style hides, joined in under 4 s (0.25 s; 17.3 s on the code before). Gate: core-tests 2,835 (0 failed),
export-fo-tests 1,167 (0 failed); b589 against b588 (the control, HEAD before the fix), both on r106: 0 movers, every
event count equal, the four corpora's scoreboards and the probes' identical (and b588 against b587 the same).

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

## 10. Unmeasured, followed (phase 1)

Rules the step followed that Word had not been seen to apply (as CR-043 §11 keeps them: the case, the rule, where it
came from, what would settle it). Round hidepara4 (§2.2) settled U1 to U8; the rules now built are Word's.

| | Case | First built | Word (hidepara4) | Now |
|---|---|---|---|---|
| U1 | the next paragraph inside a block content control | no join | joined, into it and across two | joined |
| U2 | a hidden mark carrying a section break other than continuous | no join | joined, the break gone, the section after taking the first's properties | joined, the `w:sectPr` moved on |
| U3 | a frame on either side | no join | no join where one is framed; joined where both are framed alike | as Word |
| U4 | the second paragraph a cell's last | removed, its number not counted | counted ("4.") | kept, hidden, an empty content control after it |
| U5 | the joined paragraph's mark | the first's | the first's: the label's size and colour | unchanged |
| U6 | a cell, a text box | joined | joined | unchanged |
| U7 | a moved run's unstated properties | the ECMA-376 default; fonts left to the new style | Times New Roman 10 where nothing names them | Times New Roman in an unnamed slot; `no-underline` in PDF |
| U8 | borders, shading, contextual spacing of the second | the first's | borders and shading the first's; contextual spacing on the first's style before, partly after (8.2 pt unexplained) | unchanged |
| U9 | comments | not walked | not measured: not drawn | unchanged |

Still not measured: `w:keepNext` and `w:keepLines` on either paragraph (a page end is needed); a hidden section-break
mark's headers and footers (the merged section takes the first's `w:sectPr`, references included); a section break on
a wholly hidden paragraph (not joined; the break kept); a style separator made in Word itself (D5; the bridge can't
make one, only open and save).
