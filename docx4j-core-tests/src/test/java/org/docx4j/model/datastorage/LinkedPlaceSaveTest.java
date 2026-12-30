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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.TraversalUtil;
import org.docx4j.TraversalUtil.CallbackImpl;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.McMode;
import org.docx4j.model.text.LinkedPlaceRepair;
import org.docx4j.model.text.TextOptions;
import org.docx4j.model.text.Texts;
import org.docx4j.openpackaging.io.SaveToZipFile;
import org.docx4j.openpackaging.io3.LoadOptions;
import org.docx4j.openpackaging.io3.RepairMode;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.Hdr;
import org.docx4j.wml.SdtElement;
import org.junit.Test;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * A save, with no binding before it, of a document opened with a repair mode: it holds what that mode reads, and nothing Word
 * would repair, but for the controls whose content Word's repair keeps (CR-106 section 8). Only where the caller chose the mode
 * when opening the file. The files are {@link LinkedPlaceTest}'s.
 */
public class LinkedPlaceSaveTest {

	private static final File FILES = new File(System.getProperty("user.dir") + "/src/test/resources/OpenDoPE/linked-place");

	/** Those Word's repair keeps, at word; and, at all, one linked by w15:dataBinding with no type, which Word opens silently. */
	private static final List<String> LEFT_AT_WORD = Arrays.asList("nested-same-para.docx", "nested-parent-para.docx");
	private static final List<String> LEFT_AT_ALL = Arrays.asList("nested-w15-para.docx");

	private static WordprocessingMLPackage load(String name, RepairMode mode) throws Exception {
		return WordprocessingMLPackage.load(new File(FILES, name), new LoadOptions().repairMode(mode));
	}

	private static byte[] save(WordprocessingMLPackage pkg) throws Exception {
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		pkg.save(bos);
		return bos.toByteArray();
	}

	private static WordprocessingMLPackage load(byte[] bytes) throws Exception {
		return WordprocessingMLPackage.load(new ByteArrayInputStream(bytes));
	}

	private static String text(WordprocessingMLPackage pkg) throws Exception {
		return Texts.plainText(pkg, new TextOptions());
	}

