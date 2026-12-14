/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 *
 *  docx4j is licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.docx4j.fonts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * A font a docx names in its own language is the font: discovery registers a face under its English
 * name, so the native name has to be turned into it before the lookup.
 */
public class CJKToEnglishTest {

	@Test
	public void microsoftYaHeiByItsChineseName() {
		// bench convert_1000 67f497f378: a header and footer whose w:rFonts are all "微软雅黑", no
		// fontTable entry. Word for Mac draws Microsoft YaHei (its own DFonts folder has it); docx4j, which
		// had found the face there too, drew Cambria and Arial Unicode MS.
		assertEquals("Microsoft YaHei", CJKToEnglish.toEnglish("微软雅黑"));
	}

	@Test
	public void theNamesAlreadyKnown() {
		assertEquals("MS Mincho", CJKToEnglish.toEnglish("ＭＳ 明朝"));
		assertEquals("SimSun", CJKToEnglish.toEnglish("宋体"));
		assertNull(CJKToEnglish.toEnglish("Microsoft YaHei"));
	}
}
