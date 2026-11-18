# CR-082 phase 1: the shapes (findings)

Begun and built 2026-11-17 on Jason's word ("start CR-082 phase 1"; "you implement, fable reviews": built by an Opus 5.5
session, reviewed before the commit by a Claude Fable 5.1 subagent, §6).

## 1. What was built

- **The locator** (docx4j-core, `org.docx4j.model.diagram.DiagramRef`, exported): from a host `Part` and a `wp:inline`
  or `wp:anchor` (or its `dgm:relIds`), the data part (`r:dm`), its `dsp:dataModelExt relId`, and the drawing part as a
  relationship of the host; the main document part's only where the host has no relationship of that id and the part
  is this diagram's cache (§6) (phase 0 §3.4, §4). Never the data part's own relationships. Where there is no drawing it says why: `no_cache` (no `dataModelExt`, as Word 2007 wrote),
  `cache_missing` (the relId names nothing), `no_data`. It takes a `Part`, not a WordprocessingML part, so that CR-087
  (pptx) can call it (CR-087 D4).
- **The drawing** (docx4j-chart-render, `ShapeRenderer.drawDiagram(CTDrawing, ThemeColors, cx, cy, Pictures)`): the
  shape tree walked as CR-080's group walk walks a `wpg:wgp`, with `dsp:sp` and `dsp:grpSp` branches; the spTree's
  `grpSpPr` maps a child space as a group's does where it has a transform (Word's never has). Each shape is drawn by
  CR-080's `paintShape` and CR-081's effects; its `spPr` and `dsp:style` resolve against the document's theme. The
  cache's fills and lines are explicit theme colours with `hueOff`, `satOff`, `lumOff` and `alphaOff`, which
  `DrawingMLColors` already applies. Picture fills resolve through the drawing part's relationships. The CR-080 wpg
  branch's frame setup was factored into `Walk.group`, unchanged.
- **The FO**, both routes: `XsltFOFunctions.createSmartArt` gives the diagram as a picture of its extent
  (`createShapePicture`, CR-080 phase 4: placed and wrapped as a picture is, inline on its line with its effect extent,
  anchored through the anchor hints). The XSLT's `wp:inline|wp:anchor` template has a `dgm:relIds` case; the visitor
  meets `dgm:relIds` in `AbstractVisitorExporterGenerator` beside the chart's case and calls the new
  `createDiagramBox` hook, which the FO generator overrides (the HTML one keeps the default: a warning,
  `render.smartart.not_drawn`, as the catch-all warned before; HTML is phase 3).
- **A diagram with no cache** keeps its extent, empty, and is reported once (`render.smartart.no_engine`, with the
  locator's reason). Phase 2 draws D1's list in it. One whose data part is missing, or whose cache can't be read, is
  reported as a broken package (`render.smartart.broken`), its extent kept the same way.
- Not in phase 1: text (phase 2), `dsp:cxnSp` (phase 3), D4's stale check and its property (not named in phase 1's
  scope; phase 2 or 6).

## 2. Against Word

**Word's PDFs, page by page** (phase 0's round: `bridge/portfolio/sa10-gallery-01..12`, `sa19`, `sa20`, `sa30` to `sa34`,
`sa40` to `sa42`, `sa50`, `sa51`; each job's Word save converted by docx4j, both routes, fonts vm-common):
- every painted path of Word's matched one of docx4j's on every page whose diagram has no text Word draws as outlines,
  within 0.084pt by box (the curves sampled, not their control points: Word splits an arc at other points). The
  0.084pt is one offset of the whole page, the line above the diagram;
- the visitor and the XSLT matched Word alike, page for page, and their PDFs hold the same text (24 files);
- header diagrams (sa30, sa31, sa32) drawn from the header's relationships, as Word's;
- the two footnote probes (sa33, sa34) not drawn: §4.

**The unit test** (`DiagramRendererTest`, docx4j-chart-render): 255 diagrams, Word's save's cache beside Word's PDF's
draws (`shapes/cr082-word-diagrams.jsonl.gz`, written by `export_diagrams.py`; the drawing parts only, the layout
definitions stay on the share). Measured as CR-080's `GroupRendererTest` measures (the thickness of the region where
the two disagree), the two aligned at their fills' top left:
- 228 of 230 within 0.1pt, the farthest 0.100pt; colours Word's; placed within 0.24pt of Word's frame where the
  frame is the extent's size (65; §6);
