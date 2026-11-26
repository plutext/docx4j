#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 8, the open questions of the eighth step (phase8-findings.md section 13.5, U25 to U32): one Word round,
cr082-open, every diagram with no cache, so that Word lays each out at open and caches it. Purpose-built content (the
gallery's diagrams and generated one-word nodes); no survey text. Two numbers are a survey diagram's (s82-2f93d59dc6-01,
Vertical Box List, through cr082-edit's list1-03): custLinFactNeighborY -13.146 % and custScaleX 131 % (its 131.007 %
rounded), under Jason's word of 2026-11-26 ("Run it, numbers are fine"). One job a question (two where a question
spans two layouts), each job's first diagram the unedited pair, each probe one edit on it unless stated.

    python3 -I build_phase8_open_probes.py <gallery>/docx <control.docx> <staging-dir>

- op01-U25-radial6, op02-U25-cycle1   custRadScaleInc and custRadScaleRad apart and together, on Radial Cycle (a hub
  and spokes with arcs) and Text Cycle (a ring with circular arrows), at three nodes (the gallery's data), and at four
  and five (generated nodes, the edited node's presentation point written by this script: Word matches a point by
  presAssocID and presName when it rebuilds the tree, or drops it, and the saved data says which). What each tells
  apart: Inc 10 % alone against Inc 20 % alone (section 13.11 read 20 % as half the step, 12 degrees at three nodes; the
  edit round read 10 % with Rad 120 % as 4.0 degrees: linear in Inc, or not); Inc -20 % (the sense); Rad 120 % and 80 %
  alone (the radius scaled with no turn: whether the frame's hold on the top spoke is what bent the edit round's
  reading, so Rad is put on the second spoke, which has room); Inc 20 % with Rad 120 % (the pair at the measured
  value); Inc at four and five nodes (whether the unit is the step between nodes, 90 and 72 degrees, or between
  positions, nodes and spacers alike, 45 and 36).
- op03-U26-arrow2, op04-U26-matrix1   a root composite's centring of a composite child whose content reaches past its
  box on one side (Upward Arrow's arrowDiagram3, the frame's size: its last text box at custScaleX 200 % reaches 11 pt
  past the frame's right, inside on the left; the same with the arrow at custScaleY 70 %, which moved everything 30 pt
  in the edit round; the text box moved past the right by custLinFactNeighborX 30 % instead of scaled). Titled
  Matrix: tile4 at custScaleX 120 % (past the right by 32 pt) and at custScaleY 120 % (past the bottom by 20), tile1 at
  custScaleX 120 % (a rotated tile, past the left). Reads apart: content past the box counted in full (everything
  moves half the overflow), counted as far as the box (nothing moves: the step's rule), or counted as far as the frame.
- op05-U27-cycle8   Segmented Cycle's arrowWedge1 at custScaleY 50, 70, 90, 110 and 150 % (at 70 % Word cached a
  leftCircularArrow 264 pt tall: the swap's threshold, below 100 % or at any non-square box), custScaleX 70 % (150 %
  stayed a circularArrow in the edit round: whether X never swaps), custLinFactNeighborX 100 % and NeighborY -100 %
  (the unheld move's bound, if any: at 30 % it went 113 pt, past the frame), custLinFactX 50 % (its own width, as a
  composite's), and arrowWedge2 at custScaleY 70 % (the swap on another wedge).
- op06-U28-framed, op07-U28-staggered   a shape whose node paragraph is custom beside non-custom ones: Framed Text
  Picture's first item at custT 13 (the edit round's 36 pt bullet) and at 20 and 40 pt (whether the 36 moves with the
  custom size), with two children (two bullets: both 36), with the child custom at 9 pt and the node not (whether the
  shape is then fitted), and at a 400 x 250 pt frame (whether 36 holds in a smaller box); Staggered Process's node
  one at custT 12 with its child (the edit round's 36 again), and node two custom while node one isn't (what the group
  does with one custom member: the others' size).
- op08-U29-list1   Vertical Box List: custT 12 pt on every content point and no other edit (whether the childText's
  82.59 pt at 12 pt, 1.44 over the engine's, comes with the size alone); custT 12 on the parents only; parentText at
  custScaleX 131 % on every row with no move (the edit round's 03 had the moves too); the 03 edits with the first row's
  move only.
- op09-U30-vlist2, op10-U30-list1   the font search against a hand-scaled text box, Vertical Bullet List: the first
  parentText at custScaleY 90, 70 and 50 % (the size the search settles on: 35 at 70 % in the edit round, the grown
  unscaled box 94.80 holding the text at 0.7), every parentText at 70 %, the first at custScaleX 101 % and 120 % (past
  the frame across the flow: the floor, 5 pt, at 150 %; where the fall starts), and the 70 % column in a 650 x 600 pt
  frame (room below: whether the search still shrinks); Vertical Box List's parentText at custScaleY 70 %.
- op11-U31-lprocess1   a part scaled across a run that chases its thickness: Process List's first header at custScaleY
  150 % (taller than the band: the band grows, the run refits, or the header spills) and 200 %, its first child at
  150 %; Linear Venn's first circle at custScaleY 150 % (a run whose thickness follows its length).
- op12-U32-snakes   a snake cell's part scaled in a reversed or right-to-left grid: Basic Bending Process (revDir) with
  node one and node four (on the reversed line) at custScaleX 150 %; Vertical Bending Process's first node at 150 %
  (a composite cell, measured in round cr082-step3 as a cell scale); Framed Text Picture with dir rev and the first
  ParentText at 150 % (right to left), and with four items (two rows) and the fourth item's ParentText at 150 % (a part
  on the second row).
The gallery's files and Word's saves stay on the share (phase 0 section 2); only this script is committed."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import count, fp_build, pct, pres_edited, tree  # noqa: E402
from build_phase8_cycle_probes import reversed_dir  # noqa: E402
from build_phase8_edit_probes import with_cust_t  # noqa: E402
from build_phase8_fit_probes import leaf  # noqa: E402

EMU_PT = 12700
NC = {"cache": False}


def content_ids(data):
    """The content points' ids in data order (the doc point left out)."""
    return re.findall(r'<dgm:pt modelId="([^"]+)"(?: type="node")?><dgm:prSet', data)


def with_pres(d, data, name, idx, attrs, style_idx, style_cnt):
    """A presentation point named name for the idx-th content point of data, with hand edits attrs, modelled on the
    gallery data's first point of that name (its style label, its presLayoutVars and the presOf connection's presId),
    numbered as Word numbers the points of that name in the rebuilt tree: presStyleIdx style_idx among them (a hub
    left out), presStyleCnt style_cnt, their count (Word's round cr082-open rewrote all thirteen so, keeping the
    edit). The rest of the presentation tree is left to Word."""
    g = d["parts"]["data"]
    pt = re.search(r'<dgm:pt modelId="[^"]+" type="pres"><dgm:prSet presAssocID="[^"]+" presName="' + re.escape(name)
                   + r'"([^>]*?)(/>|>(.*?)</dgm:prSet>)', g, re.S)
    cxn = re.search(r'<dgm:cxn modelId="[^"]+" type="presOf" [^>]*presId="([^"]+)"', g)
    assert pt and cxn, (d["name"], name)
    style = re.sub(r' presStyleIdx="\d+"', f' presStyleIdx="{style_idx}"', pt.group(1))
    style = re.sub(r' presStyleCnt="\d+"', f' presStyleCnt="{style_cnt}"', style)
    inner = pt.group(3) or ""
    node = content_ids(data)[idx]
    pid, cid = p4.guid(), p4.guid()
    pres = (f'<dgm:pt modelId="{pid}" type="pres"><dgm:prSet presAssocID="{node}" presName="{name}"{style} {attrs}'
            + (f'>{inner}</dgm:prSet>' if inner else '/>') + '<dgm:spPr/></dgm:pt>')
    conn = (f'<dgm:cxn modelId="{cid}" type="presOf" srcId="{node}" destId="{pid}" srcOrd="0" destOrd="0" '
            f'presId="{cxn.group(1)}"/>')
    data = data.replace("</dgm:ptLst>", pres + "</dgm:ptLst>", 1)
    return data.replace("</dgm:cxnLst>", conn + "</dgm:cxnLst>", 1)


def edited(d, edits):
    """edits: [(presName, index, attrs)] on the gallery data's presentation points."""
    data = d["parts"]["data"]
    for name, idx, attrs in edits:
        assert idx < count(d, name), (d["name"], name, idx)
        data = pres_edited(dict(d, parts=dict(d["parts"], data=data)), name, {idx: attrs})
    return data


def item(d, title, data=None, w=650, h=400):
    opts = dict(NC) if data is None else dict(NC, data=data)
    dd = d if (w, h) == (650, 400) else p4.sized(d, round(w * EMU_PT), round(h * EMU_PT))
    return (dd, f"{title}, {w:g} x {h:g} pt, no cache", opts)


def one_edit(d, name, idx, attrs, title):
    return item(d, f"{d['name']}, the {'first' if idx == 0 else 'second' if idx == 1 else str(idx + 1) + 'th'} {name} {title}",
                edited(d, [(name, idx, attrs)]))


INC = [("custRadScaleInc", 10, "custRadScaleInc 10%"), ("custRadScaleInc", 20, "custRadScaleInc 20%"),
       ("custRadScaleInc", -20, "custRadScaleInc -20%")]


def ring_job(d, hub, generated_counts):
    """A ring's edits on the gallery's three nodes and on generated rings of other counts."""
    items = [item(d, f"{d['name']}, no edit")]
    for attr, p, title in INC:
        items.append(one_edit(d, "node", 0, pct(attr, p), title))
    # the radius scaled on the second node, which has room (the first is at the frame's top)
    items.append(one_edit(d, "node", 1, pct("custRadScaleRad", 120), "custRadScaleRad 120%"))
    items.append(one_edit(d, "node", 1, pct("custRadScaleRad", 80), "custRadScaleRad 80%"))
    items.append(one_edit(d, "node", 1, pct("custRadScaleRad", 120) + " " + pct("custRadScaleInc", 20),
                          "custRadScaleRad 120% custRadScaleInc 20%"))
    for n in generated_counts:
        data = tree(d, [("Hub", [leaf(f"Spoke {i}") for i in range(1, n + 1)])]) if hub else p4.generated(d, n)
        first = 1 if hub else 0
        what = f"{n} spokes" if hub else f"{n} nodes"
        items.append(item(d, f"{d['name']}, {what} of one word, no edit", data))
        for attr, p, title in INC[:2]:
            items.append(item(d, f"{d['name']}, {what}, the first node {title}", with_pres(d, data, "node", first, pct(attr, p), 0, n)))
        items.append(item(d, f"{d['name']}, {what}, the second node custRadScaleRad 120%",
                          with_pres(d, data, "node", first + 1, pct("custRadScaleRad", 120), 1, n)))
    return items


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    radial, textc, arrow, matrix = read("radial-cycle--hier5"), read("text-cycle--flat3"), read("upward-arrow--hier5"), read("titled-matrix--fallback-n1")
    seg, framed, stag, boxlist = read("segmented-cycle--hier5"), read("framed-text-picture--hier5"), read("staggered-process--hier5"), read("vertical-box-list--hier5")
    vlist, plist, venn3, bend, vbend = read("vertical-bullet-list--hier5"), read("process-list--hier5"), read("linear-venn--hier5"), read("basic-bending-process--hier5"), read("vertical-bending-process--hier5")
    for d in (radial, textc, arrow, matrix, seg, framed, stag, boxlist, vlist, plist, venn3, bend, vbend):
        assert (d["cx"], d["cy"]) == (650 * EMU_PT, 400 * EMU_PT), (d["name"], d["cx"], d["cy"])
    jobs = []

    # U25
    jobs.append(("op01-U25-radial6", ring_job(radial, True, (4, 5))))
    jobs.append(("op02-U25-cycle1", ring_job(textc, False, (4, 5))))

    # U26
    jobs.append(("op03-U26-arrow2", [
        item(arrow, "Upward Arrow, no edit"),
        one_edit(arrow, "textBox3c", 0, pct("custScaleX", 200), "custScaleX 200% (11 pt past the frame's right)"),
        item(arrow, "Upward Arrow, the arrow custScaleY 70% and textBox3c custScaleX 200%",
             edited(arrow, [("arrow", 0, pct("custScaleY", 70)), ("textBox3c", 0, pct("custScaleX", 200))])),
        one_edit(arrow, "textBox3c", 0, pct("custLinFactNeighborX", 30), "custLinFactNeighborX 30% (moved past the right)"),
        one_edit(arrow, "textBox3a", 0, pct("custScaleX", 200), "custScaleX 200% (inside the frame)"),
    ]))
    jobs.append(("op04-U26-matrix1", [
        item(matrix, "Titled Matrix, no edit"),
        one_edit(matrix, "tile4", 0, pct("custScaleX", 120), "custScaleX 120% (past the right)"),
        one_edit(matrix, "tile4", 0, pct("custScaleY", 120), "custScaleY 120% (past the bottom)"),
        one_edit(matrix, "tile1", 0, pct("custScaleX", 120), "custScaleX 120% (a turned tile, past the left)"),
    ]))

    # U27
    seg_items = [item(seg, "Segmented Cycle, no edit")]
    for p in (50, 70, 90, 110, 150):
        seg_items.append(one_edit(seg, "arrowWedge1", 0, pct("custScaleY", p), f"custScaleY {p}%"))
    seg_items.append(one_edit(seg, "arrowWedge1", 0, pct("custScaleX", 70), "custScaleX 70%"))
    seg_items.append(one_edit(seg, "arrowWedge1", 0, pct("custLinFactNeighborX", 100), "custLinFactNeighborX 100%"))
    seg_items.append(one_edit(seg, "arrowWedge1", 0, pct("custLinFactNeighborY", -100), "custLinFactNeighborY -100%"))
    seg_items.append(one_edit(seg, "arrowWedge1", 0, pct("custLinFactX", 50), "custLinFactX 50%"))
    seg_items.append(one_edit(seg, "arrowWedge2", 0, pct("custScaleY", 70), "custScaleY 70%"))
    jobs.append(("op05-U27-cycle8", seg_items))

    # U28
    def custom_first(d, data, sz, n=1):
        return with_cust_t(d, data, n, sz)

    g = framed["parts"]["data"]
    two_kids = tree(framed, [("Node One", [leaf("Detail A"), leaf("Detail B")]), ("Node Two", [leaf("Detail C")]), leaf("Node Three")])
    jobs.append(("op06-U28-framed", [
        item(framed, "Framed Text Picture, no edit"),
        item(framed, "Framed Text Picture, the first node custT 13 pt", custom_first(framed, g, 1300)),
        item(framed, "Framed Text Picture, the first node custT 20 pt", custom_first(framed, g, 2000)),
        item(framed, "Framed Text Picture, the first node custT 40 pt", custom_first(framed, g, 4000)),
        item(framed, "Framed Text Picture, the first node with two children, no edit", two_kids),
        item(framed, "Framed Text Picture, the first node with two children, custT 13 pt on the node", custom_first(framed, two_kids, 1300)),
        item(framed, "Framed Text Picture, the first node's child custT 9 pt, the node not", custom_child(g, 900)),
        item(framed, "Framed Text Picture, the first node custT 13 pt", custom_first(framed, g, 1300), 400, 250),
    ]))
    gs = stag["parts"]["data"]
    jobs.append(("op07-U28-staggered", [
        item(stag, "Staggered Process, no edit"),
        item(stag, "Staggered Process, the first node custT 12 pt", custom_first(stag, gs, 1200)),
        item(stag, "Staggered Process, the second node custT 12 pt, the first not", custom_nth(gs, 1, 1200)),
    ]))

    # U29
    gb = boxlist["parts"]["data"]
    rows = count(boxlist, "parentText")
    jobs.append(("op08-U29-list1", [
        item(boxlist, "Vertical Box List, no edit"),
        item(boxlist, "Vertical Box List, custT 12 pt on every content point", with_cust_t(boxlist, gb, None, 1200)),
        item(boxlist, "Vertical Box List, custT 12 pt on the parents", custom_parents(gb, 1200)),
        item(boxlist, "Vertical Box List, every parentText custScaleX 131%", edited(boxlist, [("parentText", i, pct("custScaleX", 131)) for i in range(rows)])),
        item(boxlist, "Vertical Box List, every parentText custScaleX 131%, the first custLinFactNeighborY -13.146%",
             edited(boxlist, [("parentText", i, pct("custScaleX", 131) + (" " + pct("custLinFactNeighborY", -13.146) if i == 0 else "")) for i in range(rows)])),
    ]))

    # U30
    vrows = count(vlist, "parentText")
    v_items = [item(vlist, "Vertical Bullet List, no edit")]
    for p in (90, 70, 50):
        v_items.append(one_edit(vlist, "parentText", 0, pct("custScaleY", p), f"custScaleY {p}%"))
    v_items.append(item(vlist, "Vertical Bullet List, every parentText custScaleY 70%", edited(vlist, [("parentText", i, pct("custScaleY", 70)) for i in range(vrows)])))
    v_items.append(one_edit(vlist, "parentText", 0, pct("custScaleX", 101), "custScaleX 101%"))
    v_items.append(one_edit(vlist, "parentText", 0, pct("custScaleX", 120), "custScaleX 120%"))
    v_items.append(item(vlist, "Vertical Bullet List, the first parentText custScaleY 70%", edited(vlist, [("parentText", 0, pct("custScaleY", 70))]), 650, 600))
    jobs.append(("op09-U30-vlist2", v_items))
    jobs.append(("op10-U30-list1", [
        item(boxlist, "Vertical Box List, no edit"),
        one_edit(boxlist, "parentText", 0, pct("custScaleY", 70), "custScaleY 70%"),
        one_edit(boxlist, "parentText", 0, pct("custScaleY", 150), "custScaleY 150%"),
    ]))

    # U31
    jobs.append(("op11-U31-lprocess1", [
        item(plist, "Process List, no edit"),
        one_edit(plist, "header", 0, pct("custScaleY", 150), "custScaleY 150%"),
        one_edit(plist, "header", 0, pct("custScaleY", 200), "custScaleY 200%"),
        one_edit(plist, "child", 0, pct("custScaleY", 150), "custScaleY 150%"),
        item(venn3, "Linear Venn, no edit"),
        one_edit(venn3, "Name5", 0, pct("custScaleY", 150), "custScaleY 150%"),
    ]))

    # U32
    framed4 = tree(framed, [leaf(f"Node {i}") for i in range(1, 5)])
    jobs.append(("op12-U32-snakes", [
        item(bend, "Basic Bending Process, no edit"),
        one_edit(bend, "node", 0, pct("custScaleX", 150), "custScaleX 150%"),
        one_edit(bend, "node", 2, pct("custScaleX", 150), "custScaleX 150% (on the reversed line)"),
        item(vbend, "Vertical Bending Process, no edit"),
        one_edit(vbend, "node", 0, pct("custScaleX", 150), "custScaleX 150%"),
        item(framed, "Framed Text Picture, dir rev, no edit", reversed_dir(g)),
        item(framed, "Framed Text Picture, dir rev, the first ParentText custScaleX 150%", reversed_dir(edited(framed, [("ParentText", 0, pct("custScaleX", 150))]))),
        item(framed, "Framed Text Picture, 4 items, no edit", framed4),
        item(framed, "Framed Text Picture, 4 items, the fourth ParentText custScaleX 150%", with_pres(framed, framed4, "ParentText", 3, pct("custScaleX", 150), 3, 4)),
    ]))

    n = fp_build(out, control, "cr082-open", jobs)
    print(f"staged cr082-open ({len(jobs)} jobs, {n} diagrams), with its control")


def custom_child(data, sz):
    """custT at sz on the first content point that is a child (has a parent other than the doc), the node not."""
    doc = re.search(r'<dgm:pt modelId="([^"]+)" type="doc">', data).group(1)
    kids = [m.group(2) for m in re.finditer(r'<dgm:cxn modelId="[^"]+"(?: type="parOf")? srcId="([^"]+)" destId="([^"]+)" srcOrd', data)
            if m.group(1) != doc]
    assert kids, "no child"
    return custom_on(data, kids[0], sz)


def custom_nth(data, n, sz):
    """custT at sz on the n-th top-level node (0-based), its text's runs at sz."""
    doc = re.search(r'<dgm:pt modelId="([^"]+)" type="doc">', data).group(1)
    tops = [m.group(1) for m in re.finditer(r'<dgm:cxn modelId="[^"]+"(?: type="parOf")? srcId="' + re.escape(doc) + r'" destId="([^"]+)" srcOrd', data)]
    return custom_on(data, tops[n], sz)


def custom_parents(data, sz):
    """custT at sz on every top-level node."""
    doc = re.search(r'<dgm:pt modelId="([^"]+)" type="doc">', data).group(1)
    for top in re.findall(r'<dgm:cxn modelId="[^"]+"(?: type="parOf")? srcId="' + re.escape(doc) + r'" destId="([^"]+)" srcOrd', data):
        data = custom_on(data, top, sz)
    return data


def custom_on(data, node, sz):
    m = re.search(r'(<dgm:pt modelId="' + re.escape(node) + r'"(?: type="node")?>)(<dgm:prSet\b[^>]*?)(/?>)(.*?)</dgm:pt>', data, re.S)
    assert m and "custT=" not in m.group(2), node
    body = re.sub(r'<a:rPr\b(?![^>]*\bsz=)', f'<a:rPr sz="{sz}"', m.group(4))
    body = re.sub(r'<a:r>(?!<a:rPr)', f'<a:r><a:rPr lang="en-US" sz="{sz}"/>', body)
    return data[:m.start()] + m.group(1) + m.group(2) + ' custT="1"' + m.group(3) + body + "</dgm:pt>" + data[m.end():]


if __name__ == "__main__":
    main()
