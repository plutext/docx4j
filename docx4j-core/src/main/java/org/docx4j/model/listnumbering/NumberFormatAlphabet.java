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
package org.docx4j.model.listnumbering;

/**
 * A format that counts through an alphabet the way Word does for every lettered
 * {@code w:numFmt} (ECMA-376 17.18.59): the n-th letter for n up to the alphabet's
 * length, then that letter repeated - after z comes aa, bb, cc, not ab.  The
 * alphabet is given as the letters in order; the Cyrillic, Arabic and Thai
 * instances are the letter sets Word's own labels use, which leave out some
 * letters of each script (Russian has no ё, й, ъ, ь;
 * Thai omits the two obsolete consonants ฃ and ฅ, and ฆ).  Word repeats a letter up to 30
 * times, then starts again from the first; so do the instances it was measured with.
 *
 * @since 17.2.0
 */
public class NumberFormatAlphabet extends LabelFormatter {

	/** {@code russianLower}. */
	public static final NumberFormatAlphabet RUSSIAN_LOWER = new NumberFormatAlphabet(
			"абвгдежзиклмнопрстуфхцчшщыэюя", 30);
	/** {@code russianUpper}. */
	public static final NumberFormatAlphabet RUSSIAN_UPPER = new NumberFormatAlphabet(
			"АБВГДЕЖЗИКЛМНОПРСТУФХЦЧШЩЫЭЮЯ", 30);
	/** {@code arabicAlpha}: the 28 letters in alphabetical (hija'i) order, each followed by a zero-width non-joiner,
	 *  so that repeated ones don't join; up to 14 of one. */
	public static final NumberFormatAlphabet ARABIC_ALPHA = new NumberFormatAlphabet(
			"أبتثجحخدذرزسشصضطظعغفقكلمنهوي", 14, "\u200c");
	/** {@code thaiLetters}: 41 consonants, as Word has them. */
	public static final NumberFormatAlphabet THAI_LETTERS = new NumberFormatAlphabet(
			"กขคงจฉชซฌญฎฏฐฑฒณดตถทธนบปผฝพฟภมยรลวศษสหฬอฮ", 30);

	/** The Turkish alphabet, Word's custom format {@code a, ç, ĝ, ...}.  Word repeats a letter up to 30
	 *  times, then starts again (measured, CR-088).  @since 17.3.10 */
	static final NumberFormatAlphabet TURKISH_LOWER = new NumberFormatAlphabet("abcçdefgğhıijklmnoöprsştuüvyz", 30);
	/** {@code A, Ç, Ĝ, ...}. */
	static final NumberFormatAlphabet TURKISH_UPPER = new NumberFormatAlphabet("ABCÇDEFGĞHIİJKLMNOÖPRSŞTUÜVYZ", 30);
	/** The Bulgarian alphabet but for ь, Word's custom format {@code а, й, к, ...}. */
	static final NumberFormatAlphabet BULGARIAN_LOWER = new NumberFormatAlphabet("абвгдежзийклмнопрстуфхцчшщъюя", 30);

	private final String letters;
	/** How often a letter is repeated before the count starts again; 0 for no limit. */
	private final int maxRepeats;
	/** What follows each letter. */
	private final String after;

	public NumberFormatAlphabet(String letters) {
		this(letters, 0);
	}

	NumberFormatAlphabet(String letters, int maxRepeats) {
		this(letters, maxRepeats, "");
	}

	private NumberFormatAlphabet(String letters, int maxRepeats, String after) {
		this.letters = letters;
		this.maxRepeats = maxRepeats;
		this.after = after;
	}

	@Override
	public String format(int in) {
		if (in < 1) {
			throw new NumberFormatException("No letter for " + in);
		}
		int len = letters.length();
		if (maxRepeats > 0) in = (in - 1) % (len * maxRepeats) + 1;
		char letter = letters.charAt((in - 1) % len);
		int times = (in - 1) / len + 1;
		StringBuilder sb = new StringBuilder(times);
		for (int i = 0; i < times; i++) sb.append(letter).append(after);
		return sb.toString();
	}
}
