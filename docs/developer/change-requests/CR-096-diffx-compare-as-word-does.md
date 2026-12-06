# CR-096: docx4j-diffx compares as Word compares: no swallowed failures, tables diffed inside, paragraphs paired before words

Status: IN PROGRESS. Accepted 2026-12-03, Jason's decisions D1 to D6 (§5). Phase 0 rounds 1 and 2 DONE (§3.1,
§3.2), and phase 3's round on rows (§3.3; D8 built, 11ca45098). Phase 1 DONE 7f86ae299. Phase 2 DONE 5bc2cc175, refined 91448edac. Phase 3 DONE 854ccbc20, with D8 11ca45098; its validity set
and its benchmark passed (test 91.05, was 90.39). Phase 4 in progress: 4a built
(paragraphs paired, a container's last mark kept). Word's rounds on it are read (§3.4), and its revision to Word's
pairing measure and end forms (R1 to R4) is built (707439405) and has passed its gates: the validity set (100 accepted, 99 rejected exact) and the benchmark (test 92.55, was 91.05; structural round-trip failures 0, was 125). 4a is DONE; of the three paragraph-level shapes its benchmark showed, Word's round w7 (§3.5) leaves one to fix (A, an empty paragraph as an anchor). 4b (split and merge as Word marks them) is built (0aa32a5ff); its validity set passed (no redline changed: the set holds no split or merge), and Word's round on it is read (§3.6). 4c, the revision of 4a and 4b after rounds w7 and w8 (R5 to R9), is built, its validity set passed and two split cases found there are fixed (703f444fe); its benchmark: test 94.01 (was 92.55 at 4a), dev 93.97. The benchmark's references (Word for Mac) pair differently from the VM's Word (Windows) near and below 2/15; round w10 rules out the documents' compatibility mode and rsids (§3.5), and Windows Word on the benchmark's own dev files decides as the Mac references do (§3.9): the documents decide it, not the platform. Windows Word stays the target (D9); Word for Mac, measured unattended on the probe pairs (§3.7), fills empty paragraphs and orders insertions first, and doesn't explain the benchmark's prefix pairing either. Phase 7 added (D10): a Word for Mac target chosen by an option, Windows the default, after phase 5. Phase 7 started 6 December 2026 (Jason: "do phase 7"): the Mac run of the later rounds is read (§3.18), and its scope decided (D13: Mac's moves included, content controls kept). Built (e5726aecc): the Mac option, `docx4j.diff.target=mac`, scores 204 rendered lines against Mac's redlines of the 114 probe pairs (the default: 2,066), the default byte-identical; a column's cells keep docx4j's marks (D14). It is DONE (6 December 2026, Jason: "Done, push, fix later (Recommended)"): the validity set and the 415 pairs exact under both targets, Word's open check silent, the benchmark's test split 97.09 against the Mac references (default 97.03); the falls are named in §4 phase 7. Its fix round (24fb97953; Jason: "Push; stop here") recovered the two clearest (the Mac option 97.10 against the Mac references) and made one of its rules the default's too (97.027); six smaller falls stay named. Phase 5, words marked as Word marks them (Jason: "start phase 5"; Fable built it, Opus reviewed, D5), is DONE (5 December 2026, Jason: "Mark it done (Recommended)"): phase 5, then 5b, 5c and 5d after Word's rounds w11 to w13, test 96.99 (phase 4: 94.01), its validity set and the wider 415 pairs passed; eight older defects in inserted and deleted content fixed to Word's forms (round w14; Differencer.addComposedParts). Phase 6, moves (Jason: "start phase 6"; Fable builds, Opus reviews, D11): rounds w15 to w18 are read (§3.14 to §3.16), and paragraph and sentence moves are built (5e9fc764a, with a core fix 5ffd209ff; fixed in acabd3263; the last round, round w18's rules, 233aec4f5). It is DONE (5 December 2026, Jason: "Build the clean rules, then done (Recommended)"; reopened and fixed 6 December, befa8a38b): Word's probe pairs 208 paragraphs differing to 46 of 76, accept and reject exact and in order, the validity set and 415 pairs, two Word open checks; the benchmark's test split 97.03 (5d 96.99), integrity failures 0, no pair worse; misfits named in §4 phase 6. Strict nesting waits about a week for pageseeder (D2). Jason, 2026-12-03: "do the attribute stripping
now, we'll draft the CR after the 685 test pair run so we have a better view of what to fix". The stripping is done
(2532f5de2); this CR is the rest.

Owner: Jason Harrop. Drafted by Claude Opus 5.5 from a benchmark session's findings.

## 0. Summary

docx4j-diffx's `Differencer` marshals both documents, splits the bodies into their top-level children (paragraphs,
tables, content controls), aligns those by an LCS on their token content (`Docx4jDriver.diff`), and then diffs each
changed range as one token sequence with pso-diffx's `MatrixXMLAlgorithm` (`mainDiff`). A range of 5,000 tokens or
more isn't diffed: it is written as the newer side inserted and the older deleted. `diffx2wml.xslt` turns the
result into `w:ins`/`w:del`.

