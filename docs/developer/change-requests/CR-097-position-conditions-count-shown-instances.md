# CR-097: a position condition counts the repeat instances that are shown

Status: DONE 2026-12-06.
- Phase 1 at 156e5d174 (Jason: "commit"), on issue 707's fix 870999ed5.
- Phase 2: the spec at 10e172bc3 (Jason accepted the tracked changes; "commit them"). The ports' hand-off was sent:
  neither port binds conditions or repeats yet, and core-ts's CR-005 phase B takes the rules.
- Known limits L1 and L2 (§6.1).

Accepted 2026-12-06 (Jason: "CR-097 decisions as recommended.  let's implement it."). The decisions (§5):

- D1 (a): §3's rule; the lists of wrappers and marks are settled in phase 1.
- D2 (a): one Java pass before binding, shared by the three binders.
- D3 (a): a hidden cell-level instance is not shown.
- D4 (a): REQ-050 is reworded and REQ-039 gets a note, which Jason applies to the docx.
- D5 (a): no switch.
- D6 (a): the ports get a hand-off when phase 1 lands.

Phase 1 was built the same day, by Fable with Opus reviewing. §6.1 records it, including the two known limits (L1,
L2). The ports: neither binds conditions or repeats yet. The rules went to core-ts for its CR-005 phase B, through the
portfolio, on 2026-12-06.

Proposed 2026-12-06, drafted on Jason's word ("yes, drop the guard and draft the CR"), after issue 707. Discussing
that issue's fix, Jason said: "od:RptPosCon is arguably buggy as it stands: you'd think the user would want the
position()<last() test done against what remains (ie not counting things removed by a condition evaluating to
false)".

Owner: Jason Harrop. Drafted with Claude Opus 5.5.

## 0. Summary

A position condition (`od:RptPosCon`) keeps a control in a repeat instance only where an XPath predicate on the
instance's position holds, e.g. `position()<last()` for a separator. Today, position and last count every instance
of the repeat. That includes instances whose whole content a false condition has removed, which the reader never
sees. A list whose last item is hidden ends with a dangling separator.

This conforms to the OpenDoPE v3 working draft (REQ-050), so the change is to the rule, not only to docx4j.

Proposed: position and last count only the instances which keep some content once conditions and repeats are
processed (§3). The rule is the same in all three binding implementations and in both reverter modes. The spec's
REQ-050 is reworded to match. The prune of issue 707 gets a note against REQ-039 (§4).

## 1. What happens today (VERSION_17_3_8, 51c1826d4)

### 1.1 The rule

The spec (`docs/OpenDoPE Specification v3 WD 2026 09 18.docx`, §8.3) says:

- REQ-039: a processor MUST produce exactly as many repeat instances as there are nodes selected by the repeat base.
- REQ-034: when a condition is false, a processor MUST remove the control's content. That is the condition's
  content, not the instance it stands in.
- REQ-050: a processor MUST evaluate a position condition against the nearest enclosing repeat instance. Position
  is that instance's one-based rank among its sibling instances with an identical tag, and last is the number of
  those instances.

All three binding implementations follow REQ-050:

- `bind.xslt`, about line 646: `$vNodeSet` is the identically tagged `w:sdt` siblings; `$pos` counts the preceding ones.
- `BindingTraverserNonXSLT.computeRepeatPosition` (line 230) counts siblings in the JAXB tree.
- `BindingTraverserStAX.scanRepeatPositions` (line 144) does the same in a streaming pre-scan, keyed by the
  instance's `w:id`.
- The expression is evaluated by `BindingTraverserCommonImpl.evaluateRptPosCon` (line 779), or in bind.xslt.

### 1.2 What a hidden instance looks like at bind time

The binding step runs after OpenDoPEHandler and OpenDoPEIntegrity, so what it counts depends on the reverter mode.

- With the reverter (the default, `docx4j.model.datastorage.OpenDoPEReverter.Supported=true`): a false condition
  stays as an `od:resultConditionFalse` control, and a repeat of no items as `od:resultRepeatZero`. Each is emptied
  by `emptyKeepingTableShape` (a cell-level one keeps an emptied cell; the integrity step may give a block-level one
  an empty paragraph). An instance whose content was all conditional holds only these placeholders. It is counted.
  `FLAG_BIND_REMOVE_SDT` later removes the placeholders with their content, so the reader sees nothing of the
  instance, but its count has already been used.
- Without the reverter: false conditions are deleted. Since the issue 707 fix (see §1.4), a block-level `od:rptd`
  instance or `od:condition` emptied this way is dropped by OpenDoPEHandler before binding, so it is not counted. A
  run-level, row-level or cell-level instance emptied this way stays, empty, and is counted.

