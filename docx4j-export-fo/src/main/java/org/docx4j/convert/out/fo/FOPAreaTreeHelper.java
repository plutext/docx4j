package org.docx4j.convert.out.fo;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jakarta.xml.bind.JAXBElement;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.ParserConfigurationException;

import org.apache.fop.apps.FOPException;
import org.apache.fop.apps.FOUserAgent;
import org.apache.fop.apps.FopFactory;
import org.apache.fop.apps.FopFactoryBuilder;
import org.apache.fop.apps.MimeConstants;
import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.TraversalUtil;
import org.docx4j.jaxb.McMode;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ConversionFeatures;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.ConversionSectionWrapper;
import org.docx4j.convert.out.common.ConversionSectionWrappers;
import org.docx4j.convert.out.common.Exporter;
import org.docx4j.convert.out.fo.renderers.FORendererApacheFOP;
import org.docx4j.convert.out.fo.renderers.NonCachingPdfDocumentHandlerConfigurator;
import org.docx4j.convert.out.fopconf.Fonts.Font;
import org.docx4j.convert.out.fopconf.Fop;
import org.docx4j.convert.out.fopconf.Fop.Renderers.Renderer;
import org.docx4j.finders.SectPrFinder;
import org.docx4j.fonts.fop.util.FopConfigUtil;
import org.docx4j.jaxb.Context;
import org.docx4j.model.structure.PageDimensions;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.HpsMeasure;
import org.docx4j.wml.P;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase;
import org.docx4j.wml.ParaRPr;
import org.docx4j.wml.R;
import org.docx4j.wml.RPr;
import org.docx4j.wml.SectPr;
import org.docx4j.wml.Text;
import org.plutext.jaxb.xslfo.LayoutMasterSet;
import org.plutext.jaxb.xslfo.PageSequenceMaster;
import org.plutext.jaxb.xslfo.SimplePageMaster;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/**
 * Helper to correctly size header/footer areas in PDF output.
 * 
 * @author jharrop
 * @since 3.1.0
 *
 */
public class FOPAreaTreeHelper {
	
	protected static Logger log = LoggerFactory.getLogger(FOPAreaTreeHelper.class);
	

    /**
     * Since we start with headers/footers which each take up approx half the page,
     * there is little room for the body content (which would result in many pages,
     * and unnecessary processing).
     * 
     * At the same time, we need enough body content to produce first page, odd page,
     * and even page for each section.
     * 
     * So this method replaces the existing body content with content which is sufficient
     * for our needs.  This method isn't essential, but it should make things faster.
     * 
     * It leaves the headers/footers untouched, since it is those which we're 
     * most interested in at this point.
     *  
     * @param hfPkg
     */
    static void trimContent(WordprocessingMLPackage hfPkg)   {
    	trimContent(hfPkg, false);
    }

    /**
     * @param partPages whether each continuous section's fillers start a page (behind a
     *        break-only paragraph, which does not stop the section being merged -
     *        ConversionSectionWrapperFactory.startsPage), so that a merged part owns a page
     *        and its page masters, chosen by content, are measured (CR-031 phase 3; only
     *        where the renderer chooses masters by content)
     * @since 17.3.1
     */
    static void trimContent(WordprocessingMLPackage hfPkg, boolean partPages)   {
    	
    	// Find the sectPrs
    	SectPrFinder sf = new SectPrFinder(hfPkg.getMainDocumentPart());
		try {
			new TraversalUtil(hfPkg.getMainDocumentPart().getContents(), sf);
		} catch (Docx4JException e) {
			// TODO Auto-generated catch block
			log.error(e.getMessage(), e);
		}  
		
		List<SectPr> sectPrList = sf.getSectPrList();
		
		// Was there a body level one?
		if (hfPkg.getMainDocumentPart().getJaxbElement().getBody().getSectPr()!=null) {
			//then delete the first entry (which is where SectPrFinder put it)
			sectPrList.remove(0);  
		}
		
		// Now generate content; let's use
		P filler = createFillerP();
		List<Object> contents = hfPkg.getMainDocumentPart().getContent();

		/* The page masters this pass measures must be the ones the real pass builds,
		 * and ConversionSectionWrapperFactory decides whether a continuous section
		 * is merged into the sequence before it partly on the paragraph which opens it
		 * (startsPage: one which breaks the page keeps its section apart).  The
		 * fillers below carry no such break, so the trimmed package merged where the
		 * document does not, its masters were named differently, and the real masters
		 * were left with the half-page defaults: measured, a 179-page document came
		 * out as 1,429 pages.  So a section which opens with a page break in the
		 * document opens with one here too.  @since 17.2.0 */
		java.util.Set<SectPr> followedByPageStart = java.util.Collections.newSetFromMap(
				new java.util.IdentityHashMap<SectPr, Boolean>());
		List<Object> flat = new ArrayList<Object>();
		flatten(contents, flat);
		for (int i = 0; i + 1 < flat.size(); i++) {
			Object o = XmlUtils.unwrap(flat.get(i));
			if (o instanceof P && ((P) o).getPPr() != null && ((P) o).getPPr().getSectPr() != null
					&& org.docx4j.convert.out.common.wrappers.ConversionSectionWrapperFactory
							.startsPage(hfPkg, flat.get(i + 1))) {
				followedByPageStart.add(((P) o).getPPr().getSectPr());
			}
		}
		contents.clear();
		boolean breakFirst = false;
		
		boolean first = true;
		for (SectPr sectPr : sectPrList) {
			
			if (partPages && !first && !breakFirst && isContinuous(sectPr)) contents.add(createBreakOnlyP());
			first = false;
			contents.add(breakFirst ? createBreakingFillerP() : filler);
			contents.add(filler);
			contents.add(filler);
			contents.add(filler);
			breakFirst = followedByPageStart.contains(sectPr);
			
			// We expect to cause, in due course, something like:
			// WARN org.apache.fop.apps.FOUserAgent .processEvent line 97 - 
			//          The contents of fo:region-body on page 6 exceed its viewport 
			//          by 29068 millipoints. (See position 1:1038)


			// now add the sectPr
	    	P p = Context.getWmlObjectFactory().createP(); 
    	    PPr ppr = Context.getWmlObjectFactory().createPPr(); 
    	    p.setPPr(ppr);
    	    ppr.setSectPr(sectPr);
    	    
			contents.add(p);
			
		}
		
		// Add content before the body level sectPr
		if (hfPkg.getMainDocumentPart().getJaxbElement().getBody().getSectPr()!=null) {

			if (partPages && !first && !breakFirst
					&& isContinuous(hfPkg.getMainDocumentPart().getJaxbElement().getBody().getSectPr())) {
				contents.add(createBreakOnlyP());
			}
			contents.add(breakFirst ? createBreakingFillerP() : filler);
			contents.add(filler);
			contents.add(filler);
			contents.add(filler);
			
		}
    }
    
