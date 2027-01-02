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
package org.docx4j.model.fields;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A date field's result where it has no {@code \@} picture, as Word writes it: the short date and long time of the
 * document's default language ({@code w:docDefaults} {@code w:lang}), in Windows' patterns for that language
 * (CR-089 phase 10, Word round cr089-at4: de-DE {@code 03.02.2024 15:05:00}, en-AU {@code 3/02/2024 3:05:00 PM}),
 * read from the table {@code windows-date-time-formats.tsv} (Windows' own data, without a user's overrides).  Where
 * the document names no default language, or one Windows has no culture for, en-US's ({@code M/d/yyyy h:mm:ss tt}):
 * Word takes its own language there, which docx4j can't know.  Gregorian, with ASCII digits (unmeasured for a
 * culture whose calendar is another: 9 of Windows' 574).
 *
 * @since 17.3.8
 */
public final class WindowsDateFormats {

	private static final Logger log = LoggerFactory.getLogger(WindowsDateFormats.class);

	/** One culture's patterns: short date, long time, AM, PM */
	static final class Culture {
		final String name, shortDate, longTime, am, pm;
		Culture(String name, String shortDate, String longTime, String am, String pm) {
			this.name = name;
			this.shortDate = shortDate;
			this.longTime = longTime;
			this.am = am;
			this.pm = pm;
		}
	}

	/** The cultures by name in lower case, in the table's order */
	private static final Map<String, Culture> CULTURES = load();

	private static Map<String, Culture> load() {
		Map<String, Culture> cultures = new LinkedHashMap<String, Culture>();
		try (InputStream in = WindowsDateFormats.class.getResourceAsStream("windows-date-time-formats.tsv")) {
			if (in == null) {
				log.error("windows-date-time-formats.tsv is missing: a date field with no picture is written in en-US's form");
				return Collections.emptyMap();
			}
			BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			for (String line; (line = r.readLine()) != null;) {
				if (line.isEmpty() || line.startsWith("#")) continue;
				String[] f = line.split("\t", -1);
				if (f.length < 5) continue;
				cultures.put(f[0].toLowerCase(Locale.ROOT), new Culture(f[0], f[1], f[2], f[3], f[4]));
			}
		} catch (Exception e) {
			log.error("windows-date-time-formats.tsv can't be read: " + e.getMessage(), e);
		}
		return cultures;
	}

	private static final Culture EN_US = new Culture("en-US", "M/d/yyyy", "h:mm:ss tt", "AM", "PM");

	private WindowsDateFormats() {
	}

	/**
	 * The culture for a language tag ({@code de-DE}): that culture; for a language alone ({@code de}) or one whose
	 * region Windows has no culture for, the language's own country's ({@code de-DE}), else its first; else en-US.
	 */
	static Culture culture(String lang) {
		Culture c = find(lang);
		return c != null ? c : EN_US;
	}

	/** {@link #culture(String)}, or null where Windows has no culture of the language */
	static Culture find(String lang) {
		if (lang == null || lang.trim().isEmpty()) return null;
		String tag = lang.trim().replace('_', '-').toLowerCase(Locale.ROOT);
		Culture c = CULTURES.get(tag);
		if (c != null) return c;
		String language = tag.indexOf('-') < 0 ? tag : tag.substring(0, tag.indexOf('-'));
		c = CULTURES.get(language + "-" + language);
		if (c != null) return c;
		for (Map.Entry<String, Culture> e : CULTURES.entrySet()) {
			if (e.getKey().startsWith(language + "-")) return e.getValue();
		}
		return null;
	}

	/**
	 * A date as Word writes a DOCPROPERTY with no picture: the language's short date, and, where asked for, a space and its
	 * short time (its long time without the seconds: {@code 8/12/2027 4:04 PM}).
	 *
	 * @param lang the document's default language ({@link FieldContext#documentLanguage}), or null
	 * @param zone the zone to write it in (null: the JVM's)
	 * @since 17.3.10
	 */
	static String shortDate(Date date, String lang, TimeZone zone, boolean time) {
		Culture c = culture(lang);
		Locale locale = Locale.forLanguageTag(c.name);
		Calendar cal = new GregorianCalendar(zone == null ? TimeZone.getDefault() : zone, locale);
		cal.setTime(date);
		String day = format(c.shortDate, cal, locale, c);
		return time ? day + " " + format(c.longTime.replaceAll("[:.]ss?", ""), cal, locale, c) : day;
	}

