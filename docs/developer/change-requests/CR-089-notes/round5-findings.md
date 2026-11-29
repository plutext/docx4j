# CR-089 round 5 (D2): 50,000 documents under strict, on 2.12-docx4j.3-SNAPSHOT (findings)

Run 2026-11-29 on Jason's word ("CR-089 let's do another 50,000 document sample, in strict mode, against
2.12-docx4j.3-SNAPSHOT"; "we'll ignore V2 and the glyph-positioning failure in Apache FOP's own code for now"), D2's
fourth larger sample, after phase 6 and AC. Documents are named by sha256; the corpus is not redistributable, and
nothing here quotes its text.

## 1. The sample and the run

- **The sample** was drawn by the portfolio session as rounds 2 to 4 were (`round3-findings.md` §1): uniform, for no
  feature, from the same 3,234,746 eligible catalogue documents, less phase 0's 1,000 and rounds 2 to 4's 80,000 (all
  81,000 eligible, which leaves 3,153,746). `random.Random(2026112905).sample` over the sorted sha256s, with round 3's
  script unchanged; list, README, script, exclusion list and summary in `~/fidelity-cc/owed/2026-11-29-cr089-r5/`
  (the list's sha256 6b7ddb6699722238, the exclusion list's defb1d02b5287277). All 256 shards, 6,154 MB (mean
  123 KB).
- **What ran:** docx4j at df192eb5b (HEAD: phases 1 to 6, Z, AC), its four modules changed since 17.3.7
  (generated-objects, core, chart-render, export-fo) packaged from a clean build, not installed (the element depth
  limit checked at 512 in the jar); the docx4j FO renderer 2.12-docx4j.3-SNAPSHOT as the fork's drop r107, whose
  jars equal the merged head f79271f78 (sha-checked); the 17.3.7 releases of the modules unchanged since;
  docx4j-export-fo's default fonts; logback 1.5.19; no `docx4j.properties` (so linked pictures not fetched, D3).
