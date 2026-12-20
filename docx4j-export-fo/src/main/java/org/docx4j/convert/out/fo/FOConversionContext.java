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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.convert.out.AbstractConversionSettings;
import org.docx4j.convert.out.ConversionFeatures;
import org.docx4j.convert.out.FORenderer;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.convert.out.common.AbstractWriterRegistry;
import org.docx4j.convert.out.common.ConversionSectionWrapper;
import org.docx4j.convert.out.common.ConversionSectionWrappers;
import org.docx4j.convert.out.common.writer.AbstractMessageWriter;
import org.docx4j.convert.out.fo.renderers.FORendererApacheFOP;
import org.docx4j.convert.out.fo.renderers.FORendererDummy;
import org.docx4j.fonts.RunFontSelector;
import org.docx4j.fonts.RunFontSelector.RunFontActionType;
import org.docx4j.fonts.RunFontSelector.RunFontCharacterVisitor;
import org.docx4j.model.images.ConversionImageHandler;
import org.docx4j.model.pagination.PaginationAreaTreeHandler;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;

/**
 * See /docs/developer/Convert_Out.docx for an overview of
 * the design.
 * 
 * @author Alberto Zerolo
 *
 */
public class FOConversionContext extends AbstractWmlConversionContext {
	
	private static Logger log = LoggerFactory.getLogger(FOConversionContext.class);

	protected boolean requires2PassChecked = false;
	protected boolean requires2Pass = false;
	protected FORenderer foRenderer;

	/** The conversion's author inks under byAuthor, scanned lazily once; see {@link #getAuthorInks()}. */
	private org.docx4j.model.revisions.AuthorInks authorInks;
	private boolean authorInksScanned = false;
	
	//The model registry is per output type a singleton
	protected static final AbstractWriterRegistry FO_WRITER_REGISTRY = 
		new AbstractWriterRegistry() {
			@Override
			protected void registerDefaultWriterInstances() {
				registerWriter(new TableWriter());
				registerWriter(new SymbolWriter());
				registerWriter(new BrWriter());
				registerWriter(new FldSimpleWriter());
				registerWriter(new BookmarkStartWriter());
				registerWriter(new HyperlinkWriter());
				registerWriter(useFloats() ? new FOPictWriterFloatUsed() : new FOPictWriterFloatAvoided());
			}
		};

	/**
	 * docx4j.convert.out.fo.pictures.float (default true): whether a picture or
	 * text box Word wraps text around may be rendered as an fo:float.
	 *
	 * <p>FOP's side floats are unreliable: a float of any height followed by
	 * content that overflows the page (a table row taller than the space left, say)
	 * makes it throw NoSuchElementException from LMiter.next, under
	 * PageBreaker.handleFloatLayout, and the whole export fails.  Set this false to
	 * lay such objects out in the flow instead (no text beside them, but the export
	 * completes).  Since 17.0.5 a text box is never a float in any case; this
	 * governs anchored pictures with square/tight/through wrapping, and which
	 * picture writer is registered here.</p>
	 *
	 * @since 17.0.5
	 */
	public static final String FLOAT_PROPERTY = "docx4j.convert.out.fo.pictures.float";

	/** @since 17.0.5 */
	public static boolean useFloats() {
		return org.docx4j.Docx4jProperties.getProperty(FLOAT_PROPERTY, true);
	}
			
	//The message writer for pdf	
	protected static final AbstractMessageWriter FO_MESSAGE_WRITER = new AbstractMessageWriter() {
		@Override
		protected String getOutputPrefix() {
			return "<fo:block xmlns:fo=\"http://www.w3.org/1999/XSL/Format\"  " 
					+ "font-size=\"12pt\" "
		        	+ "color=\"red\" "
		        	+ "font-family=\"sans-serif\" "
		        	+ "line-height=\"15pt\" "
		        	+ "space-after.optimum=\"3pt\" "
		        	+ "text-align=\"justify\"> ";
		}
		@Override
		protected String getOutputSuffix() {
			return "</fo:block>";
		}
	};

