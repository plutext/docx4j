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
package org.docx4j.openpackaging;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.docx4j.Docx4jProperties;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.exceptions.LimitExceededException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.utils.BoundedRun;
import org.docx4j.utils.BoundedRun.Outcome;
import org.docx4j.utils.DeepStack;
import org.docx4j.utils.XmlParserLimits;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * With the preprocessing transform on the caller's thread ({@code docx4j.jaxb.preprocess.stackKB=0}, which is also
 * where it runs when no thread can be started), a part nested deeper than that thread's stack holds is an
 * unreadable part: its read throws a Docx4JException whose cause is a LimitExceededException standing for the
 * overflow, not a StackOverflowError; and a save writes its bytes as they were loaded.
 *
 * <p>The parsers' depth limit is lifted here and the part is some 3,000 deep, so that the transform runs out of a
 * 1 MB stack whichever compiler the JVM is using.  In a class of its own: its JVM has had the stack run out inside
 * the XSLT processor.</p>
 */
public class DeepPartOnCallersThreadTest {

	private static final int NESTS = 1000;

	@Before
	public void onTheCallersThreadWithNoDepthLimit() {
		Docx4jProperties.setProperty(DeepStack.STACK_KB_PROPERTY, "0");
		Docx4jProperties.setProperty(XmlParserLimits.MAX_ELEMENT_DEPTH_PROPERTY, "0");
	}

	@After
	public void asItWas() {
		Docx4jProperties.getProperties().remove(DeepStack.STACK_KB_PROPERTY);
		Docx4jProperties.getProperties().remove(XmlParserLimits.MAX_ELEMENT_DEPTH_PROPERTY);
	}

	private static byte[] entry(byte[] zip, String name) throws Exception {
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
				if (e.getName().equals(name)) return in.readAllBytes();
			}
		}
		return null;
	}

	/** @return the package, its main part unreadable */
	private static WordprocessingMLPackage unreadable(String what, byte[] docx) throws Exception {
		assertEquals(0, DeepStack.stackBytes());
		final WordprocessingMLPackage pkg = BoundedRun.completes(what + ", load",
				() -> WordprocessingMLPackage.load(new ByteArrayInputStream(docx)), BoundedRun.DEFAULT_TIMEOUT_MS);
		final MainDocumentPart main = pkg.getMainDocumentPart();

		Outcome<?> outcome = BoundedRun.run(what + ", getContents", () -> main.getContents(), BoundedRun.DEFAULT_TIMEOUT_MS);
		assertNotNull(outcome.describe(), outcome.thrown());
		assertSame(outcome.describe(), Docx4JException.class, outcome.thrown().getClass());
		LimitExceededException named = BoundedRun.inChain(outcome.thrown(), LimitExceededException.class);
		assertNotNull(outcome.describe(), named);
		assertTrue(named.getMessage(), named.isStackOverflow());
		assertEquals("unmarshalling /word/document.xml", named.getWalk());
		// it was the transform which ran out: the XSLT processor's frames
		boolean inTheTransform = false;
		for (StackTraceElement frame : named.getCause().getStackTrace()) {
			inTheTransform |= frame.getClassName().startsWith("org.docx4j.org.apache.xalan.");
		}
		assertTrue(named.getMessage(), inTheTransform);
		assertTrue(main.isContentUnreadable());
		return pkg;
	}

	/**
	 * Strict: unreadable; and its save is refused, saying why, as for any Strict part which can't be read (a
	 * Strict package is saved as transitional, which takes every part's content).
	 */
	@Test
	public void aStrictPartTooDeepForTheCallersStackIsUnreadable() throws Exception {
		final WordprocessingMLPackage pkg = unreadable("strict",
				DeepStrictLoadTest.docx(true, DeepStrictLoadTest.tables(NESTS, "")));
		Outcome<?> save = BoundedRun.run("strict, save", () -> {
			pkg.save(new ByteArrayOutputStream());
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertTrue(save.describe(), save.thrown() instanceof Docx4JException);
		StringBuilder messages = new StringBuilder();
		int guard = 0;
		for (Throwable t = save.thrown(); t != null && guard < 64; t = t.getCause() == t ? null : t.getCause(), guard++) {
			messages.append(t.getMessage()).append(" / ");
		}
		assertTrue(messages.toString(), messages.indexOf("Can't save this package") > -1);
	}

	/** Transitional, preprocessed for the element its first unmarshal didn't expect: unreadable, its bytes kept */
	@Test
	public void aTransitionalPartWithUnexpectedContentTooDeepForTheCallersStackIsUnreadable() throws Exception {
		byte[] docx = DeepStrictLoadTest.docx(false, DeepStrictLoadTest.tables(NESTS, DeepStrictLoadTest.UNEXPECTED));
		final WordprocessingMLPackage pkg = unreadable("transitional", docx);
		ByteArrayOutputStream saved = new ByteArrayOutputStream();
		BoundedRun.completes("transitional, save", () -> {
			pkg.save(saved);
			return null;
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
		assertArrayEquals(entry(docx, "word/document.xml"), entry(saved.toByteArray(), "word/document.xml"));
	}
}
