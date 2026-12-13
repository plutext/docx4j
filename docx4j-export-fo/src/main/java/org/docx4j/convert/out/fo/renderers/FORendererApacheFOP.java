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
package org.docx4j.convert.out.fo.renderers;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.URI;
import java.util.List;

import javax.xml.transform.Result;
import javax.xml.transform.Source;
import javax.xml.transform.dom.DOMResult;
import javax.xml.transform.sax.SAXResult;

import org.apache.commons.io.IOUtils;
import org.apache.commons.io.output.NullOutputStream;
import org.apache.fop.apps.FOPException;
import org.apache.fop.apps.FOUserAgent;
import org.apache.fop.apps.Fop;
import org.apache.fop.apps.FopConfParser;
import org.apache.fop.apps.FopFactory;
import org.apache.fop.apps.FopFactoryBuilder;
import org.apache.fop.apps.FormattingResults;
import org.apache.fop.apps.MimeConstants;
import org.apache.fop.apps.PageSequenceResults;
import org.apache.fop.render.intermediate.IFContext;
import org.apache.fop.render.intermediate.IFRenderer;
import org.apache.fop.render.xml.XMLRenderer;
import org.apache.xmlgraphics.io.ResourceResolver;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FORenderer;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.fo.AbstractPlaceholderLookup;
import org.docx4j.convert.out.fo.FopCapabilities;
import org.docx4j.convert.out.fo.PlaceholderReplacementHandler;
import org.docx4j.events.EventFinished;
import org.docx4j.events.StartEvent;
import org.docx4j.events.WellKnownProcessSteps;
import org.docx4j.fop.fonts.FontPaddingResourceResolver;
import org.docx4j.jaxb.Context;
import org.docx4j.model.images.XmlGraphicsImageStreams;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.utils.XmlParserLimits;
import org.docx4j.utils.XmlSerializerUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The Apache FO Renderer uses Apache FOP to render the fo document
 *  and is the default FO Renderer
 */
public class FORendererApacheFOP extends AbstractFORenderer { //implements FORenderer {
	
	protected static Logger log = LoggerFactory.getLogger(FORendererApacheFOP.class);
	protected static FORendererApacheFOP instance = null;

	private static String XSL_FO = "http://www.w3.org/1999/XSL/Format";
	
	private static final String FO_USER_AGENT = "foUserAgent";
	public static final String FOP_FACTORY = "fopFactory";

	static {
		// before FOP's first image session: close preloaded image streams (issue 609)
		XmlGraphicsImageStreams.init();
	}

	
	protected static class FopPlaceholderLookup extends AbstractPlaceholderLookup {
		
		public FopPlaceholderLookup(List<SectionPageInformation> pageNumberInformation) {
			super(pageNumberInformation);
		}
		
		public void setResults(FormattingResults formattingResults) throws Docx4JException {
			
			List<PageSequenceResults> resultList = null;
			PageSequenceResults pageSequenceResults = null;
			
			if (formattingResults == null) {
				throw new Docx4JException("Apache fop returned no FormattingResults (null)");
			}
			else {
				resultList = formattingResults.getPageSequences();
				if (resultList == null) {
					throw new Docx4JException("Apache fop returned null pageSequences");
				}
				else if (resultList.size() != pageNumberInformation.size()) {
					throw new Docx4JException("Apache fop returned different count of sections than expected, returned: " + resultList.size() + ", expected: " + pageNumberInformation.size());
				}
			}
			
			putDocumentPageCount(formattingResults.getPageCount());
			for (int i=0; i<formattingResults.getPageSequences().size(); i++) {
				pageSequenceResults = resultList.get(i);
				putSectionPageCount(i, pageSequenceResults.getPageCount());
			}
		}
	}

