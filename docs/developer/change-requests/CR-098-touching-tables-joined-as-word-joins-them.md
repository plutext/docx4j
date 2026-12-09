# CR-098: touching tables joined as Word joins them

Status: ACCEPTED 2026-12-09 (Jason: "CR-098 decisions as recommended"): D1 (a) a conversion pre-pass on a copy, a
public utility later if asked; D2 (a) PDF via FO and HTML; D3 (b) a property, `docx4j.convert.out.joinTouchingTables`,
default true; D4 (a) phase 0's Word round first. Phase 0 (§6) next. Drafted on Jason's word: asked "Touching tables:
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
  goes from 5 to 8, so a re-save can also write touching tables that the original didn't have (cause unread).

So **Word joins some touching tables and not others**, and its rule is not known. Candidates to measure:
- the tables' properties: style, width and its type, alignment, indentation, `tblLayout`, borders, `tblLook`,
  `bidiVisual`;
- floating tables (`w:tblpPr`);
- what lies between: nothing at all, or a bookmark, a `w:sdt` or a deleted paragraph mark;
- where they are: the body, a cell, a header or a note;
- the grid: identical, or differing column boundaries.

Whatever the rule, Word's re-save records the outcome. That gives phase 0 a cheap check: a re-save's table count says
which pairs Word joined, without reading a PDF.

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
