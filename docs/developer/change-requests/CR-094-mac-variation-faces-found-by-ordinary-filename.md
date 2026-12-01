# CR-094: on macOS, a registered family's bold and italic faces found by the entry's ordinary filename

Status: DONE 2026-12-01, built in one pass with the fix, the test and the CHANGELOG line (Jason's brief: diagnose
ChartBoxFoTest's bold data label — the one failure ff30d8bb3 deliberately left — then fix the library or make the
test honest). Diagnosed as a library defect in `PhysicalFonts`, not a test premise: the bold face exists on the
classpath and every other link in the chain asks for it correctly (§1).

Owner: Jason Harrop. Fixed with Claude Fable 5 (in a Claude Opus 5 session).

## 0. Summary

`PhysicalFonts.getBoldForm`, `getItalicForm` and `getBoldItalicForm` resolve a face's variation through its
MicrosoftFonts.xml entry by filename. Each had the same macOS dead end:

```java
if (osName.startsWith("Mac")) {
    if (msFont.getBold().getMac()==null) { return null; }
    filename = msFont.getBold().getMac().toLowerCase();
} else {
    filename = msFont.getBold().getFilename().toLowerCase();
}
```

The `mac` attribute exists because an *installed Microsoft* font's file is named differently on macOS ("Arial
Bold.ttf" for arialbd.ttf). But a font from one of docx4j's font jars (docx4j-export-fo-fonts-crosextra, -croscore,
-liberation), or from a Linux package, keeps its distribution filename on every OS — and the registry gained
entries for exactly those families ("Carlito Regular", filename carlito-bold.ttf and no mac file; commit
1aedfe5f2, 2025-12-10). On a Mac the entry therefore *pre-empted* the `siblingFace` fallback (which only runs
when the registry has no entry, and which would have found "Carlito" + " Bold" by name) and then returned null:
the whole family lost its real bold, italic and bold-italic faces, there and only there.

Downstream, over the chart pathway (CR-037) where it was caught:

- `ChartFonts.font` → `Docx4jDrawFontManager.createAWTFont(…, bold=true, …)` → `resolved()` →
  `Mapper.getBoldForm("Calibri", Carlito Regular)` → null → the chart measured and drew the label with the
  *regular* file (AWT-derived logical bold), and `registerLastResortFallback` registered only Carlito Regular;
- `FopConfigUtil.addVariations` → `getBoldForm` → null → no `(Carlito, normal, bold)` entry in the FOP
  configuration, so the SVG's `font-weight="bold"` on family Carlito fell back to the regular face and the PDF's
  "4.3" was `Carlito-Regular` (ChartBoxFoTest.aChartsBoldTextLeavesItsRegularTextRegular, the failure);
- the document-text path likewise: a bold run in substituted Calibri took the simulate-style branch, FOP
  re-stroking the regular glyphs — ink bold, advances the regular face's (the 11–18 % narrow headings
  SubstituteFamilyFacesTest's javadoc records), and the PDF embedding no bold font.

### 0.1 Why it was invisible until now

Windows and Linux take the `getFilename()` branch, which matches the jars' files; a Windows machine with real
Calibri resolves through Calibri's own entry (mac attributes present). Only a Mac whose Calibri is substituted —
this machine — hits the dead end. The suite evidence: `SubstituteFamilyFacesTest.carlitoHasItsBoldFace` covered
exactly this, but Carlito is only on the classpath (jar fonts need `discoverJarFonts()`, which nothing in that
test's forked JVM called), so `assumeNotNull` skipped it here — a skipped check reading as a pass, the pattern
ff30d8bb3 was about.

## 1. Diagnosis evidence (macOS, 2026-12-01)

With the failing document (Word's bar chart, data labels bold, Calibri → Carlito):

- the SVG in the FO was already right: `'4.3'` under `g[font-weight=bold][font-family='Carlito','Calibri',sans-serif]`,
  and `'Category 1'` carried an explicit `font-weight=normal` — regular for the right reason, not by accident;
- `mapper.get("Calibri")` = Carlito Regular (crosextra jar), `mapper.getBoldForm("Calibri", pf)` = **null**,
  `PhysicalFonts.getBoldForm(pf)` = **null**, while `PhysicalFonts.getPhysicalFonts()` held "carlito bold" →
  Carlito-Bold.ttf — resolution, not declaration, drawing or chart property reading, is where the bold was lost;
- isolated probe, old vs fixed classes: old `bold=italic=boldItalic=null`; fixed, all three resolve to the jar's
  Carlito-Bold/-Italic/-BoldItalic.ttf. End-to-end after the fix: PDF `4.3 → EAAAAA+Carlito-Bold`,
  `Category 1 → Carlito-Regular`.

## 2. The fix

One private helper in `PhysicalFonts`, `registeredFace(macFilename, filename, pf, bold, italic)`, called by all
three getters in place of the per-OS branch: try the mac filename (where this is a Mac and the entry gives one),
then the entry's ordinary filename, then `siblingFace`. Behaviour changes only where the old code answered null
for a face that exists:

- Mac, entry without a mac filename: the ordinary filename now answers (the defect);
- Mac, mac filename given but that file not discovered: falls through to the ordinary filename, then sibling;
- any OS, registry filename not discovered: `siblingFace` as last resort, where it was null — `siblingFace` is
  exact name/file lookup ("a family which really has no such face still gets none", its contract since 17.1.0).

An installed Microsoft font on any OS resolves by the same filename as before; the generated FOP configuration is
unchanged wherever the old code found the face.

## 3. Tests

- `docx4j-core-tests` `org.docx4j.fonts.SubstituteFamilyFacesTest`: `installed()` now falls back to
  `PhysicalFonts.discoverJarFonts()` (the font jars are this module's dependencies), so `carlitoHasItsBoldFace`
  no longer skips anywhere — absence is the failure, on every OS — and it asserts the italic and bold-italic
  faces too. Fails before the fix on macOS (`Carlito bold was not found`), passes after.
- `docx4j-export-fo-tests` `ChartBoxFoTest.aChartsBoldTextLeavesItsRegularTextRegular` is the end-to-end
  regression, unchanged: the suite's one deliberate failure (ff30d8bb3) now passes.

Suite counts after the fix (macOS, 2026-12-01): docx4j-core-tests 2,934 / 0 failures; docx4j-export-fo-tests
1,187 / 0 failures; docx4j-chart-render 371 / 0 failures (6 skipped, the CR-037 gate's, as committed).

## 4. Sources

- `PhysicalFonts.getBoldForm/getItalicForm/getBoldItalicForm` (the three dead ends), `siblingFace` (17.1.0).
- MicrosoftFonts.xml "Carlito Regular"/crosextra entries: commit 1aedfe5f2 (2025-12-10).
- CR-037 phase 4 (the chart's late-fallback declaration this surfaced through); CR-093 (the sub-font fix beside
  it, measured neutral on this failure).
