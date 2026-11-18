# CR-082 phase 4: the layout engine measured (findings)

Begun 2026-11-18 on Jason's word ("start CR-082 phase 4"). This is phase 4's first step (§6, D1, D8): ChristopherVR/ooxml's
three layout paths run **as they are** against Word's caches, and a list of the layouts each path reproduces. **Nothing
is ported** until Jason's go/no-go (§6). The decision is in §7. Measured by an Opus 5.5 session and reviewed by a Claude
Fable 5.1 subagent (§8).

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
- **Each diagram counted by its layout's gallery class** (within 1%, engineExact). This uses the gallery's data, not
  the documents' own data, and the gallery's layout definitions, not Word 2007's (§7.4):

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
  100 cacheless documents, 9 have one: 8 of the 20 orgChart1 diagrams and 1 hierarchy2.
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
```

The run takes about 35 seconds for the gallery. Nothing it reads is committed except the layout tables in `phase4/`:
the gallery stays on the share and the corpus in `~/fidelity-cc`.
