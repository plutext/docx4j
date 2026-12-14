/*
 *  Copyright 2007-2008, Plutext Pty Ltd.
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

package org.docx4j.openpackaging.packages;


import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Map;
import java.util.Set;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;
import jakarta.xml.bind.Unmarshaller;
import javax.xml.transform.Source;
import javax.xml.transform.Templates;
import javax.xml.transform.stream.StreamSource;

import org.docx4j.jaxb.McLoadMode;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.flatOpcXml.FlatOpcXmlCreator;
import org.docx4j.fonts.IdentityPlusMapper;
import org.docx4j.fonts.Mapper;
import org.docx4j.jaxb.Context;
import org.docx4j.model.structure.DocumentModel;
import org.docx4j.model.structure.HeaderFooterPolicy;
import org.docx4j.model.structure.PageDimensions;
import org.docx4j.model.structure.PageSizePaper;
import org.docx4j.openpackaging.contenttype.ContentType;
import org.docx4j.openpackaging.contenttype.ContentTypeManager;
import org.docx4j.openpackaging.contenttype.ContentTypes;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.exceptions.InvalidFormatException;
import org.docx4j.openpackaging.parts.DocPropsCorePart;
import org.docx4j.openpackaging.parts.DocPropsCustomPart;
import org.docx4j.openpackaging.parts.DocPropsExtendedPart;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.ThemePart;
import org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FontTablePart;
import org.docx4j.openpackaging.parts.WordprocessingML.GlossaryDocumentPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.utils.ResourceUtils;
import org.docx4j.wml.CTSettings;
import org.docx4j.wml.Document;
import org.docx4j.wml.SectPr;
import org.docx4j.wml.Styles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;







/**
 * @author jharrop
 *
 */
public class WordprocessingMLPackage extends OpcPackage {
	
	// What is a Word document these days?
	//
	// Well, a package is a logical entity which holds a collection of parts	
	// And a word document is exactly a WordProcessingML package	
	// Which has a Main Document Part, and optionally, a Glossary Document Part

	/* So its a Word doc if:
	 * 1. _rels/.rels tells you where to find an office document
	 * 2. [Content_Types].xml tells you that office document is   
	 *    of content type application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml
	
	 * A minimal docx has:
	 * 
	 * [Content_Types].xml containing:
	 * 1. <Default Extension="rels" ...
	 * 2. <Override PartName="/word/document.xml"...
	 * 
	 * _rels/.rels with a target for word/document.xml
	 * 
	 * word/document.xml
	 */
	
	protected static Logger log = LoggerFactory.getLogger(WordprocessingMLPackage.class);
		
	
	// Main document
	protected MainDocumentPart mainDoc;
	
	// (optional) Glossary document
	protected GlossaryDocumentPart glossaryDoc;
	
	private ProtectDocument documentProtectionSettings = new ProtectDocument(this);
	public ProtectDocument getProtectionSettings() {
		return documentProtectionSettings;
	}
	
	
	private DocumentModel documentModel;
	public DocumentModel getDocumentModel() {
		if (documentModel==null) {
			documentModel = new DocumentModel(this);
		}
		return documentModel;
	}
	
	private HeaderFooterPolicy headerFooterPolicy;	
	@Deprecated	
	public HeaderFooterPolicy getHeaderFooterPolicy() {
		int last = getDocumentModel().getSections().size();
		if (last>0) {
			// Should always be the case, since we add one,
			// even if the document contains no sectPr
			return getDocumentModel().getSections().get(last-1).getHeaderFooterPolicy();
		} else {
			log.error("Unexpected - zero sections?!");
			return null;
		}
	}
	
	/**
	 * Constructor.  Also creates a new content type manager
	 * 
	 */	
	public WordprocessingMLPackage() {
		super();
		setContentType(new ContentType(ContentTypes.WORDPROCESSINGML_DOCUMENT));
	}
	/**
	 * Constructor.
	 *  
	 * @param contentTypeManager
	 *            The content type manager to use 
	 */
	public WordprocessingMLPackage(ContentTypeManager contentTypeManager) {
		super(contentTypeManager);
		setContentType(new ContentType(ContentTypes.WORDPROCESSINGML_DOCUMENT));
	}
	
	
	
