#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, the radial's size residue (findings section 13.13; Jason 2026-11-19: "let's do another word round
on the residue"): one Word round, cr082-radial2, every diagram with no cache, so that Word lays each out at open.
With the argument radius, round cr082-radial3 instead (findings section 13.14; Jason 2026-11-19: "do the Word round
to settle the radius: 4 spokes, 650 pt wide, heights 380 to 390 pt in 0.5 pt steps (21 probes)"): whether stage
one's ring radius steps on a grid of its own or follows the frame.

    python3 -I build_phase4_radial2_probes.py <gallery>/docx <control.docx> <staging-dir> [radius]

Word's Basic Radial item size is, against the port's (the bisection grid of the exact fit), one grid step below
it, on it, or 127/128 of it; the 127/128 drawings fill their limiting side 0.992 where the others fill 0.998-0.999,
so it looks like a second shrink after the fit, with no trigger found. A sweep of the frame shows where it flips:
- s1-four      4 spokes (short labels) at 650 x H, H 380 to 420 pt in 2.5 pt steps (height-limited throughout).
- s2-three     3 spokes at 650 x H, H 395 to 405 pt in 1 pt steps (the gallery's 400 is 127/128).
- s3-scale     4 spokes at 174.75 x 132 pt (127/128 in round cr082-radial) scaled 1, 1.5, 2, 2.5, 3, 4 times:
               whether the frame's size or its proportion decides.
The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import fp_build, tree  # noqa: E402

EMU_PT = 12700


def main():
    gallery, control, out = sys.argv[1:4]
    radial = bp.read_diagram(os.path.join(gallery, "basic-radial--hier5.docx"))
    nc = {"cache": False}

    def gen(n, w, h):
        d = p4.sized(radial, round(w * EMU_PT), round(h * EMU_PT))
        data = tree(radial, [("Hub", [(f"Spoke {i}", []) for i in range(1, n + 1)])])
        return (d, f"Basic Radial, {n} spokes, {w:g} x {h:g} pt, no cache", dict(nc, data=data))

    if sys.argv[4:] == ["radius"]:
        jobs = [("t1-radius", [gen(4, 650, 380 + 0.5 * i) for i in range(21)])]
        n = fp_build(out, control, "cr082-radial3", jobs)
        print(f"staged cr082-radial3 ({len(jobs)} job, {n} diagrams), with its control")
        return
    jobs = [("s1-four", [gen(4, 650, 380 + 2.5 * i) for i in range(17)]),
            ("s2-three", [gen(3, 650, 395 + i) for i in range(11)]),
            ("s3-scale", [gen(4, 174.75 * k, 132 * k) for k in (1, 1.5, 2, 2.5, 3, 4)])]
    n = fp_build(out, control, "cr082-radial2", jobs)
    print(f"staged cr082-radial2 ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
