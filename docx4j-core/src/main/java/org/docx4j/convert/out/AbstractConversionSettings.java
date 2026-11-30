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

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.docx4j.model.images.ConversionImageHandler;
import org.docx4j.model.text.TextView;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.OpcPackage;

/**
 * The Settings classes pass everything that’s needed to the conversion process. 
 * 
 * @since 3.0
 */
public abstract class AbstractConversionSettings { //implements ConversionFeatures {
	
	public static final String IMAGE_INCLUDE_UUID = "imageIncludeUUID";
	public static final String IMAGE_DIR_PATH = "imageDirPath";
	public static final String IMAGE_HANDLER = "imageHandler";
	public static final String HYPERLINK_HANDLER = "hyperlinkHandler";
	public static final String OPC_PACKAGE = "opcPackage";
	public static final String CUSTOM_XSLT_TEMPLATES = "customXsltTemplates";

	protected Map<String, Object> settings = new TreeMap<String, Object>();
	protected Set<String> features = new TreeSet<String>();
	
	public Map<String, Object> getSettings() {
		return settings;
	}
	
	public Set<String> getFeatures() {
		return features;
	}
	
	public void addFeatures(String[] featuresArray) {
		if ((featuresArray != null) && (featuresArray.length > 0)) {
			for (int i=0; i<featuresArray.length; i++) {
				getFeatures().add(featuresArray[i]);
			}
		}
	}
	
	/** Where images in internal binary parts are saved.
	 *
	 *  If null (the default), java.io.tmpdir is used.
	 *  If set to the empty string, images aren't saved at all: they are
	 *  embedded in the output as base64 data URIs instead (HTML output only;
	 *  XSL FO needs image files - see also
	 *  {@link org.docx4j.model.images.DataUriConversionImageHandler}).
	 */
	/**
	 * The revision view the document is converted in (CR-046 phase 3, D11): {@link TextView#MARKUP}
	 * (the default), insertions and deletions shown as they are stored, the HTML marking them
	 * {@code <ins>} and {@code <del>} (WD REQ-705); {@link TextView#ACCEPTED}, the document Word's
	 * Accept All leaves ({@link ConversionFeatures#PP_COMMON_ACCEPT_TRACKED_CHANGES}); or
	 * {@link TextView#ORIGINAL}, the one its Reject All leaves
	 * ({@link ConversionFeatures#PP_COMMON_REJECT_TRACKED_CHANGES}).  Either is applied to the
	 * exporter's working copy ({@link ConversionFeatures#PP_COMMON_DEEP_COPY}), never the document.
	 *
	 * @since 17.3.4
	 */
	public void setView(TextView view) {
		features.remove(ConversionFeatures.PP_COMMON_ACCEPT_TRACKED_CHANGES);
		features.remove(ConversionFeatures.PP_COMMON_REJECT_TRACKED_CHANGES);
		if (view == TextView.ACCEPTED) features.add(ConversionFeatures.PP_COMMON_ACCEPT_TRACKED_CHANGES);
		else if (view == TextView.ORIGINAL) features.add(ConversionFeatures.PP_COMMON_REJECT_TRACKED_CHANGES);
	}

	/** The revision view, from the features {@link #setView} sets: {@link TextView#MARKUP} unless one is set.  @since 17.3.4 */
	public TextView getView() {
		if (features.contains(ConversionFeatures.PP_COMMON_ACCEPT_TRACKED_CHANGES)) return TextView.ACCEPTED;
		if (features.contains(ConversionFeatures.PP_COMMON_REJECT_TRACKED_CHANGES)) return TextView.ORIGINAL;
		return TextView.MARKUP;
	}

	/** This conversion's own handling; null: the JVM's (CR-089 D1a).  A field, not a setting: settings are XSLT parameters. */
	private ErrorHandling errorHandling = null;

	/** This conversion's number symbols; null: the property's, else each document's (CR-089 phase 10) */
	private String numberSymbols = null;

	/**
	 * The symbols this conversion's fields read and write numbers in, whatever the document records: {@code host}
	 * (the JVM's locale), or three characters, the decimal symbol, group separator and list separator ({@code ,.;}).
	 * Null (the default): the property {@value org.docx4j.model.fields.Formula.Symbols#PROPERTY}'s, else each
	 * document's own {@code w:decimalSymbol} and {@code w:listSeparator} (Word records its machine's there), else
	 * {@code .} and {@code ,}.
	 *
	 * @since 17.3.8 (CR-089 phase 10)
	 */
	public void setNumberSymbols(String numberSymbols) {
		this.numberSymbols = numberSymbols;
	}

