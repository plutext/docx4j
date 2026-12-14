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

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.Text;
import org.junit.Test;
import org.w3c.dom.DocumentFragment;

/**
 * The digits of a run with neither {@code w:rtl} nor {@code w:cs}, in a right-to-left paragraph of a document
 * whose {@code w:themeFontLang} names an Arabic-script language.
 *
 * <p>Under the Windows target they follow Windows' digit substitution, which docx4j models with the property
 * {@code docx4j.MicrosoftWindows.Region.Format.Numbers.NativeDigits} ({@code National}, here and where unset:
 * Arabic-Indic digits).  Word for Mac has no such setting and draws them as typed: bench convert_1000 b8eddffd09
 * (Word for Mac 16.115), whose "2018" and "0,1%" are European digits in Word's PDF and were Arabic-Indic in
 * docx4j's on all three pages.  So under the Mac target they stay as typed.</p>
 *
 * @since 17.3.9
 */
public class ArabicDigitsInLtrRunsTest {

	/** As Word for Mac draws the run: as typed. */
	private static final String TYPED = "2018 0,1%";
	/** As docx4j drew it, and draws it under the Windows target with NativeDigits=National. */
	private static final String ARABIC_INDIC = "٢٠١٨ ٠,١%";

	private static WordprocessingMLPackage pkg(String themeFontLang) throws Exception {
		String bidi = "<w:pPr><w:bidi/></w:pPr>";
		String ltrRun = FontsTestSupport.p("<w:lang w:bidi=\"ar-MA\"/>", TYPED).replace("<w:p>", "<w:p>" + bidi);
		String rtlRun = FontsTestSupport.p("<w:rtl/><w:lang w:bidi=\"ar-MA\"/>", TYPED).replace("<w:p>", "<w:p>" + bidi);
		String noBidi = FontsTestSupport.p("<w:lang w:bidi=\"ar-MA\"/>", TYPED);
		return FontsTestSupport.packageWith(
				FontsTestSupport.styles("<w:rFonts w:ascii=\"FontA\" w:hAnsi=\"FontA\" w:cs=\"FontA\"/>", null),
				FontsTestSupport.settings(themeFontLang), null,
				ltrRun + rtlRun + noBidi,
				"FontA", FontsTestSupport.SANS);
	}

	private static String text(WordprocessingMLPackage pkg, int i, String target) throws Exception {
		RunFontSelector rfs = FontsTestSupport.xslFoSelector(pkg);
		rfs.setTarget(target);
		P p = (P) pkg.getMainDocumentPart().getContent().get(i);
		R r = (R) p.getContent().get(0);
		Text t = (Text) XmlUtils.unwrap(r.getContent().get(0));
		Object o = rfs.fontSelector(p.getPPr(), r.getRPr(), t);
		return ((DocumentFragment) o).getTextContent();
	}

	@Test
	public void macTargetKeepsAnLtrRunsDigitsAsTyped() throws Exception {
		WordprocessingMLPackage pkg = pkg("w:val=\"fr-FR\" w:bidi=\"ar-SA\"");
		assertEquals("a run with no w:rtl or w:cs in a w:bidi paragraph", TYPED, text(pkg, 0, "mac"));
		assertEquals("a w:rtl run (Word's Numeral option, Arabic)", TYPED, text(pkg, 1, "mac"));
		assertEquals("a paragraph which is not w:bidi", TYPED, text(pkg, 2, "mac"));
	}

	@Test
	public void windowsTargetIsUnchanged() throws Exception {
		WordprocessingMLPackage pkg = pkg("w:val=\"fr-FR\" w:bidi=\"ar-SA\"");
		assertEquals("Windows' native digits, National", ARABIC_INDIC, text(pkg, 0, "windows"));
		assertEquals(TYPED, text(pkg, 1, "windows"));
		assertEquals(TYPED, text(pkg, 2, "windows"));
		// and no Arabic-script language, no substitution
		assertEquals(TYPED, text(pkg("w:val=\"fr-FR\""), 0, "windows"));
	}
}
