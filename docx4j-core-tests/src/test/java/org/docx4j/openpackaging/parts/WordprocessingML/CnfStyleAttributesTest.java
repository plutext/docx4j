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
package org.docx4j.openpackaging.parts.WordprocessingML;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import org.docx4j.XmlUtils;
import org.docx4j.model.styles.StyleUtil;
import org.docx4j.model.table.TableStyleConditions;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.sharedtypes.STOnOff;
import org.docx4j.utils.ResourceUtils;
import org.docx4j.wml.CTCnf;
import org.docx4j.wml.STTblStyleOverrideType;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.junit.Test;

/**
 * ISO/IEC 29500's twelve attributes on w:cnfStyle (CR-088 part 2): until 17.3.10 docx4j had only w:val, so a document
 * whose main part it read lost them, and a Strict document, which has no w:val, was left an empty element.
 */
public class CnfStyleAttributesTest {

	private static WordprocessingMLPackage load(String resource) throws Exception {
		return WordprocessingMLPackage.load(ResourceUtils.getResource("cnfStyle/" + resource));
	}

	private static WordprocessingMLPackage reload(WordprocessingMLPackage pkg) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		pkg.save(out);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(out.toByteArray()));
	}

	/** the first row of the n-th table */
	private static Tr row(WordprocessingMLPackage pkg, int n) throws Exception {
		List<Object> body = pkg.getMainDocumentPart().getContents().getBody().getContent();
		for (Object o : body) {
			Object x = XmlUtils.unwrap(o);
			if (x instanceof Tbl && n-- == 0) return (Tr) XmlUtils.unwrap(((Tbl) x).getContent().get(0));
		}
		throw new AssertionError("no such table");
	}

	private static CTCnf cellCnf(Tr row) {
		return ((Tc) XmlUtils.unwrap(row.getContent().get(0))).getTcPr().getCnfStyle();
	}

	private static void check(WordprocessingMLPackage pkg) throws Exception {
		Tr row = row(pkg, 0);
		CTCnf cnf = TableStyleConditions.rowCnf(row.getTrPr());
		assertNull(cnf.getVal());
		assertEquals(STOnOff.ONE, cnf.getFirstRow());
		assertEquals("a stated 0 is kept", STOnOff.ZERO, cnf.getLastRow());
		assertEquals(STOnOff.ZERO, cnf.getLastRowLastColumn());
		assertTrue(TableStyleConditions.fromCnf(cnf).contains(STTblStyleOverrideType.FIRST_ROW));

		assertEquals(STOnOff.ONE, cellCnf(row).getFirstColumn());
		assertTrue(TableStyleConditions.fromCnf(cellCnf(row)).contains(STTblStyleOverrideType.FIRST_COL));

		assertNull("none given, none added", row(pkg, 2).getTrPr());
	}

	@Test
	public void keptThroughAReadAndASave() throws Exception {
		WordprocessingMLPackage pkg = load("attributes-only.docx");
		check(pkg); // read, so written anew
		check(reload(pkg));
	}

	@Test
	public void aStrictDocumentsAreKept() throws Exception {
		WordprocessingMLPackage pkg = load("attributes-strict.docx");
		check(pkg);
		check(reload(pkg));
	}

	private static CTCnf cnf(String attributes) throws Exception {
		return (CTCnf) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:cnfStyle xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
				+ attributes + "/>", org.docx4j.jaxb.Context.jc, CTCnf.class));
	}

	/** Nothing keeps the two forms in step, and the source's spelling of on and off stays */
	@Test
	public void bothFormsAsGiven() throws Exception {
		CTCnf cnf = cnf("w:val=\"100000000000\" w:firstRow=\"false\" w:oddHBand=\"on\"");
		assertEquals("100000000000", cnf.getVal());
		assertEquals(STOnOff.FALSE, cnf.getFirstRow());
		assertEquals(STOnOff.ON, cnf.getOddHBand());
		assertNull(cnf.getLastRow());
	}

	@Test
	public void styleUtilSeesTheAttributes() throws Exception {
		CTCnf first = cnf("w:firstRow=\"1\""), last = cnf("w:lastRow=\"1\""), val = cnf("w:val=\"000000100000\"");
		assertFalse(StyleUtil.isEmpty(first));
		assertTrue(StyleUtil.isEmpty(cnf("")));
		assertFalse(StyleUtil.areEqual(first, last));
		assertTrue(StyleUtil.areEqual(first, cnf("w:firstRow=\"1\"")));

		// one value in two forms: never half of each
		CTCnf applied = StyleUtil.apply(val, cnf("w:firstRow=\"1\""));
		assertNotNull(applied);
		assertTrue(StyleUtil.areEqual(val, applied));
		assertTrue(StyleUtil.areEqual(first, StyleUtil.apply(first, applied)));
	}
}
