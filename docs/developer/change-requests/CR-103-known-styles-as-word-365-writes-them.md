# CR-103: KnownStyles.xml and the default styles.xml as Word 365 writes them, with the list definitions their list styles need

Status: DONE 2026-12-23, all phases (phase 4, the hand-off, §9). ACCEPTED 2026-12-23 (Jason: "D5 as recommended", the
last open decision). D1-D4 decided by Jason on
2026-12-22 (§4), answering four questions in docx4j-76 after round ks3; D6 and D5 decided 2026-12-23. Phase 0 (the
Word rounds ks1-ks4) DONE 2026-12-22. Phases 1-3 DONE 2026-12-23 (§9), with phase 2's Office-open check (round
cr103-ls). Phase 4 DONE 2026-12-23.

Asked by Jason through docx4j-core-ts on 2026-12-22: "tell docx4j that KnownStyles.xml should switch to Word 365's
form". The trigger was docx4j-ts-editor's Table Grid rounds. Then, in docx4j-76: "run one Word round on a docx4j
createPackage() document.  we need to know whether which styles bring numbering, and if so what to do about a possible
known numbering .xml.  and known theme .xml?"

Owner: Jason Harrop. Drafted with Claude Opus 5.5.

## 0. Summary

docx4j ships two style files in docx4j-core:
- `styles.xml`, the styles part every new document starts with;
- `KnownStyles.xml`, from which `PropertyResolver.activateStyle` adds a built-in style a document doesn't have yet.

Both are Word 2007/2010's form of the built-ins, and both have been unchanged since at least 752e200eb. Word 365
writes its built-in styles differently:
- **Different formatting.** For example, Heading 1 is 16pt and not bold, where docx4j has 14pt bold; Title has no
  border.
- **Different gallery settings.** Word shows a different set of styles in its Styles gallery, in a different order.
- **More styles.** Word has 413 built-ins; KnownStyles has 164.

The files also have four defects:
- **The list styles number with lists docx4j never adds.** KnownStyles' List Bullet, List Number and the three list
  styles point at numIds 1-13, but docx4j never adds those lists. So a document's own list with that number numbers
  them, and in a document without one they carry no bullets or numbers.
- **Headings 1-9 are numbered by list 3.** In KnownStyles they carry numId 3, so a document with its own list 3
  numbers every heading docx4j adds. Word's headings carry no numbering.
- **Activating a style shares one object across documents.** `activateStyle` adds KnownStyles' own `Style` object,
  not a copy. Editing the added style in one document changes it for every document that adds it later in the same
  JVM.
- **The Header and Footer tab stops are for US Letter**, while `createPackage()` without a `docx4j.properties` makes
  A4 pages.

This CR replaces both files with Word 365's own forms, written by Word itself into a docx4j document (phase 0). It adds
a third file, `KnownNumbering.xml`, holding the list definitions Word adds when one of the 13 list styles is first
used. `activateStyle` copies the style, and for a list style also copies its list definition at the next free ids, as
Word does.

## 1. The files and their users

| File | Now | Users |
| --- | --- | --- |
| `styles.xml` | 22 styles, UTF-16, with 9 more in XML comments (Block Text, Footer, the footnote and endnote styles), never loaded. docDefaults: 11pt theme minor font, 10pt after, line 276. docx4j's 267-entry latentStyles with 10 exceptions, hidden by default. | `StyleDefinitionsPart.unmarshalDefaultStyles`: every `createPackage()`, and `getStyleDefinitionsPart(true)` on a package without styles |
| `KnownStyles.xml` | 164 styles, Word 2007/2010 form | `PropertyResolver.activateStyle`: `MainDocumentPart.addStyledParagraphOfText`/`createStyledParagraphOfText`, the styles-in-use fix-up in `MainDocumentPart`, `BindingHyperlinkResolver`. Also `anon.Names`, which treats a known style's name as not personal. |

Both are found through `docx4j.properties` keys (`...StyleDefinitionsPart.DefaultStyles`, `...KnownStyles`), so a
user can point at other files. Rendering never falls back to KnownStyles. A style a document doesn't define is not
looked up there.

## 2. What Word does (phase 0)

