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


package org.docx4j;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.io.Writer;
import java.io.StringWriter;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import jakarta.xml.bind.Binder;
import jakarta.xml.bind.JAXB;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;
import jakarta.xml.bind.UnmarshalException;
import jakarta.xml.bind.Unmarshaller;
import jakarta.xml.bind.util.JAXBResult;
import jakarta.xml.bind.util.JAXBSource;

import javax.xml.XMLConstants;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.namespace.NamespaceContext;
import javax.xml.namespace.QName;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.transform.ErrorListener;
import javax.xml.transform.Templates;
import javax.xml.transform.TransformerConfigurationException;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stax.StAXSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;

import org.apache.commons.io.IOUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.jaxb.JAXBAssociation;
import org.docx4j.jaxb.JaxbValidationEventHandler;
import org.docx4j.jaxb.McBranchSdt;
import org.docx4j.jaxb.McDeclarations;
import org.docx4j.jaxb.McIgnorableNamespaceDeclarator;
import org.docx4j.jaxb.McSourceBindings;
import org.docx4j.jaxb.NamespacePrefixMapperUtils;
import org.docx4j.jaxb.NamespacePrefixMappings;
import org.docx4j.jaxb.XPathBinderAssociationIsPartialException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.org.apache.camel.support.builder.xml.StAX2SAXSource;
import org.docx4j.org.apache.xml.security.Init;
import org.docx4j.org.apache.xml.security.c14n.CanonicalizationException;
import org.docx4j.org.apache.xml.security.c14n.Canonicalizer;
import org.docx4j.org.apache.xml.security.c14n.InvalidCanonicalizerException;
import org.docx4j.utils.XPathFactoryUtil;
import org.docx4j.utils.XmlSerializerUtil;
import org.docx4j.copy.Copyable;
import org.jvnet.jaxb.lang.CopyTo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

public class XmlUtils {
	
	private static Logger log = LoggerFactory.getLogger(XmlUtils.class);	
		
	// See http://www.edankert.com/jaxpimplementations.html for
	// a helpful list.
		
	public static String TRANSFORMER_FACTORY_PROCESSOR_XALAN = "org.docx4j.org.apache.xalan.processor.TransformerFactoryImpl";
	// TRANSFORMER_FACTORY_PROCESSOR_SUN .. JDK/JRE does not include anything like com.sun.org.apache.xalan.TransformerFactoryImpl
	
//	public static String TRANSFORMER_FACTORY_SAXON = "net.sf.saxon.TransformerFactoryImpl";

	// *.xsltc.trax.TransformerImpl don't
	// work with our extension functions in their current form.
	//public static String TRANSFORMER_FACTORY_XSLTC_XALAN = "org.apache.xalan.xsltc.trax.TransformerFactoryImpl";
	//public static String TRANSFORMER_FACTORY_XSLTC_SUN = "com.sun.org.apache.xalan.internal.xsltc.trax.TransformerFactoryImpl";
	
	private static javax.xml.transform.TransformerFactory transformerFactory; 
	/**
	 * @since 2.8.1
	 */
	public static TransformerFactory getTransformerFactory() {
		return transformerFactory;
	}

	final private static DocumentBuilderFactory documentBuilderFactory;
	/**
	 * @since 2.8.1
	 * 
	 * TODO replace the various DocumentBuilderFactory.newInstance()
	 * throughout docx4j with a call to this.
	 */
	@Deprecated
	public static DocumentBuilderFactory getDocumentBuilderFactory() {
		synchronized (documentBuilderFactory) {
			applyMaxElementDepth();
		}
		return documentBuilderFactory;
	}

	/** The element-depth limit documentBuilderFactory was last given (guarded by it) @since 17.3.6 */
	private static Integer documentBuilderDepth;

	/**
	 * docx4j's element-depth limit on documentBuilderFactory as docx4j.properties has it now, which a
	 * caller may change at run time (the StAX factories read it each time); call holding the factory's lock.
	 */
	private static void applyMaxElementDepth() {
		Integer depth = org.docx4j.utils.XmlParserLimits.maxElementDepth();
		if (depth != null && !depth.equals(documentBuilderDepth)) {
			org.docx4j.utils.XmlParserLimits.apply(documentBuilderFactory);
			documentBuilderDepth = depth;
		}
	}

	/**
	 * Use the suitably configured DocumentBuilderFactory to provide
	 * a new instance of DocumentBuilder. Remember that DocumentBuilder is not thread-safe!
	 * @return
	 * @since 3.2.0
	 */
	public static DocumentBuilder getNewDocumentBuilder() {
		synchronized (documentBuilderFactory) {
			applyMaxElementDepth(); // @since 17.3.6
			// see https://community.oracle.com/thread/1626108 for inconclusive discussion about whether a pool would be worthwhile 
			try {
				return documentBuilderFactory.newDocumentBuilder();
			} catch (ParserConfigurationException e) {
				// Catch this, since its unlikely to happen 
				log.error(e.getMessage(), e);
				return null;
			}
		}
	}
	
	static {
		// JAXP factories
		
		// javax.xml.transform.TransformerFactory
		instantiateTransformerFactory();
		
		log.debug( System.getProperty("java.vendor") );
		log.debug( System.getProperty("java.version") );

		/* OpenJDK 15 still contains com.sun..xerces.internal!
		 * (Is that true for OpenJ9, GraalVM, Microsoft and Corretto dists as well?)
		 * Prefer Xerces proper, so our sample docx4j properties file 
		 * specifies accordingly for SAXParserFactory and DocumentBuilderFactory.
		 * If you don't have Xerces on your classpath, comment out those property settings.
		 */
		
		// javax.xml.parsers.SAXParserFactory
		String sp = Docx4jProperties.getProperty("javax.xml.parsers.SAXParserFactory");
		if (sp!=null) {
			
			System.setProperty("javax.xml.parsers.SAXParserFactory",sp);
			log.info("setProperty " + sp + " (from docx4j.properties)");
		
		} else if (Docx4jProperties.getProperty("docx4j.javax.xml.parsers.SAXParserFactory.donotset", false)) {
			
			// Since 3.0.0
			// Don't set docx4j.javax.xml.parsers.SAXParserFactory
			log.info("Not setting docx4j.javax.xml.parsers.SAXParserFactory");
			
		} else if ((System.getProperty("java.version").startsWith("1.6")
						&& System.getProperty("java.vendor").startsWith("Sun"))
				|| (System.getProperty("java.vendor").startsWith("Oracle"))
				|| (System.getProperty("java.version").startsWith("1.7")
						&& System.getProperty("java.vendor").startsWith("Jeroen")) // IKVM
				) {

	    	// Crimson fails to parse the HTML XSLT, so use Xerces ..
			// .. this one is available in Java 6.	
			// System.out.println(System.getProperty("java.vendor"));
			// System.out.println(System.getProperty("java.version"));
			
			System.setProperty("javax.xml.parsers.SAXParserFactory", 
					"com.sun.org.apache.xerces.internal.jaxp.SAXParserFactoryImpl");

			log.info("setProperty com.sun.org.apache.xerces.internal.jaxp.SAXParserFactoryImpl");
			
		} else if ("org.apache.xerces.jaxp.SAXParserFactoryImpl"
						.equals(System.getProperty("javax.xml.parsers.SAXParserFactory"))) {
		
					log.info("xerces SAXParserFactory in use");			
			
		} else {
			
			// In this case suggest you add and use Xerces
			//		System.setProperty("javax.xml.parsers.SAXParserFactory",
			//				"org.apache.xerces.jaxp.SAXParserFactoryImpl");
			
			
			log.info("default SAXParserFactory property : " + System.getProperty("javax.xml.parsers.SAXParserFactory" )
					+ "\n Please consider using Xerces.");
		}
		
		log.warn("actual SAXParserFactory: " + SAXParserFactory.newInstance().getClass().getName() );
		// If the above is in a stack trace, 
		// check your javax.xml.parsers.SAXParserFactory setting in docx4j.properties
		// matches your classpath.  For example, you may need to put Xerces on your classpath.		
		
		// Note that we don't restore the value to its original setting (unlike TransformerFactory),
		// since we want to avoid Crimson being used for the life of the application.

		// javax.xml.parsers.DocumentBuilderFactory
		String dbf = Docx4jProperties.getProperty("javax.xml.parsers.DocumentBuilderFactory");
		if (dbf!=null) {
			System.setProperty("javax.xml.parsers.DocumentBuilderFactory",dbf);
			log.info("setProperty " + dbf + " (from docx4j.properties)");
			
		} else if (Docx4jProperties.getProperty("docx4j.javax.xml.parsers.DocumentBuilderFactory.donotset", false)) {
			
			// Since 3.0.0
			// Don't set docx4j.javax.xml.parsers.DocumentBuilderFactory
			log.info("Not setting docx4j.javax.xml.parsers.DocumentBuilderFactory");
			
		} else if ((System.getProperty("java.version").startsWith("1.6")
						&& System.getProperty("java.vendor").startsWith("Sun"))
				|| (System.getProperty("java.vendor").startsWith("Oracle"))
				|| (System.getProperty("java.version").startsWith("1.7")
						&& System.getProperty("java.vendor").startsWith("Jeroen")) // IKVM
				) {
		
			// Crimson doesn't support setTextContent; this.writeDocument also fails.
			// We've already worked around the problem with setTextContent,
			// but rather than do the same for writeDocument,
			// let's just stop using it.

			System.setProperty("javax.xml.parsers.DocumentBuilderFactory", 
					"com.sun.org.apache.xerces.internal.jaxp.DocumentBuilderFactoryImpl");

			log.info("setProperty com.sun.org.apache.xerces.internal.jaxp.DocumentBuilderFactoryImpl");
			
		} else if ("org.apache.xerces.jaxp.DocumentBuilderFactoryImpl"
				.equals(System.getProperty("javax.xml.parsers.DocumentBuilderFactory"))) {
			
			log.info("xerces DocumentBuilderFactory in use");
			
		} else {
			
			log.info("default DocumentBuilderFactory property: " 
					+ System.getProperty("javax.xml.parsers.DocumentBuilderFactory" ) );
			
			// com.sun.org.apache.xerces.internal.jaxp.DocumentBuilderFactoryImpl
			// is ok/better than Xerces in recent Java
		}
		
		documentBuilderFactory = DocumentBuilderFactory.newInstance();
		log.warn("actual DocumentBuilderFactory: " + documentBuilderFactory.getClass().getName());
		documentBuilderFactory.setNamespaceAware(true);
		// Note that we don't restore the value to its original setting (unlike TransformerFactory).
		// Maybe we could, if docx4j always used this documentBuilderFactory.
		try {
			documentBuilderFactory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
		} catch (ParserConfigurationException e) { 
			log.warn(e.getMessage());
			StackTraceElement[] elements = e.getStackTrace();
			if (elements.length>0) log.warn(elements[0].toString());				
		}
		
		try {
			documentBuilderFactory.setXIncludeAware(false);
		} catch (Exception e) { 
			// org.apache.xerces.jaxp.DocumentBuilderFactoryImpl v2.6.2 
			// (which docx4j doesn't use by default) 
			// throws java.lang.UnsupportedOperationException
			// Apparently can be fixed by upgrading to 2.9.1
			log.warn(e.getMessage());
			StackTraceElement[] elements = e.getStackTrace();
			if (elements.length>0) log.warn(elements[0].toString());				
		}
		
		try {
			documentBuilderFactory.setExpandEntityReferences(false);
		} catch (Exception e) { 
			log.warn(e.getMessage());
			StackTraceElement[] elements = e.getStackTrace();
			if (elements.length>0) log.warn(elements[0].toString());				
		}
		
		try {
			documentBuilderFactory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
		} catch (ParserConfigurationException e) { 
			log.warn(e.getMessage());
			StackTraceElement[] elements = e.getStackTrace();
			if (elements.length>0) log.warn(elements[0].toString());				
		}
		try {
			documentBuilderFactory.setFeature("http://xml.org/sax/features/external-general-entities", false);
		} catch (ParserConfigurationException e) { 
			log.warn(e.getMessage());
			StackTraceElement[] elements = e.getStackTrace();
			if (elements.length>0) log.warn(elements[0].toString());				
		}
		try {
			// @since 11.5.6
			documentBuilderFactory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
//
//			// Sets:		
//			//  entityExpansionLimit = 64000  - redundant
//			//  elementAttributeLimit = 1000
//			//  maxOccurLimit = 5000		  - wouldn't be a problem, since doesn't apply where maxOccurs=unbounded
		
		} catch (ParserConfigurationException e) { log.error(e.getMessage(), e); }

		// docx4j's element-depth limit, not Java 25's 100; after secure processing, which resets the limits @since 17.3.6
		applyMaxElementDepth();
		
		// see also https://svn.apache.org/repos/asf/shindig/trunk/java/common/src/main/java/org/apache/shindig/common/xml/XmlUtil.java
		// for how Shindig does it
		
	}
	
	
	
