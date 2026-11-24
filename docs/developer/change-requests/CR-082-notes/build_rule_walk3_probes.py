#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082, what round cr082-rulewalk2 left of the rule walk (phase 5 findings section 14; Jason 2026-11-25: "can we
prepare rounds R10 to R12 in parallel?"; run on his standing word for CR-082 rounds): one Word round, cr082-rulewalk3,
every diagram with no cache. The gallery's Basic Process ("Alpha", "Beta has a noticeably longer label than the
others", "Gamma") unless said.

- rw10-tall   R10, the tall-box shortfall (section 14: with the text in a scaled node Word stops at fewer steps than
              the unscaled search): every node custScaleY 80 % at 432 wide and frames 105 to 400 pt (where does k
              leave 4, and does it reach 16?); the same with custScaleX 80 % as well (rw6-05 took the full unscaled
              step at 200); node 2 at custScaleY 90 and 50 % at 120, 150, 200, 300, 400 and 600 pt (rw7-long's
              200/400 pair, repeated and continued).
- rw11-end    R11, the 32nd step: the middle label 21 words at 400 pt high and widths 99.5 to 95 % of 432 pt, so that
              15 pt's need crosses 2.453 to 2.5 times the base (rw8-end-03: 2.410 at 432).
- rw12-wide   R12, a node scaled wider: node 1 at custScaleX 150 and 120 % in the 650 x 400 deck, its label one line
              of 20 to 44 characters, the others one word, so that node 1's text sets the size (the first Word wraps,
              read from its PDF, gives its break width); and rw9's five-clause label in node 1, node 1 at
              custScaleX 100, 110, 120, 130 and 150 %.

What Word did: phase 5 findings section 15.

    python3 -I build_rule_walk3_probes.py <gallery>/docx <control.docx> <out>

The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_rule_walk_probes import EMU_PT, WORDS, labelled, with_data  # noqa: E402
from build_rule_walk2_probes import CLAUSES  # noqa: E402

SET = "cr082-rulewalk3"
LINE = "Alpha beta gamma delta epsilon zeta eta theta iota kappa lambda"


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

    def every(**kv):
        return {i: scl(**kv) for i in range(3)}

    def desc(**kv):
        return " ".join(f"custScale{k} {v:g}%" for k, v in kv.items())

    jobs = []
    tall = (105, 110, 115, 120, 125, 130, 140, 160, 200, 300, 400)
    rw10 = [item("every node " + desc(Y=80), 432, h, edits=every(Y=80)) for h in tall]
    rw10 += [item("every node " + desc(X=80, Y=80), 432, h, edits=every(X=80, Y=80)) for h in tall]
    rw10 += [item("node 2 " + desc(Y=y), 432, h, edits={1: scl(Y=y)}) for y in (90, 50) for h in (120, 150, 200, 300, 400, 600)]
    jobs.append(("rw10-tall", rw10))
    jobs.append(("rw11-end", [item(f"the middle label 21 words, {f:g}% wide", round(432 * f / 100, 3), 400,
                                   labels=[None, " ".join(WORDS[:21]), None])
                              for f in (99.5, 99, 98.5, 98, 97.5, 97, 96.5, 96, 95.5, 95)]))
    rw12 = []
    for x in (150, 120):
        for n in (20, 24, 28, 32, 36, 40, 44):
            label = LINE[:n].rstrip()
            rw12.append(item(f"node 1 {desc(X=x)}, its label {n} characters, the others one word", 650, 400,
                             edits={0: scl(X=x)}, labels=[label, "Beta", "Gamma"]))
    five = " ".join(CLAUSES)
    for x in (100, 110, 120, 130, 150):
        rw12.append(item(f"node 1 {desc(X=x)}, its label 5 clauses", 650, 400, edits={0: scl(X=x)} if x != 100 else None,
                         labels=[five, None, None]))
    jobs.append(("rw12-wide", rw12))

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
