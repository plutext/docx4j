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

import java.util.HashMap;
import java.util.Map;

/**
 * The custom number formats ({@code w:numFmt w:val="custom" w:format="..."}) Word numbers.  Word knows a
 * format by its whole string, and these are the ones it was seen to know (CR-088 phase 0); it draws any
 * other, however plain ({@code a, b, c, ...}), in decimal.
 *
 * @since 17.3.10 (CR-088)
 */
public final class CustomNumberFormats {

	private static final Map<String, LabelFormatter> FORMATS = new HashMap<String, LabelFormatter>();

	static {
		FORMATS.put("01, 02, 03, ...", new ZeroPadded(2));
		FORMATS.put("001, 002, 003, ...", new ZeroPadded(3));
		FORMATS.put("0001, 0002, 0003, ...", new ZeroPadded(4));
		FORMATS.put("00001, 00002, 00003, ...", new ZeroPadded(5));
		FORMATS.put("α, β, γ, ...", NumberFormatGreek.LOWER);
		FORMATS.put("Α, Β, Γ, ...", NumberFormatGreek.UPPER);
		FORMATS.put("a, ç, ĝ, ...", NumberFormatAlphabet.TURKISH_LOWER);
		FORMATS.put("A, Ç, Ĝ, ...", NumberFormatAlphabet.TURKISH_UPPER);
		FORMATS.put("а, й, к, ...", NumberFormatAlphabet.BULGARIAN_LOWER);
		FORMATS.put("一, 二, 三, ...", new NumberFormatJapaneseCounting(null));
	}

	private CustomNumberFormats() {}

	/** The formatter for a {@code w:format}, or null where Word doesn't know it either. */
	public static LabelFormatter get(String format) {
		return format == null ? null : FORMATS.get(format);
	}

	/** Decimal, with zeros before it to a width: 001 ... 099, 100 ... 999, 1000. */
	private static final class ZeroPadded extends LabelFormatter {
		private final int width;

		ZeroPadded(int width) {
			this.width = width;
		}

		@Override
		public String format(int in) {
			StringBuilder sb = new StringBuilder(Integer.toString(in));
			while (sb.length() < width) sb.insert(0, '0');
			return sb.toString();
		}
	}
}
