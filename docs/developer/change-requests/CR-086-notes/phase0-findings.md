# CR-086 phase 0 findings: how Word draws a VML shape

Copyright 2026, Plutext Pty Ltd. / This file is part of docx4j.

Status: rounds 1 and 2, the harvest and the load survey's VML pass (c) read (2026-11-16); phase 1's findings in section 9, phase 2's in section 10.
Jason, 2026-11-16: "do CR-086 phase 0".

## 0. The rounds

- **cr086-phase0** (2026-11-16, bridge 22479f7, Word 16.0.20326.20318): ran vs10-presets, then stopped at vs11-paths:
  Word's SaveAs opened its own Save As dialog, so one of vs11's probes stops Word saving the document. Not run past it.
- **cr086-phase0b** (2026-11-16 07:53 to 08:00, bridge 157341a, which answers a Save As dialog with Cancel and still
  makes the PDF): vs12 to vs22 as staged for cr086-phase0, and vs11 split. All 18 jobs silent but **vs11d-paths
  (probes 28 to 33)**, whose docx save brought up Save As (kind save-as-cancelled; PDF made). vs11-27, the unknown path
  command "z9", saved normally. Which of 28 to 33 stops the save isn't isolated (section 7).
- **cr086-phase0a** (the harvest, bridge script `legacy-shapes`, word-bridge 93d1145, installed by Jason): silent.
  `harvest_shapes.py` reads its three saves into `shapetypes-word.xml` (140 shapetypes, one per `o:spt`: 134 from the
  mode-12 save, the rest from the connectors and text box; mode 12's and mode 15's Fallback definitions are the same
  once mode 15's `w14:anchorId` is dropped) and `harvest-word.tsv`; Word's PDF of vs00 (each type at its defaults,
  100 by 100 at (180, 252)) is read as probes `vs00-NNN` (`probes-harvest.tsv`). In mode 12 `AddShape` makes
  `MsoAutoShapeType` 1 to 138 and refuses 139 to 183.
- **cr086-phase0d** (round 2, 407 probes, bridge 157341a): all silent but two files Word couldn't save as docx (PDF
  made): vs34a and vs33-open (section 7).
- Read by `read_vml_shapes.py` into `phase0-word.json` and `phase0-word.tsv` (303 probes, every one with a page). The
  frame is the shape's box at (180 pt, 252 pt) on the page; numbers are points, y down. Built by `build_vml_shapes.py`
  (`probes.tsv`, `probes-phase0b.tsv`).
- Every positioned probe drew where it was put: the box of its fill and stroke is its style's box to 0.01 pt, in mode 12
  and mode 15 alike (vs21: the eight probes draw the same in mode 15; a text box's text sits 0.24 pt lower, text layout,
  not the shape), and in a header (vs22).

## 1. Geometry (phase 1)

### 1.1 D2: Word holds a built-in definition for every `MSOSPT` number probed

A `v:shape` whose `type` is `#_x0000_tNNN` with no `v:shapetype` anywhere in the package (vs12-01 to -12) is drawn by
Word's own definition of NNN, for every built-in number probed, not only CR-083's WordArt 136 to 175:

| type | drawn (144 by 72 box) |
|---|---|
| 1 | a rectangle |
| 3 | an ellipse |
| 4 | a diamond, `m(72,0) l(0,36) l(72,72) l(144,36) h` |
| 5 | an isosceles triangle, apex at the top centre (its default adj) |
| 13 | a right arrow, head from x 108, shaft y 18 to 54 |
| 20, 32 | a line, top left to bottom right, stroked, not filled |
| 34 | a bent connector, `m(0,0) l(72,0) l(72,72) l(144,72)`, not filled |
| 67, 109 | (a down arrow, a rectangle) drawn, filled and stroked |
| 176 | a rounded rectangle, corner 9 pt (1/8 of the shorter side) |
| 202 | a rectangle |
| 9999 | **nothing** (no such type) |

- `o:spt` on the shape with no `type` draws nothing (vs12-15, -17): the type number is read from `type`'s id only.
- A shapetype with only its `o:spt` (no path) draws nothing (vs12-18, -19), as CR-083 D6 found for WordArt; and it
  shadows Word's built-in for every later shape of that id in the part (vs12-20, `#_x0000_t5` after vs12-19's empty
  shapetype of that id, drew nothing). So the lookup is CR-083 D33's: the last shapetype of the id before the shape;
  Word's built-in only where the part has none.
- `o:spt` and `type` both on the shape (vs12-14, -16) draw as `type` alone.

