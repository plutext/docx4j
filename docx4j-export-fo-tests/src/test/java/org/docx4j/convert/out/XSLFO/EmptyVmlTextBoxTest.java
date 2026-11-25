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

import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * A VML text box ({@code v:textbox}) with no {@code w:txbxContent}, as five documents of CR-082 phase 6's load-survey
 * sample hold, three of them Word's own saves: until 17.3.7 the visitor route threw an NPE and lost the whole document,
 * in PDF and in HTML. Now there is no text to convert, and the rest of the document is output.
 */
public class EmptyVmlTextBoxTest {

	private static final int[] PATHWAYS = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static WordprocessingMLPackage doc() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getContent().add(pkg.getMainDocumentPart().createParagraphOfText("BEFORE the box."));
		pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(
				"<w:p xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:v=\"urn:schemas-microsoft-com:vml\"><w:r><w:pict>"
						+ "<v:shape id=\"_x0000_s1026\" type=\"#_x0000_t202\" style=\"position:absolute;width:100pt;height:50pt\" filled=\"f\" stroked=\"f\">"
						+ "<v:textbox/></v:shape></w:pict></w:r></w:p>"));
		pkg.getMainDocumentPart().getContent().add(pkg.getMainDocumentPart().createParagraphOfText("AFTER the box."));
		return pkg;
	}

	@Test
	public void theDocumentIsOutputAsPdfFo() throws Exception {
		for (int flags : PATHWAYS) {
			FOSettings settings = Docx4J.createFOSettings();
			settings.setOpcPackage(doc());
			settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
			ByteArrayOutputStream baos = new ByteArrayOutputStream();
			Docx4J.toFO(settings, baos, flags);
			String fo = baos.toString("UTF-8");
			assertTrue(flags + ": " + fo.length(), fo.contains("BEFORE the box.") && fo.contains("AFTER the box."));
		}
	}

	@Test
	public void theDocumentIsOutputAsHtml() throws Exception {
		for (int flags : PATHWAYS) {
			HTMLSettings settings = Docx4J.createHTMLSettings();
			settings.setOpcPackage(doc());
			ByteArrayOutputStream baos = new ByteArrayOutputStream();
			Docx4J.toHTML(settings, baos, flags);
			String html = baos.toString("UTF-8");
			assertTrue(flags + ": " + html.length(), html.contains("BEFORE the box.") && html.contains("AFTER the box."));
		}
	}
}
