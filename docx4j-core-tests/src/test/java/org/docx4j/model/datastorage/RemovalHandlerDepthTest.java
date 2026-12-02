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
package org.docx4j.model.datastorage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.docx4j.TextUtils;
import org.docx4j.XmlUtils;
import org.docx4j.model.datastorage.RemovalHandler.Quantifier;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.BoundedRun;
import org.docx4j.wml.SdtBlock;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.junit.Test;

/**
 * Content controls are removed from a part nested as deeply as the parsers' limit (512) allows, on a thread with
 * the JVM's default 1 MB stack: the marshal of the part and the stylesheet both recurse with its nesting, in more
 * stack than that thread has at such a depth (under the C1 compiler the marshal ran out from depth 468 and the
 * stylesheet from 480), and for a part nested deeper than a threshold both now run on a thread with stack for it.
 * A part of ordinary depth is done on the caller's thread, as RemovalHandlerDeepTablesTest and the others show.
 */
public class RemovalHandlerDepthTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static String sdt(String tag, String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"" + tag + "\"/><w:id w:val=\"7\"/></w:sdtPr><w:sdtContent>" + content
				+ "</w:sdtContent></w:sdt>";
	}

	/** Tables nested this many times, each cell ending with a paragraph; innermost, a control around a paragraph */
	private static String tables(int nests) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < nests; i++) sb.append("<w:tbl><w:tblPr/><w:tr><w:tc>");
		// the control, its content and the paragraph's run and text are the five deepest levels
		sb.append(sdt("od:xpath=x1", "<w:p><w:r><w:t>DEEP</w:t></w:r></w:p>"));
		for (int i = 0; i < nests; i++) sb.append("<w:p/></w:tc></w:tr></w:tbl>");
		return sb.append("<w:p/>").toString();
	}

	/** Goes down the nested tables without recursing: how many there are, and what the innermost cell begins with */
	private static Object innermost(List<Object> content, int[] nests) {
		Object o = XmlUtils.unwrap(content.get(0));
		while (o instanceof Tbl) {
			Tr tr = (Tr) XmlUtils.unwrap(((Tbl) o).getContent().get(0));
			Tc tc = (Tc) XmlUtils.unwrap(tr.getContent().get(0));
			nests[0]++;
			o = XmlUtils.unwrap(tc.getContent().get(0));
		}
		return o;
	}

	/** 168 tables: the w:t in the control in the innermost cell is the 511th level (a 169th table would pass 512) */
	@Test
	public void theControlsOfAPartAsDeepAsTheLimitAreRemoved() throws Exception {
		final int nests = 168;
		assertEquals(511, 2 + 3 * nests + 5); // w:document, w:body; three a table; w:sdt, w:sdtContent, w:p, w:r, w:t
		final String xml = "<w:document " + W + "><w:body>" + tables(nests) + "</w:body></w:document>";
		List<Object> content = BoundedRun.completes("removeSDTs, 168 tables deep", () -> {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			pkg.getMainDocumentPart().setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(xml));
			Object before = innermost(pkg.getMainDocumentPart().getContent(), new int[1]);
			assertTrue("a control, before", before instanceof SdtBlock);
			new RemovalHandler().removeSDTs(pkg, Quantifier.ALL);
			return pkg.getMainDocumentPart().getContent();
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		int[] found = new int[1];
		Object first = innermost(content, found);
		assertEquals(nests, found[0]);
		assertTrue("the control is gone, its paragraph in its place: " + first, first instanceof org.docx4j.wml.P);
		assertEquals("DEEP", TextUtils.getText(first));
	}
}