**Round 2 checked it type by type** (vs30, each of the 140 harvested types with no shapetype in the package, against
Word's own drawing of it in the harvest): 118 of 134 identical to 0.15 pt; the other 16 are the callouts (41 to 52, 178
to 181), where `AddShape` wrote adj values of its own on the shape (`adj="-7776,22194,-1296,1944"` against the
shapetype's `-8280,24300,-1800,4050`), and they match once that is allowed for (the callout line at -36 against -38.3,
-7776 against -8280 in 21600ths of 100 pt). So **Word's built-in definition of every type is the one it writes**, and
`shapetypes-word.xml` is it. Word also draws connector types 33, 35, 36, 37, 39 and 40 with no shapetype (vs32-11 to
-16: bent and curved connectors of two to five segments), which no object-model call makes, so the harvest has no
definition of them: phase 1 writes their paths from Word's drawings (each a few segments) or reports them.

Moving an adj value moves Word's drawing in 231 of 234 probes (vs31; the three that don't are o:spt 19's values 0, 3
and 4 at its defaults); the numbers are phase 1's test of `VmlGeometry` on every harvested type.

**For phase 1**: D2 (a) holds for the whole range, so the built-in lookup in `VmlShapes.builtIn` widens from 136 to 175
to every type the harvest gives, and an id Word has no type for (9999) is `render.shape.vml_no_geometry`. Round 2 gives
the definitions and checks each against Word's drawing of it without a shapetype.

### 1.2 The preset elements

- **`v:rect`, `v:oval`**: the box; the oval is four cubic quarters.
- **`v:roundrect`**: the corner radius is `arcsize` times the shorter side, at most half of it: absent is .2 (14.4 pt on
  a 72 pt side), 0 is square corners (Word still writes four zero-length curves), .1 is 7.2, .3 21.6, .5 and 1 both 36
  (the half: the short sides become semicircles); `10923f` is 10923/65536 (12 pt). Each corner one cubic.
- **`v:line`**: `from` to `to`, stroked only. Word draws the same line from both forms probed: `from`/`to` in the page's
  points with no margin (vs10-14), and `margin-left`/`margin-top` with `from`/`to` inside the box (vs10-19), so `from`
  and `to` are offsets from the shape's own position, which is 0 when the style has none. With no `from` and `to`
  (vs10-20) nothing is drawn. A `v:line` is never filled, whatever `filled` and `fillcolor` say (vs13-40).
- **`v:polyline`**: `points` in order, not closed by Word: an open zigzag is stroked open; `filled` (its default) fills
  it, the fill closing it implicitly (vs10-22); a closed list is filled and stroked; the margin form is the same as the
  page form (vs10-25). A self-crossing one (vs10-26) is filled even-odd.
- **`v:arc`**: an arc of the ellipse inscribed in the box, angles in degrees **clockwise from 12 o'clock**, swept from
  `startAngle` to `endAngle` by their signed difference (0 to 90 the top right quarter, 90 to 0 the same quarter drawn
  the other way, 45 to 315 three quarters through the bottom, 315 to 45 the same three quarters the other way, 0 to 360
  the whole ellipse). Filled (vs10-35), the fill is the chord's segment (the open arc closed by a straight line), not
  a pie. With no angles (vs10-36) Word draws 0 to 90, though Part 4 gives -180 and null as defaults.
- **`v:curve`**: one cubic, `from`, `control1`, `control2`, `to`, exactly (vs10-37's S has its controls outside the
  box); `filled="t"` fills it closed by a straight line (vs10-40). The margin form equals the page form (vs10-39).

### 1.3 A shape's own path (vs11)

- `m l x e`, `r`, `t`, `c`, `v`, `qx`/`qy` are Part 4's (vs11-01 to -07). A path with no `x` (vs11-02) is filled (the
  fill closes it) and its stroke is left open.
- **`ae`/`al`** (vs11-10, -11): angles in 65536ths of a degree, **0 at 3 o'clock, positive anticlockwise on the page**
  (y down): `ae` from 0 sweeping 360 starts at the right point and goes first to the top; `al` from 90 sweeping 180
  goes top, left, bottom. Note `v:arc`'s convention differs (section 1.2).
- **`at`/`ar`** go anticlockwise on the page from the start point to the end point (left to right through the bottom);
  **`wa`/`wr`** clockwise (left to right through the top) (vs11-12 to -15).
- **`qb`** followed by `x` (vs11-08, -09) is a closed quadratic B-spline: the end point given isn't reached; the curve
  turns back to the start along the spline (vs11-08: `m(0,72) c(48,0 84,-18 108,18) c(132,54 96,72 0,72) h`).
  `VmlGeometry`'s `qb` (CR-083 phase 4b, open paths) is to be checked against these two in phase 1.
- Sub-paths are filled **even-odd** in every probe (`f*`), the inner square of vs11-16 and -17 a hole either way it is
  wound, as CR-083 found for WordArt.
