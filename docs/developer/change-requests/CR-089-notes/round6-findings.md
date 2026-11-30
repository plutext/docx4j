# CR-089 round 6 (D2): 50,000 documents under strict, on 2.12-docx4j.3-SNAPSHOT (findings)

Run 2026-11-30 on Jason's word ("CR-089 let's do another 50,000 document sample, in strict mode, against
2.12-docx4j.3-SNAPSHOT"; "do round 6"), D2's fifth larger sample, after phases 7 and 8. Documents are named by sha256;
the corpus is not redistributable, and nothing here quotes its text.

## 1. The sample and the run

- **The sample** was drawn by the portfolio session as rounds 2 to 5 were (`round3-findings.md` §1): uniform, for no
  feature, from the same 3,234,746 eligible catalogue documents, less phase 0's 1,000 and rounds 2 to 5's 130,000 (all
  131,000 eligible, which leaves 3,103,746). `random.Random(2026113006).sample` over the sorted sha256s, with round 3's
  script unchanged; list, README, script, exclusion list and summary in `~/fidelity-cc/owed/2026-11-30-cr089-r6/`
  (the list's sha256 6c3d5279866d5960, the exclusion list's d60f1ffa39006f75). All 256 shards, 6,083 MB (mean
  122 KB).
- **What ran:** docx4j at 339fb2e93 (HEAD: phases 1 to 8), its four modules changed since 17.3.7 (generated-objects,
  core, chart-render, export-fo) from a build of that head (phase 7's character guard, phase 8's producer and the
  element depth 512 checked in the jars); the docx4j FO renderer 2.12-docx4j.3-SNAPSHOT as merged at cc2465b9a, whose
  jars equal the fork's drop r108 (sha-checked); the 17.3.7 releases of the modules unchanged since; docx4j-export-fo's
  default fonts; logback 1.5.19; no `docx4j.properties` (so linked pictures not fetched, D3).
