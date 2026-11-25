#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082, what round cr082-rulewalk5 left of the rule walk (phase 5 findings section 17; Jason 2026-11-25: "do the
rounds covering R17 to R19"; run on his standing word for CR-082 rounds): one Word round, cr082-rulewalk6, every
diagram with no cache. The gallery's Basic Process ("Alpha", "Beta has a noticeably longer label than the others",
"Gamma") unless said.

- rw17-wide   R17, rows scaled wider and shorter: every node custScaleX 120 % at 650 x 400 pt with custScaleY 84, 83,
              81, 79, 77, 76, 74 and 73 % (where the unscaled height gives way to the drawn step, and a step to none);
              every node custScaleX 120 % custScaleY 90 % at 460, 500, 520, 560 and 580 x 200 pt (where, between 480's
              unscaled height at 11 steps and 540's drawn 2 steps, the unscaled height stops); the 480 x 200 deck at
              custScaleY 95 and 85 %.
- rw18-edge   R18, the redo's knife edge: every node custScaleX 80 % with custScaleY 79.6, 79.7, 79.8 and 79.9 % at
              432 x 200 pt (section 17's reading keeps the step at all four, "custScaleY at least custScaleX" at none).
- rw19-fit    R19, Word's font in a node scaled wider: node 1 at custScaleX 120 % with rw14-wide-07's label
              ("Internationalisational Beta", where Word's size equalled the fit) drawn 186 to 204 pt wide in 2 pt
              steps; "Internationalisation Beta" drawn 175 to 184 pt wide in 1 pt steps (where Word's 18 -> 19 falls
              against the fit's 19 -> 20 at 186); rw12-wide-10's deck (node 1 at custScaleX 120 %, a 28-character
              line; Word's size equal to the fit, bound by the height) at frames 640 to 660 pt wide.

What Word did: phase 5 findings section 18.

    python3 -I build_rule_walk6_probes.py <gallery>/docx <control.docx> <out>

The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_rule_walk_probes import EMU_PT, labelled, with_data  # noqa: E402
from build_rule_walk3_probes import LINE  # noqa: E402
from build_rule_walk4_probes import LONG  # noqa: E402
from build_rule_walk5_probes import NODE1, TWO  # noqa: E402

SET = "cr082-rulewalk6"
# rw14-wide-07's label: build_rule_walk4_probes's LONG, its fourth (the word 22 characters)
SEVEN = LONG[3]
# rw12-wide-10's label: build_rule_walk3_probes's LINE, 28 characters
TEN = LINE[:28].rstrip()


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
    rw17 = [item("every node " + desc(X=120, Y=y), 650, 400, edits=every(X=120, Y=y)) for y in (84, 83, 81, 79, 77, 76, 74, 73)]
    rw17 += [item("every node " + desc(X=120, Y=90), w, 200, edits=every(X=120, Y=90)) for w in (460, 500, 520, 560, 580)]
    rw17 += [item("every node " + desc(X=120, Y=y), 480, 200, edits=every(X=120, Y=y)) for y in (95, 85)]
    jobs.append(("rw17-wide", rw17))
    jobs.append(("rw18-edge", [item("every node " + desc(X=80, Y=y), 432, 200, edits=every(X=80, Y=y))
                               for y in (79.6, 79.7, 79.8, 79.9)]))

    rw19 = []
    for label, widths in ((SEVEN, range(186, 205, 2)), (TWO, range(175, 185))):
        for nw in widths:
            rw19.append(item(f"node 1 {desc(X=120)}, its label \"{label}\", the others one word, node 1 {nw} pt wide",
                             round(nw / NODE1, 3), 400, edits={0: scl(X=120)}, labels=[label, "Beta", "Gamma"]))
    for w in (640, 644, 648, 652, 656, 660):
        rw19.append(item(f"node 1 {desc(X=120)}, its label 28 characters, the others one word", w, 400,
                         edits={0: scl(X=120)}, labels=[TEN, "Beta", "Gamma"]))
    jobs.append(("rw19-fit", rw19))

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