	//@Override
	public void render(String foDocument, FOSettings settings, 
			boolean twoPass,
			List<SectionPageInformation> pageNumberInformation,
			OutputStream outputStream) throws Docx4JException {
		
		
		String apacheFopMime = setupApacheFopMime(settings);
		Source foDocumentSrc = foSource(foDocument);
		FopPlaceholderLookup placeholderLookup = null;
		FormattingResults formattingResults = null;
		FopFactory fopFactory = null;
		if (settings.getSettings().get(FOP_FACTORY)==null) {
			
			try {
				log.debug("No FOP_FACTORY in settings, building..");
				FopFactoryBuilder fopFactoryBuilder = FORendererApacheFOP.getFopFactoryBuilder(settings);
				fopFactory = fopFactoryBuilder.build();
				// Put FOP_FACTORY and FO_USER_AGENT in settings
			    FOUserAgent foUserAgent = FORendererApacheFOP.getFOUserAgent(settings, fopFactory);			
			} catch (FOPException e) {
				throw new Docx4JException("FOUserAgent issue", e);
			}
			
		} else {
			fopFactory = (FopFactory)settings.getSettings().get(FOP_FACTORY);
		}
		if (twoPass) {
			//1st pass in 2 pass
			log.debug("1st pass in 2 pass");
			
			StartEvent startEvent = new StartEvent( settings.getOpcPackage(), WellKnownProcessSteps.FOP_RENDER_PASS1 );
			startEvent.publish();
			
			placeholderLookup = new FopPlaceholderLookup(pageNumberInformation);
			formattingResults = calcResults(settings, fopFactory, apacheFopMime, foDocumentSrc, placeholderLookup);
			placeholderLookup.setResults(formattingResults);
			foDocumentSrc = foSource(foDocument);
			
			new EventFinished(startEvent).publish();
			
		}
		
		//1st pass in 1 pass or 2nd pass in 2 pass
		
		String fo = foDocument;
		if (TEXTBOX_POSTPROCESSING_REQUIRED) {
			
//			System.out.println("\n\n performing TEXTBOX_POSTPROCESSING \n\n");
			
			DOMResult result = new DOMResult(); 
			org.docx4j.XmlUtils.transform(foDocumentSrc, xslt_POSTPROCESSING, null, result);		

			org.w3c.dom.Document docResult = ((org.w3c.dom.Document)result.getNode());
			String modifiedFO = XmlUtils.w3CDomNodeToString(docResult); 
			log.debug("After moving! \n" + modifiedFO);	
			
			fo = modifiedFO;
			foDocumentSrc = foSource(modifiedFO);
			
		}

		// comment balloons (CR-100 phase 2b): a layout of the document reports where its comments' markers fell (with
		// the real page counts, so a NUMPAGES document takes a third layout), one of the balloons alone their heights;
		// each page's balloons are then its overlay, and the final layout is checked to keep every marker's page
		// a failure anywhere in this costs the balloons, not the document: it's rendered as it would be without them
		org.docx4j.convert.out.fo.comments.AnchorPositions measured = null;
		try {
			org.docx4j.convert.out.fo.comments.BalloonOverlays.Plan balloons
					= org.docx4j.convert.out.fo.comments.BalloonOverlays.plan(fo, settings);
			if (balloons != null) {
				org.docx4j.convert.out.fo.comments.BalloonOverlays.declareFonts(settings, balloons.fontNames());
				measured = new org.docx4j.convert.out.fo.comments.AnchorPositions(
						org.docx4j.convert.out.fo.comments.CommentMarkers.ID_PREFIX,
						org.docx4j.convert.out.fo.comments.ChangeBars.ID_PREFIX);
				org.docx4j.convert.out.fo.comments.AnchorPositions heights
						= new org.docx4j.convert.out.fo.comments.AnchorPositions(
								org.docx4j.convert.out.fo.comments.BalloonOverlays.BALLOON_ID_PREFIX);
				if (layOutReporting(settings, fopFactory, foSource(fo), placeholderLookup, measured)
						&& layOutReporting(settings, fopFactory, foSource(balloons.measuringFo()), null, heights)) {
					String withBalloons = balloons.apply(fo, measured, heights);
					fo = withBalloons;
					foDocumentSrc = foSource(fo);
				} else {
					measured = null;
				}
			}
		} catch (Exception e) {
			measured = null;
			org.docx4j.convert.out.ConversionReport.warn(log,
					org.docx4j.convert.out.fo.comments.BalloonOverlays.NOT_PLACED,
					"comment balloons left out: " + e, e);
		}

		// change bars (CR-100 phase 7): the bar beside each line a tracked change touches, from where the layout put the
		// changes' markers (the balloons' layout where there was one, else one of its own), in each page's overlay; a
		// failure costs the bars, not the document
		try {
			if (org.docx4j.convert.out.fo.comments.ChangeBars.wanted(fo, settings)) {
				org.docx4j.convert.out.fo.comments.AnchorPositions lines = measured;
				if (lines == null) {
					lines = new org.docx4j.convert.out.fo.comments.AnchorPositions(
							org.docx4j.convert.out.fo.comments.ChangeBars.ID_PREFIX);
					if (!layOutReporting(settings, fopFactory, foSource(fo), placeholderLookup, lines)) lines = null;
				}
				if (lines != null) {
					fo = org.docx4j.convert.out.fo.comments.ChangeBars.apply(fo, lines, settings);
					foDocumentSrc = foSource(fo);
				}
			}
		} catch (Exception e) {
			org.docx4j.convert.out.ConversionReport.warn(log,
					org.docx4j.convert.out.fo.comments.ChangeBars.BAR_NOT_PLACED, "change bars left out: " + e, e);
		}

		StartEvent startEvent = new StartEvent( settings.getOpcPackage(), WellKnownProcessSteps.FOP_RENDER_PASS1 );
		startEvent.publish();
		
	    FOUserAgent foUserAgent = (FOUserAgent)settings.getSettings().get(FO_USER_AGENT);
	    
	    org.docx4j.convert.out.fo.comments.AnchorPositions drawn = null;
	    if (measured != null) {
	    	if (foUserAgent==null) foUserAgent = fopFactory.newFOUserAgent();
	    	drawn = new org.docx4j.convert.out.fo.comments.AnchorPositions(
	    			org.docx4j.convert.out.fo.comments.CommentMarkers.ID_PREFIX,
	    			org.docx4j.convert.out.fo.comments.ChangeBars.ID_PREFIX);
	    	if (!anchorListener(foUserAgent, drawn)) drawn = null;
	    }
	    
		try {
			render(settings, fopFactory, foUserAgent, apacheFopMime, foDocumentSrc, placeholderLookup, outputStream);
		} finally {
			if (drawn != null) anchorListener(foUserAgent, null);
		}
		if (drawn != null) {
			org.docx4j.convert.out.fo.comments.BalloonOverlays.checkAnchors(measured, drawn);
		}
		
		new EventFinished(startEvent).publish();
	}

