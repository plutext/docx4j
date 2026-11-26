# CR-090 phase 1: Basic Radial (and the two radials beside it)

Begun 2026-11-26 on Jason's word ("start phase 1 (Basic Radial)"), in a Claude Fable subagent's worktree at 7fcfde6c7.
**Nothing was ported before the round of section 4** (sections 1 to 4 are that first reading; section 5 is the round and what it let be ported): the uniform 1.6 pt is not one size rule that the gallery and the rad, mv and st3
rounds can settle. It is the residue CR-082 phase 4 already chased through three Word rounds (phase4-findings.md
§13.13 to §13.15) and left open; this phase re-read it with every Basic Radial in the gate, confirms that reading,
and designs the round that could settle it with a lever those rounds didn't have. The engine is unchanged, so the
gate and the list are HEAD's (W/op5-analysis/gate; 92 + 6).

## 1. What the 1.6 pt is

Basic Radial's hub is the cycle's width, every spoke `equ` to it, `sp` and `sibSp` 0.3 of a spoke. The engine fits
that to the frame by one scale and puts the item size on the bisection grid (k / 4096 of the width, k the floor of
the exact fit). Word's item size, over the 26 unedited Basic Radials in the gate (hub in pt, against the exact fit):

| spokes, frame | Word | exact fit | Word / exact | the gate |
|---|---|---|---|---|
| 3, 650 x 400 (the gallery, c1, m4, r1-01, r4-01: every set's base probe) | 134.464 | 135.593 | 0.99167 | off 1.6 |
| 5, 650 x 400 | 118.246 | 119.342 | 0.99082 | off 1.7 |
| 3, 400 x 400; 3, 400 x 650; 3, 432 x 411 | 121.892; 131.643 | 123.014; 132.855 | 0.99088 | off 1.5 to 1.6 |
| 4, 175 x 132; 5, 506 x 244 (survey) | 36.362; 72.107 | 36.667; 72.724 | 0.99168; 0.99152 | within 1 pt (small) |
| 2, 4, 6, 650 x 400 | 110.925 | 111.111 | 0.99833 | within 1 pt |
| 7; 8, 650 x 400 | 103.784; 90.771 | 103.955; 90.970 | 0.99836; 0.99782 | within 1 pt |
| 3, 300 x 200; 3, 900 x 300 | 67.676; 101.514 | 67.797; 101.695 | 0.99822 | within 1 pt |
| 4, 432 x 411; 8, 432 x 432 | 113.906; 98.086 | 114.061; 98.247 | 0.99864; 0.99836 | within 1 pt |

Two clusters: about 0.9983 of the exact fit (the grid value or one step below it: 699 / 4096 of 650 for the exact
700.17, 654 for 655.08, 572 for 573.25, 231 / 1024 of 300 for 231.41), and about 0.9915, which is the grid value times
127/128 (650 x 854 / 4096 x 127 / 128 = 134.4636). The same three spokes are in the first cluster at 300 x 200 and 900
x 300 (one shape at two sizes: the same dyadic value) and in the second at 650 x 400, so it is neither the spoke count
nor the proportion alone. **The sets are uniform only because every round's base probe is three spokes at 650 x 400,
which is a 127/128 case**; the hand-edited probes inherit it (22 of the rad set's 33, mv's four, st3's eleven are that
one layout with an edit on top, and are otherwise right: their misses are 1.39 to 1.82 pt whatever the edit).

That is §13.13 to §13.15's finding. In short: Word's item size is the grid value or one step below (stage one), and
then, where stage one's layout doesn't fit the frame by a margin of about 0.1 to 0.3 pt, everything is multiplied by
127/128 (stage two). Stage one's radius is not 1.3 of the item size: it carries an excess of 0.002 to 0.26 pt that
scales with the frame and jumps between frames 0.5 pt apart, and it is that excess which decides whether stage one
fits. Three rounds (cr082-radial, -radial2 with 34 frames, -radial3 with 21 frames 0.5 pt apart) found no predictor:
not the exact fit's offset above the grid, not k mod 2, 4 or 8, not pixels, twips or a dyadic grid, not the text.

What this phase added, from the gate's own data and without a round:
- a bisection on the scale with a coarser stop (1/64 to 1/256) or with a margin on the fit (0 to 5 pt, or 0.05 to 0.8
  %) reproduces neither cluster (the best of 85 variants leaves 0.48 pt on eleven probes and is exact on none);
- Word's scale in binary against the exact fit's: the first cluster is a truncation of the exact fit (at 10 to 12
  bits), the second is not a truncation at any length, so the second is a second step, as §13.14 has it;
- each selector that can be written from the frame, the count or the model's own slack misplaces probes that pass
  today: by odd counts, 3 spokes at 300 x 200 and 900 x 300 are odd and on the grid and 4 at 175 x 132 is even and
  127/128; by the model's slack, the gallery's 0.21 pt is shrunk and 8 spokes' 0.17 pt is not (one step down
  instead).

So no rule is ported: any selector that can be written today is a guess that moves misses around (U1).

## 2. Diverging Radial (radial5, 15.9 pt) and Converging Radial (radial4, 125.8 pt)

Neither shares the cause; both are larger and structural.

- **Diverging Radial.** The layout states the spokes at 1.25 of the hub (`w ... op="equ" fact="1.25"`) and then six
  rules on the spokes' w, fact 1, 0.9, 0.8, 0.7, 0.6, 0.5. Word's gallery diagram has hub and spokes the same size
  (128.86 pt each), and so has the survey's one unedited instance (s82-35bc5da9e6-01, 58.24 each): the first rule's
  state, not the constraint's. The engine lays the spokes out at 1.25 (141.24 for a hub of 112.99) and walks no rule
  on a cycle, so everything is 16 pt off. Whether Word takes the first rule always or only where the text doesn't fit
  at the stated size can't be read from two diagrams whose text doesn't fit; porting "always" would be a guess for
  the diagrams whose text does fit (U2). The arrows (parTrans, 0.4 of the hub: 27.4 x 43.8 in Word) follow the hub's
  size and come right with it.
- **Converging Radial.** Word: hub 175.50, spokes 166.72 x 133.37 (0.95 of the hub, the stated factor), arrows 148.67
  x 49.96 (h 0.285 of the hub, stated; the length is the gap between spoke and hub). The engine: hub 191.70, spokes
  182.11 x 145.69, arrows 22.8 to 59 pt long: its ring is far too tight (sp is 0.23 of the hub, but Word's spokes
  stand 148.7 pt off the hub), so the fit is 9 % too large and every arrow short. The fan (stAng -55, spanAng 110 for
  three spokes) is right in kind. What sets Word's radius isn't in the constraints as the engine reads them: a rule on
  the hub's w (fact 0.27) and on the spokes' (0.7) may be walked here too, or the connector's own length may be a
  minimum. One gallery instance and two edited survey decks don't separate these (U3).

## 3. Gate, tests, list (the first pass, before the round; superseded by §5.4)

No engine change: final.diff is empty, the gate is W/op5-analysis/gate as it stands (copied to gate/), the eleven rad
probes that pass still pass, no test is added, and the list is unchanged (92 + 6, Vertical Bullet List kept by the
ACCEPTED entry; allowed-layouts-new.txt is the current list and its diff is empty).

## 4. The round this needs (designed in the first pass; run as cr090-radial, §5)

