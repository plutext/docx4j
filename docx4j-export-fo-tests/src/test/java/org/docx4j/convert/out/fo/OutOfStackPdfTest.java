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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.ErrorHandling;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.OutputIncompleteException;
import org.docx4j.model.images.AbstractWordXmlPicture;
import org.docx4j.model.images.ConversionImageHandler;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.exceptions.LimitExceededException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.relationships.Relationship;
import org.docx4j.utils.BoundedRun;
import org.docx4j.utils.BoundedRun.Outcome;
import org.junit.Test;

/**
 * Running out of thread stack inside a conversion to PDF is a Docx4JException naming it, with no output, under
 * best-effort error handling as under strict; not a StackOverflowError (an Error, which passes a caller's
 * {@code catch (Exception)}).
 *
 * <p>The stack is overflowed from code of the test's own, an image handler, so that it overflows whatever depth
 * docx4j's own walks come to follow; on a thread of {@link BoundedRun}'s, with the JVM's default stack.</p>
 */
public class OutOfStackPdfTest {

	/** Recurses until the stack runs out */
	static int sink(int n) {
		return n == Integer.MAX_VALUE ? n : 1 + sink(n + 1);
	}

	/** An image handler which, while armed, runs out of stack at each picture */
	static final class ArmedHandler implements ConversionImageHandler {
		volatile boolean armed = true;

		@Override
		public String handleImage(AbstractWordXmlPicture picture, Relationship relationship, BinaryPart part)
				throws Docx4JException {
			return armed ? String.valueOf(sink(0)) : null;
		}
	}

	private static byte[] png() throws Exception {
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(8, 6, java.awt.image.BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	/** "BEFORE", a paragraph holding a picture, "AFTER" */
	private static WordprocessingMLPackage withPicture() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().addParagraphOfText("BEFORE");
		BinaryPartAbstractImage part = BinaryPartAbstractImage.createImagePart(pkg, png());
		org.docx4j.dml.wordprocessingDrawing.Inline inline = part.createImageInline("p", "picture", 1, 2, 2880, false);
		org.docx4j.wml.R r = new org.docx4j.wml.R();
		org.docx4j.wml.Drawing drawing = new org.docx4j.wml.Drawing();
		drawing.getAnchorOrInline().add(inline);
		r.getContent().add(drawing);
		org.docx4j.wml.P p = new org.docx4j.wml.P();
		p.getContent().add(r);
		pkg.getMainDocumentPart().getContent().add(p);
		pkg.getMainDocumentPart().addParagraphOfText("AFTER");
		return pkg;
	}

	private static Outcome<byte[]> toPDF(final FOSettings settings) {
		return BoundedRun.run("toFO", () -> {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toFO(settings, out, Docx4J.FLAG_EXPORT_PREFER_NONXSL);
			return out.toByteArray();
		}, 120_000);
	}

	@Test
	public void aConversionOutOfStackIsNamedAndGivesNoOutput() throws Exception {
		for (ErrorHandling handling : ErrorHandling.values()) {
			FOSettings settings = Docx4J.createFOSettings();
			settings.setOpcPackage(withPicture());
			settings.setErrorHandling(handling);
			ArmedHandler handler = new ArmedHandler();
			settings.setImageHandler(handler);

			Outcome<byte[]> outcome = toPDF(settings);
			Throwable t = outcome.thrown();
			assertTrue(handling + ": " + outcome.describe(), t instanceof Docx4JException);
			LimitExceededException named = BoundedRun.inChain(t, LimitExceededException.class);
			assertNotNull(outcome.describe(), named);
			assertTrue(named.getMessage(), named.isStackOverflow());
			assertEquals("converting the package", named.getWalk());
			assertTrue(named.getMessage(), named.getMessage().contains("OutOfStackPdfTest.sink"));
			OutputIncompleteException incomplete = BoundedRun.inChain(t, OutputIncompleteException.class);
			assertNotNull(handling.toString(), incomplete);
			assertEquals(ConversionReport.STACK_OVERFLOW, incomplete.getEntry().getCode());
			assertEquals(ConversionReport.STACK_OVERFLOW, settings.getReport().getFirstFatal().getCode());
			assertNull(ConversionReport.current());

			// the same settings convert as usual once the stack no longer runs out
			handler.armed = false;
			Outcome<byte[]> next = toPDF(settings);
			assertNull(next.describe(), next.thrown());
			byte[] pdf = next.value();
			assertTrue("a PDF, " + pdf.length + " bytes", pdf.length > 4 && pdf[0] == '%' && pdf[1] == 'P');
		}
	}
}
