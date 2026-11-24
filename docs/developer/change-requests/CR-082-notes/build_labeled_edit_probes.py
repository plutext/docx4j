#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082, Labeled Hierarchy's hand edits (phase 5 findings section 10; Jason 2026-11-24: "do the Labeled Hierarchy
hand edits round"; run on his standing word for CR-082 rounds): one Word round, cr082-lhedit, every diagram with no
cache, so that Word lays each out at open and caches it. The survey's three Labeled Hierarchies that are off carry
hand scales and moves on level1Shape and level2Shape (directly under their hierRoot, not in a composite):
custScaleX/Y 75 % to 610 %, custLinFactNeighborX/Y and custLinFactX/Y up to 500 %.

    python3 -I build_labeled_edit_probes.py <gallery>/docx <control.docx> <staging-dir> [shrink]

With shrink, round cr082-lhedit2 instead: cr082-lhedit showed that a level shape shrunk in height (custScaleY under
100 %) leaves Word's tree smaller than its drawn extent allows, by a second step of the fit on a 1/1024 grid whose
measure it doesn't explain. One shape at a time, at stepped heights:
- lf1-root    level1Shape custScaleY 50, 70, 80, 90, 95 %; 70 % at 432 x 312.5 and 387 x 125 pt;
- lf2-leaf    Node Five (a leaf, bottom row) 50, 70, 90 %; Node Five and Node Four 70 %; Node Four alone 70 %;
- lf3-middle  Node Two (over Node Five) 70, 90 %; Node Three 50 %; Node Two and Node Three 50 %; Node Two and
              Node Five 70 %.

All on the gallery's Labeled Hierarchy (hier5: Node One over Node Two, with Node Five, and Node Three, with Node
Four; one top node, so no bands), 650 x 400 pt unless stated. level2Shape in data order: Two, Five, Three, Four.
- le1-scale   no edit (its control); level1Shape custScaleX 150 %, custScaleY 150 %, 166.3 % / 91.2 %, 400 % / 200 %;
              Node Two custScaleX 150 %, 50 %, custScaleY 150 %, 50 %; Node Five (a leaf) and Node Three (over a
              child) custScaleX 150 %; every level2Shape custScaleX 150 %, custScaleY 85 %, both 88 % / 78 %.
- le2-move    level1Shape custLinFactNeighborX +-30 %, NeighborY +-30 %, custLinFactX 30 %, custLinFactY 30 %; Node
              Two NeighborX +-30 %, NeighborY +-30 %; Node Five NeighborY -30 %; Node Two custScaleX 150 % and
              NeighborX 50 %; every level2Shape NeighborX 30 %; Node Two custLinFactY 50 % and NeighborY 50 % (both
              forms); Node Three all four moves (custLinFactX/Y -26 % / -34 %, Neighbor -100 %: a survey node's).
- le3-survey  the survey's edits on the gallery's tree, at the survey frames and at 650 x 400: s82-00e97867c4's
              (moves of 30 to 69 %, three shapes also scaled 77 to 91 %; 432 x 312.5 pt), scales alone, moves
              alone; s82-0b1e20ee77's (scales 123 to 166 %, a 7 % move; 387 x 125 pt), scales alone; one node of
              s82-263fd318d6's (custScaleX 408 %, custScaleY 217 %, custLinFactY -300 %, NeighborY -369 %;
              446.25 x 576 pt); the unedited tree at the three survey frames.
The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import count, fp_build, pct, pres_edited  # noqa: E402

EMU_PT = 12700
TWO, FIVE, THREE, FOUR = 0, 1, 2, 3


