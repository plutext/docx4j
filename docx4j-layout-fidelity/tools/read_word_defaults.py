# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Reads the round word-defaults (word_defaults_probes.py): what each page's default paragraphs are set in, and how far
apart, in Word's PDF or docx4j's; and, from Word's re-save, the w:docDefaults and Normal style Word wrote.

usage: read_word_defaults.py <dir> [<dir> ...]
  each dir holds <file>.pdf (and, for Word's results, <file>.word.docx), or <file>/<file>.pdf as the bridge leaves
  them. One line a file: the face and size of the default text, the line pitch (the long paragraph's lines), the
  spacing after a paragraph (the gap past one line's pitch), an empty paragraph's height, the pitch from the table's
  cells to the next paragraph, the first baseline's depth below the top margin; then Word's re-save's defaults."""
import json, os, re, subprocess, sys, zipfile

TOP = 72.0          # the probes' top margin


def lines(pdf):
    """Page 1's lines: (text, font, size, baseline) from mutool's stext, top to bottom"""
    out = subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', '-', pdf, '1'], capture_output=True, text=True).stdout
    res = []
    for m in re.finditer(r'<line ([^>]*)>(.*?)</line>', out, re.S):
        head, body = m.group(1), m.group(2)
        t = re.search(r'\btext="([^"]*)"', head)
        f = re.search(r'<font name="([^"]*)" size="([^"]*)"', body)
        y = re.search(r'<char [^>]*?\by="([^"]*)"', body)
        x = re.search(r'<char [^>]*?\bx="([^"]*)"', body)
        if not t or not f or not y:
            continue
        text = t.group(1).replace('&quot;', '"').replace('&amp;', '&').replace('&lt;', '<').replace('&gt;', '>')
        res.append((text, re.sub(r'^[A-Z]{6}\+', '', f.group(1)), float(f.group(2)), float(y.group(1)),
                    float(x.group(1)) if x else None))
    res.sort(key=lambda l: l[3])
    return res


def find(ls, start):
    for l in ls:
        if l[0].strip().startswith(start):
            return l
    return None


def measure(pdf):
    every = lines(pdf)
    if not every:
        return {'error': 'no text'}
    hf = {k: find(every, k.capitalize() + ':') for k in ('header', 'footer')}
    ls = [l for l in every if not l[0].strip().startswith(('Header:', 'Footer:'))]
    hf_all = {k: [l for l in every if l[0].strip().startswith(k.capitalize() + ':')] for k in ('header', 'footer')}
    short = find(ls, 'A short paragraph')
    longs = [l for l in ls if short and l[3] > short[3]]
    after = find(ls, 'The paragraph after the long one')
    empty_after = find(ls, 'The paragraph after an empty one')
    cell = find(ls, 'First cell')
    after_table = find(ls, 'The paragraph after the table')
    ref = find(ls, 'Reference')
    long_lines = [l for l in longs if after and l[3] < after[3]]
    r = {'face': short[1] if short else None, 'size': short[2] if short else None,
         'first_baseline_below_margin': round(ls[0][3] - TOP, 2)}
    if len(long_lines) >= 2:
        pitch = (long_lines[-1][3] - long_lines[0][3]) / (len(long_lines) - 1)
        r['long_lines'] = len(long_lines)
        r['pitch'] = round(pitch, 2)
        if after:
            r['after_long'] = round(after[3] - long_lines[-1][3] - pitch, 2)          # the spacing after
        if short:
            r['short_to_long'] = round(long_lines[0][3] - short[3], 2)
        if after and empty_after:
            r['empty_paragraph'] = round(empty_after[3] - after[3], 2)              # an empty paragraph and one after
    if cell and empty_after:
        r['to_cell'] = round(cell[3] - empty_after[3], 2)
    if cell and after_table:
        r['cell_to_after_table'] = round(after_table[3] - cell[3], 2)
    if ref:
        r['ref'] = (ref[1], ref[2])
    if cell and cell[4] is not None:
        r['cell_text_x'] = round(cell[4], 2)                     # the table's edge is the left margin, 72
    for k, l in hf.items():
        if l:
            r[k] = (l[1], l[2], round(l[3], 2))                  # face, size, baseline
            if len(hf_all[k]) > 1:
                r[k + '_last_baseline'] = round(hf_all[k][-1][3], 2)  # a story of several lines (header-spacing)
    return r


def saved_defaults(docx):
    """The w:docDefaults and Normal style Word's re-save carries, and whether it wrote a styles part at all"""
    try:
        z = zipfile.ZipFile(docx)
    except (OSError, zipfile.BadZipFile):
        return None
    if 'word/styles.xml' not in z.namelist():
        return {'styles': 'none'}
    s = z.read('word/styles.xml').decode('utf-8', 'replace')
    d = re.search(r'<w:docDefaults>.*?</w:docDefaults>', s, re.S)
    n = re.search(r'<w:style [^>]*w:styleId="Normal"[^>]*>.*?</w:style>', s, re.S)
    strip = lambda x: re.sub(r'\s+', ' ', re.sub(r' xmlns:\w+="[^"]*"', '', x)) if x else None
    doc = z.read('word/document.xml').decode('utf-8', 'replace')
    t = re.search(r'<w:tblPr>.*?</w:tblPr>', doc, re.S)
    mar = re.search(r'<w:tblCellMar>.*?</w:tblCellMar>', t.group(0), re.S) if t else None
    ind = re.search(r'<w:tblInd [^>]*>', t.group(0)) if t else None
    return {'docDefaults': strip(d.group(0)) if d else None, 'Normal': strip(n.group(0)) if n else None,
            'tblCellMar': strip(mar.group(0)) if mar else None, 'tblInd': ind.group(0) if ind else None}


def main(dirs):
    for d in dirs:
        names = sorted({f[:-4] for f in os.listdir(d) if f.endswith('.pdf')} |
                       {f for f in os.listdir(d) if os.path.isfile(os.path.join(d, f, f + '.pdf'))})
        for n in names:
            pdf = os.path.join(d, n + '.pdf')
            base = d
            if not os.path.exists(pdf):
                base = os.path.join(d, n)
                pdf = os.path.join(base, n + '.pdf')
            r = {'dir': os.path.basename(os.path.normpath(d)), 'file': n, **measure(pdf)}
            saved = os.path.join(base, n + '.word.docx')
            if os.path.exists(saved):
                r['saved'] = saved_defaults(saved)
            print(json.dumps(r))


if __name__ == '__main__':
    main(sys.argv[1:])
