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
package org.docx4j.convert.out.mathml;

import static org.junit.Assert.assertEquals;

import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.math.CTOMath;
import org.docx4j.model.math.OmmlToLatex;
import org.docx4j.model.text.TextView;
import org.junit.Test;

/**
 * Marks with no content of their own among an equation's elements: a bookmark's, a move's, a comment's and a custom
 * XML range's start and end, a permission's start and end, a proofing error.  Word draws nothing for them.  Before
 * 17.3.10 each made OmmlToMathML and OmmlToLatex throw, and the equation came out as plain text (in PDF and HTML, and
 * in Markdown and the text model).
 */
public class MathMarkersTest {

	private static final String NS = "xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\" "
			+ "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String D = " w:author=\"C\" w:date=\"2026-01-01T00:00:00Z\"";

	private static String r(String t) {
		return "<m:r><m:t>" + t + "</m:t></m:r>";
	}

	/** Each mark between x= and p, and around a fraction's numerator. */
	private static final String[] MARKS = {
		"<w:bookmarkStart w:id=\"1\" w:name=\"eq\"/>", "<w:bookmarkEnd w:id=\"1\"/>",
		"<w:moveFromRangeStart w:id=\"2\"" + D + " w:name=\"move1\"/>", "<w:moveFromRangeEnd w:id=\"2\"/>",
		"<w:moveToRangeStart w:id=\"3\"" + D + " w:name=\"move1\"/>", "<w:moveToRangeEnd w:id=\"3\"/>",
		"<w:commentRangeStart w:id=\"4\"/>", "<w:commentRangeEnd w:id=\"4\"/>",
		"<w:permStart w:id=\"5\" w:edGrp=\"everyone\"/>", "<w:permEnd w:id=\"5\"/>",
		"<w:proofErr w:type=\"spellStart\"/>", "<w:proofErr w:type=\"spellEnd\"/>",
		"<w:customXmlInsRangeStart w:id=\"6\"" + D + "/>", "<w:customXmlInsRangeEnd w:id=\"6\"/>",
	};

	private static CTOMath equation(String start, String end) throws Exception {
		return (CTOMath) XmlUtils.unwrap(XmlUtils.unmarshalString("<m:oMath " + NS + ">" + r("x=") + start + r("p")
				+ end + r("+") + "<m:f><m:num>" + start + r("q") + end + "</m:num><m:den>" + r("2") + "</m:den></m:f>"
				+ "</m:oMath>", Context.jc, CTOMath.class));
	}

	@Test
	public void mathMLSkipsThem() throws Exception {
		for (int i = 0; i < MARKS.length; i += 2) {
			CTOMath oMath = equation(MARKS[i], MARKS[i + 1]);
			assertEquals(MARKS[i] + ": the marks are in the model", 6, oMath.getEGOMathElements().size());
			for (TextView view : TextView.values()) {
				String mathML = new OmmlToMathML(view).toMathMLString(oMath);
				assertEquals(MARKS[i] + " " + view + ": " + mathML, "x=p+q2",
						mathML.replaceAll("<[^>]*>", "").replaceAll("\\s", ""));
			}
		}
	}

	@Test
	public void latexSkipsThem() throws Exception {
		for (int i = 0; i < MARKS.length; i += 2) {
			assertEquals(MARKS[i], "x=p+\\frac{q}{2}",
					new OmmlToLatex().convertOMath(equation(MARKS[i], MARKS[i + 1])).replace(" ", ""));
		}
	}

	/** A move inside an equation, with the range marks Word writes around it: the moved-away math, struck. */
	@Test
	public void aMoveWithItsRangeMarks() throws Exception {
		CTOMath oMath = (CTOMath) XmlUtils.unwrap(XmlUtils.unmarshalString("<m:oMath " + NS + ">" + r("x=")
				+ "<w:moveFromRangeStart w:id=\"7\"" + D + " w:name=\"move2\"/><w:moveFrom w:id=\"8\"" + D + ">" + r("p+q")
				+ "</w:moveFrom><w:moveFromRangeEnd w:id=\"7\"/></m:oMath>", Context.jc, CTOMath.class));
		assertEquals("x=", new OmmlToMathML(TextView.ACCEPTED).toMathMLString(oMath)
				.replaceAll("<[^>]*>", "").replaceAll("\\s", ""));
		assertEquals("x=p+q", new OmmlToMathML(TextView.ORIGINAL).toMathMLString(oMath)
				.replaceAll("<[^>]*>", "").replaceAll("\\s", ""));
	}
}