	private static byte[] entry(byte[] zip, String name) throws Exception {
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) if (e.getName().equals(name)) return in.readAllBytes();
		}
		throw new IllegalStateException(name);
	}

	private static byte[] stored(String name) throws Exception {
		return entry(java.nio.file.Files.readAllBytes(new File(FILES, name).toPath()), "word/document.xml");
	}

	/** The linked controls which Word would still repair. */
	private static int wouldBeRepaired(Object content) {
		final int[] n = new int[1];
		new TraversalUtil(content, new CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				if (o instanceof SdtElement && ((SdtElement) o).getSdtPr().getDataBinding() != null && LinkedPlace.holdsMoreThanOneValue((SdtElement) o)) n[0]++;
				return null;
			}
		}, McMode.ALL);
		return n[0];
	}

	private static int wouldBeRepaired(WordprocessingMLPackage pkg) throws Exception {
		return wouldBeRepaired(pkg.getMainDocumentPart().getContents());
	}

	@Test
	public void everyFile() throws Exception {
		File[] files = FILES.listFiles((dir, name) -> name.endsWith(".docx"));
		assertTrue(String.valueOf(files.length), files.length > 30);
		for (File file : files) {
			for (RepairMode mode : new RepairMode[] { RepairMode.WORD, RepairMode.ALL }) {
				String at = file.getName() + ", " + mode;
				WordprocessingMLPackage saved = load(save(load(file.getName(), mode)));
				assertEquals(at, text(load(file.getName(), mode)), text(saved));
				boolean left = (mode == RepairMode.WORD ? LEFT_AT_WORD : LEFT_AT_ALL).contains(file.getName());
				assertEquals(at, left, wouldBeRepaired(saved) > 0);
			}
		}
	}

	/** At word the control keeps its link, and holds the value; at all it keeps its content, and loses its link and type but not its tag. */
	@Test
	public void whatIsWritten() throws Exception {
		String word = XmlUtils.marshaltoString(load(save(load("tbl.docx", RepairMode.WORD))).getMainDocumentPart().getContents(), true, false);
		assertTrue(word, word.contains("w:dataBinding") && word.contains(">NEWVALUE<") && !word.contains(">OLD1<"));
		String all = XmlUtils.marshaltoString(load(save(load("tbl.docx", RepairMode.ALL))).getMainDocumentPart().getContents(), true, false);
		assertTrue(all, all.contains(">OLD1<") && all.contains(">OLD4<") && all.contains("<w:tag "));
		assertFalse(all, all.contains("w:dataBinding") || all.contains("<w:text/>"));
	}

	/** The mode is the property's, or set after the load, or none: the document part is written as it came. */
	@Test
	public void onlyWhereTheCallerChoseIt() throws Exception {
		assertArrayEquals(stored("tbl.docx"), entry(save(load("tbl.docx", RepairMode.NONE)), "word/document.xml"));
		for (String mode : new String[] { "word", "all" }) {
			Docx4jProperties.setProperty(RepairMode.PROPERTY, mode);
			try {
				WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(FILES, "tbl.docx"));
				assertFalse(pkg.isRepairModeChosen());
				assertArrayEquals(mode, stored("tbl.docx"), entry(save(pkg), "word/document.xml"));
			} finally {
				Docx4jProperties.getProperties().remove(RepairMode.PROPERTY);
			}
			WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(FILES, "tbl.docx"));
			pkg.setRepairMode(RepairMode.parse(mode));
			assertArrayEquals(mode, stored("tbl.docx"), entry(save(pkg), "word/document.xml"));
		}
	}

	/** A part with a link but nothing to repair isn't read for it, and is written byte for byte. */
	@Test
	public void aPartWithNothingToRepair() throws Exception {
		for (String name : new String[] { "tbl-one-old.docx", "nested-same-para.docx" }) {
			WordprocessingMLPackage pkg = load(name, RepairMode.WORD);
			byte[] saved = save(pkg);
			assertFalse(name, pkg.getMainDocumentPart().isUnmarshalled());
			assertArrayEquals(name, stored(name), entry(saved, "word/document.xml"));
		}
	}

	@Test
	public void everyWayOfSaving() throws Exception {
		for (RepairMode mode : new RepairMode[] { RepairMode.WORD, RepairMode.ALL }) {
			String expected = text(load("nested-tbl-text.docx", mode));

			ByteArrayOutputStream flat = new ByteArrayOutputStream();
			load("nested-tbl-text.docx", mode).save(flat, Docx4J.FLAG_SAVE_FLAT_XML);
			assertSaved("flat, " + mode, expected, load(flat.toByteArray()));

			ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
			load("nested-tbl-text.docx", mode).save(encrypted, Docx4J.FLAG_SAVE_ENCRYPTED_AGILE, "pw");
			assertSaved("encrypted, " + mode, expected, (WordprocessingMLPackage) OpcPackage.load(new ByteArrayInputStream(encrypted.toByteArray()), "pw"));

			ByteArrayOutputStream old = new ByteArrayOutputStream();
			WordprocessingMLPackage pkg = load("nested-tbl-text.docx", mode);
			new SaveToZipFile(pkg).save(old);
			assertSaved("SaveToZipFile, " + mode, expected, load(old.toByteArray()));

			// opened as Flat OPC
			ByteArrayOutputStream source = new ByteArrayOutputStream();
			load("nested-tbl-text.docx", RepairMode.NONE).save(source, Docx4J.FLAG_SAVE_FLAT_XML);
			assertSaved("from flat, " + mode, expected, load(save(WordprocessingMLPackage.load(new ByteArrayInputStream(source.toByteArray()), new LoadOptions().repairMode(mode)))));
		}
	}

	private static void assertSaved(String at, String expected, WordprocessingMLPackage saved) throws Exception {
		assertEquals(at, expected, text(saved));
		assertEquals(at, 0, wouldBeRepaired(saved));
	}

	/** A clone isn't a save: it is as the document is, and is repaired when it is saved itself; so too a document bound before the save. */
	@Test
	public void cloneAndBind() throws Exception {
		WordprocessingMLPackage pkg = load("tbl.docx", RepairMode.ALL);
		WordprocessingMLPackage clone = (WordprocessingMLPackage) pkg.clone();
		assertTrue(clone.isRepairModeChosen());
		assertEquals(1, wouldBeRepaired(clone));
		assertEquals(1, wouldBeRepaired(pkg));
		assertEquals(0, wouldBeRepaired(load(save(clone))));

		pkg = load("tbl.docx", RepairMode.ALL);
		Docx4J.bind(pkg, (org.w3c.dom.Document) null, Docx4J.FLAG_BIND_BIND_XML);
		assertEquals(1, wouldBeRepaired(pkg));
		assertEquals(0, wouldBeRepaired(load(save(pkg))));
	}

	/** Saving twice changes nothing more. */
	@Test
	public void twice() throws Exception {
		for (RepairMode mode : new RepairMode[] { RepairMode.WORD, RepairMode.ALL }) {
			WordprocessingMLPackage pkg = load("nested-row-text.docx", mode);
			assertArrayEquals(mode.name(), entry(save(pkg), "word/document.xml"), entry(save(pkg), "word/document.xml"));
		}
	}

	@Test
	public void inAHeaderAndWhereSigned() throws Exception {
		WordprocessingMLPackage source = load("tbl.docx", RepairMode.NONE);
		String xml = XmlUtils.marshaltoString(source.getMainDocumentPart().getContents(), true, false);
		String control = xml.substring(xml.indexOf("<w:sdt>"), xml.indexOf("</w:sdt>") + "</w:sdt>".length());
		HeaderPart header = new HeaderPart(new PartName("/word/header9.xml"));
		header.setJaxbElement((Hdr) XmlUtils.unmarshalString(xml.substring(xml.indexOf("<w:document"), xml.indexOf("<w:body>")).replace("<w:document", "<w:hdr") + control + "<w:p/></w:hdr>"));
		source.getMainDocumentPart().addTargetPart(header);
		org.docx4j.openpackaging.parts.DefaultXmlPart origin = new org.docx4j.openpackaging.parts.DefaultXmlPart(new PartName("/_xmlsignatures/origin.xml"));
		origin.setDocument(new ByteArrayInputStream("<a/>".getBytes("UTF-8")));
		origin.setRelationshipType(Namespaces.DIGITAL_SIGNATURE_ORIGIN);
		origin.setContentType(new org.docx4j.openpackaging.contenttype.ContentType("application/xml"));
		source.addTargetPart(origin);
		byte[] made = save(source);

		Logger log = (Logger) LoggerFactory.getLogger(LinkedPlaceRepair.class);
		ListAppender<ILoggingEvent> events = new ListAppender<ILoggingEvent>();
		events.start();
		log.addAppender(events);
		try {
			WordprocessingMLPackage saved = load(save(WordprocessingMLPackage.load(new ByteArrayInputStream(made), new LoadOptions().repairMode(RepairMode.WORD))));
			HeaderPart after = (HeaderPart) saved.getParts().get(new PartName("/word/header9.xml"));
			assertEquals(0, wouldBeRepaired(after.getContents()));
			assertTrue(XmlUtils.marshaltoString(after.getContents(), true, false).contains(">NEWVALUE<"));
		} finally {
			log.detachAppender(events);
		}
		List<String> said = new ArrayList<String>();
		for (ILoggingEvent e : new ArrayList<ILoggingEvent>(events.list)) said.add(e.getFormattedMessage());
		assertEquals(said.toString(), 3, said.size()); // the control in the body, the one in the header, and the signature
		assertEquals(said.toString(), 1, Collections.frequency(said.stream().map(s -> s.startsWith("The package is signed")).collect(java.util.stream.Collectors.toList()), true));
		assertTrue(said.toString(), said.stream().anyMatch(s -> s.contains("OLD1")));
	}
}
