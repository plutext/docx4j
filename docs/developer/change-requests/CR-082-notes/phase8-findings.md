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

## 10. Fifth step: the connectors in a cycle (cause 3)

Begun 2026-11-26 on Jason's word, from phase 6's appendix: the `conn` algorithm's arcs and circular arrows round a
ring (cycle1, cycle3, cycle5, cycle6, cycle8, Gear, hProcess4), why 2 of 17 cycle layouts were listed. Read from the
gallery's caches (PowerPoint's, every cycle at three nodes) and, where clean, the survey's Word caches (Text Cycle
s82-4be82b195d-01 at three nodes agrees with the gallery's figure to 0.02 pt; Block Cycle s82-20533ce8a4-01 at twelve
is the measurement 10.2 is short of). Analysed and ported by a Claude Fable 5.1 subagent in a worktree of its own (one
pass: the rules, the port, the tests and their mutants, the gate, this section's draft and the probe set for the Word
round the step leaves open); checked by the Opus 5.5 session (the diff read, the nine tests run against the engine
before it: 6 fail and 3 error; the list regenerated over its gate with §9's edits table: the same six added, the
second tier unchanged).

### 10.1 A spacer takes a ring position of its own (Text, Block, Nondirectional Cycle)

Text Cycle lays out, per node, a `dummy` (alg sp, no shape, 2.8 x sibSp square), the node and its sibTrans; Block
and Nondirectional Cycle the node, an `spNode` (1.6 x sibSp) and the sibTrans. The engine grouped a point's children as
one ring item, so the first node sat at 12 o'clock and the ring was 1.4 times too small. Word's three nodes sit 60,
180 and 300 degrees from 12 o'clock in Text Cycle (dummy, node, dummy, node, ...: six positions at 60) and 0, 120, 240
in Block Cycle (node, spNode, ...). Now every child laid out for a content point takes a position, a spacer (alg sp,
no shape type) its own, the point's other children one together, in document order, spanAng over the count apart
(`AlgCycle.isSpacer`, `arrangeWithSpacers`). A conn child takes none, as before (Basic Cycle's arrows between its three
nodes, exact at HEAD).

### 10.2 The ring's radius with spacers: a spacer and its neighbour slid apart along their chord

