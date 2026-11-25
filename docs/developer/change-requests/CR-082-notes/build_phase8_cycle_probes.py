#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 8, the connectors in a cycle (phase8-findings.md section 10): one Word round, cr082-cyc, every diagram
with no cache, so that Word lays each out at open and caches it. The gallery (PowerPoint's caches) has every cycle at
three nodes; what the step read from it is ported, and this round asks what it couldn't read there.

    python3 -I build_phase8_cycle_probes.py <gallery>/docx <control.docx> <staging-dir>

- cy1-textcount   Text Cycle (cycle1) with 2, 4, 5, 6 and 8 one-word nodes, 650 x 400: the ring's radius with a
                  spacer between the nodes at other counts (10.1's slide rule is measured at three; Word's Block Cycle
                  of twelve, s82-20533ce8a4-01, sits 5 % inside it), and the circular arrows' angles at each count.
- cy2-blockcount  Block Cycle (cycle5) with 2, 4, 5, 6, 8 and 12 nodes: the same for a 1 x 0.65 node and a 0.24
                  spacer, and the 1D arcs' pads (0.2 of the chord along the ring) at other counts.
- cy3-textframes  Text Cycle, three nodes, at 400 x 400, 650 x 650, 1000 x 400 and 650 x 200: what bounds the fit
                  (the circular arrow's box or the dummy's edge, a shade apart at 650 x 400), and a width-bound ring.
- cy4-continuous  Continuous Cycle (cycle3) with 2, 4, 5, 6 and 7 nodes: the literal sibSp (15 mm over the node's
                  stated width, 10.2) at other counts; the diam factor each count branch states (1.26 at four); the
                  negative begPad and the long way round at other spans.
- cy5-nondirect   Nondirectional Cycle (cycle6) with 4 and 6 nodes: the ring and the 0.01 pads at other counts.
- cy6-segmented   Segmented Cycle (cycle8) with 1, 2, 4, 5, 6 and 7 nodes: each count branch's arrows (the dummies
                  move with the wedges); one node's arrowWedge1single, a longCurve whose head is at its start.
- cy7-gear        Gear (gear1) with one node, and with two and three nodes each with a child: the one-gear branch;
                  whether Word caches the gearNsrcNode/gearNdstNode sites, which present the node (the engine draws
                  them, 2.8 pt squares Word's gallery cache has not).
- cy8-rev         Text Cycle, Block Cycle, Continuous Cycle, Segmented Cycle and Gear, the gallery's three nodes with
                  dir rev: a negative diam's arcs (counter-clockwise, leftCircularArrow; 10.3 reads the sense from
                  Gear's connector2 and Continuous Cycle's long way only), the ring's positions reversed.
- cy9-multi       Multidirectional Cycle (cycle7) with 2, 3, 4 and 5 nodes: the 2D straight arrows between ring items
                  (begPts auto, radial under three), which the engine draws 70 pt too long.
- cy10-hprocess   Alternating Flow (hProcess4) with 2, 3 and 4 nodes, each with a child: the lin's composites (the
                  engine's 8 pt wider than Word's) and the curved connectors of diam 1.15 x connDist either way.
