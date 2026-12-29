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
- **A row** fails with each binder, whatever the data, as a `Docx4JException` which names the control and says what to do. The
  template is wrong, and the OpenDoPE specification (REQ-057) puts such a control at block level or inside a cell.

Tests: `TagBoundCellAndRowTest` (the altChunk route). The ImportXHTML route gives the same shapes, checked with ImportXHTML
17.3.10-SNAPSHOT outside the build. Not opened in Word yet: a cell whose only block is a `w:altChunk` is written as before.
