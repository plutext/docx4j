#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 3: the Word round cr082-phase3 (Jason 2026-11-18: "start CR-082 phase 3"). Anchored diagrams
wrapping as pictures do, and diagrams in headers and footers with their text.

Word lays every diagram out again at open (phase 0 section 3.1), so each probe's diagram goes in with no cache, at
3 by 2 inches: Word lays it out at that size and saves its cache, which docx4j then draws (as sa19 and sa60). Each
probe is a Letter page, 1-inch margins, with filler paragraphs around the diagram so that a wrap shows.

    python3 -I build_phase3.py <gallery>/docx <control.docx> <staging-dir>

- sa70-anchor-square-left    paragraph +0, column +0, wrapSquare bothSides, distL/R 9pt
- sa71-anchor-square-right   paragraph +12, aligned right in the margin, wrapSquare bothSides
- sa72-anchor-tight          paragraph +0, centred in the column, wrapTight (a rectangle's polygon)
- sa73-anchor-topbottom      paragraph +0, column +36, wrapTopAndBottom
- sa74-anchor-behind         page (108, 144), wrapNone behind the text
- sa75-anchor-front          page (108, 144), wrapNone in front of the text
- sa76-header-anchor-behind  in the primary header, page (324, 36), wrapNone behind; body text under it
- sa77-footer-inline         in the primary footer, inline, its own paragraph
- sa78-footer-anchor-square  in the primary footer, page-relative near the foot, wrapSquare
The gallery's files stay on the share (phase 0 section 2); only this script is committed."""
import json
import os
import shutil
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_probes as bp  # noqa: E402
from build_lnspc import stage  # noqa: E402

EMU = 12700
CX, CY = 216 * EMU, 144 * EMU

SENTENCES = [
    "The quick brown fox jumps over the lazy dog while the committee considers its report.",
    "Each paragraph here is filler, long enough to wrap beside the diagram on several lines.",
    "Word lays a SmartArt diagram out again when it opens the file, so its cache is Word's own.",
    "Where the text meets the diagram it wraps as it would round a picture of the same extent.",
    "A second sentence follows, so that the paragraph runs past the foot of the diagram.",
]


def filler(n, label=""):
    out = []
    for i in range(n):
        text = " ".join(SENTENCES[(i + k) % len(SENTENCES)] for k in range(3))
        out.append(bp.para((label + " " if label and i == 0 else "") + text))
    return "".join(out)


def anchor(pkg, rel_ids, pos_h, pos_v, wrap, behind=False, dist_lr=114300):
    n = pkg.n
    return ('<w:r><w:drawing>'
            f'<wp:anchor distT="0" distB="0" distL="{dist_lr}" distR="{dist_lr}" simplePos="0" relativeHeight="{251659264 + n}"'
            f' behindDoc="{1 if behind else 0}" locked="0" layoutInCell="1" allowOverlap="1"><wp:simplePos x="0" y="0"/>'
            f'{pos_h}{pos_v}<wp:extent cx="{CX}" cy="{CY}"/><wp:effectExtent l="0" t="0" r="0" b="0"/>{wrap}'
            f'<wp:docPr id="{n}" name="Diagram {n}"/><wp:cNvGraphicFramePr/>'
            '<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/diagram">'
            f'{rel_ids}</a:graphicData></a:graphic></wp:anchor></w:drawing></w:r>')


def off(axis, rel, pt):
    return f'<wp:position{axis} relativeFrom="{rel}"><wp:posOffset>{int(pt * EMU)}</wp:posOffset></wp:position{axis}>'


def align(axis, rel, how):
    return f'<wp:position{axis} relativeFrom="{rel}"><wp:align>{how}</wp:align></wp:position{axis}>'


SQUARE = '<wp:wrapSquare wrapText="bothSides"/>'
TIGHT = ('<wp:wrapTight wrapText="bothSides"><wp:wrapPolygon edited="0"><wp:start x="0" y="0"/><wp:lineTo x="0" y="21600"/>'
         '<wp:lineTo x="21600" y="21600"/><wp:lineTo x="21600" y="0"/><wp:lineTo x="0" y="0"/></wp:wrapPolygon></wp:wrapTight>')
TOPBOTTOM = '<wp:wrapTopAndBottom/>'
NONE = '<wp:wrapNone/>'


def sect(header=None, footer=None, bottom=1440):
    refs = ""
    if header:
        refs += f'<w:headerReference w:type="default" r:id="{header}"/>'
    if footer:
        refs += f'<w:footerReference w:type="default" r:id="{footer}"/>'
    return (f'<w:sectPr>{refs}<w:pgSz w:w="12240" w:h="15840"/>'
            f'<w:pgMar w:top="1440" w:right="1440" w:bottom="{bottom}" w:left="1440" w:header="720" w:footer="720" w:gutter="0"/></w:sectPr>')


def body_probe(path, d, name, note, pos_h, pos_v, wrap, behind=False):
    pkg = bp.Package(d["theme"])
    rel_ids = pkg.add_diagram(d, cache=False)
    first = (f'<w:p>{anchor(pkg, rel_ids, pos_h, pos_v, wrap, behind)}'
             f'<w:r><w:t xml:space="preserve">{name}: {note}. </w:t></w:r>'
             f'<w:r><w:t xml:space="preserve">{" ".join(SENTENCES)}</w:t></w:r></w:p>')
    pkg.save(path, bp.para(f"{name}: the paragraph below holds the anchor.") + first + filler(5) + sect())


def part_probe(path, d, name, note, kind, block, bottom=1440):
    """kind 'header' or 'footer': the diagram in that part, block(pkg, rel_ids) its paragraphs"""
    pkg = bp.Package(d["theme"])
    host = f"word/{kind}1.xml"
    pkg.files[host] = ""
    pkg.overrides["/" + host] = f"application/vnd.openxmlformats-officedocument.wordprocessingml.{kind}+xml"
    rel_ids = pkg.add_diagram(d, host=host, cache=False)
    root = "hdr" if kind == "header" else "ftr"
    pkg.files[host] = (f'<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<w:{root} {bp.NS}>'
                       f'{block(pkg, rel_ids)}</w:{root}>\n')
    rid = pkg.rel("word/document.xml", bp.R + "/" + kind, f"{kind}1.xml")
    s = sect(header=rid, bottom=bottom) if kind == "header" else sect(footer=rid, bottom=bottom)
    pkg.save(path, bp.para(f"{name}: {note}.") + filler(8) + s)


def main():
    gallery, control, out = sys.argv[1:4]
    d = bp.read_diagram(os.path.join(gallery, "basic-block-list--flat3.docx"))
    d = dict(d, cx=CX, cy=CY)
    root = os.path.join(out, "cr082-phase3")
    os.makedirs(root)
    stems = []

    def folder(stem):
        f = os.path.join(root, stem)
        os.makedirs(f)
        stems.append(stem)
        return os.path.join(f, stem + ".docx")

    body = [
        ("sa70-anchor-square-left", "paragraph +0, column +0, square", off("H", "column", 0), off("V", "paragraph", 0), SQUARE, False),
        ("sa71-anchor-square-right", "paragraph +12, right of the margin, square", align("H", "margin", "right"), off("V", "paragraph", 12), SQUARE, False),
        ("sa72-anchor-tight", "paragraph +0, centred in the column, tight", align("H", "column", "center"), off("V", "paragraph", 0), TIGHT, False),
        ("sa73-anchor-topbottom", "paragraph +0, column +36, top and bottom", off("H", "column", 36), off("V", "paragraph", 0), TOPBOTTOM, False),
        ("sa74-anchor-behind", "page (108, 144), behind the text", off("H", "page", 108), off("V", "page", 144), NONE, True),
        ("sa75-anchor-front", "page (108, 144), in front of the text", off("H", "page", 108), off("V", "page", 144), NONE, False),
    ]
    for stem, note, ph, pv, wrap, behind in body:
        body_probe(folder(stem), d, stem, note, ph, pv, wrap, behind)
        bp.job(os.path.dirname(os.path.join(root, stem, "x")), stem)

    def header_behind(pkg, rel_ids):
        return (f'<w:p>{anchor(pkg, rel_ids, off("H", "page", 324), off("V", "page", 36), NONE, behind=True)}'
                '<w:r><w:t>Header text over the diagram.</w:t></w:r></w:p>')

    def footer_inline(pkg, rel_ids):
        return f'<w:p><w:r><w:t xml:space="preserve">Footer: </w:t></w:r>{pkg.inline(d, rel_ids)}</w:p>'

    def footer_square(pkg, rel_ids):
        return (f'<w:p>{anchor(pkg, rel_ids, off("H", "page", 72), off("V", "page", 792 - 36 - 144), SQUARE)}'
                f'<w:r><w:t xml:space="preserve">Footer text beside the diagram. {" ".join(SENTENCES[:3])}</w:t></w:r></w:p>')

    parts = [
        ("sa76-header-anchor-behind", "the header holds a diagram anchored behind the text at page (324, 36)", "header", header_behind, 1440),
        ("sa77-footer-inline", "the footer holds an inline diagram", "footer", footer_inline, 4320),
        ("sa78-footer-anchor-square", "the footer holds a diagram anchored square at page (72, 612)", "footer", footer_square, 4320),
    ]
    for stem, note, kind, block, bottom in parts:
        part_probe(folder(stem), d, stem, note, kind, block, bottom)
        bp.job(os.path.join(root, stem), stem)
    stage(out, "cr082-phase3", stems)

    ctl = []
    for k in ("a", "b"):
        s = f"cr082p3-mu-control-{k}"
        c = os.path.join(out, "cr082-phase3-control", s)
        os.makedirs(c)
        shutil.copyfile(control, os.path.join(c, "mu-00-control.docx"))
        with open(os.path.join(c, "job.json"), "w") as fh:
            json.dump({"verb": "save", "input": "mu-00-control.docx", "formats": ["docx", "pdf"], "timeoutSeconds": 120}, fh)
        ctl.append(s)
    stage(out, "cr082-phase3-control", ctl)
    print("staged cr082-phase3 (%d probes) and its control" % len(stems))


if __name__ == "__main__":
    main()
