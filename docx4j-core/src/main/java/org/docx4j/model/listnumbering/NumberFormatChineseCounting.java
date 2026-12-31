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
package org.docx4j.model.listnumbering;

/**
 * {@code w:numFmt chineseCounting}: 十 (10), 十一, 二十, 九十九, and from 100 digit by digit, 一○○, 一○一; ○ for 0.
 * Measured to 32766 (docx4j-core-ts's round core-ts-number-formats).
 *
 * @since 17.3.10
 */
class NumberFormatChineseCounting extends LabelFormatter {

	private static final String DIGITS = "○一二三四五六七八九";

	@Override
	public String format(int in) {
		if (in < 0) {
			throw new NumberFormatException("No Chinese counting label for " + in);
		}
		StringBuilder sb = new StringBuilder();
		if (in >= 10 && in < 100) {
			if (in >= 20) sb.append(DIGITS.charAt(in / 10));
			sb.append('十');
			if (in % 10 > 0) sb.append(DIGITS.charAt(in % 10));
			return sb.toString();
		}
		for (char c : Integer.toString(in).toCharArray()) sb.append(DIGITS.charAt(c - '0'));
		return sb.toString();
	}
}
