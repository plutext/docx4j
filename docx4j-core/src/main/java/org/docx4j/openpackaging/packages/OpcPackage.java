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

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import org.docx4j.Docx4jProperties;
import org.docx4j.jaxb.McLoadMode;
import org.docx4j.openpackaging.io3.LoadOptions;
import org.docx4j.openpackaging.io3.RepairMode;
import org.docx4j.Docx4J;
import org.docx4j.TextUtils;
import org.docx4j.convert.in.FlatOpcXmlImporter;
import org.docx4j.convert.out.flatOpcXml.FlatOpcXmlCreator;
import org.docx4j.docProps.core.CoreProperties;
import org.docx4j.docProps.core.dc.elements.SimpleLiteral;
import org.docx4j.docProps.custom.Properties;
import org.docx4j.events.EventFinished;
import org.docx4j.events.PackageIdentifier;
import org.docx4j.events.PackageIdentifierTransient;
import org.docx4j.events.StartEvent;
import org.docx4j.events.WellKnownProcessSteps;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.Base;
import org.docx4j.openpackaging.PackageRelsUtil;
import org.docx4j.openpackaging.contenttype.ContentTypeManager;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.exceptions.InvalidFormatException;
import org.docx4j.openpackaging.io3.Load3;
import org.docx4j.openpackaging.io3.Save;
import org.docx4j.openpackaging.io3.stores.PartStore;
import org.docx4j.openpackaging.io3.stores.ZipPartStore;
import org.docx4j.openpackaging.parts.CustomXmlPart;
import org.docx4j.openpackaging.parts.DocPropsCorePart;
import org.docx4j.openpackaging.parts.DocPropsCustomPart;
import org.docx4j.openpackaging.parts.DocPropsExtendedPart;
import org.docx4j.openpackaging.parts.ExternalTarget;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.Parts;
import org.docx4j.openpackaging.parts.WordprocessingML.DrawingPropsIdTracker;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.org.apache.poi.poifs.crypt.Decryptor;
import org.docx4j.org.apache.poi.poifs.crypt.EncryptionInfo;
import org.docx4j.org.apache.poi.poifs.crypt.EncryptionMode;
import org.docx4j.org.apache.poi.poifs.crypt.Encryptor;
import org.docx4j.org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.xml.bind.JAXBElement;


/**
 * Represent a Package as defined in the Open Packaging Specification.
 * 
 * @author Jason Harrop
 */
public abstract class OpcPackage extends Base implements PackageIdentifier {

	private static Logger log = LoggerFactory.getLogger(OpcPackage.class);
	
	protected boolean strict = false;
	
	public void setWasStrict(boolean strict) {
		this.strict = strict;
	}

	/**
	 * @return
	 * @since 11.5.9
	 */
	public boolean isWasStrict() {
		return strict;
	}

	private Boolean normaliseOnSave;

	/**
	 * Whether a save writes this package's colours plainly, in the schema's form holding Word's reading, and leaves
	 * out the run properties Word repairs away (CR-061; org.docx4j.wml.NormaliseOnSave): true or false for this
	 * package; null, the default, follows docx4j.properties' {@code docx4j.save.normalise}, which is true unless set
	 * false. Off, colours are written as they were read.
	 *
	 * @since 17.3.5
	 */
	public void setNormaliseOnSave(Boolean normalise) {
		this.normaliseOnSave = normalise;
	}

	/** This package's own setting; null where it follows docx4j.properties ({@link #setNormaliseOnSave}).  @since 17.3.5 */
	public Boolean getNormaliseOnSave() {
		return normaliseOnSave;
	}

	private McLoadMode mcLoadMode;

	/** What the load read around (CR-075 D2). */
	private final List<LoadFinding> loadFindings = new ArrayList<LoadFinding>();

	/**
	 * What loading this package read around, in the order found (CR-075 D2): a duplicated entry read under
	 * {@link RepairMode#WORD}, a relationships part that could not be read. Empty for an ordinary package,
	 * and one created rather than loaded. Unmodifiable.
	 *
	 * @since 17.3.6 (CR-075 phase 1)
	 */
	public List<LoadFinding> getLoadFindings() {
		return Collections.unmodifiableList(loadFindings);
	}

	/** The repair mode this package was loaded in, or null for one created rather than loaded. */
	private RepairMode repairMode;

	/** The stores that couldn't be read, their part names by upper-case item id (CR-075 D7). */
	private final java.util.Map<String, String> unreadableStores = new HashMap<String, String>();

	/** The repair mode this package was loaded in, which a save reads; null follows {@value RepairMode#PROPERTY}. @since 17.3.6 */
	public RepairMode getRepairMode() {
		return repairMode;
	}

	/** See {@link #getRepairMode()}. @since 17.3.6 */
	public void setRepairMode(RepairMode mode) {
		this.repairMode = mode;
	}

	private boolean repairModeChosen;

	/**
	 * Whether the caller gave the repair mode when opening this file, by {@link org.docx4j.openpackaging.io3.LoadOptions} or
	 * {@code Load3.setRepairMode}. Only then does a save repair the document for that mode ({@link RepairMode}): not where the mode
	 * is the property's, nor where it was set afterwards by {@link #setRepairMode}.
	 *
	 * @since 17.3.10
	 */
	public boolean isRepairModeChosen() {
		return repairModeChosen;
	}

	/** For the load, and for a copy or a reload of this package. See {@link #isRepairModeChosen()}. @since 17.3.10 */
	public void setRepairModeChosen(boolean chosen) {
		this.repairModeChosen = chosen;
	}

	/**
	 * What every save of the document does before it writes anything: the save gate ({@link #refuseSaveThatLoses()}), then, where
	 * the caller chose a repair mode when opening the file, the repairs of content which that mode asks of a save.
	 *
	 * @since 17.3.10
	 */
	public void beforeSave() throws Docx4JException {
		refuseSaveThatLoses();
		if (repairModeChosen && repairMode != null && repairMode.followsWord() && this instanceof WordprocessingMLPackage) {
			org.docx4j.model.text.LinkedPlaceRepair.beforeSave((WordprocessingMLPackage) this);
		}
	}

	/** For the load: a custom XML store that couldn't be read, and is read as absent. @since 17.3.6 */
	public void addUnreadableStore(String itemId, String partName) {
		unreadableStores.put(itemId.toUpperCase(java.util.Locale.ROOT), partName);
	}

	/** The part names of the stores that couldn't be read, read as absent (CR-075 D7). @since 17.3.6 */
	public java.util.Collection<String> getUnreadableStores() {
		return Collections.unmodifiableCollection(unreadableStores.values());
	}

