/*
 *  Copyright 2010, Plutext Pty Ltd.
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
package org.docx4j.convert.out.common.preprocess;

import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.color.ThemeColors;
import org.docx4j.model.color.WordColors;
import org.docx4j.wml.CTBorder;
import org.docx4j.wml.CTShd;
import org.docx4j.wml.Comments.Comment;
import org.docx4j.wml.P;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase.PBdr;
import org.docx4j.wml.PPrBase.Ind;
import org.docx4j.wml.R;
import org.docx4j.wml.RPr;
import org.docx4j.wml.CTSdtContentRun;
import org.docx4j.wml.SdtBlock;
import org.docx4j.wml.SdtContentBlock;
import org.docx4j.wml.SdtPr;
import org.docx4j.wml.SdtRun;
import org.docx4j.wml.Tag;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * In Word, adjacent paragraphs with the same borders are enclosed in a single border
 * (unless bullets/numbering apply).
 * 
 * Similarly with shading.  (If the 2 paragraphs are shaded different colors, then the
 * color of the first extends to the start of the second, so there is no white strip
 * between them).
 * 
 * To do the same in HTML and PDF output, we put matching paragraphs into a content
 * control, and set the border/shading on that.  This gives us an appropriate
 * div or fo:block.
 *
 * @author jharrop, alberto
 *
 */
public class Containerization {

	private static Logger log = LoggerFactory.getLogger(Containerization.class);

	public final static String TAG_SHADING = "XSLT_Shd";
	public final static String TAG_BORDERS = "XSLT_PBdr";

	public final static String TAG_RPR = "XSLT_RPr"; // TODO: support this one in HTML output, via TagSingleBox approach
	
	public static void process(WordprocessingMLPackage wmlPackage) {
		//TODO: Convert to visitor 
		//behaviour here like TraversalUtil.visit with onlyBody = false
		
		MainDocumentPart mainDocument = null;
		RelationshipsPart relPart = null;
		List<Relationship> relList = null;
		List<Object> elementList = null;
		
		mainDocument = wmlPackage.getMainDocumentPart();
		// borders and shading may come from the paragraph's style (Word's Title
		// style has a bottom border); resolve them through the property resolver
		PropertyResolver resolver = null;
		try {
			resolver = mainDocument.getPropertyResolver();
		} catch (Exception e) {
			log.warn("No property resolver; grouping direct borders only: " + e.getMessage());
		}
		groupAdjacentBorders(mainDocument.getJaxbElement().getBody().getContent(), resolver);

		relPart = mainDocument.getRelationshipsPart();
		relList = relPart.getRelationships().getRelationship();
		for (Relationship rs : relList) {
			elementList = null;
			if (!org.docx4j.TraversalUtil.holdsStory(relPart.getPart(rs), rs.getType())) {
				continue; // a story the package doesn't hold, or with no content (CR-089, class R)
			}
			if (Namespaces.HEADER.equals(rs.getType())) {
				elementList = ((HeaderPart) relPart.getPart(rs))
						.getJaxbElement().getContent();
			} else if (Namespaces.FOOTER.equals(rs.getType())) {
				elementList = ((FooterPart) relPart.getPart(rs))
						.getJaxbElement().getContent();
			} else if (Namespaces.ENDNOTES.equals(rs.getType())) {
				//elementList = ((EndnotesPart) relPart.getPart(rs)).getContent();
				elementList = new ArrayList();
				elementList.addAll(
						((EndnotesPart) relPart.getPart(rs)).getJaxbElement().getEndnote() );
			} else if (Namespaces.FOOTNOTES.equals(rs.getType())) {
				//elementList =  ((FootnotesPart) relPart.getPart(rs)).getContent();
				elementList = new ArrayList();
				elementList.addAll(
						((FootnotesPart) relPart.getPart(rs)).getJaxbElement().getFootnote() );
			} else if (Namespaces.COMMENTS.equals(rs.getType())) {
				elementList = new ArrayList();
				for (Comment comment : ((CommentsPart) relPart
						.getPart(rs)).getJaxbElement().getComment()) {
					elementList.addAll(comment.getContent());
				}
			}
			if ((elementList != null) && (!elementList.isEmpty())) {
				groupAdjacentBorders(elementList, resolver);
			}
		}
	}
	

