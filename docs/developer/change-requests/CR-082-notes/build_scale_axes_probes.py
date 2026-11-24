#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082, two leads left by the Labeled Hierarchy rounds (phase 5 findings section 11; Jason 2026-11-24: "do a round
covering leads 1 and 2"; run on his standing word for CR-082 rounds): one Word round, cr082-scaleaxes, every diagram
with no cache, so that Word lays each out at open and caches it.

Lead 1. The survey's Horizontal Multi-Level Hierarchies within 1 pt but not exact (s82-0b2ae5f6ed-09 to -14,
s82-090c0cc9ad-01) are each Word's drawing at 1023/1024 of ours: one step of Word's grid, as Labeled Hierarchy's
second step. Their root (LevelOneTextNode, drawn rotated) is hand-scaled, custScaleX 82.8 to 233.7 % with custScaleY
100.196 %, their level-two leaves custScaleX 187 to 188 % (090c's both ways, 150 to 397 %); -13 (root 82.8 %) is
exact where -12 (root 97.5 %) is not.
- hm1-root   the gallery's tree (Node One over Node Two, with Node Five, and Node Three, with Node Four), 650 x 400:
             no edit; the root custScaleX 50 to 233.741 % (the survey's values among them), custScaleY 80, 100.196,
             125.188 %.
- hm2-level  the gallery's tree: Node Two, then every LevelTwoTextNode, custScaleX 188.017 %; every one 150 %, 50 %
             wide, 150 %, 50 % tall; the root at -10's scale over every level-two node at 188 %.
- hm3-flat   flat trees as the survey's (a root over three or two leaves), at its frames: each survey file's scales,
             its edits with its moves, the root's scale alone, the leaves' alone.
- hm4-six    a root over six leaves at 469.5 x 312.75 pt: no edit, s82-090c0cc9ad's scales, the root's alone, the
             leaves' alone.

Lead 2. The survey's Basic Process s82-0b2ae5f6ed-06 (432 x 73 pt, three nodes at custScaleX 76 to 84 % and
custScaleY 70 to 81 %, each node's unscaled height over the frame's) is drawn as if each node's height were held to
the frame before its hand scale (0.77428 x 927279 EMU = 717973, Word's to the EMU), and 1023/1024 along the flow.
Round cr082-handedits's he2-process1-cross (6.5 x 0.9 in, custScaleY 80 % alone, and X and Y 80 %) is drawn with
the scaled height held to the frame instead. Which edits decide it:
- pc1-survey  at the survey's frame: no edit, its edits, every node at X and Y pairs around them (80/80, Y alone,
              X alone, 84.418/77.428 and swapped, X 70, 90, 120 under Y 80, Y 70, 90 under X 80), the first node
              alone at three.
- pc2-cross   at he2's frame (6.5 x 0.9 in): the survey's edits and four of pc1's.
- pc3-tall    at 432 x 200 pt, where no node's height reaches the frame: the survey's edits and two of pc1's (the
              step along the flow alone).