	public FOConversionContext(FOSettings settings, WordprocessingMLPackage wmlPackage, ConversionSectionWrappers conversionSectionWrappers) throws CyclicStylesException {
		super(FO_WRITER_REGISTRY, FO_MESSAGE_WRITER, settings, wmlPackage, conversionSectionWrappers, createRunFontSelector(wmlPackage));
		// which Word's fonts decide a line's metrics, and whether Windows' digit substitution applies (17.3.9)
		if (settings!=null && getRunFontSelector()!=null) getRunFontSelector().setTarget(settings.getTarget());
		this.foRenderer = initializeFoRenderer(settings);
	}

	/**
	 * The inks this conversion draws tracked changes in where it draws them by author
	 * ({@code docx4j.convert.out.fo.revisions.colour} or {@link FOSettings#setRevisionColour}); null with the fixed
	 * colours. Scanned from the package lazily once per conversion, so every equation's MathML converter shares the
	 * same instance rather than scanning the document for every equation.
	 *
	 * @since 17.3.10
	 */
	public org.docx4j.model.revisions.AuthorInks getAuthorInks() {
		if (!authorInksScanned) {
			authorInksScanned = true;
			if (getConversionSettings() instanceof FOSettings
					&& org.docx4j.convert.out.fo.comments.ChangeBars.byAuthor((FOSettings) getConversionSettings())) {
				WordprocessingMLPackage pkg = getWmlPackage();
				if (getConversionSettings().getOpcPackage() instanceof WordprocessingMLPackage) {
					pkg = (WordprocessingMLPackage) getConversionSettings().getOpcPackage();
				}
				authorInks = org.docx4j.model.revisions.AuthorInks.of(pkg);
			}
		}
		return authorInks;
	}
	
	protected static RunFontSelector createRunFontSelector(WordprocessingMLPackage wmlPackage) {
		
		RunFontSelector runFontSelector = new RunFontSelector(wmlPackage, 
				
			new RunFontCharacterVisitor() {
			
	    		DocumentFragment df;			
				StringBuilder sb = new StringBuilder(1024); 
				Element span;
				
				String lastFont;
				String fallbackFontName; 
				
				private Document document;
				@Override
				public void setDocument(Document document) {
					this.document = document;
					 df = document.createDocumentFragment();
				}
				
				private boolean spanReusable = true;
				public boolean isReusable() {
					return spanReusable;
				}
	
				public void addCharacterToCurrent(char c) {
			    	sb.append(c);		
				}

				@Override
				public void addCodePointToCurrent(int cp) {
					
					sb.append(new String(Character.toChars(cp)));
				}
				
				public void finishPrevious() {
					
			    	if (sb.length()>0) {
			    		if (span==null) { // init
			    			span = runFontSelector.createElement(document);	
			    			// so that spaces have correct font set
			    			if (lastFont!=null) {
								runFontSelector.setAttribute(span, lastFont); 			    				
			    			}
			    		}
				    	df.appendChild(span);   
				    	span.setTextContent(sb.toString()); 
//				    	log.info("span: " + sb.toString()); 
				    	sb.setLength(0);
			    	}		
				}
	
				public void createNew() {
					span = runFontSelector.createElement(document);			
				}
	
				public void setMustCreateNewFlag(boolean val) {
					spanReusable = !val;
				}
	
				public void fontAction(String fontname) {
					
//					System.out.println("FO RFS fontname: " + fontname);
//    				Throwable t = new Throwable();
//    				t.printStackTrace();
					
					
					if (fontname==null) {
						runFontSelector.setAttribute(span, fallbackFontName); 						
					} else {
						runFontSelector.setAttribute(span, fontname); 
						lastFont = fontname;
					}
				}

				@Override
				public Object getResult() {
					span=null; // ready for next time
					return df;
				}

				private RunFontSelector runFontSelector;
				@Override
				public void setRunFontSelector(RunFontSelector runFontSelector) {
					this.runFontSelector = runFontSelector;
				}

				@Override
				public void setFallbackFont(String fontname) {
					fallbackFontName = fontname;
					
				}


				
			}, RunFontActionType.XSL_FO);
		runFontSelector.setGsubFeatures(gsubFeatures());
		return runFontSelector;
	}

