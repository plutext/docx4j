#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""Which kerning Word gives text outside SmartArt (Jason 2026-11-24: "determine whether a similar kern fix would also
help Charts and WordArt by measuring there"), one Word round, cr082-kernsrc, on his standing word for CR-082 rounds.

Word kerns SmartArt text by the font's legacy kern table, not GPOS (phase 5 findings section 8). Aptos separates the
two: "ss" is -33 units in GPOS and absent from the table, "Sp" +8 and absent, "AV" -77 in both (kerning on at all).
Each probe sets "Assistant Spoke AVATAR" in Aptos 36 pt (Word's Aptos, from its cloud fonts); Word's PDF puts each
glyph where its kerning does, and read_kern_source_round.py reads the gaps.

    python3 -I build_kern_source_probes.py <gallery>/docx <control.docx> <staging-dir>

- ks1-text     one page each (CR-083's builder): body text with w:kern (kerned from 1 pt); body text without w:kern;
               a plain text box, its runs with w:kern; flat WordArt (a:prstTxWarp textNoShape); warped WordArt
               (textWave1); flat WordArt whose runs have no w:kern (Word kerns WordArt whatever w:kern says, CR-083)
- ks2-chart    docx4j's own clustered-column test chart, its title the text, kern="1200"
- ks3-chart0   the same, kern="0" (whether a chart honours kern at all)
- ks4-smartart a one-node Organization Chart holding the text (the control: the table, measured)
The gallery's files stay on the share (phase 0 section 2)."""
import importlib.util
import json
import os
import re
import shutil
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import build_phase4_probes as p4  # noqa: E402
import build_probes as bp  # noqa: E402
from build_lnspc import stage  # noqa: E402
from build_phase4_orgchart_probes import typed_tree  # noqa: E402

_spec = importlib.util.spec_from_file_location('wordart', os.path.join(HERE, '..', 'CR-083-notes', 'build_wordart.py'))
wa = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(wa)

SET = "cr082-kernsrc"
TEXT = "Assistant Spoke AVATAR"
KERN = '<w:kern w:val="2"/>'
CHART = os.path.join(wa.fx.REPO, 'docx4j-core-tests', 'src', 'test', 'resources', 'charts', 'clustered-column.docx')


class TextBox(wa.Art):
    """A plain wps text box: no a:prstTxWarp"""

    def body_pr(self):
        return re.sub(r'<a:prstTxWarp\b.*?</a:prstTxWarp>', '', super().body_pr())


def text_probes():
    run = lambda kern=True: [[wa.Run(TEXT, fx=KERN if kern else '')]]  # noqa: E731
    wide = (432 * wa.EMU, 144 * wa.EMU)
    return [('ks1-01', wa.Body('body text, w:kern 1 pt', KERN, text=TEXT, small=False)),
            ('ks1-02', wa.Body('body text, no w:kern', '', text=TEXT, small=False)),
            ('ks1-03', TextBox('text box, runs w:kern', run(), size=wide)),
            ('ks1-04', wa.Art('WordArt flat (textNoShape), runs w:kern', run(), size=wide)),
            ('ks1-05', wa.Art('WordArt textWave1, runs w:kern', run(), warp='textWave1', size=wide)),
            ('ks1-06', wa.Art('WordArt flat (textNoShape), runs without w:kern', run(False), size=wide))]


def chart(path, kern):
    rich = ('<c:title><c:tx><c:rich><a:bodyPr rot="0" spcFirstLastPara="1" vertOverflow="ellipsis" vert="horz" wrap="square" '
            'anchor="ctr" anchorCtr="1"/><a:lstStyle/><a:p><a:pPr><a:defRPr sz="3600" b="0" i="0" kern="%d" spc="0">'
            '<a:solidFill><a:srgbClr val="000000"/></a:solidFill><a:latin typeface="Aptos"/></a:defRPr></a:pPr>'
            '<a:r><a:rPr lang="en-US" sz="3600" b="0" kern="%d"><a:solidFill><a:srgbClr val="000000"/></a:solidFill>'
            '<a:latin typeface="Aptos"/></a:rPr><a:t>%s</a:t></a:r></a:p></c:rich></c:tx><c:overlay val="0"/>'
            '<c:spPr><a:noFill/><a:ln><a:noFill/></a:ln><a:effectLst/></c:spPr></c:title>') % (kern, kern, TEXT)
    with zipfile.ZipFile(CHART) as zi, zipfile.ZipFile(path, 'w', zipfile.ZIP_DEFLATED) as zo:
        for i in zi.infolist():
            b = zi.read(i.filename)
            if i.filename == 'word/charts/chart1.xml':
                t, n = re.subn(r'<c:title>.*?</c:title>', rich, b.decode('utf-8'), count=1, flags=re.S)
                assert n == 1
                b = t.encode('utf-8')
            zo.writestr(i, b)


def job(folder, stem):
    with open(os.path.join(folder, 'job.json'), 'w') as fh:
        json.dump({"verb": "save", "input": stem + ".docx", "timeoutSeconds": 300, "formats": ["docx", "pdf"]}, fh)


def main():
    gallery, control, out = sys.argv[1:4]
    root = os.path.join(out, SET)
    stems = ['ks1-text', 'ks2-chart', 'ks3-chart0', 'ks4-smartart']
    for s in stems:
        os.makedirs(os.path.join(root, s))
    wa.package(os.path.join(root, 'ks1-text', 'ks1-text.docx'), text_probes(), 15)
    chart(os.path.join(root, 'ks2-chart', 'ks2-chart.docx'), 1200)
    chart(os.path.join(root, 'ks3-chart0', 'ks3-chart0.docx'), 0)
    h5 = bp.read_diagram(os.path.join(gallery, 'organization-chart--hier5.docx'))
    d = p4.sized(h5, 480 * 12700, 400 * 12700)
    bp.diagrams_doc(os.path.join(root, 'ks4-smartart', 'ks4-smartart.docx'), 'ks4',
                    [(d, 'Organization Chart, one node "%s", no cache' % TEXT, {"cache": False, "data": typed_tree(h5, [(TEXT, [])])})])
    for s in stems:
        job(os.path.join(root, s), s)
    stage(out, SET, stems)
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
    print(f"staged {SET} ({len(stems)} jobs), with its control")


if __name__ == "__main__":
    main()
