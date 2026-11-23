#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, Organization Chart's two cases left unmeasured by round cr082-orgchart (findings section 13.25;
Jason 2026-11-23: "check against Word: Right Hanging, when a report's own reports stick out to the left. A group of
three or more assistants where the second one has the deeper subtree", on his standing word for CR-082 rounds): one
Word round, cr082-orgchart2, every diagram with no cache, so that Word lays each out at open and caches it.

    python3 -I build_phase4_orgchart2_probes.py <gallery>/docx <o3-shape.word.docx> <control.docx> <staging-dir>

<o3-shape.word.docx> is Word's save of round cr082-orgchart's o3-shape job, whose first diagram (four levels: Root
over Level 2 and Level 2b, Level 2 over Level 3 and Level 3b, Level 3 over Level 4) carries Word's presentation
points, so that a node's layout (hierBranch) can be edited in place as in the gallery's files.

- q1-assist   generated trees, three or more assistants (type asst), most beside reports of the manager's, one or two
              of the assistants with reports of their own: the second with two, a report under a report, three (four assistants); the first
              with one and the second three; the first with two (the control: rows and columns agree); the second
              with two and no other report; five assistants, the second with two and the fourth one; four
              assistants, the second with two and the third one, beside three reports.
- q2-hang     Right Hanging over a report whose own reports stick out to its left, and the mirrors: four levels
              unedited (the base's control); its Root Right Hanging; and Level 2 Left Hanging, Both, Right Hanging
              under it; its Root Left Hanging; the gallery's hier8 with Branch A Root Right Hanging (its one report's
              five reports, Standard, overhang both sides), Left Hanging, and Right Hanging over Branch A Child at
              Left Hanging and at Both; hier5's Node One Right Hanging over Node Two Left Hanging, and over Node Two
              and Node Three Left Hanging.
The gallery's files and Word's saves stay on the share (phase 0 section 2); only this script is committed."""
import os
import re
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_orgchart_probes import branch, typed_tree  # noqa: E402
from build_phase4_step3_probes import fp_build  # noqa: E402

EMU_PT = 12700


def read_nth(path, k):
    """The k-th diagram (1-based, document order) of a docx Word saved: its parts' text, extent, theme."""
    with zipfile.ZipFile(path) as z:
        doc = z.read("word/document.xml").decode("utf-8")
        rels = dict(re.findall(r'<Relationship Id="([^"]+)" Type="[^"]+" Target="([^"]+)"',
                               z.read("word/_rels/document.xml.rels").decode("utf-8")))
        inl = re.findall(r'<wp:extent cx="(\d+)" cy="(\d+)"/>(?:(?!</wp:inline>).)*?<dgm:relIds [^>]*r:dm="([^"]+)" '
                         r'r:lo="([^"]+)" r:qs="([^"]+)" r:cs="([^"]+)"', doc, re.S)
        cx, cy, dm, lo, qs, cs = inl[k - 1]
        targets = {"data": rels[dm], "layout": rels[lo], "quickStyle": rels[qs], "colors": rels[cs]}
        parts = {kind: z.read("word/" + t).decode("utf-8") for kind, t in targets.items()}
        dm_n = re.search(r"data(\d+)\.xml$", rels[dm]).group(1)
        parts["drawing"] = z.read(f"word/diagrams/drawing{dm_n}.xml").decode("utf-8")
        return {"name": f"{os.path.splitext(os.path.basename(path))[0]}-{k}", "cx": int(cx), "cy": int(cy),
                "parts": parts, "theme": z.read("word/theme/theme1.xml")}


