#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, Labeled Hierarchy's bands (findings sections 13.10, 13.16; Jason 2026-11-23: "stage it"): one Word
round, cr082-labeled, every diagram with no cache, so that Word lays each out at open and caches it.

    python3 -I build_phase4_labeled_probes.py <gallery>/docx <control.docx> <staging-dir> [shrink | shrink2 | spacer]

With spacer, round cr082-labeled4 (findings section 13.18; Jason 2026-11-23: "do the Word round editing the spacer's
own constants"): each spacer reserves 0.2 L plus an extra that rises with the bands' shrink at a tenth of it and levels
near 0.05 L; the layout's own constants are edited, each variant under a uniqueId of ours (urn:docx4j.org/cr082/lh-*)
so that Word reads the file's definition, at two frames where the bands shrink (4 and 6 top nodes, 650 x 400 pt):
- e1-hoff       the spacer's hOff (-0.2 userA): 0, -0.1, -0.2 (the control, under our uniqueId), -0.3;
- e2-height     the spacer's h (userB): x 0.5, x 1.5;
- e3-band       the band's h (1.2 userA): 1.0, 1.4 (the bands' cap moves).

With shrink2, round cr082-labeled3 (Jason 2026-11-23: "Sweep 4 and 5 bands first"): three bands fit band =
(H - 0.4 L - 0.24 L) / 2.8 to 0.2 pt over 42 probes, four bands that form only to about 1 pt on three; the band
count's part is swept:
- d1-five-h     5 top nodes (4 bands) at 650 x H, H 380 to 680 pt in 20 pt steps;
- d2-six-h      6 top nodes (5 bands) at 650 x H, H 380 to 680 pt in 20 pt steps.

