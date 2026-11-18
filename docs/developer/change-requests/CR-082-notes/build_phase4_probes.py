#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, after the spike (findings section 11; Jason 2026-11-18: "yes" to the two rounds): two Word rounds,
every diagram with no cache, so that Word lays each out at open and saves its cache (phase 0 section 3.1).

    python3 -I build_phase4_probes.py <gallery>/docx <control.docx> <staging-dir>

cr082-lin, Word's lin fit (section 11.2: a bisection to 1/4096; in 15 of 36 fits one step lower, rule unknown).
Basic Process (process1), Linear Venn (venn3) and Trapezoid List (hList...: its gallery deck's layout):
- lin1-process1, lin2-venn3, lin3-trapezoid  2 to 7 flat nodes ("Node 1" ...), generated with no presentation
                points, at the gallery's frame; then the gallery's own data, as it is and with its presentation
                points removed (both should give the gallery's cache).
- lin4-widths   3 generated nodes of each layout at widths 2 to 9 inches, the gallery's aspect: the same ideal
                scale, so the same k unless the threshold is a length.
- lin5-cross    Basic Process and Linear Venn, 3 generated nodes, 6.5 inches wide, the height set so that the
                height binds and the ideal k is 900 (Basic Process) or 1200 (Linear Venn) plus 1/16 to 15/16.
- lin6-text     the gallery's data at the gallery's frame with every label "A", and with every label three lines
                long: whether the text moves k.
cr082-handedits, how Word applies the hand edits (section 11.4), all on the gallery's data (its presentation points
carry the edits):
- he1-process1-scale   custScaleX/Y on the first node, on all nodes, at the gallery's frame.
- he2-process1-cross   some of those at 6.5 x 0.9 inches, where the nodes' height binds.
- he3-process2-scale   Vertical Process (process2), custScaleX/Y on the first node and on all.
- he4-process1-linfact custLinFactNeighborX/Y and custLinFactX/Y on the first or second node.
The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import json
import os
import re
import shutil
import sys
import uuid

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
from build_lnspc import stage  # noqa: E402

EMU_IN = 914400
GALLERY = {"process1": "basic-process--flat3", "venn3": "linear-venn--hier5", "trapezoid": "trapezoid-list--hier5",
           "process2": "vertical-process--hier5"}
PRES_PT = re.compile(r'<dgm:pt modelId="[^"]+" type="pres">.*?</dgm:pt>', re.S)
PRES_CXN = re.compile(r'<dgm:cxn [^>]*type="pres(?:Of|ParOf)"[^>]*/>')


def guid():
    return "{" + str(uuid.uuid4()).upper() + "}"


def run(text):
    return f'<a:r><a:rPr lang="en-US"/><a:t>{text}</a:t></a:r>'


def generated(d, n, label=lambda i: f"Node {i}"):
    """A flat data model of n nodes under the gallery diagram's own doc point, with no presentation points."""
    data = d["parts"]["data"]
    doc = re.search(r'<dgm:pt modelId="([^"]+)" type="doc">.*?</dgm:pt>', data, re.S)
    pts, cxns = [doc.group(0)], []
    for i in range(n):
        node, par, sib, cxn = guid(), guid(), guid(), guid()
        pts.append(f'<dgm:pt modelId="{node}"><dgm:prSet phldrT="[Text]"/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/>'
                   f'<a:p>{run(label(i + 1))}</a:p></dgm:t></dgm:pt>')
        pts.append(f'<dgm:pt modelId="{par}" type="parTrans" cxnId="{cxn}"><dgm:prSet/><dgm:spPr/></dgm:pt>')
        pts.append(f'<dgm:pt modelId="{sib}" type="sibTrans" cxnId="{cxn}"><dgm:prSet/><dgm:spPr/></dgm:pt>')
        cxns.append(f'<dgm:cxn modelId="{cxn}" srcId="{doc.group(1)}" destId="{node}" srcOrd="{i}" destOrd="0" '
                    f'parTransId="{par}" sibTransId="{sib}"/>')
    head = data[:data.index("<dgm:ptLst>")]
    return (head + "<dgm:ptLst>" + "".join(pts) + "</dgm:ptLst><dgm:cxnLst>" + "".join(cxns)
            + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>")


def without_pres(d):
    data = d["parts"]["data"]
    out = PRES_CXN.sub("", PRES_PT.sub("", data))
    assert out != data and 'type="pres"' not in out
    return out


def relabelled(d, text):
    out, n = re.subn(r"<a:t>[^<]*</a:t>", f"<a:t>{text}</a:t>", d["parts"]["data"])
    assert n > 0
    return out


def node_ids(data):
    """The content points that have a presentation point named node, in data order."""
    named = set(re.findall(r'<dgm:prSet presAssocID="([^"]+)" presName="node"', data))
    return [i for i in re.findall(r'<dgm:pt modelId="([^"]+)"><dgm:prSet phldrT=', data) if i in named]


def edited(d, edits):
    """edits: {node index: 'custScaleX="80000" ...'}, on that node's presentation point named node."""
    data = d["parts"]["data"]
    ids = node_ids(data)
    for i, attrs in edits.items():
        data, n = re.subn(r'(<dgm:prSet presAssocID="' + re.escape(ids[i]) + r'" presName="node")', r"\1 " + attrs,
                          data, count=1)
        assert n == 1, (d["name"], i)
    return data


def sized(d, cx, cy):
    return dict(d, cx=int(cx), cy=int(cy))


def main():
    gallery, control, out = sys.argv[1:4]
    dia = {k: bp.read_diagram(os.path.join(gallery, v + ".docx")) for k, v in GALLERY.items()}

    def build(set_name, docs):
        root = os.path.join(out, set_name)
        os.makedirs(root)
        stems = []
        for stem, items in docs:
            f = os.path.join(root, stem)
            os.makedirs(f)
            bp.diagrams_doc(os.path.join(f, stem + ".docx"), stem, items)
            bp.job(f, stem)
            stems.append(stem)
        stage(out, set_name, stems)
        ctl = []
        for k in ("a", "b"):
            s = f"{set_name}-mu-control-{k}"
            c = os.path.join(out, set_name + "-control", s)
            os.makedirs(c)
            shutil.copyfile(control, os.path.join(c, "mu-00-control.docx"))
            with open(os.path.join(c, "job.json"), "w") as fh:
                json.dump({"verb": "save", "input": "mu-00-control.docx", "formats": ["docx", "pdf"], "timeoutSeconds": 120}, fh)
            ctl.append(s)
        stage(out, set_name + "-control", ctl)
        return sum(len(items) for _, items in docs)

    nc = {"cache": False}
    lin = []
    for n, key in enumerate(("process1", "venn3", "trapezoid"), 1):
        d = dia[key]
        items = [(d, f"{key}, {k} generated nodes, no cache", dict(nc, data=generated(d, k))) for k in range(2, 8)]
        items.append((d, f"{key}, the gallery's data, no cache", nc))
        items.append((d, f"{key}, the gallery's data without presentation points, no cache", dict(nc, data=without_pres(d))))
        lin.append((f"lin{n}-{key}", items))
    aspect = 5080000 / 8255000
    items = []
    for key in ("process1", "venn3", "trapezoid"):
        for w in range(2, 10):
            items.append((sized(dia[key], w * EMU_IN, w * EMU_IN * aspect),
                          f"{key}, 3 generated nodes, {w} inches wide, no cache", dict(nc, data=generated(dia[key], 3))))
    lin.append(("lin4-widths", items))
    items = []
    w = 6.5 * EMU_IN
    for key, k0, fact in (("process1", 900, 0.6), ("venn3", 1200, 1.0)):
        for j in range(8):
            f = (2 * j + 1) / 16
            h = (k0 + f) / 4096 * fact * w
            items.append((sized(dia[key], w, round(h)), f"{key}, 3 generated nodes, height for k {k0 + f}, no cache",
                          dict(nc, data=generated(dia[key], 3))))
    lin.append(("lin5-cross", items))
    long_label = "A label long enough to need three lines in its box at the size Word chooses for it"
    items = []
    for key in ("process1", "venn3", "trapezoid"):
        items.append((dia[key], f"{key}, every label A, no cache", dict(nc, data=relabelled(dia[key], "A"))))
        items.append((dia[key], f"{key}, every label long, no cache", dict(nc, data=relabelled(dia[key], long_label))))
    lin.append(("lin6-text", items))
    n_lin = build("cr082-lin", lin)

    p1, p2 = dia["process1"], dia["process2"]
    scale = [({0: 'custScaleX="50000"'}, "node 1 custScaleX 50%"),
             ({0: 'custScaleX="80000"'}, "node 1 custScaleX 80%"),
             ({0: 'custScaleX="120000"'}, "node 1 custScaleX 120%"),
             ({0: 'custScaleX="150000"'}, "node 1 custScaleX 150%"),
             ({0: 'custScaleY="50000"'}, "node 1 custScaleY 50%"),
             ({0: 'custScaleY="150000"'}, "node 1 custScaleY 150%"),
             ({0: 'custScaleX="80000" custScaleY="80000"'}, "node 1 custScaleX and Y 80%"),
             ({i: 'custScaleX="80000"' for i in range(3)}, "every node custScaleX 80%"),
             ({i: 'custScaleY="80000"' for i in range(3)}, "every node custScaleY 80%"),
             ({i: 'custScaleX="80000" custScaleY="80000"' for i in range(3)}, "every node custScaleX and Y 80%")]
    he = [("he1-process1-scale", [(p1, "process1, no edit, no cache", nc)]
           + [(p1, f"process1, {t}, no cache", dict(nc, data=edited(p1, e))) for e, t in scale])]
    cross = sized(p1, 6.5 * EMU_IN, 0.9 * EMU_IN)
    he.append(("he2-process1-cross", [(cross, "process1 at 6.5 x 0.9 in, no edit, no cache", nc)]
               + [(cross, f"process1 at 6.5 x 0.9 in, {t}, no cache", dict(nc, data=edited(p1, e)))
                  for e, t in (scale[3], scale[7], scale[8], scale[9])]))
    n2 = len(node_ids(p2["parts"]["data"]))
    he.append(("he3-process2-scale", [(p2, "process2, no edit, no cache", nc)]
               + [(p2, f"process2, {t}, no cache", dict(nc, data=edited(p2, e))) for e, t in (
                   ({0: 'custScaleX="150000"'}, "node 1 custScaleX 150%"),
                   ({0: 'custScaleX="300000"'}, "node 1 custScaleX 300%"),
                   ({0: 'custScaleY="150000"'}, "node 1 custScaleY 150%"),
                   ({i: 'custScaleX="200000"' for i in range(n2)}, "every node custScaleX 200%"),
                   ({i: 'custScaleY="80000"' for i in range(n2)}, "every node custScaleY 80%"))]))
    he.append(("he4-process1-linfact", [(p1, f"process1, {t}, no cache", dict(nc, data=edited(p1, e))) for e, t in (
        ({0: 'custLinFactNeighborX="50000"'}, "node 1 custLinFactNeighborX 50%"),
        ({0: 'custLinFactNeighborX="100000"'}, "node 1 custLinFactNeighborX 100%"),
        ({0: 'custLinFactNeighborX="-50000"'}, "node 1 custLinFactNeighborX -50%"),
        ({0: 'custLinFactNeighborY="100000"'}, "node 1 custLinFactNeighborY 100%"),
        ({1: 'custLinFactNeighborX="100000"'}, "node 2 custLinFactNeighborX 100%"),
        ({0: 'custLinFactX="50000"'}, "node 1 custLinFactX 50%"),
        ({0: 'custLinFactY="50000"'}, "node 1 custLinFactY 50%"))]))
    n_he = build("cr082-handedits", he)
    print(f"staged cr082-lin ({len(lin)} jobs, {n_lin} diagrams) and cr082-handedits ({len(he)} jobs, {n_he} diagrams), "
          "each with its control")


if __name__ == "__main__":
    main()
