# CR-082 phase 6: the gap report (findings)

Begun 2026-11-25 on Jason's word ("start CR-082 phase 6"). Phase 6 (§6, D9): every SmartArt diagram in the probes, the
gallery and a load-survey sample is rendered; each one not drawn as its cache or as Word draws it is listed with its
reason. **Gate:** no undrawn diagram among Word-saved files; the rest listed, with their counts. Implemented by an Opus 5.5
session, reviewed by a Claude Fable 5.1 subagent (§6).

## 1. The sets and the harness

- **Word-saved** (554 files, 2,634 diagrams): every `*.word.docx` on the bridge (`bridge/portfolio`) that holds a
  diagram: Word's saves of phase 0's probes (sa10 to sa51), of phases 4 and 5's rounds (lin, hand edits, fit, scale,
  rule walk, org chart, radial, labeled hierarchy, Text Card and the rest) and of the load survey's cacheless sample
  (s82, phase 4's round). Every one of these diagrams has a cache.
- **The gallery** (229 files, one diagram each): ChristopherVR/ooxml's PowerPoint-authored diagrams moved into docx
  (phase 0; on the share, not committed). Their caches are PowerPoint's.
- **The load survey's sample** (413 documents, 668 diagrams): phase 0's draw (`~/fidelity-cc/owed/2026-11-15-cr082-phase0`,
  seed 20261115): 300 whose diagrams all have a cache, 100 with a diagram lacking one, 7 with a diagram outside the main
  document, 6 flagged stale. Counts and hashes only here (the corpus is not redistributable).
- **docx4j-core-tests' fixtures** (12 files with a diagram).

`SmartArtGapReportTest` (docx4j-chart-render, test scope; runs only with `-Dsmartart.gaps=<list>`) loads each file, finds
every diagram an inline or an anchor places, in every part, and draws it as the PDF and the HTML do (`SmartArt.draw`),
writing a line each: its layout, whether it has a cache, what became of it (drawn from its cache, laid out by the engine,
its text as a list, nothing) with the codes it was reported with, and its shapes whose text is turned through an angle
that isn't a right angle (D11). A group, a canvas or a locked canvas that holds a diagram is drawn as the outputs draw
it, its diagrams counted asked and drawn. Diagrams found are checked against the part's `diagramData` relationships, and
a scan of each part's XML (`where.py`) gives where each `dgm:relIds` sits.

Every file was also converted to PDF by `Docx4J.toPDF` (the default, visitor route), a JVM per third of the list, each
document's outcome and codes recorded: a diagram drawn by `SmartArt.draw` is no use in a PDF that fails.

## 2. What the first run found

- **All 2,629 cached diagrams in Word's saves drawn from their caches; 4 drawn as nothing**, and rightly: each data model
  has no node (a doc point alone), and Word's save writes an empty cache (three org charts of the s82 round, and sa41).
- **A diagram in a locked canvas** (`lc:lockedCanvas`, an object pasted from PowerPoint, which Word draws but won't let
  a user edit): one in Word's saves (s82-3cb6c24013, a cycle diagram of the months beside 13 text shapes and a logo,
  Word's PDF page 4), three in the survey sample. Not reached: the XSLT route wrote its red NOT IMPLEMENTED notice, and
  the visitor route (the default) threw an NPE in `WordXmlPictureE20.createXslFoImgE20` on the canvas's picture (an
  `a:blip` with no `pic:pic` round it), **losing the whole document**. The gate's one failure.
- **A diagram as a group's child** (`wpg:graphicFrame`, in `mc:Choice`): 7 in the survey sample (5 documents); the
  group drawn, the diagram reported `render.shape.child_not_drawn`.
- **A cacheless diagram with no node was reported `render.smartart.no_engine`** (3 in the survey sample), though Word
  draws nothing there (its save is the empty cache above): a false gap.
