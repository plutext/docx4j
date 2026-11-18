#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, the port's step 3 (findings sections 13.6, 13.7; Jason 2026-11-19: "do the Word rounds for step 3, then the
Hierarchy connectors"): one Word round, cr082-step3, every diagram with no cache, so that Word lays each out at open
and caches it.

    python3 -I build_phase4_step3_probes.py <gallery>/docx <control.docx> <staging-dir>

The hand edits on the algorithms step 3 ported, where Word's cacheless sample carries them (the hierarchies above all:
9 of 20 Organization Charts, 5 of 11 Hierarchies; then the radial cycles), on the gallery's data (hier5), the edit on
the presentation point Word puts it on (rootText, text2, node, level), at values the sample has:
- h1-orgchart-scale  Organization Chart: custScaleX/Y on one report, on every report, on the manager.
- h2-orgchart-move   Organization Chart: custLinFactNeighborX/Y and custLinFactX/Y on a report, and on the manager
                     (whether its reports move with it).
- h3-hierarchy       Hierarchy: custScaleX/Y and custLinFactNeighborX/Y on its second and third levels and its root.
- c1-radial          Basic Radial (cycle, ctrShpMap fNode): custScaleX/Y, custRadScaleRad, custRadScaleInc on a
                     spoke and on every spoke; the hub scaled.
- c2-cycle           Basic Cycle: the same, fewer.
- s1-snake           Basic Block List and Vertical Bending Process: custScaleX/Y and custLinFactNeighborX/Y.
- p1-pyramid         Basic Pyramid: custScaleX/Y on a band (the sample has none; three probes).
And two the port has open:
- l1-labeled         Labeled Hierarchy and Horizontal Labeled Hierarchy (a hierarchy inside a lin, which the port
                     draws empty): the gallery's data, and generated trees of 1 to 3 top nodes.
