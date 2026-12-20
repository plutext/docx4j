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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Proxy;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.UnitsOfMeasurement;
import org.docx4j.model.properties.paragraph.Indent;
import org.docx4j.model.properties.paragraph.LineSpacing;
import org.docx4j.model.properties.paragraph.SpaceAfter;
import org.docx4j.model.properties.paragraph.SpaceBefore;
import org.docx4j.model.properties.run.FontSize;
import org.docx4j.model.properties.run.Spacing;
import org.docx4j.model.properties.table.CellMarginLeft;
import org.docx4j.model.properties.table.tr.TrHeight;
import org.docx4j.wml.CTHeight;
import org.docx4j.wml.CTSignedTwipsMeasure;
import org.docx4j.wml.HpsMeasure;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase.Ind;
import org.docx4j.wml.RPr;
import org.docx4j.wml.STLineSpacingRule;
import org.docx4j.wml.TblPr;
import org.docx4j.wml.TblWidth;
import org.docx4j.wml.TcPr;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.slf4j.LoggerFactory;
import org.w3c.dom.css.CSSPrimitiveValue;
import org.w3c.dom.css.CSSValue;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;

/**
 * CR-102: every CSS length class reads every absolute unit exactly; em is 12pt and ex 6pt outside font-size, as
 * Word's HTML import takes them; rem (openhtmltopdf's 26) is the document's default size; line-height is a multiple
 * (auto) for a % or a number and a height with at-least for a length, as Word's HTML import writes it; and a unit
 * a class doesn't read writes nothing, with one WARN.
 */
public class CssLengthUnitsTest {

	private static final short REM = 26;

	private final List<ILoggingEvent> events = new ArrayList<ILoggingEvent>();
	private ch.qos.logback.classic.Logger logger;
	private AppenderBase<ILoggingEvent> appender;

	@Before
	public void captureTheLog() {
		FontSize.mediumHalfPts.set(BigInteger.valueOf(22));
		logger = (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(CssLength.class);
		appender = new AppenderBase<ILoggingEvent>() {
			@Override
			protected void append(ILoggingEvent event) {
				events.add(event);
			}
		};
		appender.setContext(logger.getLoggerContext());
		appender.start();
		logger.addAppender(appender);
	}

	@After
	public void releaseTheLog() {
		logger.detachAppender(appender);
		appender.stop();
		FontSize.mediumHalfPts.remove();
	}

	private int cr102Warnings() {
		int n = 0;
		for (ILoggingEvent event : events) {
			if (event.getLevel().equals(Level.WARN) && event.getFormattedMessage().contains("CR-102")) n++;
		}
		return n;
	}

	/** A length as a CSS parser hands it over (ImportXHTML's adaptor ignores the unit asked of getFloatValue) */
	private static CSSPrimitiveValue length(final float value, final short unit) {
		final String text = value + "/" + unit;
		return (CSSPrimitiveValue) Proxy.newProxyInstance(CSSPrimitiveValue.class.getClassLoader(), new Class<?>[] { CSSPrimitiveValue.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
						case "getCssText": return text;
						case "getCssValueType": return CSSValue.CSS_PRIMITIVE_VALUE;
						case "getPrimitiveType": return unit;
						case "getFloatValue": return value;
						case "toString": return text;
						default: throw new UnsupportedOperationException(method.getName());
					}
				});
	}

	private static Integer indent(CSSPrimitiveValue v) {
		Ind ind = (Ind) new Indent(v).getObject();
		return ind == null ? null : ind.getLeft().intValue();
	}

	private static Integer before(CSSPrimitiveValue v) {
		BigInteger b = (BigInteger) new SpaceBefore(v).getObject();
		return b == null ? null : b.intValue();
	}

	private static Integer after(CSSPrimitiveValue v) {
		BigInteger a = (BigInteger) new SpaceAfter(v).getObject();
		return a == null ? null : a.intValue();
	}

