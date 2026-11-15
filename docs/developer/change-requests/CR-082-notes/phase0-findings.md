# CR-082 phase 0: the fix and the oracle (findings)

Begun 2026-11-15 on Jason's word ("start CR-082 (smart art) phase 0"). Word's round ran the same evening (§3, its
results §3.1 to §3.6).

## 1. The fix (D2)

`DiagramDrawingPart` is now `JaxbDmlPart<CTDrawing>` (`org.docx4j.dml.diagram2008.CTDrawing`, the `dsp:drawing`
it has always held). Its typed `getJaxbElement()` threw `ClassCastException` before. Built as D2 recommends; D2
decided 2026-11-16 by Jason, as recommended, with a CHANGELOG API note.

`DiagramDrawingPartTypedTest` (docx4j-core-tests) uses the six fixtures in that module with a drawing part:
`strict/strict-chart.docx`, `strict/strict-smartart.docx`, `text-extraction/extraction-probe.word-resave.docx` and the
three Word saves under `text-extraction/phase0/evidence/`. It checks four things:
- the typed getter gives a `CTDrawing` with an `spTree` and at least one `dsp:sp`;
- the data part's `dsp:dataModelExt relId` resolves, as a relationship of the main document part, to that same part
  instance (the locate step of §5, and rust-office's finding that the id is the host part's);
- the part is still typed after a save and reload;
- a new part takes a `CTDrawing` (this would not compile against the old declaration).

4 of 4 pass.

## 2. The gallery: PowerPoint's 229 diagrams, moved into docx

- **Source:** ChristopherVR/ooxml (Apache-2.0) at a3a5072c420c715b6a647117d6d9cfe670b570db,
  `src/core/pptx/__tests__/fixtures/smartart-gallery/`. 229 pptx, one diagram each, made through PowerPoint COM:
  176 layouts, data sets `hier5` (163), `flat3` (29), `hier8` (25), `fallback-nN` (12). Categories: process 48,
  list 40, relationship 35, picture 27, hierarchy 23, cycle 17, textcard 13, pyramid 10, timeline 7, meettheteam 6,
  matrix 3.
- **Kept on the VM share**, at `fidelity/cr082-gallery/{pptx,docx}`, with the repository's LICENSE and NOTICE. It is
  not committed, because each file carries Microsoft's built-in `dgm:layoutDef`.
- **`transplant_gallery.py`** moves each diagram into a docx unchanged:
  - the five parts byte for byte, with the relationship ids kept (the data part names its drawing by the host part's
    id);
  - the presentation's theme as the document's;
  - the inline at the graphic frame's extent, on a page sized to fit.

  All 229 were moved, none failed. None of the picture layouts has a picture, so every docx has exactly the five parts.

**docx4j reads all 229** (`SmartArtSurvey.java`, scratch driver; `gallery-survey.tsv`, a line a file):
- every drawing part reads through the typed getter, and every one is found from its `dataModelExt` relId;
- **cached text complete:** every `node`/`asst` point's text in the data part is a paragraph of the cache, in all
  229 (1,126 texts, 0 missing). The check is D4's stale-cache check run as a completeness test, and it is quiet on
  every file PowerPoint saved;
- what the caches hold:

| Feature | Shapes | Files |
|---|---|---|
| `dsp:sp` | 1,878 | 229 |
| `dsp:grpSp` | 0 | 0 |
| `dsp:cxnSp` | 0 | 0 |
| `a:custGeom` | 95 | 25 |
| `prstGeom`, 50 presets | rect 784, ellipse 322, roundRect 279, rightArrow 44, chevron 42, ... | |
| `dsp:txBody` | 1,104 | 229 |
| `dsp:txXfrm` | 1,104 (one for each text body) | 229 |
| `txXfrm` with `rot` | 68 | 30 |
| `spPr/xfrm` with `rot` | 171 | 61 |
| flip | 0 | 0 |
| `a:blipFill` | 0 | 0 |
| an effect in `a:effectLst` | 0 | 0 |
| `a:sp3d` | 88, **all empty** (`<a:sp3d/>`) | 20 |
| `a:scene3d` | 0 | 0 |
| `bodyPr rot`, `vert` | 0 | 0 |
| `a:normAutofit` | **0** | 0 |
| `a:buChar` | 278 paragraphs | 119 |

