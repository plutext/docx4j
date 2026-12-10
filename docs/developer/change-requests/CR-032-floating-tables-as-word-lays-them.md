# CR-032: floating tables laid out as Word lays them - the band at its offset, the wide table's band, the paragraphs behind it

Status: IN PROGRESS - phase 6 DONE 2026-12-11 (Jason, 09:47 AEDT: "close CR-032 phase 6 with this as a known limit"): steps 1 to 3 and the row-split leftover built and gated, rule (b)'s 80% guard kept as a known limit (4 ndb compare redlines, page parity only; §4.6, "Rule (b)'s census"). Phase 6: step 1 DONE 2026-12-10 (a page-anchored table too tall for its page, the flow past its position, starts the next page there, §4.6; gate x659: corpora 0 movers, ndb 29379c07bf +0.038); step 2 READ 2026-12-10: rule (a) needs no docx4j change, the one line left under the table being the fork's (Enterprise CR-001 §6.6 item 113: fork fop/CR-081, drop r130 held at x660, drop r131 gated PASS at x661 against x659, its merge Jason's); step 3 (floating splits) diagnosed 2026-12-11 on ec4df76243 (Jason: "do step (c)"): rule (b) never fired, its table-height lower bound not seeing what the cells hold; the bound fixed and gated (x667 against x664: corpora and probes 0, ndb up only, ec4df76243's re-save +80 to Word's 8 pages; §4.6), Word's split and placement read from bridge round gold-w24 (§4.6); step 3 DONE 2026-12-11 (Jason: "build step 3"): floating tables split on open as Word splits them, each part re-gridded from its cells where they fill it, a lone tblPrChange dropped, touching text-anchored parts overlapped (gate x670 against x667: corpora, probes and re-saves 0, ndb originals up only, ec4df76243 +73 to Word's 8 pages; gold-w24 as written at Word's; §4.6). Phase 4 DONE 2026-10-15 (openers in the flow, §4.4; probes read; gate b232: 1616 +19 lines, nothing else moved); phase 5's docx4j side DONE 2026-10-15 (page- and margin-anchored pictures, text boxes and tables wrapped on the fork's obstacles, §4.5; gated on the fork's r31 to r35, last pair b244/b245: 13 movers, no line lost; frames added the same day on Word's rule read from probe frame-page-bands, §4.5.2, gate b268 on r43: the probe +32 lines, nothing lost; paragraph-anchored pictures with text on both sides added 2026-11-11 on the fork's line segments, §4.5.4, gates b440/b441 on r78: 3 movers, all toward Word), active only on a renderer with the capability obstacles-in-the-line: fop/CR-024 phase A merged to 2.11-docx4j.7 on 2026-10-15 (f98834c2c), unreleased; phases 1 and 2 SHIPPED in docx4j 17.3.2 (Maven Central, 2026-10-09), on 2.11-docx4j.6 (the export-fo bump
409392c9a); phase 2 DONE 2026-10-08 (docx4j side in three commits gated on the fork's float-offset:
fox:float-offset on a floating table's float, each float of an anchor at its own offset, a text box's band,
anchored-picture and framePr floats; fop/CR-023 merged to 2.11-docx4j.6 at 3339fc1cf, unreleased, so the
export-fo bump to .6 follows its release; gates b195-b202 on r19-r21, §4.2; 13419's hidden anchor fixed
2dd06021f); phase 1 DONE 2026-10-08 (4a6ab1d89); phase 0 DONE (nine probes read, §3). Phase 3 open (§4.3,
with the gap-fill probe question; re-checked 2026-12-11 on x673: -wide-anchor-text done in effect, -tall misread
(its rows equal, its start unmeasured), 5936's extra page from the in-cell float, 6705's from empties beside a table
kept in the flow, the rest unchanged; then, Jason: "proceed In order of what would pay": 6705's empties built,
gate x676: 6705 to Word's pages, 1616 +2, nothing else moved; 5936's in-cell float sized as Enterprise CR-001 §6.6
item 114, a fork CR being Jason's word). D1, D2 and D3 DECIDED yes by Jason 2026-10-08 (§7). Proposed 2026-10-08.

## 0. Summary

A floating table (`w:tblPr/w:tblpPr`) is a positioned object: Word puts it at an offset from the
paragraph it is anchored to, the page or the margin box, and flows the following text around it.
docx4j has honoured the position since 17.1.0 (rules §6.8): a text-anchored table narrower than 60%
of the column becomes an `fo:float`, a page- or margin-anchored one an absolutely positioned
`fo:block-container`, and everything else is left in the flow. That covers the probes it was built
on. It does not cover what the corpora actually contain. Of the 208 floating tables outside cells in
the four corpora, **184 are at least 60% of the column wide** (median: the full column), their median
offset is 6pt, and **133 are followed by an empty anchor paragraph**, 43 by three or more empties.
That is the "empty paragraphs behind a full-width floating table" pattern, which Word lets overlap
and docx4j stacks below the table. Ledger9 attributes about 14 pages over 13 class 2 documents to
floating tables and anchored objects left in the flow, more than any other cause in the set.

The CR has three parts, each gated on its own:

1. **Phase 0**: eight probes for one Word run, settling what Word does with the wide table, the
   paragraphs behind it, a negative offset, a pair of tables, a table in a cell and a table that
   does not fit its page. Today's knowledge is partly measured (the probes of 2026-09-06) and partly
   read off corpus documents; the CR records which is which (§3).
2. **Phase 1**, docx4j alone: the defaults and declines that are plainly wrong today (the missing
   `vertAnchor` is the margin, not the text; a table in a cell gets its offset and indent, not the
   flow; `topFromText`/`bottomFromText` read), and the wide text-anchored table's offset and the
   empties behind it, as far as that can be done without the laid-out height.
3. **Phase 2**, with a fork hook: a side float whose band starts at an offset below its anchor
   line (so the lines above the offset stay full width), and a float that takes the whole column
   (the following text goes below it, the empty lines sit beside it). With it, the wide table joins
   the narrow one as a float and the band is FOP's to lay out, not an estimate of docx4j's.

Phase 3 collects what the probes may show and the corpus needs rarely: tables split across pages,
overlapping pairs, the negative offset that uses the previous page.

## 1. What docx4j does today (read from the code, 2026-10-08)

Both pathways reach the same code. `TableWriter` (docx4j-export-fo) reads `w:tblpPr` and stamps
`docx4j-tblp-*` hints on the `fo:table`; `WordLayoutFixups.anchorFloatingTables` rewrites the FO
from the hints; `hoistFloats` never moves a float holding a table (FOP paints nothing for one at
flow level). The XSLT has no float logic of its own. Properties: `tables.position` (honour
`tblpPr` at all), `tables.float` (text-anchored tables as floats), `tables.reserveBand` (the hidden
copy a mid-page positioned table reserves its band with), all default true under `wordLayoutFixups`.

| Case | Today | Where |
|---|---|---|
| Horizontal position (`horzAnchor`, `tblpX`, `tblpXSpec`) | applied to every floating table, whether or not it leaves the flow; the frame is the page or the text column | `TableWriter.applyFloatingPosition` |
| `vertAnchor=page` / `margin` with `tblpY` or `tblpYSpec` | `fo:block-container absolute-position="fixed"`; a hidden copy reserves the band only when the table does not open its page, is not narrow and sits in the lower half of the page | `WordLayoutFixups.anchorFloatingTable`, `reservesItsBand` |
| **`vertAnchor` absent** | treated as text-anchored | `applyFloatingPosition` :389-413 |
| `vertAnchor=text`, width ≤ 60% of the column, one column, inside the column, no `w:br` run after | `fo:float` (side by the table's centre) holding a one-row band table `{leftFromText, table, rightFromText}`; `tblpY` is `padding-top` inside the float | `floatBesideText`, `floatFloatingTable` |
| **`vertAnchor=text`, width > 60%** | left in the flow; `tblpY` dropped | `floatBesideText` declines |
| Multi-column section | left in the flow (FOP drops a float from a multi-column region silently) | `floatBesideText` |
| **In a cell**, header, footer, footnote | left in the flow; the horizontal position is applied as indent | `floatFloatingTable` :1940 |
| Anchor paragraph followed by a `w:br` inside a run | left in the flow (the float would need hoisting, which loses a table float) | `blockInsideInlineAfter` |
| `topFromText`, `bottomFromText` | never read | - |
| Two floating tables anchored to the same paragraph | two floats, same side: FOP stacks them | - |
| A floating table taller than the room on its page | the float or container is FOP's to break; `doNotBreakWrappedTables` IGNORED | settings doc :217 |

Two things the probes show about the parts that work (b180, `table-floating`, `table-floating-anchor`):

- **The offset narrows the lines above it.** `tblpY=1440` (72pt) is padding inside the float, so the
  table lands within 0.2pt of Word's y, but FOP anchors the float to the anchor paragraph's first line
  and narrows that paragraph's five lines, which Word runs full width (rules §6.8 `s68tblpy`, §10).
  The probe is 0.6875 for that alone.
- **A table with no `vertAnchor` is anchored to the margin.** `table-floating-anchor` case 5
  (`horzAnchor=margin tblpX=1000 tblpY=2000`, no `vertAnchor`): Word draws the table at y=173 =
  72 (margin) + 100 (`tblpY`), below the whole of P05, with nothing beside it. docx4j floats it at
  P05's first line and loses the page break after it (W6/O5 pages).

## 2. The corpus (the four corpora's `resaved-nofields` basis, scanned 2026-10-08)

`w:tblpPr` in body, header and footer parts, by corpus (nested ones in parentheses):

| corpus | documents | tables | documents with one | nested in a cell | `vertAnchor` text / page / margin-or-absent |
|---|---|---|---|---|---|
| real | 191 | 32 | 28 | 0 | 26 / 5 / 1 |
| real2 | 157 | 73 | 25 | 5 | 66 / 5 / 2 |
| real3 | 102 | 49 | 26 | 5 | 41 / 7 / 1 |
| real-c2 | 107 | 64 | 23 | 7 | 56 / 7 / 1 |

Over the 208 outside cells (25 more inside one):

| fact | count |
|---|---|
| width ≥ 60% of the text width (the "wide" rule leaves them in the flow) | **184** |
| width 40-60% | 8 |
| width < 40% (today's float) | 16 |
| text-anchored, \|`tblpY`\| ≤ 15pt | 142 |
| text-anchored, \|`tblpY`\| > 15pt | 38 (39 at 36pt or more) |
| text-anchored, negative `tblpY` | 22 |
| anchor paragraph (the one after the table) empty | **133** |
| three or more empty paragraphs follow the table | 43 |
| anchor paragraph holds a `w:br` | 13 |
| anchor paragraph carries the `sectPr` | 8 |
| followed directly by another table | 21 |
| `tblpYSpec` stated | 3 (`bottom`) |
| `leftFromText`/`rightFromText` | 180 twips (9pt) on most; 141 (7.05pt) and 0 the rest |

So the shipped float covers 16 of 208, and the dominant case is a full-width table with a small
offset and empty paragraphs behind it: cover pages, letterheads, forms and CVs built out of
floating tables. The 13 documents ledger9 names: 5075 11092 10747 6705 13232 14236 1616 6293 937
11490 8985 11741 11398 (three of them anchored pictures and text boxes, the same mechanism; §6).
What the register records for the table ones:

- **937**: body opens with a floating table, `tblpY=786` (39.3pt), 500pt wide, left in the flow
  with the offset dropped; every page break moves.
- **11490**: 26 empty paragraphs after a full-width text-anchored table (`tblpY=-94`, 457pt in
  510) left in the flow.
- **6705**: nine `w:p/` between two `w:tblpPr` tables, which Word overlaps (819pt).
- **11741**, **11398**, **12502**: `tblpY` dropped when left in the flow (134, 89, -218 twips).
- **8985**: a side-by-side pair stacked.
- **1616**: a full-width page-anchored section-opening table taken out of the flow, the next
  table drawn over it (+2 pages).
- **6293**: text-anchored, `tblpY=4369` (218pt), 56% of the column, declined because the anchor
  paragraph opens with a `w:br`; laid at the anchor.
- **11092**: table floats right (`tblpX=3969 tblpY=-33`), nine empties flow beside it in Word; ours
  stacks table then empties (+62pt a page).
- **5936** (real3, G5): a one-cell floating table nested in a cell, laid in flow; ≈215 lines and
  2 pages across 6293, 5936, 11334.

## 3. What Word does

Measured (the 2026-09-06 probes, rules §6.8):

- The frame is the page for `horzAnchor=page`, else the text column; the grid edge goes at `tblpX`
  or where `tblpXSpec` says, with no compatibility-mode adjustment.
- A text-anchored table's top is `tblpY` below the top of the paragraph it precedes; that
  paragraph's lines above the table run full width; the lines beside it stop `leftFromText` /
  `rightFromText` short of it.
- `tblpYSpec=bottom`, `center` and the page anchors land where §6.8 says.
- A table with no `vertAnchor` is anchored to the margin box (probe case 5, §1).

**Measured 2026-10-08, the phase 0 probes** (Word 365 on the VM, fields off; docx4j = HEAD on the
released 2.11-docx4j.5, rendered from Word's re-saves; `y` = pdftotext's top of the word, page margins
72pt; the probes are the regression set from here on):

- **Empty paragraphs do not sit behind a full-width table.** `table-floating-wide-empties` (a 451pt
  table in a 451pt column, `leftFromText`/`rightFromText` 9pt): with `tblpY` 0 and three empties, Word
  draws the table at the anchor's position and the three empties *below* it, the next text at y 386.4;
  docx4j, which leaves the table in the flow, has it at 385.3. **The in-flow treatment of a
  full-width table is Word's layout** to within a point; the register's "empties behind" readings
  (11490, 6705, 11092) were of tables narrower than the column, where a zero-width line fits beside.
- **`tblpY` is honoured, and the lines that fit above the table fill the offset.** The same probe with
  `tblpY` 36pt and eight empties: Word's table is 36.9pt lower than docx4j's, but the text after is only
  10.3pt lower (462.7 against 452.4): two of the eight empties were laid in the 36pt gap above the table,
  six below it. `tblpY` 6pt: table and following text both 7.0pt lower than ours. So the offset's cost to
  the flow is `tblpY` less the lines that fit in it.
- **The offset is measured from the anchor paragraph's top including its space-before.**
  `table-floating-offset-sides` case 4: 24pt of space-before on the anchor moves its first line from 107.9
  to 131.9 but leaves the table at 180.4, where case 1's is (107.9 + 72.5). docx4j measures from the first
  line (195.5).
- **The anchor paragraph's own text runs above the offset, full width, and continues below the table.**
  `table-floating-wide-anchor-text` case 2 (`tblpY` 30pt): the anchor's first two lines above the table,
  the rest below; the following paragraph lands 3.5pt lower than docx4j's (313.6 vs 310.1), since docx4j
  puts the table first and the whole paragraph after. Case 1 (`tblpY` 0): Word = docx4j within a point.
- **Text runs on both sides of a float, and takes any room at all.** `offset-sides` case 1 (a 40% table
  centred): Word's lines run on the left *and* the right of it; case 3 (`tblpX` 1000, a 41pt sliver on
  the left): single words in the sliver and the rest on the right. `wide-anchor-text` case 3 (a 75%
  table, 104pt beside): the anchor's text beside it, word by word. There is no minimum width; whatever
  fits a line segment goes beside. docx4j floats one side only (the side of the table's centre) and
  narrows from the anchor's first line: the following paragraph is 96pt (seven lines) lower than Word's
  in case 1, 54pt in case 3, 15pt in the 75% case.
- **Two floats on one anchor**: left and right (`pair` case 1, two 100pt tables): side by side at the
  same y, the anchor's text between them (x 181.5 to 414). Same side (case 2): Word stacks the second
  below the first (108.4 and 371.7) with the text beside both; it does not overlap them. Two full-width
  tables with three empties between (case 3, 6705's shape as read): first table, three empties, second
  table, text - docx4j identical (P08 300.9 vs 301.9). docx4j's case 1 puts the second table 221pt
  lower than Word's and the anchor text beside it (329.3), and spills to a second page.
- **A negative offset pulls the table above its anchor into the preceding paragraph and into the top
  margin.** `negative` case 1 (`tblpY` -30pt mid-page): the table sits inside the preceding paragraph,
  whose intersecting lines wrap below it; the anchor follows; net 6.6pt on the text after. Case 2 (the
  anchor first on page 2): the table at y 42.8, in the top margin, the anchor at 99.0; docx4j at 71.9 and
  128.1 (29pt).
- **In a cell**: Word floats the one-cell table and wraps the cell's first paragraph beside it (two
  lines beside, two below); docx4j puts that paragraph below. From the second paragraph on, identical
  (P03 171.8 vs 171.7, P08 419.3 vs 419.1): a line's worth of difference, not 5936's two pages, which
  therefore come from something else in that document (its nested table's 36/186 gaps and 70.5pt width
  against a cell, to be re-read).
- **A text-anchored table taller than its page splits across pages exactly as FOP splits it**
  (rows 1-5 / 6-22 / 23-39 / 40 on both; the anchor paragraph after it at 114.9 vs 113.5), and
  **`w:doNotBreakWrappedTables` changes nothing** in Word (`tall-nobreak` identical to `tall`). A
  page-anchored table running past the foot continues on the following pages in both; Word fits 14 rows
  on its first page where docx4j fits 16 (28pt rows against 30pt: the positioned container's row height,
  to be checked).
- **An anchor paragraph opening with `w:br`** (`br-anchor` case 1, 6293's shape): Word floats the 40%
  table and wraps the text beside it, the break giving an empty first line; docx4j declines the float
  (the line-break rule, §1) and the following paragraph is 70pt lower (337.3 vs 267.5). **An anchor
  carrying a continuous section's `sectPr`** (case 2, full width): Word = docx4j within a point.

Still read off corpus documents, not probed:

- Floating tables overlapping each other (6705 as the register reads it; the probe's same-side pair did
  not overlap). To be re-read on the document.

### Phase 0: the probes

One Word run (WordGoldenRunner, fields off, the share's `corpus/` and `corpus.txt`), nine
probes (the tall case split in two for its compatibility setting), built in `docx4j-layout-fidelity`'s
`Corpus.java` with `Table.floating(...)`; cut 2026-10-08 06:27, read the same day (above):

| probe | what it settles |
|---|---|
| `table-floating-wide-empties` | a full-width text-anchored table (`tblpY` 0 / 120 / 720 twips) followed by 0, 3 and 8 empty paragraphs then text: where the text resumes (band bottom + `bottomFromText`?), whether the empties take space |
| `table-floating-wide-anchor-text` | the same table with a non-empty anchor paragraph: does the paragraph's text go below the table, and does the offset count from the paragraph's top |
| `table-floating-offset-sides` | a 40% table centred (`tblpXSpec=center`) with `tblpY=1440`: lines above full, both sides used or one; a fourth case with 24pt of space-before on the anchor: the offset from the paragraph's top including its space, or from its first line |
| `table-floating-negative` | `tblpY=-600` mid-page, and at the top of page 2 (does it use page 1's space) |
| `table-floating-pair` | two 45% tables anchored to the same paragraph, left and right; two full-width tables with three empties between (6705's shape) |
| `table-floating-in-cell` | 5936's shape: a one-cell floating table inside a cell with six paragraphs of text |
| `table-floating-tall` | a text-anchored table taller than the room left on its page, with and without `doNotBreakWrappedTables`; and a page-anchored one |
| `table-floating-br-anchor` | the anchor paragraph opening with `w:br` (6293's shape), and one carrying the `sectPr` |

The readings are above; the design below was corrected on them before phase 1 builds. The nine join
`table-floating` and `table-floating-anchor` as the regression set.

## 4. Design (redirected 2026-10-08 on the phase 0 readings)

What the probes changed: the full-width table in the flow *is* Word's layout, so the corpus's dominant
case needs no float and no hook, only its offset. The losses are in (a) the offset, which docx4j drops
for a wide table and applies from the wrong point for a narrow one, (b) the one-sided, from-the-first-
line float where Word wraps both sides from the offset down, (c) the 60% rule, which keeps tables of
60-99% in the flow where Word wraps text beside them, (d) the declines (`w:br`, no `vertAnchor`), and
(e) two floats on one anchor. Nothing in Word's splitting, in-cell or `sectPr` behaviour needs work.

### 4.1 Phase 1, docx4j alone

- **Default anchors.** `vertAnchor` absent = margin (probe `table-floating-anchor` case 5; the schema
  states no default, so the spec's words are re-read when this builds), `horzAnchor` absent = text.
  **Bounded on gate b182**: the positioned container reserves its band only in the lower half of the
  page (`reservesItsBand`), and positioning upper-half tables with no band ran their following text
  under them (3387 lost a page, 7490 26 lines), so the margin default is taken only where the band is
  reserved; the rest keep the text-anchored treatment they had. The probe's case 5 (y 100pt) stays as
  it was until a float can start at an offset.
- **The offset of a table in the flow** (`WordLayoutFixups.inFlowOffset`). A text-anchored table left
  in the flow gets its `tblpY`: the empty paragraphs after it whose line pitch (plus their spacing) fits
  in the gap are moved above it, Word's rule (§3), and the rest of the gap is a spacer block-container
  before the table - a spacer, not `space-before`, because FOP resolves a space against the previous
  paragraph's space-after (the larger wins) where Word's offset adds to it (probe case 2: 8pt after +
  6pt offset). A text anchor keeps only the gap's remainder modulo its line pitch, since Word fills
  the gap with the paragraph's own lines, which docx4j cannot split; the following text then lands
  where Word's does (probe -wide-anchor-text case 2: 312.5 against 313.6). Probes: -wide-empties
  304.7/461.5 against Word's 305.7/462.7. A negative `tblpY` of up to a line and a half is a negative `space-before` on the table (FOP pulls it up
  over the text before, which is Word's result for a small offset: 11398's three, -10.9/-10.9/-2.25pt,
  +35 lines and its pages to Word's 37, gate b190; the bound takes the previous block's pitch, else the
  anchor's, else 13.8pt); a larger one is **not applied** (3653's -580pt lost 100 lines in b182; Word's
  rule there, the preceding lines wrapping below the table, is phase 3).
- **The 60% rule becomes "2in of room beside"** on a renderer with `side-float-edges`: a wider table
  floats when `column - width - leftFromText - rightFromText ≥ 2in` (`TableWriter.FLOAT_MIN_ROOM`).
  The first cut floated on any positive room (Word puts a word in a 41pt sliver), and gate b182 showed
  why FOP cannot: a word that does not fit its narrowed line overflows it where Word moves it below
  the float, so the slivers cost lines (6705's 36pt and 54pt -9, 1616's 22pt -11, 9832's 142pt -11,
  8236's 1pt -2) and one document hit a fork NPE (4083, `PageBreakingAlgorithm.handleFloat`,
  reproducer `~/fidelity-cr030/repro/float-edge-npe-4083.fo`, sent to the fork session for
  fop/CR-023). The full-width table stays in the flow, which is Word's layout. On Apache FOP the 60%
  rule stays (D3). The 75% probe table (104pt beside) is lost to the threshold until the fork defers a
  line that does not fit, which is back in fop/CR-023 as the general case of the withdrawn ipd-0 hook.
- **The `w:br` decline** (6293, probe case 1: 70pt a page): the fork session rendered its three
  recorded reproducers of the `TraitSetter.setVisibility` NPE on .5/.6 with no exception (fop/CR-011's
  fix), and the probe on the released .5 matches Word within 0.7pt with the decline lifted; lifted on
  `side-float-edges` (gate b181: 8985 +21, 6293 +2, 6131 +2). **Guarded**: 4083's table (tblpY 51pt
  at the page's left) floated from the anchor's first line and cut the question above it into a
  column beside the table (-2 lines, a garbled page), so this newly floated shape floats only when its
  offset is within a line and a half of the anchor; the offset defect is the fork's `float-offset`.
- **Two floats on one anchor.** Both go into the anchor paragraph, each at its side, instead of the
  second trailing the first table's "next sibling" (the probe's 221pt and a spilt page); FOP lays a left
  and a right float side by side. Two on the same side: FOP stacks them, as Word does.
- **In a cell**: no change (a line's worth on the probe). 5936's two pages are re-read on the document.
- **Positioned (page/margin) tables**: unchanged, except the 1616 case (a full-width page-anchored
  table opening its section, the next table drawn over it): `reservesItsBand` never reserves for a
  table that opens its page; a wide one should, since nothing can go beside it. Gated separately on the
  cover-page population.

### 4.2 Phase 2, the fork hooks (fop/CR-023, revised)

- **`float-offset`** (unchanged in kind, settled in semantics): a side float whose intrusion into the
  line boxes begins `offset` below the **top of the anchor paragraph's block including its
  space-before** (probe case 4), the lines in between keeping the full ipd, the content placed at the
  offset. docx4j writes `tblpY` as the offset. This closes `table-floating` (0.69 → 1.0) and the
  narrow-float share of every text-anchored table with an offset (38 of 180 state more than 15pt).
- **Both sides.** Word runs text down both sides of a float and between two floats, taking any
  segment a word fits. `fo:float` is single-sided; the fork would need a line manager that lays a line
  as two segments around an obstacle - §6.6 item 10's project, which the probes now show is a floating-
  table matter as much as a picture one (`offset-sides` cases 1 and 3, 96pt and 54pt a page). Listed
  here as the hook's second half, for the fork session to size; not a condition of phase 1.
- **`float-band` is withdrawn.** The reading it rested on (empties behind a full-width table) is
  refuted (§3); the full-width table is right in the flow, and a narrower one leaves positive room
  where FOP's lines already wrap. What remains of it - a content line beside a float with ipd 0 - cannot
  arise under the "no room beside" rule.

**Phase 2 as built (2026-10-08, the fork's r19 = branch CR-023-float-offset 5afcfc657, capabilities
`float-offset` and `float-overflow-below`).** docx4j writes `fox:float-offset` = `tblpY` on a text-anchored
table's `fo:float` (no padding inside it) and the box's offset on a text box's band, on `float-offset`; the
1.5-line `w:br` guard is lifted there. The renderer's reference was corrected on the probes (r18 measured
from the anchor's resolved space, r19 from its own space-before, excluding the previous paragraph's
space-after, which is Word's); across a floated table Word applies that space-after and the anchor's
space-before both, where the FO had them adjacent, so docx4j forces the anchor's space-before to the sum
and grows the offset by the space-after (offset-sides case 4: the anchor at 131.0 against 131.9, the table
at 179.5 against 180.4). Gates on r19 against the renderer-alone control b195 (0 movers): b196, with the 2in
bound lifted on `float-overflow-below`, showed that rule inert for the sliver documents (6705, 1616, 9832,
8236, 14776 exactly at b182's values: a line set at the float's foot re-flows with its paragraph where Word's
in-flow table precedes them), so the bound stays and the capability is unused for tables; and two fork
defects: two offset floats on one anchor throw (3229, `NoSuchElementException` in `LMiter.next`; docx4j
withholds the offset for a pair), and an offset float near a page's foot is carried past the page's end,
split from its anchor (4083 -10 and a page; 3640's paragraph drawn into the footer; reproducers in
`~/fidelity-cr030/repro/`). b197, the bounded build: `table-floating` 0.6875 → 0.9792 (its table at 183.5
against Word's 184.5), `-offset-sides` 0.5000 → 0.6882 (all four tables at Word's y, case 2 exact; cases 1,
3 and 4 both-sides), 6293 +16 and to Word's 9 pages, 6131 +2, 1616 +1; 9775 -5 (a 15pt offset, the page-end
case as read) and 4083 -1. Left for the fork: the pair, the page-end case; then the two docx4j guards go
(the pair's padding, the 2in bound stays on its own measurement).

### 4.3 Phase 3, what the probes left

**Probe `table-floating-gap-text` (Word run 2026-10-08), from 13419.** A full-width table in the flow with
tblpY 120pt and an empty anchor; the text after the empties fills the rest of the gap with as many of its lines
as fit and continues below the table, in every case: case 1 (three empties, a seven-sentence paragraph) four
lines above at 161.7 to 203.2, the table at 228.4, the rest from 312.9; case 2 the one-sentence paragraph whole
and three lines of the long one; case 3 (a 40% float anchored to the second empty, at 125) four lines beside
that float, narrowed to 72 to 320, then the table; case 4 (no empties) seven lines above, two below. So the
§4.1 rule stands as measured: lines that fit fill the gap, split from their paragraph, beside a second float
too; docx4j, unable to split, keeps the modulo and the text after the table lands at Word's y (case 1: the
fifth line at 311.7 against 312.9) with the table itself 55pt above Word's. The probe also confirmed the
anchor is the paragraph a floating table precedes (case 3's small float at the second empty's top + 3pt).

13419 remains unexplained by this: its body table (anchored to a hidden empty paragraph, whose hidden mark
merges it with the next paragraph in Word, so the address table shares the anchor) is drawn at 108 to 716
with nothing in the 38pt left of the gap, and the one-line paragraph after the empties starts page 2 though
it would fit the gap whole or the page's foot (716 to 756). A pair on one anchor with a hidden mark is the
remaining suspect; deferred (the document is at Word's pages on both renderers, one line short).

- The negative offset beyond a line and a half, and into the top margin (`negative` case 2: Word at y
  42.8, 29pt above the margin).
- The anchor paragraph's text above a wide table's offset (3.5pt on the probe) once `float-offset`
  exists on the fork: the wide table then floats too, with `float-offset` and room ≤ 0, if the hook's
  ipd-0 case is made to defer content lines; otherwise it stays in the flow with the §4.1 rule.
- The page-anchored container's row height (Word 28pt rows against 30pt, `tall` pages 5-7).
- 5936 and 6705 re-read on the documents (the in-cell wrap and the overlap the register recorded).

**Re-check, 2026-12-11** (Jason: "Phase 3 is CR-032's leftovers list: do the recheck please"). Read on r7910 from
gate x673's outputs (class set fs42 on fork r131, which is HEAD's code: everything committed since is docs), against
Word's PDFs, line by line (`~/p3-read/sbs.py`; `y` = the top of a line's words, as in §3). The probes' scores have
not moved since October except -wide-anchor-text (0.7848 to 0.9747, phase 2's offset float). Item by item:

- **-wide-anchor-text: done in effect.** Case 2's following paragraph is at 313.7 against Word's 313.6 (3.5pt in
  October). The table sits 27.5pt above Word's and the anchor's first two lines come after it rather than above it, a
  paragraph docx4j cannot split; nothing after them moves.
- **-gap-text: as recorded, plus case 3.** Cases 1, 2 and 4 keep §4.1's rule: the table 55pt (96pt in case 4) above
  Word's, the text after it within 0.3pt (case 2 8.1pt). Case 3, not recorded before (a 40% float on the second empty
  beside the wide table's gap): Word sets four lines of P09 in the gap beside the small float; docx4j sets all of P09
  below the wide table, which lands 22.3pt below Word's, and P10 is 49.7pt low.
- **-negative: unchanged.** Case 1 (-30pt mid-page): Word wraps the preceding paragraph's last two lines below the
  table; docx4j draws the table 30.2pt lower, at its anchor, and the text after is 5.5pt high. Case 2 (the top
  margin): the table 30.2pt below Word's 42.8, and the whole of page 2 with it.
- **-tall's page-anchored case: the reading was wrong.** The rows are the same height in both (a three-line row 42pt).
  What differs is where the table starts on page 5: Word's first row at 199.6, docx4j's at 122.4, in the flow right
  after P08 (step 1's decline: the flow hasn't reached tblpY 360pt). Word thus fits 14 rows on that page and docx4j 16,
  and the paragraph after the table is 84pt high on page 7; both have 7 pages. Word's 199.6 is neither the table's
  tblpY (360pt on an A4 page, body 72 to 770) nor the flow (122). Its rule for a page-anchored table taller than the
  page, with the flow above its position, is unmeasured; a bridge round would vary tblpY and the content before it.
- **13419: unchanged in kind, its pages still Word's 3.** The body table is 15.8pt above Word's (31pt in October). The
  two one-line paragraphs after the empties ("... Page 2 of 4" and the phone line) are still at page 1's foot (702,
  712) where Word opens page 2 with them, so pages 2 and 3 run 45pt and 35pt high. Since x628 the document has 260 of
  269 lines where it had 267: the justification knife edge the register records for x624/x628 (fop/CR-071), not a
  floating-table change.
- **6705: no overlap; empties beside a table with 13.45pt of room.** Word lays each run of empty paragraphs after
  these text-anchored tables (508.55pt in a 540pt column, 9pt from text each side, tblpY 12.45pt) beside the table from
  its anchor's top, taking no height below it, as §3 reads a table with room. "Claims:" floats today (phase 2's step
  2, 4f7128174) and is right. The table before it, "Premium payment information", is kept in the flow by
  `earlierFloatBeside` (its anchor 13 empties after the 33-row table's float, less than that float's height, taken to
  be beside it), and is drawn where Word draws it, below the 33-row table's tail on page 2 (422.8 against Word's
  425.3). Its nine empties then stack below it in the flow (9 x 22.5pt), and the Claims table goes from page 2's foot
  (627.7 in Word) to page 3. Pages 8 = Word's, 249 of 249 lines, page parity 0.8313.
- **5936: one page over Word, from the in-cell float.** Page 1's photo is a one-cell floating table (55pt wide,
  vertAnchor text, no offset) inside a layout table's cell. Word wraps "Editorial", the byline and the first text
  line beside it. docx4j leaves a table in a cell in the flow (`floatFloatingTable`: a float lays out only in the
  main flow), so the photo is stacked above that text and the cell's column runs 74pt low. The cell's tail spills
  onto a page 2 that holds nothing but its page number, and every later page is one page late: 12 pages against
  Word's 11, line parity 0.8036, page parity 0.0879. The in-cell probe's one line (§3) understates the case; here the
  float is 90pt tall with five lines beside it. This is the register's reading of 2026-10-06 (no `fo:float`
  inside a table); §3's suspects (the nested table's gaps and its 70.5pt width against the cell) are not what moves
  this page.

What would pay, in order: 5936's in-cell float (a page; it needs a float inside a table cell, a renderer question
for the fork session, sized first by a census of in-cell floating tables); 6705's empties (docx4j alone: the empty
paragraphs after a text-anchored table kept in the flow with room beside it would take only what runs past the
table's least height; gate on r7910); -gap-text case 3 and 13419 (pairs on one gap, both a line or two); the
negative offset and -tall's start (probes first; no corpus document is known to need them).