In units of the node's stated width, with the ring at the exact scale s and the node on Word's grid of s: Text Cycle
r / s in [0.9687, 0.9706] (the gallery and Word's s82-4be82b195d-01), Block Cycle [0.8655, 0.8669]; the plain chord
rule (HEAD's, (w_a + w_b) / 2 + sibSp between neighbours) gives 0.86 and 0.77, half diagonals 1.15 and 0.92, the
circumference as widths plus gaps 0.82 and 0.74. What fits both to four digits: the chord between a spacer and its
neighbour is the distance at which their boxes touch when slid apart along the line between their positions (30
degrees off the horizontal for the top item's pair at six positions: (w_a + w_b) / 2 / cos 30, or the heights over
sin 30 where that is less) plus sibSp: Text (1 + 0.42) / 2 / cos 30 + 0.15 = 0.9698, Block (1 + 0.24) / 2 / cos 30 +
0.15 = 0.8659. The radius is the larger of that over every such pair and the plain chord between consecutive content
items (Basic Cycle's 0.866, which the slide rule would put at 0.955). The fit takes the items' boxes and the circular
arrows' reach (10.5) at one scale, the slack centred, the content items on the grid, the ring exact, as the plain
ring. Text Cycle 1035 EMU (0.08 pt: Word's ring centre lies between the fit on the arrow's box and the fit on the
dummy's edge, 0.05 pt from each), Block and Nondirectional Cycle 1875 EMU (0.15 pt in the arc's diameter), every
size exact (HEAD fitted 36 and 35 for Word's 27 and 26 in boxes 1.4 times too big). **Unmeasured at other counts**
(U14): Word's Block Cycle of twelve has r / s = 3.197 where the slide rule over every pair gives 3.375 and over the
first pair 2.970; no rule tried fits three and twelve both. That diagram carries custRadScaleRad and custRadScaleInc
(a hand-scaled radius), so it is no measure of the rule unedited. The round's cy1 and cy2 ask.

### 10.3 A literal sibSp is read over the item's stated width (Continuous Cycle)

Continuous Cycle states `sibSp val="15"` (15 mm = 42.52 pt) for nodes as wide as the cycle (650 pt) before the fit.
Word's chord between nodes is 1.0654 of the node (r 172.957, the node 280.88 = 885/2048 x 650): 1 + 42.52 / 650, the
gap scaling with the ring to 18.4 pt. The engine read a literal of 1 or more as the default half a width (HEAD: the
nodes 222 pt wide, 59 pt off). Now `AlgCycle.gapRatio` takes the literal over the item's width as the constraints
state it: all three decks 289 EMU, sizes exact (HEAD 22, 26 and 20 for Word's 28, 32 and 26).

### 10.4 A curved connector is an arc of the circle its diam states, through its two ends

Segmented Cycle's arrowWedge1 (diam 0.84 w = 336, from dummy1a's tL to dummy1b's tL), Gear's connector1 (1.15 x gear1's
w, from gear1srcNode's midR to gear1dstNode's tCtr, 1 mm boxes), its connector2 (-1.1 x gear2's w, a
leftCircularArrow), Continuous Cycle's sibTransFirstNode (1.01 x userA, userA -1 x the cycle's diam, longCurve from the
first node's midR to its midL) and the ring arcs (Text and Block Cycle: the cycle's diam, begPts/endPts radial) are
each cached about the centre of the circle of radius |diam| / 2 through the two end points: on the right of the chord
from begin to end for a positive diam (Segmented: (206.93, 196.0), 84 pt off the chord's midpoint; Gear's connector1
(429.7, 287.1), cached (429.66, 287.16)), on the left for a negative (Gear's connector2; Continuous Cycle's centre
below its chord, 69 pt above the ring's centre); run clockwise where (diam > 0) xor longCurve, else counter-clockwise
(curve the short way, longCurve the long: Continuous's 253 degrees clockwise about a centre on its left). connDist is
the chord; begPad and endPad are lengths along the arc (Block Cycle: 0.2 x 163.74 = 32.75 pt = 11.79 degrees at r
159.04, the cached start's offset from the box's crossing to 0.01; Continuous: -0.2 x 280.88 reaches 18.43 degrees back
past midR, cached 18.4; endPad 0.05 stops 4.6 short of midL). For radial ends the begin is where the ring leaves the
source's box in the direction run and the end where it enters the destination's (Text Cycle's first arrow 0.866 to
58.995 degrees: out through node 1's bottom edge, in through node 2's right; the third 249.46, out through node 3's
right edge, which the ring reaches where it doesn't reach the top). Now `AlgConnector.curved` and `ringCrossing`; the
diam and the dimensions stated off it (Continuous Cycle's wArH, hArH, stemThick and userA) are read again off the
parent's constraints once the cycle has its ring (the cycle publishes 2r as its diam: Text Cycle's `diam val=1` with
`rule diam INF` and Continuous Cycle's `diam refType w` are placeholders), then the connector's own off connDist and
its user variables.

The ends by name (`AlgConnector.ends`). Segmented's dummies are the composite's own children (the doc point, moveWith
the wedge), Gear's sites both laid out for the source node, Continuous's dstNode the source's own shape, Vertical
Equation's srcNode vNodes the lin of all the nodes: findings 3's rule (the name under the end's own point, not past
another content point) found none and the engine drew to the point's visible shape or nothing. Now, after the name for
the end's own point: the destination's name under the source's point (not the source itself), then a name laid out
for no content point at all (Vertical Equation's arrow is the diagram's own child with no end points of its own: both
its names are found there). Not the source's name under the destination's point: an assistant's
rootConnector would stand in for a manager's that has none (the first gate: 11 Organization Chart probes of rounds oc
and oc2 and 2 survey documents off by up to 3.7 pt; restored). Circular Bending Process's last arrow names dstNode
`shape` for a first item named `firstNode`: the source's `shape` is the source itself, excluded, the visible shape
stands as before. Vertical Equation's arrow, cause 4 of the appendix, is exact with it.

### 10.5 The box and adjustments of a circularArrow

Word caches a 2D arc as a circularArrow (leftCircularArrow counter-clockwise) in a square on the circle's centre of
|diam| + th + thh, th the stem (stemThick, else 0.6 h) and thh the head's half width ((hArH else h) - th / 2: Text
Cycle 0.7 h; Continuous Cycle 0.1 diam - 0.065 diam / 2 = 23.349, cached 23.349): Text 292.67 + 29.40 + 34.30 =
356.36 (cached 356.360), Segmented 336 + 19.2 + 22.4 = 377.6, Gear 253 + 13.2 + 15.4 = 281.6, Continuous 349.37 +
22.48 + 23.35 = 395.2. adj1 = th / side, adj5 = thh / side, adj4 the start, adj2 the head's length (wArH, else h / 2:
Text 24.5 pt, Segmented 16, Gear 11) as an angle at the circle's radius, adj3 the tip less it (plus it
counter-clockwise: Gear's connector2 adj4 247.3, adj3 174.82, the tip at dst 167.65). The connector's h is re-derived
off the parent's constraints as the straight arrows' is (thickness()); where an ancestor states it for the connector
by name, the connector's own literal yields (Gear's `h val=10` mm beside 0.1 x gear1's w = 22: the cached stem 13.2 =
0.6 x 22), as a margin and a font size do (7.3). Gallery: Segmented Cycle exact in every box, size and adjustment;
Gear hier5 every cached shape exact (the two site rects the engine draws, which Word doesn't cache, keep it off:
"exact+extra"), Gear flat3's arrows exact, its gear3 off as at HEAD; Continuous's three decks 289 EMU; Text Cycle's
adjustments within 0.02 degrees.

### 10.6 A 1D curved connector is a custGeom arcTo in the circle's square

Block and Nondirectional Cycle (dim 1D) are cached as a custGeom of one path, moveTo the start on the ring and arcTo
wR = hR = r from the start angle through the sweep, in the ring's own square (318.08 = 2 x 159.04 on the ring's
centre). Now `Shape.arc`, written by `SmartArtDrawing.arc`.

### 10.7 Tests

`SmartArtCycleConnectorsTest` (9): a spacer's ring position and the slide rule's radius (Text Cycle's three nodes
within 0.1 pt of the cache); the ring arc's circularArrow box and five adjustments, the start at the box's crossing
(a right edge, not a top the ring misses); a 1D ring arc's box, radius and pads along the ring (0.2 and
Nondirectional's 0.01); a literal sibSp over the stated width; a longCurve with a negative diam clockwise about a
centre left of its chord, its negative begPad and its head off wArH; an arc through two stated points found among the
diagram's own, and found by name under the source's point; an ancestor's named size over the connector's own
literal; a negative diam counter-clockwise as a leftCircularArrow with the centre mirrored. All nine fail at HEAD's
engine. Each rule's mutant fails a test (17 mutants: spacers not positions; the slide rule off, or without sibSp; the
literal sibSp as before; the arrow's reach out of the fit; the centre on the other side; longCurve the short way;
adj3 the tip plus the head; the head's half width hArH; the head's length h; pads as fractions of the sweep; radial
ends at the centres; the 1D box; the destination not sought under the source's point; no node of the diagram's own;
the own literal size over the ancestor's; diam not read again off the parent).

### 10.8 The gate and the list

| Set | Before (exact, within 1 pt) | After |
|---|---|---|
| gallery (229) | 101, 128 | 103, 138 (13 better: Segmented Cycle and Vertical Equation exact; Text Cycle x3, Continuous Cycle x3, Block Cycle and Nondirectional Cycle within 1 pt with every size exact; Gear hier5 every cached shape exact (+2 site rects Word has not), Gear flat3's arrows exact; Alternating Flow's arrows drawn, off with its lin) |
| survey (158) | 69, 94 | 70, 97 (9 better: Segmented Cycle of seven exact, Continuous Cycle of six 1148 EMU, Text Cycle of three 1204 EMU; Block Cycle of twelve, Text Cycle of twelve, Segmented of six (one arrow 1.2 pt low), Continuous of four, two Alternating Flows all their shapes now, off still) |
| the other 14 (Word's 13 rounds and fit8) | | unchanged, instance by instance |

No instance worse in any set (a first gate had 11 Organization Chart probes of rounds oc and oc2 and 2 survey
documents off through the end search; 10.4's restriction restored them). The allow-list, regenerated by
`allowed_layouts.py` over the 15 criterion sets: **89 to 95 layouts**, none removed: Text Cycle (`cycle1`), Continuous
Cycle (`cycle3`), Block Cycle (`cycle5`), Nondirectional Cycle (`cycle6`), Segmented Cycle (`cycle8`), Vertical
Equation (`equation2`). The survey's cacheless sample holds Continuous Cycle (1), Segmented Cycle (2), Text Cycle (2)
and Block Cycle (1): drawn by the engine now. Module tests: 320, 0 failures (with §9's); SmartArtFoTest and
SmartArtHtmlTest 24.

**The survey on the six** (7 diagrams, drawn as lists before): the 3 with no hand edit within 1 pt (Text Cycle
s82-4be82b195d-01 and Continuous Cycle s82-44018983ef-01 0.1 pt; Segmented Cycle s82-13e0ba3c2f-01 exact); the 4
hand-edited ones off: Segmented Cycle s82-4f25d7e165-01 (custLinFactNeighborX/Y) 1.2 pt, Block Cycle
s82-20533ce8a4-01 (custRadScaleRad/Inc, custT) 9.8 pt, Continuous Cycle s82-132307411a-01 66.7 pt and Text Cycle
s82-3cb6c24013-01 146.6 pt (custRadScale*, custScaleX/Y, custAng). No hand-edited instance of these layouts is in the
criterion sets, so they take the first tier by the list's rule as it stands; §9's second tier would keep those 4 a
list. Open for Jason: whether a layout with no hand-edited instance measured goes in the second tier. Left by this step: Gear
(the site rects; gear3's own size), Multidirectional Cycle (its straight arrows' length), Alternating Flow (its lin),
Cycle Matrix (not a connector), and the ring at other counts (10.9, the round cr082-cyc).

### 10.9 Unmeasured (the rules this step follows without a Word file behind them)

| | Case | Rule followed | From | How to measure |
|---|---|---|---|---|
| U14 | The ring with spacers at other than three nodes (10.2) | the slide rule over every neighbouring pair, the larger of it and the plain chord | three nodes (gallery, Word's s82-4be82b195d-01); Word's twelve sits 5 % inside it | cr082-cyc cy1, cy2 |
| U15 | What bounds the ring's fit: the circular arrow's box or the spacer's edge (10.2) | the arrow's box (which puts Text Cycle's node on Word's grid step) | 0.0013 of the node apart at 650 x 400 | cy3 (square, tall and wide frames) |
| U16 | A negative diam's sense (10.4) | counter-clockwise, leftCircularArrow; the centre left of the chord | Gear's connector2 and Continuous Cycle's long way (two cases) | cy8 (dir rev) |
| U17 | A ring arc with no pads stated (10.4) | the straight connector's defaults, 0.22 and 0.25 of connDist | none in the gallery states none | a probe layout |
| U18 | Continuous Cycle's other count branches (diam 1.26 at four, 1.04, 1.1) and the literal sibSp at other counts (10.3) | as stated | three nodes | cy4 |
| U19 | Every rule of 10.1 to 10.6 | PowerPoint's caches (the gallery) taken as Word's | phase 4's finding that the two agree; 10.2's Word case agrees | cy u-gallery |

## 11. Sixth step: Word's round cr082-cyc (the cycles at other counts, reversed, and Gear)

Begun 2026-11-26 on Jason's word. One round, 50 diagrams with no cache (`build_phase8_cycle_probes.py`): Text Cycle at
2 to 8 nodes and at four frames, Block Cycle at 2 to 12, Continuous at 2 to 7, Nondirectional at 4 and 6, Segmented at
1 to 7, Gear at 1 to 3, Multidirectional at 2 to 5, Alternating Flow at 2 to 4, five layouts reversed, and the seven
cycle gallery decks laid out by Word. Every one silent. HEAD (6140538ed): 29 of 50 within 1 pt. Analysed and ported by a
Claude Fable 5.1 subagent in a worktree of its own (one pass, as the fifth step's); checked by the Opus 5.5 session
(the six new tests run against 6140538ed's engine: 5 fail and 1 errs, the nine before pass; the list regenerated
over its gate: the same change). The round was run on Jason's standing word for CR-082 rounds. The round becomes the gate's
seventeenth set (`cyc`), a criterion of the list.

The fifth step's unmeasured, answered: U14 Text Cycle's ring holds at every count and frame (cy1, cy3: within 1 pt
at HEAD), Block Cycle's at 4, 5 and 6 (2, 8 and 12 were off: 11.1); U15 the fit's bound is the arrow's box as ported
(cy3); U16 a negative diam runs the other way as ported (Text, Block and Continuous reversed within 1 pt at HEAD;
Segmented reversed is another rule, 11.3); U18 Continuous Cycle at 5 and 6 as ported, 7 another rule (11.2), 4 and 2
open; U19 PowerPoint's caches are Word's (u-gallery, seven decks within 1 pt). Word's save of the reversed Gear drops
the diagram point's `dir rev` from its presLayoutVars (the layout has no `arg="dir"` test), so a reversed Gear is a
Gear; the engine draws it so.

### 11.1 With spacers, the first two pairs set the ring, and the plain chord is no floor

Block Cycle at two nodes (stAng -90: the nodes left and right, the spacers above and below): Word's ring is 0.551 of
the node (r 164.15, the node 297.71 = 938/2048 of 650), the slide rule's first pair exactly (the node and its spacer
along the 45 degree chord: the half heights' sum 0.445 over sin 45, plus sibSp 0.15, is 0.779 = 2 r0 sin 45), under
the plain chord between the two nodes (1.15 / 2 = 0.575) that the fifth step kept as a floor: HEAD 10.2 pt off. At
twelve (24 positions at 15 degrees, r 181.29, the node 56.65 = 357/4096 of 650, r / s 3.1495): the second pair's slide
(the first spacer to the second node, 22.5 degrees off the horizontal: 0.62 / cos 22.5 + 0.15 = 0.8211) sets the ring
(3.1456, 0.12 % under); the third pair (37.5 degrees, where the heights bind at 0.731) sits 0.09 apart by the slide's
measure, so the max over every pair (3.375, HEAD's) overshoots by 2.6 pt. At eight (r / s 2.2486) the second pair
again, 0.7457 + 0.15 for Word's 0.8774: 2.5 % over, 1.19 pt in the node, as at HEAD; a roundRect corner contact
(0.7208) would fit it but moves three and Continuous's seven the wrong way: **open** (U20). Now `arrangeWithSpacers`
takes the slide chord over the pairs (0, 1) and (1, 2) only, with no plain-chord term; Text Cycle, whose binding
pairs are among the first two at every count probed, is unchanged. Block Cycle: two 4031 EMU, twelve 12093 EMU
(0.95 pt), eight as HEAD.

### 11.2 A plain ring of box-shaped nodes is sibSp apart by the slide rule too (Continuous Cycle)

Continuous Cycle at seven (roundRect nodes 1 x 0.5, the literal sibSp 0.0654 of the node): Word's chord between
neighbours is 1.1718 of the node (r 176.10, the node 129.81 = 409/2048 of 650), not the plain 1.0654: the nodes slid
apart along the chord between the first and second positions, 25.7 degrees off the horizontal, touch at the half
widths over cos 25.7 (1.1098) and sit the gap beyond, 1.1752 (0.3 % over). At three, five and six the plain chord is
the larger and Word's. Now a ring without spacers whose items are box-shaped (rect, roundRect and their snip and round
variants) takes the larger of the plain chord and the slide over the first two pairs; Basic Cycle's circles, which
touch at their width along any line, keep the plain chord (the slide would put them at 0.955 for the measured 0.866).
Continuous at seven 143092 to 3105 EMU; the gallery's Tabbed Arc (a cycle of roundRects) 97051 to 134 EMU with it.
At four Word's ring is the slide's alone (0.5465) under the plain chord's 0.7534 that binds at three and five: **open**
(U21), ours 51 pt off as at HEAD. At two Word's nodes fill the height (288 x 144 at 112 pt apart) and the arrow's
diameter is 385.2 (neither 1.04 x the ring's 256 nor read otherwise): the engine's nodes are exact and its arrow is
dropped, the chord (288) exceeding 1.04 x 256: **open** (U22).

### 11.3 The head at the begin: the arc run the other way; ends at one point

Segmented Cycle's `dir rev` branch states the same ends and diam with `begSty arr, endSty noArr`: Word caches a
leftCircularArrow on the same centre, adj4 30 (dummy1b's angle), the tip at 270 (dummy1a): the arc from the end to
the begin, counter-clockwise, its head at the begin. Now with begSty arr and endSty noArr the ends swap and the sense
turns (`AlgConnector.curved`): cy8-rev-04 exact. The one-wedge branch (`arrowWedge1single`, a longCurve with begSty
arr) puts dummy1a and dummy1b at one point (0.5 w, 0.08 h; 1 mm squares): Word's circle of 168 passes through the
point and the point one box's width to its right, its centre (326.42, 199.99) below them, the arrow clockwise from
the right point (adj4 270.48) all but that width round to the tip at the left (adj3 264.06 + 5.46 = 269.52). Now
ends nearer than nothing are set the destination's box width apart along +x: cy6-segmented-01 exact (1 EMU).

### 11.4 A hidden sp with text is no shape (Gear's sites)

Gear's gearNsrcNode and gearNdstNode (alg sp, hideGeom rects, presOf self) were drawn as 2.8 pt squares Word's
caches lack, and fitted the node's text in them: the sizes 47 for Word's 65 at one node, 13 for 17 at three. Now a
hideGeom sp node is no shape (a hidden tx carrier still folds its text into the visible shape): Gear at one and two
nodes exact in every box and size, the gallery's gear--hier5 exact, gear--flat3 and the three-node probe exact in
every size and all but gear3's box (HEAD's: 192 wide at (249, 0) for Word's 156.8 turned 345 at (266.6, 17.6), not
read).

### 11.5 Tests

`SmartArtCycleConnectorsTest` (15, 6 new): a Block Cycle of two with no plain-chord floor; one of twelve set by its
second pair; a Continuous Cycle of seven slid apart; an arrow with its head at the begin run the other way; an arc
whose ends coincide run all but a width round; a hidden sp with text no shape. The six fail at 6140538ed's engine.
Each rule's mutant fails a test (6 mutants: the slide over every pair; the plain floor back; no slide for box-shaped
plain rings; the head at the begin not run the other way; coincident ends not set apart; a hidden sp drawn).

### 11.6 The gate and the list

| Set | Before (exact, within 1 pt) | After |
|---|---|---|
| cyc (50, Word's round; HEAD h0) | 6, 29 | 11, 37 (11 better: Block Cycle of two and twelve and Continuous of seven within 1 pt; Segmented's one wedge and reversed exact; Gear's seven instances every size exact, one and two nodes exact; none worse) |
| gallery (229; g2) | 103, 138 | 104, 140 (Gear hier5 exact, Gear flat3 its sizes; Tabbed Arc 97051 to 134 EMU) |
| survey (158) | 70, 97 | 70, 97 (the hand-edited Block Cycle of twelve 124265 to 116912 EMU; the hand-edited Text Cycle of twelve, s82-3cb6c24013-01, 1861986 to 1896210 EMU, off with every size equal either way: its ring from the first two pairs now) |
| the other 14 sets | | unchanged, instance by instance |

No instance's status or size worse in any set. The allow-list, regenerated by `allowed_layouts.py` over the 16
criterion sets with the round's 50 rows in the edits table (none edited): the first tier **95 to 94**: Tabbed Arc
(`TabbedArc+Icon`) on; Continuous Cycle (`cycle3`: its two and four nodes, 11.2) and Block Cycle (`cycle5`: its eight,
11.1) off, the round now a criterion; the second tier (Basic Cycle, Basic Process, Vertical Process unedited)
unchanged. The survey's unedited Continuous Cycle s82-44018983ef-01 (0.1 pt) is a list again with its layout off.
Module tests: 326, 0 failures; SmartArtFoTest and SmartArtHtmlTest 24. Still off in the round: Block Cycle of eight (1.19 pt),
Continuous of two (its arrow) and four (its ring), Gear of three (gear3's box), Multidirectional Cycle (4) and
Alternating Flow (3), as at HEAD.

### 11.7 Unmeasured and open

| | Case | Rule followed | From | How to measure |
|---|---|---|---|---|
| U20 | Block Cycle of eight (11.1) | the second pair's slide, 2.5 % over Word's | cy2-blockcount-05 | the contact's geometry (a corner's?) at 7 to 11 nodes |
| U21 | Continuous Cycle of four (11.2) | the plain chord (Word takes the slide alone) | cy4-continuous-02 | why four differs from three and five |
| U22 | Continuous Cycle of two (11.2) | the arrow dropped (its chord past its diameter) | cy4-continuous-01 | what diam is to Word at two nodes (385.2 for a ring of 256) |
| U23 | A box-shaped plain ring other than Continuous Cycle's and Tabbed Arc's (11.2) | the slide rule | those two | Multidirectional Cycle's ring in cy9 (off for its arrows) |
| U24 | Gear's gear3 box (11.4) | HEAD's | cy7-gear-03, gear--flat3 | the composite's ar and gear3's fit |

## 12. Seventh step: Word's round cr082-edit (hand edits on the listed layouts)

Begun 2026-11-26 on Jason's word. Asked whether a layout whose hand-edited instances had never been measured should
be laid out for a hand-edited diagram, he chose "Measure instead of assuming". The list's first tier then held 94
layouts, of which 86 had no hand-edited instance in the gate's sets. The survey's 43 hand-edited diagrams on those 86
were 29 within 1 pt and 14 off (Grouped List 258 pt, Horizontal Multi-Level Hierarchy 220, Text Cycle 149, Vertical
Box List 87...). One Word round, 151 diagrams with no cache (`build_phase8_edit_probes.py`; run on Jason's standing
word for CR-082 rounds; his ruling the same day, through the VM session: "Run it, numbers are fine", so a probe may
carry the numbers of a survey diagram's cust* attributes, never its text). It covers the 20 layouts the survey's
hand-edited diagrams use, one job each, on the gallery's diagram at 650 x 400 pt:
- the diagram with no edit;
- up to two survey diagrams' edits on it;
- one edit at a time on the shape the survey edits most: custScaleX 150 %, custScaleY 70 %, custLinFactNeighborX
  30 %, custLinFactNeighborY -30 %;
- custT on every content point at 14 pt;
- on the rings, custRadScaleRad 120 % with custRadScaleInc 10 %, and Text Cycle's custAng 30 degrees.

Every one silent; Word kept all 411 cust* attributes. The round is the gate's eighteenth set (`edit`), a criterion
of the list, its edits in `layout_edits.py`'s table (131 of its 151 instances hand-edited). The engine is unchanged:
nothing in this step is ported.

### 12.1 What misses

HEAD: 90 of 151 exact, 120 within 1 pt. Every unedited instance passes (20 of 20). By the edit:

| Edit | Pass |
|---|---|
| custT alone | 22 of 24 |
| custLinFactNeighborY | 17 of 21 |
| custLinFactNeighborX | 16 of 20 |
| custScaleX | 12 of 20 |
| custScaleY | 11 of 20 |
| custRadScaleRad and Inc | 0 of 3 |
| the survey's edits together | 9 of 15 |

The misses are spread across the layouts, with no one cause read. The worst are Segmented Cycle's first arrow scaled
or moved (113 to 189 pt), Vertical Bullet List's parent scaled (177 pt) and Vertical Box List's (163 pt); Grouped
List and Process List miss on four probes each. Staggered Process and Basic Venn miss on a text size only, their
boxes exact.

### 12.2 The list

`allowed_layouts.py` over the 17 criterion sets with the extended edits table: **14 of the 20 move to the second
tier** (laid out only unedited, §9): Framed Text Picture, Opposing Ideas, Upward Arrow, Text Cycle, Segmented Cycle,
Process List, Grouped List, Vertical Box List, Segmented Process, Radial Cycle, Vertical Bullet List, Staggered
Process, Basic Venn, Linear Venn. 6 stay in the first, every hand-edited probe within 1 pt: Horizontal Multi-Level
Hierarchy, Table List, Vertical Block List, Vertical Picture List, Trapezoid List, Titled Matrix. The first tier 94 to
80; the second 3 to 17.

**The survey**, on the 14: of its 24 hand-edited diagrams, the 11 that were off are now drawn as lists (Grouped List
258 pt, Text Cycle 149, Vertical Box List 87 and 3.4, Vertical Bullet List 8 to 16 four times, Radial Cycle 2.9,
Segmented Cycle 1.2, Staggered Process a size); so are the 13 that were within 1 pt. Its 2 unedited diagrams on them
are laid out as before. The first tier's 66 layouts with no hand-edited diagram in the survey stay unmeasured for
edits.

Module tests: 326, 0 failures; SmartArtFoTest and SmartArtHtmlTest 24 (the list's change moves none of them).

### 12.3 Open

Porting the hand scales and moves on the 14 layouts would bring them back to the first tier: the scales most (custScaleX
and Y miss on 9 layouts), then the ring's radius scales. The round's decks (scratch wr1/ed/pc) are the oracle for it.

## 13. Eighth step: the hand edits on the second tier's 14

Begun 2026-11-26 on Jason's word ("Port the hand edits on the 14"), in a Claude Fable 5.1 subagent's worktree (analysis,
port, tests, mutants, gate and this draft in one pass; the Opus session's light check, docs and commit). The oracle is
§12's round cr082-edit: its 151 decks, HEAD passing 115 by the list's measure (every box and text size within 1 pt).
Each miss was read against its unedited pair with a throwaway probe (Word's boxes by pres name beside the engine's);
the rules were ported into the mechanisms there were (AlgLinear's hand scales and moves, AlgComposite's handScale,
handMoves and align, AlgCycle.handEdits, the carrier fold, custT), and nothing added where one deck stood alone and no
model fitted. **142 of 151** now pass (98 exact; from 90 / 120). **Nine of the 14 return to the first tier**: Framed Text
Picture, Opposing Ideas, Upward Arrow, Process List, Grouped List, Segmented Process, Staggered Process, Basic Venn,
Linear Venn. Five stay: Radial Cycle (09), Text Cycle (08), Vertical Box List (03, 1.4 pt), Vertical Bullet List (04,
05), Segmented Cycle (02 to 05).

### 13.1 Rules

- **A run's sizes an ancestor states shrink with its fit** (`AlgLinear.unreachedAlong`, `statedAbove`). Vertical Box
  List list1-04: the row's margin (0.05 of the list's w) and text (0.7, at custScaleX 150 %) overflow the row (715 for
  650) and Word shrinks both by the bisection's 3720/4096 (29.52, 619.85), the heights as they were; Grouped List
  lProcess2-02: the inner list's one childNode at 141.443 % in the 260 the composite above states: 259.65 = 260 x
  1.41443 x 723/1024. The engine's bisection reached only the run's own constraints (k = 0; list1-04 collapsed to 11 pt
  rows). Only where an ancestor states the size from a length (not a font size: Vertical Box and Bullet Lists' heights
  broke), the run states none, every child is so stated (Table Hierarchy's rows hold a measured sub-tree: the survey's
  s82-3f0b728414-02 lost its tree without this) and the fit isn't the no-fit fallback (scale 0).
- **A child's parts hand-scaled past it take the slot; the child keeps its size in it** (`AlgLinear.partsHandExtent`,
  `Measure.partLo`). Process List lProcess1-03: the header at 150 % refits the run at 15.12 h for 13.12 (42.97 pt), the
  first column's slot 257.81 with the 171.87 column centred in it (child at 43.12), the header 257.81 about its centre;
  Grouped List lProcess2-03: the childNode three levels down at 150 %: aNodes 193.92 = 206.30 x 3850/4096, the first
  slot 1.2 a, aNode 19.39 in; Segmented Process process4-05: parentTextArrow at 70 %: the run refitted larger (the
  arrow 171.52 for 152.00, the slot 120.07). The parts' scales across the flow don't enter (U31).
- **A hand-scaled thickness is held to the frame, not a nested run's band**: the header 257.81 wide in its 171.87
  column (lProcess1-03), childNode 232.71 in its 155.14 list (lProcess2-03); Vertical Process's box is its frame, so
  phase 4 §12.2's rule stands there.
- **Moves held by the diagram's frame, a lone child moved by its own size, the neighbour slot a length**
  (`moveByHandEdits`, `neighbourSlot`). list1-03 / -07: parentText custLinFactNeighborY -13.146 % / -30 % moves 11.31 /
  20.9 pt up out of its row, the first row's to the frame's top (the engine held it in the row: no move);
  lProcess2-05 / -06 / -02: the lone childNode by 0.3 of its own width (49.51) and height (78: 120 to 42), to the
  frame's top at -100 %; Linear Venn venn3-05: the first circle 14.98 right = 0.3 x |-49.96|, its overlap a negative
  sibTrans (the engine moved it left and held it at 0).
- **A constraint reading a placed node reads its size before the hand scale** (`LayoutNode.laidOut`,
  `Constraints.refreshFromPlaced`). lProcess1-04: the header at custScaleY 70 % leaves the other headers' w = 4 x
  header h at 198.05 (the engine read the scaled 34.66: 138.72).
- **A ring's drawing keeps its centre** (`AlgCycle.drawnBounds`, the move returned so the ring's connectors follow).
  Radial Cycle radial6-05: the top node at 70 %, its top receding 15.90: everything 7.95 up (hub 138.25 to 130.30, the
  arcs 49.34 to 41.39), the arcs' bottom (378.54) being the drawing's; radial6-02 (a bottom node 24 % wider, 12.77
  further left and 4.83 lower): everything 6.38 right, nothing down; radial6-03 / -04 (the hub 180 %, the top node
  150 % wide, inside the bounds): nothing; Text Cycle cycle1-03 (a node 150 % wide): 18.84 left and its arrows with it,
  nothing up (centring in the box, §13.11's reading, took it 14.73 up); cycle1-04: nothing. The ring's circle bounds the
  drawing where its connectors are curves (connRout curve / longCurve); Basic Radial's spokes and Basic Cycle's arrows
  are straight and their symmetric scales move nothing (c1-05, c2-03 as they were).
- **The frame never pulls a moved node back in** (`AlgComposite.handMove`). Opposing Ideas OpposingIdeas-02: the arrows
  scaled 20.03 / 24.16 past the frame's sides, moved further out by custLinFactX -36 / 56 % and custLinFactNeighborX
  -100 / 100 %: unmoved (custLinFactNeighborY -7.44 % on the second applies, 21.28 up). The engine clamped them in.
- **A root composite centres what its hand-scaled children draw, a composite child by its content as far as its box;
  a nested composite aligns in its slot** (`AlgComposite.align`, `contentBounds`, `LayoutNode.slot`). Upward Arrow
  arrow2-04: the arrow at 70 % (60..340 of 400) beside arrowDiagram3 (the frame's size, horzAlign / vertAlign none, its
  bullets and text 101..400): everything 30 up (the engine took arrowDiagram3's box, 0..400, and moved nothing); Titled
  Matrix matrix1-04: tile4 at 150 % past the matrix composite and the frame: nothing moves (U26); Framed Text Picture
  FramedTextPicture-03: the cell's Image stays at the cell's left while its ParentText reaches 23.76 past the cell, the
  slot (below) being the cell's frame; Vertical Picture List vList4-04 (img 150 %, 20 left of its row): the row's parts
  10 right, as HEAD had it, the row's box being the slot across.
- **A snake cell's slot grows to its hand-scaled parts** (`AlgSnake.grownSlot`): FramedTextPicture-03, the first cell's
  slot 304.5 for 280.74, the second item 23.74 further right and the row centred again (11.87 each way), the second
  row as it was. Left-to-right rows from the top left; other grids keep theirs (U32).
- **A folded text carrier's box follows the shape's hand scale** (`SmartArtLayout.withHandScaleOf`). Basic Venn
  venn1-04: circ1 at 70 %, its txXfrm 176 x 75.60 for 176 x 108 and its centre 16.80 above the circle's for 24.00: the
  text 23 for 33; Staggered Process vProcess5-05: the carrier's 0..120 to 18..102, 26 pt for 37; vProcess5-02
  (ThreeNodes_3 at 40.2 x 36.5 %): 171.19 wide for 425.76, the carrier's right from the unedited connector's l (the
  hand edits come after the layout). The carrier's own constraints don't read the shape; where they do, it followed
  already (Basic Pyramid's levelTx, p1-02, which a first draft scaled twice).
- **A shape whose node text is custom isn't fitted** (`SmartArtLayout.customSize`, `NodeText.customShape`,
  `NodeText.UNFITTED_PT`). FramedTextPicture-02: the first item's node 13 pt custom with a child paragraph that isn't:
  13, the bullet **36**, and the other two items fitted together at 30 (24 unedited, the first item having set the
  group's minimum); vProcess5-03: "Node Four" 12 pt custom, its bullet 36 in a 553 x 120 box (29 unedited), the custom
  shapes out of the group. The shape is custom by its first point with text (a transition the shape also presents
  doesn't count; §13.28's rule needed every point custom); its custom paragraphs keep their runs' sizes, the others are
  cached at 36 pt whatever their level: a constant from two decks, not a fit (neither box holds the bullet's text at 36;
  U28).

### 13.2 Not ported

Radial Cycle radial6-09 and Text Cycle cycle1-08 (custRadScaleRad 120 % with custRadScaleInc 10 %): Word turns the node
4.0 degrees at the scaled radius (Text Cycle: r 175.60 = 1.2 x 146.32, -26.0 for -30; Radial Cycle then holds the node
at the frame's top, x 285.47 = 325 + 193 sin 4.0 - 53), where §13.11's half-step (c1-09 / -10, c2-06 re-read: 12.0
degrees for 20 %, c1-09 held at the frame's bottom) gives 6; a six-position ring's step gives 3; no model gives both
(U25). Segmented Cycle cycle8-02 to -05: the arrowWedge scaled about its centre (566.40 wide), moved by its own size
unheld (y -108.08), and at custScaleY 70 % cached as a leftCircularArrow 264.32 tall (U27); its box is the arc's (§10.5),
not childBoxes', and -03 keeps the layout off the first tier regardless. Vertical Box List list1-03: the boxes right,
the childText 82.59 for 81.15 in the rows with 12 pt text (a tenth of a line; 100.45 for 100.37 at 30 pt): 1.4 pt (U29).
Vertical Bullet List vList2-04 / -05: the font search; Word fails every size for a parentText scaled 150 % across the
frame (5 pt, the floor) and takes 35 for one at 70 % tall, the grown unscaled box (94.80, shared by the equ group)
holding its text at 0.7 (66.36); the engine's 46 (the width held to the box) and 5 (U30).

### 13.3 Tests

`SmartArtHandEditsTest` (15, new): one a rule, on layouts of the measured layouts' shape with the round's numbers
(3720/4096 and 3850/4096 on the grid, 259.65, 42.97, 7.95 up, 30 up, 36 pt...); 14 fail on f02f35d18's engine (the guard
that Titled Matrix moves nothing passes there too). 13 mutants, one a rule (the shrink dropped; the parts' extent
dropped; the move held to the run; the slot signed and none for a lone child; the scaled box read back; the ring
centred in the box again; the frame pulling a node back; a composite child by its box; the carrier unscaled; custom by
every point; the thickness held to the band; the snake's slot; the slot's alignment): each killed by one to three
tests. Module tests: 339, 0 failures; SmartArtFoTest and SmartArtHtmlTest 24.

### 13.4 The gate and the list

Eighteen sets (§12's seventeen and `edit`) against HEAD's (wr1/cyc/g3, wr1/ed/h0): `edit` 90 exact / 120 within 1 pt of
151 to **98 / 142**, 30 better, none worse; `gallery` 104 / 140 of 229 unchanged in count, 4 closer (Lined List to
0.07 pt, Pyramid List x3 exact, Architecture Layout and Table Hierarchy still off), Detailed Process off either way
with its worst shape 116 to 124 pt (its second roundRect now in the frame, its sizes as they were); `survey` 70 / 97 to
**75 / 100** (13 closer: Grouped List s82-229c3afb72-01 and Vertical Box List s82-2f93d59dc6-01 exact, three Vertical
Block Lists, a Radial Cycle, a Chevron List, a Pyramid List...), three off either way moving a few pt on layouts
hundreds of pt off (hProcess3 523 to 528, hProcess4 463 to 471 and 162 to 172, their text sizes closer). The fifteen
other sets unchanged to the EMU (st3's c1-05, c2-03 and p1-02 moved in a first draft and were brought back: the ring's
circle only with curved connectors, the carrier scaled only where it didn't follow).

`allowed_layouts.py` over the seventeen criterion sets with the edits table: the first tier **80 to 89** (the nine
above), the second **17 to 8** (Radial Cycle, Text Cycle, Segmented Cycle, Vertical Box List, Vertical Bullet List, and
§9's Basic Process, Vertical Process, Basic Cycle). The survey's hand-edited diagrams on the nine, drawn as lists since
§12.2, are laid out again.

### 13.5 Open

| | Case | Rule followed | From | How to measure |
|---|---|---|---|---|
| U25 | custRadScaleInc with custRadScaleRad on a ring with spacers (13.2) | half the step (6 degrees; Word 4.0) | radial6-09, cycle1-08 | Inc alone and Rad alone on Radial Cycle and Text Cycle at 3, 4, 5 nodes |
| U26 | A composite child's content past its box, in a root composite's centring (13.1) | counts as far as the box | arrow2-04 (inside), matrix1-04 (past) | a child whose content is inside its box on one side and past it on the other |
| U27 | Segmented Cycle's arrowWedge hand edits (13.2) | none (the arc's box) | cycle8-02 to -05 | the leftCircularArrow swap at other custScaleY; the unheld move's bound |
| U28 | A custom shape's non-custom paragraphs (13.1) | 36 pt | FramedTextPicture-02, vProcess5-03 | a node paragraph that isn't custom beside a custom one; other box sizes |
| U29 | Vertical Box List's childText growth at 12 pt beside hand edits (13.2) | the engine's | list1-03 | the same column with custT 12 and no edit |
| U30 | The font search against a hand-scaled text box (13.2) | the width held to the box; the search as it is | vList2-04, -05 | the shrunk box's text at each size; a text scaled past the frame |
| U31 | A hand-scaled part's extent across the run's flow (13.1) | the band unchanged | none | a composite's part scaled across in a lin that chases its thickness |
| U32 | A snake cell's parts scaled in a reversed or right-to-left grid (13.1) | the grid as it is | none | Basic Bending Process with a cell's part at 150 % |

## 14. Ninth step: Word's round cr082-open (the eighth step's open questions)

Begun 2026-11-26 on Jason's word ("let's try to settle those open questions U25–U32 in §13 with Word rounds"). One
round, cr082-open (`build_phase8_open_probes.py`; run on Jason's standing word for CR-082 rounds): 12 jobs, 92
diagrams with no cache, one job a question (two where a question spans two layouts), each job's first diagram the
unedited pair, purpose-built content (the gallery's diagrams and generated one-word nodes). All silent, nothing
repaired, every diagram cached, all 87 cust* attributes kept; the thirteen presentation points the builder wrote for
generated rings were rewritten by Word (presStyleCnt the real count, presStyleIdx renumbered with the hub left out,
presLayoutVars added) with the edit kept, and the builder now writes them so. HEAD (f09b269de) against the round: 44
of 92 by the list's measure (17 exact, 45 within 1 pt). The port, by the Claude Fable 5.1 subagent in one pass as §13:
**75 of 92**.

### 14.1 What the round settled

- **U25, custRadScaleInc and Rad (op01 Radial Cycle, op02 Text Cycle: 30 probes).** Inc 10 % turns a node 4.0 degrees
  at three nodes, 3.0 at four, 2.4 at five; 20 % twice that, -20 % the other way; the same with Rad 120 %. On a ring
  where a spacer (an arc, a circular arrow) takes a position between nodes the unit is a third of the step between
  nodes; on a plain ring (Basic Radial, Basic Cycle, §13.11) half of it: `AlgCycle.incTurn`, Inc x step / (1 + the
  positions a node takes). Rad alone: exactly 1.2 r and 0.8 r, nothing else moving; the frame holds a node per axis
  (op02-05, -11: y at 400 - h, x where the scaled radius put it). 21 of the 30 pass; the nine that don't are the ring's
  connectors beside a node moved by Rad, which Word draws through the moved node (op01-05: the blockArcs' boxes 176.85,
  89.60 and 203.49, 43.46 for 160.40, 49.34; op02-06: the two arrows 39.30 up): the engine places them on the ring
  (U33).
- **U26, a composite child's content past its box (op03 Upward Arrow, op04 Titled Matrix: 9).** Upward Arrow's
  textBox3c at custScaleX 200 %, 11 pt past the frame's right: everything 8 pt left (the arrow 5 to -3): the content
  counts in full. Titled Matrix's tiles at 120 % past the frame: nothing moves. arrowDiagram3 places its children with
  horzAlign and vertAlign none; the matrix composite aligns its own: a root composite's composite child counts by its
  content along an axis it leaves unaligned, by its box otherwise (`AlgComposite.align`). All 9 pass; §13's "as far as
  the box" was the wrong reading of the same two layouts.
- **U27, Segmented Cycle's arrowWedge (op05: 11).** custScaleY 50 and 70 %: a leftCircularArrow 188.80 and 264.32 tall;
  90, 110, 150 %: a circularArrow 339.84, 415.36, 566.40; custScaleX 70 %: 264.32 wide; arrowWedge2 at 70 %: a
  circularArrow; all about the centre, the adjustments as they were. custLinFactNeighborX 100 %: 318.05 right, the
  box's centre at the frame's right edge; NeighborY -100 %: the centre at the top; custLinFactX 50 %: 188.80, half its
  width. Ported in `AlgConnector.handEdits` (the routed arc scaled about its centre, moved by its own unscaled size,
  the centre held in the frame); `AlgComposite.handScale` leaves a connector's stated box alone, which sizes its head
  and stem. 9 of 11 pass; the swap to leftCircularArrow (below a threshold between 70 and 90 %, and not on arrowWedge2)
  stays unported (U34).
- **U28, a custom shape's non-custom paragraphs (op06 Framed Text Picture, op07 Staggered Process: 11).** 36 pt holds
  at custT 13, 20 and 40, with two child bullets, at 400 x 250, and on Staggered Process; node 2 custom with node 1 not
  leaves node 1 fitted alone. The child custom at 9 pt with the node not: the node's paragraph at 36 as well. A shape is
  custom when any of its text points is (`NodeText.customShape`, `SmartArtLayout.customSize`), its first paragraph at
  its own size where custom, else 36. All 11 pass.
- **U29, Vertical Box List's childText at 12 pt (op08: 5).** custT 12 on every point: 82.59 again (the engine 81.15);
  on the parents only, the 131 % scales with and without the move: exact. The 1.44 comes with the childText's own
  custom 12 pt text (U35). 4 of 5.
- **U30, the font search against a hand-scaled box (op09 Vertical Bullet List, op10 Vertical Box List: 11).**
  parentText at custScaleX 101 % or 120 %: the floor, 5 pt; a text scaled past the frame across its run fits at no size
  (`FontSearch.fits`, against the diagram's frame). At custScaleY 90, 70, 50 %: 43, 35, 26; every row 70 %: 40; 70 % in a
  600 pt frame: 45; the scaled row's box is the grown unscaled box times the scale (66.36 = 94.80 x 0.7, 94.80 the
  text's height and insets at 35 with no slack, shared by the equ group): `TextGrow.grown` grows a hand-scaled node to
  its text's need over the scale, slack-free, and the search measures the text in the grown box. Vertical Box List's
  parentText at 150 %: 28 pt. 7 of 11 pass; the engine settles one to four sizes above Word on the 70 and 50 % rows,
  its text 2 pt taller at 35 pt (U36).
- **U31, a part scaled across a thickness-chasing run (op11 Process List, Linear Venn: 6).** A header at 150 or
  200 %: its column 74.27 or 99.02 tall at the band's top, the band grown and everything centred again (12.38, 24.76
  up), no refit of the widths; the child at 150 % the same; Linear Venn's circle at 150 % about its centre, nothing
  else. `AlgLinear.measure` takes a child's cross size from its parts' scaled extent across. All 6 pass.
- **U32, a snake's reversed grid (op12: 9).** Basic Bending Process (revDir, no off) with node 1 at 150 %: alone on the
  first line, at the grid's right where the reversed line below starts (250.07..624.74); node 3 at 150 % on the
  reversed line, Vertical Bending Process, Framed Text Picture reversed and with four items: as the engine had them. A
  short line in a revDir snake hugs the far end whether reversed or not (`AlgSnake`). All 9 pass.

### 14.2 Tests

`SmartArtOpenRoundTest` (8, new): the third-of-a-step turn (4.0 degrees at 10 %, -8.0 at -20 %); the root centred on a
child's content past the frame where the child aligns nothing (16.25 left), and nothing moved where it does; the
curved connector scaled about its centre and moved by its own width, its centre held at the frame's edge; the shape
custom by its child (the node at 36, the child 13); the revDir snake's short first line at the far end; the band grown
by a header at 150 % (everything a quarter header up); the search's floor for a text past the frame. 7 fail on
f09b269de (the aligning-child guard passes there too). Nine mutants, eight killed; the ninth (content in full whatever
the child's alignment) survives because the two readings coincide on the synthetic layout (an aligning child centres
its content, so it grows both ways): the gate's op04 and matrix1-04 are its measure. Module tests: 347, 0 failures; SmartArtFoTest and SmartArtHtmlTest 24.

### 14.3 The gate and the list

Nineteen sets (§13's eighteen and `open`) against §13's gate (wr1/ed-analysis/gate) and HEAD's open report (wr1/op/h1):
`open` 17 exact / 45 within 1 pt of 92 to **28 / 75**, 37 better, none worse (the seventeen left: the nine U33 arcs, the
two U34 swaps, U35's one, U36's five); `edit` 98 / 142 of 151 to **101 / 147**, 7 better, none worse (left: list1-03
and vList2-05, cycle1-08 whose arrows follow its node, cycle8-03's swap); `survey` 75 / 100 of 158 to **76 / 101**, 5
better (s82-1c92d242be-02 and s82-2f93d59dc6-01 among them), two off either way moving 0.15 pt on Alternating Flows
170 and 470 pt off (s82-424465ae15-01, -02). The sixteen other sets, the gallery among them, unchanged to the EMU. A
first draft of the round's snake rule moved the survey's Repeating Bending Process (s82-2a3742a575-03) 108 pt and a
first draft of the custom shape rounded the survey's 10.5 pt texts to 11; both corrected before the gate.

`allowed_layouts.py` over the eighteen criterion sets (`open` the eighteenth; its 71 hand-edited decks appended to the
edits table, wr1/op/edits.tsv) gives §13's list unchanged: the first tier 89, the second 8. No first-tier layout is
pushed out by the round (Upward Arrow, Process List, Framed Text Picture, Staggered Process, Basic and Linear Venn,
Titled Matrix pass every probe); the five with a miss (Radial Cycle, Text Cycle, Segmented Cycle, Vertical Box List,
Vertical Bullet List) are in the second tier already.

### 14.4 Open

| | Case | Rule followed | From | How to measure |
|---|---|---|---|---|
| U33 | A ring's connectors beside a node moved by custRadScaleRad (14.1) | placed on the ring | op01-05/-06/-07/-11/-15, op02-06/-07/-11/-15 | the arc's circle from its two boxes (Radial Cycle 176.85, 89.60 / 203.49, 43.46; Text Cycle 152.80 and 140.84, -39.30): through which points, of what radius |
| U34 | Segmented Cycle's leftCircularArrow swap (14.1) | circularArrow | op05-02, -03 | custScaleY 75, 80, 85 % on arrowWedge1; 50 % on arrowWedge2 and 3 |
| U35 | Vertical Box List's childText with its own 12 pt custom text (14.1) | the engine's growth (81.15 for 82.59) | op08-02, list1-03 | custT at 8, 12, 18, 24 on the children alone; the childText's txXfrm |
| U36 | The search's size for a row hand-scaled along the column (14.1) | one to four sizes above Word | op09-03/-04/-05/-08 | the grown row's text height at each size (Word's 45.36 at 35: 1.296 em) against the engine's measure |
| U37 | A composite child aligning its own content, grown asymmetrically past its box (14.1) | by its box | none (op04's tiles grow both ways) | a nested aligning composite with one part scaled past one side |

## 15. Tenth step: Word's round cr082-open2 (the ninth step's open questions)

Begun 2026-11-26 on Jason's word ("do the next round"). One round, cr082-open2 (`build_phase8_open2_probes.py`, on
build_phase8_open_probes.py's helpers; run on Jason's standing word for CR-082 rounds): 8 jobs, 56 diagrams with no
cache, one job a question and layout, each job's first diagram the unedited pair, purpose-built content with round
figures. All silent, nothing repaired, every diagram cached, all 77 cust* attributes and all 521 presentation points
(the builder's eight synthetic ones among them, written as Word numbers them) kept. HEAD (0b107f9cb) against the round:
25 of 56 by the list's measure (15 exact, 25 within 1 pt). The port, by the Claude Fable 5.1 subagent in one pass as
§13 and §14: **34 of 56**.

### 15.1 What the round settled

- **U33, the ring's connectors beside a node moved by custRadScaleRad (q01 Radial Cycle, q02 Text Cycle: 24).** Radial
  Cycle: a spoke at 80 or 120 % takes its two arcs with it, their boxes the same size (329.20) at new places (q01-03:
  176.85, 89.60 and 203.49, 43.46); at 140 % the boxes grow to 343.36; two spokes moved, each arc follows its own; the
  same at four and five spokes. Each arc is the circle of the ring's radius through its two spokes' centres, its centre
  on the ring's side of the chord, a semicircle where the chord exceeds the diameter (343.36 = 2 x 167.86 + 7.64, 167.86
  half the chord): `AlgConnector.ringArc` through `throughBoth`. All 12 pass. Text Cycle: its circular arrows (routed
  connectors, begPts and endPts radial) move too, by unequal amounts (31.75 and 38.35 pt from the ring's centre at
  120 %), their boxes never changing size (356.36, even at 140 %); not through node centres. Read as the arc's end
  moving with its node (the ring's crossing of the box as laid out, translated with it; `AlgCycle.handEdits` keeps the
  box before the move) and the circle of the stated diameter, at least a semicircle, through the two ends: a hand
  calculation of q02-03's crossings lands 1.3 pt from Word's centre, the engine's crossings 3.5 to 6.3 pt, so q02 comes
  from 22 to 78 pt off to 5 to 16 and no probe passes (U38).
- **U34, the leftCircularArrow swap (q03 Segmented Cycle: 10).** arrowWedge1 at custScaleY 60 %: swapped (as 50 and
  70 % were); at 75, 80, 85 and 95 %: not; arrowWedge2 at 50 %: swapped (not at 70 % in cr082-open); arrowWedge3 at
  50 %: swapped; custScaleX 50 and 90 %: not. The threshold is in (0.70, 0.75) for arrowWedge1 and in (0.50, 0.70) for
  arrowWedge2: it depends on the wedge (its sweep), and the adjustments never change. Not ported (U39). 7 of 10 pass.
- **U35, Vertical Box List's childText with its own custom text (q04: 6).** custT on the children at 8, 12, 18 and 24
  pt: the parents' search ends at 38, 37, 35 and 33, the empty row's childText (the base) 75.40, 73.42, 69.45 and
  65.48, the rows with text 77.76, 82.59, 88.98 and 94.13 (the growth 2.36, 9.17, 19.53, 28.65); the children at 12 with
  the parents custom at 30: 82.59 again. The engine is 1.8 pt short at 8 and 1.44 at 12, within 1 pt at 18 and 24: a
  constant of 1.5 to 2 pt missing from its growth at small sizes (an inset or the line height), no model found (U40).
  3 of 6 pass.
- **U36, the search with a hand-scaled row (q05 Vertical Bullet List: 8).** The parents custom at 20, 28, 35 or 44 pt in
  a 70 % row give one and the same column (the scaled row 59.84, the others 85.49, the children 45): custom text takes
  no part in the search nor in the growth; the rows are the primFontSz constraint at the children's fitted size.
  Unscaled with the parents at 28 or 35: rows 81.07, children 43. Every row 70 % at 35: rows 61.91, children 47. So
  §14's question (the grown row's text height per size) isn't answered this way, custom rows not growing. Ported:
  `FontSearch.fits` leaves a custom shape's text out. The engine still sizes a custom row by its custom size where Word
  takes the search's (q05-04, 44 pt: the row 83.17 for 85.49, the children 40 for 45): q05-04, -05 and -08 stay off
  (U41). 5 of 8 pass.
- **U37, a nested aligning composite with a part past one side (q06 Cycle Matrix, q07 Basic Matrix, q08 Grid Matrix:
  8).** Cycle Matrix is 4 pt off unedited (its quadrants 4 pt right and down; the layout isn't on the list, the
  gallery's instance off), so its edits can't be read yet. Word: quadrant4 (turned 270 degrees) at custScaleX 150 %
  moves the other quadrants 10.25 right and nothing down, its own box 259.80 tall (20.50 past the frame's bottom: half
  of it is 10.25); quadrant1 (not turned) at 150 %: the others 10.25 right; child1 at 150 % in a group aligning nothing:
  centred where it was, nothing else moving. Basic Matrix's quad4 and Grid Matrix's rect4 (root children) at 150 %:
  nothing moves (4 of 4 pass). U42 for the Cycle Matrix layout, U37 kept.

### 15.2 Tests

`SmartArtOpen2RoundTest` (2, new): the arcs of a Radial Cycle-shaped ring through a spoke moved to 120 % (the ring's
radius through both centres, on the hub's side) and a semicircle at 140 %; a column whose parents are custom at 60 pt
fitted as without them. Both fail on 0b107f9cb. Four mutants (the arcs left on the ring; the ring's radius kept past the chord; the circle's centre on the far side of
the chord; custom text fitted by the search): each killed. Module tests: 349, 0 failures; SmartArtFoTest and SmartArtHtmlTest 24.

### 15.3 The gate and the list

Twenty sets (§14's nineteen and `open2`) against §14's gate (wr1/op-analysis/gate) and HEAD's open2 report
(wr1/op2/h1): `open2` 15 exact / 25 within 1 pt of 56 to **15 / 34**, 18 better, none worse (the 22 left: Text Cycle's
nine U38 arcs, the three U39 swaps, U40's three, U41's three, Cycle Matrix's four); `open` 28 / 75 of 92 to **28 / 80**
(Radial Cycle's five U33 arcs, now through the moved spoke), none worse; `edit` 101 / 147 of 151 unchanged (one
closer); `survey` 76 / 101 of 158 to **76 / 103** (two Radial Cycles within 1 pt now; one off either way moving
0.0002 pt). The fifteen other sets, the gallery among them, unchanged to the EMU. A first draft moved a connector's end
for a turn by custRadScaleInc and for a hand scale too, which lost cr082-open's op02 Inc probes and cr082-edit's
cycle1-03/-04; the radial move alone carries an end, read at the box's centre, and both were brought back before the
gate.

`allowed_layouts.py` over the nineteen criterion sets (`open2` the nineteenth; its 44 hand-edited decks appended to the
edits table, wr1/op2/edits.tsv): **Radial Cycle (radial6) returns to the first tier** — every hand-edited instance in the
rounds now within 1 pt, its arcs following a moved spoke — the first tier 89 to 90, the second 8 to 7 (Text Cycle,
Segmented Cycle, Vertical Box List, Vertical Bullet List, Basic Process, Vertical Process, Basic Cycle). No first-tier
layout drops out: Cycle Matrix, 4 pt off unedited, was never listed. The survey (no criterion) has one hand-edited Radial Cycle still 1.2 pt off (s82-026cc773d1-01, 15,625 EMU): it is laid out now, where it was a list.

### 15.4 Open

| | Case | Rule followed | From | How to measure |
|---|---|---|---|---|
| U38 | Text Cycle's arrows beside a node moved by custRadScaleRad (15.1) | the ring's crossing of the box as laid out, moved with the node; 3.5 to 6.3 pt off | q02-02 to -12 | the arc's ends from Word's adjustments (adj3, adj4 on the 356.36 box) at 80, 120, 140 %: which points of the moved box they meet |
| U39 | Segmented Cycle's leftCircularArrow swap (15.1) | circularArrow | q03-02, -07, -08; cr082-open op05-02, -03 | arrowWedge1 at 71, 72, 73, 74 %; arrowWedge2 at 55, 60, 65 %; a wedge of a two-node Segmented Cycle (another sweep) |
| U40 | Vertical Box List's childText growth at 8 and 12 pt (15.1) | the engine's | q04-02, -03, -06 | Word's childText txXfrm (the insets) at 8 and 12; the same with lnSpcCh changed |
| U41 | A custom row's height in a column searched by its children (15.1) | the custom size's | q05-04, -05, -08 | custT 60 and 10 on the parents, unscaled: the rows against the children's fitted size |
| U42 | Cycle Matrix unedited (15.1) | the engine's, 4 pt off | q06-01, the gallery | the quadrants' placement (147.80, 22.80 for the engine's 151.80, 26.80: the circle composite 8 pt wider and taller, or offset) |
| U37 | A nested aligning composite's part past one side (15.1) | its box | q06-02, -03 | read once U42 is settled |

## 16. Eleventh step: Word's round cr082-open3 (the tenth step's open questions)

Begun 2026-11-26 on Jason's word ("do another round on U37–U42"), in a Claude Fable subagent's worktree (the round's
design and builder, then the reading, port, tests, mutants, gate and this draft; the Opus session ran the round and
does the light check, docs and commit). The round is `build_phase8_open3_probes.py`: 6 jobs, 52 diagrams, purpose-built
content and round figures only, every diagram with no cache and its unedited pair first. Word opened all of them
silently, repaired nothing, cached all 52 and kept all 53 cust* attributes; custT survived at 8, 10, 12 and 60 pt. It
renumbered four of the builder's synthetic presentation points, keeping their edits (a generated Segmented Cycle's
arrowWedge1 presStyleCnt 1 to the node count; Cycle Matrix's child3 presStyleIdx 0 to 2 and presStyleCnt 1 to 4); the
builder now writes Word's numbering. HEAD (6502aa7a6) passed 15 of 52 by the list's measure (7 exact); the port passes
**27 of 52** (19 exact).

### 16.1 Rules ported

- **U42, settled: a composite's child placed by its r (b) alone moves by its rOff (bOff)** (`AlgComposite.childBoxes`).
  Cycle Matrix's circle states quadrant1 at r = 0.5w with rOff = -0.01w and b = 0.5h with bOff = -0.01h, quadrant3 at l
  = 0.5w with lOff = 0.01w: Word leaves 8 pt between the quadrants of a 400 pt circle (147.80 + 173.20 = 321.00; 329.00)
  where the engine, reading lOff and tOff only, left 4 (quadrant1 and quadrant4 4 pt right, quadrant1 and quadrant2 4 pt
  down). The same at every count and frame measured: one node alone, two to four nodes with a child each, one node with
  three children, 400 x 400 (6.16 pt between 133.23 pt quadrants), 800 x 400, 650 x 650 (r05-01 to -09, all exact now;
  the gallery's Cycle Matrix and round cr082-open2's q06-01 to -04 with them, and two survey decks). A child also placed
  by its l or ctrX (t or ctrY) keeps to that: not measured with an rOff.
- **U37, in part: a nested composite centres the hand-scaled content of a child that aligns nothing**
  (`AlgComposite.align`: the content rule of 13.1 at every composite, not the root alone). Cycle Matrix's children
  composite (520 wide at x 65) holds child1group (horzAlign and vertAlign none) and a placeholder its own size. child1
  at custScaleX 150 % reaches 49.40 pt past the composite's left: Word centres content and placeholder together, child1
  296.40 wide at 40.30 (24.70 right of where its centre-scaled box would sit), the quadrants where they were (r05-12);
  with four nodes child3 past the composite's right, every child box 24.70 left (r05-13). The circle composite does
  the same through its own placeholder with no new rule once U42 is in: quadrant4 at custScaleX 150 % (turned 270
  degrees, so 259.80 tall as drawn) reaches 20.50 past the circle's left in its own unturned box, and the quadrants
  move 10.25 right (r05-10, exact). So the overshoot counts in the node's unturned box, and what re-centres is the
  composite holding the scaled part, not the root: 13.1's reading of Upward Arrow and Titled Matrix (whose matrix is the
  root) stands.
- **U41, in part: a hand scale on a row its custom text grew scales the grown row** (`TextGrow.grown`). Vertical Bullet
  List's parents custom at 60 pt, taller than any row the search gives: rows of 114.24 (r04-02); the first parentText at
  custScaleY 70 % is 79.97 tall, 0.7 of the grown row, and the children fit at 24 pt for 16 in the room it frees
  (r04-04). The engine grew the scaled row again until its scaled box held the text (the fitted text's rule, 13.1:
  166 pt, the children driven to 4 pt, 61.6 pt off). The same rule makes round cr082-open2's q05-04, -05 and -08
  (custom parents in a 70 % row) exact, and three survey Vertical Bullet Lists pass. At 10 pt custom the rows are the
  search's (81.07, children 43: r04-03, exact before and after), as §15 had them at 28 and 35.

### 16.2 Measured, not ported

- **U38 (Text Cycle's arrows beside a node moved along its radius).** Ten decks, 2.7 to 9.5 pt off, unchanged. What
  the adjustments show: unedited, each arrow is the nodes' ring (r 146.33 at three nodes) from where it leaves one
  node's box to where it enters the next, the head (adj2, 9.60 degrees) ending there (adj4 0.87 = the ring's crossing
  of node 1's bottom edge, adj3 49.39 = the crossing of node 2's right edge at 59.0 less the head). With node 1 at 120 %
  the arrow's box keeps its size (356.36) and its circle still has the ring's radius, still enters node 2 at the very
  point it did (400.39, 303.56), and leaves the moved node on the same edge (y 165.72, the edge moved with the node) but
  3.5 pt further along it than the node's own move carries the old crossing (28.85 for 25.35). The engine's circle
  (the ring's radius through the unmoved crossing and the old crossing translated) is therefore 3.7 pt from Word's
  centre (353.83, 164.83). Per probe, Word's boxes for the arrow leaving and the arrow entering the moved node, from
  (146.82, -0.04) unedited: 85 % (124.21, 16.70) and (109.57, 8.58); 90 % (131.84, 10.28) and (123.41, 6.57); 120 %
  (175.65, -13.35) and (180.66, -18.09); node 2 at 90 % (148.24, -18.32) and (145.40, -18.32), a mirror pair; four
  nodes at 90 % (118.37, 32.57) and (92.24, 6.44) from (124.91, -0.09); five nodes at 90 % (142.58, 34.22) and (107.88,
  6.09) from (139.27, -0.09). The two arrows of one node move by different amounts, and neither is linear in the
  node's move. What fixes the second point on the moved node isn't read (U44).
- **U39 (the swap to leftCircularArrow).** The hand scale itself is right (arrowWedge1 at 74 %: 377.60 x 279.42 in
  both); only the preset differs, on seven decks. Word's thresholds, custScaleY: three nodes, arrowWedge1 (head at
  24.5 degrees) swaps at 71, 72 and 73 %, not at 74; arrowWedge2 (144.5) at 55 and 60, not at 65; arrowWedge3 (264.5)
  at 50, not at 70 (round cr082-open); two nodes, arrowWedge1 (84.5) at 50, not at 70; four nodes, arrowWedge1 (354.5)
  at 70. So the threshold is not one height, nor a function of the arrow's sweep (the three-node arrows sweep alike
  and swap at 73.x, 60 to 65 and 50 to 70 %): it follows where the head sits, higher the nearer the head is to the
  horizontal axis (354.5 above 70; 24.5 at 73.x; 144.5 at 60 to 65; 84.5 and 264.5 below 70). The adjustments don't
  change at the swap. No formula is fitted (U45).
- **U40 (Vertical Box List's childText with custom text).** Four decks, 1.2 to 1.8 pt, unchanged. The 24-word text
  stays on one line at 8 pt (r03-04 is r03-02 to the EMU), so only 12 pt gave a second line: rows 82.59 for one line and
  90.66 for two, but the parents refitted (37 to 34 pt) between them, so the pair doesn't isolate a line height. What
  holds: the empty child row is exact in every deck (75.40, 73.42, 67.46); the row with text is Word's by 1.79 at 8 pt,
  1.44 at 12 pt one line, 1.25 at 12 pt two lines, and (round cr082-open2) within 1 pt at 18 and 24. A constant amount
  that shrinks with size, not a line-height factor (two lines are no further off than one). Taking the growth slack
  off custom text makes all of them worse by 0.04 em (tried in this step's first gate and withdrawn) (U46).
- **U41, the rest.** The grown custom row is 114.24 in Word and 116.08 in the engine (r04-02; the children 16 pt for
  14, the deck 2.6 pt off; r04-04 2.4). Without the growth slack it is 113.42, but the same change is wrong for
  Vertical Box List's children (U40), so the slack stays (U46).
- **U37, the rest: a nested composite grown past the frame.** quadrant1 at custScaleY 150 % reaches 20.50 above the
  circle (and the frame). Word centres the circle's content as above (10.25 down), and then the whole diagram is
  0.975 of itself about the frame's centre: quadrants 168.87 for 173.20, child1 192.66 x 124.80 at (71.50, 5.00) for
  197.60 x 128.00 at (65, 0) (r05-11); the same with four nodes and quadrant2 (turned 90 degrees) at custScaleY 150 %
  (r05-14: its overshoot again in its unturned box, upward, though as drawn it is wider, not taller). 0.975 is 400 /
  410.25, the frame over the frame plus half the overshoot: the numbers fit a second layout in a frame scaled so, centred
  (the circle 390, the scaled quadrant then 19.99 past it, centred 10 down: -5.00, 37.22 and 213.89, Word's to 0.01).
  The engine does the first step only (6.5 pt off). One geometry, vertical only; not ported (U43).

### 16.3 The survey's Radial Cycle

r06's three probes (a spoke at custScaleX 120 %, custRadScaleRad 110 % and custRadScaleInc 10 % together, alone and
beside two spokes scaled both ways) pass at HEAD, within 0.6 pt: a scale, a radial move and a turn on one spoke
compose as the engine composes them, and the arcs follow. The survey's s82-026cc773d1-01 is 1.2 pt off for another
reason, visible in its report row: Word's first spoke sits 1.23 pt above the frame's top (y -15,623 EMU), the engine's
at 0, and the two arcs touching it differ by the same; every other shape is within 0.05 pt. The engine holds a spoke
at the frame where Word lets this one pass it. Text Cycle's spokes at custRadScaleRad 110 % are held at y 0.00 by Word
too (r01-10 and -13), so the hold is real; what this deck has that the probes lack is a spoke hand-scaled wider and
moved by a hair (100.003 %) at the frame's edge. Not chased further (U47).

### 16.4 Gate, tests, list

The gate is the tenth step's twenty sets and open3, against the tenth step's reports and HEAD's open3 report: **26
decks better, none worse** by the list's measure or by distance. open3 15 to 27 of 52 (7 to 19 exact); open2 34 to 41 of 56 (Cycle
Matrix's four, Vertical Bullet List's three); gallery 140 to 141 (Cycle Matrix); the survey 103 to 108 (three Vertical
Bullet Lists, two Cycle Matrices); the other seventeen sets unchanged (gate/cmpall.txt). `SmartArtOpen3RoundTest` (three
tests on synthetic layouts shaped like Cycle Matrix's circle and children and Vertical Bullet List's column) fails
at 6502aa7a6 on all three; five mutants, each killed:

- P1 composite: rOff not read: run 3, killed by aChildPlacedByItsRightOrBottomMovesByItsOffset
- P2 composite: bOff not read: run 3, killed by aChildPlacedByItsRightOrBottomMovesByItsOffset
- P3 composite: rOff added beside an l too: run 3, killed by aChildPlacedByItsRightOrBottomMovesByItsOffset, aNestedCompositeCentresTheScaledContentOfAGroupAligningNothing
- P4 align: content of a free group at the root only: run 3, killed by aNestedCompositeCentresTheScaledContentOfAGroupAligningNothing
- P5 grow: a custom row grown again under its hand scale: run 3, killed by aHandScaleOnACustomRowScalesTheRowItsTextGrew

The module suite: 352 tests in 43 classes, no failures or errors, 5 skipped (349 before, and the three new); SmartArtFoTest and SmartArtHtmlTest 24.

The list, regenerated with open3 as a criterion set (W/op3/edits.tsv: 52 rows, 34 edited): **Cycle Matrix joins, in
the second tier** (laid out unedited: its unedited decks all pass, r05-11 and -14 don't). No other layout moves: 90 in
the first tier, 8 in the second (Text Cycle, Segmented Cycle, Vertical Box List and Vertical Bullet List stay there, on
U44, U45 and U46).

### 16.5 Open

- **U43** A nested composite grown past the frame by a hand-scaled part: the whole diagram laid out again at frame /
  (frame + half the overshoot)? One geometry measured (upward, 20.5 pt). Wanted: the overshoot downward, sideways (the
  frame wider than the content, so perhaps no shrink), two sizes of overshoot, and a second layout with a nested
  composite.
- **U44** (was U38) Text Cycle: the point where an arrow leaves or enters a node moved along its radius. Wanted: the
  arrows' adjustments at more radii with the node's box size varied (custScaleX/Y on the moved node), to see whether
  the extra slide along the edge scales with the box or the move.
- **U45** (was U39) The swap's threshold as a function of the head's angle. Wanted: one arrow walked to the percent at
  two, four, five, six and seven nodes (heads at 84.5, 354.5, 342.5, 330, 321 degrees), and custScaleX below 50 %
  (never seen to swap).
- **U46** (was U40 and U41's rest) The height Word gives custom text: 2.1 pt over the bare text at 8 pt, 1.9 at 12,
  0.6 at 60 against the engine's 0.04 em. Wanted: one shape, one line, custom at 8, 12, 18, 24, 36, 48, 60 pt, nothing
  else in the column refitting (a Vertical Bullet List of parents only), and the same in a second font.
- **U47** The survey's Radial Cycle spoke 1.23 pt past the frame: when the hold at the frame gives way. Wanted: a
  spoke at custScaleX 130 % with custRadScaleRad 100 % and 101 % on a diagram whose top spoke touches the frame.

## 17. Twelfth step: Word's round cr082-open4 (the eleventh step's open questions)

Begun 2026-11-26 on Jason's word ("round on U43–U47"), in a Claude Fable subagent's worktree (the round's design and
builder, then the reading, port, tests, mutants, gate and this draft; the Opus session ran the round and does the
light check, docs and commit). The round is `build_phase8_open4_probes.py`: 6 jobs, 88 diagrams, purpose-built
content, round figures and whole percents, every diagram with no cache and its unedited pair first. Word opened all of
them silently, repaired nothing, cached all 88, kept all 102 cust* attributes and all 545 presentation points as
written (the generated arrows' numbering is Word's now). The runs in Arial kept face, custT and size. Nothing is
clamped in the drawing: arrowWedge1 at custScaleX 20 % is 75.52 wide (0.2 x 377.60), the node at custRadScaleRad 70 %
at 0.7 of the radius. HEAD (73116c4fc) passed 57 of 88 by the list's measure (46 exact).

### 17.1 Rules ported

- **U43, settled for the cases measured: a part carried past the frame lays the diagram out again, smaller**
  (`AlgComposite.carriedPastFrame`, `SmartArtLayout.layout`). §16.2's reading holds at a second size and in a second
  composite, and its trigger is now seen. Cycle Matrix's circle centres its scaled quadrant together with its
  placeholder (§16.1), which carries the placeholder, a part that is not hand-scaled, past the frame by half the
  overshoot; Word then lays the whole diagram out again in a frame of frame / (frame + that), centred, and lets the
  second layout stand though it passes the frame again. quadrant1 at custScaleY 200 % (63.80 above the circle): the
  diagram 400 / 431.90 = 0.92614 of itself, the quadrants 160.41, child1 183.01 x 118.55 at (84.20, 14.77), quadrant1's
  top at -14.77, each to 0.01 pt of the two-layout arithmetic (s01-02). Downward the same: quadrant3 at 150 and 200 %,
  Word's factor 0.97546 and 0.92656 for the 0.97501 and 0.92614 upward, 0.08 pt on a quadrant (s01-03, -04; the
  difference isn't explained and is inside the measure). In the children composite: child1 at custScaleY 150 % reaches
  32 above, the placeholder 16 past the bottom, the diagram 400 / 416 (190.00 x 184.62 at 75.00, -7.69; s01-07).
  **Where nothing is carried past the frame nothing shrinks**: the same quadrant edits in a 400 x 400 frame, whose circle
  is 307.69 (quadrant1 at custScaleY 150 %: everything 7.89 down, sizes as they were, s01-11; custScaleX 150 and 200 %,
  s01-09, -10), and sideways in the 650 pt frame at 200 % (63.80 past the circle, 31.90 of centring, the frame not
  reached: s01-05, -06, exact at HEAD). **And a hand-scaled part alone past the frame shrinks nothing**: Phased Process
  below, as Basic Matrix's quadrants before. **Only under a root that keeps an aspect** (an `ar` parameter, as
  Cycle Matrix's 1.3): Titled Matrix's matrix carries its unscaled tiles 10 pt past the frame's top when tile4 is at
  custScaleY 120 %, and they stay their size (round cr082-open, op04-03; the first gate with no such guard broke it by
  7.9 pt). Titled Matrix's root keeps no aspect and what it carries is drawn tiles, where Cycle Matrix carries a
  placeholder: the guard takes the first difference, and which of the two decides isn't measured (U48). Vertical
  only: no probe carried an unscaled part past the frame's side (U48). Not where the diagram has connectors (none measured; the second layout moves
  boxes, not routed paths).
- **U43, the second layout: the root counts a nested composite by its box and its content as it will stand**
  (`AlgComposite.align`, `contentBounds` arranged). Phased Process's middleComposite doesn't centre its own content;
  its circ1 at custScaleY 150 % takes 15.70..346.13 where the diagram's content was 28.83..371.18, and Word centres
  15.70..371.18: everything 6.56 down (s02-03); at 200 % everything 19.09 down, the circle -20.28..420.29, past the
  frame at both ends, nothing shrunk (s02-04); at custScaleX 150 % 0.60 left (s02-02). The engine counted the composite
  by its box and moved nothing (6.6 and 19.1 pt off). The composite is counted as it will stand once it has aligned its
  own children (Cycle Matrix's circle and children composites, already centred about their boxes, add as much on both
  sides and the root moves nothing: the first gate without this was 12.35 pt worse on r05-12, -13 and q06-04). The
  leftComposite's childText1_1 at 150 % either way moves nothing else (s02-05, -06, exact at HEAD: inside the content).

### 17.2 Measured, not ported

- **U44 (Text Cycle's arrows beside a moved node).** Eleven decks, 1.5 to 22.4 pt, unchanged. New facts. (1) A box
  edit with no move leaves every arrow on the ring: only the angle at the scaled node's edge changes (adj4 0.87 to
  15.82 degrees leaving a node 226.14 tall, adj3 49.39 unchanged at the next node; s03-12 to -14), and the diagram
  re-centres on the grown content (4.13 down at custScaleY 150 %, 18.84 left at custScaleX 150 %). The engine passes two
  of the three; at custScaleY 150 % it is 14.8 pt off (s03-13), a miss of its own. (2) With the move, the arrow leaving
  the moved node by its bottom edge is the same circle and the same adjustments whatever the node's width (custScaleX
  150 %, custRadScaleRad 120 %: the box of round cr082-open3's 120 % probe moved by the re-centring alone, adj3 61.85
  and adj4 0.35 to the EMU; s03-06), while the arrow entering it by the widened side differs (164.08, -19.74 for
  161.82, -18.09). So the point on the moved node is a point of its box's edge, not of its centre or the node's move:
  the edge the arrow meets decides. (3) The radii walked: the first arrow's box from (146.82, -0.04) at 70 % (101.25,
  43.01), 105 % (154.15, -4.17), 115 % (168.55, -10.76), 140 % (203.74, -19.78); the last arrow's (59.73, 4.83),
  (156.68, -4.15), (173.47, -13.26), (203.64, -38.51). Neither is linear in the move. The rule for the second point isn't found (U49).
- **U45 (the swap to leftCircularArrow).** Fourteen decks differ in the preset alone. custScaleX never swaps (40, 30,
  20 %: circularArrow, the box scaled; exact at HEAD). The first arrow's custScaleY threshold by node count, with
  §16.2's: two nodes (head at 84.5 degrees) swaps at 66, not at 70; three (24.5) at 73, not 74; four (354.5) at 70, not
  75; five (336.5), six (324.5) and seven (316.0) at 74, not 80. The three-node arrowWedge2 (144.5) 60 / 65 and
  arrowWedge3 (264.5) 50 / 70 as before. Every first arrow starts at 270 degrees, so the start doesn't set it; the
  thresholds of the first arrows at three to seven nodes are compatible with a slow rise from 73.x, and two nodes sits
  apart, lower. Still no formula; the 1 % follow-up is listed under U50.
- **U46 (the height Word gives custom text).** Not answered: the probe didn't isolate it. With one parent (custom,
  20 pt) and one child, the child's row is 84.76 and the parent's 95.81 whatever the child's custom size, 8 to 60 pt,
  in the theme's face or Arial, and as with the child not custom at all (fitted at 51): a custom child's row doesn't
  follow its text here, it keeps the row the unedited fit gave. That confirms §15's rule (custom text takes no part in
  the search; the engine is exact on all 15) and says the rows that did grow in §16 (Vertical Bullet List's parents at
  60 pt, Vertical Box List's children) grew because the text no longer fitted the row, not because the row hugs the
  text. The height law needs rows the text overflows (U51).
- **U47 (the survey's Radial Cycle spoke past the frame).** The hold at the frame stands in every combination probed:
  the top spoke (0.17 from the frame's top) at custScaleX 130 % stays at 0.17, alone and with custRadScaleRad 100 %;
  with 101 % it is at 0.00, as at 101 and 105 % alone (s06-02 to -06). A scale along the radius does pass the frame:
  custScaleY 130 % puts the spoke at -7.78 and everything else 7.95 down, the content re-centred (s06-07). All seven
  pass at HEAD (0.23 pt). So neither a wider spoke nor a stated radius nor a 1 % move lets a spoke past the frame; what
  the survey's deck has beyond these is its turn (custRadScaleInc, negative) and two other spokes scaled along y,
  either of which re-centres the content after the hold (U52).

### 17.3 Gate, tests, list

The gate is the eleventh step's twenty-one sets and open4, against the eleventh step's reports and HEAD's open4
report: **10 decks better, none worse** by the list's measure or by distance. open4 57 to 63 of 88 (46 to 51 exact);
open3 27 to 29 of 52 (r05-11 and -14, exact); a survey Cycle Matrix from within 1 pt to exact; the other nineteen sets
unchanged (gate/cmpall.txt). `SmartArtOpen4RoundTest` (three tests on synthetic layouts: a root with a band and a nested composite, with and
without a placeholder) fails at 73116c4fc on all three; eight mutants, each killed:

- P1 align: a nested composite by its box alone at the root: run 3, killed by aCompositeCentringItsOwnContentCountsAsItWillStand, theRootCountsANestedCompositesScaledPartPastItsBox
- P2 align: its content counted before its own centring: run 3, killed by aCompositeCentringItsOwnContentCountsAsItWillStand, aPartCarriedPastTheFrameLaysTheDiagramOutAgainSmaller
- P3 align: its content alone, without its box: run 3, killed by theRootCountsANestedCompositesScaledPartPastItsBox
- P4 layout: nothing laid out again: run 3, killed by aPartCarriedPastTheFrameLaysTheDiagramOutAgainSmaller
- P5 layout: smaller by the whole overshoot: run 3, killed by aPartCarriedPastTheFrameLaysTheDiagramOutAgainSmaller
- P6 layout: the second layout not centred: run 3, killed by aPartCarriedPastTheFrameLaysTheDiagramOutAgainSmaller
- P7 align: a part past the frame's bottom not seen: run 3, killed by aPartCarriedPastTheFrameLaysTheDiagramOutAgainSmaller
- P8 align: under a root keeping no aspect too: run 3, killed by aPartCarriedPastTheFrameLaysTheDiagramOutAgainSmaller

The module suite: 355 tests in 44 classes, no failures or errors, 5 skipped (352 before, and the three new); SmartArtFoTest and SmartArtHtmlTest 24.

The list, regenerated with open4 as a criterion set (W/op4/edits.tsv: 88 rows, 77 with edits or custom text):
**Cycle Matrix moves from the second tier to the first**, every edited probe of it passing now. Phased Process stays in
the first tier: its two edited misses at HEAD (s02-03, -04) pass with 17.1's second rule; had they stood, the list's
rule would have laid it out unedited only. No other layout moves: 91 in the first tier, 7 in the second (Text Cycle
on U49, Segmented Cycle on U50, Vertical Box List and Vertical Bullet List on U51 among them).

### 17.4 Open

- **U48** The second layout's trigger and its sideways case. The trigger: the root's `ar`, or a placeholder (not a
  drawn shape) carried past the frame? Wanted: Cycle Matrix's layout with the root's `ar` removed (a custom layout
  definition, as phase 4's probes built) and the same quadrant1 edit. Sideways: a part that isn't hand-scaled carried past the frame's left or right. Wanted:
  Cycle Matrix in a frame as wide as its circle is (400 x 400 has the circle 307.69; a frame 300 wide and 400 tall
  makes the circle the frame's width) with quadrant1 at custScaleX 150 and 200 %; and the downward factor's 0.0005
  (quadrant3 at 150, 175, 200 %).
- **U49** (was U44) Text Cycle: the point on a moved node's edge where an arrow leaves or enters. Known: a point of
  the box's edge (17.2), the far end fixed, the ring's radius kept. Wanted: the moved node small enough that both
  arrows meet the same edge (custScaleX and custScaleY 40 %), and custRadScaleRad at 110, 120, 130 % with the node at
  custScaleY 150 % (the leaving arrow's edge moved), to read the point's position along the edge against the edge's
  place.
- **U50** (was U45) The swap's threshold to the percent. Probes, all arrowWedge1 custScaleY unless said: two nodes
  67, 68, 69 %; four nodes 71, 72, 73, 74 %; five nodes 75, 76, 77, 78, 79 %; six nodes 75, 76, 77, 78, 79 %; seven
  nodes 75, 76, 77, 78, 79 %; three nodes arrowWedge2 61, 62, 63, 64 %; three nodes arrowWedge3 55, 60, 65 % (then to
  the percent in a later round). 28 probes and six unedited pairs.
- **U51** (was U46) The height of custom text in a row it overflows. Wanted: a Vertical Bullet List of three parents
  and no children, all three custom at one size a probe: 48, 54, 60, 66, 72, 84, 96 pt (r04-02 at 60 pt gave 114.24
  where the unedited row is about 81), in the theme's face and in Arial; and Vertical Box List's children custom at 8,
  10, 12, 14, 16, 18 pt with the parents custom too (so that nothing refits).
- **U52** (was U47) The survey's Radial Cycle spoke 1.23 pt past the frame. Wanted: the top spoke at custScaleX 130 %
  with custRadScaleInc -2 % and with +2 %; the top spoke unedited and a lower spoke at custScaleY 110 and 130 %; both
  together.

## 18. Thirteenth step: Word's round cr082-open5 (the twelfth step's open questions)

Begun 2026-11-26 on Jason's word ("a round on U48–U52"), in a Claude Fable subagent's worktree (the round's design
and builder, then the reading, port, tests, mutants, gate and this draft; the Opus session ran the round and does the
light check, docs and commit). The round is `build_phase8_open5_probes.py`: 6 jobs, 80 diagrams, purpose-built
content, round figures and whole percents, every diagram with no cache and its unedited pair first. Word opened all of
them silently, repaired nothing, cached all 80, kept all 112 cust* attributes and all 474 presentation points. Two
constructs were new: **variant layout definitions** (the gallery's layout with its root's algorithm element changed,
under a uniqueId of ours: Word read the file's definition, rewrote loTypeId to it and kept the part byte for byte), and
custom text at 72, 84 and 96 pt (kept). HEAD (9cef1bbdf) passed 44 of 80 by the list's measure (32 exact); the port
passes **60 of 80** (34 exact), and 55 decks across the gate.

### 18.1 Rules ported

- **U49, settled: a ring's curved connector meets each item where the item's own ring crosses its box**
  (`AlgConnector.curved`, the radial ends). The item's own ring is the circle about the ring's centre through the
  item's centre as it now stands; where it leaves (or enters) the item's box as it now stands is the connector's end.
  With both items on the ring that is the ring's crossing, as before. An item moved along its radius has a ring of
  its own, so its end is no longer the old crossing carried along (the tenth step's reading, 1.5 to 22 pt off), and
  the arc is the circle of the stated diameter through the two ends. Checked outside the engine first, against every
  Text Cycle arrow beside a moved node in three rounds: custRadScaleRad 70, 85, 90, 105, 110, 115, 120, 130 %, the
  node's box as laid out, at custScaleX 150 %, at custScaleY 150 %, and at 70 and 40 % both ways: 17 probes, 34
  arrows, each box to 0.01 pt (r01-02 to -06, s03-02 to -11, t03-02 to -08). It explains §17.2's facts: the far end
  doesn't move (that node's ring is the ring), a wider box changes only the arrow that meets the widened side, and a
  box scaled with no move changes only the angle its arrows meet it at.
- **U49: the ring's spacers bound its drawing** (`AlgCycle.withSpacers`). After an item's hand scale the drawing keeps
  the centre its bounds had (§13); the bounds are the items, the ring's circle where connectors draw along it, and now
  the spacers the layout places on the ring and draws as nothing (Text Cycle's dummy between two nodes: 63.32 squares,
  the top one's top 0.15 from the frame's, the right one's right at 483.39). The top-right node at custScaleY 150 %
  reaches 8.09 above the frame and everything moves 4.12 down, half of 8.09 + 0.15, where the engine, bounding by the
  circle 31.81 from the top, moved it 18.85 (s03-13, 14.8 pt off, and t03-04 to -06). The same node at 40 % both ways
  leaves the right dummy the drawing's right edge: everything 21.86 right (t03-02, -03). Two candidates were tried and
  dropped on the way: the connectors' cached boxes (right for the top, 9.9 pt wrong sideways) and their stems' outer
  edge (the reverse).
- **U49 and U52: the frame holds a radial move, never pulls an item back in** (`AlgCycle.handEdits`). An item already
  past the frame's edge (hand-scaled out of it) and moved further out stays where it is along that axis: the node at
  custScaleY 150 %, its top at -3.97, at custRadScaleRad 110, 120 and 130 % moves along x (389.02, 401.70, 414.37) and
  keeps its top; moved inwards (90 %) it comes back freely (3.34). The engine clamped it to the frame (0.00). This is
  §13's rule for a composite's moved child, on a ring. **It is what the survey's Radial Cycle s82-026cc773d1-01 was**:
  its top spoke, scaled, stands 1.23 pt above the frame and its custRadScaleRad of a hair over 100 % asked for more;
  the engine pulled it back to 0. That deck now passes (0.09 pt), which closes U47 / U52. The probes of t06 all passed
  at HEAD because none had the spoke past the frame before its move: a turn of 2 % either way leaves the top spoke at
  0.19; a lower spoke at custScaleY 110 or 130 % grows about its centre and nothing else moves; the three together in
  the shape of the survey's edits the same.
- **U48, settled: the second layout's trigger** (`AlgComposite.movedPastFrame`, replacing the twelfth step's guard on
  the root's ar). The two candidates were crossed with variant layouts. Titled Matrix under a root given an ar
  (1.625, the frame's): tile4 at custScaleY 120 and 150 % carries the tiles 10 and 25 pt past the frame's top and
  nothing shrinks, exactly as under the gallery's root (t02-02, -04, -05): **not the root's ar**. Cycle Matrix under a
  root with its ar removed: quadrant1 at custScaleY 200 % is laid out again (t01-05): the nested composite decides,
  and what Cycle Matrix's circle and children have that Titled Matrix's matrix lacks is an ar of their own. The same
  variant gave the trigger's second half. Its circle is 320 of the 400 pt (below): quadrant1 at 150 % reaches 16.40
  past the circle and stays 23.60 inside the frame, and Word centres it 8.20 down and lays nothing out again (t01-04);
  at 200 % it reaches 11.04 past the frame, the content moves 25.52, and the diagram is 0.9396 of itself, 400 / 425.7,
  though after the centring nothing stands past the frame at all (t01-05). So: **a nested composite that keeps an
  aspect, whose hand-scaled content reached past the frame's top or bottom before the composite centred it, lays the
  diagram out again in a frame of frame / (frame + the distance it moved the content)**. In the gallery's Cycle Matrix
  the circle is the frame's height, so "past the circle" and "past the frame", and "the move" and "carried past",
  coincided; every earlier probe is unchanged. The downward factor at a third size: quadrant3 at 175 %, 0.9504 for
  the rule's 0.9500 (t01-02, within the measure). **Sideways never**: quadrant1 at custScaleX 150 and 200 % in a 300 x 400 frame,
  the circle the frame's width less the children's share, 2.2 pt past the frame's left at 200 %: the content centred,
  every size kept (t01-07, -08; exact at HEAD).
- **U51, in part: custom rows that overflow with the font size at its floor shrink to the frame**
  (`AlgLinear.shrunkAlong`). Three parents custom at 72, 84 or 96 pt (theme face or Arial), or 48-word parents at 24
  or 36 pt, need more than the frame: Word's rows are 132.49 to 132.95 whatever the size, 0.81 to 1.10 pt apart, the
  column the frame's height. The spacers give the mechanism away: they are 0.08 of the font size in mm, 14.74 pt at the
  65 pt the search starts from (and at 60 pt custom, which fits: rows 113.78, 14.73 apart) and 1.13 at the rule's floor
  of 5: the search took the size to its floor, and then everything along the flow was shrunk by the frame over the
  total. The engine left the rows as they grew (139 to 350 pt, a deck up to 567 pt off). Now, only where
  every text in the run is custom and the size is at its floor already (above it the search still lowers the size
  first: the first gate without that condition broke four decks whose rows fit at a lower size), the run's sizes
  shrink on the bisection's grid: 132.49 at 72 pt for Word's 132.49, 132.76 at 96 for 132.61, 133.02 at 36 pt long for
  132.95 (t05-05 to -07, -11 to -13, -16, -17, all within 0.3 pt).

### 18.2 Measured, not ported

- **U50 (the swap to leftCircularArrow), to the percent.** custScaleY at which the arrow is still swapped / first
  not: arrowWedge1 at two nodes (head at 84.5 degrees) 69 / 70; three (24.5) 73 / 74; four (354.5) 74 / 75; five
  (336.5) 74 / 75; six (324.5) 75 / 76; seven (316.0) 74 / 75; three nodes' arrowWedge2 (144.5) 63 / 64; arrowWedge3
  (264.5) 65 / 70 (55, 60 and 65 all swapped). So the first arrows from three nodes up swap within two percent of each
  other (73.x to 75.x, six nodes highest, not monotone in the count or the head's angle); two nodes, whose arrow is a
  semicircle, and the other two arrows of three sit lower (69.x, 63.x, 65 to 70), and those two have the first
  arrow's sweep. No function of the head's angle, the start's angle or the sweep fits all eight; the preset's own
  guides weren't worked through. Fourteen decks differ by the preset alone. Not ported: a table of eight thresholds
  is not a rule (U54).
- **U51, the rest: the height itself.** One point each where the rows grow and fit: 60 pt in the theme's face 113.78
  (the engine 116.08, 2.3 over; r04-02's 114.24 with children) and in Arial 110.78 (the engine 111.37, 0.6 over). So
  the engine's measure of Arial (Arimo here) is right and its measure of the theme's display face at 60 pt is 1.7 pt
  taller than Word's for one line: the face's line height, not a slack law. At 36 and 48 pt the rows are the unedited
  95.81 (the text fits them). The 48-word rows: fitted (no custom text) 123.63 at 22 pt for the engine's 122.92, and
  custom at 18 pt 101.80 for 100.57: about 0.2 pt a line the other way, several lines deep (t05-14, -15: 1.1 and 1.8
  pt). **t05-14 is an unedited deck that misses** (below).
- **U48's variant with no root ar, unedited (t01-03, 64.7 pt off).** Not Cycle Matrix, and no gallery layout, but it
  shows a rule the engine lacks: with no ar the root is the whole 650 x 400, the children composite (h = 0.77 w) wants
  650 x 500.5, and Word lays the whole diagram out 0.8 of that: the circle 320 (quadrants 138.56), child1 197.80 x
  128.13 at (64.74, -0.20), the children composite 0.2 pt past the frame both ends (0.8, where 400 / 500.5 is 0.7992:
  a grid). The engine leaves the children composite its 500.5 (child1 at -50) and the circle 400. t01-04 and -05 are
  off by the same and can't be read closer than 18.1 does (U53).

### 18.3 Gate, tests, list

The gate is the twelfth step's twenty-two sets and open5, against the twelfth step's reports and HEAD's open5 report:
**55 decks better, none worse** by the list's measure or by distance. open5 44 to 60 of 80; open4 63 to 74 of 88 and
open3 29 to 39 of 52 (Text Cycle's arrows); open2 41 to 50 of 56; open 80 to 84 of 92; edit 147 to 148 of 151; the
survey 108 to 109 of 158 (its Radial Cycle); the other sixteen sets unchanged (gate/cmpall.txt). Tests:
`SmartArtOpen5RoundTest` (three, on synthetic layouts shaped like Text Cycle's and Vertical Bullet List's) and
`SmartArtOpen4RoundTest`'s second-layout test rewritten to the trigger as measured (the nested composite's ar; inside
the frame; past it before the centring; under either root); those four fail at 9cef1bbdf. Nine mutants, each killed:

- P1 second layout: whatever the nested composite keeps: run 6, killed by aCompositeCentringItsOwnContentCountsAsItWillStand, aPartCarriedPastTheFrameLaysTheDiagramOutAgainSmaller
- P2 second layout: content inside the frame too: run 6, killed by aPartCarriedPastTheFrameLaysTheDiagramOutAgainSmaller
- P3 second layout: past the top not seen: run 6, killed by aPartCarriedPastTheFrameLaysTheDiagramOutAgainSmaller
- P4 arrow ends: on the ring whatever the item's radius: run 6, killed by anArrowMeetsAMovedNodeWhereItsOwnRingCrossesItsBox, theArrowsBoxesBoundTheDrawingAndTheFrameNeverPullsAnItemBackIn
- P5 arrow ends: the entering end on the ring: run 6, killed by anArrowMeetsAMovedNodeWhereItsOwnRingCrossesItsBox, theArrowsBoxesBoundTheDrawingAndTheFrameNeverPullsAnItemBackIn
- P6 ring bounds: spacers not counted: run 6, killed by theArrowsBoxesBoundTheDrawingAndTheFrameNeverPullsAnItemBackIn
- P7 radial move: the frame pulls an item back in: run 6, killed by theArrowsBoxesBoundTheDrawingAndTheFrameNeverPullsAnItemBackIn
- P8 custom rows: left to overflow: run 6, killed by customRowsThatOverflowWithTheSizeAtItsFloorShrinkToTheFrame
- P9 custom rows: shrunk above the floor too: run 6, killed by customRowsThatOverflowWithTheSizeAtItsFloorShrinkToTheFrame

The module suite: 358 tests in 45 classes, no failures or errors, 5 skipped (355 before, and the three new); SmartArtFoTest and SmartArtHtmlTest 24.

The list, regenerated with open5 as a criterion set (W/op5/edits.tsv: 80 rows, 65 with edits or custom text). The
variant-layout decks carry our uniqueIds, so the script counts them as layouts of their own: none is listed (0
urn:docx4j.org lines) and their misses (t01-03 to -05) don't count against Cycle Matrix, rightly, since the miss is
the variant's own unedited layout (U53); the Titled Matrix variants pass.
- **Text Cycle moves from the second tier to the first**: every edited probe of it in five rounds passes now.
- **Vertical Bullet List leaves the list**, from the second tier, by the script's rule: t05-14, an unedited deck (three
  48-word parents, nothing custom), is 1.1 pt off, at HEAD as after the port (the row 122.92 for Word's 123.63). It is
  the first unedited Vertical Bullet List with rows several lines deep that any round has held; the layout's other
  unedited decks in the gate pass. This is the round exposing an old difference, not the port making one, and the alternative
  (keep it in the second tier, t05-14 recorded as U55) is written beside the strict list as
  allowed-layouts-alt.txt. Committed strict first (fab18926d), the script's rule as in the sixth step; then **Jason
  kept it** (2026-11-26: "keep it in the second tier so unedited diagrams on it are still laid out"): Vertical Bullet
  List stays in the second tier, laid out unedited, t05-14's 1.1 pt an accepted exception under U55 (allowed_layouts.py's
  ACCEPTED, so a regenerated list keeps it).
- No other layout moves: 92 in the first tier, 6 in the second (Basic Process, Vertical Process, Basic Cycle,
  Segmented Cycle, Vertical Box List, Vertical Bullet List).

### 18.4 Open

- **U53** A root composite's content taller than the frame, unedited: the whole diagram laid out smaller (Cycle Matrix
  under a root with no ar: 0.8). Only a variant layout shows it; wanted before porting: a gallery layout that does, if
  any (a survey of root composites whose children's constraints exceed the frame), and the factor's grid (the variant
  in frames 650 x 300, 650 x 350, 650 x 450).
- **U54** (was U50) The swap's rule. The eight thresholds are measured; wanted is a derivation, not more probes: work
  the circularArrow preset's guides for a box flattened to the threshold and see what changes sign there (the
  arrowhead's fit, maxAng), then check it against 18.2's eight.
- **U55** (was U51) Text several lines deep in a row that grows: Word's row about 0.2 pt a line taller than the
  engine's (fitted at 22 pt, custom at 18 pt), and the theme's display face at 60 pt 1.7 pt shorter for one line.
  Wanted: one parent, fitted, with text of 1, 2, 3, 4, 5 and 6 lines (word counts chosen to wrap so) in the theme's
  face and in Arial; the same custom at 60 pt for one and two lines.
- **U56** The second layout sideways under a composite keeping an aspect is settled as never (18.1) for content past
  the frame's side; not measured: content past both the top and a side at once.
