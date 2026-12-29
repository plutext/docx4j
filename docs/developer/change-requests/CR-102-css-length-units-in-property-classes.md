# CR-102: CSS lengths in docx4j's property classes: every absolute unit read, and `line-height` given its rule

Status: DONE 2026-12-20, all phases: phase 0 §10, phase 1 §11 (688e30bd2), phase 2 the hand-off to docx4j-ImportXHTML
(§5), whose side is its own. ACCEPTED 2026-12-20 (Jason: "D5 (b); others as recommended"): D1 (a), D2 (a), D4 (c), D5
(b), D6 (a), D7 (a);
D3 (b) and em in `line-height` a length, after phase 0 (Jason: "re-opened decisions as now recommended") (§4, §10.3).
Proposed the same day (Jason: "draft the CR"), from docx4j-ImportXHTML's finding, sent under its CR-010 D3 (a) ("Send
them to the docx4j session as a finding, for a docx4j CR of its own"; Jason accepted that CR the same day: "CR-010
decisions as recommended"). Phase 0 found D4 to be at-least.

Owner: Jason Harrop. Drafted with Claude Opus 5.5.

## 0. Summary

`org.docx4j.model.properties` turns a CSS declaration into WordprocessingML: `PropertyFactory.createPropertyFromCssName`
hands a `CSSPrimitiveValue` to the property's class, which converts it. docx4j-ImportXHTML calls it for every CSS
property of every element it imports, in its docx and pptx converters (`XHTMLImporterImpl`, `XHTMLtoPPTX`).

Each length class reads only some of CSS's absolute units, each a different set. What happens to a unit it doesn't
read depends on the class:
- `font-size: 1cm`, `line-height: 18pt` and `letter-spacing: 1pc` are dropped.
- `margin-left: 1pc` and `margin-top: 1cm` are written as 0, which overrides the paragraph style's indent or spacing.

Reading the classes for this CR turned up three more defects:
- **`line-height` in an absolute unit is read as a multiple.** The class writes `w:spacing/@w:line` without a
  `w:lineRule`, and a missing rule means auto, in 240ths of a line. So `line-height: 0.25in` becomes 1.5 lines.
- **`em` has two meanings.** `font-size` takes 1em as the document's default size; the margins and `letter-spacing`
  take 16px.
- **Millimetres are converted with 0.0394 inches to the millimetre.**

This CR proposes:
- every absolute unit (in, cm, mm, pt, pc, px), read exactly in every length class, through one converter;
- `font-size` in % read against the document's default size, as its em already is;
- em outside `font-size` a fixed 12pt in every class, as Word's HTML import takes it, and rem the document's default
  size;
- an unread unit writes nothing rather than 0;
- `line-height` given the rule its unit means.

Whether that rule is exact or at least is what Word's own HTML import decides. Phase 0 measures it.

## 1. What happens today (docx4j 8dc4f5b03, VERSION_17_3_10)