	private static volatile java.lang.reflect.Method setAnchorListener;

	/**
	 * The fork's anchor listener on a user agent (fop/CR-082 &#xa7;3.3, capability {@code anchor-positions}): told each
	 * id's page and line while rendering. Called reflectively, since this module compiles against a FOP without the
	 * method; false where it can't be set.
	 *
	 * @since 17.3.9
	 */
	static boolean anchorListener(FOUserAgent foUserAgent,
			java.util.function.Consumer<java.util.Map<String, Object>> listener) {
		if (foUserAgent==null) return false;
		try {
			java.lang.reflect.Method m = setAnchorListener;
			if (m==null) {
				m = FOUserAgent.class.getMethod("setAnchorListener", java.util.function.Consumer.class);
				setAnchorListener = m;
			}
			m.invoke(foUserAgent, listener);
			return true;
		} catch (ReflectiveOperationException | RuntimeException e) {
			log.warn("anchor-positions advertised but not callable: " + e);
			return false;
		}
	}

	/**
	 * Lays the FO out and renders it to nowhere, as the PDF would be, in the conversion's fonts, telling
	 * {@code listener} where each id fell (CR-100 phase 2b). False where the listener can't be set.
	 *
	 * @since 17.3.9
	 */
	protected boolean layOutReporting(FOSettings settings, FopFactory fopFactory, Source foDocumentSrc,
			PlaceholderReplacementHandler.PlaceholderLookup placeholderLookup,
			java.util.function.Consumer<java.util.Map<String, Object>> listener) throws Docx4JException {
		Fop fop = null;
		try {
			fopFactory.getFontManager().disableFontCache();
			FOUserAgent foUserAgent = fopFactory.newFOUserAgent();
			allowPageNumberZero(foUserAgent);
			rowFirstPartRoom(foUserAgent);
			if (!anchorListener(foUserAgent, listener)) return false;
			// the final layout reports what FOP finds; this one would report it twice (gate x691: a line's overflow
			// logged twice for each document with comments)
			foUserAgent.getEventBroadcaster().addEventListener(event -> { });
			if (Docx4jProperties.getProperty("docx4j.convert.out.fo.renderers.ConfiguredPDFDocumentHandler", true)) {
				// each page's master, as the renderer chose it (by the content a page starts with, for a merged run's
				// parts), so that its balloons take that master's scale (CR-100 §3.5)
				final org.docx4j.convert.out.fo.comments.AnchorPositions pages
						= listener instanceof org.docx4j.convert.out.fo.comments.AnchorPositions
								? (org.docx4j.convert.out.fo.comments.AnchorPositions) listener : null;
				foUserAgent.setDocumentHandlerOverride(
						new ConfiguredPDFDocumentHandler(new IFContext(foUserAgent), settings.getFopConfig()) {
							@Override
							public void startPage(int index, String name, String pageMasterName,
									java.awt.Dimension size) throws org.apache.fop.render.intermediate.IFException {
								if (pages != null) pages.pageMaster(index, pageMasterName);
								super.startPage(index, name, pageMasterName, size);
							}
						});
				fop = foUserAgent.newFop(MimeConstants.MIME_PDF, new NullOutputStream());
			} else {
				fop = fopFactory.newFop(MimeConstants.MIME_PDF, foUserAgent, new NullOutputStream());
			}
			Result result = new SAXResult(placeholderLookup == null ? fop.getDefaultHandler()
					: new PlaceholderReplacementHandler(fop.getDefaultHandler(), placeholderLookup));
			XmlSerializerUtil.serialize(foDocumentSrc, result, false, false);
		} catch (FOPException e) {
			throw new Docx4JException("Exception setting up the anchors' layout: " + e.getMessage(), e);
		}
		return true;
	}


