# CR-082: SmartArt drawn - from its drawing cache (`dsp:drawing`), and by its own layout definition where there is none

Status: COMPLETE 2026-11-27 (phase 7: Jason, "do phase 7, you may edit the Getting Started .docx with changes tracked"). PROPOSED 2026-11-09. Drafted on Jason's request (the four CRs of 2026-11-09; see CR-080's Status). Phase
0 done 2026-11-16 (066d8b562; below); phase 1 done 2026-11-17 (below); phase 2 done 2026-11-18 (below); phase 3 done 2026-11-18 (below); phase 4's measurement done 2026-11-18 with Word's round on the cacheless sample, and Jason's go/no-go: option B, a spike first; the spike done 2026-11-18 with Word's rounds cr082-lin and cr082-handedits, and the port of B started (below); the rest of B done 2026-11-24, the engine wired in for 75 layouts (findings §13.29); phase 4 done 2026-11-24 with D4's stale cache and Word's PDFs (findings §13.30); phase 5 done 2026-11-24, docx4j's own SmartArt given Word's presentation model and a drawing cache, Word's rounds cr082-phase5 and cr082-phase5b (`phase5-findings.md`); phase 6 done 2026-11-25, the gap report: every diagram in Word's saves drawn as Word draws it, a locked canvas and a group's diagram drawn, two NPEs that lost whole documents fixed (`phase6-findings.md`); phase 8 done 2026-11-26 at its thirteenth step (fab18926d, 705e00cb4; the list 92 + 6 of 176; U53 to U55 left open in `phase8-findings.md` §18), the layouts still off taken by CR-090 (its D1); D1 to D11 decided 2026-11-16 (§8): all as recommended, but D6, a separate CR (CR-087). Needs CR-080's phases 1 and 2 (geometry and drawing a shape). Read against docx4j
c0a66b610, Apache POI trunk ae62bb5116 and docxide-pdf 9508da2, and the specifications in §12. Revised 2026-11-09
(Jason: "add a rendering phase to the CRs where appropriate: WordArt or SmartArt we can't output is a gap"):
- phase 4 draws a diagram that has no cache by running its own layout definition (D1, D8);
- phase 5 gives docx4j's own SmartArt a cache (D10);
- phase 6 reports every diagram still not drawn as a gap (D9).

Reviewed 2026-11-09 by a Claude Fable 5.1 session at Jason's request. Its findings were applied on Jason's word
("apply the review's findings"):
- ChristopherVR/ooxml's engine described as it is: one of three layout paths, trusted for an allow-list. Phase 4 now
  measures it against Word first, behind a go/no-go;
- the gallery files stay on the share;
- a stale-cache check (D4);
- the registry dependencies aligned.

Revised 2026-11-09 (Jason: "make the LibreOffice wording black-box only in all four CRs; rewrite POI's txXfrm
text-rotation rule and its VML shape-type table"):
- LibreOffice is a black-box oracle only (CR-080 D11);
- POI's `txXfrm` rule (CR-082) and its `ShapeType` table (CR-083, CR-080 D6) are written independently and not
  ported.

Phase 0 begun 2026-11-15 (Jason: "start CR-082 (smart art) phase 0"):
- `DiagramDrawingPart` typed `CTDrawing` as D2 recommends, with a test;
- the PowerPoint gallery moved into docx and read by docx4j, all 229;
- Word's round (`cr082-phase0`, 24 jobs) run the same evening, all silent;
- the load survey's count from 94 shards.

What Word's round found:
- Word lays every diagram out again at open, and never draws a cache it is given;
- its layout equals PowerPoint's to the EMU;
- the text's angle is the shape's `rot` plus `txXfrm`'s, so D3 needs no upright rule of its own;
- text at an angle that isn't a right angle has no text layer in Word's PDF (new D11, decided 2026-11-16: (a), SVG text).

The record is `CR-082-notes/phase0-findings.md`.

Owner: Jason Harrop. Drafted with Claude Opus 5.5.

## 0. Summary

A SmartArt diagram in a docx comes out of docx4j's PDF as an empty paragraph. The fidelity register has the Enterprise
manual's case open (`open-leads.md`, 2026-10-29): a 432 by 100pt diagram drawn by Word over 110pt and by docx4j as one
25pt line, so everything below moves up 75pt and two headings change pages.

When Word saves a SmartArt it also saves the result of laying it out: the drawing part (`word/diagrams/drawingN.xml`,
`dsp:drawing`), a tree of ordinary DrawingML shapes, each with its geometry, fill, line, style, text and text
rectangle. This CR draws that tree with CR-080's shape drawing and its text as DrawingML text.

Some diagrams have no drawing part: docx4j's own `CreateDocxWithSmartArt` writes none, and other producers may not.
For these, phase 4 runs the diagram's own layout definition (`dgm:layoutDef`, which every SmartArt carries in its
layout part) over its data. That produces the tree Word would have cached, which is then drawn the same way. The
engine's source is ChristopherVR/ooxml (Apache-2.0), measured first against Word's own caches, which are its oracle,
before the port goes ahead (phase 4's go/no-go). The text list of D1 is the floor that ships whatever the outcome.

A diagram that still can't be drawn as Word draws it is reported as a gap with its reason (D9), never silently
dropped.

It also fixes a defect found while drafting: `DiagramDrawingPart` is declared to hold a `CTDataModel` but holds the
drawing's `CTDrawing`, so its typed `getJaxbElement()` throws (§1).

## 1. What docx4j does today

- **FO**: a `wp:inline` or `wp:anchor` whose `a:graphicData` has `uri` `.../drawingml/2006/diagram` writes an empty
  block of the paragraph's line height. Nothing of the diagram is drawn, and its extent isn't reserved.
- **The parts**: `DiagramDataPart`, `DiagramLayoutPart`, `DiagramStylePart`, `DiagramColorsPart` and
  `DiagramDrawingPart` exist (`org.docx4j.openpackaging.parts.DrawingML`). The drawing part's root unmarshals as
  `org.docx4j.dml.diagram2008.CTDrawing` (`dsp:drawing`, with `CTShape` and `CTGroupShape`: `spPr`, `style`, `txBody`,
  `txXfrm`, all DrawingML types). But the class is `JaxbDmlPart<CTDataModel>`, so
  `DiagramDrawingPart.getJaxbElement()` throws `ClassCastException: CTDrawing cannot be cast to CTDataModel`. Measured
  2026-11-09 with the 17.3.6 bundle on `text-extraction/extraction-probe.word-resave.docx` and
  `strict/strict-smartart.docx`; the untyped `JaxbXmlPart.getJaxbElement()` returns the `CTDrawing`.
- **Finding the drawing**: `InspectWalk` (CR-050) already follows the data part's `dsp:dataModelExt relId` to the
  drawing part, a relationship of the story part, for the text model.
- **Creating SmartArt**: `CreateDocxWithSmartArt` (and glox4j) writes the data, layout, style and colours parts and
  no drawing part. Word lays such a diagram out at open, and docx4j's PDF has nothing to draw from (D1).

## 2. What Word does

- Word re-lays a diagram out from its data and layout parts at open, and saves the drawing part as its result.
  docxide-pdf's case37 (its roadmap, 2026-11-08) shows the consequence: a hand-built SmartArt with an empty data model
  beside a full drawing cache is drawn by Word as five default blocks, not as the cache. So the cache is Word's drawing
  only for a file Word saved last (D4).
  - **Measured in phase 0** (Word 16.0.20326.20318): Word lays every diagram out again at open and never draws a
    cache it is given.
    - A changed node's new text is drawn, and the saved cache follows it.
    - Two diagrams sharing one drawing part are each drawn from their own data.
    - A data model with no nodes is drawn as nothing. Case37's default blocks didn't happen.
    - Word's layout equals PowerPoint's to the EMU (229 gallery diagrams).
- A diagram's shapes carry `dsp:txXfrm`, the text's rectangle, separate from the shape's. For a rotated shape, PowerPoint
  and Word turn the text so that it reads upright. [MS-ODRAWXML] §2.10.3.5 defines `txXfrm` only as "a 2-D transform
  to be applied to the text body of the shape", so the rule is measured in phase 0 and written from that (D3).
  - **Measured in phase 0:** the text's angle is `(xfrm rot + txXfrm rot) mod 360`. A layout that keeps text upright
    writes `txXfrm rot` = `-rot` in the cache; a node the user turned (`custAng`) turns its text with it, upside
    down at 180.
  - Text whose angle isn't a multiple of 90 degrees is drawn by Word as outlines with no text at all, visible or
    invisible (D11).
- SmartArt text is DrawingML text (`a:txBody`: `a:bodyPr` with insets, anchor, `vert`, `rot` and `a:normAutofit
  fontScale lnSpcReduction`; `a:p`, `a:r`, bullets), not WordprocessingML.

- Word doesn't treat a missing `normAutofit` as "no autofit" ([MS-OI29500] 2.1.1381), and a `bodyPr` attribute
  that isn't given is inherited from the theme (2.1.1379). The stored `fontScale` is what Word applied. See §12.

Phase 0 measures, through the bridge, how Word's PDF draws a diagram and its text, and how its saved cache compares.

## 3. Sources evaluated

- **Apache POI `XSLFDiagram`** (273 lines, `@Beta`): turns a pptx's `dsp:drawing` into an `XSLFGroupShape` (each
  `dsp:sp` becomes a `p:sp`, `txXfrm` replacing the text anchor, with the text's rotation recomputed). Its drawing is
  POI's pptx renderer (CR-080 §3.1). **Not ported** (Jason, 2026-11-09). docx4j writes its own `txXfrm` rotation rule
  from phase 0's measurements; POI's is at most a cross-check on the result.
- **docxide-pdf** (`src/docx/smartart.rs` 361 lines, `src/pdf/smartart.rs` 584): reads `dsp:sp` (geometry, fill,
  line, `txXfrm`, a text body with bullets) and draws with its geometry engine, the text in the preset's text rectangle.
  Its roadmap says what it doesn't do: `dsp:grpSp` groups, `dsp:cxnSp` connectors, a layout engine ("not planned"),
  anchored SmartArt wrapping other than `wrapNone` (laid out inline), and SmartArt pictures drawn through their own
  path. **Port nothing.** CR-080's engine and chart-render's text do the same, and docxide's handling of text is its own
  layout of its own model. Read it as a cross-check on which shape properties matter.
- **docx4j-chart-render**: `TextStyle` and `TextWrap` lay out and wrap DrawingML text as SVG text, measured against
  Office for chart text (CR-037). They are the obvious base for SmartArt text (D3).

Considered on Jason's second list (2026-11-09), each read in its code:

- **rust-office-art and rust-docx** (extend-hq/rust-office, MIT and Apache-2.0, Rust, d665c48; four days old at
  reading). These draw a saved SmartArt for docx and pptx through one shape pipeline. `docs/smartart-coverage.md`
  records a pass over 229 PowerPoint-authored gallery files covering 176 layout types, from ChristopherVR/ooxml
  (Apache-2.0), with their caches transplanted unchanged into Word packages. It reports every diagram drawn and the
  cached text exact. Pixel parity with Word is not claimed. Three of its findings apply here directly:
  - the drawing's relationship id is the **host part's**: a data-part image relationship of the same id once shadowed
    it;
  - extents must stay integral EMUs;
  - cached text is authoritative, with the data model's text used only when there is no cache at all.

  **Port nothing** (Rust). **Take the findings, and the gallery as a supplement to phase 0's Word probes** (it is
  PowerPoint's, not Word's).
