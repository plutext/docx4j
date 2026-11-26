#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-090 phase 1, the follow-up round (CR-090-notes/phase1-findings.md section 6, U1 and U2): one Word round,
cr090-radial2, every diagram with no cache. Round cr090-radial found that Basic Radial's 127/128 step is made by its
connectors' text node (connTx) alone; this round takes that node's parts out one at a time, by variant layout
definitions under uniqueIds of ours, over the eleven frames whose stock outcomes are known (4 spokes, 650 x 380 to 390
pt in 1 pt steps: kept at 380, 381, 385, 387, 388 and 389, shrunk to 127/128 at 382, 383, 384, 386 and 390).
Purpose-built content, nothing hand-edited. The helpers are build_cr090_radial_probes.py's and CR-082's builders'.

    python3 -I build_cr090_radial2_probes.py <gallery>/docx <control.docx> <staging-dir>

Each job's first diagram is the stock layout at 650 x 385; then the variant at the eleven frames.
- v01-U1-radial1-norules   connTx with its three rules removed (w to 0.8 of userA, h to 1, primFontSz to 5;
  urn:docx4j.org/cr090/radial1-norules). Tells apart: the step as the outcome of the label's own rule walk.
- v02-U1-radial1-nofontrule   only its primFontSz rule removed (radial1-nofontrule). Tells apart: the font's fall to 5
  pt from the box's growth.
- v03-U1-radial1-nosizerules   only its w and h rules removed (radial1-nosizerules). The other half of v02.
- v04-U1-radial1-nosize   its w and h at 0 of userA for 0.05 (radial1-nosize). Tells apart: a label with no box to
  begin with.
- v05-U1-radial1-nomargins   its lMarg and rMarg with no value for 1 (radial1-nomargins). Tells apart: the margins,
  which alone exceed the 0.05 box.
- v06-U1-radial1-norot   its autoTxRot param removed (radial1-norot). Tells apart: the label's rotation with the spoke.
- v07-U1-radial1-nocyclefont   the cycle's two primFontSz constraints on connTx removed (55 pt, and at most 0.8 of
  the hub's; radial1-nocyclefont). Tells apart: the size the label's walk starts from.
- v08-U1-radial1-text   the stock layout with a word on every parent transition (the label has text to fit). Tells
  apart: an empty label from one with text; whether the step then follows the text's fit.
- v09-U2-radial5   Diverging Radial (stock), three spokes of a sentence each, at 400 to 650 pt wide in 25 pt steps,
  400 high: the spokes' text size ratio between the two rule states walked through the line (above 0.900, at most
  0.909), and the arrows' height at the constraint's state (8/9 of the stated in round cr090-radial: U2b).
Converging Radial's round (U3) is left out: it doesn't fit under 110 diagrams with these.
The gallery's files and Word's saves stay on the share (CR-082 phase 0 section 2); only this script is committed."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), os.pardir, "CR-082-notes"))
import build_probes as bp  # noqa: E402
from build_phase4_step3_probes import fp_build  # noqa: E402
from build_phase8_open_probes import item  # noqa: E402
from build_cr090_radial_probes import SENTENCE, WORDS, hub, variant  # noqa: E402

CONN_TX = r'<dgm:layoutNode name="connTx"[^>]*>.*?</dgm:layoutNode>'
RULES = ('<dgm:rule type="w" val="NaN" fact="0.8" max="NaN"/>', '<dgm:rule type="h" val="NaN" fact="1" max="NaN"/>',
         '<dgm:rule type="primFontSz" val="5" fact="NaN" max="NaN"/>')
CYCLE_FONT = ('<dgm:constr type="primFontSz" for="des" forName="connTx" val="55"/>',
              '<dgm:constr type="primFontSz" for="des" forName="connTx" refType="primFontSz" refFor="ch" refForName="centerShape" '
              'op="lte" fact="0.8"/>')


