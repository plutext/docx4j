# CR-085: Word's defaults where a package states none (no styles part, or no `w:rPrDefault` / `w:pPrDefault`)

Status: ACCEPTED 2026-12-13 (Jason: "CR-085 remaining decisions as recommended. commit then implement"); D1 (a),
D2 from phase 0's round (per element the working assumption), D3 (c), D4 (a), D5 (a). Proposed 2026-11-15 (Jason:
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
- **Not yet measured:**
  - whether `w:rPrDefault` and `w:pPrDefault` decide separately, one present and the other absent (wdd13 had both);
  - `<w:rPrDefault/>` with no `w:rPr` child, and likewise `<w:pPrDefault/>`;
  - an absent `w:rPrDefault` under a Normal style that states a size or spacing;
  - whether a theme reference in the defaults with no theme part is still Calibri on this build. CR-016 P6 (b)
    measured Calibri on an earlier build, but wdd03, wdd06 and wdd09, which state nothing, are Aptos;
  - headers, footers and table cells with the defaults absent (phase 4b of CR-083 saw a header's line pitch 0.48 pt
    off in a package without a styles part);
  - whether the values come from the installation's Normal template or are Word's built-in values (D5).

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
- **The load survey:** both forms are uncounted. Phase 0 counts them in the shards that are home (00 to 5d, 1,190,081
  kept documents), by producer where `docProps/app.xml` names one. Only counts and sha256s are kept.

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
  - Gate: every form in §1 has a measured rule, and the count is recorded.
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