- **office-open-xml-viewer** (yukiyokotani, MIT, `packages/pptx/parser/src/smartart_fallback.rs`, 905 lines). It
  replays the cache. With no cache, it draws the data model's `node` and `asst` points' text as a list indented by
  depth in the diagram's box, a deliberate degradation rather than a layout. **Take the degradation** (D1).
- **pptx-renderer** (aiden0z, Apache-2.0): a cache replay. `GroupRenderer.ts` special-cases particular layouts
  (`layout/cycle8`'s sectors and arrows). **No.**
- **pptx-typst** (Python): emits a stored cache as static SVG inside a Typst pipeline. **No.**
- **A full layout engine** (D1's follow-up, for diagrams with no cache):
  - **ChristopherVR/ooxml** (Apache-2.0, TypeScript, created 2026-10-01, active). The most complete found, but not a
    single general engine.
    - `src/core/diagram/engine/` (about 240 KB without its tests, 279 KB with them) has the `lin`, `snake`, `cycle`,
      `hier`, `pyra`, `composite` and connector algorithms, constraints and rules, text fit and font search, for docx
      and pptx.
    - Its own `engine-first-allowlist.ts` routes a layout to that engine only where the engine "is measurably at least
      as good as the legacy family-based interpreter (`smartart-layout-interpreter.ts`) on EVERY dataset fixture of
      that layout in the 229-fixture COM gallery corpus". Every other layout falls back to the legacy interpreter, and
      then to an algorithmic heuristic.
    - So the project has three layout paths, measured against PowerPoint's caches, not Word's. It is five weeks old,
      and AI-assisted (its repository carries `CLAUDE.md` and `AGENTS.md`). It also ships
    PowerPoint's built-in layout definitions, taken from PowerPoint-saved files (Microsoft's `dgm:layoutDef` content).
    A reader needs none of those, because every SmartArt carries its own layout part.
  - **aurochs** (trkbt10, MIT, TypeScript, last pushed 2026-05-11): `packages/@aurochs-office/diagram/src/layout-engine/`,
    about 8,700 lines with its tests, registering `lin`, `sp`, `hierChild`/`hierRoot`, `cycle`, `snake`, `pyra`,
    `composite`, `conn` and `tx`.
  - **LibreOffice** (MPL-2.0) has a SmartArt layout engine of its own. It is a black-box oracle only (CR-080 D11): probe documents converted with `soffice` and the output compared, its source not read. MPL-2.0 is file-level
    copyleft, and a Java translation would stay MPL. Apache OpenOffice's version of that file, Apache-licensed, is a
    3.5 KB stub.

  None is measured against Word in its repository.

## 4. Corpus facts (2026-11-09)

The four fidelity corpora hold no SmartArt (`dgm:relIds` in 0 of 561 documents). The Enterprise manual has one
(above). docx4j-core-tests has six files with a drawing part. Phase 0 counts SmartArt with and without a drawing part
in the load survey's catalogue (its `parts` column, through the portfolio).

## 5. Approach

1. **Phase 0 fix**: `DiagramDrawingPart` becomes `JaxbDmlPart<CTDrawing>` (D2).
2. **Locate**: from `dgm:relIds r:dm`, the data part, its `dsp:dataModelExt relId`, then the drawing part, a relationship
   of the part that holds the drawing (body, header, footer, note), as `InspectWalk` already does, and then of the
   main document part. [MS-ODRAWXML] §2.1.3 names only the main document as a WordprocessingML source. Phase 0 found
   Word and the corpus relating it from the host part:
   - Word's saves of header and footnote diagrams do, and so does every one of 4,766 drawing relationships in 94
     shards of the load survey;
   - Word allows a diagram in a footnote too. Never a relationship of the
   data part: rust-office found a data part's image relationship of the same id shadowing the
   drawing.
3. **Draw**: the diagram is one SVG of the inline's or anchor's extent. Its `dsp:spTree` is flattened as CR-080
   flattens a group (`dsp:grpSp` included), each `dsp:sp` drawn with CR-080's `ShapeRenderer` (geometry, fills, lines,
   style references resolved against the diagram's own `a:style` and the theme) and CR-081's effects where present.
   Picture fills (`a:blipFill` in a `dsp:spPr`) resolve through the drawing part's relationships.
4. **Text** (D3): each shape's `a:txBody` laid out in its `dsp:txXfrm` (or the geometry's text rectangle when absent),
   with `normAutofit`'s stored `fontScale` and `lnSpcReduction` applied as Word stored them (not recomputed), drawn as
   SVG text with chart-render's `TextWrap`, turned by the shape's `rot` plus `txXfrm`'s (phase 0; there is no
   separate upright rule). Theme fonts (`+mn-lt`, `+mj-lt`) and the
   diagram's `a:fontRef` resolve through the theme; fonts map through `PhysicalFonts` as the rest of the PDF does.
5. **Into the FO**: the SVG goes into the place the inline or anchor already has (`WordLayoutFixups`, as a picture),
   so the 432 by 100pt diagram reserves its extent. That is a layout change, gated.

## 6. Phases

