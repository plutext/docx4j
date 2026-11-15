# CR-083 phase 6: 3-D WordArt (design measurements, then findings)

Phase 6 draws WordArt's and body text's 3-D (`a:scene3d` and `a:sp3d` in a WordArt's `wps:bodyPr`; `w14:props3d` and
`w14:scene3d` in a run's `w:rPr`) with CR-081's 3-D renderer (`Scene3D`, CR-081 phases 5a, 5b-1 and 5b-2, all done).
Until now such text is drawn flat with its fill, outline and effects, and reported `render.wordart.flat_3d` (D10).
Jason, 2026-11-14: "design Phase 6 (3-D WordArt) then have fable review the design. you may adopt fable's suggestions
then commence implementation."

This note holds what is known before the round (section 1), the design (section 2), the round (section 3), the gate
(section 4), the steps (section 5), the design's review (section 6), whose 31 findings were all adopted (sections 1 to
5 are as revised by it), step 1 built (section 7), which corrected section 2.1 once more, the round read (section 8),
which corrected it again and found the bevel's shading on glyphs, and that reading's review by Fable and what followed
(section 9: section 8's numbers are restated there, by a stricter measure), and the second round, cr083-phase6b, read
(section 10), reviewed and the third round staged (sections 10.4 and 10.5), and the third round read (section 11), built on
(section 12), and the fourth round read (section 13), and the walls' round (section 14); phase 6 closed (section 15). The decisions it proposes are
D25 to D30 in the CR (§8), left as proposed.

## 1. What is known before the round (2026-11-14)

From phase 0's 3-D probes, read again for this design with a reader of their pictures (wa60-3d, 12 probes;
wb60-body-3d, 5; the gallery's 3-D styles 5 and 10 in wg10, wg11, wg12 and wg20), and CR-081's findings on a 3-D
shape (phase 5a findings sections 5 and 6); read again by the review (section 6) with each picture's colours. Word
365 2608; the text Aptos 36 pt (the second run of each body probe 14 pt); pictures at 200 dpi.

### 1.1 WordArt with the body's 3-D (`wps:bodyPr` `a:scene3d`, `a:sp3d`)

Word's own forms: its Bevel writes `a:scene3d` (orthographicFront, threePt from t) and `a:sp3d` (bevelT, extrusionH
4.5 pt) in the body properties *and* `w14:props3d` (the same bevel and depth, warmMatte) on each run (wa60-01, -02;
phase 0 section 9); its 3-D Rotation writes the body's camera alone (wa60-03); both together (wa60-04). The gallery's
styles 5 and 10 write the body's `a:scene3d` with a light rig of their own (soft with `rev` 260 degrees; harsh) and
`a:sp3d`, and the same `w14:props3d` on the run, with no `w14:scene3d` (`styles-word.tsv`).

| Probe | What | Word's PDF |
|---|---|---|
| wa60-01, -02 | Bevel, front camera, black and gold | one picture, 143.3 by 44.9 pt: the box across (142.6) by its text rectangle down (44.1), 0.3 to 0.5 pt more each side; no text |
| wa60-03 | 3-D Rotation (isometricLeftDown), the body's camera alone | one picture 102.1 by 94.9, centred on that frame's centre within 0.1 pt; **one colour** (black): the face projected, unlit, no depth |
| wa60-04 | the same with the bevel on the body and the runs | the same box; 78 greys to 79 and 2.8 times wa60-03's coverage: bevel and depth drawn, lit |
| wa60-09 | the body's isometricOffAxis1Right **and its `a:sp3d`** (bevel 3 pt, depth 4.5 pt); **no `w14:props3d`** on the run | one picture 128.9 by 150.5, centred on the frame (the box across by its text rectangle down, 142.6 by 136.8) within 0.15 pt; **the fill unlit** (6 colours at 254..255, 190..192, 0 on FFC000), its coverage the flat silhouette's times the projection's (6066 px against 7062 x 0.856): **no bevel, no depth, no light** |
| wa60-10 | the body's camera with `a:flatTx` | the text real and flat; an empty picture exactly the frame |
| wa60-12 | textWave1 under wa60-09's body 3-D, no `w14:props3d` | as wa60-09: the warped glyphs projected, unlit, flat |
| wg11-05, -10, wg12 | the gallery's 3-D styles (body 3-D and the runs' `w14:props3d`) on textArchUp and textWave1 | the warped glyphs turned and bevelled; wg11's picture grows upwards to the arch's ink (247.4, two pixels above its ink, above the frame's 255.6) |
| wg10-05, -10 | gallery styles 5 and 10, flat | one picture, the frame plus a pixel; no text |

So (the review's finding 1):
- **The body's `a:scene3d` gives the camera and the light rig**: the whole text is one picture, on a frame **as wide as
  the box and as tall as its text rectangle** (the box less its top and bottom insets, not its left and right ones;
  the projection tells 142.6 from 128.2 by 13 pt), turned about that frame's centre. CR-081 found the same for a 3-D
  shape, whose frame is its box. Word's picture box is the frame plane's projection at depth 0 (with 4.5 pt of depth
  it would be 130.4 by 150.7), grown to the ink where the ink passes it.
- **The runs' `w14:props3d` give the bevel, the depth, the contour and the material**; the body's `a:sp3d` draws
  nothing where no run has `w14:props3d` (wa60-09, -12; the round asks the other cases, section 3).
- **Text with no `w14:props3d` under the body's camera is projected flat and unlit** (wa60-03, -09, -12), where a run
  whose `w14:props3d` has depth and no bevel is lit (wa60-07: 255, 205, 5 on 255, 192, 0).
- **The body's light rig is read**: wg10-10 (WordArt, the body's harsh rig) against wg20-10 (body text, no
  `w14:scene3d`), one `w14:props3d` (angle 5 by 1 pt, matte): means 21, 88, 29 against 25, 109, 36 on the fill 25, 107,
  36, wide dark facets against a thin rim. Two routes with one rig shade alike: wa60-02 (the body's threePt) against
  wa60-05 (the run's threePt), the same bevel and material, agree within about 3/255 row by row.
- The text is not in Word's PDF.

### 1.2 WordArt with the runs' 3-D only (`w14:props3d`, `w14:scene3d`)

| Probe | What | Word's PDF |
|---|---|---|
| wa60-05 | bevel circle 3 pt, w14:scene3d front, threePt | one picture of the run's ink plus one to two pixels (127.8 by 25.1); no text |
| wa60-06 | bevel angle 6 pt, metal | the same mask; its own shading |
| wa60-07 | extrusion 4.5 pt, perspectiveRelaxed, no bevel | the same mask, **seen from the front**: the camera isn't applied, the face lit flat (mean 255, 205, 5 on a fill of 255, 192, 0) |
| wa60-08 | bevel and extrusion, isometricOffAxis1Right | **the same picture object as wa60-05's**: the camera and the depth change nothing |
| wa60-11 | textArchUp with a w14 bevel | **not 3-D**: the warped glyphs flat paths in the fill's colour (and an empty picture of the frame) |
| (phase 0 section 7) | Follow Path with a w14 bevel | not 3-D: flat paths |

So on WordArt Word reads a run's `w14:props3d` without the body's 3-D only where the text isn't warped, and always
from the front: `w14:scene3d`'s camera is ignored. Whether its light rig is read isn't known (every probe used threePt
from t). 38% of the inked pixels of wa60-05 have partial alpha: Word's edge ramp is about two pixels, and its soft mask
carries `/Matte` (the colour divided out to read it). Its shading runs down the glyphs (the bottom rows lighter, G 189,
than the top, 163 to 174): profiles, not means, tell a rig.

### 1.3 Body text (wb60, wg20-05, -10)

- **A picture for each run**: the run's ink plus one to two pixels (the 36 pt run 237.4 by 31.2 pt, the 14 pt run 81.4
  by 10.6); the line's other words real text. Whether the box is the ink's or the run's advance isn't separated.
- **The run's text is not in Word's PDF** (no characters of it in `mutool stext`, not even invisible ones; phase 0
  section 7 said "the text visible", meaning the picture).
- **Always from the front**: wb60-04 (isometricOffAxis1Right, a bevel and depth) is the same picture object as wb60-01
  (front); wb60-03 (depth alone, perspectiveRelaxed) is the face lit flat.
- **Word's default rig for a run is threePt from t, or indistinguishable from it**: wb60-05 (no `w14:scene3d` at all)
  is wb60-01's picture objects (review finding 3).
- The material may be read: wb60-02 (metal, angle 6 pt) is lighter than wb60-01 (warmMatte, circle 3 pt), but the
  bevel differs too; the round separates them (wa70-06).
- Gallery styles 5 and 10 on body text (wg20) write `w14:props3d` with no `w14:scene3d`: they are lit by the run's
  default, not the WordArt form's rig (section 1.1).

### 1.4 The corpora

Six of the four corpora's 561 documents have `w14:props3d` or `w14:scene3d` (real2 5, real3 1), every one Word's form
for "no 3-D": numbering levels' run properties (five) with `w14:scene3d` orthographicFront, threePt from t, unturned,
and `w14:props3d extrusionH="0" contourW="0" prstMaterial="none"` with no bevel, beside phase 5's "no shadow", "no
glow" and "no reflection" (phase 5 findings section 7.5); and real3's 6251, whose body hyperlink runs carry
`w14:scene3d` alone (eight). None has a text box with 3-D, so `render.wordart.flat_3d` is in none of their logs (b496).
The risk is in body text: `hasBodyEffect` turning true for a `w14:scene3d` alone or the "nothing" form, through a run
or a numbered paragraph's mark (`TextEffectsFo`). These must stay text (section 4).

### 1.5 What docx4j has

- **CR-081's renderer** (`Scene3D.draw(face, outline, w, h, scene, sp3d, theme, pixelsPerPoint, problems, under)`):
  a face painter, the outline it extrudes and bevels (by a signed distance field over a grid at the picture's
  resolution, so a bevel wider than half a stroke never reaches its full height), the frame whose centre is the
  model's origin, the camera's projection, Word's 27 light rigs and the materials, and the flat drawing's effect
  pictures drawn in its plane behind it, a quad a pixel. One picture with alpha, placed at its ink's bounds. A grid
  past 40 million cells draws nothing (null); it holds about 40 bytes a cell. It always shades: no unlit path.
  `rings()` flattens at 0.25 pt and signs each subpath by its area, so a glyph's holes get outward normals.
  Measured by the review: about 0.33 microseconds a cell; an 11 pt line 370 pt wide 34k cells, 16 to 20 ms; a 36 pt
  line 108k, 36 ms; a 72 pt line 778 pt wide 427k, 140 ms; isometricLeftDown 30 to 40% more; a 31k-pixel effect
  picture under it 80 ms more, a 419k-pixel one 190 ms.
- **CR-081's shape route** (`ShapeRenderer.threeD`): the shape's items become the face, `outline(items)` the outline,
  the effects (`Effects.draw` on the flat drawing) the pictures under it in Word's order (reflection, preset shadow,
  outer shadow and glow), and the 3-D picture replaces the items. A 3-D shape's own text is drawn flat and reported
  (`render.effect.3d_text`) where Word would turn it.
- **WordArt** (`WordArtRenderer.draw`): lays out, warps and paints the runs into a `Drawing` (the glyphs as paths or
  as SVG text by D2, effects as pictures under them clipped flat to the box across and the text rectangle down, an
  inner shadow in `over`), and the text as `Span`s, real or invisible. `WordArtText.of` reports
  `render.wordart.flat_3d` for a run's `w14:props3d` or `w14:scene3d` (any, the "nothing" form included) and for the
  body's `a:sp3d` or a non-flat `a:scene3d` (`is2d`, which counts an orthographicFront camera with a zero `a:rot` as
  3-D, where `Scene3D.turnsText` counts it flat).
- **Body text** (phase 5): `WordArtText.hasBodyEffect` leaves 3-D out, so a 3-D run is painted (if at all) by its other
  effects and keeps its text real; the painter (`TextEffectPainter`, `WordArtRenderer.drawBody`) draws a run's part on
  a line from its glyph ids at the fork's positions, returns an SVG (`SvgWriter` embeds pictures as PNG data URIs, its
  bounds the union of the pictures' places) and says whether it drew the glyphs (then the fork writes the text in mode
  3). The painter is one per conversion.
- **w14 to DrawingML**: `TextEffects.convert` renames a w14 element into DrawingML's namespace and reads it back.
  `w14:props3d` and `w14:scene3d` have DrawingML's children and attributes (`CT_Props3D`, `CT_Scene3D`, [MS-DOCX]
  §2.6.3.23, §2.6.3.26), so they convert as the fills and effects do; `w14:props3d` has no `z`.
- **Codes**: `render.wordart.` body_effect, content, decoration, effect, fill, font, outline, over_limit,
  unknown_preset, flat_3d, and VML's bad_geometry and shadow. HTML's CSS reports use body_effect. There is no
  css_effect.

## 2. The design

### 2.1 Which 3-D, from where (D25)

| The text | Drawn |
|---|---|
| WordArt whose body has an `a:scene3d` and no `a:flatTx`, its camera turning the text (`Scene3D.turnsText`'s rule: any camera but orthographicFront, or a non-zero `a:rot`) or a run having a `w14:props3d` that draws something | **one 3-D drawing of the whole text** (section 2.2), warped text included: the body's camera and light rig; each run's bevel, depth, contour and material from its `w14:props3d` (section 2.1.1); a run with none projected flat and unlit. A front camera counts (section 7: wg11-05 and wg12-05, the gallery's 3-D styles on textArchUp and textWave1, are bevelled, where wa60-11, a run's bevel on textArchUp with no body scene, is flat) |
| WordArt whose body's `a:scene3d` is front and no run has 3-D | flat, as without one |
| flat WordArt (no warp, or textNoShape) with a run's `w14:props3d` | each run's part on a line its own 3-D drawing, from the front (section 2.3), lit by the body's rig if it has one, else Word's default for a run (threePt from t, section 1.3), or the run's `w14:scene3d` rig if the round finds Word reads it (wa70-09, -10); its camera never |
| warped or Follow Path WordArt with a run's `w14:props3d` and no body `a:scene3d` | flat, as Word (wa60-11; phase 0 section 7); not reported, since that is Word's drawing |
| WordArt whose body has `a:flatTx` | not turned; the runs' `w14:props3d` as the front rows, until the round (wa70's flatTx probe; until then an assumption: "keep text flat" cancels the turn, not the bevel) |
| body text with a run's `w14:props3d` | each run's part on a line its own 3-D drawing, from the front, through phase 5's painter (section 2.4), lit by Word's default for a run (or the run's rig, as the round finds) |
| a run's 3-D that draws nothing | text, nothing drawn: a `w14:props3d` with no bevel (or one of no width or height), no depth and no contour, whatever its material and scene (the corpus's form, section 1.4); a `w14:scene3d` alone; the round says whether a material alone lights the face (wa70-05, -06) |