	private static void instantiateTransformerFactory() {
		
		// docx4j requires real Xalan
		// See further docs/JAXP_TransformerFactory_XSLT_notes.txt
		String originalSystemProperty = System.getProperty("javax.xml.transform.TransformerFactory");
				
		try {
			System.setProperty("javax.xml.transform.TransformerFactory",
					TRANSFORMER_FACTORY_PROCESSOR_XALAN);
//					TRANSFORMER_FACTORY_SAXON);
			
			transformerFactory = javax.xml.transform.TransformerFactory
					.newInstance();
			
			// We've got our factory now, so set it back again!
			if (originalSystemProperty == null) {
				System.clearProperty("javax.xml.transform.TransformerFactory");
			} else {
				System.setProperty("javax.xml.transform.TransformerFactory",
						originalSystemProperty);
			}
		} catch (javax.xml.transform.TransformerFactoryConfigurationError e) {
			
			// Provider org.apache.xalan.processor.TransformerFactoryImpl not found
			log.warn("Xalan jar missing from classpath; xslt not supported");
			
			// so try using whatever TransformerFactory is available
			if (originalSystemProperty == null) {
				System.clearProperty("javax.xml.transform.TransformerFactory");
			} else {
				System.setProperty("javax.xml.transform.TransformerFactory",
						originalSystemProperty);
			}
			
			transformerFactory = javax.xml.transform.TransformerFactory
			.newInstance();
		}
		
		LoggingErrorListener errorListener = new LoggingErrorListener(false);
		transformerFactory.setErrorListener(errorListener);
		
	}
	

	/**
	 * If an object is wrapped in a JAXBElement, return the object.
	 * Warning: be careful with this. If you are copying objects
	 * into your document (rather than just reading them), you'll
	 * probably want the object to remain wrapped (JAXB usually wraps them
	 * for a reason; without the wrapper, you'll (probably?) need an 
	 * @XmlRootElement annotation in order to be able to marshall ie save your
	 * document).
	 * 
	 * @param o
	 * @return
	 */
	public static Object unwrap(Object o) {
		
		if (o==null) return null;
		
		if (o instanceof jakarta.xml.bind.JAXBElement) {
			log.debug("Unwrapped " + ((JAXBElement)o).getDeclaredType().getName() );
			log.debug("name: " + ((JAXBElement)o).getName() );
			return ((JAXBElement)o).getValue();
		} else {
			return o;
		}
		
		/*
		 * Interestingly, DocumentSettingsPart (settings.xml) gets unwrapped,
		 * and CTSettings does not have @XmlRootElement, but this does
		 * not cause a problem when it is marshalled.
		 */
	}

//	public static Object unwrap(Object o, Class<?> x) {
//		
//		if (o instanceof x) {
//			
//		}
//		else if (o instanceof jakarta.xml.bind.JAXBElement) {
//			log.debug("Unwrapped " + ((JAXBElement)o).getDeclaredType().getName() );
//			return ((JAXBElement)o).getValue();
//		} else {
//			return o;
//		}
//	}

	
	public static String JAXBElementDebug(jakarta.xml.bind.JAXBElement o)  {
				
		String prefix = null;
		if (o.getName().getNamespaceURI()!=null) {
			try {
				prefix = NamespacePrefixMapperUtils.getPreferredPrefix(o.getName().getNamespaceURI(), null, false);
			} catch (JAXBException e) {
				e.printStackTrace();
			}
		}
		if (prefix!=null) {
			return  prefix + ':' + o.getName().getLocalPart() 
				+ " is a jakarta.xml.bind.JAXBElement; it has declared type " 
				+ o.getDeclaredType().getName(); 
		} else {
			return  o.getName() + " is a jakarta.xml.bind.JAXBElement; it has declared type " 
				+ o.getDeclaredType().getName(); 			
		}
		
	}

	/**
	 * @param list
	 * @param name
	 * @return
	 * @since 3.2.0
	 */
	public static JAXBElement<?> getListItemByQName(List<JAXBElement<?>> list, QName name) {
		
		for(JAXBElement<?> el : list) {
			
			if (el.getName().equals(name)) {
				return el;
			}
		}
		return null;
	}
	

	/** Unmarshal an InputStream as an object in the package org.docx4j.jaxb.document.
	 *  Note: you should ensure you include a namespace declaration for w: and
	 *  any other namespace in the xml string.
	 *  Also, the object you are attempting to unmarshall to might need to
	 *  have an @XmlRootElement annotation for things to work.  */ 
	public static Object unmarshal(InputStream is) throws JAXBException {	
		return unmarshal(is, Context.jc);
	}

	public static Object unmarshal(InputStream is, JAXBContext jc) throws JAXBException {
		
		// Guard against XXE
        XMLInputFactory xif = org.docx4j.utils.XmlParserLimits.apply(XMLInputFactory.newInstance());
        xif.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        xif.setProperty(XMLInputFactory.SUPPORT_DTD, false); // a DTD is merely ignored, its presence doesn't cause an exception
        XMLStreamReader xsr = null;
        try {
			xsr = McBranchSdt.wrap(xif.createXMLStreamReader(is)); // CR-051 section 11.3
		} catch (XMLStreamException e) {
			throw new JAXBException(e);
		}			
		
		Object o = null;
		Unmarshaller u = jc.createUnmarshaller();
		
		JaxbValidationEventHandler eventHandler = new JaxbValidationEventHandler();
//		if (is.markSupported()) {
//			// Only fail hard if we know we can restart
//			eventHandler.setContinue(false);
//		}
		u.setEventHandler(eventHandler);
		// the reader's context records each Choice's and the root's mc bindings (CR-052)
		McBranchSdt.Collector collector = new McBranchSdt.Collector(xsr);
		u.setListener(collector);
		try {
			o = u.unmarshal( xsr );
			McBranchSdt.rebindAll(collector, u);
			return o;
		} catch (UnmarshalException ue) {
			
			if (isEntityError(ue)) {
				
				/*
					Caused by: javax.xml.stream.XMLStreamException: ParseError at [row,col]:[10,19]
					Message: The entity "xxe" was referenced, but not declared.
						at com.sun.org.apache.xerces.internal.impl.XMLStreamReaderImpl.next(Unknown Source)
						at com.sun.xml.internal.bind.v2.runtime.unmarshaller.StAXStreamConnector.bridge(Unknown Source)
					 */
				log.error(ue.getMessage(), ue);
				throw ue;
			}
			
			if (is.markSupported() ) {
				// When reading from zip, we use a ByteArrayInputStream,
				// which does support this.
			
				log.info("encountered unexpected content; pre-processing");
				eventHandler.setContinue(true);
									
				try {
					final Templates mcPreprocessorXslt = JaxbValidationEventHandler.getMcPreprocessor();
					is.reset();
					final JAXBContext context = jc;
					final JaxbValidationEventHandler handler = eventHandler;
					final XMLInputFactory readers = xif;
					// on this thread while the content, counted as it is read, is nested no deeper than a threshold;
					// content which proves deeper is read again, and transformed on a thread with stack for it
					return org.docx4j.utils.DeepStack.fromStream("mc-preprocessor", is,
							new org.docx4j.utils.DeepStack.Readers() {
								@Override
								public XMLStreamReader open(InputStream stream) throws Exception {
									// StreamSource(is) is vulnerable to XXE, so use StAXSource
									return readers.createXMLStreamReader(stream);
								}
							},
							new org.docx4j.utils.DeepStack.StreamWork<Object>() {
								@Override
								public Object from(XMLStreamReader reader) throws Exception {
									// straight into JAXB (a DOM unmarshal in continue mode trips the RI on a repaired nesting),
									// each w:sdt directly in a branch renamed on the way (CR-051 section 11.3)
									Unmarshaller retry = McBranchSdt.unmarshaller(context);
									retry.setEventHandler(handler);
									JAXBResult result = new JAXBResult(retry);
									javax.xml.transform.sax.SAXResult sink = new javax.xml.transform.sax.SAXResult(McBranchSdt.wrap(result.getHandler()));
									XmlUtils.transform(new StAXSource(reader), mcPreprocessorXslt, null, sink);
									Object made = result.getResult();
									McBranchSdt.rebindAll((McBranchSdt.Collector) retry.getListener(), retry);
									return made;
								}
							});
				} catch (Exception e) {
					throw new JAXBException("Preprocessing exception", e);
				}
										
			} else {
				log.error(ue.getMessage(), ue);
				log.error(".. and mark not supported");
				throw ue;
			}
		}

	}			
	
	
	
