/*
 *  Copyright 2026, Plutext Pty Ltd.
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
package org.docx4j.model.fields;

import static org.junit.Assert.assertEquals;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.model.text.PlainText;
import org.docx4j.model.text.TextOptions;
import org.docx4j.model.text.Texts;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.ResourceUtils;
import org.docx4j.wml.CTSettings;
import org.junit.Test;

/**
 * CR-089 phase 10 (AT and the date rulings) against Word: the probes of Word rounds cr089-at2 to cr089-at4
 * ({@code fields/cr089-at/}, purpose-built), their fields updated by {@link FieldUpdater}, give what Word 365 wrote
 * for them, field for field (CR-089 section 8, U21).  Word reads a document by its machine's decimal symbol, group
 * separator and list separator, whatever the document records; docx4j reads the symbols the document records
 * ({@code w:decimalSymbol}, {@code w:listSeparator}: Word writes its machine's there on every save), so each probe is
 * given the window's symbols first.  The departures, each named below, are the rule's decisions where Word's reading
 * depends on its machine in a way the recorded symbols can't say (CR-089 section 4, phase 10).
 */
public class NumberSymbolsWordTest {

	private static final String NBSP = " ";

	/** The VM's zone: the probes' CREATEDATE, 2024-02-03T04:05:06Z, is 3:05 PM there */
	private static final ZoneId SYDNEY = ZoneId.of("Australia/Sydney");

	static WordprocessingMLPackage load(String name, String decimal, String list) throws Exception {
		WordprocessingMLPackage pkg;
		try (InputStream is = ResourceUtils.getResource("fields/cr089-at/" + name)) {
			pkg = WordprocessingMLPackage.load(is);
		}
		if (decimal != null) {
			CTSettings settings = pkg.getMainDocumentPart().getDocumentSettingsPart().getJaxbElement();
			CTSettings.DecimalSymbol d = new CTSettings.DecimalSymbol();
			d.setVal(decimal);
			settings.setDecimalSymbol(d);
			CTSettings.ListSeparator l = new CTSettings.ListSeparator();
			l.setVal(list);
			settings.setListSeparator(l);
		}
		return pkg;
	}

	/** Word's results: "F01 [result]" by its key */
	static Map<String, String> word(String name) throws Exception {
		Map<String, String> out = new LinkedHashMap<String, String>();
		try (InputStream is = ResourceUtils.getResource("fields/cr089-at/" + name);
				BufferedReader r = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
			for (String line; (line = r.readLine()) != null;) {
				Matcher m = LINE.matcher(line);
				if (m.matches()) out.put(m.group(1), m.group(2));
			}
		}
		return out;
	}

	private static final Pattern LINE = Pattern.compile("([A-Z]\\d\\d) \\[(.*)\\]");

	/** docx4j's results: the fields updated, then each paragraph's "F01 [result]" */
	static Map<String, String> docx4j(WordprocessingMLPackage pkg) throws Exception {
		FieldUpdater updater = new FieldUpdater(pkg);
		updater.getContext().zone(SYDNEY);
		updater.update(false);
		Map<String, String> out = new LinkedHashMap<String, String>();
		for (String line : PlainText.of(Texts.of(pkg, new TextOptions())).split("\n")) {
			Matcher m = LINE.matcher(line);
			if (m.matches()) out.put(m.group(1), m.group(2));
		}
		return out;
	}

	/** Every field as Word's, but the departures, each as given */
	static void compare(String wordFile, Map<String, String> ours, Map<String, String> departures) throws Exception {
		Map<String, String> word = word(wordFile);
		assertEquals(wordFile + ": the fields", word.keySet(), ours.keySet());
		for (Map.Entry<String, String> e : word.entrySet()) {
			String key = e.getKey();
			String expected = departures.containsKey(key) ? departures.get(key) : e.getValue();
			assertEquals(wordFile + " " + key + (departures.containsKey(key) ? " (a departure; Word: " + e.getValue() + ")" : ""),
					expected, ours.get(key));
		}
	}

	private static Map<String, String> departures(String... kv) {
		Map<String, String> m = new HashMap<String, String>();
		for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
		return m;
	}

	/**
	 * cr089-at2's at12 (decimal "." list ","), Word under en-AU: AT's own formula ({@code =52000000/3,4528 \# "#.##0,00"},
	 * F01: {@code 1,506.02410}), the operands' grouping (3 or more digits after it), the default decimals.  F25's
	 * no-break space groups (the rule: an author who typed it was on a machine where it groups), where en-AU reads it as
	 * a literal.  F06 ({@code 216757792416333 / 34528}, 6277739585.7371698..) differs in its last places: Word's
	 * {@code .73720} is the quotient to 14 significant digits, a double's 15 or more give {@code .73717} (one case:
	 * Word's precision unmeasured).
	 */
	@Test
	public void decimalPointAsEnAU() throws Exception {
		compare("word-au-at12.txt", docx4j(load("at12-dec-point.docx", null, null)),
				departures("F25", "1" + NBSP + "234" + NBSP + "567" + NBSP + "891", "F06", "6,277,739,585.73717"));
	}

