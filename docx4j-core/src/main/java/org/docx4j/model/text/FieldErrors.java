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

import java.util.regex.Pattern;

import org.docx4j.model.fields.FieldInstruction;

/**
 * Whether a field's result is an error message of Word's, for {@link TextWarning#FIELD_ERROR_RESULT}.
 *
 * @since 17.3.10
 */
final class FieldErrors {

	/**
	 * How Word's messages begin ({@code Error! Bookmark not defined.}), in each language seen in a real document's field
	 * (docx4j-portfolio's survey, 2 January 2027). French is {@link #FRENCH}.  In any case: a {@code \* Upper} after the
	 * switch that failed is applied to the message.
	 */
	private static final String[] MESSAGES = {
			"Error!", // English
			"\u00A1Error!", // Spanish
			"Fehler!", // German
			"Erro!", // Portuguese
			"Errore.", // Italian
			"Fout!", // Dutch
			"Fel!", // Swedish
			"Fejl!", // Danish
			"Feil!", // Norwegian
			"Chyba!", // Czech, Slovak
			"B\u0142\u0105d!", // Polish
			"Hiba!", // Hungarian
			"Pogre\u0161ka!", // Croatian
			"\u041E\u0448\u0438\u0431\u043A\u0430!", // Russian
			"\u03A3\u03C6\u03AC\u03BB\u03BC\u03B1!", // Greek
			"\u05E9\u05D2\u05D9\u05D0\u05D4!", // Hebrew
			"\u932F\u8AA4!", // Chinese (traditional)
	};

	/** {@code Erreur ! Signet non d\u00E9fini.}, with an ordinary, a no-break or a narrow no-break space. */
	private static final Pattern FRENCH = Pattern.compile("^Erreur[ \\u00A0\\u202F]?!", Pattern.CASE_INSENSITIVE);

	/** A formula's: {@code !Syntax Error}, {@code !Undefined Bookmark, TOTAL}. */
	private static final Pattern FORMULA = Pattern.compile("^!\\p{L}");

	private FieldErrors() {
	}

	/** @param result the field's whole result, or null for none; a FORMTEXT's or FILLIN's is what a person typed, so never one */
	static boolean isError(String instr, String result) {
		if (result == null) return false;
		int at = 0;
		while (at < result.length() && (Character.isWhitespace(result.charAt(at)) || Character.isSpaceChar(result.charAt(at)))) at++;
		String text = result.substring(at);
		boolean message = FRENCH.matcher(text).find();
		for (String m : MESSAGES) message |= text.regionMatches(true, 0, m, 0, m.length());
		if (!message && !FORMULA.matcher(text).find()) return false;
		String name = FieldInstruction.parse(instr).getName();
		return message ? !"FORMTEXT".equals(name) && !"FILLIN".equals(name) : "=".equals(name);
	}
}
