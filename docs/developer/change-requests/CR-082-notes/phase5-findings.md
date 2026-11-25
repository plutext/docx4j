# CR-082 phase 5: a cache for docx4j's own SmartArt (findings)

Begun 2026-11-24 on Jason's word ("start CR-082 phase 5"). Phase 5 (§6, D10): SmartArt docx4j makes
(`CreateDocxWithSmartArt`, glox4j's `AddGloxToDocx`) is given the drawing cache Word would save, so that a reader that
draws only the cache (LibreOffice, a viewer, an earlier docx4j) draws it too. Implemented by an Opus 5.5 session,
reviewed by a Claude Fable 5.1 subagent (§7).

## 1. Jason's decisions (2026-11-24)

Asked before the writer was built:

- **The data model:** the full presentation model, as Word's save writes it: presentation points, `presOf` and
  `presParOf` connections, and the transitions the data lacks. The cache's shapes carry their presentation points'
  ids. (The recommendation was the cache alone, each shape the id of the data point it presents. Jason chose the full
  model.)
- **The layouts:** the 75 on phase 4's allow-list by default; the caller can ask for any layout the engine lays out,
  and an unlisted one written is logged (`smartart.cache.unlisted`). As recommended.
- **The round:** 24 Nov cleared of golden cuts for a Word round.

## 2. What Word writes beside a diagram it laid out (phase 0's sa50 and sa51)

Phase 0's sa50 and sa51 are docx4j's own SmartArt (`AddGloxToDocx` over the two CC-BY glox layouts, no cache), each
saved by Word. They show what Word adds:

- **Transitions:** a `parTrans` and a `sibTrans` point for each parent connection, each naming the connection
  (`cxnId`); the connection names them (`parTransId`, `sibTransId`).
- **Presentation points:** one for each layout node instance, in tree order (pre-order), including nodes that draw
  nothing (containers). Each has its `presName`, the point it is placed for (`presAssocID`) and its style label. A node
  with no label has only `presStyleCnt="0"`. The layout node's `varLst` is copied as `presLayoutVars`, as the
  definition states it.
- **presOf:** from each point an instance presents to its presentation point. `srcOrd` is the presentation's place
  among that point's presentations; `destOrd` is the point's place among the instance's. Only an instance with a
  geometry presents: a composite's `presOf axis="self"` gives no connection. The root presents the doc.
- **presParOf:** from each instance's presentation point to each child's, `srcOrd` the child's place.
- **Names:** Word names every unnamed `layoutNode`, `choose`, `if`, `else` and `forEach` of the definition when it
  reads it: `Name0`, `Name1`, ... in document order, a named element taking no number. A `choose` with no `else` is
  given an empty one, which takes a number after its `if`s. The presentation points use those names, and Word's save
  writes the definition so named.
- **The cache:** every shape's `cNvPr` is `id="0" name=""`. That holds in every cache Word wrote, sa50 and sa51 and the
  survey's alike, so phase 4's "number them" is moot.

## 3. The style label without presentation points (the gallery, 229 diagrams)

Phase 4 left open which label a shape takes when the data has no presentation points (findings §13.29). The rule,
measured on the gallery's PowerPoint presentation points (`StyleLabels`):

- **The name:**
  - the layout node's own `styleLbl`;
  - else that of the nearest ancestor presenting the same point (a connector's text takes its connector's);
  - else, where the node has a geometry, by the point it presents:
    - a node, or the doc: `node` and its depth, 1 to 4;
    - a parent transition: `parChTrans1D` and its child's depth;
    - a sibling transition: `sibTrans1D1` or `sibTrans2D1` by its connector's `dim`, resolved through `choose`;
    - an assistant: `asst` and its depth (unmeasured);
  - else none.

  1,936 of the 1,945 drawn layout nodes take the label PowerPoint gave them. The harness's shapes: 1,774 of 1,778
  (was 1,414 with phase 4's rule, which left 364 unlabelled, so unpainted).
- **The index and count:**
  - counted among the instances with the label that have a geometry, in tree order;
  - an instance that presents text counts as the point it is placed for; one that presents nothing counts as itself
    (Basic Target's line and dot: 6 for 3 points);
  - a second presentation of a point counts as the first where it has the first's label (a connector's text), else
    not (Basic Pyramid's `levelTx`, Hier2Level's `rootConnector1`: 0 and 0).

  Name, index and count all agree with PowerPoint on 1,412 of 1,778 shapes (phase 4's rule: 1,292). The remainder sit
  in newer layouts (Meet the Team, Text Card), whose gallery counts look stale: PowerPoint writes idx 0, 0, 1 for
  three nodes in Accent Process. They agree exactly with Word's fresh points for sa50 and sa51. Under docx4j's default
  colours (`accent1_2`, one colour a list) the index changes no paint.

## 4. Measured before the round

The engine, on sa50's and sa51's own data (no presentation points) against Word's caches:
- geometry 13 of 13 shapes at 0 EMU;
- with the label rule, paint as Word's.

The writer's output for the same two diagrams (`AddGloxToDocx`) against Word's saves:
- presentation points: equal in order, name, point, label, index, count and variables (12 and 17);
- transitions: 6 and 18, equal;
- presOf and presParOf: 18 and 30, equal;
- caches: the same shapes in the same order, the same boxes, fill, line, effects and style.

Two differences remain:
- an empty placeholder (no text) has no text body in ours, where Word writes an empty paragraph at its fitted size
  (`sz` 4300, 4100). It draws the same;
- Vertical Process Pair's arrows: Word writes `adj1 60000 adj2 50000`, ours none (below).

**Adjustments (`avLst`), a new column in the harness:** 1,589 of the gallery's 1,698 matched preset shapes have
Word's adjustments.
- Most of the rest draw the same: Word lists every adjustment of a preset once the layout states any, and writes an
  angle in [0, 21,600,000).
- The real differences, not phase 5's, recorded for the engine:
  - 2D connector arrows (Word's `adj1` 60000, or 66700 to 75000 in some layouts; ours the preset's default);
  - the pyramids' trapezoids (`adj` 55250, 81250);
  - arcs' thickness (`blockArc adj3`).

**An engine defect found and fixed:** a parent connection with no `parTransId` reads it as the schema default, `"0"`.
In docx4j's own data that is the doc's modelId, so the engine's data model took the doc for the transition, and
replaced the doc in its index. Every Word-saved file names its transitions, so the defect showed only in docx4j's own
data. A transition id now counts only where it names a transition point (`DataModel`, `SmartArtCache`).

**Not in the round:** `CreateDocxWithSmartArt`'s XSLT route, built from Hier2Level's data through
`DiagramDataUnflatten`, gave a data model of the doc point alone, so the engine laid out nothing and no cache was
written. That route is 2011 code, for `AlgHier` layouts only, and its own sample's inputs aren't in the repository.
It is wired (its presentation points are replaced), but untested on a real input. Open.

**A docx4j defect found building the round:** `RelationshipsPart.removePart` leaves the removed part's content-type
override in place (its `// TODO`). A docx4j save then names a part the package lacks. The portfolio's pre-flight
caught it. The round's builder removes the override itself. Not CR-082's; reported to Jason.

## 5. Word's round cr082-phase5 (2026-11-24, Word 16.0.20326.20318)

The round was run on Jason's standing word for CR-082 rounds; he cleared 24 Nov of golden cuts. It had 152 jobs:
- for each of the 75 allow-listed layouts, the gallery's diagram made as docx4j makes SmartArt: no presentation
  points, no presentation connections, no transitions, no cache. Once bare (`p5-<layout>-bare`), and once given its
  presentation model and cache by `DiagramCache.write` (`p5-<layout>-own`);
- the two glox files by `AddGloxToDocx`'s route, their sample points given text.

The builder is `SmartArtCacheProbes` (chart-render's tests), staged by `stage_phase5_probes.py`, read by
`read_phase5_round.py`.

The portfolio's pre-flight stopped the first staging. The bare files kept the content-type override of the cache
part the builder had removed (§4, `removePart`). They were rebuilt without it.

- **Opened:** every job silent, controls included, with no dialog. **The gate's first half passes: Word opens every
  file docx4j wrote.**
- **Our cache against Word's re-save of our file:**
  - every box and font size within 1 pt in 77 of 77 (turns compared modulo 360°, as phase 4's harness does);
  - text boxes off in 3 layouts: Vertical Action List's turned text, Inverted Pyramid (`pyramid3`) and `vProcess5`.
    These are phase 4's known text-box gaps, the same with and without Word's presentation points, so not phase 5's;
  - paint in 590 of 602 shapes. The 12 others differ only by an empty `<a:sp3d/>` Word adds, which draws nothing;
  - shape order the same in all 77.
- **Our model changes nothing in Word:** Word's save of our file equals its save of the bare one in all 75 layouts,
  every shape's box, size and paint (602 of 602).
  - Word keeps the presentation points it is given. It doesn't recompute them; it lays out afresh and rewrites the
    cache.
- **Our model against Word's own for the same data (its save of the bare file):**
  - presentation points equal in 932 of 1,121; the whole model equal in 41 of 75 layouts;
  - transitions and connections: their structure follows the points;
  - the rest is index and count: Word counts some second presentations per instance (Meet the Team's name and role:
    8 for 4 points; Circle Arrow Process 5 for 3), and gives 0 and 0 to some text presenting children or descendants
    (Interconnected Block Process, Opposing Ideas, Reverse List);
  - 9 points differ in name: a node with no geometry that Word leaves unlabelled;
  - none of it changes Word's drawing (above). The 75 bare saves are the oracle for a later rule. Open.
- **Found by the round, fixed:** each of our 75 layout parts came back with its uniqueId renamed with "#1"
  (`.../venn1#1`, the data's `loTypeId` following), so Word took the definition as a copy of its own, changed:
  - the layout parts carried empty attributes the bare ones don't (`hideLastTrans=""`, `step=""`, `st=""`, `cnt=""`,
    `axis=""`, `ptType=""` on `forEach`, `if` and `presOf`; 121 of one kind in Venn);
  - the cause is the engine. It read those attributes through JAXB's generated getters, which make an empty list of an
    absent attribute, and JAXB writes an empty list as `attr=""`. So laying a diagram out changed its definition in
    memory. That reached phase 4's drawing too: a document drawn to PDF, then saved, would have had its layout parts
    so changed;
  - `LayoutDefinition` now reads them as written (the fast deep copy, which copies fields, was never the cause:
    Fable's second review);
  - `SmartArtCacheModelTest.layingOutLeavesTheDefinitionAsItWas` pins it;
  - the rebuilt files' caches and data parts are byte-identical to the round's; only the layout parts changed.
- **The confirmation round cr082-phase5b** (the same day, 77 jobs: the own files rebuilt with the fix): every job
  silent. Word kept every layout's uniqueId (no "#1"). Its saved layout part is byte-identical to its save of the
  matching bare file in all 75 layouts. The caches compare as in cr082-phase5.

**Phase 5's gate passes:** Word opens every file docx4j wrote silently, and the cache in Word's re-save matches
docx4j's within phase 4's tolerance (boxes and font sizes within 1 pt) in all 77.

**Open, for a later step:**
- the presentation points' index and count for the layouts where Word counts differently. Word's drawing doesn't
  change, and the 75 bare saves are the oracle;
- an empty placeholder's text body;
- the 2D connector arrows', pyramids' and arcs' adjustments;
- the 3 text boxes (phase 4's);
- `CreateDocxWithSmartArt`'s XSLT route on a real input.

## 6. The regression gate

Phase 4's geometry gate (every set, gallery, survey and rounds; `movers.py` per shape), m41 against m40: 0 worse, 0
better. Paint, text boxes and font sizes are unchanged in the gallery and the survey (1,776 of 1,778; 1,853 of 1,934).
Every Word-saved diagram carries its presentation points and names its transitions, so neither the label rule nor
the transition fix reaches them. After the round's fix (`LayoutDefinition` reading list attributes as written), m42
against m40: again 0 worse, 0 better. Tests:
- chart-render: 253, all pass;
- docx4j-core-tests: 2,746, all pass;
- the PDF and HTML SmartArt tests (`SmartArtFoTest`, `SmartArtHtmlTest`, `NoteRelationshipsFoTest`): 24, all pass.

## 7. Review

A Claude Fable 5.1 subagent reviewed the diff before commit. It found nothing blocking; three medium findings and some
low ones:

- **Applied:**
  - `SmartArt.writeCache` wrote the data model and renamed the layout before adding the drawing part. A failure there
    left the presentation model with no cache, and a retry was then declined. The data and layout are now restored.
  - A content point with no parent connection was placed under the doc by the engine with synthetic transition ids,
    so the model named points the data lacks. Such a data model is now declined, as is one with a point of two
    parents.
  - The tests now check that every id the model names resolves, after writing and after replacing.
  - The writer's javadoc was corrected: what it changes in the data, the ids unique per data part, and that Word's
    transition points also carry `spPr` and text.
- **Not applied:** that a `conn` with no `dim` should default to 1D. The gallery says otherwise: Basic Process's and
  its kin's sibling connectors state no `dim`, and their 54 drawn nodes are all `sibTrans2D1`.
- **Noted:** `CreateDocxWithSmartArt` now writes a cache whenever chart-render is on the classpath (D10, for phase 7's
  CHANGELOG).

The 77 files the round is built from are byte-for-byte the same under the changes.

A second review, of the round's fix (`LayoutDefinition` reading the list attributes by reflection), found it sound:
- a list stated is read as before;
- the `opens` it needs is there.

It also showed the switch to a classic deep copy unneeded: the fast copy copies fields, so it keeps absent attributes
absent. That switch was reverted. The files are the same as those of cr082-phase5b.

## 8. Organization Chart's text a point over Word's (2026-11-24)

Jason, after phase 5: "fix the org chart text size". Phase 4 had left it open (§13.29): Organization Chart's text was
a point over Word's (34 for 33, 37 for 36, 24 for 23). The boxes were Word's; the round cr082-orgchart had 119 of 150
sizes right.

**Ruled out, measured:**
- **The font.** The harness measures Aptos in Akasia, docx4j's metric clone. Its advances and its GPOS kerned widths
  equal real Aptos's to 0.001 pt, Aptos 2.00 equal to 2.01.
- **The hierarchy's scale.** It doesn't separate the right sizes from the wrong ones.
- **A fit threshold.** Word accepts 0.145 pt of slack in Radial Cycle but rejects 0.157 in Organization Chart.
- **"Word fits unkerned."** That fixed every Organization Chart but made Radial Cycle, Radial List, Horizontal and
  Labeled Hierarchy, Basic Pyramid and Horizontal Bullet List a point small: gate m43, 35 files better, 22 worse;
  reverted.

**Word's rounds**, on Jason's standing word (24 Nov cleared), each made of one-node Organization Charts holding a
single text, the frame's width stepped so that the box's room crosses the text's width at a target size:
- **cr082-orgfit** (5 jobs, 126 diagrams, 0.025 to 0.03 pt steps). Word's threshold is the plain advances plus the
  font's legacy `kern` table, exactly: Assistant at 37 and at 24, Spoke at 29, AVATAR at 30 and Minimum at 30. Word
  doesn't use the GPOS `kern` feature, which Java applies and which holds pairs the table lacks. Aptos's table has
  11,103 pairs; Assistant's "ss" (−33 units) is GPOS's alone, as is Spoke's "Sp" (+8).
- **cr082-orgspace** (9 jobs, 135 diagrams, 0.02 pt steps). Texts with 1, 2 and 4 spaces at 30, 34 and 37 pt: Word
  measures a space exactly, so it isn't rounded to a twip.
- **cr082-orgprec** (3 jobs, 63 diagrams, steps of 12 to 13 EMU, 0.001 pt):
  - at that precision Word's widths differ from the exact glyph sum by a few thousandths of a point, either way:
    Minimum at 30 0.002 to 0.003 pt wider, AVATAR at 30 0.002 to 0.003 narrower, the gallery's "Node Two has" at 34
    0.007 to 0.008 wider;
  - no rounding grid reproduces all fifteen measured brackets; it is Word's own arithmetic;
  - the gallery's Organization Chart, whose room exceeds the exact width by 0.0025 pt, falls on that knife-edge.
    That is found and measured, not reproduced.

**The fix:** a diagram's text is kerned as Word kerns it.
- `KernTable` (docx4j-core) reads a TrueType file's legacy table, in design units.
- `ChartFonts.withFontKernTables()` gives a face that table where its file has one.
- `TextStyle` then leaves the font unkerned and adds the table's pairs to widths. `Drawing` draws runs at those places,
  so the PDF, the HTML and the cache agree with the fit.
- `SmartArt` uses it to fit and to draw (Word's cache, the engine's layout, the cache writer). Charts and WordArt keep
  GPOS, as Word wasn't measured there.
- A face drawn from a file without the table is kerned as before. Akasia, docx4j's Aptos clone, has none, so docx4j as
  it ships draws Aptos text as before. The fix applies where the real face is installed, as on Windows.

**Gate:**
- With Word's Aptos registered from scratch (`-Dsmartart.fonts`, never committed), m44 against m42:
  - sizes 6 files better, 0 worse;
  - cr082-orgchart 135 of 150 (was 119); Hierarchy List 116 of 116 (was 110); a Radial Cycle file exact;
  - geometry 0 movers.
- Without it (Akasia), m45: nothing moves.
- The 15 cr082-orgchart sizes still a point over are the gallery's "Node Two has" knife-edge above. The same text
  stands in the moves and scales rounds' Organization Charts.

**Open:** the knife-edge's arithmetic.

**Charts and WordArt** (Jason: "determine whether a similar kern fix would also help Charts and WordArt by measuring
there"). Word's round **cr082-kernsrc** set "Assistant Spoke AVATAR" in Aptos 36 pt five ways:
- body text, a plain text box, flat WordArt and warped WordArt (`build_kern_source_probes.py`, with CR-083's builder);
- a chart's title, `kern="1200"` and `kern="0"`, on docx4j's own clustered-column test chart;
- a one-node Organization Chart (the control).

`read_kern_source_round.py` reads Word's PDF content streams. Within a TJ string glyphs stand at their plain
advances, and a word's adjustments summed are its kerning, give or take Word's rounding of glyph positions (a few
units of 2048). What each separates:
- "Assistant": the table gives +8, GPOS −25 ("ss" −33 is GPOS's alone);
- "Spoke": the table −49, GPOS −41 (weaker, 8 units apart);
- "AVATAR": −342 either way, so 0 means not kerned.

| text | Assistant | Spoke | AVATAR | kerned by |
|---|---|---|---|---|
| chart title, kern 1200 | +8.2 | −49.2 | −354 | the legacy table |
| chart title, kern 0 | (+8.2) | (+4.1) | 0 | not kerned |
| SmartArt (control) | +16.4 | −47.1 | −324 | the legacy table |
| body text, text box, WordArt flat and warped (6 pages) | −24.6 | −32.8 | −332 | GPOS |

What this shows:
- Word kerns **chart text as it kerns SmartArt**, by the font's legacy table, and honours `kern`. docx4j's charts kern
  by GPOS, so the same fix applies to them: their `ChartFonts` kerning by the table.
- Word kerns **WordArt** (and text boxes and body text) by GPOS, which docx4j's WordArt drawing already does. No
  change is needed there.
- The pages without `w:kern` were kerned too: Word's save gave the document a styles part whose rPrDefault has
  `w:kern w:val="2"`.
- **docx4j's PDF of body text is kerned as Word's.** Word's save of ks1-text was converted by docx4j's PDF export,
  with Word's Aptos registered and again with Akasia. FOP places each glyph by its own `Td`, and the gaps less the plain
  advances give its kerning: Assistant −23.4, Spoke −40.0, AVATAR −338 in both runs. That is GPOS, as Word's body text
  is (Word's PDF: −24.6). docx4j sends a run Word kerns to the font's kerned twin, so body text needs no change.
- **The chart change** (Jason: "then do the chart change"):
  - `ChartImages`, a chart's SVG and picture for every output, now draws in `ChartFonts.withFontKernTables()`. A
    chartex chart, drawn there by its own renderer, takes the mode too; only a classic chart's title was measured.
  - The CR-037 gate uses it as well (`ChartRenderGateTest.fonts`; `-Dcharts.kernTables=false` for the old kerning,
    `-Dcharts.fonts=<dir>` to register faces docx4j doesn't ship).
  - With the shipped fonts (Carlito, Akasia: no table) the gate is unchanged, 531 of 665 probes, either way.
  - With Word's Calibri and Aptos registered it is 121 either way. The real Calibri's line metrics put every text about
    1.75 pt from where the oracle has Carlito's, so that run doesn't compare positions anyway. Not one probe differs
    between the two kernings:
    - no gate text in Calibri has a pair on which the two disagree;
    - the 131 Aptos pairs that disagree are in labels below `kern`'s 12 pt.
  - The round's own chart (ks2), drawn by `ChartImages` with Word's Aptos, splits its title's SVG runs at exactly the
    table's pairs: `[A][ssis][t][ant Spok][e][A][V][A][T][AR]`. Nothing at "ss" or "Sp", where GPOS would kern.
  - The gate's open "Y-Values" item (Excel kerns "Va" but not "Y-" in Calibri) is not this: both of Calibri's tables
    have "Y-" (−117). It stays open.

## 9. Text Card's numbers (2026-11-24)

Jason: "fix the Text Card numbers". Phase 4 had left it open (§13.29): a transition's text in a `tx` node isn't
drawn. Text Card Short Line Number's and Side Line Numbered's number ("01", "02", ...) is a `numberText` node whose
`presOf axis="self" ptType="sibTrans"` presents the card's sibling transition, which holds the number as its text.

**The cause:**
- the shape's text was found: `SmartArtLayout.text` reads every presented point;
- but the shape's points, which the text fit works from, were `MoveWithMerge.sources`, the content points alone;
- so the number was fitted as no text: no size and no text body. Word has 48 pt.

**The fix:** a transition a node presents that has text of its own is among the shape's points. `MoveWithMerge`
(merging by content points) is unchanged.

**Gate** m47 against m45 (shipped fonts):
- text sizes 7 files better, 0 worse:
  - both numbered Text Cards 9 of 9 (were 5);
  - Numbered Dots Horizontal and Vertical, Numbered Title List and Alternating Circle Process, which present
    transitions' text too;
  - a survey Name and Title Organization Chart;
- geometry 0 movers; paint and text boxes unchanged.

**The allow-list:** regenerated by `phase4/allowed_layouts.py` from m47. m45 regenerates the committed 75 exactly;
m47 adds just the two numbered Text Cards, every instance now within 1 pt in box and size: 77 layouts. Test:
`SmartArtCacheModelTest.aTransitionsTextIsAPointOfTheNodePresentingIt`. A Claude Fable 5.1 subagent reviewed the change and found nothing wrong.

**Unmeasured, in no gallery or survey file:** a node presenting both a content point and a transition with text
(`presOf axis="des"` with no `ptType`, over labelled transitions). Its custom text size, and its one point's hand
edits, would then count both points.

## 10. Radial List's text sizes, and the survey's Labeled Hierarchies (2026-11-24)

Jason, of phase 4's open list ("Labeled Hierarchy with three top nodes, and the horizontal variant's band; Radial
Cycle with 3 spokes; Radial List's sizes"): "go ahead with those two", that is Radial List's sizes and a look at why
the survey's Labeled Hierarchies are off. Radial Cycle was fixed in phase 4 (§13.20; all within 1 pt, and listed).
The band shrink stays stopped: three rounds didn't find its function, and no survey document has bands.

**Radial List.** Phase 4 put its geometry right (§13.21), but its children's text came out at 51 pt in every probe,
where Word has 29 to 65.
- The cause: `childNode` is sized by `secFontSz`, 65 from its root, with its own `secFontSz` rule down to 5. The
  engine took a node as sized by `secFontSz` only where its `primFontSz` is defined from it, so `childNode` was taken
  as `primFontSz`-sized. It had no `primFontSz` start or rule, so it wasn't fitted, and its descendants' text was shown
  at 0.78 of 65.
- The fix: `LayoutFont.sizingVariable` takes a node that nothing gives a `primFontSz` (no constraint, deferred size or
  rule reaching it), but something gives a `secFontSz`, as sized by `secFontSz`. It is then fitted by that start and
  rule, its text at the fitted size.
- Gate m48 against m47: text sizes 11 files better, 0 worse. Round cr082-radiallist 76 of 76 (was 46), and the
  gallery's Radial List; geometry 0 movers, paint unchanged.
- The allow-list, regenerated from m48, adds `radial2` alone: 78 layouts.
- Test: `SmartArtCacheModelTest.aNodeGivenOnlyASecFontSzIsSizedByIt`. Reviewed by a Claude Fable 5.1 subagent: a
  secFontSz defined from the node's own primFontSz doesn't count. Follow-up: `FontGroups` unions only primFontSz
  equality groups, so a secFontSz group over differently named nodes would be fitted node by node (Radial List's is
  one name, equalised by name).

**The survey's Labeled Hierarchies.** Three of them are off: s82-00e97867c4-01, -0b1e20ee77-01 and -263fd318d6-01.
In each, every shape is matched, but boxes or connector bends are off by up to 28.7 pt. None has bands. All three are
hand-edited:
- s82-00e97867c4-01: hand scales (`custScaleX`/`Y` 75 to 91 %) and neighbour moves (`custLinFactNeighborX`/`Y`) on
  the level shapes;
- s82-0b1e20ee77-01: hand scales up to 166 %, custom text, a neighbour move;
- s82-263fd318d6-01: hand scales of 300 to 610 % and moves of 100 to 500 % on every level shape. (Its data points
  also carry 53 `a:xfrm` boxes; none is a box of Word's cache, so they are stale and not hand-set boxes: §11.)

Labeled Hierarchy's hand edits were never measured; phase 4 measured Hierarchy List's (round cr082-hlist) and
Organization Chart's. Fixing them would take a round of that kind (hand scales and moves on the level shapes, and a
hand-set box). Open.

## 11. Word's rounds cr082-lhedit and cr082-lhedit2: Labeled Hierarchy's hand edits (2026-11-24)

Jason: "do the Labeled Hierarchy hand edits round". Both rounds were run on his standing word for CR-082 rounds (24 Nov
cleared): `build_labeled_edit_probes.py` (and its `shrink` mode), every diagram cacheless, on the gallery's Labeled
Hierarchy (hier5: one top node, so no bands), the edits on level1Shape and level2Shape.
- cr082-lhedit: 3 jobs, 40 diagrams, all silent (to-vm 443, Word 16.0.20326.20318). le1 hand scales, le2 moves,
  le3 the three survey files' edits on the gallery's tree at their frames.
- cr082-lhedit2: 3 jobs, 17 diagrams, all silent (to-vm 445). custScaleY under 100 % on one shape at a time.
- cr082-lhedit3: 3 jobs, 20 diagrams, all silent (to-vm 447): generated trees (three and four branches, an uneven
  one), their presentation points docx4j's own (`DiagramCache.write`, the cache then removed; Word kept them, and
  the layout's uniqueId), shrunk shapes.
- cr082-lhedit4: 2 jobs, 11 diagrams, all silent (to-vm 449): the rule's blind test, each probe's predicted step in
  its title before Word ran it. Jason, after round 2: "yes, it is worth another round".

**Already within 0.01 pt: 21 of the 40** (22 within 1 pt). The unedited tree at four frames, every shape scaled up
(custScaleY over 100 %) or in width alone (root 150 % and 400 % / 200 %, a child or leaf 150 % or 50 % wide, every
child 150 % wide), every move across (custLinFactNeighborX and custLinFactX, ±30 %, a scaled shape moved), and a
leaf moved up (its drop straight).

**A bend without bendPt end is halfway across the gap after the moves.** Every move up or down was off by the
connector alone: the shapes were where Word puts them. Organization Chart's and Hierarchy's connectors state
`bendPt="end"`, and there the bend keeps its distance from the moved destination (phase 4 §13.8, §13.9). Labeled
Hierarchy's connector states no bendPt. There Word bends halfway between the two ends as the moves leave them, whichever
end moved:
- the root moved down 30 % (le2-03, custLinFactNeighborY; le2-06, custLinFactY): the bend is halfway across the
  33.5 pt left between it and its children, not at the packed bend;
- Node Two moved down or up 30 % (le2-09, -10), and moved by both forms at once (le2-14), and Node Three moved by all
  four (le2-15): the bend halfway between the root's bottom and its moved top, and from it to its child likewise.
- Ported: `AlgConnector.route1D` adds half of each end's move where bendPt isn't end, the whole destination's where it
  is. le2 15 of 15 within 0.01 pt (was 8), le3's moves alone within 0.01 pt.
- The rule reaches every bent hierarchy connector without bendPt end. Measured: Labeled Hierarchy's vertical bends,
  either end moved (le2), and Horizontal Multi-Level Hierarchy's horizontal bends with the source moved (the survey).
  Unmeasured: a horizontal bend's moved destination, and the organisation charts' auto-ended hanging and assistant
  connectors (no case in the gate moves one). The gate (per shape, against m49): 6 files
  better, 0 worse, text sizes unchanged. Better: the survey's Labeled Hierarchies s82-00e97867c4-01 (1715920 → 300571
  EMU summed) and s82-263fd318d6-01 (5114611 → 2697851), and four of its Horizontal Multi-Level Hierarchies, whose
  connectors also state no bendPt (s82-0b2ae5f6ed-13 now exact, -09 within 1 pt, -11 and -12 nearer). Two of their
  bends moved 89 and 9 EMU further from Word's (-10, -14, a move the frame clamps), inside their 0.1 pt residual.
- Tests: `SmartArtAlgorithmsTest.bendHalfwayAfterMovesWithoutBendPtEnd`. `hierarchyHandMoves` now states Organization
  Chart's `bendPt="end"`, which it had been testing without saying.

**A shape shrunk in height: Word measures it at its own height.** Every remaining miss of round 1 had a level shape
with custScaleY under 100 %. Word packs and draws such a shape as we do: it keeps its top, its subtree follows its
scaled bottom, siblings stay top-aligned. Its whole drawing was smaller, though, by 0.2 to 7 %, centred in the frame.
The rule, found by a Claude Fable 5.1 subagent from rounds 1 to 3 (60 cases, the moves aside) and confirmed blind by round 4:
- **Word fits twice.** The first fit is the lin's, to the drawn extent D, as the port's. The second multiplies it
  by a step on the bisection's grid (1/1024 near 1): x/1024 for x = 1012 (the root at 91 %), 1009 (one child at
  50 %), 954 (the root at 50 %), and so on; every final scale is the first fit's times an integer x, to 0.01.
- **What the second step measures (M2).** The shrunk shape is measured at its own unscaled height, centred on what it
  draws: drawn [t, t + sH], measured [t - (1 - s)H/2, t + sH + (1 - s)H/2]. An enlarged shape is measured at its
  own height too, inside what it draws. A hierRoot's box is the union of its shape's and its row's measured boxes,
  centred on what the hierRoot draws (its shape's top to its subtree's bottom). A row's box is the union of its
  items' boxes, centred on the row's drawn extent. M2 is the top hierRoot's height. So each level halves a
  shrink's growth:
  - (1 - s)/2 for the root;
  - (1 - s)/4 for a leaf in the root's row (the uneven tree's B: 0.125 at 50 %, twice a deeper shape's);
  - (1 - s)/8 below it, at any depth;
  - growth in sibling branches overlaps rather than adds (every leaf of three branches at 50 % is 0.125, as two
    of them; lt1-three-03);
  - an enlarged parent takes in its child's growth (lv2-04: Node Two 150 % over Node Five 50 %, no step).
- **The step's test.** The step is Word's bisection (`AlgLinear.gridScale`) of (F / M2) × (F / D), F the frame
  along the flow: the frame over the measure, times the first fit's own slack. A plain F / M2 misses 33 of the 60
  cases by a grid step, and F / M2 plus the slack misses 3.
- **Blind (round 4): 10 of 11 as predicted.** Among them: the uneven tree's A at 50 % (998), A1 (1011), B at 30 and
  70 % (990, 1009); a three-branch root at 30 % in 432 × 260 (1014, where the slack decides); Root and A1 at 50 %
  (938), Root, A and B at 50 % (903). The 11th, Node Two 150 % over Node Five 50 %, was as predicted (no step) but
  the port's first cut measured the enlarged shape at its drawn height; fixed.
- **Across too.** The survey's s82-00e97867c4-01 is width-limited, three leaves narrowed (custScaleX 85 to 91 %),
  and Word cut it by 1012/1024. The same measure across the tree (each shape at its own width, centred on what it
  draws; each hierRoot and row centred on its drawn extent), with the step the tighter of the two axes', puts it
  within 0.01 pt (8 EMU; 1.9 pt off after the bend fix, 28.7 pt before it). One file, not a round.
- Ported: `AlgHier.measuredExtent` (top-down hierarchies, either axis; a shape directly under its hierRoot), the
  step in `AlgLinear.fit` for a lin holding a hierarchy, and `LayoutNode.linFitted`, so that `AlgHier.placeScaled` keeps the
  lin's scale rather than putting it back on its own grid.
- All four rounds: 86 of 88 within 0.01 pt, 88 within 1 pt (were 30 of 88 within 0.01 pt; round 1 was 21 of 40
  before this section's fixes). The two at 0.19 pt (every child at 85 %, and two leaves at 70 %: the same measure,
  a knife-edge) need the level's h as exactly 2/3 of its w. The layout states fact 0.66667, and every unscaled level
  shape in Word's caches is 2/3 of its width to the EMU, so Word holds it as 2/3. Not ported: it would touch every
  layout stating such a fact.
- The survey: s82-0b1e20ee77-01 and s82-00e97867c4-01 are within 0.01 pt (against m49 they were 6.4 and 28.7 pt
  off). The gate (per shape, 15 sets) against the bend fix
  alone: 2 files better, 0 worse; against m49, 7 better, 0 worse (by each file's largest error; summed over its
  shapes, the bend fix leaves s82-50c0711da2-01, a Horizontal Multi-Level Hierarchy 220 pt off, 9334 EMU worse
  over 58 shapes), text sizes unchanged. The survey 69 exact, 93
  within 1 pt of 158 (were 68 and 89).
- Tests: `SmartArtAlgorithmsTest.hierarchyInALinShrunkShapeSecondStep`. Readers in the scratch folder (`lab/step.py`,
  `lab/extra.py`, the subagent's `rule/model.py`).
- Not measured: s82-263fd318d6-01's scales of 300 to 610 % on 30 shapes under hand moves of up to 500 %, still off.
  Nor are: a left-to-right hierarchy (no step: `measuredExtent` gives none where a hierRoot isn't top-down), a
  shrunk shape inside a composite part (none either), a lin holding a hierarchy across the flow (the step is for a
  top-down lin only), a tree that fits its frame at scale 1 (the lin returns before the step), and several top
  nodes with a shrunk shape (every probe had one).

## 12. Word's round cr082-scaleaxes: the leads §11 left, and Basic Process's rule walk (2026-11-24)

Jason, after §11: "could those two rules apply to solve any of our other outstanding CR-082 issues?", then "do a round
covering leads 1 and 2", then "yes, go ahead with the Fable analysis and port". The round was run on his standing word
for CR-082 rounds: `build_scale_axes_probes.py`, 63 diagrams with no cache, all silent (to-vm 451 and 452).
- hm1 to hm4 (40 diagrams) are Horizontal Multi-Level Hierarchies: the gallery's tree, and flat trees as the survey's,
  each at the survey's frames with its hand scales.
- pc1 to pc3 (23 diagrams) are Basic Process: the survey's s82-0b2ae5f6ed-06 frame (432 × 73 pt), round
  cr082-handedits's he2 frame (6.5 × 0.9 in) and a tall one (432 × 200 pt), under custScaleX and custScaleY pairs.

**Lead 1 is not reproduced.** The survey's Horizontal Multi-Level Hierarchies s82-0b2ae5f6ed-09 to -14 and
s82-090c0cc9ad-01 are each Word's drawing at 1023/1024 of ours. That is one grid step, as Labeled Hierarchy's second
step. All 40 probes are exact, though, with those files' own hand scales and moves at their frames. So the step
comes from something the probes lack, not from the edits. The survey's labels are long, custom-sized Cyrillic text;
the probes' are short. Each file is within 0.36 pt. Left open.

**Lead 2 is not the clamp.** In s82-0b2ae5f6ed-06 every node's drawn height is custScaleY × min(its unscaled height,
the frame). A trial held the height to the frame before the hand scale (`AlgLinear.arrange`), and gated 1 better and
4 worse. Among the worse were he2-process1-cross-04 and -05, where Word holds the scaled height. It was reverted. The
round then showed that even the unedited diagram at 432 × 73 pt is off. Word makes Basic Process's nodes taller when
the text needs it. That is the rule list our engine read only in part.

**The rule walk (found by a Claude Fable 5.1 subagent).** Basic Process's node states its rules in this order:
primFontSz 18, h fact 1.5, primFontSz 5, h INF. Word tries them in that order. The engine took the lowest floor
(5) at once and never applied the h rule. The subagent read Word's caches of 134 Basic Process diagrams: this round's
pc (23), and rounds cr082-grow (44), -scale (18), -handedits (19) and -lin (30). It set them beside our own measure's
need tables. Measured, to the EMU where a height is named:
- **The growth is a step.** Word's height is base × (1 + 3k/64) × custScaleY, with k a whole number: 1, 2, 4, 11 and
  13 were seen. Here base is the node's constraint height, 0.6 × its width before custScaleX. 3/64 is the rule's 1.5
  in 32nds (an inference). It is not a bisection: no fixed font's test gives 67/64 in pc1-04, -06, -09 and -11.
- **One k for the row.** Every node grows by the same k, each times its own custScaleY. The lin's fit (its widths and
  spacing) is unchanged, the taller nodes are centred, and the connectors follow.
- **Where Word grows to.** F0 is the largest size that fits ungrown. Word grows for the band above it: F0 + 1, and the
  sizes above that keep its line count, 18 at most. Inside a band the height the text needs is its size times a
  constant (4.146 pt a point in he1-scale-01, 5.313 in pc1-survey-01). An added line raises that by 1.17 or more.
  Measured against the node's height instead, a wide node's added line can look small: 0.19 of he1-scale-01's
  102.45 pt, inside the 0.08 to 0.11 of a band step. So the port compares per point. k is the fewest steps that
  hold the band's top.
  - pc3-tall-02 grows to 14 (k 4), where 15 would add a line.
  - pc3-tall-03 grows to 18 (k 11, past 1.5).
  - lin4-widths-02 grows to 18 (k 13), and its 2/3 copy -01 to 12 (k 13).
  - he1-05 grows to 18 (k 2); sc5-05 and sc5-11 to 18 (k 1).
  - Three readings are refuted: grow until 18 fits, the largest size within 1.5, and the fewest steps (k 1).
- **The box.** Where the band's height would pass the lin's box, Word takes one step if that fits, else none, and
  never fills the box. pc1-03, -04, -06, -09 and -11 had room for 2 to 7 steps and took 1. A node already held to
  the box doesn't grow (13 diagrams).
  - The one step is also refused where 0.6 × the drawn width passes the box. he2-04 had room for two and took none.
    One diagram supports this; pc2-03's step is refused by the box alone.
- **The text then.** The font is the largest size that fits the final box, 18 at most. This holds in all 39 diagrams
  where the first rule fails or the box holds.

**Not converged.** These parts of the port are fitted guesses, recorded as such in `RuleWalk`:
- **Rows scaled below 1 across.** With every node at custScaleY 0.8, pc3-tall-02 grew 4 steps. he1-10 and sc5-09
  (X 1, Y 0.8, a 400 pt frame) wanted 4 for 18 and took none. sc5-11 (Y 0.9) wanted 1 and took it. Three ports were
  gated on the Basic Process sets:
  - No limit: 14 better, 2 worse (he1-10, sc5-09, which were exact).
  - At most one step: pc3-tall-02 stays off, he1-10 and sc5-09 worse.
  - Growth only where one step suffices: 12 better, 0 worse, but pc3-tall-02 and pc1-10 stay off.
  - Kept: with custScaleY below 1, growing for 18 only where one step holds the text, any band below 18 as measured.
    This is the only reading that fits all four uniform-scale cases.
- **A row whose nodes' custScaleY differ** takes one step at most (pc3-tall-01, the survey's scales in a tall frame:
  Word 11 pt, k 1).
  - Where one node is scaled among unscaled ones (pc1-13 to -15, pc2-05, the survey's s82-0b2ae5f6ed-06 and
    s82-2f1699761b-01), the unscaled nodes fill the box exactly, off the grid. The lin's fit is then a grid step lower
    (1023/1024): a second pass whose mechanism is open. These stay off.
- **pc1-10** (X 1.2, Y 0.8): Word took k 4 and we take 2. It sits on a 12 pt line-break knife edge (Word's inner
  width is 0.01 pt from our flip), and its fonts are now right.
- **The scaled-up font anomaly** of phase 4 §13.4 and §13.5 is untouched. In boxes hand-scaled up, Word's font is
  below the largest that fits, and there the first rule holds.

**Ported.**
- `RuleWalk` reads a tx node's own rules, in order, for a finite h fact between two font rules, under a horizontal
  lin. Where the row's fitted size is below the first rule's, it computes the band, the steps and the box's refusal.
  It then sets each node's `ruleGrowth` and caps its text at 18 (`ruleCapPt`, read by `TextFit.bounds`).
  - Unmeasured, and so left ungrown: a size above the fit whose text is wider than its box at any height, and a row
    that doesn't fit even at 5 pt ungrown.
- `AlgLinear.arrange` draws the growth and doesn't fit it: the run's scale is kept. It records each node's height
  before the hold (`LayoutNode.linCross`).
- `SmartArtLayout.layout` then lays out and fits a freshly built tree once more. A laid-out tree is not re-laid
  safely: forcing a second pass over the same tree with no growth moved 11 gallery and 17 survey diagrams. A fresh
  tree moved none.
- Tests: `SmartArtTextFitTest.ruleWalkGrowsTheNodesBetweenItsFontRules`, `ruleWalkGrowsNothingWhereTheFirstRuleHolds`,
  `ruleWalkRefusedByTheBoxTakesOneStep`, `ruleWalkBandEndsWhereALineIsAdded` (he1-scale-01's and pc3-tall-02's needs),
  `ruleWalkParsed`.
- Reviewed by a Claude Fable 5.1 subagent. It re-derived pc3-tall-02 and -03, lin4-01, he1-05 and pc1-10 through
  the code. It found the band's jump measured against the height (fixed, per point, with the test above). It also
  found the 0.6 × width gate applied to the target as well as to the one step (now the one step only, as measured),
  and "two diagrams" for that gate (one). The gate was unchanged by the fixes.

**Results.**
- pc: 15 of 23 exact (was 5). lin 70 of 70 (was 68), he 28 of 29 (was 27), scale 64 of 64 (was 62), grow 44 of 44
  (unchanged). The 8 still off are pc1-10, the mixed rows (pc1-13, -14, -15, pc2-01, -05) and pc2-02 and -04
  (0.23 pt, as before).
- The gate against bf7c33ad7 (per shape, the 15 sets, plus pc and grow): 17 diagrams better, 0 worse, all Basic
  Process. The gallery's three Basic Processes stay exact (their text fits at 18). The survey's two stay off (the
  mixed rows), so the survey is unchanged at 69 exact, 93 within 1 pt.

**Reach.** Only Basic Process (process1) states the walk as ported. A scan of the gallery's and the survey's layouts
found these related rule lists, none ported:
- Vertical Process (process2) states primFontSz 18, w fact 4, primFontSz 5: a w rule. In s82-2aa7dd53a6-01 (unedited)
  Word's node is 2.085 times the layout's width, on neither grid. It needs its own round.
- Closed Chevron Process and Vertical Chevron List (chevron2) state an h val first, then their font rules: absolute
  values. Our geometry there is off for other reasons.
- Rules that state a size before any font rule are unmeasured: AccentedPicture's desText, CircularPictureCallout,
  hProcess9, bProcess3's connectorText, and the connTx of Horizontal Multi-Level Hierarchy, hierarchy2, hierarchy5
  and radial1.

**Rounds that would decide the open points** (the subagent's specs, in the scratch folder's `fit-order/SPEC.md`):
- R1, one step or the most allowed: pc1-01 at frames of 74 to 84 pt.
- R2, custScaleY below 1 in a tall frame: he1-10 at Y 0.95 to 0.7, with and without X 0.8.
- R3, a band whose top needs 15 to 20 steps.
- R4, mixed rows: pc1-14's node 1 at four scales and three frames.
- R5, Vertical Process's w rule.

## 13. Word's round cr082-rulewalk: the rule walk's open points, R1 to R5 (2026-11-25)

Jason, after §12: "do the rounds covering R1 to R5". The round was run on his standing word for CR-082 rounds, with
25 November cleared and rw5's labels allowed by him in the VM's session: `build_rule_walk_probes.py`, 91 diagrams with
no cache, all silent (to-vm 453 and 454).
- rw1 to rw4 (75 diagrams) are Basic Process: pc1-01 at frames 73 to 200 pt high (rw1); every node at custScaleY 100
  to 70 %, plain and with custScaleX 80 and 120 %, at the gallery's 650 × 400 pt (rw2-scaley); pc1-10 at widths 98 to
  102 % (rw2-knife); the middle label lengthened from 9 to 40 words at 432 × 200 and 432 × 400 pt (rw3); one node
  hand-scaled among unscaled ones at three frames (rw4).
- rw5 (16 diagrams) is Vertical Process (process2) with one-line labels of several lengths and one three-line
  label, at the survey's
  s82-2aa7dd53a6-01 frame (356.25 × 159 pt) and twice as tall. The builder reads that file's five labels from the
  survey's copy when it builds; they are not in the repository.

With §12's port the engine had 23 of the 75 Basic Process diagrams exact and 5 of the 16 Vertical Process ones.

**The range (found by a Claude Fable 5.1 subagent, `fit-order2/SPEC.md` in the scratch folder).** A size rule between
two font rules is a search of 32 steps from the constraint's value to the rule's fact times the constraint's
reference:
- Basic Process states `h = 0.6 w` and `rule h fact 1.5`: h runs from 0.6 w to 1.5 w, each step 0.9 w / 32. That is
  §12's 3/64 of the base, which matched only because 1.5 × 0.6 = 1.5 − 0.6. At most 32 steps: 2.5 times the base.
- Vertical Process states `w = 1.8 h` and `rule w fact 4`: w runs from 1.8 h to 4 h, each step 2.2 h / 32. All 11
  grown widths of rw5 are on that grid within 1 EMU (k 3 to 26). §12's formula would have given 4 × 1.8 h / 32.
- rw3's heights are the same in the 200 and 400 pt frames: the step doesn't depend on the frame. The largest k seen
  is 31; 32 itself is untested.

**The search, where no node is hand-scaled across the run.** Word takes the largest size up to the first rule's
(18) that some step from 0 to 32 holds, every node's height held to the run's box, at the fewest steps. A step past
the box is held to it. The text is then the largest size that fits the final box. Every such diagram follows it: the 36
in the subagent's table (whose need tables exist), and he1-05 and sc5-05 beside them:
- rw1: frames 73.01 and 74 pt give 13 pt at one step (14 needs 74.39); 75 to 78 give 14 at two (15 needs 79.74);
  80 gives 15 with the height 80.000, the fourth step (80.858) held to the box; 81 to 100 give 15 at four; 200 gives
  18 at sixteen.
- rw3: 18 pt at 16, 22 and 28 steps for the 9, 12 and 15-word labels; then 15 at 25 and 31, 14 at 27, 13 at 28 and
  12 at 29. In each of those five the next size needs 34 to 40 steps, past the range.
- The older sets agree: pc1-01 (13, one step), pc3-tall-03 (18, 11), lin4-01 (12, 13: 13 pt is wider than the box
  at any height), lin4-02 (18, 13), he1-05 (18, 2), sc5-05 (18, 1).
- This refutes two of §12's readings. The band's top is not the target: rw1-13 and six rw3 diagrams go past it to 18,
  and five rw3 diagrams to the largest size within the range. And the box's refusal doesn't leave one step: rw1-03 to
  -06 take two, the most the box allows. §12's data had every tall diagram's band top at 18 or the box binding at one
  step, so both readings fitted there.

**Vertical Process.** The same search with the axes swapped reproduces all 16 rw5 diagrams: their geometry within 1
EMU and their fonts. rw5-05 (26-character labels) and -08 (a three-line label) take 9 pt, since 10 pt needs a width
past 4 h. The survey's s82-2aa7dd53a6-01 has rw5-01's labels and frame, but not its drawing: its fonts are now
exact (5 of 5), and its nodes are 86.15 pt wide where Word's are 85.22, which is 28.4 steps, off the grid. Left open.

**Not converged.**
- **Rows scaled below 1 across, every node alike** (27 diagrams, 18 new). §12's reading holds in every one, but no
  single mechanism was found. The subagent tried four and records what refutes each: the search in the drawn box, the
  search bounded by the unscaled height, the walk on the unscaled geometry followed by one step, and the band crossed
  by one step only where it adds a line. rw2-scaley: Y 0.95 needs no growth; Y 0.9 takes one step to 18; Y 0.85 to
  0.7 take none, though 18 needs 3 to 8. §12's clauses stay, as fitted.
- **One node hand-scaled among unscaled ones** (rw4, pc1-13 to -15, pc2-01 and -05). Where that node's text is short,
  the row grows for 18 (16 steps) wherever the scaled node's height at 16 steps stays within the box, and the unscaled
  nodes then stand past it (rw4-04: 119.04 pt in a 73 pt frame). Otherwise the row fills the box: the unscaled nodes
  at the box, the scaled one at the box times its custScaleY. The lin's fit is then one grid step lower (1023/1024),
  which keeps these rows 0.11 pt off even with the fill, so the fill is not ported (the subagent's S5). Where the scaled
  node holds the long label (rw4-05, -10, -15), 11 pt at 0, 2 and 4 steps has no reading.
- **custScaleX 1.2** (rw2-knife, rw2-scaley-15 to -21, pc1-10: 17 diagrams). Word's font disagrees with our measure
  before any walk: in rw2-scaley-15, 18 pt fits ungrown by our measure, and Word writes 17 and grows nothing. Measured
  at the unscaled width, 17 doesn't fit either. This is phase 4 §13.4 and §13.5's anomaly in a node hand-scaled wider,
  not the walk.

**Ported.**
- `RuleWalk.of` takes the step from the node's size constraint across the run: its own (`h refType=w`), or its
  parent's for it. The step is (rule fact ÷ constraint fact − 1) / 32, at most 32 steps. It accepts a vertical run with
  a w rule.
- `RuleWalk.growRow`: where no member is hand-scaled across, the search above. Rows with a member scaled across keep
  §12's band, its one step on refusal and its clauses. Where their band's top needs more than 32 steps, a box shorter
  than the range still leaves one step, as §12 did; a box that holds the range leaves none (unmeasured).
- `AlgLinear.arrange` draws the growth on either axis. Its hold to the box is what fills the box on a step past it.
- Tests: `SmartArtTextFitTest.ruleWalkTakesTheLargestSizeTheBoxAllows` (a sweep of frames, each against the search,
  with a step held to the box and two steps where the box refuses), `ruleWalkScaledRowRefusedByTheBoxTakesOneStep`
  (§12's one step, now for a row hand-scaled to 95 %), `ruleWalkTakesTheLargestSizeWithinTheRange`,
  `ruleWalkWidensAVerticalRun` (a small Vertical Process), and `ruleWalkParsed` (the step from the constraint, the
  parent's constraint by name or by point type, none without one or with a bound only).
- Reviewed by a Claude Fable 5.1 subagent, which recomputed the counts, the k values and the survey file's width, and
  ran the tests against mutants of the step, the range's end, the search, its hold and the run's thickness: each is
  caught. It found the parent's constraint matched by name only (Office's layouts address children by point type),
  a bound taken as the size, and a scaled row whose band needs more than 32 steps left with none where §12 took one:
  all three fixed; the gallery has no instance of any, and the gate is unchanged by them.

**Results.**
- This round: Basic Process 49 of 75 exact (was 23). rw1 is 13 of 13, rw3 16 of 16, and rw2-scaley 1 to 14 are exact.
  The 26 still off are 11 of the 17 custScaleX 1.2 diagrams and rw4's mixed rows (15). Vertical Process 16 of 16 (was 5).
- The older Basic Process sets are unchanged: pc 15 of 23, lin 70 of 70, he 28 of 29, scale 64 of 64, grow 44 of 44.
- The gate against 290d3bacc (per shape and per font, the 15 sets): 1 diagram better, 0 worse. The survey's Vertical
  Process s82-2aa7dd53a6-01 moved from off to within 1 pt, its fonts now exact. The survey is 69 exact, 94 within
  1 pt (was 93). The gallery's Basic and Vertical Processes stay as they were: their text fits at 18.
- Module tests: 264 run, 0 failures (4 skipped).

**Rounds that would decide what is left** (the subagent's specs, `fit-order2/SPEC.md` §4):
- R6, rows scaled below 1: 18 at exactly two steps (Y 0.88 to 0.86); pc3-tall-02 with its label lengthened; pc1-04
  at frames 76 to 150; he2-04's gate at frames 66 to 73.
- R7, mixed rows: whether the first node or the scaled one decides; two scaled nodes; rw4-05's series continued; and
  whether a scale along the run alone brings the lin's 1023/1024.
- R8, the range's end: labels whose 15 pt needs 2.41 to 2.6 times the base.
- R9, custScaleX above 1: Word's text box in a node scaled wider, read from the cache's txXfrm.

## 14. Word's round cr082-rulewalk2: rows hand-scaled across, the range's end, nodes scaled wider (2026-11-25)

Jason, after §13: "do the rounds covering R6 to R9". The round was run on his standing word for CR-082 rounds, 25
November cleared: `build_rule_walk2_probes.py`, 68 Basic Process diagrams with no cache, all silent (to-vm 455 and
456). Every label is the gallery's or the builder's own English.
- rw6 (19): every node at custScaleY 89 to 86 % at 650 × 400 pt; pc3-tall-02's deck (custScaleX and Y 80 %) with its
  middle label 9 to 14 words; pc1-04 (custScaleY 80 %) at frames 76 to 150 pt; he2-04 at frames 64.8 to 73 pt.
- rw7 (27): one or two nodes hand-scaled among unscaled ones, the long label in the first, second or third node;
  node 2 at 90 and 50 % in frames up to 400 pt; node 3 at custScaleX 90 % alone.
- rw8 (7): the middle label 19 to 25 words at 432 × 400 pt. rw9 (15): node 1 at custScaleX 100, 120 and 150 %, its
  label one to five clauses long.

With §13's port the engine had 39 of the 68 exact.

**Rows hand-scaled across, every node alike (found by a Claude Fable 5.1 subagent, `fit-order3/SPEC.md` in the
scratch folder).** Word runs §13's search on the unscaled geometry, then fits the text in the drawn box at the step
it found. The unscaled geometry is the text at the width before custScaleX and the height before custScaleY, held
to the box. This replaces §12's band and its clauses:
- rw6-05 to -09 (X and Y 80 %, 432 × 200 pt) take 4, 10, 10, 15 and 15 steps: the unscaled search's for 18 pt at the
  unscaled width (135 pt). The font is 14 in all five, the largest the drawn box holds at those steps. The search in
  the drawn box (17, 17, 24, 24, 30 steps) and the unscaled height at the drawn width (10, 10, 15, 15, 20) are both
  refuted.
- rw6-10 to -13 (Y 80 %, frames 76 to 100 pt) take 2, 4, 4 and 4 steps, rw1's at the same frames, with fonts 11, 12,
  12 and 12 in the drawn box.
- Two clauses remain, each measured on both sides:
  - Where the unscaled box holds 18 ungrown and the drawn box doesn't, one step is taken if it holds 18, two never:
    rw2-scaley-03 (Y 90 %) and -13 take one; rw6-01 to -04 (Y 89 to 86 %, 18 needing two steps) take none and write
    17. This answers R6's question (i).
  - Where the unscaled node is already held by the box, one step that gains nothing is taken where the held box would
    hold a larger size at the unscaled width than the drawn box does: rw6-18 and -19 (frames 70 and 73) take it,
    rw6-16 and -17 (64.8 and 66) don't, and pc1-03, -06, -09 and -11 take it. This replaces §12's 0.6 × width gate,
    whose boundary lay between 66 and 70.

**Mixed rows.**
- The first node hand-scaled, its text short, the long label unscaled: the row grows for 18 at its unscaled step,
  unbounded by the box. Where the first node's drawn height at that step stays within the box, the row is drawn so,
  the unscaled nodes past the box (rw4-04 and rw7-mixed-04: 119.04 pt in a 73 pt frame). Else every node is filled
  to its hand scale times the box, its text the box's (rw7-mixed-07: node 1 at 0.95 × 73.01, node 2 at 73.01, node 3
  at 0.5 × 73.01). The first node decides: rw7-mixed-07 and -08 swap the scales of nodes 1 and 3.
- In both, where a node reaches or passes the box, the lin's fit is one grid step smaller (1023/1024, about the run's
  centre), in 24 of 24 such rows, and the heights follow the stepped width. Its cause is open; it is ported as the
  measured factor (`AlgLinear.RULE_LIN_STEP`).
- Another node hand-scaled with short text (rw7-mixed-05, -06, -13, -14): §13's plain search, and no step.
- A scale along the run alone (rw7-along, node 3 at custScaleX 90 %): the plain search, no step. A scale along does
  not bring the 1023/1024 (R7's question iv).
- The scaled node holding the long label: the unscaled search, as for uniform rows, exact where the box binds
  (rw7-mixed-01, -09 and -10, rw7-long-01 and -03).
- Every node scaled differently with the first node's drawn height past the box (pc2-cross-01, one diagram): the fill
  with the first node as the reference. Fitted.

**The range's end.** rw8: 15 pt at 25 steps (19 and 20 words), 15 at 31 (21 to 23), then 14 at 27 (24 and 25 words,
where 15 needs 2.65 times the base). All on the grid and all exact with §13's port. The 32nd step itself is still
untested: the word counts stepped over its 1.9 % window. `MAX_STEPS` stays 32.

**Nodes scaled wider (custScaleX above 1).** Word's text rectangle (txXfrm) there is the drawn shape less the usual
insets: no special text box. But the walk doesn't grow for that node's text (rw9-10 none; rw9-15 only node 2's two
steps), and its font is a point below our fit at the drawn width (17 where we fit 18) while 17 doesn't fit at the
unscaled width either. Word wraps that text at neither width. Not converged.

**Not converged.**
- Tall boxes with the text in a scaled node: rw6-14 and -15 (frames 120 and 150) take 4 steps where the unscaled
  search takes 16; rw7-long-05 to -08 take 12, 12, 4 and 1 (fewer at 400 than at 200 pt for 50 %); rw4-05, -10 and
  -15; pc3-tall-01. Every step Word takes is the unscaled search's for some size, so the step is the unscaled
  geometry's, but which size it stops at is not found. Nine readings were tried. The port takes the full unscaled
  search there: these are its misses.
- The two clauses above, the lin's step, the wrap in nodes scaled wider, the 32nd step, and the fill's reference
  where every node is scaled (one diagram).
- rw7-long-02 and -04 sit on a line break of the 9-word label at 9 pt (our need table and our fit differ there by
  0.5 pt).

**Ported.**
- `RuleWalk.growRow` classifies the row. With no node scaled across, or with an unscaled first node and every scaled
  node's text short, §13's search. With the first node scaled and every scaled node's text short, the first rule's
  size at its unscaled step, unbounded, drawn past the box or the fill. Otherwise the unscaled search, its two
  clauses, and the fill where the first node's drawn height passes the box (its reference the unscaled node where
  there is one, else the first node).
- The unscaled width is never taken narrower than the drawn one: in a node scaled wider Word wraps at neither width,
  and the drawn width keeps rw2-scaley-19 and -20 as Word draws them.
- `LayoutNode` gains `ruleUnheld` (drawn past the box), `ruleFill` (the box the fill holds the row to) and
  `ruleLinStep`. `RuleWalk.carry` copies them to the second pass's tree. `AlgLinear.arrange` steps the run's fit by
  1023/1024 where `ruleLinStep`, and draws the fill or the unheld growth.
- §12's band (`bandTop`, `BAND_JUMP`), its need bisection and its 0.6 × width gate are removed, with the band's test.
- Tests: `SmartArtTextFitTest.ruleWalkScaledRowTakesTheUnscaledStep` (the unscaled and drawn walks separated),
  `ruleWalkScaledRowTakesOneStepForTheFirstRuleOnly` (a sweep of custScaleY 99 to 80 %, one step taken, two never),
  `ruleWalkScaledRowHeldByTheBoxTakesOneStep` (a sweep of frames under the unscaled height, both outcomes), and
  `ruleWalkFirstNodeScaled` (the overshoot, the fill, the 1023/1024 step on the nodes and the spacing about the run's
  centre, none where every node stays inside the box, and another node scaled with no step). The held test uses a
  variant of the test layout that states the size constraint as Basic Process does, on the node.

**Results.**
- This round: 60 of 68 exact in geometry (was 39). The 8 off are the tall boxes (rw6-14 and -15, rw7-long-05 to -08)
  and the 9 pt line break (rw7-long-02 and -04). rw9-10 and -15 are exact in geometry, their fonts a point over
  Word's (scaled wider).
- The earlier Basic Process sets, against §13's port: pc 22 of 23 (was 15), he 29 of 29 (28), cr082-rulewalk 64 of 75
  (49); lin, scale, grow and Vertical Process unchanged.
- Across those sets and this round, 47 diagrams better and 3 worse, each in a group left open above: pc3-tall-01 (a
  tall box; exact before only by §12's one step for mixed rows) and rw7-long-04 and -08 (the 9 pt line break, and a
  tall box). Among those still off, five tall-box diagrams are further off than with §13's port (rw4-mixed-10 and
  -15, rw6-scaled-14 and -15, rw7-long-06, by up to 38 pt): the full unscaled search overshoots where Word stops
  short. Round R10 is for them.
- The gate against 78a37d3f2 (per shape and per font, the 15 sets): 1 better (he2-process1-cross-05, 1 pt to exact,
  by the fill), 0 worse. The survey's two Basic Processes don't move: their text is custom-sized, which the walk
  leaves as fitted. Word draws the fill and the 1023/1024 step there.
- Module tests: 266 run, 0 failures (4 skipped).
- Reviewed by a Claude Fable 5.1 subagent, which recomputed every step, font and count above and ran the tests against
  mutants (HEAD's walk, the search in the drawn box, two steps for 18, no clauses, no lin step, the lin step along
  only, the fill's reference). It found the unscaled width narrowed for a node scaled wider, which had cost
  rw2-scaley-20 (now never narrower than drawn: rw2-scaley-20 and -19's fonts kept), and the fill's reference taken
  from the first node in a mixed row (now the unscaled node, as stated). Neither moved any other diagram. It also
  found two cases untested (no lin step where every node stays inside the box, and the stepped spacing and
  centring): both now tested.

**Rounds that would decide what is left** (the subagent's specs, `fit-order3/SPEC.md` §5):
- R10, the tall-box shortfall: pc1-01's deck at Y 80 % in frames of 105 to 400 pt, the same at X and Y 80 %, and
  rw7-long's node 2 at 120, 150, 300 and 600 pt.
- R11, the 32nd step: the 21-word label with the width stepped so that 15 pt needs 2.46 to 2.52 times the base.
- R12, nodes scaled wider: node 1 at custScaleX 150 and 120 % with one-line labels of 20 to 44 characters, to read
  Word's break width.

## 15. Word's round cr082-rulewalk3: tall boxes, the range's end, nodes scaled wider (2026-11-25)

Jason, after §14: "can we prepare rounds R10 to R12 in parallel?". The round was run on his standing word for CR-082
rounds, 25 November cleared: `build_rule_walk3_probes.py`, 63 Basic Process diagrams with no cache, all silent (to-vm
457, the VM's 404). Every label is the gallery's or the builder's own English.
- rw10 (34): every node at custScaleY 80 % at 432 wide and frames 105 to 400 pt, the same with custScaleX 80 %, and
  node 2 at custScaleY 90 and 50 % in frames of 120 to 600 pt.
- rw11 (10): the 21-word middle label at 400 pt high and widths of 99.5 to 95 % of 432 pt.
- rw12 (19): node 1 at custScaleX 150 and 120 % with labels of 20 to 44 characters, the others one word; and the
  five-clause label in node 1 at custScaleX 100 to 150 %. Word's PDF gives node 1's line breaks.

With §14's port the engine had 40 of the 63 exact.

**Tall boxes (found by a Claude Fable 5.1 subagent, `fit-order4/SPEC.md` in the scratch folder).** §14's open point
is two things.
- **The size is bounded by the fill, not by the box.** Where a scaled node holds the text, or every node is scaled
  alike, the size is the largest up to 18 whose text, at the drawn width, fits the node's height in the fill (its
  custScaleY times the box, over the first node's), and which some step holds in the unscaled geometry. The step is
  that size's fewest.
  - rw10-tall-12 to -14 (custScaleX and Y 80 %, frames 105, 110 and 115) take 2, 2 and 3 steps: 16, 16 and 17 pt's
    steps at the unscaled width, the size set by the drawn width against the box. §14's held search gave 18 at 4
    steps at all three.
  - Node 2 at custScaleY 50 % among unscaled nodes: the walk goes for 14 pt at 2 steps in a 150 pt frame and 15 at 4
    in 200 (its fill 75 and 100 pt); Word then writes 8 and 9 pt in the drawn box. The same text in node 1 at the same scale and frame (rw7-mixed-10) takes 4 steps where node 2
    takes 1 (rw7-long-04): the fill's reference is the first node.
- **The collapse.** Where that size is the first rule's 18, Word redoes the walk for the size the drawn box at 18's
  step holds, and draws that size's step.
  - rw10-tall-04 to -11 (custScaleY 80 %, frames 120 to 400): 18 at 16 steps (119.16 pt within 120); the drawn box
    there holds 15; 15's step is 4; Word draws 4 steps and 12 pt at every frame from 120 to 400. From 105 to 115,
    where 18 isn't reached, it draws 12 to 14 steps and 15 pt: a taller box draws shorter nodes.
  - Node 2 at 90 %: 12 steps and 15 pt at every frame from 120 to 600. At 50 %: 1, 1, 2, 4, 1, 1, 1 steps for frames
    100 to 600, as Word draws them.
  - rw4-mixed-15 and pc3-tall-01 likewise.
  - Not in a row scaled alike along the run: rw10-tall-15 to -22 and rw6-05 to -09 (custScaleX and Y 80 % on every
    node) keep 18's step at 14 pt: 4 steps in rw10-tall-15 to -22 and rw6-05, 10, 10, 15 and 15 in rw6-06 to -09. Fitted: "scaled alike along" and "scaled the same both ways" fit the same
    13 diagrams.
- **The clauses.** The first rule's size at one drawn step is unchanged. §14's "held unscaled node" clause becomes:
  where the walk ends at no step and its size is above the drawn box's ungrown fit, one step that gains nothing.
  Besides rw6-18 and -19 and pc1-03, -06, -09 and -11, this gives rw7-long-01, -04 and -08, rw10-tall-29 and -32 to
  -34 and pc3-tall-01, and none where the two agree (rw4-mixed-05, rw7-long-02, rw6-16 and -17). §14's clause tested
  the held box at the unscaled width; this one tests the fill at the drawn width. No measured row tells them apart.

**The 32nd step is taken.** rw11-04 to -07 draw 2.5 times the base to the EMU (rw11-04: 2118639 EMU); rw11-01 to -03
take 31 steps; from 96 % wide the size drops to 14. `MAX_STEPS` 32 inclusive is right.

**Nodes scaled wider.** The one-line labels wrapped at Word's own sizes (29 pt and below), so the round didn't
isolate a break width. What the PDF shows is that every line Word draws fits the drawn text width at its size and
the next word wouldn't: at Word's size the breaks are the drawn width's. Our geometry is exact in all 19, but Word's
font is a point below our fit in 15 of them. It refuses sizes with room to spare by both width and height: rw12-03
refuses 25 pt with 4.5 pt of width and 15 pt of height to spare. Yet it accepts others at smaller margins (rw12-15 at
about 1 pt, by lines times their pitch). So no width and no height allowance explains it. It is Word's autofit in a node scaled wider, by a rule not
read: the same family as rw9-10 and -15, rw2-knife-01, -02 and -06 and rw2-scaley-16 to -21. Also seen there:
rw2-scaley-16 to -18 (custScaleX 120 %, custScaleY 95 to 85 %) are drawn at the unscaled height, off the step grid.

**Not converged.**
- Why the collapse happens only where 18 was reached, and why not in a row scaled alike along (or scaled the same both
  ways: R13 separates them). The one-step clauses have no mechanism beyond the measurements.
- Three choices of the port that no measurement pins: the size's step searched unbounded by the box (it differs only
  where a node's fill passes the box), the collapse's size taken in the drawn box unheld, and "alike along" asking
  custScaleY equal as well as custScaleX (R13 should include a row with custScaleX equal and custScaleY not). The
  fill's reference is the first node with text.
- Word's font in a node scaled wider, and the unscaled height of rw2-scaley-16 to -18 (R14).
- The lin's 1023/1024 step, and the fill's reference where every node is scaled differently (one diagram).

**Ported.**
- `RuleWalk.growRow`, the branch for a scaled node holding the text: the size bounded by the fill at the drawn width,
  its step in the unscaled geometry, the collapse (not in a row scaled alike along), and the two clauses. The other
  branches are unchanged.
- Tests: `SmartArtTextFitTest.ruleWalkScaledRowCollapsesWhereTheFirstRuleIsReached` (a sweep of frames against the
  rule, a taller box drawing shorter nodes), `ruleWalkScaledRowIsBoundedByTheFill` (node 2 at 50 % at rw10-tall-30's
  geometry, a frame where the box's bound would give another step; and the same text in node 1, a frame where the
  reference moves the step) and `ruleWalkRowScaledAlikeAlongKeepsTheFirstRuleStep` (rw6-05's geometry, both readings
  separated). The existing tests pass unchanged.
- Reviewed by a Claude Fable 5.1 subagent, which recomputed the counts, the steps and the rw12 margins and ran the tests
  against mutants (HEAD's branch, no collapse, the collapse everywhere, no clauses, the reference 1, the box's bound).
  It found the fill-bound test passing with the box's bound too (its label needed no growth): rewritten as above, the
  reference case added. It also found the three unpinned choices above and comment slips, all recorded.

**Results.**
- This round: 63 of 63 exact in geometry (was 40): rw10 34 of 34 (was 11), rw11 10 of 10, rw12 19 of 19. rw12's
  fonts are a point over Word's in 15, as before.
- §14's round: 68 of 68 (was 60). cr082-rulewalk: 67 of 75 (64); the 8 still off are all custScaleX 120 %
  (rw2-knife-01, -02, -06, rw2-scaley-16 to -19 and -21). pc 23 of 23 (22). lin, scale, grow, he and Vertical Process
  unchanged.
- 35 diagrams better, 0 worse across those sets. The gate against 98bc2be31 (the 15 sets): 0 better, 0 worse.
- Module tests: 269 run, 0 failures (4 skipped).

**Rounds that would decide what is left** (the subagent's specs, `fit-order4/SPEC.md` §5):
- R13, the collapse's exception: every node at custScaleX 80 % with custScaleY 90, 70 and 50 %; at X and Y 90 % and
  70 %; node 2 alone at X and Y 80 %; pc3-tall-01's deck at other frames.
- R14, nodes scaled wider: labels short enough to stay one line (the height alone decides) and two-word labels whose
  first word nearly fills the width (the break alone decides); the same in an unscaled node of the same drawn size;
  and rw2-scaley-16's deck at other frames for the unscaled height.

## 16. Word's round cr082-rulewalk4: the collapse's exception, nodes scaled wider (2026-11-25)

Jason, after §15: "R13/R14". The round was run on his standing word for CR-082 rounds, 25 November cleared:
`build_rule_walk4_probes.py`, 42 Basic Process diagrams with no cache, all silent (to-vm 459, the VM's 406). Every label
is the gallery's or the builder's own English. The only survey-derived values are cr082-scaleaxes's three custScale
pairs, already in `build_scale_axes_probes.py`.
- rw13 (12), at 432 x 200 pt:
  - every node at custScaleX 80 % with custScaleY 90, 70 and 50 %, and with custScaleY 90/70/50 % and 50/70/90 %
    node by node;
  - every node at X and Y 90 % and 70 %;
  - node 2 alone, then node 1 alone, at X and Y 80 %;
  - pc3-tall-01's edits at 150, 300 and 400 pt high.
- rw14 (30):
  - node 1 at custScaleX 120 and 150 % in the 650 x 400 deck, with labels short enough to stay one line, or a long
    word and "Beta";
  - four of those labels in unscaled nodes as wide as node 1 is drawn (frames 780 and 975 x 400);
  - every node at custScaleX 120 % with custScaleY 95, 90 and 85 %, at 432 x 200 and 650 x 400.

With §15's port the engine had 34 of the 42 exact.

**The collapse's exception (found by a Claude Fable 5.1 subagent, `fit-order5/SPEC.md` in the scratch folder).**
§15 kept the first walk's step in a row "scaled alike along". The round refutes that and the isotropic reading too:
- rw13-alike-02 and -03 are alike along (X 80 %, Y 70 and 50 %) and Word redoes the walk: k 1, 11 and 10 pt, where
  §15 kept k 4.
- rw13-alike-01 (X 80 %, Y 90 %) is not isotropic, and Word keeps k 4.

What fits every row: the step is kept where the drawn box at it holds the first rule's size times the hand scale
along, floor(18 x custScaleX). rw13-alike-01's box at k 4 holds 14 = floor(14.4); -02's holds 12 and -03's 11. -06
(90 %) holds 16 and -07 (70 %) 12, both kept. pc3-tall-01's edits redo at every frame, and so does every row with
custScaleX 1 (floor(18) is never below the first rule's size). All 50 measured rows whose walk reaches 18 in a scaled
node agree: 20 kept, 30 redone. "custScaleY at least custScaleX on the text node" fits the same rows. The two
readings differ on rw13-alike's deck for X 80 % with Y between 77.3 and 80 % (the band moves with the geometry), and
in mixed rows: there an unscaled member (floor(18) is not below 18) forces the redo, as §15 did. No probe reaches a
mixed row whose walk collapses, so that part is fitted.

**Nodes scaled wider (custScaleX above 1).**
- The walk is in the unscaled geometry here too, the width before custScaleX. §14 had held it to the drawn width.
  The size walked is at most the first rule's over the hand scale along, floor(18 / custScaleX).
  - rw14-wide-25 to -27 (every node X 120 %, Y 95, 90, 85 % at 432 x 200) take k 14 at every custScaleY, which is 15
    pt's step at the unscaled width, and write 15. No drawn-width reading gives 14 at all three.
  - Sizes below 18 are walked at their own size: rw2-knife-01 takes 13 pt's unscaled step.
- Where every node is scaled wider and shorter and the text's fit in the drawn box ungrown is 18 exactly, the row is
  drawn at the unscaled height, custScaleY not applied. rw14-wide-28 to -30 are the same deck as rw2-scaley-16 to -18, all drawn at
  88.55 pt; at custScaleY 85 % 18 fits by 0.64 pt. At 80 % it doesn't, and the row walks with custScaleY applied. This
  is one deck at one frame: fitted. A row whose text fits above 18 (short labels) is left as drawn, its text at its
  fit: unmeasured, and capping it at 18 would set short labels far below Word's autofit for them.
- **The font: the hand scale's, not the box's.**
  - The same labels in unscaled nodes as wide as node 1 is drawn (rw14-wide-17 to -24) are exact, fonts included.
  - In node 1 scaled wider, Word's font is a point below our fit in most cases. "Iota" and "Epsilon" are exact
    (Gamma's size sets the row there).
  - No wrap width, inset or height allowance explains it. rw14-wide-07 accepts 19 pt with 2.1 pt of width to spare.
    -03 refuses 35 pt with 4.5 pt, and -06 refuses 20 pt with 8.1 pt. All three share the node geometry and have
    30 pt or more of height to spare.
  - It is the scaled node's own text: rw9-wide-06 to -09 and -11 to -14 write 18, while -10 and -15 write 17.
  - A trial cap at 17 mended 13 fonts and broke 8, so it is out. Not ported.

**The port** (RuleWalk; `trial.diff` beside the spec, applied as is):
- growRow's branch for a hand-scaled node holding the text: the collapse is skipped where every member fits
  floor(18 x custScaleX) in its drawn box at the walk's step (replacing "alike along").
- fitsAtUnscaled: the width is the drawn one over custScaleX for every scale, and the size tested in a node scaled
  wider is at most floor(18 / custScaleX).
- Where the ungrown fit is the first rule's size exactly and every node is scaled wider and shorter, every node's
  growth is 1 / custScaleY (the unscaled height), its text capped at 18. Textless nodes take the growth too
  (unmeasured).

New tests in SmartArtTextFitTest:
- `ruleWalkCollapseIsKeptWhereTheDrawnBoxHoldsTheScaledSize` replaces §15's alike-along test.
- `ruleWalkNodeScaledWiderWalksAtTheUnscaledWidth`.
- `ruleWalkRowScaledWiderDrawsTheUnscaledHeight`.

Each new test fails on §15's engine. The test-side model now takes the exception and the width as parameters, so each
test checks that the readings the data refute give another step on its fixture:
- "alike along", "isotropic" and "never";
- the drawn width, and the unscaled width uncapped.

The block list's nodes are wider than Basic Process's, so the fixtures use the test's long label. They separate the
readings; they don't reproduce Word's steps (with that label, X 80 % Y 70 % keeps). The third test pins the text at
18 at the unscaled height, a fit above 18 drawn as it is, and a row scaled wider and taller drawn at its height. A
Claude Fable 5.1 subagent's review found the unscaled height applied to fits above 18 (fixed as above) and three
mutants the third test let through (now caught). The existing tests pass unchanged.

**Results.**
- This round: 42 of 42 exact in geometry (was 34): rw13 12 of 12, rw14 30 of 30. Fonts: the 11 rows of a node scaled
  wider a point over Word's (two in rw14-wide-12), as before, and rw14-wide-28 to -30's 18 against 17.
- cr082-rulewalk: 71 of 75 (was 67): rw2-knife-01 and rw2-scaley-16 to -18 now exact. The 4 still off are all
  custScaleX 120 %: rw2-knife-02 and -06, rw2-scaley-19 and -21.
- §15's and §14's rounds (63, 68), pc 23, grow 44, lin 70, he 29, scale 64 and Vertical Process 16: unchanged.
- 12 diagrams better, 0 worse, no font moves worse. The gate against 47a91fffc (the 15 sets): 0 better, 0 worse.
- Module tests: 271 run, 0 failures (4 skipped).

**Not converged.**
- The redo's mechanism, and the exception's band (X 80 % with Y between 77.3 and 80 %).
- The font in a node scaled wider above the first rule's size: rw14 (11), rw12 (15), rw9-10/15, rw2-knife-06. The
  procedure is not read.
- The unscaled height: one deck at one frame. The 18 / custScaleX target: one deck, plus consistency elsewhere.
- rw2-scaley-19 and -21: one step Word takes that the clauses don't give. rw2-knife-02 and -06: knife edges of the
  13 pt wrap.
- The lin's 1023/1024.
- Of §15's unpinned choices, this round pins only the exception (the two readings above). The unbounded step search,
  the collapse's size in the drawn box unheld, and the fill's reference are untouched: no row of the round exercises
  them.

**Rounds that would decide what is left** (`fit-order5/SPEC.md` §5):
- R15 (about 16 diagrams):
  - every node X 80 % at custScaleY 77.5 to 79.5 %;
  - every node X 120 % Y 90 % at other widths and frames;
  - node 1 alone at X 120 and 150 % with Y 90 %;
  - rw2-scaley-19's deck at Y 82, 78 and 72 %.
- R16 (about 30): the autofit in a node scaled wider.
  - One label at custScaleX 120 % with the margin at the next size swept from 0 to 10 pt.
  - The same label at custScaleX 105 to 150 %, and in an unscaled node beside one scaled wider.
- R15 and R16 ran next (round cr082-rulewalk5, section 17). The review adds two items they don't cover: node 2 alone
  at X 80 % Y 90 % among unscaled nodes with a long label at 432 x 300 and 400 (a mixed row whose walk collapses),
  and every node at X 120 % Y 90 % with short labels and with a label fitting about 21 pt (the unscaled height above
  18).

## 17. Word's round cr082-rulewalk5: the collapse's band, nodes scaled wider, the font in a node scaled wider (2026-11-25)

Jason, after §16: "do the rounds covering R15 and R16", then, on how a round is run, "let's do R15/R16 that way": one
Claude Fable 5.1 subagent did the analysis, the port, the tests and a draft of this section, in its own git worktree;
the Opus session ran the round, checked the port (its tests against §16's engine, the round's counts) and committed.
The round was run on his standing word for CR-082 rounds, 25 November cleared: `build_rule_walk5_probes.py`, 46 Basic
Process diagrams with no cache, all silent (to-vm 461, the VM's 408). Every label is the gallery's or the builder's
own English.
- rw15 (15): every node at custScaleX 80 % with custScaleY 77.5, 78, 79 and 79.5 % at 432 x 200 (the band between
  §16's two readings); every node at custScaleX 120 % custScaleY 90 % at 400, 480, 540 and 600 x 200, and at 650 x 300
  and 800 x 400; node 1 alone at custScaleX 120 and 150 % with custScaleY 90 %; rw2-scaley-19's deck at custScaleY 82,
  78 and 72 %.
- rw16 (31): node 1 at custScaleX 120 % with "Internationalisation Beta", the frame stepped so that node 1 is drawn 185
  to 200 pt wide in 1 pt steps, and "Alphabetic" at 188 to 202 in 2 pt steps; the first label at custScaleX 105, 110,
  130 and 150 %; the same label in node 2, unscaled, beside node 1 scaled, and with no node scaled.

With §16's port the engine had 37 of the 46 exact in geometry.

**The collapse's band (found by a Claude Fable 5.1 subagent, `fit-order6/SPEC.md` in the scratch folder).** §16 left
the exception as two readings: the step kept where the drawn box holds floor(18 x custScaleX), or where custScaleY is
at least custScaleX. The band refutes the first and shows what the redo is:
- rw15-band-01 to -04 (X 80 %, Y 77.5 to 79.5 %) take k 3 at 13 pt, all four. The first reading keeps k 4 (14 fits the
  drawn box there) and writes 14; the second redoes the walk for the drawn box's fit, 14, whose step is 0, then one step:
  12 pt. Word's k 3 is 17 pt's step at the unscaled width, the same at every custScaleY, and 17 is the drawn box's fit
  taken back into the unscaled node: 14 / 0.8 = 17.5.
- So the redo's size is the drawn box at the walk's step read in the unscaled coordinates: in a node scaled along below
  1, the largest size whose text, at the unscaled width, fits the drawn height over custScaleX (the box and the text
  shrunk alike); else the drawn box's own fit, as §15 had it. Where that size is the first rule's (the text at 18 x
  custScaleX fits the drawn box) the step stands; else the walk is redone for it. No separate exception is needed.
- Every measured row agrees (56 collapsing rows): rw13-alike-01, -06, -07, pc3-tall-02, rw10-tall-15 to -22, rw6-05 to
  -09 kept; the band's four redone for 17; rw13-alike-02 to -05, -10 to -12 and pc3-tall-01 for 15 or 16 (step 0 or 1,
  then the one-step clause, 11 and 10 pt as before); every row with custScaleX 1 for the drawn fit, as before.
- "custScaleY at least custScaleX" fits every row too: it is this condition where the text at 18 fits the unscaled box
  at the step by a hair. On rw13-alike's deck the two differ for custScaleY between 79.54 and 80 %; rw15-band-04 (79.5 %)
  lies 0.04 % below. Unmeasured.

**Nodes scaled wider (custScaleX above 1).**
- The 18 / custScaleX target holds at other widths: at 400 x 200 the walk for 15 reaches k 17, the drawn box holds 14,
  the redo gives k 15 and 14 pt; at 540 x 200 k 2 and 15 pt. Both as Word (and as §16's engine).
- The unscaled height holds at a second frame: 650 x 300 (rw15-band-09) is drawn at the unscaled height with 17, as
  rw2-scaley-16 to -18 at 650 x 400. It needs the fit to be 18 exactly: at 800 x 400 (-10) the fit is above 18 and the
  row is drawn with custScaleY applied (the font 21 against our 22, below). It needs every node scaled: node 1 alone at
  X 120 or 150 % with Y 90 % (-11, -12) keeps its scaled height, as §16's engine had it.
- It also holds at a step: rw15-band-13 (rw2-scaley-19's deck at Y 82 %) reaches 18 at the one step the first rule's
  clause takes, and Word draws the unscaled height grown by that step (92.70) with 17; §16's engine took the step but
  drew 76.01 with 18.
- The font of every row drawn at the unscaled height is 17 where the box holds 18 (six rows, two decks, three frames).
  The rows drawn with custScaleY applied write the drawn box's fit exactly (rw15-band-05, -07, -08, -14, -15,
  rw2-scaley-19 to -21, rw14-wide-25 to -27).
- Open: rw15-band-06 (480 x 200, Y 90 %), whose walk for 15 takes k 11 and whose box there holds 16, is drawn at the
  unscaled height grown by 11 steps with 15; and the one step Word takes at 600 x 200 and at Y 80, 78, 72 and 70 % on
  the 650 x 400 deck, where the clauses give none (at 75 % it takes none). Three of those steps gain a size, two gain
  nothing; no clause consistent with all six is found.

**The font in a node scaled wider: Word's size steps where ours does, one size below (R16).**
- "Internationalisation Beta" in node 1 at custScaleX 120 %, drawn 185 to 200 pt wide: Word writes 19 to 195 and 20
  from 196. Our fit is 19 to 186, 20 from 187 and 21 from 196. "Alphabetic" at 188 to 202: Word 33, 34 (190 to 194), 35
  (196 to 200), 36 (202); ours 34, 35, 36, 37 at the same widths. All four of Word's steps in the sweeps fall between
  the same two widths as ours, one size up: Word accepts a size from the width at which the next size starts to fit
  our layout.
- Except at 185 and 186, where ours is 19 and Word 19 too; and in rw14-wide-07 (19 = 19), rw16-fit-26 (custScaleX 110
  %: 19 = 19) and rw12-wide-10 to -12 (23 = 23, three lines bound by the height). Over the 60 rows where the scaled
  node's own text sets the row's font (rw12, rw14, rw16, rw9-wide-10/15), Word is a point below ours in 54, equal in 6
  (all with ours 19 or 23), two below in rw12-wide-19.
- The shortfall does not grow with the scale (custScaleX 105 %: 17 against 18; 110 %: 19 = 19; 130 %: 21 against 22;
  150 %: 23 against 24), and it is the node's, not the row's: the same label in an unscaled node beside a scaled one
  (rw16-fit-29 to -31) is exact.
- What it is not: a width allowance (rw14-wide-07 is accepted at 19 with 2.6 pt of line slack, rw16-fit-11 refused at
  20 with 8.6 in the same box), a share of the line, a height test, the fit in the node unscaled isotropically times
  the scale, a quantised scale of 18. A rule "a point below the fit" would mend 54 fonts and break 6: not ported.

**The port** (RuleWalk; `port.diff` beside the spec):
- growRow's collapse: the second target is the drawn box at the walk's step read in the unscaled coordinates
  (`fitsAtDrawnUnscaled`: a node scaled along below 1 at the unscaled width in the drawn height over custScaleX, else
  the drawn box); the walk is redone for it where it is below 18. §16's `holdsScaled` is gone.
- The unscaled height where the drawn box at the row's step (none, or the clauses' one) holds 18 exactly and every
  node is scaled wider and shorter (`holdsExactly`, `unscaledHeight`); its text capped at 17 (fitted on the six rows).
- Javadoc: the redo, the unscaled height at a step and its font, the sweeps' finding, the open rows.

Tests in SmartArtTextFitTest:
- `ruleWalkCollapseIsRedoneInTheUnscaledCoordinates` replaces §16's exception test: a sweep over custScaleY at X 90 and
  80 % with the test's long label; some row is kept, some redone, some in the band (a step that is neither the kept one
  nor the drawn fit's redo); each refuted reading (floor(18 X) in the drawn box, custScaleY at least custScaleX, alike
  along, isotropic, never kept) gives another step on some row.
- `ruleWalkRowScaledWiderDrawsTheUnscaledHeight` now asserts 17 and the row where 18 holds at one step only.
- The test-side model takes the redo's coordinates as a parameter beside the kept-step and wider-node readings.

Each new assertion fails on §16's engine (the band's heights; 17). Mutants run against the tests (`mut/`,
`mutants.txt`): §16's engine, the drawn fit's redo kept by custScaleY at least custScaleX, the drawn fit's redo never
kept, the unscaled height's font 18, no unscaled height at a step: each caught by the test written for it. The existing
tests pass unchanged.

**Results.**
- This round: 42 of 46 exact in geometry (was 37): rw15-band-01 to -04 and -13 mended; -06, -08, -14 and -15 stay
  off (above). Fonts exact in 16 of 46 (was 10): the band's four (13), -09 and -13 (17) mended; the 28 rw16 rows and
  -10 stay a point over Word's (the font in a node scaled wider), -06, -14, -15 with their geometry.
- cr082-rulewalk4: 42 of 42, cr082-rulewalk3 63 of 63, cr082-rulewalk2 68 of 68, cr082-rulewalk 71 of 75 (the 4 off as
  before: rw2-knife-02, -06, rw2-scaley-19, -21) and Vertical Process 16 of 16; pc 23, grow 44, lin 70, he 29, scale 64:
  geometry unchanged; the fonts of rw14-wide-28 to -30 = rw2-scaley-16 to -18 now 17, Word's.
- 5 diagrams better in geometry, 0 worse; 12 fonts mended, none broken. The gate against e452f53be (the 15 sets): 0
  better, 0 worse, every count as before.
- Module tests: 271 run, 0 failures (4 skipped).

**Not converged.**
- The redo's mechanism beyond the unscaled coordinates, and the exception's knife edge (custScaleY between 79.54 and
  80 % on rw13-alike's deck, where "custScaleY at least custScaleX" differs).
- Nodes scaled wider and shorter whose target fits ungrown or whose step's box holds more than the walk's size:
  rw15-band-06, -08, -14, -15, rw2-scaley-19 and -21.
- The font in a node scaled wider: 54 of 60 a point below the fit, stepping where ours steps; the procedure is not
  read. rw2-knife-02 and -06, the lin's 1023/1024, the fill's reference where every node is scaled differently: as
  before.

**Rounds that would decide what is left** (`fit-order6/SPEC.md` §4):
- R17 (about 16): the 650 x 400 deck at custScaleY 84 to 73 % in 1 % steps (the switches between the unscaled height,
  a step and none); every node X 120 % Y 90 % at 460 to 580 x 200 (where the unscaled height of 480 stops before 540);
  the 480 deck at Y 95 and 85 %.
- R18 (4): rw13-alike's deck at custScaleY 79.6 to 79.9 % (the two readings of the exception).
- R19 (about 20): rw14-wide-07's label at 186 to 204 pt; "Internationalisation Beta" at 175 to 184 (Word's 18 -> 19
  against our 19 -> 20 at 186); rw12-wide-10's deck at frames 640 to 660.

## 18. Word's round cr082-rulewalk6: rows scaled wider and shorter, the redo's knife edge, the font in a node scaled wider (2026-11-25)

Jason, after §17: "do the rounds covering R17 to R19". As for §17, one Claude Fable 5.1 subagent did the analysis, the port,
the tests and a draft of this section in its own git worktree; the Opus session ran the round, checked the port (its tests
against §17's engine, the round's counts) and committed. The round was run on his standing word for CR-082 rounds, 25 November
cleared: `build_rule_walk6_probes.py`, 45 Basic Process diagrams with no cache, all silent (to-vm 463, the VM's 410). Every
label is the gallery's or the builder's own English.
- rw17 (15): every node at custScaleX 120 % at 650 x 400 with custScaleY 84, 83, 81, 79, 77, 76, 74 and 73 % (between §17's
  unscaled height at 85 % and its drawn step at 80 %, and between a step and none at 75 %); every node at custScaleX 120 %
  custScaleY 90 % at 460, 500, 520, 560 and 580 x 200 (between 480's unscaled height at 11 steps and 540's drawn 2 steps); the
  480 x 200 deck at custScaleY 95 and 85 %.
- rw18 (4): every node at custScaleX 80 % with custScaleY 79.6, 79.7, 79.8 and 79.9 % at 432 x 200 (the band between §17's two
  readings of the redo's exception).
- rw19 (26): node 1 at custScaleX 120 % with "Internationalisational Beta" (rw14-wide-07's label) drawn 186 to 204 pt wide in 2 pt
  steps; "Internationalisation Beta" drawn 175 to 184 pt wide in 1 pt steps; rw12-wide-10's deck (a 28-character line) at frames
  640 to 660.

With §17's port the engine had 36 of the 45 exact in geometry.

**Rows every node scaled wider and shorter: the unscaled height is where the drawn box holds more than the walk's box (found by a
Claude Fable 5.1 subagent, `fit-order7/SPEC.md` in the scratch folder).** §17 left the unscaled height as "where the drawn box
holds 18 exactly", with rw15-band-06 (480 x 200, drawn at the unscaled height with 15 where its box held 16) open. The round's
200 pt frames settle it, read with the engine's own fits per step (a temporary probe; the need tables misread a roundRect whose
text rectangle narrows as the box grows):
- The walk is for 18 / custScaleX (15 at 120 %) in the walk's box: the unscaled width, the unscaled height grown by the step. At
  the step it reaches, the drawn box (custScaleY applied) is read. Where it holds MORE than the walk's box, the row is drawn at
  the unscaled height at that step and its text is a point below the drawn box's fit: 460 x 200 (12 steps, the drawn box holds
  16, the walk's 15: drawn at U_12 = 97.92 with 15), 480 x 200 at 90 and 95 % (11 steps, 16 and 17 over 15: U_11 = 99.11 with 15 and
  16), 580 x 200 (1 step, 16 over 15: U_1 = 82.72 with 15), 650 x 300 and 650 x 400 at 85 to 95 % (no step, 18 over 16: 17), 650 x
  400 at 81 to 84 % (1 step, 18 over 17: 92.70 with 17). Ten rows, four frames.
- Where it holds the walk's size, the drawn box stands with its fit: 480 x 200 at 85 % (11 steps, 15: 84.24 with 15), 540 and 560
  (15), rw14-wide-25 to -27 (15), 600 x 200 (16 = 16), 650 x 400 at 77 to 80 % (17 = 17), 75 and 76 % (16 = 16, no step), 70 to 74 %
  (16 or 15 below the walk box's 17). Where it holds less, the walk is redone for what it holds (400: 14 at 15 steps; 500: 13 at 1;
  520: 14 at 2), as §15. Every one of the 30 rows of the kind, from rounds -rulewalk, -rulewalk4, -rulewalk5 and this one.
- The font of the unscaled-height rows is the drawn box's fit less one in all ten (17 where 18, 15 where 16, 16 where 17); §17's
  17 fits six of them, the fit in the box drawn less one fails 480 x 200 at 90 % (17 - 1 against 15), the walk box's own size fails
  480 at 95 % and the 650 rows.
- 800 x 400 (rw15-band-10) is drawn as it is with 21: the fit is 22, the first rule holds, no walk runs; the font is the autofit of a
  node scaled wider (below).

**The one step where the walk's size fits ungrown.** The 650 x 400 deck at 70 to 84 % with 600 x 200, fifteen rows: a step is taken
where one step holds a size more than ungrown (81 to 84 %: 18 over 17, §16's clause; 77 to 79 %: 17 over 16; 70 to 74 %: 16 or 15
over 15 or 14), or where the ungrown drawn box holds more than the walk's box (80 %: 17 over 16, the step holding 17 still; 600 x
200: 16 over 15, the step 16); none where neither (75 and 76 %: 16, 16, and the walk's box 16); none where 18 fits ungrown. §16's
"18 at one step" had 5 of the 15; "a step where it gains" 13 (missing 80 % and 600 x 200). The step that gains nothing is measured
on two rows; why the drawn box holding more than the walk's box moves Word, once ungrown and to the unscaled height at the
step, is not read.

**The redo's knife edge (R18).** Word redoes at custScaleY 79.6 and 79.7 % (k 3, 13 pt) and keeps the step at 79.8 and 79.9 % (k
4, 14 pt). "custScaleY at least custScaleX" keeps none below 80 %: refuted. §17's reading keeps from 79.545 % with our text at 18
(95.64 pt tall at the unscaled width); Word's switch lies between 79.7 and 79.8, where the text would be 95.84 to 95.96: 0.3 %
more than ours. The reading stands; the knife edge is a metric difference, not a rule. Unchanged (two rows off).

**The font in a node scaled wider (R19): never 18.** Over 83 rows of rounds -rulewalk3 to -6 where node 1's own text sets the
row's font, Word is a point below our fit in 56, equal in 26, two below in one (custScaleX 150 %). The 26: every row whose fit is
19 (17 rows, custScaleX 110 and 120 %, all bound by the width) and 9 of the 11 whose fit is 23 (three lines bound by the height
with a short last line; the two others, one of them the same box and lines with a longer last line, take 22). The new sweeps:
"Internationalisational Beta" at 186 to 204: Word 17 to 192 and 19 from 194 (ours 18, 19 from 194, 20 at 204); "Internationalisation
Beta" at 175 to 184: 17 to 176, 19 from 177 (ours 18, 19 from 177); rw12-wide-10's deck 23 at every frame (ours 23). Word's steps
fall where ours do, one size below, and 18 is never written: the 8 rows whose fit is 18 take 17, the 17 whose fit is 19 take 19.
Word's PDFs show the glyphs at the written size and our line breaks ("Internationalisation" at 19: 160.4 pt, ours 160.2). What it
is not: a narrower box (19 is taken at 177 with 0.05 pt of slack, 20 refused at 195 with 8.6), a shift of the real-valued fit (19
holds from 19.0 to 21.0, 17 ends at 18.97), a size stepping in the unscaled coordinates, a quantised scale. "A point below" would
mend 56 and break 26; "a point below except 19" 56 and 9: not ported. The unscaled-height rows' fonts above are the same
phenomenon where the drawn box's fit is 16 to 18.

**The port** (RuleWalk; `port.diff` beside the spec):
- `drawnFit` and `walkBoxFit`: the largest size fitting every node's drawn box at a step, and its walk's box (the unscaled width
  and height, the size itself; `fitsAtUnscaledWidth`, which the walk's capped test now calls).
- The unscaled height at the row's step where the drawn box holds more than the walk's box (`holdsExactly` gone), the text capped a
  point below the drawn box's fit (`unscaledHeight` takes the cap); the ungrown first-rule case likewise (18 with the walk's box
  below 18).
- The one-step clause for such rows: a step where one step holds a size more than ungrown, or the ungrown drawn box holds more
  than the walk's box.
- Javadoc: the rows scaled wider and shorter, the knife edge, R19's counts, the unread mechanisms, the unmeasured cases.

Tests in SmartArtTextFitTest:
- `ruleWalkRowScaledWiderDrawsTheUnscaledHeight` rewritten on a test-side model (`wideWalk`, with the readings the data refute as
  enums): a sweep over custScaleY 70 to 99 % at 650 x 400, frames 300 to 760 x 200 at 90 %, and 400, 480 and 560 x 200 at 70 to 98
  %; the engine's heights and fonts follow the model; a row of each kind occurs (18 ungrown, a step to the unscaled height, the
  walk's steps with the drawn box holding more, holding the walk's size, redone, a step by gain, a step gaining nothing, no
  step); "18 exactly", "a gain only", "the first rule's size only" and "17" each give another row.
- `ruleWalkNodeScaledWiderWalksAtTheUnscaledWidth` takes its heights from the same model; its step assertions unchanged.

Each new assertion fails on §17's engine (the heights of the one-step rows; the unscaled height at the walk's step). Mutants run
against the tests (`mut/`, `mutants.txt`): §17's engine, the unscaled height at 18 exactly, the step where it gains only, §16's
one-step clauses, the unscaled height's font 17: each caught by the test written for it (the first two also by the unscaled-width
test's heights). The existing tests pass unchanged.

**Results.**
- This round: 43 of 45 exact in geometry (was 36): rw17-wide-04, -05, -07, -08 (the one step, drawn with custScaleY applied),
  -09, -13, -14 (the unscaled height at the walk's step, the font a point below the drawn box's fit) mended; rw18-edge-01 and -02
  stay off (the knife edge). Fonts exact in 36 of 45 (was 29): the seven rw17 rows; the 7 rw19 rows a point over Word's (the font
  in a node scaled wider) and the two rw18 rows with their geometry.
- cr082-rulewalk5: 46 of 46 (was 42: rw15-band-06, -08, -14, -15 mended, the four §17 left open); cr082-rulewalk4 42 of 42,
  -rulewalk3 63 of 63, -rulewalk2 68 of 68, -rulewalk 73 of 75 (was 71: rw2-scaley-19 and -21 mended; rw2-knife-02 and -06 as
  before) and Vertical Process 16 of 16; pc 23, grow 44, lin 70, he 29, scale 64: unchanged.
- 13 diagrams better in geometry, 0 worse; 11 fonts mended, none broken. The gate against e211e3808 (the 15 sets): 0 better, 0
  worse, every count as before.
- Module tests: 271 run, 0 failures (4 skipped).

**Not converged.**
- The redo's mechanism, and its knife edge (Word's text at 18 needs 0.3 % more than ours on rw13-alike's deck: rw18-edge-01, -02).
- The font in a node scaled wider where the first rule holds: 56 of 83 a point below, 19 always kept, 23 mostly; the procedure is
  not read. Why the scale across is dropped where the drawn box holds more than the walk's box, and why the ungrown case steps
  once there gaining nothing: measured on 30 and 15 rows, not read.
- rw2-knife-02 and -06, the lin's 1023/1024, the fill's reference where every node is scaled differently: as before.

**Rounds that would decide what is left** (`fit-order7/SPEC.md` §4):
- R20 (about 24): is the equal font at 19 and 23 the size's or the lines'? A two-word label whose fit is 23 bound by the width, a
  three-line label whose fit is 19 bound by the height, a fit of 18 to 20 at custScaleX 150 %, 23 at 110 %.
- R21 (about 12): a row scaled wider whose walk's box holds 18 ungrown (around 700 x 400 at 90 to 98 %: the unscaled height or the
  drawn?); every node at custScaleX 150 % custScaleY 90 % at 480 to 650 x 200 (the walk at 12: does the comparison still decide,
  with the font a point below?).
- R22 (4): rw13-alike's deck at 79.75 % with the label a character longer and shorter (does the switch follow the text's height?).

## 19. Word's round cr082-rulewalk7: the text of a hand-scaled row, the unscaled height's bound, the knife edge's label (2026-11-25)

Jason, after §18: "do the rounds covering R20 to R22". As for §17 and §18, one Claude Fable 5.1 subagent did the analysis, the
port, the tests and a draft of this section in its own git worktree; the Opus session ran the round, checked the port (its tests
against §18's engine, every set's counts row by row) and committed. The round was run on his standing word for CR-082 rounds, 25
November cleared: `build_rule_walk7_probes.py`, 46 Basic Process diagrams with no cache, all silent (to-vm 465, the VM's 412). Every
label is the gallery's or the builder's own English.
- rw20 (30): node 1 at custScaleX 120 % with "Internationalisati Beta" (rw14-wide-05's label, the fit 23 bound by the width) drawn 186
  to 204 pt wide in 2 pt steps; node 1 at 120 % with rw12-wide-10's 28-character line in frames 650 pt wide and 70 to 90 pt high;
  node 1 at 150 % with "Internationalisationalis Beta" drawn 206 to 230 in 3 pt steps; node 1 at 110 % with "Internationalisati
  Beta" drawn 188 to 200 in 3 pt steps.
- rw21 (12): every node at custScaleX 120 % at 700 x 400 with custScaleY 98, 96, 94, 92 and 90 %, and at 720 x 400 with 95 % (the
  walk's box holding 18 ungrown); every node at custScaleX 150 % custScaleY 90 % at 440, 480, 520, 560, 600 and 650 x 200 (the walk
  for 12).
- rw22 (4): every node at custScaleX 80 % custScaleY 79.75 % at 432 x 200 with the middle label as the gallery's, a character longer
  ("... the others."), one shorter and two shorter.

With §18's port the engine had 42 of the 46 exact in geometry and 15 of 46 in their fonts.

**The text of a hand-scaled row: a point below the drawn fit where the drawn box holds more than the box before the hand scales, 19
where that would be 18 (found by a Claude Fable 5.1 subagent, `fit-order8/SPEC.md` in the scratch folder).** §18 left the font in a
node scaled wider as "a point below the fit in 56 of 83 rows, 19 always kept, 23 mostly". The round and a probe that lays every
row's text out in its box as drawn and in the box before its hand scales (the width over custScaleX, the height over custScaleY,
both held to the run's box) settle it:
- "Internationalisati Beta" at 120 %, 186 to 204 pt: our fit 22, 23, 23, 23, 23, 23, 24, 24, 24, 24, Word 21, 22, 22, 22, 22, 22, 23,
  23, 23, 23: a point below at every width, the fit 23 included, so 23 is not a kept size. At 110 %: 22, 23, 23, 24, 24 against 21,
  22, 22, 23, 23. The 28-character line in frames 70 to 90 high: our 22 (two lines, the node held to the frame), Word 21.
  "Internationalisationalis Beta" at 150 %: our 19, 19, 19, 19, 20, 20, 20, 21, 21, Word 19, 19, 19, 19, 19, 19, 19, 20, 20: 19 kept
  at 150 % as at 110 and 120, 20 a point below.
- §18's kept rows at 23 (rw19-fit-21 to -26, rw12-wide-10 to -12: three short lines bound by the height) are the rows where the box
  before the hand scale holds 23 too: the lines are short enough for the unscaled width. rw12-wide-13, the same box and lines with a
  longer last line, holds 21 there (four lines at the unscaled width) and takes 22. So the rule: where the drawn box holds more than
  the box before the hand scales, the text is a point below the drawn fit, 19 where that would be 18 (18 is never written: 17 where
  the drawn box holds 18, 19 where 19 or 20, 20 where 21, ... 36 where 37); where that box holds the drawn fit, the drawn fit.
- The comparison is the row's, not the binding node's: rw12-wide-19 (node 1 at 150 % with a five-line label, node 2 unscaled with the
  gallery's long label binding at 18, the row grown two steps) is written 17: node 2's own box before the hand scales is its drawn
  box, but node 1's text holds 15 at the unscaled width. rw9-wide-15 and rw12-wide-18 alike (17); rw9-wide-11 to -14 (node 1's text
  shorter) keep 18. Grown rows are read at their step; §17 and §18's rows drawn at the unscaled height (the font a point below the
  drawn box's fit) and drawn at the step (the fit) are the same rule, 53 of 53, as is rw2-knife-06 (every node at 120 %, four steps:
  13 over 12, Word 12, a miss since round -rulewalk). Both boxes are read as drawn, held to the run's box: rw20-font-11 to -16's node
  (97.5 pt tall by its constraint) is held to 70 to 90; at that height the box before the hand scale holds 18 to 21 and Word writes 21;
  unheld it would hold 22 in three lines.
- Over every set the rule fits 188 of the 189 rows with a node hand-scaled along the run (custScaleX 1.05 to 1.5, rounds -rulewalk
  to -7 and the older Basic Process sets) and changes no row the engine had right. The one miss, rw16-fit-25 (105 %), has the text
  at 18 fitting the unscaled width by 0.002 pt. What the rule is not: a function of the fit alone (23 gives 22 and 23), a search bug
  (no binary search over integer sizes maps the fit to Word's sizes), a narrower box or a measure (19 is taken at 0.18 pt of slack and
  20 refused at 7.6, §18). Why 18 is skipped, and why the box before the hand scales is the one read, is not read.
- Word's PDFs: "Internationalisati" is 154.48, 161.89 and 169.15 pt wide at 21, 22 and 23 against our 153.94, 161.27 and 168.60: Word's
  text 0.35 % wider, as §18's 0.1 % and the knife edge's 0.3 %. rw20-font-06 (196 pt: our 24 fits by 0.16 pt, Word's 23) and -10 (204:
  25 by a hair) are knife edges of the measure, a point below Word after the port, not two below as first read.

**The unscaled height's bound (R21).** rw21-wide-01 to -05 (700 x 400, custScaleY 98 to 90 %): the drawn box holds 19 ungrown, the
walk's box 17: drawn as they are, custScaleY applied, the text 19. rw21-wide-06 (720 x 400 at 95 %): the drawn box holds 20, the
walk's box 18 (the case §18 left unmeasured): drawn as it is, the text 19. So the first rule holding ungrown with the drawn box above
18 draws the row as it is whatever the walk's box holds; the unscaled height ungrown is where the drawn box holds 18 exactly and the
walk's box less (§17's reading, bounded now on both sides). At 150 % and 90 % in 440 to 650 x 200 (the walk for 12), every row is
drawn at the unscaled height at its step (13, 4, 2, 1, 1, 1 steps), the drawn box holding 13 to 16 over the walk box's 12 to 14,
the fonts a point below (12, 12, 12, 13, 14, 15): the comparison decides at 150 % as at 120 %. All twelve exact in geometry at HEAD.

**The knife edge's label (R22).** Word redoes all four at 79.75 % (3 steps, 13 pt), the label a character longer or shorter alike;
ours keeps 4 steps at 14 for the gallery's and the two shorter labels, and takes 10 steps for the longer one. In our measure the text
at 18 at the unscaled width is 95.64 pt tall for the gallery's label and both shorter ones (four lines: a character fewer changes no
line) and 116.65 for "... the others." (five lines: the period pushes "others." down). So three rows narrow Word's switch to between
79.75 and 79.8 % (Word's text at 18 needing 95.90 to 95.96 pt, 0.3 % more than ours) and say nothing about the label's length, and the
fourth is a wrap difference: Word's result is the gallery label's, so its text at 18 is four lines there where ours is five (Word's
PDF at 13 pt, the size drawn, breaks every variant as we do). Trailing punctuation hanging past the margin would do it; not measured.
A new geometry miss of the text measure, not of the walk. §17's reading stands.

**The port** (RuleWalk; `port.diff` beside the spec):
- `belowWhereScaledHoldsMore`: where a node of the row is hand-scaled and the box before the hand scales at the row's step (held to
  the run's box) holds less than the drawn fit, the row's text is capped a point below it, 19 where that would be 18 (`below`).
- `finish`: the common exit of the plain search (held) and the scaled-row branch (unheld): the growth, then the cap with the drawn
  fit at the step (ungrown the row's fit, grown up to 18). The first-rule branch: the unscaled height as before where the drawn box
  holds 18 exactly and the walk's box less, else the cap with both boxes held.
- `drawnFit` and `walkBoxFit` take the run's box to hold to.
- Javadoc: the text of a hand-scaled row; the unscaled height's bound; "Not converged" rewritten.

Tests in SmartArtTextFitTest:
- `ruleWalkHandScaledRowWritesAPointBelowTheFit` on a test-side model (`scaledFont`, with the readings the data refute as an enum: a
  point below everywhere, 18 written, the binding node's own comparison, the boxes unheld): node 1 at custScaleX 120 % with a two-word
  label over widths (the fit 17 to 25 ungrown), a three-short-line label (the box before the hand scale holding the fit), the same
  held to frames 60 to 100 pt tall, an unscaled node binding beside a scaled one, and grown rows (a longer label at 150 % beside the
  long one; a short one beside it); the engine's fonts follow the model on every row; a row of each kind occurs; each refuted reading
  gives another row; an unscaled row and one scaled narrower keep the fit.

The test fails on §18's engine (22 for 21 at 500 x 400) and on each mutant (`mut/`, `mutants.txt`): a point below everywhere (24 for 25,
and six existing tests), 18 written (18 for 19), the binding node's own comparison (17 for 16), the boxes unheld (23 for 22). The
existing tests pass unchanged.

**Results.**
- This round: 42 of 46 exact in geometry, as before (rw22-edge-01 to -04 off: the knife edge and the wrap). Fonts exact in 40 of 46 (was
  15): the 24 rw20 rows and rw21-wide-06 mended; rw20-font-06 and -10 a point over Word's (knife edges of the measure), the four rw22
  rows with their geometry.
- cr082-rulewalk6: fonts 43 of 45 (was 36: rw19-fit-01 to -04, -10 to -12; rw18-edge-01, -02 with their geometry); -rulewalk5 45 of 46
  (was 19: rw15-band-10, rw16-fit-02 to -24, -27, -28; rw16-fit-25 the 0.002 pt knife edge); -rulewalk4 41 of 42 (was 31; rw14-wide-12 two
  below at 150 %); -rulewalk3 63 of 63 (was 48); -rulewalk2 68 of 68 (was 66); -rulewalk 74 of 75 (was 72: rw2-knife-06 and rw2-scaley-15;
  rw2-knife-02 with its geometry); Vertical Process 16 of 16, pc 23 of 23, lin 69 of 70 as before; grow 30 of 44 (was 20: gr3-gallery-y-02
  to -11, every node scaled taller), he 28 of 29 (was 26), scale 53 of 64 (was 39: sc1-process2-x, sc2-process2-y-05, -07, -09, sc4-tall,
  sc5-process1). Geometry in every set as before.
- 113 fonts mended, none broken; 0 diagrams changed in geometry. The gate against a18d97bd1 (the 15 sets): 0 better, 0 worse, every count as before.
- Module tests: 272 run, 0 failures (4 skipped).

**Not converged.**
- The redo's mechanism, and its knife edge (Word's text at 18 needs 0.3 % more than ours: rw18-edge-01, -02, rw22-edge-01, -03, -04);
  the wrap of a trailing period at the unscaled width (rw22-edge-02).
- Why 18 is skipped, and why the box before the hand scales is the one compared: measured on 189 and 53 rows, not read.
- The fonts the rule leaves, all misses before it: short labels at the size ceiling (gr2-every-y, gr4-x, sc5-process1: ours 58 to 65,
  Word 56 to 61), custScaleX 2 and 3 (he3-process2-scale-03, sc3-process2-one-03, -05: two below), rows scaled taller in other
  layouts (sc2-process2-y, sc4-process2-tall-12: two or three below).
- rw2-knife-02, the lin's 1023/1024, the fill's reference where every node is scaled differently: as before.

**Rounds that would decide what is left** (`fit-order8/SPEC.md` §4). The rule walk has reached diminishing returns for Basic Process:
the geometry is exact in every rulewalk round but the knife edges (rw2-knife-02, -06, rw18-edge-01, -02, rw22-edge-01 to -04), and the
fonts are the rule's in every row but the knife edges. What is worth a round is the text measure and other layouts, not the walk:
- R23 (about 6): the gallery's label with ".", ",", ":" and ";" appended at rw22's deck, and unscaled at a frame whose step depends on
  the line count at 18: does trailing punctuation hang in Word's wrap?
- R24 (about 12): node 1 at custScaleX 200 and 300 % with "Internationalisation Beta" over widths, and every node at custScaleY 110 to
  150 % with the gallery's labels at 650 x 400: the same rule with another box, or a cap?
- R25 (about 6): "Ag" at every node custScaleY 105 to 150 % and custScaleX 80 to 95 %: which sizes exist above 55?

## 20. Word's round cr082-rulewalk8: trailing punctuation in the wrap, two below in Vertical Process, the size ceiling (2026-11-25)

Jason, after §19: "let's do R23 to R25". As for §17 to §19, one Claude Fable 5.1 subagent did the analysis, the port, the tests and a
draft of this section in its own git worktree; the Opus session ran the round, checked the port and committed. The round was run on
his standing word for CR-082 rounds: `build_rule_walk8_probes.py`, 61 diagrams with no cache (47 Basic Process, 14 Vertical Process),
all silent (the VM's to-vm 467, to-linux 414, to-vm 468). R24's rows scaled taller are in Vertical Process, not
Basic Process as §19 had them: Basic Process's (gr3-gallery-y) are exact since §19. Every label is the gallery's or the builder's own English ("Ag", "Internationalisation Beta"; Vertical Process's "Node One" to "Node Five").
- rw23-punct (8): every node at custScaleX 80 % custScaleY 79.75 % at 432 x 200 (rw22's deck) with the middle label the gallery's bare
  and with ".", ",", ":", ";", "!", "?" and ")" appended.
- rw23-plain (9): the same three labels unscaled at 540 x 250.784, 300 and 400 (rw22's frame before its hand scales).
- rw24-wide (9): node 1 at custScaleX 200 % with "Internationalisation Beta" at 600 to 800 x 400, and at 300 % at 650 to 950 x 400, the
  others one word.
- rw24-vproc (14): Vertical Process, the gallery's labels: every node at custScaleY 110 to 150 % at 650 x 400 and 650 x 600; node 1 at
  custScaleX 200 and 300 % at 650 x 600 and 800 x 400.
- rw25-ceil (21): every label "Ag": every node at custScaleY 105, 110, 120 and 150 % and at custScaleX 80, 85, 90 and 95 % at 600 x 400
  and 700 x 400; unscaled at 600, 700, 750, 800 and 900 x 400.

With §19's port the engine had 52 of the 61 exact in geometry and 33 of 61 in their fonts.

**Trailing punctuation hangs past the margin (R23; found by a Claude Fable 5.1 subagent, `fit-order9/SPEC.md` in the scratch folder).**
Word writes all eight rw23-punct rows as the bare label (3 steps, 13 pt), its PDF breaking every one "Beta has a / noticeably / longer
label than / the others<mark>". Ours kept the bare label at 4 steps and 14 pt (§19's knife edge) and took the seven marked ones to 10
steps: in our measure the text at 18 at the unscaled width (the walk's box, 118.79 pt inside the insets) is five lines with any mark,
the last word pushed down. Word's own widths settle it: rw23-plain's PDF at 18 has "than the others" 117.25 pt wide and "than the
others." 122.04 (ours 117.51 and 122.41), so at 118.79 Word's marked line doesn't fit either, and Word kept it on the line. The mark
hangs: a word's trailing punctuation is left out of the wrap's test, and the line is centred with it (the marked line's centre is the
bare line's in both PDFs, the line 2.6 to 5.4 pt wider). Seven marks measured, one at a time; a run of marks, a mark before the line's
end and other characters are not. rw23-plain, where "than the others." fits its 125.37 pt with room, breaks alike bare and marked and
says nothing (all nine exact before and after).

**Basic Process at custScaleX 200 and 300 % is §19's rule (R24).** rw24-wide: exact in geometry and fonts at §19's port. At 200 % node 1
binds in two lines and Word writes a point below its fit (24, 26, 28, 30, 32 for 25 to 33); at 300 % node 1's line fits in one and
"Gamma" binds, a point below again (25, 29, 33, 37 for 26, 30, 34, 38). §19's "two below at 200 and 300 %" was Vertical Process's.

**Vertical Process: rows scaled taller are §19's rule; node 1 scaled wider alone is two below (R24).** rw24-vproc-01 to -10 (every node
110 to 150 %): a point below the drawn fit in every row (23, 23, 22, 21, 20; 36, 36, 34, 32, 31), exact at §19's port; so
sc2-process2-y-06, -08, -10 and sc4-process2-tall-12 (two to four below) are not of the Y scale but of their "Ag" labels (below).
rw24-vproc-11, -13 and -14 (node 1 at 200 and 300 %, nodes 1 and 3 binding at 47, 31, 31): Word 45, 29, 29, two below where the rule
writes one; sc3-process2-one-03, -05 and he3-process2-scale-03 (29 for 31) agree, and he3-process2-scale-05, nodes 1 *and* 2 at 200 %,
is one below (30). The extra point comes with one node scaled wider alone among unscaled ones in this layout; what decides it is not read
(a point per unscaled node fits the four Vertical Process rows and fails rw24-wide). rw24-vproc-12 (300 % at 650 x 600) is also off in
geometry: Word scales the row down so that node 1 fills the frame (650 wide, the others 216.67 = 650 / 3, their unscaled 270 given up),
ours holds node 1 to 650 and keeps the others at 270; with Word's widths node 3 binds at 40 and Word writes 38, two below again.

**The size ceiling: a short label in a hand-scaled row is cut by a proportion, not a point (R25).** rw25-ceil: the unscaled rows 52, 60,
65, 65, 65 (600 to 900 wide), exact. Every hand-scaled row is below the drawn fit by three to seven points, and the sizes written are
dense (51 to 61, 65; never 62 to 64). Read with the grow, scale and he rows of the kind (`fit-order9/ceil9.txt`), against s*, the
fractional size at which the binding node's block meets its inner height (65 where the start size fits):
- Every node scaled taller (105 to 150 %, one line "Ag", 600, 650 and 700 wide): Word is the larger of the fit in the box before the hand
  scales and 0.9 x min(s*, 65) floored (600: 52, 52, 56, 58 for fits 54, 57, 62, 65 over 52; 650: 56, 56, then 58 for 65 over 56; 700:
  60 throughout, the unscaled fit); the proportion's band over 24 rows is [0.892, 0.908). Node 3 is a point lower wherever the row is
  above that floor (55 for 56, 57 for 58; Word's PDF draws it so): its band [0.877, 0.894).
- Every node scaled narrower (80 to 95 %, the height unchanged, so the box before the hand scales holds the drawn fit): Word is 0.95 x
  min(s*, 65) floored, band [0.9502, 0.9514) over 12 rows (600: 59, 56, 53, 51 for 62, 59, 56, 54; 650 and 700: 61 where the fit is 65);
  0.95 exactly fails one row by 0.02 pt.
- Vertical Process, every node scaled taller with "Ag|Ag" binding in two lines (sc2-process2-y-06, -08, -10, sc4-process2-tall-12): 30,
  30, 31, 46 for 32, 32, 34, 49, band [0.932, 0.935); node 3 a point lower again.
- Rows scaled narrower across or wider along keep the fit (45 to 55: sc5-process1, gr4-x-06 to -09, sc2-process2-y-02, -04); one node
  scaled taller alone keeps the unscaled nodes' fit (gr1-one-y).
- What the sizes are not: §19's rule (one below; it fits every gallery-label row of these sets and none of the "Ag" rows); one proportion
  for the gallery-label rows (their bands are empty: a point below is a point, not a proportion); a haircut of the box's height (the
  plateau rows 65 -> 61 and 65 -> 58 need none); a function of the drawn height alone (700 plateaus at 60 where 600 and 650 do at 58); a
  width bound ("Ag" is 1.09 em wide in Word's PDF); Word's line height differing from ours (the unscaled rows pin it within 0.6 %). 65 x
  0.9 = 58.5 and 65 x 0.95 = 61.75 give the two plateaus, which is what makes the proportional reading convincing; the mechanism (an
  autofit scale computed and then cut, or a box 5 or 10 % shorter fitted at a fractional size) is not read, nor why node 3 is a point
  lower, nor why the proportion is the axis's. Nothing ported: three constants with no mechanism would touch the fit of every
  hand-scaled row above 18.

**Side readings.** Word's text is not always wider than ours: rw23-plain's "than the others" and "than the others." at 18 are 0.22 and
0.30 % narrower in Word's PDF than in our measure, where §19's "Internationalisati" at 21 to 23 was 0.35 % wider. So the 0.3 % varies
with the text, and the knife edges stay knife edges either way.

**The port** (TextBody, the text measure; `port.diff` beside the spec):
- `HANGING` (". , : ; ! ? )") and `hang`: the width of a word's trailing marks (0 where the word is marks alone: unmeasured, kept on the
  line). `breakLines` leaves them out of the wrap's test and of the wider-than-a-line test; the line's width keeps them (`Line.hang`), so
  an aligned line is placed with its mark, as Word draws it.
- `layout`: a line's overflow and slack are read without its hanging marks, so the fit sees the bare label's lines.
- Javadoc: the class's wrap bullet and the methods'.
- TextBody lays out every SmartArt's text, drawn from Word's cache as from the engine's (PDF and HTML output too), so the hang
  applies there; it is measured in Word's SmartArt only, not in other DrawingML text.

Test in DiagramTextBodyTest (the text measure's tests):
- `trailingPunctuationHangsPastTheMargin`: the gallery's label at 12 pt in a box as wide as its last line rounded up (its room under a
  point); with each of the seven marks appended: the same lines, the last "than the others<mark>", centred half the mark's width further
  left than the bare line, the measure's overflow 0 and block the bare label's; a mark that isn't the line's last word's counts and the
  word goes down.

The test fails on §19's engine (5 lines for 4) and on each mutant (`mut/`): the mark left out of the line's width (the centre), the hang
counted as overflow (the measure's flag). A mutant letting any mark in a word hang passes: no row refutes it (none has a mark inside a
word), so it isn't one of the round's. The existing tests pass unchanged.

**Results.**
- This round: 52 of 61 exact in geometry, as before; fonts 33 of 61, as before. The seven marked rw23-punct rows move from 269190 EMU
  (10 steps) to the bare label's 38456 (4 steps for Word's 3, 14 for 13: §19's knife edge of the redo), so every row of the round is now
  either exact or a known miss (rw23-punct-01 to -08 the knife edge; rw24-vproc-11 to -14 and rw25-ceil-01 to -16 the fonts above).
- cr082-rulewalk7: rw22-edge-02 ("... the others.", the row that raised R23) moves likewise from 269190 to 38456 EMU, to the
  knife edge of its three siblings; counts as before.
- Every other set as before, geometry and fonts (rounds -rulewalk6 to -1, Vertical Process, pc, grow, lin, he, scale: 0 better, 0 worse).
  The gate against 0c867bde5 (the 15 sets): 0 better, 0 worse, every count as before.
- Module tests: 273 run, 0 failures (4 skipped); docx4j-export-fo-tests' SmartArtFoTest and SmartArtHtmlTest 21, 0 failures.

**Not converged.**
- The ceiling's proportion: 0.9 (taller, Basic Process), 0.95 (narrower), 0.935 (taller, Vertical Process's two lines), node 3 a point
  lower; its mechanism. rw25-ceil-01 to -16, gr2-every-y-02 to -11, gr4-x-01 to -04, sc5-process1's and sc2-process2-y's "Ag" rows,
  sc4-process2-tall-12 stay a point to seven over in their fonts, exact in geometry.
- Vertical Process's node scaled wider alone: two below, one with two nodes scaled (rw24-vproc-11, -13, -14, sc3-process2-one-03, -05,
  he3-process2-scale-03 a point over); rw24-vproc-12's row scaled down to the frame.
- The redo's knife edge (rw18-edge, rw22-edge, rw23-punct: Word's text at 18 needs 0.3 % more than ours) and the measure's 0.2 to 0.35 %
  either way; hanging punctuation beyond the seven marks, a run of them, a mark before the line's end.
- Why 18 is skipped, the box before the hand scales, rw2-knife-02, the lin's 1023/1024, the fill's reference: as before.

**Rounds that would decide what is left** (`fit-order9/SPEC.md` §4). The geometry is exact in every row of the round but the knife edges
and rw24-vproc-12; what is left is fonts in hand-scaled rows with short labels and in Vertical Process's node scaled wider alone.
- R26 (the ceiling's mechanism; about 12): "Ag" at X 0.8 and Y 1.2 together, X 0.8 with Y 0.9, Vertical Process at X 0.8 to 0.95, and a
  two-line label in Basic Process at Y 1.2 to 1.5: is the proportion the axis's, the layout's or the lines'? Worth running only if the
  ceiling's fonts matter to a consumer.
- R27 (Vertical Process's extra point; about 6): node 1 alone at X 1.2, 1.5, 2 with a binding label, nodes 1 and 3 at X 2, node 2 alone,
  and a frame narrower than node 1 at X 3.
- Hanging punctuation beyond the measured (about 4): a run, quotes and brackets, a mark before the line's end. Cheap; the port's choices
  for them are guesses.
