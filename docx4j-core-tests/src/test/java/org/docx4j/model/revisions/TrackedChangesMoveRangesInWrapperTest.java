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

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.P;
import org.junit.Test;

/**
 * Two moves whose ranges share one wrapper (CR-096 phase 6, section 3.15, UT).  Word's compare writes two sentences
 * of a paragraph moved together as two named ranges inside ONE {@code w:moveFrom} (and one {@code w:moveTo}): the
 * second range's start, and the first range's end, stand inside the wrapper, between its two runs.  Accepting or
 * rejecting gave the right text but left the second range's markers behind: two of them orphans, since the wrapper
 * which would have resolved them went with the first move.
 * <p>
 * The paragraph is Word 16.0.20326's own (its redline of round w16's pair unit16), shortened.
 */
public class TrackedChangesMoveRangesInWrapperTest {

	private static final String REV = " w:author=\"Compare\" w:date=\"2026-12-05T17:37:00Z\"";

	private static String t(String text) {
		return "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	/** Older "One. Two. Three." became "Three. One. Two.": "One. " and "Two." moved, each a range, in one wrapper a side */
	private static final String PARAGRAPH = "<w:p>"
			+ "<w:moveFromRangeStart w:id=\"32\"" + REV + " w:name=\"move247384691\"/>"
			+ "<w:moveFrom w:id=\"33\"" + REV + ">" + t("One. ")
			+ "<w:moveFromRangeStart w:id=\"34\"" + REV + " w:name=\"move247384692\"/><w:moveFromRangeEnd w:id=\"32\"/>"
			+ t("Two.") + "</w:moveFrom><w:moveFromRangeEnd w:id=\"34\"/>"
			+ "<w:del w:id=\"35\"" + REV + "><w:r><w:delText xml:space=\"preserve\"> </w:delText></w:r></w:del>"
			+ t("Three.")
			+ "<w:ins w:id=\"36\"" + REV + ">" + t(" ") + "</w:ins>"
			+ "<w:moveToRangeStart w:id=\"37\"" + REV + " w:name=\"move247384691\"/>"
			+ "<w:moveTo w:id=\"38\"" + REV + ">" + t("One. ")
			+ "<w:moveToRangeStart w:id=\"39\"" + REV + " w:name=\"move247384692\"/><w:moveToRangeEnd w:id=\"37\"/>"
			+ t("Two.") + "</w:moveTo><w:moveToRangeEnd w:id=\"39\"/>"
			+ "</w:p>";

	private static String resolved(boolean accept) throws Exception {
		WordprocessingMLPackage pkg = TrackedChangesTest.withBody(PARAGRAPH);
		if (accept) TrackedChanges.acceptAll(pkg);
		else TrackedChanges.rejectAll(pkg);
		P p = (P) pkg.getMainDocumentPart().getContent().get(0);
		String xml = XmlUtils.marshaltoString(p, true, false);
		assertFalse("no move markup is left: " + xml, xml.contains("move"));
		assertFalse("no tracked change is left: " + xml, xml.contains("<w:ins") || xml.contains("<w:del"));
		StringBuilder text = new StringBuilder();
		for (Object o : org.docx4j.TraversalUtil.getChildrenImpl(p)) {
			text.append(org.docx4j.TextUtils.getText(o));
		}
		return text.toString();
	}

	@Test
	public void acceptedBothMovesGoWithTheirMarkers() throws Exception {
		assertEquals("Three. One. Two.", resolved(true));
	}

	@Test
	public void rejectedBothMovesGoWithTheirMarkers() throws Exception {
		assertEquals("One. Two. Three.", resolved(false));
	}
}
