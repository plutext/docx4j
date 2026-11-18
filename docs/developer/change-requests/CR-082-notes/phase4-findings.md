# CR-082 phase 4: the layout engine measured (findings)

Begun 2026-11-18 on Jason's word ("start CR-082 phase 4"). This is phase 4's first step (§6, D1, D8): ChristopherVR/ooxml's
three layout paths run **as they are** against Word's caches, and a list of the layouts each path reproduces. **Nothing
is ported** until Jason's go/no-go (§6). The decision is in §7. Measured by an Opus 5.5 session and reviewed by a Claude
Fable 5.1 subagent (§8). **§10 adds Word's own round on the 100 cacheless documents, which overturns §6's forecast,
and Jason's decision: option B, with a spike first.**

## 1. What was run

- **Source:** ChristopherVR/ooxml (Apache-2.0) at **9ff78cf6a7c65dbeabb84a89a1099af4258decc7** (2026-11-17), cloned
  into scratch. It is not phase 0's a3a5072c4: the repository had 9,042 commits by then. The engine's last change is
  2026-10-30. `src/core/diagram/engine/` is now 380 KB with its tests and 6,381 lines (48 files) without them, 6,199
  (46) of them reachable from `engine-to-result.ts`; phase 0 counted 240 KB.
- **Runtime:** Node 24.15.0 (nvm) and tsx, with `src/core`'s runtime dependencies installed (`--ignore-scripts`) into a
  separate folder, symlinked as `src/core/node_modules`. Their own `scripts/pptx/measure-smartart-engine-vs-legacy.ts`
  ran unchanged (229 fixtures, 176 layouts), which showed the setup works.
- **The three paths, called as their production code calls them** (`smartart-decompose-diagram.ts`,
  `smartart-decompose.ts`):
  - **engine:** `runEngineLayout`, then their bridge `interpretedLayoutToElements`;
  - **legacy:** `interpretSmartArtLayout` (the family-based interpreter), then the same bridge;
  - **heuristic:** `computeSmartArtElementsWithoutCache` with the layout definition taken away, so that it falls
    through to their named-layout and layout-type dispatch;
  - **chain:** also measured, `computeSmartArtElementsWithoutCache` as it stands. This is their production route
    for a diagram with no cache: the allow-list picks engine or legacy first, then the other, then the heuristic.
  - **engineExact:** the engine's own floating-point boxes, laid out in the frame's exact extent. Their bridge rounds
    every shape to a whole px (`makeShapeElement`, `Math.round`). Their loader rounds the frame too (866.67 px to 867).
    A Java port would round neither. The bridge writes one element per engine node, in order, so element *i* is
    given node *i*'s box.
- **Input:** each file with its drawing part removed. The part, its relationship, its content-type override and
  the data part's `dsp:dataModelExt` all go (`strip_and_cache.py`, which checks each copy). Their loader then reports
  no cached shapes for any of them.
- **The oracle:** the cache in the original file, read from the XML in EMU (`strip_and_cache.py`), not through their
  reader:
  - **the gallery:** 229 PowerPoint-saved diagrams, 176 layouts, 1,878 cached shapes. Phase 0 §3.2 found
    PowerPoint's cache equal to Word's layout to the EMU (sa10, sa19), so it is Word's oracle as it stands;
  - **Word's own saves from phase 0's rounds**, 52 diagrams (`docx_to_pptx.py` moves each into a gallery pptx shell):
    sa19 (15 gallery diagrams laid out by Word with no cache), sa20 (24 rotations of Basic Block List), sa50 and sa51
    (docx4j's own glox SmartArt: phase 5's oracle) and sa60 (11 line spacings).

## 2. How a path's tree is compared with Word's cache

- **Units:** px at 96/in, relative to the frame. Their outputs are whole px, so 1 px (0.75 pt) is the finest band for
  engine, legacy, heuristic and chain. engineExact is measured in pt (§4).
