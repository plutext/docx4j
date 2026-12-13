# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round frshapes: the header and footer frame shapes CR-099's phase 0 (gold-w22) did not cover, so D1 can move
from (b) to (a) or not (Jason, 2026-12-13: "Keep it and run the dropped round for the remaining shapes, then decide on
(a)"). gold-w22 measured Word's page-number frame (anchored to the text, no w:w, a small w:y, a field inside) on the next
paragraph's line; the round tier2's t2f03 added a frame of plain text. Each probe here is a one-page document whose
footer (fs) or header (hs) holds a frame of text and, unless the probe says otherwise, a plain paragraph after it.

  fs01  a stated width (w:w 1440)                     fs07  vAnchor margin, w:y 0
  fs02  a large w:y (360 = 18 pt)                     fs08  vAnchor page, w:y 16000 (800 pt)
  fs03  a negative w:y (-360)                         fs09  a frame of two paragraphs
  fs04  the frame's text 16 pt, the next 12 pt        fs10  the frame alone, no paragraph after it
  fs05  the frame's text 8 pt, the next 12 pt         fs11  hAnchor page, w:x 8971, no w:w
  fs06  wrap around beside a long next paragraph      fs12  wrap none, xAlign center
  hs01  in a header: t2f03's frame (right, around)    hs02  in a header: a stated width (w:w 1440)

Unless a probe states otherwise the frame is <w:framePr w:wrap="around" w:vAnchor="text" w:hAnchor="margin"
w:xAlign="right"/> (t2f03). Normal is Word 365's (Aptos 12, after 8, line 1.16). A4, margins 72, footer and header 35.4.

usage: word_frame_shapes_probes.py <staging dir>  (writes <staging>/frshapes/<file>/, .sha256, order, frshapes.tsv)
       read the PDFs with word_tier2_probes.py --read <pdf dir> [names] (it reads every line on page 1)"""
import hashlib, io, json, os, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
from word_tier2_probes import para, t, sz, DECL, W, R, REL

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'frshapes'
CT_HEADER = 'application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml'
BASE = dict(wrap='around', vAnchor='text', hAnchor='margin', xAlign='right')
LONG = ('Footer: a long next paragraph, which runs on past the end of its first line and onto a second, so that it shows '
        'whether its lines are narrowed beside the frame or run under it.')


def frame(**over):
    a = dict(BASE)
    a.update(over)
    attrs = ' '.join(f'w:{k}="{v}"' for k, v in a.items() if v is not None)
    return f'<w:framePr {attrs}/>'


def story(label, fp, text='framed text.', after='next paragraph.', rpr='', paras=1):
    fr = ''.join(para(t(f'{label}: {text}' if i == 0 else f'{label}: second framed paragraph.', rpr), fp)
                 for i in range(paras))
    return fr + (para(t(after if after.startswith(label) else f'{label}: {after}')) if after else '')


BODY = para(t('Body text.'))

# (file, footer xml or None, header xml or None, note)
FILES = [
    ('fs01-width', story('Footer', frame(w='1440')), None, 'w:w 1440 (72 pt)'),
    ('fs02-y-large', story('Footer', frame(y='360')), None, 'w:y 360 (18 pt)'),
    ('fs03-y-negative', story('Footer', frame(y='-360')), None, 'w:y -360'),
    ('fs04-font-bigger', story('Footer', frame(), rpr=sz(32)), None, 'the frame 16 pt, the next paragraph 12 pt'),
    ('fs05-font-smaller', story('Footer', frame(), rpr=sz(16)), None, 'the frame 8 pt, the next paragraph 12 pt'),
    ('fs06-around-long', story('Footer', frame(), after=LONG), None, 'wrap around beside a long next paragraph'),
    ('fs07-vanchor-margin', story('Footer', frame(vAnchor='margin', y='0')), None, 'vAnchor margin, w:y 0'),
    ('fs08-vanchor-page', story('Footer', frame(vAnchor='page', y='16000')), None, 'vAnchor page, w:y 16000'),
    ('fs09-two-paragraphs', story('Footer', frame(), paras=2), None, 'a frame of two paragraphs'),
    ('fs10-alone', story('Footer', frame(), after=''), None, 'the frame alone in the footer'),
    ('fs11-hanchor-page-x', story('Footer', frame(hAnchor='page', xAlign=None, x='8971')), None,
     'hAnchor page, w:x 8971, no xAlign'),
    ('fs12-wrap-none-center', story('Footer', frame(wrap='none', xAlign='center')), None, 'wrap none, xAlign center'),
    ('hs01-header-right', None, story('Header', frame()), 'in a header: right, around (t2f03\'s frame)'),
    ('hs02-header-width', None, story('Header', frame(w='1440')), 'in a header: w:w 1440'),
]


def add_header(path, header_xml):
    """Rewrite the package with a default header part and its reference"""
    src = zipfile.ZipFile(path)
    items = [(i, src.read(i.filename)) for i in src.infolist()]
    src.close()
    with zipfile.ZipFile(path, 'w') as z:
        for info, data in items:
            s = data.decode('utf-8') if info.filename.endswith(('.xml', '.rels')) else None
            if info.filename == '[Content_Types].xml':
                s = s.replace('</Types>', f'<Override PartName="/word/header1.xml" ContentType="{CT_HEADER}"/></Types>')
            elif info.filename == 'word/_rels/document.xml.rels':
                s = s.replace('</Relationships>',
                              f'<Relationship Id="rId6" Type="{REL}header" Target="header1.xml"/></Relationships>')
            elif info.filename == 'word/document.xml':
                s = s.replace('<w:sectPr>', '<w:sectPr><w:headerReference w:type="default" r:id="rId6"/>')
            z.writestr(info, s.encode('utf-8') if s is not None else data)
        i = zipfile.ZipInfo('word/header1.xml', (2026, 12, 13, 0, 0, 0))
        i.compress_type = zipfile.ZIP_DEFLATED
        z.writestr(i, f'{DECL}<w:hdr xmlns:w="{W}" xmlns:r="{R}">{header_xml}</w:hdr>'.encode('utf-8'))


def build(staging):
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
