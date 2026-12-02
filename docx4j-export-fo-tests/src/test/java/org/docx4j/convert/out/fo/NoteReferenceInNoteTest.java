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
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;

import org.docx4j.Docx4J;
import org.docx4j.TextUtils;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.jaxb.Context;
import org.docx4j.model.fields.FieldUpdater;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.utils.BoundedRun;
import org.docx4j.wml.CTEndnotes;
import org.docx4j.wml.CTFootnotes;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.NodeList;

/**
 * A reference to a footnote or an endnote inside a note's body is written as nothing, as Word draws it (Word
 * 16.0.20326, measured): no mark, no note, and no number used.  The body's references are numbered as if it weren't
 * there, and a note referenced only from a note is never drawn.  So a note which refers to itself, two which refer
 * to each other, and a long chain of notes each referring to the next are each one footnote, on the visitor's route
 * and the stylesheet's.
 *
 * <p>Each document is built here.  The conversions run on a thread with the JVM's default stack and a time limit
 * ({@link BoundedRun}).</p>
 */
public class NoteReferenceInNoteTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static final int[] BOTH = { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static String route(int flags) {
		return flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT" : "visitor";
	}

	private static String footnoteReference(int id) {
		return "<w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:footnoteReference w:id=\"" + id + "\"/></w:r>";
	}

	private static String endnoteReference(int id) {
		return "<w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:endnoteReference w:id=\"" + id + "\"/></w:r>";
	}

	/** A note of this id: its own number, its text, and what else its paragraph holds (a reference, say) */
	private static String note(String element, int id, String text, String more) {
		return "<w:" + element + " w:id=\"" + id + "\"><w:p>"
				+ "<w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:" + element + "Ref/></w:r>"
				+ "<w:r><w:t xml:space=\"preserve\"> " + text + "</w:t></w:r>" + more + "</w:p></w:" + element + ">";
	}

	private static String separators(String element) {
		return "<w:" + element + " w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r></w:p></w:" + element + ">"
				+ "<w:" + element + " w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:"
				+ element + ">";
	}

