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
package org.docx4j.convert.out;

import java.util.Locale;

import org.docx4j.Docx4jProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What PDF and HTML output do where docx4j leaves something out of a document (CR-089 D1): an element whose
 * conversion failed, or a drawing, diagram or picture docx4j can't draw.
 *
 * <p>The JVM's default is the property {@value #PROPERTY} ({@code best-effort} or {@code strict}); a conversion sets
 * its own on its settings ({@link AbstractConversionSettings#setErrorHandling}), which is what to use where one JVM
 * converts documents of both kinds.  What was left out is reported per conversion, either way
 * ({@link AbstractConversionSettings#getReport}).</p>
 *
 * <p>Both apply to the visitor route, which {@code Docx4J.toFO} and {@code Docx4J.toHTML} take by default; the XSLT
 * route ({@code Docx4J.FLAG_EXPORT_PREFER_XSL}) behaves as it did before 17.3.8.  Neither catches what Apache FOP
 * refuses in the FO after docx4j has written it.</p>
 *
 * @since 17.3.8
 */
public enum ErrorHandling {

	/**
	 * The output is written without what docx4j left out, and each omission is reported: an element whose conversion
	 * threw a {@code RuntimeException} is written as nothing ({@link ConversionReport#ELEMENT_FAILED}), and a
	 * drawing docx4j can't draw is left out as before.  The default.
	 */
	BEST_EFFORT("best-effort"),

	/**
	 * No output where docx4j left something out: the conversion throws (a {@code Docx4JException}, whose cause is an
	 * {@link OutputIncompleteException} naming the first omission) before any of the output is written.  Content
	 * drawn, but not as Word draws it (an effect, a fill, a font), is reported and does not stop the conversion: docx4j
	 * can't tell every such difference.  Content the package itself doesn't hold stops it too, whoever is at fault: a
	 * picture whose part holds no data ({@code render.picture.missing}), a SmartArt diagram whose data part is missing or
	 * whose drawing cache can't be read ({@code render.smartart.broken}).
	 */
	STRICT("strict");

	/** The JVM's default: {@code best-effort} or {@code strict} */
	public static final String PROPERTY = "docx4j.convert.out.errorHandling";

	/** The property {@value #PROPERTY} replaces (no code read it); {@code false} is read as {@code strict} */
	static final String LOSSY_PROPERTY = "docx4j.Convert.Out.Lossy";

	private static final Logger log = LoggerFactory.getLogger(ErrorHandling.class);

	private final String value;

	ErrorHandling(String value) {
		this.value = value;
	}

	/** The property's value for this: {@code best-effort} or {@code strict} */
	public String value() {
		return value;
	}

	/** The handling a value names, ignoring case; null for none */
	public static ErrorHandling fromValue(String value) {
		if (value == null) return null;
		String v = value.trim().toLowerCase(Locale.ROOT);
		for (ErrorHandling h : values()) {
			if (h.value.equals(v)) return h;
		}
		return null;
	}

	/**
	 * The JVM's default: {@value #PROPERTY}; where that isn't set, {@code strict} if {@code docx4j.Convert.Out.Lossy}
	 * is {@code false}; otherwise {@code best-effort}.  A value that names neither is warned of, and taken as
	 * {@code best-effort}.
	 */
	public static ErrorHandling fromProperties() {
		String v = Docx4jProperties.getProperty(PROPERTY);
		if (v != null && !v.trim().isEmpty()) {
			ErrorHandling h = fromValue(v);
			if (h != null) return h;
			log.warn(PROPERTY + "=" + v + " names neither best-effort nor strict: best-effort");
			return BEST_EFFORT;
		}
		String lossy = Docx4jProperties.getProperty(LOSSY_PROPERTY);
		if (lossy != null && "false".equalsIgnoreCase(lossy.trim())) return STRICT;
		return BEST_EFFORT;
	}

	@Override
	public String toString() {
		return value;
	}
}
