# CR-089 phase 0: the measure (findings)

Begun and run 2026-11-27 on Jason's word ("start phase 0"), after the FOP fork's 556-document run for CR-089 phase 2.
Phase 0 (§4, D2) runs `Docx4J.toPDF` over 1,000 documents drawn at random from the catalogue and counts the lost
documents by class. It decides the order of the remaining phases, and shows whether §2's classes are the common ones. No
code changed. Documents are named by sha256; the corpus is not redistributable, and nothing here quotes its text.

## 1. The sample and the run

- **The sample** was drawn by the portfolio session, uniformly and for no feature, from the 3,234,746 catalogue
  documents that are in the kept set, are of kind docx (no templates, nothing macro-enabled) and loaded `ok` in docx4j
  17.3.5's load survey. The draw is `random.Random(20261127).sample` over the sorted sha256s; its list, README, script and
  summary are in `~/fidelity-cc/owed/2026-11-27-cr089-phase0/`. The 5,051 documents left out (2,972 `main_unreadable`,
  2,079 `load_failed`) are load failures the catalogue already counts: a document docx4j cannot open never reaches
  `toPDF`. So the rate below is for documents docx4j opens.
- **What ran** is what 17.3.7 ships: docx4j at c5466c198 (HEAD's classes), xalan 11.0.1, and the docx4j FO renderer at
  the fork's r101 (fop/CR-052, code 295c20ee2, which is 2.12-docx4j.2's code: the merge 985a2e606 is a fast-forward of
  it). The fonts are those docx4j-export-fo depends on by default (symbol, crosextra, croscore), logback 1.5.19, and no
  `docx4j.properties`, as for a consumer who hasn't added one.
- **The harness** is CR-082 phase 6's `BatchPdf`: three JVMs, each taking a third of the list, one document at a time
  with a 300 s limit and no PDF kept. For each document it records the outcome, the time, the root cause of a failure
  with its top frame, and the `render.*` codes logged at WARN. Before the run, phase 6's eight lost documents went
  through the same classpath: the two `LMiter` documents (class B) now convert, and the other six fail as phase 6
  recorded.

## 2. The result

**996 of 1,000 converted; 4 were lost (0.4 %, Wilson 95 % interval 0.16 % to 1.0 %), and none timed out.** Times: median
142 ms, 90th percentile 0.9 s, 99th 5.8 s, longest 17.3 s; the run took 2.5 minutes of wall-clock time.

| Class | Lost | Document | Where it fails | Whose |
|---|---|---|---|---|
| A. A table-cell spanning more rows than its table part has (§2) | 1 | `bef27c55…` | FOP's `FixedColRowGroupBuilder.endTablePart`, ending a `fo:table-header` | docx4j's FO |
| F. A `HYPERLINK` field whose target is a nested field (new) | 1 | `d594c340…` | FOP's `BasicLink.bind`: `fo:basic-link` with `internal-destination=""` | docx4j's FO |
| G. A block-level content control in a header's text box (new) | 1 | `13f94796…` | FOP's `BlockContainer.validateChildNode`: an `fo:inline` (`id` only) as a child of `fo:block-container` | docx4j's FO |
| H. Letter-spaced complex-script text (new) | 1 | `4703c56d…` | the fork's `WordLineLayoutManager.fixLetterSpaces`: `MinOptMax.mult` given -3 | the fork's code |

None of the sample hit B (`LMiter`, fixed in 2.12-docx4j.2), C (a footnote in an inline), D (a binary part with no
content) or E (a part copied that isn't there).

What each one is, as read so far:

- **A** (`bef27c55…`): the failure is at the end of the table's header part, so this is the shape §2 guessed at: a
  vertical merge begun in a header row that continues past the header's last row. Phase 6 lost three documents to A, so
  that is four documents in all.
- **F** (`d594c340…`): the document has a `HYPERLINK` field whose instruction holds a nested field (`HYPERLINK "` and
  then a `fldChar` begin) in place of a literal target. docx4j writes an `fo:basic-link` with an empty
  `internal-destination`, which XSL forbids: a link needs an external or an internal destination. The fix is to write
  the field's result without a link when no destination resolves; a resolved nested target is a separate question
  (CR-067's field evaluator).
- **G** (`13f94796…`): the text box in the header holds two block-level `w:sdt`, and nothing else. docx4j writes an
  `fo:inline` carrying only an `id` (the content control's anchor) as a direct child of the text box's
  `fo:block-container`. A block-container takes only block-level children, so the `id` belongs on an `fo:block` or on
  the content's first block.
- **H** (`4703c56d…`): the document has 566 letter-spaced elements in Malayalam, set in Noto Sans Malayalam (a font that
  substitutes glyphs), with `letter-spacing` from -0.4 pt to 0.13 pt. In `fixLetterSpaces`, `added = wordLength - inWidth`
  goes negative: on the complex-script path the mapping's `letterSpaceCount` (counted in glyphs) is larger than the
  word's length in characters. `MinOptMax.mult` rejects a negative factor, and the page sequence's layout fails with it.
  **This is not a regression:** the released 2.12-docx4j.1 and r100 fail at the same point (line 2326 in .1, 2804 in
  r100 and r101). It is the only failure in the sample that sits in the renderer and not in docx4j's FO.

**Render codes.** Only two documents logged a `render.*` code: `render.wordart.font` and `render.effect.shape_text`,
once each. This undercounts: four of the reporters log a code once per JVM (D1d), so with three JVMs a code is counted
at most three times. No document logged `not_implemented`.

## 3. What this decides

- **The rate is low and spread thin.** 0.4 % of documents docx4j opens are lost, in four classes, one document each. Phase
  6's SmartArt-weighted sample lost about 2 %. Only A appears in both samples. 1,000 documents can't rank the classes: a
  class with one document here has a 95 % interval up to about 0.6 %. That's why D2 calls for the larger samples after
  17.3.7.
- **Three of the four are docx4j writing FO that XSL forbids** (A, F, G). Phase 6's C is the same kind: its footnote is
  inside an `fo:float`, which docx4j writes for a floating table (`w:tblpPr`), and XSL allows no `fo:footnote` inside
  an `fo:float`. FOP is right to reject all four, so they are docx4j's to fix. Phase 1 takes F and G with A, C, D and E.
  Each is a small change to what the visitor writes, with a small test built from the shape described here.
- **H is the fork's.** It is in the fork's own layout code, so the fix goes in the fork, as B's did. A guard that keeps
  the PDF (a negative count restoring nothing, or the count taken in characters) is small. What Word does with letter
  spacing in a Malayalam cluster is unmeasured. So the fix should keep the PDF and not claim Word's spacing: a Word
  probe would be its own round. Whether H goes into 2.12-docx4j.2 (held since 2026-11-27 for phase 0's result) or
  waits for .3 is Jason's call.
- **Phase 3's guard (D1b) would save none of the four.** All of them fail in FOP, on the FO, after the walk, which is
  outside what best-effort catches by D1b. Of phase 6's classes only D and E fail inside docx4j. So fixing the classes
  (phases 1 and 2) is what keeps PDFs; phase 3 makes a failure in one element degrade instead of failing the document.
  That supports the order 1, then 3.

## 4. Files

- The run: `~/claude-scratch-archive/docx4j/cr089-phase0-run1/` (`out.tsv`, one line per document; not in the
  repository, because it names corpus documents' paths).
- The harness and classpath: `~/claude-scratch-archive/docx4j/cr089-phase0-tools/` (`BatchPdf.java`, `run.sh`,
  `cp-phase0.txt`).