CR-090 D4 allows a round. The lever CR-082's three radial rounds lacked is the variant layout definition: round
cr082-open5 showed Word reads a layout part of ours under a uniqueId of ours, whole. So the parts of Basic Radial's
layout can be taken out one at a time and the same frames run again; where the staircase of outcomes changes, the
part that carries the radius excess is found. Round `cr090-radial`, about 95 diagrams, purpose-built, no cache:

- **a1, the control (6)**: stock Basic Radial, 4 spokes, 650 x H for H = 380, 382, 384, 386, 388, 390 (outcomes known
  from §13.15: they check the round against the old one).
- **a2, no connectors (21)**: the layout with the parTrans forEach (the spoke line and its connTx) removed, 4 spokes,
  650 x 380 to 390 in 0.5 pt steps. If the radius is then exactly 1.3 of the item and no probe is 127/128 or one
  step down, the excess is the connectors'.
- **a3, connectors with no text node (21)**: the conn kept, its connTx child removed, the same 21 frames. Separates
  the line from its label (the label's w and h are 0.05 of connDist with rules of their own; an iteration there is
  the leading suspect since §13.15).
- **a4, the connector's thickness (11)**: stock but the conn's `h` 5 changed to 0.5, the frames 380 to 390 in 1 pt
  steps. If the excess scales with it, it is the line's own extent.
- **a5, sp taken out (11)**: stock but `sp` at fact 0.001 (the spokes touching the hub) and, apart, at 0.6; 380 to
  390 in 2 pt steps each. Whether the excess is a share of sp.
- **b, Diverging Radial (12)**: 3 and 5 spokes, each with one-letter text (fits at any size), the gallery's text, and
  a long sentence a spoke; at 650 x 400 and 400 x 400. Reads which rule state Word stops at against the text (U2).
- **c, Converging Radial (12)**: 2, 3, 4, 5 and 6 spokes at 650 x 400, 3 at 400 x 400 and 900 x 300, with one-letter
  and with the gallery's text. Reads the radius and the arrow's length against the count and the text (U3).

Risk: the variants a2 to a5 change Basic Radial's own layout part, which Word accepted for two layouts in
cr082-open5; a2 leaves parTrans points with no layout node, which Word's own layouts do elsewhere.

## 5. Word's round cr090-radial (2026-11-26)

The round of section 4, built by `build_cr090_radial_probes.py`: 7 jobs, 100 diagrams, nothing hand-edited, no cache.
Word opened all of them silently and repaired nothing. It read every variant layout: loTypeId rewritten to our id on
all 65 variant diagrams, the parts kept byte for byte; the layout with no connectors draws the hub and four spokes
and no lines, the one with no text node keeps its lines and gives them no text body. HEAD (7fcfde6c7) passed 59 of
100 by the list's measure, none exactly.

### 5.1 U1: the connector's text node makes the 127/128 step

- **Without the text node Word's layout is the engine's.** With the connectors removed (u02) and with the connectors
  kept and their connTx child removed (u03), 21 frames each (4 spokes, 650 x 380 to 390 in 0.5 pt steps): every item
  size is on the grid (k / 4096 of the width, k a whole number), none is 127/128 of it, and the two jobs agree with
  each other to the EMU, frame by frame. The line itself does nothing; its label does everything. The engine is
  within 0.01 to 0.21 pt on all 42.
- **What is left without it is stage one's grid choice.** Word's k is the floor of the exact fit in 13 of the 21
  frames and one below it in 8 (380, 380.5, 383.5, 384.5, 387, 387.5, 388, 388.5); the engine always takes the floor,
  which is the 0.16 pt. The radius still carries its irregular excess over 1.3 of the item (44 to 4241 EMU, jumping
  between neighbouring frames, at one k: 418 EMU at 383 pt and 3168 at 383.5), so the excess is the ring's own, not
  the label's; Word's radius stays within 0.4 of a grid step of the exact fit's (r / H 0.36097 to 0.36121 for 1.3 /
  3.6 = 0.36111) and its k is the largest whose layout fits with that radius (the slack 678 to 4768 EMU, always
  positive, always under one step's 7256). Not ported: under 1 pt, and the excess is still unpredicted (U1b).
- **With the text node, the stock outcomes are section 13.15's** (the control: 380 kept, 382, 384, 386 and 390 shrunk,
  388 kept; 385 kept in every job's pair), and each shrunk size is exactly 127/128 of the size the same frame has
  without the text node: 668, 672, 675 and 682 become 662.78, 666.75, 669.73 and 676.67.
- **Not the line's thickness.** With the connector's h at 0.5 for 5 (u04) every outcome, and every size to the EMU,
  is the stock layout's (380 kept, 382 shrunk, 384 shrunk, 386 shrunk, 388 kept, 390 shrunk; and 381 kept, 383 shrunk,
  385, 387 and 389 kept).
- **Not sp.** With sp at 0.001 of a spoke the step is taken at 380, 384, 386, 388 and 390 and not at 382; at 0.6 at
  380 and 384 and not at 382, 386, 388, 390 (each shrunk size again 127/128 of a whole k: 797, 805, 810, 814, 818; 570,
  576). The step survives any radius; only where it falls moves.
- **With the label present the kept layouts are tighter.** In the six frames where stock and thin keep the grid size,
  their slack to the frame is 3404 to 3482 EMU (0.27 pt) more than the same frame's without the text node, at the same
  k: the radius is about 1700 EMU smaller when the label exists. So the label enters the ring's size before the step
  is decided, by a constant, and the step is then taken or not by something the slack does not show: the kept ones
  would have 4092 to 6608 EMU of it and the shrunk ones, by the same arithmetic, 4558 to 7861.
- What the label is: a tx node on the connector, w and h 0.05 of the connector's length (userA), lMarg and rMarg 1,
  autoTxRot grav, with rules of its own (w to 0.8 of userA, h to 1, primFontSz to 5); Word's cache gives its empty
  text 5 pt, the rule's floor, in every stock diagram. A text node whose own rules have run to their end is the
  likeliest carrier of a "does not fit" that shrinks the whole diagram by one step; which of its parts decides is the
  next round's question (U1).

**No rule is ported for Basic Radial**: the selector is located, not read. Its 38 misses in the gallery and the rad,
mv and st3 sets stand, and so do its 4 in the control and the 12 in u04 and u05.

### 5.2 U2: Diverging Radial takes its spokes' first width rule, unless their text would be clearly smaller

Word's hub and spokes are one size in eleven of the thirteen probes: 128.86 pt each at 650 x 400 with three spokes
(the constraint's state would be 112.99 and 141.24), 116.60 at 400 x 400, 113.15 and 108.98 with five; with one letter
a spoke, one word, or a sentence. That is the state of the first rule on the spokes' w (fact 1 for the constraint's
1.25); no probe is at the second rule's 0.9 or below. The ring's radius is then 1.4 of the hub (the two half widths
and sp, 0.4 of the hub). The two exceptions are the sentence a spoke at 400 x 400: three spokes of 128.26 round a hub
of 102.61, five of 119.36 round 95.49: the constraint's 1.25, untouched.

