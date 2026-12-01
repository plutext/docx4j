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
package org.docx4j.jaxb;

import static org.junit.Assert.assertTrue;

import org.docx4j.XmlUtils;
import org.junit.Test;

/**
 * Content JAXB can't read sends XmlUtils.unmarshalString through the mc-preprocessor (handleUnmarshalException), and
 * what it rebuilds goes on to JAXB as SAX.  An element JAXB keeps as DOM (here a w:object's w:objectEmbed) keeps its
 * prefix and its attributes' namespaces on that route.  The preprocessor rebuilt transitional elements unprefixed, and
 * such an element came out as {@code <objectEmbed progId=".." xmlns="..main">}, its w: attributes unqualified
 * (neurotic_docx_bench: a redline with an equation, whose m:t diffx had filled with a w:r, and an embedded object).
 */
public class UnmarshalFallbackNamespacesTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
			+ " xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\"";

	private static final String OBJECT = "<w:p><w:r><w:object><w:objectEmbed w:drawAspect=\"content\" r:id=\"rId19\" w:progId=\"Excel.Sheet.12\" w:shapeId=\"16\"/>"
			+ "</w:object></w:r></w:p>";

	@Test public void anObjectsAttributesKeepTheirNamespacesThroughThePreprocessor() throws Exception {
		// a w:r in an m:t: JAXB can't read it, so the whole body takes the preprocessor's route
		String body = "<w:body " + NS + "><w:p><m:oMathPara><m:oMath><m:r><m:t><w:r><w:t>x</w:t></w:r></m:t></m:r></m:oMath></m:oMathPara></w:p>"
				+ OBJECT + "</w:body>";
		String out = XmlUtils.marshaltoString(XmlUtils.unwrap(XmlUtils.unmarshalString(body)), true, false);
		assertTrue(out, out.matches("(?s).*<w:objectEmbed [^>]*w:progId=\"Excel.Sheet.12\".*"));
		assertTrue(out, !out.matches("(?s).*[ <]progId=.*") && !out.contains("<objectEmbed"));
	}

	/** the control: the same object where nothing sends the body through the preprocessor */
	@Test public void anObjectsAttributesKeepTheirNamespacesDirectly() throws Exception {
		String out = XmlUtils.marshaltoString(XmlUtils.unwrap(XmlUtils.unmarshalString("<w:body " + NS + ">" + OBJECT + "</w:body>")), true, false);
		assertTrue(out, out.matches("(?s).*<w:objectEmbed [^>]*w:progId=\"Excel.Sheet.12\".*"));
	}
}
