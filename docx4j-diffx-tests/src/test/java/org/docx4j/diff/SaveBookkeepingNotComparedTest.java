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
package org.docx4j.diff;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.StringWriter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.transform.stream.StreamResult;

import org.docx4j.XmlUtils;
import org.docx4j.wml.Body;
import org.docx4j.wml.Document;
import org.docx4j.wml.P;
import org.junit.Test;

/**
 * What Word writes afresh at each save, and its compare ignores, is not compared: w:rsid* attributes, w14:paraId and
 * w14:textId, w:proofErr and w:lastRenderedPageBreak.  Two versions of a document Word saved separately differ in
 * all of these in every paragraph; until 17.3.8 no paragraph of one then matched any of the other, and the redline
 * was the whole newer document inserted and the older deleted.
 */
public class SaveBookkeepingNotComparedTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\"";

	/** A paragraph as one save of Word might write it: its own ids and rsids, a proofing mark, a rendered break */
	private static String para(String text, int save, int i) {
		String id = String.format("%08X", save * 0x100000 + i);
		String rsid = String.format("00%06X", save * 0x1000 + i);
		return "<w:p w14:paraId=\"" + id + "\" w14:textId=\"" + id + "\" w:rsidR=\"" + rsid + "\" w:rsidRDefault=\"" + rsid
				+ "\" w:rsidP=\"" + rsid + "\"><w:pPr><w:jc w:val=\"both\"/></w:pPr>"
				+ "<w:proofErr w:type=\"spellStart\"/><w:r w:rsidR=\"" + rsid + "\" w:rsidRPr=\"" + rsid + "\"><w:lastRenderedPageBreak/>"
				+ "<w:t xml:space=\"preserve\">" + text + "</w:t></w:r><w:proofErr w:type=\"spellEnd\"/></w:p>";
	}

	private static String text(int i) {
		return "Clause " + i + ". The parties agree that the obligations in this clause survive the termination of this Agreement.";
	}

	private static Body body(int save, int n, int changed, String changedText) throws Exception {
		StringBuilder b = new StringBuilder("<w:document " + NS + "><w:body>");
		for (int i = 0; i < n; i++) b.append(para(i == changed ? changedText : text(i), save, i));
		b.append("<w:sectPr w:rsidR=\"00").append(String.format("%06X", save)).append("\"/></w:body></w:document>");
		return ((Document) XmlUtils.unmarshalString(b.toString())).getBody();
	}

	private static String redline(Body newer, Body older) throws Exception {
		StringWriter sw = new StringWriter();
		new Differencer().diff(newer, older, new StreamResult(sw), "test", GoldenOutputTest.fixedDate(), null, null);
		return sw.toString();
	}

	private static int count(String s, String regex) {
		Matcher m = Pattern.compile(regex).matcher(s);
		int n = 0;
		while (m.find()) n++;
		return n;
	}

	/** The redline carries none of the bookkeeping: it is made from the compared copies. */
	private static void noBookkeeping(String out) {
		assertTrue(out, !out.contains("w14:paraId") && !out.contains("w14:textId") && !out.contains("w:rsid")
				&& !out.contains("proofErr") && !out.contains("lastRenderedPageBreak"));
	}

	/** The same text in two saves: nothing inserted or deleted, and none of the bookkeeping in the redline. */
	@Test
	public void theSameDocumentSavedTwiceIsUnchanged() throws Exception {
		String out = redline(body(2, 40, -1, null), body(1, 40, -1, null));
		assertEquals(out, 0, count(out, "<w:ins[ >]"));
		assertEquals(out, 0, count(out, "<w:del[ >]"));
		assertEquals(out, 40, count(out, "<w:p[ >]"));
		noBookkeeping(out);
	}

	/**
	 * 300 paragraphs (more than the changed range diffx diffs as a whole: 5,000 tokens), one word changed in one:
	 * only that paragraph is marked, and the redline has the document's 300 paragraphs, not 600.
	 */
	@Test
	public void oneWordChangedInALongDocumentSavedSeparately() throws Exception {
		String changed = "Clause 150. The parties agree that the obligations in this clause survive the expiry of this Agreement.";
		String out = redline(body(2, 300, 150, changed), body(1, 300, -1, null));
		assertEquals(300, count(out, "<w:p[ >]"));
		assertTrue(out, count(out, "<w:ins[ >]") >= 1 && count(out, "<w:ins[ >]") <= 2);
		assertTrue(out, count(out, "<w:del[ >]") >= 1 && count(out, "<w:del[ >]") <= 2);
		assertTrue(out, out.contains("expiry") && out.contains("termination"));
	}

	/** The caller's content keeps its ids and marks: the comparison is of copies. */
	@Test
	public void theCallersContentIsNotChanged() throws Exception {
		Body newer = body(2, 3, -1, null), older = body(1, 3, -1, null);
		String before = XmlUtils.marshaltoString(newer, true, false) + XmlUtils.marshaltoString(older, true, false);
		redline(newer, older);
		String after = XmlUtils.marshaltoString(newer, true, false) + XmlUtils.marshaltoString(older, true, false);
		assertEquals(before, after);
		assertTrue(after.contains("w14:paraId") && after.contains("proofErr") && after.contains("lastRenderedPageBreak"));
	}

	/** The paragraph route: two paragraphs differing only in this bookkeeping are the same. */
	@Test
	public void twoParagraphsDifferingOnlyInBookkeeping() throws Exception {
		P newer = (P) XmlUtils.unmarshalString(para(text(7), 2, 7).replace("<w:p ", "<w:p " + NS + " "));
		P older = (P) XmlUtils.unmarshalString(para(text(7), 1, 7).replace("<w:p ", "<w:p " + NS + " "));
		StringWriter sw = new StringWriter();
		new Differencer().diff(newer, older, new StreamResult(sw), "test", GoldenOutputTest.fixedDate(), null, null);
		String out = sw.toString();
		assertEquals(out, 0, count(out, "<w:ins[ >]"));
		assertEquals(out, 0, count(out, "<w:del[ >]"));
		assertTrue(out, out.contains("survive the termination"));
		noBookkeeping(out);
	}
}
