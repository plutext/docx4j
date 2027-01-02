/*
 *  Copyright 2027, Plutext Pty Ltd.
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
package org.docx4j.model.fields;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.ZoneId;

import javax.xml.datatype.DatatypeFactory;

import org.docx4j.docProps.core.dc.terms.W3CDTF;
import org.docx4j.docProps.custom.Properties;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.DocPropsCustomPart;
import org.junit.Test;

/**
 * A DOCPROPERTY whose property is a date, as Word writes it in Sydney (docx4j-core-ts's Word round core-ts-japanese-2).
 * With no picture Word takes its machine's region (8/12/2027 there); docx4j the document's default language.
 */
public class DatePropertyFieldsTest {

	private static final String PICTURE = " \\@ \"d MMMM yyyy HH:mm:ss\" ";

	private static WordprocessingMLPackage pkg() throws Exception {
		WordprocessingMLPackage pkg = FieldEvaluatorsTest.pkg();
		if (pkg.getDocPropsCustomPart() == null) pkg.addDocPropsCustomPart();
		DocPropsCustomPart part = pkg.getDocPropsCustomPart();
		if (part.getJaxbElement() == null) part.setJaxbElement(new Properties());
		add(part, "Morning", "2027-12-08T02:05:06Z");
		add(part, "LastMinute", "2027-12-08T12:59:59Z");
		add(part, "NextDay", "2027-12-08T13:00:00Z");
		add(part, "Winter", "2027-07-08T13:59:59Z");
		add(part, "NoZone", "2027-12-08T20:05:06");
		part.setProperty("Text", "2027-12-08T20:05:06Z");
		W3CDTF created = new W3CDTF();
		created.getContent().add("2027-12-08T05:04:06Z");
		pkg.getDocPropsCorePart().getJaxbElement().setCreated(created);
		pkg.setDateTimeZone(ZoneId.of("Australia/Sydney"));
		return pkg;
	}

	private static void add(DocPropsCustomPart part, String name, String date) throws Exception {
		Properties.Property p = new Properties.Property();
		p.setName(name);
		p.setFmtid("{D5CDD505-2E9C-101B-9397-08002B2CF9AE}");
		p.setPid(100 + part.getJaxbElement().getProperty().size());
		p.setFiletime(DatatypeFactory.newInstance().newXMLGregorianCalendar(date));
		part.getJaxbElement().getProperty().add(p);
	}

	@Test
	public void withAPicture() throws Exception {
		FieldContext ctx = FieldContext.of(pkg()).language("en-US");
		String[][] cases = { { "Morning", "8 December 2027 00:00:00" }, { "LastMinute", "8 December 2027 00:00:00" }, { "NextDay", "9 December 2027 00:00:00" },
				{ "Winter", "8 July 2027 00:00:00" }, { "NoZone", "9 December 2027 00:00:00" }, { "CreateTime", "8 December 2027 16:04:00" },
				{ "Text", "8 December 2027 20:05:06" } }; // a text's time is as it is written
		for (String[] c : cases) assertEquals(c[0], c[1], FieldEvaluators.evaluate(" DOCPROPERTY " + c[0] + PICTURE, ctx));
		assertEquals("8 DECEMBER 2027", FieldEvaluators.evaluate(" DOCPROPERTY Morning \\@ \"d MMMM yyyy\" \\* Upper ", ctx));
		assertEquals("the field's language", "8 Dezember 2027", FieldEvaluators.evaluate(" DOCPROPERTY Morning \\@ \"d MMMM yyyy\" ", ctx.language("de-DE")));
		assertNull("a picture docx4j can't read: the stored result is kept", FieldEvaluators.evaluate(" DOCPROPERTY Morning \\@ \"d de MMMM\" ", ctx));
	}

	@Test
	public void withNoPicture() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		String[][] cases = { { "en-AU", "8/12/2027", "9/12/2027", "8/12/2027 4:04 PM" }, { "en-US", "12/8/2027", "12/9/2027", "12/8/2027 4:04 PM" },
				{ "de-DE", "08.12.2027", "09.12.2027", "08.12.2027 16:04" } };
		for (String[] c : cases) {
			pkg.getMainDocumentPart().getStyleDefinitionsPart(true).getJaxbElement().getDocDefaults().getRPrDefault().getRPr().getLang().setVal(c[0]);
			FieldContext ctx = FieldContext.of(pkg);
			assertEquals(c[1], FieldEvaluators.evaluate(" DOCPROPERTY Morning ", ctx));
			assertEquals(c[2], FieldEvaluators.evaluate(" DOCPROPERTY nextday \\* MERGEFORMAT ", ctx));
			assertEquals(c[3], FieldEvaluators.evaluate(" DOCPROPERTY CreateTime ", ctx));
			assertEquals("a date is no number", c[1], FieldEvaluators.evaluate(" DOCPROPERTY Morning \\# \"0\" ", ctx));
			assertEquals("a text", "2027-12-08T20:05:06Z", FieldEvaluators.evaluate(" DOCPROPERTY Text ", ctx));
		}
	}
}
