# CR-089: a PDF not lost for one element - the failures CR-082's phase 6 found in real documents

Status: PROPOSED 2026-11-25. Drafted on Jason's word during CR-082's phase 6 ("the rest goes to a separate CR"), from
that phase's `toPDF` run over 1,208 files (`CR-082-notes/phase6-findings.md` §2, §5). Its decisions are in §5, none
taken yet. **To be reviewed**: no code before the review and Jason's decisions.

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

- **Phase 0, the measure.** The run of §1 over a sample drawn for no feature (through the portfolio, e.g. 2,000
  documents of the catalogue at random): how many documents `toPDF` loses, by class. It decides the order of the
  phases, and whether the classes above are the common ones.
- **Phase 1, docx4j's own:** the table span, the footnote in an inline, the two null parts. **Gate:** core-tests,
  export-fo-tests, the run of §1, the fidelity gate's corpora unmoved.
- **Phase 2, FOP's:** the `LMiter` case cut down and handed to the fork's session; a docx4j-side workaround only if
  one is cheap and the fork's fix is far.
- **Phase 3, D1** if Jason takes it.

## 5. Decisions (owner: Jason; recommendations)

- **D1. A document not lost for one element.** Today an exception in converting one element (a table, a drawing, a
  field) loses the whole PDF. The option: the visitor route's walk catches a `RuntimeException` from one block-level
  element, writes nothing for it (or its text alone), logs a stable code (`render.element.failed`, with the element's
  kind) and goes on, as CR-080 D9 and CR-082 D9 do for drawings docx4j can't draw. FOP's own validation failures (two
  of the classes) happen after docx4j's walk, on the FO, and need the fixes themselves. Recommendation: yes, for the
  visitor route, after phase 1, so that the classes are fixed first and the guard doesn't hide them.
- **D2. Phase 0's sample** drawn by the portfolio at random from the catalogue (not for a feature), its size Jason's.
  Recommendation: 2,000 documents.

## 6. Risks

- A guard (D1) that hides a defect: every caught failure is logged with a code, and the run of §1 counts them.
- Clamping a span changes a table's layout where docx4j's model is wrong in another way: the gate's corpora would show
  it.

## 7. Hand-offs

- The portfolio: the registry entry (docx4j/CR-089, phases 0 to 3, proposed); phase 0's sample.
- The FOP fork's session: the `LMiter` case, when cut down (phase 2).