- **Matching:** shape by shape, a minimum-cost one-to-one assignment (Hungarian). The cost is the geometry distance
  over the frame's width plus height, plus 1 if the text differs, plus 0.25 if the preset differs. A shape left
  unmatched has a cost of 3.
- **Compared:** preset (`custGeom` matches `custGeom`), offset, extent and rotation (within 0.5°), text (whitespace
  ignored), the first run's font size (within 0.5 pt), and painted or not (a fill or line, from `spPr` or the style
  references).
  - A cache shape with no fill, no line and no text is never drawn, and isn't required.
  - A path shape with no fill and no stroke counts only when it carries text.
- **Bands:** the worst shape's offset or extent within **1 px**, within **1%** of the frame's larger side, or within
  **5%**.
- **Verdicts, per diagram:**
  - **exact / close / rough**: every visible cached shape is matched, with the same preset, rotation, text and font
    size; the painted shapes agree; and nothing is extra; within 1 px, 1% or 5%;
  - **shapes-exact / -close / -rough**: the painted shapes alone agree (text ignored);
  - **no**: neither of those.
- **A layout's verdict is its worst dataset's.**

## 3. Results: the gallery (229 diagrams, 176 layouts)

| Path | exact | close | rough | shapes only, within 1 px / 1% / 5% | no | declined |
|---|---|---|---|---|---|---|
| engine, diagrams | 31 | 4 | 4 | 29 / 5 / 11 | 143 | 2 |
| engine, layouts | 21 | 2 | 3 | 24 / 4 / 8 | 112 | 2 |
| engineExact, layouts | 22 | 1 | 3 | 24 / 4 / 8 | 112 | 2 |
| legacy, layouts | 0 | 1 | 0 | 0 / 0 / 2 | 173 | 0 |
| heuristic, layouts | 0 | 0 | 0 | 0 / 0 / 0 | 176 | 0 |
| chain, layouts | 20 | 1 | 3 | 23 / 4 / 10 | 115 | 0 |

A diagram right in every shape and text but painted differently counts as "no" in this table ("no 143" holds 21
such); the class table below separates them.

- **Legacy and heuristic reproduce almost nothing:**
  - legacy: one layout close (Basic Block List), none exact; geometry within 1 px on 1 diagram;
  - heuristic: no layout.
  - Their allow-list compares the engine with legacy, not with Word. It routes 186 of the 229 diagrams to the engine
    first, and 155 of those 186 aren't within 1% of Word.
- **The engine reproduces 23 layouts within 1%** (engineExact; `phase4/gallery-layouts.tsv` lists every layout with
  its algorithms): Basic Bending Process, Basic Block List, Basic Cycle, Basic Matrix, Basic Pie, Basic Process,
  Chevron Accent Process, Circle Relationship, Closed Chevron Process, Grid Matrix, Horizontal Bullet List, Increasing
  Arrows Process, Interconnected Rings, Linear Venn, Reverse List, Segmented Pyramid, Small Dots Vertical, Table List,
  Titled Matrix, Vertical Action List, Vertical Arrow List, Vertical Box List, Vertical Process.
- **What separates the rest from Word**, by layout, within 1% (`classify.py`):