	/**
	 * Convenience method to create a WordprocessingMLPackage
	 * from an existing File (.docx zip or .xml Flat OPC).
     *
	 * @param docxFile
	 *            The docx file 
	 */	
	public static WordprocessingMLPackage load(java.io.File docxFile) throws Docx4JException {
		
		return (WordprocessingMLPackage)OpcPackage.load(docxFile);
	}

	/**
	 * Convenience method to create a WordprocessingMLPackage
	 * from an existing stream(.docx zip or .xml Flat OPC).
     *
	 * @param docxFile
	 *            The docx file 
	 */	
	public static WordprocessingMLPackage load(InputStream is) throws Docx4JException {
		
		return (WordprocessingMLPackage)OpcPackage.load(is);
	}

	/**
	 * As {@link #load(java.io.File)}, loading each part's mc:AlternateContent at block, row or
	 * cell level in this mode (CR-051 section 3.2) instead of the property's
	 * {@value McLoadMode#PROPERTY}: {@link McLoadMode#PRESERVE} for a tool that must reproduce
	 * its input.  A null mode is the property's.
	 *
	 * @since 17.3.4 (CR-051 phase 1)
	 */
	public static WordprocessingMLPackage load(java.io.File docxFile, McLoadMode mode) throws Docx4JException {
		
		return (WordprocessingMLPackage)OpcPackage.load(docxFile, mode);
	}

	/**
	 * As {@link #load(InputStream)}, loading each part's mc:AlternateContent at block, row or
	 * cell level in this mode (CR-051 section 3.2); see {@link #load(java.io.File, McLoadMode)}.
	 *
	 * @since 17.3.4 (CR-051 phase 1)
	 */
	public static WordprocessingMLPackage load(InputStream is, McLoadMode mode) throws Docx4JException {
		
		return (WordprocessingMLPackage)OpcPackage.load(is, mode);
	}

	/**
	 * As {@link #load(java.io.File)}, under these options (CR-075 D1).
	 *
	 * @since 17.3.6 (CR-075 phase 1)
	 */
	public static WordprocessingMLPackage load(java.io.File docxFile, org.docx4j.openpackaging.io3.LoadOptions options) throws Docx4JException {
		
		return (WordprocessingMLPackage)OpcPackage.load(docxFile, options);
	}

	/**
	 * As {@link #load(InputStream)}, under these options (CR-075 D1).
	 *
	 * @since 17.3.6 (CR-075 phase 1)
	 */
	public static WordprocessingMLPackage load(InputStream is, org.docx4j.openpackaging.io3.LoadOptions options) throws Docx4JException {
		
		return (WordprocessingMLPackage)OpcPackage.load(is, options);
	}
	
	
	public boolean setPartShortcut(Part part, String relationshipType) {
		
		if (relationshipType.equals(Namespaces.PROPERTIES_CORE)) {
			docPropsCorePart = (DocPropsCorePart)part;
			log.debug("Set shortcut for docPropsCorePart");
			return true;			
		} else if (relationshipType.equals(Namespaces.PROPERTIES_EXTENDED)) {
			docPropsExtendedPart = (DocPropsExtendedPart)part;
			log.debug("Set shortcut for docPropsExtendedPart");
			return true;			
		} else if (relationshipType.equals(Namespaces.PROPERTIES_CUSTOM)) {
			docPropsCustomPart = (DocPropsCustomPart)part;
			log.debug("Set shortcut for docPropsCustomPart");
			return true;			
		} else if (relationshipType.equals(Namespaces.DOCUMENT)) {
			mainDoc = (MainDocumentPart)part;
			log.debug("Set shortcut for mainDoc");
			return true;
		} else {
			log.warn("Unknown relType: " + relationshipType);
			return false;
		}
	}
	
