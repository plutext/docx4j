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

import java.util.Set;
import java.util.TreeSet;

import org.docx4j.convert.out.ConversionFeatures;
import org.docx4j.convert.out.common.preprocess.AutoSpacingAfterFloatingTable;
import org.docx4j.convert.out.common.preprocess.BookmarkMover;
import org.docx4j.convert.out.common.preprocess.Containerization;
import org.docx4j.convert.out.common.preprocess.CoverPageSectPrMover;
import org.docx4j.convert.out.common.preprocess.AcceptTrackedChanges;
import org.docx4j.convert.out.common.preprocess.FieldsCombiner;
import org.docx4j.convert.out.common.preprocess.FopWorkaroundDisablePageBreakOnFirstParagraph;
import org.docx4j.convert.out.common.preprocess.FopWorkaroundReplacePageBreakInEachList;
import org.docx4j.convert.out.common.preprocess.FormCheckBoxes;
import org.docx4j.convert.out.common.preprocess.HiddenMarkJoin;
import org.docx4j.convert.out.common.preprocess.PageBreak;
import org.docx4j.convert.out.common.preprocess.ParagraphStylesInTableFix;
import org.docx4j.convert.out.common.preprocess.PartialDeepCopy;
import org.docx4j.convert.out.common.preprocess.ResolveAlternateContent;
import org.docx4j.convert.out.common.preprocess.FieldHyperlinkStyle;
import org.docx4j.convert.out.html.ListsToContentControls;
import org.docx4j.events.EventFinished;
import org.docx4j.events.StartEvent;
import org.docx4j.events.WellKnownProcessSteps;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** This class manages the preprocessing functionality for the conversion.<br>
 *  It contains two methods that get called from the conversions:
 *  <ul>
 *  <li>process: does the preprocessing and returns an OpcPackage or a WordprocessingMLPackage</li>
 *  <li>createSections: generates the sections depending on the selected features</li>
 *  </ul> 
 *   
 */
public class Preprocess extends ConversionFeatures {
	
	private static Logger log = LoggerFactory.getLogger(Preprocess.class);		
	
	
	/** This method applies those features in the preprocessing, that may be used with an
	 *  OpcPackage.<br>
	 *  Features processed: 
	 *  <ul>
	 *  <li>PP_COMMON_DEEP_COPY</li>
	 *  </ul> 
	 * 
	 * @param opcPackage, the package that should be preprocessed 
	 * @param features, the selected features
	 * @return a preprocessed OpcPackage
	 * @throws Docx4JException
	 */
	public static OpcPackage process(OpcPackage opcPackage, Set<String> features) throws Docx4JException {
		
		OpcPackage  ret = opcPackage;
		Set<String> relationshipTypes = null;
		checkParams(opcPackage, features);
		relationshipTypes = createRelationshipTypes(features);
		if (features.contains(PP_COMMON_DEEP_COPY)) {
			ret = PartialDeepCopy.process(opcPackage, relationshipTypes);
			if (ret instanceof WordprocessingMLPackage) {
				log.debug("Results of PP_COMMON_DEEP_COPY: " + ((WordprocessingMLPackage)ret).getMainDocumentPart().getXML());
			}
		}
		return ret;
	}

	/** Whether PageBreak.process keeps a break-only paragraph's line (see there): the
	 *  PP_PDF_PAGEBREAK_PARAGRAPH_LINE feature asks for it and the property
	 *  docx4j.convert.out.fo.wordLayout.pageBreakParagraphLine does not say false (on by
	 *  default since 17.3.1).  Public so that org.docx4j.model.pagination.Paginate can
	 *  replay the split (CR-012).
	 *  @since 17.2.0 */
	public static boolean keepBreakLine(Set<String> features) {
		return features.contains(PP_PDF_PAGEBREAK_PARAGRAPH_LINE)
				&& org.docx4j.Docx4jProperties.getProperty(
						"docx4j.convert.out.fo.wordLayout.pageBreakParagraphLine", true);
	}