	/** Unmarshal a String as an object in the package org.docx4j.jaxb.document.
	 *  Note: you should ensure you include a namespace declaration for w: and
	 *  any other namespace in the xml string.
	 *  Also, the object you are attempting to unmarshall to might need to
	 *  have an @XmlRootElement annotation for things to work.  */ 
	public static Object unmarshalString(String str) throws JAXBException {		
		return unmarshalString(str, Context.jc);
	}
	
	public static Object unmarshalString(String str, JAXBContext jc, Class declaredType) throws JAXBException {		
		Unmarshaller u = jc.createUnmarshaller();						
		u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
		// StreamSource(Reader reader) is vulnerable to XXE
//		Object o = u.unmarshal( new javax.xml.transform.stream.StreamSource(new java.io.StringReader(str)),
//				declaredType);
		
		Object o;
		try {
			DocumentBuilder db = XmlUtils.getNewDocumentBuilder();
			try (InputStream is = IOUtils.toInputStream(str, "UTF-8")) {
				Document document = db.parse(is);
				McBranchSdt.rename(document); // CR-051 section 11.3
				McBranchSdt.Collector collector = new McBranchSdt.Collector();
				u.setListener(collector);
				o = u.unmarshal( document, declaredType );
				McSourceBindings.recordFromDom(o, document.getDocumentElement(), collector.takeChoices()); // CR-052, before the rebind binds the controls' own
				McBranchSdt.rebindAll(collector, u);
			}
		} catch (Exception e) {
			throw new JAXBException(e);
		}
		
		if (o instanceof JAXBElement) {
			return ((JAXBElement)o).getValue();
		} else {
			return o;
		}
	}
	

	public static Object unmarshalString(String str, JAXBContext jc) throws JAXBException {
		if (log.isDebugEnabled()) {
			log.debug("Unmarshalling '" + str + "'");
//			log.debug("using context '" + jc.getClass().getName() + "'"); // which JAXB implementation?
		}
		// Uncomment the following if you are being screwed by a byte order marker
		str = str.trim().replaceFirst("^([\\W]+)<","<");
		Unmarshaller u = jc.createUnmarshaller();						
		
		JaxbValidationEventHandler eventHandler = new JaxbValidationEventHandler();
		u.setEventHandler(eventHandler);
		McBranchSdt.Collector collector = new McBranchSdt.Collector();
		u.setListener(collector);
		Document document=null; 
		try {
			
			// StreamSource(Reader reader) is vulnerable to XXE
			// so use a dom doc instead.  
			// Here it has come from a string, so it hopefully isn't huge.
			// And at least we can re-use it in the McPreprocessor case
			// (compare XMLStreamReader, which we'd have to recreate 
			//  xif.createXMLStreamReader(is) )
			
			DocumentBuilder db = XmlUtils.getNewDocumentBuilder();
			try (InputStream is = IOUtils.toInputStream(str, "UTF-8")) {
				document = db.parse(is);
			}
			McBranchSdt.rename(document); // CR-051 section 11.3
			Object o = u.unmarshal( document );
			// what the DOM declares for the root's and each Choice's mc prefixes (CR-052, D5), before
			// the rebind binds the controls in branches, whose Choices are recorded as each is bound
			McSourceBindings.recordFromDom(o, document.getDocumentElement(), collector.takeChoices());
			McBranchSdt.rebindAll(collector, u);
			return o;
			
		} catch (IOException e) {
			throw new UnmarshalException(e);

		} catch (NumberFormatException ue) {
			// invoke mc-preprocessor
			return handleUnmarshalException(jc, eventHandler, document, ue);
			
		} catch (UnmarshalException ue) {
			
			return handleUnmarshalException(jc, eventHandler, document, ue);
										
		} catch (SAXException e) {
			
			throw new UnmarshalException(e);
		}		
	}

	/**
	 * True where an unmarshal failed because the parser refused an entity (one undeclared or external: the XXE case),
	 * which reading the part again through the preprocessor cannot mend. JAXB's own report of content it has no model
	 * for is not one, though its message can name an entity: an element it does not expect inside {@code w:sdtPr}
	 * lists {@code w14:entityPicker} among the expected ones, and taking that for an entity error left the part
	 * unread instead of preprocessed (an {@code mc:Ignorable} extension element in a content control's properties,
	 * open-agreements/docx-platform-tests 2026-11-03). The parser's errors come linked as an
	 * {@link XMLStreamException} (StAX) or a {@link org.xml.sax.SAXParseException}; JAXB's reports as its
	 * {@code com.sun.istack.SAXParseException2}.
	 *
	 * @since 17.3.6
	 */
	public static boolean isEntityError(UnmarshalException ue) {
		Throwable linked = ue.getLinkedException();
		if (linked == null || linked.getMessage() == null || !linked.getMessage().contains("entity")) return false;
		if (linked.getClass().getName().equals("com.sun.istack.SAXParseException2")) return false; // JAXB's report
		return linked instanceof XMLStreamException || linked instanceof org.xml.sax.SAXParseException;
	}

	public static Object handleUnmarshalException(JAXBContext jc, JaxbValidationEventHandler eventHandler,
			Document document, Exception ue) throws UnmarshalException, JAXBException {
		// Old code
		if (ue instanceof UnmarshalException && isEntityError((UnmarshalException)ue)) {
			
			/*
				Caused by: javax.xml.stream.XMLStreamException: ParseError at [row,col]:[10,19]
				Message: The entity "xxe" was referenced, but not declared.
					at com.sun.org.apache.xerces.internal.impl.XMLStreamReaderImpl.next(Unknown Source)
					at com.sun.xml.internal.bind.v2.runtime.unmarshaller.StAXStreamConnector.bridge(Unknown Source)
					
				Note: com.sun.xml.bind.v2.runtime.unmarshaller.UnmarshallerImpl.unmarshal0 doesn't configure
				com.sun.org.apache.xerces.internal.parsers not to read DTD,
				so SAXParseException will only occur if an entity is not declared.
				 
				 */
			if (ue.getMessage()==null) {
				log.error("entity parse exception", ue);					
			} else {
				log.error(ue.getMessage(), ue);
			}
			throw (UnmarshalException)ue;
		}
		
		log.info("encountered unexpected content; pre-processing");
		eventHandler.setContinue(true);
							
		try {
			Templates mcPreprocessorXslt = JaxbValidationEventHandler.getMcPreprocessor();
			Unmarshaller retry = McBranchSdt.unmarshaller(jc);
			retry.setEventHandler(eventHandler);
			JAXBResult result = new JAXBResult(retry);
			// straight into JAXB, each w:sdt directly in a branch renamed on the way (CR-051 section 11.3)
			org.docx4j.utils.DeepStack.transform(
					document,
					mcPreprocessorXslt, null, new javax.xml.transform.sax.SAXResult(McBranchSdt.wrap(result.getHandler())));
			Object o = result.getResult();
			McBranchSdt.rebindAll((McBranchSdt.Collector) retry.getListener(), retry);
			return o;	
		} catch (Exception e) {
			throw new JAXBException("Preprocessing exception", e);
		}
	}

	/**
	 * Unmarshal a node using Context.jc, WITHOUT fallback to pre-processing in case of failure.
	 * @param n
	 * @return
	 * @throws JAXBException
	 */
	public static Object unmarshal(Node n) throws JAXBException {
			
		Unmarshaller u = Context.jc.createUnmarshaller();		
		
		JaxbValidationEventHandler veh = new org.docx4j.jaxb.JaxbValidationEventHandler();
		veh.setContinue(true);
		
		u.setEventHandler(veh);
		// the caller's DOM: each w:sdt directly in a branch renamed for the unmarshal and put back after it (CR-051 section 11.3)
		McBranchSdt.Collector collector = new McBranchSdt.Collector();
		u.setListener(collector);
		java.util.List<org.w3c.dom.Element> renamed = McBranchSdt.rename(n);
		try {
			Object o = u.unmarshal( n );
			McSourceBindings.recordFromDom(o, elementOf(n), collector.takeChoices()); // CR-052, before the rebind
			McBranchSdt.rebindAll(collector, u);
			return o;
		} finally {
			McBranchSdt.restore(renamed);
		}
	}

	
	public static Object unmarshal(Node n, JAXBContext jc, Class declaredType) throws JAXBException {
		
		// THIS DOESN"T WORK PROPERLY WITH 1.6.0.03 JAXB RI
		// (at least with CTTextParagraphProperties in 
		//  a Xalan org.apache.xml.dtm.ref.DTMNodeProxy)
		// but converting the Node to a String and
		// unmarshalling that is fine!
		
		Unmarshaller u = jc.createUnmarshaller();					
		u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
		McBranchSdt.Collector collector = new McBranchSdt.Collector();
		u.setListener(collector);
		java.util.List<org.w3c.dom.Element> renamed = McBranchSdt.rename(n); // CR-051 section 11.3
		Object o;
		try {
			o = u.unmarshal(n, declaredType);
			McSourceBindings.recordFromDom(o, elementOf(n), collector.takeChoices()); // CR-052, before the rebind
			McBranchSdt.rebindAll(collector, u);
		} finally {
			McBranchSdt.restore(renamed);
		}
		if ( o instanceof jakarta.xml.bind.JAXBElement) {
			return ((JAXBElement)o).getValue();
		} else {
			return o;
		}
	}
	
	/** The element a DOM unmarshal read: the node itself, or a document's element. */
	private static org.w3c.dom.Element elementOf(Node n) {
		if (n instanceof org.w3c.dom.Document) return ((org.w3c.dom.Document) n).getDocumentElement();
		if (n instanceof org.w3c.dom.Element) return (org.w3c.dom.Element) n;
		return null;
	}

    /**
	 * Give a string of wml containing ${key1}, ${key2}, return a suitable
	 * object.  
	 * 
	 * @param wmlTemplateString
	 * @param mappings
	 * @return
	 * @see JaxbXmlPart.variableReplace which can invoke this more efficiently
	 */
	public static Object unmarshallFromTemplate(String wmlTemplateString, 
			java.util.Map<String, ?> mappings) throws JAXBException {
	    return unmarshallFromTemplate(wmlTemplateString, mappings, Context.jc);
	 }
	
	public static Object unmarshallFromTemplate(String wmlTemplateString, 
			java.util.Map<String, ?> mappings, JAXBContext jc) throws JAXBException {
	    String wmlString = replace(wmlTemplateString, new StringBuilder(), mappings).toString();
	    log.debug("Results of substitution: " + wmlString);
	    return unmarshalString(wmlString, jc);
	 }
	
