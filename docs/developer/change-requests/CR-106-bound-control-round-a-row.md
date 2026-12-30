# CR-106: a bound content control round a table row is left as it is

Status: DONE 2026-12-29, for 17.3.10 (Jason, through the portfolio: "linked table rows: have docx4j fix it now"). Its
counterpart is docx4j-python's CR-049, whose Word round measured it.

Owner: Jason Harrop. Drafted with Claude Opus 5.6.

## 1. What was wrong

A control with a `w:dataBinding` can stand round a whole table row (`w:sdt` holding `w:tr`), or round several cells. docx4j's
binders wrote the bound value into the first cell and took out the others, as `bind.xslt` always had. The other cells' text
was lost, and a row of one cell was left in a table of more.

## 2. What Word does

docx4j-python's round `cr049-w0` (Word 365, 16.0.20326, 29 December 2026; its CR-049 section 7.1):

| The bound control is round | Word opens it |
|---|---|
| a row: 11 shapes, one cell holding the value already among them | repaired, every one |
| several cells | repaired |
| one cell of one paragraph | silently |
| one cell of two paragraphs | repaired; cut to one, as docx4j writes it, silently |
| a 2 x 2 table | repaired; cut to one cell, as docx4j writes it, silently |

A `w:text` control round a row is repaired with no binding too (the counterpart's round `cr049-w1`, `unbound-row`), so taking
the binding off would not help. docx4j never does that and leaves the `w:text`: where it takes a binding off, for a hyperlink,
the `w:text` goes with it. Nor does it make a `w:text` control round a row of its own (`AbstractMigrator`'s are run-level).

So nothing a binder writes into a bound row makes a file Word reads without a repair, and docx4j's cut lost text for
nothing. The template is already at fault: docx4j doesn't cause it.

## 3. The change

- `BindingTraverserCommonImpl.isBoundRowOrCells`: a control with a `w:dataBinding` or a `w15:dataBinding`, round a row or round
  more than one cell (through controls inside it; an `mc:AlternateContent`'s branches are versions of one thing). Not a
  `w15:repeatingSection` or its item. Nor an `od:RptPosCon`, whose `w:dataBinding` is a condition on the item's position, not a
  value (corrected 30 December 2026: until then bind.xslt showed a row for the last item only in every item).
- All three binders (`bind.xslt`, the default, StAX) leave such a control as it is, properties and all, with one WARN naming
  it by its title, else its tag. The controls inside it are bound.
- `UpdateXmlFromDocumentSurface` passes over it: its text is the template's, not data.
- Unchanged: one cell, a cell of several paragraphs, a block-level control holding a table (what docx4j writes for each opens
  silently), a control bound by its `od:xpath` tag alone, which Word doesn't bind, and repeating sections.

`w15:dataBinding` round a row (not a repeating section) isn't measured; it is treated alike.

**What it costs:** a program that doesn't refresh bound controls shows the row's old text. The WARN says what to do instead: a
control in each cell.

## 4. Tests

`BoundRowTest`, over eleven of the round's files (`OpenDoPE/bound-rows/`), with each binder; `BoundControlShapesTest`'s row case
now expects the row unchanged. No OpenDoPE template in core-tests has a bound row.

## 5. A control bound by its tag to XHTML or to a Word document (30 December 2026)

Such a control has no `w:dataBinding`, so section 3 doesn't cover it. docx4j-core-ts found, by reading, that XHTML round a cell
or a row could be written with no `w:tc` or `w:tr`. Run over each shape, with ImportXHTML and without, `Docx4J.bind` threw, for
the whole document ("Problems ensuring integrity", "Problems applying bindings"), as 17.3.9 and 17.0.4 do:

| Control round | Default binder | bind.xslt | StAX |
|---|---|---|---|
| a cell, XHTML | bound | threw | bound |
| a cell, XHTML empty, or not converted | threw | bound, the `w:tcPr` lost | an empty cell, no placeholder |
| a row, XHTML or a Word document | threw | threw | the row lost |

Now (Jason, 30 December 2026: "yes, make the smaller change"):

- **A cell** is bound by each binder: what is converted goes inside the cell there is, which keeps its `w:tcPr`, and is given a
  last paragraph where it would end with a table (`docs/developer/word-table-rules.md`). Of several cells the first is bound, and
  the others are kept. Whether the value is empty depends on the data, so a template's author may never see it fail.
- **A row** is left as it is by each binder, whatever the data, with a WARN which names the control and says what to do, and the rest
  of the document is bound. The template is wrong, and the OpenDoPE specification (REQ-057) puts such a control at block level or
  inside a cell. (In 993539fde it failed, naming the control. Jason, later the same day, through the portfolio session: "warn
  instead of failing on a row linked to XHTML". A row linked to a Word document goes the same way.)

Tests: `TagBoundCellAndRowTest` (the altChunk route). The ImportXHTML route gives the same shapes, checked with ImportXHTML
17.3.10-SNAPSHOT outside the build. Not opened in Word yet: a cell whose only block is a `w:altChunk` is written as before.

## 6. More than one value's place (30 December 2026)

The same answer for every control linked to one value and round more: Jason, through the portfolio session, on
`bound_controls_round_more_than_one_value.md`: "for docx4j 17.3.10, I would like to get as much correct as possible, rather than
deferring to a later release". `LinkedPlace` is the one test of it, for the binders (`bind.xslt` states it again), writing back
to the data, and the text model.

| The linked control holds | Until now | Now |
|---|---|---|
| a table of more than one cell | cut to one cell | left, with the WARN |
| a table and a paragraph | cut to a table of one cell | left, with the WARN |
| a cell holding a table | cut to one paragraph, the table deleted | left, with the WARN (P10) |
| other controls | the value written over them | left, with the WARN; the linked ones inside are bound |
| nothing but another control | `Docx4J.bind` threw | left, with the WARN; the inner one is bound |
| a bookmark, then a paragraph or a table of one cell | threw, but for `bind.xslt` | bound |

- A control inside whose tag only states OpenDoPE structure (`od:condition`, `od:repeat`, `od:rptd`, `od:RptPosCon`, `od:component`)
  doesn't count: such controls are still there when values are written, and the field round one is filled as before.
- **`repair: word`:** of a table and a paragraph Word keeps the last (round `cr049-d`), and so does docx4j. The part is repaired first as Word does (`LinkedPlaceRepair`), then bound. What Word keeps is kept: where the
  stored text is the value already, where a placeholder shows an empty value, and where the link is to an element holding others. A
  row's control goes round the one cell left, since Word repairs its own form again. A save writes it without a bind too (section 8).
- **Linked by its `od:xpath` tag alone,** plain text: left alike (Jason, the same way: "leave tag-only fields around rows and tables
  unfilled with a warning"). Word doesn't act on the tag, so there is no repair to avoid; the reason is that a template's content
  isn't deleted. A template could have relied on the old cut, above all round a row of one cell: of 1,893 Word files on hand, 68 with
  OpenDoPE tags, none does. The CHANGELOG says to check.
- **XHTML or a Word document,** linked by the tag, may take the place of anything but a row, controls inside it included.
- **Bookmarks and comment ranges** beside the control's paragraph are kept by the default binder and StAX, as in 17.3.9; an earlier change
  for 17.3.10 (6a52e7820) dropped them, which left half a bookmark where the other half is outside. `bind.xslt` drops them, and all three drop
  those inside the paragraph, as before: Word isn't measured there.
- Unchanged: several paragraphs are one value's place, and are cut to one; an explicit `w:richText`, which docx4j doesn't fill
  (CR-072 D6).

Measured by Word 365, rounds `cr049-w0`, `cr049-w2` and `cr014-nc`. Over the rounds' 99 files, in `none` and `word`, what is read
before binding is what each binder writes, and in `word` what Word saved, but for: files with no data; an empty value, for
which binding writes a placeholder; an explicit `w:richText`; and Word's joining of the next paragraph to a control of two
paragraphs linked by `w15:dataBinding`. Tests: `LinkedPlaceTest`, over 35 of the files, and `TagBoundCellAndRowTest`.

## 7. Draft: the OpenDoPE specification

For Jason to read. Nothing in `docs/OpenDoPE Specification v3 WD 2026 09 18.docx`, the master, is changed yet. Requirement and
recommendation numbers are the next free ones.

**"Plain Text Values", the first paragraph.** For:

> The value replaces the control's content. The processor keeps the control's structure: a control whose content is a paragraph, cell, row
> or table keeps that element and its properties, and the value goes into its first paragraph. A run-level control receives runs directly.

read:

> A control linked to a value stands round one value's place: runs, one or more paragraphs, one table cell, or a table of one cell. The value
> replaces what is there. The processor keeps the control's structure: a paragraph, cell or table of one cell keeps its properties, and the
> value goes into its first paragraph. A run-level control receives runs directly.
>
> `REQ-079` A template **MUST NOT** place a control linked to a plain text value round more than one value's place: round a table row, several
> cells, a table of more than one cell, a table and a paragraph, a table cell which holds a table, or other content controls. A control whose tag only states a condition, a
> repeat, a position condition or a component doesn't count as one of those other controls.
>
> `REQ-080` Where a template does, a processor **MUST** leave that control and its content as they are, **MUST** still bind the controls inside it, and
> **SHOULD** give a warning naming it.
>
> **NOTE** This holds for a `w:dataBinding`, a `w15:dataBinding` and an `od:xpath` tag alike. Up to the working draft of 18 September 2026 the value
> replaced a whole row or table, and the text of its other cells was lost. Word can open a document with a `w:dataBinding` placed so only through a
> repair, which deletes the same text.

**"XHTML" and "Word Fragments".** After REQ-058 and REQ-059:

> `REQ-081` Where such a control is round a table row, a processor **MUST** leave the row as it is, and **SHOULD** give a warning naming the control.

**"Position Conditions".** After REQ-051:

> `REC-010` A template **SHOULD** use a position condition round text or paragraphs, such as the separators of a list.
>
> `REC-011` A template **MAY** place a position condition round a whole table row, and **SHOULD NOT** place one round table cells.
>
> **NOTE** Round a row it helps only where each instance has several rows, one of which depends on position: a spacer or a "continued" row between items but
> not after the last, or a heading row for the first item only, which is usually better outside the repeat. For rows of alternating design a table style's
> banding is better. Round cells it takes them out of some rows and not others, which leaves the table ragged; the one use is a separator column where
> columns are repeated.
>
> **NOTE** An ordinary condition can often do the same by testing the data: `boolean(/invoice[1]/items/item[1]/following-sibling::item)` is true for every item but
> the last, in each boolean conversion mode. It counts the nodes in the data, though. A position condition counts the instances shown (REQ-050), so it is still right
> where the last item is hidden by a condition of its own, and it needs no change for a repeat over a filtered list.

**Also there** (Jason, 30 December 2026: "decisions as recommended", P9):

> `REC-012` A template **SHOULD NOT** give a position condition's control a `w:dataBinding` or a `w:text`.
>
> `REQ-082` A processor **MUST** ignore a `w:dataBinding` on such a control: it doesn't link the control to a value.
>
> **NOTE** Authoring tools have written the condition's expression there as well as in the XPaths part. Word can't evaluate it, and where the control is round a
> table row, the `w:text` alone makes Word offer to repair the document.

**What was run** (docx4j 17.3.9): three items, a data condition as above and a position condition `position()<last()` beside each other. In the Java, XPath 1.0 and
XPath 2.0 modes both hold for the first two items. With the third hidden by its own condition, the data condition still holds for the second item, and the position
condition doesn't.

## 8. A save after a repair mode (30 December 2026)

Decided by Jason ("decisions as recommended", P7 of `bound_controls_round_more_than_one_value.md`, section 4.1): what a repair mode reads, a
save writes, so that Word opens the file without asking.

| The mode, given when opening the file | What a save does to such a control |
|---|---|
| `word` | Word's repair, the value written: `LinkedPlaceRepair`, then the default binder on the controls it left |
| `all` | the `w:dataBinding`, or the `w15:dataBinding` unless its node holds a whole document, is taken off, and the type with it; the content and the tag stay |

- **Only the caller's choice counts:** `OpcPackage.isRepairModeChosen()`, set by the load where `LoadOptions` or `Load3.setRepairMode` gave a mode. Not the
  property, nor a later `setRepairMode`, which is for the save gate. `clone()` and `Docx4J.bind`'s reload carry it. A Flat OPC load, which ignored the mode, takes it now.
- **Where:** `OpcPackage.beforeSave()`, which every way of saving calls where it called the save gate; not `FlatOpcXmlCreator`, which exporters use, nor a clone.
- **Parts:** the main part, headers, footers, footnotes, endnotes and comments. One never read is told by its bytes, then on a copy, and is read for good only if
  something in it is to be repaired: any other is still written byte for byte.
- **Not done:** at `word` a control whose content Word keeps, and in both modes one of several paragraphs. Such a file is saved as it came, and Word asks.
- The log names each control changed, and at `word` what it held. Where the package is signed it says the signatures won't verify.

Over the rounds' 104 files, in each mode, the text read before the save is the text of the saved file in 311 of 312 cases; the other is an empty value, for
which the placeholder is written. Tests: `LinkedPlaceSaveTest`.

**Linked by `w15:dataBinding`, with no type, to plain text** (docx4j-python's round `cr049-e`): Word opens it without asking, and deletes all but the value; for a row, cells or a
table it also draws the next paragraph or cell into the control. So `all` takes that link off too, which c2b7d3d72 didn't (Jason: "do the 2 fixes"). It stays where the
node holds a document, or where there is none. Round nothing but another control, Word leaves the outer value, where with a `w:dataBinding` it leaves the inner one's: read,
bound and saved so at `word`. Not measured, and treated alike: an explicit `w:richText`, for the first; a `w:text`, for the second, as with a `w:dataBinding`.

Word 365 opened docx4j's own saved files silently, all 67 (32 saved at `word`, 35 at `all`), each run twice, with no text lost (round `cr106-w2`, 30 December 2026). The five shapes linked by `w15:dataBinding` with no type,
saved in both modes, opened silently too, their text kept and nothing drawn into the control (round `cr106-w3`, the same day).
