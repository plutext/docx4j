#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-090 phase 1, the fourth Basic Radial round (CR-090-notes/phase1-findings.md section 10, U1 / U1b): one Word round,
cr090-radial4, every diagram with no cache: the fine structure of Word's fit. Round cr090-radial3 found the ring's
radius to be the exact fit's plus an offset that holds for 0.3 to 0.5 pt of frame height and then changes, twice with
the item's grid size unchanged (between 384.3 and 384.4 pt, and between 385.6 and 385.7 pt, by +92 EMU each time), and
the label's size rules to switch on one more pass that moves the radius 0.001307 of the item out or, past 0.002579 of
it, back. This round steps the frame by 0.01 pt (127 EMU) across those two changes, with and without the label, and
tests two things the models disagree on: a period of 1.3 pt in the changes, and whether the structure scales with the
frame. The models, and each one's prediction for every probe, are in radial4-design.md, written before the
round ran. Purpose-built content (4 spokes of one word), nothing hand-edited.

    python3 -I build_cr090_radial4_probes.py <gallery>/docx <control.docx> <staging-dir>

Each job's first diagram is the stock layout at 650 x 385 with 4 spokes.
- x01-U1-radial1-emu   the control on the extent: no connectors (urn:docx4j.org/cr090/radial1-noconn) at 650 x 384.30
  pt and at 1, 2 and 64 EMU more: whether Word keeps an extent to the EMU and lays out from it.
- x02-U1-radial1-fine1   no connectors, 650 x 384.30 to 384.45 in 0.01 pt steps.
- x03-U1-radial1-fine2   no connectors, 650 x 385.60 to 385.75 in 0.01 pt steps.
- x04-U1-radial1-stock1  the stock layout at x02's sixteen frames.
- x05-U1-radial1-stock2  the stock layout at x03's sixteen frames.
- x06-U1-radial1-period  no connectors, 650 x 383.00 to 383.10 and 386.90 to 387.00 in 0.01 pt steps: one period
  (1.3 pt) either side of the two known changes.
- x07-U1-radial1-half    no connectors at half the size: 325 x 192.15 to 192.23 in 0.01 pt steps (x02's proportions at
  every other frame).
The gallery's files and Word's saves stay on the share (CR-082 phase 0 section 2); only this script is committed."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), os.pardir, "CR-082-notes"))
import build_probes as bp  # noqa: E402
from build_phase4_step3_probes import fp_build  # noqa: E402
from build_phase8_open_probes import item  # noqa: E402
from build_cr090_radial_probes import WORDS, hub, variant, without  # noqa: E402
from build_cr090_radial3_probes import CONN  # noqa: E402

EMU_PT = 12700


def hundredths(first, count, step=1):
    """count frame heights in points from first (in hundredths of a point), step hundredths apart: exact in EMU."""
    return [(first + i * step) / 100 for i in range(count)]


def main():
    gallery, control, out = sys.argv[1:4]
    radial = bp.read_diagram(os.path.join(gallery, "basic-radial--hier5.docx"))
    four = hub(radial, WORDS[:4])
    stock = item(radial, "Basic Radial, 4 spokes", four, 650, 385)
    noconn = variant(radial, "radial1-noconn", without(CONN))
    bare = lambda w, h: item(noconn, "Basic Radial with no connectors, 4 spokes", four, w, h)  # noqa: E731
    full = lambda w, h: item(radial, "Basic Radial, 4 spokes", four, w, h)  # noqa: E731
    for h in hundredths(38430, 16) + hundredths(38560, 16) + hundredths(38300, 11) + hundredths(38690, 11) + hundredths(19215, 9):
        assert abs(h * EMU_PT - round(h * EMU_PT)) < 1e-6, h
    jobs = [
        ("x01-U1-radial1-emu", [stock] + [bare(650, 384.30 + n / EMU_PT) for n in (0, 1, 2, 64)]),
        ("x02-U1-radial1-fine1", [stock] + [bare(650, h) for h in hundredths(38430, 16)]),
        ("x03-U1-radial1-fine2", [stock] + [bare(650, h) for h in hundredths(38560, 16)]),
        ("x04-U1-radial1-stock1", [stock] + [full(650, h) for h in hundredths(38430, 16)]),
        ("x05-U1-radial1-stock2", [stock] + [full(650, h) for h in hundredths(38560, 16)]),
        ("x06-U1-radial1-period", [stock] + [bare(650, h) for h in hundredths(38300, 11) + hundredths(38690, 11)]),
        ("x07-U1-radial1-half", [stock] + [bare(325, h) for h in hundredths(19215, 9)]),
    ]
    n = fp_build(out, control, "cr090-radial4", jobs)
    print(f"staged cr090-radial4 ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