- **`nf`/`ns`** (vs11-18): the `nf` set is stroked only, the `ns` set filled only.
- **`coordsize`** non-square (100,50) and **`coordorigin`** (-500,-500) map as Part 4 says (vs11-20, -21). A path past
  its `coordsize` is drawn past the box, not fitted (vs11-23).
- **The default `coordsize`** (vs11-22, vs33-01 to -05): a `v:shape` with its own path and **no `type`** and no
  `coordsize` is 1000,1000 (Part 4's default: a path in 1000s fills the box); **anything with a `type`, and a
  shapetype**, is 21,600 (CR-083's rule, `VmlGeometry.DEFAULT_COORDSIZE`). A shapetype's `coordsize` isn't applied to
  the shape's own path (vs33-02: the shapetype says 1000,1000, the shape's own path is read in 21600s); but that
  combination, a shape with its own path and a type, is one Word can't save (section 7), so it is a producer's, not
  Word's. Phase 1: `VmlGeometry` takes the default from the caller, 1000 for a typeless shape's own path.
- **`v:formulas` and `adj` on the shape** work as on a shapetype (vs11-24: the apex at @0 = 5400 = 36 pt); `adj` on the
  shape overrides its shapetype's (vs11-32: 2700, the apex at 18 pt).
- **`limo`** (vs11-25, a triangle in a 288 by 72 box, `limo="10800,10800"`): the path is scaled by the smaller factor
  (72/21600) up to the limo point and stretched past it: the apex at 36 pt, the right end at 288. `VmlGeometry` reads
  `limo` into its `Definition` (:97); phase 1 tests it against this.
- The shape's own `path` beats its shapetype's (vs11-28); the shapetype's path draws when the shape has none (vs11-29);
  neither path nor type draws nothing (vs11-31); two shapetypes of one id: the later draws (vs11-33), as CR-083 found.
- An unknown command (`z9`, vs11-27): ignored, the rest drawn; Word saves the document normally.
- **The text box rectangle** (`textboxrect` on `v:path`, vs11-26): the text starts at the rectangle's left with no
  left inset (the glyph at 72.10 for a rectangle from 72): to read with phase 3's text-box probes.

## 2. Paint (phase 2)

### 2.1 Fills

- VML's defaults hold: no `fillcolor` is white (vs13-01); a stroke with no `strokeweight` or `strokecolor` is black
  0.75 pt.
- Colour forms: named, `#RRGGBB`, `#RGB` (three digits, doubled), `#RRGGBB [n]` (the index ignored), and system colours
  as Windows 11's defaults (`windowText` 000000, `buttonFace` F0F0F0). `strokecolor="fill darken(118)"` over red is
  760000 (vs14-12), `VmlColours.rgb`'s rule.
- `v:fill color` beats `fillcolor` (vs13-11); `v:fill on="f"` and `filled="f"` give no fill.
- `opacity` .5 and `32768f` are both 128/255 (0.50196) in the PDF.
- **Gradients** (vs13-13 to -27) are PDF axial shadings (type 2); angle 0 runs down the shape, 90 across it, and 45 and
  -135 give the same axis; the axis for angle 0 is 144 pt long on a 72 pt high shape, so Word's VML gradient is laid on
  a square of the shape's longer side, as CR-083 phase 4's WordArt rule says. `focus`, `method`, `colors` and
  `o:opacity2` change the function (the dictionaries are in the JSON for phase 2 to fit against `VmlWordArt.fill`).
- `gradientRadial` (vs13-28 to -31) is drawn as a raster pattern (a 55 KB tiling pattern), not a radial shading.
- **`pattern` and `tile`** with a picture: a tiling pattern, the picture's cell at 0.75 pt a pixel (a 24 px picture an
  18 pt tile), anchored at the shape's top left.
- **`frame`** (vs13-36 to -39): `fillcolor` filled first, then the picture drawn over it: stretched to the box by
  default, `aspect="atLeast"` scaled to cover the box (144 by 144 centred, cropped by the shape), `aspect="atMost"` to
  fit it (72 by 72 centred). On an oval the picture is clipped to the oval.

### 2.2 Strokes

