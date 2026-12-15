# CR-085: Word's defaults where a package states none (no styles part, or no `w:rPrDefault` / `w:pPrDefault`)

Status: ACCEPTED 2026-12-13 (Jason: "CR-085 remaining decisions as recommended. commit then implement"); D1 (a),
D2 per element (phase 0's round), D3 (c), D4 (a), D5 (a). Phase 0 DONE 2026-12-13 (round word-defaults-2 on Word for
Windows and for Mac, §1; the load survey's count, §4). Phase 1 DONE 2026-12-13 (Jason: "implement CR-085"; §5: the
rule, every reader, D3 (c), tests; core-tests and export-fo-tests pass; gate x732/x733 PASS, CR-083's probes
re-rendered). Phase 1b (style fallbacks, §5) DONE 2026-12-13, gate x734/x735 PASS. Phase 2 (hand-offs) in progress. Proposed 2026-11-15 (Jason:
"close 7b, commit, then Order a fix CR for Word's defaults"). From CR-083 phase 7
findings §5.3 and §9, and the Enterprise fidelity register's cause `word-defaults-without-docdefaults`. Word's side was
measured the same day by the round word-defaults (16 probes, docx4j 8793bc7d1). D1 to D5 (§6) decided. Phases in §5.

## 0. Summary

A package can leave Word's document defaults unstated in three ways: it has no styles part; its styles part has no
`w:docDefaults`; or its `w:docDefaults` has no `w:rPrDefault` or no `w:pPrDefault`. Word then sets the text in its own
new-document defaults: the theme's minor font at 12 pt, 8 pt after, line 278 auto (1.16). Where the elements are
present but empty, Word uses the standard's defaults instead: Times New Roman at 10 pt, single, no spacing.

docx4j gives neither answer for the absent forms, and it gives three different wrong answers depending on the path:

- PDF, no styles part: 11 pt, 10 pt after, 1.15, from docx4j's own `styles.xml` resource (Word 2010's defaults);
- PDF, a styles part without the elements: Times New Roman 10, no spacing, single;
- HTML, a styles part without the elements: Times New Roman 10 with 10 pt after at 1.15 (`StyleTree`'s fallback
  strings).

Only the present-but-empty form and the stated controls come out as Word draws them.

This CR makes "absent" mean Word's defaults, in one place that every path reads. "Present but empty" stays as it is.

No fidelity corpus is affected. Their basis is Word's re-save, which always writes full `w:docDefaults`. The documents
that are affected come from other producers, and CR-083's own probes are among them.

## 1. What Word does (measured)

Word 365 (2608, 16.0.20326.20318) on the word-bridge VM, round word-defaults, read 2026-11-15
(`docx4j-layout-fidelity/tools/word_defaults_probes.py`, `word-defaults.tsv`, read by `read_word_defaults.py`). Each
probe is one page of paragraphs with no properties of their own, and the round ran silent. The full table is in the
register's cause entry. In summary:

| Form | Probes | Word |
|---|---|---|
| no styles part (theme 2023, theme 2013, no theme; mode 12 or 15; with or without a settings part) | wdd01-06 | the minor font, 12 pt, after 8.02, pitch 16.96 |
| a styles part without `w:docDefaults`, under each of those themes and modes | wdd07-10 | the same |
| an empty `w:styles` | wdd11 | the same |
| an empty `w:docDefaults` | wdd12 | the same |
| a Normal style with nothing in it, and no `w:docDefaults` | wdd14 | the same |
| `<w:rPrDefault><w:rPr/></w:rPrDefault><w:pPrDefault><w:pPr/></w:pPrDefault>` | wdd13 | Times New Roman 10.08 (as drawn), after 0, pitch 11.54 |
| control: Word 365's defaults stated | wdd15 | as the absent forms, within 0.27 pt and with the same line breaks |
| control: the standard's defaults stated | wdd16 | as wdd13, identical |

- **The face comes from the theme**: Aptos under the 2023 theme, Calibri under the 2013 theme. With no theme part the
  face is Aptos, and Word's save adds the 2023 Office Theme.
- **Neither the compatibility mode nor the settings part changed the result where they were varied**: mode 12
  against 15 and no settings part were tried under the 2023 theme only (wdd04, wdd05, wdd10). With no theme part
  only mode 15 (wdd03, wdd09) and no settings part (wdd06) were tried; no theme at mode 12 or 14 (Word 2007/2010
  documents, whose own theme fonts were Calibri and Cambria) was not measured then, nor the 2013 theme at mode 12
  (corrected 2026-12-13, Jason: "are we sure compatibility mode does not change that?"). Word for Mac drew the
  bench's two no-theme documents in Aptos (convert_1000 97ec0fecd2, 1c41ab317c), both compatibility mode 16.
  **Word for Mac, the follow-up round** (2026-12-13, Jason: "set up the 4 small probes"; word_defaults_probes.py set
  word-defaults-modes, wdd17 to wdd21, Word for Mac 16.115.3, `~/claude-scratch-archive/docx4j/wdd-modes-mac/`): no
  theme part gives Aptos at modes 11, 12 and 14, every baseline identical to the mode-15 control wdd21 (86.66, 111.62,
  136.58 ...); the 2013 theme at mode 12 gives Calibri. On the Mac the theme decides the face and the mode does not.
  **Word for Windows agrees** (bridge round word-defaults-modes, 2026-12-13 14:48-14:50, Word 16.0.20326.20440,
  all 7 jobs silent; `~/claude-scratch-archive/docx4j/word-defaults-modes-results/`): no theme part gives Aptos at
  modes 11, 12 and 14, baselines identical to the mode-15 control (86.68, 111.64, 136.63 ...); the 2013 theme at mode
  12 gives Calibri. Every re-save writes rFonts minorHAnsi/minorEastAsia/minorBidi and adds a theme whose minor font
  is Aptos (Calibri for wdd20). So the rule holds on both Words: the theme decides the face, the mode does not, and
  no theme part means the 2023 theme's Aptos.
