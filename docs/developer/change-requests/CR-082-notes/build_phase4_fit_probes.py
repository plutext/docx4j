#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, the port's step 2 (findings section 13.3; Jason 2026-11-19: "do the Fit threshold word round and the
Hand-scaled probes"): two Word rounds, every diagram with no cache, so that Word lays each out at open and caches it.

    python3 -I build_phase4_fit_probes.py <gallery>/docx <control.docx> <staging-dir> [fit-scale | grow]

cr082-fit, where Word's text fit flips. Basic Venn fits at 24 pt in Word with our text block 0.006 pt over its box;
Descending Block List doesn't fit at 34 pt with ours 0.002 pt over. A layout of one tx node filling the frame, no
margins (its text box is the frame), primFontSz 65 shrinking to 5; the node's text "Ag" in
- 1, 2, 3 and 5 paragraphs (space after 35%), and
- one paragraph with a bulleted child (0.78 of the size, space after 35% between),
for a size S of 13, 24, 34 and 48 pt, in frames whose height is our block at S plus delta, delta -0.25 to +0.08 pt.
Word caches S where it fits, else S - 1: the flip is where Word's block is. 5 inches wide: no line wraps.
- fit0-gallery  Basic Venn (flat3) and Descending Block List (hier5) as the gallery has them: Word's own sizes.

cr082-scale, the text under hand scaling. Vertical Process (process2) in Word's round cr082-handedits cached 1 to
2 pt below our fit where its nodes were scaled (he3-03, -04, -05), and Basic Process (process1) didn't. On the
gallery's data, as it is and with every label "Ag" (no wrapping):
- sc1-process2-x   custScaleX on every node, 100% to 300%;
- sc2-process2-y   custScaleY on every node, 80% to 150%;
- sc3-process2-one custScaleX on node 1 alone, 150% to 300%;
- sc4-process2-tall the first three at a frame 1.5 times as tall (so the run isn't height-bound);
- sc5-process1     Basic Process, custScaleX and custScaleY on every node: the control.
cr082-grow (findings section 13.4; Jason 2026-11-19: "order the Word round to show how far the size grows"): in
cr082-scale, Basic Process's nodes scaled up took a size between the fits of their scaled and unscaled boxes (Word 56
and 58 where the scaled box holds 62 and 65), and the third of three identical nodes a point less. Basic Process, every
label "Ag" unless said:
- gr1-one-y     custScaleY on node 1 alone, 100% to 150% in 5% steps;
- gr2-every-y   custScaleY on every node, the same steps;
- gr3-gallery-y custScaleY on every node, the gallery's text (it wraps), the same steps;
- gr4-x         custScaleX on every node, 80% to 120% in 5% steps; and node 3 alone at custScaleY 120% and 150%.
The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402

EMU_PT = 12700
EMU_IN = 914400

# Aptos (Akasia) typo metrics, which phase 2's text layout uses: em fractions
ASC, DESC = 1923 / 2048, 577 / 2048
LINE = ASC + DESC

LAYOUT = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<dgm:layoutDef xmlns:dgm="http://schemas.openxmlformats.org/drawingml/2006/diagram" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" uniqueId="urn:docx4j.org/cr082/fit-threshold"><dgm:title val=""/><dgm:desc val=""/><dgm:catLst><dgm:cat type="list" pri="99000"/></dgm:catLst><dgm:layoutNode name="diagram"><dgm:varLst><dgm:dir/><dgm:resizeHandles val="exact"/></dgm:varLst><dgm:alg type="composite"/><dgm:shape><dgm:adjLst/></dgm:shape><dgm:presOf/><dgm:constrLst><dgm:constr type="l" for="ch" forName="node" val="0"/><dgm:constr type="t" for="ch" forName="node" val="0"/><dgm:constr type="w" for="ch" forName="node" refType="w"/><dgm:constr type="h" for="ch" forName="node" refType="h"/></dgm:constrLst><dgm:ruleLst/><dgm:forEach name="Name0" axis="ch" ptType="node" cnt="1"><dgm:layoutNode name="node"><dgm:varLst><dgm:bulletEnabled val="1"/></dgm:varLst><dgm:alg type="tx"/><dgm:shape type="rect"><dgm:adjLst/></dgm:shape><dgm:presOf axis="desOrSelf" ptType="node"/><dgm:constrLst><dgm:constr type="primFontSz" val="65"/><dgm:constr type="tMarg" val="0"/><dgm:constr type="bMarg" val="0"/><dgm:constr type="lMarg" val="0"/><dgm:constr type="rMarg" val="0"/></dgm:constrLst><dgm:ruleLst><dgm:rule type="primFontSz" val="5" fact="NaN" max="NaN"/></dgm:ruleLst></dgm:layoutNode></dgm:forEach></dgm:layoutNode></dgm:layoutDef>"""