	/** The part name of the store with this item id, where it couldn't be read; else null (CR-075 D7). @since 17.3.6 */
	public String getUnreadableStore(String itemId) {
		return itemId == null ? null : unreadableStores.get(itemId.toUpperCase(java.util.Locale.ROOT));
	}

	/**
	 * The save gate (CR-075 D8, the repair policy's P2): refuses a save that would make a repair permanent with loss. A
	 * relationships part read only up to its break leaves the parts its lost relationships named out of this package, so a
	 * save would drop them. Under {@link RepairMode#WORD} the save writes the repaired form, as Word's does. Nothing says how
	 * many relationships followed the break, so this holds even where all those read were all there were. A caller who has
	 * put back what was lost says so with {@link #setRepairMode}.
	 *
	 * @since 17.3.6 (CR-075 phase 4)
	 */
	public void refuseSaveThatLoses() throws Docx4JException {
		RepairMode mode = repairMode != null ? repairMode : RepairMode.fromProperty();
		if (mode.followsWord()) return;
		for (LoadFinding f : loadFindings) {
			if (LoadFinding.PART_NOT_READ.equals(f.getKind()) && f.getSelector() != null && f.getSelector().endsWith(".rels")) {
				throw new Docx4JException("Refused: " + f.getSelector() + " could not be read, " + f.getDetail()
						+ " of its relationships were kept, and a save would drop what any others named. Load with RepairMode.WORD to write the repaired form ("
						+ RepairMode.PROPERTY + "=word).");
			}
		}
	}

	/** Adds to {@link #getLoadFindings()}, for the load. @since 17.3.6 */
	public void addLoadFinding(LoadFinding finding) {
		loadFindings.add(finding);
	}

	/** Replaces {@link #getLoadFindings()}, as a load into this package starts; null for none. @since 17.3.6 */
	public void setLoadFindings(List<LoadFinding> findings) {
		loadFindings.clear();
		if (findings != null) loadFindings.addAll(findings);
	}

	/** The property naming a JVM-wide zone, the fallback where a package names none (CR-058 D6; CR-067 D12). */
	public static final String DATE_TIME_ZONE_PROPERTY = "docx4j.model.datastorage.BindingHandler.dateTimeZone";
	/** The property turning on the bound-date conversion JVM-wide, the fallback where a package says nothing (default false). */
	public static final String BOUND_DATES_CONVERTED_PROPERTY = "docx4j.model.datastorage.BindingHandler.boundDatesConvertedAsWord";
	private java.time.ZoneId dateTimeZone;
	private Boolean boundDatesConvertedAsWord;
	private String sourceName;
	private Long sourceSize;

	/**
	 * The name of the file this package came from, as a FILENAME field shows it (the whole path where the caller
	 * gives one; {@code \p} shows it, else the last segment), or null where none is set. A request attribute like
	 * the zone: nothing of it is saved, a server reusing a loaded package sets it per request, and a field context
	 * built from the package takes it as its default (the text model under fields: update, the PDF and HTML
	 * writers), the context's own {@code fileName} overriding. CR-067 D26 (Jason, 2026-10-29).
	 *
	 * @since 17.3.5
	 */
	public String getSourceName() {
		return sourceName;
	}

	/** @see #getSourceName() */
	public void setSourceName(String sourceName) {
		this.sourceName = sourceName;
	}

	/**
	 * The size in bytes of the file this package came from, as a FILESIZE field shows it, or null where none is
	 * set. A request attribute, as {@link #getSourceName()}. CR-067 D26.
	 *
	 * @since 17.3.5
	 */
	public Long getSourceSize() {
		return sourceSize;
	}

	/** @see #getSourceSize() */
	public void setSourceSize(Long sourceSize) {
		this.sourceSize = sourceSize;
	}

	/**
	 * The client's time zone for this package, or null where none is set: the zone every instant this
	 * package holds is shown in (a date field's, a revision's {@code w:date} without {@code dateUtc}, a
	 * bound date where {@link #isBoundDatesConvertedAsWord()}), as Word shows them in the machine's. A
	 * request attribute, not a document one: nothing of it is saved, and a server reusing a loaded
	 * package across clients sets it per request. The portfolio's date rule (2026-10-28), CR-067 D12.
	 *
	 * @since 17.3.5
	 */
	public java.time.ZoneId getDateTimeZone() {
		return dateTimeZone;
	}

	/** @see #getDateTimeZone() */
	public void setDateTimeZone(java.time.ZoneId zone) {
		this.dateTimeZone = zone;
	}

	/**
	 * The zone an instant in this package is shown in: the package's ({@link #getDateTimeZone()}), else
	 * the JVM-wide {@value #DATE_TIME_ZONE_PROPERTY}, else the JVM's default (the machine's, as Word).
	 *
	 * @since 17.3.5
	 */
	public java.time.ZoneId effectiveDateTimeZone() {
		if (dateTimeZone != null) return dateTimeZone;
		java.time.ZoneId property = propertyDateTimeZone();
		return property != null ? property : java.time.ZoneId.systemDefault();
	}

	/** The zone {@value #DATE_TIME_ZONE_PROPERTY} names, or null. */
	public static java.time.ZoneId propertyDateTimeZone() {
		String id = Docx4jProperties.getProperty(DATE_TIME_ZONE_PROPERTY);
		if (id == null || id.trim().isEmpty()) return null;
		try {
			return java.time.ZoneId.of(id.trim());
		} catch (java.time.DateTimeException e) {
			log.warn(DATE_TIME_ZONE_PROPERTY + "=" + id + " is not a zone ID; ignored");
			return null;
		}
	}

	/**
	 * Whether a bound date control's stored value with an offset or {@code Z} is converted to
	 * {@link #effectiveDateTimeZone()} as Word converts it to the machine's (Word's date picker writes
	 * local midnight labelled {@code Z}, so west of UTC Word then shows the previous day: a Word wart,
	 * opted into by name): the package's setting, else {@value #BOUND_DATES_CONVERTED_PROPERTY}, else
	 * false, the nominal reading (CR-058 D6 as the portfolio's date rule amends it, 2026-10-28:
	 * setting a zone alone does not turn this on).
	 *
	 * @since 17.3.5
	 */
	public boolean isBoundDatesConvertedAsWord() {
		if (boundDatesConvertedAsWord != null) return boundDatesConvertedAsWord.booleanValue();
		return Docx4jProperties.getProperty(BOUND_DATES_CONVERTED_PROPERTY, false);
	}

