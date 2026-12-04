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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.transform.stream.StreamResult;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart.AddPartBehaviour;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.Body;
import org.docx4j.wml.Document;
import org.junit.Test;

/**
 * What Word needs of docx4j-diffx's redline, from neurotic_docx_bench's 100 compared pairs (2 December 2026: Word
 * for Mac refused 87 of docx4j's 92 outputs, and 8 compares failed).  Each case is one of the causes found there.
 */
public class RedlineWordValidityTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
			+ " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""
			+ " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\""
			+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
			+ " xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\""
			+ " xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\""
			+ " xmlns:w10=\"urn:schemas-microsoft-com:office:word\""
			+ " xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\"";

	private static Body body(String content) throws Exception {
		return ((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>" + content + "</w:body></w:document>")).getBody();
	}

	/**
	 * A deleted paragraph's border keeps its w:space (the gap between border and text): diffx gives a deleted
	 * element's attributes in its own namespace, a text element's xml:space as "space" too, and until 17.3.8 every
	 * deleted attribute of that name was written xml:space, so a deleted border's w:space="1" became xml:space="1"
	 * and rejecting the changes lost it.  A deleted w:t's xml:space is still that, and its leading space is kept.
	 */
	@Test public void aDeletedBordersSpaceIsNotXmlSpace() throws Exception {
		String border = "<w:pPr><w:pBdr><w:top w:val=\"single\" w:sz=\"4\" w:space=\"1\" w:color=\"auto\"/></w:pBdr></w:pPr>";
		String same = "<w:p><w:r><w:t>The same in both documents.</w:t></w:r></w:p>";
		Body older = body(same + "<w:p>" + border + "<w:r><w:t xml:space=\"preserve\"> A bordered paragraph, to be deleted.</w:t></w:r></w:p>" + same.replace("The same", "Also the same"));
		Body newer = body(same + same.replace("The same", "Also the same"));
		String out = diff(newer, older);
		assertTrue(out, out.contains("<w:rPr>") && out.matches("(?s).*<w:top [^>]*w:space=\"1\".*"));
		assertFalse(out, out.contains("xml:space=\"1\""));
		assertTrue(out, out.matches("(?s).*<w:delText xml:space=\"preserve\"> A bordered paragraph, to be deleted\\.</w:delText>.*"));
		// and where the paragraph stays and only its border goes: the older's border is recorded whole
		Body kept = body(same + "<w:p><w:r><w:t xml:space=\"preserve\"> A bordered paragraph, to be deleted.</w:t></w:r></w:p>" + same.replace("The same", "Also the same"));
		String changed = diff(kept, older);
		assertTrue(changed, changed.matches("(?s).*<w:pPrChange .*<w:top [^>]*w:space=\"1\".*</w:pPrChange>.*"));
		assertFalse(changed, changed.contains("xml:space=\"1\""));
	}

	private static String diff(Body newer, Body older) {
		return diff(new Differencer(), newer, older, null, null);
	}

	private static String diff(Differencer d, Body newer, Body older, RelationshipsPart relsNewer, RelationshipsPart relsOlder) {
		d.setRelsDiffIdentifier("X");
		StringWriter sw = new StringWriter();
		d.diff(newer, older, new StreamResult(sw), "A", Calendar.getInstance(), relsNewer, relsOlder);
		return sw.toString();
	}

	private static List<String> all(String s, String regex) {
		List<String> out = new ArrayList<>();
		Matcher m = Pattern.compile(regex, Pattern.DOTALL).matcher(s);
		while (m.find()) out.add(m.groupCount() > 0 ? m.group(1) : m.group());
		return out;
	}

	/** Every w:del's content, as written */
	private static List<String> deletions(String out) {
		return all(out, "<w:del [^>]*[^/>]>(.*?)</w:del>"); // (not a paragraph mark's own <w:del/>)
	}

	/**
	 * A run deleted whole: its text is w:delText.  Until 17.3.8 it was w:t (a run deleted in part was right), and
	 * every one of Word's 87 refusals had a w:t in a w:del.
	 */
	@Test public void aRunDeletedWholeIsDelText() throws Exception {
		String out = diff(body("<w:p><w:r><w:t xml:space=\"preserve\">Kept </w:t></w:r></w:p>"),
				body("<w:p><w:r><w:t xml:space=\"preserve\">Kept </w:t></w:r><w:r><w:rPr><w:b/></w:rPr><w:t>gone</w:t></w:r></w:p>"));
		List<String> dels = deletions(out);
		assertFalse(out, dels.isEmpty());
		for (String d : dels) assertFalse(out, d.contains("<w:t"));
		assertTrue(out, out.contains(">gone</w:delText>"));
		assertTrue(out, out.contains(">Kept </w:t>"));
	}

	/** A paragraph deleted whole: the same */
	@Test public void aParagraphDeletedWholeIsDelText() throws Exception {
		String out = diff(body("<w:p><w:r><w:t>One</w:t></w:r></w:p>"),
				body("<w:p><w:r><w:t>One</w:t></w:r></w:p><w:p><w:r><w:t>Two words</w:t></w:r></w:p>"));
		for (String d : deletions(out)) assertFalse(out, d.contains("<w:t"));
		assertTrue(out, out.contains("</w:delText>"));
		assertFalse(out, out.contains("<w:delText/>") || out.contains("<w:delText></w:delText>"));
	}

	/**
	 * The documents' own tracked changes are accepted before they are compared, as Word compares: no revision of
	 * diffx's is written inside one of the input's, and no revision id repeats.
	 */
	@Test public void theInputsTrackedChangesAreAccepted() throws Exception {
		String ins = "<w:ins w:id=\"1\" w:author=\"B\"><w:r><w:t>added</w:t></w:r></w:ins>";
		String del = "<w:del w:id=\"2\" w:author=\"B\"><w:r><w:delText>removed</w:delText></w:r></w:del>";
		Body newer = body("<w:p><w:r><w:t xml:space=\"preserve\">Base </w:t></w:r>" + ins + del + "<w:r><w:t xml:space=\"preserve\"> new tail</w:t></w:r></w:p>");
		Body older = body("<w:p><w:r><w:t xml:space=\"preserve\">Base </w:t></w:r>" + del.replace("\"2\"", "\"1\"") + "</w:p>");
		String out = diff(newer, older);
		assertFalse(out, out.contains("w:author=\"B\""));
		assertFalse(out, out.contains(">removed<"));
		assertTrue(out, out.contains(">added new tail<")); // (one run: adjacent runs of equal formatting are merged, CR-096 phase 5)
		for (String d : deletions(out)) assertFalse(out, d.contains("<w:ins ") || d.contains("<w:del "));
		for (String i : all(out, "<w:ins [^>]*>(.*?)</w:ins>")) assertFalse(out, i.contains("<w:ins ") || i.contains("<w:del "));
		List<String> ids = all(out, "<w:(?:ins|del) w:id=\"(\\d+)\"");
		assertEquals(out, ids.size(), new HashSet<>(ids).size());
	}

	/** A deleted mc:AlternateContent keeps its mc:Choice's Requires (mandatory: Word refuses a Choice without it) */
	@Test public void aDeletedChoiceKeepsRequires() throws Exception {
		String ac = "<mc:AlternateContent><mc:Choice Requires=\"w14\"><w:p><w:r><w:t>CHOICE</w:t></w:r></w:p></mc:Choice>"
				+ "<mc:Fallback><w:p><w:r><w:t>FALLBACK</w:t></w:r></w:p></mc:Fallback></mc:AlternateContent>";
		String out = diff(body("<w:p><w:r><w:t>same</w:t></w:r></w:p>"), body("<w:p><w:r><w:t>same</w:t></w:r></w:p>" + ac));
		assertTrue(out, out.contains("<mc:Choice Requires=\"w14\""));
	}

	/** A deleted table row's cells hold no inserted run (Word refused such tables) */
	@Test public void aDeletedRowHoldsNoInsertion() throws Exception {
		String row1 = "<w:tr><w:tc><w:p><w:r><w:t>r1</w:t></w:r></w:p></w:tc></w:tr>";
		String older = "<w:tbl><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid>" + row1
				+ "<w:tr><w:tc><w:p><w:r><w:t>alpha beta</w:t></w:r></w:p></w:tc></w:tr></w:tbl>";
		String newer = "<w:tbl><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid>" + row1 + "</w:tbl>"
				+ "<w:p><w:r><w:t>alpha gamma</w:t></w:r></w:p>";
		String out = diff(body(newer), body(older));
		for (String tr : all(out, "<w:tr[ >].*?</w:tr>")) {
			if (tr.contains("<w:trPr><w:del") || tr.matches("(?s).*<w:trPr>\\s*<w:del .*")) {
				assertFalse(out, tr.contains("<w:ins"));
			}
		}
	}

	/** paraIds and textIds at or over 0x80000000, which Word reports as unreadable, are not carried into the redline */
	@Test public void anOutOfRangeParaIdIsDropped() throws Exception {
		String p = "<w:p w14:paraId=\"80000001\" w14:textId=\"FFFFFFFE\"><w:r><w:t>words</w:t></w:r></w:p>";
		String out = diff(body(p.replace("words", "words more")), body(p));
		for (String id : all(out, "w14:(?:paraId|textId)=\"([0-9A-Fa-f]+)\"")) {
			assertTrue(out, Long.parseLong(id, 16) < 0x80000000L);
		}
	}

	private static Relationship link(WordprocessingMLPackage pkg, String id, String url) {
		Relationship r = new org.docx4j.relationships.ObjectFactory().createRelationship();
		r.setId(id);
		r.setType(Namespaces.HYPERLINK);
		r.setTarget(url);
		r.setTargetMode("External");
		pkg.getMainDocumentPart().getRelationshipsPart().getRelationships().getRelationship().add(r);
		return r;
	}

	private static String hyperlink(String rid, String text) {
		return "<w:hyperlink r:id=\"" + rid + "\"><w:r><w:t>" + text + "</w:t></w:r></w:hyperlink>";
	}

	private static String diffLinks(Differencer d, String newer, String older) throws Exception {
		WordprocessingMLPackage n = WordprocessingMLPackage.createPackage(), o = WordprocessingMLPackage.createPackage();
		link(n, "rIdN", "http://newer.example/");
		link(o, "rIdO", "http://older.example/");
		return diff(d, body(newer), body(older), n.getMainDocumentPart().getRelationshipsPart(), o.getMainDocumentPart().getRelationshipsPart());
	}

	/** The one composed relationship, and the r:id the output's one hyperlink names */
	private static Relationship onlyComposed(Differencer d, String out) {
		assertEquals(out, 1, d.getComposedRels().size());
		Relationship r = d.getComposedRels().keySet().iterator().next();
		assertEquals(out, r.getId(), all(out, "<w:hyperlink [^>]*r:id=\"([^\"]*)\"").get(0));
		return r;
	}

	/** A hyperlink only in the newer document: its relationship from the newer's */
	@Test public void aNewerLinksRelationshipIsTheNewers() throws Exception {
		Differencer d = new Differencer();
		String out = diffLinks(d, "<w:p><w:r><w:t>one</w:t></w:r></w:p><w:p>" + hyperlink("rIdN", "only new") + "</w:p>", "<w:p><w:r><w:t>one</w:t></w:r></w:p>");
		assertEquals("http://newer.example/", onlyComposed(d, out).getTarget());
	}

	/** A hyperlink only in the older document: its relationship from the older's */
	@Test public void anOlderLinksRelationshipIsTheOlders() throws Exception {
		Differencer d = new Differencer();
		String out = diffLinks(d, "<w:p><w:r><w:t>one</w:t></w:r></w:p>", "<w:p><w:r><w:t>one</w:t></w:r></w:p><w:p>" + hyperlink("rIdO", "only old") + "</w:p>");
		assertEquals("http://older.example/", onlyComposed(d, out).getTarget());
	}

	private static String words(String prefix, int n) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < n; i++) sb.append(prefix).append(i).append(' ');
		return sb.toString();
	}

	/**
	 * A changed range too large to diff (5,000 tokens or more, here 3,000 words a side) is written whole: the newer's
	 * content inserted, the older's deleted, a link in each from its own document.  Until 17.3.8 the two were swapped:
	 * the newer document's text showed as deleted, and its hyperlinks were looked up in the older's relationships (in
	 * the bench's 68526de79b, the older's theme was copied in, and the save failed).
	 */
	@Test public void aLargeChangedRangeIsTheRightWayRound() throws Exception {
		String same = "<w:p><w:r><w:t>same one</w:t></w:r></w:p><w:p><w:r><w:t>same two</w:t></w:r></w:p>";
		String end = "<w:p><w:r><w:t>the end</w:t></w:r></w:p>";
		Differencer d = new Differencer();
		String out = diffLinks(d,
				same + "<w:p><w:r><w:t>" + words("new", 3000) + "</w:t></w:r>" + hyperlink("rIdN", "newlink") + "</w:p>" + end,
				same + "<w:p><w:r><w:t>" + words("old", 3000) + "</w:t></w:r>" + hyperlink("rIdO", "oldlink") + "</w:p>" + end);
		for (String del : deletions(out)) assertFalse(del.substring(0, Math.min(200, del.length())), del.contains("new7 "));
		boolean newInserted = false, oldDeleted = false;
		for (String ins : all(out, "<w:ins [^>]*>(.*?)</w:ins>")) newInserted |= ins.contains("new7 ");
		for (String del : deletions(out)) oldDeleted |= del.contains("old7 ");
		assertTrue("the newer's words inserted", newInserted);
		assertTrue("the older's words deleted", oldDeleted);
		for (Relationship r : d.getComposedRels().keySet()) {
			String text = textOfLink(out, r.getId());
			assertNotNull(r.getId(), text);
			assertEquals(text, text.contains("newlink") ? "http://newer.example/" : "http://older.example/", r.getTarget());
		}
		assertEquals(2, d.getComposedRels().size());
	}

	/**
	 * diffx may align content of the newer document into a row it marks deleted (CR-089's bench: 3 of Word's
	 * refusals).  Such a row is not marked deleted; its own deletions and insertions are.  A row deleted outright still
	 * is.  (The diffx output is given here as written, so that the case doesn't hang on diffx's alignment.)
	 */
	@Test public void aDeletedRowHoldingAnInsertionIsNotMarkedDeleted() throws Exception {
		String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:dfx=\"http://www.topologi.com/2005/Diff-X\""
				+ " xmlns:del=\"http://www.topologi.com/2005/Diff-X/Delete\" xmlns:ins=\"http://www.topologi.com/2005/Diff-X/Insert\"";
		String in = "<w:body " + W + "><w:tbl dfx:delete=\"true\"><w:tblGrid dfx:delete=\"true\"><w:gridCol dfx:delete=\"true\" del:w=\"2000\"/></w:tblGrid>"
				+ "<w:tr dfx:delete=\"true\"><w:tc dfx:delete=\"true\"><w:p dfx:delete=\"true\"><w:r dfx:delete=\"true\"><w:t dfx:delete=\"true\"><dfx:del>gone</dfx:del></w:t></w:r></w:p></w:tc></w:tr>"
				+ "<w:tr dfx:delete=\"true\"><w:tc dfx:delete=\"true\"><w:p dfx:delete=\"true\"><w:r><w:t><dfx:ins>arrived</dfx:ins><dfx:del>left</dfx:del></w:t></w:r></w:p></w:tc></w:tr>"
				+ "</w:tbl></w:body>";
		StringWriter sw = new StringWriter();
		new Differencer().toWML(in, new StreamResult(sw), "A", Calendar.getInstance(), null, null);
		String out = sw.toString();
		List<String> rows = all(out, "<w:tr>.*?</w:tr>");
		assertEquals(out, 2, rows.size());
		assertTrue(out, rows.get(0).matches("(?s).*<w:trPr>\\s*<w:del .*") && rows.get(0).contains(">gone</w:delText>"));
		assertFalse(out, rows.get(1).contains("<w:trPr>") && rows.get(1).matches("(?s).*<w:trPr>\\s*<w:del .*"));
		assertTrue(out, rows.get(1).contains(">arrived</w:t>") && rows.get(1).contains(">left</w:delText>"));
	}

	/**
	 * The mirror: a row diffx marks inserted (in a table only the newer document has) may hold content it aligned from
	 * the older document, a paragraph of it put in a cell, its text deleted.  Such a row is not marked inserted, so that
	 * rejecting the changes keeps the older text; its own insertions and deletions are marked.  A row inserted outright
	 * still is.  (neurotic_docx_bench: 11 of its 100 pairs lost the older document's text so.)
	 */
	@Test public void anInsertedRowHoldingADeletionIsNotMarkedInserted() throws Exception {
		String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:dfx=\"http://www.topologi.com/2005/Diff-X\""
				+ " xmlns:del=\"http://www.topologi.com/2005/Diff-X/Delete\" xmlns:ins=\"http://www.topologi.com/2005/Diff-X/Insert\"";
		String in = "<w:body " + W + "><w:tbl dfx:insert=\"true\"><w:tblGrid dfx:insert=\"true\"><w:gridCol dfx:insert=\"true\" w:w=\"2000\" ins:w=\"true\"/></w:tblGrid>"
				+ "<w:tr dfx:insert=\"true\"><w:tc dfx:insert=\"true\"><w:p dfx:insert=\"true\"><w:r dfx:insert=\"true\"><w:t dfx:insert=\"true\"><ins>new</ins></w:t></w:r></w:p></w:tc></w:tr>"
				+ "<w:tr dfx:insert=\"true\"><w:trPr dfx:insert=\"true\"><w:cantSplit dfx:insert=\"true\"/></w:trPr><w:tc dfx:insert=\"true\"><w:p><w:r><w:t><ins>cell</ins><del>older</del></w:t></w:r></w:p></w:tc></w:tr>"
				+ "</w:tbl></w:body>";
		StringWriter sw = new StringWriter();
		new Differencer().toWML(in, new StreamResult(sw), "A", Calendar.getInstance(), null, null);
		String out = sw.toString();
		List<String> rows = all(out, "<w:tr>.*?</w:tr>");
		assertEquals(out, 2, rows.size());
		assertTrue(out, rows.get(0).matches("(?s).*<w:trPr>\\s*<w:ins .*") && rows.get(0).contains(">new</w:t>"));
		assertFalse(out, rows.get(1).matches("(?s).*<w:trPr>.*<w:ins .*</w:trPr>.*"));
		assertTrue(out, rows.get(1).contains("<w:cantSplit"));
		assertTrue(out, rows.get(1).contains(">cell</w:t>") && rows.get(1).contains(">older</w:delText>"));
	}

	private static String textOfLink(String out, String rid) {
		Matcher m = Pattern.compile("<w:hyperlink [^>]*r:id=\"" + Pattern.quote(rid) + "\"[^>]*>(.*?)</w:hyperlink>", Pattern.DOTALL).matcher(out);
		return m.find() ? m.group(1) : null;
	}

	/** A hyperlink to a bookmark names no relationship, and gets no r:id (it was given r:id="L..."); its anchor is kept */
	@Test public void aHyperlinkToABookmarkHasNoRid() throws Exception {
		String link = "<w:hyperlink w:anchor=\"_Toc1\"><w:r><w:t>See below</w:t></w:r></w:hyperlink>";
		WordprocessingMLPackage newer = WordprocessingMLPackage.createPackage(), older = WordprocessingMLPackage.createPackage();
		Differencer d = new Differencer();
		String out = diff(d, body("<w:p>" + link + "<w:r><w:t xml:space=\"preserve\"> more</w:t></w:r></w:p>"), body("<w:p>" + link + "</w:p>"),
				newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		assertFalse(out, out.contains("r:id="));
		assertTrue(out, out.contains("w:anchor=\"_Toc1\""));
		assertTrue(d.getComposedRels().isEmpty());
	}

	/** One relationship named twice (two links to one target) is composed once, under one id */
	@Test public void oneRelationshipNamedTwiceIsComposedOnce() throws Exception {
		WordprocessingMLPackage newer = WordprocessingMLPackage.createPackage(), older = WordprocessingMLPackage.createPackage();
		link(newer, "rIdL", "http://twice.example/");
		link(older, "rIdL", "http://twice.example/");
		String two = "<w:p>" + hyperlink("rIdL", "first") + "<w:r><w:t xml:space=\"preserve\"> and </w:t></w:r>" + hyperlink("rIdL", "second") + "</w:p>";
		Differencer d = new Differencer();
		diff(d, body(two + "<w:p><w:r><w:t>new</w:t></w:r></w:p>"), body(two),
				newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		List<String> ids = new ArrayList<>();
		for (Relationship r : d.getComposedRels().keySet()) ids.add(r.getId());
		assertEquals(ids.toString(), new HashSet<>(ids).size(), ids.size());
		assertEquals(ids.toString(), 1, ids.size());
	}

	/**
	 * The relationships a redline needs are composed in the order the redline first names them, the same on every run.
	 * Until 17.3.8 they were kept in a HashMap whose key has no hashCode of its own, so their order changed from run to
	 * run, and with it the relationships part's order and the names RENAME_IF_NAME_EXISTS gave their parts.
	 */
	@Test public void relationshipsAreComposedInTheOrderTheRedlineNamesThem() throws Exception {
		WordprocessingMLPackage newer = WordprocessingMLPackage.createPackage(), older = WordprocessingMLPackage.createPackage();
		StringBuilder n = new StringBuilder("<w:p>"), o = new StringBuilder("<w:p>");
		for (int i = 0; i < 8; i++) {
			link(newer, "rIdN" + i, "http://newer.example/" + i);
			link(older, "rIdO" + i, "http://older.example/" + i);
			n.append(hyperlink("rIdN" + i, "arrived" + i));
			o.append(hyperlink("rIdO" + i, "departed" + i));
		}
		Differencer d = new Differencer();
		String out = diff(d, body(n + "</w:p>"), body(o + "</w:p>"),
				newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		List<String> named = new ArrayList<>();
		for (String id : all(out, "<w:hyperlink [^>]*r:id=\"([^\"]*)\"")) if (!named.contains(id)) named.add(id);
		List<String> composed = new ArrayList<>();
		for (Relationship r : d.getComposedRels().keySet()) composed.add(r.getId());
		assertTrue(composed.toString(), composed.size() >= 8);
		assertEquals(out, named, composed);
	}

	private static byte[] png(int rgb) throws Exception {
		java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_RGB);
		for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) im.setRGB(x, y, rgb);
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(im, "png", out);
		return out.toByteArray();
	}

	/** A package with one paragraph of text, then one holding the picture */
	private static WordprocessingMLPackage withPicture(String text, byte[] picture) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().addParagraphOfText(text);
		BinaryPartAbstractImage image = BinaryPartAbstractImage.createImagePart(pkg, picture);
		org.docx4j.wml.Drawing drawing = new org.docx4j.wml.Drawing();
		drawing.getAnchorOrInline().add(image.createImageInline("f", "a", 1, 2, false));
		org.docx4j.wml.R r = new org.docx4j.wml.R();
		r.getContent().add(drawing);
		org.docx4j.wml.P p = new org.docx4j.wml.P();
		p.getContent().add(r);
		pkg.getMainDocumentPart().getContent().add(p);
		return pkg;
	}

	private static WordprocessingMLPackage reloaded(WordprocessingMLPackage pkg) throws Exception {
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		pkg.save(out);
		return WordprocessingMLPackage.load(new java.io.ByteArrayInputStream(out.toByteArray()));
	}

	/**
	 * A part composed from the older document (its picture, deleted) is added to the newer under another name, its
	 * own being taken there, and the redline saves with the older's picture in it.  Its content is read from the older
	 * package when it is composed: left unread (it loads lazily), it was looked for under its new name in the newer
	 * package's source, and the save failed ("part '/word/theme/theme12.xml' not found", 3 of the bench's compares).
	 * The caller here adds the part as the CompareDocuments sample does, but without reading it first.
	 */
	@Test public void aComposedPartLoadedLazilySavesUnderItsNewName() throws Exception {
		byte[] red = png(0xFF0000), blue = png(0x0000FF);
		WordprocessingMLPackage older = reloaded(withPicture("Kept", red));
		WordprocessingMLPackage newer = reloaded(withPicture("Kept", blue));
		newer.getMainDocumentPart().getContent().remove(1); // the newer has the text alone, its picture part still there
		Body nb = newer.getMainDocumentPart().getJaxbElement().getBody(), ob = older.getMainDocumentPart().getJaxbElement().getBody();
		Differencer d = new Differencer();
		String out = diff(d, nb, ob, newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		assertEquals(out, 1, d.getComposedRels().size());
		Relationship composed = d.getComposedRels().keySet().iterator().next();
		Part part = d.getComposedRels().get(composed);
		String oldName = part.getPartName().getName();
		newer.getMainDocumentPart().getJaxbElement().setBody((Body) XmlUtils.unwrap(XmlUtils.unmarshalString(out)));
		newer.getMainDocumentPart().addTargetPart(part, AddPartBehaviour.RENAME_IF_NAME_EXISTS, composed.getId());
		assertFalse("renamed: " + oldName, oldName.equals(part.getPartName().getName()));
		WordprocessingMLPackage saved = reloaded(newer);
		Part kept = saved.getMainDocumentPart().getRelationshipsPart().getPart(composed.getId());
		assertNotNull(kept);
		assertTrue(java.util.Arrays.equals(red, ((BinaryPart) kept).getBytes()));
	}

	/**
	 * A drawing deleted whole keeps its own values: wp:align's text, wp:posOffset's.  diffx marks them deleted too,
	 * and until 17.3.8 each became a w:del revision inside the element, which holds text only, so the value was lost
	 * (bench pairs accec0538a and 3539cf2404: an empty wp:positionH, which the schema forbids).
	 */
	@Test public void aDeletedDrawingKeepsItsValues() throws Exception {
		String drawing = "<w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\" relativeHeight=\"1\""
				+ " behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"margin\"><wp:align>left</wp:align></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>12700</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"914400\" cy=\"914400\"/><wp:wrapNone/><wp:docPr id=\"7\" name=\"Shape\"/>"
				+ "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"/></a:graphic>"
				+ "</wp:anchor></w:drawing></w:r>";
		String out = diff(body("<w:p><w:r><w:t>Text stays</w:t></w:r></w:p>"),
				body("<w:p><w:r><w:t>Text stays</w:t></w:r></w:p><w:p>" + drawing + "<w:r><w:t>gone</w:t></w:r></w:p>"));
		assertTrue(out, out.matches("(?s).*<wp:align[^>]*>left</wp:align>.*"));
		assertTrue(out, out.matches("(?s).*<wp:posOffset[^>]*>12700</wp:posOffset>.*"));
		Body b = (Body) XmlUtils.unwrap(XmlUtils.unmarshalString(out));
		org.docx4j.finders.ClassFinder finder = new org.docx4j.finders.ClassFinder(org.docx4j.dml.wordprocessingDrawing.Anchor.class);
		new org.docx4j.TraversalUtil(b.getContent(), finder);
		assertEquals(out, 1, finder.results.size());
		org.docx4j.dml.wordprocessingDrawing.Anchor anchor = (org.docx4j.dml.wordprocessingDrawing.Anchor) finder.results.get(0);
		assertEquals(org.docx4j.dml.wordprocessingDrawing.STAlignH.LEFT, anchor.getPositionH().getAlign());
		assertEquals(Integer.valueOf(12700), anchor.getPositionV().getPosOffset());
	}

	/**
	 * A deleted shape written as Word writes one, a DrawingML Choice and a VML Fallback: the Choice keeps the
	 * deleted shape; the Fallback, whose VML diffx can't give back (its attributes' namespaces lost), is left out.  It
	 * was written with its wrappers dropped, so its text box's paragraph stood in the Fallback, in a paragraph
	 * (neurotic_docx_bench a21c45464c: "w:p not expected").
	 */
	@Test public void aDeletedShapesVmlFallbackIsLeftOut() throws Exception {
		String shape = "<w:r><mc:AlternateContent><mc:Choice Requires=\"wps\"><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\""
				+ " relativeHeight=\"1\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH><wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"914400\" cy=\"914400\"/><wp:wrapNone/><wp:docPr id=\"1\" name=\"Oval 1\"/><a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">"
				+ "<wps:wsp><wps:spPr/><wps:txbx><w:txbxContent><w:p><w:r><w:t>In the box</w:t></w:r></w:p></w:txbxContent></wps:txbx><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></mc:Choice>"
				+ "<mc:Fallback><w:pict><v:oval o:allowincell=\"f\" style=\"position:absolute;width:72pt;height:72pt\"><v:textbox><w:txbxContent><w:p><w:r><w:t>In the box</w:t></w:r></w:p></w:txbxContent></v:textbox>"
				+ "<w10:wrap type=\"square\"/></v:oval></w:pict></mc:Fallback></mc:AlternateContent></w:r>";
		String out = diff(body("<w:p><w:r><w:t>Kept text</w:t></w:r></w:p>"), body("<w:p><w:r><w:t>Kept text</w:t></w:r>" + shape + "</w:p>"));
		assertFalse(out, out.contains("<mc:Fallback"));
		// deleted as Word marks it: the run holding the alternative in a w:del, nothing in the Choice but the drawing
		assertTrue(out, out.matches("(?s).*<w:del [^>]*>\\s*<w:r[^>]*>\\s*<mc:AlternateContent[^>]*>\\s*<mc:Choice Requires=\"wps\">\\s*<w:drawing[^>]*>.*</mc:Choice>.*"));
		// the text box's text, a story of its own: a deleted run, not a w:del inside its w:t
		assertTrue(out, out.matches("(?s).*<w:txbxContent[^>]*>\\s*(<!--[^>]*-->\\s*)?<w:p[^>]*>\\s*(<w:pPr>.*?</w:pPr>\\s*)?<w:del [^>]*[^/]>\\s*<w:r[^>]*>\\s*<w:delText[^>]*>In the box</w:delText>.*"));
		assertFalse(out, out.matches("(?s).*<w:t[ >][^<]*<w:del .*"));
	}

	/**
	 * A text box in a DrawingML drawing that doesn't change keeps its runs.  Until 17.3.8 its text was written
	 * straight into its w:p (text in a wp: element was left as text, a text box's paragraphs included).
	 */
	@Test public void anUnchangedTextBoxKeepsItsRuns() throws Exception {
		String shape = "<w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\""
				+ " locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"column\"><wp:align>left</wp:align></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV><wp:extent cx=\"914400\" cy=\"914400\"/><wp:wrapNone/><wp:docPr id=\"1\" name=\"Box 1\"/>"
				+ "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:spPr/><wps:txbx><w:txbxContent>"
				+ "<w:p><w:r><w:rPr><w:b/></w:rPr><w:t>In the box</w:t></w:r></w:p></w:txbxContent></wps:txbx><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r>";
		String out = diff(body("<w:p>" + shape + "</w:p><w:p><w:r><w:t>new tail</w:t></w:r></w:p>"),
				body("<w:p>" + shape + "</w:p><w:p><w:r><w:t>old tail</w:t></w:r></w:p>"));
		assertTrue(out, out.matches("(?s).*<w:txbxContent[^>]*>\\s*<w:p[^>]*>\\s*<w:r[^>]*>\\s*<w:rPr[^>]*>\\s*<w:b/>\\s*</w:rPr>\\s*<w:t[^>]*>In the box</w:t>\\s*</w:r>.*"));
		assertTrue(out, out.matches("(?s).*<wp:align[^>]*>left</wp:align>.*"));
	}

	/** An embedded object holding a drawing (as a strict document writes one) */
	private static String object(String name) {
		return "<w:r><w:object><w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\"><wp:extent cx=\"914400\" cy=\"457200\"/>"
				+ "<wp:docPr id=\"16\" name=\"" + name + "\"/><a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"/></a:graphic>"
				+ "</wp:inline></w:drawing><w:objectEmbed w:drawAspect=\"content\" r:id=\"rId19\" w:progId=\"Excel.Sheet.12\" w:shapeId=\"16\"/></w:object></w:r>";
	}

	/**
	 * An embedded object's drawing is the object's: no run or revision inside w:object, which admits neither (the
	 * object unchanged, or inserted whole, the insertion then the run's).  It was given a w:r, or a w:ins and a w:r.
	 */
	@Test public void anObjectsDrawingStaysInTheObject() throws Exception {
		String same = diff(body("<w:p>" + object("Object 1") + "</w:p><w:p><w:r><w:t>new tail</w:t></w:r></w:p>"),
				body("<w:p>" + object("Object 1") + "</w:p><w:p><w:r><w:t>old tail</w:t></w:r></w:p>"));
		String inserted = diff(body("<w:p><w:r><w:t>Text</w:t></w:r>" + object("Object 2") + "</w:p>"), body("<w:p><w:r><w:t>Text</w:t></w:r></w:p>"));
		for (String out : new String[] { same, inserted }) {
			for (String o : all(out, "<w:object(?: [^>]*)?>(.*?)</w:object>")) {
				assertFalse(out, o.matches("(?s)\\s*<w:(r|ins|del)[ >].*"));
				assertTrue(out, o.matches("(?s)\\s*<w:drawing[^>]*>.*<w:objectEmbed .*"));
			}
			assertEquals(out, 1, all(out, "<w:object(?: [^>]*)?>").size());
		}
		assertTrue(inserted, inserted.matches("(?s).*<w:ins [^>]*>\\s*<w:r[^>]*>\\s*<w:object.*"));
	}

	private static String equation(String text) {
		return "<w:p><m:oMathPara><m:oMath><m:r><m:t>" + text + "</m:t></m:r></m:oMath></m:oMathPara></w:p>";
	}

	/** The text of every m:t, joined */
	private static String mathText(String xml) {
		StringBuilder sb = new StringBuilder();
		for (String t : all(xml, "<m:t(?: [^>]*)?>(.*?)</m:t>")) sb.append(t).append('|');
		return sb.toString();
	}

	/** The m:t texts of the redline read as accepted (w:del dropped) or rejected (w:ins dropped) */
	private static String mathView(String xml, boolean accept) {
		String gone = accept ? "del" : "ins";
		return mathText(xml.replaceAll("<w:" + gone + " [^>]*/>", "") // (a paragraph mark's own)
				.replaceAll("(?s)<w:" + gone + " [^>]*>.*?</w:" + gone + ">", ""));
	}

	/**
	 * Equations are marked as Word marks a change in one: inside the math run, a deleted piece of its text an m:t in a
	 * w:del, an inserted one an m:t in a w:ins; an equation deleted or inserted whole keeps its structure, each run's
	 * text so marked.  The text template wrote equation text as w:r/w:t inside the m:t, which JAXB can't read: every
	 * equation of a redline came out empty, and a deleted one went altogether.
	 */
	@Test public void equationsAreMarkedAsWordMarksThem() throws Exception {
		String out = diff(body(equation("x2") + equation("y=mx+c") + "<w:p><w:r><w:t>new tail</w:t></w:r></w:p>" + equation("a+b")),
				body(equation("y=mx+c") + "<w:p><w:r><w:t>old tail</w:t></w:r></w:p>" + equation("a-b") + equation("E=mc2")));
		assertFalse(out, out.matches("(?s).*<m:t[^>]*>\\s*<.*"));
		assertEquals(out, "x2|y=mx+c|a+b|", mathView(out, true));
		assertEquals(out, "y=mx+c|a-b|E=mc2|", mathView(out, false));
		assertTrue(out, out.matches("(?s).*<w:del [^>]*>\\s*<m:t[^>]*>E=mc2</m:t>.*"));
		String again = XmlUtils.marshaltoString((Body) XmlUtils.unwrap(XmlUtils.unmarshalString(out)), true, false);
		assertEquals("x2|y=mx+c|a+b|", mathView(again, true));
		assertEquals("y=mx+c|a-b|E=mc2|", mathView(again, false));
	}


	/**
	 * diffx's markers of an inserted attribute (in its Insert namespace) don't reach the redline: JAXB ignores them on
	 * what it binds, but an element it keeps as DOM (a w:object's w:objectEmbed) kept them, attributes the schema
	 * doesn't allow.
	 */
	@Test public void insertedAttributeMarkersGo() throws Exception {
		String older = "<w:p><w:r><w:object><w:objectEmbed r:id=\"rId19\" w:progId=\"Excel.Sheet.12\"/></w:object></w:r></w:p>";
		String newer = "<w:p><w:r><w:object><w:objectEmbed w:drawAspect=\"content\" r:id=\"rId19\" w:progId=\"Excel.Sheet.12\" w:shapeId=\"145\"/></w:object></w:r></w:p>";
		String out = diff(body(newer + "<w:p><w:r><w:t>new</w:t></w:r></w:p>"), body(older + "<w:p><w:r><w:t>old</w:t></w:r></w:p>"));
		String embed = all(out, "(<w:objectEmbed [^>]*>)").get(0);
		assertFalse(embed, embed.matches(".* ins:\\w+=.*"));
		assertTrue(embed, embed.contains("w:shapeId=\"145\""));
	}

	/** The redline read as accepted (w:del dropped) or rejected (w:ins dropped); a paragraph mark's own w:del or w:ins too */
	private static String view(String xml, boolean accept) {
		String gone = accept ? "del" : "ins";
		return xml.replaceAll("<w:" + gone + " [^>]*/>", "").replaceAll("(?s)<w:" + gone + " [^>]*>.*?</w:" + gone + ">", "");
	}

	private static int count(String xml, String regex) {
		return all(xml, regex).size();
	}

	private static final String FIELD = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> PAGE </w:instrText></w:r>"
			+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>1</w:t></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";

	/**
	 * A run's content other than text is marked as Word marks it, each in a run in a w:del or w:ins: a break, a tab, a
	 * field's characters, its code (w:delInstrText when deleted).  A deleted one was dropped (neurotic_docx_bench: a
	 * deleted paragraph's lines ran together on reject, in 26 of its 100 pairs; a deleted field kept its code as text and
	 * lost its characters) and an inserted one written unmarked; a tab was unmarked either way.
	 */
	@Test public void aRunsOtherContentIsMarkedAsWordMarksIt() throws Exception {
		String older = "<w:p><w:r><w:t>Alpha</w:t><w:br/><w:t>beta</w:t><w:tab/><w:t>gamma</w:t></w:r></w:p>"
				+ "<w:p><w:r><w:t>Same</w:t></w:r></w:p><w:p><w:r><w:t>Page </w:t></w:r>" + FIELD + "</w:p>";
		String newer = "<w:p><w:r><w:t>Same</w:t></w:r></w:p>"
				+ "<w:p><w:r><w:t>Delta</w:t></w:r><w:r><w:br w:type=\"page\"/></w:r><w:r><w:t>epsilon</w:t><w:tab/><w:tab/><w:t>zeta</w:t></w:r></w:p>";
		String out = diff(body(newer), body(older));
		String accepted = view(out, true), rejected = view(out, false);
		assertEquals(out, 1, count(rejected, "<w:br[ />]"));
		assertEquals(out, 1, count(accepted, "<w:br [^>]*w:type=\"page\""));
		assertEquals(out, 0, count(accepted, "<w:br/|<w:br />"));
		assertEquals(out, 1, count(rejected, "<w:tab[ />]"));
		assertEquals(out, 2, count(accepted, "<w:tab[ />]"));
		assertEquals(out, 3, count(rejected, "<w:fldChar [^>]*w:fldCharType=\"(?:begin|separate|end)\""));
		assertEquals(out, 0, count(accepted, "<w:fldChar"));
		assertEquals(out, " PAGE ", String.join("", all(rejected, "<w:delInstrText[^>]*>([^<]*)</w:delInstrText>")));
		assertFalse(out, out.matches("(?s).*<w:delText[^>]*>\\s*PAGE.*"));
		for (String revision : all(out, "(<w:(?:del|ins) [^>]*[^/]>.*?</w:(?:del|ins)>)")) {
			assertTrue(out, revision.matches("(?s)<w:(?:del|ins) [^>]*>\\s*<w:r[ >].*")); // a run inside every revision
		}
	}

	/**
	 * A paragraph deleted whole has its mark deleted, keeping its own properties, and one inserted whole its mark
	 * inserted (w:del or w:ins first in its w:pPr/w:rPr, as Word writes them); a paragraph holding content of the other
	 * document keeps its mark.  Neither mark was marked: accepting the changes left each deleted paragraph in place,
	 * empty, and rejecting them each inserted one (neurotic_docx_bench: 730 paragraphs too many rejected, 1,673
	 * accepted, over its 97 transitional pairs), and a deleted paragraph lost its style and numbering.  (diffx's output
	 * is given as written.)
	 */
	@Test public void aParagraphDeletedOrInsertedWholeHasItsMarkMarked() throws Exception {
		String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:dfx=\"http://www.topologi.com/2005/Diff-X\""
				+ " xmlns:del=\"http://www.topologi.com/2005/Diff-X/Delete\" xmlns:ins=\"http://www.topologi.com/2005/Diff-X/Insert\"";
		String in = "<w:body " + W + "><w:p><w:r><w:t>Same</w:t></w:r></w:p>"
				+ "<w:p dfx:delete=\"true\"><w:pPr dfx:delete=\"true\"><w:pStyle dfx:delete=\"true\" del:val=\"ListParagraph\"/><w:numPr dfx:delete=\"true\">"
				+ "<w:ilvl dfx:delete=\"true\" del:val=\"0\"/><w:numId dfx:delete=\"true\" del:val=\"1\"/></w:numPr></w:pPr>"
				+ "<w:r dfx:delete=\"true\"><w:t dfx:delete=\"true\"><del>Two</del></w:t></w:r></w:p>"
				+ "<w:p dfx:insert=\"true\"><w:pPr dfx:insert=\"true\"><w:pStyle dfx:insert=\"true\" w:val=\"Heading1\" ins:val=\"true\"/></w:pPr>"
				+ "<w:r dfx:insert=\"true\"><w:t dfx:insert=\"true\"><ins>New</ins></w:t></w:r></w:p>"
				+ "<w:p dfx:delete=\"true\"><w:r><w:t><ins>held</ins><del>mixed</del></w:t></w:r></w:p>"
				+ "</w:body>";
		StringWriter sw = new StringWriter();
		new Differencer().toWML(in, new StreamResult(sw), "A", Calendar.getInstance(), null, null);
		String out = sw.toString();
		List<String> ps = all(out, "(<w:p[ >].*?</w:p>)");
		assertEquals(out, 4, ps.size());
		assertFalse(out, ps.get(0).contains("<w:rPr"));
		assertTrue(out, ps.get(1).matches("(?s).*<w:pPr[^>]*>\\s*<w:pStyle [^>]*w:val=\"ListParagraph\".*<w:numId [^>]*w:val=\"1\".*<w:rPr[^>]*>\\s*<w:del [^>]*/>\\s*</w:rPr>\\s*</w:pPr>.*"));
		assertTrue(out, ps.get(1).contains(">Two</w:delText>"));
		assertTrue(out, ps.get(2).matches("(?s).*<w:pPr[^>]*>\\s*<w:pStyle [^>]*w:val=\"Heading1\".*<w:rPr[^>]*>\\s*<w:ins [^>]*/>\\s*</w:rPr>\\s*</w:pPr>.*"));
		assertFalse(out, ps.get(3).matches("(?s).*<w:rPr[^>]*>\\s*<w:(?:ins|del) [^>]*/>.*"));
		assertTrue(out, ps.get(3).contains(">held</w:t>") && ps.get(3).contains(">mixed</w:delText>"));
	}

	/**
	 * A row diffx deletes or inserts in a table it matched is marked deleted or inserted, and a cell it deletes in a row
	 * it matched stays a cell, its content deleted.  Each lost its element: its paragraphs were written straight into
	 * the table or the row, which JAXB drops, so the older document's text was gone from the redline
	 * (neurotic_docx_bench: a 2x2 table against a one-row table); and an inserted row was unmarked.  (diffx's output is
	 * given as written.)
	 */
	@Test public void rowsAndCellsChangedInAMatchedTableAreMarked() throws Exception {
		String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:dfx=\"http://www.topologi.com/2005/Diff-X\""
				+ " xmlns:del=\"http://www.topologi.com/2005/Diff-X/Delete\" xmlns:ins=\"http://www.topologi.com/2005/Diff-X/Insert\"";
		String deleted = "<w:p dfx:delete=\"true\"><w:r dfx:delete=\"true\"><w:t dfx:delete=\"true\"><del>%s</del></w:t></w:r></w:p>";
		String in = "<w:body " + W + "><w:tbl><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid>"
				+ "<w:tr><w:tc dfx:delete=\"true\"><w:tcPr dfx:delete=\"true\"><w:tcW dfx:delete=\"true\" del:w=\"2000\" del:type=\"dxa\"/></w:tcPr>"
				+ String.format(deleted, "gone cell") + "</w:tc><w:tc><w:p><w:r><w:t>kept</w:t></w:r></w:p></w:tc></w:tr>"
				+ "<w:tr dfx:delete=\"true\"><w:tc dfx:delete=\"true\">" + String.format(deleted, "gone row") + "</w:tc></w:tr>"
				+ "<w:tr dfx:insert=\"true\"><w:tc dfx:insert=\"true\"><w:p dfx:insert=\"true\"><w:r dfx:insert=\"true\"><w:t dfx:insert=\"true\"><ins>new row</ins></w:t></w:r></w:p></w:tc></w:tr>"
				+ "</w:tbl><w:p/></w:body>";
		StringWriter sw = new StringWriter();
		new Differencer().toWML(in, new StreamResult(sw), "A", Calendar.getInstance(), null, null);
		String out = sw.toString();
		assertFalse(out, out.matches("(?s).*(?:</w:tblGrid>|<w:tr(?: [^>]*)?>|</w:tr>)\\s*<w:p[ >].*"));
		List<String> rows = all(out, "(<w:tr[ >].*?</w:tr>)");
		assertEquals(out, 3, rows.size());
		assertEquals(out, 2, count(rows.get(0), "<w:tc[ >]"));
		assertTrue(out, rows.get(0).contains(">gone cell</w:delText>") && rows.get(0).contains(">kept</w:t>"));
		assertTrue(out, rows.get(0).matches("(?s).*<w:tcW [^>]*w:w=\"2000\".*"));
		assertTrue(out, rows.get(1).matches("(?s)<w:tr[^>]*>\\s*<w:trPr>\\s*<w:del .*") && rows.get(1).contains(">gone row</w:delText>"));
		assertTrue(out, rows.get(2).matches("(?s)<w:tr[^>]*>\\s*<w:trPr>\\s*<w:ins .*") && rows.get(2).contains(">new row</w:t>"));
		String again = XmlUtils.marshaltoString(XmlUtils.unwrap(XmlUtils.unmarshalString(out)), true, false);
		assertTrue(again, again.contains(">gone cell</w:delText>") && again.contains(">gone row</w:delText>"));
	}

	/**
	 * Text keeps its run's formatting, as Word records it: deleted text the older document's, inserted text the newer's,
	 * and text in both the newer's with a w:rPrChange holding the older's where they differ (so that rejecting the
	 * changes restores it).  Deleted text had none (a deleted w:rPr was left out), nor did a piece of a run's text diffx
	 * marked deleted or inserted; a formatting change was not recorded; and an attribute's older value (del:val) was put
	 * on the newer's element (neurotic_docx_bench: 6,075 tokens' formatting lost on reject, where Word's redlines lose 580).
	 */
	@Test public void textKeepsItsFormattingAsWordRecordsIt() throws Exception {
		String same = "<w:p><w:r><w:rPr>%s</w:rPr><w:t>Words in both documents</w:t></w:r></w:p>";
		String older = String.format(same, "<w:b/><w:sz w:val=\"24\"/>")
				+ "<w:p><w:r><w:rPr><w:u w:val=\"single\"/></w:rPr><w:t>Underlined and then gone</w:t></w:r></w:p>";
		String newer = String.format(same, "<w:i/><w:sz w:val=\"28\"/>");
		String out = diff(body(newer), body(older));
		String both = all(out, "(<w:r[ >](?:(?!</w:r>).)*Words in both documents</w:t>\\s*</w:r>)").get(0);
		assertTrue(out, both.matches("(?s).*<w:rPr>\\s*<w:i/>\\s*<w:sz w:val=\"28\"/>\\s*<w:rPrChange [^>]*>\\s*<w:rPr>\\s*<w:b/>\\s*<w:sz w:val=\"24\"/>\\s*</w:rPr>\\s*</w:rPrChange>\\s*</w:rPr>.*"));
		for (String gone : all(out, "(<w:r[ >](?:(?!</w:r>).)*<w:delText[^>]*>[^<]*</w:delText>\\s*</w:r>)")) {
			assertTrue(out, gone.matches("(?s).*<w:rPr>\\s*<w:u w:val=\"single\"/>\\s*</w:rPr>.*"));
		}
		String again = XmlUtils.marshaltoString(XmlUtils.unwrap(XmlUtils.unmarshalString(out)), true, false);
		assertTrue(again, again.matches("(?s).*<w:rPrChange [^>]*>\\s*<w:rPr>\\s*<w:b/>.*"));
	}

	/**
	 * A paragraph in both documents whose properties changed has the newer's, and a w:pPrChange holding the older's, as
	 * Word records a paragraph formatting change; the change was not recorded, and an attribute's older value
	 * (del:val) was put on the newer's element.
	 */
	@Test public void aParagraphsFormattingChangeIsRecorded() throws Exception {
		String p = "<w:p><w:pPr>%s</w:pPr><w:r><w:t>A paragraph in both documents</w:t></w:r></w:p>";
		String out = diff(body(String.format(p, "<w:pStyle w:val=\"Heading2\"/><w:jc w:val=\"center\"/>")),
				body(String.format(p, "<w:pStyle w:val=\"Heading1\"/><w:ind w:left=\"720\"/>")));
		assertTrue(out, out.matches("(?s).*<w:pPr[^>]*>\\s*<w:pStyle [^>]*w:val=\"Heading2\"/>\\s*<w:jc [^>]*w:val=\"center\"/>\\s*<w:pPrChange [^>]*>\\s*<w:pPr>"
				+ "\\s*<w:pStyle w:val=\"Heading1\"/>\\s*<w:ind w:left=\"720\"/>\\s*</w:pPr>\\s*</w:pPrChange>\\s*</w:pPr>.*"));
		String again = XmlUtils.marshaltoString(XmlUtils.unwrap(XmlUtils.unmarshalString(out)), true, false);
		assertTrue(again, again.matches("(?s).*<w:pPrChange [^>]*>\\s*<w:pPr>\\s*<w:pStyle w:val=\"Heading1\"/>.*"));
	}

	private static final String SHAPE_RUN = "<w:r><mc:AlternateContent><mc:Choice Requires=\"wps\"><w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">"
			+ "<wp:extent cx=\"914400\" cy=\"914400\"/><wp:docPr id=\"7\" name=\"Box 7\"/><a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">"
			+ "<wps:wsp><wps:spPr/><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic></wp:inline></w:drawing></mc:Choice>"
			+ "<mc:Fallback><w:pict><v:rect style=\"width:72pt;height:72pt\"/></w:pict></mc:Fallback></mc:AlternateContent></w:r>";

	/** No run inside an mc:Choice or mc:Fallback of a run's mc:AlternateContent */
	private static void noRunInsideAnAlternative(String out) {
		for (String branch : all(out, "(<mc:(?:Choice|Fallback)[ >].*?</mc:(?:Choice|Fallback)>)")) {
			if (!branch.contains("txbxContent")) assertFalse(out, branch.matches("(?s).*<w:(?:r|ins|del)[ >].*"));
		}
	}

	/**
	 * A run's mc:AlternateContent is in a run of its own (with the run's properties), the revision around that run,
	 * and its branches hold their drawing (or object) bare: unchanged, a plain run; inserted, the run in a w:ins.  The
	 * drawing was given a run of its own, and a w:ins, inside the Choice: a run inside a run, which Word repaired
	 * (neurotic_docx_bench, ndb-17-w4).  (diffx's output given as written for the inserted case.)
	 */
	@Test public void aRunsAlternativeIsTheRunsAndItsDrawingIsBare() throws Exception {
		String same = diff(body("<w:p>" + SHAPE_RUN + "</w:p><w:p><w:r><w:t>new tail</w:t></w:r></w:p>"),
				body("<w:p>" + SHAPE_RUN + "</w:p><w:p><w:r><w:t>old tail</w:t></w:r></w:p>"));
		noRunInsideAnAlternative(same);
		assertTrue(same, same.matches("(?s).*<w:r[^>]*>\\s*<mc:AlternateContent[^>]*>\\s*<mc:Choice Requires=\"wps\">\\s*<w:drawing[^>]*>.*"));

		String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:dfx=\"http://www.topologi.com/2005/Diff-X\""
				+ " xmlns:ins=\"http://www.topologi.com/2005/Diff-X/Insert\" xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""
				+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"";
		String in = "<w:body " + W + "><w:p><w:r><w:t>Kept</w:t></w:r><w:r dfx:insert=\"true\"><w:rPr dfx:insert=\"true\"><w:b dfx:insert=\"true\"/></w:rPr>"
				+ "<mc:AlternateContent dfx:insert=\"true\"><mc:Choice dfx:insert=\"true\" Requires=\"wps\" ins:Requires=\"true\"><w:drawing dfx:insert=\"true\">"
				+ "<wp:inline dfx:insert=\"true\"><wp:extent dfx:insert=\"true\" cx=\"914400\" ins:cx=\"true\" cy=\"914400\" ins:cy=\"true\"/></wp:inline></w:drawing></mc:Choice>"
				+ "</mc:AlternateContent></w:r></w:p></w:body>";
		StringWriter sw = new StringWriter();
		new Differencer().toWML(in, new StreamResult(sw), "A", Calendar.getInstance(), null, null);
		String inserted = sw.toString();
		noRunInsideAnAlternative(inserted);
		assertTrue(inserted, inserted.matches("(?s).*<w:ins [^>]*>\\s*<w:r[^>]*>\\s*<w:rPr[^>]*>\\s*<w:b/>\\s*</w:rPr>\\s*<mc:AlternateContent[^>]*>\\s*<mc:Choice Requires=\"wps\">\\s*<w:drawing[^>]*>.*"));
	}

	/**
	 * A VML picture's relationship (v:imagedata's r:id) is composed from the newer document's relationships, as a
	 * DrawingML picture's is: the caller replaces the newer's image relationships with those composed, so it named
	 * nothing (neurotic_docx_bench, ndb-17-w4: an embedded object's preview, in Word's VML form).
	 */
	@Test public void aVmlPicturesRelationshipIsComposed() throws Exception {
		WordprocessingMLPackage older = reloaded(withPicture("Kept", png(0xFF0000)));
		WordprocessingMLPackage newer = reloaded(withPicture("Kept", png(0xFF0000)));
		for (WordprocessingMLPackage pkg : new WordprocessingMLPackage[] { older, newer }) {
			String rid = pkg.getMainDocumentPart().getRelationshipsPart().getRelationshipsByType(org.docx4j.openpackaging.parts.relationships.Namespaces.IMAGE).get(0).getId();
			pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString("<w:p " + NS + "><w:r><w:pict><v:shape style=\"width:72pt;height:72pt\">"
					+ "<v:imagedata r:id=\"" + rid + "\" o:title=\"\"/></v:shape></w:pict></w:r></w:p>"));
		}
		newer.getMainDocumentPart().addParagraphOfText("new tail");
		older.getMainDocumentPart().addParagraphOfText("old tail");
		Differencer d = new Differencer();
		String out = diff(d, newer.getMainDocumentPart().getJaxbElement().getBody(), older.getMainDocumentPart().getJaxbElement().getBody(),
				newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		String id = all(out, "<v:imagedata [^>]*r:id=\"([^\"]+)\"").get(0);
		assertTrue(out, id.endsWith("LX"));
		boolean composed = false;
		for (org.docx4j.relationships.Relationship r : d.getComposedRels().keySet()) composed |= r.getId().equals(id);
		assertTrue(id + " composed", composed);
	}
}