- **Units** (vs14-01 to -06): `pt`, `px` (0.75 pt), `mm`, `in`, `cm`, `pc` as CSS.
- **A bare `strokeweight` is EMU** (vs14-07 to -10, vs16-08, -09): "12700" draws 1 pt and "25400" 2 pt; "2", "99" and
  "100" draw Word's thinnest line, 0.24 pt. The text box's inset takes the EMU weight itself, not the drawn 0.24
  (vs16-08's text sits where a box with no stroke puts it). **This settles D11**: `VmlShapes.length` reads a bare number
  as pixels (0.75 pt), which is wrong for `strokeweight`; `FOTextBoxes.vmlStrokePt` reads one under 100 as points, also
  wrong. One reader, bare = EMU, in `VmlShapes`, `FOTextBoxes` calling it; a drawn width under 0.24 pt drawn at 0.24.
  `v:stroke weight` bare is EMU too, and beats `strokeweight` (vs33-07 to -09); but **a bare length in `style` is
  pixels** (vs33-06: `width:144;height:72` is 108 by 54 pt), as CSS and `VmlShapes.length` have it. So the reader takes
  the attribute's kind: EMU for a stroke weight, pixels for a style length.
- `v:stroke color` and `weight` beat `strokecolor` and `strokeweight` (vs14-17); `v:stroke on="f"` and `stroked="f"`
  give no stroke; `v:stroke opacity` .5 is 0.50196.
- **`dashstyle`** (vs14-18 to -28), in multiples of the line's width, are DrawingML's `a:prstDash` arrays exactly:
  `shortdash` 3 1 (`sysDash`), `shortdot` 1 1 (`sysDot`), `shortdashdot` 3 1 1 1, `shortdashdotdot` 3 1 1 1 1 1,
  `dot` 1 3, `dash` 4 3, `longdash` 8 3, `dashdot` 4 3 1 3, `longdashdot` 8 3 1 3, `longdashdotdot` 8 3 1 3 1 3. With a
  round cap each dash is shortened by the width and each gap lengthened by it (vs14-30: `dash` at 2 pt is 6 8, not 8 6).
- **A custom `dashstyle` array is not drawn as given**: "4 2 1 2" drew as `shortdash` (vs14-29). One probe; phase 2
  maps an array to `shortdash` unless round 2 shows otherwise (D3's `a:custDash` is then not needed).
- Caps and joins: a line's default cap is flat and its join round; a rectangle's join is miter (its cap round, unseen);
  an oval's join round. `endcap` flat, square, round and `joinstyle` round, bevel, miter are drawn as named. The PDF's
  miter limit is 10 whatever `miterlimit` says (1 and 8 both 10).
- **Compound lines** (`linestyle`, vs14-35 to -46): every kind but `single` is drawn as filled bands (no stroke), the
  outer edges at the path plus and minus half the weight; `thickBetweenThin` is two bands at 1 pt and three at 3 and 6
  pt. The bands' widths are in the JSON, for phase 2 to compare with CR-080's `band`.
- **Arrowheads** (vs14-55 to -78): the line and its heads are drawn as **one fill** (no stroke). The head's size is a
  multiple of the line's width, but of 2 pt where the line is thinner: width narrow 2, medium 3, wide 5 times that, and
  length likewise (1.5 pt line: narrow short 4 by 4, medium 6 by 6, wide short 10 wide by 4 long; 6 pt line, medium:
  18 by 18). The line is cut back by the head's length less half that width (139 at 1.5 pt medium; 129 at 6 pt).
  `oval` and `diamond` are centred on the end point (3 pt past it at 1.5 pt). Heads follow the tangent on a `v:curve`
  and the last segment on a `v:polyline`; on a closed rectangle they are not drawn (vs14-79).

### 2.3 Shadows (vs15)

- `on="t"` with no `offset` is 2 pt, 2 pt; no `color` is 808080 (vs15-01, vs33-10; CR-083's probes always wrote
  `color="#868686"`, so `VmlWordArt`'s default is to be checked against this); `offset` as a percentage is of the shape's width and height (10% of 144 by 72: 14.4, 7.2).
  The shadow is the shape's outline filled in the shadow colour under it (an unfilled rectangle's shadow is its stroke,
  stroked in grey, vs15-12; a line's is the line, vs15-13), as CR-083 D19 for WordArt.
- `type="double"` draws two copies (`color` at `offset`, `color2` at `offset2`); `emboss` a dark copy at +2 and a light
  one (CBCBCB) at -2; `perspective` a sheared copy at half opacity within the box; `obscured` the same as plain here (the
  shape is opaque). `v:shadow` without `on` draws none (vs15-10).
- **`o:extrusion on`** (vs15-15) Word draws in 3-D (three fills, six strokes, depth 12.7 pt up and right). D9 draws it
  flat and reports `render.shape.vml_3d`, unchanged.

## 3. Text boxes, picture frames and horizontal rules (phase 3)

- **A VML text box's shape is drawn as any shape's** (vs16): its fill (default white), its stroke (default black 0.75
  pt), a dashed stroke, a gradient fill, a shadow; in a `v:rect`, `v:roundrect` (round corners) and `v:oval` (an
  ellipse) alike. Today's `setBorders` (FOP's default border, no fill) is wrong on every one: D4 stands.
- **The text's place** (the "Text box" glyph's left edge): the inset (7.2 pt by default) plus half the stroke's EMU
  weight: 7.27 with no stroke, 7.75 at 0.75 pt, 8.23 at 2 pt, 1.03 at `inset="0,0,0,0"` with 2 pt, 19.03 at 18 pt; as
  17.3.1's measured rule. In a `v:roundrect` (arcsize .3) the text moves in by 5.52 pt more, and in a `v:oval` by 18.72
  pt: the element's own text rectangle (round 2's harvest gives `textboxrect` for each), which `FOPictWriterAbstract`
  doesn't apply today.
