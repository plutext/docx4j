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
report per conversion of what was left out; strict refuses it. **Phase 5 done 2026-11-29** (Jason: "do CR-089 phase 5",
"commit"; §10): the preprocess steps guarded (D4), round 3's classes fixed in docx4j (Q, R, U, S, X, V, J2, Y) and in
the fork (T, W, in 2.12-docx4j.3); round 3 has no document lost on r106. On the way, measured in Word and followed: a
negative font size drawn at the inherited size, a half-point universal measure's sign, table widths in a unit or a
percentage (rounds cr043-d1, cr089-w1), and a cell margin's `w:start` and `w:end` (round cr089-w2). **Round 4 done
2026-11-29** (`CR-089-notes/round4-findings.md`): 50,000 documents, 19 lost (0.04 %), one a regression (Z, in CR-092's
`HiddenMarkJoin`, fixed the same day: one table context per table, CR-092 §5.1); the fork's classes to its session.
**Phase 6 done 2026-11-29** (Jason: "start phase 6"): docx4j's AA, AB, AG and AH fixed, AG as Word reads it
(round cr089-ag1, §8 U11); of round 4's 19 lost and 57 refused documents, those 5 and Z's now complete, the other 70
as they were (AC, the fork's and V2's). **AC added the same evening** (Jason: "let's fix AC"): the XML depth limit 512,
where it was 256; its document complete. **Round 5 done 2026-11-29** (`CR-089-notes/round5-findings.md`): 50,000
more on df192eb5b with r107, 12 lost (0.02 %), none a regression; docx4j's 8 in seven classes (J3, M2, S2 and X2 new
shapes of phase 5's classes; AI, AJ, AK new), Apache FOP's AD and V3, V2's two. **Phase 7 opened** for docx4j's
seven, not started (Jason: "open a phase 7 for docx4j's seven classes"); AD and V3 to the fork's session.
**Phase 7 done 2026-11-30** (852b18ee6; Jason: "start phase 7", "commit phase 7"): J3, X2, S2, AI, M2, AJ and AK,
the first four's rules from Word rounds cr089-p7 and cr089-p7b (§8 U12 to U15); gate b594 0 movers; round 5's 8
docx4j lost complete. Then (2026-11-30, Jason's rulings, round cr089-p7c): a `w:sectPr` with no `w:pgSz` or `w:pgMar`
is Letter and 1440, as Word reads it, whatever docx4j's properties; with no `w:sectPr` at all, the properties, as
before (Word: the machine's). **Phase 8 done 2026-11-30** (Jason: "do 1 and 2, defer 3 for later", "commit phase
8"): the report and strict's refusal name the document's producer, a suspected cause where it isn't Microsoft
Office; the rounds' producers tallied (`CR-089-notes/producers.md`). **Round 6 done 2026-11-30**
(`CR-089-notes/round6-findings.md`): 50,000 more on 339fb2e93 with 2.12-docx4j.3 at cc2465b9a (r108), 5 lost
(0.01 %), none a regression; none of round 5's classes recurs but V2 (1); docx4j's 4 in four new classes (AM, AN, AO,
AP), two of them out of heap; the guards caught AQ and AR. **Phase 9 opened** for AM, AN, AO, AP, AQ and AR
(Jason: "yes to all 3 decisions"); Word round cr089-p9 measured AM, AP, AQ and AR (§8 U16 to U19). **Phase 9 started
2026-11-30** (Jason: "commit and start phase 9; hold off on fixing AR for now. include the number formatter's second
defect (the sign and zero) in phase 9"): AR held, AQ2 added. Then Word was seen to ignore `xsi:nil` on every element
tried (§8 U20), and AR's hold lifted: an `xsi:nil` filter at load, in phase 9 (Jason: "xsi:nil : build the filter in
phase 9"). **Phase 9 done 2026-11-30** (5636c75d7; Jason: "do phase 9", "commit"; §11): gate b597 0 movers; round 6's six
docx4j documents complete under strict; Word's probes matched. **Round 7 done 2026-11-30**
(`CR-089-notes/round7-findings.md`): 50,000 more on e10905fda with 2.12-docx4j.3 at cc2465b9a (r108), 4 lost (0.01 %),
none a regression (none phase 9's); none of round 6's classes recurs; V2 (2); docx4j's 2 in two new classes (AS, phase
0's G in a text box's table; AV, a WMF's inverted bitmaps, a timeout); the guards caught AT (a comma-decimal numeric
picture) and round 5's U2 again (LibreOffice). **Phase 10 opened 2026-12-01** for AS and AV, not started; AT's Word
probe first; U2 not pursued (Jason: "commit; open phase 10; AT: run a Word probe; U2: ignore for now, that is an ancient
version of LibreOffice"). AT's Word rounds cr089-at1 and cr089-at2 (§8 U21): Word reads a formula's numbers and its
`\#` picture by the machine's separators, never the document's. **AT's rule decided and AT in phase 10** (Jason, on
Fable's reading: "yes to all 3; also address its 3 smaller points"): the document's recorded symbols with Word's
algorithm, the host's locale never the default. Then U21's unmeasured list measured (rounds cr089-at3 and cr089-at4;
Jason: "we should measure the things listed in the CR as unmeasured", "do the follow up probes"), and four rulings
into phase 10 (Jason: "yes to all 4 decisions"): a recorded decimal `/` fails every formula as Word does; U+2019
groups; a date picture's names in the run's language; a date with no picture in the document's default language.
**Phase 10 started 2026-12-01** (Jason: "start phase 10"): AS, AV, AT, the date rulings and `w:dirty` built and
committed (§12; gate b598 0 movers; round 7's AS, AV and AT documents complete under strict; Jason: "commit"); AV's two
follow-ups added to it the same day (Jason: "let's handle Top-down bitmaps", "SRCPAINT let's do (b) as part of phase
10"), then 1-bit bitmaps and a SRCAND onto nothing as Word draws them (Word rounds cr089-av1, av1x and av2x, §8 U22;
Jason: "read 1-bit SRCCOPY bitmaps in their own colours", "Replace ruling 2 with Word's rule as recommended",
"Coloured SRCAND bitmaps drawn onto blank space: match Word"). **Phase 10 done 2026-12-01** (Jason: "commit"; §12;
gates b599 and b600 0 movers). **Round 8 done 2026-12-01** (`CR-089-notes/round8-findings.md`; Jason: "do round 8"):
50,000 more on 25c60411f with 2.12-docx4j.3 at cc2465b9a (r108), 4 lost (0.01 %), none a regression and none
docx4j's: three the fork's layout in three new classes (AW, its soft-return line merge; AX, a float restart past a
block's children; AY, an inline text box holding a table), each lost on .2 alike and converted by Apache FOP 2.12; V2
(1). None of round 7's classes recurs; the guards caught nothing. **Round 9 done 2026-12-01**
(`CR-089-notes/round9-findings.md`; Jason: "do round 9"): 50,000 more on 82600725b with 2.12-docx4j.3 at fd9e74812
(r109, round 8's AW, AX and AY fixed), 5 lost (0.01 %), none a regression: AZ, docx4j's (a default style with no
name, an NPE in a debug message before the conversion starts); BA, the fork's (its unequal-column balancer restarting
from no position; Apache FOP 2.12 converts it); V4, an RGBA PNG with a `tRNS` chunk (xmlgraphics-commons); V2 (2, a
TIFF seen in four documents since round 5). The guards caught round 5's AL and U2 again.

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
  **Round 4, 2026-11-29** (Jason: "let's do a 50,000 document sample, in strict mode, against 2.12-docx4j.3-SNAPSHOT";
  `CR-089-notes/round4-findings.md`): a fresh draw of 50,000 (seed 2026112904, disjoint from the earlier 31,000), on
  f2de48f1e (phases 1 to 5) with r106. 49,924 complete; 57 refused, all converted by best-effort (43 a linked
  picture); 19 lost (0.04 %, Wilson 95 % 0.02 to 0.06 %). **One is a regression: Z**, a 33,048-cell table that
  CR-092's `HiddenMarkJoin` (unreleased) walks once per cell, a timeout where 17.3.7 takes 16 s (one context per table
  converts it in 17.5 s). The rest are lost on 17.3.7 too: AD, FOP's footnote page breaking (7); V2, a truncated PNG
  or a TIFF xmlgraphics can't read (3); AE, FOP's float layout (2); AF, complex-script glyph positioning (2); T2, the
  fork's line layout (1); AA, a paragraph's 16,383 breaks (a timeout, `isTrailingBreak`); AB, a relationship cycle
  (`PartialDeepCopy`'s stack); AC, content controls nested past the parser's limit. Of the 15 that fail in FOP, 7
  convert on Apache FOP 2.12. The walk's guard caught two more classes, each a loss 17.3.7 hid or suffered: AG, a
  `w:tblStyle` naming a non-table style (the table dropped silently on 17.3.7), and AH, a main part at the package's
  root whose relationships are never read (`PartName.getRelationshipsPartName`), so its styles, headers and pictures
  are missing.
  **Round 5, 2026-11-29** (Jason: "let's do another 50,000 document sample, in strict mode, against
  2.12-docx4j.3-SNAPSHOT"; `CR-089-notes/round5-findings.md`): a fresh draw of 50,000 (seed 2026112905, disjoint from
  the earlier 81,000), on df192eb5b (phases 1 to 6, Z, AC) with r107. 49,931 complete; 57 refused, all converted by
  best-effort (38 a linked picture); 12 lost (0.02 %, Wilson 95 % 0.01 to 0.04 %), none a regression (each lost the
  same way on 17.3.7 and on Apache FOP 2.12). None of round 4's docx4j classes recurs. Four are new shapes of phase 5's
  classes, each fix having closed the shape it was shown: J3, a `w:pgSz` with no size; X2, a page break in a footnote
  (2); S2, a hyperlink relationship to a fragment with no `TargetMode`; M2, a `w:sym` of U+001E, which XML can't hold.
  Three are new: AI, footer parts whose root is `w:hdr`; AJ, the last section's `w:sectPr` in the last paragraph and
  none in the body, which `getSectPrs` drops from its list (since 8.x); AK, a timeout in POI's WMF poly-polygon (an
  `Area` XOR of 2,672 polygons, the wrong fill under WINDING besides). The rest are FOP's: AD (1, Apache FOP's shape),
  V3 (an RGB PNG carrying a CMYK profile, which FOP's raw PNG path reads as four components) and V2's two. The guards
  caught two more, both lost on 17.3.7: AL, a VML size with a decimal comma (PHPWord), and U2, LibreOffice's
  `o:spt="ole_rId1"`, which makes each header holding it unreadable (U's general case, unbuilt).
  **Round 6, 2026-11-30** (Jason: "do round 6"; `CR-089-notes/round6-findings.md`): a fresh draw of 50,000 (seed
  2026113006, disjoint from the earlier 131,000), on 339fb2e93 (phases 1 to 8) with 2.12-docx4j.3 at cc2465b9a (=
  r108). 49,933 complete (three of them out of heap in the run, in the JVM a timed-out conversion kept running in,
  and complete alone); 62 refused, all converted by best-effort (40 a linked picture); 5 lost (0.01 %, Wilson 95 %
  0.004 to 0.02 %), none a regression (each lost the same way on 17.3.7 and on Apache FOP 2.12). None of round 5's
  classes recurs but V2 (a TIFF). docx4j's four are new: AM, a body with no paragraph (refused since 2013); AN, an
  EMF+ dashed pen whose dash pattern POI's `HemfPlusPen` takes as lengths, not pen widths (some 200,000 dashes a
  shape, out of heap in Batik's stroker); AO, a compound text outline (CR-083's `Area` bands on a run's glyphs, one
  SVG path of 120 MB, out of heap); AP, a text box 4.9 pt wide holding 530,000 characters of white text (a timeout in
  FOP's breaking of docx4j's container). The guards caught two more: AQ, a number format with sections
  (`positive;negative;zero`, which docx4j's formatter has never read; 22 fields, left out silently on 17.3.7), and AR, Apache POI's `<w:t xsi:nil="true"/>` (125 paragraphs left
  out, the document lost on 17.3.7).
  **Round 7, 2026-11-30** (Jason: "do round 7"; `CR-089-notes/round7-findings.md`): a fresh draw of 50,000 (seed
  2026113007, disjoint from the earlier 181,000), on e10905fda (phases 1 to 9) with 2.12-docx4j.3 at cc2465b9a (=
  r108), the harness now ending a JVM after a timeout and starting its slice again (round 6's artefact). 49,956
  complete; 40 refused, all converted by best-effort (29 a linked picture); 4 lost (0.01 %, Wilson 95 % 0.003 to
  0.02 %), none a regression (each lost the same way on 339fb2e93, on 17.3.7 and on Apache FOP 2.12). None of round
  6's classes recurs; V2 twice (TIFFs). docx4j's two are new: AS, a bookmark before a table cell's paragraph in a
  text box (`BookmarkMover` leaves it, being inside the anchor's paragraph, and phase 1's fix for G sees the cell's
  placeholder `w:tc`, not an `fo:table-cell`: an `fo:inline` FOP refuses); AV, a WMF whose `SRCINVERT` bitmaps
  docx4j's copy of POI's `HwmfGraphics` draws with `AlphaComposite.SRC_IN`, which Batik writes as a `BackgroundImage`
  filter that FOP rasterises (a timeout). The guards caught two: AT, a numeric picture in a comma-decimal locale's
  form (`#.##0,00`, a Lithuanian document; one field, left out silently on 17.3.7, the old formatter failing too), and
  U2 again (LibreOffice 7.6's `o:spt="ole_rId1"`; lost on 17.3.7).
  **Round 8, 2026-12-01** (Jason: "do round 8"; `CR-089-notes/round8-findings.md`): a fresh draw of 50,000 (seed
  2026120108, disjoint from the earlier 230,000 and phase 6's AH list), on 25c60411f (phases 1 to 10) with
  2.12-docx4j.3 at cc2465b9a (= r108). 49,955 complete; 41 refused, all converted by best-effort (35 a linked
  picture); 4 lost (0.01 %, Wilson 95 % 0.003 to 0.02 %), none a regression (each lost the same way on e10905fda and
  on 17.3.7 with .2). None is docx4j's: AW, AX and AY are the fork's (each converts with Apache FOP 2.12): AW, an index
  past the end in its `WordLineLayoutManager.afterLineBreaks` (fop/CR-024 phase B's soft-return merge; a paragraph of
  paired `w:br`); AX, `LMiter.next` past a block's children in a restart under `handleFloatLayout` (phase 0's B and
  round 4's AE in another shape); AY, a null parent area for an inline text box's table (`InlineLayoutManager.
  addChildArea`). V2 once (an LZW TIFF). None of round 7's classes recurs (AS, AV, AT); the guards caught nothing.
  The three to the fork's session with their FO for a reading (Jason: "commit and Send AW, AX and AY to
  the fork for a reading").
  **Round 9, 2026-12-01** (Jason: "do round 9"; `CR-089-notes/round9-findings.md`): a fresh draw of 50,000 (seed
  2026120109, disjoint from the earlier 280,000 and phase 6's AH list), on 82600725b with 2.12-docx4j.3 at fd9e74812
  (= r109: fop/CR-065 to CR-067, round 8's AY, AW and AX). 49,949 complete; 46 refused, all converted by best-effort
  (36 a linked picture); 5 lost (0.01 %, Wilson 95 % 0.004 to 0.02 %), none a regression (each lost the same way on
  25c60411f with r108 and on 17.3.7 with .2). AZ, docx4j's: a default table style with no `w:name` (schema-valid; a
  generator's package), whose debug message `StyleDefinitionsPart.getDefaultStyle` builds whether or not debug is on:
  an NPE from `FOSettings.setOpcPackage`, before any guard; given a name, the document converts, and 643 of the 645
  documents holding a nameless style convert (only a default one reaches the line); fixed 2026-12-02, with
  `NamelessDefaultStyleTest` (round9-findings §6). BA, the fork's:
  `RestartAtLM.getRestartAtLM` with no position under `UnequalColumnBalancer.readAgain` (fop/CR-026 phase B, AY's
  balancer), in WPS Office's two columns one twip apart (written as unequal widths since the renderer balances;
  marked equal, the document converts; read by the fork 2026-12-02: fop/CR-068's shape, Enterprise CR-001 §6.6
  item 101, building on Jason's word). V4, an RGBA PNG carrying the `tRNS` chunk the PNG specification forbids for
  it, which xmlgraphics-commons' raw PNG loader refuses (ImageIO fails on it too; the picture reads without the
  chunk; fixed 2026-12-02, the chunk dropped from the copy FOP reads, beside class V's text chunks). V2 twice, the
  very TIFF of round 5's and round 8's. None of round 8's classes recurs; the guards caught AL
  (from a second producer, unnamed) and U2 (LibreOffice 7.6.1.2 again).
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
  **Started 2026-11-29** (Jason: "do phase 5"). **D4 built**, then **Q, R, U, S, X** and **V** (V turned out to have a
  docx4j-side remedy that changes nothing drawn, so docx4j carries it and the fork has it for the record); **J2 and
  Y wait on Word round cr089-p5** (staged, VM go 535); **T and W** went to the fork's session with their FO. §10.
  **J2 and Y built the same day**, after round cr089-p5 (VM go 486, 10 of 10 silent): an absent margin is 1440 twips;
  a merge that narrows ends where it narrows (§8 U10). **T and W fixed in the fork** (r106, fop/CR-058 and CR-059),
  gated: round 3 has no document lost on r106. A negative font size, found on the way, drawn at the inherited size.
  Table widths in a unit or a percentage read as Word reads them (rounds cr043-d1 and cr089-w1; Jason: "follow
  Word"), and a cell margin's `w:start` and `w:end` over `w:left` and `w:right` (round cr089-w2).
- **Phase 6, round 4's docx4j classes** (opened 2026-11-29, Jason: "yes" to "open a phase 6 for AA, AB, AG and AH";
  started the same day, Jason: "start phase 6"; `CR-089-notes/round4-findings.md` §4 to §6). **AA**, `isTrailingBreak` (and the leading readers beside
  it) collecting a paragraph's leaves once per break, quadratic in a paragraph's breaks: once per paragraph. **AB**,
  `PartialDeepCopy.deepCopyRelationships` following a relationship cycle to a `StackOverflowError`, which D4's guard
  doesn't catch: each part copied once. **AG**, a `w:tblStyle` naming a style that isn't a table style (a character
  style, the paragraph style Normal), which `StyleUtil.apply` refuses and the walk's guard leaves out: read as no
  style, after a Word probe of what Word reads. **AH**, a main part at the package's root, whose relationships part
  `PartName.getRelationshipsPartName` names with a leading slash the part store doesn't use, so the package loads as
  its main part alone: the name in the form it was given (the `io3` load path: Fable, CLAUDE.md). Round 4's **Z** (a
  regression in CR-092's `HiddenMarkJoin`, unreleased) was fixed ahead of this phase, before 17.3.8 (Jason: "yes"; one
  `TableContext` per table, not per cell; CR-092 §5.1); **AC** (content controls nested past the parser's limit) waits
  on a Word probe; the fork's **AD, AE, AF, T2** and **V2** went to its session with their FO. **Gate:** core-tests,
  export-fo-tests, the fidelity corpora unmoved, and round 4's 19 lost and 57 refused documents run again.
  **AA, AB and AH done** (findings §6): AA's document converts under strict in 27 s (293 s before, at the limit), by
  a paragraph's leaves read once (`XsltCommonFunctions.ParagraphLeafIndex`, kept by the visitor for the paragraph
  it is in); AB's in 2.9 s, each part's relationships copied once; AH's loads as 160 parts where it loaded as 1, and
  the catalogue's 287 such documents on disk as 5,661 parts where they loaded as 288 (`PartName.
  getRelationshipsPartName` answering in the form it was given; a Fable pass in its own worktree, as CLAUDE.md asks
  for the `io3` path). **AG** measured on Word round cr089-ag1 (§8 U11) and followed: a `w:tblStyle` naming no
  table style is read as naming none, the table taking the default table style
  (`PropertyResolver.getTableStyleIdOf`, and `TableContext.namesStyle()` false for it). docx4j had three readings
  where Word has one: it left out a table naming a character or paragraph style that held properties, drew one naming
  an empty one with no table style at all, and gave a missing id the built-in Normal Table whatever the default.
  **Gate passed:** b590 against b589 (both on r106): 0 movers, every event count equal, the four corpora and the 325
  probes identical; core-tests 2,849 and export-fo-tests 1,170, none failing. Round 4's 76 documents run again on it:
  AA's (30 s), AB's, AG's two, AH's and Z's complete under strict, the other 70 as in round 4.
  **AC, added the same evening** (Jason: "let's fix AC"; findings §6): Word wrote the document itself (its
  `app.xml`; a weekly menu edited from its template), 140 inline content controls nested in one paragraph, element
  depth 285, so no probe was needed. `XmlParserLimits`' default is 512, where it was 256, chosen from docx4j's own
  depths on a 1 MB stack, every stage and route: such content controls pass to depth 606 (the save overflows at
  806); nested tables, the deepest recursion, overflow at 605 and pass at 515. The document converts under strict in 3.3 s. Gate b592 against
  b590 (r106): 0 movers, every event count equal, the corpora and the probes identical; core-tests 2,850 and
  export-fo-tests 1,170, none failing. The fork's r107 was merged into 2.12-docx4j.3 the same evening (Jason:
  "merge"; gate b591, findings §4), so of round 4's 19 lost, 15 now convert on unreleased branches (docx4j's Z, AA,
  AB and AC; the fork's 11); V2's three (two truncated PNGs, a TIFF ImageIO can't read) and `cb56cc892d…` (FOP's own
  glyph positioning) remain.
- **Phase 7, round 5's docx4j classes** (opened 2026-11-29, not started; Jason: "open a phase 7 for docx4j's seven
  classes"; `CR-089-notes/round5-findings.md` §4, §6). Four are second shapes of phase 5's classes, so each fix here
  closes the class where it can, not just the shape shown. **J3**, a `w:pgSz` with no `w:w` or `w:h`
  (`PageDimensions`' NPE): filled as Word reads it, on the section's own copy, as J2 fills an absent margin; a Word
  probe first (no width, no height, neither). **X2**, a page break in a footnote, written as the block-in-inline idiom
  FOP refuses under `fo:footnote`: `handleBr` writes in a note what Word draws there for a page or column break, as it
  writes U+2028 for a line break; a Word probe first. **S2**, an internal relationship whose target is a fragment
  (`#'SECCIÓN C'!A1`), which `RelationshipsPart.getPart` resolves as a part name and `PartName` refuses:
  answered null as no target and an absolute one are (S). **AI**, footer parts whose root is `w:hdr`, cast to `Ftr`
  in `walkStories`: read as the part's own kind (`CT_HdrFtr` is one content model), after a Word probe of this
  package and of a header holding `w:ftr`. **M2**, a `w:sym` of U+001E written as `&#30;`: a character XML 1.0 can't
  hold, left out and reported, or drawn as Word draws it (a probe), with a guard where docx4j's FO is serialized, so
  that M's class is closed at every source. **AJ**, `ConversionSectionWrapperFactory.getSectPrs` moving the last
  paragraph's `w:sectPr` to the body, where the body has none, and dropping it from its list (the list one short, an
  IOOBE for two sections or more; since 8.x): kept. **AK**, a WMF poly-polygon XORed into an `Area` polygon by
  polygon (2,672 polygons, a timeout): one path of all the polygons with the fill mode's winding rule, as GDI fills
  them, which under WINDING also corrects the fill; docx4j's copy of POI's `hwmf`, so the change is told to POI, and
  checked on the corpora's metafiles. Not in this phase: AL (a VML size with a decimal comma) and U2 (U's general
  case in `JaxbXmlPart`), both caught by the guards, and the FOP side (AD, V3 to the fork; V2 set aside). **Gate:**
  core-tests, export-fo-tests, the fidelity corpora unmoved, and round 5's 12 lost and 57 refused documents run again.
  **Started 2026-11-29** (Jason: "start phase 7"), with Word rounds cr089-p7 and cr089-p7b (§8 U12 to U15; p7's five
  note cases were repaired for a fault in the package, its settings naming separators of the kind of note it lacked,
  and ran again clean as p7b). **All seven built the same evening:** **J3** an absent `w:w` read as 12240 twips and an
  absent `w:h` as 15840, each on its own, on `PageDimensions`' own copy (U12); **X2** a page or column break in a
  footnote or endnote drawn as a line break (`handleBr`: U+2028 in a footnote, the line-break block in an endnote,
  where it had broken the page; U13); **S2** `RelationshipsPart.getPart` null for a target that is no URI or names a
  place in its own part (`#…`); **AI** `FooterPart` and `HeaderPart` taking the other kind's root as their own
  (`resolveOtherRoot`, the content moved, a save writing the part's own root; U14); **M2** a `w:sym` of U+001E as
  `w:noBreakHyphen` is written, U+001F as `w:softHyphen`, another control character a no-break space, reported
  `render.symbol.control` (U15), and a last guard where the FO is read (`AbstractFOExporter.xmlCharactersOnly`): any
  character XML 1.0 can't hold taken out, reported left out (`render.text.unwritable`); **AJ** `getSectPrs` keeping
  the moved `w:sectPr` (one line); **AK** `WmfPolyPolygon.getShape` one path of the polygons with the fill mode's
  winding rule (the real WMF 0.05 s, where it ran past 120 s; 1,200 overlapping squares under 1 s, where they took
  50 s; under WINDING an overlap now filled, as GDI fills it). Tests: `PdfNotLostTest` (J3, X2, S2, AI, M2, AJ),
  `HeaderFooterRootTest` (3), `WmfPolyPolygonTest` (3), `XmlCharactersOnlyTest` (3); the ten that test a fix fail on
  df192eb5b. **Gate passed:** b594 against b593 (df192eb5b on r107, a fresh control; b593 against b592 also 0): 0
  movers, every event count equal, the four corpora's scoreboards and the 325 probes identical; core-tests 2,856 and
  export-fo-tests 1,179, none failing. Round 5's 69 problem documents again under strict: the 8 docx4j lost complete
  (AK's in 0.2 s), the 57 refused as they were, the 4 FOP's (AD, V3, V2's two) lost as before. **Then, 2026-11-30**,
  on Jason's rulings ("No w:pgSz at all: draw a Letter page, like Word"; "No w:pgMar: 1440 twips, like Word") and
  round cr089-p7c (U12): a `w:sectPr` with no `w:pgSz` a Letter page and with no `w:pgMar` margins of 1440, whatever
  docx4j's properties, which now set a new page; a body with no `w:sectPr` at all on the properties, as before, Word
  taking that page from the machine (j09, A4), the conversion's stand-in `w:sectPr` carrying them. Tests:
  `AbsentPageSetupTest` (6), `PdfNotLostTest` (a case each in J2 and J3, and a body with no `w:sectPr`); core-tests
  2,862 and export-fo-tests 1,180, none failing. Not gated: none of the gate's 881 documents (Word's re-saves) lacks
  a `w:sectPr`, `w:pgSz` or `w:pgMar`. **Committed 2026-11-30** as 852b18ee6 (Jason: "commit phase 7").
- **Phase 8, the producer named** (Jason, 2026-11-30, on round 5's AL and U2: "I'm wary of making changes to
  accommodate broken producers (though we do handle some very common poorly behaved stuff in mce pre-processor).
  Better for an error to finger the producer (eg "suspected cause PHPWord"). For cases like this, we should gather
  more data, so that later, we can decide whether a fix is worth it"; "do 1 and 2, defer 3 for later"). **1.** The
  conversion's report names the document's producer, as its `docProps/app.xml` states it (Application and
  AppVersion, `ConversionReport.getProducer`, read when the conversion starts and never failing it); strict's
  refusal ends with it, a suspected cause where it isn't Microsoft Office (`" (suspected cause: PHPWord, the
  document's producer per its docProps/app.xml)"`; for Word, `" (the document's producer: Microsoft Office Word
  16.0000, per its docProps/app.xml)"`: a document Word wrote that docx4j can't convert is more likely docx4j's
  defect), at every refusal (the walk's guard, a preprocess step, the FO's characters, `checkComplete`: the message
  takes the note from the report bound to the thread); best-effort logs one line when something was left out,
  naming it. A document naming none (no app.xml, or no Application: 3,075 of the rounds' 130,000, one in 42) says
  nothing.
  **2.** The producers of the rounds' documents (`CR-089-notes/producers.md`, generated by
  `~/fidelity-cr030/tools/cr089-strictbatch/producers.py` from each round's draw, StrictBatch's outcomes and its
  findings; regenerated after each round): over rounds 2 to 5's 130,000 documents, per producer, the documents and
  the lost, refused and caught among them, and the problem documents one a line. **3.** (deferred) a load-survey
  scan per candidate shape, by producer and version (about 10 to 20 minutes over the 3.72 million, 8 to 12 at once;
  a scanner for U2's shape written and timed, not run). AL and U2 themselves are not fixed: Word's reading of AL is
  measured (round cr089-al1), reported only. Tests: `ConversionReportProducerTest` (6), `PdfNotLostTest`
  (`theRefusalNamesTheProducer`).
- **Phase 9, round 6's classes** (opened 2026-11-30; Jason: "yes to all 3 decisions": commit round 6, open a phase
  for AM, AN, AO and AP, and AQ and AR, Word probes first for AM, AP, AQ and AR; `CR-089-notes/round6-findings.md` §4
  to §6). Word round cr089-p9 measured the four (§8 U16 to U19). **Started 2026-11-30** (Jason: "commit and start
  phase 9; hold off on fixing AR for now. include the number formatter's second defect (the sign and zero) in phase
  9"). **AM**, a body with no paragraph, which `AbstractWmlExporter.preprocess` refuses ("MainDocumentPart empty",
  since 2013): one page of the section's size, its headers and footers drawn, as Word draws it (U16); an empty
  `w:body` on the default page, as a body with no `w:sectPr` is now. **AN**, an EMF+ pen's dash pattern, which docx4j's
  copy of POI's `HemfPlusPen.applyObject` hands to the stroke as lengths (dashes of 8 units on a pen 9,534 wide, some
  200,000 a shape, out of heap in Batik's stroker): the pattern and its offset in pen widths, as GDI+ reads them,
  with a floor on a dash's length; POI's own code is the same, so the change is told to POI, and checked on the
  corpora's metafiles. **AO**, a compound text outline, whose bands `ShapeRenderer.band` builds by `Area` arithmetic
  on strokes of a run's glyphs (a 120 MB path, out of heap): drawn more cheaply (each band a stroke clipped inside or
  outside the glyphs, or the outline flattened first), checked on the gate's WordArt documents, and a size guard on
  the path docx4j writes (left out and reported over a limit). **AP**, a text box too small for a line (4.9 by
  7.65 pt with its insets; 530,000 characters, a timeout in FOP's breaking of docx4j's container): its text not
  written, the box drawn, as Word draws it (U17); which dimension decides is unmeasured, so the rule is the line's: no
  text where the box's inside can't hold one line's height or one character's width. Word's clipping of a bigger
  box's overflow (U17's control) is not in this phase. **AQ**, a number format with sections
  (`positive;negative[;zero]`), which `FormattingSwitchHelper` has never read (it takes the format as one pattern and throws at the
  negative's `(`), reached since CR-067 evaluates a field with an empty cached result: each section chosen by the
  result's sign and formatted alone, the negative's on the magnitude, a missing zero section the positive's, `''`
  empty text (U18). **AQ2**, the formatter's sign and zero without sections (U18: `$#,##0.00` gives `$-1,234.50` and
  `$   0.00` in Word, `-$1,234.50` and `$.00` in docx4j, whose "uniform filler" makes the `0` before the point a `#`):
  the sign before the first digit, each `0` a digit and each `#` with no digit a space (the comma with them), as Word
  writes them. **AR**, `<w:t xsi:nil="true"/>` (Apache POI), measured (U19: Word reads it as `<w:t/>`), first held
  (Jason: "hold off on fixing AR for now"), then **in, by an `xsi:nil` filter** (Jason: "xsi:nil : build the filter
  in phase 9"), after Word was seen to ignore `xsi:nil` on every element tried (U20, rounds xsinil-w1 and cr089-nil1):
  the attribute hidden from JAXB as a part is read (a `StreamReaderDelegate` in `JaxbXmlPart.inputStreamToXSR`,
  beside `McBranchSdt.wrap`, which serves the direct and the mc-preprocess routes; the binder route, which parses to
  a DOM, the attribute removed there), so that every element reads as Word reads it. Besides AR's paragraphs, this
  keeps the content docx4j loses at load under a nil `w:t`, `w:tbl`, `w:tc`, comment or style, and the PDF a nil
  `w:tbl` or style loses whole (cr089-nil1's n04, n07); a docx4j save then writes no `xsi:nil`, as Word's doesn't.
  The portfolio's survey of other readers (Jason: "something for portfolio to consider for text extraction
  handling") found the schema-binding ones (docx4j, docx4j-tika, POI's extractor, the python port) dropping a nil's
  content, the other 25 keeping it. **Gate:** core-tests, export-fo-tests, the fidelity corpora unmoved, round 6's 5
  lost and 2 caught documents run again (AR's now complete), and the xsi:nil probes (xn0 to xn4, n00 to n09) read as
  Word's PDFs. **Done 2026-11-30** (5636c75d7; Jason: "do phase 9", "commit"; §11): AP's rule is the height's alone, under
  a 1 pt line (the width doesn't decide: corpus document 4083's check marks), and AQ2 changes ten of
  `FormattingSwitchHelperNumericTests`' expectations to Word's spaces; gate b597 0 movers; round 6's six docx4j
  documents complete under strict, V2's lost as set aside; q00 to q03 and the nil probes as Word's.
- **Phase 10, round 7's classes** (opened 2026-12-01, started the same day, Jason: "start phase 10"; **done** the same
  day, §12, Jason: "commit"; Jason: "commit; open phase 10; AT: run a Word
  probe; U2: ignore for now, that is an ancient version of LibreOffice"; `CR-089-notes/round7-findings.md` §4 to §6).
  **AS**, a bookmark before a table cell's paragraph in a text box (phase 0's G one level down): `BookmarkMover`
  treating `w:txbxContent` as a block container of its own (the anchor's paragraph set aside while in it and restored
  after, not set to null), so that the bookmark moves into the cell's first paragraph as in the body; or phase 1's
  fallback for G taking the cell's placeholder `w:tc` as a parent that takes only blocks; or both. A bookmark is
  invisible, so no Word probe; the test is round 7's probe (a body cell, a text box, a cell in a text box). **AV**, a
  WMF's `SRCINVERT` bitmaps, which docx4j's copy of POI's `HwmfGraphics` draws with `AlphaComposite.SRC_IN`, written
  by Batik as a `BackgroundImage` filter that FOP can draw only by rasterising (a timeout): either drawn without a
  composite that needs the background (a fidelity change, checked on the corpora's WMFs with raster operations), or a
  guard on the SVG docx4j writes (left out or drawn plain, and reported), as AO's path guard; POI's code is the same,
  so a note to POI if the drawing changes, on Jason's word. **AT**, a numeric picture in a comma-decimal locale's form
  (`#.##0,00`, the document's `w:decimalSymbol` `,`): a Word probe first, the picture and a formula's numbers with
  `w:decimalSymbol` each way, under the VM's own regional settings and under a comma-decimal one; AT's rule, and
  whether it is in this phase, on Jason's word after it. Until then the field is left out and reported. **U2** not
  pursued (round 7's from LibreOffice 7.6, round 5's from 24.2). **AV's follow-ups** (Jason, 2026-12-01, after AV was
  built: "let's handle Top-down bitmaps", "SRCPAINT let's do (b) as part of phase 10"): a top-down DIB drawn (POI's
  `getBMPData` refused a negative height), and SRCPAINT with SRCAND by option (b), a SRCAND mask and a SRCPAINT picture
  over the same place recognised as a pair and drawn once with the mask as the picture's alpha, a lone SRCAND with its
  white transparent and a lone SRCPAINT with its black transparent (§12, AV). **And, after them** (Jason, 2026-12-01: "read
  1-bit SRCCOPY bitmaps in their own colours; do the word probe to settle the logo of 150 mask-and-picture pairs. use
  the text colour like word when colouring a 1-bit bitmap copy"): a 1-bit DIB drawn by StretchDIBits in its own colour
  table under SRCCOPY too; a 1-bit bitmap copied by BitBlt or StretchBlt in the text colour (0 bits) and the background
  colour (1 bits), not the pen's; and a Word probe (round cr089-av1) for the logo a mask, an all-black SRCPAINT and the
  picture as SRCAND turned black. Round cr089-av1 (and av1x, the logo's own document) then confirmed the first, narrowed the second and
  settled the logo: a 1-bit DIB is drawn in its own colour table by every record but WMF's `DIBBITBLT` and
  `DIBSTRETCHBLT` with a black-then-white table, which take the text and background colours; Word plays a metafile's
  raster operations onto a near-black key surface, see-through where it stays that colour, so a coloured SRCAND onto
  nothing draws nearly black; the logo's sequence is black in Word too (in its document, an unused first-page header).
  **Ruled** (Jason, the same day: "Replace ruling 2 with Word's rule as recommended; Coloured SRCAND bitmaps drawn onto
  blank space: match Word"): Word's 1-bit rule in place of the text colour for every copy, and a coloured SRCAND drawn
  as Word draws it where the metafile has painted nothing beneath.
  **AT decided 2026-12-01**, after rounds cr089-at1 and cr089-at2 (§8 U21) and Fable's reading of them (Jason: "ask
  fable what it thinks. this has implications for portfolio's text extraction stuff"; then "yes to all 3; also
  address its 3 smaller points": the rule, AT in this phase, U21 committed with it). **The rule**, D18 kept and
  carried through:
  - *The symbols.* One triple, decimal, group and list, read once per document and used by the formula's parser, by
    the `\#` picture of every field (`=`, MERGEFIELD, DOCPROPERTY, REF, SEQ, PAGE and the rest, all through
    `FormattingSwitchHelper`), and by `NumberExtractor`: the decimal and the list separator the document's
    `w:decimalSymbol` and `w:listSeparator` (Word writes the saving machine's on every save, U21), else `.` and `,`;
    the group separator the other of `.` and `,`, with U+00A0 and U+202F also taken as grouping, in an operand and in
    a picture (written as typed). The run's language no longer chooses the output's symbols, and the JVM's default
    locale is never a fallback (the conversion's host is not the document's machine; the ports must agree). A
    setting overrides the triple (a property and the conversion's settings), `host` an explicit choice of the JVM's
    locale; `docx4j.Fields.Numbers.DecimalSymbol` becomes its decimal part. A language table (the group separator
    of the document's language, Windows' values) was weighed and not taken: the language is Office's editing
    language, not the regional format; for AT it gives lt-LT's `15060.240,96`, where the document's own picture and
    operands group with `.`; and the space-grouping authors it would serve type the no-break space, now read.
  - *Word's algorithm* (U21), with the triple for the machine's separators: an operand's group separator dropped
    where 3 or more digits follow it, a syntax error where 1 or 2 do, any other separator character a syntax error;
    with no picture, the most decimals among the operands (2 where none has any), trailing zeros dropped, grouped
    where an operand was; in a picture, the decimal symbol the point, the group separator grouping, any other
    character a literal at its place from the point, a `#` after the point on a trailing zero a space. Tests: Word's
    results of cr089-at2 (at12, `.`, against the en-AU results; at11, `,`, against de-DE's), with the probe documents
    (purpose-built) in core-tests; CR-067's and phase 9's tests kept.
  **The three smaller points** (Fable's, Jason: "also address"):
  - *When a field is evaluated.* The PDF and HTML writers show a field's cached result and evaluate it where the
    result is empty (AT's one field) or the field is `w:dirty` (Word asks to update such a field on open; the
    writers ignore `w:dirty` today, `CachedElseEvaluatedHandler`). An evaluation that fails falls back to a cached
    result where there is one, reported, not left out; with none, as now (left out under best-effort, refused under
    strict). `FieldUpdater`, which writes results into the document, takes the same triple, so a saved result
    agrees with the PDF's.
  - *Every consumer of the symbols* takes the one triple (above), so `\#` on a MERGEFIELD or DOCPROPERTY formats as a
    formula's does, and the cell text `SUM(ABOVE)` reads is parsed with it.
  - *What Word has not been seen to do* goes to §8 U21's unmeasured list, each followed by the rule above until
    measured: a grouping other than threes (en-IN's 3;2: grouped in threes), de-CH's apostrophe (read as a literal),
    a culture's negative-number pattern (the sign before the first digit, as U18), multi-character symbols (ignored,
    the defaults taken), Word 14 and Mac Word (Mac Word reads macOS's settings), the date picture `\@` under other
    cultures (its own probe, beyond this phase), and what producers other than Word write into `w:decimalSymbol`.
    **Counted** over round 7's 50,000 (2026-12-01, by `docProps/app.xml`'s producer): Word's 47,383 record `,` and
    `;` (23,017), `.` and `,` (21,968), `.` and `;` (947), `,` and `,` (502), `/` with the Arabic semicolon (14:
    Persian Windows' decimal symbol) and 14 others, and 906 record neither. LibreOffice (235 of 235), WPS Office,
    JasperReports and docx4j write neither, so the fallback `.` and `,` is theirs; PHPWord writes `.` and `;` (588 of
    590), a constant, not its machine's. So the rule also needs a group separator for a decimal symbol that is
    neither `.` nor `,`: `,` (unmeasured; Persian Windows' digit grouping is not read).
  **Rulings after rounds cr089-at3 and cr089-at4** (§8 U21; Jason, 2026-12-01: "yes to all 4 decisions"):
  - *A recorded decimal `/`* (Persian Windows' default, the division operator): every formula gives "!Invalid
    Character Setting", as Word gives on that machine (cr089-at3); no Word evaluates one there, and none of rounds 2
    to 7's 82 documents recording `/` holds a formula. A recorded U+066B or `.` with U+061B (the Persian choices Word
    evaluates, cr089-at4) needs nothing beyond the rule: U+066B the decimal, `,` the group separator.
  - *U+2019* joins U+00A0 and U+202F as grouping, in an operand and in a picture (de-CH's group separator; on any
    other machine Word reads it in a picture as a quote, so an author who typed it was on a machine where it groups).
  - *A date picture's names* (`\@`: the day and month names and the AM/PM designator) in the language of the field's
    own runs, as Word (cr089-at3, every machine), not the document's default language, which `FieldEvaluators` and
    `FormattingSwitchHelper.formatDate` take today (`FieldContext.getLanguage`).
  - *A date field with no picture*: the short date and long time of the document's default language (its styles'
    `w:docDefaults` `w:lang`), as Word (cr089-at4), in Windows' patterns for that language (a table read from the VM,
    as the culture table was), not Java's (de-DE `03.02.2024 15:05:00`, where Java's short and medium give
    `03.02.24, 15:05:00`), nor en-US's for every English (en-AU `3/02/2024 3:05:00 PM`). Where the document names no
    default language Word takes its own, which docx4j cannot know; en-US stays docx4j's choice there, as now.
  - *U21 committed* with these.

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
- The FOP fork's session: round 5's AD (`de9e9b36cc…`, Apache FOP's) and V3 (`dfa5245504…`, an RGB PNG with a CMYK
  profile), 2026-11-29 (Jason: "send AD and V3 to the fork"), with their FO, stacks and V3's picture
  (`~/fop-session-tools/2026-11-29-cr089-r5/`). The fork reproduced both (Enterprise §6.6 items 96 and 97) and, on
  Jason's order there, built fop/CR-063 (AD: the nodes before the penalty `recoverFromTooLong` inserts move with
  their elements) and fop/CR-064 (V3: such a PNG's samples read as RGB, the profile ignored), drop r108. Gated by
  docx4j the same evening: b595 (phase 7's docx4j on r108) against b594 (on r107), 0 movers, events and probes
  equal; both documents complete under strict; round 4's 19 lost as on r107. Merged into 2.12-docx4j.3 at cc2465b9a on
  Jason's word (2026-11-30), unreleased; the merged head's jars equal r108's, so b595 stands as the next drop's baseline.
- Apache POI, on Jason's word (with round 5's AK): phase 9's AN, `HemfPlusPen.EmfPlusPen.applyObject` handing an EMF+
  pen's dash pattern to the stroke as lengths where GDI+ reads it in pen widths; POI's own code is the same.
- Apache POI, on Jason's word (with AN and AK): phase 10's AV, `HwmfGraphics.drawImage` drawing SRCINVERT with
  `AlphaComposite.SRC_IN` and SRCAND with `SRC` (on an SVG target, Batik's `BackgroundImage` filters: a renderer must
  rasterise beneath each bitmap, and an icon comes out on a black box; on an opaque canvas a SRCINVERT pair's clip is
  lost); a 1-bit mask recoloured with the pen and background colours; `HwmfDrawProperties`' black background; a
  top-down DIB not drawn. Fable's draft note is in the session record (scratch `av/`), to send on Jason's word.
- The ports, through the portfolio once phase 9 is committed (they take docx4j as their oracle): the numeric picture
  (AQ's sections; AQ2's `#` spaces and sign, which change docx4j's own output) and `xsi:nil` read as Word reads it
  (the portfolio's survey found the python port dropping a nil `w:t`'s text).
- The ports, through the portfolio once phase 10 is committed: AT's numbers (the triple, the operand's grouping, the
  default decimals, the picture's point, grouping and literals, `/`), the date rulings (a picture's names by the run's
  language with Windows' designators; no picture: the document's default language's Windows patterns, the table
  `windows-date-time-formats.tsv`), and `w:dirty` evaluated by the writers. The text model's `fields: update` output
  changes with them (`=2^0.5` is `1.4`); `NumberSymbolsWordTest`'s probes and Word's results are the oracle. The
  portfolio's WD 0.108 (REQ-523, REQ-524) states the same rules.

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
  `.5in`, exponents, upper-case units (`10MM` is dropped, as before). **Measured since, round cr043-c** (docx4j-python's
  CR-043 Q6, shared; 44 of its jobs read 2026-11-29 by the portfolio, a and b alike, the round not closed): the sign
  is dropped on `w:firstLine`, `w:hanging` and `w:right` too (each `-0.5cm` saved 283), but **kept in a signed
  half-point measure**: `w:position w:val="-3pt"` saved -6, the word lowered 3.12 pt on the PDF's grid. So
  `parseSignedHps` keeps it (`universal(.., keepSign)`), the twips measures drop it as before. `.5in` is 720, `10.mm`
  567, `+1cm` 567, `w:spacing w:line="12pt"` 240 under auto and exact, as docx4j read them already. **The round's
  rest (cr043-c2, closed 2026-11-29):** `w:sz w:val="11.3pt"` is 22 (truncated); `w:sz w:val="-12pt"` keeps its sign
  too, -24, which Word holds in 16 unsigned bits and saves as 65512, drawing the run at its largest size, 1638.48 pt.
  docx4j keeps the sign too (`parseHps`), and draws a negative size at the run's inherited size, not Word's
  (Jason, 2026-11-29: "Use the run's inherited size instead, record Word's behaviour as a defect"; §10). Word refuses `10MM` and `1e1mm` ("Word experienced an error trying to open the file"); docx4j drops them, as
  before. **Measured, then followed:** `w:tblW w:w="5cm" w:type="dxa"` is 2835 twips in Word (56.7 a millimetre), but
  docx4j typed `CT_TblWidth/@w` as `ST_DecimalNumber`, read by `LenientInteger.parse`, so a universal width was dropped
  (the table laid out as with no width); following Word meant a schema change and an XJC regeneration, left for
  Jason's word, and given after round cr043-d1 (below). The type (`ST_MeasurementOrPercent`) is also `w:tcW`'s, `w:tblInd`'s, `w:tblCellSpacing`'s,
  `w:wBefore`'s and `w:wAfter`'s. docx4j-python has the same gap, and is putting it to Jason. **Measured since,
  round cr043-d1** (docx4j-python's, 30 jobs, all silent, read by the portfolio 2026-11-29): Word reads a universal
  measure on every holder tried (`w:tblW`, `w:tcW`, `w:tblInd`, `w:tblCellMar`, `w:tcMar`, `w:tblCellSpacing`,
  `w:wBefore`), at 56.7 twips a millimetre, truncated (5cm 2835, 3cm 1701, 5mm 283, 2mm 113); a unit value under
  `w:type` pct, auto or none is read as dxa, and saved so; `50%` under pct is 2500. **The sign is kept here**, unlike
  WD-005's paragraph twips: `w:tblInd` `-1cm` is -567, the table 1 cm into the margin; `w:tblW` `-5cm` is saved -2835
  and laid out as auto. docx4j dropped all of these. **Followed since** (Jason, 2026-11-29: "follow Word"; §10):
  `CT_TblWidth/@w` is `ST_MeasurementOrPercent`, read by `LenientInteger.parseWidth`, and a width read from a unit
  is `dxa`. **Measured since, round cr089-w1** (docx4j's, 16 probes each run twice and 2 controls, all silent, a and b
  agreeing, read 2026-11-29; Jason: "let's do those measurements"): a percentage is read **under any type**, and its
  type becomes `pct` (`50%` under `dxa`, `auto`, `nil` or none: 2500 `pct`, the table 242.02 pt wide, as d09's);
  its number is read **as Word reads an integer attribute**, then times 50: whole percents, the fraction dropped
  (`33.3%` and `33.339%` 1650, `100.0%` 5000), a plus sign and an empty digit group allowed (`+50%` 2500, `.5%` 0,
  `5.%` 250); `-50%` is -2500 and laid out, as `.5%`'s 0 is, fitted to its content. A unit under `nil` is `dxa` (2835,
  w12). A percentage under `pct` on `w:tblInd` is ignored: Word's save writes its own default indent and the table
  isn't indented (w13), as docx4j's layout ignores a `pct` indent; on `w:wBefore` it is read (500 `pct`, the row
  indented 10 % of the table, w14). On `w:tblCellMar/w:start` a unit is read too, and saved as `w:left` (w15 5.40pt
  108, w16 14pt 280). docx4j-python's reading (its CR-043 Q8 (a): `N x 50` with the fraction, unread under other
  types) differed from Word's on w01 to w06 and w09 to w11; docx4j follows Word, and so, since the same day, does
  docx4j-python (its CR-043 Q8 amended to Word's rule, 3d6b4b9, confirmed by its rounds cr043-d3 and cr043-d4). **Not followed at first, since
  followed (round cr089-w2, below): `w:tblCellMar/w:start` and `w:end`.** docx4j's layout read a table's cell margins
  from `w:left` and `w:right` only, so a `w:start` (w16:
  the text 14.40 pt inside the border in Word, 5.4 pt in docx4j) is not drawn, integer or unit alike; reading them is
  a layout change of its own (start is left in a left-to-right table; a right-to-left one is unmeasured), for Jason's
  word. Its reach is small: of round 3's 20,000 documents, 5 give a table's cell margins as `w:start` and `w:end`
  only, 4 at 108 (the default docx4j draws anyway) and one at `5.75pt` (115), 0.35 pt from it. **Measured since,
  round cr089-w2** (docx4j's, 11 probes each run twice and 2 controls, all silent, a and b agreeing, read 2026-11-29;
  Jason: "what does word read if both w:left and w:start are present?"): **`w:start` wins over `w:left`, and `w:end`
  over `w:right`, in either order**, in `w:tblCellMar` (c01 to c04: left 280 and start 560 give 560, the text 28.32
  pt inside the border; right 420 and end 840 give 840, 42.59 pt) and in `w:tcMar` (c07 to c10: start alone, or with
  left, is the left margin, 560; end alone the right, 840). Word saves the winner as `w:left` or `w:right`. In a
  right-to-left table (`w:bidiVisual`, left-to-right paragraphs) `w:start` is still the visual left and `w:end` the
  visual right (c05, c06; c06's left 280 and right 420 ignored). Word's save adds `w:top` and `w:bottom` 0 to
  `w:tblCellMar`, and a `w:tblInd` equal to the first cell's left margin. **docx4j:** its layout reads `w:left` and
  `w:right` only (280 and 420 where Word has 560 and 840; nothing in c05), and its schema's `w:tcMar` has no
  `w:start` or `w:end`, so a cell's are dropped at load ("unexpected element", WARN) and lost on save (c07, c10 lose
  their margin; c08, c09 keep 280). Unmeasured: a right-to-left paragraph's cell; `w:left` alone in a right-to-left
  table; precedence across a table style and the table's own margins. Round 3's 20,000: no document gives both forms
  together; 6 give `w:start` or `w:end`, one of them in `w:tcMar` (`w:start` 283, which docx4j loses, drawing 108).
  **Followed since** (Jason, 2026-11-29: "Add w:start and w:end to the single-cell margin type in wml.xsd and
  regenerate the bindings; Have the layout's margin code take w:start over w:left and w:end over w:right"; §10).
- **U9. A bookmark whose `w:id` is not a number** (round 3's Q, four documents: a converter's slug, its `w:name` the
  same). docx4j reads no id (JAXB), moves the start into the next paragraph without an end, and writes the bookmark
  by its name, so a link to it works. Unmeasured: whether Word opens such a document at all. CR-065 measured that Word
  365 refuses a document whose integer attribute holds letters, which would make these four documents ones Word won't
  open; docx4j converts them. A probe (a slug id between paragraphs, and inside one) would settle it.
- **U10. A merge that narrows into `w:gridAfter`** (round 3's Y). Measured on round cr089-p5 (y00, y01): Word draws
  the merge down through the narrower row at its width, with no border between them, and gives the merged content's
  extra height to the last row the merge spans in full. docx4j ends the merge at that row and makes the narrower
  continuation a cell of its own, so the height falls where Word puts it (FOP gives a spanning cell's excess to its last
  row). **Not followed:** the border between the merged cell and that cell, which Word doesn't draw and docx4j does
  (FO has no stepped cell). Unmeasured: a continuation wider than its merge; one starting in another column.

- **U11. A `w:tblStyle` naming no table style** (round 4's AG: a character style, "Heading 5 Char", named by 8
  tables of one document; the paragraph style Normal by another's). **Measured on round cr089-ag1** (docx4j's, 9
  cases each run twice and the control, all silent, a and b agreeing, read 2026-11-29 by docx4j and the portfolio): a
  character style, the character half of a linked pair, the default character style, Normal, another paragraph style,
  a numbering style and a missing id are each drawn exactly as the table naming no style, every path and text line
  of the PDF the same as it, with the default table style (its borders, fill, italic and 1 cm margins); none of the
  named style's formatting reaches the table (no colour, size, bold or alignment of its own), and Word's save writes
  the default table style's id in its place. A table style named draws as itself (the control). **Followed** in
  phase 6. On the way, the missing id: docx4j gave it Word's built-in Normal Table whatever the default, a rule seen
  only where the default *is* Normal Table (CR-015's probe), where the two can't be told apart; it now takes the
  default. Unmeasured: a table style whose `w:basedOn` names a style of another type (none in round 4).
- **U12. A `w:pgSz` with no size** (round 5's J3: `<w:pgSz w:code="0"/>`). **Measured on round cr089-p7** (j00 to j08,
  each twice, all silent, a and b agreeing, read 2026-11-29 by docx4j and the portfolio): an absent `w:w` is 12240
  twips and an absent `w:h` 15840, each on its own (h alone 16838 gives a page 12240 by 16838; w alone 11906, 11906 by
  15840); `w:code` (0, A4's 9, Letter's 1) and `w:orient="landscape"` alone change nothing (a portrait Letter page);
  the save writes the values, keeps a code other than 0 and the orient. With no `w:pgSz` at all, Letter too (j07).
  **Followed** in phase 7 for the absent attributes. With no `w:pgSz` docx4j had kept its `docx4j.PageSize` property
  (A4 by default), as it kept `docx4j.PageMargins` with no `w:pgMar`; Jason, 2026-11-30: "No w:pgSz at all: draw a
  Letter page, like Word", "No w:pgMar: 1440 twips, like Word". **Round cr089-p7c** (VM go 510, 2026-11-30; j00, j07,
  j09, j10 and the control, each twice, all silent, a and b agreeing; read by the portfolio and here) tried the shapes
  that ruling reaches: j07 (`w:pgMar`, no `w:pgSz`) Letter again; j10 (`<w:sectPr/>`) Letter, margins 1440, header
  and footer 720, as its save writes them; but **j09, a body with no `w:sectPr` at all** (135 of round 5's 50,000;
  215 have a `w:sectPr` lacking `w:pgSz`), **A4**, margins 1440, header and footer 708, `w:cols w:space="708"`, a
  `w:docGrid` of 360: a new document's section from the machine's defaults, not the schema's. The VM's region is
  en-AU (paper A4, metric) and its default printer's page A4; its Normal.dotm, unread, could be the source too (VM
  512): which one Word used is unmeasured. **Followed** 2026-11-30: a `w:sectPr` with no `w:pgSz` a Letter page, with
  no `w:pgMar` margins of 1440, whatever the properties; a body with no `w:sectPr` at all on the properties, as
  before (the conversion's stand-in `w:sectPr` now carries the properties' page and margins, where an empty one would
  read as j10), docx4j's like of the machine's defaults; Jason, 2026-11-30: "No w:sectPr at all: if Word drew A4
  there, why would we make it Letter??". Not the template's: the VM's Normal.dotm (its `w:sectPr` read with Jason's
  leave, VM 513, without Word) has a page of 10906 by 15838 twips and left and right margins of 720, neither of which
  j09 took; only its header, footer and column space (708) and `w:docGrid` (360) are j09's. So the page and margins
  come from the region (en-AU: A4, metric), the default printer (A4) or Word's own metric default, most likely
  locale-sensitive (a US machine's presumably Letter). Unmeasured: which of those, which needs a machine change
  (Jason's); and a header or footer distance of 708 there (docx4j 720, as before). **Documented** (2026-11-30):
  ECMA-376 is silent (`w:pgSz`, its `w:w` and `w:h` optional, no default but portrait for `w:orient`), as are
  MS-OI29500's notes on `w:sectPr` (§17.6.17, §17.6.18: rsids only). MS-DOC 2.6.4, Section Properties (Word's own
  section defaults): the page 12240 by 15840 twips and portrait, fixed, as j07 and j10 read; the left and right
  margins "vary depending on the implementation and the system settings" (1440 on this Word: p5 m04, j10), the top
  and bottom given no default ("Each section MUST specify a top margin"); the header and footer distance and the
  column spacing each by installation language, in two tables that differ for a few LCIDs (1033 720 in both, many
  European 708; 1063 567 and 1296; the VM's
  Word is installed en-AU, 3081, not in the table, its display language en-US: VM 512, 514), where j10's 720 seems
  a fixed default and j09's 708 is also Normal.dotm's, an inference from values, not a measurement. Nothing
  documents the body with no `w:sectPr`, nor where a new document's page comes from (community sources say the
  region at install, or Normal.dotm). **Round cr089-p7d** (Jason, 2026-11-30: "worth doing", going ahead "starting with
  the region step"; VM go 516): the user's paper size `iPaperSize` 9 (A4) set to 1 (Letter) at 07:41:36, `iMeasure`,
  printer and install language unchanged; j00, j07, j09, j10 and the control, each twice, all silent, a and b agreeing:
  **nothing moved**, j09 A4 with every value as in p7c, j07 and j10 Letter. Restored at 07:44:50 (the VM's reading
  byte for byte as before); cr089-p7d-restored (VM go 518: j09 and the control, each twice) as p7c. So not the
  region's paper size, assuming a fresh Word reads it (no control shows that it does). **Round cr089-p7e** (Jason: try
  "Install language"; VM go 521): Word's `InstallLanguage` 3081 (en-AU) set to 1033 (en-US) at 07:52:54, the UI and
  editing languages, region and printer unchanged; the same ten jobs, all silent, no dialog: **nothing moved**, j09
  A4 with 708 (not en-US's 720 of MS-DOC's table), j07 and j10 Letter. Restored at 07:56:12 (the VM's snapshots of the
  language keys, Normal.dotm and its reading identical; the Word and Common keys differing only in per-run
  bookkeeping); cr089-p7e-restored (VM go 522) as p7c. So not the install language either. **Round cr089-p7f**
  (Jason in the VM's session: "User locale to en-US"; staged by the portfolio; VM go 525): `Set-Culture en-US`, the
  user format locale only (its own paper Letter, `iMeasure` 1), the system locale, Office's languages and the printer
  unchanged; the same ten jobs, all silent: j09's page **still A4**, margins 1440, `w:docGrid` 360, but its header,
  footer and column space **720** where 708; j07, j10, j00 and the control unchanged. Restored at 08:28:03 (the VM's
  International export, reading and Normal.dotm identical); cr089-p7f-restored (VM go 526): j09 back to 708, as p7c.
  So the page is none of the locale's paper, `iMeasure`, the region's override or the install language; the 708s
  follow the user format locale both ways (most likely its measurement system: 1.25 cm against 0.5 in), not the
  install language MS-DOC names; and a fresh Word does read the user locale, which answers p7d's caveat in part. For
  docx4j nothing changes: a body with no `w:sectPr` takes its page and margins from the properties, its header and
  footer distance 720 (Word's 708 under a metric locale, 0.6 pt less). **Round cr089-p7g** (Jason in the VM's
  session; staged by the portfolio; VM go 528): `PreferredEditingLanguage` en-AU set to en-US at 08:31:27, the rest
  unchanged; the same ten jobs, all silent: every `w:sectPr` as p7c's (j09 A4, 708); only each save's default
  language (`w:docDefaults` `w:lang`, `w:themeFontLang`) en-US. Restored at 08:34:30; Word had also rewritten its own
  language cache in `LanguageResources` (authoring languages, translation target, the account's copy), which Jason
  chose to have re-imported from the VM's 08:30 snapshot (VM 530, byte for byte); cr089-p7g-restored (VM go 530) as
  p7c, its language en-AU again. So not the editing language either. **Round cr089-p7h** (Jason: "let's try the
  Default printer's page", in the VM's session "Per-user preference first"; VM go 532): the golden printer's per-user
  `DevModePerUser` rebuilt by its driver with Letter (paper 9 to 1, its size and form name; the printer-wide default,
  `DevModes2` and the default printer unchanged) at 08:50:33; the same ten jobs, all silent: **nothing moved**.
  Restored at 08:53:46 (the original bytes; the VM's printer export, `Get-PrintConfiguration` and reading identical);
  cr089-p7h-restored (VM go 533) as p7c, no sign of a cached printer setting. So not the per-user printer preference.
  **Round cr089-p7i** (Jason in the VM's session: "Printer-wide + hide per-user"; staged by the portfolio; VM go 536):
  the printer-wide default set to Letter, elevated (Jason answering UAC; its DEVMODE's form name still "A4"), the
  per-user `DevModePerUser` and `DevModes2` removed, applications reading Letter; the same ten jobs, all silent:
  **nothing moved**. Restored at 09:04:04 (print ticket, both per-user values, the printer-wide DEVMODE and the
  reading byte for byte; the spooler's own new records on the printer key, a ChangeID, `DsKeyUpdateForeground` 2 and
  a `DsDriver` subkey, left on Jason's ruling, "Leave them"); cr089-p7i-restored (VM go 538) as p7c. So **neither
  printer default**. Across p7d to p7i, j09's A4 is none of the region's paper size, the install language, the user
  locale (paper or measure), the editing language or either printer default; left, the system locale (elevation
  and a restart) or a value Word keeps itself; not pursued. Jason, 2026-11-30: "It seems unlikely Word would have A4
  hard-coded; if it hard-coded anything it is likely to be Letter. So that suggests a body with no w:sectPr uses
  system locale": Word's own fixed page is Letter (j10, and MS-DOC's), so the likelier source is the system locale
  (en-AU); the one alternative left is a value Word took from the locale once (at install or first run) and keeps,
  which only a system-locale round would tell apart. An inference, unmeasured. docx4j takes the properties for that
  shape whichever. The whole investigation, written up for every repository: `docx4j-portfolio`,
  `docs/word_page_defaults.md`.
- **U13. A page or column break in a note** (round 5's X2: a page break in a footnote). **Measured on round
  cr089-p7b** (x00 to x04, each twice, all silent; round cr089-p7 had repaired all ten, its settings naming
  separators of the kind of note the package lacked, "Endnotes 1"): a page break between two runs of a footnote,
  straight after its mark, a column break, and a page break in an endnote are each laid out exactly as a line break
  (x00): the next text on the note's next line, the body and the one page unmoved; the save keeps the break's type.
  **Followed** in phase 7.
- **U14. A header or footer part holding the other's root** (round 5's AI: two footer parts whose root is `w:hdr`,
  Word for Mac 2011). **Measured on round cr089-p7** (i00 to i03, each twice, all silent): the relationship decides,
  not the root: a footer part holding `w:hdr` (one, or a default and a first) is drawn as the control's footer, at its
  place, and a header part holding `w:ftr` as a header; the save writes each part's own root. **Followed** in phase 7.
- **U15. A `w:sym` of a control character** (round 5's M2: `<w:sym w:font="Arial Unicode MS" w:char="001E"/>`).
  **Measured on round cr089-p7** (m00 to m05, each twice, all silent, with UTF-8 text): Word reads such a code by its
  own old meaning, whatever the font: U+001E a non-breaking hyphen, drawn as a hyphen (the text output a space);
  U+001F an optional hyphen, drawn as nothing; U+0001 a blank of 9.2 pt (in Arial at the probe's size), no ink, no
  text; the save keeps each `w:sym` as written. The controls: Wingdings F04A the smiley, Arial 0041 an A.
  **Followed** in phase 7: U+001E and U+001F as `w:noBreakHyphen` and `w:softHyphen` are written; another control
  character a no-break space, narrower than Word's blank, reported `render.symbol.control`. Unmeasured: tab, line
  feed and carriage return in a `w:sym` (characters XML holds, written as before).
- **U16. A body with no paragraph** (round 6's AM: a body holding a `w:sectPr` alone). **Measured on round cr089-p9**
  (2026-11-30, VM go 544; m00 to m03 and the corpus document, each twice, all silent): Word adds one empty paragraph
  and draws one page of the section's own size and margins, its header drawn (m01: 504 by 360 pt, "HEADERLINE m01",
  as the control m00 with its empty paragraph); its save writes `<w:p/>` before the `w:sectPr`. An empty `w:body` (no
  `w:sectPr` either) is one page on the machine's default (A4 and 1440 on the VM, as U12's j09), the save adding the
  paragraph and that `w:sectPr`. **Followed** in phase 9 (§11).
- **U17. A text box too small for a line** (round 6's AP: `wps` 62492 by 96947 EMU, 4.9 by 7.65 pt, insets 7.2 pt
  left and right and 3.6 pt top and bottom, `a:noAutofit`, `vertOverflow="overflow"`). **Measured on round
  cr089-p9** (p00 to p03 and the corpus document, each twice, all silent; the compatibility checker shown on the
  probes' saves, which have no compatibility settings): Word draws the box (its outline) and none of its text, not
  even in the PDF's text layer, with the insets (p01), without the left and right ones (p02: 4.9 pt wide, but still
  0.45 pt high inside) and with 3,000 characters (p03); the corpus document is 2 pages, with none of its box's
  530,366 characters. Whether the width or the height (under half a point inside) decides is unmeasured: every probe
  box was too small both ways. The probes have no `settings.xml`, so Word opened them in compatibility mode 12 (and
  saved the box as VML); the corpus document, in mode 14, gives the same answer (the portfolio's reading). And in the
  control (p00, 100 by 40 pt), Word clips the text at the box's bottom though `vertOverflow` is `overflow`: the second
  line cut through, the third not drawn (both in the text layer), measured in mode 12 only. docx4j grows such a box with its text
  (`overflow="visible"`, no height): a fidelity difference beyond AP. **Followed** in phase 9 for the narrow box, by
  its height alone, under a 1 pt line (§11: the width doesn't decide, by 4083's check marks); the clipping is
  unmeasured beyond the control.
- **U18. A number format's sections** (round 6's AQ). **Measured on round cr089-p9** (q00 to q03, each twice, all
  silent, the fields updated on open): `$#,##0.00;($#,##0.00)` gives `$1,234.50`, `($1,234.50)` (the negative section
  formats the magnitude, its own literals showing the sign) and for zero the positive section's `$   0.00`;
  `$#,##0.00;($#,##0.00);''` and `;;;''` give the same and, for zero, nothing; `$#,##0.00` alone gives
  `$-1,234.50` for the negative (the sign before the first digit) and `$   0.00` for zero (each `#` before the
  decimal point with no digit a space, the comma dropped). docx4j's `FormattingSwitchHelper` reads no sections, and
  without them gives `-$1,234.50` and `$.00` (its "uniform filler" makes the `0` a `#`): wrong text, a second defect
  beside AQ. **Followed** in phase 9 (§11).
- **U19. A `w:t` of `xsi:nil`** (round 6's AR: `<w:t xsi:nil="true"/>`, Apache POI). **Measured on round cr089-p9**
  (r00, r01 and the corpus document, each twice, all silent): Word reads it as `<w:t/>`, an empty text, in mid-paragraph
  and at a paragraph's end; its save and PDF are the control's (the empty runs dropped). The corpus document opens
  silently, 54 Letter pages (its `w:sectPr` has no `w:pgSz`: U12's rule). **Followed** in phase 9, by U20's
  filter (§11).
- **U20. `xsi:nil` anywhere** (after AR; Jason, 2026-11-30: "what does Word do with it encountered on other elements eg
  w:p, w:sdt, w:tbl, w:tr, w:tc, a style, a comment, a header?"). **Measured on the portfolio's round xsinil-w1** (a
  `w:t` holding text with `xsi:nil` "true", "1" and "false": the text drawn and saved, as marked) **and on round
  cr089-nil1** (VM go 551; n00 to n09, each twice, all silent; `xsi:nil="true"` on one element still holding its
  content: `w:p`, `w:r`, a block `w:sdt`, `w:tbl`, a `w:tr`, a `w:tc`, a paragraph style, a `w:comment`, the `w:hdr`
  root): Word ignores the attribute. Every case's PDF is the control's word for word (52 words, each at the control's
  place and size, the style's paragraph at its 20 pt), every marker is in the PDF and the save, and no save keeps an
  `xsi:nil`. docx4j 17.3.8, by contrast, honours it where its model is a `JAXBElement` (`w:t`, `w:tbl`, `w:tc`, a
  comment, a style), so that element's content is lost at load, and a nil `w:tbl` or style loses the whole PDF (n04,
  n07); on `w:p`, `w:r`, `w:sdt`, `w:tr` and the `w:hdr` root it is ignored already. A reader that hides `xsi:nil`
  from JAXB as the part is read (prototyped: a `StreamReaderDelegate` in `JaxbXmlPart.inputStreamToXSR`) reads every
  case as Word does. **Built** in phase 9 (§11; Jason: "xsi:nil : build the filter in phase 9").
- **U21. A formula's numbers and its numeric picture, by the machine's separators** (round 7's AT: `#.##0,00` in a
  Lithuanian document whose `w:decimalSymbol` is `,`; Jason, 2026-12-01: "AT: run a Word probe"). **Measured on
  rounds cr089-at1 and cr089-at2** (2026-12-01, VM go 553 and 555 to 558, every job silent, each twice): 15 formula
  fields, then 25, in documents differing only in `w:decimalSymbol` and `w:listSeparator` (`,` `;`, `.` `,`, none, and
  `,` `;` with the language lt-LT), with AT's document; under the VM's en-AU, then under lt-LT and de-DE (Set-Culture,
  each window restored and its settings read back, on Jason's word in the VM session), then en-AU again. **Word reads
  none of the document's `w:decimalSymbol`, `w:listSeparator` or language:** in each culture every document gives the
  same results, and its save rewrites both settings to the machine's. One reading, the machine's decimal, group and
  list separators its parameters (de-DE's results are en-AU's with `.` and `,` exchanged, 15 mirrored pairs of 15):
  an operand's decimal symbol is the point; its group separator is dropped where 3 or more digits follow it
  (`3,4528` is 34528 under en-AU) and a syntax error where 1 or 2 do (`0,85`); any other separator character is a
  syntax error (`.` under lt-LT); the list separator parts a function's arguments. With no picture, the result has
  the most decimals among the operands, trailing zeros dropped, 2 where none has any (`=2^0.5` is `1.4`, CR-067
  §13's unexplained case; `=1234567.891` keeps three; CR-067's own Word save agrees: `=1/3` is `0.33`,
  `=ROUND(2.345,2)` `2.35`, `=INT(3.7)` `3`), and is grouped where an operand was. In a picture, the
  machine's decimal symbol marks the point and its group separator turns grouping on; any other character is a
  literal at its place, counted from the point; a `#` after the point whose digit is a trailing zero is a space.
  So `52000000/3,4528 \# "#.##0,00"` is `15.060.240,96` under de-DE, `15060.240,96` under lt-LT (its group
  separator is U+00A0, so the `.` is a literal) and `1,506.02410` under en-AU. AT's document's formulas give its
  author's evident numbers only under de-DE; its cached results (plain spaces, no decimals) match none of the three.
  docx4j (CR-067's D18: the document's `w:decimalSymbol` and `w:listSeparator` stand for the machine's, the group
  separator the other of `.` and `,`) matches Word's en-AU results on the `.` document in 15 of 25 fields, and de-DE's
  on the `,` document in 7 of 25: its picture takes `.` as the point whatever the symbols (AT's
  `FieldFormattingException`), with the run's language (else the JVM's locale) choosing the output's symbols; its default is 2 decimals; a
  separator followed by more than 3 digits is a syntax error; a picture's other characters fail. **To be followed**
  in phase 10 (§4; Jason, 2026-12-01, on Fable's reading: "yes to all 3"): the document's recorded symbols stand
  for the machine's (D18 kept), Word's algorithm with them. **Unmeasured, followed by that rule until measured:** a
  grouping other than threes (en-IN's 3;2), de-CH's apostrophe, a culture's negative-number pattern, multi-character
  symbols, Word 14 and Mac Word, the date picture `\@` under other cultures, and the values other producers write
  into `w:decimalSymbol` and `w:listSeparator`.
  **Measured on round cr089-at3** (2026-12-01; Jason: "we should measure the things listed in the CR as unmeasured";
  VM go 561 to 566, every job silent, each twice, a and b equal): 22 formulas (`at21-numbers`) and 14 `CREATEDATE`
  fields with their runs' language set (`at22-dates`, created 2024-02-03T04:05:06Z), under the VM's en-AU, then under
  en-IN, de-CH and fa-IR (Set-Culture) and under en-AU with `sDecimal` customised to `~~`, each window restored and
  read back (on Jason's word in the VM session), then en-AU again (equal to the first). The cultures' symbols are
  Windows' own (the VM's table of 574 cultures: 165 group with U+00A0, 9 with U+2019, 21 in 3;2; only fa-IR's
  decimal is neither `.` nor `,`). Each window's culture was taken up (de-CH's save writes `w:listSeparator` `;` and
  `SUM(1;2)` is 3). *Grouping:* in threes whatever the culture's group sizes (en-IN, 3;2: `#,##0.00` is
  `1,234,567.89`, an operand `12,34,567.891` a syntax error). *de-CH:* its U+2019 is the group separator, grouping
  in a picture (`1’234’567.89`) and dropped in an operand, `,` then a literal (`#,##0.00` is `1234,567.89`); on a
  machine whose group separator it is not, U+2019, like U+0027, is a quote in a picture, and an odd number of them
  gives "Error! Picture string contains unmatched quotes." *fa-IR* (decimal `/`, the division operator; negative
  pattern 3, list U+061B): every formula gives "!Invalid Character Setting", the plainest and those written in
  fa-IR's own symbols alike, so its negative pattern is not seen; its save writes `w:decimalSymbol` `/` and
  `w:listSeparator` U+061B. *A two-character decimal* (`~~`): not taken up; `.` read and written (the save's
  `w:decimalSymbol` is `.`), so a Word-saved document never records one (whether the fallback is `.` or the
  culture's own decimal is not separated: en-AU's is `.`). *Dates:* with a `\@` picture, the day and month names
  and the AM/PM designator are the run's language's, on every machine (de-DE `Samstag, 3 Februar 2024`, lt-LT
  `šeštadienis, 3 vasario 2024` and `vas.`, de-DE no designator), the Gregorian calendar and ASCII digits always (a
  fa-IR run too), and on a fa-IR machine a fa-IR run's parts are each preceded by U+200F; with no picture, the
  machine's culture plays no part and nor does the run's language (`3/02/2024 3:05:00 PM` under en-AU, en-IN, de-CH,
  fa-IR and `~~` alike, en-AU's form): Word's own language (en-AU, its install and editing language) or the
  document's `w:themeFontLang` (en-AU, written by Word's save), not yet separated. **Still unmeasured:** a culture's
  negative-number pattern (fa-IR's hidden by its error), the no-picture date's source, Word 14 and Mac Word.
  **Measured on round cr089-at4** (2026-12-01; Jason: "do the follow up probes", and on fa-IR: "surely there is a way
  for persian users to construct valid formulas?"; VM go 568 to 572 and the restored set, every job silent, each
  twice, a and b equal): the dates again in documents whose `w:themeFontLang` (at31) or whose styles' default
  language (at32) is de-DE, 12 negatives (at33) and 12 formulas in Persian forms (at34); under en-AU, under en-AU with
  `iNegNumber` 0 (`(1.1)`) and 3 (`1.1-`), and under fa-IR with `sDecimal` customised to `.` and to U+066B, each
  restored. *The no-picture date* is the short date and long time of the document's default language (its styles'
  `w:docDefaults` `w:lang`): de-DE's `03.02.2024 15:05:00` in at32, even in a field whose runs say en-AU; not
  `w:themeFontLang` (at31 as en-AU); where the document names none, Word's own (en-AU on the VM, cr089-at3).
  *Negatives:* `iNegNumber` never changes a field's result (both windows equal en-AU): a leading `-` (`-1234.5`,
  `-1,234.50`, `$-1,234.50`), parentheses only from a picture's negative section; `=1234.5-` is "!Unexpected End of
  Formula"; `=(1234.5)+0` gives `(1234.5)` (whether read as a negative or as brackets echoed is not separated).
  *Persian:* with `.` as the decimal, fa-IR evaluates every formula as en-AU does, its list separator U+061B
  (`SUM(1؛2)` is 3, a `,` between arguments a syntax error); with U+066B, that is the decimal, read in operands and
  pictures and written in results (`=10/4` is `2٫5`, `#,##0٫00` gives `1,234,567٫89`), `.` a syntax error, `,`
  grouping. So cr089-at3's "!Invalid Character Setting" is `/` as the decimal, not fa-IR: Persian Windows' default
  makes every formula fail, and its users' working choices are `.` and U+066B; the saves record what was used
  (`/`, `.`, U+066B, with U+061B). In rounds 2 to 7's documents whose `w:themeFontLang` `w:bidi` is fa-IR, 275 of 315
  record `.`, 37 `/`, none U+066B; none of the 82 recording `/` (fa-IR's and ar-SA's) holds a formula. **Still
  unmeasured:** Word 14 and Mac Word. **To be followed** in phase 10 (§4; Jason: "yes to all 4 decisions"): `/`
  fails every formula, U+2019 groups, a picture's date names in the run's language, a date with no picture in the
  document's default language with Windows' patterns.

- **U22. A metafile's 1-bit bitmaps and its raster operations onto nothing** (AV's follow-ups; Jason, 2026-12-01: "do
  the word probe to settle the logo of 150 mask-and-picture pairs"). **Measured on rounds cr089-av1, cr089-av1x and
  cr089-av2x** (2026-12-01, every job silent, each twice, a and b equal; purpose-built probes of 9 and 31 metafiles over
  a shaded cell, and five catalogue documents on Jason's word in the VM's session): a 1-bit DIB is drawn in its own
  colour table by `META_STRETCHDIB`, `EMR_STRETCHDIBITS`, `EMR_BITBLT` and `EMR_STRETCHBLT`, whatever the text and
  background colours (C1 to C8, B1 to B6, S1 to S6); by `META_DIBBITBLT` and `META_DIBSTRETCHBLT` too, unless its table is
  black then white, when its 0 bits take the text colour and its 1 bits the background colour (D1 to D5, E1 to E5). The
  background mode and an EMF record's `crBkColorSrc` change nothing. Word plays a metafile's raster operations onto a
  surface of its own that begins near black, (13,11,12), and leaves see-through what is still that colour: SRCPAINT and
  SRCINVERT onto nothing give the bitmap without its black (C9: its white (242,244,243)); SRCAND onto nothing gives each
  colour ANDed with the surface's, nearly black wherever the bitmap is not white (L1 to L9), on real documents too (two
  catalogue seals, av2x). The catalogue logo's sequence (a mask SRCAND, an all-black SRCPAINT, the picture SRCAND) is
  black in Word (L1); in its own document the logo sits in a first-page header the section does not use (av1x).
  **Followed** in phase 10 (§12). **Unmeasured:** a SRCPAINT that whitens only part of its rectangle under a later
  SRCAND (L8's shape) in a real document.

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
  which the shared reporting points fill. (Phase 5's preprocess guard, D4, is every route's, the XSLT route's
  included: §10.)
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

## 10. Phase 5, as built (29 November 2026)

- **D4, the preprocess guarded.** `Preprocess.process` now runs its steps as a list (`Preprocess.Step`: a name, the
  class's; the feature that asks for it; what it does), in the order they always ran. Where a conversion's report is
  bound to the thread (an exporter's conversion, phase 3), a step that throws a `RuntimeException` is reported,
  `render.preprocess.failed` with `<step> (<feature>): <exception>` (`BookmarkMover (PP_COMMON_MOVE_BOOKMARKS): ..`),
  and under strict the conversion stops there, naming it. Under best-effort the step is skipped, **the working copy as
  the step found it**: no step can undo itself, so the working copy is made again from the caller's package and the
  steps before it run on it again. That is sound because no step changes the caller's package: the parts a step
  changes are the parts copied (`createRelationshipTypes`), the shared ones only read (styles, numbering; checked step
  by step). It costs a second copy only where a step fails. Where nothing is copied (`PP_COMMON_DEEP_COPY` off, the
  steps changing the caller's own package), the step is skipped as it left the package. Outside a conversion (no
  report) a step's exception stops the preprocess, as before. `render.preprocess.failed` counts as content left out,
  since what the step does (a bookmark placed, a page break split, borders grouped) is missing from the output.
- **What stands in for the copy (`PartialDeepCopy`).** The copy is guarded part by part, not whole: no later step can
  do without a working copy, but a copy can do without one part. `PartialDeepCopy.process(.., PartFailure)` passes a
  part whose copy throws to the hook and leaves it out of the copy, its relationship kept, as a part the package
  doesn't hold (phase 1's E). The conversion's hook reports it (`PartialDeepCopy (PP_COMMON_DEEP_COPY), the part
  /word/..: ..`; strict stops) and reports each part once. With no hook (`Docx4J.clone`, `LayoutMasterSetBuilder`'s
  copy of the working copy) the exception is thrown, as before.
- **The route.** The preprocess is every route's, so the guard applies to the XSLT route (`FLAG_EXPORT_PREFER_XSL`)
  too, unlike phase 3's walk guard: under best-effort an XSLT conversion whose step fails now goes on, reported.
  Kept so (Jason, 2026-11-29: "keep the guard and fix the line"); the CHANGELOG's phase 3 line, which said the XSLT
  route was unchanged, now says that route leaves out no element but skips a failing preprocess step.
- **Q (4 documents): a bookmark whose id is not a number.** Each document's `w:bookmarkStart` and `w:bookmarkEnd`,
  between paragraphs, carry a converter's slug for `w:id` (its `w:name` the same), which JAXB reads as no id;
  `BookmarkMover`, moving the start into the next paragraph, put that null in a `TreeSet`. Such a start now moves
  without an end, there being no id to pair; its end, with no id either, is removed as malformed, as before. The
  writers use the name. FO's `BookmarkStartWriter` also passes over a bookmark with no name (an NPE, reported as an
  element left out, until now). Word's reading of such an id is unmeasured (§8 U9).
- **R (3 documents): a story part with no content.** Two documents name a footnotes and an endnotes part the zip
  doesn't hold, which load as parts with no content. The third has a header whose XML JAXB couldn't read (CR-065 D1).
  The copy deep-copied null, and `XmlUtils.deepCopy` threw. Now, in the conversion's copy, a story part (one the
  copy deep-copies) with no content is left out, as a part the package doesn't hold; one whose content couldn't be
  read is left out and reported, its content being missing from the output (strict refuses the third document).
  A part the copy shares with the caller's package is shared as it is, readable or not, as before, so that an
  unreadable `webSettings.xml`, say, doesn't make strict refuse a document it converted until now. Without a hook
  (`Docx4J.clone`) null is copied as null. The steps then met the missing stories: `TraversalUtil.visit`'s story loop,
  `Containerization` and `ParagraphStylesInTableFix` dereferenced each story's content; they now pass over a story
  that isn't there (`TraversalUtil.holdsStory`). `StyleRefMarkers` and `FOPAreaTreeHelper` already did.
- **U (1 document): an ink part holding "INF".** InkML's schema types `channelProperty/@value` as `xsd:decimal`, and
  Office wrote `value="INF"` for a resolution; JAXB's reference implementation throws a NumberFormatException for it
  rather than reporting it, so every read of the part threw. `InkmlPart.unmarshal` now turns that into CR-065's
  unreadable state: the part is saved as its source, unchanged, and the conversion's copy shares it as before (docx4j
  draws no ink). The general case, any part's value JAXB can't parse, is in `JaxbXmlPart`, shared by every part, and
  is left for Jason's word (not built).
- **S (1 document): hyperlinks with an absolute target and no `TargetMode="External"`.** `RelationshipsPart.getPart`
  resolved `http://..` against the part's name, and `URIHelper.resolvePartUri` threw ("targetUri"), from `fontsInUse`
  in `FOSettings.setOpcPackage`, before the conversion began. It now answers null (no part) for an internal
  relationship with no target or an absolute one, as it does for a target the package doesn't hold.
- **X (3 documents): a break in a table in a footnote.** Each document's footnote holds a table with a `w:br` in a
  cell. The cell's paragraphs were converted by a generator that didn't know it was in a note, so the break was the
  block-in-inline idiom, which FOP refuses in any `fo:inline` inside `fo:footnote`. `handleBr` already writes U+2028
  there, in a footnote's own paragraphs. A generator for nested content (`AbstractVisitorExporterGenerator.inheritInto`,
  a table's cells, a text box's paragraphs) now takes the note numbers from the one converting its container. FOP's
  rule (`Inline`, lines 82 to 93) is stricter than XSL 1.1 §6.6.7, which restricts only a descendant "of the
  fo:inline child of an fo:footnote": told to the fork's session for its §6.6 tally, no fix needed here.
- **V (1 document): a PNG FOP's image loading can't get past.** A 1-bit palette PNG whose zTXt chunk names
  compression method 9 (PNG defines only 0). The JDK reads its pixels, but `PNGMetadata.getNativeTree` indexes its
  one-entry table of method names with 9 (ArrayIndexOutOfBoundsException). xmlgraphics-commons asks for that tree
  before it chooses a loader (`ImageLoaderFactoryRaw.isSupported`), without a catch, so the page failed.
  `FOConversionImageHandler.withoutUndefinedTextCompression` drops such zTXt and iTXt chunks from the copy docx4j
  writes for FOP. A text chunk is ancillary, so nothing drawn changes. The upstream fix is xmlgraphics-commons' (or
  the JDK's): sent to the fork's session, with a synthetic repro, to record.
- **T and W** went to the fork's session on 2026-11-29 with the FO FOP sees and round 3's stacks: T, the fork's
  `WordLineLayoutManager` (a sublist past the end); W, FOP's `FilledArea.applyVariationFactor` (a leader's area with
  no adjusting info, 2 documents).
- **Round cr089-p5** (staged 2026-11-29, VM go 486, run 12:18 to 12:23 after cr043-c2; 8 cases and 2 controls, all
  silent, no repair; read by the portfolio and here). Both shapes reproduced on the probes first (m01 to m03 an NPE in
  `PageDimensions`; y00 and y01 refused by FOP); m04 (no `w:pgMar`) and the controls converted.
- **J2 (1 document): a `w:pgMar` with no margins** (`<w:pgMar w:header="720" w:footer="720"/>`). Word reads every
  absent margin as 1440 twips, side by side, whether one is absent (m02 `w:left`, m03 `w:top`), all four (m01), or the
  whole `w:pgMar` (m04, its header and footer distances 720); its save writes them in, and each PDF equals the
  control's (text at x 72.02, first baseline 83.30, 28 lines on page 1, 3 pages). `PageDimensions` now fills an absent
  margin with 1440 (`ABSENT_MARGIN_TWIPS`) on its own copy of the `w:pgMar`, so the document is as it was; an absent
  header or footer distance was already 720. `Balance`'s estimate of a column's height took an absent top or bottom
  margin as 0; 1440 now.
- **Y (1 document): a merge that narrows into `w:gridAfter`.** docx4j spanned the merged cell four rows at two columns
  and wrote the gridAfter cell in the column the merge held: FOP refused the row (six columns for five). Word (y00, y01)
  draws the merge down through the narrower row at its width, a step in its right edge, with no border between, and
  gives the merged content's extra height to the last row the merge spans in full (r3 in y01). `TableModelCell`: a
  continuation narrower than the merge above it ends the merge and is a cell of its own, as a continuation with
  nothing above it already was; the merge spans the rows where it is full width, and FOP gives the extra height to
  the last of them, as Word does. The border Word doesn't draw is drawn (§8 U10). The control's save (y02) normalised
  its grid, joining columns 4 and 5, which every row spanned.
- **Tests.** core-tests `PreprocessGuardTest` (10: a step that changes the copy part-way and throws, skipped, its
  change gone, the steps before it run again; two such; strict; no copy; no report; the steps named; a part the copy
  can't read, left out and reported, and under strict; `Docx4J.clone` as before; a part with no content copied as
  null). export-fo-tests `ErrorHandlingTest` (+2: a step made to fail through public API, a style whose name only
  `FieldHyperlinkStyle` can't read; best-effort's report, strict's exception), `PdfNotLostTest` (+6: Q, R twice, U,
  S, X; X's checked to fail with the fix taken out; then +2, J2 against explicit 1440 margins, the document left as it
  was, and Y's merge spanning three rows; then +1, a negative font size, integer and universal, alone at the
  paragraph's size and under a 16 pt character style at 16 pt), `LenientIntegerTest` (round cr043-c's readings),
  `PngTextChunkForFopTest` (4: the fixture breaks the JDK's tree; the chunk
  dropped and the pixels equal; anything else untouched; the document complete under strict).
- **Gate (D4 to V).** core-tests 2,827, export-fo-tests 1,160, none failed. Fidelity b581 (23027fd57 with the above)
  against b580 (HEAD), both on 2.12-docx4j.2: 0 movers, every event count equal, all four corpora and the 326 probes
  identical. Round 3's 18 lost and 20 refused documents again under strict: of the 18, 12 now complete (Q's 4, R's
  two absent parts, U, S, X's 3, V), 1 refused (R's unreadable header: `render.preprocess.failed`, converted by
  best-effort) and 5 lost (J2 and Y, waiting on cr089-p5; T and W's two, the fork's); the 20 refused as before, their
  codes equal. Round 3 now stands at 19,974 complete, 21 refused, 5 lost (0.03 %).
- **A negative font size, found while reading round cr043-c: drawn at the run's inherited size** (Jason, 2026-11-29:
  "Use the run's inherited size instead, record Word's behaviour as a defect"). `w:sz w:val="-24"` (an integer;
  CR-066 D7 holds it as read) gave `font-size="-12.0pt"` (`FontSize.setXslFO`), which FOP refuses
  (`IllegalArgumentException: min (4000) > opt (0)`): the whole PDF lost, on 17.3.7 too. `w:sz="0"` and
  `w:sz="65512"` converted. Word reads -24 in 16 unsigned bits, 65512, and draws the run at its largest size, 1638 pt
  (cr043-c p14, the universal `-12pt`): recorded as Word defect WD-006 (the portfolio's `docs/word_defects.md`; WD-005
  narrowed to the twips measures). Now
  `StyleUtil.apply(HpsMeasure, HpsMeasure)`, through which every level of a run's properties is merged (document
  defaults, the paragraph style's chain, the character style, the run's own), passes over a negative `w:sz`, `w:szCs`
  or `w:kern`, so the size beneath it stands, a character style's included; `FontSize` writes no negative size
  whatever the path, the enclosing size holding. `parseHps` keeps a universal measure's sign, as Word does. Not seen
  in round 3's 20,000 documents. The recommendation was (a), Word's reading, wrapped and at most 1638 pt; (b) was
  chosen.
- **Gate (J2, Y, the negative font size, the half-point sign).** core-tests 2,827, export-fo-tests 1,163, none
  failed. Fidelity b582 (the working tree, phase 5 in full) against b580, both on 2.12-docx4j.2: 0 movers, every event
  count equal, all four corpora and the 326 probes identical.
- **T and W, from the fork, 2026-11-29.** W was the fork's (fop/CR-058, Enterprise §6.6 item 87): a tab's leader
  replaced by a run of underscores (`WordLeaders.setLeaderPattern`) in a new `FilledArea` that never took FOP's
  adjusting info, reached by a justified line's `LineArea.finish`. T was the fork's (fop/CR-059, item 88): Word mode's
  emergency break splits an over-long word in a narrow column, and the column-balancing trial (CR-026) primed its copy
  at the wide column, so its replayed cut overran. Drop r106 (2.12-docx4j.3-SNAPSHOT, code 5fff5f8c8): gated b584 on
  r106 against b583 on r105, the working tree on both: 0 movers, events and the 326 probes equal (and b583 against
  b580, 0 movers). Round 3's 38 documents under strict on r106 with phase 5: of the 18 lost, 17 complete and 1 refused
  (R's unreadable header, by design); the 20 refused as before. **Round 3 now stands at 19,979 complete, 21 refused,
  0 lost** (with 2.12-docx4j.2: 3 lost, T and W's). Merged into 2.12-docx4j.3 by fast-forward at aaedb99a4 on
  Jason's word (fork session; its release jars equal r106's); 2.12-docx4j.3 unreleased.
- **Table widths in a unit or a percentage, after round cr043-d1: followed** (Jason, 2026-11-29: "follow Word"; §8
  U8). The round (docx4j-python's, 14 probes and 2 controls, all silent) found Word reading a universal measure in
  `CT_TblWidth/@w:w` on every holder (`w:tblW`, `w:tcW`, `w:tblInd`, `w:tblCellMar`, `w:tcMar`, `w:tblCellSpacing`,
  `w:wBefore`) as twips, with its sign, of type `dxa` whatever `w:type` said; and `50%` under `pct` as 2500. docx4j
  dropped them all. Now `wml.xsd` types the attribute `ST_MeasurementOrPercent`, as ECMA-376 does from its second
  edition (`ST_DecimalNumber` until now), restricting `xsd:integer` as docx4j's twips and half-point measures do (first
  `xsd:string`, changed before the push at docx4j-generated-objects-ts's word: its generator, without docx4j's
  binding, would have turned the width into a string in every port; the generated Java is the same), bound by
  `bindings.xjb` to `LenientInteger.parseWidth`: a universal measure
  at the twips rates with its sign kept (`universal(.., keepSign)`), a percentage as whole percents times 50 (after
  round cr089-w1, below; N x 50 with the fraction, as docx4j-python's, until then), anything else `parse`'s. Which type the reading gives depends on `w:type`,
  read after `w:w` or before it, so `parseWidth` marks its reading (`WidthReading`, a `BigInteger`) and
  `TblWidth.afterUnmarshal` settles it (`LenientInteger.typeWidth`, patched in by `ModifyGeneratedSources`, the
  parent-pointer plugin owning that method): a unit's width becomes `dxa`, a percentage's `pct` (kept under `pct`
  only, and dropped under another type, until round cr089-w1), and a plain `BigInteger` takes the mark's place. The save writes
  Word's form (`w:w="2835" w:type="dxa"`). A percentage is counted in the part's lenient-read line
  (`Report.getPercentage`). The layout needed nothing: it reads the twips as it reads an integer, and already passes
  over a negative table width (d14, which Word too lays out as automatic). `w:wBefore` is read but, as before, not
  drawn (a `w:gridBefore` is its grid column's width). Tests: core-tests `LenientIntegerTest` (+4: every holder,
  the sign, the types, the percentage's forms and types, the save, the report, a copy); export-fo-tests
  `TableWidthUnitTest` (2: each of the 14 probes, saved and loaded, gives the FO its Word-saved form gives, and every
  probe's but d08's differs from the FO with the width dropped; d04 and d14 give a PDF). **Gate:** core-tests 2,831,
  export-fo-tests 1,165, none failed. Fidelity b585 (the working tree) against b584, both on r106: 0 movers, every
  event count equal, all four corpora and the 324 probes identical, as expected: none of the corpora's 557 documents,
  Word's re-saves, gives a width in a unit or a percentage. **Round 3's 20,000 documents:** 4 do (0.02 %): `w:tcW`
  `100.0%` with `w:wBefore` and `w:wAfter` `0.08%` under pct (one), cell margins and an indent of `0pt` and a
  `w:start` of `5.40pt` (two), and three tables at `w:tblW` `100%` under pct (one). All 4 complete under strict before
  the change and after it. The first three draw the same (no word moved); in the fourth the three tables, bordered
  boxes, now span the text column, as 100 % does, where they stopped short of it, and their text rewraps.
- **Table widths: round cr089-w1** (2026-11-29; Jason: "let's do those measurements", of the choices above Word
  hadn't been measured on; §8 U8 has the readings). Word reads a percentage under any `w:type`, making it `pct`, and
  reads its number as an integer attribute, whole percents. `LenientInteger.percentage` now reads `[+-]?digits[.digits]%`
  (either digit group empty, as `parse`'s), the whole percents times 50; `typeWidth` gives a percentage `pct` whatever
  `w:type` said, as it gives a unit `dxa`, and drops nothing. The layout needed nothing: a negative or zero percentage
  is fitted to its content (w07, w10; 93.2 pt against Word's 91.23, the same as an automatic width), and a `pct`
  indent is ignored (w13), as in Word. Of round 3's 4 documents, one changes reading: `0.08%` under `pct` (a
  `w:wBefore` and a `w:wAfter`) is 0, not 4. Not followed, for Jason's word: `w:tblCellMar/w:start` and `w:end` (§8
  U8). Tests: `LenientIntegerTest` (the percentage test rewritten from the round: every type, every form, the
  forms still dropped); `TableWidthUnitTest` +16 (each probe gives the FO its Word-saved form gives; with the width
  dropped, the FO is the same only for `w:wBefore`, the ignored `pct` indent, and `w:start`, which docx4j's layout
  didn't read; it does since round cr089-w2, below). **Gate:** core-tests 2,831, export-fo-tests 1,165, none failed. Fidelity b586 against b585, both on
  r106: 0 movers, every event count equal, all four corpora and the 324 probes identical. Round 3's 4 documents:
  complete under strict, no word moved from b585.
- **Cell margins: `w:start` over `w:left`, `w:end` over `w:right`, after round cr089-w2** (Jason, 2026-11-29: "Add
  w:start and w:end to the single-cell margin type in wml.xsd and regenerate the bindings; Have the layout's margin
  code take w:start over w:left and w:end over w:right"; §8 U8 has the round). `wml.xsd`'s `CT_TcMar` gains
  `w:start` and `w:end` (as `CT_TblCellMar` has them), so a cell's are kept through a load and a save; they were
  dropped at load ("unexpected element"). `org.docx4j.model.table.CellMargins` (new) gives a holder's left and right as
  Word reads them: `w:start` where it has a value, else `w:left`; `w:end`, else `w:right`. Every reader of a cell
  margin goes through it: `AbstractTableWriter` (the margins in the column widths, the cell properties from the
  table, its conditional formats and a row's `w:tblPrEx`), `PropertyFactory` (a cell's), and export-fo's
  `TableWriter` (the table's shift by its first cell's left margin, a right-aligned table's overhang). `StyleUtil`
  reads each level so before merging (its `w:start` is its left, over its own `w:left`), and holds the result as
  `w:left` and `w:right`, as Word saves it; `isEmpty` and `areEqual` see `w:start` and `w:end` (a margin given only
  as `w:start` had been empty, so it never reached the effective table properties). Across levels, the higher level's
  side wins whichever element gives it (unmeasured). On the round's own inputs docx4j now puts the given margin where
  Word does (text 28.25 pt inside the border against Word's 28.32, 42.27 against 42.59; the right-to-left table's too,
  28.01 and 42.51); until now it drew 14.25 and 21.26 (left and right) or its default. Not changed, seen on the way:
  the round's inputs have no styles part, and for a side they give no margin Word sets the text about 0.7 pt inside the
  border (its `w:right` 10 in the save) where docx4j draws its built-in Normal Table's 108 (5.65 pt). Tests:
  core-tests `CellMarginsTest` (3: either order, both holders, a start with no value; a cell's start and end through
  a marshal and a save; the levels merged, empty and equal); export-fo-tests `CellMarginStartEndTest` (2: each of the
  round's 10 probes gives the FO its Word-saved form gives and not the FO of docx4j's old reading; a cell's start
  survives a save); `TableWidthUnitTest`'s w16 now read. **Gate:** core-tests 2,834, export-fo-tests 1,167, none
  failed. Fidelity b587 against b586, both on r106: 0 movers, every event count equal, all four corpora and the 324
  probes identical (Word's re-saves write `w:left` and `w:right`). Round 3's 6 documents with `w:start` or `w:end`:
  all complete under strict before and after; 5 draw the same (the one cell `w:start` of 283 is an empty header
  cell's); in the sixth, whose table margins are `5.75pt` (115) where docx4j drew its default 108, one justified line
  in a cell is 0.7 pt narrower, so its last word wraps, and the cell's next line moves with it.

## 11. Phase 9, as built (30 November 2026)

- **AM, a body with no paragraph.** `AbstractWmlExporter.preprocess` no longer refuses a body holding no block (a
  `w:sectPr` alone, or nothing): after the preprocess, a body still holding none gets one empty `w:p`, as Word's save
  adds it (U16), so the section's one page is drawn, its headers and footers with it. The paragraph goes into the
  working copy; with `PP_COMMON_DEEP_COPY` off, into the caller's package, as the steps' changes do, logged at INFO.
  Added after the steps, it also covers a body a step empties. A `w:document` with no `w:body`, or no main part, is
  refused as before (unmeasured). HTML output takes the same paragraph (the exporters share the preprocess).
  Test: `PdfNotLostTest.amABodyWithNoParagraph` (U16's m01 shape, a 504 by 360 pt page with its header, against a
  control with its empty paragraph; an empty `w:body`).
- **AQ and AQ2, the numeric picture.** `FormattingSwitchHelper.formatNumber` reads a picture's sections, split at
  each `;` outside a quoted literal: a negative number takes the second, formatted on its magnitude; zero the third
  where there is one, else the first; any other the first; sections after the third unread; an empty section, or
  `''`, empty text (U18's q00 to q02 exactly, from Word's saves). In a section, the places before the decimal point
  are each the picture's own now: each `0` a digit, each `#` with no digit a space, a grouping comma between two
  digits only (so dropped among the spaces), a negative number's sign before its first digit where the picture has
  no `-` or `+` (q03: `$-1,234.50`, `$   0.00`). The rounding and the places after the point are as before
  (DecimalFormat, its "uniform filler", unmeasured), as are `-`, `+` (the sign's place; nothing for a number not
  negative), `x` and the anomalies the formatter refuses. A comma before the digits (`,0.00`) now groups by three,
  where DecimalFormat grouped by one (`1,2,3,4.50`). **Ten expectations in `FormattingSwitchHelperNumericTests`
  changed** (`$###` of 15 is `$ 15`, `##.##` of 9 is ` 9`, `$##0.00 'is the sales tax'` of 3.89 is
  `$  3.89 is the sales tax`, ..), and `MergeFieldEvaluatorsTest`'s `$#,##0.00` of 150 is `$ 150.00`: they held
  docx4j's own output, and Word writes the spaces (q03; CR-067's merge probe M08 printed `$ 150.00`, which
  `MergeProbeWordTest` read without its spaces until now: the tolerance is gone). Microsoft's description of `#`
  (`{ = 9 + 6 \# $### }` displays `$ 15`) says the same. A user-visible change to mail merge output: the CHANGELOG
  says so. Tests: `FormattingSwitchHelperNumericTests.sections`, `.signAndZeroWithNoSections`.
- **AP, a text box too low for a line.** `FOTextBoxes.holdsNoLine`: a box whose height less its top and bottom
  insets (with the stroke's half) is under 1 pt, the line of Word's smallest font, is drawn without its text: a
  DrawingML shape's (`XsltFOFunctions.createShapeTextBox` marks the container, `docx4j-no-text`, and both routes
  leave out its paragraphs) and a VML box's (`FOPictWriterAbstract`). Not where the box grows with its text
  (`a:spAutoFit`, `mso-fit-shape-to-text`) or turns it (`vert`, `layout-flow`). **The rule departs from §4's
  ("one line's height or one character's width")**: the width does not decide, by a measurement already made, corpus
  document 4083's check marks (VML boxes 3.55 pt wide, 22.4 pt high inside), whose text Word draws and docx4j has
  matched within 1.2 pt since 17.3.6; and the line is the least one, 1 pt, not the box's own text's, since where
  between the two Word stops drawing is unmeasured (U17 open). A box with room for a 1 pt line keeps its text, as
  before. Test: `PdfNotLostTest.apATextBoxTooLowForALine` (both routes; the corpus box, a VML one, the 4083 shape, a
  control and an autofit box).
- **AN, an EMF+ pen's dashes.** `HemfPlusPen.dashesInPenWidths`: the pen's DashedLineData times its width, as GDI+
  reads it (`Pen::SetDashPattern`); a pen of no width as one unit wide (as `HwmfGraphics.getStroke` draws it); a
  pattern adding up to less than the pen's width, or to nothing, drawn solid. The dash offset is not a length in
  POI's drawing (it is read only as "alternate" where 0): unchanged. POI's own `HemfPlusPen` is the same: to be told
  (§7). Test: `HemfPlusPenDashTest`.
- **AO, a compound text outline.** `ShapeRenderer.strokeText` works a compound or inside line's bands out a group of
  glyphs at a time (`contourGroups`: the outline's contours whose boxes, grown by the line's width, meet), on line
  segments (flattened at 0.02 pt), where `band` worked them out on the whole run's curves; no band of one group can
  reach another, so the bands are the whole run's. Flattening alone was not enough (the whole run's flattened strokes
  ran out of heap inside `Area`, 51 s). And a size guard: bands that would pass 1,000,000 segments are left out, the
  run's outline reported `render.wordart.outline` (WordArt's existing code). A shape's own compound line is
  unchanged. On 9090fb3884: FO 160 MB to 13.9 MB, its longest path 120 MB to 7.1 MB, 33 s to 5.5 s. Against the old
  bands, drawn at 8 pixels a point: under a pixel in a thousand more than a pixel off, hairline seams where a glyph's
  contours overlap, which each way fills differently (`TextOutlineBandsTest`). No document in the fidelity corpora
  or the bridge's probes has a compound text outline; Word's drawing of one is unmeasured (CR-083 drew it by its
  shapes' bands).
- **AR and U20, `xsi:nil`.** `org.docx4j.jaxb.XsiNil`: a `StreamReaderDelegate` hiding every `xsi:nil` attribute,
  in `JaxbXmlPart.inputStreamToXSR` under `McBranchSdt.wrap` (whose reader must stay outermost: `rootNamespaces`
  checks its type), which serves the direct unmarshal and the mc preprocessor's; on the binder route
  (`JaxbXmlPartXPathAware`), the attribute removed from the DOM beside each `McBranchSdt.rename`, the binder's DOM
  then as its tree (a caller's DOM given to an XPath-aware part's `unmarshal(Element)` too, as McBranchSdt's
  renaming already is); `JaxbXmlPart.unmarshal(Element)` (a plain part) removes it and puts it back after. Tests:
  `XsiNilTest` (cr089-nil1's n00 to n09 and a nil `w:t` holding text, on the StAX, binder and mc preprocessor routes,
  each read with its markers and saved with no `xsi:nil`; AR's empty nil `w:t` an empty text, not null),
  `PdfNotLostTest.arXsiNilAsWordReadsIt` (a nil `w:tbl` and style, which lost the PDF, and AR's `w:t`, complete
  under strict).
- **The gate and the runs.** b597 (phase 9 on r108's three jars) against b596 (669785356's code, round 6's jars, a
  fresh control; b596 against b595 0 movers too): 0 movers, every event count equal, the four corpora's scoreboards
  and the probes identical; 97 s, run alone. core-tests 2,878, export-fo-tests 1,184, chart-render 371, 0 failed.
  Round 6's 7 documents under strict, each alone: AM's 57d2828d4d, AN's 817b0ed8cc, AO's 9090fb3884, AP's
  a326fce96a, AR's 07f54a70ea and AQ's 4dfc67f60d complete, nothing left out; V2's 230b0b4332 lost, as set aside.
  Word's probes: q00 to q03 with their caches emptied give Word's twelve results through the PDF route, spaces and
  all; cr089-nil1's n00 to n09 and xn0, xn2 to xn4 give Word's PDFs marker for marker (n04 and n07, which lost the
  whole PDF, among them). **Committed 2026-11-30** as 5636c75d7 (Jason: "commit").

## 12. Phase 10, as built (1 December 2026)

- **AS, a bookmark before a table cell's paragraph in a text box.** `BookmarkMover` takes a text box's content
  (`w:txbxContent`, reached through `v:textbox`, `wps:wsp`, or a `wp:anchor` or `wp:inline`) as a block container of
  its own: the paragraph the box is anchored in, and any bookmarks waiting outside, are set aside on the way in and
  restored on the way out, so a bookmark among the box's blocks moves into the next paragraph there (the cell's), as
  one does in the body. On leaving a paragraph the mover restores the paragraph it was in (it set null, so a bookmark
  in the anchor's paragraph after the box moved to the next paragraph, and one waiting before the anchor's paragraph
  went into the box). It walks the content's own list (the walk's children of a `wp:anchor` are a copy, from which a
  moved bookmark was never removed: it was there twice). A bookmark after the box's last paragraph goes to the
  anchor's paragraph. Behind it, G's fallback (`FOExporterVisitorGenerator.takesOnlyBlocks`) knows the placeholder
  `w:tc` a cell's content is collected under, so with the mover switched off (`PP_COMMON_MOVE_BOOKMARKS`) the anchor is
  an `fo:block` in the cell. No Word probe: a bookmark is invisible. G's two tests check both now (the `fo:block` with
  the mover off, the paragraph's `fo:inline` with it on). Tests: `PdfNotLostTest.asABookmarkBeforeACellParagraphInATextBox`
  (seven shapes, VML and DrawingML, an exact-height row, the mover on and off, strict, a link finding its target),
  `BookmarkMoverTextBoxTest` (12). Built by Fable in its own worktree; the corpus document converts complete under
  strict in 3 s.
- **AV, a metafile's inverted bitmaps.** The document's WMFs (a PostScript driver's) show each piece of a picture by
  SRCINVERT of its bitmap, a black polygon (black brush, null pen), and SRCINVERT again: 74 pairs in the larger, each
  interleaved with a strip's pair that no polygon reaches (so nothing). Worse than §4 read it: Batik 1.20 writes
  `AlphaComposite.SRC_IN` (SRCINVERT) and `SRC` (SRCAND) as an `feComposite` on `BackgroundImage` over a white
  `feFlood`, so on the SVG route an icon drawn SRCAND mask then SRCINVERT bitmap (every OLE package icon) came out on
  a black box, where Word draws it on white. `HwmfGraphics.pairInvertedBitmaps` (docx4j's copy of POI) finds the
  pairs before the records are played (one record class, the same bitmap bytes, source and destination);
  `drawImage` draws a pair once, at its second record, clipped to the black drawn between (a solid black fill,
  BLACKNESS, DPa with a black or patterned brush), or with a SRCAND mask between it, the mask's white made
  transparent (the mask read in its own colours: POI recolours a 1-bit bitmap in the pen and background colours, and
  its device context begins black on black, which inverted two sample masks); the black is not painted, but for any
  outside the bitmaps it was drawn for. A SRCINVERT on its own (538 of the catalogue's 908 metafiles with one: an icon
  after its SRCAND mask) is drawn with its black transparent; SRCAND as the bitmap over white (what the filter drew).
  No bitmap is drawn with a composite but SRC_OVER, so the SVG has no `BackgroundImage` filter (one was in 4.3% of the
  catalogue's metafiles, for SRCAND), and no guard was added: it would have nothing to catch. A top-down bitmap (POI's
  `getBMPData` gives none) is not paired, and draws as before. Checked: of the gate corpora's 143 drawable metafiles 2
  change (`14_en-US_sdt_fields3_num_tbl_2907`'s icons, their black box gone, as in Word's PDF), 0 on the raster route;
  250 catalogue metafiles with SRCINVERT (filters in 231 before, 0 after; the boxes round icons gone, clipped
  pictures appearing) and 400 with SRCAND alone (320 pixel-identical, 80 by resampling). On a41ba2895a: 5 s under
  strict, nothing left out (it timed out at 300 s). Tests: `WmfInvertedBitmapTest` (7, WMFs built in code, checked by
  pixel), `PdfNotLostTest.avAMetafilesInvertedBitmaps`. Built by Fable in its own worktree; committed beadb8b13.
- **AV's follow-ups** (Jason, 2026-12-01: "let's handle Top-down bitmaps", "SRCPAINT let's do (b) as part of phase
  10"; Fable, the same worktree). *Top-down DIBs:* `HwmfBitmapDib.getBMPData` and `hasBMPData` refuse a height of 0
  only, so a top-down bitmap (negative height), which POI gave nothing for, is drawn (the BMP built is ImageIO's: the
  DIB as stored after a 14-byte file header) and pairs like any other. Of the catalogue's 253 WMFs with SRCINVERT, 64
  have one (35 distinct: 34 go from a black silhouette to the picture, clipped); in a 16-folder sample, 41 of 23,084
  metafiles with bitmaps (21 distinct: 17 plain pictures not drawn at all now are). None upside down, mirrored or
  sheared (all 56 looked at); the gate's 143 unchanged. *SRCPAINT and SRCAND, option (b):* of the catalogue's 86,698
  SRCPAINTs, 80.3% are a 1-bit bitmap with the picture's SRCAND straight after it, 18.3% a picture straight after its
  SRCAND mask, 0.8% on their own. A SRCAND and the SRCPAINT that is the next bitmap record, to the same place (within a
  unit or 1%; the mask black and white; either record class), are drawn once, the picture with its mask's white
  transparent, as Word's PDF holds it (a picture with a 1-bit soft mask); the mask is held, and drawn as a SRCAND on its
  own where anything else is drawn first. On its own a SRCAND is drawn without its white (d AND 1) and a SRCPAINT
  without its black (d OR 0; over a white page GDI leaves white, so nothing shows): exact over white and over black
  respectively, and exact for the 80%. A 1-bit DIB from StretchDIBits is read in its own two colours for these, not
  POI's pen and background colours (EMF BitBlt and StretchBlt keep POI's: GDI colours a monochrome bitmap there); a
  SRCPAINT bitmap that can't be read is not drawn (POI's grey placeholder lay under the next SRCAND's white). POI drew
  SRCPAINT opaque, black and all, and (since AV) SRCAND over white, which hid it. Gate corpora: 2 of 143 change, the
  option button of `15_de-AT_sdt_tbl_3765` (black corners gone, round, as Word's PDF at 600 dpi) and
  `15_it-IT_num_tbl_11741`'s image4.wmf by resampling only. Catalogue samples (1,238 metafiles): black corners and boxes
  gone, pictures over colour no longer on white boxes, no black page, inverted mask, filter or timeout. Tests:
  `WmfInvertedBitmapTest` (15: a picture through its mask, also top-down and with drawing between; a lone SRCAND and a
  lone SRCPAINT; white made for a picture then the picture; the top-down pictures), `PdfNotLostTest.avAMetafiles...`
  (a mask-and-picture control). **Open, for Jason:** (1) a 1-bit DIB under SRCCOPY (or a lone SRCINVERT) keeps POI's
  recolouring with the pen and background colours: 2 of the 17 newly drawn top-down pictures (one picture in two EMF+
  images) come out white on black where the DIB is black on white; GDI's StretchDIBits uses the DIB's own colour table;
  (2) 1 logo of 150 mask-and-picture pairs goes black (a mask, an all-black SRCPAINT, then the picture as SRCAND: read
  literally, GDI blackens it too; Word's drawing unmeasured, a probe candidate); (3) EMF StretchBlt and BitBlt colour a
  1-bit bitmap with the pen colour where GDI uses the text colour; a mask one unit off a flipped destination not paired;
  POI's device context's black background (GDI's is white) and its ignoring ROP2. (1) and (2) ruled the same day (§4),
  (3)'s pen colour with them; the rest still open.
- **1-bit bitmaps and a SRCAND onto nothing, as Word draws them** (Jason: "read 1-bit SRCCOPY bitmaps in their own
  colours", "Replace ruling 2 with Word's rule as recommended", "Coloured SRCAND bitmaps drawn onto blank space: match
  Word"; Word rounds cr089-av1, av1x and av2x, §8 U22; Fable). *1-bit:* the DIB's own colour table in every record
  (POI drew each in the pen's colour with the background colour's bits transparent, in a device context that begins
  black on black); a WMF `DIBBITBLT` or `DIBSTRETCHBLT` whose table is black then white in the text and background
  colours (`HwmfGraphics.monochromeImage`, `HwmfBitmapDib.isBlackThenWhite`; white until the background is set).
  `EMR_BITBLT`'s bitmap is drawn (POI read it with `EMR_STRETCHBLT`'s source size, and drew nothing), and
  `EMR_STRETCHBLT`'s `crBkColorSrc` no longer stays in the device context. Gate corpora: 6 of 143 change, five BitBlt
  pictures of `15_it-IT_num_tbl_11741` that were blank and one 1-bit drawing that was inverted. Catalogue samples: 79 of
  117 WMF 1-bit pictures, 29 of 30 EMF BitBlts, 43 of 229 EMF 1-bit pictures change, all to the right picture; docx4j
  matches Word on all 31 cases of the 1-bit probe. Tests: `MonochromeBitmapColoursTest` (Word's result case for case,
  29 probe metafiles in `metafiles-1bit/`). *SRCAND onto nothing:* `HwmfGraphics` keeps the bounding rectangles of what a
  metafile has painted opaque (up to 64, then their bounds; only where the pre-scan finds a SRCAND bitmap); a SRCAND
  bitmap is drawn in its colours over them and ANDed with Word's key (13,11,12) over nothing, its white see-through
  either way. Gate corpora: 0 of 143. Catalogue: of the lone coloured SRCANDs (511 metafiles, 250 distinct) 130 turn
  nearly black, among them official seals; the masking idioms and 1-bit bitmaps don't change. Word's own drawing of
  two catalogue seals confirms it (round cr089-av2x: a red seal drawn black, a seal on a near-white ground a solid
  black square, as docx4j now draws them; the round's other two documents' pictures lie off the page). Differs from
  Word where a SRCPAINT whitens only part of its rectangle (probe L8, a shape no real file showed). Tests:
  `WmfInvertedBitmapTest` (17).
- **AT, the numbers, as decided (§4).** `Formula.Symbols.of(package, setting)`: the setting (a conversion's
  `setNumberSymbols`, else the property `docx4j.Fields.Numbers.Symbols`: `host`, or three characters, decimal, group,
  list), else the document's `w:decimalSymbol` and `w:listSeparator` where each is one character, else the decimal of
  `docx4j.Fields.Numbers.DecimalSymbol` (`.` unless set: "its decimal part") with the list separator `,` (`;` where the
  decimal is `,`); the group separator the other of `.` and `,`, `,` where the decimal is neither; U+00A0, U+202F and
  U+2019 grouping too (`Symbols.groups`). `FieldContext.numberSymbols` is it, and every consumer takes it: the formula
  parser, `Conditional`, a table cell's text (`FieldSources.cellsOf`), `FormattingSwitchHelper.applyFormattingSwitch`
  (a new overload takes the context's symbols; the old reads the document's), `NumberExtractor(Symbols)` (the
  constructor taking a decimal symbol deprecated) and `FieldUpdater`. *The parser* (`Formula.scanNumber`): a group
  separator before 3 or more digits is dropped (it took exactly three), fewer ends the number, so the parser meets the
  separator as Word does (`0,85`: "!Syntax Error, ,"; in a function's arguments the list separator); a recorded `/`
  gives "!Invalid Character Setting" for every formula. *The default format*: the operands' most decimals (2 where none
  has any), trailing zeros dropped, grouped with the separator an operand used. *The picture*
  (`FormattingSwitchHelper.formatNumberSection`): the decimal symbol the point, any grouping character turning grouping
  on (the first typed is written), any other character among the places a literal at its place counted from the point,
  written among spaces too (de-CH's `" , 13/86"`); after the point each `0` a digit and each `#` a digit or, on a
  trailing zero, a space; an `x` after the point the kind of the place before it (as the old uniform filler made
  `.000x` and `.###x`); an odd number of `'` Word's "Error! Picture string contains unmatched quotes."; the result's
  symbols the triple's, the run's language no longer read. **Departures from §4's text, unmeasured and as before:**
  spaces at the end of the number are not written, nor the point where nothing follows it (`##.##` of 9 stays ` 9`;
  Word's own trailing spaces unmeasured, invisible but under an underline); the rounding stays DecimalFormat's.
  `FormattingSwitchHelperNumericTests`' 36, 37 (each `0` after the point a digit: ` 9.006000`, ` 9.0060 0`), 66, 67
  and 71 (`#%#`, `#$#`, `#'y'#`: literals at their place, `3%3`, where docx4j refused them) changed, and `FormulaTest`'s
  `=0.001` (`0.001`, was `0`); `ExpressionProbeWordTest`'s F07 (`=2^0.5`) is Word's 1.4 now, its tolerance gone.
- **The dirty flag and a failed evaluation.** `FieldsCombiner` carries a complex field's begin `w:fldChar` `w:dirty`
  to its `w:fldSimple`; `AbstractFldSimpleWriter.CachedElseEvaluatedHandler` evaluates a dirty field over its cached
  result, and where that evaluation throws, writes the cached result and reports `render.field.cached` (nothing left
  out); a field with no cached result as before. The writer holds the field being written (`toNode`, a thread-local)
  for its handlers. DOCPROPERTY keeps its own property (`docPropertyCachedResult`), dirty or not.
- **The dates.** A `\@` picture's names in the language of the field's first run (`FieldContext.runLanguage`: its
  direct `w:lang`, else the effective, by `PropertyResolver`), in the writer and in `FieldUpdater`; `FieldContext`'s
  language, where none is set, is the document's default (`documentLanguage`), where it was null (the platform's;
  the formatter now reads a null language as the platform's too). The picture's formatter
  writes Windows' AM/PM designators (`windows-date-time-formats.tsv`; de-DE's are empty: `h:mm AM/PM` is `3:05 `), the
  Gregorian calendar and ASCII digits always. A CREATEDATE, SAVEDATE or PRINTDATE with no picture:
  `WindowsDateFormats.shortDateLongTime`, the short date and long time of the document's default language from the same
  table (574 cultures, read on the VM with `GetLocaleInfoEx` and `LOCALE_NOUSEROVERRIDE`, round cr089-at5's read-back),
  a language alone or an unlisted region its own country's culture, en-US where the document names none. DATE and TIME
  with no picture are unchanged (unmeasured).
- **Tests, against Word.** `NumberSymbolsWordTest` (core-tests; the purpose-built probes and Word's results in
  `fields/cr089-at/`): each probe given a window's symbols, its fields updated, every field Word's but the named
  departures: at12 as en-AU (23 of 25; F25's no-break space groups by the ruling, F06's last places a double's: Word
  holds 14 significant digits there, one case), at11 as de-DE (24 of 25, F25), at21's numbers as en-AU (20 of 22; N10 and
  N11's U+2019 group, by the ruling, as de-CH's), with `/` as fa-IR (22 of 22, every formula "!Invalid Character
  Setting"), at33's negatives as en-AU (11 of 12; G08's `(1234.5)`, unmeasured) and with U+066B (12 of 12), at34's
  Persian forms as en-AU, fa-IR with `.` and fa-IR with U+066B (36 of 36), and the dates: at22, at31 and at32 (14 each)
  but D01 and D02 where the document names no default language (en-US's, by the ruling), D07's fa-IR names (Word's
  Windows names use the Arabic yeh and U+060C, Java's CLDR names differ) and D12's lt-LT `vas.` (docx4j trims an
  abbreviation's period, from Word's German, 17.1.0; Windows' abbreviations unmeasured beyond these two languages).
  `PdfNotLostTest.atANumericPictureInTheDocumentsSymbols`: AT's own formula through the PDF route under strict
  (`15.060.240,96`), a list in the document's `;`, dirty simple and complex fields evaluated, a clean one kept, a
  failing one's cached result reported, a date picture's month in its run's German, and the conversion's own symbols.
- **The gate and the runs.** b598 (phase 10 on r108's three jars) against b597 (phase 9's jars; no code changed
  since 5636c75d7): 0 movers, every event count equal, the four corpora's scoreboards and the probes identical; 100 s,
  run alone. core-tests 2,905, export-fo-tests 1,187, chart-render 371, markdown 180, 0 failed. Round 7's documents
  under strict, each alone: AS's c3d9b2fe7f, AV's a41ba2895a (5 s) and AT's 56b124efe3 complete, nothing left out
  (AT's evaluated field `627.773,96`, as de-DE's Word gives that formula); U2's 25f4e176e0 refused as before (not
  pursued), V2's two lost as set aside. Enterprise `attempts.md` has the entry (9b752d0).
- **The follow-ups' gate.** b599 (top-down DIBs and SRCPAINT, with CR-050 phase 6's text-model changes beside them, on
  r108's three jars) against b598: 0 movers, every event count equal, the four corpora's scoreboards and the probes
  identical; 98 s, run alone (the option button's corners are pixels, moving no line). core-tests 2,924 (with
  `ToggleWordTest`), export-fo-tests 1,187, chart-render 371, markdown 180, 0 failed. Round 7's six documents under
  strict on the new jars, each alone: as at b598 (AS's, AV's in 5 s and AT's complete; U2's refused; V2's two lost).
- **The 1-bit and SRCAND gate.** b600 (Word's 1-bit rule and the SRCAND onto nothing, on r108's three jars) against
  b599: 0 movers, every event count equal, the four corpora's scoreboards and the probes identical; 98 s, run alone (6
  of the gate's 143 metafiles change, pictures within their frames). core-tests 2,930, export-fo-tests 1,187,
  chart-render 371, markdown 180, 0 failed. Round 7's six documents as at b598.
