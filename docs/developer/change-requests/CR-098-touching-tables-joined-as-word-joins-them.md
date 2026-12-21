# CR-098: touching tables joined as Word joins them

Status: DONE 2026-12-10, all phases (§6). Floating tables split since 2026-12-11 (CR-032 phase 6 step 3, §4.1). An indented B's
narrowed columns are resolved since 663acef4a (FixedTableGrids, §4.1). docx4j-markdown's importer no longer writes
touching tables (§4.3).

ACCEPTED 2026-12-09 (Jason: "CR-098 decisions as recommended"): D1 (a) a conversion pre-pass on a copy, a
public utility later if asked; D2 (a) PDF via FO and HTML; D3 (b) a property, `docx4j.convert.out.joinTouchingTables`,
default true; D4 (a) phase 0's Word round first. Phase 0 (§6) DONE 2026-12-09: the census (§2.1) and the gold-w19
round (§2.2) give rule R3, which agrees with all 122 census pairs and all 30 probes. Phase 1 DONE 2026-12-09 (Jason:
"do phase 1 and gold-w19b"): the pre-pass TouchingTables for PDF (§4.1), R3 at row level (§2.3), gold-w19b (§2.4);
gated on ndb's 45 originals (+10 lines). Phase 2 DONE 2026-12-10 (Jason: "yes start phase 2"): the same pre-pass
for HTML, both writers (§4.2). Phase 3 DONE 2026-12-10 (Jason: "do phase 3"): the hand-off to core-ts and the
Python port, both acknowledged (§4.3). Drafted on Jason's word: asked "Touching tables:
should I open a docx4j change request to join them as Word does?", he answered "yes to both" (the other was the
gold-w13 round).

## 1. Background

A table followed at once by another, with no paragraph between (`</w:tbl><w:tbl>` in a body, a cell, a header or a
note), is a pair of touching tables. Word never writes one in the ordinary way of editing, but documents arrive with
them: from compare, from other producers, and from merges of documents.

ndb 5fbd8a7228's legislation history (bridge rounds gold-w10 and gold-w11, Word 16.0.20326.20440, 9 December 2026;
the Enterprise register's `documents/5fbd8a7228.md`) is 16 touching tables, 32 rows. Only the first holds the
`w:tblHeader` row: a 16-column, 100%-wide table holding the header row alone, then 5-column fixed tables of rows.

**What Word does with them:**
- **It joins them into one table.** Its re-save writes one `w:tbl` of the 32 rows. Word draws the original and its
  re-save glyph for glyph alike (the legislation history cut out: 34 pages each).
- **It repeats the first table's header row** over the joined rows on every page.
- **It lays the joined rows on one grid** with every table's column boundaries. Where the tables' boundaries differ
  by a few points, the joined grid has sliver columns (5.6 to 10pt here): cells spanning them wrap their words letter
  by letter, and the rows grow tall.

**What docx4j does:** it lays each `w:tbl` out by itself.
- The legislation history cut: 4 pages, against Word's 34.
- Its first 7 rows (two touching tables): 1 page, against Word's 9.
- Rendered on r7910 as the fidelity gate renders: the fork renderer on fs15, vm-common faces.

**What the joined grid decides there** (gold-w13): the header row, wrapping letter by letter in the sliver columns, is
about 565pt tall. The section's body is 510pt (A4, margins 119.05 and 212.6). Taller than the page, it goes whole to a
fresh page and runs past the bottom margin, Word's mode-14 rule for a kept row taller than the page (gold-w7; the fork's
kept-row-overflow). So Endnote 3's heading stands alone on the page before. Put on the rows' own 5 columns, with no
slivers, the header follows the heading. **So this document's lone heading, its largest miss, turns on drawing the
joined grid's slivers as Word does.**

**Why the fidelity score never showed it:** the harness renders Word's re-saves, and there these tables are one
already (Word's re-save of 5fbd8a7228: 129 pages from docx4j against Word's 132). The gap is in documents converted
as they are, which is how docx4j's users convert them.

## 2. Population and the open rule

Measured 2026-12-09 over ndb's 872 documents:
- **45 documents (5%) have touching tables, 122 joins.**
- **Word's re-saves of the same 45 still have 98.** 5fbd8a7228 goes from 41 to 9; 1edf67e1e5 keeps its 8; e1047ee31c
  goes from 5 to 8, so a re-save can also write touching tables that the original didn't have (read in §2.1: Word
  splits a table where its rows' tracked table properties differ).

So **Word joins some touching tables and not others**, and its rule is not known. Candidates to measure:
- the tables' properties: style, width and its type, alignment, indentation, `tblLayout`, borders, `tblLook`,
  `bidiVisual`;