def main():
    gallery, control, out = sys.argv[1:4]
    lab = bp.read_diagram(os.path.join(gallery, "labeled-hierarchy--hier5.docx"))
    assert count(lab, "level1Shape") == 1 and count(lab, "level2Shape") == 4, (
        count(lab, "level1Shape"), count(lab, "level2Shape"))
    nc = {"cache": False}

    def edited(edits):
        data = None
        for name, e in edits.items():
            d = dict(lab, parts=dict(lab["parts"], data=data)) if data else lab
            data = pres_edited(d, name, e)
        return data

    def item(edits, title, w=650, h=400):
        d = lab if (w, h) == (650, 400) else p4.sized(lab, round(w * EMU_PT), round(h * EMU_PT))
        data = edited(edits) if edits else None
        return (d, f"Labeled Hierarchy, {title}, {w:g} x {h:g} pt, no cache", dict(nc, data=data) if data else nc)

    def a(**kv):
        """attributes: X, Y custScale; NX, NY custLinFactNeighbor; LX, LY custLinFact (percent)."""
        names = {"X": "custScaleX", "Y": "custScaleY", "LX": "custLinFactX", "LY": "custLinFactY",
                 "NX": "custLinFactNeighborX", "NY": "custLinFactNeighborY"}
        return " ".join(pct(names[k], v) for k, v in kv.items())

    L1 = lambda **kv: {"level1Shape": {0: a(**kv)}}  # noqa: E731
    L2 = lambda i, **kv: {"level2Shape": {i: a(**kv)}}  # noqa: E731
    every = lambda **kv: {"level2Shape": {i: a(**kv) for i in range(4)}}  # noqa: E731

    jobs = [("le1-scale", [
        item({}, "no edit"),
        item(L1(X=150), "level1Shape custScaleX 150%"),
        item(L1(Y=150), "level1Shape custScaleY 150%"),
        item(L1(X=166.316, Y=91.241), "level1Shape custScaleX 166.316% custScaleY 91.241%"),
        item(L1(X=400, Y=200), "level1Shape custScaleX 400% custScaleY 200%"),
        item(L2(TWO, X=150), "Node Two custScaleX 150%"),
        item(L2(TWO, X=50), "Node Two custScaleX 50%"),
        item(L2(TWO, Y=150), "Node Two custScaleY 150%"),
        item(L2(TWO, Y=50), "Node Two custScaleY 50%"),
        item(L2(FIVE, X=150), "Node Five custScaleX 150%"),
        item(L2(THREE, X=150), "Node Three custScaleX 150%"),
        item(every(X=150), "every level2Shape custScaleX 150%"),
        item(every(Y=85), "every level2Shape custScaleY 85%"),
        item(every(X=88, Y=78), "every level2Shape custScaleX 88% custScaleY 78%")])]

    jobs.append(("le2-move", [
        item(L1(NX=30), "level1Shape custLinFactNeighborX 30%"),
        item(L1(NX=-30), "level1Shape custLinFactNeighborX -30%"),
        item(L1(NY=30), "level1Shape custLinFactNeighborY 30%"),
        item(L1(NY=-30), "level1Shape custLinFactNeighborY -30%"),
        item(L1(LX=30), "level1Shape custLinFactX 30%"),
        item(L1(LY=30), "level1Shape custLinFactY 30%"),
        item(L2(TWO, NX=30), "Node Two custLinFactNeighborX 30%"),
        item(L2(TWO, NX=-30), "Node Two custLinFactNeighborX -30%"),
        item(L2(TWO, NY=30), "Node Two custLinFactNeighborY 30%"),
        item(L2(TWO, NY=-30), "Node Two custLinFactNeighborY -30%"),
        item(L2(FIVE, NY=-30), "Node Five custLinFactNeighborY -30%"),
        item(L2(TWO, X=150, NX=50), "Node Two custScaleX 150% and custLinFactNeighborX 50%"),
        item(every(NX=30), "every level2Shape custLinFactNeighborX 30%"),
        item(L2(TWO, LY=50, NY=50), "Node Two custLinFactY 50% and custLinFactNeighborY 50%"),
        item(L2(THREE, LX=-26.106, LY=-33.983, NX=-100, NY=-100),
             "Node Three custLinFactX -26.106% custLinFactY -33.983% NeighborX -100% NeighborY -100%")]))

    # s82-00e97867c4's edits, its nodes mapped onto the gallery's tree in order (its second child's first child on
    # Node Four)
    s00_scale = {"level2Shape": {FIVE: a(Y=77.27), FOUR: a(X=91.37, Y=78.056)}}
    s00_move = {"level1Shape": {0: a(NX=61.857, NY=-68.544)},
                "level2Shape": {TWO: a(NX=59.573, NY=-53.571), FIVE: a(NX=59.575, NY=34.173),
                                THREE: a(NX=31.821, NY=-56.33), FOUR: a(NX=53.14, NY=32.759)}}
    s00 = {"level1Shape": s00_move["level1Shape"],
           "level2Shape": {i: " ".join(x for x in (s00_scale["level2Shape"].get(i), s00_move["level2Shape"][i]) if x)
                           for i in range(4)}}
    s0b = {"level1Shape": {0: a(X=166.316, Y=91.241)},
           "level2Shape": {TWO: a(X=123.487, Y=87.676), THREE: a(X=146.121, Y=87.319, NX=7.168, NY=-0.529)}}
    s0b_scale = {"level1Shape": s0b["level1Shape"],
                 "level2Shape": {TWO: a(X=123.487, Y=87.676), THREE: a(X=146.121, Y=87.319)}}
    s26 = L1(X=407.579, Y=216.637, LY=-300, NX=-10.801, NY=-368.95)
    jobs.append(("le3-survey", [
        item(s00, "s82-00e97867c4's edits", 432, 312.5),
        item(s00_scale, "s82-00e97867c4's scales alone", 432, 312.5),
        item(s00_move, "s82-00e97867c4's moves alone", 432, 312.5),
        item(s00, "s82-00e97867c4's edits"),
        item(s0b, "s82-0b1e20ee77's edits", 387, 125),
        item(s0b_scale, "s82-0b1e20ee77's scales alone", 387, 125),
        item(s0b, "s82-0b1e20ee77's edits"),
        item(s26, "a node of s82-263fd318d6's on level1Shape", 446.25, 576),
        item({}, "no edit", 432, 312.5),
        item({}, "no edit", 387, 125),
        item({}, "no edit", 446.25, 576)]))
    if sys.argv[4:5] in (["trees-bare"], ["trees-edit"]):
        # trees-bare <set> | trees-edit <set> <own dir>
        trees(lab, gallery, control, out, sys.argv[4], sys.argv[5], sys.argv[6] if len(sys.argv) > 6 else None)
        return
    if sys.argv[4:] == ["shrink"]:
        jobs = [("lf1-root", [item(L1(Y=s), f"level1Shape custScaleY {s:g}%") for s in (50, 70, 80, 90, 95)]
                 + [item(L1(Y=70), "level1Shape custScaleY 70%", w, h) for w, h in ((432, 312.5), (387, 125))]),
                ("lf2-leaf", [item(L2(FIVE, Y=s), f"Node Five custScaleY {s:g}%") for s in (50, 70, 90)]
                 + [item({"level2Shape": {FIVE: a(Y=70), FOUR: a(Y=70)}}, "Node Five and Node Four custScaleY 70%"),
                    item(L2(FOUR, Y=70), "Node Four custScaleY 70%")]),
                ("lf3-middle", [item(L2(TWO, Y=s), f"Node Two custScaleY {s:g}%") for s in (70, 90)]
                 + [item(L2(THREE, Y=50), "Node Three custScaleY 50%"),
                    item({"level2Shape": {TWO: a(Y=50), THREE: a(Y=50)}}, "Node Two and Node Three custScaleY 50%"),
                    item({"level2Shape": {TWO: a(Y=70), FIVE: a(Y=70)}}, "Node Two and Node Five custScaleY 70%")])]
        n = fp_build(out, control, "cr082-lhedit2", jobs)
        print(f"staged cr082-lhedit2 ({len(jobs)} jobs, {n} diagrams), with its control")
        return
    n = fp_build(out, control, "cr082-lhedit", jobs)
    print(f"staged cr082-lhedit ({len(jobs)} jobs, {n} diagrams), with its control")