With the argument shrink, round cr082-labeled2 instead (findings section 13.17; Jason 2026-11-23: "do Labeled
Hierarchy's band shrink, via that sweep"): where the bands don't fit, Word shrinks them, not their gaps, and the stack
falls short of the frame by an amount no rule found predicts; a sweep of the frame shows whether it is a staircase:
- c1-four-h     4 top nodes at 650 x H, H 380 to 520 pt in 5 pt steps (the tree width-limited: its level fixed);
- c2-three-h    3 top nodes at 650 x H, H 380 to 500 pt in 10 pt steps;
- c3-four-w     4 top nodes at W x 400, W 550 to 750 pt in 20 pt steps (the level varies).

The first top node's tree is drawn in one lin (hierFlow), the other top nodes as background bands in another
(bgShapesFlow). Round cr082-step3 had one probe each of three top nodes (l1-05: the bands shrunk by 1003/1024 to the
frame, their spacer not; the tree a step under the port's grid) and of the horizontal variant's band (l1-08: the
band at its composite's left, which states no alignment, where the port centres it):
- b1-vertical   Labeled Hierarchy with 3, 4 and 5 top nodes (the first with two children, the others one each) at
                650 x 400, 650 x 500 and 500 x 400 pt; 3 and 4 top nodes under a deeper first tree (two children
                with a grandchild each); the gallery's data (its control).
- b2-horizontal Horizontal Labeled Hierarchy with 2, 3 and 4 top nodes at 650 x 400, 3 at 650 x 300 and 500 x 400;
                the gallery's data.
The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import fp_build, tree  # noqa: E402

EMU_PT = 12700


def tops(k, deep=False):
    first = [(f"Child 1.{i}", [(f"Grandchild 1.{i}", [])] if deep else []) for i in (1, 2)]
    return [("Top 1", first)] + [(f"Top {t}", [(f"Child {t}.1", [])]) for t in range(2, k + 1)]


def lh_variant(d, uid, swaps):
    """d's layout under uniqueId urn:docx4j.org/cr082/<uid>, each (old, new) in swaps replaced (old must occur)."""
    import re
    lay = d["parts"]["layout"]
    lay, n = re.subn(r'uniqueId="[^"]*"', f'uniqueId="urn:docx4j.org/cr082/{uid}"', lay, count=1)
    assert n == 1
    for old, new in swaps:
        assert old in lay, (uid, old)
        lay = lay.replace(old, new)
    return dict(d, parts=dict(d["parts"], layout=lay))


HOFF = '<dgm:constr type="hOff" for="ch" forName="vSp" refType="userA" fact="-0.2"/>'
VSP_H = '<dgm:constr type="h" for="ch" forName="vSp" refType="userB"/>'
BAND_H = '<dgm:constr type="h" for="ch" forName="bgRect" refType="userA" fact="1.2"/>'


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    nc = {"cache": False}
    lab, hlab = read("labeled-hierarchy--hier5"), read("horizontal-labeled-hierarchy--hier5")

    def gen(d, label, k, w, h, deep=False):
        sized = p4.sized(d, round(w * EMU_PT), round(h * EMU_PT))
        title = f"{label}, {k} top nodes{', a deeper first tree' if deep else ''}, {w:g} x {h:g} pt, no cache"
        return (sized, title, dict(nc, data=tree(d, tops(k, deep))))

    if sys.argv[4:] == ["spacer"]:
        def variant(uid, swaps, label):
            v = lh_variant(lab, uid, swaps)
            return [gen(v, f"Labeled Hierarchy, {label}", k, 650, 400) for k in (4, 6)]
        jobs = [("e1-hoff", variant("lh-hoff-0", [(HOFF, HOFF.replace('fact="-0.2"', 'fact="0"'))], "the spacer's hOff 0")
                 + variant("lh-hoff-01", [(HOFF, HOFF.replace('-0.2', '-0.1'))], "the spacer's hOff -0.1 userA")
                 + variant("lh-hoff-02", [], "its definition under our uniqueId")
                 + variant("lh-hoff-03", [(HOFF, HOFF.replace('-0.2', '-0.3'))], "the spacer's hOff -0.3 userA")),
                ("e2-height", variant("lh-vsp-05", [(VSP_H, VSP_H.replace('/>', ' fact="0.5"/>'))], "the spacer's h 0.5 userB")
                 + variant("lh-vsp-15", [(VSP_H, VSP_H.replace('/>', ' fact="1.5"/>'))], "the spacer's h 1.5 userB")),
                ("e3-band", variant("lh-band-10", [(BAND_H, BAND_H.replace('1.2', '1.0'))], "the band's h 1.0 userA")
                 + variant("lh-band-14", [(BAND_H, BAND_H.replace('1.2', '1.4'))], "the band's h 1.4 userA"))]
        n = fp_build(out, control, "cr082-labeled4", jobs)
        print(f"staged cr082-labeled4 ({len(jobs)} jobs, {n} diagrams), with its control")
        return
    if sys.argv[4:] == ["shrink2"]:
        jobs = [("d1-five-h", [gen(lab, "Labeled Hierarchy", 5, 650, 380 + 20 * i) for i in range(16)]),
                ("d2-six-h", [gen(lab, "Labeled Hierarchy", 6, 650, 380 + 20 * i) for i in range(16)])]
        n = fp_build(out, control, "cr082-labeled3", jobs)
        print(f"staged cr082-labeled3 ({len(jobs)} jobs, {n} diagrams), with its control")
        return
    if sys.argv[4:] == ["shrink"]:
        jobs = [("c1-four-h", [gen(lab, "Labeled Hierarchy", 4, 650, 380 + 5 * i) for i in range(29)]),
                ("c2-three-h", [gen(lab, "Labeled Hierarchy", 3, 650, 380 + 10 * i) for i in range(13)]),
                ("c3-four-w", [gen(lab, "Labeled Hierarchy", 4, 550 + 20 * i, 400) for i in range(11)])]
        n = fp_build(out, control, "cr082-labeled2", jobs)
        print(f"staged cr082-labeled2 ({len(jobs)} jobs, {n} diagrams), with its control")
        return
    jobs = [("b1-vertical",
             [(lab, "Labeled Hierarchy, the gallery's data, no cache", nc)]
             + [gen(lab, "Labeled Hierarchy", k, w, h) for k in (3, 4, 5) for w, h in ((650, 400), (650, 500), (500, 400))]
             + [gen(lab, "Labeled Hierarchy", k, 650, 400, deep=True) for k in (3, 4)]),
            ("b2-horizontal",
             [(hlab, "Horizontal Labeled Hierarchy, the gallery's data, no cache", nc)]
             + [gen(hlab, "Horizontal Labeled Hierarchy", k, 650, 400) for k in (2, 3, 4)]
             + [gen(hlab, "Horizontal Labeled Hierarchy", 3, w, h) for w, h in ((650, 300), (500, 400))])]
    n = fp_build(out, control, "cr082-labeled", jobs)
    print(f"staged cr082-labeled ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
