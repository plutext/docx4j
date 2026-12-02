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
package org.docx4j.openpackaging.parts.relationships;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.relationships.AlteredParts.Alteration;
import org.docx4j.openpackaging.parts.relationships.AlteredParts.Alterations;
import org.docx4j.relationships.Relationship;
import org.docx4j.utils.BoundedRun;
import org.junit.Test;

/**
 * AlteredParts on packages whose relationships form a cycle (the main part related to a header, the header related
 * back to the main part): the walk ends, each part compared once, and what differs is found.
 */
public class AlteredPartsCycleTest {

	/** The header's name, as HeaderPart gives it (set by pkg) */
	private static String HEADER;

	/** A package, saved and loaded again: the main part, a header, and (if cycle) the header related to the main part. */
	private static WordprocessingMLPackage pkg(String text, boolean header, boolean cycle) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().addParagraphOfText(text);
		if (header) {
			HeaderPart hp = new HeaderPart();
			HEADER = hp.getPartName().getName();
			hp.setJaxbElement(org.docx4j.jaxb.Context.getWmlObjectFactory().createHdr());
			Relationship toHeader = pkg.getMainDocumentPart().addTargetPart(hp);
			assertTrue(toHeader != null);
			if (cycle) {
				RelationshipsPart rp = hp.getRelationshipsPart(true);
				Relationship back = new org.docx4j.relationships.ObjectFactory().createRelationship();
				back.setId("rIdBack");
				back.setType(Namespaces.DOCUMENT);
				back.setTarget("document.xml");
				rp.getRelationships().getRelationship().add(back);
			}
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		pkg.save(out);
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(out.toByteArray()));
		if (cycle) {
			// the header's relationships name the main part, as loaded
			HeaderPart hp = (HeaderPart) loaded.getParts().get(new org.docx4j.openpackaging.parts.PartName(HEADER));
			assertTrue(hp.getRelationshipsPart().getPart(hp.getRelationshipsPart().getRelationshipByID("rIdBack"))
					== loaded.getMainDocumentPart());
		}
		return loaded;
	}

	private static List<String> names(List<Alteration> list) {
		List<String> names = new ArrayList<String>();
		for (Alteration a : list) names.add(a.getPart().getName());
		return names;
	}

	@Test
	public void aCycleOfPartsInBothPackagesEnds() throws Exception {
		WordprocessingMLPackage a = pkg("one", true, true);
		WordprocessingMLPackage b = pkg("two", true, true);
		Alterations alterations = BoundedRun.completes("AlteredParts.start",
				() -> AlteredParts.start(a, b), BoundedRun.DEFAULT_TIMEOUT_MS);
		assertEquals(0, alterations.getPartsAdded().size());
		assertEquals(0, alterations.getPartsDeleted().size());
		// the main part differs: found through each relationship to it (the package's, the header's)
		assertEquals(names(alterations.getPartsModified()).toString(), 2, java.util.Collections.frequency(
				names(alterations.getPartsModified()), "/word/document.xml"));
	}

	@Test
	public void aCycleOfPartsOnlyInOnePackageEnds() throws Exception {
		WordprocessingMLPackage a = pkg("one", true, true);
		WordprocessingMLPackage b = pkg("one", false, false);
		Alterations added = BoundedRun.completes("AlteredParts.start (added)",
				() -> AlteredParts.start(a, b), BoundedRun.DEFAULT_TIMEOUT_MS);
		assertTrue(names(added.getPartsAdded()).toString(), names(added.getPartsAdded()).contains(HEADER));
		Alterations deleted = BoundedRun.completes("AlteredParts.start (deleted)",
				() -> AlteredParts.start(b, a), BoundedRun.DEFAULT_TIMEOUT_MS);
		assertTrue(names(deleted.getPartsDeleted()).toString(), names(deleted.getPartsDeleted()).contains(HEADER));
	}
}
