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
package org.docx4j.convert.out;

import java.util.Set;

import org.docx4j.openpackaging.packages.OpcPackage;

/** This interface contains flags that get passed to the conversion process.
 *  <ul>
 *  <li>PP_xx : Functions that get done in the preprocessing step</li>
 *  </ul> 
 *  <ul>
 *  <li>xx_COMMON_xx: Common functions, may be applied to HTML and PDF conversion.</li>
 *  <li>xx_HTML_xx: HTML functions, may be applied only to HTML conversion.</li>
 *  <li>xx_PDF_xx: PDF functions, may be applied only to PDF conversion.</li>
 *  </ul>
 */
public abstract class ConversionFeatures {
	
	/** During the conversion the document might be changed. If the caller continues to 
	 *  use the document after it, a deep copy should be done. This is not needed if 
	 *  the document gets discarded after the conversion process.
	 */
	public static final String PP_COMMON_DEEP_COPY = "pp.common.deepcopy";

	/** The conversion is only able to handle bookmarks that are in a paragraph. This 
	 *  flag that bookmarks are in paragraphs. This is not needed if 
	 *  the document doesn't contain bookmarks or page references.
	 */
	public static final String PP_COMMON_MOVE_BOOKMARKS = "pp.common.movebookmarks";

	/** Word might put some pagebreaks in a paragraph. In the conversion process the 
	 *  pagebreaks need to be at the beginning of a paragraph. This is not needed if 
	 *  the document doesn't contain explicit pagebreaks. 
	 */
	public static final String PP_COMMON_MOVE_PAGEBREAK = "pp.common.movepagebreak";
	
	/** Word combines the borders and background colors of two (or more) continuous paragraphs. 
	 *  This flag simulates this behaviour. This is not needed if paragraphs dont have a 
	 *  border or background color defined. 
	 */
	public static final String PP_COMMON_CONTAINERIZATION = "pp.common.containerization";

	/** Word may save a field (date, page numbers, references...) in two formats: a simple one
	 *  and a complex one. The conversion process only knows about the simple ones. This step
	 *  converts the complex fields (if possible) to simple ones. This step is only required
	 *  if the document contains page references.  
	 */
	public static final String PP_COMMON_COMBINE_FIELDS = "pp.common.combinefields";

	/** The page number formatting might be stored in different places, the section properties and the 
	 *  field definition. If the document contains page count fields (NUMPAGES, SECTIONPAGES) it might
	 *  be necessary to do a two pass conversion. This step collects the necessary information.  
	 *  A two pass conversion will only be done in PDF. This step isn't necessary if no page numbers are
	 *  used or no custom formatting has been applied to the page number field and if no page count fields 
	 *  got used.<br>
	 *  If this step is omitted then <code>PP_COMMON_DUMMY_PAGE_NUMBERING</code> will be used.
	 */
	public static final String PP_COMMON_PAGE_NUMBERING = "pp.common.pagenumbering";

	/** This step defines some dummy page number information. The required data will be taken only 
	 *  from the section properties. In PDF the conversion will always be one pass. The use of 
	 *  <code>PP_COMMON_PAGE_NUMBERING</code> in HTML doesn't offer any advantage. 
	 */
	public static final String PP_COMMON_DUMMY_PAGE_NUMBERING = "pp.common.dummypagenumbering";
	
	/** In PDF the conversion process needs to break up the document into the defined sections to handle
	 *  such things as headers and footers. This step does this processing. If the document only contains
	 *  one section this processing isn't necessary. In the conversion to HTML the document will be treated 
	 *  as if it only has one section, therefore this step isn't needed in HTML.<br>
	 *  If this step is omitted then <code>PP_COMMON_DUMMY_CREATE_SECTIONS</code> will be used.
	 */
	public static final String PP_COMMON_CREATE_SECTIONS = "pp.common.createsections";

	/** In HTML the conversion process can create lists (OL, UL). 
	 *  This step prepares for that, by inserting content controls around list items.
	 */
	public static final String PP_HTML_COLLECT_LISTS = "pp.html.collectlists";
	
	/** This step defines only one section for the complete document. The required data will be taken 
	 *  from the body section pointers. In PDF the document will be treated as having only one section. 
	 *  The use of <code>PP_COMMON_CREATE_SECTIONS</code> in HTML doesn't offer any advantage. 
	 */
	public static final String PP_COMMON_DUMMY_CREATE_SECTIONS = "pp.common.dummycreatesections";

	/** This step removes a pagebreak before the first paragraph of the document. This is a 
	 * workaround for https://issues.apache.org/bugzilla/show_bug.cgi?id=54094  
     * You can disable this step if you are using FOP post 1.1 or another FO renderer.
	 */
	public static final String PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_FIRST_PARAGRAPH = "pp.apachefop.disablepagebreakfirstparagraph";

