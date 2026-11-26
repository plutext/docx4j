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

## 6. Open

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
