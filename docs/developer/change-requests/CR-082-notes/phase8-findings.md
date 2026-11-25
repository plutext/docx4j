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
| U1 | An equ font reference at a factor whose target fits only smaller (7.5) | the reference comes down to the largest size whose share the target fits | symmetry with the measured direction | Bullet Timeline with a long description in L2, in a Word round |
| U2 | A fill-idiom child of its own size (a literal of its own, grown text) (7.1) | centred in the composite; was at its origin | the idiom's reading | a layout with such a child, Word's cache |
| U3 | A secFontSz-sized node whose primFontSz is a factor other than 1 of it (7.6) | the primFontSz rule's floor taken as stated | the one case at fact 1 | none in the gallery; a probe layout |
| U4 | pyraAcctPos bef (7.2) | no slopes, turns or step text box (as before) | not in the gallery | Basic Pyramid with dir rev |
| U5 | Every rule of 7.1 to 7.6 | PowerPoint's caches (the gallery) taken as Word's | phase 4's finding that the two agree where both are measured | the same diagrams in a Word round (7.7's pyramids are Word's) |
