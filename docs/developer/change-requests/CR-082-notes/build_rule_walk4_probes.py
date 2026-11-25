#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082, what round cr082-rulewalk3 left of the rule walk (phase 5 findings section 15; Jason 2026-11-25: "R13/R14";
run on his standing word for CR-082 rounds): one Word round, cr082-rulewalk4, every diagram with no cache. The
gallery's Basic Process ("Alpha", "Beta has a noticeably longer label than the others", "Gamma") unless said.

- rw13-alike  R13, the collapse's exception (section 15: not in a row scaled alike along, custScaleX equal and below
              1 and custScaleY equal): at pc3-tall's frame (432 x 200 pt), every node custScaleX 80 % with custScaleY
              90, 70 and 50 % (alike along, not the same both ways), and with custScaleY 90/70/50 % and 50/70/90 % node
              by node (custScaleX equal, custScaleY not); every node at X and Y 90 % and 70 % (the same both ways at
              other factors); node 2 alone, then node 1 alone, at X and Y 80 % among unscaled nodes; pc3-tall-01's
              edits (round cr082-scaleaxes's survey edits, every node scaled differently) at 150, 300 and 400 pt high.
- rw14-wide   R14, custScaleX above 1 (section 15: Word's size a point below the fit): the gallery's frame
              (650 x 400 pt), node 1 at custScaleX 120 and 150 %, the others "Beta" and "Gamma", node 1's label short
              enough to stay one line (4, 7 and 10 characters: the height alone decides) or a long word and "Beta"
              (the word 16 to 24 characters: the width alone decides, read from the PDF's break); four of those
              labels in unscaled nodes as wide as node 1 is drawn (frames 780 and 975 x 400 pt: is the shortfall the
              hand scale's or the box's?); and rw2-scaley-16 to -18's edits (every node custScaleX 120 %, custScaleY
              95, 90 and 85 %) at 432 x 200 and 650 x 400 pt, to read the drawn height.

What Word did: phase 5 findings section 16.

    python3 -I build_rule_walk4_probes.py <gallery>/docx <control.docx> <out>

The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_rule_walk_probes import EMU_PT, labelled, with_data  # noqa: E402

SET = "cr082-rulewalk4"
# round cr082-scaleaxes's survey edits (build_scale_axes_probes.py, pc3-tall-01)
SURVEY = ((84.418, 77.428), (76.417, 70.329), (77.173, 80.988))
SHORT = ("Iota", "Epsilon", "Alphabetic")
WORD = "Internationalisationalist"
LONG = tuple(WORD[:n] + " Beta" for n in (16, 18, 20, 22, 24))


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
    rw13 = [item("every node " + desc(X=80, Y=y), 432, 200, edits=every(X=80, Y=y)) for y in (90, 70, 50)]
    for ys in ((90, 70, 50), (50, 70, 90)):
        rw13.append(item("every node custScaleX 80%, custScaleY " + "/".join(f"{y:g}" for y in ys) + "% node by node",
                         432, 200, edits={i: scl(X=80, Y=y) for i, y in enumerate(ys)}))
    rw13 += [item("every node " + desc(X=s, Y=s), 432, 200, edits=every(X=s, Y=s)) for s in (90, 70)]
    rw13 += [item(f"node {i + 1} " + desc(X=80, Y=80), 432, 200, edits={i: scl(X=80, Y=80)}) for i in (1, 0)]
    survey = {i: scl(X=x, Y=y) for i, (x, y) in enumerate(SURVEY)}
    rw13 += [item("round cr082-scaleaxes's survey edits", 432, h, edits=survey) for h in (150, 300, 400)]
    jobs.append(("rw13-alike", rw13))

    rw14 = []
    for x in (120, 150):
        for label in SHORT + LONG:
            rw14.append(item(f"node 1 {desc(X=x)}, its label \"{label}\", the others one word", 650, 400,
                             edits={0: scl(X=x)}, labels=[label, "Beta", "Gamma"]))
    for w in (780, 975):
        for label in (SHORT[0], SHORT[2], LONG[1], LONG[3]):
            rw14.append(item(f"no edit, node 1's label \"{label}\", the others one word", w, 400,
                             labels=[label, "Beta", "Gamma"]))
    for w, h in ((432, 200), (650, 400)):
        for y in (95, 90, 85):
            rw14.append(item("every node " + desc(X=120, Y=y), w, h, edits=every(X=120, Y=y)))
    jobs.append(("rw14-wide", rw14))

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
