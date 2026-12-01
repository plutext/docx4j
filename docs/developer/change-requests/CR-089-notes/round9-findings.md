# CR-089 round 9 (D2): 50,000 documents under strict, on 2.12-docx4j.3-SNAPSHOT (findings)

Run 2026-12-01 on Jason's word ("CR-089 let's do another 50,000 document sample, in strict mode, against
2.12-docx4j.3-SNAPSHOT"; "do round 9"), D2's eighth larger sample, after the fork's merge of round 8's three fixes.
Documents are named by sha256; the corpus is not redistributable, and nothing here quotes its text.

## 1. The sample and the run

- **The sample** was drawn by the portfolio session as rounds 2 to 8 were (`round3-findings.md` §1): uniform, for no
  feature, from the same 3,234,746 eligible catalogue documents, less 281,268: phase 0's 1,000, rounds 2 to 8's
  280,000 and phase 6's AH list (268 of them in no round), which leaves 2,953,478.
  `random.Random(2026120109).sample` over the sorted sha256s, with round 3's script unchanged; list, script, exclusion
  list and summary in `~/fidelity-cc/owed/2026-12-01-cr089-r9/` (the list's sha256 c5aa7038d6174db3, the exclusion
  list's 053622da16c8dbe0). All 256 shards, 6,084 MB (mean 122 KB, largest 5.2 MB). None of the 50,000 is in an
  earlier round's outcomes.
- **What ran:** docx4j at 82600725b (HEAD), its four modules changed since 17.3.7 (generated-objects, core,
  chart-render, export-fo) from a clean build of that head. Since round 8's 25c60411f: CR-050 phase 7 (the
  inspector), CR-093 and CR-094 (a family's bold and italic faces as FOP is told of them and as macOS finds them),
  CR-037's chart text ascent (`VerticalMetrics`), and test changes; Guava's bump is in the documents4j modules, not
  on this classpath. The docx4j FO renderer 2.12-docx4j.3-SNAPSHOT as merged at fd9e74812, whose jars equal the
  fork's drop r109 (sha-checked): fop/CR-065, CR-066 and CR-067, round 8's AY, AW and AX. The 17.3.7 releases of the
  modules unchanged since; docx4j-export-fo's default fonts; logback 1.5.19; no `docx4j.properties` (so linked
  pictures not fetched, D3). No pom on this classpath changed since round 8.