	/** A document of these body paragraphs, footnotes and (where not null) endnotes */
	private static WordprocessingMLPackage pkg(String body, String footnotes, String endnotes) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		FootnotesPart fp = new FootnotesPart();
		fp.setJaxbElement((CTFootnotes) XmlUtils.unmarshalString("<w:footnotes " + W + ">" + separators("footnote")
				+ footnotes + "</w:footnotes>", Context.jc, CTFootnotes.class));
		pkg.getMainDocumentPart().addTargetPart(fp);
		if (endnotes != null) {
			EndnotesPart ep = new EndnotesPart();
			ep.setJaxbElement((CTEndnotes) XmlUtils.unmarshalString("<w:endnotes " + W + ">" + separators("endnote")
					+ endnotes + "</w:endnotes>", Context.jc, CTEndnotes.class));
			pkg.getMainDocumentPart().addTargetPart(ep);
		}
		return pkg;
	}

	private static String para(String text, String more) {
		return "<w:p><w:r><w:t>" + text + "</w:t></w:r>" + more + "</w:p>";
	}

	/** The FO of the document, made on a 1 MB thread, in time */
	private static org.w3c.dom.Document fo(final WordprocessingMLPackage pkg, final int flags) throws Exception {
		byte[] fo = BoundedRun.completes("toFO, " + route(flags), () -> {
			FOSettings settings = Docx4J.createFOSettings();
			settings.setWmlPackage(pkg);
			settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toFO(settings, out, flags);
			return out.toByteArray();
		}, 120_000);
		return XmlUtils.getNewDocumentBuilder().parse(new java.io.ByteArrayInputStream(fo));
	}

	private static NodeList nodes(org.w3c.dom.Document doc, String xpath) throws Exception {
		XPath xp = XPathFactory.newInstance().newXPath();
		xp.setNamespaceContext(new javax.xml.namespace.NamespaceContext() {
			public String getNamespaceURI(String prefix) { return "fo".equals(prefix) ? "http://www.w3.org/1999/XSL/Format" : null; }
			public String getPrefix(String uri) { return null; }
			public java.util.Iterator<String> getPrefixes(String uri) { return null; }
		});
		return (NodeList) xp.evaluate(xpath, doc, XPathConstants.NODESET);
	}

	private static List<String> texts(org.w3c.dom.Document doc, String xpath) throws Exception {
		List<String> out = new ArrayList<String>();
		NodeList found = nodes(doc, xpath);
		for (int i = 0; i < found.getLength(); i++) out.add(found.item(i).getTextContent().trim());
		return out;
	}

	/** The marks of the footnotes at their references, in document order */
	private static List<String> marks(org.w3c.dom.Document doc) throws Exception {
		return texts(doc, "//fo:footnote/fo:inline");
	}

	/** The footnotes' bodies, each as its text: its number, then what it says */
	private static List<String> bodies(org.w3c.dom.Document doc) throws Exception {
		return texts(doc, "//fo:footnote/fo:footnote-body");
	}

	private static void assertNoFootnoteInAFootnote(String route, org.w3c.dom.Document doc) throws Exception {
		assertEquals(route + ": no footnote inside a footnote", 0, nodes(doc, "//fo:footnote//fo:footnote").getLength());
	}

	// ------------------------------------------------------------------ a note which refers to itself

	@Test
	public void aFootnoteWhichRefersToItselfIsOneFootnote() throws Exception {
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = fo(pkg(para("BODY", footnoteReference(1)),
					note("footnote", 1, "SELF", footnoteReference(1)), null), flags);
			assertNoFootnoteInAFootnote(route(flags), doc);
			assertEquals(route(flags), Collections.singletonList("1"), marks(doc));
			assertEquals(route(flags), Collections.singletonList("1 SELF"), bodies(doc));
		}
	}

	/** FOP lays the same document out: a PDF */
	@Test
	public void aFootnoteWhichRefersToItselfIsLaidOut() throws Exception {
		final WordprocessingMLPackage pkg = pkg(para("BODY", footnoteReference(1)),
				note("footnote", 1, "SELF", footnoteReference(1)), null);
		byte[] pdf = BoundedRun.completes("toPDF", () -> {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toPDF(pkg, out);
			return out.toByteArray();
		}, 120_000);
		assertTrue("a PDF, " + pdf.length + " bytes", pdf.length > 4 && pdf[0] == '%' && pdf[1] == 'P');
	}

	// ------------------------------------------------------------------ two which refer to each other

	/** Note 1 refers to note 2, and note 2 to note 1: note 1 at its reference in the body, note 2 not drawn */
	@Test
	public void twoFootnotesWhichReferToEachOtherAreOneFootnote() throws Exception {
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = fo(pkg(para("BODY", footnoteReference(1)),
					note("footnote", 1, "ONE", footnoteReference(2)) + note("footnote", 2, "TWO", footnoteReference(1)),
					null), flags);
			assertNoFootnoteInAFootnote(route(flags), doc);
			assertEquals(route(flags), Collections.singletonList("1"), marks(doc));
			assertEquals(route(flags), Collections.singletonList("1 ONE"), bodies(doc));
			assertFalse(route(flags), doc.getDocumentElement().getTextContent().contains("TWO"));
		}
	}

	// ------------------------------------------------------------------ the numbers

	/**
	 * The body refers to notes 1 and 3, and note 1 to note 2: the body's notes are numbered 1 and 2, and note 2,
	 * referred to only from a note, is not drawn and takes no number.
	 */
	@Test
	public void aReferenceInANoteUsesNoNumber() throws Exception {
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = fo(pkg(para("FIRST", footnoteReference(1)) + para("SECOND", footnoteReference(3)),
					note("footnote", 1, "ONE", footnoteReference(2)) + note("footnote", 2, "TWO", "")
					+ note("footnote", 3, "THREE", ""), null), flags);
			assertNoFootnoteInAFootnote(route(flags), doc);
			assertEquals(route(flags), java.util.Arrays.asList("1", "2"), marks(doc));
			assertEquals(route(flags), java.util.Arrays.asList("1 ONE", "2 THREE"), bodies(doc));
			assertFalse(route(flags), doc.getDocumentElement().getTextContent().contains("TWO"));
		}
	}

	// ------------------------------------------------------------------ a chain

	/** Fifty notes, each referring to the next: the first, at its reference in the body, and no other */
	@Test
	public void aChainOfFootnotesIsItsFirst() throws Exception {
		StringBuilder notes = new StringBuilder();
		for (int i = 1; i <= 50; i++) {
			notes.append(note("footnote", i, "LINK" + i + ".", i < 50 ? footnoteReference(i + 1) : ""));
		}
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = fo(pkg(para("BODY", footnoteReference(1)), notes.toString(), null), flags);
			assertNoFootnoteInAFootnote(route(flags), doc);
			assertEquals(route(flags), Collections.singletonList("1"), marks(doc));
			assertEquals(route(flags), Collections.singletonList("1 LINK1."), bodies(doc));
			assertFalse(route(flags), doc.getDocumentElement().getTextContent().contains("LINK2."));
		}
	}

	// ------------------------------------------------------------------ endnotes

	/**
	 * An endnote reference in a footnote, and a footnote reference in an endnote: nothing for either.  The body's
	 * endnote references are numbered 1 and 2 (the footnote's would have been 2), and the endnotes at the end hold
	 * no footnote.
	 */
	@Test
	public void referencesAcrossFootnotesAndEndnotesAreNothingToo() throws Exception {
		for (int flags : BOTH) {
			String body = para("FIRST", endnoteReference(1)) + para("NOTED", footnoteReference(1))
					+ para("LAST", endnoteReference(3));
			String footnotes = note("footnote", 1, "FOOT", endnoteReference(2)) + note("footnote", 2, "FOOT-FROM-END", "");
			String endnotes = note("endnote", 1, "END-ONE", footnoteReference(2)) + note("endnote", 2, "END-TWO", "")
					+ note("endnote", 3, "END-THREE", "");
			org.w3c.dom.Document doc = fo(pkg(body, footnotes, endnotes), flags);

			assertNoFootnoteInAFootnote(route(flags), doc);
			assertEquals(route(flags), Collections.singletonList("1"), marks(doc));
			assertEquals(route(flags), Collections.singletonList("1 FOOT"), bodies(doc));
			String all = doc.getDocumentElement().getTextContent().replaceAll("\\s+", " ");
			assertFalse(route(flags) + ": " + all, all.contains("FOOT-FROM-END"));
			// the endnote references in the body: 1 after FIRST, 2 after LAST
			assertTrue(route(flags) + ": " + all, all.contains("FIRST1") && all.contains("LAST2"));
			assertTrue(route(flags) + ": " + all, all.contains("END-ONE") && all.contains("END-THREE"));
		}
	}

	// ------------------------------------------------------------------ a field update which lays the document out

	/**
	 * An INDEX field takes its page numbers from a layout of the document, which holds a footnote referring to
	 * itself: the index is made, with its entry's page.
	 */
	@Test
	public void anIndexIsMadeOfADocumentWhoseFootnoteRefersToItself() throws Exception {
		String xe = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> XE \"Quince\" </w:instrText></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
		String index = "<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> INDEX </w:instrText></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>STALE</w:t></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>";
		final WordprocessingMLPackage pkg = pkg(para("BODY", xe + footnoteReference(1)) + index,
				note("footnote", 1, "SELF", footnoteReference(1)), null);
		BoundedRun.completes("FieldUpdater.update", () -> {
			new FieldUpdater(pkg).update(false);
			return null;
		}, 120_000);
		String text = TextUtils.getText(pkg.getMainDocumentPart().getContents()).replaceAll("\\s+", " ");
		assertFalse(text, text.contains("STALE"));
		assertTrue(text, text.contains("Quince, 1") || text.contains("Quince 1"));
	}
}
