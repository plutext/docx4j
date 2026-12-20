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
import org.docx4j.model.math.OmmlToLatex;
import org.docx4j.model.text.PlainText;
import org.docx4j.model.text.TextOptions;
import org.docx4j.model.text.TextView;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.P;
import org.junit.Test;

/**
 * A deletion inside an insertion in an equation's run: Word's {@code <m:r><w:ins><w:del>...</w:del></w:ins></m:r>}, its
 * form for inserted math another author deleted (round mathrev-w1, Word 16.0.20326, 20 December 2026: Word re-saved an
 * outer {@code w:ins} holding a run with its own {@code w:del} in this form, and drew the run struck through, as deleted).
 * Before, loading lost the {@code w:del} and what it held.
 */
public class MathNestedRevisionTest {

	private static final String NS = "xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\" "
			+ "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String RPR = "<w:rPr><w:rFonts w:ascii=\"Cambria Math\" w:hAnsi=\"Cambria Math\"/></w:rPr>";
	private static final String D = " w:date=\"2026-12-20T00:00:00Z\"";

	/** x= and +1 as they were; y inserted by Probe B, then deleted by Probe A. */
	private static final String P_XML = "<w:p " + NS + "><w:r><w:t xml:space=\"preserve\">Case: </w:t></w:r><m:oMath>"
			+ "<m:r>" + RPR + "<m:t>x=</m:t></m:r>"
			+ "<m:r><w:ins w:id=\"16\" w:author=\"Probe B\"" + D + "><w:del w:id=\"17\" w:author=\"Probe A\"" + D + ">" + RPR
			+ "<m:t>y</m:t></w:del></w:ins></m:r>"
			+ "<m:r>" + RPR + "<m:t>+1</m:t></m:r>"
			+ "</m:oMath></w:p>";

	private static WordprocessingMLPackage pkg() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getContent().add((P) XmlUtils.unmarshalString(P_XML, Context.jc, P.class));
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

	/** Loading keeps the w:del and its text, and a save and reload keep them in Word's form. */
	@Test
	public void loadAndSaveKeepTheDeletion() throws Exception {
		String xml = bodyXml(pkg());
		assertTrue(xml, xml.matches("(?s).*<w:ins [^>]*w:author=\"Probe B\"[^>]*><w:del [^>]*w:author=\"Probe A\".*<m:t>y</m:t></w:del></w:ins>.*"));

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		pkg().save(out);
		WordprocessingMLPackage reloaded = WordprocessingMLPackage.load(new ByteArrayInputStream(out.toByteArray()));
		String again = bodyXml(reloaded);
		assertTrue(again, again.contains("<m:t>y</m:t></w:del></w:ins>"));
	}

	/** Both Accept All and Reject All leave x=+1: y was inserted, then deleted. No wrapper, and no empty m:r, is left. */
	@Test
	public void acceptAllAndRejectAllRemoveIt() throws Exception {
		for (boolean accept : new boolean[] { true, false }) {
			WordprocessingMLPackage pkg = pkg();
			if (accept) TrackedChanges.acceptAll(pkg);
			else TrackedChanges.rejectAll(pkg);
			String xml = bodyXml(pkg);
			String which = accept ? "accepted: " : "rejected: ";
			assertFalse(which + xml, xml.contains(">y<"));
			assertFalse(which + xml, xml.contains("<w:ins") || xml.contains("<w:del"));
			assertEquals(which + xml, 2, count(xml, "<m:r>"));
			assertTrue(TrackedChanges.in(pkg).isEmpty());
		}
	}

	/** The deletion is listed apart from the insertion, with its own author and y as its text. */
	@Test
	public void theDeletionIsListedApart() throws Exception {
		TrackedChange deletion = deletion(pkg());
		assertNotNull(deletion);
		assertEquals("Probe A", deletion.getAuthor());
		assertEquals("y", deletion.getText());
		boolean insertion = false;
		for (TrackedChange change : TrackedChanges.in(pkg())) insertion |= "Probe B".equals(change.getAuthor());
		assertTrue(insertion);
	}

	private static TrackedChange deletion(WordprocessingMLPackage pkg) {
		for (TrackedChange change : TrackedChanges.in(pkg)) if ("Probe A".equals(change.getAuthor())) return change;
		return null;
	}

	private static TrackedChange insertion(WordprocessingMLPackage pkg) {
		for (TrackedChange change : TrackedChanges.in(pkg)) if ("Probe B".equals(change.getAuthor())) return change;
		return null;
	}

	/**
	 * One change at a time: the deletion accepted, y goes with its run; rejected, y is back as Probe B's insertion;
	 * the insertion accepted, the deletion is left in the run; the insertion rejected, y goes with its run.
	 */
	@Test
	public void eachChangeResolvesAlone() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		deletion(pkg).accept();
		String xml = bodyXml(pkg);
		assertFalse(xml, xml.contains(">y<") || xml.contains("<w:ins") || xml.contains("<w:del"));
		assertEquals(xml, 2, count(xml, "<m:r>"));

		pkg = pkg();
		deletion(pkg).reject();
		xml = bodyXml(pkg);
		assertTrue(xml, xml.matches("(?s).*<m:r><w:ins [^>]*w:author=\"Probe B\"[^>]*>.*<m:t>y</m:t></w:ins></m:r>.*"));
		assertFalse(xml, xml.contains("<w:del"));

		pkg = pkg();
		insertion(pkg).accept();
		xml = bodyXml(pkg);
		assertTrue(xml, xml.matches("(?s).*<m:r><w:del [^>]*w:author=\"Probe A\"[^>]*>.*<m:t>y</m:t></w:del></m:r>.*"));
		assertFalse(xml, xml.contains("<w:ins"));
		deletion(pkg).accept();
		xml = bodyXml(pkg);
		assertFalse(xml, xml.contains(">y<") || xml.contains("<w:del"));
		assertEquals(xml, 2, count(xml, "<m:r>"));

		pkg = pkg();
		insertion(pkg).reject();
		xml = bodyXml(pkg);
		assertFalse(xml, xml.contains(">y<") || xml.contains("<w:ins") || xml.contains("<w:del"));
		assertEquals(xml, 2, count(xml, "<m:r>"));
	}

	/** Neither view has y: not the accepted one (it was deleted), nor the original (it was inserted). */
	@Test
	public void neitherViewHasIt() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		P p = (P) pkg.getMainDocumentPart().getContent().get(0);
		assertEquals("Case: x=+1", Trees.paragraphText(p, Trees.View.ACCEPTED));
		assertEquals("Case: x=+1", Trees.paragraphText(p, Trees.View.ORIGINAL));
		for (TextView view : TextView.values()) {
			String text = PlainText.of(org.docx4j.model.text.Texts.of(pkg, TextOptions.of(view))).replace(" ", "");
			assertTrue(view + ": " + text, text.contains("x=+1"));
			assertFalse(view + ": " + text, text.contains("y"));
		}
		assertEquals("x=+1", new OmmlToLatex().convertOMath(equation(pkg)).replace(" ", ""));
		String mathML = new OmmlToMathML().toMathMLString(equation(pkg)).replaceAll("<[^>]*>", "").replaceAll("\\s", "");
		assertEquals("x=+1", mathML);
	}

	private static int count(String s, String of) {
		int n = 0;
		for (int i = s.indexOf(of); i >= 0; i = s.indexOf(of, i + 1)) n++;
		return n;
	}
}