	/**
	 * cr089-at2's at11 (decimal "," list ";"), Word under de-DE, whose symbols are the rule's for a "," document: AT's
	 * formula F01 is {@code 15.060.240,96}, as its author evidently meant.  F25's no-break space groups (as under
	 * lt-LT, whose group separator it is), where de-DE reads it as a literal.
	 */
	@Test
	public void decimalCommaAsDeDE() throws Exception {
		compare("word-de-at11.txt", docx4j(load("at11-dec-comma.docx", null, null)),
				departures("F25", "1" + NBSP + "234" + NBSP + "567,89"));
	}

	/**
	 * cr089-at3's numbers under en-AU: grouping in threes, literals at their place among the places ({@code #,##0/00}
	 * gives {@code   1,3/86}), quotes.  N10 and N11's U+2019 groups (the ruling: de-CH's group separator; on en-AU a
	 * picture's quote, an operand's syntax error), as de-CH reads them.
	 */
	@Test
	public void numbersAsEnAU() throws Exception {
		Map<String, String> ch = word("word-ch-at21.txt");
		compare("word-au-at21.txt", docx4j(load("at21-numbers.docx", null, null)),
				departures("N10", ch.get("N10"), "N11", ch.get("N11")));
	}

	/** cr089-at3's numbers with the decimal symbol "/" (Persian Windows' default): every formula fails, as Word's do. */
	@Test
	public void decimalSlashAsFaIR() throws Exception {
		compare("word-ir-at21.txt", docx4j(load("at21-numbers.docx", "/", "؛")), Collections.<String, String>emptyMap());
	}

	/**
	 * cr089-at4's negatives under en-AU: a leading {@code -}, a picture's sections.  G08 ({@code =(1234.5)+0}) Word
	 * writes {@code (1234.5)}, whether as a negative or as its brackets echoed not separated: docx4j writes the value.
	 */
	@Test
	public void negativesAsEnAU() throws Exception {
		compare("word-au-at33.txt", docx4j(load("at33-negatives.docx", null, null)), departures("G08", "1234.5"));
	}

	/** cr089-at4's negatives with U+066B the decimal symbol: "." a syntax error, as Word's. */
	@Test
	public void negativesWithArabicDecimal() throws Exception {
		compare("word-faarab-at33.txt", docx4j(load("at33-negatives.docx", "٫", "؛")), Collections.<String, String>emptyMap());
	}

	/** cr089-at4's Persian forms under en-AU, and under fa-IR with "." and with U+066B its decimal symbol. */
	@Test
	public void persianForms() throws Exception {
		compare("word-au-at34.txt", docx4j(load("at34-persian.docx", null, null)), Collections.<String, String>emptyMap());
		compare("word-fadot-at34.txt", docx4j(load("at34-persian.docx", ".", "؛")), Collections.<String, String>emptyMap());
		compare("word-faarab-at34.txt", docx4j(load("at34-persian.docx", "٫", "؛")), Collections.<String, String>emptyMap());
	}

	/**
	 * The date rulings, cr089-at3 and cr089-at4: a picture's names and AM/PM in the language of the field's own runs
	 * (Windows' designators: de-DE's empty), the Gregorian calendar and ASCII digits always; with no picture, the short
	 * date and long time of the document's default language (at32: de-DE's {@code 03.02.2024 15:05:00}).  Where the
	 * document names no default language (at22, at31), Word's own (en-AU on the VM), which docx4j can't know: en-US's.
	 * Departures in the names: fa-IR's month (Word's Windows data spells it with the Arabic yeh, and writes the
	 * picture's comma as U+060C; Java's CLDR names differ), and lt-LT's abbreviation, whose period docx4j trims (as
	 * Word's German abbreviations have none: 17.1.0).
	 */
	@Test
	public void dates() throws Exception {
		String enUS = "2/3/2024 3:05:00 PM";
		Map<String, String> at22 = docx4j(load("at22-dates.docx", null, null));
		String fa = at22.get("D07"); // Java's names, checked against Word's only for the day number and year
		assertEquals("D07's day and year", true, fa.contains("3") && fa.contains("2024"));
		compare("word-au-at22.txt", at22, departures("D01", enUS, "D02", enUS, "D07", fa, "D12", "vas"));
		compare("word-au-at31.txt", docx4j(load("at31-dates-theme-de.docx", null, null)),
				departures("D01", enUS, "D02", enUS, "D07", fa, "D12", "vas"));
		compare("word-au-at32.txt", docx4j(load("at32-dates-defaults-de.docx", null, null)),
				departures("D07", fa, "D12", "vas"));
	}
}