	/** @see #isBoundDatesConvertedAsWord(); null falls back to the property */
	public void setBoundDatesConvertedAsWord(Boolean converted) {
		this.boundDatesConvertedAsWord = converted;
	}

	/**
	 * This package's own setting for what an unmarshal does with an mc:AlternateContent at
	 * block, row or cell level (CR-051 section 3.2), overriding the property
	 * {@value McLoadMode#PROPERTY}; null (the default) follows the property.  It is read when
	 * each part is unmarshalled, which is lazy (on the first {@code getContents()}), so a part
	 * touched before this is set has already been loaded under the setting then in force.  Give
	 * it at load instead ({@code WordprocessingMLPackage.load(file, mode)},
	 * {@code Load3.setMcLoadMode}) where it must be reliable.
	 *
	 * @since 17.3.4 (CR-051 phase 1)
	 */
	public void setMcLoadMode(McLoadMode mode) {
		this.mcLoadMode = mode;
	}

	/** This package's own mc:AlternateContent mode, or null where it follows the property; see {@link #setMcLoadMode}. @since 17.3.4 */
	public McLoadMode getMcLoadMode() {
		return mcLoadMode;
	}

	/**
	 * This HashMap is intended to prevent loops during the loading 
	 * of this package. TODO This doesn't really tell us anything that
	 * the contents of Parts couldn't also tell us (except that
	 * that doesn't contain the rels parts), so consider removing.
	 * At least replace it with a method, so this implementation
	 * detail is hidden!
	 */
	public HashMap<String, String> handled = new org.docx4j.openpackaging.io3.RelationshipWalk.NamesHandled(); // without regard to case
	
	/**
	 * Package parts collection.  This is a collection of _all_
	 * parts in the package (_except_ relationship parts), 
	 * not just those referred to by the package-level relationships.
	 * It doesn't include external resources.
	 */
	protected Parts parts = new Parts();

	/**
	 * Retrieve the Parts object.
	 */
	public Parts getParts() {

		// Having a separate Parts object doesn't really buy
		// us much, but live with it...
		
		return parts;		
	}
	
	private DrawingPropsIdTracker drawingPropsIdTracker = null;
	
	public DrawingPropsIdTracker getDrawingPropsIdTracker() {
		
		if (drawingPropsIdTracker==null) {
			drawingPropsIdTracker = new DrawingPropsIdTracker();
		}
		return drawingPropsIdTracker;
	}

	// Currently only external images are stored here
	protected HashMap<ExternalTarget, Part> externalResources 
		= new HashMap<ExternalTarget, Part>();
	public HashMap<ExternalTarget, Part> getExternalResources() {
		return externalResources;		
	}	
	
	protected HashMap<String, CustomXmlPart> customXmlDataStorageParts
		= new HashMap<String, CustomXmlPart>(); // NB key is lowercase
	/**
	 * keyed by item id (in lower case)
	 * @return
	 */
	public HashMap<String, CustomXmlPart> getCustomXmlDataStorageParts() {
		return customXmlDataStorageParts;
	}	
	
	protected ContentTypeManager contentTypeManager;

	public ContentTypeManager getContentTypeManager() {
		return contentTypeManager;
	}

	public void setContentTypeManager(ContentTypeManager contentTypeManager) {
		this.contentTypeManager = contentTypeManager;
	}
	
	private PartStore sourcePartStore;	
	
	/**
	 * @return the partStore
	 * @since 3.0.
	 */
	public PartStore getSourcePartStore() {
		return sourcePartStore;
	}

	/**
	 * @param partStore the partStore to set
	 * @since 3.0.
	 */
	public void setSourcePartStore(PartStore partStore) {
		this.sourcePartStore = partStore;
	}

	private PartStore targetPartStore;	
	
	/**
	 * @return the partStore
	 * @since 3.0.
	 */
	public PartStore getTargetPartStore() {
		return targetPartStore;
	}

	/**
	 * @param partStore the partStore to set
	 * @since 3.0.
	 */
	public void setTargetPartStore(PartStore partStore) {
		this.targetPartStore = partStore;
	}
	
	/**
	 * Constructor.  Also creates a new content type manager
	 * 
	 */
	public OpcPackage() {
		try {
			this.setPartName(new PartName("/", false));
			
			contentTypeManager = new ContentTypeManager();
		} catch (Exception e) {
			log.error(e.getMessage());
			// TODO: handle exception
		}
	}

	/**
	 * Constructor.
	 *  
	 * @param contentTypeManager
	 *            The content type manager to use 
	 */
	public OpcPackage(ContentTypeManager contentTypeManager) {
		try {
			this.setPartName(new PartName("/", false));
			
			this.contentTypeManager = contentTypeManager;
		} catch (Exception e) {
			log.error(e.getMessage());
			// TODO: handle exception
		}
	}
	
	@Override
	public OpcPackage getPackage() {
		return this;
	}
		
	
	protected DocPropsCorePart docPropsCorePart;

	protected DocPropsExtendedPart docPropsExtendedPart;
	
	protected DocPropsCustomPart docPropsCustomPart;
	
	
	boolean isNew = true;	
	/**
	 * Was this pkg created from scratch in docx4j, or loaded?
	 * @return
	 */
	public boolean isNew() {
		return isNew;
	}

	public void setNew(boolean isNew) {
		this.isNew = isNew;
	}

	/**
	 * Convenience method to create a WordprocessingMLPackage
	 * or PresentationMLPackage
	 * from an existing File (.docx/.docxm, .ppxtx or Flat OPC .xml).
     *
	 * @param docxFile
	 *            The docx file 
	 * @since 3.1.0
	 */	
	public static OpcPackage load(PackageIdentifier pkgIdentifier, final java.io.File docxFile) throws Docx4JException {
		return load(pkgIdentifier, docxFile, null);
	}
	
	/**
	 * Convenience method to create a WordprocessingMLPackage
	 * or PresentationMLPackage
	 * from an existing File (.docx/.docxm, .ppxtx or Flat OPC .xml).
     *
	 * @param docxFile
	 *            The docx file 
	 */	
	public static OpcPackage load(final java.io.File docxFile) throws Docx4JException {
		return load(docxFile, "");
	}

	/**
	 * As {@link #load(java.io.File)}, with each part's mc:AlternateContent at block, row or cell
	 * level loaded in this mode (CR-051 section 3.2; {@link McLoadMode}).  A null mode is the
	 * property's.
	 *
	 * @since 17.3.4 (CR-051 phase 1)
	 */
	public static OpcPackage load(final java.io.File docxFile, McLoadMode mode) throws Docx4JException {
		return load(docxFile, new LoadOptions().mcLoadMode(mode));
	}

