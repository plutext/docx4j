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

package org.docx4j.diff;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a sentence ends, as far as Word's compare was seen to care (CR-096): the one reading of it for a paragraph
 * paired with its first or last whole sentences (phase 5, R15; {@code Docx4jDriver.Bag#sentences}) and for text moved
 * inside paragraphs (phase 6; {@link MoveMarkup}).
 * <p>
 * A sentence ends at a full stop, an exclamation mark or a question mark followed by white space or the paragraph's
 * end: measured in rounds w11 to w13 (cuts) and w15 to w16b (moves; a question, UQ).  The ideographic full stop and
 * the full-width exclamation and question marks end one too, with or without white space after them (text in Han
 * and kana has none).  PROVISIONAL: those three are unmeasured, as are an abbreviation's full stop ("e.g. this"),
 * a closing quote or bracket after the stop, and an ellipsis.
 *
 * @since 17.3.8
 */
final class Sentences {

	private Sentences() {}

	/** Whether a character ends a sentence: . ! ? and the ideographic full stop, full-width ! and ? */
	static boolean ends(char c) {
		return c == '.' || c == '!' || c == '?' || wide(c);
	}

	/** The ideographic full stop, the full-width exclamation mark and question mark: unmeasured (see the class) */
	private static boolean wide(char c) {
		return c == 0x3002 || c == 0xFF01 || c == 0xFF1F;
	}

	/** Whether a sentence ends right before this offset of a text */
	static boolean endsAt(String text, int e) {
		if (e <= 0 || e > text.length() || !ends(text.charAt(e - 1))) return false;
		return e == text.length() || Character.isWhitespace(text.charAt(e)) || wide(text.charAt(e - 1));
	}

	/** Whether a sentence starts at this offset of a text: at its start, or after a sentence's end and any white space */
	static boolean startsAt(String text, int s) {
		if (s < 0 || s >= text.length() || Character.isWhitespace(text.charAt(s))) return false;
		int before = s;
		while (before > 0 && Character.isWhitespace(text.charAt(before - 1))) before--;
		if (before == 0) return true;
		return endsAt(text, before) && (before < s || wide(text.charAt(before - 1)));
	}

	/** Whether the stretch from s to e (exclusive) of a text is one or more whole sentences of it */
	static boolean whole(String text, int s, int e) {
		return s < e && startsAt(text, s) && endsAt(text, e);
	}

	/** The offsets in a text, after s and up to e, right before which a sentence ends */
	static List<Integer> endsIn(String text, int s, int e) {
		List<Integer> out = new ArrayList<Integer>();
		for (int k = s + 1; k <= e; k++) {
			if (endsAt(text, k)) out.add(k);
		}
		return out;
	}
}
