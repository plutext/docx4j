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
H and I are with the fork, for 2.12-docx4j.2.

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
  in FOP on the FO), so phases 1 and 2 come before 3.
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
  `isFatal(code)`, by D1a to D1e.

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
  Measure: Word's PDF of `PdfNotLostTest`'s fixture D.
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
