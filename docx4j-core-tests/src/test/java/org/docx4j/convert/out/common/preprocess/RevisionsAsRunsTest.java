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
package org.docx4j.convert.out.common.preprocess;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ConversionFeatures;
import org.docx4j.convert.out.common.Preprocess;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.CTSimpleField;
import org.docx4j.wml.Document;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.SdtRun;
import org.docx4j.wml.UnderlineEnumeration;
import org.junit.Test;

/**
 * A paragraph's revisions written as plain runs for a conversion which draws them (17.3.9): what a {@code w:ins},
 * {@code w:del}, {@code w:moveFrom} or {@code w:moveTo} held is then the paragraph's own content, which the steps
 * after it read: a field in a revision or across several is combined, a page break in one is moved to its block.
 * The inputs are the constructions of the fidelity probes markup-field-in-revision and markup-break-in-revision.
 */
public class RevisionsAsRunsTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String REV = " w:id=\"1\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\"";

	private static String ins(String runs) {
		return "<w:ins" + REV + ">" + runs + "</w:ins>";
	}

	private static String del(String runs) {
		return "<w:del" + REV + ">" + runs + "</w:del>";
	}

	private static String r(String text) {
		return "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static String rDel(String text) {
		return "<w:r><w:delText xml:space=\"preserve\">" + text + "</w:delText></w:r>";
	}

	private static String fieldBegin(String instr, boolean deleted) {
		String it = deleted ? "w:delInstrText" : "w:instrText";
		return "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><" + it + " xml:space=\"preserve\"> " + instr
				+ " </" + it + "></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>";
	}

	private static final String FIELD_END = "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";

	private static P p(String content) throws Exception {
		return (P) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:p " + W + ">" + content + "</w:p>", Context.jc, P.class));
	}

	private static WordprocessingMLPackage pkg(String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		return pkg;
	}

	private static R run(Object o) {
		return (R) XmlUtils.unwrap(o);
	}

	// ------------------------------------------------------------------ the step

	@Test
	public void anInsertionsRunsAreTheParagraphsMarkedByTheirFormatting() throws Exception {
		P p = p(r("a ") + ins(r("b") + "<w:r><w:rPr><w:b/><w:color w:val=\"00FF00\"/></w:rPr><w:tab/></w:r>") + r(" c"));
		assertEquals(1, RevisionsAsRuns.process(p));
		assertEquals("the insertion's two runs in its place", 4, p.getContent().size());
		for (int i = 1; i <= 2; i++) {
			R r = run(p.getContent().get(i));
			assertSame("the paragraph is its parent", p, r.getParent());
			assertEquals(RevisionsAsRuns.INSERTED_COLOR, r.getRPr().getColor().getVal());
			assertEquals(UnderlineEnumeration.SINGLE, r.getRPr().getU().getVal());
			assertNull(r.getRPr().getStrike());
		}
		assertNotNull("its own formatting stays", run(p.getContent().get(2)).getRPr().getB());
		assertNull("the runs outside are as they were", run(p.getContent().get(0)).getRPr());
		assertNull(run(p.getContent().get(3)).getRPr());
	}

	/** The name of the deleted field's code once the step has run: its second run's first content */
	private static String codeAfter(String instr, boolean headerFooter) throws Exception {
		P p = p(del(fieldBegin(instr, true) + rDel("99") + FIELD_END));
		RevisionsAsRuns.process(p, null, headerFooter);
		return ((JAXBElement<?>) run(p.getContent().get(1)).getContent().get(0)).getName().getLocalPart();
	}

	@Test
	public void aDeletionsRunsAreStruckAndItsFieldCodeIsACode() throws Exception {
		P p = p(del(fieldBegin("PAGE", true) + rDel("99") + FIELD_END));
		assertEquals(1, RevisionsAsRuns.process(p, null, true));
		assertEquals(5, p.getContent().size());
		for (Object o : p.getContent()) {
			R r = run(o);
			assertSame(p, r.getParent());
			assertEquals(RevisionsAsRuns.DELETED_COLOR, r.getRPr().getColor().getVal());
			assertTrue(r.getRPr().getStrike().isVal());
			assertNull(r.getRPr().getU());
		}
		JAXBElement<?> code = (JAXBElement<?>) run(p.getContent().get(1)).getContent().get(0);
		assertEquals("in a header or footer w:delInstrText is read as the field's code", "instrText",
				code.getName().getLocalPart());
		String xml = XmlUtils.marshaltoString(p, true);
		assertTrue("the result is still deleted text: " + xml, xml.contains("<w:delText"));
		assertFalse(xml, xml.contains("<w:del "));

		// Word computes a deleted PAGE and NUMPAGES in a header or footer, nothing else deleted: a deleted SECTIONPAGES,
		// a PAGEREF (99 where the live one prints 3) and every deleted field in the body print their stored results
		// (probes markup-field-in-revision and pagecount-in-revision, Word for Mac and Windows)
		assertEquals("instrText", codeAfter("NUMPAGES \\* MERGEFORMAT", true));
		assertEquals("delInstrText", codeAfter("SECTIONPAGES", true));
		assertEquals("delInstrText", codeAfter("PAGEREF target3 \\h", true));
		for (String instr : new String[] { "PAGE", "NUMPAGES", "SECTIONPAGES", "PAGEREF target3 \\h" }) {
			assertEquals("in the body " + instr, "delInstrText", codeAfter(instr, false));
		}
	}

	/** A paragraph of a footer is known for one by its parents where it is processed alone */
	@Test
	public void aFootersParagraphIsKnownByItsParents() throws Exception {
		org.docx4j.wml.Ftr ftr = (org.docx4j.wml.Ftr) XmlUtils.unmarshalString("<w:ftr " + W + "><w:p>"
				+ del(fieldBegin("NUMPAGES", true) + rDel("99") + FIELD_END) + "</w:p></w:ftr>", Context.jc,
				org.docx4j.wml.Ftr.class);
		P p = (P) XmlUtils.unwrap(ftr.getContent().get(0));
		p.setParent(ftr);
		RevisionsAsRuns.process(p, null);
		assertEquals("instrText", ((JAXBElement<?>) run(p.getContent().get(1)).getContent().get(0)).getName().getLocalPart());
	}

	/** Deleted wins, whichever is outside; a move is drawn as it was; inside a link and a content control too */
	@Test
	public void nestedMovedAndInsideOtherContent() throws Exception {
		P p = p(ins(del(rDel("x")) + r("y")) + del(ins(rDel("z")))
				+ "<w:moveFrom" + REV + ">" + r("from") + "</w:moveFrom><w:moveTo" + REV + ">" + r("to") + "</w:moveTo>"
				+ "<w:hyperlink w:anchor=\"a\">" + ins(r("link")) + "</w:hyperlink>"
				+ "<w:sdt><w:sdtContent>" + del(rDel("control")) + "</w:sdtContent></w:sdt>"
				+ ins("<w:sdt><w:sdtContent>" + r("within") + "</w:sdtContent></w:sdt><w:bookmarkStart w:id=\"5\" w:name=\"b\"/>"));
		assertEquals(9, RevisionsAsRuns.process(p));
		String xml = XmlUtils.marshaltoString(p, true);
		for (String gone : new String[] { "<w:ins ", "<w:del ", "<w:moveFrom", "<w:moveTo" }) assertFalse(gone + xml, xml.contains(gone));
		List<Object> c = p.getContent();
		assertEquals(9, c.size());
		assertEquals("deleted inside inserted", RevisionsAsRuns.DELETED_COLOR, run(c.get(0)).getRPr().getColor().getVal());
		assertEquals(RevisionsAsRuns.INSERTED_COLOR, run(c.get(1)).getRPr().getColor().getVal());
		assertEquals("inserted inside deleted", RevisionsAsRuns.DELETED_COLOR, run(c.get(2)).getRPr().getColor().getVal());
		assertNull("moved from: no mark", run(c.get(3)).getRPr());
		assertNull("moved to: no mark", run(c.get(4)).getRPr());
		P.Hyperlink link = (P.Hyperlink) XmlUtils.unwrap(c.get(5));
		assertEquals(RevisionsAsRuns.INSERTED_COLOR, run(link.getContent().get(0)).getRPr().getColor().getVal());
		assertSame(link, run(link.getContent().get(0)).getParent());
		SdtRun control = (SdtRun) XmlUtils.unwrap(c.get(6));
		assertTrue(run(control.getSdtContent().getContent().get(0)).getRPr().getStrike().isVal());
		SdtRun within = (SdtRun) XmlUtils.unwrap(c.get(7));
		assertEquals("a content control in an insertion: its runs are inserted",
				RevisionsAsRuns.INSERTED_COLOR, run(within.getSdtContent().getContent().get(0)).getRPr().getColor().getVal());
		assertTrue("the bookmark stays: " + xml, xml.contains("w:name=\"b\""));
	}

	@Test
	public void aParagraphWithoutRevisionsIsUntouched() throws Exception {
		P p = p(r("a") + "<w:r><w:br/></w:r>");
		String before = XmlUtils.marshaltoString(p, true);
		assertEquals(0, RevisionsAsRuns.process(p));
		assertEquals(before, XmlUtils.marshaltoString(p, true));
	}

	// ------------------------------------------------------------------ what the steps after it then read

	private static Set<String> features(String... names) {
		return new HashSet<String>(Arrays.asList(names));
	}

	private static List<Object> preprocessed(String body, String... features) throws Exception {
		WordprocessingMLPackage out = Preprocess.process(pkg(body), features(features));
		return out.getMainDocumentPart().getJaxbElement().getBody().getContent();
	}

	private static CTSimpleField onlyField(Object p) {
		CTSimpleField found = null;
		for (Object o : ((P) XmlUtils.unwrap(p)).getContent()) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof CTSimpleField) {
				assertNull("one field", found);
				found = (CTSimpleField) u;
			} else if (u instanceof R) {
				for (Object c : ((R) u).getContent()) {
					assertFalse("no field character left", XmlUtils.unwrap(c) instanceof org.docx4j.wml.FldChar);
				}
			}
		}
		assertNotNull("the field is combined", found);
		return found;
	}

	/** A field wholly in a revision, and with its parts in several revisions: each is one field; a deleted one in the
	 *  body isn't, Word printing its stored result */
	@Test
	public void aFieldInOrAcrossRevisionsIsCombined() throws Exception {
		List<Object> body = preprocessed(
				"<w:p>" + r("b ") + ins(fieldBegin("PAGE", false) + r("99") + FIELD_END) + "</w:p>"
				+ "<w:p>" + r("c ") + del(fieldBegin("PAGE", true) + rDel("99") + FIELD_END) + "</w:p>"
				+ "<w:p>" + r("d ") + fieldBegin("PAGE", false) + ins(r("99")) + FIELD_END + "</w:p>"
				+ "<w:p>" + r("e ") + ins(fieldBegin("PAGE", false)) + r("99") + FIELD_END + "</w:p>"
				// a compare's contents entry and its footer: the code in one insertion, the result in the next;
				// the result part inserted and part deleted
				+ "<w:p>" + r("g ") + ins("<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> PAGEREF _Toc1 \\h </w:instrText></w:r>")
						+ "<w:r/>" + ins("<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + r("4") + FIELD_END) + "</w:p>"
				+ "<w:p>" + r("h ") + fieldBegin("STYLEREF \"ShortT\"", false) + ins(r("New title")) + del(rDel("Old title")) + FIELD_END + "</w:p>",
				ConversionFeatures.PP_COMMON_DEEP_COPY, ConversionFeatures.PP_COMMON_REVISIONS_AS_RUNS,
				ConversionFeatures.PP_COMMON_COMBINE_FIELDS);
		String[] instructions = { "PAGE", null, "PAGE", "PAGE", "PAGEREF _Toc1 \\h", "STYLEREF \"ShortT\"" };
		for (int i = 0; i < instructions.length; i++) {
			if (instructions[i] != null) assertEquals(instructions[i], onlyField(body.get(i)).getInstr().trim());
		}
		// a deleted PAGE in the body isn't computed, in Word: its stored result is drawn, struck, as deleted text
		String c = XmlUtils.marshaltoString(XmlUtils.unwrap(body.get(1)), true);
		assertFalse(c, c.contains("fldSimple"));
		assertTrue(c, c.contains("delInstrText") && c.contains(">99</w:delText>") && c.contains("<w:strike"));
		assertEquals("both parts of the result", 2, onlyField(body.get(5)).getContent().size());
	}

	/** Without the step, as before it: the field in a revision is not found */
	@Test
	public void withoutTheStepTheFieldIsNotRead() throws Exception {
		List<Object> body = preprocessed("<w:p>" + ins(fieldBegin("PAGE", false) + r("99") + FIELD_END) + "</w:p>",
				ConversionFeatures.PP_COMMON_DEEP_COPY, ConversionFeatures.PP_COMMON_COMBINE_FIELDS);
		assertTrue(XmlUtils.marshaltoString(XmlUtils.unwrap(body.get(0)), true).contains("<w:ins "));
	}

	/** Where the changes are accepted for the conversion, that is what is laid out: the step has nothing to do */
	@Test
	public void acceptedChangesAreNotDrawn() throws Exception {
		List<Object> body = preprocessed("<w:p>" + r("a") + ins(r("b")) + del(rDel("c")) + "</w:p>",
				ConversionFeatures.PP_COMMON_DEEP_COPY, ConversionFeatures.PP_COMMON_REVISIONS_AS_RUNS,
				ConversionFeatures.PP_COMMON_ACCEPT_TRACKED_CHANGES);
		String xml = XmlUtils.marshaltoString(XmlUtils.unwrap(body.get(0)), true);
		assertFalse(xml, xml.contains("w:color") || xml.contains("delText") || xml.contains("<w:ins "));
	}

	private static final String PAGE_BREAK = "<w:r><w:br w:type=\"page\"/></w:r>";

	private static boolean breaksBefore(Object p) {
		P para = (P) XmlUtils.unwrap(p);
		return para.getPPr() != null && para.getPPr().getPageBreakBefore() != null && para.getPPr().getPageBreakBefore().isVal();
	}

	private static boolean holdsBreak(Object p) {
		return XmlUtils.marshaltoString(XmlUtils.unwrap(p), true).contains("w:type=\"page\"");
	}

	/** A page break in a revision is moved to its block as a plain one is: Word breaks the page there */
	@Test
	public void aPageBreakInARevisionIsMoved() throws Exception {
		for (String k : new String[] { "plain", "ins", "del" }) {
			String pb = k.equals("plain") ? PAGE_BREAK : k.equals("ins") ? ins(PAGE_BREAK) : del(PAGE_BREAK);
			List<Object> body = preprocessed("<w:p>" + r("text, then the break") + pb + "</w:p><w:p>" + r("after") + "</w:p>"
					+ "<w:p>" + pb + r("text after the break") + "</w:p>",
					ConversionFeatures.PP_COMMON_DEEP_COPY, ConversionFeatures.PP_COMMON_REVISIONS_AS_RUNS,
					ConversionFeatures.PP_COMMON_MOVE_PAGEBREAK);
			int breaks = 0;
			for (Object o : body) {
				if (!(XmlUtils.unwrap(o) instanceof P)) continue;
				assertFalse(k + ": no break left in a run", holdsBreak(o));
				if (breaksBefore(o)) breaks++;
			}
			assertEquals(k + ": each break is a block's", 2, breaks);
		}
	}

	// ------------------------------------------------------------------ by author, and marked (CR-100 phase 7)

	private static String rev(String element, String author, String runs) {
		return "<w:" + element + " w:id=\"1\" w:author=\"" + author + "\" w:date=\"2026-12-14T00:00:00Z\">" + runs + "</w:" + element + ">";
	}

	private static RevisionsAsRuns.Options byAuthor(boolean mac) {
		RevisionsAsRuns.Options o = new RevisionsAsRuns.Options();
		o.inks = org.docx4j.model.revisions.AuthorInks.of(java.util.Arrays.asList("Rev One", "Rev Two"), null, false);
		o.movesInAuthorInk = mac;
		return o;
	}

	/** Word's inks, gold-n11's marks: the first author's D13438, the second's 0078D4, a move green on Windows. */
	@Test
	public void byAuthorEachRevisionTakesItsAuthorsInk() throws Exception {
		P p = p(rev("ins", "Rev One", r("a")) + rev("ins", "Rev Two", r("b")) + rev("del", "Rev Two", rDel("c"))
				+ rev("moveFrom", "Rev Two", r("d")) + rev("moveTo", "Rev Two", r("e")) + rev("ins", "", r("f")));
		assertEquals(6, RevisionsAsRuns.process(p, byAuthor(false)));
		List<Object> c = p.getContent();
		assertEquals("D13438", run(c.get(0)).getRPr().getColor().getVal());
		assertEquals(UnderlineEnumeration.SINGLE, run(c.get(0)).getRPr().getU().getVal());
		assertEquals("0078D4", run(c.get(1)).getRPr().getColor().getVal());
		assertEquals("0078D4", run(c.get(2)).getRPr().getColor().getVal());
		assertTrue(run(c.get(2)).getRPr().getStrike().isVal());
		assertEquals("moved text is green on Windows, whoever moved it", "2C6234", run(c.get(3)).getRPr().getColor().getVal());
		assertTrue("moved away: struck through twice", run(c.get(3)).getRPr().getDstrike().isVal());
		assertEquals("2C6234", run(c.get(4)).getRPr().getColor().getVal());
		assertEquals("moved in: underlined twice", UnderlineEnumeration.DOUBLE, run(c.get(4)).getRPr().getU().getVal());
		assertEquals("the empty author's grey", "605E5C", run(c.get(5)).getRPr().getColor().getVal());

		p = p(rev("moveFrom", "Rev Two", r("d")));
		RevisionsAsRuns.process(p, byAuthor(true));
		assertEquals("in its author's ink where asked", "0078D4", run(p.getContent().get(0)).getRPr().getColor().getVal());
	}

	private static String mark(String element, String author) {
		return "<w:pPr><w:rPr><w:" + element + " w:id=\"2\" w:author=\"" + author + "\" w:date=\"2026-12-14T00:00:00Z\"/>"
				+ "</w:rPr></w:pPr>";
	}

	/**
	 * A paragraph's mark drawn as its revision, as a run would be, for its number to show (the neurotic bench's Word
	 * for Mac PDFs: an inserted mark's number in its author's ink, underlined; a deleted one's struck through).
	 */
	@Test
	public void aRevisedParagraphMarkIsDrawnAsItsRevision() throws Exception {
		P p = p(mark("ins", "Rev Two") + r("a"));
		RevisionsAsRuns.process(p, byAuthor(false));
		org.docx4j.wml.ParaRPr m = p.getPPr().getRPr();
		assertEquals("0078D4", m.getColor().getVal());
		assertEquals(UnderlineEnumeration.SINGLE, m.getU().getVal());
		assertNull(m.getStrike());

		p = p(mark("del", "Rev One") + rev("del", "Rev One", rDel("a")));
		RevisionsAsRuns.process(p, byAuthor(false));
		m = p.getPPr().getRPr();
		assertEquals("D13438", m.getColor().getVal());
		assertTrue(m.getStrike().isVal());
		assertNull(m.getU());

		// inserted by one author and deleted by the next: struck, in the deleter's ink
		p = p("<w:pPr><w:rPr><w:ins w:id=\"2\" w:author=\"Rev One\"/><w:del w:id=\"3\" w:author=\"Rev Two\"/></w:rPr></w:pPr>"
				+ r("a"));
		RevisionsAsRuns.process(p, byAuthor(false));
		assertEquals("0078D4", p.getPPr().getRPr().getColor().getVal());
		assertTrue(p.getPPr().getRPr().getStrike().isVal());

		// moved away: green, struck through twice
		p = p(mark("moveFrom", "Rev Two") + rev("moveFrom", "Rev Two", r("a")));
		RevisionsAsRuns.process(p, byAuthor(false));
		assertEquals("2C6234", p.getPPr().getRPr().getColor().getVal());
		assertTrue(p.getPPr().getRPr().getDstrike().isVal());

		// with the fixed colours, as its runs are
		p = p(mark("ins", "Rev Two") + r("a"));
		RevisionsAsRuns.process(p, null);
		assertEquals(RevisionsAsRuns.INSERTED_COLOR, p.getPPr().getRPr().getColor().getVal());

		// a mark with no revision keeps its own look
		p = p("<w:pPr><w:rPr><w:b/></w:rPr></w:pPr>" + rev("ins", "Rev One", r("a")));
		RevisionsAsRuns.process(p, byAuthor(false));
		assertNull(p.getPPr().getRPr().getColor());
		assertNull(p.getPPr().getRPr().getU());
	}

	/**
	 * A live page field in a revision is drawn in its own look, the text around it in the revision's (probe
	 * pagecount-in-revision, Word for Mac and Windows alike; the neurotic bench's Word for Mac PDFs, 5569dce1b1's
	 * inserted footer "Page - 1 -", its "1" black and not underlined): the field's runs aren't marked, and where the
	 * conversion resolves formatting, their colour and lines are stated, so the number doesn't take the ink of the
	 * run around it.  Inserted, not underlined; deleted (in a header or footer, where Word computes it), struck through
	 * in its own colour; a run's own colour kept.  A deleted one Word doesn't compute is deleted text.
	 */
	@Test
	public void aPageFieldInARevisionKeepsItsOwnLook() throws Exception {
		WordprocessingMLPackage pkg = pkg("<w:p>" + rev("ins", "Rev One", r("Page ") + fieldBegin("PAGE", false) + r("1")
				+ FIELD_END + r(" -")) + "</w:p><w:p>" + rev("del", "Rev One", fieldBegin("PAGE", true) + rDel("2")
				+ FIELD_END) + "</w:p><w:p>" + rev("ins", "Rev One", fieldBegin("DATE", false) + r("today") + FIELD_END)
				+ "</w:p><w:p>" + rev("ins", "Rev One", fieldBegin("NUMPAGES", false) + r("5") + FIELD_END)
				+ "</w:p><w:p>" + rev("del", "Rev One", fieldBegin("NUMPAGES", true)
						+ "<w:r><w:rPr><w:color w:val=\"00B050\"/></w:rPr><w:delText>5</w:delText></w:r>" + FIELD_END)
				+ "</w:p><w:p>" + rev("del", "Rev One", fieldBegin("SECTIONPAGES", true) + rDel("66") + FIELD_END)
				+ "</w:p><w:p>" + rev("del", "Rev One", fieldBegin("PAGE", true) + rDel("77") + FIELD_END) + "</w:p>");
		Set<String> f = features(ConversionFeatures.DEFAULT_PDF_FEATURES);
		f.add(ConversionFeatures.PP_FO_REVISIONS_BY_AUTHOR);
		RevisionsAsRuns.Options o = RevisionsAsRuns.Options.of(f, pkg);
		assertNotNull(o.resolver);
		List<Object> body = pkg.getMainDocumentPart().getContent();

		P inserted = (P) body.get(0);
		RevisionsAsRuns.process(inserted, o);
		List<Object> c = inserted.getContent();
		assertEquals("Page ", "D13438", run(c.get(0)).getRPr().getColor().getVal());
		for (int i = 1; i <= 5; i++) {
			org.docx4j.wml.RPr rPr = run(c.get(i)).getRPr();
			assertEquals("the field's run " + i, "auto", rPr.getColor().getVal());
			assertEquals(UnderlineEnumeration.NONE, rPr.getU().getVal());
			assertFalse(rPr.getStrike().isVal());
		}
		assertEquals(" -", "D13438", run(c.get(6)).getRPr().getColor().getVal());

		// deleted in a footer: its own colour, struck through
		P deleted = (P) body.get(1);
		RevisionsAsRuns.process(deleted, o, true);
		org.docx4j.wml.RPr result = run(deleted.getContent().get(3)).getRPr();
		assertEquals("auto", result.getColor().getVal());
		assertTrue("struck", result.getStrike().isVal());
		assertEquals(UnderlineEnumeration.NONE, result.getU().getVal());

		// another field in a revision is the revision's
		P date = (P) body.get(2);
		RevisionsAsRuns.process(date, o);
		assertEquals("D13438", run(date.getContent().get(3)).getRPr().getColor().getVal());

		// NUMPAGES inserted: its own look, anywhere
		P numpages = (P) body.get(3);
		RevisionsAsRuns.process(numpages, o, false);
		result = run(numpages.getContent().get(3)).getRPr();
		assertEquals("auto", result.getColor().getVal());
		assertEquals(UnderlineEnumeration.NONE, result.getU().getVal());

		// a green NUMPAGES deleted in a footer: green, struck
		P green = (P) body.get(4);
		RevisionsAsRuns.process(green, o, true);
		result = run(green.getContent().get(3)).getRPr();
		assertEquals("00B050", result.getColor().getVal());
		assertTrue(result.getStrike().isVal());

		// a deleted SECTIONPAGES, even in a footer, and a deleted PAGE in the body: deleted text, in the ink
		P section = (P) body.get(5);
		RevisionsAsRuns.process(section, o, true);
		P bodyPage = (P) body.get(6);
		RevisionsAsRuns.process(bodyPage, o, false);
		for (P q : new P[] { section, bodyPage }) {
			result = run(q.getContent().get(3)).getRPr();
			assertEquals("D13438", result.getColor().getVal());
			assertTrue(result.getStrike().isVal());
		}
	}

	@Test
	public void withNoOptionsAMoveIsUnmarkedAndTheColoursAreFixed() throws Exception {
		P p = p(rev("ins", "Rev One", r("a")) + rev("moveFrom", "Rev Two", r("d")));
		assertEquals(2, RevisionsAsRuns.process(p, null));
		assertEquals(2, p.getContent().size());
		assertEquals(RevisionsAsRuns.INSERTED_COLOR, run(p.getContent().get(0)).getRPr().getColor().getVal());
		assertNull(run(p.getContent().get(1)).getRPr());
	}

	/** A marker's raw id (a w:bookmarkEnd's), or -1. */
	private static int raw(Object o) {
		return RevisionsAsRuns.isMarker(o) ? ((org.docx4j.wml.CTMarkupRange) XmlUtils.unwrap(o)).getId().intValue() : -1;
	}

	/** The range a marker belongs to (its base and number), or -1: a range's start has an even raw id, its end the
	 *  next odd one. */
	private static int id(Object o) {
		int raw = raw(o);
		if (raw < 0) return -1;
		int base = raw >= RevisionsAsRuns.PARAGRAPH_MARKER_ID_BASE ? RevisionsAsRuns.PARAGRAPH_MARKER_ID_BASE
				: RevisionsAsRuns.MARKER_ID_BASE;
		return base + (raw - base) / 2;
	}

	private static boolean isStart(Object o) {
		return raw(o) >= 0 && raw(o) % 2 == 0;
	}

	private static boolean isEnd(Object o) {
		return raw(o) >= 0 && raw(o) % 2 == 1;
	}

	/** Each change between a start and an end marker, the paragraph between its own; the colours as without. */
	@Test
	public void markedEachChangeStandsBetweenMarkersAndSoDoesItsParagraph() throws Exception {
		RevisionsAsRuns.Options o = new RevisionsAsRuns.Options();
		o.markers = true;
		P p = p(r("a ") + rev("ins", "Rev One", r("b")) + r(" c ") + rev("del", "Rev One", rDel("d")) + r("."));
		assertEquals(2, RevisionsAsRuns.process(p, o));
		List<Object> c = p.getContent();
		assertEquals(11, c.size());
		int para = RevisionsAsRuns.PARAGRAPH_MARKER_ID_BASE, first = RevisionsAsRuns.MARKER_ID_BASE;
		assertTrue(isStart(c.get(0)));
		assertEquals(para, id(c.get(0)));
		assertTrue(isEnd(c.get(10)));
		assertEquals(para, id(c.get(10)));
		assertTrue(isStart(c.get(2)));
		assertEquals(first, id(c.get(2)));
		assertEquals(RevisionsAsRuns.INSERTED_COLOR, run(c.get(3)).getRPr().getColor().getVal());
		assertTrue(isEnd(c.get(4)));
		assertEquals(first, id(c.get(4)));
		assertEquals(first + 1, id(c.get(6)));
		assertEquals(first + 1, id(c.get(8)));

		// a paragraph with no change takes none
		p = p(r("plain"));
		RevisionsAsRuns.process(p, o);
		assertEquals(1, p.getContent().size());
	}

	/** A revised paragraph mark is marked at the paragraph's end, before a page break that closes it. */
	@Test
	public void aRevisedParagraphMarkIsMarkedAtTheEndOfItsText() throws Exception {
		RevisionsAsRuns.Options o = new RevisionsAsRuns.Options();
		o.markers = true;
		P p = p("<w:pPr><w:rPr><w:del w:id=\"1\" w:author=\"Rev One\" w:date=\"2026-12-14T00:00:00Z\"/></w:rPr></w:pPr>" + r("text")
				+ "<w:r><w:br w:type=\"page\"/></w:r>");
		assertEquals(0, RevisionsAsRuns.process(p, o));
		List<Object> c = p.getContent();
		assertEquals(5, c.size());
		assertEquals(RevisionsAsRuns.PARAGRAPH_MARKER_ID_BASE, id(c.get(0)));
		assertTrue(XmlUtils.unwrap(c.get(1)) instanceof R);
		assertEquals("the mark's own marker", RevisionsAsRuns.MARKER_ID_BASE, id(c.get(2)));
		assertEquals(RevisionsAsRuns.PARAGRAPH_MARKER_ID_BASE, id(c.get(3)));
		assertTrue("the break last", XmlUtils.unwrap(c.get(4)) instanceof R);
	}

	/** Word for Mac draws a bar beside a formatting change; Word for Windows doesn't (gold-n11's lone-format). */
	@Test
	public void aFormattingChangeIsMarkedForWordForMacOnly() throws Exception {
		String bold = "<w:r><w:rPr><w:b/><w:rPrChange w:id=\"1\" w:author=\"Rev One\" w:date=\"2026-12-14T00:00:00Z\"><w:rPr/></w:rPrChange>"
				+ "</w:rPr><w:t>bold</w:t></w:r>";
		RevisionsAsRuns.Options o = new RevisionsAsRuns.Options();
		o.markers = true;
		P p = p(r("a ") + bold);
		RevisionsAsRuns.process(p, o);
		assertEquals(2, p.getContent().size());
		o.formattingMarkers = true;
		RevisionsAsRuns.process(p, o);
		assertEquals(6, p.getContent().size());
		assertEquals(RevisionsAsRuns.MARKER_ID_BASE, id(p.getContent().get(2)));
		assertEquals(RevisionsAsRuns.MARKER_ID_BASE, id(p.getContent().get(4)));
	}

	/** The features the FO exporter adds reach the step; without them it runs as it did. */
	@Test
	public void theFeaturesAskForTheOptions() throws Exception {
		WordprocessingMLPackage pkg = pkg("<w:p>" + rev("ins", "Rev One", r("a")) + "</w:p>");
		Set<String> features = new HashSet<String>(Arrays.asList(ConversionFeatures.DEFAULT_PDF_FEATURES));
		assertNull(RevisionsAsRuns.Options.of(features, pkg));
		features.add(ConversionFeatures.PP_FO_REVISIONS_BY_AUTHOR);
		RevisionsAsRuns.Options o = RevisionsAsRuns.Options.of(features, pkg);
		assertNotNull(o.inks);
		assertFalse(o.markers);
		assertEquals("a lone author takes the first ink", "D13438", o.inks.hex("Rev One"));
		features.add(ConversionFeatures.PP_FO_CHANGE_BAR_MARKERS);
		features.add(ConversionFeatures.PP_FO_REVISIONS_AS_WORD_FOR_MAC);
		o = RevisionsAsRuns.Options.of(features, pkg);
		assertTrue(o.markers && o.formattingMarkers);
		assertFalse("the Mac draws moves green too (the neurotic bench's Word for Mac PDFs)", o.movesInAuthorInk);
	}

	/**
	 * No marker is left alone beyond a break: an insertion holding its paragraph's closing page break has its end
	 * marker before the break, and one opening the paragraph with a break its start marker after it (gate x766: the
	 * break's step made a marker after the break a block of its own, a page more in two ndb documents).
	 */
	@Test
	public void markersStayOnTheTextsSideOfAClosingOrOpeningBreak() throws Exception {
		String br = "<w:r><w:br w:type=\"page\"/></w:r>";
		RevisionsAsRuns.Options o = new RevisionsAsRuns.Options();
		o.markers = true;
		P p = p(r("kept ") + rev("ins", "Rev One", r("inserted") + br));
		RevisionsAsRuns.process(p, o);
		List<Object> c = p.getContent();
		assertTrue("the break last: " + XmlUtils.marshaltoString(p, true), XmlUtils.unwrap(c.get(c.size() - 1)) instanceof R);
		assertTrue(id(c.get(c.size() - 2)) >= RevisionsAsRuns.MARKER_ID_BASE);
		assertEquals(7, c.size());

		// a paragraph that is only its break, the break inserted: every marker before the break
		p = p(rev("ins", "Rev One", br));
		RevisionsAsRuns.process(p, o);
		c = p.getContent();
		assertEquals(5, c.size());
		for (int i = 0; i < 4; i++) assertTrue(id(c.get(i)) >= RevisionsAsRuns.MARKER_ID_BASE);
		assertTrue(XmlUtils.unwrap(c.get(4)) instanceof R);

		// an inserted break opening the paragraph: the markers that would precede it follow it
		p = p(rev("ins", "Rev One", br) + r("text after"));
		RevisionsAsRuns.process(p, o);
		c = p.getContent();
		assertTrue("the break first: " + XmlUtils.marshaltoString(p, true), XmlUtils.unwrap(c.get(0)) instanceof R);
		assertTrue(XmlUtils.unwrap(c.get(c.size() - 2)) instanceof R);
	}
}
