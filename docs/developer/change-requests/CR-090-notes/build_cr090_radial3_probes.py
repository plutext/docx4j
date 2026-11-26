#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-090 phase 1, the third Basic Radial round (CR-090-notes/phase1-findings.md section 8, U1 / U1b): one Word round,
cr090-radial3, every diagram with no cache. Rounds cr090-radial and -radial2 reduced Basic Radial's 127/128 step to one
unread quantity: the ring's own excess e, the radius less 1.3 of the item size d (44 to 4241 EMU at 4 spokes, there
with no connector at all, jumping between frames 0.5 pt apart); with the label's w and h rules the radius is 0.001307
d larger unless e would pass 0.002579 d, when it wraps, and the frames that don't wrap are the ones multiplied by
127/128. This round reads e on the layout with no connectors (so that nothing else enters), one thing changed at a
time, and the two constants on the stock layout with the rules' factors changed. Purpose-built content, nothing
hand-edited.

The models of e it is built to separate:
- A, the fit's remainder: the radius is the exact fit's (1.3 of the frame's share) and d is on the grid below it, so e
  is 1.3 of the distance from d to the exact fit: a sawtooth in the frame's height with the period of one grid step of
  d (0.571 pt of height at 4 spokes and 650 pt wide), independent of sp's share and the same in units of the grid
  step at every spoke count. w01 shows the sawtooth and its period; w02 and w03 must leave it alone.
- B, a lattice of the radius's own: the radius moves in steps of its own (rounds 1 and 2: 0.26, 0.37 and 0.52 pt
  between frames 1 pt apart, ratios of root 2), as if the chord between neighbouring spokes, 2 r sin(pi / n), were
  what is stepped. w01 shows the steps; w03's counts change the chord's share of the radius (1 at 6 spokes, root 2 at
  4, 2 at 2), so the step in r changes with the count under B and not under A.
- C, a share of the gap: e belongs to sp (the 0.3 of a spoke between hub and spoke) or to the spoke's width. w02
  (sp at 0.1, 0.2, 0.4, 0.5) and w04 (the spoke 0.8 and 1.2 of the hub) scale e under C and leave it under A and B.
For the label's two constants: D, shares of the label's box (they scale with the rules' factors: w05's w at 0.4 and
0.2, h at 0.5) against E, shares of the item or the gap that the rules only switch on (they stay; w05's w rule alone
and h rule alone say which rule carries which).

    python3 -I build_cr090_radial3_probes.py <gallery>/docx <control.docx> <staging-dir>