Four rounds on Word 365 for Windows, build 16.0.20326.20440, through the bridge, 2026-12-22. Each round was a
purpose-built docx4j document, opened by Office JS, with `getStyles()` read (which makes Word write every built-in
into the save), then saved. Each round had a control pair, and every job opened without a dialog.

- **ks1** (12 jobs): `createPackage()` with each theme (2023, 2013, 2007, none) and each list style applied alone.
  - Theme: the built-ins' definitions are the same under every theme, apart from the colour values Word caches from
    the theme. docx4j's `FontColor` resolves `w:themeColor`, so the cached value is only a fallback. No theme of
    docx4j's own is needed: with no theme part, Word adds its 2023 Office theme.
  - Lists: 13 styles bring a list, each its own `abstractNum` and `num`. They are List Bullet 1-5 and List Number 1-5
    (single-level, fixed nsids, each level linked back to its style) and the list styles 1 / 1.1 / 1.1.1, 1 / a / i
    and Article / Section (multilevel, linked by `w:styleLink`). Applied alone, one such style adds one `abstractNum`
    and one `num` at the next free numId, and lists already in the document are untouched. Word renumbers
    `abstractNumId`s on save.
  - Headings bring no list. Subtitle has `numPr` with `ilvl` 1 and no `numId`, which Word keeps.
- **ks2** (1 job): styles cut to Normal, Default Paragraph Font, Normal Table and No List, with docx4j's docDefaults.
  Every built-in's formatting is document-independent except where docDefaults compensate. With 11pt, Heading 3 has
  `sz` 24 and the Index and TOC indents are 220 a level; with 12pt, Heading 3 has no `sz` and they are 240. The Header and Footer tab
  stops follow the page's text width: 4513/9026 on A4, 4680/9360 on Letter. The 13 list definitions are identical in
  every save (nsids and `tmpl` aside). Their numIds in a full save, 1-13, are exactly the ones KnownStyles' styles
  carry: KnownStyles was cut from a full save with its numbering part dropped.
- **ks3** (1 job): ks2 with Word's own `latentStyles` (taken from a document of Word's own). Word kept them as given.
  All 413 styles then carry exactly the gallery settings of Word's own document, and their formatting is exactly
  ks2's. Word's only change to docx4j's four styles was to drop Normal Table's `qFormat`.
- **ks4** (1 job): ks3 with Word 365's own docDefaults (12pt, theme minor font, `minorEastAsia`, kern 2, standard
  contextual ligatures, 8pt after, line 278), keeping docx4j's language (en-US). Word kept the docDefaults and the
  `latentStyles` as given. All 413 styles are identical to those in Word's own document, rsids aside, with nothing
  differing even in the cached theme colours. The save holds the 13 list definitions, and its Header and Footer tab
  stops are 4513/9026 (A4). So ks4's save is the source for all three files, with no splicing and no hand edits.

The rounds' inputs, scripts and analysis are kept outside the repository. Each save is a Word save of a purpose-built
docx4j document, with no corpus document involved.

## 3. Gaps, measured (KnownStyles against Word 365, in ks1)

- 159 of the 164 styles differ. 111 differ only in gallery settings (`uiPriority`, `semiHidden`, `unhideWhenUsed`,
  `qFormat`), and about 48 in formatting.
- Visible in a document:
  - Heading 1: 14pt bold, 24pt before → 16pt, not bold, 12pt before.
  - Headings 2-4: no longer bold, in accent shades.
  - Title: loses its bottom border and grows from 26 to 28pt.
  - Subtitle and Caption: different colours. Caption becomes italic, not bold.
- 249 of Word's built-ins are missing (for example many table styles, Book Title and Bibliography), so
  `activateStyle` fails for them.

## 4. Decisions

