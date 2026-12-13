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

import java.io.File;

import org.docx4j.convert.out.fopconf.Fop;
import org.docx4j.fonts.fop.util.FopConfigUtil;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** This class contains the configuration for the conversion process.<br>
 *  The conversion is done in two steps: 
 *  <ol>
 *  <li>Generate a fo document</li>
 *  <li>Render it into the desired format</li>
 *  </ol>
 *  
 * It should generally be configured on a per WordprocessingMLPackage basis.
 */
public class FOSettings extends AbstractConversionSettings {
	
	protected static Logger log = LoggerFactory.getLogger(FOSettings.class);
	
	/** There is no MIME that explicitly defines fo, only application/xml. If you want
	 *  as the result of the conversion process the fo document then you should 
	 *  use the MIME defined here.   
	 */
	public static final String INTERNAL_FO_MIME = "application/xml-fo";
	public static final String MIME_PDF = "application/pdf";
	
	public static final String APACHEFOP_CONFIGURATION = "apacheFopConfiguration";
	public static final String APACHEFOP_MIME = "apacheFopMime";
	public static final String CUSTOM_FO_RENDERER = "customFoRenderer";
	private static final String FO_DUMP_FILE = "foDumpFile";
	private static final String IMAGE_RESOLUTION = "imageResolution";
	private static final String IMAGE_CROP = "imageCrop";

	/**
	 * The resolution pictures are drawn at in this conversion's PDF, overriding
	 * {@code docx4j.convert.out.fo.images.resolution} (CR-029): {@code "word"} (as Word's PDF
	 * export: above 300 pixels per inch at the size shown, resampled to 200, and JPEGs
	 * re-encoded at quality 75 where that saves a tenth), {@code "document"}
	 * (as Word's Compress Pictures with the document's settings), {@code "high-fidelity"}
	 * (the original bitmaps), or a number of pixels per inch. Null: the property decides.
	 *
	 * @since 17.3.0
	 */
	public void setImageResolution(String resolution) {
		settings.put(IMAGE_RESOLUTION, resolution);
	}

	/** @see #setImageResolution  @since 17.3.0 */
	public String getImageResolution() {
		return (String)settings.get(IMAGE_RESOLUTION);
	}

	/**
	 * Whether this conversion applies pictures' crops (a:srcRect), overriding
	 * {@code docx4j.convert.out.fo.images.crop} (CR-029). Null: the property decides.
	 *
	 * @since 17.3.0
	 */
	public void setImageCrop(Boolean crop) {
		settings.put(IMAGE_CROP, crop);
	}

	/** @see #setImageCrop  @since 17.3.0 */
	public Boolean getImageCrop() {
		return (Boolean)settings.get(IMAGE_CROP);
	}

	private static final String COMMENTS = "comments";
	private static final String REVISION_COLOUR = "revisionColour";
	private static final String CHANGE_BARS = "changeBars";

	/**
	 * The colour this conversion's PDF draws tracked changes in (the markup view), overriding
	 * {@code docx4j.convert.out.fo.revisions.colour} (CR-100 phase 7): {@code "fixed"}, the default, as every release
	 * has drawn them (insertions blue and underlined, deletions red and struck through, moves unmarked), or
	 * {@code "byAuthor"}, as Word prints them: each author's insertions and deletions in that author's ink, from
	 * Word's palette in the order a newly launched Word meets the authors (shared with the comment balloons, so a
	 * balloon and its author's marks agree), and moved text struck through or underlined twice. Null: the property
	 * decides.
	 *
	 * @since 17.3.9
	 */
	public void setRevisionColour(String revisionColour) {
		settings.put(REVISION_COLOUR, revisionColour);
	}

	/** @see #setRevisionColour  @since 17.3.9 */
	public String getRevisionColour() {
		return (String)settings.get(REVISION_COLOUR);
	}

	/**
	 * Whether this conversion's PDF draws Word's change bar beside each line a tracked change touches (the markup
	 * view), overriding {@code docx4j.convert.out.fo.revisions.changeBars} (CR-100 phase 7), which is {@code true}
	 * unless set. The bars need the docx4j FO renderer (they are placed from where it reports the changes' lines);
	 * on Apache FOP the conversion draws none. Null: the property decides.
	 *
	 * @since 17.3.9
	 */
	public void setChangeBars(Boolean changeBars) {
		settings.put(CHANGE_BARS, changeBars);
	}

	/** @see #setChangeBars  @since 17.3.9 */
	public Boolean getChangeBars() {
		return (Boolean)settings.get(CHANGE_BARS);
	}
	private static final String TARGET = "target";

	/**
	 * Whether this conversion's PDF draws comments as Word prints them with markup, overriding
	 * {@code docx4j.convert.out.fo.comments} (CR-100): {@code "none"}, as before, or {@code "balloons"}: the page's
	 * content scaled and a markup pane beside it, holding each referenced comment's balloon. Balloons are drawn in
	 * the markup view only ({@link #setView}), and need the docx4j FO renderer; on Apache FOP the conversion draws none
	 * and says so in its {@link #getReport() report}. Null: the property decides.
	 *
	 * @since 17.3.9
	 */
	public void setComments(String comments) {
		settings.put(COMMENTS, comments);
	}

	/** @see #setComments  @since 17.3.9 */
	public String getComments() {
		return (String)settings.get(COMMENTS);
	}