- **What Word's save writes for an absent form** is the defaults it applied, as `w:docDefaults`:
  - rFonts `minorHAnsi` / `minorEastAsia` / `minorBidi`;
  - `w:kern` 2, `w:sz` 24, `w:szCs` 24;
  - the installation's `w:lang`;
  - `w14:ligatures` standardContextual;
  - after 160, line 278 auto;
  - an empty Normal style.

  The control wdd15 states the same, less the ligatures, and Word draws it the same.
- **Earlier measurements agree.** Where an `rPrDefault` states fonts but no size, Word sets 10 pt (CR-015 probe P6
  `styles-no-size-anywhere`). Where it names no font, Word sets Times New Roman (CR-016 probe P6 `fonts-missing-slots`
  (a)). Both were probes with a `w:rPrDefault` present.
- **A table's cell margins with no styles part** (seen on the way, 2026-11-29, in CR-089's Word rounds cr043-d1,
  cr089-w1 and cr089-w2, whose inputs are the bridge's three-part package: no styles part, no theme, no settings).
  Where neither the table nor the cell gives a left or right margin, Word's save writes `w:tblCellMar` `w:left` 10
  and `w:right` 10 (and `w:top` and `w:bottom` 0) and a `w:tblInd` of 10, and its PDF puts the text 0.72 pt inside
  the 0.5 pt border: 10 twips and half the border. This holds on cr089-w2's c03 (the left side; c01's right side
  1.04) and on every probe of cr043-d1 and cr089-w1 (one-cell tables, the cell's text at 57.14 against the border's
  56.42). It is neither the built-in Normal Table's 108 nor the 0 of a table whose style chain doesn't reach Normal
  Table in a package that has a styles part (CR-015 probe `styles-table-default`, the text at the border). Not
  measured: a styles part with no table style at all; why 10.
