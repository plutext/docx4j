# CR-089 round 4 (D2): 50,000 documents under strict, on 2.12-docx4j.3-SNAPSHOT (findings)

Run 2026-11-29 on Jason's word ("CR-089 let's do a 50,000 document sample, in strict mode, against
2.12-docx4j.3-SNAPSHOT"), D2's third larger sample, after phase 5. Documents are named by sha256; the corpus is not
redistributable, and nothing here quotes its text.

## 1. The sample and the run

- **The sample** was drawn by the portfolio session as rounds 2 and 3 were (`round3-findings.md` §1): uniform, for no
  feature, from the same 3,234,746 eligible catalogue documents, less phase 0's 1,000, round 2's 10,000 and round 3's
  20,000 (all 31,000 eligible, which leaves 3,203,746). `random.Random(2026112904).sample` over the sorted sha256s,
  with round 3's script unchanged; list, README, script, exclusion list and summary in
  `~/fidelity-cc/owed/2026-11-29-cr089-r4/` (the list's sha256 dd30cc101b54e9a1). All 256 shards, 6,172 MB (mean
  123 KB).
- **What ran:** docx4j at f2de48f1e (HEAD: phases 1 to 5), its four modules changed since 17.3.7 (generated-objects,
  core, chart-render, export-fo) packaged from a clean build, not installed; the docx4j FO renderer
  2.12-docx4j.3-SNAPSHOT as the fork's drop r106, whose jars equal the merged head aaedb99a4 (fop/CR-058, CR-059: W,
  T); the 17.3.7 releases of the modules unchanged since; docx4j-export-fo's default fonts; logback 1.5.19; no
  `docx4j.properties` (so linked pictures not fetched, D3).
- **The harness** is round 2's (`StrictBatch`, `~/fidelity-cr030/tools/cr089-strictbatch/`): each document to PDF with
  `Docx4J.toFO` under strict, and where refused again under best-effort; 300 s each, no PDF kept. Five JVMs of 3 GB, not
  round 3's six (20 GB free), with no Word bridge round running: 43 minutes. Checked first
  on round 3's 38 lost and refused documents: 17 complete and 21 refused, as phase 5 left them.
