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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.List;

import org.docx4j.openpackaging.contenttype.ContentType;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.utils.BoundedRun;
import org.junit.Test;

/**
 * RelationshipsPart.removePart removes the part and what it relates to, but not a part the package still reaches
 * from its root through another relationship; it handles a cycle, and a chain of any length.
 */
public class RemovePartTest {

	private static BinaryPart part(String name) throws Exception {
		BinaryPart p = new BinaryPart(new PartName("/word/x/" + name + ".bin"));
		p.setContentType(new ContentType("application/x-docx4j-test"));
		p.setRelationshipType("http://example.org/docx4j-test/part");
		p.setBinaryData(name.getBytes("UTF-8"));
		return p;
	}

	private static boolean holds(WordprocessingMLPackage pkg, Part p) {
		return pkg.getParts().get(p.getPartName()) == p;
	}

	private static WordprocessingMLPackage saveAndLoad(WordprocessingMLPackage pkg) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		pkg.save(out);
		return WordprocessingMLPackage.load(new ByteArrayInputStream(out.toByteArray()));
	}

	/** main -> a -> shared, main -> shared: removing a leaves shared, which main still uses. */
	@Test
	public void aTargetStillUsedElsewhereStays() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		BinaryPart a = part("a"), shared = part("shared");
		main.addTargetPart(a);
		a.addTargetPart(shared);
		main.addTargetPart(shared);

		List<PartName> removed = main.getRelationshipsPart().removePart(a.getPartName());

		assertEquals(Arrays.asList(a.getPartName()), removed);
		assertTrue(holds(pkg, shared));
		assertNull(pkg.getParts().get(a.getPartName()));
		assertNotNull(saveAndLoad(pkg).getParts().get(shared.getPartName()));
	}

	/** main -> a, main -> b, a -> b, b -> a: removing main's relationship to a leaves a, which b still uses. */
	@Test
	public void twoPartsRelatedToEachOtherStay() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		BinaryPart a = part("a"), b = part("b");
		main.addTargetPart(a);
		main.addTargetPart(b);
		a.addTargetPart(b);
		b.addTargetPart(a);

		List<PartName> removed = main.getRelationshipsPart().removePart(a.getPartName());

		assertTrue(removed.toString(), removed.isEmpty());
		assertNull("main's relationship to a is gone", main.getRelationshipsPart().getRel(a.getPartName()));
		assertTrue(holds(pkg, a));
		assertTrue(holds(pkg, b));
		WordprocessingMLPackage again = saveAndLoad(pkg);
		assertNotNull(again.getParts().get(a.getPartName()));
		assertNotNull(again.getParts().get(b.getPartName()));
	}

	/** main -> a -> b -> a: a cycle nothing else reaches goes, b before a. */
	@Test
	public void aCycleCutOffGoes() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		BinaryPart a = part("a"), b = part("b");
		main.addTargetPart(a);
		a.addTargetPart(b);
		b.addTargetPart(a);

		List<PartName> removed = BoundedRun.completes("removePart",
				() -> main.getRelationshipsPart().removePart(a.getPartName()), BoundedRun.DEFAULT_TIMEOUT_MS);

		assertEquals(Arrays.asList(b.getPartName(), a.getPartName()), removed);
		assertNull(pkg.getParts().get(a.getPartName()));
		assertNull(pkg.getParts().get(b.getPartName()));
		saveAndLoad(pkg);
	}

	/** A chain of 20,000 parts, each related to the next: removing its head removes it all. */
	@Test
	public void aLongChainGoes() throws Exception {
		final int n = 20_000;
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		BinaryPart head = part("p0");
		main.addTargetPart(head);
		BinaryPart last = head;
		for (int i = 1; i < n; i++) {
			BinaryPart next = part("p" + i);
			last.addTargetPart(next);
			last = next;
		}
		assertTrue(holds(pkg, last));

		List<PartName> removed = BoundedRun.completes("removePart",
				() -> main.getRelationshipsPart().removePart(head.getPartName()), BoundedRun.DEFAULT_TIMEOUT_MS);

		assertEquals(n, removed.size());
		assertEquals(last.getPartName(), removed.get(0));
		assertNull(pkg.getParts().get(last.getPartName()));
	}
}