	public MainDocumentPart getMainDocumentPart() {
		return mainDoc;
	}
	
    
    /**
     * Use an XSLT to alter the contents of this package.
     * The output of the transformation must be valid
     * pck:package/pck:part format, as emitted by Word 2007.
     * 
     * @param is
     * @param transformParameters
     * @throws Exception
     */    
    public void transform(Templates xslt,
			  Map<String, Object> transformParameters) throws Exception {

    	// Prepare in the input document
    	
		FlatOpcXmlCreator worker = new FlatOpcXmlCreator(this);
		worker.populate();
		
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		worker.marshal(baos);
		org.w3c.dom.Document doc = XmlUtils.getNewDocumentBuilder().parse(
				new ByteArrayInputStream(baos.toByteArray()));
		
    					
		// Use constructor which takes Unmarshaller, rather than JAXBContext,
		// so we can set JaxbValidationEventHandler
		JAXBContext jc = Context.jcXmlPackage;
		Unmarshaller u = jc.createUnmarshaller();
		u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
		jakarta.xml.bind.util.JAXBResult result = new jakarta.xml.bind.util.JAXBResult(u );
		
		// Perform the transformation		
		org.docx4j.XmlUtils.transform(doc, xslt, transformParameters, result);
		
		org.docx4j.xmlPackage.Package wmlPackageEl = (org.docx4j.xmlPackage.Package)XmlUtils.unwrap(result.getResult());
		
		org.docx4j.convert.in.FlatOpcXmlImporter xmlPackage = new org.docx4j.convert.in.FlatOpcXmlImporter( wmlPackageEl); 
		
		ContentTypeManager ctm = new ContentTypeManager();
		
		WordprocessingMLPackage tmpPkg = (WordprocessingMLPackage)xmlPackage.get(); 
		
		Part tmpDocPart = tmpPkg.getMainDocumentPart();
		Part tmpStylesPart = tmpPkg.getMainDocumentPart().getStyleDefinitionsPart();
		
		// This code assumes all the existing rels etc of 
		// the existing main document part are still relevant.
//		if (wmlDocument==null) {
//			log.warn("Couldn't get main document part from package transform result!");			
//		} else {
//			this.getMainDocumentPart().setJaxbElement(wmlDocument);
//		}	
		this.getMainDocumentPart().setJaxbElement(
				((JaxbXmlPart<Document>) tmpDocPart).getJaxbElement() );
//				
//		if (wmlStyles==null) {
//			log.warn("Couldn't get style definitions part from package transform result!");			
//		} else {
//			this.getMainDocumentPart().getStyleDefinitionsPart().setJaxbElement(wmlStyles);
//		}
		this.getMainDocumentPart().getStyleDefinitionsPart(true).setJaxbElement(
				((JaxbXmlPart<Styles>) tmpStylesPart).getJaxbElement() );
    	
    }
    
    @Deprecated
	// since its questionable whether this
	// is important enough to live in WordprocessingMLPackage,
	// and in any case probably should be replaced with a TraversalUtil
	// approach (which wouldn't involve marshal/unmarshall, and 
	// so should be more efficient).    
    public void filter( FilterSettings filterSettings ) throws Exception {

    	if (filterTemplate==null) { // first use
			Source xsltSource = new StreamSource(
				org.docx4j.utils.ResourceUtils.getResource(
						"org/docx4j/openpackaging/packages/filter.xslt"));
			filterTemplate = XmlUtils.getTransformerTemplate(xsltSource);
    	}
    	transform(filterTemplate, filterSettings.getSettings() );
    	
    }

    static Templates filterTemplate;
    
/* There should be a mapper per document,
 * but PhysicalFonts should be system wide.
 * 
 * The only way PhysicalFonts will change
 * is if fonts are added/removed while
 * docx4j is executing (which can happen eg if an
 * obfuscated font part is read)
 */