**Worked in that order, 2026-12-11** (Jason: "proceed In order of what would pay").

- **5936's in-cell float: sized, not built.** A census of the four corpora and ndb: floating tables in cells with text
  after them in the cell, 5936 and 1616 (37 characters); square- or tight-wrapped pictures in cells, 13 documents, none
  of whose losses on x673 is a cell's lines narrowed beside a picture (read by eye). So the measured value is 5936's
  page. The renderer has no way to wrap a cell's text (`fo:float` under `fo:table` is unimplemented; the fork's
  obstacles are the page's), recorded as Enterprise CR-001 §6.6 item 114 with the fork session's sizing: CR-024's
  obstacles inside the cell, 8 to 12 days, a cut-down version for 5936 5 to 7, Word probes first. Jason, the same
  day: "item 114: neither for now"; 5936 keeps docx4j's workaround.
- **6705's empties: built** (`WordLayoutFixups.emptiesBeside`). A text-anchored table left in the flow that TableWriter
  found room beside (it marked it to float) has the empty paragraphs after it, those `inFlowOffset` moved above it
  counted first, go into a zero-height wrapper at its top while their running height stays within its offset and a
  lower bound on its height (`tableContentAtLeastPt`). Laid out there, their ids kept, they take no space, as Word lays
  them beside the table; the rest stay below. A plain one's space is stripped: in gate x675, drawn over the table, it
  joined one of the table's lines and that line no longer matched Word's. The walk stops at text, a table, an empty
  paragraph that paints or breaks, and an anchor that opens a page. A full-width table has no room and keeps its empty
  paragraphs below (probe -wide-empties). Gate x676 (class set fs46 on r131) against x673: 6705 page parity 0.8313 to
  1.0000, all 249 lines matched, at Word's 8 pages; 1616 +2 lines (782 of 789, page parity 0.9392 to 0.9797, its
  largest drift 229pt to 81pt); nothing else in the corpora, the probes or ndb (re-saves and originals) moved; events
  equal. `FloatingTablePositionTest` +2 (both pathways): the wrapper and its share, and a full-width table untouched.
  6705's "Dependants" table, set in the 50pt beside the float above it on page 4, is a separate defect, as on x673.
