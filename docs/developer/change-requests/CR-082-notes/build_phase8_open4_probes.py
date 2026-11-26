#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 8, the eleventh step's open questions (phase8-findings.md section 16.5, U43 to U47): one Word round,
cr082-open4, every diagram with no cache, so that Word lays each out at open and caches it. Purpose-built content (the
gallery's diagrams and generated one-word nodes, round figures and whole percents); one job a question and layout,
each job's first diagram the unedited pair, each probe one edit unless stated. The helpers are the earlier builders'.

    python3 -I build_phase8_open4_probes.py <gallery>/docx <control.docx> <staging-dir>

- s01-U43-cyclematrix   a nested composite grown past the frame by a hand-scaled part (round cr082-open3: quadrant1 at
  custScaleY 150 %, 20.5 pt above the circle and the frame: the content centred, then the whole diagram 0.975 of
  itself, 400 / 410.25). quadrant1 at custScaleY 200 % (63.8 pt up: a second size); quadrant3 at 150 and 200 %
  (downward); quadrant1 and quadrant4 at custScaleX 200 % (sideways, 63.8 pt past the circle and inside the 650 pt
  frame); the same sideways edits at 150 and 200 % in a 400 x 400 frame (past the frame's side); child1 at custScaleY
  150 % (the children composite, upward). Tells apart: the factor as frame / (frame + half the overshoot) from frame /
  (frame + overshoot) and from a fixed step; whether downward behaves as upward; whether sideways shrinks at all, in a
  frame wider than the content and in one as wide.
- s02-U43-phasedprocess   a second layout with nested composites (Phased Process: middleComposite holding the circles,
  leftComposite the child ellipses): circ1 at custScaleX 150 %, custScaleY 150 % and 200 %; childText1_1 at custScaleX
  150 % and custScaleY 150 %. Tells apart: whether the growth and the second layout are Cycle Matrix's alone.
- s03-U44-cycle1   Text Cycle's arrows beside a node moved along its radius (round cr082-open3: the arrow keeps the
  ring's radius and its point on the unmoved node, and leaves the moved node 3.5 pt further along its edge than the
  node's move carries the old crossing). The first node at custRadScaleRad 70, 105, 115 and 140 %; at 120 % with its
  box at custScaleX 150 %, custScaleY 150 % and both at 70 %; at 90 % with the same three; the box edits alone (100 %).
  Tells apart: the slide along the edge scaling with the move (more radii) or with the box (the same move, three box
  sizes), and what a scaled box does to the arrows with no move.
- s04-U45-cycle8   the swap to leftCircularArrow as the head's angle changes: the first arrow's custScaleY at two
  nodes (54, 57, 60, 63, 66 %: between the 50 that swaps and the 70 that doesn't), four nodes (75, 78, 81, 84, 87, 90 %:
  70 swaps), five, six and seven nodes (62, 68, 74, 80, 86 %); and the gallery's three-node arrowWedge1 at custScaleX
  40, 30 and 20 % (never seen to swap). Tells apart: the threshold to 3 % at two and four nodes and to 6 % at five to
  seven, against the head's angle (84.5, 354.5 degrees and three more); whether a narrow arrow swaps at all.
- s05-U46-vlist2   the height Word gives custom text: a Vertical Bullet List of one parent (custom at 20 pt) and one
  child, the child custom at 8, 12, 18, 24, 36, 48 and 60 pt, nothing in the column fitted by a search; the same
  with the child's runs in Arial. Tells apart: the child row's height over its text as a function of the size (a
  constant, a factor, or both) and whether it follows the font's metrics.
- s06-U33-radial6   the survey's Radial Cycle spoke past the frame (the gallery's top spoke touches the frame's top at
  650 x 400): the first spoke at custScaleX 130 % alone, with custRadScaleRad 100 %, with 101 %; custRadScaleRad 101 %
  and 105 % alone; custScaleY 130 % alone. Tells apart: whether the hold at the frame gives way with a scale, with a
  stated radius of 100 %, or with any move at all.
The gallery's files and Word's saves stay on the share (phase 0 section 2); only this script is committed."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import fp_build, pct, tree  # noqa: E402
from build_phase8_fit_probes import leaf  # noqa: E402
from build_phase8_open_probes import custom_parents, edited, item, one_edit  # noqa: E402
from build_phase8_open2_probes import custom_children  # noqa: E402
from build_phase8_open3_probes import with_sib_pres  # noqa: E402

EMU_PT = 12700


def in_font(data, sz, face):
    """The runs custom at sz (hundredths of a point) in the face named."""
    out, n = re.subn(r'(<a:rPr sz="' + str(sz) + r'"[^>]*?)/>', r'\1><a:latin typeface="' + face + r'"/></a:rPr>', data)
    assert n == 1, (sz, n)
    return out


def both(d, name, idx, attrs_list, title):
    """One presentation point with several edits."""
    return item(d, f'{d['name']}, {name} {idx + 1} {title}', edited(d, [(name, idx, " ".join(attrs_list))]))


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda n: bp.read_diagram(os.path.join(gallery, n + ".docx"))  # noqa: E731
    cyclem, phased, textc = read("cycle-matrix--fallback-n2"), read("phased-process--hier5"), read("text-cycle--flat3")
    seg, vlist, radial = read("segmented-cycle--hier5"), read("vertical-bullet-list--hier5"), read("radial-cycle--hier5")
    for d in (cyclem, phased, textc, seg, vlist, radial):
        assert (d["cx"], d["cy"]) == (650 * EMU_PT, 400 * EMU_PT), (d["name"], d["cx"], d["cy"])
    jobs = []

    # U43
    items = [item(cyclem, "Cycle Matrix, no edit"),
             one_edit(cyclem, "quadrant1", 0, pct("custScaleY", 200), "custScaleY 200% (upward, 63.8 pt)"),
             one_edit(cyclem, "quadrant3", 0, pct("custScaleY", 150), "custScaleY 150% (downward, 20.5 pt)"),
             one_edit(cyclem, "quadrant3", 0, pct("custScaleY", 200), "custScaleY 200% (downward, 63.8 pt)"),
             one_edit(cyclem, "quadrant1", 0, pct("custScaleX", 200), "custScaleX 200% (sideways, inside the frame)"),
             one_edit(cyclem, "quadrant4", 0, pct("custScaleX", 200), "custScaleX 200% (turned 270 degrees)"),
             one_edit(cyclem, "child1", 0, pct("custScaleY", 150), "custScaleY 150% (the children composite, upward)"),
             item(cyclem, "Cycle Matrix, no edit", None, 400, 400)]
    for p in (150, 200):
        items.append(item(cyclem, f"Cycle Matrix at 400 x 400, quadrant1 custScaleX {p}% (sideways, past the frame)",
                          edited(cyclem, [("quadrant1", 0, pct("custScaleX", p))]), 400, 400))
    items.append(item(cyclem, "Cycle Matrix at 400 x 400, quadrant1 custScaleY 150% (upward)",
                      edited(cyclem, [("quadrant1", 0, pct("custScaleY", 150))]), 400, 400))
    jobs.append(("s01-U43-cyclematrix", items))

    jobs.append(("s02-U43-phasedprocess", [
        item(phased, "Phased Process, no edit"),
        one_edit(phased, "circ1", 0, pct("custScaleX", 150), "custScaleX 150%"),
        one_edit(phased, "circ1", 0, pct("custScaleY", 150), "custScaleY 150%"),
        one_edit(phased, "circ1", 0, pct("custScaleY", 200), "custScaleY 200%"),
        one_edit(phased, "childText1_1", 0, pct("custScaleX", 150), "custScaleX 150%"),
        one_edit(phased, "childText1_1", 0, pct("custScaleY", 150), "custScaleY 150%"),
    ]))

    # U44
    items = [item(textc, "Text Cycle, no edit")]
    for p in (70, 105, 115, 140):
        items.append(one_edit(textc, "node", 0, pct("custRadScaleRad", p), f"custRadScaleRad {p}%"))
    boxes = (("custScaleX 150%", [pct("custScaleX", 150)]), ("custScaleY 150%", [pct("custScaleY", 150)]),
             ("custScaleX and custScaleY 70%", [pct("custScaleX", 70), pct("custScaleY", 70)]))
    for rad in (120, 90):
        for label, attrs in boxes:
            items.append(both(textc, "node", 0, attrs + [pct("custRadScaleRad", rad)], f"{label}, custRadScaleRad {rad}%"))
    for label, attrs in boxes:
        items.append(both(textc, "node", 0, attrs, label))
    jobs.append(("s03-U44-cycle1", items))

    # U45
    items = [item(seg, "Segmented Cycle, no edit")]
    for p in (40, 30, 20):
        items.append(one_edit(seg, "arrowWedge1", 0, pct("custScaleX", p), f"custScaleX {p}%"))
    walks = ((2, (54, 57, 60, 63, 66)), (4, (75, 78, 81, 84, 87, 90)), (5, (62, 68, 74, 80, 86)), (6, (62, 68, 74, 80, 86)),
             (7, (62, 68, 74, 80, 86)))
    for n, steps in walks:
        data = p4.generated(seg, n)
        items.append(item(seg, f"Segmented Cycle, {n} nodes of one word, no edit", data))
        for p in steps:
            items.append(item(seg, f"Segmented Cycle, {n} nodes, the first arrow custScaleY {p}%",
                              with_sib_pres(seg, data, "arrowWedge1", 0, pct("custScaleY", p), n)))
    jobs.append(("s04-U45-cycle8", items))

    # U46
    one = custom_parents(tree(vlist, [("Parent", [leaf("Child line")])]), 2000)
    items = [item(vlist, "Vertical Bullet List, one parent custT 20 pt and one child, the child not custom", one)]
    sizes = (8, 12, 18, 24, 36, 48, 60)
    for sz in sizes:
        items.append(item(vlist, f"Vertical Bullet List, one parent custT 20 pt, its child custT {sz} pt", custom_children(one, sz * 100)))
    for sz in sizes:
        items.append(item(vlist, f"Vertical Bullet List, one parent custT 20 pt, its child custT {sz} pt in Arial",
                          in_font(custom_children(one, sz * 100), sz * 100, "Arial")))
    jobs.append(("s05-U46-vlist2", items))

    # U47
    jobs.append(("s06-U33-radial6", [
        item(radial, "Radial Cycle, no edit"),
        one_edit(radial, "node", 0, pct("custScaleX", 130), "custScaleX 130%"),
        both(radial, "node", 0, [pct("custScaleX", 130), pct("custRadScaleRad", 100)], "custScaleX 130%, custRadScaleRad 100%"),
        both(radial, "node", 0, [pct("custScaleX", 130), pct("custRadScaleRad", 101)], "custScaleX 130%, custRadScaleRad 101%"),
        one_edit(radial, "node", 0, pct("custRadScaleRad", 101), "custRadScaleRad 101%"),
        one_edit(radial, "node", 0, pct("custRadScaleRad", 105), "custRadScaleRad 105%"),
        one_edit(radial, "node", 0, pct("custScaleY", 130), "custScaleY 130%"),
    ]))

    n = fp_build(out, control, "cr082-open4", jobs)
    print(f"staged cr082-open4 ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
