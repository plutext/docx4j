#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 2: the Word round cr082-lnspc (Jason 2026-11-18: "do the Word sweep of line spacings from 10% to
100%"). Where does Word put a SmartArt text's baselines at a line spacing well under 100%? Phase 2's rule (a line's
height its lnSpc share of the font's ascent and descent, its baseline its height less its descent) holds at 90% and
100%, and Bubble Picture List's 15% (g10-04) sat 5.5pt below it (phase 2 findings §2).

Word lays every diagram out again at open (phase 0 §3.1), so the spacing goes where a user's goes, into the data: each
node's paragraphs in the data part get a:pPr/a:lnSpc/a:spcPct, and the diagram has no cache, so Word lays it out with
that spacing and saves its cache, which docx4j then draws.

    python3 -I build_lnspc.py <gallery>/docx <control.docx> <staging-dir>

sa60-lnspc: Basic Block List (flat3), one diagram a page, at lnSpc 10, 15, 20, 30, 40, 50, 60, 70, 80, 90 and 100%;
its first node two paragraphs ("Alpha" and "Alpha's second paragraph"), its second a label that wraps, its third one
word. The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import hashlib
import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402

SPACINGS = [10, 15, 20, 30, 40, 50, 60, 70, 80, 90, 100]


def spaced(d, pct):
    """The data part with every node paragraph at lnSpc pct%; the first node given a second paragraph"""
    data = d["parts"]["data"]
    first = '<a:p><a:r><a:rPr lang="en-US"/><a:t>Alpha</a:t></a:r></a:p>'
    assert data.count(first) == 1
    data = data.replace(first, first + '<a:p><a:r><a:rPr lang="en-US"/><a:t>Alpha&#8217;s second paragraph</a:t></a:r></a:p>')
    ppr = f'<a:pPr><a:lnSpc><a:spcPct val="{pct * 1000}"/></a:lnSpc></a:pPr>'
    run = '<a:p><a:r><a:rPr lang="en-US"/><a:t>'
    assert data.count(run) == 4, data.count(run)
    data = data.replace(run, '<a:p>' + ppr + run[len('<a:p>'):])
    return data


def stage(folder_root, set_name, stems):
    """The set's order, meta and hashes beside it, as the bridge's staging wants them"""
    with open(os.path.join(folder_root, set_name + ".order.txt"), "w") as fh:
        fh.write("\n".join(stems) + "\n")
    with open(os.path.join(folder_root, set_name + ".meta.txt"), "w") as fh:
        fh.write("for: docx4j\n")
    lines = []
    for dirpath, _, files in sorted(os.walk(os.path.join(folder_root, set_name))):
        for f in sorted(files):
            p = os.path.join(dirpath, f)
            with open(p, "rb") as fh:
                lines.append(hashlib.sha256(fh.read()).hexdigest() + "  " + os.path.relpath(p, folder_root))
    with open(os.path.join(folder_root, set_name + ".sha256"), "w") as fh:
        fh.write("\n".join(lines) + "\n")


def main():
    gallery, control, out = sys.argv[1:4]
    base = bp.read_diagram(os.path.join(gallery, "basic-block-list--flat3.docx"))
    stem = "sa60-lnspc"
    f = os.path.join(out, "cr082-lnspc", stem)
    os.makedirs(f)
    bp.diagrams_doc(os.path.join(f, stem + ".docx"), stem,
                    [(base, f"node paragraphs at lnSpc {pct}%, no cache", {"cache": False, "data": spaced(base, pct)}) for pct in SPACINGS])
    bp.job(f, stem)
    stage(out, "cr082-lnspc", [stem])

    stems = []
    for k in ("a", "b"):
        s = f"cr082l-mu-control-{k}"
        c = os.path.join(out, "cr082-lnspc-control", s)
        os.makedirs(c)
        shutil.copyfile(control, os.path.join(c, "mu-00-control.docx"))
        with open(os.path.join(c, "job.json"), "w") as fh:
            json.dump({"verb": "save", "input": "mu-00-control.docx", "formats": ["docx", "pdf"], "timeoutSeconds": 120}, fh)
        stems.append(s)
    stage(out, "cr082-lnspc-control", stems)
    print("staged cr082-lnspc (sa60-lnspc, %d diagrams) and its control" % len(SPACINGS))


if __name__ == "__main__":
    main()
