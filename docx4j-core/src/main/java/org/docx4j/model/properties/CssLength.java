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
package org.docx4j.model.properties;

import java.math.BigInteger;

import org.docx4j.UnitsOfMeasurement;
import org.docx4j.model.properties.run.FontSize;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.css.CSSPrimitiveValue;

/**
 * One reading of a CSS length for docx4j's property classes (CR-102), so that each class reads every unit the
 * same way.
 *
 * <ul>
 * <li>The absolute units are exact, as CSS Values and Units 3 §6.2 fixes them: 1in = 2.54cm = 25.4mm = 72pt = 6pc
 * = 96px. Until 17.3.10 px followed {@code docx4j.DPI}, which is now only for a picture that states no size.</li>
 * <li>Outside {@code font-size}, 1em is a fixed 12pt and 1ex 6pt, as Word's own HTML import takes them, whatever
 * the element's size (CR-102 D3 (b), measured in its phase 0).</li>
 * <li>rem is the document's default size ({@link FontSize#mediumHalfPts}), in every property (D5 (b)). It reaches
 * docx4j as openhtmltopdf's unit code 26, past the W3C's; see {@link #CSS_REMS}.</li>
 * <li>A unit read none of these ways (%, a unitless number other than 0, or anything else) is read as nothing, with
 * one WARN, so that the property class writes nothing (D6 (a)). A class with a reading of its own for one of them
 * (line-height's %, a cell margin's %) does it before asking here.</li>
 * <li>0 is 0 in every unit, and without one.</li>
 * </ul>
 *
 * @since 17.3.10
 */
public final class CssLength {

	private static final Logger log = LoggerFactory.getLogger(CssLength.class);

	/** rem: openhtmltopdf's own unit code, past W3C's {@code CSSPrimitiveValue} codes (it is
	 *  {@code com.openhtmltopdf.css.parser.CSSPrimitiveValue.CSS_REMS} in 1.1.x and 1.2.x alike) */
	public static final short CSS_REMS = 26;

	/** 1em outside {@code font-size}: 12pt, as Word's HTML import takes it (CR-102 D3 (b)) */
	public static final int EM_TWIPS = 240;

	/** 1ex outside {@code font-size}: half of {@link #EM_TWIPS} */
	public static final int EX_TWIPS = EM_TWIPS / 2;

	/** The document's default size when {@link FontSize#mediumHalfPts} is unset: 11pt, as {@link FontSize} has it */
	private static final int DEFAULT_HALF_POINTS = 22;

	private CssLength() {
	}

	/**
	 * @return the value's number in its own unit.  A CSS parser's {@code getFloatValue} may ignore the unit it is
	 * asked for (ImportXHTML's adaptor does), so this asks for the value's own.
	 */
	public static float number(CSSPrimitiveValue value) {
		return value.getFloatValue(value.getPrimitiveType());
	}

	/**
	 * @return the twips an absolute length is, unrounded; null for a unit that isn't absolute
	 */
	public static Double absoluteTwips(float number, short unit) {
		switch (unit) {
			case CSSPrimitiveValue.CSS_IN: return number * 1440d;
			case CSSPrimitiveValue.CSS_CM: return number * 1440d / 2.54d;
			case CSSPrimitiveValue.CSS_MM: return number * 1440d / 25.4d;
			case CSSPrimitiveValue.CSS_PT: return number * 20d;
			case CSSPrimitiveValue.CSS_PC: return number * 240d;
			case CSSPrimitiveValue.CSS_PX: return pxToTwips(number);
			default: return null;
		}
	}

	private static final java.util.concurrent.atomic.AtomicBoolean DPI_WARNED = new java.util.concurrent.atomic.AtomicBoolean();

	/**
	 * A CSS px in twips: 1/96in, so 15, whatever {@code docx4j.DPI} is. The first one converted where that isn't 96
	 * logs a WARN, as until 17.3.10 it followed the setting.
	 *
	 * @since 17.3.10
	 */
	public static double pxToTwips(double px) {
		if (UnitsOfMeasurement.DPI != 96 && DPI_WARNED.compareAndSet(false, true)) {
			log.warn("docx4j.DPI is " + UnitsOfMeasurement.DPI + ", but since docx4j 17.3.10 a CSS px doesn't follow it: a px is 1/96in."
					+ " The setting is for a picture which states no size.");
		}
		return px * 15d;
	}

	/**
	 * @return the document's default size in half-points: {@link FontSize#mediumHalfPts}, which ImportXHTML sets
	 * for each conversion, else 22
	 */
	public static int defaultHalfPoints() {
		BigInteger medium = FontSize.mediumHalfPts.get();
		return medium == null ? DEFAULT_HALF_POINTS : medium.intValue();
	}

	/**
	 * A length outside {@code font-size}, in twips: the absolute units exactly, em 12pt, ex 6pt, rem the
	 * document's default size.
	 *
	 * @param cssName the property, for the WARN
	 * @return the twips, rounded; null for a unit read none of these ways, after one WARN
	 */
	public static Integer twips(CSSPrimitiveValue value, String cssName) {
		float number = number(value);
		if (number == 0f) {
			return 0;
		}
		short unit = value.getPrimitiveType();
		Double twips = absoluteTwips(number, unit);
		if (twips == null) {
			switch (unit) {
				case CSSPrimitiveValue.CSS_EMS: twips = (double) number * EM_TWIPS; break;
				case CSSPrimitiveValue.CSS_EXS: twips = (double) number * EX_TWIPS; break;
				case CSS_REMS: twips = (double) number * defaultHalfPoints() * 10; break;
				default:
					unread(cssName, value);
					return null;
			}
		}
		return (int) Math.round(twips);
	}

	/**
	 * The WARN for a unit a property class doesn't read: it writes nothing (CR-102 D6 (a)).
	 */
	public static void unread(String cssName, CSSPrimitiveValue value) {
		log.warn("{}: {} is in a unit docx4j doesn't read here (CSS unit code {}); nothing written (CR-102)",
				cssName, value.getCssText(), value.getPrimitiveType());
	}
}
