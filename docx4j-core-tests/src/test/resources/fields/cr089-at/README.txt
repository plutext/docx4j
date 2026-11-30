CR-089 phase 10 (AT and the date rulings): purpose-built probe documents and Word 365's results of them
(Word rounds cr089-at2, cr089-at3 and cr089-at4, 2026-12-01; CR-089 section 8 U21). Each field's result, one line
per field ("F01 [result]"), as Word wrote it under one Windows regional format (the "window"):

  word-au-at12.txt, word-de-at11.txt, word-lt-at11.txt   cr089-at2: at12 (decimal "." list ",") under en-AU;
                                                         at11 (decimal "," list ";") under de-DE and lt-LT
  word-<au|ch|ir>-at21.txt, -at22.txt                    cr089-at3: numbers (at21) and dates (at22) under en-AU,
                                                         de-CH and fa-IR
  word-au-at31.txt, word-au-at32.txt                     cr089-at4: dates in a document whose themeFontLang (at31)
                                                         or default language (at32) is de-DE, under en-AU
  word-<au|fadot|faarab>-at33.txt, -at34.txt             cr089-at4: negatives (at33) and Persian forms (at34) under
                                                         en-AU and fa-IR with "." or U+066B as its decimal symbol

Word reads each document by its machine's symbols, whatever the document records; docx4j reads the symbols the
document records (Word writes its machine's there on save). NumberSymbolsWordTest therefore gives each document the
window's symbols before comparing. The probes were built by the CR-089 session's build2.py to build4.py.
