# CR-088 phase 0: what Word does, and how often the forms occur

Measured 29 December 2026. Word 16.0.20326.20440 on the VM, saving each probe as docx and pdf (round `cr088-w1`,
11 probes and two controls, every one opened silently; `cr088-w2` for the alphabets, §3; `cr088-w3` for
docx4j's saves of p03, p04 and p09, and for more Greek numerals). The probes are built from
scratch and are valid to ISO's schemas (with each `mc:Choice` taken). docx4j's side is at 6ba991b67. The counts are
the portfolio's, over the 3,242,806 kept documents (§2 of the CR).

## 1. The password attributes (p01, p02)

- Unexplained: Word's save of both has `w:documentProtection w:edit="readOnly" w:enforcement="0"` and no password in
  either form. docx4j's check accepts the probes' passwords, so the hashes are not the cause. The bridge's code
  lifts no protection; it does open the file read-only, and whether that matters isn't measured. So this isn't yet
  "Word drops the password on a save": a Save As by hand would settle it. Which form Word keeps where a file has both
  is open too.
- What Word writes is known from the counts instead: of the 132 documents with ISO's form, 111 name Word 16 as
  their producer, 7 Word 15, 3 Word 12, 2 Word 14, and 9 no application. None has the older form too.
- Algorithms: SHA-512 in 79, SHA-256 in 46, SHA-1 in 7. Spin count 100,000, but 50,000 in 3.

## 2. `w:cnfStyle` (p03, p04, p09)

- **Word reads neither form.** Eleven tables were given the twelve alone, `w:val` alone, both, or neither, right
  or naming the wrong row and column. All eleven are drawn alike, by position, and Word's save writes both forms, right.
- A Strict document's save as transitional has both forms.
- So D5 is docx4j's own choice, and is (a) as decided: the attributes where any is present, else `w:val`. An element with
  neither counts as absent, and the position decides (this is D10's (b)).
- **The corner bits.** The bits after Band 2 Horizontal are NE, NW, SE, SW (ECMA-376 2nd edition, Part 4, the
  attribute added to Part 1 §17.4.8). docx4j read them as NW, NE, SW, SE; found by the portfolio's count. No output is
  affected, by reading the code: the row and column bits alone are used, and the corners derived from them.
- Counts: 41,958 documents have the twelve. 178 (825 elements) have them with no `w:val`: Word for Mac 2011 in 132,
  "Microsoft Word 12.0.0" in 27, Word 16 in 18 (5 of them Strict), Word for Mac 15 in 1. The commonest is a row's
  `w:firstRow="1"` alone (159). With the corners in the right order the two forms disagree in 84 elements.

## 3. `w:numFmt` (p05 to p08)

What Word draws, and what its save writes, for a level's `w:numFmt w:val="custom"`:

| `w:format` | Word draws | Word saves |
|---|---|---|
| `01, 02, 03, ...` | 01, 02 .. 99, 100 | `decimalZero`, no `mc:AlternateContent` |
| `001, 002, 003, ...` | 001 .. 099, 100 .. 999, 1000 | as given |
| `0001, ...`, `00001, ...` | the same, to four and five digits | as given |
| `一, 二, 三, ...` | 一, 二, 三 | `japaneseCounting` |
| `a, b, c, ...`; `A, B, C, ...`; `1, 2, 3, ...`; six digits; `001, 002, 003` with no `...`; with no spaces; with `…`; `010, 011, 012, ...`; `x, y, z, ...` | decimal | `decimal` |
| none | decimal | `decimal` |

- **An unknown format is decimal, not the Fallback** (the probes' Fallback was `upperRoman`). D7 says the
  Fallback; Word's own Fallback is always `decimal` in these saves, so the two differ only for another producer's file.
- Bare (`custom` with no `mc:AlternateContent`): silent, numbered the same, and saved with one.
- `bahtText` and `dollarText`: decimal, and saved as `decimal`. No document in the count has either.
- docx4j today loses more than the CR says: a bare `custom`, `bahtText` or `dollarText` is saved as `<w:numFmt/>`,
  with no `w:val`, which is invalid.
- Counts, documents by format: `α, β, γ, ...` 932; `001, 002, 003, ...` 74; `a, ç, ĝ, ...` 53; `а, й, к, ...` 32;
  `Α, Β, Γ, ...` 22; `0001, ...` 19; `00001, ...` 3; `A, Ç, Ĝ, ...` 2; no `w:format` 1.

### 3.1 The alphabets (round cr088-w2)

Each format of the count numbered from 1 to 70, and from 98, 700 and 1000. Word's save keeps all five as given.

- `α, β, γ, ...` and `Α, Β, Γ, ...` are **Greek numerals**, not the alphabet: 6 is `στ` (`ΣΤ`), 10 `ι`, 11 `ια`, 20 `κ`,
  90 `ϟ` (`Ϟ`), 100 `ρ`, 900 `ϡ` (`Ϡ`). Thousands are a comma and their numeral: 2000 is
  the mark and `β`. 9999 is the last: 10000 is `α` again, 19999 too, and 20000 `β` (round `cr088-w3`, 60 values each
  of the small and the capital letters, to 32766; all follow this).
- `a, ç, ĝ, ...` and `A, Ç, Ĝ, ...` are the **Turkish alphabet** (a b c ç d e f g ğ h ı i j ..., 29 letters), though the
  format's own third letter isn't in it.
- `а, й, к, ...` is the **Bulgarian alphabet** (а to я without ы and э, and without ь: 29 letters).
- The two alphabets repeat the letter each time round (`aa`, `bb`, ...), up to 30 letters, and then begin again: 870 is
  the last, and 1000 is the 130th, `kkkkk` and `ннннн`.

Round `cr088-w4` (UTF-8 text, which has the labels' own characters):
- The Greek mark is a plain comma, U+002C. 870 is `z` and `я` thirty times, and 871 `a` and `а`. `001, 002, 003, ...` from
  0 is `000`.
- `一, 二, 三, ...` and the built-in `japaneseCounting` number alike in all 66 values, to 32766: 10 `十`, 100 `百`, 1000 `千`,
  10000 `一万`, 11000 `一万一千`; no zeros (101 is `百一`).
