#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 0: move each SmartArt of ChristopherVR/ooxml's PowerPoint gallery into a docx, unchanged.

    python3 -I transplant_gallery.py <gallery>/pptx <gallery>/docx

Each pptx holds one slide with one SmartArt graphic frame.  The docx gets:
- the diagram's parts byte for byte (data, layout, quickStyle, colors, drawing), under word/diagrams/ with the same
  names, and whatever their own relationships point at (pictures);
- the presentation's theme as the document's theme, so the scheme colours and +mn-lt fonts resolve as they did;
- one paragraph naming the file, then one paragraph holding the diagram inline, at the frame's extent;
- a page sized to the extent plus margins (the frames are wider than a Letter text column, and the cache is in the
  frame's coordinates, so the extent is kept and the page made to fit).

The diagram relationships keep their ids, because the data part's dsp:dataModelExt names the drawing by the id of a
relationship of the HOST part (rust-office's finding; [MS-ODRAWXML] 2.1.3): in the pptx the slide, here the main
document.  The inputs are untrusted data: they are read as zip entries and XML text, never run.

The gallery files carry Microsoft's built-in layout definitions, so neither they nor these docx are committed
(CR-082 phase 0); they stay on the VM share beside the corpora.
"""
import json
import os
import posixpath
import re
import sys
import zipfile
from xml.sax.saxutils import escape

R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
DIAGRAM_RELS = {
    R + "/diagramData", R + "/diagramLayout", R + "/diagramQuickStyle", R + "/diagramColors",
    "http://schemas.microsoft.com/office/2007/relationships/diagramDrawing",
}
MARGIN = 457200            # half an inch, in EMU
EMU_PER_TWIP = 635

CONTENT_TYPES_DOCX = {
    "/word/document.xml": "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml",
    "/word/styles.xml": "application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml",
    "/word/settings.xml": "application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml",
    "/word/theme/theme1.xml": "application/vnd.openxmlformats-officedocument.theme+xml",
}

STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:asciiTheme="minorHAnsi" w:eastAsiaTheme="minorHAnsi" w:hAnsiTheme="minorHAnsi" w:cstheme="minorBidi"/><w:sz w:val="22"/><w:szCs w:val="22"/><w:lang w:val="en-AU" w:eastAsia="en-US" w:bidi="ar-SA"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="160" w:line="278" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults><w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style></w:styles>
"""

SETTINGS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:settings xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:defaultTabStop w:val="720"/><w:compat><w:compatSetting w:name="compatibilityMode" w:uri="http://schemas.microsoft.com/office/word" w:val="15"/></w:compat></w:settings>
"""


def rels_of(z, part):
    """{id: (type, target part name)} of a part's relationships, targets resolved against the part."""
    d, f = posixpath.split(part)
    name = posixpath.join(d, "_rels", f + ".rels")
    if name not in z.namelist():
        return {}
    out = {}
    for m in re.finditer(r"<Relationship\b([^>]*)/?>", z.read(name).decode("utf-8")):
        a = dict(re.findall(r'(\w+)="([^"]*)"', m.group(1)))
        if a.get("TargetMode") == "External":
            out[a["Id"]] = (a["Type"], None)
        else:
            out[a["Id"]] = (a["Type"], posixpath.normpath(posixpath.join(d, a["Target"])))
    return out


def content_types(z):
    xml = z.read("[Content_Types].xml").decode("utf-8")
    defaults = dict(re.findall(r'<Default Extension="([^"]+)" ContentType="([^"]+)"', xml))
    overrides = dict(re.findall(r'<Override PartName="([^"]+)" ContentType="([^"]+)"', xml))
    return defaults, overrides


def to_word(name):
    assert name.startswith("ppt/"), name
    return "word/" + name[4:]


def transplant(src, dst):
    with zipfile.ZipFile(src) as z:
        slide = "ppt/slides/slide1.xml"
        sxml = z.read(slide).decode("utf-8")
        frames = re.findall(r"<p:graphicFrame>.*?</p:graphicFrame>", sxml, re.S)
        frames = [f for f in frames if "drawingml/2006/diagram" in f]
        if len(frames) != 1:
            raise ValueError(f"{len(frames)} SmartArt frames")
        frame = frames[0]
        cx, cy = map(int, re.search(r'<p:xfrm>.*?<a:ext cx="(\d+)" cy="(\d+)"', frame, re.S).groups())
        rel_ids = re.search(r"<dgm:relIds\b[^>]*/>", frame).group(0)
        srels = rels_of(z, slide)
        drels = {i: t for i, t in srels.items() if t[0] in DIAGRAM_RELS}
        if len(drels) != 5:
            raise ValueError(f"{len(drels)} diagram relationships of the slide")

        # The parts to copy: the five, and what their own relationships reach (pictures), transitively.
        copy, todo = [], [t[1] for t in drels.values()]
        while todo:
            p = todo.pop()
            if p in copy:
                continue
            copy.append(p)
            todo += [t[1] for t in rels_of(z, p).values() if t[1]]
        defaults, overrides = content_types(z)
        theme = [t[1] for t in rels_of(z, "ppt/slideMasters/slideMaster1.xml").values() if t[0] == R + "/theme"][0]

        doc_rels = [(i, t[0], posixpath.relpath(to_word(t[1]), "word")) for i, t in sorted(drels.items())]
        used = {i for i, _, _ in doc_rels}
        extra = []
        for typ, target in ((R + "/styles", "styles.xml"), (R + "/settings", "settings.xml"), (R + "/theme", "theme/theme1.xml")):
            n = 100
            while f"rId{n}" in used:
                n += 1
            used.add(f"rId{n}")
            extra.append((f"rId{n}", typ, target))

        stem = os.path.splitext(os.path.basename(src))[0]
        pg_w = (cx + 2 * MARGIN) // EMU_PER_TWIP + 1
        pg_h = (cy + 2 * MARGIN) // EMU_PER_TWIP + 1440
        mar = MARGIN // EMU_PER_TWIP
        document = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n'
            '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" '
            'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" '
            'xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" '
            'xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" '
            'xmlns:dgm="http://schemas.openxmlformats.org/drawingml/2006/diagram"><w:body>'
            f'<w:p><w:r><w:t>{escape(stem)}</w:t></w:r></w:p>'
            '<w:p><w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0">'
            f'<wp:extent cx="{cx}" cy="{cy}"/><wp:effectExtent l="0" t="0" r="0" b="0"/>'
            '<wp:docPr id="1" name="Diagram 1"/><wp:cNvGraphicFramePr/>'
            '<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/diagram">'
            f'{rel_ids}</a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>'
            f'<w:sectPr><w:pgSz w:w="{pg_w}" w:h="{pg_h}"/>'
            f'<w:pgMar w:top="{mar}" w:right="{mar}" w:bottom="{mar}" w:left="{mar}" w:header="{mar}" w:footer="{mar}" w:gutter="0"/>'
            '</w:sectPr></w:body></w:document>\n')
        doc_rels_xml = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n'
                        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                        + "".join(f'<Relationship Id="{i}" Type="{t}" Target="{g}"/>' for i, t, g in doc_rels + extra)
                        + "</Relationships>\n")

        ov = dict(CONTENT_TYPES_DOCX)
        for p in copy:
            if "/" + p in overrides:
                ov["/" + to_word(p)] = overrides["/" + p]
        exts = {posixpath.splitext(p)[1][1:].lower() for p in copy}
        dfl = {"rels": "application/vnd.openxmlformats-package.relationships+xml", "xml": "application/xml"}
        for e in exts:
            if e in defaults and e not in dfl:
                dfl[e] = defaults[e]
        ct = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n'
              '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
              + "".join(f'<Default Extension="{e}" ContentType="{c}"/>' for e, c in sorted(dfl.items()))
              + "".join(f'<Override PartName="{p}" ContentType="{c}"/>' for p, c in sorted(ov.items()))
              + "</Types>\n")
        root_rels = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n'
                     '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                     f'<Relationship Id="rId1" Type="{R}/officeDocument" Target="word/document.xml"/></Relationships>\n')

        tmp = dst + ".tmp"
        with zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as out:
            out.writestr("[Content_Types].xml", ct)
            out.writestr("_rels/.rels", root_rels)
            out.writestr("word/document.xml", document)
            out.writestr("word/_rels/document.xml.rels", doc_rels_xml)
            out.writestr("word/styles.xml", STYLES)
            out.writestr("word/settings.xml", SETTINGS)
            out.writestr("word/theme/theme1.xml", z.read(theme))
            for p in copy:
                out.writestr(to_word(p), z.read(p))
                d, f = posixpath.split(p)
                r = posixpath.join(d, "_rels", f + ".rels")
                if r in z.namelist():
                    out.writestr(to_word(r), z.read(r))
        os.replace(tmp, dst)
        return {"file": os.path.basename(dst), "cx": cx, "cy": cy, "parts": len(copy)}


def main():
    src_dir, dst_dir = sys.argv[1], sys.argv[2]
    os.makedirs(dst_dir, exist_ok=True)
    done, failed = [], []
    for name in sorted(os.listdir(src_dir)):
        if not name.endswith(".pptx"):
            continue
        try:
            done.append(transplant(os.path.join(src_dir, name), os.path.join(dst_dir, name[:-5] + ".docx")))
        except Exception as e:  # report and go on
            failed.append({"file": name, "error": f"{type(e).__name__}: {e}"})
    with open(os.path.join(dst_dir, "transplant.json"), "w") as fh:
        json.dump({"done": done, "failed": failed}, fh, indent=1)
    print(f"{len(done)} transplanted, {len(failed)} failed")
    for f in failed:
        print("  ", f["file"], f["error"])


if __name__ == "__main__":
    main()