	/**
	 * Which Word the PDF follows where Word for Windows and Word for Mac print differently, overriding
	 * {@code docx4j.convert.out.fo.target}: {@code "windows"} (the default) or {@code "mac"}. Under {@code mac}, comment
	 * balloons follow Word for Mac's rules (its page scale, the pane's width, the label's face and reply labels; CR-100
	 * D7), and on the docx4j FO renderer every page is painted on Word for Mac's 1/300in grid (text sizes, baselines,
	 * rule and fill edges; fork fop/CR-085). Null: the property decides.
	 *
	 * @since 17.3.9
	 */
	public void setTarget(String target) {
		settings.put(TARGET, target);
	}

	/** @see #setTarget  @since 17.3.9 */
	public String getTarget() {
		return (String)settings.get(TARGET);
	}

	private Fop fopConfig;
	/**
	 * Generally there is no need to invoke this;
	 * the fop config will be generated based on
	 * the fonts used in your WordprocessingMLPackage
	 * and the specified FontMapper.  
	 * But in an advanced unsupported usage, you can
	 * specify your own Fop config.  If its a String
	 * or InputStream, you'll need to unmarshall it. 
	 * @param fopConfig
	 */
	public void setFopConfig(Fop fopConfig) {
		this.fopConfig = fopConfig;
	}

	/**
	 * The configuration FOP is to be given.
	 *
	 * <p>Since 17.0.5 this also declares any font RunFontSelector had to fall back to
	 * while generating the FO, since the configuration itself is built from the fonts
	 * the document names, before there is any FO.  The renderer asks for it after the FO
	 * has been generated, so by then the set is complete.</p>
	 */
	public Fop getFopConfig() {
		if (fopConfig!=null && getOpcPackage() instanceof WordprocessingMLPackage) {
			FopConfigUtil.declareFallbackFonts(fopConfig,
					((WordprocessingMLPackage)getOpcPackage()).getFontMapper());
		}
		return fopConfig;
	}
	
	public FOSettings() {
		super();
		addFeatures(ConversionFeatures.DEFAULT_PDF_FEATURES);
	}

	public FOSettings(OpcPackage opcPackage) throws Docx4JException {
		super();
		addFeatures(ConversionFeatures.DEFAULT_PDF_FEATURES);
		this.setOpcPackage(opcPackage);		
	}
	
	/**
	 * Side effect (where there is no fopConfig) for WordprocessingMLPackage is to 
	 * invoke FopConfigUtil.createConfigurationObject
	 */
	@Override
	public void setOpcPackage(OpcPackage opcPackage) throws Docx4JException {
		settings.put(OPC_PACKAGE, opcPackage);

		if (fopConfig==null
				&& opcPackage instanceof WordprocessingMLPackage) {
			WordprocessingMLPackage wmlPackage = (WordprocessingMLPackage)opcPackage;
			fopConfig = FopConfigUtil.createConfigurationObject(
					wmlPackage.getFontMapper(),
					wmlPackage.getMainDocumentPart().fontsInUse());
		}
	}

	/**
	 * The deprecated form of setOpcPackage, with the same side effect: without the
	 * fop configuration these settings build here, PDF output fails in
	 * ConfiguredPDFDocumentHandler with a NullPointerException.  Prefer
	 * setOpcPackage, whose Docx4JException this cannot declare.
	 *
	 * @since 17.0.5 builds the fop configuration (before, only setOpcPackage did)
	 */
	@Override
	@Deprecated
	public void setWmlPackage(OpcPackage opcPackage) {
		try {
			setOpcPackage(opcPackage);
		} catch (Docx4JException e) {
			throw new org.docx4j.openpackaging.exceptions.Docx4JRuntimeException(
					"Couldn't create the fop configuration: " + e.getMessage(), e);
		}
	}

	public String getApacheFopMime() {
		return (String)settings.get(APACHEFOP_MIME);
	}

	/**
	 * The output format of the ApacheFORenderer. If no value is passed, then it will 
	 * be a PDF document. If INTERNAL_FO_MIME is used then the fo document will be 
	 * outputted to the OutputStream. 
	 */
	public void setApacheFopMime(String apacheFopMime) {
		settings.put(APACHEFOP_MIME, apacheFopMime);
	}

	public FORenderer getCustomFoRenderer() {
		return (FORenderer)settings.get(CUSTOM_FO_RENDERER);
	}

	/**
	 * If the rendering should be done with a different fo renderer, then you need to 
	 * pass here your custom implementation of the FORenderer interface. 
	 */
	public void setCustomFoRenderer(FORenderer customFoRenderer) {
		settings.put(CUSTOM_FO_RENDERER, customFoRenderer);
	}
	
	public File getFoDumpFile() {
		return (File)settings.get(FO_DUMP_FILE);
	}
	
	/**
	 * For testing and debugging you can pass here a File object. The intermediate fo document 
	 * will be outputted here. The outputted fo may contain placeholder for the 2 pass conversion. 
	 */
	public void setFoDumpFile(File foFile) {
		settings.put(FO_DUMP_FILE, foFile);
	}
	
	private boolean layoutMasterSetCalculationInProgress = false;

	public boolean lsLayoutMasterSetCalculationInProgress() {
		return layoutMasterSetCalculationInProgress;
	}

	/**
	 * The flag layoutMasterSetCalculationInProgress is used by LayoutMasterSetBuilder, to record
	 * whether for this conversion run, the correct extents have been calculated yet.
	 * User code should not alter this flag.
	 */
	public void setLayoutMasterSetCalculationInProgress(boolean layoutMasterSetCalculationInProgress) {
		this.layoutMasterSetCalculationInProgress = layoutMasterSetCalculationInProgress;
	}	
}	
