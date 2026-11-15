# CR-087: pptx SmartArt drawn by pptx4j - a slide's `p:graphicFrame` diagram from its drawing cache, through CR-082's drawing, and the slide's own shapes first
Copyright 2026, Plutext Pty Ltd. / This file is part of docx4j.

Status: PROPOSED 2026-11-16, drafted on Jason's word (CR-082 D6, decided 2026-11-16: "D6: draft a separate CR").
All decisions open, each with a recommendation. Read against docx4j d7c517299 (VERSION_17_3_7), CR-082 as decided
2026-11-16 (D1 to D11; phase 0 done, 066d8b562), the PowerPoint gallery on the VM share (§4) and the specifications
in §12. Nothing is built. CR-082's phases 1 to 3, whose code this CR reuses, are not built either, so §5 is designed
against CR-082 §5 and §6 as written, and is re-read when they land.

Owner: Jason Harrop. Drafted with Claude Fable 5.1.

## 0. Summary

A SmartArt on a slide comes out of pptx4j's SVG-in-HTML export as a red line of text, "NOT IMPLEMENTED: support for
graphicFrame". The diagram's drawing cache (`dsp:drawing`) sits in the pptx exactly as in a docx, named from the slide
by the same `dsp:dataModelExt relId` (§2), so once CR-082 draws a docx's cache, the same code can draw a slide's.

The honest finding is that pptx4j's export draws almost nothing today (§1): a `p:sp` is its text in a positioned box
with no geometry, fill or line; a connector is a grey line; a group is the red line; the slide has no background and
no size. Only pictures and, since 17.3.3, charts are drawn. SmartArt drawn alone would be the one painted thing on an
otherwise blank slide. So the CR puts the question first (D1): SmartArt only (a), the slide's own shapes first through
CR-080's `ShapeRenderer`, then SmartArt (b), or defer (c). The recommendation is (b), built when pptx output is a
priority (D2), and nothing before CR-082's phase 2 but phase 0's measurement.

There is no pptx corpus and no pptx survey (§4): the reach is unmeasured. The oracle is PowerPoint's own caches in the
gallery, exact shape by shape, and PowerPoint's PDFs of a few probes, which cost Jason's time because the bridge drives
Word only (D9).

## 1. What docx4j does today (read from the code at d7c517299)

### 1.1 pptx4j's slide output: SVG-in-HTML

pptx4j is `org.pptx4j` inside docx4j-core. Its one renderer is `SvgExporter`
(`docx4j-core/src/main/java/org/pptx4j/convert/out/svginhtml/SvgExporter.java`, 693 lines) with
`pptx2svginhtml.xslt` (`docx4j-core/src/main/resources/org/pptx4j/convert/out/svginhtml/`, 247 lines),
`PictureExporter` and `SvgConversionContext`. There is no PDF, PNG or FO output for pptx, and no `Docx4J`-style facade:
callers use `SvgExporter.svg(PresentationMLPackage, SlidePart)` (`SvgExporter.java:103`, `:116`).

- **How a slide is drawn.** `SlidePart.getResolvedLayout()` (`SlidePart.java:102`) merges the slide's shape tree with
  its layout's and master's placeholders (`ResolvedLayout.resolveSlideLayout`, `ResolvedLayout.java:141`;
  `createEffectiveShapeTree`, `:193`) and keeps the slide's relationships (`:134`, set `:150`). The exporter marshals
  that `p:spTree` to DOM (`SvgExporter.java:150-153`) and runs the XSLT over it (`:163`). The output is an XHTML page
  (`pptx2svginhtml.xslt:70-89`; its title is "Slide output proof of concept", `:74`) of absolutely positioned `div`s,
  in CSS pixels at 96 dpi (EMU * 96 / 914400, `:141-144`). The page has no slide size and no background:
  `ResolvedLayout.getBg()` exists (`ResolvedLayout.java:72`) and nothing reads it; the chart gate adds an `@page` of
  `p:sldSz` by hand (`docx4j-layout-fidelity/.../ChartOutputs.java:72-75`).
- **`p:sp`**: its `p:txBody` only (`pptx2svginhtml.xslt:119-121`). The text body is a `div` at the shape's `a:xfrm`
  (`:160`) holding HTML paragraphs (`a:p`, `:190-207`; `a:r`, `:209-215`), styled through `TextStyles.getWmlPPr` and
  `getWmlRPr` (`TextStyles.java:158`, `:379`), which map DrawingML text properties to WordprocessingML ones for
  `HtmlCssHelper`. No geometry, fill, line, turn or flip is read. `SvgExporter.createBlockForP` still has two
  `System.out.println` (`:196`, `:209`).
- **`p:cxnSp`**: one SVG `line` from the box's offset to its other corner, stroked `rgb(99,99,99)`
  (`SvgExporter.CxnSpToSVG`, `:589-638`; the colour `:630`), through `org.plutext.jaxb.svg11` (`:78`). The line's own
  `a:ln` isn't read. `shapeToSVG` (`:472-508`) handles `p:cxnSp` and writes "** TODO" for anything else (`:494`).