- **How many documents the last two need** (2026-12-11, Jason: "Negative offset and -tall's start: how many documents
  do these impact?"; the four corpora and ndb, re-saves and originals):
  - **-tall's start: none.** Rule (b)'s census (x674, §4.6) logged every page-anchored table's decision: the only
    "flow hasn't reached it" decline is the probe.
  - **The negative offset: 3 documents beyond a line and a half, all at Word's page count.** 14 documents have a
    text-anchored floating table with a negative tblpY outside a cell. 11 are within a line and a half (-0.6 to
    -10.9pt), which §4.1 already applies. Beyond it: 3653 (-580.6pt; the table on page 11 where Word has it on 12; line
    parity 0.996, page parity 0.966), 9775 (-23.6pt; one line) and ndb 1fac2eb255 (-35.9pt; the document's first
    table, which Word pulls into the top margin as the probe's case 2 measured; docx4j draws it 38-40pt low and page 1's
    last line goes to page 2; page parity 0.927, every line matched). Each document's first divergence is at that
    table. Two margin-anchored tables at -59.2pt (ndb 9696c5a86b and its compare redline 6c2c8f1b79) are not this rule;
    the base document is at Word's lines.

### 4.4 Phase 4, page- and margin-anchored tables that open their section (2026-10-15)

**What prompted it.** A user's letterhead (m1.docx, 2026-10-15) has two full-width page-anchored tables: the
first opens the section at `tblpY` 486 (24.3pt, the body top at 18pt), the second follows a 5pt and an empty
paragraph at `tblpY` 2011 (100.55pt). docx4j puts the first in a positioned container and starts the flow at the
body top underneath it (`opensThePage`: no band reserved), and leaves the second in the flow (content precedes it
and its anchor is in the upper half, so `reservesItsBand` declines). The second table starts at y 31 on top of the
first, and the rest of the page is about 70pt above Word's. Corpus 1616 is the first half of that (its next table
is drawn over its cover table, +1 page; register cause `section-opener-page-anchored-table`, open since
2026-10-05), and §4.1's last bullet planned its fix ("a wide one should [reserve its band]") without building it.