	/** This conversion's own number symbols setting ({@link #setNumberSymbols}), or null.  @since 17.3.8 */
	public String getNumberSymbols() {
		return numberSymbols;
	}

	/** The report of the last conversion run with these settings (CR-089 D1d) */
	private ConversionReport report = null;

	/**
	 * What this conversion does where docx4j leaves something out: {@link ErrorHandling#BEST_EFFORT}, the output
	 * without it, or {@link ErrorHandling#STRICT}, no output.  Null (the default): the property
	 * {@value ErrorHandling#PROPERTY}'s, which is best-effort unless set.  Set it here, not in the properties, where one
	 * JVM converts documents of both kinds: the property is the JVM's, and changing it between conversions races.
	 *
	 * <p>It applies to the visitor route, which {@code Docx4J.toFO} and {@code toHTML} take by default.  On the XSLT
	 * route ({@code Docx4J.FLAG_EXPORT_PREFER_XSL}) the output is as before 17.3.8, under either value: no element
	 * is left out in place of a failure, and strict refuses nothing.</p>
	 *
	 * @since 17.3.8 (CR-089 D1a)
	 */
	public void setErrorHandling(ErrorHandling errorHandling) {
		this.errorHandling = errorHandling;
	}

	/** This conversion's handling: its own ({@link #setErrorHandling}), else the JVM's.  @since 17.3.8 */
	public ErrorHandling getErrorHandling() {
		return errorHandling != null ? errorHandling : ErrorHandling.fromProperties();
	}

	/**
	 * What the last conversion run with these settings left out of its output, or drew other than as Word draws it,
	 * so far as docx4j knows; null before one has run.  Each conversion starts a new report.
	 *
	 * @since 17.3.8 (CR-089 D1d)
	 */
	public ConversionReport getReport() {
		return report;
	}

	/**
	 * For the exporter: a new report for the conversion starting with these settings, naming the document's producer
	 * ({@link ConversionReport#producerOf}).  @since 17.3.8
	 */
	public ConversionReport startReport() {
		report = new ConversionReport(getErrorHandling());
		report.setProducer(ConversionReport.producerOf(getOpcPackage()));
		return report;
	}

	public void setImageDirPath(String imageDirPath) {
		settings.put(IMAGE_DIR_PATH, imageDirPath);
	}
	public String getImageDirPath() {
		return (String)settings.get(IMAGE_DIR_PATH);
	}

	/** Should the image names be prefixed with an UUID to differentiate runs? Default: true
	 */
	public void setImageIncludeUUID(boolean imageIncludeUUID) {
		settings.put(IMAGE_INCLUDE_UUID, Boolean.valueOf(imageIncludeUUID));
	}
	
	public boolean isImageIncludeUUID() {
		return (settings.containsKey(IMAGE_INCLUDE_UUID) ? 
				(Boolean)settings.get(IMAGE_INCLUDE_UUID) : 
				true);
	}

	public void setImageHandler(ConversionImageHandler imageHandler) {
		settings.put(IMAGE_HANDLER, imageHandler);
	}
	public ConversionImageHandler getImageHandler() {
		return (ConversionImageHandler)settings.get(IMAGE_HANDLER);
	}

	public void setHyperlinkHandler(ConversionHyperlinkHandler hyperlinkHandler) {
		settings.put(HYPERLINK_HANDLER, hyperlinkHandler);
	}
	public ConversionHyperlinkHandler getHyperlinkHandler() {
		return (ConversionHyperlinkHandler)settings.get(HYPERLINK_HANDLER);
	}
	
	@Deprecated
	public void setWmlPackage(OpcPackage wmlPackage) {
		settings.put(OPC_PACKAGE, wmlPackage);
	}
	public void setOpcPackage(OpcPackage opcPackage) throws Docx4JException {
		settings.put(OPC_PACKAGE, opcPackage);
	}
	public OpcPackage getOpcPackage() {
		return (OpcPackage)settings.get(OPC_PACKAGE);
	}
	
	/** Pass a custom xslt template to do the transformation.<br> 
	 * This template will only be used if you have selected an export that uses 
	 * templates. The signature is defined as Object templates, to not introduce a 
	 * dependency on javax.xml.transform - but don't expect it to work if you pass
	 * something different than a javax.xml.transform.Templates. 
	 */
	public void setCustomXsltTemplates(Object templates) {
		settings.put(CUSTOM_XSLT_TEMPLATES, templates);
	}
	public Object getCustomXsltTemplates() {
		return settings.get(CUSTOM_XSLT_TEMPLATES);
	}
	
}