- **Phase 0, the fix and the oracle.**
  - `DiagramDrawingPart` typed `CTDrawing` (D2), with a test on the six core-tests files.
  - Probes: one SmartArt in a header and one in a footnote, to see which part Word relates the drawing from
    ([MS-ODRAWXML] §2.1.3 names only the main document); then each SmartArt category (list, process, cycle,
    hierarchy, relationship, matrix, pyramid, picture) in two
    layouts, with one-level and two-level text, rotated shapes (a cycle; and one shape with text turned through 0 to 345 degrees in 15-degree steps, the oracle for
    the `txXfrm` upright rule, which is written from it) and a picture layout; Word saves each and
    makes its PDF (bridge). The numbers come from `mutool trace` (paths) and text positions (`mutool stext`).
  - The load survey's count (via portfolio).
  - ChristopherVR/ooxml's gallery of 229 PowerPoint-authored diagrams (Apache-2.0), with its caches moved into docx
    packages as rust-office did, as a breadth test: every diagram draws, and its cached text is complete.
    - Each file carries Microsoft's own `dgm:layoutDef` in its layout part. So the transplanted gallery stays on the
      share, as the corpora do, and is not committed; rust-office drew the same line ("Installed template XML stays in
      local artifacts").
    - The repository keeps to small fixtures, as docx4j-core-tests' six SmartArt files do.
  - **Gate:** core-tests; numbers committed.
  - **Done 2026-11-16** (begun 2026-11-15; committed 066d8b562, core-tests 2,705 run, 0 failures): see
    `CR-082-notes/phase0-findings.md`.
- **Phase 1, the shapes.**
  - Locate, flatten and draw every `dsp:sp` and `dsp:grpSp`, with no text yet, in FO (visitor and XSLT); the
    diagram's extent reserved.
  - A diagram with no cache (177 diagrams in 115 documents, almost all Word 2007; phase 0 findings §4) gets its
    extent reserved, empty, and is reported (`render.smartart.no_engine`). Phase 2 fills it with D1's text list
    (Jason, 2026-11-16).
  - **Gate:** probes' shapes within CR-080's tolerance; a fidelity gate against the then baseline (only documents with
    SmartArt should move); the Enterprise manual's p40 checked by page.
  - **Done 2026-11-17** (built by an Opus 5.5 session, reviewed by a Fable 5.1 subagent, at Jason's word): see
    `CR-082-notes/phase1-findings.md`.
    - `DiagramRef` (core, `org.docx4j.model.diagram`, a host `Part`: CR-087 D4's locator), `ShapeRenderer.drawDiagram`
      (chart-render), `XsltFOFunctions.createSmartArt` by both routes: the diagram a picture of its extent;
      `render.smartart.no_engine` for one with no cache, `render.smartart.broken` for a broken package.
    - Word's PDFs: every path within 0.084pt, page by page, both routes; `DiagramRendererTest` 228 of 230 diagrams
      within 0.1pt, two named; the manual's p40 drawn, pages 40 to 43 as Word's.
    - Gates b526 and (after the review) b527 against b525: 0 movers, events equal (no corpus document has SmartArt). The load survey's sample (413
      documents): no diagram failed to draw; the 14 documents that fail fail as they did before.
    - Found: a note's diagram (and picture, chart, hyperlink) was lost, as the conversion never made the notes part
      current: fixed the same day, PDF and HTML (findings §4a); an inline drawing's effect extent: a picture's and WordArt's is the stated one, a diagram's Word's own; docx4j
      takes a diagram's from its drawing where it is stated 0 and the drawing overhangs more than 8pt (findings §5);
      a `wedgeRectCallout` at adjustments 0 (CR-080's geometry). D4's stale check isn't built yet (phase 2 or 6).
- **Phase 2, the text.**
  - `a:txBody` as SVG text in `txXfrm`, autofit as stored, bullets, upright rotation.
  - A diagram with no cache: D1's list, the data model's `node` and `asst` points' text indented by depth, in the
    extent phase 1 reserved, with the same SVG text, still reported (`render.smartart.no_engine`) until phase 4 draws
    it (Jason, 2026-11-16).
  - **Gate:** probes' text positions within tolerance (to be set from Word against itself).
  - **Done 2026-11-18** (built by an Opus 5.5 session, reviewed by a Fable 5.1 subagent, at Jason's word): see
    `CR-082-notes/phase2-findings.md`.
    - `TextBody` (chart-render, package-private) lays each cached shape's text out in its `txXfrm`, a box in the
      drawing's frame, turned by the shape's rotation plus its own. The text is drawn as SVG text, searchable in the
      PDF, and turned text too (D11 (a)).
    - Lines are wrapped at spaces, with the spacing's share of ascent plus descent. The baseline is the height less the
      descent, never above three quarters of the height: Word's rule, from round cr082-lnspc (Jason: "do the Word
      sweep of line spacings from 10% to 100%"), within 0.63pt at every spacing.
    - Also: bullets and automatic numbers aligned with their line, autofit as stored, `vert` and `vert270`.
    - `ShapeRenderer.drawDiagramList` draws D1's list for a diagram with no cache, by both routes, still reported.
    - The tolerance set from Word against itself is 1.0pt. Word puts its frame and its text each on a 1/300-inch
      grid, and its glyphs up to 0.4pt from the font's advances. Against Word:
      - 2,156 texts in 266 diagrams: median 0.17pt, the farthest 0.84;
      - turned text against Word's outlines (25 diagrams): within 0.57pt;
      - the PDFs, both routes: 3,548 of 3,554 gallery words within 0.87pt;
      - the manual's p40 diagram text where Word's is.
    - The one departure is a 0.25pt line-break knife edge (g11-08).
    - Word's text colour differs from the cache's in 11 of 255 diagrams, and neither the cache nor the colours part
      predicts it; phase 4's.
    - Gate b547 against b546: 0 movers, events equal (no corpus document has SmartArt). The load survey's sample:
      no diagram fails to draw, 150 drawn as lists.
- **Phase 3, the rest.**
  - `dsp:cxnSp` connectors (CR-080.3), anchored diagrams wrapping as pictures do, headers and footers, HTML output
    (CR-080 D5).
  - **Gate:** probes; corpora.
  - **Done 2026-11-18** (built by an Opus 5.5 session, reviewed by a Fable 5.1 subagent, at Jason's word): see
    `CR-082-notes/phase3-findings.md`.
    - `dsp:cxnSp` isn't in the diagram drawing's schema (`dsp:spTree` holds `dsp:sp` and `dsp:grpSp`); PowerPoint and
      Word draw connectors as `dsp:sp`, and no cache seen has one. One a producer writes is dropped as the part is
      read, the shapes beside it drawn; tested.
    - One policy for every output, `SmartArt.draw` (chart-render, moved from the PDF's FOShapes): HTML draws the
      diagram as the PDF does, by both routes (`ShapeDrawer.drawDiagram`, `HtmlShapes.diagram`), its text SVG text.
    - Round cr082-phase3 (9 probes: anchored square, tight, top and bottom, behind, in front; a header's and two
      footer diagrams): every diagram drawn from Word's cache, six pages word for word with Word's within 0.49pt.
      A diagram wraps exactly as a picture of its extent does; where the page isn't Word's (tight wrap's both sides,
      two footer cases) a picture's isn't either, recorded in the fidelity register.
    - Gates b548 and (after the review) b549 against b547: 0 movers, scoreboards identical. The load survey's sample in
      HTML: 411 and 412 of 413 converted (the failures older, not the diagram's), 655 diagrams drawn, 152 as lists.
- **Phase 4, diagrams without a cache: the layout engine** (D1, D8).
  - **First, the measurement and the go/no-go.**
    - ChristopherVR/ooxml's three paths (the engine on its allow-list, the legacy interpreter and the heuristic) are
      run, as they are, against Word's caches for the gallery and phase 0's Word-saved probes, with each drawing part
      removed.
    - Listed: which layouts each path reproduces within tolerance.
    - From that list, Jason decides what is ported: the engine alone for the layouts it reproduces, the interpreter as
      well, or nothing.
    - The estimate is set then.
    - **Measured 2026-11-18** (`CR-082-notes/phase4-findings.md`, harness in `phase4/`; ooxml at 9ff78cf6a):
      - within 1% of the frame, the engine reproduces 23 of the gallery's 176 layouts (35 of its 229 diagrams), the
        best of them to the EMU;
      - legacy reproduces 1 layout and the heuristic none.
      - What separates the rest is classed: shapes omitted (12 layouts, 7 of them `conn` connectors, among them the
        hierarchies and org charts, every box right), shapes painted (15), font fit (10), text on the wrong shapes
        (18), geometry (96).
      - Of the load survey's cacheless sample (158 diagrams), the layouts of 18 are reproduced as the engine stands,
        and of about 61 to 70 with five named fixes. The engine declines any diagram with an assistant node, which the
        gallery lacks and 9 of the 100 cacheless documents have.
      - Options A (the engine for its 23), B (A with the fixes) and C (nothing), with a Word round on the 100
        cacheless documents recommended first, are for Jason's go/no-go (findings §7).
    - **Word's round, 2026-11-18** (findings §10): Word laid out the 100 cacheless documents' 158 diagrams (155
      scored). That overturns the forecast:
      - the engine reproduces 3, not 18;
      - its boxes are within 1% in 28.
      - 79% of the diagrams carry hand edits (`custT`, `custScaleX`/`Y`, `custLinFactNeighborX`/`Y`, ...). The gallery
        has none, and the engine reads none of them.
      - In all but one of the 11 unedited hierarchies and org charts every box is right, with only the connectors
        missing.
      - The engine declines only an assistant it can't place: 1 diagram, not 9.
    - **Decided 2026-11-18 (Jason): "I favour option B with a spike first."**
      - The spike as proposed (findings §10.6): the engine's core and `alg-linear`, Basic Process to the EMU in
        Java, then the commonest hand edits, scored on this round's edited diagrams.
      - ooxml's NOTICE goes to `legals/NOTICE` first (D8).
      - B's estimate is set from the spike's result.
    - **The spike, 2026-11-18** (findings §11, §12; Fable-reviewed): the engine's core ported to Java
      (`docx4j-chart-render`, `org.docx4j.chart.render.smartart.layout`: `lin`, `composite`, `conn`, `tx`, `sp`; no
      text fit yet); ooxml's NOTICE in `legals/NOTICE` (Jason: approved).
      - Word fits a `lin` run by a bisection on its scale that stops within 1/512 of its lower bound (Word's round
        `cr082-lin`, 70 of 70 probes). ooxml lacks it. Ported, it reproduces 68 of the round's 70 diagrams to the
        EMU, the other 2 needing the text fit.
      - The hand edits (`custScaleX`/`Y`, `custLinFact*`), measured on Word's round `cr082-handedits`, and the
        connectors' thickness and overlap rules: 27 of 29 to the EMU.
      - Geometry alone: the gallery 40 of 229 exact to the EMU, 13 more but for hidden text carriers (ooxml's
        `moveWith` merge, not yet ported); Word's cacheless round 5 of 158 (94 on algorithms not yet ported).
      - Estimate for B: about 3 to 5 weeks (§12.5); the hand edits are measurable a round per algorithm.
    - **The port of B, from 2026-11-18** (findings §13; each step Fable-reviewed):
      - step 1 (208aafd68): hidden text carriers folded as Word folds them, and each shape's text box (`txXfrm`).
        The gallery 53 of 229 exact to the EMU, Word's round 8 of 158.
      - step 2: the text fit. Each shape's text body is the one Word caches (§13.2), measured with phase 2's text
        layout. Sizes are fitted, shared across nodes and searched where they size the layout (ooxml's
        `text-fit`, `font-groups`, `font-search`, `text-grow`). Custom text (`custT`) keeps its own size.
        - Sizes as Word cached them, where every box is exact: the gallery 51 of 53 diagrams, Word's round 7 of 8,
          `cr082-lin` 67 of 68, `cr082-handedits` 24 of 27.
        - Shapes: 322 of 538 in the gallery. In Word's round, 64 of 118 fitted shapes, plus 194 custom-text shapes,
          which agree by construction. The rest are mostly in diagrams whose boxes are still wrong.
      - Word's rounds `cr082-fit` and `cr082-scale` (findings §13.4):
        - Word's fit threshold is within −0.01 to +0.02 pt of our text block, varying with the size; its rounding
          isn't found. A margin of 0.0075 pt, ported, takes 265 of 282 probes.
        - Under hand scaling, Word's size grows less than the box, and identical nodes can differ by a point; not
          ported.
      - Word's round `cr082-grow` (findings §13.5): a hand scale that makes nodes taller barely moves Word's size
        (Basic Process: 56 pt to 110%, then 58 pt flat to 150% while the box grows by a third). The cap's source
        isn't found; not ported.
      - step 3 (findings §13.6): `snake`, `cycle`, `pyra` and the hierarchies (`hierRoot`, `hierChild`, assistants)
        ported. From Word's caches: a snake's and a cycle's scale is on `lin`'s bisection grid; a composite snake
        cell with an `ar` takes its frame; a connector is as thick as its arrowhead (`hArH`) or its stem
        (`stemThick`), else the size across its placing algorithm's flow (the spike had it across its own line). The gallery 76 of 229 exact (was 53, 0 declined), Word's round 13 of 158 (1
        declined). Most hierarchies have every box right, lacking only their connectors (B's first fix).
      - Word's round `cr082-step3` and the hierarchies' connectors (findings §13.7): a connector's `h` is its size
        across, an arrow's box the thicker of its head and its stem; a hand-scaled shape in a composite scales
        about its centre, and a hierarchy packs by what it draws (Organization Chart's scale probes, 10 of 10
        within 0.1 pt; Hierarchy's 4 of 4); hierarchy connectors routed as Word's `custGeom` lines. Within 1 pt:
        the gallery 105 (was 96), Word's cacheless round 41 (was 18). The round's moves, cycles, snakes and pyramid not yet ported.
      - The hierarchies' moves (findings §13.8): `custLinFact*` moves a composite's child alone by the fraction of
        its own size, held to the frame; its lines follow, a bend keeping its distance from the moved node, a bend
        that can't reach it drawn straight. h2 10 of 10 and h3 8 of 8 within 1 pt (were 0 and 5); Word's cacheless
        round 54 within 1 pt (was 41), the gallery unchanged.
      - Word's round `cr082-moves` (findings §13.9): the frame holds a moved node on every side; a hand-scaled node
        moves by its unscaled size; a bend is held between the line's ends (a manager moved down past it); a
        snake's nodes move as a composite's, a cycle's don't. Organization Chart 16 of 16 and Hierarchy 10 of 10
        within 1 pt; Basic Radial's hub and Horizontal Hierarchy wait on their own layouts.
      - The four candidates (findings §13.10 to §13.12): Horizontal Hierarchy's straight lines (a box as long as
        the line, as thick as its `h`, turned to its angle) and its moves; Labeled Hierarchy (a `lin` fits the tree
        on its grid; bands from the laid-out level); Basic Radial sized by its constraints, its spokes drawn, the
        rings' `custScale` and `custRadScaleRad`; hand scale in snakes and in Basic Pyramid. Within 1 pt: the
        gallery 110 (was 105), Word's cacheless round 60 (was 54), cr082-step3 58 of 78 (was 43). Open: Basic
        Radial's 127/128 residue, `custRadScaleInc`, three-band Labeled Hierarchy, Vertical Bending Process's scaled
        cells.
      - The other open items (findings §13.16): `custRadScaleInc` (a turn of half the step); Vertical Bending
        Process (a snake cell's literal sizes scale; hand-scaled cells); hand scale on shapes directly under a
        `hierRoot` (Labeled and Horizontal Multi-Level Hierarchy); Radial Cycle's ring arcs; Radial List's hub.
        Within 1 pt: the gallery 112, Word's cacheless round 67 (was 60), cr082-step3 64 of 78.
      - Word's round `cr082-labeled` (findings §13.17): a `lin`'s composite sizing its parts from a user variable
        takes their extent along the flow (Labeled Hierarchy's bands); 11 of the round's 18 within 1 pt (was 2),
        l1-08 exact. The bands' shrink where they don't fit isn't ported.
      - Word's round `cr082-radialcycle` (findings §13.20): a ring drawn by curved transitions leaves about twice sibSp
        of ring between neighbouring spokes' edges and counts the ring in the fit (to the radius plus the transitions' h);
        Radial Cycle with 2 to 10 spokes within 1 pt, the gallery 114 within 1 pt (was 112).
      - Word's round `cr082-radiallist` (findings §13.21): Radial List's spokes bounded by their composite's content,
        the ring's radius measured per spoke count (no rule for 2 to 5), one spoke a ring of one, a hidden ellipse
        clipped as its box; the round's 15 within 1 pt (were none), the gallery 115 (was 114).
      - Hierarchy List and the hierarchies' fit (findings §13.22): a hierChild row of plain shapes holds them as
        items; an outermost hierarchy's scale on Word's bisection grid; a node's extent what its composite draws.
        Hierarchy, Organization Chart and the horizontal hierarchies exact wherever their boxes were right; exact:
        the gallery 91 (was 79), the survey 52 (was 25), cr082-step3 50 of 78 (was 22), cr082-moves 41 of 50 (was 6).
      - Word's round `cr082-hlist` (findings §13.23): a Hierarchy List child's hand scale is its size in the column,
        its hand move moves it alone after the fit; the round's 27 and the survey's 9 Hierarchy Lists exact; the survey
        61 exact, 78 within 1 pt (were 52, 69).
      - Organization Chart (findings §13.24): a report's bend below an assistant band counts the assistants' own
        reports; every Organization Chart in the gallery, the survey and the rounds exact; the survey 66 exact, 83
        within 1 pt (were 61, 78).
      - Word's round `cr082-orgchart` (findings §13.25): Left Hanging aligns its column's whole extent, Both pairs its
        reports in rows; assistants, deep and wide trees were already right; the round's 23 exact (were 20).
      - Word's round `cr082-orgchart2` (findings §13.26): assistants in rows, and Right Hanging over reports that
        overhang left aligned by the column's extent, confirmed; the round's 20 exact with no change.
      - Vertical Block List (findings §13.27): a row nested in a column occupies its content's extent, hand scales
        included, its parts sized from its stated size; the gallery's and a survey file exact, the survey's other three
        within 1 pt, 0 worse; the gallery 92 exact, 117 within 1 pt, the survey 67, 87 (were 91, 116; 66, 83).
      - Word's round `cr082-vlist` (findings §13.28): hand-scaled Vertical Bullet List rows are laid out at primFontSz
        65 as if unscaled, then scaled; custom text is inset by its own size; a grown row's height is scaled once; a
        row 0.04 pt past its frame doesn't fit. The round's 9 of 14 exact (were 2); 0 worse; the survey 68 exact, 89
        within 1 pt (were 67, 87). Text too large for its scaled row (4 probes) and list1's s82-06e942e40c-02 open.
      - The rest of B (findings §13.29): the engine's layout written as the `dsp:drawing` Word would cache
        (`SmartArtDrawing`), painted by the quick style, colours and theme as Word paints (the gallery's matched shapes
        1,776 of 1,778, the survey's 1,853 of 1,934, every round's), in Word's z-order (every diagram whose boxes are Word's); a text
        carrier's box only where it is a `tx` node (Organization Chart's text 33 pt, was 14); the text box's turn. Wired
        into `SmartArt.draw`: a diagram with no cache on one of 75 layouts (every gallery and round instance within 1 pt)
        is laid out and drawn (`render.smartart.laid_out`), else its text is a list, `render.smartart.no_engine` saying why; of
        the survey's 157 cacheless diagrams, 97 drawn, 73 of them within 1 pt. The 75 decided 2026-11-24 (Jason: "keep
        the default, 75 layouts"). Corpus gate b550/b551: 0 movers (no corpus document has SmartArt).
      - Phase 4 finished (findings §13.30; Jason: "do those 2 things to finish phase 4"): against Word's PDFs of the 99
        cacheless documents (§10's round), line parity better in 48 of 95, worse in none (mean 0.749 to 0.815). D4: a
        cache is stale where a data text isn't in it or a shape's modelId is no data point; a stale cache laid out
        afresh where its layout is listed, else drawn and reported (`render.smartart.stale_cache`;
        `docx4j.convert.out.smartart.cache=ignore` leaves it empty); beside data with no node, nothing drawn, as Word
        (`render.smartart.no_node`); a shape-less cache is no cache (`empty_cache`: engine, else the list). Open: a
        diagram in a group or a locked canvas isn't drawn (the load survey's empty caches are all there).
  - Then the port: the chosen paths ported to Java. It takes the file's own layout definition
    (layout nodes, `alg`, `choose`/`if`, `forEach`, `constrLst`, `ruleLst`, `presOf`, `shape`) with the data model,
    quick style and colours, and gives the `dsp:spTree` Word would have cached. Phases 1 to 3 draw it.
  - The oracle is Word's own caches. Each Word-saved probe and gallery diagram has its drawing part removed, and the
    engine's tree is compared with the cache Word wrote, shape by shape: preset, offset, extent, rotation, text and
    font size, within tolerance. Then Word's PDF of the same file, which Word lays out afresh at open.
  - A layout or algorithm the engine can't run falls back to D1's text list and is reported (D9).
  - **Gate:** the gallery's layouts reproduced within tolerance, each failure named with its algorithm; core-tests;
    corpora unmoved.
- **Phase 5, a cache for docx4j's own SmartArt** (D10).
  - `CreateDocxWithSmartArt` and glox4j write the drawing part from the engine, so that a reader that draws only the
    cache (LibreOffice, viewers, docx4j's own earlier versions) draws the diagram too.
  - **Gate:** Word opens each file silently (bridge), and the cache in Word's re-save matches docx4j's within
    phase 4's tolerance.
  - Done 2026-11-24 (`CR-082-notes/phase5-findings.md`; Jason: "start phase 5").
    - Jason's decisions (2026-11-24): the full presentation model, as Word's save writes it; the 75 allow-listed
      layouts by default, any layout on the caller's word.
    - `DiagramCache.write` in docx4j-core finds docx4j-chart-render's `DiagramCacheWriter` (ServiceLoader). Into the
      data part it writes the transitions the data lacks, a presentation point for each layout node instance (label,
      index and count by `StyleLabels`), and the `presOf` and `presParOf` connections. It names the layout's unnamed
      elements as Word does. It adds the cache as a `DiagramDrawingPart` named by `dsp:dataModelExt`.
    - `CreateDocxWithSmartArt` and `AddGloxToDocx` call it.
    - Word's round cr082-phase5 (152 jobs, 75 layouts bare and with docx4j's model, and the two glox files): every
      file opened silently; every cache within 1 pt of Word's re-save; Word's save of ours equal to its save of the
      bare file in every layout, geometry and paint.
    - The round found that laying a diagram out wrote empty attributes into its layout definition (JAXB's list
      getters), so that Word renamed it "#1". Fixed; cr082-phase5b confirmed it.
    - An engine defect fixed: an absent transition id read as "0", the doc's own id.
    - Open: the presentation points' index and count where Word counts otherwise (no change in Word's drawing);
      adjustments of 2D connector arrows; an empty placeholder's text body; the XSLT route on a real input.
    - Then Organization Chart's text a point over Word's (Jason: "fix the org chart text size"; phase 5 findings
      §8). Word's rounds cr082-orgfit, cr082-orgspace and cr082-orgprec show that Word kerns a diagram's text by the
      font's legacy `kern` table, not GPOS. `KernTable` and `ChartFonts.withFontKernTables` now kern SmartArt's fit
      and drawing so, where the face's file has the table. Akasia has none, so it is unchanged.
      - With Word's Aptos: cr082-orgchart 135 of 150 sizes (was 119), Hierarchy List 116 of 116; 0 worse.
      - Left open: a knife-edge in Word's own width arithmetic (up to 0.008 pt), the gallery's "Node Two has".
    - Then charts kerned the same way (round cr082-kernsrc: Word kerns chart text by the table, WordArt and body text
      by GPOS, as docx4j already does), and Text Card's numbers (phase 5 findings §9): a transition's text a node
      presents is fitted and drawn. Then Radial List's children's text (§10): a node given only a secFontSz is
      fitted by it. The allow-list is 78 layouts. The survey's off Labeled Hierarchies are hand edits.
    - Then Labeled Hierarchy's hand edits (Jason: "do the Labeled Hierarchy hand edits round"; rounds cr082-lhedit
      to -lhedit4, phase 5 findings §11): a connector that states no bendPt bends halfway across the gap after
      both ends' moves. Labeled Hierarchy's moves are within 0.01 pt; one survey Horizontal Multi-Level Hierarchy
      is exact and three more nearer; 0 worse.
      Then a shape shrunk in height (rounds cr082-lhedit3 and -4; the rule found by a Fable subagent, then
      confirmed blind): Word measures it at its own height, centred on what it draws, and cuts the lin's fit by a
      second step. All four rounds 86 of 88 within 0.01 pt; 0 worse.
    - Then Basic Process's rule walk (Jason: "do a round covering leads 1 and 2", then "yes, go ahead with the
      Fable analysis and port"; round cr082-scaleaxes, phase 5 findings §12; the rule found by a Fable subagent).
      Where a node's text doesn't fit at its first font rule's 18 pt, Word makes the row's nodes taller by whole
      steps of 3/64 before the text shrinks. The row grows for the band of sizes that keep the line count, and
      takes one step where the box refuses more. pc 15 of 23 exact (was 5); 17 diagrams better, 0 worse. The
      walk with custScaleY below 1, mixed rows and §11's lead 1 are left open.
      Then the walk's open points (Jason: "do the rounds covering R1 to R5"; round cr082-rulewalk, phase 5 findings
      §13; the rule found by a Fable subagent). The size rule is a range of 32 steps from the node's size constraint
      to the rule's fact of its reference. With no hand scale across, Word takes the largest size up to 18 that a step
      holds, each node held to the box. The same search widens Vertical Process's nodes. The round's 91 diagrams go
      from 28 to 65 exact; 1 survey diagram better, 0 worse. Rows hand-scaled across stay fitted guesses.
      Then rows hand-scaled across (Jason: "do the rounds covering R6 to R9"; round cr082-rulewalk2, phase 5 findings
      §14; the rule found by a Fable subagent): Word runs that search on the unscaled geometry and fits the text in
      the drawn box, with two measured clauses. A first node scaled with short text grows the row past the box or
      fills it, and the lin's fit then steps 1023/1024. The round goes from 39 to 60 of 68 exact; gate 1 better,
      0 worse. Tall boxes with the text in a scaled node, and nodes scaled wider, are left open.
      Then the tall boxes (Jason: "can we prepare rounds R10 to R12 in parallel?"; round cr082-rulewalk3, phase 5
      findings §15; the rule found by a Fable subagent): the size is bounded by the node's height in the fill, and
      where it reaches 18 Word redoes the walk for what the drawn box holds. The 32nd step is taken. Every Basic
      Process diagram of Word's rounds is now exact in geometry but 8 with a node scaled wider; 35 better, 0 worse.
      The survey's two (custom-sized text) and nodes scaled wider are left open.
      Then the collapse's exception and nodes scaled wider (Jason: "R13/R14"; round cr082-rulewalk4, phase 5 findings
      §16; the rule found by a Fable subagent): the first walk's step is kept where the drawn box at it holds 18 times
      the hand scale along. A node scaled wider walks at its unscaled width, at 18 over its scale, and a row of them
      whose ungrown fit is 18 exactly is drawn at the unscaled height. The round goes from 34 to 42 of 42 exact; 12 better,
      0 worse. Word's font in a node scaled wider, a point below the fit, is not a wrap width or an allowance; left
      open with the 4 diagrams still off (all custScaleX 120 %).
      Then the collapse's band and the font in a node scaled wider (Jason: "do the rounds covering R15 and R16";
      round cr082-rulewalk5, phase 5 findings §17; analysis and port by one Fable subagent): the walk is redone for
      the drawn box read in the unscaled coordinates, which replaces §16's exception. A row scaled wider and
      shorter is drawn at the unscaled height at its step too, at 17 pt. Word's font in a node scaled wider steps
      where ours does, one size below (54 of 60 rows); not ported. The round goes from 37 to 42 of 46; 5 better,
      0 worse.
      Then rows scaled wider and shorter, the redo's knife edge and the font (Jason: "do the rounds covering R17 to
      R19"; round cr082-rulewalk6, phase 5 findings §18; one Fable subagent): such a row is drawn at the unscaled
      height where the drawn box holds more than the walk's box, its text a point below the drawn fit, and takes one
      step where it gains or where the drawn box holds more. Word never writes 18 pt in a node scaled wider; not
      ported. The round goes from 36 to 43 of 45, and every round of cr082-rulewalk2 to -5 is exact in geometry;
      13 better, 0 worse.
      Then the text of a hand-scaled row (Jason: "do the rounds covering R20 to R22"; round cr082-rulewalk7, phase 5
      findings §19; one Fable subagent): where the drawn box at the row's step holds more than the box before the
      hand scales, Word writes a point below the drawn fit, 19 where that would be 18; else the fit (188 of 189 rows).
      Geometry is unchanged in every set (the round 42 of 46, its 4 off at the redo's knife edge and a wrap); fonts
      113 mended, 0 broken (the round's from 15 to 40 of 46). The walk has reached diminishing returns for Basic
      Process; what is left is the text measure and other layouts.
      Then the text measure and Vertical Process (Jason: "let's do R23 to R25"; round cr082-rulewalk8, phase 5
      findings §20; one Fable subagent): a word's trailing punctuation (. , : ; ! ? )) hangs past the right margin
      in Word's wrap, the line centred with it; ported to TextBody (8 rows nearer, 0 changed elsewhere). Basic
      Process at custScaleX 2 and 3 and Vertical Process's rows scaled taller are §19's rule. Not ported: Vertical
      Process's node scaled wider alone (two below), and the size ceiling of short labels in hand-scaled rows (a
      proportion of the fit: 0.9 taller, 0.95 narrower; no mechanism read).
- **Phase 6, the gap report** (D9).
  - Every SmartArt in the probes, the gallery and a load-survey sample (through the portfolio) is rendered. Each one not
    drawn as its cache or as Word draws it is listed with its reason, for example: an algorithm not implemented, a
    3-D style drawn flat until CR-081's phase 5, a stale cache (D4), or a relationship that points nowhere.
  - **Gate:** no undrawn diagram among Word-saved files; the rest listed, with their counts, in the CR's record of the
    phase.
  - **Done 2026-11-25** (Jason: "start CR-082 phase 6"; `CR-082-notes/phase6-findings.md`; reviewed by a Fable 5.1
    subagent). Rendered: 554 Word-saved files (2,634 diagrams), the gallery (229), the load survey's phase 0 sample
    (413 documents, 668 diagrams), core-tests' fixtures; each also through `toPDF`. Found and fixed, on Jason's
    decisions ("draw both", "fix guards in phase 6"): a diagram in a locked canvas (`lc:lockedCanvas`; one in Word's
    saves, the gate's one miss) was not drawn, and lost the whole PDF by the visitor route: a locked canvas is now drawn
    as a group, scaled from its own size as Word scales it, its text, pictures and diagram drawn; a diagram that is a
    group's or a canvas's child is drawn from its cache (`SmartArt.diagrams`); a cacheless diagram with no node is drawn
    as nothing, as Word does, not reported; an empty `v:textbox` no longer loses the document. **Gate met:** all 2,634
    of Word's diagrams drawn as Word draws them. Listed: 66 survey diagrams on layouts the engine doesn't reproduce
    (no_engine, 31 layouts), 1 stale cache drawn as it is, effects not drawn (shape text 16, 3-D text 2, vertical 1),
    D11's turned text (38 diagrams). `toPDF` failures not for diagrams (table span, FOP's LMiter, a footnote in an
    inline, two null parts; 9 files) go to CR-089.
- **Phase 7, CHANGELOG** (with the `DiagramDrawingPart` API note), Getting Started, the register's lead closed.
  - **Done 2026-11-27** (Jason: "do phase 7, you may edit the Getting Started .docx with changes tracked").
    - CHANGELOG 17.3.7:
      - PDF output: SmartArt drawn from its cache; a cacheless diagram laid out on the 99 listed layouts (7 only
        unedited), or its text as a list, reported; a locked canvas drawn.
      - HTML output: SmartArt drawn.
      - A SmartArt section: `DiagramCache.write`.
      - The `DiagramDrawingPart` API note was already there (phase 0).
    - Getting Started (`docs/Docx4j_GettingStarted.docx`), as tracked changes by "Claude Opus 5.5" in Jason's working copy,
      left uncommitted with his own edits for his review:
      - HTML output: "It can't handle ... SmartArt" deleted, SmartArt drawn added;
      - PDF output: "Not yet drawn: SmartArt" taken out of an earlier session's still-pending insertion, and a SmartArt
        paragraph added after Shapes;
      - the SmartArt chapter: docx4j draws it, and `DiagramCache.write` gives a diagram it makes Word's drawing.
      The md, html and pdf are derived at release (etc/GenGettingStartedDocs.java).
    - The register's lead "A SmartArt (dgm) inline drawing is not drawn" (Enterprise `open-leads.md`, p40) closed.
- **Phase 8, more layouts laid out** (added 2026-11-25 from phase 6's appendix, `CR-082-notes/phase6-layouts.md`;
  Jason: "let's take it forward"). Of the 100 layouts not on the allow-list, none is refused: each is laid out, short
  of the list's measure. In order of what each wins:
  - a shape of no extent kept (a horizontal rule Word caches as a `line` of height 0; a connector of no length): Tab
    List, Lined List, Title Picture Lineup, Circular Picture Callout, Radial Cluster, Sub-Step Process;
  - the dots' missing shapes (Numbered Dots and Small Dots, horizontal and vertical), and Repeating Bending Process's
    and Vertical Equation's connectors;
  - the text fits gone wrong where the geometry is exact (Basic Pyramid, Picture Organization Chart, Bubble Picture
    List) or near (Bullet Timeline and its inverted twin);
  - the allow-list's rule per diagram: a layout exact on unedited instances laid out for a diagram with no hand edits
    (Basic Process, Vertical Process, Basic Cycle, the Labeled Hierarchies);
  - the `conn` algorithm's arcs and circular arrows in a cycle (most of the cycle layouts).
  - **Gate:** each layout added as phase 4's list adds one (the gallery and Word's rounds within 1 pt in every box and
    text size), the survey scored, the 15-set gate unmoved elsewhere, core-tests.
  - **First step done 2026-11-25** (`CR-082-notes/phase8-findings.md`; Fable-reviewed): a line of no height kept, an
    empty hidden text box kept where the layout states no bullets, a connector's ends found within its items and its
    text at the size of the visible shape of its point. Gallery 92 to 100 exact, 117 to 127 within 1 pt; the other 14
    sets unchanged; the list 78 to 83 (Basic Target, Tab List, Alternating Circle Process, Small Dots Vertical,
    Numbered Dots Horizontal). Next: the text fits (cause 4), the hand-edit rule per diagram, the cycles' connectors.
  - **Second step done 2026-11-25** (the text fits, findings §7; Fable-reviewed): a whole fill stated in time for a
    sibling's reference, the pyra algorithm's slopes and turns, an ancestor's margin over the node's own, the tx
    algorithm's line spacing, a size at a factor of another's (both ways), a secondary-sized node's floor, a node placed
    from a sibling following its hand edits. Gallery within 1 pt with every size exact 114 to 119, the survey 83 to 84,
    Word's pyramid probes exact, no instance worse; Inverted Pyramid (listed) no longer drawn upside down. The list 83 to
    87 (Basic Pyramid, Picture Organization Chart, Numbered Dots Vertical, Small Dots Horizontal). Open: Bubble Picture
    List and Bullet Timeline, fits for a Word round. Next: the hand-edit rule per diagram, the cycles' connectors.
  - **Third step done 2026-11-26** (Word's round cr082-fit8, 67 diagrams, findings §8; analysed and ported by a Fable
    subagent): an empty placeholder measured by its prompt and cached empty, a presented transition a paragraph of its
    own (Bubble Picture List's empty bullets), the data paragraph's defRPr cached and measured (the gallery's bold
    titles), a lin's composite child squeezing its overflow back along that axis (Bullet Timeline's geometry). The
    second step's rules confirmed in Word (U1, U5). The round 40 to 62 of 67 exact; gallery 100 to 101 exact, 127 to
    128 within 1 pt; no instance worse in any set. The list 87 to 89 (Bubble Picture List, Bullet Timeline). Open:
    Bullet Timeline Inverted's content above its divider (Word's factor not read), the all-placeholder body's own size.
    Next: the hand-edit rule per diagram, the cycles' connectors.
  - **Fourth step done 2026-11-26** (the hand-edit rule per diagram, findings §9; Jason's word decided the form): a
    second tier of the list, a layout whose every unedited instance passes laid out only for a diagram with no `cust*`
    attribute on any point's prSet; one with a hand edit drawn as its text, as before. The tier: Basic Process, Vertical
    Process, Basic Cycle. The Labeled Hierarchies are not in it (their misses are unedited). The survey: 2 more diagrams
    laid out (exact and 0.9 pt), the 5 hand-edited ones a list as before. Next: the cycles' connectors.
  - **Fifth step done 2026-11-26** (the connectors in a cycle, findings §10; analysed and ported by a Fable subagent):
    a spacer takes a ring position of its own, the ring's radius from a spacer and its neighbour slid apart, a literal
    sibSp over the item's stated width, a curved connector an arc of the circle its diam states through its two ends
    (pads along the arc, radial ends where the ring crosses the boxes), the circularArrow's box and adjustments, a 1D
    arc a custGeom arcTo, the ends found by name under the source's point. Gallery 101 to 103 exact, 128 to 138 within
    1 pt; survey 94 to 97; no instance worse in any set. The list 89 to 95 (Text, Continuous, Block, Nondirectional and
    Segmented Cycle; Vertical Equation). Open: the ring at other counts and reversed (Word's round cr082-cyc, built),
    Gear's site rects, Multidirectional Cycle, Alternating Flow; whether layouts with no hand-edited instance measured
    take the second tier (the survey's 4 hand-edited cycles on the six are off).
  - **Sixth step done 2026-11-26** (Word's round cr082-cyc, 50 diagrams, findings §11; Fable-ported): with spacers the
    first two pairs set the ring; a plain ring of box-shaped nodes sibSp apart by the slide rule; a head at the begin
    runs the arc the other way, coincident ends a box apart; a hidden sp with text is no shape (Gear's sites). The round
    29 to 37 of 50 within 1 pt, gallery 138 to 140, no instance worse. The round a criterion now: the list 95 to 94
    (Tabbed Arc on; Continuous Cycle and Block Cycle off, at counts Word lays out otherwise). Open: Block Cycle of 8,
    Continuous of 2 and 4, Gear of 3 (U20-U24), Multidirectional Cycle, Alternating Flow.
  - **Seventh step done 2026-11-26** (Word's round cr082-edit, 151 hand-edited and unedited diagrams on the 20 listed
    layouts the survey's hand-edited diagrams use, findings §12; Jason: "Measure instead of assuming"). The round a
    criterion: 14 of the 20 move to the second tier (laid out only unedited), 6 stay; the first tier 94 to 80, the
    second 3 to 17. The survey: 11 hand-edited diagrams drawn off are lists now (13 within 1 pt with them). No engine
    change. Open: porting the hand scales and moves on those 14.
  - **Eighth step done 2026-11-26** (the hand edits on the second tier's 14, findings §13; Jason: "Port the hand edits
    on the 14"; analysed and ported by a Fable subagent): sizes an ancestor states shrink with a run's fit; a child's
    hand-scaled parts take its slot, a hand-scaled thickness held to the frame; moves held by the diagram's frame, never
    pulled back in by it; a constraint reads a placed node's size before its hand scale; a ring's drawing keeps its
    centre; a root composite centres what its children draw; a snake cell's slot grows to its scaled parts; a folded text
    carrier follows its shape's hand scale; a shape with custom node text isn't fitted. The round cr082-edit 120 to 142
    of 151 within 1 pt, survey 97 to 100; no listed layout worse in any set. The list's first tier 80 to 89 (Framed Text
    Picture, Opposing Ideas, Upward Arrow, Process List, Grouped List, Segmented Process, Staggered Process, Basic and
    Linear Venn), the second 17 to 8. Open: the ring's radius-and-increment scales (Radial and Text Cycle), Segmented
    Cycle's wedge, Vertical Box and Bullet Lists' text (U25-U32).
  - **Ninth step done 2026-11-26** (Word's round cr082-open, 92 diagrams on the eighth step's open questions, findings
    §14; Jason: "let's try to settle those open questions U25–U32 in §13 with Word rounds"; Fable-ported). Settled and
    ported: a ring's increment scale turns a node by a share of the step between nodes (U25); content past a box counts
    in full where the composite child aligns nothing (U26); Segmented Cycle's wedge scaled about its centre and moved
    by its own size (U27, its arrow swap open); a custom shape's other paragraphs at 36 pt (U28); a text scaled past
    the frame takes the font search to its floor, a row scaled along the column grows (U30, in part); a part scaled
    across a run grows its band (U31); a reversed snake's short line hugs the far end (U32). The round 45 to 75 of 92
    within 1 pt, cr082-edit 142 to 147; nothing worse in 19 sets. The list unchanged (89 + 8). Open: U33-U37 (a ring's
    arcs beside a radius-scaled node, the wedge swap, Vertical Box List's 12 pt text, the search's size on a scaled
    row).
  - **Tenth step done 2026-11-26** (Word's round cr082-open2, 56 diagrams on the ninth step's open questions U33-U37,
    findings §15; Jason: "do the next round"; Fable-ported). Ported: a Radial Cycle spoke moved by its radius scale
    takes its two arcs with it, each the ring's circle through its two spokes (U33); a Text Cycle arrow's end moves
    with its node (closer, not yet within 1 pt); custom text takes no part in the font search (U36, in part). Measured,
    not ported: Segmented Cycle's arrow swap is per wedge (U34), Vertical Box List's child text growth (U35). The round
    25 to 34 of 56 within 1 pt, cr082-open 75 to 80, survey 101 to 103; nothing worse in 20 sets. The list: Radial
    Cycle back in the first tier (90 + 7). Open: U37-U42 (Text Cycle's arrow ends, the swap threshold, the child text's
    insets, a custom row's height, Cycle Matrix unedited).
  - **Eleventh step done 2026-11-26** (Word's round cr082-open3, 52 diagrams on the tenth step's open questions U37-U42,
    findings §16; Jason: "do another round on U37–U42"; Fable-ported). Ported: a composite child placed by its r or b
    alone moves by rOff / bOff (Cycle Matrix's quadrants, 4 pt off unedited: U42); a composite child aligning nothing
    counts by its content at any depth (U37, in part); a hand scale on a row its custom text grew scales the grown row
    (U41, in part). Measured, not ported: Text Cycle's arrow ends (U44), Segmented Cycle's swap threshold per arrow
    (U45), the height Word gives custom text (U46). The round 15 to 27 of 52 within 1 pt, cr082-open2 34 to 41, gallery
    140 to 141, survey 103 to 108; nothing worse in 21 sets. The list: Cycle Matrix in the second tier (90 + 8). Open:
    U43-U47 (a nested composite grown past the frame, the three above, the survey Radial Cycle's hold at the frame).
  - **Twelfth step done 2026-11-26** (Word's round cr082-open4, 88 diagrams on the eleventh step's open questions U43-U47,
    findings §17; Jason: "round on U43–U47"; Fable-ported). Ported: the root counts a nested composite by its box and
    its content as it will stand (Phased Process); a part that isn't hand-scaled, carried past the frame's top or bottom
    by a nested composite's centring, lays the diagram out again in a frame smaller by h / (h + the overshoot), centred
    (Cycle Matrix; only under a root with an ar parameter and no connectors: which of Cycle Matrix's and Titled
    Matrix's differences decides is U48). Measured, not ported: Text Cycle's arrow ends (U49), the swap threshold
    bracketed at 2-7 nodes (U50, its 1 % probes listed); a custom child keeps its unedited row (U51 asks the height
    again); the frame holds Radial Cycle's spoke in every case probed (U52). The round 57 to 63 of 88 within 1 pt,
    cr082-open3 27 to 29; nothing worse in 22 sets. The list: Cycle Matrix to the first tier (91 + 7).
  - **Thirteenth step done 2026-11-26** (Word's round cr082-open5, 80 diagrams on the twelfth step's open questions
    U48-U52, with two layout definitions of ours to cross U48's candidates, findings §18; Jason: "a round on U48–U52";
    Fable-ported). Ported: a ring's curved connector meets a moved item where the item's own ring crosses its box; a
    ring's undrawn spacers bound its drawing; the frame holds a radial move but never pulls an item back in (the
    survey's Radial Cycle, U52 closed); the second layout's trigger is a nested composite with an ar whose content
    stands past the frame before it centres it (not the root's ar; never sideways); custom rows overflowing at the
    font floor shrink to the frame (U51 in part). Measured, not ported: the swap thresholds to the percent (U54). The
    round 44 to 60 of 80 within 1 pt; open4 63 to 74, open3 29 to 39, open2 41 to 50, open 80 to 84, edit 147 to 148,
    survey 108 to 109; nothing worse in 23 sets. The list: Text Cycle to the first tier; Vertical Bullet List kept in
    the second (Jason: "keep it in the second tier so unedited diagrams on it are still laid out"; an unedited
    three-parent 48-word deck 1.1 pt off at HEAD as after, an exception under U55): 92 + 6. Open: U53-U55.
  - **Phase 8 closed 2026-11-26** at its thirteenth step (CR-090 D1, Jason: "D1-D5 as recommended"): U53 to U55 stay
    open in `phase8-findings.md` §18 for a later round; the 78 layouts still off the list go to CR-090.

## 7. Risks

- **A stale cache.** A file edited by a program that changes the data part but not the drawing draws the old diagram.
  Word draws the new one. The file doesn't say whether its cache is current, but a cheap check finds most stale ones
  (D4).
- **DrawingML text layout is not Word's paragraph layout.** Word lays SmartArt text out with the DrawingML text engine
  (the one PowerPoint uses), whose line breaking and autofit differ from Word's paragraphs. Chart-render's `TextWrap`
  was measured against chart text, which is the same engine. Phase 2's tolerance comes from Word against itself.
- **Fonts**: the text is drawn as SVG text through Batik. Where FOP can't resolve the font, Batik draws outlines
  (searchable text lost); this is the same behaviour `BatikMetafileSvgProvider` documents for metafiles.
- **The layout engine is large, partial in its source, and Word's is undocumented beyond §21.4.** The engine is about
  240 KB of TypeScript and trusted by its own project only for an allow-list. Reproducing the project's results needs
  its legacy interpreter and heuristic too, and its text fitting depends on font metrics, as Word's does. Phase 4
  measures before it ports. Word's caches are an exact oracle shape by shape, so how
  far the port is from Word is measured, not guessed. Layouts it can't reach are listed (phase 6), not hidden.

## 8. Decisions (owner: Jason; recommendations)

- **D1. The cache where there is one, the layout engine where there isn't** (phase 4), and the data model's text as
  a list only as a last resort. The list holds the `node` and `asst` points, indented by depth in the diagram's box, as
  office-open-xml-viewer and rust-office do. It is used for a layout or algorithm the engine can't yet run, and it is
  always reported (D9). Recommendation: yes. A SmartArt that docx4j can't output is a gap (Jason, 2026-11-09), and the
  earlier draft left the layout engine to a later CR.
  **Decided 2026-11-16: as recommended** (Jason 2026-11-16: "CR-082 As recommended: D1, D3, D4, D5, D7, D8, D9, D10 / D6: draft a separate CR").
  Until phase 4, the list is the only drawing a diagram with no cache gets: phase 1 reserves its extent and reports it,
  phase 2 draws the list (Jason, 2026-11-16, asked which phase builds it: "Box in 1, list in 2").
- **D2. `DiagramDrawingPart` typed `CTDrawing`.** It changes a public class's generic type. The typed getter throws
  today, so no caller can be using it successfully. Recommendation: yes, in phase 0, with a CHANGELOG API note.
  **Decided 2026-11-16 by Jason: "CR-082 phase 0 D2 and D11 as recommended".**
- **D3. SmartArt text as SVG text** (chart-render's `TextWrap` and `TextStyle`), not FO. It is DrawingML text, as a
  chart's is; SVG turns it at any angle, and FO only by 90 degrees. Recommendation: yes. Phase 0: the angle is the
  cache's own, `rot` plus `txXfrm rot` (§2).
  **Decided 2026-11-16: as recommended** (Jason 2026-11-16: "CR-082 As recommended: D1, D3, D4, D5, D7, D8, D9, D10 / D6: draft a separate CR").
- **D4. A stale cache is drawn as it is, and reported when a check finds it stale.** The check:
  - compares the data part's `dgm:pt` model ids, and their text, with the drawing's `dsp:sp` `modelId`s and `a:t`
    text;
  - a mismatch reports `render.smartart.stale_cache`.

  Where the layout engine reproduces that layout (phase 4), a stale cache is laid out afresh instead, as Word does at
  open. Optionally, `docx4j.convert.out.smartart.cache=ignore` reserves the extent and draws nothing, for callers who
  want that. Recommendation: draw it and report it, with the property, off by default.
  **Decided 2026-11-16: as recommended** (Jason 2026-11-16: "CR-082 As recommended: D1, D3, D4, D5, D7, D8, D9, D10 / D6: draft a separate CR").
- **D5. Where the code lives**: with CR-080's drawing (docx4j-chart-render). Recommendation: yes.
  **Decided 2026-11-16: as recommended** (Jason 2026-11-16: "CR-082 As recommended: D1, D3, D4, D5, D7, D8, D9, D10 / D6: draft a separate CR").
- **D6. pptx**: pptx4j's SVG export could draw `p:graphicFrame` SmartArt from the same cache. Recommendation: not in
  this CR. Note it in §10.
  **Decided 2026-11-16: a separate CR** (Jason 2026-11-16: "CR-082 As recommended: D1, D3, D4, D5, D7, D8, D9, D10 / D6: draft a separate CR"): CR-087, pptx SmartArt drawn by pptx4j's SVG export from the same cache.
- **D7. The text model** keeps reading SmartArt's text from the data part (CR-046/CR-050), as Word's text does, not
  from the cache. Recommendation: yes, unchanged.
  **Decided 2026-11-16: as recommended** (Jason 2026-11-16: "CR-082 As recommended: D1, D3, D4, D5, D7, D8, D9, D10 / D6: draft a separate CR").
- **D8. The layout engine: measure ChristopherVR/ooxml's three paths against Word's caches, then port what reproduces
  Word** (Apache-2.0, TypeScript). It is the most complete found (§3), but its own project trusts its general engine
  only for an allow-list of layouts, so the port's scope is decided from phase 4's measurement, not assumed. Its `NOTICE` is reproduced in `legals/NOTICE`, as Apache-2.0 §4(d) requires, and each ported file names
  its source and commit. Its built-in layout library is not ported: that is PowerPoint's own `dgm:layoutDef` content,
  and a reader needs none because every file carries its own layout part. aurochs (MIT) is a cross-check, and
  LibreOffice (MPL-2.0) a black-box oracle only (CR-080 D11). Recommendation: yes, the measurement first, behind its go/no-go.
  **Decided 2026-11-16: as recommended** (Jason 2026-11-16: "CR-082 As recommended: D1, D3, D4, D5, D7, D8, D9, D10 / D6: draft a separate CR").
- **D9. Gaps are reported, not silent.** Each drawing not drawn as Word draws it is reported through the log, with a
  stable code (`render.smartart.no_engine`, `render.smartart.flat_3d`, `render.smartart.stale_cache` and so on), once
  per diagram, through CR-080 D9's two mechanisms: the message writer and the gate's event lines. A caller and phase
  6's gate can count them. The same mechanism serves CR-083's WordArt and CR-081's 3-D. Recommendation: yes.
  **Decided 2026-11-16: as recommended** (Jason 2026-11-16: "CR-082 As recommended: D1, D3, D4, D5, D7, D8, D9, D10 / D6: draft a separate CR").
- **D10. A cache for SmartArt docx4j creates** (phase 5). Recommendation: yes. It costs little once the engine exists,
  and it makes docx4j's SmartArt readable by consumers that only replay caches.
  **Decided 2026-11-16: as recommended** (Jason 2026-11-16: "CR-082 As recommended: D1, D3, D4, D5, D7, D8, D9, D10 / D6: draft a separate CR").
- **D11. Text at an angle that isn't a right angle** (added from phase 0). **Decided 2026-11-16 by Jason, as
  recommended: (a).**
  - Word draws such text as filled outlines with no text layer, visible or invisible: 15 text shapes over 5 gallery
    layouts, and every custAng in sa20 that isn't a right angle. Its WordArt, by contrast, keeps invisible text
    under its outlines (CR-083 D2).
  - The options:
    - (a) SVG text turned to the angle: searchable and selectable, where Word's isn't. The glyphs are the same, so
      the drawing doesn't differ. A known departure, listed in phase 6's report;
    - (b) outlines with no text, as Word does, through CR-083's glyph outlines;
    - (c) outlines over invisible text, as CR-083 does for WordArt.
  - Recommendation: (a). It is the simplest, it keeps the text a reader can search, and it changes no pixel.

## 9. Out of scope

Editing a diagram's data through an API, or regenerating the cache of a file whose cache exists (D4); pptx and xlsx
output (D6). SmartArt with 3-D styles is drawn flat until CR-081's phase 5 draws 3-D, and is reported as a gap
meanwhile (D9).

## 10. Hand-offs

- The portfolio: the registry entry (depends on CR-080.1 and CR-080.2; phase 3 on CR-080.3 and CR-080.5 for HTML; the
  3-D styles on CR-081.5); the register lead
  ("A SmartArt (dgm) inline drawing is not drawn") to point at this CR.
- `legals/NOTICE`: ChristopherVR/ooxml's `NOTICE` text, for Jason's review before the first ported file is
  committed (D8).
- docx4j-generated-objects-ts and the Python port: the `DiagramDrawingPart` typing (D2), as a note, if they mirror the
  part classes.
- pptx4j (D6): a CR of its own, CR-087 (Jason, 2026-11-16).
- HTML's SVG text, charts' and diagrams' together (Jason, 2026-11-18: "make it a follow-up for charts and
  diagrams"): the text names only the physical face docx4j's font mapping chose for the PDF, with no document face
  or generic family after it, and is split at kerning pairs placed at that face's advances, so a browser without
  the face draws its default serif with gaps (phase 3 findings §5). Not this CR's.

## 11. Effort (rough)

Phase 0 two days; phase 1 two days with the gate; phase 2 two days; phase 3 two days. Phase 4: the measurement about a
week, and the port estimated from it, behind its go/no-go (the earlier guess of three to four weeks is not safe).
Phase 5 two days; phase 6 two days; phase 7 half a day. About two and a half weeks before phase 4's port, after
CR-080's phases 1 and 2. Phases 0 to 3 are a usable first release: every SmartArt Word saved is drawn, and every
other one shows its text as a list and is reported.

## 12. Specifications

Editions read (2026-11-09):
- ECMA-376 5th edition, aligned with ISO/IEC 29500:2016: Part 1 (December 2016), Part 2 (December 2021), Part 3
  (December 2015) and Part 4 (December 2016). Local copies: `~/git/safe-docx/spec-compliance/ecma-376/source-artifacts/`,
  with their `SHA256SUMS`.
- [MS-ODRAWXML] 35.0 (2026-10-06) and [MS-OI29500] 25.0 (2026-08-18), read on learn.microsoft.com (`office_standards`)
  on 2026-11-09.
- [MS-DOCX] 23.0 (2026-08-18), local copy `~/Downloads/[MS-DOCX]-260818.docx`.
- Not used: [MS-ODRAW], the binary OfficeArt format of .doc and .ppt, which docx doesn't carry.

**ISO/IEC 29500-2 (ECMA-376 Part 2).** §6.5 relationships, §6.5.4.2 a part's relationships part (the locate step).

**ISO/IEC 29500-1 (ECMA-376 Part 1)**
- **The parts** (§14.2): §14.2.3 Diagram Colors, §14.2.4 Diagram Data, §14.2.5 Diagram Layout Definition, §14.2.6
  Diagram Style; §11.3.10 Main Document.
- **Diagrams** (§21.4): §21.4.2.22 `relIds`, §21.4.2.10 `dataModel`, §21.4.3.6 `ptLst`, §21.4.3.5 `pt`, §21.4.3.8 `t`,
  §21.4.3.3 `cxnLst`, §21.4.3.2 `cxn`, §21.4.3.4 `prSet`, §21.4.3.7 `spPr`.
- **Layout definitions** (D1's follow-up): §21.4.2.16 `layoutDef`, §21.4.2.3 `alg`, §21.4.7.1 `ST_AlgorithmType`.
- **DrawingML text** (§21.1.2): §20.1.2.2.40 `txBody`, §21.1.2.1.1 `bodyPr`, §21.1.2.1.3 `normAutofit`,
  §21.1.2.4.12 `lstStyle`, §21.1.2.2.6 `p`, §21.1.2.2.7 `pPr`, §21.1.2.2.5 `lnSpc`, §21.1.2.2.10 `spcBef`,
  §21.1.2.3.8 `r`, §21.1.2.3.9 `rPr`, §21.1.2.3.7 `latin`.
- **Shapes**: as CR-080 §12.

**[MS-ODRAWXML]**
- **§2.1.3 Diagram Layout**, the drawing cache's part. Its content type is
  `application/vnd.ms-office.drawingml.diagramDrawing+xml`, its relationship type is
  `http://schemas.microsoft.com/office/2007/relationships/diagramDrawing`, and its root is `dsp:drawing`. It is "the last
  successful layout of a diagram". For WordprocessingML it MUST be the target of a relationship from the **Main
  Document** part (§11.3.10); no header, footer or notes part is listed. See §5's locate step.
- **§1.3.4 Diagrams:** the cache is referenced from the data model's `dsp:dataModelExt`. Its `minVer` names the
  minimum application version that can run the layout, and an application that can't run it shows the saved
  layout, which is what this CR does.
- §2.10 (`drawing/2008/diagram`): §2.10.1.2 `drawing`, §2.10.3.2 `CT_Drawing`, §2.10.1.1 `dataModelExt`,
  §2.10.3.1 `CT_DataModelExtBlock`, schema §5.6;
- §1.3.4, §2.2.4 and §3.4, Diagrams, with §2.2.4.1 and §3.4.1, Diagram Layout;
- §2.9 (`drawing/2010/diagram`);
- §2.28 and §2.32 (the 2016 diagram extensions, among them §2.28.3.1 `CT_DiagramAutoBullet` and §2.28.3.2
  `CT_NumberDiagramInfo`, which bear on bullets and numbering in phase 2's text).

**[MS-OI29500]: Office's notes on these sections**
- **2.1.1379 (§21.1.2.1.1 `bodyPr`):**
  - an attribute not given is inherited, in the order the theme's `txDef`, `lnDef`, `spDef`, then `bodyPr`'s
    default;
  - `anchorCtr`, `forceAA`, `fromWordArt` and `rtlCol` default to false;
  - Word doesn't evaluate `rot` for text rotation in builds before 15609.10000 (Windows).
- **2.1.1381 (§21.1.2.1.3 `normAutofit`):** Word and Excel don't treat an omitted `normAutofit` as no autofit, as the
  standard says. They decide from a hierarchy of text styles. Phase 2 applies the stored `fontScale` and
  `lnSpcReduction` and doesn't recompute.
- **2.1.1283 (§20.1.7.6 `xfrm`):** `flipH`, `flipV` and `rot` are ignored on a graphic frame, the SmartArt's frame
  included.
- **2.1.1217 (§20.1.2.2.37 `style`):** a shape's `spPr` and `txBody` override its style's references (CR-080 §12).