	/** Check what parts might be changed by the preprocessing, 
	 *  those parts need to be deep copied.
	 * 
	 * @param features, the selected features
	 * @return the affected parts
	 */
	protected static Set<String> createRelationshipTypes(Set<String> features) {
		
		Set<String> relationshipTypes = new TreeSet<String>();
		
		if (features.contains(PP_COMMON_MOVE_BOOKMARKS) || 
			features.contains(PP_COMMON_RESOLVE_ALTERNATE_CONTENT) || // CR-051 D6: it visits these parts
			features.contains(PP_COMMON_CONTAINERIZATION) ||
			features.contains(PP_COMMON_COMBINE_FIELDS) ||
			features.contains(PP_COMMON_JOIN_AT_HIDDEN_MARKS) || // CR-092: every story's paragraphs
			features.contains(PP_PDF_FORM_CHECKBOXES) ||
			features.contains(PP_COMMON_ACCEPT_TRACKED_CHANGES) ||
			features.contains(PP_COMMON_REJECT_TRACKED_CHANGES)) {
			
			relationshipTypes.add(Namespaces.DOCUMENT);
			relationshipTypes.add(Namespaces.HEADER);
			relationshipTypes.add(Namespaces.FOOTER);
			//those are probably not affected but get visited by the 
			//default TraversalUtil.
			relationshipTypes.add(Namespaces.ENDNOTES);
			relationshipTypes.add(Namespaces.FOOTNOTES);
			relationshipTypes.add(Namespaces.COMMENTS);
		}
		if (features.contains(PP_COMMON_MOVE_PAGEBREAK) ||
			features.contains(PP_COMMON_FIELD_HYPERLINK_STYLE) ||
			features.contains(PP_PDF_COVERPAGE_MOVE_SECTPR) ||
			features.contains(PP_HTML_COLLECT_LISTS) ||
			features.contains(PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_FIRST_PARAGRAPH) ||
			features.contains(PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_LIST_ITEM)) {
			relationshipTypes.add(Namespaces.DOCUMENT);
		}
		if (features.contains(PP_COMMON_TABLE_PARAGRAPH_STYLE_FIX)) {
			// ParagraphStylesInTableFix renames pStyle refs in cell paragraphs,
			// adds synthetic "-BR" styles, and sets the
			// overrideTableStyleFontSizeAndJustification compat setting
			relationshipTypes.add(Namespaces.DOCUMENT);
			relationshipTypes.add(Namespaces.STYLES);
			relationshipTypes.add(Namespaces.SETTINGS);
		}
		return relationshipTypes;
	}

