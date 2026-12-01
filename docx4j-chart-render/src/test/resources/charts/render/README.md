# Chart render oracle (CR-037)

Office's drawings of the render probes, as numbers, so that the renderer's gates (CR-037 phases
1, 2 and 4) run in the build without the Office share (review A3).  Made 2026-10-12: the probes by
docx4j (`org.docx4j.fidelity.corpus.ChartRenderProbes`, `ChartCreator`, seeded; no customer
content), drawn by Excel, Word and PowerPoint (Microsoft 365, build 16.0.20430) on the Windows VM
(`docx4j-layout-fidelity/tools/office-chart-render-probes.ps1`, Jason's runs), read on Linux and
copied here by `chart_score.py fixtures`.  Sets R1 to R10 (phase 0), R11 to R13 (phase 1: the
value axis's unit against its length; the category labels as the room for them shrinks; how far
labels turned 45 degrees push the plot), R14 (phase 2, run 2026-10-13: what the other types add,
eleven sweeps, and 67 of Excel's own CR-036 charts copied as xlsx alone, `p1-*` and `p6-*`), R15 (phase 4,
run 2026-10-13: what the settings and the data add, 95 probes, and 39 of Excel's own charts copied as
xlsx alone: CR-036's P2 settings, P6's axis titles, data labels and number formats on every type,
`p2-*`, `p6-*`, and CR-035's chart with a series filtered out, `c35-filtered`), R16 (phase 4, run
2026-10-13: where a pie's labels go outside it and at best fit, 75 probes: one label on a small
slice turned round the pie, label sizes, slice widths, the pie's shrink at other chart shapes), R17
(phase 4, run 2026-10-13: where a pie's label goes inside its slice at best fit, 83 probes, one
thing changed at a time: the slice's width, the label's width and size, the angle, one swept across
heights with the labels read at each).
`ChartRenderFixturesTest` checks the set; `ChartRenderGateTest` is the renderer's gate against it,
`ChartSweepTest` its gate against the sweeps.

**The gate needs Office's own faces.** Office drew the oracle in Calibri (8,003 of the dumps' font
entries), Aptos Narrow (280) and Aptos (198), and docx4j ships none of them — they are Microsoft's,
so they are never committed. Supply them to `ChartRenderGateTest` with
`-Dcharts.fonts=<folder of .ttf>`; its static initialiser registers every `.ttf` in the folder for
the JVM, which is why it wants running as `-Dtest=ChartRenderGateTest`, so that no other test class
sees the faces. Without them the gate **skips, and prints why** (`ChartRenderGateTest.ORACLE_FACES`,
`missingOracleFaces()`): the renderer lays the chart out the same either way, but each string is
measured in whatever face stands in, so its box is a fraction of a point out and the miss reads as
the renderer's. Measured on macOS 2026-12-01 with the metric-compatible substitutes alone (Carlito
for Calibri, nothing for Aptos): nine probes outside tolerance — `r1-column-clustered-no-txpr`,
five of R10's, `r10-pie-style-258`, `r15-labels-boxed`, `r15-title-runs` — titles 0.69 to 1.93pt
wider than Office's and data labels 0.36 to 0.71pt, each box still on Office's own centre.
`ChartSweepTest` is unaffected on such a machine (its sweeps' tolerance absorbs the difference).
Run with Office's faces (Calibri 6.23 and Aptos 2.01 from the Word VM; Linux, 2026-12-01), the gate
found a renderer defect the substitute had hidden. A text style's ascent was Java's, read from the
font's `hhea` table, where Office reads `OS/2` (`org.docx4j.fonts.VerticalMetrics`). In Calibri
the two differ by 0.2 em, which put the text of nearly every Calibri probe 1.7 to 2.9pt from
Office's; Carlito's agree. Fixed, the gate passes with the faces, `r1-pie.pptx` and
`r1-doughnut.pptx` open (their title 0.78pt wider than PowerPoint's, cause not found).  (Phase 0 put it in docx4j-core-tests; phase 1 moved it here,
beside the renderer it is the oracle of.)

| Path | What it is |
|---|---|
| `probes.tsv` | the probes: name, set (R1 to R14, CR-037 section 4.1), size in points, hosts, theme (2013 or 2023; empty: the file's own), the Excel gallery style R10 applied, where the chart sits on the PDF page (docx, pptx), what the probe asks, and for a swept probe its sweep (`width:120:660:3`: widths 120 to 660pt by 3) |
| `probes/<name>.xlsx` | the chart as docx4j made it, beside its data, in the probe's theme (the docx's theme part copied in) |
| `probes/<name>-styled.xlsx` | R10: Excel's save of it once its gallery style was applied |
| `probes/<name>.pptx` | R1: PowerPoint's chart of the type, as docx4j made it (PowerPoint's template: no title, text 4/3 larger) |
| `excel-layout/<name>.json` | Excel's layout of the chart (its object model): chart area, plot area and its inside, title, legend and its entries and keys, each axis (bounds, unit, labels' orientation, spacing, format, font), each point's box, a pie's `PieSliceLocation`s, data labels' text and boxes; nulls dropped, numbers to 0.001 |
| `excel-layout/<name>.sweep.json` | a swept probe: Excel resized the chart through its sweep, the first size again at the end, and read at each size the plot's inside and each axis (bounds, unit, labels' orientation and spacing, box); R17's also the first series' data labels (box, and its slice's centre and arc middle) |
| `powerpoint-layout/<name>.json` | PowerPoint's, for the pptx |
| `word-pdf/<name>.json` | `chart_trace.py`'s reading of Word's PDF of the probe's docx: each line of text (string, font, size, colour, baseline, centre) and each path (colour, box, each subpath's box and vertices), in points from the chart's top left |
| `powerpoint-pdf/<name>.json` | the same of PowerPoint's PDF of the pptx |
| `office/` | Office's own charts (CR-036's oracles, copied from docx4j-core-tests `charts/authoring`, phase 2): `p3-<type>.docx` Word's *Insert Chart*, `p4-<type>.pptx` PowerPoint's, with Word's and PowerPoint's PDFs read by `chart_trace.py` (`word-pdf/`, `powerpoint-pdf/`; the chart at 36,72 and 100,100 on the page); `office.tsv` lists them.  No layout dump: the gate compares the drawing alone |

