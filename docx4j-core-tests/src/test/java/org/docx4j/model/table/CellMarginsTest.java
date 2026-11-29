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
package org.docx4j.model.table;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.model.styles.StyleUtil;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.CTTblCellMar;
import org.docx4j.wml.TblWidth;
import org.docx4j.wml.TcMar;
import org.docx4j.wml.TcPr;
import org.junit.Test;

/**
 * CR-089 section 8 U8, round cr089-w2: a cell margin given as {@code w:start} or {@code w:end} is read as Word reads
 * it, over {@code w:left} or {@code w:right} in either order, in {@code w:tblCellMar} and {@code w:tcMar} alike; and a
 * cell's {@code w:start} and {@code w:end} are kept (until 17.3.8 they were dropped at load).
 */
public class CellMarginsTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	@Test
	public void startAndEndWinInEitherOrder() throws Exception {
		// c01, c02: left 280 and start 560, in either order: 560
		assertW(560, CellMargins.left(tblCellMar("<w:left w:w=\"280\" w:type=\"dxa\"/><w:start w:w=\"560\" w:type=\"dxa\"/>")));
		assertW(560, CellMargins.left(tblCellMar("<w:start w:w=\"560\" w:type=\"dxa\"/><w:left w:w=\"280\" w:type=\"dxa\"/>")));
		// c03, c04: right 420 and end 840: 840
		assertW(840, CellMargins.right(tblCellMar("<w:right w:w=\"420\" w:type=\"dxa\"/><w:end w:w=\"840\" w:type=\"dxa\"/>")));
		assertW(840, CellMargins.right(tblCellMar("<w:end w:w=\"840\" w:type=\"dxa\"/><w:right w:w=\"420\" w:type=\"dxa\"/>")));
		// c07 to c10, the cell's
		assertW(560, CellMargins.left(tcMar("<w:start w:w=\"560\" w:type=\"dxa\"/>")));
		assertW(560, CellMargins.left(tcMar("<w:left w:w=\"280\" w:type=\"dxa\"/><w:start w:w=\"560\" w:type=\"dxa\"/>")));
		assertW(560, CellMargins.left(tcMar("<w:start w:w=\"560\" w:type=\"dxa\"/><w:left w:w=\"280\" w:type=\"dxa\"/>")));
		assertW(840, CellMargins.right(tcMar("<w:end w:w=\"840\" w:type=\"dxa\"/>")));
		// the plain forms, as before
		assertW(280, CellMargins.left(tblCellMar("<w:left w:w=\"280\" w:type=\"dxa\"/>")));
		assertW(420, CellMargins.right(tcMar("<w:right w:w=\"420\" w:type=\"dxa\"/>")));
		assertNull(CellMargins.left(tcMar("<w:top w:w=\"0\" w:type=\"dxa\"/>")));
		assertNull(CellMargins.left((TcMar) null));
		// a start with no value leaves the left's (unmeasured)
		assertW(280, CellMargins.left(tblCellMar("<w:left w:w=\"280\" w:type=\"dxa\"/><w:start w:w=\"x\" w:type=\"dxa\"/>")));
	}

	@Test
	public void aCellsStartAndEndAreKept() throws Exception {
		TcPr tcPr = (TcPr) XmlUtils.unmarshalString("<w:tcPr xmlns:w=\"" + W + "\"><w:tcMar><w:start w:w=\"283\" w:type=\"dxa\"/>"
				+ "<w:end w:w=\"840\" w:type=\"dxa\"/></w:tcMar></w:tcPr>", Context.jc, TcPr.class);
		assertW(283, tcPr.getTcMar().getStart());
		assertW(840, tcPr.getTcMar().getEnd());
		String xml = XmlUtils.marshaltoString(tcPr, true, false, Context.jc, W, "tcPr", TcPr.class);
		assertTrue(xml, xml.contains("<w:start w:w=\"283\" w:type=\"dxa\"/>"));
		assertTrue(xml, xml.contains("<w:end w:w=\"840\" w:type=\"dxa\"/>"));

		// and through a save and a load
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		p.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString("<w:tbl xmlns:w=\"" + W + "\"><w:tblGrid><w:gridCol w:w=\"5000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"5000\" w:type=\"dxa\"/><w:tcMar><w:start w:w=\"283\" w:type=\"dxa\"/></w:tcMar></w:tcPr>"
				+ "<w:p/></w:tc></w:tr></w:tbl>"));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		p.save(out);
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(out.toByteArray()));
		String doc = XmlUtils.marshaltoString(loaded.getMainDocumentPart().getJaxbElement(), true, false);
		assertTrue(doc, doc.contains("<w:start w:w=\"283\" w:type=\"dxa\"/>"));
	}

	@Test
	public void eachLevelIsReadAsWordReadsItBeforeTheyAreMerged() throws Exception {
		// a level's start is that level's left: the table's own left overrides its style's start, and its own start
		// overrides its style's left (unmeasured across levels; Word holds each level's as w:left, as it saves it)
		CTTblCellMar effective = StyleUtil.apply(tblCellMar("<w:start w:w=\"560\" w:type=\"dxa\"/>"), (CTTblCellMar) null);
		effective = StyleUtil.apply(tblCellMar("<w:left w:w=\"280\" w:type=\"dxa\"/>"), effective);
		assertW(280, CellMargins.left(effective));
		assertNull("held as w:left", effective.getStart());

		effective = StyleUtil.apply(tblCellMar("<w:left w:w=\"280\" w:type=\"dxa\"/><w:right w:w=\"420\" w:type=\"dxa\"/>"), (CTTblCellMar) null);
		effective = StyleUtil.apply(tblCellMar("<w:start w:w=\"560\" w:type=\"dxa\"/>"), effective);
		assertW(560, CellMargins.left(effective));
		assertW(420, CellMargins.right(effective));
		assertW(560, effective.getLeft());

		TcMar cell = StyleUtil.apply(tcMar("<w:left w:w=\"280\" w:type=\"dxa\"/><w:start w:w=\"560\" w:type=\"dxa\"/><w:end w:w=\"840\" w:type=\"dxa\"/>"), (TcMar) null);
		assertW(560, cell.getLeft());
		assertW(840, cell.getRight());
		assertNull(cell.getStart());
		assertNull(cell.getEnd());

		// a start alone is not empty, and equals the same left
		assertTrue(!StyleUtil.isEmpty(tcMar("<w:start w:w=\"560\" w:type=\"dxa\"/>")));
		assertTrue(StyleUtil.areEqual(tblCellMar("<w:start w:w=\"560\" w:type=\"dxa\"/>"), tblCellMar("<w:left w:w=\"560\" w:type=\"dxa\"/>")));
		assertTrue(!StyleUtil.areEqual(tcMar("<w:start w:w=\"560\" w:type=\"dxa\"/>"), tcMar("<w:left w:w=\"280\" w:type=\"dxa\"/>")));
	}

	private static CTTblCellMar tblCellMar(String children) throws Exception {
		return (CTTblCellMar) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:tblCellMar xmlns:w=\"" + W + "\">" + children + "</w:tblCellMar>",
				Context.jc, CTTblCellMar.class));
	}

	private static TcMar tcMar(String children) throws Exception {
		return (TcMar) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:tcMar xmlns:w=\"" + W + "\">" + children + "</w:tcMar>",
				Context.jc, TcMar.class));
	}

	private static void assertW(int w, TblWidth width) {
		assertEquals(w, width.getW().intValue());
	}
}
