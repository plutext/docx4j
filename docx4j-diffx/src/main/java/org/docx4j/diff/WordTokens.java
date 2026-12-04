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

import org.pageseeder.diffx.token.TextToken;
import org.pageseeder.diffx.token.XMLToken;
import org.pageseeder.diffx.token.XMLTokenType;
import org.pageseeder.diffx.token.impl.SpaceToken;
import org.pageseeder.diffx.token.impl.WordToken;
import org.pageseeder.diffx.xml.Sequence;

/**
 * The tokens of a w:t's text, as Word's compare has them at word level (CR-096 phase 5, sections 3.1 and 3.2):
 * where a change Word marks can start and end.  diffx's own word tokens are the text between white space, its
 * punctuation attached ("($1,250)," one token), and its tokenizers can't be replaced in its loader, so a
 * sequence is loaded as diffx loads it and its w:t text is then cut again ({@link #refine}).
 * <p>
 * The rules, each code point in turn.  <b>Measured</b> in Word's own redlines of purpose-built pairs (Word 365
 * for Windows, every Compare option on, word level):
 * <ul>
 * <li>each white space character is a token ("Two  spaces" against "Two spaces": one space is deleted);</li>
 * <li>a run of Han, a run of hiragana and a run of katakana are a token each (a Chinese sentence with no kana
 * or Latin in it is one token and its ideographic full stop another; in Japanese the tokens end where the
 * script changes);</li>
 * <li>any other run of letters and digits is a token (3rd, 4th; a Hangul word, Korean being spaced), an
 * apostrophe between two of them staying inside it (don't, doesn't);</li>
 * <li>every other character is a token alone, and none is attached to the word before or after it: the
 * comma and full stop in a number (1,000 and 3.5 are three tokens each), a colon (10:30), a hyphen
 * (well-known), a slash (and/or, a URL's), brackets (4.2(b)(iii)), an at sign, an ampersand, a dollar or per
 * cent sign, quotes straight and curly, an unspaced em dash, an ellipsis, an ideographic full stop.</li>
 * </ul>
 * Also measured (round 12): in katakana the full-width prolonged sound mark (U+30FC) ends a token, which breaks
 * after it (a word of two long syllables is two tokens, and Word keeps the first where the second changes); a
 * katakana word without one is one token, and the half-width mark doesn't end one.
 * <p>
 * <b>Provisional</b>, Word not yet seen to decide them:
 * <ul>
 * <li>the right single quotation mark (U+2019) between two letters stays in the word, as the apostrophe;
 * an apostrophe at a word's edge is a token alone;</li>
 * <li>combining marks, a soft hyphen (U+00AD), and the zero width joiner and non-joiner stay in the token
 * they follow (Devanagari, Arabic and Hebrew with their marks are words, as Latin);</li>
 * <li>the prolonged sound mark (U+30FC) in hiragana, and its half-width form (U+FF70), stay in the run they
 * follow;</li>
 * <li>Thai is broken into words by Java's dictionary breaker, whose words are not always Word's;</li>
 * <li>a script written without spaces, other than Han and kana (Thai, Khmer ..), is one token per run of
 * letters;</li>
 * <li>a no-break space, and any other space separator, is white space; so is a tab character in the
 * text;</li>
 * <li>an underscore, an emoji, an en dash, and anything else not a letter, digit or mark is a token
 * alone; superscript and full-width digits are digits where Unicode says so.</li>
 * </ul>
 * Character level (Word's other setting) is not built: it would be another set of rules beside these, giving
 * the same kind of tokens.
 *
 * @since 17.3.8
 */
final class WordTokens {

	private WordTokens() {}

	private static final int SPACE = 0, OTHER = 1, WORD = 2, HAN = 3, HIRAGANA = 4, KATAKANA = 5;