The body's `a:sp3d` is read for nothing until the round says otherwise (wa70-01, -02 and its front-camera probe; the
prediction from wa60-09 is that it never draws).

Recommendation: as Word measures. This replaces the phase 6 entry's first reading ("`w14:props3d` and `w14:scene3d`
mapped to DrawingML's `sp3d` and `scene3d`"): `w14:props3d` maps to `a:sp3d` and is the geometry, but `w14:scene3d`'s
camera is never Word's, and the body's scene, not its `a:sp3d`, is the body's part.

#### 2.1.1 Runs with different 3-D under one camera

With the geometry per run, `Scene3D.draw`'s one `sp3d` for one outline isn't enough: two runs with different bevels,
or one with and one without, share the picture and hide each other under a turned camera. `Scene3D` takes a list of
parts (each its face, outline and `sp3d`, or none for flat and unlit) drawn into one z-buffer and one picture; one part
is today's call. The round checks it (wa73's two runs under the body camera).

### 2.2 WordArt with a turning body camera: one picture

In `WordArtRenderer.draw`, after the layout, the warp and the paint, where section 2.1 gives the turning body camera:

- **The parts**: the runs grouped by their `w14:props3d` (none being a group). Each group's face is its runs as
  painted (their glyph paths filled and outlined, gradients and all; the decorations of flat text; an inner shadow
  from `over`), painted in the box's frame; its outline the union of its painted glyphs' areas (each run's glyph
  outlines, its outline's stroke where it has one), as `ShapeRenderer.outline` gives a shape's.
- **D26's hook**: every run of a 3-D WordArt is painted as glyph paths (`Run.paint` yields PATHS for it): a picture
  can't hold SVG text (`Drawing.paint` draws Areas, Pictures and Text items; WordArt's Spans are the SVG's `<text>`),
  and its Spans are invisible in PDF and HTML alike.
- **The frame**: the box's width by its text rectangle's height, at the text rectangle's top (section 1.1); the turn's
  origin its centre. The picture takes no clip: wa60-09's passes the box by 3 to 4 pt.
- **The effects**: the runs' shadows, glows and reflections as phase 3 draws them flat, clipped to the frame in the
  frame's plane as phase 3 clips them, then drawn by `Scene3D` in that plane under the drawing, in CR-081's order: the
  only reading consistent with phase 3 and CR-081 §5, the hypothesis wa73's turned shadow is read against.
- **The turned box** (`a:xfrm rot`, flips): two hypotheses, which wa72's turned box tells apart: (a) the picture turned
  after, folded into the camera's `rev` (a rotation in the picture's plane after lat and lon), a flip as a mirrored
  face and outline, so that it is drawn once at 200 dpi, not re-rasterised; (b) the frame turned before lat and lon,
  the face and outline turned as inputs. (a) until the round.
- **The picture** replaces the runs' paint in the drawing (the shape's own fill and line stay flat, as Word draws
  them: wa60's grey line is a vector stroke beside the picture).
- **The text** stays, invisibly, at its flat layout (D10, D26): FO can't turn text in 3-D, and search and copy don't
  need it where it shows.
- **Follow Path** under the body's camera: as the round finds (wa72's); drawn as the warped glyphs are, in one
  picture, until then.

### 2.3 From the front: the glyphs' paint replaced, the effects left flat

Each run with a `w14:props3d` that draws something, each of its lines, with no turning camera (section 2.1): only the
run's glyph paint (`paintGlyphs`) is replaced, by a `Scene3D` picture of those glyphs (the face their paint, the outline
their areas, the frame their ink box, an orthographicFront camera, the rig as section 2.1). Its shadow, glow and
reflection stay the flat pictures phases 3 and 5 draw, where they are in the drawing: from the front the effects'
plane projects onto itself, and `Scene3D`'s `under` costs a quad an effect pixel (review finding 12). Its text invisible
(D26). Whether a run of two lines is one picture or two, and two neighbouring runs with the same 3-D one or two, as
the round finds (wa73, wb90); phase 5 found Word draws a run's effects line by line, and the painter is called once a
run, font and line, so the line is the natural unit.

### 2.4 Body text: through phase 5's painter

- `WordArtText.hasBodyEffect` takes a `w14:props3d` that draws something (section 2.1's last row), so the run gets its
  id and its entry in the conversion's table (D21) as phase 5's runs do; a `w14:scene3d` alone, or the "nothing"
  form, doesn't, through a run or a numbered paragraph's mark.
- `WordArtRenderer.drawBody` draws such a run's part on a line as section 2.3 does, from the fork's glyph ids and
  positions, and says it drew the glyphs: the fork writes the text in mode 3 (invisible), and the painter's SVG holds
  the 3-D picture. Word drops the text; docx4j keeps it invisibly (D26), as WordArt's.
- No room: Word's 3-D picture doesn't change a 3-D drawing's layout (CR-081 phase 5a findings section 6); the round
  checks a body line with a deep, turned run and a contour (wb90).
- Without the renderer's `text-effects` capability nothing changes: the run is text in its colour, as today.

### 2.5 HTML (D27)

- WordArt is an inline SVG in HTML (phase 1), so its 3-D picture goes in it as the PDF's does (a PNG at 200 dpi,
  `SvgWriter.encodeImage`), as CR-081's 3-D shapes' pictures go in theirs.
- Body text has no CSS for 3-D: the run stays text in its fill's colour, with phase 5's CSS for its other effects,
  and `render.wordart.body_effect` is reported, as D23's other gaps are. A picture per run in HTML would lose the
  text's flow and selection, which a reader of HTML keeps.

### 2.6 VML WordArt's `o:extrusion` (D28)

Stays flat, with its fill and shadow, and reported `render.wordart.flat_3d` (D19 left it to phase 6 "if CR-081's
renderer takes it"). VML 3-D is its own model (`o:extrusion`'s viewpoint, skew, rotation angles, its own lighting,
brightness, diffusity, specularity and metal), not DrawingML's camera and rigs; Word has written none since Word 2007
(its WordArt is DrawingML, and its Word 2007 mode save makes a plain text box: D6); no corpus document has one; and
phase 4's rounds held none. Mapping it would need a round of its own and a fit. Recommendation: phase 7's gap report
lists it; a later CR if the load survey finds it.

### 2.7 Reports and limits

- `render.wordart.flat_3d` (WordArt's, kept apart from shapes' `render.effect.flat_3d` so that phase 7's counts aren't
  split) now means 3-D drawn flat: VML's (D28), a picture past `Scene3D`'s grid limit or the budget, and a face with
  no font file (its glyphs AWT's fallback, `render.wordart.font` already reported). No longer for what section 2.1
  draws, nor for the "nothing" form, nor for warped text's `w14:props3d`, which Word draws flat too.
- `render.effect.3d_shading` passes through from `Scene3D` (legacyWireframe, material none with a bevel).
- **A budget** (D29), by pixels and pictures, as phase 3 caps WordArt's effect pictures (`MAX_EFFECT_PIXELS`, CR-081
  D10's 16 million): pixels bound the output's size and the time together. A 3-D style over pages of body text would
  make a picture of each run's part on each line: 1,000 pictures of 11 pt lines take about 20 s and 20 to 40 MB of PNG.
  - Body text: the painter is one per conversion and counts: past 1,000 pictures or 64 million pixels (about 20 s at
    the measured rate) the rest is drawn flat (its fill, outline and effects), `render.wordart.flat_3d` and
    `render.wordart.over_limit` reported.
  - WordArt: each its own cap, as phase 3's, past which it is drawn flat and reported likewise (no conversion context
    reaches `WordArtRenderer.draw`).
  - `Scene3D`'s 40 million-cell grid is about 1.6 GB, not a memory cap: fine at text sizes, the budget comes first.

### 2.8 Not in phase 6

A 3-D *shape's* text, which Word turns with the shape's face (CR-081's `render.effect.3d_text`), is CR-081's gap, not
this phase's; the round has one WordArt whose shape (not body) has 3-D (wa73), so that phase 7 can say how far it is.

## 3. The round: cr083-phase6

`build_3d.py`, one probe a page, as phase 0's (its first paragraph naming it; the WordArt in Word's form: textNoShape,
`wrap="none"`, `a:spAutoFit`, default insets, a 0.25 pt grey line; "WordArt" in Aptos 36 pt, fill FFC000 unless
stated; the body probes "Body text effect" 36 pt then a 14 pt run in a line of plain words, as wb60). **A bevel is on
the runs' `w14:props3d`** (circle 3 pt by 3 pt, warmMatte, unless stated), with the body's `a:sp3d` beside it where the
probe is in Word's form, as Word writes it: the body's `a:sp3d` alone draws nothing (section 1.1). About 90 probes in
five files:

- **wa70 the source** (section 2.1): 01, 02 the body's `a:sp3d` and a run's `w14:props3d` disagreeing (circle 3 pt and
  angle 6 pt, both ways), front; 03 the body's `a:sp3d` with no run `w14:props3d`, **front** (wa60-09 was turned); 04
  the body's isometricLeftDown with no `a:sp3d`, a run's bevel; 05 the corpus's "no 3-D" form on the run; 06 a run's
  material (metal) alone; 07 a run's contour (3 pt red) alone; 08 a run's `w14:scene3d` alone (harsh); 09 a run's bevel
  with `w14:scene3d` harsh from tl; 10 with threePt turned (`rot rev` 90); 11 with no `w14:scene3d` on WordArt (the run
  default's WordArt control); 12 `a:flatTx` with a run's bevel under a turning body camera; 13 a "nothing" run beside a
  bevelled run in one WordArt (does it stay text; does the empty frame picture appear).
- **wa71 the bevel on glyphs**, through the body's front camera so that the shading is the bevel's alone: circle 1, 3,
  6 and 12 pt wide at 3 pt high, and 3 pt wide at 1, 6 and 12 pt high, on 36 pt regular; circle 3 pt at 11, 14, 18 and
  24 pt (the corpus-like use); each of the 12 presets at 3 pt on 72 pt bold; a hollow text (outline only, 1.5 pt) with
  a bevel.
- **wa72 the frame and the camera**: the body's isometricLeftDown with no bevel on a fixed box 288 by 144 pt with
  `wrap="square"`, anchored top, centre and bottom; one with unequal insets across (0 and 36 pt) and one down; two
  lines; two lines centred; perspectiveFront; orthographicFront with `rot lon` 45 degrees; perspectiveRelaxed;
  obliqueTopLeft with 12 pt of depth on the run; the box turned 30 degrees; the box flipped; the box filled light grey;
  Follow Path (textArchUp) with the body's camera and the runs' bevel; textWave1 with isometricLeftDown and the runs'
  bevel; a `w14:bevelB` under isometricLeftDown with depth; the body's `a:lightRig` from tl, and threePt with a `rot`;
  in a header.
- **wa73 the paint, the effects, the runs**: front, with the runs' bevel: a gradient fill; a 1.5 pt red outline over
  the fill; the outline alone; an outer shadow (4 pt at 45 degrees) from the front and under isometricLeftDown; a glow
  of 8 pt; a reflection; two runs of different colours; two runs with different bevels, from the front and under
  isometricLeftDown; one run with a bevel beside one without under isometricLeftDown; one run over two lines; a run
  with a shadow; a fill with 40% transparency; 12 pt of red depth (`extrusionClr`) under isometricLeftDown; a 3 pt red
  contour under it; material clear; and a WordArt whose *shape* has 3-D (`wps:spPr` `a:scene3d`, no body 3-D: section
  2.8).
- **wb90 body text**: wa70-05 to -10 on body runs; a run over two lines; two neighbouring runs with the same 3-D; a run
  with a shadow; a contour of 6 pt (the room); exact line spacing of 12 pt under a 36 pt 3-D run; an underlined run; a
  run with 12 pt of depth under isometricOffAxis1Right (the camera ignored with depth that would show); a highlighted
  run; gallery style 5 at 11 pt; a numbered paragraph whose mark has a bevel (its number); a run in a table cell.

Dropped as phase 0 answers them (review finding 25): Word's default rig on body text (wb60-05), the body's harsh rig
with `a:sp3d` from the front (wg10-10), wa60-03's control, insets across beyond one probe.

Read with a reader of Word's pictures (`read_3d_text.py`, from CR-081's `read_3d.py` and `pdfdraws.py`): each page's
pictures (place, size, the alpha's ink box and crossings), its text (`mutool stext`), and, against docx4j's PDF of the
same file, section 4's measures.

## 4. The gate

Revised by the review (findings 28 to 31): an overlap threshold isn't measurable for glyphs (Word's own 36 pt mask
against itself a pixel over, inside the placement tolerance, overlaps 0.77 to 0.89; 14 pt 0.51 to 0.73; the alpha
threshold alone moves it 0.94 to 0.86).

