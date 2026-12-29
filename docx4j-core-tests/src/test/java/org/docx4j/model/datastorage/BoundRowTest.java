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
package org.docx4j.model.datastorage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;

/**
 * A control with a w:dataBinding round a table row, or round several cells, is left as it is (CR-106): Word repairs a
 * document with one whatever it holds, and until 17.3.10 binding took out every cell but the first. The files are inputs of
 * docx4j-python's Word round cr049-w0 (its CR-049): a control bound to a node of NEWVALUE, its text OLD1, OLD2, ...
 */
public class BoundRowTest {

	private static final String IMPLEMENTATION = "docx4j.model.datastorage.BindingHandler.Implementation";
	private static final String[] BINDERS = { "BindingTraverserXSLT", "BindingTraverserNonXSLT", "BindingTraverserStAX" };

	private static WordprocessingMLPackage load(String shape) throws Exception {
		return WordprocessingMLPackage.load(new File(System.getProperty("user.dir") + "/src/test/resources/OpenDoPE/bound-rows/" + shape + ".docx"));
	}

	private static String xml(WordprocessingMLPackage pkg) {
		return XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
	}

	private static WordprocessingMLPackage bind(WordprocessingMLPackage pkg, String binder) throws Exception {
		String before = Docx4jProperties.getProperty(IMPLEMENTATION, "BindingTraverserNonXSLT");
		Docx4jProperties.setProperty(IMPLEMENTATION, binder);
		try {
			Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
		} finally {
			Docx4jProperties.setProperty(IMPLEMENTATION, before);
		}
		return pkg;
	}

	/** The control: its properties, and its content. */
	private static String control(String xml) {
		Matcher m = Pattern.compile("<w:alias w:val=\"Bound\"/>.*</w:sdtContent>", Pattern.DOTALL).matcher(xml);
		assertTrue(xml, m.find());
		return m.group().replaceAll("<w:id w:val=\"[^\"]*\"/>", "").replaceAll(">\\s+<", "><");
	}

	private static int count(String s, String of) {
		return s.split(Pattern.quote(of), -1).length - 1;
	}

	@Test
	public void leftAsTheyAre() throws Exception {
		for (String shape : new String[] { "tr-pair", "tr-pair-none", "tr-pair-rich", "tr-rows", "tr-single", "tr-empty", "same-tr-pair", "d4j-tr-pair", "tc-cells" }) {
			String before = control(xml(load(shape)));
			for (String binder : BINDERS) assertEquals(shape + ", " + binder, before, control(xml(bind(load(shape), binder))));
		}
	}

	/** One cell is bound as before, and a cell of two paragraphs keeps one: Word opens both silently. */
	@Test
	public void oneCellIsBound() throws Exception {
		for (String shape : new String[] { "tc-one", "tc-two" }) {
			for (String binder : BINDERS) {
				String control = control(xml(bind(load(shape), binder)));
				assertTrue(shape + ", " + binder + ": " + control, control.contains(">NEWVALUE</w:t>") && !control.contains("OLD"));
				assertEquals(shape + ", " + binder, 1, count(control, "<w:p>") + count(control, "<w:p "));
			}
		}
	}

	/** The controls in the row's cells are bound. */
	@Test
	public void theControlsInsideAreBound() throws Exception {
		for (String binder : BINDERS) {
			WordprocessingMLPackage pkg = load("tr-pair");
			String xml = xml(pkg);
			Matcher m = Pattern.compile("<w:dataBinding[^>]*/>").matcher(xml);
			assertTrue(m.find());
			String inner = "<w:sdt><w:sdtPr><w:id w:val=\"49777\"/>" + m.group() + "<w:text/></w:sdtPr><w:sdtContent><w:r><w:t>INNER</w:t></w:r></w:sdtContent></w:sdt>";
			pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(xml.replaceFirst("<w:r>\\s*<w:t>OLD2</w:t>\\s*</w:r>", Matcher.quoteReplacement(inner))));
			String bound = control(xml(bind(pkg, binder)));
			assertTrue(binder + ": " + bound, bound.contains(">OLD1<") && bound.contains(">NEWVALUE<") && !bound.contains("INNER"));
			assertEquals(binder, 2, count(bound, "<w:tc>"));
		}
	}

	/** A control with two versions of one cell, in an mc:AlternateContent, is round one cell. */
	@Test
	public void theBranchesOfOneCell() throws Exception {
		for (String binder : new String[] { "BindingTraverserXSLT", "BindingTraverserNonXSLT" }) {
			WordprocessingMLPackage pkg = load("tc-one");
			String xml = xml(pkg);
			Matcher m = Pattern.compile("(<w:alias w:val=\"Bound\"/>.*?<w:sdtContent>)(.*?)(</w:sdtContent>)", Pattern.DOTALL).matcher(xml);
			assertTrue(m.find());
			String cell = m.group(2);
			String two = "<mc:AlternateContent xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"><mc:Choice Requires=\"w14\">" + cell
					+ "</mc:Choice><mc:Fallback>" + cell + "</mc:Fallback></mc:AlternateContent>";
			pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(xml.substring(0, m.start(2)) + two + xml.substring(m.end(2))));
			assertTrue(binder, control(xml(bind(pkg, binder))).contains("NEWVALUE"));
		}
	}
}
