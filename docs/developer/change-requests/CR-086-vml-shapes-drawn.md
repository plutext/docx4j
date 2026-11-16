# CR-086: VML shapes drawn in PDF and HTML - the preset elements, `v:shape` by shapetype and by path, fills and strokes, text boxes' shapes, horizontal rules and groups

Copyright 2026, Plutext Pty Ltd. / This file is part of docx4j.

Status: ACCEPTED 2026-11-16 (Jason: "CR-086 (VML) D1 to D12 As recommended"): D1 to D12 as recommended (§8); D13 (phase
1's finding) decided as recommended 2026-11-16 (Jason: "D13 as recommended"). Phase 0 done 2026-11-16 (the survey's VML pass (c) in for 92% of the catalogue); phase 1 done
2026-11-16; phase 2 done 2026-11-16; phase 3 done 2026-11-16; phase 4 done 2026-11-16; phase 4a done 2026-11-16 (top and bottom in the body); phase 4b done 2026-11-17 (headers and footers, on fop/CR-048);
phase 4c (a mode 15 header's or footer's wrapped shape) done 2026-11-17; phase 5 (HTML) done 2026-11-16; phase 6
(CHANGELOG, Getting Started, the register) done 2026-11-17: CR-086 complete.
Proposed 2026-11-16, drafted on Jason's word ("draft the VML CR"). It is the "later CR" that CR-080 D6 called
for (decided 2026-11-10: "a later CR, once the load survey's counts (queued) are in"); the counts are in (§4). Read
against docx4j 4a1d3cc04 (VERSION_17_3_7), the load survey of 2026-11-11 (3,242,806 documents) and the specifications
in §12. Nothing is built. Phase 0 is a Word measurement through the word-bridge, with purpose-built probes only.

Owner: Jason Harrop. Drafted with Claude Fable 5.1.

## 0. Summary

docx4j draws a DrawingML shape as Word does (CR-080), and a VML WordArt (CR-083 phase 4). It draws no other VML shape.
A `v:rect`, `v:roundrect`, `v:oval`, `v:line`, `v:polyline`, `v:arc`, `v:curve`, or a `v:shape` with a shapetype or a
path of its own, has no fill and no stroke in the PDF; most are not written at all, and the XSLT leaves the comment
"TODO: handle w:pict containing other than ./v:shape/v:imagedata". A VML text box has its text, a solid default border
and no fill. A VML horizontal rule (`v:rect o:hr`) is lost. In HTML a VML text box is lost whole, text included.

Word reads VML only where no DrawingML is written. Under CR-051's word mode docx4j reads the DrawingML Choice wherever
there is one (`McSelection.PREFER_CHOICE_DEFAULT` is `wps wpg wpc` since CR-080 D13: `McSelection.java:97`), so this
CR is about VML that is the document's own: documents from Word 2007 and earlier, from Word in compatibility mode 12,
and from other producers (CR-080 D6). The load survey counts it outside any `mc:Fallback`: 177,014 documents with a
VML picture frame, 74,269 with a VML text box, 70,006 with a `v:rect`, 29,258 with a `v:line`, 21,759 with a straight
connector (§4).

This CR draws them as Word does. The geometry is CR-083 phase 4's VML engine, `VmlShapes` and `VmlGeometry`
(`org.docx4j.model.shapes`), extended from `v:shape` to the preset elements and to a shape whose geometry Word holds
as a built-in shapetype. The painting is CR-080's `ShapeRenderer` in docx4j-chart-render, given a public entry that
takes a geometry and a DrawingML fill and line, as `WordArtRenderer.drawVml` already takes a geometry
(`WordArtRenderer.java:721`). VML's own paint (`v:fill`, `v:stroke`, `v:shadow`) is mapped to DrawingML where Word
draws the two the same, measured, and drawn by code of its own where VML has what DrawingML hasn't. The drawing goes
into the FO as SVG under the shape's text, and into HTML as CR-080 phase 5 writes a shape. Phase 0 measures Word.

## 1. What docx4j does today (read from the code at 4a1d3cc04)

### 1.1 The engine CR-083 phase 4 built, used for WordArt only

- **`VmlShapes`** (`docx4j-core/src/main/java/org/docx4j/model/shapes/VmlShapes.java:58`) resolves a `v:shape`
  against its `v:shapetype` as Word does: the last shapetype of its `type`'s id before it in its part, groups included
  (`Index`, :68), each attribute the shape doesn't give taken from the shapetype (`Resolved`, :240). Where the part
  defines none and the id is Word's own form `#_x0000_tNNN`, Word's own definition is taken (`builtIn`, :211; CR-083
  D33), read from `word-wordart-shapetypes.xml` in `docx4j-core/src/main/resources/org/docx4j/model/shapes/`: the 40
  WordArt types, 136 to 175, and no other. `resolve` takes a `CTShape` only (:165, :176): a `v:rect`, `v:oval` or
  another preset element has no entry. `Resolved` gives `isFilled` (:377), `isStroked` (:385), `strokeWeightPt`
  (:393), the geometry's `definition()` (:369) and `isTextPath` (:361, CR-083 D31).
- **`VmlGeometry`** (`VmlGeometry.java:70`) evaluates `v:formulas` and `v:path` (Part 4 §19.1.2.4's 18 operations and
  §19.1.2.14's commands) in `coordsize` and gives `ShapeOutlines` at the shape's size in points (`outlines`, :212):
  each `e`-delimited set an outline with its `nf`/`ns` flags, and the text box rectangle. Bounded as CR-080 D10 bounds
  DrawingML: 128 formulas (:73), 1 MiB of text, 8,192 commands, 256 sub-paths (:64-66); past a limit or unreadable it
  gives the box with `render.shape.over_limit` or `render.shape.bad_geometry` (:221-226). Its default `coordsize` is
  Word's 21,600 (:79), and its rules for what the standard leaves open are stated in its javadoc. Its result is the
  type `ShapeRenderer` paints (`ShapeOutlines.java:38`, `ShapeOutline.java:30`), so a VML geometry can go where a
  DrawingML one goes. It was written "so that CR-080 D6's later CR (VML shapes) reuses it" (CR-083 §6, phase 4).
- **`VmlWordArt`** (`VmlWordArt.java:60`) maps VML paint to DrawingML for the WordArt renderer: `v:fill` to
  `a:noFill`, `a:solidFill` (with `opacity` as alpha) or `a:gradFill` (`gradient` linear with Word's angle rule,
  `gradientRadial` as a `circle` path; `colors`, `focus` and `method` read), and `tile`, `pattern` and `frame` drawn
  in their colour and reported (`fill`, :257); `v:stroke` to `a:ln` (weight, colour, opacity, `dashstyle` presets
  (:403), join, cap; a compound `linestyle` drawn single and reported; `outline`, :377); `v:shadow` to copies of the
  glyphs (`shadows`, :427). `VmlColours.rgb` (`VmlColours.java:43`) reads VML's colour forms (named, system,
  `#RRGGBB [n]`, `fill darken(n)`). These are written for text; the VML shape needs the same mapping for its geometry.
- **In the FO**, `FOShapes.vmlWordArt` (`docx4j-export-fo/src/main/java/org/docx4j/convert/out/fo/FOShapes.java:164`)
  draws a `w:pict` or `w:object` whose `v:shape` is WordArt, placed by the VML picture container
  (`FOTextBoxes.createVmlPictureContainer`, `FOTextBoxes.java:172`) or in its line. `FOShapes.vmlGroup` (:258) draws
  a `v:group` holding WordArt: its WordArt and pictures at their boxes through `coordsize` and `coordorigin`
  (`members`, :327); every other member, and a turn or flip of the group, is reported `render.shape.vml` (:267, :340,
  :358-359) and not drawn. A group with no WordArt returns null, "for CR-080 D6's CR" (:254).
- **In HTML**, `HtmlShapes.vmlWordArt` (`docx4j-core/src/main/java/org/docx4j/convert/out/html/HtmlShapes.java:192`)
  writes the same SVG in a box in its line, through the `ShapeDrawer` service (`ShapeDrawer.java:41`), whose
  `drawVmlWordArt` takes a `ShapeOutlines` (:100). `ShapeDrawer.draw` (:50) takes a `wps:wsp`, `wpg:wgp` or `wpc:wpc`
  and nothing VML.

### 1.2 A plain VML shape in the FO: what is drawn, what is lost, what is logged

- **The visitor** (`AbstractVisitorExporterGenerator.java:524-547`, docx4j-core): a `w:pict` with a `v:textbox` goes
  to the pict writer (`AbstractPictWriter.WRITER_ID`); any other is taken for a picture, `createImage(IMAGE_E10)`. The
  FO generator's E10 branch (`FOExporterVisitorGenerator.java:685-703`) tries VML WordArt first
  (`XsltFOFunctions.createVmlWordArt`), then `WordXmlPictureE10.createXslFoImgE10`, which logs "Couldn't find
  imageData!" at error level and returns null where there is no `v:imagedata` (`WordXmlPictureE10.java:203`); the
  visitor then warns "Couldn't render w:pict content (no textbox, no image)" (:538) and writes nothing. So a `v:rect`,
  `v:roundrect`, `v:oval`, `v:line`, `v:polyline`, `v:arc`, `v:curve`, a `v:shape` with an `o:spt` or a `v:path`, and a
  horizontal rule (`v:rect o:hr`, named in the comment at :536) are all lost, each with two log lines. `vmlShape`
  (:710) already finds any `VmlShapeElements` but a shapetype, so the dispatch can reach them.
- **A `w:object`** (:552-585): a `v:group` holding WordArt is drawn; a shape with `v:imagedata` is a picture; anything
  else is "nothing to render" at debug level.
- **The XSLT** (`docx2fo.xslt:648-700`): `v:shape/v:imagedata` is a picture (:651); a text path or a `v:group` is
  WordArt (:663); `v:shape/v:textbox` (:668) and `v:rect/v:textbox` (:681) are text boxes through
  `XsltCommonFunctions.toNode`; everything else writes the comment "TODO: handle w:pict containing other than
  ./v:shape/v:imagedata" and the message writer's `notImplemented` (:695-697). A `v:roundrect` or `v:oval` holding a
  text box falls there too: its text is lost by this route, where the visitor's `getTextBox` finds it. `w:object`
  (:712-733) is the same but for text boxes.
- **Nothing reads a VML shape's paint.** No file in docx4j-export-fo or in docx4j-core's `convert.out` or
  `model.images` calls `getFillcolor` or `getStrokecolor`; the only readers are `VmlWordArt` (§1.1).

### 1.3 A VML text box's shape

- `FOPictWriterAbstract` (`docx4j-export-fo/.../FOPictWriterAbstract.java`) takes the first `VmlShapeElements` of the
  `w:pict` (:108-123), its `v:textbox` (:125-141; "Couldn't find v:textbox in w:shape" otherwise), and builds the
  container `WordLayoutFixups.anchorTextBox` places (`textBoxNode`, :229-256): position, size, insets, half the
  stroke (`FOTextBoxes.vmlStrokePt`, `FOTextBoxes.java:424`).
- Its border is `setBorders` (:287-292): the four `border-*-style` set to `solid` unless `stroked="f"`, with no width
  and no colour, so FOP's defaults. `strokeweight`, `strokecolor`, `v:stroke`'s dash, and the shape's geometry (a
  `v:roundrect`'s corners, a `v:oval`) aren't drawn. `fillcolor` and `v:fill` aren't read: the box has no fill.
- The one measured rule is the stroke's share of the inset (17.3.1); CR-083 phase 4b added the margin-relative hint
  (`HINT_ANCHOR_MARGIN_Y`). The register's open VML text-box items are layout (vertical text, wrap coordinates, the
  vertical origin): not this CR's.

### 1.4 A VML picture (`o:spt` 75, `v:imagedata`)

