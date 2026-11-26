# CR-090: the SmartArt layouts not yet laid out with no cache - the near misses, and the ones documents use

Status: ACCEPTED 2026-11-26: D1 to D5 as recommended (Jason: "D1-D5 as recommended; start phase 1 (Basic Radial)").
Drafted the same day on Jason's word after CR-082 phase 8's thirteenth step ("draft a new CR for all of that (ie both
the cheap end, and the layouts that matter)"), from a review of CR-082's `phase6-layouts.md` against the gate as it
stood. Phase 0 done 2026-11-26 (0d5339fca); phase 1 started 2026-11-26.

Owner: Jason Harrop. Drafted with Claude Opus 5.5.

## 0. Summary

A SmartArt diagram with no drawing cache depends on its layout. CR-082 lays one out with its own engine where the layout
is on `allowed-layouts.txt`, and otherwise draws it as its text, as a list (CR-082 D1). Most diagrams carry a cache, so
this affects 3.6 % of diagrams in the load survey (CR-082 phase 0). CR-082's phases 4 to 8 took the list from 23 to 98
of the gallery's 176 layouts: 92 laid out whatever their hand edits, and 6 laid out only when a diagram has none.

78 layouts are still off the list. They fall into two groups that don't overlap much:

- **The cheap end.** About a dozen layouts whose only gallery instance misses by 1 to 6 pt, often by a single uniform
  offset or a single missing shape. None of them is in the load survey's cacheless sample, so listing them makes the
  list complete without changing much in real documents.
- **The layouts documents use.** Of the cacheless sample's 153 placed diagrams, 110 are on listed layouts and 43 are
  not. Those 43 fall on 22 layouts, and 9 layouts account for 30 of them. One of the 9 is Basic Radial, with 9
  diagrams; its misses turn out to be uniform (§2.1), so it may be cheap too. Most of the rest miss by tens of points.

This CR takes both groups in one plan, ordered by payoff over cost (§5). It continues CR-082's method unchanged: Word's
probe rounds, the gate, the list's measure, and one Fable pass per step. It doesn't change what CR-082 draws or how a
diagram with a cache is drawn.

## 1. Where this comes from

`CR-090-notes/layouts-not-listed.md` lists the 78 layouts, generated 2026-11-26 from CR-082's gate at its thirteenth
step. That gate is 23 sets: the gallery, PowerPoint's caches (which are Word's, CR-082 phase 8 U19); 21 of Word's
probe rounds; and the survey, Word's saves of the load survey's cacheless sample. The engine at the time was fab18926d,
and the list was 705e00cb4. A layout is listed when every instance in the gallery and the rounds has every box and every
text size within 1 pt of the cache (`phase4/allowed_layouts.py`). The survey is not a criterion; it is what the list is
scored on.

## 2. The layouts documents use

The cacheless sample's diagrams on layouts that aren't listed:

| Layout | Algorithms | In sample | Pass now | Gallery worst | Word's rounds | Note |
|---|---|---|---|---|---|---|
| Basic Radial (`radial1`) | cycle, conn | 9 | 4 | 1.6 pt | 11/48 | every miss 1.4 to 1.8 pt, §2.1 |
| Vertical Chevron List (`chevron2`) | composite, lin | 4 | 0 | 81 pt | none | |
| Labeled Hierarchy (`hierarchy6`) | hierRoot, hierChild, composite | 3 | 2 | 0.01 pt | 14/18 | the lab round's unedited probes, about 7 pt; CR-082 phases 4 and 5 |
| Diverging Radial (`radial5`) | cycle, conn | 3 | 0 | 15.9 pt | none | survey misses 7 to 49 pt |
| Multidirectional Cycle (`cycle7`) | cycle, conn | 3 | 0 | 70 pt | 0/4 (cyc) | |
| Alternating Flow (`hProcess4`) | composite, lin, conn | 2 | 0 | 15.6 pt | 0/3 (cyc) | survey misses ~470 pt |
| Counterbalance Arrows (`arrow3`) | composite | 2 | 0 | 56 pt | none | |
| Converging Radial (`radial4`) | cycle, conn | 2 | 0 | 126 pt | none | |
| Table Hierarchy (`hierarchy4`) | lin (14) | 2 | 0 | 348 pt | none | |
| 13 others | | 1 each | 3 | | | Continuous Cycle, Block Cycle, Basic Chevron Process pass already |

