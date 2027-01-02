package org.docx4j.model.fields;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import javax.xml.transform.TransformerException;

import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.junit.Test;

public class FormattingSwitchHelperGeneralTests {
	

	@Test
	public void testStringNotSpecified() throws TransformerException, Docx4JException {
		// For DOCPROPERTY and MERGEFIELD, = (and presumably all others), \* without arg in Word 2010 sp1
		// results in Error! Switch argument not specified, .
		SwitchTestData triple = new SwitchTestData("\\* ", "mary smith", "Error! Switch argument not specified.");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringCaps() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* Caps", "mary smith", "Mary Smith");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringUpper() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* Upper", "mary smith", "MARY SMITH");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone1() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "Mary SmiTH", "Mary SmiTH");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

//	@Test
//	public void testStringmadeupswitch1() throws TransformerException, Docx4JException {
//		   SwitchTestData triple = new SwitchTestData("\\* madeupswitch", "\"mary smith\"", "Error! Unknown switch argument");
//		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
//	}
//
//	@Test
//	public void testStringmadeupswitch2() throws TransformerException, Docx4JException {
//		   SwitchTestData triple = new SwitchTestData("\\* madeupswitch", "mary smith", "Error! Unknown switch argument");
//		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
//	}

	@Test
	public void testStringNone2() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "01", "01");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone3() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0.1", "0.1");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone4() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0.0", "0.0");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone5() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0.00", "0.00");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone6() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0.", "0.");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone7() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0.1 A", "0.1 A");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone8() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0.1 1", "0.1 1");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone9() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0.1 .", "0.1 .");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone10() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0.00 0", "0.00 0");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone11() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0.00 1", "0.00 1");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone12() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0.00 A", "0.00 A");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone13() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0000123456", "0000123456");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone14() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "000012345.006", "000012345.006");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone15() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0000123AA456", "0000123AA456");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone16() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "0000123AA45.006", "0000123AA45.006");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringCapsQuote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* Caps", "\"mary smith\"", "\"Mary Smith\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringCaps2Quote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* Caps", "\"marysmith\"", "\"Marysmith\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringFirstCapQuote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* FirstCap", "\"mary smith\"", "\"Mary smith\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	/** Word's results (docx4j-core-ts's round core-ts-numfmt-2). */
	@Test
	public void testStringCapsAsWord() throws TransformerException, Docx4JException {
		String[][] cases = { { "in the USA today", "In The USA Today" }, { "in the USA", "In The Usa" }, { "in the USA.", "In The USA." },
				{ "ONE TWO THREE", "One Two Three" }, { "ONE two", "ONE Two" }, { "one TWO", "One Two" },
				{ "mary SMITH-JONES", "Mary SMITH-Jones" }, { "mary-jane SMITH-JONES mary", "Mary-Jane SMITH-JONES Mary" },
				{ "o'neil O'NEIL o'neil", "O'neil O'NEIL O'neil" }, { "iPhone mACBOOK end", "Iphone Macbook End" },
				{ "and/or BOTH/NEITHER so", "And/Or BOTH/NEITHER So" }, { "2nd 2ND place", "2nd 2ND Place" },
				{ "(one) (TWO) three", "(One) (TWO) Three" }, { "one  TWO  three", "One  TWO  Three" } };
		for (String[] c : cases) {
			SwitchTestData triple = new SwitchTestData("\\* Caps", c[0], c[1]);
			doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
		}
	}

	@Test
	public void testStringFirstCapAsWord() throws TransformerException, Docx4JException {
		String[][] cases = { { "(one) (TWO) three", "(One) (TWO) three" }, { "2nd 2ND place", "2nd 2ND place" }, { "12ABC def", "12ABC def" },
				{ "iPhone mACBOOK", "IPhone mACBOOK" } };
		for (String[] c : cases) {
			SwitchTestData triple = new SwitchTestData("\\* FirstCap", c[0], c[1]);
			doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
		}
	}

	/** A word in capitals with an apostrophe, at the end of the text (Word rounds caps-w1 and core-ts-names). */
	@Test
	public void testStringCapsApostropheAsWord() throws TransformerException, Docx4JException {
		String[][] cases = { { "in the 'USA'", "In The 'USA'" }, { "in the \u2018USA\u2019", "In The \u2018USA\u2019" }, { "in the 'USA", "In The 'Usa" },
				{ "'USA'", "'Usa'" }, { "the DOGS'", "The DOGS'" }, { "the NASA'S", "The NASA'S" }, { "the O'NEIL", "The O'neil" },
				{ "the USA\u02BC", "The USA\u02BC" }, { "'twas 'TWAS", "'Twas 'Twas" }, { "ONE TWO'", "One Two'" },
				{ "the DON'T", "The DON'T" }, { "the DON\u2019T", "The DON\u2019T" }, { "the WE'LL", "The WE'LL" }, { "the ROCK'N'ROLL", "The ROCK'N'ROLL" },
				{ "the NASA's", "The NASA's" }, { "the DON'T go", "The DON'T Go" }, { "the O'NEIL'S", "The O'NEIL'S" },
				{ "the 1990S", "The 1990S" }, { "the 1990'S", "The 1990'S" }, { "def 12ABC", "Def 12abc" }, { "NASA'S", "Nasa's" } };
		for (String[] c : cases) {
			SwitchTestData triple = new SwitchTestData("\\* Caps", c[0], c[1]);
			doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
		}
		for (String[] c : new String[][] { { "'usa' today", "'usa' today" }, { "\u2018usa\u2019 today", "\u2018Usa\u2019 today" }, { "(\u2019usa)", "(\u2019usa)" } }) {
			SwitchTestData triple = new SwitchTestData("\\* FirstCap", c[0], c[1]);
			doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
		}
	}

	/** A value which isn't a whole number in a whole-number format (Word round core-ts-names): it was always 1. */
	@Test
	public void testNumberFormatOfAnyValueAsWord() throws TransformerException, Docx4JException {
		String[][] cases = { { "121", "121", "CXXI" }, { "2.5", "3", "III" }, { "121.49", "121", "CXXI" }, { "1,234", "1234", "MCCXXXIV" },
				{ "$14.55", "15", "XV" }, { "dogs 12", "12", "XII" }, { "121st", "121", "CXXI" }, { "abc", "abc", "abc" }, { "", "", "" } };
		for (String[] c : cases) {
			assertEquals(c[0], c[1], numberFormat("ARABIC", c[0], null));
			assertEquals(c[0], c[2], numberFormat("Roman", c[0], null));
			assertEquals(c[0], "abc".equals(c[0]) ? "abc" : c[2].toLowerCase(java.util.Locale.ROOT), numberFormat("roman", c[0], null));
		}
		assertEquals("-2", numberFormat("ARABIC", "-1.5", null));
		// docx4j's own: Word has an error for each
		assertEquals("1", numberFormat("ARABIC", "0.5", null));
		assertEquals("3000000000", numberFormat("ARABIC", "3000000000", null));
	}

	/** A text of several numbers is worked out as a formula (Word round core-ts-names-2). */
	@Test
	public void testNumberFormatOfSeveralNumbersAsWord() throws Docx4JException {
		String[][] cases = { { "2 dogs 3 cats", "5" }, { "10 and 5", "15" }, { "1, 2, 3", "6" }, { "12-5", "7" }, { "555-1234", "-679" },
				{ "3 * 4", "12" }, { "2 + 3", "5" }, { "1.5 and 2.5", "4" }, { "3.2.1", "3" },
				{ "(5)", "-5" }, { "5%", "0" }, { "$5 and -3", "2" }, { "1 234", "235" }, { "1st 2nd", "3" }, { "10:30", "40" }, { "12,5", "17" } };
		for (String[] c : cases) assertEquals(c[0], c[1], numberFormat("ARABIC", c[0], null));
		// Word round core-ts-japanese-2
		String[][] sums = { { "1/0", "1/0" }, { "0/0", "0/0" }, { "1/0 and 5", "1/0 and 5" }, { "5 and 1/0", "5 and 1/0" },
				{ "5 / 0 * 2", "5 / 0 * 2" }, { "3 * -2", "-6" }, { "6 / -2", "-3" }, { "3 - -2", "5" }, { "3 + -2", "1" },
				{ "3 -- 2", "5" }, { "--5", "5" }, { "-5", "-5" }, { "- 5", "-5" }, { "5 -", "5 -" }, { "-2 * -3", "6" },
				{ "3 - 2 * 4", "-5" }, { "2 + 3 * 4", "14" }, { "2 * 3 + 4 * 5", "26" }, { "8 / 2 / 2", "2" },
				{ "8 / 2 * 4", "16" }, { "5 - (2)", "7" }, { "(5 + 3)", "8" }, { "(5 - 8)", "-3" }, { "2 * (3 + 4)", "14" },
				{ "2 ^ 3", "8" }, { "200% of 3", "5" }, { "50% * 4", "2" }, { "3 = 3", "6" }, { "3 > 2", "5" }, { "2(3)", "-1" },
				{ "2 (3)", "-1" }, { "1.5 + 1.5", "3" }, { "3 x 4", "7" }, { "1-2-3", "-4" },
				{ "5-10 days", "-5" }, { "rows 3 - 7", "-4" }, { "pages 3\u20137", "10" },
				{ "$5 - $3", "2" }, { "1,000 - 1", "999" }, { "12 * 1,5", "12 * 1,5" }, { "1,000,000 * 2", "2000000" } };
		for (String[] c : sums) assertEquals(c[0], c[1], numberFormat("ARABIC", c[0], null));
		// not measured
		String[][] others = { { "3 * (-2)", "-6" }, { "3 * (2 + 1)", "9" }, { "cost 3 * (2 + 1) each", "9" }, { "cost 3 * -2 each", "-6" }, { "(5) and 7", "2" },
				{ "a) 5 (b", "5" }, { "() 5", "5" }, { "(about 5)", "5" }, { "5 - or 6", "11" }, { "3 * * 2", "3 * * 2" }, { "-", "-" }, { "9^999999", "9^999999" } };
		for (String[] c : others) assertEquals(c[0], c[1], numberFormat("ARABIC", c[0], null));
	}

	/** A date is left as it is; Word adds it up (2027-12-08 is 2007 there, 8/12/2027 is 0). */
	@Test
	public void testADateIsNoNumber() throws Docx4JException {
		for (String date : new String[] { "2027-12-08T20:05:06", "2027-12-08T20:05:06Z", "2027-12-08T20:05:06.123+11:00", "2027-12-08", "2027/12/08", "2027-12-08 20:05", "8/12/2027",
				"13/04/2013", "04/13/2013", "8/12/2027 1:05:00 PM", "8-12-2027", "8.12.2027", "8 December 2027", "8 Dec 2027", "8-Dec-2027", "8th December 2027", "December 8, 2027",
				"Wednesday, 8 December 2027", "Wednesday, December 8, 2027 8:05 PM", "8. Dezember 2027", "8 d\u00E9cembre 2027", "8\u00A0d\u00E9cembre\u00A02027", "8 de\u0301cembre 2027", "8 de diciembre de 2027",
				"2027\u5E7412\u67088\u65E5", " 8 December 2027 " }) {
			assertEquals(date, numberFormat("ARABIC", date, null));
			assertEquals(date, numberFormat("Roman", date, null));
			for (String field : new String[] { "MERGEFIELD", "QUOTE" }) {
				for (Formula.Symbols symbols : new Formula.Symbols[] { Formula.Symbols.DEFAULT, new Formula.Symbols(',', '.', ';') }) {
					assertEquals(date, FormattingSwitchHelper.applyFormattingSwitch(null, FieldInstruction.parse(field + " x \\# \"#,##0.00\""), date, null, symbols));
				}
			}
		}
		// not surely a date: as Word
		String[][] others = { { "12 dogs 2027", "2039" }, { "10:30", "40" }, { "12-5", "7" }, { "1 February", "1" }, { "2027", "2027" }, { "13/13/2027", "0" },
				{ "2027-13-45", "1969" }, { "20-12-5", "3" }, { "due 8 December 2027 or 9", "2044" } };
		for (String[] c : others) assertEquals(c[0], c[1], numberFormat("ARABIC", c[0], null));
	}

	/** The number is read in the document's symbols. */
	@Test
	public void testNumberFormatDecimalComma() throws Docx4JException {
		Formula.Symbols comma = new Formula.Symbols(',', '.', ';');
		assertEquals("1235", numberFormat("ARABIC", "1.234,56", comma));
		assertEquals("III", numberFormat("Roman", "2,5", comma));
	}

	private static String numberFormat(String format, String value, Formula.Symbols symbols) throws Docx4JException {
		return FormattingSwitchHelper.applyFormattingSwitch(null, FieldInstruction.parse("MERGEFIELD x \\* " + format), value, null, symbols);
	}

	/** Every \* switch applies, left to right (Word round caps-w1). */
	@Test
	public void testEveryGeneralSwitchInOrder() throws TransformerException, Docx4JException {
		String[][] cases = { { "\\* MERGEFORMAT \\* Upper", "ONE TWO THREE" }, { "\\* CHARFORMAT \\* Caps", "One TWO Three" },
				{ "\\* Upper \\* MERGEFORMAT", "ONE TWO THREE" }, { "\\* Upper \\* Caps", "One Two Three" }, { "\\* Caps \\* Upper", "ONE TWO THREE" },
				{ "\\* Lower \\* FirstCap", "One two three" }, { "\\* FirstCap \\* Lower", "one two three" },
				{ "\\* Upper \\* Lower \\* Caps", "One Two Three" }, { "\\* Upper \\* MERGEFORMAT \\* Caps", "One Two Three" } };
		for (String[] c : cases) {
			SwitchTestData triple = new SwitchTestData(c[0], "one TWO three", c[1]);
			doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
		}
		for (String[] c : new String[][] { { "\\* MERGEFORMAT \\* roman", "cxxi" }, { "\\* roman \\* Upper", "CXXI" }, { "\\* Upper \\* roman", "cxxi" },
				{ "\\* roman \\* FirstCap", "Cxxi" } }) {
			doit("MERGEFIELD", new SwitchTestData(c[0], "121", c[1]));
		}
	}

	/** Word changes the first letter alone. */
	@Test
	public void testStringFirstCapLeavesTheRest() throws TransformerException, Docx4JException {
		SwitchTestData triple = new SwitchTestData("\\* FirstCap", "report for NASA", "Report for NASA");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
		triple = new SwitchTestData("\\* FirstCap", "\"mary SMITH\"", "\"Mary SMITH\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringLowerQuote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* Lower", "\"Mary Smith\"", "\"mary smith\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringUpperQuote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* Upper", "\"Mary Smith\"", "\"MARY SMITH\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone1Quote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "\"Mary SmiTH\"", "\"Mary SmiTH\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone2Quote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "\"mary SmiTH\"", "\"mary SmiTH\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone3Quote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "\"0.1 A\"", "\"0.1 A\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone4Quote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "\"0.1 1\"", "\"0.1 1\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone5Quote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "\"0.1 .\"", "\"0.1 .\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone6Quote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "\"0.00 0\"", "\"0.00 0\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone7Quote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "\"0.00 1\"", "\"0.00 1\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}

	@Test
	public void testStringNone8Quote() throws TransformerException, Docx4JException {
		   SwitchTestData triple = new SwitchTestData("\\* MERGEFORMAT", "\"0.00 A\"", "\"0.00 A\"");
		doit("MERGEFIELD", triple); doit("DOCPROPERTY", triple);
	}
	
	
	// ---------------------------------------------------------------------------------------
	
	private void doit(String fieldname, SwitchTestData triple)  throws TransformerException, Docx4JException {
		
		String instr = fieldname + " foo " + triple.format;
		String result = getFormat(instr, triple.val);
		assertTrue(result.equals(triple.expectedResult));
	}
	
	private String getFormat(String instr, String val) throws TransformerException, Docx4JException {
			
		FldSimpleModel fsm = new FldSimpleModel();
		fsm.build(instr);
		return FormattingSwitchHelper.applyFormattingSwitch(null, fsm, val);		
	}
	
	
	private static class SwitchTestData {

		String format;
		String val;
		String expectedResult;

		public SwitchTestData(String format, String val, String expectedResult) {

			this.format = format;
			this.val = val;
			this.expectedResult = expectedResult;
		}
	}
	
	
}
