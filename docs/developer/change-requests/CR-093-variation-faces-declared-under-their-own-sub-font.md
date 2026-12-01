# CR-093: a bold or italic variation face declared to FOP under its own sub-font

Status: DONE 2026-12-01, built in one pass with the fix, the test and the CHANGELOG line (Jason: "have fable fix
the FopConfigUtil:615/:635 — the sub-font=\"italic\"/\"bold\" bug", with the second defect to assess). Both defects
fixed by one change: `createVariant` derives the sub-font from the variation face and its `subFontAtt` parameter is
dropped (§1, the reasoning in §1.1).

Owner: Jason Harrop. Fixed with Claude Fable 5 (in a Claude Opus 5 session).

## 0. Summary

`FopConfigUtil.createVariant` writes the `<font>` entry for a family's bold or italic face: the variation's file as
`embed-url`, a triplet under the base face's name, and a `sub-font` attribute. FOP resolves `sub-font` as a face
name **within a TrueType collection** (`DefaultFontConfig` reads the attribute; `LazyFont` passes it as the name to
`OpenFont.readFont`; `checkTTC` matches it against each face's full name in the `ttcf` directory). For a
non-collection file it is ignored (`checkTTC` returns true where the tag isn't `ttcf`), which is why two defects sat
unnoticed under the single-face .ttf families most test machines have:

1. **The simulate-style branch passed the literal style word.** `createVariant(pf, pfVariation, "italic",
   "italic", "normal")` (line 615) and `..., "bold", "normal", "bold")` (line 635) duplicated the style word into
   the `subFontAtt` argument, so any family missing a bold or italic face - exactly what puts it in that branch -
   had its remaining variation declared with `sub-font="italic"` or `sub-font="bold"`. For a .ttc, FOP throws
   `IOException("Name does not exist in the TrueType collection: italic")` (OpenFont.java:872) when the font is
   used. Measured on macOS, 544 discovered faces: 252 of 1,974 triplet-bearing entries carried the literal
   (Avenir.ttc's italic, NotoSansOriya.ttc's bold, Tinos-BoldItalic.ttf harmlessly, ...), the `+kern` and `+noliga`
   twins among them (`kernedTwin`/`noLigaTwin` copy the value).

2. **The other call sites passed the base face's sub-font.** `addVariations` forwarded the *base* face's
   `getSubFontName()` into each variant entry, pairing the variation's file with the base face's name. For a family
   whose faces live in one collection, the variant entry's (embed-url, sub-font) is then the **base** face's pair,
   so `mergeByEmbedUrl` (which keys on embed-url + sub-font + simulate-style + encoding-mode) folded the variant
   into the base declaration and its bold and italic triplets drew the regular face. For a .ttf base with a .ttc
   variation, the variant was declared with no sub-font at all, which `readFont` also refuses
   (`IllegalArgumentException: For TrueType collection you must specify which font to select`).

## 1. The fix

`createVariant(PhysicalFont pf, PhysicalFont pfVariation, String style, String weight)`: the `subFontAtt`
parameter is gone, and the sub-font is `pfVariation.getEmbedFontInfo().getSubFontName()` (null-guarded, as the
other producers guard it). All five call sites updated; `addVariations` loses the parameter it only forwarded.

### 1.1 Why derive it, rather than fix the two literals

The narrower fix - correcting lines 615/635 to pass the base's sub-font, as `addVariations` did - would cure the
FOP exception but leave defect 2 everywhere: the invariant FOP imposes is that `sub-font` names a face *of the
entry's own file*, and the entry's file is `pfVariation`'s. The only value consistent with that is the variation
face's own sub-font name, which is exactly how every other declaration in `FopConfigUtil` pairs the attribute with
its file: the base entries (lines ~592, ~689) and the SVG alias entries (`aliasEntry`, ~1089) all set
`pf.getEmbedFontInfo().getSubFontName()` of the same `pf` whose `getEmbeddedURI()` is the embed-url. A parameter
that must always equal a value derivable from another parameter is a bug surface, and five of five call sites had
it wrong; so the parameter went.

Behaviour changes only where the old value was wrong: (a) the simulate-style literals (FOP threw for a .ttc,
ignored for a .ttf); (b) a variation in the same collection as its base (regular face drawn for bold/italic
triplets; now the variation's own face, and the entries no longer merge); (c) a .ttc variation of a .ttf base
(FOP threw; now loads). Where base and variation are single-face files - the common case - both sub-fonts are
null before and after, and the generated configuration is byte-identical.

## 2. Tests

`docx4j-core-tests`: `org.docx4j.fonts.fop.util.FopConfigVariantSubFontTest` (both fail before the fix, pass after;
checked in both directions on macOS, 2026-12-01):

- `aSimulatedFamilysVariantCarriesTheVariationFacesOwnSubFont` - deterministic on any machine: the Liberation faces
  from docx4j-export-fo-fonts-liberation (a test dependency), a `+nobold` alias with a registered italic form and a
  `+noitalic` alias with a registered bold form (`Mapper.registerItalicForm`/`registerBoldForm`, since macOS's
  Microsoft registry names no mac file for Liberation and `PhysicalFonts.getItalicForm` answers null there), so
  both style-word lines are exercised; the variant entry must carry the variation's own sub-font (null for a .ttf).
  Before the fix: `expected:<null> but was:<italic>`.
- `everySubFontNamesAFaceOfItsFileAndEveryVariationItsOwn` - the machine-wide invariant, over every discovered
  font: each entry's sub-font names a face that exists in its file, and each variation the mapper reports is
  declared from its own file under its own sub-font (which catches defect 2's same-collection case, where the
  wrong pair still names a real face). On this machine: 1,242 sub-fonts and 182 variations checked over 2,055
  entries. Before the fix: `Tinos-BoldItalic.ttf declared with sub-font "italic"`.

## 3. Sources

- Jason's survey of the generated configuration, macOS, 544 faces (the 252 count and the samples in §0).
- `OpenFont.readFont`/`checkTTC` (docx4j's copy of FOP, `fonts/fop/fonts/truetype/OpenFont.java:860-875, 1994`),
  `DefaultFontConfig` ("sub-font"), `LazyFont` (`subFontName` passed as the name to read).
- `FopConfigUtil.mergeByEmbedUrl`/`find` (entries keyed by embed-url + sub-font), 17.0.5.