**The population.** Page- or margin-anchored tables in the bodies of real, real2 and real3: 18 in 18 documents
(15 page, 3 with no `vertAnchor`, which phase 1 reads as margin). Several first diverge on page 1 at that table:
1616 and 8362 (+1 page each), 5075 (+1), 13544 (line parity 0.68), 4253 (0.94). Small in the corpus; common in
letterheads and forms that users generate from templates.

**The rule.** An opener's flow position is known: the region body's top. So a full-width (not narrow)
page- or margin-anchored table that opens its section goes **into the flow**, its top at `tblpY` (made page-
relative) less the body top, by a retained `space-before` (`space-before.conditionality="retain"`, positive or
negative), with `inFlowOffset`'s rule for what follows: the paragraphs after it that fit in a positive gap are
laid above it. The fork measured the FO on 2.11-docx4j.6 (2026-10-15): a retained `space-before` of -54pt on the
flow's first block draws it 54pt above the body top, unclipped, with what follows laid straight after it; +30pt
puts it 30pt below; without `retain` the space is discarded at the page start. Where the table's foot is above the
body top (opener 5 of the probe: two rows at `tblpY` 0), the flow should still begin at the body top: a wrapper
with `block-progression-dimension.minimum` = the gap's magnitude keeps it there, if Word does so (the probe says).
A narrow opener, a `tblpYSpec` frame (the cover page aligned to the bottom) and an opener after a page break keep
today's positioned container unless the probes say otherwise.

