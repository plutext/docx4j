# CR-089 round 2 (D2): 10,000 documents under strict (findings)

Run 2026-11-29 on Jason's word ("CR-089 let's do a 10,000 document sample, in strict mode?"), the first of D2's
progressively larger samples after the 17.3.7 release, and the first run with phase 3's error handling. Documents are
named by sha256; the corpus is not redistributable, and nothing here quotes its text.

## 1. The sample and the run

- **The sample** was drawn by the portfolio session as phase 0's was (`phase0-findings.md` §1): uniform, for no
  feature, from the same 3,234,746 eligible catalogue documents (kept, kind docx, loaded `ok` by docx4j 17.3.5), less
  phase 0's 1,000, so that the two rounds count separately. `random.Random(20261129).sample` over the sorted sha256s;
  list, README, script and summary in `~/fidelity-cc/owed/2026-11-29-cr089-r2/` (the list's sha256 2cf7094c4894a06f).
  The 10,000 come from all 256 shards and total 1,262 MB (mean 126 KB, largest 5.2 MB).
- **What ran:** docx4j at ad4d13ba1 (HEAD, 17.3.8-SNAPSHOT: CR-089 phases 1 to 3 and U7, CR-092, the border work),
  the docx4j FO renderer 2.12-docx4j.2 as released, and the 17.3.7 releases of the modules unchanged since
  (generated objects, docx4j-copy, the JAXB RI, the fonts). The fonts are docx4j-export-fo's defaults, logback 1.5.19,
  no `docx4j.properties`: a consumer who has added nothing.
- **The harness** is phase 0's, changed to ask for strict per conversion. Each document is converted to PDF with
  `Docx4J.toFO` (application/pdf) and `FOSettings.setErrorHandling(STRICT)`, in five JVMs of 3 GB, one document at a
  time each, with a 300 s limit and no PDF kept. Where strict refuses, the document is converted again under
  best-effort. Each line records the outcome, the time, strict's first fatal code, best-effort's outcome, the report's
  codes (left out and drawn approximately) and a failure's root cause with its top frame. The run took 13 minutes.

## 2. The result

| Outcome | Documents | Share (Wilson 95 %) |
|---|---|---|
| **Complete**: strict converts, nothing left out | 9,968 | 99.68 % (99.55 to 99.77 %) |
| **Refused** by strict, converted by best-effort | 8 | 0.08 % (0.04 to 0.16 %) |
| **Lost** either way: a failure strict doesn't name, or a timeout | 24 | 0.24 % (0.16 to 0.36 %) |

So under best-effort, 9,976 of 10,000 give a PDF, and every one of the 8 that is incomplete says what it lacks. Under
strict, 9,968 give a PDF that is whole, so far as docx4j knows. **None of the 24 is a regression:** each fails the
same way on docx4j 17.3.7 as released (phase 0's `toPDF` harness, its classpath with 17.3.7's jars). Times: median
95 ms, 90th percentile 0.43 s, 99th 2.9 s.

Phase 0 lost 4 of its 1,000 (0.4 %, 0.16 to 1.0 %) on 17.3.7's code; its classes A, F, G and H are fixed, and none
recurs here.

## 3. Refused by strict (8): what was left out

| Code | Documents | What |
|---|---|---|
| `render.shape.child_not_drawn` | 3 (`5a94c967d0…`, `b75dc111f6…`, `2521c62c40…`) | a DrawingML group's child docx4j doesn't draw (CR-080 D9) |
| `render.picture.missing` | 2 (`171c9c5dfd…` (3 pictures), `554abd7f0b…`) | a picture relationship whose target is the string `NULL` |
| `render.element.failed` | 2 | below |
| `render.wordart.content` | 1 (`0646669521…`) | WordArt holding a table, left as text (CR-083 D9) |

The two `render.element.failed`:

- **`49f98b71c1…`, a paragraph**: `IndexOutOfBoundsException` (index -1, length 0) in
  `FOExporterVisitorGenerator.handleBr`. The guard left the paragraph out. **On 17.3.7 the whole PDF was lost:** this is
  the one document of the 10,000 that phase 3's guard saved. A docx4j defect, to be fixed.
- **`d32f0d92a8…`, a header's `w:pict`**: `ArrayIndexOutOfBoundsException` (index 1, length 1) in
  `FOPictWriterAbstract.getProperties`, inside a writer. `AbstractWriterRegistry` has always swallowed a writer's
  exception, so 17.3.7 converted the document without the drawing, and said nothing; it is now reported (phase 3) and
  refused under strict. A docx4j defect, to be fixed.

Drawn approximately (reported, not refused), documents per code over all 10,000: `render.shape.vml_shadow` 12,
`render.shape.picture_missing` 10 (a shape's picture fill), `render.wordart.font` 6, `render.wordart.shadow` 5,
`render.effect.shape_text` 3, `render.effect.metafile` 2, one each of `render.wordart.fill`, `render.shape.vml_fill`,
`render.shape.vml_no_geometry`, `render.effect.3d_text`, `render.shape.over_limit`.

## 4. Lost either way (24), by class

| Class | Lost | Documents | Where it fails | Whose |
|---|---|---|---|---|
| J. A page margin in a universal measure (`w:pgMar w:left="10mm"`) | 10 | `163eb30f4f…`, `1efba5d101…`, `6b8cdfc525…`, `94035dbfe7…`, `a1490597ca…`, `b01bec9964…`, `c98db7d1c9…`, `e702a6653a…`, `ed6218d305…`, `f2930913e5…` | `PageDimensions.getWritableWidthTwips`: NPE, the margin read as null, as the section wrappers are made (before the walk) | docx4j |
| K. An empty `fo:block-container` | 8 | K1, a table cell's rotated-text container with nothing in it: `253781c738…`, `7194e32f2d…`, `b969dbc1ce…`; K2, an absolutely positioned container (a text box or frame) with nothing in it: `274e5367b8…`, `9d5c71bb80…`, `af0bbddb53…`, `0377ac60f4…`, `e4285d4687…` | FOP's validation: "fo:block-container is missing child elements" | docx4j's FO |
| L. An empty `fo:list-item-body` | 1 | `8d47c3b676…` (a numbered paragraph, its label "11.", its body empty) | FOP's validation | docx4j's FO |
| M. A lone surrogate in the FO | 1 | `90abb2dabd…` | `WordLayoutFixups.apply` parsing docx4j's FO: `&#55349;` (U+D835, the first half of a mathematical alphanumeric) is not an XML character | docx4j's FO |
| N. A `mailto:` link with no address | 1 | `35d1f3d69b…` | FOP's PDF renderer: `URISyntaxException` on `external-destination="mailto:"` | docx4j's FO |
| O. `StackOverflowError` | 1 | `7823cf1f51…` | FOP's layout (`BlockStackingLayoutManager` and the fork's `WordListItemLayoutManager`, recursing; on 17.3.7 in `MultiByteFont.performSubstitution`) | FOP (or docx4j's nesting) |
| P. Timeout (300 s) | 2 | `59355cb3c5…` (17 pages), `74c964374a…` (277 pages) | FOP's rendering; docx4j writes their FO in 0.4 s and 1.5 s. The 17-page document looks like a loop; the 277-page one was still painting at 120 s | FOP |

What each needs, as read so far:

- **J.** Since ECMA-376's second edition, `ST_TwipsMeasure` is a number of twips *or* a positive universal measure
  (`10mm`, `1in`, `12pt`, `2pc`, `1pi`, `0.5cm`). These ten documents give their four margins so (`10mm`), and no
  other measure. All ten say "Microsoft Office Word" 12.0 in app.xml, which Word 2007 itself didn't write this way (it
  writes twips): one producer, it seems, reusing Word's app.xml. docx4j's binding reads only an integer, so the value
  is null. The fix is to read a
  universal measure as twips where the schema allows one (the margins, the page size, and the other twips measures),
  in the generated objects' lenient reading (CR-065), and a guard in `PageDimensions` for a margin still missing. Word's
  reading of `10mm` (567 twips) to be checked by a probe.
- **K, L.** docx4j writes a container whose content came to nothing (a cell with vertical text and no paragraph to
  show, a text box whose content is empty or all hidden, a list item whose text is empty). XSL wants at least one block:
  write an empty `fo:block` in it, as the bookmark fix (G) does. Which content came to nothing in each is to be read on
  the documents.
- **M.** A supplementary character (U+1D400 to U+1D7FF here) split between two text nodes, most likely where the run's
  text is divided by font (`RunFontSelector`). The division must keep a surrogate pair together.
- **N.** A link target `java.net.URI` rejects is written as its text, without a link, as phase 1's F does for an empty
  destination.
- **O, P.** For the fork's session, with the FO: a stack overflow in list-item layout, a 17-page document that doesn't
  finish, and a 277-page one that is slow (or also stuck).
- The two defects strict found (§3), `handleBr`'s index -1 and `FOPictWriterAbstract.getProperties`' index 1, are
  docx4j's to fix.