Asked in docx4j-76 on 2026-12-22, after round ks3 (Jason's answers quoted):

- **D1. The default `styles.xml` switches too.** Its 22 styles take Word 365's form, as `KnownStyles.xml`'s do. (The
  question put to Jason said 31: that counted the 9 in comments, found in phase 1. They stay out.)
  Jason: "Switch both". So new documents look different (§6).
- **D2. Header and Footer tab stops for A4, 4513/9026**, as Word wrote them for `createPackage()`'s own default page.
  Jason: "A4 4513/9026".
- **D3. `KnownNumbering.xml`.** It holds the 13 list definitions. Activating a list style copies its definition into
  the document at the next free ids, as Word does. Jason: "KnownNumbering.xml".
- **D4. Word 365's docDefaults**: 12pt, 8pt after, line 278, kern 2, standard contextual ligatures, with docx4j's
  language kept. Jason: "Word 365's". This needed round ks4, so that the built-ins are written against those
  defaults.
- **D6. The old pair stays in the jar, in a folder named for the last release that shipped them:**
  `org/docx4j/openpackaging/parts/WordprocessingML/docx4j-17.3.9/styles.xml` and `.../docx4j-17.3.9/KnownStyles.xml`,
  byte for byte as in 17.3.9. Jason, 2026-12-23: "ok, put the old pair in a folder named for the last release that
  shipped them". He chose this over the first proposal, `styles-docx4j-17.3.9.xml` and
  `KnownStyles-docx4j-17.3.9.xml` beside the new files.
  - **A folder is a set.** `KnownNumbering.xml` is found beside whichever `KnownStyles.xml` is configured (§5). The
    old folder has none, so choosing it gives exactly 17.3.9's behaviour, with no list definitions copied. Old
    KnownStyles' headings carry numId 3. Looked up in the new `KnownNumbering.xml`, that is the Article/Section list,
    which would number the headings "Article I".
  - **The way back is the two existing `docx4j.properties` keys**, each value changed by one path segment. The file
    names stay those users know, and a later change of Word's form moves the then-current pair the same way.
  - **No module-info change.** `docx4j-17.3.9` is not a legal Java package name, so the module system doesn't
    encapsulate resources in it. A folder named `legacy` would be a package, and would need an `opens` line.

- **D5. No List is added to the default `styles.xml`**, as Word writes it in every document as the default numbering
  style. So the default set is Word's minimum four (Normal, Default Paragraph Font, Normal Table, No List) plus the 19
  others: 23 styles. Jason, 2026-12-23: "D5 as recommended" (the recommendation was (a), add it; (b) was to leave it out).

## 5. Approach

1. **The resources.** All three are UTF-8, generated from ks4's save by a script kept with this CR, with rsids
   stripped.
   - `KnownStyles.xml`: Word 365's 413 built-ins, the docDefaults and the `latentStyles`. Colour values are as Word
     cached them from the 2023 theme, the theme `createPackage()` adds.
   - `styles.xml`: the same docDefaults and `latentStyles` (376 entries), with Word's forms of today's 22 styles (plus
     No List, D5). Normal Table without `qFormat`.
   - `KnownNumbering.xml`: a numbering part with the 13 `abstractNum`s and their `num`s, numIds 1-13 as KnownStyles'
     styles point at them.
2. **`activateStyle`** adds a deep copy of the known style (and of its `basedOn` and `link` chain, as now).
   - For a style whose `numPr` carries a `numId`, it also copies that `num`'s `abstractNum` from `KnownNumbering.xml`
     into the document's numbering part (adding the part if the document has none) at the next free `abstractNumId`
     and `numId`, and sets the copy's `numId` to the new one.
   - A multilevel list style's `abstractNum` keeps its `w:styleLink`.
   - A style already live adds nothing, so a list is added once per document, as in Word.
   - Subtitle's `numPr` (`ilvl` only) is copied as it is.
3. **`KnownNumbering.xml` is found beside the configured `KnownStyles.xml`**: the same folder, so no property key of
   its own. Where there is none (the `docx4j-17.3.9/` set, or a user's own KnownStyles without one), `activateStyle`
   copies no list definitions, as in 17.3.9.
4. **The old pair** moves to `docx4j-17.3.9/` unchanged (D6).

## 6. Effects

- **Every new document looks different**, in Word and in docx4j's PDF and HTML output.
  - Body text: 11pt → 12pt, with 8pt after instead of 10pt and line 278 instead of 276.
  - The headings, Title, Subtitle and Caption change as in §3.
  - This needs a CHANGELOG entry that says so, giving the two `docx4j.properties` lines that restore the old look
    from `docx4j-17.3.9/` (D6).
- **Word's gallery shows Word's usual styles** for documents docx4j creates, instead of hiding all but a few.
- **`anon.Names` knows 413 built-in names**, so more style names are kept as not personal. That is correct: they are
  Word's.
- **Tests and goldens built from `createPackage()`** change where they depend on fonts, sizes or spacing. Phase 3 finds
  and updates them, one by one.
- **docx4j-core-ts and docx4j-python** mirror these files. They get the new files' hashes (phase 4).

## 7. Phases

- **Phase 0.** The Word rounds ks1-ks4 (§2). DONE 2026-12-22.
- **Phase 1.** The three resources and their generator script. The old pair moves to `docx4j-17.3.9/`, byte for byte
  (D6).
- **Phase 2.** `activateStyle`: the copy, and the list definitions from the `KnownNumbering.xml` beside
  `KnownStyles.xml`.
  - Tests: every one of the 413 activates.
  - With the two properties pointing at `docx4j-17.3.9/`, a new document's styles part and every activated style are
    17.3.9's, and no numbering part is added.
  - A list style added to a document that already has lists 1-5 gets list 6, and an existing list 3 doesn't number
    the headings.
  - Editing an activated style leaves KnownStyles unchanged.
  - Office-open check: a document with each list style added, opened in Word without a repair.
- **Phase 3.** Test fallout, across docx4j-core-tests, docx4j-export-fo-tests and docx4j-diffx-tests, each updated
  with the reason. Then the CHANGELOG entry.
- **Phase 4.** Hand-off to docx4j-core-ts and docx4j-python: the hashes, and `KnownNumbering.xml`'s rule.

## 8. Risks

- **The changed default look.** It is the purpose of D1 and D4, and it is announced. D6 keeps a way back.
- **Kerning and ligatures in docDefaults.** docx4j's PDF output may not honour them as Word does. Phase 3's export-fo
  tests show any change. Word itself draws with both, so honouring them is closer to Word.
- **Word's built-ins change between builds.** The files record one build, 16.0.20326.20440. A later Word may differ
  slightly, and documents already saved keep what they have.

## 9. Record

- **Phase 1, 2026-12-23.** `docs/developer/known-styles/generate.py` writes the three files from ks4's save.
  - `KnownStyles.xml`: 413 styles, with the `docDefaults` and the 376 latent styles.
  - `styles.xml`: 23 styles. These are the 22 that 17.3.9's file loaded, plus No List (D5). That file also held 9
    styles in XML comments, never loaded (Block Text, Footer and Footer Char, and the footnote and endnote styles);
    they stay out, and `activateStyle` adds them when a document uses them.
  - `KnownNumbering.xml`: 13 `abstractNum`s and 13 `num`s.
  - The old pair is moved byte for byte to `docx4j-17.3.9/`.
  - Loaded through docx4j, the files raise no validation event.
- **Phase 2, 2026-12-23.**
  - `StyleDefinitionsPart`: `getKnownNumbering()` (`@since 17.3.10`) returns the `KnownNumbering.xml` beside the
    configured `KnownStyles.xml`, read once with it, or null. The read is synchronised.
  - `PropertyResolver.activateKnownStyle`: adds a deep copy; a style whose `numPr` names a list gets a copy of its
    definition through `NumberingDefinitionsPart.addAbstractListNumberingDefinition`, with a numbering part added if
    the package has none.
  - Tests: `KnownStylesTest` (6) and `KnownStyles1739Test` (1, the old set's 17.3.9 behaviour).
  - **The Office-open check, round cr103-ls** (Jason: "do the CR-103.2b round on the 13 list styles"; 2026-12-23,
    Word 16.0.20326.20440, saved as docx, PDF and UTF-8 text). Two documents built with docx4j at d517fc0d3:
    - ls1: each of the 13 list styles added to a new document, with a heading;
    - ls2: the document's own lists 1-5, then List Bullet, List Number and 1 / a / i added (numIds 6, 7 and 8),
      then a heading and the document's own list 3 again.
    Both opened silently, with no repair. Word's saves keep every list at the numId docx4j gave it, each linked to
    its style. Word numbers them as Word's own lists:
    - List Bullet 1-5 bulleted, and List Number 1-5 each from 1;
    - 1. / 1.1. / 1.1.1., 1) / a) / i), and Article I. / Section 1.01 / (a);
    - the document's own lists untouched, its list 3 continuing at 33);
    - the headings unnumbered.
    Controls matched.
