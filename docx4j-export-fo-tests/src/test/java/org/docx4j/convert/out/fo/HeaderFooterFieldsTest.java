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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.writer.AbstractFldSimpleWriter;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.DocPropsCustomPart;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.wml.Document;
import org.docx4j.wml.Ftr;
import org.junit.After;
import org.junit.Test;

/**
 * A header's or footer's fields as Word prints them (CR-099 phase 3): Word evaluates DOCPROPERTY, TITLE, SECTION,
 * formulas and IFs there on every page, with field updates off, where the body keeps their stored results (bridge
 * round gold-w22: each field stored "STORED", Word's PDF printing the package's values). A property the package lacks
 * prints Word's error text, reported (D3). A field over PAGE or NUMPAGES keeps its stored result (D4, D5). The
 * property {@code docx4j.convert.out.fields.headerFooterEvaluated} puts the stored results back (D7).
 */
public class HeaderFooterFieldsTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"";
	private static final int[] ROUTES = { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL };
	private static final String MEASURED = "docx4j.convert.out.fo.measuredRegionExtents";

	@After
	public void reset() {
		Docx4jProperties.getProperties().remove(MEASURED);
		Docx4jProperties.getProperties().remove(AbstractFldSimpleWriter.PROPERTY_HEADER_FOOTER_EVALUATED);
	}

	/** A complex field: its instruction (nested fields' runs may be in it), then its stored result. */
	private static String complex(String instr, String stored) {
		return "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>" + instr
				+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>" + stored + "</w:t></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
	}

	private static String instr(String text) {
		return "<w:r><w:instrText xml:space=\"preserve\">" + text + "</w:instrText></w:r>";
	}

	private static String simple(String instr, String stored) {
		return "<w:fldSimple w:instr=\"" + instr + "\"><w:r><w:t>" + stored + "</w:t></w:r></w:fldSimple>";
	}

	private static String p(String content) {
		return "<w:p>" + content + "</w:p>";
	}

	/** gold-w22's footer-field-docprop and -calc shapes, and their body control. */
	private static final String FOOTER = p(complex(instr(" DOCPROPERTY  Company  \\* MERGEFORMAT "), "STORED-company"))
			+ p(simple(" TITLE ", "STORED-title"))
			+ p(simple(" DOCPROPERTY ProbeProp ", "STORED-custom"))
			+ p(simple(" DOCPROPERTY NoSuchProperty ", "STORED-missing"))
			+ p(simple(" SECTION ", "STORED-section"))
			+ p(complex(instr(" = 1200 + 34 "), "STORED-formula"))
			+ p(complex(instr(" = ") + complex(instr(" DOCPROPERTY Count "), "9") + instr(" + 1 "), "STORED-nested"))
			+ p(complex(instr(" IF ") + complex(instr(" PAGE "), "1") + instr(" = 1 \"FIRST-PAGE\" \"LATER-PAGE\" "),
					"STORED-if-page"))
			+ p(complex(instr(" = ") + complex(instr(" NUMPAGES "), "3") + instr(" - 1 "), "STORED-numpages"))
			+ p(simple(" DOCPROPERTY Pages ", "STORED-pages"))
			// Word's own form: the nested field's result stored as w:instrText inside the outer instruction
			+ p(complex(instr(" IF ") + "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>" + instr(" DOCPROPERTY AsDate ")
					+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + instr("20 October 2022")
					+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>" + instr(" = #1/1/1901# \"Unknown\" \"KNOWN-DATE\" "),
					"STORED-if-date"));

	private static final String BODY = p(simple(" DOCPROPERTY ProbeProp ", "BODY-STORED"));

	private static WordprocessingMLPackage pkg() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		org.docx4j.docProps.core.dc.elements.ObjectFactory dc = new org.docx4j.docProps.core.dc.elements.ObjectFactory();
		org.docx4j.docProps.core.dc.elements.SimpleLiteral title = dc.createSimpleLiteral();
		title.getContent().add("The Title");
		pkg.getDocPropsCorePart().getJaxbElement().setTitle(dc.createTitle(title));
		pkg.getDocPropsExtendedPart().getJaxbElement().setCompany("The Company");
		pkg.getDocPropsExtendedPart().getJaxbElement().setPages(1); // stale, as app.xml often is
		DocPropsCustomPart custom = new DocPropsCustomPart();
		custom.setJaxbElement(new org.docx4j.docProps.custom.Properties());
		pkg.addTargetPart(custom);
		custom.setProperty("ProbeProp", "the custom value");
		custom.setProperty("Count", "4100");
		custom.setProperty("AsDate", "2016-03-09T13:00:00Z");
		FooterPart fp = new FooterPart(new PartName("/word/footer1.xml"));
		fp.setPackage(pkg);
		fp.setJaxbElement((Ftr) XmlUtils.unmarshalString("<w:ftr " + NS + ">" + FOOTER + "</w:ftr>",
				org.docx4j.jaxb.Context.jc, Ftr.class));
		String ref = "<w:footerReference w:type=\"default\" r:id=\"" + pkg.getMainDocumentPart().addTargetPart(fp).getId() + "\"/>";
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>"
				+ BODY + "<w:sectPr>" + ref + "<w:pgSz w:w=\"12240\" w:h=\"15840\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"720\" w:footer=\"720\"/>"
				+ "</w:sectPr></w:body></w:document>"));
		return pkg;
	}

	private static String fo(FOSettings settings, int flags) throws Exception {
		Docx4jProperties.setProperty(MEASURED, "true"); // no extent pre-pass: the FO is all that is read
		settings.setOpcPackage(pkg());
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, flags);
		return new String(out.toByteArray(), StandardCharsets.UTF_8);
	}

	private static String route(int flags) {
		return flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT: " : "visitor: ";
	}

	/** The fields gold-w22 measured print the package's values in the footer, and the body keeps its stored result. */
	@Test
	public void aFootersFieldsAreEvaluated() throws Exception {
		for (int flags : ROUTES) {
			String fo = fo(Docx4J.createFOSettings(), flags);
			String r = route(flags);
			assertTrue(r + "DOCPROPERTY of an extended property", fo.contains("The Company"));
			assertTrue(r + "TITLE", fo.contains("The Title"));
			assertTrue(r + "DOCPROPERTY of a custom property", fo.contains("the custom value"));
			assertTrue(r + "a property the package lacks: Word's error text",
					fo.contains("Error! Unknown document property name."));
			assertTrue(r + "a formula", fo.contains("1234"));
			assertTrue(r + "a formula over a nested DOCPROPERTY, evaluated inside out", fo.contains("4101"));
			for (String stored : new String[] { "STORED-company", "STORED-title", "STORED-custom", "STORED-missing",
					"STORED-section", "STORED-formula", "STORED-nested" }) {
				assertFalse(r + "printed as stored: " + stored, fo.contains(stored));
			}
			assertTrue(r + "the body keeps its stored result", fo.contains("BODY-STORED"));
		}
	}

	/** A field over the page or the page count keeps its stored result (D4, D5): docx4j can't evaluate it page by page. */
	@Test
	public void aFieldOverThePageKeepsItsStoredResult() throws Exception {
		for (int flags : ROUTES) {
			String fo = fo(Docx4J.createFOSettings(), flags);
			assertTrue(route(flags) + "IF over PAGE", fo.contains("STORED-if-page"));
			assertFalse(route(flags) + "IF over PAGE decided once", fo.contains("FIRST-PAGE") || fo.contains("LATER-PAGE"));
			assertTrue(route(flags) + "a formula over NUMPAGES", fo.contains("STORED-numpages"));
		}
	}

	/** A statistic Word computes itself keeps its stored result: Word's DOCPROPERTY Pages is its own page count, not
	 *  app.xml's (13459, gate x677). */
	@Test
	public void aLiveStatisticKeepsItsStoredResult() throws Exception {
		for (int flags : ROUTES) {
			assertTrue(route(flags), fo(Docx4J.createFOSettings(), flags).contains("STORED-pages"));
		}
	}

	/** A date property keeps the stored result, with or without a picture: Word writes it in its locale and time zone
	 *  (1ba087fe62, 5fbd8a7228, gates x677 and x678); a text property and other fields don't. */
	@Test
	public void aDatePropertyKeepsTheStoredResult() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		org.docx4j.model.fields.FieldContext ctx = org.docx4j.model.fields.FieldContext.of(pkg);
		assertTrue(AbstractFldSimpleWriter.storedInHeaderFooter(
				org.docx4j.model.fields.FieldInstruction.parse(" DOCPROPERTY AsDate "), ctx));
		assertTrue(AbstractFldSimpleWriter.storedInHeaderFooter(
				org.docx4j.model.fields.FieldInstruction.parse(" DOCPROPERTY AsDate \\@ \"dd/MM/yyyy\" "), ctx));
		assertFalse(AbstractFldSimpleWriter.storedInHeaderFooter(
				org.docx4j.model.fields.FieldInstruction.parse(" DOCPROPERTY ProbeProp "), ctx));
		assertFalse("absent: Word's error text", AbstractFldSimpleWriter.storedInHeaderFooter(
				org.docx4j.model.fields.FieldInstruction.parse(" DOCPROPERTY NoSuchProperty "), ctx));
		assertTrue(AbstractFldSimpleWriter.storedInHeaderFooter(
				org.docx4j.model.fields.FieldInstruction.parse(" DOCPROPERTY  Pages  \\* MERGEFORMAT "), null));
		assertFalse(AbstractFldSimpleWriter.storedInHeaderFooter(
				org.docx4j.model.fields.FieldInstruction.parse(" TITLE "), ctx));
	}

	/** A field over a date property keeps its stored result too: Word computes it from the date as Word writes it
	 *  (5fbd8a7228's IF over DOCPROPERTY RegisteredDate, gate x679). */
	@Test
	public void aFieldOverADatePropertyKeepsItsStoredResult() throws Exception {
		for (int flags : ROUTES) {
			String fo = fo(Docx4J.createFOSettings(), flags);
			assertTrue(route(flags), fo.contains("STORED-if-date"));
			assertFalse(route(flags), fo.contains("KNOWN-DATE"));
			assertFalse(route(flags), fo.contains("2016-03-09T13:00:00Z"));
		}
	}

	/** SECTION prints the section's number, where it stores something else. */
	@Test
	public void sectionIsTheSectionsNumber() throws Exception {
		for (int flags : ROUTES) {
			String fo = fo(Docx4J.createFOSettings(), flags);
			assertFalse(route(flags), fo.contains("STORED-section"));
		}
	}

	/** The unknown property is reported, as a warning: nothing is left out. */
	@Test
	public void anUnknownPropertyIsReported() throws Exception {
		for (int flags : ROUTES) {
			FOSettings settings = Docx4J.createFOSettings();
			fo(settings, flags);
			List<ConversionReport.Entry> found = new ArrayList<ConversionReport.Entry>();
			for (ConversionReport.Entry e : settings.getReport().getEntries()) {
				if (AbstractFldSimpleWriter.FIELD_UNKNOWN_PROPERTY.equals(e.getCode())) found.add(e);
			}
			assertFalse(route(flags) + "reported", found.isEmpty());
			assertTrue(route(flags) + "names the property", found.get(0).getDetail().contains("NoSuchProperty"));
			assertTrue(route(flags) + "nothing left out", settings.getReport().getLeftOut().isEmpty());
		}
	}

	/** The property writes them as stored, as before 17.3.9 (D7). */
	@Test
	public void thePropertyWritesThemAsStored() throws Exception {
		Docx4jProperties.setProperty(AbstractFldSimpleWriter.PROPERTY_HEADER_FOOTER_EVALUATED, "false");
		for (int flags : ROUTES) {
			String fo = fo(Docx4J.createFOSettings(), flags);
			assertTrue(route(flags), fo.contains("STORED-company"));
			assertTrue(route(flags), fo.contains("STORED-formula"));
			assertFalse(route(flags), fo.contains("Error! Unknown document property name."));
			assertEquals(route(flags) + "the body as before", true, fo.contains("BODY-STORED"));
		}
	}
}
