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
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.ErrorHandling;
import org.docx4j.convert.out.OutputIncompleteException;
import org.junit.Test;

/**
 * CR-089 round 5, class M2: the FO's last guard, {@link AbstractFOExporter#xmlCharactersOnly}.  A character XML 1.0 can't
 * hold, raw or as a character reference, had made the FO not well-formed, and lost the whole PDF (round 2's M, a lone
 * surrogate; round 5's M2, {@code &#30;}).  Each is taken out and reported, left out; strict refuses it.
 */
public class XmlCharactersOnlyTest {

	@Test
	public void wellFormedFoIsTheSameString() {
		String fo = "<fo:block>a &#x2028; b &#169; &amp;#30; é 𝐀 \t</fo:block>";
		assertSame(fo, AbstractFOExporter.xmlCharactersOnly(fo));
	}

	@Test
	public void referencesAndRawCharactersXmlCantHoldAreTakenOut() {
		ConversionReport report = new ConversionReport(ErrorHandling.BEST_EFFORT);
		try (ConversionReport.Binding b = report.bind()) {
			String fo = "<fo:block>A&#30;B&#x1F;C&#55349;D￾E\ud835F&#9;G&#x0;H</fo:block>";
			assertEquals("<fo:block>ABCDEF&#9;GH</fo:block>", AbstractFOExporter.xmlCharactersOnly(fo));
		}
		assertEquals(1, report.getLeftOut().size());
		assertEquals(AbstractFOExporter.UNWRITABLE, report.getLeftOut().get(0).getCode());
		assertTrue(report.getLeftOut().get(0).getDetail(), report.getLeftOut().get(0).getDetail().startsWith("6 characters"));
	}

	@Test
	public void strictRefusesIt() {
		ConversionReport report = new ConversionReport(ErrorHandling.STRICT);
		try (ConversionReport.Binding b = report.bind()) {
			AbstractFOExporter.xmlCharactersOnly("<fo:block>A&#30;B</fo:block>");
			fail("strict: refused");
		} catch (OutputIncompleteException expected) {
			assertEquals(AbstractFOExporter.UNWRITABLE, expected.getEntry().getCode());
		}
	}
}
