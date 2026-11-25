# CR-082 phase 8: more layouts laid out (findings)

Begun 2026-11-25 on Jason's word ("let's take it forward"), from phase 6's appendix (`phase6-layouts.md`, "Why the 100
aren't listed"). Implemented by an Opus 5.5 session, reviewed by a Claude Fable 5.1 subagent (§4). The oracle is the
caches the gallery's PowerPoint and Word's rounds wrote; the gate is the 15 sets (the gallery, the survey's cacheless
sample, and Word's 13 probe rounds), and the allow-list regenerated from them by `phase4/allowed_layouts.py`.

## 1. A shape of no extent (cause 1)

`SmartArtLayout.shape` dropped a shape with no width or no height unless it was a connector with a path. Word caches a
horizontal rule as a `line` of height 0 (Tab List's, Lined List's, Title Picture Lineup's, Circular Picture Callout's;
Basic Target's guide lines). A `line` or `straightConnector1` shape now needs extent on one side only.

Gallery: Tab List exact; Basic Target 0.01 pt (both instances); Lined List, Title Picture Lineup and Circular Picture
Callout no longer short of shapes, still off in their boxes. Every other set unchanged.

## 2. A hidden text box with no text (cause 2, the dots)

A `hideGeom` text node with no text was always dropped. Word caches some: Small Dots' `descText` and Alternating Circle
Process's `bigDesc` and `mediumDesc` (each item's description box, there whether or not the item has a description). It
leaves out others: ten in the gallery with `bulletEnabled` stated (even `<dgm:bulletEnabled/>`, false) or a
`stBulletLvl` parameter (Basic Chevron Process's `desTx`, Vertical Action List's `descendantText`, Process Arrows'
`childTextHidden` and seven more), and every transition's text box (`connectorText`, `connTx`: 53 instances). Kept now:
a `tx` node, its own point a node, presenting no transition, where the layout states no bullets; folded into a visible
shape of its point where it carries that shape's text, as a carrier with text is (the review, §4).

Tried first: every empty hidden `tx` node kept: Small Dots and Alternating Circle Process exact, but 28 gallery layouts
gained shapes Word doesn't cache (the transitions' text boxes, the bulleted child text). Then "no bulletEnabled = 1":
two left over (`<dgm:bulletEnabled/>`, `stBulletLvl`). The rule is read from the gallery (PowerPoint's caches); not
yet seen in a Word round.

## 3. A connector's ends within its items (the dots' connectors)

Numbered Dots' connector joins each item's number circle to the next's (`srcNode`, `dstNode` `numCircle`). The circle
presents the item's transition (it shows its number: a `forEach` over the following `sibTrans`), so no node of that name
has the item's own point; the connector found no ends, had no `connDist`, and was dropped. Word's cached bar runs from
circle 1's right edge to circle 2's left (151.20 pt to 203.07 pt, 2.5 pt high). `AlgConnector.find` now takes, where no
node of the name has the point itself, the first node of that name under the node laid out for the point, not
descending into another content point's nodes. Without that restriction 11 Organization Chart probes with assistants
(rounds oc, oc2) and 2 survey diagrams left exact: an assistant's subtree holds its children's boxes of the same name.

Word caches the transition's number in the 2.5 pt bar at 36 pt, the circle's size for the same number: a connector's
text takes the size of the shape that presents the same point, not a fit to the connector.

Gallery: Numbered Dots Horizontal exact in every box and size; Numbered Dots Vertical exact in its boxes, its
`descText` 14 pt for Word's 11 (a fit, cause 4).

## 4. Review

A Claude Fable 5.1 subagent read the diffs before commit. On rules 1 and 2: an empty kept carrier of a visible shape of
its point (Phased Process's `circ1Tx`, lProcess2's `textNode`, both listed layouts, a step with its text deleted) would
have been drawn beside the shape it folds into: now folded, i.e. no shape (`anEmptyCarrierOfAVisibleShapeIsNoShape`); the
transition test looked at the node's own point, not what it presents (equation2's `connectorText`): now both
(`anEmptyHiddenTextBoxPresentingATransitionIsLeftOut`); a dead null check; a javadoc note that the variables may come
from Word's presentation points. Nothing downstream of the line rule (text box guards, the drawing, the cache writer) or
in text fitting (an empty box joins no font group). On the connectors: the end search finds nothing new elsewhere (a
scan of every connector's `srcNode` and `dstNode` in the gallery: only the Numbered Dots name a node under a
transition), and stops at another content point, as the Organization Chart regression needed. But the text rule, as
first written, would have given a labelled arrow (Basic Process's arrow with its label in `connectorText`, a hidden box
presenting the same transition) its label a second time, on the arrow: no cache in any set has a labelled arrow, so the
gate couldn't see it. Now a connector's text takes a size only from a visible shape of its point, never from a hidden
carrier's, and only its own text, not a carrier's merged into it (`aLabelledArrowsTextIsItsCarriersAlone`).