Each job's first diagram is the stock layout at 650 x 385 with 4 spokes.
- w01-U1-radial1-sweep   no connectors (urn:docx4j.org/cr090/radial1-noconn, round cr090-radial's), 4 spokes, 650 x
  384.0 to 386.0 pt in 0.1 pt steps.
- w02-U1-radial1-sp   no connectors and sp at 0.1, 0.2, 0.4 and 0.5 of a spoke (radial1-noconn-sp1, -sp2, -sp4,
  -sp5), each at 650 x 383, 384, 385 and 386 (0.3 at those frames is round cr090-radial's u02).
- w03-U1-radial1-count   no connectors, 2, 3, 5, 6 and 8 spokes, each at 650 x 384, 385 and 386 (4 is u02).
- w04-U1-radial1-width   no connectors and the spokes 0.8 and 1.2 of the hub (radial1-noconn-w08, -w12), each at 650
  x 383, 384, 385 and 386.
- w05-U1-radial1-rules   the stock layout with connTx's rules changed: w to 0.4 for 0.8 (radial1-rulew04), w to 0.2
  (radial1-rulew02), h to 0.5 for 1 (radial1-ruleh05), the w rule alone (radial1-rulewonly), the h rule alone
  (radial1-rulehonly); each at 650 x 380, 382, 384, 386, 388 and 389, whose stock and no-label layouts are known
  (kept at 380, 388, 389; shrunk at 382, 384, 386).
The gallery's files and Word's saves stay on the share (CR-082 phase 0 section 2); only this script is committed."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), os.pardir, "CR-082-notes"))
import build_probes as bp  # noqa: E402
from build_phase4_step3_probes import fp_build  # noqa: E402
from build_phase8_open_probes import item  # noqa: E402
from build_cr090_radial_probes import WORDS, hub, replaced, variant, without  # noqa: E402
from build_cr090_radial2_probes import RULES, in_conn_tx  # noqa: E402

CONN = r'<dgm:forEach name="[^"]*" axis="self" ptType="parTrans">.*?</dgm:forEach>'
SP = '<dgm:constr type="sp" refType="w" refFor="ch" refForName="node" fact="0.3"/>'
NODE_W = '<dgm:constr type="w" for="ch" forName="node" refType="w" refFor="ch" refForName="centerShape" op="equ"/>'


def both(first, second):
    return lambda lay: second(first(lay))


def main():
    gallery, control, out = sys.argv[1:4]
    radial = bp.read_diagram(os.path.join(gallery, "basic-radial--hier5.docx"))
    assert radial["parts"]["layout"].count(SP) == 1 and radial["parts"]["layout"].count(NODE_W) == 1
    four = hub(radial, WORDS[:4])
    stock = item(radial, "Basic Radial, 4 spokes", four, 650, 385)
    noconn = variant(radial, "radial1-noconn", without(CONN))
    jobs = []

    jobs.append(("w01-U1-radial1-sweep", [stock] + [item(noconn, "Basic Radial with no connectors, 4 spokes", four, 650, 384 + i / 10)
                                                     for i in range(21)]))

    items = [stock]
    for tag, fact in (("sp1", "0.1"), ("sp2", "0.2"), ("sp4", "0.4"), ("sp5", "0.5")):
        v = variant(radial, "radial1-noconn-" + tag, both(without(CONN), replaced(SP, SP.replace('fact="0.3"', f'fact="{fact}"'))))
        items += [item(v, f"Basic Radial with no connectors, sp {fact} of a spoke, 4 spokes", four, 650, h) for h in (383, 384, 385, 386)]
    jobs.append(("w02-U1-radial1-sp", items))

    items = [stock]
    for n in (2, 3, 5, 6, 8):
        labels = (WORDS + ["Seven", "Eight"])[:n]
        items += [item(noconn, f"Basic Radial with no connectors, {n} spokes", hub(radial, labels), 650, h) for h in (384, 385, 386)]
    jobs.append(("w03-U1-radial1-count", items))

    items = [stock]
    for tag, fact in (("w08", "0.8"), ("w12", "1.2")):
        v = variant(radial, "radial1-noconn-" + tag, both(without(CONN), replaced(NODE_W, NODE_W.replace('op="equ"/>', f'op="equ" fact="{fact}"/>'))))
        items += [item(v, f"Basic Radial with no connectors, the spokes {fact} of the hub, 4 spokes", four, 650, h) for h in (383, 384, 385, 386)]
    jobs.append(("w04-U1-radial1-width", items))

    items = [stock]
    rules = (("rulew04", "connTx's w rule to 0.4", in_conn_tx([(RULES[0], RULES[0].replace('fact="0.8"', 'fact="0.4"'))])),
             ("rulew02", "connTx's w rule to 0.2", in_conn_tx([(RULES[0], RULES[0].replace('fact="0.8"', 'fact="0.2"'))])),
             ("ruleh05", "connTx's h rule to 0.5", in_conn_tx([(RULES[1], RULES[1].replace('fact="1"', 'fact="0.5"'))])),
             ("rulewonly", "connTx's w rule alone", in_conn_tx([(RULES[1], "")])),
             ("rulehonly", "connTx's h rule alone", in_conn_tx([(RULES[0], "")])))
    for tag, label, change in rules:
        v = variant(radial, "radial1-" + tag, change)
        items += [item(v, f"Basic Radial, {label}, 4 spokes", four, 650, h) for h in (380, 382, 384, 386, 388, 389)]
    jobs.append(("w05-U1-radial1-rules", items))

    n = fp_build(out, control, "cr090-radial3", jobs)
    print(f"staged cr090-radial3 ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
