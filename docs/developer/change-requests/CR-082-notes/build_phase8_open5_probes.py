#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 8, the twelfth step's open questions (phase8-findings.md section 17.4, U48 to U52): one Word round,
cr082-open5, every diagram with no cache, so that Word lays each out at open and caches it. Purpose-built content (the
gallery's diagrams and generated nodes, round figures and whole percents); one job a question and layout, each job's
first diagram the unedited pair (and one before each variant layout or frame), each probe one edit unless stated. The
helpers are the earlier builders'.

    python3 -I build_phase8_open5_probes.py <gallery>/docx <control.docx> <staging-dir>

- t01-U48-cyclematrix   the second layout's trigger and its sideways case. Cycle Matrix as the gallery has it with
  quadrant3 at custScaleY 175 % (the downward factor, between 150 and 200 %); Cycle Matrix under a layout that differs
  only in its root keeping no aspect (the root's ar parameter removed, uniqueId urn:docx4j.org/cr082/cycle4-noar),
  unedited and with quadrant1 at custScaleY 150 and 200 %; Cycle Matrix in a 300 x 400 frame (the circle the frame's
  width), unedited and with quadrant1 at custScaleX 150 and 200 %. Tells apart: the root's ar as the trigger (no second
  layout without it, though the same placeholder is carried past the frame) from the placeholder; whether a part
  carried past the frame's side lays the diagram out again.
- t02-U48-matrix1   the other half: Titled Matrix as the gallery has it with tile4 at custScaleY 120 % (round
  cr082-open's probe: the tiles carried 10 pt past the frame's top, nothing shrunk), and under a layout that differs
  only in its root keeping the frame's aspect (ar 1.625 added, urn:docx4j.org/cr082/matrix1-ar), unedited and with
  tile4 at custScaleY 120 and 150 %. Tells apart: with an ar and drawn tiles carried past, a second layout or none.
- t03-U49-cycle1   Text Cycle's arrows at a moved node (the point is a point of the box's edge; round cr082-open4). The
  first node at custScaleX and custScaleY 40 % with custRadScaleRad 120 and 90 % (both arrows meet a small box, perhaps
  on one edge); at custScaleY 150 % with custRadScaleRad 110, 120 and 130 % (the leaving arrow's edge moved further);
  at custScaleX 150 % with 110 and 130 % (the entering arrow's edge, 120 % measured). Tells apart: the point's place
  along the edge against the edge's place, at three moves an edge.
- t04-U50-cycle8   the swap to leftCircularArrow to the percent, the probes section 17.4 lists: arrowWedge1 custScaleY
  at two nodes 67, 68, 69 %; four nodes 71 to 74 %; five, six and seven nodes 75 to 79 %; the gallery's three nodes,
  arrowWedge2 61 to 64 % and arrowWedge3 55, 60, 65 %.
- t05-U51-vlist2   the height of custom text in a row it overflows: a Vertical Bullet List of three parents and no
  children, all three custom at one size: 36, 48, 60, 72, 84 and 96 pt, in the theme's face and in Arial; and with a
  48-word text in each parent (several lines) at 18, 24 and 36 pt. Tells apart: the row's height over its text as a
  function of the size and of the face; a line's height from the rest (the many-line rows).
- t06-U33-radial6   the survey's Radial Cycle spoke past the frame, what round cr082-open4 left: the top spoke at
  custScaleX 130 % with custRadScaleInc -2 % and with 2 %; custRadScaleInc -2 % alone; the second spoke at custScaleY
  110 % and 130 % (the top spoke unedited); and all of it together in the shape of the survey's edits (the top spoke
  custScaleX 130 %, custRadScaleRad 100 %, custRadScaleInc -2 %, the other two custScaleX 120 % and custScaleY 110 %).
  Tells apart: whether a turn, or another spoke's scale along y re-centring the content, takes the top spoke past the
  frame.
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
from build_phase8_open3_probes import with_sib_pres  # noqa: E402
from build_phase8_open4_probes import both  # noqa: E402

EMU_PT = 12700
WORDS = ("alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi omicron pi rho sigma tau upsilon phi "
         "chi psi omega")


def root_alg(d, uid, alg):
    """d's layout under uniqueId urn:docx4j.org/cr082/<uid>, its root node's algorithm element replaced by alg."""
    lay = d["parts"]["layout"]
    lay, n = re.subn(r'uniqueId="[^"]*"', f'uniqueId="urn:docx4j.org/cr082/{uid}"', lay, count=1)
    assert n == 1
    start = re.search(r'<dgm:layoutNode name="[^"]*"[^>]*>(?:<dgm:varLst>.*?</dgm:varLst>)?', lay, re.S).end()
    m = re.compile(r'<dgm:alg type="composite"(?:/>|>.*?</dgm:alg>)', re.S).match(lay, start)
    assert m, d["name"]
    return dict(d, name=d["name"] + " (" + uid + ")", parts=dict(d["parts"], layout=lay[:start] + alg + lay[m.end():]))


def all_in_font(data, face):
    """Every custom run in the face named."""
    out, n = re.subn(r'(<a:rPr sz="\d+"[^>]*?)/>', r'\1><a:latin typeface="' + face + r'"/></a:rPr>', data)
    assert n >= 1
    return out


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda n: bp.read_diagram(os.path.join(gallery, n + ".docx"))  # noqa: E731
    cyclem, titled, textc = read("cycle-matrix--fallback-n2"), read("titled-matrix--fallback-n1"), read("text-cycle--flat3")
    seg, vlist, radial = read("segmented-cycle--hier5"), read("vertical-bullet-list--hier5"), read("radial-cycle--hier5")
    for d in (cyclem, titled, textc, seg, vlist, radial):
        assert (d["cx"], d["cy"]) == (650 * EMU_PT, 400 * EMU_PT), (d["name"], d["cx"], d["cy"])
    assert '<dgm:param type="ar" val="1.3"/>' in cyclem["parts"]["layout"]
    jobs = []

    # U48
    noar = root_alg(cyclem, "cycle4-noar", '<dgm:alg type="composite"/>')
    items = [item(cyclem, "Cycle Matrix, no edit"),
             one_edit(cyclem, "quadrant3", 0, pct("custScaleY", 175), "custScaleY 175% (downward)"),
             item(noar, "Cycle Matrix, its root keeping no aspect, no edit")]
    for p in (150, 200):
        items.append(one_edit(noar, "quadrant1", 0, pct("custScaleY", p), f"custScaleY {p}% (upward)"))
    items.append(item(cyclem, "Cycle Matrix, no edit", None, 300, 400))
    for p in (150, 200):
        items.append(item(cyclem, f"Cycle Matrix at 300 x 400, quadrant1 custScaleX {p}% (sideways)",
                          edited(cyclem, [("quadrant1", 0, pct("custScaleX", p))]), 300, 400))
    jobs.append(("t01-U48-cyclematrix", items))

    with_ar = root_alg(titled, "matrix1-ar", '<dgm:alg type="composite"><dgm:param type="ar" val="1.625"/></dgm:alg>')
    jobs.append(("t02-U48-matrix1", [
        item(titled, "Titled Matrix, no edit"),
        one_edit(titled, "tile4", 0, pct("custScaleY", 120), "custScaleY 120%"),
        item(with_ar, "Titled Matrix, its root keeping the frame's aspect, no edit"),
        one_edit(with_ar, "tile4", 0, pct("custScaleY", 120), "custScaleY 120%"),
        one_edit(with_ar, "tile4", 0, pct("custScaleY", 150), "custScaleY 150%"),
    ]))

    # U49
    items = [item(textc, "Text Cycle, no edit")]
    small = [pct("custScaleX", 40), pct("custScaleY", 40)]
    for rad in (120, 90):
        items.append(both(textc, "node", 0, small + [pct("custRadScaleRad", rad)], f"custScaleX and custScaleY 40%, custRadScaleRad {rad}%"))
    for rad in (110, 120, 130):
        items.append(both(textc, "node", 0, [pct("custScaleY", 150), pct("custRadScaleRad", rad)], f"custScaleY 150%, custRadScaleRad {rad}%"))
    for rad in (110, 130):
        items.append(both(textc, "node", 0, [pct("custScaleX", 150), pct("custRadScaleRad", rad)], f"custScaleX 150%, custRadScaleRad {rad}%"))
    jobs.append(("t03-U49-cycle1", items))

    # U50
    items = [item(seg, "Segmented Cycle, no edit")]
    for p in (61, 62, 63, 64):
        items.append(one_edit(seg, "arrowWedge2", 0, pct("custScaleY", p), f"custScaleY {p}%"))
    for p in (55, 60, 65):
        items.append(one_edit(seg, "arrowWedge3", 0, pct("custScaleY", p), f"custScaleY {p}%"))
    walks = ((2, (67, 68, 69)), (4, (71, 72, 73, 74)), (5, (75, 76, 77, 78, 79)), (6, (75, 76, 77, 78, 79)), (7, (75, 76, 77, 78, 79)))
    for n, steps in walks:
        data = p4.generated(seg, n)
        items.append(item(seg, f"Segmented Cycle, {n} nodes of one word, no edit", data))
        for p in steps:
            items.append(item(seg, f"Segmented Cycle, {n} nodes, the first arrow custScaleY {p}%",
                              with_sib_pres(seg, data, "arrowWedge1", 0, pct("custScaleY", p), n)))
    jobs.append(("t04-U50-cycle8", items))

    # U51
    three = tree(vlist, [leaf("Parent one"), leaf("Parent two"), leaf("Parent three")])
    items = [item(vlist, "Vertical Bullet List, three parents and no children, no edit", three)]
    sizes = (36, 48, 60, 72, 84, 96)
    for sz in sizes:
        items.append(item(vlist, f"Vertical Bullet List, three parents custT {sz} pt", custom_parents(three, sz * 100)))
    for sz in sizes:
        items.append(item(vlist, f"Vertical Bullet List, three parents custT {sz} pt in Arial",
                          all_in_font(custom_parents(three, sz * 100), "Arial")))
    long = tree(vlist, [leaf((WORDS + " " + WORDS).capitalize()) for _ in range(3)])
    items.append(item(vlist, "Vertical Bullet List, three parents of 48 words, no edit", long))
    for sz in (18, 24, 36):
        items.append(item(vlist, f"Vertical Bullet List, three parents of 48 words custT {sz} pt", custom_parents(long, sz * 100)))
    jobs.append(("t05-U51-vlist2", items))

    # U52
    wide, turn = pct("custScaleX", 130), pct("custRadScaleInc", -2)
    others = pct("custScaleX", 120) + " " + pct("custScaleY", 110)
    jobs.append(("t06-U33-radial6", [
        item(radial, "Radial Cycle, no edit"),
        both(radial, "node", 0, [wide, turn], "custScaleX 130%, custRadScaleInc -2%"),
        both(radial, "node", 0, [wide, pct("custRadScaleInc", 2)], "custScaleX 130%, custRadScaleInc 2%"),
        one_edit(radial, "node", 0, turn, "custRadScaleInc -2%"),
        one_edit(radial, "node", 1, pct("custScaleY", 110), "custScaleY 110%"),
        one_edit(radial, "node", 1, pct("custScaleY", 130), "custScaleY 130%"),
        item(radial, "Radial Cycle, the first spoke custScaleX 130% custRadScaleRad 100% custRadScaleInc -2%, the second"
             " and third custScaleX 120% custScaleY 110%",
             edited(radial, [("node", 0, wide + " " + pct("custRadScaleRad", 100) + " " + turn), ("node", 1, others), ("node", 2, others)])),
    ]))

    n = fp_build(out, control, "cr082-open5", jobs)
    print(f"staged cr082-open5 ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