### 1.3 The spec's own example

§8.3 renders "apples, bananas and cherries" with a run-level repeat. Each instance holds the name, ", " at
`position()<last()-1`, and " and " at `position()=last()-1`. Put each instance's content inside a condition (show
only fruit in stock) and hide one item. Both modes give the same output today:

| hidden | today | wanted |
|---|---|---|
| none | apples, bananas and cherries | apples, bananas and cherries |
| cherries | apples, bananas and␣ | apples and bananas |
| bananas | apples, cherries | apples and cherries |
| apples | bananas and cherries | bananas and cherries |

The issue 707 template, at block level (six items, only the third shown, separator "," at `position()<last()`),
gives "ITEM," where "ITEM" is wanted.

### 1.4 Issue 707 and this CR

Issue 707's fix (uncommitted at this draft: OpenDoPEHandler's `dropControlsEmptied`, Fable 5.2, 2026-12-06) makes
OpenDoPEHandler drop a block-level repeat instance or condition left empty by false conditions, without the reverter.

- **Blank lines:** the reverter-off output, controls removed, is then the reverter-on output: no blank line for an
  emptied item, in a cell or out of one.
- **Counting:** dropping instances before binding changes what REQ-050 counts. Fable first kept emptied items where
  a position condition counts them (a guard), so as not to change today's output. Jason decided to drop the guard:
  without the reverter, a block-level position condition then counts what remains. The reverter-on mode, and
  run-level instances in either mode, still count every instance.
- **Tests:** the issue 707 tests pin both behaviours. A test that the reverter-on mode still gives "ITEM," is meant
  to be inverted by this CR's phase 1.

## 2. What a template author can do today

Filter in the repeat's own XPath (`/fruit/item[instock='true']`): hidden items are then never instances, and
position and last count the shown ones. That is the right tool when a condition decides whether a whole item shows.
A condition inside an item is for content that is shown in some items and not others. But templates put the whole
item in a condition, as issue 707's reporter does (74 empty paragraphs in one real template). Template authors
can't be expected to know that this choice changes how positions are counted.

## 3. Proposed rule

An instance **is shown** when something in it is left to show once wrappers are looked through:

- **Placeholders are ignored.** A placeholder (`od:resultConditionFalse`, `od:resultRepeatZero`) is ignored, control
  and content.
- **Other content controls are looked through.** This covers a true condition, a nested instance and a plain
  control. Its `w:sdt`, `w:sdtPr`, `w:sdtEndPr` and `w:sdtContent` don't count; what it holds does. Without this, the
  placeholder control itself would make shown an instance which holds nothing but placeholders, and so would a true
  condition holding only placeholders.
- **Other wrappers which show nothing of their own** are looked through in the same way: `w:customXml`, and
  `mc:AlternateContent` with its branches.
- **Marks with nothing to show don't count:** `w:bookmarkStart`, `w:bookmarkEnd`, `w:commentRangeStart`,
  `w:commentRangeEnd`, `w:permStart`, `w:permEnd`, `w:proofErr`.
- **Anything else counts:** a paragraph (even an empty one), a run, a table, a row, a drawing.

The lists of wrappers and marks are to be settled in phase 1 (D1).

Position is the instance's rank among its shown sibling instances with an identical tag; last is the number of
those. A position condition in an instance that isn't shown has nothing to show, so its value doesn't matter.

Properties of the rule:

- A paragraph the template has in the instance outside any condition, even an empty one, makes the instance shown:
  the author put it there.
- A row instance holding a row is shown (a blank row is visible). A row-level instance which held only a false
  condition around its row holds nothing, or a placeholder, and is not shown.
- A cell-level placeholder keeps an emptied cell for the table's shape. That cell is inside the placeholder, so the
  instance isn't shown, though an empty cell is drawn (D3).
- Nested repeats: an instance holding only inner instances that aren't shown is not shown. A kept condition holding
  only placeholders likewise.
- The limit: an instance which hides its name but keeps a separator outside the condition is shown, and prints its
  separator. That is the template's doing; §2's filter is the cure.

The rule gives the same counts in both reverter modes: the reverter-on placeholders don't count, and the reverter-off
mode's emptied instances, dropped or left empty, don't either. Phase 1 found two exceptions without the reverter (§6.1,
L1 and L2).

### 3.1 Where it is computed

Today each binder counts in its own way, and the XSLT one is linear only because it counts preceding siblings by
exact tag (17.0.4 made it so; before, a repeat of 100 took about 29 s). Testing every sibling's subtree for content
at every position condition would make it quadratic again.

