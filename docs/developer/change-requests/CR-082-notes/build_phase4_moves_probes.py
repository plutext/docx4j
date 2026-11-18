#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, the hand moves (findings section 13.8; Jason 2026-11-19: "let's do another round which covers
those things"): one Word round, cr082-moves, every diagram with no cache, so that Word lays each out at open and
caches it. It covers what round cr082-step3 left unmeasured about custLinFactX/Y and custLinFactNeighborX/Y:

    python3 -I build_phase4_moves_probes.py <gallery>/docx <control.docx> <staging-dir>

- m1-orgchart     Organization Chart (hier5): the manager moved down and up (a moved source's bend; the frame's
                  top), the manager and a report both moved, a report moved a little up; the frame's right and
                  bottom edges (Node Four right, Node Four and Node Three down); a report both hand-scaled and
                  moved (which size the move takes), and scaled then pushed past the left edge; a report's report
                  moved up past its manager's bottom.
- m2-hierarchy    Hierarchy (hier5): the same questions on its root, second and third levels.
- m3-horizontal   Horizontal Organization Chart and Horizontal Hierarchy: moves across the flow and along it (a
                  bend between columns).
- m4-other        moves outside the hierarchies: Basic Cycle, Basic Radial (a spoke, the hub), Basic Pyramid (a
                  band), Basic Block List and Vertical Bending Process (snakes; cr082-step3's s1 has two moves
                  each already).
