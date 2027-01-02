/*
 *  Copyright 2027, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.

    docx4j is licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.

    You may obtain a copy of the License at

        http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.

 */
package org.docx4j.model.text;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/**
 * field.error_result, a field whose result is an error message of Word's, and field.differs_from_word, one computed here
 * where Word shows an error or nothing (Word's results: rounds core-ts-names, core-ts-names-2 and caps-w1).
 */
public class FieldWarningsTest {

	private static final String NUMBER = "field.differs_from_word at body/0 [Error! Number cannot be represented in specified format.]";
	private static final String PICTURE = "field.differs_from_word at body/0 [Error! Picture switch must be first formatting switch.]";

	private static String complex(String instr, String... result) {
		StringBuilder sb = new StringBuilder("<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\">" + instr
				+ "</w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>");
		for (String r : result) sb.append(r.startsWith("<") ? r : "<w:r><w:t xml:space=\"preserve\">" + r + "</w:t></w:r>");
		return sb.append("<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>").toString();
	}

	private static List<String> read(String runs, TextOptions.Fields fields, String expected) throws Exception {
		TextResult result = Texts.of(MiniDocx.body("<w:p>" + runs + "</w:p>").load(), new TextOptions().fields(fields));
		assertEquals(expected + "\n", PlainText.of(result));
		List<String> warnings = new ArrayList<String>();
		for (TextWarning w : result.warnings()) warnings.add(w.toString());
		return warnings;
	}

	private static List<String> stored(String runs, String expected) throws Exception {
		return read(runs, TextOptions.Fields.CACHED, expected);
	}

	private static List<String> computed(String instr, String expected) throws Exception {
		List<String> complex = read(complex(instr, "old"), TextOptions.Fields.UPDATE, expected);
		assertEquals("the simple field alike", complex,
				read("<w:fldSimple w:instr='" + instr + "'><w:r><w:t>old</w:t></w:r></w:fldSimple>", TextOptions.Fields.UPDATE, expected));
		return complex;
	}

	@Test
	public void storedErrors() throws Exception {
		List<String> error = List.of("field.error_result at body/0"), none = List.of();
		assertEquals(error, stored(complex(" REF x ", "Error! Reference source not found."), "Error! Reference source not found."));
		assertEquals("over two runs, after a space", error, stored(complex(" REF x ", " Err", "or! Bookmark not defined."), " Error! Bookmark not defined."));
		assertEquals(error, stored(complex(" REF x ", "Fehler! Textmarke nicht definiert."), "Fehler! Textmarke nicht definiert."));
		assertEquals(error, stored(complex(" REF x ", "Erreur\u00A0! Signet non défini."), "Erreur\u00A0! Signet non défini."));
		assertEquals(error, stored("<w:fldSimple w:instr=\" REF x \"><w:r><w:t>Error! Bookmark not defined.</w:t></w:r></w:fldSimple>", "Error! Bookmark not defined."));
		for (String message : new String[] { "ERROR! PICTURE SWITCH MUST BE FIRST FORMATTING SWITCH.", "\u00A1Error! Marcador no definido.", "Errore. Il segnalibro non \u00E8 definito.", "B\u0142\u0105d! Nie zdefiniowano zak\u0142adki.",
				"\u041E\u0448\u0438\u0431\u043A\u0430! \u0417\u0430\u043A\u043B\u0430\u0434\u043A\u0430 \u043D\u0435 \u043E\u043F\u0440\u0435\u0434\u0435\u043B\u0435\u043D\u0430." }) {
			assertEquals(message, error, stored(complex(" REF x ", message), message));
		}
		assertEquals("a formula's", error, stored(complex(" = 1 + ", "!Syntax Error"), "!Syntax Error"));
		assertEquals("one in another's result", error, stored(complex(" HYPERLINK \\l \"y\" ", "Title ", complex(" PAGEREF y ", "Error! Bookmark not defined.")),
				"Title Error! Bookmark not defined."));
		assertEquals("not a formula", none, stored(complex(" QUOTE x ", "!Important"), "!Important"));
		assertEquals("typed by a person", none, stored(complex(" FORMTEXT ", "Error! I typed this"), "Error! I typed this"));
		assertEquals("typed by a person", none, stored(complex(" FILLIN \"?\" ", "Error! I typed this"), "Error! I typed this"));
		assertEquals("no field", none, stored("<w:r><w:t>Error! Not a field.</w:t></w:r>", "Error! Not a field."));
		assertEquals("a word like it", none, stored(complex(" QUOTE x ", "Errors: none"), "Errors: none"));
	}

