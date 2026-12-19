# CR-091: `mc:AlternateContent` in run properties: admitted by the schema and resolved on load as Word reads it

Status: ACCEPTED 2026-11-28 (Jason: "D1 to D4 as recommended"): D1 (a) REQ-302, D2 (a) `EG_RPrBase`, D3 (a) resolved
in both load modes, D4 (a) a public method; D5 settled by the Word round symex4 (the later in document order wins); D6, a
single property in `RPr` and `ParaRPr` (Jason: "make it a single property").
Phase 0 (the measurements) done 2026-11-28. Phase 1 done 2026-11-28 (§10): the schema, the resolution and its public
method, the preprocessor, 12 tests with Word's own mcvanish1 round among them. Phase 3 done 2026-12-20 (§10.2; Jason:
"fix both  as a narrow CR-091 change, but first do the word round"): a property a branch gives twice read as Word reads
it in every part and in the tracked originals, measured by core-ts's check 86 and the round reparts-w1. Proposed the same day, drafted on Jason's word ("address the font-setting
problem"; "how about altering the xsd"; on resolving at every load, "fair enough"). Found while fixing the text model's
loss of Word's emoji (CR-046 §11, same day).

Owner: Jason Harrop. Drafted with Claude Opus 5.5.

## 0. Summary

Word writes an `mc:AlternateContent` inside `w:rPr` on every run that holds an emoji (`w16se:symEx`): the run's
`w:rFonts` twice, in a Choice requiring `w16se` and in a Fallback. docx4j's schema doesn't admit the element there, so
the part's fast unmarshal fails, and the whole part goes the slow way: a DOM parse, `mc-preprocessor.xslt` and the
binder, with a warning for each such run. On the Getting Started guide, one emoji run makes the load about ten times
slower. The preprocessor then resolves the element by docx4j's drawing rule, which isn't the rule Word reads by:
where the branches differ, docx4j applies the other branch.

Four Word rounds (§2) show that Word reads the element in any run-properties container and for any property, by the
rule the WD states for content (REQ-302: the first Choice whose namespaces Word understands, else the Fallback), and
that Word's own save resolves it, keeping only its own `w16se` pair.

Proposed: admit the element in `EG_RPrBase`, the group all four run-properties types share, and resolve it as each
part is read, in the unmarshal listener, by REQ-302, in both load modes. Documents with an emoji then load on the fast
path, silently, with Word's formatting.

## 1. What happens today (17.3.7 working tree)

- **The load.** `JaxbXmlPartXPathAware.unmarshal` reads a part with StAX and JAXB. An element the schema doesn't
  admit fails it (`unexpected element (uri:"…markup-compatibility/2006", local:"AlternateContent")`), and the part is
  read again: parsed to DOM, transformed by `mc-preprocessor.xslt`, unmarshalled through a binder, which keeps the DOM.
  The stylesheet logs a WARN for each element ("mc:AlternateContent in w:rPr is not kept by the preprocessor
  (CR-021/CR-024/CR-051 …); selecting its Fallback w:rFonts").
- **The cost.** The Getting Started docx (`document.xml` 1.2 MB), ten warm loads each: 30 to 39 ms as it is, 315 to
  354 ms with one paragraph holding Word's emoji run added.
- **The branch.** The stylesheet takes McSelection's drawing rule: the first Choice whose `Requires` prefixes are all
  in `docx4j.jaxb.mc.preferChoice` (`wps wpg wpc`), else the Fallback. For Word's emoji the two branches are the same,
  so the result is right by luck. Where they differ it isn't: symex2's p04 loads as italic blue where Word shows bold
  red, and its numbered paragraph's label as 10 pt blue where Word shows 20 pt red.
- **Why.** CR-051 admitted the element wherever Word reads it in content, and left property-level elements out of
  scope as ones "no survey has seen" (CR-051 §7). Word writes this one on every emoji run; the load survey's tally of
  branches read has `w16se` 11,816 times.

## 2. What Word does

Word 16.0.20326.20318 on the bridge, 28 November 2026, purpose-built inputs (createPackage), every file opened
silently. Results in `bridge/portfolio/<job>/`.

| Set | Where the element is | What Word applies (PDF) | What Word's save writes |
|---|---|---|---|
| symex1 | Word's own form: a run's `w:rPr`, `w:rFonts` in both branches (written by Word on every `symEx` run) | — | Keeps the pair; the `symEx`'s font in the Fallback, the run's in the Choice |
| symex2 p01 | A paragraph mark's `w:rPr` (numbered: the label takes it) | The Choice for `w14` (20 pt red), the Fallback for `zz` (10 pt blue); an empty paragraph 72 pt by its Choice | The selected branch as plain children; no element. Never adds one to a mark, even after an emoji run |
| symex2 p02 | A paragraph style's and a character style's `w:rPr` | Choice for `w14`, Fallback for `zz` | As p01 |
| symex2 p03 | `w:docDefaults`' `w:rPr`, beside plain `rFonts` and `sz` | The Choice (green), on every line | As p01, the colour placed among the others |
| symex2 p04 | A run's `w:rPr`, properties other than `rFonts` (`b`, `i`, `color`) | Choice (bold red) for `w14`, Fallback (italic blue) for `zz` | As p01 |
| symex3 | A tracked change's original run properties, `w:rPrChange/w:rPr`, on a run, a paragraph mark and a paragraph style | (the PDF shows the current formatting only) | The change kept, its original the selected branch as plain children |
| symex4 | A property both plain and inside the element, the plain one before or after (`rFonts`, `color`; `w14` and `zz`) | The later in document order: plain then the element gives the selected branch (F1 Times New Roman, F3 Arial; C1 red, C3 blue), the element then plain gives the plain one (Courier New, green) | The winner alone, as a plain property |

So Word reads the element by REQ-302 wherever run properties are, for any property, as if the element were replaced
where it stands by the selected branch's children. symex3's style case also showed
Word adding an empty `w:pPrChange` and the defaults' `w:lang w:bidi` to a style's tracked original, and leaving out a
`w:sz` of 20 there, which a run and a mark keep: Word normalising a style's original, not the element (the plain
control is treated alike), and not pursued.

The WD records this as a NOTE under REQ-302 (WD 0.105, held by Jason): `w:vanish` (REQ-507) and `w:caps` and
`w:smallCaps` (REQ-607) come from the branch REQ-302 selects.

## 3. Proposal

### 3.1 The schema

`xsd/wml/wml.xsd`: `EG_RPrBase` gains `<xsd:element ref="mc:AlternateContent" minOccurs="0" maxOccurs="unbounded"/>`
after `rStyle`, where Word writes it, with a comment and a history line. `EG_RPrBase` is referenced by exactly the four
run-properties types and nothing else:

| Type | Class | Used for |
|---|---|---|
| `CT_RPr` (through `EG_RPrContent`) | `RPr` | runs, styles, `docDefaults`, numbering levels |
| `CT_ParaRPr` | `ParaRPr` | the paragraph mark |
| `CT_RPrChange`'s inline `rPr` | `CTRPrChange.RPr` | a run's tracked original |
| `CT_ParaRPrOriginal` | `CTParaRPrOriginal` | a paragraph mark's tracked original |

`RPr` and `ParaRPr`, whose properties are fields, gain a single property, `getAlternateContent()` and
`setAlternateContent()` (one at most, D6);
`CTRPrChange.RPr` and `CTParaRPrOriginal`, which hold their properties as one list of elements in document order
(`getEGRPrBase()`), gain the element in that list. A clean regeneration (`docx4j-generated-objects`: an included xsd's
change isn't seen without `clean`).

### 3.2 Resolution as each part is read

In `Docx4jUnmarshallerListener.afterUnmarshal`, at the element's own end, where its parent is one of the four classes:
the branch REQ-302 selects (`McSelection.selectedBranch(McPurpose.TEXT, ac)`: the first Choice whose `Requires`
namespaces are all in the understood set, by URI through the bindings recorded at load; else the Fallback; else
nothing), its children applied to the parent's properties by element name. A child that is a root element
(`w:rFonts`, `w:color`, …) arrives as its object; another (`w:b`, `w:sz`, …) as a DOM element, read through a `w:rPr`
wrapper. At that moment the parent holds the properties written before the element and none written after, and JAXB
sets those later, over the branch's: the later in document order wins, as symex4 measured. At the parent's own end the
property is cleared. In `CTRPrChange.RPr` and `CTParaRPrOriginal`, whose properties are one list, the branch's children
replace the element in place, at the list's own end. A `w:rFonts` from the branch over an earlier plain one in the main
document part is merged as CR-079's `RepeatedChildren` merges a repeated `w:rFonts` (REQ-322), as a later plain one over
the branch's already is.

The listener is on every load path (the StAX path, the binder path, the preprocessor's; CR-051 §1), and the Choices'
bindings are recorded before their container's `afterUnmarshal`, so the rule is the same on each. In both load modes
(D3): a reader of run properties (`PropertyResolver`, the font selector, the exporters, the anonymiser, diffx) never
meets the element.

### 3.3 The preprocessor

`mc-preprocessor.xslt` adds `w:rPr` to the parents whose element it keeps (all four types are `w:rPr`), so that a part
sent through it for another reason (Strict, a validity fix, another unknown element) reaches the listener with the
element whole, and one place chooses the branch.

### 3.4 Saving, and building one

After a load the property is null and a save writes the selected branch as plain properties, as Word's save does. The
one thing lost is the pair Word writes on an emoji run: identical branches in Word's output, so nothing visible. Where
a `symEx`'s font differs from the run's (symex1's s03 F: Wingdings in a Segoe UI Emoji run), a reader that doesn't
understand `w16se` would draw the Fallback's character in the run's font, not the symbol font; Word reads the Choice
and is unaffected. docx4j is such a reader when it draws (D1).

A user may build the element (`setAlternateContent(..)`) and docx4j writes it; the save declares the Choice's
`Requires` prefix (since af26a5f78). The javadoc says three things: it is resolved at load, so the same session's
readers don't see it (D4); a property set both ways follows D5; a property that isn't a root element goes into a branch
as a `JAXBElement`.

### 3.5 Unchanged

The element in content (CR-051's rules, by mode); which branch an output draws for content (McSelection's drawing
rule); the text model (CR-046), which reads the resolved properties.

## 4. Decisions

- **D1. The branch an element in run properties resolves to.**
  - (a) REQ-302, as Word reads it (§2).
  - (b) The drawing rule, today's result.
  - (c) (a), except in a run whose content holds a `w16se` element drawn from its Fallback: there the run properties'
    element follows the drawn branch too.
  - **Recommended:** (a). It is what Word applies at every position measured; (b) differs from Word wherever the
    branches differ. Word's emoji pair is the same either way. The cost of (a): docx4j draws a `symEx`'s Fallback
    character, so where the `symEx`'s font differs from the run's (a symbol font in a text run, as symex1's s03 F
    built it), docx4j's PDF and HTML draw that character in the run's font, where today they draw it in the symbol
    font. Word's own emoji output hasn't shown such a run; how often others write one isn't measured. (c) keeps today's
    drawing there at the price of a rule tied to one namespace; drawing `symEx` itself (§8) would remove the case.
- **D2. Where the element is admitted.**
  - (a) `EG_RPrBase`: the four types of §3.1.
  - (b) `CT_RPr` and `CT_ParaRPr` only.
  - **Recommended:** (a). Word reads it in all four (symex2, symex3), and one group admits it in all four.
- **D3. The load modes.**
  - (a) Resolved in both `word` and `preserve`.
  - (b) Kept whole in `preserve`.
  - **Recommended:** (a) (Jason, 2026-11-28: "fair enough"). Under (b) every reader of run properties would have to
    look inside the element, or the save would have to write one of two copies.
- **D4. A public method for an element built in memory.**
  - (a) The listener's resolution as a public method (`McRunProperties.resolve(Object)`), for a caller that builds the
    element and renders in the same session.
  - (b) Internal; the javadoc only.
  - **Recommended:** (a). The listener needs the method anyway, and it answers the case §3.4 names.
- **D5. A property both plain and inside the element.** Settled by measurement, not a choice (symex4, §2): the later in
  document order wins, which §3.2's resolution at the element's own end gives. It is the WD's REQ-322 rule for a
  property repeated in one object, with the selected branch's children standing where the element stood.
- **D6. One element or a list, in `RPr` and `ParaRPr`.** Decided (Jason, 2026-11-28: "make it a single property"): one
  at most (`maxOccurs="1"`), so that no run properties object allocates a list for an element a loaded document never
  holds. A second in a source is resolved as it is read, before it replaces the first (`twoElementsInOneRunProperties`);
  built in memory, one element holds any number of properties. The two tracked-original classes keep their list, in
  which the group repeats.

## 5. Phases

- **Phase 0: the measurements** (§2). symex1 to symex4 done, 2026-11-28.
- **Phase 1: docx4j.** The schema and the regeneration; the resolution (§3.2) and D4's method; the stylesheet (§3.3);
  the tests (§6); CHANGELOG; the Getting Started guide's sentence that Word's own output hasn't been seen to put the
  element where the schema doesn't admit it.
- **Phase 2: hand-offs**, through the portfolio: the WD (0.105's REQ-302 NOTE); docx4j-core-ts and docx4j-python, which
  meet the same markup; docx4j-generated-objects-ts and docx4j-xsdata, which mirror `wml.xsd`.
- **Phase 3: a branch's repeats as Word reads them** (§10.2), after core-ts's check 86 measured §10.1's items 4 and 5
  and the round reparts-w1 measured a property given twice outside a run of the main document part. 2026-12-20.

## 6. Tests

- Each position of symex2 and symex3, built as `MiniDocx`, `w14` and `zz`: the properties after load are the selected
  branch's, the property null.
- Word's own save of symex1's s03 loads with no preprocessing (the part has no binder) and no warning; its emoji runs'
  `rFonts` are Segoe UI Emoji, its Wingdings run's the Choice's.
- D5's cases, as symex4 measures them.
- `McLoadMode.PRESERVE` the same; a part sent through the preprocessor (with another unknown element) the same.
- A save writes no element; a built one is written, and resolved by a reload and by D4's method.
- `w:vanish` under the element: the text model hides the run where the selected branch says so.
- docx4j-core-tests in full; the MOXy runtime on the same cases (§7).

## 7. Risks

- `RPr` is among the most used classes: the regeneration adds a field and a property to it and to three others
  (methods added only; no signature changes).
- MOXy and an element reference among fields: CR-051 met the same in content containers; a MOXy run of §6's cases.
- The listener's cost: a null check on each run-properties object.

## 8. Out of scope

- The element in `w:pPr`, `w:tblPr`, `w:trPr`, `w:tcPr`, `w:sectPr` and the like: not measured, so left to the
  preprocessor as today.
- Drawing `w16se:symEx` itself (which would make the Choice consistent for drawing too, and end §3.4's loss).
- Aligning `w:sym`'s character rule with `symEx`'s (the WD's open item at 0.105).

## 9. Sources

- CR-046 §11: the text model's loss of `symEx`, and symex1.
- CR-051 §3.1, §7: the admitted parents, and property level out of scope.
- The bridge sets symex1 to symex4 (`bridge/portfolio/s0*`, `p0*`, `q0*`, `r01-duplicates`); the probe builders in the
  session's scratch (`BuildSymEx`, `BuildRprMc`, `BuildRprChangeMc`, `BuildDupMc`).
- The load timing: `LoadCost.java`, Getting Started with and without one emoji paragraph, 2026-11-28.

## 10. Phase 1 record, 28 November 2026

- **The schema.** `xsd/wml/wml.xsd`: `EG_RPrBase` admits `mc:AlternateContent` after `w:rStyle`, with a comment and the
  history line 20261128. The clean regeneration: `RPr` and `ParaRPr` gain `getAlternateContent()` (a single property
  since D6); `CTRPrChange.RPr` and
  `CTParaRPrOriginal` gain the element in `getEGRPrBase()`. No other generated class changed.
- **The resolution.** `org.docx4j.jaxb.McRunProperties`, called from `Docx4jUnmarshallerListener.afterUnmarshal`:
  `elementRead` at the element's end (in `RPr`, `ParaRPr`: the REQ-302 branch's properties set over those read so far,
  a `w:rFonts` merged over an earlier one through `RepeatedChildren` in the main document part), `propertiesRead` at the
  run properties' end (the property cleared; in the two list forms each element replaced in place). A branch whose children
  are objects of a type one property takes (`w:rFonts`, `w:color`: Word's emoji pair) is applied as it is; any other is
  read through JAXB as run properties of the target's class, from a `w:rPr` holding the children. `RepeatedChildren`'s
  property accessors are package-visible for it.
- **D4.** `McRunProperties.resolve(Object)`: as a save and reload would (the element is written after `w:rStyle` and
  before the rest, so a plain property other than `w:rStyle` wins, a plain `w:rFonts` merged over the branch's).
- **The preprocessor.** `mc-preprocessor.xslt` keeps the element in `w:rPr`, so a part it reads for another reason
  reaches the listener with the element whole.
- **Measured.**
  - Every symex2 to symex4 probe loads as Word applied or saved it (§2), on the fast path, with ReferenceImpl and
    with MOXy alike (MOXy writes `w:rPrChange`'s attributes in another order; the values are the same).
  - Getting Started with one emoji paragraph: 36 to 43 ms against 315 to 354 ms before (the same document without it,
    34 to 43 ms), ten warm loads each.
  - Word's save of symex1's s03 loads without a warning, its text as Word's text save gives it.
  - A plain `w:rFonts` after the element's own (symex4's F2 and F4) is counted by CR-079's repeated-child warning
    ("child(ren) given more than once"): the document does give it twice, and Word's own output never does.
- **Tests.** `org.docx4j.jaxb.McRunPropertiesTest` (8): a run's and a mark's (any property; the empty mark's 72 pt), a
  style's and the defaults', the tracked originals on a run and a mark, symex4's ten rows, Word's emoji run (its pair
  resolved, its content's element kept, its text), `preserve` mode and a part the preprocessor reads (Word's branch, not
  the drawing rule's), a save writing the branch plainly, a built element written and `resolve()` agreeing with a
  reload, and `w:vanish` from the branch Word reads hiding the run's text. Each fast-path test reads the part first
  (its unmarshal is lazy) and asserts no binder. `MarkupCompatibilityTest`'s case for an element in `w:rPr` with no
  Fallback is unchanged in its expectations; its javadoc says the schema now admits it. docx4j-core-tests 2,769 pass
  (30 skipped); docx4j-export-fo-tests 1,099 (9 skipped).
- **Docs.** CHANGELOG (17.3.7, Reading documents); the Getting Started guide, as a tracked change in the docx (the
  markup compatibility section: from 17.3.7 run properties admit the element and a load resolves each as Word reads it;
  md, html and pdf not regenerated).

### 10.1 Review (Claude Fable 5.2, read-only, 28 November 2026)

The part-load path found sound: the listener ordering (RI by run; MOXy by its 4.0.9 source, `afterUnmarshal` before
the parent's setter), the one `RepeatedChildren` merge, the branch read through JAXB, the fast path (five root types
qualify, each named as its property), the list forms, the preprocessor (every `w:rPr` in wml and math is one of the four
types), `copyTo`. Its findings and what became of them:

1. **`XmlUtils.unmarshal*` returned the element unresolved** (its listener, `McBranchSdt.Collector`, had no hook): a
   fragment with Word's emoji run gave `getRFonts() == null`. Fixed: the collector calls the same hook
   (`McRunProperties.afterUnmarshal`), as a part's listener does. Of the other unmarshallers, the StAX binding handlers
   write the fragment back out (the element survives, as Word wrote it) and the exporters' re-read what a loaded tree
   marshalled (resolved already).
2. **Prefixes on the binder paths:** a `Requires` prefix bound to an unconventional namespace is matched through the
   conventional table there (the bindings are recorded only when the unmarshal returns), so the fast and slow paths can
   choose differently. Not changed: it needs both an unconventional prefix and a part the preprocessor reads; recorded in
   the class javadoc.
3. **`resolve()` with two elements** took the first's value. Fixed: a later element's property overwrites an earlier
   element's, and what a save writes before the element is taken from the class's `propOrder` (a paragraph mark's
   revision marks as well as `w:rStyle`).
4. **An element nested in a branch** was dropped. Fixed: the branch is read with the same listener, so it is resolved.
5. **A property a branch repeats** wasn't merged. Fixed: as 4, merged as CR-079 merges a repeated one.
6. **The binder's DOM keeps the element** (an XPath over it sees the branches): as it keeps CR-051's; in the javadoc.
7. **Every `RPr` and `ParaRPr` allocated the list** (the generator's eager field initialiser, some 32 bytes each): D6,
   a single property (Jason: "make it a single property"); `PropertyCatalogueTest` excludes it from the formatting
   properties, as it does `w:rPrChange`. docx4j-core-tests 2,773 pass.

Tests: `McRunPropertiesTest` 12 (three more: `XmlUtils`, nested and repeated, `resolve()` with two; and Word's own
round for the WD, the portfolio's mcvanish1, `w:vanish`, `w:caps` and `w:smallCaps` under the element in a run's, a
mark's and styles' run properties, its two files in `docx4j-core-tests/src/test/resources/mc-rpr/` and Word's answers,
from its PDF and its save, as the expected text); docx4j-core-tests 2,772 pass before that one; docx4j-export-fo-tests
1,099.

### 10.2 Phase 3: a branch's repeats as Word reads them, 20 December 2026

§10.1's items 4 and 5 were built without Word. Jason asked core-ts to measure them ("CR-091.2's two unmeasured choices:
measure them"). Its check 86 (six files, Word 16.0.20326.20440, 20 December 2026; core-ts CR-034 §2.2) agreed with
docx4j in every case but two. P5 is a character style whose branch gives `w:rFonts` twice: Word merges them, and docx4j
kept the later, `RepeatedChildren` merging only in the main document part. P6 is a tracked original whose branch gives
`w:color` twice: Word's save writes one, the later, and docx4j kept both, the list form taking the branch's children as
they came. Jason: "fix both  as a narrow CR-091 change, but first do the word round".

- **Measured.** The round reparts-w1 (docx4j-76; 7 files; Word 16.0.20326.20440, bridge 958f35f, 20 December 2026; all
  silent; read from Word's saves, and confirmed in its PDFs by the face drawn and the indents) gives a property twice,
  plainly and in a branch, in a character and a paragraph style, the defaults, a header, a footnote, a numbering level,
  a run's and a mark's tracked original, a tracked original's paragraph properties and a mark's own `w:rPr`. Word reads
  every one as it reads a run's in the main document part: two `w:rFonts`, `w:ind` or `w:spacing` merge, and the later
  `w:color` wins.
- **The change.** `McRunProperties` reads a branch the same way in every part. A property the branch gives twice is
  read as Word reads it, the later winning and a `w:rFonts` merged over the earlier, in a run's run properties and in a
  mark's; and a branch's `w:rFonts` is merged over one read before the element in every part, a mark's included. In the
  two list forms, a property the branch's children give twice is put once, at the later's place, a `w:rFonts` merged.
  The list's own items, outside the element, are left as they were. The listener hook loses its part argument.
- **Inferred, not measured:** a branch's `w:rFonts` merged over a plain one read before the element, outside the main
  document part or in a mark's. symex4 measured it in a run of the main document part, and reparts-w1 found Word's
  rule the same in every part for each shape it tried.
- **Left to CR-079:** a property given twice plainly, outside any element. Word merges it in every part reparts-w1
  tried (S1, S3, D1, H1, H3, F1, F3, L1, T1, T3, T5, T6); docx4j merges only in the main document part
  (`RepeatedChildren`), and there not a mark's `w:rFonts` (T6) nor a tracked original's list (T1, T3). Jason's call.
- **The preprocessor's path.** The six check 86 files with an element JAXB rejects added to the document and to the
  styles, so that both parts are read through `mc-preprocessor.xslt` and a binder, in both load modes: the same answers
  as the fast path, the stylesheet keeping a nested element where it is. core-ts's resolving load lost a prefix
  declared on the outer element (its N1, N3, N6, N9, M1); docx4j's doesn't.
- An aside: Word's save writes a `w:cs` of Times New Roman into the defaults' `w:rFonts` where the source gave none
  (rp2, rp3). Not a repeat.
- With the change, docx4j reads the ten branch cases of the two rounds as Word does (P5, P6, S2, S4, D2, H2, F2, L2,
  T2, T4); 17.3.9 read all ten otherwise. Its other answers to the 13 files are unchanged.
- **Tests.** `McRunPropertiesTest` 14: `branchRepeatsInEveryPart` (P5's shape; reparts-w1's S2, S4, D2, H2 and L2; a
  style's plain `w:rFonts` and then a branch's) and `branchRepeatsInTrackedOriginals` (P6, T2, T4). docx4j-core-tests
  3,612 run, 0 failures (53 skipped); docx4j-export-fo-tests 1,478, 0 failures (4 skipped).