	/**
	 * As {@link #load(java.io.File)}, under these options (CR-075 D1); null options are the properties'.
	 *
	 * @since 17.3.6 (CR-075 phase 1)
	 */
	public static OpcPackage load(final java.io.File docxFile, LoadOptions options) throws Docx4JException {
		PackageIdentifier name = new PackageIdentifierTransient(docxFile.getName());
		return load(name, docxFile, "", options);
	}

	/**
	 * As {@link #load(InputStream)}, with each part's mc:AlternateContent at block, row or cell
	 * level loaded in this mode (CR-051 section 3.2; {@link McLoadMode}).  A null mode is the
	 * property's.
	 *
	 * @since 17.3.4 (CR-051 phase 1)
	 */
	public static OpcPackage load(final InputStream inputStream, McLoadMode mode) throws Docx4JException {
		return load(inputStream, new LoadOptions().mcLoadMode(mode));
	}

	/**
	 * As {@link #load(InputStream)}, under these options (CR-075 D1); null options are the properties'.
	 *
	 * @since 17.3.6 (CR-075 phase 1)
	 */
	public static OpcPackage load(final InputStream inputStream, LoadOptions options) throws Docx4JException {
		return load(null, inputStream, "", options);
	}
	
	/**
	 * Convenience method to create a WordprocessingMLPackage
	 * or PresentationMLPackage
	 * from an existing File (.docx/.docxm, .ppxtx or Flat OPC .xml).
     *
	 * @param docxFile
	 *            The docx file
	 * @param password
	 *            The password, if the file is password protected (compound)
	 *            
	 * @Since 2.8.0           
	 */	
	public static OpcPackage load(final java.io.File docxFile, String password) throws Docx4JException {
		
		PackageIdentifier name = new PackageIdentifierTransient(docxFile.getName());

		return load(name, docxFile, password);
	}

	/**
	 * Convenience method to create a WordprocessingMLPackage
	 * or PresentationMLPackage
	 * from an existing File (.docx/.docxm, .ppxtx or Flat OPC .xml).
     *
	 * @param docxFile
	 *            The docx file
	 * @param password
	 *            The password, if the file is password protected (compound)
	 *            
	 * @Since 3.1.0         
	 */	
	public static OpcPackage load(PackageIdentifier pkgIdentifier, final java.io.File docxFile, String password) throws Docx4JException {
		return load(pkgIdentifier, docxFile, password, (LoadOptions) null);
	}

	/** The worker behind the File loads; the mode is set on the package before any part is unmarshalled (CR-051 section 3.2). */
	private static OpcPackage load(PackageIdentifier pkgIdentifier, final java.io.File docxFile, String password, LoadOptions options) throws Docx4JException {
		
		try (FileInputStream fileInputStream = new FileInputStream(docxFile)) {
			
			//try to detect the type of file using a bufferedinputstream
			final BufferedInputStream bis = new BufferedInputStream(fileInputStream);
			bis.mark(0);
			final byte[] firstTwobytes=new byte[2];
			int read=0;
			try {
				read = bis.read(firstTwobytes);
				bis.reset();
			} catch (final IOException e) {
				throw new Docx4JException("Error reading from the stream", e);
			}
			if (read!=2){
				throw new Docx4JException("Error reading from the stream (no bytes available)");
			}
			
			if (firstTwobytes[0]=='P' && firstTwobytes[1]=='K') { // 50 4B
				
				// Prefer uncompressing file to uncompressing InputStream
				return loadFile(docxFile, pkgIdentifier, options);
				
			} else if  (firstTwobytes[0]==(byte)0xD0 && firstTwobytes[1]==(byte)0xCF) {
				// password protected docx is a compound file, with signature D0 CF 11 E0 A1 B1 1A E1
				log.info("Detected compound file");
				return OpcPackage.load(pkgIdentifier, bis, Filetype.Compound, password, options);
			} else {
				//Assume..
				log.info("Assuming Flat OPC XML");
				return OpcPackage.load(pkgIdentifier, bis, Filetype.FlatOPC, null, options);
			}		
			
		} catch (final FileNotFoundException e) {
			throw new Docx4JException("Couldn't load file from " + docxFile.getAbsolutePath(), e);
		} catch (IOException e1) {
			//  automatic close() invocation 
			log.warn("Could not close fileInputStream of file {}: {}", docxFile.toString(), e1.getMessage());
		}
		return null;
	}
	
	/**
	 * Convenience method to create a WordprocessingMLPackage
	 * or PresentationMLPackage
	 * from an inputstream (.docx/.docxm, .ppxtx or Flat OPC .xml).
	 * It detects the convenient format inspecting two first bytes of stream (magic bytes). 
	 * For office 2007 'x' formats, these two bytes are 'PK' (same as zip file)  
     *
	 * @param inputStream
	 *            The docx file 
	 */	
	public static OpcPackage load(final InputStream inputStream) throws Docx4JException {
		return load(inputStream, "");
	}

	/**
	 * Convenience method to create a WordprocessingMLPackage
	 * or PresentationMLPackage
	 * from an inputstream (.docx/.docxm, .ppxtx or Flat OPC .xml).
	 * It detects the convenient format inspecting two first bytes of stream (magic bytes). 
	 * For office 2007 'x' formats, these two bytes are 'PK' (same as zip file)  
     *
	 * @param inputStream
	 *            The docx file 
	 *            
	 * @since 3.1.0            
	 */	
	public static OpcPackage load(PackageIdentifier pkgIdentifier, final InputStream inputStream) throws Docx4JException {
		return load(pkgIdentifier, inputStream, "");
	}
	
	/**
	 * Convenience method to create a WordprocessingMLPackage
	 * or PresentationMLPackage
	 * from an inputstream (.docx/.docxm, .ppxtx or Flat OPC .xml).
	 * It detects the convenient format inspecting two first bytes of stream (magic bytes). 
	 * For office 2007 'x' formats, these two bytes are 'PK' (same as zip file)  
     *
	 * @param inputStream
	 *            The docx file 
	 * @param password
	 *            The password, if the file is password protected (compound)
	 *            
	 * @Since 2.8.0           
	 */	
	public static OpcPackage load(final InputStream inputStream, String password) throws Docx4JException {

		return load(null, inputStream,  password);
	}
	