	/** In the markup view a result is read as it was before its tracked changes, and as it is after them. */
	@Test
	public void aTrackedResult() throws Exception {
		String attrs = " w:author=\"A\" w:date=\"2027-01-02T00:00:00Z\">";
		String ins = "<w:ins w:id=\"1\"" + attrs + "<w:r><w:t>%s</w:t></w:r></w:ins>", del = "<w:del w:id=\"2\"" + attrs + "<w:r><w:delText>%s</w:delText></w:r></w:del>";
		String error = "Error! Bookmark not defined.";
		String replaced = complex(" REF x ", String.format(ins, "value"), String.format(del, error));
		String broken = complex(" REF x ", String.format(del, "value"), String.format(ins, error));
		String simple = "<w:fldSimple w:instr=\" REF x \">" + String.format(ins, "value") + String.format(del, error) + "</w:fldSimple>";
		for (String runs : new String[] { replaced, simple, broken }) {
			assertEquals(runs, 1, errors(runs, TextView.MARKUP));
			assertEquals(runs, runs == broken ? 0 : 1, errors(runs, TextView.ORIGINAL));
			assertEquals(runs, runs == broken ? 1 : 0, errors(runs, TextView.ACCEPTED));
		}
	}

	private static int errors(String runs, TextView view) throws Exception {
		int n = 0;
		for (TextWarning w : Texts.of(MiniDocx.body("<w:p>" + runs + "</w:p>").load(), new TextOptions().view(view)).warnings()) {
			if (TextWarning.FIELD_ERROR_RESULT.equals(w.getKind())) n++;
		}
		return n;
	}

	/** An error in an IF's own code isn't text. */
	@Test
	public void anOperandIsNotText() throws Exception {
		String nested = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> IF </w:instrText></w:r>"
				+ complex(" REF x ", "Error! Reference source not found.")
				+ "<w:r><w:instrText xml:space=\"preserve\"> = 1 \"a\" \"b\" </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>"
				+ "<w:r><w:t>b</w:t></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
		assertEquals(List.of(), stored(nested, "b"));
	}

	@Test
	public void computedWhereWordShowsAnError() throws Exception {
		assertEquals(List.of(NUMBER), computed(" = -5 \\* Roman ", "-5"));
		assertEquals(List.of(NUMBER), computed(" QUOTE \"40000\" \\* roman ", "40000"));
		assertEquals(List.of(NUMBER), computed(" QUOTE \"0.5\" \\* ARABIC ", "1"));
		assertEquals(List.of(NUMBER), computed(" QUOTE \"3000000000\" \\* ARABIC ", "3000000000"));
		assertEquals("a space", List.of("field.differs_from_word at body/0 [ ]"), computed(" = 0 \\* Roman ", "0"));
		assertEquals(List.of(PICTURE), computed(" = 121 \\* Arabic \\# \"0.00\" ", "121.00"));
	}

	/** The detail is what Word shows: the switches after the one that failed are applied to its message too (rounds core-ts-names, caps-w1). */
	@Test
	public void laterSwitchesApplyToTheMessage() throws Exception {
		assertEquals(List.of(NUMBER.replace("Error! Number cannot be represented in specified format.", "ERROR! NUMBER CANNOT BE REPRESENTED IN SPECIFIED FORMAT.")),
				computed(" = -5 \\* Roman \\* Upper ", "-5"));
		assertEquals(List.of(NUMBER), computed(" = -5 \\* Upper \\* Roman \\* MERGEFORMAT ", "-5"));
		assertEquals("the last number format's", List.of(), computed(" = -5 \\* Roman \\* ARABIC ", "-5"));
		assertEquals(List.of(PICTURE.replace("Error! Picture switch must be first formatting switch.", "ERROR! PICTURE SWITCH MUST BE FIRST FORMATTING SWITCH.")),
				computed(" = 121 \\* MERGEFORMAT \\# \"0.00\" \\* Upper ", "121.00"));
		assertEquals(List.of(PICTURE), computed(" = 121 \\* Upper \\# \"0.00\" ", "121.00"));
	}

	/** A computed result in hidden text isn't read, so nothing is said of it, though the field's code isn't hidden. */
	@Test
	public void aHiddenResult() throws Exception {
		String hide = "<w:r><w:rPr><w:vanish/></w:rPr>";
		for (String instr : new String[] { " = -5 \\* Roman ", " = 1 + " }) {
			String field = complex(instr, "old").replace("<w:r><w:fldChar w:fldCharType=\"separate\"", hide + "<w:fldChar w:fldCharType=\"separate\"")
					.replace("<w:r><w:t", hide + "<w:t");
			assertEquals(List.of(), read(field, TextOptions.Fields.UPDATE, ""));
		}
	}

	@Test
	public void computedAsWord() throws Exception {
		assertEquals(List.of(), computed(" = 2.5 \\* Roman ", "III"));
		assertEquals(List.of(), computed(" QUOTE \"-5\" \\* ARABIC ", "-5"));
		assertEquals(List.of(), computed(" QUOTE \"12-5\" \\* ARABIC ", "7"));
		assertEquals(List.of(), computed(" = 121 \\# \"0.00\" \\* roman ", "cxxi"));
		assertEquals("one field's isn't the next one's", List.of(NUMBER),
				read(complex(" = -5 \\* Roman ", "x") + complex(" = 5 \\* Roman ", "y"), TextOptions.Fields.UPDATE, "-5V"));
		assertEquals("Word's own error", List.of("field.error_result at body/0"), computed(" = 1 + ", "!Unexpected End of Formula"));
	}

	/** The stored result is read: nothing was computed. */
	@Test
	public void notUnderCached() throws Exception {
		assertEquals(List.of(), stored(complex(" = -5 \\* Roman ", "-5"), "-5"));
	}
}
