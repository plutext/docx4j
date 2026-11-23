#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 5's Word round, cr082-phase5 (run on Jason's standing word for CR-082 rounds; he cleared 24 Nov of
golden cuts): the gate of phase 5 (Word opens each file silently, and the cache in Word's re-save matches docx4j's).

The files are made by docx4j itself, by the probe builder in docx4j-chart-render's tests:

    mvn -o test -pl docx4j-chart-render -Dtest=SmartArtCacheProbes \\
        -Dsmartart.phase5.gallery=<the gallery's docx folder> \\
        -Dsmartart.phase5.glox=docx4j-samples-glox4j/sample-docs -Dsmartart.phase5.out=<folder>

- p5-<layout>-bare  for each of the 75 layouts on the allow-list, the gallery's diagram made as docx4j makes
                    SmartArt: no presentation points, presentation connections or transitions, no cache. Word's
                    save is its own presentation model and cache for docx4j's data.
- p5-<layout>-own   the same, given its presentation model and cache by docx4j (DiagramCache.write). Word's save
                    shows whether ours changes Word's layout (it should equal the bare one's) and is the oracle for
                    our cache.
- p5-glox-<name>-own AddGloxToDocx's route (the two CC-BY glox layouts, their sample data given text), with cache.

This script stages them: one job a file, with the usual two control jobs.

    python3 -I stage_phase5_probes.py <builder's folder> <control.docx> <staging-dir> [<set> [own]]

The confirmation round cr082-phase5b (set cr082-phase5b, own files only) followed the fix of the layout parts' empty
attributes (findings section 5).

The gallery's files stay on the share (phase 0 section 2); only the builder and this script are committed."""
import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from build_lnspc import stage  # noqa: E402

def main():
    built, control, out = sys.argv[1:4]
    SET = sys.argv[4] if len(sys.argv) > 4 else "cr082-phase5"
    own_only = len(sys.argv) > 5 and sys.argv[5] == "own"
    names = sorted(f[:-5] for f in os.listdir(built) if f.endswith(".docx")
                   and (f.endswith("-own.docx") or (f.endswith("-bare.docx") and not own_only)))
    # each layout's bare file, then its own
    names.sort(key=lambda s: (s.rsplit("-", 1)[0], s.endswith("-own")))
    root = os.path.join(out, SET)
    os.makedirs(root)
    # a later set's jobs named apart from the first's (results are kept by job name): p5- becomes p5b-, and so on
    prefix = "p5" + SET[len("cr082-phase5"):] + "-"
    jobs = []
    for name in names:
        stem = prefix + name[len("p5-"):]
        jobs.append(stem)
        f = os.path.join(root, stem)
        os.makedirs(f)
        shutil.copyfile(os.path.join(built, name + ".docx"), os.path.join(f, stem + ".docx"))
        with open(os.path.join(f, "job.json"), "w") as fh:
            json.dump({"verb": "save", "input": stem + ".docx", "timeoutSeconds": 300, "formats": ["docx", "pdf"]}, fh)
    stage(out, SET, jobs)
    ctl = []
    for k in ("a", "b"):
        s = f"{SET}-mu-control-{k}"
        c = os.path.join(out, SET + "-control", s)
        os.makedirs(c)
        shutil.copyfile(control, os.path.join(c, "mu-00-control.docx"))
        with open(os.path.join(c, "job.json"), "w") as fh:
            json.dump({"verb": "save", "input": "mu-00-control.docx", "formats": ["docx", "pdf"], "timeoutSeconds": 120}, fh)
        ctl.append(s)
    stage(out, SET + "-control", ctl)
    print(f"staged {SET} ({len(jobs)} jobs), with its control")


if __name__ == "__main__":
    main()
