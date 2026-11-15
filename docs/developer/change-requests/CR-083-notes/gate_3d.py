# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-083 phase 6 (findings sections 4, 7.3). Word's 3-D pictures against docx4j's, page by page: the largest picture on each page (or each picture in turn,
paired by order, with --all); ink boxes (alpha > 0.5); crossings (every 0.5-alpha crossing along rows and columns of
one within how far of the other's mask boundary, both ways: max and mean); the colour error where both alphas >= 0.9,
docx4j's resampled on Word's grid (mean |d| over channels); and the row profile of G (mean per ink row, 6 bands)."""
import os, sys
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

def pics(pdf):
    out = []
    for p in pd.pages(pdf):
        ps = []
        for d in pd.page_draws(pdf, p):
            if 'name' not in d: continue
            rgb, a = pixels(pdf, d['obj'])
            if a is None or a.max() < 0.02: continue
            b = d['box']
            ps.append(dict(rgb=rgb, a=a, x0=b[0], y0=PH - b[3], x1=b[2], y1=PH - b[1]))
        out.append(ps)
    return out

def sample(p, X, Y):
    """p's alpha and rgb at page points X, Y (nearest pixel)"""
    h, w = p['a'].shape
    i = np.floor((X - p['x0']) / (p['x1'] - p['x0']) * w).astype(int)
    j = np.floor((Y - p['y0']) / (p['y1'] - p['y0']) * h).astype(int)
    ok = (i >= 0) & (i < w) & (j >= 0) & (j < h)
    a = np.zeros(X.shape); rgb = np.zeros(X.shape + (3,))
    a[ok] = p['a'][j[ok], i[ok]]
    if p['rgb'] is not None:
        r = p['rgb'] if p['rgb'].shape[2] == 3 else np.repeat(p['rgb'], 3, axis=2)
        rgb[ok] = r[j[ok], i[ok]]
    return a, rgb

def ink(p, at=0.5):
    ys, xs = np.nonzero(p['a'] > at)
    h, w = p['a'].shape
    sx, sy = (p['x1'] - p['x0']) / w, (p['y1'] - p['y0']) / h
    return (p['x0'] + xs.min() * sx, p['y0'] + ys.min() * sy, p['x0'] + (xs.max() + 1) * sx, p['y0'] + (ys.max() + 1) * sy)

def crossings(p):
    a = p['a']; h, w = a.shape
    sx, sy = (p['x1'] - p['x0']) / w, (p['y1'] - p['y0']) / h
    pts = []
    for horiz in (True, False):
        m = a if horiz else a.T
        for i in range(m.shape[0]):
            row = m[i]
            s = row >= 0.5
            idx = np.nonzero(s[1:] != s[:-1])[0]
            for j in idx:
                t = (0.5 - row[j]) / (row[j + 1] - row[j]) if row[j + 1] != row[j] else 0.5
                pos = j + 0.5 + t
                if horiz: pts.append((p['x0'] + pos * sx, p['y0'] + (i + 0.5) * sy))
                else: pts.append((p['x0'] + (i + 0.5) * sx, p['y0'] + pos * sy))
    return np.array(pts)

def bilinear(p, X, Y):
    """p's alpha and rgb at page points X, Y, bilinear (rgb premultiplied, then divided out)"""
    h, w = p['a'].shape
    fx = (X - p['x0']) / (p['x1'] - p['x0']) * w - 0.5
    fy = (Y - p['y0']) / (p['y1'] - p['y0']) * h - 0.5
    i0, j0 = np.floor(fx).astype(int), np.floor(fy).astype(int)
    tx, ty = fx - i0, fy - j0
    r = p['rgb'] if p['rgb'] is None or p['rgb'].shape[2] == 3 else np.repeat(p['rgb'], 3, axis=2)
    a = np.zeros(X.shape); pm = np.zeros(X.shape + (3,))
    for di, dj, wt in ((0, 0, (1 - tx) * (1 - ty)), (1, 0, tx * (1 - ty)), (0, 1, (1 - tx) * ty), (1, 1, tx * ty)):
        i, j = i0 + di, j0 + dj
        ok = (i >= 0) & (i < w) & (j >= 0) & (j < h)
        av = np.zeros(X.shape); av[ok] = p['a'][j[ok], i[ok]]
        a += wt * av
        if r is not None:
            cv = np.zeros(X.shape + (3,)); cv[ok] = r[j[ok], i[ok]]
            pm += (wt * av)[..., None] * cv
    with np.errstate(divide='ignore', invalid='ignore'):
        rgb = np.where(a[..., None] > 0, pm / a[..., None], 0)
    return a, rgb

def components(mask):
    """4-connected components of a boolean mask: a list of (ys, xs) index arrays"""
    h, w = mask.shape
    lab = np.zeros(mask.shape, int); n = 0; out = []
    for y0, x0 in zip(*np.nonzero(mask)):
        if lab[y0, x0]: continue
        n += 1; stack = [(y0, x0)]; lab[y0, x0] = n; ys = []; xs = []
        while stack:
            y, x = stack.pop(); ys.append(y); xs.append(x)
            for yy, xx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
                if 0 <= yy < h and 0 <= xx < w and mask[yy, xx] and not lab[yy, xx]:
                    lab[yy, xx] = n; stack.append((yy, xx))
        out.append((np.array(ys), np.array(xs)))
    return out

def fitted_colour(w, d, reach=1.5, step=0.25, cover=0.95):
    """The colour error, placement apart: each of Word's glyphs (a component of its alpha > 0.5), at its pixels whose
    alpha is at least 0.9, against docx4j's picture shifted by the quarter-pixel step within reach that fits it best,
    bilinear (placement is the ink box's and crossings' measure; on a slope a few pixels wide a pixel's shift is most of
    the per-pixel error). A shift counts only where docx4j's alpha is at least 0.5 at cover of those pixels (the Fable
    review of the round: at 0.8, and docx4j's alpha at 0.9, a thin glyph's best shift was the one that covered least).
    The mean over glyphs weighted by their pixels, and the least coverage a glyph was measured at; (None, None) where
    no glyph could be"""
    if w['rgb'] is None or d['rgb'] is None: return None, None
    h, wd = w['a'].shape
    sx, sy = (w['x1'] - w['x0']) / wd, (w['y1'] - w['y0']) / h
    wr = w['rgb'] if w['rgb'].shape[2] == 3 else np.repeat(w['rgb'], 3, axis=2)
    tot = 0.0; cnt = 0; least = 1.0
    for ys, xs in components(w['a'] > 0.5):
        if len(ys) < 20: continue
        sel = w['a'][ys, xs] >= 0.9
        ys, xs = ys[sel], xs[sel]
        if len(ys) < 10: continue
        X, Y = w['x0'] + (xs + 0.5) * sx, w['y0'] + (ys + 0.5) * sy
        best = None
        for dx in np.arange(-reach, reach + 1e-9, step):
            for dy in np.arange(-reach, reach + 1e-9, step):
                a, rgb = bilinear(d, X + dx * sx, Y + dy * sy)
                ok = a >= 0.5
                if ok.sum() < cover * len(ys): continue
                e = np.abs(wr[ys, xs][ok] - rgb[ok]).mean() * 255
                if best is None or e < best[0]: best = (e, ok.sum(), ok.sum() / len(ys))
        if best:
            tot += best[0] * best[1]; cnt += best[1]; least = min(least, best[2])
    return (tot / cnt, least) if cnt else (None, None)

def translucent(w, d):
    """A translucent picture's alpha (Word's has few pixels at 0.9, so the colour measures see nothing): the median
    alpha of each where Word's is past 0.05, and the mean colour error where both are past 0.3 (unpremultiplied)"""
    h, wd = w['a'].shape
    sx, sy = (w['x1'] - w['x0']) / wd, (w['y1'] - w['y0']) / h
    X, Y = np.meshgrid(w['x0'] + (np.arange(wd) + 0.5) * sx, w['y0'] + (np.arange(h) + 0.5) * sy)
    da, drgb = sample(d, X, Y)
    m = w['a'] > 0.05
    out = (float(np.median(w['a'][m])), float(np.median(da[m])), None)
    both = (w['a'] > 0.3) & (da > 0.3)
    if w['rgb'] is not None and d['rgb'] is not None and both.any():
        wr = w['rgb'] if w['rgb'].shape[2] == 3 else np.repeat(w['rgb'], 3, axis=2)
        out = out[:2] + (float(np.abs(wr[both] - drgb[both]).mean() * 255),)
    return out

def near(pts, other):
    """each point's distance to the other's crossings (its boundary)"""
    out = np.empty(len(pts))
    for k in range(0, len(pts), 512):
        c = pts[k:k + 512]
        d2 = ((c[:, None, :] - other[None, :, :]) ** 2).sum(axis=2)
        out[k:k + 512] = np.sqrt(d2.min(axis=1))
    return out

def compare(w, d, align=False):
    wi, di = ink(w), ink(d)
    if align:      # docx4j's moved so its ink box's centre is Word's: the 3-D alone, not the layout
        # a translucent picture by its faint ink (0.05): its 0.5 box is a few pixels near that alpha (round cr083-phase6c)
        faint = (w['a'][w['a'] > 0.05] >= 0.9).mean() < 0.2
        wa, da = (ink(w, 0.05), ink(d, 0.05)) if faint else (wi, di)
        dx, dy = (wa[0] + wa[2] - da[0] - da[2]) / 2, (wa[1] + wa[3] - da[1] - da[3]) / 2
        d = dict(d, x0=d['x0'] + dx, x1=d['x1'] + dx, y0=d['y0'] + dy, y1=d['y1'] + dy)
        di = ink(d)
    out = {'dink': max(abs(a - b) for a, b in zip(wi, di)), 'wink': wi, 'dinkb': di}
    cw, cd = crossings(w), crossings(d)
    a, b = near(cw, cd), near(cd, cw)
    out['cross'] = (max(a.max(), b.max()), (a.mean() + b.mean()) / 2, np.percentile(np.concatenate([a, b]), 95))
    # colour on Word's grid
    h, wd = w['a'].shape
    sx, sy = (w['x1'] - w['x0']) / wd, (w['y1'] - w['y0']) / h
    X, Y = np.meshgrid(w['x0'] + (np.arange(wd) + 0.5) * sx, w['y0'] + (np.arange(h) + 0.5) * sy)
    da, drgb = sample(d, X, Y)
    both = (w['a'] >= 0.9) & (da >= 0.9)
    if w['rgb'] is not None and both.any():
        wr = w['rgb'] if w['rgb'].shape[2] == 3 else np.repeat(w['rgb'], 3, axis=2)
        out['colour'] = float(np.abs(wr[both] - drgb[both]).mean() * 255)
        # G by ink row band
        rows = np.nonzero(both.any(axis=1))[0]
        bands = np.array_split(rows, 6)
        out['fitted'], out['cover'] = fitted_colour(w, d)
        out['prof'] = [(int(round(wr[r][both[r]][:, 1].mean() * 255)), int(round(drgb[r][both[r]][:, 1].mean() * 255))) for r in bands if len(r)]
    # translucent: under a fifth of Word's inked pixels opaque
    if (w['a'][w['a'] > 0.05] >= 0.9).mean() < 0.2:
        out['alpha'] = translucent(w, d)
    return out

W, D = sys.argv[1], sys.argv[2]
pages = [int(x) for x in sys.argv[3].split(',')] if len(sys.argv) > 3 and not sys.argv[3].startswith('--') else None
allp = '--all' in sys.argv
align = '--align' in sys.argv
wp, dp = pics(W), pics(D)
for n, (ws, ds) in enumerate(zip(wp, dp), 1):
    if pages and n not in pages: continue
    if not ws or not ds:
        print(n, 'word %d docx4j %d pictures' % (len(ws), len(ds))); continue
    pairs = list(zip(ws, ds)) if allp else [(max(ws, key=lambda p: (p['a'] > 0.5).sum()), max(ds, key=lambda p: (p['a'] > 0.5).sum()))]
    for k, (w, d) in enumerate(pairs):
        if not (w['a'] > 0.5).any() or not (d['a'] > 0.5).any():
            # no ink at 0.5 on a side (clear material: round cr083-phase6c, wa82): its alpha alone, unaligned
            t = translucent(w, d)
            print('%2d.%d no ink at 0.5 alpha (W %d px, D %d px)  alpha W %.2f D %.2f colour %s' % (
                n, k, (w['a'] > 0.5).sum(), (d['a'] > 0.5).sum(), t[0], t[1], '-' if t[2] is None else '%.1f' % t[2]))
            continue
        c = compare(w, d, align)
        print('%2d.%d ink %.2f  cross max %.2f mean %.2f p95 %.2f  colour %s fitted %s  W(%.1f,%.1f,%.1f,%.1f) D(%.1f,%.1f,%.1f,%.1f) prof %s' % (
            n, k, c['dink'], *c['cross'], ('%.1f' % c['colour']) if 'colour' in c else '-', (('%.1f' % c['fitted']) + ('@%.2f' % c['cover'])) if c.get('fitted') is not None else '-', *c['wink'], *c['dinkb'], c.get('prof', '')) + (
            ('  alpha W %.2f D %.2f colour %s' % (c['alpha'][0], c['alpha'][1], '-' if c['alpha'][2] is None else '%.1f' % c['alpha'][2])) if 'alpha' in c else ''))
