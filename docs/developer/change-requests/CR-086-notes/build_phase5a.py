# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-086 findings 14.3's first question, round cr086-phase5a: what Word draws of a VML shape holding a v:imagedata with
no relationship id. The load survey has v:rect and v:roundrect elements whose v:imagedata carries only an embosscolor,
beside a v:shadow type="emboss"; docx4j takes any v:imagedata for a picture, so draws none of them (PDF and HTML).
Jason, 2026-11-17: "fix those 2 things found on the way".

  p5a-01  v:roundrect 100 x 100, yellow, not stroked, v:imagedata embosscolor only, v:shadow emboss (the survey's form)
  p5a-02  the same without the v:imagedata (the control)
  p5a-03  v:rect 100 x 100, yellow, stroked, v:imagedata with no r:id and no shadow
  p5a-04  v:shape of Word's picture shapetype (75), 100 x 100, stroked="t", v:imagedata with no r:id

Each shape positioned at (180, 252) on the page, not wrapped, in L05; otherwise as build_phase4a.py (mode 12).

usage: build_phase5a.py <staging dir>"""
import hashlib, importlib.util, json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location('p4a', os.path.join(HERE, 'build_phase4a.py'))
a = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(a)

SET = 'cr086-phase5a'
STYLE = ('position:absolute;margin-left:180pt;margin-top:252pt;width:100pt;height:100pt;z-index:251659264;'
         'mso-position-horizontal-relative:page;mso-position-vertical-relative:page')
T75 = ('<v:shapetype id="_x0000_t75" coordsize="21600,21600" o:spt="75" o:preferrelative="t" path="m@4@5l@4@11@9@11@9@5xe" '
       'filled="f" stroked="f"><v:stroke joinstyle="miter"/><v:formulas><v:f eqn="if lineDrawn pixelLineWidth 0"/>'
       '<v:f eqn="sum @0 1 0"/><v:f eqn="sum 0 0 @1"/><v:f eqn="prod @2 1 2"/><v:f eqn="prod @3 21600 pixelWidth"/>'
       '<v:f eqn="prod @3 21600 pixelHeight"/><v:f eqn="sum @0 0 1"/><v:f eqn="prod @6 1 2"/><v:f eqn="prod @7 21600 pixelWidth"/>'
       '<v:f eqn="sum @8 21600 0"/><v:f eqn="prod @7 21600 pixelHeight"/><v:f eqn="sum @10 21600 0"/></v:formulas>'
       '<v:path o:extrusionok="f" gradientshapeok="t" o:connecttype="rect"/><o:lock v:ext="edit" aspectratio="t"/></v:shapetype>')
EMBOSS_DATA = '<v:imagedata embosscolor="shadow add(51)"/>'
EMBOSS_SHADOW = ('<v:shadow on="t" type="emboss" color="lineOrFill darken(153)" color2="shadow add(102)" '
                 'offset="-1pt,-1pt"/>')

def pict(xml):
    return lambda pid, n: f'<w:r>{a.RPR}<w:pict>{xml}</w:pict></w:r>'

def roundrect(inner):
    return (f'<v:roundrect id="Shape 1" o:spid="_x0000_s1026" style="{STYLE}" arcsize="10923f" fillcolor="#FFFF99" '
            f'stroked="f">{inner}</v:roundrect>')

PROBES = [
    a.Probe(1, 'L05: a v:roundrect, its v:imagedata only an embosscolor, an emboss shadow', 5,
            pict(roundrect(EMBOSS_DATA + EMBOSS_SHADOW))),
    a.Probe(2, 'L05: a v:roundrect with an emboss shadow, no v:imagedata (control)', 5, pict(roundrect(EMBOSS_SHADOW))),
    a.Probe(3, 'L05: a v:rect, stroked, its v:imagedata with no r:id', 5,
            pict(f'<v:rect id="Shape 1" o:spid="_x0000_s1026" style="{STYLE}" fillcolor="#FFFF99" strokeweight="1pt">'
                 f'<v:imagedata o:title=""/></v:rect>')),
    a.Probe(4, 'L05: a v:shape of type 75, stroked, its v:imagedata with no r:id', 5,
            pict(T75 + f'<v:shape id="Picture 1" o:spid="_x0000_s1026" type="#_x0000_t75" style="{STYLE}" stroked="t" '
                 f'strokeweight="1pt"><v:imagedata o:title=""/></v:shape>')),
]
for p in PROBES:
    p.pid = f'p5a-{p.n:02d}'

def main(staging):
    manifest = ['set\tfile\tprobe\tmode\twhere\tnote\n']
    sums, order = [], []
    for p in PROBES:
        name = p.pid
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        a.package(f, p)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': a.TIMEOUT, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SET}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{SET}\t{name}\t{p.pid}\t{p.mode}\t{p.where}\t{p.note}\n')
    open(os.path.join(HERE, 'probes-phase5a.tsv'), 'w', newline='').writelines(manifest)
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order)
    print(SET, len(order), 'files')

if __name__ == '__main__':
    main(*sys.argv[1:])
