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
package org.docx4j.model.text;

import static org.junit.Assert.assertNotNull;

import org.docx4j.openpackaging.contenttype.ContentType;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.docx4j.utils.BoundedRun;
import org.junit.Test;

/**
 * An inspection of a package of many parts, each with relationships of its own: each relationship part is found by
 * name in a map, not by a scan of every part.
 */
public class InspectManyPartsTest {

	private static BinaryPart part(String name) throws Exception {
		BinaryPart p = new BinaryPart(new PartName("/word/x/" + name + ".bin"));
		p.setContentType(new ContentType("application/x-docx4j-test"));
		p.setRelationshipType("http://example.org/docx4j-test/part");
		p.setBinaryData(name.getBytes("UTF-8"));
		return p;
	}

	@Test
	public void sixThousandPartsWithRelationships() throws Exception {
		final int n = 6_000;
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().addParagraphOfText("text");
		BinaryPart shared = part("shared");
		for (int i = 0; i < n; i++) {
			BinaryPart p = part("p" + i);
			pkg.getMainDocumentPart().addTargetPart(p);
			p.addTargetPart(shared);
		}
		Inspection inspection = BoundedRun.completes("Inspect.of", () -> Inspect.of(pkg), 20_000);
		assertNotNull(inspection.findings());
	}
}
