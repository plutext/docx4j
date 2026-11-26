#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-090 phase 1's open questions (CR-090-notes/phase1-findings.md section 4, U1 to U3): one Word round,
cr090-radial, every diagram with no cache, so that Word lays each out at open and caches it. Purpose-built content
(generated one-word, one-letter and one-sentence nodes, round figures); nothing is hand-edited. The lever is the
variant layout definition (round cr082-open5: Word reads a layout part of ours under a uniqueId of ours): Basic
Radial's layout with one part taken out or changed at a time, over the frames CR-082 phase 4 section 13.15 swept (4
spokes, 650 pt wide, 380 to 390 pt high), whose outcomes under the stock layout are known (the grid size, one step
below it, or 127/128 of it). The helpers are CR-082's builders'.

    python3 -I build_cr090_radial_probes.py <gallery>/docx <control.docx> <staging-dir>

- u01-U1-radial1-control   the stock layout at 650 x 380, 382, 384, 386, 388 and 390 pt: checks this round against
  section 13.15's outcomes.
- u02-U1-radial1-noconn   the layout with its spokes' connectors removed (the parTrans forEach: the line and its text
  node; urn:docx4j.org/cr090/radial1-noconn), 650 x 380 to 390 in 0.5 pt steps. Tells apart: the radius excess and
  the 127/128 step as the connectors' (the radius then 1.3 of the item, every size on one rule) or not.
- u03-U1-radial1-notx   the connector kept, its text node (connTx) removed (radial1-notx), the same 21 frames. Tells
  apart: the line from its label.
- u04-U1-radial1-thin   the connector's h 5 changed to 0.5 (radial1-thin), 380 to 390 in 1 pt steps. Tells apart: an
  excess that scales with the line's own extent.
- u05-U1-radial1-sp   sp at 0.001 of a spoke for 0.3 (radial1-sp0: the spokes touching the hub) and at 0.6
  (radial1-sp6), 380 to 390 in 2 pt steps each. Tells apart: an excess that is a share of sp.
- u06-U2-radial5   Diverging Radial (stock): 3 and 5 spokes, each with one-letter text, with one-word text and with a
  sentence a spoke, at 650 x 400 and 400 x 400. Tells apart: which state of the spokes' six w rules Word stops at
  (the constraint's 1.25 of the hub, the first rule's 1, or further down) against whether the text fits.
- u07-U3-radial4   Converging Radial (stock): 2 to 6 spokes of one word at 650 x 400; 3 and 5 of one letter; 3 of one
  word at 400 x 400 and 900 x 300; 5 at 400 x 400; 3 of one letter at 400 x 400. Tells apart: the radius (Word's
  spokes stand 148.7 pt off the hub where sp states 40) and the arrows' length against the count, the frame and the
  text.
Each job's first diagram is its stock or gallery pair. The gallery's files and Word's saves stay on the share (CR-082
phase 0 section 2); only this script is committed."""
import os
import re
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), os.pardir, "CR-082-notes"))
import build_probes as bp  # noqa: E402
from build_phase4_step3_probes import fp_build, tree  # noqa: E402
from build_phase8_fit_probes import leaf  # noqa: E402
from build_phase8_open_probes import item  # noqa: E402

EMU_PT = 12700
WORDS = ["One", "Two", "Three", "Four", "Five", "Six"]
SENTENCE = "A longer label of several words that will not fit on one line"


def variant(d, uid, change):
    """d's layout under uniqueId urn:docx4j.org/cr090/<uid>, changed by change(layout) (which must change it)."""
    lay = d["parts"]["layout"]
    out, n = re.subn(r'uniqueId="[^"]*"', f'uniqueId="urn:docx4j.org/cr090/{uid}"', lay, count=1)
    assert n == 1
    changed = change(out)
    assert changed != out, uid
    return dict(d, name=d["name"] + " (" + uid + ")", parts=dict(d["parts"], layout=changed))


def without(pattern):
    def change(lay):
        out, n = re.subn(pattern, "", lay, flags=re.S)
        assert n >= 1, pattern
        return out
    return change


def replaced(old, new):
    def change(lay):
        assert old in lay, old
        return lay.replace(old, new)
    return change


