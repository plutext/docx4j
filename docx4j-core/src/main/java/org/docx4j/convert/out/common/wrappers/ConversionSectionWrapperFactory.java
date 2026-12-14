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
package org.docx4j.convert.out.common.wrappers;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.TraversalUtil.CallbackImpl;
import org.docx4j.convert.out.common.ConversionSectionWrapper;
import org.docx4j.convert.out.common.ConversionSectionWrappers;
import org.docx4j.convert.out.common.preprocess.PageNumberInformation;
import org.docx4j.convert.out.common.preprocess.PageNumberInformationCollector;
import org.docx4j.jaxb.Context;
import org.docx4j.model.structure.HeaderFooterPolicy;
import org.docx4j.model.structure.PageDimensions;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.Document;
import org.docx4j.wml.P;
import org.docx4j.wml.PPr;
import org.docx4j.wml.CTPageNumber;
import org.docx4j.wml.STPageOrientation;
import org.docx4j.wml.SdtBlock;
import org.docx4j.wml.SectPr;
import org.docx4j.wml.SectPr.PgSz;
import org.jvnet.jaxb.lang.Child;

public class ConversionSectionWrapperFactory {
	
	protected static Logger log = LoggerFactory.getLogger(ConversionSectionWrapperFactory.class);
	
	protected static class SdtBlockFinder extends CallbackImpl {

		List<SdtBlock> sdtBlocks = new ArrayList<SdtBlock>();
		
		// Need a stack of these; only if we encounter a sectPr,
		// then copy contents of stack to list we remove.
		LinkedList<SdtBlock> ll = new LinkedList<SdtBlock>();
		
		@Override
		public List<Object> apply(Object o) {
			
			if (o instanceof org.docx4j.wml.P
				&& ((org.docx4j.wml.P)o).getPPr() != null 
				&& ((org.docx4j.wml.P)o).getPPr().getSectPr() != null ) {
				
				// this sdt contains a sectPr, so add it
				// and all its ancestor sdts to the ones we need to delete
				
				for (SdtBlock sdt : ll) {
					if (!sdtBlocks.contains(sdt) ) {
						sdtBlocks.add((SdtBlock)sdt);
					}
				}
				
			}

			return null;
		}
		
		@Override
		public void walkJAXBElements(Object parent) {
			
			List children = getChildren(parent);
			if (children != null) {

				for (Object o : children) {
					
					// if its wrapped in jakarta.xml.bind.JAXBElement, get its
					// value; this is ok, provided the results of the Callback
					// won't be marshalled
					o = XmlUtils.unwrap(o);
										
					this.apply(o);
					
					if (o instanceof SdtBlock) {
						ll.addLast((SdtBlock)o);
					}

					if (this.shouldTraverse(o)) {
						walkJAXBElements(o);
					}

					if (o instanceof SdtBlock) {
						ll.removeLast();
					}
					
				}
			}
		}
		
	}
	
	
	public static ConversionSectionWrappers process(WordprocessingMLPackage wmlPackage, boolean dummySections, boolean dummyPageNumbering) throws Docx4JException {
		return process(wmlPackage, dummySections, dummyPageNumbering, false);
	}

	/**
	 * @param rightMarginParts whether a merged continuous section whose right margin differs from the part before's
	 *        is a part with page masters of its own ({@link ConversionSectionWrapper#getPartVerticalMargins()}), as one
	 *        whose vertical margins differ is: for a conversion that scales each page by its section's right margin
	 *        (docx4j CR-100, comment balloons in the markup view), Word scaling a page by the section owning its first
	 *        line
	 * @since 17.3.9
	 */
	public static ConversionSectionWrappers process(WordprocessingMLPackage wmlPackage, boolean dummySections,
			boolean dummyPageNumbering, boolean rightMarginParts) throws Docx4JException {
		return process(wmlPackage, dummySections, dummyPageNumbering, rightMarginParts, false);
	}

	/**
	 * @param borderParts whether a merged continuous section whose page border ({@code w:pgBorders}) differs from the
	 *        part before's is a part with page masters of its own, as one whose vertical margins differ is: for a
	 *        conversion that picks a page's masters by the section owning its first line, whose border Word draws on
	 *        the page (CR-101 &#xa7;1, round page-borders-cont).  Under offsetFrom text the border is placed from the
	 *        section's margins, so its left and right margins count then too.
	 * @since 17.3.9
	 */
	public static ConversionSectionWrappers process(WordprocessingMLPackage wmlPackage, boolean dummySections,
			boolean dummyPageNumbering, boolean rightMarginParts, boolean borderParts) throws Docx4JException {
		
		List<ConversionSectionWrapper> conversionSections = null;
		Document document = wmlPackage.getMainDocumentPart().getContents();
		RelationshipsPart rels = wmlPackage.getMainDocumentPart().getRelationshipsPart();
		BooleanDefaultTrue evenAndOddHeaders = null;

		if ((wmlPackage.getMainDocumentPart().getDocumentSettingsPart() != null) &&
			(wmlPackage.getMainDocumentPart().getDocumentSettingsPart().getContents() != null)) {
			evenAndOddHeaders = wmlPackage.getMainDocumentPart().getDocumentSettingsPart().getContents().getEvenAndOddHeaders();
		}
		
		if (dummySections) {
			conversionSections = processDummy(wmlPackage, document, rels, evenAndOddHeaders, dummyPageNumbering);
		}
		else {
			conversionSections = processComplete(wmlPackage, document, rels, evenAndOddHeaders, dummyPageNumbering,
					rightMarginParts, borderParts);
		}
		return new ConversionSectionWrappers(conversionSections);				
	}

	/** The dummy section wrappers only contains one section with all the document. Therefore
	 *  any sections within the document are ignored in the conversion process. As it doesn't 
	 *  need to check for sections it is faster and the html-Output only uses one section.<br>
	 *  It will use the Header/Footer of the body sectPr. This isn't correct, if there are 
	 *  several Sections in the document, but to find the correct SectPr it would need to check
	 *  the document content - and the aim of this method is a low overhead.  
	 * 
	 * @param wmlPackage
	 * @param dummyPageNumbering
	 * @return
	 */
	protected static List<ConversionSectionWrapper> processDummy(WordprocessingMLPackage wmlPackage, Document document, RelationshipsPart rels, BooleanDefaultTrue evenAndOddHeaders, boolean dummyPageNumbering) {
		
		log.debug("starting");
		
		List<ConversionSectionWrapper> conversionSections = new ArrayList<ConversionSectionWrapper>();
		ConversionSectionWrapper currentSectionWrapper = null;
		HeaderFooterPolicy previousHF =
				new HeaderFooterPolicy(document.getBody().getSectPr(), null, rels, evenAndOddHeaders);
	
		// SectionWrapper does work where sectPr is null (ie document has no body level sectPr),
		// so document.getBody().getSectPr() is ok
	
		currentSectionWrapper = createSectionWrapper(
				document.getBody().getSectPr(), previousHF, rels, evenAndOddHeaders,
				1, document.getBody().getContent(), dummyPageNumbering); 		
				conversionSections.add(currentSectionWrapper);
		return conversionSections;
	}
	
	/**
	 * @param sectPr
	 * @param headerFooterPolicy
	 * @param rels
	 * @param evenAndOddHeaders  from the document settings part
	 * @param conversionSectionIndex
	 * @param content
	 * @param dummyPageNumbering
	 * @return
	 */
	protected static ConversionSectionWrapper createSectionWrapper(
			SectPr sectPr, HeaderFooterPolicy headerFooterPolicy, RelationshipsPart rels, BooleanDefaultTrue evenAndOddHeaders, 
			int conversionSectionIndex, List<Object> content,
			boolean dummyPageNumbering) {
		return createSectionWrapper(sectPr, headerFooterPolicy, rels, evenAndOddHeaders,
				conversionSectionIndex, content, dummyPageNumbering, false);
	}

	/** @param startsPage whether the section this sectPr ends is a continuous one which
	 *  begins a page of its own ({@link #startsPage}), so that its own headers and footers
	 *  apply to it.  @since 17.2.0 */
	protected static ConversionSectionWrapper createSectionWrapper(
			SectPr sectPr, HeaderFooterPolicy headerFooterPolicy, RelationshipsPart rels, BooleanDefaultTrue evenAndOddHeaders, 
			int conversionSectionIndex, List<Object> content,
			boolean dummyPageNumbering, boolean startsPage) {
		
		ConversionSectionWrapper csw = 
					new ConversionSectionWrapper(sectPr, headerFooterPolicy, rels, evenAndOddHeaders,
					"s" + Integer.toString(conversionSectionIndex), content, startsPage);
		
		PageNumberInformation pageNumberInformation = 
				PageNumberInformationCollector.process(csw, dummyPageNumbering);
		csw.setPageNumberInformation(pageNumberInformation);
		
		return csw;
	}
	
	protected static List<ConversionSectionWrapper> processComplete(WordprocessingMLPackage wmlPackage, Document document, 
			RelationshipsPart rels, BooleanDefaultTrue evenAndOddHeaders, boolean dummyPageNumbering) {
		return processComplete(wmlPackage, document, rels, evenAndOddHeaders, dummyPageNumbering, false);
	}

