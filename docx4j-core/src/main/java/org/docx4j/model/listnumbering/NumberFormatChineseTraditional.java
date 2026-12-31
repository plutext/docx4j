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
 * {@code w:numFmt taiwaneseCountingThousand}: 十 (10), 十一, 二十, 一百零一, 一百一十, 一萬零一百; and
 * {@code ideographLegalTraditional}, with the formal characters and every one written: 壹拾, 壹拾壹, 貳拾.
 * A run of zeros within a number is one 零.  Measured to 32766 (docx4j-core-ts's round core-ts-number-formats).
 *
 * @since 17.3.10
 */
class NumberFormatChineseTraditional extends LabelFormatter {

	static final NumberFormatChineseTraditional COUNTING_THOUSAND = new NumberFormatChineseTraditional("零一二三四五六七八九", "十百千", false);
	static final NumberFormatChineseTraditional LEGAL = new NumberFormatChineseTraditional("零壹貳參肆伍陸柒捌玖", "拾佰仟", true);

	private final String digits;
	private final String units;
	/** Whether 10 to 19 have their one: 壹拾. */
	private final boolean oneBeforeTen;

	private NumberFormatChineseTraditional(String digits, String units, boolean oneBeforeTen) {
		this.digits = digits;
		this.units = units;
		this.oneBeforeTen = oneBeforeTen;
	}

	@Override
	public String format(int in) {
		if (in < 0 || in > 99999) {
			throw new NumberFormatException("No Traditional Chinese label for " + in);
		}
		if (in < 10) return digits.substring(in, in + 1);
		StringBuilder sb = new StringBuilder();
		boolean zero = false;
		for (int place = 4, unit = 10000; place >= 0; place--, unit /= 10) {
			int digit = in / unit % 10;
			if (digit == 0) {
				zero = sb.length() > 0;
				continue;
			}
			if (zero) sb.append(digits.charAt(0));
			zero = false;
			if (oneBeforeTen || in >= 20 || place != 1) sb.append(digits.charAt(digit));
			if (place == 4) sb.append('萬');
			else if (place > 0) sb.append(units.charAt(place - 1));
		}
		return sb.toString();
	}
}