def branches(n, depth=2, prefix="ABCDEFG"):
    """A root over n branches, each a chain depth deep (A over A1 over A2 ...)."""
    def chain(name, d):
        return (name, [chain(name[0] + str(int(name[1:] or 0) + 1), d - 1)] if d > 1 else [])
    return [("Root", [chain(prefix[i], depth) for i in range(n)])]


# round cr082-lhedit3: (job, [(tree, frame w, h, {node text: custScaleY %}, title)]); the presentation model is
# docx4j's (DiagramCache.write), the edits on each node's level shape (level1Shape for Root, else level2Shape)
TREES = [
    ("lt1-three", [(branches(3), 650, 400, {}, "three branches of two, no edit"),
                   (branches(3), 650, 400, {"A1": 50}, "three branches of two, A1 50%"),
                   (branches(3), 650, 400, {"A1": 50, "B1": 50, "C1": 50}, "three branches of two, every leaf 50%"),
                   (branches(3), 650, 400, {"A": 50}, "three branches of two, A 50%"),
                   (branches(3), 650, 400, {"Root": 50}, "three branches of two, Root 50%"),
                   (branches(3), 432, 312.5, {}, "three branches of two, no edit"),
                   (branches(3), 432, 312.5, {"A1": 50}, "three branches of two, A1 50%")]),
    ("lt2-four", [(branches(4), 650, 300, {}, "four branches of two, no edit"),
                  (branches(4), 650, 300, {"A1": 50}, "four branches of two, A1 50%"),
                  (branches(4), 650, 300, {"A1": 50, "B1": 50, "C1": 50, "D1": 50}, "four branches of two, every leaf 50%"),
                  (branches(4), 650, 300, {"A": 50}, "four branches of two, A 50%"),
                  (branches(4), 650, 300, {"Root": 50}, "four branches of two, Root 50%")]),
    ("lt3-uneven", [([("Root", [("A", [("A1", [("A2", [])])]), ("B", [])])], 650, 400, {}, "A over A1 over A2, and B, no edit"),
                    ([("Root", [("A", [("A1", [("A2", [])])]), ("B", [])])], 650, 400, {"B": 50},
                     "A over A1 over A2, and B, B 50%"),
                    ([("Root", [("A", [("A1", [("A2", [])])]), ("B", [])])], 650, 400, {"A2": 50},
                     "A over A1 over A2, and B, A2 50%"),
                    ([("Root", [("A", [("A1", [])]), ("B", [("B1", [])])])], 650, 400, {"A1": 30}, "the gallery's shape, A1 30%"),
                    ([("Root", [("A", [("A1", [])]), ("B", [("B1", [])])])], 650, 400, {"A1": 60}, "the gallery's shape, A1 60%"),
                    ([("Root", [("A", [("A1", [])]), ("B", [("B1", [])])])], 650, 400, {"A1": 80}, "the gallery's shape, A1 80%"),
                    ([("Root", [("A", [("A1", [])]), ("B", [("B1", [])])])], 650, 400, {"Root": 30}, "the gallery's shape, Root 30%"),
                    ([("Root", [("A", [("A1", [])]), ("B", [("B1", [])])])], 650, 400, {"Root": 60}, "the gallery's shape, Root 60%")]),
]