	/** @param rightMarginParts see {@link #process(WordprocessingMLPackage, boolean, boolean, boolean)}
	 *  @since 17.3.9 */
	protected static List<ConversionSectionWrapper> processComplete(WordprocessingMLPackage wmlPackage, Document document, 
			RelationshipsPart rels, BooleanDefaultTrue evenAndOddHeaders, boolean dummyPageNumbering,
			boolean rightMarginParts) {
		return processComplete(wmlPackage, document, rels, evenAndOddHeaders, dummyPageNumbering, rightMarginParts,
				false);
	}

	/** @param borderParts see {@link #process(WordprocessingMLPackage, boolean, boolean, boolean, boolean)}
	 *  @since 17.3.9 */
	protected static List<ConversionSectionWrapper> processComplete(WordprocessingMLPackage wmlPackage, Document document, 
			RelationshipsPart rels, BooleanDefaultTrue evenAndOddHeaders, boolean dummyPageNumbering,
			boolean rightMarginParts, boolean borderParts) {
		
		log.debug("starting");

		// Get a list of all the sectPrs
		removeContentControls( document);
		List<SectPr> sectPrs =  getSectPrs(document);

		// Local vars
		List<ConversionSectionWrapper> conversionSections = new ArrayList<ConversionSectionWrapper>();
		ConversionSectionWrapper currentSectionWrapper = null;
		HeaderFooterPolicy previousHF = null;
		// the own headers and footers of the latest part of the run being merged (CR-031 phase 3)
		HeaderFooterPolicy partHF = null;
		int conversionSectionIndex = 0;
				List<Object> sectionContent = new ArrayList<Object>();
		// the continuous sections merged into the wrapper being built
		List<MergedPart> columnParts = new ArrayList<MergedPart>();
		// Now go through the document content,
		
		int sectPrIndex = 0; // includes continuous ones
		List<Object> bodyContent = document.getBody().getContent();
		org.docx4j.model.PropertyResolver propertyResolver = null;
		try {
			propertyResolver = wmlPackage.getMainDocumentPart().getPropertyResolver();
		} catch (Docx4JException e) {
			log.warn("no property resolver; a style's w:pageBreakBefore will not be seen: " + e.getMessage());
		}
		// whether the section the next sectPr ends began a page of its own although
		// continuous (startsPage), so that its own headers and footers apply to it
		boolean thisSectionStartsPage = false;
		for (int bodyIndex = 0; bodyIndex < bodyContent.size(); bodyIndex++) {
			Object o = bodyContent.get(bodyIndex);
			
			if (o instanceof org.docx4j.wml.P) {
				
				if (((org.docx4j.wml.P)o).getPPr() != null ) {
					
					org.docx4j.wml.PPr ppr = ((org.docx4j.wml.P)o).getPPr();
					if (ppr.getSectPr()!=null) {

						/* If the *following* section is continuous, 
						 * don't add *this* section, because we want our
						 * sectionWrapper to surround the content preceding
						 * both sectPr.
						 * 
						 * When we do eventually create that section wrapper,
						 * it must use the header/footer settings from 
						 * *this* section.
						 * 
						 * There is a special case to consider:
						 *  
						        <w:sectPr>
						          <w:type w:val="continuous"/>
						          <w:pgSz <---- different values from previous sectPr
						 *
						 * In this case, Word will render a page break,
						 * but still show it as continuous.
						 *
						 * A page-sequence has one page master, so the two parts cannot
						 * be merged: this section ends here and keeps its own page size,
						 * which is what Word starts a page for.  See insertPageBreak.
						 * The following section then owns the page it starts, and takes
						 * its own headers and footers there (followingStartsPage), as
						 * Word does: until 17.3.1 it kept this section's.
						 */

						boolean ignoreThisSection = false;
						boolean followingStartsPage = false;
						SectPr followingSectPr = sectPrs.get(++sectPrIndex);
						if ( followingSectPr.getType()!=null
								     && followingSectPr.getType().getVal().equals("continuous")) {

							if (insertPageBreak(ppr.getSectPr().getPgSz(), followingSectPr.getPgSz())) {
								log.info("following sectPr is continuous but changes the page size or orientation; Word starts a page, so this section is not merged into it");
								followingStartsPage = true;
							} else if (startsPage(bodyIndex + 1 < bodyContent.size() ? bodyContent.get(bodyIndex + 1) : null,
									propertyResolver)) {
								log.info("following sectPr is continuous but its first paragraph breaks the page; Word starts a page there anyway, so this section is not merged into it");
								followingStartsPage = true;
							} else {
								log.info("following sectPr is continuous; this section wrapper must include its contents ");
								ignoreThisSection = true;
							}

						}


						if (ignoreThisSection) {
							// In case there are some headers/footers that apply to both this content and the 
							// content before the continuous sectPr,
							// or that need to get inherited by the section after the continuous sectPr 
							previousHF = new HeaderFooterPolicy(ppr.getSectPr(), previousHF, rels, evenAndOddHeaders,
									thisSectionStartsPage);
							thisSectionStartsPage = followingStartsPage;
							// Each part's own headers and footers - its own references, the rest
							// inherited from the part before - are what Word shows on the pages the
							// part owns (CR-031 D3); the run's first part's are the page-sequence's.
							// @since 17.3.1
							partHF = columnParts.isEmpty() ? previousHF
									: new HeaderFooterPolicy(ppr.getSectPr(), partHF, rels, evenAndOddHeaders, true);

							
							// (a continuous break which changes the page size is not merged,
							// so the parts merged here all share one page size)
							// Word gives the section break mark no line of its own where the
							// paragraph carrying it is otherwise empty; keep the paragraph
							// only where it has content or where it is all this section has.
							boolean drop = !sectionContent.isEmpty()
									&& rendersNothing((org.docx4j.wml.P)o);
							// this section's content (up to and including this paragraph) is
							// one part of the merged page-sequence, with its own column
							// count and page margins
							java.math.BigInteger[] marks = drop
									? droppedMarks((org.docx4j.wml.P)o, lastParagraph(sectionContent),
											bodyIndex + 1 < bodyContent.size() ? XmlUtils.unwrap(bodyContent.get(bodyIndex + 1)) : null, propertyResolver)
									: new java.math.BigInteger[] { null, null };
							columnParts.add(new MergedPart(ppr.getSectPr(), sectionContent.size() + (drop ? 0 : 1), partHF, marks[0], marks[1]));
							//ppr.setSectPr(null); // Don't do this, since we have to process the docx (inc sectPrs) multiple times for a single PDF output
							if (drop) continue;

												} else {
							// The paragraph carrying the sectPr is the last paragraph of the
							// section it ends (in Word its mark is where the section break
							// shows), so it belongs in this section's content.  Until 17.0.5
							// it was added to the next section's, where it rendered as an
							// empty first line at the top of the new section's first page.
							// Word gives it no line at all when it is empty (the break mark
							// is all it is), and the empty block otherwise ends the flow -
							// and where it does not fit, starts a page of its own carrying
							// only the running header.
							java.math.BigInteger droppedMarkAfter = null;
							if (sectionContent.isEmpty() || !rendersNothing((org.docx4j.wml.P)o)
									|| closesAlignedTable(ppr.getSectPr(), sectionContent)) {
								sectionContent.add(o);
							} else {
								droppedMarkAfter = spaceAfter((org.docx4j.wml.P)o, propertyResolver);
								/* HTML auto spacing after is 14pt against the next section's first space-before, as
								 * a rendered last paragraph's is (round dx17-i705-w3: a section's first paragraph
								 * with auto spacing before at the page's top after one; not measured for a mark that
								 * is not rendered).  Without it the fixups read the paragraph before the mark.
								 * @since 17.3.8 */
								if (droppedMarkAfter == null && autoSpaceAfter((org.docx4j.wml.P)o, propertyResolver)) {
									droppedMarkAfter = java.math.BigInteger.valueOf(280);
								}
							}
							int[] weights = partWeights(sectionContent, columnParts);
							Merged merged = spanColumnParts(sectionContent, columnParts, ppr.getSectPr(),
									columnParts.isEmpty() ? null
											: new HeaderFooterPolicy(ppr.getSectPr(), partHF, rels, evenAndOddHeaders, true),
									rightMarginParts, borderParts);
							currentSectionWrapper = createSectionWrapper(
									ppr.getSectPr(), previousHF, rels, evenAndOddHeaders,
									++conversionSectionIndex, sectionContent, dummyPageNumbering,
									thisSectionStartsPage);
							thisSectionStartsPage = followingStartsPage;
							currentSectionWrapper.setDroppedMarkSpaceAfter(droppedMarkAfter);
							usePartPageNumbering(currentSectionWrapper, columnParts);
							useWinningPartCols(currentSectionWrapper, columnParts, ppr.getSectPr(), merged.cols, weights);
							if (merged.cols != colsNum(ppr.getSectPr())) {
								currentSectionWrapper.getPageDimensions().setColsNum(merged.cols);
							}
							usePartMargins(currentSectionWrapper, merged.marginRef, merged.verticalMarginRef);
							currentSectionWrapper.setPartVerticalMargins(merged.partMasters);
							currentSectionWrapper.setPartHeaderFooterPolicies(merged.partHFs);
							currentSectionWrapper.setPartSectPrs(merged.partSectPrs);
							currentSectionWrapper.setFirstPartSectPr(merged.verticalMarginRef);
							currentSectionWrapper.setPartPageStarts(merged.partStarts);
							conversionSections.add(currentSectionWrapper);
							previousHF = currentSectionWrapper.getHeaderFooterPolicy();
							sectionContent = new ArrayList<Object>();
							columnParts = new ArrayList<MergedPart>();
							partHF = null;
							continue;
						}
					}
				}				
			} 
			sectionContent.add(o);
//			System.out.println(XmlUtils.marshaltoString(o, true));
		}
		
		/* Section wrapper for the document level sectPr, containing remaining content.
		 *
		 * Since 17.0.5 the paragraph carrying a sectPr belongs to the section it ends,
		 * so where the last paragraph of the body carries one, this last section has no
		 * content of its own.  Word renders nothing for it; an fo:flow with no block in
		 * it is invalid FO, and the export failed.
		 */
		if (sectionContent.isEmpty() && !conversionSections.isEmpty()) {
			log.debug("the document level sectPr has no content; nothing to render for it");
			return conversionSections;
		}

		int[] weights = partWeights(sectionContent, columnParts);
		Merged merged = spanColumnParts(sectionContent, columnParts, document.getBody().getSectPr(),
				columnParts.isEmpty() ? null
						: new HeaderFooterPolicy(document.getBody().getSectPr(), partHF, rels, evenAndOddHeaders, true),
				rightMarginParts, borderParts);
		currentSectionWrapper = createSectionWrapper(
				document.getBody().getSectPr(), previousHF, rels, evenAndOddHeaders,
				++conversionSectionIndex, sectionContent, dummyPageNumbering, thisSectionStartsPage);
		usePartPageNumbering(currentSectionWrapper, columnParts);
		useWinningPartCols(currentSectionWrapper, columnParts, document.getBody().getSectPr(), merged.cols, weights);
		if (merged.cols != colsNum(document.getBody().getSectPr())) {
			currentSectionWrapper.getPageDimensions().setColsNum(merged.cols);
		}
		usePartMargins(currentSectionWrapper, merged.marginRef, merged.verticalMarginRef);
		currentSectionWrapper.setPartVerticalMargins(merged.partMasters);
		currentSectionWrapper.setPartHeaderFooterPolicies(merged.partHFs);
		currentSectionWrapper.setPartSectPrs(merged.partSectPrs);
		currentSectionWrapper.setFirstPartSectPr(merged.verticalMarginRef);
		currentSectionWrapper.setPartPageStarts(merged.partStarts);
		conversionSections.add(currentSectionWrapper);
		return conversionSections;
	}