Reading the dumps (measured on all of them, CR-037 section 11):

- Office reports a chart's elements (plot area, titles, legend, axes, data labels) from an origin
  4pt inside the chart's box; points from that origin in Excel, but from the box itself in Word
  and PowerPoint.  `chart_score.py` (`ORIGIN`) applies it.  Excel's `ChartArea` is 5pt narrower
  and shorter than the chart; `chartObject` is the size the probe was drawn at.
- With that, Excel's layout and Word's are the same numbers, so Excel's stands for both (each
  probe's docx holds the same chart as its xlsx, but for what the host adds; the docx are on the
  share).
- `font.size` (from `TextFrame2`) mostly reads 18 for a legend or data labels whatever their
  size; `font.size2` (`Font.Size`) is right.
- The series' own properties (name, fill, values, line, markers) are missing from R1 to R10's
  dumps (a variable shadowed in the script, fixed before R11); each point's are there.
- Word draws category labels turned 45 degrees as glyph outlines, not text (filled paths in the
  labels' colour in `word-pdf/`); turned 90 degrees, as text.
- A blank point's box in Excel is nonsense (far off the chart); a pie's point box spans its
  radii's ends and the centre, not its arc (use `slice`: 1 and 3 the radii's outer ends, 2 the
  arc's middle, 5 the centre, 4 and 6 the radii's middles, 7 to 9 a doughnut's inner points).

Beside this folder, `charts/waterfall.xlsx` (a copy of docx4j-core-tests' CR-035 fixture: Excel's
waterfall, a chartex chart) is for `ChartImagesTest`: the open renderer doesn't draw chartex, and
says so.  `office/`'s documents are also phase 3's gate of the outputs (CR-037 section 11;
`docx4j-layout-fidelity/tools/chart_outputs.py`): each through docx4j's PDF or SVG-in-HTML, against
the same Office PDFs.

The docx, Word's and PowerPoint's PDFs, Excel's PNGs (720 × 420 at 432 × 252pt; Excel's own charts
600 × 361 at 360 × 216) and the full baseline (`baseline.tsv`) are on the share,
`Office 2016/office_charts/cr037`.
