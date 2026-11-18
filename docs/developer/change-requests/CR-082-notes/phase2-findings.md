# CR-082 phase 2: the text (findings)

Begun and built 2026-11-18 on Jason's word ("start CR-082 phase 2"; as phase 1, built by an Opus 5.5 session and
reviewed before the commit by a Claude Fable 5.1 subagent, §7).

## 1. What was built

- **The text of a cached shape** (docx4j-chart-render, `TextBody`, package-private, called from
  `ShapeRenderer.drawDiagram`'s walk): each `dsp:sp`'s `dsp:txBody` laid out and drawn over its shape as text (D3),
  `Drawing.Text`s that the SVG writes as `<text>`, so that the PDF holds searchable text.
  - **The rectangle:** `dsp:txXfrm` is a box in the drawing's frame, the same space as the shape's `xfrm`, not the
    shape's own frame. Gallery-02 p10 (Vertical Action List) puts a shape's text rectangle 320pt from the shape's
    centre, where Word draws the text. The text is turned by the shape's `rot` plus the `txXfrm`'s, about the
    rectangle's own centre (phase 0 §3.3). Without a `txXfrm` it goes in the geometry's text rectangle, turned with
    the shape about the shape's centre (no gallery or survey shape lacks one).
  - **Insets and wrapping:** the `bodyPr` insets (0.1in and 0.05in where unstated). Lines are wrapped at spaces to the
    rectangle less its insets (`wrap="square"`). A space's width is counted only where a word follows it on the
    line. A word wider than a whole line is broken where it reaches the edge. Not wrapped for `wrap="none"`.
  - **Lines (measured, §2):**
    - a line's height is its `lnSpc` percentage of its tallest run's font's ascent plus descent (Aptos: hhea and typo
      1923 + 577 of 2048), or `spcPts`;
    - its baseline is its height less its descent, but never above three quarters of its height; for Aptos the second
      takes over below a spacing of 92%. So a spacing a little under 100% takes its space from above the text, and a
      smaller one from above and below in proportion. The block reaches the last line's descent (round cr082-lnspc,
      §2a);
    - `spcBef` and `spcAft` as a percentage are of the font's single line;
    - there is none before the first paragraph or after the last unless `spcFirstLastPara`.
  - **The block:** anchored top, centre or bottom (`anchor`), or centred across (`anchorCtr`). Each line is aligned
    left, centre or right (`algn`) between its margin (`marL`, plus `indent` on the first line) and the right
    margin. A bulleted line is aligned as one unit, bullet to last text, from the bullet: Hexagon Radial (g05-16)
    centres "• Node Five", and Bubble Picture List (g10-04) right-aligns it, the bullet with the text. Justified and
    distributed lines are set left.
  - **Bullets:** `buChar` and `buAutoNum` (13 schemes; any other numbered as `arabicPeriod`), nearest statement
    winning over `buNone`. The bullet's face, size and colour default to the first run's (`buFont`, `buSzPct`,
    `buSzPts`, `buClr`). The text starts after the bullet or at the margin, whichever is further.
  - **Runs:** the run's `rPr` over the paragraph's `defRPr` over the list style's (level and default), over the
    shape style's `a:fontRef` (its theme face, `+mn-lt` or `+mj-lt`, and its colour; `tx1` where it states none),
    over 18pt. Faces go through `ChartFonts`, the document's own font mapping, as a chart's text does. Kerned from
    `kern`, as chart text is (`TextStyle`).
  - **Autofit:** `normAutofit`'s stored `fontScale` scales the sizes and `lnSpcReduction` lowers the line spacing;
    nothing is worked out again (D3, [MS-OI29500] 2.1.1381). No cache in the gallery, the probes or the survey has
    one (phase 0 §2, §4).
  - **Vertical text:** `vert` and `vert270` (and `eaVert`, as `vert`) turn the text a quarter turn. The other kinds
    are set horizontally and reported (`render.text.vertical`). The survey's caches have none.
- **D11 (a):** text at an angle that isn't a right angle is SVG text turned to that angle, searchable where Word's
  isn't.
- **A diagram with no cache** (D1; `ShapeRenderer.drawDiagramList`, called by `FOShapes.drawDiagram`, so both
  routes): its data model's `node` and `asst` points' text, in the order the parent connections give (`parOf`, by
  `srcOrd`, from the document's point; points no connection reaches after them, at the top level). Each level is
  indented 18pt. The theme's body face and text colour are used, at the largest size from 18pt down to 6pt at which
  the list fits the extent; what still doesn't fit at 6pt is cut off at the extent. Still reported
  (`render.smartart.no_engine`, its message now "its text drawn as a list"). A data model with no text (docx4j's own
  glox SmartArt, sa50 and sa51) keeps its extent empty, as before.
- `ShapeRenderer.drawDiagram` takes the document's `ChartFonts` (null draws the shapes alone, as phase 1's test
  measures them). It is `@since` 17.3.7 and unreleased, so the signature changed in place.

