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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.docx4j.jaxb.Context;
import org.docx4j.jaxb.McLoadMode;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.ResourceUtils;
import org.docx4j.wml.CTFtnEdn;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.RunIns;
import org.junit.Test;

/**
 * All of a document's comments removed (CR-104).  Every comment in these documents says CONFIDENTIAL, so what is
 * checked is the saved file: that word, the markers, and the parts.
 */
public class CommentRemoverTest {

	private static WordprocessingMLPackage load(String name, McLoadMode mode) throws Exception {
		return WordprocessingMLPackage.load(ResourceUtils.getResource("commentRemover/" + name + ".docx"), mode);
	}

	private static Map<String, String> save(WordprocessingMLPackage pkg) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		pkg.save(out);
		Map<String, String> parts = new TreeMap<String, String>();
		try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
			for (ZipEntry e; (e = z.getNextEntry()) != null; ) parts.put(e.getName(), new String(z.readAllBytes(), "UTF-8"));
		}
		assertNotNull("it loads again", WordprocessingMLPackage.load(new ByteArrayInputStream(out.toByteArray())).getMainDocumentPart().getContents());
		return parts;
	}

	private static void assertNoneLeft(String name, Map<String, String> parts) {
		for (Map.Entry<String, String> part : parts.entrySet()) {
			String where = name + " " + part.getKey(), xml = part.getValue();
			assertFalse(where, xml.contains("CONFIDENTIAL"));
			assertFalse(where, xml.contains("<w:commentR"));
			// nor the parts, their relationships or their content types
			assertFalse(where, part.getKey().matches(".*/(comments|documenttasks).*"));
			assertFalse(where, xml.matches("(?s).*(relationships/comments|relationships/documenttasks|wordprocessingml\\.comments|documenttasks\\+xml).*"));
		}
	}

	/** Removes them from the document in both load modes; the parts of the second's save. */
	private static Map<String, String> remove(String name, int expected) throws Exception {
		Map<String, String> parts = null;
		for (McLoadMode mode : McLoadMode.values()) {
			WordprocessingMLPackage pkg = load(name, mode);
			assertEquals(name, expected, CommentRemover.removeAll(pkg));
			parts = save(pkg);
			assertNoneLeft(name + " " + mode, parts);
			assertEquals("and again", 0, CommentRemover.removeAll(pkg));
		}
		return parts;
	}

	@Test
	public void repliesAndResolvedOnes() throws Exception {
		Map<String, String> parts = remove("replies", 3);
		assertTrue(parts.get("word/document.xml").contains("commented"));
		assertFalse("no tracked change needs the people", parts.containsKey("word/people.xml"));
		for (String xml : parts.values()) assertFalse(xml.contains("Bob Sample"));
	}

	@Test
	public void trackedInsertions() throws Exception {
		Map<String, String> parts = remove("tracked", 2);
		String xml = parts.get("word/document.xml");
		assertTrue(xml.contains("Inserted text"));
		assertTrue(xml.contains("Inserted and commented"));
		assertFalse("the insertion of a reference goes", xml.contains("w:id=\"902\""));
		assertTrue("one that was empty is left", xml.contains("w:id=\"950\""));
		// as Word's own Delete All Comments leaves it (round cr104-w2)
		assertTrue("who made the changes is still named", parts.get("word/people.xml").contains("Ann Example"));
		assertFalse("who only commented is not", parts.get("word/people.xml").contains("Bob Sample"));
	}

	@Test
	public void inATableAndAFootnote() throws Exception {
		Map<String, String> parts = remove("table-and-note", 2);
		assertTrue(parts.get("word/footnotes.xml").contains(" A note"));
	}

	/** Bob commented, and changed a footnote: he stays, by the name as the change has it; Ann only commented */
	@Test
	public void whoeverChangedAnyStoryStaysNamed() throws Exception {
		WordprocessingMLPackage pkg = load("table-and-note", McLoadMode.WORD);
		RunIns ins = Context.getWmlObjectFactory().createRunIns();
		ins.setId(java.math.BigInteger.valueOf(960));
		ins.setAuthor("Bob Sample");
		R run = Context.getWmlObjectFactory().createR();
		run.getContent().add(Context.getWmlObjectFactory().createBr());
		ins.getCustomXmlOrSmartTagOrSdt().add(run);
		List<CTFtnEdn> notes = pkg.getMainDocumentPart().getFootnotesPart().getContents().getFootnote();
		((P) notes.get(notes.size() - 1).getContent().get(0)).getContent().add(ins);

		assertEquals(2, CommentRemover.removeAll(pkg));
		Map<String, String> parts = save(pkg);
		assertNoneLeft("table-and-note", parts);
		assertTrue(parts.get("word/people.xml").contains("Bob Sample"));
		assertFalse(parts.get("word/people.xml").contains("Ann Example"));
	}

	@Test
	public void inATextBox() throws Exception {
		Map<String, String> parts = remove("text-box", 1);
		assertEquals("both branches keep their text", 3, parts.get("word/document.xml").split("Boxed", -1).length);
	}

	@Test
	public void markersWithNoEntryAndAnEntryWithNoMarkers() throws Exception {
		assertTrue(remove("orphans", 1).get("word/document.xml").contains("Markers with no entry"));
	}

	@Test
	public void assignedTasks() throws Exception {
		for (String xml : remove("tasks", 1).values()) assertFalse(xml.contains("example.com"));
	}

	@Test
	public void inTheGlossaryDocument() throws Exception {
		assertTrue(remove("glossary", 1).get("word/glossary/document.xml").contains("A building block"));
	}

	@Test
	public void noComments() throws Exception {
		remove("none", 0);
	}

	/** Extended parts whose comments part is gone still name people and times */
	@Test
	public void extendedPartsWithNoCommentsPart() throws Exception {
		WordprocessingMLPackage pkg = load("replies", McLoadMode.WORD);
		new Removals(pkg).dropPart(pkg.getMainDocumentPart(), pkg.getMainDocumentPart().getCommentsPart(),
				org.docx4j.openpackaging.parts.relationships.Namespaces.COMMENTS);
		assertNull(pkg.getMainDocumentPart().getCommentsPart());
		assertNotNull(pkg.getMainDocumentPart().getCommentsExtendedPart());
		assertEquals(0, CommentRemover.removeAll(pkg));
		assertNoneLeft("replies", save(pkg));
	}

	@Test
	public void trackedChangesListedBeforeAreStale() throws Exception {
		WordprocessingMLPackage pkg = load("tracked", McLoadMode.WORD);
		List<TrackedChange> changes = TrackedChanges.in(pkg);
		CommentRemover.removeAll(pkg);
		try {
			changes.get(0).accept();
			fail("a stale change was accepted");
		} catch (IllegalStateException e) {
			// expected
		}
		TrackedChanges.acceptAll(pkg);
		assertTrue(TrackedChanges.in(pkg).isEmpty());
	}
}
