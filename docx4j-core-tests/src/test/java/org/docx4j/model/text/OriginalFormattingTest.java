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

import org.docx4j.XmlUtils;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/** Formatting changed with tracking on: each view's text is the resolved document's (WD REQ-406), with REQ-712's marks. */
public class OriginalFormattingTest {

	private static final String CHANGE = " w:id='1' w:author='A' w:date='2026-12-29T00:00:00Z'>";

	private static String run(String now, String before, String text) {
		return "<w:r><w:rPr>" + now + "<w:rPrChange" + CHANGE + "<w:rPr>" + before + "</w:rPr></w:rPrChange></w:rPr><w:t>" + text + "</w:t></w:r>"
				+ "<w:r><w:t>;</w:t></w:r>";
	}

	private static WordprocessingMLPackage document() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		String[] paragraphs = {
				run("<w:strike/>", "", "a") + run("", "<w:strike/>", "b") + run("<w:caps/>", "", "c") + run("", "<w:caps/>", "d")
						+ run("<w:vanish/>", "", "e") + run("", "<w:vanish/>", "f"),
				// a paragraph hidden, its mark too, with tracking on
				"<w:pPr><w:rPr><w:vanish/><w:rPrChange" + CHANGE + "<w:rPr/></w:rPrChange></w:rPr></w:pPr>"
						+ "<w:r><w:rPr><w:vanish/><w:rPrChange" + CHANGE + "<w:rPr/></w:rPrChange></w:rPr><w:t>g</w:t></w:r>",
				"<w:r><w:t>end</w:t></w:r>" };
		for (String p : paragraphs) {
			pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(
					"<w:p xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'>" + p + "</w:p>"));
		}
		return pkg;
	}

	@Test
	public void eachViewReadsItsOwnFormatting() throws Exception {
		WordprocessingMLPackage pkg = document();
		String before = pkg.getMainDocumentPart().getXML();
		assertEquals("a;~~b~~;c;D;e;;\ng\nend\n", Texts.plainText(pkg, TextOptions.of(TextView.ORIGINAL)));
		assertEquals("~~a~~;b;C;d;;f;\nend\n", Texts.plainText(pkg, TextOptions.of(TextView.ACCEPTED)));
		assertEquals("reading changes nothing", before, pkg.getMainDocumentPart().getXML());

		TrackedChanges.rejectAll(pkg);
		assertEquals("a;~~b~~;c;D;e;;\ng\nend\n", PlainText.of(Texts.ofResolved(pkg, TextOptions.of(TextView.ORIGINAL))));
		WordprocessingMLPackage accepted = document();
		TrackedChanges.acceptAll(accepted);
		assertEquals("~~a~~;b;C;d;;f;\nend\n", PlainText.of(Texts.ofResolved(accepted, TextOptions.of(TextView.ACCEPTED))));
	}

	/** A paragraph joined to the next, its mark deleted, is in the next one's style, so its own style's strike is gone. */
	@Test
	public void joinedTextIsInTheStyleItJoins() throws Exception {
		for (boolean resolve : new boolean[] { false, true }) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			String ns = " xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'";
			pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add((org.docx4j.wml.Style) XmlUtils.unmarshalString(
					"<w:style" + ns + " w:type='paragraph' w:customStyle='1' w:styleId='Struck'><w:name w:val='Struck'/><w:rPr><w:strike/></w:rPr></w:style>"));
			for (String p : new String[] { "<w:pPr><w:pStyle w:val='Struck'/><w:rPr><w:del" + CHANGE.replace(">", "/>") + "</w:rPr></w:pPr><w:r><w:t>one</w:t></w:r>",
					"<w:r><w:t>two</w:t></w:r>" }) {
				pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString("<w:p" + ns + ">" + p + "</w:p>"));
			}
			if (!resolve) assertEquals("~~one~~\ntwo\n", Texts.plainText(pkg, TextOptions.of(TextView.ORIGINAL)));
			if (resolve) TrackedChanges.acceptAll(pkg);
			assertEquals("onetwo\n", Texts.plainText(pkg, TextOptions.of(TextView.ACCEPTED)));
		}
	}
}
