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
 * Greek numerals, Word's custom formats {@code α, β, γ, ...} and {@code Α, Β, Γ, ...}: α, β, γ, δ, ε, στ (6), ζ,
 * η, θ, ι (10), ια, ... κ (20), ... ϟ (90), ρ (100), ... ϡ (900).  The thousands come first, as a mark and
 * their numeral; after 9999 Word starts again at α (measured, CR-088).
 */
class NumberFormatGreek extends LabelFormatter {

	static final NumberFormatGreek LOWER = new NumberFormatGreek("α β γ δ ε στ ζ η θ", "ι κ λ μ ν ξ ο π ϟ", "ρ σ τ υ φ χ ψ ω ϡ");
	static final NumberFormatGreek UPPER = new NumberFormatGreek("Α Β Γ Δ Ε ΣΤ Ζ Η Θ", "Ι Κ Λ Μ Ν Ξ Ο Π Ϟ", "Ρ Σ Τ Υ Φ Χ Ψ Ω Ϡ");

	/** What Word puts before the thousands' numeral. */
	private static final String THOUSANDS_MARK = ",";
	private static final int LAST = 9999;

	private final String[] units;
	private final String[] tens;
	private final String[] hundreds;

	private NumberFormatGreek(String units, String tens, String hundreds) {
		this.units = units.split(" ");
		this.tens = tens.split(" ");
		this.hundreds = hundreds.split(" ");
	}

	@Override
	public String format(int in) {
		if (in < 1) {
			throw new NumberFormatException("No Greek numeral for " + in);
		}
		int n = (in - 1) % LAST + 1;
		StringBuilder sb = new StringBuilder();
		if (n >= 1000) sb.append(THOUSANDS_MARK).append(units[n / 1000 - 1]);
		if (n / 100 % 10 > 0) sb.append(hundreds[n / 100 % 10 - 1]);
		if (n / 10 % 10 > 0) sb.append(tens[n / 10 % 10 - 1]);
		if (n % 10 > 0) sb.append(units[n % 10 - 1]);
		return sb.toString();
	}
}