- u-gallery       Text Cycle hier5, Block Cycle, Nondirectional Cycle, Continuous Cycle flat3, Segmented Cycle, Gear
                  flat3 and hier5 as the gallery has them: PowerPoint's caches taken as Word's (the step's rules).
The gallery's files and Word's saves stay on the share (phase 0 section 2); only this script is committed."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import fp_build  # noqa: E402
from build_phase8_fit_probes import leaf, tree  # noqa: E402

EMU_PT = 12700


def reversed_dir(data):
    """The data with dir rev stated on the diagram's own point (presLayoutVars), as Word writes a reversed diagram."""
    m = re.search(r'(<dgm:pt modelId="[^"]+" type="doc"><dgm:prSet[^>]*?)(/>|></dgm:prSet>)', data)
    assert m and "presLayoutVars" not in m.group(0), "doc point"
    return data[:m.start()] + m.group(1) + '><dgm:presLayoutVars><dgm:dir val="rev"/></dgm:presLayoutVars></dgm:prSet>' + data[m.end():]


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    nc = {"cache": False}
    text, block, nond = read("text-cycle--flat3"), read("block-cycle--hier5"), read("nondirectional-cycle--hier5")
    cont, seg, gear = read("continuous-cycle--flat3"), read("segmented-cycle--hier5"), read("gear--flat3")
    multi, flow = read("multidirectional-cycle--hier5"), read("alternating-flow--hier5")
    for d in (text, block, nond, cont, seg, gear, multi, flow):
        assert (d["cx"], d["cy"]) == (650 * EMU_PT, 400 * EMU_PT), (d["name"], d["cx"], d["cy"])

    def flat(d, title, n, w=650, h=400, rev=False):
        data = p4.generated(d, n)
        if rev:
            data = reversed_dir(data)
        return (p4.sized(d, round(w * EMU_PT), round(h * EMU_PT)), f"{title}, {w:g} x {h:g} pt, no cache", dict(nc, data=data))

    def hier(d, title, spec, rev=False):
        data = tree(d, spec)
        if rev:
            data = reversed_dir(data)
        return (d, f"{title}, 650 x 400 pt, no cache", dict(nc, data=data))

    jobs = [("cy1-textcount", [flat(text, f"Text Cycle, {n} nodes of one word", n) for n in (2, 4, 5, 6, 8)])]
    jobs.append(("cy2-blockcount", [flat(block, f"Block Cycle, {n} nodes of one word", n) for n in (2, 4, 5, 6, 8, 12)]))
    jobs.append(("cy3-textframes", [flat(text, "Text Cycle, 3 nodes of one word", 3, w, h)
                                    for w, h in ((400, 400), (650, 650), (1000, 400), (650, 200))]))
    jobs.append(("cy4-continuous", [flat(cont, f"Continuous Cycle, {n} nodes of one word", n) for n in (2, 4, 5, 6, 7)]))
    jobs.append(("cy5-nondirect", [flat(nond, f"Nondirectional Cycle, {n} nodes of one word", n) for n in (4, 6)]))
    jobs.append(("cy6-segmented", [flat(seg, f"Segmented Cycle, {n} nodes of one word", n) for n in (1, 2, 4, 5, 6, 7)]))
    jobs.append(("cy7-gear", [flat(gear, "Gear, one node of one word", 1),
                              hier(gear, "Gear, 2 nodes each with a child", [("Node 1", [leaf("Detail 1")]), ("Node 2", [leaf("Detail 2")])]),
                              hier(gear, "Gear, 3 nodes each with a child",
                                   [("Node 1", [leaf("Detail 1")]), ("Node 2", [leaf("Detail 2")]), ("Node 3", [leaf("Detail 3")])])]))
    jobs.append(("cy8-rev", [flat(d, f"{name}, 3 nodes of one word, dir rev", 3, rev=True)
                             for d, name in ((text, "Text Cycle"), (block, "Block Cycle"), (cont, "Continuous Cycle"),
                                             (seg, "Segmented Cycle"), (gear, "Gear"))]))
    jobs.append(("cy9-multi", [flat(multi, f"Multidirectional Cycle, {n} nodes of one word", n) for n in (2, 3, 4, 5)]))
    jobs.append(("cy10-hprocess", [hier(flow, f"Alternating Flow, {n} nodes each with a child",
                                        [(f"Node {i}", [leaf(f"Detail {i}")]) for i in range(1, n + 1)]) for n in (2, 3, 4)]))
    u = ["text-cycle--hier5", "block-cycle--hier5", "nondirectional-cycle--hier5", "continuous-cycle--flat3",
         "segmented-cycle--hier5", "gear--flat3", "gear--hier5"]
    jobs.append(("u-gallery", [(read(n), f"{n} as the gallery has it, no cache", nc) for n in u]))

    n = fp_build(out, control, "cr082-cyc", jobs)
    print(f"staged cr082-cyc ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
