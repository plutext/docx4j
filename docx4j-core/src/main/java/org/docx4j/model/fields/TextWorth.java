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
import java.util.ArrayList;
import java.util.List;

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
		if (text == null) return null;
		try {
			TextWorth worth = new TextWorth(text, symbols == null ? Formula.Symbols.DEFAULT : symbols);
			BigDecimal sum = worth.sum(0);
			return sum == null ? null : sum.round(new MathContext(30));
		} catch (NoWorth | ArithmeticException | NumberFormatException e) { // the last two: too large, or not finite
			return null;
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