- **The harness** is round 2's (`StrictBatch`, `~/fidelity-cr030/tools/cr089-strictbatch/`, unchanged): each document
  to PDF with `Docx4J.toFO` under strict, and where refused again under best-effort; 300 s each, no PDF kept. Four
  JVMs of 3 GB (15 GB available), no Word bridge round running or queued (the portfolio's word): 59 minutes. Checked
  first on round 5's 12 lost and 2 caught: 10 complete (phase 7's J3, X2, S2, AI, M2, AJ, AK and r108's AD and V3),
  V2's two lost as before, AL and U2 caught as before.
- **A harness artefact:** a conversion that times out can't be stopped, so its thread runs on in its JVM, holding a
  core and heap. JVM 0's timeout (`a326fce96a…`, its 7,932nd of 12,500 documents) did, and three of its later
  documents ran out of heap (`bb310e74a5…`, `bb387c8941…`, `e902d4eba7…`, all Word's). Each
  completes alone in a fresh JVM of the same 3 GB (8, 2 and 7 s), so they are counted complete below. Rounds 2 to 5
  had no such case. For round 7, `StrictBatch` could end its JVM after a timeout and `run-round.sh` start the slice
  again after that document.
- **The regression check:** each lost and caught document again, one JVM each, on docx4j 17.3.7 as released with
  2.12-docx4j.2 (`BatchPdf`, phase 0's harness, since 17.3.7 has no strict), and on docx4j HEAD with Apache FOP 2.12.
  Full stacks from `LostDetail` (best-effort, FO kept); thread dumps for the timeout.

## 2. The result

| Outcome | Documents | Share (Wilson 95 %) |
|---|---|---|
| **Complete** under strict | 49,933 | 99.87 % (99.83 to 99.89 %) |
| **Refused** by strict, converted by best-effort | 62 | 0.12 % (0.10 to 0.16 %) |
| **Lost** either way | 5 | 0.01 % (0.004 to 0.02 %) |

Of the 5, 4 failed and 1 timed out. **None is a regression:** each is lost the same way on 17.3.7 (with .2), and on
HEAD with Apache FOP 2.12, so none is the fork's. Round 5 lost 12 of 50,000 (0.02 %) on df192eb5b with r107. None of
round 5's docx4j classes recurs (J3, X2, S2, AI, M2, AJ, AK), nor the fork's AD or V3; V2 recurs once. Four of the 5
are docx4j's, each a new class: AM, a body with no paragraph; AN, an EMF+ dashed pen; AO, a compound text outline;
AP, a text box of 530,000 characters. Two of them run out of heap, the first in these rounds. Times: median 83 ms,
90th percentile 0.39 s, 99th 2.6 s; the longest completions 55 s, 66 s and 88 s.

## 3. Refused by strict (62): what was left out

| Code | Documents | What |
|---|---|---|
| `render.picture.linked` | 40 | a linked picture, not fetched (D3's default) |
| `render.shape.child_not_drawn` | 8 | a DrawingML group's child docx4j doesn't draw |
| `render.smartart.no_engine` | 5 | a SmartArt diagram with no cache on a layout the engine doesn't reproduce, drawn as its text |
| `render.wordart.content` | 5 | WordArt holding a drawing, left as text (CR-083 D9) |
| `render.picture.missing` | 2 | a picture whose part holds no data |
| `render.element.failed` | 2 | the walk's guard (phase 3): classes AQ and AR, §5 |

Every one converts under best-effort and says what it lacks.

## 4. Lost either way (5), by class

| Class | Lost | Documents | Where it fails | Whose |
|---|---|---|---|---|
| AM. A body with no paragraph | 1 | `57d2828d4d…` | `AbstractWmlExporter.preprocess`: "MainDocumentPart empty", before the conversion. The body holds one `w:sectPr` (A4) and no block; docx4j refuses such a body (since 2013, because FOP refuses an `fo:flow` with no block). The package states Microsoft Office Word 12, but 7 of its 21 parts are dated 1980-01-01 in the zip (the rest 2013 and 2019), as a tool rewriting it would leave them | docx4j; Word's reading unmeasured |
| AN. An EMF+ dashed pen | 1 | `817b0ed8cc…` | out of heap in Batik's stroker (`BasicStroke.createStrokedShape`, from FOP's `PDFImageHandlerSVG`), drawing the SVG docx4j writes for the document's one picture, a 1 MB EMF holding EMF+ records (1,013 comments). 531 of its shapes are stroked by EMF+ pens 9,534.5 world units wide (0.75 pt) with a dash pattern of 8 and 4, and docx4j's copy of POI's `HemfPlusPen.applyObject` hands the pattern to the stroke as lengths: dashes of 8 units on edges of 1,062,000, some 200,000 dashes a shape. GDI+ reads a pen's dash pattern in multiples of the pen's width (8 widths, 4 widths: about ten dashes an edge). The EMF's own pens are all solid | docx4j (POI's code; upstream the same) |
| AO. A compound text outline | 1 | `9090fb3884…` | out of heap in FOP's `PDFImageHandlerSVG` writing a path: docx4j's FO is 160 MB from a 936 KB document, one SVG path's `d` 120 MB, another 27 MB, of steps near 0.0005 pt. 30 runs in its text boxes carry `w14:textOutline` 0.75 pt with `w14:cmpd="thickThin"`; CR-083 draws them as glyph outlines (`WordArtRenderer`), and `ShapeRenderer.strokeText` builds a compound line's bands (`band`, `closedBand`) by `Area` arithmetic on round-join strokes of the whole run's outline, which splits every glyph curve into fragments | docx4j's (CR-083, since 17.3.7) |
| AP. A text box of 530,000 characters | 1 | `a326fce96a…` | timeout, in FOP's page breaking of an absolutely placed `fo:block-container` (`getNextKnuthElementsAbsolute`, `findBreakingPoints`; the same frames at 45 s and 120 s); docx4j's FO took 3.8 s. The container is a text box 4.9 by 7.65 pt (`wps:wsp` with a VML fallback, `wrap="square"`, insets 7.2 pt left and right, `a:noAutofit`, `vertOverflow="overflow"`) holding 272 paragraphs, 530,366 characters, nearly all the document's text (532,717 of 538,739 are in its text boxes), all of it white (`background1`) in a white box with a white line. docx4j writes it 2.46 pt wide with no height, so FOP sets a character or two a line | docx4j's FO and FOP's breaking; Word's reading unmeasured |
| V2. A picture xmlgraphics can't read | 1 | `230b0b4332…` | a TIFF (uncompressed RGB, 366 by 109) that xmlgraphics' loader falls back on reading by raster: `ImageLoaderImageIO.getFallbackBufferedImage`, `TIFFImageReader.readRaster` unsupported, as round 5's | xmlgraphics-commons / ImageIO; docx4j could test the picture first |

**Against 17.3.7 and the renderers:** all 5 are lost on 17.3.7 with .2 the same way (the timeout too), and on HEAD
with Apache FOP 2.12. AM fails before the conversion, AO's path and AN's stroke are docx4j's SVG, and AP's container is
docx4j's FO, before FOP's breaking.

## 5. Caught by the guards (2, among the refused)

| Class | Documents | What | Against 17.3.7 |
|---|---|---|---|
| AQ. A number format with sections | 1: `4dfc67f60d…` | 22 complex fields whose instruction has `\# "$#,##0.00;($#,##0.00);''"` (and `;;;''` in one), which docx4j makes simple fields: where the cached result is empty, CR-067's evaluator (since 17.3.5) formats the result, and `FormattingSwitchHelper`, which has no `positive;negative;zero` sections (its javadoc lists them), reads the format as one pattern and throws `FieldFormattingException` at the negative section's `(` ("Can't format arbitrary character between [0\|#]*"); the walk's guard leaves each field out, reported. Any format with sections whose later section puts a character before a digit fails so; the empty literal is incidental (probes q00 to q02 with an empty cache, 2026-11-30, all refused alike). Word 12 | converted, the 22 fields left out silently (the writer registry's catch, before phase 3) |
| AR. A text that is `xsi:nil` | 1: `07f54a70ea…` | 125 `<w:t xsi:nil="true"/>` (and 1,002 `<w:t/>`), each read as a `w:t` JAXBElement of null; the FO walk takes the null for content (`AbstractVisitorExporterGenerator.apply`, an NPE), and the guard leaves each of the 125 paragraphs out of 1,240, reported. The package says Apache POI | lost (the NPE, no guard) |

Both convert under best-effort, AR where 17.3.7 lost it; what each lacks is in the report. AQ's fields are left out
as 17.3.7 left them, now said.

## 6. What each needs, as read so far

Jason, 2026-11-30: "yes to all 3 decisions" (commit round 6; a phase for AM, AN, AO and AP, and AQ and AR; Word
probes first for AM, AP, AQ and AR). Phase 9 (the CR's §4) takes them; V2 stays set aside. Word round cr089-p9 measured
the four (the CR's §8 U16 to U19). Then (Jason, the same day): "commit and start phase 9; hold off on fixing AR for
now. include the number formatter's second defect (the sign and zero) in phase 9", AQ2 in the CR.

- **AM.** What Word draws for a body with no paragraph, **measured on round cr089-p9** (CR §8 U16): one page of the
  section's size, its header drawn, as with one empty paragraph, which Word's save adds. The conversion writes that, an
  empty block in the section, where it now refuses. The check dates from 2013;
  "MainDocumentPart missing" beside it is a different case (no main part at all).
- **AN.** `HemfPlusPen.applyObject`: the dash pattern (and the dash offset) multiplied by the pen's width, as GDI+
  reads it, and a check on the corpora's metafiles with EMF+ dashed pens. POI's own code is the same, so the defect
  is POI's too (as AK's was). A pen's width of zero or a pattern of zero lengths wants a floor, so that no stroke ever
  gets a dash of near zero.
- **AO.** A compound text outline drawn more cheaply: each band as a stroke of its own width on the outline, clipped
  to inside or outside the glyphs, rather than `Area` differences of strokes; or the outline flattened before the
  `Area` arithmetic. Either is a fidelity change to CR-083's drawing, so it wants the gate's WordArt documents. A
  size guard on the path docx4j writes (left out and reported over a limit) would close the class's heap cases
  wherever the next one comes from.
- **AP.** What Word draws for this box, **measured on round cr089-p9** (CR §8 U17): the box and none of its text, the
  corpus document 2 pages; and, in a box big enough for some, the text clipped at the box's bottom though
  `vertOverflow` is `overflow`. So docx4j writes no text for a box too small for a line, as Word, and FOP has nothing
  to break; whether the width or the height decides is unmeasured (a probe of a wide, low box and a narrow, tall
  one). The clipping, which docx4j doesn't do (it grows the box), is a fidelity question beyond AP.
- **V2.** Set aside (Jason, round 5).
- **AQ.** `FormattingSwitchHelper`: a number format's sections, `positive;negative[;zero]`, each chosen by the
  result's sign and formatted alone, as Word reads them (round cr089-p9's q00 to q03: two sections, an empty literal
  zero section, `;;;''`, and none), with `''` as empty text. In `model/fields`, reached since CR-067 evaluates a field
  whose cached result is empty.
- **AR.** A `w:t` of `xsi:nil` read as an empty text (at load, or skipped in the walk as other nulls are). **Measured
  on round cr089-p9** (CR §8 U19): Word reads it as `<w:t/>`, silently, the save and PDF the control's. Apache POI is
  the suspected producer: on Jason's principle (phase 8) the report names it, and a fix waits for his word.

**Phase 9 built** (2026-11-30, the CR's §11; not committed): under strict, each alone, AM's 57d2828d4d, AN's 817b0ed8cc,
AO's 9090fb3884, AP's a326fce96a, AR's 07f54a70ea and AQ's 4dfc67f60d complete, nothing left out; V2's 230b0b4332
lost, as set aside. AO's document: FO 160 MB to 13.9 MB, its longest path 120 MB to 7.1 MB.