- **Whole documents lost by `toPDF`**, none of them for SmartArt: 4 of the 554 Word saves and 13 of the 413 survey
  documents (14 distinct): a `v:textbox` with no `w:txbxContent` (an NPE at `AbstractVisitorExporterGenerator:204`;
  5 documents, 3 of them Word's saves), the locked canvas's NPE (above), FOP's "A table-cell is spanning more rows than
  available" (a vertical merge past the table's end; 3), FOP's `NoSuchElementException` in `LMiter` during a list item's
  layout (2; not the group: the document without it still fails), "fo:footnote is not a valid child of fo:inline" (1),
  `BinaryPart.getBytes` with no buffer (1), `PartialDeepCopy` with no part (1).
- Not gaps: a diagram in `mc:Fallback` beside the same one in `mc:Choice` (8; the choice is drawn), one in the glossary
  document (not output, as Word shows none), relationships with no `dgm:relIds` (2 fixtures).

## 3. Jason's decisions (2026-11-25)

- **"Draw both":** a locked canvas drawn as a group, its shapes' text, pictures and a diagram in it; and a diagram that
  is a group's or a canvas's child drawn from its cache. (Recommended. The alternatives were the locked canvas alone, or
  the crash fixed and both listed.)
- **"Fix guards in phase 6":** the two NPEs that lose a document holding a diagram (the empty `v:textbox`, the locked
  canvas's `a:blip`) fixed here; the other crash classes to a separate CR (CR-089).

## 4. What changed

- **`SmartArt.draw`**: a diagram with no cache whose data has no node is drawn as nothing and logged `no_node` at info,
  as a stale cache beside such data already was. Its branches now draw through a painter, so that
  **`SmartArt.diagrams(host, theme, output)`** resolves a diagram a group holds by the same rules (its cache; a stale
  cache, or none, laid out where its layout is listed; reported alike), but for the list: a diagram that would be its
  text as a list isn't drawn in a group, and is reported.
- **`ShapeRenderer`**: `Diagrams` and `DiagramPainter`; `drawGroup` and `drawCanvas` overloads taking them; the walk
  draws a `wpg:graphicFrame`'s (or a locked canvas's `a:graphicFrame`'s) diagram by walking its cache into the frame's
  box, the cache's EMU mapped from its extent, with its own fonts and pictures. **`drawLockedCanvas`**: its `a:sp`
  (with `a:txSp` text: in the text's own box, else the shape's text rectangle), `a:cxnSp`, `a:pic`, `a:grpSp` and
  diagrams, drawn at the canvas's own size (its `grpSpPr` extent) and scaled to its extent by a view on the drawing
  (`Drawing.setView`, applied as it is painted), text, lines and insets with it. That is what Word's PDF shows: the
  canvas at 0.62 of its own size, its 36pt title on one line, its text boxes wrapped where Word wraps them (checked side
  by side, page 4). A group's children keep their line widths and text sizes, as before (CR-080).
- **The outputs**: both XSLTs dispatch a locked canvas as a group; `FOShapes` and `HtmlShapes` pass it on; the HTML's
  drawer has a new `ShapeDrawer.draw(graphic, host, ...)` (a default method, the host's relationships and fonts for a
  diagram and a locked canvas's text).
- **Guards**: a `v:textbox` with no content is passed by (`AbstractVisitorExporterGenerator`); `WordXmlPictureE20`'s
  three image functions return null where the drawing holds no `pic:pic`.
- **Tests**: `LockedCanvasTest` (5: the view scale, the boxes, the text, the diagram in the frame, a diagram not resolved
  reported, a group's diagram, a paint taken back), `CachelessSmartArtTest` (+2: no node and no cache; a group's diagram resolved as one an
  anchor places), `SmartArtFoTest` (+2: a locked canvas's diagram by both routes; with the Word layout fixups off, the
  visitor walks into the canvas and its `a:blip` loses nothing), `SmartArtHtmlTest` (+1), `EmptyVmlTextBoxTest` (2, FO
  and HTML, both routes). Each guard's test fails with the guard taken out.

## 5. The report (after the changes)

**Gate: met.** Every one of the 2,634 diagrams in Word's saves is drawn as Word draws it: 2,629 from their caches, 4
(no node) as nothing, 1 in its locked canvas. No Word-saved document is lost by `toPDF` for its diagram.

| Set | Diagrams | From the cache | Laid out by the engine | Text as a list | Nothing, as Word | In a group: drawn / asked |
|---|---|---|---|---|---|---|
| Word-saved | 2,634 | 2,629 (+1 in a locked canvas) | | | 4 | 1 / 1 |
| Gallery | 229 | 229 | | | | |
| Survey, cached | 490 | 488 | | | 1 | 1 / 1 |
| Survey, no cache | 158 | | 94 | 59 (+1 empty) | 3 | 0 / 1 |
| Survey, outside the main document | 8 | 8 | | | | |
| Survey, stale | 12 | 6 (+1 stale, drawn as it is) | | | | 3 / 5 |
| Fixtures | 10 | 6 | | 4 | | |

**The gaps listed, with their reasons:**

- **A layout the engine doesn't reproduce** (`render.smartart.no_engine`, D1): 66 of the survey's diagrams with no
  cache, or an empty one (59 drawn as their text, a list; 1 with no text, its extent empty; 6 in a group or a locked
  canvas, not drawn). The 60 an anchor places are on 31 layouts: radial1 9, chevron2 5, process2 5, hierarchy6 3, cycle7 3, radial5 3, pyramid1 3, two each of arrow3,
  process1, cycle8, radial4, hierarchy4, hProcess4, one each of 18 more. Phase 4's allow-list holds 75 layouts; those
  it holds are drawn as Word's caches within the gate's measure (phase 4 §13.29), the rest are this list. The 4 fixtures
  are docx4j's own probe layout.
- **A stale cache on a layout the engine doesn't reproduce** (`render.smartart.stale_cache`, D4): 1, drawn as it is.
- **Effects not drawn** (CR-081): text effects on a shape's text (`render.effect.shape_text`: 4 diagrams in Word's
  saves, 12 in the survey), 3-D text drawn flat until CR-081's phase 5 (`render.effect.3d_text`: 2 in Word's saves), vertical text
  (`render.text.vertical`: 1).
- **A picture fill whose picture can't be had** (`render.shape.picture_missing`): a layout's picture placeholders in the
  engine's drawing, which has no picture (phase 4; 7 in the survey's cacheless set).