	/**
	 * The FO as a Source parsed with docx4j's element-depth limit: as a StreamSource it was parsed
	 * with the JDK's, which on Java 25 (100) an FO 25 tables deep exceeds.
	 * @since 17.3.6
	 */
	private static Source foSource(String fo) throws Docx4JException {
		try {
			return XmlParserLimits.source(new StringReader(fo));
		} catch (javax.xml.parsers.ParserConfigurationException | org.xml.sax.SAXException e) {
			throw new Docx4JException("No SAX parser for the FO: " + e.getMessage(), e);
		}
	}

	private String setupApacheFopMime(FOSettings settings) {
	String ret = settings.getApacheFopMime();
		if (ret == null) {
			ret = MimeConstants.MIME_PDF;
		}
		return ret;
	}

	public static FORenderer getInstance() {
		if (instance == null) {
			synchronized (FORendererApacheFOP.class) {
				if (instance == null) {
					instance = new FORendererApacheFOP();
				}
			}
		}
		return instance;
	}

	
	protected void render(FOSettings settings, FopFactory fopFactory, FOUserAgent foUserAgent, String outputFormat, Source foDocumentSrc, PlaceholderReplacementHandler.PlaceholderLookup placeholderLookup, OutputStream outputStream) throws Docx4JException {
		
		/* Note that all paths here re-use the provided fopFactory.
		 * 
		 * It is up to the user whether they re-use their fopFactory across runs,
		 * or provide a new one for each export.
		 * 
		 * Creating a FopFactory via FopFactoryBuilder is not so expensive if you use
		 * docx4j's FOSettings, because we specify fonts explicitly and avoid:
		 *  
			    <renderer mime="application/pdf">
			      <fonts>
			        <auto-detect/>
			      </fonts>
			    </renderer>
		 *  
		 * If fopFactory is re-used across runs though,
		 * we need to use the DocumentHandlerOverride mechanism to 
		 * configure fonts on a per-document basis.
		 * 
		 * To make this happen, set property:
		 * 
		 *    docx4j.convert.out.fo.renderers.ConfiguredPDFDocumentHandler
		 *    
		 * (defaults to true).
    	 */
		
		
		Fop fop = null;
		Result result = null;
		try {
			
			if (foUserAgent==null) {
				log.warn("foUserAgent==null");
				foUserAgent = fopFactory.newFOUserAgent();
			}

			// Necessary for MIME_FOP_AREA_TREE case
			fopFactory.getFontManager().disableFontCache();
			
			if (
					Docx4jProperties.getProperty("docx4j.convert.out.fo.renderers.ConfiguredPDFDocumentHandler", true) 
						&& (outputFormat==MimeConstants.MIME_PDF || outputFormat==MimeConstants.MIME_FOP_AREA_TREE ) )
			{
				
				if (log.isDebugEnabled()) {
					log.debug("Reusing fopFactory with ConfiguredPDFDocumentHandler for " + outputFormat);
				}
				
				// Use it to configure our custom PDFDocumentHandler  
		        IFContext ifContext = new IFContext(foUserAgent);
		        ConfiguredPDFDocumentHandler pdfHandler =
		                new ConfiguredPDFDocumentHandler(ifContext, settings.getFopConfig());
				
				if (outputFormat==MimeConstants.MIME_PDF){
			        
			        // Let FOP create the IFRenderer and wire it to our PDFDocumentHandler.
			        foUserAgent.setDocumentHandlerOverride(pdfHandler);		        
			        
			        fop = foUserAgent.newFop(outputFormat, outputStream);
				}

				if (outputFormat==org.apache.fop.apps.MimeConstants.MIME_FOP_AREA_TREE) {

			        /*
			         * IFRenderer delegates setupFontInfo(...) to the document handler,
			         * so this renderer has our custom PDF font configuration.
			         */
			        IFRenderer pdfMimicRenderer = new IFRenderer(foUserAgent);
			        pdfMimicRenderer.setDocumentHandler(pdfHandler);

			        XMLRenderer areaTreeRenderer = new XMLRenderer(foUserAgent);
			        areaTreeRenderer.mimicRenderer(pdfMimicRenderer); // make the XMLRenderer mimic a different renderer by using its font setup.

			        // Override the renderer, not the document handler.
			        foUserAgent.setRendererOverride(areaTreeRenderer);			        
			        fop = foUserAgent.newFop(outputFormat, outputStream);
				}
				
			} else {
				if (log.isInfoEnabled()) {
					if (Docx4jProperties.getProperty("docx4j.convert.out.fo.renderers.ConfiguredPDFDocumentHandler", true)==false) {
						log.info("Using fopFactory WITHOUT ConfiguredPDFDocumentHandler");
						// Note to user: in this case, you should create a new fopFactory for each export
					} else {
						log.info("newFop: " + outputFormat);
					}
				}
				fop = fopFactory.newFop(outputFormat, foUserAgent, outputStream);	
				// same as userAgent.newFop(outputFormat, stream);
				
			}
			
			result = (placeholderLookup == null ?
					//1 Pass
					new SAXResult(fop.getDefaultHandler()) :
					//2 Pass
					new SAXResult(new PlaceholderReplacementHandler(fop.getDefaultHandler(), placeholderLookup)));
			
		} catch (FOPException e) {
			throw new Docx4JException("Exception setting up result for fo transformation: " + e.getMessage(), e);
		}
		
		XmlSerializerUtil.serialize(foDocumentSrc, result, false, false);
	}
	
	
	/**
	 * For first pass of two pass process, invoke org.apache.fop.apps.FormattingResults which can tell us the number of pages
	 * in each page sequence, and in the document as a whole.
	 *
	 * @param fopFactory
	 * @param outputFormat
	 * @param foDocumentSrc
	 * @param placeholderLookup
	 * @return
	 * @throws Docx4JException
	 * @deprecated the first pass without the conversion's fonts; since 17.3.9 {@link #render(String, FOSettings,
	 *     boolean, List, OutputStream)} calls {@link #calcResults(FOSettings, FopFactory, String, Source,
	 *     PlaceholderReplacementHandler.PlaceholderLookup)}
	 */
	@Deprecated
	protected FormattingResults calcResults(FopFactory fopFactory, String outputFormat, Source foDocumentSrc, PlaceholderReplacementHandler.PlaceholderLookup placeholderLookup) throws Docx4JException {
		return calcResults(null, fopFactory, outputFormat, foDocumentSrc, placeholderLookup);
	}