## 2. Against Word

**The unit test** (`DiagramTextTest`, docx4j-chart-render; Aptos, or Akasia, its metric clone from
docx4j-export-fo-fonts-theme2023, a test dependency already):
- The oracle is phase 1's (`shapes/cr082-word-diagrams.jsonl.gz`, regenerated by `export_diagrams.py`), with a new
  `texts` field and round cr082-lnspc's 11 diagrams (sa60) after phase 1's 255. Each page's text lines come from
  Word's PDF (mutool stext), each character's baseline origin from Word's frame. Phase 1's 255 rows are byte-identical
  outside `texts`, and its shapes test takes the 11 new ones too (241 diagrams measured, the farthest 0.100pt).
- Each docx4j text (a line's run of one style, or a bullet) is paired with the Word characters it spells, at its
  start, after phase 1's alignment at the fills:
  - **2,156 texts, 15,714 of Word's characters, every one paired**, but the known departure below;
  - the median 0.17pt, the 90th percentile 0.28, the farthest 0.84pt (g02-13 "Four", a right-aligned word);
  - the tolerance is 1.0pt and the median is bounded at 0.2.
  - What is left is a constant: at angle 0, Word's baseline is 0.12pt below docx4j's at every size (fit 0.0001 ×
    size + 0.115, rms 0.08), and its x is 0.06pt to the right.
  - Word places its frame and its text each on a grid of 1/300 inch (0.24pt). Its line pitches are multiples of 0.24
    (90% Aptos 24pt: 26.40, 26.42, where 0.9 × 1.2207 × 24 = 26.37), and the constant is half a step.
  - With the first rule (the baseline the height less the descent at every spacing) the residual was 0.12 + 0.0044 ×
    size, the median 0.26pt and the 90th percentile 0.41. The size-proportional part was the three-quarter rule.
  - Word's glyphs aren't at the font's advances: Aptos Bold 27pt "longer label", 145.06pt by its advances (Akasia
    Bold's, which equal Aptos Bold 2.0's and 2.01's), is drawn 144.66 wide, its glyphs up to 0.4pt either way.
- The texts' colours are Word's, but in 11 diagrams (63 texts, §4).
- **Text Word draws as outlines** (25 diagrams, phase 0 §3.3, phase 1's set-aside): Word's outlines against docx4j's
  glyphs.
  - Word's glyph fills are those in a turned text's colour within 5pt of docx4j's glyphs, aligned at the other fills.
  - The bounds agree edge by edge within 0.57pt (sa20-02), all 25. Measured by bounds, not by the regions where they
    disagree: Akasia's digit 1 has a foot and Aptos's hasn't, a 3pt region that measures the face, not the place.
- **The known departure:** g11-08, Small Dots Horizontal. Bold 27pt "longer label" sits in a 144.81pt line. Aptos
  Bold's advances make it 145.06pt and wrap it; Word's own advances (above, 144.66) keep it on the line. A 0.25pt
  knife edge, the only line break of 266 diagrams that differs. The test exempts that paragraph's texts only.
- Bubble Picture List (g10-04, two paragraphs at `lnSpc` 15%, the gallery's one diagram under 90%) was a known
  departure until the sweep: Word set its first baseline 5.5pt below the first rule. With the three-quarter rule it
  is within 0.2pt.

## 2a. Line spacing: round cr082-lnspc (2026-11-18)

Jason, after the first build: "do the Word sweep of line spacings from 10% to 100%".

**The probes.** `build_lnspc.py` built sa60-lnspc: Basic Block List from the gallery, 11 diagrams, one a section.
Word lays every diagram out again at open (phase 0 §3.1), so the spacing went where a user's goes, into the data part:
each node paragraph got `a:lnSpc/a:spcPct` of 10, 15, 20, 30, 40, 50, 60, 70, 80, 90 or 100%. There was no cache.
The first node has two paragraphs, the second a label that wraps, the third one word.
- Word 16.0.20326.20318, bridge 958f35f, 2026-11-18 13:41: all silent, 11 pages.
- Word laid each out and saved its cache, which carries the data's spacing.
- Its autofit grew the text as the spacing fell: 60pt at 10% to 30%, 33pt at 100%.

**What it showed.** In each diagram every text was off by one amount, the one-word node and the five-line label
alike. So the line pitch (the spacing's share of ascent plus descent) and the paragraph spacing were right, and only
where the baseline sits in its line was off. With the first rule, Word's text was this much lower than docx4j's:

| lnSpc | 10% | 15% | 20% | 30% | 40% | 50% | 60% | 70% | 80% | 90% | 100% |
|---|---|---|---|---|---|---|---|---|---|---|---|
| size (pt) | 60 | 60 | 60 | 60 | 57 | 48 | 43 | 42 | 40 | 36 | 33 |
| Word lower (pt) | 7.6 | 7.1 | 6.7 | 5.8 | 4.6 | 3.2 | 2.2 | 1.5 | 0.85 | 0.27 | 0.10 |

The diagrams are centred (`anchor="ctr"`), and g10-04's top-anchored text was 5.5pt off at 15% and 24pt, about twice
what the centred table gives for that spacing and size. So the shift is twice as large at the top. That fits:
- a baseline lower in its line by some amount;
- the block's height grown by the same amount at its end (the last line's descent reaching past its height);
- centring then takes half of it back.

Fitted with the half-step grid bias (0.12pt) taken off, the baseline is lower by the descent × (1 - 1.0855 × spacing),
and by nothing at 92% and over. That is the baseline at three quarters of the line's height wherever that is below the
height less the descent: 0.75 × spacing × (ascent + descent) = spacing × 0.9155 em for Aptos, against the fit's
0.9149. Checks:
- top-anchored at 90% (g08-12, Nested Target, 65pt): Word's "Node One" 0.47pt below the first rule. The rule gives
  0.02pt from Word's; spacing × ascent, the first guess, gave 1.36pt;
- g10-04: within 0.2pt;
- the sweep, every spacing: within 0.63pt (median offsets 0.06 to 0.13pt, the grid's half step).

Spacing in points (`spcPts`) and over 100% are not measured, and the rule isn't applied there (the height less the
descent).

**Word's PDFs, page by page** (scratch `cmptext.py`):
- Each job's Word save was converted by docx4j, both routes, fonts vm-common (its Aptos is Akasia, from the font jar).
- Each page's words were paired by text with Word's, nearest first glyph, after the page's median offset:
  - gallery-01 to -12: 3,548 of Word's 3,554 words paired within 0.87pt, the visitor and the XSLT alike. The 6 not
    paired are g11-08's lines (above). Before the three-quarter rule, 3,542, with g10-04's 6 as well;
  - sa19 (15 diagrams Word laid out from scratch), sa30 (a header's), sa50, sa51: all paired, within 0.49pt;
  - sa60 (the line-spacing sweep, §2a): 154 of 154, within 0.51pt;
  - sa20 (the rotation sweep): docx4j makes 42 pages of it where Word makes 24, phase 1's effect-extent paging (phase
    1 findings §5). Where its pages line up, its words are within 0.33pt. Its turned text is text in docx4j's PDF
    ("Rotated 15 degrees") and outlines in Word's (D11).
- **The Enterprise manual, p40** (the register's lead): the diagram's text ("Theme:Master1", "Layout1", "Slide 1"...)
  is drawn where Word draws it. 89 of the page's 90 words are within 0.26pt. Pages 39 to 43 begin as Word's do; the
  manual has 59 pages, as Word's PDF does.

**The fidelity gate**: b547 against b546 (drop r100), after the review's changes and the three-quarter rule. 0 movers,
every event count equal, the four corpora and the probes scored, no timeouts. No corpus document has SmartArt, so
this shows only that nothing else moved.

## 3. The load survey's sample

Phase 1's 413 documents, read in place, both routes, after the review's changes and the three-quarter rule:
- **Converted:** the visitor 400 of 413, the XSLT 406. The 13 and 7 that fail are phase 1's, less one that now
  converts by both routes (0d13dfa6..., failing at phase 1's build, why not looked into). None fails in a diagram.
- **The visitor's events:**
  - `render.smartart.no_engine` 155:
    - 140 diagrams with no cache drawn as their text's list;
    - 10 whose data names a cache the package lacks, drawn as a list;
    - 5 with no text, kept empty;
  - no `render.shape.bad_geometry`;
  - one `render.text.vertical`: a real cache with `vert="wordArtVert"` (stacked letters), set horizontally;
  - `render.effect.shape_text` 12.
- **The XSLT's:** 157 `no_engine` (152 lists, 5 empty), reaching two more before its own failures, as in phase 1.
- The first run of this sample, before the review, logged nothing (the classpath had no SLF4J binding). Its failures
  were these.

## 4. Text colour: where Word's isn't the cache's

In 11 of the 255 diagrams Word draws a text in a colour other than its cache's (63 texts). The cache's `fontRef`
colour is always the quick style's (`quickStyleN.xml`'s `styleLbl`), in every gallery shape. Word's colour follows
no single source:

| Texts (probes) | Label | Colour part `txFillClrLst` | Quick style = cache | Word |
|---|---|---|---|---|
| 343, Basic Block List (g01-02) and others | node1 and others | empty | lt1 | white |
| Basic Pyramid, Inverted Pyramid (g09-07 to -10) | node1 | empty | lt1 | black |
| Numbered Linear Arrow Process (g04-12): its nodes / its numbers | alignNode1 | empty | lt1 | black / white |
| Table List's roof (g02-06), Theme Picture Accent (g10-18), Numbered Dots (g11-05, -06) | dkBgShp, alignImgPlace1 | lt1 | none (tx1) | white |
| Opposing Ideas (g08-14), Reverse List (g08-19) | alignImgPlace1, bgImgPlace1 | lt1 | none (tx1) | black |
| Vertical Chevron List's descendants (g05-07) | alignAcc1 | dk1 | none (tx1) | white |
| 240 + 73, the rest | revTx, trAlignAcc1 and others | tx1, dk1 | none (tx1) | black |

So neither the cache's colour nor the colour part's predicts Word's in all cases: the colour part first, then the
cache, would put right the texts of g02-06, g10-03, -18, -20 and g11-05, -06 and put wrong those of g08-14 and g08-19,
and leave the pyramids, g04-12 and g05-07 as they are. Word's own layout decides it, and
that is phase 4's (the layout engine runs the colour definitions). docx4j draws the cache's. `DiagramTextTest` lists
the 11 diagrams.

A node's text a layout gives two shapes (Vertical Action List's tab and its panel, g02-10) is in the cache twice,
alike, and Word draws it twice. docx4j does the same; the later copy is drawn over the earlier one.

## 5. Not in phase 2

- D4's stale check and its property: phase 6 (the gap report), as phase 1 left it;
- line spacing in points or over 100% (§2a), and the rule's three quarters for faces other than Aptos: measured on
  Aptos alone;
- `dsp:cxnSp`, HTML: phase 3;
- the list's text for a broken package (`render.smartart.broken`): kept empty, as before.

## 6. Tests

- docx4j-chart-render `DiagramTextTest` (2: the text, the turned text's outlines; `-Dcr082.oracle=<file>` reads
  another round's oracle, as export_diagrams.py --out writes it);
- docx4j-chart-render `DiagramTextBodyTest` (8), for paths the gallery doesn't take:
  - runs of one style drawn as one text, and `a:br`;
  - a word wider than its line, and a surrogate pair never split;
  - an own `buAutoNum` under a list style's `buNone`, and a level out of range;
  - `vert` and `vert270`;
  - a list with no document point, and one too long for its extent;
- docx4j-chart-render `DiagramRendererTest`: unchanged but for the new signature (shapes alone);
- docx4j-export-fo-tests `SmartArtFoTest` (10, both routes):
  - a cached shape's text as SVG text, in its box, white;
  - the cached text is text in the PDF;
  - a diagram with no cache shows its data's text as a list (in the connections' order, not the points', a level
    down indented 18pt) and as PDF text;
  - one with no text keeps its extent empty.

## 7. The review

A Claude Fable 5.1 subagent reviewed the first build before the commit (read-only), at Jason's word for CR-082 ("you
implement, fable reviews"). No blocker. Applied:
- the bullet and the automatic count disagreed on `buNone`. The count took a `buNone` anywhere in the chain, and the
  bullet took the nearest statement, so an own `buAutoNum` under a list style's `buNone` was numbered "0." on every
  paragraph. Now one nearest-wins resolver serves both (`Para.bullet`);
- a negative `lvl` indexed an array and lost the whole diagram, shapes included (`render.shape.bad_geometry`). Levels
  are now taken to 0 to 8;
- a data model with no document point was listed flat. Now the points no connection makes a child are the tops;
- the test's known departures were per diagram, so the rest of g10-04 and g11-08 went unchecked. They are now per
  text;
- breaking a word wider than its line could split a surrogate pair. It no longer can;
- smaller: `isSpace`'s dead no-break-space term removed; `eaVert` in the class comment; the bullet-wider-than-the-
  hanging-indent approximation commented; FOShapes' no-cache branch logs `no_engine` once, saying what became of the
  diagram (a list, empty, or failed), and logs the list's own codes;
- the synthetic `DiagramTextBodyTest` the review suggested, which found one more: two runs of identical properties
  were two texts, as styles were compared by identity. Now by their properties.

Noted, not changed:
- `KNOWN_COLOUR` exempts whole diagrams (11) from the colour check, not their 63 texts;
- `covered` (a text the same as a later one, in the same place) would let a doubled drawing pass;
- the list's cut-off relies on the SVG's viewport (the drawing's bounds are the extent), which FOP honours.