What this means for the phases:
- **Connectors and groups:** PowerPoint draws connectors as ordinary `dsp:sp` (`line`, `custGeom`, arrows), and never
  writes `dsp:grpSp`. Phase 3's `dsp:cxnSp` may be rare in practice; the load survey (§4) says how rare.
- **Autofit:** the cache holds the fitted size in each run's `sz`, not a `normAutofit` to apply. That simplifies
  phase 2's "autofit as stored". Word's own saves are still to be checked (§3).
- **Empty `a:sp3d`:** D9's `render.smartart.flat_3d` must fire only on a non-empty 3-D (a bevel, an extrusion, a
  `scene3d`), or it would report 20 of the 229 flat diagrams.
- **Rotated text:** 30 layouts turn a text rectangle (cycles, pyramids, bending and segmented processes). They are
  the natural cross-check on the upright rule beside the rotation sweep (sa20).

## 3. Word's round (run 2026-11-15, 21:27:45 to 21:33:43; to-vm 311, the go 251)

Built by `build_probes.py` from the gallery's docx and staged under `bridge/staging/` as `cr082-phase0` (24 jobs, save
to docx and PDF) and `cr082-phase0-control`. The portfolio was asked to pass them on, with the stop list below.

| Job | What | The question |
|---|---|---|
| sa10-gallery-01..12 | all 229 diagrams, about 20 a file, one a section, PowerPoint's caches kept | Word's PDF of every layout; Word's cache against PowerPoint's |
| sa19-nocache | 15 of them (the first of each category, and four with turned text) with no cache | does Word draw a cache it is given, or lay the diagram out again at open (§2, D4)? Compared with the same diagrams in sa10 |
| sa20-rotation | Basic Block List, the first node turned by `custAng` 0 to 345 degrees in 15-degree steps, no cache | the `txXfrm` upright rule (D3) |
| sa30-header-hostrel | the diagram in the primary header, all its relationships from the header | where Word relates a header diagram's drawing from |
| sa31-header-mainrel | the same, with the drawing related from the main document, as [MS-ODRAWXML] 2.1.3 says | is 2.1.3's "Main Document" what Word reads? |
| sa32-header-nocache | the same, with no cache | |
| sa33-footnote-hostrel, sa34-footnote-nocache | the diagram in a footnote | does Word allow it, and from which part? |
| sa40-stale-text | the data's first node's text changed, the cache not | which text Word draws (D4) |
| sa41-empty-data | the data's nodes removed, the cache kept (docxide-pdf's case37) | |
| sa42-shared-cache | one diagram twice, its second copy's data changed, both sharing the first's drawing part | |
| sa50-glox-hier2level, sa51-glox-vertical-process-pair | docx4j's own SmartArt (`AddGloxToDocx` over the two CC-BY glox files from loki3), no cache | Word draws what docx4j makes; Word's cache is phase 5's oracle |

- **Stop list** (Word may repair or refuse these, and either answer is a finding): sa30 to sa34, sa41, sa42 (seven). Jason ruled for this round that a gallery job's timeout is a finding, not a stop; the portfolio added cr082-mu-control-b to close the round.
- **The survey of the probes** (`probes-survey.tsv`) finds what was planted: D4's check flags sa40 and sa42's
  changed text and nothing else.
- **LibreOffice as a black box** (CR-080 D11) opens sa10-gallery-01, sa20 and sa30. It ignores `custAng`: none of
  sa20's nodes is turned there.

**The run.** Word 16.0.20326.20318 on bridge 22479f7. All 26 jobs (24 and two controls) opened silently, the seven on
the stop list included: no dialog, repair, refusal, kill or timeout. One page per section, 283 in all, and the footnote
probes two pages each. The PDFs embed Aptos, Aptos-Bold and Aptos Display only. The results are in
`bridge/portfolio/<job>/`. Read with `diagrams.py`, a reader of a docx's diagrams and their caches in document order,
and with `mutool` (stext for text and its direction, trace for paths).

### 3.1 Word lays every diagram out again at open, and never draws the cache it is given

- **sa40:** Word drew the data's changed text ("Changed in the data part only"), not the cache's "Alpha". Its saved
  cache has the new text.