    public void setFontMapper(Mapper fm) throws Docx4JException {
    	setFontMapper( fm,  true);
    }
    
    /**
     * @param fm
     * @param populate
     * @throws JAXBException 
     * @throws Exception
     * 
     * @since 3.0.1
     */
    public void setFontMapper(Mapper fm, boolean populate) throws Docx4JException {
    	log.debug("setFontMapper invoked");
    	
    	/* The two font mappers included in docx4j (IdentityPlusMapper
    	 * and BestMatchingMapper), both populate physical fonts statically
    	 * when they are constructed.
    	 * 
    	 * So by now, we know what physical fonts exist on the 
    	 * system.
    	 * 
    	 * A mapper is per document.
    	 * 
    	 * This method:
    	 * - adds fonts embedded in the docx to the mapper
    	 * - optionally, populates the mapper for fonts actually used in the docx,  
    	 * 
    	 * Since an embedded font is document specific, it must NOT be added to
    	 * PhysicalFonts! It is ok to have a PhysicalFont object representing it,
    	 * but that should be stored in the document specific mapper object.   
    	 */
    	
    	if (fm == null) {
    		throw new Docx4JException("Font Substituter cannot be null.");
    	}
		fontMapper = fm;
		
		if (!populate) {
			return;
		}
		
		/* 1.  The names the document uses: every slot of every w:rFonts it could ask
		 * for (runs, paragraph marks, the styles in use, headers, footers, notes,
		 * comments, numbering, w:sym, the defaults), theme references resolved.  A walk
		 * for names since 17.2.0 (CR-016 phase 4): until then this ran RunFontSelector
		 * in a discovery mode over every run, deciding by glyph checks it could not yet
		 * answer, since the mapper is populated from this list.  The fonts the
		 * conversion actually reaches are declared to FOP late, whatever this list
		 * says (FopConfigUtil.declareFallbackFonts). */
		Set<String> fontsInUse = this.getMainDocumentPart().fontsInUse();
		
//		if ( fm.getClass().getName().equals("org.docx4j.fonts.BestMatchingMapper") ) {
			
			// 2.  For each font, find the closest match on the system (use OO's VCL.xcu to do this)
			//     - do this in a general way, since docx4all needs this as well to display fonts		
			FontTablePart fontTablePart= this.getMainDocumentPart().getFontTablePart();				
			if (fontTablePart==null) {
				log.warn("FontTable missing; creating default part.");
				fontTablePart= new org.docx4j.openpackaging.parts.WordprocessingML.FontTablePart();
				fontTablePart.setPackage(this);
				try {
					fontTablePart.unmarshalDefaultFonts();
				} catch (JAXBException e) {
					throw new Docx4JException(e.getMessage(),e);
				}
			}
			
			fontTablePart.processEmbeddings(fontMapper);
			
			org.docx4j.wml.Fonts fonts = (org.docx4j.wml.Fonts)fontTablePart.getJaxbElement();
//		}
		
		try {
			fontMapper.populateFontMappings(fontsInUse, fonts);
		} catch (Exception e) {
			throw new Docx4JException(e.getMessage(),e);
		}
		
		if (Docx4jProperties.getProperty("docx4j.fonts.automap.enabled", true)) {
			// Auto-add mappings for Calibri, Cambria etc if those fonts aren't available
			// but the substitutes are
			fontMapper.addMetricallyCompatibleSubstitutes();

			/* Then a family of Office's cloud fonts, which Word fetches and draws (Roboto, Open Sans ..), and
			 * the first family of a list written as the name ("Roboto, sans-serif"): a stand-in of the face's
			 * own class, before such a name is taken for a font Word cannot find.  Under the Mac target before
			 * the document's w:altName, which Word for Mac does not reach for where it can fetch the font
			 * (bench 5203829c7a); under the Windows target after it, as Word for Windows' PDFs have it (real
			 * 5478).  The property alone says which here: FOSettings.setTarget is not known when a package's
			 * fonts are mapped.  @since 17.3.9 */
			boolean cloudBeforeAltName = "mac".equalsIgnoreCase(String.valueOf(
					Docx4jProperties.getProperty("docx4j.convert.out.fo.target", "windows")).trim());
			if (cloudBeforeAltName) fontMapper.addCloudFamilySubstitutes(fontsInUse);

			/* Then the document's own answer for a font this machine does not have:
			 * w:altName in the font table (ECMA-376 17.8.3.1), which is what Word uses.
			 * Before the class-based pass below, which is only a guess from the name.
			 * @since 17.1.0 */
			if (Docx4jProperties.getProperty("docx4j.fonts.altName.enabled", true)) {
				fontMapper.addAltNameSubstitutes(fontsInUse, fonts);
			}

			/* Then Word's own substitute for a few names it knows (Stencil Std: Impact; Kaiti TC:
			 * Microsoft JhengHei), measured on Word for Mac.  @since 17.3.9 */
			fontMapper.addWordNameSubstitutes(fontsInUse);
			if (!cloudBeforeAltName) fontMapper.addCloudFamilySubstitutes(fontsInUse);

			/* Then whatever is still unmapped, to a font of its own class, so that it
			 * doesn't fall back to the document default (a serif standing in for a sans,
			 * as often as not).  @since 17.0.5 */
			if (fontMapper.wantsClassBasedSubstitutes()) {
				fontMapper.addClassBasedSubstitutes(fontsInUse);
			}

			/* Then the mapper's own guesses (BestMatchingMapper's panose match and
			 * FontSubstitutions.xml) for what the measured passes left.  @since 17.2.0 */
			fontMapper.addMapperSubstitutes(fontsInUse, fonts);

			/* Then a family none of docx4j's tables know, which is what Word itself could
			 * not find: Cambria or Calibri by its fontTable family, as Word does (CR-016
			 * probe fonts-unresolvable).  @since 17.2.0 */
			fontMapper.addWordDefaultSubstitutes(fontsInUse, fonts);

			/* Last, since it re-maps: a document font with no bold face of its own (Calibri
			 * Light) keeps its mapped file's advances when bold, as Word does.  @since 17.2.0 */
			fontMapper.addNoBoldFaceAliases(fontsInUse);

			/* And a document font Word has no italic face for (Aptos Light) is sheared for
			 * italic, as Word does; after the no-bold aliases, which it wraps.  @since 17.3.1 */
			fontMapper.addNoItalicFaceAliases(fontsInUse);
		}
    }