- **The harness** is round 7's `StrictBatch` and `run-round.sh` (`~/fidelity-cr030/tools/cr089-strictbatch/`),
  unchanged: each document to PDF with `Docx4J.toFO` under strict, and where refused again under best-effort; 300 s
  each, no PDF kept; a JVM ended after a timeout and its slice started again. Four JVMs of 3 GB (21 GB available), no
  Word bridge round running or queued (the portfolio's word, which held rounds until the run ended): 49 minutes. No
  timeout, so no restart; every document has one line.
- **The regression check:** each lost and each caught document again, one JVM each: on this head; on round 8's head
  (25c60411f) with r108, for the merge's and docx4j's changes since; on docx4j 17.3.7 as released with
  2.12-docx4j.2 (`BatchPdf`, phase 0's harness, since 17.3.7 has no strict); and on this head with Apache FOP 2.12.
  Full stacks from `LostDetail` (best-effort, FO kept) and `CaughtStack`.

## 2. The result

| Outcome | Documents | Share (Wilson 95 %) |
|---|---|---|
| **Complete** under strict | 49,949 | 99.90 % (99.87 to 99.92 %) |
| **Refused** by strict, converted by best-effort | 46 | 0.09 % (0.07 to 0.12 %) |
| **Lost** either way | 5 | 0.01 % (0.004 to 0.02 %) |

All 5 failed; none timed out. **None is a regression:** each is lost the same way on round 8's head with r108 and on
17.3.7 with .2, so none is the merge's (r109) and none docx4j's changes since round 8. One is docx4j's, a new class:
AZ, a default style with no name (a debug message, before the conversion starts). One is the fork's, a new class: BA,
its unequal-column balancer restarting from no position (it converts on this head with Apache FOP 2.12). Three are
pictures: V2 twice (TIFFs, both the very picture in round 5's `4346e5a5d7…` and round 8's `c546858151…`), and a new picture class, V4, an RGBA
PNG carrying a `tRNS` chunk (lost on Apache FOP 2.12 too). Round 8 lost 4 of 50,000 (0.01 %) on 25c60411f. None of
round 8's fork classes recurs (AW, AX, AY, fixed in r109). The guards caught 2, both earlier classes, both lost on
17.3.7: round 5's AL (a VML size with a decimal comma) and U2 (LibreOffice 7.6.1.2 again). Times: median 82 ms, 90th
percentile 0.36 s, 99th 2.4 s; the longest completions 77 s, 123 s and 212 s (§2a).

### 2a. The two longest

Each again alone, on the four configurations of §1's check. Neither is a slowdown (each as slow on round 8's head
and on 17.3.7), and alone each is within the 300 s with room (at most 173 s); the 212 s was four JVMs sharing the
machine.

| Document | In the run | This head | Round 8's head | Apache FOP 2.12 | 17.3.7 with .2 | Where the time goes (stack samples on this head) |
|---|---|---|---|---|---|---|
| `873c7ce333…` (Word; app.xml says 2 pages) | 212 s | 143 s (161 s again) | 173 s | 159 s | 161 s | docx4j's walk writing the FO (four of four samples: `handleP`, `HiddenText.endsCell`, `PropertyCatalogue`, `XsltFOFunctions.createBlock`): `document.xml` is 38 MB, 540,785 paragraphs of which 540,682 are empty (`<w:p/>` with only rsids), about 0.26 ms a paragraph |
| `f4cdf88d38…` (Word, 26 pages) | 123 s | 100 s | 104 s | 100 s | 104 s | FOP drawing docx4j's SVGs of two WMFs of 2.6 MB and 2.4 MB (three samples: two in FOP's `PSImageHandlerSVG.shouldStrokeText`, recursing through the SVG by `ChildNodes.item`, called from `PDFImageHandlerSVG.handleImage`; one in `PDFGraphics2D` writing a path) |

Neither is CR-089's (both complete under strict); recorded as the round's tail.

## 3. Refused by strict (46): what was left out

| Code | Documents | What |
|---|---|---|
| `render.picture.linked` | 36 | a linked picture, not fetched (D3's default) |
| `render.shape.child_not_drawn` | 4 | a DrawingML group's child docx4j doesn't draw |
| `render.wordart.content` | 3 | WordArt holding a drawing, left as text (CR-083 D9) |
| `render.smartart.no_engine` | 1 | a SmartArt diagram with no cache on a layout the engine doesn't reproduce, drawn as its text |
| `render.element.failed` | 1 | the walk's guard (phase 3): class AL (round 5's), §5 |
| `render.preprocess.failed` | 1 | the preprocess guard (phase 5's D4): class U2 (round 5's), §5 |

Every one converts under best-effort and says what it lacks.

## 4. Lost either way (5), by class

