#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, Labeled Hierarchy's bands (findings sections 13.10, 13.16; Jason 2026-11-23: "stage it"): one Word
round, cr082-labeled, every diagram with no cache, so that Word lays each out at open and caches it.

    python3 -I build_phase4_labeled_probes.py <gallery>/docx <control.docx> <staging-dir>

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


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    nc = {"cache": False}
    lab, hlab = read("labeled-hierarchy--hier5"), read("horizontal-labeled-hierarchy--hier5")

    def gen(d, label, k, w, h, deep=False):
        sized = p4.sized(d, round(w * EMU_PT), round(h * EMU_PT))
        title = f"{label}, {k} top nodes{', a deeper first tree' if deep else ''}, {w:g} x {h:g} pt, no cache"
        return (sized, title, dict(nc, data=tree(d, tops(k, deep))))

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
