#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, Vertical Bullet List's custom text under a hand scale (findings section 13.28; Jason 2026-11-23:
"then Vertical Bullet List and Vertical Box List", on his standing word for CR-082 rounds): one Word round,
cr082-vlist, every diagram with no cache, so that Word lays each out at open and caches it.

The survey's Vertical Bullet Lists that are off (s82-0b2ae5f6ed-04, -05, -07) each hold one custom-text point (custT,
14 pt) whose parentText is hand-scaled (custScaleY 0.35, 0.55) and whose data point carries the hand-sized box
(spPr xfrm). Word's cache equals that box: 0.52 x primFontSz (64 pt, 38 pt) x the scale, as at the hand edit. Our
font search measures the custom text at its own size, finds that it never fits the scaled box, and goes down to the
floor (5 pt). Which size Word picks when it lays the diagram out afresh is the question. (The round's answer, section
13.28: the rows at 65 pt as if unscaled, then scaled; our cause was the custom text's inset, taken at the searched
size.)

    python3 -I build_phase4_vlist_probes.py <gallery>/docx <control.docx> <staging-dir>

- v1-custom   the gallery's flat3 (Alpha, Beta's long label, Gamma) at 650 x 400 pt: no edit (its control); every
              point custom text at 14 pt; and with every parentText custScaleY 35 %, 55 %, 150 %; a hand scale of
              35 % alone; custom text on Alpha alone, every parentText at 35 %; custom text at 40 pt, 35 %; at 14 pt,
              35 %, in a 432 x 120 pt frame; two paragraphs a point at 14 pt, 35 %, 432 x 160 pt.
- v2-box      the data point's own box (spPr xfrm, as Word writes it at a hand resize): custom text at 14 pt with
              every parentText at 35 % and Alpha's box stated; custom text alone with Alpha's box stated; and, in
              the same job, two cases stating no box: the gallery's hier5 (parents with childText) with custom text (parents 20 pt, children 16 pt), every
              parentText at 52 % and every childText at 102 %; and with the second parentText moved
              custLinFactNeighborY -4.4 %.
The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import count, fp_build, pct, pres_edited  # noqa: E402

EMU_PT = 12700
POINT = re.compile(r'<dgm:pt modelId="[^"]+"(?: type="node")?><dgm:prSet phldrT="[^"]*"[^>]*/>.*?</dgm:pt>', re.S)


def custom(data, sizes, paragraphs=None):
    """data with the content points (data order) at sizes {index: points}: custT, each run's sz; paragraphs
    {index: [text, ...]} replaces a point's text with those paragraphs."""
    pts = list(POINT.finditer(data))
    out, last = [], 0
    for i, m in enumerate(pts):
        if i not in sizes and not (paragraphs and i in paragraphs):
            continue
        pt = m.group(0)
        if paragraphs and i in paragraphs:
            body = "".join(f"<a:p>{p4.run(t)}</a:p>" for t in paragraphs[i])
            pt, n = re.subn(r"<a:p>.*</a:p>", lambda _: body, pt, count=1, flags=re.S)
            assert n == 1, i
        if i in sizes:
            pt = re.sub(r'(<dgm:prSet phldrT="[^"]*")/>', r'\1 custT="1"/>', pt, count=1)
            pt, n = re.subn(r'<a:rPr lang="en-US"/>', f'<a:rPr lang="en-US" sz="{round(sizes[i] * 100)}"/>', pt)
            assert n >= 1, i
        out.append(data[last:m.start()] + pt)
        last = m.end()
    return "".join(out) + data[last:]