The ImportXHTML session measured these through its importer, on docx4j 17.3.9 with openhtmltopdf 1.1.103 and 1.2.9,
with the same results on both (ImportXHTML's CR-010 §2.4, commit 5c5b643 on its VERSION_17_3_9). docx4j's session read
the classes at 8dc4f5b03. Units are `CSSPrimitiveValue`'s: % 2, em 3, ex 4, px 5, cm 6, mm 7, in 8, pt 9, pc 10. rem
reaches docx4j as openhtmltopdf's own code, 26, which W3C's interface doesn't define.

### 1.1 The six classes `PropertyFactory`'s CSS entry reaches

| Class | CSS property | Word's attribute | Reads | Doesn't read | An unread unit |
|---|---|---|---|---|---|
| `run.FontSize` | font-size | `w:sz` | keywords, px, em, ex, pt | %, in, cm, mm, pc, rem | dropped; ERROR "TODO FontSize Handle units" |
| `paragraph.LineSpacing` | line-height | `w:spacing/@w:line` | in, mm, %, `normal`, em, ex, number | pt, px, cm, pc | dropped; ERROR "No support for unit" |
| `paragraph.Indent` | margin-left | `w:ind/@w:left` | px, cm, mm, in, pt, em, ex | pc, % | **written as 0**; ERROR |
| `paragraph.SpaceBefore` | margin-top | `w:spacing/@w:before` | in, mm, pt, em, ex, px | cm, pc, % | **written as 0**; ERROR |
| `paragraph.SpaceAfter` | margin-bottom | `w:spacing/@w:after` | in, mm, pt, em, ex, px | cm, pc, % | **written as 0**; ERROR |
| `run.Spacing` | letter-spacing | `w:rPr/w:spacing/@w:val` | in, mm, pt, em, ex, px | cm, pc | dropped; ERROR |

A unitless number other than 0 is an error in a margin and in `letter-spacing`, as CSS says. In Indent and the two
spacings it is written as 0; in Spacing it is dropped.

### 1.2 Three table classes with the same shape

These are not reached through `PropertyFactory`'s CSS entry, and ImportXHTML builds `TrHeight` without CSS. But their
CSS constructors are public, and each writes 0 for a unit it doesn't read:
- `table.AbstractCellMargin` (the four `CellMargin*` classes): reads in, mm, %.
- `table.Indent`: reads in, mm, em, ex; not pt or px.
- `table.tr.TrHeight`: reads in, mm, pt, px; not em, which logs "please use an absolute unit", nor cm or pc.

### 1.3 `line-height`'s rule

`LineSpacing.set(PPr)` sets `w:line` and nothing else. ECMA-376 Part 1 §17.3.1.33 says a `w:line` without
`w:lineRule` is auto, in 240ths of a line. That is how Word reads it, and docx4j's PDF output too
(`XsltFOFunctions`: no rule is `STLineSpacingRule.AUTO`). The class converts every unit to twips, so:

- **%, em, ex and a unitless number** come out as multiples: 150% is 360, 1.5em is 360 (16px × 1.5 in twips), and
  1.5 is 360. That is the right reading: CSS makes each of them a multiple of the element's font size. The code's
  comment calls the unitless number rem, which it isn't; it is CSS's unitless `line-height`.
- **in and mm** come out wrong. `line-height: 0.25in` is 360 twips, read as 1.5 lines, not as 18pt. `line-height:
  10mm` is 567, read as 2.36 lines.
- **pt and px** aren't read at all (§1.1).

### 1.4 em

| Class | 1em | 1ex |
|---|---|---|
| `FontSize` | the document's default size (`FontSize.mediumHalfPts`, which ImportXHTML sets from the document's default `w:sz`, CR-085's document defaults) | half of it |
| `Indent`, `SpaceBefore`, `SpaceAfter`, `run.Spacing`, `table.Indent` | 16px, which is 12pt at `docx4j.DPI` 96 | 8px |
| `LineSpacing` | a multiple, 1em = 240, through 16px (§1.3) | 120 |

Every class has a TODO to use the element's font instead. A property class can't see the element's font, and
PropertyFactory doesn't pass it. So in a document whose default is 11pt, `font-size: 1em` is 11pt but `margin-left:
1em` is 12pt.

### 1.5 Conversions

- `UnitsOfMeasurement.mmToTwip` multiplies by 0.0394 inches to the millimetre, where 1/25.4 is 0.0393701. That is
  0.07% high: 100mm is 5674 twips, not 5669. Only these classes call it.
- There is no cm conversion; `Indent` reads cm as mm × 10.
- `FontSize` truncates px: `pxToTwip(px) / 10` in integers, so 15px (11.25pt) is 22 half-points. pt rounds.

## 2. What CSS says

CSS Values and Units Level 3 §6.2 fixes the absolute units against each other: 1in = 2.54cm = 25.4mm = 72pt = 6pc
= 96px. None needs layout, so each converts to twips exactly:

| Unit | Twips |
|---|---|
| in | × 1440 |
| cm | × 1440 / 2.54 |
| mm | × 1440 / 25.4 |
| pt | × 20 |
| pc | × 240 |
| px | × 15 |

px is 15 twips. As first built it was so at `docx4j.DPI`'s default of 96, and followed the property; since 29 December 2026
(Jason: "do the docx4j half of the css pixels fix"; proposed by ImportXHTML) a px is 1/96in whatever the property says, and
the property is only for a picture that states no size.

The relative units, by property:
- **`font-size`**: em, ex and % are relative to the parent's font size, and rem to the root's.
- **Margins and `letter-spacing`**: em is the element's own font size, and % is of the containing block's width. That
  width needs layout, and is out of scope (§8).
- **`line-height`**: a number, a %, or an em is a multiple of the element's font size. An absolute length is the
  line box's height (CSS 2.1 §10.8.1).

## 3. Proposal

### 3.1 One converter

`CssLength` in `org.docx4j.model.properties` turns a `CSSPrimitiveValue` into twips, or null for a unit it can't
read. It is public, since the classes are in three subpackages. Each length class (§1.1, and §1.2 under D1) calls it,
and keeps its own range check (CR-066 D5) and its own writing. `UnitsOfMeasurement.mmToTwip` becomes exact (D7). A
`cmToTwip` is added, and `FontSize` rounds px. As built, §11.

### 3.2 `font-size`

All the absolute units are read. % is read against the document's default size, as em is (D2), and so is rem (D5).

### 3.3 `line-height`

- **% and a unitless number**: written as now, as a multiple: 240 per 1, `w:lineRule` auto, written out.
- **An absolute length, em, ex and rem**: written in twips with `w:lineRule` at-least, as Word's HTML import writes
  them (D4, §10.1). em is 12pt and ex 6pt (§3.4); rem is the document's default size (D5).

### 3.4 em

Outside `font-size`, em is a fixed 12pt (240 twips) and ex 6pt in every class, `line-height` included, as Word's
HTML import takes them (D3 (b), §10.3). They no longer go through 16px and `docx4j.DPI`. In `font-size`, em and ex
stay the document's default size and half of it, as % is (D2). rem is the default size in every class (D5).

rem reaches docx4j as openhtmltopdf's code 26, which W3C's `CSSPrimitiveValue` doesn't define. The converter names it
in a constant of its own, with openhtmltopdf's name (`CSS_REMS`), since docx4j-core doesn't depend on openhtmltopdf.

### 3.5 An unread unit

Nothing is written, and one WARN is logged (D6). `Indent`, `SpaceBefore`, `SpaceAfter` and the table classes stop
writing 0. A unitless 0 stays 0.

### 3.6 Unchanged

- The other direction, docx to CSS (`getCssProperty`, `setXslFO`).
- The property classes' WordprocessingML constructors.
- openhtmltopdf's codes 27 to 32 (ch, vw, vh, vmin, vmax, calc). They need layout, and ImportXHTML resolves them to
  points before docx4j sees them (its CR-010 D2 (a)).

## 4. Decisions

- **D1. Which classes.**
  - (a) The six `PropertyFactory` reaches, and the three table classes, through the one converter.
  - (b) The six only.

  Recommended: (a). The table classes are public, and they write 0 for the same units. **Decided: (a).**
- **D2. `font-size` in %.**
  - (a) Of the document's default size, as em.
  - (b) Left unread.

  Recommended: (a). CSS takes it from the parent, which a property class can't see. The default is the same
  approximation em already makes. **Decided: (a).**
- **D3. em and ex in margins, `letter-spacing` and `table.Indent`.**
  - (a) The document's default size, and half of it for ex, as `font-size` has them.
  - (b) 16px and 8px, as now.

  Recommended: (a). One meaning of em. It changes what an em margin gives: 1em is 11pt in a document whose default is
  11pt, not 12pt. The element's own size, which CSS means, is out of reach here. ImportXHTML could resolve em to
  points itself when it knows the element's computed size. **Decided: (a). Reopened by phase 0 (§10.3): Word's
  import takes em here as a fixed 12pt, which is (b).** **Decided again after phase 0: (b), as a fixed 12pt and 6pt
  rather than 16px and 8px (Jason: "re-opened decisions as now recommended").**
- **D4. `line-height` in an absolute unit.**
  - (a) `w:lineRule` exact. CSS's line box is that height; Word clips what is taller.
  - (b) atLeast. Word grows a line round taller content.
  - (c) Whichever phase 0 finds that Word's own HTML import writes.

  Recommended: (c), with (a) if Word's import can't be measured. **Decided: (c), which phase 0 found to be
  at-least (§10.1).**
- **D5. rem (openhtmltopdf's 26).**
  - (a) ImportXHTML resolves it to points, as it does 27 to 32, since it knows the root's size. docx4j keeps to W3C's
    unit types.
  - (b) docx4j reads 26 as rem against the document's default size.

  Recommended at drafting: (a), as 26 isn't a W3C code and another implementation of the interface could use it for
  something else. **Decided: (b)** (Jason: "in practice, there won't be another implementation of the interface"). The
  one implementation docx4j receives is ImportXHTML's `DomCssValueAdaptor`, which passes openhtmltopdf's codes
  through, and 26 is rem in openhtmltopdf 1.1.103 and 1.2.9 alike. ImportXHTML's `CssLengths` already takes rem in
  `calc()` as the document's default size for `font-size`, so a plain `1rem` and `calc(1rem)` come to agree. What (b)
  gives up is the root's own size where a page sets it (`html { font-size: 62.5% }`); ImportXHTML can still resolve
  that before docx4j sees it (§8).
- **D6. An unread unit.**
  - (a) Nothing written, with one WARN.
  - (b) As now: 0 in the margins, dropped elsewhere.

  Recommended: (a). A 0 overrides the style. **Decided: (a).**
- **D7. Exact conversions.**
  - (a) `mmToTwip` by 1440/25.4, a `cmToTwip`, and `FontSize` rounding px.
  - (b) As now.

  Recommended: (a). Only the property classes call `mmToTwip`, and 100mm moves by 5 twips. **Decided: (a).**

## 5. Phases

- **Phase 0: Word's HTML import** (D4, and a check on D2, D3 and D5). Through the Word bridge, whose save jobs take
  an `.html` input (ImportXHTML's round cr010-r1, 20 December 2026): open purpose-built `.html` files in Word and
  save them as docx. The cases:
  - `line-height` in pt, in, mm, %, a unitless number, em and rem;
  - `font-size` in %, em, rem and cm, under a parent with a size of its own;
  - `margin-left` and `margin-top` in em and rem on a paragraph whose font-size is set;
  - rem again under `html { font-size: 62.5% }`.

  Read the `w:spacing`, `w:ind` and `w:sz` Word writes.
- **Phase 1: docx4j.** The converter and the classes (§3), as D1 to D7 decide. The tests (§6). CHANGELOG.
- **Phase 2: hand-offs.**
  - ImportXHTML: D4, D5 and D6 change what its `line-height`s, its rem lengths and its unread units give, and its
    tests may move. Its `CssLengths` takes em outside `font-size` as 12pt, as docx4j does under D3 (b). Its rem
    outside `font-size`, 12pt today, follows docx4j to the document's default size (D5), so a length comes out the
    same inside `calc()` and outside.
  - ImportXHTML's `line-height` from `calc()`: it passes every one to `LineSpacing` in inches, read today as a
    multiple (§1.3). After phase 1 em, ex, rem and the absolute units are lengths with at-least (§3.3), and so is a
    `calc()` with any of them in it. Only a `calc()` of % and numbers alone would become a length where the same
    plain value stays a multiple, so ImportXHTML passes that as a %, which `LineSpacing` reads as a multiple now and
    after phase 1 (ImportXHTML's finding, 20 December 2026, narrowed by the em ruling). Nothing changes in docx4j for
    this.
  - Timing (Jason, 20 December 2026, through ImportXHTML): ImportXHTML 17.3.9 ships its CR-010 against docx4j 17.3.9,
    with `CssLengths`' em still 12pt. A later ImportXHTML release, against docx4j 17.3.10, takes this hand-off. The
    same release resolves % margins and padding against the containing block (its CR-010 D6 follow-up), so a % margin
    from ImportXHTML stops reaching `Indent`, `SpaceBefore` and `SpaceAfter`; D6 (a) still covers their other
    callers.
  - ImportXHTML's `PPrCleanser` drops a paragraph's `w:line` where it equals its style's, without comparing
    `w:lineRule`. With nothing else in `w:spacing`, an at-least height equal to the style's auto line would become
    the style's auto. It should compare the rule too (found in phase 1).
  - The portfolio's registry.

## 6. Tests

`CssLengthUnitsTest` in docx4j-core-tests, with a `CSSPrimitiveValue` stub, as `CssLengthRangeWarnTest` has:
- Every unit against every class, written or not, with its twips. 1in, 2.54cm, 25.4mm, 72pt, 6pc and 96px each give
  1440 in every class that takes a length.
- `font-size` %, em, ex and rem against a set `mediumHalfPts`. rem in every other class against it too. em and ex
  in every other class 240 and 120 twips per 1, whatever `mediumHalfPts` and `docx4j.DPI`.
- `line-height`: % and a number as multiples (auto); em, ex, rem and the absolute units as lengths with at-least, as
  phase 0 measured them.
- An unread unit writes nothing: no `w:ind` and no `w:spacing`.
- `ParagraphSpacingPropertiesTest`'s and `CssLengthRangeWarnTest`'s present cases kept.

## 7. Risks

- **D4, the em ruling and D6 change output for input that works today.** A `line-height` in em, ex, in or mm, read
  today as a multiple, becomes a height with at-least: `line-height: 1.5em` goes from 1.5 lines to at least 18pt, and
  `0.25in` from 1.5 lines to at least 18pt. A margin in an unread unit stops overriding its style. Both are what the CR is for, but an ImportXHTML user comparing
  old and new output will see them. The CHANGELOG says so.
- **D4 (a) clips.** An exact rule cuts what is taller than the line, an inline picture among it. Phase 0 is there so
  the rule is Word's, not a guess.
- **`mmToTwip`.** No caller outside `model.properties`, checked at 8dc4f5b03.
- **D5 names openhtmltopdf's 26 without depending on it.** A renumbering in openhtmltopdf would make docx4j misread
  it. It is the same in 1.1.103 and 1.2.9, and a test pins docx4j's constant.

## 8. Out of scope

- % in margins and `letter-spacing`: it needs the containing block's width.
- The element's own font size for em: it needs the cascade, which ImportXHTML has and a property class doesn't.
- The root's own font size for rem, where a page sets it: ImportXHTML has it, and can resolve rem to points before
  docx4j sees it.
- openhtmltopdf's 27 to 32.
- `text-indent` and the other CSS properties that `PropertyFactory` doesn't map.
- The docx-to-CSS direction.

## 9. Sources

- docx4j-ImportXHTML's CR-010, `docs/change-requests/CR-010-openhtmltopdf-1.2.9.md` §2.4 (5c5b643, VERSION_17_3_9).
  Its probe is `~/claude-scratch-archive/docx4j-ImportXHTML/ohtp-1.2.9-bump-2026-12-20/src/LengthUnitsProbe.java`,
  with outputs `prototype/units-1.1.103.txt` and `units-1.2.9.txt`.
- The classes at docx4j 8dc4f5b03:
  - `run/FontSize.java`, `paragraph/LineSpacing.java`, `paragraph/Indent.java`, `paragraph/SpaceBefore.java`,
    `paragraph/SpaceAfter.java`, `run/Spacing.java`;
  - `table/AbstractCellMargin.java`, `table/Indent.java`, `table/tr/TrHeight.java`;
  - `UnitsOfMeasurement`.
- ECMA-376 Part 1 §17.3.1.33 (`w:spacing`: a missing `w:lineRule` is auto).
- CSS Values and Units Module Level 3 §6.2 (absolute lengths). CSS 2.1 §10.8.1 (`line-height`) and §15.7
  (`font-size`).

## 10. Phase 0: Word's HTML import, 20 December 2026

Two rounds through the Word bridge (958f35f), Word 16.0.20326.20440, every open silent:
- **cr102-p0**, 11:48 AEDT: `cr102-units.html` (60 cases) and `cr102-rem625.html` (9 cases under
  `html { font-size: 62.5% }`). Jason approved it at the VM, and ruled that built `.html` save inputs go under his
  standing word from then on.
- **cr102-p0-r2**, 11:55: `cr102-normal11.html`, with Word's own `p.MsoNormal` class at 11pt as its HTML export writes
  it (the save's Normal style is `w:sz` 22), and `cr102-body11.html`, with the body at 11pt.

The files are purpose-built, written by the session's scripts, and aren't in the repository. Read from Word's saves:
document.xml and styles.xml. In each, Word's Normal style is 12pt unless the round sets it, and `w:docDefaults` is
empty.

### 10.1 `line-height`

| CSS | Word writes |
|---|---|
| 18pt, 0.25in, 24px (on 11pt and on 20pt text) | `w:line` 360, at-least |
| 10mm, 1cm | 567, at-least |
| 2pc | 480, at-least |
| 150% (on 11pt and on 20pt text) | 360, auto |
| 1.5em (on 11pt and 20pt text; with Normal at 11pt; with the body at 11pt) | 360, at-least |
| 1.5ex | 180, at-least |
| 1.5, `normal` | nothing |
| 1.5rem | nothing |
| 18pt with Word's `mso-line-height-rule: exactly`, or `at-least` | 360 exact, or 360 at-least |
| 12pt round a 30pt run | 240, at-least |

So D4 (c) is at-least.

### 10.2 `font-size`

- %, em and ex are of the parent, as CSS says. In a 20pt `div`, 150% and 1.5em are 30pt, and 1.5ex is 15pt. With the
  body at 11pt, 150% and 1.5em are 16.5pt. With nothing set they are 18pt: Word's base is 12pt. Word's `p.MsoNormal`
  at 11pt doesn't move that base; 150% is still 18pt.
- Absolute units are exact, rounded to the half-point: 1cm is `w:sz` 57, 5mm 28, 0.25in 36, 20px 30, 1pc 24.
  11.25pt is 23.
- rem is ignored: the size is inherited (20pt in the `div`, 12pt outside it, 7.5pt under the 62.5% root).
- `medium` is 13.5pt.

### 10.3 em outside `font-size`, reopened

- `margin-left`, `margin-top` and `margin-bottom` at 2em are 480 twips, which is 24pt. That holds on 11pt and on 20pt
  text, with the body at 11pt, with Word's Normal at 11pt, and under the 62.5% root. 2ex is 240. `letter-spacing:
  0.1em` is 24 twips (1.2pt), on 11pt text and with the body or Normal at 11pt.
- So Word takes em outside `font-size` as a fixed 12pt, and ex as 6pt. That isn't the element's size (as CSS says),
  the body's, the root's, or the Normal style's. It is docx4j's em today: 16px, which is 12pt at `docx4j.DPI` 96. That
  is D3 (b). D3 (a) gives the document's default size, which is 11pt in most documents.
- In `line-height`, Word takes em and ex as lengths with D4's rule (§10.1), where §3.3 keeps them as multiples.
  docx4j today writes the same `w:line` for 1.5em (360) with no rule, so it is read as 1.5 lines.

Both were for Jason:
- D3: (a), as decided, or (b), as Word does it.
- em and ex in `line-height`: a multiple, as §3.3 said, or a length with at-least, as Word writes it.

Jason, the same day: "re-opened decisions as now recommended". D3 is (b), as a fixed 12pt and 6pt; em and ex in
`line-height` are lengths with at-least. §3.3, §3.4, §5 and §6 follow.

### 10.4 The rest

- Absolute units in margins and `letter-spacing` are exact: 1pc is 240, 1cm and 10mm 567, 0.5in 720, 24px 360, 1mm
  and 0.1cm 57, 1pt 20, 2px 30. That is D7 (a).
- Word ignores rem everywhere: margins, `letter-spacing`, `line-height` and `font-size`. So Word's import gives D5 (b)
  nothing to compare against; it rests on CSS.
- `margin-left: 10%` is 1190 twips, 10% of the page's width (A4, 11906), not the text's. Out of scope (§8).
- Word drops a unitless `line-height`. docx4j's multiple stays, since it is what CSS means.

## 11. Phase 1: docx4j, 20 December 2026

- **`CssLength`**, in `org.docx4j.model.properties`. It is public, since the classes are in three subpackages.
  - `twips(value, cssName)`: a length outside `font-size`.
  - `absoluteTwips`: the absolute units.
  - `CSS_REMS` (26); `EM_TWIPS` (240) and `EX_TWIPS` (120).
  - `defaultHalfPoints()`: `FontSize.mediumHalfPts`, else 22.
  - `unread()`: the one WARN.
  - `number()`: asks for the value's own unit, since ImportXHTML's adaptor ignores the unit asked for.
- **The classes:**
  - `FontSize`: the absolute units are exact, rounded to the half-point; px is no longer truncated. em, rem and % are
    of the default size, and ex is half of it. The keywords are unchanged.
  - `LineSpacing`: a % or a number is a multiple, with `w:lineRule` auto; a length is written with at-least.
    `getLineRule()` is new. It is null from the WordprocessingML constructor, which writes no rule, as before.
    `getCssProperty` and `setXslFO` give a height for a length.
  - Paragraph `Indent`, `SpaceBefore`, `SpaceAfter`, run `Spacing` and table `Indent` go through `CssLength`. For a
    unit they don't read, `set()` writes nothing. `Indent.getTwip`, which ImportXHTML sums paddings with, gives 0 for
    one, after the WARN.
  - `AbstractCellMargin`: its % stays 240 to 100%; every other unit goes through `CssLength`. It read only in and mm
    before. The four `CellMargin` classes write nothing for an unread unit.
  - `TrHeight` has no CSS constructor: it is commented out. So §1.2 was wrong about it, and D1 has nothing to change
    there. Its default height stays 284 twips, 5mm by the old `mmToTwip`, so ImportXHTML's rows don't move.
- **`UnitsOfMeasurement`:** `mmToTwip` is exact, and `cmToTwip` is new. `mmToTwip`'s only callers are the property
  classes and `TrHeight`'s default, which is now pinned.
- **Tests:**
  - `CssLengthUnitsTest`, 10 tests: §6, and phase 0's measurements as cases.
  - `CssLengthRangeWarnTest`'s 1000mm cell margin is now 56693; it was 56736 by the old `mmToTwip`.
- **Suites, all passing:**
  - docx4j-core-tests: 3,622 run, 0 failures, 0 errors, 53 skipped.
  - docx4j-export-fo-tests: 1,478 run, 0 failures, 0 errors, 4 skipped.
  - docx4j-export-fo 216, docx4j-chart-render 371 and docx4j-markdown 185 run, none failing.
- **CHANGELOG:** 17.3.10, "CSS lengths".