    /**
     * Defaults to IdentityPlusMapper
     * @return
     */
    public Mapper getFontMapper() {
    	if (fontMapper==null) {
    		fontMapper = new IdentityPlusMapper();
    		// This invokes populateFontMappings
    		try {
				setFontMapper(fontMapper);
			} catch (Exception e) {
				log.error(e.getMessage(),e);
			}
    	}
		return fontMapper;
	}

	private Mapper fontMapper;
	
	

	/**
	 * Creates a WordprocessingMLPackage, using default page size and orientation.
	 * From 2.7.1, these are read from docx4j.properties, or if not found, default
	 * to A4 portrait.
	 * 
	 * The WordprocessingMLPackage contains a MainDocumentPart (with content), 
	 * Styles part, DocPropsCorePart part, and DocPropsExtendedPart.
	 */
	public static WordprocessingMLPackage createPackage() throws InvalidFormatException {
		
		String papersize= Docx4jProperties.getProperties().getProperty("docx4j.PageSize", "A4");
		log.info("Using paper size: " + papersize);
		
		String landscapeString = Docx4jProperties.getProperties().getProperty("docx4j.PageOrientationLandscape", "false");
		boolean landscape= Boolean.parseBoolean(landscapeString);
		log.info("Landscape orientation: " + landscape);
		
		return createPackage(
				PageSizePaper.valueOf(papersize), landscape); 
	}
	
