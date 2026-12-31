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
package org.docx4j.model.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.P;
import org.docx4j.wml.Tbl;
import org.junit.Test;

/**
 * An inserted last paragraph rejected (CR-043 section 19; Word round core-ts-last-mark, 31 December 2026): Word takes it
 * away in the body and in a text box; a table cell and a content control keep one empty paragraph.
 */
public class RejectedLastParagraphTest {

	private static int id = 10;

	private static String attributes() {
		return " w:id=\"" + (id++) + "\" w:author=\"A\" w:date=\"2025-01-01T00:00:00Z\"";
	}

	private static String run(String s) {
		return "<w:r><w:t>" + s + "</w:t></w:r>";
	}

	private static String plain(String s) {
		return "<w:p><w:pPr><w:ind w:left=\"720\"/></w:pPr>" + run(s) + "</w:p>";
	}

	/** A centred paragraph whose mark is inserted. */
	private static String marked(String content) {
		return "<w:p><w:pPr><w:jc w:val=\"center\"/><w:rPr><w:ins" + attributes() + "/></w:rPr></w:pPr>" + content + "</w:p>";
	}

	private static String whole(String s) {
		return marked("<w:ins" + attributes() + ">" + run(s) + "</w:ins>");
	}

	private static final String TABLE = "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid><w:tr><w:tc>" + "<w:p>" + run("cell") + "</w:p>" + "</w:tc></w:tr></w:tbl>";

	private static WordprocessingMLPackage rejected(String body) throws Exception {
		WordprocessingMLPackage pkg = MiniDocx.body(body).load();
		String view = PlainText.of(Texts.of(pkg, TextOptions.of(TextView.ORIGINAL)));
		TrackedChanges.rejectAll(pkg);
		assertEquals("the original view", PlainText.of(Texts.of(pkg, new TextOptions())), view);
		return pkg;
	}

	private static List<Object> content(WordprocessingMLPackage pkg) {
		return pkg.getMainDocumentPart().getContent();
	}

	private static void one(String body) throws Exception {
		List<Object> content = content(rejected(body));
		assertEquals(1, content.size());
		assertEquals("one", org.docx4j.TextUtils.getText(content.get(0)));
		assertEquals(720, ((P) content.get(0)).getPPr().getInd().getLeft().intValue());
	}

	@Test public void anInsertedLastParagraphGoes() throws Exception {
		one(plain("one") + whole("two"));
		one(plain("one") + marked(""));
		one(plain("one") + whole("two") + whole("three"));
		one(plain("one") + whole("two") + marked(""));
	}

	@Test public void afterATableTheTableIsLast() throws Exception {
		List<Object> content = content(rejected(TABLE + whole("two")));
		assertEquals(1, content.size());
		assertEquals(Tbl.class, XmlUtils.unwrap(content.get(0)).getClass());
	}

	/** Only the mark inserted: the text stays, with no paragraph properties. */
	@Test public void textLeftHasABareMark() throws Exception {
		List<Object> content = content(rejected(plain("one") + marked(run("two"))));
		assertEquals(2, content.size());
		assertEquals("two", org.docx4j.TextUtils.getText(content.get(1)));
		assertNull(((P) content.get(1)).getPPr());
		content = content(rejected(plain("one") + marked(run("two")) + whole("three")));
		assertEquals(2, content.size());
		assertEquals("two", org.docx4j.TextUtils.getText(content.get(1)));
		assertNull(((P) content.get(1)).getPPr());
	}

	@Test public void theSameInATextBox() throws Exception {
		String box = "<w:p><w:r><w:pict><v:shape id=\"b\" type=\"#_x0000_t202\" style=\"width:100pt;height:50pt\"><v:textbox><w:txbxContent>%s</w:txbxContent>"
				+ "</v:textbox></v:shape></w:pict></w:r></w:p>" + plain("end");
		String xml = XmlUtils.marshaltoString(rejected(String.format(box, plain("one") + whole("two"))).getMainDocumentPart().getJaxbElement(), true, false);
		assertEquals(xml, 4, xml.split("<w:p[ >]").length);
		xml = XmlUtils.marshaltoString(rejected(String.format(box, plain("one") + marked(run("two")))).getMainDocumentPart().getJaxbElement(), true, false);
		assertEquals(xml, 1, xml.split("<w:jc ").length);
	}

	@Test public void aCellAndAControlKeepAParagraph() throws Exception {
		String xml = XmlUtils.marshaltoString(rejected(TABLE.replace("</w:tc>", whole("two") + "</w:tc>") + plain("end")).getMainDocumentPart().getJaxbElement(), true, false);
		assertEquals(xml, 4, xml.split("<w:p[ >]").length);
		xml = XmlUtils.marshaltoString(rejected("<w:sdt><w:sdtContent>" + plain("one") + whole("two") + "</w:sdtContent></w:sdt>" + plain("end"))
				.getMainDocumentPart().getJaxbElement(), true, false);
		assertEquals(xml, 4, xml.split("<w:p[ >/]").length);
	}

	/** Nothing else would be left in the body: it keeps one paragraph. */
	@Test public void aBodyInsertedWholeKeepsAParagraph() throws Exception {
		assertEquals(1, content(rejected(whole("one") + whole("two"))).size());
		String table = TABLE.replace("<w:tr>", "<w:tr><w:trPr><w:ins" + attributes() + "/></w:trPr>");
		assertEquals(1, content(rejected(table + whole("two"))).size());
	}

	/** A bookmark round the paragraph's text goes with it, one that began before it keeps its end. */
	@Test public void aBookmarkKeepsItsEnd() throws Exception {
		WordprocessingMLPackage pkg = rejected("<w:p><w:bookmarkStart w:id=\"900\" w:name=\"b\"/>" + run("one") + "</w:p>"
				+ marked("<w:ins" + attributes() + ">" + run("two") + "</w:ins><w:bookmarkEnd w:id=\"900\"/>"));
		String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
		assertEquals(1, content(pkg).size());
		assertEquals(xml, 2, xml.split("<w:bookmarkStart ").length);
		assertEquals(xml, 2, xml.split("<w:bookmarkEnd ").length);
	}
}
