#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082, the open points of Basic Process's rule walk (phase 5 findings section 12; Jason 2026-11-25: "do the rounds
covering R1 to R5"; run on his standing word for CR-082 rounds): one Word round, cr082-rulewalk, every diagram with no
cache, so that Word lays each out at open and caches it. The gallery's Basic Process (process1: "Alpha", "Beta has a
noticeably longer label than the others", "Gamma") unless said; pc1 = 432 x 73.0141 pt (the survey's frame).

- rw1-frames  R1, the fallback when the frame refuses the band's target: pc1-01 (no edit; Word took one step, k = 1,
              where the band's top, 15 pt, needs k = 4) at 432 wide and frames 73.0141 to 200 pt high, so that the
              frame allows k = 1, 2, 3, 4, 5, 6 and any: one step, or the most the frame allows.
- rw2-scaley  R2, custScaleY < 1 in a tall frame: the gallery's frame (650 x 400 pt), every node custScaleY 100, 95,
              90, 85, 80 (he1-10), 75, 70 %; the same with every node custScaleX 80 % and with custScaleX 120 %.
- rw2-knife   R2, pc1-10 (every node custScaleX 120 % custScaleY 80 % at pc1, on a 12 pt line-break knife edge) at
              widths 98, 99, 100, 101, 102 % of 432 pt, and the same nodes with custScaleY 100 %.
- rw3-band    R3, the band past the cap with custScaleY = 1: the middle label lengthened in steps (9 to 40 words) at
              432 x 200 and 432 x 400 pt: how far k goes (Word took k = 13 = 1.609 in cr082-lin) when the band's top
              needs more than 1.5.
- rw4-mixed   R4, one node Y-scaled among unscaled ones (pc1-14: node 1 custScaleY 77.428 %; the unscaled nodes
              filled the frame, the lin one step lower): node 1 custScaleY 95, 90, 77.428, 50 % at frames 73.0141, 100,
              200 pt; node 2 custScaleY 77.428 % at the same three.
- rw5-vproc   R5, Vertical Process (process2: primFontSz 18, w fact 4, primFontSz 5; w = 1.8 h): five one-line labels
              (the survey's s82-2aa7dd53a6-01's, every label 2, 12, 18, 26 characters, labels of increasing length,
              the gallery's) and one three-line label at that survey's frame (356.25 x 159 pt) and twice as tall.

What Word did: phase 5 findings section 13.

    python3 -I build_rule_walk_probes.py <gallery>/docx <control.docx> <out> <s82-2aa7dd53a6-01.pptx>
        (the survey file is read for its five labels only: corpus text stays out of the repository)

The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import json
import os
import re
import shutil
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402

EMU_PT = 12700
SET = "cr082-rulewalk"
PC1 = (432, 927279 / EMU_PT)
WORDS = ("Beta has a noticeably longer label than the others and it keeps on going with more words in it so that the "
         "box must grow taller to hold every line of it at the first size the rule asks for before the second").split()


def survey_labels(pptx):
    """The five labels of s82-2aa7dd53a6-01's diagram, sorted (the order Word's data gives them is not kept)."""
    with zipfile.ZipFile(pptx) as z:
        data = z.read("ppt/diagrams/data1.xml").decode("utf-8")
    labels = sorted(re.findall(r"<a:t>([^<]*)</a:t>", data))
    assert len(labels) == 5, labels
    return labels


def labelled(d, labels):
    """d's data with its k-th label replaced by labels[k] (None keeps it)."""
    data = d["parts"]["data"]
    ts = list(re.finditer(r"<a:t>([^<]*)</a:t>", data))
    assert len(ts) == len(labels), (d["name"], len(ts))
    out, last = [], 0
    for m, label in zip(ts, labels):
        if label is not None:
            out.append(data[last:m.start()] + f"<a:t>{label}</a:t>")
            last = m.end()
    return "".join(out) + data[last:]


def with_data(d, data):
    return dict(d, parts=dict(d["parts"], data=data))


def main():
    gallery, control, out, survey = sys.argv[1:5]
    pc = bp.read_diagram(os.path.join(gallery, "basic-process--flat3.docx"))
    vp = bp.read_diagram(os.path.join(gallery, "vertical-process--hier5.docx"))
    nc = {"cache": False}

    def item(d, label, title, w, h, edits=None, labels=None):
        src = with_data(d, labelled(d, labels)) if labels else d
        data = p4.edited(src, edits) if edits else (src["parts"]["data"] if labels else None)
        dd = p4.sized(d, round(w * EMU_PT), round(h * EMU_PT))
        return (dd, f"{label}, {title}, {w:g} x {h:g} pt, no cache", dict(nc, data=data) if data else nc)

    def scl(**kv):
        return " ".join(f'custScale{k}="{round(v * 1000)}"' for k, v in kv.items())

    def every(n, **kv):
        return {i: scl(**kv) for i in range(n)}

    def desc(**kv):
        return " ".join(f"custScale{k} {v:g}%" for k, v in kv.items())

    B = "Basic Process"
    jobs = []
    jobs.append(("rw1-frames", [item(pc, B, "no edit", PC1[0], h)
                                for h in (PC1[1], 74, 75, 76, 77, 78, 80, 81, 84, 84.5, 88, 100, 200)]))
    rw2 = []
    for x in (None, 80, 120):
        for y in (100, 95, 90, 85, 80, 75, 70):
            kv = dict(X=x, Y=y) if x else dict(Y=y)
            rw2.append(item(pc, B, "every node " + desc(**kv), 650, 400, edits=every(3, **kv)))
    jobs.append(("rw2-scaley", rw2))
    jobs.append(("rw2-knife", [item(pc, B, "every node " + desc(X=120, Y=y), PC1[0] * f / 100, PC1[1],
                                    edits=every(3, X=120, Y=y))
                               for y in (80, 100) for f in (98, 99, 100, 101, 102)]))
    rw3 = []
    for h in (200, 400):
        for n in (9, 12, 15, 18, 22, 26, 32, 40):
            rw3.append(item(pc, B, f"the middle label {n} words", PC1[0], h, labels=[None, " ".join(WORDS[:n]), None]))
    jobs.append(("rw3-band", rw3))
    jobs.append(("rw4-mixed", [item(pc, B, f"node {i + 1} " + desc(Y=y), PC1[0], h, edits={i: scl(Y=y)})
                               for h in (PC1[1], 100, 200)
                               for i, y in ((0, 95), (0, 90), (0, 77.428), (0, 50), (1, 77.428))]))
    V = "Vertical Process"
    sv = survey_labels(survey)
    # one-line labels of 12, 18 and 26 characters made of the survey's own words (its second label, then words of
    # its first and the start of its fifth added)
    l12 = sv[1]
    l18 = l12 + " " + sv[0].split()[0]
    l26 = l18 + " " + sv[0].split()[1] + " " + sv[4][:3]
    sets = [("the survey's labels", sv),
            ("every label AB", ["AB"] * 5)] + [(f"every label {t}", [t] * 5) for t in (l12, l18, l26)] + [
            ("labels of increasing length", ["A", "AB CD", "AB CD EF GH", "AB CD EF GH IJ KL", "AB CD EF GH IJ KL MN OP"]),
            ("the gallery's labels", None),
            ("node 2 a three-line label", [None, "A label long enough to need three lines in its box", None, None, None])]
    rw5 = []
    for h in (159, 318):
        for title, labels in sets:
            rw5.append(item(vp, V, title, 356.25, h, labels=labels))
    jobs.append(("rw5-vproc", rw5))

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
