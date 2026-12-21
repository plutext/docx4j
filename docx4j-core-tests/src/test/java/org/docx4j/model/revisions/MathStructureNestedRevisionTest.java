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
package org.docx4j.model.revisions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.XmlUtils;
import org.docx4j.convert.out.mathml.OmmlToMathML;
import org.docx4j.jaxb.Context;
import org.docx4j.math.CTOMath;
import org.docx4j.model.text.PlainText;
import org.docx4j.model.text.TextOptions;
import org.docx4j.model.text.TextView;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.P;
import org.junit.Test;

/**
 * A structure one author inserted and another deleted: its {@code m:ctrlPr}'s {@code w:ins} holds a {@code w:del}
 * (ECMA-376's CT_MathCtrlIns).  Round mathrev-w2 (Word 16.0.20326, 22 December 2026): Word reads that form silently,
 * draws the structure deleted in the deleter's colour, keeps the form on save, and writes it itself for an outer
 * {@code w:ins} around a deleted structure.  Before 17.3.10 docx4j lost the {@code w:del} at load.
 */
public class MathStructureNestedRevisionTest {

	private static final String NS = "xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\" "
			+ "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String RPR = "<w:rPr><w:rFonts w:ascii=\"Cambria Math\" w:hAnsi=\"Cambria Math\"/></w:rPr>";
	private static final String D = " w:date=\"2026-12-22T00:00:00Z\"";

	private static String insDel(int id, String content) {
		return "<w:ins w:id=\"" + id + "\" w:author=\"Probe B\"" + D + "><w:del w:id=\"" + (id + 1) + "\" w:author=\"Probe A\"" + D
				+ ">" + content + "</w:del></w:ins>";
	}

	private static String r(String t) {
		return "<m:r>" + RPR + "<m:t>" + t + "</m:t></m:r>";
	}

	/** Word's re-save of S1: the fraction and its runs, each inserted by Probe B and then deleted by Probe A. */
	private static final String S1 = "<w:p " + NS + "><w:r><w:t xml:space=\"preserve\">Case: </w:t></w:r><m:oMath>" + r("q=")
			+ "<m:f><m:fPr><m:ctrlPr>" + insDel(5, RPR) + "</m:ctrlPr></m:fPr>"
			+ "<m:num><m:r>" + insDel(7, RPR + "<m:t>a</m:t>") + "</m:r></m:num>"
			+ "<m:den><m:r>" + insDel(9, RPR + "<m:t>b</m:t>") + "</m:r></m:den></m:f></m:oMath></w:p>";

	/** Word's re-save of S2: the fraction alone inserted and then deleted, its runs plain. */
	private static final String S2 = "<w:p " + NS + "><w:r><w:t xml:space=\"preserve\">Case: </w:t></w:r><m:oMath>" + r("q=")
			+ "<m:f><m:fPr><m:ctrlPr>" + insDel(5, RPR) + "</m:ctrlPr></m:fPr>"
			+ "<m:num>" + r("a") + "</m:num><m:den>" + r("b") + "</m:den></m:f></m:oMath></w:p>";