- **The round's probes and phase 0's** (wa60, wb60, wg10 to wg12 and wg20's 3-D styles), each picture against Word's:
  - **placed**: its ink box (alpha past one half) within 0.60 pt of Word's on each side (CR-081.5a's: a pixel at 200
    dpi and Word's 1/300 inch grid); not the picture's box, which is Word's frame's projection under a turned camera;
  - **shaped**: every 0.5-alpha crossing along every row and column of each picture within 0.60 pt of the other
    picture's boundary, both ways (CR-081's crossings without its convex hull); the overlap reported, not gated;
  - **coloured**: the mean colour error where both alphas are at least 0.9, within 9/255 a probe (CR-081.5b-2's gate),
    stated per size class (36, 24 to 18, 14 and 11 pt: the distance field has fewer samples across a small stroke).
    The black probes and the unlit ones pass it trivially and test the projection alone; the gold and green ones
    carry it. The shading's row and column profiles are compared besides (section 1.2).
- **The corpora**: 0 movers, and no new `docx4j:text-effect` id in the six documents' FO (section 1.4).

## 5. Steps

1. **Before the round** (needs nothing from it): the w14 to DrawingML conversion (`TextEffects.shape3d`, `scene3d`)
   and "draws nothing"; `Scene3D`'s parts and its unlit part; section 2.2's single picture with the body's camera and
   rig and the runs' geometry; section 2.3's front pictures; `flat_3d` reported only where section 2.7 says; `is2d` by
   `turnsText`'s rule. Checked on phase 0's pictures (wa60, wb60, wg10 to wg12, wg20) through Aptos' real outlines
   (the share's CloudFonts: no machine here has Aptos installed, and a metric clone's outlines would make the shape
   measures meaningless), with ink boxes and profiles; the test carries Word's crossings and profiles as JSON (an
   export as CR-081's `export_3d.py`, of our own probes) and skips its docx4j half where the font is missing.
2. **The round** staged, through the portfolio.
3. **Body text** (section 2.4) and HTML (section 2.5).
4. **The round read**: the source's precedence, the rig, "nothing", the frame, lines and runs, the effects; the code
   to match.
5. **The gate**, the CR, the CHANGELOG's line at phase 8.

## 6. The design's review (2026-11-14)

By a Claude Fable 5.1 subagent of this session, at Jason's request ("have fable review the design"), against Word's
PDFs, the probe XML and the code; its raw numbers in the session's scratch (`review6-findings.md`). 31 findings, all
adopted ("you may adopt fable's suggestions"); sections 1 to 5 above are as revised.

- **Wrong (1)**: the body's `a:sp3d` isn't what Word draws: wa60-09 and -12 (the body's camera and `a:sp3d`, no run
  `w14:props3d`) are the fill unlit and flat, wa60-04 (the runs' `w14:props3d` too) is lit with depth. The design had
  read the picture's box, not the picture. Now: the body gives the camera and rig, the runs the geometry, a run without
  projected flat and unlit; the round carries the bevel on the runs (finding 24), or its bevel files would have come
  back flat. `Scene3D` needs an unlit part.
- **Held (2 to 5, 8)**: the frame (the projection gives 101.4 by 93.8 plus two pixels for isometricLeftDown on 142.6
  by 44.1, Word 102.1 by 94.9; 128.4 by 149.4 for wa60-09, Word 128.9 by 150.5), its centre, the camera never applied
  from `w14:scene3d`, no text, wa60-11's flat paths, wg11's growth to the ink. Added: Word's default run rig is
  threePt from t (3); Word's picture box is the plane's projection at depth 0 (2).
- **Over-read (6, 7c)**: "the ink plus a pixel" is one to two; "the material is read" was confounded with the bevel.
- **Missed (7a, 7b, 7d, 7e)**: the body's rig is read and differs from the run default (wg10-10 against wg20-10); the
  two routes shade alike on one rig; shading by profiles; the two-pixel edge ramp and `/Matte`.
- **Design (9 to 19)**: runs with different 3-D under one camera (2.1.1); `a:flatTx` with a run's bevel unmeasured
  (wa70-12); `is2d`'s zero `rot`; from the front, replace only the glyph paint and leave the flat effect pictures
  (2.3; `under` costs a quad a pixel); the 3-D picture takes no clip, the effects clipped in the frame's plane (2.2);
  the turned box folded into `rev`, two hypotheses named (2.2); D26's hook in `Run.paint` and HTML's Spans; the budget
  by pixels, its counter in the painter for body text and per WordArt otherwise, the grid's memory (2.7); there is no
  css_effect code (2.5, 2.7); the corpus gate as written tested nothing (1.4, 4).
- **Code (20 to 23)**: `Scene3D` takes glyph outlines (holes signed by area; linear in segments); small sizes are the
  distance field's weak spot; the face must be glyph paths; the painter's SVG return carries the picture as it is.
- **Round (24 to 27)**: the bevel on the runs; four probes dropped as phase 0 answers them; nine added (flatTx with a
  bevel, runs with different bevels under the camera, the body's `a:sp3d` from the front, a bevel height series,
  small sizes, `bevelB`, the body rig's direction and `rot`, a "nothing" run beside a bevelled one); step 1 sound, and
  it would have caught finding 1, given Aptos' real outlines and ink boxes.
- **Gate (28 to 31)**: overlap replaced by crossings; colour where both alphas are past 0.9, per size class; placement
  by ink boxes; the corpus gate by the FO's ids.

## 7. Step 1 built (2026-11-14)

Built in docx4j-core and docx4j-chart-render, then the body route through the fork's painter (step 3), on phase 0's
pictures before the round; the round staged.

### 7.1 What was built

- `TextEffects.shape3d` and `scene3d` (w14 to DrawingML); `WordArtText.drawsNothing(CTProps3D)` (no bevel of width and
  height, no depth, no contour: the corpora's form); `Run.getShape3D()` (null for "nothing" and for a `w14:scene3d`
  alone); `WordArtText.getWholeScene()` (section 2.1's first row) and `getBodyScene()`; `turns(CTScene3D)` (the review's
  finding 11). `render.wordart.flat_3d` is no longer reported for what is drawn, nor for "nothing", nor for warped
  text's `w14:props3d`: VML's `o:extrusion` (D28) and a picture past the grid or the budget only.
- `Scene3D` takes parts (`Scene3D.Part`: a face, an outline, its `sp3d`, lit or not, exact or not) into one z-buffer,
  the effects under them all; one part is CR-081's call, unchanged (Scene3DTest's 270 silhouettes and 357 lit probes
  pass as before). An unlit part is its face's colour, projected.
- `WordArtRenderer`: under the body's scene, the whole text one picture (`wholeThreeD`: the runs grouped by their 3-D,
  the frame the box across and the text rectangle down, the effects flat, clipped to the frame and drawn in its plane,
  an inner shadow in the face, a turned box by turning the picture after, hypothesis (a)); otherwise a run's
  `w14:props3d` on unwarped text replaces its glyph paint by a front picture a line (`frontThreeD`), its flat effect
  pictures left as they are (finding 12); every 3-D run's text invisible (D26). A WordArt's pictures are capped as
  phase 3's (600 pictures, 16 million cells).
- Body text: `hasBodyEffect` takes 3-D that draws something; `drawBody` paints a 3-D run's glyphs and decorations as
  the face of a front picture and says the glyphs are drawn (the fork writes the text in mode 3); the painter keeps the
  conversion's budget (D29: 1,000 pictures, 64 million cells). HTML: `TextThreeD` writes no CSS and reports
  `render.wordart.body_effect` (D27).

### 7.2 Found on the way

- **Text stands on its plane.** wa60-04 (the body's isometricLeftDown, the runs' 3 pt bevel and 4.5 pt depth) came out
  5.6 pt off Word's: Word's text has its back at the plane and its face its thickness (depth and bevels) in front,
  where CR-081 found a shape's face at the plane and its depth behind. With the text's `z` set to its thickness
  (`WordArtRenderer.standing`), wa60-04 is within 0.52 pt: its ink 3.9 pt left and 2.1 pt down of the camera-only
  wa60-03's, as Word's (`WordArtRendererTest.textStandsOnItsPlane`).
- **The body's scene, not a turn, makes the whole text one picture**: wg11-05 and wg12-05 (the gallery's 3-D styles,
  front camera, on textArchUp and textWave1) are bevelled in Word, where wa60-11 (a run's bevel on textArchUp, no
  body scene) is flat. Section 2.1's first row corrected; a front scene with no run 3-D is flat.