	private static Integer letterSpacing(CSSPrimitiveValue v) {
		CTSignedTwipsMeasure m = (CTSignedTwipsMeasure) new Spacing(v).getObject();
		return m == null ? null : m.getVal().intValue();
	}

	private static Integer tableIndent(CSSPrimitiveValue v) {
		TblWidth w = (TblWidth) new org.docx4j.model.properties.table.Indent(v).getObject();
		return w == null ? null : w.getW().intValue();
	}

	private static Integer cellMargin(CSSPrimitiveValue v) {
		TblWidth w = (TblWidth) new CellMarginLeft(v).getObject();
		return w == null ? null : w.getW().intValue();
	}

	private static Integer halfPoints(CSSPrimitiveValue v) {
		HpsMeasure sz = (HpsMeasure) new FontSize(v).getObject();
		return sz == null ? null : sz.getVal().intValue();
	}

	/** w:line and w:lineRule, as LineSpacing writes them into a paragraph */
	private static String line(CSSPrimitiveValue v) {
		PPr pPr = new PPr();
		new LineSpacing(v).set(pPr);
		if (pPr.getSpacing() == null) return null;
		STLineSpacingRule rule = pPr.getSpacing().getLineRule();
		return pPr.getSpacing().getLine() + " " + (rule == null ? null : rule.value());
	}

	private static void assertEveryLengthClass(String what, Integer twips, CSSPrimitiveValue v) {
		assertEquals(what + " margin-left", twips, indent(v));
		assertEquals(what + " margin-top", twips, before(v));
		assertEquals(what + " margin-bottom", twips, after(v));
		assertEquals(what + " letter-spacing", twips, letterSpacing(v));
		assertEquals(what + " table margin-left", twips, tableIndent(v));
		assertEquals(what + " padding-left", twips, cellMargin(v));
		assertEquals(what + " paragraph padding sum", twips == null ? 0 : twips, Indent.getTwip(v));
	}

	@Test
	public void everyAbsoluteUnitIsAnInchInEveryClass() {
		short[] units = { CSSPrimitiveValue.CSS_IN, CSSPrimitiveValue.CSS_CM, CSSPrimitiveValue.CSS_MM,
				CSSPrimitiveValue.CSS_PT, CSSPrimitiveValue.CSS_PC, CSSPrimitiveValue.CSS_PX };
		float[] inch = { 1f, 2.54f, 25.4f, 72f, 6f, 96f };
		for (int i = 0; i < units.length; i++) {
			CSSPrimitiveValue v = length(inch[i], units[i]);
			assertEveryLengthClass(inch[i] + " in unit " + units[i], 1440, v);
			assertEquals("line-height " + units[i], "1440 atLeast", line(v));
			assertEquals("font-size " + units[i], Integer.valueOf(144), halfPoints(v));
		}
		assertEquals("nothing unread", 0, cr102Warnings());
	}