Each layout's first diagram is it unedited, its control, except the two snakes, whose controls are in
cr082-step3's s1. The gallery's files stay on the share (phase 0
section 2); only this script is committed."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
from build_phase4_step3_probes import count, fp_build, pct, pres_edited  # noqa: E402


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    nc = {"cache": False}

    def items(d, label, cases):
        """(edits by presName, title) cases: edits {presName: {index: attrs}}; empty is the diagram as it is."""
        out_ = []
        for edits, title in cases:
            data = None
            for name, e in edits.items():
                dd = dict(d, parts=dict(d["parts"], data=data)) if data else d
                data = pres_edited(dd, name, e)
            out_.append((d, f"{label}, {title}, no cache", dict(nc, data=data) if data else nc))
        return out_

    X = lambda p: pct("custLinFactNeighborX", p)  # noqa: E731
    Y = lambda p: pct("custLinFactNeighborY", p)  # noqa: E731
    org = read("organization-chart--hier5")
    # rootText in data order: 0 Node Two (over Node Five), 1 Node Five, 2 Node Three (over Node Four), 3 Node Four
    jobs = [("m1-orgchart", items(org, "Organization Chart", [
        ({}, "no edit"),
        ({"rootText1": {0: Y(30)}}, "the manager custLinFactNeighborY 30%"),
        ({"rootText1": {0: Y(100)}}, "the manager custLinFactNeighborY 100%"),
        ({"rootText1": {0: Y(-30)}}, "the manager custLinFactNeighborY -30%"),
        ({"rootText1": {0: pct("custLinFactY", 30)}}, "the manager custLinFactY 30%"),
        ({"rootText1": {0: Y(30)}, "rootText": {0: Y(30)}}, "the manager and Node Two custLinFactNeighborY 30%"),
        ({"rootText": {0: Y(-20)}}, "Node Two custLinFactNeighborY -20%"),
        ({"rootText": {0: Y(30)}}, "Node Two custLinFactNeighborY 30% (Node Five below it)"),
        ({"rootText": {3: X(100)}}, "Node Four custLinFactNeighborX 100% (past the right edge)"),
        ({"rootText": {3: Y(50)}}, "Node Four custLinFactNeighborY 50% (past the bottom)"),
        ({"rootText": {2: Y(300)}}, "Node Three custLinFactNeighborY 300% (past the bottom)"),
        ({"rootText": {0: pct("custScaleX", 150) + " " + X(50)}}, "Node Two custScaleX 150% and NeighborX 50%"),
        ({"rootText": {0: pct("custScaleY", 150) + " " + Y(50)}}, "Node Two custScaleY 150% and NeighborY 50%"),
        ({"rootText": {0: pct("custScaleX", 80) + " " + pct("custLinFactX", 50)}},
         "Node Two custScaleX 80% and custLinFactX 50%"),
        ({"rootText": {0: pct("custScaleX", 150) + " " + X(-100)}}, "Node Two custScaleX 150% and NeighborX -100%"),
        ({"rootText": {1: Y(-100)}}, "Node Five custLinFactNeighborY -100% (above its manager's bottom)")]))]
    hier = read("hierarchy--hier5")
    # text2: 0 Node Two, 1 Node Three; text3: 0 Node Five, 1 Node Four
    jobs.append(("m2-hierarchy", items(hier, "Hierarchy", [
        ({}, "no edit"),
        ({"text": {0: Y(30)}}, "the root custLinFactNeighborY 30%"),
        ({"text": {0: Y(-30)}}, "the root custLinFactNeighborY -30%"),
        ({"text": {0: X(50)}}, "the root custLinFactNeighborX 50%"),
        ({"text": {0: Y(30)}, "text2": {0: Y(30)}}, "the root and Node Two custLinFactNeighborY 30%"),
        ({"text2": {1: X(300)}}, "Node Three custLinFactNeighborX 300% (past the right edge)"),
        ({"text3": {1: Y(100)}}, "Node Four custLinFactNeighborY 100% (past the bottom)"),
        ({"text2": {0: pct("custScaleX", 150) + " " + X(50)}}, "Node Two custScaleX 150% and NeighborX 50%"),
        ({"text2": {0: pct("custScaleY", 150) + " " + Y(50)}}, "Node Two custScaleY 150% and NeighborY 50%"),
        ({"text3": {0: Y(-100)}}, "Node Five custLinFactNeighborY -100% (above its manager's bottom)")])))
    horg, hh = read("horizontal-organization-chart--hier5"), read("horizontal-hierarchy--hier5")
    jobs.append(("m3-horizontal",
                 items(horg, "Horizontal Organization Chart", [
                     ({}, "no edit"),
                     ({"rootText": {0: X(50)}}, "Node Two custLinFactNeighborX 50%"),
                     ({"rootText": {0: Y(50)}}, "Node Two custLinFactNeighborY 50%"),
                     ({"rootText1": {0: X(30)}}, "the manager custLinFactNeighborX 30%"),
                     ({"rootText": {2: X(-30)}}, "Node Three custLinFactNeighborX -30%")])
                 + items(hh, "Horizontal Hierarchy", [
                     ({}, "no edit"),
                     ({"LevelTwoTextNode": {0: X(50)}}, "Node Two custLinFactNeighborX 50%"),
                     ({"LevelTwoTextNode": {0: Y(50)}}, "Node Two custLinFactNeighborY 50%"),
                     ({"LevelOneTextNode": {0: X(30)}}, "the root custLinFactNeighborX 30%")])))
    cyc, rad, pyr = read("basic-cycle--hier5"), read("basic-radial--hier5"), read("basic-pyramid--hier5")
    bbl, vbp = read("basic-block-list--hier5"), read("vertical-bending-process--hier5")
    assert count(cyc, "node") >= 2 and count(pyr, "level") >= 2 and count(vbp, "node") >= 2
    jobs.append(("m4-other",
                 items(cyc, "Basic Cycle", [
                     ({}, "no edit"),
                     ({"node": {0: X(50)}}, "node 1 custLinFactNeighborX 50%"),
                     ({"node": {0: Y(50)}}, "node 1 custLinFactNeighborY 50%"),
                     ({"node": {1: pct("custLinFactX", 50)}}, "node 2 custLinFactX 50%")])
                 + items(rad, "Basic Radial", [
                     ({}, "no edit"),
                     ({"node": {0: X(50)}}, "spoke 1 custLinFactNeighborX 50%"),
                     ({"node": {0: Y(50)}}, "spoke 1 custLinFactNeighborY 50%"),
                     ({"centerShape": {0: X(30)}}, "the hub custLinFactNeighborX 30%")])
                 + items(pyr, "Basic Pyramid", [
                     ({}, "no edit"),
                     ({"level": {0: X(30)}}, "band 1 custLinFactNeighborX 30%"),
                     ({"level": {1: Y(50)}}, "band 2 custLinFactNeighborY 50%")])
                 + items(bbl, "Basic Block List", [
                     ({"node": {1: pct("custLinFactX", 50)}}, "node 2 custLinFactX 50%"),
                     ({"node": {1: pct("custScaleX", 150) + " " + X(50)}}, "node 2 custScaleX 150% and NeighborX 50%")])
                 + items(vbp, "Vertical Bending Process", [
                     ({"node": {0: Y(50)}}, "node 1 custLinFactNeighborY 50%"),
                     ({"node": {0: pct("custLinFactX", 30)}}, "node 1 custLinFactX 30%")])))
    n = fp_build(out, control, "cr082-moves", jobs)
    print(f"staged cr082-moves ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