- **A bevel on glyphs needs the outline's own distance.** On 3.5 pt strokes the grid mask's distance field gave a 3 pt
  bevel stair-stepped slopes (the review's finding 20); Word's are planar facets meeting at a sharp ridge. Text parts
  now take, within the bevels' band, the distance to the outline's segments (flattened to 0.02 pt; `Scene3D.Part`
  `exact`): planar facets, and wa60-09's ink 0.74 to 0.38 pt.

### 7.3 Against Word (phase 0's pictures, `gate_3d.py`, docx4j through the fidelity harness on fork r89, Aptos)

The largest picture a page; ink box (alpha past one half), the crossings both ways (max, mean, 95th percentile), the
colour where both alphas are at least 0.9 (Word's JPEGs not read). Body probes aligned ink box to ink box (`--align`),
since docx4j's body line sits 1.0 to 1.5 pt off Word's for reasons not 3-D's.

| Probe | What | ink | crossings max / mean / p95 | colour /255 |
|---|---|---|---|---|
| wa60-01 | Word's Bevel, black | 0.38 | 0.79 / 0.20 / 0.36 | 3.4 |
| wa60-03 | 3-D Rotation, camera alone (unlit) | 0.25 | 0.52 / 0.17 / 0.30 | 0.0 |
| wa60-04 | 3-D Rotation and Bevel (standing) | 0.52 | 1.45 / 0.17 / 0.37 | 3.7 |
| wa60-05, -08 | a run's circle 3 pt, front | 0.14 | 0.80 / 0.15 / 0.26 | **12.4** |
| wa60-06 | a run's angle 6 pt, metal | 0.14 | 0.80 / 0.15 / 0.26 | 8.8 |
| wa60-07 | a run's depth alone (the face lit) | 0.14 | 0.80 / 0.15 / 0.26 | 0.4 |
| wa60-09 | the body's camera and `a:sp3d`, no run 3-D (unlit) | 0.38 | 0.78 / 0.22 / 0.41 | 0.1 |
| wa60-12 | the same on textWave1 | 0.39 | 2.61 / 0.28 / 0.59 | 0.0 |
| wg10-10 | gallery style 10 (harsh, angle 5 by 1 pt) | 0.24 | 1.10 / 0.22 / 0.35 | 3.2 |
| wg11-05 | gallery style 5 on textArchUp (soft, softEdge) | 0.81 | 1.39 / 0.33 / 0.68 | **19.6** |
| wg11-10 | gallery style 10 on textArchUp | 0.81 | 1.24 / 0.32 / 0.65 | 4.3 |
| wg12-10 | gallery style 10 on textWave1 | 0.44 | 0.90 / 0.19 / 0.31 | 9.1 |
| wb60-01, 36 pt / 14 pt | a body run's circle 3 pt | 0.12 / 0.13 | 0.68 / 0.22 / 0.35; 0.54 / 0.21 / 0.34 | - / **39.4** |
| wb60-02 | angle 6 pt, metal | 0.12 / 0.13 | as above | 13.0 / 20.8 |
| wb60-03 | depth alone | 0.12 / 0.13 | as above | 0.4 / 0.7 |
| wg20-05, 14 pt | gallery style 5 on body text | 0.18 | 0.61 / 0.21 / 0.37 | **40.6** |
| wg20-10 | gallery style 10 on body text | 0.18 | 0.87 / 0.24 / 0.63; 0.49 / 0.19 / 0.30 | 1.5 / 1.9 |

- **Shape and place**: every ink box within 0.6 pt but Follow Path's 0.81 (phase 2's glyph places, not 3-D's); the
  crossings' means 0.15 to 0.33 pt and their 95th percentiles within 0.68 pt; their maxima to 2.61 pt, at glyph tips
  and the wave's thinnest strokes. Section 4's "every crossing within 0.60 pt" would fail every probe on a pixel or two
  at a tip: the round sets the measure (a percentile, as here, is proposed).
- **Colour**: within 4.3/255 wherever the face is flat or the bevel shallow against the stroke (an unlit projection, a
  lit face, gallery style 10's 1 pt high bevel, Word's black Bevel). **Off where a bevel is wider than half the
  stroke**: a circle 3 pt bevel on 36 pt regular (strokes 3.5 pt) 12.4, on the 14 pt run 39.4, gallery style 5 at 14
  pt 40.6, Word darker in each; angle 6 pt with metal 8.8 to 20.8; style 5 on the arch (soft rig turned 260 degrees,
  softEdge) 19.6. That is the round's wa71 series (widths, heights, sizes 11 to 24 pt, the 12 presets) to fit.

### 7.4 Gates and tests

- **b497** (this tree's bins on fork r89) against b496: **0 movers**, events equal (93 s). The six corpus documents with
  "no 3-D" rendered: no `docx4j:text-effect` id in their FO (the probes' file: one a 3-D run).
- Tests: `WordArtRendererTest` (+7: one picture under the body's camera; unlit text the fill to the compositing's
  rounding; text standing on its plane; a run's bevel from the front, its camera ignored; a run's bevel on warped text
  flat, bevelled under a front body scene; "no 3-D" text; `a:flatTx`), `TextEffectBodyTest` (+2: a bevelled run one
  picture with its decorations, glyphs drawn; past the budget flat and reported), `TextEffectsFoTest` (+1: 3-D an
  effect without room, "nothing" and a scene alone not), `TextEffectPropertiesTest` (+1: HTML). chart-render 129,
  export-fo-tests' three effect classes 30, core-tests' 15: all pass.

### 7.5 The round staged

`cr083-phase6` (`build_3d.py`, `probes-3d.tsv`): 5 files, 92 probes, valid against the transitional schemas and the w14
check (`check_wordart.py` now reads a header's `mc:AlternateContent` and w14 effects as the document's, and still
catches an effect out of order there). `a:sp3d` and `a:flatTx` are a choice in `CT_TextBodyProperties` (EG_Text3D), so
wa70-12 is the flatTx alone. Order sent to the portfolio 2026-11-14.

### 7.6 Open

- The bevel's shading where it is wider than half the stroke (section 7.3), and the material and rig cases: the round.
- The crossings' measure for the gate (section 7.3).
- A turned box: hypothesis (a) built (the picture turned after, re-rasterised); wa72's turned and flipped boxes decide.
- Decorations under the body's scene are reported (`render.wordart.decoration`), not drawn: no probe has them.

## 8. The round read (2026-11-15)

`cr083-phase6` ran on the VM on 15 November, 05:41 to 05:43 (Word 16.0.20326.20318; 5 jobs and the controls
`cr083q-mu-control-a` and `-b`, every one opened silently, no dialog, problem or kill; to-vm 295): 92 pages, one probe a
page. Word's save kept every anchor, warp, `a:scene3d`, `a:sp3d`, bevel, camera and rig, gave each `w14:props3d` a
`contourW="0"`, and wrote a solid `w14:textFill` back as `w:color` (the portfolio's counts). Read with `gate_3d.py` (now
reading Word's JPEG pictures too, and with a colour measure placement apart: section 8.3) and `read_3d_text.py`;
docx4j's side through the fidelity harness on fork r89 with Aptos, as section 7.3.

### 8.1 Which 3-D, from where: section 2.1 corrected again

| Probe | Word | docx4j before | Rule |
|---|---|---|---|
| wa70-01, -02 | the body's `a:sp3d` and a run's `w14:props3d` disagree, front | the run's bevel | **the run's wins** (colour 3.8 and 9.6 with it, section 8.3) |
| wa70-03 | the body's `a:sp3d` from the front, no run 3-D: the text real, an empty picture | text | as built |
| wa70-05, wb90-01 | Word's "no 3-D" form: **a picture**, the fill lit 254/199/0 for 255/192/0, the text gone | text | kept as text (D30, below) |
| wa70-06, wb90-02 | a material alone: text | text | as built |
| wa70-07, wb90-03, -10 | **a contour alone: text**, nothing drawn | a red contour picture | a contour or a material alone draws nothing |
| wa73-16 | a contour alone under isometricLeftDown: projected **unlit**, no contour | a red rim | the same |
| wa70-08, wb90-04 | **a `w14:scene3d` alone (harsh): a picture**, the face lit 141/106/0 | text | a run's rig other than Word's default lights its face alone |
| wa70-09, -10, wb90-05, -06 | a run's bevel under its `w14:scene3d` (harsh from tl; threePt `rev` 90): unlike -11 | -11's colours | **the run's light rig is read**, its camera never |
| wa70-12 | `a:flatTx`, a run's bevel, isometricLeftDown: the glyphs' outlines in the fill, flat, unturned, no bevel | a front bevel picture | `a:flatTx` draws no run's 3-D |
| wa70-13 | the body's front scene, a "no 3-D" run beside a bevelled one: the frame's picture holds "Art" alone, "Word" real text | both in the picture, "Word" unlit | **from the front, runs with no 3-D stay text** |
| wa73-11 | the same under isometricLeftDown: both in the picture, the plain run unlit | as Word | turned, every run is in it |
| wa72-01 to -03, -07 | a fixed box, `wrap="square"`, under isometricLeftDown: a picture | **text** (not WordArt) | a text box with the body's scene is WordArt |
| wa72-13 | the box flipped across: **the unflipped box's picture** | the picture mirrored | the box's flips don't mirror the picture |
| wa72-17 | a 6 pt back bevel with depth: the face where depth and the top bevel put it | 4.2 pt off | **a back bevel is behind the plane** |
| wa72-12 | the box turned 30 degrees | 0.44 pt | hypothesis (a) holds: the picture turned after |
| wa73-02, -03, wa71-24 | an outline: the **glyphs' own outline**, the stroke painted on the face within it; hollow text a solid face of the outline's colour | widened by the stroke; a hollow ring | the glyphs are the solid |
| wa73-18 | the shape's own `a:scene3d`, the body none: the text turned with the shape | the shape turned, the text flat | out of phase 6 (section 2.8), for phase 7's list |
| wb90-13 | 12 pt of depth under a run's isometricOffAxis1Right: wb90-14's picture | as Word | the camera ignored, as built |
| wb90-08, -09 | neighbouring runs with one 3-D, and a bevel with a shadow: one picture each | a picture a run; the shadow its own | the same look; not changed |
| wb90-12 | an underline: its own lit picture | in the run's picture | the same look; not changed |

**D30 (proposed): Word's default rig alone stays text.** Word draws a run whose `w14:scene3d` lights a face with no
geometry, Word's "no 3-D" form included (wa70-05, wb90-01). Under its default rig (threePt from t, unturned) the face is
the fill within 7/255 (199 for 192), and that form is what the corpora's six documents carry on numbering levels, and
6251 on its hyperlinks (`w14:scene3d` alone, its material unmeasured): drawing them would replace their numbers and
links by pictures for a difference no reader sees. Any other rig is drawn (wa70-08: 141 for 255). Alternative: as
Word, every such run a picture. Recommendation: keep it text.

Placement, unaligned, against Word's ink box: every probe within 0.60 pt except wa72-01 and -03 (0.90, 0.68: the fixed
box's line placed 0.3 to 0.9 pt off, the text's layout in a fixed box, not 3-D's), wa73-12 (0.84: one run over two
lines in a 108 pt box, the lines' centring), Follow Path (wa72-15 0.79, phase 2's), wa72-08 (perspectiveFront, 0.63)
and wa71-12 to -23 (72 pt bold, 0.61 each: the line's glyph places, as in step 1). Corrected 2026-11-15 by section 9:
this paragraph first named four. The other cameras
(perspectiveRelaxed, obliqueTopLeft, orthographicFront turned by `rot`), the anchors, the insets and two lines: within
0.57 pt.

### 8.2 Body text

wb90-07's line breaks a word earlier than Word's: "Plain words, then " before the run is 1.85 pt wider in docx4j
(253.97 against 255.82), and "and" no longer fits; body text's widths, not 3-D's. wb90-16's cell sits 4.8 pt right of
Word's, the table's layout. Aligned, the body pictures are within 0.24 pt.

### 8.3 The bevel on glyphs: three faults, and the measure

Word's wa71 series (circle 1 to 12 pt wide, 1 to 12 pt high, 11 to 72 pt, the 12 presets, hollow text) against
docx4j's, cross-sections and the colour binned by distance in from the outline and the way it faces (`bins.py` in the
scratch, from each picture's own alpha):

- **The edge was lit as if flat.** A cell across the outline took its slope from the height field, its outside corners
  copied from inside ones: no step across the outline, so the edge's normal faced the viewer. Word's last pixels on a
  shadowed side go 123, 81, 44; docx4j's went 140, 115, 115, 156. Text parts now take the direction in from the exact
  distance's nearest point (`Scene3D.exactDistance`'s directions).
- **The ridge was lit as a flat top.** Where a bevel is wider than half the stroke, its two slopes meet in a crease;
  the height field's slope across it cancels, and the crease took the top's colour (wa71-02 at 1.5 to 2 pt in: Word 129,
  docx4j 182). Each corner of a glyph's bevel cell is now lit on its own slope and the cell takes their mean, as Word's
  mesh lights its vertices and blends between them (`Scene3D.corners`).
- **One cell a pixel blurs the crease.** Cells between pixel centres smear the crease and the edge over two pixels where
  Word's are one (wa71-07: Word 135, 74, 38; docx4j 129, 111, 72, 41). A glyph's grid is now two cells a pixel
  (`Scene3D.GLYPH_GRID`; three no better). Its cells count four times in the budgets (D29).

None of these touches a shape's 3-D: `Scene3DTest` (CR-081's 270 silhouettes and 357 lit probes) passes unchanged.

**The measure.** On a slope three pixels wide a glyph a pixel off (inside the 0.60 pt placement tolerance) is most of
the per-pixel colour error: after the fixes, wa71-23's colours by distance and facing match Word's within 2 to 7/255,
its per-pixel error still 10.5. `gate_3d.py`'s "fitted" colour takes each of Word's glyphs against docx4j's picture
shifted by the quarter-pixel steps within 1.5 pixels that fit it best, bilinear: shading with placement apart, which
the ink box and the crossings measure. It is the gate's colour measure proposed (section 8.5).

Fitted colour error /255, with the ink boxes aligned (before is step 1's build; JPEG pictures marked J, which carry 3
to 6/255 of their own, asserted, not measured). **Superseded by section 9.2's table**: this measure accepted a shift
covering 80% of a glyph, which hid 3 to 6/255 and drove the small sizes by coverage, not shading:

| Probe | before | after |
|---|---|---|
| wa71-01 to -07: circle at 36 pt, 1 to 12 pt wide and high | 7.5 to 17.5 | **3.9 to 11.3** (6 J: 11.3; 7: 9.1) |
| wa71-08 to -11: circle 3 pt at 11, 14, 18, 24 pt | 16.0 to 25.2 | **7.3 to 11.5** |
| wa71-12 to -23: the 12 presets on 72 pt bold (J but -13, -15) | 6.2 to 15.5 | **3.0 to 10.3** |
| wa71-24: hollow text | (not paired) | 3.5 |
| wa70-01, -02, -11: the run's bevel | 6.3, 15.1, 10.0 | 3.8, 9.6, 4.5 |
| wa73-01, -08, -09: gradient, two colours, two bevels | 12.1, 7.5, 7.7 | 7.9, 3.7, 4.9 |
| wa72-08 to -20: cameras, turned and flipped boxes, rigs | 11.3 to 20.6 | 6.7 to 17.3 |
| wb90 bevels at 36 and 14 pt (-06, -11, -13, -14, -16) | 16.0 to 37.1 | **5.7 to 12.1** |

### 8.4 Open

- **Harsh's face.** A run's harsh rig alone lights a flat face at 0.553 of its fill (wa70-08, wb90-04); CR-081's harsh,
  fitted on shapes within 1.3/255, gives 0.831 (41.7/255 off); with a bevel (wa70-09, wb90-05) 24 to 28. Half harsh's
  lights (those on one side of the vertical) give 0.549; threePt's, all of them, gives Word's 1.036 for 1.033. A face
  beside a bevel under harsh, and under the other rigs, would tell which: the next round.
- **The presets' shading on glyphs**: convex, slope, relaxedInset and hardEdge lighter on their top-facing slopes than
  Word's by 10 to 25/255 near the edge (wa71-12, -17, -18, -21: 8.3 to 10.3 fitted); CR-081's tables were fitted on
  shapes.
- Small text: 11 to 24 pt 7.3 to 11.5; the steep circles (wa71-06, -07) 9 to 11; the turned frames (wa72-10 to -17) 13
  to 17, perspective and oblique cameras on glyphs; gallery style 5 at 11 pt (wb90-17, softEdge under soft) 26.5.
- A shape's own 3-D carrying its text (wa73-18), section 2.8: for phase 7's list.

### 8.5 The gate, revised

- Placed: the ink box within 0.60 pt (as section 4). Shaped: the crossings' 95th percentile within 0.60 pt, both ways
  (their maxima reach 0.8 to 2.6 pt at glyph tips on every probe). Coloured: the fitted colour (section 8.3) within 9/255
  a probe, by size class, JPEG pictures given their own 3 to 6.
- Against it now: placement passes but for the four layout cases in section 8.1. Colour: 28 of the 76 lit pictures
  within 9/255 and the 9 unlit ones at 0.1; 8 more within 9.1 to 9.7 (six of them JPEG); the turned frames (wa72-10
  to -20) 10.9 to 17.3; wb90-07's and -09's pictures paired across different lines or with a shadow Word composes into
  its picture; the rest section 8.4's.

### 8.6 Code and tests

- `WordArtText`: `drawsNothing` takes no contour; `lightsAlone` (a run's rig alone, D30) and `shape3d(RPr)` (a flat face
  where it lights); `isFlatText`; `of` takes a text box with the body's scene. `hasBodyEffect` the same.
- `Scene3D`: `exactDistance` gives the directions in; a glyph's bevel cell the mean of its corners (`corners`,
  `shadeAt`); `GLYPH_GRID` 2. Shapes untouched.
- `WordArtRenderer`: `standing` without the back bevel; the run's own rig (WordArt from the front, body text);
  `a:flatTx`; from the front, runs with no 3-D left out of the picture and drawn as they are (`paintRest`); the
  picture turned with the box but not flipped; a 3-D part's outline the glyphs', its face clipped to them, hollow text
  filled in its outline's colour (`face3d`).
- Tests: `WordArtRendererTest` +8 (a contour alone; a rig alone, harsh drawn and threePt not; `a:flatTx` with a bevel;
  from the front a run with no 3-D stays text; a text box with the body's scene; a back bevel; a flipped box; hollow
  text), `TextEffectsFoTest`'s contour case turned to Word's. chart-render 137, export-fo-tests' effect classes 19,
  core-tests' `TextEffectPropertiesTest` 15: all pass.
- **Gate b498** (the tree's bins on fork r89) against b496: **0 movers**, events equal, probes unchanged; the corpora's
  text-effect ids the same as b497's (three documents, none 3-D; none in the six, nor 6251). 97 s.

## 9. The reading reviewed, and what followed (2026-11-15)

Jason: "have fable review the work and suggest next steps", then "execute the suggested next steps". A Claude Fable 5.1
subagent reviewed section 8 and its code read-only, against Word's pictures. It confirmed:

- the round's rules (section 8.1);
- the three bevel fixes (wa71-08 25.2 to 11.5 by its own run);
- that CR-081's shapes are untouched;
- section 8.5's count;
- D30's reasoning, which it extended to the default material: Word's wa60-07, a warmMatte face under threePt, is 0.4
  from the fill, and a facing normal's specular is about 0.0003.

### 9.1 Its findings, and what was done

| # | Finding | Done |
|---|---|---|
| 1 | **A transparent fill under 3-D drawn opaque** (wa73-14: Word's whole picture at 0.60 alpha, none of it seen through; docx4j's 1.00, `Scene3D.texel` forcing a face opaque), unseen by the gate, which compares only pixels opaque in both | The picture drawn opaque, then faded to the fill's alpha (`WordArtRenderer.opacity`, `faded`; the whole picture where its runs share one alpha, the front and body pictures per run): wa73-14 0.60 for Word's 0.60, its colour 12.6. `gate_3d.py` prints a translucent picture's alpha and colour (`translucent`) |
| 2 | wa73-02's outline over the fill 16.7/255 and not listed open (Word's red reaches about 1 pt in, docx4j's half the 1.5 pt stroke) | Open (section 9.3); round `cr083-phase6b`'s wa75 |
| 3 | **The fitted measure's 80% coverage hid 3 to 6/255**; the small sizes were measured by coverage, not shading (an 11 pt glyph's best "valid" shift the one that covered least) | `fitted_colour` now takes Word's pixels at 0.9 against docx4j's alpha at 0.5, and a shift only where it covers 95% of them; the least coverage is printed (`@0.96`). Section 9.2 restates section 8.3's table |
| 4 | wa73-13's shadow is composed into Word's picture, as wb90-09's: a pairing, not a defect | Noted (section 9.3) |
| 5 | Rules on one probe: `a:flatTx` with no camera; a run's rig under the body's; a flip with a turn; flipV; a flipped box's front picture with no body scene (docx4j mirrors it, against wa72-13's rule); `paintRest`'s plain runs placed with the flips beside an unflipped picture; a contour with depth; a rig on warped text | Round `cr083-phase6b` (section 9.4) |
| 6 | The whole picture past its limit was reported flat and still drawn as front pictures | Drawn flat, as reported (`paint`: the runs' 3-D off once the whole picture fails) |
| 6 | HTML reported 3-D for `w14:props3d` only, not a rig lighting a face alone | `PropertyFactory` takes a `w14:scene3d` too; `TextThreeD` reports what the PDF draws |
| 6 | Hollow text with a gradient outline got no face | `face3d` fills it with the outline's gradient (unmeasured: wa75-10) |
| 6 | The body budget's 64M cells trip before 1,000 pictures (about 640 lines of 14 pt, the glyph grid's cells counting four times) | Noted in D29 |
| 6 | `frontPicture` charges the budget before drawing; `exactDistance` silently gives up past 4M buckets | Left: harmless, and unreachable under the 16M and 40M caps |
| - | D30's 7/255 is 9 on a channel near 245 (1.036 times it, clamped at 255) | D30 says so |

Tests: `WordArtRendererTest` +2 (a transparent fill fades the picture, from the front and turned; past the whole
picture's limit the text is flat and reported), `TextEffectPropertiesTest`'s HTML case takes a harsh rig alone.
chart-render 139, core-tests' `TextEffectPropertiesTest` 15, export-fo-tests' effect classes 19: all pass. **Gate b499**
(these bins on fork r89) against b496: **0 movers**, events equal, the probes' 324 the same, the corpora's text-effect
ids as before (three documents, none 3-D).

### 9.2 Section 8.3's table, restated

The fitted colour error /255 by section 9.1's measure, aligned ink box to ink box, before (step 1's build) and after
(today's, with the transparency fade), with the least coverage a glyph was measured at:

| Probe | before | after |
|---|---|---|
| wa71-01 to -07: circle at 36 pt, 1 to 12 pt wide and high | 8.3 to 19.1 | **4.0 to 11.9** (-06 11.9, -02 10.4; the rest within 8.9) |
| wa71-08 to -11: circle 3 pt at 11, 14, 18, 24 pt | 16.7 to 26.2 | **7.3 to 10.3** |
| wa71-12 to -23: the 12 presets on 72 pt bold | 6.1 to 15.8 | **3.0 to 10.8** (convex 10.8, slope 9.8, softRound 9.4, hardEdge 9.2) |
| wa71-24: hollow text | (not paired) | 3.6 |
| wa70-01, -02, -11: the run's bevel | 6.2, 16.9, 11.2 | 3.7, 10.4, 4.5 |
| wa70-04, -10: a run's bevel under the body's camera; a run's turned threePt | 19.0, 38.3 | 12.1, 11.4 |
| wa73-01, -08, -09, -12: gradient, two colours, two bevels, two lines | 13.9, 8.2, 8.3, 9.9 | 8.8, 3.7, 4.9, 4.7 |
| wa72-08 to -20: cameras, turned and flipped boxes, rigs | 11.3 to 20.3 | 6.5 to 17.5 |
| wb90's bevels at 36 and 14 pt (-06, -11, -13, -14, -16) | 17.1 to 36.2 | **5.7 to 11.4** |
| wa70-08, -09, wb90-04, -05: harsh | -, 39.9, -, 36.2 | 41.7, 24.8, 41.8, 28.3 |
| wb90-17: gallery style 5 at 11 pt | 54.3 | 27.7 |

The coverage is at least 0.95 on every glyph measured. Against the gate (section 8.5), after:

- 33 of the 76 lit pictures are within 9/255, 6 more within 10, and the 9 unlit ones are at 0.1 (step 1's build: 12
  of 70);
- wa73-14 is translucent and matches (0.60 for 0.60; colour 12.6), and wa73-17 (clear) matches in alpha (0.42) but
  not in colour (22.7);
- 9 are unpaired (the shadow composed in Word's picture, the body's line breaks).

Section 8.5's "28 of 76" was by the old measure.

### 9.3 Open, added to section 8.4

- wa73-02 (an outline over the fill under 3-D, 16.7): Word's outline colour reaches further in than half the stroke.
- wa73-17 (material clear): alpha matches, colour 22.7.
- wa73-13, wb90-09: Word composes a run's shadow into its 3-D picture; docx4j keeps two pictures, the same look, and
  the gate pairs them badly.
- Text boxes with a turning camera now go through WordArt's line layout (wa72-01: 0.90 pt at one line); the corpora
  have none. The CR's risks (§7) say so.

### 9.4 The second round: cr083-phase6b

`build_3d.py <staging> cr083-phase6b` (`probes-3d-b.tsv`): 6 files, 55 probes, all valid (`check_wordart.py`).
docx4j renders all six. Round one rebuilds identically (`probes-3d.tsv` and the documents unchanged). Staged
2026-11-15 and ordered through the portfolio.

- **wa74, the rigs on a flat face** (72 pt bold), 14 probes:
  - a run's harsh rig alone, with 6 pt of depth, with a bevel, with Word's "no 3-D" props3d, and with material matte;
  - soft, flood, balanced and threePt turned (lat 30), each with depth;
  - threePt alone (6251's form);
  - the body's harsh rig, from the front and under isometricLeftDown;
  - a run's harsh rig under the body's front and turned threePt (which rig lights it).
- **wa75, the outline** (72 pt bold), 11 probes:
  - 1.5, 3 and 6 pt over the fill, with a bevel and with depth alone;
  - hollow, with a bevel;
  - under isometricLeftDown, with a bevel and with depth;
  - a gradient outline on hollow text;
  - with no body scene.
- **wa76, flips and flat text**, 11 probes:
  - flipH turned 30, flipV, and both, under isometricLeftDown;
  - flipH with a run's bevel and no body scene;
  - flat WordArt flipped, and flipped turned (controls);
  - flipH from the front, with a plain run beside a bevelled one;
  - `a:flatTx` alone with a bevel, with a run's harsh rig under the camera, alone with no 3-D, and under a front scene.
- **wa77, the contour with geometry**, 6 probes: with 12 pt of depth from the front and turned; with a bevel from the
  front and turned; 6 pt with both; with depth and no body scene.
- **wa78, transparency**, 8 probes:
  - 40% with depth, from the front and turned;
  - 40% with a bevel and depth, turned;
  - clear material, turned;
  - a gradient with a transparent stop;
  - 40% with a shadow;
  - a transparent run beside an opaque one in one picture;
  - with no body scene.
- **wb91, body text**, 5 probes: a harsh rig with depth; a transparent fill; an outline over the fill; a contour with
  depth; a hyperlink's colour under threePt alone.

Still for phase 7 or 8, untouched here:

- the presets' shading tables on glyphs;
- small text;
- the turned frames' colour;
- Follow Path under a camera (wa72-15: the counters' inner walls);
- a shape's own 3-D carrying its text (wa73-18);
- decorations under the body's scene.

## 10. The second round read: cr083-phase6b (2026-11-15)

The round ran on the VM on 15 November, 07:30 to 07:32 (Word 16.0.20326.20318; to-vm 299 and 300), after the commit
b230d6211. It had 6 jobs and the controls `cr083r-mu-control-a` and `-b`, with no dialogs, problems or kills: 55 pages,
one probe a page. docx4j's side was the committed code first, then this section's changes. The measures are section
9.1's: the ink box unaligned; the colour aligned and fitted, at 95% coverage.

### 10.1 What Word does

| Probes | Word | Rule |
|---|---|---|
| wa74-02, -05 to -09, wb91-01 | harsh, soft, flood, balanced and threePt turned (lat 30), each on a face with 6 pt of depth: harsh 213/160, as docx4j's 212/160 | **every rig as CR-081 fitted it**, once the run has geometry (0.3 to 4.0/255) |
| wa74-01, -04 | harsh on a face with no bevel or depth, with no props3d or Word's "no 3-D" props3d: 141/106 (0.553 of the fill) | **open**: a non-default rig lighting a face with no geometry is lit at 0.553 under harsh, where its model gives 0.831 (section 10.3) |
| wa74-10, wb91-05 | threePt alone (6251's form), gold and the hyperlink's 0563C1: pictures at 255/200/0 and 5/102/200, 1.033 times the fill | **D30 as measured**: 7/255 on the default material too; docx4j keeps it text |
| wa74-11 to -14 | the body's rig against a run's: under the body's front or turned threePt, a run's harsh rig is not used | the body's rig wins, as built (5.1 to 9.4) |
| wa75-01 to -07, -11 | outlines of 1.5, 3 and 6 pt over the fill on 72 pt bold, with a bevel 7.5 to 9.0, with depth alone 3.0 to 3.1, hollow 4.4, no body scene 8.2 | the glyphs' outline the solid, the outline painted on its face within it: as built. wa73-02's 16.7 at 36 pt regular is that size's |
| wa75-10 | a hollow text's gradient outline: the gradient spans the run's frame | as a fill's (now docx4j's: 18.3 to 10.6) |
| wa76-01 | flipped across and turned 30 degrees: wa72-12's picture exactly | flipping across ignored, the turn after (as built) |
| wa76-02, -03 | flipped down, and both ways: **the text turned a half turn in its plane before the camera**, its depth on the side the unflipped text's is | a half turn in the plane, not after (the committed code turned the picture after the camera: its shape right, its light from below, and no glyph's colour fitted, 55.3 unaligned; with the half turn in the plane 15.4, as the unflipped's 14.4. Corrected by section 10.4: this said 52.9, an intermediate build's) |
| wa76-05, -06 | flat WordArt flipped across, and flipped and turned: **the text not mirrored**, turned as unflipped | **docx4j had mirrored flat WordArt's text** in a flipped box since phase 1 (DrawingML; VML's mirroring, phase 4, stands): now never mirrored, flipped down a half turn |
| wa76-04 | flipped across, a run's bevel, no body scene: drawn flat (the glyphs' outlines in the fill, no bevel) | **a flipped box's runs' 3-D with no body scene isn't drawn** |
| wa76-07 | flipped across, the body's front scene, a plain run beside a bevelled one: as unflipped | as built, with the text unmirrored |
| wa76-08 | `a:flatTx` with no `a:scene3d`, a run's bevel: **bevelled**, as with no `a:flatTx` | `a:flatTx` says nothing without the body's scene (docx4j had dropped the bevel) |
| wa76-09, -11 | `a:flatTx` under the camera with a run's harsh rig alone, and under a front scene with a bevel: flat | as built |
| wa77-01 to -06 | a contour with 12 pt of depth, with a bevel, with both | drawn by CR-081's rim: shape within 0.12 to 0.22 pt aligned, but under the camera 1.25 pt off (wa77-02), colour 10.2 to 31.4 (**open**; section 10.4: the contour is unlit, 0.3 to 12.8) |
| wa78-01, -06, -08 | a fill at 40% with depth, with a shadow, with no body scene: the picture at 0.60 | as built (the colour 0.8 from the front; 11.3 and 19.1) |
| wa78-02, -03 | the same under isometricLeftDown: 0.60 | alpha as built; colour 19.3, 22.2 (**open**) |
| wa78-04 | material clear under isometricLeftDown: Word's alpha 0.40, docx4j's 0.61 (its translucent face composited over the sides behind) | **open** (front, wa73-17, both 0.42) |
| wa78-05 | a gradient with a stop at 60% transparency: Word's picture fades down the gradient, 0.82 to 0.56 over the glyphs | the picture at the gradient's opacity (now docx4j's, from the front: 0.62 for Word's 0.65; colour 26.3) |
| wa78-07 | a transparent run beside an opaque one in one turned picture | drawn opaque (11.3); Word's per-run alpha unmeasured |

### 10.2 What changed (uncommitted)

- **`WordArtRenderer.draw`: Word's flip rule for DrawingML WordArt.** The text's turn is the box's, plus a half turn
  when the box is flipped down; it is never mirrored. Under the body's camera, the half turn is the text's in its plane
  (`wholeThreeD`'s `inPlane`: its glyphs, frames and effects turned before the camera), and the box's turn the
  picture's after. A flipped box's runs' 3-D with no body scene is drawn flat.
- **`WordArtText.isFlatText`** needs the body's `a:scene3d`.
- **`WordArtRenderer.graded`:** a front picture of a run whose gradient has a transparent stop takes the gradient's
  opacity across it, over the run's frame. This applies to front pictures, the whole picture from the front with one
  run, and body text.
- **`face3d`'s gradient** spans the run's frame.
- **A light rig fixed to the page** under a turned box was tried and reverted. Turning the lights the other way about
  the view made the turned boxes worse with either sign (wa72-12 14.2 to 28.2 and 30.0; wa76-02 79.4). Word turns the
  lit picture, as built; wa72-12's 14.2 is the unturned box's 14.4.
- **Tests:** `WordArtRendererTest` +3:
  - flipped text isn't mirrored (across, down, both);
  - a flipped box's bevel is flat with no body scene, and `a:flatTx` with no scene keeps it;
  - a transparent gradient fades the picture.

  chart-render 142, core-tests' `TextEffectPropertiesTest` 15, export-fo-tests' effect classes 19: all pass.
- **Gate b500** (these bins on fork r89) against b496: **0 movers**, events equal, the probes' 324 the same, the
  corpora's text-effect ids as before. Round one re-rendered with these changes is unchanged (42 of its 85 paired
  pictures within 9/255, by `tally_3d.py`: section 10.4).
- **Round two by the gate (section 8.5):**
  - 25 of the 42 paired pictures within 9/255 and 27 within 10, by `tally_3d.py` (section 10.4; this said "19 of 36
    lit pictures, 6 unlit", a hand count that left out every picture within 1/255 as unlit);
  - the translucent ones by alpha (wa78: 0.60 for 0.60 but -04);
  - placement within 0.62 pt but wa77-02 (1.25), wa78-04 (the 0.5-alpha ink box on a 0.40 picture) and wa78-05
    (1.20, the same);
  - wa74 and wa75's 72 pt bold at 0.61 to 0.62, as round one's.

### 10.3 Open, for phase 7's list or a third round

- **A non-default rig lighting a face with no geometry** (harsh 0.553; its lights by any half, or ambient and half the
  diffuse, give 0.549, but threePt's own case is the full model's 1.033). Other rigs alone are unmeasured. docx4j
  draws the full model: 41.7/255 on harsh. The third round's wa79 (section 10.5).
- **The contour with geometry** (wa77): its place under the camera and its colour. Its colour is section 10.4's;
  the walls between its rims are open (section 10.4, wa81).
- **Translucency under a turned camera:** clear material's alpha (0.40 for 0.61), a transparent fill's colour (19 to
  22; 15 to 18.5 after section 10.4), and runs of different alphas in one picture. Clear is the third round's wa82.
- From section 8.4:
  - the presets' shading tables on glyphs;
  - small text;
  - the turned frames' colour (14; 10.4 after section 10.4's counters);
  - Follow Path under a camera (wa72-15 12.7, 10.7 after the counters);
  - a shape's own 3-D carrying its text;
  - decorations under the body's scene.

### 10.4 The reading reviewed, and the fixes (2026-11-15)

Jason: "have fable review", then "do the pre-commit fixes and stage the third round". A Claude Fable 5.1 subagent
reviewed sections 10.1 to 10.3 and their code read-only, against Word's pictures. It confirmed the flip rule where
measured (wa76-01 to -07; VML untouched), `isFlatText` (wa76-08), `graded` (once a picture; `opacity` and it
exclusive), `face3d`'s frame, the three tests, and the reverted light experiment. Its findings, and what was done:

| # | Finding | Done |
|---|---|---|
| 1 | **`wholeThreeD` turned the effects' clip twice under flipV**: it passed the text rectangle turned by `inPlane` as the clip, and `turned` turns a clip with its picture. Equal insets in every probe hid it | The unturned rectangle is the clip. Test: flipped down, the top inset 0 and the bottom 72 pt, a shadow under the front scene (cut away before) |
| 2 | **Word's contour on text is unlit, in its exact colour**: 98 to 100% of Word's opaque pixels exactly C00000 on wa77-01, -05, -06, wb91-04 (78% on -02, the rest its walls), docx4j's 0 to 2%. CR-081 phase 5b found a shape's rim lit; a glyph's isn't | A glyph part's contour (`Scene3D.Part` exact) is drawn its colour, unlit: the face's band and the rim. Test: 95% of the opaque pixels exactly the contour's colour, from the front and under the front scene |
| 3 | The counts weren't reproducible: "19 of 36" and "33 of 76" were hand counts | `tally_3d.py` counts `gate_3d.py --align --all`'s output. The hand counts had left out every picture within 1/255 as "unlit" (9 in round one, 6 in round two); a lit picture can be that close (wa77-01 now 0.4), so every paired opaque picture now counts |
| 4 | "52.9 to 15.4" for wa76-02 was against an intermediate build | Section 10.1 corrected: the committed code fitted nothing (55.3 unaligned) |
| - | PLAUSIBLE: on wa77-02 Word's extrusion walls between the contour's rims are the fill's colour | Seen in the W's notches: Word's walls dark gold where docx4j's rim, swept front to back, covers them in red. Open: the third round's wa81 |

**Found while checking finding 2: a hole's sides faced the wrong way.** `Scene3D.rings` turned each subpath's normal
outward by the subpath's own signed area, which for a hole (a glyph's counter) points into the solid. So a counter's
walls were lit as if they faced the other way, and the contour's rim in a counter was swept under the face: the o's
inner ring 4.66 pt across in docx4j against Word's 6.09, the 1.5 pt rim missing. The side is now the one the
flattened outline's outside is on, at the middle of the subpath's longest segment (the flattened polygon, not the
curves: a chord's middle is up to the flatness inside a curve, and an o has no straight side). The o's edges now
match Word's to 0.01 pt. CR-081's shapes take the same rule; none of its probes has a hole, and `Scene3DTest`'s 357
pass unchanged. Test: an annulus's inner segments face its middle, as an `Area` and under even-odd.

The fitted colour error /255, aligned, at gate b500's build and now:

| Probes | b500 | now |
|---|---|---|
| wa77-01, -06, wb91-04 (its two pictures): a contour with 12 pt of depth | 10.6, 10.2, 9.9 and 11.2 | **0.4, 0.3, 0.6 and 0.0** |
| wa77-02 to -05 | 24.7, 15.5, 20.8, 31.4 | 12.8, 8.8, 6.5, 7.6 |
| the crossings' p95 (the counters' rims): wa77-01, -03, -06; wb91-04's two; wa77-04 | 1.56 to 1.57; 1.47, 0.99; 0.54 | 0.28 to 0.30; 0.53, 0.38; 0.31 |
| wa72-10 to -15, -20, wa73-05, -10: turned and flipped frames, under the camera | 13.3 to 14.9 | 9.7 to 10.7 |
| wa72-16, -17 | 13.7, 17.5 | 9.2, 13.8 |
| wa76-01 to -03: flipped under the camera | 14.2, 15.4, 15.4 | 10.2, 10.6, 10.6 |
| wa78-02, -03: a transparent fill under the camera, its colour (alpha 0.60 both) | 19.3, 22.2 | 15.2, 18.5 |
| wa70-04, wa73-11, -15, wa74-14, wa75-09, wa78-07 | 12.1, 4.9, 7.4, 9.4, 10.3, 11.3 | 11.5, 4.4, 5.8, 8.9, 9.5, 10.2 |

