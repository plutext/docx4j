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
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.OutputIncompleteException;
import org.docx4j.convert.out.common.preprocess.AutoSpacingAfterFloatingTable;
import org.docx4j.convert.out.common.preprocess.BookmarkMover;
import org.docx4j.convert.out.common.preprocess.Containerization;
import org.docx4j.convert.out.common.preprocess.CoverPageSectPrMover;
import org.docx4j.convert.out.common.preprocess.AcceptTrackedChanges;
import org.docx4j.convert.out.common.preprocess.TouchingTables;
import org.docx4j.convert.out.common.preprocess.FieldsCombiner;
import org.docx4j.convert.out.common.preprocess.FixedTableGrids;
import org.docx4j.convert.out.common.preprocess.FopWorkaroundDisablePageBreakOnFirstParagraph;
import org.docx4j.convert.out.common.preprocess.FopWorkaroundReplacePageBreakInEachList;
import org.docx4j.convert.out.common.preprocess.FormCheckBoxes;
import org.docx4j.convert.out.common.preprocess.HiddenMarkJoin;
import org.docx4j.convert.out.common.preprocess.PageBreak;
import org.docx4j.convert.out.common.preprocess.ParagraphStylesInTableFix;
import org.docx4j.convert.out.common.preprocess.PartialDeepCopy;
import org.docx4j.convert.out.common.preprocess.ResolveAlternateContent;
import org.docx4j.convert.out.common.preprocess.RevisionsAsRuns;
import org.docx4j.convert.out.common.preprocess.FieldHyperlinkStyle;
import org.docx4j.convert.out.html.ListsToContentControls;
import org.docx4j.events.EventFinished;
import org.docx4j.events.StartEvent;
import org.docx4j.events.WellKnownProcessSteps;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.exceptions.LimitExceededException;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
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
		try {
			return copy(opcPackage, features, ConversionReport.current(), true);
		} catch (StackOverflowError e) {
			throw LimitExceededException.stackOverflow(STACK_WALK, e);
		}
	}

	/** What ran out of stack here, as the {@link LimitExceededException} thrown in place of the error names it */
	private static final String STACK_WALK = "preprocessing the package for conversion";

	/** The code a preprocess step that threw is reported with, or a part the working copy couldn't take (CR-089 D4) */
	public static final String PREPROCESS_FAILED = ConversionReport.PREPROCESS_FAILED;

	/**
	 * The working copy (PP_COMMON_DEEP_COPY), guarded part by part where a conversion's report is bound to this thread
	 * (CR-089 D4): a part whose content can't be read or copied is left out of the copy, its relationship kept (as a
	 * part the package doesn't hold), and reported once ({@code render.preprocess.failed}, with the part); under
	 * {@link org.docx4j.convert.out.ErrorHandling#STRICT} the conversion stops there.  Outside a conversion, or with
	 * no report, it throws as before.  {@code reportFailures} false (a copy made again, {@link #runSteps}) leaves the
	 * same parts out without reporting them a second time.
	 */
	private static OpcPackage copy(OpcPackage opcPackage, Set<String> features, final ConversionReport report,
			final boolean reportFailures) throws Docx4JException {

		OpcPackage  ret = opcPackage;
		Set<String> relationshipTypes = null;
		checkParams(opcPackage, features);
		relationshipTypes = createRelationshipTypes(features);
		if (features.contains(PP_COMMON_DEEP_COPY)) {
			PartialDeepCopy.PartFailure onPartFailure = null;
			if (report != null) {
				final Set<String> failed = new java.util.HashSet<String>();
				onPartFailure = new PartialDeepCopy.PartFailure() {
					@Override
					public void failed(Part part, RuntimeException e) {
						String name = part.getPartName() == null ? "?" : part.getPartName().getName();
						if (!failed.add(name) || !reportFailures) return; // a part reached twice; or a copy made again
						String detail = "PartialDeepCopy (PP_COMMON_DEEP_COPY), the part " + name + ": " + e;
						String code = ConversionReport.codeFor(e, PREPROCESS_FAILED);
						ConversionReport.Entry entry = report.add(code, detail, true, e);
						if (entry.isFatal()) throw new OutputIncompleteException(entry, e);
						log.warn(code + ": " + detail + "; left out of the working copy", e);
					}
				};
			}
			ret = PartialDeepCopy.process(opcPackage, relationshipTypes, onPartFailure);
			if (log.isDebugEnabled() && ret instanceof WordprocessingMLPackage
					&& ((WordprocessingMLPackage)ret).getMainDocumentPart() != null) {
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
			features.contains(PP_COMMON_JOIN_TOUCHING_TABLES) || // CR-098: every story's tables
			features.contains(PP_COMMON_RESOLVE_FIXED_GRIDS) || // every story's tables
			features.contains(PP_COMMON_REVISIONS_AS_RUNS) || // every story's paragraphs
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
		// content nested or chained deeper than the thread's stack: a LimitExceededException, not the Error, which
		// would pass every caller's catch (Exception).  @since 17.3.8
		try {
			return processGuarded(wmlPackage, features);
		} catch (StackOverflowError e) {
			throw LimitExceededException.stackOverflow(STACK_WALK, e);
		}
	}

	private static WordprocessingMLPackage processGuarded(WordprocessingMLPackage wmlPackage, Set<String> features) throws Docx4JException {

//		log.debug(wmlPackage.getMainDocumentPart().getXML());		
		
		// PP_COMMON_DEEP_COPY
		final ConversionReport report = ConversionReport.current();
		WordprocessingMLPackage ret = (WordprocessingMLPackage)copy(wmlPackage, features, report, true);

		StartEvent startEvent = new StartEvent( ret, WellKnownProcessSteps.CONVERT_PREPROCESS );
		startEvent.publish();

		ret = runSteps(wmlPackage, ret, features, steps(features), report);

		if (log.isDebugEnabled() && ret.getMainDocumentPart() != null) {
			log.debug("Results of preprocessing: " + ret.getMainDocumentPart().getXML());
		}

		new EventFinished(startEvent).publish();


		return ret;
	}

	/** What one preprocess step does to the working copy */
	interface StepAction {
		void run(WordprocessingMLPackage wmlPackage) throws Docx4JException;
	}

	/** One preprocess step: its name (its class), the feature that asks for it, and what it does */
	static final class Step {
		final String name;
		final String feature;
		final StepAction action;
		Step(String name, String feature, StepAction action) {
			this.name = name;
			this.feature = feature;
			this.action = action;
		}
		@Override
		public String toString() {
			return name + " (" + feature + ")";
		}
	}

	/** The steps the features ask for, in the order they run (the deep copy, which makes the working copy, aside) */
	static java.util.List<Step> steps(final Set<String> features) {
		java.util.List<Step> s = new java.util.ArrayList<Step>();
		if (features.contains(PP_COMMON_RESOLVE_ALTERNATE_CONTENT)) {
			// immediately after the deep copy, before any other step (CR-051 D6): the steps and the
			// exporters then meet no block-, row- or cell-level mc:AlternateContent
			final boolean inPlace = !features.contains(PP_COMMON_DEEP_COPY);
			s.add(new Step("ResolveAlternateContent", "PP_COMMON_RESOLVE_ALTERNATE_CONTENT",
					p -> ResolveAlternateContent.process(p, inPlace)));
		}
		if (features.contains(PP_COMMON_JOIN_TOUCHING_TABLES)) {
			// before the tracked changes are accepted, rejected or drawn: Word decides which tables are one on the
			// document as it stands, deleted rows and all (CR-098)
			s.add(new Step("TouchingTables", "PP_COMMON_JOIN_TOUCHING_TABLES", TouchingTables::process));
		}
		if (features.contains(PP_COMMON_RESOLVE_FIXED_GRIDS)) {
			// right after the join, so a joined table's grid is resolved too; before the tracked changes are accepted,
			// rejected or drawn, since Word lays a table out with its deleted rows
			s.add(new Step("FixedTableGrids", "PP_COMMON_RESOLVE_FIXED_GRIDS", FixedTableGrids::process));
		}
		if (features.contains(PP_COMMON_ACCEPT_TRACKED_CHANGES)) {
			// first: the other steps see the accepted content
			s.add(new Step("AcceptTrackedChanges", "PP_COMMON_ACCEPT_TRACKED_CHANGES", AcceptTrackedChanges::process));
		} else if (features.contains(PP_COMMON_REJECT_TRACKED_CHANGES)) {
			// first: the other steps see the original content
			s.add(new Step("TrackedChanges.rejectAllForConversion", "PP_COMMON_REJECT_TRACKED_CHANGES", p -> {
				int n = org.docx4j.model.revisions.TrackedChanges.rejectAllForConversion(p);
				if (log.isDebugEnabled()) log.debug("Rejected " + n + " tracked changes for the conversion");
			}));
		}
		if (features.contains(PP_COMMON_REVISIONS_AS_RUNS) && !features.contains(PP_COMMON_ACCEPT_TRACKED_CHANGES)
				&& !features.contains(PP_COMMON_REJECT_TRACKED_CHANGES)) {
			// the revisions are drawn: before every step which reads a paragraph's runs (the fields, the bookmarks,
			// the page breaks), so that each reads what a w:ins, w:del or move holds
			// drawn by author, and their places marked for the change bars, where the FO exporter asks (CR-100 phase 7)
			s.add(new Step("RevisionsAsRuns", "PP_COMMON_REVISIONS_AS_RUNS",
					p -> RevisionsAsRuns.process(p, RevisionsAsRuns.Options.of(features, p))));
		}
		if (features.contains(PP_COMMON_FIELD_HYPERLINK_STYLE)) {
			// before the fields are combined: it reads the fields' instructions
			s.add(new Step("FieldHyperlinkStyle", "PP_COMMON_FIELD_HYPERLINK_STYLE", FieldHyperlinkStyle::process));
		}
		if (features.contains(PP_PDF_FORM_CHECKBOXES)) {
			// before the fields are combined: it reads the field's w:ffData
			s.add(new Step("FormCheckBoxes", "PP_PDF_FORM_CHECKBOXES", FormCheckBoxes::process));
		}
		if (features.contains(PP_COMMON_COMBINE_FIELDS)) {
			s.add(new Step("FieldsCombiner", "PP_COMMON_COMBINE_FIELDS", p -> {
				// the fields Word paints live and never stores (LISTNUM, AUTONUM*, SYMBOL): their results written here, so the
				// writers paint what Word paints (CR-067 phase 3, D27); nothing is touched where the document holds none
				if (org.docx4j.model.fields.FieldUpdater.hasLiveFields(p)) {
					try {
						new org.docx4j.model.fields.FieldUpdater(p).only(org.docx4j.model.fields.FieldUpdater.LIVE).update(true);
					} catch (Exception e) {
						// out of stack: not a field left as it was, but the conversion's failure
						if (e instanceof LimitExceededException && ((LimitExceededException) e).isStackOverflow()) {
							throw (LimitExceededException) e;
						}
						log.warn("Live fields (LISTNUM, AUTONUM, SYMBOL) not updated: " + e.getMessage(), e);
					}
				}
				FieldsCombiner.process(p);
			}));
		}
		if (features.contains(PP_COMMON_MOVE_BOOKMARKS)) {
			s.add(new Step("BookmarkMover", "PP_COMMON_MOVE_BOOKMARKS", BookmarkMover::process));
		}
		if (features.contains(PP_COMMON_JOIN_AT_HIDDEN_MARKS)) {
			// after the bookmarks are moved into paragraphs, so that they move with their paragraph's content;
			// before the page breaks are split, so that a break in the joined paragraph splits it (CR-092)
			s.add(new Step("HiddenMarkJoin", "PP_COMMON_JOIN_AT_HIDDEN_MARKS", HiddenMarkJoin::process));
		}
		if (features.contains(PP_COMMON_MOVE_PAGEBREAK)) {
			final boolean keepBreakLine = keepBreakLine(features);
			s.add(new Step("PageBreak", "PP_COMMON_MOVE_PAGEBREAK", p -> PageBreak.process(p, keepBreakLine)));
		}
		if (features.contains(PP_PDF_COVERPAGE_MOVE_SECTPR)) {
			s.add(new Step("CoverPageSectPrMover", "PP_PDF_COVERPAGE_MOVE_SECTPR", CoverPageSectPrMover::process));
		}
		if (features.contains(PP_COMMON_CONTAINERIZATION)) {
			// first: a container would hide the paragraph after the table
			s.add(new Step("AutoSpacingAfterFloatingTable", "PP_COMMON_CONTAINERIZATION", AutoSpacingAfterFloatingTable::process));
			s.add(new Step("Containerization", "PP_COMMON_CONTAINERIZATION", Containerization::process));
		}
		if (features.contains(PP_HTML_COLLECT_LISTS)) {
			s.add(new Step("ListsToContentControls", "PP_HTML_COLLECT_LISTS", ListsToContentControls::process));
		}
		if (features.contains(PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_FIRST_PARAGRAPH)) {
			s.add(new Step("FopWorkaroundDisablePageBreakOnFirstParagraph", "PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_FIRST_PARAGRAPH",
					FopWorkaroundDisablePageBreakOnFirstParagraph::process));
		}
		if (features.contains(PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_LIST_ITEM)) {
			// You can disable this step if you are using FOP post 1.1
			s.add(new Step("FopWorkaroundReplacePageBreakInEachList", "PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_LIST_ITEM",
					FopWorkaroundReplacePageBreakInEachList::process));
		}
		if (features.contains(PP_COMMON_TABLE_PARAGRAPH_STYLE_FIX)) {
			s.add(new Step("ParagraphStylesInTableFix", "PP_COMMON_TABLE_PARAGRAPH_STYLE_FIX", ParagraphStylesInTableFix::process));
		}
		return s;
	}

	/**
	 * Runs the steps on the working copy, each guarded where a conversion's report is bound (CR-089 D4): a step that
	 * throws a {@code RuntimeException} is, under {@link org.docx4j.convert.out.ErrorHandling#BEST_EFFORT}, reported
	 * ({@code render.preprocess.failed}, with its name and feature) and skipped, the working copy as the step found
	 * it, and the conversion goes on; under {@link org.docx4j.convert.out.ErrorHandling#STRICT} the conversion stops,
	 * naming the step.
	 *
	 * <p>A step may have changed the copy part-way before it threw, and no step can undo itself; so the working copy
	 * is made again from the caller's package, which no step changes (the parts a step changes are the ones copied,
	 * {@link #createRelationshipTypes}), and the steps before the one that threw run on it again, which they did
	 * once without throwing.  That costs a second copy only where a step fails.  Where there is no copy
	 * (PP_COMMON_DEEP_COPY off, the steps changing the caller's own package), the step is skipped as it left the
	 * package.  Outside a conversion (no report), a step that throws stops the preprocess, as before 17.3.8.</p>
	 *
	 * @param original the caller's package, from which the working copy is made again
	 * @param ret the working copy (the original itself where nothing is copied)
	 */
	static WordprocessingMLPackage runSteps(WordprocessingMLPackage original, WordprocessingMLPackage ret,
			Set<String> features, java.util.List<Step> steps, ConversionReport report) throws Docx4JException {
		Set<Step> skipped = new java.util.HashSet<Step>();
		restart:
		for (;;) {
			for (Step step : steps) {
				if (skipped.contains(step)) continue;
				log.debug(step.feature + ": " + step.name);
				try {
					step.action.run(ret);
				} catch (OutputIncompleteException e) {
					throw e; // strict, reported inside the step
				} catch (RuntimeException e) {
					if (report == null) throw e; // not in an exporter's conversion: as before
					String detail = step + ": " + e;
					String code = ConversionReport.codeFor(e, PREPROCESS_FAILED);
					ConversionReport.Entry entry = report.add(code, detail, true, e);
					if (entry.isFatal()) throw new OutputIncompleteException(entry, e);
					skipped.add(step);
					if (ret != original) {
						log.warn(code + ": " + detail + "; skipped (the working copy made again, the steps "
								+ "before it run again)", e);
						ret = (WordprocessingMLPackage) copy(original, features, report, false);
						continue restart;
					}
					log.warn(code + ": " + detail + "; skipped (no working copy: the package as the step "
							+ "left it)", e);
				}
			}
			return ret;
		}
	}

	

}