- floating tables (`w:tblpPr`);
- what lies between: nothing at all, or a bookmark, a `w:sdt` or a deleted paragraph mark;
- where they are: the body, a cell, a header or a note;
- the grid: identical, or differing column boundaries.

Whatever the rule, Word's re-save records the outcome. That gives phase 0 a cheap check: a re-save's table count says
which pairs Word joined, without reading a PDF.

### 2.1 Measured: the census (phase 0, 2026-12-09)

**Method.** Every pair of `w:tbl` siblings with nothing between them, in every story of ndb's 872 originals, read
against the same document's Word re-save (`resaved-nofields`, Word 16.0.20326.20318, markup inline). A pair is
**joined** when A's last rows and B's first rows are consecutive rows of one re-save table, and **apart** when A's
rows end one re-save table and B's start the next.

**What the census found.**
- **The 122 pairs are in 45 documents.** All 122 are in the main document: 120 at the top level, 2 in table cells.
  None has a bookmark or other markup between its tables.
- **Word joined 50 pairs and kept 72 apart.** The 50 joined pairs are in 5 documents: 5fbd8a7228 (41), aeb0ace263
  (5), ed54f530fd (2) and two redlines of 60dfd517a9 (1 each). The 72 pairs kept apart are in 40 documents.
- **Every pair Word kept apart differs in one of five ways** (each pair counted under the first that applies):

| What differs | Pairs kept apart | Pairs joined |
|---|---|---|
| `tblStyle` | 46 | 0 |
| one or both tables float (`w:tblpPr`) | 14 | 0 |
| no float now, but one floated before a tracked change (`w:tblPrChange` holds a `w:tblpPr`) | 5 | 0 |
| `tblLook` (ee5340ce7b; both tables TableGrid) | 3 | 0 |
| tracked rows: inserted rows beside deleted ones (`w:trPr/w:ins`, `w:del`) | 4 | 8 |
| none of these | 0 | 42 |

  The joined pairs differed only in `tblW` (49), `tblLayout` (49), `tblInd` (16), `tblBorders` (9), `jc` (3) and
  `tblCellMar` (3), and in their tracked changes. Those are properties a row exception, `w:tblPrEx`, can carry.
  One joined pair has no tracked change at all (60dfd517a9, borders only).
- **The census cannot explain the tracked-rows line.** Inserted rows beside deleted ones stayed apart 4 times
  (1d5505e889, 2b479f55f8, 784d7d3ac0 twice) and joined 8 times (5fbd8a7228, aeb0ace263).
- **Word's re-save writes the second table's differences into row exceptions.** 60dfd517a9's joined table gives
  each of B's 31 rows a `w:tblPrEx` with B's borders; ed54f530fd's gives B's 32 and 60 rows their `jc`, borders
  and widths.

**Hypothesis H1.** Word joins touching tables unless they differ in a property that only the table as a whole can
have: `tblStyle`, `tblpPr`, `tblOverlap`, `bidiVisual`, the style band sizes, `tblCaption` or `tblDescription`.
Differences in the properties `w:tblPrEx` can carry become row exceptions: `tblW`, `jc`, `tblCellSpacing`,
`tblInd`, `tblBorders`, `shd`, `tblLayout`, `tblCellMar` and `tblLook`.

`tblLook` is the exception the census contradicts: it is in `w:tblPrEx`, yet ee5340ce7b's pairs that differ in it
stayed apart. The gold-w19 probes `look` and `look-styled` settle it.

**Tracked changes: Word decides on the revision-aware model.**
- **Word's re-saves hold 98 touching pairs: the 72 it kept apart, plus 26 it wrote itself.** The 26 are in 8
  documents, all with tracked changes, and every one has the same shape: a table whose `w:tblPrChange` records old
  properties meets rows that are all tracked insertions, which have no old version.
  - Word splits one original table there: 00f467c010, 01d1b3da75, 6683d1be44, 6fffde4ae2, e1047ee31c and
    ec4df76243.
  - Or Word re-groups rows it had joined: 5fbd8a7228's 9 and aeb0ace263's 4.
- **Rows that are all tracked deletions join a table whose old properties they match.** 5fbd8a7228's 41 joins are
  each a table with a `w:tblPrChange` beside one whose rows are all deleted, and whose own properties are the
  first's old ones. The re-save writes the deleted rows with no `w:tblPrEx`.
- **Five pairs whose current properties are identical stayed apart** (61e3967518 and 29379c07bf). Their tables
  floated before a tracked change, each at its own position.

