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
package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.fonts.RunFontSelector;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.After;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * The face of East Asian and right-to-left text where a package states no run defaults (no styles part, so Word's:
 * minorHAnsi, minorEastAsia, minorBidi), with no theme part and with the 2023 Office theme, under each
 * {@code w:themeFontLang}.
 *
 * <p>The probes are core-ts's Word check 85 (its {@code test/word-defaults/build.mjs}, built here from the same
 * parts: eight paragraphs, one per script, and a settings part), and the faces are Word's (16.0.20326.20440,
 * Windows, 14 December 2026, read from the fonts of its PDFs): <b>the same themeless as themed</b>, script by script -
 * Yu Mincho under ja-JP, DengXian under zh-CN, Malgun Gothic under ko-KR, PMingLiU under zh-TW; Arial for Arabic and
 * Hebrew under ar-SA or he-IL, Times New Roman with no bidi language; and with no East Asian language Word used its
 * installation's, Japanese there.  Until 17.3.9 docx4j answered a themeless package's Latin slots only.</p>
 *
 * <p>Both FO pathways; the document font is read from each run's {@code docx4j:font}.</p>
 */
public class ThemelessScriptFontsTest {

	private static final String XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";
	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	private static final String R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
	private static final String PKG_R = "http://schemas.openxmlformats.org/package/2006/relationships";

	/** One paragraph per script: text, right to left. */
	private static final Object[][] SCRIPTS = {
		{ "Latin text in the minor font.", false },
		{ "日本語の文章です。ひらがなとカタカナ。", false },
		{ "这是简体中文的句子。", false },
		{ "這是繁體中文的句子。", false },
		{ "한국어 문장입니다.", false },
		{ "هذه جملة باللغة العربية.", true },
		{ "זהו משפט בעברית.", true },
	};
	private static final int LATIN = 0, JAPANESE = 1, SIMPLIFIED = 2, TRADITIONAL = 3, KOREAN = 4, ARABIC = 5, HEBREW = 6;

	// Word's faces: the 2023 Office theme's minor font scheme's, by their English names (CJKToEnglish)
	private static final String APTOS = "Aptos";
	private static final String YU_MINCHO = "Yu Mincho";
	private static final String DENGXIAN = "DengXian";
	private static final String MALGUN_GOTHIC = "Malgun Gothic";
	private static final String PMINGLIU = "PMingLiU";
	private static final String ARIAL = "Arial";
	private static final String TIMES_NEW_ROMAN = "Times New Roman";

	/** The probes' w:themeFontLang (85a/f none, 85b/g, 85c/h, 85d/i, 85e/j), and Word's East Asian and bidi faces. */
	private static final String[][] LANGS = {
		{ null, YU_MINCHO, TIMES_NEW_ROMAN },
		{ "w:val=\"en-US\" w:eastAsia=\"ja-JP\" w:bidi=\"ar-SA\"", YU_MINCHO, ARIAL },
		{ "w:val=\"en-US\" w:eastAsia=\"zh-CN\" w:bidi=\"he-IL\"", DENGXIAN, ARIAL },
		{ "w:val=\"en-US\" w:eastAsia=\"ko-KR\"", MALGUN_GOTHIC, TIMES_NEW_ROMAN },
		{ "w:val=\"en-US\" w:eastAsia=\"zh-TW\"", PMINGLIU, TIMES_NEW_ROMAN },
	};

	@After
	public void restore() {
		Docx4jProperties.getProperties().remove(RunFontSelector.DEFAULT_EAST_ASIA_LANGUAGE);
	}

