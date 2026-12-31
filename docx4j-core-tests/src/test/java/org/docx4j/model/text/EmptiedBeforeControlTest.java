/*
 *  Copyright 2027, Plutext Pty Ltd.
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
package org.docx4j.model.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.docx4j.XmlUtils;
import org.docx4j.model.revisions.TrackedChangeFilter;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * A paragraph deleted whole just before a block content control goes, as in Word (CR-043 section 17, check 54 case 9),
 * whoever deleted its mark and whoever its text: with two authors they are two changes, and the mark's is resolved while
 * the text is still there.
 */
public class EmptiedBeforeControlTest {

	private static final String WHEN = " w:date='2025-01-02T03:04:00Z'";
	private static final String CONTROL = "<w:sdt><w:sdtContent><w:p><w:r><w:t>control</w:t></w:r></w:p></w:sdtContent></w:sdt>";
	private static final String TABLE = "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w='4000'/></w:tblGrid><w:tr><w:tc><w:p><w:r><w:t>control"
			+ "</w:t></w:r></w:p></w:tc></w:tr></w:tbl>";

	/** @param change ins or del */
	private static WordprocessingMLPackage doc(String change, String markBy, String runs, String next) throws Exception {
		return MiniDocx.body("<w:p><w:r><w:t>before</w:t></w:r></w:p><w:p><w:pPr><w:rPr><w:" + change + " w:id='1' w:author='" + markBy + "'"
				+ WHEN + "/></w:rPr></w:pPr>" + runs + "</w:p>" + next + "<w:p><w:r><w:t>last</w:t></w:r></w:p>").load();
	}

	private static String del(int id, String by, String text) {
		return "<w:del w:id='" + id + "' w:author='" + by + "'" + WHEN + "><w:r><w:delText>" + text + "</w:delText></w:r></w:del>";
	}

	private static String ins(int id, String by, String content) {
		return "<w:ins w:id='" + id + "' w:author='" + by + "'" + WHEN + ">" + content + "</w:ins>";
	}

	private static void goes(String change, String markBy, String runs) throws Exception {
		boolean accept = change.equals("del");
		for (String next : new String[] { CONTROL, TABLE }) {
			WordprocessingMLPackage pkg = doc(change, markBy, runs, next);
			assertEquals("view", "before\ncontrol\nlast\n",
					PlainText.of(Texts.of(pkg, TextOptions.of(accept ? TextView.ACCEPTED : TextView.ORIGINAL))));
			if (accept) TrackedChanges.acceptAll(pkg);
			else TrackedChanges.rejectAll(pkg);
			assertEquals("before\ncontrol\nlast\n", PlainText.of(Texts.of(pkg, new TextOptions())));
			String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
			assertFalse(xml, xml.contains("bookmark"));
		}
	}

	@Test
	public void deletedAndAccepted() throws Exception {
		goes("del", "A", del(2, "A", "gone"));
		goes("del", "A", del(2, "B", "gone"));
		goes("del", "A", del(2, "A", "gone ") + del(3, "B", "too"));
	}

	@Test
	public void insertedAndRejected() throws Exception {
		goes("ins", "A", ins(2, "A", "<w:r><w:t>gone</w:t></w:r>"));
		goes("ins", "A", ins(2, "B", "<w:r><w:t>gone</w:t></w:r>"));
	}

	@Test
	public void insertedThenDeleted() throws Exception {
		goes("del", "A", ins(2, "B", del(3, "A", "gone")));
		goes("del", "A", ins(2, "B", del(3, "B", "gone")));
	}

	@Test
	public void aBookmarkInItGoesWithIt() throws Exception {
		goes("del", "A", "<w:bookmarkStart w:id='9' w:name='b'/>" + del(2, "B", "gone") + "<w:bookmarkEnd w:id='9'/>");
	}

	@Test
	public void textThatIsLeftKeepsTheParagraph() throws Exception {
		WordprocessingMLPackage pkg = doc("del", "A", del(2, "B", "gone ") + "<w:r><w:t>left</w:t></w:r>", CONTROL);
		assertEquals("before\nleft\ncontrol\nlast\n", PlainText.of(Texts.of(pkg, TextOptions.of(TextView.ACCEPTED))));
		TrackedChanges.acceptAll(pkg);
		assertEquals("before\nleft\ncontrol\nlast\n", PlainText.of(Texts.of(pkg, new TextOptions())));
	}

	@Test
	public void oneAuthorsChangesAlone() throws Exception {
		// only the mark's deletion is accepted: the other author's text is still there, still deleted
		WordprocessingMLPackage pkg = doc("del", "A", del(2, "B", "gone"), CONTROL);
		TrackedChanges.acceptAll(pkg, new TrackedChangeFilter().authors("A"));
		assertEquals(1, TrackedChanges.in(pkg).size());
		assertEquals("before\ngone\ncontrol\nlast\n", PlainText.of(Texts.of(pkg, TextOptions.of(TextView.ORIGINAL))));
	}
}
