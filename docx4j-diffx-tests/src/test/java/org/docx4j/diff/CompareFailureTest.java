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
import static org.junit.Assert.fail;

import java.io.StringWriter;

import javax.xml.transform.stream.StreamResult;

import org.junit.Test;

/**
 * A compare that fails says so (CR-096 phase 1): until 17.3.8 Differencer printed the exception and went on, so the
 * caller got an empty redline it couldn't tell from an empty difference.
 */
public class CompareFailureTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:dfx=\"http://www.topologi.com/2005/Diff-X\""
			+ " xmlns:del=\"http://www.topologi.com/2005/Diff-X/Delete\""
			+ " xmlns:ins=\"http://www.topologi.com/2005/Diff-X\"";

	/**
	 * diffx's output for a range isn't well-formed (the shape seen: a deleted table written inside an inserted
	 * paragraph's properties, the paragraph never closed): the compare throws, naming the cause, and writes nothing.
	 */
	@Test
	public void malformedDiffxOutputThrows() {
		String malformed = "<w:body " + NS + "><w:p dfx:insert=\"true\"><w:pPr dfx:insert=\"true\">"
				+ "<w:tbl dfx:delete=\"true\"><w:tr><w:tc><w:p><w:r><w:t>old</w:t></w:r></w:p></w:tc></w:tr></w:tbl>"
				+ "<w:jc w:val=\"center\"/></w:pPr></w:body>";
		StringWriter sw = new StringWriter();
		try {
			new Differencer().toWML(malformed, new StreamResult(sw), "test", GoldenOutputTest.fixedDate(), null, null);
			fail("no exception; the result was: " + sw);
		} catch (RuntimeException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("isn't well-formed"));
			assertEquals("", sw.toString());
		}
	}
}