	/** This step removes a pagebreak before the first list item in each list. This is a 
	 * workaround for https://issues.apache.org/bugzilla/show_bug.cgi?id=54094  
     * You can disable this step if you are using FOP post 1.1 or another FO renderer.
	 * @since 3.0.1
	 */
	public static final String PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_LIST_ITEM = "pp.apachefop.disablepagebreaklistitem";
	
	/** If the docx contains a cover page which starts with a sectPr, this step moves the
	 * sectPr to a new w:p inserted after.  This prevents the generation of an empty fo:flow.
	 * @since 3.0.1
	 */
	public static final String PP_PDF_COVERPAGE_MOVE_SECTPR = "pp.common.coverpagemovesectpr";

	/** A paragraph holding a page break keeps the line the break ends, at the foot of the
	 * page it is on, and the paragraph mark sizes it: a paragraph holding nothing but the
	 * break is split there, so that its empty first half is that line.
	 * Where the page has no room left for the line it goes to the next page and the
	 * break to the one after, which is a page with nothing on it, as Word gives it.
	 * Honoured only with PP_COMMON_MOVE_PAGEBREAK, and not where property
	 * docx4j.convert.out.fo.wordLayout.pageBreakParagraphLine is false.  Off by default
	 * until 17.3.1, since over the corpora the line tipped a page whose content was
	 * already a few points fuller than Word's into an empty page more often than it gave
	 * the one Word has; on since 17.3.1, with continuous sections' own margins (CR-031),
	 * the end-of-document break and a table taking the break, which it had been standing
	 * in for, all Word's.
	 * @since 17.2.0
	 */
	public static final String PP_PDF_PAGEBREAK_PARAGRAPH_LINE = "pp.pdf.pagebreakparagraphline";
	
	/**
	 * In a cell, a paragraph uses the table's paragraph properties,
	 * plus the relevant paragraph style (Normal, by default).
	 * The relevant paragraph style trumps the values from the
	 * table's paragraph properties, so that would mean giving
	 * the doc defaults (which we've made part of our styles) priority
	 * over the table's paragraph properties, which is wrong.
	 * TO avoid this, this preprocessor creates a new style, which encapsulates the
	 * paragraph style, with DocDefaults given lower priority 
	 * than table style.  This created style has no w:basedOn setting.
	 * This preprocessor is required if paragraphs in tables are being styled incorrectly.
	 * It wouldn't be required but for our DocDefaults styles hack!
	 * @since 3.0.2
	 */
	public static final String PP_COMMON_TABLE_PARAGRAPH_STYLE_FIX = "pp.common.tbl-p-style-fix";

	/** Give each paragraph of the main document part an {@code id} on its fo:block
	 *  ({@code p-} + its {@code w14:paraId}), so that FOP's area tree reports, via
	 *  {@code prod-id}, which page each paragraph landed on.  Off by default: ids must be
	 *  unique in the FO document, and the attribute is one more per paragraph.  Read by
	 *  {@code org.docx4j.model.pagination.Paginate} (CR-012); the non-XSLT (visitor)
	 *  pathway honours it.
	 *  @since 17.2.0 */
	public static final String PP_FO_PARAGRAPH_IDS = "pp.fo.paragraphids";

	/** Draw legacy check boxes (FORMCHECKBOX fields) in PDF output, as Word does: a stroked
	 *  square, and what follows set past it.  HTML output has no such step.
	 *  @since 17.3.6 */
	public static final String PP_PDF_FORM_CHECKBOXES = "pp.pdf.formcheckboxes";

	/** Lay out the accepted view of the document's tracked changes, as Word's Accept All
	 *  leaves it (AcceptTrackedChanges, which since 17.3.3 is
	 *  {@code org.docx4j.model.revisions.TrackedChanges}: every story - headers, footers,
	 *  notes, comments, text boxes and equations too - where it was the main document part's
	 *  runs, marks and rows).  Off by default: the exporters show deletions struck through.
	 *  Used by {@code org.docx4j.model.pagination.Paginate} (CR-012).
	 *  @since 17.2.0 */
	public static final String PP_COMMON_ACCEPT_TRACKED_CHANGES = "pp.common.accepttrackedchanges";

	/** Lay out the original view of the document's tracked changes, as Word's Reject All
	 *  leaves it ({@code org.docx4j.model.revisions.TrackedChanges#rejectAllForConversion}, every
	 *  story).  Off by default; ignored where {@link #PP_COMMON_ACCEPT_TRACKED_CHANGES} is set.
	 *  {@link AbstractConversionSettings#setView} sets one, the other or neither.
	 *  @since 17.3.4 (CR-046 phase 3) */
	public static final String PP_COMMON_REJECT_TRACKED_CHANGES = "pp.common.rejecttrackedchanges";

