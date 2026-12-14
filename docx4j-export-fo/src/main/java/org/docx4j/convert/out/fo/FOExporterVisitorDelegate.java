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
package org.docx4j.convert.out.fo;

import java.util.List;

import org.docx4j.TraversalUtil;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.common.AbstractVisitorExporterDelegate;
import org.docx4j.convert.out.common.ConversionSectionWrapper;
import org.docx4j.convert.out.common.XsltCommonFunctions;
import org.docx4j.model.fields.FormattingSwitchHelper;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.wml.CTFtnEdn;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

public class FOExporterVisitorDelegate extends AbstractVisitorExporterDelegate<FOSettings, FOConversionContext> {
	
	protected FOExporterVisitorDelegate() {
		super(FOExporterVisitorGenerator.GENERATOR_FACTORY);
	}

	private static String XSL_FO = "http://www.w3.org/1999/XSL/Format";

	@Override
	protected Element createDocumentRoot(FOConversionContext conversionContext, Document document) throws Docx4JException {
    	Element root = document.createElementNS(XSL_FO, "root");
    	/* A metafile picture is drawn as SVG in an fo:instream-foreign-object, and Batik
    	 * writes an embedded bitmap in it as <image xlink:href="data:...">.  Binding the
    	 * prefix here keeps the FO well-formed even where a serializer drops the SVG's own
    	 * declaration, which is what the XSLT pathway's does (see docx2fo.xslt).
    	 * @since 17.1.0, CR-011 */
    	root.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:xlink",
    			"http://www.w3.org/1999/xlink");
    	return root;
	}
	
	@Override
	protected void appendDocumentHeader(FOConversionContext conversionContext, 
			Document document, Element documentRoot) throws Docx4JException {
    	LayoutMasterSetBuilder.appendLayoutMasterSetFragment( conversionContext, documentRoot);  	
	}

	@Override
	protected Element createSectionRoot(FOConversionContext conversionContext, 
			Document document, 
			ConversionSectionWrapper sectionWrapper, Element currentParent) throws Docx4JException {
	Element pageSequence = document.createElementNS(XSL_FO, "page-sequence");
	String pageFormat = sectionWrapper.getPageNumberInformation().getPageFormat();
	
    	pageSequence.setAttribute("master-reference", sectionWrapper.getId());
    	pageSequence.setAttribute("id", "section_" + sectionWrapper.getId());
    	// mimic Word's behavior of not inserting blank pages (except around
    	// odd/even page section breaks); see getForcePageCount
    	pageSequence.setAttribute("force-page-count",
    			XsltFOFunctions.getForcePageCount(conversionContext));
    	pageFormat = FormattingSwitchHelper.getFoPageNumberFormat(pageFormat);
    	// the restart, or the parity an oddPage / evenPage section starts on (17.3.1)
    	String initial = XsltFOFunctions.initialPageNumber(conversionContext);
    	if (initial.length() > 0) {
        	pageSequence.setAttribute("initial-page-number", initial);
    	}
    	if (pageFormat != null) {
        	pageSequence.setAttribute("format", pageFormat);
    	}
    	
    	return pageSequence;
	}

	@Override
	protected void appendSectionHeader(FOConversionContext conversionContext, Document document,
			ConversionSectionWrapper sectionWrapper,
			Element currentParent) throws Docx4JException {
	    Element staticContent = null;
    	
    	// <!--  First Page Header -->
		// <fo:static-content flow-name="xsl-region-before-firstpage">
    	if (XsltCommonFunctions.hasFirstHeader(conversionContext)) {
    		appendPartContent(
				conversionContext, document,
				currentParent, 
    			"xsl-region-before-firstpage",
    			sectionWrapper.getHeaderFooterPolicy().getFirstHeader(),
    			sectionWrapper.getHeaderFooterPolicy().getFirstHeader().getJaxbElement().getContent());
    	}
    	
    	// <!--  First Page Footer -->
    	// <fo:static-content flow-name="xsl-region-after-firstpage">
    	if (XsltCommonFunctions.hasFirstFooter(conversionContext)) {
    		appendPartContent(
				conversionContext, document,
				currentParent, 
    			"xsl-region-after-firstpage",
    			sectionWrapper.getHeaderFooterPolicy().getFirstFooter(),
    			sectionWrapper.getHeaderFooterPolicy().getFirstFooter().getJaxbElement().getContent());
    	}
    	
		// <!--  Even Page Header -->
		// <fo:static-content flow-name="xsl-region-before-evenpage">
		if (XsltCommonFunctions.hasEvenHeader(conversionContext)) {
			appendPartContent(
				conversionContext, document,
				currentParent, 
				"xsl-region-before-evenpage",
				sectionWrapper.getHeaderFooterPolicy().getEvenHeader(),
				sectionWrapper.getHeaderFooterPolicy().getEvenHeader().getJaxbElement().getContent());
		}
		
		// <!--  Even Page Footer -->
		// <fo:static-content flow-name="xsl-region-after-evenpage">
		if (XsltCommonFunctions.hasEvenFooter(conversionContext)) {
			appendPartContent(
				conversionContext, document,
				currentParent, 
				"xsl-region-after-evenpage",
				sectionWrapper.getHeaderFooterPolicy().getEvenFooter(),
				sectionWrapper.getHeaderFooterPolicy().getEvenFooter().getJaxbElement().getContent());
		}
    	
    	
		// <!--  Default/Odd Page Header -->
		// <fo:static-content flow-name="xsl-region-before-firstpage">
		if (XsltCommonFunctions.hasDefaultHeader(conversionContext)) {
			appendPartContent(
				conversionContext, document,
				currentParent, 
				"xsl-region-before-default",
				sectionWrapper.getHeaderFooterPolicy().getDefaultHeader(),
				sectionWrapper.getHeaderFooterPolicy().getDefaultHeader().getJaxbElement().getContent());
		}
		
		// <!--  Default/Odd Page Footer -->
		// <fo:static-content flow-name="xsl-region-after-firstpage">
		if (XsltCommonFunctions.hasDefaultFooter(conversionContext)) {
			appendPartContent(
				conversionContext, document,
				currentParent,
				"xsl-region-after-default",
				sectionWrapper.getHeaderFooterPolicy().getDefaultFooter(),
				sectionWrapper.getHeaderFooterPolicy().getDefaultFooter().getJaxbElement().getContent());
		}

		// The static content of the merged parts whose headers and footers are their own,
		// under the region names LayoutMasterSetBuilder.addPartMasters gives their masters
		// (CR-031 phase 3).  @since 17.3.1
		if (XsltFOFunctions.pageMasterByContent(conversionContext)) {
			for (java.util.Map.Entry<Integer, org.docx4j.model.structure.HeaderFooterPolicy> part
					: sectionWrapper.getPartHeaderFooterPolicies().entrySet()) {
				String suffix = LayoutMasterSetBuilder.partRegionSuffix(part.getKey());
				org.docx4j.model.structure.HeaderFooterPolicy hf = part.getValue();
				appendHeaderFooter(conversionContext, document, currentParent, "xsl-region-before-firstpage" + suffix, hf.getFirstHeader());
				appendHeaderFooter(conversionContext, document, currentParent, "xsl-region-after-firstpage" + suffix, hf.getFirstFooter());
				appendHeaderFooter(conversionContext, document, currentParent, "xsl-region-before-evenpage" + suffix, hf.getEvenHeader());
				appendHeaderFooter(conversionContext, document, currentParent, "xsl-region-after-evenpage" + suffix, hf.getEvenFooter());
				appendHeaderFooter(conversionContext, document, currentParent, "xsl-region-before-default" + suffix, hf.getDefaultHeader());
				appendHeaderFooter(conversionContext, document, currentParent, "xsl-region-after-default" + suffix, hf.getDefaultFooter());
			}
		}

		// the section's page border, in the side regions its page masters have for it (CR-101).  @since 17.3.9
		XmlUtils.treeCopy(PageBorders.staticContent(conversionContext, sectionWrapper), currentParent);

		// <fo:static-content flow-name="xsl-footnote-separator">
		if (XsltCommonFunctions.hasFootnotesPart(conversionContext)) {
			Element separatorContent = document.createElementNS(XSL_FO, "static-content");
			separatorContent.setAttribute("flow-name", "xsl-footnote-separator");
			// Word's separator: a 2in rule in a line of the separator note's font
			XmlUtils.treeCopy(XsltFOFunctions.footnoteSeparator(conversionContext), separatorContent);
			currentParent.appendChild(separatorContent);
		}
	}

	@Override
	protected void appendSectionFooter(FOConversionContext conversionContext, Document document,
			ConversionSectionWrapper sectionWrapper,
			Element currentParent) throws Docx4JException {

		// The endnotes at the end of the section's flow: only where there are endnotes, and
		// only in the last section unless w:endnotePr/w:pos says sectEnd, as Word places them
		// (XsltFOFunctions.endnotesHere; the XSLT asks the same).  @since 17.3.1
		if (!XsltFOFunctions.endnotesHere(conversionContext)) {
			return;
		}

		// the fo:flow is the page-sequence's last child (appended after the
		// static-contents)
		Node flow = currentParent.getLastChild();
		if (!(flow instanceof Element)
				|| !"flow".equals(((Element)flow).getLocalName())) {
			return;
		}

		// the heading is built in XsltFOFunctions, so the XSLT pathway writes the same one
		XmlUtils.treeCopy(XsltFOFunctions.endnotesHeading(conversionContext), flow);

		List<CTFtnEdn> endnotes = conversionContext.getWmlPackage().getMainDocumentPart()
				.getEndNotesPart().getJaxbElement().getEndnote();
		for (int i=0; i<endnotes.size(); i++) {
			CTFtnEdn endnote = endnotes.get(i);
			if (endnote.getId()!=null && endnote.getId().signum()==0) {
				continue; // the separator; as in the XSLT, only w:id='0' is skipped
			}
			if (endnote.getType()==org.docx4j.wml.STFtnEdn.SEPARATOR
					|| endnote.getType()==org.docx4j.wml.STFtnEdn.CONTINUATION_SEPARATOR) {
				continue; // Word writes its separators as w:id="-1" and "0"
			}
			FOExporterVisitorGenerator generator = (FOExporterVisitorGenerator)
					generatorFactory.createInstance(conversionContext, document, flow);
			// the number w:endnoteRef renders; cf the XSLT's count(preceding-sibling)-1
			generator.endnoteNumber = i - 1;
			// numbered paragraphs in endnotes count in the endnotes part's own story (CR-014 P7)
			conversionContext.enterStory(conversionContext.getNumberingStates().forPart(
					conversionContext.getWmlPackage().getMainDocumentPart().getEndNotesPart()));
			// the endnotes part current while it is converted: its relationships are its pictures' and links' (17.3.7)
			conversionContext.enterPart(conversionContext.getWmlPackage().getMainDocumentPart().getEndNotesPart());
			conversionContext.enterNote(); // a reference to a note in this one's body is written as nothing
			try {
				new TraversalUtil(endnote.getContent(), generator);
			} finally {
				conversionContext.exitNote();
				conversionContext.exitPart();
				conversionContext.exitStory();
			}
		}
	}

	/** A header or footer part as the fo:static-content of this region, where there is one.
	 *  @since 17.3.1 */
	private void appendHeaderFooter(FOConversionContext conversionContext, Document document,
			Element currentParent, String name, org.docx4j.openpackaging.parts.JaxbXmlPart<?> part)
			throws Docx4JException {
		if (part == null) return;
		List<Object> content = part instanceof org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart
				? ((org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart) part).getJaxbElement().getContent()
				: ((org.docx4j.openpackaging.parts.WordprocessingML.FooterPart) part).getJaxbElement().getContent();
		appendPartContent(conversionContext, document, currentParent, name, part, content);
	}

	protected void appendPartContent(FOConversionContext conversionContext, 
									  Document document, 
									  Element currentParent,
									  String name, Part part, List<Object> content) throws Docx4JException {
    Element	flow = document.createElementNS(XSL_FO, "static-content");    	
    	currentParent.appendChild(flow); 
    	flow.setAttribute("flow-name", name);
    	appendPartContent(conversionContext, document, part, content, flow);
	}	

	@Override
	protected Element createSectionBody(FOConversionContext conversionContext, Document document, 
			ConversionSectionWrapper sectionWrapper,
			Element currentParent) throws Docx4JException {
    Element ret = document.createElementNS(XSL_FO, "flow");
    	ret.setAttribute("flow-name", "xsl-region-body");
    	String markAfter = XsltFOFunctions.sectionMarkSpaceAfter(sectionWrapper);
    	if (markAfter.length() > 0) ret.setAttribute(WordLayoutFixups.HINT_MARK_AFTER, markAfter);
    	return ret;
	}
}