    /**
     * Take the floating drawings out of the headers and footers we are about to
     * measure.
     *
     * <p>Word does not size a header or footer around an anchored object: the object is
     * out of the flow, positioned where its anchor says, and the region is as tall as
     * its in-flow paragraphs.  We laid the picture out in the flow and charged its
     * height to the region.  Measured against Word 365: a header whose one paragraph
     * holds only a <code>wrapSquare</code> anchor - <code>w:pgMar/@w:top=1394</code>
     * (69.7pt), <code>w:header=283</code> (14.15pt) - has Word's body top at 69.7,
     * where our <code>region-before extent="90.453pt"</code> put it at 104.6, +34.7pt
     * on every line and a spurious second page; and a header holding one
     * <code>wrapTopAndBottom</code> picture 54.35pt tall came out as
     * <code>extent="114.054pt"</code>, exactly 54.5pt more than Word, and 3 Word pages
     * became 4.</p>
     *
     * <p>Only the measurement is affected - hfPkg is the pre-pass's own copy, and the
     * real render still paints and positions the picture.</p>
     *
     * @since 17.1.0
     */
    static void dropFloatingDrawingsFromHeadersFooters(WordprocessingMLPackage hfPkg) {

    	if (!Docx4jProperties.getProperty(
    			"docx4j.convert.out.fo.headerExtent.ignoreFloatingObjects", true)) return;

    	org.docx4j.openpackaging.parts.relationships.RelationshipsPart relPart
    		= hfPkg.getMainDocumentPart().getRelationshipsPart();
    	if (relPart==null) return;
    	/* From mode 15 Word lays a header's or footer's text round a shape it wraps top and bottom (or square, too wide
    	 * for text beside it) as the body's, and the region grows by its band, which WordLayoutFixups.regionBand
    	 * reserves: such a drawing stays in the copy measured (CR-086 phase 4c, findings 17).  @since 17.3.7 */
    	boolean keepWrapped = false;
    	long column = 0, body = 0; // twips
    	try {
    		keepWrapped = org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart.getCompatibilityMode(hfPkg) >= 15;
    		java.util.List<org.docx4j.model.structure.SectionWrapper> sections = hfPkg.getDocumentModel().getSections();
    		if (keepWrapped && !sections.isEmpty()) {
    			org.docx4j.model.structure.PageDimensions page = sections.get(sections.size() - 1).getPageDimensions();
    			column = page.getWritableWidthTwips();
    			body = page.getPgSz().getH().longValue() - Math.abs(page.getPgMar().getTop().longValue())
    					- Math.abs(page.getPgMar().getBottom().longValue());
    		}
    	} catch (RuntimeException e) {
    		log.warn(e.getMessage());
    	}
    	for (org.docx4j.relationships.Relationship rs : relPart.getRelationships().getRelationship()) {
    		Object hdrFtr = null;
    		try {
	    		if (org.docx4j.openpackaging.parts.relationships.Namespaces.HEADER.equals(rs.getType())) {
	    			hdrFtr = ((org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart)relPart.getPart(rs)).getJaxbElement();
	    		} else if (org.docx4j.openpackaging.parts.relationships.Namespaces.FOOTER.equals(rs.getType())) {
	    			hdrFtr = ((org.docx4j.openpackaging.parts.WordprocessingML.FooterPart)relPart.getPart(rs)).getJaxbElement();
	    		}
    		} catch (RuntimeException e) {
    			log.warn(e.getMessage());
    		}
    		if (hdrFtr==null) continue;
    		/* Only the header's own paragraphs, not a paragraph in a table it holds: a
    		 * cell's height is the row's, and taking an anchored picture out of one
    		 * shortened letterhead tables Word does size around.  Measured: doing it
    		 * everywhere cost 0.043 and a page on a 27-page document and 0.022 on
    		 * another, where restricting it to the header's own paragraphs keeps both
    		 * page-count fixes and loses neither. */
    		// CR-021: ALL - rewrites the exporter's copy, so floats are removed from every branch
    		FloatingDrawingRemover remover = new FloatingDrawingRemover(keepWrapped, column, body);
    		remover.setMcMode(McMode.ALL);
    		try {
	    		for (Object child : ((org.docx4j.wml.ContentAccessor)hdrFtr).getContent()) {
	    			remover.apply(XmlUtils.unwrap(child));
	    		}
	    		dropEdgeSpacingOfEmptiedParagraphs(((org.docx4j.wml.ContentAccessor)hdrFtr).getContent(), remover);
    		} catch (RuntimeException e) {
    			log.warn(e.getMessage(), e);
    		}
    	}
    }

    /**
     * A paragraph whose only content was a floating drawing is empty once the drawing is
     * gone, and its space at the region's edge is not charged: the space-before of the
     * part's first block, and - where nothing in the part paints any more - the
     * space-after of its last.  WordLayoutFixups retains the edge spacing of an empty
     * header or footer paragraph (Word reserves it, 4117), so it is taken out here for
     * the paragraphs the measurement emptied, which keeps what the pre-pass measured for
     * them: retaining it put a document's spurious second page back (17.1.0).
     */
    private static void dropEdgeSpacingOfEmptiedParagraphs(List<Object> content, FloatingDrawingRemover remover) {
    	if (remover.emptied.isEmpty()) return;
    	List<Object> blocks = new ArrayList<Object>();
    	flatten(content, blocks);
    	if (blocks.isEmpty()) return;
    	Object first = XmlUtils.unwrap(blocks.get(0));
    	if (remover.emptied.contains(first)) zeroSpacing((org.docx4j.wml.P)first, true);
    	for (Object b : blocks) {
    		if (remover.paints(b, new ArrayList<Object>())) return;
    	}
    	Object last = XmlUtils.unwrap(blocks.get(blocks.size() - 1));
    	if (last instanceof org.docx4j.wml.P) zeroSpacing((org.docx4j.wml.P)last, false);
    }

    private static void zeroSpacing(org.docx4j.wml.P p, boolean before) {
    	org.docx4j.wml.ObjectFactory wmlF = org.docx4j.jaxb.Context.getWmlObjectFactory();
    	if (p.getPPr() == null) p.setPPr(wmlF.createPPr());
    	org.docx4j.wml.PPrBase.Spacing sp = p.getPPr().getSpacing();
    	if (sp == null) {
    		sp = wmlF.createPPrBaseSpacing();
    		p.getPPr().setSpacing(sp);
    	}
    	if (before) {
    		sp.setBefore(java.math.BigInteger.ZERO);
    		sp.setBeforeAutospacing(Boolean.FALSE);
    	} else {
    		sp.setAfter(java.math.BigInteger.ZERO);
    		sp.setAfterAutospacing(Boolean.FALSE);
    	}
    }

    private static class FloatingDrawingRemover extends TraversalUtil.CallbackImpl {

    	/** The paragraphs whose whole content was floating, emptied by this remover. */
    	final java.util.Set<Object> emptied = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());

    	/** From mode 15: keep a drawing wrapped top and bottom, or square at least 0.6 of the column (twips) wide,
    	 *  relative to its paragraph, no taller than the page's body (twips) (WordLayoutFixups.regionBand).  */
    	private final boolean keepWrapped;
    	private final long column;
    	private final long body;

    	FloatingDrawingRemover() {
    		this(false, 0, 0);
    	}

    	FloatingDrawingRemover(boolean keepWrapped, long column, long body) {
    		this.keepWrapped = keepWrapped;
    		this.column = column;
    		this.body = body;
    	}

		@Override
		public List<Object> apply(Object o) {
			/* Only a paragraph whose *whole* content is floating: where the paragraph
			 * also carries text or an inline picture, its own height already covers the
			 * anchored one in most layouts, and dropping the anchor from the measurement
			 * shortened headers Word does reserve for.  Measured on the corpus: taking
			 * every anchored drawing out cost 0.043 and a page on one document and 0.022
			 * on another, where restricting it to an anchor-only paragraph keeps the two
			 * page-count fixes it buys. */
			if (o instanceof org.docx4j.wml.P) {
				org.docx4j.wml.P p = (org.docx4j.wml.P)o;
				List<Object> floating = new ArrayList<Object>();
				if (!paints(p, floating) && !floating.isEmpty()) {
					for (Object d : floating) removeFrom(p, d);
					emptied.add(p);
				}
			}
			return null;
		}