	/** Where the tracked changes are drawn (neither accepted nor rejected for the conversion), read what a
	 *  revision holds as the paragraph's content: each {@code w:ins}, {@code w:del}, {@code w:moveFrom} and
	 *  {@code w:moveTo} in a paragraph of the working copy is replaced by its runs, an inserted one blue and
	 *  underlined and a deleted one red and struck through by its own formatting (RevisionsAsRuns).  The fields,
	 *  tabs, page breaks and line breaks inside a revision are then read as any other's.  On by default for PDF;
	 *  HTML output, which writes {@code ins} and {@code del} elements, does not ask for it.
	 *  @since 17.3.9 */
	public static final String PP_COMMON_REVISIONS_AS_RUNS = "pp.common.revisionsasruns";

	/** With {@link #PP_COMMON_REVISIONS_AS_RUNS}: draw each revision in its author's ink, as Word prints tracked
	 *  changes "by author" ({@code org.docx4j.model.revisions.AuthorInks}), and moved text struck through or
	 *  underlined twice.  Not a default: the FO exporter adds it to its own copy of the features where
	 *  {@code docx4j.convert.out.fo.revisions.colour} (or {@link FOSettings#setRevisionColour}) is {@code byAuthor}.
	 *  @since 17.3.9 (CR-100 phase 7) */
	public static final String PP_FO_REVISIONS_BY_AUTHOR = "pp.fo.revisions.byauthor";

	/** With {@link #PP_COMMON_REVISIONS_AS_RUNS}: mark each revision's place in the working copy, so that the FO
	 *  exporter can draw Word's bar beside each changed line.  Not a default: the FO exporter adds it to its own copy
	 *  of the features where {@code docx4j.convert.out.fo.revisions.changeBars} (or {@link FOSettings#setChangeBars})
	 *  is on and the renderer can report where the marks fell.
	 *  @since 17.3.9 (CR-100 phase 7) */
	public static final String PP_FO_CHANGE_BAR_MARKERS = "pp.fo.revisions.changebarmarkers";

	/** With either of the two above: as Word for Mac prints (the conversion's target is {@code mac}), where it
	 *  differs from Word for Windows: a bar beside a formatting change, and moved text in its author's ink.
	 *  @since 17.3.9 (CR-100 phase 7) */
	public static final String PP_FO_REVISIONS_AS_WORD_FOR_MAC = "pp.fo.revisions.mac";

	/** Leave the Hyperlink character style off where Word does: a cross-reference's result
	 *  (REF, PAGEREF) and a table of contents' hyperlinks (FieldHyperlinkStyle).  On by default
	 *  for PDF and HTML.
	 *  @since 17.3.3 */
	public static final String PP_COMMON_FIELD_HYPERLINK_STYLE = "pp.common.fieldhyperlinkstyle";

	/** Resolve each block-, row- and cell-level {@code mc:AlternateContent} of the working copy
	 *  to the branch the exporter draws (ResolveAlternateContent, immediately after the deep
	 *  copy), so that no later step or exporter meets such an element (CR-051 D6).  Forced on:
	 *  {@code checkParams} adds it to every feature set, since the section model and the header
	 *  and footer pre-pass depend on it, and it asks for the headers, footers, notes and comments
	 *  to be copied.  A name for tests and logs, not a switch a caller can turn off.
	 *  @since 17.3.4 (CR-051 phase 1) */
	public static final String PP_COMMON_RESOLVE_ALTERNATE_CONTENT = "pp.common.resolvealternatecontent";

	
	/** Join a paragraph whose mark is hidden text to the next, as Word sets them: one paragraph with the first's
	 *  properties and label and the last's space after, the second's number used up (HiddenMarkJoin; CR-092, measured
	 *  in Word 365).  Word's style separator is such a mark.  On by default for PDF and HTML; with
	 *  {@code docx4j.convert.out.printHiddenText=true} the marks are drawn and nothing is joined.
	 *  @since 17.3.8 */
	public static final String PP_COMMON_JOIN_AT_HIDDEN_MARKS = "pp.common.joinathiddenmarks";

	/** Join touching tables (a table followed at once by another) where Word draws them as one table: one grid uniting
	 *  their columns, the first's header rows repeated over the rest, one border between them (TouchingTables;
	 *  CR-098, measured in Word 365).  Runs before the tracked changes are accepted, rejected or drawn.  On by default
	 *  for PDF and HTML; {@code docx4j.convert.out.joinTouchingTables=false} turns it off.
	 *  @since 17.3.9 */
	public static final String PP_COMMON_JOIN_TOUCHING_TABLES = "pp.common.jointouchingtables";