	protected static void groupAdjacentBorders(List<Object> content) {
		groupAdjacentBorders(content, null);
	}

	/** @param resolver to see borders and shading the paragraph style gives (null: direct w:pPr only)
	 *  @since 17.0.5 */
	protected static void groupAdjacentBorders(List<Object> content, PropertyResolver resolver) {
		List<Object> groupedContent = null;
		groupedContent = groupBodyContent(content, resolver);
		if (groupedContent != null) {
			content.clear();
			content.addAll(groupedContent);
		}
	}
		
	private static void groupTable(Tbl table, PropertyResolver resolver) {
		
		List<Object> cellElts = null;
		Tr tr = null;
		Tc tc = null;
		for (Object elemTr:table.getContent()) {
			if (elemTr instanceof JAXBElement) {
				elemTr = ((JAXBElement)elemTr).getValue();
			}
			if (elemTr instanceof Tr) {
				tr = (Tr)elemTr;
				if (tr.getContent() != null) {
					for (Object elemCe:tr.getContent()) {
						if (elemCe instanceof JAXBElement) {
							elemCe = ((JAXBElement)elemCe).getValue();
						}
						if (elemCe instanceof Tc) {
							tc = (Tc)elemCe;
							if (tc.getContent() != null) {
								cellElts = groupBodyContent(tc.getContent(), resolver);
								if (cellElts != null) {
									tc.getContent().clear();
									tc.getContent().addAll(cellElts);
								}
							}
						}
					}
				}
			}
		}
	}

	/**
	 * The paragraph's borders and shading as Word sees them: from its style
	 * chain (the default template's Title style has a bottom border) with the
	 * direct w:pPr on top.  The effective pPr is built only when the style has
	 * borders or shading, so ordinary paragraphs cost a cached lookup.
	 *
	 * @since 17.0.5
	 */
	private static PPr effectivePPr(P paragraph, PropertyResolver resolver) {
		PPr direct = paragraph.getPPr();
		if (resolver == null) return direct;
		try {
			PPr stylePPr = (direct == null || direct.getPStyle() == null || direct.getPStyle().getVal() == null)
					? resolver.getEffectivePPr((PPr) null)
					: resolver.getEffectivePPr(direct.getPStyle().getVal());
			if (stylePPr == null || (stylePPr.getPBdr() == null && stylePPr.getShd() == null)) {
				return direct;
			}
			return resolver.getEffectivePPr(direct);
		} catch (Exception e) {
			log.warn("Effective borders: " + e.getMessage());
			return direct;
		}
	}

	private static List<Object> groupBodyContent(List<Object> bodyElts) {
		return groupBodyContent(bodyElts, null);
	}

