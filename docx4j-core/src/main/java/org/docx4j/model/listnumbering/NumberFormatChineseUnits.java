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
 * The Chinese formats which write a number with its units: {@code w:numFmt chineseCountingThousand}, 十 (10), 十一,
 * 二十, 一百〇一, 一百一十, 一万〇二; {@code taiwaneseCountingThousand}, 一百零一, 一萬零一百; and with the formal
 * characters and every one written, {@code chineseLegalSimplified}, 壹拾, 贰拾, 壹萬零贰, and
 * {@code ideographLegalTraditional}, 貳拾.  A run of zeros within a number is one zero.  Measured to 32766
 * (docx4j-core-ts's rounds core-ts-number-formats and core-ts-numfmt-2).
 *
 * @since 17.3.10
 */
class NumberFormatChineseUnits extends LabelFormatter {

	static final NumberFormatChineseUnits COUNTING_SIMPLIFIED = new NumberFormatChineseUnits("〇一二三四五六七八九", "十百千万", false);
	static final NumberFormatChineseUnits COUNTING_TRADITIONAL = new NumberFormatChineseUnits("零一二三四五六七八九", "十百千萬", false);
	static final NumberFormatChineseUnits LEGAL_SIMPLIFIED = new NumberFormatChineseUnits("零壹贰叁肆伍陆柒捌玖", "拾佰仟萬", true);
	static final NumberFormatChineseUnits LEGAL_TRADITIONAL = new NumberFormatChineseUnits("零壹貳參肆伍陸柒捌玖", "拾佰仟萬", true);

	private final String digits;
	private final String units;
	/** Whether 10 to 19 have their one: 壹拾. */
	private final boolean oneBeforeTen;

	private NumberFormatChineseUnits(String digits, String units, boolean oneBeforeTen) {
		this.digits = digits;
		this.units = units;
		this.oneBeforeTen = oneBeforeTen;
	}

	@Override
	public String format(int in) {
		if (in < 0 || in > 99999) {
			throw new NumberFormatException("No Chinese label for " + in);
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
			if (place > 0) sb.append(units.charAt(place - 1));
		}
		return sb.toString();
	}
}
