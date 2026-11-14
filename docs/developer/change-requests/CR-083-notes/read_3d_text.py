# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-083 phase 6. Phase 0's 3-D probes read for phase 6's design: each page's pictures (place, pixels, dpi, the alpha's ink box in
points), its paths, and its text near the probe box (stext; alpha via the text's colour is not seen here)."""
import os, sys, re, subprocess
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'CR-081-notes'))
import pdfdraws as pd, numpy as np
PH = 841.89

def pixels(pdf, obj):
    """pdfdraws.pixels, with a DCT picture's colour too (mutool show -b decodes it; Word writes some 3-D pictures as JPEG)"""
    rgb, a = pd.pixels(pdf, obj)
    i = pd.image_info(pdf, obj)
    if rgb is None and i['filter'] == 'DCTDecode':
        n = 3 if i['cs'] == 'DeviceRGB' else 1
        rgb = np.frombuffer(pd.show(pdf, obj, raw=True), np.uint8)[:i['w'] * i['h'] * n].reshape(i['h'], i['w'], n) / 255.0
        if a is not None and pd.alpha_of(pdf, obj)[1]:
            with np.errstate(divide='ignore', invalid='ignore'):
                rgb = np.where(a[..., None] > 0, np.clip(rgb / a[..., None], 0, 1), 0)
    return rgb, a
def stext(pdf, page):
    x = subprocess.run(['mutool', 'draw', '-F', 'stext', '-o', '-', pdf, str(page)], capture_output=True).stdout.decode('utf-8', 'replace')
    return [(m.group(2), [float(v) for v in m.group(1).split()]) for m in re.finditer(r'<line bbox="([^"]+)"[^>]*text="([^"]*)"', x)]
pdf = sys.argv[1]
pages = [int(p) for p in sys.argv[2].split(',')] if len(sys.argv) > 2 else None
pg = pd.pages(pdf)
for i, p in enumerate(pg):
    if pages and i + 1 not in pages: continue
    draws = pd.page_draws(pdf, p)
    print('== page', i + 1)
    for d in draws:
        b = d['box']
        if 'name' in d:
            rgb, a = pixels(pdf, d['obj'])
            w, h = b[2] - b[0], b[3] - b[1]
            info = ''
            if a is not None:
                ys, xs = np.nonzero(a > 0.5)
                if len(ys):
                    sx, sy = w / a.shape[1], h / a.shape[0]
                    ink = (b[0] + xs.min() * sx, PH - b[3] + ys.min() * sy, b[0] + (xs.max() + 1) * sx, PH - b[3] + (ys.max() + 1) * sy)
                    info = 'ink=(%.1f,%.1f,%.1f,%.1f) %.1fx%.1f cov=%d' % (ink + (ink[2] - ink[0], ink[3] - ink[1], len(ys)))
                    if rgb is not None:
                        info += ' rgb=%s' % np.round(rgb[a > 0.5].mean(axis=0) * 255).astype(int).tolist()
                else:
                    info = 'EMPTY alpha'
            print('  img %s %dx%d dpi=%.0f %s box=(%.1f,%.1f,%.1f,%.1f) %.1fx%.1f %s' % (d['name'], d['w'], d['h'], d['w'] / w * 72, d['filter'], b[0], PH - b[3], b[2], PH - b[1], w, h, info))
        else:
            print('  %s box=(%.1f,%.1f,%.1f,%.1f) col=%s' % (d.get('op'), b[0], PH - b[3], b[2], PH - b[1], d.get('colour')))
    for t, bb in stext(pdf, i + 1):
        print('  text %r (%.1f,%.1f,%.1f,%.1f)' % (t[:60], bb[0], bb[1], bb[2], bb[3]))
