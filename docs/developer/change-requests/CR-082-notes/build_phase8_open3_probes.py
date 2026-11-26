#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 8, the tenth step's open questions (phase8-findings.md section 15.4, U37 to U42): one Word round,
cr082-open3, every diagram with no cache, so that Word lays each out at open and caches it. Purpose-built content (the
gallery's diagrams and generated one-word nodes, round figures); one job a question and layout, each job's first
diagram the unedited pair, each probe one edit unless stated. The helpers are build_phase8_open_probes.py's and
build_phase8_open2_probes.py's.

    python3 -I build_phase8_open3_probes.py <gallery>/docx <control.docx> <staging-dir>

- r01-U38-cycle1   Text Cycle's arrows beside a node moved by custRadScaleRad (round cr082-open2: both arrows touching
  the node move, their boxes keeping their size, by amounts no circle through node centres gives). The first node
  (upper right) at 85, 90, 110, 120 and 130 %, the second (bottom) at 90 %; at four and five nodes the first at 90 and
  110 %. Tells apart: where each arrow's ends meet the moved node (its box as laid out translated with the node, the
  ring's crossing of the moved box, or a point of the node's edge), read from the cached arrows' adjustments (adj3,
  adj4 on a box of fixed size give the arc's angles) over six radii at three counts.
- r02-U39-cycle8   the swap to leftCircularArrow (wedge1 swaps at 70 % tall and below, not at 75; wedge2 at 50, not
  70): arrowWedge1 at custScaleY 71, 72, 73 and 74 %, arrowWedge2 at 55, 60 and 65 %; a two-node Segmented Cycle (two
  semicircular arrows) with its first arrow at 50 and 70 %; a four-node one with its first arrow at 70 %. Tells apart:
  the threshold per wedge to a percent; whether it follows the wedge's sweep (a semicircle, a quarter, a third).
- r03-U40-list1   Vertical Box List's childText with its own custom text (Word 1.8 pt over the engine at 8 pt, 1.44 at
  12, none at 18 and 24): the children at custT 8 and 12 with the gallery's one-line text, and with a text long
  enough for two lines at either size. Tells apart: the line height from the insets (the second line adds one line
  height and nothing else), so the 1.5 to 2 pt can be placed.
- r04-U41-vlist2   a custom row's height in a column whose size the search sets (the engine sizes it by the custom
  size, Word by the search's): the parents custom at 60 pt and at 10 pt, unscaled; the parents at 60 with the first
  parentText at custScaleY 70 %. Tells apart: the row at the search's size (the children's) or at the custom size;
  whether a custom text too tall for its row grows it.
- r05-U42-cyclematrix   Cycle Matrix unedited, 4 pt off in the engine (the quadrants 4 pt right and down; a quadrant
  is a top-level node, its childN box that node's children): the gallery's diagram (one node with one child), one node
  alone (no child box), two, three and four nodes with a child each (two to four child boxes), one node with three
  children (three paragraphs in one box), and the gallery's data at 400 x 400, 800 x 400 and 650 x 650 pt. Tells
  apart: the circle composite's size and place against the frame and the children composite (0.77 of the width tall)
  at other aspects and counts. With them the U37 probes, to be read once U42 is ported: quadrant4 (turned 270 degrees)
  at custScaleX 150 % and quadrant1 at custScaleY 150 % (past the frame's top), child1 at 150 % (a group aligning
  nothing in the aligning children composite), and with four nodes child3 at custScaleX 150 % and quadrant2 at
  custScaleY 150 %.
- r06-U33-radial6   a check on the survey's Radial Cycle still 1.2 pt off (s82-026cc773d1-01: one spoke scaled wide and
  moved out and turned, two scaled both ways): the gallery's three spokes with the first at custScaleX 120 %,
  custRadScaleRad 110 % and custRadScaleInc 10 % together and the second and third at custScaleX 120 % / custScaleY
  110 % and 110 / 120 %; and the first spoke's three edits alone. Round figures, not the survey's. Tells apart: whether
  a scale, a radial move and a turn on one spoke compose as the engine composes them (scale about the centre, the
  drawing re-centred, then the move and turn), and whether the arcs follow.
