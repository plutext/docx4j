#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 8, the two fits its second step left open (phase8-findings.md 7.4, 7.5, 7.11; Jason 2026-11-26: "do
the Word round for Bubble Picture List and Bullet Timeline", on his standing word for CR-082 rounds): one Word round,
cr082-fit8, every diagram with no cache, so that Word lays each out at open and caches it.

    python3 -I build_phase8_fit_probes.py <gallery>/docx <control.docx> <staging-dir>

Bubble Picture List (7.4: its children's paragraphs at lnSpCh 15%, Word 31 where the engine fits 35):
- bp1-gallery  the gallery's hier5 as it is, and its tree generated again with no presentation points.
- bp2-kids     three parents, each with 0, 1, 2, 3 or 5 one-word children: what a 15% line adds to the block.
- bp3-wrap     three parents, the first with one child of 1 to 12 words: a child paragraph wrapped at 15%.
- bp4-parents  three parents of 1 to 6 words, no children: the 90% block alone.
- bp5-frames   the gallery's tree at 0.6, 0.8, 1.25 and 1.6 of its frame, and at half and twice its height.
- bp6-count    1, 2, 4, 6 and 8 parents, each with one child (the layout's other branches).
Bullet Timeline (7.5: L1 20 for Word's 15, L2 15 for 11; L2 = 0.75 x L1, op equ; boxes 5.7 pt wider than Word's):
- bt1-gallery  the gallery's hier5 and Bullet Timeline Inverted hier5 as they are, and hier5 generated again.
- bt2-l1len    four nodes, node 2's label 2 to 9 words long and one long word, node 2 with one child "Detail":
               where Word shrinks L1 (one line or two), and L2's share at each L1 size.
- bt3-widths   the gallery's tree at 400 to 1000 pt wide, 400 high: L1 through several sizes, L2 the share rounded.
- bt4-count    1, 2, 3, 5, 6 and 8 nodes of one word, the first with a child: the lin's spacing (sibTrans -0.5 of a
               composite; the lte-2 branch).
- bt5-l2       four one-word nodes, the first's description long (one sentence of 12 or 25 words; 3, 6 or 10
               bullets): does L1 come down with L2 (the unmeasured U1), or L2 alone?
- bt6-inverted Bullet Timeline Inverted: 3 and 5 nodes, node 2's long label, the first's 6 bullets.
The rules of phase 8's second step, read from PowerPoint's caches (the unmeasured U5):
- u5-step2     Basic Pyramid flat3/hier5/hier8, Inverted Pyramid, Picture Organization Chart, Numbered Dots Vertical,
               Small Dots Horizontal hier5/hier8, each the gallery's as it is.
The gallery's files and Word's saves stay on the share (phase 0 section 2); only this script is committed."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import fp_build  # noqa: E402

EMU_PT = 12700
BOLD = '<a:pPr><a:defRPr b="1"/></a:pPr>'
WORDS = ("Node Two has a longer label than all of the others").split()
SENTENCE = ("The description of this event runs on for a good many words so that it has to wrap over several lines "
            "of the box before it ends here").split()


