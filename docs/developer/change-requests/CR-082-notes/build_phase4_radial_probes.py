#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, the radial's open questions (findings section 13.11; Jason 2026-11-19: "stage the Word round for
the radial residue and hub move"): one Word round, cr082-radial, every diagram with no cache, so that Word lays each
out at open and caches it.

    python3 -I build_phase4_radial_probes.py <gallery>/docx <control.docx> <staging-dir> [cycle | list]

With list, round cr082-radiallist (findings section 13.21; Jason 2026-11-23: "Radial List's sizes", "Stage a round"):
the gallery's one sample (3 spokes) leaves the ring's radius 38 pt beyond what its constraints explain, its spoke
composites' content (0.4 + 0.04 + 0.6) wider than their stated width, and the arc per spoke count unseen:
- k1-spokes     Radial List with 1 to 5 spokes, each with a child (its text beside it), at 650 x 400 pt;
                the same without children; the gallery's data (its control);
- k2-frames     3 spokes with children at 500 x 500, 900 x 300 and 400 x 650 pt, 4 at 500 x 500.

With cycle, round cr082-radialcycle instead (findings section 13.20; Jason 2026-11-23: "three-spoke Radial Cycle",
"Stage a round"): Radial Cycle with 2 and 4 spokes is right; with 3 Word fits the drawing to taller bounds (it fills
94.6 % of the frame's height), with 6 its ring is 4 pt larger than the radial rule:
- g1-spokes     Radial Cycle with 2 to 10 spokes (short labels) at 650 x 400 pt;
- g2-frames     3 and 6 spokes at 500 x 500, 900 x 300 and 400 x 650 pt; 3 spokes with long labels.

The residue: Basic Radial's items are, in four caches, 127/128 of the size on lin's bisection grid, and in three on
the grid; what selects it isn't known. The jobs vary what differs between those caches:
- r1-spokes    Basic Radial, 2 to 8 spokes with short labels at the gallery's frame (650 x 400 pt); 3 spokes with
               long labels (whether the text decides it); the gallery's data (its control).
- r2-frames    3 spokes at five other frames, 4 spokes at the gallery's and at the two survey frames that came out
               on the grid and off it (432 x 410.62, 174.75 x 132), 8 spokes at the survey's 432 x 432.
- r3-cycle     Radial Cycle (hub and spokes 0.7 of it), 2, 3, 4 and 6 spokes; its gallery flat3 data (on the grid).
The hub move (cr082-moves m4-08: custLinFactNeighborX 30% moved the hub 105.02 = 0.3 x 2r = 0.78 of its width):
- r4-hub       Basic Radial's gallery data, the hub's custLinFactNeighborX 10, 30, 50, -30 %, NeighborY 30, -30 %,
               custLinFactX and Y 30 %; NeighborX 30 % with the ring's radius changed alone (every spoke
               custRadScaleRad 80 %), with the hub's width changed alone (its custScaleX 150 %), and in a square
               frame.
The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import count, fp_build, pct, pres_edited, tree  # noqa: E402