**Probes (cut 2026-10-15, on the share for one Word run with fop/CR-024's).**

| probe | what it settles |
|---|---|
| `table-floating-page-opener` | openers, one a section: 1 `tblpY` 92pt (20pt below the body top) then a 7pt paragraph that fits the gap, an empty one and text (m1's first table); 2 `tblpY` 36pt, in the top margin, then an in-flow table (1616); 3 margin-anchored `tblpY` 30pt; 4 a 40% table at the right, `tblpY` 144pt; 5 a two-row table at `tblpY` 0, its foot above the body top; 6 an opener after a page break (5893) |
| `table-floating-page-after` | after content, one a section, for §4.5: 1 m1's pair (92pt, then 200pt); 2 a full-width table at 300pt after two short paragraphs, its anchor a long paragraph (do the anchor's lines fill the gap above?); 3 at 150pt after seven paragraphs, **the flow past it**; 4 case 3 with a 40% table; 5 margin-anchored at 200pt after content |
| `picture-page-square` | fop/CR-024 item 11 (its decision 3): page- and margin-anchored square-wrapped pictures over text, one a page, by side rule (both, largest, left, right) and with distances, a full-width picture, top-and-bottom, and a picture above where its anchor paragraph lands |

Gate: the four corpora and the probes against b231, read with `movers.py`; tests in `FloatingTablePositionTest`.

**Measured (Word 365, goldens cut 2026-10-15 10:40; y = the top of the line, pt).** Openers: case 1 the 7pt
paragraph above the table (73.9), the table at 92 (95.1), the text after it at 179.0; case 2 the table at 36 (39.2)
and the in-flow table right after it (110.2); case 3 (margin-anchored) the anchor's first two lines above the table
(74.6, 88.3), the table at 102, the rest below; case 4 (narrow) as docx4j already drew it, within 0.3pt; case 5 (a
two-row table at the page's top edge) the text at the body top (74.6); case 6 (after a page break) as case 1, the
anchor's first line above the table. Word's re-save writes no `w:tblpY` for 0 and no `w:vertAnchor` for `margin`
(cases 3 and 5), so a re-saved margin anchor reaches docx4j with no `vertAnchor` (phase 1's rule) and a page anchor
at 0 with no `tblpY`, which docx4j read as text-anchored.

**As built (2026-10-15, `WordLayoutFixups.openerInTheFlow`, `TableWriter`).** A full-width page- or margin-anchored
table with a `tblpY` that opens its page (nothing before it on the page but empty paragraphs and positioned objects,
back to the flow's start or a page break) goes into the flow: a gap at or below the body top by `inFlowOffset`;
above it, in a block-container with that negative `margin-top`, provided a lower bound on the table's height (each
row at its stated height or one line a paragraph of its tallest cell) reaches below the body top - otherwise it
stays positioned, which starts the text at the body top as case 5 measures (FOP ignores
`block-progression-dimension.minimum` on the wrapper, which would have expressed "at least the body top"). After a
page break the break moves to what now opens the page, so the break's own paragraph takes no line there. A page or
margin anchor with no `tblpY` is at 0. `docx4j.convert.out.fo.tables.openerInFlow=false` keeps the positioned
container.

**Against Word (re-rendered from Word's re-saves).** Case 2 within 0.3pt throughout; case 5 within 0.3pt; case 6
the text below the table within 0.2pt (the table itself 13.6pt high: the anchor's first line, which Word lays in the
gap, comes after it in docx4j); case 1 the text after the table 8pt high (171.0 against 179.0: `inFlowOffset` keeps
the gap modulo the anchor's line pitch, assuming two of its lines fit where the 7pt paragraph has one) - a limit of
that rule, shared with text-anchored tables and left as it is. m1.docx: the second table now starts below the
first, about 10pt above Word's, where it was drawn over it. Gate b232 against b231 (four corpora and the probes,
`~/fidelity-cr030/gate-b231-b232.sh`): 1616 (real3, and its real-c2 copy) 0.9632 to 0.9873, +19 lines, its first
page within 0.7pt of Word's (its pages 14 against Word's 13, as before); no other mover, every event count equal.
`FloatingTablePositionTest` +9 (both pathways), export-fo-tests 835/0.

### 4.5 Phase 5, page- and margin-anchored tables after content (2026-10-15)

The flow's position at such a table is not known before layout, which is why 17.1.0 left them in the flow and
measured worse every way it tried to place them (the "flow already past the anchor" cases, §1). Three routes were
weighed with the fork session (2026-10-15): a docx4j measuring pre-pass (lay the FO out once, read the table's y,
insert the spacer), rejected as fragile (the spacer moves the layout it was measured on: a line, a break, the table
onto the next page) and costly (a second full layout); a fork hook `fox:page-y` (the page breaker gives each
candidate part the gap the block needs; 3 to 5 days); and **fop/CR-024 phase A**, the fork's obstacle model, in
which a page-anchored object is a rectangle on its page that the lines are narrowed around or pushed below, so the
table stays in docx4j's positioned container and neither a spacer nor a second pass is needed. Jason started
fop/CR-024 phase A on 2026-10-15, page-anchored objects first; phase 5 is docx4j's side of it: write
`fox:wrap="square"`, `fox:wrap-sides` and the distances on the positioned container (CR-024 §4.4) on capability
`obstacles-in-the-line`, take the per-line width and start indent in `WordLineLayoutManager`'s greedy loop and its
tab stops, and lift `opensThePage`/`reservesItsBand`'s declines where the capability is present. What Word does when
the flow is already past the table (probe `table-floating-page-after` cases 3 and 4) decided whether the obstacle
moves the earlier lines too, which is the fork's restart from the page's first break: **it does** (Word, 2026-10-15).
Case 3, a full-width table at `tblpY` 150pt after seven paragraphs: the paragraph that crosses it keeps its first
line above (137.9) and continues below the table (209.4); case 4, a 40% table, the earlier lines narrowed beside it.
Case 1 (m1's pair) and case 2 (`tblpY` 300pt after two short paragraphs): the anchor's lines fill the gap above the
table (179.0 above a table at 200; ten lines from 145.9 to 270.3 above one at 300) and the next line that would cross
it goes below. The picture probe's case 9 the same for a picture. The fork's r30 (increment 2) re-reads the page
from its start with the band known. docx4j writes each positioned
object at its anchor (a page-anchored picture at its paragraph's head, a frame where its paragraphs were, a table
where it stands), not first in its section, so that restart is needed in general.

**As built (2026-10-15).** On a renderer with `obstacles-in-the-line` (`FopCapabilities`), and in the body only (not
in a header, footer, table cell, footnote or float), `WordLayoutFixups.wrapAround` writes `fox:wrap` (`square` or
`top-and-bottom`), `fox:wrap-sides` (the wrapText: both, left, right, largest) and `fox:wrap-distances` (distT,
distB, distL, distR) on the fixed container of:

- a picture or chart anchored to the page or margin with square, tight, through or top-and-bottom wrap, not behind
  the text (`WordXmlPictureE20.HINT_ANCHOR_SIDES` carries the side);
- a DrawingML or VML text box likewise (its `HINT_TEXTBOX_BESIDE`);
- a page- or margin-anchored table that phase 4 does not lay in the flow (`TableWriter.HINT_TBLP_DIST`): it is now
  positioned at its `tblpY` wherever the flow is, with no hidden band copy and without `opensThePage` /
  `reservesItsBand`'s declines - except where a lower bound on its height runs past the body's foot
  (`fitsBelowItsTop`), since a positioned container does not break across pages (probe `table-floating-tall`: 7
  pages to 5 positioned).

`WordLineLayoutManager` emits, between a paragraph's lines that widow and orphan control keep together, a
`BreakElement` of penalty INFINITE and class `EN_LINE` where the page sequence holds an obstacle
(`PageSequenceLayoutManager.hasObstacles()`, read reflectively): never a page break, but a place the band may start
or end, without which it began a line late where its top fell inside a paragraph's first line (the fork's r32
finding). Its restart variant returns finished for a paragraph with no Knuth paragraphs.

**Frames were left out at first** (they are in since §4.5.2): their hidden band copy stayed. On r33 and r34 a letterhead's seven top-and-bottom
frames on one page were not all taken up (6603's body 86pt above Word's), the renderer's limit of one obstacle at
a time; the fork's r36 lifts it and is the gate for when frames return. (3955's "frame wrapped round itself" on
those gates was a reading artefact: the comparison paired Word's address with our footer, which repeats it.)
Frames as obstacles were gated again on r37 (b249 against b248: 3955 -2, 6603 -2, 5218 failing in the renderer)
and r38 (b251 against its control b250: 3955 -2 and 6603 -2; 5218 fixed by the fork). The fork's r39 (ba77807a7)
fixed the clearance over overlapping bands and added `fox:wrap="below"` (a frame whose text follows it: the band
runs from its anchor to its foot), r40 (7bf13d689) two smaller band fixes; controls b253 (r39) and b258 (r40), 0
movers each. Three docx4j changes were gated with them (§4.5.1); on r40, b259 against b258: 6603 +4 in both corpora
(to 1.0000), **3955 -2**, nothing else, the probes unchanged.

**Gates** (the four corpora and the probes; each candidate against a control of the same renderer with docx4j
HEAD, so the renderer and docx4j are measured apart; register `attempts.md`): r31 control b233 0 movers, candidate
b234 21 movers mostly losses (the band a line late; a full-width object laid as one-word lines; 3003 failing in an
LMiter); r32 control b235 (2189 -2, the fork's foot rule; read and kept), candidate b236 (the probes to Word's
lines; 3475's last page emptied and 8362's page 3 emptied, both renderer defects); r33 control b238 0, candidate
b239 (8362 fixed; 3475 still); r34 control b241 0, candidate b242 (3475 fixed in FOP's FlowLayoutManager restart),
candidate b243 frames out (13 movers, none lost); r35 control b244 0, **candidate b245: 13 movers, none lost** -
picture-page-square 0.7273 to 0.9564 (+63 lines), table-floating-page-after 0.8085 to 0.9504 (+20; m1's second
table at its 200pt), table-floating-page-opener +6, table-floating-anchor 0.8222 to 0.9000; 13544 0.6759 to 0.9815
(+33; but 4 pages against Word's 3: page 2 begins 25pt below Word's), 4621 and 4253 to 1.0, 9919 +4, 13102 +1, 8362
+1, 5075 to Word's 2 pages. Events equal but for one line overflow each in 4253 and 5075. Tests:
`WordLayoutFixupsTest` +5 (an `obstaclesForTest` switch stands in for the capability), export-fo-tests 840/0,
core-tests 1566/0.

#### 4.5.1 Frames on r39/r40 (2026-10-15)

(Superseded by §4.5.2: the probe showed Word's rule is plain top-and-bottom; "below" and its page-half cut
were dropped, and the held changes went in with it.)

- **Frames grouped as Word groups them** - COMMITTED (renderer-independent). Consecutive paragraphs with the same
  page- or margin-anchored `w:framePr` are one frame even where paragraph shading put a block round only some of
  them, and a `w:h` that `w:hRule` auto ignores does not split one (an omitted `w:hRule` beside a `w:h` counts as
  atLeast). 6603's "Hauspost-Code"/"Internal-Code" and "&lt;HPC&gt;", "Our reference" and "&lt;Kurzzeichen HR&gt;",
  "Datum/Date" and "&lt;Systemdatum&gt;" were drawn over one another; now at Word's y (206.3/206.1, 260.0/259.9).
  Gates on the released .6 against b252: b257, and b260 as committed (an omitted `w:hRule` beside a `w:h` read as
  atLeast): 6603 +4 lines in both corpora (0.8710 and 0.8788 to 1.0000), nothing else, events equal but
  one harmless overflow (the grouped exact-height frame, 2.2pt, drawn as Word draws it), the probes byte-identical. Tests: `WordLayoutFixupsTest` +2, export-fo-tests 842/0.
- **Frames as obstacles** - HELD. Frames that keep text off their sides (`notBeside`, `none`) are written
  `fox:wrap="below"` in the page's upper half and `top-and-bottom` in its lower half, others `square`. "below" alone
  (b254) sent 5218's page 2 body past its foot (4 pages to 5, Word 4): its form-row frames (553pt to 698pt) are
  anchored with its heading frames at the page's top, and Word lays the body above them. The page-half cut fits
  6603 (85pt to 276pt, body below the lowest) and 5218; it is a reading of two documents, not a rule of Word's
  measured by a probe.
- **A page-anchored table that ends on its page is placed whole** - HELD with the frames. `fitsBelowItsTop`
  measured against the body's foot, so 6603's footer table (751pt, body foot 771pt, page 841.9pt; Word draws it whole)
  kept a 68pt hidden band copy in the flow, its heading 81pt low; against the page's foot, 314.9pt (Word 302.2pt).
  b255 against b254: 0 movers. Without frames as obstacles the copy offsets the frames' own hidden copies, so the two
  go together.
- **Why held:** 3955 -2. Its one frame is `w:wrap="around"`; with it an obstacle, a 3-line list item at page 1's foot
  is split 2+1 where Word and the control move it whole to page 2 (widows and orphans 1, no keep in the docx or the
  FO; Word leaves the page's last 77pt empty). Not docx4j's edge-only break elements (a trial emitting none splits
  it too); the fork's change set touches none of the managers docx4j copies. The fork offered to compare the item's
  element lists with the stock managers'. The candidate is kept as a patch (the session's
  `frames-r40-candidate.patch`); Jason, 2026-10-15: "Grouping now, rest held".

#### 4.5.2 Frames as Word lays them: probe frame-page-bands (2026-10-15)

Jason reopened frames as obstacles with a probe. **frame-page-bands** (docx4j-layout-fidelity `Corpus`; mode 15, A4,
1in margins; one case a page, the frames' paragraphs straight after the page's title line; Word's golden 2026-10-15
18:08) sets page-anchored frames (x 72pt, w 200pt, h 60pt exact, `notBeside` unless stated) against prose:
1 y 200; 2 y 500; 3 y 110; 4 two, y 150 and y 260 (a 70pt gap); 5 two overlapping (y 150 x 72, y 190 x 300); 6
`hRule` auto, three lines; 7 y 150 anchored after the sixth body paragraph; 8 y 600 after the third; 9 `around`; 10
`none`; 11 `around` on the right (x 427 w 129 y 148, h 91 with no `hRule`, 3955's frame); 12 `vAnchor` margin.

**Word's rule** (read against the body's lines, to 0.3pt):
- `notBeside`: a plain **top-and-bottom** band of the frame's own height. The body runs above the frame, in a gap
  between two frames (case 4: 193pt to 253pt), and below; overlapping frames are their union (case 5); an
  auto-height frame bands its text (case 6); a frame above or below its anchor bands only itself (cases 7, 8).
  The "below" of §4.5.1 (the band from the anchor) and its page-half cut were wrong: half matched 3 cases of
  12, below 4. 6603's "body below the lowest frame" is the same rule: its gaps are less than a line (229.7pt
  to 241.05pt is 11.35pt; the lines are 12pt), and its first empty paragraph (12.649pt) sits in the 14.2pt
  gap above the first frames, which is why "below" set its heading a line low.
- `around` (and auto, tight, through): text beside it (square), case 9.
- `none`: **no band** - the frame lies over the text, which runs on under it (case 10). The hidden band copy on
  the released renderer reserved one; it no longer does.
- A `w:h` with no `w:hRule` is atLeast, as Word takes it: the band is at least that high
  (case 11: the lines beside the frame narrowed down to 254pt). Written as
  `block-progression-dimension.minimum`, which the fork's r42 honours on a positioned container (its viewport
  and its band are the greater of the minimum and the content); FOP 2.11 and the .6 renderer ignore it.

**The fork** (fop/CR-024 §11.15 to §11.18): r41 (3a572c729) fixed the clearance chain - every clearance after
the first on a page was lost in the float part (`PageBreaker.addAreasForFloats`), so 6603's top-and-bottom
bands were laid through; r42 (70329626b) dropped `fox:wrap="below"` and honours the minimum.

**docx4j**: `positionFrame` writes `top-and-bottom` for `notBeside`, `square` for the rest, nothing for `none`;
`height` for exact and `.minimum` for atLeast; `reserveBand` skips `none`; and `fitsBelowItsTop` measures against
the page's foot (§4.5.1). `WordLineLayoutManager` keeps a block's widows and orphans while the float the page
breaker handles is an obstacle's band (`relaxedForFloat`: FOP relaxes them to 1 for a float, so that its edges
can be found at any line; a band's edges are the edge-only elements'; `handlingObstacle()` read from the fork's
PSLM, r43), emits the edge-only penalty within the widows on its changed-elements path too, and `isSoftReturn`
takes the innermost block on an element's position chain, its own position passed by - the first reading wraps
every position in one of its own, so on the re-read after a band's edge the soft return went uncounted.

**Gates** (each candidate against a control on the same renderer; `~/fidelity-cr030/gate-bNNN-bMMM.sh`):
- r41: control b261 against b258 (r40): 6603 +4 x2 only (the grouping, 565895f29); candidate b262 (atLeast as
  `height`): frame-page-bands +32, 3955 -2.
- r42: control b264 0 movers; candidate b265 (`.minimum`): the same.
- r43 (a367207fb: a band's top inside the first line after an edge; widows kept beside an obstacle): control
  b267 0 movers against b264; **candidate b268 against b267: frame-page-bands 0.9304 to 0.9979 (+32), nothing
  else**; 6603's worst line 22.8pt to 0.3pt from Word's in both corpora (its heading 302.25pt, Word
  302.2pt), 3955 and 5218 at Word's lines and pages.
- The released .6: b263 (`height` form) and b266 (`.minimum`) against b260, 0 movers; b269 (with the line
  manager's changes) against b266, 0 movers, the probes unchanged.
- Tests: `WordLayoutFixupsTest` (`aPageAnchoredFrameIsAnObstacle`, `aFrameIsAsHighAsItsHeightRuleSays`,
  `aPageAnchoredTableIntoTheBottomMarginIsPlacedWhole`); export-fo-tests 844/0 (9 skipped).

**Closed:** 3955's -2 (a list item split 2+1 beside its `around` frame's band: the widows relaxed for a float,
and the soft return uncounted on the re-read - both above) and 6603's line in the 11.35pt gap (the fork's r43: a
band's top inside the first line after an edge). 6603's heading is at Word's place: glyph top 302.3pt against
Word's 302.2pt (real-c2; 302.7pt in real's golden), the lines after it within 0.1pt. (A "1.5pt below Word" noted
on the day came from a misread 300.2pt for Word's heading; the golden says 302.2pt. A copy with its empty
paragraphs labelled, `fidelity/frames-6603-labelled/`, run through Word the same evening: every labelled line within
0.2pt of docx4j's - PX15 73.5pt (ours 73.7, in the 14.2pt gap above the first frames), PX17 278.6 (278.7) and PX18
290.5 (290.5) below the lowest frame's foot, the heading 302.2 (302.3), PX20 315.2 (315.1), PX21 327.7 (327.8).)

#### 4.5.3 A bordered paragraph above a band: probes table-floating-page-border-above and -2 (2026-10-16)

Seen in a user's letter (local only, not in the corpora) on the fork's r44: the empty paragraph after a
page-anchored table, with a bottom border 30pt below it (`w:pBdr/w:bottom w:space="30"`), had its line laid in the
14pt gap above the table's top; its padding and rule ran on into the band, the rule drawn across the table, and
everything after it stood 42pt above Word's. Word lays the paragraph below the table.

**The probe** (`Corpus`; mode 15, A4, 1in margins; one case a page; exact 14pt lines; Word's golden 2026-10-16
03:55): a title and four lines end the flow at 142pt; a full-width page-anchored table (`tblpY` 158pt, three rows,
158pt to 198pt) follows; then P, one line (142pt to 156pt, so it fits the gap); then four lines a1 to a4. P has:
1 a bottom border, 1.5pt, `w:space` 30pt; 2 spacing after 30pt; 3 nothing; 4 the border, space 0; 5 the border,
space 2pt; 6 spacing before 30pt; 7 the letter's paragraph (empty, a bookmark, the border with space 30pt); 8
the border with space 30pt on a longer paragraph, the table at 172pt; 9 and 10 cases 1 and 2 with the table at
202pt, where everything fits.

**Word's rule** (baselines, to 0.3pt): a paragraph's bottom border and its `w:space` go with its last line when
the line is fitted above a band. Where the line fits and they do not (cases 1, 5, 7), the line goes below the band
(209.35pt; the table's foot is 198.05pt) and the rule follows it (242.0pt in cases 1 and 7, 213.9pt in case 5);
where they fit, both stay above (case 4: rule at 156.05pt; case 9: rule at 186.05pt, a1 between it and the table).
Spacing after does not count (case 2: P above, a1 at the table's foot, as in case 3; case 10: a1 30pt below P,
above the table at 202pt). Spacing before does (case 6: P below the table, 30pt below its foot). Case 8 wrapped to
three lines: lines 1 and 2 above the table, line 3 below with the rule after it (255.9pt), the split of §4.5's
case 3.

**The second probe** (`table-floating-page-border-above-2`, Word's golden 2026-10-16 04:51; the same page, P's lines
filling the gap) answered what the first left open:
- **The border's width counts.** One line with a 3pt border and space 0 (156 + 3 = 159pt) goes below the table, and
  so does one with a 1.5pt border and space 1pt (158.44pt); a 0.5pt border with space 1pt (157.5pt) stays above,
  its rule at 157.0pt. (The first probe's case 5, 156 + 2 = 158pt, needed the width to move.)
- **The last line moves alone.** Two lines in a 30pt gap (the table at 172pt), border space 30pt: the first stays
  above, the second goes below the table with the rule after it (255.9pt); three lines in a 44pt gap (186pt): two
  above, one below (rule 270.1pt). Widow control on changes nothing (cases 5 and 8: one line each side of the
  band), so it governs page breaks, not a band's edges. The two lines without the border stay above.

So the test is the last line's: its bottom, plus the paragraph's bottom border space and width, against the band's
top. Spacing after is not part of it.

**docx4j on r45** (Word's re-save rendered on the gate-b268 jars): seven cases at Word's lines, within 0.25pt.
Cases 1, 5 and 7 lay P's line above the table (153.3pt) with the padding and the rule run on into the band (the rule
at 186.0pt in cases 1 and 7, across the table; at 158.0pt in case 5, on its top edge), and a1 at the table's foot:
45.6pt above Word's in cases 1 and 7, 17.5pt in case 5. The FO is right (`padding-bottom` and `border-bottom` on P's
block); the fit is the renderer's, which measures the last line against the band without the block's after-padding
and border that end with it. On the second probe r45 lays every line above the table: cases 3 and 6 at Word's
lines, the rest 16.6pt (one line) to 45.7pt (the last line and its border space) above Word's at a1. Handed to the
fork (fop/CR-024) on 2026-10-16 with both probes' FO, for 2.11-docx4j.7 (Jason's call, the same day); nothing to
change in docx4j.

**The fork's r46** (2adfbfc2c on 2.11-docx4j.7, CR-024 §11.21): the band-top test adds the after border and padding
the block closes with to its last line's text bottom (space-after not), and the edge falls before that line. Gate
b273 on r46 with the gate-b268 jars against b271 (r45; the probes against b272, r45 with the harness that knows
probe -2, 0 movers against b271): the four corpora 0 movers, events equal; table-floating-page-border-above 0.9876
to 1.0000 (+2) and -2 0.9556 to 1.0000 (+6), nothing else; all 18 cases at Word's lines and rules within 0.25pt.
The letter: the 42pt offset gone, its rule at 307.7pt (Word 308.3pt), the body within 0.8pt.

#### 4.5.4 Paragraph-anchored pictures with text on both sides, on the fork's line segments (2026-11-11)

Jason, 2026-11-11: "docx4j should write paragraph-anchored pictures with text on both sides as obstacles for the
fork's new layout". The fork's CR-024 phase B (capability `line-segments`, the 35th, merged to 2.12-docx4j.2) lays a
line in segments either side of an obstacle, as Word does. Word's rules for it were read on docx4j-cc's probes
fb10 to fb40 (docx4j `CR-080-notes/bothsides-findings.md`; Enterprise CR-001 §6.6 item 10).

**As built.** On a renderer with `line-segments` (`FopCapabilities.LINE_SEGMENTS`, with `obstacles-in-the-line`),
`WordLayoutFixups.anchorImage` writes a picture as an obstacle, not a side float, when it:
- is anchored in its paragraph (`wp:anchor`),
- has `wp:wrapSquare` (a new hint, `docx4j-anchor-wrap`, from `WordXmlPictureE20`; not tight or through),
- wraps text on both sides (`bothSides`, or no wrapText),
- and stands in the body's flow, not in a list item.

The picture goes in a positioned container at its paragraph, with `fox:wrap="square"`, `fox:wrap-sides="both"` and
its distances, as §4.5's page-anchored objects are. Elsewhere it stays a side float.
- **wrapTight is left out.** As obstacles, 8371's seven behind-text wrapTight pictures lost 516 lines (b432's first
  run).
- **A list item's picture stays a float.** The fork's item 69: where no legal break precedes the item, the body
  would start a line below its label.

**Probes** (in segments, line by line against Word): fb10 342/372 (as floats 105/418), fb20 976/976 (574/980), fb30
91/91 (61/99), fb40 247/296 (92/313).

**Gates.** b431/b432 on r74 found five renderer faults; the fork fixed them in r75 to r78:
- an obstacle in a list item crashed;
- an obstacle crossing the page's foot let the lines beside it run past the foot;
- a later paragraph's obstacle was drawn displaced;
- a band was lost where a side float came first on the page;
- blank lines beside a band reported overflow.

The record is gates b433 to b441 (Enterprise register). On r78:
- **Control b440** against b431: 5075 +1 toward Word, every event count equal.
- **Candidate b441** against b440: chart-box-floating +11 (to 1.0000), image-anchored +7 (0.9545), 2823 +2. No line
  is lost; 719's and 11256's linebig events fall.

Open, in the fork: a long word that starts the first line beside a band isn't sent below it (CR-024 §13.9 item 7;
fb40's G2). Closed the same day: the fork's r80, gates b444/b445, fb40's G2 at Word's.

**A paragraph that starts with a tab or an inline picture beside a narrow gap** (2026-11-11; Jason: "measure what
Word does with a paragraph that starts with a tab or an inline picture beside a too-narrow gap", "build docx4j's half
of the leading-tab fix", "commit it").
- **Word** (round fop-cr024-bothsides-r4, `CR-080-notes/bothsides-findings.md` §6):
  - a leading tab, its line starting in a segment, goes to the next stop counted from the margin, the stops under the
    object skipped;
  - a leading picture is set as a word.
- **docx4j's half.** docx4j writes a leading tab to a left or default stop as a leader of fixed length, from the
  paragraph's start, and that length is wrong when the line starts past the object.
  - On the fork's 36th capability, `fixed-tab-beside-obstacle`, `XsltFOFunctions.tabToFO` marks that leader
    `docx4j:tab="fixed"`, keeping its length, and its block gets the tab stops.
  - The renderer measures it from the margin only on a line beside an obstacle; elsewhere the length stands.
  - Without the capability nothing is marked: a renderer without it takes any mark for a tab it lays out.
  - `WordLayoutFixups.tabsAfterCheckBoxes` keeps a tab after a check box a laid-out tab.
  - Test: `LeadingTabMarkTest`.
- **The fork's half** is r81 (fop CR-024 §13.10), merged to 2.12-docx4j.2 at 66905a8d2.
- **Gates:**
  - b446 (on r80, without the capability) against b445: 0 movers, nothing marked;
  - b447 and b448 on r81 against b444 and b446: 0 movers, with 2,703 leading tabs marked in the corpora;
  - fb50: all 18 cases within 0.3pt of Word's.

### 4.6 Phase 6, page-anchored tables split and chained (2026-12-10)

**What prompted it.** CR-098's join leaves floating tables whole, because splitting them as Word does at inserted
rows (rule R3 at row level) cost ec4df76243 69 lines. Its parts, each with the same `w:tblpPr`, were drawn at one
position on one page. Word puts each part on its own anchor's page and lets the tall one run on. Jason asked for the
splits after the fixed-grid rule ("then "Floating tables: docx4j never splits them yet"", 2026-12-10). A split only
pays once page-anchored tables are placed as Word places them, and that placement is this CR's. The register's ndb
findings put about 250 lines on it (ec4df76243, 29379c07bf, 61e3967518, e1047ee31c).

**Measured: bridge round gold-w21** (10 December 2026; probes float-page-*, docx4j 24333a3f6; controls
glyph-identical). Page-anchored tables, centred in the margins, with text before and after:
- **(a) A table that fits below its `tblpY` goes on its anchor's page at its position, even above the point the flow
  has reached, and that page's text wraps below it.** above-flow (25 paragraphs, then a 5-row table at 72pt): the
  table at y 76 on page 1, "Before 1" moved from 75 to 205. docx4j (phase 5's obstacle on the fork) painted the
  table over the text. Read under step 2, below: only the page's first line is left under it.
- **(b) A table that doesn't fit below its `tblpY` goes to the next page at its position and runs on.** The text
  before it stays on its page, and the text after follows the table's end. above-flow-tall (60 rows at 72pt): Word
  page 2 y 76 to page 4, 4 pages; docx4j in the flow from page 1 y 421, 3 pages. chain4-apart: the 60-row third
  table at 114pt starts page 2 at 117 (docx4j stacked it under the first on page 1), and the fourth lands on page 4
  at its position, over the third's tail.
- **Tables at one position overlap:** chain2-apart's second over its first, in Word as in docx4j. chain2-same joins.
- **The split itself was not elicited.** Word's re-saves of split-text and split-page drop the hand-built
  `w:tblPrChange` (one autofit table, rows tracked), as in gold-w19b. Only compare output (with `w:tblGridChange` and
  `w:trPrChange`) splits. The bridge's compare script needs Jason at the VM for this CR.

**The plan** (D6, Jason 2026-12-10: "sounds good"): step 1, rule (b) in docx4j; stop before step 2.
1. Rule (b): built (below).
2. Rule (a): the table as a page-top float (`fo:float float="before"`), the offset as space within it, so that the
   page's earlier text flows below it. First an experiment on the renderer's before-floats; possibly the fork.
   Superseded by the reading below: the obstacle already does it, but for one line, which is the fork's.
3. Floating splits in TouchingTables, gated on ndb's originals, or measured first by a compare round.

**As built, step 1 (2026-12-10, `WordLayoutFixups.tallToTheNextPage`).** A full-width page- or margin-anchored table
that doesn't fit below its `tblpY` on any page (`fitsBelowItsTop`: a lower bound on its height runs past the page's
foot), that doesn't open its page, and that phase 4 doesn't take, is laid in the flow from the next page. A spacer
of `tblpY` less the body's top carries `break-before="page"`, then the table. The gap stays empty, as Word leaves it:
the following text isn't laid in it, unlike an opener's. Before this, `reservesItsBand` declined such a table
anchored in the upper half, so it stayed in the flow where it stood. A narrow table and a `tblpYSpec` frame are not
this rule's. `docx4j.convert.out.fo.tables.tallToNextPage=false` keeps it where it stands.

**Only where the flow has surely passed the table's position on its page** (`flowSurelyPast`):
- **Why:** where the flow hasn't reached it, Word draws the table at its position on the anchor's page and splits it
  from there (probe table-floating-tall: a page break, one paragraph, a 40-row table at 360pt; Word's 7 pages, 8
  with the table moved).
- **At or above the body's top:** the flow has always passed it. Any content before the table on its page has, and
  with none the page break costs nothing.
- **Below the body's top:** the content back to where its page surely starts (a page break or the flow's start)
  must take more than the gap at the least (a line a paragraph) and, by a generous estimate (its text at 0.6em a
  character), under 80% of a page. Otherwise the table stays where it stands. A lower bound alone isn't enough:
  ndb 61e3967518 (cc4c55c6f1) has a page of text whose last, empty paragraph spills onto the next page. There the
  flow is above the table's 77pt and Word draws the table, but the bound said the flow was past it: an empty page.

**Gates (r7910, each against x656 = 663acef4a):**
- **x657** (unconditional): corpora 0 movers. The probes: table-floating-tall 7 pages to 8. ndb 29379c07bf
  0.7075 to 0.7453, 61e3967518 to Word's page count.
- **x658** (with a lower bound): table-floating-tall back to 7, 0 movers. ndb originals: another 61e3967518 3
  pages to 4.
- **x659** (with the estimate as well, as committed): the four corpora and the probes 0 movers, events equal. ndb:
  29379c07bf 0.7075 to 0.7453 in both the re-saves and the originals, no regressions. 61e3967518's page gain is
  given up, since its flow is past a page's worth.
- **gold-w21's renders:** above-flow-tall and chain4-apart now match Word's pages and positions to 1pt (Word's 4
  pages, where docx4j had 3).

`FloatingTablePositionTest` +5, both pathways: the move and its spacer, a short table left alone, the flow not yet
at the table's position (table-floating-tall's shape), a table at the body's top, and the switch.