DELTAS = (-0.25, -0.15, -0.10, -0.06, -0.04, -0.02, -0.01, -0.005, 0, 0.005, 0.01, 0.02, 0.04, 0.08)


def line(s):
    """One line at s pt as phase 2 lays it at 90%: its height, and what of the descent hangs below it."""
    h = 0.9 * LINE * s
    drop = max(h - DESC * s, 0.75 * h)
    return h, max(0.0, drop + DESC * s - h)


def block(structure, s):
    """Our text block (points) for a structure at s pt: ("paras", n) or ("bullet", 1)."""
    kind, n = structure
    h, below = line(s)
    if kind == "paras":
        return n * h + (n - 1) * 0.35 * LINE * s + below
    s2 = max(1, round(0.78 * s))
    h2, below2 = line(s2)
    return h + 0.35 * LINE * s + h2 + below2


def fit_data(d, structure):
    """One node under the diagram's doc point, its text "Ag": n paragraphs, or one and a child."""
    import re
    data = d["parts"]["data"]
    doc = re.search(r'<dgm:pt modelId="([^"]+)" type="doc">.*?</dgm:pt>', data, re.S)
    kind, n = structure
    pts, cxns = [doc.group(0)], []

    def node(parent, paras, ord_):
        nid, par, sib, cxn = p4.guid(), p4.guid(), p4.guid(), p4.guid()
        body = "".join(f"<a:p>{p4.run('Ag')}</a:p>" for _ in range(paras))
        pts.append(f'<dgm:pt modelId="{nid}"><dgm:prSet phldrT="[Text]"/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/>'
                   f'{body}</dgm:t></dgm:pt>')
        pts.append(f'<dgm:pt modelId="{par}" type="parTrans" cxnId="{cxn}"><dgm:prSet/><dgm:spPr/></dgm:pt>')
        pts.append(f'<dgm:pt modelId="{sib}" type="sibTrans" cxnId="{cxn}"><dgm:prSet/><dgm:spPr/></dgm:pt>')
        cxns.append(f'<dgm:cxn modelId="{cxn}" srcId="{parent}" destId="{nid}" srcOrd="{ord_}" destOrd="0" '
                    f'parTransId="{par}" sibTransId="{sib}"/>')
        return nid

    if kind == "paras":
        node(doc.group(1), n, 0)
    else:
        top = node(doc.group(1), 1, 0)
        node(top, 1, 0)
    head = data[:data.index("<dgm:ptLst>")]
    return (head + "<dgm:ptLst>" + "".join(pts) + "</dgm:ptLst><dgm:cxnLst>" + "".join(cxns)
            + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>")


def main():
    gallery, control, out = sys.argv[1:4]
    which = sys.argv[4] if len(sys.argv) > 4 else "fit-scale"
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731

    def build(set_name, docs):
        # build_phase4_probes's build, for another set
        import json
        import shutil
        root = os.path.join(out, set_name)
        os.makedirs(root)
        stems = []
        for stem, items in docs:
            f = os.path.join(root, stem)
            os.makedirs(f)
            bp.diagrams_doc(os.path.join(f, stem + ".docx"), stem, items)
            bp.job(f, stem)
            stems.append(stem)
        p4.stage(out, set_name, stems)
        ctl = []
        for k in ("a", "b"):
            s = f"{set_name}-mu-control-{k}"
            c = os.path.join(out, set_name + "-control", s)
            os.makedirs(c)
            shutil.copyfile(control, os.path.join(c, "mu-00-control.docx"))
            with open(os.path.join(c, "job.json"), "w") as fh:
                json.dump({"verb": "save", "input": "mu-00-control.docx", "formats": ["docx", "pdf"], "timeoutSeconds": 120}, fh)
            ctl.append(s)
        p4.stage(out, set_name + "-control", ctl)
        return sum(len(items) for _, items in docs)

    nc = {"cache": False}
    if which == "grow":
        grow(read, build, nc)
        return
    base = read("basic-block-list--flat3")
    custom = dict(base, parts=dict(base["parts"], layout=LAYOUT))
    fit = [("fit0-gallery", [(read("basic-venn--flat3"), "Basic Venn, the gallery's data, no cache", nc),
                             (read("descending-block-list--hier5"), "Descending Block List, the gallery's data, no cache", nc)])]
    structures = [("paras", 1), ("paras", 2), ("paras", 3), ("paras", 5), ("bullet", 1)]
    j = 0
    for st in structures:
        for s in (13, 24, 34, 48):
            j += 1
            name = f"{st[1]} paragraphs" if st[0] == "paras" else "a paragraph and a bulleted child"
            items = []
            for dl in DELTAS:
                # up to the EMU: at delta 0 the frame holds our block
                cy = math.ceil((block(st, s) + dl) * EMU_PT)
                items.append((p4.sized(custom, 5 * EMU_IN, cy),
                              f"{name}, {s} pt and {dl:+.3f} pt (cy {cy}), no cache", dict(nc, data=fit_data(custom, st))))
            fit.append((f"fit{j:02d}-{st[0]}{st[1]}-{s}pt", items))
    n_fit = build("cr082-fit", fit)

    p1, p2 = read("basic-process--flat3"), read("vertical-process--hier5")
    n2 = len(p4.node_ids(p2["parts"]["data"]))
    n1 = len(p4.node_ids(p1["parts"]["data"]))

    def variants(d, edits, title):
        """d with the edits, on the gallery's data as it is and with every label Ag."""
        ag = dict(d, parts=dict(d["parts"], data=p4.relabelled(d, "Ag")))
        return [(d, f"{title}, the gallery's data, no cache", dict(nc, data=p4.edited(d, edits))),
                (ag, f"{title}, every label Ag, no cache", dict(nc, data=p4.edited(ag, edits)))]

    def every(n, attr, pct):
        return {i: f'{attr}="{pct * 1000}"' for i in range(n)}

    xs = (100, 105, 110, 120, 135, 150, 200, 250, 300)
    ys = (80, 90, 110, 120, 150)
    ones = (150, 200, 300)
    sc = [("sc1-process2-x", [it for p in xs for it in variants(p2, every(n2, "custScaleX", p), f"process2, every node custScaleX {p}%")]),
          ("sc2-process2-y", [it for p in ys for it in variants(p2, every(n2, "custScaleY", p), f"process2, every node custScaleY {p}%")]),
          ("sc3-process2-one", [it for p in ones for it in variants(p2, {0: f'custScaleX="{p * 1000}"'}, f"process2, node 1 custScaleX {p}%")])]
    tall = p4.sized(p2, p2["cx"], p2["cy"] * 1.5)
    sc.append(("sc4-process2-tall", [it for p in (100, 150, 200, 300) for it in variants(tall, every(n2, "custScaleX", p), f"process2 1.5 x as tall, every node custScaleX {p}%")]
               + [it for p in (80, 120) for it in variants(tall, every(n2, "custScaleY", p), f"process2 1.5 x as tall, every node custScaleY {p}%")]))
    sc.append(("sc5-process1", [it for a, p in (("custScaleX", 80), ("custScaleX", 90), ("custScaleX", 110), ("custScaleX", 120),
                                               ("custScaleY", 80), ("custScaleY", 90), ("custScaleY", 110), ("custScaleY", 120), ("custScaleY", 150))
                                for it in variants(p1, every(n1, a, p), f"process1, every node {a} {p}%")]))
    n_sc = build("cr082-scale", sc)
    print(f"staged cr082-fit ({len(fit)} jobs, {n_fit} diagrams) and cr082-scale ({len(sc)} jobs, {n_sc} diagrams), "
          "each with its control")


def grow(read, build, nc):
    p1 = read("basic-process--flat3")
    n1 = len(p4.node_ids(p1["parts"]["data"]))
    ag = dict(p1, parts=dict(p1["parts"], data=p4.relabelled(p1, "Ag")))
    steps = range(100, 155, 5)

    def item(d, edits, title):
        return (d, f"process1, {title}, no cache", dict(nc, data=p4.edited(d, edits)))

    def every(attr, pct):
        return {i: f'{attr}="{pct * 1000}"' for i in range(n1)}

    jobs = [("gr1-one-y", [item(ag, {0: f'custScaleY="{p * 1000}"'}, f"node 1 custScaleY {p}%, every label Ag") for p in steps]),
            ("gr2-every-y", [item(ag, every("custScaleY", p), f"every node custScaleY {p}%, every label Ag") for p in steps]),
            ("gr3-gallery-y", [item(p1, every("custScaleY", p), f"every node custScaleY {p}%, the gallery's data") for p in steps]),
            ("gr4-x", [item(ag, every("custScaleX", p), f"every node custScaleX {p}%, every label Ag") for p in range(80, 125, 5)]
             + [item(ag, {2: f'custScaleY="{p * 1000}"'}, f"node 3 custScaleY {p}%, every label Ag") for p in (120, 150)])]
    n = build("cr082-grow", jobs)
    print(f"staged cr082-grow ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