		/** Whether this content paints anything other than a floating drawing; the
		 *  floating ones it finds are collected. */
		private boolean paints(Object o, List<Object> floating) {
			o = XmlUtils.unwrap(o);
			if (o == null) return false;
			if (o instanceof org.docx4j.wml.Drawing) {
				if (isFloating((org.docx4j.wml.Drawing)o)) {
					floating.add(o);
					return false;
				}
				return true;
			}
			if (o instanceof org.docx4j.wml.Text) {
				String v = ((org.docx4j.wml.Text)o).getValue();
				return v != null && v.trim().length() > 0;
			}
			if (o instanceof org.docx4j.wml.Pict
					|| o instanceof org.docx4j.wml.Tbl
					|| o instanceof org.docx4j.wml.CTSimpleField
					|| o instanceof org.docx4j.wml.FldChar
					|| o instanceof org.docx4j.wml.R.Sym
					|| o instanceof org.docx4j.wml.CTObject) {
				return true;
			}
			List<Object> children;
			try {
				children = TraversalUtil.getChildrenImpl(o, McMode.ALL); // CR-021: ALL - rewrites the exporter's copy
			} catch (RuntimeException e) {
				return true;
			}
			if (children == null) return false;
			boolean paints = false;
			for (Object child : children) {
				if (paints(child, floating)) paints = true;
			}
			return paints;
		}

		/** Remove this drawing wherever it sits below the paragraph. */
		private boolean removeFrom(Object parent, Object drawing) {
			List<Object> children;
			try {
				children = TraversalUtil.getChildrenImpl(parent, McMode.ALL); // CR-021: ALL - rewrites the exporter's copy
			} catch (RuntimeException e) {
				return false;
			}
			if (children == null) return false;
			for (java.util.Iterator<Object> it = children.iterator(); it.hasNext(); ) {
				Object raw = it.next();
				if (XmlUtils.unwrap(raw) == drawing) {
					it.remove();
					return true;
				}
			}
			for (Object child : new ArrayList<Object>(children)) {
				if (removeFrom(XmlUtils.unwrap(child), drawing)) return true;
			}
			return false;
		}

		private boolean isFloating(org.docx4j.wml.Drawing d) {
			for (Object o : d.getAnchorOrInline()) {
				Object u = XmlUtils.unwrap(o);
				if (u instanceof org.docx4j.dml.wordprocessingDrawing.Anchor) {
					return !(keepWrapped && wrapsInRegionFlow((org.docx4j.dml.wordprocessingDrawing.Anchor) u));
				}
			}
			return false;
		}

