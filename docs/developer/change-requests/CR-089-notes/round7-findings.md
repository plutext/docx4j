# CR-089 round 7 (D2): 50,000 documents under strict, on 2.12-docx4j.3-SNAPSHOT (findings)

Run 2026-11-30 on Jason's word ("CR-089 let's do another 50,000 document sample, in strict mode, against
2.12-docx4j.3-SNAPSHOT"; "do round 7"), D2's sixth larger sample, after phase 9. Documents are named by sha256; the
corpus is not redistributable, and nothing here quotes its text.

## 1. The sample and the run

- **The sample** was drawn by the portfolio session as rounds 2 to 6 were (`round3-findings.md` §1): uniform, for no
  feature, from the same 3,234,746 eligible catalogue documents, less phase 0's 1,000 and rounds 2 to 6's 180,000 (all
  181,000 eligible, which leaves 3,053,746). `random.Random(2026113007).sample` over the sorted sha256s, with round 3's
  script unchanged; list, README, script, exclusion list and summary in `~/fidelity-cc/owed/2026-11-30-cr089-r7/`
  (the list's sha256 5f4bbc5fdfe8a371, the exclusion list's 388bcc9ee2865992). All 256 shards, 6,131 MB (mean
  123 KB). None of the 50,000 is in an earlier round's outcomes.
- **What ran:** docx4j at e10905fda (HEAD: phases 1 to 9), its four modules changed since 17.3.7 (generated-objects,
  core, chart-render, export-fo) from a build of that head (phase 9's `XsiNil` and `FOTextBoxes.holdsNoLine` checked
  in the jars); the docx4j FO renderer 2.12-docx4j.3-SNAPSHOT as merged at cc2465b9a, whose jars equal the fork's drop
  r108 (sha-checked), as round 6; the 17.3.7 releases of the modules unchanged since; docx4j-export-fo's default
  fonts; logback 1.5.19; no `docx4j.properties` (so linked pictures not fetched, D3). No pom changed since round 6.