### 2.1 Basic Radial's misses are uniform

Every Basic Radial instance that misses, in every set, misses by 1.4 to 1.8 pt:

- gallery: 1.6 pt;
- mv: 4 of 4, 1.6 pt;
- rad: 22 of 33, 1.6 to 1.7 pt;
- st3: 11 of 11, 1.6 to 1.8 pt;
- survey: 5 of 9, 1.4 to 1.8 pt.

In the gallery instance, the hub keeps its centre to the EMU. The nodes are 0.79 % larger than Word's (1721135 for
1707688 EMU) and placed correspondingly further out. That reads as one size rule in the radial (`cycle`) algorithm, not
a placement scatter. If so, it is the cheapest win in this CR and the most valuable: 9 diagrams in the sample, with 4 passing already.
Diverging Radial and Converging Radial use the same algorithm and miss by more; whether they share the cause is for
phase 1 to read.

**Corrected by phase 1 (2026-11-26, `CR-090-notes/phase1-findings.md` §1): the uniformity is an artefact.** Every set's
base probe is the same diagram, three spokes at 650 x 400. That shape falls in CR-082 phase 4's 127/128 case (its
§13.13 to §13.15): Word's item size is the grid's value times 127/128 where the grid's layout overshoots the frame by
a small margin, and the hand-edited probes in rad, mv and st3 inherit it from that base. Across the gate's 26 unedited
Basic Radials, Word's hub is either about 0.9983 of the exact fit (within 1 pt) or about 0.9915 (off). The same three
spokes fall in each cluster at different frames. No selector could be written from the data in hand, so nothing is
ported yet: phase 1 needs a Word round (cr090-radial, phase1-findings.md §4). Diverging Radial and Converging Radial
don't share the cause (§2 there).

## 3. The cheap end

Single gallery instances that miss by a few points. They are grouped by what the gallery's report shows.

**3.1 Snake rows spaced apart (likely one cause).** Picture Frame (1.2 pt), Bending Picture Caption (2.9 pt) and
Snapshot Picture List (1.9 pt) each lay their items out with a `snake` (`off` `ctr`) inside a `composite`. Every shape
has Word's size; only the rows (or columns) sit apart by a uniform amount, ±1.2, ±2.9 and ±1.9 pt. That is one rule of
the snake's spacing between lines.

**3.2 A missing shape.**
- **Vertical Curved List (5.5 pt):** the large `blockArc` (a `cycle` inside a `composite`, mostly off the frame) is not
  drawn, and every other shape sits 5.5 pt right, plausibly the bounds the missing arc would set.
- **Repeating Bending Process:** every shape is exact but the two bent connectors, which are missing. This is cause 4
  of CR-082's appendix, "connectors elsewhere". It has 1 diagram in the sample.

**3.3 Small fits (shapes 2 to 3 % off, a text size a point off).** Equation (5.1 pt), Alternating Hexagons (5.9 pt),
Nested Target (4.7 pt), Vertical Bracket List (5.2 pt) and Picture Accent List (4.0 pt). They use `lin` or `composite`,
with shapes sized from the fitted text or the fitted text from the shapes. It isn't yet known whether there is one cause.

**3.4 One instance of three.** Basic Chevron Process: the 3- and 5-node instances pass, but the 8-node one's description
boxes are 2.9 pt shorter.

**3.5 Off on Word's rounds, not the gallery.** Continuous Cycle and Block Cycle pass the gallery. They miss at the node
counts of CR-082 phase 8's U20 to U24, which a port of those would list. Horizontal Labeled Hierarchy is exact in the
gallery, but 1 of its 8 round instances misses. These are not cheap.

