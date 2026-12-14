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

import org.docx4j.UnitsOfMeasurement;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.convert.out.common.ConversionSectionWrapper;
import org.docx4j.convert.out.common.ConversionSectionWrappers;
import org.docx4j.convert.out.common.preprocess.PartialDeepCopy;
import org.docx4j.events.EventFinished;
import org.docx4j.events.StartEvent;
import org.docx4j.events.WellKnownProcessSteps;
import org.docx4j.jaxb.Context;
import org.docx4j.model.structure.HeaderFooterPolicy;
import org.docx4j.model.structure.PageDimensions;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.FontTablePart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.plutext.jaxb.xslfo.ConditionalPageMasterReference;
import org.plutext.jaxb.xslfo.LayoutMasterSet;
import org.plutext.jaxb.xslfo.ObjectFactory;
import org.plutext.jaxb.xslfo.OddOrEvenType;
import org.plutext.jaxb.xslfo.PagePositionType;
import org.plutext.jaxb.xslfo.PageSequenceMaster;
import org.plutext.jaxb.xslfo.RegionAfter;
import org.plutext.jaxb.xslfo.RegionBefore;
import org.plutext.jaxb.xslfo.RegionBody;
import org.plutext.jaxb.xslfo.RepeatablePageMasterAlternatives;
import org.plutext.jaxb.xslfo.SimplePageMaster;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Node;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;



/**
 * A description of how this stuff works
 * can be found at /docs/headers_footers.docx
 * 
 * Its not possible to let FOP set the height (@extent) of the header and footer regions 
 * automatically: http://apache-fop.1065347.n5.nabble.com/Auto-size-header-to-fit-with-content-td4455.html 
 * 
 * So we need to set the height (@extent) of the header and footer regions explicitly.
 * 
 * We do that by creating a temp FO file which contains essentially just the headers/footers,
 * then interrogating FOP's area tree representation to find the height of each.
 * 
 * So:
 * 1. create LayoutMasterSet (with large extents)
 * 2. generate area tree from that
 * 3. return LayoutMasterSet (with required extents)
 * 
 * @author jharrop
 *
 */
public class LayoutMasterSetBuilder {

	protected static Logger log = LoggerFactory.getLogger(LayoutMasterSetBuilder.class);
	
	private static org.plutext.jaxb.xslfo.ObjectFactory factory;
		
	public static DocumentFragment getLayoutMasterSetFragment(AbstractWmlConversionContext context) {

		LayoutMasterSet lms = getFoLayoutMasterSet(context);	
		
		// Set suitable extents, for which we need area tree 
		FOSettings foSettings = (FOSettings)context.getConversionSettings();
		Set<String> measured = null;
		if ( !foSettings.lsLayoutMasterSetCalculationInProgress()) // Avoid infinite loop
			// Can't just do it where foSettings.getApacheFopMime() is not MimeConstants.MIME_FOP_AREA_TREE,
			// since TOC functionality uses that.
		{
			measured = fixExtents( lms, context, true);
			addMirroredEvenMasters( lms, context );
			// after the extents and the mirrored twins: a first-page twin is a copy of a measured master (CR-101)
			PageBorders.addToMasters( lms, context );
		}
		
		org.w3c.dom.Document document = XmlUtils.marshaltoW3CDomDocument(lms, Context.getXslFoContext() );
		markMeasuredRegions(document, measured);
		markColumnWidths(document, context.getSections().getList());
		if (!foSettings.lsLayoutMasterSetCalculationInProgress()) {
			// Word's markup page: the scale and the pane, where comment balloons are drawn (CR-100 phase 2a)
			org.docx4j.convert.out.fo.comments.CommentMarkup.markPageMasters(document, context);
			// Word for Mac's paint grid, under the mac target whatever the comments (fork fop/CR-085)
			org.docx4j.convert.out.fo.comments.CommentMarkup.markPaintGrid(document, context);
		}
		DocumentFragment docfrag = document.createDocumentFragment();
		docfrag.appendChild(document.getDocumentElement());
		
		
		return docfrag;		
	}
	
	/**
	 * Size the header and footer regions and the body's margins around them.  Where the FO
	 * renderer measures header and footer extents itself ({@link #measuredRegionExtents}),
	 * the regions which reserve space are asked to be measured, and the names of the masters
	 * and sides asked are returned, for {@link #markMeasuredRegions}; otherwise the extent
	 * pre-pass lays out a copy of the document's headers and footers and the extents it
	 * measures are written in, and null is returned.
	 */
	private static Set<String> fixExtents(LayoutMasterSet lms, AbstractWmlConversionContext context, boolean useXSLT) {
		
		WordprocessingMLPackage wordMLPackage = context.getWmlPackage();

		StartEvent startEvent = new StartEvent( wordMLPackage, WellKnownProcessSteps.FO_EXTENTS );
		startEvent.publish();
		
		if (measuredRegionExtents()) {
			Set<String> measured = FOPAreaTreeHelper.askRendererToMeasure(lms, context.getSections());
			if (measured != null) {
		        if(log.isDebugEnabled()) {
		            log.debug("LMS for measured extents " + measured + ": " + XmlUtils.marshaltoString(lms, Context.getXslFoContext()));
		        }
				new EventFinished(startEvent).publish();
				return measured;
			}
			// a header or footer painting over a negative margin: its extent is the pre-pass's
		}
		
//		log.debug(wordMLPackage.getMainDocumentPart().getXML());

        if(log.isDebugEnabled()) {
            log.debug("incoming LMS: " + XmlUtils.marshaltoString(lms, Context.getXslFoContext()));
        }
		
		// Make a copy of it
		Set<String> relationshipTypes = new TreeSet<String>();
			relationshipTypes.add(Namespaces.DOCUMENT);
			relationshipTypes.add(Namespaces.HEADER);
			relationshipTypes.add(Namespaces.FOOTER);
			//those are probably not affected but get visited by the 
			//default TraversalUtil.
			relationshipTypes.add(Namespaces.ENDNOTES);
			relationshipTypes.add(Namespaces.FOOTNOTES);
			relationshipTypes.add(Namespaces.COMMENTS);
			
		WordprocessingMLPackage hfPkg;
		try {
			hfPkg = (WordprocessingMLPackage) PartialDeepCopy.process(wordMLPackage, relationshipTypes);
			
			// each merged part on a page of its own, so that its masters are measured (CR-031)
			FOPAreaTreeHelper.trimContent(hfPkg, XsltFOFunctions.pageMasterByContent(context));
			FOPAreaTreeHelper.dropFloatingDrawingsFromHeadersFooters(hfPkg);
			StyleRefMarkers.paintStoredResults(hfPkg); // its body is filler: nothing to retrieve
			
			FOSettings foSettings = (FOSettings)context.getConversionSettings();
			org.w3c.dom.Document areaTree = FOPAreaTreeHelper.getAreaTreeViaFOP( hfPkg, useXSLT, foSettings);
			
			log.debug(XmlUtils.w3CDomNodeToString(areaTree));
			
			Map<String, Integer> headerBpda = new HashMap<String, Integer>();
			Map<String, Integer> footerBpda = new HashMap<String, Integer>();
			
			FOPAreaTreeHelper.calculateHFExtents(areaTree,  headerBpda,  footerBpda);
			
			FOPAreaTreeHelper.adjustLayoutMasterSet(lms, context.getSections(), headerBpda, footerBpda);				
			
			/* Don't deleteEmbeddedFontTempFiles here, since they may be required by FOP later.
			 * And they should get deleted later anyway...
			 * 
				FontTablePart ftp = hfPkg.getMainDocumentPart().getFontTablePart();
				if (ftp!=null) {
					ftp.deleteEmbeddedFontTempFiles();
				}
			*/
			
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			/* The pre-pass could not measure the headers and footers, and until 17.1.0
			 * the dummy extents it started with survived: each region then took about
			 * half the page, leaving a body strip a couple of lines high.  One corpus
			 * document (whose docDefaults carry w:vanish, so the trimmed package
			 * produced an invalid empty fo:flow) came out as 35 pages for Word's 3.
			 * A header or footer we could not measure is much better treated as absent.
			 * @since 17.1.0 */
			try {
				zeroExtents(lms, context.getSections());
			} catch (Exception e2) {
				log.error(e2.getMessage(), e2);
			}
		}
        if(log.isDebugEnabled()) {
            log.debug("resulting LMS: " + XmlUtils.marshaltoString(lms, Context.getXslFoContext()));
        }
		
		new EventFinished(startEvent).publish();
		return null;
	}
	
