# CR-105: equation content inside a content control or a hyperlink, kept through a read and a save

Status: PROPOSED 2026-12-29, a draft for Jason's review. Low priority; nothing waits for it. D1 to D5 are open (§4).
Nothing is built.

Asked by Jason through the docx4j-generated-objects-ts session, 29 December 2026: draft the schema change.

Owner: Jason Harrop. Drafted with Claude Opus 5.6.

## 0. Summary

Word lets part of an equation sit in a content control (`w:sdt`) or a hyperlink (`w:hyperlink`): a placeholder, a check
box, a linked symbol. docx4j's schema has neither among an equation's elements, so **docx4j drops the whole control or
link, with the maths in it**, when it reads the part. A save then writes the equation without it. PDF and HTML output are
made from the same model, so they can't show it either (not measured).

It is rare: 18 of 3,242,806 documents, 14 of them with maths in Word's form (`m:r`) inside.

## 1. What docx4j does today (measured 29 December 2026, at 16fcce99f)

Six built documents, loaded, read and saved, in both `docx4j.jaxb.mc.onLoad` modes, which agree:

| The equation holds | After a read and a save |
|---|---|
| `m:oMath/w:sdt` holding `m:r` | the control and its run gone |
| `m:oMath/w:hyperlink` holding `m:r` | the link and its run gone |
| `m:e/w:sdt` (a `w14:checkbox`) holding `m:r` | gone |
| `m:e/w:hyperlink` holding `m:r` | gone, and `m:e` left empty |
| `w:sdt` holding a structure (`m:f`) | gone |
| `w:sdt` holding `w:r`, which ISO's schema allows | gone |

- `EG_OMathElements` is the maths elements and `w:EG_RunLevelElts`; ISO's has `w:EG_PContentMath`, whose content controls
  and hyperlinks hold `w:r` and the like. So docx4j lacks ISO's form as well as Word's.
- In the TypeScript model, by its session's account, the control or link is kept and only the maths inside is lost.

## 2. How often (the portfolio, 29 December 2026)

`m:r` in a `w:sdt`: 9 documents, 16 elements. In a `w:hyperlink`: 5 documents, 33 elements. Both occur in `m:e` as well as
directly in `m:oMath`. Those 14, by objects-ts's account,
all name Word as their producer. Four more documents have a hyperlink in an equation with no `m:r` in it, which docx4j drops
too. `w:smartTag`, `w:fldSimple` and `w:customXml` in an equation: none
counted, so not asked for.

## 3. The change

As CR-088 and the nested maths revisions did, a type of its own rather than a change to a shared one. The names are
proposals:
- `CT_SdtMathRun`: `w:sdtPr`, `w:sdtEndPr`, and a `w:sdtContent` of type `CT_SdtContentMath`;
- `CT_MathHyperlink`: `w:hyperlink`'s attributes;
- the content of both: `m:EG_OMathElements`, and `w:r`;
- `EG_OMathElements` admits `w:sdt` and `w:hyperlink`, of those types.

Both elements are in the `w` namespace, so `wml.xsd` takes two new groups: one with the two elements, which
`m:EG_OMathElements` refers to, and one with the content of both types. That content's property is named `Content`, as
`P.Hyperlink`'s and the other `w:sdtContent` types' is, so that both can implement `ContentAccessor`.

objects-ts dry-ran its regeneration from this shape (29 December 2026, by its account, D1 (a) and D3 included): the
controls and links are kept, ordinary paragraphs' types are unchanged, and none of its 341 fidelity hashes moves. JAXB's
side, and Word, aren't tested.

Then the readers of equations go into the two: the text model, OMML to MathML and to LaTeX, the anonymiser, tracked
changes, and the FO and HTML output, where a link should stay a link if that is cheap (D4). The binding of content
controls (OpenDoPE) doesn't look in equations, and this doesn't change that.

## 4. Decisions (owner: Jason; recommendations)

- **D1. Where the maths is admitted:**
  - (a) in types of their own, used only in equations (§3);
  - (b) in the shared `w:sdtContent` and `w:hyperlink`, which would also admit `m:r` in ordinary paragraphs, where Word
    was never seen to write it, and change classes many callers use.

  Recommendation: (a), the way the nested maths revisions went.
- **D2. `SdtElement`.** `CT_SdtMathRun` implements it, so that code going through content controls finds these too. The risk
  is a caller that puts block or run content into one. Recommendation: yes, with the javadoc saying what it may hold.
- **D3. ISO's `w:r` in them:** admitted too. Recommendation: yes; it costs one element and loses nothing.
- **D4. Output:** the content drawn as part of the equation. The link itself in PDF and HTML only if it needs no change to
  the equation renderer. Recommendation: yes.
- **D5. When:** after 17.3.10, with the next change to the schema, so that the ports regenerate once. Recommendation: yes.

## 5. Phases

- **Phase 0:** a Word round on the six documents: which Word opens silently and what it writes back.
- **Phase 1:** the schema, a clean regeneration, round-trip tests in both load modes. objects-ts has dry-run
  its regeneration already (§3).
- **Phase 2:** the readers and the output, with the suites and a fidelity gate.

## 6. Hand-offs

- docx4j-generated-objects-ts: the schema names, before phase 1 is built.
- docx4j-python and docx4j-core-ts: told when phase 1 lands. The portfolio: the registry entry.