UNEVEN = [("Root", [("A", [("A1", [("A2", [])])]), ("B", [])])]
GALLERY_SHAPE = [("Root", [("A", [("A1", [])]), ("B", [("B1", [])])])]

# round cr082-lhedit4: the rule found from rounds 1 to 3 (findings section 11), each probe's predicted step g (of
# 1024) in its title, written before Word ran it
TREES4 = [
    ("lv1-uneven", [(UNEVEN, 650, 400, {"A": 50}, "A over A1 over A2, and B, A 50% (predicted g 998)"),
                    (UNEVEN, 650, 400, {"A1": 50}, "A over A1 over A2, and B, A1 50% (predicted g 1011)"),
                    (UNEVEN, 650, 400, {"B": 30}, "A over A1 over A2, and B, B 30% (predicted g 990)"),
                    (UNEVEN, 650, 400, {"B": 70}, "A over A1 over A2, and B, B 70% (predicted g 1009)"),
                    (branches(3), 432, 260, {"Root": 30}, "three branches of two, Root 30% (predicted g 1014)"),
                    (branches(4), 650, 285, {"Root": 30}, "four branches of two, Root 30% (predicted g 996)")]),
    ("lv2-pairs", [(GALLERY_SHAPE, 650, 400, {"Root": 50, "A1": 50}, "the gallery's shape, Root and A1 50% (predicted g 938)"),
                   (GALLERY_SHAPE, 650, 400, {"A": 50, "B1": 50}, "the gallery's shape, A and B1 50% (predicted g 989)"),
                   (GALLERY_SHAPE, 650, 400, {"A": 50, "A1": 50}, "the gallery's shape, A and A1 50% (predicted g 993)"),
                   (GALLERY_SHAPE, 650, 400, {"A": 150, "A1": 50}, "the gallery's shape, A 150% and A1 50% (predicted g 1024)"),
                   (GALLERY_SHAPE, 650, 400, {"Root": 50, "A": 50, "B": 50},
                    "the gallery's shape, Root, A and B 50% (predicted g 903)")]),
]
SETS = {"cr082-lhedit3": TREES, "cr082-lhedit4": TREES4}


