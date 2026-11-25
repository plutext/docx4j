#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 8, hand edits on the listed layouts (phase8-findings.md section 12; Jason 2026-11-26: "let's Measure
instead of assuming"; run on his standing word for CR-082 rounds): one Word round, cr082-edit, every diagram with no
cache, so that Word lays each out at open and caches it.

The list's first tier lays out a diagram whatever its hand edits; of its layouts, 86 have no hand-edited instance in
the gate's sets, and the survey's 43 hand-edited diagrams on them are 29 within 1 pt and 14 off. This round gives the
20 of those layouts the survey's hand-edited diagrams use (Radial Cycle, Vertical Box List, Horizontal Multi-Level
Hierarchy, Table List, Vertical Bullet List, Opposing Ideas, Vertical Block List, Vertical Picture List, Staggered
Process, Trapezoid List, Titled Matrix, Upward Arrow, Grouped List, Segmented Process, Text Cycle, Process List,
Framed Text Picture, Linear Venn, Segmented Cycle, Basic Venn) hand-edited instances of their own, so that
allowed_layouts.py puts in the second tier (laid out only unedited, section 9) the ones whose edits the engine
doesn't follow. One job a layout, on the gallery's diagram, 650 x 400 pt as the gallery has it:

- no edit (the pair of the rest);
- each of up to two of the survey's diagrams' edits on the gallery's diagram: every cust* attribute of a presentation
  point onto the gallery's point of that name and index, where it has one; custT onto as many content points, with
  the survey's run size;
- one edit at a time on the shape the survey edits most (where the gallery's diagram has none of it, a shape of its
  own: Segmented Cycle's first arrow, Process List's header, Framed Text Picture's text, Basic Venn's first circle):
  custScaleX 150 %, custScaleY 70 %, custLinFactNeighborX 30 %, custLinFactNeighborY -30 %;
- custT on every content point, its runs at 14 pt;
- the rings (Radial Cycle, Text Cycle, Segmented Cycle): custRadScaleRad 120 % and custRadScaleInc 10 % on the first
  node; Text Cycle custAng 30 degrees on the first node.

    python3 -I build_phase8_edit_probes.py <gallery>/docx <survey pptx dir> <control.docx> <staging-dir>

