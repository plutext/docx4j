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
package org.docx4j.model.fields.merge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.StringWriter;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.TextUtils;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.Body;
import org.docx4j.wml.CTRel;
import org.docx4j.wml.Hdr;
import org.docx4j.wml.HeaderReference;
import org.docx4j.wml.HdrFtrRef;
import org.docx4j.wml.P;
import org.docx4j.wml.SectPr;
import org.docx4j.wml.Tbl;
import org.junit.Test;

/**
 * The sections of a consolidated merge (MailMerger.getConsolidatedResultCrude): one for each record, the last record's
 * in the body's sectPr, as Word's merge writes them.  Until 17.3.8 each record's last paragraph had a section break,
 * the last record's too, so the body's own sectPr followed an empty section: N records made N+1 sections, the last a
 * blank page, without the records' headers and footers (found from PR #141).
 */
public class MailMergeSectionsTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String R = "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"";

	private static final String MERGEFIELD = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>"
			+ "<w:r><w:instrText xml:space=\"preserve\"> MERGEFIELD name </w:instrText></w:r>"
			+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>«name»</w:t></w:r>"
			+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";

	private static final String LETTER = "<w:p><w:r><w:t xml:space=\"preserve\">Dear </w:t></w:r>" + MERGEFIELD + "</w:p>";

	private static final String SECT_PR = "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
			+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr>";

	private static WordprocessingMLPackage template(String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document " + W + " " + R + "><w:body>" + body + "</w:body></w:document>"));
		return pkg;
	}

	private static List<Map<DataFieldName, String>> records(String... names) {
		List<Map<DataFieldName, String>> data = new ArrayList<Map<DataFieldName, String>>();
		for (String name : names) {
			Map<DataFieldName, String> record = new HashMap<DataFieldName, String>();
			record.put(new DataFieldName("name"), name);
			data.add(record);
		}
		return data;
	}

	private static String text(Object o) throws Exception {
		StringWriter sw = new StringWriter();
		TextUtils.extractText(o, sw);
		return sw.toString();
	}

	/** Each section's text, a section ending at a paragraph's sectPr or at the end of the body (its sectPr) */
	private static List<String> sections(WordprocessingMLPackage merged) throws Exception {
		Body body = merged.getMainDocumentPart().getJaxbElement().getBody();
		List<String> sections = new ArrayList<String>();
		StringBuilder section = new StringBuilder();
		for (Object o : body.getContent()) {
			o = XmlUtils.unwrap(o);
			section.append(text(o).trim()).append(o instanceof Tbl ? "[table]" : "").append('|');
			if (o instanceof P && ((P) o).getPPr() != null && ((P) o).getPPr().getSectPr() != null) {
				sections.add(section.toString());
				section = new StringBuilder();
			}
		}
		assertNotNull("the body has its sectPr", body.getSectPr());
		sections.add(section.toString());
		return sections;
	}

	@Test
	public void eachRecordIsOneSection() throws Exception {
		WordprocessingMLPackage merged = new MailMerger(template(LETTER + SECT_PR)).getConsolidatedResultCrude(records("Ann", "Bob"), false);
		List<String> sections = sections(merged);
		assertEquals(sections.toString(), 2, sections.size());
		assertEquals("Dear Ann|", sections.get(0));
		assertEquals("Dear Bob|", sections.get(1));

		// the last section's properties are the template's, its page numbers restarting as the others' do
		SectPr last = merged.getMainDocumentPart().getJaxbElement().getBody().getSectPr();
		assertEquals(BigInteger.valueOf(11906), last.getPgSz().getW());
		assertEquals(BigInteger.ONE, last.getPgNumType().getStart());
	}

	@Test
	public void oneRecordIsOneSection() throws Exception {
		List<String> sections = sections(new MailMerger(template(LETTER + SECT_PR)).getConsolidatedResultCrude(records("Ann"), false));
		assertEquals(sections.toString(), 1, sections.size());
		assertEquals("Dear Ann|", sections.get(0));
	}

	/** A template with no sectPr of its own: its records' sections are made, the last in the body */
	@Test
	public void aTemplateWithNoSectPr() throws Exception {
		List<String> sections = sections(new MailMerger(template(LETTER)).getConsolidatedResultCrude(records("Ann", "Bob", "Cy"), false));
		assertEquals(sections.toString(), 3, sections.size());
		assertEquals("Dear Cy|", sections.get(2));
	}

	/** A template whose last paragraph holds its sectPr, and the body none: the last record's break goes too */
	@Test
	public void aTemplateWhoseLastParagraphHoldsItsSectPr() throws Exception {
		String letter = "<w:p><w:pPr>" + SECT_PR + "</w:pPr><w:r><w:t xml:space=\"preserve\">Dear </w:t></w:r>" + MERGEFIELD + "</w:p>";
		List<String> sections = sections(new MailMerger(template(letter)).getConsolidatedResultCrude(records("Ann", "Bob"), false));
		assertEquals(sections.toString(), 2, sections.size());
		assertEquals("Dear Bob|", sections.get(1));
	}

	/** A record ending with a table: the last is given no paragraph to hold a section break, which goes in the body */
	@Test
	public void aRecordEndingWithATable() throws Exception {
		String table = "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:p><w:r><w:t>cell</w:t></w:r></w:p></w:tc></w:tr></w:tbl>";
		List<String> sections = sections(new MailMerger(template(LETTER + table + SECT_PR)).getConsolidatedResultCrude(records("Ann", "Bob"), false));
		assertEquals(sections.toString(), 2, sections.size());
		assertEquals("Dear Ann|cell[table]||", sections.get(0)); // the paragraph made to hold the first record's break
		assertEquals("Dear Bob|cell[table]|", sections.get(1));
	}

	/** Each record's headers, the last record's referred to from the body's sectPr */
	@Test
	public void eachSectionHasItsRecordsHeader() throws Exception {
		WordprocessingMLPackage pkg = template(LETTER + SECT_PR);
		HeaderPart header = new HeaderPart();
		header.setJaxbElement((Hdr) XmlUtils.unmarshalString("<w:hdr " + W + "><w:p><w:r><w:t xml:space=\"preserve\">To </w:t></w:r>" + MERGEFIELD + "</w:p></w:hdr>"));
		Relationship rel = pkg.getMainDocumentPart().addTargetPart(header);
		HeaderReference ref = new HeaderReference();
		ref.setId(rel.getId());
		ref.setType(HdrFtrRef.DEFAULT);
		pkg.getMainDocumentPart().getJaxbElement().getBody().getSectPr().getEGHdrFtrReferences().add(ref);

		WordprocessingMLPackage merged = new MailMerger(pkg).getConsolidatedResultCrude(records("Ann", "Bob"), true);
		Body body = merged.getMainDocumentPart().getJaxbElement().getBody();
		RelationshipsPart rels = merged.getMainDocumentPart().getRelationshipsPart();

		List<SectPr> sectPrs = new ArrayList<SectPr>();
		for (Object o : body.getContent()) {
			o = XmlUtils.unwrap(o);
			if (o instanceof P && ((P) o).getPPr() != null && ((P) o).getPPr().getSectPr() != null) sectPrs.add(((P) o).getPPr().getSectPr());
		}
		sectPrs.add(body.getSectPr());
		assertEquals(2, sectPrs.size());

		String[] expected = { "To Ann", "To Bob" };
		for (int s = 0; s < 2; s++) {
			List<CTRel> refs = sectPrs.get(s).getEGHdrFtrReferences();
			assertEquals("section " + s, 1, refs.size());
			HeaderPart part = (HeaderPart) rels.getPart(refs.get(0).getId());
			assertTrue("section " + s + ": " + text(part.getJaxbElement()), text(part.getJaxbElement()).contains(expected[s]));
		}
		assertNull("no paragraph of the last record has a section break", ((P) XmlUtils.unwrap(body.getContent().get(body.getContent().size() - 1))).getPPr() == null
				? null : ((P) XmlUtils.unwrap(body.getContent().get(body.getContent().size() - 1))).getPPr().getSectPr());
	}
}