	/**
	 * Creates a WordprocessingMLPackage, containing a MainDocumentPart (with content), 
	 * Styles part, DocPropsCorePart part, and DocPropsExtendedPart.
	 * 
	 * The content contains sectPr specifying paper size and orientation.
	 * 
	 * @param sz
	 * @param landscape
	 * @return
	 * @throws InvalidFormatException
	 */
	public static WordprocessingMLPackage createPackage(PageSizePaper sz, boolean landscape ) throws InvalidFormatException {
		
				
		// Create a package
		WordprocessingMLPackage wmlPack = new WordprocessingMLPackage();

		// Create main document part
		MainDocumentPart wordDocumentPart = new MainDocumentPart();		
		
		// Create main document part content
		org.docx4j.wml.ObjectFactory factory = Context.getWmlObjectFactory();
		org.docx4j.wml.Body  body = factory.createBody();		
		org.docx4j.wml.Document wmlDocumentEl = factory.createDocument();
		
		wmlDocumentEl.setBody(body);
		
		// Create a basic sectPr using our Page model
		PageDimensions page = new PageDimensions();
		page.setPgSize(sz, landscape);
		
		SectPr sectPr = factory.createSectPr();
		body.setSectPr(sectPr);
		sectPr.setPgSz(  page.getPgSz() );
		sectPr.setPgMar( page.getPgMar() );
				
		// Put the content in the part
		wordDocumentPart.setJaxbElement(wmlDocumentEl);
						
		// Add the main document part to the package relationships
		// (creating it if necessary)
		wmlPack.addTargetPart(wordDocumentPart);
				
		// Create a styles part
		Part stylesPart = new org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart();
		stylesPart.setPackage(wmlPack);
		try {
			((org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart) stylesPart)
					.unmarshalDefaultStyles();
			
			// Add the styles part to the main document part relationships
			// (creating it if necessary)
			wordDocumentPart.addTargetPart(stylesPart); // NB - add it to main doc part, not package!			
			
		} catch (Exception e) {
			// TODO: handle exception
			log.error(e.getMessage(), e);
		}
		
		// Metadata: docx4j 2.7.1 can populate some of this from docx4j.properties
		// See SaveToZipFile
		DocPropsCorePart core = new DocPropsCorePart();
		org.docx4j.docProps.core.ObjectFactory coreFactory = new org.docx4j.docProps.core.ObjectFactory();
		core.setJaxbElement(coreFactory.createCoreProperties() );
		wmlPack.addTargetPart(core);
			
		
		DocPropsExtendedPart app = new DocPropsExtendedPart();
		org.docx4j.docProps.extended.ObjectFactory extFactory = new org.docx4j.docProps.extended.ObjectFactory();
		app.setJaxbElement(extFactory.createProperties() );
		wmlPack.addTargetPart(app);	
		
    	// DocumentSettingsPart (/word/settings.xml)
        // Set overrideTableStyleFontSizeAndJustification to true,
        // like Word 2010/2013/2016.  Since v3.3.0
    	DocumentSettingsPart dsp = new DocumentSettingsPart();
    	wmlPack.getMainDocumentPart().addTargetPart(dsp);
    	dsp.setJaxbElement(new CTSettings());
    	// The compat settings Word 365 writes for a new document, compatibilityMode 15
    	// first: without a mode Word opens the package in compatibility mode (as a Word
    	// 2007 document), which is what a docx4j-created package did until 17.2.0.  The
    	// mode is the layout rules; the theme part below is the fonts; any theme year is
    	// consistent with mode 15 (Word 2013-2022 wrote mode 15 with the 2013 theme).
    	dsp.setCompatSettingsAsWord365();

		// Theme part (/word/theme/theme1.xml), as Word puts one in every document it
		// creates.  Since 17.2.0: without it, this package's docDefaults - which reference
		// the theme fonts (w:rFonts w:asciiTheme="minorHAnsi" ...) - had nothing to resolve
		// against, and every consumer had to guess the Office theme's faces for itself.
		addDefaultThemePart(wmlPack, wordDocumentPart);

		// Return the new package
		return wmlPack;

	}