	@Test
	public void absoluteUnitsAsWordsHtmlImportWritesThem() {
		// CR-102 phase 0: Word 16.0.20326.20440's saves of purpose-built .html
		assertEquals(Integer.valueOf(240), indent(length(1f, CSSPrimitiveValue.CSS_PC)));
		assertEquals(Integer.valueOf(567), indent(length(1f, CSSPrimitiveValue.CSS_CM)));
		assertEquals(Integer.valueOf(567), indent(length(10f, CSSPrimitiveValue.CSS_MM)));
		assertEquals(Integer.valueOf(360), indent(length(24f, CSSPrimitiveValue.CSS_PX)));
		assertEquals(Integer.valueOf(567), before(length(1f, CSSPrimitiveValue.CSS_CM)));
		assertEquals(Integer.valueOf(57), letterSpacing(length(1f, CSSPrimitiveValue.CSS_MM)));
		assertEquals(Integer.valueOf(57), letterSpacing(length(0.1f, CSSPrimitiveValue.CSS_CM)));
		assertEquals(Integer.valueOf(30), letterSpacing(length(2f, CSSPrimitiveValue.CSS_PX)));
		assertEquals("360 atLeast", line(length(18f, CSSPrimitiveValue.CSS_PT)));
		assertEquals("567 atLeast", line(length(10f, CSSPrimitiveValue.CSS_MM)));
		assertEquals("480 atLeast", line(length(2f, CSSPrimitiveValue.CSS_PC)));
		// font-size, to the nearest half-point
		assertEquals(Integer.valueOf(57), halfPoints(length(1f, CSSPrimitiveValue.CSS_CM)));
		assertEquals(Integer.valueOf(28), halfPoints(length(5f, CSSPrimitiveValue.CSS_MM)));
		assertEquals(Integer.valueOf(36), halfPoints(length(0.25f, CSSPrimitiveValue.CSS_IN)));
		assertEquals(Integer.valueOf(30), halfPoints(length(20f, CSSPrimitiveValue.CSS_PX)));
		assertEquals(Integer.valueOf(24), halfPoints(length(1f, CSSPrimitiveValue.CSS_PC)));
		assertEquals("11.25pt rounds up, as Word's 15px did", Integer.valueOf(23), halfPoints(length(11.25f, CSSPrimitiveValue.CSS_PT)));
		assertEquals("15px is rounded, no longer truncated", Integer.valueOf(23), halfPoints(length(15f, CSSPrimitiveValue.CSS_PX)));
	}

	@Test
	public void emIsTwelvePointsOutsideFontSizeWhateverTheDefault() {
		for (int medium : new int[] { 22, 24, 40 }) {
			FontSize.mediumHalfPts.set(BigInteger.valueOf(medium));
			assertEveryLengthClass("2em at " + medium, 480, length(2f, CSSPrimitiveValue.CSS_EMS));
			assertEveryLengthClass("2ex at " + medium, 240, length(2f, CSSPrimitiveValue.CSS_EXS));
			assertEquals("0.1em letter-spacing, as Word: 1.2pt", Integer.valueOf(24), letterSpacing(length(0.1f, CSSPrimitiveValue.CSS_EMS)));
			assertEquals("line-height 1.5em, as Word", "360 atLeast", line(length(1.5f, CSSPrimitiveValue.CSS_EMS)));
			assertEquals("line-height 1.5ex, as Word", "180 atLeast", line(length(1.5f, CSSPrimitiveValue.CSS_EXS)));
		}
	}

	@Test
	public void remIsTheDocumentsDefaultSizeEverywhere() {
		assertEquals("openhtmltopdf's code", REM, CssLength.CSS_REMS);
		assertEveryLengthClass("2rem at 11pt", 440, length(2f, REM));
		assertEquals("line-height 1.5rem: a height", "330 atLeast", line(length(1.5f, REM)));
		assertEquals("font-size 1.5rem", Integer.valueOf(33), halfPoints(length(1.5f, REM)));
		FontSize.mediumHalfPts.set(BigInteger.valueOf(24));
		assertEveryLengthClass("2rem at 12pt", 480, length(2f, REM));
		assertEquals("font-size 1.5rem at 12pt", Integer.valueOf(36), halfPoints(length(1.5f, REM)));
		FontSize.mediumHalfPts.remove();
		assertEquals("unset: 11pt, as FontSize has it", Integer.valueOf(440), indent(length(2f, REM)));
		assertEquals(0, cr102Warnings());
	}

	@Test
	public void fontSizeRelativeUnitsAreOfTheDefault() {
		assertEquals(Integer.valueOf(33), halfPoints(length(150f, CSSPrimitiveValue.CSS_PERCENTAGE)));
		assertEquals(Integer.valueOf(33), halfPoints(length(1.5f, CSSPrimitiveValue.CSS_EMS)));
		assertEquals(Integer.valueOf(22), halfPoints(length(2f, CSSPrimitiveValue.CSS_EXS)));
		FontSize.mediumHalfPts.set(BigInteger.valueOf(24));
		assertEquals(Integer.valueOf(36), halfPoints(length(150f, CSSPrimitiveValue.CSS_PERCENTAGE)));
	}

