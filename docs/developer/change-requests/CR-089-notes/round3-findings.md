# CR-089 round 3 (D2): 20,000 documents under strict, on 2.12-docx4j.3-SNAPSHOT (findings)

Run 2026-11-29 on Jason's word ("CR-089 let's do a 20,000 document sample, in strict mode, against
2.12-docx4j.3-SNAPSHOT"), D2's second larger sample, after phase 4. Documents are named by sha256; the corpus is not
redistributable, and nothing here quotes its text.

## 1. The sample and the run

- **The sample** was drawn by the portfolio session as rounds 1 and 2 were (`round2-findings.md` §1): uniform, for no
  feature, from the same 3,234,746 eligible catalogue documents, less phase 0's 1,000 and round 2's 10,000.
  `random.Random(2026112903).sample` over the sorted sha256s; list, README, script and summary in
  `~/fidelity-cc/owed/2026-11-29-cr089-r3/` (the list's sha256 21b03b086031a2cb). All 256 shards, 2,448 MB (mean
  122 KB, largest 5.2 MB).
- **What ran:** docx4j at ad89220b7 (HEAD: phases 1 to 4 and D3), the docx4j FO renderer 2.12-docx4j.3-SNAPSHOT as the
  fork's drop r105, whose jars equal the merged head 98f3ca2dc (fop/CR-055, CR-056, CR-057: U6, U5, O), the 17.3.7
  releases of the modules unchanged since, docx4j-export-fo's default fonts, logback 1.5.19, no `docx4j.properties` (so
  linked pictures not fetched, D3).
- **The harness** is round 2's (`StrictBatch`): each document to PDF with `Docx4J.toFO` under strict, and where refused
  again under best-effort; six JVMs of 3 GB, 300 s each, no PDF kept. 18 minutes.

## 2. The result

| Outcome | Documents | Share (Wilson 95 %) |
|---|---|---|
| **Complete** under strict | 19,962 | 99.81 % (99.74 to 99.86 %) |
| **Refused** by strict, converted by best-effort | 20 | 0.10 % (0.06 to 0.15 %) |
| **Lost** either way | 18 | 0.09 % (0.06 to 0.14 %) |

No timeout. **None of the 18 is a regression:** each fails the same way on docx4j HEAD with 2.12-docx4j.2, and on
docx4j 17.3.7 as released. Round 2 lost 24 of 10,000 (0.24 %) on ad4d13ba1 with .2; its classes J (the universal
measure) to P do not recur here but for one document of J's symptom and another shape (J2). Times: median 98 ms, 90th
percentile 0.44 s, 99th 3.1 s, longest 120 s.

## 3. Refused by strict (20): what was left out