No other picture of either round moved by 0.3/255, nor any ink box by 0.05 pt or crossings' p95 by 0.1 pt, and none
moved the worse way.

By `tally_3d.py` (every paired opaque picture; the translucent are measured by alpha, section 10.1):

| | b500 | now |
|---|---|---|
| Round one (85 paired, 2 translucent, 7 unmeasured, 9 unpaired) | 42 within 9/255, 48 within 10 | 42, 50 |
| Round two (42 paired, 9 translucent, 8 unpaired) | 25, 27 | **33, 34** |

Round two's past 9: harsh on a face with no geometry (wa74-01, -04, 41.7: section 10.3), wa77-02 (12.8: its walls),
wa76-01 to -03 (10.2 to 10.6), wa75-10 (10.6), wa75-09 and wa78-07 (9.5, 10.2).

Still open from the review's list:

- wa77-05: Word's face is wholly its 6 pt contour's red over a 3 pt bevel; docx4j shows the bevel's gold within the
  rim (7.6, within the gate). wa81-08 and -09 ask from the front.
- The effects under a half turn, warped text and Follow Path flipped down, the half turn's centre with unequal insets,
  a callout's text rectangle flipped, and a rig alone in a flipped box (drawn flat): all unmeasured, the third
  round's wa80.

Tests: `WordArtRendererTest` +3 (the clip, the contour, the counters), each failing on the code before.
chart-render 145 (`Scene3DTest` included), core-tests' `TextEffectPropertiesTest` 15, export-fo-tests' effect classes
19: all pass. **Gate b501** (these bins on fork r89) against b496: **0 movers**, events equal.

