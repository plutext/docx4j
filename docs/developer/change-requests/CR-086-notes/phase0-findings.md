# CR-086 phase 0 findings: how Word draws a VML shape

Copyright 2026, Plutext Pty Ltd. / This file is part of docx4j.

Status: rounds 1 and 2, the harvest and the load survey's VML pass (c) read (2026-11-16); phase 1's findings in section 9, phase 2's in section 10, phase 3's in section 11 (which corrects section 3 on two points), phase 4's in section 12, phase 4a's in 13, phase 5's in 14, round cr086-phase4b in 15, phase 4b's in 16.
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
  - **shaded** (no `o:hrnoshade`; and `o:hrstd="t"`, section 11.1) is Word's bevelled rule: the fill, then a frame of hairline rectangles, A0A0A0 at
    the top and left and E3E3E3 at the bottom and right (vs17-01, -09); `o:hrnoshade="t"` is the plain fill;
  - with no `fillcolor` the fill is white (VML's default; vs17-10, -11); a rule not `stroked="f"` is also stroked black
    0.75 pt (vs17-12);
  - in a table cell its width is the cell's (vs17-13). *Corrected in section 11.1: the column's, centred on the cell.*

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

## 11. Phase 3 (2026-11-16)

Built as CR-086 section 6, phase 3, "As built". Read against vs16 and vs17 again, and vs11-26: docx4j's PDFs of them by
both routes (`read_vml_shapes.py --out`), and Word's drawing in docx4j-chart-render's `VmlShapeRendererTest` (vs16, vs17
added to its fixture). Two corrections to section 3 first.

### 11.1 Corrections to section 3

- **A rule is bevelled only where it says `o:hrstd="t"`** (and not `o:hrnoshade`): vs17-02 to -07 and -14, with no
  `o:hrstd` and no `o:hrnoshade`, are a plain fill; vs17-10, `o:hrstd="f"`, likewise. Section 3 had "shaded (no
  `o:hrnoshade`)" alone.
- **In a table cell a rule is the column's width, not the cell's**, centred on the cell (vs17-13: 451.2 pt wide in a
  200 pt cell, its centre the cell's to 0.1 pt, overrunning it both ways).

### 11.2 Rules Word draws by

- **A text box's text rectangle is read in the box less its insets**: the inset and half the stroke are taken off the
  box first, and the element's text rectangle is that box's (a `v:roundrect`'s 1 - cos 45 of its radius in, as Office's
  spt 2's `textboxrect` has it; a `v:oval`'s inscribed square, spt 3's; a shapetype's own `textboxrect`), at that box's
  size. vs16-12: arcsize .3 of the inner 62.8 pt, not of the box's 72, puts the text 5.52 pt further in (Word 13.75,
  docx4j 13.72); vs16-13: 18.69 pt of the inner 127.6 (Word 18.72); vs11-26: a `textboxrect` from the middle puts the
  text at 72.0 of 144 pt, where the inset added to the rectangle's edge would have put it at 79.6 (Word 72.10).