	/**
	 * The first pass of the two-pass render (a document that prints its page count, NUMPAGES or
	 * SECTIONPAGES): lays the FO out to count the pages, which the second pass prints.
	 *
	 * <p>Since 17.3.9 it lays out with the fonts the pass that renders uses: for PDF (and the
	 * area tree), the {@link ConfiguredPDFDocumentHandler} built from the conversion's own FOP
	 * configuration, as {@link #render(FOSettings, FopFactory, FOUserAgent, String, Source,
	 * PlaceholderReplacementHandler.PlaceholderLookup, OutputStream)} does.  Until then it took a
	 * plain user agent, so FOP set the document in fonts of its own finding, with advances
	 * docx4j had not corrected ({@code WordWidthsLazyFont}), and a layout a line different
	 * could print a total a page different from the document's: corpus 12301, 311 pages, read
	 * "Page N of 310" on every page once a cell measure moved a page edge.</p>
	 *
	 * @param settings the conversion's settings, for its FOP configuration; null for the plain
	 *     user agent of the deprecated overload
	 * @since 17.3.9
	 */
	protected FormattingResults calcResults(FOSettings settings, FopFactory fopFactory, String outputFormat,
			Source foDocumentSrc, PlaceholderReplacementHandler.PlaceholderLookup placeholderLookup) throws Docx4JException {
		Fop fop = null;
		Result result = null;
		try {
			// as in render(): docx4j specifies the fonts itself, so FOP's font cache is
			// not wanted here (and reading a stale or half-written one can fail hard)
			fopFactory.getFontManager().disableFontCache();
			// what newFop(outputFormat, stream) makes for itself, with page 0 allowed as in
			// the pass that renders, so the two passes number pages alike
			FOUserAgent foUserAgent = fopFactory.newFOUserAgent();
			allowPageNumberZero(foUserAgent);
			rowFirstPartRoom(foUserAgent);
			if (settings != null
					&& Docx4jProperties.getProperty("docx4j.convert.out.fo.renderers.ConfiguredPDFDocumentHandler", true)
					&& (MimeConstants.MIME_PDF.equals(outputFormat) || MimeConstants.MIME_FOP_AREA_TREE.equals(outputFormat))) {
				// the fonts of the pass that renders, so the page count is that layout's; a PDF
				// to nowhere for the area tree too, since only the count is wanted
				foUserAgent.setDocumentHandlerOverride(
						new ConfiguredPDFDocumentHandler(new IFContext(foUserAgent), settings.getFopConfig()));
				fop = foUserAgent.newFop(MimeConstants.MIME_PDF, new NullOutputStream());
			} else {
				fop = fopFactory.newFop(outputFormat, foUserAgent, new NullOutputStream());
			}
			result = new SAXResult(new PlaceholderReplacementHandler(fop.getDefaultHandler(), placeholderLookup));
		} catch (FOPException e) {
			throw new Docx4JException("Exception setting up result for fo transformation: " + e.getMessage(), e);
		}

		XmlSerializerUtil.serialize(foDocumentSrc, result, false, false);
		
		return fop.getResults();
	}
	
	
	/**
	 * Returns fopFactory.newFOUserAgent().  Allow user access to FOUserAgent, so they can setAccessibility(true).  Access to other settings
	 * is possible but unsupported.
	 * 
	 * @param wmlPackage
	 * @return
	 * @throws FOPException
	 */
	public static FOUserAgent getFOUserAgent(FOSettings settings, FopFactory fopFactory) throws Docx4JException, FOPException {
		
		if (fopFactory==null) {
			throw new Docx4JException("FopFactory is null");
		}
		// register the MathML renderer (jeuclid-fop) before the user agent is
		// built from the factory - this is the single point every build path funnels
		// through (FopReflective for toPDF, and render() when it builds its own)
		registerMathMLRenderer(fopFactory);
		settings.getSettings().put(FOP_FACTORY, fopFactory);

	    FOUserAgent foUserAgent = fopFactory.newFOUserAgent();
	    allowPageNumberZero(foUserAgent);
		rowFirstPartRoom(foUserAgent);
		textEffectPainter(foUserAgent, settings);
		settings.getSettings().put(FO_USER_AGENT, foUserAgent);
		
		return foUserAgent;
	}