- `w10:bordertop` (vs16-14): not drawn; the stroke alone.
- **A picture's frame** (spt 75, vs16-16 to -20): drawn only where the shape says `stroked="t"` (a `strokecolor` alone
  doesn't override the shapetype's `stroked="f"`); centred half a line width outside the picture's edge (a 3 pt frame
  round a 100 pt picture from -1.68 to 101.44); dashed in the line's multiples. `fillcolor` under a picture isn't drawn.
- **Horizontal rules** (`v:rect o:hr`, vs17), in the paragraph's line:
  - the width is `o:hrpct` tenths of a percent of the column (500 is half), the style's `width` ignored; **absent is
    100%** (vs17-01, -14), and 0 is zero width;
  - `o:hralign` left, center, right as named; the height is the style's `height`;
  - **shaded** (no `o:hrnoshade`) is Word's bevelled rule: the fill, then a frame of hairline rectangles, A0A0A0 at
    the top and left and E3E3E3 at the bottom and right (vs17-01, -09); `o:hrnoshade="t"` is the plain fill;
  - with no `fillcolor` the fill is white (VML's default; vs17-10, -11); a rule not `stroked="f"` is also stroked black
    0.75 pt (vs17-12);
  - in a table cell its width is the cell's (vs17-13).

## 4. Groups and placement (phase 4 and the placement already done)

- **Groups** (vs18): members map through `coordsize` and `coordorigin` as Part 4 says, two levels deep (vs18-09); a
  member's own `rotation` turns it about its centre (vs18-05); the group's `rotation` turns the whole about the group's
  centre (vs18-06) and `flip:x` mirrors it (vs18-07). **`fillcolor` on the group isn't inherited** (vs18-08: the members
  white, black 0.75 pt). A `v:line` in a group takes `from`/`to` in group units. A group in a `w:object` (no OLE object)
  is drawn as one in a `w:pict` (vs18-10). A text box in a group is drawn with its shape (vs18-11).
- **Placement** (vs19): inline shapes sit in their line; margin- and text-relative positions as `WordLayoutFixups`
  already places VML; `rotation` turns a rectangle, an oval and a `v:line` about the box's centre; `flip:x`, `flip:y`
  and both mirror a path in its box; rotation with flip mirrors first, then turns; a shape in a cell is drawn in the
  cell. Behind (negative `z-index`) and in front are both drawn; the PDF's order is the paint order.

## 5. What this changes in phases 1 to 4

- **Phase 1**: `VmlShapes.resolve` for every element; the preset elements' geometry as section 1.2 (the roundrect's
  clamp, the arc's clockwise-from-top angles and chord fill, the line's offsets from its position, the polyline left
  open); `VmlGeometry`'s `qb` with `x` as a closed spline; the default `coordsize` (1000 for a typeless shape's own path,
  21,600 otherwise; section 1.3); `limo`; Word's built-in lookup for every harvested type (D2 (a), all
  numbers, 9999 reported), and connectors 33, 35 to 37, 39 and 40 from Word's drawings. Tests against `phase0-word.json`.