	/**
	 * Convenience method to create a WordprocessingMLPackage
	 * or PresentationMLPackage
	 * from an inputstream (.docx/.docxm, .ppxtx or Flat OPC .xml).
	 * It detects the convenient format inspecting two first bytes of stream (magic bytes). 
	 * For office 2007 'x' formats, these two bytes are 'PK' (same as zip file)  
     *
	 * @param inputStream
	 *            The docx file 
	 * @param password
	 *            The password, if the file is password protected (compound)
	 *            
	 * @Since 3.1.0     
	 */	
	private static OpcPackage load(PackageIdentifier pkgIdentifier, final InputStream inputStream, String password) throws Docx4JException {
		return load(pkgIdentifier, inputStream, password, (LoadOptions) null);
	}

	/** The worker behind the InputStream loads; the mode is set on the package before any part is unmarshalled (CR-051 section 3.2). */
	private static OpcPackage load(PackageIdentifier pkgIdentifier, final InputStream inputStream, String password, LoadOptions options) throws Docx4JException {
		
		//try to detect the type of file using a bufferedinputstream
		final BufferedInputStream bis = new BufferedInputStream(inputStream);
		bis.mark(0);
		final byte[] firstTwobytes=new byte[2];
		int read=0;
		try {
			read = bis.read(firstTwobytes);
			bis.reset();
		} catch (final IOException e) {
			throw new Docx4JException("Error reading from the stream", e);
		}
		if (read!=2){
			throw new Docx4JException("Error reading from the stream (no bytes available)");
		}
		if (firstTwobytes[0]=='P' && firstTwobytes[1]=='K') { // 50 4B
			return OpcPackage.load(pkgIdentifier, bis, Filetype.ZippedPackage, null, options);
		} else if  (firstTwobytes[0]==(byte)0xD0 && firstTwobytes[1]==(byte)0xCF) {
			// password protected docx is a compound file, with signature D0 CF 11 E0 A1 B1 1A E1
			log.info("Detected compound file");
			return OpcPackage.load(pkgIdentifier, bis, Filetype.Compound, password, options);
		} else {
			//Assume..
			log.info("Assuming Flat OPC XML");
			return OpcPackage.load(pkgIdentifier, bis, Filetype.FlatOPC, null, options);
		}
	}
	
	
	/**
	 * convenience method to load a word2007 document 
	 * from an existing inputstream (.docx/.docxm, .ppxtx or Flat OPC .xml).
	 * Included for backwards compatibility
	 * 
	 * @param is
	 * @param docxFormat
	 * @return
	 * @throws Docx4JException
	 */
	@Deprecated
	public static OpcPackage load(final InputStream is, final boolean docxFormat) throws Docx4JException {
		return load(is);  // check again, in case its a password protected compound file
	}

	/**
	 * convenience method to load a word2007 document 
	 * from an existing inputstream (.docx/.docxm, .ppxtx or Flat OPC .xml).
	 * 
	 * @param is
	 * @param docxFormat
	 * @return
	 * @throws Docx4JException
	 * 
	 * @Since 2.8.0           
	 */
	public static OpcPackage load(final InputStream is, Filetype type) throws Docx4JException {
		return load(is, type, null);
	}

	/**
	 * convenience method to load a word2007 document 
	 * from an existing inputstream (.docx/.docxm, .ppxtx or Flat OPC .xml).
	 * 
	 * @param is
	 * @param docxFormat
	 * @return
	 * @throws Docx4JException
	 * 
	 * @Since 2.8.0           
	 */
	public static OpcPackage load(final InputStream is, Filetype type, String password) throws Docx4JException {

		return load(null, is, type, password);
	}

	/**
	 * convenience method to load from a file, where you know the Filetype
	 * (if it is Filetype.ZippedPackage, ZipFile will be used instead of ZipArchiveInputStream)
	 * 
	 * @param is
	 * @param docxFormat
	 * @return
	 * @throws Docx4JException
	 * 
	 * @Since 6.0.0           
	 */
	public static OpcPackage load(final File file, Filetype type) throws Docx4JException {
		return load(file, type, null);
	}

	/**
	 * convenience method to load from a file, where you know the Filetype
	 * (if it is Filetype.ZippedPackage, ZipFile will be used instead of ZipArchiveInputStream)
	 * 
	 * @param is
	 * @param docxFormat
	 * @return
	 * @throws Docx4JException
	 * 
	 * @Since 6.0.0           
	 */
	public static OpcPackage load(final File file, Filetype type, String password) throws Docx4JException {
		PackageIdentifier pkgIdentifier = new PackageIdentifierTransient(file.getName());
		
		if (type.equals(Filetype.ZippedPackage)){

			return loadFile(file, pkgIdentifier);
			
		} else {
			try {

				final FileInputStream fileInputStream = new FileInputStream(file);
				try {
					return load(pkgIdentifier, fileInputStream, type, password);
				} finally {
					try {
						fileInputStream.close();
					} catch (final IOException e) {
						log.warn("Could not close fileInputStream of file {}: {}", file.toString(), e.getMessage());
					}
				}
			} catch (final FileNotFoundException e) {
				throw new Docx4JException("Couldn't load file from " + file.getAbsolutePath(), e);
			}
			
		}
	}

	/**
	 *  We can/should use Common Compress' ZipFile in preference to ZipArchiveInputStream
	 *  
	 * @param file
	 * @param pkgIdentifier
	 * @return
	 * @throws Docx4JException
	 */
	private static OpcPackage loadFile(final File file, PackageIdentifier pkgIdentifier) throws Docx4JException {
		return loadFile(file, pkgIdentifier, null);
	}

	/** The repair mode in force for a load. */
	private static RepairMode repairMode(LoadOptions options) {
		return options == null ? RepairMode.fromProperty() : options.effectiveRepairMode();
	}

	private static McLoadMode mcLoadMode(LoadOptions options) {
		return options == null ? null : options.getMcLoadMode();
	}

	private static OpcPackage loadFile(final File file, PackageIdentifier pkgIdentifier, LoadOptions options) throws Docx4JException {
		StartEvent startEvent = new StartEvent( pkgIdentifier,  WellKnownProcessSteps.PKG_LOAD );
		startEvent.publish();			
		
		final ZipPartStore partLoader = new ZipPartStore(file, repairMode(options));
		final Load3 loader = new Load3(partLoader);
		loader.setMcLoadMode(mcLoadMode(options));
		loader.setRepairMode(options == null ? null : options.getRepairMode()); // null follows the property
		OpcPackage opcPackage = loader.get();
		
		opcPackage.setNew(false);
		
		if (pkgIdentifier!=null) {
			opcPackage.setName(pkgIdentifier.name());
		}
		
		new EventFinished(startEvent).publish();						
		return opcPackage;
	}
	
