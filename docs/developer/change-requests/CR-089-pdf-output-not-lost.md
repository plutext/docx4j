# CR-089: a PDF not lost for one element - the failures CR-082's phase 6 found in real documents

Status: ACCEPTED 2026-11-27, every decision taken (§5): **D1** a property, strict or best-effort, with a setting per
run, and D1a to D1e within it as recommended (Jason: "D1 parts D1a to D1e as recommended"); **D2** 1,000 documents,
then progressively larger samples after the 17.3.7 release. Proposed 2026-11-25, drafted on Jason's word during
CR-082's phase 6 ("the rest goes to a separate CR"), from that phase's `toPDF` run over 1,208 files
(`CR-082-notes/phase6-findings.md` §2, §5). **Phase 2 started 2026-11-27, ahead of phases 0 and 1**, on Jason's word
("tell the fork to fix now for this release, FOP's LMiter as described in CR-089"). **Phase 2 done 2026-11-27**: the
fork's fix (fop/CR-052, r101, code 295c20ee2), gated by docx4j (b552/b553), merged into 2.12-docx4j.2 as 985a2e606;
both documents convert. 2.12-docx4j.2 is held for phase 0's result (Jason). **Phase 0 done 2026-11-27**
(`CR-089-notes/phase0-findings.md`): 1,000 catalogue documents at random, on 17.3.7's code with r101; 4 lost (0.4 %),
one each of A (the table span) and three new classes. F (a `HYPERLINK` field with a nested target) and G (a content
control in a header's text box) are docx4j's FO. H (letter-spaced Malayalam text) is in the fork's
`WordLineLayoutManager`, and was already in 2.12-docx4j.1. **Phase 1 done 2026-11-27**: A, C, D, E, F and G fixed in
docx4j (A by Word's header rule, measured on three Word probe rounds, §8 U1 and U1a); E's document then fails in FOP
(class I).
H and I are with the fork, for 2.12-docx4j.2. **Phase 3 done 2026-11-29** (Jason: "yes, send U5 and U6, then start
phase 3", "commit phase 3"; §9): `docx4j.convert.out.errorHandling`, best-effort (the default) or strict, set per
conversion on its settings; a paragraph, table, content control or drawing that fails left out under best-effort; a
report per conversion of what was left out; strict refuses it.

Owner: Jason Harrop. Drafted with Claude Opus 5.5.

## 0. Summary

CR-082's phase 6 converted every file it rendered to PDF with `Docx4J.toPDF` (the default, visitor route), to be sure a
diagram drawn was a diagram in a PDF. 17 of the 1,208 files failed whole: an exception, and no PDF at all. Phase 6 fixed
the two that were docx4j NPEs on drawings (an empty `v:textbox`, a locked canvas's `a:blip`), which cost 8 files. Nine
files still fail, in five classes, none for a SmartArt diagram. In a sample drawn for its SmartArt (phase 0's load-survey
sample, 413 documents) that is 8 documents, about 2 %; the corpus at large is unmeasured (phase 0 below).

Each class is a defect of its own (§2). Across them there is a question of policy (D1): whether a failure in one element
should still lose the whole document, as today, or degrade to that element left out and reported, as CR-080 D9 and
CR-082 D9 already do for what docx4j can't draw.

## 1. The run (CR-082 phase 6, 2026-11-25, at 9ffc8b6e6 plus phase 6's changes)

Inputs: Word's saves on the bridge with a diagram (554), the transplanted gallery (229), the load survey's phase 0 sample
(413: 300 cached, 100 not, 7 outside the main document, 6 stale), core-tests' SmartArt fixtures (12). A JVM per third of
the list, a document per thread with a 300 s limit, FOP being the docx4j FO renderer 2.12-docx4j.1. Documents are named
by their sha256 (the corpus isn't redistributable; they are under `~/fidelity-cc/corpus/<first two>/`); Word's saves by
their bridge job.

## 2. The classes

| Class | Files | Where | Where it fails |
|---|---|---|---|
| A table cell spanning more rows than its table part has | 4 (3 documents, and Word's save of one) | `0cd85e20…`, `3f169104…` (and `s82-3f16910455`), `1df75ee0…` | FOP's `FixedColRowGroupBuilder.endTablePart`: "A table-cell is spanning more rows than available in its parent element" |
| FOP's layout: `NoSuchElementException` | 2 | `1c8a341d…`, `2db5e3dc…` | `LMiter.next`, from `ListItemContentLayoutManager` / `WordListItemLayoutManager` (the fork's) in a list item's block; not its drawings (`1c8a341d…` with its group taken out still fails) |
| A footnote inside an inline | 1 | `468b0473…` | FOP's validation: "fo:footnote is not a valid child of fo:inline" |
| A binary part with no content | 1 | `45b1707e…` | `BinaryPart.getBytes` (`ByteBuffer` null) |
| A part copied that isn't there | 1 | `3f1900f9…` | `PartialDeepCopy.deepCopyPart` (`Part.getPartName()` on null) |
| F. A link with an empty destination (phase 0) | 1 | `d594c340…` | FOP's `BasicLink.bind`: `fo:basic-link` with `internal-destination=""` (a `HYPERLINK` field whose target is a nested field) |
| G. A bookmark among a text box's blocks (phase 0) | 1 | `13f94796…` | FOP's `BlockContainer.validateChildNode`: the bookmark's `fo:inline` a child of the text box's `fo:block-container` |
| H. Letter-spaced complex-script text (phase 0) | 1 | `4703c56d…` | the fork's `WordLineLayoutManager.fixLetterSpaces`: `MinOptMax.mult` given a negative count |
| I. A footnote in a fixed-height block-container (phase 1) | 1 | `3f1900f9…`, once its `PartialDeepCopy` NPE is fixed | FOP's `PageBreakingAlgorithm.handleFootnotes` (NPE), in the block-container docx4j writes for an exact-height row; Apache FOP 2.12 too |

Fixed in CR-082's phase 6 (for the record): a `v:textbox` with no `w:txbxContent` (5 documents; NPE at
`AbstractVisitorExporterGenerator:204`) and a locked canvas's `a:blip` (2; NPE in `WordXmlPictureE20.createXslFoImgE20`).

What each needs, as far as read so far:

- **The table span.** docx4j writes `number-rows-spanned` for a vertical merge (`w:vMerge`) that runs past the rows the
  table part holds: a merge continued into a header row's part, or past the last row, or a row the model drops. The
  table model (`org.docx4j.model.table`) should clamp a span to the rows that follow it in its part, as Word ends a merge
  at the table's end. To be measured on the three documents: which of these it is.
- **FOP's `LMiter`.** A layout manager's iterator asked past its end: a defect in FOP's list-item layout or in the fork's
  `WordListItemLayoutManager`. The FO that triggers it is to be cut down to a small case and handed to the fork's session
  (CR-001 §6.6's list, with the docx4j-side workaround if one is needed), as FOP-3328 and FOP-3330 were.
- **The footnote in an inline.** A footnote reference inside content docx4j writes as an `fo:inline` (a field's result, a
  hyperlink, a content control's run?): the FO must take the footnote out of the inline, or write the inline's content
  around it. To be read on the document.
- **The two null parts.** A part docx4j's model holds with no content (a zero-length or unreadable binary part), and a
  relationship `PartialDeepCopy` follows to a part that isn't there: each wants a guard and a report, as a broken package
  does elsewhere (`render.smartart.broken`), not an NPE.

## 3. Approach

Each class fixed where it arises (§2), each with a small test built from what the document does (no corpus text in a
fixture), and the run of §1 repeated as the gate: none of the nine files lost, none that converted before changed but by
what was fixed. Then, by D1, the output's own guard.

## 4. Phases

- **Phase 0, the measure.** The run of §1 over a sample drawn for no feature (through the portfolio, 1,000
  documents of the catalogue at random, D2): how many documents `toPDF` loses, by class. It decides the order of the
  phases, and whether the classes above are the common ones. After the 17.3.7 release the run is repeated on
  progressively larger samples, each a fresh draw, and the CR revisited with what they find (D2). **Done
  2026-11-27** (`CR-089-notes/phase0-findings.md`): 996 of 1,000 converted. The 4 lost are A (1) and three new
  classes, one document each: **F**, a `HYPERLINK` field whose target is a nested field, written as an `fo:basic-link`
  with an empty `internal-destination`; **G**, a block-level content control in a header's text box, its anchor
  written as an `fo:inline` directly in the `fo:block-container`; **H**, letter-spaced complex-script (Malayalam)
  text, where the fork's `WordLineLayoutManager.fixLetterSpaces` passes a negative count to `MinOptMax.mult`, as
  2.12-docx4j.1 already did. B to E did not occur. None of the four would be saved by phase 3's guard (all four fail
  in FOP on the FO), so phases 1 and 2 come before 3. **Round 2, 2026-11-29** (D2's first larger sample, Jason:
  "let's do a 10,000 document sample, in strict mode"; `CR-089-notes/round2-findings.md`): a fresh draw of 10,000
  (seed 20261129, disjoint from phase 0's), on ad4d13ba1 with 2.12-docx4j.2, each under strict and, where refused,
  again under best-effort. 9,968 complete; 8 refused by strict, all converted by best-effort and saying what they lack;
  24 lost either way (0.24 %, Wilson 95 % 0.16 to 0.36 %), none a regression since 17.3.7. The lost are new classes:
  **J**, page margins in a universal measure (`10mm`), read as null (10, docx4j); **K**, an empty `fo:block-container`
  (8) and **L**, an empty `fo:list-item-body` (1), docx4j's FO; **M**, a surrogate pair split in the FO (1); **N**, a
  `mailto:` link with no address (1); **O**, a stack overflow in FOP's list layout (1); **P**, two timeouts in FOP's
  rendering. The guard saved one document 17.3.7 lost (`handleBr`'s index -1), and the report surfaced a writer's
  failure 17.3.7 swallowed (`FOPictWriterAbstract.getProperties`). **Round 3, 2026-11-29** (Jason: "let's do a 20,000
  document sample, in strict mode, against 2.12-docx4j.3-SNAPSHOT"; `CR-089-notes/round3-findings.md`): a fresh draw of
  20,000 (seed 2026112903, disjoint from phase 0's and round 2's), on ad89220b7 with 2.12-docx4j.3-SNAPSHOT (r105).
  19,962 complete; 20 refused, all converted by best-effort (17 of them a linked picture, D3's default); 18 lost
  (0.09 %, Wilson 95 % 0.06 to 0.14 %), none a regression (each lost on .2 and on 17.3.7 too), no timeout. New
  classes: Q, a bookmark the preprocess can't place (4); R, a part with no content deep-copied (3); X, a block inside a
  footnote's or a leader's inline (3); W, FOP's `FilledArea` (2); S, a relationship with no target (1); J2, a
  `w:pgMar` with no margins (1); U, an ink part's "INF" (1); T, the fork's line layout (1); V, a PNG ImageIO can't read
  (1); Y, a row with more cells than its grid (1). Five fail before the walk, where phase 3's guard isn't.
- **Phase 1, docx4j's own:** the table span, the footnote in an inline (it sits in the `fo:float` docx4j writes for
  a floating table, where XSL allows no footnote), the two null parts, and phase 0's F and G. **Gate:** core-tests,
  export-fo-tests, the run of §1, the fidelity gate's corpora unmoved.
  **Done 2026-11-27.** Each class fixed where it arises: A, a header fitted to its merges as Word repeats it, the
  row's own header or the table style's alike (`AbstractTableWriterModel.fitHeaderToSpans`, §8 U1, U1a); C, a floating
  table or frame holding a footnote kept in the flow (`WordLayoutFixups.holdsFootnote`); D, a picture whose part holds
  no data left as an empty frame and reported `render.picture.missing`; E, a relationship to a part that isn't there
  not copied (`PartialDeepCopy`); F, a link with an empty destination written as its text (`HyperlinkUtil`); G, a
  bookmark among a text box's blocks written as an `fo:block` (`FOExporterVisitorGenerator`). Test: `PdfNotLostTest`
  (docx4j-export-fo-tests, 10), each fixture built from the shape and failing on HEAD;
  `TableStyleConditionalWriterTest`'s T3 now asserts the style's header fitted to its merge (U1a). Gate: core-tests
  2,760 (0 failed), export-fo-tests 1,099 (0 failed); the fidelity corpora b556 against b553, 0 movers, events equal,
  the probes' scoreboard unchanged (b555, before U1a, the same; b554, the first candidate, showed two 120 s timeouts
  while the fork's runs loaded the machine; both documents convert in under 45 s); `toPDF` over phase 6's inputs,
  rebuilt (1,318: the bridge now has 664 Word saves with a diagram), 7 lost on HEAD, 1 on phase 1 (E's document, now
  class I), none newly lost; over phase 0's sample, 4 lost before, 1 now (H). E's document waits on I.
- **Phase 2, FOP's:** the `LMiter` case cut down and handed to the fork's session; a docx4j-side workaround only if
  one is cheap and the fork's fix is far. **Started 2026-11-27, first** (Jason: "tell the fork to fix now for this
  release"): the two documents went to the fork's session, which reproduces, fixes and records it (Enterprise CR-001
  §6.6) on a branch from `2.12-docx4j.2`; docx4j gates its drop; it ships in 2.12-docx4j.2 with docx4j 17.3.7.
- **Phase 3, D1** (decided 2026-11-27): the property and its setting per run, the guard, the report per run and
  `isFatal(code)`, by D1a to D1e. **Done 2026-11-29** (§9).
- **Phase 4, round 2's classes** (opened 2026-11-29, Jason: "commit the findings, and open a phase 4 for these
  classes, starting with J"; `CR-089-notes/round2-findings.md` §3, §4). docx4j's: **J** first (page margins in a
  universal measure, 10 of the 24: a Word probe first, since CR-065 measured that letters in an integer attribute make
  Word refuse the document, §8 U8); then **K** and **L** (an empty `fo:block-container`, an empty
  `fo:list-item-body`: a block in each), **M** (a surrogate pair split in the FO), **N** (a link target that isn't a
  URI), and the two defects strict found (`FOExporterVisitorGenerator.handleBr`'s index -1,
  `FOPictWriterAbstract.getProperties`' index 1). The fork's: **O** (a stack overflow in list-item layout) and **P**
  (two documents FOP's rendering doesn't finish), handed over with their FO. **Gate:** core-tests, export-fo-tests,
  the fidelity corpora unmoved, and round 2's 24 lost and 8 refused documents run again.
  **J built 2026-11-29**, after round cr089-j1 (U8): Word reads a universal measure, so docx4j does, as Word does
  (`LenientInteger.universal`); the ten documents convert, complete under strict. **K and L built the same day**:
  K1's cause read on its document (a cell turned on its side whose only paragraph is a space, under `w:hideMark`,
  which `TableWriter.hideMark` takes out, leaving the rotated `fo:block-container` empty); `WordLayoutFixups`'
  `blockForEmptyCell` now gives every formatting object whose content is `(%block;)+` (a block-container, a list
  item's label or body, a footnote's body, a float) the empty block it gives an empty cell. The nine K and L documents
  convert. Tests: `LenientIntegerTest` (each unit at Word's values; the margins read), `PdfNotLostTest` (J; K's
  rotated cell), `WordLayoutFixupsTest` (an empty positioned container, an empty list-item body). Gate: core-tests
  2,816, export-fo-tests 1,138, none failed; fidelity b576 against b572, 0 movers, events and the 326 probes equal;
  round 2's 32 problem documents run again under strict: 19 now complete (J's 10, K's 8, L's 1), the 8 refused as
  before, 5 lost (M, N, O, P's two). Round 2's lost: 24 to 5 (0.05 %).
  **M, N and the two defects built 2026-11-29** (Jason: "go on [with] the rest of phase 4"). **M**: the equation's
  text, tokenised by `OmmlToMathML.appendRun` one UTF-16 unit at a time, made a mathematical alphanumeric's two
  surrogates two tokens, each a lone surrogate, which the FO serializer writes as `&#55349;`; tokenised by code point
  now (HTML's MathML alike). **N**: FOP's `PDFFactory.getTargetUri` tries a target as a URI, then as a file name, and
  throws where both fail (`mailto:` alone); `HyperlinkUtil.fopCanLink` asks the same, and a target FOP can't link to
  keeps its text without a link, as F's empty one does. **handleBr**: the run before a break, where it is empty, was
  read at index -1; the look-back now passes over empty runs. **FOPictWriterAbstract.getProperties**: a style entry
  with no value (`z-index:1;;v-text-anchor:top`) was read at index 1; skipped now. Each reproduced on a fixture built
  from the shape, failing (or refused by strict) on 8005a5dda and converting complete after; the four documents
  convert, complete under strict. Tests: `OmmlToMathMLTest`, `PdfNotLostTest` (M, N), `ErrorHandlingTest` (the two
  defects, under strict). **O and P** went to the fork's session the same day with their FO. Gate: core-tests 2,817,
  export-fo-tests 1,142, none failed; fidelity b577 against b572, 0 movers, events and the 326 probes equal; round 2's
  32 problem documents again under strict: 23 complete, 6 refused (3 group children not drawn, 2 pictures whose
  relationship targets "NULL", 1 WordArt holding a table: content docx4j leaves out and says so), 3 lost (O and P's
  two, the fork's). Round 2 now stands at 9,991 complete, 6 refused, 3 lost (0.03 %).
  **O and P, from the fork, 2026-11-29.** O was the fork's: CR-018 measures a master's header while its first page is
  made, and a list item there asks the page provider for the page being made, again and again (fop/CR-057, drop r105,
  on 2.12-docx4j.3); gated by docx4j, b579 on r105 against b578 on r104 (docx4j's tree as above), 0 movers, events
  equal, the probes as b577's and b574's (b578's five table probes were noise: rerun, equal); 7823cf1f converts,
  complete under strict. Merged into 2.12-docx4j.3 at 98f3ca2dc on Jason's word (its release jars equal r105's);
  2.12-docx4j.3 now holds fop/CR-055, CR-056 and CR-057, unreleased. P2 (`74c96437…`, 53 of 298 rows header rows) is U5, fixed by fop/CR-056
  on 2.12-docx4j.3: 165 pages in 6.6 s, complete under strict. **P1 (`59355cb3…`) is not FOP's:** its 16 pictures
  are linked (`a:blip r:link`, an external relationship, no copy in the package), all on one outside host, which
  doesn't answer; docx4j writes each as an `fo:external-graphic` with its https URL, and FOP's resolver
  (`URL.openStream`) waits about 2.5 minutes each, with no timeout. Nothing is reported. docx4j's load never fetches an
  external target (`loadExternalTargets`, false by default), but its PDF output has FOP fetch a linked picture at render
  time: on a server converting uploaded documents, any URL a document links, an internal host or a local image (a
  `file:` link) embedded in the PDF it returns, as CR-028 closed for SVG's external resources. **D3**, below.
- **Phase 5, round 3's classes** (opened 2026-11-29, not started; Jason: "commit the findings. open a phase 5 (but
  do not start yet), Guard the preprocess steps"; `CR-089-notes/round3-findings.md` §4, §5). First **D4**, the
  preprocess guard. Then docx4j's: **Q** (a bookmark the preprocess can't place), **R** (a part with no content
  deep-copied), **X** (a block inside a footnote's or a leader's inline), **S** (a relationship with no target, in
  `FOSettings.setOpcPackage`), **Y** (a row with more cells than its grid), **U** (an ink part's "INF"), **J2** (a
  `w:pgMar` with no margins: a Word probe first). The fork's: **T** (its line layout's sublist), **W** (FOP's
  `FilledArea`), and **V** (a PNG ImageIO can't read; docx4j may also test the picture first). **Gate:** core-tests,
  export-fo-tests, the fidelity corpora unmoved, and round 3's 18 lost and 20 refused documents run again.

## 5. Decisions (owner: Jason; recommendations)

- **D1. A document not lost for one element.** Today an exception in converting one element (a table, a drawing, a
  field) loses the whole PDF. The option: the visitor route's walk catches a `RuntimeException` from one block-level
  element, writes nothing for it (or its text alone), logs a stable code (`render.element.failed`, with the element's
  kind) and goes on, as CR-080 D9 and CR-082 D9 do for drawings docx4j can't draw. FOP's own validation failures (two
  of the classes) happen after docx4j's walk, on the FO, and need the fixes themselves. Recommendation: yes, for the
  visitor route, after phase 1, so that the classes are fixed first and the guard doesn't hide them.

  **Decided 2026-11-27, by a property** (Jason: "there should be a docx4j property which if set to strict throws an
  exception and loses the whole PDF. if best-effort, an exception in converting one element continues as described in
  D1"). It is the best-effort/strict property Jason raised on 2026-11-26 during CR-082's phase 8, for SmartArt drawn
  off Word's layout, so one property serves both. Built in phase 3, after phase 1. Within it, D1a to D1e **decided
  2026-11-27, as recommended** (Jason: "D1 parts D1a to D1e as recommended"):

  - **D1a. Its name, values, default, and a setting per run.** `docx4j.properties` already has
    `docx4j.Convert.Out.Lossy=true` ("If false, throw an exception if something is encountered which output processing
    is unable to handle. TODO fully implement this."), which no code has ever read (`git log -S` finds it in no Java
    source), so it can be renamed freely (Jason, 2026-11-27). The property is `docx4j.convert.out.errorHandling`, values
    `best-effort` and `strict`, its default best-effort (as `Lossy`'s default, and what CR-080 D9 and CR-082 D9 already
    do for drawings; strict is today's behaviour for an exception). `Lossy` leaves the two properties files; where a
    user has set `Lossy=false`, it is read as strict. **The property is the default; a run can override it** on its
    conversion settings (`AbstractConversionSettings`, so `FOSettings` and `HTMLSettings`, passed to `Docx4J.toFO` and
    `toHTML`). One JVM may convert users' uploads, where any PDF beats none, and contracts, where none beats an
    incomplete one; `Docx4jProperties` is JVM-wide, and switching it between runs races when two conversions run at
    once. The CHANGELOG tells a caller who relied on the exception to set strict. Recommendation: as stated.
    **Decided: as recommended.**
  - **D1b. Where it applies: one control for PDF and HTML.** The choice is the caller's tolerance for incomplete
    output, not a property of the format, and the guard sits in the walk PDF (the visitor route) and HTML share
    (`AbstractVisitorExporterGenerator`), so one control covers both at no cost; a caller who wants them to differ sets
    each run's settings (D1a). The XSLT route (`FLAG_EXPORT_PREFER_XSL`) keeps today's behaviour. Strict throws today's
    exception, its message naming the element's kind. Best-effort catches a `RuntimeException` from one block-level
    element (a paragraph, a table, a block-level content control, a drawing), writes nothing in its place, and reports
    `render.element.failed` with the element's kind, once per element. Neither catches FOP's failures on the FO after
    the walk (the table span, the footnote in an inline, `LMiter`): those need the fixes. Recommendation: as stated.
    **Decided: as recommended.**
  - **D1c. Whether strict also refuses what docx4j already leaves out and reports**: CR-080 D9's drawings docx4j can't
    draw and CR-082 D9's diagrams not drawn (`render.shape.child_not_drawn`, `render.smartart.not_drawn`,
    `render.smartart.no_engine` ..). Under strict these would throw too, so that strict means a whole output or none. An
    approximation (content drawn, but not as Word draws it, such as a SmartArt layout drawn off) can't be detected at
    runtime, so it stays logged under both (the point made on 2026-11-26); a stricter SmartArt list is CR-090's
    question. Recommendation: strict refuses content left out, not approximations. **Decided: as recommended.**
  - **D1d. A report per run of what was left out.** Best-effort is safe only if the caller can tell, for this
    document, what is missing from it. Today the codes go only to the log, and four of the reporters
    (`PictureEffects` among them) log a code once per JVM, so a later document's omissions may not be logged at all.
    The option: every reporting point also adds its code and detail to the run's settings (D1a's object), which the
    caller reads after the conversion (and, under strict, the exception carries the one that stopped it); the log lines
    stay as they are. Recommendation: yes, built in phase 3 with the property; it is the largest part of the phase.
    **Decided: as recommended.**
  - **D1e. A finer control, by code: designed for now, built when a user asks.** A caller may want best-effort for
    SmartArt and strict elsewhere, or the reverse. Every point where docx4j leaves something out already reports a
    stable code (`render.smartart.not_drawn`, `render.shape.child_not_drawn`, `render.element.failed` with its kind ..),
    so whether a failure is fatal is one function asked with the code (`isFatal(code)`), called by every reporting
    point. In phase 3 it answers from the one setting; an override keyed by a code's prefix (for example
    `docx4j.convert.out.errorHandling.render.smartart=best-effort`, and its counterpart on the settings) fits in later
    without touching a call site. Strict still refuses only what docx4j knows it got wrong (D1c). Recommendation: the
    one function in phase 3; the overrides not until a user asks. **Decided: as recommended.**
- **D3. A linked picture in PDF output** (phase 4, P1; raised 2026-11-29). An `a:blip r:link` (or a VML
  `v:imagedata` naming an external relationship) has no copy in the package; docx4j writes its URL into the FO, and
  FOP fetches it as it renders, with no timeout, whatever its scheme and host. The options: (a) as now, with a
  timeout; (b) not fetched by default: the picture's frame left empty at its extent and reported as left out
  (`render.picture.linked`), so strict refuses it, with a property to fetch (http and https only, with a timeout) for
  callers whose documents are trusted; (c) never fetched. HTML output names the URL in the `<img>`, and the browser
  fetches it, not the server: unchanged under each. Word fetches a linked picture as it opens the document (outside
  Protected View; unmeasured here). Recommendation: (b), as docx4j's load already does and CR-028 did for SVG.
  **Decided 2026-11-29: (b), docx4j fetching** (Jason: "D3 (b), docx4j fetches"). The property and strict are
  separate: the property says whether docx4j tries to get the picture, strict what happens where it is missing. Off
  (the default): not fetched, left out, refused under strict. On: fetched (http and https only, with a timeout); a
  picture fetched is drawn, one that can't be is left out and reported, and strict refuses it. docx4j fetches it
  itself, as the walk meets it, not FOP as it renders: so the scheme and the timeout are docx4j's, a failure is in the
  report, and strict knows of it before any of the output is written. A caller who wants strict to accept an
  unfetchable linked picture has D1e's override by code (`render.picture.linked`), designed, not built.
  **Built 2026-11-29:** `LinkedPictures` (docx4j-core, `org.docx4j.model.images`), from
  `AbstractWordXmlPicture.handleImageRel` where a picture's relationship is external and has no part, in FO output
  (either route): `docx4j.convert.out.images.fetchLinked` (false), `...timeoutMillis` (10,000: the connect and each
  read; the whole read within three times it), `...maxBytes` (32 MB); http and https, redirects within them; within
  one conversion a URL fetched once and a host that didn't answer not asked again; a picture fetched is a part the
  image handler stores as it does an embedded one (no URL in the FO); one not fetched or whose fetch failed is the
  frame alone (an `fo:external-graphic` with no source, at its extent) and `render.picture.linked`, left out. HTML
  output names the URL, as before. Test: `LinkedPicturesTest` (export-fo-tests, 6, a local HTTP server counting
  requests): not fetched by default and refused under strict; fetched once for two uses and drawn; an HTTP 404 and a
  `file:` link left out and reported; a host that refuses asked once; HTML unchanged. P1 (`59355cb3…`) now 2.6 s,
  refused under strict, converted under best-effort with its 16 linked pictures reported. Gate: core-tests 2,817,
  export-fo-tests 1,148, none failed; fidelity b580 against b577, 0 movers, events and the 326 probes equal (no corpus
  document's picture changed, so none, it seems, is linked).
- **D4. A preprocess step that fails** (phase 5; raised by round 3, 2026-11-29). Five of round 3's 18 lost documents
  fail before the walk, in a preprocess step (`BookmarkMover`, `PartialDeepCopy`) or in reading a part it reaches, where
  phase 3's guard isn't. **Decided 2026-11-29: guard them** (Jason: "Guard the preprocess steps"): under best-effort a
  step that throws a `RuntimeException` is skipped, the working copy as the step found it, and reported
  (`render.preprocess.failed`, with the step's name), and the conversion goes on; under strict the conversion stops,
  naming the step. To be designed in phase 5: which steps can be skipped whole (a step that changes the working copy
  part-way leaves it as it was, from a copy or by undoing), and what stands in for the one that makes the working copy
  (`PartialDeepCopy`), which no later step can do without. `FOSettings.setOpcPackage` (S) and the section wrappers (J2)
  are not preprocess steps: they are fixed as classes.
- **D2. Phase 0's sample** drawn by the portfolio at random from the catalogue (not for a feature), its size Jason's.
  Recommendation: 2,000 documents. **Decided 2026-11-27: 1,000 documents**, and after the 17.3.7 release the CR is
  revisited with progressively larger samples (Jason: "D2 sample size 1000 documents. after 17.3.7 release we will
  revisit this CR with progressively larger sample sizes").

## 6. Risks

- A guard (D1) that hides a defect: every caught failure is logged with a code, and the run of §1 counts them.
- Clamping a span changes a table's layout where docx4j's model is wrong in another way: the gate's corpora would show
  it.

## 7. Hand-offs

- The portfolio: the registry entry (docx4j/CR-089, phases 0 to 3, proposed); phase 0's sample.
- The FOP fork's session: the `LMiter` case, when cut down (phase 2).
- The FOP fork's session: H (phase 0) and I (phase 1), 2026-11-27, for 2.12-docx4j.2 on Jason's word for H ("H should go
  into 2.12-docx4j.2") and for I ("class I should go into 2.12-docx4j.2"). I fails on Apache FOP 2.12 too, so it
  wants a FOP JIRA. Done 2026-11-27: fop/CR-053 (H, drop r102) and fop/CR-054 (I, drop r103) gated by docx4j (b557
  on r102 and b558 on r103 against b556, 0 movers each; phase 0's H document and phase 6's I document convert,
  nothing else changes) and merged into 2.12-docx4j.2 at b31eca0c6 on Jason's word.
- The FOP fork's session, after 17.3.7 (Jason: "U5 after 17.3.7"; "U6 after 17.3.7, with U5"): U5, a header taller
  than a page, and U6, a footnote in a repeated header placed on every page (§8; Enterprise CR-001 §6.6 item 83).
  Sent 2026-11-29 (Jason: "yes, send U5 and U6"), with the five probes and Word's PDFs (u06, u07, f01 to f03);
  the fork builds each on a branch, records U5 as a new §6.6 item, and docx4j gates the drop. Built the same day:
  fop/CR-055 (U6, Word mode: a repeated header's footnotes placed once, on the table's first page) and fop/CR-056 (U5:
  a header taller than the page body laid out once, its rows broken as the body's), drop r104 (2.12-docx4j.3-SNAPSHOT,
  code 3335ae2f2), §6.6 items 83 and 84. Gated by docx4j: b574 on r104 against b572, 0 movers, events and probes
  equal; the five probes at Word's rows and notes on every page (f01 to f03 three pages, page 2 to R92, f03's to R90,
  note 1 on page 1 alone; u06 and u07 four pages, not 41), row tops within 0.6 pt of Word's. Merged into
  2.12-docx4j.3 at 711b21baa on Jason's word (its release jars equal r104's); unreleased.

## 8. Unmeasured: rules followed that Word has not been seen to follow

As CR-043 §11 (Jason, 2026-10-16: "keep a running list of things which are unmeasured"): where phase 1 keeps a PDF by a
rule with no Word file behind it, the case, the rule, where it comes from, and the probe that would settle it.

- **U1. A merge run from a header row into the body** (A). **Settled 2026-11-27 by Word probes** (Jason: "do the Word
  probe"; bridge sets cr089-u1 and cr089-u1b, VM gos 443 and 445). Word repeats the rows a header row's merges reach
  along with it: u03 has row 0 the header and its merge to row 3, and u05 has rows 0 and 1 with row 1's merge to row 3;
  rows 0 to 3 repeat on page 2 in both. The control, u04, repeats row 0 alone. Word keeps a table whose every row is a
  header row together, moving it whole to the next page, merged (u01) or not (u02). docx4j's rule
  (`AbstractTableWriterModel.fitHeaderToSpans`) now does both: the header takes in the rows its merges reach, and where
  that would take the last row, it ends at the last boundary no merge crosses, so FOP keeps the table together. docx4j
  matches Word's page 2 on all five probes. The four documents are of the two shapes: three (`0cd85e20…`,
  `3f169104…`, `bef27c55…`) are all-header tables whose last row docx4j takes out of the header (`ensureFoTableBody`,
  as `fo:table-body` needs a row), and in Word's PDF of `3f169104…` (bridge job s82) the two-row one is drawn once;
  one (`1df75ee0…`) is a four-row header marked by its first row.
- **U1a. A header the table style makes** (a `firstRow` conditional `w:tblHeader`, no row's own), where a merge
  runs out of it. **Settled 2026-11-27 by Word probe** (Jason: "do a probe where the header comes from the table style
  (firstRow) - we'd expect Word to treat it the same"; bridge set cr089-u1c, to-vm 498). Word treats it as a row's own
  `w:tblHeader`: u08, u03's table with the header the style's, repeats rows 0 to 3 on page 2, as u03 does; u09, with
  no merge, repeats row 0, as u04 does; u10, u09 with `w:tblLook` `firstRow="0"`, repeats nothing and bolds nothing,
  so the condition is what makes the header. Only row 0 takes `firstRow`'s formatting, on both pages. docx4j had
  given such a header up (since 17.2.0, where the style's `w:tblHeader` was first read); it now fits it to its merges
  as it does a row's own, and matches Word's page 2 on all three. `TableStyleConditionalWriterTest`'s T3, which had
  asserted the header given up, now asserts Word's rows.
- **U2. A missing picture** (D). Followed: its frame is left empty, at the picture's extent. From: what an image that
  can't be read gives in FOP. Word draws an empty frame with a cross and a line of text, as far as remembered.
  **Measured 2026-11-29, round cr089-brk1** (U7, p01 and p02): Word opens the document silently and draws, at the
  picture's full extent, a white fill, a 0.24 pt frame, a 14 x 16 px red cross at its top left and "The picture can't
  be displayed." (as outlines, not text); a part of no bytes the same as an absent one. docx4j's empty frame keeps
  the extent; the placeholder itself isn't drawn (not measured as wanted: content left out either way, reported).
- **U3. A floating table holding a footnote** (C). Followed: the table stays in the flow, its footnote kept, as
  `floatFloatingTable`'s other fallbacks do. Word floats it, with text beside it. Measure: Word's PDF of fixture C. If
  Word floats it, as expected, the better fix keeps the float and moves the `fo:footnote` out of it (its reference
  mark kept in the table, the footnote anchored after the float).
- **U4. A HYPERLINK field whose target is a nested field** (F). Followed: the field's text, with no link. Word, it is
  expected, evaluates the nested field and links to its result. A fixture of that shape (a nested `DOCPROPERTY`
  target) converts on HEAD as on phase 1, so the document's shape is not yet reproduced; the fixture is the empty
  `w:anchor`, which takes the same path. Measure: Word's PDF of a nested-target field, and which shape docx4j reads as
  an empty destination.
- **U5. A header taller than a page.** Word doesn't repeat it: u06 (header row 0, its merge to row 60) and u07 (61
  header rows, no merge), each 100 rows, run R00 to R99 over pages 2 and 3 in Word, after moving the table to page 2.
  FOP repeats it on every page with a row or two under it: 41 pages for each. u07 does that on HEAD too (a defect
  older than this CR), and u06, lost on HEAD (class A), does it now. Not a lost PDF; the fix is FOP's (the header's
  height is known only in layout: a header that doesn't fit a page isn't repeated), for the fork's session after
  17.3.7 (Jason: "U5 after 17.3.7"). Not measured: a header that fits a page but leaves no room for a row.
- **U6. A footnote cited in a table header row that repeats** (seen in I's document once I was fixed: fop/CR-054
  §5). **Measured 2026-11-27 by Word probe** (Jason: "run the Word probe for a footnote in a repeated table header
  now"; bridge set cr089-fn1, to-vm 500). Three tables of 100 rows over three pages, the header row citing note 1, row
  60 (page 2) note 2: f01 the row's own `w:tblHeader`, f02 the table style's `firstRow` (I's document's shape), f03
  f01 at exact height (class I's shape: lost on r101, converts on r103). Word, all three alike: the repeated header
  keeps its mark "1" on every page, and the note is laid out once, at the foot of the header's first page; page 2's
  foot holds note 2 alone, page 3 none; the numbering is unchanged. docx4j with FOP (r101 and r103 alike, so FOP's
  own behaviour, not CR-054's): the note at the foot of every page the header repeats on, so each later page holds a
  line or so less (page 2 ends at R91 where Word's ends at R92). Not a lost PDF; the fix is FOP's (a repeated header's
  footnotes are the first occurrence's, not placed again), for the fork's session: Enterprise CR-001 §6.6 item 83.
  Apache FOP does it by design (a repeated header hands its footnotes to `addTableHeaderFootnotes`, drawn on every
  page; a repeated footer's alike, unmeasured in Word), so the change is a Word rule in the fork, not an upstream fix.
  After 17.3.7, with U5 (Jason: "U6 after 17.3.7, with U5").
- **U7. A picture or a SmartArt diagram the package doesn't fully hold** (strict's `render.picture.missing` and
  `render.smartart.broken`, §9). Round cr089-brk1 (Jason 2026-11-29: "do the Word probe"), staged the same day: Word's
  saves of two earlier probes (sd01-node0-stated0, a Basic Block List; io01-fits, one PNG), each broken one way. docx4j
  on f980e7732, best-effort, before the round: s01 (the data part absent, its relationship kept) reports
  `render.smartart.no_engine` ("no drawing cache", since the cache's only pointer is in the data part); s02 (the data
  part and its relationship gone) `render.smartart.broken`; s03 (the cache not well-formed) and s04 (the cache
  absent, its relationship kept) `render.smartart.broken`, where CR-082 lays a missing cache out from the data; p01
  (the PNG part absent) `render.picture.missing`, an empty frame; p02 (the PNG part zero bytes) nothing reported, FOP
  drawing its 1 x 1 placeholder for an `fo:external-graphic` with no source ("@src missing!" at ERROR), so strict lets
  it through. Each left out is refused under strict. Measure: what Word draws for each, against s00 and p00.
  **Measured 2026-11-29** (Jason gave the VM the day and the round by name, go 481; run 06:55 to 06:58, Word
  16.0.20326.20318; both controls silent; the portfolio's reading, checked here against Word's page images). s03 and s04
  open silently, and Word's PDF is s00's below the label (about 30 px at 72 dpi, the label's descenders); its save
  writes the cache back byte for byte as s00 holds it: the cache is derived from the data, the layout and the styles.
  s01 and s02 open with Word's "Word found unreadable content" repair, and Word crashed at its save
  (mso20win32client.dll, c0000409), so neither PDF exists; s01's intact cache didn't help. p01 and p02: U2. **Followed
  since:** a cache part that can't be read, beside a data part that reads, is laid out as a diagram with no cache
  (`SmartArt`, `CACHE_UNREADABLE`; CR-082 D1's engine where it reproduces the layout, else its text, `no_engine`):
  s03 and s04 now draw as s00 does (docx4j's own s00, to the pixel below the label), nothing left out, strict
  converting them. A data part named but unreadable is `render.smartart.broken` ("whose data part can't be read"; it
  had said `no_engine`, "no drawing cache"). A picture part of no bytes is `render.picture.missing`, as an absent one
  (`AbstractWordXmlPicture`). Tests: `CachelessSmartArtTest` (a cache that can't be read laid out as Word's cache
  draws it; a data part that can't be read not drawn), `ErrorHandlingTest` (a picture part of no bytes reported and
  refused under strict). Gate: core-tests 2,814, docx4j-chart-render 368, export-fo-tests 1,135, none failed; fidelity
  b575 against b572, 0 movers, events and the 326 probes equal. Not measured: what Word draws for the repaired s01 and s02 (a set saving pdf first
  would show it, the VM suggests); a damaged layout, quickStyle or colors part; a picture whose relationship is gone
  too; a linked picture; formats other than PNG.
- **U8. A page margin in a universal measure** (round 2's J: `w:pgMar` with `w:top`, `w:right`, `w:bottom`,
  `w:left` = `10mm`, ten documents). ECMA-376 from its second edition allows a universal measure in
  `ST_TwipsMeasure`; CR-065 measured that Word 365 refuses a document whose integer attribute holds letters, and
  docx4j drops the attribute (null), which `PageDimensions` doesn't survive. Unmeasured: whether Word opens such a
  document, and if so what it reads `10mm` as (567 twips?), in a margin, the page size, an indent, spacing and a font
  size. Measure: round cr089-j1. **Measured 2026-11-29, round cr089-j1** (13 cases, go 483; read by the portfolio and
  here, from Word's saves and PDFs): Word opens every one silently and reads each measure, its save writing it as an
  integer. A millimetre is 56.7 twips, truncated: 10mm and 1cm are 567, 12.7mm 720, 148mm 8391 and 210mm 11907 (the
  exact 1440/25.4 gives 8390.55 and 11905.51; 56.7 rounded would give 8392). An inch is 1,440, a point 20, a pica
  (`pc`, and `pi` as `pc`) 240, exactly. A half-point measure is a tenth: 24pt is 48. A minus sign is dropped:
  `w:ind w:left="-0.5cm"` is 283, laid out to the right (one attribute measured; recorded as Word defect WD-005, and
  followed on Jason's "follow Word's dropped sign", 2026-11-29). **Followed since:**
  `LenientInteger.universal`, from `parseTwips`, `parseSignedTwips`, `parseHps` and `parseSignedHps` (the types whose
  schema allows a universal measure), each read reported with CR-065's per-part counts. Not measured: a negative
  hanging, first-line or right indent; a negative half-point measure; table widths (`ST_MeasurementOrPercent`);
  `.5in`, exponents, upper-case units (`10MM` is dropped, as before).

## 9. Phase 3, as built (29 November 2026)

- **The property and the setting (D1a).** `ErrorHandling` (`org.docx4j.convert.out`): `BEST_EFFORT` and `STRICT`,
  read from `docx4j.convert.out.errorHandling` (`best-effort` or `strict`, case ignored; a value naming neither is
  warned of and read as best-effort), else `docx4j.Convert.Out.Lossy=false` as strict, else best-effort.
  `AbstractConversionSettings.setErrorHandling` sets a conversion's own (a field, not one of the settings, which are
  XSLT parameters); `getErrorHandling` is that, else the property's. `Lossy` leaves both properties files, the new
  property in its place with its comment.
- **The report (D1d).** `ConversionReport`: an entry per code and detail, a repeat counted; each says whether the
  content was left out (`isLeftOut`) and whether that stops the conversion (`isFatal`), and keeps the exception that
  left it out. `AbstractExporter.export` starts a report on the settings (`getReport()`, one per conversion: the same
  settings run twice give two) and binds it to the thread for the conversion, so that the reporting points, in
  docx4j-core, docx4j-export-fo and docx4j-chart-render alike, add to it without a context passed down. Every
  `render.*` WARN line now goes through `ConversionReport.warn` (or `warnLeftOut`), which logs the same line on the
  caller's logger and adds the entry; `PictureEffects.report` and the three text-effect reporters, which log a code
  once per JVM, add it on every call, so a later document's omissions are in its report though not in the log.
- **What is left out, and what is drawn approximately (D1c).** The codes that mean content left out wherever they are
  reported: `render.element.failed`, `render.shape.child_not_drawn`, `render.shape.vml_not_drawn`,
  `render.smartart.not_drawn`, `render.smartart.no_engine` (a diagram drawn as its text), `render.smartart.broken`,
  `render.wordart.content` (WordArt left as text), `render.picture.missing`. A reporting point also says "left out"
  for a code that elsewhere means an approximation: a shape, group, canvas, VML shape, rule or group, or diagram whose
  drawing threw and so isn't drawn (`render.shape.bad_geometry` at the catch sites in `FOShapes`, `HtmlShapes` and
  `SmartArt`), and a stale diagram with `cache=ignore` (`render.smartart.stale_cache`, its extent empty). The rest are
  drawn, not as Word draws them: a shape as its box (`bad_geometry`, `unknown_preset`, `over_limit` from a geometry),
  a VML fill, line, shadow or extrusion, the `render.effect.*` codes, a picture's colour adjustments drawn as stored
  (`render.picture.*` but `missing`), WordArt's other codes, vertical text, a stale cache drawn as it is, and a VML
  picture's frame or a VML text box's shape whose drawing threw (the picture, the text, kept).
  `render.shape.vml_no_geometry` is reported as drawn (Word draws nothing either). Read so, a picture whose part
  holds no data and a diagram whose data part is missing are left out, though the package, not docx4j, is at fault:
  strict refuses them (Jason 2026-11-29, "as recommended": strict promises a whole output, whoever is at fault; Word
  shows neither, a placeholder for the picture, a repair for the diagram, §8 U2 and U7; a per-code override, D1e, is
  the way to let them through when a user asks). Round cr089-brk1 found a diagram whose cache alone is broken to be no
  loss to Word, which lays it out from its data: docx4j does so too since, and it is no longer `broken` (§8 U7). `ErrorHandling.STRICT`'s javadoc and
  the properties comment say so.
- **`isFatal(code)` (D1e).** `ConversionReport.isFatal(code)`: under strict, true for every code; an entry is fatal
  where it is left out and its code is fatal. An override by code fits there without a change to a reporting point.
- **The guard (D1b).** `TraversalUtil.CallbackImpl.step(o)`: the walk's step for one child (apply it, walk it), drawn
  out of the loop unchanged, so that a callback can wrap it. `AbstractVisitorExporterGenerator.step` guards a
  paragraph, a table, a block-level content control (`w:sdt` holding blocks), a `w:drawing`, a `w:pict` and a
  `w:object`: before it, a mark of the generator (its current block and inline, the run and paragraph properties, its
  row and cell stacks, and the last child of each node the element can write into) and of the context
  (`AbstractWmlConversionContext.mark`: text boxes, stories, tables, the cell context, the current part and the parts
  entered, the field definition level); if its conversion throws a `RuntimeException`, best-effort takes out what it
  wrote, restores both marks, logs `render.element.failed` with the element's kind and part and the exception, and goes
  on. Note numbers issued meanwhile stay issued, so the notes after keep Word's numbers. The innermost guarded element
  is the one left out: a paragraph in a cell, not its table; a drawing, not its paragraph. The table's row and cell
  exits are in a `finally` now, so a cell whose paragraph failed leaves its table as it was. FOP takes a cell, or a
  header, whose only paragraph was left out (`ErrorHandlingTest` makes a PDF of each).
- **Writers' failures.** `AbstractWriterRegistry.toNode` has always caught any exception from a writer (a table's, a
  hyperlink's, a field's, a bookmark's, a symbol's, a VML text box's), logged "Cannot convert" at ERROR, and written
  nothing for the element: a table whose writer threw was lost from the output with no code. It is now reported,
  `render.element.failed` with the writer's kind, left out, so strict refuses it; the output under best-effort is as
  before.
- **Strict.** The guard asks `isFatal`; under strict it throws `OutputIncompleteException` (a
  `Docx4JRuntimeException` carrying the entry, its cause the element's exception) at once, and an outer guard lets it
  through. Content left out at a reporting point doesn't throw there (a catch around a drawing would take it); the
  visitor delegate checks the report when the output is complete and before any of it is written
  (`ConversionReport.checkComplete`), so strict writes nothing, neither FO nor PDF nor HTML. `AbstractExporter.export`
  throws a `Docx4JException` with the entry's message (`render.element.failed: a paragraph (w:p) in
  /word/document.xml: ...`), its cause the `OutputIncompleteException`.
- **The XSLT route** (`FLAG_EXPORT_PREFER_XSL`) is as before: no guard, no refusal. Its conversion has a report too,
  which the shared reporting points fill.
- **Not in the report**, having no stable code: a chart not drawn (`ChartExNotice`), the visitor's catch-all for an
  element no exporter converts ("Need to handle"), a `w:pict` with neither text box nor picture. The info lines
  (`render.smartart.laid_out`, `no_node`) aren't reported; nor is `AllowedLayouts`' notice that its list is missing
  (each diagram reports its own `no_engine`). FOP's failures on the FO after the walk aren't caught (phases 1 and 2).
- **Tests.** `ErrorHandlingTest` (docx4j-export-fo-tests, 15): a paragraph made to fail by a font mapper that throws
  for one font once the conversion has started (left out, under best-effort, in the body, in a cell's only paragraph
  and in a header's, each through FOP to a PDF; under strict, no FO and no PDF, the message naming the paragraph, its
  cause the mapper's exception); a drawing made to fail by an image handler (the drawing left out, its paragraph kept);
  a link whose writer fails (left out and reported; strict refuses it); fixture D's missing picture (best-effort
  reports it, strict refuses it); a VML shadow drawn approximately (strict converts; reported, not left out); the
  property and a run's own setting; `Lossy=false`; a report per conversion; a code logged once per JVM
  (`render.picture.hsl`) in each of two conversions' reports; a plain document's empty report.
  `HtmlErrorHandlingTest` (docx4j-core-tests, 3): HTML writes a paragraph's element before its runs, and the paragraph
  that failed part-way is taken out whole; a cell's; strict writes no HTML.
- **Gate.** core-tests 2,814 (0 failed), export-fo-tests 1,134 (0 failed). Fidelity b573 (HEAD d6853faef with phase 3,
  on 2.12-docx4j.2) against b572 (HEAD): the four corpora's scoreboards and events equal, the 326 probes' identical,
  but for three real3 documents (144, 311 and 1,000 pages) that timed out at 120 s while the fork's corpus run and two
  Maven builds loaded the machine (load average 58 to 65); the three alone, on phase 3's classes and on b572's, give
  identical rows in 27 to 46 s each. 0 movers.