def hub(d, labels):
    """A hub and its spokes: the first node with one child a label."""
    return tree(d, [("Hub", [leaf(t) for t in labels])])


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda n: bp.read_diagram(os.path.join(gallery, n + ".docx"))  # noqa: E731
    radial, div, conv = read("basic-radial--hier5"), read("diverging-radial--hier5"), read("converging-radial--hier5")
    lay = radial["parts"]["layout"]
    # the parts taken out or changed, each present once (or, in a choose's branches, alike in each)
    conn = r'<dgm:forEach name="[^"]*" axis="self" ptType="parTrans">.*?</dgm:forEach>'
    conn_tx = r'<dgm:layoutNode name="connTx"[^>]*>.*?</dgm:layoutNode>'
    assert len(re.findall(conn, lay, re.S)) == 1 and len(re.findall(conn_tx, lay, re.S)) == 1
    thick, sp = '<dgm:constr type="h" val="5"/>', '<dgm:constr type="sp" refType="w" refFor="ch" refForName="node" fact="0.3"/>'
    noconn = variant(radial, "radial1-noconn", without(conn))
    notx = variant(radial, "radial1-notx", without(conn_tx))
    thin = variant(radial, "radial1-thin", replaced(thick, thick.replace('val="5"', 'val="0.5"')))
    sp0 = variant(radial, "radial1-sp0", replaced(sp, sp.replace('fact="0.3"', 'fact="0.001"')))
    sp6 = variant(radial, "radial1-sp6", replaced(sp, sp.replace('fact="0.3"', 'fact="0.6"')))
    four = hub(radial, WORDS[:4])
    halves = [380 + i / 2 for i in range(21)]
    stock = item(radial, "Basic Radial, 4 spokes", four, 650, 385)
    jobs = []

    jobs.append(("u01-U1-radial1-control", [item(radial, "Basic Radial, 4 spokes", four, 650, h) for h in (380, 382, 384, 386, 388, 390)]))
    jobs.append(("u02-U1-radial1-noconn", [stock] + [item(noconn, "Basic Radial with no connectors, 4 spokes", four, 650, h) for h in halves]))
    jobs.append(("u03-U1-radial1-notx", [stock] + [item(notx, "Basic Radial, its connectors with no text node, 4 spokes", four, 650, h) for h in halves]))
    jobs.append(("u04-U1-radial1-thin", [stock] + [item(thin, "Basic Radial, its connectors' h 0.5, 4 spokes", four, 650, h) for h in range(380, 391)]))
    jobs.append(("u05-U1-radial1-sp", [stock]
                 + [item(sp0, "Basic Radial, sp 0.001 of a spoke, 4 spokes", four, 650, h) for h in range(380, 391, 2)]
                 + [item(sp6, "Basic Radial, sp 0.6 of a spoke, 4 spokes", four, 650, h) for h in range(380, 391, 2)]))

    # U2
    items = [item(div, "Diverging Radial, the gallery's diagram")]
    for n in (3, 5):
        for label, texts in (("one letter", list("ABCDE")[:n]), ("one word", WORDS[:n]), ("a sentence", [SENTENCE] * n)):
            for w, h in ((650, 400), (400, 400)):
                items.append(item(div, f"Diverging Radial, {n} spokes of {label}", hub(div, texts), w, h))
    jobs.append(("u06-U2-radial5", items))

    # U3
    items = [item(conv, "Converging Radial, the gallery's diagram")]
    for n in (2, 3, 4, 5, 6):
        items.append(item(conv, f"Converging Radial, {n} spokes of one word", hub(conv, WORDS[:n])))
    for n in (3, 5):
        items.append(item(conv, f"Converging Radial, {n} spokes of one letter", hub(conv, list("ABCDE")[:n])))
    for w, h in ((400, 400), (900, 300)):
        items.append(item(conv, "Converging Radial, 3 spokes of one word", hub(conv, WORDS[:3]), w, h))
    items.append(item(conv, "Converging Radial, 5 spokes of one word", hub(conv, WORDS[:5]), 400, 400))
    items.append(item(conv, "Converging Radial, 3 spokes of one letter", hub(conv, list("ABC")), 400, 400))
    jobs.append(("u07-U3-radial4", items))

    n = fp_build(out, control, "cr090-radial", jobs)
    print(f"staged cr090-radial ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