	private static volatile java.lang.reflect.Method setTextEffectPainter;

	/**
	 * The conversion's text-effect painter on its user agent (CR-083 phase 5; fop/CR-043): the renderer calls it for
	 * each body run with a {@code docx4j:text-effect} id, once per run, font and line, and draws what it returns
	 * ({@link org.docx4j.convert.out.fo.TextEffectsFo}). Per conversion, not on the factory, which a caller may share
	 * across conversions and threads. Called reflectively, since this module compiles against a FOP without the method.
	 *
	 * @since 17.3.7
	 */
	static void textEffectPainter(FOUserAgent foUserAgent, FOSettings settings) {
		if (foUserAgent==null) return;
		java.util.function.BiFunction<String, java.util.Map<String, Object>, java.util.Map<String, Object>> painter
				= org.docx4j.convert.out.fo.TextEffectsFo.painter(settings);
		if (painter==null) return;
		try {
			java.lang.reflect.Method m = setTextEffectPainter;
			if (m==null) {
				m = FOUserAgent.class.getMethod("setTextEffectPainter", java.util.function.BiFunction.class);
				setTextEffectPainter = m;
			}
			m.invoke(foUserAgent, painter);
		} catch (ReflectiveOperationException | RuntimeException e) {
			log.warn("text-effects advertised but not callable: " + e);
		}
	}

	private static volatile java.lang.reflect.Method setPageNumberZeroAllowed;