## 4. Out of scope

- The 50 or so layouts that miss by more than 10 pt and that no document in the sample uses. Their causes are mostly
  `composite` constraints, as CR-082's appendix records. They come back only if a later sample shows them used.
- CR-082 phase 8's open questions U53 to U55: Cycle Matrix without its `ar`, the arrow swap thresholds, and custom text
  line height. Under D1 they stay with CR-082, or move here as items, not phases.
- How a diagram with a cache is drawn, and what is drawn in place of a diagram the list doesn't cover (CR-082 D1).

## 5. Phases

Each phase works as CR-082 phase 8's steps did:
- one Fable pass in its own worktree: analysis, port, tests that fail before the change, mutants, the gate, the
  regenerated list, and a findings draft;
- a Word round where the gallery can't settle a rule (on the standing word for CR-082 rounds, D4);
- the Opus session's light check, commit and registry note.

The gate is CR-082's 23 sets plus any round the phase adds, with nothing worse in any set; SmartArtFoTest and
SmartArtHtmlTest must stay green. A phase is done when its layouts are listed, or are recorded with a reason.

| Phase | Layouts | Oracle | Expected |
|---|---|---|---|
| 0 | This CR: the table in `CR-090-notes`, the baseline gate (23 sets at 705e00cb4) | none | the plan |
| 1 | Basic Radial (§2.1); then whether Diverging and Converging Radial share its cause | gallery, rad, mv, st3; a Word round on the radial pair if needed | +1, and 9 sample diagrams laid out right where 4 are now |
| 2 | The snake rows (§3.1) | gallery | +3 |
| 3 | The missing shapes (§3.2) | gallery; Repeating Bending Process's connectors may need a round | +2 |
| 4 | The small fits (§3.3) and Basic Chevron Process's 8 nodes (§3.4) | gallery; a round if a fit rule needs one | up to +6 |
| 5 | The layouts documents use (§2) beyond Basic Radial, in sample order: Vertical Chevron List, Labeled Hierarchy, Diverging Radial, Multidirectional Cycle, Alternating Flow, Counterbalance Arrows, Converging Radial, Table Hierarchy | a Word round per layout, built like CR-082's | each one listed or recorded; at most D3's budget each |
| 6 | Continuous Cycle and Block Cycle at other counts (§3.5, CR-082 U20 to U24) | cr082-cyc | +2 |

Phases 1 to 4 are expected to be a step or two each. Phase 5 is the open-ended one.

## 6. Decisions

- **D1. CR-082 phase 8 and this CR.** (a) Close CR-082 phase 8 at its thirteenth step (fab18926d, 705e00cb4). U53 to U55
  stay open in CR-082's findings §18 for a later round. CR-090 takes the layouts. (b) Close phase 8 and move U53 to U55
  here. (c) Keep phase 8 open and make this CR its continuation. *Recommended: (a).* Phase 8's scope was the 100
  layouts phase 6 left; this CR's is what is left now, and the open Us are rules of listed layouts, not new layouts.
  **Decided 2026-11-26: (a)** (Jason).
- **D2. Order.** (a) As §5: Basic Radial first (cheap, if §2.1 holds, and the most used), then the cheap end, then the
  expensive layouts. (b) All the layouts documents use first, in sample order. (c) The cheap end first, for the count.
  *Recommended: (a).* **Decided 2026-11-26: (a)** (Jason).
- **D3. A budget for phase 5's expensive layouts.** (a) One read, one Word round and one port each. A layout not within
  1 pt after that is recorded with its causes, and the phase moves on. (b) No budget: each layout until listed.
  *Recommended: (a).* Several of these miss by 50 to 350 pt, with no single cause read. **Decided 2026-11-26: (a)**
  (Jason).
