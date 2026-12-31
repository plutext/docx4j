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
 * {@code w:numFmt japaneseCounting}, and Word's custom format {@code 一, 二, 三, ...}, which it numbers alike: 十 (10), 十一, 二十,
 * 百 (100), 千 (1000), 一万 (10000); a one is written before 万, and before 千 only after 万 (11000 is 一万一千).
 * No zeros within a number (measured to 32766, CR-088).
 */
class NumberFormatJapaneseCounting extends LabelFormatter {

	private static final String DIGITS = "一二三四五六七八九";

	/** The label for 0, or null for none. */
	private final String zero;

	NumberFormatJapaneseCounting(String zero) {
		this.zero = zero;
	}

	@Override
	public String format(int in) {
		if (in == 0 && zero != null) return zero;
		if (in < 1 || in > 99999) {
			throw new NumberFormatException("No Japanese counting label for " + in);
		}
		StringBuilder sb = new StringBuilder();
		if (in >= 10000) sb.append(DIGITS.charAt(in / 10000 - 1)).append('万');
		append(sb, in / 1000 % 10, '千', in >= 10000);
		append(sb, in / 100 % 10, '百', false);
		append(sb, in / 10 % 10, '十', false);
		if (in % 10 > 0) sb.append(DIGITS.charAt(in % 10 - 1));
		return sb.toString();
	}

	private static void append(StringBuilder sb, int digit, char unit, boolean one) {
		if (digit == 0) return;
		if (digit > 1 || one) sb.append(DIGITS.charAt(digit - 1));
		sb.append(unit);
	}
}