def trees(lab, gallery, control, out, mode, set_name, own):
    """trees-bare: the round's documents without presentation points into <out>, for the temporary docx4j step that
    writes them one (DiagramCache.write, cache then dropped); trees-edit <own dir>: the edits added, staged in <out>."""
    import re
    import shutil
    import zipfile
    from build_phase4_step3_probes import tree
    if mode == "trees-bare":
        os.makedirs(out)
        for stem, items in SETS[set_name]:
            docs = [(p4.sized(lab, round(w * EMU_PT), round(h * EMU_PT)),
                     f"Labeled Hierarchy, {title}, {w:g} x {h:g} pt, no cache", {"cache": False, "data": tree(lab, spec)})
                    for spec, w, h, edits, title in items]
            bp.diagrams_doc(os.path.join(out, stem + ".docx"), stem, docs)
        print(f"built {len(SETS[set_name])} bare documents in {out}")
        return
    root = os.path.join(out, set_name)
    os.makedirs(root)
    n = 0
    for stem, items in SETS[set_name]:
        src = os.path.join(own, stem + ".docx")
        f = os.path.join(root, stem)
        os.makedirs(f)
        with zipfile.ZipFile(src) as z:
            names = z.namelist()
            body = {k: z.read(k) for k in names}
        # each diagram's data part, in document order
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
            for text, s in edits.items():
                node = re.findall(r'<dgm:pt modelId="([^"]+)"(?: type="node")?>(?:(?!</dgm:pt>).)*?<a:t>' + re.escape(text)
                                  + r'</a:t>', data, re.S)
                assert len(node) == 1, (stem, title, text, node)
                name = "level1Shape" if text == "Root" else "level2Shape"
                tags = list(re.finditer(r'<dgm:prSet\b[^>]*presAssocID="' + re.escape(node[0]) + r'"[^>]*presName="'
                                        + name + r'"[^>]*?(/?)>', data))
                assert len(tags) == 1, (stem, title, text, len(tags))
                m = tags[0]
                head = m.group(0)[:-2] if m.group(1) else m.group(0)[:-1]
                data = data[:m.start()] + head + " " + pct("custScaleY", s) + ("/>" if m.group(1) else ">") + data[m.end():]
                n += 1
            body[part] = data.encode("utf-8")
        assert not any("diagrams/drawing" in k for k in names), stem
        with zipfile.ZipFile(os.path.join(f, stem + ".docx"), "w", zipfile.ZIP_DEFLATED) as z:
            for k in names:
                z.writestr(k, body[k])
        bp.job(f, stem)
    p4.stage(out, set_name, [s for s, _ in SETS[set_name]])
    ctl = []
    for k in ("a", "b"):
        s = f"{set_name}-mu-control-{k}"
        c = os.path.join(out, set_name + "-control", s)
        os.makedirs(c)
        shutil.copyfile(control, os.path.join(c, "mu-00-control.docx"))
        with open(os.path.join(c, "job.json"), "w") as fh:
            import json
            json.dump({"verb": "save", "input": "mu-00-control.docx", "formats": ["docx", "pdf"], "timeoutSeconds": 120}, fh)
        ctl.append(s)
    p4.stage(out, set_name + "-control", ctl)
    jobs = SETS[set_name]
    print(f"staged {set_name} ({len(jobs)} jobs, {sum(len(i) for _, i in jobs)} diagrams, {n} edits), with its control")


if __name__ == "__main__":
    main()