	/** Tag of the container the FO exporter renders as a block spanning all columns. @since 17.0.5 */
	public static final String TAG_SPAN_ALL = "XSLT_Cols";

	/** Tag of the container the FO exporter renders with start-indent/end-indent, so
	 *  that a merged continuous section keeps its own page margins.  The value is
	 *  <code>XSLT_Ind=start,end</code> in twips, relative to the page-sequence's own
	 *  margins.  @since 17.0.5 */
	public static final String TAG_INDENT = "XSLT_Ind";

	/** Tag of the container around a merged continuous section at which the page-sequence's
	 *  vertical margins, or its headers and footers, change: <code>XSLT_Part=m</code>, m being
	 *  the number (from 1) of the part whose top and bottom margins, header and footer
	 *  distances and own headers and footers its pages take
	 *  ({@link ConversionSectionWrapper#getPartVerticalMargins()},
	 *  {@link ConversionSectionWrapper#getPartHeaderFooterPolicies()}).  The FO exporter renders
	 *  its content as it stands, marking it for the page masters it chooses by content
	 *  (CR-031 phase 2).  @since 17.3.1 */
	public static final String TAG_PART = "XSLT_Part";

	/** One of the continuous sections merged into a single page-sequence. @since 17.0.5 */
	private static class MergedPart {
		final SectPr sectPr;
		/** end index (exclusive) of this part's content */
		final int end;
		/** the part's own headers and footers (CR-031 phase 3).  @since 17.3.1 */
		final HeaderFooterPolicy hf;
		/** The space-before and space-after, in twips, of the empty paragraph carrying this part's
		 *  break, which is dropped (null where the paragraph is kept, or its spacing automatic): Word
		 *  still spaces the part's last paragraph and the next part's first one by them (the
		 *  span-boundary probe, 2026-10-30).  @since 17.3.5 */
		final java.math.BigInteger markBefore, markAfter;
		MergedPart(SectPr sectPr, int end, HeaderFooterPolicy hf) {
			this(sectPr, end, hf, null, null);
		}
		MergedPart(SectPr sectPr, int end, HeaderFooterPolicy hf, java.math.BigInteger markBefore, java.math.BigInteger markAfter) {
			this.sectPr = sectPr;
			this.end = end;
			this.hf = hf;
			this.markBefore = markBefore;
			this.markAfter = markAfter;
		}
		/** The tag suffix carrying the dropped paragraph's spacing, "" where there is none. */
		String markTag() {
			return markBefore == null && markAfter == null ? "" : ";mark=" + (markBefore == null ? 0 : markBefore) + "," + (markAfter == null ? 0 : markAfter);
		}
	}

	private static int colsNum(SectPr sectPr) {
		if (sectPr == null || sectPr.getCols() == null || sectPr.getCols().getNum() == null) return 1;
		return Math.max(1, sectPr.getCols().getNum().intValue());
	}

	private static int marginLeft(SectPr sectPr) {
		if (sectPr == null || sectPr.getPgMar() == null || sectPr.getPgMar().getLeft() == null) return -1;
		return sectPr.getPgMar().getLeft().intValue();
	}

	private static int marginRight(SectPr sectPr) {
		if (sectPr == null || sectPr.getPgMar() == null || sectPr.getPgMar().getRight() == null) return -1;
		return sectPr.getPgMar().getRight().intValue();
	}

	/**
	 * True where Word gives the paragraph no line of its own: it carries a
	 * section break mark and nothing else.  Bookmarks, comment/permission range
	 * markers, proofing marks and runs with no content render nothing, so they
	 * do not make the paragraph non-empty.
	 *
	 * @since 17.0.5
	 */
	/**
	 * Where a <b>vertically aligned</b> section's content ends with a table, the empty
	 * paragraph the table must be followed by is part of what Word aligns, even though
	 * all it carries is the section break.
	 *
	 * <p>Measured on {@code section-valign-bottom}, whose three table sections Word
	 * closes 15.7pt higher than docx4j did (7.9pt, half of it, for the centred one) -
	 * one line of the paragraph after the table.  Everywhere else Word gives that
	 * paragraph no line at all, so it is dropped as before: adding it at the end of an
	 * unaligned flow only pushes the flow's last line off the page.</p>
	 *
	 * @since 17.1.0
	 */
	private static boolean closesAlignedTable(SectPr sectPr, List<Object> sectionContent) {
		if (sectPr == null || sectPr.getVAlign() == null || sectPr.getVAlign().getVal() == null) return false;
		org.docx4j.wml.STVerticalJc vAlign = sectPr.getVAlign().getVal();
		if (vAlign == org.docx4j.wml.STVerticalJc.TOP) return false;
		if (sectionContent.isEmpty()) return false;
		return XmlUtils.unwrap(sectionContent.get(sectionContent.size() - 1)) instanceof org.docx4j.wml.Tbl;
	}

