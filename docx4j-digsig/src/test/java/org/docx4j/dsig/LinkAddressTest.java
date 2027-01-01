/*
 *  Copyright 2027, Plutext Pty Ltd.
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
package org.docx4j.dsig;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.util.Collections;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.digitalsignature.SignatureStatus;
import org.docx4j.openpackaging.parts.digitalsignature.XmlSignaturePart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.relationships.ObjectFactory;
import org.docx4j.relationships.Relationship;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class LinkAddressTest {

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	/** An ampersand in a link's address, which used to stop docx4j signing the file. */
	@Test
	public void signsALinkWithAnAmpersand() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		Relationship link = new ObjectFactory().createRelationship();
		link.setType(Namespaces.HYPERLINK);
		link.setTarget("https://example.com/?a=1&b=2");
		link.setTargetMode("External");
		pkg.getMainDocumentPart().getRelationshipsPart().addRelationship(link);
		File in = tmp.newFile("in.docx"), out = tmp.newFile("out.docx");
		pkg.save(in);
		TestSupport.sign(in, out, TestSupport.newSigner("LinkAddressTest"));
		XmlSignaturePart signature = SignatureHelper.getSignaturesStatusTrusted(out).get(0);
		assertEquals(SignatureStatus.VALID, signature.getSignatureStatus(null));
		assertEquals(Collections.emptyList(), signature.getUnsignedRequiredParts());
	}
}
