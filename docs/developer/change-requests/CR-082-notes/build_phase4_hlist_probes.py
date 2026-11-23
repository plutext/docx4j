#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, Hierarchy List's hand edits (findings section 13.23; Jason 2026-11-23: "Hierarchy List next",
"run whatever word probes you need without asking me"): one Word round, cr082-hlist, every diagram with no cache,
so that Word lays each out at open and caches it. The survey's Hierarchy Lists are hand-edited: custScaleX/Y on
rootText and every childText (up to 11 times wide), custLinFactNeighborX/Y on both.

    python3 -I build_phase4_hlist_probes.py <gallery>/docx <control.docx> <staging-dir>

- h1-scale    the gallery's hier5 (Node One over Node Two, Three, Four): no edit (its control); rootText custScaleX
              150 %, custScaleY 150 %, both 300 % / 85 %; one childText custScaleX 150 %, 50 %, custScaleY 150 %,
              50 %; every childText custScaleX 300 %, custScaleY 85 %; the survey's shape (rootText 327 % / 85.6 %,
              every childText 1120 % / 85.6 %); a middle childText custScaleY 150 % (its neighbours below it).
- h2-move     rootText custLinFactNeighborX 30 %, -24 %, NeighborY 30 %; one childText NeighborX 30 %, -30 %,
              NeighborY 30 %; every childText NeighborX -30 %; rootText and every childText NeighborX -24 / -30 %
              and NeighborY -1.7 % (the survey's shape); a childText custScaleX 150 % and NeighborX 50 %.
- h3-shape    no edits, other trees and frames: two roots of two children (the survey's shape), one root of one
              child and of six, three roots of one, two and three; the gallery's data at 900 x 300 and 400 x 650.
The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import count, fp_build, pct, pres_edited, tree  # noqa: E402

EMU_PT = 12700


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    nc = {"cache": False}
    hl = read("hierarchy-list--hier5")
    assert count(hl, "rootText") == 1 and count(hl, "childText") == 3, (count(hl, "rootText"), count(hl, "childText"))

    def items(cases):
        """(edits by presName, title) cases: edits {presName: {index: attrs}}; empty is the diagram as it is."""
        out_ = []
        for edits, title in cases:
            data = None
            for name, e in edits.items():
                dd = dict(hl, parts=dict(hl["parts"], data=data)) if data else hl
                data = pres_edited(dd, name, e)
            out_.append((hl, f"Hierarchy List, {title}, no cache", dict(nc, data=data) if data else nc))
        return out_

    S = lambda x=None, y=None: " ".join(  # noqa: E731
        ([pct("custScaleX", x)] if x is not None else []) + ([pct("custScaleY", y)] if y is not None else []))
    X = lambda p: pct("custLinFactNeighborX", p)  # noqa: E731
    Y = lambda p: pct("custLinFactNeighborY", p)  # noqa: E731
    every = lambda attrs: {i: attrs for i in range(3)}  # noqa: E731
    # childText in data order: 0 Node Two, 1 Node Three, 2 Node Four (Node Five its child, in its text)
    jobs = [("h1-scale", items([
        ({}, "no edit"),
        ({"rootText": {0: S(150)}}, "rootText custScaleX 150%"),
        ({"rootText": {0: S(None, 150)}}, "rootText custScaleY 150%"),
        ({"rootText": {0: S(300, 85)}}, "rootText custScaleX 300% custScaleY 85%"),
        ({"childText": {0: S(150)}}, "Node Two custScaleX 150%"),
        ({"childText": {0: S(50)}}, "Node Two custScaleX 50%"),
        ({"childText": {0: S(None, 150)}}, "Node Two custScaleY 150%"),
        ({"childText": {0: S(None, 50)}}, "Node Two custScaleY 50%"),
        ({"childText": every(S(300))}, "every childText custScaleX 300%"),
        ({"childText": every(S(None, 85))}, "every childText custScaleY 85%"),
        ({"rootText": {0: S(327.69, 85.581)}, "childText": every(S(1120.28, 85.581))},
         "rootText 327.69% / 85.581%, every childText 1120.28% / 85.581% (the survey's)"),
        ({"childText": {1: S(None, 150)}}, "Node Three custScaleY 150%")]))]
    jobs.append(("h2-move", items([
        ({"rootText": {0: X(30)}}, "rootText custLinFactNeighborX 30%"),
        ({"rootText": {0: X(-23.83)}}, "rootText custLinFactNeighborX -23.83%"),
        ({"rootText": {0: Y(30)}}, "rootText custLinFactNeighborY 30%"),
        ({"childText": {0: X(30)}}, "Node Two custLinFactNeighborX 30%"),
        ({"childText": {0: X(-30)}}, "Node Two custLinFactNeighborX -30%"),
        ({"childText": {0: Y(30)}}, "Node Two custLinFactNeighborY 30%"),
        ({"childText": every(X(-29.79))}, "every childText custLinFactNeighborX -29.79%"),
        ({"rootText": {0: X(-23.83) + " " + Y(-1.71)}, "childText": every(X(-29.79) + " " + Y(-1.71))},
         "rootText NeighborX -23.83%, every childText NeighborX -29.79%, all NeighborY -1.71% (the survey's)"),
        ({"childText": {0: S(150) + " " + X(50)}}, "Node Two custScaleX 150% and NeighborX 50%")])))

    def frame(d, w, h):
        return p4.sized(d, round(w * EMU_PT), round(h * EMU_PT))

    def shaped(spec, title, w=650, h=400):
        return (frame(hl, w, h), f"Hierarchy List, {title}, {w:g} x {h:g} pt, no cache", dict(nc, data=tree(hl, spec)))

    kids = lambda r, n: [(f"Child {r}.{i}", []) for i in range(1, n + 1)]  # noqa: E731
    jobs.append(("h3-shape", [
        shaped([("Root 1", kids(1, 2)), ("Root 2", kids(2, 2))], "two roots of two children"),
        shaped([("Root 1", kids(1, 1))], "one root of one child"),
        shaped([("Root 1", kids(1, 6))], "one root of six children"),
        shaped([("Root 1", kids(1, 1)), ("Root 2", kids(2, 2)), ("Root 3", kids(3, 3))], "three roots of 1, 2, 3"),
        (frame(hl, 900, 300), "Hierarchy List, the gallery's data, 900 x 300 pt, no cache", nc),
        (frame(hl, 400, 650), "Hierarchy List, the gallery's data, 400 x 650 pt, no cache", nc)]))
    n = fp_build(out, control, "cr082-hlist", jobs)
    print(f"staged cr082-hlist ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
