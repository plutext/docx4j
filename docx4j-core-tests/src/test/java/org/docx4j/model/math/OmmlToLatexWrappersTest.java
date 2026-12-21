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
package org.docx4j.model.math;

import static org.junit.Assert.assertEquals;

import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.math.CTOMath;
import org.docx4j.model.text.PlainText;
import org.docx4j.model.text.TextOptions;
import org.docx4j.model.text.TextView;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.P;
import org.junit.Test;

/**
 * A {@code w:ins}, {@code w:del}, {@code w:moveFrom} or {@code w:moveTo} around math elements, inside an equation:
 * valid by the schema, and a form other producers write (Word's own save puts the revision inside each {@code m:r},
 * round mathrev-w1).  Before 17.3.10 OmmlToLatex refused it, and Markdown and the text model fell back to the
 * equation's plain text.
 */
public class OmmlToLatexWrappersTest {

	private static final String NS = "xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\" "
			+ "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static String r(String t) {
		return "<m:r><m:t>" + t + "</m:t></m:r>";
	}

	private static String rev(String kind, int id, String author, String content) {
		return "<w:" + kind + " w:id=\"" + id + "\" w:author=\"" + author + "\" w:date=\"2026-01-01T00:00:00Z\">" + content
				+ "</w:" + kind + ">";
	}

	/** x= then y deleted, z inserted, then +1 and a fraction whose numerator was moved here and denominator away. */
	private static final String OMATH = "<m:oMath " + NS + ">" + r("x=") + rev("del", 1, "A", r("y")) + rev("ins", 2, "B", r("z"))
			+ r("+") + "<m:f><m:num>" + rev("moveTo", 3, "C", r("p")) + "</m:num><m:den>" + rev("moveFrom", 4, "C", r("q"))
			+ r("2") + "</m:den></m:f></m:oMath>";

	private static CTOMath equation() throws Exception {
		return (CTOMath) XmlUtils.unwrap(XmlUtils.unmarshalString(OMATH, Context.jc, CTOMath.class));
	}

	private static String latex(CTOMath oMath) throws Exception {
		return new OmmlToLatex().convertOMath(oMath).replace(" ", "");
	}

	/** By default the equation after Accept All: the insertion and the move's destination, not the deletion or its source. */
	@Test
	public void acceptedByDefault() throws Exception {
		assertEquals("x=z+\\frac{p}{2}", latex(equation()));
	}

	/** The wrappers are kept in the model, so the LaTeX above is read through them, not from text. */
	@Test
	public void theWrappersAreInTheModel() throws Exception {
		assertEquals(5, equation().getEGOMathElements().size());
	}

	/**
	 * The text model in each view: the equation as LaTeX, not its runs' text.  The accepted view takes the move's
	 * source away, as Accept All does: before 17.3.10 the view's plan (ResolvedView) skipped a move inside an
	 * equation, which Resolver resolves as the plain revision it stands for.
	 */
	@Test
	public void textModelInEachView() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getContent().add((P) XmlUtils.unmarshalString("<w:p " + NS + "><w:r><w:t>Case </w:t></w:r>"
				+ OMATH.replace("<m:oMath " + NS + ">", "<m:oMath>") + "</w:p>", Context.jc, P.class));
		assertEquals("Case $x=z+\\frac{p}{2}$", text(pkg, TextView.ACCEPTED));
		assertEquals("Case $x=y+\\frac{}{q2}$", text(pkg, TextView.ORIGINAL));
		// markup: the equation's Reject All form deleted and its Accept All form inserted, as for revisions in its runs
		assertEquals("Case {--$x=y+\\frac{}{q2}$--}{++$x=z+\\frac{p}{2}$++}", text(pkg, TextView.MARKUP));
	}

	private static String text(WordprocessingMLPackage pkg, TextView view) throws Exception {
		return PlainText.of(org.docx4j.model.text.Texts.of(pkg, TextOptions.of(view))).trim().replace(" ", "")
				.replace("Case", "Case ");
	}
}