- **Measured in phase 0** (round word-defaults-2, wdd22 to wdd36, 2026-12-13; Jason: "implement CR-085"). Word for
  Windows (16.0.20326.20440, bridge 15:07-15:13, 15 jobs and the two controls silent;
  `~/claude-scratch-archive/docx4j/word-defaults-2-results/`) and Word for Mac (16.115.3,
  `~/claude-scratch-archive/docx4j/wdd2-mac/`) agree on every probe within 0.03 pt. Every probe also has a header
  and a footer of one paragraph with no properties, and a bordered table giving no cell margin.
  - **The rule is per element (D2).** An absent `w:pPrDefault` gives after 160 and line 278 auto under a present
    `w:rPrDefault` (wdd22: Times New Roman 10.08, pitch 13.32, after 7.8). An absent `w:rPrDefault` gives Word's run
    defaults under a present `w:pPrDefault` (wdd23: Aptos 12, pitch 14.65, after 0). Word's re-save writes each
    element's own defaults: the standard's run with Word's paragraph for wdd22, Word's run with `<w:pPrDefault/>`
    for wdd23.
  - **Present means the element is there, whatever it holds.** `<w:rPrDefault/>` and `<w:pPrDefault/>` with no
    child, alone or together, are as an empty `w:rPr` / `w:pPr`: the standard's defaults (wdd24 to wdd26, identical to
    wdd13). This matters: `<w:pPrDefault/>` is a form Word itself writes, in 1,125,791 of the survey's documents
    (§4). An `rPrDefault` stating only `w:lang` is present too: Times New Roman 10 (wdd27).
  - **A Normal style applies over Word's defaults as over stated ones.** Its size alone gives Aptos 14 (13.92 in the PDF,
    on the 0.24 pt grid) with Word's spacing (wdd28); its spacing alone gives Aptos 12 single with no spacing (wdd29).
  - **Theme references with no theme part are Aptos** on this build, both Words (wdd30 at 12 pt; wdd31, no size, Aptos
    10.08 with Word's paragraph defaults, its `w:pPrDefault` being absent). CR-016 P6 (b)'s Calibri was an earlier
    build. So the minor theme font with no theme part resolves as the 2023 theme's.
  - **Headers and footers take the same defaults as the body**, form by form (header baseline 46.58 under Aptos 12,
    44.66 under Times New Roman 10.08).
  - **A table's cell margins.** Where the styles part has no table style, under every form, Word's save writes
    `w:tblCellMar` `w:left` 10 and `w:right` 10 and no `w:tblInd`, and the text is 0.74 pt inside the 0.5 pt border
    (wdd22 to wdd34; wdd01 to wdd16 likewise). A default table style named Normal Table gives 108 whether it states
    nothing (wdd35) or 108 (wdd36), text at 77.78, and the save writes no `w:tblCellMar` on the table: Word's built-in
    Normal Table by name, as `PropertyResolver` has it. So the 10 twips stand in only where the package has no table
    style named Normal Table. (CR-089's rounds also saw `w:tblInd` 10; this round's tables, at the margin, have none.)
  - **Still unmeasured, and left so:** whether the values come from the installation's Normal template (D5 (a)).
  - **Three style rules, measured 2026-12-13** (Jason: "measure this please", of the first; rounds normal-default,
    wnd01 to wnd10, `word_defaults_probes.py`, on Word for Windows and for Mac, which agree within 0.03 pt; and
    style-fallbacks, wcs01 to wcs08 and wps01 to wps05, `word_style_probes.py`, on Word for Mac and, the same day, on
    Word for Windows, `~/claude-scratch-archive/docx4j/style-fallbacks-results/`, which agrees on every probe within
    0.02 pt; the numbers below are the Mac's). Built in phase 1b (§5).
    - **The default paragraph style.** Where no paragraph style is marked `w:default="1"` (`w:default="0"` is not
      marked), it is the paragraph style whose `w:name` is Normal, whatever its id, unless that style is
      `w:customStyle="1"`; else there is none. Arial 14, the Normal's, on wnd01, 03, 05 (name Normal, id BodyCopy),
      07 (another style first), 09 (`w:default="0"`) and 10 (mode 12); the defaults' Times New Roman 10 on wnd02
      (custom) and wnd04 (id Normal, name Body Copy); a marked default wins (wnd06, Georgia 12).
    - **The built-in Normal Table** is a table style named "Normal Table" that isn't `w:customStyle="1"`: it gives
      108 whatever it states (wcs01, wcs04 with `w:customStyle="0"`, wcs06: the cell's text at 77.76). A custom
      style of that name applies as written, as the default (wcs02 stating 0: 72.48; wcs03 stating 300: 87.36) or
      named by the table (wcs05: 72.48), as "Table Normal" does (wcs07). And the 10 twips are not only for a package
      with no table style: wps04 has one, neither the default nor Normal Table, its table names none, and the text
      is at 72.72. So they apply where the table names no style and the package has no default table style and no
      built-in Normal Table.
    - **A `w:pStyle` naming a style that isn't a paragraph style** gives the default paragraph style: a character
      style (wps01), one linked to a paragraph style (wps02), a missing style (wps03), a table style (wps04), each
      Arial 14, the Normal's. Naming the paragraph style applies it (wps05, Courier New 16 italic).
    - Seen, not built: at mode 12 with the 10 twip margins, Word has the cell's text at 72.5 (wnd10) where docx4j
      has it at 72.0, the below-15 table being set out by its left cell margin.
  - **Unmeasured: East Asian and complex-script runs with no theme part.** The probes are Latin only. Word's re-save
    of wdd17 adds an "Office Theme" whose minor latin is Aptos, whose ea and cs typefaces are empty, and which lists
    per-script fonts (Jpan 游明朝, Hans 等线, Arab Arial ...); which face Word draws for such a run was not measured
    (raised by the portfolio, 2026-12-13, from core-ts's check: its resolver answers minorEastAsia and minorBidi with
    nothing there). docx4j takes them from its default theme (`docx4j.fonts.defaultTheme`), unchanged by this CR.
  - **Measured since, and built (2026-12-14): East Asian and right-to-left runs take the Office theme's per-script
    faces with no theme part, as with one.** core-ts's Word check 85 (its CR-039 §4.1; Word 16.0.20326.20440,
    Windows): ten packages with no styles part, five with no theme part and five with the 2023 Office theme, under
    `w:themeFontLang` none, ja-JP + ar-SA, zh-CN + he-IL, ko-KR, zh-TW. The fonts of Word's PDFs are the same themeless
    as themed, script by script: Yu Mincho, DengXian, Malgun Gothic, PMingLiU for the East Asian language; Arial for
    Arabic and Hebrew (`w:rtl` runs) under ar-SA or he-IL, Times New Roman with no bidi language; and with no East
    Asian language, the installation's (Yu Mincho there; that Word's save writes ja-JP). docx4j answered only the Latin
    slots of a themeless package (`RunFontSelector.themeFont`), so minorEastAsia and minorBidi were nothing and the
    run fell to a fallback face. Now: all four slots of both fonts from the bundled theme, by the document's
    `w:themeFontLang`; with no East Asian language, `docx4j.fonts.defaultEastAsiaLanguage` (ja-JP unless set; empty
    for the old behaviour), in a package with a theme part too (85f); a complex-script run (`w:rtl` or `w:cs`) whose
    theme reference names no face is set in Times New Roman, where it was dispatched by range in its ascii font; and
    the theme's 游明朝, 游ゴシック and 等线 are known by their English names. `ThemelessScriptFontsTest` builds the
    ten probes and holds Word's faces, on both FO pathways. Not measured: Arabic or Hebrew text in a run with neither
    `w:rtl` nor `w:cs` under these defaults (docx4j: the ascii font, from CR-016's fonts-hebrew-no-cs), and Thai
    (Word drew Leelawadee UI in all ten, the theme's Cordia New in none). Also docx4j's reading, not measured (core-ts,
    2026-12-15, against check 85): a `w:cs` run without `w:rtl` set in Times New Roman (check 85's right-to-left
    paragraphs had `w:bidi` and `w:rtl` only, never `w:cs`); and the ja-JP default, which is one installation's (its
    save wrote `w:eastAsia="ja-JP"`; another may differ, which `docx4j.fonts.defaultEastAsiaLanguage` allows for).

## 2. What docx4j does (faf743a5a, the corpus font set)

| Form | PDF (`PropertyResolver`) | HTML (`StyleTree`) |
|---|---|---|
| no styles part | the minor font, 11 pt, after 10, pitch 15.44 | the minor font, 11 pt, after 10 pt, 115% |
| a styles part without the elements (wdd07-12, wdd14) | Times New Roman 10, after 0, pitch 11.5 | Times New Roman 10, after 10 pt, 115% |
| present but empty (wdd13) | as Word, within 0.04 pt | as Word |
| the controls (wdd15, wdd16) | as Word, within 0.03 pt | as Word |

The disagreement has three sources in the code:

- **`DocumentPart.getStyleDefinitionsPart(true)`.** For a package with no styles part, this adds docx4j's resource
  `org/docx4j/openpackaging/parts/WordprocessingML/styles.xml` to the package, so rendering changes the package. The
  resource states Word 2010's defaults (minorHAnsi, `w:sz` 22, after 200, line 276), so a docx saved after a render
  opens in Word at 11 pt with 10 pt after, where it opened at 12 pt with 8 pt after before. `createPackage` uses the
  same resource. `PropertyResolver.overDefaultStyles` (17.3.6, REQ-204) reads the resource too, but adds nothing.
- **`PropertyResolver.init`.** An absent element gives an empty `PPr` and `RPr`, which is the same as present but
  empty. Where nothing states a size, it then makes 10 pt explicit, and `RunFontSelector.defaultFontOf` falls back to
  Times New Roman.
- **`StyleTree.createVirtualStylesForDocDefaults`.** An absent element takes `StyleDefinitionsPart.docDefaultsString`,
  `rPrDefaultsString` and `pPrDefaultsString`. These state 10 pt and en-US, with after 200 and line 276. That is Word
  2010's paragraph spacing under the standard's size and font, which no Word draws.

**Table cell margins.** `PropertyResolver.getEffectiveTableStyle` puts Word's built-in Normal Table (108 twips left
and right, 0 top and bottom) under a table wherever the document has no default table style, a package with no styles
part included (`builtInTableNormalUnderlies`). On cr089-w2's inputs docx4j draws the text 5.65 pt inside the border
on a side the probe gives no margin, where Word draws it 0.72 pt inside (§1). `DocumentPart.getStyleDefinitionsPart(true)`'s
added part, whose Normal Table states 108, gives the same.

Other code reads `w:rPrDefault` directly:

- `MainDocumentPart`'s fonts in use takes the defaults' rFonts. With the defaults absent it counts no default face, so
  Aptos isn't offered to FOP.
- `WordArtText` looks for effects in the defaults; absent means none, which is right.
- The language readers (`FieldContext.documentLanguage`, `AbstractFldSimpleWriter.documentLanguage`,
  `BindingTraverserXSLT.documentDefaultLanguage`) give null where the defaults state no language. D4 covers them.

## 3. The change

- **One rule, in one place.** A new method, on `StyleDefinitionsPart` or a small class in `org.docx4j.model.styles`,
  gives the effective document defaults. Its name and placement are settled in phase 1. The rule:
  - an absent `w:rPrDefault` takes Word's run defaults: the minor theme fonts, `w:kern` 2, `w:sz` 24, `w:szCs` 24,
    and the language as D4 decides;
  - an absent `w:pPrDefault` takes Word's paragraph defaults: after 160, line 278 auto;
  - an absent or empty `w:docDefaults`, an empty `w:styles`, and no styles part all count as absent;
  - present but empty keeps the standard's, as now: 10 pt made explicit, and Times New Roman where no font is named.

  The grain of the rule (per element or as one) waits on phase 0 (D2). With no theme part, Word's run defaults give
  Aptos, as Word does (wdd03, wdd06, wdd09).
- **Every reader takes it:**
  - `PropertyResolver.init`;
  - `StyleTree.createVirtualStylesForDocDefaults`. `StyleDefinitionsPart`'s three strings are deprecated and kept,
    since they are public;
  - `MainDocumentPart`'s fonts in use;
  - `RunFontSelector.getDefaultFont`, through the resolver.
- **A package with no styles part** (D3, decided (c)): rendered through the reader's resolver
  (`MainDocumentPart.getPropertyResolverAddingNothing`, over docx4j's default styles held apart, 17.3.6), with the rule
  above applied there, and nothing added to the package. A render no longer gives the package a styles part, so a save
  afterwards writes what the caller loaded (REQ-204; the portfolio's repair policy, tier 1: read as Word reads). Callers
  that relied on the part appearing after a render must now add it themselves: a behaviour change, so a CHANGELOG
  "Behaviour changes" entry when built.
- **Out of scope:**
  - `createPackage`'s defaults. A new package states Word 2010's defaults explicitly, so Word and docx4j already agree
    on it; whether it should carry Word 365's instead is a product decision of its own;
  - the language of fields where the defaults state none (D4 (a)).

## 4. Population

- **Fidelity corpora: none.** Their basis is Word's re-save, which writes full `w:docDefaults`.
- **CR-083's probes:** wa, wb, we, wg and wv have no styles part, and wb82 has a styles part without `w:docDefaults`.
  Their WordArt is placed by its own properties, so CR-083's numbers shouldn't move. Their body text will, and phase 1
  renders them again to check this.
- **The load survey** (counted in phase 0, 2026-12-13, all 256 shards, 3,242,806 documents; producer from
  `docProps/app.xml`; counts and sha256s only, `~/claude-scratch-archive/docx4j/cr085-survey/`):

  | Form | Documents | Producers (most) | Theme part |
  |---|---|---|---|
  | no styles part | 6,588 | none named (6,460); Apache POI 93 | none in 6,538 |
  | a styles part without `w:docDefaults` | 15,448 | none named (14,026); Google Docs 374, Word 370, Aspose 200, LibreOffice | none |
  | an empty `w:styles` | 736 | none named | none |
  | `w:rPrDefault` absent, `w:pPrDefault` present | 152 | КонсультантПлюс (148) | none in 151 |
  | `w:pPrDefault` absent, `w:rPrDefault` present | 52,680 | PHPWord 39,028; WPS Office; JUST Note | 52,276 |
  | (present) `<w:pPrDefault/>` with no child | 1,125,791 | Word (1,009,491), Word for Mac, Outlook | - |

  The rule moves about 75,600 documents (2.3%), most of them PHPWord's, which gain after 8 pt and 1.16 lines. No
  `w:docDefaults` with no child was seen.

## 5. Phases

- **Phase 0: what's left of Word's rule, and the count.**
  - Build a Word round, word-defaults-2, with `word_defaults_probes.py` extended for §1's unmeasured forms:
    - one element present and the other absent, both ways;
    - an element with no child;
    - an `rPrDefault` stating only `w:lang`;
    - a Normal style stating a size or spacing over absent defaults;
    - theme references in the defaults with no theme part;
    - a header, a footer and a table cell under each absent form;
    - a bordered table giving no cell margin, under no styles part (§1's 10 twips, seen on CR-089's rounds) and
      under a styles part with no table style, and with no Normal Table: the `w:tblCellMar` and `w:tblInd` Word's
      save writes, and the text's inset in its PDF.
  - Count the absent forms in the load survey.
  - Gate: every form in §1 has a measured rule, and the count is recorded. **Met 2026-12-13** (§1, §4).
- **Phase 1: the rule built** (§3, as D1 to D4 decide).
  - Tests: each probe form's resolved `w:rPr` and `w:pPr` through `PropertyResolver` and `StyleTree`. The PDF and HTML
    of wdd01 to wdd16, and of phase 0's round, within 0.3 pt of Word's numbers. These are purpose-built probes, so
    Word's numbers can be test constants.
  - Existing tests whose fixtures lack `w:docDefaults` and expect 10 pt will change. Each is read and changed where it
    tested the old fallback, and is otherwise given its own `w:docDefaults`.
  - Render CR-083's probe sets again (inkcmp, cmpall), expecting no WordArt to move.
  - Full suites: core-tests, export-fo-tests, chart-render.
  - A fidelity gate against the current baseline, expecting 0 movers.
  - Per CLAUDE.md this is widely shared code (`PropertyResolver`, `StyleTree`), so it is built or reviewed by Fable.
  - **Built 2026-12-13** (Fable; Jason: "implement CR-085"), commits ab4ea1dfa, bcd226ab7, 9a4eba48d, 77d96dad5.
    - **The gate** (r7910, fork r139, against x728/x729, the class set before this CR): x730/x731 had 0 movers in the
      four fidelity corpora and the probes, events equal, but four of the neurotic bench's originals lost text (below,
      "A package with no default paragraph style"). After the fix, **x732/x733 PASS**: the four corpora, the probes,
      the bench's re-saves and its commented set unchanged (x733's 14_en-GB_tbl_11875 scores where x729 timed out at
      load, as before); the bench's originals, which are other producers' files and the population this CR is for,
      22 changed and none down: 7cbc814bd0, 2c8278c511, 1424386e9b and d212c7eab7 to 1.0 (d212c7eab7, PHPWord, 0.64),
      fca2e2d2fb 0.94 to 0.99, 97ec0fecd2 0.38 to 0.45 (back to Word's 4 pages), 07b195a037, 1c41ab317c, 16e531d5a8,
      851f0db23f, 37d8f80c24 and 7546c69e4c up 0.01 to 0.07, the rest within the scorer's rounding; the 311-page
      af2ea13761 now scores (0.89) where it timed out. The four that had lost text have their words again, within 1% of Word's within 1% (16e531d5a8 1,444 against
      1,448).
    - **CR-083's probes** (84 WordArt probe files, 81 with no styles part; rendered before and after on r7910, read
      against Word's PDFs by ink at 36 dpi with phase 7's `inkcmp.py`): 1,535 of 1,598 pages closer to Word, 60 the
      same, 3 lower by 0.02 to 0.03 (wb82 p23, wb90 p14, wb80 p21); pages under half cover 63 to 38, wb82's labels'
      pages 0.3 to 1.0. The WordArt drawn didn't move; the labels did, now in Aptos 12 as Word sets them.
    - **The rule** is `org.docx4j.model.styles.DocumentDefaults` (docx4j-core): `of(DocDefaults)`, `of(Styles)`,
      `of(StyleDefinitionsPart)`, each taking null for "none"; `getRPr()` and `getPPr()` give copies of what is stated, or
      `wordRunDefaults()` / `wordParagraphDefaults()` where the element is absent; `statesRunDefaults()` and
      `statesParagraphDefaults()` say which. `MainDocumentPart.getDocumentDefaults()` gives it for the package. Nothing
      is made explicit there: the 10 pt of a present `w:rPr` with no size stays with the readers, as before.
    - **The readers.** `PropertyResolver.init` takes its `documentDefaultRPr` and `documentDefaultPPr` from it (Word's
      12 pt counts as a stated size for the table-style size exception, which is not measured). `StyleTree`'s
      `createVirtualStylesForDocDefaults` takes them too, as copies, so it no longer writes the explicit `w:sz` 20
      into the styles part; `StyleDefinitionsPart.docDefaultsString`, `rPrDefaultsString` and `pPrDefaultsString` are
      deprecated and unread. `MainDocumentPart.fontsInUse()` counts the effective defaults' fonts, so Aptos (or the
      theme's minor font) is offered to the mapper where the run defaults are absent. `RunFontSelector.getDefaultFont`
      already read the resolver's defaults; with no theme part its minor font is Aptos, by
      `docx4j.fonts.defaultTheme` (2023 unless set), which needed no change. The comment balloons' text font
      (`BalloonOverlays`) reads the rule too.
    - **D3 (c).** `MainDocumentPart.getPropertyResolver()` no longer adds a styles part: where the package has none
      it gives `getPropertyResolverAddingNothing()`'s resolver, which is over
      `MainDocumentPart.getDefaultStylesHeldApart()` (the `styles.xml` resource's styles without its `w:docDefaults`,
      one per main document part, not in the package), so the absent rule applies and Word 2010's defaults are gone
      from this path. `MainDocumentPart.getStylesForReading()` gives the package's styles part or the one held apart,
      never null; `getStyleTree()`, `getStylesInUse()`, `fontsInUse()`, both HTML writers' default-style lookups
      (`XsltHTMLFunctions`), `XsltFOFunctions`, `StyleRefMarkers`, `ListsToContentControls`,
      `ParagraphStylesInTableFix`, `TouchingTables`, `FixedTableGrids` and `HiddenMarkJoin` read through it. The public
      constructor `new PropertyResolver(pkg)` still adds docx4j's default styles part (it is the editor's route, and
      states Word 2010's defaults, as `createPackage` does). Editors in this repository that need the part now ask
      for it first with `getStyleDefinitionsPart(true)`: `MainDocumentPart.createStyledParagraphOfText`,
      `BindingTraverserXSLT`'s XHTML import, `BindingHyperlinkResolver.activateHyperlinkStyle`, and docx4j-markdown's
      `ImportStyles`. **Activating a style is an edit, and adds the part** (review, 2026-12-13):
      `PropertyResolver.activateStyle(String)` and `activateStyle(Style)`, on the resolver over the styles held apart,
      add docx4j's default styles part to the package (`getStyleDefinitionsPart(true)`) and activate through the
      package's resolver, which is then a new one over that part (`packagesResolverForAnEdit()`), so an editor outside
      this repository that calls `getPropertyResolver().activateStyle(..)` on a package with no styles part has its
      style saved, as before 17.3.9; the in-repo calls above are then belt and braces. A reader's own style (the
      synthetic styles `ParagraphStylesInTableFix` gives the working copy) goes through
      `activateStyleForReading(Style)`, into the styles the resolver is over, and adds nothing.
      `MainDocumentPart.getStyleTree()` remembers which styles its cached tree was built over and makes the tree
      again once the package has a styles part. One consequence of D4 (a) on this path: a package with no styles part used to be
      rendered with the added part's `w:lang` (en-US), and now has no default language, so the language readers
      (§2) take their own fallbacks.
    - **Tests.** Fixtures: the three rounds' 36 probes, as `word_defaults_probes.py` writes them, in
      `docx4j-core-tests/src/test/resources/word-defaults/` (11 of them also in docx4j-export-fo-tests).
      `org.docx4j.model.styles.DocumentDefaultsTest` (core-tests): each probe's resolved size, spacing and face
      through `DocumentDefaults`, `PropertyResolver`, `StyleTree` and the fonts in use; an HTML render (both writers)
      of a package with no styles part is 12 pt and leaves it without one, a save included; an editor's styled
      paragraph still gets its styles part, and a style activated through the resolver adds the part and is saved
      (`activatingAStyleAddsTheStylesPart`). `org.docx4j.convert.out.fo.WordDefaultsPdfTest` (export-fo-tests): the
      PDF of the main forms (absent, per element, childless, the controls, a header) against Word's numbers, size and
      space after within 0.3 pt, the line pitch within 0.3 pt (16.97 against Word's 16.96; 13.32 against 13.32; 11.50
      against 11.54), and no styles part added. The HTML is tested for its 12 pt and its package, not measured
      against Word: its CSS gives 278 as `line-height: 115%`, the percentage being cut to a whole number as it was
      for 276.
    - **A table's cell margins** (§1's last measured bullet; a commit of its own). Where the package has no table
      style at all, or no styles part, `PropertyResolver.getEffectiveTableStyle` puts 10 twips left and right under a
      table (`WORD_CELL_MARGIN_WITHOUT_TABLE_STYLES_TWIPS`, `withoutTableStyles()`, decided by
      `packageHasNoTableStyle()`, which sees a table style added later) where it put the built-in Normal Table's
      108; top, bottom and `w:tblInd` stay 0. Every other case is as before: a style named Normal Table gives 108,
      and so does a package that has table styles but no default one (not measured). Tests:
      `DocumentDefaultsTest.cellMarginsWithoutATableStyle` (all 36 probes) and `aTableStyleAddedLaterIsSeen`;
      `WordDefaultsPdfTest` holds the first cell's text to Word's x, 72.75 against 72.74 with no table style and
      77.65 against 77.78 under Normal Table (wdd35).
    - **A package with no default paragraph style** (found by the parent session's bench run, 2026-12-13: four
      documents of one producer lost four fifths of their words). `PropertyResolver.paragraphStyleGivesWay` asked
      `getEffectiveRPr(String)` what a paragraph with no style at all resolves to, and for a null id that threw
      `NullPointerException` from `logMissing` (a null into a concurrent set), which lost the paragraph on the FO
      visitor's route. It is reached only where the table style formats text, the size exception applies (a mode
      below 15; these documents state their mode outside `w:compat`, where it isn't read) and the document defaults
      state a size. That defect is older than this CR (a stated `w:sz` 22 lost the same text, by code this CR left alone); Word's 12 pt
      standing in for an absent `w:rPrDefault` brought these documents to it. Fixed: no style resolves to the document
      defaults there, and `logMissing` takes a null. `org.docx4j.convert.out.fo.NoDefaultParagraphStyleFoTest`
      (export-fo-tests) renders one body under six styles forms (Normal not the default with no, empty and
      size-stating `w:docDefaults`; no paragraph style; Normal the default; no styles part) at modes 12 and 15 to FO
      by both routes, to PDF and to HTML, and holds every paragraph's text. Phase 1's own tests missed it because no
      probe of the Word rounds has a table style, and the suite's fixtures built in code are mode 15. Not built,
      being unmeasured: Word seems to take a style whose id or name is Normal as the default where none is marked
      (it drew these paragraphs in their Normal's face); `PropertyResolver` has no such rule, though the FO and HTML
      block writers have long fallen back to the id "Normal" for a paragraph's block where no default is marked.
    - **Existing tests changed:** one. `ReadLeavesThePackageTest.theResolverAsBeforeStillAddsIt` held
      `getPropertyResolver()` to adding the styles part, which is what D3 (c) ends; it is now
      `thePackagesResolverAddsNothingEither`, and checks that the part is added when asked for and by the public
      constructor. No test's fixture lacked `w:docDefaults` and expected 10 pt.
- **Phase 1b: style fallbacks** (Jason, 2026-12-13: "start no sectPr page size, and PropertyResolver ignoring
  w:customStyle, then move on to w:pStyle naming a character style falls back to Normal"). §1's three style rules,
  built 2026-12-13 (Fable). The page size of a body with no `w:sectPr` needed nothing: CR-089 measured it, and
  `docx4j.PageSize` has it.
  - **The default paragraph style** is decided in `StyleDefinitionsPart.getDefaultParagraphStyle()`, by the new
    static `defaultParagraphStyleOf(Collection<Style>)`: the marked one, else the paragraph style named Normal that
    isn't custom (then, as before and unmeasured, one named "Default" or of id "style0"). A read: nothing is marked
    in the part. `PropertyResolver.init` takes its `defaultParagraphStyleId` from it, as before; `StyleTree.init`
    uses the same rule where it is given no default (it looked for the id Normal). The FO and HTML block writers
    (`XsltFOFunctions.createBlock`, `XsltHTMLFunctions.createBlock`) no longer put the id "Normal" on a paragraph
    where the package has no default paragraph style: they ask the resolver (`paragraphStyleIdFor`), and with no
    default the paragraph has no style, its HTML class the document defaults' alone. Before: Times New Roman 10 on
    wnd01, 05, 07, 09 and 10, and Aptos 12 on wnd03.
  - **The built-in Normal Table** is `PropertyResolver.isBuiltInNormalTable(Style)` (public, static): the name, and
    not custom. `getEffectiveTableStyle`, the table style chains and `ParagraphStylesInTableFix` (which leaves a
    built-in default table style's paragraphs alone) decide by it. The 10 twips (`withoutTableStyles()`) now apply
    where the table resolves to no style and the package has no built-in Normal Table
    (`packageHasNoBuiltInNormalTable()`, which replaces phase 1's `packageHasNoTableStyle()`), or no styles part.
    Unchanged, and unmeasured: a table naming no style, with no default table style, in a package that does hold a
    built-in Normal Table, keeps 108. Before: 108 on wcs02, wcs03, wcs05 and wps04.
  - **A `w:pStyle` naming no paragraph style** is the default paragraph style: `PropertyResolver`'s
    `existingParagraphStyle` checks the style's type (a style with no `w:type` is a paragraph style), so every
    resolution of a paragraph's style takes it, and the new public `paragraphStyleIdFor(String)` gives the answer to
    the block writers. Logged once per id. Before: a character style's run properties were applied (wps01, wps02:
    Georgia 18 bold) and a table style stood in for Normal (wps04: Times New Roman 10).
  - **Tests.** The 23 probes are fixtures beside the word-defaults ones, in core-tests and export-fo-tests.
    `org.docx4j.model.styles.StyleFallbacksTest` (core-tests): the default paragraph style's id, face and size per
    wnd probe through the styles part, the resolver and the style tree, and the HTML class of an unstyled paragraph
    by both writers; the cell margins of every wcs and wps probe; `isBuiltInNormalTable`; each wps probe's resolved
    style, face, size, bold and italic. `org.docx4j.convert.out.fo.StyleFallbacksPdfTest` (export-fo-tests): each
    probe's PDF against Word, size and the first cell's x within 0.3 pt (72.75 against 72.74; 77.65 against 77.76;
    72.5 against 72.48; 87.25 against 87.36), the face by kind. Changed:
    `DocumentDefaultsTest.aTableStyleAddedLaterIsSeen` held a table naming no style to 108 once the package gained
    any table style, which was unmeasured and is what wps04 contradicts; it now holds 10 after a style that is
    neither the default nor Normal Table, and 108 after one named Normal Table. `NoDefaultParagraphStyleFoTest`'s
    "Normal not the default" forms now resolve to Normal by its name; its "no paragraph style" form still has no
    default.
  - The Windows round of style-fallbacks landed as this was finished, and agrees with the Mac's (77.78, 72.5,
    87.38, 72.74 for the cell's text; the same faces and sizes); the tests' constants for those probes are the Mac's.
  - **Gate** (r7910, fork r139, class set fs76 = 83795c2a8, against x728/x729, before this CR): **x734/x735 PASS.** The
    four fidelity corpora, the probes, the bench's re-saves, its commented set and the CR-100 probes unchanged, events
    equal (x735's 11875 scores where x729 timed out, as at x733). The bench's originals against phase 1's x732: 32
    changed, none down; the four Segoe UI documents of phase 1's gate up again (97ec0fecd2 0.45 to 0.55, 07b195a037
    0.51 to 0.58, 1c41ab317c 0.38 to 0.47, 16e531d5a8 0.34 to 0.37), bfca1179b6 0.92 to 0.98, 8cd372b814 0.94 to 0.98,
    52545bbf00 0.90 to 0.95.
- **Phase 2: hand-offs and CHANGELOG.**
  - The TypeScript and Python ports take docx4j as their oracle; the rule and the probe forms go to them through the
    portfolio.
  - docx4j-ImportXHTML may read the document defaults (`StyleTree`'s comment says the explicit 10 pt is for it). It
    is checked, and its session is told.
  - A CHANGELOG entry.

## 6. Decisions for Jason

- **D1. Which Word's defaults.** Word 2007 and 2010 used Calibri 11 with 10 pt after at 1.15 (docx4j's resource). Word
  2013 to 2021 used Calibri 11 with 8 pt after at 1.08. Word 365 uses the theme's minor font (Aptos) at 12 pt with 8 pt
  after at 1.16. The same file therefore looks different in each Word.
  - (a) Word 365's, as measured. **Recommended**: the fidelity work's basis is Word 365.
  - (b) A property choosing the Word version, with Word 365 as the default. More to test, for files that are rare.
  - **Decided 2026-12-13: (a)** (Jason, 2026-12-13: "CR-085 remaining decisions as recommended").
- **D2. The rule's grain.** Per element (an absent `w:rPrDefault` gives Word's run defaults even where `w:pPrDefault`
  is present), or for the pair as one. **Recommended: decide from phase 0's round** and build what Word does; per
  element is the working assumption.
  - **Decided 2026-12-13: as recommended** (Jason, 2026-12-13: "CR-085 remaining decisions as recommended"): phase 0's round decides; per element until then.
  - **Settled by phase 0: per element** (word-defaults-2, both Words, §1).
- **D3. A loaded package with no styles part, at render.**
  - (a) Add the resource's styles without its `w:docDefaults`, so the rule applies and a later save keeps Word's look.
    (Recommended at first.)
  - (b) Add a part stating Word 365's defaults. This pins Word 365's look into the saved file, which an older Word
    would otherwise have drawn its own way.
  - (c) Render through the reader's resolver and add nothing (REQ-204's route). The package then no longer gains a
    styles part on render, which callers may rely on.
  - **Decided 2026-12-13: (c)** (Jason: "follow REQ-204 strictly now"), after checking D3 against the portfolio's
    `docs/repair_policy_across_ports.md`: a package with no styles part is tier 1 there (Word opens it silently), read
    as Word reads, and REQ-204 has a reader never modify the package it reads. (a) fitted the policy's save rule but
    still changed the package on render.
  - (d) As now (Word 2010's defaults, written into the package).
- **D4. The language of the defaults.** Word applies, and saves, the installation's `w:lang`.
  - (a) Leave the language unstated, as now, so each language reader keeps its own fallback. **Recommended**: the
    language isn't part of the layout measured.
  - (b) en-US, as `StyleDefinitionsPart`'s strings have it.
  - (c) The JVM's locale.
  - **Decided 2026-12-13: (a)** (Jason, 2026-12-13: "CR-085 remaining decisions as recommended").
- **D5. The Normal template question.** It is unmeasured whether Word's values are the installation's Normal
  template's or built in. Measuring it means changing the VM's Normal template for a round and restoring it.
  - (a) Don't measure. docx4j targets Word 365 as installed, and the CR records that a customised Normal template may
    differ. **Recommended.**
  - (b) Measure it, with the template restored after.
  - **Decided 2026-12-13: (a)** (Jason, 2026-12-13: "CR-085 remaining decisions as recommended").

## 7. Risks

- **Tests and callers that rely on the old fallback.** Fixtures built without `w:docDefaults` will resolve to 12 pt
  where they resolved to 10 pt. Phase 1 reads each one that changes. A caller that measured text on such a package (a
  TOC's page numbers, a table's widths) gets Word's numbers, which is the point, but the numbers do change.
- **The ports, and perhaps ImportXHTML,** follow docx4j and move with it; phase 2 hands the rule over.
- **The Word version.** D1 (a) fixes docx4j to Word 365. A user comparing with Word 2016 sees 12 pt where Word 2016
  draws 11.
- **Fonts.** Aptos (Akasia in the corpus font set) is the face for the absent forms with the 2023 theme or no theme. An
  installation without it falls back as for any missing face, which the fonts-in-use change makes visible.

## 8. Effort

Phase 0 one day, the Word round included. Phase 1 one to two days. Phase 2 half a day.