	/**
	 * convenience method to load a word2007 document 
	 * from an existing inputstream (.docx/.docxm, .ppxtx or Flat OPC .xml).
	 * 
	 * @param is
	 * @param docxFormat
	 * @return
	 * @throws Docx4JException
	 * 
	 * @Since 3.3.0      
	 */
	private static OpcPackage load(PackageIdentifier pkgIdentifier, final InputStream is, Filetype type, String password) throws Docx4JException {
		return load(pkgIdentifier, is, type, password, (LoadOptions) null);
	}

	private static OpcPackage load(PackageIdentifier pkgIdentifier, final InputStream is, Filetype type, String password, LoadOptions options) throws Docx4JException {

		if (pkgIdentifier==null) {
			pkgIdentifier = new PackageIdentifierTransient("pkg_" + System.currentTimeMillis());
		}
		
		StartEvent startEvent = new StartEvent( pkgIdentifier,  WellKnownProcessSteps.PKG_LOAD );
		startEvent.publish();			
		
		if (type.equals(Filetype.ZippedPackage)){
			
			final ZipPartStore partLoader = new ZipPartStore(is, repairMode(options));
			final Load3 loader = new Load3(partLoader);
			loader.setMcLoadMode(mcLoadMode(options));
			loader.setRepairMode(options == null ? null : options.getRepairMode()); // null follows the property
			OpcPackage opcPackage = loader.get();

			opcPackage.setNew(false);
			
			if (pkgIdentifier!=null) {
				opcPackage.setName(pkgIdentifier.name());
			}
			
			new EventFinished(startEvent).publish();						
			return opcPackage;
			
//			final LoadFromZipNG loader = new LoadFromZipNG();
//			return loader.get(is);			
			
		} else if (type.equals(Filetype.Compound)){
			
	        try {
				POIFSFileSystem fs = new POIFSFileSystem(is);
				InputStream is2 = null;
				try {
					EncryptionInfo info = new EncryptionInfo(fs); 
			        Decryptor d = Decryptor.getInstance(info); 
			        log.debug("Decrypting with " + d.getClass().getName());
			        if (d.verifyPassword(password))   {
		                 log.debug("Password works");
		             } else {
		 				throw new Docx4JException("Problem reading encrypted document: wrong password?");
		             }
			        
					 is2 = d.getDataStream(fs);
					/* Note, this uses getCipher again:
					 * 
							at org.docx4j.org.apache.poi.poifs.crypt.CryptoFunctions.getCipher(CryptoFunctions.java:208)
							at org.docx4j.org.apache.poi.poifs.crypt.agile.AgileDecryptor.initCipherForBlock(AgileDecryptor.java:305)
							at org.docx4j.org.apache.poi.poifs.crypt.agile.AgileDecryptor$AgileCipherInputStream.initCipherForBlock(AgileDecryptor.java:351)
							at org.docx4j.org.apache.poi.poifs.crypt.ChunkedCipherInputStream.<init>(ChunkedCipherInputStream.java:56)
							at org.docx4j.org.apache.poi.poifs.crypt.agile.AgileDecryptor$AgileCipherInputStream.<init>(AgileDecryptor.java:343)
							at org.docx4j.org.apache.poi.poifs.crypt.agile.AgileDecryptor.getDataStream(AgileDecryptor.java:287)
							at org.docx4j.org.apache.poi.poifs.crypt.Decryptor.getDataStream(Decryptor.java:95)
						
						but at this point you'll have a null key if verifyPassword failed! 
							
						 */
				} catch (FileNotFoundException fnf) {
					
					/*
						java.io.FileNotFoundException: no such entry: "EncryptionInfo", had: [Data, CompObj, ObjectPool, 1Table, DocumentSummaryInformation, SummaryInformation, WordDocument, Macros, MsoDataStore]
							at org.docx4j.org.apache.poi.poifs.filesystem.DirectoryNode.getEntry(DirectoryNode.java:406)
							at org.docx4j.org.apache.poi.poifs.filesystem.DirectoryNode.createDocumentInputStream(DirectoryNode.java:194)
							at org.docx4j.org.apache.poi.poifs.crypt.EncryptionInfo.<init>(EncryptionInfo.java:103)					 
							*/
					throw new Docx4JException("This file seems to be a binary doc/ppt/xls, not an encrypted OLE2 file containing a doc/pptx/xlsx");
					
				}
				final ZipPartStore partLoader = new ZipPartStore(is2, repairMode(options));
				final Load3 loader = new Load3(partLoader);
				loader.setMcLoadMode(mcLoadMode(options));
				loader.setRepairMode(options == null ? null : options.getRepairMode()); // null follows the property
				OpcPackage opcPackage = loader.get();

				opcPackage.setNew(false);
				
				if (pkgIdentifier!=null) {
					opcPackage.setName(pkgIdentifier.name());
				}
				
//				opcPackage.getProtectionSettings().setWasEncrypted(true);
				
				return opcPackage;
			} catch (Docx4JException e) {
				throw e;
			} catch (Exception e) {
				throw new Docx4JException("Problem reading encrypted document", e);
			} finally {
				new EventFinished(startEvent).publish();				
			}
		}
		
		try {
			FlatOpcXmlImporter xmlPackage = new FlatOpcXmlImporter(is); 
			xmlPackage.setMcLoadMode(mcLoadMode(options));
			OpcPackage opcPackage = xmlPackage.get();
			if (opcPackage != null && options != null && options.getRepairMode() != null) {
				opcPackage.setRepairMode(options.getRepairMode()); // for the reading, the binding and the save: this load has no repair of its own
				opcPackage.setRepairModeChosen(true);
			}
			return opcPackage;
		} catch (final Exception e) {
			throw new Docx4JException("Couldn't load xml from stream ",e);
		} finally {
			new EventFinished(startEvent).publish();									
		}
	}

	/**
	 * Convenience method to save a WordprocessingMLPackage
	 * or PresentationMLPackage to a File.  If the file ends with .xml,
	 * use Flat OPC XML format; otherwise zip it up.
	 */	
	public void save(java.io.File file) throws Docx4JException {
		if (file.getName().endsWith(".xml")) {
			save(file, Docx4J.FLAG_SAVE_FLAT_XML);			
		} else {
			save(file, Docx4J.FLAG_SAVE_ZIP_FILE);						
		}
	}	

	/**
	 *  Save this pkg to a File. The flag is typically Docx4J.FLAG_SAVE_ZIP_FILE
	 *  or Docx4J.FLAG_SAVE_FLAT_XML
	 *  
	 *  @since 3.1.0
	 */	
	public void save(File outFile, int flags) throws Docx4JException {
		save( outFile,  flags,  null);
	}
	
