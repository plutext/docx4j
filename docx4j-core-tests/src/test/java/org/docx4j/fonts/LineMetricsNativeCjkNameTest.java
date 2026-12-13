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
package org.docx4j.fonts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * A CJK font a document names natively takes the Word line metrics the table has under its English name: a
 * Japanese document's docDefaults say {@code w:eastAsia="ＭＳ 明朝"}, which is MS Mincho (Word's
 * re-save writes it so).  Unresolved, the line was the substitute face's own - on corpus ndb 2cf5d3545b's original an
 * 11pt line 20.1pt high where MS Mincho's is 14.1, which the section's 19.9pt line grid then made two grid lines
 * (gate x748: the original down where its re-save was not).
 *
 * @since 17.3.9
 */
public class LineMetricsNativeCjkNameTest {

	@Test
	public void nativeNameResolvesToTheTablesFamily() throws Exception {
		RunFontSelector selector = FontsTestSupport.xslFoSelector(WordprocessingMLPackage.createPackage());
		assertTrue(WordLineMetrics.hasTableEntry("MS Mincho"));
		assertEquals("MS Mincho", selector.lineMetricsFamily("ＭＳ 明朝"));
		assertEquals("MS Gothic", selector.lineMetricsFamily("ＭＳ ゴシック"));
		// a name the table has, and one nothing knows, stay as they are
		assertEquals("MS Mincho", selector.lineMetricsFamily("MS Mincho"));
		assertEquals("No Such Font", selector.lineMetricsFamily("No Such Font"));
	}
}