- **D4. Word rounds.** The standing word for CR-082's probe rounds covers this CR's: purpose-built probes, staged
  through the portfolio session, on days Jason has cleared of golden cuts. Survey numbers are used only under his
  ruling of 2026-11-26 ("Run it, numbers are fine") and disclosed each time. *Confirm.* **Confirmed 2026-11-26** (Jason).
- **D5. A layout with a single gallery instance and no round.** (a) Listed on the gallery's instance alone, as the list's
  rule does now (it has done so for many layouts since phase 4). (b) A Word round with hand edits for each before it
  is listed, as CR-082 phase 8's seventh step did for the survey's layouts. *Recommended: (a)* for §3's layouts, which no
  sampled document uses. Jason's "Measure instead of assuming" (phase 8) was for layouts the survey's hand-edited
  diagrams use, and phase 5's layouts are such, so they get (b) through their rounds anyway. **Decided 2026-11-26: (a)**
  (Jason).

## 7. Risks

- **One instance.** A §3 layout listed on its single gallery instance may still miss on another count or text length,
  as CR-082's sixth step found for Continuous Cycle and Block Cycle. The list is a measure on the probes, not a promise
  (CR-082 appendix).
- **Shared code.** Phases 1 to 4 change the `cycle`, `snake`, `lin` and `composite` algorithms, which listed layouts use.
  The 23-set gate is the guard. CR-082 phase 8 held it at nothing worse in every step.
- **Hand edits.** 123 of the survey's 158 diagrams are hand-edited. A layout listed on unedited instances can draw an
  edited diagram off, which is what the second tier and D5 are for.
- **Fable's credit.** CR-082 phase 8's eleventh step stopped mid-port when Fable's usage credits ran out, and the work
  in its worktree survived. Each phase's worktree should be left intact until the phase is committed.

## 8. Measures

- The list's count, now 92 + 6 of 176.
- The cacheless sample: diagrams on listed layouts (110 of 153 now), and diagrams within 1 pt of Word's cache.
- The gate: nothing worse in any set, at every phase.

## 9. Progress

- Phase 0 done 2026-11-26 (0d5339fca): this CR and `CR-090-notes/layouts-not-listed.md`; accepted the same day, D1 to D5
  as recommended.
- Phase 1 (Basic Radial) started 2026-11-26. Its first pass ported nothing: §2.1's uniform miss is CR-082's 127/128 residue, and the
  selector needs Word's round cr090-radial (designed in `CR-090-notes/phase1-findings.md` §4).
- Phase 1, Word's round cr090-radial (100 diagrams, five Basic Radial variants of ours; Jason in the VM session: "Yes,
  CR-090 is covered"), findings §5: **Basic Radial's 127/128 step is its connectors' text node** (without it, or without
  the connectors, Word's sizes are the grid's); the selector is still unread (U1). **Diverging Radial ported**: laid out
  at its spokes' first width rule unless their text would fit clearly smaller (more than 0.9 of the size); 11 of 13
  probes, its gallery and two survey decks within 0.3 pt, kept off the list by its arrows' 8/9 (U2b). Converging Radial
  read, not ported (U3). The round 59 to 70 of 100 within 1 pt, gallery 141 to 142, survey 109 to 111; nothing worse in
  24 sets. The list unchanged (92 + 6).
- Phase 1, Word's round cr090-radial2 (108 diagrams, seven variants of the connectors' text node; Jason: "Continue
  phase 1"), findings §7: **only the text node's width and height rules make Basic Radial's step**. They grow the ring by
  0.001307 of the item size unless its excess passes 0.002579 of it and wraps, and the frames that don't wrap are
  exactly the shrunk ones (11 of 11). The rule rests on the unlabelled ring's own excess, still unread (U1/U1b), so
  nothing is ported. Diverging Radial: Word bisects its spokes' factor between 1.25 and 1 (1.2422 = 1.25 less 1/128),
  so last pass's text-size rule is wrong on 6 of the round's 11 probes. It is kept, since it is right on the gallery and
  on cr090-radial's 13, and dormant while the layout isn't listed. Text on connectors is drawn as the connector's own
  text (U5). The engine is unchanged; the list is unchanged (92 + 6).
