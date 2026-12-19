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
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * A text-anchored floating table as wide as the column (left in the flow) keeps its {@code w:tblpY} where it goes to
 * the top of a page.  Word measures the offset from the top of the anchor paragraph, the one after the table, and
 * starts the table on that paragraph's page: a table that does not fit below its anchor at a page's foot takes the
 * anchor to the next page and stands {@code tblpY} below the body's top there.  Measured on Word for Mac's PDF of a
 * bench document (neurotic_docx_bench, tracking_without_comments 937c2d593d): a table at {@code tblpY} 402 twips
 * (20.1pt) after an empty anchor line; its first row's baseline is 20.0pt below where docx4j drew it, at the body's
 * top, the anchor's line and the rest of the gap having been left at the foot of the page before.
 *
 * @since 17.3.10
 */
public class FloatingTableOffsetAtPageTopPdfTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static final String NS = "xmlns:fo=\"http://www.w3.org/1999/XSL/Format\"";

	private static String paragraph(String text) {
		return "<w:p " + W + "><w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>"
				+ (text == null ? "" : "<w:r><w:t>" + text + "</w:t></w:r>") + "</w:p>";
	}

	/** {@code fillers} one-line paragraphs, the floating table (two rows of 21.6pt), its empty anchor, a last line. */
	private static WordprocessingMLPackage document(int fillers) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		int width = pkg.getDocumentModel().getSections().get(0).getPageDimensions().getWritableWidthTwips();
		List<Object> body = pkg.getMainDocumentPart().getContent();
		for (int i = 1; i <= fillers; i++) body.add(XmlUtils.unmarshalString(paragraph("Filler " + i)));
		StringBuilder tbl = new StringBuilder("<w:tbl " + W + "><w:tblPr>"
				+ "<w:tblpPr w:leftFromText=\"180\" w:rightFromText=\"180\" w:vertAnchor=\"text\" w:horzAnchor=\"margin\""
				+ " w:tblpX=\"0\" w:tblpY=\"402\"/><w:tblW w:w=\"" + width + "\" w:type=\"dxa\"/>"
				+ "<w:tblBorders><w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
				+ "<w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/></w:tblBorders>"
				+ "<w:tblLayout w:type=\"fixed\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"" + width + "\"/></w:tblGrid>");
		for (String cell : new String[] { "Table row one", "Table row two" }) {
			tbl.append("<w:tr><w:trPr><w:trHeight w:val=\"432\"/></w:trPr><w:tc><w:tcPr><w:tcW w:w=\"" + width
					+ "\" w:type=\"dxa\"/></w:tcPr>" + paragraph(cell).replace(" " + W, "") + "</w:tc></w:tr>");
		}
		tbl.append("</w:tbl>");
		body.add(XmlUtils.unmarshalString(tbl.toString()));
		body.add(XmlUtils.unmarshalString(paragraph(null)));
		body.add(XmlUtils.unmarshalString(paragraph("After the table")));
		return pkg;
	}

	private static List<DeviceResolutionPdfTest.Line> lines(int fillers) throws Exception {
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(document(fillers));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		return DeviceResolutionPdfTest.lines(out.toByteArray());
	}

	private static DeviceResolutionPdfTest.Line line(List<DeviceResolutionPdfTest.Line> lines, String text) {
		for (DeviceResolutionPdfTest.Line l : lines) if (l.text.toString().startsWith(text)) return l;
		throw new AssertionError("no line " + text);
	}

	@Test
	public void theOffsetIsKeptWhereTheTableGoesToTheNextPage() throws Exception {
		// the table opening the document: its first row tblpY below the body's top, the anchor's line in the gap
		List<DeviceResolutionPdfTest.Line> opening = lines(0);
		double atTheTop = line(opening, "Table row one").y;
		// one filler: the table a line lower, so the offset is there at all
		List<DeviceResolutionPdfTest.Line> one = lines(1);
		double pitch = line(one, "Table row one").y - atTheTop;
		assertTrue("a filler line moves the table down: " + pitch, pitch > 8 && pitch < 20);
		assertEquals("tblpY 20.1pt below the filler's line box", 20.1, atTheTop - line(one, "Filler 1").y, 4.5);

		// fill the page: as the fillers reach its foot the table goes to the second page, in turn with (a) the whole
		// gap left at the first page's foot, (b) the anchor's line left there, (c) neither.  Word's is (c) each time
		int first = -1, crossed = 0;
		for (int n = 30; n < 80 && crossed < 4; n++) {
			List<DeviceResolutionPdfTest.Line> lines = lines(n);
			DeviceResolutionPdfTest.Line row = line(lines, "Table row one");
			if (row.page == 1) continue;
			if (first < 0) first = n;
			assertEquals(n + " fillers: the table's page", 2, row.page);
			if (line(lines, "Filler " + n).page != 1) break; // the fillers have reached page 2: no longer its top
			crossed++;
			assertEquals(n + " fillers: the first row tblpY below the top of page 2, as where it opens page 1", atTheTop,
					row.y, 0.5);
			assertEquals(n + " fillers: the second row with it", 2, line(lines, "Table row two").page);
		}
		assertTrue("the table crossed to page 2 with the fillers on page 1 (from " + first + " fillers)", crossed >= 2);
	}

	/** The FO: the empty anchor moved into the gap and the spacer for the rest of it are kept with the table. */
	@Test
	public void theGapIsKeptWithTheTable() {
		String cell = "<fo:table-column column-width=\"470pt\"/><fo:table-body><fo:table-row>"
				+ "<fo:table-cell><fo:block>cell</fo:block></fo:table-cell></fo:table-row></fo:table-body>";
		String fo = "<fo:root " + NS + "><fo:layout-master-set><fo:simple-page-master master-name=\"m\" page-width=\"595pt\""
				+ " page-height=\"842pt\" margin-top=\"36pt\" margin-bottom=\"36pt\" margin-left=\"36pt\" margin-right=\"36pt\">"
				+ "<fo:region-body margin-top=\"0pt\" margin-bottom=\"0pt\"/>"
				+ "</fo:simple-page-master></fo:layout-master-set><fo:page-sequence master-reference=\"m\">"
				+ "<fo:flow flow-name=\"xsl-region-body\"><fo:block>before</fo:block>"
				+ "<fo:table docx4j-tblp-inflow-y=\"20.1pt\">" + cell + "</fo:table>"
				+ "<fo:block id=\"anchor\" font-size=\"12pt\" line-height=\"13.8pt\"/><fo:block>after</fo:block>"
				+ "</fo:flow></fo:page-sequence></fo:root>";
		String out = WordLayoutFixups.apply(fo, 15);
		int anchor = out.indexOf("id=\"anchor\""), spacer = out.indexOf("<fo:block-container"), table = out.indexOf("<fo:table");
		assertTrue(out, anchor > 0 && spacer > anchor && table > spacer);
		assertTrue("the anchor moved above: " + out, out.substring(out.lastIndexOf('<', anchor), out.indexOf('>', anchor))
				.contains("keep-with-next.within-page=\"always\""));
		String container = out.substring(spacer, out.indexOf('>', spacer));
		assertTrue(container, container.contains("height=\"6.3pt\""));
		assertTrue(container, container.contains("keep-with-next.within-page=\"always\""));
		assertTrue(container, container.contains("keep-with-next.within-column=\"always\""));
	}
}
