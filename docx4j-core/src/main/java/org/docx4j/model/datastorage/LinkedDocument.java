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

import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.SdtPr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.xml.bind.JAXBElement;

/**
 * Word 2013's rich-text mapping: a control with no value's type, linked by {@code w15:dataBinding} to a node which holds a whole
 * document (Flat OPC XML, escaped). Word shows that document's content. docx4j doesn't convert it: binding leaves the control, and
 * writing back to the data leaves the document there, each with a WARN. Until 17.3.10 binding wrote the document's markup in
 * the control as text, and writing back put the control's text in place of the document, where it had an {@code od:xpath} tag.
 *
 * <p>Not a control tagged {@code od:progid=Word.Document}, which docx4j does convert, both ways. The same value linked by
 * {@code w:dataBinding} is plain text to Word too, which shows the markup.
 *
 * <p>For docx4j's own use.
 *
 * @since 17.3.10
 */
public final class LinkedDocument {

	private static final Logger log = LoggerFactory.getLogger(LinkedDocument.class);

	private static final String FLAT_OPC = "http://schemas.microsoft.com/office/2006/xmlPackage";

	private LinkedDocument() {}

	/** Whether a control may be linked to a document: by {@code w15:dataBinding}, with no value's type. */
	public static boolean mayBe(SdtPr pr) {
		if (pr == null || pr.getDataBinding() == null) return false;
		boolean w15 = false;
		for (Object o : pr.getRPrOrAliasOrLock()) {
			if (!(o instanceof JAXBElement)) {
				if (o instanceof org.docx4j.w14.CTSdtCheckbox) return false;
				continue;
			}
			JAXBElement<?> e = (JAXBElement<?>) o;
			switch (e.getName().getLocalPart()) {
			case "dataBinding":
				w15 |= !"http://schemas.openxmlformats.org/wordprocessingml/2006/main".equals(e.getName().getNamespaceURI());
				break;
			case "text": case "date": case "dropDownList": case "comboBox": case "checkbox": case "picture": case "repeatingSection": case "repeatingSectionItem":
				return false;
			default:
			}
		}
		return w15;
	}

	/** Whether a value is a document. */
	public static boolean is(String value) {
		return value != null && value.contains(FLAT_OPC);
	}

	/** Whether the control is linked to a node which holds a document, and docx4j doesn't convert it. */
	static boolean isLeft(SdtPr pr, OpcPackage pkg) {
		if (!mayBe(pr) || !(pkg instanceof WordprocessingMLPackage)) return false;
		if (pr.getTag() != null && LinkedPlace.isRichByTag(pr.getTag().getVal())) return false;
		return is(BindingHandler.xpathGetString((WordprocessingMLPackage) pkg, pkg.getCustomXmlDataStorageParts(), pr.getDataBinding()));
	}

	/** Says that binding, or writing back, left such a control's content, or the data, as it was. */
	static void warn(SdtPr pr, String left) {
		log.warn("Content control linked to " + pr.getDataBinding().getXpath() + " holds a whole document (Word's rich-text mapping), which docx4j doesn't convert: "
				+ left + " left as it is. For OpenDoPE, tag it od:progid=Word.Document.");
	}
}
