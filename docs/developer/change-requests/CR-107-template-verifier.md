# CR-107: a verifier for OpenDoPE and data-bound templates

Status: PROPOSED 2026-12-30, for after 17.3.10. Nothing built. D1 to D7 (§5) await Jason.

Asked by Jason, 30 December 2026: "maybe we need a template verifier which can go through the docx and check each bound
template is good", and "yes, make the smaller change, then draft the verifier CR".

Owner: Jason Harrop. Drafted with Claude Opus 5.6.

## 0. Summary

A docx template can be wrong in ways its author isn't told about. docx4j, and its ports, either carry on as Word would, with a
line in a log, or fail while a document is being generated. Neither reaches the author, who is the one person able to fix it.

This CR proposes a check run on the template itself, by the author or in a build. It lists what is wrong, where, how bad it is
and what to do. Binding stays lenient unless asked to be strict.

## 1. Why

Jason's point: carrying on where a template is wrong (CR-106's bound rows, for one) is graceful degradation, and arguably
throwing is better, since the template's author should fix it. Both have a cost:

- **Carrying on hides the fault.** The only sign is a WARN in a log the author may never see.
- **Throwing reaches the wrong person.** It happens when a document is generated, perhaps long after the template was written,
  to somebody who can't change it. For templates in use today it would be a regression.
- **Some faults depend on the data.** Until CR-106 §5, XHTML round a cell bound well with every value but an empty one, so a
  template could pass its author's tests and fail in production.

What happens today, by reading the code at 164b1f93b:

| In the template | Today |
|---|---|
| A tag naming a condition that doesn't exist | Fails, naming it |
| Conditions that refer to each other in a circle | Fails, naming it |
| A repeat naming an XPath that doesn't exist | Fails, naming the repeat |
| A binding whose XPath entry doesn't exist | A line in the log |
| Two XPath or condition entries with one ID | A line in the log |
| A `w:dataBinding` round a row or several cells | Left as it is, with a WARN (CR-106) |
| XHTML or a Word document bound round a row | Fails, naming the control (CR-106 §5) |

`OpenDoPEIntegrity` isn't this: it mends the generated document. Nor is `Inspect` (CR-050), which looks for hidden content in
any docx.

## 2. What it checks

Each problem has a code, a severity, a location (part, control `w:id`, title, tag) and a sentence saying what to do. An
**error** means documents made from it will fail, or be wrong or unreadable in Word. A **warning** means it may surprise.
"REQ" is the OpenDoPE specification's number.

**A. References**
- error: a tag naming an XPath, condition, repeat or component entry that doesn't exist; a condition naming a missing one, or
  itself through others (REQ-029).
- error: an entry with no content; two entries with one ID.
- warning: an entry nothing uses.

**B. Expressions and data**
- error: an XPath that doesn't compile, or uses a prefix its mappings don't declare.
- error: a store item ID naming no part, with no part its XPath fits. Warning where one fits, since docx4j then guesses (CR-058).
- warning: an XPath that finds nothing in the template's own sample data. It may be a typing mistake, or an optional node.
- error: a binding inside a repeat that doesn't start with the repeat's own path (REQ-078). Every item would show the same value,
  and nothing would say so.

**C. Where the control is**
- error: a control with a `w:dataBinding` round a row or several cells: Word repairs the file (CR-106).
- error: XHTML or a Word document bound round a row. Warning round a cell, which docx4j binds though the specification asks for
  the control to be inside it (REQ-057, REQ-060).
- error: a bound control that isn't a repeating section, holding other bound controls that binding would remove. A bound control
  round a table is the common case.
- warning: XHTML with block content in a run-level control, of which only the first paragraph's text is kept.
- error: a condition or repeat whose removal would leave a table Word can't read, where docx4j's integrity step doesn't mend it.

**D. Tags and properties**
- error: more than one of `od:condition`, `od:repeat`, `od:component` in one tag (REQ-007); a condition or repeat on a control
  with a `w:dataBinding` (REQ-008).
- error: a parameter only a processor writes, such as `od:rptd` (REQ-077): this is a generated document, not a template.
- warning: no version or boolean conversion mode declared (REQ-009, REQ-031); an `od:` parameter that isn't known, which is
  probably misspelt; two controls with one `w:id`, which reverting depends on (REQ-071).

**E. A trial run** (optional, since it is slower)

The template is generated in memory, and each result checked for what Word can't read (REQ-066):
1. with its sample data;
2. with every bound value empty;
3. with every repeat at none, one and two items;
4. with every condition true, then every one false.

These are one run per setting, not every combination. This part catches what nobody has thought to write a rule for: run 2 would have
found CR-106 §5.

## 3. How it is used

```java
TemplateReport report = TemplateVerifier.verify(pkg);          // the rules, A to D
TemplateReport report = TemplateVerifier.verify(pkg, options); // with the trial run, or with real sample data
if (report.hasErrors()) System.out.println(report.markdown());
```

- **In a build:** a command line in the bundle, as `org.docx4j.diff.Compare` has, whose exit code says whether there are errors.
- **While binding:** a property, off by default, makes `Docx4J.bind` run A to D first and throw one exception listing every error.
- It never changes the package it is given.

The names are proposals.

## 4. Phases

- **Phase 0:** run a prototype of A to D over the OpenDoPE templates we have (docx4j's samples and tests, and the ports'). A
  template known to work that reports an error means a rule or its severity is wrong. This settles the list in §2.
- **Phase 1:** A to D, the report, tests with one small template for each code, and the Getting Started section.
- **Phase 2:** the trial run, and the command line.
- **Phase 3:** the strict option when binding.
- **Phase 4:** hand-offs. The codes and the test templates go to docx4j-core-ts and docx4j-python. core-ts's matters most for
  authors, since an add-in or web editor could show the problems as they work.

No layout changes, so no fidelity gate. A rule that says what Word does rests on a measurement already made, or on a Word round.

## 5. Decisions for Jason

- **D1. Strict when binding: off by default?** Recommended: yes. Existing templates go on working.
- **D2. Is a control docx4j copes with, but Word repairs, an error?** Recommended: yes. The verifier speaks to the author, who
  can fix it; the leniency is for everybody else.
- **D3. Plain Word data binding as well as OpenDoPE?** Recommended: yes, since bound rows are a Word fault with no OpenDoPE in
  them. A template with no OpenDoPE parts gets only the rules that apply.
- **D4. The trial run: off unless asked for?** Recommended: yes in the API, on in the command line.
- **D5. Where do the codes live?** Recommended: an appendix to the OpenDoPE specification, so that every tool reports alike.
  Otherwise in a table here.
- **D6. Which release?** Recommended: 17.4.0 or the next after 17.3.10, whichever comes first; it only adds.
- **D7. Should CR-106's leniency change?** Recommended: no.

## 6. Risks

- **False alarms.** An author who sees errors on a template that works stops reading them. Phase 0 is there for that, and
  anything uncertain is a warning.
- **Rules that drift from the binders.** A rule should call the binder's own test where there is one, as
  `isBoundRowOrCells` is.
- **It can't prove a template good.** It doesn't know the real data. The documentation must say so.
