#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082, what round cr082-rulewalk left of the rule walk (phase 5 findings section 13; Jason 2026-11-25: "do the
rounds covering R6 to R9"; run on his standing word for CR-082 rounds): one Word round, cr082-rulewalk2, every diagram
with no cache. The gallery's Basic Process ("Alpha", "Beta has a noticeably longer label than the others", "Gamma")
unless said; pc1 = 432 x 73.0141 pt.

- rw6-scaled  R6, rows hand-scaled below 1 across, every node alike (section 13's fitted clauses):
              (i) 650 x 400, custScaleY 89, 88, 87, 86 % (18 pt needs exactly two steps near 88): is two taken?
              (ii) pc3-tall-02 (432 x 200, custScaleX and Y 80 %) with the middle label 9 (its own), 10, 11, 12, 14
              words: is the band's top still taken in full, and 18 only at one step?
              (iii) pc1-04 (custScaleY 80 % at 432 wide) at frames 76, 80, 90, 100, 120, 150 pt: when does the single
              step the box allows become the full growth?
              (iv) he2-04 (custScaleY 80 % at 468 pt wide) at frames 64.8, 66, 70, 73 pt: the 0.6 x drawn width gate.
- rw7-mixed   R7, one node hand-scaled among unscaled ones, at pc1 and 432 x 100: the long label in node 1 or 3 with
              node 1 at custScaleY 95 or 50 %; the gallery's labels with node 3 scaled (the scaled node not the first);
              nodes 1 and 3 scaled 95 and 50 %, and 50 and 95 %.
- rw7-long    R7, node 2 (the long label) at custScaleY 90 and 50 %, frames 73.0141, 100, 200, 400 pt (rw4-05's series).
- rw7-along   R7, the lin's 1023/1024 step: node 3 at custScaleX 90 % alone, at 432 x 73.0141, 80 and 200 pt.
- rw8-end     R8, the range's end: the middle label 19 to 25 words at 432 x 400 pt (15 pt needing 2.41 to 2.6 times
              the base): is the 32nd step taken?
- rw9-wide    R9, a node hand-scaled wider: node 1's label 1 to 5 clauses long, node 1 at custScaleX 100, 120 and 150 %,
              at 650 x 400 pt: Word's text box (txXfrm) and font in a node scaled wider.

What Word did: phase 5 findings section 14.

    python3 -I build_rule_walk2_probes.py <gallery>/docx <control.docx> <out>

The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_rule_walk_probes import EMU_PT, PC1, WORDS, labelled, with_data  # noqa: E402

SET = "cr082-rulewalk2"
LONG = " ".join(WORDS[:9])
CLAUSES = ["Alpha", "and then beta", "and then gamma", "and then delta", "and then epsilon"]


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
    rw6 = [item("every node " + desc(Y=y), 650, 400, edits=every(Y=y)) for y in (89, 88, 87, 86)]
    rw6 += [item(f"every node {desc(X=80, Y=80)}, the middle label {n} words", 432, 200, edits=every(X=80, Y=80),
                 labels=None if n == 9 else [None, " ".join(WORDS[:n]), None]) for n in (9, 10, 11, 12, 14)]
    rw6 += [item("every node " + desc(Y=80), PC1[0], h, edits=every(Y=80)) for h in (76, 80, 90, 100, 120, 150)]
    rw6 += [item("every node " + desc(Y=80), 468, h, edits=every(Y=80)) for h in (64.8, 66, 70, 73)]
    jobs.append(("rw6-scaled", rw6))

    rw7 = []
    for h in (PC1[1], 100):
        for where, labels in (("node 1", [LONG, "Alpha", "Gamma"]), ("node 3", ["Alpha", "Gamma", LONG])):
            for y in (95, 50):
                rw7.append(item(f"the long label in {where}, node 1 {desc(Y=y)}", PC1[0], h, edits={0: scl(Y=y)},
                                labels=labels))
        for y in (95, 50):
            rw7.append(item(f"node 3 {desc(Y=y)}", PC1[0], h, edits={2: scl(Y=y)}))
        for y1, y3 in ((95, 50), (50, 95)):
            rw7.append(item(f"node 1 {desc(Y=y1)}, node 3 {desc(Y=y3)}", PC1[0], h, edits={0: scl(Y=y1), 2: scl(Y=y3)}))
    jobs.append(("rw7-mixed", rw7))
    jobs.append(("rw7-long", [item(f"node 2 {desc(Y=y)}", PC1[0], h, edits={1: scl(Y=y)})
                              for h in (PC1[1], 100, 200, 400) for y in (90, 50)]))
    jobs.append(("rw7-along", [item("node 3 " + desc(X=90), PC1[0], h, edits={2: scl(X=90)}) for h in (PC1[1], 80, 200)]))
    jobs.append(("rw8-end", [item(f"the middle label {n} words", PC1[0], 400, labels=[None, " ".join(WORDS[:n]), None])
                             for n in (19, 20, 21, 22, 23, 24, 25)]))
    rw9 = []
    for x in (100, 120, 150):
        for n in range(1, len(CLAUSES) + 1):
            label = " ".join(CLAUSES[:n])
            rw9.append(item(f"node 1 {desc(X=x)}, its label {n} clauses", 650, 400,
                            edits={0: scl(X=x)} if x != 100 else None, labels=[label, None, None]))
    jobs.append(("rw9-wide", rw9))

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