	@Test
	public void lineHeightIsAMultipleOnlyForAPercentageOrANumber() {
		assertEquals("360 auto", line(length(150f, CSSPrimitiveValue.CSS_PERCENTAGE)));
		assertEquals("360 auto", line(length(1.5f, CSSPrimitiveValue.CSS_NUMBER)));
		assertEquals("as Word: 0.25in is 18pt at least, not 1.5 lines", "360 atLeast", line(length(0.25f, CSSPrimitiveValue.CSS_IN)));
		LineSpacing ls = new LineSpacing(length(18f, CSSPrimitiveValue.CSS_PT));
		assertEquals(STLineSpacingRule.AT_LEAST, ls.getLineRule());
		assertEquals("line-height: 18pt;", ls.getCssProperty());
		assertEquals("line-height: 150%;", new LineSpacing(length(150f, CSSPrimitiveValue.CSS_PERCENTAGE)).getCssProperty());
		assertNull("the WordprocessingML constructor leaves the rule alone", new LineSpacing(BigInteger.valueOf(276)).getLineRule());
	}

	@Test
	public void anUnreadUnitWritesNothing() {
		CSSPrimitiveValue percent = length(10f, CSSPrimitiveValue.CSS_PERCENTAGE);
		PPr pPr = new PPr();
		new Indent(percent).set(pPr);
		new SpaceBefore(percent).set(pPr);
		new SpaceAfter(percent).set(pPr);
		assertNull("no w:ind, so the style's holds", pPr.getInd());
		assertNull("no w:spacing", pPr.getSpacing());
		assertEquals(3, cr102Warnings());

		RPr rPr = new RPr();
		new Spacing(percent).set(rPr);
		assertNull(rPr.getSpacing());
		TblPr tblPr = new TblPr();
		new org.docx4j.model.properties.table.Indent(percent).set(tblPr);
		assertNull(tblPr.getTblInd());
		TcPr tcPr = new TcPr();
		new CellMarginLeft(length(1f, (short) 30)).set(tcPr);
		assertNull("no w:tcMar", tcPr.getTcMar());
		new CellMarginLeft(length(1f, (short) 30)).set(tblPr);
		assertNull("no w:tblCellMar", tblPr.getTblCellMar());

		CSSPrimitiveValue number = length(5f, CSSPrimitiveValue.CSS_NUMBER);
		assertNull("a unitless margin other than 0", indent(number));
		assertEquals("ImportXHTML's padding sum adds nothing", 0, Indent.getTwip(number));
		assertNull(line(length(1f, (short) 30)));
		assertNull(halfPoints(length(1f, (short) 30)));
	}

	@Test
	public void zeroIsZeroInEveryUnitAndWithout() {
		assertEquals(Integer.valueOf(0), indent(length(0f, CSSPrimitiveValue.CSS_NUMBER)));
		assertEquals(Integer.valueOf(0), before(length(0f, CSSPrimitiveValue.CSS_PERCENTAGE)));
		assertEquals(Integer.valueOf(0), after(length(0f, CSSPrimitiveValue.CSS_EMS)));
		assertNull("letter-spacing 0 writes nothing, as before", letterSpacing(length(0f, CSSPrimitiveValue.CSS_PT)));
		assertEquals(0, cr102Warnings());
	}

	@Test
	public void cellMarginKeepsItsPercentage() {
		assertEquals(Integer.valueOf(120), cellMargin(length(50f, CSSPrimitiveValue.CSS_PERCENTAGE)));
	}

	@Test
	public void conversionsAreExact() {
		assertEquals("100mm: 5669, not 5674", 5669, UnitsOfMeasurement.mmToTwip(100f));
		assertEquals(567, UnitsOfMeasurement.cmToTwip(1f));
		assertEquals(1440, UnitsOfMeasurement.cmToTwip(2.54f));
		assertEquals("ImportXHTML's default row height doesn't move", BigInteger.valueOf(284),
				((CTHeight) new TrHeight().getObject()).getVal());
	}
}