	public static Object unmarshallFromTemplate(String wmlTemplateString, 
			java.util.Map<String, ?> mappings, JAXBContext jc, Class<?> declaredType) throws JAXBException {
	      String wmlString = replace(wmlTemplateString, new StringBuilder(), mappings).toString();
	      return unmarshalString(wmlString, jc, declaredType);
	   }
	
	
	/**
	 * Escape a string for use as an XML attribute value (or text) in a template given to
	 * {@link #unmarshallFromTemplate(String, java.util.Map)}: {@code &}, {@code <}, {@code >},
	 * {@code "} and {@code '} become character references, and the characters XML 1.0 does not
	 * allow (control characters other than tab, LF and CR; U+FFFE and U+FFFF; unpaired
	 * surrogates) are dropped. Template substitution is textual, so a value from outside
	 * (a user's alt text, a filename) must go through this or it alters the markup (CR-057).
	 *
	 * @param value any text, or null
	 * @return the escaped text; "" for null
	 * @since 17.3.5
	 */
	public static String escapeForTemplate(String value) {
		if (value == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder(value.length() + 16);
		int i = 0;
		int n = value.length();
		while (i < n) {
			int cp = value.codePointAt(i);
			i += Character.charCount(cp);
			switch (cp) {
			case '&':  sb.append("&amp;");  break;
			case '<':  sb.append("&lt;");   break;
			case '>':  sb.append("&gt;");   break;
			case '"':  sb.append("&quot;"); break;
			case '\'': sb.append("&#39;");  break;
			default:
				boolean legal = cp == 0x9 || cp == 0xA || cp == 0xD
						|| (cp >= 0x20 && cp <= 0xD7FF)
						|| (cp >= 0xE000 && cp <= 0xFFFD)
						|| (cp >= 0x10000 && cp <= 0x10FFFF);
				if (legal) {
					sb.appendCodePoint(cp);
				}
			}
		}
		return sb.toString();
	}

	 private static StringBuilder replace(String wmlTemplateString, StringBuilder strB,
	                                     java.util.Map<String, ?> mappings) {
		int offset = 0;
		while (true) {

			int startKey = wmlTemplateString.indexOf("${", offset);
			if (startKey == -1)
				return strB.append(wmlTemplateString.substring(offset));
			else {
				strB.append(wmlTemplateString.substring(offset, startKey));
				int keyEnd = wmlTemplateString.indexOf('}', startKey);
				if (keyEnd == -1) {
					// a ${ with no } after it is text, not a key (since 17.3.5; it threw StringIndexOutOfBoundsException)
					return strB.append(wmlTemplateString.substring(startKey));
				}
				String key = wmlTemplateString.substring(startKey + 2, keyEnd);
				Object val = mappings.get(key);
				if (val == null) {
					log.warn("Invalid key '" + key + "' or key not mapped to a value");
					strB.append(key);
				} else {
					strB.append(val.toString());
				}
				offset = keyEnd + 1;
			}
		}
	}

	/**
	 * Marshal this object to a String, pretty printed, and without an XML declaration.
	 * Useful for debugging.
	 * 
	 * @param o
	 * @return
	 * @since 3.0.1
	 */
	public static String marshaltoString(Object o ) {

		JAXBContext jc = Context.jc;
		return marshaltoString(o, true, true, jc );
	}

	/**
	 * Use the specified JAXBContext to marshal this object to a String, pretty printed, and without an XML declaration.
	 * Useful for debugging.
	 * 
	 * @param o
	 * @return
	 * @since 3.0.1
	 */
	public static String marshaltoString(Object o, JAXBContext jc ) {

		return marshaltoString(o, true, true, jc );
	}
		
	/** Marshal to a String */ 
	@Deprecated
	public static String marshaltoString(Object o, boolean suppressDeclaration ) {

		JAXBContext jc = Context.jc;
		return marshaltoString(o, suppressDeclaration, false, jc );
	}

	/** Marshal to a String */ 
	@Deprecated
	public static String marshaltoString(Object o, boolean suppressDeclaration, JAXBContext jc ) {

		return marshaltoString(o, suppressDeclaration, false, jc );
	}
	
	/** Marshal to a String */ 
	public static String marshaltoString(Object o, boolean suppressDeclaration, boolean prettyprint ) {

		JAXBContext jc = Context.jc;
		return marshaltoString(o, suppressDeclaration, prettyprint, jc );
	}
	
	/**
	 * The one marshal behind {@code marshaltoString}, {@code marshaltoInputStream} and
	 * {@code marshaltoW3CDomDocument} (CR-052): the prefixes the tree's {@code mc} attributes name
	 * are placed from the tree ({@link McDeclarations#plan}), the root's through the prefix mapper
	 * as before (its Ignorable value, set here in place of {@link #setMcIgnorable}; the caller
	 * restores what it found), a Choice's own on the Choice through an {@code XMLStreamWriter}
	 * where one is needed.
	 *
	 * @param o the object (what the plan reads)
	 * @param root what is marshalled: {@code o}, or a {@code JAXBElement} wrapping it
	 * @param target a {@link Writer}, an {@link OutputStream} or a DOM {@link Node}
	 * @return the plan, whose {@link McDeclarations.Plan#allPrefixes()} a canonicalizer keeps
	 */
	private static McDeclarations.Plan marshal(Marshaller m, Object o, Object root, String mcChoiceNamespace,
			McIgnorableNamespaceDeclarator declarator, boolean prettyprint, Object target) throws Exception {
		McDeclarations.Plan plan = McDeclarations.plan(o, mcChoiceNamespace);
		declarator.setMcIgnorable(plan.tablePrefixes());
		Map<String, String> previousPairs = McDeclarations.installRootPairs(plan.rootPairs());
		try {
			if (plan.declaresOnChoices()) {
				if (target instanceof Writer) McDeclarations.marshal(m, root, plan, (Writer) target, prettyprint, false, false);
				else if (target instanceof OutputStream) McDeclarations.marshal(m, root, plan, (OutputStream) target, prettyprint, false, false);
				else McDeclarations.marshal(m, root, plan, (Node) target, prettyprint, false, false);
			} else if (target instanceof Writer) {
				m.marshal(root, (Writer) target);
			} else if (target instanceof OutputStream) {
				m.marshal(root, (OutputStream) target);
			} else {
				m.marshal(root, (Node) target);
			}
		} finally {
			McDeclarations.restoreRootPairs(previousPairs);
		}
		return plan;
	}
	
	/** Removes superflouous namespaces.
	 * 
	 * It makes things neater, at the cost of some extra processing.
	 *  
	 * @throws InvalidCanonicalizerException 
	 * @throws CanonicalizationException 
	 */
	public static byte[] trimNamespaces(org.w3c.dom.Document doc, String ignorables) throws InvalidCanonicalizerException, CanonicalizationException {
		
    		// Example of what to do for a namespace not known to JAXB
    		//doc.getDocumentElement().setAttributeNS("http://www.w3.org/2000/xmlns/" ,
    		//		"xmlns:wp14", "http://schemas.microsoft.com/office/word/2010/wordprocessingDrawing");
    		
    		log.debug("Input to Canonicalizer: " + XmlUtils.w3CDomNodeToString(doc));
    		
    		Init.init();
    		Canonicalizer c = Canonicalizer.getInstance(CanonicalizationMethod.EXCLUSIVE);
    		return  c.canonicalizeSubtree(doc, ignorables == null ? "" : ignorables);

	}
	

	/** Marshal to a String */ 
	public static String marshaltoString(Object o, boolean suppressDeclaration, boolean prettyprint, 
			JAXBContext jc ) {

		return marshaltoString(o, suppressDeclaration, prettyprint, jc, null);
	}
	
	/** Marshal to a String, declaring mcChoiceNamespace 	 
	 * @since 8.3.2
	 */ 
	public static String marshaltoString(Object o, boolean suppressDeclaration, boolean prettyprint, 
			JAXBContext jc, String mcChoiceNamespace ) {
				
		/* http://weblogs.java.net/blog/kohsuke/archive/2005/10/101_ways_to_mar.html
		 * 
		 * If you are writing to a file, a socket, or memory, then you should use
		 * the version that takes OutputStream. Unless you change the target 
		 * encoding to something else (default is UTF-8), there's a special 
		 * marshaller codepath for OutputStream, which makes it run really fast.
		 * You also don't have to use BufferedOutputStream, since the JAXB RI 
		 * does the adequate buffering.
		 * 
		 * You can also write to Writer, but in this case you'll be responsible 
		 * for encoding characters, so in general you need to be careful. If 
		 * you want to marshal XML into an encoding other than UTF-8, it's best
		 *  to use the JAXB_ENCODING property and then write to OutputStream, 
		 *  as it escapes characters to things like &#x1824; correctly. 
		 */
		
		if(o==null) {
			return null;			
		}
		
		McIgnorableNamespaceDeclarator declarator = null;
		String previous = null;
		try {			
			Marshaller m=jc.createMarshaller();
			NamespacePrefixMapperUtils.setProperty(m, 
					NamespacePrefixMapperUtils.getPrefixMapper());	
			declarator = (McIgnorableNamespaceDeclarator)NamespacePrefixMapperUtils.getPrefixMapper();
			previous = declarator.getMcIgnorable(); // put back in the finally (CR-049)
			
			if (prettyprint) {
				m.setProperty("jaxb.formatted.output", true);
			}
			
			/* Fix for:
			 * 		<t tstamp='1198193417585' snum='1' op='update'>
			 * ~~~~~~~>	<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
			 * 				<ns1:sdt xmlns:ns1="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
			 * 					<ns1:sdtPr><ns1:id ns1:val="1814108031"/><ns1:tag ns1:val="1"/></ns1:sdtPr><ns1:sdtContent><ns1:p><ns1:r><ns1:t>Lookin</ns1:t></ns1:r><ns1:r><ns1:t> pretty</ns1:t></ns1:r></ns1:p></ns1:sdtContent></ns1:sdt></t>
			 */
			
			/* http://weblogs.java.net/blog/kohsuke/archive/2005/10/101_ways_to_mar.html
			 * 
			 * JAXB_FRAGMENT prevents the marshaller from producing an XML declaration, 
			 * so the above works just fine. The downside of this approach is that if 
			 * the ancestor elements declare the namespaces, JAXB won't be able to take 
			 * advantage of them.
			 */
			
			if (suppressDeclaration) {
				m.setProperty(Marshaller.JAXB_FRAGMENT,true);
			}			
			
			if (Docx4jProperties.getProperty("docx4j.jaxb.marshal.canonicalize", false)) {
				
				org.w3c.dom.Document doc = marshaltoW3CDomDocument( o,  jc, mcChoiceNamespace); // the Choice prefixes too (CR-049)
				byte[] bytes = trimNamespaces(doc, McDeclarations.plan(o, mcChoiceNamespace).allPrefixes());
				
				return new String(bytes, "UTF-8"); 
				
			} else {
				StringWriter sWriter = new StringWriter();
				marshal(m, o, o, mcChoiceNamespace, declarator, prettyprint, sWriter); // CR-052
				return sWriter.toString();
			}
			
/*          Alternative implementation
 
			java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();			
			marshaller.marshal(o, out);			
		    byte[] bytes = out.toByteArray();
		    return new String(bytes);
 */	
			
		} catch (Exception e) {
                    throw new RuntimeException(e);
		} finally {
			if (declarator!=null) declarator.setMcIgnorable(previous);
		}
	}

	
	/** Marshal to a String, for object
	 *  missing an @XmlRootElement annotation
	 */
	public static String marshaltoString(Object o, boolean suppressDeclaration, boolean prettyprint,
			JAXBContext jc,
			String uri, String local, Class declaredType) {
		return 	marshaltoString(o,  suppressDeclaration,  prettyprint, jc, uri, local, declaredType, null);
	}
	
	/** Marshal to a String, for object
	 *  missing an @XmlRootElement annotation, declaring mcChoiceNamespace  
	 *  @since 8.3.2
	 */
	public static String marshaltoString(Object o, boolean suppressDeclaration, boolean prettyprint,
			JAXBContext jc,
			String uri, String local, Class declaredType, String mcChoiceNamespace ) {
		// TODO - refactor this.
		McIgnorableNamespaceDeclarator declarator = null;
		String previous = null;
		try {

			Marshaller m = jc.createMarshaller();
			NamespacePrefixMapperUtils.setProperty(m, 
					NamespacePrefixMapperUtils.getPrefixMapper());	
			declarator = (McIgnorableNamespaceDeclarator)NamespacePrefixMapperUtils.getPrefixMapper();
			previous = declarator.getMcIgnorable(); // put back in the finally (CR-049)
			
			if (prettyprint) {
				m.setProperty("jaxb.formatted.output", true);
			}
			
			if (suppressDeclaration) {
				m.setProperty(Marshaller.JAXB_FRAGMENT,true);
			}			
			
			if (Docx4jProperties.getProperty("docx4j.jaxb.marshal.canonicalize", false)) {
				
				org.w3c.dom.Document doc = marshaltoW3CDomDocument( o,  jc, uri, local, declaredType, mcChoiceNamespace); // the Choice prefixes too (CR-049)
				byte[] bytes = trimNamespaces(doc, McDeclarations.plan(o, mcChoiceNamespace).allPrefixes());
				
				return new String(bytes, "UTF-8"); 
				
			} else {
			
				StringWriter sWriter = new StringWriter();
	
				marshal(m, o, new JAXBElement(new QName(uri,local), declaredType, o ),
						mcChoiceNamespace, declarator, prettyprint, sWriter); // CR-052
	
				return sWriter.toString();
			}
			
		} catch (Exception e) {
                    throw new RuntimeException(e);
		} finally {
			if (declarator!=null) declarator.setMcIgnorable(previous);
		} 
	}
	

	/** marshaltoInputStream, declaring mcChoiceNamespace
	 */
	public static java.io.InputStream marshaltoInputStream(Object o, boolean suppressDeclaration, JAXBContext jc ) {
		return marshaltoInputStream(o, suppressDeclaration, jc, null );
	}
	
	/** marshaltoInputStream, declaring mcChoiceNamespace
	 *   @since 8.3.2
	 */
	public static java.io.InputStream marshaltoInputStream(Object o, boolean suppressDeclaration, JAXBContext jc,
			String mcChoiceNamespace ) {
		
		/* http://weblogs.java.net/blog/kohsuke/archive/2005/10/101_ways_to_mar.html
		 * 
		 * If you are writing to a file, a socket, or memory, then you should use
		 * the version that takes OutputStream. Unless you change the target 
		 * encoding to something else (default is UTF-8), there's a special 
		 * marshaller codepath for OutputStream, which makes it run really fast.
		 * You also don't have to use BufferedOutputStream, since the JAXB RI 
		 * does the adequate buffering.
		 * 
		 */
		
		McIgnorableNamespaceDeclarator declarator = null;
		String previous = null;
		try {			
			Marshaller m=jc.createMarshaller();
			NamespacePrefixMapperUtils.setProperty(m, 
					NamespacePrefixMapperUtils.getPrefixMapper());
			declarator = (McIgnorableNamespaceDeclarator)NamespacePrefixMapperUtils.getPrefixMapper();
			previous = declarator.getMcIgnorable(); // put back in the finally (CR-049)
						
			if (suppressDeclaration) {
				m.setProperty(Marshaller.JAXB_FRAGMENT,true);
			}
			
			ByteArrayOutputStream os = new ByteArrayOutputStream();
			McDeclarations.Plan plan = marshal(m, o, o, mcChoiceNamespace, declarator, false, os); // CR-052

			if (Docx4jProperties.getProperty("docx4j.jaxb.marshal.canonicalize", false)) {

				org.w3c.dom.Document doc = marshaltoW3CDomDocument( o,  jc, mcChoiceNamespace); // the Choice prefixes too (CR-049)
				byte[] bytes = trimNamespaces(doc, plan.allPrefixes());
				return new java.io.ByteArrayInputStream(bytes);
				
			} else {
				// Now copy from the outputstream to inputstream
				// See http://ostermiller.org/convert_java_outputstream_inputstream.html
				
				return new java.io.ByteArrayInputStream(os.toByteArray());
			}
			
		} catch (Exception e) {
			throw new RuntimeException(e);
		} finally {
			if (declarator!=null) declarator.setMcIgnorable(previous);
		}
	}

	
	
	/** Marshal to a W3C document */ 
	public static org.w3c.dom.Document marshaltoW3CDomDocument(Object o) {

		return marshaltoW3CDomDocument(o, Context.jc, null);
	}

	/** Marshal to a W3C document, declaring mcChoiceNamespace 
	 */
	public static org.w3c.dom.Document marshaltoW3CDomDocument(Object o, JAXBContext jc) {
		return 	marshaltoW3CDomDocument(o, jc, null);

	}
	
	/** Marshal to a W3C document, declaring mcChoiceNamespace 
	 *  @since 8.3.2
	 */
	public static org.w3c.dom.Document marshaltoW3CDomDocument(Object o, JAXBContext jc, String mcChoiceNamespace) {
		return marshaltoW3CDomDocument(o, jc, mcChoiceNamespace, (Marshaller.Listener) null);
	}

	/**
	 * Marshal to a W3C document, the marshaller told of each object by this listener as well (which may stop the
	 * marshal by throwing: a count of the nesting, {@link org.docx4j.utils.DeepStack.Depth#marshalListener()}).
	 * What the listener throws is the cause of the RuntimeException this throws.
	 *
	 * @param listener null for none
	 * @since 17.3.8
	 */
	public static org.w3c.dom.Document marshaltoW3CDomDocument(Object o, JAXBContext jc, String mcChoiceNamespace,
			Marshaller.Listener listener) {
		// TODO - refactor this.
		McIgnorableNamespaceDeclarator declarator = null;
		String previous = null;
		try {

			Marshaller marshaller = jc.createMarshaller();
			if (listener != null) marshaller.setListener(listener);

			NamespacePrefixMapperUtils.setProperty(marshaller, 
					NamespacePrefixMapperUtils.getPrefixMapper());	
			declarator = (McIgnorableNamespaceDeclarator)NamespacePrefixMapperUtils.getPrefixMapper();
			previous = declarator.getMcIgnorable(); // put back in the finally (CR-049)
			
			org.w3c.dom.Document doc = XmlUtils.getNewDocumentBuilder().newDocument();
			McDeclarations.Plan plan = marshal(marshaller, o, o, mcChoiceNamespace, declarator, false, doc); // CR-052

			if (Docx4jProperties.getProperty("docx4j.jaxb.marshal.canonicalize", false)) {

				byte[] bytes = trimNamespaces(doc, plan.allPrefixes());
				
				//log.debug(new String(bytes, "UTF-8"));
				/*MOXy issue where it looks like trimNamespaces drops w namespace!
				 * 
					DEBUG org.docx4j.XmlUtils .trimNamespaces line 700 - Input to Canonicalizer: <w:abstractNumId xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" w:val="0"/>
					DEBUG org.docx4j.XmlUtils .marshaltoW3CDomDocument line 903 - <w:abstractNumId w:val="0"></w:abstractNumId>
					[Fatal Error] :1:28: The prefix "w" for element "w:abstractNumId" is not bound.	
					
					where in fact the real problem is a missing @XmlRootElement annotation on the parent node
					
						<w:num xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" w:numId="1"><w:abstractNumId w:val="0"></w:abstractNumId></w:num>					
					
					which Sun/Oracle reports.  Once fixed, MOXy is happy as well.
				*/
				DocumentBuilder builder = XmlUtils.getDocumentBuilderFactory().newDocumentBuilder();
				return builder.parse(new ByteArrayInputStream(bytes));
				
			} else {

				return doc;
			}
		} catch (Exception e) {
		    throw new RuntimeException(e);
		} finally {
			if (declarator!=null) declarator.setMcIgnorable(previous);
		}
	}

	/** Marshal to a W3C document, for object
	 *  missing an @XmlRootElement annotation.  */
	public static org.w3c.dom.Document marshaltoW3CDomDocument(Object o, JAXBContext jc,
			String uri, String local, Class declaredType) {

		return marshaltoW3CDomDocument(o, jc, uri, local, declaredType, null);
	}
	
	/** Marshal to a W3C document, for object
	 *  missing an @XmlRootElement annotation, declaring mcChoiceNamespace  
	 *  @since 8.3.2
	 */
	public static org.w3c.dom.Document marshaltoW3CDomDocument(Object o, JAXBContext jc,
			String uri, String local, Class declaredType, String mcChoiceNamespace) {
		// TODO - refactor this.
		McIgnorableNamespaceDeclarator declarator = null;
		String previous = null;
		try {

			Marshaller marshaller = jc.createMarshaller();

			NamespacePrefixMapperUtils.setProperty(marshaller, 
					NamespacePrefixMapperUtils.getPrefixMapper());			
			declarator = (McIgnorableNamespaceDeclarator)NamespacePrefixMapperUtils.getPrefixMapper();
			previous = declarator.getMcIgnorable(); // put back in the finally (CR-049)

			org.w3c.dom.Document doc = XmlUtils.getNewDocumentBuilder().newDocument();
			// See http://weblogs.java.net/blog/kohsuke/archive/2006/03/why_does_jaxb_p.html
			McDeclarations.Plan plan = marshal(marshaller, o, new JAXBElement(new QName(uri,local), declaredType, o ),
					mcChoiceNamespace, declarator, false, doc); // CR-052

			
			if (Docx4jProperties.getProperty("docx4j.jaxb.marshal.canonicalize", false)) {

				byte[] bytes = trimNamespaces(doc, plan.allPrefixes());
				
				DocumentBuilder builder = XmlUtils.getDocumentBuilderFactory().newDocumentBuilder();
				return builder.parse(new ByteArrayInputStream(bytes));
				
			} else {

				return doc;
			}

		} catch (Exception e) {
		    throw new RuntimeException(e);
		} finally {
			if (declarator!=null) declarator.setMcIgnorable(previous);
		}
	}
	
	
	/** Clone this JAXB object, using default JAXBContext. */ 
	public static <T> T deepCopy(T value) {		
		return deepCopy(value, Context.jc);		
	}
	
	/** Clone this JAXB object
	 * @param value
	 * @param jc
	 * @return
	 */
	public static <T> T deepCopy(T value, JAXBContext jc) {

		if (Docx4jProperties.getProperty("docx4j.XmlUtils.deepCopy.classic", false)) {
			return deepCopyClassic(value, jc);
		} else {
			return deepCopyFast(value);
		}
		
		
	}
	
	/** Clone this JAXB object
	 * @param value
	 * @param jc
	 * @return
	 */
	public static <T> T deepCopyClassic(T value, JAXBContext jc) {
		
		if (value==null) {
			throw new IllegalArgumentException("Can't clone a null argument");
		}
		if (jc==null) {
			throw new IllegalArgumentException("Can't determine JAXBContext for " + value.getClass().getName());
		}

        JAXBElement<T> elem; 
		
		try {
			
			if (value instanceof JAXBElement<?>) {
	
				Object wrapped = ((JAXBElement)value).getValue();
				QName qname = ((JAXBElement)value).getName();
				
	            @SuppressWarnings("unchecked")
	            Class clazz = wrapped.getClass();
	            JAXBElement contentObject = new JAXBElement(
	            		qname,
	            		clazz, wrapped);
	            JAXBSource source = new JAXBSource(jc, contentObject);
	            elem = jc.createUnmarshaller().unmarshal(source, clazz);				
				
			} else {
				
				// Usual case
			
	            @SuppressWarnings("unchecked")
	            Class<T> clazz = (Class<T>) value.getClass();
	            JAXBElement<T> contentObject = new JAXBElement<T>(new QName(clazz.getSimpleName()), clazz, value);
	            JAXBSource source = new JAXBSource(jc, contentObject);
	            elem = jc.createUnmarshaller().unmarshal(source, clazz);
			}
			
			/*
			 * Losing content here?
			 * 
			 * First, make absolutely sure that what you have is valid.
			 * 
			 * For example, Word 2010 is happy to open w:p/w:pict
			 * (as opposed to w:p/w:r/w:pict).
			 * docx4j is happy to marshall w:p/w:pict, but not unmarshall it,
			 * so that content would get dropped here.
			 */

			T res;
			if (value instanceof JAXBElement<?>) {
				@SuppressWarnings("unchecked")
				T resT = (T) elem;
				res = resT;
			} else {
				@SuppressWarnings("unchecked")
				T resT = (T) elem.getValue();
				res = resT;
			}
//			log.info("deep copy success!");
			return res;
		} catch (JAXBException ex) {
			throw new IllegalArgumentException(ex);
		}
	}

	/**
	 * Clone this JAXB object using its custom copy method, which is much faster than serialization or reflection.
	 * @param value the object to copy (must implement {@link Copyable}, or be a {@link JAXBElement} containing an object that does)
	 * @return a deep copy of the object
	 * @since 17.0.0
	 */
	public static <T> T deepCopyFast(T value) {
		Object wrapped = unwrap(value);
		if (!(wrapped instanceof Copyable)) {
			if (log.isWarnEnabled() ) {
				log.warn("Object doesn't implement Copyable: " + wrapped.getClass() + "; reverting to deepCopyClassic.");
			}
			return deepCopyClassic(value, Context.getJAXBContext(wrapped));	
		}
		Object copy = ((Copyable) wrapped).copy();
		McSourceBindings.carryTopLevel(wrapped, copy); // the record kept beside the object follows it (CR-052)
		if (value instanceof JAXBElement<?>) {
			JAXBElement<?> jaxbElementValue = (JAXBElement<?>) value;
			JAXBElement jaxbElementCopy = new JAXBElement(jaxbElementValue.getName(), jaxbElementValue.getDeclaredType(), jaxbElementValue.getScope(), copy);
			return (T) jaxbElementCopy;
		} else {
			return (T) copy;
		}
	}
	
	
    public static String w3CDomNodeToString(Node n) {
   	 
		// Why doesn't Java have a nice neat way of getting 
		// the XML as a String??  
   	 		
		StringWriter sw = new StringWriter();
		try {
			
			XmlSerializerUtil.serialize(new DOMSource(n) , new StreamResult(sw), true, true);
			return sw.toString();
				//log.debug("serialised:" + n);
			
		} catch (Exception e) {
			// Unexpected!
			log.error(e.getMessage(), e);
			return null;
		} 
    }

    /**
     * @param n
     * @param os
     * @throws Docx4JException 
     * 
     * @Since 3.3.0
     */
    public static void w3CDomNodeToOutputStream(Node n, OutputStream os) throws Docx4JException   {
      	 
		// Q: Why doesn't Java have a nice neat way of getting the XML as a String??   
		// A: See comments at http://stackoverflow.com/questions/2325388/java-shortest-way-to-pretty-print-to-stdout-a-org-w3c-dom-document

		XmlSerializerUtil.serialize(new DOMSource(n) , new StreamResult(os), true, true);
    }
    
	/** Use DocumentBuilderFactory to create and return a new w3c dom Document. */ 
	/**
	 * A NodeIterator serving just this one node, as the XSLT extension function
	 * signatures expect; used to feed those functions (and the SdtTagHandler API)
	 * from the non-XSLT pathways.
	 *
	 * @since 17.0.4
	 */
	public static org.w3c.dom.traversal.NodeIterator singleNodeIterator(final org.w3c.dom.Node node) {
		return new org.w3c.dom.traversal.NodeIterator() {
			private boolean served = false;
			@Override public org.w3c.dom.Node nextNode() {
				if (served) return null;
				served = true;
				return node;
			}
			@Override public org.w3c.dom.Node previousNode() { return null; }
			@Override public void detach() {}
			@Override public org.w3c.dom.Node getRoot() { return node; }
			@Override public int getWhatToShow() { return org.w3c.dom.traversal.NodeFilter.SHOW_ALL; }
			@Override public org.w3c.dom.traversal.NodeFilter getFilter() { return null; }
			@Override public boolean getExpandEntityReferences() { return false; }
		};
	}

	public static org.w3c.dom.Document neww3cDomDocument() {
		
		return XmlUtils.getNewDocumentBuilder().newDocument();
		
	}
	
	  /**
	   * @param docBuilder
	   *          the parser
	   * @param parent
	   *          node to add fragment to
	   * @param fragment
	   *          a well formed XML fragment
	 * @throws ParserConfigurationException 
	   */
	public static void appendXmlFragment(Document document, Node parent, String fragment)
			throws IOException, SAXException, ParserConfigurationException {

		Node fragmentNode = XmlUtils.getNewDocumentBuilder().parse(
				new InputSource(new StringReader(fragment)))
				.getDocumentElement();
		
		fragmentNode = document.importNode(fragmentNode, true);
		
		parent.appendChild(fragmentNode);
	}
	
	/**
	 * Prepare a JAXB transformation result for some given context.
	 *
	 * <p>From 17.3.10 the result binds a {@code w:sdt} directly inside an {@code mc:Choice} or
	 * {@code mc:Fallback} as a part's own unmarshal does (CR-051 section 11.3): renamed on the way in,
	 * and bound by the kind its container asks for when {@link JAXBResult#getResult()} is called.  A
	 * plain JAXBResult bound every such control as a row control, so a block or cell inside one failed
	 * the transform; OpenDoPE binding (OpenDoPEIntegrity, RemovalHandler,
	 * OpenDoPEIntegrityAfterBinding) threw on any content control in a branch kept whole
	 * ({@code docx4j.jaxb.mc.onLoad=preserve}).</p>
	 *
	 * @param context The JAXB context.
	 * @return The result data structure created.
	 * @throws Docx4JException In case of configuration errors.
	 */
	public static JAXBResult prepareJAXBResult(final JAXBContext context)
			throws Docx4JException {

		try {
			// Use constructor which takes Unmarshaller, rather than JAXBContext,
			// so we can set JaxbValidationEventHandler (McBranchSdt.unmarshaller does)
			return new McBranchJAXBResult(McBranchSdt.unmarshaller(context));

		} catch (JAXBException e) {
			throw new Docx4JException("Error preparing empty JAXB result", e);
		}
	}

	/**
	 * A JAXBResult which renames each {@code w:sdt} directly in an mc branch on the way in, and binds
	 * it by its container once the tree stands (McBranchSdt), as {@link #prepareJAXBResult} describes.
	 */
	private static final class McBranchJAXBResult extends JAXBResult {

		private final Unmarshaller unmarshaller;

		McBranchJAXBResult(Unmarshaller unmarshaller) throws JAXBException {
			super(unmarshaller);
			this.unmarshaller = unmarshaller;
			setHandler(McBranchSdt.wrap(getHandler()));
		}

		@Override
		public Object getResult() throws JAXBException {
			Object result = super.getResult();
			// the collector hands each AlternateContent over once, so a second call binds nothing more
			McBranchSdt.rebindAll((McBranchSdt.Collector) unmarshaller.getListener(), unmarshaller);
			return result;
		}
	}
    
    public static void transform(org.w3c.dom.Document doc,
    		javax.xml.transform.Templates template, 
			  Map<String, Object> transformParameters, 
			  javax.xml.transform.Result result) throws Docx4JException {

    	if (doc == null ) {
    		Throwable t = new Throwable();
    		throw new Docx4JException( "Null DOM Doc", t);
    	}
    	
		javax.xml.transform.dom.DOMSource domSource = new javax.xml.transform.dom.DOMSource(doc);
		
    	transform(domSource,
    			template, 
    			 transformParameters, 
    			 result);
    }
    

    public static Templates getTransformerTemplate(
			  javax.xml.transform.Source xsltSource) throws TransformerConfigurationException {
    	    
    	return transformerFactory.newTemplates(xsltSource);
    }   
    
    private static final String S_BUILTIN_EXTENSIONS_URL = "http://xml.apache.org/xalan"; 
    
    
    private static final String S_BUILTIN_EXTENSIONS_UNIVERSAL =
            "{" + S_BUILTIN_EXTENSIONS_URL + "}";
    
    
    private static final String S_KEY_CONTENT_HANDLER =
            S_BUILTIN_EXTENSIONS_UNIVERSAL + "content-handler";    

    /**
     * 
     * Transform an input document using XSLT
     * 
     * @param doc
     * @param xslt
     * @param transformParameters
     * @param result
     * @throws Docx4JException In case serious transformation errors occur
     */
    public static void transform(javax.xml.transform.Source source,
    					  javax.xml.transform.Templates template, 
    					  Map<String, Object> transformParameters, 
    					  javax.xml.transform.Result result) throws Docx4JException {
    	    	
    	if (source == null ) {
    		Throwable t = new Throwable();
    		throw new Docx4JException( "Null Source doc", t);
    	}
		
		// Use the template to create a transformer
		// A Transformer may not be used in multiple threads running concurrently. 
		// Different Transformers may be used concurrently by different threads.
		// A Transformer may be used multiple times. Parameters and output properties 
		// are preserved across transformations.		
		javax.xml.transform.Transformer xformer;
	    try {
	      xformer = template.newTransformer();
	    } catch (TransformerConfigurationException e) {
	      throw new Docx4JException("The Transformer is ill-configured", e);
	    }
	    
	    if (log.isInfoEnabled()) {
	    	log.info("Using " + xformer.getClass().getName()
	    			+ " on source " + source.getClass().getName());
	    }
	    

	    // Fixes for Xalan interpretive
		if (xformer.getClass().getName().equals(
				"org.docx4j.org.apache.xalan.transformer.TransformerImpl")) {

	    	// Xalan interpretive's DTM Manager doesn't support StAXSource
			if (source instanceof StAXSource) {
				log.info("Xalan doesn't support StAXSource; switching to SAXSource..");
				source = new StAX2SAXSource(((StAXSource)source).getXMLStreamReader());
			}
			
			
		    // Use our patched serializer, which fixes Unicode astral character
	    	// issue. See https://issues.apache.org/jira/browse/XALANJ-2419
			
		    Properties p = xformer.getOutputProperties();
		    String method = p.getProperty("method");
		    //log.debug("method: " + method);
		    if (method==null || method.equals("xml")) {
		    
				((org.docx4j.org.apache.xalan.transformer.TransformerImpl)xformer).setOutputProperty(
						S_KEY_CONTENT_HANDLER, "org.docx4j.org.apache.xml.serializer.ToXMLStream"); 
			
		    } else if ( method.equals("html")) {

		    	((org.docx4j.org.apache.xalan.transformer.TransformerImpl)xformer).setOutputProperty(
						S_KEY_CONTENT_HANDLER, "org.docx4j.org.apache.xml.serializer.ToHTMLStream"); 
			
		    } else if ( method.equals("text")) {
		    	
		    	((org.docx4j.org.apache.xalan.transformer.TransformerImpl)xformer).setOutputProperty(
						S_KEY_CONTENT_HANDLER, "org.docx4j.org.apache.xml.serializer.ToTextStream"); 
		    	
		    } else {
		    	
		    	log.warn("fallback for method: " + method);
		    	((org.docx4j.org.apache.xalan.transformer.TransformerImpl)xformer).setOutputProperty(
						S_KEY_CONTENT_HANDLER, "org.docx4j.org.apache.xml.serializer.ToUnknownStream"); 
		    	
		    }
		    	
			/* That wasn't quite enough:
			 * 
				at org.docx4j.org.apache.xml.serializer.ToXMLStream.startDocumentInternal(ToXMLStream.java:143)
				at org.docx4j.org.apache.xml.serializer.SerializerBase.startDocument(SerializerBase.java:1190)
				at org.apache.xml.serializer.ToSAXHandler.startDocumentInternal(ToSAXHandler.java:97)
				at org.apache.xml.serializer.ToSAXHandler.flushPending(ToSAXHandler.java:273)
				at org.apache.xml.serializer.ToXMLSAXHandler.startPrefixMapping(ToXMLSAXHandler.java:350)
				at org.apache.xml.serializer.ToXMLSAXHandler.startPrefixMapping(ToXMLSAXHandler.java:320)
				at org.apache.xalan.templates.ElemLiteralResult.execute(ElemLiteralResult.java:1317)
			 *
			 * (TransformerImpl's createSerializationHandler makes a new org.apache.xml.serializer.ToXMLSAXHandler.ToXMLSAXHandler
			 * and that's hard coded.)
			 * 
			 * But it seems to be enough now...
				 
			 */
			
		} else {
			
			log.error("Detected "
							+ xformer.getClass().getName()
							+ ", but require org.docx4j.org.apache.xalan.transformer.TransformerImpl. ");
		}
		LoggingErrorListener errorListener = new LoggingErrorListener(false);
		xformer.setErrorListener(errorListener);

		if (transformParameters != null) {
			Iterator parameterIterator = transformParameters.entrySet()
					.iterator();
			while (parameterIterator.hasNext()) {
				Map.Entry pairs = (Map.Entry) parameterIterator.next();

				if (pairs.getKey() == null) {
					log.info("Skipped null key");
					// pairs = (Map.Entry)parameterIterator.next();
					continue;
				}

				if (pairs.getKey().equals("customXsltTemplates")) continue;
				
				if (pairs.getValue() == null) {
					log.warn("parameter '" + pairs.getKey() + "' was null.");
				} else {
					xformer.setParameter((String) pairs.getKey(), pairs
							.getValue());
				}
			}
		}

        /* SUPER DEBUGGING
            // http://xml.apache.org/xalan-j/usagepatterns.html#debugging
            // debugging
            // Set up a PrintTraceListener object to print to a file.
            java.io.FileWriter fw = new java.io.FileWriter("/tmp/xslt-events" + xsltCount++ + ".log");
            java.io.PrintWriter pw = new java.io.PrintWriter(fw);
            PrintTraceListener ptl = new PrintTraceListener(pw);

            // Print information as each node is 'executed' in the stylesheet.
            ptl.m_traceElements = true;
            // Print information after each result-tree generation event.
            ptl.m_traceGeneration = true;
            // Print information after each selection event.
            ptl.m_traceSelection = true;
            // Print information whenever a template is invoked.
            ptl.m_traceTemplates = true;
            // Print information whenever an extension is called.
            ptl.m_traceExtension = true;
            TransformerImpl transformerImpl = (TransformerImpl)xformer;

              // Register the TraceListener with the TraceManager associated
              // with the TransformerImpl.
              TraceManager trMgr = transformerImpl.getTraceManager();
              trMgr.addTraceListener(ptl);

*/
		// DEBUGGING
		// use the identity transform if you want to send wordDocument;
		// otherwise you'll get the XHTML
		// javax.xml.transform.Transformer xformer = tfactory.newTransformer();
        try {
            xformer.transform(source, result);
        } catch (TransformerException e) {
          throw new Docx4JException("Cannot perform the transformation", e);
        } finally {
            //pw.flush();
        }
    	
    }
   
	/**
	 * Fetch JAXB Nodes matching an XPath (for example "//w:p").
	 * 
	 * In JAXB, this association is partial; not all XML elements have associated JAXB objects, 
	 * and not all JAXB objects have associated XML elements.  
	 * If the XPath returns an element which isn't associated
	 * with a JAXB object, since 3.0, this method will throw 
	 * XPathBinderAssociationIsPartialException, to distinguish
	 * from no matching elements.
	 * 
	 * If you have modified your JAXB objects (eg added or changed a 
	 * w:p paragraph), you need to update the association. The problem
	 * is that this can only be done ONCE, owing to a bug in JAXB:
	 * see https://jaxb.dev.java.net/issues/show_bug.cgi?id=459
	 * 
	 * So this is left for you to choose to do via the refreshXmlFirst parameter.   
	 * 
	 * @param binder
	 * @param jaxbElement
	 * @param refreshXmlFirst
	 * @param xpathExpr
	 * @return
	 * @throws JAXBException
	 * @throws XPathBinderAssociationIsPartialException 
	 */
	public static List<Object> getJAXBNodesViaXPath(Binder<Node> binder, 
			Object jaxbElement, String xpathExpr, boolean refreshXmlFirst) 
			throws JAXBException, XPathBinderAssociationIsPartialException {
		
		List<JAXBAssociation> associations = getJAXBAssociationsForXPath(binder, 
				 jaxbElement,  xpathExpr,  refreshXmlFirst);
		
        List<Object> resultList = new ArrayList<Object>();
        for( JAXBAssociation association : associations ) {
        	if (association.getJaxbObject()==null) {
        		
        		// this association is partial; see JAXBAssociation javadoc for more
        		throw new XPathBinderAssociationIsPartialException("no object association for xpath result: " 
        				+ association.getDomNode().getNodeName());
        	} else {
        		resultList.add(association.getJaxbObject());        		
        	}
        }
        return resultList;
    }

	/**
	 * Fetch DOM node / JAXB object pairs matching an XPath (for example "//w:p").
	 * 
	 * In JAXB, this association is partial; not all XML elements have associated JAXB objects, 
	 * and not all JAXB objects have associated XML elements.  
	 * 
	 * If the XPath returns an element which isn't associated
	 * with a JAXB object, the element's pair will be null.
	 * 
	 * If you have modified your JAXB objects (eg added or changed a 
	 * w:p paragraph), you need to update the association. The problem
	 * is that this can only be done ONCE, owing to a bug in JAXB:
	 * see https://jaxb.dev.java.net/issues/show_bug.cgi?id=459
	 * 
	 * So this is left for you to choose to do via the refreshXmlFirst parameter.   
	 * 
	 * @param binder
	 * @param jaxbElement
	 * @param xpathExpr
	 * @param refreshXmlFirst
	 * @return
	 * @throws JAXBException
	 * @throws XPathBinderAssociationIsPartialException
	 * @since 3.0.0
	 */
	public static List<JAXBAssociation> getJAXBAssociationsForXPath(Binder<Node> binder, 
			Object jaxbElement, String xpathExpr, boolean refreshXmlFirst) 
			throws JAXBException, XPathBinderAssociationIsPartialException {
		
		if (binder == null) {
			log.warn("null binder");
		}
		if (jaxbElement == null) {
			log.warn("null jaxbElement");
		}
		
		Node node;
		if (refreshXmlFirst) {
			node = binder.updateXML(jaxbElement);
		}
		node = binder.getXMLNode(jaxbElement);
		if (node==null) {
			throw new XPathBinderAssociationIsPartialException("binder.getXMLNode returned null");
		}
		
		//log.debug("XPath will execute against: " + XmlUtils.w3CDomNodeToString(node));
		
        List<JAXBAssociation> resultList = new ArrayList<JAXBAssociation>();
        
        for( Node n : xpath(node, xpathExpr) ) {
        	resultList.add(new JAXBAssociation(n, binder.getJAXBNode(n)));
        }
        return resultList;
    }
	
    public static List<Node> xpath(Node node, String xpathExpression) {

        NamespaceContext nsContext = new NamespacePrefixMappings();
        return xpath(node, xpathExpression, nsContext);
    }	

    public static List<Node> xpath(Node node, String xpathExpression, NamespaceContext nsContext) {
    	
    	if (log.isDebugEnabled()) {
        	log.debug(w3CDomNodeToString(node));
    	}
        
        // create XPath
        XPath xpath = XPathFactoryUtil.newXPath();
        
        try {
            List<Node> result = new ArrayList<Node>();
            
    		xpath.setNamespaceContext(nsContext);
            NodeList nl = (NodeList) xpath.evaluate(xpathExpression, node, XPathConstants.NODESET);
            
            if (log.isDebugEnabled()) {
            	log.debug("evaluate returned " + nl.getLength() );
            }
            
            if (nl.getLength()==0) {
            	log.info("no results for xpath " + xpathExpression );
            }
            
            for( int i=0; i<nl.getLength(); i++ ) {
                result.add(nl.item(i));
            }
            return result;
        } catch (XPathExpressionException e) {
            throw new RuntimeException("Problem with '" + xpathExpression + "'",e);
        }
    }	

     
     static class LoggingErrorListener implements ErrorListener {
    	 
    	 // See http://www.cafeconleche.org/slides/sd2003west/xmlandjava/346.html
    	  
    	 boolean strict;
    	 
    	  public LoggingErrorListener(boolean strict) {
    	  }
    	  
    	  public void warning(TransformerException exception) {
    	   
    	    log.warn(exception.getMessage(), exception);
    	   
    	    // Don't throw an exception and stop the processor
    	    // just for a warning; but do log the problem
    	  }
    	  
    	  public void error(TransformerException exception)
    	   throws TransformerException {
    	    
      	    log.error(exception.getMessage(), exception);
    	    
      	    // XSLT is not as draconian as XML. There are numerous errors
    	    // which the processor may but does not have to recover from; 
    	    // e.g. multiple templates that match a node with the same
    	    // priority. If I do not want to allow that,  I'd throw this 
    	    // exception here.
      	    if (strict) {
      	    	throw exception;
      	    }
    	    
    	  }
    	  
    	  public void fatalError(TransformerException exception)
    	   throws TransformerException {
    	    
    		if (Docx4jProperties.getProperty("docx4j.openpackaging.exceptions.LogBeforeThrow", true)) {
    			log.error(exception.getMessage(), exception);
    		}

    	    // This is an error which the processor cannot recover from; 
    	    // e.g. a malformed stylesheet or input document
    		// (or a cancelled request) 
    	    // so I must throw this exception here.
    	    throw exception;
    	    
    	  }
    	     
    	}

 	public static void treeCopy( NodeList sourceNodes, Node destParent ) { 		
        for (int i=0; i<sourceNodes.getLength(); i++) {
        	treeCopy((Node)sourceNodes.item(i), destParent);
        } 		
 	}
     
     
	/**
	 * Copy a node from one DOM document to another.  Used
	 * to avoid relying on an underlying implementation which might 
	 * not support importNode 
	 * (eg Xalan's org.apache.xml.dtm.ref.DTMNodeProxy).
	 * 
	 * WARNING: doesn't fully support namespaces!
	 * 
	 * @param sourceNode
	 * @param destParent
	 */
	public static void treeCopy( Node sourceNode, Node destParent ) {
		
		// http://osdir.com/ml/text.xml.xerces-j.devel/2004-04/msg00066.html
		// suggests the problem has been fixed?
		
		// source node maybe org.apache.xml.dtm.ref.DTMNodeProxy
		// (if its xslt output we are copying)
		// or com.sun.org.apache.xerces.internal.dom.CoreDocumentImpl
		// (if its marshalled JAXB)
	    	
    	log.debug("node type" + sourceNode.getNodeType());
    	
        switch (sourceNode.getNodeType() ) {

	    	case Node.DOCUMENT_NODE: // type 9
        	case Node.DOCUMENT_FRAGMENT_NODE: // type 11
        
//        		log.debug("DOCUMENT:" + w3CDomNodeToString(sourceNode) );
//        		if (sourceNode.getChildNodes().getLength()==0) {
//        			log.debug("..no children!");
//        		}
        		
                // recurse on each child
                NodeList nodes = sourceNode.getChildNodes();
                if (nodes != null) {
                    for (int i=0; i<nodes.getLength(); i++) {
                    	log.debug("child " + i + "of DOCUMENT_NODE");
                    	//treeCopy((DTMNodeProxy)nodes.item(i), destParent);
                    	treeCopy((Node)nodes.item(i), destParent);
                    }
                }
                break;
            case Node.ELEMENT_NODE:
                
                // Copy of the node itself
        		log.debug("copying: " + sourceNode.getNodeName() );
        		Node newChild;
        		if ( destParent instanceof Document ) {
        			newChild = ((Document)destParent).createElementNS(
        				sourceNode.getNamespaceURI(), sourceNode.getLocalName() );
        		} else if (sourceNode.getNamespaceURI()!=null) {
        			newChild = destParent.getOwnerDocument().createElementNS(
            				sourceNode.getNamespaceURI(), sourceNode.getLocalName() );	            			
        		} else {
        			newChild = destParent.getOwnerDocument().createElement(
            				sourceNode.getNodeName() );	            			
        		}
        		destParent.appendChild(newChild);
        		
        		// .. its attributes
            	NamedNodeMap atts = sourceNode.getAttributes();
            	for (int i = 0 ; i < atts.getLength() ; i++ ) {
            		
            		Attr attr = (Attr)atts.item(i);

//            		log.debug("attr.getNodeName(): " + attr.getNodeName());
//            		log.debug("attr.getNamespaceURI(): " + attr.getNamespaceURI());
//            		log.debug("attr.getLocalName(): " + attr.getLocalName());
//            		log.debug("attr.getPrefix(): " + attr.getPrefix());
            		
            		if ( attr.getNodeName().startsWith("xmlns:")) {
            			/* A document created from a dom4j document using dom4j 1.6.1's io.domWriter
                			does this ?!
                			attr.getNodeName(): xmlns:w 
                			attr.getNamespaceURI(): null
                			attr.getLocalName(): null
                			attr.getPrefix(): null
                			
                			unless i'm doing something wrong, this is another reason to
                			remove use of dom4j from docx4j
            			*/ 
                		; 
                		// this is a namespace declaration. not our problem
            		} else if (attr.getNamespaceURI()==null) {
                		//log.debug("attr.getLocalName(): " + attr.getLocalName() + "=" + attr.getValue());
            			((org.w3c.dom.Element)newChild).setAttribute(
                				attr.getName(), attr.getValue() );
            		} else if ( attr.getNamespaceURI().equals("http://www.w3.org/2000/xmlns/")) {
                		; // this is a namespace declaration. not our problem
            		} else if ( attr.getNodeName()!=null ) {
            				// && attr.getNodeName().equals("xml:space")) {
            				// restrict this fix to xml:space only, if necessary

            			// Necessary when invoked from BindingTraverserXSLT,
            			// com.sun.org.apache.xerces.internal.dom.AttrNSImpl
            			// otherwise it was becoming w:space="preserve"!
            			
						/* eg xml:space
						 * 
							attr.getNodeName(): xml:space
							attr.getNamespaceURI(): http://www.w3.org/XML/1998/namespace
							attr.getLocalName(): space
							attr.getPrefix(): xml
						 */
            			
                		((org.w3c.dom.Element)newChild).setAttributeNS(attr.getNamespaceURI(), 
                				attr.getNodeName(), attr.getValue() );	                			
            		} else  {
                		((org.w3c.dom.Element)newChild).setAttributeNS(attr.getNamespaceURI(), 
                				attr.getLocalName(), attr.getValue() );	                			
            		}
            	}

                // recurse on each child
                NodeList children = sourceNode.getChildNodes();
                if (children != null) {
                    for (int i=0; i<children.getLength(); i++) {
                    	//treeCopy( (DTMNodeProxy)children.item(i), newChild);
                    	treeCopy( (Node)children.item(i), newChild);
                    }
                }

                break;

            case Node.TEXT_NODE:
            	
            	// Where destParent is com.sun.org.apache.xerces.internal.dom.DocumentImpl,
            	// destParent.getOwnerDocument() returns null.
            	// #document ; com.sun.org.apache.xerces.internal.dom.DocumentImpl
            	
//            	System.out.println(sourceNode.getNodeValue());
            	
            	//System.out.println(destParent.getNodeName() + " ; " + destParent.getClass().getName() );
            	if (destParent.getOwnerDocument()==null
            			&& destParent.getNodeName().equals("#document")) {
	            	Node textNode = ((Document)destParent).createTextNode(sourceNode.getNodeValue());   
	            	destParent.appendChild(textNode);
            	} else {
	            	Node textNode = destParent.getOwnerDocument().createTextNode(sourceNode.getNodeValue());   
            		// Warning: If you attempt to write a single "&" character, it will be converted to &amp; 
            		// even if it doesn't look like that with getNodeValue() or getTextContent()!
	            	// So avoid any tricks with entities! See notes in docx2xhtmlNG2.xslt
	            	Node appended = destParent.appendChild(textNode);
	            	
            	}
                break;

//                case Node.CDATA_SECTION_NODE:
//                    writer.write("<![CDATA[" +
//                                 node.getNodeValue() + "]]>");
//                    break;
//
//                case Node.COMMENT_NODE:
//                    writer.write(indentLevel + "<!-- " +
//                                 node.getNodeValue() + " -->");
//                    writer.write(lineSeparator);
//                    break;
//
//                case Node.PROCESSING_INSTRUCTION_NODE:
//                    writer.write("<?" + node.getNodeName() +
//                                 " " + node.getNodeValue() +
//                                 "?>");
//                    writer.write(lineSeparator);
//                    break;
//
//                case Node.ENTITY_REFERENCE_NODE:
//                    writer.write("&" + node.getNodeName() + ";");
//                    break;
//
//                case Node.DOCUMENT_TYPE_NODE:
//                    DocumentType docType = (DocumentType)node;
//                    writer.write("<!DOCTYPE " + docType.getName());
//                    if (docType.getPublicId() != null)  {
//                        System.out.print(" PUBLIC \"" +
//                            docType.getPublicId() + "\" ");
//                    } else {
//                        writer.write(" SYSTEM ");
//                    }
//                    writer.write("\"" + docType.getSystemId() + "\">");
//                    writer.write(lineSeparator);
//                    break;
        }
    }
	
}