The gallery's files and Word's saves stay on the share (phase 0 section 2); only this script is committed."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import fp_build, pct, tree  # noqa: E402
from build_phase8_fit_probes import leaf  # noqa: E402
from build_phase8_open_probes import custom_parents, edited, item, one_edit, with_pres  # noqa: E402
from build_phase8_open2_probes import custom_children  # noqa: E402

EMU_PT = 12700
LONG = "Alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi omicron pi rho sigma tau upsilon phi chi psi omega"


def sib_ids(data):
    """The sibTrans points' ids in data order."""
    return re.findall(r'<dgm:pt modelId="([^"]+)" type="sibTrans"', data)


def with_sib_pres(d, data, name, idx, attrs, style_cnt):
    """As with_pres, for a presentation point of the idx-th sibTrans point (a cycle's arrow); style_cnt is the count of
    the arrows' points, one a node (Word's round cr082-open3 rewrote 1 to the node count, keeping the edit)."""
    g = d["parts"]["data"]
    pt = re.search(r'<dgm:pt modelId="[^"]+" type="pres"><dgm:prSet presAssocID="[^"]+" presName="' + re.escape(name)
                   + r'"([^>]*?)(/>|>(.*?)</dgm:prSet>)', g, re.S)
    cxn = re.search(r'<dgm:cxn modelId="[^"]+" type="presOf" [^>]*presId="([^"]+)"', g)
    assert pt and cxn, (d["name"], name)
    style = re.sub(r' presStyleIdx="\d+"', f' presStyleIdx="{idx}"', pt.group(1))
    style = re.sub(r' presStyleCnt="\d+"', f' presStyleCnt="{style_cnt}"', style)
    inner = pt.group(3) or ""
    sib = sib_ids(data)[idx]
    pid, cid = p4.guid(), p4.guid()
    pres = (f'<dgm:pt modelId="{pid}" type="pres"><dgm:prSet presAssocID="{sib}" presName="{name}"{style} {attrs}'
            + (f'>{inner}</dgm:prSet>' if inner else '/>') + '<dgm:spPr/></dgm:pt>')
    conn = (f'<dgm:cxn modelId="{cid}" type="presOf" srcId="{sib}" destId="{pid}" srcOrd="0" destOrd="0" '
            f'presId="{cxn.group(1)}"/>')
    data = data.replace("</dgm:ptLst>", pres + "</dgm:ptLst>", 1)
    return data.replace("</dgm:cxnLst>", conn + "</dgm:cxnLst>", 1)