| Class | Layouts | What it is |
|---|---|---|
| exact | 23 | |
| **omitted shapes** | 10 (+2 also font) | every shape drawn is right, but text-less shapes Word draws are missing. In 7 layouts these are the `conn` algorithm's connectors, cached as `custGeom` elbows: Hierarchy, Organization Chart (+font), Horizontal Hierarchy, Horizontal Multi-Level Hierarchy, Half Circle and Horizontal Organization Chart, Repeating Bending Process. Their own preview code knows this (`DIAGRAM_CONNECTORS_PARTIAL`, "does not reconstruct the layout's bent or unsupported hierarchy connectors"). In the other 5 they are plain `sp` nodes the engine drops: Basic Target and Tab List (+font) lose zero-height `line`s (`render-filter.ts` drops a box of zero width or height), Segmented Cycle its `circularArrow`s, Vertical Curved List a `blockArc`, Vertical Equation a `rightArrow`. |
| **paint** | 15 | every box and text right, but shapes Word leaves unpainted are painted: text-only frames (`noFill`, no line) filled with accent 1 (Basic Timeline, Vertical Bullet List, Funnel, ...), and in 9 of the 24 diagrams Word's wholly invisible spacer shapes (the Text Card family, Bullet Timeline, Alternating Hexagons). |
| **font** | 7 (+3 also paint) | geometry right, the fitted size off by 1 to 12 pt: Alternating Circle Process, Hexagon Cluster and Radial, Equation, Nested Target, Small Dots Horizontal, Trapezoid List. Their text fit uses generated advance-width tables. Word fits with the face's real metrics. |
| **text** | 18 | geometry right or close, text put on the wrong shapes. Their bridge gives a node's text to every shape bound to the node, picture placeholders included (`literalText ?? projection.text`), where Word puts it only where `presOf` binds it. Mostly picture layouts and Meet The Team. |
| **layout** | 96 | the boxes themselves are wrong: misplaced, sized wrong, missing or turned (§5) |
| declined | 2 | Labeled Hierarchy, Horizontal Labeled Hierarchy |

## 4. How close "exact" is

The 31 diagrams the engine lays out exactly in its rounded output (§3), measured in the engine's own floats, in the
exact frame (engineExact):
- worst shape's offset or extent: median **0.08 pt**, maximum **0.57 pt**;
- 12 within 0.01 pt (to the EMU), 18 within 0.1 pt, 23 within 0.25 pt.

Over the 33 that engineExact itself finds exact: median 0.09 pt, maximum 0.64 pt, the same 12, 18 and 23. Every
paragraph's size, not only the first run's, was checked on the 35 within 1%: 163 paragraphs, none off by more than
0.5 pt.

In their rounded frame (engineRaw), none is within 0.1 pt: their loader's rounding alone costs up to half a px.
Word's own layout matches PowerPoint's to 1 EMU (phase 0 §3.2). So the engine, where it works, is close to Word but
not Word's arithmetic in every layout: Basic Process boxes are 0.4 px wide, and Basic Block List's 0.2 px. Phase 2's
text tolerance was 0.49 pt.

## 5. Results: Word's own saves (52 diagrams)