- **Word's VML pixel is 1/300 inch.** The picture shapetype (spt 75) moves its path out by `pixelLineWidth`: at 300 an
  inch, a 3 pt line round a 100 pt picture is stroked from -1.68 to 101.44, Word's exactly (vs16-17, -19); at 96 an inch
  (phase 1's reading) it was -1.5 to 101.5. Only spt 75 uses the pixel values.
- **A rule's width and height are whole pixels of 1/300 inch**: 1.5, 3, 4 and 10 pt high drawn 1.44, 3.12, 4.08 and
  10.08; the 451.3 pt column 451.2 wide, its half 225.6; `o:hrpct="0"` one pixel (vs17).
- **A rule is a line of its paragraph, its leading above it.** In an 11 pt paragraph at a multiple of 1.15, the rule's
  foot is where a text line's baseline would be if its 2.01 pt of leading were above the text, not below as Word puts a
  text line's; the next line is where it is after a line of text (vs17-01, -08, -10: the foot 15.32 to 15.81 pt below
  the line above's baseline at 1.5, 4 and 10 pt high). docx4j moves the rule down by the leading in its line
  (`WordLayoutFixups.ruleLines`); `rule_lines.py` reads the place: 13 of 14 within 0.5 pt (the farthest 0.46).
- **A rule's bevel** is four lines of a pixel: the top and left A0A0A0, the right and bottom E3E3E3, the top's corners the
  shade and the bottom's the light, whatever the fill's colour (vs17-01, -09, -12); Word puts its lines on its grid (the
  right one 0.22 pt past the fill's edge), docx4j inside the fill.

### 11.3 Departures

- **A rule in a table cell** (vs17-13): docx4j's rule is 1.7 pt lower against the line above than Word's (outside a cell
  within 0.3). The local conversion's fonts aren't Word's (Carlito for Aptos: each cell paragraph 0.47 pt taller than
  Word's), and one probe can't separate the two. The table itself sits 5.9 pt left of Word's, which is the table's.

Settled by cr086-phase3a and -3b (section 11.5): a text box's shadow (vs16-15), a picture's frame in its line, and a
text box whose text runs down it.

### 11.4 Unmeasured, followed

- **A picture's frame turned or flipped**: the picture route draws the picture unturned, so the frame is unturned too.
- **A picture's shadow**: not drawn (phase 0 probed none).
- **A shadow's stroke between 1.25 and 1.5 pt**: stroked from 1.5 (section 11.5).
- **A picture's border in Word 2003's form other than `single`**: `double`, `dot` and the dashes as FO draws them.
- **A rule with text beside it in its paragraph**: the rule is a block of its own, so text before and after it is on
  lines of their own. To measure: "abc", a rule, "def" in one paragraph.
- **A rule in a paragraph with an exact line**: left on the baseline.

### 11.5 cr086-phase3a and -3b (2026-11-16)

Two rounds for the questions phase 3 left (Jason: "let's look in to the 3 'Departures and gaps'"): cr086-phase3a (bridge
157341a, VM go 265, 75 s: vs40 shadows, 10 probes; vs41 pictures stroked in their line, 6; vs42 text boxes whose text
runs down them, 8) and cr086-phase3b (go 267, 54 s: vs43 shadows by line width, 8; vs44 pictures with Word 2003's
borders, 5). All silent; read into `phase0-word.json` (`probes-phase3a.tsv`, `probes-phase3b.tsv`).

- **A filled shape's shadow is stroked from a 1.5 pt line**, as well as filled, in the shape's line width and join:
  every kind alike, a `v:shape` of type 1 or 202 or its own path, a `v:rect`, `v:roundrect` or `v:oval`, a text box or
  not (vs40, all at 2 pt; vs16-15); at 1.5, 1.75, 2.25 and 3 pt and an oval at 1.5 (vs43-04 to -08); not at 0.75, 1 or
  1.25 (vs43-01 to -03, vs15). So vs16-15 wasn't the text box: phase 0's shadows were all at 1 pt. An unfilled shape's
  shadow is its stroke (vs40-09, vs15-12), as phase 2 has it; an unstroked one's its fill (vs40-10).
- **A stroked picture in its line has no frame** (vs41): 3 pt solid, dashed and dotted, 8 pt and the default 0.75 pt
  alike, and the line is the unframed picture's (the picture at 105.1, the text after it at 179.35, as with none).
  Phase 3 had drawn one as the graphic's FO border, taking its room: wrong on both counts, and taken out.
- **A picture's borders in Word 2003's form are drawn in its line**: `w10:bordertop`, `-left`, `-bottom`, `-right`, their
  colour `o:bordertopcolor` and the like (vs44-01 to -03): outside the picture, taking their room (the picture 2.9 pt
  right of an unbordered one's, the text after it 5.76 pt), the bottom one on the baseline; a side alone where only it
  is written (vs44-02); the width's eighths of a point in whole pixels of 1/300 inch (24 drawn 2.88, 8 drawn 0.96); no
  colour black (Word's save writes `this`, vs44-03). A positioned picture's aren't drawn, and Word's save drops them
  (vs44-04, -05; its stroke still draws its frame). docx4j draws them as the graphic's FO border: within 0.1 pt of
  Word's against the baseline, the same width (77.76 against 77.78 pt).
- **A text box whose text runs down it** (`layout-flow:vertical`, vs42): its shape is drawn as the box, unturned
  (a gradient, a dash, a shadow, a `v:roundrect`'s corners, a turn of 30 all as a level box's), and its text set in by the
  insets at the box's own edges: top to bottom the first glyph 8.5 pt in from the box's right and 4.6 pt down (the inset
  and half the 2 pt line, 8.2 and 4.6, and the glyph's side), bottom to top 8.5 pt in from the left and 4.5 up from the
  foot; turned 30, the text level, as a level box's (section 10.1). docx4j's drawing in phase 3 as built was wrong (FOP
  neither turns an absolutely positioned child of a turned block-container nor places it in the container's unturned
  frame: drawn 72 by 144, 16.4 pt left of its place top to bottom, 9.2 pt above it bottom to top), and its text had been
  set 7.6 pt right and 4.6 pt up of Word's top to bottom, 0.9 pt outside the box bottom to top, since 17.2.0 (the
  turned container took the insets off its size, not as its place). Now the box is unturned, padded and indented as a
  level box, with the drawing, and the text turned in a container of its own placed at the inset: all 8 boxes Word's to
  0.01 pt, every first glyph within 0.33 pt, by both routes.

## 12. Phase 4 (2026-11-16)

Built as CR-086 section 6, phase 4, "As built". Against the oracle: vs18's 11 probes added to docx4j-chart-render's
`VmlShapeRendererTest` (707 probes, 21 files), each group drawn whole by `ShapeRenderer.drawVmlGroup`; and docx4j's PDFs
of vs18 by both routes.

### 12.1 Rules Word draws by

- **A member's box** is its `left`, `top`, `width` and `height` in its group's coordinates, mapped by `coordorigin` and
  `coordsize` (1,000 square where absent) to the group's box; a nested group's members in turn (section 4). A box is
  scaled, its drawing not: a member's line is its own width in any group (vs18-04, a 2 pt line in a group of 0.2 pt a
  unit).
- **A `v:line`, `v:polyline` or `v:curve` in a group** has its points in the group's coordinates, offsets from its
  position (vs18-04: `0,0` to `1000,500` corner to corner of the group); it turns about its points' centre, as a line
  does alone (section 10.1).
- **Turns and flips compose as VML's own**: turned, then mirrored (section 10.1). A group's turn moves each member's
  centre about the group's centre and adds to the member's turn (vs18-06); its flip mirrors the member's centre and
  the member with it (vs18-07). Under a member's own single mirror the group's turn is taken off the member's, the
  composition `M(g) R(g) M(c) R(c)` written as one turn and one mirror; this, beyond vs18-05 to -07, is the algebra,
  not measured (core's `VmlGroupTest` checks it against the transforms composed, every flip and turn).
- **The group's fill isn't its members'** (vs18-08), and a text box in a group is drawn with its shape and its text
  placed as a text box's alone (vs18-11: the text 208.20 pt from the page's left, Word's 208.15; by both routes).

- **A group in a header or footer is placed unwrapped.** Its wrap reserves its height in its flow, which in a footer is
  the footer's extent: a load-survey document's footer group (81.65 pt, 12.25 pt below its paragraph, wrapped `through`)
  moved the body's foot up and made 16 pages where Word's own count is 10 (docx4j's before phase 4: 11, the group not
  drawn). Unwrapped, it is 11 again. Inferred from Word's page count, not measured on a probe; a wrapped VML text box in
  a footer is placed by the same fixups and wasn't changed here.

### 12.2 In the measure, not in the drawing

- **vs18-06, a turned group**: Word's two members are 0.01 and 0.04 pt left of where the turn puts them, their boxes'
  left at 25.35 and 94.60 for 25.359 and 94.641, as if truncated to twips (rounding would give 94.65); the y's exact.
  Two points don't make a rule: docx4j puts them where the turn does (0.079 pt in the drawing, 0.106 in docx4j's PDF,
  named in the PDF comparison).

### 12.3 Unmeasured, followed

- A member's `left` or `top` with a unit (`10pt`) is read as that many of the group's units, as CR-083 phase 4 read a
  WordArt group's; Word writes bare numbers.
- A picture in a turned group is drawn by the picture route at its box, unturned (as a turned picture alone is); WordArt
  in one is turned with it (CR-083 phase 4 drew it unturned and reported `render.shape.vml`).
- A text box's text in a turned group stays level at its box, as a turned text box's alone does (section 11.5); one
  whose text runs down it (`layout-flow:vertical`) is set level in a group.
- Paint order: the group's shapes, then its WordArt and pictures, then its text boxes' text, over them all; Word paints
  members in document order, so a picture under a later shape shows over it in docx4j.

### 12.4 The load survey's documents with groups

408 documents holding a `v:group` outside any `mc:Fallback` (the VML pass (c)'s shards 00 to 03), converted by docx4j at
phase 3 (b513's classes) and at phase 4, both from the local corpus; Word's PDFs of them aren't to hand, so this is a
robustness and text check, not a fidelity one. The fidelity corpora hold one such document (real3's 10976, CR-083's
WordArt group, its score unchanged): Word's re-save writes a group as `wpg` with a VML Fallback.

- **Visitor, 408 documents**: the same 389 converted and the same 19 refused (packages docx4j can't load) by both; 156
  differ, 58,774 characters gained (groups' text boxes, until now lost), 25 lost over 5 documents (9 at most, digits and
  hyphens only: page numbers where a page moved, a word broken at another line's end); 315 s against 385 s.
- **XSLT, the first 100**: 94 converted by both, 35 differ, 12,007 characters gained, none lost.
- **Found and fixed on the way**: a `v:line` of no length (flat caps) drawn as an SVG of no width, which FOP scales by NaN:
  the PDF's page unreadable (two documents, 829 and 221 characters lost). It is phase 2's single-shape route, reached once
  a group's text box's own `w:pict` was converted; a drawing of no area now writes no SVG (`FOShapes.paintsNothing`).
- **Page counts**: 18 documents changed, each by content now drawn; against the page count Word saved in
  `docProps/app.xml`, 6 came to it, 10 went one page past it, 2 have none. Two read: an inline group 127 pt high (a
  banner Word shows, docx4j lost) pushing a page's last lines over; a group wrapped `topAndBottom` reserving its height
  where it falls, leaving a page almost empty after it, as a VML text box wrapped so is placed (the fixups'). Neither is
  the drawing's; both are the placement CR-086 left as it was.


## 13. Phase 4a: where a wrapped box takes room (round cr086-phase4a, 2026-11-16)

25 one-section documents (`build_phase4a.py`; `probes-phase4a.tsv`), mode 12, A4 with 72 pt margins, 70 one-line body
paragraphs in Aptos 11 pt (a line every 13.44 pt); saved by Word 16.0.20326.20318 through the bridge (to-vm 332), all
silent. The eight DrawingML twins met the Compatibility Checker on the docx save (Word wrote them as VML), not on the
PDF, which is drawn from the input as staged. Read by `read_phase4a.py`: each line's place from pdftotext, each shape's
rectangle from mutool's trace. docx4j's PDFs (visitor, faa3fc4ac) read the same way.

### 13.1 In the body, wrapped top and bottom

- **Every line whose box meets the shape's band goes below it; every other line stays.** The band is the shape's
  top to its foot (distances 0 here). It isn't the anchor paragraph's lines alone: relative to the paragraph at 30 pt
  (p4a-21, VML; p4a-32, a DrawingML shape), the anchor's line and the next paragraph's stand above the box, the third
  line below it.
- **At 0 pt, the line before the anchor paragraph goes below too** (p4a-20, 22, 23; 28, 29, 31): the box is at 125.7,
  the anchor paragraph's top at 125.76 (as if the position were taken down to the twip), so the previous line meets
  the band by 0.06 pt. VML and DrawingML alike.
- **Its width doesn't matter**: a box 144 pt wide (p4a-22, 31) clears the lines as one across the column does.
- **Relative to the page** (p4a-26, 400 pt down): the band is cleared where the box is, the lines after it carried on
  below it.
- **Too tall for what is left of the page** (p4a-24, 25, 30, at L48, 200 pt): the anchor paragraph and the shape go to
  the next page, the shape at its top and the paragraph below it. docx4j does this already.
- docx4j today (`anchorTextBox`, VML boxes and groups and DrawingML text boxes): a box at least 0.6 of the column wide
  reserves its height at its paragraph, the whole paragraph below it (at 30 pt, the anchor's line and the next
  below the box, Word's above it; at 0 pt, the previous line above it, Word's below); a narrower one, or one relative
  to the page, takes no room at all. `anchorImage` (DrawingML pictures and shapes without text): at 0 pt the previous
  line above the box; at 30 pt its rule (the lines of the anchor paragraph that fit above) puts the anchor's one line
  below the band, Word's above it with the next.

### 13.2 In a header

- **A shape wrapped top and bottom doesn't move the header's text** (p4a-10 a paragraph of only the box then one of
  text, p4a-11 the box in a paragraph of text, p4a-12 a DrawingML shape): the text stands where it would without it,
  under the box.
- **The body starts below the shape's foot**: L01's line from 89.4 to 90.3 for a box from 35.4 to 89.4 (VML 90.3,
  DrawingML 89.3), where a header of text ends at 72.
- docx4j today: VML moves the header's text below the box and the body below that (p4a-10 the body 25.9 pt low, p4a-11
  12.3); the DrawingML shape (`anchorImage`'s corpus 17 rule) leaves the body at the margin (17.5 pt high).

### 13.3 In a footer

- **A shape that would run off the page's foot is moved up onto it**: a box 80 pt high anchored at the footer
  paragraph's top (793.1) is drawn from 760.9 to 840.9 (VML), 761.9 to 841.9 (DrawingML); a VML group 81.65 high from
  759.65 to 841.3. Square, top and bottom and through, wide and narrow, a paragraph of only the shape or one of text,
  alike.
- **The body's foot**: unchanged in all eight (the last line at 756.9, as with the footer of text alone). The round
  can't tell whether the shape bounds the body: moved up, its top at 760.9 is below the last line's foot (757.4).
- docx4j today: the box at its paragraph's top, partly off the page (groups, the narrow box, the DrawingML shape) or,
  wide VML and DrawingML text boxes, reserving its height in the footer: the body's foot 54 pt high (4 lines).

### 13.4 Round 2 (cr086-phase4a2, 13 documents, the same day; three of them mode 15)

- **A footer's wrapped shape bounds the body**: a box 200 pt high (p4a-40 top and bottom, 41 square, 43 DrawingML) is
  moved up to the page's foot (640.9 to 840.9; DrawingML 641.9 to 841.9) and the body's last line ends above its top
  (636.2, where the footer of text alone has 756.9). Not wrapped (p4a-42), the box stays at its paragraph, running off
  the page (791.85 to 991.85), and the body is as without it. So round 1's footers were only short of the body.
- **A header's shape wrapped square** (p4a-44 VML, 46 DrawingML) is as one wrapped top and bottom (13.2): the header's
  text where it would be, the body below the shape's foot. Not wrapped (p4a-45), the body at the margin, the text in
  place: docx4j already does this.
- **Mode 15 differs in a header**: the box wrapped top and bottom (p4a-51) moves the header's text below it, as in the
  body (the second paragraph at 118.33, the body at 131.8); mode 12's (p4a-10) stays at 63.37. docx4j's reservation
  comes within 2.3 pt of mode 15's.
- **Distances** (p4a-47 VML `mso-wrap-distance-top`/`-bottom` 12 pt, 48 DrawingML distT/distB 12 pt): the band is the box
  grown by them: at 30 pt below its paragraph the anchor's line stays above (it ends 4.5 pt above the band), the next
  goes below the band's foot (281.6 and 281.1).
- **The line before at 0 pt**: in mode 15 a VML box still takes it below (p4a-49, at 125.7), a DrawingML shape doesn't
  (p4a-50, at 125.71, the line before above it); and it is the paragraph with its space after that meets the band
  (p4a-52: 6 pt after L04, the box at 131.7, L04 below it all the same).

### 13.5 Not measured

- A footer in mode 15; a header's shape wrapped square in mode 15; tight and through in a header; a footer's shape
  that isn't wrapped but in a paragraph of text; a shape relative to the page or the margin in a header or footer.

### 13.6 Side issue found

- In the reserving case docx4j drew a VML or DrawingML text box 7.45 pt right of Word's (its left inset and half its
  stroke), its text twice that (p4a-02, 10, 20 and the others reserving): in the flow the box's start-indent moved the
  box and then its content again.

### 13.7 A vertical reference Word's VML doesn't define

- A load-survey document's VML text box (655.4 by 131.55 pt, wrapped top and bottom, holding a table) says
  `mso-position-vertical-relative:paragraph`, a value Word's VML doesn't define (Word writes `text` for a box relative
  to its paragraph; `text`, `line`, `page`, `margin` and the four margin areas are its values). docx4j reads any value it
  doesn't know as the page, so the box stood at 35.57 pt on the page; as top and bottom, cleared there, it took the
  page's first paragraphs below it (145 pt) and the document a page more. What Word does with the value is unmeasured,
  and the document can't go to the bridge; so a box whose reference isn't one of Word's stays square, as before phase
  4a (`FOTextBoxes.KNOWN_VERTICAL_RELATIVE`).

## 14. Phase 5: HTML (2026-11-16)

No Word round: HTML has no Word to measure against. The drawing is the PDF's, and its placement is the one CR-080
phase 5 gave DrawingML (a box in its line). The gate is the load survey's documents with VML of their own, converted
to HTML before and after, by both routes.

### 14.1 The sample

- Two of the corpus's 235 directories (`00`, `7f`; about 25,000 documents) scanned for `w:pict` and `w:object` outside
  `mc:Fallback`, in the body, headers and footers: 2,613 documents with VML; 1,347 with a text box, shape, group or
  rule. Sample: 500 of those (random, seed 86) and 100 with VML pictures only. By kind (a document under each of its
  own): text box 212 (84 in a header or footer), shape 186 (43), group 65 (18), rule 70 (18), picture 139 (72), WordArt
  8 (5).

### 14.2 Words

- Visitor: 594 documents compared (6 fail to load before and after); 213 gain words, 32,861 in all, the text boxes'
  and groups' text HTML lost until now. 2 documents count 24 words lost, but not one character is lost: two runs
  ("…to the de" and "sired promotion.") were one span before and are two now, and the counter reads a word per text node.
- XSLT: 593 compared (one more times out at 180 s, before and after); 211 gain 31,638 words; none lost.
- Drawn: 6,533 boxes where there were 180 (the DrawingML shapes'), 1,911 text containers where there were 92, 74
  rules. The picture route's red `[null img]` marker, which stood for every VML shape that wasn't a picture: 6,441
  before, 21 after.
- The routes agree box for box in every document both convert.
- Time: the visitor 83.6 s to 88.6 s for the 600 documents (+6%; the most in one document 1.1 s); the XSLT 846 s to
  856 s (+1%).

### 14.3 Found on the way, then fixed (Jason, 2026-11-17: "fix those 2 things found on the way")

- **A `v:imagedata` naming no picture** (a `v:rect` or `v:roundrect` whose `v:imagedata` holds only an `embosscolor`,
  beside a `v:shadow type="emboss"`). Both outputs took any `v:imagedata` for a picture, so neither drew these
  shapes. Round cr086-phase5a (4 probes, `build_phase5a.py`) shows what Word does:
  - p5a-01 (the survey's form) is drawn exactly as p5a-02, the same shape without the `v:imagedata`: the fill and the
    emboss's two faces.
  - p5a-03 (a `v:rect`) and p5a-04 (a `v:shape` of type 75), each with a `v:imagedata` of no `r:id`, are drawn as
    shapes: the fill and stroke, and the stroke alone.
  - So a `v:imagedata` is a picture only where it names one (`VmlShapes.namesPicture`: `r:id`, `o:relid`, `r:pict`,
    `r:href`, `src`, `o:href`). PDF and HTML both use that rule, by both routes. docx4j now draws the same paths for
    p5a-01 to 04.
  - Not changed: docx4j's emboss faces are grey (0.80, 0.50) and drawn under the fill. Word's are the fill's tints
    (1 1 .761, .6 .6 .361) and drawn over it.
- **Two more causes of the markers**, found when the rule above left 4 of the 21:
  - A `w:pict` holding only a `v:shapetype` (one a `w:object` after it uses) now writes nothing in the visitor, as the
    XSLT already did.
  - A picture held by a `v:rect` (a Publisher-made document's) is now drawn by the picture route, in PDF and HTML.
    `WordXmlPictureE10` read only a `v:shape`, so the picture was lost.
  - The sample's markers are now 0.
- **A positioned VML picture in HTML.** The picture route wrote the VML style into the `img`
  (`position:absolute;margin-left:180pt;margin-top:252pt`). Pictures stood at those offsets from whatever box held
  them, and on a page of several they piled up at one place. Now the `img` keeps only `width`, `height` and
  `visibility` (`WordXmlPictureE10.htmlStyle`), and stands in its line as every drawing in HTML does.
- Not changed: a text box's `v-text-anchor` and its text's direction (`layout-flow`) aren't read in HTML, just as a
  DrawingML shape's turned text isn't (CR-080 D3). In the PDF its text runs down the box (phase 3); in HTML it stays
  level.
- Gates: b518 (the imagedata rule) against b517, and b519 (the `v:rect` picture) against b518, both on r91: 0 movers
  each, events equal.

## 15. Round cr086-phase4b: a header's or footer's wrapped shape and the body (2026-11-17)

Jason, 2026-11-17: "Run Word round cr086-phase4b". The round covers fop/CR-048 §8.4's four questions (its D4), the
header floating table (§2), and §9's letterhead cell and edge cases. There are 21 probes (`build_phase4b.py`,
`read_phase4b.py`), Word 16.0.20326.20318, all opened silently. Mode 12 unless stated; A4, 72 pt margins, header and
footer at 35.4 pt.

The control is a body whose top is at the margin: L01's yMax is 85.45 (p4b-08, p4b-11). A body line is 13.44 pt, so a
line's top is its yMax less 13.44.

### 15.1 A narrow box at the header's top (144 by 54, 35.4 to 89.4)

- **Wrapped square, VML and DrawingML (p4b-01, 02): the body's lines run beside the box**, as beside a square
  obstacle in the body.
  - L01's two lines start at x 225.9 (VML) and 225.2 (DML): the box's right edge (216) plus its 9 pt distance.
  - They sit at the usual heights (yMax 85.45 and 98.9).
  - L02 is back at x 72 (yMax 112.3, top 98.9), below the box's foot.
- **Wrapped top and bottom (p4b-03): the body goes below the box**, L01 yMax 103.69 (top 90.25). This is 4a's
  column-wide box's 90.3; the width is irrelevant, as in the body.

### 15.2 A header box below the margin: Word clears it wherever it is

- **Just below the margin.** Every line that meets the box's band goes below it, at any wrap:

  | Probe | Box | L01 yMax (top) |
  |---|---|---|
  | p4b-04, VML top and bottom | 80 to 134 | 147.88 (134.44) |
  | p4b-06, VML square, column-wide | 80 to 134 | 147.88 (134.44) |
  | p4b-07, DML | 80 to 134 | 147.40 (133.96) |
  | p4b-20, mode 15 | 80 to 134 | 147.88 (134.44) |
  | p4b-05, VML | 73 to 127 | 141.16 (127.72) |

- **Mid-page (p4b-08):** a box relative to the page at 300 to 354. L01 is at the margin; L16 ends at 286.89 and L17
  starts at 354.83. The body's lines skip the band as they skip a body obstacle's, so 4 lines fewer fit on the page.
- So a header's wrapped shape is an obstacle to the body on every page, wherever it is. It is not only an edge that
  the body starts below.

### 15.3 Distances (12 pt)

- **Below a header box (35.4 to 89.4).** L01 yMax 115.69 for VML (p4b-09) and 114.73 for DML (p4b-10). Without the
  distance they are 103.69 and 102.73 (p4b-12, 13). The band is the box grown by its distance.
- **Above a footer box (640.9 to 840.9, p4b-11).** The last line's yMax is 622.74 (L41), against 636.2 without the
  distance (p4a-40): one line fewer, and the body's foot is above 628.9.

### 15.4 A margin-relative shape (a blue box 0 pt below the margin, not wrapped): fop/CR-048 D3

- **The header's wrapped box doesn't move it.** The blue box is at 72.0, the stated margin:
  - under a VML box at the header's top (p4b-12), where the body itself starts at 90.25;
  - under the DML twin (p4b-13);
  - under a box below the margin (p4b-14).
- **A header of text does move it (p4b-15, the control).** Four lines, the last ending at 102.49: the blue box is at
  102.55, as Enterprise CR-001 §6.6 item 73's rule has it.
- **Mode 15 (p4b-21).** The header's text goes below the DML box (yMax 117.37), and the blue box follows the text, to
  117.48.
- So the margin a shape is placed from is the header's text's (item 73), not the body's edge as a wrapped shape moves
  it. CR-048 §3.6 keeps to the text's edges, its default.

### 15.5 A header's floating table (one cell 54 pt high): the body clears it as it clears a shape

- p4b-16, at the page's 35.4 (35.76 to 89.30): L01 yMax 103.21 (top 89.77).
- p4b-17, at its paragraph (36.00 to 89.54): L01 yMax 103.45 (top 90.01).
- The header's paragraph after the table stays on its line (yMax 48.73), in the table's band, as a wrapped shape
  leaves the header's text in mode 12.
- docx4j today leaves a header's floating table in the region's flow. So the table takes room in the header, the
  header's text goes below it, and the extent is the table and the text. Every floating-table path in
  `WordLayoutFixups` (`anchorFloatingTable`, `floatFloatingTable`, `inFlowOffset`) returns unless the table's parent
  is the `fo:flow`. So none marks a header's table, and docx4j's FO for p4b-16 and 17 has no `fox:wrap`, by either
  route.

### 15.6 A box in a header table's cell doesn't move the body

- The setup: a letterhead table of one row, exactly 30 pt, with a 200 by 60 box wrapped top and bottom in its second
  cell (VML 36.65 to 96.65, p4b-18; DML 35.90 to 95.90, p4b-19).
- The body starts below the header's text (Header text yMax 79.45; L01 yMax 92.65, top 79.21).
- Its first line runs under the box (L01's words at x 298 to 498, y 79.2 to 92.7).

### 15.7 For fop/CR-048

- **What its reach models correctly:** a band that reaches the body's edge from the header's top (p4b-03, 09, 10, 12,
  13, 21; 4a's p4a-10 to 12, 44, 46) and the footer's (p4b-11; p4a-40, 41, 43), with the distances (15.3).
- **What it doesn't model:**
  - A band below the margin: Word clears it at any distance, mid-page included (15.2). Design B, the region's marked
    shapes as obstacles on every page, models it. A tolerance of about a line would cover p4b-04 and 05 (8 pt and
    1 pt below) but not p4b-08.
  - A narrow box wrapped square: Word runs the body beside it (15.1). The reach would move the whole body below a
    144 pt box where Word wraps two lines beside it; design B models this case too.
- **D3 is answered:** margin-relative shapes stay on the text's edges (15.4).
- **What docx4j marks** (fop/CR-048 §3.2, D2):
  - Not a shape in a header table's cell (15.6).
  - Not a narrow square box until design B (15.1).
  - A header's floating table, which Word clears (15.5), would need docx4j to position it first. Today it stays in
    the region's flow.

## 16. Phase 4b: a header's or footer's wrapped shape, as built (2026-11-17)

Jason, 2026-11-17: "start CR-086 phase 4b". Docx4j marks the shape for fop/CR-048's renderer (design A, drop r92); CR
§6 phase 4b's As built has the rule. Read here: the rounds' probes converted by docx4j on r92 (the visitor; Word's
fonts, `~/fidelity-fonts/vm-common`), before (4a009ee45) and after, against Word's PDFs, by `read_phase4b.py`. L01 is
the body's first line's yMax; "last" is page 1's last body line; "box" the yellow shape's top and foot.

| Probe | Word L01 | Word last | Word box | before L01 | before last | before box | after L01 | after last | after box |
|---|---|---|---|---|---|---|---|---|---|
| p4a-02 | 85.45 | L51 756.93 | 760.9-840.9 | 85.66 | L47 703.35 | 713.1-793.1 | 85.66 | L51 757.06 | 761.9-841.9 |
| p4a-03 | 85.45 | L50 756.93 | 760.9-840.9 | 85.66 | L46 703.35 | 713.1-793.1 | 85.66 | L50 757.06 | 761.9-841.9 |
| p4a-04 | 85.45 | L51 756.93 | 760.9-840.9 | 85.66 | L47 703.35 | 713.1-793.1 | 85.66 | L51 757.06 | 761.9-841.9 |
| p4a-05 | 85.45 | L50 756.93 | 760.9-840.9 | 85.66 | L50 757.06 | 793.1-873.1 | 85.66 | L50 757.06 | 761.9-841.9 |
| p4a-06 | 85.45 | L50 756.93 | 759.6-841.3 | 85.66 | L50 757.06 | 805.3-887.0 | 85.66 | L50 757.06 | 760.2-841.9 |
| p4a-07 | 85.45 | L51 756.93 | 760.9-840.9 | 85.66 | L51 757.06 | 793.1-873.1 | 85.66 | L51 757.06 | 761.9-841.9 |
| p4a-08 | 85.45 | L50 756.93 | 761.9-841.9 | 85.66 | L46 703.35 | 713.1-793.1 | 85.66 | L50 757.06 | 761.9-841.9 |
| p4a-09 | 85.45 | L50 756.93 | 761.9-841.9 | 85.66 | L50 757.06 | 793.1-873.1 | 85.66 | L50 757.06 | 761.9-841.9 |
| p4a-10 | 103.69 | L49 761.73 | 35.4-89.4 | 129.92 | L47 761.03 | 35.4-89.4 | 103.06 | L49 761.03 | 35.4-89.4 |
| p4a-11 | 103.69 | L50 761.73 | 35.4-89.4 | 116.49 | L49 761.03 | 35.4-89.4 | 103.06 | L50 761.03 | 35.4-89.4 |
| p4a-12 | 102.73 | L49 761.01 | 35.4-89.4 | 85.66 | L50 757.06 | 35.4-89.4 | 103.06 | L49 761.03 | 35.4-89.4 |
| p4a-40 | 85.45 | L41 636.18 | 640.9-840.9 | 85.66 | L37 582.50 | 593.1-793.1 | 85.66 | L41 636.21 | 641.9-841.9 |
| p4a-41 | 85.45 | L42 636.18 | 640.9-840.9 | 85.66 | L38 582.50 | 593.1-793.1 | 85.66 | L42 636.21 | 641.9-841.9 |
| p4a-42 | 85.45 | L51 756.93 | 791.9-991.9 | 85.66 | L51 757.06 | 793.1-993.1 | 85.66 | L51 757.06 | 793.1-993.1 |
| p4a-43 | 85.45 | L42 636.18 | 641.9-841.9 | 85.66 | L51 757.06 | 793.1-993.1 | 85.66 | L42 636.21 | 641.9-841.9 |
| p4a-44 | 103.69 | L49 761.73 | 35.4-89.4 | 129.92 | L47 761.03 | 35.4-89.4 | 103.06 | L49 761.03 | 35.4-89.4 |
| p4a-45 | 85.45 | L50 756.93 | 35.4-89.4 | 85.66 | L50 757.06 | 35.4-89.4 | 85.66 | L50 757.06 | 35.4-89.4 |
| p4a-46 | 102.73 | L50 761.01 | 35.4-89.4 | 85.66 | L51 757.06 | 35.4-89.4 | 103.06 | L50 761.03 | 35.4-89.4 |
| p4a-51 | 131.80 | L48 762.93 | 35.4-89.4 | 129.92 | L48 761.03 | 35.4-89.4 | 129.92 | L48 761.03 | 35.4-89.4 |
| p4b-01 | - | L50 756.93 | 35.4-89.4 | 85.66 | L51 757.06 | 35.4-89.4 | 85.66 | L51 757.06 | 35.4-89.4 |
| p4b-02 | - | L50 756.93 | 35.4-89.4 | 85.66 | L50 757.06 | 35.4-89.4 | 85.66 | L50 757.06 | 35.4-89.4 |
| p4b-03 | 103.69 | L49 761.73 | 35.4-89.4 | 85.66 | L50 757.06 | 35.4-89.4 | 103.06 | L49 761.03 | 35.4-89.4 |
| p4b-04 | 147.88 | L46 765.81 | 80.0-134.0 | 174.52 | L44 765.35 | 80.0-134.0 | 174.52 | L44 765.35 | 80.0-134.0 |
| p4b-05 | 141.16 | L46 758.85 | 73.0-127.0 | 167.52 | L44 758.35 | 73.0-127.0 | 167.52 | L44 758.35 | 73.0-127.0 |
| p4b-06 | 147.88 | L47 765.81 | 80.0-134.0 | 174.52 | L45 765.35 | 80.0-134.0 | 174.52 | L45 765.35 | 80.0-134.0 |
| p4b-07 | 147.40 | L46 765.33 | 80.0-134.0 | 85.66 | L50 757.06 | 80.0-134.0 | 85.66 | L50 757.06 | 80.0-134.0 |
| p4b-08 | 85.45 | L46 757.89 | 300.0-354.0 | 85.66 | L51 757.06 | 300.0-354.0 | 85.66 | L51 757.06 | 300.0-354.0 |
| p4b-09 | 115.69 | L48 760.29 | 35.4-89.4 | 141.92 | L46 759.61 | 35.4-89.4 | 115.06 | L48 759.61 | 35.4-89.4 |
| p4b-10 | 114.73 | L49 759.57 | 35.4-89.4 | 85.66 | L51 757.06 | 35.4-89.4 | 115.06 | L49 759.61 | 35.4-89.4 |
| p4b-11 | 85.45 | L41 622.74 | 640.9-840.9 | 85.66 | L38 582.50 | 593.1-793.1 | 85.66 | L41 622.78 | 641.9-841.9 |
| p4b-12 | 103.69 | L49 761.73 | 35.4-89.4 | 129.92 | L47 761.03 | 35.4-89.4 | 103.06 | L49 761.03 | 35.4-89.4 |
| p4b-13 | 102.73 | L49 761.01 | 35.4-89.4 | 85.66 | L50 757.06 | 35.4-89.4 | 103.06 | L49 761.03 | 35.4-89.4 |
| p4b-14 | 147.88 | L46 765.81 | 80.0-134.0 | 174.52 | L44 765.35 | 80.0-134.0 | 174.52 | L44 765.35 | 80.0-134.0 |
| p4b-15 | 115.93 | L49 760.77 | - | 116.20 | L49 760.75 | - | 116.20 | L49 760.75 | - |
| p4b-16 | 103.21 | L49 761.49 | 35.8-89.3 | 116.49 | L48 761.03 | 35.6-89.2 | 116.49 | L48 761.03 | 35.6-89.2 |
| p4b-17 | 103.45 | L50 761.49 | 36.0-89.5 | 116.49 | L49 761.03 | 35.6-89.2 | 116.49 | L49 761.03 | 35.6-89.2 |
| p4b-18 | 92.65 | L50 764.37 | 36.6-96.7 | 92.49 | L50 763.89 | 35.6-95.6 | 92.49 | L50 763.89 | 35.6-95.6 |
| p4b-19 | 92.65 | L50 764.37 | 35.9-95.9 | 92.49 | L50 763.89 | 35.6-95.6 | 92.49 | L50 763.89 | 35.6-95.6 |
| p4b-20 | 147.88 | L46 765.81 | 80.0-134.0 | 174.52 | L44 765.35 | 80.0-134.0 | 174.52 | L44 765.35 | 80.0-134.0 |
| p4b-21 | 130.84 | L47 762.21 | 35.4-89.4 | 85.66 | L50 757.06 | 35.4-89.4 | 85.66 | L50 757.06 | 35.4-89.4 |

### 16.1 Read

- **Header, the band reaching the body's top** (p4a-10 to 12, 44, 46; p4b-03, 09, 10, 12, 13): L01 at 103.06 for
  Word's 103.69 (VML) and 102.73 (DrawingML), 115.06 with 12 pt below for 115.69 and 114.73. The header's own text is
  where Word's is (p4a-10 62.49 for 63.37; p4a-11 49.06 for 48.73); before, VML had moved it below the box and the
  body 12 to 26 pt low, and DrawingML left the body at the margin, 17 pt high. Width doesn't matter (p4b-03, 144 pt).
- **Footer** (p4a-40, 41, 43; p4b-11): the 200 pt box at 641.9 to 841.9 (Word's DrawingML; its VML at 640.9 to 840.9,
  1 pt higher, not emulated) and page 1's last line at Word's, line for line (636.21 for 636.18; 622.78 for 622.74 with
  12 pt above). Before, VML reserved the box in the footer (the last line 54 pt high) and DrawingML left it off the
  page. Round 1's 80 pt footers (p4a-02 to 09): the boxes moved up onto the page, Word's place to 1 pt, and the four
  lines p4a-02, 03, 04 and 08 had lost to the reservation back.
- **Unchanged, as designed:** a narrow square box (p4b-01, 02: Word runs two lines beside it; the renderer doesn't
  count a band with room beside it, so the body is at the margin, as before); a band below the margin (p4b-04 to 08,
  14, 20: placed as before, the VML box's reservation 26.6 pt low of Word's, the DrawingML shape's and the page's at the
  margin); not wrapped (p4a-42, 45); mode 15 (p4a-51; p4b-20, 21); a header's floating table (p4b-16, 17); a box in a
  header table's cell (p4b-18, 19); p4b-15's text-only header.
- **The margin-relative box** (p4b-12): at 72.0, Word's; before, 116.26 (it had followed the VML box's reservation).
- **Corpus 12363** (real2, real-c2; Word's PDF): a header picture 90.75 by 110.25 pt wrapped top and bottom, 25.25 pt
  above its paragraph at the page's top (a header distance of 0). Word draws it from 0 to 110.25, moved down onto the
  page, the body below it (L01 122.85). docx4j drew it at -25.25 and, marked there, put L01 at 99.60; moved down as
  Word moves it, at 124.85. Round cr086-phase4b2 confirms the rule (16.3).

- **Load survey** (397 documents of dirs 00 and 7f with a header or footer shape wrapped, every third of 1,189; a
  copy of the build counting `regionPlace`'s answers): 74 marked. Of the rest, a header's from mode 15 193, a band
  short of the body's edge 87, margin-relative 24, in a table cell 19, after a table in the region 19 (documents,
  some in more than one). 66 of the 74 convert the same, every word in place. 7 move, all letterhead pictures or
  banners wrapped square across the column, each as the rule has it: the body at the picture's foot (001d07e4 +55.5,
  004e28bc +14.7, 7f2b2bc5 +78.0, 0045f1ba +2.6, 7f65c3ce 12 to 10 pages for Word's 11), above a footer's picture
  (7f53feb6, 77 to 79 pages), or the header's text no longer below a reserved picture (7f67d106, -13.8). Word's PDFs of
  survey documents aren't to be had, so the rule is the probes', not checked on these.

### 16.3 Round cr086-phase4b2: a header's shape above the page (2026-11-17)

Jason, 2026-11-17: "stage a probe for a Word round" (`build_phase4b2.py`, `probes-phase4b2.tsv`); 8 probes, Word
16.0.20326.20318, all opened silently (to-vm 338, go 278). A 451.3 by 110 shape and a paragraph "Header text"; header
distance 0 unless stated; mode 12 unless stated. Word's saved docx keep the offsets as written: the move is Word's
layout's, not its file's.

| Probe | Case | Word: shape, L01 | docx4j before | docx4j after |
|---|---|---|---|---|
| p4c-01 | DrawingML, top and bottom, -25 from its paragraph | 0-110, 123.40 | -25-85, 85.66 | 0-110, 123.66 |
| p4c-02 | VML text box, as 01 | 0.5-110.5, 124.36 | 0-110, 150.52 (reserved) | 0-110, 123.66 |
| p4c-03 | DrawingML, square, as 01 | 0-110, 123.40 | -25-85, 85.66 | 0-110, 123.66 |
| p4c-04 | DrawingML, not wrapped, as 01 | -25-85, 85.45 | -25-85, 85.66 | -25-85, 85.66 |
| p4c-05 | header distance 35.4, -50 from its paragraph | 0-110, 123.40 | -14.6-95.4, 85.66 | 0-110, 123.66 |
| p4c-06 | -25 from the page | 0-110, 123.40 | -25-85, 85.66 | 0-110, 123.66 |
| p4c-07 | mode 15, as 01 | -25-85, 126.52, header text 113.05 | -25-85, 85.66 | -25-85, 85.66 |
| p4c-08 | at its paragraph, 0 (control) | 0-110, 123.40 | 0-110, 85.66 | 0-110, 123.66 |

- **A header's wrapped shape that would start above the page is moved down onto it**, its top at the page's, the body
  below it as below the same shape at 0 (p4c-08): top and bottom or square, VML or DrawingML, relative to its
  paragraph or to the page. The mirror of the footer's (13.3, 13.4).
- **Not wrapped, it isn't moved** (p4c-04), as a footer's isn't (p4a-42).
- **Mode 15 is different** (p4c-07): the shape stays above the page; the header's text goes below its band (the shape's
  paragraph's line below 85, "Header text" at 113.05) and the body below the text (126.52), as in the body (13.1) and
  p4a-51. docx4j places a mode 15 header's shape as before: here 41 pt high. A rule of its own, not phase 4b's.

### 16.2 Not done

- **On Apache FOP** (the extent pre-pass, `FOPAreaTreeHelper.calculateHFExtents`) nothing changes: the pre-pass isn't
  taught the rule. CR §6 planned it for both.
- **Design B** (fop/CR-048 §8.7): a header's band below the margin, and a narrow square box's lines beside it.
- **A header's floating table** (15.5): docx4j would need to position it first.
- **Mode 15 headers** (16.3, p4a-51): the header's text below the shape's band; docx4j's VML reservation comes near, its
  DrawingML shape leaves the body at the margin.


## 17. Round cr086-phase4c: a mode 15 header's and footer's wrapped shape (2026-11-17)

Jason, 2026-11-17: "start CR-086 phase 4c". There are 18 probes (`build_phase4c.py`, `probes-phase4c.tsv`), Word
16.0.20326.20318, all opened silently (to-vm 340, go 280). Mode 15 unless stated; A4, 72 pt margins, header and footer
at 35.4 pt (p4d-06: 0); a shape's paragraph holds only the shape unless stated, then a paragraph "Header text". Read by
`read_phase4b.py <dir> p4d`; a line's yMax, its top 13.44 above. docx4j's column is b523's (97a318f39 on r92).

| Probe | Case | Word: header's lines; L01 | docx4j b523 |
|---|---|---|---|
| p4d-01 | DML square, 451.3 x 54 at 0 | 117.37; 130.84 | 62.49; 85.66 |
| p4d-02 | VML square, as 01 | 118.33; 131.80 | 116.49; 129.92 (reserved) |
| p4d-03 | VML square, 144 x 54 | 63.37 at x 225.9; 85.45 at x 225.9, L02 at 72 below the box | 62.49 at 72; 85.66 across the box |
| p4d-04 | DML square, as 03 | 63.37 at x 225.2; as 03 | as 03 |
| p4d-05 | VML top and bottom, 144 x 54 | 118.33; 131.80 | 62.49; 85.66 (narrow: no room) |
| p4d-06 | VML 451.3 x 110 at -25, header distance 0 | box -25 to 85; 113.53; 127.00 | box 0 to 110; 137.09; 150.52 |
| p4d-07 | DML 451.3 x 54 16 pt down in the first of three lines | 48.73, 118.81, 132.28; 145.72 | 119.06, 132.49, 145.92; 159.35 |
| p4d-08 | VML, as 07 | 48.73, 119.29, 132.76; 146.20 | as 07 |
| p4d-09 | VML at 0 in a paragraph "Header" | 103.69, 117.13; 130.36 | 103.06, 116.49; 129.92 |
| p4d-10 | DML 20 pt down in the one paragraph "Header text" (band 55.4 to 109.4) | 48.73; 122.92 | 123.06; 136.49 |
| p4d-11 | VML, 12 pt below | 130.36; 143.80 | 128.49; 141.92 |
| p4d-12 | DML, distB 12 pt | 129.40; 142.84 | 62.49; 85.66 |
| p4d-13 | VML group | 118.33; 131.80 | 62.49; 85.66 |
| p4d-14 | DML picture | 117.37; 130.84 | 62.49; 85.66 |
| p4d-15 | mode 14, VML at 0 (p4a-51) | 63.37; 103.69 | 62.49; 103.06 |
| p4d-16 | footer, VML 451.3 x 200 | box 590.85 to 790.85; last L37 582.40 | box 641.9 to 841.9; L41 636.21 |
| p4d-17 | footer, DML, as 16 | box 591.85 to 791.85; L37 582.40 | as 16 |
| p4d-18 | footer, "Footer text" holding a VML 451.3 x 54, then a line | box 724.9 to 778.9; 793.19, 806.63; L47 716.85 | box 725.64 to 779.64; 793.31, 806.73; L47 716.78 |

### 17.1 A mode 15 header: the body's rule in the header's flow

- **The header's lines that meet the shape's band go below it; the others stay**, as in the body (13.1). In p4d-07
  and 08 the first line (35.4 to 48.84) stays above a band from 51.4; the next two go below its foot (105.4); the body
  starts below them. A shape at 0 in a paragraph of text takes its own line below it (p4d-09).
- **Wrap square across the column is the same as top and bottom** (p4d-01, 02 against p4b-21, p4a-51). So is a
  narrow box wrapped top and bottom (p4d-05). A narrow box wrapped square has the header's text run beside it
  (p4d-03, 04: "Header text" at x 225.9, the box's edge plus its 9 pt), and the body's first line too, as in mode 12
  (p4b-01, 02).
- **The distances grow the band** (p4d-11, 12: 12 pt below, the next line 12 pt lower).
- **A group and a picture are as a shape** (p4d-13 as p4d-02's VML; p4d-14 as p4d-01's DrawingML).
- **The shape isn't moved onto the page** (p4d-06, p4c-07): at -25 to 85, the shape's paragraph's line goes below 85
  and the rest follow.
- **A band reaching below the header's text bounds the body** (p4d-10: the line stays above a band from 55.4, the body
  starts below its foot, 109.4), as mode 12's mark does.
- VML's lines stand 0.5 pt below DrawingML's twins' (as in the body).
- **Mode 14 is mode 12's** (p4d-15: the header's text unmoved, the body below the box). The rule is mode 15's.

### 17.2 A mode 15 footer: the shape in the footer's flow

- **The shape isn't moved up onto the page; the footer's lines that meet its band go below it and the footer grows up**
  (p4d-16, 17: a 200 pt box in a paragraph of its own is at 590.85 to 790.85, its paragraph's line under it to the
  footer's foot, 806.5; the body's last line ends above the box's top). In mode 12 the box is moved up to 640.9 to
  840.9 and the footer's line stays (p4a-40, 43).
- p4d-18: a 54 pt box in "Footer text" is above that line and the next, the body's foot above it. docx4j's reservation
  already has it (within 0.75 pt).

### 17.3 For the build

- In mode 15, a header's or footer's shape wrapped top and bottom, or square across the column, is placed by the body's
  rule (`anchorTextBox`, `anchorImage`, phase 4a) in the region's flow: its band reserved at the line it meets, its
  offset kept (not floored at 0, nor moved onto the page). A narrow square one stays as before (no room; a departure, as
  in the body and mode 12).
- Where the band reaches below the region's text (p4d-10), phase 4b's mark keeps the body clear of it.
- docx4j today: a VML box at 0 is near (p4d-02, 09, 11, 18 within 2 pt); everything else is 13 to 45 pt out.

### 17.4 As built (2026-11-17)

`WordLayoutFixups.regionBand` (CR §6 phase 4c As built). docx4j's PDFs on r92 (visitor; the pre-pass route,
`measuredRegionExtents=false`, the same), header's lines; L01 (Word's in brackets):

| Probe | docx4j after | docx4j b523 |
|---|---|---|
| p4d-01 | 116.5, 143.3; 129.92 (117.37; 130.84) | 62.5; 85.66 |
| p4d-05 | 116.5; 129.92 (118.33; 131.80) | 62.5; 85.66 |
| p4d-06 | box -25 to 85; 112.1; 125.52 (113.53; 127.00) | box 0 to 110; 150.52 |
| p4d-07, 08 | 49.1, 119.1, 132.5; 145.92 (48.73, 118.81, 132.28; 145.72) | 119.1, 132.5, 145.9; 159.35 |
| p4d-10 | 49.1; 123.06 (48.73; 122.92) | 123.1; 136.49 |
| p4d-12 | 128.5; 141.92 (129.40; 142.84) | 62.5; 85.66 |
| p4d-13 | 116.5; 129.92 (118.33; 131.80) | 62.5; 85.66 |
| p4d-14 | 116.5; 129.92 (117.37; 130.84) | 62.5; 85.66 |
| p4d-16, 17 | box 593.1 to 793.1; last L37 582.50 (590.85; L37 582.40) | box 641.9 to 841.9; L41 |

Unchanged (already within 2 pt): p4d-02, 09, 11, 15, 18. Unchanged and a departure: p4d-03, 04 (a narrow square box: the
header's text and the body's first line not beside it). The 1 to 2 pt left is the line under a paragraph holding only
the shape: Word's 14.5 (DrawingML) or 15.5 (VML), docx4j's the pitch, 13.44.