	/** This method applies those features in the preprocessing, that may be used with an
	 *  WordprocessingMLPackage. As the WordprocessingMLPackage is a OpcPackage it will
	 *  call process(OpcPackage).<br>
	 *  Features processed include, for example: 
	 *  <ul>
	 *  <li>PP_COMMON_MOVE_BOOKMARKS</li>
	 *  <li>PP_COMMON_MOVE_PAGEBREAK</li>
	 *  <li>PP_COMMON_CONTAINERIZATION</li>
	 *  <li>PP_COMMON_COMBINE_FIELDS</li>
	 *  <li>PP_APACHEFOP_DISABLE_PAGEBREAK_FIRST_PARAGRAPH</li>
	 *  </ul> 
	 * 
	 * @param wmlPackage, the package that should be preprocessed
	 * @param features, the selected features
	 * @return a preprocessed WordprocessingMLPackage
	 * @throws Docx4JException
	 */
	public static WordprocessingMLPackage process(WordprocessingMLPackage wmlPackage, Set<String> features) throws Docx4JException {

//		log.debug(wmlPackage.getMainDocumentPart().getXML());		
		
		// PP_COMMON_DEEP_COPY
		WordprocessingMLPackage ret = (WordprocessingMLPackage)process((OpcPackage)wmlPackage, features);
		
		StartEvent startEvent = new StartEvent( ret, WellKnownProcessSteps.CONVERT_PREPROCESS );
		startEvent.publish();
		

//		log.debug(ret.getMainDocumentPart().getXML());
	
		if (features.contains(PP_COMMON_RESOLVE_ALTERNATE_CONTENT)) {
			// immediately after the deep copy, before any other step (CR-051 D6): the steps and the
			// exporters then meet no block-, row- or cell-level mc:AlternateContent
			log.debug("PP_COMMON_RESOLVE_ALTERNATE_CONTENT");
			ResolveAlternateContent.process(ret, !features.contains(PP_COMMON_DEEP_COPY));
		}
		
		if (features.contains(PP_COMMON_ACCEPT_TRACKED_CHANGES)) {
			// first: the other steps see the accepted content
			log.debug("PP_COMMON_ACCEPT_TRACKED_CHANGES");
			AcceptTrackedChanges.process(ret);
		} else if (features.contains(PP_COMMON_REJECT_TRACKED_CHANGES)) {
			// first: the other steps see the original content
			log.debug("PP_COMMON_REJECT_TRACKED_CHANGES");
			int n = org.docx4j.model.revisions.TrackedChanges.rejectAllForConversion(ret);
			if (log.isDebugEnabled()) log.debug("Rejected " + n + " tracked changes for the conversion");
		}
		if (features.contains(PP_COMMON_FIELD_HYPERLINK_STYLE)) {
			// before the fields are combined: it reads the fields' instructions
			log.debug("PP_COMMON_FIELD_HYPERLINK_STYLE");
			FieldHyperlinkStyle.process(ret);
		}
		if (features.contains(PP_PDF_FORM_CHECKBOXES)) {
			// before the fields are combined: it reads the field's w:ffData
			log.debug("PP_PDF_FORM_CHECKBOXES");
			FormCheckBoxes.process(ret);
		}
		if (features.contains(PP_COMMON_COMBINE_FIELDS)) {
			log.debug("PP_COMMON_COMBINE_FIELDS");
			// the fields Word paints live and never stores (LISTNUM, AUTONUM*, SYMBOL): their results written here, so the
			// writers paint what Word paints (CR-067 phase 3, D27); nothing is touched where the document holds none
			if (org.docx4j.model.fields.FieldUpdater.hasLiveFields(ret)) {
				try {
					new org.docx4j.model.fields.FieldUpdater(ret).only(org.docx4j.model.fields.FieldUpdater.LIVE).update(true);
				} catch (Exception e) {
					log.warn("Live fields (LISTNUM, AUTONUM, SYMBOL) not updated: " + e.getMessage(), e);
				}
			}
			FieldsCombiner.process(ret);
//			log.debug(ret.getMainDocumentPart().getXML());
		}
		if (features.contains(PP_COMMON_MOVE_BOOKMARKS)) {
			log.debug("PP_COMMON_MOVE_BOOKMARKS");
			BookmarkMover.process(ret);
//			log.debug(ret.getMainDocumentPart().getXML());
		}
		if (features.contains(PP_COMMON_JOIN_AT_HIDDEN_MARKS)) {
			// after the bookmarks are moved into paragraphs, so that they move with their paragraph's content;
			// before the page breaks are split, so that a break in the joined paragraph splits it (CR-092)
			log.debug("PP_COMMON_JOIN_AT_HIDDEN_MARKS");
			HiddenMarkJoin.process(ret);
		}
		if (features.contains(PP_COMMON_MOVE_PAGEBREAK)) {
			log.debug("PP_COMMON_MOVE_PAGEBREAK");
			PageBreak.process(ret, keepBreakLine(features));
//			log.debug(ret.getMainDocumentPart().getXML());
		}
		if (features.contains(PP_PDF_COVERPAGE_MOVE_SECTPR)) {
			log.debug("PP_COMMON_COVERPAGE_MOVE_SECTPR");
			CoverPageSectPrMover.process(ret);
//			log.debug(ret.getMainDocumentPart().getXML());
		}
		if (features.contains(PP_COMMON_CONTAINERIZATION)) {
			log.debug("PP_COMMON_CONTAINERIZATION");
			AutoSpacingAfterFloatingTable.process(ret); // first: a container would hide the paragraph after the table
			Containerization.process(ret);
//			log.debug(ret.getMainDocumentPart().getXML());
		}
		if (features.contains(PP_HTML_COLLECT_LISTS)) {
			log.debug("PP_HTML_COLLECT_LISTS");
			ListsToContentControls.process(ret);
//			log.debug(ret.getMainDocumentPart().getXML());
		}
		if (features.contains(PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_FIRST_PARAGRAPH)) {
			log.debug("PP_APACHEFOP_DISABLE_PAGEBREAK_FIRST_PARAGRAPH");
			FopWorkaroundDisablePageBreakOnFirstParagraph.process(ret);
//			log.debug(ret.getMainDocumentPart().getXML());
		}
		if (features.contains(PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_LIST_ITEM)) {
			// You can disable this step if you are using FOP post 1.1
			log.debug("PP_APACHEFOP_DISABLE_PAGEBREAK_LIST_ITEM");
			FopWorkaroundReplacePageBreakInEachList.process(ret);
//			log.debug(ret.getMainDocumentPart().getXML());
		}
		if (features.contains(PP_COMMON_TABLE_PARAGRAPH_STYLE_FIX)) {
			log.debug("PP_COMMON_TABLE_PARAGRAPH_STYLE_FIX");
			ParagraphStylesInTableFix.process(ret);
//			log.debug(ret.getMainDocumentPart().getXML());
		}

		
		log.debug("Results of preprocessing: " + ret.getMainDocumentPart().getXML());
		
		new EventFinished(startEvent).publish();
		
		
		return ret;
	}

	

}