	private static byte[] probe(boolean theme, String lang) throws Exception {
		StringBuilder body = new StringBuilder();
		for (Object[] s : SCRIPTS) {
			body.append(Boolean.TRUE.equals(s[1])
					? "<w:p><w:pPr><w:bidi/></w:pPr><w:r><w:rPr><w:rtl/></w:rPr><w:t xml:space=\"preserve\">" + s[0] + "</w:t></w:r></w:p>"
					: "<w:p><w:r><w:t xml:space=\"preserve\">" + s[0] + "</w:t></w:r></w:p>");
		}
		String document = XML + "<w:document xmlns:w=\"" + W + "\" xmlns:r=\"" + R + "\"><w:body>" + body
				+ "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\""
				+ " w:left=\"1440\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr></w:body></w:document>";
		String settings = XML + "<w:settings xmlns:w=\"" + W + "\"><w:compat><w:compatSetting w:name=\"compatibilityMode\""
				+ " w:uri=\"http://schemas.microsoft.com/office/word\" w:val=\"15\"/></w:compat>"
				+ (lang == null ? "" : "<w:themeFontLang " + lang + "/>") + "</w:settings>";
		String types = XML + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
				+ "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
				+ "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
				+ "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
				+ "<Override PartName=\"/word/settings.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml\"/>"
				+ (theme ? "<Override PartName=\"/word/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>" : "")
				+ "</Types>";
		String rels = XML + "<Relationships xmlns=\"" + PKG_R + "\"><Relationship Id=\"rId1\" Type=\"" + R
				+ "/officeDocument\" Target=\"word/document.xml\"/></Relationships>";
		String docRels = XML + "<Relationships xmlns=\"" + PKG_R + "\"><Relationship Id=\"rId1\" Type=\"" + R
				+ "/settings\" Target=\"settings.xml\"/>"
				+ (theme ? "<Relationship Id=\"rId2\" Type=\"" + R + "/theme\" Target=\"theme/theme1.xml\"/>" : "")
				+ "</Relationships>";
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(baos)) {
			put(zip, "[Content_Types].xml", types.getBytes(StandardCharsets.UTF_8));
			put(zip, "_rels/.rels", rels.getBytes(StandardCharsets.UTF_8));
			put(zip, "word/_rels/document.xml.rels", docRels.getBytes(StandardCharsets.UTF_8));
			put(zip, "word/document.xml", document.getBytes(StandardCharsets.UTF_8));
			put(zip, "word/settings.xml", settings.getBytes(StandardCharsets.UTF_8));
			if (theme) {
				try (InputStream is = ThemelessScriptFontsTest.class.getClassLoader().getResourceAsStream(
						Docx4jProperties.DefaultTheme.THEME_2023.resource())) {
					assertNotNull("the bundled 2023 theme", is);
					put(zip, "word/theme/theme1.xml", is.readAllBytes());
				}
			}
		}
		return baos.toByteArray();
	}

	private static void put(ZipOutputStream zip, String name, byte[] bytes) throws Exception {
		zip.putNextEntry(new ZipEntry(name));
		zip.write(bytes);
		zip.closeEntry();
	}

	/** The document font of each paragraph's text: the docx4j:font of the inline holding it. */
	private static String[] faces(byte[] docx, int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		org.w3c.dom.Document fo = XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
		String[] faces = new String[SCRIPTS.length];
		NodeList inlines = fo.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "inline");
		for (int i = 0; i < inlines.getLength(); i++) {
			Element inline = (Element) inlines.item(i);
			String font = inline.getAttributeNS("http://docx4j.org/fop/word-layout", "font");
			if (font.isEmpty()) continue;
			String text = inline.getTextContent();
			for (int s = 0; s < SCRIPTS.length; s++) {
				// the first inline of the paragraph: its opening characters
				if (faces[s] == null && text.length() > 0 && ((String) SCRIPTS[s][0]).startsWith(text.substring(0, Math.min(2, text.length())))) {
					faces[s] = font;
				}
			}
		}
		return faces;
	}

	private void check(int flags) throws Exception {
		String pathway = flags == Docx4J.FLAG_NONE ? "visitor" : "xslt";
		for (boolean theme : new boolean[] { false, true }) {
			for (String[] lang : LANGS) {
				String what = pathway + (theme ? ", theme part, " : ", no theme part, ") + lang[0];
				String[] faces = faces(probe(theme, lang[0]), flags);
				assertEquals(what + ": Latin", APTOS, faces[LATIN]);
				// the script the language names; Word draws the others with that face too, or one linked to it
				int own = lang[1] == DENGXIAN ? SIMPLIFIED : lang[1] == MALGUN_GOTHIC ? KOREAN
						: lang[1] == PMINGLIU ? TRADITIONAL : JAPANESE;
				assertEquals(what + ": East Asian", lang[1], faces[own]);
				assertEquals(what + ": Arabic", lang[2], faces[ARABIC]);
				assertEquals(what + ": Hebrew", lang[2], faces[HEBREW]);
			}
		}
	}

	@Test
	public void visitor() throws Exception {
		check(Docx4J.FLAG_NONE);
	}

	@Test
	public void xslt() throws Exception {
		check(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** docx4j.fonts.defaultEastAsiaLanguage names the installation's East Asian language; empty leaves the theme's
	 *  own a:ea to answer (nothing, in the Office themes), as before 17.3.9. */
	@Test
	public void defaultEastAsiaLanguage() throws Exception {
		Docx4jProperties.setProperty(RunFontSelector.DEFAULT_EAST_ASIA_LANGUAGE, "ko-KR");
		assertEquals(MALGUN_GOTHIC, faces(probe(false, null), Docx4J.FLAG_NONE)[KOREAN]);
		assertEquals(MALGUN_GOTHIC, faces(probe(true, null), Docx4J.FLAG_NONE)[KOREAN]);
		// a language the document states stands
		assertEquals(PMINGLIU, faces(probe(false, LANGS[4][0]), Docx4J.FLAG_NONE)[TRADITIONAL]);
	}
}