	/**
	 * The effective w:spacing/@w:after of a paragraph, in twips: 0 where none is stated
	 * anywhere, null where it is automatic or cannot be resolved.  For the empty paragraph
	 * carrying a section break, which is not rendered: the next section's first paragraph
	 * reduces its space-before by it at the top of the page (measured, corpus document 13383:
	 * a section ending in an empty Normal paragraph (after 0) after BodyText (after 6), its
	 * next heading (before 12) at 12 in Word, where docx4j, reading the BodyText, gave 6; and
	 * an empty BodyText one after a table, 6 in Word, 12 in docx4j).  @since 17.3.1
	 */
	/**
	 * The space-before and space-after the dropped break paragraph still puts between its neighbours
	 * (MergedPart.markBefore/After): its effective values, each 0 where Word's contextual spacing
	 * suppresses it, that is where the paragraph and that neighbour share a style and either has
	 * w:contextualSpacing. Measured on corpus document 10308 (an empty ListParagraph carrying the break
	 * before a ListParagraph list): Word's gap there is the 8pt of the paragraph before, not 16.
	 * @since 17.3.5
	 */
	private static java.math.BigInteger[] droppedMarks(org.docx4j.wml.P dropped, org.docx4j.wml.P previous, Object next,
			org.docx4j.model.PropertyResolver resolver) {
		java.math.BigInteger before = spaceBefore(dropped, resolver);
		java.math.BigInteger after = spaceAfter(dropped, resolver);
		if (previous != null && contextual(dropped, previous, resolver)) before = java.math.BigInteger.ZERO;
		if (next instanceof org.docx4j.wml.P && contextual(dropped, (org.docx4j.wml.P) next, resolver)) after = java.math.BigInteger.ZERO;
		return new java.math.BigInteger[] { before, after };
	}
	/** The last paragraph of the content, or null. */
	private static org.docx4j.wml.P lastParagraph(List<Object> content) {
		for (int i = content.size() - 1; i >= 0; i--) {
			Object u = XmlUtils.unwrap(content.get(i));
			if (u instanceof org.docx4j.wml.P) return (org.docx4j.wml.P) u;
			if (!(u instanceof org.docx4j.wml.CTMarkupRange)) return null;
		}
		return null;
	}
	/** Whether Word's contextual spacing applies between the two: the same paragraph style, and
	 *  w:contextualSpacing effective on either. */
	private static boolean contextual(org.docx4j.wml.P a, org.docx4j.wml.P b, org.docx4j.model.PropertyResolver resolver) {
		if (resolver == null) return false;
		String sa = a.getPPr() == null || a.getPPr().getPStyle() == null ? null : a.getPPr().getPStyle().getVal();
		String sb = b.getPPr() == null || b.getPPr().getPStyle() == null ? null : b.getPPr().getPStyle().getVal();
		if (sa == null ? sb != null : !sa.equals(sb)) return false;
		try {
			for (org.docx4j.wml.P p : new org.docx4j.wml.P[] { a, b }) {
				org.docx4j.wml.PPr e = resolver.getEffectivePPr(p.getPPr());
				if (e != null && e.getContextualSpacing() != null && e.getContextualSpacing().isVal()) return true;
			}
		} catch (Exception ex) {
			return false;
		}
		return false;
	}
	/** The effective space-before of the paragraph, as {@link #spaceAfter}.  @since 17.3.5 */
	private static java.math.BigInteger spaceBefore(org.docx4j.wml.P p, org.docx4j.model.PropertyResolver resolver) {
		if (resolver == null) return null;
		try {
			org.docx4j.wml.PPr effective = resolver.getEffectivePPr(p.getPPr());
			if (effective == null || effective.getSpacing() == null) return java.math.BigInteger.ZERO;
			if (Boolean.TRUE.equals(effective.getSpacing().isBeforeAutospacing())) return null;
			java.math.BigInteger before = effective.getSpacing().getBefore();
			return before == null ? java.math.BigInteger.ZERO : before;
		} catch (Exception e) {
			return null;
		}
	}
	/** Whether the paragraph's space-after is HTML auto spacing (w:afterAutospacing).  @since 17.3.8 */
	private static boolean autoSpaceAfter(org.docx4j.wml.P p, org.docx4j.model.PropertyResolver resolver) {
		if (resolver == null) return false;
		try {
			org.docx4j.wml.PPr effective = resolver.getEffectivePPr(p.getPPr());
			return effective != null && effective.getSpacing() != null
					&& Boolean.TRUE.equals(effective.getSpacing().isAfterAutospacing());
		} catch (Exception e) {
			return false;
		}
	}

	private static java.math.BigInteger spaceAfter(org.docx4j.wml.P p, org.docx4j.model.PropertyResolver resolver) {
		if (resolver == null) return null;
		try {
			org.docx4j.wml.PPr effective = resolver.getEffectivePPr(p.getPPr());
			if (effective == null || effective.getSpacing() == null) return java.math.BigInteger.ZERO;
			if (Boolean.TRUE.equals(effective.getSpacing().isAfterAutospacing())) return null; // null when absent (CR-059)
			java.math.BigInteger after = effective.getSpacing().getAfter();
			return after == null ? java.math.BigInteger.ZERO : after;
		} catch (Exception e) {
			return null;
		}
	}

	private static boolean rendersNothing(org.docx4j.wml.P p) {
		if (p.getContent() == null) return true;
		for (Object child : p.getContent()) {
			Object o = XmlUtils.unwrap(child);
			if (o instanceof org.docx4j.wml.ProofErr
					|| o instanceof org.docx4j.wml.CTBookmark
					|| o instanceof org.docx4j.wml.CTMarkupRange
					|| o instanceof org.docx4j.wml.CTPerm) {
				continue;
			}
			if (o instanceof org.docx4j.wml.R) {
				for (Object rChild : ((org.docx4j.wml.R)o).getContent()) {
					Object r = XmlUtils.unwrap(rChild);
					if (r instanceof org.docx4j.wml.RPr
							|| r instanceof org.docx4j.wml.R.LastRenderedPageBreak) {
						continue;
					}
					return false;
				}
				continue;
			}
			return false;
		}
		return true;
	}

	/**
	 * A page-sequence made of several merged continuous sections takes its column
	 * count from the part that has the most columns (spanColumnParts), but the
	 * wrapper itself was built from the sectPr that ends the sequence - so until
	 * 17.0.5 the column gap came from that last section, which in the common case
	 * (columns, then one column again) is the one with no columns at all.  The gap
	 * and the count must come from the same section, so copy that part's whole
	 * w:cols across.
	 *
	 * <p>Where several parts have that count they may still differ in their gap, which
	 * the page master can carry only once: since 17.2.0 the <b>gap with the most text
	 * across the parts sharing it</b> supplies it, since that is where most of the lines
	 * are laid out.  It used to be the sequence's own section if it had the count, else
	 * the first part that did.  Measured on a mode-15 document whose two-column
	 * training text ({@code w:cols w:num="2" w:space="284"}) is followed, in the same
	 * page-sequence, by a five-line two-column section at {@code w:space="708"}: the
	 * master took 35.4pt, the columns came out 244pt instead of Word's 255, and the text
	 * overflowed onto extra pages (4 of Word's 7 matched).  Summed over the parts, not
	 * the single largest: a six-page document alternating ten short two-column parts at
	 * {@code w:space="146"} with two longer ones at 428 lost 0.26 of line parity to the
	 * largest part's gap, and is right on the summed one.</p>
	 *
	 * @param lastSectPr the sectPr that ends the page-sequence
	 * @param cols the column count the wrapper will use
	 * @param weights the text length of each part, the sequence's own last
	 *        ({@link #partWeights})
	 * @since 17.0.5
	 */
	private static void useWinningPartCols(ConversionSectionWrapper wrapper, List<MergedPart> columnParts,
			SectPr lastSectPr, int cols, int[] weights) {
		if (wrapper == null || columnParts.isEmpty() || cols < 2) return;
		java.util.Map<String, Integer> weightByGap = new java.util.LinkedHashMap<String, Integer>();
		java.util.Map<String, SectPr> firstWithGap = new java.util.HashMap<String, SectPr>();
		for (int i = 0; i <= columnParts.size(); i++) {
			SectPr sectPr = (i < columnParts.size() ? columnParts.get(i).sectPr : lastSectPr);
			if (sectPr == null || colsNum(sectPr) != cols || sectPr.getCols() == null) continue;
			String gap = gapKey(sectPr.getCols());
			weightByGap.merge(gap, weights[i], Integer::sum);
			firstWithGap.putIfAbsent(gap, sectPr);
		}
		SectPr winner = null;
		int best = -1;
		for (java.util.Map.Entry<String, Integer> e : weightByGap.entrySet()) {
			if (e.getValue() > best) { // ties: the earliest part
				best = e.getValue();
				winner = firstWithGap.get(e.getKey());
			}
		}
		if (winner == null || winner == lastSectPr) return; // the wrapper's own w:cols already won
		wrapper.getPageDimensions().setCols(winner.getCols());
	}

	/** What tells one w:cols' gap from another's: the equal-columns space, or the
	 *  columns' own widths and spaces where w:col children declare them. */
	private static String gapKey(org.docx4j.wml.CTColumns cols) {
		if (cols.getCol() != null && !cols.getCol().isEmpty()) {
			StringBuilder sb = new StringBuilder();
			for (org.docx4j.wml.CTColumn col : cols.getCol()) {
				sb.append(col.getW()).append('/').append(col.getSpace()).append(';');
			}
			return sb.toString();
		}
		return String.valueOf(cols.getSpace());
	}

	/** The text length of each merged part, the sequence's own part last: the weight
	 *  {@link #useWinningPartCols} settles a column-gap tie by.  Taken before
	 *  spanColumnParts wraps the parts, whose ends index the unwrapped content.
	 *  @since 17.2.0 */
	private static int[] partWeights(List<Object> content, List<MergedPart> columnParts) {
		int[] weights = new int[columnParts.size() + 1];
		int start = 0;
		for (int i = 0; i < columnParts.size(); i++) {
			int end = Math.max(start, Math.min(columnParts.get(i).end, content.size()));
			weights[i] = textLength(content.subList(start, end));
			start = end;
		}
		weights[columnParts.size()] = textLength(content.subList(start, content.size()));
		return weights;
	}