- **sa42:** each of the two diagrams that shared one drawing part was drawn from its own data. Word saved two drawing
  parts.
- **sa41:** the data had no nodes, and Word drew nothing at all, with an empty cache saved. The cache it was given
  held three shapes. docxide-pdf's case37 (five default blocks) is not what this Word does.
- **sa19, sa20, sa32, sa34, sa50, sa51:** every diagram given no cache was drawn and saved with one.

So the cache is Word's drawing only while it agrees with the data, which is D4's case. The data and layout parts are
what Word reads. For a Word-saved file the two agree (§3.2), so phases 1 to 3 draw the cache and D4's check catches
the rest.

### 3.2 Word's layout is PowerPoint's, to the EMU

- **sa10 (229 diagrams, PowerPoint's caches given):** Word's saved cache is the same as PowerPoint's in every shape's
  geometry, offset, extent, rotation, text rectangle, text and run sizes. Three diagrams (SmallDotsHorizontal,
  TextCardShortLine, MeetTheTeam) differ only in an empty paragraph's end-mark size.
- **sa19 (15 diagrams, no cache):** Word's layout from scratch equals PowerPoint's cache: 14 diagrams shape for shape,
  and AlternatingCircleProcess 19 of 20 shapes, 1 EMU apart.

So the gallery's PowerPoint caches are Word's own layouts too, and the gallery is a Word oracle for phase 4's
measurement as it stands.

Word rewrote AlternatingCircleProcess's `loTypeId` with `#1` appended. The file's layout definition presumably
differs from Word's built-in one of the same id, which Word then keeps apart. Noted only.

### 3.3 Text rotation: the angle is the shape's plus `txXfrm`'s, and turned text has no text layer

- **sa20:** Word puts `custAng` on the shape's `xfrm rot`, for every angle, and writes no `rot` on `txXfrm` (it omits
  0). The text turns with the shape. At 90, 180 and 270 degrees it is real text in that direction, upside down at
  180. No upright rule applies to a node the user has turned.
- **The gallery's turned text rectangles** (sa10, 25 combinations; Word's PDF read at gallery-01 pages 9, 12 and 15,
  gallery-07 pages 10 and 18, gallery-03 page 18, gallery-09 page 1):
  - the text's angle is `(xfrm rot + txXfrm rot) mod 360`. `txXfrm`'s `rot` is relative to the shape's;
  - where a layout keeps text upright, the cache says so: `txXfrm rot` = `-rot`. Examples: hexagons 90 and -90,
    pList2 180 and 180, process4 180 and -180, hList6 270 and 90, gear1 345 and -345;
  - where the sum is a right angle, the text is set in that direction. hList2 (270 and 0) and BlockDescendingList
    (0 and 270) read at 270.
- **A sum that isn't a multiple of 90 degrees** (15 text shapes over 5 gallery layouts) draws the text as filled outlines with **no text at all**, visible or
  invisible: sa20 at 15, 45 and 105 degrees; Balance at 356; Circle Accent Timeline at 295; Tabbed Arc at 320 and 40;
  Converging Arrows at 30 and 330. That differs from Word's WordArt, which writes invisible text under its outlines
  (CR-083 phase 0).

**What this means for D3:** there is no upright rule to write. The rule is the cache's own: draw the text body in
`txXfrm`'s rectangle, turned by the sum. POI's `XSLFDiagram` recomputes an angle, and isn't needed even as a
cross-check. One choice remained, D11: text at an angle that isn't a right angle as SVG text, searchable, which Word's
isn't; or as outlines, as Word draws it. Decided 2026-11-16 by Jason, as recommended: (a), SVG text.

### 3.4 Headers and footnotes

- **sa30, sa31, sa32:** Word drew the header's diagram in all three. On save it related the drawing from the header
  part's own `.rels`, including sa31's, where the input had it in the main document's. Since Word lays out afresh
  (§3.1), sa31 doesn't show that Word reads a main-document relationship, only that it doesn't object to one.