	/**
	 * Whether header and footer extents are measured by the FO renderer, from each master's
	 * static content as it lays it out (fork CR-018, {@code fox:extent="measured"}), rather
	 * than by the extent pre-pass, which lays out a copy of the document's headers and footers
	 * with a filler body first (CR-031 phase 5): where the renderer has
	 * {@link FopCapabilities.Capability#MEASURED_REGION_EXTENTS}, unless
	 * {@code docx4j.convert.out.fo.measuredRegionExtents} is {@code false}.  {@code true}
	 * asks whatever the renderer, for tests: a renderer which does not measure then leaves
	 * the body under the header.
	 *
	 * @since 17.3.1
	 */
	public static boolean measuredRegionExtents() {
		String setting = org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.measuredRegionExtents", "auto");
		if ("false".equalsIgnoreCase(setting)) return false;
		if ("true".equalsIgnoreCase(setting)) return true;
		return FopCapabilities.has(FopCapabilities.Capability.MEASURED_REGION_EXTENTS);
	}

	/** The renderer's attribute asking for a region's extent to be measured (fork CR-018). */
	private static final String FOX_NS = "http://xmlgraphics.apache.org/fop/extensions";

	/**
	 * Put {@code fox:extent="measured"} on each region {@link #fixExtents} asked the renderer
	 * to measure ("master/before", "master/after"), and on the mirrored copy of its master
	 * ({@link #addMirroredEvenMasters}), which has the same static content.  The XSL-FO
	 * object model has no room for a foreign attribute, so it goes on the marshalled tree.
	 *
	 * @since 17.3.1
	 */
	/**
	 * A section whose columns are of different widths gets them on its region body:
	 * {@code fox:column-widths} (a length per column) and {@code fox:column-gaps} (one per
	 * pair), which the docx4j FO renderer lays the columns at, across pages (capability
	 * column-widths, fork CR-026; Enterprise CR-001 §6.6 item 49).  XSL-FO's region body
	 * gives every column one width, so until the hook such a stretch was a one-row table
	 * where it fitted a page and equal columns where it did not (10598: Word's 125.45 and
	 * 360.8pt columns as two of 243pt, 8 pages to our 10).  {@code column-count} and
	 * {@code column-gap} stay as they are, so Apache FOP lays equal columns from the same
	 * FO.  Written only where the widths and gaps sum to the writable width within a point
	 * and the count is the master's column-count, which is the renderer's own validation;
	 * a sequence of merged continuous sections whose count is larger than this section's
	 * is left alone.
	 *
	 * @since 17.3.2
	 */
	static void markColumnWidths(org.w3c.dom.Document document, List<ConversionSectionWrapper> sections) {
		// (RendererHints carries the probe's answer, so a test can set it; the key is the capability's)
		if (!org.docx4j.convert.out.common.RendererHints.has(FopCapabilities.Capability.COLUMN_WIDTHS.key())) return;
		org.w3c.dom.NodeList spms = document.getElementsByTagNameNS(
				"http://www.w3.org/1999/XSL/Format", "simple-page-master");
		for (int i = 0; i < sections.size(); i++) {
			PageDimensions page = sections.get(i).getPageDimensions();
			org.docx4j.wml.CTColumns cols = page.getCols();
			if (cols == null || cols.isEqualWidth() || cols.getCol() == null || cols.getCol().size() < 2) continue;
			List<org.docx4j.wml.CTColumn> declared = cols.getCol();
			if (cols.getNum() != null && cols.getNum().intValue() != declared.size()) continue;
			// columns within 5% of each other are Word's own rounding of equal ones (rules §7):
			// written as widths they cost 11126 73 lines and 5639 two pages on r24 (gate b210),
			// where the renderer did not yet balance them before a span="all" block; with that
			// balancing (column-balancing, fork CR-026 phase B) the exact widths are Word's
			// (11126 0.9560 -> 1.0000 on r27)
			if (!org.docx4j.convert.out.common.RendererHints.has(FopCapabilities.Capability.COLUMN_BALANCING.key())) {
				int minW = Integer.MAX_VALUE, maxW = 0;
				for (org.docx4j.wml.CTColumn col : declared) {
					int w = col.getW() == null ? 0 : col.getW().intValue();
					minW = Math.min(minW, w);
					maxW = Math.max(maxW, w);
				}
				if (maxW <= minW * 1.05) continue;
			}
			StringBuilder widths = new StringBuilder(), gaps = new StringBuilder();
			long sum = 0;
			boolean ok = true;
			for (int c = 0; c < declared.size() && ok; c++) {
				org.docx4j.wml.CTColumn col = declared.get(c);
				if (col.getW() == null || col.getW().intValue() <= 0) { ok = false; break; }
				int w = col.getW().intValue();
				sum += w;
				if (widths.length() > 0) widths.append(' ');
				widths.append(UnitsOfMeasurement.twipToBest(w));
				if (c + 1 < declared.size()) {
					int sp = col.getSpace() == null ? 0 : col.getSpace().intValue();
					sum += sp;
					if (gaps.length() > 0) gaps.append(' ');
					gaps.append(UnitsOfMeasurement.twipToBest(sp));
				}
			}
			if (!ok) continue;
			int writable = page.getWritableWidthTwips();
			if (Math.abs(sum - writable) > 20) {   // the renderer's own tolerance, 1pt
				log.debug("unequal columns of section " + (i + 1) + " not written: widths and gaps sum to " + sum
						+ " twips against a writable width of " + writable);
				continue;
			}
			String sectionName = "s" + (i + 1);
			for (int m = 0; m < spms.getLength(); m++) {
				org.w3c.dom.Element spm = (org.w3c.dom.Element) spms.item(m);
				String name = spm.getAttribute("master-name");
				if (!name.equals(sectionName) && !name.startsWith(sectionName + "-")) continue;
				for (org.w3c.dom.Node n = spm.getFirstChild(); n != null; n = n.getNextSibling()) {
					if (!(n instanceof org.w3c.dom.Element) || !"region-body".equals(n.getLocalName())) continue;
					org.w3c.dom.Element rb = (org.w3c.dom.Element) n;
					if (!String.valueOf(declared.size()).equals(rb.getAttribute("column-count"))) continue;
					rb.setAttributeNS(FOX_NS, "fox:column-widths", widths.toString());
					rb.setAttributeNS(FOX_NS, "fox:column-gaps", gaps.toString());
				}
			}
		}
	}

