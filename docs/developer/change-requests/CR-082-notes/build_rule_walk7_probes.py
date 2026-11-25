#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082, what round cr082-rulewalk6 left of the rule walk (phase 5 findings section 18; Jason 2026-11-25: "do the
rounds covering R20 to R22"; run on his standing word for CR-082 rounds): one Word round, cr082-rulewalk7, every
diagram with no cache. The gallery's Basic Process ("Alpha", "Beta has a noticeably longer label than the others",
"Gamma") unless said.

- rw20-font   R20, Word's font in a node scaled wider (section 18: never 18, a point below the fit but where the fit
              is 19 and mostly 23; the size, or the lines?): node 1 at custScaleX 120 % with "Internationalisati Beta"
              (rw14-wide-05: the fit 23, bound by the width) drawn 186 to 204 pt wide in 2 pt steps, so that the fit runs
              22 to 24; node 1 at custScaleX 120 % with rw12-wide-10's 28-character line (three lines) in frames 650 pt
              wide and 70 to 90 pt high, so that the fit is bound by the height near 19; node 1 at custScaleX 150 % with
              "Internationalisationalis Beta" (rw14-wide-16: the fit 20) drawn 206 to 230 pt wide in 3 pt steps (the
              fit 18 to 20); node 1 at custScaleX 110 % with "Internationalisati Beta" drawn 188 to 200 pt wide in 3 pt
              steps (the fit near 23).
- rw21-wide   R21, the unscaled height's mechanism: every node custScaleX 120 % at 700 x 400 pt with custScaleY 98, 96,
              94, 92 and 90 %, and at 720 x 400 with 95 % (the walk's box holding 18 ungrown); every node custScaleX
              150 % custScaleY 90 % at 440, 480, 520, 560, 600 and 650 x 200 pt (the walk for 12: does the drawn box
              holding more than the walk's box still decide, the font a point below?).
- rw22-edge   R22, the redo's knife edge: every node custScaleX 80 % custScaleY 79.75 % at 432 x 200 pt with the middle
              label as the gallery's, a character longer ("... the others."), a character shorter ("... the other") and
              two shorter ("... the othe"): does the switch follow the text's height at 18, or the scale?

What Word did: phase 5 findings section 19.

    python3 -I build_rule_walk7_probes.py <gallery>/docx <control.docx> <out>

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
from build_rule_walk5_probes import NODE1  # noqa: E402

SET = "cr082-rulewalk7"
EIGHTEEN = LONG[1]  # "Internationalisati Beta", rw14-wide-05's label
LONGEST = LONG[4]  # "Internationalisationalis Beta", rw14-wide-16's label
TEN = LINE[:28].rstrip()  # rw12-wide-10's label
MID = "Beta has a noticeably longer label than the others"
# node 1's drawn width over the frame's in Basic Process with node 1 at custScaleX 150 % and 110 %
# (rw14-wide-09: 226.611 of 650; rw16-fit-26: 183.289 of 650)
NODE1_150 = 226.611 / 650
NODE1_110 = 183.289 / 650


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

    def wide(x, ratio, label, nw):
        return item(f"node 1 {desc(X=x)}, its label \"{label}\", the others one word, node 1 {nw} pt wide",
                    round(nw / ratio, 3), 400, edits={0: scl(X=x)}, labels=[label, "Beta", "Gamma"])

    jobs = []
    rw20 = [wide(120, NODE1, EIGHTEEN, nw) for nw in range(186, 205, 2)]
    rw20 += [item(f"node 1 {desc(X=120)}, its label 28 characters, the others one word", 650, h,
                  edits={0: scl(X=120)}, labels=[TEN, "Beta", "Gamma"]) for h in (70, 74, 78, 82, 86, 90)]
    rw20 += [wide(150, NODE1_150, LONGEST, nw) for nw in range(206, 231, 3)]
    rw20 += [wide(110, NODE1_110, EIGHTEEN, nw) for nw in range(188, 201, 3)]
    jobs.append(("rw20-font", rw20))

    rw21 = [item("every node " + desc(X=120, Y=y), 700, 400, edits=every(X=120, Y=y)) for y in (98, 96, 94, 92, 90)]
    rw21.append(item("every node " + desc(X=120, Y=95), 720, 400, edits=every(X=120, Y=95)))
    rw21 += [item("every node " + desc(X=150, Y=90), w, 200, edits=every(X=150, Y=90)) for w in (440, 480, 520, 560, 600, 650)]
    jobs.append(("rw21-wide", rw21))

    jobs.append(("rw22-edge", [item(f"every node {desc(X=80, Y=79.75)}, the middle label \"...{mid[-12:]}\"", 432, 200,
                                    edits=every(X=80, Y=79.75), labels=[None, mid, None])
                               for mid in (MID, MID + ".", MID[:-1], MID[:-2])]))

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