**What this means for the pre-pass (§4).** Word decides table identity before any view hides or accepts a revision.
So the pre-pass must run on the markup: before `AcceptTrackedChanges`, `rejectAllForConversion` and
`RevisionsAsRuns`, and comparing old properties as well as current ones.

**Not covered.** The census has no pair in a header, a footer or a note, none with anything between its tables,
and no floating pair with the same position. The gold-w19 probes cover these.

### 2.2 Measured: the gold-w19 probes (phase 0, 2026-12-09)

**The round.** 30 probes, `touching-tables-<variant>` in docx4j-layout-fidelity's `Corpus.java`. Each is two
touching tables, A and B: 2 rows by 2 columns, 9026 twips fixed, single borders, no style, `tblLook` 04A0. B, or
the pair, differs from the base in one thing.
- **Word:** 16.0.20326.20440, cut 2026-12-09 21:31-21:37, markup off, except the three tracked probes (inline).
- **Controls:** both match gold-c1's and gold-w18's goldens glyph for glyph (text, fonts, positions).
- **What was read:** Word's re-saves (one `w:tbl` or two) and Word's PDFs (where each cell's text falls).

**Which variants Word joins:**

| Joined (one `w:tbl` in the re-save) | Kept apart |
|---|---|
| same; style-same; width; width-pct; jc; ind; borders; cellmar; look; look-styled; spacing; shd; overlap; caption; float-same (both float, at one position); grid-shift; grid-cols; header; bookmark (a bookmark between); cell; header-part; tracked-old; tracked-deleted | style (B TouchGrid, A none); layout (A fixed, B autofit); bidi; float (B only); header-style; sdt (B inside a content control); delmark (a paragraph between whose mark is deleted, read with its mark shown) |

**What the joined table keeps of B:**
- **Row exceptions.** B's rows carry `w:tblPrEx` with B's `tblBorders`, `jc`, `tblCellMar`, `tblCellSpacing`,
  `shd` or `tblLook`, whichever B changed.
- **Cell spacing and margins.** B's own spacing and cell margins are drawn: B's text sits 5.3pt further left with
  margins 0, and 4.3pt further right and 1.9pt lower with spacing 40.
- **Width and grid.** These are not `w:tblPrEx`. They become a grid that unites both tables' column boundaries,
  with `gridBefore`/`gridAfter` (`wBefore`/`wAfter`) on the rows that don't reach an edge:
  - grid-shift writes [4400, 113, 4513], a 113-twip sliver;
  - grid-cols writes [3000, 1513, 1487, 3026];
  - width (B 7000 wide) writes [3500, 1013, 2487, 2026], with B's rows `gridAfter` 2026.
  - Word draws each table's cells at their own widths (B's second column starts at 4400, 3000 and 3500 twips
    respectively).
- **What it takes of A.** The joined `tblPr` is A's. B's `tblCaption` is kept when A has none, and B's `tblOverlap`
  (meaningless unfloated) is dropped. A `w:tblPrChange` on A was dropped by both tracked probes' re-saves.

**What changes on the page when tables join:**
- **One border between them.** A joined table draws one inside border between A's last row and B's first. Apart,
  both tables' borders are drawn, and B starts 0.5pt lower (one 4-eighths border).
