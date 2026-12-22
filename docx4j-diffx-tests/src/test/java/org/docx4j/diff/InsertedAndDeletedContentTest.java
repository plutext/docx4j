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
import static org.junit.Assert.assertTrue;

import java.io.StringWriter;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.transform.stream.StreamResult;

import org.docx4j.XmlUtils;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.Body;
import org.docx4j.wml.CTFootnotes;
import org.docx4j.wml.CTFtnEdn;
import org.docx4j.wml.Document;
import org.docx4j.wml.P;
import org.junit.Test;

/**
 * Content inserted or deleted whole is kept whole inside its mark, as Word writes it (CR-096 section 3.13, Word's
 * round w14): note references, an embedded object, a VML text box, a simple field (as a complex one), a chart and a
 * diagram with their relationships, and a math structure (marked in its control properties).  Until 17.3.8 each
 * was lost, or left unmarked, in the redline.
 */
public class InsertedAndDeletedContentTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
			+ " xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\""
			+ " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""
			+ " xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\""
			+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
			+ " xmlns:c=\"http://schemas.openxmlformats.org/drawingml/2006/chart\""
			+ " xmlns:dgm=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\"";
	private static final String SECT = "<w:sectPr><w:pgSz w:w=\"12240\" w:h=\"15840\"/></w:sectPr>";
	private static final String FIRST = "<w:p><w:r><w:t>Marbun delko vantis.</w:t></w:r></w:p>";

	private static Body body(String... blocks) throws Exception {
		StringBuilder b = new StringBuilder();
		for (String block : blocks) b.append(block);
		return ((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>" + b + SECT + "</w:body></w:document>")).getBody();
	}

	private static String p(String content) {
		return "<w:p>" + content + "</w:p>";
	}

	private static String r(String content) {
		return "<w:r>" + content + "</w:r>";
	}

	private static String t(String text) {
		return r("<w:t xml:space=\"preserve\">" + text + "</w:t>");
	}

	private static String redline(Differencer d, Body newer, Body older, RelationshipsPart relsNewer, RelationshipsPart relsOlder) {
		d.setRelsDiffIdentifier("X");
		StringWriter sw = new StringWriter();
		d.diff(newer, older, new StreamResult(sw), "test", Calendar.getInstance(), relsNewer, relsOlder);
		String out = sw.toString();
		assertFalse("diffx markup in the redline: " + out, Pattern.compile("\\sdfx:[A-Za-z]+=|<(dfx:)?(ins|del)[ >]|\\s(ins|del):[A-Za-z_0-9]+=").matcher(out).find());
		// (the body's start tag keeps its declarations: the redline is read again from here)
		int bodyEnd = out.indexOf('>', out.indexOf("<w:body"));
		return out.substring(0, bodyEnd) + out.substring(bodyEnd).replaceAll(" xmlns:[A-Za-z0-9]+=\"[^\"]*\"", "");
	}

	private static String redline(Body newer, Body older) {
		return redline(new Differencer(), newer, older, null, null);
	}

	private static int count(String s, String regex) {
		Matcher m = Pattern.compile(regex, Pattern.DOTALL).matcher(s);
		int n = 0;
		while (m.find()) n++;
		return n;
	}

	/** The redline with all its changes accepted, or rejected, as XML */
	private static String resolved(String redline, boolean accept) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + ">" + redline.substring(redline.indexOf("<w:body")) + "</w:document>"));
		if (accept) TrackedChanges.acceptAll(pkg);
		else TrackedChanges.rejectAll(pkg);
		return XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
	}

	/** Each body-level paragraph's text (its text boxes' with it) */
	private static List<String> paragraphs(String xml) {
		List<String> out = new ArrayList<String>();
		String body = xml.substring(xml.indexOf("<w:body"));
		int depth = 0;
		StringBuilder s = new StringBuilder();
		Matcher m = Pattern.compile("<w:p[ >]|<w:p/>|</w:p>|<w:(?:t|delText)(?: [^>]*)?>([^<]*)</w:(?:t|delText)>").matcher(body);
		while (m.find()) {
			String g = m.group();
			if (g.equals("<w:p/>")) {
				if (depth == 0) out.add("");
			} else if (g.startsWith("<w:p")) {
				depth++;
			} else if (g.equals("</w:p>")) {
				if (--depth == 0) {
					out.add(s.toString());
					s.setLength(0);
				}
			} else {
				s.append(m.group(1));
			}
		}
		return out;
	}

	// --- note references --------------------------------------------------------------------------------------------

	private static WordprocessingMLPackage withFootnotes(String... notes) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		FootnotesPart part = new FootnotesPart();
		CTFootnotes footnotes = new CTFootnotes();
		for (int i = 0; i < notes.length; i++) {
			CTFtnEdn note = (CTFtnEdn) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnote " + NS + " w:id=\"" + (i + 1) + "\"><w:p><w:r><w:footnoteRef/></w:r>"
					+ "<w:r><w:t xml:space=\"preserve\"> " + notes[i] + "</w:t></w:r></w:p></w:footnote>", org.docx4j.jaxb.Context.jc, CTFtnEdn.class));
			footnotes.getFootnote().add(note);
		}
		part.setJaxbElement(footnotes);
		pkg.getMainDocumentPart().addTargetPart(part);
		return pkg;
	}

	private static String noteParagraph(int id) {
		return p(t("Torvan") + r("<w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:footnoteReference w:id=\"" + id + "\"/>") + t(" lisk orden."));
	}

	private static String noteXml(WordprocessingMLPackage pkg, int index) throws Exception {
		CTFtnEdn note = pkg.getMainDocumentPart().getFootnotesPart().getContents().getFootnote().get(index);
		return XmlUtils.marshaltoString(note, true, false, org.docx4j.jaxb.Context.jc, "http://schemas.openxmlformats.org/wordprocessingml/2006/main", "footnote", CTFtnEdn.class);
	}

	/**
	 * A note reference in an inserted paragraph stays, in a w:ins: accepting keeps it, rejecting takes it away.  Its
	 * note's content is marked inserted, once what the comparison composed is added to the redline's package.
	 */
	@Test
	public void aNoteReferenceInserted() throws Exception {
		WordprocessingMLPackage older = WordprocessingMLPackage.createPackage(), newer = withFootnotes("Nota of the newer.");
		Differencer d = new Differencer();
		String out = redline(d, body(FIRST, noteParagraph(1)), body(FIRST), newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		assertEquals(out, 1, count(out, "<w:ins [^>]*>\\s*<w:r>\\s*<w:rPr>.*?</w:rPr>\\s*<w:footnoteReference w:id=\"1\"/>\\s*</w:r>\\s*</w:ins>"));
		assertEquals(1, count(resolved(out, true), "<w:footnoteReference "));
		assertEquals(0, count(resolved(out, false), "<w:footnoteReference "));
		assertEquals(0, count(noteXml(newer, 0), "<w:ins "));
		d.addComposedParts(newer);
		String note = noteXml(newer, 0);
		assertEquals(note, 2, count(note, "<w:ins [^>]*w:author=\"test\"[^>]*>\\s*<w:r>"));
		assertEquals(note, 1, count(note, "<w:ins [^>]*>\\s*<w:r>\\s*<w:t[^>]*> Nota of the newer.</w:t>"));
	}

	/**
	 * A note reference in a deleted paragraph stays, in a w:del, and its note comes with it: the older document's
	 * note is copied, its content marked deleted, under an id no note of the newer document has, which the
	 * reference is given.  (The newer document's own note 1 is another note.)  The comparison writes nothing to
	 * the newer document: the copy goes into the redline's package with what else was composed.
	 */
	@Test
	public void aNoteReferenceDeletedBringsItsNote() throws Exception {
		WordprocessingMLPackage older = withFootnotes("Nota of the older, one.", "Nota of the older, two."), newer = withFootnotes("Nota of the newer.");
		Differencer d = new Differencer();
		String out = redline(d, body(FIRST), body(FIRST, noteParagraph(2)), newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		assertEquals(out, 1, count(out, "<w:del [^>]*>\\s*<w:r>\\s*<w:rPr>.*?</w:rPr>\\s*<w:footnoteReference w:id=\"2\"/>\\s*</w:r>\\s*</w:del>"));
		assertEquals(0, count(resolved(out, true), "<w:footnoteReference "));
		assertEquals(1, count(resolved(out, false), "<w:footnoteReference "));
		assertEquals(java.util.Arrays.asList("Marbun delko vantis.", "Torvan lisk orden."), paragraphs(resolved(out, false)));
		List<CTFtnEdn> notes = newer.getMainDocumentPart().getFootnotesPart().getContents().getFootnote();
		assertEquals(1, notes.size());
		assertEquals(2, older.getMainDocumentPart().getFootnotesPart().getContents().getFootnote().size());
		d.addComposedParts(newer);
		assertEquals(2, notes.size());
		assertEquals(BigInteger.valueOf(2), notes.get(1).getId());
		String note = noteXml(newer, 1);
		assertEquals(note, 1, count(note, "<w:del [^>]*>\\s*<w:r>\\s*<w:delText[^>]*> Nota of the older, two.</w:delText>"));
		assertEquals(note, 0, count(note, "<w:t[ >]"));
		// the older document's own note is as it was
		assertEquals(0, count(XmlUtils.marshaltoString(older.getMainDocumentPart().getFootnotesPart().getContents(), true, false), "<w:del "));
	}

	/**
	 * An emoji in a deleted note: Word writes it as mc:AlternateContent in the run (round symex1), and the Fallback of
	 * a deleted one as w:delText (round symex5, 2026-12-22).  Until 17.3.10 the composed note's emoji kept its w:t.
	 */
	@Test
	public void aDeletedNotesEmojiIsDeletedText() throws Exception {
		String emoji = "<w:r><mc:AlternateContent><mc:Choice Requires=\"w16se\"><w16se:symEx w16se:font=\"Segoe UI Emoji\" w16se:char=\"1F600\"/>"
				+ "</mc:Choice><mc:Fallback><w:t>\uD83D\uDE00</w:t></mc:Fallback></mc:AlternateContent></w:r>";
		WordprocessingMLPackage older = withFootnoteContent(t(" Nota of the older, one."), t(" Nota of the older, two ") + emoji);
		WordprocessingMLPackage newer = withFootnotes("Nota of the newer.");
		Differencer d = new Differencer();
		redline(d, body(FIRST), body(FIRST, noteParagraph(2)), newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		d.addComposedParts(newer);
		String note = noteXml(newer, 1);
		assertEquals(note, 1, count(note, "<mc:Fallback>\\s*<w:delText[^>]*>\uD83D\uDE00</w:delText>\\s*</mc:Fallback>"));
		assertEquals(note, 0, count(note, "<w:t[ >]"));
	}

	/** A package whose footnotes hold this run content, after each one's w:footnoteRef */
	private static WordprocessingMLPackage withFootnoteContent(String... runs) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		FootnotesPart part = new FootnotesPart();
		CTFootnotes footnotes = new CTFootnotes();
		for (int i = 0; i < runs.length; i++) {
			footnotes.getFootnote().add((CTFtnEdn) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnote " + NS
					+ " xmlns:w16se=\"http://schemas.microsoft.com/office/word/2015/wordml/symex\" w:id=\"" + (i + 1) + "\"><w:p><w:r><w:footnoteRef/></w:r>"
					+ runs[i] + "</w:p></w:footnote>", org.docx4j.jaxb.Context.jc, CTFtnEdn.class)));
		}
		part.setJaxbElement(footnotes);
		pkg.getMainDocumentPart().addTargetPart(part);
		return pkg;
	}

	/** The newer document has no notes part: one is made for the composed note, with the two separator notes */
	@Test
	public void aNoteComposedIntoAPackageWithNoNotesPart() throws Exception {
		WordprocessingMLPackage older = withFootnotes("Nota of the older."), newer = WordprocessingMLPackage.createPackage();
		Differencer d = new Differencer();
		String out = redline(d, body(FIRST), body(FIRST, noteParagraph(1)), newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		assertEquals(out, 1, count(out, "<w:footnoteReference w:id=\"1\"/>"));
		assertEquals(null, newer.getMainDocumentPart().getFootnotesPart());
		d.addComposedParts(newer);
		String notes = XmlUtils.marshaltoString(newer.getMainDocumentPart().getFootnotesPart().getContents(), true, false);
		assertEquals(notes, 3, count(notes, "<w:footnote[ >]"));
		assertEquals(notes, 1, count(notes, "<w:footnote [^>]*w:type=\"separator\"[^>]*>") * count(notes, "<w:footnote [^>]*w:type=\"continuationSeparator\"[^>]*>"));
		assertEquals(notes, 1, count(notes, "<w:delText[^>]*> Nota of the older.</w:delText>"));
		// and the package saves and loads, the notes part with it
		java.io.ByteArrayOutputStream saved = new java.io.ByteArrayOutputStream();
		newer.save(saved);
		WordprocessingMLPackage again = WordprocessingMLPackage.load(new java.io.ByteArrayInputStream(saved.toByteArray()));
		assertEquals(3, again.getMainDocumentPart().getFootnotesPart().getContents().getFootnote().size());
	}

	/**
	 * A notes part made for the redline saves the same each time (CR-096 phase 7).  Where the document uses
	 * w14:paraId, a save gives one to every paragraph lacking it, at random; the part's two separator paragraphs are
	 * given ids of the comparison's own, so that the redline is the same from one run to the next, as its notes carried
	 * from the older document keep theirs.
	 */
	@Test
	public void aNotesPartMadeForTheRedlineSavesTheSameEachTime() throws Exception {
		String first = null;
		for (int run = 0; run < 2; run++) {
			WordprocessingMLPackage older = withFootnotes("Nota of the older."), newer = WordprocessingMLPackage.createPackage();
			((P) older.getMainDocumentPart().getFootnotesPart().getContents().getFootnote().get(0).getContent().get(0)).setParaId("1C2D3E4F");
			P withId = new P(); // the document uses the ids
			withId.setParaId("0A1B2C3D");
			newer.getMainDocumentPart().getContent().add(withId);
			Differencer.nextId = 0;
			Differencer d = new Differencer();
			redline(d, body(FIRST), body(FIRST, noteParagraph(1)), newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
			d.addComposedParts(newer);
			String notes = savedPart(newer, "word/footnotes.xml");
			assertEquals(notes, 1, count(notes, "<w:footnote [^>]*w:type=\"separator\"[^>]*>\\s*<w:p [^>]*w14:paraId=\"5E9A0001\""));
			assertEquals(notes, 1, count(notes, "<w:footnote [^>]*w:type=\"continuationSeparator\"[^>]*>\\s*<w:p [^>]*w14:paraId=\"5E9A0002\""));
			assertEquals(notes, 1, count(notes, "w14:paraId=\"1C2D3E4F\""));
			if (first == null) first = notes;
			else assertEquals(first, notes);
		}
	}

	/** Where nothing uses w14:paraId, the separators of a notes part made for the redline are given none, as a save gives none */
	@Test
	public void aNotesPartMadeForTheRedlineHasNoIdsWhereNothingUsesThem() throws Exception {
		WordprocessingMLPackage older = withFootnotes("Nota of the older."), newer = WordprocessingMLPackage.createPackage();
		Differencer d = new Differencer();
		redline(d, body(FIRST), body(FIRST, noteParagraph(1)), newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		d.addComposedParts(newer);
		String notes = savedPart(newer, "word/footnotes.xml");
		assertEquals(notes, 0, count(notes, "paraId"));
	}

	/** A part of the package as a save writes it */
	private static String savedPart(WordprocessingMLPackage pkg, String name) throws Exception {
		java.io.ByteArrayOutputStream saved = new java.io.ByteArrayOutputStream();
		pkg.save(saved);
		java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(saved.toByteArray()));
		for (java.util.zip.ZipEntry e; (e = zip.getNextEntry()) != null;) {
			if (name.equals(e.getName())) return new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		}
		throw new AssertionError(name + " not saved");
	}

	/**
	 * Every w:id of a revision is one of its own across all a comparison writes: the redline's body, its moves'
	 * ranges among them (CR-096 phase 6), and the notes composed for it, which go into another part.  Word refuses a
	 * document in which two revisions share an id.
	 */
	@Test
	public void idsAreUniqueAcrossTheBodyItsMovesAndTheComposedNotes() throws Exception {
		WordprocessingMLPackage older = withFootnotes("Nota of the older."), newer = withFootnotes("Nota of the newer.");
		String moved = p(t("Kelso lumen mirza norba oswin.")), one = p(t("Filler one stands here unchanged in both documents compared.")),
				two = p(t("Filler two stands here unchanged as well and says another thing."));
		Differencer d = new Differencer();
		String out = redline(d, body(FIRST, one, two, moved, p(t("Wholly new, with a note") + r("<w:footnoteReference w:id=\"1\"/>") + t("."))),
				body(FIRST, moved, one, two, noteParagraph(1)), newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		assertEquals(out, 1, count(out, "<w:moveFromRangeStart ") * count(out, "<w:moveToRangeStart "));
		d.addComposedParts(newer);
		String notes = XmlUtils.marshaltoString(newer.getMainDocumentPart().getFootnotesPart().getContents(), true, false);
		assertTrue(notes, count(notes, "<w:del ") > 0 && count(notes, "<w:ins ") > 0);
		java.util.Set<String> ids = new java.util.HashSet<String>();
		Matcher m = Pattern.compile("<w:(ins|del|moveFrom|moveTo|moveFromRangeStart|moveToRangeStart|rPrChange|pPrChange)\\b[^>]*?w:id=\"(\\d+)\"").matcher(out + notes);
		int revisions = 0;
		while (m.find()) {
			revisions++;
			assertTrue("the w:id " + m.group(2) + " twice, in\n" + out + "\n" + notes, ids.add(m.group(2)));
		}
		assertTrue(out, revisions >= 8);
	}

	/**
	 * A carried note keeps markup of the namespaces its own notes part declared ignorable (a w14:paraId on its
	 * paragraph): the redline's notes part declares them ignorable too, one made for the note as one the newer
	 * document had.  A part made without it had w14:paraId where the schema allows none.
	 */
	@Test
	public void aComposedNotesIgnorableNamespaces() throws Exception {
		for (int made = 0; made < 2; made++) {
			WordprocessingMLPackage older = withFootnotes("Nota of the older."), newer = made == 1 ? WordprocessingMLPackage.createPackage() : withFootnotes("Nota of the newer.");
			CTFootnotes notes = older.getMainDocumentPart().getFootnotesPart().getContents();
			notes.setIgnorable("w14 w15");
			((org.docx4j.wml.P) notes.getFootnote().get(0).getContent().get(0)).setParaId("1A2B3C4D");
			Differencer d = new Differencer();
			redline(d, body(FIRST), body(FIRST, noteParagraph(1)), newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
			d.addComposedParts(newer);
			java.io.ByteArrayOutputStream saved = new java.io.ByteArrayOutputStream();
			newer.save(saved);
			String xml = null;
			java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(saved.toByteArray()));
			for (java.util.zip.ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
				if (!e.getName().equals("word/footnotes.xml")) continue;
				java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
				byte[] buffer = new byte[4096];
				for (int n = zip.read(buffer); n > 0; n = zip.read(buffer)) b.write(buffer, 0, n);
				xml = new String(b.toByteArray(), "UTF-8");
			}
			String rootTag = xml.substring(xml.indexOf("<w:footnotes"), xml.indexOf('>', xml.indexOf("<w:footnotes")));
			assertTrue(rootTag, Pattern.compile("mc:Ignorable=\"[^\"]*\\bw14\\b[^\"]*\"").matcher(rootTag).find());
			assertTrue(rootTag, Pattern.compile("mc:Ignorable=\"[^\"]*\\bw15\\b[^\"]*\"").matcher(rootTag).find());
			assertTrue(rootTag, rootTag.contains("xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\"") && rootTag.contains("xmlns:mc="));
			assertEquals(xml, 1, count(xml, "w14:paraId=\"1A2B3C4D\""));
			WordprocessingMLPackage again = WordprocessingMLPackage.load(new java.io.ByteArrayInputStream(saved.toByteArray()));
			assertEquals(made == 1 ? 3 : 2, again.getMainDocumentPart().getFootnotesPart().getContents().getFootnote().size());
		}
	}

	/** Where the documents' relationships aren't given, a deleted note's reference is left out: it would name no note */
	@Test
	public void aNoteReferenceDeletedWithoutItsNote() throws Exception {
		String out = redline(body(FIRST), body(FIRST, noteParagraph(1)));
		assertEquals(out, 0, count(out, "<w:footnoteReference "));
		assertEquals(java.util.Arrays.asList("Marbun delko vantis.", "Torvan lisk orden."), paragraphs(resolved(out, false)));
	}

	// --- a VML text box ---------------------------------------------------------------------------------------------

	private static final String TEXT_BOX = p(r("<w:pict><v:shape id=\"Box 1\" o:spid=\"_x0000_s1026\" type=\"#_x0000_t202\" style=\"position:absolute;width:200pt;height:40pt\">"
			+ "<v:textbox><w:txbxContent><w:p><w:r><w:t xml:space=\"preserve\">Pelda sumet kesh.</w:t></w:r></w:p></w:txbxContent></v:textbox></v:shape></w:pict>"));

	/**
	 * A paragraph holding only a VML text box, deleted: the w:pict whole in a deleted run, the shape's attributes as
	 * they were (its style with no namespace, its o:spid), and its own paragraph marked deleted, mark and text.
	 */
	@Test
	public void aVmlTextBoxDeleted() throws Exception {
		for (String newerSecond : new String[] { null, p(t("Dosk fenn ubrik sollan.")) }) {
			String out = newerSecond == null ? redline(body(FIRST), body(FIRST, TEXT_BOX)) : redline(body(FIRST, newerSecond), body(FIRST, TEXT_BOX));
			assertEquals(out, 1, count(out, "<w:del [^>]*>\\s*<w:r>\\s*<w:pict>\\s*<v:shape "));
			String shape = out.substring(out.indexOf("<v:shape"), out.indexOf(">", out.indexOf("<v:shape")));
			assertTrue(shape, shape.contains(" style=\"position:absolute;width:200pt;height:40pt\"") && shape.contains(" id=\"Box 1\"")
					&& shape.contains(" type=\"#_x0000_t202\"") && shape.contains(":spid=\"_x0000_s1026\""));
			assertEquals(out, 1, count(out, "<w:txbxContent>\\s*<w:p>\\s*<w:pPr>\\s*<w:rPr>\\s*<w:del [^>]*/>\\s*</w:rPr>\\s*</w:pPr>\\s*<w:del [^>]*>\\s*<w:r>\\s*<w:delText[^>]*>Pelda sumet kesh.</w:delText>"));
			String accepted = resolved(out, true), rejected = resolved(out, false);
			assertEquals(accepted, 0, count(accepted, "<w:pict"));
			assertEquals(rejected, 1, count(rejected, "<w:pict"));
			assertEquals(java.util.Arrays.asList("Marbun delko vantis.", "Pelda sumet kesh."), paragraphs(rejected));
			if (newerSecond != null) assertEquals(java.util.Arrays.asList("Marbun delko vantis.", "Dosk fenn ubrik sollan."), paragraphs(accepted));
		}
	}

	/** The same inserted: the w:pict's run in a w:ins, its paragraph marked inserted; rejecting leaves no shape */
	@Test
	public void aVmlTextBoxInserted() throws Exception {
		String out = redline(body(FIRST, TEXT_BOX), body(FIRST));
		assertEquals(out, 1, count(out, "<w:ins [^>]*>\\s*<w:r>\\s*<w:pict>\\s*<v:shape "));
		assertEquals(out, 1, count(out, "<w:txbxContent>\\s*<w:p>\\s*<w:pPr>\\s*<w:rPr>\\s*<w:ins [^>]*/>"));
		assertEquals(1, count(resolved(out, true), "<w:pict"));
		assertEquals(0, count(resolved(out, false), "<w:pict"));
		assertEquals(java.util.Arrays.asList("Marbun delko vantis.", "Pelda sumet kesh."), paragraphs(resolved(out, true)));
	}

	// --- a simple field ---------------------------------------------------------------------------------------------

	private static final String FIELD = p(t("Orrin pelda ") + "<w:fldSimple w:instr=\" PAGE   \\* MERGEFORMAT \">" + r("<w:rPr><w:noProof/></w:rPr><w:t>7</w:t>") + "</w:fldSimple>");

	/** A simple field deleted is a complex field in w:del: begin, w:delInstrText, separate, its result, end */
	@Test
	public void aSimpleFieldDeleted() throws Exception {
		String out = redline(body(FIRST), body(FIRST, FIELD));
		assertEquals(out, 0, count(out, "<w:fldSimple"));
		String del = "<w:del [^>]*>\\s*<w:r>\\s*<w:rPr>\\s*<w:noProof/>\\s*</w:rPr>\\s*";
		assertEquals(out, 1, count(out, del + "<w:fldChar w:fldCharType=\"begin\"/>\\s*</w:r>\\s*</w:del>\\s*" + del + "<w:delInstrText xml:space=\"preserve\"> PAGE   \\\\\\* MERGEFORMAT </w:delInstrText>\\s*</w:r>\\s*</w:del>\\s*"
				+ del + "<w:fldChar w:fldCharType=\"separate\"/>\\s*</w:r>\\s*</w:del>\\s*" + del + "<w:delText[^>]*>7</w:delText>\\s*</w:r>\\s*</w:del>\\s*" + del + "<w:fldChar w:fldCharType=\"end\"/>"));
		assertEquals(0, count(resolved(out, true), "<w:fldChar"));
		String rejected = resolved(out, false);
		assertEquals(rejected, 3, count(rejected, "<w:fldChar"));
		assertEquals(rejected, 1, count(rejected, "<w:instrText[^>]*> PAGE   \\\\\\* MERGEFORMAT </w:instrText>"));
		assertEquals(java.util.Arrays.asList("Marbun delko vantis.", "Orrin pelda 7"), paragraphs(rejected));
	}

	/** A simple field inserted is a complex field in w:ins; rejecting leaves no field */
	@Test
	public void aSimpleFieldInserted() throws Exception {
		String out = redline(body(FIRST, FIELD), body(FIRST));
		assertEquals(out, 0, count(out, "<w:fldSimple"));
		String ins = "<w:ins [^>]*>\\s*<w:r>\\s*<w:rPr>\\s*<w:noProof/>\\s*</w:rPr>\\s*";
		assertEquals(out, 1, count(out, ins + "<w:fldChar w:fldCharType=\"begin\"/>\\s*</w:r>\\s*</w:ins>\\s*" + ins + "<w:instrText xml:space=\"preserve\"> PAGE   \\\\\\* MERGEFORMAT </w:instrText>\\s*</w:r>\\s*</w:ins>\\s*"
				+ ins + "<w:fldChar w:fldCharType=\"separate\"/>\\s*</w:r>\\s*</w:ins>\\s*" + ins + "<w:t[^>]*>7</w:t>\\s*</w:r>\\s*</w:ins>\\s*" + ins + "<w:fldChar w:fldCharType=\"end\"/>"));
		assertEquals(3, count(resolved(out, true), "<w:fldChar"));
		assertEquals(0, count(resolved(out, false), "<w:fldChar|<w:instrText"));
		assertEquals(java.util.Arrays.asList("Marbun delko vantis.", "Orrin pelda 7"), paragraphs(resolved(out, true)));
	}

	// --- an object, a chart, a diagram: their parts -----------------------------------------------------------------

	private static Relationship add(org.docx4j.openpackaging.Base to, String name, String type) throws Exception {
		BinaryPart part = new BinaryPart(new PartName(name));
		part.setBinaryData(name.getBytes("UTF-8"));
		part.setRelationshipType(type);
		part.setContentType(new org.docx4j.openpackaging.contenttype.ContentType("application/octet-stream"));
		return to.addTargetPart(part);
	}

	private static final String RELATIONSHIPS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";

	/** The parts composed for the redline, by the id each is to have */
	private static Map<String, Part> composed(Differencer d) {
		Map<String, Part> out = new java.util.HashMap<String, Part>();
		for (Map.Entry<Relationship, Part> e : d.getComposedRels().entrySet()) out.put(e.getKey().getId(), e.getValue());
		return out;
	}

	/**
	 * An embedded object deleted, its run's mc:AlternateContent holding Word's VML form in the Choice: the Choice's
	 * w:object in the deleted run, no alternate content, its picture and its embedded part composed from the older
	 * document's relationships.
	 */
	@Test
	public void anObjectInAlternateContentDeleted() throws Exception {
		WordprocessingMLPackage older = WordprocessingMLPackage.createPackage(), newer = WordprocessingMLPackage.createPackage();
		String image = add(older.getMainDocumentPart(), "/word/media/image7.png", RELATIONSHIPS + "/image").getId();
		String sheet = add(older.getMainDocumentPart(), "/word/embeddings/Sheet7.xlsx", RELATIONSHIPS + "/package").getId();
		String object = p(r("<mc:AlternateContent><mc:Choice Requires=\"v\"><w:object w:dxaOrig=\"7241\" w:dyaOrig=\"2928\">"
				+ "<v:shape id=\"_x0000_i1025\" style=\"width:362pt;height:146pt\" o:ole=\"\"><v:imagedata r:id=\"" + image + "\" o:title=\"\"/></v:shape>"
				+ "<o:OLEObject Type=\"Embed\" ProgID=\"Excel.Sheet.12\" ShapeID=\"_x0000_i1025\" DrawAspect=\"Content\" ObjectID=\"_1845224178\" r:id=\"" + sheet + "\"/>"
				+ "</w:object></mc:Choice><mc:Fallback><w:object><w:drawing><wp:inline><wp:extent cx=\"100\" cy=\"100\"/><wp:docPr id=\"3\" name=\"Object 3\"/>"
				+ "<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"/></a:graphic></wp:inline></w:drawing>"
				+ "<w:objectEmbed w:drawAspect=\"content\" r:id=\"" + sheet + "\" w:progId=\"Excel.Sheet.12\" w:shapeId=\"3\" w:fieldCodes=\"\"/></w:object></mc:Fallback></mc:AlternateContent>"));
		Differencer d = new Differencer();
		String out = redline(d, body(FIRST), body(FIRST, object), newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		assertEquals(out, 0, count(out, "AlternateContent"));
		assertEquals(out, 1, count(out, "<w:del [^>]*>\\s*<w:r>\\s*<w:object [^>]*w:dxaOrig=\"7241\""));
		assertEquals(out, 1, count(out, "<v:shape [^>]*style=\"width:362pt;height:146pt\""));
		assertEquals(out, 1, count(out, "<v:imagedata [^>]*r:id=\"" + image + "RX\""));
		assertEquals(out, 1, count(out, "<o:OLEObject [^>]*ProgID=\"Excel.Sheet.12\"[^>]*/>"));
		assertEquals(out, 1, count(out, "<o:OLEObject [^>]*r:id=\"" + sheet + "RX\""));
		Map<String, Part> composed = composed(d);
		assertEquals("/word/media/image7.png", composed.get(image + "RX").getPartName().getName());
		assertEquals("/word/embeddings/Sheet7.xlsx", composed.get(sheet + "RX").getPartName().getName());
		assertEquals(2, composed.size());
	}

	private static String drawing(String graphicData) {
		return p(r("<w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\"><wp:extent cx=\"5486400\" cy=\"3200400\"/><wp:docPr id=\"4\" name=\"Graphic 4\"/>"
				+ "<a:graphic>" + graphicData + "</a:graphic></wp:inline></w:drawing>"));
	}

	/**
	 * A chart, and a diagram, deleted: c:chart keeps its r:id and dgm:relIds its four, each composed from the older
	 * document's relationships under a new id; the chart part's own parts (its workbook) go with it.
	 */
	@Test
	public void aChartAndADiagramDeleted() throws Exception {
		WordprocessingMLPackage older = WordprocessingMLPackage.createPackage(), newer = WordprocessingMLPackage.createPackage();
		Relationship chart = add(older.getMainDocumentPart(), "/word/charts/chart7.xml", RELATIONSHIPS + "/chart");
		Part chartPart = older.getMainDocumentPart().getRelationshipsPart().getPart(chart);
		add(chartPart, "/word/embeddings/Book7.xlsx", RELATIONSHIPS + "/package");
		String[] kinds = { "dm", "lo", "qs", "cs" }, types = { "diagramData", "diagramLayout", "diagramQuickStyle", "diagramColors" };
		StringBuilder relIds = new StringBuilder();
		List<String> ids = new ArrayList<String>();
		for (int k = 0; k < 4; k++) {
			ids.add(add(older.getMainDocumentPart(), "/word/diagrams/" + kinds[k] + "7.xml", RELATIONSHIPS + "/" + types[k]).getId());
			relIds.append(" r:").append(kinds[k]).append("=\"").append(ids.get(k)).append('"');
		}
		String chartParagraph = drawing("<a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/chart\"><c:chart r:id=\"" + chart.getId() + "\"/></a:graphicData>");
		String diagramParagraph = drawing("<a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/diagram\"><dgm:relIds" + relIds + "/></a:graphicData>");
		Differencer d = new Differencer();
		String out = redline(d, body(FIRST), body(FIRST, chartParagraph, diagramParagraph), newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		assertEquals(out, 2, count(out, "<w:del [^>]*>\\s*<w:r>\\s*<w:drawing>"));
		assertEquals(out, 1, count(out, "<c:chart [^>]*r:id=\"" + chart.getId() + "RX\""));
		Map<String, Part> composed = composed(d);
		assertEquals(5, composed.size());
		assertEquals("/word/charts/chart7.xml", composed.get(chart.getId() + "RX").getPartName().getName());
		for (int k = 0; k < 4; k++) {
			assertEquals(out, 1, count(out, "<dgm:relIds [^>]*r:" + kinds[k] + "=\"" + ids.get(k) + "RX\""));
			assertEquals("/word/diagrams/" + kinds[k] + "7.xml", composed.get(ids.get(k) + "RX").getPartName().getName());
		}
		// the drawing's own attributes, which have no namespace, are as they were
		assertEquals(out, 2, count(out, "<wp:extent [^>]*cx=\"5486400\""));
		assertEquals(out, 0, count(out, "<c:chart [^>]* id=|<c:chart id="));
	}

	/**
	 * What the comparison composed goes into the redline's package with one call: a chart with the workbook it
	 * names, where the package already holds a part of the workbook's name (the workbook is renamed, its content
	 * its own) and has no content type for it (one is registered); the package then saves and loads.
	 */
	@Test
	public void composedPartsAreAddedWithThePartsTheyName() throws Exception {
		WordprocessingMLPackage older = WordprocessingMLPackage.createPackage(), newer = WordprocessingMLPackage.createPackage();
		Relationship chart = add(older.getMainDocumentPart(), "/word/charts/chart7.bin", RELATIONSHIPS + "/chart");
		Part chartPart = older.getMainDocumentPart().getRelationshipsPart().getPart(chart);
		Relationship book = add(chartPart, "/word/embeddings/Book7.xlsx", RELATIONSHIPS + "/package");
		((BinaryPart) chartPart.getRelationshipsPart().getPart(book)).setBinaryData("the older's workbook".getBytes("UTF-8"));
		Relationship taken = add(newer.getMainDocumentPart(), "/word/embeddings/Book7.xlsx", RELATIONSHIPS + "/package");
		((BinaryPart) newer.getMainDocumentPart().getRelationshipsPart().getPart(taken)).setBinaryData("the newer's own".getBytes("UTF-8"));
		String chartParagraph = drawing("<a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/chart\"><c:chart r:id=\"" + chart.getId() + "\"/></a:graphicData>");
		Differencer d = new Differencer();
		String out = redline(d, body(FIRST), body(FIRST, chartParagraph), newer.getMainDocumentPart().getRelationshipsPart(), older.getMainDocumentPart().getRelationshipsPart());
		d.addComposedParts(newer);
		newer.getMainDocumentPart().getJaxbElement().setBody(((Document) XmlUtils.unmarshalString("<w:document " + NS + ">" + out.substring(out.indexOf("<w:body")) + "</w:document>")).getBody());
		java.io.ByteArrayOutputStream saved = new java.io.ByteArrayOutputStream();
		newer.save(saved);
		Map<String, String> entries = new java.util.TreeMap<String, String>();
		java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(saved.toByteArray()));
		for (java.util.zip.ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
			java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
			byte[] buffer = new byte[4096];
			for (int n = zip.read(buffer); n > 0; n = zip.read(buffer)) b.write(buffer, 0, n);
			entries.put(e.getName(), new String(b.toByteArray(), "UTF-8"));
		}
		assertEquals("the newer's own", entries.get("word/embeddings/Book7.xlsx"));
		String renamed = null;
		for (String name : entries.keySet()) {
			if (name.startsWith("word/embeddings/") && !name.equals("word/embeddings/Book7.xlsx")) renamed = name;
		}
		assertTrue(entries.keySet().toString(), renamed != null);
		assertEquals("the older's workbook", entries.get(renamed));
		// the chart's relationship names the renamed workbook, the document's the chart, and both have content types
		String chartRels = entries.get("word/charts/_rels/chart7.bin.rels");
		assertTrue(chartRels, chartRels.contains("Target=\"../embeddings/" + renamed.substring("word/embeddings/".length()) + "\"") && chartRels.contains("Id=\"" + book.getId() + "\""));
		assertTrue(entries.get("word/_rels/document.xml.rels"), entries.get("word/_rels/document.xml.rels").contains("Id=\"" + chart.getId() + "RX\""));
		String types = entries.get("[Content_Types].xml");
		assertTrue(types, types.contains("PartName=\"/" + renamed + "\"") && types.contains("PartName=\"/word/charts/chart7.bin\""));
		WordprocessingMLPackage again = WordprocessingMLPackage.load(new java.io.ByteArrayInputStream(saved.toByteArray()));
		assertTrue(again.getParts().getParts().toString(), again.getParts().get(new PartName("/" + renamed)) != null);
	}

	// --- math -------------------------------------------------------------------------------------------------------

	private static final String MATH_FONT = "<w:rPr><w:rFonts w:ascii=\"Cambria Math\" w:hAnsi=\"Cambria Math\"/></w:rPr>";

	private static String mr(String text) {
		return "<m:r>" + MATH_FONT + "<m:t>" + text + "</m:t></m:r>";
	}

	/** (base) to the power: an m:sSup holding an m:d */
	private static String power(String base, String exponent) {
		return "<m:sSup><m:sSupPr><m:ctrlPr>" + MATH_FONT + "</m:ctrlPr></m:sSupPr><m:e><m:d><m:dPr><m:ctrlPr>" + MATH_FONT + "</m:ctrlPr></m:dPr><m:e>" + mr(base)
				+ "</m:e></m:d></m:e><m:sup>" + mr(exponent) + "</m:sup></m:sSup>";
	}

	private static String math(String content) {
		return p("<m:oMathPara><m:oMath>" + content + "</m:oMath></m:oMathPara>");
	}

	/**
	 * An equation deleted or inserted whole: each structure's control properties hold the mark (m:ctrlPr holding
	 * w:del or w:ins, its properties inside), and each run's text is in the mark, inside its m:r (Word's own form).
	 */
	@Test
	public void mathStructuresDeletedAndInserted() throws Exception {
		String equation = math(power("k+n", "z") + mr("="));
		String out = redline(body(FIRST), body(FIRST, equation));
		assertEquals(out, 2, count(out, "<m:ctrlPr>\\s*<w:del [^>]*>\\s*<w:rPr>\\s*<w:rFonts [^>]*/>\\s*</w:rPr>\\s*</w:del>\\s*</m:ctrlPr>"));
		assertEquals(out, 3, count(out, "<m:r>\\s*<w:rPr>.*?</w:rPr>\\s*<w:del [^>]*>\\s*<m:t[^>]*>[^<]*</m:t>\\s*</w:del>\\s*</m:r>"));
		assertEquals(out, 0, count(out, "<w:ins "));
		out = redline(body(FIRST, equation), body(FIRST));
		assertEquals(out, 2, count(out, "<m:ctrlPr>\\s*<w:ins [^>]*>\\s*<w:rPr>\\s*<w:rFonts [^>]*/>\\s*</w:rPr>\\s*</w:ins>\\s*</m:ctrlPr>"));
		assertEquals(out, 3, count(out, "<m:r>\\s*<w:rPr>.*?</w:rPr>\\s*<w:ins [^>]*>\\s*<m:t[^>]*>[^<]*</m:t>\\s*</w:ins>\\s*</m:r>"));
		assertEquals(out, 0, count(out, "<w:del "));
	}

	/**
	 * A structure with a change inside it is replaced: the older structure deleted and the newer inserted, each
	 * with its control properties marked, and no run holding both marks.  What follows it is untouched.
	 */
	@Test
	public void aMathStructureReplaced() throws Exception {
		String out = redline(body(FIRST, math(power("n+k", "z") + mr("=") + power("q", "w"))), body(FIRST, math(power("k+n", "z") + mr("=") + power("q", "w"))));
		assertEquals(out, 3, count(out, "<m:sSup>"));
		assertEquals(out, 2, count(out, "<m:ctrlPr>\\s*<w:del [^>]*>"));
		assertEquals(out, 2, count(out, "<m:ctrlPr>\\s*<w:ins [^>]*>"));
		Matcher runs = Pattern.compile("(?s)<m:r>(.*?)</m:r>").matcher(out);
		List<String> text = new ArrayList<String>();
		while (runs.find()) {
			String run = runs.group(1);
			assertFalse(run, run.contains("<w:ins ") && run.contains("<w:del "));
			text.add((run.contains("<w:del ") ? "-" : run.contains("<w:ins ") ? "+" : "") + run.replaceAll("(?s).*<m:t[^>]*>([^<]*)</m:t>.*", "$1"));
		}
		assertEquals(java.util.Arrays.asList("-k+n", "-z", "+n+k", "+z", "=", "q", "w"), text);
		// the first structure is the deleted one, the second the inserted, the last unmarked
		assertTrue(out, out.indexOf("<w:del ", out.indexOf("<m:sSup>")) < out.indexOf("<w:ins ", out.indexOf("<m:sSup>")));
		String last = out.substring(out.lastIndexOf("<m:sSup>"));
		assertFalse(last, last.contains("<w:ins ") || last.contains("<w:del "));
	}
}
