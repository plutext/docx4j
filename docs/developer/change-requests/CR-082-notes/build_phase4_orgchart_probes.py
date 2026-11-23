#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 4, Organization Chart beyond the caches in hand (findings section 13.25; Jason 2026-11-23: "after that
do Organization Chart", "run whatever word probes you need without asking me for permission"): one Word round,
cr082-orgchart, every diagram with no cache, so that Word lays each out at open and caches it. Every Organization
Chart in hand is exact (section 13.24); none uses a layout other than Standard, and two have an assistant with
reports of its own.

    python3 -I build_phase4_orgchart_probes.py <gallery>/docx <control.docx> <staging-dir>

- o1-branch   the gallery's hier5 and hier8 with a node's layout (hierBranch, Word's Layout menu) edited in place:
              hier5's root Standard (std), Both (hang), Left Hanging (l), Right Hanging (r); hier8's five-report
              node hang, l, r, std, and hang with one of its reports l beneath (nested); each file's control.
- o2-assist   generated trees with assistants (type asst): one assistant beside two reports, with none, one and three
              reports of its own; two assistants (the first with two reports) beside three reports; three
              assistants; an assistant whose report has a report; an assistant with reports and no other report;
              two reports each with an assistant.
- o3-shape    no edits: four levels deep; eight reports; hier8 at 900 x 300 and 400 x 650 pt.
The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
import build_phase4_probes as p4  # noqa: E402
from build_phase4_step3_probes import fp_build  # noqa: E402

EMU_PT = 12700


def branch(d, data, label, val):
    """data with the hierRoot presentation point of the node labelled label given hierBranch val."""
    node = re.search(r'<dgm:pt modelId="([^"]+)"(?: type="node")?><dgm:prSet[^>]*>(?:(?!</dgm:pt>).)*?<a:t>'
                     + re.escape(label) + r'</a:t>', data, re.S)
    assert node, (d["name"], label)
    pat = (r'(<dgm:prSet presAssocID="' + re.escape(node.group(1)) + r'" presName="hierRoot\d"[^>]*>'
           r'<dgm:presLayoutVars><dgm:hierBranch val=")init("/>)')
    out, n = re.subn(pat, r'\g<1>' + val + r'\g<2>', data)
    assert n == 1, (d["name"], label, n)
    return out


def typed_tree(d, spec):
    """tree() with point types: spec items are (label, [children...]) or (label, [children...], "asst")."""
    data = d["parts"]["data"]
    doc = re.search(r'<dgm:pt modelId="([^"]+)" type="doc">.*?</dgm:pt>', data, re.S)
    pts, cxns = [doc.group(0)], []

    def add(parent, items):
        for i, item in enumerate(items):
            label, kids = item[0], item[1]
            typ = f' type="{item[2]}"' if len(item) > 2 else ""
            node, par, sib, cxn = p4.guid(), p4.guid(), p4.guid(), p4.guid()
            pts.append(f'<dgm:pt modelId="{node}"{typ}><dgm:prSet phldrT="[Text]"/><dgm:spPr/><dgm:t><a:bodyPr/>'
                       f'<a:lstStyle/><a:p>{p4.run(label)}</a:p></dgm:t></dgm:pt>')
            pts.append(f'<dgm:pt modelId="{par}" type="parTrans" cxnId="{cxn}"><dgm:prSet/><dgm:spPr/></dgm:pt>')
            pts.append(f'<dgm:pt modelId="{sib}" type="sibTrans" cxnId="{cxn}"><dgm:prSet/><dgm:spPr/></dgm:pt>')
            cxns.append(f'<dgm:cxn modelId="{cxn}" srcId="{parent}" destId="{node}" srcOrd="{i}" destOrd="0" '
                        f'parTransId="{par}" sibTransId="{sib}"/>')
            add(node, kids)

    add(doc.group(1), spec)
    head = data[:data.index("<dgm:ptLst>")]
    return (head + "<dgm:ptLst>" + "".join(pts) + "</dgm:ptLst><dgm:cxnLst>" + "".join(cxns)
            + "</dgm:cxnLst><dgm:bg/><dgm:whole/></dgm:dataModel>")


def main():
    gallery, control, out = sys.argv[1:4]
    read = lambda name: bp.read_diagram(os.path.join(gallery, name + ".docx"))  # noqa: E731
    nc = {"cache": False}
    h5, h8 = read("organization-chart--hier5"), read("organization-chart--hier8")
    names = {"std": "Standard", "hang": "Both", "l": "Left Hanging", "r": "Right Hanging"}

    def edited(d, title, edits):
        data = d["parts"]["data"]
        for label, val in edits:
            data = branch(d, data, label, val)
        return (d, f"Organization Chart, {title}, no cache", dict(nc, data=data) if edits else nc)

    one = "Node One"
    mid = "Branch A Child"
    jobs = [("o1-branch",
             [edited(h5, "hier5, no edit", [])]
             + [edited(h5, f"hier5, the root {names[v]} (hierBranch {v})", [(one, v)]) for v in ("std", "hang", "l", "r")]
             + [edited(h8, "hier8, no edit", [])]
             + [edited(h8, f"hier8, {mid} {names[v]} (hierBranch {v})", [(mid, v)]) for v in ("hang", "l", "r", "std")]
             + [edited(h8, f"hier8, {mid} Both, Branch B Grandchild Left Hanging", [(mid, "hang"), ("Branch B Grandchild", "l")])])]

    def gen(spec, title, w=650, h=400):
        return (p4.sized(h5, round(w * EMU_PT), round(h * EMU_PT)), f"Organization Chart, {title}, {w:g} x {h:g} pt, no cache",
                dict(nc, data=typed_tree(h5, spec)))

    A = lambda label, kids=(): (label, list(kids), "asst")  # noqa: E731
    N = lambda label, kids=(): (label, list(kids))  # noqa: E731
    reps = lambda p, n: [N(f"{p} {i}") for i in range(1, n + 1)]  # noqa: E731
    jobs.append(("o2-assist", [
        gen([N("Manager", [A("Assistant")] + reps("Report", 2))], "one assistant, two reports"),
        gen([N("Manager", [A("Assistant", reps("Aide", 1))] + reps("Report", 2))], "an assistant with one report, two reports"),
        gen([N("Manager", [A("Assistant", reps("Aide", 3))] + reps("Report", 2))], "an assistant with three reports, two reports"),
        gen([N("Manager", [A("Assistant 1", reps("Aide", 2)), A("Assistant 2")] + reps("Report", 3))],
            "two assistants (the first with two reports), three reports"),
        gen([N("Manager", [A("Assistant 1"), A("Assistant 2"), A("Assistant 3")] + reps("Report", 2))],
            "three assistants, two reports"),
        gen([N("Manager", [A("Assistant", [N("Aide", reps("Clerk", 1))])] + reps("Report", 2))],
            "an assistant whose report has a report, two reports"),
        gen([N("Manager", [A("Assistant", reps("Aide", 2))])], "an assistant with two reports, no other report"),
        gen([N("Manager", [N("Report 1", [A("Assistant 1")] + reps("Sub 1", 1)), N("Report 2", [A("Assistant 2")])])],
            "two reports each with an assistant")]))
    jobs.append(("o3-shape", [
        gen([N("Root", [N("Level 2", [N("Level 3", [N("Level 4")]), N("Level 3b")]), N("Level 2b")])], "four levels"),
        gen([N("Manager", reps("Report", 8))], "eight reports"),
        (p4.sized(h8, round(900 * EMU_PT), round(300 * EMU_PT)), "Organization Chart, hier8, 900 x 300 pt, no cache", nc),
        (p4.sized(h8, round(400 * EMU_PT), round(650 * EMU_PT)), "Organization Chart, hier8, 400 x 650 pt, no cache", nc)]))
    n = fp_build(out, control, "cr082-orgchart", jobs)
    print(f"staged cr082-orgchart ({len(jobs)} jobs, {n} diagrams), with its control")


if __name__ == "__main__":
    main()
