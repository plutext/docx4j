# CR-088: ISO's password attributes, `w:cnfStyle`'s twelve and a custom numbering format, kept through a read and a save

Status: DONE 2026-12-29, for 17.3.10: 6ba991b67 (part 1), 56c8370a4 (part 2), 6ccfaaa53 (part 3), and 936cc3ccb for the
built-in `japaneseCounting`. D1 to D9 decided as recommended (Jason, 2026-12-29: "yes, D1 to D9 as recommended"), D7 widened
the same day; D10 was not needed. Handed on: objects-ts 0.11.0 has the schema. One question is left open, and holds up
nothing: why Word's saves of p01 and p02 have their protection off and no password (`CR-088-notes/phase0-findings.md`, §1).
Proposed 2026-11-18. Drafted on Jason's word, relayed by the docx4j-generated-objects-ts session ("docx4j, on
D4: have it draft it"), from that package's CR-019 §7 (D4) at 3e3fb3f and the portfolio's count of 12 November 2026.
docx4j's side was measured here first (§1). Its decisions are in §6. `adding-a-schema.md` asks for a
CR, reviewed and committed, before a schema changes; §4 names the departures from its recipe.

Owner: Jason Harrop. Drafted with Claude Opus 5.5.

## 0. Summary

docx4j's `wml.xsd` is the 2006 edition's in three places that ISO/IEC 29500:2016 (transitional) extended. A docx that
uses ISO's additions loses them when docx4j reads the part and saves it:

1. **`w:documentProtection` and `w:writeProtection`**:
   - ISO's password attributes are `w:algorithmName`, `w:hashValue`, `w:saltValue` and `w:spinCount`;
   - docx4j's `AG_Password` is ISO's `AG_TransitionalPassword` (the `w:crypt*`, `w:hash` and `w:salt` form) and
     nothing else;
   - so a file keeps its restriction and loses the password hash behind it.
2. **`w:cnfStyle`**: ISO's twelve on/off attributes beside `w:val`. docx4j's `CT_Cnf` has `w:val` alone, and requires
   it.
3. **`w:numFmt`**:
   - ISO's `w:format` attribute and the value `custom` (with `bahtText` and `dollarText`, which docx4j's
     `NumberFormat` lacks too);
   - Word writes them inside a `w14` `mc:AlternateContent` in a `w:lvl` (Choice: `w:numFmt w:val="custom"
     w:format="001, 002, 003, ..."`; Fallback: `w:numFmt w:val="decimal"`);
   - docx4j's load resolves that to its Fallback in both of CR-051's load modes, so the level saves, and is numbered,
     as plain decimal: `1.` where Word shows `001.`.

This CR binds them all:
- the four password attributes, by both protection elements;
- `CT_Cnf`'s twelve, `w:val` made optional as ISO has it;
- `w:format` and the three values;
- `mc:AlternateContent` admitted in `w:lvl`, as CR-021 admitted it in `w:numPicBullet`, so that load keeps both
  branches.

Phases 1 and 2 are schema changes with their readers. Phase 3 is the numbering, the larger. `w:tc`'s `w:id` stays out
(no document uses it).

## 1. What docx4j does today (measured 2026-11-18, at 172046819)

A probe package was made for this (scratch `d4-probe.docx`). It has:
- a `w:documentProtection` with ISO's four attributes only;
- a table row's `w:cnfStyle` with `w:val` and the twelve attributes, as Word writes them;
- a numbering level in Word's `w14` form.

It was loaded with docx4j 17.3.7-SNAPSHOT and saved:

| | The part not read before the save | The part read (`getJaxbElement()`), then saved |
|---|---|---|
| `w:documentProtection` | all kept | `w:edit` and `w:enforcement` kept; the four ISO attributes gone; `getHash()` null |
| `w:cnfStyle` | all kept | `w:val` kept; the twelve gone |
| `w:lvl` with `mc:AlternateContent` | the numbering part is read at load: `w:numFmt w:val="decimal"`, the Choice gone | the same, in both `docx4j.jaxb.mc.onLoad` modes |