- k1-connectors      the connector thickness rule (findings 13.6, from caches alone): Vertical Process, Basic
                     Bending Process and Basic Cycle with their conn node's hArH, stemThick and arrowheads changed,
                     under a uniqueId of our own (so Word reads the file's definition).
The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402


def pres_edited(d, name, edits):
    """edits: {index: 'custScaleX="80000" ...'} on the index-th presentation point named name, in data order."""
    data = d["parts"]["data"]
    tags = list(re.finditer(r'<dgm:prSet presAssocID="[^"]+" presName="' + re.escape(name) + r'"[^>]*?(/?)>', data))
    out, last = [], 0
    for i, m in enumerate(tags):
        if i not in edits:
            continue
        for attr in re.findall(r'(\w+)=', edits[i]):
            assert attr + "=" not in m.group(0), (d["name"], name, i, attr)
        head = m.group(0)[:-2] if m.group(1) else m.group(0)[:-1]
        out.append(data[last:m.start()] + head + " " + edits[i] + ("/>" if m.group(1) else ">"))
        last = m.end()
    assert len(out) == len(edits), (d["name"], name, sorted(edits), len(tags))
    return "".join(out) + data[last:]


def count(d, name):
    return len(re.findall(r'presName="' + re.escape(name) + r'"', d["parts"]["data"]))


def pct(attr, p):
    return f'{attr}="{round(p * 1000)}"'


def tree(d, spec):
    """A data model of the tree spec under the diagram's doc point: spec is [(label, [children...]), ...]."""
    data = d["parts"]["data"]
    doc = re.search(r'<dgm:pt modelId="([^"]+)" type="doc">.*?</dgm:pt>', data, re.S)
    pts, cxns = [doc.group(0)], []

    def add(parent, items):
        for i, (label, kids) in enumerate(items):
            node, par, sib, cxn = p4.guid(), p4.guid(), p4.guid(), p4.guid()
            pts.append(f'<dgm:pt modelId="{node}"><dgm:prSet phldrT="[Text]"/><dgm:spPr/><dgm:t><a:bodyPr/><a:lstStyle/>'
                       f'<a:p>{p4.run(label)}</a:p></dgm:t></dgm:pt>')
            pts.append(f'<dgm:pt modelId="{par}" type="parTrans" cxnId="{cxn}"><dgm:prSet/><dgm:spPr/></dgm:pt>')
            pts.append(f'<dgm:pt modelId="{sib}" type="sibTrans" cxnId="{cxn}"><dgm:prSet/><dgm:spPr/></dgm:pt>')
            cxns.append(f'<dgm:cxn modelId="{cxn}" srcId="{parent}" destId="{node}" srcOrd="{i}" destOrd="0" '
                        f'parTransId="{par}" sibTransId="{sib}"/>')
            add(node, kids)

    add(doc.group(1), spec)
    head = data[:data.index("<dgm:ptLst>")]
    return (head + "<dgm:ptLst>" + "".join(pts) + "</dgm:ptLst><dgm:cxnLst>" + "".join(cxns)
            + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>")


def conn_variant(d, uid, params="", add="", drop=None):
    """d's layout under uniqueId uid, every conn node changed: params added to its alg, constraints added to (and
    those matching the regex drop removed from) its constraint list."""
    lay = d["parts"]["layout"]
    lay, n = re.subn(r'uniqueId="[^"]*"', f'uniqueId="urn:docx4j.org/cr082/{uid}"', lay, count=1)
    assert n == 1
    if params:
        def with_params(m):
            alg = re.sub(r'<dgm:param type="(?:begSty|endSty)"[^>]*/>', "", m.group(0))
            return alg[:-2] + ">" + params + "</dgm:alg>" if alg.endswith("/>") else alg[:-len("</dgm:alg>")] + params + "</dgm:alg>"
        lay = re.sub(r'<dgm:alg type="conn"(/>|>.*?</dgm:alg>)', with_params, lay, flags=re.S)
    # each conn node's constraint list once (Basic Cycle's sibTrans chooses between two conn algs above one list)
    ends = []
    for m in re.finditer(r'<dgm:alg type="conn"', lay):
        end = lay.index("</dgm:constrLst>", m.end())
        assert lay.find("<dgm:layoutNode", m.end(), end) < 0, (d["name"], "the conn's constraint list is past a nested node")
        if end not in ends:
            ends.append(end)
    assert ends, d["name"]
    out, pos = [], 0
    for end in ends:
        start = lay.rindex("<dgm:constrLst>", 0, end) + len("<dgm:constrLst>")
        lst = lay[start:end]
        if drop:
            lst, k = re.subn(drop, "", lst)
            assert k > 0, (d["name"], drop)
        out.append(lay[pos:start] + lst + add)
        pos = end
    out.append(lay[pos:])
    return dict(d, parts=dict(d["parts"], layout="".join(out)))


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    nc = {"cache": False}

    def items(d, label, name, cases):
        """(edits, title) cases on presentation points named name; an empty edit is the diagram as it is."""
        return [(d, f"{label}, {t}, no cache", dict(nc, data=pres_edited(d, name, e)) if e else nc) for e, t in cases]

    org = read("organization-chart--hier5")
    nr = count(org, "rootText")
    every = lambda n, *attrs: {i: " ".join(attrs) for i in range(n)}  # noqa: E731
    jobs = [("h1-orgchart-scale",
             items(org, "Organization Chart", "rootText", [
                 ({}, "no edit"),
                 ({0: pct("custScaleX", 150)}, "report 1 custScaleX 150%"),
                 ({0: pct("custScaleX", 80)}, "report 1 custScaleX 80%"),
                 ({0: pct("custScaleY", 150)}, "report 1 custScaleY 150%"),
                 ({0: pct("custScaleY", 80)}, "report 1 custScaleY 80%"),
                 ({0: pct("custScaleX", 120) + " " + pct("custScaleY", 120)}, "report 1 custScaleX and Y 120%"),
                 (every(nr, pct("custScaleX", 120)), "every report custScaleX 120%"),
                 (every(nr, pct("custScaleY", 80)), "every report custScaleY 80%")])
             + items(org, "Organization Chart", "rootText1", [
                 ({0: pct("custScaleX", 150)}, "the manager custScaleX 150%"),
                 ({0: pct("custScaleY", 150)}, "the manager custScaleY 150%")]))]
    jobs.append(("h2-orgchart-move",
                 items(org, "Organization Chart", "rootText", [
                     ({0: pct("custLinFactNeighborX", 50)}, "report 1 custLinFactNeighborX 50%"),
                     ({0: pct("custLinFactNeighborX", -50)}, "report 1 custLinFactNeighborX -50%"),
                     ({0: pct("custLinFactNeighborX", 100)}, "report 1 custLinFactNeighborX 100%"),
                     ({0: pct("custLinFactNeighborY", 50)}, "report 1 custLinFactNeighborY 50%"),
                     ({0: pct("custLinFactNeighborY", -50)}, "report 1 custLinFactNeighborY -50%"),
                     ({0: pct("custLinFactNeighborX", 30) + " " + pct("custLinFactNeighborY", 30)},
                      "report 1 custLinFactNeighborX and Y 30%"),
                     ({0: pct("custLinFactX", 50)}, "report 1 custLinFactX 50%"),
                     ({0: pct("custLinFactY", 50)}, "report 1 custLinFactY 50%"),
                     ({1: pct("custLinFactNeighborX", 50)}, "report 2 custLinFactNeighborX 50%")])
                 + items(org, "Organization Chart", "rootText1", [
                     ({0: pct("custLinFactNeighborX", 50)}, "the manager custLinFactNeighborX 50%")])))
    hier = read("hierarchy--hier5")
    jobs.append(("h3-hierarchy",
                 items(hier, "Hierarchy", "text2", [
                     ({}, "no edit"),
                     ({0: pct("custScaleX", 150)}, "level 2 node 1 custScaleX 150%"),
                     ({0: pct("custScaleY", 150)}, "level 2 node 1 custScaleY 150%"),
                     (every(count(hier, "text2"), pct("custScaleX", 120)), "every level 2 node custScaleX 120%"),
                     ({0: pct("custLinFactNeighborX", 50)}, "level 2 node 1 custLinFactNeighborX 50%"),
                     ({0: pct("custLinFactNeighborY", 50)}, "level 2 node 1 custLinFactNeighborY 50%")])
                 + items(hier, "Hierarchy", "text3", [
                     ({0: pct("custLinFactNeighborX", -50)}, "level 3 node 1 custLinFactNeighborX -50%")])
                 + items(hier, "Hierarchy", "text", [
                     ({0: pct("custScaleX", 150)}, "the root custScaleX 150%")])))
    radial = read("basic-radial--hier5")
    ns = count(radial, "node")
    jobs.append(("c1-radial",
                 items(radial, "Basic Radial", "node", [
                     ({}, "no edit"),
                     ({0: pct("custScaleX", 150)}, "spoke 1 custScaleX 150%"),
                     ({0: pct("custScaleY", 150)}, "spoke 1 custScaleY 150%"),
                     ({0: pct("custScaleX", 80) + " " + pct("custScaleY", 80)}, "spoke 1 custScaleX and Y 80%"),
                     (every(ns, pct("custScaleX", 120), pct("custScaleY", 120)), "every spoke custScaleX and Y 120%"),
                     ({0: pct("custRadScaleRad", 120)}, "spoke 1 custRadScaleRad 120%"),
                     ({0: pct("custRadScaleRad", 80)}, "spoke 1 custRadScaleRad 80%"),
                     (every(ns, pct("custRadScaleRad", 120)), "every spoke custRadScaleRad 120%"),
                     ({1: pct("custRadScaleInc", 20)}, "spoke 2 custRadScaleInc 20%"),
                     ({1: pct("custRadScaleInc", -20)}, "spoke 2 custRadScaleInc -20%")])
                 + items(radial, "Basic Radial", "centerShape", [
                     ({0: pct("custScaleX", 150) + " " + pct("custScaleY", 150)}, "the hub custScaleX and Y 150%")])))
    cycle = read("basic-cycle--hier5")
    nc_ = count(cycle, "node")
    jobs.append(("c2-cycle",
                 items(cycle, "Basic Cycle", "node", [
                     ({}, "no edit"),
                     ({0: pct("custScaleX", 150) + " " + pct("custScaleY", 150)}, "node 1 custScaleX and Y 150%"),
                     (every(nc_, pct("custScaleX", 80), pct("custScaleY", 80)), "every node custScaleX and Y 80%"),
                     ({0: pct("custRadScaleRad", 120)}, "node 1 custRadScaleRad 120%"),
                     (every(nc_, pct("custRadScaleRad", 80)), "every node custRadScaleRad 80%"),
                     ({1: pct("custRadScaleInc", 20)}, "node 2 custRadScaleInc 20%")])))
    bbl, vbp = read("basic-block-list--hier5"), read("vertical-bending-process--hier5")
    jobs.append(("s1-snake",
                 items(bbl, "Basic Block List", "node", [
                     ({}, "no edit"),
                     ({0: pct("custScaleX", 150)}, "node 1 custScaleX 150%"),
                     ({0: pct("custScaleY", 150)}, "node 1 custScaleY 150%"),
                     (every(count(bbl, "node"), pct("custScaleX", 120), pct("custScaleY", 120)),
                      "every node custScaleX and Y 120%"),
                     (every(count(bbl, "node"), pct("custScaleY", 150)), "every node custScaleY 150%"),
                     ({0: pct("custLinFactNeighborX", 50)}, "node 1 custLinFactNeighborX 50%"),
                     ({0: pct("custLinFactNeighborY", 50)}, "node 1 custLinFactNeighborY 50%")])
                 + items(vbp, "Vertical Bending Process", "node", [
                     ({}, "no edit"),
                     ({0: pct("custScaleY", 150)}, "node 1 custScaleY 150%"),
                     (every(count(vbp, "node"), pct("custScaleY", 200)), "every node custScaleY 200%"),
                     (every(count(vbp, "node"), pct("custScaleX", 150)), "every node custScaleX 150%"),
                     ({1: pct("custLinFactNeighborX", 50)}, "node 2 custLinFactNeighborX 50%")])))
    pyr = read("basic-pyramid--hier5")
    jobs.append(("p1-pyramid",
                 items(pyr, "Basic Pyramid", "level", [
                     ({}, "no edit"),
                     ({0: pct("custScaleX", 80)}, "band 1 custScaleX 80%"),
                     ({1: pct("custScaleY", 150)}, "band 2 custScaleY 150%"),
                     (every(count(pyr, "level"), pct("custScaleX", 120)), "every band custScaleX 120%")])))
    lab, hlab = read("labeled-hierarchy--hier5"), read("horizontal-labeled-hierarchy--hier5")
    trees = [("1 top node, 2 children", [("Top", [("Child 1", []), ("Child 2", [])])]),
             ("1 top node, 3 children each with a child",
              [("Top", [(f"Child {i}", [(f"Grandchild {i}", [])]) for i in (1, 2, 3)])]),
             ("2 top nodes, 2 children each", [(f"Top {t}", [(f"Child {t}.{i}", []) for i in (1, 2)]) for t in (1, 2)]),
             ("3 top nodes, 1 child each", [(f"Top {t}", [(f"Child {t}", [])]) for t in (1, 2, 3)]),
             ("1 top node alone", [("Top", [])])]
    jobs.append(("l1-labeled",
                 [(lab, "Labeled Hierarchy, the gallery's data, no cache", nc)]
                 + [(lab, f"Labeled Hierarchy, {t}, no cache", dict(nc, data=tree(lab, s))) for t, s in trees]
                 + [(hlab, "Horizontal Labeled Hierarchy, the gallery's data, no cache", nc),
                    (hlab, f"Horizontal Labeled Hierarchy, {trees[2][0]}, no cache", dict(nc, data=tree(hlab, trees[2][1])))]))
    vp, bbp, bc = read("vertical-process--hier5"), read("basic-bending-process--hier5"), read("basic-cycle--hier5")
    no_arr = '<dgm:param type="begSty" val="noArr"/><dgm:param type="endSty" val="noArr"/>'
    hArH = r'<dgm:constr type="hArH"[^>]*/>'
    stem = r'<dgm:constr type="stemThick"[^>]*/>'
    k = [(conn_variant(vp, "k-vp-same"), "Vertical Process, its definition under our uniqueId"),
         (conn_variant(vp, "k-vp-harh-half", add='<dgm:constr type="hArH" refType="w" fact="0.5"/>', drop=hArH),
          "Vertical Process, hArH 0.5 w"),
         (conn_variant(vp, "k-vp-no-harh", drop=hArH), "Vertical Process, no hArH"),
         (conn_variant(vp, "k-vp-noarr", params=no_arr), "Vertical Process, no arrowheads (stemThick 0.6 w)"),
         (conn_variant(vp, "k-vp-noarr-stem", params=no_arr, add='<dgm:constr type="stemThick" refType="w" fact="0.3"/>',
                       drop=stem), "Vertical Process, no arrowheads, stemThick 0.3 w"),
         (conn_variant(vp, "k-vp-noarr-nostem", params=no_arr, drop=stem), "Vertical Process, no arrowheads, no stemThick"),
         (conn_variant(bbp, "k-bbp-harh-half", add='<dgm:constr type="hArH" refType="h" fact="0.5"/>'),
          "Basic Bending Process, hArH 0.5 h"),
         (conn_variant(bbp, "k-bbp-noarr", params=no_arr), "Basic Bending Process, no arrowheads"),
         (conn_variant(bc, "k-bc-harh-half", add='<dgm:constr type="hArH" refType="h" fact="0.5"/>'),
          "Basic Cycle, hArH 0.5 h")]
    jobs.append(("k1-connectors", [(d, f"{t}, the gallery's data, no cache", nc) for d, t in k]))
    n = fp_build(out, control, "cr082-step3", jobs)
    print(f"staged cr082-step3 ({len(jobs)} jobs, {n} diagrams), with its control")


def fp_build(out, control, set_name, docs):
    """build_phase4_fit_probes's build: one job a doc, staged, with two controls."""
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


if __name__ == "__main__":
    main()
