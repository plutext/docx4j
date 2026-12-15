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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * A floating table nested in a table cell, anchored to the page or the margin, with no room beside it: Word puts it
 * {@code tblpY} below the cell's top, the cell's paragraphs after it in the docx that fit wholly above it there, the
 * rest below it.  The round celltable1 ({@code docx4j-layout-fidelity/tools/word_float_probes.py}, fz310 to fz319, Word
 * for Mac, 2026-12-16): a table (shaded BDD7EE) heading the second row's first cell, three one-line paragraphs after
 * it; at tblpY 0 the table at the row's top (fz311), at 39.05 two lines above it (fz310), at 80 all three (fz313); with
 * a paragraph before it in the cell, still from the cell's top (fz317).  docx4j had put it at the cell's top, in the
 * docx's order, whatever its offset (corpus ndb 1d80defeab).
 */
public class CellFloatingTablePdfTest {

	static byte[] render(String probe) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(CellFloatingTablePdfTest.class
				.getClassLoader().getResource("cell-table/" + probe + ".docx").toURI()));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		return out.toByteArray();
	}

	/** The nested table's top (its fill) and the baseline of each line, from the page's top */
	static final class Read {
		double tableTop;
		List<DeviceResolutionPdfTest.Line> lines;

		double baseline(String text) {
			for (DeviceResolutionPdfTest.Line l : lines) if (l.text.toString().startsWith(text)) return l.y;
			throw new AssertionError("no line " + text);
		}
	}

	static Read read(String probe) throws Exception {
		byte[] pdf = render(probe);
		Read r = new Read();
		PageBordersPdfTest.Painted page = PageBordersPdfTest.paint(pdf).get(0);
		Double top = null;
		for (int i = 0; i < page.rects.size(); i++) {
			if ("BDD7EE".equals(page.colours.get(i))) top = top == null ? page.rects.get(i)[1] : Math.min(top, page.rects.get(i)[1]);
		}
		assertNotNull(probe + ": the nested table is drawn", top);
		r.tableTop = top;
		r.lines = DeviceResolutionPdfTest.lines(pdf);
		return r;
	}

	@Test
	public void aNestedTableAnchoredToThePageIsPlacedFromItsCellsTop() throws Exception {
		Read at0 = read("fz311-celltable-page0"), at39 = read("fz310-celltable-page39"), at80 = read("fz313-celltable-page80");
		// tblpY 0: the table at the cell's top, the lines below it
		assertTrue(at0.baseline("Cell line 1.") > at0.tableTop);
		// 39.05: its top that far below the cell's, two lines above it, the third below
		assertEquals("tblpY 39.05 from the cell's top", 39.05, at39.tableTop - at0.tableTop, 0.5);
		assertTrue("two lines above", at39.baseline("Cell line 2.") < at39.tableTop);
		assertTrue("the third below", at39.baseline("Cell line 3.") > at39.tableTop);
		// 80: all three above
		assertEquals(80, at80.tableTop - at0.tableTop, 0.5);
		assertTrue(at80.baseline("Cell line 3.") < at80.tableTop);
		// a paragraph before it in the cell: still from the cell's top
		Read after = read("fz317-celltable-page39-after");
		assertEquals("from the cell's top, not its paragraph's", 39.05, after.tableTop - at0.tableTop, 0.5);
		assertTrue(after.baseline("Cell line 1.") < after.tableTop && after.baseline("Cell line 2.") > after.tableTop);
	}
}