	private static WordprocessingMLPackage pkg(String p) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getContent().add((P) XmlUtils.unmarshalString(p, Context.jc, P.class));
		return pkg;
	}

	private static String bodyXml(WordprocessingMLPackage pkg) {
		return XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
	}

	private static CTOMath equation(WordprocessingMLPackage pkg) {
		P p = (P) pkg.getMainDocumentPart().getContent().get(0);
		for (Object o : p.getContent()) if (XmlUtils.unwrap(o) instanceof CTOMath) return (CTOMath) XmlUtils.unwrap(o);
		return null;
	}

	private static final String NESTED = "(?s).*<m:ctrlPr><w:ins [^>]*w:author=\"Probe B\"[^>]*><w:del [^>]*w:author=\"Probe A\"[^>]*>"
			+ "<w:rPr>.*</w:rPr></w:del></w:ins></m:ctrlPr>.*";

	/** Loading keeps the w:del in the structure's w:ins, and a save and reload keep it in Word's form. */
	@Test
	public void loadAndSaveKeepTheDeletion() throws Exception {
		for (String p : new String[] { S1, S2 }) {
			String xml = bodyXml(pkg(p));
			assertTrue(xml, xml.matches(NESTED));
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			pkg(p).save(out);
			String again = bodyXml(WordprocessingMLPackage.load(new ByteArrayInputStream(out.toByteArray())));
			assertTrue(again, again.matches(NESTED));
		}
	}

	/** Accept All and Reject All both take the fraction away: it was inserted, then deleted.  No marker is left. */
	@Test
	public void acceptAllAndRejectAllRemoveIt() throws Exception {
		for (String p : new String[] { S1, S2 }) {
			for (boolean accept : new boolean[] { true, false }) {
				WordprocessingMLPackage pkg = pkg(p);
				if (accept) TrackedChanges.acceptAll(pkg);
				else TrackedChanges.rejectAll(pkg);
				String xml = bodyXml(pkg);
				String which = (accept ? "accepted: " : "rejected: ") + xml;
				assertFalse(which, xml.contains("<m:f>"));
				assertFalse(which, xml.contains("<w:ins") || xml.contains("<w:del"));
				assertTrue(which, xml.contains("<m:t>q=</m:t>"));
				assertTrue(TrackedChanges.in(pkg).isEmpty());
			}
		}
	}

	private static TrackedChange by(WordprocessingMLPackage pkg, String author) {
		for (TrackedChange change : TrackedChanges.in(pkg)) if (author.equals(change.getAuthor())) return change;
		return null;
	}

	/** Listed as two changes: Probe B's insertion of the structure and Probe A's deletion of it. */
	@Test
	public void theDeletionIsListedApart() throws Exception {
		WordprocessingMLPackage pkg = pkg(S2);
		assertEquals(2, TrackedChanges.in(pkg).size());
		assertEquals(TrackedChange.Type.ADDED, by(pkg, "Probe B").getType());
		assertNotNull(by(pkg, "Probe A"));
		assertEquals(TrackedChange.Type.DELETED, by(pkg, "Probe A").getType());
	}

	/**
	 * One change at a time: the deletion accepted, the fraction goes; rejected, it is Probe B's insertion again; the
	 * insertion accepted, the fraction is Probe A's deletion; the insertion rejected, the fraction goes.
	 */
	@Test
	public void eachChangeResolvesAlone() throws Exception {
		WordprocessingMLPackage pkg = pkg(S2);
		by(pkg, "Probe A").accept();
		String xml = bodyXml(pkg);
		assertFalse(xml, xml.contains("<m:f>") || xml.contains("<w:ins") || xml.contains("<w:del"));

		pkg = pkg(S2);
		by(pkg, "Probe A").reject();
		xml = bodyXml(pkg);
		assertTrue(xml, xml.matches("(?s).*<m:ctrlPr><w:ins [^>]*w:author=\"Probe B\"[^>]*><w:rPr>.*</w:rPr></w:ins></m:ctrlPr>.*"));
		assertFalse(xml, xml.contains("<w:del"));
		assertEquals(1, TrackedChanges.in(pkg).size());

		pkg = pkg(S2);
		by(pkg, "Probe B").accept();
		xml = bodyXml(pkg);
		assertTrue(xml, xml.matches("(?s).*<m:ctrlPr><w:del [^>]*w:author=\"Probe A\"[^>]*><w:rPr>.*</w:rPr></w:del></m:ctrlPr>.*"));
		assertFalse(xml, xml.contains("<w:ins"));
		by(pkg, "Probe A").accept();
		xml = bodyXml(pkg);
		assertFalse(xml, xml.contains("<m:f>") || xml.contains("<w:del"));

		pkg = pkg(S2);
		by(pkg, "Probe B").reject();
		xml = bodyXml(pkg);
		assertFalse(xml, xml.contains("<m:f>") || xml.contains("<w:ins") || xml.contains("<w:del"));
	}

	/**
	 * Drawn as Word draws it: in markup the structure deleted, in the deleter's colour, its plain runs black; gone from
	 * the accepted and original views.  The text model has it in neither view.
	 */
	@Test
	public void drawnDeletedAndInNeitherView() throws Exception {
		CTOMath oMath = equation(pkg(S2));
		String markup = new OmmlToMathML(TextView.MARKUP).toMathMLString(oMath);
		assertTrue("the bar in the deletion colour: " + markup, markup.contains("<mfrac mathcolor=\"#FF0000\">"));
		assertFalse("not in the insertion colour: " + markup, markup.contains("#0000FF"));
		String html = new OmmlToMathML(TextView.MARKUP).setHtml(true).toMathMLString(oMath);
		assertTrue(html, html.contains("<mfrac class=\"del-sym\">"));
		for (TextView view : new TextView[] { TextView.ACCEPTED, TextView.ORIGINAL }) {
			String text = new OmmlToMathML(view).toMathMLString(oMath).replaceAll("<[^>]*>", "").replaceAll("\\s", "");
			assertEquals(view.toString(), "q=", text);
		}
		WordprocessingMLPackage pkg = pkg(S2);
		for (TextView view : TextView.values()) {
			String text = PlainText.of(org.docx4j.model.text.Texts.of(pkg, TextOptions.of(view))).replace(" ", "");
			assertTrue(view + ": " + text, text.contains("q="));
			assertFalse(view + ": " + text, text.contains("frac") || text.contains("a") && text.contains("b"));
		}
	}
}