	/**
	 * Word numbers a section from 0 where its {@code w:pgNumType} says {@code w:start="0"}
	 * (a cover page that is page 0, so the first numbered page is 1).  XSL 1.1 makes
	 * {@code initial-page-number} a positive integer and FOP makes 0 into 1, so every PAGE
	 * and PAGEREF of the section printed one high.  The docx4j FO renderer honours 0 where the
	 * user agent allows it (capability page-number-zero, fork CR-012); it is called
	 * reflectively, since this module compiles against a FOP without the method.  Measured
	 * on the six corpus documents that start at 0 (renderer 2.11-docx4j.5-SNAPSHOT, fork
	 * fab8f6268): 13347 0.8981 -> 0.9444, 6083 0.9207 -> 0.9627, 4899 0.8983 -> 0.9267,
	 * 6251 0.9740 -> 0.9760, nothing else moving (Enterprise CR-001 §6.6 item 38).
	 *
	 * @since 17.3.1
	 */
	static void allowPageNumberZero(FOUserAgent foUserAgent) {
		if (foUserAgent==null
				|| !org.docx4j.convert.out.fo.FopCapabilities.has(
						org.docx4j.convert.out.fo.FopCapabilities.Capability.PAGE_NUMBER_ZERO)) {
			return;
		}
		try {
			java.lang.reflect.Method m = setPageNumberZeroAllowed;
			if (m==null) {
				m = FOUserAgent.class.getMethod("setPageNumberZeroAllowed", boolean.class);
				setPageNumberZeroAllowed = m;
			}
			m.invoke(foUserAgent, Boolean.TRUE);
		} catch (ReflectiveOperationException | RuntimeException e) {
			log.warn("page-number-zero advertised but not callable: " + e);
		}
	}

	private static volatile java.lang.reflect.Method setRowFirstPartRoom;

	/**
	 * Word starts a table row at a page's foot only where its first line fits with the
	 * cell's bottom margin below it, and then splits the row after that line if the next
	 * does not fit; FOP measured a row's first part without the padding its cells give up
	 * at a split, and started the row wherever the line alone fit.  The docx4j FO renderer
	 * applies Word's condition where the user agent asks (capability row-first-part-room,
	 * fork CR-025, off by default there since an Apache element-list test expects the old
	 * width); called reflectively, as the module compiles against a FOP without the method.
	 * Measured on 11657 (2393 one-line rows, 28-twip margins): page 30 ends at row 53 as
	 * Word's does, where row 54's first line had been set in the room of the margin
	 * (Enterprise CR-001 §6.6 item 48).
	 *
	 * @since 17.3.2
	 */
	static void rowFirstPartRoom(FOUserAgent foUserAgent) {
		if (foUserAgent==null
				|| !org.docx4j.convert.out.fo.FopCapabilities.has(
						org.docx4j.convert.out.fo.FopCapabilities.Capability.ROW_FIRST_PART_ROOM)) {
			return;
		}
		try {
			java.lang.reflect.Method m = setRowFirstPartRoom;
			if (m==null) {
				m = FOUserAgent.class.getMethod("setRowFirstPartRoom", boolean.class);
				setRowFirstPartRoom = m;
			}
			m.invoke(foUserAgent, Boolean.TRUE);
			log.debug("row-first-part-room: on (" + foUserAgent + ")");
		} catch (ReflectiveOperationException | RuntimeException e) {
			log.warn("row-first-part-room advertised but not callable: " + e);
		}
	}

	/**
	 * Get a FopFactoryBuilder, automagically preconfigured with font info.
	 * Uses default ResourceResolver.
	 * defaultBaseURI can be set at property "docx4j.Convert.Out.fop.FopConfParser.defaultBaseURI"
	 * 
	 * @param settings
	 * @return
	 * @throws FOPException
	 */
	public static FopFactoryBuilder getFopFactoryBuilder(FOSettings settings) throws FOPException {
//		(new Throwable()).printStackTrace();
		return getFopFactoryBuilder(settings, null);
	}

	private static Boolean mathMLRendererAvailable = null;

	/**
	 * Whether a MathML renderer (the jeuclid-fop plugin) is on the classpath.
	 * When true, the FO exporters emit equations as MathML inside
	 * fo:instream-foreign-object (which this plugin renders); when false they fall
	 * back to the equation's text. jeuclid is a default dependency but a consumer
	 * may exclude it. See CR-008-math-pdf-fo.
	 *
	 * @since 17.0.4
	 */
	public static boolean isMathMLRendererAvailable() {
		if (mathMLRendererAvailable == null) {
			try {
				Class.forName("net.sourceforge.jeuclid.fop.plugin.JEuclidFopFactoryConfigurator");
				mathMLRendererAvailable = Boolean.TRUE;
			} catch (Throwable t) {
				mathMLRendererAvailable = Boolean.FALSE;
				log.info("No MathML renderer (jeuclid-fop) on the classpath; equations in PDF will be rendered as text.");
			}
		}
		return mathMLRendererAvailable;
	}