- **The header row repeats.** In header (A one `w:tblHeader` row, then B's 70 rows), the header row is on all 3
  pages. In header-style, kept apart, it is on page 1 only.
- **An indented B does not keep its indent.**
  - In ind (B `tblInd` 720, both fixed, 9026), Word writes the grid [6, 4178, 4178, 664]: A's rows get `gridAfter`
    1 with `wAfter` 720, and B's get `gridBefore` 1.
  - Word draws B's first column 0.2pt right of A's, not 36pt. A's and B's second columns both start 16.6pt left of
    where either table's own grid puts them.
  - tracked-deleted (B's old `tblInd` 113) does the same on a small scale: the grid is [4457, 4457, 112], and the
    second column starts 2.9pt left.
  - This is how Word resolves a fixed table whose rows overrun `tblW`: ndb2's cause 1, `fixed-table-conflicting-grid`
    (§4). Phase 1 needs that rule as well as the union.
- **jc is not measured on the page.** The jc probe's tables are the full text width, so centring moves nothing.

**The rule, R3.** It agrees with all 122 census pairs and all 30 probes. Touching tables (siblings, with at most
bookmarks between them) are one table, unless:
- **a table-wide property differs:**
  - `tblStyle`;
  - `tblpPr` (one floats, or both float at different positions);
  - `bidiVisual`;
  - the effective `tblLayout`, which is the old value from a `w:tblPrChange` when the current `tblPr` has none.
    Word's re-saves write that `fixed` in: 5fbd8a7228's and 00f467c010's.
- **or each table carries its own `w:tblPrChange`:** 61e3967518 and 29379c07bf, whose current and old properties are
  otherwise alike.

`tblW`, `jc`, `tblInd`, `tblBorders`, `tblCellMar`, `tblCellSpacing`, `shd` and `tblLook` never keep tables apart.
Neither do `tblCaption` or `tblOverlap`. A content control around one table does (different parents), and so does a
paragraph between them, even one whose mark is deleted (when the mark is shown).

On the census, R3's first reason for each pair kept apart: `tblStyle` 46, `tblpPr` 14, `tblLayout` 7, both
changed 5.

**Still open (a gold-w19b if phase 1 needs them):**
- **The two R3 clauses from the census alone.** Both tables with an identical `w:tblPrChange`; and a missing current
  `tblLayout` read from the old one. The probes did not test either directly.
- **The split Word's re-save makes** where a `w:tblPrChange` table meets wholly inserted rows (§2.1's 26 pairs).
- **Layout in the other order:** A autofit, B fixed.
- **A centred B narrower than the text width.**
- **delmark with the mark hidden** (markup off), the view an accepting conversion has.
- **Style band sizes and `tblDescription`.**

### 2.3 Measured: the rule at row level (phase 1, 2026-12-09)

**Word decides table identity row by row.** Word's re-save of 5fbd8a7228 has 12 tables, where joining its 44 by R3
gives 11. Word also splits tables:
- **The split rule.** A row inserted by tracked change has no old properties. In a table that states no
  `w:tblLayout` but whose `w:tblPrChange` says fixed, the other rows read fixed (R3's effective layout), and the
  inserted rows read autofit.
- **Where it happens.** Where the two kinds of row meet, the layouts differ, and the re-save writes two tables:
  - the fixed rows, with `w:tblLayout` fixed written in and the tracked change kept;
  - the inserted rows, with neither.
- **The examples:** 00f467c010's one table becomes two, and 5fbd8a7228 re-splits 9 times.

**R3 at row level.** Rows are one table while they agree in style, floating position, direction and effective layout
(a row's own: an inserted row has no old one), unless each carries a different tracked change. This predicts the
number of `w:tbl` in Word's re-save for all 872 ndb documents (scratchpad `rowrule.py`). The table-level form gets
860.

Four documents only seem to miss (07b195a037, 16e531d5a8, 1c41ab317c, 97ec0fecd2). The tables Word's re-save loses
there are empty `w:tbl` elements with no rows, which Word drops.

**R3 holds for the re-saves too.** Word's re-saves still have 98 touching pairs, and R3 keeps all 98 apart. That
includes the 26 Word wrote itself (§2.1), which differ in effective layout.

**Corrected 2026-12-22: which rows have old properties.** The split rule above takes inserted rows as the only ones
without old properties. That is right for a compare's tables, where every row not inserted carries a `w:trPrChange`,
and only there.
- **core-ts's probe tt-0b-split** (its Office JS round core-ts-touching-tables-0b, 2026-12-21, Word
  16.0.20326.20440). The rows were: the first with a `w:trPrChange` and one cell's `w:tcPrChange`; then plain;
  inserted; inserted; plain. Word's re-save wrote two tables: the first row fixed, then the other four autofit. The
  rule above gave three.
- **gold-w24's no-trprchange** (CR-032 §4.6). The kept rows carry only their cells' `w:tcPrChange`, and Word reads
  them fixed.
- **Round rowsplit-w1** (2026-12-22, Word 16.0.20326.20440, golden, markup inline, both controls matched; purpose-built
  tables, each with a `w:tblGridChange`). Word's re-saves:

  | Rows | Tables | Fixed |
  |---|---|---|
  | changed (row and one cell), plain, inserted, inserted, plain | 2 | the first |
  | changed (row), deleted, changed (row) | 3 | the first and last |
  | inserted, deleted with a row change, inserted | 3 | the middle |
  | plain, one cell's change, plain | 3 | the middle |
  | plain, every cell's change, plain | 3 | the middle |
  | plain, changed (row), changed (row), plain | 3 | the middle two |
  | changed (row), inserted with a row change, changed (row) | 1 | all |

**The rule:** a row has old properties, and reads the old layout, exactly when it carries a `w:trPrChange` or one
of its cells a `w:tcPrChange`. Whether it is inserted or deleted doesn't matter. Each fixed part keeps the tracked
changes; the other parts lose them, the `w:tblGridChange` included. On ndb's 44 tables of this shape (11
documents), every row is classed the same by both rules, and no other fidelity corpus has the shape, so no corpus
document moves. `TouchingTables` takes this rule from 17.3.10.

**Corrected 2026-12-22: which tracked changes Word keeps.** R3's last clause, "each carries its own
`w:tblPrChange`", holds only for changes Word keeps. Word drops a `w:tblPrChange` on open, whatever its layouts,
from a table that carries fewer than two of the grid's, rows' and cells' tracked changes.
- **The probes:** gold-w19's tracked-old and tracked-deleted, gold-w24's tblpr-only (§2.4, CR-032 §4.6), and
  core-ts's Office JS rounds tt-b12 and td-07 (core-ts-touching-tables-0b and -delete, 21 and 22 December, Word
  16.0.20326.20440). In td-07 each of two tables, A and B, states fixed and carries a change whose old properties
  state no layout. Word's model had neither change before any edit, and deleting the paragraph between joined
  them. Every Word save held of such a table has lost the change; only compare-shaped tables keep one.
