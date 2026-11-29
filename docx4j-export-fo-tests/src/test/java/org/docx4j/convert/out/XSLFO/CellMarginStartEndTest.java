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
package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * CR-089 section 8 U8, round cr089-w2: a cell margin given as {@code w:start} or {@code w:end} is laid out as Word
 * lays it out: over {@code w:left} or {@code w:right}, in either order, in {@code w:tblCellMar} and {@code w:tcMar}
 * alike, and in a right-to-left table as the visual left and right.  Each of the round's 11 probes, saved and loaded,
 * gives the FO its Word-saved form gives (the winner as {@code w:left} or {@code w:right}), and not the FO docx4j drew
 * until 17.3.8, which read {@code w:left} and {@code w:right} only.
 */
public class CellMarginStartEndTest {

	private static String m(String side, int w) {
		return "<w:" + side + " w:w=\"" + w + "\" w:type=\"dxa\"/>";
	}

	/** The probe; whether the table is right-to-left; then the table's and the cell's margins as given, as Word saved
	 *  them, and as docx4j read them until 17.3.8 (start and end not read) */
	private static final Object[][] PROBES = {
		{ "c01 tblCellMar left then start", false, m("left", 280) + m("start", 560), "", m("left", 560), "", m("left", 280), "" },
		{ "c02 tblCellMar start then left", false, m("start", 560) + m("left", 280), "", m("left", 560), "", m("left", 280), "" },
		{ "c03 tblCellMar right then end", false, m("right", 420) + m("end", 840), "", m("right", 840), "", m("right", 420), "" },
		{ "c04 tblCellMar end then right", false, m("end", 840) + m("right", 420), "", m("right", 840), "", m("right", 420), "" },
		{ "c05 tblCellMar start and end, right-to-left", true, m("start", 560) + m("end", 840), "", m("left", 560) + m("right", 840), "", "", "" },
		{ "c06 tblCellMar all four, right-to-left", true, m("start", 560) + m("left", 280) + m("end", 840) + m("right", 420), "",
			m("left", 560) + m("right", 840), "", m("left", 280) + m("right", 420), "" },
		{ "c07 tcMar start", false, "", m("start", 560), "", m("left", 560), "", "" },
		{ "c08 tcMar left then start", false, "", m("left", 280) + m("start", 560), "", m("left", 560), "", m("left", 280) },
		{ "c09 tcMar start then left", false, "", m("start", 560) + m("left", 280), "", m("left", 560), "", m("left", 280) },
		{ "c10 tcMar end", false, "", m("end", 840), "", m("right", 840), "", "" },
	};

	@Test
	public void eachProbeIsLaidOutAsWordSavedIt() throws Exception {
		for (Object[] probe : PROBES) {
			boolean bidi = (Boolean) probe[1];
			String given = fo(table(bidi, (String) probe[2], (String) probe[3]));
			assertEquals(probe[0] + ": as Word's save", fo(table(bidi, (String) probe[4], (String) probe[5])), given);
			assertNotEquals(probe[0] + ": not as docx4j read it until 17.3.8", fo(table(bidi, (String) probe[6], (String) probe[7])), given);
		}
	}

	@Test
	public void aCellsStartSurvivesASave() throws Exception {
		WordprocessingMLPackage p = table(false, "", m("start", 283));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		p.save(out);
		String doc = entry(out.toByteArray(), "word/document.xml");
		assertTrue(doc, doc.contains("<w:start w:w=\"283\" w:type=\"dxa\"/>"));
	}

	/** cr089-w2's table: bordered, one cell holding a left-aligned line and a right-aligned one, saved and loaded */
	private static WordprocessingMLPackage table(boolean bidi, String tblCellMar, String tcMar) throws Exception {
		String borders = "<w:tblBorders>";
		for (String s : new String[] {"top", "left", "bottom", "right", "insideH", "insideV"}) {
			borders += "<w:" + s + " w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>";
		}
		borders += "</w:tblBorders>";
		String xml = "<w:tbl><w:tblPr>" + (bidi ? "<w:bidiVisual/>" : "") + "<w:tblW w:w=\"5000\" w:type=\"dxa\"/>" + borders
				+ (tblCellMar.isEmpty() ? "" : "<w:tblCellMar>" + tblCellMar + "</w:tblCellMar>") + "</w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"5000\"/></w:tblGrid><w:tr><w:tc><w:tcPr><w:tcW w:w=\"5000\" w:type=\"dxa\"/>"
				+ (tcMar.isEmpty() ? "" : "<w:tcMar>" + tcMar + "</w:tcMar>") + "</w:tcPr>"
				+ "<w:p><w:pPr><w:jc w:val=\"left\"/></w:pPr><w:r><w:t xml:space=\"preserve\">LEFTLINE text</w:t></w:r></w:p>"
				+ "<w:p><w:pPr><w:jc w:val=\"right\"/></w:pPr><w:r><w:t xml:space=\"preserve\">text RIGHTLINE</w:t></w:r></w:p>"
				+ "</w:tc></w:tr></w:tbl><w:p/>";
		ByteArrayOutputStream saved = new ByteArrayOutputStream();
		WordprocessingMLPackage.createPackage().save(saved);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(inBody(saved.toByteArray(), xml)));
	}

	private static String fo(WordprocessingMLPackage p) throws Exception {
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(p);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE);
		return new String(out.toByteArray(), StandardCharsets.UTF_8);
	}

	private static byte[] inBody(byte[] docx, String xml) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(docx)); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (ZipEntry e; (e = in.getNextEntry()) != null;) {
				zip.putNextEntry(new ZipEntry(e.getName()));
				if (e.getName().equals("word/document.xml")) {
					String doc = new String(in.readAllBytes(), StandardCharsets.UTF_8);
					int body = doc.indexOf("<w:body>");
					assertTrue(doc, body >= 0);
					zip.write((doc.substring(0, body + 8) + xml + doc.substring(body + 8)).getBytes(StandardCharsets.UTF_8));
				} else {
					in.transferTo(zip);
				}
				zip.closeEntry();
			}
		}
		return out.toByteArray();
	}

	private static String entry(byte[] docx, String name) throws Exception {
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(docx))) {
			for (ZipEntry e; (e = in.getNextEntry()) != null;) {
				if (e.getName().equals(name)) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
			}
		}
		return null;
	}
}