| Class | Lost | Documents | Where it fails | Whose |
|---|---|---|---|---|
| AZ. A default style with no name | 1 | `a3d851b6c9…` | `NullPointerException` in `StyleDefinitionsPart.getDefaultStyle` (:343), from `getDefaultTableStyle`, `MainDocumentPart.fontsInUse` and `FOSettings.setOpcPackage`: before the conversion starts, so under strict and best-effort alike and outside every guard. The package's default table style (`w:default="true"`) has no `w:name`, which the schema allows (`CT_Style`'s `name` is optional); the method finds it and builds its debug message, `s.getName().getVal()`, whether or not debug is on. The package names no producer (no `docProps/app.xml`; six parts from a generator: OnOff values written `true`, `on` and `off`, every style `w:customStyle="false"`). Given a name (a copy of the package, its table style alone changed), the document converts under strict. Over round 9's 50,000, 645 documents hold a style with no name (562 of them table styles, 82 paragraph, 1 character) and 643 of them convert (one refused for a drawing): only a default style reaches the line | docx4j's (`StyleDefinitionsPart`), since before 17.3.7 |
| BA. The fork's unequal-column balancer: a restart from no position | 1 | `a621727bdf…` | `NullPointerException` in `RestartAtLM.getRestartAtLM` ("position" is null), from the fork's `UnequalColumnBalancer.readAgain` under `layTrial`, `findCap` and `PageBreaker.balanceUnequalColumns`: fop/CR-026 phase B's balancer, where round 8's AY was (AY was its trials' state on the grid units, fop/CR-065; this is its restart). WPS Office 9.1. One A4 landscape page sequence: a section of two columns with `w:equalWidth="0"` and widths of 6,767 and 6,766 twips, which docx4j writes as `fox:column-widths="338.35pt 338.3pt"` (`LayoutMasterSetBuilder.markColumnWidths` treats widths within 5 % as equal only for a renderer that doesn't balance), then a continuous one-column section (`span="all"`); 2 tables, 5 lists. With the columns marked equal (a copy, `w:equalWidth="1"`), the document converts under strict | the fork's (Apache FOP converts it) |
| V4. An RGBA PNG with a `tRNS` chunk | 1 | `2552987e4e…` | `RuntimeException` "PNG image already has alpha, cant have tRNS chunk." in xmlgraphics-commons 2.12's `PNGFile.parse_tRNS_chunk` (`ImageLoaderRawPNG`), under FOP's `PDFPainter` drawing the picture: an 850 by 140 PNG, 8 bits a sample, colour type 6 (RGB with alpha), with a 32-byte `tRNS` chunk, which the PNG specification forbids for colour types 4 and 6; every chunk's CRC is right. Word 16. ImageIO says it ignores the chunk (a warning) and then fails on it ("Failed to read a chunk of type" `tRNS`); with the chunk dropped (a copy), ImageIO reads the picture, 850 by 140 with its alpha | xmlgraphics-commons (and ImageIO); docx4j could drop the chunk, or test the picture first |
| V2. A picture xmlgraphics can't read | 2 | `46eb3bc484…`, `a0838af6ff…` | TIFFs that xmlgraphics' loader falls back on reading by raster: `TIFFImageReader.readRaster` unsupported, as rounds 5 to 8's. Both hold one picture, `image3.tif`, 45,260 bytes (LZW RGB, 8 bits a sample, 119 by 79; sha256 ea2a6053d00565ec), Word 16 and Word 14: the very picture of round 5's `4346e5a5d7…` and round 8's `c546858151…`. Four of the eight documents lost to a TIFF since round 2 hold this one picture | xmlgraphics-commons / ImageIO; docx4j could test the picture first |

**Against round 8's head, 17.3.7 and the renderers:** all 5 are lost on 25c60411f with r108 and on 17.3.7 with .2 the
same way, at the same line. BA converts on this head with Apache FOP 2.12; AZ fails there too (before FOP), and V4
and V2 are lost there too.

## 5. Caught by the guards (2, among the refused)

| Class | Documents | What | Against 17.3.7 |
|---|---|---|---|
| AL. A VML picture's size with a decimal comma (round 5's) | 1: `0b8e126022…` | 9 VML pictures (`w:pict`, a `v:shape` of type `_x0000_t75`) whose style writes each length with a decimal comma (`width:7,00pt`, `margin-left:384,48pt`): `WordXmlPictureE10.getStyleVal`'s `Float.parseFloat` throws, and the walk's guard leaves each picture out, reported (9). The package names no producer (no `docProps/app.xml`; a generator's three parts and nine JPEGs named `imageN_M.jpeg`); round 5's was PHPWord | lost (the `NumberFormatException`, "7,00") |
| U2. A part JAXB can't read for one value (round 5's) | 1: `4c6a557391…` | LibreOffice 7.6.1.2 (Windows), as round 7's: header 1's OLE objects, `v:shapetype` with `o:spt="ole_rId1"` and `ole_rId3` where VML's schema has a float; JAXB refuses the part, the preprocess guard leaves the header out, reported | lost (`deepCopyFast`, an NPE) |

