# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Writes CR-086 phase 2's test oracle for docx4j-chart-render's ShapeRenderer.drawVml,
docx4j-chart-render/src/test/resources/shapes/cr086-word-drawn.jsonl.gz (gzip, no name or time, so the same input writes
the same bytes), from phase 0's probe builder (build_vml_shapes.py) and Word's PDFs read into phase0-word.json
(read_vml_shapes.py): every probe whose shape Word drew in the frame at (180 pt, 252 pt): the preset elements (vs10),
paths (vs11), types with no shapetype (vs12), fills (vs13), strokes (vs14), shadows (vs15), the turned and flipped
placements (vs19-08 to -15), every harvested type at its defaults (vs30) and adjusted (vs31), connectors (vs32) and
the open questions (vs33); for phase 3, text boxes' shapes and pictures' frames (vs16) and horizontal rules (vs17, their
draws page positions less (180, 252), as read_vml_shapes.py reads them); for phase 4, groups (vs18, each group's box
at (180, 252)); cr086-phase3a's shadows (vs40) and vertical
text boxes (vs42), and phase3b's shadows by line width (vs43). Also writes the probes' picture beside it (shapes/cr086-picture.png), for the picture fills.

One JSON object a line:
    {"doc": file, "xml": the file's word/document.xml as Word was given it}
    {"probe": id, "file": file, "page": n, "note": ..., "draws": Word's draws, each as CR-080-notes/export_drawn.py
     writes them: {k: F or S, fill, stroke (hex, or a pattern's name), alpha [ca, CA], lw, cap, join, dash [[array],
     phase], path ('M x y', 'L', 'C', 'Z', points from (180, 252) on the page, y down), pattern, evenodd}; a picture's
     {k: image, box [l, t, r, b]}}
A probe is the VML element in its page's w:pict (the page-th w:pict or w:object of the document, in order), read in its
document, so that a shapetype written by an earlier probe of the file counts as it did for Word.

usage: export_drawn.py [--json FILE --out FILE]
--json and --out read another renderer's draws (read_vml_shapes.py --out) and write them alike, without the documents
and the picture, for CR-086 phase 2's comparison of docx4j's PDFs with Word's (VmlShapeRendererTest, -Dcr086.pdfDraws)"""
import gzip, importlib.util, io, json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import export_test_paths as etp                                            # noqa: E402

# CR-080's exporter (the same name as this one), for its form of a draw
_spec = importlib.util.spec_from_file_location('cr080_export_drawn', os.path.join(HERE, '..', 'CR-080-notes', 'export_drawn.py'))
cr080 = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(cr080)

OUT_DIR = os.path.join(HERE, '..', '..', '..', '..', 'docx4j-chart-render', 'src', 'test', 'resources', 'shapes')
PREFIXES = ('vs10', 'vs11', 'vs12', 'vs13', 'vs14', 'vs15', 'vs16', 'vs17', 'vs18', 'vs19', 'vs30', 'vs31', 'vs32', 'vs33', 'vs40', 'vs42', 'vs43')
# vs19's probes in the frame at (180, 252): the turned and flipped ones (the rest are inline, margin- or text-relative,
# lower on the page, or in a cell)
VS19 = {f'vs19-{n:02d}' for n in range(8, 16)}

def main(json_in=None, out_file=None):
    data = json.load(open(json_in or os.path.join(HERE, 'phase0-word.json')))
    etp.PREFIXES = PREFIXES
    docs, rows = [], []
    for name, mode, probes in etp.files():
        doc, _, _ = etp.b.bv.document(probes, mode)
        docs.append({'doc': name, 'xml': doc.replace('\r', '').replace('\n', ' ')})
        for page, (pid, p) in enumerate(probes, 1):
            d = data.get(pid)
            if d is None or d['file'] != name or (pid.startswith('vs19') and pid not in VS19):
                continue
            rows.append({'probe': pid, 'file': name, 'page': page, 'note': d.get('note', ''), 'draws': cr080.convert(d)})
    if out_file:
        docs = []
    os.makedirs(OUT_DIR, exist_ok=True)
    out = out_file or os.path.join(OUT_DIR, 'cr086-word-drawn.jsonl.gz')
    with open(out, 'wb') as raw, gzip.GzipFile(filename='', mode='wb', fileobj=raw, mtime=0) as gz, \
            io.TextIOWrapper(gz, encoding='utf-8', newline='') as f:
        for r in docs + rows:
            f.write(json.dumps(r, separators=(',', ':'), sort_keys=True) + '\n')
    if not out_file:
        with open(os.path.join(OUT_DIR, 'cr086-picture.png'), 'wb') as f:
            f.write(etp.b.bv.png())
    print(len(docs), 'files,', len(rows), 'probes ->', os.path.normpath(out), os.path.getsize(out), 'bytes')

if __name__ == '__main__':
    a = sys.argv[1:]
    if a[:1] == ['--json']:
        main(a[1], a[a.index('--out') + 1])
    else:
        main()