| Code | Documents | What |
|---|---|---|
| `render.picture.linked` | 17 | a linked picture, not fetched (D3's default) |
| `render.picture.missing` | 1 | a picture whose part holds no data |
| `render.smartart.no_engine` | 1 | a SmartArt diagram with no cache on a layout the engine doesn't reproduce, drawn as its text |
| `render.shape.child_not_drawn` | 1 | a DrawingML group's child docx4j doesn't draw |

Every one converts under best-effort and says what it lacks. No `render.element.failed`: the guard caught nothing.

## 4. Lost either way (18), by class

| Class | Lost | Documents | Where it fails | Whose |
|---|---|---|---|---|
| Q. A bookmark the preprocess can't place | 4 | `26df69f4e7…`, `8a91578eee…`, `96480a12a9…`, `9dbfa465ef…` | `BookmarkMover.appendBookmarksToMove`: a `TreeMap` key null (a bookmark with no id or name, as read so far) | docx4j (preprocess) |
| R. A part with no content, deep-copied | 3 | `5e257a0603…`, `142ce56eaa…`, `1940c6f658…` | `PartialDeepCopy.deepCopyContent`: `XmlUtils.deepCopy(null)` | docx4j (preprocess) |
| X. A block inside an inline within a footnote or a leader | 3 | `8a2a2380ea…`, `a6e5d9142d…`, `0ab2f6c68c…` | FOP's validation: "fo:block is not a valid child of fo:inline! An fo:inline that is a descendant of an fo:leader or fo:footnote may not have block-level children" | docx4j's FO |
| W. FOP's `FilledArea.applyVariationFactor`: NPE | 2 | `898d8bb4c3…`, `70109d6549…` | FOP's line finishing (`LineArea.finish`, `InlineParent`): a filled area (a leader) whose adjusting info is null | the fork |
| S. A relationship with no target | 1 | `eca2cf4f5b…` | `URIHelper.resolvePartUri` ("targetUri"), from `MainDocumentPart.fontsInUse` in `FOSettings.setOpcPackage`, before the conversion | docx4j |
| J2. A `w:pgMar` with no margins at all | 1 | `fd9a9a99e1…` | `PageDimensions.getWritableWidthTwips`: NPE; `<w:pgMar w:header="720" w:footer="720"/>`, its four margins absent (not J's universal measure) | docx4j; Word's reading unmeasured |
| U. An ink part with a decimal "INF" | 1 | `74b36a08f0…` | `JaxbXmlPart.unmarshal` of `word/ink/ink1.xml` (InkML): `BigDecimal` refuses "INF"; in `PartialDeepCopy` | docx4j |
| T. The fork's `WordLineLayoutManager`: `subList` past the end | 1 | `5f6ea14c05…` | `LineLayoutManager.getNextKnuthElements` (toIndex 28), from `WordLineLayoutManager` | the fork |
| V. A PNG FOP's image handler can't read | 1 | `c74d7f60e2…` | `AbstractIFPainter.drawImageUsingImageHandler`: `ArrayIndexOutOfBoundsException` (ImageIO's `PNGMetadata`) | FOP / ImageIO; docx4j could test the picture first |
| Y. A table row with more cells than its grid | 1 | `50e154dc44…` | FOP's validation: "The column-number or number of cells in the row overflows the number of fo:table-columns" | docx4j's FO |

Five of them (Q, R, S, J2, U) fail before the walk: in a preprocess step, in the settings, in the section wrappers,
or in reading a part. Phase 3's guard is in the walk, so neither best-effort nor strict sees them; each is lost whole,
as before CR-089. A guard around the preprocess steps (a step that throws is skipped, reported) would be D1 carried
further: a decision of its own.

## 5. What each needs, as read so far

- **Q.** Read on the documents: which bookmark has no key (a `w:bookmarkStart` with no `w:id`, or no `w:name`), and
  what Word does with it. A bookmark that can't be placed is left where it is, and reported.
- **R.** Which part has no content (an empty part, a part that failed to unmarshal) and why phase 1's E (a
  relationship to a part that isn't there, skipped) didn't cover it; the same skip for a part whose content is null.
- **X.** Which content docx4j writes as a block inside a footnote's or a leader's inline (a `w:br`, a paragraph mark,
  a text box?): written there as inline content, as `handleBr` already does in a footnote (U+2028).
- **S.** A relationship with no target attribute: `fontsInUse` and `walkStories` skip it.
- **J2.** A `w:pgMar` missing its margins: a Word probe (a margin absent, all four absent) for what Word reads, then
  `PageDimensions` reads that where the attribute is absent.
- **U.** InkML's decimals ("INF"): a lenient decimal for the ink part, or the part read as unreadable (CR-075's
  repairs), so that its copy is skipped, not the conversion.
- **Y.** A row whose cells' spans exceed the grid: the table writer widens the grid or clamps the spans, as Word does
  (to be measured).
- **T, W, V.** For the fork's session, with their FO: the line layout's sublist, the filled area's adjusting info, and
  a PNG ImageIO can't read (where docx4j could also read the picture first and leave it out, reported, as it does a
  picture whose part holds no data).