	private static int textLength(List<Object> content) {
		int n = 0;
		for (Object o : content) {
			o = XmlUtils.unwrap(o);
			if (o instanceof org.docx4j.wml.Text) {
				String v = ((org.docx4j.wml.Text) o).getValue();
				n += (v == null ? 0 : v.length());
			} else if (o instanceof org.docx4j.wml.SdtElement) {
				org.docx4j.wml.SdtElement sdt = (org.docx4j.wml.SdtElement) o;
				if (sdt.getSdtContent() != null) n += textLength(sdt.getSdtContent().getContent());
			} else if (o instanceof ContentAccessor) {
				n += textLength(((ContentAccessor) o).getContent());
			}
		}
		return n;
	}

	/**
	 * A page-sequence made of merged continuous sections is built on the sectPr which
	 * ends it, so its page numbering was that last part's: a section restarting the
	 * numbering ({@code w:pgNumType/@w:start}) which then ran into a continuous section
	 * lost the restart, and its folios continued from the section before.  The sequence
	 * starts with its first part, so the start and the format come from the first of its
	 * parts to declare them; the wrapper's own, which is the last, still supplies
	 * whatever no earlier part did.
	 *
	 * @since 17.2.0
	 */
	private static void usePartPageNumbering(ConversionSectionWrapper wrapper, List<MergedPart> columnParts) {
		if (wrapper == null || columnParts.isEmpty() || wrapper.getPageNumberInformation() == null) return;
		PageNumberInformation info = wrapper.getPageNumberInformation();
		boolean startFound = false, formatFound = false;
		for (MergedPart part : columnParts) {
			CTPageNumber pgNumType = (part.sectPr == null ? null : part.sectPr.getPgNumType());
			if (pgNumType == null) continue;
			if (!startFound && pgNumType.getStart() != null) {
				info.setPageStart(pgNumType.getStart().intValue());
				startFound = true;
			}
			if (!formatFound && pgNumType.getFmt() != null) {
				info.setDefaultNumberFormat(pgNumType.getFmt().value());
				formatFound = true;
			}
		}
	}

	/**
	 * Whether Word starts a page at this continuous section break for a reason of the
	 * content's own: the block which opens the next section is a paragraph carrying
	 * {@code w:pageBreakBefore} - its own or its style's - or a table whose first
	 * paragraph does, which Word applies to the table (&#xa7;3.3).  The break is then a
	 * next-page break as far as layout goes, and the section keeps its own page master,
	 * page numbering and headers rather than being merged into the sequence before it
	 * (where its first part would be spanned and indented to approximate them, and its
	 * numbering restart lost).
	 *
	 * <p>Measured on a 179-page mode-12 document whose body section - continuous,
	 * {@code w:pgNumType w:start="1"}, opened by a {@code Heading 1} whose style breaks
	 * before - was merged into the roman-numbered front matter's page-sequence: its
	 * folios ran 7, 8, 9... where Word's run viii, 1, 2..., 179 footer lines.</p>
	 *
	 * <p>A break-only paragraph does not count: Word puts its mark on the page the
	 * section break opens and the break makes another (WordLayoutFixups.
	 * mergePageBreakParagraphs), so merging is what reproduces that.</p>
	 *
	 * @param next the body's block after the paragraph carrying the section break, or null
	 * @since 17.2.0
	 */
	public static boolean startsPage(WordprocessingMLPackage wmlPackage, Object next) {
		org.docx4j.model.PropertyResolver propertyResolver = null;
		try {
			propertyResolver = wmlPackage.getMainDocumentPart().getPropertyResolver();
		} catch (Docx4JException e) {
			log.warn("no property resolver; a style's w:pageBreakBefore will not be seen: " + e.getMessage());
		}
		return startsPage(next, propertyResolver);
	}

	private static boolean startsPage(Object next, org.docx4j.model.PropertyResolver propertyResolver) {
		next = XmlUtils.unwrap(next);
		P p = null;
		if (next instanceof P) {
			p = (P) next;
			if (rendersNothing(p)) return false;
		} else if (next instanceof org.docx4j.wml.Tbl) {
			p = firstParagraph((org.docx4j.wml.Tbl) next);
		}
		if (p == null || p.getPPr() == null) return false;
		PPr pPr = p.getPPr();
		if (propertyResolver != null) {
			try {
				PPr effective = propertyResolver.getEffectivePPr(pPr);
				if (effective != null) pPr = effective;
			} catch (Exception e) {
				log.warn("effective pPr not resolved: " + e.getMessage());
			}
		}
		return pPr.getPageBreakBefore() != null && pPr.getPageBreakBefore().isVal();
	}

	/** The first paragraph of the table's first cell, or null. */
	private static P firstParagraph(org.docx4j.wml.Tbl tbl) {
		for (Object r : tbl.getContent()) {
			r = XmlUtils.unwrap(r);
			if (!(r instanceof org.docx4j.wml.Tr)) continue;
			for (Object c : ((org.docx4j.wml.Tr) r).getContent()) {
				c = XmlUtils.unwrap(c);
				if (!(c instanceof org.docx4j.wml.Tc)) continue;
				for (Object o : ((org.docx4j.wml.Tc) c).getContent()) {
					o = XmlUtils.unwrap(o);
					if (o instanceof P) return (P) o;
				}
				return null;
			}
			return null;
		}
		return null;
	}

	/**
	 * The page masters of a page-sequence made of several continuous sections can
	 * only carry one set of page margins; until 17.0.5 that was the last section's,
	 * applied to all the content before it as well.  Word starts the page with the
	 * first of them, so that is normally what the sequence uses (see
	 * {@link #marginReference}); the other parts carry the difference as indents
	 * (spanColumnParts).
	 *
	 * <p>Only the left and right margins are the reference part's.  The top, bottom,
	 * header and footer distances are always the <b>first</b> part's, because that is the
	 * one Word starts the page with and no part can carry a vertical difference as an
	 * indent - a page master has one before-edge.  Until 17.2.0 the whole w:pgMar came
	 * from the reference, so where {@link #marginReference} chose a multi-column part the
	 * page also took that part's vertical margins: measured (CR-001 batch 43, M53), that
	 * pushed one corpus document's whole first page 14.1pt down the page, away from Word,
	 * for a horizontal change that moved no line at all.  @since 17.2.0</p>
	 *
	 * @param part the section whose left and right w:pgMar the masters take; null leaves
	 *             the wrapper's own
	 * @param verticalPart the section whose top, bottom, header and footer distances they
	 *             take - the first of the merged parts
	 * @since 17.0.5
	 */
	private static void usePartMargins(ConversionSectionWrapper wrapper, SectPr part,
			SectPr verticalPart) {
		if (wrapper == null || part == null || part.getPgMar() == null) return;
		if (marginLeft(part) < 0 || marginRight(part) < 0) return;
		// on a copy of the wrapper's own (which has the values the last section's
		// sectPr, or the defaults, gave it, so nothing that is unset here goes missing)
		SectPr.PgMar pgMar = XmlUtils.deepCopy(wrapper.getPageDimensions().getPgMar());
		pgMar.setLeft(part.getPgMar().getLeft());
		pgMar.setRight(part.getPgMar().getRight());
		SectPr vertical = (verticalPart != null && verticalPart.getPgMar() != null)
				? verticalPart : part;
		if (vertical.getPgMar().getTop() != null) pgMar.setTop(vertical.getPgMar().getTop());
		if (vertical.getPgMar().getBottom() != null) pgMar.setBottom(vertical.getPgMar().getBottom());
		if (vertical.getPgMar().getHeader() != null) pgMar.setHeader(vertical.getPgMar().getHeader());
		if (vertical.getPgMar().getFooter() != null) pgMar.setFooter(vertical.getPgMar().getFooter());
		wrapper.getPageDimensions().setPgMar(pgMar);
		/* The masters now carry the reference part's left and right margins, and every
		 * body part carries its own difference on its blocks - but the running header and
		 * footer are regions of the page master, which no block's indent reaches.  Word
		 * draws them at the margins of the section that owns the page, and the section
		 * that owns most of them is the first, which is also the one Word starts the page
		 * with; so they take the first part's margins wherever the masters did not.
		 * PageDimensions carries the difference to LayoutMasterSetBuilder.  @since 17.2.0 */
		if (vertical != part && marginLeft(vertical) >= 0 && marginRight(vertical) >= 0) {
			wrapper.getPageDimensions().setHeaderFooterIndent(
					marginLeft(vertical) - marginLeft(part), marginRight(vertical) - marginRight(part));
		}
	}