		private boolean wrapsInRegionFlow(org.docx4j.dml.wordprocessingDrawing.Anchor a) {
			org.docx4j.dml.wordprocessingDrawing.STRelFromV relV
					= a.getPositionV() == null ? null : a.getPositionV().getRelativeFrom();
			if (relV != null && relV != org.docx4j.dml.wordprocessingDrawing.STRelFromV.PARAGRAPH
					&& relV != org.docx4j.dml.wordprocessingDrawing.STRelFromV.LINE) {
				return false;
			}
			if (body > 0 && a.getExtent() != null && a.getExtent().getCy() > body * 635) return false;
			if (a.getWrapTopAndBottom() != null) return true;
			if (a.getWrapSquare() == null && a.getWrapTight() == null && a.getWrapThrough() == null) return false;
			// square: as wide as WordLayoutFixups takes for no text beside it (an extent in EMU, 635 a twip)
			return column <= 0 || a.getExtent() == null || a.getExtent().getCx() >= 0.6 * column * 635;
		}
    }

    /** The block-level content, with block-level content controls unwrapped (the
     *  section factory removes them before it looks at the body).  @since 17.2.0 */
    private static void flatten(List<Object> content, List<Object> out) {
    	for (Object o : content) {
    		Object u = XmlUtils.unwrap(o);
    		if (u instanceof org.docx4j.wml.SdtBlock) {
    			org.docx4j.wml.SdtBlock sdt = (org.docx4j.wml.SdtBlock) u;
    			if (sdt.getSdtContent() != null) flatten(sdt.getSdtContent().getContent(), out);
    		} else {
    			out.add(o);
    		}
    	}
    }

    /** A filler which opens a page, standing in for a paragraph whose
     *  w:pageBreakBefore keeps its continuous section its own page-sequence.  @since 17.2.0 */
    /** Whether a section's w:type is continuous.  @since 17.3.1 */
    private static boolean isContinuous(SectPr sectPr) {
    	return sectPr != null && sectPr.getType() != null && "continuous".equals(sectPr.getType().getVal());
    }

    /** A paragraph holding nothing but a page break: the next filler opens a page, and the
     *  continuous section it begins is still merged.  @since 17.3.1 */
    private static P createBreakOnlyP() {
    	org.docx4j.wml.ObjectFactory f = Context.getWmlObjectFactory();
    	P p = f.createP();
    	R r = f.createR();
    	org.docx4j.wml.Br br = f.createBr();
    	br.setType(org.docx4j.wml.STBrType.PAGE);
    	r.getContent().add(br);
    	p.getContent().add(r);
    	return p;
    }

    private static P createBreakingFillerP() {
    	P p = createFillerP();
    	p.getPPr().setPageBreakBefore(Context.getWmlObjectFactory().createBooleanDefaultTrue());
    	return p;
    }

    private static P createFillerP() {

    	org.docx4j.wml.ObjectFactory wmlObjectFactory = Context.getWmlObjectFactory();

    	P p = wmlObjectFactory.createP(); 
    	    // Create object for pPr
    	    PPr ppr = wmlObjectFactory.createPPr(); 
    	    p.setPPr(ppr); 
    	        // Create object for rPr
    	        ParaRPr pararpr = wmlObjectFactory.createParaRPr(); 

    	        // Create object for spacing
    	        PPrBase.Spacing pprbasespacing = wmlObjectFactory.createPPrBaseSpacing(); 
    	        ppr.setSpacing(pprbasespacing); 
    	            pprbasespacing.setBefore( BigInteger.valueOf( 800) ); 
    	            pprbasespacing.setAfter( BigInteger.valueOf( 800) ); 
    	    // Create object for r
    	    R r = wmlObjectFactory.createR(); 
    	    p.getContent().add( r); 
    	        // Create object for rPr
    	        RPr rpr = wmlObjectFactory.createRPr(); 
    	        r.setRPr(rpr); 
    	            // Create object for sz
    	            HpsMeasure hpsmeasure3 = wmlObjectFactory.createHpsMeasure();
    	            rpr.setSz(hpsmeasure3);
    	                hpsmeasure3.setVal( BigInteger.valueOf( 96) );

    	            /* The document's own rPrDefault may hide every run: a corpus document
    	             * whose styles.xml/docDefaults carries <w:vanish/> produced an empty
    	             * <fo:flow/>, which is invalid FO, so the extent pre-pass threw and the
    	             * half-page defaults survived - 3 Word pages came out as 35, each
    	             * holding two or three lines in a 24pt strip.  These paragraphs are
    	             * ours and only their height matters, so the defaults are overridden
    	             * here.  @since 17.1.0 */
    	            BooleanDefaultTrue notHidden = wmlObjectFactory.createBooleanDefaultTrue();
    	            notHidden.setVal(Boolean.FALSE);
    	            rpr.setVanish(notHidden);
    	            BooleanDefaultTrue notWebHidden = wmlObjectFactory.createBooleanDefaultTrue();
    	            notWebHidden.setVal(Boolean.FALSE);
    	            rpr.setWebHidden(notWebHidden);

    	        // Create object for t (wrapped in JAXBElement) 
    	        Text text = wmlObjectFactory.createText(); 
    	        JAXBElement<org.docx4j.wml.Text> textWrapped = wmlObjectFactory.createRT(text); 
    	        r.getContent().add( textWrapped); 
    	            /* A space, not words: this paragraph is our own, and only its height
    	             * matters (we measure the header and footer regions, not this one).
    	             * It is formatted in the document's default font, which may well be an
    	             * embedded subset containing only the characters the author typed - so
    	             * asking it for arbitrary letters just produces "Glyph not available"
    	             * warnings about text which isn't in the document.
    	             * @since 17.0.3 */
    	            text.setValue( " "); 
    	            text.setSpace( "preserve"); 

    	return p;
    }    
	
    
    static org.w3c.dom.Document getAreaTreeViaFOP(WordprocessingMLPackage hfPkg, boolean useXSLT, FOSettings foSettingsOverall) throws Docx4JException, ParserConfigurationException, SAXException, IOException  {

    	// Currently FOP dependent!  But an Antenna House version ought to be feasible.
    	
        FOSettings foSettingsHere = Docx4J.createFOSettings();
        foSettingsHere.setFopConfig(foSettingsOverall.getFopConfig());
        
		FopFactory fopFactory = (FopFactory)foSettingsOverall.getSettings().get(FORendererApacheFOP.FOP_FACTORY);        
		if (Docx4jProperties.getProperty("docx4j.convert.out.fo.renderers.ConfiguredPDFDocumentHandler", true) 
				&& fopFactory !=null ) {
			
			// use fopFactory
			
		} else {
			
			if (Docx4jProperties.getProperty("docx4j.convert.out.fo.renderers.ConfiguredPDFDocumentHandler", true)) {
				log.warn("ConfiguredPDFDocumentHandler is true, but no FopFactory found in FOSettings; creating.. ");
			}
        
	        /* OLD APPROACH: 
	         * Note to user: in this case, create a new fopFactory for each export.
	         * 
	         * Here is where fonts are first configured in a FopFactory.
	         * These are cached by FOP; on a per renderer basis.
	         * 
	         * So if you set up FopFactory using a config which defines
	         * fonts for "application/pdf" only, but the renderer is
	         * actually application/X-fop-areatree (as it is here),
	         * then you'll only get the default fonts here, and worse,
	         * later on for "application/pdf".
	         * 
	         * In other words, with 
	         * 
			    <renderers>
			        <renderer mime="application/pdf">
			            <fonts>
			            
			   as opposed to application/X-fop-areatree
			   
			   FOP will say:
			   
			   DEBUG FOP 696 - No user configuration found for MIME type application/X-fop-areatree
			   
	         * So we use a distinct FopFactory here, and better, specifically configure
	         * fonts for renderer application/X-fop-areatree             
	         */
	
	        // no need to clone, as long as we remember to change it back again
			Renderer renderer = FopConfigUtil.get(foSettingsOverall.getFopConfig().getRenderers(), "application/pdf");
	        renderer.setMime(MimeConstants.MIME_FOP_AREA_TREE);
	        //  ERROR org.apache.fop.apps.FOUserAgent 103 - The simulate-style property is only supported in PDF.
		    List<Font> simulateStyleFonts = new ArrayList<Font>();
	        if (Docx4jProperties.getProperty("docx4j.fonts.fop.util.FopConfigUtil.simulate-style", false)) {        	
	        	// Need to set to false        	
	        	for (Font f : renderer.getFonts().getFont()) {
	        		if (f.isSimulateStyle()) {
	        			f.setSimulateStyle(false);
				        simulateStyleFonts.add(f);
	        		}
	        	}
	        }
	        
	        // Unfortunately, need a fopFactory here so we don't mess up temp embedded font config
			try {
				FopFactoryBuilder fopFactoryBuilder = FORendererApacheFOP.getFopFactoryBuilder(foSettingsHere) ;
				fopFactory = fopFactoryBuilder.build();
			} catch (FOPException e) {
				throw new Docx4JException("FOUserAgent issue", e);
			}
	        
			// change it back
			renderer.setMime(FOSettings.MIME_PDF);
	        for (Font f : simulateStyleFonts) {
	            f.setSimulateStyle(true);
	        }
        
		}
	    FOUserAgent foUserAgent = FORendererApacheFOP.getFOUserAgent(foSettingsHere, fopFactory);
                
        foSettingsHere.setOpcPackage(hfPkg);
        foSettingsHere.setApacheFopMime(MimeConstants.MIME_FOP_AREA_TREE);
        
        foSettingsHere.setLayoutMasterSetCalculationInProgress(true); // avoid recursion
        
//        foSettings.getFeatures().add(ConversionFeatures.PP_PDF_APACHEFOP_DISABLE_PAGEBREAK_LIST_ITEM); // in 3.0.1, this is off by default
        
        // Since hfPkg is already a clone, we don't need PP_COMMON_DEEP_COPY
        // Plus it invokes setFontMapper, which does processEmbeddings again, and those fonts aren't much use to us here
        foSettingsHere.getFeatures().remove(ConversionFeatures.PP_COMMON_DEEP_COPY);
        foSettingsHere.getFeatures().remove(ConversionFeatures.PP_COMMON_CONTAINERIZATION);        
        
        if (log.isDebugEnabled()) {
            log.debug("AreaTree: " + foSettingsHere.getFeatures());
        	foSettingsHere.setFoDumpFile(new java.io.File(System.getProperty("user.dir") + "/hf.fo"));
        }
        
        InputStream is;
        try (ByteArrayOutputStream os = new ByteArrayOutputStream()) {

        	Exporter<FOSettings> exporter;
            if (useXSLT) {
                exporter = FOExporterXslt.getInstance();     // XSLT: Fully featured
            } else {
            	exporter = FOExporterVisitor.getInstance();  // Non XSLT: Faster, but fewer features
            }            
            exporter.export(foSettingsHere, os);  
            
//            byte[] bytes = os.toByteArray();
//            System.out.print(new String(bytes, StandardCharsets.UTF_8));
            
            is = new ByteArrayInputStream(removeInvalidXmlCharacters(os.toByteArray()));            
        }        
		DocumentBuilder builder = XmlUtils.getNewDocumentBuilder();
		return builder.parse(is);
    }	

    /** Remove characters which aren't legal in XML.
     *
     *  FOP writes the text it laid out into the area tree, and where the font has no glyph
     *  for a character, what it writes is CharUtilities.NOT_A_CHARACTER (U+FFFF).  That
     *  isn't a legal XML character, so the area tree fails to parse, and we lose the header
     *  and footer extents altogether: fixExtents catches the exception and leaves the
     *  layout master set with its (much too large) defaults.
     *
     *  A document which embeds a subsetted font is enough to provoke this, since the subset
     *  contains only the characters the author actually typed.  We only want the geometry
     *  from the area tree, so simply drop these characters.
     *
     * @since 17.0.3
     */
    private static byte[] removeInvalidXmlCharacters(byte[] areaTree) {

    	String s = new String(areaTree, StandardCharsets.UTF_8);
    	StringBuilder sb = null;  // created only if there is something to remove
    	for (int i=0; i<s.length(); i++) {
    		char c = s.charAt(i);
    		// XML 1.0: #x9 | #xA | #xD | [#x20-#xD7FF] | [#xE000-#xFFFD] | [#x10000-#x10FFFF]
    		boolean valid = (c=='\t' || c=='\n' || c=='\r'
    				|| (c>='\u0020' && c<='\uD7FF')
    				|| (c>='\uE000' && c<='\uFFFD')
    				|| Character.isSurrogate(c));  // a surrogate pair is >= #x10000
    		if (valid) {
    			if (sb!=null) sb.append(c);
    		} else {
    			if (sb==null) sb = new StringBuilder(s.length()).append(s, 0, i);
    			if (log.isDebugEnabled()) {
    				log.debug("Dropping 0x" + Integer.toHexString(c) + " from the area tree");
    			}
    		}
    	}
    	if (sb==null) return areaTree;
    	log.debug("Area tree contained characters which aren't legal in XML; dropped them.");
    	return sb.toString().getBytes(StandardCharsets.UTF_8);
    }
    
    /**
     * 
     * The area tree contains the information required to calculate how tall each header and footer should be.
     * 
     * The method performs the calculation (summing block/@bpda) for each region.
     * 
     * @param areaTree
     * @param headerBpda
     * @param footerBpda
     */
    static void calculateHFExtents(org.w3c.dom.Document areaTree, Map<String, Integer> headerBpda, Map<String, Integer> footerBpda) {
    	
    	if (log.isDebugEnabled()) {
    		log.debug(XmlUtils.w3CDomNodeToString(areaTree));
    	}
    	
    	/*
			<areaTree version="2.0">
			  <pageSequence>
			    <pageViewport bounds="0 0 595440 841680" formatted-nr="1" key="P1" nr="1" simple-page-master-name="s1-default">
			      <page>
			        <regionViewport bap="0 0 0 0" bpd="4067716" bpda="4067716" ipd="451440" ipda="451440" is-viewport-area="true" rect="72000 18000 451440 4067716">
			          <regionBefore bap="0 0 0 0" bpd="4067716" bpda="4067716" ctm="[1.0 0.0 0.0 1.0 72000.0 18000.0]" ipd="451440" ipda="451440" is-reference-area="true" name="xsl-region-before-default">
			            <block bap="0 0 0 0" bpd="51888" bpda="63226" ipd="451440" ipda="451440" space-after="11338">
			              <lineArea bap="0 0 0 0" bpd="49863" bpda="51888" ipd="451440" ipda="451440" space-after="1013" space-before="1012" start-indent="331440">
			                <inlineparent bap="0 0 0 0" bpd="8325" bpda="8325" ipd="120000" ipda="120000" offset="41538">
			                  <viewport bap="0 0 0 0" bpd="48000" bpda="48000" ipd="120000" ipda="120000" offset="-41538" pos="0 0 120000 48000">
			                    <image bap="0 0 0 0" bpd="0" ipd="0" url="file:/C:/Users/jharrop/AppData/Local/Temp/e0f5fd14-fbda-4d1a-8172-735c5aeec001image1.jpeg"/>
			                  </viewport>
			                </inlineparent>
			              </lineArea>
			            </block>
			            <block bap="0 0 0 0" bpd="10350" bpda="10350" ipd="451440" ipda="451440">
			              <lineArea bap="0 0 0 0" bpd="8325" bpda="10350" end-indent="448938" ipd="451440" ipda="451440" space-after="1013" space-before="1012">
			                <text bap="0 0 0 0" baseline="6462" bpd="8325" bpda="8325" color="#000000" font-name="sans-serif" font-size="9000" font-style="normal" font-weight="400" ipd="2502" ipda="2502" offset="0">
			                  <space> </space>
			                </text>
			              </lineArea>
			            </block>
			          </regionBefore>
			        </regionViewport>
			        <regionViewport bap="0 0 0 0" bpd="411023" bpda="411023" ipd="451440" ipda="451440" is-viewport-area="true" rect="72000 412657 451440 411023">
			          <regionAfter bap="0 0 0 0" bpd="411023" bpda="411023" ctm="[1.0 0.0 0.0 1.0 72000.0 412657.0]" ipd="451440" ipda="451440" is-reference-area="true" name="xsl-region-after-default">
    	 */
    	
		// for each pageSequence
    	for (int i = 0 ; i <areaTree.getDocumentElement().getChildNodes().getLength(); i++ ) {
    		
    		Node pageSequence = areaTree.getDocumentElement().getChildNodes().item(i);
    		
    		if (pageSequence instanceof Element ) {
    			
    			if (!pageSequence.getLocalName().equals("pageSequence")) {
    				log.error("Unexpected element: " + pageSequence.getLocalName());
    				continue;
    			}
    			
    			// for each pageViewport
    	    	for (int j = 0 ; j <pageSequence.getChildNodes().getLength(); j++ ) {

    	    		Node pageViewport = pageSequence.getChildNodes().item(j);
    	    		
    	    		if (pageViewport instanceof Element ) {
    	    		
	        			if (!pageViewport.getLocalName().equals("pageViewport")) {
	        				log.error("Unexpected element: " + pageViewport.getLocalName());
	        				continue;
	        			}
	        			
	        			String simplePageMasterName = ((Element)pageViewport).getAttribute("simple-page-master-name");
	        			
	        			log.debug("processing simple-page-master-name: " + simplePageMasterName);
	        			
	        			if (headerBpda.containsKey(simplePageMasterName)) {
	        				// already done this one
	        				log.debug(".. dupe .. ignore");
	        				continue;
	        			}
	        			
	        			// We just need to look at the first page 
	        			Element page = (Element)pageViewport.getFirstChild();
	        			
	        			// for each regionViewport
	        	    	for (int k = 0 ; k <page.getChildNodes().getLength(); k++ ) {

	        	    		Node regionViewport = page.getChildNodes().item(k);
	        	    		
	        	    		if (regionViewport instanceof Element ) {
	        	    			
	    	        			Element region = (Element)regionViewport.getFirstChild();

	    	        			int bpda = 0;
    	    					/* bpda — Block-Progression Dimension Allocated
	    						The total allocated space in the block-progression direction (i.e., vertical space), 
	    						including any additional adjustments beyond the content height itself — such as 
	    						space-before, space-after, or border/padding that gets factored into the area's 
	    						allocation in the layout tree. */
	    	        	    	if (region.getLocalName().equals("regionBefore")
	    	        	    			|| region.getLocalName().equals("regionAfter")) {
	    	        			
		    	        			// Now for each block child, sum the @bpda 
		    	        			// for each block
		    	        	    	for (int m = 0 ; m <region.getChildNodes().getLength(); m++ ) {
		    	        	    		
		    	        	    		Element block = (Element)region.getChildNodes().item(m);
		    	        	    		if (block.getLocalName().equals("block")) {
		    	        	    			try {
		    	        	    				if (log.isDebugEnabled()) {
		    	        	    					log.debug("block @bpda: " + block.getAttribute("bpda"));	
		    	        	    				}
	    	        	    					bpda += Integer.parseInt(block.getAttribute("bpda"));
	    	        	    					
	    	        	    					
		    	        	    			} catch (java.lang.NumberFormatException nfe) {
		    	        	    				// safe to ignore if one of several blocks is missing @bpda 
		    	        	    				if (log.isDebugEnabled()) {
			    	        	    				log.debug("For @bpda, \n"+ XmlUtils.w3CDomNodeToString(block));
			    	        	    				log.debug(nfe.getMessage(), nfe);
		    	        	    				}
		    	        	    			}
		    	        	    			
		    	        	    		} else {
		    	        	    			// eg beforeFloat, mainReference, footnote
		    	            				log.debug(simplePageMasterName + " - Unexpected element: " + block.getLocalName());
		    	            			}
		    	        	    	}
	    	        	    	}
	    	        	    	
	    	        	    	if (region.getLocalName().equals("regionBefore")) {
	    	        	    		headerBpda.put(simplePageMasterName, Integer.valueOf(bpda));
	    	        	    		
	    	        	    	} else if (region.getLocalName().equals("regionAfter")) {
	    	        	    		footerBpda.put(simplePageMasterName, Integer.valueOf(bpda));
	    	        	    		
	    	        	    	} else if (region.getLocalName().equals("regionBody")) {
	    	        	    		// not interested
	    	        	    	} else {
	    	        	    		log.error("unexpected region: " + region.getLocalName());
	    	        	    	}
	        	    			
	        	    		}
	        			
	        	    	}
    	    		}
    			
    	    	}
    		}
    		
    		
    	}
    	
    }
    

    /** Whether the header this page master's region-before shows paints nothing:
     *  the dummy part docx4j invents for w:titlePg / w:evenAndOddHeaders, or a real
     *  part with nothing in it (@since 17.1.0).  Only the first reserves nothing
     *  ({@link #isAbsentHeader}, since 17.3.1). */

    private static boolean isDummyHeader(org.docx4j.model.structure.HeaderFooterPolicy hf, String pageKind) {
    	if ("firstpage".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.reservesNothing(hf.getFirstHeader());
    	} else if ("evenpage".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.reservesNothing(hf.getEvenHeader());
    	} else if ("default".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.reservesNothing(hf.getDefaultHeader());
    	}
    	// "simple": no header at all
    	return true;
    }

    private static boolean isDummyFooter(org.docx4j.model.structure.HeaderFooterPolicy hf, String pageKind) {
    	if ("firstpage".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.reservesNothing(hf.getFirstFooter());
    	} else if ("evenpage".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.reservesNothing(hf.getEvenFooter());
    	} else if ("default".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.reservesNothing(hf.getDefaultFooter());
    	}
    	return true;
    }

    /** Whether the document has no header for this page master at all - no part, or the
     *  empty one docx4j invents - as against a real header part which paints nothing.
     *  Word reserves the header distance and the empty part's line for the second, as it
     *  does at the foot, and nothing for the first.  @since 17.3.1 */
    private static boolean isAbsentHeader(org.docx4j.model.structure.HeaderFooterPolicy hf, String pageKind) {
    	if ("firstpage".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.isAbsent(hf.getFirstHeader());
    	} else if ("evenpage".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.isAbsent(hf.getEvenHeader());
    	} else if ("default".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.isAbsent(hf.getDefaultHeader());
    	}
    	return true;
    }

    /** Whether the document has no footer for this page master at all - no part, or the
     *  empty one docx4j invents - as against a real footer part which paints nothing.
     *  Word reserves the footer distance for the second and nothing for the first.
     *  @since 17.1.0 */
    private static boolean isAbsentFooter(org.docx4j.model.structure.HeaderFooterPolicy hf, String pageKind) {
    	if ("firstpage".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.isAbsent(hf.getFirstFooter());
    	} else if ("evenpage".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.isAbsent(hf.getEvenFooter());
    	} else if ("default".equals(pageKind)) {
    		return org.docx4j.model.structure.HeaderFooterPolicy.isAbsent(hf.getDefaultFooter());
    	}
    	return true;
    }

    /** Whether a w:footer distance is one Word honours on every page of a page-sequence
     *  with a single master: a distance past a quarter of the page is ignored there (see
     *  the body-bottom rule).  @since 17.1.0; since 17.3.1 only for a merged run's own
     *  master whose parts' vertical margins differ and which has no part masters
     *  ({@link #clampsFooterDistance}). */
    private static boolean plausibleFooterDistance(org.docx4j.model.structure.PageDimensions page, float footerMarginPts) {
        if (footerMarginPts <= 0) return false;
        try {
            float pageHeightPts = page.getPgSz().getH().intValue() / 20f;
            return pageHeightPts <= 0 || footerMarginPts <= pageHeightPts / 4f;
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** Whether this page-sequence's own master still stands for every page of a merged run
     *  whose parts' vertical margins differ - no part masters were written for it
     *  (LayoutMasterSetBuilder.addPartMasters) - so that the quarter-page clamp on the footer
     *  distance applies as the lesser error.  @since 17.3.1 */
    private static boolean clampsFooterDistance(LayoutMasterSet layoutMasterSet, ConversionSectionWrapper section,
    		String sectionName) {
    	if (section == null || section.getPartVerticalMargins().isEmpty()) return false;
    	String prefix = sectionName + "-p";
    	for (Object o : layoutMasterSet.getSimplePageMasterOrPageSequenceMaster()) {
    		if (o instanceof PageSequenceMaster && ((PageSequenceMaster) o).getMasterName().startsWith(prefix)) return false;
    	}
    	return true;
    }

    /** A merged part's master name: section, part number, kind.  @since 17.3.1 */
    private static final java.util.regex.Pattern PART_MASTER =
    		java.util.regex.Pattern.compile("(s\\d+)-p(\\d+)-(.+)");

    /** What decides a page master's header and footer reservations: its section's page, its
     *  own (or its merged part's) vertical margins and header/footer policy, whether its header
     *  and footer are invented, empty or absent.  {@code measuredName} is the master whose
     *  measured extents it takes, where extents were measured (the pre-pass).  @since 17.3.1 */
    private static final class MasterPolicy {
    	final int index;
    	final String measuredName;
    	final Integer partNumber;
    	final PageDimensions page;
    	final boolean headerIsDummy;
    	final boolean headerIsAbsent;
    	final boolean footerIsDummy;
    	final boolean footerIsAbsent;

    	MasterPolicy(String simplePageMasterName, List<ConversionSectionWrapper> sections,
    			Map<String, Integer> headerBpda, Map<String, Integer> footerBpda) {
    		// We'll need the corresponding ConversionSectionWrapper
    		int index = -1 + Integer.parseInt(
    				simplePageMasterName.substring(1, simplePageMasterName.indexOf("-")));
    		/* A merged part's master, "s<n>-p<m>-<kind>" (LayoutMasterSetBuilder.addPartMasters,
    		 * CR-031 phases 2 and 3), takes the extents the pre-pass measured for it, where it did
    		 * (a part with headers and footers of its own, its pages laid out by a renderer which
    		 * chooses masters by content); otherwise - its static content being the page-sequence's,
    		 * in the same width - those of the page-sequence's master of that kind ("s<n>-<kind>").
    		 * The part's own vertical margins give the body's edges, and its own headers and
    		 * footers the empty-part rules below.  @since 17.3.1 */
    		String measuredName = simplePageMasterName;
    		Integer partNumber = null;
    		String partKind = null;
    		java.util.regex.Matcher part = PART_MASTER.matcher(simplePageMasterName);
    		if (part.matches()) {
    			partNumber = Integer.valueOf(part.group(2));
    			partKind = part.group(3);
    			if (headerBpda != null && !headerBpda.containsKey(simplePageMasterName)
    					&& !footerBpda.containsKey(simplePageMasterName)) {
    				measuredName = part.group(1) + "-" + part.group(3);
    			}
    		}
    		PageDimensions page = null;
    		org.docx4j.model.structure.HeaderFooterPolicy hfPolicy = null;
    		if (sections.get(index)==null) {
    			log.error("Couldn't find section " + index + " from " + simplePageMasterName);
    		} else {
    			page = sections.get(index).getPageDimensions();
    			if (partNumber != null) {
    				page = page.withVerticalMargins(sections.get(index).getPartVerticalMargins().get(partNumber));
    			}
    			hfPolicy = sections.get(index).getHeaderFooterPolicy();
    			if (partNumber != null && sections.get(index).getPartHeaderFooterPolicies().get(partNumber) != null) {
    				hfPolicy = sections.get(index).getPartHeaderFooterPolicies().get(partNumber);
    			}
    		}
    		/* Where the part is the empty one docx4j invents for w:titlePg or
    		 * w:evenAndOddHeaders, the document has no header (or footer) there and
    		 * Word reserves nothing for it - not even the line box our empty
    		 * paragraph measures.  Measured on a document with no header part and no
    		 * headerReference at all, w:pgMar/@w:top=432 (21.6pt) and w:header=706
    		 * (35.3pt): Word's body top is 21.6, ours was 35.3 + a 13.799pt dummy
    		 * extent = 49.1, so every line and the logo was +26.5 to +27.5pt low.
    		 * @since 17.1.0 */
    		/* A real header part holding one empty paragraph is not absent, though: Word
    		 * reserves its distance and the empty line, in compatibility modes 12, 14 and 15
    		 * alike.  Measured on the header-empty-paragraph-compat probes (w:top=900,
    		 * w:header=720, header1.xml one empty w:p of 12pt Liberation Serif at 1.15):
    		 * Word's body top is 36 + 15.87 = 51.87, where ours, reserving nothing, was the
    		 * 45pt top margin.  6541's goldens, which the 17.1.0 rule was read from, agree
    		 * with the probes (a body top of about 48.9 = 35.45 + 13.43 under w:top=510).
    		 * 65 corpus documents have such a part.  @since 17.3.1 */
    		String pageKind = partKind != null ? partKind : measuredName.substring(measuredName.indexOf("-") + 1);
    		boolean headerIsDummy = hfPolicy != null && isDummyHeader(hfPolicy, pageKind);
    		boolean headerIsAbsent = hfPolicy == null || isAbsentHeader(hfPolicy, pageKind);
    		boolean footerIsDummy = hfPolicy != null && isDummyFooter(hfPolicy, pageKind);
    		boolean footerIsAbsent = hfPolicy == null || isAbsentFooter(hfPolicy, pageKind);
    		this.index = index;
    		this.measuredName = measuredName;
    		this.partNumber = partNumber;
    		this.page = page;
    		this.headerIsDummy = headerIsDummy;
    		this.headerIsAbsent = headerIsAbsent;
    		this.footerIsDummy = footerIsDummy;
    		this.footerIsAbsent = footerIsAbsent;
    	}
    }

    /**
     * For a renderer which measures header and footer extents itself (fork CR-018,
     * {@code fox:extent="measured"}; CR-031 phase 5): set each page master's margins as
     * {@link #adjustLayoutMasterSet} would, with the measurement left to the renderer, and
     * return the regions to be measured, as "master/before" and "master/after".
     *
     * <p>The renderer makes the body's margin on a measured side the larger of its stated
     * margin and the region's height.  So with the page master's margin at the header
     * distance and the body's at what the top margin adds to it, the body starts at
     * max(top margin, header distance + header height), Word's rule; and likewise at the foot.
     * docx4j's exceptions are the regions it does not ask: a header or footer which reserves
     * nothing (no part or docx4j's invented one, and the empty footer part of a merged run's
     * single master whose footer distance is clamped) keeps the stated values, as it would
     * have measuring nothing.  A negative margin fixes the body's
     * edge whatever the header or footer does, Word letting it overlap the text; where such a
     * header or footer paints something its region still needs its height, which only the
     * pre-pass gives, so null is returned and nothing is changed.</p>
     *
     * @since 17.3.1
     */
    static java.util.Set<String> askRendererToMeasure(LayoutMasterSet layoutMasterSet,
    		ConversionSectionWrappers conversionSectionWrappers) {
		List<ConversionSectionWrapper> sections = conversionSectionWrappers.getList();
		List<SimplePageMaster> spms = new java.util.ArrayList<SimplePageMaster>();
		List<MasterPolicy> policies = new java.util.ArrayList<MasterPolicy>();
    	for (Object o : layoutMasterSet.getSimplePageMasterOrPageSequenceMaster()) {
    		if (!(o instanceof SimplePageMaster)) continue;
    		SimplePageMaster spm = (SimplePageMaster) o;
    		MasterPolicy mp = new MasterPolicy(spm.getMasterName(), sections, null, null);
    		if (mp.page == null) return null;
    		if (spm.getRegionBefore() != null && !mp.headerIsDummy
    				&& mp.page.getPgMar().getTop().intValue() < 0) return null;
    		if (spm.getRegionAfter() != null && !mp.footerIsDummy
    				&& mp.page.getPgMar().getBottom().intValue() < 0) return null;
    		spms.add(spm);
    		policies.add(mp);
    	}
    	java.util.Set<String> measured = new java.util.HashSet<String>();
    	for (int i = 0; i < spms.size(); i++) {
    		SimplePageMaster spm = spms.get(i);
    		MasterPolicy mp = policies.get(i);
    		PageDimensions page = mp.page;
    		if (spm.getRegionBefore() != null) {
    			float headerMarginPts = page.getHeaderMargin()/20f;
    			float topMarginPts = page.getPgMar().getTop().intValue()/20f;
    			if (!mp.headerIsAbsent && topMarginPts >= 0) {
    				spm.setMarginTop(headerMarginPts+"pt");
    				spm.getRegionBody().setMarginTop(Math.max(0f, topMarginPts - headerMarginPts)+"pt");
    				measured.add(spm.getMasterName() + "/before");
    			} else {
    				// nothing reserved; the region keeps its stated extent, and paints nothing
    				float bodyTop = Math.abs(topMarginPts);
    				float spmTop = Math.min(headerMarginPts, bodyTop);
    				spm.setMarginTop(spmTop+"pt");
    				spm.getRegionBody().setMarginTop((bodyTop-spmTop)+"pt");
    			}
    		}
    		if (spm.getRegionAfter() != null) {
    			float footerMarginPts = page.getFooterMargin()/20f;
    			float bottomMarginPts = page.getPgMar().getBottom().intValue()/20f;
    			// as adjustLayoutMasterSet's footer floor: a footer with content, or an empty
    			// footer part (its empty line measured) unless the distance is clamped
    			boolean reserves = !mp.footerIsDummy
    					|| (!mp.footerIsAbsent
    							&& (mp.partNumber != null
    									|| !clampsFooterDistance(layoutMasterSet, sections.get(mp.index), "s" + (mp.index + 1))
    									|| plausibleFooterDistance(page, footerMarginPts)));
    			if (reserves && bottomMarginPts >= 0) {
    				spm.setMarginBottom(footerMarginPts+"pt");
    				spm.getRegionBody().setMarginBottom(Math.max(0f, bottomMarginPts - footerMarginPts)+"pt");
    				measured.add(spm.getMasterName() + "/after");
    			} else {
    				float bodyBottom = Math.abs(bottomMarginPts);
    				float spmBottom = Math.min(footerMarginPts, bodyBottom);
    				spm.setMarginBottom(spmBottom+"pt");
    				spm.getRegionBody().setMarginBottom((bodyBottom-spmBottom)+"pt");
    				/* The region keeps its stated extent, half the page, and its content -
    				 * which paints nothing visible, but an empty paragraph's preserved space
    				 * is still text - goes to its foot, where the pre-pass's exact extent put
    				 * it, rather than to its top, half way up the page. */
    				spm.getRegionAfter().setDisplayAlign(org.plutext.jaxb.xslfo.DisplayAlignType.AFTER);
    			}
    		}
    	}
    	return measured;
    }

    /**
     * Inject the calculated heights for each header and footer, and adjust the region body margins to fit them.
     *
     * @param layoutMasterSet
     * @param headerBpda
     * @param footerBpda
     */
    static void adjustLayoutMasterSet(LayoutMasterSet layoutMasterSet, ConversionSectionWrappers conversionSectionWrappers, Map<String, Integer> headerBpda, Map<String, Integer> footerBpda) {
    	
		List<ConversionSectionWrapper> sections = conversionSectionWrappers.getList();
		ConversionSectionWrapper section = null;
    	
    	for (Object o : layoutMasterSet.getSimplePageMasterOrPageSequenceMaster()) {
    		
    		if (o instanceof SimplePageMaster) {
    			
    			/*
    			 *     <simple-page-master margin-bottom="0.25in" margin-left="1in" margin-right="1in" margin-top="0.25in" master-name="s1-default" page-height="11.69in" page-width="8.27in">
					      <region-body margin-bottom="145mm" margin-left="0mm" margin-right="0mm" margin-top="145mm"/>
					      <region-before extent="1435mm" region-name="xsl-region-before-default"/>
					      <region-after extent="145mm" region-name="xsl-region-after-default"/>
					    </simple-page-master>
    			 */
    			
    			SimplePageMaster spm =((SimplePageMaster)o);
    			
    			String simplePageMasterName = spm.getMasterName();  // eg s1-first page
    			MasterPolicy mp = new MasterPolicy(simplePageMasterName, sections, headerBpda, footerBpda);
    			String measuredName = mp.measuredName;
    			Integer partNumber = mp.partNumber;
    			int index = mp.index;
    			PageDimensions page = mp.page;
    			boolean headerIsAbsent = mp.headerIsAbsent;
    			boolean footerIsDummy = mp.footerIsDummy;
    			boolean footerIsAbsent = mp.footerIsAbsent;

    			// Region before
    			if (spm.getRegionBefore()!=null) {
    				Integer hBpdaMilliPts = headerBpda.get(measuredName);
    				if (hBpdaMilliPts==null) {
    					// No headerBpda for s1-default
    					log.error("No headerBpda for " + simplePageMasterName);
    					// You need to debug to find out why
    					
    				} else {
	        			float hBpdaPts = hBpdaMilliPts/1000f;
		    			spm.getRegionBefore().setExtent(hBpdaPts+"pt");

		    			/* Word starts the body at the top margin, and pushes it down only
		    			 * where the header reaches further, ie where the header distance
		    			 * plus the header's own height is more than the top margin.  Where
		    			 * there is no header part, there is nothing to reserve and the
		    			 * header distance alone must not move the body: until 17.0.5
		    			 * it did, since the page master's own margin-top is the header
		    			 * distance, so a document with w:header greater than w:pgMar/@w:top
		    			 * had its whole body pushed down by the difference.
		    			 */
		    			float headerMarginPts = page.getHeaderMargin()/20f; // twips to points
		    			float topMarginPts = page.getPgMar().getTop().intValue()/20f;
		    			/* A negative w:pgMar/@w:top means "the body starts |top| from the
		    			 * page edge whatever the header does" - Word lets the header
		    			 * overlap the text rather than pushing it down.  Measured on a
		    			 * document with w:top="-312" (-15.6pt) and w:header="709": Word's
		    			 * body top is 15.55pt, where max(top, header + header height) put
		    			 * ours at 49.25 - +33.7pt on the table header, on page 2 and on
		    			 * every one of six pictures.  A second document, w:top="-993",
		    			 * was +97.5pt throughout.  @since 17.1.0 */
		    			float headerReserve = headerIsAbsent ? 0f : hBpdaPts;
		    			float bodyTop = topMarginPts < 0 ? -topMarginPts
		    					: Math.max(topMarginPts,
		    					(headerReserve>0) ? headerMarginPts + headerReserve : 0f);
		    			float spmTop = Math.min(headerMarginPts, bodyTop);
		    			spm.setMarginTop(spmTop+"pt");
		    			spm.getRegionBody().setMarginTop((bodyTop-spmTop)+"pt");
    				}
    			}
    			
    			// Region after
    			if (spm.getRegionAfter()!=null) {
    				Integer fBpdaMilliPts = footerBpda.get(measuredName);
    				if (fBpdaMilliPts==null) {
    					log.error("No footerBpda for " + simplePageMasterName);
    					
    				} else {    				
		    			float fBpdaPts = fBpdaMilliPts/1000f;
		    			spm.getRegionAfter().setExtent(fBpdaPts+"pt");

		    			/* The mirror of the header rule above: Word ends the body at the
		    			 * bottom margin, and pulls it up only where the footer reaches
		    			 * further, ie where w:footer plus the footer's own height is more
		    			 * than w:pgMar/@w:bottom.  Where there is no footer part (or an
		    			 * empty one) there is nothing to reserve, and w:footer alone must
		    			 * not shorten the body: a document whose 44 sectPr all say
		    			 * w:bottom="0" w:footer="720" and which has no footerReference at
		    			 * all had its body end 36pt above the page bottom, where Word ran
		    			 * it to 841.9pt on an A4 page.  Every section's last line - Word
		    			 * puts it at y=827.3..828.2 - then spilled onto a page of its own,
		    			 * 21 times: 24 Word pages came out as 44.  @since 17.1.0 */
		    			float footerMarginPts = page.getFooterMargin()/20f; // twips to points
		    			float bottomMarginPts = page.getPgMar().getBottom().intValue()/20f;
		    			/* ...but an empty footer part is not the same as no footer at all:
		    			 * Word still stops the body above w:footer.  Measured on an A4
		    			 * document whose three footer parts are each one empty w:p, with
		    			 * w:pgMar w:bottom="274" (13.7pt) and w:footer="720" (36pt): Word's
		    			 * body runs to y=781.2 and puts the next, 12pt, block on the
		    			 * following page, which the 13.7pt bottom margin alone (a body
		    			 * bottom of 828.25) would have kept.  The clamp J2 needed was
		    			 * against an *absurd* w:footer, not against emptiness: the document
		    			 * that rule was measured on states w:footer="5811" (290.55pt, a
		    			 * third of the page) and Word seemed to ignore it, running the body
		    			 * to its 70.9pt bottom margin (its last baselines are 756.2 and
		    			 * 767.0 on an 841.95pt page).  A footer distance past a quarter of
		    			 * the page was therefore not honoured, until 17.3.1: that reading was
		    			 * of the document's page 3, which belongs to its second section
		    			 * (continuous, w:footer="709") - Word gives a page the vertical
		    			 * margins of the section owning its first line (CR-031 D1) - while its
		    			 * pages 1 and 2, the first section's, end at y=531, 290.55pt and the
		    			 * empty footer line above the edge.  The section-continuous-geometry
		    			 * golden says the same (its S3, 290.55pt over an empty footer part,
		    			 * ends its pages at 508.9).  The distance is honoured now whatever its
		    			 * size, except on the one master of a merged run whose parts' vertical
		    			 * margins differ and which has no part masters (Apache FOP, or a
		    			 * renderer without page-master-by-content): there it would end every
		    			 * page of the run high, and the clamp stays as the lesser error.  With
		    			 * part masters (CR-031 phase 2) each section's distance is on the pages
		    			 * it owns.  Nor does this apply where the
		    			 * document has no footer part at all (or only the one docx4j invents
		    			 * for w:titlePg): there Word reserves nothing, which is what J2's
		    			 * own measurement says and FooterDistanceTest holds.  15 documents
		    			 * of three corpora have an empty footer part.  @since 17.1.0 */
		    			/* ...and the empty part's own line counts as well as the distance:
		    			 * the measurement above is 841.95 - 36 - 13.43 = 792.5, the distance
		    			 * plus the empty paragraph's line, and reserving the distance alone
		    			 * (a body bottom of 805.95) had kept the 12pt block on page 1.
		    			 * Measured again on a landscape corpus document (612pt high,
		    			 * w:bottom="561" = 28pt, w:footer="720" = 36pt, footer2.xml one
		    			 * empty w:p of the Footer style) whose body ends at y=469 and is
		    			 * followed by eight empty paragraphs of 12.65pt: Word puts them on a
		    			 * second page, which only a body bottom of 562 (612 - 36 - 13.8)
		    			 * explains - 576 (the distance alone) holds all eight.
		    			 * @since 17.2.0 */
		    			float footerReserve = footerIsDummy ? 0f : fBpdaPts;
		    			float footerFloor = footerReserve > 0 ? footerMarginPts + footerReserve
		    					: (footerIsDummy && !footerIsAbsent
		    							&& (partNumber != null
		    									|| !clampsFooterDistance(layoutMasterSet, sections.get(index), "s" + (index + 1))
		    									|| plausibleFooterDistance(page, footerMarginPts))
		    						? footerMarginPts + fBpdaPts : 0f);
		    			float bodyBottom = bottomMarginPts < 0 ? -bottomMarginPts
		    					: Math.max(bottomMarginPts, footerFloor);
		    			float spmBottom = Math.min(footerMarginPts, bodyBottom);
		    			spm.setMarginBottom(spmBottom+"pt");
		    			spm.getRegionBody().setMarginBottom((bodyBottom-spmBottom)+"pt");

    				}
    			}    			
    			
    		}
    		
    	}
    	
    }    
    

}
