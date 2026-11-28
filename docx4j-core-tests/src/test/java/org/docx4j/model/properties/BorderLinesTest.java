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
package org.docx4j.model.properties;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.math.BigInteger;

import javax.xml.parsers.DocumentBuilderFactory;

import org.docx4j.model.properties.paragraph.PBorderTop;
import org.docx4j.model.properties.table.BorderTop;
import org.docx4j.wml.CTBorder;
import org.docx4j.wml.STBorder;
import org.junit.Test;
import org.w3c.dom.Element;

/**
 * A border of several lines is as wide as all of them, as Word lays it out (17.3.8, Word round bdrml1): w:sz names one
 * line's width, and Word draws a double border as two lines of it with a gap of it between.
 */
public class BorderLinesTest {

	private static CTBorder border(STBorder val, int sz) {
		CTBorder b = new CTBorder();
		b.setVal(val);
		b.setSz(BigInteger.valueOf(sz));
		b.setColor("000000");
		return b;
	}

	private static Element fo(Property p) throws Exception {
		Element e = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument().createElement("block");
		p.setXslFO(e);
		return e;
	}

	/** Word's measured widths, points: { style, sz, the layout width (the exact sum), as the parts' sum } */
	@Test
	public void widthsAsWordLaysThemOut() {
		Object[][] table = {
			{ STBorder.SINGLE, 6, .75 }, { STBorder.DOUBLE, 6, 2.25 }, { STBorder.DOUBLE, 2, .75 }, { STBorder.DOUBLE, 24, 9.0 },
			{ STBorder.TRIPLE, 6, 3.75 }, { STBorder.TRIPLE, 24, 15.0 },
			{ STBorder.THIN_THICK_SMALL_GAP, 24, 4.5 }, { STBorder.THICK_THIN_SMALL_GAP, 2, 1.75 },
			{ STBorder.THIN_THICK_THIN_SMALL_GAP, 12, 4.5 },
			{ STBorder.THIN_THICK_MEDIUM_GAP, 6, 1.5 }, { STBorder.THICK_THIN_MEDIUM_GAP, 24, 6.0 },
			{ STBorder.THIN_THICK_THIN_MEDIUM_GAP, 24, 9.0 },
			{ STBorder.THIN_THICK_LARGE_GAP, 2, 2.5 }, { STBorder.THICK_THIN_LARGE_GAP, 24, 5.25 },
			{ STBorder.THIN_THICK_THIN_LARGE_GAP, 6, 4.5 },
			{ STBorder.THREE_D_EMBOSS, 2, 1.75 }, { STBorder.THREE_D_ENGRAVE, 12, 3.0 }, { STBorder.THREE_D_EMBOSS, 24, 6.0 },
			{ STBorder.DASH_DOT_STROKED, 2, 3.0 }, { STBorder.DASH_DOT_STROKED, 24, 3.0 },
			{ STBorder.DOT_DASH, 12, 1.5 }, { STBorder.OUTSET, 6, .75 } };
		for (Object[] row : table) {
			assertEquals(row[0] + " " + row[1], (Double) row[2], BorderLines.widthPt((STBorder) row[0], (Integer) row[1]), 1e-9);
		}
		// the waves follow no w:sz rule (3pt, but 3.8 at sz 12; 5.25): they keep sz/8
		assertNull(BorderLines.parts(STBorder.WAVE, 12));
		assertEquals(1.5, BorderLines.widthPt(STBorder.DOUBLE_WAVE, 12), 1e-9);
	}

	/** The FO writes every border at the exact width Word lays it out at, a single line's too (17.3.8; it had
	 *  written a single line on Word's 1/300 inch grid, as Word inks it) */
	@Test
	public void foWidths() {
		assertEquals(.75, BorderLines.foWidthPt(STBorder.SINGLE, 6), 1e-9);
		assertEquals(.5, BorderLines.foWidthPt(STBorder.SINGLE, 4), 1e-9);
		assertEquals(3.0, BorderLines.foWidthPt(STBorder.SINGLE, 24), 1e-9);
		assertEquals(3.0, BorderLines.foWidthPt(STBorder.DASH_DOT_STROKED, 6), 1e-9);
		assertEquals(.75, BorderLines.foWidthPt(null, 6), 1e-9);
		assertEquals(1.5, BorderLines.foWidthPt(STBorder.WAVE, 12), 1e-9);
		assertEquals(2.25, BorderLines.foWidthPt(STBorder.DOUBLE, 6), 1e-9);
		assertEquals(4.5, BorderLines.foWidthPt(STBorder.THICK_THIN_SMALL_GAP, 24), 1e-9);
		assertEquals(0, BorderLines.foWidthPt(STBorder.DOUBLE, 0), 1e-9);
	}

