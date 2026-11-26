# Round cr090-radial4: design, models and predictions

Written 2026-11-27, before the round runs (the file as written at 06:50, Word's first save of the round at
06:54; committed unchanged but for this note and the paths). CR-090 phase 1, U1 / U1b (phase1-findings.md sections 9 and 10). Builder:
`docs/developer/change-requests/CR-090-notes/build_cr090_radial4_probes.py`; the set and HEAD's self-report
stay in the working scratch (W/cr090-p1/r4/st1, h0/radial4.tsv). Lengths are EMU unless a unit is given; the item's size is k / 4096 of the frame's width (one grid
step is 2015.4 EMU at 650 pt, 1007.7 at 325); r is the radius, the hub's centre to a spoke's.

## 1. The models, and what the existing data did to them

The data they were run against: round cr090-radial3's sweep (4 spokes, no connectors, 650 x 384.0 to 386.0 in 0.1 pt
steps: the item's k and the radius to the EMU at 21 frames), its counts, the step / no-step frames of rounds 2 and 3,
and CR-082's base probes. `fitmodels.py` (in the pass's scratch) scores a model by how many of the sweep's 21 item
sizes it gets and its largest radius error.

1. **The fit loop** (scale by available over needed, lay out again, repeat): 576 variants: the item and the ring each
   taken real or quantised to the grid (floor, ceiling, nearest) when the extent is measured, 1 to 6 passes, from a
   scale of 1 or 0.5, the final item floored, nearest or ceiled. **None survives**: the best gets 17 of 21 item sizes
   and is up to 1199 EMU off on the radius (the data's whole range of offsets is 1700). With a real ring and a floored
   item the loop converges on the exact fit in two passes and can't leave an offset at all; with a quantised part it
   leaves one that changes at every frame, where Word's holds for 3 to 5 frames.
2. **A bisection of the scale** on [0, 1] (the lin's way: stop once the interval is within 1/512 to 1/65536 of its
   lower end), the item at the lower end, the ring from the lower end, the upper end, their middle or the exact fit: 48
   variants. **None survives**: the item's k comes out the floor of the exact fit always, where Word's is one lower in
   7 of the 21 frames; the ring from an end of the interval is a staircase, where Word's follows the frame continuously.
3. **Two stages** (the item on the grid, then the radius bisected up to what the frame leaves, from 1.3 of the item or
   from 0, to 1/256 to 1/4096): 30 variants. **None survives**: a bisected radius is a staircase too.
4. **Single precision.** At these magnitudes a float's spacing is 0.125 EMU (EMU) or 1e-5 pt (points): it can decide
   which side of a comparison a frame falls, so it can place a change, but it cannot make an offset of 72 to 1536
   EMU. Not a model of the offset by itself; it stays as a possible reason for where the changes fall.
5. **What the offset is, descriptively (model B below)**: the radius is the exact fit's plus a constant that changes
   at certain frames. This reproduces the sweep by construction and predicts nothing about where the changes fall.

**So no model of the fit as an iteration reproduces the existing data**, and none that does is available to confirm:
the round is still a measurement. What survives is two descriptions, A and B, and three yes-or-no hypotheses about B
that the round can refute:

- **A (the engine's)**: the radius is the exact fit's (1.3 / 3.6 of the height), the item the floor of the exact fit
  on the grid. Already refuted to the EMU by round 3 (offsets -1536 to +164; k one low in 7 of 21); it is the
  yardstick the list's 1 pt measure is taken against.
- **B (the offset)**: r = the exact fit's + c, c constant between changes. From round 3: c = -388 up to 384.3, -297
  from 384.4 (k 672 throughout); c = +72 up to 385.6, +164 from 385.7 (k 674 throughout). B predicts one change of
  +91 or +92 somewhere in each of x02's and x03's windows, the radius otherwise rising 45.86 a frame, and k unchanged.
- **P (a period)**: the two changes that leave k alone are 1.3 pt of height apart (1/500 of the width; 4096/1800 grid
  steps). If that is a period, the same change (+92, k unchanged) falls between 383.00 and 383.10 and between 386.90
  and 387.00 (x06). If it isn't, c holds across each of those windows unless k changes.
- **S (scale)**: CR-082 phase 4 section 13.14 found the proportion decides the outcome, not the size. If the offset
  scales with the frame, x07 (half the size, the same proportions as x02) has the same k, half the offsets (-194,
  then -148.5) and its change at the same proportion; if the arithmetic is in absolute units (EMU, points, a fixed
  tolerance), it doesn't.
- **L (the label's law, section 7.1)**: with the label's size rules the radius is 0.001307 of the item larger, unless
  its excess over 1.3 of the item would reach 0.002579 of the item, when it is 0.001272 smaller instead; a frame that
  doesn't wrap is multiplied by 127/128. L was read at 1 pt steps; x04 and x05 test it at 0.01 pt against B's
  radii. It predicts **a flip from shrunk to kept inside x04's window** (the excess crosses the limit there: at
  384.35 if the offset has already changed, at 384.37 if it hasn't) and **no shrunk frame in x05's**.

## 2. The control on the extent (x01)

The earlier rounds showed Word keeping a frame's extent to 0.1 pt, not to 0.01 pt. Every probe of this round is its
own control: the extent Word saves is compared with the one staged (in EMU) before anything else is read. x01 adds
four frames at 650 x 384.30 pt and 1, 2 and 64 EMU more (4880610, 4880611, 4880612, 4880674 EMU). Expected under B:
the extents kept as staged; the radius the same at +1 and +2 EMU or 1 more (0.36 EMU a EMU of height), and 23 more at
+64. If Word rounds the extent (to a twip, 635 EMU; to a pixel, 9525), the four frames come back alike and the fine
steps of x02 to x07 are not what they claim: the read then starts from the extents Word kept.

## 3. Predictions, probe by probe

Each job's first diagram is the stock layout at 650 x 385 (round 3: k 673, r 1763662, kept).

### x02: no connectors, 650 x 384.30 to 384.45

| height | exact fit, grid steps | A: k | A: r | B: k | B: r before the change | B: r after it |
|---|---|---|---|---|---|---|
| 384.30 | 672.689 | 672 | 1762442 | 672 | 1762054 | 1762146 |
| 384.31 | 672.707 | 672 | 1762488 | 672 | 1762100 | 1762191 |
| 384.32 | 672.724 | 672 | 1762534 | 672 | 1762146 | 1762237 |
| 384.33 | 672.742 | 672 | 1762580 | 672 | 1762192 | 1762283 |
| 384.34 | 672.759 | 672 | 1762626 | 672 | 1762238 | 1762329 |
| 384.35 | 672.777 | 672 | 1762672 | 672 | 1762284 | 1762375 |
| 384.36 | 672.794 | 672 | 1762718 | 672 | 1762330 | 1762421 |
| 384.37 | 672.812 | 672 | 1762764 | 672 | 1762376 | 1762467 |
| 384.38 | 672.829 | 672 | 1762809 | 672 | 1762421 | 1762512 |
| 384.39 | 672.847 | 672 | 1762855 | 672 | 1762467 | 1762558 |
| 384.40 | 672.864 | 672 | 1762901 | 672 | 1762513 | 1762604 |
| 384.41 | 672.882 | 672 | 1762947 | 672 | 1762559 | 1762650 |
| 384.42 | 672.899 | 672 | 1762993 | 672 | 1762605 | 1762696 |
| 384.43 | 672.917 | 672 | 1763039 | 672 | 1762651 | 1762742 |
| 384.44 | 672.934 | 672 | 1763085 | 672 | 1762697 | 1762788 |
| 384.45 | 672.952 | 672 | 1763130 | 672 | 1762742 | 1762833 |

B: the "before" column up to some frame and the "after" column from the next; round 3 has 384.30 before (1762054)
and 384.40 after (1762604).

### x03: no connectors, 650 x 385.60 to 385.75

| height | exact fit, grid steps | A: k | A: r | B: k | B: r before the change | B: r after it |
|---|---|---|---|---|---|---|
| 385.60 | 674.965 | 674 | 1768404 | 674 | 1768476 | 1768568 |
| 385.61 | 674.982 | 674 | 1768450 | 674 | 1768522 | 1768614 |
| 385.62 | 675.000 | 674 | 1768496 | 674 | 1768568 | 1768660 |
| 385.63 | 675.017 | 675 | 1768542 | 674 | 1768614 | 1768706 |
| 385.64 | 675.035 | 675 | 1768588 | 674 | 1768660 | 1768752 |
| 385.65 | 675.052 | 675 | 1768634 | 674 | 1768706 | 1768798 |
| 385.66 | 675.070 | 675 | 1768680 | 674 | 1768752 | 1768844 |
| 385.67 | 675.087 | 675 | 1768725 | 674 | 1768797 | 1768889 |
| 385.68 | 675.105 | 675 | 1768771 | 674 | 1768843 | 1768935 |
| 385.69 | 675.122 | 675 | 1768817 | 674 | 1768889 | 1768981 |
| 385.70 | 675.140 | 675 | 1768863 | 674 | 1768935 | 1769027 |
| 385.71 | 675.157 | 675 | 1768909 | 674 | 1768981 | 1769073 |
| 385.72 | 675.175 | 675 | 1768955 | 674 | 1769027 | 1769119 |
| 385.73 | 675.192 | 675 | 1769001 | 674 | 1769073 | 1769165 |
| 385.74 | 675.210 | 675 | 1769046 | 674 | 1769118 | 1769210 |
| 385.75 | 675.227 | 675 | 1769092 | 674 | 1769164 | 1769256 |

Round 3 has 385.60 before (1768476) and 385.70 after (1769027). The exact fit crosses 675 grid steps at 385.62 pt:
under A the item changes there; under B it stays 674 across the window (round 3: 674 at 385.9 still).

### x04: the stock layout, 650 x 384.30 to 384.45 (L on B's radii)

| height | L, B before the change | L, B after it | A |
|---|---|---|---|
| 384.30 | shrunk: k 666.750, r 1750045 | shrunk: k 666.750, r 1750135 | k 672, r 1762442 |
| 384.31 | shrunk: k 666.750, r 1750090 | shrunk: k 666.750, r 1750181 | k 672, r 1762488 |
| 384.32 | shrunk: k 666.750, r 1750136 | shrunk: k 666.750, r 1750226 | k 672, r 1762534 |
| 384.33 | shrunk: k 666.750, r 1750181 | shrunk: k 666.750, r 1750272 | k 672, r 1762580 |
| 384.34 | shrunk: k 666.750, r 1750227 | shrunk: k 666.750, r 1750317 | k 672, r 1762626 |
| 384.35 | shrunk: k 666.750, r 1750272 | kept: k 672, r 1760652 | k 672, r 1762672 |
| 384.36 | shrunk: k 666.750, r 1750318 | kept: k 672, r 1760698 | k 672, r 1762718 |
| 384.37 | kept: k 672, r 1760653 | kept: k 672, r 1760744 | k 672, r 1762764 |
| 384.38 | kept: k 672, r 1760699 | kept: k 672, r 1760790 | k 672, r 1762809 |
| 384.39 | kept: k 672, r 1760745 | kept: k 672, r 1760836 | k 672, r 1762855 |
| 384.40 | kept: k 672, r 1760790 | kept: k 672, r 1760881 | k 672, r 1762901 |
| 384.41 | kept: k 672, r 1760836 | kept: k 672, r 1760927 | k 672, r 1762947 |
| 384.42 | kept: k 672, r 1760882 | kept: k 672, r 1760973 | k 672, r 1762993 |
| 384.43 | kept: k 672, r 1760928 | kept: k 672, r 1761019 | k 672, r 1763039 |
| 384.44 | kept: k 672, r 1760974 | kept: k 672, r 1761065 | k 672, r 1763085 |
| 384.45 | kept: k 672, r 1761020 | kept: k 672, r 1761111 | k 672, r 1763130 |

L with B: shrunk at the low end, kept at the high end, one flip, at 384.35 to 384.37 (the cell to read is the
"before" one up to B's change and the "after" one from it). A shrunk frame after a kept one, or no flip, refutes L.

### x05: the stock layout, 650 x 385.60 to 385.75

| height | L, B before the change | L, B after it | A |
|---|---|---|---|
| 385.60 | kept: k 674, r 1766749 | kept: k 674, r 1766841 | k 674, r 1768404 |
| 385.61 | kept: k 674, r 1766794 | kept: k 674, r 1766886 | k 674, r 1768450 |
| 385.62 | kept: k 674, r 1766840 | kept: k 674, r 1766932 | k 674, r 1768496 |
| 385.63 | kept: k 674, r 1766886 | kept: k 674, r 1766978 | k 675, r 1768542 |
| 385.64 | kept: k 674, r 1766932 | kept: k 674, r 1767024 | k 675, r 1768588 |
| 385.65 | kept: k 674, r 1766978 | kept: k 674, r 1767070 | k 675, r 1768634 |
| 385.66 | kept: k 674, r 1767024 | kept: k 674, r 1767116 | k 675, r 1768680 |
| 385.67 | kept: k 674, r 1767070 | kept: k 674, r 1767162 | k 675, r 1768725 |
| 385.68 | kept: k 674, r 1767115 | kept: k 674, r 1767207 | k 675, r 1768771 |
| 385.69 | kept: k 674, r 1767161 | kept: k 674, r 1767253 | k 675, r 1768817 |
| 385.70 | kept: k 674, r 1767207 | kept: k 674, r 1767299 | k 675, r 1768863 |
| 385.71 | kept: k 674, r 1767253 | kept: k 674, r 1767345 | k 675, r 1768909 |
| 385.72 | kept: k 674, r 1767299 | kept: k 674, r 1767391 | k 675, r 1768955 |
| 385.73 | kept: k 674, r 1767345 | kept: k 674, r 1767437 | k 675, r 1769001 |
| 385.74 | kept: k 674, r 1767391 | kept: k 674, r 1767483 | k 675, r 1769046 |
| 385.75 | kept: k 674, r 1767437 | kept: k 674, r 1767529 | k 675, r 1769092 |

L: kept throughout, the radius 1728 under the no-label one.

### x06: no connectors, 650 x 383.00 to 383.10 and 386.90 to 387.00 (P)

Round 1 has 383.0 at k 670, r 1755815 (c = -666) and 387.0 at k 676, r 1775357 (c = +532), and round 1's 383.5 (k 670,
c = -210) and 387.5 (k 677, c = -1083); so c is known at the first window's first frame and the second's last.

| height | exact fit, grid steps | A: k | A: r | B: k | not P: r, c held | P: r after a +92 change |
|---|---|---|---|---|---|---|
| 383.00 | 670.414 | 670 | 1756481 | 670 | 1755815 | 1755907 |
| 383.01 | 670.431 | 670 | 1756526 | 670 | 1755860 | 1755952 |
| 383.02 | 670.449 | 670 | 1756572 | 670 | 1755906 | 1755998 |
| 383.03 | 670.466 | 670 | 1756618 | 670 | 1755952 | 1756044 |
| 383.04 | 670.484 | 670 | 1756664 | 670 | 1755998 | 1756090 |
| 383.05 | 670.501 | 670 | 1756710 | 670 | 1756044 | 1756136 |
| 383.06 | 670.519 | 670 | 1756756 | 670 | 1756090 | 1756182 |
| 383.07 | 670.536 | 670 | 1756802 | 670 | 1756136 | 1756228 |
| 383.08 | 670.554 | 670 | 1756847 | 670 | 1756181 | 1756273 |
| 383.09 | 670.571 | 670 | 1756893 | 670 | 1756227 | 1756319 |
| 383.10 | 670.589 | 670 | 1756939 | 670 | 1756273 | 1756365 |

| height | exact fit, grid steps | A: k | A: r | B: k | P: r before a +92 change | not P: r, c held back from 387.00 |
|---|---|---|---|---|---|---|
| 386.90 | 677.240 | 677 | 1774366 | 676 | 1774806 | 1774898 |
| 386.91 | 677.258 | 677 | 1774412 | 676 | 1774852 | 1774944 |
| 386.92 | 677.275 | 677 | 1774458 | 676 | 1774898 | 1774990 |
| 386.93 | 677.293 | 677 | 1774504 | 676 | 1774944 | 1775036 |
| 386.94 | 677.310 | 677 | 1774550 | 676 | 1774990 | 1775082 |
| 386.95 | 677.328 | 677 | 1774596 | 676 | 1775036 | 1775128 |
| 386.96 | 677.345 | 677 | 1774642 | 676 | 1775082 | 1775174 |
| 386.97 | 677.363 | 677 | 1774687 | 676 | 1775127 | 1775219 |
| 386.98 | 677.380 | 677 | 1774733 | 676 | 1775173 | 1775265 |
| 386.99 | 677.398 | 677 | 1774779 | 676 | 1775219 | 1775311 |
| 387.00 | 677.415 | 677 | 1774825 | 676 | 1775265 | 1775357 |

P: a change of +92 inside each window with k unchanged. Not P: one column throughout each window (the "held" one), or
a change of another size.

### x07: no connectors at half the size, 325 x 192.15 to 192.23 (S)

| height | exact fit, grid steps | A: k | A: r | B: k | S: r before the change | S: r after it |
|---|---|---|---|---|---|---|
| 192.15 | 672.689 | 672 | 881221 | 672 | 881027 | 881073 |
| 192.16 | 672.724 | 672 | 881267 | 672 | 881073 | 881119 |
| 192.17 | 672.759 | 672 | 881313 | 672 | 881119 | 881164 |
| 192.18 | 672.794 | 672 | 881359 | 672 | 881165 | 881210 |
| 192.19 | 672.829 | 672 | 881405 | 672 | 881211 | 881256 |
| 192.20 | 672.864 | 672 | 881451 | 672 | 881257 | 881302 |
| 192.21 | 672.899 | 672 | 881496 | 672 | 881302 | 881348 |
| 192.22 | 672.934 | 672 | 881542 | 672 | 881348 | 881394 |
| 192.23 | 672.969 | 672 | 881588 | 672 | 881394 | 881440 |

S: k 672 throughout and the radius exactly half of x02's at the frame of twice the height (x02's 384.30, .32, ..,
.46). Not S: another k, or offsets that are not half.

## 4. What each outcome would mean for a port

- B confirmed with P and S: the offset is a function of the frame's proportion with a known period; two more periods
  measured the same way would give the whole function, and with L the step can be written.
- B confirmed, not P: the changes' places stay unpredicted; L (if x04 and x05 hold) still gives the step from the
  no-label radius, which the engine does not have. No port; the case for parking stands.
- L refuted at 0.01 pt: section 7.1's arithmetic was a fit to eleven frames; the step's selector is open again.
- x01 shows the extent rounded: the fine structure is of Word's rounding of the frame, and the read restarts there.