Both convert under best-effort, where 17.3.7 lost them; what each lacks is in the report. AL now comes from a second
producer (unnamed; round 5's was PHPWord), U2 a third time (LibreOffice 7.6.1.2 twice, 24.2 once): on Jason's
principle (phase 8) named and not accommodated.

## 6. What each needs, as read so far

- **AZ.** docx4j's, and not a broken producer's markup: a style with no name is schema-valid, so phase 8's principle
  doesn't apply. `getDefaultStyle`'s message would read the name only where there is one; `getDefaultParagraphStyle`
  has the same line twice (:296, guarded by its loop's own test, and :313, the `style0` fallback's, not guarded).
  Beside it, `s.getType().equals(type)` fails alike on a default style with no `w:type` (the type is optional, a
  paragraph style by default): none of round 9's 50,000 has one (4 hold a style with no type, none of them a default
  one, all 4 converting). docx4j-core reads `getName().getVal()` in 41 places; which of them a nameless style
  reaches in a conversion is unread, but 643 documents holding nameless styles convert. A fix with a test (a default
  table style with no name), on Jason's word.
  **Fixed 2026-12-02** (Jason: "Fix AZ now", yes): `getDefaultStyle` compares `type.equals(s.getType())` and builds
  its message only with debug on, through `describe(Style)`, which reads a name only where there is one; the `style0`
  fallback's message uses it too. `NamelessDefaultStyleTest` (docx4j-core-tests): a nameless default table style
  (AZ's shape), a nameless default paragraph style and a typeless default style, through `getDefault*Style`,
  `fontsInUse` and `PropertyResolver`; all three fail on 82600725b at :342 and :343 and pass with the fix, and
  core-tests pass. `a3d851b6c9…` converts under strict on 82600725b + the fix with r109. The two other places a
  nameless style threw, outside the conversion, fixed with it (Jason: "fix the two other places which throw on a
  style with no name"): `protectRestrictFormatting` read every style's name (now: the default paragraph style is
  kept, named or not; a nameless style the document uses is kept and locked, by its id, the key `getStylesInUse`
  gives; an unused one is removed), and `TocStyles` the default paragraph style's. Two more tests in
  `NamelessDefaultStyleTest` (`ProtectDocument.restrictFormatting`, `TocStyles.getTocStyles`). Reading
  `protectRestrictFormatting` found an older defect, fixed too (Jason: "then fix the older protectRestrictFormatting
  bug"): `getStylesInUse` gives style ids, which it looked up as names, so a style in use and not allowed whose id
  isn't its name (`Heading1`, "heading 1") was removed while the document still named it, and its latent exception
  stayed locked; now matched by id (and by name, as a caller may give). `ProtectRestrictFormattingTest` (3 tests; 2
  fail without it). core-tests pass (2,952).
- **BA.** For the fork's session, with its FO, the stack and Apache FOP's result, as round 8's AW, AX and AY went: a
  reading first (reproduced on fd9e74812, cut down, and placed against fop/CR-026 phase B and fop/CR-065), then a fix
  on Jason's word. Not r109's: lost on r108 and on .2 alike. A docx4j-side avoidance exists but is not proposed: the
  columns are one twip apart (an equal split, rounded), and read as equal the document converts; docx4j writes such
  widths exactly on purpose once the renderer balances (`markColumnWidths`: the fidelity gate's 11126 went from 0.956
  to 1.000 on r27 with them), so where the balancer fails is the fork's to say.
  **The fork's reading (2026-12-02; sent that day, Jason: "yes"; notes in the fork's
  `~/fop-session-tools/2026-12-02-cr089-r9/fork/README.txt`):** reproduced on r109 through `Docx4J.toPDF` (not
  from the FO alone: without Source Han Sans CN the text is set in a substitute and the break falls elsewhere). The
  fork's own, from fop/CR-026 phase B (1d6dd8be6, in every release since 2.11-docx4j.6); a new fork CR's shape
  (fop/CR-068), not AY's; not upstream. Cause: page 1's columns end inside a table, so the page breaker carries the
  rest of its last row to page 2's list; page 2 ends at the `span="all"` block and is balanced by trial; the trial
  reads the list again on a throwaway tree with the carried elements at its head, whose positions name the page's
  own managers; a capped trial (62.93pt) ended column 1 just after the carried row, and `RestartAtLM` looked for the
  page's flow manager in the trial's tree and ran off its end. Cut down to plain XSL (`cut/b32.fo`): fails on r109
  in both modes, laid out by Apache FOP 2.12; bisected to r26 (1d6dd8be6; r25 lays it out). No silent variants: the
  walk matches only identical managers, so such a break throws or is declined; a sweep of 594 generated FOs in both
  modes (1,188 renders) threw on 312 with r109, always at that line. Fix sketch (an overlay, not built): `readAgain`
  declines a break whose position isn't on the trial's tree, as it does one inside a table; all 1,188 lay out, every
  word drawn once, and the 876 r109 laid out are byte-identical; the document converts (2 pages, the same characters
  as Apache FOP's and as the `equalWidth="1"` copy's). Its limit: where the best balance would end column 1 just
  after the carried rows, the columns come out less even (unmeasured). docx4j side: writing near-equal widths as
  equal avoids this document but not the class (175/175.05pt fails as often as 140/210pt, 104 of 396 each), so no
  docx4j change. Recorded as Enterprise CR-001 §6.6 item 101 (Enterprise 86d3148); building on Jason's word.
  **Built and merged (2026-12-02):** fop/CR-068 on Jason's word ("build fop/CR-068"), drop r110 (7a14f252f; only
  `UnequalColumnBalancer` differs from r109); gated here as b604 against b603: 0 movers, every event count equal,
  scoreboards and probes identical (Enterprise attempts.md 6ce97f3); under strict on r110 `a621727bdf…` complete,
  round 9's 46 refused as before, round 8's AW, AX and AY complete. Merged into 2.12-docx4j.3 at 86466083e (Jason:
  "merge"), its release jars equal to r110's: b604 is the baseline, and round 10 runs on r110.