What Word did: phase 5 findings section 12 (lead 1 not reproduced; lead 2 is Basic Process's rule walk, not the clamp).

    python3 -I build_scale_axes_probes.py <gallery>/docx <control.docx> <out> bare
        the generated trees (hm3, hm4) without presentation points, into <out>, for docx4j's own presentation model
        (DiagramCache.write, cache then dropped: a temporary test, as for round cr082-lhedit3)
    python3 -I build_scale_axes_probes.py <gallery>/docx <control.docx> <out> stage <own dir>
        the round, staged in <out>, the generated trees' edits added to the documents in <own dir>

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
from build_phase4_step3_probes import pct, pres_edited, tree  # noqa: E402

EMU_PT = 12700
EMU_IN = 914400
SET = "cr082-scaleaxes"
# the gallery's LevelTwoTextNode points in data order
TWO, FIVE, THREE, FOUR = 0, 1, 2, 3
NAMES = {"X": "custScaleX", "Y": "custScaleY", "LX": "custLinFactX", "LY": "custLinFactY",
         "NX": "custLinFactNeighborX", "NY": "custLinFactNeighborY"}


def a(**kv):
    """attributes: X, Y custScale; NX, NY custLinFactNeighbor; LX, LY custLinFact (percent)."""
    return " ".join(pct(NAMES[k], v) for k, v in kv.items())


def flat(n):
    return [("Root", [(chr(ord("A") + i), []) for i in range(n)])]


# the survey's edits: root (LevelOneTextNode) and leaves in order
LEAVES3 = [dict(X=187.626), dict(X=186.784), dict(X=188.017)]
LEAVES2 = [dict(X=187.626), dict(X=188.017)]
R10 = dict(X=233.741, Y=100.196)
SIX = [dict(X=200.317, Y=324.016), dict(X=336.547, Y=183.021), dict(X=291.733, Y=153.577),
       dict(X=198.240, Y=384.759), dict(X=397.116, Y=223.901), dict(X=222.192, Y=229.305)]
F10 = (479.35, 304.22)


def edits_of(root=None, leaves=()):
    e = {}
    if root:
        e["Root"] = root
    for i, lf in enumerate(leaves):
        if lf:
            e[chr(ord("A") + i)] = lf
    return e


# (job, [(tree, w, h, {node text: attrs}, title)])
TREES = [
    ("hm3-flat", [
        (flat(3), *F10, {}, "a root over three leaves, no edit"),
        (flat(2), *F10, {}, "a root over two leaves, no edit"),
        (flat(3), *F10, edits_of(R10, LEAVES3), "s82-0b2ae5f6ed-10's scales"),
        (flat(3), *F10, edits_of(dict(R10, NX=-0.474, NY=2.851), LEAVES3), "s82-0b2ae5f6ed-10's edits"),
        (flat(3), 479.35, 262.05, edits_of(dict(R10, LX=-46.312, NX=-100, NY=-2.574), LEAVES3),
         "s82-0b2ae5f6ed-09's edits"),
        (flat(3), *F10, edits_of(dict(X=109.988, Y=100.196), LEAVES3), "s82-0b2ae5f6ed-11's scales"),
        (flat(3), 479.35, 319.78, edits_of(dict(X=125.574, Y=100.196), LEAVES3), "s82-0b2ae5f6ed-14's scales"),
        (flat(2), *F10, edits_of(dict(X=97.494, Y=100.196), LEAVES2), "s82-0b2ae5f6ed-12's scales"),
        (flat(2), *F10, edits_of(dict(X=97.494, Y=100.196, NX=-0.474, NY=0.138), LEAVES2), "s82-0b2ae5f6ed-12's edits"),
        (flat(2), *F10, edits_of(dict(X=82.763, Y=100.196), LEAVES2), "s82-0b2ae5f6ed-13's scales"),
        (flat(2), *F10, edits_of(dict(X=82.763, Y=100.196, NX=-12.867, NY=-0.098), LEAVES2),
         "s82-0b2ae5f6ed-13's edits"),
        (flat(3), *F10, edits_of(None, LEAVES3), "the leaves' scales alone (three)"),
        (flat(2), *F10, edits_of(None, LEAVES2), "the leaves' scales alone (two)"),
        (flat(3), *F10, edits_of(R10), "the root's scale alone, custScaleX 233.741% custScaleY 100.196%"),
        (flat(2), *F10, edits_of(dict(X=82.763, Y=100.196)), "the root's scale alone, custScaleX 82.763% custScaleY 100.196%"),
        (flat(2), *F10, edits_of(dict(X=97.494, Y=100.196)), "the root's scale alone, custScaleX 97.494% custScaleY 100.196%"),
        (flat(2), *F10, edits_of(dict(Y=100.196)), "the root's custScaleY 100.196% alone")]),
    ("hm4-six", [
        (flat(6), 469.5, 312.75, {}, "a root over six leaves, no edit"),
        (flat(6), 469.5, 312.75, edits_of(dict(X=104.412, Y=125.188), SIX), "s82-090c0cc9ad's scales"),
        (flat(6), 469.5, 312.75, edits_of(dict(X=104.412, Y=125.188)), "the root's scale alone"),
        (flat(6), 469.5, 312.75, edits_of(None, SIX), "the leaves' scales alone")]),
]


def main():
    gallery, control, out, mode = sys.argv[1:5]
    hm = bp.read_diagram(os.path.join(gallery, "horizontal-multi-level-hierarchy--hier5.docx"))
    if mode == "bare":
        os.makedirs(out)
        for stem, items in TREES:
            docs = [(p4.sized(hm, round(w * EMU_PT), round(h * EMU_PT)),
                     f"Horizontal Multi-Level Hierarchy, {title}, {w:g} x {h:g} pt, no cache",
                     {"cache": False, "data": tree(hm, spec)}) for spec, w, h, edits, title in items]
            bp.diagrams_doc(os.path.join(out, stem + ".docx"), stem, docs)
        print(f"built {len(TREES)} bare documents in {out}")
        return
    assert mode == "stage", mode
    own = sys.argv[5]
    pc = bp.read_diagram(os.path.join(gallery, "basic-process--flat3.docx"))
    nc = {"cache": False}

    def with_edits(d, edits):
        data = None
        for name, e in edits.items():
            dd = dict(d, parts=dict(d["parts"], data=data)) if data else d
            data = pres_edited(dd, name, e)
        return data

    def item(d, label, edits, title, w, h):
        dd = p4.sized(d, round(w * EMU_PT), round(h * EMU_PT))
        data = with_edits(d, edits) if edits else None
        return (dd, f"{label}, {title}, {w:g} x {h:g} pt, no cache", dict(nc, data=data) if data else nc)

    H = lambda e, t: item(hm, "Horizontal Multi-Level Hierarchy", e, t, 650, 400)  # noqa: E731
    root = lambda **kv: {"LevelOneTextNode": {0: a(**kv)}}  # noqa: E731
    lvl = lambda i, **kv: {"LevelTwoTextNode": {i: a(**kv)}}  # noqa: E731
    every = lambda **kv: {"LevelTwoTextNode": {i: a(**kv) for i in range(4)}}  # noqa: E731
    jobs = [("hm1-root", [H({}, "no edit")]
             + [H(root(X=s), f"the root custScaleX {s:g}%") for s in (50, 82.763, 97.494, 109.988, 125.574, 150, 233.741)]
             + [H(root(Y=s), f"the root custScaleY {s:g}%") for s in (80, 100.196, 125.188)]),
            ("hm2-level", [H(lvl(TWO, X=188.017), "Node Two custScaleX 188.017%"),
                           H(lvl(FIVE, X=188.017), "Node Five custScaleX 188.017%"),
                           H(every(X=188.017), "every level-two node custScaleX 188.017%"),
                           H(every(X=150), "every level-two node custScaleX 150%"),
                           H(every(X=50), "every level-two node custScaleX 50%"),
                           H(every(Y=150), "every level-two node custScaleY 150%"),
                           H(every(Y=50), "every level-two node custScaleY 50%"),
                           H(dict(root(**R10), **every(X=188.017)),
                             "the root custScaleX 233.741% custScaleY 100.196%, every level-two node custScaleX 188.017%")])]

    survey = {0: a(X=84.418, Y=77.428), 1: a(X=76.417, Y=70.329), 2: a(X=77.173, Y=80.988)}
    P = lambda e, t, w, h: item(pc, "Basic Process", {"node": e} if e else {}, t, w, h)  # noqa: E731
    all3 = lambda **kv: {i: a(**kv) for i in range(3)}  # noqa: E731
    fw, fh = 5486400 / EMU_PT, 927279 / EMU_PT
    cw, ch = 6.5 * EMU_IN / EMU_PT, 0.9 * EMU_IN / EMU_PT
    jobs.append(("pc1-survey", [P({}, "no edit", fw, fh), P(survey, "s82-0b2ae5f6ed-06's edits", fw, fh)]
                 + [P(all3(**kv), "every node " + " ".join(f"{NAMES[k]} {v:g}%" for k, v in kv.items()), fw, fh)
                    for kv in (dict(X=80, Y=80), dict(Y=80), dict(X=80), dict(X=84.418, Y=77.428),
                               dict(X=77.428, Y=84.418), dict(X=70, Y=80), dict(X=90, Y=80), dict(X=120, Y=80),
                               dict(X=80, Y=70), dict(X=80, Y=90))]
                 + [P({0: a(**kv)}, "node 1 " + " ".join(f"{NAMES[k]} {v:g}%" for k, v in kv.items()), fw, fh)
                    for kv in (dict(X=84.418, Y=77.428), dict(Y=77.428), dict(X=50, Y=77.428))]))
    jobs.append(("pc2-cross", [P(survey, "s82-0b2ae5f6ed-06's edits", cw, ch)]
                 + [P(all3(**kv), "every node " + " ".join(f"{NAMES[k]} {v:g}%" for k, v in kv.items()), cw, ch)
                    for kv in (dict(X=84.418, Y=77.428), dict(X=90, Y=80), dict(X=70, Y=80))]
                 + [P({0: a(X=84.418, Y=77.428)}, "node 1 custScaleX 84.418% custScaleY 77.428%", cw, ch)]))
    jobs.append(("pc3-tall", [P(survey, "s82-0b2ae5f6ed-06's edits", 432, 200),
                              P(all3(X=80, Y=80), "every node custScaleX 80% custScaleY 80%", 432, 200),
                              P(all3(X=84.418), "every node custScaleX 84.418%", 432, 200)]))

    root_dir = os.path.join(out, SET)
    os.makedirs(root_dir)
    stems, n = [], 0
    for stem, items in jobs:
        f = os.path.join(root_dir, stem)
        os.makedirs(f)
        bp.diagrams_doc(os.path.join(f, stem + ".docx"), stem, items)
        bp.job(f, stem)
        stems.append(stem)
        n += len(items)
    for stem, items in TREES:
        n += own_edited(os.path.join(own, stem + ".docx"), os.path.join(root_dir, stem), stem, items)
        stems.append(stem)
    order = ["hm1-root", "hm2-level", "hm3-flat", "hm4-six", "pc1-survey", "pc2-cross", "pc3-tall"]
    assert sorted(order) == sorted(stems), stems
    p4.stage(out, SET, order)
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
    print(f"staged {SET} ({len(order)} jobs, {n} diagrams), with its control")


def own_edited(src, f, stem, items):
    """The generated trees' documents (docx4j's presentation model), each node's edits on its text node (the root's
    LevelOneTextNode, a leaf's LevelTwoTextNode)."""
    os.makedirs(f)
    with zipfile.ZipFile(src) as z:
        names = z.namelist()
        body = {k: z.read(k) for k in names}
    doc = body["word/document.xml"].decode("utf-8")
    rels = body["word/_rels/document.xml.rels"].decode("utf-8")
    targets = dict(re.findall(r'Id="([^"]+)"[^>]*Target="([^"]+)"', rels))
    targets.update({i: t for t, i in re.findall(r'Target="([^"]+)"[^>]*Id="([^"]+)"', rels)})
    dms = re.findall(r'<dgm:relIds [^>]*r:dm="([^"]+)"', doc)
    assert len(dms) == len(items), (stem, len(dms), len(items))
    for rid, (spec, w, h, edits, title) in zip(dms, items):
        part = "word/" + targets[rid]
        data = body[part].decode("utf-8")
        assert "dataModelExt" not in data and "custScale" not in data, (stem, part)
        for text, kv in edits.items():
            node = re.findall(r'<dgm:pt modelId="([^"]+)"(?: type="node")?>(?:(?!</dgm:pt>).)*?<a:t>' + re.escape(text)
                              + r'</a:t>', data, re.S)
            assert len(node) == 1, (stem, title, text, node)
            name = "LevelOneTextNode" if text == "Root" else "LevelTwoTextNode"
            tags = list(re.finditer(r'<dgm:prSet\b[^>]*presAssocID="' + re.escape(node[0]) + r'"[^>]*presName="'
                                    + name + r'"[^>]*?(/?)>', data))
            assert len(tags) == 1, (stem, title, text, len(tags))
            m = tags[0]
            head = m.group(0)[:-2] if m.group(1) else m.group(0)[:-1]
            data = data[:m.start()] + head + " " + a(**kv) + ("/>" if m.group(1) else ">") + data[m.end():]
        body[part] = data.encode("utf-8")
    assert not any("diagrams/drawing" in k for k in names), stem
    with zipfile.ZipFile(os.path.join(f, stem + ".docx"), "w", zipfile.ZIP_DEFLATED) as z:
        for k in names:
            z.writestr(k, body[k])
    bp.job(f, stem)
    return len(items)


if __name__ == "__main__":
    main()