- **`p:pic`**: an `img` in a positioned `div` (`PictureExporter.createHtmlImg`, `PictureExporter.java:60-111`), the
  picture through the conversion image handler at 9525 EMU a pixel (`:159`), cropping and the frame not read.
- **`p:graphicFrame` holding a chart**: a `div` at the frame's `p:xfrm`, holding the chart drawn as SVG by
  docx4j-chart-render where it is on the classpath, `role="img"` and the alt text otherwise (`SvgExporter.createChart`,
  `:519-556`; the XSLT branch `pptx2svginhtml.xslt:174-178`; CR-037 phase 3). `ChartRef.of(host, frame)` takes the
  slide part as the host for the relationship (`:533-535`). This is the pattern a diagram's frame follows (D5).
- **Everything else** falls to the catch-all (`pptx2svginhtml.xslt:238-244`): a `div` reading "NOT IMPLEMENTED:
  support for <local-name>". That is a `p:graphicFrame` holding a diagram (`dgm:relIds`), a table or an OLE object,
  and every `p:grpSp` (no template matches it, so the group's shapes are not drawn at all).
- **`mc:AlternateContent`**: one branch, by `McSelection`'s rule (`:102-114`; CR-021 phase 3).
- **No `ShapeRenderer`.** CR-080's drawing is reached from docx4j-core through the `ShapeDrawer` service
  (`org.docx4j.model.shapes.ShapeDrawer`; `uses` in core's `module-info.java:231`), whose `draw` takes a `wps:wsp`,
  `wpg:wgp` or `wpc:wpc` and nothing from PresentationML (`ShapeDrawer.java:50`). Its callers are the docx outputs:
  `HtmlShapes` (`org/docx4j/convert/out/html/HtmlShapes.java`), `FOShapes`, `XsltFOFunctions`, `WordXmlPictureE20`
  and `PictureEffects`. Nothing under `org/pptx4j` imports it. CR-080 §9 and CR-083 §9 both left pptx out
  ("pptx4j's SVG exporter could use the engine later", CR-080 `:890`).

### 1.2 Maintained and tested, as far as it goes

- **Tests that run the export** (all pass today): `SlideAlternateContentKeptTest.svgExportDrawsOneBranch`
  (`docx4j-core-tests/.../org/pptx4j/SlideAlternateContentKeptTest.java:113-124`: the shapes' text present, the
  Choice drawn once); `ChartBoxTest` (`:148-154`: the chart's frame `div` at the right pixels, no "support for
  graphicFrame"); `ChartExRendererTest` (`:264-268`); chart-render's `ChartImagesTest.pptxSvgInHtmlHoldsTheChartDrawnInItsFrame`
  (`docx4j-chart-render/src/test/.../ChartImagesTest.java:275-277`). All four are chart or mc tests that use the
  export as a vehicle. Nothing tests a shape's drawing, because there is none.
- **Sample**: `docx4j-samples-pptx4j/.../RenderAsSvgInHtml.java:46-67` prints each slide's page to stdout, in part
  order ("TODO - render slides in document order!", `:55`).
- **History**: the export was written in 2010 (the XSLT's browser notes, `pptx2svginhtml.xslt:50-61`) and touched
  since only by CR-021 phase 3 (the `mc` branch), CR-035 phase 0 and CR-037 phase 3 (the chart frame) and CR-039
  (`git log` of the two files). Getting Started names pptx4j as a sibling of docx4j (`Docx4j_GettingStarted.md:53`,
  `:65`) and says nothing of its output.

### 1.3 The diagram parts in a pptx

- The five diagram parts are made by content type, format-neutral (`ContentTypeManager.java:463-464` for the drawing
  part), so a pptx's `DiagramDataPart`, `DiagramLayoutPart`, `DiagramStylePart`, `DiagramColorsPart` and
  `DiagramDrawingPart` are the same classes as a docx's. `DiagramDrawingPart` is `JaxbDmlPart<CTDrawing>` since
  CR-082 phase 0 (`DiagramDrawingPart.java:59`; 066d8b562, D2). `org.docx4j.dml.diagram` and `diagram2008` are in
  pptx4j's `jcPML` (`org/pptx4j/jaxb/Context.java:63`).
- The locate step exists once, for the text model: `InspectWalk` follows `dsp:dataModelExt relId` as a relationship of
  the story part (`org/docx4j/model/text/InspectWalk.java:1632-1641`). CR-082 §5.2 writes it for the FO. There is no
  shared locator a slide can call (D4).
- `CreatePptxWithSmartArt` (`org/docx4j/openpackaging/parts/DrawingML/CreatePptxWithSmartArt.java:111-130`) writes a
  `p:graphicFrame` with `dgm:relIds` for the data, layout, style and colours parts and no drawing part, as its docx
  twin does (CR-082 §1): a pptx docx4j makes has no cache to draw (D7).
- **No pptx fixture holds a SmartArt**: none of the 81 pptx in the repository (30 under docx4j-core-tests and
  docx4j-samples-resources) has a `ppt/diagrams/` entry (checked 2026-11-16). CR-082's six SmartArt fixtures are docx.

## 2. What PowerPoint does (known; phase 0 measures the rest)

- **The cache is PowerPoint's and Word's layout alike.** CR-082 phase 0 moved the gallery's 229 PowerPoint caches into
  docx and had Word lay each out again: Word's cache equals PowerPoint's in every shape's geometry, offset, extent,
  rotation, text rectangle, text and run sizes (`CR-082-notes/phase0-findings.md` §3.2). So a slide's cache is an exact
  oracle for the diagram's shapes, and CR-082's measured rules (the text angle `rot + txXfrm rot`, phase 0 §3.3; no
  `normAutofit`, the fitted size in each run's `sz`, §2 and §3.6) hold for pptx without a second measurement.
- **Where the drawing is related from.** In each gallery pptx read (two, 2026-11-16, read-only with `python3 -I`), all
  five diagram relationships are the slide's own (`ppt/slides/_rels/slide1.xml.rels`: `diagramData`, `diagramLayout`,
  `diagramQuickStyle`, `diagramColors`, and `http://schemas.microsoft.com/office/2007/relationships/diagramDrawing`),
  the data part has no relationships part of its own, and `dsp:dataModelExt relId` names the slide's drawing
  relationship (`rId6` in both). The frame is `p:graphicFrame/p:xfrm` (off, ext) with `a:graphicData
  uri=".../drawingml/2006/diagram"` holding `dgm:relIds r:dm r:lo r:qs r:cs`. This is the docx shape of §5.2 of
  CR-082 with the slide as the host part. Phase 0 reads all 229 and [MS-ODRAWXML] §2.1.3's PresentationML sources.
- **Whether PowerPoint re-lays out at open**, as Word does (CR-082 phase 0 §3.1), is unmeasured. It decides nothing
  here: this CR draws the cache and reports a stale one (CR-082 D4) either way.
- **PowerPoint's PDF** of a diagram: the same DrawingML text engine as Word's SmartArt (CR-082 §7), the glyphs on the
  slide's theme fonts (the gallery's theme is Aptos and Aptos Display). Whether PowerPoint, like Word, draws text at an
  angle that isn't a right angle as outlines with no text layer is for phase 0's PDFs; it changes no pixel (CR-082
  D11).
- **The slide's own shapes** (phase 1): a `p:sp`'s `p:spPr` and `p:style` are the same `CTShapeProperties` and
  `CTShapeStyle` as a `wps:wsp`'s, and CR-080 measured their drawing against Word, whose DrawingML renderer is
  PowerPoint's. The PowerPoint PDFs of phase 0 are the check that no pptx-only rule exists (expected none, as
  CR-037 found PowerPoint's chart "another chart" drawn by the same rules).

## 3. Sources

### 3.1 In docx4j

| Piece | What it gives this CR | What this CR adds |
|---|---|---|
| `SvgExporter`, `pptx2svginhtml.xslt`, `SvgConversionContext` | The page, the resolved shape tree, the positioned `div` at a frame's `p:xfrm` (`createChart`, `:519-556`), the image handler, the slide's relationships (`ResolvedLayout.relationships`) | A `p:sp` branch that draws under the text; `p:grpSp` flattened; `p:cxnSp` through the renderer; the background and the slide size; a diagram branch beside the chart's |
| `ShapeRenderer` (docx4j-chart-render, `api/ShapeRenderer.java`) | `draw(CTShapeProperties, CTShapeStyle, ThemeColors, cx, cy, Pictures)` (`:221`, `:232`, `:243`), format-neutral; `Drawn.toSvg()` (`:144`), `getProblems()` (`:134`); `drawGroup` is `wpg`-typed (`:847`) | A group entry over PresentationML's `GroupShape` (or a neutral one over a list of `spPr` and `grpSpPr`), composing turns as CR-080 phase 3 measured |
| `ShapeDrawer` (core's service, `model/shapes/ShapeDrawer.java:41`) | Core reaches chart-render without depending on it; the HTML output's box-and-text pattern (`HtmlShapes.java:51-65`) | Two entries: a shape by its `spPr` and `style`, and a diagram by its `CTDrawing` (D3) |
| `ShapeText` (`model/shapes/ShapeText.java`) | The text rectangle, insets and anchor rule core and FO share (`:52`, `:64`, typed on `CTWordprocessingShape`) | The same over a `p:sp` (its `bodyPr` is the same DrawingML `CTTextBodyProperties`) |
| `ThemeColors.of(Part)` (`model/color/ThemeColors.java:189-196`) | A slide's theme and colour map, through its layout and master, with `clrMapOvr` (CR-034) | Nothing |
| CR-082 phases 1 to 3 (to be built) | The locate step, the cache flattened, each `dsp:sp` drawn with `ShapeRenderer` and CR-081's effects, `txXfrm` text as SVG text with `TextWrap` and `TextStyle`, the stale check (D4), `render.smartart.*` (D9) | The slide as the host part (D4); the frame's `div` as the place (D5). What is docx-specific in CR-082 stays there: the FO, `WordLayoutFixups`, the inline's and anchor's extent, wrapping, headers and footnotes |
| `CreateWithSmartArtAbstract`, `CreatePptxWithSmartArt` | docx4j's own SmartArt in a pptx | Nothing here: CR-082 phase 5's cache comes through the shared abstract class (D7) |

### 3.2 Not used

Apache POI's `XSLFDiagram` and its pptx renderer (CR-080 §3.1, CR-082 §3: not ported, Jason 2026-11-09);
pptx-renderer, pptx-typst, office-open-xml-viewer and rust-office (CR-082 §3: cross-checks at most; rust-office draws
docx and pptx SmartArt through one pipeline, which is this CR's shape too); LibreOffice as a black-box oracle only
(CR-080 D11): `soffice --convert-to pdf` of a probe pptx and the output compared, its source not read. The licences in
CR-082 §3 and §8 D8 govern; nothing is copied here.

## 4. Corpus facts (2026-11-16)

- **No pptx corpus and no pptx survey.** The load survey is docx only: `<sha256>.docx` under shard directories
  (memory `docx4j-load-survey-request.md:13`; the CR-082 scanner matches `[0-9a-f]{64}\.docx`,
  `~/fidelity-cc/owed/2026-11-15-cr082-phase0/cr082scan.py:403`; the 2026-11-12 run's README counts 3,242,806 "kept
  documents" and names no other format). The four fidelity corpora are docx. So how many pptx in the wild hold a
  SmartArt, and how many of those have no cache, isn't known. For docx it is 3,017 documents in 1,190,081 (0.25%),
  3.8% of them cacheless, all Word 2007's (CR-082 phase 0 §4). SmartArt is a PowerPoint feature first, so the pptx
  rate is expected higher; that is an expectation, not a count.
- **The gallery** (`~/vbShares/Office 2016/fidelity/cr082-gallery/pptx`, 229 pptx with `manifest.json` and
  `README.md`; ChristopherVR/ooxml a3a5072, Apache-2.0): one diagram a slide, `p:sldSz` 12192000 by 6858000, made by
  "Microsoft Office PowerPoint" 16.0, theme Aptos; the slide's `p:spTree` holds the `p:graphicFrame` and nothing else.
  Each file carries Microsoft's built-in `dgm:layoutDef`, so the gallery stays on the share and is never committed or
  copied into the repository (CR-082 phase 0 §2). What its caches hold is in CR-082 phase 0 §2: 1,878 `dsp:sp`, no
  `grpSp` or `cxnSp`, 95 `custGeom`, 68 `txXfrm` with `rot`, no `blipFill`, no `normAutofit`.
- **In the repository**: 81 pptx, none with a diagram (§1.3). `loadAndSave.pptx` (core-tests) has a chart slide and
  an a14 equation, and is what the four export tests use.

## 5. Approach

1. **The slide's shapes first** (D1 (b)), in docx4j-core's `org.pptx4j.convert.out.svginhtml`, a `SlideShapes` class
   beside `SvgExporter` as `HtmlShapes` is beside the HTML exporter:
   - `p:sp`: the shape drawn by the `ShapeDrawer` service from its `p:spPr` and `p:style`, `ThemeColors.of(slide)`,
     pictures from the slide's relationships, as the first child of the `div` the text already has; the text set in by
     `ShapeText`'s rule over the shape's `bodyPr` and geometry, as the HTML output does (CR-080 phase 5). Where
     docx4j-chart-render is absent the `div` and its text are written as today, nothing drawn under them (the HTML
     output's behaviour).
   - `p:grpSp`: flattened into one drawing in the group's frame, each child's box mapped through `a:chOff` and
     `a:chExt` and the group's turn and flips composed, as `ShapeRenderer.drawGroup` does for `wpg:wgp`; the children's
     text boxes over it.
   - `p:cxnSp`: through the renderer (its `a:ln`, arrowheads, dashes), the grey line retired.
   - the slide's background (`p:bg`, `bgPr` or `bgRef` through the theme) as the page's first `div`, and the page sized
     to `p:sldSz` (points, as CR-080 D14 has the HTML output; the existing pixel positions kept, so the four tests'
     pixel assertions hold).
2. **The diagram** (D1, phases 2): a `p:graphicFrame` whose `a:graphicData/@uri` is `.../drawingml/2006/diagram` gets
   an XSLT branch beside the chart's (`pptx2svginhtml.xslt:174-178`), calling a `createDiagram` beside `createChart`:
   - **Locate**: the shared locator (D4) from `dgm:relIds r:dm` and the slide part: the data part, its `dsp:dataModelExt
     relId`, the drawing part as a relationship of the slide (§2), the main presentation part never.
   - **Draw**: CR-082's drawing of the `CTDrawing` at the frame's `p:xfrm` extent, into the frame's `div` as the chart's
     SVG goes (D5): the shapes with `ShapeRenderer`, the text as SVG text in `txXfrm` turned by `rot + txXfrm rot`,
     the theme the slide's. Picture fills resolve through the drawing part's relationships.
   - **Report**: CR-082 D4's stale check and D9's codes, once a diagram, through the conversion context's message
     writer (`AbstractConversionContext.getMessageWriter`, `:151`; `AbstractPmlConversionContext` extends it, `:29`) and
     the log (D8).
   - **No cache**: CR-082 D1's floor, the data model's text as a list in the frame, reported; the layout engine when
     CR-082 phase 4 ships (D7).
3. **The catch-all** (`pptx2svginhtml.xslt:238-244`) becomes a box of the frame's extent with `role="img"` and the
   frame's name as its label, and a `render.slide.not_drawn` code (D8), for a table or an OLE frame. The red text goes.
4. **Tests and fixtures** (D10): a pptx built from `strict-smartart.docx`'s five diagram parts (the reverse of
   `CR-082-notes/transplant_gallery.py`), small, in docx4j-core-tests; `CreatePptxWithSmartArt`'s cacheless output for
   the floor; the gallery read from the share where it is mounted, skipped where it isn't.

## 6. Phases

- **Phase 0, the gap measured and the oracle.** Can run before CR-082's phases 1 to 3; costs two days.
  - **The gallery as pptx**: `SmartArtSurvey` (CR-082's scratch driver) extended to read the 229 pptx through
    `PresentationMLPackage`: every drawing part found from the slide's relationship, every cached text complete; and
    pptx4j's export of each slide today (expected: one red `div` each). The numbers in `CR-087-notes/phase0-findings.md`.
  - **pptx4j's baseline**: the export run over the repository's 30 pptx fixtures and samples, each element kind in
    their shape trees counted as drawn, text-only, or red (`p:sp`, `p:grpSp`, `p:cxnSp`, `p:pic`, `p:graphicFrame` by
    `uri`), so the size of phase 1's gap is a table, not a guess.
  - **PowerPoint's PDFs** (D9): about 20 slides, purpose-built: six gallery diagrams (one a category, two with turned
    text), a slide of `p:sp` presets with fills, lines and a group (phase 1's oracle, as CR-080 phase 0's fp sets),
    docx4j's own `CreatePptxWithSmartArt` output (does PowerPoint open it silently and lay it out?). The bridge drives
    Word only (`word-bridge/docs/phase-2.md:107`: "Excel and PowerPoint. Out of scope, and refused"), so the run is a
    PowerPoint COM script Jason starts on the VM, as `office-chart-render-probes.ps1:419-441` drives PowerPoint for
    CR-037 (`Presentations.Open`, `SaveAs(..., 32)`). The Word VM session writes it; minutes of Jason's time. The PDFs
    read as numbers (`CR-080-notes/pdfpaths.py`, `mutool stext`). LibreOffice opens the same slides as a black box.
  - **The specification**: [MS-ODRAWXML] §2.1.3's PresentationML sources for the drawing part, read and recorded.
  - **Fixtures** (D10) built.
  - **Findings** with a §5 of what they change in phases 1 and 2, for Jason: phase 1's estimate firmed from the table.
  - **Gate:** core-tests; numbers committed; no gallery file in the repository.
- **Phase 1, the slide's own shapes** (D1 (b)). Needs CR-080.2 and CR-080.5 (both done).
  - `SlideShapes`: `p:sp` under its text, `p:grpSp` flattened, `p:cxnSp` through the renderer, the background, the
    slide size; the `ShapeDrawer` shape entry (D3); `ShapeText` over a `p:sp`.
  - **Gate:** phase 0's shape probes within CR-080's tolerance against PowerPoint's PDF (fills and strokes within
    0.085 pt by the XOR-thickness measure where PowerPoint draws vectors; colours exact); the four existing export
    tests unchanged; a browser look (headless Chrome) at the probe slides and `loadAndSave.pptx`; core-tests.
- **Phase 2, SmartArt from the cache.** Needs CR-082.2 (the text) and phase 1.
  - The locator (D4), the diagram branch and `createDiagram` (D5), the `ShapeDrawer` diagram entry (D3), the stale
    check and the codes (D8), the floor (D7), the catch-all's box.
  - **Gate:** all 229 gallery slides drawn, each shape at its cache's offset and extent (the cache is the oracle), the
    cached text complete (the survey's check, 1,126 texts); the six PowerPoint PDFs' text positions within CR-082
    phase 2's tolerance; the fixtures' tests; core-tests, CR-082's own tests unchanged.
- **Phase 3, CHANGELOG, Getting Started, the sample.**
  - A CHANGELOG line each for phases 1 and 2 under pptx4j; Getting Started gains a pptx4j output paragraph (today
    `:1291` says HTML "can't handle more exotic features, such as SmartArt": the docx line changes with CR-082, the
    pptx one here); `RenderAsSvgInHtml` renders slides in presentation order to files.
  - **Gate:** the portfolio told (§10).

## 7. Risks

- **pptx4j's export is a proof of concept** (its own title). Its text is HTML paragraphs at 96 dpi with WordprocessingML
  CSS, not PowerPoint's text layout; phase 1 draws shapes under that text and changes every slide's look. There is no
  corpus gate: a consumer who has built on the current output sees shapes appear and the red lines go. The CHANGELOG
  says so (phase 3).
- **Reach unmeasured.** With no pptx corpus the CR can't say how many files it changes. D2 keeps it behind the docx
  work until pptx output is a priority.
- **One producer in the gallery.** PowerPoint 16 on Aptos, one diagram a slide, no pictures, no groups, no 3-D. A
  diagram from an older PowerPoint, with `blipFill` or `sp3d`, is covered by CR-082's rules, not by this oracle. The
  load survey's 126 docx with `blipFill` (CR-082 phase 0 §4) are the nearest measurement.
- **The oracle costs Jason's time.** Each PowerPoint run is a COM script he starts; phase 0 asks for one run.
- **CR-082's API is assumed.** Phases 1 to 3 of CR-082 aren't built; §5 names the pieces (`CTDrawing` in, SVG out,
  `render.smartart.*`) and not their signatures. Phase 2's design is re-read when CR-082.2 lands; the hand-off (§10)
  asks CR-082 to take a `Part` host and the frame's extent, nothing WordprocessingML, so the pptx call is a second
  caller, not a second copy.
- **Fonts in a browser.** The diagram's text is SVG text in the slide's theme fonts, which a reader's browser may not
  have; metrics then differ from PowerPoint's PDF. That is the HTML output's known state (CR-037: "looser: the HTML's
  own fonts"), not this CR's to fix.
- **A `p:grpSp` flattening in PresentationML types.** `ShapeRenderer.drawGroup` is `wpg`-typed; a second walker over
  `GroupShape` is a second copy of the composition rule unless the entry is made neutral. D3 asks for the neutral entry.

## 8. Decisions (owner: Jason; recommendations)

- **D1. Scope.** pptx4j draws no shape today (§1.1), so a SmartArt drawn alone is the one painted thing on a slide of
  bare text boxes.
  - (a) SmartArt only, into the frame's `div` as the chart goes: about three days once CR-082.2 exists, and a slide
    whose diagram is right and whose own shapes are blank;
  - (b) the slide's own shapes first (`p:sp`, `p:grpSp`, `p:cxnSp`, background, size) through CR-080's renderer, then
    SmartArt: about two weeks, and a slide drawn whole as the HTML output draws a docx;
  - (c) defer the CR until pptx4j's renderer is a priority.

  Recommendation: **(b)**, with (c)'s timing (D2). The renderer, the service, the theme resolution and the text
  rectangle rule all exist and are format-neutral or nearly so; phase 1 is wiring, measured once against PowerPoint.
  (a) alone would mislead a reader of the output about what pptx4j draws.
- **D2. When.** (a) now, phase 0 first; (b) after CR-082 phase 2 lands, which phase 2 needs anyway; (c) when Jason names
  pptx output a priority, phase 0 excepted (it is two days and settles the numbers). Recommendation: **(c)**. The docx
  fidelity programme is the priority (Enterprise CR-001; the register), and nothing here feeds it. Phase 0's table and
  the PowerPoint run are worth having early, because they also tell CR-082 whether PowerPoint reads a cache as Word
  doesn't.
- **D3. Where the code lives.** The slide-side code in docx4j-core's `org.pptx4j.convert.out.svginhtml` (`SlideShapes`,
  `createDiagram`), as `HtmlShapes` is in core for HTML (CR-080 D2: core reaches the drawing through the service).
  The drawing in docx4j-chart-render (CR-080 D5, CR-082 D5), reached through two new `ShapeDrawer` entries: a shape by
  `CTShapeProperties` and `CTShapeStyle` (so `p:sp` and `wps:wsp` share one entry), and a diagram by `CTDrawing`;
  `drawGroup`'s composition made neutral (a list of children with their `spPr`, `grpSpPr` and text) rather than copied
  for `GroupShape`. Alternative: pptx4j depends on chart-render directly. Recommendation: **the service**, so core
  alone still writes the slide's text as it does today.
- **D4. One locator for the drawing**, in core (`DiagramRef`, named as `ChartRef` is; `org.docx4j.model.diagram` or
  beside `ChartRef`): from a host `Part` and `dgm:relIds`, the data part, `dsp:dataModelExt relId`, the drawing part as
  the host's relationship, with the main document part as a fallback for docx only (CR-082 phase 0 §3.4 and §4). The FO
  (CR-082 phase 1), the HTML (CR-082 phase 3), the text model (`InspectWalk`, `:1632-1641`) and pptx4j call it.
  Recommendation: **yes**, written in CR-082 phase 1 with the `Part` parameter from the start (hand-off, §10).
- **D5. The output form.** The diagram's SVG in the frame's positioned `div`, as the chart's is (`SvgExporter.java:519-556`):
  the `div` at the frame's `p:xfrm` in CSS pixels, the SVG filling it with a user unit of a point (the HTML output's
  convention, CR-080 D14), `role="img"` and the frame's `cNvPr` name where nothing is drawn. Alternative: a PNG through
  the image handler, as charts offer (`ChartBox.HTML_PNG`). Recommendation: **SVG**, text kept as text; the PNG option
  only if CR-082's drawing offers it for free.
- **D6. Text.** The diagram's text as SVG text inside its SVG (CR-082 D3 and D11: at any angle, searchable). The slide's
  own shapes' text stays HTML paragraphs over the drawing, as the docx HTML output has it (CR-080 phase 5), set in by
  `ShapeText`'s rule. The mix is the HTML output's own. Alternative: SVG text for shapes too. Recommendation: **the mix**;
  the shapes' text is the one part of today's output that works, and PowerPoint's autofit and wrapping are not this CR's.
- **D7. A diagram with no cache.** CR-082 D1's floor (the data's `node` and `asst` text as a list in the frame, reported
  `render.smartart.no_engine`), the layout engine when CR-082 phase 4 ships, and a cache for `CreatePptxWithSmartArt`
  through CR-082 phase 5's shared `CreateWithSmartArtAbstract`. Recommendation: **yes**, nothing pptx-specific.
- **D8. Gaps reported, not silent.** CR-082 D9's `render.smartart.*` codes as they are, once a diagram, through the
  message writer and the log; the catch-all's red "NOT IMPLEMENTED" replaced by an empty labelled box and
  `render.slide.not_drawn` (a table or OLE frame, and anything else the slide holds that isn't drawn). The red text was
  the only report pptx4j had. Recommendation: **yes**; the gate counts the codes as the fidelity gate counts `render.*`.
- **D9. The oracle.** The gallery's caches, exact shape by shape (CR-082 phase 0 §3.2), for every diagram; PowerPoint's
  PDFs for about 20 purpose-built slides (phase 0), through a COM script Jason runs, since the bridge refuses PowerPoint
  (§6); LibreOffice as a black box. Alternatives: Word's PDFs of the transplanted docx (already on the share, 283 pages)
  as the only PDF oracle, with no PowerPoint run; or extend the bridge to PowerPoint. Recommendation: **one PowerPoint
  run** in phase 0, no bridge work. Word's PDFs already give the text layer for the diagrams; PowerPoint's are needed
  for the slide's own shapes and for the one question Word can't answer (whether PowerPoint reads a cache).
- **D10. Fixtures.** A small pptx made from the committed `strict-smartart.docx`'s five diagram parts (the same content
  the repository already holds, by CR-082 phase 0's reasoning), `CreatePptxWithSmartArt`'s cacheless output, and a
  shapes slide for phase 1, all under docx4j-core-tests; the gallery never. Recommendation: **yes**.

## 9. Out of scope

xlsx (no renderer exists; a drawing in an xlsx is CR-035's chart box only); PDF or PNG output for pptx; PowerPoint's
text layout (autofit, wrapping, bullets) for the slide's own shapes beyond `ShapeText`'s rectangle rule; tables and OLE
frames (reported, D8); notes, handouts and comments; transitions and animations; `p:pic` cropping and frames (CR-081's
rules, a later pptx4j item); editing a diagram's data; the layout engine itself (CR-082 phase 4) and the cache for
docx4j's SmartArt (CR-082 phase 5); 3-D styles (CR-081 phase 5 draws them; CR-082 reports them meanwhile).

## 10. Hand-offs

- **The portfolio**: a registry entry, `docx4j/CR-087`, status `proposed`, with phases 0 to 3 under anchor
  "6. Phases": CR-087.0 depends on `docx4j/CR-082.0` (done); CR-087.1 on CR-087.0, `docx4j/CR-080.2` and
  `docx4j/CR-080.5` (both done); CR-087.2 on CR-087.1 and `docx4j/CR-082.2`; CR-087.3 on CR-087.2. Notes: "Proposed
  2026-11-16 on Jason's word (CR-082 D6). pptx4j's SVG-in-HTML export draws no shape today; D1 recommends the slide's
  own shapes first (CR-080's ShapeRenderer through the ShapeDrawer service), then SmartArt from the cache with CR-082's
  drawing; D2 recommends building when pptx output is a priority, phase 0 excepted. No pptx corpus or survey. Oracle:
  the gallery's PowerPoint caches and one PowerPoint COM run (the bridge refuses PowerPoint). About two weeks after
  CR-082.2." CR-082's §9 and §10 already name CR-087.
- **CR-082** (being edited by its own session): D4's locator takes a host `Part`, not a WordprocessingML part, and the
  drawing's entry takes a `CTDrawing`, a `ThemeColors`, the extent and a picture resolver, nothing from the FO, so
  pptx4j is a second caller. Phase 0's findings (whether PowerPoint reads a cache) go to CR-082's §2 as a note.
- **The Word VM session**: a PowerPoint COM script for phase 0's run (D9), from `office-chart-render-probes.ps1`'s
  PowerPoint block, on the VM's trusted list, for Jason to start.
- **The FO renderer fork's session**: none; this CR writes no FO.
- **The register (Enterprise)**: none; it holds docx layout findings. A pptx finding goes in `CR-087-notes/`.
- **The ports (core-ts, python)**: none; rendering isn't in their scope.
- **`legals/NOTICE`**: nothing; no code is copied.

## 11. Effort (rough)

Phase 0 two days (the survey as pptx, the baseline table, the probe slides, the fixtures, the findings; plus the VM
session's script and minutes of Jason's); phase 1 five days (the shape and group entries, `ShapeText` over `p:sp`, the
background and size, the gate against PowerPoint's PDF); phase 2 three days (the locator's pptx use, the branch, the
codes, the gallery gate); phase 3 half a day. About two weeks, after CR-082 phase 2. Under D1 (a) alone, three days
after CR-082 phase 2, with phase 1 dropped.

## 12. Specifications

Editions read: as CR-082 §12 (ECMA-376 5th edition, local copies under `~/git/safe-docx/spec-compliance/ecma-376/`;
[MS-ODRAWXML] 35.0; [MS-OI29500] 25.0). Part 1's PresentationML section numbers below were checked against the local
copy's text on 2026-11-16.

**ISO/IEC 29500-1 (ECMA-376 Part 1), PresentationML (§19):**
- the parts: §13.3.8 Slide, §13.3.10 Slide Master (the host part of a diagram's relationships is the slide, §2);
- §19.2.1.39 `sldSz` (the page's size, phase 1); §19.3.1.16 `cSld`, §19.3.1.45 `spTree`;
- §19.3.1.21 `graphicFrame` and §19.3.1.53 `xfrm` (the frame's offset and extent, the `div` of D5);
  §19.3.1.30 `nvGraphicFramePr` (the `cNvPr` name used as the label, D5 and D8);
- §19.3.1.43 `sp`, §19.3.1.22 `grpSp`, §19.3.1.19 `cxnSp`, §19.3.1.37 `pic` (phase 1);
- §19.3.1.1 `bg`, §19.3.1.2 `bgPr`, §19.3.1.3 `bgRef` (the background, phase 1); §19.3.1.7 `clrMapOvr` (read by
  `ThemeColors.of(Part)` already).

**ISO/IEC 29500-1, DrawingML:** §20.1.2.2.16 `graphic`, §20.1.2.2.17 `graphicData` (the `uri` the branch matches);
§21.4.2.22 `relIds`; the diagram, text and shape sections as CR-082 §12 and CR-080 §12.

**[MS-ODRAWXML] §2.1.3 Diagram Layout**: the drawing cache's part, "the last successful layout of a diagram", its
content type `application/vnd.ms-office.drawingml.diagramDrawing+xml` and relationship type
`http://schemas.microsoft.com/office/2007/relationships/diagramDrawing` (seen in the gallery's slide relationships,
§2). CR-082 §12 records its WordprocessingML source; its PresentationML sources are read in phase 0. §1.3.4: the
cache is referenced from `dsp:dataModelExt`, and an application that can't run the layout shows the saved layout, which
is what this CR does for a slide.

**[MS-OI29500]**: 2.1.1283 (§20.1.7.6 `xfrm`: `rot`, `flipH` and `flipV` are ignored on a graphic frame, the diagram's
included); 2.1.1379 and 2.1.1381 (`bodyPr` inheritance and `normAutofit`), as CR-082 §12.

**Where docx4j binds it**: `org.pptx4j.pml` (`Sld`, `CommonSlideData`, `GroupShape`, `Shape` with `getSpPr()` a
`CTShapeProperties` and `getStyle()` a `CTShapeStyle`, `CxnSp`, `Pic`, `CTGraphicalObjectFrame` with `getXfrm()`,
`CTBackground`, `Presentation.SldSz`), `org.docx4j.dml.diagram` (`CTRelIds`) and `org.docx4j.dml.diagram2008`
(`CTDrawing`, `CTShape`, `CTGroupShape`), all generated from `xsd/ROOT.xsd`; the parts in
`org.docx4j.openpackaging.parts.DrawingML` and `org.docx4j.openpackaging.parts.PresentationML`.