Only the edits' numbers are read from the survey (web-crawled documents): never their text. The gallery's files, the
survey's and Word's saves stay on the share (phase 0 section 2); only this script is committed."""
import collections
import os
import re
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
from build_phase4_step3_probes import count, fp_build, pct, pres_edited  # noqa: E402

# layout: (gallery file, the survey's hand-edited diagrams on it)
LAYOUTS = [
    ("radial6", "radial-cycle--hier5", ["s82-026cc773d1-01", "s82-2058aa156d-01"]),
    ("list1", "vertical-box-list--hier5", ["s82-06e942e40c-02", "s82-2f93d59dc6-01"]),
    ("HorizontalMultiLevelHierarchy", "horizontal-multi-level-hierarchy--hier5", ["s82-50c0711da2-01", "s82-0b2ae5f6ed-09"]),
    ("hList3", "table-list--hier5", ["s82-0b2ae5f6ed-03"]),
    ("vList2", "vertical-bullet-list--hier5", ["s82-0b2ae5f6ed-04", "s82-21f1a076c3-01"]),
    ("OpposingIdeas", "opposing-ideas--fallback-n4", ["s82-0b2ae5f6ed-08"]),
    ("vList5", "vertical-block-list--hier5", ["s82-108229240d-01", "s82-34fb37500a-01"]),
    ("vList4", "vertical-picture-list--hier5", ["s82-118bd487de-01", "s82-420c436a4d-01"]),
    ("vProcess5", "staggered-process--hier5", ["s82-1337956803-01", "s82-2a3742a575-02"]),
    ("hList6", "trapezoid-list--hier5", ["s82-13e0ba3c2f-02"]),
    ("matrix1", "titled-matrix--fallback-n1", ["s82-1aabf0dc9e-01", "s82-4e120e261a-01"]),
    ("arrow2", "upward-arrow--hier5", ["s82-1c78f7d646-01"]),
    ("lProcess2", "grouped-list--hier5", ["s82-229c3afb72-01"]),
    ("process4", "segmented-process--hier5", ["s82-33460f8f68-01", "s82-4fcd8979cd-03"]),
    ("cycle1", "text-cycle--hier5", ["s82-3cb6c24013-01"]),
    ("lProcess1", "process-list--hier5", ["s82-49ad01be10-01"]),
    ("FramedTextPicture", "framed-text-picture--hier5", ["s82-4c225a08cb-01"]),
    ("venn3", "linear-venn--hier5", ["s82-4f145c6b26-01"]),
    ("cycle8", "segmented-cycle--hier5", ["s82-4f25d7e165-01"]),
    ("venn1", "basic-venn--hier5", ["s82-4fcd8979cd-02"]),
]
RING_NODE = {"radial6": "node", "cycle1": "node", "cycle8": "node"}
# where the survey's edits name no shape the gallery's diagram has: the shape the one-at-a-time edits go on
SHAPE = {"cycle8": "arrowWedge1", "lProcess1": "header", "FramedTextPicture": "ParentText", "venn1": "circ1"}

CONTENT_PT = r'<dgm:pt modelId="[^"]+"(?: type="node")?><dgm:prSet\b[^>]*?/?>'


def survey_edits(path):
    """A survey diagram's edits: [(presName, index among its name's points, 'attrs')], and its custT count and size."""
    with zipfile.ZipFile(path) as z:
        x = z.read("ppt/diagrams/data1.xml").decode("utf-8", "replace")
    seen, pres = collections.Counter(), []
    for p in re.findall(r'<dgm:prSet presAssocID="[^"]+" presName="[^"]+"[^>]*>', x):
        name = re.search(r'presName="([^"]+)"', p).group(1)
        attrs = " ".join(f'{a}="{v}"' for a, v in re.findall(r'\b(cust[A-Za-z]+)="([^"]*)"', p))
        if attrs:
            pres.append((name, seen[name], attrs))
        seen[name] += 1
    cust_t = len(re.findall(r'<dgm:pt modelId="[^"]+"(?: type="node")?><dgm:prSet\b[^>]*custT="1"', x))
    sz = re.search(r'custT="1"[^>]*/?>.*?<a:rPr\b[^>]*\bsz="(\d+)"', x, re.S)
    return pres, cust_t, int(sz.group(1)) if sz else 1400


def with_cust_t(d, data, n, sz):
    """custT on the first n content points (all where n is None), their runs at sz (hundredths of a point)."""
    out, last, done = [], 0, 0
    for m in re.finditer(r'(<dgm:pt modelId="[^"]+"(?: type="node")?>)(<dgm:prSet\b[^>]*?)(/?>)(.*?)</dgm:pt>', data, re.S):
        if n is not None and done >= n:
            break
        if "custT=" in m.group(2) or "<a:t>" not in m.group(4):
            continue
        body = re.sub(r'<a:rPr\b(?![^>]*\bsz=)', f'<a:rPr sz="{sz}"', m.group(4))
        body = re.sub(r'<a:r>(?!<a:rPr)', f'<a:r><a:rPr lang="en-US" sz="{sz}"/>', body)
        out.append(data[last:m.start()] + m.group(1) + m.group(2) + ' custT="1"' + m.group(3) + body + "</dgm:pt>")
        last = m.end()
        done += 1
    assert done, (d["name"], "no content point")
    return "".join(out) + data[last:]


def main():
    gallery, survey, control, out = sys.argv[1:5]
    nc = {"cache": False}
    jobs = []
    for i, (lay, gname, surveyed) in enumerate(LAYOUTS, 1):
        d = bp.read_diagram(os.path.join(gallery, gname + ".docx"))
        items = [(d, f"{gname}, no edit, no cache", nc)]

        def edited(edits, title, cust_t=None):
            """edits: [(presName, index, attrs)] applied where the gallery has that point; cust_t: (n, sz)."""
            data, applied = d["parts"]["data"], 0
            for name, idx, attrs in edits:
                if idx < count(dict(d, parts=dict(d["parts"], data=data)), name):
                    data = pres_edited(dict(d, parts=dict(d["parts"], data=data)), name, {idx: attrs})
                    applied += 1
            if cust_t:
                data = with_cust_t(d, data, *cust_t)
                applied += 1
            if applied:
                items.append((d, f"{gname}, {title}, no cache", dict(nc, data=data)))

        shapes = collections.Counter()
        for s in surveyed:
            pres, n_t, sz = survey_edits(os.path.join(survey, s + ".pptx"))
            edited(pres, f"{s}'s hand edits", (n_t, sz) if n_t else None)
            for name, _, _ in pres:
                shapes[name] += 1
        shape = next((n for n, _ in shapes.most_common() if count(d, n)), SHAPE.get(lay))
        if shape:
            for attrs, title in ((pct("custScaleX", 150), "custScaleX 150%"), (pct("custScaleY", 70), "custScaleY 70%"),
                                 (pct("custLinFactNeighborX", 30), "custLinFactNeighborX 30%"),
                                 (pct("custLinFactNeighborY", -30), "custLinFactNeighborY -30%")):
                edited([(shape, 0, attrs)], f"the first {shape} {title}")
        edited([], "custT on every content point at 14 pt", (None, 1400))
        if lay in RING_NODE and count(d, RING_NODE[lay]):
            node = RING_NODE[lay]
            edited([(node, 0, pct("custRadScaleRad", 120) + " " + pct("custRadScaleInc", 10))],
                   f"the first {node} custRadScaleRad 120% custRadScaleInc 10%")
            if lay == "cycle1":
                edited([(node, 0, 'custAng="1800000"')], f"the first {node} custAng 30 degrees")
        jobs.append((f"ed{i:02d}-{lay}", items))

    n = fp_build(out, control, "cr082-edit", jobs)
    print(f"staged cr082-edit ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
