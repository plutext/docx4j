# CR-089 round 8 (D2): 50,000 documents under strict, on 2.12-docx4j.3-SNAPSHOT (findings)

Run 2026-12-01 on Jason's word ("CR-089 let's do another 50,000 document sample, in strict mode, against
2.12-docx4j.3-SNAPSHOT"; "do round 8"), D2's seventh larger sample, after phase 10. Documents are named by sha256; the
corpus is not redistributable, and nothing here quotes its text.

## 1. The sample and the run

- **The sample** was drawn by the portfolio session as rounds 2 to 7 were (`round3-findings.md` §1): uniform, for no
  feature, from the same 3,234,746 eligible catalogue documents, less 231,268: phase 0's 1,000, rounds 2 to 7's
  230,000 and phase 6's AH list (287 chosen for a feature, 268 of them in no round), which leaves 3,003,478.
  `random.Random(2026120108).sample` over the sorted sha256s, with round 3's script unchanged; list, script, exclusion
  list and summary in `~/fidelity-cc/owed/2026-12-01-cr089-r8/` (the list's sha256 97bfca927a1494f7, the exclusion
  list's 654fc4ddb1ed3edb). All 256 shards, 6,238 MB (mean 125 KB, largest 5.2 MB). None of the 50,000 is in an
  earlier round's outcomes.
- **What ran:** docx4j at 25c60411f (HEAD: phases 1 to 10, CR-050 phase 6, the GHSA-q8jw fix), its four modules
  changed since 17.3.7 (generated-objects, core, chart-render, export-fo) from a clean build of that head (phase 10's
  `WindowsDateFormats` and its table checked in the jar); the docx4j FO renderer 2.12-docx4j.3-SNAPSHOT as merged at
  cc2465b9a, whose jars equal the fork's drop r108 (sha-checked), as rounds 6 and 7; the 17.3.7 releases of the
  modules unchanged since; docx4j-export-fo's default fonts; logback 1.5.19; no `docx4j.properties` (so linked
  pictures not fetched, D3). No pom changed since round 7.
- **The harness** is round 7's `StrictBatch` and `run-round.sh` (`~/fidelity-cr030/tools/cr089-strictbatch/`),
  unchanged: each document to PDF with `Docx4J.toFO` under strict, and where refused again under best-effort; 300 s
  each, no PDF kept; a JVM ended after a timeout and its slice started again. Four JVMs of 3 GB (19 GB available), no
  Word bridge round running or queued (the portfolio's word, which held rounds until the run ended): 45 minutes. No
  timeout, so no restart; every document has one line.
- **The regression check:** each lost document again, one JVM each: on this head; on round 7's head (e10905fda,
  before phase 10) with the same renderer, for phase 10's regressions; on docx4j 17.3.7 as released with
  2.12-docx4j.2 (`BatchPdf`, phase 0's harness, since 17.3.7 has no strict); and on this head with Apache FOP 2.12.
  Full stacks from `LostDetail` (best-effort, FO kept).

## 2. The result

| Outcome | Documents | Share (Wilson 95 %) |
|---|---|---|
| **Complete** under strict | 49,955 | 99.91 % (99.88 to 99.93 %) |
| **Refused** by strict, converted by best-effort | 41 | 0.08 % (0.06 to 0.11 %) |
| **Lost** either way | 4 | 0.01 % (0.003 to 0.02 %) |

All 4 failed; none timed out. **None is a regression, and none is docx4j's:** each is lost the same way on round 7's
head and on 17.3.7 with .2, so none is phase 10's and none the fork's .3. Three are the fork's own layout (each
converts on this head with Apache FOP 2.12), each a new class: AW, AX and AY. The fourth is V2 again, a TIFF. Round 7
lost 4 of 50,000 (0.01 %) on e10905fda. None of round 7's docx4j classes recurs (AS, AV), nor AT among the caught,
and the guards caught nothing: no `render.element.failed` or `render.preprocess.failed`, the first round since round 3
with none. Times: median 82 ms, 90th percentile 0.36 s, 99th 2.4 s; the longest completions 51 s, 52 s and 72 s.

## 3. Refused by strict (41): what was left out