	private static List<Object> groupBodyContent(List<Object> bodyElts, PropertyResolver resolver) {
		
		List<Object> resultElts = new ArrayList<Object>();
		List<Object> paragraphElts = null;
		SdtBlock sdtBorders = null;
		SdtBlock sdtShading = null;
		PBdr lastBorders = null;
		PBdr currentBorders = null;
		Ind lastInd = null;
		CTShd lastShading = null;
		CTShd currentShading = null;
		P paragraph = null;
		ThemeColors theme = resolver == null ? null : resolver.getThemeColors();
		
		for (Object o : bodyElts) {
			Object unwrapped;
			if (o instanceof JAXBElement) {
				unwrapped = ((JAXBElement)o).getValue();
			} else {
				unwrapped = o;
			}
			if (unwrapped instanceof P) {
				paragraph = (P)unwrapped;
				paragraphElts = groupRuns(paragraph.getContent());
				paragraph.getContent().clear();
				if (paragraphElts != null) {
					paragraph.getContent().addAll(paragraphElts);
				}

				currentBorders = null;
				currentShading = null;
				PPr pPr = effectivePPr(paragraph, resolver);
				if (pPr != null) {
					/* Borders with no side at all, and a shading that draws nothing, are none: no
					 * box to draw, so no container.  ONLYOFFICE writes an empty w:pBdr in the
					 * document defaults and in every style; each paragraph's effective w:pBdr was
					 * then a PBdr with no side, and every run of paragraphs between two indent
					 * changes went into one container, which took the first paragraph's bold, colour
					 * and size for all of them (a contract template: clauses 11 to 15, both signature
					 * blocks and Schedule 2 bold dark blue under a Heading; the writers no longer
					 * pass those on either).  A w:pBdr whose sides are all none draws nothing too,
					 * but keeps its container: corpus document 1654's table style has one, and its
					 * vertically centred cells under w:hideMark come out as Word's only with the
					 * container round their trailing empty paragraph (measured 2026-11-12: without
					 * it, 8 lines 10.6pt off Word's).  @since 17.3.7 */
					currentBorders = noSides(pPr.getPBdr()) ? null : pPr.getPBdr();
					currentShading = drawsShading(pPr.getShd(), theme) ? pPr.getShd() : null;
				}

				/* Word boxes adjacent paragraphs together only where their borders are the same in every
				 * setting and their left, right and hanging indents are the same; a first-line indent,
				 * space before and the paragraph style do not divide them (probe pbdr-group, Word's
				 * golden of 5 November 2026).  Corpus document 4083's question headings, one style's top
				 * border, draw three boxes where the right indent (114 against the style's 57) or the
				 * border's w:space (3 against 1) differs, each with its own spacing, where docx4j made one
				 * container of all three and lost the spacing between them.  @since 17.3.6 */
				Ind currentInd = currentBorders == null ? null : effectiveInd(paragraph, pPr, resolver);
				boolean indentChanged = currentBorders != null && lastBorders != null && !sameInd(currentInd, lastInd);
				lastInd = currentInd;
				if ( bordersChanged(currentBorders, lastBorders ) || indentChanged) {
					// could mean null to borders; borders to null; or bordersA to bordersB
					if (currentBorders == null) {
						sdtBorders = null;
					} else {
						sdtBorders = createSdt(TAG_BORDERS);
						resultElts.add(sdtBorders);
					}
				}
				
				if (shadingChanged(currentShading, lastShading, theme)) {
					// handle change to shading before addElement
					if (currentShading == null) {
						sdtShading = null;
					} else {
						sdtShading = createSdt(TAG_SHADING);
						
						// need to set margins, so there isn't a white strip
						// between paragraphs.  hmm, model.properties.paragraph
						// won't translate this.  so do it at the fo level
						if (sdtBorders!=null) {
							sdtBorders.getSdtContent().getContent().add(sdtShading);
						}
						else {
							resultElts.add(sdtShading);
						}
					}
				}
			}
			else if (unwrapped instanceof Tbl) {
				groupTable((Tbl)unwrapped, resolver);
				/* A table ends a run of bordered or shaded paragraphs: Word draws a paragraph
				 * border around paragraphs, and the next bordered paragraph opens a box of its
				 * own.  Until 17.3.1 the table went into the group the paragraph before it had
				 * opened, so it was drawn inside that paragraph's border, and the container
				 * kept the paragraph's w:keepLines: measured on corpus document 13743, a
				 * Heading2 with a bottom border before a 25-row table, FOP could not keep the
				 * table on one page and moved heading and table to the next, a 36-line gap
				 * where Word starts the table under the heading. */
				sdtBorders = null;
				sdtShading = null;
				currentBorders = null;
				currentShading = null;
			}
			else if (unwrapped instanceof SdtBlock && !isContainer((SdtBlock) unwrapped)) {
				/* A block-level content control the document holds (a TOC from Word's gallery, a
				 * template's control): the paragraphs inside it were never grouped, so a bordered one
				 * among them lost its top and bottom borders, which the writers apply only inside a
				 * container. Measured 2026-10-29 on the Enterprise manual: its "Contents" heading,
				 * TOC Heading based on a Heading 1 with a bottom border, drew the border as a top-level
				 * paragraph and lost it (and the border's 4.96pt) once the TOC update put it in the
				 * control. The control's content is grouped on its own; like a table, the control ends
				 * the run of paragraphs around it. @since 17.3.5 */
				SdtBlock sdt = (SdtBlock) unwrapped;
				if (sdt.getSdtContent() != null && sdt.getSdtContent().getContent() != null) {
					List<Object> inner = groupBodyContent(sdt.getSdtContent().getContent(), resolver);
					sdt.getSdtContent().getContent().clear();
					sdt.getSdtContent().getContent().addAll(inner);
				}
				sdtBorders = null;
				sdtShading = null;
				currentBorders = null;
				currentShading = null;
			}
			if (sdtShading!=null) {
				sdtShading.getSdtContent().getContent().add(o);
			}
			else if (sdtBorders!=null) {
				sdtBorders.getSdtContent().getContent().add(o);
			}
			else {
				resultElts.add(o);
			}
			
			// setup for next loop
			lastBorders = currentBorders;
			lastShading = currentShading;  
		}
		return resultElts;
	}
	