- **Phase 2**: one length reader in `VmlShapes` (D11, settled): a bare stroke weight is EMU, a bare style length
  pixels; `dashstyle` to `a:prstDash` by the table in 2.2, a
  custom array as `shortdash`; arrowheads as one fill with the 2 pt minimum and the cut-back (CR-080's `head` measured
  against these); compound lines as bands; gradients against `VmlWordArt.fill`'s rule, the radial one as the raster
  Word draws or a radial shading within tolerance; `frame` as a stretched, covered or fitted picture clipped to the
  shape; shadows as section 2.3 (the default colour 808080 to reconcile with CR-083's reading).
- **Phase 3**: D4 as drafted; the text rectangle of a `v:roundrect` and `v:oval` text box (from the harvest's
  `textboxrect`); the picture frame outside the picture only when `stroked="t"`; horizontal rules as section 3,
  shaded rules with Word's bevel.
- **Phase 4**: group fill not inherited; turn and flip as section 4.
- **D10**: a host control (spt 201) draws its picture and nothing else, filled and stroked or not (vs20-01 to -03); an
  `o:ink` shape with no ink data draws its own path (vs20-04). D10 stands: nothing to draw past the picture.

## 6. Round 2 and the harvest

- **Word's own forms** (vs02 of the harvest): `AddLine` writes `v:line` with `from`/`to` in the page's points and no
  margin (round 1's form a); an open `AddPolyline` a `v:polyline` with `points` in page points and a `coordsize`; a
  closed polyline, `AddCurve` and a freeform a `v:shape` with its own path in a `coordsize` of 2001 (or the box's
  hundredths) and no type; `AddConnector` a `v:shape` of type 32, 34 or 38 with `o:connectortype` (the elbow and
  curved ones turned 90 and flipped, with three adj values); `AddTextbox` type 202; a canvas a `v:group
  editas="canvas"`; a group a `v:group`; `AddHorizontalLineStandard` the `v:rect o:hr` form of section 3. The picture
  is DrawingML (`pic:pic`) even in mode 12.
- **Connectors** (vs32): drawn by their shapetypes' paths, adj moving the bend; with an arrowhead a connector is one
  fill, and a curved one is flattened to a polygon of short segments (vs32-10).
- Sections 1.1, 1.3 and 2.2 carry the rest of round 2.

## 7. What Word can't save

Word opens its Save As dialog (it can't save the document as docx) for exactly the three files that hold a `v:shape`
with **both its own `path` and a `type` naming a shapetype in the part**: vs11d (probe 28), vs34a (probe 28 alone)
and vs33-open (probes 02 and 03); no file Word saved holds such a shape (the portfolio's reading of both rounds,
2026-11-16, confirmed by vs34b to -f each saving alone). Word draws them in its PDF as section 1.3 says, so docx4j
draws them too; it is a fact about producers' documents, not a rendering rule. Word itself never writes the
combination (section 6).

## 8. The load survey's VML pass (c)

The portfolio, 2026-11-16: `~/fidelity-cc/owed/2026-11-16-cr086-phase0/` (README.md, summary.json), 235 of 256 shards
(00 to ea), 2,976,620 documents, 0.918 of the catalogue; each element's total within 1% of the 11 November survey
scaled; on 1,500 documents equal to `cr080.vml.*` exactly. 311,698 documents hold a VML shape element. Every count is
[documents, occurrences], outside `mc:Fallback`. Shards eb to ff follow.

- **The form Word can't save is in the corpus** (section 7): 213 documents, 977 shapes, hold a `v:shape` with its own
  `path` and a `type` naming a shapetype with a path in the part; 206 of them (969 shapes) are arcs, a shapetype of
  `o:spt` 19 and the shape's own path, written by Word 12 (172), 14 (19), 16 (11), 15 (6), Outlook 12 (4). So Word 2007
  wrote arcs so. Phase 1 reads the shape's own path in its own `coordsize` (21,600 where it has none, as it has a type),
  not the shapetype's, as Word draws vs33-02 and -03. A probe in Word 2007's arc form would say whether today's Word
  saves it.
- **Fills** (`v:fill type`, in a shape): absent 31,900 documents, solid 3,180, gradient 3,937, gradientRadial 510,
  pattern 792, tile 428, frame 551 (`v:background` apart).
- **Strokes**: `dashstyle` solid 3,151, dash 2,265, a custom array 1,916, longdash 351, dashdot 194, dot 116, others
  under 100 each; `linestyle` thickThin 1,920, thinThin 1,346, thinThick 943, thickBetweenThin 477; `endarrow` block
  5,848 documents (62,749 shapes), open 762, classic 230, oval 101, diamond 55; `startarrow` block 864, others under 200.
- **Shadows**: `on` 8,131 documents; `type` perspective 3,815, double 166, emboss 156. **`o:extrusion`** 984
  documents, `on` in 435 (D9: drawn flat and reported).
- **Groups**: 24,832 documents, 438,110 groups; depth 1 in 18,126, 2 in 5,597, 3 in 660, 4 in 177, 5 in 128; 40 in 3
  documents, the deepest 56 (D8's 16 is a reporting limit for phase 4; the index walks any depth). `editas` canvas
  2,026 documents, orgchart 86, others under 20.
- **Text box hosts** (documents): spt 202 neither fill attribute 35,324, `filled="f"` 34,395, `fillcolor` 8,578;
  `v:rect` 7,214, 4,443, 4,185; `v:roundrect` 1,599, 478, 1,839; `v:oval` 919, 264, 1,085; another spt 2,869, 608,
  2,219; `v:line` 91. So about half of spt 202's text boxes say `filled="f"`, and phase 3's fill reaches the rest.
- **Rules**: `v:rect o:hr="t"` 30,749 documents (150,081); `o:hr` on a `v:shape` 1,144.
- **Compatibility mode** of the documents with VML: absent 107,435, 15 in 81,907, 14 in 60,019, 12 in 43,616, 11 in
  18,311.
- **`v:shape` with no `o:spt` of its own**: its type resolves 1,605,797 shapes (236,781 documents); its own path
  557,250 (13,258), 1,014 of them with a type too; neither 2,423 (108 documents). **`#_x0000_tNNN` that resolves to
  nothing in its part**: 75 in 19,527 documents (103,018 shapes), 202 in 2,388 (44,372), 32 in 1,004 (2,899), 136 in
  129, the rest single digits. Phase 1's built-ins resolve all of these but 201 (the host control, D10: its picture) and
  204 (not a type Word has).
- **spt 75 with a stroke** (`strokecolor`, `stroked="t"` or `v:stroke`): 1,632 documents of 162,407 (phase 3's frame).
- **Bare `strokeweight`**: under 100 in 2,498 documents (42,889 shapes), 100 or more in 3; `v:stroke weight` bare 100
  or more 46. With a unit 51,234 documents. D11's EMU reading (phase 2) thins the first group's lines to 0.24 pt as
  Word draws them.

## 9. Phase 1 (2026-11-16)

Built as CR-086 section 6, phase 1, "As built". Against the oracle (`VmlGeometryWordTest`, 494 probes of vs10 to vs12
and vs30 to vs33, each read in its own document as Word read it): 490 within 0.1 pt, the farthest 0.027 pt; the four
others are paint (three connectors with arrowheads, drawn by Word as one fill; a shadow). Four rules came from the
oracle, not from section 1:

### 9.1 Path rules Word draws by

- **`al`, `ar` and `wr` join an open sub-path in a shape's outline.** Part 4 gives each an implied moveto, and CR-083's
  WordArt types 147 to 151 use them so (each starts a line of text). But Word draws types 95, 99 and 102 to 108,
  whose paths repeat `ar` and `wr` parameter lists and mix them with `at` and `wa` (block arc, circular arrow, the
  curved arrows, the ribbons), each as one sub-path: the arc joined to the current point with a line (vs30-75: the
  block arc's two `al` ellipses joined by its ends). So `VmlGeometry` reads them as a moveto in a text path
  (`Definition.textPath`) and as joined in an outline. 13 types, at their defaults and adjusted (vs30, vs31).
- **After `x` the current point is the last point given, not the sub-path's start** (vs11-04:
  `m0,21600l5400,0,10800,21600xt0,0...` starts its second triangle at 10800,21600).
- **An unknown command is skipped with its values** (vs11-27, `z9`), the rest drawn; `VmlGeometry` reported the whole
  geometry bad before.
- `qb` closed by `x` is a closed spline (section 1.3); `limo` moves what is past the limo point out by the slack; both
  as section 1.3 has them, and checked (vs11-08, -09, -25; type 176's corners at 144 by 72).

### 9.2 Word shades 27 types

For cube (16), can (22), the ribbons (53, 54, 107, 108), folded corner (65), bevel (84), smiley (96), the scrolls (97,
98), the curved arrows (102 to 105) and the action buttons (189 to 200), Word's PDF paints, after the shape's fill,
faces in its colour lightened and darkened: 9DC3E6 also as B0CFEB (+20%: `lightenLess`), C4DBF0 (+40%: `lighten`),
7E9DB9 (80%: `darkenLess`) and 5E758A (60%: `darken`), DrawingML's four modes exactly, on faces DrawingML's presets of
those shapes have (a cube's top and side, a bevel's four, a can's lid, an action button's icon). The VML shapetypes
have no such paths, and Word paints the faces with the shapetype in the document too (vs31), so Word draws these types
from definitions of its own for the shading. docx4j's outline and first fill are Word's within 0.027 pt for every one
(41 probes adjusted, 27 at their defaults); the faces aren't drawn. Reach: at most 2,095 documents, 5,709 shapes, by
the 11 November survey's `o:spt` counts. CR-086 D13, decided 2026-11-16 (a): written from Word's drawings into a
resource, drawn in phase 2.

## 10. Phase 2 (2026-11-16)

Built as CR-086 section 6, phase 2, "As built". Against the oracle (docx4j-chart-render's `VmlShapeRendererTest`, 636
probes of vs10 to vs15, vs19-08 to -15 and vs30 to vs33, each read in its own document and drawn with its paint, by
CR-080's measure, the thickness of where the two paint differently, and the colours exact; and core's
`VmlGeometryWordTest`, Word's shaded faces against docx4j's mode by mode). These rules came from the oracle, not from
section 2:

### 10.1 Paint rules Word draws by

- **The join** is the stroke's `joinstyle` (the shape's, else its shapetype's: 114 of Word's 142 write `miter`), else
  round, as Part 4 has it; but a `v:rect`, a `v:image` and a `v:arc` are mitred (vs10), and **a set that is one filled
  axis-aligned rectangle is mitred** whatever its default (vs11-26, -33: a shape's own rectangle path; vs12-01: type 1),
  where a frame of two rectangles (vs11-16, -17) and an `nf` rectangle (vs11-18) are round. The connectors 33, 35 and
  36, which phase 1 wrote from Word's drawings, are mitred (vs32-11 to -13), as Word's own 34 says.
- **The cap** is the stroke's `endcap`, else flat: a line's, an arc's, a dashed rectangle's (vs14-31). A closed path's
  cap is unseen undashed (Word's PDF says round there).
- **A turn and a flip**: the shape is turned, then mirrored, about its box's centre (vs19-13, a right triangle turned 30
  and flipped across; the same as VML WordArt, cr083-phase4's wv46-12). Section 4's "mirrors first, then turns" is
  this read the other way round (a mirror then a turn of -30). **A `v:line` turns about its own centre**, its `from`
  and `to`'s (vs19-15, a line with no width or height).
- **Compound lines** are DrawingML's bands exactly at 3 and 6 pt (`thinThin` as `dbl` 1:1:1, `thinThick` 1:1:3 thick
  inside, `thickThin` 3:1:1 thick outside, `thickBetweenThin` as `tri`), their corners the line's join (a rectangle's
  square, where CR-080's are round). At 1 pt every style is drawn as two bands of a third each (vs14-38, -41, -44);
  where between 1 and 3 pt that starts isn't measured (docx4j: under 2 pt).
- **Arrowheads** are CR-080's DrawingML heads at Word's sizes (`block` triangle, `classic` stealth, `oval`, `diamond`;
  narrow/medium/wide and short/medium/long as sm/med/lg), but **`open` isn't DrawingML's `arrow`**: the V's centre
  apex is s back from the end (s the larger of the line's width and 2 pt), and the line stops there (vs14-59, -64, -75:
  at 1.5 pt the apex at 142, the outer tip at 143.49), where DrawingML's puts the outer tip at the end.
- **Shadows** are drawn as section 2.3 has them, each moved on the page after the shape's turn: every vs15 probe within
  0.1 pt but the perspective one (not drawn, `render.shape.vml_shadow`) and the extrusion (flat, `render.shape.vml_3d`).
- **Picture fills**: a tile at 0.75 pt a pixel (or `size`) from the box's top left less `origin` times the tile
  (vs13-33 to -35); a frame stretched, covering (`atLeast`) or fitted (`atMost`), centred, over the fill (vs13-36 to
  -39). Word draws a `pattern` from a 16-pixel cell at 0.36 pt a pixel (vs13-32), not the picture's: docx4j draws the
  picture in two colours at its own size and reports `render.shape.vml_fill`.
- **The shaded faces' colours are truncated**, where DrawingML's are rounded: 9DC3E6 lightenLess B0CFEB (176.6 to
  176), but DrawingML's 4472C4 lightenLess 698ED0 (207.8 to 208, CR-080 phase 0). Same factors (0.2, 0.4, 0.807, 0.6).
- **The faces as written** (`word-vml-shades.xml`): most are sets the shapetype's path already has, drawn `nf`, closed
  and filled in a mode (the ribbons' and ellipse ribbons' folds, the folded corner, the smiley's eyes, the action
  buttons' icons); the rest are regions between points it has (the cube's top and side, the bevel's and the action
  buttons' four bevels, the can's lid, the scrolls' rolls, the curved arrows' inner faces, each an arc of the outer
  ellipse and one of the inner). The end and beginning buttons (195, 196) fill their icons, sets the shapetype fills,
  darkened in place of the fill. All 68 shaded probes' faces within 0.005 pt of Word's, colours exact.
- **A bare length in a shape's style is pixels** on the shape's route (vs33-06), where `FOTextBoxes.pts`, which text
  boxes and pictures use, reads points.
- **A box of no size** (Word's `v:line`, `v:polyline` and `v:curve` with `from` and `to` in the page's points) is
  placed in the FO by its drawing's bounds: the fixups take a box of no height at offset 0 for one off the page.

### 10.2 In the measure, not in the drawing

- Connector 40 (vs32-16): Word's path starts with two curves of no length, which the measure strokes with a dot of its
  round join (0.40 pt).
- The curved arrows with their arrow's width moved (vs31-178, -181, -184, -187): 0.102 to 0.103 pt at the arrow's
  sharp mitred tip, which lengthens the geometry's 0.02 pt.
- A triangle head on a `v:curve` (vs14-77): 0.106 pt, as CR-080's fp31-069.
- Gradients and radial gradients are compared as regions only: Word's shadings' colours aren't read.