def doc_pres(d, data, template, name, attrs, style=None):
    """A presentation point named name hanging on the doc point (as all of Cycle Matrix's do), with hand edits attrs,
    modelled on the gallery data's point named template (its style label kept, and its index and count unless style
    gives (presStyleIdx, presStyleCnt): Word numbers the child boxes together, child3 2 of 4 with four nodes, as it
    rewrote this builder's 0 of 1 in round cr082-open3, keeping the edit; quadrant2 keeps the gallery's 1 of 4)."""
    g = d["parts"]["data"]
    pt = re.search(r'<dgm:pt modelId="[^"]+" type="pres"><dgm:prSet presAssocID="[^"]+" presName="' + re.escape(template)
                   + r'"([^>]*?)(/>|>(.*?)</dgm:prSet>)', g, re.S)
    cxn = re.search(r'<dgm:cxn modelId="[^"]+" type="presOf" [^>]*presId="([^"]+)"', g)
    assert pt and cxn, (d["name"], template)
    doc = re.search(r'<dgm:pt modelId="([^"]+)" type="doc">', data).group(1)
    inner = pt.group(3) or ""
    label = pt.group(1)
    if style:
        label = re.sub(r' presStyleIdx="\d+"', f' presStyleIdx="{style[0]}"', label)
        label = re.sub(r' presStyleCnt="\d+"', f' presStyleCnt="{style[1]}"', label)
    pid, cid = p4.guid(), p4.guid()
    pres = (f'<dgm:pt modelId="{pid}" type="pres"><dgm:prSet presAssocID="{doc}" presName="{name}"{label} {attrs}'
            + (f'>{inner}</dgm:prSet>' if inner else '/>') + '<dgm:spPr/></dgm:pt>')
    conn = (f'<dgm:cxn modelId="{cid}" type="presOf" srcId="{doc}" destId="{pid}" srcOrd="0" destOrd="0" '
            f'presId="{cxn.group(1)}"/>')
    data = data.replace("</dgm:ptLst>", pres + "</dgm:ptLst>", 1)
    return data.replace("</dgm:cxnLst>", conn + "</dgm:cxnLst>", 1)


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda n: bp.read_diagram(os.path.join(gallery, n + ".docx"))  # noqa: E731
    textc, seg, boxlist = read("text-cycle--flat3"), read("segmented-cycle--hier5"), read("vertical-box-list--hier5")
    vlist, cyclem, radial = read("vertical-bullet-list--hier5"), read("cycle-matrix--fallback-n2"), read("radial-cycle--hier5")
    for d in (textc, seg, boxlist, vlist, cyclem, radial):
        assert (d["cx"], d["cy"]) == (650 * EMU_PT, 400 * EMU_PT), (d["name"], d["cx"], d["cy"])
    jobs = []

    # U38
    items = [item(textc, "Text Cycle, no edit")]
    for p in (85, 90, 110, 120, 130):
        items.append(one_edit(textc, "node", 0, pct("custRadScaleRad", p), f"custRadScaleRad {p}%"))
    items.append(one_edit(textc, "node", 1, pct("custRadScaleRad", 90), "custRadScaleRad 90%"))
    for n in (4, 5):
        data = p4.generated(textc, n)
        items.append(item(textc, f"Text Cycle, {n} nodes of one word, no edit", data))
        for p in (90, 110):
            items.append(item(textc, f"Text Cycle, {n} nodes, the first node custRadScaleRad {p}%",
                              with_pres(textc, data, "node", 0, pct("custRadScaleRad", p), 0, n)))
    jobs.append(("r01-U38-cycle1", items))

    # U39
    items = [item(seg, "Segmented Cycle, no edit")]
    for p in (71, 72, 73, 74):
        items.append(one_edit(seg, "arrowWedge1", 0, pct("custScaleY", p), f"custScaleY {p}%"))
    for p in (55, 60, 65):
        items.append(one_edit(seg, "arrowWedge2", 0, pct("custScaleY", p), f"custScaleY {p}%"))
    two = p4.generated(seg, 2)
    items.append(item(seg, "Segmented Cycle, 2 nodes of one word, no edit", two))
    for p in (50, 70):
        items.append(item(seg, f"Segmented Cycle, 2 nodes, the first arrow custScaleY {p}%",
                          with_sib_pres(seg, two, "arrowWedge1", 0, pct("custScaleY", p), 2)))
    four = p4.generated(seg, 4)
    items.append(item(seg, "Segmented Cycle, 4 nodes of one word, no edit", four))
    items.append(item(seg, "Segmented Cycle, 4 nodes, the first arrow custScaleY 70%",
                      with_sib_pres(seg, four, "arrowWedge1", 0, pct("custScaleY", 70), 4)))
    jobs.append(("r02-U39-cycle8", items))

    # U40
    gb = boxlist["parts"]["data"]
    long_kids = tree(boxlist, [("Node One", [leaf(LONG)]), leaf("Node Two"), ("Node Three", [leaf(LONG)])])
    items = [item(boxlist, "Vertical Box List, no edit")]
    for sz in (8, 12):
        items.append(item(boxlist, f"Vertical Box List, custT {sz} pt on the children (one line)", custom_children(gb, sz * 100)))
    for sz in (8, 12):
        items.append(item(boxlist, f"Vertical Box List, custT {sz} pt on the children, their text two lines long",
                          custom_children(long_kids, sz * 100)))
    jobs.append(("r03-U40-list1", items))

    # U41
    gv = vlist["parts"]["data"]
    jobs.append(("r04-U41-vlist2", [
        item(vlist, "Vertical Bullet List, no edit"),
        item(vlist, "Vertical Bullet List, the parents custT 60 pt", custom_parents(gv, 6000)),
        item(vlist, "Vertical Bullet List, the parents custT 10 pt", custom_parents(gv, 1000)),
        item(vlist, "Vertical Bullet List, the parents custT 60 pt, the first parentText custScaleY 70%",
             custom_parents(edited(vlist, [("parentText", 0, pct("custScaleY", 70))]), 6000)),
    ]))

    # U42 and U37 (a quadrant a top-level node, its childN box that node's children; every presentation point hangs
    # on the doc point)
    tops = ["Alpha", "Beta", "Gamma", "Delta"]
    kids = ["One", "Two", "Three", "Four"]
    top_n = lambda n: tree(cyclem, [(tops[i], [leaf(kids[i])]) for i in range(n)])  # noqa: E731
    four = top_n(4)
    items = [item(cyclem, "Cycle Matrix, no edit"),
             item(cyclem, "Cycle Matrix, one node alone (no child box)", tree(cyclem, [leaf("Alpha")])),
             item(cyclem, "Cycle Matrix, two nodes with a child each", top_n(2)),
             item(cyclem, "Cycle Matrix, three nodes with a child each", top_n(3)),
             item(cyclem, "Cycle Matrix, four nodes with a child each", four),
             item(cyclem, "Cycle Matrix, one node with three children",
                  tree(cyclem, [("Alpha", [leaf("One"), leaf("Two"), leaf("Three")])]))]
    for w, h in ((400, 400), (800, 400), (650, 650)):
        items.append(item(cyclem, "Cycle Matrix, no edit", None, w, h))
    items.append(one_edit(cyclem, "quadrant4", 0, pct("custScaleX", 150), "custScaleX 150% (turned 270 degrees, past the frame's bottom)"))
    items.append(one_edit(cyclem, "quadrant1", 0, pct("custScaleY", 150), "custScaleY 150% (past the frame's top)"))
    items.append(one_edit(cyclem, "child1", 0, pct("custScaleX", 150), "custScaleX 150% (in a group aligning nothing)"))
    items.append(item(cyclem, "Cycle Matrix, four nodes with a child each, child3 custScaleX 150%",
                      doc_pres(cyclem, four, "child1", "child3", pct("custScaleX", 150), (2, 4))))
    items.append(item(cyclem, "Cycle Matrix, four nodes with a child each, quadrant2 custScaleY 150%",
                      doc_pres(cyclem, four, "quadrant2", "quadrant2", pct("custScaleY", 150))))
    jobs.append(("r05-U42-cyclematrix", items))

    # the survey's Radial Cycle, in round figures
    jobs.append(("r06-U33-radial6", [
        item(radial, "Radial Cycle, no edit"),
        item(radial, "Radial Cycle, the first spoke custScaleX 120% custRadScaleRad 110% custRadScaleInc 10%, the second"
             " custScaleX 120% custScaleY 110%, the third custScaleX 110% custScaleY 120%",
             edited(radial, [("node", 0, pct("custScaleX", 120) + " " + pct("custRadScaleRad", 110) + " " + pct("custRadScaleInc", 10)),
                             ("node", 1, pct("custScaleX", 120) + " " + pct("custScaleY", 110)),
                             ("node", 2, pct("custScaleX", 110) + " " + pct("custScaleY", 120))])),
        item(radial, "Radial Cycle, the first spoke custScaleX 120% custRadScaleRad 110% custRadScaleInc 10%",
             edited(radial, [("node", 0, pct("custScaleX", 120) + " " + pct("custRadScaleRad", 110) + " " + pct("custRadScaleInc", 10))])),
    ]))

    n = fp_build(out, control, "cr082-open3", jobs)
    print(f"staged cr082-open3 ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