	/** What merging a run of continuous sections into one page-sequence came to.
	 *  @since 17.1.0 */
	private static class Merged {
		/** the column count the page-sequence must use */
		final int cols;
		/** the section whose left and right w:pgMar the page masters take, or null for
		 *  the wrapper's own */
		final SectPr marginRef;
		/** the first of the merged parts, whose vertical w:pgMar the masters take.
		 *  @since 17.2.0 */
		final SectPr verticalMarginRef;
		/** the vertical margins of the parts the page-sequence needs masters for beside its
		 *  own, by part number (partTags).  @since 17.3.1 */
		final java.util.Map<Integer, SectPr.PgMar> partMasters;
		/** the own headers and footers of the parts whose masters need static content of their
		 *  own, by part number (partTags).  @since 17.3.1 */
		final java.util.Map<Integer, HeaderFooterPolicy> partHFs;
		/** the page number each merged part restarts at, by part number, or null where nothing
		 *  is merged.  @since 17.3.1 */
		final java.util.Map<Integer, Integer> partStarts;
		/** the w:sectPr of each part in partMasters, by part number (partTags).  @since 17.3.9 */
		final java.util.Map<Integer, SectPr> partSectPrs;
		Merged(int cols, SectPr marginRef, SectPr verticalMarginRef) {
			this(cols, marginRef, verticalMarginRef, null, null, null, null);
		}
		Merged(int cols, SectPr marginRef, SectPr verticalMarginRef,
				java.util.Map<Integer, SectPr.PgMar> partMasters,
				java.util.Map<Integer, HeaderFooterPolicy> partHFs,
				java.util.Map<Integer, Integer> partStarts,
				java.util.Map<Integer, SectPr> partSectPrs) {
			this.cols = cols;
			this.marginRef = marginRef;
			this.verticalMarginRef = verticalMarginRef;
			this.partMasters = partMasters;
			this.partHFs = partHFs;
			this.partStarts = partStarts;
			this.partSectPrs = partSectPrs;
		}
	}

	/**
	 * Which of the merged sections' left and right w:pgMar the page-sequence is built on.
	 *
	 * <p>Word starts the page with the <b>first</b> of them, and 17.0.5 used that, the
	 * other parts carrying the difference as indents - which puts every line where Word
	 * puts it, because a part's measure is the region body less its own indents whatever
	 * the region body is.  The region body still bounds one thing the indents cannot
	 * move: the <b>columns</b>. So where the sequence has a multi-column part, the page
	 * masters take that part's left and right margins instead.  Measured: a certificate
	 * whose section 1 has
	 * 152/186pt margins and one column, and whose continuous section 2 has 51/45pt margins
	 * and two columns of 157 + 24 + 318pt, needs a 499pt region body for those columns;
	 * built on section 1 it was 257pt and the two columns came out 116.5pt wide, with the
	 * blocks' negative end-indents letting the text overflow them.</p>
	 *
	 * <p>Until 17.2.0 that only applied where the multi-column part's text column was the
	 * <em>wider</em> of the two, and a narrower one was just as wrong: measured on a corpus
	 * document (CR-001 batch 43, M53) whose section 1 is one column at 72pt margins and
	 * whose continuous section 2 is two columns at 85.05pt, the masters were built on
	 * section 1's 72pt, so FOP divided a 468pt region into two 216pt columns where Word
	 * divides its own 441.9pt region into two of <b>202.95</b>.  The indents then take
	 * their 13.05pt off <em>each column</em> rather than once off the page: column 2
	 * opened at x=337.1 against Word's 324.1, on a 187.7pt measure, and every line of the
	 * two-column run re-wrapped.  Built on the two-column part, column 2 opens at
	 * <b>324.0</b> on a 202.6pt measure and the document gains 19 matched lines.  The
	 * single-column parts carry a negative indent in that direction, which widens their
	 * measure back past the region body, and that is what Word draws.</p>
	 *
	 * <p>This is the reference for the <b>left and right</b> margins only; see
	 * {@link #usePartMargins} for the vertical ones, which stay the first part's.  The one
	 * thing the parts' indents cannot reach is the running header and footer, which are
	 * regions of the page master: measured on a document whose two-column part has a
	 * 19.3pt right margin against the first section's 23.8pt, its right-aligned page
	 * number moved from Word's x=559.0..571.5 to 563.5..576.0 and cost 5 of that
	 * document's 567 matched lines.</p>
	 *
	 * @since 17.1.0
	 */
	private static SectPr marginReference(List<SectPr> sectPrs, int[] cols, int max) {
		SectPr first = sectPrs.get(0);
		if (max < 2 || marginLeft(first) < 0 || marginRight(first) < 0) return first;
		SectPr widest = null;
		for (int i = 0; i < sectPrs.size(); i++) {
			SectPr sp = sectPrs.get(i);
			if (cols[i] != max || marginLeft(sp) < 0 || marginRight(sp) < 0) continue;
			if (widest == null
					|| marginLeft(sp) + marginRight(sp) < marginLeft(widest) + marginRight(widest)) {
				widest = sp;
			}
		}
		return widest == null ? first : widest;
	}

	/**
	 * A page-sequence cannot change its column count or its page margins mid-page,
	 * but a block in it can span all its columns, and can be indented.  So when
	 * continuous sections were merged into one wrapper, the page-sequence takes the
	 * largest column count and the first section's margins, and each part that
	 * differs is wrapped in a container the FO exporter renders accordingly:
	 * <ul>
	 * <li>fewer columns (tag XSLT_Cols=n): fo:block span="all"; FOP balances the
	 * columns before it, as Word does at a continuous break.  Word's common case
	 * (1 column, then a 2-column stretch, then 1 column again) comes out right; a
	 * 2-column part under a 3-column count is spanned too (an approximation).</li>
	 * <li>other page margins (tag XSLT_Ind=start,end in twips): the difference is
	 * added to the indents of the part's own paragraphs and tables (both pathways,
	 * XsltFOFunctions.shiftIndents).  No container is written: a block-container in a
	 * multi-column flow makes FOP throw when it balances the columns.</li>
	 * </ul>
	 * Sections that agree in both are left alone.
	 *
	 * <p>Since 17.1.0 a part whose w:cols declares columns of different widths becomes a
	 * one-row table instead ({@link UnequalColumns}), and so counts as one column here;
	 * and the margins the masters take are {@link #marginReference}'s rather than always
	 * the first part's.</p>
	 *
	 * @param columnParts the merged parts, in order
	 * @param lastSectPr the sectPr that ends the page-sequence (the last part)
	 * @return the column count the wrapper should use
	 * @since 17.0.5
	 */
	/** @param lastHF the last part's own headers and footers, or null where nothing is merged
	 *  @param rightMarginParts see {@link #process(WordprocessingMLPackage, boolean, boolean, boolean)}
	 *  @param borderParts see {@link #process(WordprocessingMLPackage, boolean, boolean, boolean, boolean)} */
	private static Merged spanColumnParts(List<Object> content, List<MergedPart> columnParts, SectPr lastSectPr,
			HeaderFooterPolicy lastHF, boolean rightMarginParts, boolean borderParts) {

		// the parts of the page-sequence, in order, each with its own sectPr
		List<List<Object>> parts = new ArrayList<List<Object>>();
		List<SectPr> sectPrs = new ArrayList<SectPr>();
		List<HeaderFooterPolicy> hfs = new ArrayList<HeaderFooterPolicy>();
		int start = 0;
		List<String> markTags = new ArrayList<String>();
		for (MergedPart part : columnParts) {
			int end = Math.min(part.end, content.size());
			parts.add(new ArrayList<Object>(content.subList(start, end)));
			sectPrs.add(part.sectPr);
			hfs.add(part.hf);
			markTags.add(part.markTag());
			start = end;
		}
		parts.add(new ArrayList<Object>(content.subList(start, content.size())));
		sectPrs.add(lastSectPr);
		hfs.add(lastHF);
		markTags.add("");

		// a stretch of unequal columns becomes a one-row table, and so one column
		int[] cols = new int[parts.size()];
		boolean asTables = false;
		boolean split = false;
		for (int i = 0; i < parts.size(); i++) {
			cols[i] = colsNum(sectPrs.get(i));
			List<Object> table = UnequalColumns.asOneRowTable(parts.get(i), sectPrs.get(i));
			if (table != null) {
				parts.set(i, table);
				cols[i] = 1;
				asTables = true;
			} else if (cols[i] > 1) {
				// equal columns: the region body lays them out, and a w:br w:type="column"
				// divides the paragraph it is in (§7.3).  @since 17.1.0
				split |= ColumnBreaks.split(parts.get(i));
			}
		}
		int max = 1;
		for (int c : cols) max = Math.max(max, c);

		if (columnParts.isEmpty()) {
			if (asTables || split) {
				content.clear();
				content.addAll(parts.get(0));
			}
			return new Merged(max, null, null);
		}

		SectPr ref = marginReference(sectPrs, cols, max);
		int refLeft = marginLeft(ref), refRight = marginRight(ref);
		boolean sameMargins = true;
		for (SectPr sectPr : sectPrs) {
			if (marginLeft(sectPr) != refLeft || marginRight(sectPr) != refRight) sameMargins = false;
		}
		if (refLeft < 0 || refRight < 0) sameMargins = true; // nothing to compare against

		boolean uniformCols = true;
		for (int c : cols) if (c != max) uniformCols = false;
		/* Word gives a page the vertical margins of the section owning its first line (CR-031
		 * D1), which one page master cannot: each part at which they change is tagged with
		 * the part whose margins its pages take, so that the FO exporter can give those pages
		 * masters of their own.  @since 17.3.1 */
		java.util.Map<Integer, SectPr.PgMar> partMasters = new java.util.LinkedHashMap<Integer, SectPr.PgMar>();
		java.util.Map<Integer, HeaderFooterPolicy> partHFs = new java.util.LinkedHashMap<Integer, HeaderFooterPolicy>();
		java.util.Map<Integer, SectPr> partSectPrs = new java.util.LinkedHashMap<Integer, SectPr>();
		String[] partTags = partTags(sectPrs, hfs, partMasters, partHFs, partSectPrs, rightMarginParts, borderParts);
		java.util.Map<Integer, Integer> partStarts = new java.util.LinkedHashMap<Integer, Integer>();
		for (int i = 0; i < sectPrs.size(); i++) {
			if (pageStart(sectPrs.get(i)) != null) partStarts.put(i + 1, pageStart(sectPrs.get(i)));
		}
		if (uniformCols && sameMargins && !asTables && !split && partMasters.isEmpty()) {
			return new Merged(max, ref, sectPrs.get(0), partMasters, partHFs, partStarts, partSectPrs);
		}

		List<Object> result = new ArrayList<Object>();
		for (int i = 0; i < parts.size(); i++) {
			addPart(result, parts.get(i), sectPrs.get(i), cols[i], max, sameMargins, refLeft, refRight,
					partTags[i], markTags.get(i));
		}
		content.clear();
		content.addAll(result);
		return new Merged(max, ref, sectPrs.get(0), partMasters, partHFs, partStarts, partSectPrs);
	}