What separates them is the spokes' text size in the two states (the engine's fit in each, Word's cached sizes in the
state it chose agreeing within 1 pt): taken at 39 to 45 (letters), 38 to 35 and 33 to 30 (words) and 16 to 15 (the
sentence at 650 x 400); not taken at 15 to 13 and 14 to 12 (the sentence at 400 x 400). So Word takes the rule
unless the spokes' text would then be fitted clearly smaller. The line lies between 0.867 and 0.909 of the size from
the round; the survey's s82-301bc1f28f-02 (every text custom, 10 to 9 by the size it would be fitted at, the rule
not taken) puts it above 0.900. **Ported** (`SmartArtLayout.layout`, `AlgCycle.arrangeRadial`,
`LayoutNode.ringItemFact`): a root cycle whose first rule is one on its ring items' w, with a factor below the one
its constraint sizes them by from the hub, is laid out a second time at the rule's factor (the items that factor of
the hub, sibSp with them); the second layout is taken where the items' smallest text size in it is more than 0.9 of
the first's, or where there is no text measure. Custom text keeps its own size in both states, so it is judged by the size it would be fitted at:
the two states are laid out once more from a copy of the data with custT cleared, for the sizes alone. Not ported, not seen: the list's further rules (0.9 to 0.5).

Result: eleven of the thirteen probes (12.7 to 15.9 pt off before), the gallery's Diverging Radial (15.9) and two of
the survey's three (7.2 and 48.8) are within 0.3 pt. The two sentence probes at 400 x 400 are at the right state, their
hub and spokes within 0.2 pt, and still 3.9 pt off as at HEAD, on the arrows alone: Word's are 31.01 pt high where the
layout states 0.85 of their w, 0.34 of the hub, 34.89 (and Word's are exactly that, 43.81, at the rule's state). 31.01
is 8/9 of it; why isn't read (U2b). The survey's third (s82-301bc1f28f-02, hand-scaled, 2.9 pt) is as it was.

### 5.3 U3: Converging Radial is a walk on the hub's share of the frame, not a ring fitted by one scale

Twelve probes, text of no effect (one letter and one word give the same boxes to the EMU at 3 spokes in both
frames and at 5 at 650 x 400). Word's hub as a share of the frame's width, the spokes against the hub, and the radius over the hub:

| spokes, frame | hub / frame width | spoke w / hub | r / hub |
|---|---|---|---|
| 2, 650 x 400 | 0.3156 | 0.95 | 1.3495 |
| 3, 650 x 400 (the gallery too) | 0.2700 | 0.95 | 1.3964 |
| 4, 650 x 400 | 0.2700 | 0.95 | 1.4248 |
| 5, 650 x 400 | 0.2573 | 0.95 | 1.4676 |
| 6, 650 x 400 | 0.2679 | 0.70 | 1.5161 |
| 3, 400 x 400 | 0.3156 | 0.95 | 1.3521 |
| 5, 400 x 400 | 0.2573 | 0.95 | 1.4676 |
| 3, 900 x 300 | 0.1521 | 0.95 | 1.3104 |