	private static List<Object> groupRuns(List<Object> paragraphElts) {
		
		List<Object> resultElts = new ArrayList<Object>();
		// a run-level sdt: block-level sdt content refuses a run (ArrayListDocx4j, CR-064), and this
		// container lives inside a paragraph; it marshals as the same w:sdt the stylesheets and the
		// FO visitor match by tag (SdtElement)
		SdtRun currentBlock = null;
		CTBorder lastBorder = null;
		CTBorder currentBorder = null;
		R run = null;
		
//			java.util.Stack stack = new java.util.Stack();
//			stack.push(newList);
		
		for (Object o : paragraphElts) {
			if (o instanceof R) {
				run = (R)o;
				currentBorder = null;
				if (run.getRPr() != null ) {
					currentBorder = run.getRPr().getBdr();
				}
				
				if ( borderChanged(currentBorder, lastBorder )) {
					appendRun(currentBlock, resultElts);
					currentBlock = null;
					// could mean null to borders; borders to null; or bordersA to bordersB
					if (currentBorder != null) {
						currentBlock = createRunSdt(TAG_RPR, run.getRPr());
					}
				}
			}
			if (currentBlock!=null) {
				currentBlock.getSdtContent().getContent().add(o);
			}
			else {
				resultElts.add(o);
			}
			
			// setup for next loop
			lastBorder = currentBorder;
		}
		appendRun(currentBlock, resultElts);
		return resultElts;
	}

	private static void appendRun(SdtRun currentBlock, List<Object> resultElts) {
		
		List<Object> blkElements = null;
		R run = null;
		RPr blockRPr = null;
		if (currentBlock != null) {
			blkElements = currentBlock.getSdtContent().getContent();
			if (blkElements.size() == 1) {
				//If there is only one element, there is no need to use a sdtBlock
				resultElts.add(blkElements.get(0));
			}
			else {
				resultElts.add(currentBlock);
				//Remove the borders of the child elements 
				//(and the shading if it is the same as that of the container)
				blockRPr = findBlockRPr(currentBlock);
				for (Object elem:blkElements) {
					if (elem instanceof R) {
						run = (R)elem;
						if (run.getRPr() != null) {
							run.getRPr().setBdr(null);
							if (!shadingChanged(blockRPr.getShd(), run.getRPr().getShd())) {
								run.getRPr().setShd(null);
							}
						}
					}
				}
			}
		}
	}