- **sa19** (Word's layout, no cache given, 15 gallery diagrams): the same verdicts as the same layouts in the gallery.
  This is expected, since phase 0 found the two layouts equal.
- **sa20** (Basic Block List, the first node turned by `custAng`, 0 to 345°): no path turns the node. Exact at 0°;
  at every other angle all three shapes are right except the turned node's rotation. custAng isn't read.
- **sa50** (glox Hier2Level, docx4j's own): three boxes within 0.37 pt; Word's two connectors missing (class
  connectors).
- **sa51** (glox VerticalProcessPair): eight shapes within 0.34 pt; three text frames painted (class paint).
- **sa60** (Basic Block List, lnSpc 10% to 100%): the boxes exact at every spacing. The font size is right only at
  100%. Word fits a larger size as the line spacing shrinks (57 pt at 50%, where the engine keeps 36 pt): the engine's
  text fit ignores `lnSpc`.

## 6. Who it is for: the diagrams with no cache

- **The population** (phase 0 §4, the load survey): 177 diagrams in 115 documents out of 1,190,081 (about 1 in
  10,000), 112 of them Word 2007's.
- **The sample** (`cr082-phase0-sample.tsv`, stratum no-cache) holds 100 of those documents, with 158 diagrams in 62
  layouts; the counts are in `phase4/cacheless-sample-layouts.tsv`, the layouts' ids only. Hierarchies lead:
  - orgChart1 20, hierarchy1 11, hierarchy3 9, HorizontalMultiLevelHierarchy 8, hierarchy2/6 3 each;
  - then radial1 9, vList2 and vList5 5 each, process2 5.
- **Each diagram counted by its layout's gallery class** (within 1%, engineExact): a forecast, which §10 measures
  and which doesn't hold. This uses the gallery's data, not the documents' own data. The layout definitions turned
  out to be the gallery's own (§10.1), not different ones of Word 2007's as §7.4 feared:

| Class | Diagrams of 158 |
|---|---|
| exact | 18 |
| omitted shapes (+font) | 45: 42 hierarchy connectors (orgChart1 20 +font, hierarchy1 11, HorizontalMultiLevelHierarchy 8, hierarchy2 3), 3 other (cycle8 2, bProcess3 1) |
| paint | 7 |
| font | 3 |
| text | 1 |
| layout | 81 |
| declined | 3 |

- So the engine as it stands would draw, as Word does, about **18 of the 158** (11%).
- **Assistants.** The engine declines a whole diagram when any node is an assistant (`engine-to-result.ts`,
  `isFullySupported`: `isAssistantItem`). No gallery diagram has an `asst` point, so the gallery can't show it. Of the
  100 cacheless documents, 9 have one: 8 of the 20 orgChart1 diagrams and 1 hierarchy2. *(Corrected in §10.4: it
  declines only an assistant it can't place, so of these 9 only the hierarchy2 is declined.)*
- With option B's fixes (1) to (4) (§7.2), about **61** (39%) on the gallery's evidence: 18 + 33 hierarchies without
  an assistant + 7 + 3. With (5), assistants, about **70** (44%). **73** (46%) is the upper bound, with the 3 other
  omitted-shape diagrams too.
- The other half are layouts whose geometry is wrong, among them radial1, hierarchy3, vList5, vList2, cycle7,
  radial5 and pyramid1.

**Phase 5** (a cache for docx4j's own SmartArt) needs an engine too. Its two oracles, sa50 and sa51, are one class
away from exact: connectors and paint.

## 7. The go/no-go (Jason's)

### 7.1 Legacy interpreter and heuristic: don't port

They reproduce one layout between them (legacy, Basic Block List, close). The legacy interpreter's import closure
(`smartart-layout-interpreter.ts`) is 81,342 lines (504 files), against the engine's 30,276 (§7.3).

### 7.2 The options

- **A. The engine alone, for the 23 layouts it reproduces** (an allow-list of our own, from §3). Every other layout
  keeps D1's text list and is reported (`render.smartart.no_engine`). Covers about 11% of the cacheless sample. Phase
  5's two oracles aren't covered.
- **B. The engine, with five named fixes**, each measured on the gallery before the next:
  - (1) the `conn` algorithm's connectors (with `hierChild`/`hierRoot`: elbows as Word caches them, as `custGeom`);
  - (2) text-only frames unfilled where Word leaves them so;
  - (3) text only where `presOf` binds it;
  - (4) the text fit with docx4j's real font metrics and `lnSpc`;
  - (5) assistant nodes, which the engine declines (§6).

  Then the allow-list is whatever reproduces:
  - about 23 + 7 + 15 + 18 + 10 = 73 layouts, up to 78 if the 5 layouts' dropped `sp` nodes are fixed as well;
  - about 39% to 44% of the cacheless sample (§6), 46% at most;
  - and phase 5's two oracles.
- **C. Nothing.** The text list stays the drawing for the 177 diagrams in the corpus, and phase 5 is dropped or
  re-scoped.

### 7.3 Size and estimate

- **The engine's closure from `engine-to-result.ts`:** 30,276 lines (`closure.py`):
  - the engine itself: 6,199;
  - diagram layout, model, text and helpers: 2,792;
  - the rest docx4j already has, or doesn't need:
    - preset geometry (`geometry/`, 14,488): chart-render's;
    - DrawingML and colour (4,547): the JAXB model and the theme;
    - XML (859): JAXB;
    - generated font tables (1,113): FOP's metrics.
- **So a port is about 9,000 lines of TypeScript into Java**, against the JAXB `dgm` model. Rough estimates, to be set
  when the option is chosen:
  - **A:** two weeks, with the gallery as its test;
  - **B:** A plus one to two weeks, connectors the largest part, assistants unmeasured;
  - **C:** none.

### 7.4 Risks and limits of this measurement

- **The population was measured by layout, not by document.** Each cacheless diagram has its own data and a Word 2007
  layout definition. A **Word round on the sample's 100 cacheless documents** would remove that limit: Word lays each
  out at open (phase 0 §3.1) and saves a cache, which becomes the oracle for those documents themselves. The bridge
  takes load-survey documents (Jason 2026-11-17). The harness takes a Word save as it takes sa19 (`docx_to_pptx.py`).
- **The source moves fast.** It had 9,042 commits in seven weeks and is AI-assisted (it carries a `CLAUDE.md`). A port
  is a fork. Its later fixes would be re-ported by hand, measured with this harness.
- **Outlines unmeasured.** "Painted" is fill or line. Every engine shape has no stroke where Word's boxes carry
  `lnRef idx="2"`, so outline drawing isn't measured here; geometry is unaffected.
- **Fonts.** Ten layouts are off only in font size, and Word's fit depends on the face's metrics. A Java port fits
  with FOP's, so its font results can't be read off this measurement. The text-fit code is ported and measured anew.

**Recommendation:** port neither the legacy interpreter nor the heuristic. Between A, B and C:
- run the Word round on the 100 cacheless documents first (§7.4);
- then B if it confirms the hierarchy numbers (with their assistants), since hierarchies are the largest group and the
  boxes are already right there;
- otherwise A.

**Decided 2026-11-18, after the round (§10):** Jason, "I favour option B with a spike first" (§10.6).

## 8. The review

A Claude Fable 5.1 subagent reviewed the harness, the raw outputs and this record before the commit, re-ran its
own counts and checked the oracle against the XML. It found the harness sound and the tables reproducible. Its
corrections are applied:
- the 33/35 count and §4's set (31);
- the closure labels (§1, §7.1);
- the font range (1 to 12 pt);
- the "connectors" class renamed omitted shapes, only 7 of its 12 layouts being `conn` connectors (§3), with option
  B's coverage cut from 73 to about 61 to 70 diagrams (§6, §7.2);
- the engine's decline of a diagram with an assistant, which the gallery can't show (§6; 9 of the 100 cacheless
  documents, counted after the review);
- notes on outlines (§7.4), on the paint class and on the first table's "no".

## 9. Re-running it

```
git clone https://github.com/ChristopherVR/ooxml.git && git -C ooxml checkout 9ff78cf6a7c65dbeabb84a89a1099af4258decc7
# a runtime folder: src/core/package.json's dependencies, tsx, @christophervr/ole2; npm install --ignore-scripts;
# symlink its node_modules as ooxml/src/core/node_modules
python3 phase4/strip_and_cache.py ooxml/src/core/pptx/__tests__/fixtures/smartart-gallery run
tsx phase4/run_paths.ts ooxml/src/core run/stripped run/paths.json run/caches.json
python3 phase4/compare.py run/caches.json run/paths.json ooxml/src/core/pptx/__tests__/fixtures/smartart-gallery/manifest.json run/cmp
python3 phase4/verdicts.py run/cmp.json ooxml/src/core/pptx/__tests__/fixtures/smartart-gallery run/v
python3 phase4/classify.py run/cmp.json run/cmp-shapes.tsv 1pc engineExact [cacheless-layouts.json]
# Word's saves: docx_to_pptx.py <a gallery pptx> <dir> bridge/portfolio/<job>/<job>.word.docx ..., then the same
# cacheless sample: nocache_layouts.py ~/fidelity-cc/owed/2026-11-15-cr082-phase0/cr082-phase0-sample.tsv ~/fidelity-cc/corpus out.json
# Word's round (§10): docx_to_pptx.py <a gallery pptx> pptx bridge/portfolio/s82-*/s82-*.word.docx, strip_and_cache.py,
# run_paths.ts (from a folder whose package.json says "type": "module"), compare.py, verdicts.py, then
python3 phase4/survey_groups.py run pptx phase4/word-round-layouts.tsv
python3 phase4/classify.py run/cmp-<none|custT|geom>.json run/cmp-shapes-<group>.tsv 1pc engineExact
```

The run takes about 35 seconds for the gallery. Nothing it reads is committed except the layout tables in `phase4/`:
the gallery stays on the share and the corpus in `~/fidelity-cc`.

## 10. Word's round on the cacheless sample (2026-11-18)

### 10.1 What ran

- **The round:** on Jason's word ("stage the Word round on the 100 documents for the portfolio session to submit"),
  the set `cr082-phase4-survey`: the 100 documents of §6's sample, one Word save job each (docx and PDF), staged
  under the bridge's `staging/` and submitted by the portfolio session. It ran on the bridge at 958f35f, VM go 337,
  in 1,719 s by the portfolio's clock (VM go 337 is its record), with no stop. The jobs' own run times sum to 850 s.
  - 98 opened silently. 2 opened repaired ("Word found unreadable content"; both unchanged corpus documents with
    charts linked to an outside workbook). Their saves are counted, since Word wrote a cache for each diagram.
  - 1 has no PDF (the PDF SaveAs failed); its docx save, the only part scored, is complete.
- **Inputs:** 91 byte-identical to the corpus. 9 were changed before the run by the portfolio's fallbacks, on Jason's
  word in its session:
  - 7 had two external picture links dropped, or OLE objects turned into their stored pictures;
  - 2 had `w:mailMerge` removed.

  None touched a diagram: all 114 diagram parts of the 9 are byte-identical to the corpus (checked here).
- **Word wrote a cache for all 158 diagrams.**
  - **3 are empty org charts:** a document point with one presentation point and no node. Word's cache is empty and
    their loader finds no diagram ("no smartArt element"), so the two agree. They aren't scored, which leaves **155**.
- **How:**
  - each diagram moved, with Word's cache, into a gallery shell (`docx_to_pptx.py`). The data, the layout
    definition, the quick style, the colours and the theme are the document's own;
  - **the layout definitions are the gallery's.** For 150 of the 158 diagrams, the layout part is byte-identical,
    whitespace aside, to the gallery's part with the same `uniqueId`. The other 8 are `#n` variants the gallery
    lacks (cycle3#1, cycle4#1, default#7, hProcess7#1, list1#1, orgChart1#1, vList4#1,
    HorizontalMultiLevelHierarchy#1). So Word 2007's definitions aren't a cause;
  - then §2's comparison, with `compare.py` now skipping a file their loader can't read;
  - `survey_groups.py` sorts the diagrams by hand edits;
  - `word-round-layouts.tsv` gives the counts per layout (layout ids only).

### 10.2 Results

engineExact within 1%, classed as in §3 (`classify.py`), against §6's forecast from the gallery:

| Class | Diagrams of 155 | §6's forecast (of 158) |
|---|---|---|
| exact | 3 | 18 |
| omitted shapes (+font) | 16: 9 + 7 with font | 45 |
| font | 8 | 3 |
| text | 1 | 1 |
| layout | 123 | 81 |
| declined | 4 | 3 |

- **The forecast doesn't hold.** Within 5% the engine has 4 exact; legacy and the heuristic have none. Right in
  their painted shapes alone, within 5%: legacy 7 (4 of them within 1 px), the heuristic 5.
- **Boxes alone:** ignoring font size, text and textless missing shapes, the engine's boxes are within 1% in **28**
  of 155, and within 5% in 13 more.

### 10.3 Why: hand edits

123 of the 155 diagrams (79%) carry the attributes Word writes when a user edits a diagram by hand, on a point's
`dgm:prSet`. The gallery's 229 diagrams carry none, so phase 4's measurement couldn't see this:

| Attribute | Diagrams | What the user did |
|---|---|---|
| `custT` | 105 | set the text size by hand |
| `custScaleX` / `custScaleY` | 72 / 76 | resized a shape |
| `custLinFactNeighborX` / `Y` | 64 / 64 | moved a shape |
| `custLinFactX` / `Y` | 11 / 12 | moved a shape |
| `custRadScaleRad` / `Inc` | 11 / 11 | changed a cycle's radius or spacing |
| `custAng` | 6 | turned a shape (sa20, §5) |
| `custFlipHor` | 1 | flipped a shape |

**The engine reads none of these attributes:** no file in `diagram/engine/` names one (their `diagram/attributes.ts`
parses them, but the engine doesn't use them). ooxml's legacy interpreter applies some of them
(`smartart-layout-interpreter-custom.ts`, `applyCustomLayoutOverrides`: `custAng`, `custScaleX`/`Y`, `custSzX`/`Y`,
`custLinFactX`/`Y`, `custRadScaleRad`/`Inc`, the flips; not `custLinFactNeighborX`/`Y` and not `custT`). That
path was measured here too and reproduced no edited diagram.

Engine boxes by group (`survey_groups.py`):

| Group | Diagrams | Boxes within 1% | Within 5% | Further | A box missing or extra | Declined |
|---|---|---|---|---|---|---|
| no hand edit | 32 | 17 | 2 | 10 | 3 | 0 |
| `custT` only | 13 | 4 | 1 | 4 | 4 | 0 |
| shapes edited | 110 | 7 | 10 | 66 | 23 | 4 |

### 10.4 Without hand edits (32 diagrams)

- **The classes (within 1%):**
  - exact 2;
  - omitted shapes 7, plus 4 with font;
  - font 4;
  - layout 15.
- **The hierarchies hold.**
  - The 4 hierarchy1 and 7 orgChart1 diagrams have every box within 0.12 pt of Word, except one orgChart1 (2.7%).
    Only the `conn` connectors are missing, as §3 found.
  - One of these orgChart1 diagrams has an assistant, and its boxes are within 0.03 pt (0.01% of the frame's larger
    side).
- **The font fit misses with real text.** The font size is wrong in 17 of the 32, by up to 5 pt. In 8 of them it is
  the only fault, or the only one besides the connectors.
  - These are real faces and scripts: 8 of the 32 hold non-Latin text.
  - The caches' faces are the theme's minor font (Calibri in 31 themes, Book Antiqua in 1), Times New Roman (9)
    and Arial (2).
  - The engine fits with generated advance-width tables (§3), and a Java port would fit with FOP's metrics (§7.4).
    So this measures their tables as much as their fit.
- **Some layouts the gallery had exact miss with real text:**
  - one of two process2 diagrams (Vertical Process), by 44 pt;
  - with `custT` alone, process1 (Basic Process) by 24 pt and list1 by 318 pt.

  The layout definitions are the gallery's (§10.1), so the documents' own data and text (through `ruleLst` and the
  text fit) are the likely cause. This isn't diagnosed.
- **Assistants, corrected from §6:** the engine declines only an assistant it can't place (`alg-hier.ts`,
  `isAssistantItem`: one whose manager isn't a `hierRoot` or isn't top-aligned). So:
  - the 8 orgChart1 diagrams with assistants were all laid out;
  - the 4 declined are hierarchy2, whose assistants' managers are left- or right-aligned (`hierAlign` lCtrCh and
    rCtrCh; 1 diagram), and Labeled Hierarchy (hierarchy6, 3, as in the gallery).

  Option B's fix (5) shrinks to that one hierarchy2 diagram.

### 10.5 A side finding: stale drawing parts

- **The inputs:** 32 of the 100 documents already hold `dsp` drawing parts (66) that no data part points to:
  - 57 have no `dsp:dataModelExt` at all;
  - in 9 (8 documents), the data part's `dataModelExt relId` names another part: an image, a header, a chart, a PDF
    or the other data part. docx4j's `DiagramRef` already tells these two cases apart.
- **Word's saves of those 32 documents:** compare the boxes of every `dsp:sp` (`spPr`'s offset and extent, as a
  multiset) with those of each of the input's drawing parts:
  - 52 of Word's 69 caches equal one of them;
  - 17 differ, so those input parts are stale. (With the preset, text, size and rotation compared too, it's 50 and 19.
    A byte-identical `dsp:spTree` occurs in 4.)
  - The stale parts are probably a later Word's cache, kept after Word 2007 edited the diagram. That is inferred,
    not measured.
- **So D4 stands:** a drawing part the data part doesn't point to isn't drawn.

### 10.6 What it means, and the decision

- **Option A** (the engine for its 23 gallery layouts) draws 2 of the 155 real cacheless diagrams as Word does
  (process2 and venn3). 16 of the 155 are on its layouts, so it would draw 14 of them wrongly. The third exact
  diagram (BendingPictureSemiTransparentText) isn't one of its 23.
- **Option B's five fixes** mostly reach the 32 unedited diagrams:
  - with (1) connectors and (4) the font fit, about 17 of them;
  - to reach the 110 edited ones, B needs a sixth fix, **honouring the hand edits**, and that is the largest.
    ECMA-376 names the attributes but not how Word applies them, and ooxml has nothing for it, so Word's rules
    would be measured anew. These 110 diagrams with Word's caches, and probes made for each attribute, are its
    oracle. The engine has nothing for it. ooxml's legacy interpreter applies some of the attributes (§10.3), but it
    reproduced no edited diagram here.
- **The cacheless population is Word 2007's** (phase 0 §4): about 3.8% of documents with SmartArt, 1 in 10,000
  documents. SmartArt that programs generate without a cache (docx4j's glox4j, phase 5's oracles sa50 and sa51)
  carries no hand edits. For that, the 32 unedited diagrams are the better guide.
- **Jason, 2026-11-18:** "I favour option B with a spike first". The spike as proposed here (its scope is this
  session's proposal, not Jason's words), before any estimate:
  - first, ooxml's NOTICE goes to `legals/NOTICE` for Jason's review (D8);
  - port the engine's core (the layout definition's parsing, the presentation tree, constraints and rules) and
    `alg-linear`, and reproduce Basic Process to the EMU in Java against the gallery;
  - then apply `custScaleX`/`Y` and `custLinFactNeighborX`/`Y` on that core, and score it on the edited diagrams of
    this round, to learn whether Word's hand-edit rules can be worked out;
  - B's estimate is set from the spike's result.

### 10.7 The review

A Claude Fable 5.1 subagent reviewed §10 before the commit, re-deriving its numbers from the raw outputs. It
confirmed:
- the counts, the class and group tables, the hand-edit counts (and none in the gallery);
- the assistant reading and the inputs' integrity;
- that `compare.py`'s change leaves the gallery's outputs byte for byte, and that no corpus content is committed.

Its corrections are applied:
- the stale-part figures, now with their criterion (§10.5);
- the layout definitions found equal to the gallery's, so dropped as a cause (§10.1, §10.4, §6);
- legacy's 5% figure (§10.2);
- ooxml's legacy interpreter, which applies some hand edits (§10.3, §10.6);
- option A's count (2, not 3);
- the hierarchy exception and hierarchy2's alignment;
- the run time's source;
- a note on faces and scripts in the font fit (§10.4);
- the spike's scope marked as proposed.
