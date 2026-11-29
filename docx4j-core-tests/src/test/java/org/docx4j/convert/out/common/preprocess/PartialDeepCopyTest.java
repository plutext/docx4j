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
package org.docx4j.convert.out.common.preprocess;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.openpackaging.Base;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.ObjectFactory;
import org.junit.Test;

/**
 * CR-089 round 4, class AB: the conversion's copy of a package copies each part's relationships once.  A corpus
 * document's every header and footer had a relationships part copied from the document's, so that a header named
 * itself and the others; the copy followed the cycle to a {@code StackOverflowError}, which lost the whole document.
 */
public class PartialDeepCopyTest {

	/** Each header's relationships a copy of the document's (as the corpus document's): the copy ends, each part
	 *  copied once, each relationships part as the source's. */
	@Test
	public void aHeaderWhoseRelationshipsNameItself() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		HeaderPart h1 = header(mdp, "/word/header1.xml");
		HeaderPart h2 = header(mdp, "/word/header2.xml");
		for (HeaderPart h : new HeaderPart[] { h1, h2 }) {
			relate(h, Namespaces.HEADER, "header1.xml");
			relate(h, Namespaces.HEADER, "header2.xml");
		}
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(save(pkg)));

		OpcPackage copy = PartialDeepCopy.process(loaded, null);

		assertNotSame(loaded, copy);
		for (String name : new String[] { "/word/header1.xml", "/word/header2.xml" }) {
			Part source = loaded.getParts().get(new PartName(name));
			Part copied = copy.getParts().get(new PartName(name));
			assertNotNull(name, copied);
			assertNotSame(name, source, copied);
			assertEquals(name, 2, relationships(source));
			assertEquals(name, 2, relationships(copied));
		}
	}

	/** A part reached from two parts (a header related from the document and from a footer) has its own
	 *  relationships copied once; until 17.3.8, once for each way it was reached. */
	@Test
	public void aPartReachedTwiceHasItsRelationshipsCopiedOnce() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		HeaderPart h1 = header(mdp, "/word/header1.xml");
		FooterPart f1 = new FooterPart(new PartName("/word/footer1.xml"));
		f1.setJaxbElement(new ObjectFactory().createFtr());
		mdp.addTargetPart(f1);
		relate(f1, Namespaces.HEADER, "header1.xml");
		relate(h1, Namespaces.HYPERLINK, "http://example.com/").setTargetMode("External");

		OpcPackage copy = PartialDeepCopy.process(pkg, null);

		assertEquals(1, relationships(copy.getParts().get(new PartName("/word/header1.xml"))));
		assertEquals(1, relationships(copy.getParts().get(new PartName("/word/footer1.xml"))));
		assertEquals(relationships(mdp), relationships(copy.getParts().get(new PartName("/word/document.xml"))));
	}

	private static HeaderPart header(MainDocumentPart mdp, String name) throws Exception {
		HeaderPart h = new HeaderPart(new PartName(name));
		h.setJaxbElement(new ObjectFactory().createHdr());
		mdp.addTargetPart(h);
		return h;
	}

	private static Relationship relate(Base source, String type, String target) {
		Relationship rel = new org.docx4j.relationships.ObjectFactory().createRelationship();
		rel.setType(type);
		rel.setTarget(target);
		source.getRelationshipsPart().addRelationship(rel);
		return rel;
	}

	private static int relationships(Part part) {
		return part.getRelationshipsPart(false) == null ? 0
				: part.getRelationshipsPart(false).getRelationships().getRelationship().size();
	}

	private static byte[] save(WordprocessingMLPackage p) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		p.save(out);
		return out.toByteArray();
	}
}