**Step 2 read (2026-12-10; Jason: "proceed with step 2").** The obstacle phase 5 writes already sends the page's
earlier lines below the band, as Word does: above-flow's P02 to P25 are at Word's lines (205 on). Only the page's
first line, P01, stays at 75 under the table. Variants of the probe on r128 (class set fs26, docx4j 7cc1faefb; repro
`~/fidelity-cr030/repro/r128-pagetop-band/`) put the fault in the fork's restart (fop/CR-024 §11.2):
- **The band covers the page's top where the page begins an element list** (page 1, or after a forced break): no
  edge is made before the first line. The same band on a page begun at a natural break, mid-list, is right.
- **The band's top falls within the page's first line** (73pt, 80pt), at either kind of start: the page's own start
  is never the edge, so the line that crosses the top is laid before the band. A band at that line's foot (86pt) is
  right.

So rule (a) needs nothing from docx4j: no page-top float, no spacer. It is Enterprise CR-001 §6.6 item 113, handed
to the fork session on 2026-12-10. The gate: its drop against x659 (r128, docx4j HEAD), with above-flow and
above-flow-two and the nine variants. above-flow-two (two tables at one position) shows the same single line.

**Step 2 gated (2026-12-10).** The fork built it as fop/CR-081 (Jason's word in the fork session). Drop r130 met the
target (above-flow and above-flow-two at Word's lines, the variants' first line below the band) but was held at x660 on
two ndb regressions, both fork-side. Drop r131 (c4726f232) passed at x661 against x659: the four corpora and the
probes unchanged, ndb up in five documents and down in none, gold-w21's two at Word's lines (Enterprise attempts.md,
2026-12-10). docx4j is unchanged; step 2 is done once the fork's merge is in a released renderer. Step 3 (floating
splits) waits for Jason.

