#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082, the text measure and other layouts after the rule walk (phase 5 findings section 19; Jason 2026-11-25: "let's
do R23 to R25"; run on his standing word for CR-082 rounds): one Word round, cr082-rulewalk8, every diagram with no
cache. The gallery's Basic Process ("Alpha", "Beta has a noticeably longer label than the others", "Gamma") unless said.

- rw23-punct  R23, trailing punctuation in Word's wrap (section 19: rw22-edge-02, "... the others.", is five lines at 18
              at the unscaled width in our measure, evidently four in Word's): every node custScaleX 80 % custScaleY
              79.75 % at 432 x 200 pt (as rw22) with the middle label as the gallery's ("others" at the margin) and with
              ".", ",", ":", ";", "!", "?" and ")" appended.
- rw23-plain  R23 unscaled: the middle label as the gallery's, with "." and with "," at 540 pt wide (rw22's unscaled
              width) and 250.784 (rw22's unscaled height), 300 and 400 pt high, where the walk's step follows the line
              count at 18.
- rw24-wide   R24, two below at custScaleX 2 and 3 (he3-process2-scale-03, sc3-process2-one-03, -05): node 1 at custScaleX
              200 % with "Internationalisation Beta" at 600 to 800 x 400 pt, and at 300 % at 650 to 950 x 400; the others
              one word.
- rw24-vproc  R24, rows scaled taller in Vertical Process (sc2-process2-y, sc4-process2-tall-12: two or three below), the
              gallery's labels: every node custScaleY 110 to 150 % at 650 x 400 and 650 x 600 pt; node 1 at custScaleX 200
              and 300 % at 650 x 600 and 800 x 400.
- rw25-ceil   R25, the size ceiling (gr2-every-y, gr4-x, sc5-process1: Word 56, 57, 58, 61 where ours is 58 to 65), every
              label "Ag": every node custScaleY 105, 110, 120 and 150 % and custScaleX 80, 85, 90 and 95 % at 600 x 400 and
              700 x 400 pt; unscaled at 600, 700, 750, 800 and 900 x 400.

What Word did: phase 5 findings section 20.

    python3 -I build_rule_walk8_probes.py <gallery>/docx <control.docx> <out>

The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_rule_walk_probes import EMU_PT, labelled, with_data  # noqa: E402
from build_rule_walk4_probes import WORD  # noqa: E402

SET = "cr082-rulewalk8"
TWENTY = WORD[:20] + " Beta"  # "Internationalisation Beta"
MID = "Beta has a noticeably longer label than the others"
PUNCT = ("", ".", ",", ":", ";", "!", "?", ")")
# rw22's frame (432 x 200 at custScaleX 80 % custScaleY 79.75 %) before the hand scales
RW22_UNSCALED = (432 / 0.8, 200 / 0.7975)


def main():
    gallery, control, out = sys.argv[1:4]
    pc = bp.read_diagram(os.path.join(gallery, "basic-process--flat3.docx"))
    vp = bp.read_diagram(os.path.join(gallery, "vertical-process--hier5.docx"))
    nc = {"cache": False}
    names = {id(pc): "Basic Process", id(vp): "Vertical Process"}

    def item(d, title, w, h, edits=None, labels=None):
        src = with_data(d, labelled(d, labels)) if labels else d
        data = p4.edited(src, edits) if edits else (src["parts"]["data"] if labels else None)
        dd = p4.sized(d, round(w * EMU_PT), round(h * EMU_PT))
        return (dd, f"{names[id(d)]}, {title}, {w:g} x {h:g} pt, no cache", dict(nc, data=data) if data else nc)

    def scl(**kv):
        return " ".join(f'custScale{k}="{round(v * 1000)}"' for k, v in kv.items())

    def desc(**kv):
        return " ".join(f"custScale{k} {v:g}%" for k, v in kv.items())

    def every(d, **kv):
        return {i: scl(**kv) for i in range(len(p4.node_ids(d["parts"]["data"])))}

    n_pc = len(p4.node_ids(pc["parts"]["data"]))
    ag = ["Ag"] * n_pc

    jobs = []
    jobs.append(("rw23-punct", [item(pc, f"every node {desc(X=80, Y=79.75)}, the middle label \"...the others{p}\"", 432, 200,
                                     edits=every(pc, X=80, Y=79.75), labels=[None, MID + p, None]) for p in PUNCT]))
    jobs.append(("rw23-plain", [item(pc, f"the middle label \"...the others{p}\"", RW22_UNSCALED[0], h, labels=[None, MID + p, None])
                                for h in (round(RW22_UNSCALED[1], 3), 300, 400) for p in ("", ".", ",")]))

    def one(d, x, w, h, labels=None):
        lab = f", its label \"{labels[0]}\", the others one word" if labels else ""
        return item(d, f"node 1 {desc(X=x)}{lab}", w, h, edits={0: scl(X=x)}, labels=labels)

    two = [TWENTY, "Beta", "Gamma"]
    jobs.append(("rw24-wide", [one(pc, 200, w, 400, two) for w in (600, 650, 700, 750, 800)]
                 + [one(pc, 300, w, 400, two) for w in (650, 750, 850, 950)]))
    jobs.append(("rw24-vproc", [item(vp, "every node " + desc(Y=y), 650, h, edits=every(vp, Y=y))
                                for h in (400, 600) for y in (110, 120, 130, 140, 150)]
                 + [one(vp, x, w, h) for (w, h) in ((650, 600), (800, 400)) for x in (200, 300)]))

    rw25 = [item(pc, f"every node {desc(**{a: p})}, every label Ag", w, 400, edits=every(pc, **{a: p}), labels=ag)
            for w in (600, 700) for a, p in (("Y", 105), ("Y", 110), ("Y", 120), ("Y", 150),
                                             ("X", 80), ("X", 85), ("X", 90), ("X", 95))]
    rw25 += [item(pc, "every label Ag", w, 400, labels=ag) for w in (600, 700, 750, 800, 900)]
    jobs.append(("rw25-ceil", rw25))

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