def main():
    gallery, o3, control, out = sys.argv[1:5]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    nc = {"cache": False}
    h5, h8 = read("organization-chart--hier5"), read("organization-chart--hier8")
    four = read_nth(o3, 1)
    assert "<a:t>Level 3b</a:t>" in four["parts"]["data"] and four["cx"] == 650 * EMU_PT, four["cx"]

    A = lambda label, kids=(): (label, list(kids), "asst")  # noqa: E731
    N = lambda label, kids=(): (label, list(kids))  # noqa: E731
    reps = lambda p, n: [N(f"{p} {i}") for i in range(1, n + 1)]  # noqa: E731

    def gen(spec, title, w=650, h=400):
        return (p4.sized(h5, round(w * EMU_PT), round(h * EMU_PT)), f"Organization Chart, {title}, {w:g} x {h:g} pt, no cache",
                dict(nc, data=typed_tree(h5, spec)))

    jobs = [("q1-assist", [
        gen([N("Manager", [A("Assistant 1"), A("Assistant 2", reps("Aide", 2)), A("Assistant 3")] + reps("Report", 2))],
            "three assistants, the second with two reports, two reports"),
        gen([N("Manager", [A("Assistant 1"), A("Assistant 2", [N("Aide", reps("Clerk", 1))]), A("Assistant 3")]
               + reps("Report", 2))], "three assistants, the second's report with a report, two reports"),
        gen([N("Manager", [A("Assistant 1"), A("Assistant 2", reps("Aide", 3)), A("Assistant 3"), A("Assistant 4")]
               + reps("Report", 2))], "four assistants, the second with three reports, two reports"),
        gen([N("Manager", [A("Assistant 1", reps("Aide 1", 1)), A("Assistant 2", reps("Aide 2", 3)), A("Assistant 3")]
               + reps("Report", 2))], "three assistants, the first with one report and the second three, two reports"),
        gen([N("Manager", [A("Assistant 1", reps("Aide", 2)), A("Assistant 2"), A("Assistant 3")] + reps("Report", 2))],
            "three assistants, the first with two reports, two reports"),
        gen([N("Manager", [A("Assistant 1"), A("Assistant 2", reps("Aide", 2)), A("Assistant 3")])],
            "three assistants, the second with two reports, no other report"),
        gen([N("Manager", [A("Assistant 1"), A("Assistant 2", reps("Aide 2", 2)), A("Assistant 3"),
                           A("Assistant 4", reps("Aide 4", 1)), A("Assistant 5")] + reps("Report", 2))],
            "five assistants, the second with two reports and the fourth one, two reports"),
        gen([N("Manager", [A("Assistant 1"), A("Assistant 2", reps("Aide 2", 2)), A("Assistant 3", reps("Aide 3", 1)),
                           A("Assistant 4")] + reps("Report", 3))],
            "four assistants, the second with two reports and the third one, three reports")])]

    names = {"std": "Standard", "hang": "Both", "l": "Left Hanging", "r": "Right Hanging"}

    def edited(d, base, edits):
        data = d["parts"]["data"]
        for label, val in edits:
            data = branch(d, data, label, val)
        title = ", ".join(f"{label} {names[val]} (hierBranch {val})" for label, val in edits) or "no edit"
        return (d, f"Organization Chart, {base}, {title}, no cache", dict(nc, data=data) if edits else nc)

    jobs.append(("q2-hang", [
        edited(four, "four levels", []),
        edited(four, "four levels", [("Root", "r")]),
        edited(four, "four levels", [("Root", "r"), ("Level 2", "l")]),
        edited(four, "four levels", [("Root", "r"), ("Level 2", "hang")]),
        edited(four, "four levels", [("Root", "r"), ("Level 2", "r")]),
        edited(four, "four levels", [("Root", "l")]),
        edited(h8, "hier8", [("Branch A Root", "r")]),
        edited(h8, "hier8", [("Branch A Root", "l")]),
        edited(h8, "hier8", [("Branch A Root", "r"), ("Branch A Child", "l")]),
        edited(h8, "hier8", [("Branch A Root", "r"), ("Branch A Child", "hang")]),
        edited(h5, "hier5", [("Node One", "r"), ("Node Two has a longer label", "l")]),
        edited(h5, "hier5", [("Node One", "r"), ("Node Two has a longer label", "l"), ("Node Three", "l")])]))
    n = fp_build(out, control, "cr082-orgchart2", jobs)
    print(f"staged cr082-orgchart2 ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