- **The census pairs** the clause rests on (61e3967518, 29379c07bf) carry the grid's and cells' changes, so it holds
  for them.
- **docx4j before 17.3.10** dropped only a change whose old layout was fixed, in a table stating none (gold-w24's
  shape), so two touching tables with lone changes like td-07's were kept apart. From 17.3.10 `dropsLoneChange`
  drops every lone change.
- **The corpora:** 8 tables have a lone change (one document, none with an old fixed layout), and the 8 touching
  pairs where both tables carry a change all have at least two structure changes. So no join moves.

### 2.4 Measured: the gold-w19b probes (phase 1, 2026-12-09)

**The round.** Eleven probes (`Corpus.java`): six untracked, cut with markup off; five tracked, cut in both views.
- **Word:** 16.0.20326.20440, cut 22:08-22:13.
- **Controls:** match gold-c1's and gold-w18's glyph for glyph.

**What the untracked probes show:**
- **layout-reversed** (A autofit, B fixed): **apart**. A layout difference keeps tables apart either way round.
- **bandsize** (`tblStyleRowBandSize`): **joined**. So is **description** (`tblDescription`), and the description is
  kept.
- **header-b** (B's first row `w:tblHeader`): **joined**. B's header row is drawn once, on page 1, and not repeated:
  only a table's first rows head it.
- **jc-narrow** (B 7000 wide, centred): **joined**, the same grid as width ([3500, 1013, 2487, 2026]), with B's `jc`
  written as `w:tblPrEx`. But Word draws B at the left (B's second column at 3500 twips), not centred.
- **ind-autofit** (both autofit, B indented 720): **joined**, grid [4182, 4182, 662]. Word draws B's first column at
  A's left edge (0.0pt), its indent gone, and both tables' second columns 16.6pt left, as in gold-w19's fixed `ind`.

**So B is placed at the joined table's left edge,** by neither its indentation nor its alignment. In `ind` it is
0.3pt from A's edge, in ind-autofit 0.0pt, and in jc-narrow it sits at the left. §4.1 builds the grid that way.

Word's re-saves narrow the columns so that the union, with B's indent counted at the far end, fits `tblW`. That is
the 16.6pt, and it is still open (`fixed-table-conflicting-grid`).

**The tracked probes don't test what they were built for.** Word's re-saves drop every `w:tblPrChange` in them
(both-changed, layout-from-old, changed-inserted, split-inserted, and gold-w19's tracked-old and tracked-deleted).
The inserted and deleted rows are kept.
- **What that means for R3:** these probes are tables without a tracked change. Their outcomes agree with R3 read
  that way: layout-from-old apart (A autofit, B fixed); the rest joined; split-inserted one table.
- **What R3's tracked-change clauses rest on:** the census alone, but on strong ground. §2.3's row rule gives Word's
  table count for all 872 documents, and in ndb Word keeps the `w:tblPrChange` (36 of 37 documents).
  - **The both-changed clause:** 61e3967518's pairs have identical current and old properties, and stayed apart.
- **Open:** why Word drops these probes' tracked changes and keeps ndb's. ndb's come with `w:tblGridChange` and
  `w:trPrChange` from a compare; the probes' have neither. A probe built as a compare writes them would settle the
  two clauses.

## 3. Impact

- **PDF via FO, both paths (XSLT and the visitor):** the table writer receives one `w:tbl` at a time. The joined
  table's grid, the repeated header and row heights all change for every joined document.
- **HTML output:** the same, where tables are written.
- **Text extraction:** unaffected, since joining moves no text.
- **The docx model:** unaffected if the join is made for conversion only (D1).
- **The ports (core-ts, the Python port):** they take docx4j as their oracle, so the rule goes to them through the
  portfolio when it lands.

## 4. Approach

A pre-pass before conversion (docx4j-core, beside the conversion's other `Preprocess` steps). For each run of touching
tables that Word's rule (phase 0) joins, write one `w:tbl`:
- the first table's `w:tblPr`, or the rule's;
- a grid whose boundaries are the union of every table's own, each table placed by its own indentation and
  alignment;
- each row's cells re-spanned (`w:gridSpan`) onto the union grid, with `w:gridBefore` and `w:gridAfter` where a
  row starts or ends inside it;
- the rows in order, each keeping its `w:trPr`.

This works on a copy of the conversion's input, as the other pre-passes do. A user's document is never changed
(D1).

ndb2's first cause (`fixed-table-conflicting-grid`, aeb0ace263, which also has touching tables) is about how Word
resolves a grid that disagrees with its cells. A joined grid is one such grid, so the two may share their rules.
Phase 0 reads both.

### 4.1 Phase 1 as built (2026-12-09)

**Where it runs.** `org.docx4j.convert.out.common.preprocess.TouchingTables`, the step `PP_COMMON_JOIN_TOUCHING_TABLES`:
- in `ConversionFeatures.DEFAULT_PDF_FEATURES` (and, from phase 2, `DEFAULT_HTML_FEATURES`: §4.2);
- run right after `ResolveAlternateContent`, before tracked changes are accepted, rejected or drawn;
- off with `docx4j.convert.out.joinTouchingTables=false` (D3).

**Where it looks.** Every block list: the body, headers, footers, notes, comments, table cells, content controls
and text boxes.

**What it does in each list:**
1. **Writes in the layout Word reads, and splits where Word splits (§2.3).** A table with no `w:tblLayout`, whose
   `w:tblPrChange` says fixed, gets `w:tblLayout` fixed. It is split where its rows change between those with old
   properties (a `w:trPrChange` of their own or a cell's `w:tcPrChange`) and the rest: each part of the rest loses
   the tracked change and the layout. Until 17.3.10 the split was between inserted rows and the rest (§2.3,
   "Corrected"). Rows inside a row-level content control keep the table whole, and so does a floating table (below).
2. **Joins neighbours by R3.** Each decision is between neighbours as the document has them, so in A, B, C a B of
   another style keeps all three apart.
3. **Builds the joined table:**
   - **Properties:** A's `w:tblPr`, with B's caption or description where A has none.
   - **Grid:** the union of both tables' boundaries, each table from the joined table's left edge (§2.4: Word places B
     by neither its indentation nor its alignment). A's `tblInd` and `jc` place the whole.
   - **Rows:** every row re-spanned onto the grid, with `gridBefore`/`gridAfter` and `wBefore`/`wAfter`.
   - **B's own properties:** B's borders, cell margins, cell spacing, look and `jc`, where they differ from A's,
     become `w:tblPrEx` on B's rows (`jc` as Word writes it, though Word doesn't align B's rows by it). Where B states none, the shared style's value is used, or `none` for a border, as
     Word writes it. B's shading goes onto B's cells, since the writers read no shading from `w:tblPrEx`.
   - **Header rows:** B's `w:tblHeader` rows are made plain unless every row before them is a header row.
   - **Bookmarks:** any between the tables go to the start of B's first paragraph. Word's re-save drops them.
   - **Left alone:** a pair with no grid, or rows that overrun their grid.

**Tests and what the pass gets right.**
- `TouchingTablesTest` (35) covers the gold-w19 and gold-w19b variants and the grids and spans of Word's re-saves: grid-shift,
  grid-cols and width.
- **5fbd8a7228:** the FO has Word's 12 tables where it had 44, and its header row repeats.

**The gate (2026-12-09, local).**
- **Set:** ndb's 45 originals with touching tables, scored against Word's goldens-nofields (markup inline). Local,
  since r7910 was off.
- **Runs:** control t1 (`joinTouchingTables=false`) against candidate t3; one classpath, frozen classes,
  vm-common faces, 8 threads.
- **Result:** 19,596 to 19,606 of 23,459 reference lines (+10), 5 movers:
  - 60dfd517a9 +15
  - 1edf67e1e5 +3
  - ed54f530fd +1
  - aeb0ace263 -5 (`fixed-table-conflicting-grid`)
  - 5fbd8a7228 -4
- **5fbd8a7228's pages:** 101 against Word's 132, either way. Its tables join, but the union of their grids is not
  Word's resolved sliver columns, so its header row doesn't grow as Word's does (§1). That's
  `fixed-table-conflicting-grid` again.
- **A first candidate also split floating tables (t2: net -47).**
  - ec4df76243 -69: Word's four parts, each with the same `w:tblpPr`, collide at one position in docx4j where Word
    stacks them.
  - e1047ee31c +12, also a page-anchored float.
  - So floating tables are left whole for now: e1047ee31c's +12 is forgone.
  - **Since 2026-12-11 (CR-032 phase 6 step 3) they split.** Their parts are placed as Word places them, and each
    part is re-gridded from its cells where every row fills the table. R3 is tightened too: a `w:tblPrChange` alone,
    with no two of the grid's, rows' and cells' tracked changes, is dropped as Word drops it on open, so it neither
    splits a table nor writes its old layout in (bridge round gold-w24, CR-032 §4.6). Until 17.3.10 only one whose
    old layout was fixed; since then every one, so it no longer keeps touching tables apart either (§2.3,
    "Corrected 2026-12-22: which tracked changes Word keeps").
- **The usual gate needs no run.** The four corpora (real, real2, real3, real-c2) and the probes are Word's re-saves.
  Their 48 touching pairs all stay apart by R3, and no table there needs its layout written in. So the pre-pass
  changes nothing in them.

**Where docx4j still differs from Word.**
- **Indents.** An indented B starts at A's left edge, as Word draws it, on A's columns. Word also narrows the
  columns so that the union, with B's indent counted at the far end, fits the table's width: 16.6pt for an indent of
  720 (ind, ind-autofit). That rule is `fixed-table-conflicting-grid`'s.
  - **Resolved 2026-12-10 for fixed pairs** (663acef4a). TouchingTables now puts B's columns at B's indentation, as
    Word's re-save has them: A's rows get w:gridAfter, B's rows w:gridBefore with no width. The pre-pass
    FixedTableGrids then narrows the grid as Word does. ind gives 4181, 4181, 664 where Word wrote 6, 4178, 4178, 664;
    the 6-twip lead isn't reproduced. Autofit pairs are as before.

### 4.2 Phase 2 as built (2026-12-10)

**Where it runs.** The step is in `ConversionFeatures.DEFAULT_HTML_FEATURES` too, right after
`ResolveAlternateContent`, as for PDF. The same property turns it off.

**Nothing else needed changing.** Both HTML writers (XSLT and the visitor) write a table through
`html.TableWriter`, a subclass of the `AbstractTableWriter` that FO uses. What the join writes is read in that
shared code:
- `w:gridBefore` and `w:gridAfter`: the empty cells a row leaves on the grid, with `colspan`;
- `w:tblPrEx`: B's borders (`rowBorders`) and cell margins, on B's cells;
- B's shading: on its cells' `w:tcPr`;
- the header rows: A's in `thead`, B's plain rows in `tbody`;
- the joined grid: a `colgroup` of its columns.

The XSLT writer's per-table cell CSS (`XsltHTMLFunctions.getCssForTableCells`) reads the working copy's tables,
so its table ids still agree with the writer's.

**One fix on the way.** The empty cell that `w:gridBefore` or `w:gridAfter` leaves was written with
`background-color:: transparent`, which browsers drop. It's now `background-color: transparent`. This has been
there since 8.1.x; joined tables make such cells more common.

**Tests.** `HtmlTouchingTablesTest` (12), each case through both writers:
- a joined pair is one `table`, a pair of different styles two, and so is a pair with the property off;
- one `thead`, holding A's header row and not B's;
- B's unbordered rows have no borders, and A's keep theirs;
- B's narrower columns (gold-w19b jc-narrow's widths) give a 4-column `colgroup`, spans of 2 and the empty cell.

**No gate against Word.** There is no Word basis for HTML. The check is the tests, docx4j-core-tests and
docx4j-export-fo-tests.

### 4.3 Phase 3: the ports' hand-off (2026-12-10)

**Sent 2026-12-10, by 06:47 AEDT** (Jason: "do phase 3"), directly to docx4j-core-ts and docx4j-python. Each got:
- rule R3, the row-level split and the joined table as Word draws it (§2, §4.1);
- where docx4j applies it (PDF and HTML, a pre-pass on a copy) and where it doesn't (the model, text, Markdown);
- the vectors: `TouchingTablesTest`, `HtmlTouchingTablesTest`, and the gold-w19 and gold-w19b probes with Word's
  PDFs and re-saves on the bridge share (`bridge/portfolio/gold-w19*`).

**Where the ports meet the rule.** Neither renders a docx, so there is nothing to draw. Two things remain, each the
port's call:
- **Their Office-JS-shaped table lists** (core-ts's Office JS surface; the Python port's `Body.tables` and the
  like) count `w:tbl` elements. Word's model after open has one table where the docx has two, since its re-save
  writes one. Office JS itself is unmeasured.
- **Their writers.** core-ts's HTML paste (`blocksToXml`) writes two adjacent pasted tables as touching `w:tbl`
  elements with the same properties. So does the Python port's Markdown importer for two GFM tables in a row. Word
  opens either pair as one table.

**Acknowledged:**
- **core-ts (2026-12-10):** it confirmed both points against its code and is putting a CR to Jason, docs first:
  - `blocksToXml` writes adjacent tables with nothing between them. It also serves the XHTML binding pass
    (CR-005 §8.2).
  - `Body.tables` and the content API count `w:tbl`. Several of its edits can also make touching tables:
    `insertTable('Start')` before a table, `insertOoxml` or `insertXml` beside one, and deleting the only
    paragraph between two tables.
  - Its phase 0 would be an Office JS bridge round on the gold-w19 inputs, plus Word's own `insertHtml` of two
    adjacent tables. Its writer fix would follow the form Word writes. The text model stays as docx4j's.
- **docx4j-python (2026-12-10):** it confirmed both points at its 261a646 (read only), and is putting a CR to Jason:
  - Its readers count `w:tbl`: `Body.tables`, `Range.tables`, a control's tables, `TableCell.tables`, `describe()`
    and the addresses. Its python-docx facade counts two as python-docx does, and stays so.
  - Three of its writers make a touching pair, each checked on a new package: `insert_markdown` with two GFM
    tables (both TableGrid), `Body.insert_table` twice at the end (no style, so both the default), and the facade's
    `Document.add_table` twice (as python-docx does).
  - Its CR would cover both points. It waits for Jason's ruling on docx4j-markdown's importer, and for core-ts's
    Office JS round (the table count, and Word's own `insertTable` at the end beside a table).

**Found on the way: docx4j's own writers.** docx4j-markdown's `MarkdownImporter` writes two GFM tables in a row as
touching tables. It gives every table the TableGrid style and an auto width, so by R3 Word opens them as one. Measured
2026-12-10: the body's blocks are `Tbl Tbl`, with nothing between. An empty paragraph between them keeps them two
(gold-w19 `paragraph`).
- **Fixed 2026-12-10** (Jason: "insert an empty w:p between them"). `MarkdownToWmlVisitor` writes an empty `w:p`
  before a table that would follow a table, and before HTML-imported content (`IMPORT_XHTML`) that starts with one.
  `importToMainDocumentPart` does the same where the body already ends in a table.
- **Tests:** `MarkdownImportExtensionsTest`, 5 new. Tables in a row are kept apart; nothing is added where a
  paragraph already stands between them; an import after a body ending in a table; two tables in the HTML output;
  and two GFM tables after a round trip, since the exporter drops empty paragraphs.
- **The ports** got the ruling: their writers take the same form.
- **Not checked:** docx4j-ImportXHTML (adjacent `<table>`s) and the editor's view.

## 5. Decisions

Decided 2026-12-09, all as recommended (Jason: "CR-098 decisions as recommended").

| # | Decision | Options | Recommendation |
|---|---|---|---|
| D1 | Where the join is made | (a) a conversion pre-pass on a copy; (b) in the FO table model only; (c) also a public utility that joins them in a user's document | (a); (c) later if asked |
| D2 | Which outputs | (a) PDF via FO and HTML; (b) PDF only | (a) |
| D3 | A switch | (a) none, as Word does it; (b) a property to turn it off | (b), `docx4j.convert.out.joinTouchingTables` default true, for anyone relying on today's output |
| D4 | Order of work | (a) phase 0's Word round first; (b) build from 5fbd8a7228's case alone | (a): Word keeps 98 of 122 touching pairs apart, so a rule from one document would join too much |

## 6. Phases

0. **Word's rule.** One bridge round of probes, each a pair of touching tables varying one property of §2's list,
   read from Word's re-saves (table counts) and PDFs (grid and header). Plus a census of ndb's 45 documents: which
   pairs Word kept apart, and what differs between their tables.
1. **The join for PDF via FO,** both paths, with unit tests from phase 0's probes, gated on the corpus. The gate's
   corpora are re-saves, so this needs a set rendered from originals: ndb's corpus/ beside its goldens.
2. **HTML output.**
3. **The ports' hand-off.**

## 7. Risks

- Joining what Word keeps apart changes documents that are right today. Phase 0's rule and the census keep that in
  check.
- Grid union and re-spanning across tables of different widths and indentation is the hard part: sliver columns are
  what Word draws, and docx4j must draw them too.