	/**
	 *  Save this pkg to a file. The flag is typically Docx4J.FLAG_SAVE_ZIP_FILE
	 *  or Docx4J.FLAG_SAVE_FLAT_XML or one of the Docx4J.FLAG_SAVE_ENCRYPTED_ variants
	 *  (recommend FLAG_SAVE_ENCRYPTED_AGILE)
	 *   
	 *  For the FLAG_SAVE_ENCRYPTED_ variants, you need to provide a password.
	 *  	 *  
	 *  @since 3.3.0
	 */	
	public void save(File outFile, int flags, String password) throws Docx4JException {
		
		OutputStream outStream = null;
		try {
			outStream = new FileOutputStream(outFile);
			save(outStream, flags, password);
		} catch (FileNotFoundException e) {
			throw new Docx4JException("Exception creating output stream: " + e.getMessage(), e);
		}
		finally {
			if (outStream != null) {
				try {
					outStream.close();
				} catch (IOException e) {}
				outStream = null;
			}
		}
		
	}	

	/**
	 *  Save this pkg to an OutputStream in the usual zipped up format
	 *  (Docx4J.FLAG_SAVE_ZIP_FILE)
	 *  
	 *  @since 3.1.0
	 */	
	public void save(OutputStream outStream) throws Docx4JException {
		save(outStream, Docx4J.FLAG_SAVE_ZIP_FILE);						
	}


	/**
	 *  Save this pkg to an OutputStream. The flag is typically Docx4J.FLAG_SAVE_ZIP_FILE
	 *  or Docx4J.FLAG_SAVE_FLAT_XML
	 *  
	 *  @since 3.1.0
	 */	
	public void save(OutputStream outStream, int flags) throws Docx4JException {
		
		save( outStream,  flags, null);
	}
	
	/**
	 *  Save this pkg to an OutputStream. The flag is typically Docx4J.FLAG_SAVE_ZIP_FILE
	 *  or Docx4J.FLAG_SAVE_FLAT_XML or one of the Docx4J.FLAG_SAVE_ENCRYPTED_ variants
	 *  (recommend FLAG_SAVE_ENCRYPTED_AGILE) 
	 *  
	 *  For the FLAG_SAVE_ENCRYPTED_ variants, you need to provide a password.
	 *  
	 *  @since 3.3.0
	 */	
	public void save(OutputStream outStream, int flags, String password) throws Docx4JException {
		try {
			saveGuarded(outStream, flags, password);
		} catch (StackOverflowError e) {
			// content nested deeper than the thread's stack: named, not an Error.  @since 17.3.8
			throw org.docx4j.openpackaging.exceptions.LimitExceededException.stackOverflow("saving the package", e);
		}
	}

	private void saveGuarded(OutputStream outStream, int flags, String password) throws Docx4JException {

		StartEvent startEvent = new StartEvent( this,  WellKnownProcessSteps.PKG_SAVE );
		startEvent.publish();
		
		if (flags == Docx4J.FLAG_SAVE_FLAT_XML) {
			
			beforeSave();
			FlatOpcXmlCreator opcXmlCreator = new FlatOpcXmlCreator(this);
			opcXmlCreator.populate();
			opcXmlCreator.marshal(outStream);
			
		} else if (
				flags == Docx4J.FLAG_SAVE_ENCRYPTED_BINARYRC4
				|| flags == Docx4J.FLAG_SAVE_ENCRYPTED_STANDARD 
				|| flags == Docx4J.FLAG_SAVE_ENCRYPTED_AGILE 							
				) {
			
			if (password==null || password.trim().length()==0) {
				// If in Word you hit enter when asked to set the password, the docx will be saved unencrypted
				throw new Docx4JException("Encryption requested, but a new password not provided.");
			}
			
			// We could set DocSecurity=1, but it seems completely irrelevant,
			// so why bother, until proven that some Microsoft software somewhere uses it?
			// If/when we do so, use ProtectionSettings.setDocSecurity

			EncryptionInfo info = null;			
			if (flags == Docx4J.FLAG_SAVE_ENCRYPTED_BINARYRC4) {
				info = new EncryptionInfo(EncryptionMode.binaryRC4);
				
			} else if (flags == Docx4J.FLAG_SAVE_ENCRYPTED_STANDARD ) {
				info = new EncryptionInfo(EncryptionMode.standard);	
				
			} else if (flags == Docx4J.FLAG_SAVE_ENCRYPTED_AGILE ) {
				info = new EncryptionInfo(EncryptionMode.agile);
				// EncryptionInfo info = new EncryptionInfo(EncryptionMode.agile, CipherAlgorithm.aes192, HashAlgorithm.sha384, -1, -1, null);

			}  			

			Encryptor enc = info.getEncryptor();
			enc.confirmPassword(password); 

			try {
				POIFSFileSystem fs = new POIFSFileSystem();
				OutputStream os = enc.getDataStream(fs);	
				
				Save saver = new Save(this);
				saver.save(os);
				
				fs.writeFilesystem(outStream);
				
			} catch (Exception e) {
				throw new  Docx4JException("Error encrypting as OLE compound file", e);
			}
			
		} else {
//			SaveToZipFile saver = new SaveToZipFile(wmlPackage);
			Save saver = new Save(this);
			saver.save(outStream);
		}
		new EventFinished(startEvent).publish();
	}	
	
	
	

	@Override
	public boolean setPartShortcut(Part part, String relationshipType) {
		if (relationshipType.equals(Namespaces.PROPERTIES_CORE)) {
			docPropsCorePart = (DocPropsCorePart)part;
			return true;			
		} else if (relationshipType.equals(Namespaces.PROPERTIES_CUSTOM)) {
			docPropsCustomPart = (DocPropsCustomPart)part;
			return true;			
		} else if (relationshipType.equals(Namespaces.PROPERTIES_EXTENDED)) {
			docPropsExtendedPart = (DocPropsExtendedPart)part;
			return true;			
		} else {	
			return false;
		}
	}

	/**
	 * Get the DocPropsCorePart, if any.
	 * 
	 * @return
	 */
	public DocPropsCorePart getDocPropsCorePart() {
		return docPropsCorePart;
	}

	public void addDocPropsCorePart() {
		if (docPropsCorePart==null) {
			try {
				docPropsCorePart = new org.docx4j.openpackaging.parts.DocPropsCorePart();
				this.addTargetPart(docPropsCorePart);
				
				docPropsCorePart.setJaxbElement(new CoreProperties());
			} catch (InvalidFormatException e) {
				//Won't happen, so don't throw
				log.error(e.getMessage(), e);
			}			
		}
	}
	
