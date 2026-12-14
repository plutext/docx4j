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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Where a floating table that opens its page is put, measured on Word for Mac's PDFs of two bench documents
 * (neurotic_docx_bench convert_1000):
 * <ul>
 * <li>1fac2eb255: a text-anchored letterhead table at {@code tblpY} -35.9pt opening the document. Word pulls it up
 *   into the top margin, and the page with it; docx4j dropped the offset (38pt low).</li>
 * <li>e11fc429b2: a page-anchored table at {@code tblpY} 99.25pt opening the page, below a header of one 17.09pt
 *   line at 36pt, the top margin 36pt. The body starts at the header's foot (53.1pt), as Word's rule has it; the
 *   gap before the table was taken from the stated top (17.1pt too much).</li>
 * </ul>
 *
 * @since 17.3.9
 */
public class FloatingTableOpenerPositionFoTest {

	private static final String NS = "xmlns:fo=\"http://www.w3.org/1999/XSL/Format\""
			+ " xmlns:fox=\"http://xmlgraphics.apache.org/fop/extensions\"";

	private static String withObstacles(String fo) {
		Boolean was = WordLayoutFixups.obstaclesForTest;
		WordLayoutFixups.obstaclesForTest = true;
		try {
			return WordLayoutFixups.apply(fo, 15);
		} finally {
			WordLayoutFixups.obstaclesForTest = was;
		}
	}

	private static String document(String regionBefore, String header, String flow) {
		return "<fo:root " + NS + "><fo:layout-master-set><fo:simple-page-master master-name=\"m\" page-width=\"595pt\""
				+ " page-height=\"842pt\" margin-top=\"36pt\" margin-bottom=\"36pt\" margin-left=\"36pt\" margin-right=\"36pt\">"
				+ "<fo:region-body margin-top=\"0pt\" margin-bottom=\"0pt\"/>" + regionBefore
				+ "</fo:simple-page-master></fo:layout-master-set><fo:page-sequence master-reference=\"m\">" + header
				+ "<fo:flow flow-name=\"xsl-region-body\">" + flow + "</fo:flow></fo:page-sequence></fo:root>";
	}

	private static final String CELL = "<fo:table-column column-width=\"470pt\"/><fo:table-body><fo:table-row>"
			+ "<fo:table-cell><fo:block>cell</fo:block></fo:table-cell></fo:table-row></fo:table-body>";

	@Test
	public void aTableOpeningTheFlowGoesUpIntoTheTopMargin() {
		String out = withObstacles(document("", "", "<fo:block padding-bottom=\"0.25pt\"><fo:table docx4j-tblp-inflow-y=\"-35.9pt\">"
				+ CELL + "</fo:table></fo:block><fo:block>anchor</fo:block>"));
		assertTrue(out, out.contains("space-before=\"-35.9pt\""));
		assertTrue(out, out.contains("space-before.conditionality=\"retain\""));
		// above the page's top: not applied
		String beyond = withObstacles(document("", "", "<fo:table docx4j-tblp-inflow-y=\"-50pt\">" + CELL
				+ "</fo:table><fo:block>anchor</fo:block>"));
		assertFalse(beyond, beyond.contains("space-before=\"-50pt\""));
	}

	@Test
	public void aMeasuredHeaderMovesTheBodyTopAPageAnchoredOpenerIsMeasuredFrom() {
		String table = "<fo:table docx4j-tblp-left=\"36pt\" docx4j-tblp-top=\"99.25pt\" docx4j-tblp-dist=\"0pt 0pt 9pt 9pt\">"
				+ CELL + "</fo:table><fo:block>anchor</fo:block>";
		String header = "<fo:static-content flow-name=\"rb\"><fo:block line-height=\"17.09pt\">Title</fo:block></fo:static-content>";
		String measured = withObstacles(document(
				"<fo:region-before extent=\"421pt\" fox:extent=\"measured\" region-name=\"rb\"/>", header, table));
		// 99.25 - (36 + 17.09)
		assertTrue(measured, measured.contains("height=\"46.16pt\""));
		String stated = withObstacles(document("<fo:region-before extent=\"20pt\" region-name=\"rb\"/>", header, table));
		// 99.25 - 36
		assertTrue(stated, stated.contains("height=\"63.25pt\""));
	}
}
