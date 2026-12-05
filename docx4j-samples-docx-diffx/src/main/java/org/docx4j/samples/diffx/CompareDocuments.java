package org.docx4j.samples.diffx;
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



import java.io.File;
import java.io.OutputStream;
import java.util.Calendar;

import jakarta.xml.bind.JAXBContext;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.diff.Differencer;
import org.docx4j.fonts.IdentityPlusMapper;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.diff.Docx4jDriver;
import org.docx4j.wml.Body;
import org.docx4j.wml.Document;


/**
 * This sample compares the 2 input documents, and renders
 * the result using PDF viewer.
 *
 */
public class CompareDocuments {
	
	public static JAXBContext context = org.docx4j.jaxb.Context.jc; 
	
	static boolean DOCX_SAVE = true;

	static boolean PDF_SAVE = false;
	
	
	/**
	 * Split up the problem to try to solve more quickly
	 * (you might try this when you have 500 entries or more)
	 */
	static boolean DIVIDE_AND_CONQUER = false;
	
	
	/**
	 * @param args
	 */
	public static void main(String[] args) throws Exception {

		String newerfilepath = System.getProperty("user.dir") + "/sample-docs/test2.docx";
		String olderfilepath = System.getProperty("user.dir") + "/sample-docs/test.docx";
		
		// 1. Load the Packages, both in the same mc:AlternateContent mode (CR-051 section 10.4 d):
		//    preserve, so that the difference reports what each producer wrote
		WordprocessingMLPackage newerPackage = WordprocessingMLPackage.load(new java.io.File(newerfilepath), org.docx4j.jaxb.McLoadMode.PRESERVE);
		WordprocessingMLPackage olderPackage = WordprocessingMLPackage.load(new java.io.File(olderfilepath), org.docx4j.jaxb.McLoadMode.PRESERVE);
		
		Body newerBody = ((Document)newerPackage.getMainDocumentPart().getJaxbElement()).getBody();
		Body olderBody = ((Document)olderPackage.getMainDocumentPart().getJaxbElement()).getBody();
		
		
		// 2. Do the differencing
		java.io.StringWriter sw = new java.io.StringWriter();
		javax.xml.transform.stream.StreamResult result = new javax.xml.transform.stream.StreamResult(
				sw);
		Calendar changeDate = null;
		
		Differencer pd = null;
		if (DIVIDE_AND_CONQUER) {

			System.out.println("Differencing with DIVIDE_AND_CONQUER..");
			
			java.io.StringWriter swInterim = new java.io.StringWriter();
			
			Docx4jDriver.diff( XmlUtils.marshaltoW3CDomDocument(newerBody).getDocumentElement(),
					XmlUtils.marshaltoW3CDomDocument(olderBody).getDocumentElement(),
					swInterim);
				// The signature which takes Reader objects appears to be broken
			
			// Now, feed it through diff to wml XSLT
			pd = new Differencer();
			pd.toWML(swInterim.toString(), result, "someone", changeDate,
					newerPackage.getMainDocumentPart().getRelationshipsPart(),
					olderPackage.getMainDocumentPart().getRelationshipsPart() 
					);
			
		} else {

			System.out.println("Differencing without dividing..");
			
			pd = new Differencer();
			pd.setRelsDiffIdentifier("blagh"); // not necessary in this case 
			pd.diff(newerBody, olderBody, result, "someone", changeDate,
					newerPackage.getMainDocumentPart().getRelationshipsPart(),
					olderPackage.getMainDocumentPart().getRelationshipsPart() 
					);
		}
		
		// 3. Get the result
		String contentStr = sw.toString();
//		System.out.println("Result: \n\n " + contentStr);
		Body newBody = (Body) XmlUtils.unwrap(
				XmlUtils.unmarshalString(contentStr));
		
		// 4. Display the result as a PDF
		// To do this, we'll replace the body in the newer document
		((Document)newerPackage.getMainDocumentPart().getJaxbElement()).setBody(newBody);

		if (DIVIDE_AND_CONQUER) {
			// No image support at present
		} else {
			// The redline names pictures, objects, charts and notes of both documents: what the comparison
			// composed for it goes into the redline's package (each part with the parts it names in turn, and
			// the notes of deleted references).  Until 17.3.8 this sample did so by hand, for pictures alone.
			pd.addComposedParts(newerPackage);
		}
		
		
		if (DOCX_SAVE) {
			newerPackage.save(new File(System.getProperty("user.dir") +"/OUT_CompareDocuments.docx"));
		}
		
		if (PDF_SAVE) {
			
			newerPackage.setFontMapper(new IdentityPlusMapper());	
			
			boolean saveFO = false;
			String outputfilepath = System.getProperty("user.dir") +  "/OUT_CompareDocuments.pdf";
			
			// FO exporter setup (required)
			// .. the FOSettings object
	    	FOSettings foSettings = Docx4J.createFOSettings();
			if (saveFO) {
				foSettings.setFoDumpFile(new java.io.File(System.getProperty("user.dir") +  "/OUT_CompareDocuments..fo"));
			}
			foSettings.setOpcPackage(newerPackage);
			// Document format: 
			// The default implementation of the FORenderer that uses Apache Fop will output
			// a PDF document if nothing is passed via 
			// foSettings.setApacheFopMime(apacheFopMime)
			// apacheFopMime can be any of the output formats defined in org.apache.fop.apps.MimeConstants or
			// FOSettings.INTERNAL_FO_MIME if you want the fo document as the result.
			
			
			// exporter writes to an OutputStream.		
			OutputStream os = new java.io.FileOutputStream(outputfilepath);
	    	
	
			//Don't care what type of exporter you use
			Docx4J.toFO(foSettings, os, Docx4J.FLAG_NONE);
			
			System.out.println("Saved " + System.getProperty("user.dir")  +  "/OUT_CompareDocuments.pdf");
		}
				
	}

}
