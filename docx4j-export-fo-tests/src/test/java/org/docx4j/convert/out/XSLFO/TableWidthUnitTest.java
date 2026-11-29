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
 * CR-089 section 8 U8, rounds cr043-d1 and cr089-w1: a table width ({@code CT_TblWidth/@w:w}) given in a unit, or as
 * a percentage, is read as Word 365 reads it, so the table is drawn as Word draws it.  Each of the rounds' 30 probes is
 * built here with its width as the round gave it and as Word saved it, and the two give the same FO; with the width in
 * a form docx4j drops, the FO differs, but for the probes whose width the layout doesn't show ({@link #UNREAD}).  Until
 * 17.3.8 these widths were dropped.
 */
public class TableWidthUnitTest {

	private static final String BORDERS = "<w:tblBorders><w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:insideV w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/></w:tblBorders>";

	/** The probe; its tblPr's width elements, its trPr and its first cell's tcPr, {W} standing for the width's text and
	 *  {T} for its w:type attribute; the width as given and as Word saved it; and, where the probe has a {T}, the type
	 *  given and the type Word saved ("" for none) */
	private static final String[][] PROBES = {
		// round cr043-d1
		{ "d01 tblW 5cm dxa", "<w:tblW w:w=\"{W}\" w:type=\"dxa\"/>", "", "", "5cm", "2835" },
		{ "d02 tcW 3cm dxa", "<w:tblW w:w=\"0\" w:type=\"auto\"/>", "", "<w:tcW w:w=\"{W}\" w:type=\"dxa\"/>", "3cm", "1701" },
		{ "d03 tblInd 1cm", "<w:tblW w:w=\"5000\" w:type=\"dxa\"/><w:tblInd w:w=\"{W}\" w:type=\"dxa\"/>", "", "", "1cm", "567" },
		{ "d04 tblInd -1cm", "<w:tblW w:w=\"5000\" w:type=\"dxa\"/><w:tblInd w:w=\"{W}\" w:type=\"dxa\"/>", "", "", "-1cm", "-567" },
		{ "d05 tblCellMar left 5mm", "<w:tblW w:w=\"5000\" w:type=\"dxa\"/>{BORDERS}<w:tblCellMar><w:left w:w=\"{W}\" w:type=\"dxa\"/></w:tblCellMar>",
			"", "", "5mm", "283" },
		{ "d06 tcMar left 5mm", "<w:tblW w:w=\"5000\" w:type=\"dxa\"/>", "", "<w:tcW w:w=\"5000\" w:type=\"dxa\"/><w:tcMar><w:left w:w=\"{W}\" w:type=\"dxa\"/></w:tcMar>",
			"5mm", "283" },
		{ "d07 tblCellSpacing 2mm", "<w:tblW w:w=\"5000\" w:type=\"dxa\"/><w:tblCellSpacing w:w=\"{W}\" w:type=\"dxa\"/>", "", "", "2mm", "113" },
		{ "d08 wBefore 2cm", "<w:tblW w:w=\"8000\" w:type=\"dxa\"/>", "<w:trPr><w:gridBefore w:val=\"1\"/><w:wBefore w:w=\"{W}\" w:type=\"dxa\"/></w:trPr>",
			"<w:tcW w:w=\"5000\" w:type=\"dxa\"/>", "2cm", "1134" },
		{ "d09 tblW 50% pct", "<w:tblW w:w=\"{W}\" w:type=\"pct\"/>", "", "", "50%", "2500" },
		{ "d10 tblW 5cm pct", "<w:tblW w:w=\"{W}\"{T}/>", "", "", "5cm", "2835", "pct", "dxa" },
		{ "d11 tblW 5cm auto", "<w:tblW w:w=\"{W}\"{T}/>", "", "", "5cm", "2835", "auto", "dxa" },
		{ "d12 tblW 5cm, no type", "<w:tblW w:w=\"{W}\"{T}/>", "", "", "5cm", "2835", "", "dxa" },
		{ "d13 tcW 50% pct", "<w:tblW w:w=\"5000\" w:type=\"pct\"/>", "", "<w:tcW w:w=\"{W}\" w:type=\"pct\"/>", "50%", "2500" },
		{ "d14 tblW -5cm dxa", "<w:tblW w:w=\"{W}\" w:type=\"dxa\"/>", "", "", "-5cm", "-2835" },
		// round cr089-w1
		{ "w01 tblW 50% dxa", "<w:tblW w:w=\"{W}\"{T}/>", "", "", "50%", "2500", "dxa", "pct" },
		{ "w02 tblW 50% auto", "<w:tblW w:w=\"{W}\"{T}/>", "", "", "50%", "2500", "auto", "pct" },
		{ "w03 tblW 50%, no type", "<w:tblW w:w=\"{W}\"{T}/>", "", "", "50%", "2500", "", "pct" },
		{ "w04 tblW 50% nil", "<w:tblW w:w=\"{W}\"{T}/>", "", "", "50%", "2500", "nil", "pct" },
		{ "w05 tblW 33.3% pct", "<w:tblW w:w=\"{W}\" w:type=\"pct\"/>", "", "", "33.3%", "1650" },
		{ "w06 tblW 33.339% pct", "<w:tblW w:w=\"{W}\" w:type=\"pct\"/>", "", "", "33.339%", "1650" },
		{ "w07 tblW -50% pct", "<w:tblW w:w=\"{W}\" w:type=\"pct\"/>", "", "", "-50%", "-2500" },
		{ "w08 tblW 100.0% pct", "<w:tblW w:w=\"{W}\" w:type=\"pct\"/>", "", "", "100.0%", "5000" },
		{ "w09 tblW +50% pct", "<w:tblW w:w=\"{W}\" w:type=\"pct\"/>", "", "", "+50%", "2500" },
		{ "w10 tblW .5% pct", "<w:tblW w:w=\"{W}\" w:type=\"pct\"/>", "", "", ".5%", "0" },
		{ "w11 tblW 5.% pct", "<w:tblW w:w=\"{W}\" w:type=\"pct\"/>", "", "", "5.%", "250" },
		{ "w12 tblW 5cm nil", "<w:tblW w:w=\"{W}\"{T}/>", "", "", "5cm", "2835", "nil", "dxa" },
		// Word ignores a pct indent, and its save writes its own default (10 dxa): compared with the integer form
		{ "w13 tblInd 10% pct", "<w:tblW w:w=\"5000\" w:type=\"dxa\"/><w:tblInd w:w=\"{W}\" w:type=\"pct\"/>", "", "", "10%", "500" },
		{ "w14 wBefore 10% pct", "<w:tblW w:w=\"8000\" w:type=\"dxa\"/>", "<w:trPr><w:gridBefore w:val=\"1\"/><w:wBefore w:w=\"{W}\" w:type=\"pct\"/></w:trPr>",
			"<w:tcW w:w=\"5000\" w:type=\"dxa\"/>", "10%", "500" },
		{ "w15 tblCellMar start 5.40pt", "<w:tblW w:w=\"5000\" w:type=\"dxa\"/>{BORDERS}<w:tblCellMar><w:start w:w=\"{W}\" w:type=\"dxa\"/></w:tblCellMar>",
			"", "", "5.40pt", "108" },
		{ "w16 tblCellMar start 14pt", "<w:tblW w:w=\"5000\" w:type=\"dxa\"/>{BORDERS}<w:tblCellMar><w:start w:w=\"{W}\" w:type=\"dxa\"/></w:tblCellMar>",
			"", "", "14pt", "280" },
	};