	static void markMeasuredRegions(org.w3c.dom.Document document, Set<String> measured) {
		if (measured == null || measured.isEmpty()) return;
		org.w3c.dom.NodeList spms = document.getElementsByTagNameNS(
				"http://www.w3.org/1999/XSL/Format", "simple-page-master");
		for (int i = 0; i < spms.getLength(); i++) {
			org.w3c.dom.Element spm = (org.w3c.dom.Element) spms.item(i);
			String name = spm.getAttribute("master-name");
			// a page border's first-page twin (PageBorders) has its master's regions, as a mirrored twin has
			if (name.endsWith(PageBorders.FIRST_SUFFIX)) name = name.substring(0, name.length() - PageBorders.FIRST_SUFFIX.length());
			if (name.endsWith("-mirrored")) name = name.substring(0, name.length() - "-mirrored".length());
			for (org.w3c.dom.Node n = spm.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (!(n instanceof org.w3c.dom.Element)) continue;
				String side = "region-before".equals(n.getLocalName()) ? "before"
						: "region-after".equals(n.getLocalName()) ? "after" : null;
				if (side != null && measured.contains(name + "/" + side)) {
					((org.w3c.dom.Element) n).setAttributeNS(FOX_NS, "fox:extent", "measured");
				}
			}
		}
	}
	
	/**
	 * Give every header and footer region a zero extent, and the body the margins
	 * w:pgMar asks for: what {@link FOPAreaTreeHelper#adjustLayoutMasterSet} would do
	 * had it measured every region as empty.  Used only when the extent pre-pass fails.
	 *
	 * @since 17.1.0
	 */
	private static void zeroExtents(LayoutMasterSet lms, ConversionSectionWrappers sections) {
		Map<String, Integer> zeroes = new HashMap<String, Integer>();
		for (Object o : lms.getSimplePageMasterOrPageSequenceMaster()) {
			if (o instanceof SimplePageMaster) {
				zeroes.put(((SimplePageMaster)o).getMasterName(), Integer.valueOf(0));
			}
		}
		FOPAreaTreeHelper.adjustLayoutMasterSet(lms, sections, zeroes, zeroes);
	}

    /**
     * For XSLFOExporterNonXSLT
     * @since 3.0
     *
     */
	public static void appendLayoutMasterSetFragment(AbstractWmlConversionContext context, Node foRoot) {

		LayoutMasterSet lms = getFoLayoutMasterSet(context);	
		
		// Set suitable extents, for which we need area tree 
		FOSettings foSettings = (FOSettings)context.getConversionSettings();
		Set<String> measured = null;
		if ( !foSettings.lsLayoutMasterSetCalculationInProgress()) // Avoid infinite loop
			// Can't just do it where foSettings.getApacheFopMime() is not MimeConstants.MIME_FOP_AREA_TREE,
			// since TOC functionality uses that.
		{
			measured = fixExtents( lms, context, false);
			addMirroredEvenMasters( lms, context );
			PageBorders.addToMasters( lms, context );
		}
		
		org.w3c.dom.Document document = XmlUtils.marshaltoW3CDomDocument(lms, Context.getXslFoContext() );
		markMeasuredRegions(document, measured);
		markColumnWidths(document, context.getSections().getList());
		if (!foSettings.lsLayoutMasterSetCalculationInProgress()) {
			// Word's markup page: the scale and the pane, where comment balloons are drawn (CR-100 phase 2a)
			org.docx4j.convert.out.fo.comments.CommentMarkup.markPageMasters(document, context);
			// Word for Mac's paint grid, under the mac target whatever the comments (fork fop/CR-085)
			org.docx4j.convert.out.fo.comments.CommentMarkup.markPaintGrid(document, context);
		}
		XmlUtils.treeCopy(document.getDocumentElement(), foRoot);
	}

	
	private static LayoutMasterSet getFoLayoutMasterSet(AbstractWmlConversionContext context) {
		
		
		LayoutMasterSet lms = getFactory().createLayoutMasterSet();
		List<ConversionSectionWrapper> sections = context.getSections().getList();
		ConversionSectionWrapper section = null;

		/* w:gutterAtTop and w:mirrorMargins are document settings, not section ones;
		 * they decide which edge w:pgMar/@w:gutter is added to.  @since 17.1.0 */
		boolean gutterAtTop = settingIsOn(context, "gutterAtTop");
		boolean mirrorMargins = settingIsOn(context, "mirrorMargins");

		/* Whether FOP's folio number and Word's page number have opposite parity from
		 * this section on - see foliosInverted.  @since 17.1.0 */
		boolean foliosInverted = false;

		for(int i=0; i<sections.size(); i++) {
			
			section = sections.get(i);
			HeaderFooterPolicy hf = section.getHeaderFooterPolicy();
			String sectionName = "s" + Integer.toString(i + 1);
			
			// FIRST, create simple-page-masters
			// has first header or footer?
			if (hf.getFirstHeader()!=null || hf.getFirstFooter()!=null) {
				// per spec, HeaderFooterPolicy checks the titlePg elememt
				
				lms.getSimplePageMasterOrPageSequenceMaster().add(
					createSimplePageMaster(sectionName + "-firstpage", 
							section.getPageDimensions(), 
							"firstpage",
						(hf.getFirstHeader()!=null),
						(hf.getFirstFooter()!=null) , gutterAtTop, mirrorMargins));
			}
			
			// has even or odd header or footer?
    		/*
    		 *       <w:headerReference w:type="even" r:id="rId12"/>
    		 *       <w:headerReference w:type="default" r:id="rId13"/>
    		 *       
    		 *       the default one is treated as odd.
    		 */
			if (hf.getEvenHeader()!=null || hf.getEvenFooter()!=null) {
				
				lms.getSimplePageMasterOrPageSequenceMaster().add(
					createSimplePageMaster(sectionName + "-evenpage",  
							section.getPageDimensions(), 
							"evenpage",
						(hf.getEvenHeader()!=null),
						(hf.getEvenFooter()!=null) , gutterAtTop, mirrorMargins));
				
				// the xslt outputs a "-default" page as the odd-page
			}
			
			if (hf.getDefaultHeader()!=null 
					|| hf.getDefaultFooter()!=null) {
				
				lms.getSimplePageMasterOrPageSequenceMaster().add(
					createSimplePageMaster(sectionName + "-default",  
							section.getPageDimensions(), 
							"default",
						(hf.getDefaultHeader()!=null),
						(hf.getDefaultFooter()!=null) , gutterAtTop, mirrorMargins));				
			}

			// simple: no headers and footers - after the first page anyway/
			// We still need this where there is just a first page header/footer,
			// since otherwise there'd be no page sequence for any content 
			// after the first page, and you'd get: 
			//    org.apache.fop.fo.pagination.PageProductionException: 
			//    Subsequences exhausted in page-sequence-master ..., cannot recover.
			//
			// <w:sectPr>
			//   <w:headerReference w:type="first" r:id="rId7"/>
			// </w:sectPr>			
			if (
				(hf.getDefaultHeader() == null) && (hf.getDefaultFooter() == null)) {
				lms.getSimplePageMasterOrPageSequenceMaster().add(
						createSimplePageMaster(sectionName + "-simple",  
								section.getPageDimensions(), 
								"simple",
							true, true, gutterAtTop, mirrorMargins));
			}
			
			// SECOND, create page-sequence-masters
			foliosInverted = foliosInverted(section, foliosInverted);
			lms.getSimplePageMasterOrPageSequenceMaster().add(
					createPageSequenceMaster(hf, sectionName, foliosInverted )  );

			// THIRD, the masters of the merged continuous sections whose vertical margins differ
			if (XsltFOFunctions.pageMasterByContent(context)) {
				addPartMasters(lms, section, sectionName, foliosInverted, gutterAtTop, mirrorMargins);
			}
		}
		
		// 
		
		return lms;
	}
	