### 10.5 The third round staged: cr083-phase6c

`build_3d.py <staging> cr083-phase6c` (`probes-3d-c.tsv`): 4 files, 75 probes. docx4j renders all four, a page a
probe. Staged 2026-11-15 under `bridge/staging/cr083-phase6c`, the hashes checked.

- **wa79, every rig on a face with no geometry** (72 pt bold), 40 probes, to fit harsh's 0.553:
  - each of the 15 named rigs and the 12 legacy ones alone;
  - harsh from tl, l, b and r, and turned lat 30 and rev 90;
  - soft, flood and contrasting with Word's "no 3-D" props3d;
  - harsh with material metal;
  - harsh on white and on blue, soft on white (the ambient and the diffuse apart).
- **wa80, flips**, 17 probes:
  - flat text flipped down, both ways, and down and turned 30;
  - the top inset 0 and the bottom 20 pt flipped down, flat (with an unflipped control) and under isometricLeftDown:
    the half turn's centre;
  - flipped down and turned 30 under the camera;
  - a shadow flipped down, flat, and under the front scene with those insets (finding 1's case);
  - Follow Path (textArchUp) and textWave1 flipped down;
  - a run's bevel with no body scene flipped down; a run's harsh rig alone flipped across and down;
  - a wedgeRectCallout flipped across, and unflipped: the geometry's text rectangle;
  - flipped down, a plain run beside a bevelled one under the front scene.
- **wa81, the contour with geometry**, 11 probes:
  - a blue extrusion colour with a 3 pt contour and 12 pt of depth under isometricLeftDown: which colour the walls
    between the rims take;
  - contours of 1 and 6 pt with 12 pt of depth;
  - isometricRightUp and isometricTopUp (the other walls);
  - "HOH" under isometricLeftDown (notches and a counter);
  - a gradient fill; a 6 pt contour with a bevel and depth from the front; a 1.5 pt contour with a bevel on 72 pt
    bold; material metal; the body's harsh rig.
- **wa82, translucent materials** (72 pt bold), 7 probes: clear with depth alone, 6 pt from the front and turned, and
  12 pt turned; clear on blue; translucentPowder turned; powder turned (a control); a clear run beside a plain one.

## 11. The third round read: cr083-phase6c (2026-11-15)

The round ran on the VM on 15 November, 10:49 to 10:50 (bridge 22479f7; to-vm 301 and 302), on Jason's go. It had 4
jobs and the controls `cr083t-mu-control-a` and `-b`, all opened silently, with no dialogs, problems or kills: 75 pages,
one probe a page. docx4j's side is section 10.4's code (gate b501). Word's save dropped the `w14:props3d` of Word's "no
3-D" form (wa79-34 to -36) and kept their `w14:scene3d`; it filled in `extrusionH="0"` and `contourW="0"` where absent,
and changed nothing else of the 3-D, the flips, the warps or the callout (the portfolio's comparison). `gate_3d.py` now
reports a picture with no pixel at 0.5 alpha by its alpha alone (wa82-01) where it had stopped. This section reads the
round; no code has changed for it.

### 11.1 A rig alone on a face with no geometry (wa79, 72 pt bold)

Word's face, median of its opaque pixels, as a share of the fill (G; R too where a coloured rig makes it differ),
against docx4j's now and against the rig table's diffuse share alone, with no ambient and no highlight (D+:
`Scene3D.RIGS`, sum D_i max(0, z_i)):

| Rig | Word | docx4j now | D+ |
|---|---|---|---|
| threePt (D30: docx4j keeps it text) | 1.042 | text | 1.004 |
| balanced, flood, twoPt | 0.823, 0.729, 0.734 | 0.984, 0.854, 1.010 | 0.818, 0.730, 0.730 |
| harsh (also from tl, l, b, r, and rev 90) | 0.552 | 0.831 | 0.565 |
| harsh turned lat 30 | 0.521 | 0.828 | 0.555 |
| soft | 0.672 | 0.958 | 0.508 |
| morning, sunrise, sunset, chilly, freezing (coloured) | 0.854, 0.792, 0.698, 0.885, 0.750 | within 1.7/255 but chilly 16.4 | 0.831, 0.772, 0.660, 0.878, 0.739 |
| contrasting, flat, glow, brightRoom | **0 (black)** | 1.0 | 0.001 to 0.010 |
| legacyFlat2 to 4 | 0.42 to 0.45 | 0.72 to 0.76 | 0.20 to 0.32 |
| legacyNormal2 to 4 | 0.31 to 0.34 | 0.46 to 0.50 | 0.22 to 0.24 |
| legacyHarsh2 to 4 | 0.15 to 0.20 | 8.0/255 | 0.155 to 0.202 |
| legacyFlat1, legacyNormal1, legacyHarsh1 | saturated, blue 147, 171, 202 on gold | blue 43 to 59 | 1.01 to 1.16 |

What it shows:

- **A factor of the fill, one per rig:** harsh 0.553 on gold, white and blue alike; soft 0.671 on gold and white. No
  highlight: blue stays 0 on gold, where docx4j's has 4 to 7.
- **The rig's direction and rev don't change it** (wa79-28 to -31, -33: all 0.552), as a front face's own symmetry
  says; lat does (0.521).
- **The rig's ambient doesn't light it:** the four rigs that are all ambient in CR-081's fit draw the face black.
- **The diffuse share alone, D+, fits 14 rigs within 0.04** (and harsh within 0.013), but not soft (0.508 for
  0.672), legacyFlat2 to 4 (0.10 to 0.22 short) or legacyNormal2 to 4 (0.07 to 0.12 short); no response shape tried
  ((1+z)/2, |z|, z squared, its root, a step) and no ambient weight does better (rms 14.3/255 for D+; 13.3 with 0.06
  of the ambient). The three "1" legacy rigs, each with a light at z = 1, add white about 3.4 times the table's highlight.
- **Word's "no 3-D" props3d is the same as none** (wa79-34 to -36 equal -03, -05, -06: Word drops it on save), but
  **material metal lights it as CR-081's model does** (wa79-37: docx4j 2.7/255): the rule is the material none's, the
  default where a run has no props3d.
- So D30 stands (threePt is the one rig whose factor is near 1), and section 10.3's harsh 0.553 is explained in kind:
  a face with no geometry and no material is lit by the rig's lights alone, without its ambient or highlight.

Two ways to draw it, for Jason: **(a)** D+ (the rig table's lights, no ambient or highlight; rms 14/255 over the 27,
the turned rigs by the same table), or **(b)** Word's 27 measured factors per channel for an unturned rig (exact at
these), D+'s ratio carrying a lat or lon turn. Either replaces docx4j's 17 to 47/255 on these faces (8 of 39 within 9
now). Superseded by section 11.7.

### 11.2 Flips (wa80)

Every probe matches Word's orientation and place: ink boxes within 1 pt at 144 dpi (a pixel), the flat ones by raster.

- Flat text flipped down, both ways, and down and turned 30 (wa80-01 to -03): upside down, as built.
- **The half turn is about the box's centre** with the top inset 0 and the bottom 20 pt, flat and under the camera
  (wa80-04, -06): the text's place as docx4j's (box 0.5 pt; -06 colour 10.6).
- An outer shadow flipped down (wa80-08) falls with the turned text, as docx4j's (alpha 0.50 and 0.50, ink 0.13 pt);
  under the front scene with those insets (wa80-09, section 10.4's finding 1) 11.2, ink 0.26 pt.
- Follow Path and textWave1 flipped down (wa80-10, -11): as docx4j's.
- **A run's bevel or a rig alone in a flipped box is drawn flat** (wa80-12 to -14: Word's flat gold, unlit), as
  docx4j's.
- A wedgeRectCallout flipped across (wa80-15): its text where the unflipped callout's is (wa80-16), as docx4j's.
- Under the camera, the pictures' colour 10.4 to 11.2 (wa80-06, -07, -09), the turned frames' (section 10.4).

The flip rule (section 10.1) is confirmed on every case the review listed.

### 11.3 The contour with depth (wa81)

**Word draws a text contour as two rings, at the face and at the back, and the walls between them as the extrusion:**
on "HOH" under isometricLeftDown (wa81-06) each letter's walls are the fill's gold, lit, between a red ring round the
face and one round the back; with `extrusionClr` blue (wa81-01) they are blue; with a 1 pt contour (-02) the same,
thinner rings. docx4j sweeps the contour's rim the whole depth, the walls all red: 12.8 to 33.1/255 on the turned
pages (wa81-01, -02, -04, -05, -06, -10), as wa77-02's 12.8 (section 10.4). Where no wall shows it matches: a 6 pt
contour turned 3.8 (its rings cover the walls), a gradient from the front 0.5, the body's harsh rig 0.2, a 1.5 pt
contour over a bevel on 72 pt bold 7.7.

Also: **a 6 pt contour over a 3 pt bevel covers the face** from the front (wa81-08, 18.8; and wa77-05 turned): Word's
face all red, docx4j's gold within the rim. A 3 pt contour over the same bevel doesn't (wa77-03, 8.8). Unexplained.

### 11.4 Translucent materials (wa82, 72 pt bold)

- Clear with 6 pt of depth: from the front both at 0.10 alpha (wa82-01); turned 0.48 and 0.47 (-02), on blue 0.48 and
  0.47 (-04). With 12 pt (-03) **Word stays at 0.48 where docx4j's is 0.65**, as wa78-04's 0.40 and 0.61: Word's text
  shows one layer, its alpha not growing with depth; docx4j composites the sides behind the face (CR-081's shape
  rule). Colour where both are past 0.3: 48 to 69/255 (the alpha's spread).
- translucentPowder turned: 0.42 and 0.49 (-05).
- **Powder (opaque, the control) turned: 29.4/255**, docx4j's face 255/234/43 against Word's 217/170/11 (-06): CR-081's
  powder fit (3.09/255 on shapes) doesn't hold on text.

### 11.5 The count

By `tally_3d.py`: 13 of the 55 paired pictures within 9/255; 6 translucent (by alpha, above); 13 pages without a
picture on either side (wa80's flat ones, compared by raster) or on Word's alone (wa79-01, D30). Past 9: wa79's
no-geometry faces (31), the contour's walls (wa81, 7), the turned pictures' 10.4 to 11.2 (wa80, 3), powder (wa82-06).

### 11.6 Open, from this round

1. The face with no geometry: section 11.7's rule (soft lights, and material none), then wa79 re-gated.
2. The contour as two rings and the walls the extrusion's, lit (wa81, wa77-02): measured enough to build; the rings'
   depth (how far each reaches along the walls) is to be fitted from wa81-02, -06.
3. Clear on text as one layer (wa82-03, wa78-04).
4. Powder on text (wa82-06).
5. A wide contour over a bevel covering the face (wa81-08, wa77-05).

### 11.7 The misses explained: soft lights (2026-11-15)

Jason: "have fable look into the flat face misses". A Claude Fable 5.1 subagent, read-only, against wa79 and CR-081's own
pictures and fit inputs (its pipeline reproduced CR-081's stored fits exactly before any change). Its scripts and
tables are archived in `~/claude-scratch-archive/docx4j/2026-11-15-cr083-6r/fable-flat/`.

- **What material none removes is the rig's true ambient** (CONFIRMED on Word's pixels, no fit): Word's face past
  the bevel under matte in CR-081's front-on probes, less wa79's face, is the table's ambient within 0.01 for 20 rigs.
  For legacyFlat2 to 4 it is 0.312 each, and for legacyNormal2 to 4 0.141 to 0.156: a constant for the family,
  whatever the light's direction, where the fitted ambients vary (0.42 to 0.52, 0.22 to 0.27). Soft's is 0.297 of
  its fitted 0.429.
- **Those rigs have soft lights.** [MS-ODRAW]'s 3D-Style Boolean Properties: `fc3DKeyHarsh` and `fc3DFillHarsh`, 0
  "an infinite, uniform, planar light source", 1 "a directional light source"; the key's default 1, the fill's 0
  (checked against the page). A soft light I (1 + n.L) / 2 is, on any geometry, ambient I/2 plus a Lambert light I/2,
  so a bevel's pictures can't tell them apart and CR-081's fit put half of each soft light into the ambient. Only a
  face with material none, which drops the true ambient and keeps the soft light's constant half, separates them.
- **The rule:** colour = fill (A_material A_rig + sum D_i max(0, n.L_i + w_i)) + 255 ks sum S_i max(0, R_i.v)^p, with
  w_i = 0 for a harsh light and 1 for a soft one. Material none (no `w14:props3d`, or Word's "no 3-D" one): A_material
  0, ks 3.41, p at least 32. Every other material: A_material 1, as now, so for harsh lights the formula is today's.
- **Seven tables refitted** (soft, legacyFlat2 to 4, legacyNormal2 to 4) with the soft lights' w = 1 and the
  constraint that the face with material none is wa79's: each **better on CR-081's pictures than the table it
  replaces** (soft 2.90 to 0.69 mean; legacyFlat4 1.97 to 0.72; the rest 0.64 to 0.73) and exact on wa79. The same
  constraint without soft lights is worse than the tables (legacyFlat2 1.42, soft 1.79). Harsh refitted so finds no
  soft light. The refits look like Office's extrusion lights: legacyFlat2 an ambient 0.305 (MS-ODRAW's
  `c3DAmbientIntensity` default, 0x4E20), a harsh key and a soft fill (PLAUSIBLE identification).
- **The white of legacyFlat1, legacyNormal1 and legacyHarsh1** is 3.41 times the table's highlight of their frontal
  light (3.407, 3.406, 3.456; CONFIRMED); balanced's, twoPt's and threePt's blue 0 bound the exponent at 32 or more.
- **wa79 under the rule** (the 20 tables kept, the 7 replaced; re-run here): mean 1.8/255 per channel, worst 7.3
  (sunset; morning 5.7, sunrise 4.4: their tables' small ambient, 0.01 to 0.02, is also light), threePt 7.2 (D30
  keeps it text). harsh on white and blue, and soft on white, follow within 3.
- **Open:** harsh turned lat 30 is 0.557 by the rule with `lighting()`'s turn (6.5/255 on G), Word's 0.521; the
  opposite lat sign gives 0.516 (1/255). One probe can't settle the sign (a lat 30 and 330 pair on a run would; CR-081
  measured a shape's sign within 2.2/255, fxh5). Material none on a face with geometry is unmeasured.

### 11.8 Built (2026-11-15, uncommitted)

Jason: "commit then build" (the reading committed ee21205fa, then section 11.7's rule built):

- **`Scene3D`:**
  - a light's row may end in its wrap; a soft light (wrap 1) lights by max(0, n.L + 1), and its highlight still needs
    n.L > 0;
  - the seven tables are replaced by section 11.7's refits, every light kept, as tested;
  - `BARE`, no material: no share of the rig's ambient, highlight 3.41, exponent 64;
  - `Part`'s `bare` flag chooses it.
- **`WordArtText.Run.hasNoMaterial()`:** a rig lighting a face alone with no `w14:props3d`, or one whose
  `prstMaterial` is none. A geometry-less props3d with no `prstMaterial` is taken as warmMatte (unmeasured). The flag
  reaches the whole picture's parts (its own group) and the front pictures, WordArt and body text alike.
- **CR-081's shading test** (`Scene3DTest`, 357 probes against Word): mean 2.07 to 1.93/255, worst unchanged (8.47).
- **wa79:** every rig within 5.3/255 (was 17 to 47 on 31 pages); harsh alone 2.0 in all three rounds (wa70-08,
  wb90-04, wa74-01, -04: 41.7 before). Morning, sunrise, sunset and freezing moved 1.0 to 2.9 the other way (to 3.6 at
  most): their tables' ambient of 0.01 to 0.02 is light that the face with no material keeps (section 11.7's
  optional refit).
- **By `tally_3d.py`:**
  - round one 45 of 85 within 9/255 (42);
  - round two 35 of 42 (33; wa74-06, soft with depth, 4.0 to 0.3);
  - round three 44 of 55 (13).
  No other picture of any round moved by 0.3/255.
- **Tests:** `WordArtRendererTest` +1: harsh, soft, contrasting, Word's "no 3-D" form and metal, each within 6/255 of
  Word's face (docx4j's harsh was 212/160 for Word's 141/106). chart-render 146, core-tests' `TextEffectPropertiesTest`
  15, export-fo-tests' effect classes 19: all pass.
- **Gate b502** (these bins on fork r89) against b496: **0 movers**, events equal.

## 12. The contour's rings and clear text as one layer (2026-11-15)

Jason: "build contour rings and clear material, then do the fourth Word round".

### 12.1 The contour with depth

**Word's text contour with depth is the solid grown by the rim, its edges rounded in the contour's colour, its walls
between the colour of its extrusion, lit.** Up close on "HOH" (wa81-06):
- every edge of the extruded letter is red: the face's outline, the back's, and each edge running back from a sharp
  corner;
- the flat walls between them are the fill's gold, lit (blue with `extrusionClr` blue, wa81-01);
- its silhouette is the outline grown by the rim along the whole depth.

Two variants without the grown walls failed: rings at the face and back alone, and rings with corners. Each put the
silhouette between the rings a rim inside Word's (crossings p95 0.4 to 2.4 pt).

**Built** (`Scene3D.contourRim`, a glyph's, its walls' colours given):
- the rim's geometry stays CR-081's, the whole depth;
- its two rounded ends, and the straight part at each corner (a vertex turning 30 degrees or more), are the contour's
  colour, unlit;
- along each side, the straight part is that side's wall colour (`extrusionClr`, else the face's paint at the
  outline), lit;
- each ring reaches `RING` = 2 rims along the side past its rounded end.

The reach was fitted on the nine turned contour pages of rounds two and three (sum of colour errors /255): rim the
whole depth 137.0; reach 0 rims 151.9, 1 rim 109.5, **2 rims 107.6**, 3 rims 114.4, 4 rims 122.6. A 1 pt contour fits
best at 0 (13.7), a 6 pt at 2 or more: how the reach goes with width and depth is the fourth round's.

| Page | before | now |
|---|---|---|
| wa81-02, 1 pt contour | 33.1 | 15.4 |
| wa81-06, HOH | 20.8 | 14.2 |
| wa81-05, isometricTopUp | 16.3 | 13.8 |
| wa77-02 | 12.8 | 11.2 |
| wa81-04, isometricRightUp | 12.8 | 10.7 |
| wa81-01, blue extrusion | 17.0 | 18.3 |

wa81-03 (3.8), wa77-05 (7.6) and the front views are unchanged; placement is unchanged everywhere. Shapes keep CR-081's
rim. Test: `WordArtRendererTest.aGlyphsContourLeavesItsWallsBetweenRings` (HOH with a blue extrusion: its walls blue,
its rings red).

### 12.2 Clear text as one layer

**Word shows a translucent material on text as one layer, the nearest surface's.** A shape's surfaces are composited,
as CR-081 measured. Unaligned alpha percentiles 10/25/50/75/90:

| Page | Word | docx4j composited | one layer |
|---|---|---|---|
| wa82-02, clear with 6 pt of depth, turned | 0.33 0.48 0.48 0.48 0.53 | 0.36 0.47 0.48 0.71 0.76 | 0.34 0.47 0.47 0.47 0.48 |
| wa82-03, the same with 12 pt | 0.33 0.47 0.48 0.48 0.66 | 0.37 0.48 0.66 0.73 0.84 | 0.34 0.47 0.47 0.48 0.48 |
| wa78-04, clear with a bevel and depth, turned | 0.20 0.30 0.40 0.48 0.64 | 0.34 0.48 0.63 0.75 0.85 | 0.20 0.29 0.38 0.48 0.61 |

**Built:** `Scene3D.Raster`'s `nearest` mode, each sample its nearest surface's colour whatever its alpha. A picture
uses it when a translucent lit part is a glyph's and none is a shape's. Results:
- translucentPowder (wa82-05): alpha 0.54 to 0.40 (Word's 0.42);
- the ink boxes of the clear pages: 22.65 to 7.87 pt (a box at the 0.5 alpha these pictures sit at is noise);
- wa82-05's ink box 2.23 to 0.25 pt.

Test: `clearTextIsOneLayer` (median 0.48).

`gate_3d.py` now aligns a translucent picture by its faint ink (0.05). Its 0.5 box had misplaced docx4j's, and with
it the alpha and colour measures (wa78-04 read 0.24 where the unaligned percentiles say 0.38). By it, now:
- wa78-04: 0.37 for 0.40, colour 14.8 (19.8 composited);
- wa82-02 to -04: 0.47 for 0.48, colour 8.9 to 13.3 (15.6 to 23.9);
- wa82-05: 0.40 for 0.42, colour 20.0.

### 12.3 Tests and gate

`WordArtRendererTest` +2; chart-render 148 (`Scene3DTest`'s shading unchanged at 1.93 / 255), export-fo-tests'
effect classes 19: all pass. By `tally_3d.py`, rounds one, two and three are unchanged at 45 of 85, 35 of 42 and 44 of
55 within 9/255 (the contours that improved are still past 9), and no picture but wa81-01 moved the worse way.
**Gate b503** (these bins on fork r89) against b496: **0 movers**, events equal.

### 12.4 The fourth round staged: cr083-phase6d

`build_3d.py <staging> cr083-phase6d` (`probes-3d-d.tsv`): 3 files, 39 probes, all valid (`check_wordart.py`).
docx4j renders each, a page a probe. Staged 2026-11-15 under `bridge/staging/cr083-phase6d`, the hashes checked.

- **wa83, the contour's rings** ("HOH", 72 pt bold), 21 probes:
  - contours of 1, 2, 3, 4.5 and 6 pt by depths of 6, 12 and 24 pt under isometricLeftDown, with a blue extrusion so
    that the walls stand apart from the red rings: how far a ring reaches along a wall, with the width and the depth
    (section 12.1's `RING`);
  - contours of 1.5, 3, 4.5 and 6 pt over a circle 3 pt bevel, and a 6 pt contour over bevels 1.5 and 6 pt wide, from
    the front: when the contour covers the face (section 11.3: wa81-08, wa77-05).
- **wa84, a rig turned** (72 pt bold), 6 probes: harsh alone on a face with no geometry, turned lat 30 and 330 and lon
  30 and 330; harsh with 6 pt of depth, lat 30 and 330 (the turn's sign, section 11.7).
- **wa85, materials on text** (72 pt bold, the runs' bevel and 4.5 pt of depth), 12 probes:
  - powder from the front and turned (section 11.4: 29.4/255);
  - plastic, softEdge, dkEdge, flat, softmetal, legacyPlastic and legacyMetal, turned (CR-081's fits on text, unmeasured);
  - material none with a bevel, front and turned (section 11.7: unmeasured with geometry);
  - a harsh rig with a props3d of no geometry and no `prstMaterial` (none or [MS-DOCX]'s warmMatte).

## 13. The fourth round read: cr083-phase6d (2026-11-15)

The round ran on the VM on 15 November, 12:32 to 12:33 (bridge 22479f7; to-vm 303 and 304), on Jason's go. It had 3
jobs and the controls `cr083u-mu-control-a` and `-b`, all opened silently, with no dialogs, problems or kills: 39 pages,
one probe a page. Word's save changed none of the 3-D. It filled in `extrusionH="0"` and `contourW="0"`, kept material
none with a bevel, and wrote wa85-12's empty `w14:props3d` as `prstMaterial="warmMatte"`, the schema's default made
explicit (the portfolio's comparison). docx4j's side is section 12's code (gate b503).

### 13.1 A rig turned (wa84, 72 pt bold)

| Probe | Word | docx4j | fitted /255 |
|---|---|---|---|
| wa84-01, harsh alone, lat 30 | 133/100/0 | 142/107/0 | 5.3 |
| wa84-02, harsh alone, lat 330 | 129/98/0 | 132/99/0 | 1.4 |
| wa84-03, harsh alone, lon 30 | 255/212/0 | 255/213/0 | 0.4 |
| wa84-04, harsh alone, lon 330 | 0/0/0 | 4/3/0 | 2.3 |
| wa84-05, harsh with 6 pt of depth, lat 30 | 206/156/1 | 211/159/1 | 2.7 |
| wa84-06, the same, lat 330 | 199/150/0 | 201/151/1 | 1.3 |

**The turn's sign is CR-081's on text too:** lon in both directions within 2.3, and lat with depth within 2.7.
Section 11.7's open question is settled: the 0.557 against Word's 0.521 at lat 30 is the face-with-no-material rule's
residual (5.3/255), not the sign; its lat 330 is 1.4.

### 13.2 Materials on text (wa85, 72 pt bold, the runs' bevel and 4.5 pt of depth)

- **Within 9/255, turned:** plastic 7.0, softEdge 7.6, dkEdge 7.1, legacyPlastic 7.0, legacyMetal 6.8; softmetal 9.9.
  CR-081's fits hold on text as on shapes, about as well as warmMatte's bevels (section 10).
- **Material none with a bevel is warmMatte** (wa85-10 front 6.6, -11 turned 7.4): drawn so. Section 11.7's rule
  (no ambient) is for a face with no geometry alone.
- **A `w14:props3d` with no `prstMaterial` is warmMatte** (wa85-12, 0.3; Word's save writes it so), as built.
- **Powder** is open: 26.1 from the front, 29.4 turned (as wa82-06). Word's face is 252/230/41 from the front and
  217/170/11 turned; docx4j's is 255/255/3 and 255/234/43, too bright.
- **Flat** is open: 42.6. Word's face is 247/187/1, nearly the fill unlit; docx4j's is 187/154/55, CR-081's fit (its own
  light, wash and rim) on a grey ellipse. A flat material on text may be the fill unshaded. One probe; unmeasured from
  the front.

### 13.3 The contour's rings (wa83)

Jason: "contour rings still need work, ask fable for help". A Claude Fable 5.1 subagent took wa83 and the earlier
contour pages. It worked on a copy of `Scene3D` compiled alone against a frozen copy of docx4j's classes, read-only on
the repository. It measured run lengths along the projected depth direction and across it. Its tools, patch and
results are archived in `~/claude-scratch-archive/docx4j/2026-11-15-cr083-6r/fable-ring/`.

### 13.4 Word's rule for a glyph's contour with depth, built

In rims (half the contour's width):

- **Nothing goes with the depth** (CONFIRMED): along a side the lit wall is the depth less 1.15 contour widths (1.07 to
  1.25) at 6, 12 and 24 pt alike.
- **The front ring is the rim's rounded front end alone** (CONFIRMED): the red run from the face along a dark wall is
  1.32 contour widths on all fifteen turned pages, about 1.0 of it the face's ring crossed obliquely.
- **The back ring reaches two rims along the straight part from its end** (CONFIRMED): Word's back run is 1.05
  contour widths, docx4j's 1.12 (section 12.1's value, kept).
- **A corner's band covers its arc and about 1.1 rims of the wall each side** (CONFIRMED on the top walls: the lit
  sliver across a stem's top is its width less 1.12 contour widths). Bands are drawn at concave edges too (the
  crossbar meeting a stem). A curve's flattening turns less than a corner and has none.
- **The fill sits 0.75 rim behind the ring**, the ring's inner half rounding down to it from the outline (a quarter
  ellipse). The effect is CONFIRMED; its depth and shape are fitted (0.5: 114.8, 0.75: 107.1, 1: 113.1 summed over
  wa83's turned pages). Turned, Word's gold is thinner on the sides facing the camera, shifted back, with more red on
  the sides facing away; the silhouette is unmoved. A front view is unaffected.
- The silhouette, the outline grown by the rim the whole depth, is right as built (crossings p95 0.44 pt or less).
- Word's walls facing +x are about 20/255 lighter than docx4j's: lighting, not the contour (open).

**Built** (`Scene3D`: `RING_FRONT` 0, `RING_BACK` 2, `CORNER_BAND`, `RECESS_RIMS` 0.75; `contourRim` splits each
side's straight part along its length (the corner bands) and its depth (the front ring, the wall, the back ring);
`part()` recesses a glyph's fill where it has a contour and no top bevel). The subagent's fit preferred a corner band
of 1.75 rims. **1.25 is taken**, near the measure, because the fit plausibly makes up for the walls' 20/255. That
costs 6 on wa83's sum and 0.4 on the nine pages below.

| Pages (sum of fitted colour /255) | the rim all red (ff5ac596e) | section 12 (RING 2) | now |
|---|---|---|---|
| wa77-02, -05, wa81-01 to -06, -10 (nine turned) | 137.0 | 107.6 | 65.1 |
| wa83-01 to -15 (turned, 1 to 6 pt by 6, 12, 24 pt) | 474.5 | 261.4 | 113.0 |
| front views (wa77, wa81: eight; wa83-16 to -21: six) | 43.2; 59.0 | the same | the same |

Per page:
- wa83-01 to -15 now 3.2 to 12.1; the 6 pt by 24 pt is the worst. There 3.9 is red where Word shows wall: the bands,
  which Word keeps narrower on the top walls.
- wa77-02 5.9; wa81-01 8.9, -02 10.9, -04 6.5, -05 8.1, -06 5.7, -10 7.7.
- By `tally_3d.py`: round two 36 of 42 within 9/255 (35), round three 49 of 55 (44), round four 30 of 39 (18), round
  one 45 of 85 as before. No picture moved the worse way. The translucent pictures of rounds one to three are now
  measured with section 12.2's alignment.

Open:
- the corner bands on side walls (unmeasured; the top walls' 1.1 is taken for both);
- the recess measured edge-on (lat 90) rather than fitted;
- a contour over a bevel covering the face (wa81-08 18.8, wa83-19 13.1, -21 15.9);
- the walls facing +x.

Tests: chart-render 148 (`aGlyphsContourLeavesItsWallsBetweenRings` holds), export-fo-tests' effect classes 19.
**Gate b504** (these bins on fork r89) against b496: **0 movers**, events equal.

### 13.5 Open after the fourth round

1. A contour over a bevel covering the face (wa81-08, wa83-19, -21; wa77-05).
2. Powder (26 to 29) and flat (42.6) on text (section 13.2).
3. The walls facing +x under isometricLeftDown, about 20/255 too dark.
4. The corner bands on side walls, and the recess, measured directly.
5. From section 8.4: the presets' shading tables on glyphs, small text, Follow Path under a camera, a shape's own 3-D
   carrying its text, decorations under the body's scene.

### 13.6 The walls' colour, looked into (2026-11-15, nothing changed)

Jason: "'docx4j draws the walls facing right about 20/255 too dark' can we fix that?"

- **The claim doesn't hold where it was made.** On wa83, every turned page, Fable's own aligned class breakdown gives
  Word's dark blue walls 1/18/31 and docx4j's 0/19/32. wa83's remaining error is at boundaries (red against wall), not
  in the walls' colour. The 0/53/88 against 0/37/64 Fable quoted is no main mode of either picture.
- **A real wall gap is on gold walls under a camera.** On wa72-12, -17, wa73-05, wa76-02 (bevel and 4.5 pt of depth),
  aligned:

  | Wall | Word | docx4j |
  |---|---|---|
  | lit | 172/136/19 | 170/130/7 |
  | dark | 61/47/7 | 57/43/1 |
  | wa72-11's (12 pt of depth, obliqueTopLeft) | 184/144/21 | 166/127/3 |

  As diffuse plus white, Word's lit wall is 0.60 of the fill plus 19 white; docx4j's is 0.64 plus 7. The walls make up
  about 7 of each such page's 10.4/255. CR-081 found the same on shapes (phase5b-findings section 7: "a coloured
  extrusion's highlight: 12/255 brighter in Word's than the model gives; grey walls fit").
- **Tried, on a scratch copy of Scene3D, none kept** (summed fitted colour over wa72-08 to -20, base 124.7; the front
  views wa71, 182.8; the contour pages wa83, 113.0):
  - all surfaces' highlight by Blinn's half vector: 161.0, front views 449.7;
  - Phong exponent 6 or 4 (warmMatte's is 8): 125.1, 130.4, front views 196.0, 255.1;
  - highlight doubled: 134.0;
  - the lights fixed to the camera rather than turned with the drawing: 377.2;
  - the walls' highlight alone by Blinn: 126.0;
  - the walls' highlight alone at exponent 4: 121.5; at exponent 2: 119.9 (wa83 120.3);
  - the walls' highlight alone tripled: 125.8.
  A broader or stronger white on the walls adds the blue Word has but overshoots red and green. Word's lit wall differs
  by +2/+6/+12, which reads as less diffuse plus white, or the wall lit by a different normal.
- Open: the walls' shading. Its candidates are a normal smoothed between the wall and the face, or Word's own
  extrusion shading. It wants a round of walls alone: an extruded bar in grey, gold, blue and red, under three cameras,
  on text and on a shape.

### 13.7 The fifth round staged: cr083-phase6e, the walls

Jason: "yes, build and stage it". `build_3d.py <staging> cr083-phase6e` (`probes-3d-e.tsv`): 2 files, 33 probes, all
valid (`check_wordart.py`). docx4j renders each, a page a probe. Round four rebuilds identically. Staged 2026-11-15
under `bridge/staging/cr083-phase6e`, the hashes checked. Every probe has 12 pt of depth and no bevel, so only the
face and the walls show.

- **wa86, text** ("I" in 72 pt bold), 19 probes:
  - fills grey 808080, gold FFC000, blue 0070C0 and red C00000, under isometricLeftDown, obliqueTopLeft and
    isometricOffAxis1Right (warmMatte);
  - grey and gold matte, under the first two (no highlight: the diffuse part alone);
  - gold with a grey and a blue extrusionClr under isometricLeftDown;
  - white.
- **wa87, a shape** (the text box itself, 72 by 72 pt, filled, its own `a:sp3d` extrusionH 12 pt, no line, its text a
  space), 14 probes: the same fills and cameras; grey and gold matte under isometricLeftDown.

Read them by surface: each wall's colour in Word and docx4j, text against shape, warmMatte against matte, and the
fills against each other.

## 14. The walls' round read: cr083-phase6e (2026-11-15)

The round ran on the VM on 15 November, 14:17 to 14:18 (bridge 22479f7; to-vm 305 and 306), on Jason's go. It had 2
jobs and the controls `cr083v-mu-control-a` and `-b`, all opened silently, with no dialogs, problems or kills: 33 pages.
Word's save changed none of the 3-D. It kept the white "I"'s `w14:textFill` and wrote no `w:color` for it (the
portfolio's comparison). docx4j's side is 07c9aaf3f.

### 14.1 What it shows

Fitted colour /255 at 07c9aaf3f:

| Camera | text ("I", wa86) | shape (wa87) |
|---|---|---|
| isometricLeftDown | 1.8 to 4.3 | 0.8 to 1.6 |
| obliqueTopLeft | 8.3 to 9.6 | 4.2 to 5.7 |
| isometricOffAxis1Right | 7.2 to 8.2 | 1.5 to 1.7 |

Each wall's colour is the same on text and on a shape. The shapes' numbers are lower only because a box's walls are
less of its picture. So **this is CR-081's shading of an extrusion's walls under these cameras, not text's**. On gold,
as diffuse plus white:
- obliqueTopLeft's lit wall: Word's 188/148/36, docx4j's 156/116/4. The diffuse is the same, 152 of red; the white is
  36 against 4.
- isometricOffAxis1Right's: Word's 204/164/52, docx4j's 180/148/28. The diffuse is the same; the white is 52 against 28.
- isometricLeftDown's lit wall: within 8, no highlight in either.

Section 13.6's gap on wa72-12 and wa73-05 (isometricLeftDown, a bevel and 4.5 pt of depth: Word's white 19 against 7)
isn't the walls'. Under isometricLeftDown the bare walls match within 8, with no highlight in either. It is more likely
the bevel's steep outer slopes, which that breakdown classed with the walls (open).

### 14.2 An oblique camera's view, built

`Scene3D.Camera` takes an oblique preset as a shear of the depth along (obliqueX, obliqueY), the drawing unturned. Its
lighting looked from (0, 0, 1), from which a wall (n.z = 0) can catch no highlight. The projection's rays run along
(obliqueX, obliqueY, 1): **the viewer is there**, above and to the left for obliqueTopLeft. `Scene3D.lighting` now gives
an oblique camera that view, and `shade` takes the highlight (Phong's reflection, Blinn's half vector) and the facing
(the edge and rim terms, a translucent side's inside) from it. The turned and front cameras keep (0, 0, 1).

Results, fitted colour /255:
- wa86-05 to -08: 8.4, 8.3, 9.5, 9.6 to 3.0, 4.0, 4.1, 4.3;
- wa87-05 to -08: 4.7, 4.2, 5.7, 5.7 to 0.5, 0.9, 1.2, 1.2;
- wa72-11 (obliqueTopLeft, 12 pt of depth): 10.3 to 6.0.

Nothing else moved by 0.3 in any round. Its wall is now 172/132/20 against Word's 188/148/36. A view sheared twice as
far matches that wall exactly, but moves the face and costs more than it gains (the shapes 0.5 to 1.2 become 3.4 to 4.8).
The projection's own direction is kept. `Scene3DTest`'s shading (357 probes) is unchanged at 1.93/255; none of its
probes is oblique.

### 14.3 Tried, not kept: the walls' highlight doubled

Under isometricOffAxis1Right, Word's walls' white is about twice docx4j's. CR-081 phase 5b found a coloured shape's
walls "12/255 brighter" under this camera. Doubling the walls' highlight alone (the sides, and a glyph's walls between
its contour's rings), with section 14.2:
- the walls' round: text 95.9 to 50.1 summed, shapes 33.5 to 12.7;
- but worse elsewhere: wa81-04 (isometricRightUp) 6.5 to 8.6, wa81-05 (isometricTopUp) 8.1 to 9.0, wa72-10
  (perspectiveRelaxed) 9.7 to 10.9.

It fits one camera, not a rule, and isn't kept. The walls' highlight under turned cameras stays open: perhaps the
walls' highlight model (the four cameras would fit it), perhaps the cameras' view.

### 14.4 Tests and gate

chart-render 148, export-fo-tests' effect classes 19, all pass. By `tally_3d.py`: round one 46 of 85 within 9/255
(45), round five 33 of 33 (31); rounds two to four unchanged. **Gate b505** (these bins on fork r89) against b496: **0
movers**, events equal.

## 15. Phase 6 closed (2026-11-15)

Jason: "i guess we can close phase 6 without formally deciding D25-D30!". Closed at 34629cfd7. D25 to D30 stay as
proposed in the CR, built as written.

### 15.1 Where it stands

Five Word rounds, 294 probes: cr083-phase6 (92), -6b (55), -6c (75), -6d (39) and -6e (33). Within 9/255 of Word's
colour, each glyph fitted to its place, by `tally_3d.py`, at 34629cfd7:

| Round | paired | within 9/255 | translucent (by alpha) | unpaired (flat pages, D30) |
|---|---|---|---|---|
| cr083-phase6 | 85 | 46 | 2 | 9 |
| cr083-phase6b | 42 | 36 | 9 | 8 |
| cr083-phase6c | 55 | 49 | 6 | 13 |
| cr083-phase6d | 39 | 30 | 0 | 0 |
| cr083-phase6e | 33 | 33 | 0 | 0 |

Placement is within 0.62 pt, but for the layout cases section 8.1 names. Gates b497 to b505: 0 movers. The four corpora
have no 3-D WordArt; the six documents with Word's "no 3-D" form keep their text (D30).

### 15.2 For phase 7's gap report

| Item | Where | Error /255 |
|---|---|---|
| The walls' highlight under turned cameras: isometricOffAxis1Right's about twice docx4j's; doubling it worsens other cameras | §14.3; wa86-09 to -12 | 7 to 8 |
| White on a bevel's steep outer slopes under isometricLeftDown | §13.6, §14.1; wa72-12, wa73-05 | about 10 |
| A wide contour over a bevel covering the face | wa81-08, wa83-19, -21, wa77-05 | 8 to 19 |
| Powder and flat materials on text | wa85-01, -02, -06, wa82-06 | 26 to 43 |
| The presets' shading tables on glyphs (convex, slope, softRound, hardEdge) | §8.4 | 9 to 11 |
| Small text (11 to 14 pt bevels) | §8.4 | 7 to 10 |
| Follow Path and warps under a camera | wa72-15 | about 11 |
| A shape's own 3-D carrying its text | wa73-18 | unmeasured |
| Decorations (underline, highlight) under the body's scene | reported, `render.wordart.decoration` | unmeasured |
| VML `o:extrusion`, drawn flat (D28) | reported, `render.wordart.flat_3d` | |
| Runs of different alphas in one picture | wa78-07, drawn opaque | 10 |
| A transparent fill's colour under a camera | wa78-02, -03 | 14 to 16 |
| The face lit with no material, turned lat 30 | wa84-01 | 5.3 |
| The corner bands on side walls, and the fill's recess, measured directly (fitted now) | §13.4 | |
