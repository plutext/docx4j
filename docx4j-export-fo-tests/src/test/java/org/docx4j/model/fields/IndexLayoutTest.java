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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.docx4j.TextUtils;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.utils.BoundedRun;
import org.docx4j.wml.CTFootnotes;
import org.docx4j.wml.Document;
import org.junit.Test;

/**
 * FieldUpdater lays the document out (docx4j-export-fo, here on the classpath) for an INDEX field's page numbers
 * only where the body has an INDEX field to regenerate.
 */
public class IndexLayoutTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static WordprocessingMLPackage pkg(String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		return pkg;
	}

	private static final String XE_APPLE = "<w:p><w:r><w:t>Apple</w:t></w:r>"
			+ "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>"
			+ "<w:r><w:instrText xml:space=\"preserve\"> XE \"Apple\" </w:instrText></w:r>"
			+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>";

	private static final String INDEX = "<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>"
			+ "<w:r><w:instrText xml:space=\"preserve\"> INDEX </w:instrText></w:r>"
			+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>"
			+ "<w:r><w:t>stale</w:t></w:r>"
			+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>";

	/**
	 * A footnote whose text holds a reference to itself: no layout is asked for (there is no INDEX), so whatever the
	 * FO conversion makes of the note, the update finishes.
	 */
	@Test
	public void aDocumentWithNoIndexIsNotLaidOut() throws Exception {
		WordprocessingMLPackage pkg = pkg("<w:p><w:r><w:t>body</w:t></w:r>"
				+ "<w:r><w:footnoteReference w:id=\"1\"/></w:r></w:p>");
		FootnotesPart fp = new FootnotesPart();
		fp.setJaxbElement((CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes " + W + ">"
				+ "<w:footnote w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r></w:p></w:footnote>"
				+ "<w:footnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>"
				+ "<w:footnote w:id=\"1\"><w:p><w:r><w:footnoteRef/></w:r><w:r><w:t xml:space=\"preserve\"> see </w:t></w:r>"
				+ "<w:r><w:footnoteReference w:id=\"1\"/></w:r></w:p></w:footnote>"
				+ "</w:footnotes>")));
		pkg.getMainDocumentPart().addTargetPart(fp);

		BoundedRun.completes("FieldUpdater.update", () -> {
			new FieldUpdater(pkg).update(true);
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
	}

	/** As IndexGenerator.update() finds them: in a paragraph of the body itself, not in a table. */
	@Test
	public void anIndexFieldIsFoundWhereUpdateLooks() throws Exception {
		assertFalse(org.docx4j.model.fields.index.IndexGenerator.hasIndexField(pkg(XE_APPLE)));
		assertFalse(org.docx4j.model.fields.index.IndexGenerator.hasIndexField(pkg(XE_APPLE
				+ "<w:tbl><w:tr><w:tc>" + INDEX + "</w:tc></w:tr></w:tbl><w:p/>")));
		assertTrue(org.docx4j.model.fields.index.IndexGenerator.hasIndexField(pkg("<w:p/>" + INDEX)));
	}

	@Test
	public void anIndexIsStillRegeneratedFromTheLayout() throws Exception {
		WordprocessingMLPackage pkg = pkg(XE_APPLE + INDEX);
		assertTrue(org.docx4j.model.fields.index.IndexGenerator.hasIndexField(pkg));

		new FieldUpdater(pkg).update(false);

		String text = TextUtils.getText(pkg.getMainDocumentPart().getJaxbElement().getBody());
		assertFalse(text, text.contains("stale"));
		assertTrue(text, text.contains("Apple, 1"));
	}
}
