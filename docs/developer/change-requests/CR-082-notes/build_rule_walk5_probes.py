#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082, what round cr082-rulewalk4 left of the rule walk (phase 5 findings section 16; Jason 2026-11-25: "do the
rounds covering R15 and R16"; run on his standing word for CR-082 rounds): one Word round, cr082-rulewalk5, every
diagram with no cache. The gallery's Basic Process ("Alpha", "Beta has a noticeably longer label than the others",
"Gamma") unless said.

- rw15-band   R15, the collapse's exception and the node scaled wider: every node custScaleX 80 % with custScaleY
              77.5, 78, 79 and 79.5 % at 432 x 200 pt (the step kept where the drawn box holds floor(18 x 0.8) = 14,
              from 77.34 %, or where custScaleY is at least custScaleX, from 80 %?); every node custScaleX 120 %
              custScaleY 90 % at 400, 480, 540 and 600 x 200 pt (is the step 18 / 1.2 = 15 pt's at each unscaled width?)
              and at 650 x 300 and 800 x 400 pt (the unscaled height at other frames); node 1 alone at custScaleX 120 and
              150 % with custScaleY 90 % at 650 x 400 (the unscaled height in a mixed row); every node custScaleX 120 %
              with custScaleY 82, 78 and 72 % at 650 x 400 (rw2-scaley-19's deck: the step Word takes there).
- rw16-fit    R16, Word's font in a node scaled wider, a point below the fit: node 1 at custScaleX 120 % with the
              label "Internationalisation Beta" (rw14-wide-06: Word 19 where 20 fits), the frame 616.667 to 666.667 pt
              wide so that node 1 is drawn 185 to 200 pt wide in 1 pt steps (the margin at the size above runs through
              0 to 10 pt: does Word's refusal follow the margin?), and "Alphabetic" (rw14-wide-03: Word 34 where 35
              fits) at node widths 188 to 202 pt in 2 pt steps; "Internationalisation Beta" in node 1 at custScaleX
              105, 110, 130 and 150 % at 650 x 400 (does the shortfall grow with the scale?); the same label in node 2,
              unscaled, beside node 1 at custScaleX 120 and 150 % holding "Iota", and with no node scaled (is the
              shortfall the node's or the row's?).

What Word did: phase 5 findings section 17.

    python3 -I build_rule_walk5_probes.py <gallery>/docx <control.docx> <out>

The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_rule_walk_probes import EMU_PT, labelled, with_data  # noqa: E402

SET = "cr082-rulewalk5"
TWO = "Internationalisation Beta"
ONE = "Alphabetic"
# node 1's drawn width over the frame's in Basic Process with node 1 at custScaleX 120 % (rw14-wide: 195 of 650)
NODE1 = 195 / 650


def main():
    gallery, control, out = sys.argv[1:4]
    pc = bp.read_diagram(os.path.join(gallery, "basic-process--flat3.docx"))
    nc = {"cache": False}
    B = "Basic Process"

    def item(title, w, h, edits=None, labels=None):
        src = with_data(pc, labelled(pc, labels)) if labels else pc
        data = p4.edited(src, edits) if edits else (src["parts"]["data"] if labels else None)
        dd = p4.sized(pc, round(w * EMU_PT), round(h * EMU_PT))
        return (dd, f"{B}, {title}, {w:g} x {h:g} pt, no cache", dict(nc, data=data) if data else nc)

    def scl(**kv):
        return " ".join(f'custScale{k}="{round(v * 1000)}"' for k, v in kv.items())

    def desc(**kv):
        return " ".join(f"custScale{k} {v:g}%" for k, v in kv.items())

    def every(**kv):
        return {i: scl(**kv) for i in range(3)}

    jobs = []
    rw15 = [item("every node " + desc(X=80, Y=y), 432, 200, edits=every(X=80, Y=y)) for y in (77.5, 78, 79, 79.5)]
    rw15 += [item("every node " + desc(X=120, Y=90), w, h, edits=every(X=120, Y=90))
             for w, h in ((400, 200), (480, 200), (540, 200), (600, 200), (650, 300), (800, 400))]
    rw15 += [item("node 1 " + desc(X=x, Y=90), 650, 400, edits={0: scl(X=x, Y=90)}) for x in (120, 150)]
    rw15 += [item("every node " + desc(X=120, Y=y), 650, 400, edits=every(X=120, Y=y)) for y in (82, 78, 72)]
    jobs.append(("rw15-band", rw15))

    rw16 = []
    for label, widths in ((TWO, range(185, 201)), (ONE, range(188, 203, 2))):
        for nw in widths:
            rw16.append(item(f"node 1 {desc(X=120)}, its label \"{label}\", the others one word, node 1 {nw} pt wide",
                             round(nw / NODE1, 3), 400, edits={0: scl(X=120)}, labels=[label, "Beta", "Gamma"]))
    for x in (105, 110, 130, 150):
        rw16.append(item(f"node 1 {desc(X=x)}, its label \"{TWO}\", the others one word", 650, 400,
                         edits={0: scl(X=x)}, labels=[TWO, "Beta", "Gamma"]))
    for x in (120, 150):
        rw16.append(item(f"node 1 {desc(X=x)}, its label \"Iota\", node 2's \"{TWO}\"", 650, 400,
                         edits={0: scl(X=x)}, labels=["Iota", TWO, "Gamma"]))
    rw16.append(item(f"no edit, node 1's label \"Iota\", node 2's \"{TWO}\"", 650, 400, labels=["Iota", TWO, "Gamma"]))
    jobs.append(("rw16-fit", rw16))

    root_dir = os.path.join(out, SET)
    os.makedirs(root_dir)
    n = 0
    for stem, items in jobs:
        f = os.path.join(root_dir, stem)
        os.makedirs(f)
        bp.diagrams_doc(os.path.join(f, stem + ".docx"), stem, items)
        bp.job(f, stem)
        n += len(items)
    p4.stage(out, SET, [s for s, _ in jobs])
    ctl = []
    for k in ("a", "b"):
        s = f"{SET}-mu-control-{k}"
        c = os.path.join(out, SET + "-control", s)
        os.makedirs(c)
        shutil.copyfile(control, os.path.join(c, "mu-00-control.docx"))
        with open(os.path.join(c, "job.json"), "w") as fh_:
            json.dump({"verb": "save", "input": "mu-00-control.docx", "formats": ["docx", "pdf"], "timeoutSeconds": 120}, fh_)
        ctl.append(s)
    p4.stage(out, SET + "-control", ctl)
    print(f"staged {SET} ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