	private static final String W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	private static int kind(int cp) {
		if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) return SPACE;
		if (Character.isLetterOrDigit(cp)) {
			Character.UnicodeScript script = Character.UnicodeScript.of(cp);
			if (script == Character.UnicodeScript.HAN) return HAN;
			if (script == Character.UnicodeScript.HIRAGANA) return HIRAGANA;
			if (script == Character.UnicodeScript.KATAKANA) return KATAKANA;
			return WORD;
		}
		return OTHER;
	}

	/**
	 * Whether this code point stays in the token it follows: a combining mark, a joiner.  Not the soft hyphen
	 * character (U+00AD), which is a token of its own: Word keeps "data" and the soft hyphen and replaces "base"
	 * (CR-096 section 3.10; a w:softHyphen element is another matter, RunBoundaries).
	 */
	private static boolean continues(int cp) {
		int type = Character.getType(cp);
		return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
				|| type == Character.ENCLOSING_MARK || cp == 0x200C || cp == 0x200D;
	}

	/**
	 * The prolonged sound mark (U+30FC) and its half-width form (U+FF70): Unicode gives them no script of their
	 * own, so they are counted with the kana they follow.  In katakana the full-width mark also ends the token
	 * ({@link #split}).
	 */
	static boolean prolongs(int cp) {
		return cp == 0x30FC || cp == 0xFF70;
	}

	private static boolean apostrophe(int cp) {
		return cp == '\'' || cp == 0x2019;
	}

	/** The text's tokens, in order: together they are the text */
	static List<String> split(String text) {
		List<String> out = new ArrayList<String>();
		int n = text.length();
		for (int i = 0; i < n; ) {
			int cp = text.codePointAt(i);
			int kind = kind(cp);
			int j = i + Character.charCount(cp);
			if (kind >= WORD) {
				while (j < n) {
					int next = text.codePointAt(j);
					int after = j + Character.charCount(next);
					if (kind == KATAKANA && next == 0x30FC) {
						// the (full-width) prolonged sound mark ends a katakana token: the token breaks after it
						j = after;
						break;
					}
					if (continues(next) || kind(next) == kind || ((kind == KATAKANA || kind == HIRAGANA) && prolongs(next))) {
						j = after;
					} else if (kind == WORD && apostrophe(next) && after < n && kind(text.codePointAt(after)) == WORD) {
						j = after;
					} else {
						break;
					}
				}
			}
			if (kind == WORD && Character.UnicodeScript.of(cp) == Character.UnicodeScript.THAI) thai(text.substring(i, j), out);
			else out.add(text.substring(i, j));
			i = j;
		}
		return out;
	}

	/**
	 * A run of letters starting in Thai, broken into words by Java's own dictionary breaker for Thai, where Thai is
	 * written without spaces between words (CR-096 5c, R19).  Word breaks Thai by a dictionary too: it replaces one
	 * word of a sentence and keeps the rest (section 3.11).  PROVISIONAL: the two dictionaries differ; Java's splits
	 * two compounds Word keeps whole (one meaning "buyer", one "thirty"), so it marks less there.  Where the
	 * runtime has no Thai breaker (jdk.localedata left out of a custom image), the run stays one token.  A breaker is
	 * made for each run: it is not safe to share between threads.
	 */
	private static void thai(String run, List<String> out) {
		java.text.BreakIterator breaker = java.text.BreakIterator.getWordInstance(new java.util.Locale("th"));
		breaker.setText(run);
		int start = breaker.first();
		for (int end = breaker.next(); end != java.text.BreakIterator.DONE; start = end, end = breaker.next()) {
			// (never a piece starting with a mark, which would be a token alone: it stays with the piece before)
			if (!out.isEmpty() && start > 0 && continues(run.codePointAt(start))) out.set(out.size() - 1, out.get(out.size() - 1) + run.substring(start, end));
			else out.add(run.substring(start, end));
		}
	}

	/** Whether a token of {@link #split} is a word (letters, digits, a run of one script), not white space or a delimiter */
	static boolean isWord(String token) {
		return token.length() > 0 && kind(token.codePointAt(0)) >= WORD;
	}

	/** Whether this is a text token which is a word; white space, a delimiter and anything not text are not */
	static boolean isWord(XMLToken token) {
		return token.getType() == XMLTokenType.TEXT && isWord(token.getValue());
	}

	/** Whether this is the start tag of a w:t */
	static boolean startsText(XMLToken token) {
		return starts(token, "t");
	}

	/** Whether this is the start tag of the WordprocessingML element of this local name */
	static boolean starts(XMLToken token, String local) {
		if (token.getType() != XMLTokenType.START_ELEMENT || !W_NS.equals(token.getNamespaceURI())) return false;
		String name = token.getName();
		return local.equals(name) || (name != null && name.endsWith(":" + local));
	}

	/** Whether this is a text token of white space, as these rules have it (a no-break space included) */
	static boolean isSpace(XMLToken token) {
		if (token.getType() != XMLTokenType.TEXT) return false;
		String value = token.getValue();
		return value.length() > 0 && kind(value.codePointAt(0)) == SPACE;
	}

	/**
	 * White space as diffx's own tokenizer has it: only this is made a diffx space token, so that what the driver
	 * asks of a token (is it white space?) is answered as it was.
	 */
	private static boolean plainSpace(String piece) {
		char c = piece.charAt(0);
		return piece.length() == 1 && (c == ' ' || c == '\t' || c == '\n' || c == 0x0B || c == '\f' || c == '\r');
	}

	/**
	 * The sequence with the text of each w:t cut into these tokens; text elsewhere (a field's code, a drawing's
	 * values, math) and every other token as they were.  A token never spans two w:t.
	 */
	static Sequence refine(Sequence in) {
		Sequence out = new Sequence(in.getNamespaces());
		List<XMLToken> tokens = in.tokens();
		boolean inText = false;
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < tokens.size(); i++) {
			XMLToken token = tokens.get(i);
			XMLTokenType type = token.getType();
			if (inText && type == XMLTokenType.TEXT) {
				text.append(((TextToken) token).getCharacters());
				continue;
			}
			if (text.length() > 0) {
				for (String piece : split(text.toString())) {
					out.addToken(plainSpace(piece) ? SpaceToken.getInstance(piece) : new WordToken(piece));
				}
				text.setLength(0);
			}
			if (type == XMLTokenType.START_ELEMENT) inText = startsText(token);
			else if (type == XMLTokenType.END_ELEMENT) inText = false;
			out.addToken(token);
		}
		return out;
	}
}