- **docx4j saves a part it never read as its original bytes.** So the loss happens only where a caller reads the part:
  any conversion, the anonymiser, the text model, a merge. The TS facade loses them on any save (objects-ts CR-019 §7).
- **The level:**
  - JAXB rejects `mc:AlternateContent` in `CT_Lvl` ("unexpected element"), and the part goes through
    `mc-preprocessor.xslt`;
  - its rule for a parent the schema doesn't admit selects the Fallback, as `w14` isn't in
    `docx4j.jaxb.mc.preferChoice` (`wps wpg wpc`);
  - the log says so: "mc:AlternateContent in w:lvl is not kept by the preprocessor (CR-021/CR-024/CR-051: kept wherever
    the schema admits it); selecting its Fallback w:numFmt";
  - `ListLevel` then numbers the level as decimal.
- **The anonymiser** (`MarkupScrubber`) clears `w:hash`, `w:salt` and the `w:crypt*` attributes by name. ISO's
  `w:hashValue` and `w:saltValue` leave its output today only because the read drops them. Once they are bound, it
  must clear them too (§3, phase 1).
- **Password checking:** `DocumentSettingsPart`'s check (`ProtectDocument.validateProtectionPassword`) reads only the
  legacy form, so a file protected in ISO's form validates no password today.
- **Readers:**
  - `w:numFmt` in a level: `ListLevel` (twice) and docx4j-platform-tests-adapter's `Adapter`;
  - `w:cnfStyle`: `TableStyleConditions.fromCnf`, which reads `w:val`, and `StyleUtil`'s comparisons;
  - none in Plutext-Enterprise-Java-11 reads either.

### 1.1 A Strict document's `w:cnfStyle`, and one with no `w:val` (measured 5 December 2026)

Found by CR-096's validity set (phase 5): its paragraph-properties check showed `w:cnfStyle` lost in its Strict
inputs. It was written up here (Jason: "Write up the two docx4j-core issues").

**The schemas.**
- Strict's `CT_Cnf` has the twelve attributes and no `w:val`. So in a Strict document the twelve are the only form.
- ISO's transitional `CT_Cnf` has `w:val`, optional, beside the twelve.
- docx4j's has `w:val` alone, and requires it.