	/**
	 * For each merged part, the {@link #TAG_PART} tag it takes, or null: a part is tagged
	 * where its top or bottom margin, its header or footer distance, or its own headers and
	 * footers (CR-031 phase 3) differ from the part before's, with the first part whose values
	 * and headers are its own.  The w:pgMar of each part named so goes into
	 * {@code partMasters}, and its headers and footers into {@code partHFs} where they are not
	 * the first part's.  The first part is never tagged: its values and headers are the
	 * page-sequence's own (usePartMargins).  With {@code rightMarginParts}, a part whose right
	 * margin differs is tagged too (17.3.9), and with {@code borderParts} a part whose page border differs (CR-101).
	 * Each named part's w:sectPr goes into {@code partSectPrs}.  @since 17.3.1
	 */
	private static String[] partTags(List<SectPr> sectPrs, List<HeaderFooterPolicy> hfs,
			java.util.Map<Integer, SectPr.PgMar> partMasters, java.util.Map<Integer, HeaderFooterPolicy> partHFs,
			java.util.Map<Integer, SectPr> partSectPrs, boolean rightMarginParts, boolean borderParts) {
		String[] tags = new String[sectPrs.size()];
		int current = 0;
		for (int i = 1; i < sectPrs.size(); i++) {
			Integer restart = pageStart(sectPrs.get(i));
			boolean same = samePart(sectPrs, hfs, i, current, rightMarginParts, borderParts);
			if (same && restart == null) continue;
			int m = 0;
			if (same) m = current;
			else while (!samePart(sectPrs, hfs, i, m, rightMarginParts, borderParts)) m++;
			// A part restarting its page numbers is tagged even where its masters are the
			// part before's: the renderer's restart (fork CR-017.2) sits on the part's marker.
			// Its own number keeps two restarting parts in a row apart, and "r" says the tag
			// is there for the restart alone (the FO exporter writes no marker for it where the
			// renderer does not restart).  @since 17.3.1
			tags[i] = TAG_PART + "=" + (m + 1)
					+ (restart == null ? "" : "," + restart + "," + (i + 1) + (same ? ",r" : ""));
			partMasters.put(m + 1, sectPrs.get(m) == null ? null : sectPrs.get(m).getPgMar());
			partSectPrs.put(m + 1, sectPrs.get(m));
			if (!sameHeadersAndFooters(hfs.get(m), hfs.get(0))) partHFs.put(m + 1, hfs.get(m));
			current = m;
		}
		return tags;
	}

	/** Whether parts i and j need the same page masters: their vertical margins and their own
	 *  headers and footers agree, with {@code rightMarginParts} their right margins, and with
	 *  {@code borderParts} their page borders ({@link #pageBorderKey}). */
	private static boolean samePart(List<SectPr> sectPrs, List<HeaderFooterPolicy> hfs, int i, int j,
			boolean rightMarginParts, boolean borderParts) {
		return verticalMargins(sectPrs.get(i)).equals(verticalMargins(sectPrs.get(j)))
				&& sameHeadersAndFooters(hfs.get(i), hfs.get(j))
				&& (!rightMarginParts || marginRight(sectPrs.get(i)) == marginRight(sectPrs.get(j)))
				&& (!borderParts || pageBorderKey(sectPrs.get(i)).equals(pageBorderKey(sectPrs.get(j))));
	}

	/**
	 * A part's page border as one key: "" for none; otherwise its attributes and sides, and, where it is placed from
	 * the text (w:offsetFrom text, the default), the left and right margins it is placed from (CR-101: Word draws a
	 * page's border at the margins of the section owning its first line, round page-borders-cont's wpc04).
	 * @since 17.3.9
	 */
	static String pageBorderKey(SectPr sectPr) {
		if (sectPr == null || sectPr.getPgBorders() == null) return "";
		SectPr.PgBorders b = sectPr.getPgBorders();
		StringBuilder key = new StringBuilder();
		boolean any = false;
		for (org.docx4j.wml.CTBorder side : new org.docx4j.wml.CTBorder[] { b.getTop(), b.getLeft(), b.getBottom(),
				b.getRight() }) {
			if (side == null || side.getVal() == null || side.getVal() == org.docx4j.wml.STBorder.NONE
					|| side.getVal() == org.docx4j.wml.STBorder.NIL) {
				key.append("-;");
				continue;
			}
			any = true;
			key.append(side.getVal()).append(',').append(side.getSz()).append(',').append(side.getSpace()).append(',')
					.append(side.getColor()).append(',').append(side.isShadow()).append(',').append(side.isFrame())
					.append(';');
		}
		if (!any) return "";
		key.append(b.getOffsetFrom()).append(',').append(b.getDisplay()).append(',').append(b.getZOrder());
		if (b.getOffsetFrom() != org.docx4j.wml.STPageBorderOffset.PAGE) {
			key.append(',').append(marginLeft(sectPr)).append(',').append(marginRight(sectPr));
		}
		return key.toString();
	}

	/** Whether two parts show the same header and footer parts on each kind of page (the
	 *  first page counting only where it is active, w:titlePg). */
	private static boolean sameHeadersAndFooters(HeaderFooterPolicy a, HeaderFooterPolicy b) {
		if (a == b) return true;
		if (a == null || b == null) return false;
		return a.getFirstHeader() == b.getFirstHeader() && a.getDefaultHeader() == b.getDefaultHeader()
				&& a.getEvenHeader() == b.getEvenHeader() && a.getFirstFooter() == b.getFirstFooter()
				&& a.getDefaultFooter() == b.getDefaultFooter() && a.getEvenFooter() == b.getEvenFooter();
	}

	/** The page number a part restarts at (w:pgNumType/@w:start), or null.  @since 17.3.1 */
	private static Integer pageStart(SectPr sectPr) {
		if (sectPr == null || sectPr.getPgNumType() == null || sectPr.getPgNumType().getStart() == null) return null;
		return sectPr.getPgNumType().getStart().intValue();
	}

	/** A part's top and bottom margins and header and footer distances, as one key. */
	private static String verticalMargins(SectPr sectPr) {
		if (sectPr == null || sectPr.getPgMar() == null) return "";
		SectPr.PgMar m = sectPr.getPgMar();
		return m.getTop() + "," + m.getBottom() + "," + m.getHeader() + "," + m.getFooter();
	}

	private static void addPart(List<Object> result, List<Object> part, SectPr sectPr, int partCols,
			int max, boolean sameMargins, int refLeft, int refRight, String partTag, String markTag) {
		if (part.isEmpty()) return;
		List<Object> content = new ArrayList<Object>(part);
		if (!sameMargins
				&& (marginLeft(sectPr) != refLeft || marginRight(sectPr) != refRight)
				&& marginLeft(sectPr) >= 0 && marginRight(sectPr) >= 0) {
			content = wrap(content,
					TAG_INDENT + "=" + (marginLeft(sectPr) - refLeft) + "," + (marginRight(sectPr) - refRight));
		}
		if (partCols < max) {
			// the dropped break paragraph's spacing rides on the tag (";mark=before,after" in twips), for
			// the FO's span="all" block (XsltFOFunctions.spanAllBlock, FOExporterVisitorGenerator) and
			// WordLayoutFixups.retainSpaceAtSpanBoundaries
			content = wrap(content, TAG_SPAN_ALL + "=" + partCols + markTag);
		}
		// outermost, so that the FO it marks is the span="all" block where there is one
		if (partTag != null) {
			content = wrap(content, partTag);
		}
		result.addAll(content);
	}