- **The harness** is round 2's `StrictBatch` (`~/fidelity-cr030/tools/cr089-strictbatch/`), with round 6's artefact
  closed: after a timeout (strict's or best-effort's) it writes the line and ends its JVM, and `run-round.sh` starts
  the slice again at the next document in a fresh JVM. Round 6's versions are kept beside them (`*.r6`). Each
  document to PDF with `Docx4J.toFO` under strict, and where refused again under best-effort; 300 s each, no PDF
  kept. Four JVMs of 3 GB (26 GB available), no Word bridge round running or queued (the portfolio's word): 51
  minutes. The one timeout restarted its slice once (slice 2, at index 31,943); every document has one line.
  Round 6's lost and caught were checked on this head in phase 9 (its §11): 6 complete, V2's lost as before.
- **The regression check:** each lost and caught document again, one JVM each, on this head; on round 6's head
  (339fb2e93, before phase 9) with the same renderer, for phase 9's regressions (its `xsi:nil` filter on the load
  path and its numeric-picture rewrite were the ones to watch); on docx4j 17.3.7 as released with 2.12-docx4j.2
  (`BatchPdf`, phase 0's harness, since 17.3.7 has no strict); and on this head with Apache FOP 2.12. Full stacks
  from `LostDetail` (best-effort, FO kept) and a part reader; thread dumps for the timeout at 45 s and 120 s.

## 2. The result

| Outcome | Documents | Share (Wilson 95 %) |
|---|---|---|
| **Complete** under strict | 49,956 | 99.91 % (99.88 to 99.93 %) |
| **Refused** by strict, converted by best-effort | 40 | 0.08 % (0.06 to 0.11 %) |
| **Lost** either way | 4 | 0.01 % (0.003 to 0.02 %) |

Of the 4, 3 failed and 1 timed out. **None is a regression:** each is lost the same way on round 6's head (339fb2e93),
on 17.3.7 (with .2) and on this head with Apache FOP 2.12, so none is phase 9's and none the fork's. Round 6 lost 5 of
50,000 (0.01 %) on 339fb2e93. None of round 6's docx4j classes recurs (AM, AN, AO, AP, nor AQ or AR among the caught);
V2 recurs twice. Two of the 4 are docx4j's, each a new class: AS, a bookmark at a table cell's start in a text box
(phase 0's G one level down, in a table, where phase 1's fix doesn't reach), and AV, a metafile's inverted bitmaps.
The guards caught one new class, AT, and round 5's U2 again. Times: median 82 ms, 90th percentile 0.36 s, 99th 2.3 s; the longest
completions 85 s, 87 s and 134 s.

## 3. Refused by strict (40): what was left out

| Code | Documents | What |
|---|---|---|
| `render.picture.linked` | 29 | a linked picture, not fetched (D3's default) |
| `render.shape.child_not_drawn` | 4 | a DrawingML group's child docx4j doesn't draw |
| `render.wordart.content` | 2 | WordArt holding a drawing, left as text (CR-083 D9) |
| `render.picture.missing` | 2 | a picture whose part holds no data |
| `render.smartart.no_engine` | 1 | a SmartArt diagram with no cache on a layout the engine doesn't reproduce, drawn as its text |
| `render.element.failed` | 1 | the walk's guard (phase 3): class AT, §5 |
| `render.preprocess.failed` | 1 | the preprocess guard (phase 5's D4): class U2 (round 5's), §5 |

Every one converts under best-effort and says what it lacks.

## 4. Lost either way (4), by class

| Class | Lost | Documents | Where it fails | Whose |
|---|---|---|---|---|
| AS. A bookmark at a table cell's start in a text box | 1 | `c3d9b2fe7f…` | FOP refuses the FO: "`fo:inline` is not a valid child of `fo:block-container`". A text box (`wps:txbx`, Word 16) holds a one-cell table whose cell begins `w:bookmarkStart` (a TOC target, `_Toc…`) before its paragraph; the row is exact-height, so the cell's content is in phase 5's clipping `fo:block-container`, but without it the `fo:inline` would sit in the `fo:table-cell`, refused alike. `BookmarkMover` (preprocess) is meant to move a block-level bookmark into the next paragraph, and moves one only when it meets it outside a paragraph (`currentParagraph == null`); inside a text box it is still inside the anchor's paragraph, so it leaves the cell's bookmark where it is, and `BookmarkStartWriter` writes the `fo:inline`. Its `finally` also sets `currentParagraph` to null, not back to the anchor's, on leaving the box's first paragraph. Phase 1's fix for G (a bookmark among a text box's own blocks, `FOExporterVisitorGenerator`: written as an `fo:block` where its parent takes only blocks) doesn't apply: during the walk a cell's content is collected under a placeholder `w:tc` (the table model's), not yet an `fo:table-cell`, so `takesOnlyBlocks` says no. Probe (2026-11-30, strict): a bookmark before a body cell's paragraph converts; one before a text box's paragraph converts (the box's own writer); one before a cell's paragraph in a text box fails, "not a valid child of `fo:table-cell`" | docx4j's (`BookmarkMover`), since before 17.3.7 |
| AV. A metafile's inverted bitmaps | 1 | `a41ba2895a…` | timeout, in FOP's `PDFImageHandlerSVG` rasterising one of docx4j's SVGs: Batik's `SVGComposite` compositing (at 45 s) and Java2D image transforms (at 120 s), alone in a fresh JVM. The document (5 pages, Microsoft Office Outlook 12) holds WMFs of 25 MB and 7 MB; docx4j's SVG for the larger (0.6 s to write) has 149 bitmaps, many with `filter="url(#alphaCompositeSrcIn)"`, a filter compositing `SourceGraphic` `in` `BackgroundImage`, some scaled 4 times. docx4j's copy of POI's `HwmfGraphics` draws a bitmap whose raster operation is `SRCINVERT` with `AlphaComposite.SRC_IN` (half of the XOR-AND-XOR idiom for a masked bitmap), Batik's `SVGGraphics2D` writes that composite as the filter, and FOP can draw it only by rasterising everything beneath each such bitmap | docx4j's (POI's code; upstream the same) |
| V2. A picture xmlgraphics can't read | 2 | `bcc636b648…`, `e12d58fa4d…` | TIFFs (LZW CMYK 2033 by 804, Word 16; LZW RGB 400 by 372, LibreOffice 7.0) that xmlgraphics' loader falls back on reading by raster: `TIFFImageReader.readRaster` unsupported, as rounds 5 and 6's (uncompressed RGB there) | xmlgraphics-commons / ImageIO; docx4j could test the picture first |

**Against round 6's head, 17.3.7 and the renderers:** all 4 are lost on 339fb2e93 and on 17.3.7 with .2 the same way
(AV's timeout too, at 300 s on each), and on this head with Apache FOP 2.12 (AV timing out there too). AS's FO and
AV's SVG are docx4j's, before FOP's work.

## 5. Caught by the guards (2, among the refused)

| Class | Documents | What | Against 17.3.7 |
|---|---|---|---|
| AT. A numeric picture in a comma-decimal locale's form | 1: `56b124efe3…` | 24 `=` fields whose instruction has `\# "#.##0,00"`, a picture with `.` grouping and `,` decimal, in a Lithuanian document (Word 14, `w:decimalSymbol=","`, `w:listSeparator=";"`, `w:themeFontLang lt-LT`), whose formulas also write their numbers with `,` decimals (`=52000000/3,4528`). Word's cached results are in the locale's form (a space between groups, as lt-LT). One field's cached result is empty, so CR-067's evaluator formats it, and `FormattingSwitchHelper`, which reads a picture with `.` decimal and `,` grouping, throws `FieldFormattingException`; the walk's guard leaves the field out, reported. Not phase 9's: on 339fb2e93 the old formatter threw too ("Malformed pattern"), phase 9 only changed the message | converted, the field left out silently (the writer registry's catch, before phase 3) |
| U2. A part JAXB can't read for one value (round 5's) | 1: `25f4e176e0…` | the package says LibreOffice 7.6.1.2 (Windows), round 5's LibreOffice 24.2. Its two headers each hold an OLE object whose `v:shapetype` has `o:spt="ole_rId1"` (and `ole_rId3`): `o:spt` is a float in the VML schema (a shape type's number, 75 for a picture frame), so JAXB refuses the whole part (`NumberFormatException` in `DatatypeConverterImpl._parseFloat`). The headers are read lazily, so the document loads, and the conversion's deep copy can't read them; phase 5's preprocess guard leaves the two headers out, reported. In a main part the same markup fails the load, which keeps such documents out of every draw (the catalogue's "docx4j_load ok") | lost (`deepCopyFast`, an NPE) |

