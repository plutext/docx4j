/*
   Licensed to Plutext Pty Ltd under one or more contributor license agreements.  
   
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
package org.docx4j.convert.out.common;

import java.io.OutputStream;

import org.docx4j.convert.out.AbstractConversionSettings;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Superclass for the export of WordprocessingMLPackage(s)
 * 
 * @param <CS>
 */
public abstract class AbstractWmlExporter<CS extends AbstractConversionSettings, CC extends AbstractWmlConversionContext> extends AbstractExporter<CS, CC, WordprocessingMLPackage> {
	private static Logger log = LoggerFactory.getLogger(AbstractWmlExporter.class);

	protected AbstractExporterDelegate<CS, CC> exporterDelegate = null;

	protected AbstractWmlExporter(AbstractExporterDelegate<CS, CC> exporterDelegate) {
		this.exporterDelegate = exporterDelegate;
	}

	@Override
	protected WordprocessingMLPackage preprocess(CS conversionSettings) throws Docx4JException {
	WordprocessingMLPackage wmlPackage = null;
		try {
			wmlPackage = (WordprocessingMLPackage)conversionSettings.getOpcPackage();
		}
		catch (ClassCastException cce) {
			throw new Docx4JException("Invalid document package in the settings, it isn't a WordprocessingMLPackage");
		}
		if (wmlPackage == null) {
			throw new Docx4JException("Missing WordprocessingMLPackage in the conversion settings");
		}
		else if (wmlPackage.getMainDocumentPart() == null) {
			throw new Docx4JException("MainDocumentPart missing");
		}
		else if (wmlPackage.getMainDocumentPart().getContents() == null
				|| wmlPackage.getMainDocumentPart().getContents().getBody() == null) {
			throw new Docx4JException("MainDocumentPart empty");
		}
		WordprocessingMLPackage ret = Preprocess.process(wmlPackage, preprocessFeatures(conversionSettings));
		addParagraphToEmptyBody(ret, ret != wmlPackage);
		return ret;
	}

	/**
	 * A body holding no block (a w:sectPr alone, or nothing) is drawn as Word draws it: one page of the section's size
	 * and margins, its headers and footers drawn, as with one empty paragraph, which Word's save adds (CR-089 phase 9,
	 * AM; Word round cr089-p9, the CR's U16).  docx4j refused such a body before 17.3.8 ("MainDocumentPart empty",
	 * since FOP refuses an fo:flow with no block).  The paragraph goes into the working copy; with the deep copy off
	 * (PP_COMMON_DEEP_COPY), into the caller's package, as the other steps' changes do, logged at INFO.
	 *
	 * @param copy true where the package is the exporter's working copy, not the caller's own
	 */
	static void addParagraphToEmptyBody(WordprocessingMLPackage wmlPackage, boolean copy) throws Docx4JException {
		if (wmlPackage == null || wmlPackage.getMainDocumentPart() == null
				|| wmlPackage.getMainDocumentPart().getContents() == null
				|| wmlPackage.getMainDocumentPart().getContents().getBody() == null) {
			return;
		}
		org.docx4j.wml.Body body = wmlPackage.getMainDocumentPart().getContents().getBody();
		if (!body.getContent().isEmpty()) return;
		org.docx4j.wml.P p = new org.docx4j.wml.P();
		p.setParent(body);
		body.getContent().add(p);
		if (copy) {
			if (log.isDebugEnabled()) log.debug("The body holds no block: one empty paragraph added to the working copy, as Word adds it");
		} else {
			log.info("The body holds no block: one empty paragraph added, in the caller's own package (PP_COMMON_DEEP_COPY is off), as Word adds it");
		}
	}

	/**
	 * The preprocessing features this exporter applies: the settings' own, unless an
	 * exporter has no use for one (the FO visitor and the table-style fix, CR-030 phase 3).
	 * @since 17.3.1
	 */
	protected java.util.Set<String> preprocessFeatures(CS conversionSettings) {
		return conversionSettings.getFeatures();
	}

	@Override
	protected ConversionSectionWrappers createWrappers(CS conversionSettings, WordprocessingMLPackage preprocessedPackage) throws Docx4JException {
	ConversionSectionWrappers ret = null;
		ret = CreateWrappers.process(preprocessedPackage, conversionSettings.getFeatures());
		return ret;
	}

	@Override
	protected void process(CS conversionSettings, CC conversionContext, OutputStream outputStream) throws Docx4JException {
		exporterDelegate.process(conversionSettings, conversionContext, outputStream);
	}
}
