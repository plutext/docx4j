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
package org.docx4j.openpackaging.parts.WordprocessingML;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.docx4j.TextUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.Ftr;
import org.docx4j.wml.Hdr;
import org.docx4j.wml.HdrFtrRef;
import org.docx4j.wml.P;
import org.junit.Test;

/**
 * CR-089 round 5, class AI: a footer part whose root is w:hdr (Word for Mac 2011 wrote a document's two footers so), and a
 * header part whose root is w:ftr.  Word reads each part by its relationship (round cr089-p7, i01 to i03): drawn as the
 * control's footer or header, and saved with the part's own root.  docx4j bound the root it found, and the first use of
 * the part's content threw a ClassCastException (the document's PDF lost, from MainDocumentPart.fontsInUse).
 */
public class HeaderFooterRootTest {

	@Test
	public void aFooterHoldingAHeaderIsReadAsAFooter() throws Exception {
		WordprocessingMLPackage p = load(swapRoot(withPart(false), "word/footer1.xml", "ftr", "hdr"));
		FooterPart part = (FooterPart) p.getParts().get(new PartName("/word/footer1.xml"));
		Object root = part.getJaxbElement();
		assertTrue(root.getClass().getName(), root instanceof Ftr);
		assertEquals("FOOTER TEXT", TextUtils.getText(part.getJaxbElement()).trim());
		Object first = part.getContent().get(0);
		assertEquals("the paragraph's parent", root, ((P) first).getParent());
		assertTrue("saved as a footer", entry(save(p), "word/footer1.xml").contains("<w:ftr "));
		assertTrue("fontsInUse walks it", p.getMainDocumentPart().fontsInUse() != null);
	}

	@Test
	public void aHeaderHoldingAFooterIsReadAsAHeader() throws Exception {
		WordprocessingMLPackage p = load(swapRoot(withPart(true), "word/header1.xml", "hdr", "ftr"));
		HeaderPart part = (HeaderPart) p.getParts().get(new PartName("/word/header1.xml"));
		assertTrue(part.getJaxbElement().getClass().getName(), ((Object) part.getJaxbElement()) instanceof Hdr);
		assertEquals("HEADER TEXT", TextUtils.getText(part.getJaxbElement()).trim());
		assertTrue("saved as a header", entry(save(p), "word/header1.xml").contains("<w:hdr "));
	}

	@Test
	public void eachPartsOwnRootAsBefore() throws Exception {
		WordprocessingMLPackage p = load(withPart(false));
		FooterPart part = (FooterPart) p.getParts().get(new PartName("/word/footer1.xml"));
		assertEquals("FOOTER TEXT", TextUtils.getText(part.getJaxbElement()).trim());
	}

	/** a package with one footer (or header) part, its relationship and the section's reference */
	private static byte[] withPart(boolean header) throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		p.getMainDocumentPart().addParagraphOfText("BODY TEXT");
		Relationship rel;
		org.docx4j.wml.SectPr sectPr = p.getMainDocumentPart().getJaxbElement().getBody().getSectPr();
		if (header) {
			HeaderPart hp = new HeaderPart(new PartName("/word/header1.xml"));
			Hdr hdr = Context.getWmlObjectFactory().createHdr();
			hdr.getContent().add(p.getMainDocumentPart().createParagraphOfText("HEADER TEXT"));
			hp.setJaxbElement(hdr);
			rel = p.getMainDocumentPart().addTargetPart(hp);
			org.docx4j.wml.HeaderReference ref = Context.getWmlObjectFactory().createHeaderReference();
			ref.setId(rel.getId());
			ref.setType(HdrFtrRef.DEFAULT);
			sectPr.getEGHdrFtrReferences().add(ref);
		} else {
			FooterPart fp = new FooterPart(new PartName("/word/footer1.xml"));
			Ftr ftr = Context.getWmlObjectFactory().createFtr();
			ftr.getContent().add(p.getMainDocumentPart().createParagraphOfText("FOOTER TEXT"));
			fp.setJaxbElement(ftr);
			rel = p.getMainDocumentPart().addTargetPart(fp);
			org.docx4j.wml.FooterReference ref = Context.getWmlObjectFactory().createFooterReference();
			ref.setId(rel.getId());
			ref.setType(HdrFtrRef.DEFAULT);
			sectPr.getEGHdrFtrReferences().add(ref);
		}
		return save(p);
	}

	private static WordprocessingMLPackage load(byte[] docx) throws Exception {
		return WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
	}

	private static byte[] save(WordprocessingMLPackage p) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		p.save(out);
		return out.toByteArray();
	}

	private static String entry(byte[] docx, String name) throws Exception {
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(docx))) {
			for (ZipEntry e; (e = in.getNextEntry()) != null;) {
				if (e.getName().equals(name)) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
			}
		}
		throw new AssertionError("no " + name);
	}

	/** the entry's root element renamed, from w:from to w:to, its content unchanged */
	private static byte[] swapRoot(byte[] docx, String name, String from, String to) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(docx)); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (ZipEntry e; (e = in.getNextEntry()) != null;) {
				zip.putNextEntry(new ZipEntry(e.getName()));
				if (e.getName().equals(name)) {
					String xml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
					assertTrue(xml, xml.contains("<w:" + from + " ") && xml.contains("</w:" + from + ">"));
					zip.write(xml.replace("<w:" + from + " ", "<w:" + to + " ").replace("</w:" + from + ">", "</w:" + to + ">")
							.getBytes(StandardCharsets.UTF_8));
				} else {
					in.transferTo(zip);
				}
				zip.closeEntry();
			}
		}
		return out.toByteArray();
	}
}
