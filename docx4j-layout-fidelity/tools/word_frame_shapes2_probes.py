# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round frshapes2: what CR-099 phase 6 left unmeasured after the round frshapes (Jason, 2026-12-14: "measure those
Unmeasured: space-before on the frame's paragraph (no probe has one), w:hSpace/w:vSpace, notBeside, and fs06's shape in
a header."). Each probe is frshapes' fs06 (a wrap-around text frame, right, anchored to the text, beside a paragraph
long enough for two lines) or its short form (fs-style "next paragraph."), with one thing changed:

  fb01  the frame's paragraph w:before 240 (12 pt), long next     fn01  w:wrap notBeside, long next
  fb02  the frame's paragraph w:before 240, short next            fn02  no w:wrap at all, long next
  fh01  w:hSpace 360 (18 pt), long next                           hs03  fs06's shape in a header
  fv01  w:vSpace 360, long next                                   hs04  hs03 with w:hSpace 360
  fv02  w:vSpace 360, short next

Unless a probe states otherwise the frame is <w:framePr w:wrap="around" w:vAnchor="text" w:hAnchor="margin"
w:xAlign="right"/> (t2f03). Normal is Word 365's (Aptos 12, after 8, line 1.16). A4, margins 72, footer and header 35.4.

usage: word_frame_shapes2_probes.py <staging dir>  (writes <staging>/frshapes2/<file>/, .sha256, order, frshapes2.tsv)
       read the PDFs with word_tier2_probes.py --read <pdf dir> [names] (it reads every line on page 1)"""
import hashlib, json, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
from word_tier2_probes import para, t
from word_frame_shapes_probes import frame, add_header, BODY, LONG

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'frshapes2'
BEFORE = '<w:spacing w:before="240"/>'
LONG_H = LONG.replace('Footer:', 'Header:', 1)


def story(label, fp, after, frame_ppr=''):
    return para(t(f'{label}: framed text.'), fp + frame_ppr) + para(t(after if after.startswith(label) else f'{label}: {after}'))


SHORT = 'next paragraph.'

# (file, footer xml or None, header xml or None, note)
FILES = [
    ('fb01-before-long', story('Footer', frame(), LONG, BEFORE), None, "the frame's paragraph w:before 240, long next"),
    ('fb02-before-short', story('Footer', frame(), SHORT, BEFORE), None, "the frame's paragraph w:before 240, short next"),
    ('fh01-hspace-long', story('Footer', frame(hSpace='360'), LONG), None, 'w:hSpace 360, long next'),
    ('fv01-vspace-long', story('Footer', frame(vSpace='360'), LONG), None, 'w:vSpace 360, long next'),
    ('fv02-vspace-short', story('Footer', frame(vSpace='360'), SHORT), None, 'w:vSpace 360, short next'),
    ('fn01-notbeside-long', story('Footer', frame(wrap='notBeside'), LONG), None, 'w:wrap notBeside, long next'),
    ('fn02-nowrap-long', story('Footer', frame(wrap=None), LONG), None, 'no w:wrap, long next'),
    ('hs03-header-long', None, story('Header', frame(), LONG_H), "in a header: fs06's shape"),
    ('hs04-header-hspace-long', None, story('Header', frame(hSpace='360'), LONG_H), 'in a header: hs03 with w:hSpace 360'),
]


def build(staging):
    if os.path.exists(os.path.join(staging, SET)):
        sys.exit(f'{SET} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    for name, footer, header, note in FILES:
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        T.package(f, pid, note, BODY, '', False, False, footer)
        if header is not None:
            add_header(f, header)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': 300, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SET}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{SET}\t{name}\t{note}\n')
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order)
    open(os.path.join(HERE, SET + '.tsv'), 'w', newline='').writelines(manifest)
    print(SET, len(order), 'files')


if __name__ == '__main__':
    build(sys.argv[1])