	/** Resolve a fixed-layout table's columns as Word resolves them where its grid, its cells' widths, its rows' widths
	 *  before and after and its own width disagree: the column edges from the cells' widths, narrowed to the table's
	 *  width above a minimum (FixedTableGrids; the fidelity register's fixed-table-conflicting-grid, measured in Word
	 *  365).  Runs right after the touching tables are joined, so a joined table is resolved too.  On by default for
	 *  PDF and HTML; {@code docx4j.convert.out.resolveFixedGrids=false} turns it off.
	 *  @since 17.3.9 */
	public static final String PP_COMMON_RESOLVE_FIXED_GRIDS = "pp.common.resolvefixedgrids";

	/** Default features, that get applied to a PDF conversion
	 */
	public static final String[] DEFAULT_PDF_FEATURES = {
		PP_COMMON_DEEP_COPY, 
		PP_COMMON_RESOLVE_ALTERNATE_CONTENT,
		PP_COMMON_JOIN_TOUCHING_TABLES,
		PP_COMMON_RESOLVE_FIXED_GRIDS, // 17.3.9
		PP_COMMON_REVISIONS_AS_RUNS,
		PP_COMMON_MOVE_BOOKMARKS,
		PP_COMMON_JOIN_AT_HIDDEN_MARKS,
		PP_COMMON_MOVE_PAGEBREAK,
		PP_PDF_PAGEBREAK_PARAGRAPH_LINE,
		PP_PDF_COVERPAGE_MOVE_SECTPR, 
		PP_COMMON_CONTAINERIZATION,
		PP_PDF_FORM_CHECKBOXES,
		PP_COMMON_COMBINE_FIELDS,
		PP_COMMON_FIELD_HYPERLINK_STYLE,
		PP_COMMON_PAGE_NUMBERING,
		PP_COMMON_CREATE_SECTIONS,
		PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_FIRST_PARAGRAPH,
		PP_COMMON_TABLE_PARAGRAPH_STYLE_FIX // 3.0.2 helps a bit (not as much as for HTML)
	};

	/** Default features, that get applied to a HTML conversion
	 */
	public static final String[] DEFAULT_HTML_FEATURES = {
		PP_COMMON_DEEP_COPY, 
		PP_COMMON_RESOLVE_ALTERNATE_CONTENT,
		PP_COMMON_JOIN_TOUCHING_TABLES, // 17.3.9 (CR-098 phase 2)
		PP_COMMON_RESOLVE_FIXED_GRIDS, // 17.3.9
		PP_COMMON_MOVE_BOOKMARKS,
		PP_COMMON_JOIN_AT_HIDDEN_MARKS,
		PP_COMMON_MOVE_PAGEBREAK,
		PP_COMMON_CONTAINERIZATION,
		PP_HTML_COLLECT_LISTS, // post 3.2.1; implemented in via XSLT only; requires SdtToListSdtTagHandler to be configured
		PP_COMMON_COMBINE_FIELDS,
		PP_COMMON_FIELD_HYPERLINK_STYLE,
		PP_COMMON_DUMMY_PAGE_NUMBERING,
		PP_COMMON_DUMMY_CREATE_SECTIONS,
		PP_COMMON_TABLE_PARAGRAPH_STYLE_FIX // 3.0.2
	};
	
	/** Check the package and requested features and append defaults if necessary
	 * 
	 * @param opcPackage
	 * @param features
	 */
	protected static void checkParams(OpcPackage opcPackage, Set<String> features) {
		if (opcPackage == null) {
			throw new IllegalArgumentException("The passed opcPackage is null.");
		}
		if (features == null) {
			throw new IllegalArgumentException("The set of the features is null.");
		}
		//PP_COMMON_RESOLVE_ALTERNATE_CONTENT is forced on (CR-051 D6): the section model and
		//the header and footer pre-pass depend on it, and it asks for the parts it visits to be copied
		features.add(PP_COMMON_RESOLVE_ALTERNATE_CONTENT);
		//PP_COMMON_DEEP_COPY, isn't required, no check
		//PP_COMMON_MOVE_BOOKMARKS, isn't required, no check
		//PP_COMMON_CONTAINERIZATION, isn't required, no check
		//PP_COMMON_COMBINE_FIELDS is required if PP_COMMON_PAGE_NUMBERING is selected
		if (features.contains(PP_COMMON_PAGE_NUMBERING)) {
			features.add(PP_COMMON_COMBINE_FIELDS);
		}
		//either PP_COMMON_PAGE_NUMBERING or PP_COMMON_DUMMY_PAGE_NUMBERING (Default) is required
		if (!features.contains(PP_COMMON_PAGE_NUMBERING)) {
			features.add(PP_COMMON_DUMMY_PAGE_NUMBERING);
		}
		//either PP_COMMON_CREATE_SECTIONS or PP_COMMON_DUMMY_CREATE_SECTIONS (Default) is required
		if (!features.contains(PP_COMMON_CREATE_SECTIONS)) {
			features.add(PP_COMMON_DUMMY_CREATE_SECTIONS);
		}
	}	
}
