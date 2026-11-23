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

## 11. The spike (2026-11-18)

Jason, 2026-11-18: "start the CR-082 phase 4 spike" (§10.6), then "yes to all 3 decisions": the NOTICE as drafted,
Fable's review then the commit, and the two Word rounds proposed in §11.5. This section records the spike as first
run; §12 records the rounds and the rules they found, which supersede §11.2's open question and §11.4's model.

### 11.1 What was ported

- **`legals/NOTICE`:** ChristopherVR/ooxml at 9ff78cf6a, Apache-2.0, "Copyright 2025-present pptx-viewer
  contributors" (its LICENSE), its NOTICE quoted whole, naming `org.docx4j.chart.render.smartart.layout`.
- **The engine's core, in `docx4j-chart-render`** (`org.docx4j.chart.render.smartart.layout`, about 2,200 lines of
  Java code, comments aside, from about 2,200 of TypeScript's):
  - the layout definition read from docx4j's JAXB `dgm:layoutDef`;
  - the data model from `dgm:dataModel`, with the variables and hand edits Word records on presentation points;
  - axes, `if` conditions and the presentation tree;
  - constraints and their units, and the layout driver;
  - `lin`, `composite`, `conn`, `tx` and `sp`.

  Each file names its source files and the commit, and says what Plutext changed.
- **Not ported:** the text fit (font search, text growth, metrics), `snake`, `cycle`, `pyra`,
  `hierRoot`/`hierChild`, ooxml's `moveWith` merge (`move-with-merge.ts`), and the drawing part's output. A diagram
  using another algorithm is declined.
- **The harness:** `SmartArtLayoutSpikeTest` lays each pptx's diagram out from its own data and layout definition,
  and compares the shapes with Word's cache in EMU (engine points × 12,700, truncated).
  - Statuses: exact, within 0.01 pt or 1 pt, or off; `+extra` when every cached shape is matched but the engine draws
    more; shapes; empty; declined.
  - It runs only when given a folder of decks (`-Dsmartart.gallery`); the gallery isn't committed.

### 11.2 Word's `lin` fit is a bisection

- **In the caches:** where a `lin` or `snake` run is shrunk to fit, Word's boxes are a whole number of 1/4096ths of
  the run's length, in the gallery and in Word's round alike, whatever the frame:
  - Basic Process 1076;
  - Linear Venn and Basic Bending Process 1574;
  - Basic Chevron Process 1462;
  - Horizontal Bullet List 1248;
  - Table List 1364.

  The EMU are the float truncated (Linear Venn: 3,172,209.96 cached as 3,172,209). So Word bisects the reference
  scale on [0, 1]. ooxml solves for the exact scale, which is why its Basic Process is 0.57 pt off (§4).
- **First port:** 12 steps, so the floor of the exact k. Basic Chevron Process (flat3) and Chevron Accent Process
  became exact to the EMU.
- **Where Word was one quantum short, in some layouts:**
  - Across the gallery's fits, the port's k and Word's agreed or Word's was one below, never above. The exact split
    depends on which fits are counted: 21 and 15 when Word's quantized box was found near the port's; 8 and 18 when
    Word's k was read off the first mismatched shape (Fable's recount).
  - No constant margin explains it: Word rejects Basic Process's run 0.54 pt short of the frame, and accepts
    Chevron Accent Process's 0.15 pt short.
  - A constant 1/8 pt per shape child turned 7 diagrams exact and 3 inexact.
  - §12.1 settles it: the bisection's stop isn't a fixed number of steps.

### 11.3 Results, geometry only, as first run

- **The gallery (229):** in Fable's recount of the same output, geometry was exact in **42**:
  - 29 exact to the EMU in every shape (offset and extent);
  - 13 with every cached shape exact, but with more drawn: a hidden text carrier Word doesn't cache, which ooxml's
    `moveWith` merge (not ported) folds away.
- **The other gallery diagrams:**
  - 7 drew nothing: a height sized by a font, and the text fit isn't ported (Vertical Bullet List ×3, Basic Chevron
    Process hier5 and hier8, Horizontal Bullet List, Vertical Box List);
  - 13 were within 1 pt, 36 off, the rest with shapes missing;
  - 93 declined (the algorithms not ported).
- **Not comparable with ooxml:** ooxml's engine has 12 diagrams within 0.01 pt (§4). That counts its text and font
  sizes over all its algorithms; this counts geometry alone, over five algorithms.
- **Word's round (155 + 3 empty):** 3 exact (hList6, vList5, HexagonRadial), as for ooxml (§10.2); 94 declined.

### 11.4 Hand edits, from the corpus

- **Two diagrams read from the caches:**
  - Basic Process (s82-0b2ae5f6ed-06, three nodes scaled 70% to 84%): each node is its scale times one base size.
    The arrows' slots stay 0.4 × the base, unscaled, and the run, with the scaled nodes in it, is fitted and
    centred. So the scaled sizes take part in the fit; it isn't a transform after layout, as ooxml's legacy
    interpreter applies it. The base is 0.99901 of the scaled run's exact fit, not a whole k/4096.
  - Vertical Process (s82-2a3742a575-06, ten nodes, widths scaled up to 426%): the base height is again a close
    fit, but the base width is 2.75 × the base height where the layout says 1.8 ×.
- **A first model** (scaled sizes in the `lin` run, slots unscaled) changed 10 of the round's edited diagrams on
  the ported algorithms: 9 closer, 1 worse, none exact.
- **The corpus couldn't say more.** Its diagrams carry their edit history, and probes were proposed (§12.2).

### 11.5 The estimate, as first proposed

- **The core** took about half a day.
- **The rest of the engine** is about 2,300 lines of code (of its 4,500): the text fit, `snake`, `cycle`, `pyra` and
  the hierarchies. Styles, colours and our own drawing part are new. With the gallery as the test, about 1.5 to 2
  weeks.
- **B's five fixes:** 1 to 2 weeks more.
- **The hand edits:** after a probe round. Two small rounds were proposed and run (§12).

### 11.6 The review

A Claude Fable 5.1 subagent reviewed the spike before any commit: the NOTICE, the twelve files against their
TypeScript, the harness and §11. Re-running the harness, it reproduced the gallery's output exactly. It found:
- the translation faithful;
- the reflection on `CTConstraint.val` sound under JPMS;
- the 1/4096 quantization beyond doubt;
- §11's conclusions standing.