- **The regression check:** each lost document again on docx4j HEAD with the released 2.12-docx4j.2, on docx4j 17.3.7
  as released (with .2; `BatchPdf`, phase 0's harness, since 17.3.7 has no strict), and those failing in FOP on HEAD
  with Apache FOP 2.12. Full stacks from `LostDetail` (best-effort, FO kept).

## 2. The result

| Outcome | Documents | Share (Wilson 95 %) |
|---|---|---|
| **Complete** under strict | 49,924 | 99.85 % (99.81 to 99.88 %) |
| **Refused** by strict, converted by best-effort | 57 | 0.11 % (0.09 to 0.15 %) |
| **Lost** either way | 19 | 0.04 % (0.02 to 0.06 %) |

Of the 19, 17 failed and 2 timed out. **One is a regression** (Z, §4): 17.3.7 converts it in 16 s, HEAD times out
in a preprocess step new since 17.3.7 (CR-092 phase 1, unreleased). The other 18 are lost the same way on 17.3.7, or
further on (one document 17.3.7 lost to J2 now fails at its picture). Round 3 lost 18 of 20,000 (0.09 %) on
ad89220b7; after phase 5 and r106 it stood at 0. None of round 3's classes recurs except as another shape of two
(T2, V2). Times: median 85 ms, 90th percentile 0.38 s, 99th 2.5 s; the longest completions 65 s, 106 s and 113 s.

## 3. Refused by strict (57): what was left out

| Code | Documents | What |
|---|---|---|
| `render.picture.linked` | 43 | a linked picture, not fetched (D3's default) |
| `render.picture.missing` | 4 | a picture whose part holds no data |
| `render.smartart.no_engine` | 4 | a SmartArt diagram with no cache on a layout the engine doesn't reproduce, drawn as its text |
| `render.element.failed` | 3 | the walk's guard (phase 3): classes AG and AH, §5 |
| `render.wordart.content` | 2 | WordArt holding a drawing, left as text (CR-083 D9) |
| `render.shape.child_not_drawn` | 1 | a DrawingML group's child docx4j doesn't draw |

Every one converts under best-effort and says what it lacks.

## 4. Lost either way (19), by class

| Class | Lost | Documents | Where it fails | Whose |
|---|---|---|---|---|
| **Z. A large table's hidden-mark join** (regression) | 1 | `3b9c0ae9b0…` | timeout: `HiddenMarkJoin.markHidden` → `Cell.of` → `PropertyResolver.tableContext`, a new `TableContext` (a walk of the whole table) for every cell; one table of 33,048 cells | docx4j (preprocess, CR-092 phase 1) |
| AA. A paragraph's many breaks | 1 | `898da767a9…` | timeout: `isTrailingBreak` collects the paragraph's leaves again for each `w:br` (16,383 breaks, 114,773 runs, in 25 paragraphs); in docx4j's FO, before FOP | docx4j (since 17.0.5) |
| AB. A relationship cycle | 1 | `9f182740f1…` | `StackOverflowError` in `PartialDeepCopy.deepCopyRelationships`, recursing: each header's and footer's relationships part is a copy of the document's, so a header names itself and the others | docx4j (preprocess) |
| AC. Content controls nested past the parser's limit | 1 | `ed799d655c…` | the main part unreadable: 140 nested block `w:sdt`, depth 286 against docx4j's limit of 256 (`XmlParserLimits`) | docx4j, by design so far; Word's reading unmeasured |
| AD. FOP's footnote page breaking | 7 | `16055aa6ed…`, `a9dd354eb1…`, `dc32574a6f…`, `8c7677155f…`, `252e09d9f1…`, `aa16e131b0…`, `b1356d9c76…` | `PageBreakingAlgorithm.getFootnoteList` / `getFootnoteSplit` (index out of bounds), from `computeDifference`, or from `handleFloat` (`b1356d9c76…`) | 3 the fork's, 4 FOP's (below) |
| AE. FOP's float layout | 2 | `5c18f780e3…`, `4a9d695a5e…` | `PageBreaker.handleFloatLayout`: "Don't know how to restart at position"; anchored drawings, no footnote | the fork's (Apache FOP converts both) |
| AF. Complex-script glyph positioning | 2 | `cb56cc892d…`, `18c599f08e…` | GPOS mark attachment: `MarkToBaseSubtable` (`GlyphSequence.getGlyph` past the buffer) and `MarkToLigatureSubtableFormat1.getLigatureAnchor` (index 2 of 2) | `cb56…` FOP's; `18c5…` the fork's |
| T2. The fork's `WordLineLayoutManager`: `subList` past the end | 1 | `9ea3eebcc6…` | `LineLayoutManager.getNextKnuthElements` (toIndex 70), from `WordLineLayoutManager`: T's symptom, not the shape fop/CR-059 fixed | the fork (Apache FOP converts it) |
| V2. A picture xmlgraphics can't read | 3 | `bb0fa61d94…`, `ff9c5466d7…`, `2ac4812f7e…` | two truncated PNGs (an `IDAT` longer than the bytes left, no `IEND`): `PNGFile` NPE on a null chunk; a TIFF (uncompressed 8-bit grey) whose read fails into `ImageLoaderImageIO.getFallbackBufferedImage`, where `TIFFImageReader.readRaster` is unsupported | xmlgraphics-commons / ImageIO; docx4j could test the picture first |

**On Apache FOP 2.12** (docx4j HEAD, the FO docx4j writes for it): AD's `16055aa6ed…`, `8c7677155f…` and
`b1356d9c76…`, both of AE, AF's `18c599f08e…` and T2 convert, so these 7 are the fork's (its layout, or the FO docx4j
writes for the fork). AD's `a9dd354eb1…` and `dc32574a6f…` fail there the same way, `252e09d9f1…` and `aa16e131b0…` in
another of FOP's footnote paths (`PageBreakingAlgorithm`, `elementLists` null); AF's `cb56cc892d…` and V2's three fail
the same. AD's documents share no one shape: footnotes in table cells (three, one with 66 frames), plain footnotes (two),
a two-column section with anchored pictures, and a single footnote reached from FOP's float handling.

**The fork's reading** (its session, the same day, on the FO above through its `RenderFo`): 12 of the 15 reproduce on
r106. V2's three need their pictures (`v2-media/`), and AF's `cb56cc892d…` converts with the fork harness's fonts
(no Noto Sans Khmer). Apache FOP's strict validation refuses docx4j's `docx4j:` hint attributes, so it ran the FO
without them on both: AE's `5c18f780e3…`, AD's `b1356d9c76…` and AF's `18c599f08e…` still fail on r106 and convert on
Apache FOP, the fork's own; AE's `4a9d695a5e…`, AD's `16055aa6ed…` and `8c7677155f…` and T2 convert on r106 once the
hints are gone, the fork's paths on docx4j's hints. AD's `a9dd354eb1…` and `dc32574a6f…` fail on Apache FOP the same
way, and `252e09d9f1…` and `aa16e131b0…` on the NPE the fork fixed as fop/CR-054 (Enterprise §6.6 item 82), past
which they meet the same IOOBE: those four are Apache FOP's. Its table: `~/fop-session-tools/2026-11-29-cr089-r4/fork/`.
The fork builds nothing until Jason's word.

**Against 17.3.7 and the renderers:**

| Document | r106 (HEAD) | .2 (HEAD) | 17.3.7 (.2) |
|---|---|---|---|
| Z `3b9c0ae9b0…` | timeout | timeout | **converts, 16 s** |
| AA `898da767a9…` | timeout | converts, 287 s | timeout |
| the other 17 | failed | failed, the same | failed, the same (`bb0fa61d94…` at J2's `PageDimensions` first, fixed in phase 5) |

AA is at the limit on every build (its FO alone takes over 120 s), not a regression of the fork's .3. **Z is
docx4j's:** a scratch build of `HiddenMarkJoin` holding one `TableContext` per table (an identity map, the tree
unchanged) converts the document under strict in 17.5 s.

## 5. Caught by the walk's guard (3, among the refused)

| Class | Documents | What | Against 17.3.7 |
|---|---|---|---|
| AG. A table style that isn't a table style | 2: `3207a337d5…`, `673b027be6…` | a `w:tblStyle` naming a character style (8 references, 4 tables reported), or the paragraph style Normal (1 table): `StyleUtil.apply` refuses to merge a style of another type (`getEffectiveTableStyle`), and the table is left out, reported | the same tables dropped **silently**: 17.3.7's `AbstractWriterRegistry.toNode` caught every exception and logged "Cannot convert" (`BatchPdf` saw nothing). Not a regression: now reported |
| AH. A main part at the package's root | 1: `3e3b403b6f…` | the package keeps `/document.xml` and `/_rels/document.xml.rels` (189 files; every picture's relationship present). `PartName.getRelationshipsPartName("document.xml")` gives `/_rels/document.xml.rels`, with a leading slash the part store's names don't have (`word/document.xml` gives `word/_rels/…`), so the main part loads with no relationships: 1 part of the package, no styles, numbering, headers, footers or footnotes. Its 103 pictures are reported (`RelationshipsPart.getPart(null)`); the rest is missing **silently** | lost (the same NPE, no guard) |

## 6. What each needs, as read so far

- **Z (before 17.3.8 is released).** `HiddenMarkJoin`: one `TableContext` per table, shared by its cells (`rows()`
  makes it, or a map from `Tbl` held for the step), not one per `Cell`; the trial above. A test: a large table with
  hidden marks under a time bound, or the count of contexts built. **Fixed the same day** (Jason: "yes"): a
  `HiddenMarkJoin.Table` made in `flatten` and passed through `rows()` and `cells()`; `HiddenMarkJoinTest`'s
  `aLargeTableIsWalkedOnce` (4,000 cells, 0.25 s; 17.3 s before); the document complete under strict in 15.6 s;
  gate b589 against b588, 0 movers, events and probes equal; CR-092 §5.1.
- **AA.** `isTrailingBreak` (and the leading-tab and leading-break readers beside it): the paragraph's leaves
  collected once per paragraph (or the trailing break found in one pass and remembered), not once per break.
  **Fixed in phase 6** (2026-11-29): `XsltCommonFunctions.ParagraphLeafIndex` reads a paragraph's leaves once, with
  each leaf's place and the counts before it (tabs, visible leaves, visible leaves other than tabs), and answers the
  five readers (`leadingTabOrdinal`, `tabOrdinal`, `followingTabs`, `isTrailingBreak`, `isLeadingBreak`) in constant
  time; the visitor's generator keeps the index of the paragraph it is in, made again for another. The static readers
  answer as before (each makes an index for its one question); a leaf held at two places is read by a walk, as
  before. Tests: `ParagraphLeafIndexTest` (the index against 17.3.7's walk, kept in the test as its oracle, on 22
  leaves of 9 paragraphs; a leaf held twice; another paragraph's leaf; 20,000 breaks in a quarter of a second, where
  the walk ran past 13 minutes) and `PdfNotLostTest.aaAParagraphOfManyBreaks` (12,000 breaks: the visitor's FO in
  19 s before, 2 s now). The document: complete under strict in 27 s, where HEAD took 293 s, 7 s inside the limit
  (round 4's r106 run timed out).
- **AB.** `PartialDeepCopy.deepCopyRelationships`: each part copied once (a set of parts visited), so that a cycle
  ends. D4's guard didn't catch it: a `StackOverflowError` is not an `Exception`. **Fixed in phase 6**: a part already
  in the copy has its relationships walked no further (they are copied, or being copied further up the walk; the
  copy's own parts are the set visited), so a cycle ends. On the way: a part reached from two parts had its
  relationships copied once for each, its copy's relationships part holding each twice; now once. Tests:
  `PartialDeepCopyTest` (each header's relationships naming itself and the other, saved and loaded:
  `StackOverflowError` before; a header related from the document and from a footer: its relationship copied twice
  before) and `PdfNotLostTest.abAHeaderWhoseRelationshipsNameItself` (`StackOverflowError` before; now its FO under
  strict, both headers' text, and a PDF). The document: complete under strict in 2.9 s, nothing reported.
  `Docx4J.clone` makes the same copy, and had the same overflow.
- **AC.** Whether Word opens 140 nested content controls (a probe), and whether a main part past the limit should be
  reported for what it is (CR-075's repairs, the load) rather than lost at the export. **Fixed** (2026-11-29, Jason:
  "let's fix AC"): no probe needed, since Word wrote the document (`app.xml`: Microsoft Office Word 16; a
  restaurant's weekly lunch menu from its template, created 2022-08-21, 19 revisions to 2022-09-16): 984 inline
  content controls in 15 paragraphs, Word's own (distinct ids, placeholders, building-block references; tagged by the
  template's fields, `Måndag` 747 times), each weekday's paragraph nested 42 to 60 deep and the week's salads 140 deep
  (216 controls, each holding a run and the next), element depth 285: by the look of it, the template's fields
  filled week by week, each week's content control nested in the last (how Word came to nest them is not
  reproduced). `XmlParserLimits`' default is 512, where it
  was 256. Measured on HEAD, each depth in a fresh JVM on a 1 MB stack, the limit off (scratch `DepthSweep*`), on
  every stage and route (load, copy, walk, save, the visitor's FO and PDF, the XSLT route, HTML): inline content
  controls so nested pass to 300 deep (depth 606), the save overflowing at 400 (806); block ones pass to 500 (depth
  1,005); tables nested in tables, docx4j's deepest recursion, overflow at 200 (depth 605, the visitor's first FO;
  JAXB's marshal at 240, depth 725) and pass at 170 (depth 515). So 512 lets the Word document through and stays
  under every overflow measured. That is on the JVM's default 1 MB stack (64-bit x86); on 512 KB the depths halve
  (nested tables overflow from 305, inline content controls from 406), so the javadoc, `docx4j.properties` and Getting
  Started (a new section, "Documents you don't trust", tracked for Jason's review) say to set the limit to about half
  the stack size in KB under a smaller `-Xss` (Jason: "1, add the scaling note"). The limit also bounds docx4j's own FO and FOP's area tree, which deepen about four
  elements a nested table: PDF of nested tables stops near 127, where the docx loads to about 169 (at 256: near 62
  against 83), as before a gap, not a loss of what loaded. Tests: `XmlParserLimitsTest.contentControlsNested140DeepLoad`
  (140 nested, load, save and reload; unreadable on HEAD) and the default's assertions.
- **AD, AE, AF's `18c5…`, T2.** For the fork's session, with their FO, the stacks above and Apache FOP's results.
  AD's four that fail on Apache FOP too are upstream defects; AF's `cb56…` likewise.
- **V2.** A truncated PNG and an unreadable TIFF: docx4j could read the picture with the loader FOP will use before
  writing it, and leave it out, reported (`render.picture.unread`, or `render.picture.missing`), as V's remedy
  (phase 5) works around a picture FOP can't get past. The upstream defects to the fork's session to record.
- **AG.** A `w:tblStyle` naming a style that isn't a table style read as no style (the default table style, else
  Normal Table), as Word is likely to (to be measured: a probe with a character style and a paragraph style named).
  **Measured and fixed in phase 6** (round cr089-ag1, CR §8 U11): Word draws a table whose `w:tblStyle` names a
  character, paragraph or numbering style, or a missing one, exactly as the table naming none, with the default
  table style, and its save names that style instead. `PropertyResolver.getTableStyleIdOf` reads it so (a style of
  `w:type="table"` the styles part holds, else the default table style; logged once per id), and
  `TableContext.namesStyle()` is false for it, so the paragraphs' table-style formatting follows the same rule. The
  missing id changes with it: the built-in Normal Table whatever the default until now, the default now (the same
  wherever the default is Normal Table, as in nearly every document). Tests: `PropertyResolverTableStyleTest`
  (`aTblStyleNamingNoTableStyleTakesTheDefault`, six ids under a default named otherwise;
  `aCharacterStyleNamedWithTheTemplatesDefault`, the corpus shape; both failing on HEAD, the second with the
  documents' own exception) and `PdfNotLostTest.agATableStyleThatIsNotATableStyle` (a character and a paragraph
  style: the table converted, complete under strict, and a PDF).
- **AH.** `getRelationshipsPartName` returns a root part's relationships name in the form it was given (no leading
  slash for `document.xml`), so `Load3` finds it; a test with a package whose main part is at its root. The `io3`
  load path is widely shared (CLAUDE.md: Fable). How many catalogue documents keep their main part at the root is for
  the portfolio's catalogue to say. **Fixed in phase 6** (a Fable pass in its own worktree): the method answers in the
  form it was given, `document.xml` giving `_rels/document.xml.rels` and `/document.xml` still
  `/_rels/document.xml.rels`; foldered names are unchanged. Of its seven callers, `Load3` (the defect) and the legacy
  `LoadFromZipNG` pass the name without its slash and are repaired with it; the legacy `SaveToZipFile` no longer
  writes a root part's relationships to a zip entry named with a leading slash; the others pass a part name, slash
  and all, and are unchanged. `io3`'s `Save` needed nothing (it names the relationships part from the part): load,
  save and reload keeps `document.xml`, `_rels/document.xml.rels`, the content types' `/document.xml` and `/_rels/.rels`'s
  target. `UnzippedPartStore` had worked by accident, a doubled slash the file system takes. A pptx or xlsx with its
  main part at the root takes the same call, unmeasured (the catalogue has none). The document: 160 parts where it
  loaded as 1 (221 relationships, 103 pictures, 26 headers and 26 footers, footnotes, numbering; it has no styles
  part), saved and reloaded to the same 160. **The catalogue** (the portfolio's reading of `catalogue.db`): 316
  documents keep their main part at the root, all docx, all `document.xml`, every one recorded "ok" by 17.3.5's load
  (the loss silent there too); the 287 on disk load as 5,661 parts where they loaded as 288, every one gaining parts
  (8 at least, median 10, at most 262), none throwing, none reporting a load finding. Only 9 of the 287 have a styles
  part. Tests: `RootMainPartTest` (the name in both forms; a package built in the test with its main part, styles and
  a header at the root, loaded, saved and reloaded; the unzipped store; the legacy loader), 4 of its 6 failing before.
  **Their producer** (read for Jason, 2026-11-29): XMLmind's XSL-FO Converter (XFC). None of the 287 has a properties
  part, but 26 carry XFC's evaluation notice in their footers, with an external relationship to
  `http://www.xmlmind.com/foconverter/`, and all 287 share its package: parts at the root with `fonts.xml` and
  `images/N.png`, relationship ids `r1`.., the same six namespace prefixes, no rsids, run formatting given directly
  (no styles part in 278), the PDF base fonts (Times, Helvetica, Courier) in the font table, a double-sided book's
  settings, and Java's zip entries. 284 hold DocBook XSL's generated ids (`d0eN`, `idmN`, `toc_`, `sect_`): DocBook
  sources, rendered to XSL-FO and converted by XFC, zipped mostly in 2017 to 2019.
