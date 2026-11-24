#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082, Organization Chart's text a point over Word's (phase 4 findings section 13.29, open; Jason 2026-11-24: "fix
the org chart text size"), one Word round, cr082-orgfit, on his standing word for CR-082 rounds.

Where a word's width sets the size, Word's size is a point under ours at a fit margin of 0.003 to 0.23 pt, though it
accepts a 0.145 pt margin in Radial Cycle. Neither the font (Akasia measures as Aptos to 0.001 pt) nor a threshold
explains it (phase 5 findings section 8). This round measures Word's threshold: one-node Organization Charts, one word
each, in a tall frame so that the width binds, the frame stepped in fine increments so that the box's room at the target
size crosses the band where the word's kerned and plain widths lie. Word's size in each says on which side of its
threshold the room is.

    python3 -I build_orgchart_fit_probes.py <gallery>/docx <control.docx> <staging-dir> <plan.tsv> [<set>]

The second round, cr082-orgspace (set cr082-orgspace), took texts of one, two and four spaces and no kerning pair, at
34, 37 and 30 pt, to see how Word measures a space (the first round's one unexplained rejection was a line of two
spaces).

plan.tsv (from the frame planner): job, word, frame width pt, frame height pt, one line per diagram; one job a word
and size. No cache: Word lays each out at open. The gallery's files stay on the share (phase 0 section 2)."""
import collections
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_phase4_probes as p4  # noqa: E402
import build_probes as bp  # noqa: E402
from build_phase4_orgchart_probes import typed_tree  # noqa: E402
from build_phase4_step3_probes import fp_build  # noqa: E402

EMU_PT = 12700


def main():
    gallery, control, out, plan = sys.argv[1:5]
    set_name = sys.argv[5] if len(sys.argv) > 5 else "cr082-orgfit"
    h5 = bp.read_diagram(os.path.join(gallery, "organization-chart--hier5.docx"))
    jobs = collections.OrderedDict()
    for line in open(plan):
        if not line.strip() or line.startswith("#"):
            continue
        job, word, w, h = line.rstrip("\n").split("\t")
        w, h = float(w), float(h)
        d = p4.sized(h5, round(w * EMU_PT), round(h * EMU_PT))
        jobs.setdefault(job, []).append((d, f"Organization Chart, one node \"{word}\", {w:.3f} x {h:g} pt, no cache",
                                         {"cache": False, "data": typed_tree(h5, [(word, [])])}))
    n = fp_build(out, control, set_name, list(jobs.items()))
    print(f"staged {set_name} ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