**Step 3 diagnosed, and its prerequisite fixed (2026-12-11).** Jason: "do step (c)", then "yes" to gating the fix and
probing Word's split (gold-w24).
- **The chain:** ec4df76243's compare left one page-anchored table (tblpY 114pt) whose rows are kept and inserted by
  turns. Word's re-save writes four tables at that position (R3 at row level, CR-098).
  - **Word:** parts 1 and 2 overlap on page 1, with the text below them. Part 3 starts page 2 and runs onto page 3.
    Part 4 lands on page 3 over part 3's tail. 8 pages.
  - **docx4j, even on Word's own re-save:** all four parts on one page, 7 pages.
- **The cause:** rule (b) never fired for part 3. `fitsBelowItsTop` read a lower bound that counts a line for each
  paragraph of a cell, and skips list items and paragraph spacing. So part 3 measured 392pt and "fit" the 498pt below
  its position, where Word's part 3 is about 610pt.
- **The fix:** `WordLayoutFixups.tableContentAtLeastPt` replaces that bound, for `fitsBelowItsTop` only. It counts:
  - each paragraph's lines as its words fill the cell (`filledLines`, 2% wide);
  - list items at their indent;
  - the spaces between paragraphs;
  - cells at their real columns (`cellMeasures`, which knows vertical merges);
  - a merged cell's content against the rows it spans together.

  The table's other tests keep the old bound.
- **Gates on r7910, against x664:**
  - x665: the bound everywhere. It cost real2's 6705 its second float (the old "beside an earlier float" test, set on
    the old bound).
  - x666: the bound in `fitsBelowItsTop` only. A cell measured in the wrong column beside a vertical merge cost 8362 a
    line (a 1.7pt sliver, every word a line).
  - **x667 (kept):**
    - the four corpora and the probes unchanged, events equal, gold-w21's eight renders identical;
    - ndb up only: ec4df76243's re-save +80 (162 to 242 of 266, 8 pages, page parity 0.14 to 0.91), 29379c07bf's
      bd382 and deff0 +20 and +6 (both sets), e1047ee31c's original +12.
  - **Two page-count effects, no lines lost:** e1047ee31c's original (7 pages, Word 6) and 29379c07bf's 2773a (page
    parity 0.66 to 0.37). In both, a table the old bound wrongly called fitting is now found too tall, and rule (b)
    declines it:
    - 2773a: the walk back meets a list it doesn't estimate;
    - e1047ee31c: the text before it is estimated at 80% of a page.

    So the table stays in the flow, where Word starts it on the next page at its position. Rule (b)'s guards are the
    next thing to look at.
- **Still open:** the split itself. The touching-tables pre-pass still leaves floating tables whole. It waits for
  gold-w24 (which markup makes Word split on open; where it places the parts) and Jason's word.