- **The harness** is round 2's (`StrictBatch`, `~/fidelity-cr030/tools/cr089-strictbatch/`, unchanged): each document
  to PDF with `Docx4J.toFO` under strict, and where refused again under best-effort; 300 s each, no PDF kept. Four
  JVMs of 3 GB (17 GB free; round 4 ran five), with no Word bridge round staged (the portfolio's word): 48 minutes.
  Checked first on round 4's 19 lost documents: 15 complete, and the 4 Jason set aside lost as before (V2's three,
  AF's `cb56cc892d…`).
- **The regression check:** each lost document again on docx4j 17.3.7 as released with 2.12-docx4j.2 (`BatchPdf`,
  phase 0's harness, since 17.3.7 has no strict), and on docx4j HEAD with Apache FOP 2.12. Full stacks from
  `LostDetail` (best-effort, FO kept); thread dumps for the timeout.

## 2. The result

| Outcome | Documents | Share (Wilson 95 %) |
|---|---|---|
| **Complete** under strict | 49,931 | 99.86 % (99.83 to 99.89 %) |
| **Refused** by strict, converted by best-effort | 57 | 0.11 % (0.09 to 0.15 %) |
| **Lost** either way | 12 | 0.02 % (0.01 to 0.04 %) |

Of the 12, 11 failed and 1 timed out. **None is a regression:** each is lost the same way on 17.3.7 (with .2), and on
HEAD with Apache FOP 2.12, so none is the fork's either. Round 4 lost 19 of 50,000 (0.04 %) on f2de48f1e with r106.
None of round 4's docx4j classes recurs (Z, AA, AB, AC, AG, AH), nor the fork's AE, AF or T2; AD recurs once (in
Apache FOP's shape) and V2 twice. Eight of the 12 are docx4j's, in seven classes, four of them new shapes of classes
fixed in phase 5 (J3, M2, S2, X2): each fix closed the shape it was shown, not the class. Times: median 81 ms, 90th
percentile 0.36 s, 99th 2.4 s; the longest completions 57 s, 73 s and 78 s.

## 3. Refused by strict (57): what was left out

| Code | Documents | What |
|---|---|---|
| `render.picture.linked` | 38 | a linked picture, not fetched (D3's default) |
| `render.smartart.no_engine` | 6 | a SmartArt diagram with no cache on a layout the engine doesn't reproduce, drawn as its text |
| `render.shape.child_not_drawn` | 4 | a DrawingML group's child docx4j doesn't draw |
| `render.wordart.content` | 4 | WordArt holding a drawing, left as text (CR-083 D9) |
| `render.picture.missing` | 3 | a picture whose part holds no data |
| `render.element.failed` | 1 | the walk's guard (phase 3): class AL, §5 |
| `render.preprocess.failed` | 1 | the preprocess guard (D4): class U2, §5 |

Every one converts under best-effort and says what it lacks.

## 4. Lost either way (12), by class

| Class | Lost | Documents | Where it fails | Whose |
|---|---|---|---|---|
| J3. A `w:pgSz` with no size | 1 | `158818d06e…` | `PageDimensions.getWritableWidthTwips`: NPE, in the section wrappers before the walk; the document's one section has `<w:pgSz w:code="0"/>`, no `w:w` or `w:h` (J2, phase 5, filled absent margins only) | docx4j; Word's reading unmeasured |
| X2. A page break in a footnote | 2 | `e1fad1d5ee…`, `b8c4e6738a…` | FOP's validation: "fo:block is not a valid child of fo:inline", in `fo:footnote`. Each has one `<w:br w:type="page"/>` in a footnote's paragraph, written as the block-in-inline idiom (`<fo:block break-before="page"/>` in an `fo:inline` of the footnote's body). X's fix (phase 5) writes U+2028 in a note for a line break, not a page break | docx4j's FO; Word's reading unmeasured |
| S2. A relationship to a fragment, not marked external | 1 | `c60f2ec073…` | `PartName` ("partUri"), from `RelationshipsPart.getPart` in `MainDocumentPart.walkStories` (`fontsInUse`, from `FOSettings.setOpcPackage`), before the conversion: 11 hyperlink relationships whose targets are a spreadsheet's anchors (`#'SECCIÓN C'!A1`, `#RANGE!A1`) with no `TargetMode="External"`. S's fix (phase 5) answers null for no target or an absolute one, not a fragment | docx4j |
| AI. Footers that hold a header | 1 | `ccd48ce97e…` | `ClassCastException` (`Hdr` to `Ftr`) in `walkStories`, before the conversion: both footer parts (footer relationships, the footer content type) have `w:hdr` as their root element; the package says Microsoft Macintosh Word 14 | docx4j; Word's reading unmeasured |
| M2. A symbol XML can't hold | 1 | `e9e2324621…` | `WordLayoutFixups.apply` parsing docx4j's FO: `&#30;`, from `<w:sym w:font="Arial Unicode MS" w:char="001E"/>` (twice). M (phase 4) was a lone surrogate, fixed where the equation's text is tokenised | docx4j's FO |
| AJ. The last section's properties in the last paragraph | 1 | `ff0c795816…` | `IndexOutOfBoundsException` (index 99 of 99) in `ConversionSectionWrapperFactory.processComplete`, before the walk: 100 sections, every `w:sectPr` in a paragraph's `w:pPr`, the last in the body's last paragraph, none in the body. `getSectPrs` moves that one to the body and removes it from its list without adding it back, so the list is one short, and any document of this shape with two sections or more fails (the code is from 8.x) | docx4j |
| AK. A WMF poly-polygon of 2,672 polygons | 1 | `6e74a05a54…` | timeout: `HwmfDraw.WmfPolyPolygon.getShape` (docx4j's copy of POI's `hwmf`), from `PoiMetafileRenderer` for the FO's SVG, XORs each polygon into a `java.awt.geom.Area`, about quadratic in the polygons. One record of a 77 KB WMF holds 2,672 polygons (13,594 points), drawn under the WINDING fill mode, where GDI fills the polygons together by the non-zero rule, so the XOR is not even the fill | docx4j (POI's code; upstream the same) |
| AD. FOP's footnote page breaking | 1 | `de9e9b36cc…` | `PageBreakingAlgorithm.getFootnoteList` (index 0 of 0), from `PageBreaker.finishPart`; one footnote, in a table cell. On Apache FOP: the `elementLists` NPE the fork fixed as fop/CR-054, as round 4's `252e09d9f1…` and `aa16e131b0…` | Apache FOP's |
| V2. A picture xmlgraphics can't read | 2 | `f3e7a54724…`, `4346e5a5d7…` | a PNG whose image data doesn't inflate (an `IDAT` CRC wrong, "invalid code lengths set"; ImageIO: "Error reading PNG image data"), which docx4j already reports as `render.picture.unread` (reading it for a recolour) and still hands to FOP; a TIFF (LZW, RGB, 119 by 79) that `ImageIO.read` reads, but not xmlgraphics' loader: both end in `ImageLoaderImageIO.getFallbackBufferedImage`, `readRaster` unsupported | xmlgraphics-commons / ImageIO; docx4j could test the picture first |
| V3. An RGB PNG with a CMYK profile | 1 | `dfa5245504…` | `EOFException` in FOP's `ImageRawPNGAdapter.outputContents`: an RGB PNG (519 by 267, from Adobe Illustrator CC 22) whose `iCCP` holds "U.S. Web Coated (SWOP) v2", a CMYK printer profile of 557 KB, where PNG wants a profile of the image's colour type. FOP takes four components from the profile, reads the rows as RGB with alpha, and runs off the end. The image data is sound (it inflates to exactly its rows) | Apache FOP (its raw PNG path); docx4j could pass it otherwise |

**Against 17.3.7 and the renderers:** all 12 are lost on 17.3.7 with .2 the same way (the timeout too), and on HEAD
with Apache FOP 2.12 (AD's there at the NPE first). AK's timeout is in docx4j's FO, before FOP.

**The fork's reading** (its session, the same evening; Enterprise CR-001 §6.6 items 96 and 97, Enterprise 11de49c;
its tools in `~/fop-session-tools/2026-11-29-cr089-r5/fork/`). Nothing built; Jason decides whether either is.
- **AD, item 96.** Apache FOP's own, and Apache FOP 2.12 reaches it by more than item 82's NPE. A synthetic FO of 11
  lines with no docx4j attributes fails on Apache FOP 2.12, on FOP's main and on r107's stock layout: a line holding a
  footnote's citation and a 500 pt picture on a 360 pt body, then a block. `BreakingAlgorithm.recoverFromTooLong`
  inserts a zero penalty at the list's head, which moves every element on one place. The too-long node it keeps as
  `lastRecovered` keeps its old position. After the empty pages `getMaxRecoveryAttempts` allows, `recoverFromOverflow`
  rolls back to that node, whose position now names the box citing the note. `restartFrom` removes that box's note
  list but takes back the node's state with the note placed, so the lists are empty where the nodes say a note is
  placed. Only the fork's Word mode reaches it in this document: `boundKeepChains` makes the row's keep a 900
  penalty, a legal break straight after a 757.8 pt box. It is not round 4's cause (`b1356d9c76…` shows no such
  roll-back).
- **V3, item 97.** As read here: xmlgraphics-commons 2.12's `PNGFile.getImageRawPNG` builds the colour model on the
  `iCCP` profile (4 components, CMYK, no alpha), and `ImageRawPNGAdapter` interleaves by `getNumComponents()`. The same
  `EOFException` occurs on the picture alone on Apache FOP 2.12, on FOP's main and on r107. A fix could go in commons
  (ignore a profile that doesn't match) or in FOP (interleave by the PNG's colour type); neither is measured.
  docx4j's workaround (drop the `iCCP` chunk, or pass decoded pixels) is docx4j's to decide.
- **Built:** on Jason's order to the fork ("build a fork fix for item 96 and item 97"), fop/CR-063 (AD) and
  fop/CR-064 (V3: the samples read as RGB, the profile ignored; so no docx4j workaround), drop r108. Gate b595
  (docx4j with phase 7 on r108, against b594 on r107): 0 movers, events and probes equal; both documents complete
  under strict, so of round 5's 12 lost only V2's two remain on phase 7 with r108. Merged into 2.12-docx4j.3 at
  cc2465b9a on Jason's word (2026-11-30), unreleased; its jars equal r108's.

## 5. Caught by the guards (2, among the refused)

| Class | Documents | What | Against 17.3.7 |
|---|---|---|---|
| AL. A VML picture's size with a decimal comma | 1: `9ef94d850e…` | `width:112,5pt; height:45,75pt` in a header picture's `v:shape` style, from PHPWord (a comma-decimal locale's number): `WordXmlPictureE10`'s `Float.parseFloat` throws, and the walk's guard leaves the picture out, reported | lost (the NumberFormatException, no guard) |
| U2. A part JAXB can't read for one value | 1: `55ad88d228…` | `o:spt="ole_rId1"`, LibreOffice 24.2 writing an OLE object's shape type where VML's schema has a float, in headers 2 and 3: JAXB's NumberFormatException makes each part unreadable (CR-065), the preprocess copy is refused (D4), and best-effort converts the document with both headers left out, reported (their text and the OLE picture) | lost (an NPE in `XmlUtils.deepCopyFast`) |

Both convert under best-effort where 17.3.7 lost them; what each lacks is in the report. Their producers, PHPWord
and LibreOffice 24.2, are as the documents' `docProps/app.xml` state them; since phase 8 the report and strict's
refusal name them, and `producers.md` tallies every round's producers (Jason: gather the data before deciding on a
fix for a producer's markup).

## 6. What each needs, as read so far

Jason, 2026-11-29: "commit, open a phase 7 for docx4j's seven classes, and send AD and V3 to the fork". Phase 7
(the CR's §4) takes J3, X2, S2, AI, M2, AJ and AK; AL and U2 wait; AD and V3 went to the fork's session the same
evening (`~/fop-session-tools/2026-11-29-cr089-r5/`); V2 set aside.

- **J3.** What Word reads for a `w:pgSz` with no `w:w`, no `w:h`, or neither (a probe; this document's has
  `w:code="0"` too), then `PageDimensions` fills it as J2 fills an absent margin, on its own copy. **Fixed in phase
  7** (round cr089-p7, CR §8 U12): an absent `w:w` is 12240 twips and an absent `w:h` 15840, each on its own, whatever
  the code or orient; the document complete in 1.3 s. Then, on Jason's rulings of 2026-11-30, a `w:sectPr` with no
  `w:pgSz` a Letter page and with no `w:pgMar` margins of 1440, whatever docx4j's properties; a body with no
  `w:sectPr` at all still on the properties, Word taking that page from the machine (round cr089-p7c, j09: A4).
  Round 5's sample holds 215 documents with a `w:sectPr` lacking `w:pgSz` and 135 with no `w:sectPr`.
- **X2.** What Word does with a page break (and a column break) in a footnote or an endnote (a probe), then
  `handleBr` writes that there in place of the block-in-inline idiom, as it writes U+2028 for a line break. The idiom
  is invalid in any `fo:inline` under `fo:footnote` (FOP's rule, phase 5's X), so this closes the breaks of every
  type in a note. **Fixed in phase 7** (round cr089-p7b, U13): Word draws a page or column break in a footnote or an
  endnote as a line break, and so does docx4j now; both documents complete.
- **S2.** `RelationshipsPart.getPart` answering null for an internal target that isn't a part name (a fragment, `#…`),
  as it does since phase 5 for no target or an absolute one. `walkStories` might ask only header and footer
  relationships for their parts. **Fixed in phase 7** in `getPart` alone (a target that is no URI, or names a place
  in its own part, answers null); the document complete.
- **AI.** What Word reads for a footer part whose root is `w:hdr` (a probe: this package as it is, and a header part
  holding `w:ftr`). The two share one content model (`CT_HdrFtr`), so a `FooterPart` could take a `Hdr` read from its
  part as a `Ftr` (its content moved, the source unchanged until saved), and a `HeaderPart` the reverse. How many
  catalogue documents have such a part is for the portfolio's catalogue to say. **Fixed in phase 7** (round
  cr089-p7, U14: the relationship decides, as in Word); the document complete in 40 ms.
- **M2.** The `w:sym` writer: a character XML 1.0 can't hold (below U+0020 but tab, LF and CR; U+FFFE and U+FFFF; a
  lone surrogate) left out, reported, or drawn as Word draws it (a probe). M and M2 are one class at two sources: a
  guard where docx4j's FO is serialized (any such character replaced, and reported) would close it wherever the next
  one comes from. **Fixed in phase 7** (round cr089-p7, U15: U+001E a hyphen, U+001F nothing, another a blank), with
  that guard, the character taken out (`render.text.unwritable`); the document complete.
- **AJ.** `getSectPrs`: the moved `w:sectPr` kept in the list (it is already the last; the `remove` is the defect).
  A test: two sections, the last one's `w:sectPr` in the last paragraph and none in the body. **Fixed in phase 7**;
  the document (100 sections) complete in 6.3 s.
- **AK.** `WmfPolyPolygon.getShape`: one `Path2D` holding every polygon, with the context's winding rule (GDI's
  semantics), not an XOR of `Area`s. Under ALTERNATE (even-odd) the two fill the same; under WINDING the path is
  right where the XOR isn't. POI's own code is the same, so the defect is POI's too. A fidelity check of the change on
  the corpora's metafiles. **Fixed in phase 7**: the document complete in 0.2 s; the corpora unmoved (gate b594).
- **AD.** To the fork's session with its FO: Apache FOP's, beside round 4's four.
- **V2, V3.** Jason: V2 set aside for now. V3 is FOP's reading of a PNG other readers take (the profile's colour space
  against the image's colour type): docx4j could pass a PNG whose profile doesn't match its colour type without the
  `iCCP` chunk, or as decoded pixels; upstream, FOP's raw PNG loader could ignore such a profile. To the fork's session
  for its §6.6 list.
- **AL.** What Word reads for `112,5pt` in a VML style (a probe: 112.5, 112, or nothing), then the dimension read made
  lenient as J's was (`LenientInteger`). **Measured on round cr089-al1** (2026-11-30, VM go 541; a header picture of
  200 by 100 px with no pHYs, each case twice, all silent, a and b agreeing; read by the portfolio and here; Jason:
  report, no fix until he says): Word cuts the number at the comma and reads what is left as **px**: `112,5pt` by
  `45,75pt` is drawn 84 by 33.8 pt (112 and 45 px), and its save writes `width:84.2pt;height:33.8pt`; a comma in the
  width alone, the width alone so read (84.2 by 45.95). So in Word, PHPWord's picture is three quarters of its
  intended size, without a word. Word rounds a VML size to its own grid, within 0.2 pt (112.5 by 45.75 saved 112.45
  by 45.95; 112 by 45, 111.9 by 44.85). Unmeasured: a style with no width or height is drawn as a square of 49.9 pt,
  not the picture's own 150 by 75, from where unknown. Not fixed: on Jason's principle (phase 8), the refusal names
  PHPWord as the suspected cause, and a fix waits for the data. Recorded as a Word defect, at Jason's word: WD-007
  in `docx4j-portfolio`'s `docs/word_defects.md` (a VML length with a decimal comma is cut at the comma and read as
  px).
- **U2.** U's general case, left for Jason's word in phase 5: a value JAXB can't parse should lose that value, not the
  part (JAXB's reference implementation throws a NumberFormatException where it might report it). Where:
  `JaxbXmlPart`'s unmarshal, shared by every part.