def boxed(data, i, x, y, cx, cy):
    """data with the i-th content point's spPr given an xfrm (EMU), as Word writes a hand-resized shape's."""
    pts = list(POINT.finditer(data))
    m = pts[i]
    pt, n = re.subn(r"<dgm:spPr/>", f'<dgm:spPr><a:xfrm><a:off x="{x}" y="{y}"/><a:ext cx="{cx}" cy="{cy}"/></a:xfrm>'
                    "</dgm:spPr>", m.group(0), count=1)
    assert n == 1, i
    return data[:m.start()] + pt + data[m.end():]


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    nc = {"cache": False}
    f3, h5 = read("vertical-bullet-list--flat3"), read("vertical-bullet-list--hier5")
    assert count(f3, "parentText") == 3, count(f3, "parentText")
    assert count(h5, "parentText") == 3 and count(h5, "childText") == 2, (count(h5, "parentText"), count(h5, "childText"))
    assert len(POINT.findall(f3["parts"]["data"])) == 3 and len(POINT.findall(h5["parts"]["data"])) == 5

    def case(d, title, sizes=None, scale=None, child_scale=None, extra=None, paragraphs=None, box=None, w=650, h=400):
        data = d["parts"]["data"]
        if sizes or paragraphs:
            data = custom(data, sizes or {}, paragraphs)
        if box is not None:
            data = boxed(data, *box)
        dd = lambda: dict(d, parts=dict(d["parts"], data=data))  # noqa: E731
        if scale is not None or extra:
            edits = {i: pct("custScaleY", scale) for i in range(count(d, "parentText"))} if scale is not None else {}
            for i, attrs in (extra or {}).items():
                edits[i] = (edits[i] + " " if i in edits else "") + attrs
            data = pres_edited(dd(), "parentText", edits)
        if child_scale is not None:
            data = pres_edited(dd(), "childText", {i: pct("custScaleY", child_scale) for i in range(count(d, "childText"))})
        changed = data != d["parts"]["data"]
        frame = p4.sized(d, round(w * EMU_PT), round(h * EMU_PT))
        return (frame, f"Vertical Bullet List, {d['name'].split('--')[1]}, {title}, {w:g} x {h:g} pt, no cache",
                dict(nc, data=data) if changed else nc)

    every = lambda pt: {i: pt for i in range(3)}  # noqa: E731
    jobs = [("v1-custom", [
        case(f3, "no edit"),
        case(f3, "custom text 14 pt", sizes=every(14)),
        case(f3, "custom text 14 pt, parentText custScaleY 35%", sizes=every(14), scale=35),
        case(f3, "custom text 14 pt, parentText custScaleY 55%", sizes=every(14), scale=55),
        case(f3, "custom text 14 pt, parentText custScaleY 150%", sizes=every(14), scale=150),
        case(f3, "parentText custScaleY 35%", scale=35),
        case(f3, "custom text 14 pt on Alpha alone, parentText custScaleY 35%", sizes={0: 14}, scale=35),
        case(f3, "custom text 40 pt, parentText custScaleY 35%", sizes=every(40), scale=35),
        case(f3, "custom text 14 pt, parentText custScaleY 35%", sizes=every(14), scale=35, w=432, h=120),
        case(f3, "custom text 14 pt in two paragraphs, parentText custScaleY 35%", sizes=every(14), scale=35,
             paragraphs={i: [f"First line {i + 1}", f"Second line {i + 1}"] for i in range(3)}, w=432, h=160)])]
    jobs.append(("v2-box", [
        case(f3, "custom text 14 pt, parentText custScaleY 35%, Alpha's box stated", sizes=every(14), scale=35,
             box=(0, 0, 119062, 8255000, 419100)),
        case(f3, "custom text 14 pt, Alpha's box stated", sizes=every(14), box=(0, 0, 119062, 8255000, 419100)),
        case(h5, "custom text (parents 20 pt, children 16 pt), parentText custScaleY 52%, childText 102%",
             sizes={0: 20, 1: 16, 2: 20, 3: 20, 4: 16}, scale=52, child_scale=102),
        case(h5, "custom text (parents 20 pt, children 16 pt), parentText custScaleY 52%, childText 102%, the second "
             "parentText custLinFactNeighborY -4.4%", sizes={0: 20, 1: 16, 2: 20, 3: 20, 4: 16}, scale=52,
             child_scale=102, extra={1: pct("custLinFactNeighborY", -4.358)})]))
    n = fp_build(out, control, "cr082-vlist", jobs)
    print(f"staged cr082-vlist ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