**gold-w24 read (2026-12-11).** 13 probes, `float-split-*` (docx4j-layout-fidelity `Corpus.floatSplitProbe`). Word
16.0.20326.20440, controls identical to gold-w21's. Read against docx4j e941a74c4 on fork r131, on r7910 (`~/w24-read`,
reader `~/maturity/w24read.py`). Each probe: ten paragraphs, one floating table of seven rows kept and inserted by turns
(K I K K K I I, page-anchored at `tblpY` 114pt unless stated), then ten paragraphs. Register:
floating-table-offset-and-sides, Enterprise b0945b7.
- **When Word splits on open.**
  - **The trigger:** the compare's markup splits on open: no `w:tblLayout`, a `w:tblPrChange` whose old layout is
    fixed, and any two of `w:tblGridChange`, the kept rows' `w:trPrChange` and their cells' `w:tcPrChange`.
  - **What Word writes:** four tables at the same position, the kept parts fixed with their tracked changes, the
    inserted parts with neither. Text-anchored and non-floating tables split the same way.
  - **The `w:tblPrChange` alone** (gold-w21's form): Word drops it and keeps one table. Whether one of the three other
    changes is enough is not shown.
- **Page-anchored parts are placed already.** On Word's re-saves, already split, docx4j matches Word line for line:
  - short parts overlap at the position, with the text below them;
  - a tall part starts the next page at its position and runs on;
  - the next part lands at its position on the following page, over the tall part's tail;
  - parts at 360pt that the flow hasn't reached.

  One residue: the tall part's row continuing on its second page carries one 25pt line more in Word.
- **Text-anchored parts overlap in Word,** at their position. docx4j stacks them one below another, on the re-save
  too.
- **On the probes as written,** docx4j stacks the one unsplit table (the text after it at 585, Word's at 379).

**Step 3, as ordered** (Jason, about 07:45 AEDT 2026-12-11, in the portfolio session: "build step 3. /clear first?"; the
scope as the portfolio put it to him from this reading):
1. **The split on open, for floating tables.** `TouchingTables` (CR-098's pre-pass) splits floating tables at the
   rows where kept and inserted change, as Word does. Each part keeps the table's `w:tblpPr`; rules (a) and (b) then
   place the parts.
2. **R3 at row level tightened:** a `w:tblPrChange` alone no longer splits, nor writes the old layout in. Word drops
   it. Check against ndb's 872 re-saves, where `rowrule.py` matched every table count, and count how many of the
   three changes each split table carries before choosing between "any one" and "any two".
3. **Touching text-anchored parts at one position overlap,** as Word draws them, rather than stacking.
4. **Gate** on r7910 against x667 (fs35, e941a74c4). The corpora are re-saves, so expect no movers there. ndb's
   originals (o-runs) should move toward their re-saves (n-runs). gold-w24 is rendered too: the probes as written
   should come out as Word's re-saves do.

**Step 3, as built (2026-12-11).**
- **The split on open** (`TouchingTables`, docx4j-core):
  - `layoutParts` splits floating tables too, each part keeping the table's `w:tblpPr`.
  - `dropsLoneChange` drops a `w:tblPrChange` whose old layout is fixed, where the table states none and carries
    fewer than two of the grid's, rows' and cells' tracked changes. Word drops it on open: gold-w24's tblpr-only. One of
    the three alone is unmeasured, and ndb's 45 compare-shaped tables all carry at least the grid's and the cells'.
- **Each part re-gridded from its cells** (`regridFromCells`), as Word's re-save writes it:
  - the grid is its rows' cell boundaries, each cell spans what it covers, and the rows' before and after slots go;
  - only where every row of the table, before the split, has cells that fill its width (`cellsFillWidth`).
  - **Why:**
    - ec4df76243: the compare's merged grid with stale `w:gridAfter` slots made the parts' cells narrower than
      Word's;
    - aeb0ace263: rows of 10116 and 10951 in a 10116 table, where Word's re-save keeps a merged grid for
      `FixedTableGrids` to resolve.
- **Touching text-anchored parts overlap** (`WordLayoutFixups.markTouchingTextAnchored` and
  `overlapTouchingTextAnchored`, keyed by a new hint `HINT_TBLP_TEXT` from `TableWriter`):
  - a run of them at one position, left in the flow: the tallest stays, and the others go into a zero-height wrapper
    at its top;
  - not where one was floated, nor where one but the tallest might cross a page's foot.
- **Gates on r7910, against x667:**
  - x668 (split and lone change): ec4df76243 -11 on the merged grid.
  - x669 (with the re-grid everywhere): aeb0ace263 -91.
  - **x670, as committed:**
    - the four corpora, the probes and ndb's re-saves unchanged; events equal; gold-w21's renders identical;
    - ndb's originals up only: ec4df76243 +73 (169 to 242, 10 to Word's 8 pages, page parity 0.07 to 0.91, now as
      Word's own re-save renders), e1047ee31c +5 (to Word's 6 pages).
  - **gold-w24's probes as written:** all at Word's lines, within a point, the overlaps and the chains included. Left:
    the tall part's continuation, one 25pt line short on its second page, as on Word's re-saves.
- **Tests:** `TouchingTablesTest` 40 (`floatingSplits`, `loneChangeDropped`, `twoOfThreeSplit`,
  `splitPartsRegriddedFromCells`; the older fixtures now carry the compare's grid and cell changes, as ndb's do),
  `FloatingTablePositionTest` 73 (`touchingTextAnchoredOverlap`); core-tests 3495 and export-fo-tests 1294, no
  failures.
- **Still open from phase 6:** rule (b)'s guards (29379c07bf's 2773a, a list on the walk back; e1047ee31c had the 80%
  guard, now moot at Word's pages); the tall part's 25pt.

**The two leftovers (2026-12-11; Jason: "continue with the 2 left overs").**
- **The tall part's 25pt is a row-split rule, now Word's.** Bridge round gold-w25 settled it: 12 probes, `row-split-space-*`
  (`Corpus.rowSplitSpaceProbe`).
  - **The probes:** 30 paragraphs of exact 15pt lines with 10pt after, in a cell or, as controls, in the body. A
    spacer sets line 25's box 1, 4, 7, 9.5, 10.5 or 13pt above the page's foot.
  - **Word, in a cell (modes 15 and 14):** moves line 25 to the next page at 1 to 9.5pt and keeps it at 10.5 and
    13pt. So at a row split Word counts the space after of the last paragraph it keeps, as it does at the cell's own
    foot.
  - **Word, in the body:** keeps line 25 at every distance.
  - **The fix:** `WordLayoutFixups.retainSpaceAfterAtRowSplits`. Every paragraph in a cell's own flow keeps its space
    after at a break (`space-after.conditionality="retain"`). FOP had discarded it, and fitted the line. Between two
    paragraphs, where nothing breaks, it changes nothing.
  - **The gates, against x670:**
    - x672 reached paragraphs inside a cell's block-containers too, rotated text and text boxes. There a kept space
      after only overflowed its container, so events rose (block-container overflow +2 to +15 a corpus).
    - **x673, as committed:**
      - events equal, probes unchanged;
      - corpora up in 7 documents (15_en-AU 13102 +11 in real3 and +14 in real-c2, 9888 +5, 7639 +2, 5852 to 1.0,
        4991, 7147 +1) and page parity up in 3 (3737 to 1.0);
      - ndb up 1d5505e889 +5 and 950124ddf0 +1 in both sets, d212c7eab7 to 1.0, aeb0ace263's re-save +2 (page
        parity 0.70 to 0.91).
  - **One line down in three documents,** each where docx4j had already drifted from Word: 4025 is 35 pages to
    Word's 33, and on the page that changed it is two rows behind Word either way. Also 12d245d664's re-save and
    aeb0ace263's original.
  - gold-w24's tall parts now continue as Word's do, and gold-w25's twelve probes split as Word splits them.
- **Rule (b)'s guard: partly.**
  - `flowSurelyPast` now estimates a list on its walk back, as the flow's paragraphs. Gate x671 against x670: nothing
    moved anywhere.
  - **29379c07bf's 2773a is out of a static rule's reach.** The text before its table fills its first page (Word's
    holds 33 lines to 772pt, docx4j's 32), so whether the table's page is the second or the third depends on whether
    that text spills, which only layout knows. Word's spills, and the table starts page 3.
  - **A fix needs layout's answer:** a renderer feature ("at this position on this page, if the flow has not passed
    it, else at it on the next"), or a second pass. Left open.

**Rule (b)'s census (2026-12-11; Jason: "ask fable for its recommendation regarding the rile (b) work", then "do the
census").**
- **Fable's recommendation:**
  - count first, and record a known limit if the population is small;
  - pin Word's threshold with a bridge round before building anything;
  - only then, if justified, a fork feature that places a block at a page position (on this page if the flow hasn't
    passed it, else on the next). It would replace `flowSurelyPast` and the 80% guard, but not the height bound;
  - not a second layout pass: a new pre-pass, three layouts for NUMPAGES documents, and iteration where tables follow
    one another.
- **The census:** an uncommitted instrumented build on r7910 (x674: fs42 with each page- or margin-anchored table's
  decision logged; layout unchanged, every scoreboard equal to x673's).
  - **The four corpora:** page-anchored tables in 15 documents. All fit below their position or open their page, so
    rule (b) never meets a table too tall for its page.
  - **The probes:** one decline, table-floating-tall, rightly: the flow hasn't reached it.
  - **ndb, re-saves and originals alike:**
    - fired in 4 documents: 29379c07bf's deff0 and 342f3, 61e3967518's 342f3, ec4df76243;
    - declined by the 80% guard in 4: 29379c07bf's 2773a and bd382, 61e3967518's 2773a and 52038. All are compare
      redlines of two base documents.
- **The counterfactual,** those four scored with the guard off:
  - the guard is wrong in three: 29379c07bf 2773a (3 to Word's 4 pages, page parity 0.36 to 0.68), bd382 (3 to 4,
    0.60 to 0.69), 61e3967518 52038 (3 to 4, 0.20 to 0.76);
  - right in one: 61e3967518 2773a (Word 3 pages; off, 4, page parity 0.98 to 0.24), the spill it was made for;
  - matched lines move by 0 to 2.
- **So:** the uncertainty touches 4 of about 1,300 documents, all ndb compare output, and costs page parity, not
  lines. The same base document spills one way against one compare and the other way against another, so no static
  threshold separates them. Kept as a known limit, the guard as it is.
- **If it is to be fixed,** the fork feature is the route (Fable). It wants Word's threshold pinned first: a round
  stepping a full page of text plus spilled empty paragraphs before a tall table and a short one.

**Phase 6 closed (2026-12-11, 09:47 AEDT; Jason: "close CR-032 phase 6 with this as a known limit").** Rule (b)'s 80%
guard stays as it is, a known limit: where a full page of text before a tall page-anchored table may or may not spill
onto the next page, docx4j keeps the table in the flow rather than guess. 4 ndb compare redlines meet it (page parity,
not lines). The fork feature above is the way to lift it, if it is ever wanted.

## 5. Gates and acceptance

Every phase is a batch item, gated as the fidelity work is: the four corpora and the probes on
the resaved-nofields basis against the current baseline (b180 at the time of writing), read with
`tools/movers.py`, the attempt recorded in the Enterprise register whichever way it goes. The
export-fo and export-fo-tests suites (`FloatingTablePositionTest` grows a case per rule).

Acceptance for the CR: the 13 ledger9 documents at Word's page count or nearer it, none of the
other floating-table documents down, `table-floating` and the nine probes at 1.0 on the fork where
the rules reach (both-sides wrap excepted until the fork has it), and the Apache FOP output unchanged
except where phase 1 applies.

## 6. Out of scope, and the neighbours

- Anchored pictures and text boxes left in the flow (13232, 14236, 10747 of the 13) are the same
  mechanism with their own rules (§9.1, §9.2, the register's `anchor-at-page-foot` and
  `textbox-wide-no-text-beside`); the wide text box's band (`textbox-wide-no-text-beside`) is now a separate question, since
  `float-band` is withdrawn (§4.2).
- Text on both sides of an object (§6.6 item 10) and wrap around a page-positioned object (11):
  the line-manager project, not this CR.

## 7. Decisions for Jason

1. **D1**: go ahead with phase 0's eight probes (one Word run). **DECIDED yes (Jason, 2026-10-08).**
2. **D2**: whether the fork takes the two hooks of §4.2 (a fop CR by the fork session). Without
   it, the CR ends at phase 1's estimate. **DECIDED yes (Jason, 2026-10-08)**; the fork session
   briefed with §4.2 the same day.
3. **D3**: the 60% rule's fate on Apache FOP once phase 2 lands (keep, as the fallback).
   **DECIDED keep (Jason, 2026-10-08).**
4. **D4**: phase 4 (the probes, and openers in the flow). **DECIDED yes (Jason, 2026-10-15).**
5. **D5**: phase 5's route: fop/CR-024 phase A (started by Jason 2026-10-15), rather than `fox:page-y` or a
   docx4j pre-pass (§4.5).
6. **D6**: phase 6 (§4.6): rule (b) in docx4j first, then rule (a) and the floating splits. **DECIDED as planned
   (Jason, 2026-12-10: "sounds good"); step 1 now, stop before step 2.**

## 8. Risks

- The empties-above-the-table rule of phase 1 moves paragraphs in the FO; a wrong line pitch puts an
  empty line on the wrong side of the table (one line). Gated; phase 2's offset makes it exact.
- Lowering the 60% rule to "no room beside" floats 60-99% tables for the first time (about 20 of
  208 in the corpora); FOP's narrowed lines beside a wide float are measured sound (ipd > 0), but the
  edge cases (a float ending inside a table, item 45) are the fork's `side-float-edges`, so the rule is
  gated on that capability.
- The reserveBand change for 1616 touches cover pages, where a hidden copy cost pages before.

## 9. Hand-offs

None to the ports: layout is docx4j's alone. The fork session gets §4.2 as the brief for its CR
when D2 is taken. The rules document (§6.8, §10) is rewritten as each phase lands.