	/**
	 * Whether FOP's folio number is of the opposite parity to Word's page number, from
	 * this section on.
	 *
	 * <p>{@code fo:page-sequence/@initial-page-number} must be at least 1 (XSL 1.1
	 * &#xa7;6.4.5: "a positive integer"), and FOP clamps anything smaller.  A section
	 * with {@code <w:pgNumType w:start="0"/>} - Word's usual way of writing a cover page
	 * that is "page 0" so that the first numbered page is 1 - therefore lays out as
	 * folio 1 where Word calls it page 0, and every {@code odd-or-even} page master
	 * alternative after it selects the wrong one.  Measured on a document whose
	 * {@code sectPr} has {@code w:evenAndOddHeaders}, an even header with no
	 * {@code w:jc} and a right-aligned default (odd) header: Word's page 2 header is
	 * right-aligned at x=430.3..524.7 and ours was the even one at x=70.9..162.9, page 3
	 * the mirror image - the whole document's headers on the wrong side.</p>
	 *
	 * <p>Only the parity can be repaired here, by swapping the ODD and EVEN
	 * alternatives.  The printed number cannot: {@code fo:page-number} is formatted by
	 * FOP from the folio it clamped, and nothing in XSL-FO offsets it, so a
	 * {@code PAGE} field in such a section still prints one too high.  (The two-pass
	 * literal that carries NUMPAGES is one value for the whole section, and PAGE
	 * differs on every page of it, so it cannot carry PAGE.)  Recorded as an FOP
	 * limitation in word-layout-rules.md &#xa7;10.</p>
	 *
	 * @param inheritedInversion whether the sections before this one already inverted it
	 * @since 17.1.0
	 */
	private static boolean foliosInverted(ConversionSectionWrapper section, boolean inheritedInversion) {
		if (!oddEvenParityFix()) return false;
		int start = section.getPageNumberInformation().getPageStart();
		if (start < 0) return inheritedInversion;  // numbering continues from the section before
		// FOP renders this section's first page as folio max(1, start), unless it honours a
		// start of 0 (the docx4j FO renderer's page-number-zero, which FORendererApacheFOP
		// turns on): then the folio is Word's number and nothing is swapped
		int folio = FopCapabilities.has(FopCapabilities.Capability.PAGE_NUMBER_ZERO)
				? Math.max(0, start) : Math.max(1, start);
		return ((folio - start) % 2) != 0;
	}

