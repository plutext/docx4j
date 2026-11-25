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