- **Text at an angle that isn't a right angle** (D11, a known departure, not a gap): drawn as SVG text turned to the
  angle, where Word draws outlines; the drawing doesn't differ. 32 diagrams in 12 of Word's saves, 5 in the gallery, 1
  in the survey.
- **Which layouts the engine lays out**, and how near each is to the caches in every set: `phase6-layouts.md` (78 of
  178 layouts; the appendix Jason asked for).
- **How near the engine's layouts are to Word's caches**: phase 4 and 5's gate sets, unchanged by this phase (gallery
  92 exact, 117 within 1pt, of 229; survey 69 and 94 of 158; the round sets as in phase 5 §20). The misses each set
  names are in phase 5's findings §19 and §20 ("Not converged").

**`toPDF` over the 1,208 files after the changes:** 8 documents that were lost now convert (5 empty text boxes, the
locked canvas in Word's save and in the survey's original); none that converted before fails now, and no document's
codes changed but by the false `no_engine` gone and the group diagrams' reasons now given. Lost still, none for its
diagrams (CR-089): the table span (4: three documents and Word's save of one), FOP's `LMiter` (2), the footnote in an
inline (1), `BinaryPart` (1), `PartialDeepCopy` (1).

## 6. Review

A Claude Fable 5.1 subagent read the diff before commit (code only, no conclusions given). It found `SmartArt.draw`'s
refactor identical to HEAD's branch by branch (logging and return value; the engine's drawing still painted inside the
try whose failure falls to the list or the cache), the frame's mapping consistent with `drawDiagram`'s, every consumer of
a locked canvas's drawing going through `paint` (so honouring the view), the XSLT and visitor dispatch sound, and the
tests pinning the behaviour. Its findings, all taken:

- A diagram's paint into a group's drawing that fails part way (then retried another way, or given up) left its
  shapes behind, where a drawing of its own had been dropped: the walk now takes the drawing and its placed children
  back to where they were before the diagram (`aPaintTakenBackLeavesNothing`).
- The cache's own turn inside a flipped frame turned the wrong way: now as `Frame.place` composes a child's.
- A locked canvas scaled unevenly places a turned child by its scaled box and its turn: noted in the javadoc (no
  consumer reads a locked canvas's children).
- `Diagrams.draw` returns true for a stale cache left empty by `docx4j.convert.out.smartart.cache=ignore`: the javadoc
  now says so (the option's own warning reports it).
- A garbled `@param`.

## 7. Not done

- A diagram that would be its text as a list isn't drawn in a group (4 in the survey): a list composed into a group's
  drawing is a drawing within a drawing, which the walk doesn't do.
- A locked canvas's `a:txSp` box is taken as a SmartArt `txXfrm` is (in the parent's child space, turned by the shape's
  rotation plus its own); unmeasured, as no locked canvas in the sets turns its text.
- The other `toPDF` failures: CR-089.