EMU_PT = 12700


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    nc = {"cache": False}
    radial = read("basic-radial--hier5")
    rcycle, rcycle3 = read("radial-cycle--hier5"), read("radial-cycle--flat3")

    def spokes(n, label=lambda i: f"Spoke {i}"):
        return [("Hub", [(label(i), []) for i in range(1, n + 1)])]

    def frame(d, w, h):
        return p4.sized(d, round(w * EMU_PT), round(h * EMU_PT))

    def gen(d, n, title, w=650, h=400, label=lambda i: f"Spoke {i}"):
        return (frame(d, w, h), f"{title}, {n} spokes, {w:g} x {h:g} pt, no cache", dict(nc, data=tree(d, spokes(n, label))))

    if sys.argv[4:] == ["list"]:
        rlist = read("radial-list--hier5")

        def lst(n, kids, w=650, h=400):
            spec = [(f"Spoke {i}", [(f"Detail {i}", [])] if kids else []) for i in range(1, n + 1)]
            title = f"Radial List, {n} spokes{' with children' if kids else ''}, {w:g} x {h:g} pt, no cache"
            return (frame(rlist, w, h), title, dict(nc, data=tree(rlist, spec)))
        jobs = [("k1-spokes", [(rlist, "Radial List, the gallery's data, no cache", nc)]
                 + [lst(n, True) for n in range(1, 6)] + [lst(n, False) for n in range(1, 6)]),
                ("k2-frames", [lst(3, True, w, h) for w, h in ((500, 500), (900, 300), (400, 650))]
                 + [lst(4, True, 500, 500)])]
        n = fp_build(out, control, "cr082-radiallist", jobs)
        print(f"staged cr082-radiallist ({len(jobs)} jobs, {n} diagrams), with its control")
        return
    if sys.argv[4:] == ["cycle"]:
        jobs = [("g1-spokes", [gen(rcycle, n, "Radial Cycle") for n in range(2, 11)]),
                ("g2-frames", [gen(rcycle, n, "Radial Cycle", w, h) for n in (3, 6) for w, h in ((500, 500), (900, 300),
                                                                                                (400, 650))]
                 + [gen(rcycle, 3, "Radial Cycle, long labels", label=lambda i: f"Spoke {i} has a much longer label")])]
        n = fp_build(out, control, "cr082-radialcycle", jobs)
        print(f"staged cr082-radialcycle ({len(jobs)} jobs, {n} diagrams), with its control")
        return
    jobs = [("r1-spokes",
             [(radial, "Basic Radial, the gallery's data, no cache", nc)]
             + [gen(radial, n, "Basic Radial") for n in range(2, 9)]
             + [gen(radial, 3, "Basic Radial, long labels", label=lambda i: f"Spoke {i} has a much longer label")])]
    jobs.append(("r2-frames",
                 [gen(radial, 3, "Basic Radial", w, h) for w, h in ((400, 400), (400, 650), (432, 410.62), (300, 200),
                                                                     (900, 300))]
                 + [gen(radial, 4, "Basic Radial", w, h) for w, h in ((650, 400), (432, 410.62), (174.75, 132))]
                 + [gen(radial, 8, "Basic Radial", 432, 432)]))
    jobs.append(("r3-cycle",
                 [(rcycle3, "Radial Cycle, the gallery's flat3 data, no cache", nc)]
                 + [gen(rcycle, n, "Radial Cycle") for n in (2, 3, 4, 6)]))

    def hub(edits, title, d=radial):
        data = d["parts"]["data"]
        for name, e in edits.items():
            data = pres_edited(dict(d, parts=dict(d["parts"], data=data)), name, e)
        return (d, f"Basic Radial, {title}, no cache", dict(nc, data=data))

    X = lambda p: pct("custLinFactNeighborX", p)  # noqa: E731
    Y = lambda p: pct("custLinFactNeighborY", p)  # noqa: E731
    every = {i: pct("custRadScaleRad", 80) for i in range(count(radial, "node"))}
    jobs.append(("r4-hub",
                 [(radial, "Basic Radial, the gallery's data, no cache", nc)]
                 + [hub({"centerShape": {0: X(p)}}, f"the hub custLinFactNeighborX {p}%") for p in (10, 30, 50, -30)]
                 + [hub({"centerShape": {0: Y(p)}}, f"the hub custLinFactNeighborY {p}%") for p in (30, -30)]
                 + [hub({"centerShape": {0: pct("custLinFactX", 30)}}, "the hub custLinFactX 30%"),
                    hub({"centerShape": {0: pct("custLinFactY", 30)}}, "the hub custLinFactY 30%"),
                    hub({"node": every, "centerShape": {0: X(30)}},
                        "every spoke custRadScaleRad 80%, the hub custLinFactNeighborX 30%"),
                    hub({"node": every}, "every spoke custRadScaleRad 80%"),
                    hub({"centerShape": {0: pct("custScaleX", 150) + " " + X(30)}},
                        "the hub custScaleX 150% and custLinFactNeighborX 30%"),
                    hub({"centerShape": {0: pct("custScaleX", 150)}}, "the hub custScaleX 150%")]
                 + [(frame(radial, 400, 400), "Basic Radial, the hub custLinFactNeighborX 30%, 400 x 400 pt, no cache",
                     dict(nc, data=pres_edited(radial, "centerShape", {0: X(30)}))),
                    (frame(radial, 400, 400), "Basic Radial, the gallery's data, 400 x 400 pt, no cache", nc)]))
    n = fp_build(out, control, "cr082-radial", jobs)
    print(f"staged cr082-radial ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