| Code | Documents | What |
|---|---|---|
| `render.picture.linked` | 35 | a linked picture, not fetched (D3's default) |
| `render.picture.missing` | 2 | a picture whose part holds no data |
| `render.shape.child_not_drawn` | 2 | a DrawingML group's child docx4j doesn't draw |
| `render.smartart.no_engine` | 1 | a SmartArt diagram with no cache on a layout the engine doesn't reproduce, drawn as its text |
| `render.wordart.content` | 1 | WordArt holding a drawing, left as text (CR-083 D9) |

Every one converts under best-effort and says what it lacks.

## 4. Lost either way (4), by class

| Class | Lost | Documents | Where it fails | Whose |
|---|---|---|---|---|
| AW. The fork's soft-return line merge | 1 | `3e4c6271d6…` | `ArrayIndexOutOfBoundsException` (index 20 of 16) in the fork's `WordLineLayoutManager.afterLineBreaks`, the seam fop/CR-024 phase B added to carry a soft return's visual line across into the next Knuth sequence: `continuesFrom` names a sequence past `lineLayoutsList`'s end. A one-page document (Word 16) whose second paragraph, anchoring two drawings, is a column of tab leaders and 14 soft returns, six of them pairs (each `w:br` docx4j's `fo:block` with `linefeed-treatment="preserve"` in an `fo:inline`) | the fork's (Apache FOP converts it) |
| AX. The fork's float layout: a restart past a block's children | 1 | `29af7d1392…` | `NoSuchElementException` in `LMiter.next`, from `BlockStackingLayoutManager.getNextKnuthElements` (`setCurrentChildLM`) under `PageBreaker.handleFloatLayout`: a restart after a float asks a block for a child it has run out of. Phase 0's B (`LMiter`, fixed by fop/CR-052 in .2) and round 4's AE (fop/CR-060) were restarts of this family in a list item; this one is in nested blocks. Six pages (Word 14): five sections, one `fo:float`, 59 absolutely placed containers, 18 lists | the fork's (Apache FOP converts it) |
| AY. The fork's inline text box holding a table | 1 | `b3be5bff58…` | `NullPointerException` in `InlineLayoutManager.addChildArea` ("parent" is null), from `InlineContainerLayoutManager.getParentArea` while a table cell adds its areas: a paragraph's line holds an `fo:inline-container` (an inline text box: an absolutely placed `fo:block-container` in it), whose table's cells ask for their parent area when the line's inline has none. Four pages (Word 16): 11 inline text boxes, 4 of them holding a table, 2 of those tables wider than their box (181.75 pt in 139.8 pt; 307.1 pt in 153.25 pt) | the fork's (Apache FOP converts it) |
| V2. A picture xmlgraphics can't read | 1 | `c546858151…` | a TIFF (LZW RGB, 8 bits a sample, 119 by 79, Word 14) that xmlgraphics' loader falls back on reading by raster: `TIFFImageReader.readRaster` unsupported, as rounds 5 to 7's | xmlgraphics-commons / ImageIO; docx4j could test the picture first |

**Against round 7's head, 17.3.7 and the renderers:** all 4 are lost on e10905fda and on 17.3.7 with .2 the same way,
at the same line; AW, AX and AY convert on this head with Apache FOP 2.12, V2 is lost there too. AW's `afterLineBreaks`
is the fork's code (fop/CR-024); AX's stack passes through the fork's `WordFlowLayoutManager`, AY's through FOP's
classes alone, which the fork also changes (and the FO is laid out on docx4j's `docx4j:` hints only by the fork):
which of the fork's changes reach them is the fork's reading to make. Each document's FO and full stacks are in this session's scratch (§6).

## 5. Caught by the guards (none)

No document was refused because a guard left an element or a preprocess step out. Round 7's AT (a comma-decimal
numeric picture, phase 10) has no counterpart here to show it evaluated; phase 10's gate and its tests are its check.

## 6. What each needs, as read so far

- **AW, AX, AY.** For the fork's session, with their FO, the stacks above and Apache FOP's results, as round 4's AD,
  AE, AF and T2 went (CR-089 §4 phase 6): a reading first (each reproduced on r108, cut down, and placed: fop/CR-024
  phase B for AW, fop/CR-052 and fop/CR-060's family for AX, an inline container's parent area for AY), then a fix on
  Jason's word. None is a regression of .3: each is lost on .2 as on .3. Sent for a reading the same day (Jason: "commit and
  Send AW, AX and AY to the fork for a reading"):
  `~/fop-session-tools/2026-12-01-cr089-r8/` (README, the three FOs, the stacks, the classpaths, the documents'
  paths; corpus documents local only).
- **V2.** Set aside (Jason, round 5).

**The fork's reading** (its session, the same day; tools and synthetic cut-downs, base-14 fonts and no corpus text, in
`~/fop-session-tools/2026-12-01-cr089-r8/fork/`, a README for each). Each is the fork's own, each is in the released
.2, none is upstream-bound (Apache FOP has none of these paths), and two have **silent variants** that lose content
with no exception. Nothing built.

| Class | Cause (fork commit, since) | Cut-down | Silent variant | docx4j-side avoidance | Fix sketch (overlay) |
|---|---|---|---|---|---|
| AW | fop/CR-024 phase B (520a4ccd7, 2026-11-11): `WordLineLayoutManager`'s soft-return maps (`continuesFrom`, `sequenceEndSegment`) are cleared only when sequence 0 is broken (:3970); a band's edge restart (`handleFloatLayout`) cuts the paragraph's first sequences, and where the cut list begins with a soft return's block no sequence 0 is broken, so `afterLineBreaks` reads the previous pass's map (`{22=20}`) against 16 sequences. Word mode only | `aw/cut/min.fo`: a 2 pt both-sides obstacle at a paragraph's top, then text and soft returns | where the stale indexes fall within the shorter list, two full-width lines below the band are joined and the soft return lost (`aw/cut/silent.fo`); no words lost. Prevalence unmeasured | none that keeps the layout (U+2028 for each soft return loses a pair's empty line; no `fox:wrap` on the drawings loses the wrap) | clear both maps at the end of `afterLineBreaks`: the cut-downs and the silent case lay out right; the document in 2 pages (Word 1, unread) |
| AX | fop/CR-024 phase A §11.12 (c79fefc86, 2026-10-15; bisected r37 good, r38 bad): a float's edge falls before a nested float's anchor box, whose null position ends its chain at the inner block; `handleFloatLayout`'s "self" case (:1665-1686) makes the inner block its own restart child, and `BlockStackingLayoutManager:282` runs past its children. Not CR-052's or CR-060's mechanism. Both modes; plain XSL reaches it | `ax/ax-min.fo`: a 63 pt left float, four one-line blocks, then a nested block holding an empty `fo:block-container` and an empty `fo:float` (fails for float heights 61 to 66 pt) | none found | writing the `fo:float` before its holder `fo:block-container`: the document converts on r108 in 8 pages (the fix sketch's 6; neither compared with Word) | where "self" lands on a block, read on to the first following element whose chain names a child below it: the cut-downs lay out; the stripped document as Apache's page count, no character of Apache's missing; the document in 6 pages |
| AY | fop/CR-026 phase B (1d6dd8be6, 2026-10-08; in .6 onward): `UnequalColumnBalancer`'s trials make new table managers, which store their cell manager and elements on the FO tree's `PrimaryGridUnit` (`RowGroupLayoutManager:106`, `:124`); the real table then paints with the last trial's (`RowPainter.addAreasForCell:425`), its areas going to the trial's tree. A table in column 1 of unequal columns before a `span="all"` block (column 2 is laid out again after the trials). In the document: the 339.9 pt inline text box in a section of `fox:column-widths="346.3pt 376.15pt"`. Both modes | `ay/tbl-inline.fo`: columns of 140 pt and 210 pt, the table in an `fo:inline-container`'s absolutely placed `fo:block-container` | **the table not drawn at all**: the same table in the flow (`ay/tbl-flow-first.fo`) exits 0 on r108 and on .2's r103, its cells' text and borders missing (checked here too: Apache FOP 2.12 draws it). Prevalence unmeasured | no `fox:column-widths`/`fox:column-gaps` (the document converts, 6 pages), losing Word's unequal widths; nothing narrower found | the balancer keeps each grid unit's cell manager, elements and length before its trials and restores them after: the cut-downs draw both cells; the document converts, 6 pages |

The fork recorded them as the Enterprise CR-001 §6.6 items 98 (AW), 99 (AX) and 100 (AY).

**Built and gated the same day.** On Jason's word to the fork ("build the fixes; you pick the order"): fop/CR-065 (AY),
CR-066 (AW) and CR-067 (AX), drop r109 (branch `CR-067-nested-anchor-restart` at 51ccbf2be, on r108's code; core
44c5ce0c.., util and events r108's files). The fork's CI 4,337 tests, 0 failures; its 556 corpus documents as on r108.
docx4j's gate b601 (b600's classpath, phase 10's jars, with r109's core) against b600 (r108): 0 movers, every event
count equal, the four corpora's scoreboards and the probes identical. Under strict on r109 with 25c60411f: AW, AX and AY
complete; round 8's 41 refused as before, V2 lost; round 7's AS, AV and AT complete. **Merged** into 2.12-docx4j.3 at
fd9e74812 the same day (Jason: "merge", to the fork; its record 24cf4a345), unreleased: the merged head's jars equal
r109's entry for entry, so b601 is the next drop's baseline. Enterprise `attempts.md` has the b601 entry.

Nothing in this round is docx4j's to fix. The producers (`producers.md`, now over rounds 2 to 8): all four are
Microsoft Office Word's (Word 16 for AW and AY, Word 14 for AX and V2).