- Phase 1, Word's round cr090-radial3 (95 diagrams; Jason: "One more Basic Radial round"), findings §9: the unlabelled
  ring is the exact fit plus an offset that holds over 0.3 to 0.5 pt of frame and then changes (a remainder of the
  fit, not a lattice of its own, not a share of the gap or the spoke). Any size rule on the connector text switches on
  one more pass of Word's fit (it doesn't scale with the rule), and where that pass moves the ring out, the diagram
  takes the 127/128 step. What is left is the map from one pass of Word's fit to the next: not ported, and the
  subagent recommends parking it. The engine's ring passes all 60 no-connector probes; Basic Radial misses by 1.4 to
  1.8 pt in the frames where Word takes the step, and is within 1 pt elsewhere. The engine and the list are
  unchanged (92 + 6).
- Phase 1, Word's round cr090-radial4 (106 diagrams, frames stepped by 0.01 pt; Jason 2026-11-27, choosing another
  round over parking: "option (c)"), findings §11. Before the round, 654 models of Word's fit as an iteration were
  simulated, and none reproduced round 3's data. The round therefore tested four statements whose predictions were
  written down first. Word kept every extent to the EMU and laid out from it.
  - Three statements hold to within 1 or 2 EMU on 73 probes:
    - **L**: the step is an exact function of the unlabelled layout.
    - **S**: the layout scales with the frame's proportion.
    - **B**: the radius is the exact fit plus a constant that changes at regular places, every three 4096ths of the
      width in the radius.
  - The fourth, **P**, is refuted: the constant's changes do not repeat with a fixed size (+106.5, +91, +92, +247).
  - The constant is a sawtooth whose rises are unread, so nothing is ported. The engine and the list are unchanged
    (92 + 6).
  - The subagent recommends no further Word round. Its preference is to park the port and allow one bounded desk
    session on the roughly 200 exact frames already in hand, with its stop rule fixed beforehand; otherwise park it
    outright.
- Phase 1, the desk session on Basic Radial (2026-11-27; Jason: "One bounded desk session", and after the subagent's
  four-minute pass, "how about you run the session instead of fable?"), findings §13. Nothing went to Word. The stop
  rule was fixed beforehand: every frame's item size exact and its radius within 2 EMU, from a rule with few
  meaningful constants. **The session failed it, so Basic Radial is parked for good under phase 1**, with no further
  rounds or desk sessions.
  - New facts:
    - the 1/4096 grid is on the scale, not on the coordinates;
    - the text's size plays no part;
    - the changes in the ring's constant that leave the item size alone fall where the exact fit's radius less one and
      a half items reaches a fixed value, at even item sizes only.
  - What is still unread: the size of those changes and the ring's constant itself.
  - The engine and the list are unchanged (92 + 6). Basic Radial is drawn from its cache. An ACCEPTED ruling for its
    127/128 frames is the only route to listing it.
- Phase 1, the connector's text (U5) and Basic Radial listed by ruling (2026-11-27; Jason: "List it by ruling but fix
  the connector-text drawing defect (U5) first"), findings §15.
  - **U5 ported:** a transition's text node held by a 1D connector is drawn on the line, as Word caches it, not as a
    shape of its own. Its box is centred on the line at its rules' limits, and the line is cut where the box crosses it.
    Round cr090-radial2's v08 goes from 1 to 7 of 12 within 1 pt; the other 5 are the 127/128 frames. Nothing else in
    the 27 gate sets moves.
  - **The ruling:** the list script gains a per-layout bound on box misses. For Basic Radial it is 2 pt (its step misses
    by 1.39 to 1.82 pt), with text sizes still held to 1 pt. Basic Radial enters the second tier ("radial1 unedited"),
    because two hand-edited probes miss on text size by 2 pt (U6). The list goes from 92 + 6 to 92 + 7.