	/** The content in an SdtBlock carrying this tag (the containers the FO exporter renders). */
	private static List<Object> wrap(List<Object> content, String tagVal) {
		SdtBlock sdt = Context.getWmlObjectFactory().createSdtBlock();
		org.docx4j.wml.SdtPr sdtPr = Context.getWmlObjectFactory().createSdtPr();
		org.docx4j.wml.Tag tag = Context.getWmlObjectFactory().createTag();
		tag.setVal(tagVal);
		sdtPr.setTag(tag);
		sdt.setSdtPr(sdtPr);
		org.docx4j.wml.SdtContentBlock sdtContent = Context.getWmlObjectFactory().createSdtContentBlock();
		sdtContent.getContent().addAll(content);
		sdt.setSdtContent(sdtContent);
		List<Object> wrapped = new ArrayList<Object>();
		wrapped.add(sdt);
		return wrapped;
	}

	/**
	 * Whether Word starts a page at this continuous section break: it does whenever the
	 * break changes the page size or the orientation (&#xa7;7).
	 *
	 * <p>Measured on a 22-page corpus document whose first four {@code w:sectPr} are
	 * {@code w:type="continuous"} and whose first three declare
	 * {@code <w:pgSz w:w="23814" w:h="16840" w:orient="landscape"/>} - A3 landscape -
	 * against a final A4: Word's page 1 is 1190.6 x 841.9pt and its content sits at
	 * x=76.6..396.3.  docx4j merged the whole continuous run onto one page master, on
	 * which the <em>last</em> part's A4 won, so page 1 came out 841.7 x 595.5 and the
	 * content ran to x=881.9 - 40pt past our own page edge, one column overprinting
	 * another.  A page-sequence carries one page master, so such a break now ends the
	 * section rather than merging into it.</p>
	 *
	 * <p>The section after the break owns the page it starts, and takes its own headers
	 * and footers there, as a next-page section does ({@link HeaderFooterPolicy}'s
	 * {@code startsPage}).  Until 17.3.1 it kept the section before's, which this comment
	 * said was what Word keeps: it is not.  Measured on the section-break-paragraph-foot
	 * probe (CR-031 phase 0), whose case B is a continuous section on A4 landscape after
	 * an A4 portrait one, each with its own default header: Word's landscape page carries
	 * the landscape section's ("case B after header"), docx4j's carried the portrait
	 * one's.  It is the rule all three CR-031 probes read: a page takes its headers from
	 * the section which owns its first line.</p>
	 */
	/*
	 * A continuous break which changes only the margins or the header/footer distance is
	 * NOT promoted.  The section-continuous-geometry probe (17.2.0) seemed to show Word
	 * starting a page for a top-margin, bottom-margin and footer-distance change in mode
	 * 15, but its first section's page size differs from the rest by a twip (the
	 * page-size rule above), and its 3-line paragraphs let widow/orphan control account
	 * for the other two; four mode-15 corpus documents whose continuous sections vary
	 * their top and bottom margins on one page (a one-page flyer of eleven sections
	 * among them) went to 9, 3, 4 and 7 pages when it was tried.  A mode-12 letter shows
	 * the page a continuous section begins on keeping the previous section's footer
	 * distance and the next page taking the new one, which one page master cannot
	 * express either way.
	 */
	private static boolean insertPageBreak(PgSz pgSzThis, PgSz pgSzNext) {

		boolean insertPageBreak = false;

		// If the w:pgSz on the two sections differs,
		// then Word inserts a page break (ie doesn't treat it as continuous).
		// If no w:pgSz element is present, then Word defaults
		// (presumably to Legal? TODO CHECK. There is no default setting in the docx).
		// Word always inserts a w:pgSz element?

		
		if (pgSzThis!=null && pgSzNext!=null) {
			
			if (pgSzThis.getH().compareTo(pgSzNext.getH())!=0) {
				insertPageBreak = true;
			}
			if (pgSzThis.getW().compareTo(pgSzNext.getW())!=0) {
				insertPageBreak = true;
			}
			
			// Orientation:default is portrait
			boolean portraitThis = true;
			if (pgSzThis.getOrient()!=null) {
				portraitThis=pgSzThis.getOrient().equals(STPageOrientation.PORTRAIT);
			}
			boolean portraitNext = true;
			if (pgSzNext.getOrient()!=null) {
				portraitNext=pgSzNext.getOrient().equals(STPageOrientation.PORTRAIT);
			}
			if (portraitThis!=portraitNext) {
				insertPageBreak = true;									
			}
			
		}
		// TODO: handle cases where one or both pgSz elements are missing,
		// or H or W is missing.
		// Treat pgSz element missing as Legal size?
		return insertPageBreak;
	}
	
	
	private static void removeContentControls(Document document) {

		// First, remove content controls, 
		// since the P could be in a content control.
		// (It is easier to remove content controls, than
		//  to make the code below TraversalUtil based)
		// RemovalHandler is an XSLT-based way of doing this,
		// but here we avoid introducing a dependency on
		// XSLT (Xalan) for PDF output.
		SdtBlockFinder sbr = new SdtBlockFinder();
		new TraversalUtil(document.getContent(), sbr, org.docx4j.jaxb.McMode.DRAW); // what is drawn (CR-046 phase 3)
		for( int i=sbr.sdtBlocks.size()-1 ; i>=0; i--) {
			// Have to process in reverse order
			// so that parentList is correct for nested sdt
			
			SdtBlock sdtBlock = sbr.sdtBlocks.get(i);
			Object parent = sdtBlock.getParent();
			List<Object> parentList = null;
			if (parent instanceof List) {
				parentList = (List<Object>)parent;
			} else if (parent instanceof ContentAccessor) {
				// eg a w:sdt which is a child of w:body: the parent pointer is the
				// object, not its content list.  Until 17.0.5 this aborted the export
				// with a NullPointerException.
				parentList = ((ContentAccessor)parent).getContent();
			} else {
				log.error("Can't unwrap w:sdt: unexpected parent "
						+ (parent==null ? "null" : parent.getClass().getName()));
				continue;
			}
			int index = parentList.indexOf(sdtBlock);
			if (index<0) {
				log.error("Can't unwrap w:sdt: not found in its parent's content");
				continue;
			}
			parentList.remove(index);
			parentList.addAll(index, sdtBlock.getSdtContent().getContent());				
		}
		
//		if (log.isDebugEnabled()) {
//			log.debug(XmlUtils.marshaltoString(document, true, true));
//		}
		
	}
	
	private static List<SectPr> getSectPrs(Document document) {

		// According to the ECMA-376 2ed, if type is not specified, read it as next page
		// However Word 2007 sometimes treats it as continuous, and sometimes doesn't??	
		// 20130216 Review above comment: !  In the Word UI, the Word "continuous" is shown where it is effective
		// (except 20140517 where the page sizes differ, so that it says continuous but inserts a break!)
		// In the XML, it is stored in the next following sectPr.

		
		// Make a list, so it is easy to look at the following sectPr,
		// which we need to do to handle continuous sections properly
		List<SectPr> sectPrs = new ArrayList<SectPr>();
		for (Object o : document.getBody().getContent() ) {
			
			if (o instanceof org.docx4j.wml.P) {
				if (((org.docx4j.wml.P)o).getPPr() != null ) {
					org.docx4j.wml.PPr ppr = ((org.docx4j.wml.P)o).getPPr();
					if (ppr.getSectPr()!=null) {
						sectPrs.add(ppr.getSectPr());
					}
				}				
			} 
		}
		
		if (document.getBody().getSectPr()!=null) {
			// usual case
			sectPrs.add(document.getBody().getSectPr()); 
			
		} else {
			log.debug("No body level sectPr in document");
			
			// OK if the last object is w:p and it contains a sectPr.
			List<Object> all = document.getBody().getContent();
	    	Object last = null;
	    	if (all.size()>0) {
	    		last = all.get( all.size()-1 );
	    	}
	    	if (last !=null
	    			&& last instanceof P 
	    			&& ((P) last).getPPr()!=null 
	    				&& ((P) last).getPPr().getSectPr() !=null) {
	    			// ok
				log.debug(".. but last p contains sectPr .. move it"); // so our assumption later about there being a following section is correct

				SectPr thisSectPr = ((P) last).getPPr().getSectPr();
				document.getBody().setSectPr(thisSectPr);
				((P) last).getPPr().setSectPr(null);
				// it stays in the list, already its last, as the body's own sectPr is in the usual case: the walk reads
				// the sectPr after each paragraph's (processComplete).  Until 17.3.8 it was removed, the list one short,
				// and a document of this shape with two sections or more lost its PDF to an IndexOutOfBoundsException
				// (CR-089 round 5, class AJ)
	    	
	    	} else {			
				// no w:sectPr at all: Word lays the body out on its own new document's page, from the machine's defaults
				// (CR-089 round cr089-p7c, j09: A4 on the VM), not as an empty w:sectPr's Letter and 1440 (j10).  So this
				// one is docx4j's new page, from its properties, as an empty one read before 17.3.8
				SectPr sectPr = Context.getWmlObjectFactory().createSectPr();
				PageDimensions page = new PageDimensions();
				sectPr.setPgSz(page.getPgSz());
				sectPr.setPgMar(page.getPgMar());
				document.getBody().setSectPr(sectPr);
				sectPrs.add(sectPr); 
	    	}
		}
		
		return sectPrs;
	}
	

}
