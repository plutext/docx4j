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
package org.docx4j.convert.out;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * CR-089 phase 8 (Jason, 2026-11-30: "Better for an error to finger the producer (eg "suspected cause PHPWord")"): a
 * conversion's report names the document's producer from its docProps/app.xml, and strict's refusal ends with it, as
 * a suspected cause where it isn't Microsoft Office.
 */
public class ConversionReportProducerTest {

	private static WordprocessingMLPackage producedBy(String application, String version) throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		p.getDocPropsExtendedPart().getContents().setApplication(application);
		p.getDocPropsExtendedPart().getContents().setAppVersion(version);
		return p;
	}

	@Test
	public void theApplicationAndItsVersion() throws Exception {
		assertEquals("PHPWord", ConversionReport.producerOf(producedBy("PHPWord", null)));
		assertEquals("Microsoft Office Word 16.0000", ConversionReport.producerOf(producedBy("Microsoft Office Word", "16.0000")));
		assertEquals("LibreOffice/24.2.0.3$Windows_X86_64", ConversionReport.producerOf(producedBy(" LibreOffice/24.2.0.3$Windows_X86_64 ", "")));
	}

	@Test
	public void noneNamed() throws Exception {
		assertNull("createPackage's app.xml names no application", ConversionReport.producerOf(WordprocessingMLPackage.createPackage()));
		assertNull(ConversionReport.producerOf(producedBy("  ", "16.0000")));
		assertNull("no docProps/app.xml", ConversionReport.producerOf(new WordprocessingMLPackage()));
		assertNull(ConversionReport.producerOf(null));
	}

	@Test
	public void aLongOneIsCut() throws Exception {
		StringBuilder app = new StringBuilder();
		for (int i = 0; i < 15; i++) app.append("Producer ");
		String p = ConversionReport.producerOf(producedBy(app.toString(), null));
		assertEquals(101, p.length());
		assertTrue(p.endsWith("…"));
	}

	@Test
	public void suspectedWhereNotMicrosoftOffice() {
		ConversionReport r = new ConversionReport(ErrorHandling.BEST_EFFORT);
		assertFalse(r.isProducerSuspected());
		assertEquals("", r.producerNote());
		r.setProducer("PHPWord");
		assertTrue(r.isProducerSuspected());
		assertEquals(" (suspected cause: PHPWord, the document's producer per its docProps/app.xml)", r.producerNote());
		r.setProducer("Microsoft Office Word 16.0000");
		assertFalse(r.isProducerSuspected());
		assertEquals(" (the document's producer: Microsoft Office Word 16.0000, per its docProps/app.xml)", r.producerNote());
		assertTrue(r.toString(), r.toString().contains("producer Microsoft Office Word 16.0000"));
	}

	@Test
	public void strictsRefusalEndsWithIt() {
		for (String[] c : new String[][] {
				{"PHPWord", "render.element.failed: a picture (suspected cause: PHPWord, the document's producer per its docProps/app.xml)"},
				{"Microsoft Macintosh Word 14.0000", "render.element.failed: a picture (the document's producer: Microsoft Macintosh Word 14.0000, per its docProps/app.xml)"},
				{null, "render.element.failed: a picture"}}) {
			ConversionReport r = new ConversionReport(ErrorHandling.STRICT);
			r.setProducer(c[0]);
			r.add(ConversionReport.ELEMENT_FAILED, "a picture", true);
			try {
				r.checkComplete();
				fail("strict refuses it");
			} catch (OutputIncompleteException e) {
				assertEquals(c[1], e.getMessage());
				assertEquals(ConversionReport.ELEMENT_FAILED, e.getEntry().getCode());
			}
		}
	}

	/** A refusal made at a reporting point (the walk's guard, a preprocess step), not by checkComplete: its message
	 *  takes the producer from the report bound to the conversion's thread. */
	@Test
	public void aRefusalAtAReportingPointTakesTheBoundReports() {
		ConversionReport r = new ConversionReport(ErrorHandling.STRICT);
		r.setProducer("LibreOffice/24.2.0.3$Windows_X86_64");
		ConversionReport.Entry entry = r.add(ConversionReport.PREPROCESS_FAILED, "a step", true);
		try (ConversionReport.Binding b = r.bind()) {
			assertEquals("render.preprocess.failed: a step (suspected cause: LibreOffice/24.2.0.3$Windows_X86_64, "
					+ "the document's producer per its docProps/app.xml)", new OutputIncompleteException(entry, null).getMessage());
		}
		assertEquals("unbound: none", "render.preprocess.failed: a step", new OutputIncompleteException(entry, null).getMessage());
	}
}