	@Test
	public void styles() {
		assertEquals("solid", BorderLines.style(STBorder.SINGLE));
		assertEquals("solid", BorderLines.style(STBorder.THICK));
		assertEquals("none", BorderLines.style(STBorder.NIL));
		for (STBorder s : new STBorder[] { STBorder.DOUBLE, STBorder.TRIPLE, STBorder.THIN_THICK_SMALL_GAP,
				STBorder.THICK_THIN_LARGE_GAP, STBorder.THIN_THICK_THIN_MEDIUM_GAP }) {
			assertEquals(s.toString(), "double", BorderLines.style(s));
			assertTrue(s.toString(), BorderLines.isMultiLine(s));
		}
		for (STBorder s : new STBorder[] { STBorder.DASHED, STBorder.DOT_DASH, STBorder.DOT_DOT_DASH, STBorder.DASH_SMALL_GAP,
				STBorder.DASH_DOT_STROKED }) {
			assertEquals(s.toString(), "dashed", BorderLines.style(s));
		}
		assertEquals("dotted", BorderLines.style(STBorder.DOTTED));
		assertEquals("ridge", BorderLines.style(STBorder.THREE_D_EMBOSS));
		assertEquals("groove", BorderLines.style(STBorder.THREE_D_ENGRAVE));
		assertEquals("outset", BorderLines.style(STBorder.OUTSET));
		assertFalse(BorderLines.isMultiLine(STBorder.SINGLE));
		assertNull(BorderLines.style(STBorder.WAVE));
		assertNull(BorderLines.style(STBorder.APPLES));
	}

	/** A paragraph's and a table cell's border as the FO writes it */
	@Test
	public void paragraphAndTableBordersInFo() throws Exception {
		for (boolean table : new boolean[] { false, true }) {
			String which = table ? "table: " : "paragraph: ";
			Element dbl = fo(table ? new BorderTop(border(STBorder.DOUBLE, 6)) : new PBorderTop(border(STBorder.DOUBLE, 6)));
			assertEquals(which, "double", dbl.getAttribute("border-top-style"));
			assertEquals(which, "2.25pt", dbl.getAttribute("border-top-width"));
			Element single = fo(table ? new BorderTop(border(STBorder.SINGLE, 6)) : new PBorderTop(border(STBorder.SINGLE, 6)));
			assertEquals(which, "solid", single.getAttribute("border-top-style"));
			assertEquals(which, "0.75pt", single.getAttribute("border-top-width"));
			Element triple = fo(table ? new BorderTop(border(STBorder.TRIPLE, 24)) : new PBorderTop(border(STBorder.TRIPLE, 24)));
			assertEquals(which, "double", triple.getAttribute("border-top-style"));
			assertEquals(which, "15pt", triple.getAttribute("border-top-width"));
			Element wave = fo(table ? new BorderTop(border(STBorder.WAVE, 6)) : new PBorderTop(border(STBorder.WAVE, 6)));
			assertEquals(which, "solid", wave.getAttribute("border-top-style"));
			assertEquals(which, "0.75pt", wave.getAttribute("border-top-width"));
		}
	}

	/** The HTML writers' CSS: the whole width too (2.25pt is 0.79mm) */
	@Test
	public void paragraphAndTableBordersInCss() {
		for (Property p : new Property[] { new PBorderTop(border(STBorder.DOUBLE, 6)), new BorderTop(border(STBorder.DOUBLE, 6)) }) {
			String css = p.getCssProperty().replace(" ", "");
			assertTrue(css, css.contains("border-top-style:double;"));
			assertTrue(css, css.contains("border-top-width:0.79mm;"));
		}
		String single = new PBorderTop(border(STBorder.SINGLE, 6)).getCssProperty().replace(" ", "");
		assertTrue(single, single.contains("border-top-style:solid;") && single.contains("border-top-width:0.26mm;"));
	}
}
