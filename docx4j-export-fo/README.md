# docx4j-export-FO

Export docx to PDF via XSL FO, using FOP

With docx4j 8, this maven module builds as an optional jar. (From 3.3.0 to 6.1.x, this was an optional separate project at https://github.com/plutext/docx4j-export-fo )

docx4j will use export-FO automatically if it finds it in your classpath.

## The FO renderer: the docx4j FO renderer, or Apache FOP 2.12

Two renderers are supported (docx4j CR-020):

* **The docx4j FO renderer** (`org.docx4j:docx4j-fo-renderer`), the default dependency
  of this module from 17.3.0: an upstream-tracking fork of Apache FOP 2.12 maintained at
  https://github.com/plutext/xmlgraphics-fop, carrying the fixes docx4j found in FOP
  ahead of their upstream release and hooks for the Word layout rules that reflection
  cannot reach. Since 17.3.6 it is also where **Word-style layout** lives: Word's line
  breaking, line placement, list items, tabs and leaders are its own layout managers'
  (`README-word-layout.md`), which docx4j turns on and configures; docx4j no longer
  carries a copy of FOP's managers. The fork also gives a correct text layer for CJK
  ideographs that share a glyph with a Kangxi radical (no workaround exists for that on
  Apache FOP), and, from 2.11-docx4j.2,
  PDFs with every font subset: Word's ligature setting reaches the renderer as
  `fox:gsub-features`, so the single-byte `+noliga` font copies (which FOP embeds whole)
  are not used, and a corpus that rendered to 590 MB renders to 106 MB (Word: 190 MB).

  > This is a modified distribution derived from Apache FOP 2.12. It is maintained by
  > Plutext/docx4j and is not an Apache Software Foundation release. Apache FOP is a
  > trademark of the Apache Software Foundation.

* **Apache FOP 2.12** (`org.apache.xmlgraphics:fop`), the default (as 2.11) until 17.2.1, and still
  supported. **To use it**, exclude `org.docx4j:docx4j-fo-renderer`,
  `docx4j-fo-renderer-core`, `docx4j-fo-renderer-events` and `docx4j-fo-renderer-util`
  from `docx4j-export-fo` (its published pom lists all four) and depend on
  `org.apache.xmlgraphics:fop:2.12` yourself; `-Papache-fop` builds this module that way.
  Since 17.3.6 docx4j then lays out **as plain FOP does**: Word-style layout is the docx4j
  FO renderer's, so Knuth-Plass line breaking and FOP's own line placement, list items and
  tabs apply, and docx4j says so once at start-up. The other rules that need a fork hook
  are off too (the start-up line below names them).

At start-up `org.docx4j.convert.out.fo.FopCapabilities` probes which one is present and
logs one line at INFO, e.g. `FO renderer: Apache FOP 2.12, hooks: none (...)` or
`FO renderer: docx4j-fo-renderer 2.12-docx4j.1, hooks: ...`. Every rule that needs a hook
of the fork asks `FopCapabilities.has(...)` and falls back on Apache FOP, and the line says
which rules are off; Word layout (`word-layout`) is the largest of them.

The fork keeps Apache's Java packages (`org.apache.fop`) and automatic module names, so a
consumer's own FOP extensions work on either. The corollary: **never put both on one
classpath**. The probe counts the copies of FOP it can see and warns naming each jar
(classpath order decides which wins, silently); the fix is to exclude
`org.apache.xmlgraphics:fop`, `fop-core`, `fop-events` and `fop-util` wherever another
dependency drags them in. It also warns when the FOP found is of another line than the
2.12 this module's layout managers subclass (2.11 until 17.3.5).

## Font jars

A PDF is laid out in the fonts the machine has. Where it has not got a document's font,
docx4j substitutes the closest open face it can find, and these jars are what it finds on a
machine with no fonts installed at all - which is what the stock ubuntu, debian, fedora and
alpine images are. This module depends on croscore, crosextra, theme2023 (since 17.3.10) and
symbol; liberation is the alternative to croscore. Exclude any your documents don't need:

| jar | carries | substitutes for |
| --- | --- | --- |
| `docx4j-export-fo-fonts-liberation` | Liberation Serif / Sans / Mono | Times New Roman, Arial, Courier New |
| `docx4j-export-fo-fonts-croscore` | Tinos, Arimo, Cousine | the same three, metric-compatible |
| `docx4j-export-fo-fonts-crosextra` | Carlito, Caladea | Calibri, Cambria |
| `docx4j-export-fo-fonts-theme2023` | Akasia, Intos Display, Intos Narrow | **Aptos, Aptos Display, Aptos Narrow** - the faces of Word's 2023 default theme |
| `docx4j-export-fo-fonts-symbol` | OpenSymbol | the Symbol and Wingdings bullets |

**Aptos and Aptos Display** are worth a word of their own, because they are what Word 365
gives every document that carries no theme of its own, and what `createPackage()`'s theme
gives a new document - and because Microsoft does not ship them with Windows: they are
cloud fonts, downloaded by an Office installation. So:

* Where your licence permits it - your own Windows or Mac, licensed for Office, and not a
  server - install Microsoft's Aptos. It is the real thing, and an installed font wins over
  any substitute by precedence.
* Otherwise `docx4j-export-fo-fonts-theme2023` (4.2 MB) supplies them; this module depends
  on it since 17.3.10. Akasia and Intos Display are OFL 1.1 clones drawn to Aptos's own
  metrics (all 138 advances identical, kerned line widths identical to 0.001pt against
  Aptos 2.01), so lines break where Word breaks them.
* If you exclude it, docx4j falls back to Carlito, which is a few per cent out and can
  break a line elsewhere - and with no font jar at all FOP draws the text in a base-14 font
  and does not embed it.

## Alternatives

* documents4j: since 8.2.0, use Microsoft Word to do the conversion

* via-Microsoft-Graph: new in 8.2.3, use java-docx-to-pdf-using-Microsoft-Graph to do the conversion

For comparison of approaches, please see https://www.docx4java.org/blog/2020/09/office-pptxxlsxdocx-to-pdf-to-in-docx4j-8-2-3/