	/**
	 * With {@code w:settings/w:mirrorMargins}, every page master that is not already
	 * chosen by page parity gains a mirrored twin for the even (left-hand) pages, whose
	 * left and right margins are the other way round.
	 *
	 * <p>The twin is a copy of the finished master - taken <em>after</em> the extent
	 * pre-pass, so it carries the measured header and footer extents and, keeping the
	 * region names, is served by the same {@code fo:static-content}.  (Building it
	 * before the pre-pass would have left it with no measurement of its own: the
	 * pre-pass renders one page per section, so a master only an even page uses is
	 * never exercised and keeps the dummy half-page extent.)</p>
	 *
	 * <p>Where the section already has an even master - {@code w:evenAndOddHeaders} -
	 * the alternatives select on parity already and
	 * {@link #createSimplePageMaster} has mirrored that master's margins itself.</p>
	 *
	 * <p>Measured against Word 365 on a 42-page document whose three {@code sectPr} all
	 * say {@code w:left="2268" w:right="1418"}: Word's even pages start at x=70.8 and
	 * ours at 113.4 - 42.6pt out on half the document.</p>
	 *
	 * @since 17.1.0
	 */
	private static void addMirroredEvenMasters(LayoutMasterSet lms, AbstractWmlConversionContext context) {

		if (!settingIsOn(context, "mirrorMargins")) return;
		if (!org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.mirrorMargins", true)) return;

		List<Object> items = lms.getSimplePageMasterOrPageSequenceMaster();
		Map<String, SimplePageMaster> byName = new HashMap<String, SimplePageMaster>();
		for (Object o : items) {
			if (o instanceof SimplePageMaster) byName.put(((SimplePageMaster)o).getMasterName(), (SimplePageMaster)o);
		}

		List<ConversionSectionWrapper> sections = context.getSections().getList();
		List<Object> added = new java.util.ArrayList<Object>();
		boolean foliosInverted = false;

		for (int i=0; i<sections.size(); i++) {
			String sectionName = "s" + Integer.toString(i + 1);
			boolean inverted = foliosInverted(sections.get(i), foliosInverted);
			foliosInverted = inverted;
			if (byName.containsKey(sectionName + "-evenpage")) continue; // parity already decides

			for (Object o : items) {
				if (!(o instanceof PageSequenceMaster)) continue;
				PageSequenceMaster psm = (PageSequenceMaster)o;
				// the section's own, and its merged parts' (addPartMasters), alike
				if (!sectionName.equals(psm.getMasterName())
						&& !psm.getMasterName().matches(java.util.regex.Pattern.quote(sectionName) + "-p\\d+")) continue;
				for (Object alt : psm.getSinglePageMasterReferenceOrRepeatablePageMasterReferenceOrRepeatablePageMasterAlternatives()) {
					if (!(alt instanceof RepeatablePageMasterAlternatives)) continue;
					List<ConditionalPageMasterReference> refs =
							((RepeatablePageMasterAlternatives)alt).getConditionalPageMasterReference();
					List<ConditionalPageMasterReference> rebuilt =
							new java.util.ArrayList<ConditionalPageMasterReference>(refs.size() + 1);
					for (ConditionalPageMasterReference ref : refs) {
						// the first-page master and anything already chosen by parity stand
						SimplePageMaster src = byName.get(ref.getMasterReference());
						if (src == null || ref.getPagePosition() != null || ref.getOddOrEven() != null) {
							rebuilt.add(ref);
							continue;
						}
						SimplePageMaster mirror = mirrorOf(src);
						added.add(mirror);

						ConditionalPageMasterReference even = getFactory().createConditionalPageMasterReference();
						even.setMasterReference(mirror.getMasterName());
						even.setOddOrEven(inverted ? OddOrEvenType.ODD : OddOrEvenType.EVEN);
						rebuilt.add(even);

						ref.setOddOrEven(inverted ? OddOrEvenType.EVEN : OddOrEvenType.ODD);
						rebuilt.add(ref);
					}
					refs.clear();
					refs.addAll(rebuilt);
				}
			}
		}
		items.addAll(added);
	}

	/**
	 * A copy of this page master with its left and right margins the other way round,
	 * named "&lt;name&gt;-mirrored".  Built field by field rather than by marshalling:
	 * the XSL-FO model's page masters are not root elements, so a JAXB round-trip copy
	 * of one fails (measured: three corpus documents came out as an export exception).
	 * The regions are new objects too, so the two masters share no JAXB node, but they
	 * keep the <em>same</em> region names - which is the point, since that is what makes
	 * one {@code fo:static-content} serve both.
	 *
	 * @since 17.1.0
	 */
	private static SimplePageMaster mirrorOf(SimplePageMaster src) {
		return copyOf(src, src.getMasterName() + "-mirrored", true);
	}

	/**
	 * A copy of this page master named {@code name}, its left and right margins the other way round where
	 * {@code swap} ({@link #mirrorOf}); built as mirrorOf builds its copy, keeping the region names, and the
	 * header's and footer's indents where not swapped.  A page border's first-page twin is one (CR-101,
	 * {@link PageBorders}).
	 *
	 * @since 17.3.9
	 */
	static SimplePageMaster copyOf(SimplePageMaster src, String name, boolean swap) {

		SimplePageMaster mirror = getFactory().createSimplePageMaster();
		mirror.setMasterName(name);
		mirror.setPageHeight(src.getPageHeight());
		mirror.setPageWidth(src.getPageWidth());
		mirror.setMarginTop(src.getMarginTop());
		mirror.setMarginBottom(src.getMarginBottom());
		mirror.setMarginLeft(swap ? src.getMarginRight() : src.getMarginLeft());
		mirror.setMarginRight(swap ? src.getMarginLeft() : src.getMarginRight());

		RegionBody srcBody = src.getRegionBody();
		if (srcBody!=null) {
			RegionBody rb = getFactory().createRegionBody();
			rb.setMarginTop(srcBody.getMarginTop());
			rb.setMarginBottom(srcBody.getMarginBottom());
			rb.setMarginLeft(srcBody.getMarginLeft());
			rb.setMarginRight(srcBody.getMarginRight());
			rb.setColumnCount(srcBody.getColumnCount());
			rb.setColumnGap(srcBody.getColumnGap());
			rb.setDisplayAlign(srcBody.getDisplayAlign());
			rb.setRegionName(srcBody.getRegionName());
			mirror.setRegionBody(rb);
		}
		if (src.getRegionBefore()!=null) {
			RegionBefore rBefore = getFactory().createRegionBefore();
			rBefore.setRegionName(src.getRegionBefore().getRegionName());
			rBefore.setExtent(src.getRegionBefore().getExtent());
			if (!swap) {
				rBefore.setStartIndent(src.getRegionBefore().getStartIndent());
				rBefore.setEndIndent(src.getRegionBefore().getEndIndent());
			}
			mirror.setRegionBefore(rBefore);
		}
		if (src.getRegionAfter()!=null) {
			RegionAfter rAfter = getFactory().createRegionAfter();
			rAfter.setRegionName(src.getRegionAfter().getRegionName());
			rAfter.setExtent(src.getRegionAfter().getExtent());
			rAfter.setDisplayAlign(src.getRegionAfter().getDisplayAlign());
			if (!swap) {
				rAfter.setStartIndent(src.getRegionAfter().getStartIndent());
				rAfter.setEndIndent(src.getRegionAfter().getEndIndent());
			}
			mirror.setRegionAfter(rAfter);
		}
		return mirror;
	}

	/** @since 17.1.0 */
	private static boolean oddEvenParityFix() {
		return org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.pgNumType.oddEvenParityFix", true);
	}

	/**
	 * The page masters of a merged run's parts whose top and bottom margins, header and footer
	 * distances, or own headers and footers differ from the part before's (CR-031 phases 2 and
	 * 3; {@link ConversionSectionWrapper#getPartVerticalMargins()}): for each, a
	 * page-sequence-master {@code <section>-p<m>} - one unbounded
	 * repeatable-page-master-alternatives, as fork CR-017 requires - over simple-page-masters
	 * which are the section's own with the part's vertical margins.  Word gives a page the
	 * vertical margins, and the headers and footers, of the section owning its first line
	 * (CR-031 D1, D3); the renderer picks these by the content a page starts with
	 * ({@code fox:page-sequence-master-reference}, placed by WordLayoutFixups.pageMastersByContent).
	 *
	 * <p>The page size, width and column count are the page-sequence's (CR-017 requires them to
	 * agree).  A part whose own headers and footers are the page-sequence's shares its region
	 * names and static content; one whose are not has region names of its own
	 * ({@link #partRegionSuffix}) and the FO exporters write its static content under them.  A
	 * part's first-page master is there where its own w:titlePg makes one, and the renderer
	 * uses it only on a page the part's first line opens (Word: a continuous section starting
	 * mid-page never prints its first-page header, CR-031 P4).  The extents are measured by the
	 * pre-pass, which writes these masters too (FOPAreaTreeHelper).</p>
	 *
	 * @since 17.3.1
	 */
	private static void addPartMasters(LayoutMasterSet lms, ConversionSectionWrapper section,
			String sectionName, boolean foliosInverted, boolean gutterAtTop, boolean mirrorMargins) {
		for (Map.Entry<Integer, org.docx4j.wml.SectPr.PgMar> part : section.getPartVerticalMargins().entrySet()) {
			String partName = sectionName + "-p" + part.getKey();
			PageDimensions dims = section.getPageDimensions().withVerticalMargins(part.getValue());
			// the part's own headers and footers, with region names of their own, where they are
			// not the page-sequence's (CR-031 phase 3)
			HeaderFooterPolicy own = section.getPartHeaderFooterPolicies().get(part.getKey());
			HeaderFooterPolicy hf = own != null ? own : section.getHeaderFooterPolicy();
			String regions = own != null ? partRegionSuffix(part.getKey()) : "";
			List<Object> items = lms.getSimplePageMasterOrPageSequenceMaster();
			if (hf.getFirstHeader()!=null || hf.getFirstFooter()!=null) {
				items.add(createSimplePageMaster(partName + "-firstpage", dims, "firstpage" + regions,
						(hf.getFirstHeader()!=null), (hf.getFirstFooter()!=null), gutterAtTop, mirrorMargins));
			}
			if (hf.getEvenHeader()!=null || hf.getEvenFooter()!=null) {
				items.add(createSimplePageMaster(partName + "-evenpage", dims, "evenpage" + regions,
						(hf.getEvenHeader()!=null), (hf.getEvenFooter()!=null), gutterAtTop, mirrorMargins));
			}
			if (hf.getDefaultHeader()!=null || hf.getDefaultFooter()!=null) {
				items.add(createSimplePageMaster(partName + "-default", dims, "default" + regions,
						(hf.getDefaultHeader()!=null), (hf.getDefaultFooter()!=null), gutterAtTop, mirrorMargins));
			} else {
				items.add(createSimplePageMaster(partName + "-simple", dims, "simple" + regions,
						true, true, gutterAtTop, mirrorMargins));
			}
			items.add(createPageSequenceMaster(hf, partName, foliosInverted, true));
		}
	}

	/** The suffix on the region names of a merged part whose headers and footers are its own:
	 *  {@code xsl-region-before-default-p2}, and so on.  The FO exporters name the part's
	 *  {@code fo:static-content} the same.  @since 17.3.1 */
	public static String partRegionSuffix(int part) {
		return "-p" + part;
	}

	private static PageSequenceMaster createPageSequenceMaster(HeaderFooterPolicy hf,
			String sectionName, boolean foliosInverted ) {
		return createPageSequenceMaster(hf, sectionName, foliosInverted, true);
	}

	/** @param firstPage whether the first page takes the first-page master where there is
	 *         one; false for a merged part's masters (addPartMasters).  @since 17.3.1 */
	private static PageSequenceMaster createPageSequenceMaster(HeaderFooterPolicy hf,
			String sectionName, boolean foliosInverted, boolean firstPage ) {

		boolean noHeadersFootersAfterFirstPage = true;
		
		PageSequenceMaster psm = getFactory().createPageSequenceMaster();
		psm.setMasterName(sectionName);
		
		RepeatablePageMasterAlternatives rpma = getFactory().createRepeatablePageMasterAlternatives();
		
		psm.getSinglePageMasterReferenceOrRepeatablePageMasterReferenceOrRepeatablePageMasterAlternatives().add(rpma);
		
		// has first header or footer?
		if (firstPage && (hf.getFirstHeader()!=null || hf.getFirstFooter()!=null)) {
			ConditionalPageMasterReference cpmr1 = getFactory().createConditionalPageMasterReference();
			cpmr1.setMasterReference(sectionName+"-firstpage");
			cpmr1.setPagePosition(PagePositionType.FIRST);
			rpma.getConditionalPageMasterReference().add(cpmr1);
		}

		if (hf.getEvenHeader()!=null || hf.getEvenFooter()!=null) {

			ConditionalPageMasterReference cpmr2 = getFactory().createConditionalPageMasterReference();
			cpmr2.setMasterReference(sectionName+"-evenpage");
			//cpmr2.setPagePosition(PagePositionType.FIRST);
			cpmr2.setOddOrEven(foliosInverted ? OddOrEvenType.ODD : OddOrEvenType.EVEN);
			rpma.getConditionalPageMasterReference().add(cpmr2);

			// the xslt outputs a "-default" page as the odd-page
			ConditionalPageMasterReference cpmr3 = getFactory().createConditionalPageMasterReference();
			cpmr3.setMasterReference(sectionName+"-default");
			//cpmr3.setPagePosition(PagePositionType.FIRST);
			cpmr3.setOddOrEven(foliosInverted ? OddOrEvenType.EVEN : OddOrEvenType.ODD);
			rpma.getConditionalPageMasterReference().add(cpmr3);
			
			noHeadersFootersAfterFirstPage = false;
		} else if (hf.getDefaultHeader()!=null || hf.getDefaultFooter()!=null) {
			
			ConditionalPageMasterReference cpmr4 = getFactory().createConditionalPageMasterReference();
			cpmr4.setMasterReference(sectionName+"-default");
			//cpmr4.setPagePosition(PagePositionType.FIRST);
			rpma.getConditionalPageMasterReference().add(cpmr4);			
			
			noHeadersFootersAfterFirstPage = false;
		}
		
		if (noHeadersFootersAfterFirstPage) {
			ConditionalPageMasterReference cpmr5 = getFactory().createConditionalPageMasterReference();
			cpmr5.setMasterReference(sectionName+"-simple");
			//cpmr5.setPagePosition(PagePositionType.FIRST);
			rpma.getConditionalPageMasterReference().add(cpmr5);						
		}
		
		return psm;
	}
	
	
	/** @since 17.1.0 */
	static boolean settingIsOn(AbstractWmlConversionContext context, String name) {
		try {
			org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart dsp =
					context.getWmlPackage().getMainDocumentPart().getDocumentSettingsPart();
			if (dsp==null || dsp.getJaxbElement()==null) return false;
			org.docx4j.wml.CTSettings settings = dsp.getJaxbElement();
			org.docx4j.wml.BooleanDefaultTrue b = "gutterAtTop".equals(name)
					? settings.getGutterAtTop() : settings.getMirrorMargins();
			return b!=null && b.isVal();
		} catch (Exception e) {
			log.debug("Couldn't read w:" + name + ": " + e.getMessage());
			return false;
		}
	}

	/**
	 * @param gutterAtTop w:settings/w:gutterAtTop
	 * @param mirrorMargins w:settings/w:mirrorMargins - together these decide which edge
	 *        w:pgMar/@w:gutter is added to (@since 17.1.0)
	 */
	/**
	 * The indent a running header and footer need when the page masters were built on a
	 * part of a merged run of continuous sections other than the one the page starts with
	 * (CR-001 batch 44, {@link PageDimensions#getHeaderFooterIndentStart()}).
	 *
	 * <p>It is written as {@code start-indent} and {@code end-indent} on
	 * {@code fo:region-before} / {@code fo:region-after}, which carries it to
	 * {@code WordLayoutFixups.headerFooterPartIndent}.  Those properties do not apply to
	 * these regions (XSL 1.1 §6.4.15 lists what does; only {@code fo:region-body} takes
	 * margins), so FOP is right to ignore them: measured on a page master with
	 * {@code start-indent="10pt" end-indent="10pt"} on its {@code fo:region-after}, the
	 * region's ipd is 525300 millipoints, the same as the {@code fo:region-before} beside
	 * it which carries none.  headerFooterPartIndent reads them back off the regions, puts
	 * them on the static content's own blocks, which is where XSL-FO puts such an inset,
	 * and removes them (CR-001 §6.6 item 25, corrected 2026-10-03).
	 *
	 * @since 17.2.0
	 */
	private static void headerFooterIndent(PageDimensions page, RegionBefore before, RegionAfter after) {
		int start = page.getHeaderFooterIndentStart();
		int end = page.getHeaderFooterIndentEnd();
		if (start == 0 && end == 0) return;
		String startPt = UnitsOfMeasurement.twipToBest(start);
		String endPt = UnitsOfMeasurement.twipToBest(end);
		if (before != null) {
			before.setStartIndent(startPt);
			before.setEndIndent(endPt);
		}
		if (after != null) {
			after.setStartIndent(startPt);
			after.setEndIndent(endPt);
		}
	}

	/**
	 * The left and right margins, twips, of a page of this section: w:pgMar's, swapped on an even page under
	 * w:mirrorMargins, the gutter added to the binding edge.  What the text is set from, and what a page border
	 * placed from the text is placed from (CR-101).
	 *
	 * @since 17.3.9 (until then inline in createSimplePageMaster, since 17.1.0)
	 */
	static int[] horizontalMarginsTwips(PageDimensions page, boolean gutterAtTop, boolean mirrorMargins,
			boolean evenPage) {
		int gutterTwips = page.getGutter();
		boolean gutterOnRight = !gutterAtTop && mirrorMargins && evenPage;

		/* w:settings/w:mirrorMargins: Word calls w:pgMar/@w:left the inside margin and
		 * @w:right the outside one, so on an even (left-hand) page they swap - and the
		 * binding edge, which is what @w:gutter widens, swaps with them.  Measured
		 * against Word 365 on a document whose three sectPr all say w:left="2268"
		 * w:right="1418": Word's even pages start at x=70.8 (the 1418-twip margin) and
		 * ours at 113.4 - 42.6pt out, on half the document's 42 pages.  @since 17.1.0 */
		boolean mirrored = mirrorMargins && evenPage;
		int insideTwips = page.getPgMar().getLeft().intValue();
		int outsideTwips = page.getPgMar().getRight().intValue();

		int marginLeftTwips = (mirrored ? outsideTwips : insideTwips)
				+ ((gutterAtTop || gutterOnRight) ? 0 : gutterTwips);
		int marginRightTwips = (mirrored ? insideTwips : outsideTwips)
				+ (gutterOnRight ? gutterTwips : 0);
		return new int[] { marginLeftTwips, marginRightTwips };
	}

	private static SimplePageMaster createSimplePageMaster( 
			String masterName, PageDimensions page, String appendRegionName, 
			boolean needBefore, boolean needAfter,
			boolean gutterAtTop, boolean mirrorMargins) {
		return createSimplePageMaster(masterName, page, appendRegionName, needBefore, needAfter,
				gutterAtTop, mirrorMargins, masterName!=null && masterName.endsWith("-evenpage"));
	}

	/**
	 * @param evenPage whether this master lays out Word's even (left-hand) pages, which
	 *        decides which edge the gutter goes on and, with mirrored margins, which of
	 *        w:pgMar's left and right is the inside one (@since 17.1.0)
	 */
	private static SimplePageMaster createSimplePageMaster( 
			String masterName, PageDimensions page, String appendRegionName, 
			boolean needBefore, boolean needAfter,
			boolean gutterAtTop, boolean mirrorMargins, boolean evenPage) {
		
		// This method uses dummy large extents
		// A later step fixes them.
		
		SimplePageMaster spm = getFactory().createSimplePageMaster();
		spm.setMasterName(masterName);
		
		// dimensions.  
		//   <w:pgSz w:w="12240" w:h="15840"/>
        //   <w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="708" w:footer="708" w:gutter="0"/>

		spm.setPageHeight( UnitsOfMeasurement.twipToBest(page.getPgSz().getH().intValue() ));
		spm.setPageWidth(  UnitsOfMeasurement.twipToBest(page.getPgSz().getW().intValue() ));
		
		/* w:pgMar/@w:gutter is extra binding margin, added to the left margin (or to the
		 * top with w:gutterAtTop; with mirrored margins it goes to the right on even
		 * pages).  PageDimensions.getWritableWidthTwips() already subtracts it, so the
		 * text column was the right width and started in the wrong place: measured on a
		 * document with w:left="851" w:gutter="567", Word puts every portrait line at
		 * x=70.9 (851 + 567 twips) where ours was at 42.5, -28.35pt on 222 pages.
		 * @since 17.1.0 */
		int gutterTwips = page.getGutter();
		int[] horizontal = horizontalMarginsTwips(page, gutterAtTop, mirrorMargins, evenPage);
		int marginLeftTwips = horizontal[0];
		int marginRightTwips = horizontal[1];

		/* A section whose w:cols declares a single w:col narrower than the margin box
		 * uses that width for its text: measured on a document whose margin box is
		 * 451.45pt and whose w:cols says <w:col w:w="8640"/> (432pt), Word centres on
		 * 288 where ours was 297.7 (+9.7pt on every centred line) and puts the right
		 * edge at 504 where ours was 523.45 (+19.45pt).  §7's unequal-columns table is
		 * only built for several w:col children, so a single narrow one fell through.
		 * @since 17.1.0 */
		/* The other half: a single w:col <em>wider</em> than the margin box widens the
		 * text past the right margin, and Word lets it overhang.  Measured on a 595.35pt
		 * page with 72pt margins (a 451.35pt margin box) whose w:cols says
		 * <w:col w:w="9560"/> (478pt): Word centres a heading on 311.15 where ours was
		 * 297.5, and puts a right-tabbed line's end at 535.4 where ours was 508.0 - a
		 * flat -27.4pt, which is 550 - 522.6 - and Word's page 2 was absorbed into our
		 * page 1.  The overhang is clamped at the page edge. @since 17.1.0 */
		int narrowing = page.getSingleColumnNarrowing();
		if (narrowing != 0) {
			marginRightTwips = Math.max(0, marginRightTwips + narrowing);
		}

		spm.setMarginLeft( UnitsOfMeasurement.twipToBest(marginLeftTwips) );
		spm.setMarginRight( UnitsOfMeasurement.twipToBest(marginRightTwips) );
		
		/* 
		 * Region before & after live in region body margins:
		 * 
		 * Per http://www.w3.org/TR/xsl/#fo_region-body
		 * 
		 * The body region should be sized and positioned within the fo:simple-page-master 
		 * so that there is room for the areas returned by the flow that is assigned to the 
		 * fo:region-body and for any desired side regions, that is, fo:region-before, 
		 * fo:region-after, fo:region-start and fo:region-end's that are to be placed on the same page. 
		 * 
		 * These side regions are positioned within the content-rectangle of the page-reference-area. 
		 * The margins on the fo:region-body are used to position the region-viewport-area for the 
		 * fo:region-body and to leave space for the other regions that surround the fo:region-body.
		 *                    ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
		 *                    
		 * The spacing between the last four regions and the fo:region-body is determined by subtracting 
		 * the relevant extent trait on the side regions from the trait that corresponds to the "margin-x" 
		 * property on the fo:region-body.
		 */
		RegionBody rb = getFactory().createRegionBody();		
		rb.setMarginLeft("0mm");
		rb.setMarginRight("0mm");

		rb.setColumnCount(String.valueOf(page.getColsNum())); //Number of Equal Width Columns
		rb.setColumnGap(UnitsOfMeasurement.twipToBest(page.getColsSpacing())); //Spacing Between Equal Width Columns

		/* w:sectPr/w:vAlign: Word aligns the section's content vertically in the text
		 * area (Page Setup > Layout > Vertical alignment).  display-align on
		 * fo:region-body is XSL 1.1's equivalent and FOP applies it, so a title page
		 * whose section says "center" is centred rather than sitting at the top:
		 * measured, every line of one such page was 112.5pt above Word's.
		 *
		 * "both" is vertical justification, which XSL-FO has no property for: Word
		 * keeps the first block at the top of the text area and the last at its
		 * bottom, sharing the slack between the blocks.  Measured on
		 * section-valign-bottom, whose three "both" sections Word opens at y=83.1 -
		 * the same as an unaligned section - and closes at the bottom margin, where
		 * display-align="center" put every line 300pt out.  The top is the half of it
		 * FO can express, so "both" is left at the region's default alignment.
		 * @since 17.1.0 */
		String vAlign = page.getVerticalAlign();
		if (vAlign!=null) {
			if ("center".equals(vAlign)) {
				rb.setDisplayAlign(org.plutext.jaxb.xslfo.DisplayAlignType.CENTER);
			} else if ("bottom".equals(vAlign)) {
				rb.setDisplayAlign(org.plutext.jaxb.xslfo.DisplayAlignType.AFTER);
			}
		}

		float halfPageHeight = page.getPgSz().getH().intValue()/40; // convert from twips, then * 0.5
		String halfPageHeightPts = halfPageHeight + "pt";  
		
		spm.setRegionBody(rb);
		
		if (needBefore) {
			//Header
			RegionBefore rBefore = getFactory().createRegionBefore();
			rBefore.setRegionName("xsl-region-before-"+appendRegionName);
			headerFooterIndent(page, rBefore, null);
			spm.setRegionBefore(rBefore);
			
			// Margin top on SPM is space between the page edge and the start of the header			
			int marginTopTwips 
				=  page.getHeaderMargin() + (gutterAtTop ? gutterTwips : 0);
			spm.setMarginTop( UnitsOfMeasurement.twipToBest(marginTopTwips ) );
			
			// Size header manually
			rBefore.setExtent( halfPageHeightPts); // A4 portrait is 297mm high
			
			
			// Leave room for this region in body margin
			rb.setMarginTop(halfPageHeightPts);
			
			
		} else {
			// No header.  A negative w:pgMar/@w:top means the body starts |top| from the
			// page edge (§7, FOPAreaTreeHelper); a negative FO margin would put it off
			// the page.  @since 17.1.0
			spm.setMarginTop( UnitsOfMeasurement.twipToBest(
					Math.abs(page.getPgMar().getTop().intValue()) + (gutterAtTop ? gutterTwips : 0) ) );
		}

		if (needAfter) {
			// Footer
			RegionAfter rAfter = getFactory().createRegionAfter();
			rAfter.setRegionName("xsl-region-after-"+appendRegionName);
			headerFooterIndent(page, null, rAfter);
			spm.setRegionAfter(rAfter);
			
			int marginBottomTwips= page.getFooterMargin();
			spm.setMarginBottom( UnitsOfMeasurement.twipToBest(marginBottomTwips) );
			
			// Size footer manually
			rAfter.setExtent( halfPageHeightPts); // A4 portrait is 297mm high
					
			// Leave room for this region in body margin
			rb.setMarginBottom(halfPageHeightPts );
			
		} else {
			// No footer; a negative w:pgMar/@w:bottom as above
			spm.setMarginBottom( UnitsOfMeasurement.twipToBest(
					Math.abs(page.getPgMar().getBottom().intValue())) );
		}
		
		return spm;
	}


	private static ObjectFactory getFactory() {
		if (factory == null) factory = new ObjectFactory();
		return factory;
	}

}