	/** Register the jeuclid-fop MathML plugin with the factory, if present. */
	private static void registerMathMLRenderer(FopFactory fopFactory) {
		if (!isMathMLRendererAvailable()) {
			return;
		}
		try {
			Class<?> configurator = Class.forName(
					"net.sourceforge.jeuclid.fop.plugin.JEuclidFopFactoryConfigurator");
			configurator.getMethod("configure", FopFactory.class).invoke(null, fopFactory);
			log.debug("Registered JEuclid MathML renderer with FOP");
		} catch (Throwable t) {
			log.warn("Couldn't register the JEuclid MathML renderer: " + t.getMessage());
		}
	}

	/**
	 * Get a FopFactoryBuilder, automagically preconfigured with font info.
	 * Uses the specified ResourceResolver.
	 * defaultBaseURI can be set at property "docx4j.Convert.Out.fop.FopConfParser.defaultBaseURI"
	 * 
	 * @param settings
	 * @param resourceResolver  your custom resourceResolver 
	 * @return
	 * @throws FOPException
	 */
	public static FopFactoryBuilder getFopFactoryBuilder(FOSettings settings, ResourceResolver resourceResolver) throws FOPException {

		// Which FOP this is (Apache's, or the docx4j FO renderer with its hooks): probed and
		// logged once, and the hook-dependent rules read it.  CR-020.  @since 17.2.0
		FopCapabilities.get();

		org.docx4j.convert.out.fopconf.Fop fopConfig = settings.getFopConfig();
		String userConfig = XmlUtils.marshaltoString(fopConfig, Context.getFopConfigContext());
		if (log.isDebugEnabled()) {
			log.debug(userConfig);
		}
		
		InputStream is = IOUtils.toInputStream(userConfig, "UTF-8");		
		
		try {
			
			// Default base URI must not be null
			String baseUriProperty=Docx4jProperties.getProperty("docx4j.convert.out.fop.FopConfParser.defaultBaseURI");
			
			URI defaultBaseURI = null;
			if (baseUriProperty==null) {
				log.debug("Using defaultBaseURI");
				defaultBaseURI = new java.io.File(".").toURI();
			} else {
				log.debug("Using baseURI " + baseUriProperty);
				defaultBaseURI = new URI(baseUriProperty);
			}

			/* FOP reads each font from its embed-url itself, through this resolver.  It is
			 * wrapped so that a TrueType font whose last glyph is empty gets the byte or two
			 * FOP's subsetter reads past the end of - without which the font is silently not
			 * embedded at all (FontPaddingResourceResolver says why, and which fonts).  The
			 * wrapper passes everything else through untouched, and FOP's own default
			 * resolver is what it wraps when the caller supplied none.  @since 17.2.0 */
			FopConfParser fopConfParser = new FopConfParser(is, defaultBaseURI,
					FontPaddingResourceResolver.wrap(resourceResolver));
			FopFactoryBuilder builder = fopConfParser.getFopFactoryBuilder();
			/* FOP's font cache (~/.fop/fop-fonts.cache) is a serialized object graph,
			 * shared by every FOP on the machine and written without locking.  docx4j
			 * lists the fonts it wants explicitly, so the cache saves it nothing; but
			 * a stale or half-written cache file makes FontCache.loadFrom throw a
			 * ClassCastException (which FOP does not catch), and every export then
			 * fails until someone deletes the file.  So don't use it, unless the
			 * caller's fop config asked for it.  @since 17.0.5
			 */
			if (fopConfig == null || fopConfig.isUseCache() == null || !fopConfig.isUseCache().booleanValue()) {
				builder.getFontManager().disableFontCache();
			}
			// FopFactoryCustomizer services (e.g. org.docx4j.fop.wordlayout's Word layout, on by default). @since 17.0.5
			for (FopFactoryCustomizer customizer : java.util.ServiceLoader.load(FopFactoryCustomizer.class)) {
				try {
					customizer.customize(builder, settings);
				} catch (Exception e) {
					log.warn("FopFactoryCustomizer " + customizer.getClass().getName() + " failed: " + e.getMessage(), e);
				}
			}
			return builder;

//			log.debug("FOP configured OK." );
//			return fopFactoryBuilder.build();
			
		} catch (Exception e) {
			log.error("Can't set up FOP 2.x; " + e.getMessage() );
			log.error(e.getMessage(), e);
			throw new FOPException(e.getMessage(), e);
		}
	}

	

}