The picture route (`WordXmlPictureE10`, `XsltFOFunctions.createVmlPicture` :335, `anchorVmlPicture` :389) draws the
picture at its box and places it; CR-084 drew its colour adjustments. Its frame isn't drawn: a `strokecolor` or
`v:stroke` round a VML picture, which Word draws as a line round it, is lost. (CR-081 phase 2 drew a DrawingML
picture's frame, `ShapeRenderer.pictureFrame`, :380.)

### 1.5 HTML

`HTMLExporterVisitorGenerator.java:188-197`: a `w:pict` is a picture or nothing, with the warning "Couldn't render
w:pict content (no image; VML textboxes are not supported in HTML output)". So a VML text box's text is lost in HTML,
by both routes (`docx2xhtml-core.xslt:430-449` has the same three branches as the FO's and the same TODO), where a
DrawingML text box has had its text over its drawing since CR-080 phase 5.

### 1.6 Two readers of a VML length disagree

`FOTextBoxes.vmlStrokePt` (:424) reads a bare `strokeweight` as points, and one of 100 or more as EMU;
`VmlShapes.length` (:421) reads a bare number as pixels at 96 an inch (0.75 pt), as Part 4 says. Word's own
`strokeweight` carries its unit. Phase 0 probes a bare number and the CR settles on one reader (D11).

## 2. What Word does (known; phase 0 measures the rest)

- Word draws a VML shape from its shapetype's `path` and `formulas`, not its `o:spt`: a shapetype carrying only its
  `o:spt` draws nothing (CR-083 D6, measured on WordArt). A shape whose `type` is `#_x0000_tNNN` with no shapetype of
  that id before it in its part is drawn by Word's built-in definition of NNN (CR-083 D33, cr083-phase7; measured for
  136, 144 and 154). Whether Word holds a built-in definition for every `MSOSPT` number, and draws an undefined
  `#_x0000_t4` as a diamond, is unmeasured; phase 0 harvests and probes it (D2).
- A shapetype's `path` is Word's; the preset elements (`v:rect`, `v:oval`, ...) have no path in the markup. Word
  writes its rectangles as `v:rect`, its rounded rectangles as `v:roundrect` (with `arcsize`), its ellipses as
  `v:oval` and its lines as `v:line` (expected from its saves; phase 0's harvest shows what it writes for each
  AutoShape).
- A shape's shapetype is the last of its id before it in the part (CR-083 phase 4b); a shape's `style` placement
  properties are its own, not inherited (Part 4 §19.1.2.23's list; `VmlShapes:40-47`).
- `coordsize` absent or 0 is 21,600 (CR-083 phase 4, wv43-14, -15). VML fills are even-odd on WordArt (CR-083 phase 4
  findings §1.1); on shapes, expected the same (CR-080 phase 2 found DrawingML's even-odd).
- A VML gradient runs from `color2` at its `focus` to `color` at its ends, blended by Word's curve unless `method` is
  `none` (CR-083 phase 4 findings §10); a `v:shadow` is a copy under the glyphs, offset by its `offset` (CR-083 D19).
  Whether a shape's shadow is the same copy of its outline is for phase 0.
- VML's defaults: `filled` and `stroked` true, the fill white and the stroke black at 0.75 pt (Part 4; `VmlShapes:393`
  takes 0.75 pt where no weight is stated; `VmlWordArt.fillColour` :249 takes white). Whether a `v:line` is filled by
  default (a line has no area) and what Word draws for `v:polyline` with `filled` on are for phase 0.
- Office's notes: `master` present means true, and `chromakey` and `opacity` on a shapetype aren't supported
  ([MS-OI29500] 2.1.1809); `v-text-align` and the `textpath` rules (2.1.1812) are CR-083's.
- Painting order in a paragraph is document order in FOP (CR-080 §5.4): VML's `z-index` and `mso-position-*` are
  placement, and `WordLayoutFixups` already places the VML container behind or in front (CR-083 phase 4's routes).

Phase 0 measures these on Word 365 (the VM, 2608) through the bridge.

## 3. Sources

### 3.1 In docx4j

| Piece | What it gives this CR | What this CR adds |
|---|---|---|
| `VmlShapes`, `VmlGeometry` (CR-083 phase 4) | Shapetype resolution, Word's built-in lookup, the formula and path evaluator, the limits, `ShapeOutlines` | Resolution for the preset elements (no shapetype); geometry for `v:rect`, `v:roundrect` (`arcsize`), `v:oval`, `v:line` (`from`, `to`), `v:polyline` (`points`), `v:arc` (`startangle`, `endangle`), `v:curve` (`from`, `control1`, `control2`, `to`); Word's built-in shapetypes beyond 136 to 175 (D2) |
| `VmlWordArt.fill`, `.outline`, `.shadows`, `VmlColours` | VML paint as DrawingML objects, measured on WordArt | Lifted into a shared `VmlPaint` in `org.docx4j.model.shapes`, so WordArt and shapes read one mapping; arrowheads, custom dash arrays, compound lines and the fill kinds WordArt reported (D3) |
| `ShapeRenderer` (CR-080, CR-081) | Fills (solid, gradient, pattern, picture), lines (dashes, caps, joins, compound bands `band` :1458, arrowheads `head` :1560), turns, groups, SVG | A public entry taking a `ShapeOutlines` with a fill and a line, as `drawVml` takes one for WordArt (D3); today `draw` computes the outlines from the `spPr` itself (:245) and `paintShape`, `Fill` and `Line` are private (:261, :1080, :1219) |
| `FOShapes`, `FOTextBoxes`, `XsltFOFunctions`, `WordLayoutFixups` | The VML container and its placement (page, margin, column; behind and in front; in a cell; margin-relative), the group's member mapping | The drawing as the container's first child, as `FOShapes.addWordArt` does; the group's other members drawn |
| `HtmlShapes`, `ShapeDrawer` | The box in its line, the service to chart-render | A VML entry on the service; a VML text box's text over its drawing |
| `FOPictWriterAbstract` | The VML text box's container and insets | The drawing in place of `setBorders` (D4) |

### 3.2 Specifications and Word's data

- ISO/IEC 29500-4 §19.1 VML and §19.2 Office drawing (the `o:` attributes: `spt`, `hr`, `connectortype`, `extrusion`).
- [MS-ODRAW] §2.4.24 `MSOSPT`, the shape type numbers `o:spt` uses, for the names table (D2 (b)'s cross-check and
  the gap report's names). Written from the specification, not from POI's `ShapeType` (CR-080 D6; Jason,
  2026-11-09). POI's table is at most a cross-check: it carries no 100, 201 or 202.
- Word's own shapetype definitions, harvested through the bridge as CR-083 D16 harvested the 40 WordArt types (D2).
  CR-083 phase 7 findings §11 (Jason, 2026-11-15) settled the copyright question for the 40: "functional geometry,
  which Word writes into every document holding legacy WordArt"; ECMA-376 Part 4 has the vocabulary but not the
  definitions. The same reasoning covers the other types, each of which Word writes into every document holding
  such a shape in mode 12. `CR-080-notes/licence-notes.md` governs copied code; none is copied here.

### 3.3 Not used

POI's `DrawShape`, `HSLF` and `ShapeType` (CR-080 §3.1); docxide-pdf (CR-080 D8: a cross-check at most; its roadmap
names "VML shapetype-to-preset mapping" as open, CR-083 §3); LibreOffice as a black-box oracle only (CR-080 D11).

## 4. Corpus facts (the load survey, 2026-11-11; 3,242,806 documents)

`/home/jharrop/fidelity-cc/owed/2026-11-12/docs-load-survey-cr080-081-084.json`, keys `cr080.vml.*`, each
`[documents, occurrences]`, counted only outside an `mc:Fallback`: the VML Word reads. One key,
`cr080.vml_in_read_fallback.v:rect`, has 1 document.

| VML | Documents | Occurrences | Of 3,242,806 |
|---|---|---|---|
| `v:shape` spt 75 (picture frame) | 177,014 | 958,058 | 5.46% |
| `v:shape` spt 202 (text box) | 74,269 | 666,456 | 2.29% |
| `v:rect` (includes `o:hr` rules) | 70,006 | 523,555 | 2.16% |
| `v:line` | 29,258 | 396,789 | 0.90% |
| `v:shape` spt 136 (WordArt, CR-083) | 23,477 | 70,023 | 0.72% |
| `v:shape` spt 32 (straight connector) | 21,759 | 142,367 | 0.67% |
| `v:shape` spt (none) | 14,407 | 599,424 | 0.44% |
| `v:shape` spt 201 (host control) | 10,434 | 13,781 | 0.32% |
| `v:roundrect` | 5,508 | 31,423 | 0.17% |
| `v:oval` | 5,323 | 40,616 | 0.16% |
| `v:shape` spt 100 | 4,135 | 51,126 | 0.13% |
| `v:shape` spt 13 (right arrow) | 1,089 | 4,045 | |
| `v:shape` spt 34 (bent connector) | 1,026 | 4,262 | |
| `v:shape` spt 67 (down arrow) | 900 | 4,799 | |
| `v:shape` spt 176 (flowchart alternate process) | 879 | 2,749 | |
| `v:shape` spt 144 (WordArt arch) | 782 | 1,035 | |
| `v:shape` spt 5 (triangle), 109 (flowchart process) | 762, 758 | 2,847, 5,844 | |
| `v:polyline` | 467 | 5,115 | |
| `v:shape` spt (custom type) | 394 | 7,748 | |
| `v:curve` | 10 | 16 | |
| `v:arc` | 1 | 1 | |

- 313 keys in all; 306 `o:spt` values. Every number from 0 to 301 occurs; 203 to 301 are 1 or 2 documents each (a
  test suite enumerating them, most likely). The 40 WordArt types, 136 to 175, are 27,200 documents together, 23,477
  of them type 136 (Word's text watermark; CR-083).
- `v:shape` with an `o:spt` is 1.6 to 3 times `v:rect` for its one type only because 75 and 202 are Word's picture
  and text box, both already handled for their content (§1.3, §1.4); what this CR adds to them is their fill and
  stroke. Past those, `v:rect` and `v:line` are the reach: 99,264 documents between them.
- `spt=(none)`, 14,407 documents and 599,424 shapes: a `v:shape` whose `o:spt` sits on its shapetype only, or
  nowhere, so its kind isn't known from the key. Word writes a shape that way (`type` only, the spt on the
  shapetype); so does a freeform with its own `path`. Phase 0 can't resolve them from the survey.
- For comparison, DrawingML: `cr080.wps:wsp` 525,708 documents, `wpg:wgp` 82,260, `wpc:wpc` 4,643, connectors
  156,027. VML's reach is a fifth of DrawingML's by document, and these are documents whose shapes draw nothing today.

**What the survey can't tell** (asked of it only what CR-080 D6 named): the fill kinds (`v:fill type`), the strokes
(`dashstyle`, `linestyle`, arrows), shadows and `o:extrusion`; `v:group` and what it holds; which element holds a
`v:textbox` and whether it has a fill; `o:hr` among the rectangles; whether a shape is inline or positioned, and in a
header; the document's compatibility mode; which `spt=(none)` shapes have their own `path`; how many spt 75 pictures
have a stroke. Phase 0 asks the portfolio for a VML pass (c) over the same catalogue for these (§10), and builds its
probes from the standard's vocabulary meanwhile, as CR-080 did.

The four fidelity corpora (557 documents) were chosen for text. Their own VML (not a Fallback) is text boxes and
pictures; the register's VML items are all text-box placement (`vml-box-vertical-origin`, the ledgers' layout-flow
and wrapcoords items). None holds a `v:roundrect`, `v:oval` or `v:line` outside a Fallback (grep of the parts,
2026-11-16: the two test fixtures that do are `document_altContent.xml` and `2010-mcAlternateContent-in-header.xml`,
both Fallbacks). So the corpora gate this CR's text-box phase (phase 3) and barely its others; the probes are the
oracle.

## 5. Approach

1. **Geometry in docx4j-core** (`org.docx4j.model.shapes`, beside `VmlShapes` and `VmlGeometry`, as CR-080 D2 and D5
   put the code). `VmlShapes.resolve` takes any `VmlAllShapeAttributes` element (`CTRect`, `CTRoundRect`, `CTOval`,
   `CTLine`, `CTPolyLine`, `CTArc`, `CTCurve`, `CTShape`, `CTImage` implement it); a preset element's `definition()`
   is a path written from its own attributes (`v:roundrect`'s `arcsize`, `v:line`'s `from` and `to`, `v:polyline`'s
   `points`, `v:arc`'s angles, `v:curve`'s control points), in a `coordsize` of its own, so that `VmlGeometry`
   evaluates every kind the same way. A `v:shape` with a `type` Word's form and no shapetype takes Word's built-in
   definition from a resource that grows from the 40 WordArt types to every type phase 0 harvests (D2). A `v:shape`
   with neither path nor shapetype draws nothing, as Word does (CR-083 D6), and is reported.
2. **Paint in docx4j-core** (`VmlPaint`, lifted from `VmlWordArt`): `v:fill`, `fillcolor`, `opacity` to a DrawingML
   fill; `v:stroke`, `strokecolor`, `strokeweight` to `a:ln` with its dash, join, cap and arrowheads (VML's `block`,
   `classic`, `oval`, `diamond`, `open` with `startarrowwidth`/`-length` and the end's, to DrawingML's `triangle`,
   `stealth`, `oval`, `diamond`, `arrow` and the sizes Word draws, measured); `v:shadow` to the shape's outline
   copied and filled, as Word draws a WordArt's (CR-083 D19), measured on shapes. What has no DrawingML counterpart is
   drawn by code of its own in chart-render, or reported (D3): `frame` fills, `tile` and `pattern` with a picture,
   a custom `dashstyle` array, a compound `linestyle`, a `perspective` shadow, `o:extrusion`.
3. **Drawing in docx4j-chart-render**: `ShapeRenderer.draw(ShapeOutlines, fill, line, w, h, turn, pictures)`, public,
   the body of today's private `paintShape` with its even-odd fills, bands and arrowheads; a VML group through
   `FOShapes.members`' mapping, flattened into one drawing as `drawGroup` does a `wpg:wgp` (its turn and flip composed
   as CR-080 phase 3 measured for DrawingML, measured again for VML).
4. **Into the FO** (both routes, visitor and XSLT): the drawing is the first child of the VML container
   `FOTextBoxes.createVmlContainer` builds (text box) or `createVmlPictureContainer` (positioned shape), under the
   text, as `FOShapes.addWordArt` places WordArt; an inline shape an `fo:instream-foreign-object` in its line, as an
   inline VML WordArt is (`FOShapes.java:206-220`). A VML text box's `setBorders` goes; its drawing takes its place
   (D4). A VML picture's frame is drawn round the picture as a DrawingML picture's is (CR-081 phase 2). A horizontal
   rule is a rectangle with Word's rule for `o:hrpct`, `o:hralign`, `o:hrstd` and `o:hrnoshade` (D5).
5. **HTML**: the same SVG in a box in its line (`HtmlShapes`), a VML text box's paragraphs over it as a DrawingML
   shape's are (CR-080 phase 5), through a VML entry on `ShapeDrawer` (D7).
6. **Gaps reported, not silent** (CR-080 D9): `render.shape.*` codes once a drawing, through the message writer and
   the log line the gate counts. `render.shape.vml` is retired (D6).

## 6. Phases

- **Phase 0, the oracle and the counts.**
  - **The harvest** (D2): a word-bridge script, as CR-083 D16 (a)'s, in a mode-12 document: every AutoShape Word's
    object model offers (`Shapes.AddShape` over `MsoAutoShapeType`), a line, each connector kind (`AddConnector`), a
    freeform (`BuildFreeform`), a text box (`AddTextbox`), a picture, a rectangle made a horizontal rule by Word's own
    command if the model allows it; saved as docx and PDF. From the save: the element Word writes for each (a
    `v:rect`, a `v:roundrect`, a `v:oval`, a `v:line`, or a `v:shape` with a `v:shapetype`), the shapetype's `o:spt`,
    `path`, `formulas`, `adj`, `handles` and `textboxrect`, harvested by `o:spt` (`MsoAutoShapeType`'s order isn't
    `MSOSPT`'s, as CR-083 found), into `CR-086-notes/shapetypes-word.xml`. From the PDF: Word's drawing of each at its
    default. The Word VM session writes the script and Jason installs it (minutes of his time; CR-083 D16).
  - **The probes** (`CR-086-notes/build_vml_shapes.py`, from `CR-083-notes/build_vml.py`'s form and
    `CR-080-notes/build_shapes.py`'s sets): one probe to a page, each shape positioned absolutely at (180 pt, 252 pt)
    with no wrap so that its frame in the PDF is known exactly, in mode 12 (what Word 2007 wrote), with a copy of one
    file in mode 15 to see whether the mode changes the drawing. Valid against the transitional schemas and the VML
    schemas (`CR-081-notes/check_probes.py`, extended by CR-083 for VML). Sets:
    - each preset element at 144 by 72 and 100 by 100 pt, filled and stroked; `v:roundrect` at four `arcsize`
      values; `v:line` in each direction; `v:polyline` open and closed, `filled` on and off; `v:arc` over four angle
      pairs, each way round; `v:curve`;
    - `v:shape` with each harvested shapetype at its default `adj` and with each adjust value moved, as CR-083's wv42;
      the same type as `#_x0000_tNNN` with no shapetype in the part (D2's question), and with a shapetype carrying
      only its `o:spt`;
    - `v:shape` with its own `path`: each command, `qx`/`qy`, `nf`/`ns` sets, `textboxrect`, `limo`; a shape's own
      path over its shapetype's; `coordsize` and `coordorigin`;
    - fills: `fillcolor` in each colour form, `opacity`, `v:fill` of each `type` (`gradient` with `angle`, `focus`,
      `colors`, `method`; `gradientRadial` with `focussize` and `focusposition`; `pattern` and `tile` with a picture,
      `aspect`, `size`, `origin`; `frame`), `filled="f"`, a fill on a `v:line`;
    - strokes: `strokeweight` with each unit and bare (§1.6), `strokecolor`, `opacity`, each `dashstyle` preset and
      a custom array, each `linestyle` at three weights, `joinstyle`, `endcap`, `miterlimit`, and the six arrow types
      at each width and length on each end, on a line and on a curve; `stroked="f"`;
    - `v:shadow` of each `type` with `offset`, `offset2`, `color`, `color2`, `opacity`; one `o:extrusion` (to record
      Word's flat or 3-D drawing; drawn flat, D9);
    - text boxes: a `v:shape` (spt 202), `v:rect`, `v:roundrect` and `v:oval` each with a `v:textbox`, filled and
      stroked, with and without `inset`, and the text's place read from the glyph, as CR-080's text rectangles were;
    - horizontal rules: `v:rect o:hr` with `o:hrpct`, `o:hralign`, `o:hrstd`, `o:hrnoshade`, a `fillcolor`, as Word's
      Borders and Shading dialog writes them;
    - groups: two levels, `coordsize` and `coordorigin` on each, a child's `left` and `top` in group units, a turned
      and a flipped group, `fillcolor` on the group, a group in a `w:object`;
    - connectors: `o:connectortype` straight, elbow and curved with their shapetypes, stored geometry only;
    - placement: inline, absolute to page, margin and text, `z-index` negative, in a header, in a table cell, turned
      and flipped;
    - a host control (spt 201) with and without `v:imagedata`, an `o:ink` shape, an OLE shape, to see what Word draws
      (expected: the picture or nothing; D10).
    About 650 probes in 14 files. Word's PDFs are read as numbers with `CR-080-notes/pdfpaths.py` through a reader
    from `read_shapes.py` (each probe's fills and strokes in the shape's frame, their colours, widths, caps, joins,
    dashes and alpha; shadings; pictures), then the raster.
  - **The counts**: the survey's (§4), and the VML pass (c) asked of the portfolio for what it can't tell.
  - **Findings** in `CR-086-notes/phase0-findings.md`, with a §5 of what they change in phases 1 to 4, for Jason.
  - **Gate:** probes and Word's PDFs on the share, the numbers committed; the harvested definitions committed with
    their provenance comment, as `word-wordart-shapetypes.xml` has one.
  - **As built, round 1** (2026-11-16, Jason: "do CR-086 phase 0"): `CR-086-notes/build_vml_shapes.py` (on CR-083's
    `build_vml.py` packages), `probes.tsv`; set `cr086-phase0`, 13 files, 303 probes, staged and ordered through the
    portfolio: vs10 the preset elements (40; `v:line`, `v:polyline` and `v:curve` in the page-points form and the
    margin form, since which one Word writes is the harvest's to show), vs11 paths (33), vs12 D2's question, a type
    `#_x0000_tNNN` with no shapetype in the package for 12 built-in numbers and 9999 (20), vs13 fills (40), vs14
    strokes (79), vs15 shadows (15), vs16 text boxes and picture frames (20), vs17 horizontal rules (14), vs18 groups
    (11), vs19 placement (16), vs20 host control and ink (4), vs21 eight in mode 15, vs22 three in a header. All pass
    CR-083's `check_wordart.py` (ECMA transitional and VML schemas; `v:arc` takes `startAngle`/`endAngle`, camel case,
    as the schema and docx4j's `CTArc` have them). `CR-086-notes/read_vml_shapes.py` reads Word's PDFs into
    `phase0-word.json` and `.tsv` through CR-080's `read_shapes.py`, in the frame at (180, 252). The harvest
    (`legacy-shapes`: every `MsoAutoShapeType` in modes 12 and 15, lines, connectors, freeforms, a text box, a
    picture, a canvas, a group, a horizontal line) is asked of the Word VM session through the portfolio, with the
    survey's VML pass (c); round 2 (each harvested type at its defaults and with its adjust values moved, connectors)
    is built from it.
  - **Ran** (2026-11-16): cr086-phase0 stopped at vs11-paths (Word's SaveAs opened Save As: one of vs11-28 to -33
    stops Word saving a docx); cr086-phase0b, on the bridge that answers that dialog with Cancel and still makes the
    PDF, ran the rest, all silent. The harvest (cr086-phase0a, `legacy-shapes`) ran clean: `harvest_shapes.py` gives
    `CR-086-notes/shapetypes-word.xml`, 140 types, and `harvest-word.tsv`. Round 1's findings are in
    `CR-086-notes/phase0-findings.md`: among them, Word draws an undefined `#_x0000_tNNN` by its built-in definition for
    every number probed (D2 (a) for the whole range), and a bare `strokeweight` is EMU (D11 settled). Round 2,
    cr086-phase0d (407 probes: every harvested type with no shapetype and with its adjust values moved, connectors,
    the open questions), ran the same day: Word's built-in definition of every harvested type is the one it writes
    (D2 (a) type by type), the default `coordsize` is 1000 for a typeless shape's own path and 21,600 otherwise, a bare
    length is EMU in a stroke weight and pixels in `style`, and Word can't save a docx holding a shape with both its
    own path and a type (findings section 7). The survey's VML pass (c) came in the same day for 235 of 256 shards
    (2,976,620 documents, 0.918 of the catalogue; the rest to follow): findings section 8.
- **Phase 1, the geometry.**
  - `VmlShapes.resolve` for every `VmlAllShapeAttributes` element; the preset elements' paths; Word's built-in
    definitions for every harvested type (D2); a shape with no geometry reported.
  - `VmlGeometry` tested against phase 0's paths: every preset element and every harvested type within 0.1 pt of
    Word's at 100 by 100 pt by CR-080's outline measure (`ShapeGeometryTest`'s), the text box rectangles within
    Word's 1/300-inch grid.
  - Hostile input: a `v:polyline` with a million points, a `v:arc` with angles past 32 bits, a group 100 deep (the
    survey's deepest DrawingML group is 102; `FOShapes.members` stops at 16): each bounded and reported (D8).
  - **Gate:** core-tests; mutants, one rule each.
  - **As built** (2026-11-16, Jason: "start CR-086 phase 1"; "commit phase 1"). `VmlShapes.resolve(VmlShapeElements, ...)`
    takes every element (`Resolved.getKind()`, `getElement()`; the `CTShape` entry kept for WordArt), and
    `Resolved.outlines(w, h)` is any element's geometry, `render.shape.vml_no_geometry` (`ShapeOutlines.none`) where
    Word draws nothing. `VmlPresets` (new, package-private) writes each preset element's path in VML's own path
    language, so `VmlGeometry` evaluates every kind alike: `v:roundrect`'s corners by formulas on `emuWidth` and
    `emuHeight`; `v:line`, `v:polyline` and `v:curve` in EMU from the shape's position (`Definition.units`); `v:arc` as an
    `ae` with Word's clockwise-from-12 angles. `VmlGeometry` gains the default `coordsize` from the caller (1,000 for a
    typeless shape's own path, which also no longer takes its shapetype's `coordsize`), `limo`, `qb` closed by `x` as a
    closed spline, and, from the oracle (findings section 9), `al`, `ar` and `wr` joining an open sub-path in an outline
    (a moveto still in a text path, `Definition.textPath`), `x` leaving the current point at the last point, and an
    unknown command skipped. Word's built-ins: `word-vml-shapetypes.xml` (the 140 harvested types, and 1, 3, 20, 33,
    35 to 37, 39, 40 written from Word's drawings), read beside the WordArt file. Tests:
    `VmlGeometryWordTest` (494 probes of vs10 to vs12 and vs30 to vs33, each read in its own document from
    `shapes/cr086-word.tsv.gz`, written by `CR-086-notes/export_test_paths.py`; 490 within the 0.1 pt, the farthest
    0.027 pt, 4 left to phase 2 as paint), `VmlPresetsTest` (kinds, a line's offsets, the notice, D8's limits: 8,192
    points, a million, coordinates past 32 bits of EMU, angles past 32 bits, a group 100 deep), and
    `OutlineMeasure`, CR-080's measure taken out of `ShapeGeometryTest` for both. Gate: core-tests 2,717, chart-render
    and the FO suite pass; 18 mutants, one rule each (the closed `qb`, `limo`, both `coordsize` rules, the joined arcs,
    `x`'s point, the skipped command, `v:arc`'s angle, sweep and default, `v:roundrect`'s clamp, default and `f`, the
    line's fill and units, the built-ins, the point limit, the notice), all killed. Word shades 27 types with faces their
    shapetypes don't have: held as a known departure until phase 2 draws them (D13 (a)). The text rectangles of a `v:roundrect` and
    `v:oval` text box stay with phase 3 (findings section 5). D2 (c)'s names table: `msospt-names.tsv` (203 names, 0
    to 202, from [MS-ODRAW] 2.4.24 in Microsoft's DOCX of 2025-08-19, by `CR-086-notes/msospt_names.py`; names and
    numbers only), `VmlShapes.typeName`, in the notice's detail. Every built-in has a name; of the 203, 14 have no
    built-in: 0 (custom geometry), 24 to 31 (the old text shapes), 14, 100 and 201 (which [MS-ODRAW] says aren't to be
    used), and 2 (round rectangle) and 18 (seal), which no object-model call makes and phase 0 didn't probe as types
    with no shapetype: a probe for a later round.
- **Phase 2, a single shape drawn.**
  - `VmlPaint`; `ShapeRenderer`'s public entry; arrowheads, dashes, compound lines, shadows as phase 0 finds them;
    Word's shaded faces on the 27 types (D13 (a): written from vs30's and vs31's drawings into a resource by `o:spt`,
    on each shapetype's formulas, painted with the fill modes; `VmlGeometryWordTest`'s `WORD_SHADES` departure then
    removed);
    the FO routes (visitor and XSLT) for every element and `w:object`; HTML left for phase 5 but the service entry.
  - **Gate:** the probes within tolerance (fills and strokes within CR-080's 0.085 pt by the XOR-thickness measure
    where Word draws vectors; colours exact); a fidelity gate against the then baseline: 0 movers expected, since the
    corpora's own VML is text boxes and pictures; events equal but the new codes.
  - **As built** (2026-11-16, Jason: "start CR-086 phase 2"). Core: `VmlPaint` (new, `org.docx4j.model.shapes`, the
    reading lifted from `VmlWordArt`, which now calls it): the fill (`v:fill color` over `fillcolor`, opacity, CR-083's
    gradients) and the line (`v:stroke` over the attributes, the weight drawn at least 0.24 pt, `dashstyle` as
    `a:prstDash` and a custom array as `sysDash`, `linestyle` as `cmpd`, the arrowheads as `a:headEnd`/`a:tailEnd`,
    the join the stroke's, else round, but mitred on a `v:rect`, `v:image` and `v:arc`, the cap the stroke's, else flat)
    as DrawingML's; a picture fill (`VmlPaint.Picture`: tile, pattern, frame); the shadows (`VmlPaint.Shadow`, 808080
    at 2 pt by default, as `VmlWordArt` had them); the codes `render.shape.vml_fill`, `vml_line`, `vml_shadow`,
    `vml_3d`, `vml_not_drawn`. D11: `VmlShapes.strokeWeight` reads a bare weight as EMU, `Resolved.strokeWeightPt` and
    `FOTextBoxes.vmlStrokePt` call it, `VmlShapes.length` keeps a bare style length as pixels. D13 (a): `VmlShades`
    and `word-vml-shades.xml`, the 27 types' faces in VML's path language on each shapetype's formulas, each after a set
    of the path, or a set filled in a mode in place of the fill (195, 196). `ShapeDrawer.drawVml`, the HTML entry
    (phase 5). chart-render: `ShapeRenderer.draw(ShapeOutlines, fill, line, ...)` (D3's entry) and `drawVml`: the
    shadows under the shape, then set by set its fill, Word's faces and its stroke; turned, then mirrored, about the
    box's centre (a `v:line` about its own); a VML line's compound bands at its join and two bands under 2 pt, VML's
    `open` head, a single filled rectangle mitred where no join is stated; face colours truncated as Word's VML ones
    are (`modify(..., truncated)`). FO: `FOShapes.vmlShape` places the drawing as a VML picture is, positioned or in
    its line, in a `w:pict` or `w:object`, by the visitor (`createImage` and a new `createVmlShape` hook on the
    w:object route, null in the base class, so HTML is unchanged) and the XSLT (an `xsl:when` in each template for a
    preset element or `v:shape` with no text box and no picture); not a text box, a picture, an `o:hr` (phase 3), a
    group (phase 4), or a host control's shell (reported, D10). A box of no size is placed by its drawing's bounds; a
    bare style length is pixels.
    Tests: chart-render `VmlShapeRendererTest` (636 probes of vs10 to vs15, vs19-08 to -15 and vs30 to vs33,
    `shapes/cr086-word-drawn.jsonl.gz` from `CR-086-notes/export_drawn.py`): within 0.1 pt and the colours exact but
    eight named (a perspective shadow and an extrusion, not drawn as Word draws them; four curved arrows' tips at 0.103,
    a head on a curve at 0.106, connector 40 at 0.40 in the measure); `VmlGeometryWordTest` compares Word's shaded
    faces with docx4j's mode by mode (68 probes, within 0.005 pt; `WORD_SHADES` removed; the fixture's fills now carry
    their colour); core `VmlPaintTest`; export-fo-tests `VmlShapeFoTest` (both routes). Findings section 10 holds the
    rules the oracle gave.
    Gate: docx4j's own PDFs of the 15 probe files by both routes, read as Word's (`read_vml_shapes.py --out`,
    `export_drawn.py --json --out`, `-Dcr086.pdfDraws`): 633 probes, 0 off Word's, the farthest 0.100 pt, by the
    visitor and the XSLT alike. Fidelity gate b511 (HEAD 87ee3b2c7 plus this, on r91) against b510: 0 movers, events
    equal, every scoreboard byte-identical; the corpora hold no VML shape this route draws (their VML is text boxes,
    pictures, WordArt, groups and rules), and no text box with a bare stroke weight moved, so it shows no regression
    only. Regression: core-tests 2,728, chart-render 155, the FO suite 999, all pass. 28 mutants, one rule each (the
    EMU weight, the thinnest line, the mitred elements, the custom dash, the compound styles, the open head and its
    apex, the arrow sizes, the shadow's colour, offset and stroke, the frame over the fill and its cover, the turn
    then the flip, a line's centre, the filled rectangle's mitre, the bands at the join and under 2 pt, the truncated
    face colours, the set filled in place of the fill, the faces read, a face's mode, no faces on an own path, the
    connectors' mitre, and in the FO the box of no size, the bare style length, the rule and the host control left
    out), all killed by a failing test.
- **Phase 3, text boxes' shapes, pictures' frames and horizontal rules** (D4, D5).
  - The VML text box's drawing under its text, `setBorders` gone; a `v:roundrect` or `v:oval` text box reaching the
    text box route by the XSLT too (§1.2); the VML picture's frame; `o:hr`.
  - **Gate:** the text-box probes' glyphs within 0.5 pt of Word's (CR-080 phase 2's text gate); a fidelity gate,
    movers read: this phase changes every VML text box's border and gives it a fill, so movers are expected, and each
    is read against Word's page (a white box hiding body text is the known risk, §7).
  - **As built** (2026-11-16, Jason: "do CR-086 phase 3"; findings section 11, which corrects section 3 on two points).
    Text boxes: `FOPictWriterAbstract.textBoxNode` draws the element's shape under its text
    (`FOShapes.addVmlTextBoxShape`: phase 2's `ShapeRenderer.drawVml`, its fill, stroke, dash, gradient and shadow), first
    in the container as a DrawingML text box's is, where `setBorders` gave FOP's default border and no fill (the legacy
    routes without WordLayoutFixups keep their debugging border); a box whose text runs down it (`layout-flow:vertical`)
    is unturned, with the drawing, its text turned in a container of its own placed at the inset
    (`FOTextBoxes.turnedText`; cr086-phase3a, below). The text is laid out in the element's text rectangle read in the box less its insets
    (`FOShapes.vmlTextInsets`; findings 11.2): `VmlPresets` gives `v:roundrect` (1 - cos 45 of the radius) and `v:oval`
    (the inscribed square) theirs, and a shapetype's `textboxrect` now counts too. The XSLT routes a text box in any
    element to the text box route, as the visitor does (`v:roundrect`'s and `v:oval`'s were lost). Pictures:
    `XsltFOFunctions.anchorVmlPicture` takes the `w:pict` (the XSLT's `createVmlPicture` a second iterator over it) and
    draws the frame where the shape is stroked (`ShapeRenderer.drawVmlFrame`: the stroke of the picture shapetype's path,
    no fill, no shadow), over a positioned picture in its container; a picture in its line has no frame, but its borders
    in Word 2003's form (`w10:border*`) as the graphic's FO border (`FOShapes.inlineBorders`; cr086-phase3a and -3b,
    below). `VmlGeometry`'s pixel is Word's 1/300 inch (only spt 75 uses one). Rules:
    `FOShapes.vmlRule` (from `vmlWordArt`, which both routes call, so the XSLT's drawable `xsl:when` no longer excludes
    `o:hr`; one with `v:imagedata` stays a picture): a block of its own in its paragraph, `o:hrpct` of the column, aligned
    by `o:hralign`, drawn by `ShapeRenderer.drawVmlRule` (the rectangle's fill and stroke, Word's bevel where `o:hrstd`
    and not `o:hrnoshade`, its size in Word's pixels); `WordLayoutFixups.ruleLines` moves it down its line by the
    paragraph's leading and by its stroke's half (`baseline-shift`), Word putting a rule's line's leading above it.
    Tests: chart-render `VmlShapeRendererTest` with vs16 and vs17 (670 probes, 17 files; vs16-15's shadow and three
    rules' bevels named, vs17-13 not compared: findings 11.3), `docx4jsPdfsPaintWhereWordsDo` (vs17 left to
    `CR-086-notes/rule_lines.py`, the rule's place against the lines either side); core `VmlPresetsTest` (the text
    rectangles, the pixel), `VmlGeometryTest` (the pixel's named values); export-fo-tests `VmlShapeFoTest` (both routes:
    the drawing under the text and no border, the text rectangles, a vertical box, the frame positioned and inline, the
    rules' width, alignment, bevel and line).
    Gate: the text-box probes' glyphs (vs16-01 to -15, vs11-26) within 0.35 pt of Word's by both routes; the picture
    frames (vs16-16 to -20) Word's to 0.01 pt; the rules (`rule_lines.py`) 13 of 14 within 0.5 pt, vs17-13 (in a cell)
    1.7 pt (findings 11.3); phase 2's PDF gate unchanged (633 probes, 0 off). Fidelity gate b512 (HEAD 3b83aea9c plus
    this, r91) against b511: 15 movers (4 up, 11 down), each read against Word's page. Two have words that moved, all
    but 14 of 554 nearer Word's: 6614 (400 words up 1 pt, FOP's default top border gone; 386 nearer) and 4991 (154, its
    callouts' text in their text rectangle; all nearer, +19). The other 13 have no word moved: the harness reads their
    lines otherwise because a text box's stroke is now one path, as Word's PDF draws it, where FOP's four border strokes
    were thin vertical rules its line reader splits at; their line counts came to Word's (174: 1,620 to Word's 1,141;
    11783: 363 to 289 against 275; 7046: 999 to 910 against 920), the parity falling where docx4j's own baselines in
    boxes side by side differ from Word's. Seen as pictures, 11783 and 6614 draw their boxes' fills and frames as Word
    does; in 11783 a grey box now paints over the foot of a box whose text docx4j sets longer than Word (an overflow it
    had before, which Word hasn't). Events: `render.shape.vml_shadow` 68 (12147's perspective shadows, D6), `bcov` +7
    (9454's header arrow, spt 13: its text in the arrow's text rectangle overflows the box, on 7 pages). Regression:
    core-tests 2,730, chart-render 156 (158 with the two tests the mutants asked for), the FO suite 1,004 (10 in
    `VmlShapeFoTest`), all pass. 21 mutants, one rule each (the oval's and the roundrect's text rectangles, the 1/300-inch
    pixel, the text rectangle of the inner box, the text box's drawing, the vertical box turned back, the frame's lack of
    fill, over the picture, in the positioned container and as an inline border, the bevel's `o:hrstd`, colour and order,
    the rule in pixels, `o:hrpct` absent, `o:hralign` right, the leading above and the stroke's depth, the XSLT's text box
    and rule routes, the rule's route), all killed by a failing test; two survived the first run and gained a test each
    (`VmlShapeRendererTest.aPicturesFrameHasNoFill`, `aRulesBevelIsInWordsOrder`).
  - **The departures, measured** (2026-11-16, Jason: "let's look in to the 3 'Departures and gaps', the first two with
    extra probes and the third by rendering to pdf"; findings 11.5). cr086-phase3a (vs40 shadows, vs41 pictures stroked in
    their line, vs42 text boxes whose text runs down them; 24 probes) and cr086-phase3b (vs43 shadows by line width, vs44
    pictures with Word 2003's borders; 13), all silent. What they changed:
    - a filled shape's shadow is stroked too from a 1.5 pt line, every kind alike (`ShapeRenderer.SHADOW_STROKE_FROM`):
      vs16-15 wasn't the text box, phase 0's shadows were all at 1 pt; its named departure gone;
    - a stroked picture in its line has no frame and takes no room (vs41): the FO border phase 3 drew is gone; its
      `w10:border*` borders are drawn, outside it and taking their room, the bottom one on the baseline, in whole 1/300-inch
      pixels (vs44, `FOShapes.inlineBorders`; a positioned picture's aren't, nor does Word keep them);
    - a text box whose text runs down it: rendering vs42 found phase 3's drawing wrong (FOP neither turns an absolutely
      positioned child of a turned block-container nor places it in the unturned frame: drawn 72 by 144, 16.4 pt left of
      its place), and Word's PDF found its text 7.6 pt right and 4.6 pt up of Word's since 17.2.0. Now the box is unturned
      and set as a level box, with the drawing, and the text turned in a container placed at the inset
      (`FOTextBoxes.turnedText`): the 8 boxes Word's to 0.01 pt, every first glyph within 0.33 pt, by both routes.
    Tests: `VmlShapeRendererTest` 696 probes, 20 files (vs40, vs42, vs43 added; vs16-15 no longer named;
    `aShadowIsStrokedFrom1Point5`), `VmlShapeFoTest` 11 (the vertical box's structure and insets, no inline frame,
    `aPictureInItsLineHasWord2003sBorders`). docx4j's PDFs of vs43 and vs44: the shadows' fills and strokes as Word's, the
    inline borders within 0.1 pt of Word's against the baseline. Gate b513 (b512's tree plus these, r91) against b511: the
    same 15 movers and scores as b512, read there; against b512, 0 movers, one document changed under the threshold
    (16_es-CO_tbl_1139, its vertical box's text nearer Word's: the largest line offset 7.12 to 0.29 pt in real2). The
    corpora's other vertical VML boxes (68, 3117, 6416) and shadows (2570, 12147's perspective ones) didn't change a line.
    Regression: core-tests 2,730, chart-render 159, the FO suite 1,006, all pass. Mutants: 26 (the 21 less the inline
    border, the vertical turn back replaced by the turned text's container, its inset place and indent, the shadow's
    stroke and its cut-off, the inline `w10` borders and their width in pixels), all killed by a failing test.
- **Phase 4, groups** (D18's remainder).
  - A `v:group`'s shapes drawn into one drawing in the group's frame, turn and flip composed as phase 0 measures; its
    text boxes and WordArt and pictures as `FOShapes.vmlGroup` places them; `render.shape.vml` retired (D6).
  - **Gate:** the group probes within tolerance; a fidelity gate, 0 movers expected.
  - **As built** (2026-11-16, Jason: "do CR-086 phase 4"; findings section 12). Core: `VmlGroup.members` walks a
    `v:group` to each shape where Word draws it: its box through `coordorigin` and `coordsize` (1,000 square where
    absent), nested groups in turn to `VmlGroup.MAX_DEPTH` 16 (past it the rest isn't walked, `render.shape.over_limit`,
    D8), the group's turn and flips composed with the member's as VML has them (turned, then mirrored: under a member's
    own single mirror the group's turn is taken off its own); a `v:line`, `v:polyline` or `v:curve` has its points in the
    group's units, its box their bounds. Chart-render: `ShapeRenderer.drawVmlGroup` paints every member into one drawing
    (`drawVml`'s body, now `paintVml`, at a member's place), a text box's shape included; WordArt, pictures and a host
    control's shell are children for the caller (`Drawn.getChildren`, a `Placed` each). Export-fo: `FOShapes.vmlGroup`
    places the drawing in the group's container (by its style, as a VML picture is; in its line where it isn't
    positioned), each WordArt at its box turned as the group turns it (CR-083 phase 4 drew it unturned and reported
    `render.shape.vml`), each picture by the picture route at its box, and each text box's text in a container at its
    shape's box, set in by its inset, half its stroke and its element's text rectangle (phase 3's rules); the group's own
    `w10:wrap` places it, but in a header or footer it is unwrapped (findings 12.1). Both routes fill the text: the
    visitor's `handleVmlGroup`, the XSLT's `createVmlGroup` with a `box` per text box in document order. Until now a
    group's text boxes' text was lost by both routes, and any group without WordArt drew nothing. `render.shape.vml` is
    retired (D6): nothing writes it. On the way, a drawing of no area writes no SVG (`FOShapes.paintsNothing`): a `v:line`
    of no length with flat caps was an SVG of no width, which FOP scales by NaN, leaving its page unreadable (phase 2's
    route, met once a group's text box's own `w:pict` was converted; findings 12.4).
    Tests: chart-render `VmlShapeRendererTest` with vs18 (707 probes, 21 files; the group probes 0 to 0.079 pt from
    Word's; vs18-06 named in the PDF comparison at 0.12: Word's turned members 0.01 and 0.04 pt left of the turn's place,
    findings 12.2); core `VmlGroupTest` 9 (the mapping, nesting, turns, every flip and turn against the transforms composed,
    lines in group units, the fill not inherited, 16 deep and past it); export-fo-tests `VmlShapeFoTest` 17 (one drawing
    and the text boxes' text, nested, in a `w:object`, in its line, nothing drawn, the wrap, the text rectangle, a line of
    no length) and `VmlWordArtFoTest` (a group's WordArt turned with it; a header's group unwrapped).
    Gate: vs18 in docx4j's PDFs by both routes, 691 probes 0 off Word's (the text box's text 208.20 pt from the page's
    left, Word's 208.15). Fidelity gate b516 (5d8aa4bad plus this, r91) against b513: 0 movers, every event count equal
    (b514 and b515, this phase before the two fixes above, also 0): the corpora hold one VML group outside a Fallback,
    real3's 10976, CR-083's WordArt group, unchanged. So the load survey's 408 documents with groups (shards 00 to 03)
    were converted at b513 and here (findings 12.4): by the visitor the same 389 converted, 58,774 characters gained and
    25 lost (digits and hyphens where a page or line moved), by the XSLT on the first 100 12,007 gained and none lost; 18
    page counts changed, 6 to Word's saved count and 10 one past it, each by content now drawn, the two read placed by
    the wrap rules phase 4 didn't change. Regression: core-tests 2,739, chart-render 159, the FO suite 1,014, all pass.
    Mutants: 29, one rule each (the composed turn under a mirror, the mirrors, the centre moved by the group's turn, turn
    then mirror, `coordorigin`, `coordsize` absent, a line's units and position, the depth, a nested group's space, a
    member's place and order of transforms, a line mapped to its box, a text box drawn, a host control not, the text's
    stroke half, top, left and text rectangle, the inline group, the group's drawing, its wrap, a header's unwrapped, both
    routes' text and the XSLT's nested boxes, WordArt turned, the drawing of no area), all killed by a failing test; two
    survived the first run and gained a test each (`aTextBoxInAGroupIsInItsTextRectangle`, `aGroupsWordArtTurnsWithIt`).
- **Phase 4a, a VML box's wrap where it takes room** (phase 4's two follow-ups; Jason, 2026-11-16: "commit phase 4
  then do the 2 follow-ups as a phase 4a").
  - Today a VML text box, picture frame, shape or group goes through `WordLayoutFixups.anchorTextBox`, which reads every
    wrap but none as "square": one at least 0.6 of the column wide reserves its height at its paragraph, a narrower one
    takes no room. So a box wrapped top and bottom reserves its height where its paragraph falls (on a page too short for
    it, the paragraph and the box go over, leaving the page nearly empty: findings 12.4), and a narrow one has the text
    run under it; in a header or footer a wide one reserves its height in the region's extent (phase 4 places a group
    there unwrapped; a text box isn't changed). A DrawingML text box takes the same path (`XsltFOFunctions.createShapeTextBox` turns its
    top and bottom into "square"); DrawingML pictures and shapes without text take `anchorImage`, which has rules
    measured on Word for both cases: a header's or footer's paragraph of only floating drawings takes no room, and its
    region is measured without them (corpus 17; `FOPAreaTreeHelper.dropFloatingDrawingsFromHeadersFooters`); a
    top-and-bottom picture's band is cut by the lines that end above it (fw10-07, fw11-07); one taller than the body
    reserves nothing.
  - **Measure first** (round cr086-phase4a): VML text boxes and groups wrapped square, top and bottom and through, wide
    and narrow, in a footer and a header (a paragraph of only the shape, one with text) and in the body (relative to
    the paragraph at 0 and 30 pt, to the page; near the page's foot where the box doesn't fit), each beside its
    DrawingML twins (a text box, and a shape without text, which `anchorImage` places); Word's PDFs read for the body's
    lines and the regions' extents.
  - Then the rules Word shows: a box placed by `anchorTextBox` as `anchorImage` places a drawing where Word places
    them alike, top and bottom distinguished from square; phase 4's header and footer rule for groups replaced by the
    rule Word shows, for text boxes and groups both. Whether DrawingML text boxes, on the same path, take the rules too
    is for the round to show and the gate to read (a decision for Jason if they move the corpora).
  - **Gate:** the round's probes in docx4j's PDFs by both routes against Word's; the load survey's documents with groups
    wrapped top and bottom (`00750c`, `00f2de`, `0131e1` among phase 4's 18) and footer text boxes converted before and
    after; a fidelity gate, its movers read.
  - Not in 4a: an inline group wider or taller than its column (the other seven of phase 4's ten one page past
    Word's count).
  - **As built** (2026-11-16; Jason: all three paths take the rule, a second round run, headers and footers a phase
    4b; findings section 13). Two Word rounds, cr086-phase4a (25 documents) and cr086-phase4a2 (13), measured the rule:
    wrapped top and bottom, every line that meets the box's band (the box grown by its distances above and below) goes
    below it, whatever the box's width, the lines before it staying; relative to the page, the band where the box is;
    VML and DrawingML alike (13.1, 13.4). Export-fo: `FOTextBoxes` keeps top and bottom as its own wrap (it was read as
    square, a narrow box taking no room) and gives a VML box's `mso-wrap-distance-*` in DrawingML's hint form; a vertical
    reference Word's VML doesn't define (a load-survey document's `paragraph`, read as the page) stays square (13.7);
    `XsltFOFunctions` no longer turns a DrawingML text box's, WordArt's or group's top and bottom into square.
    `WordLayoutFixups.anchorTextBox` (VML boxes and groups, DrawingML text boxes): in the body, on the fork's obstacles,
    a box whose band begins below its paragraph's first line, or relative to the page, is positioned where Word puts it
    and is a `top-and-bottom` obstacle, its band asked for at its border's edges (the obstacle is the container from its
    content edge: the lines below 3.1 pt low without); one whose band begins within the first line, or without the
    obstacles, reserves its offset, height and distance below at its paragraph, at any width (on an obstacle the fork
    moved the box's holder, and the box, below its own band); one taller than the body keeps the reservation (Word, as
    docx4j, takes the paragraph and the box to the next page). `anchorImage` (DrawingML pictures and shapes without text)
    the same obstacle where the band begins below the first line, where its rule of the lines that fit above set the
    anchor's one line under the band (p4a-32). And a box that reserves its height is positioned in the reservation at its
    offset and x: in the flow its start-indent (its inset) had moved the box its inset and half its stroke right of
    Word's, and its text twice that (13.6). Headers, footers, table cells and multi-column sections are as before (phase
    4b). Departure: at 0 pt Word's box is a little above its paragraph's top (as if its position were taken down to the
    twip), so the line before goes below the box too (VML in modes 12 and 15, DrawingML in mode 12); docx4j's stays
    above it, one line ahead from there.
    Tests: export-fo-tests `WordLayoutFixupsTest` +7 (an obstacle below the first line, its distances and the page;
    the first line's reservation; a narrow box without obstacles; a reserved box at its x; a header's as square; a
    picture's obstacle; one taller than the body), `VmlShapeFoTest` +2 (a narrow group reserving, its distance below;
    an unknown reference no obstacle); `ShapeDrawingFoTest` and `TextBoxLayoutTest` follow the new rule. The round's
    probes on r91: the body's lines where Word's to 1 pt below a box 30 pt down (p4a-21, 47, 48) and relative to the page
    (p4a-26, 1.3), DrawingML's 30 pt picture line for line (p4a-32), the boxes at Word's x; the 0 pt departure one line.
    Fidelity gate b517 (faa3fc4ac plus this, r91) against b516: 1 mover, real3's 4957 +23 lines, 61 pages to Word's 60,
    0.979 to 0.992 (its two pictures wrapped top and bottom 75 and 237 pt below their paragraphs); 8371's events only
    (a tight picture wider than the room beside it, which `anchorImage` wraps top and bottom, now an obstacle; no line
    moved). The load survey's 408 documents with groups at b516 and b517 on r91: the same 389
    converted, 6 differ, each a page fewer, every one toward the page count Word saved (5 to it: 00750c, 00b325, 00f2de,
    015000, 02e97c); none gained, 161 characters lost, a header's or a page number's on the page that went. Regression: the FO suite 1,023,
    all pass. Mutants: 12, all killed by a failing test (two, the VML distances' hint and the reservation of one too
    tall, after a test each).
- **Phase 4b, a header's or footer's wrapped shape in its region's extent** (Jason, 2026-11-16: the header and footer
  rule a phase of its own).
  - Word (findings 13.2 to 13.4, mode 12): a wrapped shape in a header doesn't move the header's text, and the body
    starts below the shape's foot; one in a footer is moved up onto the page (its foot at the page's) and the body's foot
    stops above its top; one not wrapped takes no room, in either. In mode 15 a header's box wrapped top and bottom moves
    the header's text below it, as in the body. VML and DrawingML alike.
  - docx4j measures a region's extent from its blocks (`FOPAreaTreeHelper.calculateHFExtents`, after
    `dropFloatingDrawingsFromHeadersFooters`), or the fork's renderer does (`askRendererToMeasure`); neither counts a
    positioned shape. So: the shape positioned where Word puts it (a footer's moved up onto the page) and its rectangle
    in the extent, by docx4j's pre-pass and by the fork (a fork CR for the renderer's measure); phase 4's unwrapped
    groups and `anchorImage`'s corpus 17 rule replaced by it.
  - **Gate:** round cr086-phase4a's and 4a2's header and footer probes by both routes against Word's; the survey's
    documents with header and footer shapes before and after; a fidelity gate, its movers read.
  - **Round cr086-phase4b** (2026-11-17, Jason: "Run Word round cr086-phase4b"; registry 4b0; findings section 15):
    the four questions of fop/CR-048 §8.4 and three more. What it found:
    - A narrow header box wrapped square has the body run beside it.
    - A header box below the margin is cleared wherever it is, mid-page too.
    - The wrap distances count, in a header and a footer.
    - A margin-relative shape keeps to the header's text, not to a wrapped shape's edge (CR-048 D3).
    - A header's floating table is cleared as a shape is.
    - A box in a header table's cell doesn't move the body.
    So CR-048's reach models only bands that reach the edge; design B (obstacles on every page) or a tolerance is
    Jason's choice (15.7).
  - **As built** (2026-11-17, Jason: "start CR-086 phase 4b", after "D6: A as recommended"; findings section 16). On
    fop/CR-048's renderer (drop r92, capability `region-wrapped-shapes`, `FopCapabilities.Capability.REGION_WRAPPED_SHAPES`)
    where it measures the regions (`measuredRegionExtents`): `WordLayoutFixups.regionPlace` takes a header's or footer's
    shape Word wraps (square, tight, through, top and bottom) and positions it, taking no room in its region (the
    region's text where Word leaves it), with `fox:wrap`, `fox:wrap-sides` and `fox:wrap-distances` (its own distances:
    the renderer's band is the container's allocation, its padding included), for the renderer to keep the body clear
    of its band. A footer's that would run off the page is fixed with its foot at the page's (p4a-40, 41, 43); a
    header's that would start above the page, relative to its paragraph or the page, with its top at the page's (round
    cr086-phase4b2, p4c-01 to 06, 08: drawn by Word from 0, the body below it; not wrapped, it stays, p4c-04; first seen
    in corpus 12363). Placed as before: a shape whose band, estimated from
    the stated margins and a line for each of the region's paragraphs before it (a footer's: from it on), doesn't
    reach the body's edge (p4b-04 to 08: Word clears such a band as an obstacle on the page, which design A doesn't
    model, and docx4j's reservation of a column-wide VML box comes nearer); one after anything in the region but
    paragraphs (a table: not estimated); one in a table cell (p4b-18, 19); one relative to the margin (fop/CR-045
    places it; Word's in a header unmeasured); and a header's from mode 15 (Word moves the header's text below the
    box, p4a-51, p4b-21, which the reservation comes near). Three paths: `anchorTextBox` (VML and DrawingML text boxes;
    a VML group too, which `FOShapes.vmlGroup` still writes as one not wrapped in a header or footer and now gives its
    wrap and distances in hints, `HINT_ANCHOR_REGION_WRAP`) and `anchorImage` (DrawingML pictures and shapes, for
    which corpus 17's rule, a paragraph of only floating drawings taking no room, now holds in any paragraph). Without
    the capability, and on Apache FOP (the extent pre-pass, `FOPAreaTreeHelper`), everything is as before: the pre-pass
    isn't taught the rule (a departure from the plan above, which had it in both).
    Tests: export-fo-tests `WordLayoutFixupsTest` +7 (a header's box and its distances, square, the lines before it;
    without the hook; a band below the edge, a table before, a cell, a picture in a cell, three lines before; mode 15; a
    footer's moved up, one that fits, its distance and the line after; margin- and page-relative; a header's picture,
    its sides, one moved down onto the page, not wrapped) and `RegionWrappedShapesFoTest` (new, 4, both routes: a VML
    text box square and top and bottom, a VML group's hint and distances, a DrawingML shape, a footer's box moved up).
    Suites: export-fo 111, export-fo-tests 1,036; no failures. Mutants: 21, all killed (one, the page-relative move
    down, after an assertion that `padding-top` had also satisfied was anchored on ` top=`).
    The rounds' probes on r92, docx4j's against Word's (findings 16): the body's first line under a header's box at
    103.06 for Word's 103.69 (VML) and 102.73 (DrawingML), 115.06 with 12 pt below for 115.69 and 114.73, the header's
    text unmoved (62.49 and 49.06 for 63.37 and 48.73), where docx4j had been 12 to 26 pt low or 17 pt high; a footer's
    200 pt box at 641.9 to 841.9 and the body's last line at Word's (636.21 for 636.18; 622.78 for 622.74 with 12 pt
    above), where it had been 54 pt high or the box off the page; round 1's footers' boxes on the page, their pages'
    4 lines back. p4b-12's margin-relative box at 72, Word's (116.26 before). Unchanged, as designed: p4b-01, 02 (the
    renderer runs no line beside a narrow square band; Word does), 04 to 08, 14 to 21, p4a-42, 45, 51.
    Round cr086-phase4b2 (findings 16.3): docx4j's L01 under a header shape moved down at 123.66 for Word's 123.40
    (VML 124.36), in all six cases Word moves. Mode 15 (p4c-07) is the departure left: Word leaves the shape above the
    page and moves the header's text below it (113.05, the body at 126.52); docx4j, placing a mode 15 header's shape as
    before, has the body at the margin, 41 pt high.
    Fidelity gate b521 (4a009ee45 plus this, without the header's move down, r92) against b520: 0 movers, every event
    count equal; b522 (the move down relative to the paragraph) and b523 (this, relative to the page too) against
    b520: 1 mover, b523 against b522 none, 12363 (real2 and real-c2), page 1's body to Word's within 2 pt
    (37.4 pt high before), its page 1 ending where Word's does, line parity 0.9380 to 0.9351, page parity 0.8863 to
    0.8893 (the lines lost are on pages 2 and 3, which docx4j has 13.6 pt high of Word's for another reason). The
    corpora's five documents with a marked shape read: 12363 the mover; 7701, 299, 17, 10528 the same PDF text. The
    load survey's 397 documents with header or footer shapes wrapped (dirs 00 and 7f, every third of 1,189): 394
    converted both sides; 74 have a marked shape (the others: a header's from mode 15, 193; a band short of the edge,
    87; margin-relative, 24; in a cell, 19; after a table, 19). 66 of the 74 are the same, word for word in place (the
    region's text already reaches below the band, or the renderer doesn't count it); 7 move, each a letterhead picture
    or banner wrapped square across the column at the header's top (or a footer's), each as Word's rule has it: the
    body starts at its foot (001d07e4 +55.5 pt, 004e28bc +14.7, 7f2b2bc5 +78.0, a page-wide banner from the page's top;
    0045f1ba +2.6; 7f65c3ce, which docx4j had reserved in the region, the header's text below it: 12 to 10 pages, Word's
    11), or stops above a footer's (7f53feb6, a footer picture 21.5 pt into the body: 77 to 79 pages, Word's saved
    count, 1, stale), or no longer goes below the header's text that Word leaves under the picture (7f67d106, -13.8).
    No character lost but the headers and footers of the pages gone; 1 PDF missing on one side (7f1c1ed9).
- **Phase 4c, a mode 15 header's (or footer's) wrapped shape** (Jason, 2026-11-17: "we will need the mode-15 case rule soon").
  - Word (findings 16.3, p4c-07; 13.4, p4a-51; 15, p4b-20, 21): from mode 15 a header's shape wrapped top and bottom
    moves the header's own text below its band, as in the body (13.1), and the body below that text; the shape is not
    moved onto the page (p4c-07: at -25 to 85, the header's text at 113.05, the body's first line at 126.52). Phase 4b
    places a mode 15 header's shape as before: a VML box reserves its height in the region (p4a-51 within 2.3 pt; but
    from 0 where its offset is negative, p4c-07's VML twin unmeasured), a DrawingML shape takes no room (p4c-07, p4b-21:
    the body 41 and 45 pt high).
  - To settle by a round before building: square in a mode 15 header (13.5, unmeasured); a band that begins below the
    header's first line (does the line stay above it, as in the body?); a mode 15 footer (unmeasured); the body's edge
    where the shape's band reaches below the header's text (is the shape then also marked, as in mode 12?).
  - The likely build: the body's rule (`anchorTextBox`, `anchorImage`) applied in the region's flow, the band reserved at
    the paragraph where it begins within the first line, its offset kept (not floored at 0), and phase 4b's mark where
    the band still reaches the body's edge.
  - **Round cr086-phase4c** (2026-11-17, Jason: "start CR-086 phase 4c"; findings section 17): 18 probes, mode 15
    unless stated. What it found:
    - The header's lines that meet the shape's band go below it and the lines before it stay, as in the body: 16 pt
      down in the first of three lines, the first line stays above it (p4d-07, 08).
    - Square across the column is as top and bottom (p4d-01, 02); so is a narrow box top and bottom (p4d-05). A
      narrow box wrapped square has the header's text and the body's first line run beside it (p4d-03, 04).
    - A group and a picture are as a shape (p4d-13, 14); the distances grow the band (p4d-11, 12).
    - A shape above the page isn't moved onto it, the lines going below its foot (p4d-06, the VML twin of p4c-07).
    - A band below the header's last line leaves that line and bounds the body (p4d-10).
    - A footer's is the same, the footer growing up, its shape not moved up onto the page (p4d-16, 17, 18).
    - Mode 14 is mode 12's (p4d-15).
  - **As built** (2026-11-17): `WordLayoutFixups.regionBand`. From mode 15, a header's or footer's shape wrapped top
    and bottom, or square at least 0.6 of the column wide, relative to its paragraph, is positioned at its offset (not
    floored at 0, nor moved onto the page) and its band (the shape grown by its distances above and below) reserved in
    the region's flow before the first line it meets: at the anchor paragraph's top where its first line meets it;
    else before the first block after it whose line would, the blocks before it estimated a line each at their pitch
    (the anchor paragraph's lines estimated from its text); after the region's last where none does. Where the band
    begins in a later line of the anchor paragraph, the reservation at its top is shorter by the lines above it (the
    body's rule without the fork's obstacles, `anchorImage`). Both paths: `anchorTextBox` (VML and DrawingML text
    boxes, a VML group by its hint) and `anchorImage` (DrawingML pictures and shapes). `regionPlace` now leaves a
    footer's from mode 15 to it too (phase 4b had taken a mode 15 footer as mode 12's, unmeasured: it is not). Not:
    a narrow square shape (no room, as before: a departure, Word runs the text beside it); a shape in a table cell,
    or relative to the page or the margin (unmeasured); a band taller than the page's body (as before: corpus 12502's
    page-sized first-page picture, mode 15, behind the text and wrapped tight, which reserving would leave no body).
    The region's extent counts the reservation by either route: the renderer's measure, and Apache FOP's pre-pass,
    whose copy (`FOPAreaTreeHelper.dropFloatingDrawingsFromHeadersFooters`) now keeps, from mode 15, a DrawingML
    drawing the fixups reserve. No renderer change. Departure: the line under a shape whose paragraph holds only the
    shape is Word's 14.5 (DrawingML) or 15.5 pt (VML) high, docx4j's its pitch (13.44 here), so the header's text
    after it is 1 to 2 pt high (as phase 4a's VML reservation was).
    Phase 4b's mark isn't needed: the band is in the region, so the region's extent reaches its foot (p4d-10).
    Tests: export-fo-tests `WordLayoutFixupsTest` (three of phase 4a's and 4b's tests that held mode 15 as before now
    hold the measured rule; +6: the band before the first line it meets, after the last, before a table; in a long
    paragraph at its top, shortened; a shape above the page kept there; by wrap and width, a group's hint, distances,
    one taller than the body, mode 14 as 12; a footer's; a picture's; not for a shape not wrapped, page-relative, in a
    cell, in another static content, the distance above), `RegionWrappedShapesFoTest` +3 (both routes, with and without
    the renderer's hook: a VML box, a group and a DrawingML shape in a header; a footer's box; the pre-pass's copy
    keeping a mode 15 drawing, not a narrow square, a page-relative or a taller one, nor one below mode 15),
    `MeasuredRegionExtentsTest` (corpus 17's rule held in its mode, 14; +1 for mode 15). Suites: export-fo 111,
    export-fo-tests 1,046; no failures. Mutants: 26, all killed (six after a test each: page-relative, not wrapped,
    another static content, a cell, the distance above; the two guards').
    Round cr086-phase4c's probes on r92 (findings 17.4): within 2 pt of Word's but p4d-03, 04 (the departure), where
    b523 had been 13 to 57 pt out (p4d-06: the body 23.5 pt low; 07, 08: 13.6 low; 01, 13, 14: 45 to 46 high, 12: 57;
    16, 17: the box moved up off Word's place, 4 lines more on the page), by both routes.
    Fidelity gate b524 (97a318f39 plus this, r92) against b523: 0 movers, every event count equal (the corpora's mode 15
    header shapes: 12502's, page-sized, as before by the guard). The load survey's 239 mode 15 documents of phase 4b's
    sample (397 with header or footer shapes wrapped), b523 and b524: 237 converted both sides, 200 identical, 37
    moved, each a letterhead or footer picture, banner or box wrapped top and bottom or square across the column (most
    above their paragraphs, which phase 4b had left at the margin), the region's text and the body below its band. 4
    changed their page count: 2 to Word's saved count (7f01baa7 1 to 2, 7fa5ae77 2 to 3), 2 away from it, both then
    sent through Word (round cr086-phase4c-survey, Jason 2026-11-17: survey documents may go to the bridge, never into
    the repository; 00923d9b's OLE seal as a plain picture of the same shape, which docx4j lays out word for word as the
    original). 00923d9b, a form whose 64.8 pt seal takes the header's text below it: Word's PDF has 20 pages, as
    docx4j now has (16 before; the saved count, 17, is stale), its header's text at 134.34 for docx4j's 135.31 (70.51
    before). 008304ae: Word's body begins at 125.69, docx4j's now 126.03 (113.14 before); its second page was the
    survey's, which ran without Word's fonts (a table header cell's text in a wider face than its own, a line more):
    converted with them, docx4j's page is Word's one, every baseline at Word's. No character lost but the headers and footers of the pages moved.
- **Phase 5, HTML** (D7).
  - A VML shape in its line as a DrawingML shape is (CR-080 phase 5); a VML text box's text over its drawing, in the
    `span` form `HtmlShapes.phrasing` writes, by both routes; nothing from a header or footer where it would repeat on
    every page (CR-083 D17's rule, for a watermark-like shape; to confirm).
  - **Gate:** the corpus documents with their own VML converted both ways, no word lost, text boxes' words gained;
    `HtmlShapesTest` and chart-render's `ShapeHtmlTest` extended; a browser look at the probe files.
  - **As built** (2026-11-16, Jason: "start CR-086 phase 5"; findings section 14). Core: `HtmlShapes.vml` takes a
    `w:pict` or `w:object` by its first VML element, as `FOShapes` does, for the visitor and the XSLT alike. A group is
    one box of its size, with its shapes in one drawing (`ShapeDrawer.drawVmlGroup`). Over the drawing go its WordArt,
    turned as the group turns it (not in a header or footer: CR-083 D17), its pictures at their boxes by the picture
    route, and each text box's text at its member's box. A horizontal rule is a block of its own, `o:hrpct` of the
    column wide, aligned by `o:hralign`, bevelled as Word's standard rule (`drawVmlRule`). A text box has its shape
    drawn under its text (`drawVml`), the text set in by its inset, half its stroke and its element's text rectangle.
    Any other preset element or `v:shape` is drawn in a box of its size; a line with no size takes the box of what it
    paints. A picture whose shape is stroked has its frame drawn over it (`HtmlShapes.vmlPicture`, `drawVmlFrame`).
    WordArt and pictures keep their routes. Positioned shapes are in their line, as DrawingML's are in HTML. A
    header's or footer's shape is written where a DrawingML one is (D7: HTML writes the header only for paged media);
    its WordArt isn't, as before. A text box's text is the `span` form `HtmlShapes.phrasing` writes. Without a
    `ShapeDrawer` nothing is drawn, and a text box's or a group's text is still written at its box. `ShapeDrawer`
    gains `drawVmlGroup`, `drawVmlRule` and `drawVmlFrame`, and a group child's turn and flips (`Child.getRotation`,
    `isFlipH`, `isFlipV`); chart-render's `ShapeSvgDrawer` implements them over phase 3's and phase 4's
    `ShapeRenderer` entries. Where a text box's text is set in its shape moved from export-fo (`FOTextBoxes.inset`,
    `withStroke`, `vmlStrokePt`, `FOShapes.vmlTextInsets`, `textBox`) to core's `VmlTextBoxes`, which both outputs
    call; the FO suite is unchanged (1,023 pass). The HTML visitor converts a `w:pict` or `w:object` whole
    (`handleVml`) and no longer walks into it (that walk only wrote the debug "NOT IMPLEMENTED" line for each VML
    element). The XSLT's two templates call one named template, `vml`, which collects the text boxes' converted text
    in document order, as the FO's does. Until 17.3.7 all of this was lost in HTML (the red "[null img]" marker in its
    place), text boxes' text included.
    Tests: chart-render `VmlShapeHtmlTest` (new, 13, both routes: a rect, a positioned shape, a line's bounds, a
    roundrect text box's insets, an inset of its own, a group with a nested group's text box, a group in a `w:object`,
    a rule at half the column centred, a stroked picture's frame and an unstroked one, a shape that paints nothing,
    WordArt in a `w:pict` and in a `w:object`); core-tests `HtmlShapesTest` +2 (with no drawer, a text box's and a
    group's text at their boxes). Suites: core-tests 2,741, chart-render 172, FO 1,023; no failures. Mutants: 10 in
    the new code (insets, the text rectangle, a rule's width and alignment, a group member's box, a line's box, the
    frame's order, the visitor's walk, the XSLT's WordArt fallback, a drawing that paints nothing), all killed (the
    text rectangle's after its test was tightened).
    Gate (findings 14): 600 load-survey documents with VML of their own, converted before and after by both routes.
    The visitor gains 32,861 words in 213 documents and the XSLT 31,638 in 211; no character is lost by either route.
    The `[null img]` markers go from 6,441 to 21 (14.3). The routes agree box for box. Time is +6% for the visitor
    and +1% for the XSLT. A browser look (headless Chrome) at the probe files vs10 (presets), vs16 (text boxes, picture
    frames), vs17 (rules) and vs18 (groups), by both routes: drawn as the PDF draws them.
  - **Follow-ups** (2026-11-17, Jason: "fix those 2 things found on the way"; findings 14.3; round cr086-phase5a):
    - A `v:imagedata` naming no picture leaves its element a shape (`VmlShapes.namesPicture`, `Resolved.hasPicture`),
      as Word draws it, in PDF and HTML by both routes.
    - A picture held by a `v:rect` or another preset element is drawn by the picture route; it was lost.
    - A `w:pict` holding only a shapetype writes nothing in HTML.
    - A VML picture's `img` keeps only `width`, `height` and `visibility`, so it stands in its line.
    - Gates b518 and b519: 0 movers each. The HTML sample's `[null img]` markers: 0.
- **Phase 6, CHANGELOG, Getting Started, the register.**
  - A CHANGELOG line each for phases 2 to 5 under 17.3.7's Shapes; Getting Started's PDF and HTML sections say VML
    shapes are drawn (one tracked change each, for Jason's review in Word, as CR-080 phase 6 did it).
  - The register: `drawingml-fills-not-painted`'s "VML shapes without a Choice open (CR-080 D6)" closed, the gates
    recorded; the portfolio told (§10).
  - **As built** (2026-11-17, Jason: "do phase 6"). CHANGELOG, 17.3.7: five lines under PDF output (VML shapes; a
    text box's shape, picture frames and rules; groups; top and bottom; a header's or footer's wrapped shape, on the
    fork's `region-wrapped-shapes` and, from mode 15, on any renderer), one under HTML output, one under Shapes (the
    API). Getting Started (the docx, for Jason's review in Word, md and PDF not regenerated while changes are
    pending): a tracked insertion in the PDF chapter's Shapes paragraph (VML drawn; the header and footer wrap) and one
    in the HTML chapter, beside CR-080 phase 6's insertions still pending there; CR-080's pending "Not yet drawn: VML
    shapes, SmartArt and WordArt." ended before that sentence, the new insertion closing on "Not yet drawn:
    SmartArt."; and a tracked deletion of "or WordArt (DrawingML or VML)" from the HTML chapter's sentence on what it
    can't handle (CR-083 draws WordArt in both outputs, which the guide hadn't said). The register (Enterprise):
    `drawingml-fills-not-painted`'s VML lead closed, CR-086's gates b511 to b524 listed.

## 7. Risks

- **A filled text box hides text.** FOP paints in document order and has no `z-index` (CR-080 §5.4). A white VML text
  box placed otherwise than Word's now covers body text where today its missing fill showed it. CR-080 phase 2 saw
  this with the `wps` Choice (5075). Phase 3's gate reads every mover against Word's page; a text box whose `z-index`
  is negative stays behind, as `WordLayoutFixups` already puts it.
- **The border changes for every VML text box.** `setBorders` gives FOP's default width and colour; the drawing gives
  Word's `strokeweight` and `strokecolor`. The corpora hold many (10855, 12147, 1139, 3117 and others in the
  ledgers), so phase 3 moves lines where a border's width changes the inset by a fraction of a point. The gate is the
  measure; the inset rule is already the stroke's half (17.3.1).
- **`spt=(none)` is a quarter of the VML `v:shape` documents, and the survey can't say what they are.** If most are
  Word's own writing (type on the shapetype), phase 1 covers them; if many are producers' shapes with no path and no
  shapetype, Word draws nothing and so does docx4j (reported). The VML pass (c) settles it before phase 2's scope is
  final.
- **Mode 12 against mode 15.** Word's reading of VML may differ by compatibility mode (CR-083 phase 7b found none for
  WordArt, modes 12 and 15 alike). One file is staged twice to see.
- **Word's built-in table may not exist for every type.** If an undefined `#_x0000_t4` draws nothing in Word, D2's
  resource is read only where Word reads it, and a producer's typeless shape is reported.
- **Hostile input.** A `v:polyline`'s `points` and a `v:arc`'s angles are unbounded strings; D8 bounds them as D10
  bounded `custGeom`.
- **Two length readers** (§1.6): settling on one changes the inset of any text box whose `strokeweight` is bare.
  Phase 0 measures Word's reading; the survey's VML pass counts bare weights.

## 8. Decisions (owner: Jason; recommendations)

- **D1. Scope and order, by reach.** In: the preset elements (`v:rect`, `v:roundrect`, `v:oval`, `v:line`,
  `v:polyline`, `v:arc`, `v:curve`); `v:shape` by its shapetype's path, by Word's built-in definition, and by its own
  `path`; fills (solid, gradient, radial, pattern, tile, frame) and strokes (weight, colour, opacity, dash, join, cap,
  compound, arrowheads); shadows; the shapes of text boxes and the frames of pictures; horizontal rules; groups;
  connectors' stored geometry; HTML. Order: geometry (1), single shapes (2), text boxes, picture frames and rules (3:
  the largest reach, 177,014 and 74,269 and the rules among 70,006 documents, but a layout change with movers), groups
  (4), HTML (5). Alternative: text boxes first, as the reach says. Recommendation: **as listed**: a single shape's
  drawing is what the text box's fill and border reuse, and its gate is clean (0 movers), so the text-box gate's
  movers are then all its own.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").
- **D2. Where a `v:shape` with no path gets its geometry.**
  - (a) Word's own built-in shapetypes, harvested through the bridge for every type Word's object model writes, shipped
    as a resource beside `word-wordart-shapetypes.xml` (or merged into one file), read where the part defines no
    shapetype of the id and the id is Word's form, as `VmlShapes.builtIn` reads the 40 today (CR-083 D33);
  - (b) a table from [MS-ODRAW] §2.4.24 `MSOSPT` number to a DrawingML preset name, drawn by CR-080's definitions with
    the adjust units mapped (CR-080 D6's wording);
  - (c) (a) for drawing, and the `MSOSPT` names table for reporting, for the ports and as a cross-check of the harvest
    (a type whose harvested path isn't the DrawingML preset's, scaled, is a finding).

  Recommendation: **(c)**. Word draws a VML shape from a shapetype's path (CR-083 D6) and an undefined built-in from
  its own definition (D33): the harvest is what Word draws, and (b) would be a translation to check against it anyway.
  The legal reasoning is D33's (phase 7 findings §11): Microsoft's functional shape data as Word writes it into every
  such document, not a document's content; ECMA-376 Part 4 has no definitions to cite instead. The resource carries a
  provenance comment as the WordArt one does. If Word draws nothing for an undefined non-WordArt id (phase 0), (a)'s
  resource is still the oracle for the shapetypes Word writes, and the built-in lookup stays at 136 to 175.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").
- **D3. The drawing back end: reuse CR-080's, with a public entry.** `ShapeRenderer` gains
  `draw(ShapeOutlines, fill, line, w, h, turn, pictures)`, the body of `paintShape`, as `WordArtRenderer.drawVml`
  takes a geometry; VML paint is mapped to DrawingML objects by `VmlPaint` (from `VmlWordArt`) where phase 0 shows
  Word draws the two the same, and VML-only paint gets code of its own in chart-render where it hasn't a counterpart:
  `frame` (a picture stretched into the shape; close to `a:blipFill` with `a:stretch`, to confirm), a custom
  `dashstyle` array (`a:custDash`), a compound `linestyle` (CR-080's `band`, if Word's VML bands are the same; the
  five VML kinds against DrawingML's four), a `perspective` shadow (reported, as CR-083 D19 has it), `o:extrusion`
  (flat, D9). Alternative: a VML renderer of its own over `Drawing`. Recommendation: **yes, the shared entry**. The
  fills, dashes, caps, joins, bands and heads are measured already; VML adds parameters, not kinds, in most of its
  attributes.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").
- **D4. A VML text box's shape drawn under its text, `setBorders` replaced.** Its fill and stroke by the same drawing
  as a shape's, the geometry its element's (a `v:roundrect` text box has round corners), the container unchanged.
  Alternative: keep `setBorders` and add the fill only. Recommendation: **yes**, in its own phase with its own gate,
  since it moves the corpora.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").
- **D5. Horizontal rules drawn.** A `v:rect` with `o:hr="t"` is Word's horizontal line (Borders and Shading, Horizontal
  Line): a rectangle whose width is `o:hrpct` of the column, aligned by `o:hralign`, filled by `fillcolor` (grey by
  default), `o:hrnoshade` and `o:hrstd` read; drawn as phase 0 measures it, in its paragraph's line. Today it is lost
  with two log lines (§1.2). Recommendation: **yes**, phase 3. The `v:rect` count holds them; the VML pass counts
  them apart.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").
- **D6. Gap codes.** `render.shape.vml` (CR-080 D9's "until D6's CR") is retired when phase 4 lands. In its place, each
  once a drawing: `render.shape.vml_fill` (a `tile`, `pattern` or `frame` fill drawn in its colour, until drawn),
  `render.shape.vml_line` (a compound or custom-dashed line drawn single or solid, until drawn),
  `render.shape.vml_shadow` (a shadow kind not drawn), `render.shape.vml_3d` (`o:extrusion` drawn flat),
  `render.shape.vml_not_drawn` (a kind this CR leaves: ink, OLE without a picture, a host control's shell, a
  diagram), and `render.shape.vml_no_geometry` (a shape with no path, no shapetype and no built-in: Word draws
  nothing, so this is a notice, not a loss). VML geometry already reports `render.shape.bad_geometry` and
  `render.shape.over_limit` through `ShapeOutlines`. The fidelity gate's event counter is being changed to count
  `render.*` lines, so each code is counted with no new plumbing. Recommendation: **yes**.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").
- **D7. HTML.** A VML shape in its line as a DrawingML shape is, and a VML text box's text over its drawing (new: HTML
  loses it today, §1.5), by both routes, through a VML entry on `ShapeDrawer`. A shape in a header or footer: drawn
  where the DrawingML one is (HTML writes headers only in paged media), and left out where it is WordArt-like (CR-083
  D17); to confirm with the probes. Recommendation: **yes**, phase 5.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").
- **D8. Limits against hostile VML**, as CR-080 D10 and `VmlGeometry` have them, plus: 8,192 points in a `v:polyline`
  (counted as path commands), angles and lengths finite and within 32 bits, a group depth of 16 (as
  `FOShapes.members` stops; the survey's deepest DrawingML group is 102, reported past 16), and the drawing's bounds
  within the page's coordinate space. Past a limit the shape is its box and `render.shape.over_limit`.
  Recommendation: **yes**, each tested at and past it.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").
- **D9. `o:extrusion` out, drawn flat and reported** (`render.shape.vml_3d`), as CR-083 D28 has it for WordArt: VML
  3-D is its own model, Word has written none since 2007, no corpus document has one, and the survey didn't count
  it. Recommendation: **yes**; a later CR if the VML pass finds them.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").
- **D10. Ink, OLE and host controls out.** `o:ink` isn't drawn (DrawingML ink isn't either, CR-080 phase 3); an OLE
  shape (`o:ole`) is drawn as its `v:imagedata` picture already and nothing more; a host control (spt 201, 10,434
  documents) is a legacy form control's shell, drawn as its picture where it has one and reported where it hasn't.
  Phase 0 has one probe of each to see what Word draws. Recommendation: **yes**, unless the probe shows Word draws
  the shell.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").
- **D11. One VML length reader.** `VmlShapes.length` (bare number as pixels, Part 4's rule) and
  `FOTextBoxes.vmlStrokePt` (bare as points, 100 and over as EMU) disagree (§1.6). Recommendation: **the one phase 0
  measures Word to use**, in `VmlShapes`, with `FOTextBoxes` calling it; the EMU heuristic kept only if a probe shows
  Word reads a large bare number so.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").
- **D12. The `mc` policy is unchanged.** This CR draws VML that is the document's own (`McSelection.isOwnContent`,
  `McSelection.java:132`) and a Fallback only where `docx4j.jaxb.mc.preferChoice` is set empty, as CR-021 §8.5 and
  CR-080 D12/D13 have it. No new property. Recommendation: **yes**; with the default, a Word-written shape still
  draws its `wps` Choice, and this CR's VML drawing is never a second drawing of the same shape.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "CR-086 (VML) D1 to D12 As recommended").

- **D13. Word's shaded faces** (phase 1 found it, findings section 9.2). For 27 types (cube 16, can 22, the
  ribbons 53, 54, 107, 108, folded corner 65, bevel 84, smiley 96, the scrolls 97, 98, the curved arrows 102 to 105,
  the action buttons 189 to 200) Word paints, over the shape's fill, faces in its fill lightened and darkened by
  exactly DrawingML's `lightenLess`, `lighten`, `darkenLess` and `darken`, as DrawingML's presets of those shapes have
  them; the VML shapetypes have no such paths, and Word paints them with the shapetype written in the document too
  (vs31). docx4j draws each one's outline and fill within 0.027 pt, and no faces. At most 2,095 documents, 5,709
  shapes (the load survey's `o:spt` counts for the 27).
  - (a) the faces written from Word's drawings into a docx4j resource by `o:spt`, in VML's path language on each
    shapetype's formulas, tested against vs30 and vs31 (each at its defaults and with each adjust value moved) and
    drawn with the fill modes `ShapeRenderer` already paints for DrawingML;
  - (b) the faces taken from DrawingML's preset of each type (`presetShapeDefinitions.xml`, `ShapeGeometry`), with
    the adjust values mapped (D2 (b)'s table, for these 27 only), tested the same way; Word's VML and DrawingML
    adjust values differ by axis on a box that isn't square, which only a non-square probe would show;
  - (c) no faces: the shape's fill alone, reported once a drawing (`render.shape.vml_fill`).

  Recommendation: **(a), in phase 2** with the paint, since the faces are paint (fill modes) on geometry that is
  right; (c) meanwhile.
  **Decided 2026-11-16: as recommended** (Jason, 2026-11-16: "D13 as recommended"): (a), in phase 2.

## 9. Out of scope

VML 3-D (`o:extrusion`, D9); ink, OLE beyond its picture, host controls' shells (D10); `o:callout`, `o:skew`,
`o:diagram` (Word 2003 diagrams), `o:signatureline`; VML in pptx and xlsx (xlsx's `vmlDrawing` parts hold comments'
shapes, CR-026); the VML text box's layout items in the register (vertical text, wrap coordinates, the vertical
origin) and its placement relative to the body (CR-083 phase 4b, done); re-routing connectors by `o:connectorpoints`
(Word draws the stored geometry, CR-080 phase 3); anything Word itself doesn't draw, which phase 0 lists.

## 10. Hand-offs

- The portfolio: a registry entry, `docx4j/CR-086` with phases 0 to 6; phase 1 depends on CR-083.4 (done), phase 2 on
  CR-080.2 (done), phase 5 on CR-080.5 (done). The VML pass (c) over the load survey's catalogue (§4: fill kinds,
  strokes, shadows, `o:extrusion`, `v:group` and its members, `v:textbox` hosts and their fills, `o:hr`, inline against
  positioned and the part, the compatibility mode, `path` on a typeless shape, strokes on spt 75, bare `strokeweight`).
- The Word VM session: the harvest script (phase 0; D2), on the bridge's trusted list, for Jason to install.
- The FO renderer fork's session: none expected. The drawing is SVG, which FOP draws already. A defect found goes to
  Enterprise CR-001 §6.6 as the CLAUDE.md says.
- The register (Enterprise): the `drawingml-fills-not-painted` row's VML remainder, closed by phase 6; the gates
  recorded in `attempts.md` as each phase lands.
- The ports (core-ts, python): none; rendering isn't in their scope. The `MSOSPT` names table (D2 (c)) and phase 0's
  numbers are there if it ever is.
- `legals/NOTICE`: nothing, unless code is ported after all (CR-080 D8's rule).

## 11. Effort (rough)

Phase 0 three days (the harvest script with the VM session, the probe builder from `build_vml.py`, the reader from
`read_shapes.py`, two bridge rounds, the findings); phase 1 three days; phase 2 four days (the paint mapping, the
renderer's entry, arrowheads and bands against Word's, both FO routes); phase 3 three days (the gate's movers read);
phase 4 two days; phase 5 two days; phase 6 half a day. About three and a half weeks.

## 12. Specifications

Editions read: as CR-080 §12 (ECMA-376 5th edition, local copies under `~/git/safe-docx/spec-compliance/ecma-376/`;
[MS-ODRAWXML] 35.0; [MS-OI29500] 25.0; [MS-DOCX] 23.0; [MS-ODRAW] for §2.4.24).

**ISO/IEC 29500-4 (ECMA-376 Part 4), §19.1 VML:**
- the elements: §19.1.2.19 `shape`, §19.1.2.20 `shapetype`, §19.1.2.16 `rect`, §19.1.2.17 `roundrect`, §19.1.2.13
  `oval`, §19.1.2.12 `line`, §19.1.2.15 `polyline`, §19.1.2.1 `arc`, §19.1.2.3 `curve`, §19.1.2.7 `group`,
  §19.1.2.22 `textbox`, §19.1.2.11 `imagedata`, §19.1.2.2 `background`;
- geometry: §19.1.2.14 `path`, §19.1.2.6 `formulas`, §19.1.2.4 `f`, §19.1.2.9 `handles`, §19.1.2.8 `h`;
- paint: §19.1.2.5 `fill`, §19.1.2.21 `stroke`, §19.1.2.18 `shadow`;
- the attribute groups: `coreattrs` and `shapeattrs` (`filled`, `fillcolor`, `stroked`, `strokecolor`, `strokeweight`,
  `opacity`, `chromakey`), and the `style` properties (`position`, `left`, `top`, `width`, `height`, `margin-*`,
  `z-index`, `rotation`, `flip`, `mso-position-*`).

**ISO/IEC 29500-4 §19.2, Office drawing** (`urn:schemas-microsoft-com:office:office`): `o:spt`, `o:connectortype`,
`o:hr`, `o:hrpct`, `o:hralign`, `o:hrstd`, `o:hrnoshade`, `o:allowincell`, `o:ole`, `o:gfxdata` (CR-048),
§19.2.2.11 `extrusion` (D9), §19.2.2.2 `callout`, §19.2.2.15 `ink`, §19.2.2.20 `OLEObject`, §19.2.2.8 `diagram`,
§19.2.2.31 `skew`, §19.2.2.30 `signatureline` (all out of scope, §9); §19.2.2.13 `o:fill` and §19.2.2.1, .6, .16,
.26, .32 (a text box's strokes by side). The `o:` attributes (`spt`, `hr`, `hrpct`, `hralign`, `hrstd`, `hrnoshade`,
`connectortype`, `allowincell`, `ole`) are described on the shape elements in §19.1.2. Section numbers checked against
the 5th edition's text (2026-11-16).

**ISO/IEC 29500-4 §19.3, Word's `w10` elements:** §19.3.2.6 `wrap` (type, side, anchorx, anchory), which
`FOPictWriterAbstract` and `AbstractVisitorExporterGenerator.vmlWrapType` already read; §19.3.2.1 `anchorlock`;
§19.3.2.2 to .5 `borderbottom`, `borderleft`, `borderright`, `bordertop` (a text box's borders by side; phase 0 has one
probe, to see whether Word draws them over the stroke).

**ISO/IEC 29500-3 (Part 3)**: §7.5 to §7.7 `AlternateContent`, `Choice`, `Fallback`: Word writes a shape's VML as a
Fallback beside its `wps` Choice; D12 keeps CR-051's reading.

**[MS-ODRAW] §2.4.24 `MSOSPT`**: the shape type numbers (0 to 202) `o:spt` carries, for D2 (c)'s names table. The
survey's numbers above 202 are 1 or 2 documents each.

**[MS-OI29500]: Office's notes:** 2.1.1808 (§19.1.2.19 `shape`), 2.1.1809 (§19.1.2.20 `shapetype`: `master` present
means true; `chromakey` and `opacity` not supported), 2.1.1812 (§19.1.2.23 `textpath`; CR-083's). Phase 0 reads the
notes for `fill`, `stroke`, `shadow`, `rect`, `roundrect`, `oval`, `line`, `polyline`, `arc` and `curve` on
learn.microsoft.com and records each that changes a drawing.

**Where docx4j binds it**: `org.docx4j.vml` (`CTShape`, `CTShapetype`, `CTRect` with `getHr`, `getHrstd`,
`getHrnoshade`, `CTRoundRect.getArcsize`, `CTLine.getFrom`/`getTo`, `CTPolyLine.getPoints`, `CTArc.getStartAngle`/
`getEndAngle`, `CTCurve.getControl1`/`getControl2`, `CTGroup`, `CTFill` with `STFillType` solid, gradient,
gradientRadial, tile, pattern, frame; `CTStroke` with `STStrokeLineStyle` single, thinThin, thinThick, thickThin,
thickBetweenThin, `STStrokeArrowType` none, block, classic, oval, diamond, open, its widths and lengths,
`STStrokeJoinStyle`, `STStrokeEndCap`, `dashstyle` a string; `CTShadow`), `org.docx4j.vml.officedrawing`
(`STConnectorType` none, straight, elbow, curved; `CTExtrusion`, `CTInk`, `CTOLEObject`) and
`org.docx4j.vml.wordprocessingDrawing.CTWrap`; all generated from `xsd/ROOT.xsd` (CR-048 kept Word's attributes on
them).
