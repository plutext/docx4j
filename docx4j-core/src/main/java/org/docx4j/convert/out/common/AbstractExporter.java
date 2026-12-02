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
package org.docx4j.convert.out.common;

import java.io.OutputStream;

import org.docx4j.convert.out.AbstractConversionSettings;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.OutputIncompleteException;
import org.docx4j.model.images.ConversionImageHandler;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.exceptions.LimitExceededException;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.FontTablePart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * Exporter are responsible to create the environment for the export process. 
 * They take care of the pre- and post processing (FORenderer). 
 * The conversion process itself is done with the …ExporterDelegate
 * 
 * @since 3.0
 */
public abstract class AbstractExporter<CS extends AbstractConversionSettings, CC extends AbstractConversionContext, PK extends OpcPackage> implements Exporter<CS> {
	protected static Logger LocalLog = LoggerFactory.getLogger(AbstractExporter.class);
	
	protected AbstractExporter() {
	}
	
	@Override
	public void export(CS conversionSettings, OutputStream outputStream) throws Docx4JException {
		
		PK preprocessedPackage = null;
		ConversionSectionWrappers sectionWrappers = null;
		CC conversionContext = null;
		OutputStream intermediateOutputStream = null;
		
		long startTime = System.currentTimeMillis();
		long currentTime = startTime;
		//TODO: The log of the conversionContext isn't available until the
		//context has been created. When the log gets passed via the setting
		//use that one instead.
		Logger log = LocalLog;

		// a main document part that could not be read (CR-065 D1): say which and why, where the export
		// failed somewhere inside it (a NullPointerException, or "Exception exporting package") @since 17.3.6
		if (conversionSettings.getOpcPackage() instanceof WordprocessingMLPackage) {
			((WordprocessingMLPackage) conversionSettings.getOpcPackage()).getMainDocumentPart().getReadableContents("exported");
		}

		// what this conversion leaves out, reported where it happens (CR-089 D1d): the reporting points add to the
		// report bound to this thread.  @since 17.3.8
		ConversionReport.Binding reportBinding = conversionSettings.startReport().bind();
	
		try {
			log.debug("Start conversion");
			preprocessedPackage = preprocess(conversionSettings);
			if (preprocessedPackage instanceof WordprocessingMLPackage) {
				if (log.isDebugEnabled()) {
					log.debug("Results of preprocess: " + ((WordprocessingMLPackage)preprocessedPackage).getMainDocumentPart().getXML());
				}
			}
			currentTime = logDebugStep(log, "Preprocessing", currentTime);
			
			sectionWrappers = createWrappers(conversionSettings, preprocessedPackage);			
			currentTime = logDebugStep(log, "Create section wrappers", currentTime);
			
			conversionContext = createContext(conversionSettings, preprocessedPackage, sectionWrappers);
			currentTime = logDebugStep(log, "Create conversion context", currentTime);
			
			intermediateOutputStream = createIntermediateOutputStream(outputStream);
			
			
			process(conversionSettings, conversionContext, intermediateOutputStream);
			currentTime = logDebugStep(log, "Processing", currentTime);
			
			postprocess(conversionSettings, conversionContext, intermediateOutputStream, outputStream);			
			currentTime = logDebugStep(log, "Postprocessing", currentTime);

			// best-effort, and something was left out: one line saying so, naming the document's producer, a suspected
			// cause where it isn't Microsoft Office (CR-089 phase 8).  Strict's refusal names it in its message.
			ConversionReport report = conversionSettings.getReport();
			if (report != null && !report.isComplete()) {
				log.warn("The output leaves out " + report.getLeftOut().size() + " thing(s), reported above and in "
						+ "the conversion's report" + report.producerNote());
			}
			
			if (conversionSettings.getOpcPackage()!=preprocessedPackage) {
				// We made a temp pkg, so clean up;
				
				// DO NOT delete temp font files here, since export can be invoked a second time for a given PDF output. 
			}
			
			logDebugStep(log, "Conversion done", startTime);
			
//		} catch (Docx4JException e) {
//			throw e;
		} catch (OutputIncompleteException e) {
			// strict, and something was left out (CR-089 D1): no output, the omission named
			StackOverflowError overflow = LimitExceededException.stackOverflowIn(e);
			if (overflow != null) throw outOfStack(conversionSettings, e, overflow); // under either handling
			throw new Docx4JException(e.getMessage(), e);
		} catch (IllegalArgumentException e) {
			if (e.getMessage().contains("Only non-null Positions with an index can be checked")) {
				throw new Docx4JException("Exception exporting package; FOP https://issues.apache.org/bugzilla/show_bug.cgi?id=54094 .. try PP_APACHEFOP_DISABLE_PAGEBREAK_LIST_ITEM",e);				
			} else {
				throw new Docx4JException("Exception exporting package", e);
			}
		} catch (StackOverflowError e) {
			throw outOfStack(conversionSettings, e, e);
		} catch (Exception e) {
			StackOverflowError overflow = LimitExceededException.stackOverflowIn(e);
			if (overflow != null) throw outOfStack(conversionSettings, e, overflow); // caught and wrapped on the way
			throw new Docx4JException("Exception exporting package", e);
		} finally {
			reportBinding.close();
			cleanupTemporaryImages(conversionSettings, conversionContext);
		}
	}