## 5. Tests

`SmartArtEmptyShapesTest` (6): a rule of no height drawn; an empty hidden text box drawn where no bullets are stated,
left out with `bulletEnabled` (1 or bare) or `stBulletLvl`; an empty carrier of a visible shape no shape; one presenting
a transition left out; a connector joining the named shapes within its items, its text at the circle's size; a labelled
arrow's text its carrier's alone. Each rule's mutant fails a test (9 mutants).

## 6. The gate and the list

| Set | Before (exact, within 1 pt) | After |
|---|---|---|
| gallery (229) | 92, 117 | 100, 127 |
| the other 14 (the survey's cacheless sample and Word's 13 rounds) | | unchanged, instance by instance |

The allow-list, regenerated by `allowed_layouts.py` from the 14 criterion sets: **78 to 83 layouts**, none removed:
Basic Target (`target1`), Tab List, Alternating Circle Process, Small Dots Vertical, Numbered Dots Horizontal. None of
the five is in the survey's cacheless sample, so the survey's score doesn't move; they are drawn now where a document
without a cache has them.

Left by these causes for later steps: Small Dots Horizontal and Numbered Dots Vertical exact in their boxes, a text fit
off (14 for 11; cause 4's fits); Lined List, Title Picture Lineup and Circular Picture Callout all their shapes now, their
boxes off.

## 7. Second step: the text fits (cause 4)

Begun 2026-11-25 on Jason's word ("do Phase 8's next step"). The fits gone wrong where the geometry was exact or near
(phase 6's appendix): Basic Pyramid, Picture Organization Chart, Bubble Picture List, Bullet Timeline and its inverted
twin, the dots' description boxes. Each read from the gallery deck's cache (PowerPoint's) and a probe of the engine's
nodes; none was the measure's. Six were the text box or the size relation the fit was given, one the text's own body.

### 7.1 A whole fill, stated in time (Basic Pyramid)

Basic Pyramid's composite states its children's ctrX, ctrY, w and h as bare 1s (the fill and centre idiom) and the text
box, levelTx, as 0.65 of level's w at level's centre (every band but the first). The idiom's 1 gave no value: level
filled the composite only when boxes were placed, so levelTx's reference read nothing and the text took the whole band
(Word's txXfrm is 0.65 of it, centred), fitting at 38 pt for Word's 31. A whole one is now the composite's size, centred
in it, stated when the constraints are: flat3 exact in every text box and size.

### 7.2 The pyra algorithm's slopes and turns (Basic and Inverted Pyramid)

The pyra algorithm wrote no adjustments and no turns: every band a default trapezoid (adj 25000), so the bands didn't
meet as a triangle; the accent's slant and Inverted Pyramid's apex-down levels were drawn the wrong way up. The geometry
score didn't see it (boxes only); the adjustments column did (0 of 5 to 0 of 6 per instance). Word's caches, every band:
a level's trapezoid inset half the triangle's step on each side, its adj that inset over the shorter side of its box
(flat3: 108.33 / 133.33 = 81250; with pyraAcctRatio 0.32 the step scaled with the band's content, 55250), turned 180
where the apex points down. An accent (pyraAcctPos aft) is a nonIsoscelesTrapezoid slanting the same step on its side by
the level: apex up turned 180 with adj2 the step, apex down unturned with adj1 the step; its text box (pyraAcctTxMar step)
starts at the level's edge, the full band high, with no slant of its own. Now `AlgPyramid.slopes`. Basic Pyramid hier5
and hier8 exact in boxes, text boxes, sizes and adjustments; Inverted Pyramid (listed already, drawn upside down without
a cache until now) exact in its adjustments and text boxes. pyraAcctPos bef is not in the gallery: left as it was.

### 7.3 A margin an ancestor states (Picture Organization Chart)

The parent leaves room for the picture: lMarg for rootText1 = 1.05 x its w (a length read as millimetres, 77.15 pt);
the node states 0.05 x primFontSz on every side. Word's lIns is the parent's, the other three insets the node's (1.25 pt
at 25). The engine took the node's own, deferred to the size, over the parent's value, and fitted 34 for Word's 25. A
margin an ancestor's constraint states now wins over the node's own, as a node's own literal font size already yields to
an ancestor's (`Constraints.yieldsToAncestor`). Exact in every size.

### 7.4 The tx algorithm's line spacing (Bubble Picture List)

Bubble Picture List states lnSpCh 15: Word caches its bullet paragraphs at 15% line spacing, where the engine wrote 90%
for every paragraph and fitted 22 for Word's 31. lnSpPar and lnSpCh (default 90) are now the body's (two gallery layouts
state either; Theme Picture Accent's lnSpPar 100 is cached as stated). 35 for Word's 31 now: **open**, not read further
(at 15% the lines overlap; how Word measures such a block is a Word round's question).

### 7.5 A size at a factor of another's (Bullet Timeline, Vertical Circle List)

Bullet Timeline states L2TextContainer's size as 0.75 x L1TextContainer's, op equ; Vertical Circle List txLvl2 and
txLvl3 as 0.78 x txLvl1. The engine put the reference into the targets' equal-size group, and the 0.75 cap then lowered
the group each pass, to the floor: 3 and 2 pt for Word's 15 and 11, 1 pt for 19 and 15. Word's sizes are the factor's
share, rounded (11 = 0.75 x 15, 15 = 0.78 x 19). At a factor other than 1 the reference stays out of the group; the
target is the share of the reference, and where the target fits only smaller the reference comes down to the largest
size whose share it fits (`FontGroups`, an exact cap). Bullet Timeline 20 and 15 now for Word's 15 and 11: **open** (L1's
own fit: ours fits two lines of "Node Two has a longer label" at 20, Word takes the size where it is one line; its boxes
are 5.7 pt wider than Word's too). Vertical Circle List's 1 pt is its boxes (61 pt off), not the fit.

### 7.6 A secondary-sized node's floor (the dots)

Numbered Dots Vertical's descText states secFontSz 14, primFontSz from it, and its rule on primFontSz (down to 7). The
engine sizes such a node by its secFontSz and looked for a secFontSz rule only: none, so no shrink, 14 for Word's 11. With
no rule of its sizing variable a secFontSz-sized node now shrinks by its primFontSz rule. Numbered Dots Vertical exact in
every box and size; Small Dots Horizontal hier8's descText 16 as Word's (was 18), its titleText a point over.

### 7.7 A node placed from a sibling follows its hand edits (Word's pyramid rounds)

With 7.1 to 7.2 the gallery's Basic Pyramids were exact, but five of Word's hand-edit probes weren't (cr082-step3 p1-02
to p1-04, cr082-moves m4-other-10, -11): Word's levelTx follows level's custScaleX/Y and custLinFactX/Y, as a moveWith
node does, though the layout states no moveWith (p1-02: level at 80%, the text box 0.8 of the band, centred; 55 pt for
Word's 46). A child with no moveWith now follows the one sibling every constraint placing it reads (l, t, r, b, ctrX,
ctrY: `AlgComposite.follows`). First written, the survey's s82-420c436a4d-01 (vList4) left exact: its box is placed from
its img and both are moved by hand, each by its own amount; a node moved by hand itself now moves by its own edit only.
The five probes exact in every text box and size.

### 7.8 Review

A Claude Fable 5.1 subagent read the diff before commit (read-only). Nothing wrong found in the adjustments' and turns'
way to the drawing and the cache, the text box of a shape at 180, a font search's re-runs (the slopes and turns are set
again on every pass), or the tree built again for text growth. Applied: the follow of 7.7 takes the sibling's scale only
from inside it and where the follower has no scale of its own (a node placed beside its sibling, or scaled itself, was
moved or scaled too: not measured); a constraint placing every child (no forName) stops it; the ancestor's margin of 7.3
only where the ancestor names the node (the one measured), and also for a margin from a margin (Trapezoid List's form);
the accent's step text box for pyraAcctPos aft only, as its slopes; javadoc (FontGroups' equ, the rotation field); the
accent test asserts Word's 55250 on two bands, not the code's own formula. Noted, not changed: 7.5's second direction
(the reference down for a target that fits only smaller) has no Word measurement: both caches are the target at the
share. In a Bullet Timeline whose descriptions fit only small it brings the titles down with them; it is **unmeasured**,
for the Word round 7.5 already needs. 7.6's floor is taken as the primFontSz rule states it, measured with the primFontSz
at fact 1 of the secFontSz only.

### 7.9 Tests

`SmartArtFitRulesTest` (11): a whole fill read by a sibling; a node placed from a sibling following its hand scale and
move, one moved itself by its own edit only, one scaled itself by its own scale only; a band's slope and turn by the apex; an accent's slant, turn and text
box; an ancestor's margin over the node's own; the line spacing; a size at a factor of another's, and the reference down
for a target that fits only smaller; a secondary-sized node shrinking by its primary rule. Each rule's mutant fails a test
(14 mutants).

### 7.10 The gate and the list

| Set | Before (boxes exact, within 1 pt; within 1 pt with every size exact) | After |
|---|---|---|
| gallery (229) | 100, 127; 114 | 100, 127; 119 |
| survey (158) | 69, 94; 83 | 69, 94; 84 (3 Basic Pyramids' text boxes now exact, one's sizes 1 to 3 of 3) |
| st3, mv (Word's step3 and moves rounds) | the 7 Basic Pyramid probes off in sizes and text boxes | all 7 exact in text boxes and sizes |
| the other 11 sets | | unchanged, instance by instance |

No instance worse in any set. The allow-list, regenerated by `allowed_layouts.py`: **83 to 87 layouts**, none removed:
Basic Pyramid (`pyramid1`), Picture Organization Chart (`pictureOrgChart+Icon`), Numbered Dots Vertical, Small Dots
Horizontal. The survey's cacheless sample holds three Basic Pyramids, now drawn by the engine (exact).

Left open by this step: Bubble Picture List (35 for 31) and Bullet Timeline (20/15 for 15/11), both a fit Word reaches
otherwise than we do, for a Word round; Vertical Circle List's boxes.

### 7.11 Unmeasured (the rules this step follows without a Word file behind them)

| | Case | Rule followed | From | How to measure |
|---|---|---|---|---|
| U1 | An equ font reference at a factor whose target fits only smaller (7.5) | the reference comes down to the largest size whose share the target fits | symmetry with the measured direction | Bullet Timeline with a long description in L2, in a Word round (measured since: 8.5) |
| U2 | A fill-idiom child of its own size (a literal of its own, grown text) (7.1) | centred in the composite; was at its origin | the idiom's reading | a layout with such a child, Word's cache |
| U3 | A secFontSz-sized node whose primFontSz is a factor other than 1 of it (7.6) | the primFontSz rule's floor taken as stated | the one case at fact 1 | none in the gallery; a probe layout |
| U4 | pyraAcctPos bef (7.2) | no slopes, turns or step text box (as before) | not in the gallery | Basic Pyramid with dir rev |
| U5 | Every rule of 7.1 to 7.6 | PowerPoint's caches (the gallery) taken as Word's | phase 4's finding that the two agree where both are measured | the same diagrams in a Word round (7.7's pyramids are Word's) (measured since: 8.5) |

## 8. Third step: Word's round cr082-fit8 (the two fits the second step left open)

Begun 2026-11-26 on Jason's word ("do the Word round for Bubble Picture List and Bullet Timeline"). One round, 67
diagrams with no cache (`build_phase8_fit_probes.py`): Bubble Picture List (28: the gallery's tree, children 0 to 5,
a child of 1 to 12 words, parents of 1 to 6 words, the frame at 0.6 to 1.6 and the height halved and doubled, 1 to 8
parents), Bullet Timeline (31: the gallery's trees, node 2's label 2 to 9 words and one long word, 400 to 1000 pt wide,
1 to 8 nodes, a long description, the Inverted layout) and the second step's eight gallery diagrams laid out by Word
(u5-step2). Word draws every one in Aptos (the theme's minor font); the harness measures with its metric clone Akasia.
HEAD: 40 of 67 exact. After: 62 of 67, every size exact but one a point over (8.4). Analysed and ported by a Claude Fable 5.1 subagent
in a worktree of its own (one pass: the rules, the port, the tests and their mutants, the gate, this section's draft);
checked by the Opus 5.5 session (the diff read, the new tests run against the engine before it: the five rules' tests
fail, the two guards pass; the gate's sets compared instance by instance with g27).

### 8.1 An empty placeholder is measured by its prompt (Bullet Timeline)

The gallery's Bullet Timeline data has, under every event, an empty placeholder child: prSet phldr="1" with phldrT
"Write a description of the significance of this event" and no text. Word fits the body as if the prompt were the
paragraph's text and caches the paragraph empty: the gallery's trees (bt1-gallery-01, -02) L1 15 and L2 11, where the
engine fitted 20 and 15 (7.5's open case); the same tree generated again without the placeholders (bt1-gallery-03) is
20 and 15 in Word, as the engine had it. Now the fit and the grow measure a body in which an empty placeholder's first paragraph holds its
prompt as a run at the paragraph's size, and the cache holds the paragraph empty (`NodeText.prompt`,
`NodeTextBody.of(..., measuring)`, `TextFit.measured`). All four Bullet Timeline gallery trees 5 of 5 in sizes; the
other gallery layouts with such placeholders (Small Dots, Meet the Team, Alternating Circle Process, Numbered Dots,
Text Card: prompts "Description" and "Role") unchanged by it.

The all-placeholder body's own size. Word and PowerPoint cache the L2 bodies holding only a placeholder at 9 pt where
the L2 holding "Node Three" is 11 (the group's); Numbered Dots Horizontal at 7 (its rule's floor) where the filled
descText is 14; Numbered Dots Vertical, Alternating Circle Process, Small Dots, Meet the Team and Text Card at the
filled sibling's size. One rule fits all: the body takes its group's size and comes down alone, to its floor, until the
prompt fits on one line of the box (Akasia, unkerned: the prompt is 216.5 pt at 10 and 194.9 at 9 for Bullet Timeline's
210.08 pt box; 151.5 at the floor 7 for Numbered Dots Horizontal's 139.4; 238.2 at 11 for Numbered Dots Vertical's 481;
"Description" and "Role" fit at any size). **Not ported**: the engine writes no text body for a shape whose text is
empty, so there is nowhere the 9 would go (the harness checks no empty body); the group's size is unaffected, as Word's
is. Noted for a step that writes Word's empty bodies.

### 8.2 A lin's composite child squeezes its overflow back along that axis (Bullet Timeline's geometry)

Every 650-wide Bullet Timeline was 71960 EMU off at HEAD, exact at 800 and 1000 wide. Each event's composite places L1
and L2 at DropPinPlaceHolder's r (0.16h = 51.2 pt) with w 0.83w (215.75 pt), 7 pt past the composite the lin gave it
(259.94 pt wide, 320 high). Word keeps the composites where the lin puts them (the step 1650597 EMU, ours) and squeezes
each one's content along x by s = w / (0.16h + 0.83w) = 0.973737: L1 210.08 pt wide, ConnectLine 0.01h x s (39572 EMU
for 40640), every x from the composite's left x s (L1 at 634170 EMU: the composite's left, 1008 EMU, plus 51.2 x s), the
heights as stated. The round: s = 0.8696 at 400 wide, 0.9737 at 650, 0.9873 at 700, 0.9905 with 2 nodes, 0.9376 with 5.
The engine centred the overflowing content instead (-43511 EMU). Along y the same: Bullet Timeline Inverted's
ConnectorPoint below the divider is centred on DropPinPlaceHolder's b (= h) and 16.64 pt tall, so the content reaches
328.32 for 320; Word scales those composites' content by 320 / 328.32 = 0.974659 along y (L2 930838 EMU for 955040, L1
613957 for 629919, the Bullet 205972 for 211328), x untouched. Now `AlgComposite.squeeze`: a composite whose parent is a
lin scales its children's positions from its origin and their sizes by w over the farthest right and h over the
farthest bottom, each axis alone, before the hand scales, and not along an axis the composite or a child may grow
along (Horizontal Bullet List's items, rule h INF, grow past the lin's h with their text and the lin takes the height:
the survey's s82-21f1a076c3-02 went from exact to 22 for 16 before the guard). Every regular Bullet Timeline probe exact (31 of 31 bt1 to bt5
with 8.1 and 8.4); the Inverted layout's composites below the divider within 48 EMU (Word's content sits 0.004 pt
lower: a constant shift, not read).

The squeeze is a lin child's. Applied to every composite it undid the gallery: Basic Venn's circles reach 6.6 pt past
its root composite on both sides, Increasing Arrows Process's childText 1.8 pt and Ascending Picture Accent Process's
parTx 8.7 pt past the bottom, Radial List's childNode 39 pt past its cycle cell: Word keeps all of them as stated
(exact or within 1 pt at HEAD). Snake cells (Meet the Team, Icon Circle Label List) are measured at a provisional frame
and must not be squeezed there; Bending Picture Blocks' and Titled Picture Blocks' sizes came right under the squeeze
with their boxes still off, and Name and Title Organization Chart's rootComposite (a hierRoot's child) came closer:
**unmeasured** (U8), not ported.

**Open**: a child past the top edge. The Inverted layout's composites above the divider centre their ConnectorPoint on
DropPinPlaceHolder's t (= 0), so the content spans -8.32 to 320. Word scales it by 0.950238 (four shapes, to six
digits) about the composite's top and centres it (4.009 pt free above and below). 320 / 0.950238 = 336.76 = 320 + 2.014
x 8.32: not the span's 0.974659, not twice the overflow (0.950570: 392 EMU off in L2's height), not two passes of the
bottom rule. Not read; such a child is left where its constraints put it and the content centred, as before.
bt1-gallery-02 and bt6-inverted-01 to -04 stay off (99093 to 103744 EMU) with every size exact.

### 8.3 A presented transition is a paragraph of its own (Bubble Picture List)

Bubble Picture List's parent_text presents desOrSelf with no point type: each child's parTrans and sibTrans too (the
last sibTrans hidden). Word caches a bullet paragraph for each of them, empty, at the child size, 15% line spacing and
15% after: three parents with one child each (bp2-kids-02) "Node 1", "", "Item 1"; with two, "Node 1", "", "Item 1",
"", "", "Item 2"; with five, fifteen paragraphs; the gallery's "Node One", "", "Node Two has a longer label". The
engine presented the content points alone and fitted 35 for Word's 31 (the gallery), 35, 30, 27 and 22 for 30, 22, 17
and 12 (one to five children), 38 to 31 for 33 to 29 (a child of 1 to 12 words). 7.4's question was the paragraphs,
not the spacing: Word's PDFs put the items 9.905 pt apart at 9 pt over three paragraphs (3.30 each = 0.30 x 1.2207 x
9: a 15% line and 15% after it, each of the font's single line), as the measure already had it. Now a shape's points
are the presOf's content points and every presented transition the data has a point for, in presOf order (a textless
one the empty paragraph a textless node already was: Basic Matrix). All 28 Bubble Picture List probes and the gallery's
exact in every size. Only Bubble Picture List presents transitions without a point type in the gallery; a connector or
arrow presenting its sibTrans without text now has a point whose text is empty, which the fit skips as before.

