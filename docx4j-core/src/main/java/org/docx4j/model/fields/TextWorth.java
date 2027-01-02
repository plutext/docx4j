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
package org.docx4j.model.fields;

import java.math.BigDecimal;
import java.math.MathContext;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a text is worth to a field's number format ({@code \* ARABIC}) or numeric picture ({@code \# "0.00"}): Word works
 * the whole text out as a formula (docx4j-core-ts's Word rounds core-ts-names-2 and core-ts-japanese-2, docx4j's hash-w1).
 *
 * <ul>
 * <li>Numbers with words, commas, colons or only spaces between them are added: {@code 1, 2, 3} is 6, {@code 10:30} 40.</li>
 * <li>{@code + - * / ^ %} and brackets act as in a formula: {@code 12-5} is 7, {@code 3 * -2} -6, {@code 2 * (3 + 4)} 14.</li>
 * <li>But a number alone in brackets is below zero: {@code (5)} is -5, and {@code 5 - (2)} 7.</li>
 * <li>A currency sign counts for nothing: {@code $5 - $3} is 2.  An operator with a word after it is a word's.</li>
 * <li>A group separator is one before three digits alone: {@code 1,234} is a number, {@code 12,5} two.</li>
 * <li>A text is worth nothing, and left as it is, where it has no number ({@code N/A}), divides by zero, ends in an
 * operator ({@code 5 -}), has a sign after a currency sign ({@code $-5}) or an exponent ({@code 1e3}), or has an operator
 * and a comma which groups nothing ({@code 12 * 1,5}).</li>
 * <li>So is a date ({@link #isDate}), where docx4j departs from Word: it makes 2007 of {@code 2027-12-08}, and 2035 of
 * {@code 8 December 2027}.</li>
 * </ul>
 */
final class TextWorth {

	/** Anything which isn't a number, an operator or a bracket. */
	private static final Object WORD = "word";
	private static final Object END = "end";
	private static final int MAX_DEPTH = 50, MAX_DIGITS = 400;

	private static final class NoWorth extends Exception {
		private static final long serialVersionUID = 1L;
		NoWorth() {
			super(null, null, false, false);
		}
	}

	/** Its numbers (BigDecimal), operators and brackets (Character), and {@link #WORD} for what else there is. */
	private final List<Object> tokens = new ArrayList<Object>();
	private int pos;

	/** The text's worth, or null where it has none. */
	static BigDecimal of(String text, Formula.Symbols symbols) {
		if (text == null || isDate(text)) return null;
		try {
			TextWorth worth = new TextWorth(text, symbols == null ? Formula.Symbols.DEFAULT : symbols);
			BigDecimal sum = worth.sum(0);
			return sum == null ? null : sum.round(new MathContext(30));
		} catch (NoWorth | ArithmeticException | NumberFormatException e) { // the last two: too large, or not finite
			return null;
		}
	}

	private static final String TIME = "(?:(?:\\s*T|,?\\s+)\\d{1,2}:\\d{2}(?::\\d{2}(?:[.,]\\d{1,9})?)?(?:\\s?[AaPp]\\.?[Mm]\\.?)?\\s?(?:Z|[-+]\\d{2}:?\\d{2})?)?";
	private static final String WEEKDAY = "(?:\\p{L}{2,20}\\.?,?\\s)?", ORDINAL = "(?:\\.|st|nd|rd|th|er|\\u00BA)?", OF = "(?:\\sde)?";
	private static final Pattern YEAR_FIRST = Pattern.compile("(\\d{4})([-/.])(\\d{1,2})\\2(\\d{1,2})" + TIME),
			YEAR_LAST = Pattern.compile("(\\d{1,2})([-/.])(\\d{1,2})\\2(\\d{4})" + TIME),
			DAY_MONTH = Pattern.compile(WEEKDAY + "(\\d{1,2})" + ORDINAL + OF + "[\\s-](\\p{L}[\\p{L}\\p{M}]{0,20})\\.?,?" + OF + "[\\s-](\\d{4})" + TIME),
			MONTH_DAY = Pattern.compile(WEEKDAY + "(\\p{L}[\\p{L}\\p{M}]{0,20})\\.?\\s(\\d{1,2})" + ORDINAL + ",?\\s(\\d{4})" + TIME),
			EAST_ASIAN = Pattern.compile("(\\d{4})\\s?[\\u5E74\\uB144]\\s?(\\d{1,2})\\s?[\\u6708\\uC6D4]\\s?(\\d{1,2})\\s?[\\u65E5\\uC77C]" + TIME);

	/**
	 * Whether the whole text is a date, with a time or not: {@code 2027-12-08T20:05:06}, {@code 8/12/2027}, {@code 8.12.2027},
	 * {@code 8 December 2027}, {@code Dec 8, 2027}.  Its year has four digits, and a month's name is one in some language
	 * Java knows; {@code 8/12/27} and {@code 10:30} could be something else.
	 */
	static boolean isDate(String text) {
		String t = text.replace('\u00A0', ' ').replace('\u202F', ' ').trim(); // French has no-break spaces in a date
		if (t.length() < 8 || t.length() > 80) return false;
		Matcher m = YEAR_FIRST.matcher(t);
		if (m.matches()) return monthAndDay(m.group(3), m.group(4));
		m = YEAR_LAST.matcher(t);
		if (m.matches()) return monthAndDay(m.group(1), m.group(3)) || monthAndDay(m.group(3), m.group(1));
		m = EAST_ASIAN.matcher(t);
		if (m.matches()) return monthAndDay(m.group(2), m.group(3));
		m = DAY_MONTH.matcher(t);
		if (m.matches()) return monthAndDay("1", m.group(1)) && Months.NAMES.contains(Months.key(m.group(2)));
		m = MONTH_DAY.matcher(t);
		return m.matches() && monthAndDay("1", m.group(2)) && Months.NAMES.contains(Months.key(m.group(1)));
	}

	private static boolean monthAndDay(String month, String day) {
		int m = Integer.parseInt(month), d = Integer.parseInt(day);
		return m >= 1 && m <= 12 && d >= 1 && d <= 31;
	}

	/** The months' names, long and short, in every language Java knows; read when a text first looks like a date with one. */
	private static final class Months {
		static final Set<String> NAMES = new HashSet<String>();
		static {
			for (Locale locale : Locale.getAvailableLocales()) {
				for (int style : new int[] { Calendar.LONG_FORMAT, Calendar.LONG_STANDALONE, Calendar.SHORT_FORMAT, Calendar.SHORT_STANDALONE }) {
					Map<String, Integer> names = new GregorianCalendar(2027, 0, 1).getDisplayNames(Calendar.MONTH, style, locale);
					if (names == null) continue;
					for (String name : names.keySet()) if (name.length() > 1) NAMES.add(key(name));
				}
			}
		}
		static String key(String name) {
			String k = Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
			return k.endsWith(".") ? k.substring(0, k.length() - 1) : k;
		}
	}

	private TextWorth(String text, Formula.Symbols symbols) throws NoWorth {
		boolean operator = false, separator = false;
		char last = ' '; // spaces apart
		int i = 0;
		while (i < text.length()) {
			char c = text.charAt(i);
			if (isDigit(text, i) || c == symbols.decimal && isDigit(text, i + 1)) {
				StringBuilder number = new StringBuilder();
				boolean point = false;
				for (; i < text.length(); i++) {
					c = text.charAt(i);
					if (isDigit(text, i)) number.append(c);
					else if (c == symbols.decimal && !point) {
						point = true;
						number.append('.');
					} else if (!(!point && symbols.groups(c) && isDigit(text, i + 1) && isDigit(text, i + 2) && isDigit(text, i + 3)
							&& !isDigit(text, i + 4))) break;
				}
				if (number.length() > MAX_DIGITS) throw new NoWorth();
				tokens.add(new BigDecimal(number.toString()));
				last = '0';
				if (i < text.length()) {
					c = text.charAt(i);
					if ((c == 'e' || c == 'E') && isDigit(text, i + 1)) throw new NoWorth();
					if (symbols.groups(c) && isDigit(text, i + 1)) separator = true;
				}
				continue;
			}
			if ((c == '-' || c == '+') && Character.getType(last) == Character.CURRENCY_SYMBOL) throw new NoWorth();
			if ("+-*/^".indexOf(c) >= 0) operator = true;
			if (!Character.isWhitespace(c)) last = c;
			if ("+-*/^%()".indexOf(c) >= 0) tokens.add(c);
			else if (!Character.isWhitespace(c) && Character.getType(c) != Character.CURRENCY_SYMBOL
					&& (tokens.isEmpty() || tokens.get(tokens.size() - 1) != WORD)) tokens.add(WORD);
			i++;
		}
		if (operator && separator) throw new NoWorth();
	}

	private static boolean isDigit(String text, int at) {
		return at < text.length() && text.charAt(at) >= '0' && text.charAt(at) <= '9';
	}

	private Object token(int at) {
		return at < tokens.size() ? tokens.get(at) : END;
	}

	private boolean at(char c) {
		return token(pos).equals(c);
	}

	/** To the bracket that ends it, or the end: null where there is no number in it. */
	private BigDecimal sum(int depth) throws NoWorth {
		if (depth > MAX_DEPTH) throw new NoWorth();
		BigDecimal sum = null;
		while (token(pos) != END) {
			if (at(')')) {
				if (depth > 0) return sum;
				pos++; // it closes nothing
			} else if (token(pos) == WORD || at('*') || at('/') || at('^') || at('%')) {
				pos++; // nothing for it to act on
			} else {
				BigDecimal term = product(depth);
				if (term != null) sum = sum == null ? term : sum.add(term);
			}
		}
		return sum;
	}

	private BigDecimal product(int depth) throws NoWorth {
		BigDecimal product = power(depth);
		while (product != null && (at('*') || at('/')) && token(pos + 1) != WORD) {
			boolean times = at('*');
			pos++;
			BigDecimal by = operand(power(depth));
			if (!times && by.signum() == 0) throw new NoWorth();
			product = times ? product.multiply(by, MathContext.DECIMAL128) : product.divide(by, MathContext.DECIMAL128);
		}
		return product;
	}

	private BigDecimal power(int depth) throws NoWorth {
		BigDecimal power = signed(depth);
		while (power != null && at('^') && token(pos + 1) != WORD) {
			pos++;
			power = BigDecimal.valueOf(Math.pow(power.doubleValue(), operand(signed(depth)).doubleValue()));
		}
		return power;
	}

	private static BigDecimal operand(BigDecimal value) throws NoWorth {
		if (value == null) throw new NoWorth();
		return value;
	}

	/** A number or a sum in brackets, with its signs; null where its signs are a word's, or its brackets hold no number. */
	private BigDecimal signed(int depth) throws NoWorth {
		boolean negative = false;
		for (; at('-') || at('+'); pos++) negative ^= at('-');
		BigDecimal value;
		if (token(pos) instanceof BigDecimal) {
			value = (BigDecimal) token(pos++);
		} else if (at('(')) {
			if (token(pos + 1) instanceof BigDecimal && token(pos + 2).equals(')')) {
				value = ((BigDecimal) token(pos + 1)).negate();
				pos += 3;
			} else {
				pos++;
				value = sum(depth + 1);
				if (at(')')) pos++;
			}
		} else if (token(pos) == WORD || at(')')) {
			return null;
		} else {
			throw new NoWorth(); // an operator with nothing after it, or another
		}
		if (value == null) return null;
		for (; at('%'); pos++) value = value.movePointLeft(2);
		return negative ? value.negate() : value;
	}
}