	/**
	 * The conversion ran out of thread stack: content nested or chained deeper than any bound docx4j applies.  No
	 * output under either error handling; the exception to throw, in place of the {@code StackOverflowError} (an
	 * Error, which would pass a caller's {@code catch (Exception)}): a {@code Docx4JException} whose cause is an
	 * {@link OutputIncompleteException} for the report's {@link ConversionReport#STACK_OVERFLOW} entry, among whose
	 * causes is the {@link LimitExceededException} standing for the error.
	 *
	 * @param thrown what reached the exporter: the error itself, or an exception with it among its causes
	 * @since 17.3.8
	 */
	private Docx4JException outOfStack(CS conversionSettings, Throwable thrown, StackOverflowError overflow) {
		LimitExceededException named = LimitExceededException.in(thrown);
		Throwable cause = thrown;
		if (named == null || !named.isStackOverflow()) {
			named = LimitExceededException.stackOverflow("converting the package", overflow);
			cause = named;
		}
		ConversionReport report = conversionSettings.getReport();
		// reported already, where an element's or a step's guard met it wrapped in an exception
		ConversionReport.Entry entry = thrown instanceof OutputIncompleteException
				? ((OutputIncompleteException) thrown).getEntry() : null;
		if (entry == null || !ConversionReport.STACK_OVERFLOW.equals(entry.getCode())) {
			entry = report.add(ConversionReport.STACK_OVERFLOW, named.getMessage(), true, cause);
		}
		LocalLog.error(ConversionReport.STACK_OVERFLOW + ": " + named.getMessage() + "; no output");
		if (cause instanceof OutputIncompleteException) return new Docx4JException(cause.getMessage(), cause);
		OutputIncompleteException incomplete = new OutputIncompleteException(entry, cause, report.producerNote());
		return new Docx4JException(incomplete.getMessage(), incomplete);
	}

	/**
	 * Delete the image files the conversion wrote into a directory docx4j chose
	 * itself (java.io.tmpdir); nothing used to, so a long running process doing
	 * conversions filled its temp directory.  Where the caller supplied an
	 * imageDirPath the files are theirs, and the handler leaves them alone.
	 *
	 * <p>Runs whether the export succeeded or threw, and never itself throws.</p>
	 *
	 * @since 17.2.0
	 */
	protected void cleanupTemporaryImages(CS conversionSettings, CC conversionContext) {

		if (conversionContext == null) return; // we didn't get as far as writing any

		try {
			ConversionImageHandler imageHandler = conversionContext.getImageHandler();
			if (imageHandler != null) {
				imageHandler.cleanupTemporaryImages(outputReferencesImageFiles(conversionSettings));
			}
		} catch (Exception e) {
			LocalLog.warn("Couldn't clean up temporary images: " + e.getMessage(), e);
		}
	}

	/**
	 * Whether what we just wrote to the caller's OutputStream still points at the
	 * image files on disk, so that they can't be deleted when this returns.
	 *
	 * <p>True here, since HTML refers to them from {@code <img src>}; the FO
	 * exporter answers false where FOP rendered the document (to PDF, say) in
	 * process, which puts the images in the output and finishes with the files.</p>
	 *
	 * @since 17.2.0
	 */
	protected boolean outputReferencesImageFiles(CS conversionSettings) {
		return true;
	}

	protected long logDebugStep(Logger log, String stepLabel, long startTime) {
	long currentTime = 0;
		if (log.isDebugEnabled()) {
			currentTime = System.currentTimeMillis();
			log.debug(stepLabel + ", " + Long.toString(currentTime - startTime) + "ms");
		}
		return currentTime;
	}

	/**
	 * @param conversionSettings
	 * @return
	 * @throws Docx4JException
	 */
	protected abstract PK preprocess(CS conversionSettings) throws Docx4JException;

	/**
	 * @param conversionSettings
	 * @param preprocessedPackage
	 * @return
	 * @throws Docx4JException
	 */
	protected abstract ConversionSectionWrappers createWrappers(CS conversionSettings,  PK preprocessedPackage) throws Docx4JException;

	/**
	 * @param conversionSettings
	 * @param preprocessedPackage
	 * @param sectionWrappers
	 * @return
	 * @throws CyclicStylesException 
	 */
	protected abstract CC createContext(CS conversionSettings, PK preprocessedPackage, ConversionSectionWrappers sectionWrappers) throws CyclicStylesException;

	/**
	 * @param outputStream
	 * @return
	 * @throws Docx4JException
	 */
	protected OutputStream createIntermediateOutputStream(OutputStream outputStream) throws Docx4JException {
		//default: no intermediate OutputStream needed (html)
		return outputStream;
	}

	/**
	 * @param conversionSettings
	 * @param conversionContext
	 * @param outputStream
	 * @throws Docx4JException
	 */
	protected abstract void process(CS conversionSettings, CC conversionContext, OutputStream outputStream) throws Docx4JException;
	
	/**
	 * @param conversionSettings
	 * @param conversionContext
	 * @param intermediateOutputStream
	 * @param outputStream
	 * @throws Docx4JException
	 */
	protected void postprocess(CS conversionSettings, AbstractConversionContext conversionContext, OutputStream intermediateOutputStream, OutputStream outputStream) throws Docx4JException {
		//default: no postprocess needed, output has been done on target OutputStream
	}
	
}