### 8.4 The data paragraph's default run properties (the gallery's bold titles)

26 gallery decks' data paragraphs carry `<a:pPr><a:defRPr b="1"/></a:pPr>` (Bullet Timeline, Meet the Team, Numbered
Dots, Text Card and more; Small Dots' and Text Card Quote's with a solidFill inside). Word caches the defRPr in the
paragraph as it is and draws the text bold (pdffonts: Aptos-Bold on those pages); the engine built the paragraph
properties afresh, measured upright and cached no defRPr. Measured bold, the fits land: bt2-l1len-07's one long word
"Supercalifragilisticexpialidocious" is 200.7 pt at 14 upright and 214.4 bold for a 210.08 box, 199.0 bold at 13
(Word's 13; the engine 15, 14 with 8.2 alone); bt3-widths-01 at 400 wide 18 (19); Small Dots Horizontal hier5's
titleText 27 (the point over since the second step: "has a longer" is 153.7 bold at 28 for 144.6); Alternating Circle
Process's bigTitle 15 (16), Meet the Team's and Meet the Team Oval's nameText 11 (12). Now the paragraph's defRPr is
copied into the cached paragraph (`NodeText.Paragraph.defRPr`, `NodeTextBody.of`), the run's sz and kern over it.
Small Dots Horizontal hier8's titleText stays 19 for Word's 18: "Grandchild" bold at 19 is 96.5 pt for a 96.19 box
less 0.0017 pt in the measure, a knife edge (Word kerns Aptos by its legacy kern table; Akasia has none).

### 8.5 Confirmed

U5: the second step's eight gallery diagrams laid out by Word are exact (Small Dots Horizontal hier5's titleText now
too, 8.4; hier8's a point over). U1: a description that fits only small brings the title down with it (bt5-l2-04, -05:
6 and 10 bullets, Word 13/10 and 8/6; 0.75 x 18 = 13.5 is cached 14), as the second step's rule has it.

