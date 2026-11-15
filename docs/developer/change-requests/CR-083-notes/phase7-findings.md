# CR-083 phase 7: the gap report

Phase 7 (D9) renders every WordArt in the probes and a load-survey sample, and lists each one not drawn as Word draws
it with its reason. Gate: none undrawn among the probes; the rest listed with their counts. Jason, 2026-11-15:
"commence phase 7".

This note covers the method (section 1), the gate (section 2), the gaps docx4j reports (section 3), what is drawn
otherwise than Word draws it (section 4), what was found on the way (section 5) and the load-survey sample (section 6).
Section 7 lists what needed Jason's word, and section 8 what was built on it. All of it was measured at 42ab6bfec on the FOP fork's r89.

## 1. Method

- **What was rendered**: every CR-083 round's own probe files, 93 of them:
  - phase 0 (cr083-phase0, -styles), the Follow Path rounds (fp10 to fp20, wp10 to wp80), phase 3's (we10 to we23,
    wb70), phase 4's (wv40 to wv51), phase 5's (wb80 to wb84), and phase 6's (wa70 to wa87, wb90, wb91);
  - Jason's two hand documents (wa00, wg00) and Word's own 40 shapetypes (wv40);
  - in all, 2,047 pages and 1,855 drawings: 1,474 DrawingML, 374 VML WordArt and 7 VML groups.

  Each was rendered through the fidelity harness's `render` (the FO route to PDF, the probes' Aptos files) and through
  the HTML export. The docx rendered is the one Word was given, not Word's re-save.
- **Each drawing's codes**: the log line a gap writes (`FOShapes`, D9) says nothing of where the drawing is, so a
  scratch driver, `WordArtGaps`, draws each WordArt as `FOShapes.wordArt` and `vmlWordArt` do and writes a line a
  drawing: its part, its page, its kind, its features (warp, camera, effects, 3-D, VML type, watermark, extrusion),
  whether it was drawn, and its codes. Its counts agree with the render's log, file by file (each drawing is logged
  twice there, once for the FO and once for the PDF).
- **Against Word, two ways**:
  - every page by its ink, as a coarse check that whatever Word draws, docx4j draws too (`inkcmp.py`). Both PDFs are
    rasterised at 36 dpi; ink is a pixel more than 24 off white in any channel; a page is flagged where under half of
    either side's ink lies within 2 px of the other's;
  - each round's own gate, run again at HEAD, so that a later phase's change to an earlier phase's drawing would show:
    - `gate_wordart.py` (phase 0);
    - `cmpall.py` and `cmp40.py` (phase 4; scratch, archived);
    - `read_followpath.py` and `check_followpath.py`;
    - `read_phase3.py` and `gate_effects.py`;
    - `read_body.py`, its drawing counts page by page (phase 5);
    - `gate_3d.py --align --all` and `tally_3d.py`.

## 2. The gate: none undrawn among the probes

**Met.** On no page does Word draw a WordArt that docx4j leaves undrawn. Of the 2,047 pages, `inkcmp.py` flags 64, none
of them for that:

| Pages | Flagged because | WordArt? |
|---|---|---|
| wg00, all 36 | Word printed Jason's hand document with its markup pane, the page scaled into two thirds of the sheet | no: the page isn't comparable at this scale. Its 15 styles are the generated wg10 to wg12 and wg20, which pass |
| wb82, 21; wb81-20; wb84-12, -16 | the labels: Word sets them in Aptos 12, docx4j in Times New Roman 10 (wb82) or Aptos 11, which moves the probe down the page | no: section 5.3 |
| wv43-05, -11, -12 | Word draws the shape's path, not the text; docx4j draws the text | yes, the other way round: docx4j draws WordArt where Word draws none (section 5.1) |
| wv46-20 | Word leaves out the picture in a VML group beside the WordArt; docx4j draws it | no: section 5.4 |

Every drawing docx4j treats as WordArt is drawn (1,442 DrawingML, 324 VML), except for these:
- 50 VML text paths drawn empty, as Word draws them empty:
  - wv20's 41 shapetypes that carry only their `o:spt`;
  - wv43's paths with no segments, or with `qb`;
  - wv49's four;
- 21 DrawingML text boxes left as text, as D12, D25 and D30 have them:
  - wa87's 14 shapes with their own 3-D, whose text is reported `render.effect.3d_text` through the shape route;
  - wa73-12, one run of the runs' bevel over two lines with no body scene, drawn from the front by the painter;
  - wa80-15 and -16, a flipped box's runs with no body scene;
  - we13-03 to -05, a glow in a fixed text box, its text through the painter;
  - wb82-11, a text box in body text.

## 3. What docx4j reports

**PDF** (D9: a code a drawing, logged): nine drawings of the 1,855.