Since 2532f5de2 (Word's save bookkeeping no longer compared), its redlines of real document pairs come within
about 7 points of a dedicated comparer on a benchmark scored against Word's own compare (§1). The remaining gap,
and one failure, come from six causes:

1. **A failure is swallowed** (§2.1). When diffx's output for a range isn't well-formed, `toWML` prints the
   exception, carries on, prints a NullPointerException and returns nothing. The caller fails later, far from the
   cause ("Premature end of file"), or gets an empty redline and can't tell it from an empty difference.
2. **diffx can write a deleted element inside an inserted one** (§2.2). In the failing pair, a whole deleted table
   was written inside an inserted paragraph's `w:pPr`, and that paragraph was never closed. This is the
   interleaving pageseeder/diffx PR #13 (strict nesting, opened from docx4j's work, unreleased) rules out.
3. **Tables are compared whole** (§2.3). A table is one top-level child, and the split never looks inside it. One
   changed cell makes the whole table a changed range, and a big table then hits the 5,000-token fallback and is
   written as deleted and reinserted.
4. **Paragraphs aren't paired before their words are diffed** (§2.4). A changed range holding several paragraphs
   (an edited one beside inserted or deleted ones) is diffed as one token sequence. The new paragraphs' words pull
   the alignment off, so identical runs are deleted and reinserted. A long run of changed paragraphs hits the
   fallback.
5. **Words are coarse** (§2.5). A token is a space-delimited word with its punctuation, so "($1,250)," against
   "($1,750)," re-marks the whole token. A space at a run boundary is often deleted and reinserted. And next to an
   insertion, existing words are sometimes deleted and reinserted where Word only inserts.
6. **Paragraph marks on the wrong paragraph** (§2.6). Where a new paragraph is inserted before an edited one, the
   inserted mark can land on the paragraph holding the older text, so rejecting the changes splits and joins
   paragraphs wrongly. Text round-trips; structure doesn't: 128 of the 684 test redlines.

Phases (§4), in order of cost: the failure surfaced; a guard against malformed output (and strict nesting once
released); tables diffed inside; paragraphs paired; finer words.

## 1. The evidence

**Benchmark.** A set of contract pairs, each with the redline Word's own compare made. Development split: 48
pairs. Test split: 685. Each redline is scored as the mean of insertion F1, deletion F1 and a structural fidelity
measure, times 100. The scoring session ran docx4j's `Differencer` through a wrapper shaped like the
CompareDocuments sample, unchanged. It also ran a dedicated comparer (third-party) for scale. The results are held
privately, and this CR quotes only aggregates. Neither the benchmark nor the comparer is named (D6).

| docx4j | dev (48) | test (685) |
|---|---|---|
| 0057c2a8c (as released in 17.3.8's branch before this work) | 34.63 | not run |
| 2532f5de2 (bookkeeping not compared) | 90.44 | 90.42 on 684 (one failure, §2.1) |
| a5bb62017 (phase 3 with D8) | 91.73 | 91.05 |
| the dedicated comparer, for scale | 97.08 | 7.11 points ahead on test |

At 2532f5de2, on test: insertion F1 0.925, deletion F1 0.800, fidelity 0.988, 0 integrity failures, median 2.5 s a
pair. 636 pairs are more than 1 point behind the dedicated comparer, and 5 more than 1 point ahead.

**Where the 7.11 points go** (pairs classed by their worst top-level range):

| class | pairs | docx4j | comparer | share of the gap |
|---|---|---|---|---|
| a range hitting the 5,000-token fallback | 70 | 82.94 | 98.01 | 1.54 points |
| a multi-paragraph changed range, no fallback | 564 | 91.46 | 97.55 | 5.02 points |
| only 1:1 or pure insert/delete ranges | 50 | 89.19 | 96.61 | 0.54 points |

- The fallback fired on 87 ranges (median 6,301 tokens, at most 34,597): 47 contain a table, and 40 are paragraphs
  only. So diffing inside tables cures about half, and pairing paragraphs the other half.
- The 50 pairs with no range-level problem still lose 7.4 points a pair: that is the word-level diff alone (§2.5).
  Pairing paragraphs won't close the multi-paragraph class's 5.02 by itself, because those pairs pay the same
  word-level cost.
- Not defects, and out of scope: 4 pairs where the dedicated comparer is just as low (Word's own choices), and a
  pair where Word deletes a stray "****" and inserts "**text**", where docx4j inserts the text between the asterisks
  (arguably better, but scored lower).

**Validity.** A second set of 100 pairs, checked for what Word needs rather than scored, came out clean at
0057c2a8c with the released pso-diffx 1.3.4:
- all 100 compare;
- accepting and rejecting give back each document's text exactly;
- no deletion inside an insertion, or the reverse, at any depth;
- no new schema errors.

Every phase must keep that.

## 2. The causes

### 2.1 A failure is swallowed

`Differencer.toWML` catches the `XMLStreamException` from `combineAdjacent` (about line 1381), prints it, and goes
on with a null string: a NullPointerException at a `StringReader` (about line 563), also only printed. `diff()`
returns with nothing written to the `Result`. A caller can't tell a failed compare from an empty one, and its own
next step fails ("Premature end of file").

### 2.2 Malformed output from diffx

In the failing pair, the split gives two ranges. In the older document child 9 is a 27 x 3 table between runs of
empty centred paragraphs. The newer has the same table, slightly changed, also as child 9. So the table falls in
the first range on the newer side and in the second range on the older side.

`mainDiff` on the second range (the newer's three paragraphs against the older's empty paragraphs, table and
empty paragraphs) writes:

```
<w:p dfx:insert="true"><w:pPr dfx:insert="true"><w:tbl dfx:delete="true"> … the whole older table … </w:tbl>
<w:p dfx:delete="true"/> … <w:r dfx:insert="true"> … </w:r></w:pPr>
```

The older table is deleted inside the newer paragraph's `w:pPr`, and that `w:p` is never closed. The likely
anchor: the newer paragraph's `<w:jc w:val="center"/>` matched against the centred elements in the table.
`MatrixXMLAlgorithm`'s walk is constrained only by `ElementStackFilter` (end tags balance), which allows exactly
this. pageseeder/diffx PR #13 adds `setStrictNesting`, under which a deleted element can't open inside an inserted
one (docx4j's `Docx4jDriver` would set it on both its algorithms). It is open and unreleased, and docx4j builds
against released pso-diffx 1.3.4.

### 2.3 Tables compared whole

`Docx4jDriver.diff` aligns the body's top-level children by their whole token content (`EventSequenceComparator`,
since c198d82a2 by content). Two versions of a table that differ in one cell are unequal, so the table, and often
its neighbours, become one changed range. Under 5,000 tokens, `mainDiff` diffs it as one sequence, rows and cells
included. Over 5,000, the fallback writes it as deleted and reinserted.

Worst case seen: a table of contents where Word adds one row. That is one range of 21,371 tokens: docx4j writes 781
changed paragraphs where Word writes 153, and the redline holds the table twice.

### 2.4 Paragraphs not paired

A changed range holding an edited paragraph and some inserted or deleted ones is diffed as one sequence. Diffed
alone, the edited paragraph comes out right: it keeps its unchanged runs and deletes one clause. Diffed in its range
beside two inserted paragraphs, a 23-word run identical in both versions is deleted and reinserted, and only " the"
is kept. Word pairs the paragraphs first, and diffs words only within a pair.

### 2.5 Words

- **Tokens.** docx4j uses `DiffConfig.legacyDefault()`, word granularity: a token is a word with its attached
  punctuation. pso-diffx also offers `PUNCTUATION` (text between punctuation marks), `SPACE_WORD` and `CHARACTER`.
- **The space at a run boundary** is often deleted and reinserted (`[+ +][- -]`). It costs nothing in the score
  but shows in Word.
- **Existing words deleted and reinserted next to an insertion.** "the [+notice period +][-notice period -][+for
  either party, ...+]", where Word only inserts. In 5 test pairs Word deletes nothing, so one stray deletion makes
  deletion F1 zero and costs 33 points. (The examples here are made up, of the benchmark's shapes.)

### 2.6 Paragraph marks on the wrong paragraph

Found by a structural round-trip check: reject-all and accept-all compared, paragraph by paragraph (text and
table depth), with the older and the newer document, row and cell revisions applied. At 2532f5de2, 128 of the 684
test redlines fail it (87 on reject-all only, 34 on accept-all only, 7 on both), and 8 of the 48 dev redlines.
Their text round-trips, so the benchmark's own integrity check, which compares the whole document's tokens in
order, passes them. Nearly all are paragraph boundaries in the wrong place; 4 are table depth (the pair the guard first
fired on, §4 phase 2, is one).

An example, made up but of a benchmark pair's shape: the older document has one paragraph, "(c) Late delivery of the
goods by the Supplier." The newer inserts a clause before it, and renumbers it. The redline writes:

```
p1 [mark kept]:     [+ (b)+][-(c)-][+ any claim arising from the Buyer's specifications; and+][- -]
p2 [mark inserted]: [+ (c)+] Late delivery of the goods by the Supplier.
p3:                 Section 4 — Remedies
```

Rejecting all changes gives "(c) " as a paragraph of its own, then the older paragraph's text run into the next
heading. The inserted paragraph mark belongs on p1, whose text is new, not on p2, which holds the older text.
diffx aligned the older paragraph's mark with the first new paragraph's. Pairing paragraphs first (phase 4) puts
the older paragraph with p2, whose text it shares, and p1 is then a new paragraph, its mark inserted with it.

## 3. What Word does (the target)

**Word's compare has settings,** and its result depends on them. They are the dialog's Comparison settings and Show
changes (Review > Compare > Compare > More), and `Application.CompareDocuments`' parameters:

| Setting | Parameter | Values |
|---|---|---|
| Moves, comments, formatting, case changes, white space, tables, headers and footers, footnotes and endnotes, text boxes, fields | `CompareMoves`, `CompareComments`, `CompareFormatting`, `CompareCaseChanges`, `CompareWhitespace`, `CompareTables`, `CompareHeaders`, `CompareFootnotes`, `CompareTextboxes`, `CompareFields` | each on or off |
| Show changes at character level or word level | `Granularity` | `wdGranularityCharLevel` or `wdGranularityWordLevel` |
| Show changes in the original, the revised or a new document | `Destination` | `wdCompareDestinationOriginal`, `…Revised` or `…New` |
| Label changes with | `RevisedAuthor` | |

- **Defaults.** The VBA documentation gives every Compare* flag true, word level and a new document as defaults; the
  .NET Interop signature gives the flags false. Word also remembers the dialog's last choices. So a probe gives
  every parameter explicitly (Jason's note, 2026-12-03).
- **docx4j's target** is Word's documented defaults (every flag on, word level), unless the probes show a reason
  otherwise. Character level is a possible option.
- **What isn't documented:** Microsoft's documentation doesn't say how Word matches paragraphs, rows and cells,
  where its word boundaries fall (punctuation, numbers, Unicode segmentation), or how moves are found. Hence phase 0.
- **ISO/IEC 29500** (Part 1, §17.13.5, with [MS-OI29500]) specifies how revisions are written, not how Word finds
  them.

Word's compare (Review > Compare) works on paragraphs:
- it pairs the paragraphs of the two documents, and a table's rows and cells;
- within a pair, it marks changed words, with punctuation and numbers as tokens of their own;
- a paragraph it can't pair is inserted or deleted whole, mark included;
- formatting changes are recorded as `w:rPrChange`/`w:pPrChange`;
- it ignores its own save bookkeeping (done, 2532f5de2).

### 3.1 Measured: phase 0 round 1 (`dx17-cr096-w1`, 3 December 2026)

Word 16.0.20326.20318, the bridge's compare script (`Application.CompareDocuments`, every parameter given): all ten
Compare* flags on, Destination new, at word level (and at character level for pairing and tokens). Six
purpose-built pairs, test paragraphs separated by unchanged anchors. Each result is set beside docx4j's redline
of the same pair (5bc2cc175's classes).

**Pairing (for phase 4).** Twelve paragraphs of 20 words, k of them replaced.
- Word marks words inside a paragraph paired with its older version up to k = 18. Only the 2-word label and 2
  words were shared then, 4 tokens of 22, 18%.
- At k = 20, only the label shared (2 of 22, 9%), Word deletes the older paragraph and inserts the newer whole,
  both marks marked.
- A complete rewrite sharing one word of six (17%) was also paired. So the threshold lies between 9% and 17% of
  tokens in common, to be pinned by a finer round.
- docx4j pairs even at 9%.
- **Grouping:** Word writes a run of adjacent changed words as one deletion then one insertion:
  `[-alpha bravo charlie-][+amber birch cedar+]`. docx4j alternates word by word, the insertion first:
  `[+amber+][-alpha-] [+birch+][-bravo-]`.

**Structure.**
- **Insertion before an edited paragraph:** Word gives the new paragraph an inserted mark and marks only the
  edit in the older one. docx4j wrote the new text and the older paragraph's (deleted) text in one paragraph,
  then the edited one as inserted: §2.6.
- **Deletion beside an edit:** Word deletes the paragraph, mark included, and marks the edit. docx4j paired the
  deleted paragraph with the edited one and deleted the edited one's older version: §2.6 again.
- **Split:** Word inserts the first part's mark and deletes the joining space. docx4j deleted the second sentence
  from the first paragraph and inserted it as a new one.
- **Merge:** Word deletes the first paragraph's mark and inserts a space. docx4j inserted the second part into the
  first and deleted the second paragraph.
- **Move** (Moves on): `w:moveFrom`/`w:moveTo`. docx4j deletes and inserts; moves are outside this CR's phases
  and wait for a decision.

**Tables.** A row inserted or deleted (as a row, `w:trPr/w:ins` or `w:del`, its cells' text and marks marked), a cell
edited (word level inside the cell), and a contents table with one row added (that row alone). docx4j matches Word
on all four, but writes the cell edit's insertion before its deletion.

**Tokens (for phase 5).** At word level, Word splits at punctuation: `$1,250` → `$1,` `250`; `3.5%` → `3.` `5`;
`well-known` → `well-` `known`; `4.2(b)` splits at the brackets; `legal@example.com` splits at the `@`; `e.g.` against
`i.e.` keeps `e.` and marks `i.` and `g.`. An apostrophe doesn't split (`don't`). Whitespace counts (a double space's
second space is deleted). A text split into two runs, no formatting changed, is no change. An insertion beside
existing words is a pure insertion with its following space: `period [+for either party +]applies`. Japanese is
segmented into words (`日本法` → `英国法`, one unit). At character level Latin words are marked inside
(`do[+es+]n't`, `R[-é-][+e+]sum[-é-][+e+]`), but the Japanese change stays one unit.

docx4j's tokens are space-delimited, punctuation attached (`[+($1,750),+][-($1,250),-]`). The whole Japanese
sentence, which has no spaces, is one token. And a text merely split into two runs is deleted and reinserted.

### 3.2 Measured: phase 0 round 2 (`dx17-cr096-w2`, 3 December 2026)

Same set-up as round 1. Test paragraphs carry no label (each anchor names its case), so a pair of paragraphs shares
only the words meant to be shared, plus the closing full stop.

**The pairing threshold (for phase 4).** Paragraphs of n words with s shared:

| n | not paired | paired |
|---|---|---|
| 6 | s = 0 | s = 1 (17%) |
| 10 | s = 1 (10%) | s = 2 (20%) |
| 20 | s = 2 (10%) | s = 3 (15%) |
| 40 | s = 5 (12.5%) | s = 6 (15%) |

- Word pairs two paragraphs when the share of their words in common is above 12.5% and at most 15%. It is a
  fraction, not a count: 5 shared of 40 isn't paired, 2 of 10 is.
- Round 1 fits: 2 of about 23 tokens shared wasn't paired, 1 word of 6 was.
- Unpaired, the older paragraph is deleted whole and the newer inserted whole.

**Which paragraph pairs with which.**
- A paragraph deleted before or after a slightly edited one is deleted whole, mark included, and the edited one is
  paired and marked word by word.
- A new paragraph inserted before a heavily edited one (about 40% of its words kept) is inserted whole, and the
  edited one is paired.
- One paragraph split into two, both halves edited: Word pairs the older paragraph with the first new one, and
  inserts the second whole, though it shares much of the older paragraph's deleted text.
- So pairing follows similarity in order, and one older paragraph pairs with one newer paragraph at most.

**Tokens (for phase 5).**
- At word level, these split a token:
  - a slash (`and/` is a token, `or` another);
  - quotes, straight or curly;
  - the full stop in `1.50` and the comma in `1,000`;
  - the colon in `10:30`;
  - the slashes of a URL;
  - an ampersand, an unspaced em dash, an ellipsis, brackets (`12(a)(ii)`).
- Letters and digits together stay one token (`3rd`).
- A Chinese sentence with no kana or Latin in it is one token. With round 1's Japanese (`日本法` between kana, one
  token), that suggests a run of one script (Han, hiragana, katakana) is a token. Korean splits at its spaces.
- At character level, a changed Han character or Hangul syllable is marked alone (`法[-律-][+规+]`, `법[-률-][+령+]`),
  and `ii` → `iii` is one inserted `i`. Words with nothing in common (`Jones` → `Brown`) are still replaced whole.

### 3.3 Measured: phase 3's round on rows (`dx17-cr096-w3`, 4 December 2026)

Same set-up as rounds 1 and 2, at word level. Four pairs of tables of made-up words, each table between anchors
naming its case. Each result is set beside docx4j's redline of the same pair (854ccbc20). Jason: "do the word round
on rows", and he approved it in the VM session.

**Rows: no threshold.** Word pairs as many rows as the shorter side has.
- Same number of rows, the middle row keeping 0 to 19 of its 20 words: Word pairs the row every time, down to
  nothing in common. It marks each cell's words inside the cell's paragraph (`[-five words-][+five words+]`), and the
  paragraph mark is not marked.
  - docx4j (0.15) deleted the row and reinserted it at 0, 1 and 2 of 20, and at 1 of 16.
- Every row of a table rewritten (nothing in common, or 2 of 15 words kept): Word pairs the table, and each row by
  position. docx4j wrote the older table deleted and the newer inserted.
- A row inserted or deleted beside an edited row: Word inserts or deletes that row and pairs the edited one, down
  to 2 of its 20 words kept (10%).
  - docx4j agrees at 3 of 20 and above. At 2 of 20 it inserted both newer rows and deleted the older.
- Nothing in common (a new row inserted before a row keeping none of its words): Word pairs the older row with the
  first newer row, the new one, and inserts the second.
  - 3 rows to 5, all rewritten: the first three are paired and the last two inserted.
- So between rows that match, Word pairs rows by similarity where any words are shared, then by position, first
  with first. It inserts or deletes only the rows left over, at the end of the stretch.
- Two rows swapped: one is kept and the other deleted and reinserted, as docx4j does. Word keeps the row that comes
  first in the older document; docx4j keeps the other.
- A row moved from the top to the end is deleted and inserted, not a move.
- Empty rows inserted, filled, deleted and emptied: docx4j matches Word.

**A row's cell count changes: Word marks the cells.**
- A column appended, inserted or deleted: every row is paired.
  - The new cell is `w:cellIns`, its text inserted; a deleted one is `w:cellDel`, its text deleted; neither
    paragraph mark is marked.
  - Each cell is inserted or deleted where its column is: cells that match by content keep their places.
  - The table records `w:tblGridChange` and `w:tblPrChange`. Each cell records `w:tcPrChange`: its older width,
    and its span in a grid of both tables' column edges. A row loses a cell with `w:trPrChange`.
  - While a column's deletion is tracked, the redline's grid keeps that column.
- One row given a fifth cell: `w:cellIns` in that row only.
- A cell split in two: the first half is a cell inserted, its words moved into it from the second (moves on).
- Two cells merged (`w:gridSpan` 2): the second's words are inserted into the first, and the second is `w:cellDel`.
- A 2-column table replaced by a 4-column one with no word in common: paired. Each row's two cells are paired by
  position, the other two `w:cellIns`.
- docx4j pairs only rows of as many cells, so it replaces every row whose cell count changed: a column inserted
  wrote the table twice.
- docx4j's accept and reject already handle `w:cellIns`, `w:cellDel` and the property changes (CR-043, check 27).

**Tables.**
- Between the same unchanged neighbours, Word pairs a table with the older one, even with nothing in common and
  another shape.
- Of two older tables and one newer, the newer pairs with the one it shares words with, and the other is deleted.
  docx4j agrees.
- A table deleted or inserted whole: every row is marked, as docx4j marks it.

**Other.**
- Two cells' contents swapped: with moves on, Word marks a move between the two cells (phase 6).
- Within a cell, Word writes a run of changed words as one deletion and then one insertion, as in a paragraph
  (§3.1). docx4j alternates.

**For phase 3.** Its 0.15 was Word's paragraph threshold, and Word has none for rows or tables. Two changes would
follow Word, both for Jason (D8 below):
- (a) **Rows and tables paired as Word pairs them.** Between matching rows, by similarity where any word is shared,
  then by position, first with first; the leftover rows inserted or deleted at the end of the stretch. The same for
  tables in a changed range.
- (b) **A row whose cell count changes is paired.** Its cells are aligned by content, then by position, and the
  extra cells are written `w:cellIns` or `w:cellDel`. The grid must hold both documents' columns while a deletion is
  tracked, with `w:tblGridChange` recording the older grid so that rejecting restores it.

### 3.4 Measured: phase 4a's rounds (`dx17-cr096-w5`, `dx17-cr096-w6`, 4 December 2026)

The set-up is the same, with made-up words, and every test paragraph carries its own `w:jc`, so a reader sees which
paragraph keeps which properties.
- `w5`: a body's end (7 pairs), a cell's end (one pair, 7 cases) and the pairing measure (one pair, 33 cases).
- `w6`: a table or control among what is inserted or deleted at a body's end (10 pairs), and controls and tables
  between anchors (one pair, 5 cases).
- Word also opened docx4j's redlines of them: ca2092981's for `w5`, 9be0a173f's for `w6`.
- Each result is set beside docx4j's redline at 9be0a173f.
- Jason approved both in the VM session ("Run both"), after "yes, bridge round once 4a is built" and "(a) Bridge
  round" here.

**The last mark: 4a's forms are Word's.** There are 22 cases: 17 at a body's end, 5 at a cell's end. They cover
paragraphs appended or truncated, the last paragraph replaced, both tails changed, the only paragraph changed, and a
table or control among the tail (either way, with no paragraph in both documents, or a table and the empty last
paragraph appended or removed). In all of them, every paragraph's mark state and `w:jc` are Word's, along with the
`w:pPrChange` that records the older's properties. Three differences are in the text:
- **A last paragraph replaced** (the two last share nothing). Word deletes the older's text, then inserts the
  newer's (`-12 +12`). docx4j diffs the two and alternates word by word on the spaces they share.
- **Both tails changed, the newer's of several blocks.** Word deletes the older's blocks except its last
  paragraph's text. It puts that text, deleted, at the head of the newer's first paragraph, whose mark is inserted.
  The newer's last paragraph keeps the final mark and has only its own text inserted. docx4j pairs the two last
  paragraphs instead. The text and marks are the same either way, and so are accept and reject.
  - With an older tail P Q and a newer tail R S, Word writes `[-P]¶del`, `[-Q][+R]¶ins`, `[+S]¶`. docx4j writes
    `[-P]¶del`, `[+R]¶ins`, `[-Q and +S alternating]¶`. With a table between R and S, Word's form is the same.
  - Read as one rule: at a container's end, Word deletes the older's content up to its final mark, then inserts the
    newer's, and the final mark stays.
- **A word replaced** inside a paragraph. Word deletes, then inserts. docx4j inserts first (§3.1, phase 5).

**Controls: Word's compare loses a mark, and docx4j doesn't follow it.**
- Word writes no customXml range markup. An inserted control keeps its `w:sdt`, with its paragraphs inserted. A
  deleted control's `w:sdt` is dropped, and its paragraphs stand deleted in the body.
- Between anchors, Word leaves the control's last mark unmarked in three cases: a control inserted, a control
  deleted, and a paragraph appended at a control's end. In the last case no mark is marked at all.
- Accepting or rejecting Word's redline then leaves an empty paragraph: in a control emptied by rejecting, or in the
  body by accepting.
- At a body's end, the marks are the body's usual forms, and they match docx4j's.
- docx4j's forms round-trip exactly through docx4j-core, so they stay.
- Word opened docx4j's control markup (`w:customXmlInsRangeStart`/`End`, and `Del`) silently in all three pairs. Its
  re-save keeps every range where docx4j put it, renumbered.

**A cell deleted as a cell.** Word writes the cell's last paragraph without its properties, so rejecting would lose
the older's `w:jc`. docx4j keeps them. Both leave the last mark unmarked.

**The pairing measure.** Under it, each case is one older paragraph against one newer, between anchors.
- **Unequal lengths** (40 words against 10, s shared): Word pairs from s = 6, either way round. docx4j's Dice pairs
  from s = 4. The share is of the longer paragraph, not of both.
- **Equal lengths between 12.5% and 15%:** 4 of 30 (13.3%), 5 of 36, 6 of 44 and 7 of 50 all pair. docx4j pairs
  none of them.
- **A repeated word:** one word three times on each side (3 of 20) pairs, so repeats count.
- **Order:** four shared words (4 of 20) in reverse order don't pair. In order, they do. Word counts the words in
  common in order (a longest common subsequence), not a bag of them. docx4j pairs both.
- **Punctuation:** one word and three commas shared, of 10 words, pairs. One word of 10 alone doesn't (§3.2), so
  punctuation counts. docx4j doesn't pair it.
- **Numbers:** one word and three numbers shared (10 words and 3 numbers) pairs, in both.
- **Empty paragraphs:** a paragraph emptied keeps its mark, with its text deleted. An empty paragraph filled is
  deleted, and the new one inserted. docx4j deletes the emptied paragraph whole.
  - The two cases stand next to each other. docx4j's top-level alignment matched the newer's empty paragraph from
    the first case with the older's from the second, across the anchor between them. So that anchor is deleted and
    reinserted.
  - This is a tie in an alignment that counts an empty paragraph as much as a full one. It happens before any
    pairing, and it is open.
- **Split and merge with one half edited:** Word marks the split or the merge (one mark inserted or deleted) and the
  edited half's words. docx4j pairs the unedited half and writes the other whole (4b).

**One measure fits.** The fit used rounds 1, 2 and 5: 49 cases, 29 of them paired. These measures were tried:
- tokens: letter and digit runs; the same plus each punctuation mark; or space-delimited;
- what counts as in common: in order, or a bag;
- weight: by token, or by character;
- over: the longer, both (Dice), the shorter, or the union (Jaccard).

Only one family separates the paired cases from the unpaired:
- tokens are runs of letters and digits, and each punctuation mark;
- the tokens in common are taken in order, weighed by their characters, over the longer paragraph's characters;
- Word didn't pair at 12.9% (31 of 241 characters) and paired at 13.8% (25 of 181).

The rest of the fit:
- Counting spaces moves those bounds by less than half a point.
- Weighing by characters is what keeps §3.2's table in line with punctuation counting. A full stop weighs one
  character against a six-letter word's six.
- Every case near the bounds used six-letter words. A finer bound would need varied lengths there.

**Word opening docx4j's redlines.**
- `w5`: Word opened ca2092981's 11 redlines silently (the end pairs, the cell pair, the measure pair, and rounds 1
  and 2's structure pairs). Every revision was kept. The cell pair also gets Word's own `w:tcPrChange` and
  `w:trPrChange` bookkeeping, as in `w4`.
- `w6`: Word opened 9be0a173f's 11 redlines silently, and every count was kept.

### 3.5 Measured: the round on 4a's benchmark shapes (`dx17-cr096-w7`, 4 December 2026)

Jason: "yes" to a round on the three paragraph-level shapes 4a's benchmark showed (§4, phase 4, A to C). Five
pairs on the same base, each case between anchors (one pair for the body's end), word level, every compare option
as in rounds 5 and 6. Word ran all five silently.

**A. An empty paragraph between a paragraph and its edited version.** Word aligns paragraphs with text ahead of empty
ones.
- Older [P, empty], newer [empty, P′]: Word pairs P with P′ (one word marked). The newer's empty paragraph is
  inserted before it and the older's deleted after it. docx4j matched the two empty paragraphs and wrote P deleted
  and P′ inserted, whole.
- The same holds with P unchanged (P kept, the empty paragraph moved as an insertion and a deletion), with two empty
  paragraphs, with centred ones, with a second pair after (P empty Q against empty P′ Q′), and with a new paragraph
  inserted before.
- One form differs from a pair and whole paragraphs. Older [empty, P], newer [P′, empty]: Word deletes the older's
  empty paragraph, writes P′ with its mark inserted and its words diffed, and the newer's empty paragraph keeps the
  mark. A pair and whole paragraphs would keep P′'s mark and insert the empty paragraph. Accepting and rejecting
  give the same either way. Whether Word does this for any paragraph inserted after a pair at a gap's end, or only
  an empty one, is unmeasured; a paragraph deleted after an edited one is deleted mark and all (§3.2).

**B. An empty paragraph filled.** Between anchors, Word deletes the empty paragraph and inserts the new one, as 4a
does, in all 13 contexts:
- one against one;
- beside edited paragraphs, before, after and between;
- three words of text;
- another paragraph inserted before or after it;
- two empty paragraphs, both or one filled;
- a bold paragraph mark;
- centred;
- Heading 1;
- between unchanged paragraphs.

At the body's end, Word fills the last paragraph, its mark kept, as 4a does. So the gap the benchmark counted (an
empty paragraph deleted beside one inserted, written by 4a six times as often as Word) isn't Word filling in these
contexts. It is to be recounted after A's fix: A writes exactly that beside each paragraph written whole.

**C. A short paragraph extended.** Word deletes the short paragraph and inserts the extended one, whole, as 4a does,
in all 13 cases:
- the older's text a prefix, a suffix or spread in order, at 4%, 8.7% and 12%;
- in a body and in a cell;
- as Heading 1;
- followed by an empty paragraph that is filled;
- five in a row, in a body and in a cell, with and without a kept paragraph after them.

So Word's measure (§3.4) holds for containment too. The benchmark's pair that Word paired at 8.7% must differ in
something these pairs don't reproduce: its markup, or text that this measure counts differently.

**The benchmark disagrees** (the scoring session's reading of Word's test references, by structure only).
- Word pairs 117 paragraphs one with one below 2/15, about 0.5% of its pairings. 112 of them are in a body.
- In the body, where the shorter side's whole text is a prefix of the longer's (more than one character), Word pairs
  them in every case, 74 of 74, at ratios down to 0.5% and with as little as 2 characters shared. In cells, the
  same shape is written whole.
- The paired paragraph that set this round off has:
  - no style and direct spacing only;
  - its older text in one bold run, two trailing spaces included;
  - the added text in plain runs;
  - a tail that repeats some of the older's tokens out of order;
  - an unchanged paragraph on each side.
- No document in the benchmark has a paragraph style or numbering.
- The cause isn't known. These rounds' documents change every case, and the benchmark's change little. Other
  candidates are the run-in formatting, the style, and Word's paragraph identifiers. A rule fitted to the test
  references would be fitted to the scoring set, so the cause is for purpose-built pairs to find.
- Paragraph identifiers are ruled out. No `w14:paraId` is ever shared between a pair's two documents, and having or
  lacking one doesn't separate the paragraphs paired from those written whole.
- **Round w9** (`dx17-cr096-w9`; Jason: "yes, stage w9"). Thirteen pairs, one case each, at 8.7% unless stated.
  Word wrote every one deleted and inserted whole:
  - plain, in a long otherwise unchanged document (40 paragraphs each side), and in a short one;
  - the benchmark pair's form (a numbered run-in heading in one bold run, two trailing spaces, the added text in
    plain runs repeating the number and two of the heading's words, direct spacing), in a long document, in a short
    one, and among eight other paragraphs replaced;
  - each of those features alone;
  - followed by an empty paragraph that is filled;
  - English words;
  - 2%.

  The cell case was written whole too. So none of these is the cause. The probes' base is in compatibility mode 15
  with no `w:rsids`. What is left: the documents' settings, or the Word, its version, platform or options, that made
  the benchmark's references.
- **How the benchmark was made** (its own records):
  - Every file is Word for Mac 16.115.1's, driven by AppleScript: the older by rejecting every change of a markup,
    the newer by accepting them, and the reference by Compare Documents. Only the author and target are given, so
    every other compare option (granularity, formatting, moves) is Word for Mac's own default or saved setting, and
    unrecorded.
  - Every file is in compatibility mode 14 (these rounds' probes: 15).
  - A pair's two documents share their `w:rsidRoot` and most of their `w:rsids` table, as two saves of one markup.
    No paragraph keeps its rsid across them.
  - The paired prefixes and the one-symbol ones written whole don't differ in any of this.
  - The options visible in the references: word-level granularity (no boundary falls inside a word), moves detected,
    and formatting tracked (`w:rPrChange`, `w:pPrChange`), as in the rounds. The rest (case changes, white space,
    fields and so on) leave no trace and are unrecorded.
  - The references hold no `w:cellIns` or `w:cellDel` and no table, row or cell property change. A row inserted or
    deleted is a `w:ins` or `w:del` in its `w:trPr`. Word on the VM writes cell insertions and deletions (§3.3, D8).
  - So two differences from the rounds remain: the platform and build, and these settings. Compatibility mode 14 and
    a shared `w:rsids` table can be tried on the VM's Word; the platform needs Word for Mac.
- **The benchmark's rsids**, from all 685 test pairs:
  - Each document is one save that restamped everything. Every paragraph's `w:rsidR` is one session of its own.
    `w:rsidRDefault` is a second session where the paragraph has runs, else the first.
  - Runs carry no rsids, and there is no `w:rsidP`. Rows and the section carry the first session; the section's
    `w:rsidSect` is a shared entry.
  - The `w:rsids` table holds 10 shared entries and 3 of the document's own, sorted, one of the own entries unused.
  - So the rsids never mark which paragraphs correspond. Only the shared root and table relate the two documents.
  - Microsoft documents rsids as there "to facilitate comparing and merging documents" (`Options.StoreRSIDOnSave`).
    Their documented use is in Combine, and whether Compare uses them is not documented.
- **Round w10** (`dx17-cr096-w10`; Jason: "stage w10. i expect rsid values are important!"). One body of cases, the
  same text in nine pairs:
  - the cases: E1 to E3 a paragraph extended from a prefix at 8.6% and 2%, plain and in the benchmark's form; M1 to
    M4 one against one at 14% to 19%; F1 and F2 an empty paragraph filled; C1 E2 in a cell;
  - the variants:
    - compatibility mode 14, with no rsids, the benchmark's exact pattern, one shared session on all content, a
      realistic edit history (the shared session on what the two share, the newer's added runs in a session of its
      own), an unrelated root, and the tables alone;
    - mode 15, with none, the benchmark's pattern, and the edit history.
  - Word on the VM decided every case alike in all nine. E1 to E3 were written whole and M1 to M4 paired. F1 and F2
    were deleted and inserted, and C1 was written whole in its cell's form. Only how it split one inserted
    paragraph's runs differed.
  - So on Windows neither the compatibility mode nor the rsids, the benchmark's pattern included, changes Compare's
    decisions. What is left is the platform: Word for Mac 16.115.1's Compare, with whatever options its AppleScript
    compare takes by default, decides differently from Word 365 for Windows on extended paragraphs, on paragraphs
    just above 2/15, and on empty paragraphs filled. (Ruled out since: Word for Mac decides the probe pairs as
    Windows does, §3.7, and Windows decides the benchmark's own files as the Mac references do, §3.9.)
- For phase 5: of the stretches of one paragraph against one that Word writes whole, 293 measure 2/15 or more,
  most of them cells of one to three words, mostly numbers and dates. This measure splits them at their punctuation
  and finds 20% to 70% shared, where Word counts each as one word and finds nothing shared.

### 3.6 Measured: phase 4b's round on splits and merges (`dx17-cr096-w8`, 4 December 2026)

Jason: "yes to all 3", the first being round w8. Seven pairs on the same base, each case between anchors (one pair
each for the body's end), word level, every compare option as before. There were 7 open jobs of 0aa32a5ff's
redlines. Word ran all 14 silently, and in its re-saves of docx4j's redlines kept every insertion, deletion and
`w:pPrChange`.

**The later part decides.** S1 to S4 (§3.4) had one word of ten edited in one half. Here k words of ten are
replaced:

| Case | Word | The later part against its slice |
|---|---|---|
| Split, the second half edited, k = 1 (S2) | split | 0.90 |
| Split, the second half edited, k = 2 to 8 | the first half paired, the second inserted whole | 0.80 and below |
| Split, the first half edited, k = 3 and 5 | split | 1 |
| Split mid-sentence (one full stop, the first part given one) | split | 1 |
| Split, a word of each half replaced (one sentence, or two) | split | 0.90 |
| Merge, the second paragraph edited, k = 2, 4, 6 | the first paired, the second deleted whole | 0.80 and below |
| Merge, the first paragraph edited, k = 3 | merge | 1 |

- Every part after the first must be found in its slice at more than 0.80 and at most 0.90, by §3.4's measure over
  the longer of the two. The first part need only pair: with five words of ten replaced (0.5), it is still a split.
- Round 2's case with both halves edited fits: its later part measures 0.48.
- The adjacency reading is out: a split mid-sentence, where the older's one full stop would be kept after the deleted
  text, is a split.
- 4b's 2/3 split k = 2 and 3 and merged k = 2, where Word doesn't. With the first half edited at k = 5 it doesn't
  split, where Word does.

**Shapes.**
- Halves of very unequal length (3 words and 30, either way round): a split, as 4b writes it.
- Three parts: a split in three, as 4b writes it.
- Three sentences into two paragraphs, the third deleted: not a split. Word keeps the first sentence, moves the second
  to a new paragraph (`w:moveFrom`/`w:moveTo`) and deletes the third. Without moves that is a pair and a paragraph
  inserted whole. 4b wrote a split, because it measured the second part's slice only as far as the tokens it shares
  (§4, 4b); measured to the paragraph's end, the second part is 0.5 and isn't one.
- A paragraph inserted between the parts: still a split. The first part's mark is inserted, the new paragraph is
  inserted whole, and the second part keeps the mark. 4b wrote a pair and two paragraphs inserted whole.
- The older's next paragraph changed, sharing two words of ten with the second part: Word splits and deletes that
  paragraph whole. 4a's pairing paired the second part with it first, so 4b couldn't.
- The boundary between two paragraphs moved back a sentence, and a paragraph of eight short sentences split into
  eight: Word writes both as moves (phase 6).

**Properties, ends and cells: as 4b writes them.**
- A split's earlier part keeps its own `w:jc`, and the last part keeps the older's mark with a `w:pPrChange`. A
  merge is the mirror.
- A split and a merge of the body's last paragraph, and in a cell's last paragraph and before a kept one, give Word's
  mark states.

### 3.7 Measured: Word for Mac on the probe pairs (4 December 2026, for reference; D9)

The 50 purpose-built pairs of rounds w1, w2, w5, w7, w8, w9 and w10 (all but the table rounds), the base stripped of
its media, went through Word for Mac 16.115.3's Compare Documents. The benchmark's references are 16.115.1's. It ran
unattended, over ssh from this machine, through the benchmark's own AppleScript driver; the set-up is in the
portfolio's `docs/word_for_mac_automation.md`. All 50 compared. Windows Word stays the target (D9); this shows where
Mac decides differently.

**The same as Windows:**
- the pairing measure: §3.4's cases, and one against one at 14% to 19%;
- splits and merges, and their edit limit (§3.6);
- properties, the body's and a cell's end, cells and columns;
- round 1's tables and structure;
- a paragraph extended from a prefix, written whole at 2% to 12% in every form w7, w9 and w10 tried.

**Different:**
- **An empty paragraph filled.** Mac fills it: the empty paragraph keeps its mark and the new text is inserted
  into it, in all 14 contexts of w7 and in w9's and w10's. Windows, and docx4j, delete it and insert a new one. This is
  the benchmark's shape B (§4, 4c's benchmark): Mac's behaviour, not Windows'.
- **Order.** Mac writes a run of whole paragraphs inserted first and deleted after, and inside a paired paragraph an
  insertion before the deletion it replaces. Windows writes both the other way round. docx4j writes whole
  paragraphs as Windows does, and inside a pair as Mac does (phase 5).
- **An empty paragraph between a paragraph and its edited version** (§3.5, A). Both pair the two, but the marks
  mirror. Older [P, empty], newer [empty, P′]: Mac deletes P′'s mark and the trailing empty paragraph keeps it;
  Windows keeps P′'s and deletes the empty one's. Accept and reject give the same either way.

**Not explained by the platform:**
- The benchmark's pairing of a body paragraph extended from a prefix (74 of 74) is reproduced on neither Word with
  purpose-built pairs.
- Compatibility mode and the rsids, the benchmark's exact pattern included, change no decision on Mac either; they
  only change where Word splits an inserted paragraph's runs.
- What is left is the benchmark's documents themselves, which Word for Mac made by rejecting and accepting a markup,
  or the build (16.115.1 against 16.115.3).

### 3.8 Read for phase 5: Word's words in rounds 1 to 8 (4 December 2026)

No new round: Fable read Word's redlines of rounds 1, 2, 3, 5, 6, 7 and 8 (43 pairs) for where each `w:del` and
`w:ins` starts and ends. Three things in them go beyond §3.1 and §3.2:
- **Punctuation is a token of its own,** not attached to the word before it. `1,000` → `10,000` is
  `[-1-][+10+],000`, `10:30` → `11:30` is `[-10-][+11+]:30`, and `legal@example.com` → `notices@example.com` is
  `[-legal-][+notices+]@example.com`.
- **Word aligns on words, not on spaces or punctuation.** In a cell, `romavo fitute busoti tebubu mapika` against
  `busoti datufo nunizo zelavu tulutu` (round 3), Word keeps `busoti `. An alignment counting every token keeps the
  four spaces instead: four matches beat two. That is what docx4j does, and why it alternates word by word.
- **Between two matched words, everything is one change:** one deletion, then one insertion. Punctuation or spaces
  that both sides have inside that stretch aren't kept: `gotota, lagufe` → `bebeni, mitemo` is
  `[-gotota, lagufe-][+bebeni, mitemo+]` (round 5), and `21.00` → `22.50` is `[-21.00-][+22.50+]` (round 1). Only
  what the two sides share at the stretch's start and end stays out of it: `[-January-][+February+] 2025`,
  `Supplier[+, as notified+].`, `e.[-g.-]`. A matched word still matches when what follows it differs.
- One case contradicts the rest (M5, round 2): `of merchantable quality and that they conform to the specification
  in every respect.` against `of satisfactory quality.`, with a new paragraph after it. Word replaces the whole
  stretch and doesn't keep `quality`, where round 5 keeps a word in the same shape. The deleted tail is longer here
  (10 words against 3), and the new paragraph after it shares the tail's words. Which of these matters is for a round.

### 3.9 Measured: Windows Word on the benchmark's own dev files (5 December 2026)

The benchmark's scoring session had the VM's Word compare the 48 dev pairs, the files byte for byte. It used Word
16.0.20326.20318 with the rounds' call (`CompareDocuments`, every parameter given: word level, all ten Compare
flags on, destination new). Jason chose that script for the run. Five pairs were run twice before the 48, and all three
runs agree in every paragraph's mark and words. Aggregates only here (D6).
- **Windows Word against the Mac references:** 99.66 on dev (insertion F1 0.997, deletion F1 0.995, fidelity
  0.998), the lowest pair 97.63. The two Words decide these documents alike.
- **Below 2/15:** Windows pairs all 7 of the Mac references' pairings, in the same paragraphs. They include a
  paragraph extended from a 2-character prefix (0.9%), and a paragraph cut to its first 71 characters of 856
  (8.3%). Windows pairs one more, at 12.9%. It writes whole what the Mac references write whole: 9 body prefixes of
  one character, and 6 cells.
- **13.3% to 15%:** of the 21 paragraphs docx4j pairs there, Windows pairs the same 8 as the Mac references and
  writes the same 13 whole. At 15% to 20%, Windows pairs 41 of 52 and the Mac references 43.
- Every pairing in the Mac references is also one of Windows'.
- docx4j at bbcc0f209 scores 93.97 against the Mac references and 93.99 against Windows'.

**So the platform isn't the cause** (§3.5, §3.7); nor are the build or the compare settings. Windows Word decides
the benchmark's documents as the Mac references do. It decides the purpose-built pairs of rounds w7, w9 and w10
otherwise: an extension from a prefix written whole at 2% to 12%, and every pair at 13.3% to 15% paired (§3.4). So
whatever decides it is in the documents: the paragraphs' context, the document's size, their neighbours, or how the
files were made (Word rejecting and accepting one markup). The way to find it is to vary dev pairs through Word,
cutting a document down until Word stops pairing. Dev is the tuning split, so that doesn't fit the test
references. Until then the pairing measure stays as fitted (§3.4).

### 3.10 Round w11: what phase 5 left provisional (5 December 2026)

Seven compare pairs and five phase 5 redlines opened, on Word 16.0.20326.20318 (`dx17-cr096-w11`, Jason: "Yes, stage
w11 (Recommended)"). Every job ran clean, and the controls were silent. docx4j's redlines are a0c3cead0's (6c0c6b7a6's
code), the same on every pair as c79b42982's. Each case lies between anchors that name it.

| Pair | Paragraphs | Differ from Word |
|---|---|---|
| m5w11 | 23 | 6 (M5) |
| ties11 | 15 | 2 (ties) |
| delims11 | 49 | 4 (tab, break, both soft hyphens) |
| scripts11 | 19 | 3 (Thai, katakana; Devanagari in runs only) |
| han11 | 61 | 20 (pairing) |
| fmt11 | 19 | 1 |
| cut11 | 18 | 9 (cuts; one alignment defect) |

1. **M5 is a threshold.** The shape: one kept word between a one-word replacement and a deleted tail.
   - Word keeps the word with a tail of 1, 2, 3 or 5 words. With 8, 10 or 12, and with M5's own 10, it absorbs the word
     into one deletion and one insertion.
   - A new paragraph after the case, related or not, changes nothing. So the tail's length decides, not its shared
     words.
   - 6 and 7 are unmeasured. So are the general rule's terms (the kept length, the changes' sizes on each side, an
     insertion instead of a deletion), which are for a round.
   - docx4j keeps the word in every case.
2. **Ties go late.** Word keeps the earlier of two equal words and puts the change as late as it can:
   - `siduvo siduvo` loses its second;
   - `kilo kilo kilo` → `kilo lima kilo` replaces the middle one.

   docx4j puts both changes first. The other five tie shapes are exact: a list item added, a word deleted before the
   full stop, a comma between two insertions and between two deletions, and a word inserted at the start.
3. **Delimiters: 20 of 24 exact.** These provisional rules are now measured:
   - the no-break space is a delimiter;
   - U+2019 inside a word or at its edge belongs to the word;
   - quotes, an en dash with or without spaces, a spaced hyphen, the underscore, `%`, `°` and an emoji are each a
     token;
   - full-width digits are one digit run;
   - a case-only change is a change;
   - a doubled space, and a space added at the end, are inserted spaces;
   - `3rd`, `U.S.A.` and `1,234.50` split as phase 5 splits them.

   They differ in four cases:
   - **A `w:tab` or a `w:br` in a changed stretch** belongs to it: Word writes one deletion and one insertion, each
     holding it. docx4j keeps it as matched, between two changes.
   - **A `w:softHyphen` element** doesn't split a word. Word replaces `data­base` whole; docx4j splits at the element.
   - **The U+00AD character** does split one. Word keeps `data­` and replaces `base`; docx4j keeps U+00AD in the
     word (`WordTokens.continues`).
4. **Scripts.**
   - Exact: Arabic, with and without diacritics; Hebrew; a Latin word inside Japanese; a Han word after katakana.
   - Devanagari has the same marks, but Word's kept text is in more runs.
   - They differ in two places:
     - **Thai:** Word breaks words. It keeps `กฎหมาย` and replaces `ไทย`; docx4j replaces the whole run.
     - **Katakana with the prolonged sound mark:** `コーヒー` → `コーラ` keeps `コー` in Word. The half-width form,
       `ｺｰﾋｰ` → `ｺｰﾗ`, is replaced whole. docx4j replaces both whole. The rule isn't clear from two cases.
5. **Han and kana pairing: the provisional ruling is contradicted.**
   - Word writes every 20-character sentence whole, Han and hiragana alike, from 1 to 20 characters replaced and 17
     replaced together.
   - It pairs three unrelated real sentences of 6 to 16 characters. One shares only the full stop; another shares the
     full stop, `是` and `的`.
   - Round 2's 15-character sentence with one character changed is paired too.
   - In every pair Word replaces a Han run whole, never a character.

   So counting Han and kana per character (phase 5's ruling) pairs what Word writes whole. Counting a run as one token
   writes round 2's sentence whole, which Word pairs. Neither fits.

   As one token, the full stop's one character against the longer paragraph is paired at 1/16 (6.3%) and not at 1/21
   (4.8%). That is far below the 2/15 fitted on Latin text (§3.4). The documents' language settings are the same in
   round 2 and here (`en-US` throughout).

   For a round:
   - a Han run of 12 to 24 characters with one replaced;
   - real text against random characters;
   - `w:lang w:eastAsia="zh-CN"`.

   docx4j now pairs every H and K case, pairs two of the three unrelated sentences, and writes the third whole.
6. **Formatting: 8 of 9 exact.**
   - Exact: a word made bold or not, with the older in one run, split elsewhere, or already split around it; a
     changed word half bold; a word changed and made bold; italic beside a change; a field inside a changed stretch.
   - **A changed stretch crossing a bold word** is one deletion and one insertion in Word. docx4j keeps a space at the
     formatting boundary and alternates.
7. **Cuts.**
   - Word pairs a body paragraph cut to its first sentence (8%), or to its first three words (2%), whether its
     neighbours are short or long. It keeps the prefix and deletes the rest. docx4j writes each whole.
   - Word writes whole a cut to two characters, an extension from a two-character prefix, and a cut in a cell, as
     docx4j does.

   So purpose-built cuts now show what §3.9 saw the benchmark's references do, for cuts; extensions still don't.

   **A docx4j defect, not a rule:** two cases met in a 2-character paragraph, `Ab`, on both sides of an anchor.
   docx4j matched them across the anchor, deleting and reinserting the 127-character anchor to keep 2 characters.
   Count-based paragraph alignment breaks the tie; Word keeps the anchor.
8. **Opens.** Word opened all five docx4j redlines without a repair, and its saves keep their marks. It joins two
   adjacent insertions with different formatting into one `w:ins`; the text is identical.

### 3.10a A typed list number is a label (the benchmark session's Word rounds, 5 December 2026)

The benchmark session cut one of its dev pairs down through Windows Word, in two rounds at Jason's word in its own
session, to find why Word pairs an extension at 0.9%.
- **The paragraph:** the older paragraph is a typed list number alone (`2.  `), and the newer adds a sentence.
- **Paired, the number kept:** Word pairs them, with the number kept and the rest inserted. It does so whatever the
  spaces, run boundaries, formatting, identifiers, paragraph properties or the rest of the document. It does when the
  document is cut to the paragraph before, the paragraph itself and the next.
- **Written whole:**
  - the number replaced by a two-letter word;
  - no number at all;
  - the paragraph with no paragraph before it.
- **Only the number kept:** where the older also has the sentence's first two words, Word keeps the number and
  deletes and reinserts those two words with the rest.

So a leading typed number acts as a label of its own. When the labels match, the paragraph is paired and the rest
compared alone. A third round (5 December 2026, at Jason's word in the benchmark session) settled its two conditions:
- **The label** is a number or a letter followed by a full stop (`2.`, `b.`). Its value and its sequence don't
  matter, and it may repeat the one before. A bracketed label (`(b) `) doesn't count, nor does a word.
- **The paragraph before must be unchanged,** any text; it needn't be a list item. In this round the empty paragraph
  before was the document's first. Nothing anchored it, so Word didn't match it, and the label paragraph was written
  whole. That is the case of no paragraph before. An unchanged empty paragraph that is itself matched does count:
  round w13 (§3.12) pairs a label after one.

### 3.11 Round w12: the rest of phase 5's provisional rules (5 December 2026)

Five compare pairs on Word 16.0.20326.20318 (`dx17-cr096-w12`, Jason: "go ahead with the phase 5 revision as you
proposed", and for the cuts pair "round w12 should also run the cuts pair"). Every job ran clean, and the controls
were silent. docx4j's redlines are 452434873's (5b). Paragraphs differing from Word's: m5w12 14 of 53, han12 10 of
44, thai12 6 of 13, kata12 3 of 21, cut12 6 of 15.

1. **M5 is Word's 2/15, inside a paragraph.** A stretch of kept words between two changes is kept only if its words
   are more than 2/15 of the longer side of the region it would join: the kept words with the changes on both sides.
   Otherwise the region is one deletion and one insertion. Every case fits (26 here, w11's 10, round 2's M5):

   | Kept | Around it | Longer side | Ratio | Word |
   |---|---|---|---|---|
   | 1 | 1 replaced, 4 or 5 deleted | 6, 7 | 1/6, 1/7 | kept |
   | 1 | 1 replaced, 6 to 12 deleted | 8 to 14 | 1/8 and less | absorbed |
   | 2 | 1 replaced, 5 or 8 deleted | 8, 11 | 2/8, 2/11 | kept |
   | 2 | 1 replaced, 12 deleted | 15 | 2/15 | absorbed |
   | 3 | 1 replaced, 8 to 16 deleted | 12 to 20 | 3/20 and more | kept |
   | 1 | 2 replaced, 3 deleted / 5, 8 deleted | 6 / 8, 11 | 1/6 / less | kept / absorbed |
   | 1 | 4 replaced, 3 to 8 deleted | 8 to 13 | 1/8 and less | absorbed |
   | 1 | 1 replaced, 3 or 5 inserted / 8, 12 | 5, 7 / 10, 14 | | kept / absorbed |
   | 1 | 3 or 5 deleted before, 1 replaced after / 8, 12 | 5, 7 / 10, 14 | | kept / absorbed |
   | 1 | 1 replaced before, 3 replaced after / 8 | 5 / 10 | | kept / absorbed |

   - Exactly 2/15 is absorbed, where a paragraph pair at exactly 2/15 is paired (§3.4).
   - Whether Word counts words or characters can't be told here: every made-up word has six letters.
   - docx4j keeps every stretch.
2. **Han and kana: one token a run, for pairing too.** Phase 5's per-character counting is wrong.
   - A 16-character run with one character changed and no full stop is written whole, though 15 of its 16
     characters are shared.
   - With the full stop shared, Word pairs runs of 12, 14, 16, 17 and 19 characters, real sentences of 12 and 15,
     hiragana of 12 and 16, and two 10-character sentences with one changed. It writes whole runs of 18, 20 and 24,
     real sentences of 20 and 22, hiragana of 20, and unrelated real sentences of about 20.
   - `w:lang w:eastAsia="zh-CN"` changes nothing; nor does real text against random.
   - In every pair Word replaces a Han run whole.

   Counted as one token, the full stop's one character against the longer paragraph's characters gives a cut between
   1/19 (whole) and 1/18 (paired). That fits every Han and kana case of rounds 2, w11 and w12 but one, the
   19-character run, which Word pairs at 1/20. It is not the 2/15 of Latin text (§3.4), and the cause is unknown.
   docx4j pairs all ten that Word writes whole.
3. **Thai: Word breaks words by a dictionary.**
   - It replaces `ผู้ซื้อ` whole inside its compound, `สามสิบ` as one unit, and `จันทร์`, `กรุงเทพ` and
     `โดยเร็ว`; it inserts `ไม่` alone. docx4j replaces whole runs.
   - Java's own breaker (`BreakIterator`, Thai) gives Word's units in 5 of 7 cases (w11's included). It splits the
     two compounds finer (`ผู้|ซื้อ`, `สาม|สิบ`), marking less than Word.
4. **Katakana: the prolonged sound mark ー ends a unit** in the full-width form.
   - `コー|ヒー` → `コー|ラ`, `サー|バー` → `サー|ビス` and `デー|タ` → `デー|ト` each keep their first unit.
   - Words with no ー (`テスト` → `テキスト`, `プログラム` → `プログラミング`) are replaced whole, as docx4j does.
   - The half-width mark ｰ doesn't end a unit (`ﾃｽﾄ`, and w11's `ｺｰﾋｰ`). A middle dot splits, as built.
5. **Cuts: whole sentences, not a word count** (R15 as built is wrong at its edges). Word pairs a body paragraph with
   one whose text is exactly its first or last whole sentence(s):
   - cut to its first sentence of two words: paired;
   - cut to its last sentence: paired;
   - extended from its first sentence: paired (5b writes it whole);
   - cut to its first sentence at 15%: paired.

   It writes whole:
   - a cut in mid-sentence, 9 words, no full stop (5b pairs it);
   - a cut to a middle sentence;
   - a cut to one long word.

   w11's agree: a cut to `Ab` (no full stop) and an extension from it are whole. A cell's cut is whole (w11).

### 3.12 Round w13: the paragraph before (5 December 2026)

Two compare pairs on Word 16.0.20326.20318 (`dx17-cr096-w13`; Jason: "Word round, then 5d (Recommended)"), all
clean. Each case is an anchor, B (the paragraph before), X (the paragraph measured) and an unchanged paragraph after.

| X | B unchanged | B empty, unchanged | B one word edited | B rewritten | B inserted | B deleted | none (body start) |
|---|---|---|---|---|---|---|---|
| cut to its first sentence (2 or 9 words) | paired | paired | whole | whole | whole | whole | whole |
| extended from its first sentence | paired | paired | whole | whole | whole | whole | |
| cut to its last sentence | paired | paired | paired | paired | paired | paired | |
| typed label (`N.  `, `b.  `) extended | paired | paired | whole | whole | whole | whole | |

docx4j (5c) pairs every first-sentence and extension case, and writes every label whole.

- **A first part needs an unchanged paragraph directly before it.** Empty counts, if it is itself unchanged; a
  paragraph edited by one word doesn't, and nor does an inserted or deleted one, or none. This confirms the benchmark
  test split's separator (§4 phase 5, after 5c) on purpose-built pairs.
- **A last part doesn't.** A paragraph cut to its last sentence is paired whatever comes before. It ends where the
  older ends, against the unchanged paragraph after, which every case here had. That this is its anchor is
  unmeasured.
- **A typed label** follows the first part's condition, as §3.10a found on the benchmark's own document.
- **Where a last part follows an inserted paragraph,** or a rewritten one, Word writes the older's deleted head in
  the inserted paragraph, before its mark. docx4j writes it at the head of the paired paragraph. The text is the
  same either way.

### 3.13 Round w14: how Word writes inserted and deleted content (5 December 2026)

Sixteen compare pairs on Word 16.0.20326.20318 (`dx17-cr096-w14`; Jason: "Word round, then fix (Recommended)"), the
invented-text reproductions of §4 phase 5's older defects. All ran clean, and Word opened every package without a
repair. In each, Word keeps the content whole inside its mark, and carries the parts it needs into the redline:

| Content | Word's redline | docx4j (a9541f850) |
|---|---|---|
| a math paragraph inserted or deleted | each `m:r` holds `w:ins`/`w:del` around its `m:t`, as docx4j writes it (Word's own form; the schema has no place for it); and each structure's `m:ctrlPr` holds an empty `w:ins`/`w:del` | the runs as Word; no `m:ctrlPr` marked, so a structure can't go on reject |
| a math structure replaced | the old structure deleted and the new inserted, each `m:ctrlPr` marked | both marks in one `m:r` |
| note references in inserted or deleted text | the reference runs inside the `w:ins` or `w:del` | dropped |
| an embedded object's `mc:AlternateContent` deleted | `w:del > w:r > w:object` (the Choice's VML and OLE object, no `mc:AlternateContent`); the workbook and image carried | an empty `mc:Choice`, no Fallback, no parts |
| a VML text box deleted (or replaced) | `w:del > w:r > w:pict`, its own paragraphs marked deleted, mark and text | gone |
| a VML text box inserted | `w:ins > w:r > w:pict`, its paragraphs marked inserted | the `w:pict` run unmarked |
| a simple field deleted | a complex field inside `w:del`: `fldChar` begin, `w:delInstrText`, separate, the result as `w:delText`, end | unwrapped: the result's text only |
| a simple field inserted | a complex field inside `w:ins`, with `w:instrText` | the result marked inside `w:fldSimple` |
| a chart deleted | `w:del > w:r > w:drawing … c:chart r:id`; the chart part, its relationships and its workbook carried | no `r:id`, no parts |
| a SmartArt diagram deleted | `w:del > w:r > w:drawing … dgm:relIds r:dm r:lo r:qs r:cs`; the data, layout, quickStyle, colors and drawing parts carried | no relationship attributes, no parts |

Strict inputs (the object, the chart, the diagram) give the same as Transitional. So the math "schema error" is
Word's own form. The math defect is only the structures' `m:ctrlPr`, which leaves seven defects to fix.

### 3.14 Round w15: how Word finds and writes moves (5 December 2026)

Eight compare pairs on Word 16.0.20326.20318 (`dx17-cr096-w15`; Jason: "start phase 6", then "Yes, stage w15
(Recommended)"). There are about 58 cases, each between anchors, at word level, with every compare option on. All
ran clean. docx4j's redlines of the same pairs (dbf6ad69f) are set beside Word's. Read with Word's moves taken as
deletions and insertions, they are the same in four pairs. In the other four, only six cases differ (D4, M3, ME, S3,
C1, C2), each noted below.

**Whole paragraphs: when Word writes a move.**
- **The text must be identical.** A paragraph moved with one of its 20 words replaced, a word inserted or deleted,
  or its first or last word replaced is deleted and inserted whole, not moved (E1 to EL). That is docx4j's redline
  today.
- **Formatting may differ.** A moved paragraph with a word made bold, or centred, is a move. The change is recorded
  on both sides, each in the newer's form: the `w:moveFrom` side's run is bold too, with a `w:rPrChange` (EB). Both
  paragraphs are centred, each with a `w:pPrChange` (EC).
- **No shortest length.** Paragraphs of 1, 2, 3, 5, 8 and 40 words, three two-letter words and a single
  twenty-letter word are all moved (L1 to L8).
- **Any distance, either way:** down or up past three paragraphs, down past twenty-five, and past a table (D1 to D3,
  CT).
- **The side holding more text stays; the rest moves.**
  - Two paragraphs swapped, 5 and 30 words: the short one moves (D5).
  - Three paragraphs of 15 words moved past three of 14: Word keeps the 15-word ones in place and writes the three
    14-word paragraphs as moved, the other way (M3). Five of 15 words past three of 14: the three move (M5). Two of
    15 past three of 14: the two move (M2).
  - The same holds with one of the three edited: the edited one stays, paired, and its edit is marked (ME).
  - Two paragraphs of equal length (140 characters each) swapped: the older's first stays and the second moves up
    (D4). Two rows swapped keep the older's first too (§3.3).
  - So Word keeps the most text it can in order and moves what's left. A tie keeps the older's first.
  - docx4j keeps the other side in D4, M3 and ME.
- **A move outranks a pairing.**
  - At the moved paragraph's old place, the newer has a paragraph sharing 3, or 10, of its 20 words. Word inserts
    that paragraph whole and moves the original (C1, C2). docx4j pairs the two, so the original is inserted again at
    its new place.
- **Copies aren't moves.**
  - A paragraph kept, with a copy added three paragraphs on: kept, and the copy inserted (C3).
  - A paragraph present twice, the first removed: the first deleted, the second kept (C4).
- **Only within the body.** A paragraph moved into a table cell, out of one (the cell's last paragraph), or into a
  cell whose one paragraph is deleted is deleted and inserted, not moved (C7 to C9). Round w3's moves stayed inside
  one row: two cells' contents swapped, and two words carried into an inserted cell (§3.3).

**Whole paragraphs: how Word writes a move.**
- **One range per run of paragraphs that sit together, in the same order, on both sides.**
  - Two, three or five moved together are one range, named once (M2, M3, M5), an empty paragraph among them included
    (MZ).
  - A paragraph in between on either side splits the range, as do a reversed order and a new paragraph inserted
    between them at the new place: two paragraphs gathered from either side of a third (MG), the middle of three
    deleted (MD), three reversed (MR, three ranges), two sent to different places (MS), and the inserted one (MN).
- **Markup, for a range whose marks move:**
  - each paragraph's mark is `w:pPr/w:rPr/w:moveFrom` (or `w:moveTo`);
  - its runs are inside `w:moveFrom` (or `w:moveTo`);
  - `w:moveFromRangeStart` (`w:id`, `w:author`, `w:date`, `w:name`) stands in the first paragraph, after `w:pPr` and
    before the `w:moveFrom`;
  - `w:moveFromRangeEnd` stands after the last paragraph, at body level;
  - the `w:moveTo` side is the same;
  - where the next paragraph starts another range, Word writes the end inside it, after that range's start (MD,
    MR, MS, MN).
- **Names:** `move` and a number, the same on both sides of a move. Word numbers its moves in sequence from a base
  of its own (`move247381752`, `…753`). Every `w:id` is unique, as for any revision.
- **At the body's end, a mark doesn't move.**
  - A paragraph moved to be the body's last: its old mark is deleted (`w:del`, not `w:moveFrom`). Its text is still
    `w:moveFrom`, and the range ends inside the paragraph. The paragraph it follows has its mark inserted, and the
    moved paragraph, now last, keeps its mark unmarked (X1). That is phase 4's last-mark rule (R2) applied to the
    moved mark.
  - The body's last paragraph moved to its start: the moved paragraph's mark is inserted, the new last paragraph's
    mark deleted, and the old last's mark unmarked (endfirst15).
  - Elsewhere, docx4j's marks in these cases are already Word's (moves read as deletions and insertions).

**Sentences and phrases: partly measured.** A move inside a paragraph is written inline:
`w:moveFromRangeStart`, `w:moveFrom` around the runs, `w:moveFromRangeEnd`, all inside the paragraph. A space beside
it is a separate deletion or insertion.

| Case | Word |
|---|---|
| the boundary between two paragraphs moved back a sentence (S1; also w8's R1) | moved |
| two sentences of a paragraph swapped (S4) | moved; the spaces deleted and inserted beside it |
| a sentence taken from the middle of a paragraph to a new paragraph three on (SN; also w8's E1) | moved; the new paragraph's mark inserted |
| a paragraph appended to the paragraph three on (SP) | moved; its mark deleted, a space inserted before it |
| a sentence moved from the end of a paragraph to the end of the paragraph three on (S2) | not moved: deleted from one, inserted into the other |
| a sentence moved from the middle of a paragraph to its end (S3) | not moved; and Word deletes the earlier full stop (`misebe[-. Pafema … somafu-].`) where docx4j deletes the later one |
| a phrase of 1, 2, 3 or 5 words moved within a sentence of 31 to 35 words (SK1 to SK5) | not moved |

- Every case moved has a whole sentence or a whole paragraph on one side.
- Every case moved either stays within one stretch of changed paragraphs (S1, S4), or has a whole paragraph,
  inserted or deleted, on one side (SN, SP).
- S2 is a whole sentence between two paired paragraphs, three apart, and isn't moved. The phrases aren't sentences.
  S3's deleted and inserted text differ by where the full stop falls.
- What decides between a sentence and a length, and between one stretch and two, is not yet measured. A further
  round would pin it.

### 3.15 Rounds w16 and w16b: moves inside paragraphs and tables (5 December 2026)

Word 16.0.20326.20318. `dx17-cr096-w16`: 5 pairs, about 40 cases (Jason: "w16 first, then build all", D12).
`dx17-cr096-w16b`: one pair of 13 cases (Jason: "Yes, run w16b with w16 (Recommended)"), added when the benchmark
session's count of the Windows references (below) suggested that a move between paragraphs needs other edits at
both ends. All ran clean. docx4j's redlines of the same pairs (dbf6ad69f) are set beside Word's. Read with moves as
deletions and insertions, they differ only where a delimiter falls (below), in one split and merge (R7), and in the
order of one swap's two marks (T4).

**Within one paragraph: whole sentences move, phrases don't.**
- Two sentences swapped move, at any length: 2, 3, 5 and 10 words, a question, and 3 against 15 words, where the
  shorter moves (U2 to U5, UQ, U4; T5 in a cell; S4 of w15).
  - The spaces are separate: `[>B.>][+ +]A.[- -][<B.<]`.
- Reorderings of three or four sentences move where the moved text is a whole sentence: 2 1 3, 3 1 2, 2 3 1 and
  1 3 2 4 (O213, O312, O231, O1324).
- Two sentences moved together are two ranges, one per sentence. The space between them is inside the first
  (UT).
- A phrase moved within its sentence is not a move, at 1 to 20 words, ending at a comma or not, with another word of
  the paragraph edited or not (SK1 to SK5, U8, U12, U20, UC, KP).
- A moved sentence with a word changed is not a move (UE).
- 1 3 2 (O132, w15's S3) and 3 2 1 (O321) aren't moved. In O132, Word keeps the paragraph's last full stop, so the
  deleted and inserted text is no longer a whole sentence: `rapibi[-. Fifulo … zegeni-].` docx4j keeps the other
  full stop. KS, the same with a word of the first sentence edited, isn't moved either; there Word keeps the first
  full stop (`gagunu.[- Kufema … virure.-]`), as docx4j does. (Corrected after Fable's design review: this first
  read KS as keeping the last.)

**Between paragraphs: by where the text sits.**

| Case | Where the text leaves, and where it arrives | Word |
|---|---|---|
| R1, S1 | the end of one paragraph; the start of the next | moved |
| R2 | the middle of one paragraph; the middle of the next | moved, the following space inside the move |
| R9 | the end of one paragraph; the start of the paragraph three on | moved, each space separate |
| K6, K7 | a two-word run-in label at a paragraph's start; the start of the paragraph three on, with or without other edits in the two paragraphs | moved, the following space inside |
| SN, W1, W2 | a sentence (10 or 3 words) from the middle of a paragraph; a new paragraph three on | moved; the new paragraph's mark inserted |
| W3, W4 | a phrase (10 or 2 words) from the middle of a sentence; a new paragraph three on | moved |
| SP, W5 | a whole paragraph; the end of the paragraph three on | moved; its mark deleted |
| W6 | a whole paragraph; between the two sentences of the paragraph three on | moved |
| W9 | a whole paragraph; the start of the paragraph three on | **not** moved |
| S2, R3 to R6, R8, K0 to K4, K9 | a sentence (3 or 10 words) at the end of one paragraph; the end of another, one to eleven paragraphs on, with unchanged, empty or edited paragraphs between, and with or without other edits in the two paragraphs | **not** moved |
| K8 | a paragraph's tail, from mid-sentence; the end of the paragraph three on | **not** moved |
| K5 | a phrase from mid-sentence; mid-sentence three paragraphs on | **not** moved |
| R7 | a sentence of 25 words at the end of one paragraph; the end of the paragraph three on | moved as a whole paragraph: the paragraph split before it (the first part's mark inserted), the part moved with its mark, and merged into the far paragraph (that one's mark deleted) |

- Other edits in the two end paragraphs make no difference here (K1 to K4 and K6 against K0 and K7).
- What is common to the cases not moved is not yet explained. Most leave the end of one paragraph for the end of
  another; W9 and K5 don't. A hypothesis to test: Word matches the newer's sentences, or its whole paragraphs,
  against the older's, each with the space Word's alignment gives it. R7 suggests a length beyond which a sentence
  can stand as a paragraph of its own.

**Tables.**
- A paragraph moved within one cell is a move. It is written as at the body's end: the cell's last mark is never
  marked (T1).
- Between two cells of a row, between rows, and between two tables, a whole paragraph is deleted and inserted, not
  moved (T2, T3, T6; w15's C7 to C9). For text inside paragraphs that keep other text, between rows or tables is
  unmeasured: T3 and T6 are end-to-end shapes, which wouldn't move in the body either.
- Two one-paragraph cells swapped in a row move inline. Each cell's paragraph holds a `w:moveTo` of the other's text
  and then a `w:moveFrom` of its own, its mark kept (T4, as round w3).

**Where a delimiter falls (phase 5's ties).** Several differences from docx4j have nothing to do with moves. In a
paragraph edited elsewhere too, Word keeps the paragraph's last full stop and marks the earlier one with the
sentence:
- `senado[-. Mekepe … tagato-].` against docx4j's `senado.[- Mekepe … tagato.-]` (K1 to K4, K9; also O132);
- unedited, it marks the sentence and its own full stop, as docx4j does (K0, S2, R6).

Word also marks the space before a deleted or inserted phrase where docx4j marks the one after:
- `fibeve[- zogedi … vovade-] mezefe` against `fibeve [-zogedi … vovade -]mezefe` (K5, KP, O213).

These change no word and no score, but they decide whether moved text is a whole sentence.

**The references (the benchmark session's count, Windows Word, its 685 test pairs).**
- Moves are in 97 pairs, 330 ranges.
- Ends inside paragraphs: 176 moved-from and 153 moved-to inside one paragraph, and 24 and 26 spanning paragraphs.
  Whole paragraphs: 130 and 150.
- Of the 140 moves from inside one paragraph to inside another, 137 have other changes in both end paragraphs, and
  92 have unchanged paragraphs between their ends.
  - w16b shows that the edits don't cause the move. They may only go with the kinds of text that move.
- The moved text: whole sentences 60 and 66; text from a paragraph's start to mid-sentence 41 and 47 (mostly one or
  two words: section numbers, run-in titles); tails 28 and 20; truly mid-sentence 7 and 2.
- Only 9 identical deletions and insertions of five words or more are not moves, in all 685 pairs.

### 3.16 Round w18: phase 6's misses (5 December 2026)

Five compare pairs, about 40 cases, on Word 16.0.20326.20318 (`dx17-cr096-w18`). Jason, asked how phase 6 should
finish: "Word round on the misses first". All ran clean. docx4j's redlines (acabd3263) are set beside Word's: label18
and split18 already match exactly; pre18, tail18 and copies18 differ.

**A whole paragraph moved to another's start** (pre18; w16's W9):

| Case | Word |
|---|---|
| P3, P10: 3 or 10 words, to the start of the paragraph three on (10 words) | not moved: deleted, and inserted with its space |
| P1B, PF: 10 words, to the start of the paragraph two or nine on | not moved |
| PE: 10 words, to the start of the paragraph three on, which has a word replaced | not moved |
| PU: 10 words, moved up, to the start of the paragraph three before | not moved |
| **P25: 25 words, to the start of the paragraph three on (10 words)** | **moved**, the space separate |
| PA: 10 words, to the start of the next paragraph | a merge (mark deleted, space inserted) |
| PZ, PM: 10 words, to the end or the middle of the paragraph three on | moved (as w16's W5, W6) |

- So to a paragraph's start, a whole paragraph moves only when it outweighs the text it joins (25 against 10;
  not 10 against 10 or 12). To an end or the middle, it moves at any length.
- docx4j moves all of them; the review's decision to follow the references (I5 off) holds only for long ones.

**A paragraph's last sentence moved to the end of another, three on** (tail18; w16's R7). j is the first part's
words, k the moved sentence's:

| j, k | Word |
|---|---|
| 10, 10 | deleted and inserted (as w16's R6, K0 to K4) |
| 10, 15; 10, 20; 10, 25; 5, 25 | the paragraph split before the sentence (the first part's mark inserted), the part moved with its mark, merged into the far paragraph (that one's mark deleted), as w16's R7 |
| 10, 40 | split and merged the same way, but the 40-word part **stays** and the paragraphs between (two of 14 words and the far paragraph's 10) are moved instead |
| 25, 25; 40, 25 | deleted and inserted |
| 10, 25 to a new paragraph three on (TN) | the paragraph split, the part moved as a paragraph |

- So a last sentence longer than what stays of its paragraph (k > j) is split off as a paragraph of its own and
  takes part in the paragraph alignment. There, as for any paragraphs, the side holding more text stays. At k ≤ j it
  is a deletion and an insertion.
- In every case so far the far paragraph holds 10 or 12 words, so whether its length counts too is not separated.
- docx4j writes a deletion and an insertion for all (R7 a named misfit).

**Labels and one-word paragraphs** (label18): docx4j already matches all.
- A label at a paragraph's start moved to another's start, both paragraphs keeping their text, moves only when it is
  a sentence: `Nevovi.` (as w16's K6 and K7). `12.3`, `9.`, `(b)`, one word, and two words without a full stop are
  deleted and inserted.
- A one-word paragraph moved past three moves at three letters or more (`Ropiru`, `Foperi.`, `Abc`); `Ab` and `42` are
  deleted and inserted.
- One word moved from mid-sentence to mid-sentence is not moved.
- The references' start-of-paragraph label moves (§3.15) had a paragraph at one end keeping no other text; the probes
  keep text at both.

**Content present twice** (copies18):
- C1, two sections of three swapped, each holding the same middle paragraph: each section moves whole, the shared
  paragraph with it.
- C3, the same with a shared block of three: one section moves whole; of the other, the shared block is kept and
  the paragraphs around it move.
- CB, a block present twice, its first copy moved below the second: the second copy stays, and the first moves to
  the end.
- CL, two sections swapped, each a one-word heading `Notes` and a paragraph: the headings stay; the two paragraphs
  move, crossing.
- docx4j aligns the copies differently in C1, C3 and CB.

**A first sentence made its own paragraph** (split18): a split, as docx4j writes it, with or without an edit in the
rest. So the benchmark's krb-047 isn't this shape alone.

### 3.17 Inputs that hold tracked changes (6 December 2026)

Asked by Jason: how Word, and docx4j, compare documents that already hold tracked changes.
- **Word** compares the two documents as if every tracked change in them had been accepted, and says so in a prompt
  before it goes on. The redline holds only the differences between the two accepted versions, as the comparison's
  own revisions. The inputs' revisions, their authors and dates, don't reach it. This is Word's documented
  behaviour, not measured through the bridge: every probe pair has been screened to hold no revisions, and the prompt
  would halt the bridge.
- **docx4j** does the same since c198d82a2 (17.3.8). Before the diff, `Differencer.asCompared` checks the content (a
  body, a block control's content, or a paragraph) for any revision markup: insertions, deletions, moves, property
  changes, cell changes, numbering changes. Where it finds any, it compares a copy with every change accepted
  (`TrackedChanges.acceptAllForConversion`). The caller's documents are not changed. Before that commit, diffx
  compared the inputs as they stood: its revisions were written inside the inputs' own, their ids repeating, which
  Word refuses.
- **Differences:** Word warns. docx4j only logs at INFO ("Compared with its n tracked change(s) accepted, as Word
  compares"), so a caller can't tell from the result that the inputs' changes were folded in.
- **Unmeasured:** whether Word accepts an input's formatting changes and moves exactly as docx4j's accept-all does.
  A small Word round with revision-bearing inputs would settle it, given the VM session's ruling on the prompt.

### 3.18 Measured: Word for Mac on the later rounds (6 December 2026, phase 7)

Phase 7's first step (Jason, 6 December: "do phase 7"). The 64 compare pairs of the bridge rounds not in §3.7's run went
through Word for Mac 16.115.3, as §3.7's did: w3 (4) and w6 (11), tables; w11 (7) and w12 (5), words; w13 (2); w14
(16), inserted and deleted content; w15 (8), w16 (5), w16b (1) and w18 (5), moves. The inputs are the bridge's own
(`original.docx` and `revised.docx` of each job), with the base's unreferenced image and its relationship removed;
w14's pictures and embedded objects, which are the cases, are kept. All 64 compared (07:20 to 07:32, median 6.5 s a
pair; bundle sha256 a3da9669…e8e1d). Each redline, and §3.7's 50, was rendered paragraph by paragraph (marks, text,
revisions, rows and cells) and set beside Windows Word's redline of the same pair: once as written, and once with the
order of an insertion and a deletion set aside. The Mac redlines, the renderer and the comparison are kept with the
probe archive (`mac-results/run2`).

**Order, one rule at every level.** Where Windows writes what is deleted before what is inserted, Mac writes the
insertion first: words inside a pair and inside an equation (w14 math-c), whole paragraphs (§3.7), and also a paragraph
mark against the text beside it and an insertion against a table. Of the 114 pairs of both runs, 26 are identical as
written and 39 more differ only in the order of words or of whole paragraphs. Further forms are this rule at the
level of marks:
- **splits and merges** (§3.7's run: w1 structure, w8 cells, merge, props, shape, endsplit, endmerge; w18 split, pre):
  the pairing is Windows', but a split's deleted space comes after the new mark, at the second part's start
  (Windows: before it, at the first part's end), and a merge's inserted space before the deleted mark, at the first
  part's end (Windows: the second's start);
- **a last sentence moved to the end of a paragraph further on** (w18 T25_25, T40_25, TN): the receiving paragraph's
  text and its inserted mark come before the deleted mark, which Mac leaves on an empty paragraph after it;
- **the paragraph before an inserted one** (w13 before): the inserted paragraph is written before the deleted ones;
- **the paragraph after a table** (w6 t3, t4, t9): an inserted paragraph's text goes into the changed paragraph before
  the table (Windows: after it);
- **an empty paragraph filled** (§3.7): Mac pairs it with the text that fills it, its mark kept. With other
  paragraphs inserted next to it (w7 B6, B7), the empty paragraph's mark stays on the last of them, the others
  inserted before it; the marks around empty paragraphs (w7 A1 to A7, B8) follow.

**Which of two equal things stays.** Where two paragraphs, sentences, rows or cell texts swap, Windows keeps the
older's first in place and moves (for rows, inserts and deletes) the other; Mac keeps the newer's first (w15 D4, w16
U2 to U5, UQ, O213, O1324, T5, w3 ratio's cells and beside's rows). Likewise for which sentence of a reordered
paragraph is moved (w15 S3, w16 O132, w16b KS). Where a moved-from and a moved-to stand side by side, though, Mac
writes the moved-from first (w18 C1, CL), the reverse of its order for a deletion and an insertion.

**The same as Windows, order aside:**
- **words and tokens:** all 12 pairs of w11 and w12 (delimiters, scripts, Han, katakana, Thai, formatting, ties, the
  M5 tail). Phase 5's tokens hold for Mac;
- **inserted and deleted content** (w14): 15 of 16, the 16th differing only in order;
- tables inserted or removed whole, and the edited paragraph across a table (w6 t1, t2, t5, t6, t10);
- moves: a moved paragraph's ends, length and context and an edited one (w15 ctx, edit, endfirst, endlast, len), a
  sentence's reach (w16 reach), labels (w18 label);
- w13's start (a paragraph's start inserted).

**Different in other ways:**
- **A block moved with an edited paragraph inside** (w15 ME): Windows moves the other block and pairs the edited
  paragraph; Mac moves the two unedited paragraphs of the edited block and writes the edited one deleted and
  inserted whole.
- **A phrase taken out to a new paragraph** (w16 W3, W4): Windows writes a move; Mac deletes and inserts.
- **Cells of an inserted or deleted column** (w3 tables and columns, w5 cells, w8 cells): no `w:cellIns` or
  `w:cellDel`; the cell property change (`w:tcPrChange`), the grid's and the table's are written as on Windows.
- **Content controls** (w6 t7, t8, mid6): Mac writes an inserted control's paragraphs without the control, and a
  paragraph added at a kept control's end outside it; it keeps a deleted control, which Windows writes without the
  control. Each platform loses the control on one side: accept-all of Mac's redline isn't the newer document, nor
  reject-all of Windows' the older.

**What it means for phase 7.** Two rules cover most of it: insertions first at every level, marks included, and
the newer's first kept where two equal things swap. Beside them: an empty paragraph filled, the cells of a column,
and, new since phase 7 was sized, two move forms (ME, a phrase to a new paragraph). Not to copy: the content
controls, where each Word loses the control on one side and docx4j keeps it on both.

## 4. Phases

0. **Word's compare probed through the bridge** (D3, D4). This goes with phases 3 to 5 and doesn't hold up 1 and 2.
   - **The tool.** A bridge script that runs `Application.CompareDocuments` on a staged pair, with every parameter
     given (§3), and saves the result as docx and PDF. The word-bridge's VM session builds it, at Jason's word.
   - **Pairing rounds (for phase 4).** Purpose-built pairs where one paragraph is edited by a known amount (from one
     word to most of it) beside inserted, deleted and moved paragraphs, to see when Word pairs two paragraphs and
     when it inserts and deletes them whole. Likewise rows and cells (for phase 3).
   - **Token rounds (for phase 5).** Words with punctuation, numbers ("$1,250"), hyphens, apostrophes, spaces at
     run boundaries, an insertion next to existing words, and some non-Latin scripts. Each at word level and at
     character level.
   - The results go in a note beside the CR, as for Word's chain rules.
1. **Failures surfaced.**
   - `toWML` throws (a `Docx4JException`, or the `RuntimeException` `diff` already throws, naming the range) where
     it prints today. `diff()` never returns an empty result for a failed compare.
   - Test: a range whose diffx output is malformed (a probe, or the shape in §2.2) throws.
   - Small.
2. **A guard against malformed or misnested output.**
   - Per changed range, check diffx's output: well-formed, and strictly nested (no deleted element opened inside
     an inserted one, or the reverse).
   - Where it fails, write that range as the fallback does (newer inserted, older deleted). That is coarse but
     correct, and logged.
   - When pso-diffx releases strict nesting (PR #13), set it in `Docx4jDriver` (two lines) and keep the guard as a
     backstop. Jason (D2): wait about a week for pageseeder's release; meanwhile only the guard.
   - Gate: the failing pair compares; the 100-pair validity set as before.
   - Small.
   - DONE (2026-12-03): `Docx4jDriver.guarded` records each diff's edit script, checks it (`problemWith`: end tags
     close the element last opened, none left open, no deleted element or text inside an inserted one or the
     reverse), and replays it, or writes the range whole (`writeWhole`, as the 5,000-token fallback), logging why.
     Both diff routes are guarded: the per-range `mainDiff` and the whole-sequence diff (small bodies, the
     paragraph route). Matched content inside an inserted or deleted element isn't checked; strict nesting
     will rule that out at the source.
   - Refined (2026-12-03): a deleted or inserted element inside an open properties element (w:rPr, w:pPr ...),
     unless it is content (w:p, w:r, w:tbl, w:t ...), passes. diffx2wml writes such a formatting difference as a
     w:rPrChange or w:pPrChange, never as a w:del or w:ins, so it can't nest one revision in another. That is the
     argument for it; no benchmark pair has been found against it.
   - The first pair the guard fired on (on dev) is not of that kind, though it was first read so: a w:b deleted
     from a run's rPr, the run's paragraph matched into a cell of an inserted table. The guard still rejects that
     range, now over a deleted w:t inside the inserted cell, and it is right to. Written before the guard
     (2532f5de2), the range round-tripped by text but not by structure: rejecting all changes left the older
     document's three body paragraphs scattered across the cells of a new 3x4 table. Written whole, it
     round-trips in both.
   - Measured on the benchmark's test split at 91448edac (3 December 2026):
     - all 685 pairs compare, the one that failed included (written whole, structure correct);
     - the score is unchanged on the 684 pairs written before (90.42);
     - the structural round-trip fails 125 redlines, where it failed 128, with none newly failing.
     The guard wrote 6 ranges whole, all not strictly nested, none malformed:
     - 5 are one shape: content aligned into a row diffx marks wholly inserted, with deleted text in it (or the
       reverse);
     - the sixth is the deleted table in inserted paragraph properties.
     In each, the range's redline before the guard failed the structural check, or failed elsewhere for §2.6's
     cause, and the rewrite fixed or kept it. Each cost at most 0.1 of a pair's score.
3. **Tables diffed inside.**
   - In a changed range, a table of the newer document and one of the older (paired by position, or by similarity
     where the counts differ) are compared row by row, rows aligned by an LCS on their content as the body's
     children are. Paired rows are compared cell by cell, a cell's content as a body is (recursively, for a table
     in a cell).
   - An unpaired row is inserted or deleted whole (`w:trPr/w:ins` or `w:del`, as Word marks a row; c198d82a2's row
     marking is the model).
   - This removes the fallback for tables (47 of the 87 ranges).
   - Medium.
   - DONE (2026-12-03), built by Opus, the design and the diff reviewed by Fable (D5). In `Docx4jDriver`:
     - **A changed range** (`diffRange`): its tables, or in a table its rows, are paired with the older side's. Each
       pair is diffed inside (`diffElement`). What lies before, between and after the pairs is diffed as every range
       was before (`diffStretch`: one sequence a side, guarded, written whole at 5,000 tokens), never across a pair.
       Two kinds of stretch are written whole: one of only tables, none paired, and one holding a row on either side.
       A row in one document only is inserted or deleted as a row, never diffed as tokens with what stands beside it.
     - **Pairing** (`pairs`): an ordered alignment of the two sides' tables and rows maximising the sum of their
       similarities (a weighted LCS). Similarity is Dice over their words (twice the words in common over both sides'
       words). Two rows with no words are compared by their other tokens. An empty row against a row with words
       scores exactly the threshold, so it pairs with the row it was filled in as only where no row sharing words
       competes. A pair needs 0.15, Word's paragraph threshold (§3.2), not yet measured for tables or rows.
       Two rows pair only if they hold as many cells. Beyond 16 million candidate pairs (about 4,000 changed rows a
       side), an LCS on the rows' words gives anchors first.
     - **A paired element**: its start tag and attributes; its properties (`w:tblPr`, `w:tblGrid`, `w:tblPrEx`,
       `w:trPr`, `w:tcPr`, wherever they stand) as the newer's, which is how the redline already wrote a matched
       table's; a row's cells
       paired by position (a cell is a column of the grid, so a cell emptied or filled stays one cell); a table's
       rows and a cell's content aligned by an LCS on content, as the body's children are, recursively for a table
       in a cell.
     - A body or control that holds a table on both sides takes this route even with three children or fewer.
   - Not in phase 3:
     - a content control is not descended, so a row inside a row-level control is diffed as before (and is not
       marked as a row);
     - a row whose number of cells changes is replaced whole, not marked with `w:cellIns`/`w:cellDel` (Word's
       behaviour for a column inserted is unmeasured);
     - formatting changes to a table, row or cell are written as the newer's, with no `*PrChange`, as before.
   - Tests: TableDiffTest (19). They cover:
     - rows inserted, deleted and swapped; a cell edit; a row inserted beside an edited one;
     - a nested table; a table beside an edited paragraph; tables sharing a word (not paired);
     - an empty cell filled, an empty row filled, and an empty row deleted beside an edited one;
     - a row given a cell, alone and between bookmarks; a grid changed with a row inserted;
     - 1,500 rows all changed with one inserted (0.7 s), and the anchored route for a large range;
     - a row in a control; a body that is one table;
     - a paired row's attribute and a namespace only in the older, through the driver directly.
     Each case round-trips: accept-all gives the newer and reject-all the older, paragraph by paragraph with table
     depth, rows and cells, every cell ending with a paragraph. All fail on the driver before this phase; the
     review's two cases fail on the build it reviewed. The body and paragraph goldens are unchanged.
   - The Word round on rows is read (§3.3, `dx17-cr096-w3`). Word has no threshold for rows or tables, and it pairs
     a row whose cell count changes, marking cells `w:cellIns` and `w:cellDel`. Changes (a) and (b) there are
     built (D8, below).
   - **The validity set** (100 pairs, 854ccbc20 against 6bff2924f, 3 December 2026):
     - all compare; accept-all and reject-all give each document's text exactly;
     - no revision inside an opposite one, at run, row or cell level, in any story part;
     - schema errors fell from 214 to 188 (in 3 pairs), none rose;
     - tables (count, depth, rows, cells per row) round-trip in 100 of 100 accepted and 100 of 100 rejected,
       where 6bff2924f had 100 and 99;
     - only 2 of the 38 pairs holding a table changed. Both are better: one's accepted paragraph sequence and the
       other's rejected tables are now exact;
     - the paragraph sequence is as before (46 and 87 of 100 exact; see phase 4).
   - **D8, built (4 December 2026): rows, tables and cells paired as Word pairs them** (§3.3). Built by Opus;
     Fable reviewed the design and the diff.
     - **Pairing.** Anchors come first: pairs at least 0.15 alike (the paragraph threshold), maximising the sum of
       their similarities. Between anchors, rows and cells are paired as many as there can be: the likelier first,
       then by position, first with first. Only what one side has more of is inserted or deleted, at the end of its
       stretch.
       - Tables between anchors are paired only where they stand in the same place in the stretch (as many items from
         its start, or from its end). Every table Word paired with nothing in common stood between the same
         neighbours; two tables far apart in one stretch, paired, would split it.
       - A row with a cell inside a content control pairs only with a row of as many cells.
     - **A row whose number of cells changes** is paired. Its cells are aligned the same way, and a cell left over is
       `w:cellIns` or `w:cellDel`.
       - What records the older properties, even where unchanged: a row whose cells' number or spans change, and its
         paired cells (`w:trPrChange`, `w:tcPrChange`); a table whose grid gains or loses columns, its grid
         (`w:tblGridChange`, with `w:tblPrChange`: docx4j-core, like Word, drops a grid's record alone) and all its
         paired rows and cells. A cell with properties in one document only, or in neither, records an empty set.
       - Why all of them: rejecting the changes restores every recorded cell and row, and clears what has no record
         (docx4j-core, Word's rule). A cell that took an inserted cell's columns, or a row left with the newer's spans,
         would otherwise stay so in the older grid.
       - A paired cell that takes deleted cells' columns on accepting (the one before them) is written spanning that
         many fewer. So accepting two cells merged gives the merged cell.
       - Where it can't span fewer (a column deleted), the grid keeps the deleted column while its deletion is
         tracked, as Word's does. Accepting then leaves the cell before it spanning that column, as accepting Word's
         own redline does.
     - Other property changes stay the newer's alone, as in phase 3: a width, a row's height, a grid's widths alone.
     - **Round 3's four pairs, through docx4j:** rows paired, cells marked in their columns and the grid as Word has
       them. What still differs: token grouping (phases 4 and 5), moves (phase 6), and the paragraph mark of a cell
       inserted or deleted, which docx4j marks and Word leaves.
     - **Accepted and rejected through docx4j-core:** the column cases' redlines give the older table exactly on
       rejecting (grid, spans, widths), and the newer on accepting but for a column deleted (the cell before it then
       spans the column). Word's own redlines of them, through the same code, reject to grids of other widths and, for
       cells merged, a row of six columns.
     - **Tests:** TableDiffTest, 35. Three were rewritten to Word's behaviour: two tables in one place are paired; a
       row given a cell has it inserted (twice). Sixteen are new, from §3.3 and the two reviews. docx4j-diffx-tests:
       81 pass, 1 skipped as before; goldens unchanged.
     - **The validity set** (100 pairs, 11ca45098 against 854ccbc20, 4 December 2026):
       - all compare; accept-all and reject-all give each document's text exactly; no revision inside an opposite
         one at run, row or cell level, `w:cellIns` and `w:cellDel` counted;
       - no new schema errors (188 in both). The three pairs holding the new markup (`w:cellIns` in one, `w:cellDel`
         in two, the four property records in all three) have none in document.xml;
       - tables round-trip in 100 of 100 accepted and rejected, as before. The paragraph sequence is exact in 49 of
         100 accepted (was 46) and 87 rejected: the three pairs whose redline changed all improved, and every
         remaining failure is the end-of-body mark (phase 4);
       - one cell now loses its end mark on rejecting: its last paragraph is inserted, mark and all, the case phase 4
         is to fix (a container's last paragraph mark), here in a row that records;
       - 16 other pairs differ only in their relationships' order, now fixed (3e86b5a50).
     - **Word opens them** (`dx17-cr096-w4`, 4 December 2026; Jason: "sure, stage the round"). Word opened and saved
       docx4j's redlines of round 3's four pairs silently, two of them holding `w:cellIns` (26), `w:cellDel` (5) and the
       four property records. Its saves keep every cell revision and all the text. They add Word's own bookkeeping: a
       `w:tcPrChange` on each cell inserted or deleted (repeating the mark inside it), `w:trPrChange` on rows that
       lost a cell or whose spans changed, and two more grid records. They also drop the inserted paragraph mark of
       a cell inserted, which Word's own compare leaves unmarked (phase 4's mark rules); a deleted cell's stays.
     - **Not done:** Word on rows of empty or repeated cells with a column inserted is unmeasured (docx4j may mark
       another column in such a row).
   - **The benchmark** (a5bb62017, phase 3 with D8, against 91448edac; 4 December 2026):
     - dev 91.73 (was 90.44), test 91.05 (was 90.39). All 685 compare; none fails or times out; text integrity
       holds in every one;
     - on test: insertion F1 0.925 to 0.930, deletion F1 0.799 to 0.810, fidelity 0.988 to 0.991 (its table measure
       0.984 to 0.994);
     - the 70 pairs with a range of 5,000 tokens or more at the old split: 82.94 to 89.40, 41 up and none down. The
       other 615: 91.24 to 91.23;
     - 42 pairs moved by half a point or more, 41 up and 1 down. The one down is a cell of five short paragraphs,
       each extended from two words to 15 or 20. Word deletes and reinserts each whole (below its pairing threshold);
       docx4j now diffs them inside the cell and keeps the two words. That is phase 4's threshold, not a phase 3
       defect;
     - the structural round-trip fails the same 125 redlines as before, none newly;
     - the guard wrote the same 6 ranges whole as before, each a table in one document only;
     - the 5,000-token fallback: 40 ranges in 32 pairs, where the old split had 87 in 70. One holds a table (the
       newer side's two tables, with none on the older side to pair). The other 39 are runs of paragraphs, phase 4's
       target;
     - run time as before (median 2.4 s a pair).
4. **Paragraphs paired.**
   - Within a changed range, pair the newer side's paragraphs with the older side's by similarity, then diff each
     pair alone.
   - The similarity (D3): for example, the share of words in common over an LCS of paragraphs, with a threshold
     below which two paragraphs aren't paired.
   - An unpaired paragraph is inserted or deleted whole.
   - A range then never reaches the 5,000-token fallback, which stays only for a single paragraph that long.
   - This addresses the multi-paragraph class (564 pairs) and the paragraphs-only fallback ranges (40).
   - Larger: the pairing has to keep the paragraph order, and has to keep the accept/reject round trip exact.
   - **A container's last paragraph** (the body's, a cell's) must keep its mark unmarked: Word can't delete or
     insert it. diffx2wml marks the mark of a paragraph deleted or inserted whole, wherever it stands. When such a
     paragraph ends the body or a cell, accepting (a deleted one) or rejecting (an inserted one) leaves an extra
     empty paragraph there.
     - On the validity set this is every failure of the paragraph sequence, before phase 3 and after: 54 accepted
       and 13 rejected redlines, 67 pairs. Since phase 3 one of them is inside a cell.
     - It surfaced once 2532f5de2 aligned bodies instead of writing them whole.
     - Phase 4 is to write the last paragraph as Word does: a pair's mark kept, or the deleted and the inserted
       paragraph ordered so that the last mark is in both documents.
   - **4a, built (4 December 2026).** Fable implemented it; Opus reviewed the design and the diff (D5). In
     `Docx4jDriver`:
     - **A plan per container.** A body's, a block control's or a cell's children are aligned as before (an LCS on
       content), and each changed range is planned: D8's tables and rows paired first, then paragraphs and block
       controls between them, then the last mark (below). A body, control or cell takes this route however few its
       children.
     - **Pairing.** Paragraphs, and controls as a kind of their own, pair as anchors only: in order, one with one, the
       pairing of greatest total similarity among those at least 15% alike. The measure is Dice (twice the words in
       common over both sides' words), tested in whole numbers (40 x common >= 3 x both), so 3 of 20 and 6 of 40 pair
       and 5 of 40 doesn't. Unlike rows, a paragraph less alike isn't paired.
       - A paragraph's words are its runs of letters and digits, punctuation never counted. §3.2's table fits only if
         the full stop both paragraphs ended with isn't counted: counted, 2 of 11 tokens (18%) would have paired where
         Word didn't, while 7 of 41 (17%) did.
       - Two empty paragraphs pair by their markup, weighed below any pair sharing words.
     - **A pair** is diffed alone: properties and content in one guarded diff, so a changed property is recorded as
       before. Where that can't be written, or is 5,000 tokens or more, the paragraph is written in parts (properties
       diffed alone, the older's content deleted, then the newer's inserted), always as one paragraph. A paired
       control is compared as a body is (its paragraphs paired, its last mark kept). A w:sectPr ending both sides is
       diffed alone.
     - **What has no pair** between pairs (paragraphs, controls, tables) is written whole: the older's deleted first,
       then the newer's inserted, as Word writes them. A range marker there (a bookmark's, a comment's, a permission's)
       is the newer's, written once. Only a gap holding something else (custom XML, an altChunk) is diffed as one
       sequence, as every range was before.
     - **A container's last mark** (a body's, a cell's, a control's content's). Where the plan ends with paragraphs
       deleted or inserted whole, the last paragraph written stands for both documents' last: its mark kept, its
       properties the newer's, recording the older's.
       - Both deleted and inserted: the two last are paired, whatever they share.
       - Only inserted, after a paragraph X in both documents: X's mark is inserted, and the last new paragraph keeps
         the mark (as Word marks a split).
       - Only deleted: X's mark is deleted, and the last deleted paragraph keeps its mark.
       - Tables and controls among the tail are deleted or inserted whole where they stand. docx4j-core takes a
         table's rows, and a control, away before it resolves paragraph marks, so a paragraph whose mark goes joins
         the next paragraph across them. The tail is ordered for that: the older's blocks up to its last paragraph,
         the newer's up to its last, the paragraph standing for both, then a table that ended either body. With
         paragraphs on one side only, that side's blocks come first, then the other side's tables: a table that stays
         must not stand between X and the paragraph X joins (docx4j-core would move X's content into its first cell).
       - A stretch written whole at a container's end (too large to diff) is planned as such a tail, the older's
         blocks deleted first, rather than written newer then older, ending in a deleted mark.
       - Left as before: paragraphs on one side only with no paragraph in both documents before them; and a container
         ending in a stretch diffed as one sequence (custom XML and the like).
       - Each form was first written by hand and checked through docx4j-core's accept and reject. Whether Word writes
         the same is for the round below.
     - **A cell inserted or deleted as a cell** (`w:cellIns`, `w:cellDel`): its last paragraph's mark isn't marked, as
       Word's compare leaves it.
     - **A block control inserted or deleted whole** is written in the form docx4j-core already resolves:
       `w:customXmlInsRangeStart`/`End` (or `Del`) around it and inside its content. With only its paragraphs marked,
       an inserted control stayed, emptied, on rejecting, and a deleted one lost its element. Word hasn't yet opened
       this from docx4j.
     - **The log line.** A stretch with content on both sides written whole is logged on
       `org.docx4j.diff.Docx4jDriver.whole`: why (WARN for "too large"; INFO for "tables only, unpaired", "an unpaired
       table or control", "holds a row or cell"), both sides' token counts, and their w:tbl and w:tr counts.
     - **Word's own probe pairs** (rounds 1 and 2) through the driver:
       - in the pairing pairs, every paragraph's mark state is Word's;
       - in the structure pairs, the inserted, deleted and paired paragraphs are Word's;
       - still different: grouping and tokens inside a pair (phase 5), the move (phase 6), split and merge (4b).
     - **Tests:** ParagraphPairingTest, 23 cases:
       - the threshold table; punctuation;
       - a paragraph inserted before an edited one, deleted beside one, inserted before a heavily edited one;
       - a split with both halves edited; split and merge round-tripping;
       - a pair's w:jc changed alongside a word;
       - the last mark in a body and in a cell; paragraphs appended; a two-paragraph body; paragraphs beside a table;
         a cell inserted or deleted; tables and controls among the tail (20 tails, six with no paragraph in both
         documents before them, and bodies ending in a table); a stretch too large at the body's end;
       - controls: beside an inserted paragraph, a paragraph added at a control's end, a control with no pair;
       - a bookmark beside whole paragraphs;
       - 3,000 changed paragraphs (about 2 s, nothing written whole); a pair too large to diff; the log line.
       Each round-trips exactly through docx4j-core, empty paragraphs counted, each paragraph's alignment compared,
       no change left unresolved. docx4j-diffx-tests: 104 pass, 1 skipped as before; goldens unchanged. Three
       assertions were restated: two test helpers read a paragraph mark's own `<w:del/>` as a deletion, and a test
       of tables far apart now has its two paragraphs paired.
     - **The validity set** (100 pairs; ca2092981 against 11ca45098, 4 December 2026):
       - all compare; text exact both ways; no revision inside an opposite one; no new schema errors (the same 188);
         tables round-trip 100 of 100 both ways; no dfx:, ins: or del: markup reaches any redline;
       - the paragraph sequence: exact in 96 of 100 accepted (was 49) and 74 rejected (was 87). Each of the 30 failures
         was the body's final mark, marked, with a table among what was inserted or deleted at its end, the case 4a
         first left alone: 4a writes the older's blocks first, so that final mark was now an inserted one. Word's
         redlines of the set never mark it. That case is now closed (above; committed with this record); run on the set's inputs, a scratch check of paragraph text and table depth gives 100 accepted
         and 98 rejected exact. The validity set itself is to be rerun.
       - The two left share a newer document, which the check read as an equation inserted alone surviving
         rejecting. That reading was wrong: neither pair holds an equation. The body ends in block-level
         mc:AlternateContent (the revision's validity set, below).
       - The guard's "not strictly nested" warnings fell from 28 (in 27 pairs) to 14 (in 8).
       - Word's own redlines of these pairs are the answer key of a scoring set, so they weren't read for the fix
         (Jason: "(a) Bridge round"): Word's form for a table among the tail at a body's end is for a round of
         purpose-built pairs, `dx17-cr096-w6`.
     - **Not in 4a:**
       - split and merge as Word marks them (4b, once 4a has passed its gates).
     - **The Word rounds** `dx17-cr096-w5` and `w6` are read (§3.4).
       - 4a's last-mark forms are Word's in all 22 cases at a body's or cell's end.
       - Word's compare loses a control's last mark between anchors, and a deleted cell's last properties. docx4j
         keeps its own forms there.
       - Word opened all 22 of docx4j's redlines silently.
       - Word differs from 4a in its pairing measure and in three forms. Those make up the revision below.
   - **4a, revised after the rounds (DONE: its validity set and benchmark passed).** Fable builds it; Opus reviews the design and the diff (D5).
     - **R1. The pairing measure is Word's** (§3.4), in place of Dice over letter and digit runs:
       - a paragraph's tokens are its runs of letters and digits, and each other character that isn't a space (so
         punctuation and symbols are tokens of their own);
       - the tokens in common are taken in order (an LCS), weighed by their characters;
       - the weight is taken over the longer paragraph's characters;
       - two paragraphs pair at 2/15 or more (13.3%, inside the measured bounds of 12.9% and 13.8%), tested in whole
         numbers: 15 x common >= 2 x longer;
       - the most similar pairing in order is kept, as now;
       - controls are measured the same way, over their text;
       - two empty paragraphs pair by their markup, weighed below any pair sharing text, as now;
       - D8's tables and rows are unchanged;
       - an LCS for every candidate pair would be slow on a long range. A bound comes first: the bag of tokens in
         common, weighed by characters, is never below the LCS, so a pair below the threshold on the bag needs no
         LCS. The 3,000-paragraph test must stay about as fast as it is (2 s).
     - **R2. A pair made only to end a container** (the two last paragraphs, both tails changed, below the threshold)
       is written in parts: properties diffed alone, the older's content deleted, then the newer's inserted. Word
       writes it `-12 +12`. A diff alternates word by word on the spaces the two share.
     - **R3. Both tails changed, the newer's of more than one block, its first a paragraph:**
       - the older's blocks before its last paragraph are deleted whole;
       - the older's last paragraph's content is deleted at the head of the newer's first paragraph, whose mark is
         inserted and whose properties are its own;
       - the newer's blocks between are inserted whole;
       - the newer's last paragraph keeps the final mark, has its own content inserted, and records the older last's
         properties.
       Where the newer's tail starts with a table or control, the form stays as now (unmeasured).
     - **R4. A paragraph emptied.** In a gap, where the older's last unpaired block is a paragraph and the newer's
       first is an empty paragraph, the two are one paragraph: the older's content deleted, the mark kept, the newer's
       properties recording the older's. Word keeps an emptied paragraph's mark. It deletes an empty paragraph
       that is filled, and the newer paragraph is inserted, as now.
     - **Kept as docx4j writes them,** where Word's compare doesn't round-trip (§3.4): a control's last mark, the
       customXml markup of a control inserted or deleted whole, and a deleted cell's last properties.
     - **Not in the revision:**
       - grouping and order inside a pair (phase 5);
       - split and merge (4b);
       - the top-level alignment's tie that takes an empty paragraph over an anchor (§3.4, open).
     - **Tests:** ParagraphPairingTest gains the measured cases as round-trips with Word's mark states (§3.4's
       measure cases: unequal lengths, the bounds, order, punctuation, repeats; the emptied paragraph; the tails of
       R2 and R3). Rounds 1, 2 and 5's pairing pairs through the driver give Word's mark state for every paragraph,
       split and merge (4b) and the alignment tie aside.
     - **Built (4 December 2026),** by Fable in its worktree; Opus reviewed the diff and reran the tests and probes.
       - R1: `Bag.anchored`, for paragraphs and block controls. Spaces aren't tokens, a token weighs its code points,
         and a paragraph with no text but spaces is empty. The bag bound comes first. Where the tokens in common
         already stand in the same order in both, no dynamic programme is run. Tables, rows and cells keep
         `alike`/`similarity`. Two empty paragraphs weigh a tenth of their markup's likeness, below any pair sharing
         text (at least 2/15).
       - R2: a pair marked to be written in parts. Two last paragraphs alike enough by R1 are still diffed, though
         they would have been paired already.
       - R3: in the tail's both-sides branch. Where the newer's tail starts with a paragraph that is its only one (a
         table after it), the form stays as before: that paragraph and the older's last in parts, then the table.
       - R4: in a gap's plan, whatever else the gap holds; Word was measured one against one. At a container's end
         it gives the same as R3 would.
       - The javadoc of the anchor threshold now names both measures.
     - **Tests:** ParagraphPairingTest has 26 cases.
       - The case asserting punctuation never counts is gone.
       - New: Word's measure (§3.4's cases both ways round, each round-tripping); a paragraph emptied and one filled;
         the last paragraph replaced (body and cell); both tails changed with the newer's of several blocks (no
         anchor, a table between, in a cell, a one-block newer tail).
       - docx4j-diffx-tests: 107 pass, 1 skipped as before; no golden moved.
       - The 3,000-paragraph case takes 2.3 s where it took 1.3 s. Its paragraphs share boilerplate, so the bag
         bound passes almost every candidate.
     - **Word's probe pairs through it** (the 22 of rounds 5 and 6, and rounds 1 and 2's pairing pairs):
       - every paragraph's mark state is Word's, except split and merge (S1 to S4, 4b) and the emptied paragraph
         beside the alignment tie (Z1, Z2). R4 can't reach that case until the tie is settled.
       - 12 are identical to Word's, line for line (the runs included): every body-end pair but the two with an
         edited word, and t1 to t6 and t9. So R2 and R3 give Word's runs.
       - Inside paired paragraphs, what remains is grouping and order (phase 5). So are a deleted cell's properties
         and the control forms, which stay docx4j's by design.
     - **The validity set** (100 pairs; 707439405 against ca2092981, 4 December 2026; it replaced the rerun of
       9be0a173f, which wasn't run):
       - all compare; text exact both ways; no revision inside an opposite one, nor a deletion inside an open
         w:customXmlInsRange; no new schema errors (the same 188, in the same 24 pairs); tables round-trip 100 of 100
         both ways, every cell ending in a paragraph; no dfx:, ins: or del: markup reaches any redline.
       - The paragraph sequence is exact in 100 of 100 accepted (was 96) and 99 rejected (was 74). All four
         structure checks pass in 99 (was 70). Thirty pairs changed status, 29 of them fixed; 75 redlines changed.
       - The one failure is a newer document whose body ends in two block-level mc:AlternateContent blocks, each
         branch holding one paragraph. They follow a stretch too large to diff (5,628 tokens older, 244 newer) and
         are inserted whole. So the body's final mark, read through the first Choice, is an inserted one, and
         rejecting leaves one empty paragraph too many. ca2092981 failed this pair accepted instead.
       - The other pair with that newer document passes, but only because its older body also ends in an empty
         paragraph. There the stretch is diffed as one sequence, and the last block's branches disagree: the w14
         Choice's mark is inserted, the Fallback's kept.
       - Open, not 4a's form: a container's last mark inside block-level mc:AlternateContent, and one
         mc:AlternateContent's branches marked differently.
       - New markup: a block control inserted whole (w:customXmlInsRange) in 2 pairs, balanced, adding no schema
         error. A paragraph whose mark alone is inserted or deleted appears in 42 pairs, one paragraph each (38
         inserted, 4 deleted; was 5 pairs).
       - The guard's "not strictly nested" warnings: 9 (in 4 pairs), was 14 (in 8). Two are a deleted equation
         inside an inserted element.
       - Stretches written whole: 29 for an unpaired table or control and 1 too large, in 28 pairs (was 30 and 1,
         in 29).
       - Word's redlines of the set weren't read.
     - **The benchmark** (707439405 against a5bb62017, 4 December 2026):
       - Test 92.55 (was 91.05), dev 92.80 (was 91.73). All 685 and all 48 compare; none fails or times out; text
         integrity holds in every one.
       - On test, insertion F1 went from 0.930 to 0.943, deletion F1 from 0.810 to 0.839, and fidelity from 0.991
         to 0.995 (its styles measure from 0.971 to 0.986).
       - The structural round-trip (§2.6) fails none of the 685 (was 125) and none of the 48 dev pairs (was 7).
         That check sets empty paragraphs aside.
       - Ranges written whole:
         - the guard: none (was 6). The six ranges are now planned as unpaired tables or controls;
         - the 5,000-token fallback: none (was 40);
         - the driver: 9 stretches in 7 pairs, each an unpaired table or control.
       - 632 pairs moved, 507 up. By half a point or more, 305 went up and 19 down.
       - The 70 pairs that had a range of 5,000 tokens or more went from 89.40 to 93.27; the other 615 from 91.23 to
         92.46. Phase 3's one fall, a cell of short paragraphs each extended, went from 73.44 to 98.48.
       - The run took 14 minutes at two JVMs, as before; the slowest pair took 3.7 s.
     - **What the benchmark shows next.** These are shapes from the scoring session's reading of Word's references:
       - **A. An empty paragraph as an anchor.** The older has [P, empty] and the newer [empty, P′]. The top-level
         alignment matches the two empty paragraphs, so P and P′ fall on opposite sides of them and are written
         whole. Word pairs P with P′ and writes the empty paragraph as inserted on one side and deleted on the other.
         This is the tie of §3.4 (Z1, Z2). On test it occurs 594 times in 216 pairs, the largest gap left at
         paragraph level.
       - **B. An empty paragraph filled.** Where the older has an empty paragraph and the newer has text, 4a deletes
         the empty paragraph and inserts a new one, because an empty paragraph shares nothing under R1. That is
         Word's form one against one between anchors (§3.4). Word's references, though, write that form much less
         often:
         - Word's references: 1,039 times in 360 test pairs;
         - 4a: 6,513 times in 588 pairs;
         - a5bb62017: 10 times in 9 pairs (its word diff put the text into the empty paragraph).
         So Word fills an empty paragraph in contexts the rounds haven't measured. No score sees this, since
         paragraph marks aren't scored tokens, but a reader sees a deleted mark beside each new paragraph.
       - **C. A short paragraph extended.** A heading of 52 characters extended to 597 measures 8.7%, below 2/15. In
         a body, Word pairs it. In a cell, Word writes the same shape whole (7.2% to 9.1%). So Word's pairing differs
         by context: body against cell, the gap's shape, or the paragraph's style. The largest fall, 9.45 points, is
         this shape.
       - **D. Word alignment inside a pair.** A paragraph diffed alone can align worse than it did within a long
         sequence. One case is a sentence inserted before a kept one, where the words alternate inserted and deleted
         because the spaces between them match. That is phase 5's: spaces as tokens.
   - **4b, built (4 December 2026): a split or merge marked as Word marks it.** Fable designed and built it; Opus
     reviewed the design and the diff and reran the tests and probes (D5).
     - **The rule** (Word's rounds 1, 2 and 5). An unpaired paragraph beside a pair is a further part of the pair's
       paragraph when its text is found, in order, in what the pair leaves over of the other side's paragraph. For a
       split the unpaired paragraph is a newer one; for a merge it is an older one.
       - The paragraph is cut where the two parts share the most with their slices.
       - The unpaired part is measured by R1's measure against its slice, as far as the outermost token they share.
         It must reach 2/3 of the longer, in whole numbers.
       - The paired part must still reach 2/15 of its own slice.
       - Parts are added one at a time, so three or more work.
     - **Word's data:**
       - an unedited split or merge measures 1, and Word marks it;
       - with one word of ten edited in one half it measures 0.90, and Word marks it (S1 to S4);
       - with both halves edited it measures 0.48, and Word doesn't mark it: it writes a pair and a paragraph
         inserted whole (§3.2).
     - **2/3 is provisional.** Word's value lies above 0.48 and at or below 0.90. Another reading fits the same data:
       the text the pair deletes must run to its edge beside the unpaired paragraph. A Word round is to tell them
       apart.
     - **Measuring the slice only as far as the outermost shared token** lets the middle part of three pass, though
       its slice still holds the third part's text. It also makes "A. B. C." becoming "A." and "B." a split, with C
       deleted at the end of the second. Word's form for that is unmeasured.
     - **The form is Word's.**
       - In a split, every part but the last has its mark inserted and keeps its own properties. The last keeps the
         mark, with its properties diffed against the older paragraph's and recorded in a `w:pPrChange`. A merge is
         the mirror, with the marks deleted.
       - Text deleted where the parts met, with the joining space, ends the first paragraph, before its inserted mark,
         where Word puts the deleted space. In a merge the inserted space heads the second paragraph.
       - Each part is an ordinary pair of the part and its slice, so the XSLT and the container-end forms are
         unchanged.
       - Where an equally good cut falls between two runs, it is taken. Otherwise the run is cut and reopened with its
         properties; rejecting then gives the text in two runs where there was one, which Word counts as no change.
       - Which paragraph Word gives which properties is unmeasured.
     - **Left as 4a writes it** (a pair and a paragraph written whole):
       - a cut inside a text token, inside a field, or inside anything but a run and its text (a hyperlink, a smart
         tag, an inline control);
       - a part that ends a section (a `w:sectPr`) and whose mark would be marked;
       - anything between the parts (a range marker, a table);
       - an empty paragraph.
     - **Out of scope:** parts each below 2/15 of the whole, which leave no pair to start from; and a part that found
       a pair elsewhere.
     - **Tests:** ParagraphPairingTest has 35 cases (was 26). Each round-trips through docx4j-core, with its mark
       states asserted:
       - round 1's split and merge, in Word's exact form;
       - S1 to S4;
       - how much of a half may be edited: 3 words of 10 replaced is a split, 4 isn't;
       - the word beside the cut replaced;
       - the halves swapped, which isn't a split;
       - three parts, each way;
       - at a body's, a cell's and a control's end;
       - before a changed tail;
       - the cut inside a run and between runs;
       - each case left as 4a writes it.
     - **The module and timing:** docx4j-diffx-tests gives 116 pass, 1 skipped as before, and no golden moved. The
       3,000-paragraph case takes 2.3 s, as before. A 2,000-word paragraph split with 800 words deleted between its
       halves compares in about 1.6 s (1.2 s at 4a), JVM start included.
     - **Word's probe pairs through it:**
       - every paragraph's mark state is Word's in round 1's split and merge, S1 to S4, and round 2's case with both
         halves edited (still a pair and a paragraph inserted whole);
       - inside the parts, only the order of an insertion and a deletion differs (phase 5);
       - nothing else in the three pairs changed, and accept and reject give each pair's paragraphs exactly.
     - **The validity set** (100 pairs; 0aa32a5ff against 707439405, 4 December 2026):
       - Every redline is byte for byte 707439405's, so every count is unchanged. The set holds no split or merge:
         even under a looser test, the best candidate measures 0.4.
       - The scoring session also built 18 pairs of its own, of invented text. All are exact both ways in text and
         paragraph sequence, with no nesting and no schema errors.
       - 4b marked a split or merge in 15 of the 18: edited parts, three parts, in a cell, at a cell's last paragraph
         and at the body's end. 707439405 wrote all 15 whole. A run cut in a bold run rejects to three bold runs where
         there was one.
       - It doesn't mark the other three, as designed:
         - one second part, mostly new, is below 2/3;
         - a paragraph inserted between the parts leaves the part not next to the pair;
         - where the older's neighbour is changed too, the second part is paired with that neighbour, sharing only
           three short words, before 4b sees it unpaired. Whether Word pairs those is unmeasured.
     - **Gates to run:**
       - a Word round: the threshold or the adjacency reading, an edit at the cut, each part with its own
         properties, a split at a container's end, parts of very unequal length, a paragraph inserted between the
         parts, a part whose changed neighbour shares little with it, and docx4j's redlines opened in Word;
       - the benchmark.
     - **Found in review, not 4b's:** `Differencer.diff` called without the relationships parts fails on any
       `w:hyperlink`, because the XSLT's relationship call can't be resolved. Callers that pass the parts aren't
       affected.
   - **4c: 4a and 4b revised after Word's rounds w7 and w8** (§3.5, §3.6; built, its gates to run). Fable builds it; Opus reviews (D5).
     - **R5. An empty paragraph is never an anchor** (§3.5, A).
       - A container's children are aligned without matching empty paragraphs. Empty means no text and nothing else
         in its content: no drawing, object, field, symbol, tab, break or note reference; only properties, range
         markers and runs holding none of these.
       - Empty paragraphs fall into the gaps. There two empty paragraphs still pair by their markup, below any pair
         sharing text, in order with the other pairs. So a paragraph pairs with its edited version across an empty
         paragraph, which is inserted on one side and deleted on the other.
     - **R6. An empty paragraph inserted after a pair** (§3.5, A, older [empty, P], newer [P′, empty]).
       - Where a newer empty paragraph directly follows a pair's newer paragraph, and no older paragraph is left in
         the gap after the pair, it is the later part of a split at the pair's end. The pair's mark is inserted and
         the empty paragraph keeps the mark.
       - There's no mirror: an older paragraph after a pair, empty or not, is deleted whole, mark and all (§3.2,
         §3.5).
     - **R7. The later parts decide** (§3.6).
       - Every part of a split or merge after the first must be found in its slice at at least 17/20 (0.85, in
         whole numbers: 20 x common >= 17 x the longer). That is provisional: Word's value lies above 0.80 and at or
         below 0.90.
       - The first part need only reach 2/15 of its own slice.
       - The last part's slice runs to the paragraph's end, so 4b's trimming to the tokens shared goes. A middle
         part's slice ends at the next cut.
       - Whichever paragraph the pairing paired, the parts are tested in document order.
     - **R8. Parts needn't be adjacent** (§3.6, a paragraph inserted between). Unpaired paragraphs on the parts' side
       standing between two parts, in the same gap, are written whole between them.
     - **R9. A split before a weak pair** (§3.6, the changed neighbour). A paragraph paired with a changed neighbour
       that continues the pair before it at R7's measure is taken as a part, and the neighbour is written whole.
     - **Kept:** 4b's form, properties, fallbacks, and the container's end.
     - **Tests:**
       - w7's empty-paragraph cases (A1 to A7);
       - w8's edit limit both ways (k = 1 and 2 for the later part, a split and not; k = 5 for the first, a split),
         merges likewise;
       - three sentences into two, not a split;
       - a paragraph inserted between the parts;
       - the changed neighbour;
       - 4b's cases restated where R7 changes them.
     - **Gates:**
       - Word's probe pairs, rounds 1, 2, 5, 7 and 8: every paragraph's mark state Word's, moves aside;
       - the validity set;
       - the benchmark, with the count of an empty paragraph deleted beside one inserted (§3.5, B).
     - **Built (4 December 2026),** by Fable in its worktree. Opus reviewed the diff, sent it back once, and reran the
       tests, timings and probes.
       - **R5.** Among a container's blocks, only paragraphs that aren't empty are aligned. Each stretch between two
         anchors takes its empty paragraphs with it. A stretch of only empty paragraphs, the same on both sides, is
         unchanged; any other is a changed range. Two identical empty paragraphs that pair there are written as they
         are, outside the range.
         - Above `mostCandidates`, a range is first aligned on its words, as before.
         - Two empty paragraphs weigh a millionth of their markup's likeness, so however many a pair sharing text
           crosses, they never take its place.
         - The first build made each empty paragraph a difference in the alignment itself, and ran out of memory on
           12,000 paragraphs each followed by an empty one. The build as committed takes 4.3 s there, as 4b did
           (4.2 s), with the same redline.
       - **R6** applies only where the pair's newer paragraph has text and ends no section, and not where it is
         unchanged (then it is an anchor, and Word's form is unmeasured).
       - **R7.** A later part is measured from the first token it keeps: where several cuts are as good, the last.
         - In a split that is the cut made. In a merge, text inserted where the paragraphs join heads the second
           paragraph, and isn't counted against it, as text deleted where a split's parts met isn't. Word marks both.
         - Counted, the two words inserted at a merge's join would put the second paragraph at 0.84.
         - The part's own words that aren't found still count, so the edit limit holds.
       - **R8.** A part with paragraphs between it and the next must reach 17/20, the first part too. Only a first
         part next to the second keeps the 2/15 allowance, as measured. Otherwise a new paragraph a few places away
         that shares a little with the start of the paragraph cut could be taken as a part.
       - **R9.** A paragraph is taken from its pair with a neighbour only if more of it is found in its slice than in
         that neighbour. Otherwise a paragraph almost the same as the older's next one would be taken, and that one
         deleted whole.
       - **A risk left:** an adjacent first part needs only 2/15. So a new paragraph made of text deleted from the
         start of the next, edited, paragraph is written as a split. Accept and reject stay exact.
       - **Tests:** ParagraphPairingTest has 43 cases (was 35):
         - w7's empty-paragraph cases;
         - the edit limit both ways;
         - the first part's allowance, and that allowance not reaching across another paragraph;
         - three sentences into two;
         - text deleted or inserted where the parts meet;
         - a paragraph between the parts;
         - a changed neighbour, and its counter-case;
         - a body of empty paragraphs (also above `mostCandidates`).
       - **The module:** docx4j-diffx-tests gives 124 pass and 1 skipped, as before, and no golden moved. The
         3,000-paragraph case takes 2.3 s; 4,000 paragraphs each followed by an empty one take 2.5 s, as 4b did.
       - **Word's probe pairs** (all 28 of rounds 1, 2, 5, 7 and 8) round-trip exactly. Every paragraph's mark state
         is Word's except:
         - the eight-way split, a move for Word, where no part reaches 2/15;
         - round 1's two paragraphs paired below the measure;
         - round 2's Chinese sentence.

         The last two are as before 4c. The empty-paragraph tie of §3.4 is now Word's.
       - **The validity set** (100 pairs; bbcc0f209 against 0aa32a5ff, 4 December 2026):
         - Every check holds as at 4b. All compare; text is exact both ways; the paragraph sequence is exact in 100
           accepted and 99 rejected (the same block-level mc:AlternateContent pair); tables 100 of 100; no nesting; the
           same 188 schema errors.
         - Six redlines changed:
           - a 77-token paragraph that was deleted whole is now paired with its edited version (R5);
           - four empty paragraphs deleted and reinserted are now kept;
           - an inserted empty paragraph after an edited one now keeps the mark (R6);
           - the rest regroup paragraphs written whole around empty ones.
         - This set has few empty paragraphs next to edits. An empty paragraph deleted beside one inserted whole
           occurs 5 times, at both builds, none a paragraph deleted and reinserted.
       - **On the scoring session's purpose-built pairs** (invented text), all exact both ways:
         - The edit limit follows 17/20: 8 of 10 and 16 of 20 kept are written whole; 9 of 10 and 17 of 20 split or
           merge.
         - A split with a changed neighbour now splits.
         - **Open:**
           - "A B" into "A", a new paragraph, "B" splits on the wrong paragraph. The new paragraph, next to the
             pair, is taken as the first part (it needs only 2/15, sharing three short words), and A, one place
             further, is written whole. The candidates are to be compared, not the first that passes taken.
           - Near the threshold, splits and merges differ. With 15-word parts keeping 13 (0.867 of the words), a
             split engages in one position of the two words replaced, and its merge mirror doesn't. The measure is by
             characters, not words, so the share isn't 0.867, but a split and its mirror should measure alike.
       - **Found by a new content check, not phase 4's** (pictures, fields, note references, equations and symbols,
         compared in the accepted and rejected views; the same at 4b and 4c):
         - deleted content dropped where it should be marked deleted, so rejecting loses it: a `w:pict` (2 pairs), a
           `w:fldSimple` (1) and an endnote reference (1);
         - an inserted `w:pict` not marked inserted, so rejecting keeps it (1 pair);
         - Strict inputs lose their note references (3 pairs, one of them a document compared with itself). That
           points to the Strict load or conversion, not the diff.
       - **The two split cases, fixed (4 December 2026),** by Fable. Opus reviewed the diff and reran the tests.
         - **The first part.** The nearest paragraph that passes at 17/20 is taken, before the first part as after the
           last. Only if none before the first part does is the paragraph right before it tried with the 2/15
           allowance. So a new paragraph next to the pair, sharing a few words, no longer goes ahead of the real
           first part a place further on.
         - The nearest, not the most alike, so that a split in three with its middle part edited takes the middle as
           the second part.
         - **The measure, made symmetric.** Before, only the slice was measured from the first token kept, and the
           part's own unmatched head was counted in full. A split and its mirror merge (B and B′ trading places as
           part and slice) then measured differently when their head words differed in length.
         - The measure is now stated whole in `Division`'s javadoc. Part and slice are each measured from the first
           token kept. Of the text before those tokens on the two sides, the shorter is a replacement where the parts
           met and counts against both. The rest is text only inserted or only deleted there, and counts against
           neither: the mirror of the two cases Word was seen to mark (§3.6), itself unmeasured.
         - A second test counts everything at 2/15, so that a paragraph nearly all new is no part merely for ending as
           the paragraph cut does.
         - On the scoring session's 61 purpose-built cases, every split and its mirror merge now decide alike. The
           wrong first part takes Word's form.
         - ParagraphPairingTest has 46 cases (was 43). docx4j-diffx-tests: 127 pass, 1 skipped as before; no golden
           moved. Word's 28 probe pairs give exactly the redlines they gave at bbcc0f209, and the timings are 4c's.
       - **The benchmark** (bbcc0f209, before the two split fixes, against 707439405; 4 December 2026):
         - Test 94.01 (was 92.55), dev 93.97 (was 92.80). All 685 and all 48 compare, none fails, text integrity holds.
         - On test, insertion F1 went from 0.943 to 0.958, deletion F1 from 0.839 to 0.866, and fidelity from 0.995
           to 0.996 (its tables measure from 0.994 to 1.000).
         - The structural round-trip fails none. The guard writes no range whole; the driver writes one stretch whole
           (an unpaired table), where 4a wrote 9.
         - 340 pairs moved, 304 up. By half a point or more, 241 went up and 12 down; on dev, 20 up and 3 down.
         - The run took 16 minutes at two JVMs (14 before), with other work running on the machine. The median pair
           took 2.8 s (2.4 s before).
         - **A** (an empty paragraph as an anchor) fell from 594 to 101 on test.
         - **B** (an empty paragraph deleted beside one inserted whole) didn't fall: 6,607 times in 594 pairs, against
           Word's 1,039 in 360. So it isn't A's by-product. Purpose-built pairs show Word's VM writing it as docx4j
           does (§3.5).
         - **Splits and merges.** 4b writes 27 splits and 16 merges, 12 and 7 of them where Word's reference has one.
           Most of Word's (610 and 460) are marks moving inside rewritten text, which 4b doesn't attempt. Of the
           clean ones, with both parts 17/20 or more, docx4j writes 4 splits (3 at Word's places, against Word's 7)
           and 3 merges (all at Word's places, against Word's 12). No pair with a docx4j split or merge fell.
         - **The falls.** The largest are pairings Word doesn't make, which R5 opened up. In one pair three short
           paragraphs, each across an empty one from its longer version, measure 13.6% to 15.4%; Word writes them
           whole. In another, a list rewritten item by item pairs with the words alternating over short common
           words.
         - **How the benchmark's Word pairs against this measure.** For each paragraph docx4j pairs, does Word's
           reference keep text at that place?

           | Measure | Paragraphs paired | Word pairs them |
           |---|---|---|
           | 13.3% to 15% | 217 | 35% |
           | 15% to 20% | 535 | 79% |
           | 20% to 30% | 1,105 | 96% |
           | 30% and over | 21,377 | 100% |

           With the body prefixes Word pairs below 2/15 (§3.5), no single threshold on this measure fits the
           benchmark's references either way. Word on the VM fitted 2/15 sharply (§3.4). The benchmark's references
           and the VM's Word may not decide alike (§3.5, round w9).
5. **Finer words.** Fable builds it; Opus reviews the design and the diff (D5). **DONE 5 December 2026** (Jason: "Mark
   it done (Recommended)").
   - Built in four steps: phase 5 (c79b42982), 5b (452434873), 5c (57e30eaac) and 5d (d5b3cdc32), plus its crash fix
     (3462505bf).
   - **Benchmark test:** 94.01 (phase 4) to 96.00, 96.81, 96.97 and 96.99. Dev against the Mac references: 93.97 to
     96.75.
   - Word's rounds w11 to w14 are read (§3.10 to §3.13), and its validity set and the wider 415 pairs pass.
   - Eight older defects in inserted and deleted content were found on the way, and are fixed to Word's forms with
     `Differencer.addComposedParts` (962063c43, 80cf11b87).
   - **Left open, named:**
     - the 19-character Han run Word pairs at 1/20 (§3.11);
     - Thai compounds, which Java's breaker splits finer than Word;
     - a last part after an inserted or rewritten paragraph, where Word writes the deleted head in the inserted
       paragraph (§3.12);
     - R16's two misses (§4, 5c);
     - the typed label's unmeasured readings: a tab, a section number, a table before;
     - Office 2010's pre-release namespaces at load (7 documents in the corpus, left by Jason's rule).
   - Punctuation and numbers as tokens: `PUNCTUATION` granularity, or docx4j's own tokenizer feeding diffx, D4.
   - No delete-and-reinsert of a space at a run boundary.
   - Prefer a pure insertion where the LCS ties (the case in §2.5). That may need a diffx change, or a
     docx4j-side pass merging a deletion and an insertion of the same text back into unchanged text.
   - Medium, and it moves every golden in docx4j-diffx-tests.
   - **The design (Fable, reviewed and approved by Opus, 4 December 2026).** A prototype of it, run on Word's
     redlines of 43 probe pairs (rounds 1, 2, 3, 5, 6, 7 and 8), took the paragraphs that differ from Word's (text,
     marks, and where each `w:del` and `w:ins` starts and ends) from 238 to 42. What is left is phase 4's and phase
     6's (mark states, moves), phase 3's (which of two swapped rows is kept), the pairing measure (two cases) and M5
     (§3.8). Of the 29 token cases of rounds 1 and 2, 26 come out as Word's; the other three are the Chinese
     sentence (pairing) and two where Word's unchanged text is in more runs.
     - **Tokens** (`WordTokens`), in a `w:t` only: each whitespace character; each run of Han, of hiragana, of
       katakana; each run of other letters and digits, an apostrophe between two of them included (`don't`, `3rd`);
       every other character alone (`$`, `,`, `.`, `:`, `(`, `/`, `@`, `&`, `-`, quotes, dashes, `…`). Provisional,
       for a round: other scripts without spaces (Thai), Arabic, Hebrew, Devanagari, the non-breaking space, a tab
       character, the soft hyphen, U+2019 as an apostrophe, an unspaced en dash, underscore, full-width digits.
     - **Runs:** diffx's diff can't match text across an element boundary only one side has, so a run split (no
       formatting changed) was deleted and reinserted. Adjacent runs holding only text, with equal properties, are
       merged in the documents compared, after the bookkeeping is stripped. Runs holding anything else (fields,
       tabs, breaks, drawings, note references) are left as they are. The same text under different formatting on
       the two sides is left to diffx, to be measured on the benchmark.
     - **Alignment** (`EditScript`): diffx aligns atoms, a word with the delimiters after it, by their words alone.
       Each stretch between two matched words is then written by one method: the two sides' common start kept, the
       older's rest deleted, the newer's rest inserted, the common end kept. So a run of changed words is one
       deletion and one insertion, deletion first (Windows, D9). The insertion beside existing words of §2.5 has no
       tie under this model: `for `, `either `, `party ` are the inserted atoms, each with its following space.
     - **The order** is one setting read in that method only, so phase 7 can write insertions first for Mac.
     - **The pairing measure is unchanged,** except that a run of Han, hiragana or katakana counts per character
       (provisional, Opus's ruling): Word pairs round 2's Chinese sentence with its one-character edit, which the
       measure, counting the run as one key, can't. The measure still reads a text node whole, so finer diff tokens
       don't change a row's, a cell's or a paragraph's keys.
     - **The fallback** (`LARGEST_DIFFED`, 5,000) counts atoms, what the matrix sees, so the largest matrix stays as
       it is. A range of the same text falls back later than before.
     - **For a Word round:** M5 alone and with tails of 1 to 12 words; ties (a repeated word, a list item added);
       a comma between two insertions or two deletions; the provisional delimiters and scripts; a case-only change; a
       space doubled; a changed word half bold; a field in a changed stretch; Han and kana at several shares,
       unrelated sentences included. Three phase 5 redlines can be opened in Word in the same round.
   - **Built (4 December 2026),** by Fable in its worktree. Opus reviewed the diff, sent it back once, reran the
     tests and committed.
     - **Sent back: formatting boundaries.** Merging runs alone made seven goldens worse. Where one side changes a
       word's formatting, the merge erased the other side's run boundaries around it, and the text after the word
       was deleted and reinserted. The benchmark's documents, made by rejecting and accepting one markup, have
       their boundaries at exactly those places on both sides, so the merge would have cost there. The everyday
       case was already broken before this phase: a sentence in one run, the newer with a word made bold.
     - **The fix** (`RunBoundaries`): before a script is made, the two sides' text is aligned by words, whatever
       runs it is in. Wherever one side has a boundary between two runs of text, the other side's run is split at
       the matching place, with its own properties. So a run is matched with a run, and a word made bold is a
       `w:rPrChange` and nothing else, either way round. Only runs of text alone are split; anything else between
       two runs (a bookmark, a hyperlink, a tab's run) keeps them apart. A boundary inside a word isn't split at
       (provisional). Over 4 million cells, the sequences are left as they are.
     - **Also built:**
       - runs inserted whole and deleted whole next to each other are written deletion first;
       - the fallback (`writeWhole`) writes the older deleted, then the newer inserted, through the same setting;
       - Japanese's prolonged sound mark (U+30FC and its half-width form) continues a kana run (provisional).
     - **Differs from the design:** only runs holding nothing but text are merged; the measure's mapping
       (`Division.map`) needed no change; a no-break space is white space to the tokenizer, but isn't made a diffx
       space token, so the driver's own tests of white space answer as before.
     - **Tests:** docx4j-diffx-tests gives 143 pass and 1 skipped (127 before). `WordsAsWordComparesTest` is new:
       Word's own marking of rounds 1 and 2's token cases and of the grouping cases; run splits; a word made bold;
       the order setting; the provisional cases. Six assertions moved: two split forms (now Word's one deletion and
       one insertion), a cut at a semicolon (now a split, punctuation being a token), two size-limit tests made
       larger (the limit counts words), and one run merged.
     - **Goldens:** 31 of the 42 files changed, each checked by class. In `wml_p`: 7 mark fewer words than before
       (the run boundaries), 5 group a run of words into one deletion and one insertion, 4 move the space to follow
       an insertion, 1 has fewer runs, and 3 are unchanged. Every replacement is written deletion first. Accept and reject give
       each golden's inputs exactly.
     - **Word's probe pairs** (43, rounds 1, 2, 3, 5, 6, 7 and 8): the paragraphs that differ from Word's fell from
       238 to 40. Of the 29 token cases, 27 are Word's exactly; the other two differ only in how Word splits
       unchanged text into runs. What is left is other phases' (mark states and moves, 23; which of two swapped
       rows is kept, 12), the pairing measure's (the round 1 rewrite, 2), M5 (1) and those two. Accept and reject
       give each pair's text exactly.
     - **Timings:** the 3,000-paragraph case 1.95 s (was 1.99 s), and 4,000 paragraphs each followed by an empty
       one 1.63 s (was 1.57 s), best of five.
     - **The validity set** (100 pairs; c79b42982 against bbcc0f209, 5 December 2026):
       - 74 redlines changed, 73 of them in their words only: every paragraph's state is as before. No pair marks
         more words. Words deleted went from 36,572 to 36,252, and words inserted from 19,243 to 18,920.
       - A deletion right before its insertion went from 58 to 148, and an insertion before its deletion from 220
         to 5. `w:rPrChange` went from 164 elements to 132, covering 688 characters to 932 (runs merged).
       - Every other check is as at bbcc0f209: text exact both ways; the same 188 schema errors; no nesting; the
         content check's findings. The guard fires 3 times in 2 pairs, where it fired 9 times in 4: the equation
         pairs no longer trigger it.
       - **One regression:** the other pair with 4a's failing newer document (above: a body ending in two
         block-level mc:AlternateContent blocks). The range holding the blocks was diffed as one sequence, because
         such a block wasn't written whole as a table or a control is. The aligner matched the older's paragraphs
         into an inserted block's branch, so text was deleted inside an inserted element. The guard wrote the range
         whole, and that fallback lost the body's single final mark: rejecting gave three paragraphs where the older
         has two. bbcc0f209 had matched into the block too, but its script happened to nest: diffx's slicing,
         which phase 5 had switched off, pinned the older's paragraph to the range's first.
       - The synthetic sets (90 pairs) are exact in every check. Two pairs changed paragraph by paragraph, both from
         the two split fixes of 703f444fe.
     - **Fixed (5 December 2026),** by Fable, from the validity session's invented-text reproduction: seven
       variants, the block alone being enough. Opus reviewed the diff and reran the tests.
       - A block-level mc:AlternateContent is written whole, as a table or control is. So the paragraphs around it
         are paired or written whole by phase 4's rules, and nothing is matched into a branch.
       - At a container's end, a block-level mc:AlternateContent whose branches each end in a paragraph is the
         container's last paragraph. In each branch the last paragraph is paired with the other document's last,
         its mark kept, so whichever branch a reader takes, one mark ends the container. That is provisional:
         Word's form is unmeasured. It also covers 4a's one standing failure, the same newer document after a
         stretch too large to diff.
       - An ending stretch with one side only, or whose difference can't be written, follows the container-end
         rule.
       - diffx's slicing is back on; it is sound under word equality. Where both phase 5 scripts fail the guard,
         diffx's own alignment is tried before a range is written whole.
       - **Open:**
         - Two blocks ending the body, with different numbers of branches: the older's is deleted whole, and
           rejecting leaves an empty paragraph after it (logged).
         - docx4j-core's `acceptAll` and `rejectAll` don't resolve marks inside mc:AlternateContent. That was found
           here, and is a separate issue.
       - **Tests:** `LastMarkInAlternateContentTest` (6), read branch by branch. docx4j-diffx-tests gives 149 pass
         and 1 skipped. Word's probe pairs give 40, exact; no golden moved; timings as before.
     - **The validity set again** (47e5a5cc3 against c79b42982, 5 December 2026), with two new checks: each
       paragraph's properties after accept and reject against the newer's and the older's, and paragraph marks counted
       in text boxes and mc:AlternateContent branches too.
       - Both block-level mc:AlternateContent pairs are now exact: reject and the round trip are 100 of 100 (were 98).
         The seven variants are exact, one of them for the first time.
       - One pair changed that nobody predicted. A paragraph whose newer version adds a run holding a drawing in
         mc:AlternateContent, its VML Fallback a text box, now loses the older's numbering, indent, spacing and
         justification on reject: its `w:pPrChange` is empty. The aligner matched the older's `w:pPr` into the
         text box's paragraph, inside the inserted run. The guard didn't see it, since it checked only for deleted
         content inside an inserted element and the reverse.
       - The properties check finds the same loss at bbcc0f209: it predates phase 5. c79b42982 avoided it only
         because its script failed another check. The check also found older defects in every build:
         - a deleted paragraph border's `w:space` written as `xml:space`, and so lost on reject (5 paragraphs in 4 pairs);
         - `w:spacing` of 0, 0 and auto appearing on 5 paragraphs, in 2 pairs, that have none. It turned out to be the
           check's own error. Those inputs give a paragraph two `w:pPr` elements (invalid markup Word tolerates):
           the first holds the numbering, the second the spacing. docx4j reads both, as one, and the check read only
           the first;
         - `w:cnfStyle` emptied in Strict inputs, which docx4j-core's Strict load does, not compare.
     - **Fixed (5 December 2026),** by Fable; Opus reviewed and reran the tests:
       - The guard refuses anything matched (an element, properties included, or text) inside an inserted or deleted
         element. Content inside either is all inserted or all deleted. The forms the driver writes itself (marks,
         splits, merges, container ends, rows, cells) never pass through it. On an invented-text reproduction, the
         `w:pPrChange` now records the older's properties, and the text box is untouched.
       - `diffx2wml.xslt` writes a deleted attribute named `space` as `xml:space` only on text elements (`w:t`,
         `w:delText`, `w:instrText`, `w:delInstrText`, `m:t`). Elsewhere (borders, `w:cols`) it is the element's
         own `w:space`.
       - docx4j-diffx-tests gives 151 pass and 1 skipped. No golden moved; the probe pairs give 40, exact.
     - **The validity set on 6c0c6b7a6** (5 December 2026) passes every check: text, paragraphs, the round trip,
       tables and nesting all 100 of 100, and the properties check clean apart from docx4j-core's Strict
       `w:cnfStyle`. Five redlines changed from 47e5a5cc3, all in their words only. Four restore a deleted border's
       `w:space`. The fifth is the text-box pair: it is written as the older's content deleted and the newer's
       inserted, as at c79b42982, and reject restores its properties. The guard fires in 2 pairs (3 lines), and no
       pair is newly refused. The synthetic sets and the seven variants are exact.
     - **The benchmark, dev** (3f62a7fec, 5 December 2026):
       - 95.66 against the Mac references (bbcc0f209: 93.97), 95.71 against the Windows references (93.99).
       - All 48 written; no failure, timeout or integrity failure. No stretch written whole and no guard line.
       - The median pair took 2.5 s (bbcc0f209: 2.6 s on the same machine).
       - Deletion F1 went from 0.876 to 0.909 (Windows: 0.910), insertion F1 from 0.946 to 0.963. Fidelity is 0.998
         at both builds.
       - §2.5's shape: changes whose two sides share edge tokens fell from 1,735 to 527 (Word: 1,112). Their edge
         tokens fell from 4,187 to 696 (Word: 1,483). Word's are mostly a single punctuation token, which its word
         unit carries and the scorer splits off.
       - 35 pairs moved by half a point or more, 32 up and 3 down. The three falls:
         - Two are where Word marks more than the changed words: it writes a paragraph whole that docx4j pairs, or it
           marks kept words through a rewritten stretch. At bbcc0f209, kept words deleted and written again had
           matched part of that by accident.
         - One of the two is, by position, closer to Word than before; the scorer compares bags of tokens.
         - In the third, the fall is real by position as well: the same two causes, more of them.
       - The structural round trip fails none. docx4j writes no splits (as before) and 2 merges (none before). One
         merge is at Word's place; Word has no merge at the other.
       - Formatting: the 13 pairs where Word records formatting changes rose as the rest did. docx4j's own
         `w:rPrChange` count fell from 1,616 to 399.
       - Pairings at 13.3 to 15%: docx4j pairs 22 and Word 9 of them (bbcc0f209: 21 and 8).
       - **A defect, new at phase 5.** In one dev pair, one paragraph's unchanged 22-token tail is deleted and written
         again just before itself, beside a deletion of 64 tokens. bbcc0f209 kept the tail, and Word keeps it too.
       - **Fixed (bfe6c9d8b, 5 December 2026),** by Fable; Opus reviewed and reran the tests. The benchmark session's
         invented-text copy of the paragraph reproduced it alone.
         - The cause is in diffx's table. Every `w:r` start tag equals every other, and so do the tags inside two runs.
           So the table counted a path taking the newer run's tags from one older run and its text from another, as
           long as the right path. The walk took it.
         - Now each run of text is partnered with the run of the other side holding most of the words its own are
           matched with, where that is mutual (`RunBoundaries.runs`). In the alignment a run's tokens equal only its
           partner's (`EditScript`). A run with no partner is as before.
         - The tail is kept. Word's round w11 pairs give the same redlines as before, and no golden moves. The probe
           pairs give 40, as before. docx4j-diffx-tests gives 152 pass and 1 skipped.
     - **Word round w11 read** (§3.10). Of the provisional rules, the no-break space, U+2019, the other delimiters,
       Arabic, Hebrew and Devanagari are measured as built. These differ:
       - ties (Word changes late);
       - a tab or break in a changed stretch;
       - both soft hyphens;
       - Thai;
       - full-width katakana;
       - M5, now a threshold;
       - a changed stretch across a formatting boundary;
       - the Han and kana pairing ruling, contradicted.

       Two are phase 4's and appear here: body cuts, which Word pairs, and a cross-anchor match.
     - **The benchmark, test** (3f62a7fec, 5 December 2026; Jason's word in the benchmark session):
       - **96.00** on 685 of 685 (4c: 94.01). No failure, timeout or integrity failure.
       - 15 minutes at two JVMs; the median pair took 2.6 s (4c: 2.8 s).
       - Insertion F1 went from 0.958 to 0.974, deletion F1 from 0.866 to 0.909. Fidelity is 0.996 at both builds.
       - By position, mean text F1 rose from 89.70 to 92.63, about as much as by bag (91.19 to 94.18).
       - The structural round trip fails none.
       - Splits went from 27 to 37 (17 where Word splits), merges from 16 to 37 (14 where Word merges).
       - One stretch written whole, as before.
       - §2.5's shape: changes whose two sides share edge tokens fell from 22,211 to 6,689 (Word: 14,019).
       - docx4j's `w:rPrChange` count fell from 26,605 to 6,401 (Word: 1,672). The pairs where Word records
         formatting changes rose as the rest did.
       - 551 pairs moved by half a point or more, 465 up and 86 down.
         - 17 of the falls hold level or rise by position.
         - 33 are where Word marks more than the changed words.
         - 14 are paragraphs Word writes whole and docx4j pairs.
         - 20 are kept words docx4j deletes and writes again. The largest is a short paragraph whose opening
           phrase recurs.
         - 2 are paragraphs Word leaves unchanged, where docx4j deletes one `;`: a list paragraph whose items end
           `; x …`, with new text inserted before each `; `.
       - **New with phase 5:**
         - **The guard fires in 3 pairs**: a run's properties matched inside an inserted or deleted element. Each
           is written as the older's content deleted and the newer's inserted.
         - **A merge assembles a label from two paragraphs.** A label-only paragraph `(x) ` before one starting
           `(x) …` loses `x) ` and its mark, and its `(` joins the next paragraph. Word writes the label paragraph
           deleted and the newer's inserted whole, as 4c did.

       These four shapes go to 5b. The benchmark session is sending them with invented text.
   - **5b, the revision after round w11** (Jason, 5 December 2026: "go ahead with the phase 5 revision as you
     proposed"). Fable builds it after the tail fix, and Opus reviews (D5). Its gates are phase 5's: the tests, Word's
     probe pairs (w11's added), the validity set, the benchmark.

     The rules round w11 measured (§3.10):
     - **R10. Ties go late.** Among alignments of equal length, the earlier of two equal words is kept, and the change
       goes as late as it can (§3.10, 2).
     - **R11. A tab or a break is a delimiter.** A `w:tab` or a `w:br` between words stays only in a changed stretch's
       common start or end, as a space does. Inside the stretch it is deleted and inserted with the words around it
       (§3.10, 3).
     - **R12. Soft hyphens.** A `w:softHyphen` element doesn't end a word: the word runs on across it. The U+00AD
       character is a token of its own (§3.10, 3).
     - **R13. A changed stretch across a formatting boundary is one change:** one deletion, then one insertion. No
       space at the boundary is kept inside it (§3.10, 6).
     - **R14. Paragraphs align by their content.** Where two alignments tie by count, the one keeping more text wins,
       so a short paragraph never takes an unchanged one's place (§3.10, 7, the cross-anchor match).
     - **R15. A body paragraph cut to its first part is paired.** Where the newer paragraph's text is the older's
       first three words or more, the two are paired: the part kept, the rest deleted. This was measured at 2% and 8%,
       with short and with long neighbours. A cut in a cell, and a cut to one word, stay whole (§3.10, 7). An
       extension from a prefix is unchanged: Word writes it whole on the VM (§3.4, §3.10, 7).

     R10 as built, refined on the benchmark's evidence: words first; then the most delimiters kept beside the matched
     words (a list item's `; l next` keeps its `l` with the newer's after the semicolon, not one inside new text);
     then the earlier of two equal words. Spaces count as punctuation does. The direction of the last step is one
     switch (`RunBoundaries.tiesLate`).

     **Built (5 December 2026, 452434873),** by Fable; Opus reviewed it and sent it back once:
     - **The design.** The two sides' text is aligned once, by its words, before the diff (`RunBoundaries`), and diffx
       is held to it: a word equals only the word it is matched with. The view's tokens answer `equals()` as the
       alignment does, so diffx's slicing of a common start and end agrees with its table.
     - **The rules:**
       - R11: a run holding only a tab or a break is a delimiter entry.
       - R12: a soft hyphen run joins the words either side; U+00AD is a token.
       - R13: a changed stretch in more than one run is split at its ends, and its runs are matched with nothing.
       - R14: an anchor of a container's alignment gives way to an item crossing it that holds more text.
       - R15: `Bag.cutFrom`, with `CUT_WORDS` = 3. It is passed down as a parameter, false in a cell.
       - A split's or merge's cut is made only at white space.
     - **The review's two fixes:**
       - R15's cell test was a static counter, so two comparisons on two threads would have shared it;
       - a word's weight in the alignment (`WORD`) didn't outweigh every delimiter the largest table can count.
     - **Word's round w11:** ties, formatting, delimiters and cuts carry Word's marks. What remains in those pairs
       (7 paragraphs) differs in runs only: Word writes a tab, break or soft hyphen in the same run as the word after
       it, and divides a long deletion into runs differently. M5, scripts and Han wait for w12.
     - **The benchmark's six shapes** (invented text) give their intended forms with no guard:
       - the unchanged tail;
       - the repeated phrase;
       - both list-item shapes, now insertions only;
       - the label joined to its text, the text kept (4c's mark states, not Word's);
       - the label paragraph, deleted whole.
     - **Goldens:** 24 move.
       - Six are R13's: a changed stretch across a bold word is now one deletion and one insertion.
       - The body golden is R14's. Two paragraph orders tied by count; the longer paragraph now keeps its place,
         and less is marked.
       - The raw files follow these.
     - **Gates:**
       - docx4j-diffx-tests: 161 pass, 1 skipped.
       - Word's probe pairs (50 now, round 11 added): paragraphs differing from Word's fell from 87 to 76, and accept
         and reject text is exact on all 50.
       - The validity variants are unchanged, and the timings are as before.
     - **The validity set on 235443962** (5 December 2026) passes every check. Text, paragraphs, the round trip and
       tables are 100 of 100 each, and nothing is nested. A source build gives byte-identical redlines.
       - These are the same pair by pair as at 6c0c6b7a6: schema, package, content, shape, structure, the properties
         check (the core's Strict `w:cnfStyle` only) and the mark count. The guard and written-whole lines are as
         before too.
       - Four redlines changed, all within paragraphs, and their paragraphs' marks and counts are unchanged:
         - two write a deleted break with its deletion, before the insertion (R11, R13);
         - one keeps 370 words matched with their earlier occurrence, so a 74-word insertion moves from the
           paragraph's start to join a later one (R10);
         - one keeps a token whole where it was split, which is one insertion fewer (R10).
       - The synthetic sets (90 pairs) and the seven variants are byte-identical to 6c0c6b7a6's.
       - The set holds no soft hyphen, and R13 to R15 changed nothing in it.
     - **The benchmark's six shapes** are confirmed on its own build of 235443962, as above.
     - **The benchmark, dev** (235443962, 5 December 2026):
       - **96.32 against the Mac references** (phase 5: 95.66), **96.36 against the Windows references** (95.71).
       - All 48 written; no guard line, and nothing written whole. The median pair took 2.6 s.
       - Deletion F1 went from 0.909 to 0.923, insertion F1 from 0.963 to 0.968; fidelity 0.998.
       - By position, mean text F1 rose from 91.59 to 93.50.
       - §2.5's shape: no change keeps 4 or more edge tokens (phase 5: 15). Changes with 1 to 3 rose from 512 to
         781 (Word: 1,090); they are mostly the punctuation Word's word unit carries.
       - 12 pairs moved by half a point or more, 10 up and 2 down. One fall is the scorer's bag effect: it improves
         by position. The other is a paragraph where Word marks more than the changed words.
       - The structural round trip fails none. One split (Word has none there) and one merge (where Word merges).
       - Pairing: R14's new pairings at 15% and above are all ones Word makes too. At 13.3% to 15% the count is
         unchanged (docx4j 22, Word 9 of them).
       - **R15 against the measure.** Dev has one body cut, which Word pairs and 5b doesn't. The older paragraph is
         a bold title and 163 tokens; the newer is the title alone, then a new paragraph sharing words with the
         older. The cut is 8.3% of the older; the new paragraph is 13.4% of it, just over 2/15. The measure's pairing
         wins, where Word keeps the cut and inserts the new paragraph whole. For w12's cuts pair, and the 13.3% to 15%
         band, to settle.
     - **The benchmark, test** (235443962, 5 December 2026; Jason's word in the benchmark session):
       - **96.81** on 685 of 685 (phase 5: 96.00; 4c: 94.01). No failure, and no guard line. One stretch written
         whole, as before. The median pair took 2.5 s.
       - Deletion F1 went from 0.909 to 0.929, insertion F1 from 0.974 to 0.978; fidelity 0.997.
       - By position, mean text F1 rose from 92.46 to 94.31.
       - The structural round trip fails none.
       - §2.5's shape: changes keeping 4 or more edge tokens fell from 336 to 30 (Word: 415). Single-token edges rose,
         mostly the punctuation Word's word unit carries.
       - 261 pairs moved by half a point or more, 235 up and 26 down.
         - 7 of the falls hold level or rise by position.
         - 13 are where Word marks more than the changed words.
         - 5 are paragraphs Word writes whole and docx4j pairs.
         - One is kept text docx4j marks.
         - The two largest are Word's own rewrites: in one, Word deletes and writes again a closing bracket's
           punctuation; in the other, runs of words with a comment appended. 5b keeps that text, as a minimal diff
           would.
       - R15 (5b's form) brings 13 pairings below 13.3%, 12 of which Word makes too.
       - At 13.3% to 15% docx4j pairs 224 and Word 78 of them.
     - **Still to run:** round w12 (now read, §3.11, and built as 5c).

     **Round w12 measures the rest first.** Until it is read, these stay as built:
     - **M5's general rule:**
       - one to three kept words between a replacement of one, two or four words and a deleted tail of 4 to 10
         words (6 and 7 included);
       - the tail inserted instead of deleted;
       - the mirror, a deleted head before the kept word.
     - **Han and kana pairing:**
       - a Han run of 12 to 24 characters with one replaced;
       - real text against random characters;
       - `w:lang w:eastAsia="zh-CN"`;
       - hiragana alike;
       - a paragraph of two sentences.
     - **Thai:** more word breaks, to check a dictionary break iterator against Word's.
     - **Katakana:**
       - full-width words with and without the prolonged sound mark;
       - a word extended in the middle;
       - half-width against full-width.
     - **Cuts (for R15's edges):**
       - a cut to two words;
       - a cut in mid-sentence, with no full stop;
       - the last part kept instead of the first.
   - **5c, the revision after round w12** (Jason, 5 December 2026, asked whether Fable should build §3.11's five
     findings: "Build all five (Recommended)"). Fable builds it after the benchmark's 5b test run, and Opus reviews
     (D5). Its gates are 5b's, with w12's pairs added to the probe pairs.
     - **R16. Word's 2/15, inside a paragraph: the changed middle.** Take what lies between a paragraph's first change
       and its last, less the delimiters the two sides share at its ends. Its kept words are kept only if they share
       more than 2/15 of the longer side's middle. Otherwise the whole middle is one deletion and one insertion. What
       lies before the first change and after the last always stays.
       - The middle is measured as the pairing measure measures: characters of tokens, punctuation counted, spaces
         not. A word's letter run and digit run count as two tokens, so `alpha10` and `amber10` share `10`. This is
         in the measure only: the diff still replaces `alpha10` whole.
       - It fits 67 of the 69 paired paragraphs of rounds 1, 2, 5, 8, w11 and w12 with kept words in their middle.
         Each other unit fits fewer:

         | Unit | Fits |
         |---|---|
         | words | 66 |
         | characters | 65 |
         | punctuation counted | 66 |
         | spaces counted | 64 |

       - The two misses:
         - a 30-word middle at exactly 2/15, which Word keeps, while w12's exactly 2/15 is absorbed;
         - round 1's every-word-changed pair, which Word keeps `of` in at 2/31, and which the pairing measure already
           fails to pair.
       - PROVISIONAL in its unit. The switch is `RunBoundaries.keptStretches`.
       - The first formulation, each kept stretch against the changes either side of it alone, fitted every M5 case.
         But it would have absorbed 81 stretches Word keeps in rounds 1, 2 and 5: round 1 keeps `echo10` alone between
         4- and 8-word replacements. Fable found that against Word's redlines before building it.
     - **R17. A Han or kana run is one token for pairing too,** as in the diff. Two paragraphs whose text is all Han,
       kana and punctuation are paired at a share of 1/18.5 or more, not 2/15. PROVISIONAL: measured, with one case
       against it, its cause unknown (§3.11, 2).
     - **R18. Katakana's ー ends a unit** in the full-width form (U+30FC); the half-width mark (U+FF70) doesn't.
     - **R19. Thai is broken into words by Java's dictionary breaker** (`BreakIterator`, Thai). PROVISIONAL: it splits
       compounds finer than Word's (§3.11, 3).
     - **R15, revised: whole sentences.** A body paragraph is paired with another whose text is exactly its first
       whole sentence(s) or its last, whether cut or extended. That covers the part kept and the rest deleted, or
       inserted. Not a middle sentence; not a cut in mid-sentence; not in a cell. `CUT_WORDS` goes. A sentence ends
       at `.`, `!`, `?`, `。`, `！` or `？` before white space or the paragraph's end. One-word sentences are
       unmeasured.
     - **Built (5 December 2026, 57e30eaac),** by Fable; Opus reviewed it.
       - R16 as corrected: `RunBoundaries.absorb`, per paragraph, the switch `keptStretches` = `CHANGED_MIDDLE`.
       - R17: `Bag` counts a Han or kana run as one token. The two-paragraphs-all-East-Asian threshold is
         `HAN_KANA_DENOMINATOR` = 37 (2/37).
       - R18 and R19 are in `WordTokens`. One Thai breaker is made per run, as breakers aren't thread-safe. Without a
         Thai breaker in the runtime, a run stays one token.
       - R15: `Bag.sentences`, with `SENTENCE_WORDS` = 2. A sentence pair weighs at least `SENTENCE_PAIR` = 0.15
         among a range's candidates, so it wins over a pair at 13.3% to 15% (the benchmark's dev case) and loses to
         a stronger one.
       - **Word's probe pairs (55, round 12 added):** paragraphs differing from Word's fell from 117 to 58.
         - Every M5 case of rounds 2, w11 and w12 is Word's, and so is every katakana and cut case.
         - Left:
           - the 19-character Han run Word pairs at 1/20;
           - Thai's two compounds;
           - one round 5 paragraph at exactly 2/15, R16's named miss and the one regression;
           - the rest are run splits only.
         - Accept and reject text is exact on all 55.
       - **The benchmark's six shapes** are as at 5b, with no guard. No golden moves.
       - **Tests:** docx4j-diffx-tests gives 164 pass and 1 skipped. The tail-fix test's case with a word changed
         near the tail now writes the three kept words before it with the change, as R16 has it. The validity
         variants are unchanged, and the timings are as before (2.2 s and 1.7 s).
     - **The validity set on b06e8b914** (5 December 2026) passes every check. Text, paragraphs, the round trip and
       tables are 100 of 100 each, and nothing is nested. A source build gives byte-identical redlines.
       - Everything else is the same pair by pair as at 235443962: schema, package, content, shape, structure, the
         properties check (the core's Strict `w:cnfStyle` only), the mark count, and the guard and written-whole lines.
       - Nine redlines changed (10 body paragraphs), all R16's. A lone kept word between two changes now goes with them
         as one deletion and one insertion, and the formatting change it carried goes with it. Paragraph marks are
         unchanged.
       - In one paragraph a second lone word, past a barrier (a segment of its own), stays.
       - The synthetic sets and the seven variants are byte-identical to 235443962's. The set's inputs hold no Thai and
         no ー, and only one has Han or kana: R15, R17, R18 and R19 changed nothing in it.
     - **The benchmark, dev** (b06e8b914, 5 December 2026):
       - **96.75 against the Mac references** (5b: 96.32), **96.78 against the Windows references** (96.36).
       - All 48 written; no guard line, nothing written whole, structural failures 0. The median pair took 2.6 s.
       - Deletion F1 went from 0.923 to 0.933, insertion F1 from 0.968 to 0.972. By position, mean text F1 rose from
         93.50 to 94.13.
       - 9 pairs moved by half a point or more, all up. One recovers 5b's fall: Word marks more there, as R16 now
         does.
       - **R16, by position:** of the marks it adds, about 4 in 5 are Word's.
         - Deletions matching Word's rose by 429 tokens and extra ones by 106.
         - Insertions matching rose by 441, extra by 91.
       - **R15:** the benchmark's one body cut on dev is now paired as Word pairs it, at 8.3%: the title kept and the
         rest deleted. It is the only pairing below 13.3% on dev. The other bands are unchanged.
       - Dev has no Han, kana or Thai; test has Han in two pairs.
     - **The benchmark, test** (b06e8b914, 5 December 2026; Jason's word in the benchmark session):
       - **96.97** on 685 of 685 (5b: 96.81). No failure, and no guard line. Structural failures 0; splits and merges
         as at 5b. The median pair took 2.4 s.
       - Deletion F1 went from 0.929 to 0.933, insertion F1 from 0.978 to 0.980. By position, mean text F1 rose from
         94.31 to 94.54.
       - 127 pairs moved by half a point or more, 109 up and 18 down, all 18 real by position.
       - **R16, by position:** about 3 in 4 of the marks it adds are Word's (4 in 5 on dev).
         - Deletions matching Word's rose by 4,945 tokens, extra ones by 1,623; insertions likewise.
         - 10 of the falls are lone kept words Word keeps.
         - The largest is a 6-word kept stretch at the start of a long insertion. It is deleted and written again,
           in a pair where Word deletes nothing. The M5 rounds had no middle without a deletion and an insertion both;
           R16 is unmeasured there.
       - **R15, the sentence rule:** 56 new pairings below 13.3%, of which Word makes 36 and writes 20 whole. 6 of the
         falls are those. What separates the two is still to find.
       - **Han:** test's two Han pairs are kept, inserted and marked as Word does them, and R17 decides nothing there.
     - **Open after 5c:**
       - R16 in a middle with no deletion, or no insertion;
       - what separates R15's sentence pairings that Word makes from those it doesn't;
       - the typed label (§3.10a).
     - **After 5c, from the benchmark session's analysis** (5 December 2026, no new Word round):
       - **R16:** Word absorbs middles with a change on one side only as often as those with a deletion and an
         insertion both (about 7 in 10 either way, test and dev). Requiring both would lose more than it gains, so
         R16 stays as built. The forward cliff is a pair where Word deletes nothing at all.
       - **R15:** one feature separates Word's sentence pairings from the others: whether the paragraph directly
         before is unchanged.
         - After an unchanged paragraph, Word pairs 32 of 32 (two of them empty).
         - After a changed one, it pairs 5 and writes 20 whole.
         - No other feature separates them: the paragraph after, cut or extension, labels, word count. All 57 are first
           sentences, in the body.

         It is §3.10a's condition for a typed label.
     - **5d** (Jason, 5 December 2026, asked how phase 5 should finish, the R15 evidence being the test split's:
       "Word round, then 5d (Recommended)").
       - Round w13 first, on purpose-built pairs. Cut, extension and label paragraphs, each after a paragraph
         unchanged, edited, rewritten, empty, inserted or deleted, and at the body's start.
       - If Word confirms the condition, Fable builds it for R15 and for the typed label (§3.10a).
       - **Word confirms it** (§3.12), so 5d is built:
         - **R15, first parts:** a paragraph whose text is the other's first whole sentence(s), cut or extended, is
           paired only where the paragraph directly before is unchanged (matched; empty counts). Last parts are paired
           as before.
         - **R20, a typed label:** two body paragraphs starting with the same typed label are paired where the
           paragraph directly before is unchanged. The label is a number of up to three digits, or a single letter,
           then a full stop, then white space or the end. Its value and sequence don't matter, and a bracketed label
           or a word doesn't count.
           - The label is kept. The rest is compared on its own: by the measure (2/15 of the longer rest), diffed,
             or else written as one deletion and one insertion inside the paired paragraph.
           - That covers both of the benchmark session's cases: a label alone, extended (kept, the rest inserted); a
             label with two words, extended (kept, the two words deleted and inserted with the rest).
       - **Built (5 December 2026, d5b3cdc32),** by Fable; Opus reviewed it.
         - **"Before" is decided in two places:**
           - when the candidate pairs are weighed, each knows the item directly before it;
           - once the pairing is made, `byWhatIsBefore` drops a pair made only by a first part or a label unless the
             items before are paired and equal.
         - `Docx4jDriver.label()`. Where the rests are no pair of their own, only the label is kept.
         - The timings found the before-comparison weighed for every candidate pair (3.0 s, against 5c's 2.2 s). It is
           now made only where a pair can depend on it, and the timings are level with 5c's, though under another
           session's load.
         - Unmeasured readings, named in the javadoc:
           - a tab after the label's full stop;
           - a section number;
           - an unchanged table before;
           - a paragraph before changed in formatting only;
           - label-only writing for a pair also made by the measure;
           - `9.9.` alone taken as a first sentence.
         - **Word's probe pairs (57, round 13 added):** only w13's pairs moved, 96 lines differing to 88. Every
           first-part, body-start and label case is Word's. The two named last-part cases remain (§3.12), and the
           rest are run splits. Accept and reject are exact on all 57, checked by paragraph.
         - The benchmark's six shapes and the validity variants are as at 5c. No golden moves. docx4j-diffx-tests
           gives 166 pass and 1 skipped.
       - **The validity set on 7d3c2f75c** (5 December 2026): nothing changed. Every redline of the 100 pairs, the 90
         synthetic pairs and the seven variants is byte-identical to 5c's, and every check holds as at 5c. A source
         build gives the same. The set has no case for R15's new condition or for R20.
       - **Two crashes on a wider set of real pairs** (the validity session's 415 pairs, outside the validity set),
         where the comparison fails ("diffWorker failed") instead of writing a redline:
         - **Phase 5's own.** A `NoSuchElementException` comes from diffx's algorithm, called from `EditScript.of`
           with phase 5's view and equality. It first appears at 5b (235443962) and is still there at 5d. Nothing
           catches it. The driver should fall back to the next script there, and the cause is to find from an
           invented-text reproduction, which the validity session is making.
         - **Older than phase 5, a pre-release producer.** The older document declares `wps` as
           `http://schemas.microsoft.com/office/word/2008/6/28/wordprocessingShape`, Office 2010's pre-release
           namespace (its `wpc`, `wpg`, `wpi`, `wp14` and `w14` are pre-release too). It has a run-level
           `mc:AlternateContent` whose Choice requires it.
           - In the DOM the comparison builds, every unprefixed attribute inside that element has no local name (DOM
             level 1). diffx's loader then throws "Attribute must have a name".
           - It fails the same at every build back to 4c. With `wps` rebound to the 2010 namespace, it loads.
           - With the namespace rebound, docx4j-core then fails in `TraversalUtil.handleGraphicData` (a null
             `w:txbxContent`), on a text box whose `wps:txbx` holds no content.
           - Per Jason's rule for broken producers (name the producer, gather how often it occurs, decide later),
             neither is fixed yet.
           - **How often:** 7 of the kept corpus's 3,242,806 documents declare the pre-release `wps`, and each of the
             other five pre-release namespaces. The 2010 `wps` is declared by 2,878,687. This is the portfolio's xmlns
             histogram, 5 December 2026.
           - Reproduction: the validity session's `load-nameless` (invented letters).
       - **Phase 5's crash fixed (3462505bf, 5 December 2026),** by Fable; Opus reviewed it.
         - The cause was as read. `RunBoundaries` walked a paragraph's tokens flat, so the runs of a text box inside a
           drawing were read as the paragraph's own text. A word shared with the other side's run was matched across
           the nesting, which diffx's walk cannot write.
         - **The fix:** a run of anything but text, a tab, a break or a soft hyphen is one barrier, with all its
           descendants. The script's tries are each caught and logged, and the next is tried: aligned by words, by
           text, then diffx's own. The written-whole path comes last, so no comparison fails outright from a script.
         - Every variant of the reproduction runs clean. Where the older has no text run of its own, diffx's own
           script can still match a word inside the deleted drawing. The guard then writes the paragraph in parts,
           which is valid and round-trips.
         - **Gates:** docx4j-diffx-tests gives 168 pass and 1 skipped. Word's 57 probe pairs, the goldens, the
           variants and the six shapes are all unchanged.
       - **On a9541f850** (5 December 2026):
         - **The validity set:** nothing changed. Every redline is byte-identical to 5d's, and every check holds.
         - **The wider 415 pairs:** 414 complete. The one failure is the pre-release namespace at load, as known; the
           crash pair now completes.
           - No script failed. The guard fires in 6 pairs (15 lines), and 106 pairs have a range written whole (an
             unpaired table or control).
           - 413 of the 414 redlines are byte-identical to 5c's.
         - **Older findings, not phase 5's** (the outputs equal 5c's; their age is to date):
           - **Schema errors of docx4j's own in 13 of the 415:**
             - `w:ins` or `w:del` written inside `m:r`, around `m:t` (152 errors in 12 pairs), which the schema
               doesn't allow;
             - a deleted chart's `c:chart` and a deleted diagram's `dgm:relIds` without their relationship
               attributes (5 pairs);
             - a `w:pgMar` without `w:header`, `w:footer` and `w:gutter` (2 pairs).
           - **Content, unexamined:** note and endnote references short after accept in 11 pairs; objects, pictures
             and simple fields differing after reject in 21. Some may be the check's own artefacts.
         - **Dated** (the validity session, at 0057c2a8c, before CR-096, and at bbcc0f209): all three schema findings
           are there, in the same pairs with the same counts. None came with CR-096.
         - **The math form** (an invented-text reproduction, `math-insdel`): every inserted or deleted math run is
           written `m:r > w:rPr, w:ins > m:t` (or `w:del`). An edited one is `m:r > w:rPr, w:ins > m:t, w:del > m:t`,
           with both marks in one `m:r`. The mark always wraps `m:t`, inside the run: diffx2wml's run template is
           applied one level down. Word's form, which the schema allows, wraps the run: `w:ins > m:r`
           (CT_RunTrackChange admits math), as CR-043 §3.2 reads it.
         - **The content findings are all real** (the validity session, at a9541f850): each element is absent from the
           raw redline, where the input has it. None of these is in the 100-pair validity set.
           1. Runs holding `w:footnoteReference` or `w:endnoteReference` are dropped from inserted and deleted
              content (11 pairs on accept, 8 on reject).
           2. A deleted run's `mc:AlternateContent` holding an embedded object (Choice `w:object` with an OLE object,
              Fallback a drawing) is written as an empty `mc:Choice` and no Fallback: the object is gone on reject
              (5 pairs, one source document).
           3. A deleted paragraph holding only a VML text box (`w:pict` with `v:textbox`) isn't in the redline at all,
              its mark and its text with it (7 pairs). It is the one text-reject failure of the 415.
           4. An inserted VML text box's `w:pict` run isn't marked, though its text box's paragraph is, so rejecting
              leaves an empty shape (4 pairs).
           5. A deleted `w:fldSimple` is unwrapped, its result run deleted: rejecting gives back the text but not the
              field (3 pairs).
           6. An inserted `w:fldSimple` has only its result run marked, inside it, so rejecting leaves an empty field.
              The schema doesn't allow `w:fldSimple` inside `w:ins`, so it needs another form (3 pairs).
           - **Dated:** every kind and count is the same at 0057c2a8c (before CR-096), bbcc0f209 and a9541f850. None came
             with CR-096.
           - **In pairs (elements):**
             - note references: 11 (22) on accept, 9 (18) on reject;
             - the object: 5 (5);
             - VML text boxes: 5 (7) missing, 3 (4) unmarked;
             - simple fields: 2 (6) unwrapped, 2 (6) unmarked.
           - **Invented-text reproductions** of all six (`content-losses`):
             - a note reference in an inserted, and a deleted, paragraph;
             - the object's `mc:AlternateContent` deleted, Transitional and Strict;
             - a VML text box paragraph deleted, or replaced;
             - the same, inserted;
             - a simple field deleted, and inserted.
       - **The nine older defects** (Jason, 5 December 2026, asked how to handle them: "Word round, then fix
         (Recommended)"):
         - First, a Word round (w14) of their reproductions, so that each is written as Word writes it. An inserted
           simple field, for instance, may not stand inside `w:ins`.
         - Then Fable fixes all nine as a CR-096 follow-up, through the usual gates plus the wider 415 pairs.
         - **The `w:pgMar` finding is withdrawn.** In both pairs the newer input's own final `w:sectPr` already lacks
           those attributes, and docx4j carries it over as it is: not docx4j's. That leaves eight defects.
         - **A deleted chart or diagram loses more than its attributes:** the redline package has none of its parts.
           Rejecting can't restore it.
         - Round w14 is staged with 16 pairs: the math paragraph, the note references, the object, the VML text
           boxes, the simple fields, and a chart and a diagram deleted (Transitional and Strict). All have invented
           text.
       - **The benchmark, dev** (a9541f850, 5d with the crash fix; 5 December 2026):
         - 96.748 against the Mac references and 96.781 against the Windows ones, as 5c.
         - Two pairs changed, both by R20, and both now exactly as Word writes them:
           - a typed `2.` paragraph extended, with its label kept and the rest inserted, after an unchanged list item;
           - a paragraph cut to its typed label alone, paired at 0.9%.
         - The three pairings below 13.3% on dev are all Word's. R15's new condition dropped nothing, since dev has none
           of test's 20.
         - No guard line, nothing written whole, structural failures 0. The seven synthetic shapes are as at 5c.
         - **The median pair took 2.6 s on a quiet machine,** the same as 5c's. This answers 5d's timings, which were
           taken under load.
       - **Round w14 read** (§3.13): Word's form for each. The math run form is Word's own, so seven defects remain:
         - the math structures' `m:ctrlPr`;
         - note references;
         - the deleted object;
         - VML text boxes, deleted and inserted;
         - simple fields, deleted and inserted;
         - charts and diagrams deleted, with their parts.

         They go to Fable.
       - **The benchmark, test** (a9541f850; Jason's word in the benchmark session): **96.99** on 685 of 685 (5c:
         96.97). No guard line, structural failures 0. The median pair took 2.6 s.
         - **R15's condition did as predicted.** Of the 20 sentence pairings Word writes whole, 19 are no longer paired.
           Of the 37 Word makes, 32 are kept and 5 lost: those after a changed paragraph that Word pairs anyway.
         - R20 brings 10 new pairings below 13.3%, 9 of them Word's.
         - Below 13.3%, Word now makes 54 of docx4j's 56 pairings (96%). At 5c it was 51 of 72.
         - 10 pairs moved by half a point or more, 8 up and 2 down. The 2 down are two of the 5 lost pairings.
       - **The seven fixes** (bb55db058, Fable): each case of round w14 now matches Word's structure, and accept and
         reject are exact.
         - **Carrying parts:** `Differencer` already composes a deleted item's relationships from the older's, and the
           caller adds the parts. A deleted attribute is now restored in its own namespace (`dfx:ns`), so `r:id` and
           the diagram's four relationship ids survive.
         - **Two decisions** (Jason, 5 December 2026):
           - **Deleted notes:** "Record, add via helper (Recommended)". `diff` records the older's note under a fresh
             id, its content marked deleted, and doesn't write the newer package.
           - **Sub-parts:** "Add the helper (Recommended)". A public `Differencer` method adds every composed part to
             the redline package, with its sub-parts (renamed on collision, content types registered), and the
             recorded notes. The sample uses it in place of its own code.
       - **Built (962063c43),** by Fable, with both decisions; Opus reviewed it.
         - `Differencer.addComposedParts(WordprocessingMLPackage)` is public, `@since 17.3.8`. `diff` writes neither
           document; `composeNote` records on the comparison's own `Differencer`.
         - **Gates:** docx4j-diffx-tests gives 181 pass and 1 skipped (`InsertedAndDeletedContentTest`, 13), and the
           sample compiles. Word's 57 probe pairs are unchanged. Round w14's 16 pairs, through the helper, have accept
           and reject exact by paragraph, no schema error but Word's own math run form, and no dangling
           relationship.
         - **Gaps, named in the javadoc:**
           - a composed note's own relationships (a picture in the note) aren't carried;
           - a new notes part isn't named in the settings, which Word adds on save;
           - a composed part is moved from the compared document's package, not copied, as `handleRels` did.
         - The benchmark holds none of these elements (no notes, objects, VML, simple fields, charts, diagrams or
           math), so it can't move. The gate is the validity set and its 415 pairs, with the wrappers calling the
           helper.
       - **On afc420d99, the validity session's wrapper calling the helper** (5 December 2026):
         - **The validity set:** content exact 100 of 100 on accept and on reject. It was 97 and 94 at 5c, 5d and
           a9541f850; the set did hold some of these kinds, unchanged between builds. Every other check holds.
           - 15 redlines changed:
             - math structures' `m:ctrlPr` marked (4 pairs);
             - note references kept (4);
             - VML text boxes inside the mark (3);
             - a deleted simple field as a complex field (1);
             - `wp14:anchorId`/`editId` kept on drawings (5).
         - **The wider 415 pairs:** 414 complete (the pre-release one at load, as known). Content and text are exact
           on all 414 (they were 403/393 and 413), and no script failed. The chart and diagram relationship schema
           errors are gone.
         - **All 13 reproductions are fixed:** schema-valid, content exact, no dangling relationship.
         - **One new schema finding:** where the newer has no notes part, the one `addComposedParts` creates has no
           `mc:Ignorable`. So the carried notes' `w14` attributes are not ignorable: "not allowed" in 6 pairs. A fix
           is with Fable.
       - **The notes part's `mc:Ignorable` fixed (80cf11b87),** by Fable; Opus reviewed it. A composed note records its
         own part's `mc:Ignorable`. `addComposedParts` merges those prefixes into the redline's notes part, whether it
         makes the part or finds it. docx4j-diffx-tests gives 182 pass and 1 skipped.
       - **On 1e8ea932d** (the validity session, its wrapper calling the helper; 5 December 2026):
         - The six pairs' notes parts validate. The created part's root carries the older's `mc:Ignorable`, and content
           and text are exact.
         - The validity set is byte-identical to afc420d99's in every part of every redline. The source build agrees,
           and every check holds.
         - So the content fixes stand: content and text are exact on the validity set and on all 414 completed wider
           pairs, and the only schema errors left are Word's own math run form and the inputs' own.
       - **The benchmark's dev split on 1e8ea932d**, its wrapper calling the helper: unchanged. Every part of all 48
         redlines, images and relationships included, is byte-identical to a9541f850's. Scores are 96.748 and 96.781,
         and the median pair took 2.6 s.
6. **Moves** (Jason, 2026-12-03: "add moves as a later phase").
   - With Moves on (the documented default, §3), Word writes a paragraph moved elsewhere as a move. The old place
     is `w:moveFromRangeStart` … `w:moveFrom` … `w:moveFromRangeEnd`, the new place the matching `w:moveTo` range, the
     two linked by name (§3.1, round 1). docx4j writes a deletion and an insertion.
   - The phase: after pairing (phase 4), a deleted paragraph and an inserted one that pair across the document
     (the same or nearly the same text, outside each other's changed range) are written as a move. That includes
     the range markers and names Word writes, and the paragraph marks as Word marks them.
   - Edits inside a moved paragraph, the minimum length of a move, and a move of several paragraphs together are
     for a phase 0 round of their own.
   - Medium. It comes after phase 5, and only once phase 4's pairing is in.
   - **Started** (5 December 2026, Jason: "start phase 6"). Fable builds and Opus reviews, as in phases 4 and 5 (D11).
   - **What earlier rounds show:** Word moves more than whole paragraphs.
     - A paragraph moved past three others is written as a move. Both of its marks are moved too (round w1, §3.1).
       `w:moveFromRangeStart` stands inside the paragraph, before its `w:moveFrom`; `w:moveFromRangeEnd` stands after
       the paragraph, at body level. The `w:moveTo` side is the same. The two ranges share a `w:name` (`move` and a
       number).
     - A sentence carried across a paragraph boundary is a move (w8, §3.6). So are the later sentences of a paragraph
       split into eight. Their new paragraphs' marks are inserted, not moved, and the spaces left between the
       sentences are deleted.
     - Two cells' contents swapped are a move (w3, §3.3). Two words carried into an inserted cell are a move. A row
       moved isn't one: it is deleted and inserted.
   - **Round w15** (`dx17-cr096-w15`; Jason: "Yes, stage w15 (Recommended)") is queued: 8 pairs, about 58 cases of
     made-up text, word level, every compare option on. It covers:
     - direction, distance (past 3 or 25 paragraphs), two neighbours swapped (equal and unequal lengths), three
       rotated;
     - the shortest move: whole paragraphs of 1, 2, 3, 5, 8 and 40 words, three two-letter words, one twenty-letter
       word;
     - a moved paragraph edited: 1, 2, 4, 7 or 10 of its 20 words replaced; a word inserted or deleted; its first or
       last word replaced; a word made bold; the paragraph centred;
     - several paragraphs moved together (2, 3, 5): the middle one edited, or deleted, or empty; two gathered from
       either side of another; the order reversed; two sent to different places; a new one inserted between them;
     - sentences and phrases: a boundary moved back a sentence; a sentence carried to a paragraph further on; a
       sentence moved within its paragraph; two sentences swapped; a phrase of 1, 2, 3 or 5 words moved within a
       sentence; a sentence taken out into a new paragraph; a paragraph appended to another;
     - context: a paragraph sharing 3 or 10 of the moved one's 20 words left at its old place; a paragraph copied;
       a repeated paragraph removed; an edited neighbour at the old place; a new paragraph before the new place;
       moves into a cell, out of a cell (its last paragraph), into a cell whose one paragraph is deleted, and past
       a table;
     - the body's ends: a paragraph moved to be the body's last, and the body's last moved to its start.
     - The generator is `w15-gen.py` beside the earlier rounds' (the probe archive). The round is read into §3.14,
       and phase 6's rules are proposed from it.
   - **Round w15 read** (§3.14). Whole-paragraph moves are measured: identical text only (formatting may differ), any
     length, any distance, within the body only. The side holding more text stays, a tie keeping the older's first,
     and a move outranks a pairing. The markup is measured, as are the marks at the body's ends. Moves read as
     deletions and insertions, docx4j's redlines already match Word's in all but six cases: which side stays (3), a
     move outranking a pairing (2), and which of two full stops is kept (1). Sentence moves are only partly measured.
   - **The benchmark can't see a move.** Its scorer counts moved-from text as deleted and moved-to text as inserted,
     in the references and the candidate alike. So writing a move where docx4j now writes a deletion and an
     insertion of the same text doesn't change the score. Only a change in which words are marked does: which side
     stays, and a move outranking a pairing. The references hold moves in 97 of the 685 test pairs on Windows Word,
     and in 125 on Word for Mac, which moves more often. Most are whole paragraphs; a substantial minority are inside
     paragraphs. So phase 6 is for Word-likeness and for users.
   - **D12** (Jason, asked how phase 6 should proceed): "w16 first, then build all". So round w16 measures sentence,
     phrase and table moves first, and Fable then builds paragraph and sentence moves together.
   - **Round w16** (`dx17-cr096-w16`) is queued: 5 pairs, about 40 cases. Generator: `w16-gen.py`. It covers:
     - within a paragraph: sentences of 2, 3 and 5 words swapped, and of 3 and 15; phrases of 8, 12 and 20 words
       moved within a sentence; a phrase ending at a comma; two sentences moved together; a moved sentence edited;
       a question;
     - three or four sentences of a paragraph reordered every way, S3 included;
     - a sentence between paragraphs: adjacent, at the boundary or in the middle; one unchanged or empty paragraph
       between, or one edited; three apart with 10 or 25 words; to the far paragraph's start; both between edited;
     - one side a whole paragraph: a sentence of 3 words, or a phrase of 10 or 2 words, taken out to a new
       paragraph; a paragraph of 3 words appended to another, one of 10 inserted between another's sentences, or
       prepended;
     - tables: within a cell, between the cells of a row, between rows, two cells swapped, sentences in a cell,
       between two tables.
     - The benchmark session is also classifying the Windows references' moves inside paragraphs by the same
       features.
   - **Rounds w16 and w16b read** (§3.15).
     - Whole sentences move within a paragraph; phrases don't.
     - Between paragraphs, where the text sits decides; other edits in the end paragraphs don't.
     - Moves within one cell are measured, and none happen between cells, rows or tables (except two one-paragraph
       cells swapped).
     - Some cases not moved are unexplained (most of them end-to-end). Where a delimiter falls in a tie decides
       whether moved text is a whole sentence: Word keeps a paragraph's last full stop, and marks the space before a
       phrase. Both differ from docx4j, a phase 5 detail now visible.
     - Next (D12): Fable builds paragraph and sentence moves together. The probe pairs of rounds w1, w3, w8, w15, w16
       and w16b are its expectations: the unexplained cases go to Fable as open, and the delimiter ties as part of
       the build.
   - **The design** (Fable, 5 December; reviewed by Opus). The benchmark session's count by position came first:
     between paragraphs, an end-to-end move happens only where one end paragraph keeps no other text (23 of 31 had
     none at either end, and the one with text at both was within one paragraph). Start-of-paragraph labels move
     regardless. The design:
     - **Which side stays:** the container's alignment keeps the most text in order (the heaviest common
       subsequence of identical items, by characters), a tie keeping the older's first. It replaces the count LCS
       and R14's one-anchor crossing, and so changes alignments beyond moves. It applies only with moves on.
     - **A move outranks a pairing:** an unanchored paragraph whose text is an unanchored paragraph's on the other
       side, in one container, is kept out of phase 4's pairing.
     - **The markup:** a new pass over the finished redline (`MoveMarkup`) finds deleted and inserted text that is the
       same, applies the rules, and rewrites `w:del`/`w:ins` as Word's move markup. A container it can't settle is
       left as written, and logged. `diffx2wml.xslt` is unchanged.
     - **Rules for whole paragraphs:** P1 to P7, as §3.14.
     - **Rules for moves inside paragraphs:** I1 to I9.
       - Candidates: deleted and inserted text with the same core, and each sentence of a run of sentences.
       - The unit: whole sentences, or all of a paragraph's text, on at least one side.
       - The container: one, or two cells of a row.
       - I4: no end-to-end move between paragraphs that both keep other text.
       - I5: W9's shape.
       - The spaces, one range per sentence, and `w:moveTo` first where the two meet.
       - It fits every probe case but R7, KS's full stop and O321's first full stop.
     - **Delimiter ties:** T1 and T2, on a paragraph's last change only.
       - Probe paragraphs differing from Word, with moves read as deletions and insertions, go from 70 to 59 on 71
         pairs. Rounds 1 to 13 are unchanged.
       - KS is the one loss. Like phase 5's `tiesLate`, both are switches and provisional.
     - **A switch:** `Differencer.setCompareMoves`, and `docx4j.diff.compareMoves` in `docx4j.properties`, default
       true. With it off, the alignment and markup are today's. T1 and T2 are word rules and apply either way (see
       the build).
     - **Core:** accept and reject are exact on Word's own move redlines but one form. In UT, Word puts a second
       range's markers inside one `w:moveFrom`, and core leaves them behind. That is a small fix, in this phase.
     - **Size:** about 1,100 lines of Java, 40 in core and 600 of tests. Hash maps and a Fenwick tree, nothing
       quadratic.
   - **Review decisions** (Opus, 5 December):
     - **W9 (I5):** follow the references, not the probe. I5 stays as a switch, off by default, and W9 is a named
       misfit. The references hold 4 moves from a whole paragraph to another's start; W9 is one purpose-built case.
     - **T1 and T2:** built, with KS lost: net 11 paragraphs to Word's form, none in rounds 1 to 13.
     - **With moves off:** today's alignment, so that the switch reproduces today's output exactly. Which side Word
       keeps with moves off is unmeasured.
     - **R7:** left as a deletion and an insertion, a named misfit. The words marked are the same.
     - **Text inside paragraphs between rows or tables:** off until measured. Between two cells of one row is on (T4,
       w3).
   - **Built** (5 December 2026; Fable built it, Opus reviewed): the core fix 5ffd209ff, the moves and ties
     5e9fc764a.
     - **Word's probe pairs** (71, rounds 1 to 16b). Paragraphs differing from Word fell from 208 to 22 with the move
       markup, and from 70 to 18 read as deletions and insertions. Every pair of round w15 is exact, range markers
       included (checked with a second reader too).
       - What is left in rounds 15 to 16b is the named misfits: R7, W9 (a move, by the review's decision; Word
         doesn't move it), KS and O321.
       - In rounds 1 to 13, 14 paragraphs changed, all to Word's form: phase 3's swapped rows now keep the older's
         first, and two swapped cells put the text moved in first. R15's results are unchanged.
     - **Accept and reject,** by core at paragraph level: 142 of 142 exact, with moves on and off. Word's own 29 move
       redlines are all exact now, UT included.
     - **Moves off:** with T1 and T2 off too, all 71 redlines are byte-identical to f93efbc0c's. With moves off
       alone, 68 are; the other 3 differ only by T1 and T2. Opus's ruling: T1 and T2 are Word's word-level ties,
       not moves, so they stay on with moves off. Whether Word applies them with Moves off is unmeasured.
     - **Changed from the design,** each for a probe case:
       - the alignment also weighs an edited paragraph between two kept ones (ME);
       - a move needs at least 3 letters or digits (w11's "Ab" isn't moved);
       - I9: no move between parts of paragraphs deleted and inserted whole in one changed range (28 w12 and w13
         paragraphs);
       - between cells, a move only comes out of a paragraph that stays (w3's merged cells);
       - a shared space goes inside a move only between paragraphs;
       - a moved-from paragraph comes after what is inserted at its place (C1, C2);
       - no split or merge is looked for beside a reserved paragraph;
       - the guard restores the whole redline.
     - **Tests:** docx4j-diffx-tests 208 run, 0 failures, 1 skipped (was 182). Core's revisions tests 141 run, 0
       failures.
     - **Timings:**
       - 3,000 edited paragraphs: 2,147 → 2,043 ms;
       - 3,000 with 300 moved: 306 → 355 ms;
       - the median probe pair: 5.2 → 6.0 ms.
     - The design and build notes are archived with the probe pairs (`p6-design/`).
     - **Gates still to run:** the validity set and the wider 415 pairs; Word opening docx4j's move markup through
       the bridge; the benchmark. The benchmark can't see moves; P2 and T1/T2 can move its score.
     - **The validity set and the wider 415 pairs** (the validity session, 5e9fc764a with its composed wrapper):
       - Everything compares: 100 of 100, and 414 of the 415 (the known pre-release document). `MoveMarkup` never
         gave up.
       - Accept and reject: text, paragraphs, tables, nesting and content exact on all 414. The properties check is
         identical to phase 5's, pair by pair.
       - No new schema errors. Every move name is on one range of each kind, every range closed, no id repeated.
       - Moves: the validity set holds none; its 100 redlines are byte-identical to phase 5's (1e8ea932d). Four of the
         415 hold moves: 5 moves, all whole paragraphs, one a block of three.
       - Moves off: the validity set is byte-identical to phase 5's. 410 of the 415 are too; the other 4 differ
         only by T2, the space before a changed phrase. T1 shows in four of the session's synthetic split and merge
         pairs, all still exact.
       - **One regression:** one wider pair, with moves on only, has a stretch of 12 body paragraphs (some in cells)
         that phase 5 diffed finely. The guard now writes it whole ("matched <r> inside a deleted element"). Text and
         paragraphs stay exact. A reproduction is being made, for Fable to fix.
     - **Word opens the move markup** (round `dx17-cr096-w17`, Jason: "Yes, stage w17 (Recommended)"): docx4j's
       redlines of the 18 probe pairs holding moves, opened and saved by Word 16.0.20326.20318. All 18 opened
       silently, with no repair and no dialog, and no move was dropped. 16 kept every count of moves, ranges,
       insertions and deletions. In the other 2, Word only regrouped wrappers, the moved text unchanged:
       - edit15's per-run `w:moveTo` wrappers became one (EB);
       - unit16's two sentences moved together went into one wrapper per side, Word's own form for UT.
       Merging adjacent wrappers of one range is left as a polish.
     - **The benchmark's dev split** (5e9fc764a, moves on):
       - Scores: 96.755 against the Mac references (phase 5: 96.748) and 96.787 against the Windows ones (96.781).
         One pair changed, by +0.30; no other pair's score moved.
       - Structural failures 0; splits and merges as before; no guard line or range written whole. By position,
         slightly more marks are where Word's are.
       - Moves against the Windows references' moves:
         - docx4j wrote 7 ranges in 6 pairs (2 whole paragraphs, 5 inside); Word wrote 19 in 10 pairs (4 whole, 15
           inside); 3 match by text.
         - docx4j moves where Word doesn't in 3 pairs, and Word moves where docx4j doesn't in 7. From the session's
           earlier reading, the second group includes start-of-paragraph labels and end-to-end tails between
           paragraphs with no kept text. Both groups are being read by shape.
       - Timing: median 3.4 s a pair at a load of 9.6. On a quiet machine (load 3.4, the machine's floor; nothing
         else running): median 2.7 s, max 3.7 s, 128 JVM-seconds for the 48 pairs. Phase 5's quiet figures were 2.6
         s, 3.6 s and 127 s, so phase 6 costs about 0.1 s a pair. (A first re-time, 2.85 s, overlapped another
         session's runs.) The redlines were byte-identical across three runs.
   - **Fix round** (Fable built, Opus reviewed; acabd3263):
     - **The guard regression.** Its cause was the alignment by weight (P2): a tie was broken on the older's index
       alone, so of two identical paragraphs in the newer, the later was kept in place. The validity session's
       reproduction (`guard-p6/`, invented text) is a hyperlink paragraph and its copy after it in the newer, each
       after a page-break paragraph. There the hyperlink paragraph was paired with its copy, written as a field,
       and that pair's script misnested.
       - A tie now keeps the older's first, then the newer's first. An alike pair weighs no more than the two would
         if identical.
       - All 7 variants of the reproduction, and the corpus pair, now give no guard line, with accept and reject
         exact.
     - **Wrappers:** a move range's adjacent wrappers are one. Two sentences moved together go in one wrapper, Word's
       form for UT, which is no longer a misfit.
     - **Gates:**
       - the probe pairs as before (22 and 18);
       - accept and reject 142 of 142, moves on and off;
       - moves off, with the ties off, byte-identical to f93efbc0c;
       - docx4j-diffx-tests 209 run, 0 failures, 1 skipped.
       - **The validity set again** (acabd3263):
         - The 100 redlines are byte-identical to 5e9fc764a's, and every check is identical pair by pair.
         - The 415: 414 complete (the known one). The guard is back to phase 5's (15 lines in 6 pairs, the same
           files). The regressed pair has no guard line; its redline is byte-identical to phase 5's, and accept and
           reject are exact.
         - Text, paragraphs, tables, nesting and content exact on all 414. The move check, now with Word's
           one-wrapper form, finds no problem.
         - Only 5 redlines changed against 5e9fc764a: the 4 with moves (wrappers merged; the same names, ranges and
           marks) and the regressed pair. The tie rule changed no other alignment.
       - **The benchmark's dev split again** (acabd3263): 96.7546 and 96.7871, the same as 5e9fc764a's to four
         decimals; no pair's score changed. 46 of 48 redlines are byte-identical; the other 2 differ only by merged
         move wrappers. No guard line, structural failures 0.
   - **Round w18 and the last round.** Round w18 was read (§3.16). Jason chose "Build the clean rules, then done
     (Recommended)". Fable built it, Opus reviewed (233aec4f5):
     - **A last sentence split off** (`Docx4jDriver.Tails`). Where a paragraph's last sentences outweigh its first
       part and end a paragraph of the other side (or stand as a new paragraph), the paragraph is cut in two before
       the container is planned. The part then moves or stays by the alignment's weights. A first part kept has its
       mark inserted (older) or deleted (newer): Word's split and merge.
       - Each side is cut by its own weights. So at 25 after 25 the older stays whole, while the newer (25 after 10)
         is cut, which gives Word's form there.
       - A plan that uses a piece otherwise is made again of the paragraphs whole.
       - Unmeasured: a tail joining a paragraph longer than itself, and a first sentence moved to a far paragraph's
         start.
     - **I5, on by default:** a whole paragraph joined to another's start moves only when it outweighs the text it
       joins.
     - **Copies:** no clean rule. CB and CL already match Word; C1 and C3 are named misfits.
     - **The probe pairs** (76): paragraphs differing from Word fell from 86 to 46 with the move markup, and from 48
       to 31 read as deletions and insertions. No earlier round got worse. R7 and W9 now match Word (checked with a
       second reader too).
     - **Misfits left:** KS, O321 (a full stop each), C1, C3 (copies).
     - **Gates:**
       - accept and reject exact, 152 of 152 with moves on and with moves off;
       - moves off, with the ties off, byte-identical to f93efbc0c;
       - the guard's reproduction clean;
       - docx4j-diffx-tests 212 run, 0 failures, 1 skipped.
     - **The validity set and the 415 pairs** (233aec4f5):
       - No corpus redline changed against acabd3263; every check holds, and accept and reject are exact on all 414.
       - One of the validity session's synthetic pairs changed: a 12-word paragraph joined to the start of a longer
         one is now a deletion and an insertion, not a move, by I5. It is exact.
       - The split-move-merge form appears in neither set. The session's invented cases of it (`split-move-merge/`)
         all keep the 13-word tail in place and move, or delete and insert, the shorter paragraph, as the side
         holding more text stays. All are exact. Word's form for them is unmeasured: a tail moving with no paragraph
         between, and a far paragraph shorter than the tail.
     - **Word opens the new forms** (round `dx17-cr096-w19`): docx4j's redlines of tail18, pre18, copies18, reach16
       and whole16, opened and saved by Word 16.0.20326.20318. All 5 opened silently, with no repair and no dialog.
       Every count of moves, ranges, insertions and deletions, and the moved text in order, is the same after Word's
       re-save. Word regrouped no wrapper, as it did in w17 before wrappers were merged.
     - **The benchmark's dev split** (233aec4f5): all 48 redlines byte-identical to acabd3263's, so the scores stay
       96.7546 and 96.7871. Moves against the Windows references are unchanged: the new rules find no case on dev.
   - **Phase 6 is DONE** (5 December 2026; Jason: "Build the clean rules, then done (Recommended)").
     - **Moves are written as Windows Word writes them with Moves on, docx4j's default:**
       - whole paragraphs, singly or together, formatting changes recorded on both sides;
       - whole sentences within and between paragraphs;
       - a last sentence longer than its paragraph's head, split off, moved and merged;
       - one-paragraph cells swapped in a row.
     - **Which side stays:** the one holding more text, a tie keeping the older's first.
     - **Delimiters:** a paragraph's last full stop and the space before a phrase are given up as Word gives them up.
     - **The switch:** `docx4j.diff.compareMoves=false` gives the old alignment and no moves.
     - **The gates:**
       - Word's 76 probe pairs: 46 paragraphs differ from Word (with the move markup);
       - accept and reject exact, with moves on and off;
       - the validity set and 415 pairs;
       - two Word open checks;
       - benchmark dev level with phase 5 (its score can't see moves).
     - **Misfits named:**
       - KS and O321 (which full stop a reordering keeps);
       - C1 and C3 (sections swapped that hold the same content);
       - the benchmark's dev pairs: 3 docx4j moves Word doesn't write and 7 Word moves docx4j doesn't (repeated
         blocks, one-word labels at an end keeping no other text);
       - unmeasured shapes: a first sentence moved to a far paragraph's start; a tail joining a longer paragraph,
         or moving with no paragraph between; text between rows or tables.
   - **REOPENED: the benchmark's test split** (233aec4f5; Jason: "run phase 6 on the 685", in the benchmark session; 6
     December):
     - **Score:** 96.97 on 685 of 685 (5d: 96.99); median 2.7 s a pair (2.6 s).
     - **A defect: 7 pairs fail the benchmark's integrity check** (5d: none). In each, accept-all is right, but
       reject-all gives the older document's paragraphs out of order: a moved-from paragraph is written after
       deleted paragraphs that follow it in the older document.
       - With moves off, all 7 pass both the integrity check and the structural check.
       - The probe pairs, the validity set and the 415 pairs hold no such shape.
       - Their scores aren't hurt (the score reads bags), but the redlines are wrong.
     - **One fidelity fall:** in one pair (100 → 61.76), docx4j moves a 15-word paragraph past 4 others where Word
       and phase 5 keep it in place.
     - **Gains:** 6 pairs up by half a point or more. By position, phase 6 marks far less kept text as deleted and
       reinserted: extra deletions 25,113 → 21,902, extra insertions down 3,144.
     - **Moves against the Windows references:** docx4j writes 260 ranges in 66 pairs; Word 330 in 97; 72 match by
       moved text.
     - **The fix** (befa8a38b; Fable built it, Opus reviewed), from the benchmark session's invented-text reproductions
       (`test-p6/`):
       - **The order defect:** `Docx4jDriver.whole` wrote every moved-away paragraph after the range's insertions
         (Word's order in C1 and C2), so one followed in the older by a deleted paragraph came out behind it. Now only
         the moved-away paragraphs that end the older's blocks go after the insertions.
       - **Two more order cases**, found by a check of 20,000 random rearrangements, were in the split-off tails. A
         container's last paragraph, and a head pairing with the other side's last, are no longer cut. 250 seeded
         rounds of that check are now a test.
       - **Which side stays:**
         - a paragraph the other document has identically is no longer weighed as an edited neighbour;
         - a paragraph is a move only where that marks no more text than pairing it in place at both ends
           (provisional; C1 and C2 still move).
       - **Results:** the 7 pairs' reject-all now in order (7 of 7, was 0), and the fidelity pair now Word's. The
         probe pairs are as before (46 of 76).
       - **Gates:**
         - the order invariant 152 of 152, moves on and off;
         - moves off with the ties off byte-identical to f93efbc0c;
         - docx4j-diffx-tests 216 run, 0 failures, 1 skipped.
       - **The validity set and the 415 pairs** (befa8a38b), with the reproductions added to the synthetic sets:
         - the order reproduction fails at 233aec4f5 and is exact at the fix; in the krb-230 reproduction the 15-word
           paragraph now stays;
         - paragraphs in order on both sides: 100 of 100 and 414 of 414;
         - no other redline changed against 233aec4f5, and every other check is identical.
       - **The benchmark's test split** (befa8a38b; Jason: "yes", in the benchmark session; 6 December):
         - integrity failures 0 (233aec4f5: 7), structural failures 0;
         - **97.03 on 685 of 685** (5d 96.99, 233aec4f5 96.97): 6 pairs up by half a point or more, none down; the
           fidelity pair back to 100;
         - by position, extra deletions 26,547 → 23,280 and extra insertions 30,204 → 27,004 against 5d;
         - moves: docx4j 256 ranges in 64 pairs, Word 330 in 97, 71 matching by moved text;
         - no guard line; median 2.6 s a pair (5d 2.6 s).
   - **Phase 6 is DONE again** (6 December 2026): the defect the test split found is fixed, and the test split itself
     now improves on phase 5 with nothing worse. The misfits and unmeasured shapes named above stand, and so do the
     test split's move mismatches by shape.
   - **What the move mismatches are worth** (asked by Jason, 6 December; the benchmark session, no compares, on
     befa8a38b's test run). The bound is the test score if docx4j's marks in each class of mismatched ranges were
     Windows Word's (97.025 as scored against the Mac references, 97.160 against the Windows ones):
     - **docx4j moves where Word keeps the text in place** (78 ranges, 33 pairs): +0.003 (Mac) / +0.005 (Windows).
     - **Word moves where docx4j keeps the text in place** (80 ranges, 37 pairs, mostly repeated content): +0.076 /
       +0.126, an upper estimate.
       - One pair is most of it: repeated blocks of about 1,900 words, which Word moves and docx4j aligns in place,
         marking some 5,500 fewer words.
       - Without that pair, +0.018 / +0.068 over 36 pairs.
     - **Word moves where docx4j deletes and inserts the same text** (92 ranges): +0.000, as the words marked are the
       same.
     - **So:** no class is worth a round for the score. They stay named. A round on repeated blocks would be for
       Word-likeness alone: which copy Word moves.
     - **The test split's moves against Windows Word's, by shape** (the benchmark session), for later work on
       Word-likeness:
       - of docx4j's 156 ranges, Word moves 72, keeps the text in place at 62 (mostly start → whole and middle →
         middle) and deletes and inserts 17;
       - of Word's 225, docx4j deletes and inserts the same text at 81 (start-of-paragraph labels and end-to-end tails
         at 45 of them), keeps it in place at 55, and moves it at 37.
     - **The moves that differ from the benchmark's Windows references** (its dev split, read by shape): no rule
       change, as no clean cause was found without a Word round. Each is named with what such a round would vary:
       - Word keeps text in place where docx4j moves a span to a whole paragraph (2): a paragraph divided, a part
         made its own paragraph;
       - a one-word paragraph Word deletes and inserts (1), and one-word texts Word moves (4);
       - blocks of paragraphs present twice in both documents, which Word moves and docx4j aligns with the other
         copy (6);
       - start-of-paragraph labels Word moves and docx4j aligns with another copy (4).
7. **A Word for Mac target, chosen by an option** (D10).
   - Windows Word stays the default (D9). An option chooses Word for Mac's forms where Mac's Compare decides
     differently (§3.7): a property in `docx4j.properties`, and a setting on `Differencer` for a caller. The plan code
     in `Docx4jDriver` is static, so the choice is passed down through it.
   - The rules, from §3.7:
     - **Order:** whole paragraphs written inserted first and deleted after, and inside a paired paragraph an
       insertion before the deletion it replaces. That's small once phase 5 owns the order inside a pair.
     - **Marks around an empty paragraph** between a paragraph and its edited version: Mac's mirror of R6. Small.
     - **An empty paragraph filled:** paired with the paragraph that fills it, its mark kept, rather than deleted and
       a new one inserted. Which new paragraph fills it depends on its neighbours; Mac's choices in round w7's 14
       contexts are read first, and a further Mac round may be needed. Medium.
     - **Container ends, splits and merges** under Mac's order: most matched Windows (§3.7), and the forms that flip
       with the order are to be read. Small to medium.
     - **Tables:** the benchmark's Mac references hold no `w:cellIns`, `w:cellDel` or table, row or cell property
       change, where D8 writes them for a column changed. Mac's form is unmeasured: the table rounds (w3, w4, w6)
       weren't in §3.7's run. A Mac run of them comes first. Medium.
     - **Tokens:** with phase 5, if Mac splits words as Windows does; rounds 1 and 2's token pairs gave the same
       marks on both, and their token boundaries are to be read.
   - **Started** (6 December 2026, Jason: "do phase 7"). The Mac run of the later rounds is read (§3.18): tokens are
     Windows'; insertions first holds at every level, marks included, which settles the container ends, splits and
     merges; the newer's first stays where two equal things swap; Mac writes no `w:cellIns` or `w:cellDel` but does
     write the property changes. Jason's D13: Mac's moves are built too, and docx4j keeps the content controls on
     both sides (Mac's loss isn't copied).
   - **The option** (as phase 6's `docx4j.diff.compareMoves`): a `docx4j.properties` key and a `Differencer`
     setting, held in `CompareSettings` and handed down the comparison, never static. `EditScript.order` and
     `RunBoundaries.tiesLate`, static until now, move into it.
   - **Tests:** Mac expectations beside the Windows ones where they differ, each round-tripping exactly both ways.
   - **Built** (e5726aecc, 6 December 2026; Fable built, Opus reviewed, D11's way):
     - **The option:** `CompareTarget` (WINDOWS, MAC), `Differencer.setCompareTarget`, `docx4j.diff.target`
       (`windows` or `mac`, any case; an unknown value logged and taken as Windows). Held in `CompareSettings` with
       `tiesLate`, the order derived from the target, and handed down the comparison; nothing static.
     - **The model:** Word for Mac's redline of a pair is, mostly, Windows Word's redline of the pair the other way
       round, read backwards. The baseline on the 114 pairs swapped and read backwards went from 2,066 rendered
       lines differing from Mac's redlines (27 pairs exact) to 349 (82): one statement gives insertions first at
       every level, the newer's first kept on a swap, the fill, the marks around empty paragraphs, a container's last
       mark, and the moved-from first where a move's two sides stand side by side. So under MAC the container plan is
       made of the two documents swapped and then mirrored (`Docx4jDriver.planned`), a paragraph's script likewise,
       and `MoveMarkup` reads the redline backwards. Each step is still written with its true sides: properties are
       the newer's, recording the older's.
     - **Mac's own rules beside the mirror,** each from Mac's redlines: an empty paragraph given text keeps its mark
       only where nothing changed follows in the range (w7 fill7 B2, B4 against B1, B3, B13; w10), and where other
       paragraphs are replaced with it the range's last mark is kept (B8, ext7 C7, C8, w9 p10); the empty paragraph
       beside an edited one only where the range holds nothing else (tie7 A1, A5, A6; not A4, A7); a split whose
       first part ends in a change, the insertion with the mark, then the deletion at the second part's head (w8
       split8 F5, X1, X2); only identical paragraphs weigh for which block stays (w15 ME); a last sentence joined to
       a paragraph further on (w18 T25_25, T40_25); moved-from text must be a unit (w16 W3, W4), no move into an
       inserted cell or out of a deleted one (w3 columns D5, D6), a paragraph joined to another's start moves as on
       Windows, not mirrored (w18 pre18, w16 W9); an equation's structure replaced, the newer first (w14 math-c).
     - **Not copied:** content controls (D13) and a column's cells (D14). Fable built Mac's cells first, a
       `w:tcPrChange` only, which left an emptied cell after a reject (an inserted column) or an accept (a deleted
       one) on 5 of 228 round trips; Jason chose docx4j's marks.
     - **Results.** The default is byte-identical to 7e8526131 on 434 redlines (the 217 probe pairs of rounds w1 to
       w18, moves on and off). Against Mac's redlines (114 pairs, rendered lines differing): the Mac option 204, 100
       pairs exact (the default: 2,066, 27); the default against Windows' 194, 101 exact, unchanged. Accept and
       reject exact under Mac on every pair, moves on and off, in order, and no `w:delText` outside a `w:del` (a
       check added after Fable's tests caught a `w:moveTo` holding `w:delText`, which phase 6's accept/reject gate,
       reading `w:t` and `w:delText` alike, couldn't see). docx4j-diffx-tests 234 run, 0 failures, 1 skipped.
     - **Left differing under Mac** (14 pairs): w3 columns (95 lines) and tables (16) and w5 cells5 (12), D14's
       cells and the property changes Mac records differently (a row given a cell with the grid unchanged, D8: Mac
       writes the `w:cellIns` alone, where Windows and docx4j record the grid and the cells' properties too; a cell
       split, D5: Mac records the row's properties too; a row losing a cell: docx4j writes no `w:trPrChange`, a miss
       on Windows too); w18 copies18 (36), the
       copies docx4j misses on Windows too; w6 mid6 and t7 (12, 6), D13; w15 ME's MS case (6: Mac keeps G, T, S
       where the heaviest chain is G, L, S; a plain greedy diff of the paragraph lists gives Mac's); w18 TN (5: Mac
       splits and moves the sentence as a paragraph, the deleted space at its head); and six pairs of 2 to 4 lines,
       the misfits docx4j has against Windows too (w1 structure, w12 han12 and thai12, w5 measure5, w16 order16, w16b
       ends16).
     - **Rounds that would settle the rest,** none run: on Mac, MS (unequal weights, ties of three chains), TN at 10,
       25 and 40 words and a first sentence to a new paragraph, a whole paragraph moved into a sentence, merges with
       the join changed, a fill beside a table or control; on Windows, the reverses the mirror predicts but nobody
       has measured (a merge whose first paragraph's last word is replaced, a paragraph emptied before an edited one,
       two emptied, tie7 A4 and A7 the other way round).
     - **The benchmark's dev split** (e5726aecc; the benchmark session, 6 December):
       - the default: all 48 dev redlines have the same parts as befa8a38b's, so its scores stand;
       - **the Mac option against the Mac references: 96.789** (default 96.755), 28 pairs up and 16 down;
         insertion F1 0.9719 → 0.9716, deletion F1 0.9328 → 0.9331, fidelity 0.9979 → 0.9989;
       - against the Windows references: 96.732 (default 96.787), 14 pairs up and 30 down;
       - where the two part is the styles check (the mix of paragraph styles over every paragraph, marked ones
         included): 0.9917 → 0.9956 against Mac, 0.9950 → 0.9886 against Windows. That is the fill: empty paragraphs
         given text fall from 261 to 38;
       - moved by half a point or more, the same against both: one pair +0.60, one −0.56 (a few tokens in paragraphs
         already mixed);
       - integrity and structure failures 0, no guard line, nothing written whole;
       - moves against the Mac references (27 ranges in 10 pairs): the Mac option writes 6 ranges in 6 pairs, 3
         matching (the default 7, 4). The one lost is a two-word lead-in sentence moved out of a paragraph whose other
         44 words are deleted, to the start of a paired paragraph 231 paragraphs earlier (the same lead-in opens
         another pair, 120 paragraphs earlier still, whose move every target and both Words write). Word for Mac,
         Word for Windows and the default move the lead-in; the Mac option deletes the older paragraph whole and
         inserts the lead-in among the paired paragraph's words. The score is the same.
       - **That move fixed** (a78a18726): the benchmark session reduced it to three paragraphs a side, invented text.
         The Mac target writes the paragraph emptied as Mac does, deleted whole, mark and all (w5's Z1), and so I5, a
         paragraph deleted whole joined to another's start is a move only where it outweighs the text it joins, ruled
         the sentence out. I5 was measured (pre18) only for a paragraph whose text moves whole; under the Mac target it
         now asks for that. The lead-in is a move again; no other redline of the 217 probe pairs changes, under either
         target. A test beside the others (`aLeadInMovedOutOfAParagraphOtherwiseDeleted`), failing without the fix.
       - **The dev split on a78a18726:** only that pair's Mac redline differs from e5726aecc's, and no pair's score
         moves (96.79 against the Mac references, 96.73 against the Windows ones); moves against the Mac references
         7 ranges in 6 pairs, 4 of them Word for Mac's; the default's redlines have the same parts as befa8a38b's.
     - **The validity set, the synthetic sets and the 415 pairs** (the benchmark session's partner, 6 December), with
       a new check of text elements against their wrappers (`w:delText` only inside a `w:del`, no `w:t` in a run
       whose nearest wrapper is one):
       - **the default (e5726aecc):** every `document.xml` byte-identical to befa8a38b's, on the validity set, the
         synthetic sets (now with phase 6's reproductions and the split-move-merge pairs) and 414 of the 415; every
         check as before; the text-element check 0;
       - **the Mac option (a78a18726):** the validity set 100 compared, paragraphs in order on both sides, round
         trip, tables, nesting, text and content 100 of 100; schema counts the same as the default's in every pair;
         the text-element check and the move check 0; 94 of 100 redlines differ from the default's. The synthetic
         sets 97 of 97 exact (six with moves). The 415: 414 compared (the one failure is a pre-release WPS file
         docx4j can't load, as under the default), in order, text, content, tables, round trip and nesting 414 of
         414, 4 with moves, guard lines in the same 6 pairs as the default;
       - **found on the way, older than phase 7:** a redline whose newer document has no notes part gets one from
         `addComposedParts` (afc420d99), and the separator paragraphs of that created part are given new `w14:paraId`
         values at each save, so those redlines (6 of the 415) aren't byte-reproducible run to run, `document.xml`
         aside. Fixed (Jason: "fix this please"): the created part's separators are given ids of the comparison's
         own where the document or the carried notes use the ids, and none where nothing does, as a save gives none
         (9c8bf1f67). The 6 pairs, each run twice: every part of every redline byte-identical run to run, the
         separators on their fixed ids, `document.xml` as before, no schema error in the notes parts.
     - **The benchmark's test split** (a78a18726, the Mac option; Jason: "yes", in the benchmark session; 685 of 685,
       no failure):
       - **97.09 against the Mac references** (the default 97.03), 97.04 against the Windows ones (97.16);
         integrity and structure failures 0; nothing written whole but one pair's two tables or controls, as the
         default's;
       - the gain is fidelity: against Mac 0.9965 → 0.9987 (styles 0.9863 → 0.9950), insertion and deletion F1 each
         −0.0001, the text part of the mean −0.008 (197 pairs up, 184 down); against Windows fidelity 0.9986 → 0.9956;
       - pairs moved by half a point or more: against Mac 33 up and 8 down, against Windows 11 up and 38 down. Two rise
         to 100 against Mac on the newer's-first rule;
       - **the eight falls against Mac,** all on words, by shape: a word moved from one sentence to another that
         shares four words with it, which both Words and the default mark as one deletion and one insertion and the
         Mac option keeps, deleting and inserting the five tokens beside it (−4.5); another run of three words paired,
         five words marked where Word marks one (−7.9); blocks of paragraphs, Word for Mac keeping the longer and
         writing short ones whole, the Mac option the reverse (−3.9, near a tie; −2.3, not one); and ties decided the
         other way (−1.5, and likely −1.7). Where the Mac option marks more than either Word, the mirror has met an
         asymmetry in docx4j's own Windows rules: they don't give the reverse pair's redline reversed;
       - against the Mac references' moves (419 ranges in 125 pairs): the Mac option 274 ranges in 64 pairs, 74
         matching (the default 256, 73);
       - empty paragraphs filled 6,608 → 1,161; splits 42 → 31 (15 where Word splits; default 19), merges 38 → 54 (22
         where Word merges; default 18); in the 13.3% to 15% band 223 paired → 203, of which Word writes 130 whole
         (146).
     - **Word's open check, round w20** (`dx17-cr096-w20`, 6 December; Word 16.0.20326.20318): 27 of the Mac option's
       redlines of the probe pairs (e5726aecc, moves on), one for each form the Mac option writes that the default
       doesn't (the fill, marks around empty paragraphs, splits and merges, the paragraph before and after, swaps,
       Mac's moves, the tails, an equation, rows). All 27 opened silently, and both controls. Word's re-save keeps
       every move (wrappers, ranges, moved text) and, read paragraph by paragraph, every mark and every inserted and
       deleted word; in three it only regroups the revision wrappers (w10 c14, w9 p10, and w14 math-c, whose
       equation's runs it splits).
   - **Phase 7 is DONE** (6 December 2026, Jason: "Done, push, fix later (Recommended)"): every gate passed, the
     default unchanged throughout. Left for a later round: the eight falls on the test split, the two clearest (a word
     moved between sentences; blocks of paragraphs, not a tie) to be reduced to invented-text reproductions; the
     misfits and unmeasured shapes named above.
   - **Fix round** (0d0c70f74, 6 December 2026; Jason: "Start it now (Recommended)"; Fable built, Opus reviewed). The
     benchmark session cut the test split's two clearest falls to invented text (Jason's word in its session). One
     pattern in both: of two unequal things which change places the Mac option kept the newer's first, where Word for
     Mac, as Windows, keeps the larger. "The newer's first stays" (§3.18) holds for equal things only, and the mirror
     already gave that; the two had other causes:
     - **Blocks of paragraphs:** in the Mac plan a paragraph beside a kept one weighed nothing unless identical (w15
       ME: an edited paragraph doesn't keep its block in place), which also took the weight from paragraphs whose text
       is the same and whose properties alone changed. A block of three (135 words, two given an indent) was moved
       past two of 19 words. Such a paragraph now weighs; an edited one still doesn't (`Anchors.heaviest`,
       `sameTextOnly`).
     - **A word in a run of its own:** a word with other run properties moved from one sentence's end to the end of
       the one before. The word's two runs have no partner, the script's table may take two such runs for each other
       wherever they stand, and one way round it did, giving up the four matched words between them: ten tokens
       marked where both Words mark two. Under the Mac target two runs with no partner are now matched only where
       they stand between the same two matched words (`EditScript.Run.place`, `RunBoundaries.Runs.newerPlace`).
       **The default had the same fault the other way round** (the same pair with older and newer exchanged). Asked,
       Jason chose "Yes, default too (Recommended)": one rule for both targets since 24fb97953. No redline of the 217
       probe pairs changes under either target, moves on or off; the validity set and the benchmark's default runs
       show what it changes in real documents.
     - **The benchmark's dev split on 24fb97953:** the three reproductions in Word's forms under the Mac target, the
       default's twin of the moved word now 2 tokens marked (10 before). The default: one redline changes, a real pair
       of that twin shape, +0.17, now written as Word for Mac writes it; dev 96.755 → 96.758 against the Mac
       references, 96.787 → 96.791 against the Windows ones. The Mac target: one pair −0.05 (a one-word run now
       kept, which Word for Mac writes inside a longer deletion and insertion); dev 96.789 → 96.788 against Mac.
       Integrity and structure failures 0 under both.
     - **The benchmark's test split on 24fb97953** (Jason: "yes", in the benchmark session; 685 of 685 each, integrity
       and structure failures 0, no guard line):
       - **the default:** 97.027 against the Mac references (befa8a38b 97.025), 97.161 against the Windows ones
         (97.160); 27 redlines changed, 21 pairs up and 6 down, none by half a point;
       - **the Mac target:** 97.101 against the Mac references (a78a18726's Mac run 97.090), 97.048 against Windows
         (97.038); 13 changed, 11 up and 2 down; the two reproduced falls back to the default's level (+4.61, +2.20);
       - the other six falls unchanged: another run of three words paired (−7.9 against the default), blocks of
         paragraphs near a tie (−3.9), ties (−1.65, −1.45), and two of about −1. The first isn't the run rule's shape.
     - **The fix round is done** (Jason: "Push; stop here (Recommended)"): the six smaller falls stay named above.
     - **The validity set, the synthetic sets and the 415 pairs on 24fb97953:** no redline changes under either
       target. The default every part byte-identical to e5726aecc's (the notes parts aside, by 9c8bf1f67's separator
       ids), the Mac target to a78a18726's, every check as its baseline.
       - **Found on the way:** one Mac redline of the validity set, run among three JVMs, declared its namespaces on
         `w:document` in another order (`xmlns:r` second, not ninth), the part otherwise byte-identical; seven reruns
         gave the usual order. So the order of namespace declarations isn't reproducible run to run in every case.
         Not known yet: whether earlier builds do it too (every earlier pass had all 100 identical), or whether it
         comes from diffx or from core's marshalling (core unchanged since phase 6). Rerun since, alone and with two
         other JVMs busy beside it, on a78a18726, e5726aecc and 24fb97953, both targets: never again. In all, once
         in 110 runs under the Mac target (once in 49 on 24fb97953, none in 41 on a78a18726 or 20 on e5726aecc),
         none in 63 under the default; too rare to compare builds without hundreds of runs each. Open, with that one
         output kept.
     - **Checked** (Opus, independently): the default byte-identical on the 217 probe pairs, moves on and off; the
       Mac option's redlines of them unchanged (204 rendered lines against Mac's, 100 exact); the three
       reproductions in Word's forms under both targets (the lead-in still a move), accept and reject exact on every
       pair; docx4j-diffx-tests 239 run, 0 failures, 1 skipped. Two tests beside the others, failing without it.
     - **Not examined:** the test split's other six falls (another run of three words paired, paragraph blocks near a
       tie, ties); the first may be the same run fault.
   - **Gates:** the default unchanged (the validity set, the benchmark under Windows rules); the Mac option scored by
     the benchmark, whose references are Word for Mac's. The gain there may be modest: its score counts words, not
     where marks land or the order of an insertion and a deletion.
   - About 3 to 5 days, Fable building and Opus reviewing as in phase 4, after phase 5, with one or two Mac rounds,
     automated (`docs/word_for_mac_automation.md` in the portfolio). The lasting cost is two sets of rules; every
     later Word round runs on both.

**For every phase:**
- the structural round-trip (§2.6): reject-all and accept-all give each document's paragraphs, text and table depth
  (row and cell revisions applied, empty paragraphs aside). It is the check the benchmark's own integrity check
  isn't, so it gates every phase, not only phase 4;
- the benchmark rerun (dev, then test) through the scoring session;
- the 100-pair validity set (compares; accept/reject exact; no misnesting; no new schema errors);
- docx4j-diffx-tests;
- a Word check through the bridge for any change to what the redline's markup looks like (rows, paragraph marks).

## 5. Decisions

Decided by Jason, 2026-12-03 (his decision note, CR-096-decision.docx):

- **D1. Scope and order:** "All five phases in this order."
- **D2. Strict nesting:** "We'll wait a week or so for pageseeder to release PR #13, and meanwhile only guard
  (phase 2)."
- **D3. Paragraph similarity and threshold** (phase 4): "Word's behaviour probed through the bridge first."
- **D4. Tokens** (phase 5): "We may need our own, probe Word. Note that Word's behaviour will depend on its
  comparison settings, specifically show changes at 'character level' or 'word level'." With it, a note on Word's
  Compare settings and `Application.CompareDocuments`' parameters and defaults (§3).
- **D5. Model:** "Fable, or Fable review of design and implementation as you see fit." So:
  - phases 1 and 2: docx4j-76 (Opus);
  - phase 3: Opus, with Fable reviewing the design and the diff;
  - phase 4: Fable implementing, Opus reviewing;
  - phase 5: decided once phase 0's token rounds are read. Decided 2026-12-04, Jason choosing "Fable builds, Opus
    reviews": as phase 4, Fable designs and builds, and Opus reviews the design and the diff.
- **D6. The benchmark:** not named, nor the dedicated comparer.
- **D7. Moves** (later, 2026-12-03): "add moves as a later phase": phase 6.
- **D8. Rows and tables after the Word round on rows** (2026-12-04): "D8 as recommended": changes (a) and (b) of
  §3.3, now, built by Opus with Fable reviewing (as D5 has phase 3). The benchmark waits: "don't bother running the
  benchmark yet".
- **D9. Which Word is the target** (2026-12-04, after rounds w9 and w10 showed the benchmark's references, from Word
  for Mac, deciding differently from Word for Windows): "Keep Windows Word as the target. We can measure Word for Mac
  though if useful, provided we can come up with a fully automated way of doing that."
  - So docx4j's rules keep following Word for Windows, as the bridge measures it. Where Word for Mac decides
    differently, the benchmark scores docx4j against Mac's differences, and that gap is accepted.
  - A Mac measurement, unattended: the 50 probe pairs of rounds w1 to w10, stripped of the base's
    media, and a batch runner over the benchmark's own Word for Mac driver (AppleScript). It ran on 4 December, over ssh
    from this machine (§3.7).
- **D10. A Word for Mac target, by an option** (2026-12-04). Jason: "Windows Word is the target, but how much work would
  there be in making it the default target, with a property or command parameter which selects mac target?", and,
  on the estimate (a few days, after phase 5), "yes, add it as a new phase". So phase 7: Windows Word the default,
  Word for Mac's forms by an option.
- **D11. Model for phase 6** (2026-12-05): asked who builds phase 6, Jason chose "Fable builds, Opus reviews
  (Recommended)". So, as phases 4 and 5: Fable designs and builds, and Opus designs the Word rounds, reviews the
  design and the diff, and runs the gates.
- **D12. Phase 6's order** (2026-12-05, after round w15): "w16 first, then build all". Round w16 measures sentence
  and table moves before any build. Fable then builds paragraph and sentence moves together, rather than
  whole-paragraph moves first.
- **D13. Phase 7's scope** (2026-12-06, after the Mac run of the later rounds, §3.18). Asked whether the Mac option
  builds Mac's move rules (phase 7 was sized before phase 6), Jason chose "Include moves (Recommended)". Asked what
  the Mac option does with content controls, where each Word loses a control on one side, he chose "Keep docx4j's
  form (Recommended)": the control kept on both sides, Mac's form named, not copied.
- **D14. A column's cells under the Mac option** (2026-12-06, at review). Word for Mac marks the cells of a column
  inserted or deleted with no `w:cellIns` or `w:cellDel`, so its redline, rejected or accepted, keeps them emptied.
  Asked which form the Mac option writes, Jason chose "Keep docx4j's marks (Recommended)": D13's rule, a Word's loss
  not copied; every redline round-trips exactly.

## 6. Risks

- **Pairing changes alignments** that are right today. The benchmark's test split, the validity set and the
  goldens guard that; the accept/reject round trip must stay exact.
- **Finer tokens change every redline's markup** (more, smaller revisions). Word opens them, but users comparing
  outputs across versions will see differences.
- **Performance.** Pairing adds a similarity pass per changed range: quadratic in the range's paragraph count
  unless bounded (e.g. a band around the diagonal).

## 7. Size (rough)

Phase 1: hours. Phase 2: a day. Phase 3: a few days. Phase 4: a week. Phase 5: a few days, plus golden updates.
Phase 6: a few days, plus a Word round. (As it turned out: three Word rounds, and the design and build took Fable about an hour of agent time; the gates and their rounds took the rest.)