def tree(d, spec, bold_top=False):
    """A data model of spec (items (label, [children...])) under the diagram's own doc point, no presentation points;
    bold_top: the top level's paragraphs as Bullet Timeline's gallery data has them (defRPr b)."""
    data = d["parts"]["data"]
    doc = re.search(r'<dgm:pt modelId="([^"]+)" type="doc">.*?</dgm:pt>', data, re.S)
    pts, cxns = [doc.group(0)], []

    def add(parent, items, depth):
        for i, (label, kids) in enumerate(items):
            node, par, sib, cxn = p4.guid(), p4.guid(), p4.guid(), p4.guid()
            ppr = BOLD if bold_top and depth == 0 else ""
            pts.append(f'<dgm:pt modelId="{node}"><dgm:prSet phldrT="[Text]"/><dgm:spPr/><dgm:t><a:bodyPr/>'
                       f'<a:lstStyle/><a:p>{ppr}{p4.run(label)}</a:p></dgm:t></dgm:pt>')
            pts.append(f'<dgm:pt modelId="{par}" type="parTrans" cxnId="{cxn}"><dgm:prSet/><dgm:spPr/></dgm:pt>')
            pts.append(f'<dgm:pt modelId="{sib}" type="sibTrans" cxnId="{cxn}"><dgm:prSet/><dgm:spPr/></dgm:pt>')
            cxns.append(f'<dgm:cxn modelId="{cxn}" srcId="{parent}" destId="{node}" srcOrd="{i}" destOrd="0" '
                        f'parTransId="{par}" sibTransId="{sib}"/>')
            add(node, kids, depth + 1)

    add(doc.group(1), spec, 0)
    head = data[:data.index("<dgm:ptLst>")]
    return (head + "<dgm:ptLst>" + "".join(pts) + "</dgm:ptLst><dgm:cxnLst>" + "".join(cxns)
            + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>")


def leaf(label):
    return (label, [])


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    nc = {"cache": False}
    bub, bt, bti = read("bubble-picture-list--hier5"), read("bullet-timeline--hier5"), read("bullet-timeline-inverted--hier5")
    for d in (bub, bt, bti):
        assert (d["cx"], d["cy"]) == (650 * EMU_PT, 400 * EMU_PT), (d["name"], d["cx"], d["cy"])

    def item(d, title, spec=None, w=650, h=400, bold=False):
        dd = p4.sized(d, round(w * EMU_PT), round(h * EMU_PT))
        kw = dict(nc, data=tree(d, spec, bold)) if spec is not None else nc
        return (dd, f"{title}, {w:g} x {h:g} pt, no cache", kw)

    BUB = "Bubble Picture List"
    bub_h5 = [("Node One", [leaf("Node Two has a longer label")]), leaf("Node Three"), ("Node Four", [leaf("Node Five")])]
    jobs = [("bp1-gallery", [item(bub, f"{BUB} hier5 as the gallery has it"),
                             item(bub, f"{BUB} hier5 generated again", bub_h5)])]
    jobs.append(("bp2-kids", [item(bub, f"{BUB}, three parents with {k} children each",
                                   [(f"Node {i}", [leaf(f"Item {j}") for j in range(1, k + 1)]) for i in range(1, 4)])
                              for k in (0, 1, 2, 3, 5)]))
    jobs.append(("bp3-wrap", [item(bub, f"{BUB}, the first parent's child {n} words",
                                   [("Node 1", [leaf(" ".join(SENTENCE[:n]))]), leaf("Node 2"), leaf("Node 3")])
                              for n in (1, 2, 4, 6, 9, 12)]))
    jobs.append(("bp4-parents", [item(bub, f"{BUB}, parents of {n} words, no children",
                                      [leaf(" ".join(WORDS[:n])), leaf("Node Three"), leaf("Node Four")])
                                 for n in (1, 2, 4, 6)]))
    jobs.append(("bp5-frames", [item(bub, f"{BUB} hier5 at {f:g} of the frame", bub_h5, 650 * f, 400 * f) for f in (0.6, 0.8, 1.25, 1.6)]
                 + [item(bub, f"{BUB} hier5 at {f:g} of the height", bub_h5, 650, 400 * f) for f in (0.5, 2)]))
    jobs.append(("bp6-count", [item(bub, f"{BUB}, {n} parents with one child each",
                                    [(f"Node {i}", [leaf(f"Item {i}")]) for i in range(1, n + 1)]) for n in (1, 2, 4, 6, 8)]))

    BT = "Bullet Timeline"
    bt_h5 = [leaf("Node One"), ("Node Two has a longer label", [leaf("Node Three")]), leaf("Node Four"), leaf("Node Five")]

    def four(label2, kids1=(), kids2=(leaf("Detail"),)):
        return [("Node 1", list(kids1)), (label2, list(kids2)), leaf("Node 3"), leaf("Node 4")]

    jobs.append(("bt1-gallery", [item(bt, f"{BT} hier5 as the gallery has it"),
                                 item(bti, f"{BT} Inverted hier5 as the gallery has it"),
                                 item(bt, f"{BT} hier5 generated again", bt_h5, bold=True)]))
    jobs.append(("bt2-l1len", [item(bt, f"{BT}, node 2's label {n} words", four(" ".join(WORDS[:n])), bold=True)
                               for n in (2, 3, 4, 5, 6, 9)]
                 + [item(bt, f"{BT}, node 2's label one long word", four("Supercalifragilisticexpialidocious"), bold=True)]))
    jobs.append(("bt3-widths", [item(bt, f"{BT} hier5 {w} pt wide", bt_h5, w, 400, bold=True) for w in (400, 500, 600, 700, 800, 1000)]))
    jobs.append(("bt4-count", [item(bt, f"{BT}, {n} nodes of one word, the first with a child",
                                    [(f"Node {i}", [leaf("Detail")] if i == 1 else []) for i in range(1, n + 1)], bold=True)
                               for n in (1, 2, 3, 5, 6, 8)]))
    l2 = [("one sentence of 12 words", [leaf(" ".join(SENTENCE[:12]))]),
          ("one sentence of 25 words", [leaf(" ".join(SENTENCE[:25]))])]
    l2 += [(f"{k} bullets", [leaf(f"Bullet point {j}") for j in range(1, k + 1)]) for k in (3, 6, 10)]
    jobs.append(("bt5-l2", [item(bt, f"{BT}, four nodes of one word, the first's description {t}",
                                 [("Node 1", kids), leaf("Node 2"), leaf("Node 3"), leaf("Node 4")], bold=True) for t, kids in l2]))
    jobs.append(("bt6-inverted", [
        item(bti, f"{BT} Inverted, 3 nodes of one word, the first with a child",
             [("Node 1", [leaf("Detail")]), leaf("Node 2"), leaf("Node 3")], bold=True),
        item(bti, f"{BT} Inverted, 5 nodes of one word, the first with a child",
             [("Node 1", [leaf("Detail")])] + [leaf(f"Node {i}") for i in range(2, 6)], bold=True),
        item(bti, f"{BT} Inverted, node 2's label 9 words", four(" ".join(WORDS[:9])), bold=True),
        item(bti, f"{BT} Inverted, the first's description 6 bullets",
             [("Node 1", [leaf(f"Bullet point {j}") for j in range(1, 7)]), leaf("Node 2"), leaf("Node 3"), leaf("Node 4")],
             bold=True)]))

    u5 = ["basic-pyramid--flat3", "basic-pyramid--hier5", "basic-pyramid--hier8", "inverted-pyramid--hier5",
          "picture-organization-chart--hier5", "numbered-dots-vertical--hier5", "small-dots-horizontal--hier5",
          "small-dots-horizontal--hier8"]
    jobs.append(("u5-step2", [(read(n), f"{n} as the gallery has it, no cache", nc) for n in u5]))

    n = fp_build(out, control, "cr082-fit8", jobs)
    print(f"staged cr082-fit8 ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