- **Phase 3, 2026-12-23.** Tests that moved, each with its reason:
  - `DocumentDefaultsTest`: 22 → 24 half-points (12pt).
  - `ContinuousSectionColumnsTest`: the dropped break paragraph's space after, 200 → 160.
  - `ContainerizationStyleBordersTest`: the test sets Word 2010's Title border itself (Word 365's Title has none).
  - `AnonymizeProbesTest`: its probe word "figures" is now in Word's latent style "table of figures", a built-in name
    the anonymiser rightly keeps, so the probe uses "quokkas".
  - `GsubFeaturesTest` (docx4j-export-fo): Word 365's defaults ask for standard contextual ligatures and kern from
    1pt. Its runs now stand over defaults with neither, as before, and `wordsDefaultsAskForLigatures` tests the new
    defaults.
  - docx4j-export-fo-tests, 20 tests in 10 classes. Where a test's numbers were measured against 17.3.9's defaults
    (11pt, 10pt after, line 276), or its runs assume a document asking for no kerning or ligatures, it now builds its
    package with docx4j 17.3.9's styles (`Styles1739`, a test helper over `docx4j-17.3.9/styles.xml`). That covers
    `WidowsAcrossSoftReturnsTest`, `KernedRunsTest`, `EmptyHeaderPartTest`, `WordArtLigaturesFoTest`,
    `FloatingDrawingLayoutTest` (one test), `ContinuousSectionColumnsTest` (one test), `TocUpdateFacadeTest` (a
    kerned word's area carries `letter-adjust`), `LineBreakEmptyLineTest` and `LigatureSuppressionTest`.
    `ParagraphMarkRunSizeTest`'s default size is now 12pt.
  - **Ligatures in PDF output under Word 365's defaults:** the new `word365DefaultsKeepTheTextInThePdf` shows that a
    createPackage() document's Carlito "ti" and "tt" ligatures keep their letters in the PDF's text, as extracted by
    PDFBox, on the docx4j FO renderer. So §8's risk does not cost text extraction there.
  - The larger default styles part also exposed a defect in `Inspect`, fixed separately in 3de8d48c5: a budget stop
    while the walk read the styles part read COMPLETE, having inspected nothing.
  - Suites: docx4j-core-tests 3,678/0 (51 skipped), docx4j-diffx-tests 245/0, docx4j-export-fo 217/0,
    docx4j-export-fo-tests 1,488/0 (4 skipped).
- **Phase 4, 2026-12-23.** The commits went to origin on Jason's word ("push"; edd8d90cd). docx4j-core-ts and
  docx4j-python were sent the three files' hashes and the list rule. Whether and when each port follows is its own
  decision, with Jason; core-ts's CR-002.41 (`styles.ensure`) reads KnownStyles.xml.
  - KnownStyles.xml: git blob 41056aa4c02484aa, sha256 b4b4a9b79ceac26f.
  - styles.xml: git blob ba2619c6a17f3ea9, sha256 512c583ce1872155.
  - KnownNumbering.xml: git blob fd358086f9ce95ab, sha256 6184cc3ce8a2bf9e.

## A table style where the document has no Normal Table (1 January 2027)

Word 365's table styles take their cell margins from Normal Table, and `activateStyle("TableGrid")` added that too where a
document had none. Word then gives its 108 twips to every table naming no style, where they had been 10 (so in 17.3.9). Of
1,672 real documents with tables, 31 have no Normal Table. Such a document now gets the table style alone, based on
nothing, with Normal Table's indent and cell margins as its own where it states none; so too a caller's own table style based
on Normal Table (`PropertyResolver.standsWithoutNormalTable`). Both halves were measured: docx4j-python's round `cr047-c` (a
Table Grid stating its margins keeps them, and one stating none has none) and CR-085's `wps04` (a table with no style, beside
another table style, has 10).

Left: a package with no styles part gets docx4j's default one, Normal Table included, as before.
Test: `ActivateTableStyleTest`.