	private static RPr findBlockRPr(SdtRun currentBlock) {
		for (Object obj:currentBlock.getSdtPr().getRPrOrAliasOrLock()) {
			if (obj instanceof RPr) {
				return (RPr)obj;
			}
		}
		return null;
	}

	/** the run-level counterpart of createSdt, for a container of runs inside a paragraph (CR-064) */
	private static SdtRun createRunSdt(String tagVal, RPr rPr) {
		SdtRun sdtRun = Context.getWmlObjectFactory().createSdtRun();
		SdtPr sdtPr = Context.getWmlObjectFactory().createSdtPr();
		sdtRun.setSdtPr(sdtPr);
		CTSdtContentRun sdtContent = Context.getWmlObjectFactory().createCTSdtContentRun();
		sdtRun.setSdtContent(sdtContent);
		Tag tag = Context.getWmlObjectFactory().createTag();
		tag.setVal(tagVal);
		sdtPr.setTag(tag);
		if (rPr != null) {
			sdtPr.getRPrOrAliasOrLock().add((RPr)XmlUtils.deepCopy(rPr));
		}
		return sdtRun;
	}

	/** Whether the control is one this class made (its tag starts with XSLT_), which is not grouped again. */
	private static boolean isContainer(SdtBlock sdt) {
		return sdt.getSdtPr() != null && sdt.getSdtPr().getTag() != null && sdt.getSdtPr().getTag().getVal() != null
				&& sdt.getSdtPr().getTag().getVal().startsWith("XSLT_");
	}

	private static SdtBlock createSdt(String tagVal) {
		return createSdt(tagVal, null);
	}

	private static SdtBlock createSdt(String tagVal, RPr rPr) {
		
		// .. so create content control!
		SdtBlock sdtBlock = Context.getWmlObjectFactory().createSdtBlock();

		SdtPr sdtPr = Context.getWmlObjectFactory().createSdtPr();
		sdtBlock.setSdtPr(sdtPr);

		SdtContentBlock sdtContent = Context.getWmlObjectFactory().createSdtContentBlock();
		sdtBlock.setSdtContent(sdtContent);

		// For borders/shading, we'll use the values in this first paragraph.
		// We'll use a tag, so the XSLT can detect that its supposed to do something special.
		Tag tag = Context.getWmlObjectFactory().createTag();
		tag.setVal(tagVal);
		
		sdtPr.setTag(tag);
		if (rPr != null) {
			sdtPr.getRPrOrAliasOrLock().add((RPr)XmlUtils.deepCopy(rPr));
			/* 
			 * ECMA-376 says "specifies the set of run properties which shall be applied to
			 *  the text entered into the parent structured document tag in replacement of 
			 *  placeholder text. When placeholder text is present in a structured document 
			 *  tag, its formatting is often different than the desired underlying formatting, 
			 *  and this element specifies the formatting which shall be used for non-placeholder 
			 *  text contents when they are initially added to the control. "
			 * 
			 * Note that docx2fo.xslt is co-opting this to do something else. 
			 */
		}
		return sdtBlock;
		
	}

	/** A paragraph's effective w:ind (its style's under its own), for the border-group test. */
	private static Ind effectiveInd(P paragraph, PPr pPr, PropertyResolver resolver) {
		if (resolver != null) {
			try {
				PPr effective = resolver.getEffectivePPr(paragraph.getPPr());
				if (effective != null) return effective.getInd();
			} catch (Exception e) {
				log.warn("Effective indent: " + e.getMessage());
			}
		}
		return pPr == null ? null : pPr.getInd();
	}

	/** Whether two indents place a paragraph's box alike: left, right and hanging (an absent
	 *  value is 0).  A first-line indent moves a line, not the box.  @since 17.3.6 */
	private static boolean sameInd(Ind a, Ind b) {
		return twips(a == null ? null : a.getLeft()).equals(twips(b == null ? null : b.getLeft()))
				&& twips(a == null ? null : a.getRight()).equals(twips(b == null ? null : b.getRight()))
				&& twips(a == null ? null : a.getHanging()).equals(twips(b == null ? null : b.getHanging()));
	}