	/**
	 * Whether to write Word's ligature setting as {@code fox:gsub-features} (fork CR-001): when
	 * the FO renderer has the hook, unless docx4j.convert.out.fo.gsubFeatures says otherwise
	 * (true writes it whatever the renderer, for inspecting the FO; false never).
	 *
	 * @since 17.3.0
	 */
	static boolean gsubFeatures() {
		String p = org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.gsubFeatures");
		if ("true".equalsIgnoreCase(p)) return true;
		if ("false".equalsIgnoreCase(p)) return false;
		return FopCapabilities.has(FopCapabilities.Capability.GSUB_FEATURES);
	}

	/**
	 * Whether to write Word's ligature setting as {@code fox:gsub-features} on the SVG text docx4j writes (WordArt):
	 * when the FO renderer has the SVG hook (fork fop/CR-047, {@code svg-gsub-features}), unless
	 * docx4j.convert.out.fo.gsubFeatures says otherwise, as for {@link #gsubFeatures()}; never where
	 * docx4j.convert.out.fo.ligatures=true, which applies the font's features to everything, as on a body run.
	 *
	 * @since 17.3.7
	 */
	static boolean svgGsubFeatures() {
		if (org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.ligatures", false)) return false;
		String p = org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.gsubFeatures");
		if ("true".equalsIgnoreCase(p)) return true;
		if ("false".equalsIgnoreCase(p)) return false;
		return FopCapabilities.has(FopCapabilities.Capability.SVG_GSUB_FEATURES);
	}
	
	
	protected FORenderer initializeFoRenderer(FOSettings settings) {
		
		FORenderer ret = settings.getCustomFoRenderer();
		if (ret == null) {
			if (FOSettings.INTERNAL_FO_MIME.equals(settings.getApacheFopMime())) {
				ret = FORendererDummy.getInstance();
				forceRequires1Pass();
			}
			else {
				ret = FORendererApacheFOP.getInstance();
			}
			settings.setCustomFoRenderer(ret); // make sure this is always set
		}
		return ret;
	}

	@Override
	protected ConversionImageHandler initializeImageHandler(AbstractConversionSettings settings, ConversionImageHandler handler) {
		if (handler == null) {
			//setup a private image handler if there is none in the configuration.
			handler = (settings.getImageDirPath() != null ? 
					new FOConversionImageHandler(settings.getImageDirPath(), true) : 
					new FOConversionImageHandler());
		}
		// the picture settings of this conversion (CR-029), where FOSettings gives them
		if (settings instanceof FOSettings && handler instanceof org.docx4j.model.images.AbstractConversionImageHandler) {
			FOSettings fo = (FOSettings) settings;
			org.docx4j.model.images.AbstractConversionImageHandler h = (org.docx4j.model.images.AbstractConversionImageHandler) handler;
			if (fo.getImageResolution() != null) h.setPictureResolution(fo.getImageResolution());
			if (fo.getImageCrop() != null) h.setPictureCrop(fo.getImageCrop());
		}
		return handler;
	}
	
	/** paraId to the number of blocks written for it (CR-012); null until the first. */
	private Map<String, Integer> paragraphFoIds;

	/** The paragraph being converted: its block id (null: no ids for it) and how much of
	 *  its text the runs met so far stand for (CR-012). */
	private static final class ParagraphFrame {
		final String foId;
		int offset = 0;
		/** runs standing for no text share an offset with the run after them: a counter keeps the ids unique */
		int lastIdOffset = -1;
		int sameOffset = 0;
		ParagraphFrame(String foId) { this.foId = foId; }
	}
	private final java.util.ArrayDeque<ParagraphFrame> paragraphFrames = new java.util.ArrayDeque<ParagraphFrame>();

	/**
	 * The generator is about to convert this paragraph's content: returns the id for its
	 * block (see {@link #paragraphFoId(String)}), and opens the count its runs' ids are
	 * taken from.  Pair with {@link #endParagraph()}.  Nested paragraphs (a note's, a
	 * text box's) keep their own count.
	 *
	 * @since 17.2.0
	 */
	public String beginParagraph(String paraId) {
		String foId = paragraphFoId(paraId);
		paragraphFrames.push(new ParagraphFrame(foId));
		return foId;
	}

	public void endParagraph() {
		if (!paragraphFrames.isEmpty()) paragraphFrames.pop();
	}

	/**
	 * The id for this run's inline: {@code r-<paragraph id>-<offset>}, the offset being
	 * how many characters of the paragraph's text ({@link org.docx4j.model.pagination.RunText})
	 * the runs before it stand for; null where the paragraph has no id.  Counts the run
	 * off either way.  A run standing for no text (a field character's, a picture's)
	 * shares its offset with the run after it, so the second and later runs at an offset
	 * get {@code .<n>} appended, which keeps the ids unique in the FO document; the area
	 * tree reader ignores the suffix.
	 *
	 * @since 17.2.0
	 */
	public String runFoId(org.docx4j.wml.R r) {
		ParagraphFrame frame = paragraphFrames.peek();
		if (frame == null || frame.foId == null) return null; // no ids: nothing to count
		String id = PaginationAreaTreeHandler.FO_RUN_ID_PREFIX
				+ frame.foId.substring(PaginationAreaTreeHandler.FO_ID_PREFIX.length()) + "-" + frame.offset;
		if (frame.offset == frame.lastIdOffset) {
			id += "." + (++frame.sameOffset);
		} else {
			frame.lastIdOffset = frame.offset;
			frame.sameOffset = 0;
		}
		frame.offset += org.docx4j.model.pagination.RunText.length(r);
		return id;
	}

	/** The FO visitor resolves table paragraphs in their cell context (CR-030 phase 3); on
	 *  the XSLT pathway nothing reports the tables, so the context stays null there and the
	 *  preprocess's synthetic styles carry the table's formatting.  @since 17.3.1 */
	@Override
	protected boolean tracksTableContext() {
		return true;
	}

	@Override
	public void enterTextBox() {
		super.enterTextBox();
		paragraphFrames.push(new ParagraphFrame(null)); // its runs are not the paragraph's
	}

	@Override
	public void exitTextBox() {
		super.exitTextBox();
		if (!paragraphFrames.isEmpty()) paragraphFrames.pop();
	}

	/**
	 * The {@code id} for this paragraph's fo:block, or null for none: the paragraph's
	 * {@code w14:paraId} prefixed, when {@link ConversionFeatures#PP_FO_PARAGRAPH_IDS} is
	 * on and the paragraph is the main document part's (a header or footer paragraph
	 * would recur on every page, and a note's paragraphs are not keyed) and not in a text
	 * box (laid out where the box is, not in the flow; not keyed either).  A paragraph
	 * written more than once (the preprocessing splits one at a page break inside it)
	 * gets a counter on its later ids, since ids must be unique in the FO document.
	 *
	 * @see PaginationAreaTreeHandler#foId(String, int)
	 * @since 17.2.0
	 */
	public String paragraphFoId(String paraId) {

		if (paraId == null || paraId.isEmpty()
				|| getConversionSettings() == null
				|| !getConversionSettings().getFeatures().contains(ConversionFeatures.PP_FO_PARAGRAPH_IDS)
				|| !(getCurrentPart() instanceof MainDocumentPart)
				|| isInTextBox()) {
			return null;
		}
		if (paragraphFoIds == null) paragraphFoIds = new HashMap<String, Integer>();
		Integer n = paragraphFoIds.get(paraId);
		int occurrence = (n == null ? 0 : n.intValue());
		paragraphFoIds.put(paraId, Integer.valueOf(occurrence + 1));
		return PaginationAreaTreeHandler.foId(paraId, occurrence);
	}

	public FORenderer getFORenderer() {
		return foRenderer;
	}

	/** The page borders' regions on each section's page masters, as {@link PageBorders} built them: region name to
	 *  what is drawn there.  @since 17.3.9 */
	private final Map<ConversionSectionWrapper, Map<String, List<PageBorders.Piece>>> pageBorderRegions =
			new java.util.IdentityHashMap<ConversionSectionWrapper, Map<String, List<PageBorders.Piece>>>();

	/** @since 17.3.9 (CR-101) */
	Map<ConversionSectionWrapper, Map<String, List<PageBorders.Piece>>> getPageBorderRegions() {
		return pageBorderRegions;
	}

	/** The sections whose page border PageBorders has reported, so that it reports each once a conversion. */
	private final java.util.Set<String> pageBordersReported = new java.util.HashSet<String>();

	/** @since 17.3.9 (CR-101) */
	java.util.Set<String> getPageBordersReported() {
		return pageBordersReported;
	}

	/** If it is a 2 pass generation, the xslfo document can't be generated independently of 
	 *  a rendering step. Some APIs return a xslfo document without rendering it (XSLFOExporterNonXSLT,
	 *  Conversion.outputXSLFO), for this cases this method ensures, that the document doesn't require
	 *  the corresponding parameters but if a 2 pass generation was required the rendered document 
	 *  will show errors.      
	 */
	public void forceRequires1Pass() {
		requires2PassChecked = true;
		requires2Pass = false;
	}
	
	public boolean isRequires2Pass() {
		if (!requires2PassChecked) {
			requires2Pass = checkRequires2Pass();
			requires2PassChecked = true;
		}
		return requires2Pass;
	}

	/** A 2 pass pdf generation is required if the result of fo:page-number-citation-last does not correspond
	 *  to the field results of NUMPAGES or SECTIONPAGES. This is the case when one of those fields are used and:
	 * <ul>
	 * <li>There is an explicit start of page numbers (> 1 in the first section, anything in the following sections) or</li>
	 * <li>The document contains more than 1 section (and SECTIONPAGES is used).</li>
	 * </ul>
	 * In theory, a different page number formatting of NUMPAGES or SECTIONPAGES should also trigger a 2 pass 
	 * conversion. This case is ignored to have a consistent behavior with the page refs and reduce the amount 
	 * of 2 passes. 
	 * 
	 * @return
	 */
	protected boolean checkRequires2Pass() {
	boolean ret = false;
	boolean sectionPagesUsed = false;
	boolean numPagesUsed = false;
	ConversionSectionWrapper wrapper = null;
	List<ConversionSectionWrapper> wrapperList = getSections().getList();
		for (int i=0; (!ret) && (i < wrapperList.size()); i++) {
			wrapper = wrapperList.get(i);
			if (wrapper.getPageNumberInformation().getPageStart() > -1) {
				ret = ((i == 0) && (wrapper.getPageNumberInformation().getPageStart() != 1)) ||
					  (i > 0);
			}
			if (wrapper.getPageNumberInformation().isSectionpagesPresent()) {
				sectionPagesUsed = true;
			}
			/* A NUMPAGES in any section but the last becomes a
			 * fo:page-number-citation-last naming a *later* page-sequence, which FOP
			 * cannot resolve while it lays that section out - so it painted nothing at
			 * all where Word prints the total on every page.  The 2-pass path resolves
			 * the count from the area tree first, which is what it exists for.
			 * @since 17.1.0 */
			if (wrapper.getPageNumberInformation().isNumpagesPresent()
					&& (i < wrapperList.size()-1 || twoPassForNumpages())) {
				numPagesUsed = true;
			}
		}
		return (ret || numPagesUsed || ((sectionPagesUsed) && (wrapperList.size() > 1)));
	}

	/**
	 * Whether a NUMPAGES anywhere makes the conversion two-pass, so that the count is
	 * written as a literal the way Word prints it, rather than as an
	 * {@code fo:page-number-citation-last} FOP resolves after it has broken the line.
	 *
	 * <p>FOP reserves the width of "MMM" for an unresolved citation.  Measured on a
	 * corpus document whose footer is an image, "Trang ", the page number, "/" and the
	 * count: the line no longer fitted and wrapped, Word's "Trang 1/ 2" at y=775.7
	 * x=525.3..572.0 becoming "Trang 1/" at 761.9 and "2" at 775.6 x=40.5, and the
	 * footer region grew to 53.5pt, costing the body that much on every page.  A
	 * document of several sections was already two-pass for the same field.</p>
	 *
	 * <p>Set {@code docx4j.convert.out.fo.twoPassForNumpages} to false to keep the
	 * single pass (and the citation) where the second render costs too much.</p>
	 *
	 * @since 17.1.0
	 */
	private static boolean twoPassForNumpages() {
		return org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.twoPassForNumpages", true);
	}

}