Its corrections, applied:
- §11.3 restated (the 13 exact with extra shapes, the 7 empty, ooxml's 12 not comparable);
- the `moveWith` omission declared in `SmartArtLayout`'s header;
- `lin` refits along the flow alone before falling back to a uniform shrink, where chasing the thickness left no
  fit;
- `pos`/`revPos` count a node's assistants among its siblings, as ooxml does;
- the per-shape hypothesis's switch removed;
- the trace moved to a debug logger;
- presentation points read in document order;
- the harness's `empty` and `+extra` statuses.

## 12. Word's rounds on the `lin` fit and the hand edits (2026-11-18)

### 12.1 The `lin` fit: the bisection stops within 1/512

- **The round, `cr082-lin`** (6 jobs, 70 diagrams, every one with no cache; built by `build_phase4_probes.py`;
  bridge to-vm 394, all silent). On Basic Process, Linear Venn and Trapezoid List:
  - 2 to 7 generated nodes;
  - the same 3 nodes at widths of 2 to 9 inches;
  - frame heights set to bind at k0 + 1/16 … 15/16;
  - labels all "A", or all three lines long;
  - the gallery's own data, as it is and with its presentation points removed.
- **The rule.** Word bisects the scale on [0, 1] and stops once `hi − lo ≤ lo / 512`, taking `lo`.
  - It reproduces all 70 of the round's probes. The tolerance that does lies between 0.00186 and 0.00205;
    1/512 is 0.00195.
  - No other kind of rule fits (Fable's recount, independent of this one):
    - every fixed number of steps fails (12 steps miss 37 probes), and so does an absolute stop;
    - taking `hi` or the midpoint fails.

    A stop measured against `hi`, the midpoint or the exact scale, rather than `lo`, can't be told apart from
    this one.
  - So the grid is 2^-(9+m) for a scale in [2^-m, 2^-(m-1)): 4/4096 above 1/2, 2/4096 from 1/4, 1/4096 from 1/8,
    1/8192 from 1/16. Every gallery k between 1/4 and 1/2 is even (1076, 1574, 1462, 1364, 1300, ...), and Basic
    Process with 7 nodes gives 435.5/4096.
  - The one-short cases of §11.2 are the grid's: Basic Process's exact 1077.9 falls to 1076 on a grid of 2;
    Linear Venn with 2 nodes, exact 2275.6, falls to 2272 on a grid of 4.
- **What doesn't matter:** the frame's width (2 to 9 inches give the same k), the text, and the presentation
  points (both forms of the gallery's data give the gallery's cache).
- **Thickness:** Linear Venn's height (`h = w`, set by its parent) is chased by the bisection. Basic Process's (its
  own `h = 0.6 w`) never is: in a short frame the scale stays 1076 and the nodes are cut to the frame's height.
- **The thickness rule rests on two layouts.** Linear Venn's height is set by its parent from a reference, and
  Word chases it; Basic Process's comes from its own constraint, and Word doesn't. A rival reading explains the
  same two equally well: Word relaxes a child's ruled size (Basic Process's node has `h` rules; Linear Venn's
  none) instead of shrinking the scale. A short frame would tell them apart:
  - Closed Chevron Process (its own `h = w`, no rule): this port says clamp, the rival says chase;
  - Horizontal Bullet List (parent sizes `h`, a ruled child): this port says chase, the rival says relax.
- **Ported:** `AlgLinear` stops as Word does. It chases the thickness only when the parent's constraints size it
  from a reference, holds a size across the flow to the box, and takes a scale under 1 EMU along the run as no
  fit.
  - `cr082-lin`: **68 of 70 exact**. The other 2 are Basic Process at 2 and 3 inches, whose nodes Word grows for
    their text (the text fit isn't ported).
  - The gallery's ten one-short diagrams became exact: Basic Process ×3, Basic Timeline ×3, Closed Chevron Process,
    Linear Venn, Picture Accent Process, Table List.

### 12.2 The hand edits

- **The round, `cr082-handedits`** (4 jobs, 29 diagrams, no cache, on the gallery's data):
  - `custScaleX`/`Y` on one node or on all, on Basic Process and Vertical Process;
  - the same in a short frame;
  - `custLinFactX`/`Y` and `custLinFactNeighborX`/`Y`.

  All silent. Word kept every attribute.
- **What Word does:**
  - **`custScaleX`/`Y`:** scale the node's size from the layout's own. The scale along the flow takes part in the
    fit; the transition slots stay unscaled. With one Basic Process node at 50%, the run 0.5 + 1 + 1 + 2 × 0.4
    gives base 1240 (ideal 1241.2); one node at 120% gives 1024 (4096 / 4.0). Across the flow the node is scaled
    and centred, and the fit ignores it (Vertical Process's node at 150% across leaves the rest unchanged).
  - **`custLinFactX`/`Y`:** move the node by that fraction of its own width or height.
  - **`custLinFactNeighborX`:** moves the node by that fraction of the neighbouring transition's slot. At 100% it
    meets its neighbour and the arrow has no length; at −50% the node stops at the frame's edge.
  - **`custLinFactNeighborY`:** moves the node by that fraction of its own height, across a horizontal flow.
- **The connectors, as these probes show them** (also unedited):
  - a connector's thickness is its size across the line: `w` for a vertical one (Vertical Process: `w = 0.9 h`),
    where ooxml always took `h`;
  - it is read off the joined node's size before its hand scale;
  - where hand-moved nodes overlap, the arrow spans the overlap, each pad at its own node's edge;
  - where they meet, the arrow is cached with no length.
- **Ported:** `AlgLinear` and `AlgConnector` apply these rules. `cr082-handedits`: **27 of 29 exact**.
  - Basic Process with its first node at 150%: the width is on the grid (952), but Word's nodes are 9.4% taller,
    probably text growth.
  - In a short frame with every node scaled 80% both ways, Word's base is 1278.75/4096 where 1280 is expected:
    exactly 1280 × (1 − 1/1024). The corpus's s82-0b2ae5f6ed-06 (§11.4) is 0.99901 of its exact fit. Both are
    cases where a hand-scaled node's height was held by the frame, and neither is on the bisection's grid. A probe
    of short frames at a few heights would test it.
- **Measured on Basic Process and Vertical Process only** (left to right and top to bottom). Not measured:
  - `fromR` (the gallery has no reversed deck);
  - `custLinFact*` on a vertical flow (the port assumes the same rules on the other axis);
  - a `lin` nested in a composite (the port keeps a moved node inside the `lin`'s box; Word may use the frame);
  - a node scaled across the flow and held to the box, read back for a connector's thickness;
  - edits on a drawn shape that isn't the `lin`'s own child (composite > shape): the port reads edits only on
    the `lin`'s children.
- **Vertical Process unedited** is now exact too, in the gallery and in one of Word's round (s82-2baa9dd54e-01).

### 12.3 Results now

| Set | exact | exact, + extra shapes | within 1 pt | off | shapes | empty | declined |
|---|---|---|---|---|---|---|---|
| gallery (229) | 40 | 13 | 4 | 45 | 27 | 7 | 93 |
| Word's round (158) | 5 | 3 | 1 | 36 | 7 | 12 | 94 |
| `cr082-lin` (70) | 68 | | | 2 | | | |
| `cr082-handedits` (29) | 27 | | 1 | 1 | | | |

- **The gallery:** nothing exact before is lost. Four got worse:
  - Architecture Layout and Table Hierarchy ×3: a `w gte` self-reference the port doesn't handle. They were wrong
    before too, one frame-sized shape where Word has many; now several wrong shapes.
  - Three more moved by under 3,000 EMU on a coarser grid, all of them off already.
- **Word's round:** exact 3 → 5 (process2 s82-2baa9dd54e-01 and venn3 s82-4f145c6b26-01 joined).
- **Of the round's 64 diagrams laid out:**
  - 12 closer, 47 unchanged, 5 worse;
  - 3 of the worse are by more than a few hundred EMU. Their edits are extreme (`custScaleX` up to 2000%,
    `custLinFactX` 433%), and more of their shapes are now matched, so their worst shape isn't measured as it was.
- **The round's edited diagrams are mostly on the algorithms not ported:** hierarchies, cycles, `snake`. Their
  scoring waits on those.

### 12.4 The review

The same Fable 5.1 subagent reviewed the changes made after its first review (§11.6). It recomputed the rule from
Word's caches alone and found it the only kind that fits all 70 probes (§12.1). It also re-derived every number in
§12.3.

Its corrections, applied:
- the grid statement;
- a scale under 1 EMU taken as no fit;
- the thickness rule's two layouts and its rival;
- the list of what isn't measured;
- the four worse gallery diagrams.

### 12.5 The estimate (B), revised

- **The hand edits are no longer the unknown.** The probes made them measurable at a cost of one round. Per
  algorithm the rules are short, though they must be measured again where other algorithms apply them (`snake`,
  `cycle`, the hierarchies).
- **The rest of the engine:** 1.5 to 2 weeks, as §11.5. The text fit is the part with no Word rule measured yet; a
  round like `cr082-lin` would serve it.
- **B's five fixes:** 1 to 2 weeks.
- **The hand edits on the other algorithms:** about a day each (a round, then the rules).
- **So B is about 3 to 5 weeks in all.** The geometry can be held to Word's EMU where the rules are measured, which
  ooxml's engine wasn't.

## 13. The port of B (from 2026-11-18)

Jason, 2026-11-18: "commit when Fable's done, then start the port". The spike's commit is 0182c4866. Each step is
scored with `SmartArtLayoutSpikeTest` on the gallery, Word's round on the cacheless sample, and the two probe rounds.
Nothing is committed until Fable has reviewed it.

### 13.1 Step 1: hidden text carriers, and the text box

- **ooxml's `moveWith` merge, ported** (`MoveWithMerge`, from `move-with-merge.ts`): a hidden carrier whose points
  cover its `moveWith` sibling's is drawn by that sibling.
- **Without `moveWith`, Word does the same** (Basic Venn, Grouped List, Phased Process, ...). A hidden text carrier
  presenting everything a visible shape of the same data point presents isn't a shape in Word's cache. Its text
  is drawn by that shape, laid out in the carrier's box (`foldTextCarriers`).
  - Folding into a visible shape that presents nothing is wrong: Word keeps the carrier separate in Theme Picture
    Accent and Theme Picture Alternating Accent.
- **The text box (`dsp:txXfrm`):** the text rectangle of the geometry that holds the text (the shape's preset, or
  a folded carrier's, with the layout's adjustments) over its box.
  - For a quarter-turned shape, the rectangle's centre turns with the shape.
  - Its sides swap only where the text is kept upright. That is `autoTxRot` `upr` (the default), at any quarter
    turn; every cached `sp` with text is upright too. Under `grav` the sides swap only at 180°: measured at 90° and
    270° (Opposing Ideas, Horizontal Multi-Level Hierarchy), not at 180°.
  - Quarter turns only: Word snaps upright text at other angles too (Converging Arrows), not ported.
  - A layout's adjustment `idx n` is the preset's nth (hexagon's second is `vf`). Angles are named in a table,
    since `pie`, `arc` and `blockArc` default some to 0 (Fable).
  - The harness now compares every matched shape's text box with Word's `txXfrm`.
- **Results:**
  - Boxes: the gallery **53 of 229** exact (was 40 exact, with 13 more exact but for hidden carriers); Word's round
    **8 of 158** (was 5); nothing lost.
  - Text boxes in the exact diagrams, within 2 EMU (the text rectangle is evaluated at the box's whole EMU, Word's in
    floats):
    - the gallery: 175 of 179;
    - Word's round: 34 of 34;
    - `cr082-lin`: 231 of 231;
    - `cr082-handedits`: 81 of 81.
  - The gallery's 4 misses:
    - Staggered Process's carrier, whose width the port gets wrong (Word: 0.778 of the node, the port: 0.859);
    - Vertical Action List's `bgOutline` ×3. Its `txXfrm` is the text rectangle of `parentText`, the visible `tx`
      sibling presenting the same point; the port uses its own.
- **The review:** Fable 5.1 reviewed the step twice. It confirmed the translation, the fold and the text rectangle
  from the caches, and found the angle defaults, the `sp` rule and the `moveWith` path's missing text box, all
  applied.
- **Not measured:**
  - a carrier covering two visible shapes of its point;
  - a carrier of a transition's text, which can't fold into its connector, so a labelled arrow would be drawn
    twice: a probe before the connectors' step.

### 13.2 Ground for step 2, the text fit

Word's cached text bodies, in the gallery's 1,370 paragraphs:
- **The node's own paragraph:** level 0, no bullet, line spacing 90%, space after 35%.
- **A child's paragraph:**
  - level 1, a "•" bullet;
  - line spacing 90%, space after 15%;
  - its size round(0.78 × the parent's);
  - its indent the negative of its margin;
  - the margin in 4.5 pt steps by its size: 4.5 pt to 11 pt, 9 pt to 15, 13.5 pt to 19, 18 pt to 27, 22.5 pt to 47.
- **Every paragraph:** a tab stop of 3.5 × the size.
- **The body:** insets are the layout's margins. It is anchored at the centre (686), the top (318) or the bottom
  (88).

The text fit measures the body Word would write, at each candidate size, with phase 2's text layout (`TextBody`).

### 13.3 Step 2: the text fit

What was ported, from ooxml's `text-fit.ts`, `font-groups.ts`, `font-search.ts`, `text-grow.ts`, `node-text.ts` and
`engine-context.ts`, and how it changed:

- **What is measured:** each shape's text as the body Word caches for it (`NodeTextBody`, §13.2), laid out by phase
  2's text layout. ooxml used PowerPoint's advance tables and a line model of its own.
  - `TextBody` is split into a layout pass, which both the measure and the draw use, and a paint pass. The
    chart-render suite is unchanged.
  - The measure gives the text block's height and whether a line overflows its width (a word broken at the edge).
- **Where it is measured:** in the shape's text box (`txXfrm`, §13.1), less the body's insets.
- **The fit:**
  - Whole points, from the node's `primFontSz` down to its `primFontSz` rule.
  - The sizes are resolved together:
    - an `equ` group shares one size;
    - a node capped by `lte` follows its reference once the reference shrinks;
    - nodes of one layout node share one size.
  - An `sp` shape presenting a `tx` shape's point takes that shape's size.
- **The in-layout search:** where a length is a multiple of the font size, the size decides the layout. The
  layout is then searched a point at a time, and a `tx` node that a rule lets grow is as tall as its text.
  - Vertical Bullet List, Vertical Box List, Horizontal Bullet List and Basic Chevron Process draw now. Before,
    they drew nothing.

Five rules found in Word's caches on the way, each scored without loss elsewhere:

1. **A margin stated as another margin follows it once the size is known.** Trapezoid List's `rMarg` is its `lMarg`,
   and `lMarg` is 0.5 × the size. ooxml gave `rMarg` the default 0.56 × the size.
   - `cr082-lin`: the diagrams with every size Word's went from 58 to 67 of 70.
   - Word writes `rIns` 1/8 pt above `lIns` (388938 against 387350 EMU at 61 pt): not modelled.
2. **Custom text (`custT` on the point's `prSet`) keeps the size its runs state, and isn't fitted.** The gallery has
   none; 79% of Word's round carries hand edits.
   - In Word's round, 194 of the 312 shapes compared are custom text. Their sizes are the data's own, which Word
     copies into its cache, so they agree by construction: they show the rule, not the fit. Of the other 118, which
     are fitted, 64 are Word's.
   - Custom text is left out of the shared sizes, from the data: in 8 of the 10 diagrams of Word's round where a
     custom and a plain point share a layout node, Word caches them at different sizes, both ways round
     (`s82-330643255b-01`: custom 20 pt, plain 33; `s82-016cd69daf-01`: 9 and 7).
3. **A point without text is an empty paragraph, which takes its line.** Basic Matrix's empty child is a bullet
   paragraph of its own (`endParaRPr` at 0.78 × the size).
   - The data's run formatting (bold, ...) is kept in the body, as Word keeps it.
4. **A node's own literal `primFontSz` yields to one an ancestor states for it.** Phased Process's `circ1Tx` states
   20 pt, and its ancestor states 65 pt for it by name. Word fits from 65 and caps at `parentText`'s 22.
   - Measured there only: a literal (no `op`) stated for the node's descendants by name. An ancestor's `op="equ"`
     literal is taken alike by analogy: no cached diagram pairs one with a node's own literal.
5. **An unstated margin is 0.56 × the size** (ooxml's, from PowerPoint): Basic Matrix's cached `lIns` is 0.56 × 26 pt.

**The fit criterion is strict:** the text block's height must not exceed the inner height. Two caches sit on the
edge, on opposite sides:
- Basic Venn's 5 lines fit at 24 pt in Word, though our block is 0.006 pt over.
- Descending Block List's single line doesn't fit at 34 pt in Word, though our block is only 0.002 pt over.

No tolerance takes both: 0.01 pt gains the one and loses the other, and 0.1 or 0.5 pt lose more. A Word round of
one text at heights a hundredth of a point apart, for 1 to 5 lines, would settle Word's own rounding.

**Results** (`SmartArtLayoutSpikeTest`, columns 13 to 15 compare each matched shape's first run size with Word's):

| Set | Diagrams with exact boxes whose sizes are all Word's | Shapes' sizes as Word's |
|---|---|---|
| The gallery | 51 of 53 | 322 of 538 |
| Word's cacheless round | 7 of 8 | 258 of 312 (194 custom text, 64 of 118 fitted) |
| `cr082-lin` | 67 of 68 | 228 of 237 |
| `cr082-handedits` | 24 of 27 | 75 of 87 |

- **Boxes:** unchanged where they were exact. 7 gallery diagrams that drew nothing now draw, and 2 more draw all
  their shapes (Accent Process, Vertical Circle List); 10 of Word's round that drew nothing now draw, and one more
  (`list1`) is exact.
- **Text boxes:** unchanged (Word's round's exact diagrams now 43 of 43).
- **The other misses** are mostly in diagrams whose boxes are still wrong (the algorithms not yet ported, or
  geometry).

**Not explained:**

- **`s82-0b2ae5f6ed-02` (Vertical Block List, Word's round):** every box is exact, and `parentText` is fitted at 14
  pt, where Word has 18 on 4 of 8 shapes. The text is Cyrillic in Calibri; Carlito, measuring it, covers Cyrillic.
- **Bubble Picture List's 31 pt.** It fits none of its boxes by our measure (Node One's text needs 100 pt in 72).
  The size comes from somewhere else in the layout.
- **The hand-scaled probes `he3-03`, `-04` and `-05`:** Word is 1 to 2 pt below the fit.
  - In `he3-05` all three nodes are scaled twice as wide, and two single-line paragraphs fit at 31 pt by 1.7 pt.
    Word takes 30.
  - In `he3-03` only node 1 is scaled. Word takes 29 for every node, and its unscaled nodes fit 30.
  - Process2's rules grow `w` up to 4× between its two font rules. A probe round is needed before the rules are
    run in order.
- **Not yet done:**
  - a transition's label isn't sized;
  - the search sizes a custom-text node's geometry at the searched size;
  - Vertical Action List's `bgOutline` is fitted in its own text box, not `parentText`'s (§13.1).

**The review:** Fable 5.1 reviewed the step and found no defect in the code.
- It checked the translation against ooxml's sources, `TextBody`'s split (its drawing unchanged), the five rules
  against the caches, and the numbers against the scoring.
- It found these, all applied:
  - stale or incomplete attribution headers;
  - Word's round's sizes overclaimed, since most are custom text, now counted apart;
  - rule 4's `equ` case unmeasured, now stated;
  - a `moveWith` carrier sizing the text where it isn't a `tx` node, which ooxml doesn't do (now as ooxml);
  - the evidence for leaving custom text out of the shared sizes, now cited.

**Two Word rounds staged** (Jason, 2026-11-19: "do the Fit threshold word round and the Hand-scaled probes";
`build_phase4_fit_probes.py`):
- **`cr082-fit`** (21 jobs, 282 diagrams): a one-node layout whose text box is the frame, with no insets. It holds
  1, 2, 3 or 5 paragraphs, or one with a bulleted child, at 13, 24, 34 and 48 pt. Each frame is our block's
  height plus −0.25 to +0.08 pt, and our engine takes S exactly where the offset is 0 or more. Basic Venn and
  Descending Block List are included as the gallery has them.
- **`cr082-scale`** (5 jobs, 64 diagrams): Vertical Process with `custScaleX` 100% to 300% and `custScaleY` 80% to
  150%, on every node and on node 1 alone, also in a frame 1.5 times as tall. Basic Process is the control. Each
  is run on the gallery's text and with every label "Ag".

### 13.4 Word's rounds cr082-fit and cr082-scale (2026-11-19)

All 30 jobs were silent: 26 probes and 4 controls. Word cached every diagram, and kept the custom layout definition
and every `cust*` attribute. Results are scored with `SmartArtLayoutSpikeTest` after `phase4/docx_to_pptx.py`.

**`cr082-fit`: where Word's fit flips.**
- Basic Venn and Descending Block List, laid out by Word itself, give the gallery's 24 pt and 33 pt. Word agrees
  with the gallery's caches.
- Across the 20 series (1, 2, 3 or 5 paragraphs, or one with a bulleted child, at 13, 24, 34 and 48 pt), Word's
  threshold lies within −0.01 to +0.02 pt of our block.
- In the paragraph series it depends on the size more than on the line count:
  - at 24 pt Word wants our block or a little less (5 paragraphs: 0.005 to 0.01 pt less, as Basic Venn's 5 lines);
  - at 13, 34 and 48 pt it wants 0.005 to 0.01 pt more, and at 13 and 48 pt 0.01 to 0.02 pt more for 3 and 5
    paragraphs.
- The bulleted series differs: 24 and 48 pt want 0.005 to 0.01 pt more, 34 pt our block or up to 0.005 less, and
  13 pt 0 to 0.005 more.
- No rounding of the line pitch, the paragraph spacing, the descent below the last line or the whole block, to
  any unit tried (twips, 1/100 pt, 1/8 to 1/1024 pt, 576 to 2400 dpi; rounded, down or up, separately or
  together), reproduces more than 14 of the 20 intervals. Word's rounding isn't found.
- **Ported:** the text fits where our block plus 0.0075 pt fits (`TextFit.FIT_MARGIN_PT`).
  - 265 of the round's 282 diagrams take Word's size, against 247 under the strict rule.
  - Any margin strictly between 0.005 and 0.01 pt scores the same, since the frames step by 0.005 pt. 0.0075 is the
    middle of that plateau, not a value measured to that precision.
  - Nothing changes in the gallery, Word's cacheless round, `cr082-lin` or `cr082-handedits`.
  - Basic Venn is the case left: our block is 0.006 pt over its inner height, and Word fits it.

**`cr082-scale`: the text under hand scaling.** Every box is exact in 62 of the 64 diagrams, and every text box
(`txXfrm`) too. Word's sizes are ours in 37:
- **Scaled down, ours mostly match.** Ours match in:
  - Vertical Process with every node at `custScaleY` 80% or 90% (both texts, both frames);
  - Basic Process taller or shorter with "Ag";
  - Basic Process narrower with the gallery's text.

  Not in Basic Process narrower with "Ag": as the nodes widen from 80% to 120%, Word's size falls 61, 58, 52, 48,
  and ours is 3 to 4 pt over on the two narrowed boxes.
- **Scaled up, with "Ag", Word's size grows less than the box.** Basic Process with every node taller:

  | | 80% | 90% | 110% | 120% | 150% |
  |---|---|---|---|---|---|
  | Word | 45 | 50 | 56 | 58, 58, 57 | 58, 58, 57 |
  | Ours | 45 | 50 | 62 | 65 | 65 |

  - At 120% the box holds 65 pt by our measure, and 58 pt leaves 17 pt of its 81 pt unused, so the box isn't
    what stops Word.
  - With the gallery's text (it wraps) the misses are 1 pt either way: ours 1 pt over at `custScaleX` 120% and
    `custScaleY` 110%, 120% and 150%, and 1 pt under at `custScaleX` 110% and `custScaleY` 90%.
  - The three nodes have identical boxes, text boxes and text, yet the third is cached at 57 pt (its insets
    follow, 0.3 × 57). So Word's fit under hand scaling isn't a function of the box and the text alone.
- **Vertical Process:**
  - wider nodes (`custScaleX` 200% to 300%, the gallery's text) take 30 pt where we fit 31, and up to 150% they
    match;
  - node 1 alone at 200% or 300% takes 29 pt where we fit 31;
  - taller nodes take 1 to 4 pt less than our fit;
  - in the frame 1.5 times as tall, the misses start at `custScaleX` 150% and `custScaleY` 120%.
- **Tried and dropped:** fitting in the node's box before its hand scale, where the scale enlarges it, gets 39 of
  the 64 against 37.
  - Where the scaled box was over, it undershoots Word by 1 to 10 pt, so Word sits between the two boxes.
  - The exceptions are Basic Process narrowed to 80% and 90% with "Ag", where Word is below both.
  - Not ported.
- **What it suggests:** Word fits once before the hand edits, then lets the size grow only partly into the edited
  box, with some state from node to node.
- **Word's round `cr082-grow`, staged** (Jason, 2026-11-19: "order the Word round to show how far the size grows";
  `build_phase4_fit_probes.py ... grow`). 4 jobs, 44 diagrams, all on Basic Process:
  - `custScaleY` 100% to 150% in 5% steps, on node 1 alone and on every node, with "Ag" (100% is the base of the
    curve, which `cr082-scale` lacked);
  - the same on every node with the gallery's text;
  - `custScaleX` 80% to 120% on every node, with "Ag";
  - node 3 alone at `custScaleY` 120% and 150%.

**The review:** Fable 5.1 checked the margin against a sweep over the 280 probe frames, and every number in this
section against the data. It found three sentences that went past the data, now narrowed: scaled-down sizes
matching, scaled-up sizes growing less with the gallery's text, and the unscaled-box trial's exceptions. It asked
for a 100% base, the gallery's text and the 80% and 90% widths in the next round, all in `cr082-grow`.

### 13.5 Word's round cr082-grow: how far the size grows (2026-11-19)

Jason: "order the Word round to show how far the size grows". All 6 jobs were silent (4 probes and 2 controls),
and every box of the 44 diagrams is exact. Basic Process, every label "Ag" unless said:

| Hand scale | Word's size | Ours | The text box's height (pt) | What it holds by our measure |
|---|---|---|---|---|
| none | 56 | 56 | 96.4 | 56 |
| node 1 alone, `custScaleY` 105% to 150% | 56 | 56 | (the others unscaled) | (the others bind) |
| node 3 alone, `custScaleY` 120%, 150% | 56 | 56 | | |
| every node `custScaleY` 105%, 110% | 56 | 59, 62 | 101.3, 106.1 | 59, 62 |
| every node `custScaleY` 115% to 150% | 58, 58, 57 | 65 | 110.9 to 144.7 | 65 to 84 (the rule caps 65) |
| every node `custScaleX` 80%, 85% | 61 | 65, 64 | 114.7, 109.5 | 67, 64 |
| every node `custScaleX` 90%, 95% | 58, 56 | 61, 58 | 104.9, 100.6 | 61, 58 |
| every node `custScaleX` 105% to 120% | 54, 52, 50, 48 | the same | 92.9 to 83.4 | the same |

With the gallery's text (it wraps), every node `custScaleY` 100% to 150%: Word 19, 19, 20, 21 (115% to 145%), then
22; ours 1 pt over from 105%.

What it shows:
- **A node scaled alone doesn't move the shared size.** Its unscaled siblings bind, as the port has it.
- **Where the layout makes the box smaller, Word fits to it, as we do.** Wider nodes shrink the run, and with it
  every box's height: Word's size falls 56 to 48, and ours is the same.
- **Where the hand scale makes the box taller, Word's size barely follows:**
  - nothing at 105% and 110%;
  - then 58 pt, flat from 115% to 150%, while the box grows from 111 to 145 pt;
  - from 115%, Word's 58 pt is what a 99 to 100.6 pt box would hold; at 105% and 110%, its 56 pt is what the
    unscaled 96.4 pt box holds.
- **Narrower nodes (80% to 95%) get taller through the layout, and Word follows only part of the way:** 56, 58, then
  61 at both 85% and 80%.
- **The third of three identical nodes is again a point lower** (57 pt) at every height from 115%, though its box, text
  box and text are the first two's.

What it doesn't show is where the cap comes from:
- **Word's size here isn't a function of the text box's height.** The same height gives different sizes: 104.9 pt
  (narrower, 90%) gives 58, and 106.1 pt (taller, 110%) gives 56. The third node at 57 would need 97.2 to 98.9 pt,
  beside its siblings' identical boxes.
- It isn't the node's text box, which holds 65 pt or more.
- It isn't the node's own rules: `primFontSz` to 18, `h` up to 1.5 times, `primFontSz` to 5, `h` unbounded.
- It isn't the transition arrows: their `connectorText` is capped at 0.8 × the node's size, not the other way.

Fitting in the box before the hand scale (§13.4) gives 56 pt for every taller node, 2 pt under Word from 115%. For
narrower nodes it doesn't apply, since the X scale changes their height only through the layout. **Not ported:**
the port keeps fitting the hand-scaled box, over Word by up to 8 pt on hand-scaled-up nodes (65 against the third
node's 57). Hand scaling is common in Word's cacheless sample, so this stays open, with these
three rounds as its data.

**The review:** Fable 5.1 checked every size and text-box height against Word's results. It found that "as if the
box were 99.5 pt, whatever its height" went past the data, since Word's size here isn't a function of the box's
height, and that the margin over Word is 8 pt, not 7. Both are corrected, with smaller wording points.

### 13.6 Step 3: snake, cycle, pyra and the hierarchies (2026-11-19)

Jason: "let's do step 3". Ported from ooxml's `alg-snake.ts` and `snake-rule-fit.ts` (`AlgSnake`), `alg-cycle.ts`
(`AlgCycle`), `alg-pyra.ts` (`AlgPyramid`), and `alg-hier.ts`, `hier-measure.ts`, `hier-node-size.ts`, `hier-hang.ts`,
`hier-assistants.ts` and `hier-shape.ts` (`AlgHier`, `HierShape`). `LayoutDriver` runs them, and runs `pyra`'s
accent split after a pyramid's bands are laid out (ooxml's `resolvePost`). An assistant whose manager doesn't head
its rows from the top (a horizontal organization chart) is declined, as in ooxml.

Rules from Word's caches, where ooxml differs:
- **A `snake`'s and a `cycle`'s scale is on `lin`'s bisection grid (§12.1).** ooxml took the exact fit.
  - Basic Block List: the cell is 969/2048 of the snake's reference width, 3905808 EMU after truncation, as Word
    cached it; the exact fit is 3907692. Its height, 0.6 of that, is Word's too.
  - Basic Cycle: the ring item is 548/2048 of the 650 pt its constraints give it (2208857 EMU), Word's to the EMU.
    The ring itself stays at the exact fit: Word's cached centres lie on that ring to 0.003 pt, and on the gridded
    one only to 0.04 pt (Fable's lead). Where the ring would make the item larger than its constraints give it,
    the port keeps ooxml's exact scale; that case isn't measured.
  - With this, Basic Block List ×3 and Basic Bending Process are exact, and Basic Cycle ×3 within 0.004 pt.
  - It moved Picture Grid ×3 0.84 pt and Continuous Cycle ×3 0.18 pt further from Word, in diagrams already 14 pt
    and 59 pt off.
- **A `snake` cell that is a `composite` with an `ar` takes the frame it draws.** Picture Caption List's cell has
  `ar` 0.943 and `h` 1.06 `w`, and Word's pitch is the frame's width plus the gap (0.1 of the unreduced width):
  2578604 + 257968 EMU. Its cells now land at Word's x to the EMU. Their frames' heights still differ by 1150 EMU
  (746 of it in the picture's box): Word's frame is 1.06 × its width tall, not width / `ar` (open). Captioned Pictures and one diagram of Word's round
  became exact with it.
- **A connector's thickness: an arrow is as thick as its head (`hArH`), a connector without heads as its stem
  (`stemThick`, else 0.6 of the size across). Where neither is stated, the size across is across the placing
  algorithm's flow, not across the connector's own line.** This corrects the spike's rule (§12.2, "w for a
  vertical one"), which held for the vertical `lin` alone; Fable's review found the arrowhead and stem cases. Six
  gallery layouts, each to the EMU or within 0.2 pt:
  - Vertical Process (`lin` `fromT`): the transition's `h` is its slot along the flow, its own `w` (0.9 `h`) the size
    across, and its `hArH` is that `w`.
  - Process List (`lin` `fromT`): `hArH` = 2 × 0.25 `h`, 110039 EMU where the slot is 220080. The port drew the slot
    (8.7 pt off); now 0.2 pt.
  - Basic Bending Process (a row `snake`): no `hArH`; the arrow between the lines runs down the page, yet its
    thickness is the `h` (0.62 `w`) of the arrows along them. Basic Cycle: `h` too.
  - Vertical Bending Process (a column `snake`, no heads, no `stemThick`): 0.6 × `h`, 318510 EMU. Numbered Dots
    Vertical (no heads): its `stemThick`, 0.3 `h`.
  - The rule rests on the caches of these six; no Word round has probed it.
  - With it, Basic Cycle ×3 came within 1 pt (before the ring above), Process List within 0.2 pt, and Vertical
    Bending Process draws its two connectors (the layout was declined before this step), 1.6 pt off: their bends
    (`begPts` lists) aren't routed.

Results (`cr082-lin`, `cr082-handedits`, `cr082-fit` and `cr082-scale` unchanged):

| | Exact to the EMU | Was (§13.5) | Declined |
|---|---|---|---|
| The gallery | 76 of 229 | 53 | 0 (was 93) |
| Word's cacheless round | 13 of 158 | 9 | 1 (was 94) |

- **The gallery's 93 newly placed diagrams:** 23 exact, 9 within 1 pt, 24 off, 35 with shapes missing, 2 empty.
  - Exact: Basic Pyramid ×3 and Inverted Pyramid; Meet the Team ×2 and its Card, Card Vertical and Oval forms;
    Text Card Short Line ×2 and its five other forms; Basic Block List ×3; Basic Bending Process; Bending Picture
    Caption List; Captioned Pictures; Icon Circle Label List.
  - **The hierarchies' boxes are right; their connectors are missing.** In 13 of the gallery's 18 hierarchies
    (Hierarchy, Horizontal Hierarchy and Organization Chart ×3 each, Half Circle, Horizontal Multi-Level and
    Horizontal Organization Chart, Picture Organization Chart), every box the port draws is within 0.5 pt of Word's;
    the shapes missing are the elbow connectors. In Word's round, 15 of 55 hierarchies are the same (Organization
    Chart, Hierarchy). The connectors are B's first fix.
  - Labeled Hierarchy and Horizontal Labeled Hierarchy draw nothing. Their `hierChild` sits in a `lin` that sizes it
    in neither direction, so the hierarchy is scaled to nothing. ooxml declines both. Word's rule for a hierarchy
    nested in a `lin` isn't measured (open).
- **Against ooxml's own engine** on the same 93 (phase 4's measurement, its exact path): the port draws the same
  boxes, but closer where the three rules above apply, and Converging and Diverging Radial draw all 7 of Word's
  shapes (ooxml 5). Picture Strips is 11 pt off where ooxml was 183. Two layouts are further from Word than ooxml,
  both far: Square Accent List ×2 (220 pt off, ooxml 166) and Step Up Process (261, ooxml 258). The difference lies
  in parts ported before this step, not traced. Picture Grid and Continuous Cycle moved slightly away with the
  grid (above).
- **Text sizes**, where every box is exact: the gallery 67 of 76 diagrams.
- **Tests:** `SmartArtAlgorithmsTest`, on layouts of its own shaped as the gallery's (the grid; a snake's cells and
  its composite frame, to Picture Caption List's cached EMU; a ring; a pyramid's bands; a root centred over its
  children; a connector's thickness from its head, its stem, a vertical `lin` and a row `snake`).

Not measured, and proposed as Word rounds before the rules are ported:
- the hand edits on `snake`, `cycle`, `pyra` and the hierarchies (§12.5: a round each);
- a hierarchy nested in a `lin` (Labeled Hierarchy);
- the connectors' thickness (`hArH`, `stemThick`, the size across), from caches alone;
- the composite frame's height.

**The review:** Fable 5.1 checked the translation line by line against ooxml's sources (no other difference) and
the departures against Word's caches. It found that the connector rule as first written (across the flow alone)
was contradicted by Process List, Vertical Bending Process and Numbered Dots Vertical, and proposed the head and
stem rule above. It also found that Word's ring is at the exact fit; that the grid had capped a ring item at its
constraint width, which nothing measured (dropped); a spacer's missing size falling back to `sibSp` where ooxml
takes 0; an empty `hierAlign`; Picture Strips' number; and tests that derived their expectations from the output.
All are applied.

### 13.7 Word's round cr082-step3, and the hierarchies' connectors (2026-11-19)

Jason: "do the Word rounds for step 3, then the Hierarchy connectors". One round, `cr082-step3`
(`build_phase4_step3_probes.py`): 9 jobs, 78 diagrams, every one cacheless, all silent (to-vm 401). The hand edits are
on the presentation points Word puts them on, at values from Word's cacheless sample. That sample carries them mostly
on the hierarchies: 9 of 20 Organization Charts, 5 of 11 Hierarchies, every Hierarchy List and Horizontal
Multi-Level Hierarchy. Next come the radial cycles; the pyramids carry none.

| Job | Probes | Within 1 pt when first scored | Now |
|---|---|---|---|
| h1 Organization Chart, `custScaleX`/`Y` | 10 | 1 | 10 |
| h2 Organization Chart, `custLinFact*` | 10 | 0 | 0 |
| h3 Hierarchy, scale and moves | 8 | 0 | 5 |
| c1 Basic Radial, scale and `custRadScale*` | 11 | 0 | 0 |
| c2 Basic Cycle, the same | 6 | 2 | 2 |
| s1 Basic Block List, Vertical Bending Process | 12 | 1 | 1 |
| p1 Basic Pyramid | 4 | 1 | 1 |
| l1 Labeled Hierarchy, generated trees | 8 | 0 | 0 |
| k1 connector layouts of our own | 9 | 4 | 9 |

What it settled, and what is ported:
- **A connector's thickness (k1, nine layouts under `urn:docx4j.org/cr082/k-*`).** A connector's `h` is its size
  across the line, whichever way the line runs. An arrow's box holds its head and its stem: the thicker of `hArH`
  (else `h`) and `stemThick` (else 0.6 `h`). A connector without arrowheads is its stem. This replaces §13.6's rule
  (across the placing algorithm's flow), which held only because Vertical Process states `hArH` = `w`:
  - Vertical Process with `hArH` 0.5 `w`: 27 pt, its `stemThick` 0.6 `w`;
  - with no `hArH`: 50 pt, its `h`;
  - with no arrowheads and no `stemThick`: 30 pt, 0.6 `h`;
  - Basic Bending Process and Basic Cycle with `hArH` 0.5 `h`: their default stem, 0.6 `h`.
- **A hand-scaled shape in a composite is scaled about its centre (h1, h3), and a node that `moveWith`s it
  follows it.** A follower inside its leader keeps its place on it, scaled with it: Organization Chart's
  `rootConnector` inside `rootText`, so the hanging line leaves 0.1 of the scaled width in. A follower reaching
  outside its leader moves as the leader's top left does, keeping its offset: Hierarchy's background behind its
  text. Both scale as the leader does. The split rests on these two layouts; each rule alone breaks the other
  (a survey Organization Chart with 25 scaled nodes, or four Hierarchy probes).
  - A hierarchy whose node has a hand-scaled shape measures and packs it by what it draws. A report scaled 150%
    wide pushes its row apart by its growth; one scaled taller keeps its row's top and drops its subtree; a shrunk
    one keeps its row's top, and the tree narrows around it. The tree is then fitted to the frame as before.
  - All 10 Organization Chart probes are within 0.1 pt (0.0925), the control's own residual being 0.06. Hierarchy's
    scale probes: 4 of 4 within 0.13 pt.
  - Not in a `snake`'s cells, which the snake doesn't yet measure scaled (Vertical Bending Process got worse, so
    it's left out).
  - In Word's cacheless round, 3 diagrams became exact (Horizontal Bullet List, Basic Matrix, Vertical Process 5:
    composites with hand-scaled children), and three Organization Charts came within 1 pt. Elsewhere, Basic List
    (vList4) and Up Arrow (arrow2) agree with the centre scaling; their remaining error is the moves.
- **The hierarchies' connectors (`dim` 1D).** Word caches each as a `custGeom` polyline, and the port now routes it:
  - from the source's `begPts` to the destination's `endPts`, of those listed the nearest pair;
  - straight, or for `connRout` `bend` at right angles: leaving and arriving along each point's way out, two
    parallel ends bent halfway across the gap between the two hierarchy nodes' drawn extents (their visible
    shapes; Hierarchy: its background and offset text box together, not the background alone), a manager's
    assistant band counting as above the gap for a report below it (two survey Organization Charts);
  - a straight line of no extent across is cached in a box 0.1 inch (91440 EMU) across, the line down its middle.
  - Only between hierarchy nodes: 1D lines elsewhere (Basic Radial, Block Cycle, Sub-Step Process, Repeating
    Bending Process) aren't measured and stay undrawn.
  - The harness now compares each line's points with Word's path.
  - Organization Chart ×3, Hierarchy ×3, Horizontal Organization Chart and Horizontal Multi-Level Hierarchy now
    have every shape within 1 pt (Organization Chart within 0.16 pt). The table below counts both changes.

| Within 1 pt (exact to the EMU) | §13.6 | Now |
|---|---|---|
| The gallery | 96 (76) | 105 (76) |
| Word's cacheless round | 18 (13) | 41 (16) |

`cr082-lin`, `-handedits`, `-fit` and `-scale` are unchanged. Tests: `SmartArtAlgorithmsTest` (connector thickness
as k1; a hierarchy's elbow lines and straight drop; a hand-scaled report).

Not yet ported, with the round's data in hand:
- **Moves (h2, h3):** `custLinFactNeighborX`/`Y` and `custLinFactX`/`Y` on hierarchy nodes; Word's cacheless round
  carries them on 9 of 20 Organization Charts. Read from h2: the node alone moves (not its subtree), by the fraction
  of its own width or height, either form, kept inside the frame.
- **The cycles (c1, c2):** `custScaleX`/`Y` on a spoke, and `custRadScaleRad`/`custRadScaleInc`. Basic Radial's
  control is itself 69 pt off; its hub and spokes are wrong before any edit.
- **The snakes (s1) and the pyramid (p1):** a scaled cell, or a scaled band.
- **Labeled Hierarchy (l1):** Word's layouts of 1 to 3 top nodes, for the hierarchy nested in a `lin`.
- **Horizontal Hierarchy:** Word caches a straight diagonal 1D line as a horizontal path of its length, turned to
  the line's angle; its box across is the connector's own `h` (60908 EMU in flat3, 38481 in hier5, 28067 in hier8),
  not a constant. Not ported.
- Smaller: a 1D line skips the `connDist`-relative constraints the 2D path applies; a quarter-turned 1D shape's
  path would be misplaced (no layout has one).

**The review:** Fable 5.1 checked the rules against the round's caches and the numbers against the score files. It
found the drawn-extent packing applied to every overhanging composite, not only a hand-scaled one (Name and Title
Organization Chart got worse; now gated); the hand scale reaching a snake's cells (now excluded); the bend ignoring
an assistant band (now counted); 1D routing drawing unmeasured lines outside hierarchies (now gated); and text points,
all applied. The `moveWith` split above came after it, from Hierarchy's probes.

### 13.8 The hierarchies' moves (2026-11-19)

Jason: "port the hierarchy moves". From §13.7's round, h2 (Organization Chart, edits on a report's and the
manager's `rootText`) and h3 (Hierarchy, on `text2` and `text3`), read against the unedited Organization Chart
(h1-01; h2 has no control of its own) and h3-01:

- **The node alone moves**, by the edit's fraction of its own width (`X`) or height (`Y`); `custLinFactNeighborX`/`Y`
  and `custLinFactX`/`Y` alike. Organization Chart's report, 208.28 × 104.14 pt: `NeighborX` 50% +104.14, 100%
  +208.28, `NeighborY` ±50% ±52.07, `X` and `Y` 30% +62.48, +31.24, `custLinFactX` 50% +104.14, `custLinFactY` 50%
  +52.07. Hierarchy's: `NeighborX` 50% +77.12 (0.5 × 154.25), `NeighborY` 50% +48.97 (0.5 × 97.95), a third-level
  node's `NeighborX` −50% −77.12. Every node in these two layouts is the size of its neighbours, so they don't
  tell its own size from a neighbour's; Basic Pyramid does (§13.9). That a hand-scaled node moves by its
  unscaled size, both forms summed, rests on two survey diagrams now exact: s82-118bd487de-01 (Vertical Picture
  List, `custScaleX` 59.9% with `NeighborX` −19.7%; by the scaled box it would be 40% short) and
  s82-0b2ae5f6ed-08 (Opposing Ideas, `custScaleX` 146% with `custLinFactX` −35.9% and `NeighborX` −100%); and on
  §13.9's m1.
- Nothing else is laid out again: the report's own report stays where it was, as do its neighbours, and a moved
  manager leaves its reports. A sibling that `moveWith`s it (Hierarchy's background) follows by as much.
- It stays inside the frame: `NeighborX` −50% from x 68.81 stops at 0.00. The frame, not the hierarchy's box: in
  s82-18dd367838-01 (Hierarchy) the root, moved up 72.50 pt from y 68.72, stops at 0.00 where the hierarchy's box
  starts at 60.08, and its background, following by the same 68.72, ends 8.64 pt above the frame.
- **Its lines follow.** The line from its manager to it, and from it to its reports, are routed to where it is now:
  - a bend between rows keeps its distance from the moved node: Organization Chart's down by 52.07, the bend by
    52.07; Hierarchy's by 48.97 and 48.97. Halfway across the gap between the drawn extents where they were packed,
    then moved with the destination. A moved source's move isn't followed: s82-18dd367838-01's root moved up,
    its three reports' bends at the packed 128.26 plus each report's own move (−22.18, −17.91, −52.03); a source
    moved down past the bend is §13.9's;
  - a right-angled route that would leave a point against its way out, or arrive against its way in, is drawn
    straight: a report moved right past its child's side (Organization Chart's hanging line, from 0.1 of the
    report's width in, going straight to the child's left or right side, whichever is nearer), and a report moved
    up above its manager's bottom (the line straight from the manager's bottom to the report's top);
  - a line shorter than 0.1 inch across keeps the 0.1 inch box of §13.7, from 3.6 pt before its top or left end:
    Hierarchy's drop to a report its manager was moved onto (4.11 pt long, box 7.2 pt from 3.6 pt above the line's
    top), the path's far end outside the box. Also a survey Organization Chart's 4.3 pt elbow, and
    s82-18dd367838-01's legs of 6.82 and 2.56 pt across (the lesser end its begin in one, its end in the other).

Ported: `AlgComposite.handMoves`, a pass over the laid-out tree before the connectors, for a composite's children
(a `lin`'s have their own rule, §12.2), by the node's size before any hand scale; `AlgConnector.route1D` (the bend's
extents where packed, plus the destination's move; `bendable`; the short-line box). The moves in composites
outside hierarchies follow the same rule: Vertical Picture List (vList4) and Upward Arrow (arrow2), which §13.7
found off by exactly the move (calling them Basic List and Up Arrow), are now exact.

| Within 1 pt (exact to the EMU) | §13.7 | Now |
|---|---|---|
| The gallery | 105 (76) | 105 (76) |
| Word's cacheless round | 41 (16) | 54 (23) |
| h2 Organization Chart, moves | 0 of 10 | 10 of 10 |
| h3 Hierarchy, scale and moves | 5 of 8 | 8 of 8 |

In Word's cacheless round, exact now: Opposing Ideas, Vertical Picture List ×2, Staggered Process (vProcess5, which
§13.7 called Vertical Process 5), Upward Arrow, Segmented Process ×2 (one was within 1 pt); within 1 pt now:
Organization Chart ×4, Hierarchy ×2, Vertical Picture List. Nothing got worse in any set;
`cr082-lin`, `-handedits`, `-fit` and `-scale` are unchanged. Those Organization Charts and Hierarchies are left up
to 0.42 pt off; the residuals aren't traced. Test: `SmartArtAlgorithmsTest` (`hierarchyHandMoves`).

What this round left unmeasured (a moved manager's bend, the frame's right and bottom edges, a hand-scaled node
moved in a hierarchy, moves in snakes, cycles and pyramids) is §13.9's round.

**The review:** Fable 5.1 checked every rule above against the caches and the counts against the score files. It
found a bend that would land outside the line's ends drawn as a retrograde elbow (a source moved toward its
reports past the bend): §13.9 measured it and the bend is now held between the ends. Its other points are applied
above: the own-size evidence, the frame clamp and moved source in s82-18dd367838-01, the short-line wording, and a
stronger test (a hand-scaled node, a follower, the nodes that stay). Two are left as notes: `moveWith` is followed
among siblings only (Organization Chart's assistant connector names the manager's text in another composite; it
draws nothing), and a snake cell's children are moved though not hand-scaled (unmeasured).

### 13.9 Word's round cr082-moves (2026-11-19)

Jason: "let's do another round which covers those things". Round `cr082-moves` (`build_phase4_moves_probes.py`):
4 jobs, 50 diagrams, all cacheless, all silent (to-vm 403). Each layout's first diagram is its control, except the
snakes', which are cr082-step3's s1.

| Job | Probes | Within 1 pt, §13.8's port | Now |
|---|---|---|---|
| m1 Organization Chart | 16 | 13 | 16 |
| m2 Hierarchy | 10 | 10 | 10 |
| m3 Horizontal Organization Chart / Horizontal Hierarchy | 5 / 4 | 5 / 0 | 5 / 0 |
| m4 Basic Cycle / Radial / Pyramid | 4 / 4 / 3 | 4 / 0 / 3 | 4 / 0 / 3 |
| m4 Basic Block List / Vertical Bending Process | 2 / 2 | 0 / 0 | 1 / 0 |

What it showed:
- **A source moved past the bend (m1-02, -05):** the manager moved down 31.24 pt, its bottom at 135.43, below the
  packed bend at 126.06. Word holds the bend at the manager's bottom and drops the leg of no length: the line runs
  across, then down (three points). With the report moved too (m1-06) the bend follows the report, as in §13.8.
  Ported: the bend held between the line's ends, a repeated point dropped. Its mirror is unmeasured: a report moved
  up by more than half the gap but less than the whole (Organization Chart `NeighborY` −21% to −42%; the round has
  −20%, its bend still inside, and −50%, straight) now bends at the manager's bottom, as m1-02.
- **The frame holds it on every side:** Node Four pushed right stops at the right edge (x 441.72 = 650 − 208.28),
  Node Three pushed 300% down at the bottom (y 295.86), the manager pushed up at the top (0.00, from 0.05), and Node
  Four, already at the bottom, moves only the 0.05 pt to the edge. The manager moved below its reports' top (m1-03) gets straight lines up to them.
- **A hand-scaled node moves by its unscaled size** in a hierarchy too: 150% wide with `NeighborX` 50% moves 104.14
  from where the scale alone puts it (0.5 × 208.28), 80% wide with `custLinFactX` 50% the same, 150% tall with
  `NeighborY` 50% 46.07 (0.5 × 92.14, the tree's refitted unscaled height); scaled 150% and pushed −100%, it stops
  at 0.00. Already so in §13.8's port.
- **Own size, not a neighbour's:** Basic Pyramid's top band (147.33 wide over a band of 294.67) moves 44.20 for
  `NeighborX` 30%, 0.3 of its own width; band 2 `NeighborY` 50% moves 66.67 (0.5 × 133.33). Already exact.
- **Snakes move their nodes the same way:** Basic Block List's node 1 `NeighborX`/`Y` 50% (s1-06, -07) +153.77
  and +92.26, half its own 307.54 × 184.53; node 2 `custLinFactX` 50% stops at the right edge (+2.08). Ported (a
  snake's children were not moved). Vertical Bending Process's nodes, in composites, already moved right; its
  arrows are off as in its control.
- **A cycle's nodes don't move:** Basic Cycle ignores `NeighborX`, `NeighborY` and `custLinFactX` on its nodes
  (Word's boxes as the control's). Already so: a cycle's children aren't moved.
- Not ported: Basic Radial's hub moved 105.02 for `NeighborX` 30% (0.78 of its 134.46; spokes' moves ignored),
  read when the radial's own layout is right (its control is 69 pt off); Horizontal Hierarchy (control off, §13.7's
  rotated lines); a snake cell scaled (m4-13, the snake refits; §13.6's open item).

`cr082-step3` gains s1-06 and s1-07 (exact); the gallery, Word's cacheless round, `cr082-lin`, `-handedits`, `-fit`
and `-scale` are unchanged. Test: `hierarchyHandMoves` (the bend held at a manager moved down, the right edge, a
hand-scaled node).

### 13.10 Horizontal Hierarchy's lines, and Labeled Hierarchy (2026-11-19)

Jason: "let's address those 4 candidates in whatever order makes the most sense to you". These two first: the rule
for the first was half known from §13.7, the second had one blocking defect.

**Horizontal Hierarchy.** Its 1D connector has no `connRout` (straight) and states its own `h` (5 mm). Word caches
such a line as a horizontal line down the middle of a box as long as the line and `h` thick, turned about its
centre to the line's angle: path (0, h/2) to (L, h/2), `rot` the angle from begin to end. In a hierarchy `h` scales
as the tree was fitted to the frame (5 mm × 0.2136 = 38452 EMU in hier5, 60908 in flat3, 28125 in hier8, as
§13.7 read). A line drawn level takes the same box, not §13.7's 0.1 inch one (`connRout bend` lines keep that).
Basic Radial's spokes are cached the same way (`rot` 270, 30, 150; §13.11). Its text nodes sit under `hierRoot`
itself, not in a composite; Word moves them by their own size as the others (round cr082-moves, m3: `NeighborX`
50% +0.5 w, `NeighborY` 50% +0.5 h, the root's `NeighborX` 30% +0.3 w), so a `hierRoot`'s children join the moved
ones. Ported: `AlgConnector.straightLine`, `LayoutNode.hierScale` (set by `AlgHier.placeScaled`), `hierRoot` in
`AlgComposite.MOVED_BY_OWN_SIZE`. The gallery's three within 1 pt (hier8 exact), m3's four Horizontal Hierarchy
probes within 1 pt. The survey's two are still off, by their hand-scaled nodes' packing.

**Labeled Hierarchy** (and Horizontal Labeled Hierarchy). The first top node's tree is a `hierChild` inside a `lin`
(hierFlow); the other top nodes are background bands in a second `lin` (bgShapesFlow, `forEach st="2"`). The
port drew it empty: the `lin` saw no size for the tree. Word's caches:
- The `lin` fits the tree's natural size (every node at the size its ancestors state, unscaled) with its usual
  bisection, both axes alike, limited along or across the flow: level1Shape 157.74 pt = 650 × 994/4096 (the
  gallery's hier5, height-limited), 249.78 = 650 × 1574/4096 (l1-02), 192.02 = 650 × 1210/4096 (l1-04,
  width-limited, with firstBuf scaled with it), 599.85 = 650 × 3780/4096 (l1-06, one node).
- With a band (l1-04), the composite above them (mainComposite, `vertAlign mid`) centres what its children draw,
  not their boxes, which fill the frame: band and tree together 39.99 pt down. Without one (hier5, l1-01, -02, -03,
  -06) the tree's 0.2 pt off the top is its own centring in its box. Only this vertical case is measured; taken as
  Labeled Hierarchy's rule, not a composite's in general.
- A band is 1.2 × the tree's level height as fitted (153.61 = 1.2 × 128.01), its spacer the scaled `sp`: the
  mainComposite's `op="equ"` constraints read the level node as laid out. The band's composite declares `userA`
  with a bare constraint, which doesn't override the value set from above.
Ported: `AlgLinear.measure` scales a run holding a hierarchy whole (`AlgHier.naturalSize`), cross-limited;
`AlgComposite.alignDrawn` re-aligns, after layout, a composite holding a `lin` that holds a hierarchy by what its
subtree draws (first written for any composite holding a `lin`, it moved eight other layouts by a constant: Numbered
Dots, Small Dots and Bullet Timeline, whose dots are the only visible shapes in their `lin`; Fable's review found
it, the gate keeps them where they were); `Constraints.refreshFromPlaced` re-applies an ancestor's `op="equ"`
constraints whose reference is laid out at another size (and those after them in its list) before a node is laid
out; a bare `user*` constraint is a declaration. The refresh changes only Labeled Hierarchy among the 105 gallery
files carrying such constraints (a geometry value it refreshes on a node its parent has placed is overwritten by
that node's own evaluation, so it reaches deeper descendants and non-geometry types). Unmeasured: a hand-scaled or
text-grown reference now carries its size to deeper descendants (Labeled Hierarchy's bands would follow a
`custScaleY` on level1Shape). The gallery's two and l1-01, -02, -03, -04, -06, -07 within 0.01 pt or exact (were empty). Not yet:
three top nodes (l1-05: Word shrinks the bands to the frame, 184.11 where 1.2 × the level is 187.96, and fits the
tree 0.2 pt smaller than our grid scale), and Horizontal Labeled Hierarchy's band (l1-08: Word leaves it at the left
of its composite, which states no alignment, where the port centres it as every other composite; one probe).

| Within 1 pt (exact to the EMU) | §13.9 | Now |
|---|---|---|
| The gallery | 105 (76) | 110 (78) |
| Word's cacheless round | 54 (23) | 54 (23) |
| `cr082-step3` | 43 (12) | 49 (13) |
| `cr082-moves` | 39 (4) | 43 (4) |

The declaration rule, not the refresh, is what moves three layouts outside the family: a bare `userT`/`userP`/
`userD` no longer zeroes a value set from above, so Continuous Arrow Process (gallery 3 to 6 shapes, nearer; the
survey's s82-016cd69daf-01 6 shapes, its new ones farther) and Spiral Picture (8 to 20 shapes, the new ones up to
261 pt off; summed error up) draw what Word draws, not yet where. Three survey Labeled Hierarchies draw (were
empty), still off; s82-263fd318d6-01's 61 shapes far off. The straight-line rule also redraws Horizontal Multi-Level
Hierarchy's survey lines (s82-0b2ae5f6ed-09 to -14, s82-50c0711da2-01: 2-point paths, boxes L × h; some nearer,
some farther; those layouts are off by their packing). Gated by a per-shape mover comparison
(`movers.py`: every file whose summed shape error changed, not only its status), nothing else moved;
`cr082-lin`, `-handedits`, `-fit` and `-scale` unchanged. Tests: `SmartArtAlgorithmsTest`
(`hierarchyStraightLines`, `hierarchyInALin`, `bareUserVariableIsADeclaration`); the refresh rests on l1-04.

### 13.11 The cycles: Basic Radial's layout, and the rings' hand edits (2026-11-19)

**Basic Radial.** Unedited, it was 69 pt off. The port, after ooxml, sized the hub to whatever cleared the ring,
where Word sizes it by its constraints: the hub at the cycle's width, every spoke `equ` to it (Radial Cycle: 0.7 of
it), `sp` and `sibSp` 0.3 of a spoke. Word's caches (the gallery, c1-01, five survey files, Radial Cycle ×3): the
spokes' centres lie at the hub's and a spoke's half widths plus `sp` from the hub's centre (r / d 1.3002 to
1.3019 in Basic Radial, gap 0.3008 to 0.3029 of d in Radial Cycle), or, where more, at the chord of a spoke's width
and `sibSp` between neighbours (eight spokes); the whole fitted to the frame by one scale and centred. Ported
(`AlgCycle.arrangeRadial`, for a hub and items whose constraints size them): the ring at the exact fit, the items
on the bisection grid of their size, as the plain ring (§13.6); a port choice, not a reading: Word's radius
(175.026) is neither the exact fit's (176.27) nor 1.3 of its items (174.80), and the port's r / d (1.3006) lies
inside the measured range. The spokes are 1D straight lines with `auto` ends:
drawn now, from edge to edge on the line through the centres, cached as §13.10's straight lines, their 5 mm `h`
scaled with the ring (2.93 pt = 14.17 × 0.2069).

The sizes leave a residue. In four caches (the gallery's, Word's own c1-01, two survey files) the items are 127/128
of the grid size, exactly (Basic Radial's d = 650 × 854/4096 × 127/128 = 134.4636); in three (Radial Cycle flat3,
two survey files) they are on the grid. Applying 127/128 takes the first four within 0.13 pt and puts the other
three 1.4 to 1.5 pt off; what selects it isn't found, so it isn't ported. Basic Radial (gallery, c1) is 1.6 pt off,
Radial Cycle hier5/hier8 still off (their own structure), four of the survey's nine within 1 pt (were all short of
shapes).

**The rings' hand edits** (Word's round cr082-step3: c1 on Basic Radial, c2 on Basic Cycle; read against c1-01 and
c2-01):
- `custScaleX`/`Y` on an item (a spoke, the hub, a Basic Cycle node): it scales about its centre, and the drawing
  is centred in the frame again, not refitted: a spoke 150% tall (c1-03) grows 33.62 above, and everything drops
  16.81, half of it; 80% (c1-04) the reverse; every spoke 120% (c1-05) grows about its centre, nothing else
  moving; the hub 150% (c1-11) likewise. Basic Cycle's node 150% (c2-02): the same.
- `custRadScaleRad` moves the item's centre along its radius from the ring's centre by the factor, held inside the
  frame, nothing else moving and nothing centred again: 80% (c1-07) +35.01 = 0.2 × 175.03; 120% (c1-06) stops at
  the top; every spoke 120% (c1-08) at the top and bottom; Basic Cycle's 120% at the top (c2-04), 80% on every
  node (c2-05) inward.
- Ported, both: `AlgCycle.handEdits`. Basic Cycle c2-02, -04, -05 within 0.01 pt (c2-02 and -05 were off, c2-04
  within 1 pt); Basic Radial's edits
  follow Word's to its base residue.
- Not ported: `custRadScaleInc` (c1-09, -10, c2-06: the item doesn't move round the ring as a fraction of the step
  would; its distance from the centre changes too); every Basic Cycle node 80% (c2-03, each 8.70 pt further right
  and down than about its centre); the hub moved (round cr082-moves m4-08: `NeighborX` 30% moves it 105.02 =
  0.3 × 2r, one probe); a spoke's moves are ignored, as Basic Cycle's (m4).

| Within 1 pt (exact to the EMU) | §13.10 | Now |
|---|---|---|
| The gallery | 110 (78) | 110 (78) |
| Word's cacheless round | 54 (23) | 58 (23) |
| `cr082-step3` | 49 (13) | 51 (13) |
| `cr082-moves` | 43 (4) | 43 (4) |

Every Basic Radial now draws all its shapes (were short: the gallery's, c1's eleven, m4's four, the survey's nine).
Nothing got worse; `cr082-lin`, `-handedits`, `-fit` and `-scale` unchanged. Test: `radialHubAndSpokes`.

### 13.12 Hand scale in snakes and pyramids (2026-11-19)

From §13.7's round: s1 (Basic Block List, Vertical Bending Process) and p1 (Basic Pyramid), plus cr082-moves m4.

**Snakes** (Basic Block List; read against s1-01):
- A hand-scaled cell enters the flow at its scaled size, and a line breaks where the next cell no longer fits:
  one node 150% wide (s1-02) sits alone on the first line, 461.32 pt wide, centred, the other two under it.
- A line is as tall as its tallest cell, the cells centred across it (s1-03: one node 150% tall, the line 224.80,
  its neighbour 37.46 pt down in it), and each line is centred along the grid.
- The base size is the largest on the bisection grid that fits so: 969/2048 of the width with one node 150% wide
  (the control's, unchanged), 818/2048 with every node 120%, 663/2048 with every node 150% tall, 787/2048 with
  one node 150% tall: all four, worked from these rules, are Word's.
- Ported (`AlgSnake.arrangeScaled`, only where a cell is hand-scaled and no transition between cells draws, since
  it places none; unedited snakes keep §13.6's grid): s1-02 to
  -05 and m4-13 (scaled and moved) exact to the EMU; two survey Basic Block Lists exact (were off).
- Not ported: Vertical Bending Process, whose scaled node is inside a composite cell and refits the cell
  (s1-09 to -11; its unedited arrows are themselves 1.6 pt off); `grDir` other than `tL` with scaled cells is laid
  out from the top left.

**Basic Pyramid** (read against p1-01):
- A band's level `custScaleY` gives it that many shares of the height, the others one each (p1-03, band 2 150%:
  114.29, 171.43, 114.29 = 400), and every band's wide edge is where its bottom falls on the triangle (band 1
  126.29 = 442 × 114.29 / 400, band 2 315.71).
- A level's `custScaleX` scales it about its centre (p1-02, band 1 80%: 117.87 wide, centre still 221.00); where
  that takes the pyramid past the node's left edge, everything moves right to start there again (p1-04, every
  band 120%: +44.20; the bottom band 530.40 wide from 0).
- The accent starts at the level's right edge in by half the triangle's step (73.67; 206.27 in p1-02, 279.93 and
  456.73 in p1-04), and still reaches the node's right edge.
- Ported (`AlgPyramid.arrange`, `accentSplit`, `alignLeft`): p1-02, -03, -04 exact (were off). Unmeasured:
  every band shrunk (the pyramid would stay at the left edge: the realignment only undoes an overflow), and a
  taller band that carries an accent (the port gives the accent the base band height, centred in the share).

| Within 1 pt (exact to the EMU) | §13.11 | Now |
|---|---|---|
| The gallery | 110 (78) | 110 (78) |
| Word's cacheless round | 58 (23) | 60 (25) |
| `cr082-step3` | 51 (13) | 58 (20) |
| `cr082-moves` | 43 (4) | 44 (5) |

Gated by `movers.py` against §13.11's state: 10 files better, none worse. Tests: `snakeHandScaledCell`,
`pyramidHandScaledBand`.

### 13.13 Word's round cr082-radial: the radial's residue and the hub move (2026-11-19)

Jason: "stage the Word round for the radial residue and hub move". Round `cr082-radial`
(`build_phase4_radial_probes.py`): 4 jobs, 38 diagrams, all cacheless, all silent (to-vm 405). r1: Basic Radial with
2 to 8 spokes (short labels) at 650 × 400 pt, 3 spokes with long labels, the gallery's data; r2: 3 spokes at five
other frames, 4 spokes at the gallery's and the two survey frames, 8 at 432 × 432; r3: Radial Cycle; r4: the hub's
moves.

**The hub move** (r4, against r4-01): the hub's `custLinFactNeighborX` 10, 30, 50, −30 % moves it +35.01, +105.02,
+175.03, −105.02 pt: the fraction of the ring's diameter, 2r = 350.05. `custLinFactX` 30 % the same; `Y` the same
(`NeighborY` −30 % −105.02; +30 % stops at the frame's bottom, held inside it as §13.8's moves are). It is the ring
as laid out, before edits: with every spoke's `custRadScaleRad` 80 % (r4-10) and with the hub 150 % wide (r4-12)
the move is still 105.02; in a 400 × 400 frame (r4-14) 0.3 × 317.53, its 2r. The spokes don't move. Where the hub
then overlaps a spoke, Word still draws the line between their edges on the centre line, running backwards (r4-03:
`rot` 241.98, 35.33 pt long). Ported: `AlgCycle.handEdits` (the hub's move, by the ring's radius as placed) and
`AlgConnector.centreLine` (an overlap drawn backwards). All fifteen r4 probes now sit at their control's residue
(were seven short of shapes); m4-08 likewise.

**The residue is not one rule.** Word's item size against the port's (the bisection grid of the exact fit):
- one grid step below it, in seven: 2, 4, 6, 7, 8 spokes at 650 × 400 (699, 699, 699, 654, 572 / 4096 where the
  port has 700, 700, 700, 655, 573), 3 spokes at 300 × 200 and 900 × 300, 8 at 432 × 432;
- on it, in one: 4 spokes at 432 × 410.62 (1080/4096, as the survey file);
- 127/128 of it, in five: 3 spokes at 650 × 400 (with long labels too: the text doesn't decide it), 400 × 400,
  400 × 650 and 432 × 410.62, 4 spokes at 174.75 × 132; and 5 spokes at 127/128 of a step below.
- The ring's radius is a little over the rule's in every case (by 0.003 pt where the spokes lie on the axes, up
  to 0.31 pt), varying as the size's offset does.
None of spoke count, the limiting axis, the frame's size or the label length separates the groups, nor the exact
fit's offset above the grid value (interleaved across the groups). What does separate them (Fable's review): the
drawing's fill of its limiting side falls in two clean bands, 0.9983 to 0.9992 for every one-below and on-grid
case and 0.9919 to 0.9925 for every 127/128 one. So the 127/128 is a second shrink of about 1/128 after a fit
that already left about 0.1 % slack, not another quantisation. Its trigger isn't the grid value overflowing once
Word's radius excess is added (3 spokes at 854/4096 would overflow, 4 at 700/4096 wouldn't, and both are shrunk
or stepped down). The hub-to-spoke gap is on no grid (852.03/4096 of its natural 0.3 W for 3 spokes), so Word's
radius isn't 1.3 × a quantised size: its positions come from something other than the item size. A sweep would
show where the regime flips: 4 spokes, whose three frames gave all three outcomes, over a fine range of frames,
and 3 spokes at 650 × H for H 395 to 405 pt. A step down for
every case was tried: closer in every other file, farther in the two on the grid (2837716c48-01 and r2-07); not
ported. The residue stays: 1.5 to 1.7 pt in the 127/128 group, under 0.5 pt in the others; 11 of r1 and r2's 18 within 1 pt.

Radial Cycle (r3) is still short of shapes: its own structure (oneComp, dummy nodes) isn't the radial path's.
Radial List now draws its three lines, which Word draws, but its layout is far off (its hub circle 650 pt wide),
so they are too (the gallery file's summed error up). Otherwise nothing worse; the sets of §13.12 unchanged.
Test: `radialHubAndSpokes` (the hub's move, both forms).

### 13.14 Word's round cr082-radial2: the residue's sweep (2026-11-19)

Jason: "let's do another word round on the residue". Round `cr082-radial2` (`build_phase4_radial2_probes.py`):
3 jobs, 34 cacheless Basic Radials, all silent (to-vm 407), only the frame varied: s1, 4 spokes at 650 × H for H
380 to 420 pt in 2.5 pt steps; s2, 3 spokes at 650 × H for H 395 to 405 in 1 pt steps; s3, 4 spokes at
174.75 × 132 (127/128 in §13.13) scaled 1, 1.5, 2, 2.5, 3 and 4 times. Every probe height-limited.

What it settles:
- **The proportion decides, not the size or the text.** s3's six frames, the same shape from 132 to 528 pt tall,
  all come out 127/128 of the grid, while their font sizes run from 9/13 to 37/53 pt.
- **Two stages.** Word's item size is always the grid value (k/4096 of the width, k the floor of the exact fit) or
  one step below it, and then either kept or multiplied by 127/128: s2-03 is one step below and then 127/128 of
  that (840.38 = 847 × 127/128). One exception: s2-04 (H 398) is 843.196/4096, neither 850 nor 849 × 127/128 (by
  329 EMU), and alone in s2 its radius has no excess over 1.3 × its size.
- **What stage two is** (Fable's review): in every 127/128 case the drawing is, to within 0.1 pt, the size of the
  previous, 2.5 pt shorter probe's: it didn't grow with the frame, only its items shrank. Undone (× 128/127), it
  would overflow the frame by 0.02 to 0.21 pt in five of s1's six and fit by 26 EMU in the sixth, where every
  other drawing has 1907 to 4205 EMU to spare each side. So: where stage one's layout doesn't fit, everything is
  multiplied by 127/128. The open question is stage one's radius: it isn't 1.3 × the item size but sits above it
  by 0.02 to 0.23 grid steps in the on cases, up to 0.82 in the one-below and 0.79 to 1.33 in the 127/128, an excess
  that scales with the frame (s3), so geometric, not rounding. A bisection on the size with a constant excess
  doesn't reproduce the choices (s1-09 would fit at 700, Word 699).
- **The pattern along the sweep** (s1, the exact fit's k and Word's outcome; −1 one step below, on, 127 the
  127/128): 665.16 −1, 669.54 127, 673.92 on, 678.29 −1, 682.67 127, 687.04 −1, 691.42 127, 695.80 on, 700.17 −1,
  704.55 on, 708.92 127, 713.30 −1, 717.68 127, 722.05 −1, 726.43 127, 730.80 on, 735.18 −1. s2 (3 spokes): 127 from
  843.77 to 858.72 (848.04 −1 then 127), on at 860.85 and 862.99, −1 at 865.13. Quasi-periodic, about two grid
  steps; not a function of the exact fit's offset above the grid (offset 0.54 gives 127 at 669.54 and on at 704.55;
  0.92 gives on at 673.92 and 127 at 708.92).
- The fill of the frame's height separates the outcomes as §13.13 found: 0.9918 to 0.9927 for 127, 0.9983 to
  0.9993 for the others.

Ruled out as the selector (with Fable's review): the exact fit's offset above the grid; k mod 2, 4, 8; the frame's
height in pixels or twips; a bisection stopping at 1/128 or topped at the exact fit; the spoke gap or radius on a
dyadic, 1/8 pt or pixel grid; the text. Not ported: the port keeps the grid value (within 0.5 pt of Word's for the
−1 and on cases, 1.5 to 1.7 pt over it for 127). Next, if wanted: a 0.5 pt sweep over one period (4 spokes,
650 × 380 to 390) would show whether stage one's radius is a staircase of its own or follows the frame.

### 13.15 Word's round cr082-radial3: stage one's radius (2026-11-19)

Jason: "do the Word round to settle the radius: 4 spokes, 650 pt wide, heights 380 to 390 pt in 0.5 pt steps (21
probes)". Round `cr082-radial3` (`build_phase4_radial2_probes.py radius`): 1 job, 21 cacheless Basic Radials, all
silent (to-vm 409).

- **The radius is neither a staircase of its own nor smooth in the frame.** Its excess over 1.3 × the item size,
  in EMU, by height from 380 to 390 pt: 1801, 3198, 1266, 2673, 2796, 2484, 2166, 1450, 1796, 704, 406, 415, 1968,
  3363, 2507, 564, 1973, 24, 22, 3210, 3001 (0.002 to 0.26 pt), jumping between neighbours 0.5 pt apart and
  following none of the item's outcome, the exact fit's offset or the text: the fonts step at 383.5 and again at
  384.0/384.5 (26/38, 27/39, 27/38 pt) and the excess varies as much within a font group. At the same stage-one
  size it differs between neighbouring frames (k = 670: 2183 at 383.0, 1450 at 383.5; k = 676: 3390 and 2507), so it
  depends on the frame at a fixed size, while §13.14's s3 showed it scales with the frame at a fixed proportion.
  Positions are not rounded into it: the hub's centre is (frame − d) / 2 to the EMU, the spokes' follow r exactly;
  no period of 1 pt, 1 px, fractions of a point, 1 twip, 1 mm or 1/128 shows in it (Fable's scan).
- The outcomes in 0.5 pt steps: −1, −1 then 127, on, 127, 127, 127, 127, −1, 127, −1, on, on, 127, 127, −1, −1, −1,
  −1, on, 127, 127. §13.14's second stage holds: every 127/128 probe has 35512 to 39150 EMU of slack to the frame,
  every other one 4092 to 8238. Undoing the shrink, the stage-one layouts that were shrunk leave −2859 to +1084 EMU
  (four of ten actually fit, by 0.03 to 0.09 pt), the kept ones at least 4091 (and 3814 in §13.14's s1): the
  trigger is a minimum slack between about 0.09 and 0.30 pt (0.25 pt = 3175 EMU would fit), not strictly an
  overflow; the pre-shrink radius is inferred (r × 128/127), so the window is good to a few hundred EMU.
- So stage one's layout carries a small, irregular radius excess that decides whether it fits, and nothing measured
  predicts it: the selector is not reachable from the frame alone. It may come from a part of Word's layout the
  harness doesn't see (an iteration with the connectors' text, a floating-point path).

Stopped here: what's left is at most 1.7 pt on Basic Radial alone, and the port keeps the grid value (within 0.5 pt
outside the 127/128 cases).

### 13.16 The other open items (2026-11-23)

Jason: "move on to the other open items" (those of §13.10 to §13.13). From the rounds' data in hand, no new round.

- **`custRadScaleInc`** turns the item about the ring's centre by its fraction of half the step between items,
  then holds it to the frame: Basic Radial c1-10 (−20 %) from 30° to 18°, radius unchanged; c1-09 and Basic Cycle
  c2-06 (+20 %) by 12° then held at the frame's bottom, x as turned. Half the step, not a fixed 60°: the survey's
  radials measure the unit directly (Fable's review): 7 spokes (step 51.43°), −25.068 % turned −6.45° and −2.747 %
  −0.71°, a unit of 25.7°; 5 spokes (step 72°), +184.265 % +66.34°, −199.672 % −71.88°, +10.68 % +3.84°, +1.525 %
  +0.55°, a unit of 36.0° each time. Ported (`AlgCycle.handEdits`); c2-06 within 0.01 pt, c1-09 and -10 at their
  control's residue; those survey files much nearer (547408 → 194122, 5774833 → 148379 EMU), the rest their stacked
  scale and radius edits.
- **Vertical Bending Process.** Its connectors join `dummyConnPt`s, 1 mm literal squares in each cell: Word scales
  that 1 mm as the snake was fitted (1.215 pt at 0.4287), which the port kept at 2.835 pt; both unedited arrows
  were 1.62 pt short and 0.81 pt off in x and y, exactly that. Ported: a literal size inside a snake's cell
  scales with the snake (`AlgComposite.childBoxes`, `hierScale` set by `AlgSnake`). Its hand-scaled cells: the edit
  sits on the node filling the cell, which counts as the cell's (`AlgSnake.cellScale`); with `bkpt bal` the lines
  keep the unscaled grid's length (two and one, as Word keeps with every node 200 % tall) rather than breaking
  greedily; a line not centred (`off` unset) starts at its own end, a reversed one from the far end; and the cell
  keeps its base size centred on its slot, the node scaled about that centre and the cell's other parts where they
  sit in it (the connector points stay: §13.7's `moveWith` mapping isn't applied in a snake's cell). The hand-scaled
  path no longer skips connector transitions (they're routed after layout, their thickness from the snake's size
  constraint: a bending process with drawn arrows and a hand-scaled cell should keep them, unmeasured). The gallery's Vertical Bending Process,
  s1-08 and m4-14 exact; s1-09 to -12 and m4-15 within 1 pt; the survey's three 18565695 / 17548609 / 1819069 →
  257951 / 52086 / 8962 EMU (two within 1 pt).
- **Labeled Hierarchy, and every shape directly under a `hierRoot`.** The survey's Labeled Hierarchies carry hand
  scale on level1Shape and level2Shape, which sit under their `hierRoot` (not in a composite) and weren't scaled.
  Now measured by their scaled extent and scaled about their centre once placed (`AlgHier.nodeSize`,
  `placeScaled`). It reaches Horizontal Multi-Level Hierarchy too (its text under `hierRoot`): four of its eight
  survey files within 1 pt (were all off; -13 is 3.7 pt, the rest further), a survey Horizontal Hierarchy within 1 pt; the three Labeled
  Hierarchies much nearer (2816358 / 2567289 / 93180393 → 1715920 / 393709 / 5114611), still off. l1-05 (three
  bands: Word shrinks the bands to the frame) and l1-08 (the band at its composite's left) stay open: making a
  composite that states no alignment not align (l1-08's reading) put 43 files worse, five exact ones off.
- **Radial Cycle's ring.** Its `connRout="curve"` transitions, ends `ctr`, are cached as `blockArc`s on the ring's
  centre: a square 2r + t/2 across, t the connector's stem (0.6 of its h, h being 0.24 of a spoke's width; adj3 = t/D),
  adj1 and adj2 the source's and destination's angles (329.20 pt in hier5, 307.72 in flat3). Ported
  (`AlgConnector.ringArc`, `LayoutNode.ring`/`arc`, the arc's adjustments in `presetGeometry`). Radial Cycle with
  2 and 4 spokes within 1 pt (the gallery's flat3, cr082-radial r3-01, -02, -04); with 3 (hier5, hier8, r3-03)
  Word's drawing fills neither side of the frame, even counting the arcs, so its size follows something else (its
  `diam` 170 mm?): open; with 6 (r3-05) 2.7 pt off.
  Block Cycle, Nondirectional Cycle and Text Cycle now produce all six of their shapes (were three), with no
  blockArc among them and their errors as before (the per-shape gate counts a new, misplaced shape as it did a
  missing one).
- **Radial List.** Its hub is `centerShape`, at the diagram's own point (presenting the first child), which the
  ring took for a transition: a child at a point that is neither content nor a transition is now the hub.
  Structure right, sizes still far off (its spokes are wider than tall composites on a 60° arc): open.

| Within 1 pt (exact to the EMU) | §13.13 | Now |
|---|---|---|
| The gallery | 110 (78) | 112 (79) |
| Word's cacheless round | 60 (25) | 67 (25) |
| `cr082-step3` | 58 (20) | 64 (21) |
| `cr082-moves` | 44 (5) | 46 (6) |
| `cr082-radial` | 11 (0) | 14 (0) |

Gated per shape at each step (`movers.py`): against §13.13's state 44 files better, none worse. Tests: `radialHubAndSpokes`
(`custRadScaleInc`), `ringArcs`, `snakeCellLiteralScales`, `hierarchyHandScaleUnderHierRoot`.

### 13.17 Word's round cr082-labeled: Labeled Hierarchy's bands (2026-11-23)

Jason: "let's look at Labeled Hierarchy with three top nodes, and the horizontal variant's band", then "stage it".
Two readings were tried first on l1-05 and l1-08 alone and dropped: a composite that states no alignment doesn't
align (43 files worse), the same only inside a `lin` (14 worse, two exact ones off). Round `cr082-labeled`
(`build_phase4_labeled_probes.py`): 2 jobs, 18 cacheless diagrams, all silent (to-vm 411). b1: Labeled Hierarchy
with 3, 4 and 5 top nodes at 650 × 400, 650 × 500 and 500 × 400 pt, two with a deeper first tree, the gallery's
data; b2: Horizontal Labeled Hierarchy with 2, 3 and 4 top nodes, 3 at two other frames, the gallery's data.

- **The tree is the bands' independent**: its level is 1210/4096 of the width in every two-row probe and 950/4096
  under the deeper tree, as without bands.
- **The gap between bands** is 0.2 × the level's height (width, horizontally), always: the spacer's userB (0.4 ×
  the level) less its hOff (0.2 × userA), never shrunk.
- **The bands sit from the band lin's start, one after another**: horizontally the second band starts a band plus a
  gap after the first (343.44 = 294.37 + 49.07 pt), and the whole content (bands and tree) is then centred in the
  frame (6.09 pt with three top nodes). Each band's composite (rectComp, `w` the lin's) is only as wide as its band:
  the port centred the band in a 650 pt composite. Explicitly placed children not being aligned was tried too (59
  worse).
- **Ported:** a `lin`'s composite child that sizes a part from a user variable (`userA`..`userZ`), and whose parts'
  extent along the flow doesn't change with its size (laid out at its size and at half), takes that extent along the
  flow, not its stated size (`AlgLinear.contentExtent`). Without the user-variable gate, Continuous Picture List and
  the chevron and picture lists, whose composites' content is as independent, went off (14 worse). Within 0.01 pt or
  exact now: every vertical probe whose bands fit unshrunk (b1-02, -03, -04, -07, -11), b2-02, -03, -05 exact (were
  off), l1-08 exact; b1-12 within 1 pt; l1-05 nearer (575101 → 176824 EMU). The round 11 of 18 within 1 pt (was 2).
- **Not ported: the bands' shrink.** Where the bands don't fit, Word shrinks them but not the gaps, and the stack
  doesn't fill the frame (b1-05: three bands 113.54 where 1.2 × the level is 153.61, the stack 391.82 of 400; b1-08:
  four 76.06, 381.04). Empirically band ≈ (H − c × nb × L) / (nb − 0.2), c 0.214 for three bands and 0.218 for four,
  which no structure derived from the layout reproduces; b1-05, -06, -08, -09, -10, b2-04, -06 stay off.

Gated per shape against §13.16's state: 18 files better, Spiral Picture worse by 0.34 pt on eight shapes already 100
pt or more out. The gate's reach (Fable's review): in the gallery, Labeled and Horizontal Labeled Hierarchy's rectComp
and spComp, Spiral Picture's dot composites (sized from userD) and Vertical Circle List's (from userI, unmoved: their
extent changes with size); in the survey, the three Labeled Hierarchies. Requiring the lin to state the composite's
size as its own (rectComp's w or h) would leave Spiral Picture alone but also the spacers (spComp, given no size),
and lost every band case (16 worse): kept as is, Spiral Picture the soft counterexample. The bands' tree was also
checked against the lin's 0.98 H box and the frame as the shrink's limit: neither holds (b1-07's unshrunk stack
exceeds the box and is kept; the shrunk stacks fill the frame to within 1 pt in two cases and leave 8 to 19 pt in
four). A sweep of the frame for four top nodes would show whether the shortfall is a staircase. Test:
`linCompositeFromUserVariable` (and a part sized from the composite's own width keeping the stated size; the port
takes a user variable's literal as points, which no layout measures).

### 13.18 Word's rounds cr082-labeled2 and -labeled3: the bands' shrink (2026-11-23)

Jason: "do Labeled Hierarchy's band shrink, via that sweep", then (after the first) "Sweep 4 and 5 bands first".
Rounds `cr082-labeled2` (53 probes: 4 top nodes, three bands, at 650 × 380 to 520 pt in 5 pt steps; 3 top nodes at
650 × 380 to 500; 4 top nodes at 550 to 750 × 400, the level varying) and `cr082-labeled3` (32: 5 and 6 top nodes,
four and five bands, at 650 × 380 to 680 in 20 pt steps), all silent (to-vm 413, 415); `build_phase4_labeled_probes.py`
`shrink` and `shrink2`; `tools/bands.py` reads them.

- The gap between bands is 0.2 × the level, every probe, never shrunk; the tree is unchanged by the bands.
- The shrink is smooth, no staircase: the bands grow steadily with the frame until they reach 1.2 × the level.
- Three bands fit band = (H − 0.4 L − 0.24 L) / 2.8 within 0.2 pt over all 42 three-band probes (the height sweep,
  the width sweep and b1-05, -06): equivalently the stack falls short of the frame by about 0.2 × (1.2 L − band).
- That form doesn't hold: its constant, fitted per probe, drifts with the height within one band count (0.245 to
  0.274 for four bands, 0.275 to 0.311 for five), and the shortfall over (1.2 L − band) runs 0.23 to 0.41. The
  shortfall grows with the band count (at the smallest frames about 0.07, 0.15 and 0.20 L for three, four and five
  bands) and falls as the frame grows.
- Ruled out as the mechanism: shrinking userA for the bands (the gap would follow it); fitting the band composites'
  stated height (the lin's h) with the spacers fixed, at either the spacer's 0.4 L box or its 0.2 L drawn height;
  the spacer's userB or hOff taking the shrunk userA in the fit only.

- One curve underneath (Fable's review): writing the fit as nb × band + (nb − 1) × R = H, each spacer reserves
  R = 0.2 L + e, and e is nearly one function of the bands' shrink d = (1.2 L − band) / L for all three band
  counts: e ≈ 0.1 d L up to d ≈ 0.3 (where every three-band probe lies, hence 2.8 = 3 − 2 × 0.1), bending to about
  0.045 to 0.05 L by d ≈ 0.6 and level to d = 0.8 (at matched d, three, four and five bands give e of 0.0319, 0.0296,
  0.0296 L at d 0.31; 0.0441, 0.0429, 0.0420 L at d 0.46). The band count enters only through the number of
  spacers; why a spacer's reservation grows with the bands' shrink at a tenth of it and levels near a quarter of the
  gap is not found. Further ruled out: every lin fit built from the constraints, solved for all 76 shrunk probes
  (composites at their stated height, H or 0.98 H, or at 1.2 L × s; spacers at 0.2 L, 0.4 L or their scaled
  forms; target H or 0.98 H): their slopes (1/nb, 1.2/(nb + 0.2), 1.2/(1.6 nb − 0.4)) miss the measured one, the
  best by 3.5 pt; the bisection grid on the band's share of 1.2 L, H or 0.98 H; a power law in the deficit. A round
  editing the spacer's own constants (its 0.4 and −0.2) at a fixed frame would separate the slope from the level.

Not ported: the port keeps the bands unshrunk where they don't fit. None of the survey's Labeled Hierarchies has
bands (§13.17), so the gap is in the probes alone; stopped here.

### 13.19 Word's round cr082-labeled4: the spacer's own constants (2026-11-23)

Jason: "do the Word round editing the spacer's own constants". Round `cr082-labeled4`
(`build_phase4_labeled_probes.py spacer`): 3 jobs, 16 cacheless Labeled Hierarchies at 650 × 400 pt with 4 and 6 top
nodes (three and five bands, shrunk), each with the layout's definition edited under a uniqueId of ours
(`urn:docx4j.org/cr082/lh-*`, so Word reads the file's): the spacer's hOff (−0.2 userA) at 0, −0.1, −0.2 and −0.3;
the spacer's h (userB) × 0.5 and × 1.5; the band's h (1.2 userA) at 1.0 and 1.4. All silent (to-vm 417). Word kept
the definitions (dropping `fact="1.0"` as the default) and rewrote each data part's loTypeId to the uniqueId.

With R a spacer's reservation (nb × band + (nb − 1) × R = H) and e = R less the drawn gap:
- **The extra belongs to the drawn spacer.** With the spacer drawn 0 tall (h × 0.5: 0.2 L − 0.2 L), e is 0.0014 L and
  0.0004 L (three and five bands), where it is 0.03 to 0.05 L otherwise.
- **Only the drawn height counts, not how it is made.** A spacer 0.4 L tall from h × 1.5 (0.6 L − 0.2 L) and one
  from hOff 0 (0.4 L) give the same bands to the EMU at both frames.
- **For one gap, e still grows with the bands' shrink and levels** (three bands, gap 0.2 L, the cap moved by the
  band's fact): d 0.100, 0.313, 0.522 give e 0.0122, 0.0319, 0.0456 L (e / d 0.122, 0.102, 0.087), as §13.18's curve.
- **Across gaps no simple form holds**: three bands with gaps 0.1, 0.2, 0.3, 0.4 L (hOff −0.3 to 0) give e 0.0155,
  0.0319, 0.0462, 0.0554 L at d 0.235, 0.313, 0.389, 0.462; e / gap runs 0.155, 0.160, 0.154, 0.139 (nearly a fixed
  share of the gap) but e / (d × gap) 0.66 to 0.30, and the five-band probes' e / gap 0.086 to 0.36.

So the reservation is a property of the drawn spacer, about 0.15 of its height in the three-band probes, and less
where the bands are shrunk further; the function isn't found. Not ported; stopped (no survey file has bands).

### 13.20 Word's round cr082-radialcycle: Radial Cycle with three spokes, and more (2026-11-23)

Jason: "three-spoke Radial Cycle", then "Stage a round". With 3 spokes Word's drawing filled only 94.6 % of the
frame's height, and with 6 its ring was 4 pt larger than the radial rule (§13.11). Round `cr082-radialcycle`
(`build_phase4_radial_probes.py cycle`): 2 jobs, 16 cacheless Radial Cycles, all silent (to-vm 419): 2 to 10 spokes
at 650 × 400 pt; 3 and 6 spokes at 500 × 500, 900 × 300 and 400 × 650; 3 with long labels. `tools/rcycle.py`.

- **The ring's length per spoke.** From 6 spokes up the radius outgrows the radial rule (r / radial 1.027, 1.194,
  1.363, 1.530, 1.700 for 6 to 10) and the chord rule too (which would give 0.86 to 1.39 of it): the ring's length
  per spoke, 2πr / n, is 1.628, 1.623, 1.621, 1.617, 1.618 of a spoke's width, drifting by just the chord-to-arc
  correction of the spoke's own width. Measured instead as the arc between neighbouring spokes' edges (Fable's
  review), (2π / n − 2 asin(d / 2r)) r is 0.610, 0.610, 0.611, 0.609, 0.611 d (0.607 to 0.616 at the other frames, the
  survey's 10-spoke file 0.615): no trend, about twice sibSp (0.3 d) and Word's usual 1 to 2 % radius excess. Basic
  Radial (no curved transitions) keeps the chord rule (§13.11, its 8-spoke survey file).
- **The ring counts in the fit.** 3 and 5 spokes get the same scale (954/4096 at 650 × 400), 2 and 4 the same as each
  other (893): with no spoke at the bottom, the fit reaches below the spokes and the drawn arcs (D/2 = r + t/4) to
  about the radius plus the transitions' h (0.24 of a spoke), which reproduces 3 spokes' scale at all three other
  frames within a grid step (500 × 500: 1552/4096; 900 × 300: 517), three at 400 × 650 (1615 against Word's 1612,
  width-limited by the spokes, Word's radius excess). It isn't t/4: D/2 − r = 0.036 d = t/4 in every probe, and the
  fit's reach below the centre is 0.2405 d over r, where h = 0.24 d.
- Labels don't change it (long labels = short, as with Basic Radial).
- Ported (`AlgCycle.arrangeRadial`, for a ring whose transitions are curved connectors): on a full ring, the radius
  at least that leaving 0.61 / 0.3 sibSp between neighbouring spokes' edges (`EDGE_ARC_SIBSP`; exactly 2 put one
  probe of 16 off, 1.62 per spoke left 6 spokes 0.5 % short), and the ring out to the radius plus the transitions'
  h in the fitted bounds. All 16 probes within 1 pt (were 2); the gallery's hier5
  and hier8 Radial Cycles and the survey's 10-spoke one within 1 pt (were off); cr082-radial's r3-03 and -05 too.
  Nothing else moved (the per-shape gate). Tests: `ringArcs` (the ring in the fit), `ringLengthPerSpoke` (the edge arc).

### 13.21 Word's round cr082-radiallist: Radial List's sizes (2026-11-23)

Jason: "Radial List's sizes", then "Stage a round", then "Port the measured table". The gallery's one Radial List
(3 spokes) left the ring's radius 38 pt beyond what its constraints explain, and its spokes' content (title 0.4, gap
0.04, text 0.6 of the composite) wider than the composite's stated width. Round `cr082-radiallist`
(`build_phase4_radial_probes.py list`): 2 jobs, 15 cacheless Radial Lists, all silent (to-vm 421): the gallery's data;
1 to 5 spokes at 650 × 400 pt with a child each, and the same without; 3 spokes at 500 × 500, 900 × 300 and
400 × 650, 4 at 500 × 500. `tools/rlist.py`.

- **Children change nothing.** With and without a child per spoke, every probe is the same to the EMU: the text
  beside the title counts in the layout whether or not it has anything to say.
- **A spoke is its content.** The ring places each spoke's composite by what it holds, title, gap and text,
  1.56 of the hub wide where the composite states 1.5, its centre on the ring (3 spokes at 650 × 400: the
  title's centre 92.32 pt, 0.48 of the hub, inside the content's).
- **The radius, per spoke count.** The ring's radius over the hub's width is 1.3694, 1.4532, 1.4787, 1.4931 and
  2.0556 for 1 to 5 spokes (the layout's chMax), the same at every frame. One spoke follows the radial rule (the hub's
  and the content's half widths and the literal sp, 20 mm) to 0.6 pt; no rule found for 2 to 5. Given the radius,
  the fit is exact (3 spokes: 1212/4096 at 650 × 400).
- **The arcs are the layout's own.** One spoke at 90° (span 360), two from 70° by 40°, three from 60° by 30°, four
  and five from 45° over 90°, clockwise from 12 o'clock.
- **The spokes leave the hub's connSite at its box.** connSite is an ellipse 0.7 of the hub with `hideGeom`, and the
  line starts on its box's edge, not its circle (k1-spokes-04: 1163667 EMU out at 42.72°, where the circle is
  854924); it ends on the title's circle. A hidden geometry clips as its box.
- Ported: `AlgCycle.arrangeRadial`, for Radial List's layout (`radial2`), bounds each spoke by its composite's content
  (`AlgLinear.contentSize`) and takes the ring's radius from the measured table (`RADIAL_LIST_RATIO`); its one
  spoke round the sized hub is a ring of one (it was laid out as a lone item, the hub a quarter of the frame;
  other layouts' one spoke, unmeasured, unchanged);
  `AlgConnector.edgeDistance` clips a hidden ellipse as its box. All 15 probes within 1 pt (were none), the worst
  0.23 pt (5 spokes: the spokes' positions, Word's grid); the gallery's Radial List within 1 pt (the gallery 115,
  was 114). Nothing else moved (the per-shape gate). Tests: `radialListRing`, `radialListSpokesLeaveConnSiteBox`.

### 13.22 Hierarchy List, and the hierarchies' fit (2026-11-23)

Jason: "Hierarchy List next then after that do Organization Chart". The survey's 9 Hierarchy Lists and the gallery's
one were all short of shapes; from the caches in hand (the gallery, the survey, rounds cr082-step3 and cr082-moves),
no new round.

- **A column of plain shapes.** Hierarchy List's root holds its children in a hierChild (`childShape`, fromT,
  chAlign l) whose items are `childText` boxes and their connectors, not hierRoots; `AlgHier.itemsOf` took only
  hierRoots, so the column was empty, the children never placed and the root scaled to the frame. A row with no
  hierRoot holds its drawing shapes as items, each at the size its constraints give it: the gallery's sample hangs
  them as Word does, alignOff (0.2) of the root's width in, sp below it, sibSp apart.
- **The fit is on Word's bisection grid.** Where a hierarchy is the drawing's outermost node (all the gallery's
  hierarchies and org charts: a hierChild at the root), its scale is the largest on the grid a lin's and a snake's
  fit use, not the exact fit: Hierarchy List's sample at 1060/4096 exactly (the exact fit 1061.3). This put
  Organization Chart, Horizontal Organization Chart, Horizontal Hierarchy, Horizontal Multi-Level Hierarchy and
  Picture Organization Chart exact wherever their boxes were already right (the gallery, the survey, all of rounds
  cr082-step3 h1/h2 and cr082-moves m1/m3), from errors of 0.2 to 10 pt.
- **A node is what it draws.** Hierarchy's composite states h 0.667 w; its background (top left) and text (0.1 w in,
  0.095 w down, 0.5715 w tall) reach 0.6665 w. Word steps the levels by the drawn extent and sp (0.25 of the stated
  h): 0.83325 composite widths (the gallery's hier5), and fits the tree by it (1080/4096; the stated box gives
  1079.96, a grid step lower). `AlgHier.nodeSize` took the larger of the stated box and the drawn one, and the tree's
  bounds the composite's stated box; both now take what the composite's children draw, wherever they draw within it.
  Hierarchy exact everywhere (the gallery's three, the survey's 11, rounds cr082-step3 h3 and cr082-moves m2, 26 in
  all, were within 1 pt).
- Gate (per shape, against the Radial List commit): 120 better, 10 worse. Within 1 pt: the gallery 116 of 229 (was
  115), exact 91 (was 79); the survey 69 of 158, exact 52 (was 25); cr082-step3 exact 50 of 78 (was 22); cr082-moves
  exact 41 of 50 (was 6); Circle Picture Hierarchy's summed error from 461 to 39 pt (still off). Worse: the survey's 7
  hand-scaled Hierarchy Lists (now drawn in full, their custScaleX/Y not yet ported); Name and Title Organization
  Chart, off before and after (its boxes are text-sized, 13 % narrower than ours, and neither the stated nor the drawn
  extent gives Word's column gap: open); Square Accent List flat3 by 117 EMU (off).
- Tests: `hierarchyListColumnOfShapes`, `hierarchyLevelsByWhatTheyDraw`; `hierarchyRootCentredOverItsChildren` and
  `hierarchyStraightLines` now expect the grid scale.
- Open (Fable's review): a row's composite items are measured by their stated box, not by what their children draw
  (the fallback also reaches Square Accent List's and Titled Picture Accent List's childComposite rows, both off
  before and after); the drawn extent counts a hidden (hideGeom) or shapeless child too (no gallery layout has one
  reaching past its visible ones). Both unmeasured.
- Next: Hierarchy List's hand edits (the survey's: custScaleX/Y on rootText and childText, up to 11 times wide;
  custLinFactNeighborX/Y on both), a Word round.

### 13.23 Word's round cr082-hlist: Hierarchy List's hand edits (2026-11-23)

The survey's Hierarchy Lists are hand-edited (§13.22). Round `cr082-hlist` (`build_phase4_hlist_probes.py`), run on
Jason's standing word for CR-082 rounds ("run whatever word probes you need without asking me for permission",
confirmed to the VM 21:36): 3 jobs, 27 cacheless Hierarchy Lists, all silent (to-vm 423, Word 16.0.20326.20318).

- **The control, unedited trees and frames** (h1-01; h3: two roots of two, one of one and of six, three of 1, 2 and 3; 900 × 300 and
  400 × 650) and **rootText's own edits** (custScaleX/Y 150 %, 300 % / 85 %; custLinFactNeighborX 30 %, -23.83 %,
  NeighborY 30 %) were already exact with §13.22: 13 of 27 before any port.
- **A childText's hand scale is its size in the column.** custScaleX 150 % (h1-05) draws Node Two 1.5 times wide with
  its left edge where the column starts (chAlign l), and the tree is fitted again and centred on the wider column
  (the root 33.64 pt further left, half the extra width); custScaleY 150 % (h1-07) or 50 % (h1-08) packs the column at
  the scaled height, sibSp apart, and refits (1.5 times: the scale from 1060 to 960/4096). Unlike a hierarchy node's
  hand scale (about its centre, §13.7), the item is measured scaled. Ported: `AlgHier.measureItem` takes the item's
  custScaleX/Y.
- **A childText's hand move moves it alone, after the fit.** custLinFactNeighborX ±30 % moves Node Two by 0.3 of its
  width (40.37 pt), NeighborY 30 % by 0.3 of its height; nothing else moves or refits, and its connector follows
  (bent back past the root's connector line where it goes left, h2-05). Scaled and moved (h2-09: 150 %, NeighborX
  50 %), it moves by half its unscaled width, the drawing centred on the scaled column. That is
  `AlgComposite.handMoves`' rule for a composite's, a snake's and a hierRoot's children; a hierChild's plain-shape
  items now take it too. Its hold inside the frame (by the scaled box) is cr082-moves m1's rule for a composite's
  children, not measured here (h2-09's moved edge is 140 pt inside).
- All 27 exact (were 13); the survey's 9 Hierarchy Lists exact (were shapes short or off: custScaleX up to 11.2
  times, custLinFactNeighborX/Y on root and children). Nothing else moved (the per-shape gate). The survey 61 exact,
  78 within 1 pt of 158 (were 52 and 69). Test: `hierarchyListHandEdits`.

### 13.24 Organization Chart: the bend below an assistant's own reports (2026-11-23)

Jason: "after that do Organization Chart". After §13.22 the survey's Organization Charts were exact but for two (and
three "empty"), from the caches in hand.

- **The assistant band includes the assistants' reports.** In s82-1908132b44-01 the assistant has two reports of its
  own, hung in a column below it (to 172.19 pt), and in s82-1c6896fa8d-01 an assistant's report sits below it (to
  288.0 pt). Word bends the manager's report lines halfway between the bottom of that subtree and the reports' top
  (178.10 and 303.74 pt), where we bent at the assistant's own box. `AlgConnector.extent` now counts each
  assistant's whole subtree, connectors aside. Both exact (were off); nothing else moved. Both have an assistant's
  reports one level deep; a deeper subtree is round cr082-orgchart's (§13.25). The packer already stacks the report
  row below the whole band, so the bend can't pass the row's top before a hand move (Fable's review).
- **The three "empty" files are node-less.** Each data model holds only its doc point, and Word cached an empty
  drawing; we drew nothing too. The harness (`SmartArtLayoutSpikeTest`) now scores nothing drawn against nothing
  cached as exact where the data holds no node or assistant point (it scored "empty"); an empty cache of a diagram
  with nodes stays "empty".
- The survey's 20 Organization Charts are exact, with the gallery's 3 and rounds cr082-step3 h1/h2 and cr082-moves
  m1 (36). The survey 66 exact (3 of them the node-less files), 83 within 1 pt of 158 (were 61, 78). Test:
  `orgChartBendBelowAssistantsReports`.

### 13.25 Word's round cr082-orgchart: Organization Chart's layouts and assistants (2026-11-23)

Every Organization Chart in hand was exact (§13.24), but none used a layout other than Standard, and only two had an
assistant with reports. Round `cr082-orgchart` (`build_phase4_orgchart_probes.py`), on Jason's standing word for
CR-082 rounds: 3 jobs, 23 cacheless Organization Charts, all silent (to-vm 425, Word 16.0.20326.20318), the
generated assistants included (Word kept all 12 asst points and added its own presentation points).

- **Already exact: 20 of 23.** Every assistant case (o2: one, two and three assistants; an assistant with one, two
  and three reports of its own, with a report that has a report, with no other report beside it; reports each with
  an assistant), the shapes (o3: four levels, eight reports, hier8 at 900 × 300 and 400 × 650), hier5's root at
  Standard, Both and Right Hanging, and hier8's five-report node at Left Hanging, Right Hanging and Standard. (Word
  saves an edited Standard as `<dgm:hierBranch/>`, the schema default.)
- **Left Hanging aligns the column's whole extent.** orgChart1's Left Hanging is hierAlign tR with alignOff 0.25,
  Right Hanging tL with 0.25. hier5's root at Left Hanging (o1-04) hangs reports that have reports of their own, each
  hung 0.25 w right of its report: Word puts the column's right edge, those reports' reports included, 0.25 w in
  from the root's right edge (the reports 0.5 w left of the root), where we aligned the reports alone (0.25 w).
  Right Hanging over reports that hang right can't tell the two apart (the overhang is on the far side), nor
  hier8's leaf reports. `AlgHier.measureRoot` aligns a hanging column by its bounds. A Right Hanging node whose report
  overhangs left (a Standard report with two reports, or a Left Hanging one) is unmeasured; o1-11's right column
  (Both, a Left Hanging report in it) aligns by its bounds too (Fable's review).
- **Both pairs its reports in rows.** hier8's node at Both (o1-07; o1-11 with a Left Hanging report under it): its
  five reports alternate left and right of its centre line, sibSp apart, a pair to a row, and each row starts sp below
  the deeper of the pair above, subtrees included (the second row below Branch B Grandchild's report, on the right).
  We stacked each column on its own. `AlgHier.placeTwoColumns` now places by rows; the assistant band shares it, and
  no assistant probe tells the two rules apart.
- All 23 exact (were 20); nothing else moved (the per-shape gate). Tests: `orgChartLeftHangingByTheColumnsExtent`,
  `orgChartBothInRows`.

### 13.26 Word's round cr082-orgchart2: the two Organization Chart cases §13.25 left open (2026-11-23)

Jason: "check against Word: Right Hanging, when a report's own reports stick out to the left. A group of three or more
assistants where the second one has the deeper subtree". Round `cr082-orgchart2` (`build_phase4_orgchart2_probes.py`),
on his standing word for CR-082 rounds: 2 jobs, 20 cacheless Organization Charts, all silent (Word
16.0.20326.20318). q2-hang edits hierBranch in place on the gallery's hier5 and hier8 and, new, on Word's own save of
cr082-orgchart's four-level tree (o3-shape's first diagram), whose cache Word wrote again byte for byte once removed.

- **All 20 exact, with no change**: the rules of §13.25 hold where the two used to be indistinguishable.
- **Assistants go in rows.** q1-assist-01 (Assistant 2, on the right, with two reports of its own): Assistant 3 starts
  sp below Aide 2 (280.43 pt, Aide 2 to 259.71), not below Assistant 1 (119.57), which a column rule would give. The
  other seven (the second with a report's report, with three reports among four assistants; the first and the second
  both with reports; the first alone with reports, where the rules agree; no other report; five assistants; four
  beside three reports) agree.
- **Right Hanging aligns the column's whole extent too.** q2-hang-02 (four levels, Root Right Hanging): Level 2's
  Standard reports span 207.78 to 472.12 pt and overhang Level 2 (280.14) on the left; the column's left edge is
  0.25 w in from Root's (177.88 + 0.25 × 119.61). In q2-hang-07 (hier8, Branch A Root Right Hanging over Branch A
  Child's five reports) the column's left edge is again 0.25 w in from the root's (26.72 pt), and the root goes to the
  frame's left edge. Also exact: a Left Hanging, a Both and a Right Hanging report under a Right Hanging root, a Left
  Hanging root over the same tree, hier8's root at Left Hanging and at Right Hanging over a Left Hanging and a Both
  report, and hier5's root at Right Hanging over one or two Left Hanging reports.

### 13.27 Vertical Block List: a row takes its content's extent (2026-11-23)

Jason: "then Vertical Bullet List and Vertical Box List". (Word's Vertical Box List is list1 and its Vertical Block
List vList5; the "Vertical Box List" proposed in the last summary was vList5, which this section takes, from the
caches in hand.) vList5 is a column (lin fromT, nodeHorzAlign l) of rows (linNode, lin fromL): parentText 0.36 w and,
for a node with children, descendantText 0.64 w, 0.8 of parentText's h. The gallery's file and four of the survey's
five were off.

- **A row nested in a column occupies its content's extent, hand scales included, both ways,** while its parts are
  still sized from the row's stated size (parentText 0.36 of the row's w, not of its content's). The caches:
  - The gallery's hier5: a row with no descendantText keeps its parentText at the column's left (x 0), where we
    centred it in a full-width row (208 pt).
  - s82-191bb65ce0-02 (frame 5486400 wide): the first row's descendantText at custScaleX 0.9837 leaves
    (1 - 0.9837) x 0.64 w; Word centres the block of rows by that widest row (28617 EMU in, its half) and sets every
    row at the block's left. Its second row's descendantText at custScaleY 1.5163 stands 0.8 x 1.5163 = 1.21 of the
    row's height: Word gives the row a slot that tall, centres the parentText in it (the row pitch 425834 + 21292 +
    45360, 45360 = (516554 - 425834) / 2) and fits the column to it (545/4096 of the frame).
  - s82-34fb37500a-01: every parentText at custScaleY 0.31 to 0.34; Word fits the column to the scaled rows (scale
    950/1024, the first parentText 458851 EMU high), where the column's fit saw each row's stated height.
- `AlgLinear.measure` measures such a row (a horizontal lin in a vertical one) by its content at its stated size
  (`runContent`: across, each part's unscaled size held to the row, then its hand scale), and `arrange` keeps the
  row its stated box, held inside the column, and hands it the slot its content goes to (`LayoutNode.slot`), its
  parts' thickness held to the slot, not the box. Beside such rows a spacer (alg sp, which draws nothing) no longer
  widens the column's band. A part's unscaled size is held to the row: without that, a part sized from its text
  (Vertical Bracket List) widened its row without bound and the diagram drew nothing. The row's measure restores the
  values, box and self-reference it changes, and a row's stated size is the one its constraints give, not `bounded`'s (without
  that, Vertical Bracket List's gain shrank: 925475 EMU summed off, against 373977).
- **Only a row in a column.** Applied to a column nested in a row as well, the per-shape gate moved 11 files closer
  and 7 further: Continuous Arrow Process's linV, measured on its own, loses the heights linH states for its
  descendants, and its boxes collapsed; Detailed Process and Stacked List came closer, an hProcess7 variant
  (s82-362d1de4c2-01) and Table Hierarchy further off. Unmeasured; left alone.
- Per-shape gate against m28: 0 worse, 8 better. The gallery's Vertical Block List and s82-34fb37500a-01 exact;
  s82-405110843d-01, s82-191bb65ce0-02 and s82-108229240d-01 within 1 pt. Their remainders are custLinFactNeighborY moves on a parentText or
  descendantText, which Word takes of the part's unscaled height and lets leave the row, where we hold the part to
  the row's box or take the scaled height (191bb's 'Return': 0.01814 x 425834 = 7725 EMU); and in 191bb, the row whose
  part overhangs is fitted one grid step down (1023/1024), where we keep it at 1 (Fable's review); Lined List, Vertical Bracket List and the survey's Vertical Box List (list1) closer. The
  gallery 92 exact, 117 within 1 pt; the survey 67, 87 (were 91, 116; 66, 83). Test: `blockListRowsTakeTheirContent`.
- Not covered by the test (no cache exercises them; mutated, they change nothing in the caches): a row stated larger
  than its column (the clamp), a fromB or fromR run's slot, a row's own hand move (the slot doesn't follow it). A
  lead from the review: taking the constraints' stated size even where it isn't finite moved both of the survey's
  Vertical Box Lists closer (s82-1c92d242be-01 to exact) and nothing in the vertical lists further; not gated.
- Still off: the Vertical Bullet Lists (vList2) and the Vertical Box List (list1, s82-06e942e40c-02): custom text whose
  parentText is hand-scaled, where our font search, measuring the custom text at its own size, never fits it and goes
  to the floor. Word's caches of those match the hand-sized box the data point carries (spPr xfrm), as at the edit,
  so they can't say what Word does at a fresh layout: round cr082-vlist (§13.28).

### 13.28 Word's round cr082-vlist: custom text in hand-scaled rows (2026-11-24)

Jason: "then Vertical Bullet List and Vertical Box List". Round `cr082-vlist` (`build_phase4_vlist_probes.py`), on
his standing word for CR-082 rounds: 2 jobs, 14 cacheless Vertical Bullet Lists (vList2), all silent (Word
16.0.20326.20318). vList2's rows (parentText) are 0.52 x primFontSz high (mm) and grow to their text (rule h INF),
0.08 x primFontSz apart (spacer), primFontSz 65 down to 5. 2 of the 14 were exact; now 9, and one within 1 pt.

- **Word lays hand-scaled rows out at primFontSz 65, as if unscaled, then scales each row; the spacing stays
  unscaled.** v1-custom-03 (custom text at 14 pt, every parentText custScaleY 35 %): rows 0.35 x 95.81 = 33.53 pt high,
  14.74 pt apart (0.08 x 65 mm), the stack centred (134.96 pt from the top); at 55 % 52.70 pt, the same gaps. The
  custom text keeps its 14 pt and is inset 0.3 x 14 = 4.2 pt. We inset it by the size being searched (0.3 x 65 pt),
  so the 14 pt text never fitted the scaled row, and the search went to its floor (5 pt): rows 7.2 pt high, 1.1 pt
  apart. `NodeText.sizeAt`: the size a text is laid out at in the search's fit and in a node's growth is custom
  text's own, where every paragraph is custom and states one.
- **Rows scaled past their frame step primFontSz down whole points, each row's height scaled once.** v1-custom-05
  (150 %): at 57 the rows and gaps make 403.95 pt in a 400 pt frame; Word takes 56 (rows 1.5 x 0.52 x 56 mm =
  123.82 pt, 12.70 pt apart). The search remembers the height a row's text grew it to as a floor for the next pass;
  it took the row's box after the hand scale, and the next pass scaled it again (95.81 x 1.5 x 1.5, 215.57 pt at 65),
  so the rows, 2.25 x their constraint at every step, first fitted at 38 (126.03 pt, 8.62 pt apart). The floor is now taken before the hand scale
  (`FontSearch.recordGrowth`); v2-box-03 and -04 (hier5, childText at custScaleY 102 %) were off by the same cause.
- **A row past its frame by 0.04 pt doesn't fit.** v1-custom-09 (432 x 120 pt, 35 %): at 60 the rows overshoot the
  frame by 0.04 pt at each end, and Word takes 59; our spill tolerance was 0.5 pt (from step 2, §13.3), now 0.01.
- **The data point's own box (spPr xfrm, Word's record of a hand resize) plays no part in a fresh layout.** v2-box-01
  and -02 state Alpha's box (0, 119062, 8255000 x 419100); Word's rows are those of the same diagram without it. So the
  survey's three off Vertical Bullet Lists (s82-0b2ae5f6ed-04, -05, -07), whose caches equal that box, as drawn at
  the hand edit, can't come from a fresh layout. Their sizes now match, and they come closer.
- Per-shape gate against m33: 0 worse, 7 better. s82-1c92d242be-02 within 1 pt, s82-21f1a076c3-02 (Horizontal Bullet
  List, hList1) exact, five more closer (the three above, s82-21f1a076c3-01, hProcess3's s82-016cd69daf-01). The
  survey 68 exact, 89 within 1 pt (were 67, 87); the gallery unchanged (92, 117). Test: `handScaledRowsOfCustomText`
  (35 %, 150 %, the 120 pt frame; each of the three changes reverted fails it).
- **Still off: text that doesn't fit its hand-scaled row** (4 of the 14). In each, Word's spacing is 0.08 x 64 mm
  (14.51 pt): primFontSz one step down, no further.
  - v1-custom-10: two paragraphs of 14 pt custom text at 35 %, 432 x 160 pt. The rows are 0.35 x 0.52 x 64 mm
    (33.02 pt), and the text overflows them.
  - v1-custom-08: 40 pt custom text at 35 %. The rows are 44.37 pt (0.35 x 126.77, grown, unscaled, to about Beta's
    two lines).
  - v1-custom-06: plain text at 35 %. The rows are 97.51 pt and the text 31 pt, its largest size that fits that
    box by our estimate of its lines: the row's size is not the text's.
  - v1-custom-07: as 06, with Alpha custom text at 14 pt.

  We step down to the floor. Four probes of one layout fit "one step, then the text is fitted to the rows apart from
  primFontSz", but that rule is unexplained, so it isn't ported. v1-custom-01 (the round's control, no edit) is
  within 1 pt (0.33 pt in the rows' height, as before).
- **The Vertical Box List (list1)**: the gallery's hier5 and s82-1c92d242be-01 within 1 pt, s82-0b2ae5f6ed-15
  exact, unchanged. s82-06e942e40c-02 (rows of 12 pt custom text in Times New Roman, Cyrillic, at custScaleY 1.35 to
  2.47 and hand-moved) is still off, by another cause: its rows sit at primFontSz 16 in Word's cache, but our search
  falls to the floor. Down to 23 the rows' bars (childText) spill above the frame; below that, the four paragraphs
  of the tallest row measure 115.67 pt in our text layout, where Word's text box is 82.95 pt high, cached noAutofit.
  It is the text's measure, not the layout; unmeasured.

### 13.29 The rest of B: the drawing cache, its z-order, and the engine wired in (2026-11-24)

Jason: "ok let's get on to the rest of B". Of B's five fixes (§7.2), (1) connectors (§13.7, §13.10, §13.16), (4) the
text fit (§13.3 on) and (5) assistants (§13.24 to §13.26) were done, and the sixth, the hand edits, ported algorithm by
algorithm. (3), text only where `presOf` binds it, holds by construction: the harness pairs a shape with Word's only
where their text agrees. What was left was (2), painting, and drawing the engine's layout at all: nothing outside the
tests called it, and a diagram with no cache was still its text as a list. From Word's caches in hand, no new round.

**The drawing cache (`SmartArtDrawing`).** The engine's shapes are written as the `dsp:drawing` Word would cache, so
phase 1's drawing code draws them, and phase 5 can write it. The painting rules were found against Word's caches (a
prototype on the gallery and the survey, 3,904 shapes, then the Java with the harness comparing each matched shape's
fill, line, effects and `dsp:style` with Word's):
- **Label:** the presentation point's `presStyleLbl`, `presStyleIdx` and `presStyleCnt`. All 158 cacheless data parts
  of the survey carry presentation points. With none (docx4j's own SmartArt, phase 5), the layout node's label and the
  shape's place among its shapes: that agrees with Word's points for 1,292 of 1,778 gallery shapes and 758 of 1,934
  survey shapes, phase 5's to settle.
- **`dsp:style`:** the quick style's for the label, verbatim (3,857 of 3,904); a hand-set style instead, on the
  presentation point's `prSet` or on the data point's (s82-090c0cc9ad-01), its references' colours as they stand.
- **Fill:** the theme's fill style for `fillRef idx`, its `phClr` the colours part's `fillClrLst` colour for the index,
  followed by `hueOff`, `satOff`, `lumOff` and `alphaOff` (0 but for a span), then `phClr`'s own transforms; the quick
  style's gradients with `rotWithShape="0"` (a hand style's keep the theme's). No fill: index 0, `hideGeom`, a 1D
  connector (Hierarchy 3's transitions carry a hand fill; Word caches none).
- **Line:** the theme's line style for `lnRef idx`, its `phClr` the `linClrLst` colour, the theme's own transforms on
  `phClr` dropped (kept under a hand style); index 0 is `<a:ln><a:noFill/></a:ln>`; `hideGeom` keeps the line style
  with no fill. A connector's ends from its `conn` algorithm's `begSty`/`endSty`.
- **Effects:** the theme's effect style for `effectRef idx`.
- **Hand edits:** `spPr` on the presentation point, else on the data point the shape presents: its own where it
  presents it, else the one point it presents (Name and Title Organization Chart's title box takes its transition's
  `noFill`), else none (Vertical Box List's `childText`, presenting the children, keeps the style's fill). A hand line
  is merged over the style's attribute by attribute.
- **Colour lists:** `repeat` takes the index's colour, wrapping (colorful1: 7 nodes on 5 colours). `span` (the
  default, where a list states no `meth`) runs from the first colour to the last over the count,
  `idx / (cnt - 1)`, in HSL, as offsets on the first colour (every such list in the gallery and the survey has two
  colours; a longer one is taken piecewise, unmeasured); the hue by its plain difference, either way round (187.5°
  up, accent3 to accent4; 165.6° down, accent5 to accent6), no colours part stating `hueDir`. `cycle` runs to the last
  colour at the middle and back, `min(idx, cnt - idx) / (cnt / 2)` (11 arrows: out by 1/5.5 to 5, 6 as 5, back to 1 at
  10). Colours are taken unrounded (`DrawingMLColors.resolveUnrounded`, new): a 20 % tint's hue is lost to 8 bits.
- **Results:** the gallery 1,776 of 1,778 matched shapes painted as Word's (227 of 229 diagrams), the 2 a pairing
  artefact; the survey 1,853 of 1,934 (139 of 151); every shape of every round (the harness now pairs shapes of one box,
  Radial Cycle's arcs, by their presentation point). Of the survey's 81: 25 are span offsets within 100 units of Word's
  (0.002° of hue, 0.001 % of saturation: Word's HSL arithmetic isn't plain HSL; none of 8-bit, HLS-240 or rounding
  reproduces it); pairing artefacts (Radial Cycle's arcs share one box; a geometry-off hierarchy's connectors pair
  across levels); 7 documents whose caches resolve scheme colours to RGB (`srgbClr 4F81BD` for accent1, `sysClr
  window` for lt1; unexplained, not ported); one hand line's width.

**The z-order.** Word's cache order: (1) the layout tree in pre-order, each node's children stably sorted by index plus
their positive `zOrderOff` (Picture Accent List's +4 and +2 lift within an item; Bubble Picture List's 99999 to the top
in tree order; Vertical Block List's +3 above its own item's text, not the next item); (2) hidden nodes that draw
nothing left out; (3) each node keyed by its place plus its negative `zOrderOff`, held to 0, sorted by key, a tie the
later node first (Hierarchy's connectors at -999 behind everything, the last made first; Vertical Box List's -2 behind
its own item's parent; Descending Block List's -10, three of them behind everything in reverse). Four other models
were measured and left more: insertion among the drawn shapes (177 inversions in the gallery), sibling sort (385),
moves through the whole list (95). The rule puts every diagram whose boxes are Word's, in the gallery, the survey and
every round, in Word's order (Radial Cycle's arcs, last first, checked in its caches' adjustments); the inversions left
are in geometry-off files, where pairs aren't reliable.

**A text carrier's box.** Organization Chart's text was fitted in a fifth of its box (14 pt where Word has 33): its
`rootConnector`, a hidden `sp` moving with `rootText`, was taken as the carrier whose box holds the text. Word's
`txXfrm` is `rootText`'s own box: the carrier's box now holds the text only where the carrier is a `tx` node. Text boxes
Word's: the survey 598 of 1,076 (was 368), the Organization Chart rounds 150 of 150 and 150 of 150 (were 0), Hierarchy
List's 116 of 116 (were 86); sizes the survey 925 (was 859), cr082-orgchart 119 of 150 (was 0); 144 files better, none
worse; geometry unmoved (`movers.py`, every set). Organization Chart now comes out a point over Word's (34 for 33, 37
for 36, 24 for 23): the text measure, open.

**The text box's turn.** Word turns upright text back on a quarter-turned shape: `txXfrm rot` minus the shape's turn,
held to [-180, 180) (-90 at 90, Vertical Block List; -180 at 180, Inverted Pyramid; 90 at 270, Horizontal Bullet List
6). A folded carrier adds its own turn relative to the shape, in [0, 360) (Descending Block List's carrier at -90 under
`grav`: 270). Word writes 180 either way round in different layouts; the harness compares turns modulo 360. Our
drawing of Horizontal Bullet List 6 had its text sideways; now as Word's.

**Wired in.** `SmartArt.draw`, for a diagram with no cache (or a cache the package lacks): the engine lays it out from
its layout definition (`DiagramRef.getLayoutPart`, `getStylePart`, `getColorsPart`, new), `SmartArtDrawing` writes the
cache, and `ShapeRenderer.drawDiagram` draws it as a cached one, logged at info (`render.smartart.laid_out`). Where the
layout isn't listed, the engine declines, or it fails, the list is drawn as before, `render.smartart.no_engine` now
saying why.

**The allow-list** (`allowed-layouts.txt`, from `phase4/allowed_layouts.py` on the reports): the layouts whose every
instance in the gallery and in Word's rounds, hand-edited probes included, is within 1 pt of Word's cache in every box
and every text size, a text the engine leaves unsized counting as a miss: 75. (A first list counted an unsized text as
a pass and took in the two Text Card layouts whose number, a transition's text, the engine doesn't draw; Fable's
review.) The survey is what the list is scored on: its cacheless diagrams on the 75, 97 of 157, 73 of them within 1 pt;
the 24 others mostly hand edits not yet ported (Vertical Bullet List's four, Horizontal Multi-Level Hierarchy's three,
list1's two, ...), three Organization Charts 2 to 9 pt off in their text (7 for 9, 30 for 37, 34 for 25). Stricter,
every survey instance too: 64 layouts, 31 survey diagrams drawn, all within 1 pt. **Decided 2026-11-24:** the 75
(Jason: "keep the default, 75 layouts"). The rest of the survey is its text as a list.

**Tests:** `SmartArtDrawingTest` (the colour lists on Word's values; the z-order on trees shaped as Hierarchy,
Vertical Box List and Picture Accent List; the text box's turns and a carrier's; a hand line's merge; ooxml's Basic
Block List painted as Word's cache);
`CachelessSmartArtTest` (that fixture with its cache taken away: drawn by the engine where Word's cache places each
shape; on an unlisted layout, a list). The fixture is ooxml's (Apache-2.0, `src/test/resources/smartart/README.md`).
chart-render 236 tests, core-tests 2,746, the PDF and HTML SmartArt tests: all pass.

**Unmeasured, none in the gallery or the survey:** an empty colour list under a fill or line reference (no fill) or
an effect reference (the theme's effects as they stand); a hand style's reference with no colour; a shape presenting
one point that is neither its own nor a transition (Vertical Box List's childText with one child would take that
child's hand edits). A shape's id is 0 throughout: phase 5 must number them.

**Open:** a transition's text in a `tx` node (Text Card's numbers) isn't drawn; D4's stale-cache check, and laying out a stale cache afresh; the Organization Chart point; the label rule
without presentation points (phase 5); the scheme-to-RGB documents; an explicit `hueDir`; Horizontal Bullet List 6's
text a little low in its box; the pyramids' text boxes.

**The corpus gate** (Jason: "then do the corpus gate"; register attempts 2026-11-24): b550, docx4j ed0d11319 (the
commit before), against b549 (phase 3's): 0 movers, every event count equal, so phase 4's steps (the text fit's
`TextBody` split among them) moved nothing. b551, 71af3eb01, against b550: 0 movers, every event count equal. No
document of the four corpora, nor any probe, has SmartArt (cached or not), so the gate shows that nothing else moved,
not the engine on real documents: that is the survey's evidence above, against Word's caches. Word's PDFs of the
cacheless documents, the CR's last check for phase 4, aren't in hand.

### 13.30 Phase 4 finished: Word's PDFs of the cacheless documents, and D4's stale cache (2026-11-24)

Jason: "do those 2 things to finish phase 4".

**Word's PDFs of the cacheless documents.** No new round: the round of 2026-11-18 (§10) asked Word for a PDF of each
of the 100 cacheless documents with its save, and the bridge kept them (`bridge/portfolio/s82-*/`): the original
document and Word's PDF of it, laid out at open. 99 pairs (one job left no PDF) were scored with the fidelity harness's
`score` (our PDF against Word's, line by line: the corpus gate's measure), with b550's classes (a cacheless diagram is
its text as a list) and with b551's (the engine). The documents and PDFs stay in the scratchpad (load-survey
documents, never in the repository).
- 95 documents score (4 fail to export alike, unrelated: FO validation and export exceptions). Line parity better in
  48, worse in none, the same in 47; the mean 0.749 to 0.815; lines matched to Word's 98,768 to 99,430 of 109,383. No
  page count changed. The largest: s82-2c527b89d2 0.09 to 1.00 (an Organization Chart and a Horizontal Hierarchy),
  s82-5c2407a9f8 0.09 to 0.93, s82-1908132b44 0.00 to 0.76, s82-5d200a8226 0.23 to 0.85.
- By eye (pages side by side): the engine's diagrams are Word's (s82-5d200a8226's 4-4-4 grid of boxes, its colours'
  span, Word's on its page 2 by its own page break). Two things Word draws that we don't: a diagram's background
  (`dgm:bg`, a marble picture in s82-2c527b89d2); and the page flow after an inline diagram there differs (the heading
  below it sits higher in ours, under the list too, so not the engine's).
- Ours took 79.5 s on 12 threads where the list took 26.1 s: the text fit's search, unprofiled.

**D4, a stale cache** (`StaleCache`). D4's two halves: phase 0's text check (§2), a `node` or `asst` point's text in
the data that isn't a paragraph of the cache; and the model-id check, a cached shape whose `modelId` is no point of
the data. The text half was quiet on all 229 gallery files and flagged only what was planted (sa40's changed text,
sa42's shared part); it is quiet too on Word's own caches of the 158 survey diagrams. The model-id half is quiet on the
gallery's and the survey's 3,904 cached shapes and on phase 0's whole sample (413 documents); it finds sa41 (a data
model with no node beside a cache of three shapes), which the text half misses. Word never draws the cache it is given:
it lays every diagram out at open (phase 0 §3.1). So `SmartArt.draw`:
- a stale cache is laid out afresh where its layout is listed (`render.smartart.laid_out`, "as Word does at open");
  else drawn as it is and reported (`render.smartart.stale_cache`), or with `docx4j.convert.out.smartart.cache=ignore`
  (any case) its extent left empty (D4's option, off by default);
- beside a data model with no node, nothing is drawn, as Word drew nothing for sa41 (`render.smartart.no_node`, info);
- a cache holding no shape at all beside a data model with nodes is no cache (`empty_cache`): laid out where listed,
  else D1's list (Fable's review: drawn "as it is" it was blank).
- The load survey's 6 stale documents (phase 0's sample, 9 diagrams), rendered: 8 diagrams have an empty cache beside
  a full data model, and every one of them sits in a group (6, `wpg:wgp`) or a locked canvas (2, `lc:lockedCanvas`, the
  Organization Chart and the Basic Venn), where docx4j doesn't draw a diagram at all, before and after: D4 never sees
  them. A group's is reported (`render.shape.child_not_drawn`, 5 lines in the run); a locked canvas is dropped with no
  report, a D9 gap of CR-080's drawing (Fable's review). Over every host part of phase 0's sample, 13 of 524 diagram
  references have a shape-less cache, one of them beside data with no node; none of 6,177 cached shapes names a point
  its data lacks, and no full cache sits beside data with no node, so the two new rules fire on no sampled document but
  the planted ones. A producer that wrote shape ids of its own would have every diagram reported stale and relaid where
  listed; never blanked, unless its data has no node. The ninth, a Chevron
  List whose missing text is math (the cache holds `a14:m` where the data has the math as plain runs), is the text
  check's false positive; not listed, it is drawn as before and now reported (`render.smartart.stale_cache`, seen in
  the run). A diagram in a canvas or group is a gap of its own, open.
- Tests: `CachelessSmartArtTest` (the fixture's cache kept, "Node One" changed in the data: on the listed layout laid
  out, the new text drawn and not the old; unlisted, the cache drawn; with `ignore`, nothing; a fresh cache drawn
  whatever the property says; an emptied cache laid out, or listed; a cache beside data with no node, nothing).
  export-fo-tests' synthetic SmartArt had a two-shape cache beside data with no node, which Word draws as nothing:
  its data now holds the cache's shapes as nodes, as a real file's does (`SmartArtFoTest.data`). chart-render 243
  tests, export-fo-tests 1,082: pass. The Word-PDF scoring rerun with these classes: identical. The corpora have no SmartArt, so their gate stands (b551).

**Phase 4 is done** (CR §6's gate: the gallery's layouts measured against Word's caches, each failure named, §13.1 to
§13.29; core-tests; the corpora unmoved; Word's PDFs of the cacheless documents). Open, for later: a diagram's
background; a diagram in a group (not drawn, reported) or a locked canvas (not drawn, not reported); a fresh layout of a stale picture layout loses the
cache's pictures (`relId -> null`); the text fit's time; Organization Chart's point; the Text Card numbers; the leads of
§13.27 to §13.29.