| Code | Drawings | Where | What |
|---|---|---|---|
| `render.effect.shape_text` | 4 | we18 | a shape's own `a:effectLst` cast by its text (phase 3, open) |
| `render.effect.3d_text` | 1 (and wa87's 14 shapes, through the shape route) | wa73-18 | a 3-D shape's text drawn flat (phase 6, open) |
| `render.wordart.fill` | 1 | wv45-17 | a tile picture fill, drawn in its colour |
| `render.wordart.outline` | 1 | wv45-26 | a compound line, drawn single |
| `render.wordart.shadow` | 1 | wv45-34 | a perspective shadow |
| `render.wordart.flat_3d` | 1 | wv45-38 | `o:extrusion`, drawn flat (D28) |
| `render.wordart.font` | 1 | wv44-39 | a face with no file, drawn in AWT's fallback |
| `render.shape.vml` | 1 | wv46-22 | a turned VML group, drawn unturned (D18) |

No body run reported a gap in PDF: the painter drew each.

**HTML** (D8, D23, D27): the WordArt as in PDF. Body runs, 93 reports by reason (`render.wordart.body_effect`, each logged
at debug once it has been reported once):

| What CSS doesn't carry | Reports |
|---|---|
| 3-D on body text, drawn flat (D27) | 46 |
| a reflection, not drawn | 32 |
| a dashed text outline, drawn solid | 4 |
| an inner shadow, not drawn | 3 |
| a scaled or skewed shadow, drawn as its plain offset | 2 |
| a path gradient other than a circle, as a radial gradient | 2 |
| a gradient or pattern text outline, not drawn | 2 |
| a compound text outline, drawn as a single line | 2 |

## 4. Drawn, but not as Word draws it

Each round's gate at HEAD against the number its phase recorded. Every number stayed, moved by one probe, or improved
(we13). No later phase undid an earlier one's drawing; phase 0's multi-line Follow Path is the Follow Path remake's own
trade (section 4.1).

| Round | Measure | Recorded | At HEAD |
|---|---|---|---|
| phase 0 (cr083-phase0, -styles; 502 probes but wb50's) | `gate_wordart.py`, the largest outline distance | 219 of 365 within 0.5 pt (2026-11-12, before the Follow Path remake) | 233 of those 365; all 419 with paths: 261 within 0.5, 328 within 1, median 0.32 |
| Follow Path (fp10 to wp80, 426 probes) | each glyph's place | median 1.11 pt | median 1.11 pt; within 1 pt 196, 2 pt 266, 5 pt 363 |
| effects (cr083-phase3, -3b, -3c; wa30, wa31) | `gate_effects.py`, file by file | phase 3's own run (2026-11-13) | the same in every file but we13, better (section 4.2) |
| VML (cr083-phase4, 263) | `cmpall.py`, the filled paths' box | 228 within 0.7 pt | 229 within 0.7 pt; 11 at 0.7 to 3; 6 past 3; 16 blank in both |
| VML settling (cr083-phase4b, 17) | the same | 12 within 0.7 | 12 within 0.7, 1 at 0.8 |
| VML margin (wv51, 23) | the same | within 0.94 and 1.93 | 12 within 0.7, 11 at 0.7 to 3 (the header pitch, section 5.3) |
| Word's 40 shapetypes (wv40) | `cmp40.py`, ink box | 39 within 0.7, all within 1.7 | 39 within 0.7, all within 1.5 |
| body (cr083-phase5, -5b; wb50, wb60, wg20) | drawing counts a page | phase 5 §7.2's list | phase 5's list, plus Word's empty pictures and table borders drawn as fills (section 4.4) |
| 3-D (rounds one to five) | within 9/255, `tally_3d.py` | 46/85, 36/42, 49/55, 30/39, 33/33 | the same |
| 3-D (phase 0's wa60, wb60) | the same | | 9/10, 4/10 |

### 4.1 Warps and Follow Path (phases 1 and 2)

The phase 1-2 session's own run of `gate_wordart.py` (12 November, before the Follow Path remake) against HEAD's, on the
365 probes both have with paths: 219 within 0.5 pt then, 233 now. 77 probes moved by more than 0.25 pt, all of them
Follow Path:
- one line: much better (wa20-29 9.60 to 0.95; wg11's styles in Word's form 6.4 to 7.2 down to 0.65 to 0.90);
- two and three lines: worse (wa11-13 4.44 to 9.05, wa16-13 1.50 to 4.93, wa14-08 2.56 to 6.09, wa13-03 5.44 to 8.33).

To tell the remake's own change from a later phase's, wa11, wa13, wa14, wa16, wa21 and wa31 were rendered again at
9864a4d6f (phases 1 and 2 reviewed, the day of the remake). All 152 probes measure the same as at HEAD, none moving by
0.1 pt. So the multi-line Follow Path pages are as the remake left them, and nothing since has moved a warp:
- phase 3's line gap above the ascent;
- phase 4's VML branches in `WordArtWarps`;
- phase 6's flip rule.

What stays off, all phase 1 and 2's open items:
- textButtonPour's further lines (wa16-06, wa14-02, wa11-06: 39 pt; wa13-06 26);
- textButton adjusted on two lines (wa13-05, 23);
- multi-line Follow Path (above);
- the presets phase 0 left unexplained (textCirclePour 8 to 9, textRingInside 7.3, textRingOutside 6.1 to 6.4).

By file:
- every warp file has its median within 0.43 pt;
- wg10 and wg12 (the gallery styles flat and as a wave) are all within 0.27 pt;
- wg11 (the styles as Follow Path) has median 0.72.

The text-only and body pages past 3 pt (wg20, wb60) are body text set lower by the labels' default face (section
5.3), not their effects. wb50's gate was stopped after 40 minutes; its pages are compared by drawing counts in section
4.4.

- Follow Path: places median 1.11 pt as recorded. Worst by file: wp10 (the text's length) median 6.02, wp50 (several lines)
  4.04: phase 2's open items (Word measures about 0.06 em outside the path on 141 probes, no trigger found; lines of
  unequal sizes; a circle adjusted short, wp30-41 74.7 pt).

### 4.2 Effects (phase 3)

`gate_effects.py` at HEAD equals phase 3's own run file for file, but for we13 (a glow in a fixed text box, D12):
its three fixed boxes now go through phase 5's painter, so their pictures are counted alike (14 of 14, from 11) and
the text origin is within 0.16 pt (from 3.61). Box heights within 0.08 pt but for we20-03 (0.63) and we21's 144 pt
pages. Phase 3's open items, unchanged:
- Follow Path's per-glyph pictures paired in order (wa31-04 to -06; wa31-06 one picture fewer, as phase 3 found);
- we21-03 and -04, at 144 pt, where Word breaks "WordArt" over two lines and docx4j doesn't;
- we14 (units) worst 6.24 pt;
- we20-03 (a sharp reflection, 12 pt, dist 16 pt), 5% bounds 4.47 pt;
- the shape's own effects cast by its text (`render.effect.shape_text`).

### 4.3 VML (phases 4 and 4b)

Phase 4's list, unchanged:

| Probe | Off by | What |
|---|---|---|
| wv41-11 | 6.6 pt | Circle on two lines |
| wv42-26 | 4.9 | o:spt 156's second adj |
| wv42-20 | 1.6 | o:spt 151's second adj |
| wv45-38 | 12.7 | `o:extrusion`, drawn flat (reported) |
| wv45-26 | 3.1 | a compound line drawn single (reported) |
| wv45-17 | Word blank | a tile picture fill, drawn in its colour (reported) |
| wv46-22 | 34.6 | a turned group, drawn unturned (reported) |
| wv46-18 | 96.4 | a table cell: the measure takes in the cell's borders; 0.9 without them |
| wv46-01, -04, -05, wv42-03, -09, -12, -17, wv43-26, wv44-53, wv49-11, wv41-36 | 0.8 to 1.5 | placement and adjustments |

Also listed by phase 4: a radial gradient's rings drawn as circles where Word's are rectangles.

New (section 5.1): wv43-05, -11 and -12.

### 4.4 Body text (phase 5)

Drawing counts page by page match phase 5 §7.2's list, and add nothing new:
- wb80-15: Word merges two identical runs on save;
- wb80-24, -25: a path gradient other than a circle;
- wb82-24, -25: the colour emoji;
- wb82-26: a simulated bold's thickening;
- wb82-02: docx4j keeps the text Word drops;
- wb82-30, -31: the number;
- wg20-05, -10: now phase 6's 3-D.

Beside them, three differences that change nothing on the page:
- Word writes an empty picture for a mark with a glow (wb81-23, -24, wb84);
- Word draws a table's borders as filled paths (wb81-25);
- Word clips wb80-12's gradient in two pieces under one frame.

Throughout, docx4j keeps a run's text as invisible text where Word draws its glyphs with no text: the known departure
of D3 and D20, so that the text stays searchable.

**New** (section 5.2): a body run whose solid fill has transparency leaves the rest of its page's text at its alpha
(wb50-02, wb91-02).

### 4.5 3-D (phase 6)

Phase 6's list (phase 6 findings section 15.2), unchanged, the tallies equal to the closing ones.

## 5. Found on the way

### 5.1 VML text paths that Word draws as shapes (wv43-05, -11, -12)

Word draws no text on these three pages. It strokes the shape's own path: 136's two lines, or wv43-05's slanted line
and baseline, with a white fill. docx4j draws the text, warped to the box.
- wv43-11: the shape's `v:textpath` says `on="f"`;
- wv43-12: its shapetype's `v:path` says `textpathok="f"`;
- wv43-05: no shapetype, the path on the shape (Word's save of phase 0's wv20-42).

Phase 4's findings (section 7, "`on` and `textpathok` don't stop it") read these pages the other way. Its measure,
`cmpall.py`, compares the box around all the filled paths. Word's white-filled shape and docx4j's glyphs span the same
box, so the pages passed within 0.7 pt. This is CR-081's lesson again: the PDF reader must model what is drawn. The
ink check catches it. The rule wants a decision: section 7.

### 5.2 A body run's transparent fill fades the rest of the page's text (wb50-02, wb91-02)

On wb50-02, docx4j draws the line's plain words at 60% where Word draws them black: the darkest pixel is 101 against
Word's 0. The run's fill (red at `w14:alpha` 40%) reaches the FO as the colour `#C00000` with its alpha (phase 5 step
1, `TextFill`). FOP then:
- sets the alpha's `ExtGState` (`/GS1 gs`) outside the text object for the run's invisible text;
- never sets it back for the opaque text that follows.

Every later text on the page draws at the run's alpha. The painter draws the run itself correctly, as paths. Found by
`read_body.py`'s text alphas; the drawing counts phase 5 compared don't see it. None of the four fidelity corpora has a
body run with a transparent solid fill. The load survey will count them (sample stratum S3). The fix needs a decision:
section 7.

### 5.3 Word's run defaults with no styles part, or no `w:docDefaults`

The probes' labels carry no font or size of their own:
- in a package with no styles part (the wa, wv and wb files), Word sets them in Aptos 12 and docx4j in Aptos 11;
- in wb82, whose styles part has styles but no `w:docDefaults`, Word sets them in Aptos 12 and docx4j in Times New
  Roman 10.

So Word's defaults for these cases are not the standard's (Times New Roman 10), and not what docx4j assumes. This is
likely phase 4b's left-over "header and footer line pitch in a package without a styles part (0.48 pt a line)". It is
not CR-083's: section 7. Measured by the Word round word-defaults (section 9) on 2026-11-15:
- where nothing states the defaults (no styles part, no `w:docDefaults`, or none of its `rPrDefault` and `pPrDefault`),
  Word uses its own: the theme's minor font, 12 pt, after 8 pt, 1.16 lines;
- where `rPrDefault` and `pPrDefault` are present but empty, it uses the standard's.

The register's cause word-defaults-without-docdefaults has the numbers and a proposed fix.

### 5.4 A VML group's picture that Word leaves out (wv46-20)

The group holds a picture (left) and a WordArt (right). Word draws only the WordArt; docx4j draws both. Not WordArt;
the cause is unread (the picture's reference, or Word's rule for a `v:image` in a group).

### 5.6 VML WordArt whose shapetype the package never defines (the sample)

- 280 VML text paths in 25 of the sample's documents point at `#_x0000_t136` with no `v:shapetype` anywhere in the
  package.
- Their shapes carry only `fillcolor`, `stroked`, `style` and `type`, and hold `o:extrusion`, `v:textpath` and
  `w10:wrap`: no id, no `o:spt`, no path.
- 15 of the 25 documents say "Microsoft Office Word" and 8 "Microsoft Office Outlook" in their `app.xml`, which
  suggests VML WordArt carried in from HTML (an email) with its shapetype left behind.
- docx4j finds no path, and draws them empty.
- Phase 4 measured a type that doesn't resolve (wv43-06, `#_x0000_t9099`: Word draws nothing) and a shapetype only in
  a header (wv43-09: nothing). It didn't measure Word's own id `_x0000_t136` with no definition. Word may know it as its
  built-in 136 (phase 4 has Word's 40 definitions, `shapetypes-word.xml`).
- Unmeasured. A one-page Word probe settles it (section 7).

### 5.7 The sample's conversion failures (not CR-083's)

22 of the 1,330 documents fail in the FO route, none with WordArt code in the stack:
- four with an empty `fo:block-container`, which FOP refuses:
  - two from VML text boxes left with no content (0473cc8d00 has 249 of them);
  - two with an empty `writing-mode` container in the flow;
- two with a cell spanning more rows than its table;
- one with a footnote in an inline;
- the rest FOP layout exceptions: an NPE in `getChangedKnuthElements`, "factor < 0", "Don't know how to restart", an
  image stream that can't be reset.

These are the load survey's business, not this CR's: listed for Jason.

### 5.5 Word's PDF of the hand document (wg00)

Word printed the markup pane (the page scaled to fit beside it). That is how the bridge's Word VM printed this
document; no other probe file has markup.

## 6. The load-survey sample

Asked of the portfolio on 2026-11-15, with the registry change CR-083.7 `in_progress` (portfolio 6349c4f). The
portfolio is drawing it from the 94 shards already home (about 1.19 million documents), with its owed kit's walker (what
Word reads: main, headers, footers, notes; the first understood `mc:Choice`, else the Fallback), seed 20261115, strata
drawn in order, each without replacement. It is written to `~/fidelity-cc/owed/2026-11-15-cr083-phase7/` (the TSV,
`summary.json` with the pools' sizes, and the scan script). The sample:
- what: sha256s of documents with WordArt, from the corpus copy home (94 of 256 shards so far, which are an unbiased
  sample, being hash prefixes), by CR-083's owed-query definitions;
- strata, a document in the first it falls in:
  - S1: each warp preset, up to 30 a preset;
  - S2 and S3: w14 run effects inside text boxes and outside, 200 each, S3 with up to 50 transparent solid fills
    (section 5.2);
  - S4: 3-D, 100;
  - S5: VML WordArt, 200;
  - S6: watermarks, 100;
  - S7: `o:extrusion`, up to 100;
- at most about 1,500.

**What the scan found** (the portfolio's `summary.json`). Scope: 1,190,081 kept documents, shards 00 to 5d (94 of 256),
scanned 15 November 2026; not a corpus-wide figure. 24,504 documents have at least one feature; 1,738 couldn't be
read. Eligible before any draw:
- a warp other than `textNoShape`: 2,253 documents over 34 presets: textPlain 1,555, textSlantUp 220, textArchUp 181,
  textCanUp 93, textCanDown 69, textDeflate 46, textCircle 36, textButton 34, textWave1 30, the rest under 30;
- a w14 run effect inside a text box 6,552, outside 9,269;
- a solid `w14:textFill` with a `w14:alpha` outside text boxes: 130, the population of D32;
- `w14:props3d` or `w14:scene3d` 1,352;
- VML WordArt not a watermark 2,799; watermarks 6,739;
- a text path with `o:extrusion` 242 (99 with `on="t"`).

**Drawn**: 1,330 documents. S1 430 over the 34 presets (all of each preset under 30); S2 200; S3-alpha 50 and S3 150;
S4 100; S5 200; S6 100; S7 100. 118 documents with an extrusion: 18 in S5, 100 in S7.

**Run**: docx4j runs `WordArtGaps` (with `-Dp7.notext`: no document text written) and `PdfGaps` (the FO route to a PDF
thrown away) over it in place, at 42ab6bfec on fork r89, the corpus gate's font set (`vm-common`). Only counts and
sha256s are kept. The drawing pass took 71 s, the PDF pass 328 s (four JVMs each).

### 6.1 What docx4j drew

9,938 drawings in 1,189 of the documents. The other 141 have their WordArt in body runs (S2 to S4), which the PDF pass
covers. Three documents couldn't be loaded.

| Kind | Result | Drawings |
|---|---|---|
| DrawingML WordArt | drawn | 1,061 |
| DrawingML text box, not WordArt | left as text | 2,830 |
| DrawingML shape, no text | (a shape) | 1,582 |
| DrawingML group | through the group route (not the driver's) | 416 |
| VML WordArt | drawn | 2,316 |
| VML WordArt | drawn empty | 287 |
| VML group | through the group route | 1,444 |

- **Warps drawn**: 32 presets, from textPlain 247, textNoShape 234 (Word's own form), textSlantUp 67 and textArchUp 52
  down to one each. Every preset in the sample drew.
- **Warped text boxes left as text**: 31. Thirty of them hold no visible text, where Word draws nothing either. One
  holds a drawing and is reported (`render.wordart.content`).
- **VML drawn empty**: 287.
  - 280 of them, in 25 documents (19 in S7), point at `#_x0000_t136` with no shapetype anywhere in the package (section
    5.6).
  - The other 7 have no path, as phase 4's rule has it.
- **D31 on the sample**: of the 2,316 drawn VML WordArt, 2,315 have `textpathok` and `on` both true. D31 would stop
  drawing one, in one document.

### 6.2 What docx4j reports

| Code | Drawings (driver) | Documents (PDF pass) | What |
|---|---|---|---|
| `render.wordart.font` | 335 | 180 | a face with no file (section 6.3) |
| `render.wordart.flat_3d` | 56 | 45 | 55 VML `o:extrusion` drawn flat (D28); one DrawingML 3-D picture past its limit, and 11 body runs past the conversion's budget (D29) |
| `render.wordart.shadow` | 23 | 14 | a VML perspective shadow, not drawn as Word draws it |
| `render.wordart.fill` | 13 | 11 | a VML picture fill (tile, pattern, frame), drawn in its colour |
| `render.effect.shape_text` | 8 | 19 | a shape's own effects cast by its text |
| `render.wordart.decoration` | 7 | 7 | an underline or highlight on warped text |
| `render.wordart.content` | 1 | 4 | WordArt holding a drawing, left as text |
| `render.effect.3d_text` | 2 | 4 | a 3-D shape's text drawn flat |
| `render.shape.vml` | | 24 | a turned VML group, or a group's other shapes (D18) |
| `render.wordart.body_effect` | | 37 lines | a body run's face with no glyphs 27; over its budget 5 and 5 (D29) |

412 of the 9,938 drawings carry a code (230 documents). In the PDF pass, 1,308 of 1,330 documents converted. None
timed out (median 268 ms, p90 1.3 s, worst 61 s). The 22 that failed have no WordArt code in their stacks: section 5.7.

### 6.3 The faces with no file

`render.wordart.font` is the commonest code. The faces it names (per drawing):
- Impact 125, Gill Sans MT 20, Monotype Corsiva 8, Ink Free 6, Juice ITC 5;
- Office's decorative faces after them: Bodoni MT Black, Wide Latin, Copperplate Gothic Bold, Algerian, Broadway and
  others, one to four each.

Impact is the face of Word 2003's WordArt gallery, and neither this machine nor the corpus gate's font set has it. The
code is right: a deployment with these faces installed draws them. A substitute through the mapper (the family FOP uses
for the body) would be better than AWT's logical font. Not proposed here.

## 7. For Jason

Proposed, as recommendations. Jason, 2026-11-15: "D31 and D32 as recommended. Do the probe." Both built the same
day (section 8); the probe staged as cr083-phase7.

- **D31. A VML text path is WordArt only where its merged `v:path/@textpathok` and `v:textpath/@on` are both true**
  (section 5.1). VML's defaults for both are false, and Word keeps to them: of the 374 VML WordArt drawings in the probes,
  Word draws text on exactly those where both come out true after the shapetype merge. The 321 docx4j draws as Word
  does all have both true. wv43-05 (`textpathok` absent), -11 (`on="f"`) and -12 (`textpathok="f"`) are the three
  where one isn't, and Word draws no text on them. Recommendation: `VmlShapes.Resolved.isTextPath` asks for both, so
  such a shape isn't WordArt. docx4j doesn't draw a plain VML shape, so those three pages lose their text and draw
  nothing, where Word strokes the shape's path. Phase 4's findings §7 to be corrected. The gate: cmpall at 229 or
  better, wv43-05, -11 and -12 blank in docx4j's PDF.
- **D32. A body run's transparency stays off the FO's text colour** (section 5.2). Recommendation, two parts:
  - docx4j writes a body run's `w14:textFill` colour into the FO without its alpha wherever the renderer has
    `text-effects`, since the painter draws the run as paths (D2) and its text is invisible there;
  - the fork sets the text's graphics state back for opaque text (an Enterprise CR-001 §6.6 item, with the fork's
    session; upstream FOP likely has the same defect, to confirm).

  Without the painter (stock FOP), the alpha would still reach FOP and leak. So the first part would better drop it
  there too and report the run (`render.wordart.body_effect`: drawn opaque), a transparent run drawn opaque being far
  less wrong than a page of faded text. The gate: wb50-02 and wb91-02's plain text at alpha 1; a fidelity gate.
- **Word's defaults with no styles part or no `w:docDefaults`** (section 5.3): not CR-083's. Recommendation: an entry
  in the Enterprise fidelity register (a cause), and a small probe round when that work resumes. It would measure,
  with no styles part and with one that lacks `w:docDefaults`: the face, size, spacing after, and line rule Word uses.
- **wv46-20** (section 5.4): left for CR-080's VML work; one probe, unread.
- **A probe for `#_x0000_t136` with no shapetype** (section 5.6): one page through the bridge, with three cases:
  - the sample's form (`type`, `fillcolor`, `stroked`, `style`; `v:textpath` and `w10:wrap`; no `o:extrusion`);
  - the same with `o:extrusion on="t"`;
  - `#_x0000_t202` likewise (a text box, as two sample documents).

  If Word draws them as its built-in 136, docx4j would take the definition from Word's own 40 (`shapetypes-word.xml`)
  for an undefined `_x0000_tNNN`: a revision of D6 and D16, which ship no table of Word's definitions. That would apply to the 25 of the 1,330 sampled documents with such
  shapes.
- **The sample's 22 conversion failures** (section 5.7): not CR-083's; for a load-survey triage. The empty VML text-box
  container is the likeliest to be common.
- **Closing phase 7**: the gate is met (section 2), and every probe and sampled drawing not drawn as Word draws it is
  listed with its reason and count (sections 3, 4 and 6). Recommendation: close phase 7 on this report, and do the
  follow-ups as their own phase (7b) before phase 8:
  - D31 and D32, if decided, built and gated;
  - the `_x0000_t136` probe run and its rule applied.

  The sample can be run again (`sample/run.sh` in the archive) once they are in. The whole corpus copy's counts, about
  23 November, are the portfolio's to send if wanted.

## 8. D31 and D32 built (2026-11-15)

Jason: "D31 and D32 as recommended. Do the probe."

- **D31**: `VmlShapes.Resolved.isTextPath` asks for the text path's `on` and its `v:path`'s `textpathok`, each merged
  from the shape and its shapetype, each false by default. Tests (`VmlShapesTest`):
  - `onOffIsNotWordArt` replaces `onOffIsStillWordArt`;
  - `textpathokOffOrAbsentIsNotWordArt` is new;
  - `aTypeThatDoesntResolveHasNoPath` now finds it isn't WordArt.

  Against Word, of the 303 probes of cr083-phase4, -4b and -4b-margin, only wv43-05, -11 and -12 moved: to blank,
  Word drawing only the shape's path. The rest are as section 4.3 has them (226 within 0.7 pt of phase 4's 263, the
  three now counted "ours none").
- **D32**: `TextEffectCss.fo` writes a colour without its alpha, and `TextFill` uses it for a body run's colour (the
  run, and a numbered mark's number). `TextEffectsFo.reportOpaque` reports a transparent fill where the renderer has
  no `text-effects` (`render.wordart.body_effect`, once, then at debug). Tests: `TextEffectPropertiesTest`
  (`aFillsAlphaIsLeftOffItsFoColour`) and `TextFillFoTest`, both routes. Against Word: wb50-02's and wb91-02's plain
  words at alpha 1, from 0.6; the transparent runs themselves are drawn by the painter at their alpha, as before.
- **Tests**: core `VmlShapesTest`, `TextEffectPropertiesTest`; chart-render `VmlWordArtRendererTest`; export-fo
  `TextFillFoTest`, `VmlWordArtFoTest`, `NumberedLabelEffectsFoTest`, `TextEffectsFoTest`. All pass.
- **Gate b506** (fork r89) against b496: 0 movers, events equal. Enterprise register: attempts.md and
  causes/wordart-not-drawn.md.
- **The fork's side of D32**: Enterprise CR-001 §6.6 item 74 (Apache's, since FOP-3091: `PDFColorHandler.writeAlpha`
  writes no state for an opaque colour). Asked of the fork's session: the state written back, and a JIRA drafted for
  Jason.
- **The probe** (section 5.6): round cr083-phase7, `build_vml.py`'s set of that name (`probes-vml-phase7.tsv`). It
  has two files, wv52-undefined (mode 12) and wv53-undefined-mode15, nine probes each:
  - the sample's form, without and with its `o:extrusion` on, and with `o:spt` on the shape;
  - the undefined types 144 and 154, and `_x0000_t9136`;
  - an undefined `_x0000_t202` text box;
  - a control with Word's 136.

  Both pass `check_wordart.py`; docx4j draws pages 1 to 7 empty. Staged 2026-11-15; the portfolio sent it to the VM
  (to-vm 307) with controls cr083w-mu-control-a and -b.

## 9. Phase 7 closed; phase 7b; Word's defaults (2026-11-15)

Jason: "close phase 7 now, with a phase 7b for whatever the probe shows. identify Word's defaults with no styles part,
or no w:docDefaults".

- **Phase 7 closed.** The gap report is sections 2 to 6, and D31 and D32 are built (section 8).
- **Phase 7b** is the round cr083-phase7 and whatever it shows: a VML WordArt pointing at an undefined
  `_x0000_tNNN`. Registry: CR-083.7 done, CR-083.7b in progress, CR-083.8 after both (sent to the portfolio).
- **Word's defaults: the round word-defaults** (`docx4j-layout-fidelity/tools/word_defaults_probes.py`,
  `word-defaults.tsv` beside it). It has 16 one-page files, wdd01 to wdd16, which vary three things:
  - the styles part:
    - none;
    - styles but no `w:docDefaults` (wb82's form);
    - an empty `w:styles`;
    - an empty `w:docDefaults`;
    - an empty `w:rPr` and `w:pPr` in it;
    - a bare Normal style;
    - and controls: Word 365's own defaults stated, and the standard's (Times New Roman 10, single, no spacing);
  - the theme: 2023 (Aptos), 2013 (Calibri), none;
  - the settings: mode 15, mode 12, none (wdd06 is `document.xml` alone).

  Each page has paragraphs with no properties of their own: a short one, one long enough to wrap, one after it, an
  empty one and one after it, a two-cell table, and a Courier New 10 pt reference with no spacing. Word's PDF gives the
  face, size and pitches; Word's re-save gives the `w:docDefaults` and Normal style Word writes for what it assumed.
  All 16 validate part by part against ECMA's transitional schemas. Staged 2026-11-15.
- **docx4j today**, from the same files (corpus font set):
  - no styles part: the theme's minor font at 11 pt (Aptos, shown as its metric clone Akasia; Calibri under the 2013
    theme; Aptos with no theme part, docx4j's own theme);
  - a styles part of any of the other kinds, but the Word 365 control: Times New Roman 10 (Tinos);
  - the Word 365 control: Aptos 12.

## 10. Phase 7b: the round cr083-phase7 read (2026-11-15)

Ran on bridge 22479f7 from 16:58 to 17:00, all silent: wv52 (mode 12), wv53 (mode 15) and the controls
cr083w-mu-control-a and -b. Read by the portfolio (100 dpi renders) and here (`inkcmp.py` against docx4j's render of the
same files at 42ab6bfec with D31).

| Page | The shape | Word | docx4j |
|---|---|---|---|
| 01 | the sample's form: `#_x0000_t136`, no shapetype, `o:extrusion` not on | drawn, pixel for pixel as 09 | nothing |
| 02 | the same with no `o:extrusion` | as 09 | nothing |
| 03 | `o:extrusion on="t"` | 09's face with a 3-D extrusion | nothing (would be flat and reported, D28) |
| 04 | `o:spt="136"` on the shape | as 09 (Word's save drops the `o:spt`) | nothing |
| 05 | `#_x0000_t144` (Follow Path), no shapetype | drawn as 144 | nothing |
| 06 | `#_x0000_t154` (Cascade Up; the staged page says "Wave 1", a mislabel: Wave 1 is 156) | drawn as 154 | nothing |
| 07 | `#_x0000_t9136`, no shapetype | nothing (its save: `o:spt="100"`, `path=""`) | nothing |
| 08 | a `#_x0000_t202` text box, no shapetype | the box, its fill and its text | the box and text, not its fill: docx4j fills no VML text box (CR-080 D6's VML shapes), not this phase's |
| 09 | control: Word's 136 before it | drawn | drawn, as Word |

- Word's save writes a `v:shapetype` for each of 136, 144, 154 and 202 before its first use. 136, 144 and 154 are
  each the same as phase 4a's harvest (`shapetypes-word.xml`), in both modes.
- So Word knows its built-in types by their ids, `_x0000_tNNN`: the rule is D33 (proposed). An id not of that form,
  or naming no type of Word's, draws nothing (07; wv43-06), as phase 4 found.
- Under D33 docx4j would draw the sample's 280, all of type 136. Each carries an `o:extrusion` with no `on`, the
  sample's form, which Word draws flat (page 01).

## 11. D33 decided and built (2026-11-15)

Jason asked: "D33: why wouldn't we ship the 40 harvested WordArt definitions as a resource in the library? Is there a
copyright issue?"
- The answer: D6 and D16's "no table" was a technical conclusion (Word drew from the part's own shapetype, so none was
  needed), not a copyright one; POI's "not ported" was about writing docx4j's code independently.
- The definitions are functional geometry, which Word writes into every document holding legacy WordArt; they have
  been in this repository's notes since phase 4.
- ECMA-376 Part 4 (2nd edition) has the VML vocabulary but not these definitions; it does state `textpathok`'s default
  as false (D31's basis).

Then: "ship the harvested definitions as D33 (a) proposes".

- **Built**:
  - `docx4j-core` resource `org/docx4j/model/shapes/word-wordart-shapetypes.xml`: phase 4a's 40, with a provenance
    comment;
  - `VmlShapes.builtIn`: a shape whose `type` is `#_x0000_tNNN`, NNN one of them, with no `v:shapetype` of that id
    before it in its part, resolves to Word's definition, read once and shared.
  - Another id still resolves to nothing, as Word draws nothing for it (wv52-07, wv43-06). So (b)'s report wasn't
    added: it would report what Word does too.
- **Tests** (`VmlShapesTest`):
  - `anUndefinedBuiltInIdIsWordsOwnType` and `thePartsOwnShapetypeWinsOverTheBuiltIn` are new;
  - `aShapetypeAfterItsShapeDoesntCount` now uses the id cr083-phase4b's wv49-05 used (`_x0000_t9505`, not one of
    Word's). With Word's own id and its shapetype after the shape, D33 gives the built-in; that order is unmeasured.
- **Against Word**:
  - cr083-phase7's pages 01, 02, 04, 05 and 06, in both modes, are within 0.3 pt of Word's (`cmpall.py`; 136's 0.0), as
    the control is;
  - 03, the extrusion on, is 12.7 off, drawn flat as D28 has it (as wv45-38);
  - 07 is blank in both;
  - the phase 4 rounds (303 probes) are unmoved, and Word's 40 shapetypes (`cmp40.py`) are 39 within 0.7, as before.
- **The sample**: the 27 documents with VML WordArt drawn empty now draw all 287, none with a code. They are the 280
  undefined 136 and seven others, five of them header watermarks whose 136 is defined only in another header part.
- **Tests and gate**: the full suites pass (core-tests 2,701, chart-render 148, export-fo-tests 990; D31 to D33
  together). Gate b507 (fork r89) against b496: 0 movers, events equal. Enterprise register: attempts.md and
  causes/wordart-not-drawn.md. Phase 7b's gate is met (the round's probes as Word draws them; the sample's documents
  drawn; a fidelity gate).