- 25 set aside until phase 2: text Word draws as outlines (turned by an angle that isn't a right angle, phase 0 §3.3),
  found from the cache itself;
- two named, each with a ceiling: g05-12 Block Cycle 0.117pt, an arrowhead at the end of an arc, which Word fills as
  one outline and docx4j strokes and fills apart (CR-080's triangle head on an arc was 0.133pt for the same reason);
  g04-11 Interconnected Block Process 31.75pt, §3.

What the measure needed (none of it a difference in the drawing):
- `ShapeRendererTest.apart` draws the region at 40 pixels a point but caps the picture at 12 million pixels; a 650 by
  400pt diagram took it down to 7, where one pixel read as 0.15 to 0.3pt. Measured in 60pt tiles;
- aligned at the fills, not at all that's painted: a white line's miters reach past the geometry;
- docx4j's paths measured as the SVG writes them, to 1/10000pt: a trapezoid whose top has no width has its two
  corners 3e-6pt apart in the drawing and one point in the PDF, where its line's miter is drawn as Word's; Java's
  stroker, given the unrounded corners, drew no miter;
- a line of alpha 0 (the timeline layouts' dots) is drawn invisibly by docx4j and not at all by Word; only what is
  visible is counted.

**The Enterprise manual** (the register's lead, p40: Word's 432 by 100pt diagram had been one 25pt line): drawn at its
extent, its lines as Word's; pages 40 to 43 hold Word's text, the 75pt shift and the two headings' moves gone. The
diagram's own text is phase 2's.

**The fidelity gate**: b526 against b525 (r93), and b527 after the review's changes (§6): 0 movers, every event count
equal, 557 documents and the probes scored; the header probes and sa31's fallback drawn alike after the review.
None of them has SmartArt, so the gate shows only that nothing else moved, the group walk's refactor included.

**The load survey's sample** (phase 0 §4's 413 documents: 300 cached, 100 with no cache, the 7 outside the main
document, the 6 stale; read in place, never copied into the repository; the build before the review's changes):
- 399 of 413 converted by the visitor; the 14 others fail as they do without this change (b525's classes, the same 14:
  FOP's table-cell row spans, a footnote in an inline, a missing picture, and others), none in the diagram;
- no diagram failed to draw (no `render.shape.bad_geometry`);
- 155 diagrams reported `render.smartart.no_engine`: 145 with no cache, 10 whose data names a cache the package
  doesn't hold. 10 `render.effect.shape_text` (before the review's text test, §6);
- the XSLT route: 405 of 413; its 8 failures fail by that route without this change too (7 of them among the visitor's
  14); 157 diagrams reported, 147 with no cache and 10 with a cache the package lacks (two more than the visitor
  reached before its own failures); none failed to draw.

## 3. `wedgeRectCallout` with both adjustments 0

Interconnected Block Process draws three `wedgeRectCallout`s; one has `adj1` and `adj2` both 0, its tip at the box's
centre. By ECMA-376's guides the wedge is drawn in from the left edge to the centre (`xl` is `t1`, which is `xPos`, as
`dxPos` isn't above 0). Word draws the box without it: the wedge's three points are on the left edge (`l`, `y2`;
`l`, `vc`; `l`, `y1`), and the other sides as the guides say (`xt` = `x1`, `yt` = `t`; `xr` = `r`; `xb` = `x1`). One
shape in 229 diagrams, so no rule is made of it; noted for CR-080's preset geometry.

## 4. Footnotes: the conversion's current part

Neither FO route makes the footnotes part current while a footnote is converted (only the main document and headers
and footers call `setCurrentPart`), so a relationship id in a footnote is looked up in the main document's
relationships. The footnote probes' diagrams find no data part (`no_data`), reported as `render.smartart.broken`, a
misnomer here: the package is whole, the lookup is the conversion's. Fixed the same day (§4a). The corpus has no footnote diagram (phase 0 §4); a
picture in a footnote would meet the same lookup. Phase 3 (headers, footers and notes).

## 4a. Notes' relationships: fixed 2026-11-17

Jason, the same day: "fix diagram/picture in footnote/endnote - probe first".

**The probes** (`BuildNoteProbes.java`; Word round `cr082-notes`, bridge 157341a, 2026-11-17 12:03, all six opened
silently, none repaired): a DrawingML picture in a footnote (fe10) and in an endnote (fe11), a VML picture in a
footnote (fe12), external hyperlinks in a footnote and an endnote (fe13), Word's default bar chart in a footnote (fe14),
sa33's diagram moved into an endnote (fe15), each related from its notes part, its id that part's rId1 (the main
document's rId1 is its styles part).

**Before** (both FO routes): every one lost. The pictures: "Invalid part type id: rId1, class = StyleDefinitionsPart",
an empty `fo:external-graphic`; the chart and the diagram not drawn; the links plain text. HTML alike: the notes'
`img` pointing at no file, their links missing.

**Word**: draws them all; the notes' pictures at their size at the margin, where docx4j now draws them. Its save keeps
each note's relationships in its notes part (and drops fe15's footnotes part's five unused ones). fe12 tells nothing:
Word reserved the VML picture's space (the footnote's text where fe10's is) but drew nothing, the probe's shapetype
having no `v:formulas` for its path's `@4`; docx4j draws it, as fe10's.

**The fix**: `AbstractWmlConversionContext.enterPart`/`exitPart`, the notes part current while a note is converted:
the FO visitor's footnotes (`FOExporterVisitorGenerator`) and endnotes (`FOExporterVisitorDelegate`), the FO XSLT's
(`docx2fo.xslt`, `XsltCommonFunctions.enterFootnotesPart`, `enterEndnotesPart`, `exitPart`, called in the variable
the note is built in), and HTML's (`HTMLExporterVisitorDelegate`, `docx2xhtml-core.xslt`). Pictures, charts,
diagrams and hyperlinks in notes all resolve. In the XSLT a footnote's numbered paragraph now counts in the
footnotes' own story, as the visitor's did (CR-014 P7): the story falls back to the current part. Before, it counted
in the body's, and, the note being converted inside its paragraph before that paragraph's label was numbered, it took
the body's number: a list whose first item cites a footnote holding an item of the same list was numbered 2., 3. in
the body (the note 1.); now 1., 2. (`NoteRelationshipsFoTest.aNotesListCountsInTheNotesOwnStory`).

**After**: every probe drawn and linked by both routes, in PDF and HTML. `NoteRelationshipsFoTest` (a VML picture
in the footnote too),
`SmartArtFoTest.aNotesDiagramIsDrawnFromTheNotesPartsRelationships`, `NoteRelationshipsHtmlTest`; each fails with
the notes part left uncurrent. Reviewed by a Fable 5.1 subagent: no blocker; its points on numbering, a VML picture and
the tests applied. Gate b528 against b527: 0 movers, events equal. The corpora's five documents with
relationships in their notes have hyperlinks only (layout unchanged); 4899's PDF has 82 links where it had 32.

**Seen, not this fix's**: Word's footnote area sits 9.5pt higher than docx4j's (fe10, fe14: the footnote's text at
662.8pt, docx4j's 672.3); Word writes endnotes straight after the body under a separator, with no heading, where
docx4j writes "Endnotes" (fe15: Word fits the 400pt diagram on page 1, docx4j's heading pushes it to page 2;
`XsltFOFunctions.endnotesHeading` documents the choice).

## 5. An inline drawing's effect extent: page fit and place (2026-11-17)

Jason, after phase 1's sa20-rotation (Word's PDF kept a turned diagram on its page past the foot, docx4j moved it):
"fix inline drawing on its page even when it runs past the bottom margin"; then "maybe it is rotation which is the
key"; then "(1) does Word do the same thing with rotated Word Art? (2) what happens with diagrams at the top of a page,
rotated so that some of their content is above the page (or its margin, or intrudes on the header)?". Five Word rounds
(bridge 157341a), each measured against docx4j's renders:

| Round | Probes (builder) | Found |
|---|---|---|
| inline-overflow | 9 pictures, shadows up or down (`build_overflow.py`) | Word moves a picture whose extent and stated effect extent don't fit; keeps one first on its page; docx4j agrees on every page within 0.3pt |
| sa20-resave | Word's own save of sa20 | 42 pages, as docx4j's of it: the effect extent Word stated (66pt) moves the diagram |
| inline-overflow-2 | 7 diagrams from Word's sa20 save, 6 turned or shadowed pictures (`build_overflow2.py`) | pictures follow the STATED extent, page and place; SmartArt Word's OWN: a made-up 40pt ignored, a 0 under a node turned 30 degrees taken as 66pt |
| sa-effect-extent-survey | the phase 0 sample's 6 documents whose stated extent is more than 8pt from docx4j's drawn overhang (load survey; 1d881b5faa with its OLE equations made pictures, on Jason's word) | Word's save keeps the stated extents (31 of 32); a rule replacing any side 8pt off made 2 of the 6 worse (185533dfd6 a page more, 1d881b5faa's page starts 7/9 -> 3/9) |
| top-and-wordart | WordArt turned 30 degrees inline and anchored, and drawings first on a page with a header, margin 36 or 10pt (`build_top.py`) | WordArt follows the STATED extent (wa02, wa03 move; tp08, wa05 placed by it); a drawing first on its page stays, its overhang over the header and past the page's edge unless stated (picture -25.6pt, WordArt -64pt); a diagram is pushed down below its own overhang (tp04 37.6, tp05 17.6pt) |

**Word's rule**, as measured: a picture's and WordArt's effect extent is the one the file states, for whether it
fits and where it goes; a SmartArt diagram's is the one Word works out from its own layout of it, which in a
Word-saved file is the stated one. sa20's input stated 0 and had no cache, so Word broke its pages before laying the
diagrams out: kept, past the foot.

**docx4j**, as of this note:
- pictures: as Word, page and place (a turned picture is drawn unturned: the register's `rotated-inline-picture`);
- SmartArt (`XsltFOFunctions.drawnEffectExtent`): the stated extent kept, unless it is 0 on every side and docx4j's
  drawing of the cache reaches more than 8pt past the extent, when the drawn overhang is taken. Word's own saves state
  0 where docx4j's drawing reaches up to 1.6pt past (line widths), real documents up to 5.3pt, a turned node 65pt: the
  8pt is a judgement from those. sd04, sd07, tp04, tp05 now on Word's pages and places (within 0.6pt); the six survey
  documents render exactly as before; a made-up non-zero extent (sd02, sd03) is honoured where Word ignores it, a case
  no real producer was seen to write. `SmartArtFoTest.aDiagramStatedZeroIsLaidOutWithItsDrawingsOverhang`, boundary
  7.9/8.1pt included. Gates b529 (an earlier, broader rule) and b530: 0 movers (no corpus document has SmartArt);
- WordArt, inline (and any inline text box or group): the stated effect extent round it in its line, as a picture's
  (bce5c4cf7, Jason "fix it"): wa02, wa03 on Word's page 2, tp08 placed by it; gate b531 0 movers;
- anchored drawings (round anchor-top, `build_anchor.py`, 9 probes): Word keeps a paragraph-relative, wrapped
  drawing below the top margin, its stated effect extent included (an01 at 36 + 103, an05 -30 -> 36, an09 about
  36 + 20), not for wrapNone or page- and margin-relative; and moves a preceding paragraph's line that meets a
  top-and-bottom band below it. docx4j does neither (wa05 still 96pt high). Both depend on the paragraph's place on
  the page, which docx4j's FO doesn't know: for the FOP fork (register: causes/anchored-picture-wrap-geometry.md).
  Raised 2026-11-18 as CR-001 §6.6 items 78 and 79; the fork's fop/CR-050 (ordered by Jason, "§8 decisions as
  recommended"), with docx4j's marked FOs for an01 to an09 from a scratch writer (`docx4j:anchored-band="word"`,
  `docx4j:top-clamp`). Round cr050-probes (`build_cr050.py`, c01 to c09): square wrap clamps too, its lines beside
  the band, the preceding paragraph's included; the clamp is the stated effect top only, not distT (c04 at 36 + 20);
  its edge is the body's real top, below a header past the margin (c06 at 66 + 103); two drawings in a paragraph are
  placed in turn, each from where the paragraph lies after the bands before it (c08's second at its paragraph's 251 +
  150; c09's at 178).
  Rounds cr050-space and cr050-mid (`build_space.py`, `build_mid.py`, 2026-11-18): a paragraph pushed below a
  top-and-bottom band keeps its space-before, at the page top and mid-page, modes 15 and 12; the gap between two
  paragraphs is max(after, before), the later paragraph's share of it max(before, prevAfter) - prevAfter; the
  paragraph-relative origin is the paragraph's top before that share (s03 at the page top 36, clamped to 42; m01 96;
  m02 after an 18pt after 114; m03 -12 at 84), and a pushed paragraph keeps its share (m02's text at the foot + 6).
  The fork measures the origin above the resolved space-before from drop r96 (Jason, in the fork session: "Fork now,
  probe in parallel"); docx4j keeps writing the offset.
  Round cr050-share (`build_share.py`, 2026-11-18; Jason in the fork session "Probe first, then decide") confirms the
  share model in all six probes: the gap max(after, before) (p00 at 96 + 24, not + 42); the origin the previous foot
  plus its after (p01 108, p02 120, p03 114); a pushed paragraph, the anchor's or a preceding label's, keeps only its
  share (p02, p03 at the foot; p04's label at the foot + 6). r96 measured the origin from the previous foot and kept a
  pushed paragraph's whole before: for the fork.
  Round cr050-frame (`build_frame.py`, 2026-11-18, Jason "do the frame round"): a frame's band keeps the share too.
  f01, a text-anchored notBeside frame 200 x 100 exact after an 18pt after: the frame at 114, the next paragraph (24
  before) at its foot + 6; f02, the frame at page 100: the next paragraph at 206, the share reckoned against line 5's
  after through the frame's paragraph. For the fork's CR-024 (unmarked bands). docx4j leaves a text-anchored notBeside
  frame in the flow without its w:h or w:w (one line, not 100pt): a docx4j lead. docx4j's writer change committed
  a6b9845cf (Fable-reviewed); the review found r97 stacking an overlapping pair of marked drawings in one paragraph
  (V 0 and 0, H 0 and 150), which Word bands together (bandWith's measurement): for the fork.
  Round cr050-overlap (`build_overlap.py`, 2026-11-18, Jason "stage the allowOverlap round"): where two drawings of a
  paragraph would overlap and either says allowOverlap="0" (o03: the first only), Word moves the later one right until
  it clears (x 236 = the first's right edge), at its height, the band unchanged; page-relative too (o05); its save keeps
  the stated offset. In two paragraphs (o04) the second is below the first band, not overlapping, not moved. Not
  measured: a move left, down, or the distances in the clearance. docx4j writes docx4j:allow-overlap="0" (04608a440);
  the move is the fork's (fop/CR-050 section 16).
  Round cr050-overlap2 (`build_overlap2.py`, Jason "yes stage"): the later drawing goes to the earlier's right edge if
  it fits, whichever side it overlaps from (d01); else to its left edge (r01); else below it, at its foot and its own
  stated x, the band then to its foot (r02); flush, no distL/distR in the clearance (t01 to t03). Column or page as
  the bound for "fits": not separated.
  Round cr050-fits (`build_overlap3.py`, Jason "do the column-or-page probe"): the bound is the page, not the column
  (cp01 right to 436-536 past the column's 508 rather than left within it; cp02 right; cp03 left to 8); order as
  before.

## 6. The review

A Claude Fable 5.1 subagent reviewed the change before the commit, at Jason's word ("you implement, fable reviews").
Read-only; no blocker. Applied:
- the main document's fallback (§1) had taken any cache at the same id: ids are each part's own, so a header's dangling
  relId (15 in the corpus, phase 0 §4) could draw another diagram's cache. Now only where the host has no relationship
  of that id at all, and only a cache of this diagram (a shape's `modelId` one of the data's points'), else
  `cache_missing`; tested both ways (`SmartArtFoTest`);
- the unit test's alignment could absorb a shift of the whole drawing. It is now bounded where Word's frame is the
  extent's size (65 diagrams, all within 0.24pt, one step of Word's grid; the test fails under 50 checked), and
  `SmartArtFoTest` asserts the shapes' coordinates by both routes;
- `render.effect.shape_text` was asked of every shape with a `dsp:txBody`, which Word writes on shapes with no text
  (165 of the oracle's 1,963): now of a shape whose runs hold text;
- `render.smartart.no_engine` is now only a diagram with no cache (or one its data names and the package lacks); a
  missing data part or an unreadable cache is `render.smartart.broken`;
- the visitor catches a failure in the diagram as the XSLT does, and goes on;
- the colours are checked for the two named departures too.

Noted, not changed: 25 of the 255 diagrams (20 of sa20's 24) are set aside until phase 2, so turned shapes are checked
by the gallery's turned layouts and sa20's placement assertion; a nested `dsp:grpSp` has no oracle (none in the
gallery, the probes or the corpus' caches) and shares CR-080's group walk; `InspectWalk.smartArt` locates the cache
from the host's relationships only, so for an sa31-style file the text model finds no cache where the FO draws one
(CR-087 D4 points it at `DiagramRef`).
