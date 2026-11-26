# CR-090 phase 1: Basic Radial (and the two radials beside it)

Begun 2026-11-26 on Jason's word ("start phase 1 (Basic Radial)"), in a Claude Fable subagent's worktree at 7fcfde6c7.
**Nothing is ported in this phase**: the uniform 1.6 pt is not one size rule that the gallery and the rad, mv and st3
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

## 3. Gate, tests, list

No engine change: final.diff is empty, the gate is W/op5-analysis/gate as it stands (copied to gate/), the eleven rad
probes that pass still pass, no test is added, and the list is unchanged (92 + 6, Vertical Bullet List kept by the
ACCEPTED entry; allowed-layouts-new.txt is the current list and its diff is empty).

## 4. The round this needs (designed, not staged)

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

## 5. Open

- **U1** Basic Radial's two-stage size: what carries stage one's radius excess, and so what selects 127/128 (the 38 Basic
  Radial misses in the gallery and the rad, mv and st3 sets are this alone). Round cr090-radial a1 to a5.
- **U2** Diverging Radial: the spokes at the first w rule's state (the hub's size) for the constraint's 1.25: always,
  or by the text's fit; and how far down the six rules Word goes. Round cr090-radial b.
- **U3** Converging Radial: the radius (Word's spokes 148.7 pt off the hub where sp states 40) and with it the fit
  and the arrows. Round cr090-radial c.
- **U4** Whether the same two stages are in Radial Cycle (§13.13 had three of its caches on the grid and one layout
  off by its own structure): to be read once U1 has a rule, against the gate's Radial Cycle probes, no new round.
