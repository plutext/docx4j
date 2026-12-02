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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.exceptions.InvalidFormatException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.utils.DeepStack;
import org.junit.After;
import org.junit.Test;

/**
 * Which thread a part is put through the preprocessing stylesheet on: the caller's, where the part is nested no
 * deeper than the threshold (100 elements), read once; and for a part one level deeper, the caller's until the
 * depth is met, then a thread with stack for it, the part read again from the start.  What is made is the same
 * either way, and the same as the transform makes when every part goes to the thread.
 */
public class DeepPartThreadTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	@After
	public void asItWas() {
		Docx4jProperties.getProperties().remove(DeepStack.CALLER_DEPTH_PROPERTY);
		Docx4jProperties.getProperties().remove(DeepStack.STACK_KB_PROPERTY);
	}

	/** A main document part which says on which thread each reader on its XML is opened */
	public static final class Watched extends MainDocumentPart {

		final List<Thread> opened = Collections.synchronizedList(new ArrayList<Thread>());

		public Watched() throws InvalidFormatException {
			super();
		}

		@Override
		protected XMLStreamReader inputStreamToXSR(InputStream is) throws XMLStreamException {
			opened.add(Thread.currentThread());
			return super.inputStreamToXSR(is);
		}

		org.w3c.dom.Document preprocessed(byte[] xml) throws Exception {
			return transformToDom(new ByteArrayInputStream(xml));
		}

		org.w3c.dom.Document transformToDomOf(InputStream is) throws Exception {
			return transformToDom(is);
		}
	}

	private static Watched part() throws Exception {
		WordprocessingMLPackage pkg = new WordprocessingMLPackage();
		Watched part = new Watched();
		pkg.addTargetPart(part);
		return part;
	}

	/**
	 * A document whose deepest element is this deep: w:document, w:body, w:customXml elements one in another,
	 * then w:p, w:r, w:t and in it an element the stylesheet drops; with paragraphs before and after.
	 */
	private static byte[] documentThisDeep(int depth) {
		int wrappers = depth - 6;
		StringBuilder sb = new StringBuilder("<w:document xmlns:w=\"" + W + "\" xmlns:wx=\"http://example.org/unknown\"><w:body>");
		sb.append("<w:p><w:r><w:t>BEFORE</w:t></w:r></w:p>");
		for (int i = 0; i < wrappers; i++) sb.append("<w:customXml w:element=\"e" + i + "\">");
		sb.append("<w:p><w:r><w:t>DEEP<wx:unknown>dropped</wx:unknown></w:t></w:r></w:p>");
		for (int i = 0; i < wrappers; i++) sb.append("</w:customXml>");
		sb.append("<w:p><w:r><w:t>AFTER</w:t></w:r></w:p></w:body></w:document>");
		return sb.toString().getBytes(StandardCharsets.UTF_8);
	}

	private static String xml(org.w3c.dom.Document doc) {
		return XmlUtils.w3CDomNodeToString(doc);
	}

	@Test
	public void aPartAtTheThresholdStaysOnTheCallersThread() throws Exception {
		Watched part = part();
		org.w3c.dom.Document made = part.preprocessed(documentThisDeep(100));
		assertEquals("read once, on this thread", Collections.singletonList(Thread.currentThread()), part.opened);
		String xml = xml(made);
		assertTrue(xml.contains("BEFORE") && xml.contains("DEEP") && xml.contains("AFTER"));
	}

	@Test
	public void aPartOneLevelDeeperMovesAndIsMadeTheSame() throws Exception {
		byte[] deeper = documentThisDeep(101);
		Watched part = part();
		org.w3c.dom.Document made = part.preprocessed(deeper);
		assertEquals("read on this thread until the depth is met, then again on the other", 2, part.opened.size());
		assertSame(Thread.currentThread(), part.opened.get(0));
		assertNotSame(Thread.currentThread(), part.opened.get(1));
		assertEquals(Thread.currentThread().getName() + " (docx4j mc-preprocessor)", part.opened.get(1).getName());
		String moved = xml(made);
		assertTrue(moved.contains("BEFORE") && moved.contains("DEEP") && moved.contains("AFTER"));

		// as the transform makes it run straight through on the thread
		Docx4jProperties.setProperty(DeepStack.CALLER_DEPTH_PROPERTY, "0");
		Watched straight = part();
		String onTheThread = xml(straight.preprocessed(deeper));
		assertEquals(1, straight.opened.size());
		assertNotSame(Thread.currentThread(), straight.opened.get(0));
		assertEquals(onTheThread, moved);

		// and as it makes it on the caller's thread alone (this one has stack for 101 levels)
		Docx4jProperties.getProperties().remove(DeepStack.CALLER_DEPTH_PROPERTY);
		Docx4jProperties.setProperty(DeepStack.STACK_KB_PROPERTY, "0");
		Watched alone = part();
		String onTheCallers = xml(alone.preprocessed(deeper));
		assertEquals(Collections.singletonList(Thread.currentThread()), alone.opened);
		assertEquals(onTheCallers, moved);
	}

	/** The threshold as set: a part 41 deep moves at 40, and stays at 41 */
	@Test
	public void theThresholdIsTheKeys() throws Exception {
		byte[] xml = documentThisDeep(41);
		Docx4jProperties.setProperty(DeepStack.CALLER_DEPTH_PROPERTY, "40");
		Watched part = part();
		part.preprocessed(xml);
		assertEquals(2, part.opened.size());
		Docx4jProperties.setProperty(DeepStack.CALLER_DEPTH_PROPERTY, "41");
		part = part();
		part.preprocessed(xml);
		assertEquals(1, part.opened.size());
	}

	/** A stream which can't be rewound is read once, on the thread */
	@Test
	public void aStreamWhichCannotBeRewoundGoesToTheThreadAtOnce() throws Exception {
		Watched part = part();
		InputStream once = new java.io.FilterInputStream(new ByteArrayInputStream(documentThisDeep(20))) {
			@Override
			public boolean markSupported() {
				return false;
			}
		};
		org.w3c.dom.Document made = part.transformToDomOf(once);
		assertEquals(1, part.opened.size());
		assertNotSame(Thread.currentThread(), part.opened.get(0));
		assertTrue(xml(made).contains("DEEP"));
	}
}
