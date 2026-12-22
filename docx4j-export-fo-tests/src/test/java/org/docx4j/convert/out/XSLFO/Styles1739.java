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
package org.docx4j.convert.out.XSLFO;

import java.io.InputStream;

import org.docx4j.model.PropertyResolver;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.ResourceUtils;

/**
 * A {@code createPackage()} package with docx4j 17.3.9's default styles part (Word 2010's defaults: 11pt, 10pt after,
 * line 276, no kerning and no ligatures), for a test whose numbers were measured against it, or whose runs assume a
 * document that asks for neither kerning nor ligatures.  Since 17.3.10 {@code createPackage()} gives Word 365's
 * (CR-103); these keep the test on its subject rather than on the defaults.
 */
final class Styles1739 {

	static final String STYLES = "org/docx4j/openpackaging/parts/WordprocessingML/docx4j-17.3.9/styles.xml";

	private Styles1739() {
	}

	static WordprocessingMLPackage createPackage() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		try (InputStream is = ResourceUtils.getResource(STYLES)) {
			pkg.getMainDocumentPart().getStyleDefinitionsPart().unmarshal(is);
		}
		PropertyResolver resolver = pkg.getMainDocumentPart().getPropertyResolver(false);
		if (resolver != null) resolver.refresh();
		return pkg;
	}
}