	/**
	 * The date and time as Word writes a date field with no picture: the language's short date, a space, its long
	 * time.
	 *
	 * @param lang the document's default language ({@link FieldContext#documentLanguage}), or null
	 * @param zone the zone to write the time in (null: the JVM's)
	 */
	public static String shortDateLongTime(Date date, String lang, TimeZone zone) {
		Culture c = culture(lang);
		Locale locale = Locale.forLanguageTag(c.name);
		Calendar cal = new GregorianCalendar(zone == null ? TimeZone.getDefault() : zone, locale);
		cal.setTime(date);
		return format(c.shortDate, cal, locale, c) + " " + format(c.longTime, cal, locale, c);
	}

	/**
	 * A Windows date or time pattern applied: {@code d dd ddd dddd}, {@code M MM MMM MMMM}, {@code y yy yyyy},
	 * {@code h hh H HH}, {@code m mm}, {@code s ss}, {@code t tt} (the culture's designator, or its first
	 * character), {@code g gg} (the era, AD), a quoted literal, any other character itself.
	 */
	static String format(String pattern, Calendar cal, Locale locale, Culture c) {
		StringBuilder out = new StringBuilder();
		java.text.DateFormatSymbols names = java.text.DateFormatSymbols.getInstance(locale);
		int i = 0, n = pattern.length();
		while (i < n) {
			char ch = pattern.charAt(i);
			if (ch == '\'' || ch == '"') {
				int close = pattern.indexOf(ch, i + 1);
				if (close < 0) close = n;
				out.append(pattern, i + 1, close);
				i = close + 1;
				continue;
			}
			if (ch == '\\' && i + 1 < n) {
				out.append(pattern.charAt(i + 1));
				i += 2;
				continue;
			}
			int run = 1;
			while (i + run < n && pattern.charAt(i + run) == ch) run++;
			switch (ch) {
			case 'd':
				if (run == 1) out.append(cal.get(Calendar.DAY_OF_MONTH));
				else if (run == 2) pad(out, cal.get(Calendar.DAY_OF_MONTH), 2);
				else if (run == 3) out.append(names.getShortWeekdays()[cal.get(Calendar.DAY_OF_WEEK)]);
				else out.append(names.getWeekdays()[cal.get(Calendar.DAY_OF_WEEK)]);
				break;
			case 'M':
				if (run == 1) out.append(cal.get(Calendar.MONTH) + 1);
				else if (run == 2) pad(out, cal.get(Calendar.MONTH) + 1, 2);
				else if (run == 3) out.append(names.getShortMonths()[cal.get(Calendar.MONTH)]);
				else out.append(names.getMonths()[cal.get(Calendar.MONTH)]);
				break;
			case 'y': {
				int y = cal.get(Calendar.YEAR);
				if (run <= 2) pad(out, y % 100, run);
				else pad(out, y, run);
				break;
			}
			case 'h': {
				int h = cal.get(Calendar.HOUR);
				pad(out, h == 0 ? 12 : h, Math.min(run, 2));
				break;
			}
			case 'H':
				pad(out, cal.get(Calendar.HOUR_OF_DAY), Math.min(run, 2));
				break;
			case 'm':
				pad(out, cal.get(Calendar.MINUTE), Math.min(run, 2));
				break;
			case 's':
				pad(out, cal.get(Calendar.SECOND), Math.min(run, 2));
				break;
			case 't': {
				String designator = cal.get(Calendar.AM_PM) == Calendar.AM ? c.am : c.pm;
				out.append(run == 1 && !designator.isEmpty() ? designator.substring(0, 1) : designator);
				break;
			}
			case 'g':
				out.append(names.getEras()[cal.get(Calendar.ERA)]);
				break;
			default:
				for (int k = 0; k < run; k++) out.append(ch);
			}
			i += run;
		}
		return out.toString();
	}

	private static void pad(StringBuilder out, int value, int width) {
		String s = Integer.toString(value);
		for (int k = s.length(); k < width; k++) out.append('0');
		out.append(s);
	}
}
