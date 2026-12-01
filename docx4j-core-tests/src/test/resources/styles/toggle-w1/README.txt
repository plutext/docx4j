Word round toggle-w1 (the portfolio's, 1 December 2026, Word 16.0.20326.20318, en-AU; 6 jobs, all silent, a and b
identical): toggle properties set at more than one level of the style hierarchy (ECMA-376-1 17.7.3). Purpose-built
probes, one case a paragraph: a label run, the token run, "] END". Hidden read by the token's presence in Word's PDF
text (Word prints no hidden text there: control T00), bold by the glyphs' font, strike and double strike by a render.

tg1-styles.docx   T00-T12 w:vanish (direct, paragraph, character and table styles, basedOn chains, w:val="0"),
                  S01-S04 w:strike and w:dstrike, B01-B02 w:b
tg2-defaults.docx D01-D05 w:vanish in w:docDefaults, with paragraph and character styles and direct formatting

Word hides: T00, T02, T03, T04, T05, T06, T08, T10, T12, D01, D02, D03, D04; shows T01, T07, T09, T11, D05.
S01 not struck, S02 struck, S03 and S04 double-struck (w:dstrike is no toggle), B01 not bold, B02 bold.
Rules: each style level (table, paragraph, character) switches a toggle it sets on; a basedOn chain counts once; a
level setting it false changes nothing; direct formatting sets it outright; an "on" in w:docDefaults is never switched
off by the styles (only direct formatting turns it off). Test: org.docx4j.model.styles.ToggleWordTest.