	/**
	 * Add the Office theme {@code docx4j.fonts.defaultTheme} names to this main document
	 * part: Aptos Display / Aptos by default, which is Word 365's, or Office 2013's
	 * Calibri Light / Calibri or Office 2007's Cambria / Calibri.
	 *
	 * <p>The three theme parts are bundled with docx4j.  The 2023 one is Word 365's own,
	 * taken from its save of a package that had none; the 2013 one is the stock Office
	 * 2013 to 2022 theme; the 2007 one is that with the major Latin face changed to
	 * Cambria, which is the only difference between the two schemes' Latin slots.</p>
	 *
	 * <p>A failure here is logged and not thrown: a package without a theme part is still
	 * a valid package, and {@code RunFontSelector} answers its theme references from the
	 * same property.</p>
	 *
	 * @since 17.2.0
	 */
	private static void addDefaultThemePart(WordprocessingMLPackage wmlPack,
			MainDocumentPart wordDocumentPart) {

		Docx4jProperties.DefaultTheme theme = Docx4jProperties.getDefaultTheme();
		try {
			ThemePart themePart = new ThemePart();
			// as the styles part above: the package first, so unmarshalling has one
			themePart.setPackage(wmlPack);
			try (java.io.InputStream is = ResourceUtils.getResourceViaProperty(
					"docx4j.openpackaging.parts.ThemePart.DefaultTheme", theme.resource())) {
				themePart.unmarshal(is);
			}
			wordDocumentPart.addTargetPart(themePart);
		} catch (Exception e) {
			log.warn("Couldn't add the " + theme.value() + " theme part: " + e.getMessage(), e);
		}
	}
	
	/**
	 * Attach a template to this document.
	 * This is just an easy way to access the same method in DocumentSettingsPart 
	 * (which lives under the MainDocumentPart)
	 * 
	 * @param templatePath
	 * @since 6.1.0
	 */
	public void attachTemplate(String templatePath) {
		
		this.getMainDocumentPart().attachTemplate(templatePath);
	}
	
	
	public static class FilterSettings {
		
		Boolean removeProofErrors = Boolean.FALSE;		
		public void setRemoveProofErrors(boolean val) {
			removeProofErrors = new Boolean(val);
		}

		Boolean removeContentControls = Boolean.FALSE;		
		public void setRemoveContentControls(boolean val) {
			removeContentControls = new Boolean(val);
		}
		
		Boolean removeRsids = Boolean.FALSE;		
		public void setRemoveRsids(boolean val) {
			removeRsids = new Boolean(val);
		}
		
		Boolean tidyForDocx4all = Boolean.FALSE;		
		public void setTidyForDocx4all(boolean val) {
			tidyForDocx4all = new Boolean(val);
		}
		
		Boolean removeBookmarks = Boolean.FALSE;		
		public void setRemoveBookmarks(boolean val) {
			removeBookmarks = new Boolean(val);
		}

		
		public Map<String, Object> getSettings() {
			Map<String, Object> settings = new java.util.HashMap<String, Object>();
			
			settings.put("removeProofErrors", removeProofErrors);
			settings.put("removeContentControls", removeContentControls);
			settings.put("removeRsids", removeRsids);
			settings.put("removeBookmarks", removeBookmarks);
			settings.put("tidyForDocx4all", tidyForDocx4all);
			
			return settings;
		}
		
		
	}
	
	/**
	 * Reinit fields so this pkg object can be re-used.
	 * @since 3.3.7
	 */
	public void reset() {
		super.reset();

		mainDoc = null;
		glossaryDoc = null;

		documentProtectionSettings = new ProtectDocument(this);
		documentModel = null;
		headerFooterPolicy = null;
		fontMapper=null;
		log.info("reset complete");

	}
}