def in_conn_tx(pairs):
    """A change to the layout: each (old, new) replaced once inside the connTx node."""
    def change(lay):
        m = re.search(CONN_TX, lay, re.S)
        assert m and len(re.findall(CONN_TX, lay, re.S)) == 1
        node = m.group(0)
        for old, new in pairs:
            assert node.count(old) == 1, old
            node = node.replace(old, new)
        return lay[:m.start()] + node + lay[m.end():]
    return change


def dropped(strings):
    def change(lay):
        for s in strings:
            assert lay.count(s) == 1, s
            lay = lay.replace(s, "")
        return lay
    return change


def with_transition_text(data, word):
    """Every parent transition point with a text of one word."""
    text = f'<dgm:t><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang="en-US"/><a:t>{word}</a:t></a:r></a:p></dgm:t>'
    out, n = re.subn(r'(<dgm:pt modelId="[^"]+" type="parTrans" cxnId="[^"]+"><dgm:prSet/><dgm:spPr/>)(</dgm:pt>)', r'\1' + text + r'\2', data)
    assert n >= 4, n
    return out


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda n: bp.read_diagram(os.path.join(gallery, n + ".docx"))  # noqa: E731
    radial, div = read("basic-radial--hier5"), read("diverging-radial--hier5")
    four = hub(radial, WORDS[:4])
    frames = range(380, 391)
    stock = item(radial, "Basic Radial, 4 spokes", four, 650, 385)
    variants = [
        ("v01-U1-radial1-norules", "radial1-norules", "connTx with no rules", in_conn_tx([(r, "") for r in RULES])),
        ("v02-U1-radial1-nofontrule", "radial1-nofontrule", "connTx with no primFontSz rule", in_conn_tx([(RULES[2], "")])),
        ("v03-U1-radial1-nosizerules", "radial1-nosizerules", "connTx with no w or h rule", in_conn_tx([(RULES[0], ""), (RULES[1], "")])),
        ("v04-U1-radial1-nosize", "radial1-nosize", "connTx's w and h 0 of userA", in_conn_tx([
            ('<dgm:constr type="w" refType="userA" fact="0.05"/>', '<dgm:constr type="w" refType="userA" fact="0"/>'),
            ('<dgm:constr type="h" refType="userA" fact="0.05"/>', '<dgm:constr type="h" refType="userA" fact="0"/>')])),
        ("v05-U1-radial1-nomargins", "radial1-nomargins", "connTx's lMarg and rMarg with no value", in_conn_tx([
            ('<dgm:constr type="lMarg" val="1"/>', '<dgm:constr type="lMarg"/>'),
            ('<dgm:constr type="rMarg" val="1"/>', '<dgm:constr type="rMarg"/>')])),
        ("v06-U1-radial1-norot", "radial1-norot", "connTx with no autoTxRot", in_conn_tx([
            ('<dgm:alg type="tx"><dgm:param type="autoTxRot" val="grav"/></dgm:alg>', '<dgm:alg type="tx"/>')])),
        ("v07-U1-radial1-nocyclefont", "radial1-nocyclefont", "the cycle's primFontSz constraints on connTx removed", dropped(CYCLE_FONT)),
    ]
    jobs = []
    for job, uid, label, change in variants:
        v = variant(radial, uid, change)
        jobs.append((job, [stock] + [item(v, f"Basic Radial, {label}, 4 spokes", four, 650, h) for h in frames]))
    worded = with_transition_text(four, "to")
    jobs.append(("v08-U1-radial1-text", [stock] + [item(radial, "Basic Radial, a word on every parent transition, 4 spokes", worded, 650, h)
                                                    for h in frames]))
    sentences = hub(div, [SENTENCE] * 3)
    jobs.append(("v09-U2-radial5", [item(div, "Diverging Radial, the gallery's diagram")]
                 + [item(div, "Diverging Radial, 3 spokes of a sentence", sentences, w, 400) for w in range(400, 651, 25)]))
    n = fp_build(out, control, "cr090-radial2", jobs)
    print(f"staged cr090-radial2 ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
