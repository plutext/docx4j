#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 8, the ninth step's open questions (phase8-findings.md section 14.4, U33 to U37): one Word round,
cr082-open2, every diagram with no cache, so that Word lays each out at open and caches it. Purpose-built content (the
gallery's diagrams and generated one-word nodes, round figures); one job a question and layout, each job's first
diagram the unedited pair, each probe one edit unless stated. The helpers are build_phase8_open_probes.py's; its
generated rings carry Word's own presentation-point numbering (with_pres).

    python3 -I build_phase8_open2_probes.py <gallery>/docx <control.docx> <staging-dir>

- q01-U33-radial6, q02-U33-cycle1   the ring's connectors beside a node moved by custRadScaleRad (round cr082-open:
  Word draws the two arcs touching a moved node through its new place; the engine leaves them on the ring). Radial
  Cycle's second spoke (lower right, room on every side) at 80, 120 and 140 %, and the second at 120 % with the third
  at 80 % (an arc with both ends moved); the same at four spokes (the second at 80 and 120 %, the second and third
  both at 120 %) and five (80, 120). Text Cycle's first node (upper right) at 80, 120, 140 %, the first at 120 % with
  the third at 80 %; at four and five nodes 80 and 115 % (120 would meet the frame's top). Tells apart: the arc's
  circle through the moved node's centre, through its edge, or of the stated diameter through its two ends (the
  box's size changes in the first two readings, stays in the third); whether an arc with both ends moved keeps the
  stated diameter; the same rule across counts and across the two layouts (Radial Cycle's blockArcs are spacers
  placed by the cycle, Text Cycle's circular arrows routed connectors).
- q03-U34-cycle8   the swap to leftCircularArrow (50 and 70 % tall swapped, 90 % not, arrowWedge2 at 70 % not):
  arrowWedge1 at custScaleY 60, 75, 80, 85 and 95 %, arrowWedge2 and arrowWedge3 at 50 %, arrowWedge1 at custScaleX
  50 and 90 %. Tells apart: the threshold between 70 and 90 (or none: a swap by the wedge's angles alone), whether
  the other wedges ever swap, whether a narrow box swaps.
- q04-U35-list1   Vertical Box List's childText with its own custom text (82.59 pt for the engine's 81.15 at 12 pt):
  custT on the children alone at 8, 12, 18 and 24 pt, and the children at 12 with the parents at 30. Tells apart:
  the growth over the base (73.42) per size, so the line height and insets Word uses for a custom childText can be
  read, and whether the parents' size enters.
- q05-U36-vlist2   the row the search settles on when a parentText is hand-scaled along the column (Word 35 at 70 %,
  the engine 39): the first parentText at custScaleY 70 % with every parent's text custom at 20, 28, 35 and 44 pt
  (the search skipped; the grown rows at known sizes), the unscaled column with the parents custom at 28 and 35 (the
  growth without the scale), and every parentText at 70 % with the parents at 35. Tells apart: the grown row's
  height per size (Word's 94.80 at 35: 1.296 em of text and 0.6 em of insets, or other), with and without the scale,
  so the engine's 2 pt can be placed in the text height, the insets or the slack.
- q06-U37-cyclematrix, q07-U37-basicmatrix, q08-U37-gridmatrix   a nested composite that aligns its own content with
  one part scaled past one side: Cycle Matrix's circle composite (quadrant4, lower right, and quadrant1, upper left,
  at custScaleX 150 %) and its children composite (child1 at 150 %, inside a group that aligns nothing); Basic Matrix's
  quad4 and Grid Matrix's rect4 at 150 % (direct children of the root: the root's own centring, the control). Tells
  apart: whether an aligning nested composite's content past its box moves the root's content (counted in full),
  moves nothing (its box), or re-centres only within the nested composite.
The gallery's files and Word's saves stay on the share (phase 0 section 2); only this script is committed."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import count, fp_build, pct, tree  # noqa: E402
from build_phase8_fit_probes import leaf  # noqa: E402
from build_phase8_open_probes import custom_on, custom_parents, edited, item, one_edit, with_cust_t, with_pres  # noqa: E402

EMU_PT = 12700


def custom_children(data, sz):
    """custT at sz on every content point under a node (not under the doc), its runs at sz (hundredths of a point)."""
    doc = re.search(r'<dgm:pt modelId="([^"]+)" type="doc">', data).group(1)
    kids = [m.group(2) for m in re.finditer(r'<dgm:cxn modelId="[^"]+"(?: type="parOf")? srcId="([^"]+)" destId="([^"]+)" srcOrd', data)
            if m.group(1) != doc]
    assert kids, "no child"
    for k in kids:
        data = custom_on(data, k, sz)
    return data


def rad_job(d, hub, first_label):
    """A ring's second (hub) or first (plain) node moved along its radius, on the gallery's three nodes and on generated
    rings of four and five; an arc with both ends moved where two nodes move."""
    name = d["name"]
    a, b = (1, 2) if hub else (0, 2)
    items = [item(d, f"{name}, no edit")]
    for p in (80, 120, 140):
        items.append(one_edit(d, "node", a, pct("custRadScaleRad", p), f"custRadScaleRad {p}%"))
    items.append(item(d, f"{name}, the {first_label} node custRadScaleRad 120% and the third 80%",
                      edited(d, [("node", a, pct("custRadScaleRad", 120)), ("node", b, pct("custRadScaleRad", 80))])))
    for n, pcts in ((4, (80, 120 if hub else 115)), (5, (80, 120 if hub else 115))):
        data = tree(d, [("Hub", [leaf(f"Spoke {i}") for i in range(1, n + 1)])]) if hub else p4.generated(d, n)
        off = 1 if hub else 0
        what = f"{n} spokes" if hub else f"{n} nodes"
        items.append(item(d, f"{name}, {what} of one word, no edit", data))
        for p in pcts:
            items.append(item(d, f"{name}, {what}, the {first_label} node custRadScaleRad {p}%",
                              with_pres(d, data, "node", off + a, pct("custRadScaleRad", p), a, n)))
        if n == 4:
            both = with_pres(d, data, "node", off + a, pct("custRadScaleRad", pcts[1]), a, n)
            both = with_pres(d, both, "node", off + a + 1, pct("custRadScaleRad", pcts[1]), a + 1, n)
            items.append(item(d, f"{name}, {what}, the {first_label} and the next node custRadScaleRad {pcts[1]}%", both))
    return items


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda n: bp.read_diagram(os.path.join(gallery, n + ".docx"))  # noqa: E731
    radial, textc, seg = read("radial-cycle--hier5"), read("text-cycle--flat3"), read("segmented-cycle--hier5")
    boxlist, vlist = read("vertical-box-list--hier5"), read("vertical-bullet-list--hier5")
    cyclem, basicm, gridm = read("cycle-matrix--fallback-n2"), read("basic-matrix--fallback-n1"), read("grid-matrix--fallback-n1")
    for d in (radial, textc, seg, boxlist, vlist):
        assert (d["cx"], d["cy"]) == (650 * EMU_PT, 400 * EMU_PT), (d["name"], d["cx"], d["cy"])
    jobs = []

    # U33
    jobs.append(("q01-U33-radial6", rad_job(radial, True, "second")))
    jobs.append(("q02-U33-cycle1", rad_job(textc, False, "first")))

    # U34
    seg_items = [item(seg, "Segmented Cycle, no edit")]
    for p in (60, 75, 80, 85, 95):
        seg_items.append(one_edit(seg, "arrowWedge1", 0, pct("custScaleY", p), f"custScaleY {p}%"))
    seg_items.append(one_edit(seg, "arrowWedge2", 0, pct("custScaleY", 50), "custScaleY 50%"))
    seg_items.append(one_edit(seg, "arrowWedge3", 0, pct("custScaleY", 50), "custScaleY 50%"))
    seg_items.append(one_edit(seg, "arrowWedge1", 0, pct("custScaleX", 50), "custScaleX 50%"))
    seg_items.append(one_edit(seg, "arrowWedge1", 0, pct("custScaleX", 90), "custScaleX 90%"))
    jobs.append(("q03-U34-cycle8", seg_items))

    # U35
    gb = boxlist["parts"]["data"]
    list_items = [item(boxlist, "Vertical Box List, no edit")]
    for sz in (8, 12, 18, 24):
        list_items.append(item(boxlist, f"Vertical Box List, custT {sz} pt on the children", custom_children(gb, sz * 100)))
    list_items.append(item(boxlist, "Vertical Box List, custT 12 pt on the children and 30 pt on the parents",
                           custom_parents(custom_children(gb, 1200), 3000)))
    jobs.append(("q04-U35-list1", list_items))

    # U36
    gv = vlist["parts"]["data"]
    v_items = [item(vlist, "Vertical Bullet List, no edit")]
    scaled = edited(vlist, [("parentText", 0, pct("custScaleY", 70))])
    for sz in (20, 28, 35, 44):
        v_items.append(item(vlist, f"Vertical Bullet List, the first parentText custScaleY 70%, the parents custT {sz} pt",
                            custom_parents(scaled, sz * 100)))
    for sz in (28, 35):
        v_items.append(item(vlist, f"Vertical Bullet List, the parents custT {sz} pt", custom_parents(gv, sz * 100)))
    rows = count(vlist, "parentText")
    v_items.append(item(vlist, "Vertical Bullet List, every parentText custScaleY 70%, the parents custT 35 pt",
                        custom_parents(edited(vlist, [("parentText", i, pct("custScaleY", 70)) for i in range(rows)]), 3500)))
    jobs.append(("q05-U36-vlist2", v_items))

    # U37
    jobs.append(("q06-U37-cyclematrix", [
        item(cyclem, "Cycle Matrix, no edit"),
        one_edit(cyclem, "quadrant4", 0, pct("custScaleX", 150), "custScaleX 150% (the circle composite's lower right)"),
        one_edit(cyclem, "quadrant1", 0, pct("custScaleX", 150), "custScaleX 150% (upper left)"),
        one_edit(cyclem, "child1", 0, pct("custScaleX", 150), "custScaleX 150% (in a group aligning nothing)"),
    ]))
    jobs.append(("q07-U37-basicmatrix", [item(basicm, "Basic Matrix, no edit"),
                                         one_edit(basicm, "quad4", 0, pct("custScaleX", 150), "custScaleX 150% (a root child)")]))
    jobs.append(("q08-U37-gridmatrix", [item(gridm, "Grid Matrix, no edit"),
                                        one_edit(gridm, "rect4", 0, pct("custScaleX", 150), "custScaleX 150% (a root child)")]))

    n = fp_build(out, control, "cr082-open2", jobs)
    print(f"staged cr082-open2 ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