Proposed (D2): one pass in Java before binding works out each instance's shown position and the shown count of its
group, keyed by the instance's `w:id`, as `BindingTraverserStAX.scanRepeatPositions` already does for the raw counts.
Then:

- BindingTraverserNonXSLT and BindingTraverserStAX look positions up in that map.
- bind.xslt calls an extension function for them (it already calls into `BindingTraverserXSLT`).
- One rule, in one place, linear in the document.

To check in phase 1: every instance must carry a unique `w:id`. The StAX path already relies on this. OpenDoPEHandler
is to give each clone its own id; a template control without one is to be given one.

## 4. The spec

Proposed wording, for Jason to apply to the v3 working draft (D4):

- **REQ-050:** "A processor MUST evaluate a position condition against the nearest enclosing repeat instance, where
  position is that instance's one-based rank among its sibling instances with an identical tag which are shown,
  and last is the number of those instances. An instance is shown unless everything in it is removed by false
  conditions and repeats of zero items (in a processor which keeps markers for those, unless it holds nothing but
  the markers)." Then an informative note giving §1.3's example, and §2's filter as the way to hide whole items.
- **REQ-039, a note** for issue 707's prune: "A processor which keeps no marker for a false condition MAY omit a
  repeat instance, or a condition, which is left with no content once its conditions and repeats are processed; the
  instance document then has fewer instances than nodes."

## 5. Decisions for Jason

- **D1, what counts as content:** (a) §3's rule, with the lists of wrappers and marks settled in phase 1 (recommended); (b) only
  text, drawings and objects, so that an empty paragraph the template has doesn't make an instance shown. (b) second-
  guesses the template.
- **D2, where it is computed:** (a) one Java pass before binding, shared by the three binders (recommended); (b) each
  binder counts for itself. (b) keeps three copies of the rule in step, and in XSLT needs care to stay linear.
- **D3, a hidden cell-level instance:** (a) not shown, like any placeholder (recommended): the rule stays one rule,
  and a repeat across cells is rare; (b) shown, since its emptied cell is drawn.
- **D4, the spec:** (a) reword REQ-050 and add the REQ-039 note as in §4, Jason applying them to the docx, which has
  his uncommitted edits in the working tree (recommended); (b) leave the spec and record the departure here.
- **D5, a switch for the old count:** (a) none; a CHANGELOG line names the change (recommended). No template is
  known to want a hidden instance counted. (b) a property, e.g. `docx4j.model.datastorage.RptPosCon.countAll`.
- **D6, the ports:** (a) hand the rule to the TypeScript and Python ports when phase 1 lands, through the portfolio
  registry (recommended; they treat docx4j as their oracle); (b) leave them to find it.

## 6. Phases

- **Phase 1, the rule:**
  - The Java pass and the three binders.
  - Invert the issue 707 test that pins the reverter-on raw count.
  - New tests: §1.3's table at run level and block level, in both reverter modes and all three binders (as
    `RptPosConTraverserImplsTest` does), with and without `FLAG_BIND_REMOVE_SDT`; nested repeats; row-level; a
    cell-level placeholder; an instance with an empty paragraph outside its condition (shown); a repeat of 1,000
    items under a time bound.
  - Existing tests to stay green: `LastItemBindingInRepeatTest`, `RptPosConDuplicateRepeatTest`,
    `NestedConditionRptPosConTest`, `RptPosConTraverserImplsTest`, `TextBindParityTest`.
  - CLAUDE.md's model guidance points OpenDoPE binding work at Fable.