	private static java.math.BigInteger twips(java.math.BigInteger v) {
		return v == null ? java.math.BigInteger.ZERO : v;
	}

	/** Whether the borders have no side at all (ONLYOFFICE's empty w:pBdr).  @since 17.3.7 */
	static boolean noSides(PBdr pBdr) {
		return pBdr != null && pBdr.getTop() == null && pBdr.getBottom() == null && pBdr.getLeft() == null
				&& pBdr.getRight() == null && pBdr.getBetween() == null && pBdr.getBar() == null;
	}

	/** Whether the shading draws a fill, as the writers draw it (its fill or theme fill; automatic is none, and the
	 *  pattern isn't drawn).  @since 17.3.7 */
	static boolean drawsShading(CTShd shd, ThemeColors theme) {
		return shd != null && WordColors.fill(shd, theme) != null;
	}

	private static boolean bordersChanged(PBdr currentBorders, PBdr lastBorders ) {
		if (currentBorders != lastBorders) { 
			if ((currentBorders != null) && (lastBorders != null)) {
				// every side, every setting (17.3.6; until then only the top's and bottom's w:val)
				return borderChanged(currentBorders.getTop(), lastBorders.getTop()) ||
					   borderChanged(currentBorders.getBottom(), lastBorders.getBottom()) ||
					   borderChanged(currentBorders.getLeft(), lastBorders.getLeft()) ||
					   borderChanged(currentBorders.getRight(), lastBorders.getRight()) ||
					   borderChanged(currentBorders.getBetween(), lastBorders.getBetween());
			}
			//one was null
			return true;
		}
		//both null or both identical
		return false;
	}

	private static boolean borderChanged(CTBorder currentBorder, CTBorder lastBorder) {
		if (currentBorder != lastBorder) { 
			if ((currentBorder != null) && (lastBorder != null)) {
				
				if (currentBorder.getVal()!=null && lastBorder.getVal()!=null) {
					// neither null, so safe to test
					return !currentBorder.getVal().equals(lastBorder.getVal())
							|| !java.util.Objects.equals(currentBorder.getSz(), lastBorder.getSz())
							|| !java.util.Objects.equals(currentBorder.getSpace(), lastBorder.getSpace())
							|| !java.util.Objects.equals(currentBorder.getColor(), lastBorder.getColor())
							|| !java.util.Objects.equals(currentBorder.getThemeColor(), lastBorder.getThemeColor());
				} else if (currentBorder.getVal()==null && lastBorder.getVal()==null) {
					// both null
					return false;
				} else {
					//one was null
					return true;					
				}
				
			}
			//one was null
			return true;
		}
		//both null or both identical
		return false;
	}

	private static boolean shadingChanged(CTShd currentShading, CTShd lastShading) {
		return shadingChanged(currentShading, lastShading, null);
	}

	/** With the document's theme colours, fills of which either has a theme reference are
	 *  compared as drawn (CR-034): Word draws the theme reference, not the value beside it. */
	private static boolean shadingChanged(CTShd currentShading, CTShd lastShading, ThemeColors theme) {
		
		if (currentShading==null && lastShading==null)
			return false;
			
		if (currentShading==null && lastShading!=null)
			return true;
		if (currentShading!=null && lastShading==null)
			return true;

		if (theme != null && (currentShading.getThemeFill() != null || lastShading.getThemeFill() != null)) {
			return !java.util.Objects.equals(WordColors.fill(currentShading, theme), WordColors.fill(lastShading, theme));
		}
			
		// TODO: enhance this
		if (currentShading.getFill()==null || lastShading.getFill()==null)
			return true;
		
		return !currentShading.getFill().equals(lastShading.getFill());
	}
		
}
