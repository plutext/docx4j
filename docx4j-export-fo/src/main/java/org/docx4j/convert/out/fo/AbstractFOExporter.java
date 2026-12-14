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

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.commons.io.FileUtils;
import org.docx4j.convert.out.FORenderer;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.FORenderer.SectionPageInformation;
import org.docx4j.convert.out.common.AbstractConversionContext;
import org.docx4j.convert.out.common.AbstractExporterDelegate;
import org.docx4j.convert.out.common.AbstractWmlExporter;
import org.docx4j.convert.out.common.ConversionSectionWrapper;
import org.docx4j.convert.out.common.ConversionSectionWrappers;
import org.docx4j.model.fields.FormattingSwitchHelper;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.FoNumberFormatUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public abstract class AbstractFOExporter extends AbstractWmlExporter<FOSettings, FOConversionContext>{

	private static Logger log = LoggerFactory.getLogger(AbstractFOExporter.class);
	
	protected AbstractFOExporter(AbstractExporterDelegate<FOSettings, FOConversionContext> exporterDelegate) {
		super(exporterDelegate);
	}

	/**
	 * The export, with the document's font mapper bound to this thread from writing the FO to
	 * rendering it, so that a step holding only a font-family finds a font the document embeds
	 * ({@link ConversionFonts}).  A preprocessed copy shares the original's mapper, so the
	 * original's is the conversion's.  @since 17.3.9
	 */
	@Override
	public void export(FOSettings conversionSettings, OutputStream outputStream) throws Docx4JException {
		final org.docx4j.openpackaging.packages.OpcPackage pkg = conversionSettings.getOpcPackage();
		try (ConversionFonts.Binding fonts = ConversionFonts.bind(pkg instanceof WordprocessingMLPackage
				? ((WordprocessingMLPackage) pkg)::getFontMapper : null)) {
			super.export(conversionSettings, outputStream);
		}
	}

	protected static final int DEFAULT_START_SIZE = 10240;
	
	protected static class FoSectionPageInformation implements FORenderer.SectionPageInformation {
		
		protected String documentPageCountID = null;
		protected String documentPageCountFoFormat = null;
		protected String sectionPageCountID = null;
		protected String sectionPageCountFoFormat = null;

		
		public FoSectionPageInformation(String documentPageCountID,
				String documentPageCountFoFormat, String sectionPageCountID,
				String sectionPageCountFoFormat) {
			super();
			this.documentPageCountID = documentPageCountID;
			this.documentPageCountFoFormat = documentPageCountFoFormat;
			this.sectionPageCountID = sectionPageCountID;
			this.sectionPageCountFoFormat = sectionPageCountFoFormat;
		}

		@Override
		public String getDocumentPageCountID() {
			return documentPageCountID;
		}

		@Override
		public String getDocumentPageCountFoFormat() {
			return documentPageCountFoFormat;
		}

		@Override
		public String getSectionPageCountID() {
			return sectionPageCountID;
		}

		@Override
		public String getSectionPageCountFoFormat() {
			return sectionPageCountFoFormat;
		}
	}

	/**
	 * The section wrappers, with a merged continuous section whose right margin differs given page masters of its own
	 * where comment balloons are drawn: Word scales each page for its markup pane by the right margin of the section
	 * owning its first line (docx4j CR-100 &#xa7;3.5, gold-n7's sect-continuous-narrow and -wide, on Windows and the Mac),
	 * and the scale is the page master's.  And one whose page border differs, where the renderer picks a page's
	 * masters by the section owning its first line, whose border Word draws on the page (CR-101 &#xa7;1,
	 * {@link PageBorders}).  @since 17.3.9
	 */
	@Override
	protected ConversionSectionWrappers createWrappers(FOSettings conversionSettings,
			WordprocessingMLPackage preprocessedPackage) throws Docx4JException {
		return org.docx4j.convert.out.common.CreateWrappers.process(preprocessedPackage, conversionSettings.getFeatures(),
				org.docx4j.convert.out.fo.comments.CommentMarkup.scalesPages(conversionSettings, preprocessedPackage),
				PageBorders.enabled() && XsltFOFunctions.pageMasterByContent(null));
	}

	/**
	 * The settings' features, with what the tracked changes' step is to do where they are drawn by author or their
	 * change bars are (CR-100 phase 7: {@code docx4j.convert.out.fo.revisions.colour} and {@code .changeBars}).  A
	 * copy where anything is added: the caller's settings are left alone.  @since 17.3.9
	 */
	@Override
	protected java.util.Set<String> preprocessFeatures(FOSettings conversionSettings) {
		return org.docx4j.convert.out.fo.comments.ChangeBars.features(conversionSettings,
				super.preprocessFeatures(conversionSettings));
	}

	@Override
	protected FOConversionContext createContext(
			FOSettings conversionSettings, 
			WordprocessingMLPackage preprocessedPackage,
			ConversionSectionWrappers sectionWrappers) throws CyclicStylesException {
		return new FOConversionContext(conversionSettings, preprocessedPackage, sectionWrappers);
	}

	@Override
	protected OutputStream createIntermediateOutputStream(OutputStream outputStream) throws Docx4JException {
		return new ByteArrayOutputStream(DEFAULT_START_SIZE);
	}

	@Override
	protected void postprocess(FOSettings conversionSettings,
			AbstractConversionContext conversionContext,
			OutputStream intermediateOutputStream, OutputStream outputStream)
			throws Docx4JException {
		
			//intermediateOutputStream is a ByteArrayOutputStream, as we have created it above
		
		String	foDocument = null;
		File dumpFoFile = conversionSettings.getFoDumpFile();
		FOConversionContext foConversionContext = (FOConversionContext)conversionContext;

		try {
			foDocument = ((ByteArrayOutputStream)intermediateOutputStream).toString("UTF-8");
			
			// DEBuGGING for https://issues.apache.org/jira/browse/XALANJ-2419 (astral character serialization issue)
			if (log.isDebugEnabled()) {
				
				for (int i = 0; i < foDocument.length(); i=foDocument.offsetByCodePoints(i, 1)){
	
		    	    char c1 = foDocument.charAt(i);
	//	    		int cp = text.codePointAt(i);
		    	    
		    	    if (Character.isHighSurrogate(c1)) {
		    	    	// Process this and the next
						log.debug("added as code point OK");
						
	//				   	char c2 = foDocument.charAt(i+1);
	//				   	
	//				   	System.out.println(
	//				   			String.format("%04x", (int) c1));
	//				   	System.out.println(
	//				   			String.format("%04x", (int) c2));					
						
		    	    } else if (c1=='#') {
		    	    	log.debug("Unintended " + foDocument.substring(i-1, i+7) + "?"); 
		    	    }
				}
			}
			
			
		} catch (UnsupportedEncodingException e) {
			//if UTF-8 is unsupported, then anything will do... (java without utf-8??)
			log.error("No UTF-8!? " + e.getMessage());
			foDocument = ((ByteArrayOutputStream)intermediateOutputStream).toString();
		}
		foDocument = xmlCharactersOnly(foDocument);
		// comment balloons' anchors (CR-100 phase 2b), before anything parses the FO: their prefix bound, and an end
		// or reference marker after its paragraph's closing white space moved before it; the FO is returned as it is
		// where no marker was written
		foDocument = org.docx4j.convert.out.fo.comments.CommentMarkers.finish(foDocument, foConversionContext);
		// tracked changes' markers, on a renderer that reports the lines of marked inlines (fork fop/CR-088): out of
		// the FO for good, each change said by docx4j:change on its inlines instead (CR-100 phase 7)
		if (org.docx4j.convert.out.fo.comments.ChangeBars.reportsChangeLines()) {
			foDocument = org.docx4j.convert.out.fo.comments.ChangeBars.markersToAttributes(foDocument);
		}
		// Word's underline and strike rules, from the font (fork fop/CR-088), where the renderer draws them
		foDocument = DecorationRules.apply(foDocument);
		// the device's dots a tab leader steps on (fork fop/CR-089), or none under the Mac target
		foDocument = LeaderGrid.apply(foDocument, foConversionContext == null ? null
				: foConversionContext.getConversionSettings() instanceof org.docx4j.convert.out.FOSettings
						? (org.docx4j.convert.out.FOSettings) foConversionContext.getConversionSettings() : null);
				// Word's page-level spacing rules (hard page breaks, section starts, cell edges);
		// see WordLayoutFixups.  @since 17.0.5
				if (WordLayoutFixups.isEnabled()) {
			// the tracked changes' markers are out of the FO while the rules run (each an XML comment in its place), so
			// that a rule asking whether a block is empty, or what its first or last child is, is answered as it would
			// be without them (CR-100 phase 7; gate x766)
			foDocument = org.docx4j.convert.out.fo.comments.ChangeBars.hideMarkers(foDocument);
			foDocument = WordLayoutFixups.apply(foDocument,
					foConversionContext.getCompatibilityOptions(),
					org.docx4j.model.HyphenationSettings.of(foConversionContext.getWmlPackage()));
			foDocument = org.docx4j.convert.out.fo.comments.ChangeBars.showMarkers(foDocument);
		}
		if (log.isDebugEnabled()) {
			log.debug(foDocument);
		}
		if (dumpFoFile != null) {
			try {
				FileUtils.writeStringToFile(dumpFoFile, foDocument, "UTF-8");
				log.info("Saved " + dumpFoFile.getPath());
			} catch (IOException e) {
				log.warn("fo file couldn't be dumped to " + dumpFoFile.getPath() + ": " + e, e);
			}
		}

		foConversionContext.getFORenderer().
			render(foDocument, conversionSettings, 
				   foConversionContext.isRequires2Pass(), 
				   createPageNumberInformation(foConversionContext), 
				   outputStream);
	}


	/**
	 * Whether the caller is handed something which still points at the image files
	 * docx4j wrote (by {@code file:} URL, from {@code fo:external-graphic}).
	 *
	 * <p>False for PDF (or any other format FOP renders here): FOP has read the
	 * images and embedded them in the output by the time postprocess returns, so
	 * the files can go now.  True where the FO document itself is the output
	 * ({@link FOSettings#INTERNAL_FO_MIME}), or where a copy of it was dumped for
	 * the caller: it is those files' only reader, and we can't know when it is
	 * finished with them, so they wait for JVM exit instead.</p>
	 *
	 * @since 17.2.0
	 */
	@Override
	protected boolean outputReferencesImageFiles(FOSettings conversionSettings) {
		return FOSettings.INTERNAL_FO_MIME.equals(conversionSettings.getApacheFopMime())
				|| conversionSettings.getFoDumpFile() != null;
	}

	protected List<SectionPageInformation> createPageNumberInformation(FOConversionContext conversionContext) {
		
		List<ConversionSectionWrapper> wrapperList = null;
		List<FORenderer.SectionPageInformation> ret = Collections.EMPTY_LIST;
		ConversionSectionWrapper section = null;
		String sectionId = null;
		String pageFoFormat = null;
		String pageWordFormat = null;
		FORenderer.SectionPageInformation pageNumberInformation = null;
	
		if (conversionContext.isRequires2Pass()) {
			wrapperList = conversionContext.getSections().getList();
			ret = new ArrayList<FORenderer.SectionPageInformation>(wrapperList.size());
			for (int i=0; i<wrapperList.size(); i++) {
				section = wrapperList.get(i);
				pageWordFormat = section.getPageNumberInformation().getPageFormat();
				pageFoFormat = FormattingSwitchHelper.getFoPageNumberFormat(pageWordFormat);
				/* The format used for the document and section page count corresponds to the 
				 * one defined for the page number format. If some other format has been defined
				 * in the NUMPAGES (section.getPageNumberInformation().getNumpagesFormat()) or 
				 * in the SECTIONPAGES (section.getPageNumberInformation().getSectionpagesFormat())
				 * this format is ignored here. This is done, so that the look is consistent with 
				 * the 1 pass conversion, where fo formats the fo:page-number-citation-last according
				 * the page number format.
				 */
				sectionId = section.getId();
				if (pageFoFormat == null) {
					pageFoFormat = FoNumberFormatUtil.FO_PAGENUMBER_DECIMAL;
				}
				pageNumberInformation = 
						new FoSectionPageInformation(
								"field_numpages_" + sectionId +  "_value", 
								pageFoFormat, 
								"field_sectionpages_" + sectionId +  "_value", 
								pageFoFormat);
				ret.add(pageNumberInformation);
			}
		}
		return ret;
	}
	
	/** Reported where a character XML 1.0 can't hold reached the FO, and was taken out (CR-089 round 5's class M2) */
	public static final String UNWRITABLE = "render.text.unwritable";

	/**
	 * The FO with every character XML 1.0 can't hold taken out, whether written raw or as a character reference: a control
	 * character (but tab, line feed and carriage return), a lone surrogate, U+FFFE or U+FFFF.  The FO's parse
	 * ({@link WordLayoutFixups}) and FOP's would refuse it, and the whole PDF was lost: round 2's M (a lone surrogate from
	 * an equation's tokens) and round 5's M2 (a w:sym of U+001E), each fixed at its source; this is for the next source.
	 * What is taken out is reported, left out, so strict refuses it.
	 *
	 * @since 17.3.8
	 */
	static String xmlCharactersOnly(String fo) {
		StringBuilder out = null;
		int removed = 0, first = -1, n = fo.length();
		for (int i = 0; i < n;) {
			char ch = fo.charAt(i);
			int skip = 0, bad = -1;
			if (ch == '&' && i + 2 < n && fo.charAt(i + 1) == '#') {
				int semi = fo.indexOf(';', i + 2);
				if (semi > 0 && semi - i <= 12) {
					String num = fo.substring(i + 2, semi);
					try {
						int cp = num.startsWith("x") || num.startsWith("X") ? Integer.parseInt(num.substring(1), 16) : Integer.parseInt(num);
						if (!isXmlChar(cp)) {
							bad = cp;
							skip = semi + 1 - i;
						}
					} catch (NumberFormatException e) {
						// not a character reference: as it is
					}
				}
			} else {
				int cp = fo.codePointAt(i); // a pair as its code point; a lone surrogate as itself
				int len = Character.charCount(cp);
				if (!isXmlChar(cp)) {
					bad = cp;
					skip = len;
				} else if (len == 2) {
					if (out != null) out.appendCodePoint(cp);
					i += 2;
					continue;
				}
			}
			if (bad >= 0) {
				if (out == null) out = new StringBuilder(n).append(fo, 0, i);
				if (first < 0) first = bad;
				removed++;
				i += skip;
			} else {
				if (out != null) out.append(ch);
				i++;
			}
		}
		if (out == null) return fo;
		String detail = String.format("%d character%s XML 1.0 can't hold, the first U+%04X, taken out of the FO", removed,
				removed == 1 ? "" : "s", first);
		log.warn(UNWRITABLE + ": " + detail);
		org.docx4j.convert.out.ConversionReport report = org.docx4j.convert.out.ConversionReport.current();
		if (report != null) {
			org.docx4j.convert.out.ConversionReport.Entry entry = report.add(UNWRITABLE, detail, true);
			if (entry.isFatal()) throw new org.docx4j.convert.out.OutputIncompleteException(entry, null);
		}
		return out.toString();
	}

	private static boolean isXmlChar(int cp) {
		return cp == 0x9 || cp == 0xA || cp == 0xD || (cp >= 0x20 && cp <= 0xD7FF) || (cp >= 0xE000 && cp <= 0xFFFD)
				|| (cp >= 0x10000 && cp <= 0x10FFFF);
	}

}