- **sa33, sa34:** Word allows a diagram in a footnote, draws it, and relates its drawing from the footnotes part.
- With the survey's count (§4: every drawing relationship in the corpus is in the host part's own `.rels`), the
  locate step takes the host part's relationship, and the main document's only as a fallback. [MS-ODRAWXML] 2.1.3's
  "Main Document" describes neither what Word writes nor what producers write.

### 3.5 docx4j's own SmartArt

sa50 and sa51 (`AddGloxToDocx`, no cache) open silently and are drawn: Hier2Level's three boxes and connectors,
VerticalProcessPair's eight shapes. Word's saved caches (5 and 8 shapes) are phase 5's oracle. The glox files' sample
data has no text, so the boxes are empty.

### 3.6 What Word's caches hold

The same as the gallery's (§2):
- no `grpSp`, `cxnSp` or `normAutofit`;
- the fitted size in each run's `sz`;
- `bodyPr` with its insets, `anchor` and `wrap` written out in full on every shape, for example `lIns`/`tIns`/
  `rIns`/`bIns` 137160 and `anchor="ctr"` on Basic Block List.

## 4. The load survey's count

The portfolio's scan, 2026-11-15 (`~/fidelity-cc/owed/2026-11-15-cr082-phase0/`: `summary.json`, `README.md`, its
scanner `cr082scan.py`, and the sample). It covered 94 shards (00 to 5d), 1,190,081 documents, with none unread. The
scanner was checked first on the 24 probes, and gave §3's table's answers.

**What's there:**
- 3,028 documents have a diagram data part, and 3,017 of them have a diagram (11 have only orphan data parts).
- Those 3,017 documents hold 4,943 diagrams:
  - 4,766 diagrams have a cache and 177 don't;
  - per document it is all or nothing: 2,902 documents fully cached, 115 with no cache at all, none mixed;
  - one diagram in 2,244 documents, two in 389, three in 157, up to 41.

**Without a cache means Word 2007.** 112 of the 115 cacheless documents say `Microsoft Office Word 12.0000` in
app.xml (the other 3 are pooled). So phase 4's population is about 3.8% of the documents with SmartArt, and their
layouts are Word 2007's.

**Where the diagrams sit:**
- by part: document 4,935, header 4, footer 3, glossary 1, and none in footnotes, endnotes or comments;
- 7 documents have a diagram outside the main document;
- **every drawing relationship is in the host part's own `.rels`**, headers and footers included. None is in the
  main document's `.rels` for a header or footer diagram, which is the letter of [MS-ODRAWXML] 2.1.3, and none is in
  the data part's. So §5's locate step takes the host part first, and sa31 says whether Word also follows the main
  document's.

**In the caches (4,766 drawing parts):**
- no `dsp:grpSp`, `dsp:cxnSp` or `a:normAutofit` at all, as in the gallery. A byte search of every drawing part
  agrees. Phase 3's `cxnSp` and phase 2's autofit are therefore for completeness, not the corpus;
- a `txXfrm` with `rot` in 767 documents (5,099 elements; Word omits `rot="0"`), so the upright rule matters to
  about a quarter of them;
- `a:sp3d` in 568 documents and `a:scene3d` in 517. The scan doesn't say how many are real 3-D (a bevel, an
  extrusion, a camera other than the front) rather than empty or flat; the sample's phase 6 run sorts that. The
  gallery's 88 were all empty;
- `a:blipFill` in 126 documents (494 elements), so picture layouts with pictures occur, which the gallery doesn't
  have.

**The other figures:**
- the cheap stale check (D4) flags 6 documents, 9 diagrams;
- anomalies, counted and not drawn: 15 `dataModelExt` relIds that resolve to no drawing relationship (among the
  177), and 30 `dgm:relIds` inside an `mc:Fallback`, not counted as diagrams.

**The sample for phases 1 and 6** (`cr082-phase0-sample.tsv`, seed 20261115, each document in one stratum, the rarer
first) has 413 documents: all 7 outside the main document, all 6 stale, 100 of the 115 with no cache, and 300 of the
2,889 others.

## 5. Still to do in phase 0

- The gate (core-tests, passed 2026-11-15 at 2,705 run, 0 failures, before Word's round; rerun before the commit) and
  the commit, on Jason's word.
- D2 and D11 decided 2026-11-16 by Jason: "CR-082 phase 0 D2 and D11 as recommended" (CR §8).
