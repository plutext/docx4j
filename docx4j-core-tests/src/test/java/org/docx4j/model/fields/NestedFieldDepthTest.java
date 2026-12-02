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

import static org.junit.Assert.assertEquals;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.BoundedRun;
import org.docx4j.wml.Document;
import org.junit.Test;

/**
 * Fields nested in a field's instruction are evaluated inside out, to a depth of
 * {@link FieldEvaluators#MAX_NESTED_FIELDS}; nested deeper, the field keeps its cached result.
 */
public class NestedFieldDepthTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static final String BEGIN = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>";
	private static final String END = "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";

	/**
	 * One paragraph: a QUOTE field with a cached result "old", whose instruction holds a QUOTE field, and so on, n
	 * fields in all, the innermost QUOTE "x".
	 */
	private static WordprocessingMLPackage nested(int n) throws Exception {
		StringBuilder p = new StringBuilder("<w:p>");
		p.append(BEGIN).append("<w:r><w:instrText xml:space=\"preserve\"> QUOTE </w:instrText></w:r>");
		for (int i = 1; i < n; i++) {
			p.append(BEGIN).append("<w:r><w:instrText xml:space=\"preserve\"> QUOTE </w:instrText></w:r>");
		}
		p.append("<w:r><w:instrText xml:space=\"preserve\"> \"x\" </w:instrText></w:r>");
		for (int i = 1; i < n; i++) p.append(END);
		p.append("<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>old</w:t></w:r>").append(END);
		p.append("</w:p>");
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + p + "</w:body></w:document>"));
		return pkg;
	}

	/** The paragraph's w:t text: the outer field's result (the instructions are w:instrText) */
	private static String result(WordprocessingMLPackage pkg) {
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("<w:t(?: [^>]*)?>([^<]*)</w:t>")
				.matcher(XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false));
		StringBuilder sb = new StringBuilder();
		while (m.find()) sb.append(m.group(1));
		return sb.toString().trim();
	}

	@Test
	public void nestedFieldsAreEvaluated() throws Exception {
		WordprocessingMLPackage pkg = nested(3);
		new FieldUpdater(pkg).update(false);
		assertEquals("x", result(pkg));
	}

	@Test
	public void atTheLimitTheyAreEvaluated() throws Exception {
		WordprocessingMLPackage pkg = nested(FieldEvaluators.MAX_NESTED_FIELDS + 1);
		new FieldUpdater(pkg).update(false);
		assertEquals("x", result(pkg));
	}

	@Test
	public void deeperTheFieldKeepsItsResult() throws Exception {
		WordprocessingMLPackage pkg = nested(FieldEvaluators.MAX_NESTED_FIELDS + 2);
		new FieldUpdater(pkg).update(false);
		assertEquals("old", result(pkg));
	}

	@Test
	public void twentyThousandNestedFieldsAreUpdated() throws Exception {
		WordprocessingMLPackage pkg = nested(20_000);
		BoundedRun.completes("FieldUpdater.update", () -> {
			new FieldUpdater(pkg).update(false);
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertEquals("old", result(pkg));
	}
}
