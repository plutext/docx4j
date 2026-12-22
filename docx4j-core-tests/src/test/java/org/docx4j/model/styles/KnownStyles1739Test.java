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
package org.docx4j.model.styles;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.math.BigInteger;

import org.docx4j.Docx4jProperties;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.wml.Style;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * CR-103 D6: docx4j 17.3.9's styles, kept in the folder docx4j-17.3.9/ and chosen with the two docx4j.properties keys,
 * give 17.3.9's behaviour: its default styles, its known styles, and no list definitions, since that folder has no
 * KnownNumbering.xml.  A class of its own: KnownStyles.xml is read once a JVM, and core-tests forks one a class.
 */
public class KnownStyles1739Test {

	static final String FOLDER = "org/docx4j/openpackaging/parts/WordprocessingML/docx4j-17.3.9/";

	@BeforeClass
	public static void the1739Styles() {
		Docx4jProperties.setProperty("docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart.DefaultStyles",
				FOLDER + "styles.xml");
		Docx4jProperties.setProperty("docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart.KnownStyles",
				FOLDER + "KnownStyles.xml");
	}

	@Test
	public void theOldLookAndNoLists() throws Exception {
		assertEquals(164, StyleDefinitionsPart.getKnownStyles().size());
		assertNull(StyleDefinitionsPart.getKnownNumbering());

		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart main = pkg.getMainDocumentPart();
		assertEquals(22, main.getStyleDefinitionsPart().getJaxbElement().getStyle().size());
		Style h1 = main.getStyleDefinitionsPart().getStyleById("Heading1");
		assertEquals(BigInteger.valueOf(28), h1.getRPr().getSz().getVal()); // 14pt bold
		assertEquals(BigInteger.valueOf(22), main.getStyleDefinitionsPart().getJaxbElement().getDocDefaults().getRPrDefault().getRPr().getSz().getVal());

		main.addStyledParagraphOfText("ListBullet", "a bullet");
		main.addStyledParagraphOfText("Heading5", "a heading");
		// as in 17.3.9: the numIds of the full save KnownStyles.xml was cut from, and no numbering part added
		assertEquals(BigInteger.valueOf(4), main.getStyleDefinitionsPart().getStyleById("ListBullet").getPPr().getNumPr().getNumId().getVal());
		assertEquals(BigInteger.valueOf(3), main.getStyleDefinitionsPart().getStyleById("Heading5").getPPr().getNumPr().getNumId().getVal());
		assertNull(main.getNumberingDefinitionsPart());
	}
}