### 8.6 Tests

`SmartArtFitRulesTest` (18, 7 new): an empty placeholder measured by its prompt and cached empty; a presented
transition a paragraph of its own (six paragraphs for a parent and two children, the empties bullets at the child
size at 15%); a data paragraph's defRPr cached and measured (13 bold for 14 upright); a lin's composite child squeezed
along each overflowing axis (x by 200/230, y by 400/440, the other axis untouched); a root composite keeping its
overflow; a composite whose child may grow not squeezed along that axis; a child past the left or top edge left alone.
Each rule's mutant fails a test (8 mutants: the prompt not
measured, textless transitions excluded, the defRPr not copied, no squeeze, the squeeze for every parent, along x only,
past the left edge too, the grow guard off).

### 8.7 The gate and the list

| Set | Before (exact, within 1 pt) | After |
|---|---|---|
| gallery (229) | 100, 127 | 101, 128 (8 better: Bubble Picture List and Bullet Timeline exact, Bullet Timeline Inverted's sizes 5/5, Small Dots Horizontal hier5's and Alternating Circle Process's and the two Meet the Teams' sizes exact; 6 changed, off before and after: Picture Accent List and Picture Lineup closer, Accented Picture's desText further) |
| survey (158) | 69, 94 | 69, 94 (unchanged instance by instance; the first gate had hList1's s82-21f1a076c3-02 worse, the grow guard restored it) |
| fit8 (67, Word's round) | 40, 40 | 62, 62 (48 better, 3 changed: the Inverted layout's 5 within 99093 to 103744 EMU, every size exact) |
| st3 (78) | 50, 65 | 50, 66 (l1-labeled-05 to 1pt) |
| lab (18) | 4, 11 | 4, 13 (b1-vertical-06 and b2-horizontal-06 to 1pt; b1-vertical-05/-08/-09/-10 and b2-horizontal-04 closer, off still) |
| the other 11 sets | | unchanged, instance by instance |

No instance worse in any set. The allow-list, regenerated by `allowed_layouts.py` over the 15 sets and the round: **87 to
89 layouts**, none removed: Bubble Picture List (`BubblePictureList`) and Bullet Timeline (`BulletTimeline`). Bullet
Timeline Inverted stays out (8.2's open case). Module tests: 37 suites, 305 tests, 0 failures.

### 8.8 Unmeasured (the rules this step follows without a Word file behind them)

| | Case | Rule followed | From | How to measure |
|---|---|---|---|---|
| U6 | A prompt in a node a rule lets grow (TextGrow) (8.1) | measured as the fit measures it | the fit's rule | Vertical Bullet List with an empty placeholder child |
| U7 | The size of an all-placeholder body (8.1's 9) | none written (no txBody for an empty body) | Word's and PowerPoint's caches read, not ported | write Word's empty bodies, then the one-line rule |
| U8 | A snake's or a hierarchy's composite child whose children overflow (8.2) | left as stated (HEAD) | lin children measured; Bending/Titled Picture Blocks' sizes improve under the squeeze | Bending Picture Blocks in a Word round |
| U9 | A child past the left edge (8.2) | left as stated, centred (HEAD) | the top edge's factor not read | Bullet Timeline Inverted above the divider is the open case |
| U10 | The squeeze with a hand scale on the overflowing child (8.2) | squeeze, then the hand scale | order chosen | Bullet Timeline with L1 custScaleX |
| U11 | A transition presented but absent from the data's points (8.3) | no paragraph | the data always has them in the gallery and the rounds | a probe with the cxn's parTransId missing |
| U12 | A defRPr with a size or a face of its own (8.4) | copied as it is; the run's sz and kern over it | b="1" and b + solidFill measured | a probe with defRPr sz |
| U13 | Picture Lineup's child with a position and no size (noted in 8.2) | the composite's whole size (HEAD) | PowerPoint's cache shows h - t | Picture Lineup in a Word round |

## 9. Fourth step: the allow-list's rule per diagram (hand edits)

Begun 2026-11-26 on Jason's word ("do the per-diagram hand-edit rule and the cycles' connectors"), which settles the
form phase 6's appendix left open ("The rule relaxed: unedited instances only": he leaned to a sensible rule, the
recommendation was per diagram). Implemented by the Opus 5.5 session, reviewed by a Claude Fable 5.1 subagent (no
defect; its minor points taken: the probe harness includes the second tier, the unlisted-cache log names the edit,
`allowed_layouts.py` stops when the edits table doesn't match the reports and wants an unedited gallery instance). No
Word round: the gate's sets already hold the instances.

### 9.1 The rule

A **hand edit** is a `cust*` attribute on any point's `dgm:prSet` in the data model (custAng, custFlipVert/Hor,
custSzX/Y, custScaleX/Y, custT, custLinFactX/Y, custLinFactNeighborX/Y, custRadScaleRad/Inc): what a resize, a move,
a turn or a text size set by hand in Word or PowerPoint writes (`layout_edits.py` reads the same attributes from the
gate's decks). The allow-list gains a **second tier**: a layout not listed whose every instance with no hand edit, in
the gallery and Word's rounds, passes the list's measure (every box and every text size within 1 pt) is listed as
`<uniqueId> unedited`. The engine lays out a diagram on such a layout only when its data model carries no hand edit
(`AllowedLayouts.allows(uniqueId, data)`); one with a hand edit is drawn as its text, a list, as a layout not listed
is, and the reason given names the edit. `SmartArt.writeCache` follows the same rule (a hand-edited diagram on a
second-tier layout is written only on the caller's word, `anyLayout`). The first tier is as it was, edited or not.

### 9.2 The list

`allowed_layouts.py <reports> <gallery> <edits.tsv>` (the third argument new: `layout_edits.py`'s table over the 16
sets) over HEAD's gate (g2): the first tier unchanged, 89; the second **3**:

| Layout | Unedited instances (gallery, rounds) | Hand-edited instances within 1 pt (rounds) |
|---|---|---|
| Basic Process (`process1`) | 3 + 28, all exact | 34 of 39 |
| Vertical Process (`process2`) | 1 + 1, exact | 47 of 51 |
| Basic Cycle (`cycle2`) | 3 + 2, all within 1 pt, none exact | 7 of 8 |

Vertical Process's unedited instances are 2; the survey adds two more, both drawn as Word draws them (below).

**The Labeled Hierarchies are not in it.** Phase 6's appendix grouped them with these three as "off for hand-edited
round probes", but their misses carry no `cust*` attribute: the lab round's (phase 4) b1-vertical-05, -08, -09, -10
(Labeled Hierarchy with 3 to 5 top nodes: boxes off, bgRect a point over) and b2-horizontal-04 (Horizontal Labeled
Hierarchy: boxes off, the level shapes a point over) are unedited. The hand-edit rounds (`build_labeled_edit_probes.py`,
cr082-lhedit) aren't in the gate's sets. They stay off for their banded trees, not for hand edits.

### 9.3 The survey

The survey's cacheless sample is the check (123 of its 158 diagrams are hand-edited). On the three layouts: 7 diagrams.
**2 are now laid out**, both unedited Vertical Process: s82-2baa9dd54e-01 exact, s82-2aa7dd53a6-01 within 0.9 pt. The
5 hand-edited stay a list, as before: Basic Process s82-0b2ae5f6ed-06 (custScaleX/Y, custT; 7 pt off) and
s82-2f1699761b-01 (custT; 24 pt), Vertical Process s82-2a3742a575-01, -06 and s82-5995953a2b-02 (80 to 256 pt). So no
diagram the engine draws by this rule is drawn off. The engine's layouts are unchanged (the spike harness doesn't read
the list), so the gate's sets are as at HEAD.

### 9.4 Tests

`AllowedLayoutsTest` (2, new): each of the fourteen `cust*` attributes is a hand edit and none is not; the second tier
laid out only with no hand edit, a copy's `#n` ignored, the first tier edited or not. `CachelessSmartArtTest` (12, 2
new): a diagram on a second-tier id drawn laid out, the same with a custScaleX drawn as a list, a first-tier layout
laid out hand-edited; `writeCache` declining the hand-edited one (the reason naming custScaleX) and writing it on the
caller's word. Five mutants each fail a test (the edit not checked, the second tier dropped, custScaleX or
custRadScaleInc not read, the `unedited` mark not parsed). Module tests: 311, 0 failures; SmartArtFoTest and SmartArtHtmlTest 24.