- **V4.** xmlgraphics-commons', like V2 (set aside, Jason, round 5), but unlike V2's pictures this one is whole: a
  single forbidden chunk. docx4j could drop a `tRNS` chunk from a colour type 4 or 6 PNG before FOP reads the
  picture, or test the picture with FOP's loader first and leave it out, reported; upstream, xmlgraphics-commons
  could ignore the chunk, as ImageIO means to. On Jason's word.
  **Fixed 2026-12-02** (Jason: "do the V4 fix"): `FOConversionImageHandler.pngForFop` (the walk that dropped V's text
  chunks, renamed from `withoutUndefinedTextCompression`) also drops a `tRNS` chunk where IHDR's colour type is 4 or
  6, logged; the picture is then drawn as libpng draws it (libpng warns "tRNS: invalid with alpha channel" and
  ignores the chunk; Pillow reads V4's picture too). Cost, timed over the 1,722 PNGs (82.6 MB) of round 9's first
  3,000 documents: the walk took 212 ns a picture and takes 243 ns, against 4.7 ms a picture to decode them with
  ImageIO; none of the 1,722 is changed, and V4's picture is copied once (5.5 µs). `PngTransparencyChunkForFopTest`
  (docx4j-export-fo-tests): xmlgraphics-commons' `PNGFile` refuses an RGBA fixture with the chunk (the test says
  when it stops, and the workaround can go), the drop gives back the picture as it was without the chunk, alpha
  kept, an RGB picture's `tRNS` (allowed) is kept, and the document converts, complete under strict (it fails on
  82600725b's export-fo with V4's cause). export-fo-tests pass (1,191). `2552987e4e…` converts under strict.
- **V2.** Set aside (Jason, round 5). For the record: one picture (`ea2a6053d00565ec`) is in four of the eight documents
  lost to a TIFF since round 2, so its documents may be a family worth a catalogue count if V2 is taken up.
- **AL, U2.** Named, not accommodated (phase 8); U2 not pursued (Jason, round 7).

The producers (`producers.md`, now over rounds 2 to 9): AZ's package names none, BA's is WPS Office 9.1, V4's and
V2's are Microsoft Office Word (16 for V4 and one V2, 14 for the other).
