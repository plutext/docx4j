# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Writes phase 1's test oracle for docx4j-chart-render's SmartArt drawing,
docx4j-chart-render/src/test/resources/shapes/cr082-word-diagrams.jsonl.gz (gzip, no name or time), from phase 0's
Word round: each sa10-gallery job's Word save (<job>.word.docx: one diagram a page, its cache the one Word drew, §3.2)
and Word's PDF of it (<job>.pdf). One JSON object a line:
    probe ("g<gallery file>-<page>", or "<job>-<page>": sa20-03), note (the page's label), size (points, "w x h", the inline's extent), graphic (the
    diagram's drawing part, dsp:drawing, as XML), theme ("2023": the gallery's theme is Office 2023's, colours and
    format scheme), frame (Word's frame on the page, [l, t, r, b] from the page's top left), draws (as
    CR-080-notes/export_drawn.py writes them, in points from the frame's top left, y down), texts (phase 2: Word's text
    lines on the page that meet the frame, from mutool's stext: t, the text; o, each character's origin [x, y], its
    baseline's, in points from the frame's top left, y down; dir, the line's direction ("1 0" left to right, "0 1"
    down); sz, its first character's size; c, its colour)

Word draws an invisible stroke (alpha 0) round each diagram's frame: that is the frame, and it isn't a draw. Text is
not among the draws (pdfpaths reads paths only) but among the texts; text Word draws as outlines (turned at an angle
that isn't a right angle, phase 0 §3.3) is among the draws and not the texts, and the shapes' test sets those pages
aside.

The graphic is the drawing part alone, Word's output for the gallery's data, not the layout definition, which stays on
the share with the gallery (phase 0 §2).

The committed file is jobs sa10-gallery-01 to -12, sa20-rotation, sa50-glox-hier2level, sa51-glox-vertical-process-pair
and sa60-lnspc (round cr082-lnspc, phase 2), in that order, from bridge/portfolio.

usage: export_diagrams.py [--out FILE] <results dir: one folder a job> [job ...]
--out writes another renderer's PDFs (<results>/<job>/<job>.pdf) alike, for the PDF's comparison"""
import gzip, io, json, os, re, subprocess, sys, zipfile
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', 'CR-080-notes'))
import pdfpaths                                                           # noqa: E402
from export_drawn import convert                                          # noqa: E402
from read_shapes import seg_local, hexcol                                 # noqa: E402

OUT_DIR = os.path.normpath(os.path.join(HERE, '..', '..', '..', '..', 'docx4j-chart-render', 'src', 'test', 'resources', 'shapes'))
R = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships'

def diagrams(docx):
    """Each diagram in document order: (its extent in points, its drawing part's XML)"""
    z = zipfile.ZipFile(docx)
    doc = z.read('word/document.xml').decode('utf-8')
    rels = z.read('word/_rels/document.xml.rels').decode('utf-8')
    target = {}
    for m in re.finditer(r'<Relationship\b[^>]*>', rels):
        i, t = re.search(r'Id="([^"]+)"', m.group(0)), re.search(r'Target="([^"]+)"', m.group(0))
        target[i.group(1)] = 'word/' + t.group(1)
    out = []
    for m in re.finditer(r'<wp:inline\b.*?</wp:inline>', doc, re.S):
        dm = re.search(r'<dgm:relIds\b[^>]*\br:dm="([^"]+)"', m.group(0))
        if not dm:
            continue
        ext = re.search(r'<wp:extent cx="(\d+)" cy="(\d+)"', m.group(0))
        data = z.read(target[dm.group(1)]).decode('utf-8')
        rel = re.search(r'dataModelExt\b[^>]*\brelId="([^"]+)"', data).group(1)
        drawing = z.read(target[rel]).decode('utf-8')
        drawing = re.sub(r'^<\?xml[^>]*\?>\s*', '', drawing)
        out.append(('%g x %g' % (int(ext.group(1)) / 12700, int(ext.group(2)) / 12700), drawing))
    return out

def labels(pdf):
    """Page number -> its first line of text (the probe's label)"""
    xml = subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', '-', pdf], capture_output=True, check=True).stdout
    out = {}
    for n, page in enumerate(ET.fromstring(xml).iter('page'), 1):
        for line in page.iter('line'):
            out[n] = ''.join(ch.get('c') for ch in line.iter('char'))
            break
    return out

def page_texts(pdf):
    """Each page's text lines (its label, the page's first line, left out), as page_draws' frame has them once placed"""
    xml = subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', '-', pdf], capture_output=True, check=True).stdout
    out = []
    for page in ET.fromstring(xml).iter('page'):
        lines = []
        for k, line in enumerate(page.iter('line')):
            if k == 0:
                continue
            chars = [(ch.get('c'), float(ch.get('x')), float(ch.get('y')), float(font.get('size')), ch.get('color'))
                     for font in line.iter('font') for ch in font.iter('char')]
            if chars:
                lines.append({'dir': line.get('dir'), 'chars': chars})
        out.append(lines)
    return out

def placed_texts(lines, frame):
    """The lines whose characters meet the frame, local to it"""
    out = []
    for l in lines:
        cs = l['chars']
        if not any(frame[0] - 1 <= c[1] <= frame[2] + 1 and frame[1] - 1 <= c[2] <= frame[3] + 1 for c in cs):
            continue
        out.append({'t': ''.join(c[0] for c in cs), 'dir': l['dir'], 'sz': round(cs[0][3], 3), 'c': cs[0][4].lstrip('#').upper(),
                    'o': [[round(c[1] - frame[0], 3), round(c[2] - frame[1], 3)] for c in cs]})
    return out

def page_draws(pdf, po):
    """The page's frame (Word's invisible stroke, or the union of what's painted) and its draws, local to the frame"""
    h = pdfpaths.page_height(pdf, po)
    ds = pdfpaths.page_paths(pdf, po)
    frame = None
    for d in ds:
        if d['kind'] == 'stroke' and d['alpha'][1] == 0:
            frame = d['box']
    if frame is None:
        return None, []
    # the diagram's draws: those that meet its frame (a page's own content, a heading's border, is elsewhere)
    meets = lambda b: b[0] <= frame[2] and b[2] >= frame[0] and b[1] <= frame[3] and b[3] >= frame[1]
    painted = [d for d in ds if d['kind'] in ('fill', 'stroke', 'fillstroke', 'image')
               and not (d['kind'] == 'stroke' and d['alpha'][1] == 0) and meets(d['box'])]
    x0, top = frame[0], frame[3]
    f = lambda x, y: (round(x - x0, 3), round(top - y, 3))
    out = []
    for d in painted:
        b = d['box']
        (l, t), (r, bt) = f(b[0], b[3]), f(b[2], b[1])
        if d['kind'] == 'image':
            out.append({'kind': 'image', 'box': [l, t, r, bt]})
            continue
        out.append({'kind': d['kind'], 'op': d['op'], 'box': [l, t, r, bt],
                    'subpaths': [[seg_local(s, f) for s in sp] for sp in d['subpaths']],
                    'fill': hexcol(d['fill']), 'stroke': hexcol(d['stroke']), 'lw': round(d['lw'], 3),
                    'cap': d['cap'], 'join': d['join'], 'miter': d['miter'],
                    'dash': [[round(v, 3) for v in d['dash'][0]], round(d['dash'][1], 3)],
                    'alpha': list(d['alpha']),
                    'pattern': {str(k): v for k, v in (d.get('pattern') or {}).items()} or None})
    frame_page = [round(frame[0], 3), round(h - frame[3], 3), round(frame[2], 3), round(h - frame[1], 3)]
    return frame_page, out

def main(results, jobs, out_file=None):
    rows = []
    for job in jobs:
        d = os.path.join(results, job)
        docx = os.path.join(d, job + '.word.docx')
        pdf = os.path.join(d, job + '.pdf')
        if not os.path.exists(pdf):
            continue
        dgs = diagrams(docx)
        names = labels(pdf)
        texts = page_texts(pdf)
        pages = pdfpaths.pd.pages(pdf)
        g = re.match(r'sa10-gallery-(\d+)$', job)
        num = 'g' + g.group(1) if g else job.split('-')[0]
        for n, po in enumerate(pages, 1):
            if n > len(dgs):
                break
            frame, draws = page_draws(pdf, po)
            size, graphic = dgs[n - 1]
            rows.append({'probe': '%s-%02d' % (num, n), 'note': names.get(n, ''), 'size': size, 'graphic': graphic,
                         'theme': '2023', 'frame': frame, 'draws': convert({'draws': draws}),
                         'texts': placed_texts(texts[n - 1], frame) if frame else []})
    out = out_file or os.path.join(OUT_DIR, 'cr082-word-diagrams.jsonl.gz')
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, 'wb') as raw, gzip.GzipFile(filename='', mode='wb', fileobj=raw, mtime=0) as gz, \
            io.TextIOWrapper(gz, encoding='utf-8', newline='') as fo:
        for r in rows:
            fo.write(json.dumps(r, separators=(',', ':'), sort_keys=True) + '\n')
    print(len(rows), 'diagrams ->', os.path.normpath(out), os.path.getsize(out), 'bytes')

if __name__ == '__main__':
    a = sys.argv[1:]
    out_file = None
    if a and a[0] == '--out':
        out_file, a = a[1], a[2:]
    results, jobs = a[0], a[1:] or ['sa10-gallery-%02d' % i for i in range(1, 13)]
    main(results, jobs, out_file)