Both convert under best-effort, U2's where 17.3.7 lost it; what each lacks is in the report. AT's field is left out as
17.3.7 left it, now said. U2's producer is LibreOffice again (a second version, a second platform): on Jason's
principle (phase 8) named and not accommodated, its prevalence gathered before a fix is decided (phase 8's scanner
for U2's shape is written and timed, not run).

## 6. What each needs, as read so far

Decided 2026-12-01 (Jason: "commit; open phase 10; AT: run a Word probe; U2: ignore for now, that is an ancient
version of LibreOffice"): CR-089's phase 10 for AS and AV, not started; AT's Word probe first; U2 not pursued; V2 set
aside as before. AT's Word rounds (cr089-at1, cr089-at2) then found that Word reads a formula's numbers and picture
by the machine's separators, never the document's (CR-089 §8 U21), and AT went into phase 10 with its rule the same
day (Jason: "yes to all 3"; CR-089 §4). As read at the round:

- **AS.** Either or both: at the root, `BookmarkMover`'s walk treating `w:txbxContent` as a new block container (the
  anchor's paragraph kept aside while in it and restored after, not set to null), so the cell's bookmark moves into
  the cell's first paragraph as in the body, and G's own bookmarks with it; or G's fallback taking the cell's
  placeholder `w:tc` as a parent that takes only blocks. Word's own markup (Word 16), and a bookmark is invisible, so
  no Word probe is needed; the probe above is the test.
- **AV.** Either of: the SVG route drawing a `SRCINVERT` bitmap without a composite that needs the background (as
  `SRCCOPY`: the masked-bitmap idiom's net effect is the bitmap where the mask is black, so a fidelity change, wanting
  a check of the corpora's WMFs with raster operations), or a guard on the SVG docx4j writes (a `BackgroundImage`
  filter, or a count of them, left out or drawn plain and reported), as AO's path guard. POI's own code is the same,
  so a POI note too (as AK's and AN's).
- **AT.** Read a numeric picture, and the formula's numbers, with the document's `w:decimalSymbol` (and the other of
  `.` and `,` as grouping) where it is `,`, and the locale's grouping character in the result. Word formats by the
  system's regional settings, which docx4j can't know; the document's settings record its author's. A Word probe
  under a comma-decimal system locale (the VM's own regional settings not yet read) would measure it: the picture,
  the formula, and the grouping character. Until then the field is left out and reported, as now.
- **U2.** As round 5 left it (phase 8: named, not fixed): the report names LibreOffice; `producers.md` now counts two
  documents in 1,125 of LibreOffice's. Running phase 8's scanner over the catalogue would give its prevalence (and the
  load survey's main-part failures with `o:spt` not a number the load-time cases). Word's reading unmeasured.
- **V2.** Set aside (Jason, round 5).