- **Phase 2, the spec and the ports (DONE 2026-12-06):**
  - The edit to the working draft (D4): §4's wording, made as tracked changes on Jason's word ("can you edit the spec
    for me?"), accepted by him, committed at 10e172bc3 with the md and pdf derived from it.
  - The registry entry and the hand-off to the ports (D6): sent through the portfolio (registry 4f4f2b9, aec4c64).
    Neither port binds conditions or repeats yet; core-ts's CR-005 phase B is to take the rules.

### 6.1 Phase 1, as built (2026-12-06; Fable 5.2 built, Opus 5.5 reviewed)

The design:

- **The rule:** it is held once, in `RepeatInstancePositions` (package-private, new). Its `Scanner` works over start
  and end element events; three feeders drive it: a stream reader, a DOM tree and a JAXB tree. Each instance maps to
  its position and last among the shown instances with the same parent element and exact tag (position 0: not
  shown). A shown inner instance makes its outer instance shown.
- **The scan:** it runs on a part's first lookup, so a part with no position condition costs nothing in the XSLT and
  NonXSLT binders. It runs per part, so headers and footers are covered.
- **BindingTraverserNonXSLT** scans its JAXB tree and keys instances by object identity, so `w:id` plays no part;
  `computeRepeatPosition` is gone.
- **BindingTraverserStAX:** the shared stream scan replaces `scanRepeatPositions`, still without unmarshalling. It is
  keyed by `w:id` for the outermost instances it hands over. Nested instances are resolved by the fragment's own JAXB
  scan.
- **bind.xslt:** one extension call, `BindingTraverserXSLT.repeatPositionConditionHolds`, replaces the count and the
  `mode="myeval"` template, which is removed with the `dyn` namespace only it used. The scan is over the DOM when the
  part is unmarshalled, otherwise over a stream reader. A bind.xslt of your own keeps the old count unless it makes the
  same call (CHANGELOG).
- **The expression** is evaluated once per (expression, size), not once per control: `evaluateRptPosCon` gained a
  cached overload.
- **Unique ids (§3.1's check):** OpenDoPEHandler now gives every instance a `w:id` no other instance has.
  - Instance 0 keeps the template's id, for the reverter, unless it has none or an earlier instance has it.
  - A random id an instance already has is drawn again.
  - Where a key is still missing or shared (a document preprocessed by an older docx4j), the position condition is
    kept and one warning is logged. Nothing throws.
- **The reverter** matches instance controls by id and never reads od:RptPosCon. It is unaffected, as a new test
  (bind, revert, compare the tags) shows.

D1's lists:

- **Looked through:** a `w:sdt` that is not a placeholder, its `w:sdtContent`, `w:customXml`,
  `mc:AlternateContent`, `mc:Choice`, `mc:Fallback`.
- **Never counted:** the property subtrees `w:sdtPr`, `w:sdtEndPr` and `w:customXmlPr`.
- **Placeholders:** a tag key `od:resultConditionFalse` or `od:resultRepeatZero`. `w15:resultRepeatZero` is not a
  placeholder, because Word shows that section.
- **Marks that don't count:** EG_RangeMarkupElements (bookmarks, comment ranges, move ranges, the custom XML range
  marks) and `w:permStart`, `w:permEnd`, `w:proofErr`.
- **Counted, even when empty:** everything else, `w:ins`, `w:del`, `w:hyperlink`, `w:smartTag` and `w:fldSimple`
  included.

Tests:

- **`RptPosConShownInstancesTest`** covers 3 binders × reverter on or off × controls removed or kept. It has 240 runs,
  21 skipped by design. Before the change, 126 of its first 216 runs failed.
- **`RepeatInstancePositionsTest`** (8 tests) checks the rule directly: the feeders agree; ids missing or shared.
- **`EmptiedRepeatItemWithoutReverterTest`:** issue 707's reverter-on raw-count test is inverted ("START ITEM END").
- **Suites:** core-tests 3,383, 0 failures. docx4j-export-fo-tests doesn't bind.

Timing: a whole bind of 2,000 instances, best of 3. bind.xslt went from 26.9 s to 5.5 s; NonXSLT and StAX from about
7.5 s to 3.7 s.

Known limits, both without the reverter only:

- **L1, a hidden cell-level instance is counted.** The false condition is deleted, OpenDoPEIntegrity gives the
  emptied instance a cell, and at bind time that cell looks like a template's blank cell. D3 holds with the reverter.
  A fix needs a marker from the handler, or the scan run before the integrity step. A repeat across cells, with a
  condition around each cell, is rare.
- **L2, a plain control emptied inside an instance makes it shown.** The integrity step gives it a paragraph. This has
  the same cause as issue 707's kept plain wrapper.
- **The stated limit stays.** The shown test ignores position conditions: a control which its own position condition
  will remove still makes its instance shown. This avoids circularity.

For the ports (D6): the rule is `RepeatInstancePositions.Scanner`. The id guarantee matters only to an implementation
which looks instances up by `w:id`.

## 7. Risks

- **Existing templates change in the default mode** wherever a position condition sits in a repeat whose items can be
  wholly hidden. Every such change is one this CR calls a fix, but it is a change: CHANGELOG, and D5.
- **The reverter.** OpenDoPEReverter rebuilds a template from an instance. Counting changes which position
  conditions are kept in the instance, not the instance's structure. To be checked in phase 1, with the reverter's
  tests.
- **Speed:** §3.1 keeps it linear; phase 1's time-bounded test holds it there.
