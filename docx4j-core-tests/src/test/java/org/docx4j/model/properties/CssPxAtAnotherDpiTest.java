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
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4jProperties;
import org.docx4j.UnitsOfMeasurement;
import org.junit.BeforeClass;
import org.junit.Test;
import org.slf4j.LoggerFactory;
import org.w3c.dom.css.CSSPrimitiveValue;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;

/**
 * A CSS px is 1/96in whatever {@code docx4j.DPI} is, which until 17.3.10 it followed; a picture's own pixels do still.
 * The setting is read once, when {@link UnitsOfMeasurement} is loaded, so this needs a JVM of its own, which each test
 * class here has.
 */
public class CssPxAtAnotherDpiTest {

	@BeforeClass
	public static void at72() {
		Docx4jProperties.setProperty("docx4j.DPI", "72");
		assertEquals("this class has a JVM of its own", 72, UnitsOfMeasurement.DPI);
	}

	private static boolean convertedBefore;

	@Test
	public void aCssPx() {
		assertEquals(240d, CssLength.absoluteTwips(16f, CSSPrimitiveValue.CSS_PX), 0d);
		assertEquals(15d, CssLength.pxToTwips(1), 0d);
		convertedBefore = true;
	}

	@Test
	public void oneWarning() {
		List<ILoggingEvent> warnings = new ArrayList<ILoggingEvent>();
		Logger logger = (Logger) LoggerFactory.getLogger(CssLength.class);
		AppenderBase<ILoggingEvent> appender = new AppenderBase<ILoggingEvent>() {
			@Override protected void append(ILoggingEvent e) {
				if (e.getLevel() == Level.WARN && e.getFormattedMessage().contains("docx4j.DPI is 72")) warnings.add(e);
			}
		};
		appender.start();
		logger.addAppender(appender);
		try {
			CssLength.pxToTwips(1); // the first, unless another test here has been before it
			CssLength.pxToTwips(2);
			CssLength.pxToTwips(3);
		} finally {
			logger.detachAppender(appender);
		}
		assertTrue("" + warnings.size(), warnings.size() <= 1);
		assertEquals("the first test to convert one saw it", 1, warnings.size() + (convertedBefore ? 1 : 0));
	}

	@Test
	public void aPicturesOwnPixels() {
		assertEquals(20, UnitsOfMeasurement.pxToTwip(1));
		assertEquals(20d, UnitsOfMeasurement.pxToTwipDouble(1), 0d);
	}
}