**Measured** (docx4j-core as at 3f62a7fec, unchanged since 71b2f1d7c). Three probes, each loaded, the main part read
and saved:
- a Strict document (core-tests' `strict-sample-docx.docx` with the twelve added to a paragraph and a cell);
- a transitional one with the twelve and no `w:val`;
- a transitional one with both, as Word writes them.

| Probe | Read | Saved |
|---|---|---|
| Strict, the twelve | `<w:cnfStyle/>` | `<w:cnfStyle/>`: valid in ISO's transitional schema, not in docx4j's own |
| transitional, the twelve and no `w:val` | `<w:cnfStyle/>` | `<w:cnfStyle/>` |
| transitional, both (§1's case) | `w:val` | `w:val` |

The Strict load converts the part through `mc-preprocessor.xslt`. The attributes are renamed into the transitional
namespace, and JAXB, not binding them, drops them.

**What the emptied element does to output.** `TableStyleConditions.resolve` takes a row's or a cell's `w:cnfStyle`
as the cache of its axis wherever the element is present. A paragraph's counts only where it names a bit. An emptied
row or cell cache says "no conditions" on its axis. It does not fall back to the position, as an absent one does. Measured with `resolve` directly, on the first cell of a
4 x 3 table under the default look:
- no `w:cnfStyle`: first row, first column, top-left corner;
- `w:val="101000001000"`: the same;
- the emptied element: none.

So where Word wrote the caches, a Strict document's table loses its style's first-row and first-column formats in
docx4j's PDF and HTML output. By the same path in `resolve` it loses its bands too. A transitional document with the
twelve and no `w:val` loses the same. This was measured through the conditions, not yet through a PDF.

**What would fix it**, apart from part 2's binding (D10):
- (a) `mc-preprocessor.xslt`, on a Strict load, writes `w:val` from the twelve (in `fromCnf`'s order). The element
  then keeps its cache through a read and a save, and the conditions read it. This follows the 17.3.8 Strict fixes
  b176bea61 (tab alignments) and e81f70005 (table borders), which make the load write what Word writes when it saves
  Strict as transitional. Word's save is assumed to write `w:val` here, which phase 0's p09 checks.
- (b) `TableStyleConditions` treats a `w:cnfStyle` with no `w:val` as absent, so it falls back to the position. This
  covers both the transitional case and the Strict one. A save still writes the emptied element.

Part 2 makes both unnecessary later: it binds the twelve, makes `w:val` optional, and lets D5 read the attributes.
Neither (a) nor (b) conflicts with it. Under D3, an element (a) gave a `w:val` keeps it beside the twelve, as Word's
transitional saves do.

## 2. How often (the portfolio, 12 November 2026)

3,242,806 kept documents of 3,722,083:
- the settings and numbering parts by their blobs (`~/fidelity-cc/owed/2026-11-12/sql-cr019-d4.json`);
- the document, headers, footers and notes by a scan of each kept document (`docs-cr019-d4-body.json`).

| | Documents | Against |
|---|---|---|
| `w:documentProtection` with ISO's four | 132 | 146,005 with the element; 49,906 with the legacy `w:hash` form |
| `w:writeProtection` with ISO's four | 0 | 2,861 with the element; 256 legacy |
| `w:cnfStyle` with the twelve | 41,958 (6,363,324 elements) | |
| `w:numFmt w:format` | 2,111 levels, in at most about 1,140 documents | |
| `w:numFmt w:val="custom"` | 2,115 levels | |
| `mc:AlternateContent` in a `w:lvl` | 2,098 levels, every one `Requires="w14"` holding a `w:numFmt` | |
| `w:tc w:id` | 0 | |

Not counted:
- the `w:format` values (which custom formats occur);
- `w:cnfStyle` elements with the attributes and no `w:val`, or with the two disagreeing;
- the producers of ISO's protection form.

Phase 0 asks for these.

## 3. The change

**Part 1, the password attributes** (`wml.xsd`):
- ISO's four join both types through a new attribute group beside docx4j's `AG_Password`;
- the group names follow ISO's: `AG_Password` (ISO's four) and `AG_TransitionalPassword` (the existing twelve);
- the generated classes don't see group names, so `CTDocProtect` and `CTWriteProtection` simply gain
  `getAlgorithmName()`, `getHashValue()`, `getSaltValue()` and `getSpinCount()` (String, byte[], byte[],
  BigInteger), and keep their twelve.

With them:
- (added 2026-12-29) `DocumentSettingsPart.setProtectionPassword` clears ISO's four whenever a password is set or
  removed, or the document would hold two passwords;
- `MarkupScrubber` clears `w:hashValue` and `w:saltValue` (and `w:algorithmName` and `w:spinCount`, which say
  nothing without them), on both elements (CR-019's guarantee);
- D4: `DocumentSettingsPart`'s password check verifies ISO's form too. docx4j carries POI's `CryptoFunctions.hashPassword`,
  which computes ISO's iterated hash. `protectRestrictEditing` keeps writing the legacy form, as Word 2013 does
  (its own comment), unless phase 0 finds otherwise.

**Part 2, `w:cnfStyle`** (`wml.xsd`):
- `CT_Cnf` takes ISO's twelve as `s:ST_OnOff` (as CR-078 typed `w:stylePaneFormatFilter`'s, and `CT_TblLook` its
  six);
- `w:val` becomes optional, as ISO has it;
- nothing keeps the two in step: a save writes what it was given, as CR-078 decided (its D3).

With them:
- D5: `TableStyleConditions.fromCnf` reads the attributes where any is present, else `w:val`, as `Look.of` already
  reads `w:tblLook`;
- `StyleUtil.areEqual`, `isEmpty` and `apply` compare and copy the attributes too.

**Part 3, the numbering format** (`wml.xsd`):
- `CT_NumFmt` takes `w:format` (`ST_String`);
- `NumberFormat` takes `custom`, `bahtText` and `dollarText`;
- `CT_Lvl` admits `mc:AlternateContent` where `w:numFmt` stands, as `w:numPicBullet` admits it (CR-021 phase 2): a
  choice of `w:numFmt` or `mc:AlternateContent` (D6).

Load then keeps both branches, in both modes, and a save writes the level as it came. With it:
- `Lvl` gains `getAlternateContent()`;
- a level holding one has `getNumFmt()` null;
- its readers take a branch through `McSelection`:
  - `ListLevel`: the Choice where its `Requires` is `w14` and its format is one docx4j numbers (D7), else the
    Fallback, reported;
  - `Adapter`: the Fallback, the format a platform test names;
- D7: `ListLevel` numbers the zero-padded custom formats (`01, 02, 03, ...` to `00001, 00002, 00003, ...`, the ones
  Word's dialog offers), so a Word 2010-and-later list reads as Word shows it;
- `bahtText` and `dollarText` are numbered as decimal, reported (what Word draws for them is phase 0's question).

## 4. Departures from `adding-a-schema.md`

As for CR-078, the recipe is for a namespace docx4j doesn't bind, and these are types in one it does. So there is no
schema to bring in, and no package, context, prefix or Part step. What applies:
- step 0 (this CR, reviewed and committed first);
- the clean regeneration (a change in an included xsd reruns no XJC without `clean`);
- tests with the Office check;
- the hand-offs;
- a commit a phase, as the phases change different readers and land apart.

## 5. Phases

- **Phase 0, the measurement.**
  - Word, through the bridge (save to docx and pdf). Each probe is built from scratch, none a corpus document:
    - p01: `w:documentProtection` in ISO's form only, the password known (SHA-512, spin count 100,000). Does Word open
      it silently and keep the restriction? What does its save write: ISO's form, or the legacy form re-hashed?
    - p02: both forms for different passwords, to see which Word's save keeps (Word's own `Unprotect` with each
      password needs a verb the bridge doesn't have; noted, not run unless one is added);
    - p03: `w:cnfStyle` with the twelve attributes and no `w:val`, on a table whose style formats its first row;
    - p04: the twelve and `w:val` disagreeing. Which does Word's PDF follow, and what does its save write? Word may
      recompute the cache from `w:tblLook`, in which case it reads neither, and D5 is docx4j's own choice;
    - p05: a `w:lvl` in Word's form, `w14` Choice `custom` with `001, 002, 003, ...`, Fallback `decimal`. This is the
      control: Word's PDF shows `001.`;
    - p06: the same `w:numFmt w:val="custom" w:format="001, 002, 003, ..."` bare, with no `mc:AlternateContent`. Does
      Word open it silently, and number it? What docx4j may write depends on it;
    - p07: custom formats beyond zero-padding, to see what Word does with them: `a, b, c, ...`, and a CJK one;
    - p08: `w:numFmt w:val="bahtText"` and `"dollarText"` in a list;
    - p09 (added 2026-12-05, §1.1): a Strict document with p03's table, the twelve on its rows, cells and paragraphs.
      What does Word's save as transitional write: `w:val` beside the twelve, or the twelve alone?
  - The portfolio, from the gather host's catalogue:
    - the `w:format` values and their counts;
    - `w:cnfStyle` with the attributes and no `w:val`, and with the two disagreeing;
    - the app.xml producers of ISO's protection form.
  - **Gate:** the answers recorded in `CR-088-notes/phase0-findings.md`; D4 to D8 settled from them.
- **Phase 1, the password attributes** (part 1). Done 2026-12-29: suites 0 failed
  (core-tests 3,696, export-fo-tests 1,490, digsig 138); no gate, as nothing in layout reads these.
  - D4, measured by Jason in Word on the Windows VM, 2026-12-29, on four files docx4j had read and saved (SHA-512, spin
    count 100,000, a known password). All four opened, and Word took the password in each:
    - `w:documentProtection` in ISO's form, the hash of the password itself;
    - the same, the hash of the password's legacy hash (the older form's way);
    - ISO's form replaced by docx4j's older form (`restrictEditing`);
    - `w:writeProtection` in ISO's form, the hash of the password itself.
  - A wrong password is refused ("password is incorrect"; the optional check, on the file with the legacy hash's hash).
  - So the check accepts either hash. Which form Word itself writes, and which it
    keeps where a file has both (p01's save, p02), are still phase 0's.
  - The xsd, a clean regeneration, `MarkupScrubber`, the password check (D4).
  - Tests: p01 and p02's files read, saved and compared; the anonymiser's output holding no hash in either form;
    a password checked against each form.
  - Suites: core-tests, digsig (the settings part is signed content in a signed package), anon.
  - The Office check: Word opens docx4j's saves silently.
  - CHANGELOG. Hand-off to objects-ts.
- **Phase 2, `w:cnfStyle`** (part 2). Done 2026-12-29:
  - Word reads neither form (p03, p04, p09), so D5 is (a): the attributes where any is present, else `w:val`. An element
    with neither counts as absent (D10's (b)); a Strict document keeps its twelve, and they are read (instead of (a)).
  - `StyleUtil.apply` takes the source's element whole, so the two forms aren't mixed.
  - `fromCnf`'s corner bits are in the standard's order, ne nw se sw (the portfolio's finding); no output uses them.
  - Suites 0 failed: core-tests 3,701, export-fo-tests 1,490, digsig 138. Gate x925 vs x924 (r7910; the control is
    744304582, before part 1): 0 movers, scoreboards and events identical.
  - p03 and p09, converted before and after: their first table, whose caches are right, had no conditional formatting in
    PDF, and now has all of it, as Word's; the HTML gains it too.
  - The Office check (`cr088-w3`): Word opens docx4j's saves of p03, p04 and p09 silently and draws them as it drew the
    originals; every `w:cnfStyle` in them is as the source had it.
  - Left: where a cache is wrong, docx4j follows it (as it did with `w:val`), and Word doesn't.
  - The xsd, a clean regeneration, `TableStyleConditions` and `StyleUtil` (D5).
  - Tests: the twelve kept with the source's spelling; an element with `w:val` alone, the attributes alone, and the two
    disagreeing, each read as D5 says.
  - Suites, and a fidelity gate: `w:cnfStyle` feeds the table conditions, and 41,958 documents carry the attributes,
    though Word writes both forms alike, so movers should be none. The Office check.
- **Phase 3, the numbering format** (part 3). Done 2026-12-29:
  - `ListLevel.numFmt(Lvl)` gives the `w:numFmt` Word reads: the level's own, else that of the branch Word takes
    (`McSelection`, `McPurpose.TEXT`; `w14` is in the understood set). `NumFmt` has an `@XmlRootElement`, so a branch's is typed.
  - `CustomNumberFormats` holds the formats Word knows (D7, widened); any other is decimal, reported as
    `numbering.custom_format`. The anonymiser drops a `w:format` that isn't one of them, as it can be any text.
  - `mc-preprocessor.xslt` and `McDeclarations` admit the element in `w:lvl`, so both branches and `xmlns:w14` are kept.
  - A bare `custom`, `bahtText` or `dollarText` was saved as `<w:numFmt/>`, which is invalid; it is kept.
  - Suites 0 failed: core-tests 3,710, export-fo-tests 1,490, digsig 138. In PDF, 435 of 435 labels of eight probes are
    Word's (7 before).
  - Gate x927 vs x926 (r7910; the control is part 2): 0 movers, scoreboards and events identical. No document of its
    corpora has a custom format, so it shows only that nothing else moves.
  - The Office check (`cr088-w5`): Word opens docx4j's saves of five probes silently, with the same labels.
  - The load survey's sample, 32 documents in the `w14` form, all eight formats: every custom level and its
    `mc:AlternateContent` is kept through a read and a save, and every document converts to PDF. 13 documents number a
    paragraph with such a level, and those labels alone changed (`555-2021` to `0555-2021`, `4)` to `ç)`).
  - A count of documents that define a format is not one of documents that show it: none of the 11 Greek documents in
    the sample uses its Greek level.
  - Not in this part: the built-in `japaneseCounting`, still decimal, which Word numbers as it does `一, 二, 三, ...`. It
    has its own commit, after this part (Jason, 2026-12-29): the same formatter; gate x929 vs x928, 0 movers.
  - The xsd, a clean regeneration, `ListLevel` and `Adapter` through `McSelection` (D6, D7).
  - Tests:
    - p05's and p06's forms read, saved and compared, in both load modes;
    - the level numbered as Word's PDF shows it;
    - a level with `custom` but no `w:format`.
  - Suites, the fidelity gate (the corpora's numbered lists), the load survey's sample of documents with the `w14`
    form (through the portfolio), the Office check.
- **Phase 4, the hand-offs:** objects-ts regenerates; docx4j-python and core-ts are told. CHANGELOG for the API notes
  (§7).

## 6. Decisions (owner: Jason; recommendations)

**D1 to D9: decided as recommended, 2026-12-29.** D10 is open.

- **D1. One CR, three parts, landing in turn** (1 and 2 schema-only with their readers, 3 after phase 0's numbering
  questions). Recommendation: yes, as objects-ts proposed.
- **D2. The attribute types:**
  - ISO's own: `s:ST_String`, `xsd:base64Binary` and `ST_DecimalNumber` for the passwords;
  - `s:ST_OnOff` for `w:cnfStyle` (CR-078's choice; it keeps the source's spelling);
  - `s:ST_String` for `w:format`.

  Recommendation: yes.
- **D3. `w:cnfStyle`'s `w:val` optional, nothing keeping the two in step** (CR-078's D3, the same reasoning: keeping
  what the file gave is the point). Recommendation: yes.
- **D4. docx4j checks a password against ISO's form too**, through POI's `CryptoFunctions` already in docx4j-core.
  It keeps writing the legacy form, as Word does (phase 0 confirms). Recommendation: yes. It is small, and a file
  protected in ISO's form otherwise validates no password at all.
- **D5. What `TableStyleConditions` reads from a `w:cnfStyle` with both:**
  - (a) the attributes where any is present, as `w:tblLook` (`Look.of`);
  - (b) `w:val`, as today;
  - (c) what phase 0 finds Word reads.

  Recommendation: (c), and (a) if Word reads neither (it may recompute the cache from `w:tblLook`).
- **D6. `w:lvl`'s `mc:AlternateContent`:**
  - (a) admitted in `CT_Lvl`, as in `w:numPicBullet`: load keeps both branches, and readers choose;
  - (b) not admitted, but with `custom` and `w:format` bound, and `w14` added to what the preprocessor's choice
    prefers, so the Choice is kept and the Fallback dropped;
  - (c) neither, as today.

  (b) keeps the format and loses Word 2007's view, and saves a bare `custom` that Word may refuse (phase 0's p06).
  Recommendation: (a). It is the existing pattern, it loses nothing, and it is what the TS port asked for.
- **D7. Which branch docx4j numbers, and which custom formats:** the Choice for the zero-padded family Word's dialog
  offers, else the Fallback, reported (`numbering.custom_format`). Phase 0's count of `w:format` values may add to
  the family. Recommendation: yes.
  - Widened 2026-12-29, from phase 0 (Jason: "yes to both"): docx4j numbers every custom format of the count as Word
    does (zero-padded to five digits; Greek numerals; the Turkish and Bulgarian alphabets) and `一, 二, 三, ...`. Any
    other, and `custom` with no `w:format`, is decimal, as Word draws it, not the Fallback; reported.
- **D8. `bahtText` and `dollarText`** in `NumberFormat`: bound (they are ISO's), numbered as decimal and reported, until
  phase 0 says what Word draws. Recommendation: yes.
- **D9. `w:tc`'s `w:id`:** out. No document uses it. Recommendation: yes.
  - Noted 2026-12-29: ISO's `w:tcPr/w:headers`, which docx4j doesn't have either and which hasn't been counted, lists
    header cells; if either is ever wanted, bind the two together.
- **D10. A stop-gap for 17.3.8, ahead of this CR's review (added 2026-12-05, §1.1):**
  - (a) the Strict load writes `w:val` from the twelve;
  - (b) `TableStyleConditions` reads a `w:cnfStyle` with no `w:val` as absent;
  - both, or neither (wait for phase 2).

  Recommendation: both, as one commit, as the earlier Strict fixes were:
  - tests: `StrictLoadTest` and a `TableStyleConditions` case for each;
  - the core suites;
  - a fidelity gate, where no mover is expected, since Word's transitional saves carry `w:val`.

  Phase 2 then replaces (b) with D5's reading.

## 7. Risks and API notes

- **`Lvl.getNumFmt()` is null for a level in Word's `w14` form.** Today such a level has the Fallback's `decimal` there. A
  caller outside this repository that reads it gets null, and should take a branch through `McSelection` or
  `ListLevel`. The CHANGELOG says so. None in Plutext-Enterprise-Java-11 reads it.
- **A level docx4j creates or edits:** `setNumFmt` on a level that holds an `mc:AlternateContent` leaves both, and the
  schema's choice means a marshal writes one. The setter's javadoc, or a helper, says to clear the other.
- **A value outside a type** (a `w:cnfStyle` attribute of `maybe`) raises a validation event. The part takes the
  preprocessing route and that value goes, as it does for `CT_TblLook` and CR-078's attributes.
- **The anonymiser** must clear the new password fields in the same commit that binds them, or its output starts
  carrying hashes it never carried (§1).
- **Signed packages:** a read and save of a signed package's settings already invalidates the signature. Nothing new.

## 8. Hand-offs

- docx4j-generated-objects-ts: regenerates after each phase, as for CR-078 (its CR-019 D4 is this CR; it names CR-088
  in its §7). From objects-ts, 2026-11-18:
  - nothing in its `src/` depends on the five types, so the regeneration is mechanical, held by its fidelity test's
    unchanged hashes;
  - its facade reads a kept `mc:AlternateContent` typed with both branches, and doesn't resolve it at load. Today, in a
    `w:lvl`, it drops the whole element, Choice and Fallback. Under D6 (a) it keeps both and saves them whole, and its
    `mcBranchOf` takes the Choice (`w14` is in its understood set);
  - phase 3 changes the TypeScript declarations: `Lvl` gains `alternateContent`, and `numFmt` is absent for such a
    level.
- docx4j-core-ts: its numbering resolution is the consumer that meets phase 3's `Lvl`, as it met CR-021's
  `w:numPicBullet`. Its branch rule should match D7's.
- docx4j-python: the bound attributes, `CT_Lvl`'s `mc:AlternateContent`, and D5's and D7's readings, as a note.
- The portfolio: the registry entry, and phase 0's counts.

## 9. Specifications

- ISO/IEC 29500-1:2016 (ECMA-376 5th edition, Part 1), transitional schema (Part 4,
  `~/git/safe-docx/spec-compliance/ecma-376/schemas/transitional/wml.xsd`):
  - `CT_DocProtect` (`w:documentProtection`), `CT_WriteProtection`, `AG_Password`, `AG_TransitionalPassword`;
  - `CT_Cnf` (`w:cnfStyle`);
  - `CT_NumFmt` (`w:numFmt`), `ST_NumberFormat`.

  (Part 1's section numbers to be added when the CR is reviewed: not checked against the text in this draft.)
- [MS-DOCX] for `w14` in numbering; ECMA-376 Part 3 for `mc:AlternateContent`.
- docx4j: CR-021 (phase 2, `w:numPicBullet`), CR-051 (`docx4j.jaxb.mc.onLoad`), CR-078 (the precedent), CR-019 (the
  anonymiser's guarantees), CR-030 (`w:cnfStyle` in the table conditions).