	@Test
	public void eachProbeDrawsAsWordSavedIt() throws Exception {
		StringBuilder unread = new StringBuilder();
		for (String[] probe : PROBES) {
			String given = probe.length > 6 ? probe[6] : null;
			String saved = probe.length > 6 ? probe[7] : null;
			String asGiven = fo(table(probe, probe[4], given));
			assertEquals(probe[0] + ": drawn as Word's save", fo(table(probe, probe[5], saved)), asGiven);
			String dropped = fo(table(probe, "x" + probe[4], given));
			if (dropped.equals(asGiven)) unread.append(probe[0]).append("; ");
		}
		assertEquals(UNREAD, unread.toString());
	}

	/** The probes whose FO is the same with the width dropped: w:wBefore, which docx4j's layout doesn't read (a
	 *  w:gridBefore is drawn at its grid column's width); a pct indent, which Word ignores, as docx4j's layout does
	 *  (w13); and w15's 5.40pt, the default left cell margin anyway.  (w16's w:start, unread by the layout until it took
	 *  w:start over w:left after round cr089-w2, is read.) */
	private static final String UNREAD = "d08 wBefore 2cm; w13 tblInd 10% pct; w14 wBefore 10% pct; "
			+ "w15 tblCellMar start 5.40pt; ";

	@Test
	public void theNegativeOnesGiveAPdf() throws Exception {
		for (String[] probe : PROBES) {
			if (!probe[4].startsWith("-")) continue;
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toPDF(table(probe, probe[4], null), out);
			byte[] pdf = out.toByteArray();
			assertTrue(probe[0] + ": a PDF", pdf.length > 4 && pdf[0] == '%' && pdf[1] == 'P' && pdf[2] == 'D' && pdf[3] == 'F');
		}
	}

	/** The probe's table in a document, saved and loaded, so the width is read as a part is */
	private static WordprocessingMLPackage table(String[] probe, String width, String type) throws Exception {
		String tblPr = probe[1].replace("{BORDERS}", "");
		if (!probe[1].contains("{BORDERS}")) tblPr = tblPr + BORDERS;
		String gridBefore = probe[2].contains("gridBefore") ? "<w:gridCol w:w=\"3000\"/>" : "";
		String xml = "<w:tbl><w:tblPr>" + tblPr + "</w:tblPr><w:tblGrid>" + gridBefore
				+ "<w:gridCol w:w=\"3000\"/><w:gridCol w:w=\"3000\"/></w:tblGrid><w:tr>" + probe[2]
				+ "<w:tc><w:tcPr>" + probe[3] + "</w:tcPr><w:p><w:r><w:t>Cell one</w:t></w:r></w:p></w:tc>"
				+ "<w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>Cell two</w:t></w:r></w:p></w:tc>"
				+ "</w:tr></w:tbl><w:p><w:r><w:t>After the table.</w:t></w:r></w:p>";
		xml = xml.replace("{W}", width);
		if (type != null) xml = xml.replace("{T}", type.isEmpty() ? "" : " w:type=\"" + type + "\"");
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
}