The layout states the hub at the frame's width and gives it a rule (w fact 0.27), then the spokes at 0.95 of the hub
with a rule (0.7). 0.27 is the hub's rule exactly (3 and 4 spokes at 650 x 400), 0.2679 is 0.27 x 127/128 with the
spokes at their rule's 0.7 (6 spokes: both rules run out, then the step of section 5.1), 0.3156 and 0.1521 are neither
(the frame's own limit, before or past the rule), and the radius grows with the count (the spokes are 0.76 of the hub
high and fan over 110 to 180 degrees, so what keeps neighbours apart is not the chord of a circle of squares). The
engine fits a ring by one scale from the constraints as stated (hub 191.70 for Word's 175.50) and is 60 to 138 pt off
on every probe. Porting needs the walk (the hub's share bisected between its constraint and its rule against the
frame, then the spokes', then the step) and the fan's radius rule; neither is read closely enough from twelve probes
to port without a guess. Not ported (U3).

### 5.4 Gate, tests, list

The gate is CR-082's twenty-three sets and this round's (`radial`), against W/op5-analysis/gate and HEAD's report of
the round: **14 decks better, none worse** by the list's measure or by distance. radial 59 to 70 of 100 (eleven of
Diverging Radial's thirteen); the gallery 141 to 142 of 229 (Diverging Radial); the survey 109 to 111 of 158 (two
Diverging Radials); the other twenty-one sets unchanged, the eleven Basic Radial probes of the rad set that passed
among them (gate/cmpall.txt). Tests: `SmartArtRadialRulesTest` (three, on a synthetic ring shaped like Diverging Radial's); all three fail at
7fcfde6c7. Mutants, each killed:

- P1 the ring's first width rule never read: run 3, killed by aRingIsLaidOutAtItsItemsFirstWidthRule, customTextIsJudgedByTheSizeItWouldBeFittedAt, theRuleIsNotTakenWhereTheItemsTextWouldBeClearlySmaller
- P2 the rule taken whatever the text's size: run 3, killed by customTextIsJudgedByTheSizeItWouldBeFittedAt, theRuleIsNotTakenWhereTheItemsTextWouldBeClearlySmaller
- P3 the rule taken only where the text keeps its size: run 3, killed by aRingIsLaidOutAtItsItemsFirstWidthRule, customTextIsJudgedByTheSizeItWouldBeFittedAt
- P4 custom text judged by the size it keeps: run 3, killed by customTextIsJudgedByTheSizeItWouldBeFittedAt
- P5 the items not resized at the rule's state: run 3, killed by aRingIsLaidOutAtItsItemsFirstWidthRule, customTextIsJudgedByTheSizeItWouldBeFittedAt, theRuleIsNotTakenWhereTheItemsTextWouldBeClearlySmaller

The module suite: 361 tests in 46 classes, no failures or errors, 5 skipped (358 before, and the three new).

The list, regenerated with `radial` as a criterion set (W/cr090-p1/edits.tsv: the round's 100 rows, none edited):
**unchanged, 92 + 6**, Vertical Bullet List kept by the ACCEPTED entry. The 65 variant decks carry urn:docx4j.org
ids: no such layout is listed and they count for and against nothing but themselves. None of the three radials is
listed: Basic Radial misses unedited (5.1); Converging Radial misses everywhere (5.3); **Diverging Radial misses on
two unedited probes of thirteen** (u06-07 and -13, 3.9 pt on the arrows' height at the constraint's state, U2b); its
other eleven, the gallery's diagram and the survey's unedited one pass.

## 6. Open after round cr090-radial (superseded by §8)

- **U1** Basic Radial's 127/128 step: which part of the connector's text node (connTx) triggers it, and what selects
  the frames. Located by round cr090-radial (5.1): the node alone, not the line, its thickness or sp. Wanted, by the
  same lever (variant layouts over 4 spokes at 650 x 380 to 390 in 1 pt steps, 11 frames a variant): connTx with its
  three rules removed; with only its primFontSz rule removed; with only its w and h rules removed; with its w and h
  at 0 of userA for 0.05; with lMarg and rMarg 0 for 1; with autoTxRot removed; with the cycle's two primFontSz
  constraints on connTx removed; and stock with a one-word text on every parTrans point (a label that has something
  to fit). 8 variants, 88 diagrams and a control of 6.
- **U1b** Stage one's grid choice without the label: Word one step below the floor of the exact fit in 8 of 21
  frames, by a radius whose excess over 1.3 of the item (44 to 4241 EMU) is unpredicted. Under 1 pt; no round asked.
- **U2** Diverging Radial: the line between taking the first w rule and not (above 0.900, at most 0.909 of the
  spokes' text size, by the engine's fit); whether the further rules (0.9 to 0.5) are ever taken. Ported at "more
  than 0.9". Wanted if it matters: a sentence a spoke at 400 x 400 to 650 x 400 in 25 pt steps of width (the size
  ratio walked through the line), and 8 and 10 spokes (where the spokes crowd).
- **U2b** Diverging Radial at the constraint's state (the rule not taken): the arrows 8/9 of their stated height
  (31.01 for 34.89 pt; 3.9 pt on two probes, which keeps the layout off the list). Wanted with U2's round: the arrows'
  boxes at each width walked.
- **U3** Converging Radial: the walk on the hub's share and the fan's radius (5.3). Wanted: 3 spokes at 650 x H for H
  250 to 500 in 25 pt steps and at W x 400 for W 400 to 900 in 50 pt steps (the hub's share against the frame, where
  0.27 holds and where the frame takes over); 2 to 8 spokes at 650 x 400 and 400 x 400 (the radius by count); and the
  layout with the hub's rule removed, and with the spokes' rule removed (variant layouts).
- **U4** Whether Radial Cycle has the same two stages: its connectors have no text node (its sibTrans arcs), so by
  5.1 it should have none; to be read from the gate's Radial Cycle probes, no new round.

## 7. Word's round cr090-radial2 (2026-11-26)

The follow-up of §6's U1, built by `build_cr090_radial2_probes.py`: 9 jobs, 108 diagrams, nothing hand-edited, no
cache. Word opened all of them silently and repaired nothing; it read all seven variant layouts (loTypeId rewritten
on the 77 variant diagrams; the one rewrite of a part: an empty `<dgm:ruleLst></dgm:ruleLst>` came back as
`<dgm:ruleLst/>`). HEAD (474265359) passes 65 of 108 by the list's measure. **Nothing is ported in this pass**: the
round narrows Basic Radial's step to two rules and gives its arithmetic, and it contradicts the Diverging Radial rule
ported in §5.2 on six of its eleven new probes; neither yields a rule that can be written yet. The engine is
474265359's, so the gate and the list are unchanged.

### 7.1 U1: the step is the label's w and h rules

Eight variants over the eleven frames whose stock outcomes are known (4 spokes, 650 x 380 to 390 in 1 pt steps: kept
at 380, 381, 385, 387, 388, 389, shrunk to 127/128 at 382, 383, 384, 386, 390):

| variant | outcome |
|---|---|
| connTx's three rules removed (v01) | the no-label layout of §5.1, to the EMU, in all eleven frames: no step |
| only its w and h rules removed (v03) | the same: no step |
| only its primFontSz rule removed (v02) | stock, to the EMU, in all eleven |
| its w and h at 0 of userA (v04) | stock |
| its lMarg and rMarg with no value (v05) | stock |
| its autoTxRot removed (v06) | stock |
| the cycle's two primFontSz constraints on it removed (v07) | stock |
| a word on every spoke's transition (v08) | stock (the boxes; the labels are drawn, 7.2) |

So the two rules `w fact 0.8` and `h fact 1` on connTx make the step, whatever the label's stated size, margins,
rotation, font or text, and nothing else in the node does.

**What the rules do to the ring**, from the pairs (a frame with the rules against the same frame without them; d the
item size without them, e the radius's excess over 1.3 d):

- With the rules the radius is larger by 0.001307 d (1759 to 1796 EMU here, 0.14 pt), unless that takes its excess
  past 0.002579 d (3451 to 3532 EMU), in which case it is smaller by the difference instead (1702 to 1741 EMU). The
  six kept frames are exactly the ones that wrap (their no-label excess 1763 to 4241 EMU), the five shrunk ones
  exactly the ones that don't (44 to 1229): 389 pt, kept, has 1763 + 1791 = 3554 against a limit of 3534; 390,
  shrunk, has 1229 + 1796 = 3025 against 3545.
- Where it doesn't wrap, the larger ring no longer fits the frame (the no-label slack is 1108 to 4411 EMU and the
  ring is 2 x 1760 wider) and everything is multiplied by 127/128: the shrunk layouts, undone by 128/127, are the
  no-label layouts with the radius 1759, 1764, 1767, 1777 and 1796 EMU larger, 0.001307 d to within 3 EMU.
- Both numbers are shares of the item size, constant to four figures across the frames (0.001307 and 0.002579, the
  second nearly but not exactly twice the first), and neither is a share of anything the layout states: the label's
  box is 0.05 of the connector's length, its rules' limits 0.8 and 1 of it, the connector's length 0.3 d.

That is the whole selector, in terms of the no-label layout: **the step is taken where the no-label radius's excess
plus 0.001307 d stays under 0.002579 d**. It cannot be ported yet, because it stands on the no-label excess itself,
which is §5.1's unpredicted quantity (U1b): the engine's ring is the exact fit's, with no excess to test. What the
round does settle is that the two questions are one: whoever reads the excess (the ring's own, present with no
connector at all) has the step.

### 7.2 v08: labels on the connectors

With a word on every transition Word draws it on the four spokes' connectors, as the connector shape's own text (a
txXfrm on the 1D line's shape, not a shape of its own): the line 31.75 x 2.30 pt, its text box 25.40 x 31.75 on the
vertical spoke (0.8 and 1 of the connector's length: the rules' limits) and 24.66 x 28.93 on the others, the text 26
pt at 380 to 383 pt of frame and 27 from 384. It drops the word on the transition from the doc point to the hub,
which has no connector. The boxes of the diagram are stock's.

The engine draws each label as a shape of its own (13 shapes for Word's 9: the "off+extra" of HEAD's report on
v08-02 to -12, and the "shapes" of its self-report, where the cache it writes and the layout it reads back disagree
on those four shapes). Not ported: a connector's text belongs on the connector's shape with a text box at the rules'
limits; the box on the three non-vertical spokes (0.777 and 0.911 of the length) isn't read (U5).

### 7.3 v09: Diverging Radial, the rule of §5.2 is wrong between 425 and 550 pt

Three spokes of a sentence each, 400 pt high, the width walked:

| width | Word's spokes / hub | hub, spokes | spokes' text | arrow h / hub |
|---|---|---|---|---|
| 400 | 1.250 | 102.61, 128.27 | 15 | 0.3022 |
| 425 | 1.242 | 109.06, 135.47 | 15 | 0.3238 |
| 450, 475, 500, 525 | 1.250 | 112.9, 141.1 | 16 | 0.3400 |
| 550 | 1.242 | 112.99, 140.36 | 16 | 0.3400 |
| 575, 600, 625, 650 | 1.000 | 128.9, 128.9 | 15 | 0.3400 |

- From 450 pt the diagram is height-limited and both states' layouts are the same at every width (hub 112.9 and
  spokes 141.2 at 1.25; 128.9 each at 1), yet Word takes the rule from 575 and not up to 550. So the choice is **not
  a function of the two states' text sizes** (16 and 15 throughout): §5.2's reading fitted round cr090-radial's
  thirteen probes and the survey's three and is wrong here. The engine, which takes the rule at 16 to 15, is 15 to 16
  pt off on the six probes from 425 to 550 (HEAD's report: 5 of 12 pass).
- The factor is not two-valued: 1.2422 at 425 and at 550 is 1.25 less 1/128, a bisection's step. So Word bisects the
  spokes' factor between the constraint's 1.25 and the rule's 1, and the walk ends at one end or the other, or one
  step from the top, by something that changes with the frame's width at a fixed layout. What that is isn't read:
  nothing drawn reaches the frame's sides (the drawing is 440 pt wide in either state).
- **U2b is the width-limited case only.** The arrows are 0.34 of the hub high (0.85 of their stated w) wherever the
  diagram is height-limited, and less only at 400 and 425 pt, where the width limits it: 0.3022 and 0.3238, that is
  1 / 1.125 and 1 / 1.05 of it. Two points; no rule.

The port of §5.2 is left in: it is right on the gallery's diagram, on all thirteen probes' states of round
cr090-radial and on four of this round's eleven, and taking it out would put those back 13 to 16 pt off to gain
six. It is now known to be wrong for long text in frames between about 1.06 and 1.4 times as wide as high (U2).

### 7.4 Gate, tests, list

No engine change: final.diff is empty, no test is added, the module suite is as at 474265359 (361 tests). The gate
is W/cr090-p1/port/gate's 24 reports and HEAD's report of this round (radial2: 65 of 108, none exact; by job v01 and
v03 12 of 12, v02 and v04 to v07 7 of 12 each, the misses the five shrunk frames, v08 1 of 12, v09 5 of 12). The
list, regenerated with radial2 as a criterion set (W/cr090-p1/r2/edits.tsv, the round's 108 rows, none edited), is
unchanged: 92 + 6, no urn:docx4j.org layout in it, Vertical Bullet List kept by the ACCEPTED entry. Basic Radial is
not listed (its unedited probes miss in the shrunk frames) and Diverging Radial is not (nine unedited misses now: two in
round cr090-radial, seven here).

**Phase 1 is not done.** Two rounds have located Basic Radial's step exactly and reduced it to one unread quantity;
the next step is that quantity (U1b), by measurement.

## 8. Open after round cr090-radial2 (superseded by §10)

- **U1 / U1b** Basic Radial: the ring's own excess over 1.3 of the item size. With it, 7.1 gives the step. Known:
  it is there with no connector at all (§5.1); 44 to 4241 EMU at 4 spokes; it scales with the frame at a fixed
  proportion (CR-082 phase 4 §13.14); it jumps between frames 0.5 pt apart; with the label's rules it is shifted by
  0.001307 d and wrapped at 0.002579 d. Wanted, on the no-connector variant (so that nothing else enters): the
  excess against one thing at a time: sp at 0.1, 0.2, 0.3, 0.4, 0.5 of a spoke at one frame (does it scale with the
  gap); 2, 3, 4, 5, 6 and 8 spokes at one frame; a spoke's w at 0.8, 1 and 1.2 of the hub; and one frame swept in
  0.1 pt steps over 2 pt (20 frames: the excess's own period). And on the stock layout, the label's rules at other
  factors (w 0.4 and 0.2, h 0.5; w alone; h alone) at the eleven frames: how the 0.001307 and the 0.002579 move.
  About 100 diagrams.
- **U2** Diverging Radial: what ends the bisection of the spokes' factor at 1.25, one step below it, or 1 (7.3). The
  rule of §5.2 (the spokes' text size in the two states) is wrong for a sentence a spoke at 425 to 550 x 400.
  Wanted: the sentence, one word and one letter each at 650 x H for H 400 to 650 in 25 pt steps and at W x 400 for W
  400 to 650 (the same proportions reached both ways: is it the proportion or the width); 5 spokes at the widths of
  v09; and the layout with rules 2 to 6 removed (does the walk still end at 1).
- **U2b** Diverging Radial's arrows where the width limits the diagram: 1 / 1.125 and 1 / 1.05 of 0.34 of the hub at
  400 and 425 x 400. With U2's round (W x 400 at 400 to 450 in 10 pt steps).
- **U3** Converging Radial: the walk on the hub's share and the fan's radius (§5.3); its round is §6's, not yet run.
- **U4** Whether Radial Cycle has the same two stages: by 7.1 it has no label rules, so no step; its excess is U1b's.
- **U5** A connector's text (7.2): drawn on the connector's shape, its box at the label's rules' limits on a
  vertical spoke and smaller on the others. Not a listing question for Basic Radial (the gallery's and every probe's
  transitions are empty).

## 9. Word's round cr090-radial3 (2026-11-26)

§8's U1 / U1b round, built by `build_cr090_radial3_probes.py`: 5 jobs, 95 diagrams, nothing hand-edited, no cache.
Word opened all of them silently, repaired nothing and read all eleven new variant layouts (loTypeId rewritten on the
90 variant diagrams, the parts kept byte for byte, every extent kept to the tenth of a point). HEAD (6eb509512) passes
80 of 95 by the list's measure, none exactly; the 15 misses are the label-rule variants in the three shrunk frames.
**Nothing is ported**: the round says what kind of thing the ring's excess is and what the label's rules do, and
neither is yet a rule that predicts a frame.

### 9.1 The ring's excess, with no connectors

- **The radius follows the exact fit, not a lattice of its own (model A, not B).** 4 spokes, 650 x 384.0 to 386.0 in
  0.1 pt steps (w01): from one frame to the next the radius grows by 458 or 459 EMU, which is 1.3 / 3.6 of the 1270
  EMU of height, in 15 of the 20 steps; so within a stretch of frames it is the exact fit's radius plus a constant.
  The constant, in EMU: -388 at 384.0 to 384.3, -297 at 384.4 to 384.7, -267 at 384.8 to 385.1, +72 at 385.2 to
  385.6, +164 at 385.7 to 385.9, -1536 at 386.0 (-0.59 to +0.06 of a grid step of the item). It changes where the
  item's grid size changes (384.8, 385.2, 386.0) and also twice where it doesn't (384.4 and 385.7, by +92 each time).
  The 0.26, 0.37 and 0.52 pt "steps" of the earlier rounds were this constant changing between frames 1 pt apart.
- **The item's grid size is not the largest that fits that radius.** From 384.4 to 384.7 the item stays at 672 /
  4096 of the width with 2338 to 3396 EMU of slack, more than a grid step's 2015; at 384.8 it becomes 673 with 1671.
  It is not the floor of the exact fit less a fixed margin either (673.39 gives 672 and 674.26 gives 674).
- **The excess does not belong to the count** (w03): 6 spokes give the same item and the same radius as 4, to the
  EMU, at all three frames (the same extent, 3.6 of the item both ways); 2, 3, 5 and 8 have excesses of their own in
  the same range (0.02 to 1.2 grid steps; 8 spokes, where the chord sets the radius, 0.6 to 2.4).
- **It is not a share of the gap or of the spoke's width (not C)** (w02, w04): with sp at 0.1, 0.2, 0.4 and 0.5 of a
  spoke, and with the spokes 0.8 and 1.2 of the hub, the excess is 0.15 to 1.9 grid steps at the four frames, as at
  0.3 and 1: it does not scale with either, and the same frame gives unrelated values across the variants.
- So the excess is the trace of how Word's fit arrives at the frame: the radius ends within 0.6 of a grid step under
  the exact fit's (once 0.06 over), on a path that depends on the frame and the layout's proportions in a way these
  95 probes sample and do not reveal. The engine's ring (the exact fit's, the item at the floor of the grid) passes
  the list's measure (1 pt) on all 60 no-connector probes of this round, as on the 42 of round cr090-radial.

### 9.2 The label's rules switch a second pass on; they don't scale anything (E, not D)

Five variants of connTx's rules at six frames whose stock and no-label layouts are known (w05): the w rule's factor
0.4 or 0.2 for 0.8, the h rule's 0.5 for 1, the w rule alone, the h rule alone. **All five give the stock layout to
the EMU in all six frames**: kept at 380, 388 and 389 with the radius 1702, 1739 and 1741 EMU under the no-label
one, shrunk at 382, 384 and 386 from a radius 1759, 1768 and 1777 over it. So the two constants of §7.1 (0.001307 and
0.002579 of the item) are not shares of the label's box or of its rules' limits: either rule, at any factor, switches
the same thing on. With §7.1 (no step without a w or h rule; the font rule and the label's size, margins, rotation
and text of no effect) the reading is: a size rule on the connector's text makes Word run its fit once more, and
that further pass moves the radius by a fixed share of the item one way or, past a limit, back the other; where it
moved out, the result no longer fits and the whole diagram takes the 127/128 step.

That makes the step a property of Word's fit as an iteration (one more pass, a different landing), which is also
what 9.1 says of the excess. It is why no selector could be written from the frame in six rounds: the quantity that
decides is the state the previous pass left.

### 9.3 Gate, tests, list

No engine change: final.diff is empty, no test, the module suite as at 6eb509512 (361 tests). The gate is
W/cr090-p1/port2/gate's 25 reports and HEAD's report of this round (radial3: 80 of 95; w01 22 of 22, w02 17 of 17,
w03 16 of 16, w04 9 of 9, w05 16 of 31, its misses 1.39 to 1.49 pt in the shrunk frames). The list, regenerated with
radial3 as a criterion set (W/cr090-p1/r3/edits.tsv, the round's 95 rows, none edited), is unchanged: 92 + 6, no
urn:docx4j.org layout in it, the variants counting only for themselves. **Basic Radial is not listed**: its unedited
decks miss wherever Word takes the step (the gallery's among them).

### 9.4 Where Basic Radial stands, and a recommendation

What is known, after CR-082's three rounds and CR-090's three: Basic Radial's item size is Word's grid value, and in
about half the frames the diagram is then 127/128 of that (1.4 to 1.8 pt on the hub and spokes at 650 x 400). The step
is taken when one more pass of Word's fit, switched on by the size rules of the connectors' text node, lands the ring
0.0013 of the item further out instead of back. Whether it does depends on where the pass before left the radius,
which follows the exact fit with an offset of up to 0.6 of a grid step that changes every 0.3 to 0.5 pt of frame
height.

What is left is the fit itself: the map from one pass to the next. Reading it would take frames stepped at 0.01 or
0.02 pt across several of the offset's changes, with and without the rules, and very likely a model of Word's
arithmetic (single precision, the order of its constraint passes) fitted to those; it is a reverse-engineering
project of its own, not another round of this kind, and its prize is 1.6 pt on one layout.

**Recommendation: park Basic Radial here.** The engine's layout of it is right in kind everywhere and within 1 pt
wherever Word doesn't take the step; the list can't take it (the gallery's own instance is a step frame), so it stays
drawn only from a cache. If it is wanted on the list regardless, the honest route is an ACCEPTED entry for the 127/128
frames (as Vertical Bullet List's t05-14), a ruling for Jason, not a port. Phase 1's other two layouts are separate:
Diverging Radial is ported in part and open (U2), Converging Radial is unported (U3).

## 10. Open after round cr090-radial3 (superseded by §12)

- **U1 / U1b** Basic Radial's 127/128 step and the ring's excess: reduced to Word's fit as an iteration (9.1, 9.2).
  Parked, on the recommendation of 9.4. If reopened: 4 spokes with no connectors at 650 x 384.30 to 384.45 and 385.60
  to 385.75 in 0.01 pt steps (where the offset changes with the item's size unchanged), the same with the stock
  layout, and the rules' variants there.
- **U2** Diverging Radial: what ends the bisection of the spokes' factor at 1.25, one step below it, or 1 (§7.3);
  §5.2's port is wrong for a sentence a spoke at 425 to 550 x 400. Round designed in §8, not run.
- **U2b** Diverging Radial's arrows where the width limits the diagram (§7.3). With U2's round.
- **U3** Converging Radial: the walk on the hub's share and the fan's radius (§5.3). Round designed in §6, not run.
- **U4** Radial Cycle: no label rules, so no step (§7.1); its ring's excess is U1b's, under 1 pt.
- **U5** A connector's text is drawn on the connector's shape (§7.2). Not ported.

## 11. Word's round cr090-radial4 (2026-11-27)

Jason chose one more Basic Radial round over parking it: the fine structure of Word's fit (§10's U1). Before the round
the candidate models of the fit as an iteration were run against the data in hand (654 variants: the fit loop, a
bisection of the scale, an item on the grid with a bisected radius; `radial4-design.md` §1): none reproduces
round 3's sweep, so the round was designed as a test of four statements, each with its prediction for every probe
written down first (`radial4-design.md` §3). Built by `build_cr090_radial4_probes.py`: 7 jobs, 106 diagrams, 4 spokes, nothing
hand-edited, no cache; frames stepped by 0.01 pt (127 EMU). Word opened all of them silently, repaired nothing, and
kept every extent to the EMU, the four frames 1, 2 and 64 EMU apart included (x01: the radius 1762054, 1762054,
1762055, 1762077 for 0, 1, 2 and 64 EMU of height: it lays out from the extent as staged). HEAD (928eb86a0) passes 101
of 106 by the list's measure; the five misses are the stock layout's shrunk frames.

### 11.1 The predictions, scored

c is the radius less the exact fit's (1.3 / 3.6 of the height); k the item's size in 4096ths of the width.

| statement | predicted | Word | verdict |
|---|---|---|---|
| **B**: the radius is the exact fit's plus a constant, changing once in each of x02's and x03's windows by +91 or +92 with k unchanged | x02: c -388 then -297, k 672; x03: c +72 then +164, k 674 | x02: -388 (±1) at 384.30 to 384.34, -297 (±1) from 384.35, k 672 throughout; x03: +72 (±1) to 385.67, +164 (±1) from 385.68, k 674 throughout | **holds**, all 32 probes within 1 EMU of one column or the other |
| **S**: the structure scales with the frame (x07: half the size, the same k, half the offsets, the change at the same proportion) | k 672; c -194 then -148.5 | k 672 (671.999); c -194 at 192.15 to 192.17, -148.5 from 192.18 (x02's 384.34 / 384.36 at this size: the same place to the frame's resolution) | **holds**, all 9 within 1 EMU |
| **L**: with the label's rules, r is 0.001307 of the item larger unless its excess would reach 0.002579 of the item, when it is 0.001272 smaller; no wrap means x 127/128 (x04: one flip from shrunk to kept at 384.35 or 384.37; x05: all kept) | x04, B's change at 384.35: shrunk r 1750045 to 1750227 at 384.30 to 384.34, kept r 1760652 on from 384.35; x05: kept, r 1728 under the no-label one | x04: shrunk (k 666.750) r 1750044 to 1750226 at 384.30 to 384.34; kept r 1760654 at 384.35 and on; x05: kept throughout, r 1766749 at 385.60 for the no-label 1768476 (1727 under), the +92 change at 385.68 with it | **holds**, all 32 within 2 EMU |
| **P**: the changes that leave k alone have a period of 1.3 pt: +92 inside each of x06's windows | +92 with k unchanged in 383.00 to 383.10 and in 386.90 to 387.00 | a change in each window with k unchanged, but +106.5 (c -666 to -559 between 383.02 and 383.03) and +247 (c +284.5 to +532 between 386.97 and 386.98) | **refuted as stated**: the places recur, the size doesn't |

So three of the four hold to the EMU on 73 probes, at a resolution a hundred times finer than they were read at, and
the fourth fails in a way that says something:

- **The changes' places are regular.** The four now known (between 383.02 and 383.03, 384.34 and 384.35, 385.67 and
  385.68, 386.97 and 386.98) are 1.32, 1.33 and 1.30 pt apart: each time the exact fit's radius has grown by three
  4096ths of the width (3.005, 3.027 and 2.957, each ±0.03). They fall at even k (670, 672, 674, 676).
- **Their sizes are not** (+106.5, +91, +92, +247), and between them the item's grid size changes with jumps of its
  own (+30 at 672 to 673, +339 at 673 to 674, -1700 at 674 to 675 in round 3's sweep).
- **Over the whole range measured, c is a sawtooth**: it climbs by such small steps and falls by about 1700 EMU at
  some of the item's changes (from the four rounds' frames at 650 pt wide: +457 to -1247 at 380 to 380.5; +582 to
  -1127 at 381 to 381.5; +164 to -1536 at 385.9 to 386.0; +532 to -1083 at 387.0 to 387.5; +657 to -964 at 388 to
  388.5), staying between -1536 and +657. The fall is the size of the label's wrap (0.001272 of the item, 1702 to
  1741 EMU here): the no-label layout wraps too, at its own frames.

### 11.2 What this makes of the step

L is confirmed exactly, so the step is a solved function of the no-label layout: with d and r of that layout, the
stock one is shrunk by 127/128 exactly where r - 1.3 d + 0.001307 d < 0.002579 d. S says the no-label layout is a
function of the frame's proportion alone (at a given count), and B that it is piecewise the exact fit plus a constant.
What is still missing is the constant: a sawtooth with a regular clock (three grid steps of the radius), irregular
rises and a fall equal to the label's wrap. That is one mechanism seen twice (once inside the no-label fit, once more
when the label's rules add a pass), and its arithmetic is not yet written: 654 simple models fail on it.

**No rule falls out that predicts the step from the frame, so nothing is ported.** The engine is 928eb86a0's.

### 11.3 Gate, tests, list

No engine change: final.diff is empty, no test, the module suite as at 928eb86a0 (361 tests). The gate is
W/cr090-p1/port3/gate's 26 reports and HEAD's report of this round (radial4: 101 of 106, none exact; x01 5 of 5, x02
17 of 17, x03 17 of 17, x04 12 of 17, x05 17 of 17, x06 23 of 23, x07 10 of 10). The list, regenerated with radial4
as a criterion set (port4/edits.tsv: r3's table and the round's 106 rows, none edited), is unchanged: 92 + 6, no
urn:docx4j.org layout in it. Basic Radial is not listed: x04's five shrunk frames miss, as every step frame does.

### 11.4 Recommendation

**Basic Radial is not portable today, and another Word round of this kind won't make it so.** The rounds have done
what rounds can: the step's law is exact (L), the structure scales (S), the radius is the exact fit plus a
piecewise constant (B), and Word keeps and uses every EMU, so the data are exact. What is missing is a model of the
constant, and that is desk work on the numbers in hand (about 200 exact frames across rounds 1 to 4, at 650 pt wide,
with the items' sizes and radii to the EMU), not a measurement.

So, in order of preference:
1. **Park the port, and give the model one bounded desk session** on the existing data (no Word): fit the sawtooth
   (its clock is three grid steps of the radius; its fall is 0.001272 of the item; its rises are the unknown), with
   the session's stop rule set beforehand: either it reproduces all the frames to the EMU and predicts x02 to x07
   blind, or Basic Radial is parked for good. If it succeeds, the port is a few lines (the no-label radius, then L),
   and one confirming round.
2. **Park it outright.** The engine is right in kind everywhere and within 1 pt in every frame Word doesn't shrink;
   the cost is one layout drawn only from its cache.
3. If it must be listed regardless: an ACCEPTED ruling for the 127/128 frames, Jason's call (§9.4).

A fifth round is not recommended before a model exists to test with it.

## 12. Open after round cr090-radial4 (superseded by §14)

- **U1 / U1b** Basic Radial. Known exactly: L (the step from the no-label layout), S (scaling), B (the exact fit plus
  a piecewise constant), the constant's clock (three 4096ths of the width in the radius) and fall (0.001272 of the
  item). Unknown: the constant's rises, and with them where the item's grid size changes. Parked or a desk session,
  per 11.4.
- **U2** Diverging Radial: what ends the bisection of the spokes' factor (§7.3); §5.2's port is wrong for long text at
  425 to 550 x 400. Round designed in §8, not run.
- **U2b** Diverging Radial's arrows where the width limits the diagram (§7.3). With U2's round.
- **U3** Converging Radial: the walk on the hub's share and the fan's radius (§5.3). Round designed in §6, not run.
  Its 6-spoke probe showed the same 127/128 step after its rules ran out, so U1's model, if found, is likely its last
  stage too.
- **U4** Radial Cycle: no label rules, so no step; its ring's offset is U1b's, under 1 pt.
- **U5** A connector's text is drawn on the connector's shape (§7.2). Not ported.

## 13. The desk session (2026-11-27)

Jason chose §11.4's first option: one bounded desk session on Basic Radial, nothing sent to Word, with the stop rule
fixed beforehand: a model of the unlabelled ring's constant c and of where the item's grid size k changes that gets
every frame's k exactly and its radius within 2 EMU (the stock layout through L), is a rule with few constants of
stated meaning, and covers the counts; anything less, and Basic Radial is parked for good.

The session ran in two parts. The subagent's pass was short (about four minutes, reasoning over a table of the
frames, no new computational search), so Jason asked the main session to run it instead; that part took about 45
minutes over the same data, read again from Word's saves.

**The session failed the stop rule. No model was found, nothing is ported, and Basic Radial is parked: no further
rounds or desk sessions under CR-090 phase 1.**

The data: 372 exact frames from rounds 1 to 4 (`W/cr090-p1/desk/frames.tsv`), 94 of them distinct no-label frames
at 4 spokes and 650 pt wide. What the session established beyond §11 (the subagent's part in
`W/cr090-p1/desk/MODEL.md`):

- **The grid is on the scale, not on the coordinates.** With the spokes 0.8 or 1.2 of the hub (round 3's w04), the
  hub is k / 4096 of the width and the spokes exactly 0.8 or 1.2 of it, off the grid: the constraints are multiplied
  by a scale quantised to 1/4096.
- **The text plays no part.** The hub's and spokes' text sizes are 39 and 30 pt in every no-label frame from 380 to
  390 pt, so no step of the text fit lines up with a change of c.
- **Within a stretch the radius is a fixed share of the frame.** Word solves 3.6 x = H - m with every length real
  (the radius 1.3 x, the drawn item on the grid at or one step under x), and at the resolution of the frames that is
  the same as r = q H with q constant on a stretch; half size gives the same q (S). Models that quantise a part
  while the scale is solved give another slope and are out.
- **What q is not.** It isn't a remainder of the fit; r / H isn't a multiple of 2^-16, 2^-17 or 2^-18, nor its ratio to
  the exact fit's 1.3 / 3.6 one of 2^-16; it isn't a ratio of grid quantities such as r_g / (2 r_g + k), the hub
  and spokes drawn at k and the ring at a grid radius r_g, since r_g comes out at no lattice. It isn't fired by a
  limit on the slack or the excess, and the item's size isn't the largest that fits the radius. m isn't on a
  lattice of eighths of a grid step either: three of its changes are an eighth and the others are not, and the
  stretches' values aren't congruent. Nor is c a function of the exact fit's excess over the grid, ke - k: 0.540 and
  0.539 give +0.096 and -0.331 of a grid step.
- **Where the changes that leave k alone fall.** All four (k 670, 672, 674 and 676) are where 1.3 ke - 1.5 k, the
  exact fit's radius less one and a half items in grid steps, reaches -133.40 (±0.03). The same rule puts a change
  in the k = 673 stretch just after 385.0 pt, and there is none there (c -266.8 and -266.4 at 385.0 and 385.1), so it holds
  at even k only. The sizes of the four changes (+106.5, +91, +92 and +247 EMU) don't follow from it.
- L holds on every stock-like frame with a no-label twin: 44 of 44, k exact and the radius within 3 EMU.

So the step remains an exact function of a layout the engine can't produce. The engine stays as it is: Basic Radial's
ring at the exact fit, the item at the floor of the grid, within 1 pt of Word wherever Word doesn't take the 127/128
step and 1.4 to 1.8 pt off where it does; the layout is not listed and is drawn from its cache. If it is ever wanted
on the list, the route is an ACCEPTED ruling for the step frames (§9.4), not more measurement.

Gate, tests and list: no engine change; the gate, the module suite (361 tests) and the list (92 + 6) are
928eb86a0's.

## 14. Open after the desk session (superseded by §16)

- **U1 / U1b** Basic Radial's 127/128 step and the ring's constant: **parked for good** (§13). Known and exact: L, S,
  B, the clock's places; unknown: the constant's arithmetic.
- **U2** Diverging Radial: what ends the bisection of the spokes' factor (§7.3); §5.2's port is wrong for long text at
  425 to 550 x 400. Round designed in §8, not run.
- **U2b** Diverging Radial's arrows where the width limits the diagram (§7.3). With U2's round.
- **U3** Converging Radial: the walk on the hub's share and the fan's radius (§5.3). Round designed in §6, not run.
  Its last stage at 6 spokes is the same 127/128 step, so it inherits U1's limit there.
- **U4** Radial Cycle: no label rules, so no step; its ring's constant is U1b's, under 1 pt.
- **U5** A connector's text is drawn on the connector's shape (§7.2). Not ported.

## 15. The connector's text (U5), and Basic Radial listed by ruling (2026-11-27)

Jason ruled on Basic Radial after §13: "List it by ruling but fix the connector-text drawing defect (U5) first". Done
in the main session, from Word's round cr090-radial2's v08 (§7.2), with no new round.

**U5, ported.** A transition's text node held by a 1D connector (Basic Radial's connTx, a hidden tx node under the
conn node) now folds into the line (`SmartArtLayout.foldIntoLine`), so the line shape carries the text, as Word caches
it, instead of the text being a shape of its own (13 shapes for Word's 9). Its text box:
- is centred on the line;
- is at the size the node's rules let it grow to: w 0.8 and h 1 of its userA. The connector states that userA as its
  connDist, so it is read from there; the node's own userA was resolved before the connector was placed, and is 0;
- is turned with the line as a shape of its own would be (grav: upright at 180 only).

The line is drawn as two paths, cut where the box crosses it, with the gap the box's width (`Shape.path2`; the drawing
writes both). As before: a connector's own text, a 2D connector's (an arrow's) and text merged by moveWith.

Word's later connectors' boxes are only as large as their text needs at the size the first one set: 0.777 x 0.911 of
the length for "to" at 26 pt. That isn't ported; their boxes are the limits', so their gaps are 0.37 pt wider each side.

On v08, HEAD (863190fb1) has 1 of 12 within 1 pt (the control): 11 "off+extra", 29 pt and the text unsized. Now:
- 7 of 12 are within 1 pt;
- the other 5 are the 127/128 frames, 1.39 to 1.49 pt off, as every stock frame Word shrinks is;
- the text is 26 or 27 pt against Word's 26 or 27 (within 1 pt), and the first line's text box within 0.15 pt of Word's.

**Gate.** HEAD's 27 reports (W/cr090-p1/port4/gate) against the change's: radial2 better 11, same 97; the other 26 sets
the same in every instance (gallery 142, survey 111 within 1 pt, as before).

**Tests.** `SmartArtConnectorTextTest`, 5 tests on a synthetic layout shaped like Basic Radial's. All 5 fail at HEAD
(with Shape.path2 added so they compile). Six mutants are all killed:
- no fold;
- no cut;
- the rule's factor ignored;
- the second path not written;
- the folded text not fitted;
- the box not centred.

The module suite is 366 tests (5 skipped), with 0 failures; FO/HTML 24.

**The ruling.** `allowed_layouts.py` gains ACCEPTED_LAYOUTS: a layout whose boxes may miss Word's by up to a bound.
Basic Radial's bound is 2 pt; in every set its misses are the step's, 1.39 to 1.82 pt. Its text sizes are still held to
1 pt, and a diagram with shapes added or missing still misses; that is why v08 kept it off the list before U5.

Two hand-edited probes of CR-082's round st3 miss on text size by 2 pt (c1-radial-03 and -05, at custScaleY and
custScaleX / Y: 21 and 23 pt where the engine has 23 and 25). So Basic Radial enters the second tier: **"radial1
unedited"**, laid out for a diagram with no hand edit and drawn as its text otherwise. The list goes from 92 + 6 to
92 + 7. With HEAD's reports, the same ruling lists nothing: v08 misses.

## 16. Open

- **U1 / U1b** Basic Radial's 127/128 step and the ring's constant: parked for good (§13), the step's misses accepted by
  Jason's ruling (§15).
- **U2** Diverging Radial: what ends the bisection of the spokes' factor (§7.3); §5.2's port is wrong for long text at
  425 to 550 x 400. Round designed in §8, not run.
- **U2b** Diverging Radial's arrows where the width limits the diagram (§7.3). With U2's round.
- **U3** Converging Radial: the walk on the hub's share and the fan's radius (§5.3). Round designed in §6, not run.
  Its last stage at 6 spokes is the same 127/128 step, so it inherits U1's limit there.
- **U4** Radial Cycle: no label rules, so no step; its ring's constant is U1b's, under 1 pt.
- **U5b** The later connectors' text boxes, as large as their text needs at the size the first set (§15); not ported,
  within 0.4 pt.
- **U6** Two of st3's hand-edited Basic Radial probes, 2 pt over on their spokes' text size (§15): what keeps Basic
  Radial in the second tier.