	/**
	 * Get the DocPropsExtendedPart, if any.
	 * 
	 * @return
	 */
	public DocPropsExtendedPart getDocPropsExtendedPart() {
		return docPropsExtendedPart;
	}

	public void addDocPropsExtendedPart() {
		if (docPropsExtendedPart==null) {
			try {
				docPropsExtendedPart = new org.docx4j.openpackaging.parts.DocPropsExtendedPart();
				this.addTargetPart(docPropsExtendedPart);
				
				docPropsExtendedPart.setJaxbElement(new org.docx4j.docProps.extended.Properties());
			} catch (InvalidFormatException e) {
				//Won't happen, so don't throw
				log.error(e.getMessage(), e);
			}			
		}
	}
	
	/**
	 * Get DocPropsCustomPart, if any.
	 * 
	 * @return
	 */
	public DocPropsCustomPart getDocPropsCustomPart() {
		
		return docPropsCustomPart;
	}
	
	public void addDocPropsCustomPart() {
		
		if (docPropsCustomPart==null) {
			try {
				docPropsCustomPart = new org.docx4j.openpackaging.parts.DocPropsCustomPart();
				docPropsCustomPart.setJaxbElement(new Properties());

				this.addTargetPart(docPropsCustomPart);
				
			} catch (InvalidFormatException e) {
				//Won't happen, so don't throw
				log.error(e.getMessage(), e);
			}			
		}
	}

	

	
	/**
	 * @since 3.0.0
	 */	
	public void setTitle(String title) {
		
		if (this.getDocPropsCorePart()==null) {
			DocPropsCorePart core;
			try {
				core = new DocPropsCorePart();
				org.docx4j.docProps.core.ObjectFactory coreFactory = new org.docx4j.docProps.core.ObjectFactory();
				core.setJaxbElement(coreFactory.createCoreProperties() );
				this.addTargetPart(core);			
			} catch (InvalidFormatException e) {
				log.error(e.getMessage(), e);
			}
		}
		
		org.docx4j.docProps.core.dc.elements.ObjectFactory of = new org.docx4j.docProps.core.dc.elements.ObjectFactory();
		SimpleLiteral literal = of.createSimpleLiteral();
		literal.getContent().add(title);
		this.getDocPropsCorePart().getJaxbElement().setTitle(of.createTitle(literal) );				
	}
	
	/**
	 * @since 3.0.0
	 */	
	@SuppressWarnings("deprecation") // TextUtils: a core property's literal, not document text (CR-046)
	public String getTitle() {
		
		if (this.getDocPropsCorePart()==null) {
			return null;
		}
		
		JAXBElement<SimpleLiteral> sl = this.getDocPropsCorePart().getJaxbElement().getTitle();
		if (sl == null) return null;
		
		StringWriter sw = new StringWriter(); 
		 try {
			TextUtils.extractText(sl, sw, Context.jcDocPropsCore);
		} catch (Exception e) {
			log.error(e.getMessage(), e);
		}
		return sw.toString();				
	}
	

	/** @since 2.7.2 */
	@Override
	public OpcPackage clone() {
		
		OpcPackage result = null;
		
		// Zip it up
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Save saver = new Save(this);
		saver.setCopy(true); // a copy for an output loses nothing the source keeps
		
		try {
			saver.save(baos);
			// the clone keeps this package's mc:AlternateContent mode (CR-051 section 3.2): a
			// preserve-mode package's clone must not be resolved by the property's default
			result = mcLoadMode == null ? load(new ByteArrayInputStream(baos.toByteArray()))
					: load(new ByteArrayInputStream(baos.toByteArray()), mcLoadMode);
			// the clone is the same document for logging purposes (the FO exporter works
			// on one, and its table sizer's dump names the package)
			if (result != null && name != null) result.setName(name);
			if (result != null) result.setLoadFindings(loadFindings); // what this package's load found stands on its copy
			if (result != null) {
				result.setRepairMode(repairMode);
				result.setRepairModeChosen(repairModeChosen);
				result.unreadableStores.putAll(unreadableStores);
			}
		} catch (Docx4JException e) {
			// Shouldn't happen
			log.error(e.getMessage(), e);
		}

		return result;
		
	}
	
	/**
	 * @return
	 * @throws Docx4JException 
	 * @since 6.1.0
	 */
	public OpcPackage cloneAs(String targetContentType) throws Docx4JException {
		
		// This approach to cloning supports having different objects
		// for WordprocessingMLPackage and WordprocessingMLTemplatePackage,
		// should that distinction prove useful
		
		if (targetContentType.equals(this.getContentType())) {
			log.debug("No change to content type " + this.getContentType());
			return clone();
		}		
		
		// first temporarily change this content type to target
		// No need to change it in this pkg object, so we don't!
		//ContentType existing = this.contentType;
		String mainPartNameString = PackageRelsUtil.getNameOfMainPart(this.getRelationshipsPart());
		PartName mainPartName = new PartName("/" + mainPartNameString);
//		String pkgContentType = this.contentTypeManager.getContentType(new PartName("/" + mainPartName));
		this.contentTypeManager.removeOverrideContentType(mainPartName);
		this.contentTypeManager.addOverrideContentType(mainPartName.getURI(), targetContentType);
		
		// then clone it
		OpcPackage clone = this.clone();
		
		// now change content type back
		this.contentTypeManager.removeOverrideContentType(mainPartName);
		this.contentTypeManager.addOverrideContentType(mainPartName.getURI(), this.getContentType());
		
		return clone;
	}
	

	@Override
	public String name() {
		return name;
	}
	private String name;
	/**
	 * Allocate a name to this package, for the purposes of Docx4jEvent,
	 * and logging.
	 */
	public void setName(String name) {
		this.name = name;
	}
		
	/**
	 * Reinit fields so this pkg object can be re-used.
	 * @since 3.3.7
	 */
	@Override
	public void reset() {
		super.reset();
		handled = new org.docx4j.openpackaging.io3.RelationshipWalk.NamesHandled();
		parts = new Parts();
		externalResources = new HashMap<ExternalTarget, Part>();
		customXmlDataStorageParts= new HashMap<String, CustomXmlPart>();
		sourcePartStore=null;
		targetPartStore=null;
		docPropsCorePart=null;
		docPropsExtendedPart=null;
		docPropsCustomPart=null;
		name=null;
		log.info("reset complete");
	}
	
}
