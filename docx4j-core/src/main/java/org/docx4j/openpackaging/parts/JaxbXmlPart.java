/*
 *  Copyright 2007-2018, Plutext Pty Ltd.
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
package org.docx4j.openpackaging.parts;


import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;
import jakarta.xml.bind.UnmarshalException;
import jakarta.xml.bind.Unmarshaller;
import jakarta.xml.bind.util.JAXBResult;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.stream.FactoryConfigurationError;
import javax.xml.stream.Location;
import javax.xml.stream.StreamFilter;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLReporter;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLStreamWriter;
import javax.xml.transform.Result;
import javax.xml.transform.Templates;
import javax.xml.transform.dom.DOMResult;
import javax.xml.transform.stax.StAXSource;

import org.apache.commons.io.IOUtils;
import org.docx4j.jaxb.McLoadMode;
import org.docx4j.jaxb.McBranchSdt;
import org.docx4j.jaxb.McSplice;
import org.docx4j.jaxb.UnexpectedRootException;
import org.docx4j.jaxb.ResolvedAlternateContent;
import org.docx4j.mce.AlternateContent;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.jaxb.Docx4jMarshallerListener;
import org.docx4j.jaxb.Docx4jUnmarshallerListener;
import org.docx4j.jaxb.JaxbValidationEventHandler;
import org.docx4j.jaxb.McDeclarations;
import org.docx4j.jaxb.McIgnorableNamespaceDeclarator;
import org.docx4j.jaxb.NamespacePrefixMapperUtils;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.exceptions.Docx4JRuntimeException;
import org.docx4j.openpackaging.exceptions.InvalidFormatException;
import org.docx4j.openpackaging.exceptions.LimitExceededException;
import org.docx4j.openpackaging.exceptions.LocationAwareXMLStreamException;
import org.docx4j.openpackaging.exceptions.PartTooLargeException;
import org.docx4j.openpackaging.io3.stores.PartStore;
import org.docx4j.openpackaging.io3.stores.ZipPartStore;
import org.docx4j.openpackaging.io3.stores.ZipPartStore.ByteArray;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.wml.LenientInteger;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPartFilterOutputStream;
import org.docx4j.org.apache.poi.util.XMLHelper;
import org.docx4j.org.apache.xml.security.Init;
import org.docx4j.org.apache.xml.security.c14n.Canonicalizer;
import org.docx4j.utils.StaXInputFactoryUtils;
import org.docx4j.utils.XMLStreamWriterWrapper;
import org.docx4j.utils.XMLStreamWriterWrapperIndenting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;

/** OPC Parts are either XML, or binary (or text) documents.
 * 
 *  Most are XML documents.
 *  
 *  docx4j aims to represent XML parts using JAXB.  
 *  
 *  Any XML Part for which we have a JAXB representation (eg the main
 *  document part) should extend this Part.  
 *  
 *  This class provides only one of the methods for serializing (marshalling) the 
 *  Java content tree back into XML data found in 
 *  jakarta.xml.bind.Marshaller interface.  You can always use 
 *  any of the others by getting the jaxbElement required by those
 *  methods.
 *  
 *  Insofar as unmarshalling is concerned, at present it doesn't 
 *  contain all the methods in jakarta.xml.bind.unmarshaller interface.
 *  This is because the content always comes from the same place
 *  (ie from a zip file or JCR via org.docx4j.io.*).  
 *  TODO - what is the best thing to unmarshall from?
 *  
 *  @param <E> type of the content tree object
 * */
public abstract class JaxbXmlPart<E> /* used directly only by DocProps parts, Rels part, FontTablePart */ 
	extends Part {
	
	protected static Logger log = LoggerFactory.getLogger(JaxbXmlPart.class);
	
	// This class is abstract
	// Most applications ought to be able to instantiate
	// any part as the relevant subclass.
	// If it was not abstract, users would have to
	// take care to set its content type and
	// relationship type when adding the part.
	
	public JaxbXmlPart(PartName partName) throws InvalidFormatException {
		super(partName);
		setJAXBContext(Context.jc);						
	}

	public JaxbXmlPart(PartName partName, JAXBContext jc) throws InvalidFormatException {
		super(partName);
		setJAXBContext(jc);
	}
	
	protected JAXBContext jc;
	public void setJAXBContext(JAXBContext jc) {
		this.jc = jc;
	}
	/**
	 * @since 2.7
	 */
	public JAXBContext getJAXBContext() {
		return jc;
	}
	
	protected static long MAX_BYTES_Unmarshal_Error = -1;
	
	static {
		MAX_BYTES_Unmarshal_Error = Docx4jProperties.getPropertyLong("docx4j.openpackaging.parts.MAX_BYTES.unmarshal.error", -1);
	}
	
	
	
	/** The content tree (ie JAXB representation of the Part) */
	protected E jaxbElement = null;

	/**
	 * Why the lazy unmarshal of this part's source failed, where it did (CR-065 D1), so the
	 * failure is reported once, each later read throws it again, and no convenience replaces
	 * content it could not read with an empty tree. Cleared by {@link #setJaxbElement(Object)}.
	 */
	private Docx4JException unreadable = null;

	/**
	 * The lazy unmarshal of this part's source ran out of thread stack (content nested deeper than the stack holds,
	 * on a route the parse depth limit doesn't keep within it): the part is unreadable from here on, as one whose
	 * unmarshal threw (CR-065 D1), and saves its source bytes unchanged.  The StackOverflowError is an Error, which
	 * would pass a caller's {@code catch (Exception)}; what a read throws instead has a
	 * {@link LimitExceededException} for its cause.
	 *
	 * @return what this and each later read of the content throws
	 * @since 17.3.8
	 */
	protected Docx4JException outOfStack(StackOverflowError e) {
		jaxbElement = null; // it may have been set before a later stage of the unmarshal overflowed
		unreadable = new Docx4JException("Problem with part " + this.getPartName(),
				LimitExceededException.stackOverflow("unmarshalling " + this.getPartName(), e));
		return unreadable;
	}

	/**
	 * Whether this part has source content that could not be read (its unmarshal failed), as
	 * opposed to no content yet (a created package). A part in this state still saves its
	 * source bytes unchanged.
	 * @since 17.3.5
	 */
	public boolean isContentUnreadable() {
		return jaxbElement == null && unreadable != null;
	}

	/** @since 17.3.8 */
	@Override
	public boolean isContentMissing() {
		return super.isContentMissing() && jaxbElement == null;
	}

	private String unexpectedRoot = null;

	/**
	 * The qualified name of a root Word opens and shows nothing of, so that a reader gives no text and says so (WD REQ-320)
	 * where a read that failed otherwise refuses; null where the part has no such root. The part is
	 * {@link #isContentUnreadable()} either way.
	 *
	 * @since 17.3.6 (CR-079)
	 */
	public String getUnexpectedRoot() {
		return unexpectedRoot;
	}

	/** The root's name where this failed read is {@link #getUnexpectedRoot()}'s case; none here, as no other part is measured. */
	protected String unexpectedRootOf(JAXBException e) {
		return null;
	}

	private List<String> undeclaredIgnorable = Collections.emptyList();

	/**
	 * The prefixes the root's {@code mc:Ignorable} named with no declaration in scope, as the source had them (WD REQ-323): they name
	 * no namespace, so the read treats the list as not holding them, and the text model warns of them, {@code mce.undeclared_prefix}.
	 * One docx4j doesn't know is dropped from the attribute at the read, so a save of the part holds none; one it knows, {@code w14}
	 * say, a save declares. A part never read is saved from its source bytes, which keep them. Empty until the part is read.
	 *
	 * @since 17.3.6
	 */
	public List<String> getUndeclaredIgnorable() {
		return undeclaredIgnorable;
	}

	/** After a read: what {@link #getUndeclaredIgnorable()} reports, and the unknown ones out of the root's attribute. */
	private void readUndeclaredIgnorable() {
		List<String> undeclared = org.docx4j.jaxb.McSourceBindings.undeclaredIgnorable(jaxbElement);
		if (undeclared.isEmpty()) return;
		undeclaredIgnorable = Collections.unmodifiableList(undeclared);
		Object root = XmlUtils.unwrap(jaxbElement);
		String ignorable = org.docx4j.jaxb.NamespacePrefixMapperUtils.ignorableOf(root);
		StringBuilder kept = new StringBuilder();
		for (String p : org.docx4j.jaxb.McSourceBindings.prefixes(ignorable)) {
			if (undeclared.contains(p) && !org.docx4j.jaxb.McSourceBindings.isKnownPrefix(p)) continue;
			kept.append(kept.length() == 0 ? "" : " ").append(p);
		}
		try {
			root.getClass().getMethod("setIgnorable", String.class).invoke(root, kept.length() == 0 ? null : kept.toString());
		} catch (ReflectiveOperationException e) {
			log.warn(getPartName() + ": couldn't set mc:Ignorable: " + e);
		}
		log.warn(getPartName() + ": mc:Ignorable names " + undeclared + " with no declaration in scope, read as though it didn't (WD REQ-323)");
	}

	/**
	 * The source root's prefixed namespace declarations, put back on the root the preprocessor gave, which carries only those its
	 * own names use: so a prefix mc:Ignorable names stays declared (WD REQ-323, ui-06). @since 17.3.6
	 */
	protected static void keepRootDeclarations(org.w3c.dom.Document source, org.w3c.dom.Node result) {
		org.w3c.dom.Element from = source == null ? null : source.getDocumentElement();
		org.w3c.dom.Element to = result instanceof org.w3c.dom.Document ? ((org.w3c.dom.Document) result).getDocumentElement() : null;
		if (from == null || to == null) return;
		org.w3c.dom.NamedNodeMap attributes = from.getAttributes();
		for (int i = 0; i < attributes.getLength(); i++) {
			org.w3c.dom.Node a = attributes.item(i);
			if (!javax.xml.XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(a.getNamespaceURI()) || "xmlns".equals(a.getNodeName())) continue;
			String prefix = a.getLocalName();
			if (to.lookupNamespaceURI(prefix) == null) to.setAttributeNS(javax.xml.XMLConstants.XMLNS_ATTRIBUTE_NS_URI, "xmlns:" + prefix, a.getNodeValue());
		}
	}

	/** One WARN a part for the children given more than once that the unmarshal read as Word reads them (CR-079 D7). @since 17.3.6 */
	protected void warnRepeated(Unmarshaller.Listener listener) {
		if (!(listener instanceof Docx4jUnmarshallerListener)) return;
		int n = ((Docx4jUnmarshallerListener) listener).takeRepeated();
		if (n > 0) log.warn(getPartName() + ": " + n + " child(ren) given more than once, read as Word reads them, joined or merged (CR-079; WD REQ-322)");
	}

	/** The parameters of the preprocessing stylesheet for this part; none here. @since 17.3.6 */
	protected Map<String, Object> preprocessorParameters() {
		return null;
	}

	/**
	 * The part's content; or, where the part has none yet (a created package, or a part
	 * added to one), a new one from the factory, set as the content. Where the part's source
	 * could not be read, throws rather than replacing what it could not read (CR-065 D1): an
	 * edit after a failed read was silently saving the new content alone.
	 * @throws Docx4JRuntimeException with the read failure as its cause
	 * @since 17.3.5
	 */
	protected E contentsOrNew(java.util.function.Supplier<E> factory) {
		E e = getJaxbElement();
		if (e != null) return e;
		if (unreadable != null) {
			throw new Docx4JRuntimeException("The content of " + getPartName()
					+ " could not be read, so it is not replaced with an empty one; fix or replace the content first (setJaxbElement). Cause: "
					+ rootReason(unreadable), unreadable);
		}
		e = factory.get();
		setJaxbElement(e);
		return e;
	}

	/**
	 * Get the live contents of this part (the JAXB object model).
	 * (An alias/synonym for older getJaxbElement(), but now throws exception)
	 * @throws Docx4JException
	 * @return the content; null where the package this part was loaded from names the part in a relationship but
	 * doesn't hold it ({@link #isContentMissing()}), as it always was: the callers that take a null as "no such
	 * content" (the conversion's copy, the text model, the anonymiser's metadata, the settings and main part checks)
	 * go on as they did.  (A part which is there but can't be read is the Docx4JException, CR-065 D1.)
	 * @since 3.0
	 */
	public E getContents() throws Docx4JException {
		
		// Lazy unmarshal
		InputStream is = null;
		if (jaxbElement==null) {
			if (unreadable!=null) {
				throw unreadable; // the source failed once; it is not read again (CR-065 D1)
			}
			if (isContentMissing()) {
				return null; // the package's source has no such entry: nothing to read, now or later
			}
			if (this.getPackage()==null) {
				log.warn("This part not added to a package, so its contents can't be retrieved. " );
				return null;
			}
			PartStore partStore = this.getPackage().getSourcePartStore();
			if (partStore==null) {
				log.info("No PartStore defined for this package (it was probably created, not loaded). " );
				log.info(this.getPartName().getName() + ": did you initialise its contents to something?");
				return null;
				// or we could create it, with a bit of effort;
				// as to which see http://stackoverflow.com/questions/1090458/instantiating-a-generic-class-in-java
			} 			
			
			try {
				String name = this.getPartName().getName();
				
				try {
					if (partStore!=null) {
						this.setContentLengthAsLoaded(
								partStore.getPartSize( name.substring(1)));
					}
				} catch (UnsupportedOperationException uoe) {}
				
				if (MAX_BYTES_Unmarshal_Error>-1
						&& this.getContentLengthAsLoaded()>MAX_BYTES_Unmarshal_Error) {
					throw new PartTooLargeException(this.getPartName() + ", length " + this.getContentLengthAsLoaded() + " exceeds your configured maximum allowed size for unmarshal.");
				}
					
				is = partStore.loadPart( 
						name.substring(1));
				if (is==null) {
					log.warn(name + " missing from part store");
				} else {
					if (log.isDebugEnabled()) {
						log.debug("Lazily unmarshalling " + name);
					}
					unmarshal( is );
					readUndeclaredIgnorable();
				}
			} catch (JAXBException e) {
				unreadable = new Docx4JException("Problem with part " + this.getPartName(), e);
				unexpectedRoot = unexpectedRootOf(e);
				throw unreadable;
			} catch (StackOverflowError e) {
				throw outOfStack(e);
//			} catch (Docx4JException e) {
//				log.error(e.getMessage(), e);
			} finally {
				IOUtils.closeQuietly(is);
			}			
		}
		return jaxbElement;
	}
	
	/**
	 * Get the live contents of this part.
	 * (getContents() is preferred, this is the older/less friendly method name)
	 * @return
	 */
	/**
	 * The content, for something that needs all of it (an export, the text model). Where it could
	 * not be read (CR-065 D1), a Docx4JException whose message names the part, what cannot be done and
	 * the reason, with the read's own exception as its cause.
	 *
	 * @param purpose what cannot be done, completing "so it cannot be ...": "exported", "read as text"
	 * @since 17.3.6
	 */
	public E getReadableContents(String purpose) throws Docx4JException {
		try {
			return getContents();
		} catch (Docx4JException e) {
			throw new Docx4JException("The content of " + this.getPartName().getName() + " could not be read, so it cannot be "
					+ purpose + ": " + rootReason(e), e);
		}
	}

	/** The deepest cause's message, on one line (a parser's "ParseError at [row,col] ... Message: ..."). */
	private static String rootReason(Throwable t) {
		Throwable root = t;
		while (root.getCause() != null && root.getCause() != root) root = root.getCause();
		String m = root.getMessage();
		return m == null || m.trim().isEmpty() ? root.getClass().getName() : m.replaceAll("\\s+", " ").trim();
	}

	/**
	 * As getContents(), but null where the content can't be read (CR-065 D1), the failure logged; null too, as from
	 * getContents(), where the package doesn't hold the part ({@link #isContentMissing()}).
	 */
	public E getJaxbElement() {
		if (isContentMissing()) {
			log.debug(getPartName() + ": the package doesn't hold it; null");
			return null;
		}
		try {
			return getContents();
		} catch (Docx4JException e) {
			log.error(e.getMessage(), e);
			return null;
		} 
	}

	public void setJaxbElement(E jaxbElement) {
		this.jaxbElement = jaxbElement;
		this.unreadable = null; // an explicit replacement is the caller's decision
		this.unexpectedRoot = null;
		this.undeclaredIgnorable = Collections.emptyList();
	}
	/**
	 * Set the  contents of this part.
	 * (Just an alias/synonym for setJaxbElement())
	 * @param jaxbElement
	 * @since 3.0
	 */
	public void setContents(E jaxbElement) {
		setJaxbElement(jaxbElement);
	}
	
	public void setJaxbElement(JAXBResult result) throws JAXBException {
		
		setJaxbElement((E)result.getResult());
	}
	
	/**
	 * See your content as XML.  An easy way to invoke XmlUtils.marshaltoString 
	 *  
	 * @return
	 * @since 3.0.0
	 */
	public String getXML() {
		
		return XmlUtils.marshaltoString( getJaxbElement(), true, true, jc, getMcChoiceNamespaces() );
	}
	
	public boolean isUnmarshalled(){
		return jaxbElement!=null;
	}
	
	/**
	 * unmarshallFromTemplate.  Where jaxbElement has not been
	 * unmarshalled yet, this is more efficient (3 times
	 * faster, in some testing) than calling
	 * XmlUtils.marshaltoString directly, since it avoids
	 * some JAXB processing.  
	 * 
	 * @param mappings
	 * @throws JAXBException
	 * @throws Docx4JException
	 * 
	 * @since 3.0.0
	 */
	public void variableReplace(java.util.Map<String, String> mappings) throws JAXBException, Docx4JException {
		
		// Get the contents as a string
		String wmlTemplateString = null;
		if (jaxbElement==null) {

			PartStore partStore = this.getPackage().getSourcePartStore();
			String name = this.getPartName().getName();
			InputStream is = partStore.loadPart( 
					name.substring(1));
			if (is==null) {
				log.warn(name + " missing from part store");
				throw new Docx4JException(name + " missing from part store");
			} else {
				log.info("Lazily unmarshalling " + name);
//				wmlTemplateString = convertStreamToString(is);
				
				// This seems to be about 5% faster than the Scanner approach
				try {
					wmlTemplateString = IOUtils.toString(is, "UTF-8");
				} catch (IOException e) {
					throw new Docx4JException(e.getMessage(), e);
				}
			}
			
		} else {
			
			wmlTemplateString = XmlUtils.marshaltoString(jaxbElement, true, false, jc);
			
		}
		
		// Do the replacement
		jaxbElement = (E)XmlUtils.unwrap(
							XmlUtils.unmarshallFromTemplate(wmlTemplateString, mappings, jc));
		
	}
	
    /**
     * Use an XSLT to alter the contents of this part.  You can transform to whatever
     * you like (ie it doesn't have to be WordML content), which is why the API design
     * is that you provide the Result object. 
     *  
     * If you do want to replace the content in this part, convert your result to
     * an element or input stream, then invoke unmarshal on it, then setContents. 
     * (Unmarshal takes care of any unexpected content, sidestepping the issue of 
     *  whether to do that before the transform (where reading the part directly),
     *  or after).
     * 
     * @param xslt
     * @param transformParameters
     * @throws Exception
	 * @since 3.3.6
     */    
    public void transform(Templates xslt,
			  Map<String, Object> transformParameters, Result result) throws Docx4JException {

		//JAXBResult result = XmlUtils.prepareJAXBResult(jc);
    	
		if (jaxbElement==null) {

			PartStore partStore = this.getPackage().getSourcePartStore();
			String name = this.getPartName().getName();
			try (InputStream is = partStore.loadPart( name.substring(1))) {
				
				if (is==null) {
					log.warn(name + " missing from part store");
					throw new Docx4JException(name + " missing from part store");
				} 
				
				// Guard against XXE
		        XMLInputFactory xif = org.docx4j.utils.XmlParserLimits.apply(XMLInputFactory.newInstance());
		        xif.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
		        xif.setProperty(XMLInputFactory.SUPPORT_DTD, false); // a DTD is merely ignored, its presence doesn't cause an exception
	        	XMLStreamReader xsr = xif.createXMLStreamReader(is);
				XmlUtils.transform(new StAXSource(xsr), xslt, transformParameters, result);
				
			} catch (IOException e /* closing InputStream */ ) {
				throw new Docx4JException(e.getMessage(), e);
			} catch (XMLStreamException e) {
				throw new Docx4JException(e.getMessage(), e);
			}			
		} else {
			org.w3c.dom.Document doc = org.docx4j.XmlUtils.neww3cDomDocument();			
			try {
				this.marshal(doc);
			} catch (JAXBException e) {
				// shouldn't happen
				throw new Docx4JException("Marshalling exception preparing content for transform", e);
			}
			org.docx4j.XmlUtils.transform(doc, xslt, transformParameters, result);
			
		}

//		try {
//			return (E) XmlUtils.unwrap(result.getResult() );
//		} catch (JAXBException e) {
//			throw new Docx4JException("Problem with transform result", e);
//		}	


	}
	
	
//	private static String convertStreamToString(java.io.InputStream is) {
//	    java.util.Scanner s = new java.util.Scanner(is).useDelimiter("\\A");
//	    return s.hasNext() ? s.next() : "";
//	}
	
	
	/**
	 * Replace the contents of this part with the output of passing it through your SAXHandler. 
	 * This is offered as an alternative to the similar methods which use StAX.  If you are
	 * unsure which to use, you should probably use the StAX approach.
	 * 
	 * This is most efficient in the case where there has been no need for JAXB to unmarshal
	 * the contents.  In this case, it is possible to process then save the contents without
	 * incurring JAXB overhead (you may see 1/4 heap usage).
	 * 
	 * @param saxHandler
	 * @throws ParserConfigurationException
	 * @throws SAXException
	 * @throws Docx4JException
	 * @throws IOException
	 * @throws JAXBException
	 */
	public void pipe(SAXHandler saxHandler) throws ParserConfigurationException, SAXException, Docx4JException, IOException, JAXBException {
				
	    XMLReader xmlReader = XMLHelper.newXMLReader();
	    xmlReader.setContentHandler(saxHandler);
	    
	    PartStore partStore = null;
	    
		if (jaxbElement==null) {

			partStore = this.getPackage().getSourcePartStore();
			String name = this.getPartName().getName();
			InputStream is = partStore.loadPart( 
					name.substring(1));
			if (is==null) {
				log.warn(name + " missing from part store");
				throw new Docx4JException(name + " missing from part store");
			} else {
				log.info("Fetching from part store " + name);
					
			    xmlReader.parse(new InputSource(is));	
			}
			
		} else {
			
			// TODO inefficient? But for now..
		    xmlReader.parse(new InputSource(
		    		XmlUtils.marshaltoInputStream(jaxbElement, true, this.jc)));            
		}
		
		replacePartContent(saxHandler.getOutputStream().toByteArray());
	}
		
	/**
	 * Replace the contents of this part with the output of passing it through your StAXHandler. 
	 * 
	 * This is most efficient in the case where there has been no need for JAXB to unmarshal
	 * the contents.  In this case, it is possible to process then save the contents without
	 * incurring JAXB overhead (you may see 1/4 heap usage).
	 * 
	 * @param handler
	 * @throws XMLStreamException
	 * @throws Docx4JException
	 * @throws JAXBException
	 */
	public void pipe(StAXHandlerInterface handler) throws XMLStreamException, Docx4JException, JAXBException {
		
		pipe( handler, null);
	}
	
	/**
	 * Replace the contents of this part with the output of passing it through your StAXHandler. 
	 * 
	 * This is most efficient in the case where there has been no need for JAXB to unmarshal
	 * the contents.  In this case, it is possible to process then save the contents without
	 * incurring JAXB overhead (you may see 1/4 heap usage).
	 * 
	 * <p>A pipe is not an unmarshal (CR-051 section 10.4 a): a part not yet unmarshalled streams
	 * from the part store as stored, so the handler meets each block-, row- or cell-level
	 * mc:AlternateContent whole, in both {@link McLoadMode} modes.  Its output replaces the
	 * stored part, and the splice of {@link McLoadMode#WORD} mode applies when the part is
	 * unmarshalled later.</p>
	 * 
	 * @param handler
	 * @param filter
	 * @throws XMLStreamException
	 * @throws Docx4JException
	 * @throws JAXBException
	 */
	public void pipe(StAXHandlerInterface handler, StreamFilter filter) throws XMLStreamException, Docx4JException, JAXBException {
		
		XMLStreamReader xmlr = getXMLStreamReader(filter);
		
        XMLOutputFactory outputFactory = XMLOutputFactory.newInstance();            
        XMLStreamWriter xmlWriter = null; // outputFactory.createXMLStreamWriter(outputFile);    
        ByteArrayOutputStream baos = null;
        
		if (jaxbElement==null) {
			baos = new ByteArrayOutputStream(); 
			xmlWriter = outputFactory.createXMLStreamWriter(baos, "UTF-8");
				// Avoid  Underlying stream encoding 'Cp1252' and input paramter for writeStartDocument() method 'UTF-8' do not match.
				// (Which StAX implementation is that?)
				// See further http://stackoverflow.com/questions/2943605/stax-setting-the-version-and-encoding-using-xmlstreamwriter
			
		} else {
			
			// TODO make a XmlStreamWriter we can read from
			// But for now
			baos = new ByteArrayOutputStream(); 
			xmlWriter = outputFactory.createXMLStreamWriter(baos, "UTF-8");
		}
		
		try {
			log.debug("StAX implementation details:");
			log.debug(xmlr.getClass().getName());
			log.debug(xmlWriter.getClass().getName());
			handler.handle(xmlr, xmlWriter);
			
		} catch (/* fatal error */ LocationAwareXMLStreamException e) {
			
			log.error(e.getMessage() + " at line " + e.getLocation().getLineNumber() + ", col " +   e.getLocation().getColumnNumber());
			e.getCause().printStackTrace();
			
			// now print that out
		    PartStore partStore;
			InputStream is = null;
			if (jaxbElement==null) {
				

				partStore = this.getPackage().getSourcePartStore();
				String name = this.getPartName().getName();
				is = partStore.loadPart( 
						name.substring(1));			

				if (is==null) {
					log.warn(name + " missing from part store");
					throw new Docx4JException(name + " missing from part store");
				}
				
			} else {
				
				is = XmlUtils.marshaltoInputStream(jaxbElement, true, this.jc);            
			}
			if (is!=null) {

//				try {
					List<String> lines = IOUtils.readLines(is);
					String line = lines.get(
							e.getLocation().getLineNumber()-1);
					
					int PRIOR_CHARS = 100;
					
					int start = 0;
					if (e.getLocation().getColumnNumber()>PRIOR_CHARS) {
						start = e.getLocation().getColumnNumber() - PRIOR_CHARS;
					}
					int end = e.getLocation().getColumnNumber() + PRIOR_CHARS;
					if (end > line.length()-1 ) {
						end = line.length()-1;
					}
					
					log.error("error is at pos " + PRIOR_CHARS + " in " + line.substring(start, end));
					
//					if (e.getMessage().contains("NamespaceURI")) {
//						// lets print them
//						if (lines.get(0).endsWith("?>")) {
//							// assume at start of line 1
//							line = lines.get(1);
//						} else {
//							// assume at start of line 0
//							line = lines.get(0);
//						}
//						end = line.indexOf(">");
//						if (end<0) end = 2000;
//						if (end > line.length()-1 ) {
//							end = line.length()-1;
//						}
//						log.error("Namespace decs: " + line.substring(0, end));
//					}
					
//				} catch (IOException e1) {
//					e1.printStackTrace();
//				}
			}
			
			// now rethrow
			throw (XMLStreamException)e.getCause();
			
		}
        
        xmlr.close();
        xmlWriter.flush();
        xmlWriter.close();  
        
        replacePartContent(baos.toByteArray());
	}

	public XMLStreamReader getXMLStreamReader(StreamFilter filter)
			throws FactoryConfigurationError, Docx4JException, XMLStreamException {
		
		XMLInputFactory xmlif = null;
        xmlif = org.docx4j.utils.XmlParserLimits.apply(XMLInputFactory.newInstance());
        xmlif.setProperty(XMLInputFactory.IS_VALIDATING, Boolean.FALSE);
        xmlif.setProperty(XMLInputFactory.IS_COALESCING, Boolean.TRUE);
        xmlif.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.TRUE);
        xmlif.setProperty(XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, Boolean.TRUE);
        xmlif.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        // No DTD: a DOCTYPE in a part read here as stored (one not yet unmarshalled) is ignored, its external DTD never
        // fetched, as on docx4j's other readers (GHSA-q8jw-hpfh-3mr9: SUPPORT_DTD defaults to true, and the parser then
        // fetched a DOCTYPE's SYSTEM URL, a server-side request to any address the document named). @since 17.3.8
        xmlif.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
        try {
            xmlif.setProperty(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD, "");
        } catch (IllegalArgumentException e) {
            // a StAX implementation without JAXP 1.5's property (Woodstox): SUPPORT_DTD above is the guard
        }
        
        // Nonfatal errors and warnings
        xmlif.setXMLReporter(
        		(new XMLReporter() {

            @Override
            public void report(String message, String errorType, Object relatedInformation, Location location) throws XMLStreamException {
    			log.warn("Error:" + errorType + ", " + message + " at line " + location.getLineNumber() + ", col " +   location.getColumnNumber());
            }
        })
        );
        
        // xmlif.setProperty(XMLInputFactory.RESOLVER
        // xmlif.setProperty(XMLInputFactory.ALLOCATOR
	    
	    // First, set up stream reader
	    XMLStreamReader xmlr = null;
	    PartStore partStore = null;
	    
		if (jaxbElement==null) {
			log.info("jaxbElement not unmarshalled yet");

			partStore = this.getPackage().getSourcePartStore();
			String name = this.getPartName().getName();
			InputStream is = partStore.loadPart( 
					name.substring(1));
			if (is==null) {
				log.warn(name + " missing from part store");
				throw new Docx4JException(name + " missing from part store");
			} else {
				log.info("Fetching from part store " + name);
					
		        if (filter==null) {
		        	xmlr = xmlif.createXMLStreamReader(is);
		        } else {
		        	xmlr = xmlif.createFilteredReader(xmlif.createXMLStreamReader(is), filter);            
		        }
					
			}
			
		} else {
			log.info("Existing jaxbElement..");
			
			// TODO marshal to XmlStreamWriter or event, then read from that.
			// But for now..
	        if (filter==null) {
	        	xmlr = xmlif.createXMLStreamReader(XmlUtils.marshaltoInputStream(jaxbElement, true, this.jc));
	        } else {
	        	xmlr = xmlif.createFilteredReader(
	        			xmlif.createXMLStreamReader(
	        					XmlUtils.marshaltoInputStream(jaxbElement, true, this.jc)), filter);            
	        }			
		}
		return xmlr;
	}
	
	/**
	 * Replace the content of this part.  Unless the part has been 
	 * unmashalled already, this is done at the PartStore level.
	 * 
	 * @throws JAXBException 
	 * @throws Docx4JException 
	 * @since 11.5.3
	 */
	public void replacePartContent(byte[] bytes) throws JAXBException, Docx4JException {

        //log.debug((new String(bytes).substring(0, 4000) );
		
		if (jaxbElement!=null) {
			jaxbElement = this.unmarshal( new ByteArrayInputStream(bytes));
			return;
		}
			
		// Haven't unmarshalled yet, so ideally, just write to the part store.
		PartStore partStore = this.getPackage().getSourcePartStore();				
		if ( /* usual case */ partStore instanceof ZipPartStore ) {
			
			log.debug("Just update the entry in the ZipPartStore");			
			// Just update the entry in the ZipPartStore
			ByteArray byteArray = ((ZipPartStore)partStore).getByteArray(this.getPartName().getName().substring(1));
			byteArray.setBytes(bytes);
			
		} else  {
			// Not unmarshalled yet, but we have no option
			if (log.isInfoEnabled()) {
				log.info(partStore.getClass().getName() + ": can't update in place, so unmarshalling.");
			}
			jaxbElement = this.unmarshal( new ByteArrayInputStream(bytes ));  // so much for avoiding JAXB!
			
		} 
	}
	
	
    /**
     * Marshal the content tree rooted at <tt>jaxbElement</tt> into a DOM tree.
     * 
     * @param node
     *      DOM nodes will be added as children of this node.
     *      This parameter must be a Node that accepts children
     *      ({@link org.w3c.dom.Document},
     *      {@link  org.w3c.dom.DocumentFragment}, or
     *      {@link  org.w3c.dom.Element})
     * 
     * @throws JAXBException
     *      If any unexpected problem occurs during the marshalling.
     */
    public void marshal(org.w3c.dom.Node node) throws JAXBException {
    	
		marshal(node, NamespacePrefixMapperUtils.getPrefixMapper()  );
    	
	}

    /**
     * Marshal the content tree rooted at <tt>jaxbElement</tt> into a DOM tree.
     * 
     * @param node
     *      DOM nodes will be added as children of this node.
     *      This parameter must be a Node that accepts children
     *      ({@link org.w3c.dom.Document},
     *      {@link  org.w3c.dom.DocumentFragment}, or
     *      {@link  org.w3c.dom.Element})
     * 
     * @throws JAXBException
     *      If any unexpected problem occurs during the marshalling.
     */
    public void marshal(org.w3c.dom.Node node, 
    		Object namespacePrefixMapper) throws JAXBException {

    	// what this marshal found on the mapper, put back when it is done (CR-049)
    	McIgnorableNamespaceDeclarator declarator = (McIgnorableNamespaceDeclarator) namespacePrefixMapper;
    	String previous = declarator.getMcIgnorable();
    	Map<String, String> previousPairs = null;
    	boolean pairsInstalled = false;
    	LenientInteger.beginReport(); // CR-066 D8: one WARN per part for the integer attributes outside Word's range
		try {
			Marshaller marshaller = jc.createMarshaller();
			normaliseOnSave(marshaller);
//			marshaller.setProperty("com.sun.xml.internal.bind.c14n",true);
			
			NamespacePrefixMapperUtils.setProperty(marshaller, namespacePrefixMapper);
			getContents();
			// nothing borrowed: setMceIgnorable's default sets a value only where the root's
			// mc:Ignorable names a prefix, so start from none (CR-049)
			declarator.setMcIgnorable(null);
	    	setMceIgnorable(declarator);
	    		// this method needs to be suitably overridden in a subclass,
	    		// to .setMcIgnorable
	    	
	    	// CR-052: every prefix the tree's mc attributes name, placed from the tree: the
	    	// table's on the root through the mapper as before, a source-only one on the root
	    	// (the root's Ignorable) as a pair, or on the mc:Choice naming it
	    	McDeclarations.Plan plan = McDeclarations.plan(jaxbElement,
	    			(declarator.getMcIgnorable() == null ? "" : declarator.getMcIgnorable() + " ") + getMcChoiceNamespaces());
	    	declarator.setMcIgnorable(plan.tablePrefixes());
	    	previousPairs = McDeclarations.installRootPairs(plan.rootPairs());
	    	pairsInstalled = true;

	    	if (plan.declaresOnChoices()) {
	    		McDeclarations.marshal(marshaller, jaxbElement, plan, node, false, false, false);
	    	} else {
				marshaller.marshal(jaxbElement, node);
	    	}
			
		} catch (Docx4JException e) {
			throw new JAXBException(e);  // avoid change to method signature
		} catch (javax.xml.stream.XMLStreamException e) {
			throw new JAXBException(e);
		} finally {
			// put back what was there, whether or not the marshal succeeded (before 17.3.4, cleared
			// to null after a successful marshal only)
			declarator.setMcIgnorable(previous);
			if (pairsInstalled) McDeclarations.restoreRootPairs(previousPairs);
			logOutOfRange(LenientInteger.endReport());
		}
	}
    
    /**
	 * Marshal the content tree rooted at <tt>jaxbElement</tt> into an output
	 * stream, using org.docx4j.jaxb.NamespacePrefixMapper.
	 * 
	 * @param os
	 *            XML will be added to this stream.
	 * 
	 * @throws JAXBException
	 *             If any unexpected problem occurs during the marshalling.
	 */
    public void marshal(java.io.OutputStream os) throws JAXBException {
		
		marshal(os, NamespacePrefixMapperUtils.getPrefixMapper()  );
	}

    /**
	 * Marshal the content tree rooted at <tt>jaxbElement</tt> into an output
	 * stream
	 * 
	 * @param os
	 *            XML will be added to this stream.
	 * @param namespacePrefixMapper
	 *            namespacePrefixMapper
	 * 
	 * @throws JAXBException
	 *             If any unexpected problem occurs during the marshalling.
	 */
	/**
	 * CR-066 D2, D8: the integer attribute values this part's marshal wrote outside Word's 16-bit range (held and
	 * written as given; Word reads each modulo its width), one WARN line per part. The print method is bound to the
	 * simple types and knows no part, so the part logs for it. A lenient read inside a marshal is not expected.
	 */
	private void logOutOfRange(LenientInteger.Report report) {
		if (report != null && report.getOutOfRange() > 0) {
			log.warn(this.getPartName() + ": " + report.summary());
		}
	}

    /** The package's own setting of what a save writes plainly, given to the marshaller (CR-061) */
    private void normaliseOnSave(Marshaller marshaller) {
    	Boolean normalise = getPackage() == null ? null : getPackage().getNormaliseOnSave();
    	if (normalise != null) {
    		org.docx4j.wml.NormaliseOnSave.configure(marshaller, normalise);
    	}
    }

    public void marshal(java.io.OutputStream os, Object namespacePrefixMapper) throws JAXBException {

    	// what this marshal found on the mapper, put back when it is done (CR-049)
    	McIgnorableNamespaceDeclarator declarator = (McIgnorableNamespaceDeclarator) namespacePrefixMapper;
    	String previous = declarator.getMcIgnorable();
    	Map<String, String> previousPairs = null;
    	boolean pairsInstalled = false;
    	LenientInteger.beginReport(); // CR-066 D8: one WARN per part for the integer attributes outside Word's range
		try {
			Marshaller marshaller = jc.createMarshaller();
			normaliseOnSave(marshaller);
			if (Docx4jProperties.getProperty("docx4j.jaxb.formatted.output", true)) {
				marshaller.setProperty("jaxb.formatted.output", true);
			}
//			marshaller.setProperty("com.sun.xml.internal.bind.c14n",true);
			
			NamespacePrefixMapperUtils.setProperty(marshaller, namespacePrefixMapper);
			
			log.debug("marshalling " + this.getClass().getName() );	
			getContents();
//			if (jaxbElement==null) {
//				log.error("No JAXBElement has been created for this part, yet!");
//				throw new JAXBException("No JAXBElement has been created for this part, yet!");
//			}
	    	setMceIgnorable(declarator);
	    	
	    	String mceIgnorable = "";
	    	if (this.getMceIgnorable()!=null) {
	    		// Be careful with this; unless getMceIgnorable() returns whatever is set by setMceIgnorable above,
	    		// the value set by setMceIgnorable above is effectively ignored
	    		// in NamespacePrefixMapperUtils.declareNamespaces and overwritten by setMcIgnorable below!
	    		// Except for docx, you are more likely to want to use addMcChoiceNamespace
	    		mceIgnorable = this.getMceIgnorable();
	    	}
	    	
	    	// CR-052: every prefix the tree's mc attributes name, placed from the tree (McDeclarations):
	    	// the table's on the root through the mapper as before (the root's Ignorable, the part's
	    	// registered Choice prefixes, and now every Choice in the tree, moved or copied in or built
	    	// in code); a source-only one on the root (the root's Ignorable) as a pair the mapper
	    	// pre-declares; any other on the mc:Choice naming it, which needs the XMLStreamWriter route
	    	McDeclarations.Plan plan = McDeclarations.plan(jaxbElement, mceIgnorable + " " + getMcChoiceNamespaces());
	    	previousPairs = McDeclarations.installRootPairs(plan.rootPairs());
	    	pairsInstalled = true;
	    	
			if (Docx4jProperties.getProperty("docx4j.jaxb.marshal.canonicalize", false)) {
				
				// We currently canonicalize twice:
				// 1. trim namespaces
				// 2. add mcIgnorable
	    		
	    		Document doc = XmlUtils.marshaltoW3CDomDocument(jaxbElement, jc, getMcChoiceNamespaces()); // NB that code trims namespaces

	    		// Now, we need to add back in the mcIgnorable ones (and, since CR-052, the root's source-only ones)
	    		plan.declareOnRoot(doc.getDocumentElement());
	    		/* that generalises the following:
	    		if (this.getMceIgnorable().contains("w15")) {
		    		doc.getDocumentElement().setAttributeNS("http://www.w3.org/2000/xmlns/" ,
		    				"xmlns:w15", "http://schemas.microsoft.com/office/word/2012/wordml");
	    			
	    		}
	    		*/
	    		
	    		log.debug("Input to Canonicalizer: " + XmlUtils.w3CDomNodeToString(doc));
	    		
	    		Init.init();
	    		Canonicalizer c = Canonicalizer.getInstance(CanonicalizationMethod.EXCLUSIVE); 
	    		/* EXCLUSIVE works, with 
	    		
						byte[] bytes = c.canonicalizeSubtree(doc, this.getMceIgnorable());
						
				   EXCLUSIVE does not work, if you use	    	
				   
				   		c.canonicalizeSubtree(doc, null) or 
				   		c.canonicalizeSubtree(doc, null)
				   		
				   since org.docx4j.org.apache.xml.security.c14n.Canonicalizer then pushes w15 etc down the tree
				   
				   INCLUSIVE works c.canonicalizeSubtree(doc)
				   
				   In effect, the choice between EXCLUSIVE and INCLUSIVE comes down to
				   the handling of attributes in the XML namespace, such as xml:lang and xml:space.
				   
				   TODO revisit which is preferable.
				*/
	    		
	    		
	    		log.debug( "canonicalizeSubtree with inclusiveNamespaces {}", plan.allPrefixes() );
	    		
	    		// every declared prefix is inclusive, so a Choice's own declaration stays on the Choice (CR-052)
	    		byte[] bytes = c.canonicalizeSubtree(doc, plan.allPrefixes() == null ? "" : plan.allPrefixes());
	    		//byte[] bytes = c.canonicalizeSubtree(doc); // for INCLUSIVE
	    		
	    		
	    		IOUtils.write(bytes, os);
	    		
	    	} else if (!plan.declaresOnChoices() && !Docx4jProperties.getProperty(
	    			"docx4j.openpackaging.parts.JaxbXmlPart.MarshalToOutputStreamViaXMLStreamWriter", false)){
	    		// The default (except in v6.0.x), and since CR-052 unless a Choice gets a declaration of its own
	    		log.debug("Marshalling to " + os.getClass().getName());
	    		
				declarator.setMcIgnorable(plan.tablePrefixes());  // careful here
				
				if (this instanceof MainDocumentPart) {
					
					OutputStream filteredOS;
					
//					if (os instanceof org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream) {
						
						BufferedOutputStream buffered = new BufferedOutputStream(os);
						
						boolean isNew = (this.getPackage()==null) ? true : this.getPackage().isNew(); // handle edge cases eg unit test where there is no package 
						
						filteredOS = 
								new MainDocumentPartFilterOutputStream(
										buffered, 
										isNew); // BufferedOutputStream helps a lot here
						
						marshaller.marshal(jaxbElement, filteredOS);
						
						buffered.flush(); // Critical for Sun/Oracle JAXB in 1.8.0_181, otherwise there is content loss at the end of the part 
						
//					} else {
//						filteredOS = new MainDocumentPartFilterOutputStream(os, this.getPackage().isNew());
//							// Avoid BufferedOutputStream, especially where Sun/Oracle JAXB is writing to a ByteArrayOutputStream
//							// which can prevent content from appearing
//						marshaller.marshal(jaxbElement, filteredOS);
//					}
					
					
				} else {
					// no huge need for BufferedOutputStream; MOXy may be a little faster; Sun/Oracle a little slower
					// Would require further testing
//					BufferedOutputStream buffered = new BufferedOutputStream(os);
//					marshaller.marshal(jaxbElement, buffered); 
//					buffered.flush();
					
					marshaller.marshal(jaxbElement, os); 
					
				}
	    		
	    	} else {
	    		// The XMLStreamWriter route: the property's (typically unused since v6.1.0), and since
	    		// CR-052 any marshal with a declaration to put on an mc:Choice, which JAXB's prefix
	    		// mapper cannot do (it pre-declares on the root only).  The marshaller's listener is
	    		// told of each Choice before its start tag and the wrapper puts the declarations there.
	    		if (log.isDebugEnabled()) {
	    			log.debug((plan.declaresOnChoices() ? "mc:Choice declarations; " : "MarshalToOutputStreamViaXMLStreamWriter set; ")
	    					+ os.getClass().getName());
	    		}

	    		// Possible extension point: let user use their own XMLStreamWriter	    		
	    		
	    		// Word requires certain namespaces to be written at the document level;
	            // these are the ones used in the top level ignorable attribute, plus any
	            // used in attribute values in the mc elements themselves.
	            // JAXB reference implementation and MOXy do this
	            // with namespace handler's getPreDeclaredNamespaceUris 
				declarator.setMcIgnorable(plan.tablePrefixes());

				boolean isNew = (this.getPackage()==null) ? true : this.getPackage().isNew(); // handle edge cases eg unit test where there is no package
	            // the wrapper gets rid of xmlns="" which com.sun.xml.internal.stream.writers.XMLStreamWriterImpl
	            // writes, produces empty elements (an XMLStreamWriter normally cannot), and indents
				McDeclarations.marshal(marshaller, jaxbElement, plan, os,
						Docx4jProperties.getProperty("docx4j.jaxb.formatted.output", true), true, isNew);
	    	}
	    	
		} catch (Docx4JException e) {
			throw new JAXBException(e);  // avoid change to method signature
		} catch (Exception e) {
			throw new JAXBException(e);  // avoid change to method signature
		} finally {
			// put back what was there, whether or not the marshal succeeded (before 17.3.4, cleared
			// to null after a successful marshal only)
			declarator.setMcIgnorable(previous);
			if (pairsInstalled) McDeclarations.restoreRootPairs(previousPairs);
			logOutOfRange(LenientInteger.endReport());
		}
	}
    
    /**
     * The mc:Ignorable value of this part's root element, read from the JAXB object when
     * its class declares {@code getIgnorable()} (every root Office writes the attribute on:
     * the WordprocessingML roots, and since CR-022 the SpreadsheetML worksheet, styles,
     * table, pivot, slicer and timeline roots).  The prefixes it names are then declared
     * on the root when the part is marshalled ({@link #setMceIgnorable}); a prefix named
     * but not declared makes Word and Excel repair the file (CR-023, CR-024).  Empty when
     * the root has no such attribute, or the part is not yet unmarshalled.
     *
     * @since 17.2.0 (CR-024): the general rule; before, only the parts overriding this
     * method declared their Ignorable prefixes, and a SpreadsheetML part other than the
     * workbook declared a prefix only if its content happened to use the namespace.
     */
    public String getMceIgnorable() {
    	String ignorable = ignorableOf(jaxbElement);
    	return ignorable == null ? "" : ignorable;
    }

    /**
     * The root object's mc:Ignorable value, via its {@code getIgnorable()} if it has one; null otherwise.
     * Since 17.3.4 (CR-049) {@link NamespacePrefixMapperUtils#ignorableOf}, which {@code XmlUtils}' marshal
     * methods use too.
     */
    protected static String ignorableOf(Object root) {
    	return NamespacePrefixMapperUtils.ignorableOf(root);
    }
    
    /**
     * Where the mc:Ignorable attribute is present,
     * ensure its contents matches the ignorable namespaces
     * actually present.
     */
    protected void setMceIgnorable(McIgnorableNamespaceDeclarator namespacePrefixMapper) {
    /*	
    	ECMA-376, Office Open XML File Formats, Part 3 deals with "Markup Compatibility and Extensibility", 
    	and specifies mc:Ignorable.

    	@mc:Ignorable, for example, in:

	    	<Circles xmlns="http://schemas.openxmlformats.org/Circles/v1"
	    	xmlns:mc="http://schemas.openxmlformats.org/markupcompatibility/
	    	2006"
	    	xmlns:v2="http://schemas.openxmlformats.org/Circles/v2"
	    	xmlns:v3="http://schemas.openxmlformats.org/Circles/v3"
	    	mc:Ignorable="v2 v3">
	    	:

    	is a whitespace-delimited list of namespace prefixes, where each namespace prefix identifies an 
    	ignorable namespace.

    	JAXB might not include a namespace declaration using prefix "v2", unless that namespace is required 
    	in the resulting XML document.

    	The problem is that if "v2" is included in the value of @mc:Ignorable, and there is no declaration 
    	of that prefix, then Microsoft Word 2010 and 2013 will report the document to be corrupt. (Powerpoint 2010
    	is the same)

    	So the challenge is, when marshalling, how to populate the mc:Ignorable attribute, and guarantee 
    	a matching set of namespace declarations will be present.
    	
    	Suppose I have a set of ignorable prefixes (known a priori), some or all of which are used in the
    	XML document. I want to either set the value of @mc:ignorable to the ignorable prefixes actually 
    	used in the XML document (in which case JAXB will provide a matching set of namespace declarations), 
    	or set the value of @mc:ignorable to the entire set of ignorable prefixes and force JAXB to declare 
    	each of those prefixes. 
    	
    	Either approach is OK. In the Document Settings part, we use the first approach.  In the Main 
    	Document Part, we use a hybrid approach.
    */	    	
    	// The general rule (CR-024): the prefixes the root's mc:Ignorable names are declared.
    	String ignorable = ignorableOf(jaxbElement);
    	if (ignorable != null && !ignorable.isEmpty()) {
    		namespacePrefixMapper.setMcIgnorable(ignorable);
    	}
	}

	/**
	 * Prefixes specified in an mc:Choice element. These must be declared, or Word
	 * can't open the docx. They are collected by Docx4jUnmarshallerListener.
	 * Since 17.3.4 (CR-052) a marshal also reads every mc:Choice from the tree
	 * ({@link McDeclarations}), so a Choice moved, copied or built in code is declared
	 * whether or not it is registered here; this set still goes on the root.
	 * 
	 * @since 6.0.0
	 */
	private Set<String> mcChoiceNamespaces = new HashSet<String>();

	public String getMcChoiceNamespaces() {
		
		if (mcChoiceNamespaces.isEmpty() ) return "";
		
		StringBuilder sb = new StringBuilder();
		for (String s : mcChoiceNamespaces) {
			sb.append(" " + s);
		}
		return sb.toString();
	}

	/**
	 * Specify a namespace prefix (used in mc:Choice/@Requires) which
	 * docx4j should declare on the top-level element of the part
	 * (otherwise Microsoft Office won't be able to open the file).  
	 * 
	 * Specify a prefix (eg 'wpg') as opposed to the namespace itself.
	 * 
	 * This is often done automatically (see further McIgnorableNamespaceDeclarator),
	 * but where it isn't, you should invoke this method directly
	 * from your code.
	 * 
	 * @param mcChoiceNamespace
	 */
	public void addMcChoiceNamespace(String mcChoiceNamespace) {
		this.mcChoiceNamespaces.add(mcChoiceNamespace);
	}

	/**
	 * Each mc:AlternateContent an unmarshal of this part took out of the tree (CR-051 section
	 * 3.2): at block, row or cell level in {@link McLoadMode#WORD} mode; nothing in
	 * {@link McLoadMode#PRESERVE} mode (since CR-051 phase 2, at every level).  Appended to by
	 * each unmarshal that resolves something and never cleared by one that resolves nothing, so
	 * that it survives a re-unmarshal (a binder created later marshals and unmarshals the tree
	 * again).
	 */
	private final List<ResolvedAlternateContent> resolvedAlternateContent = new ArrayList<ResolvedAlternateContent>();

	/**
	 * The mc:AlternateContent elements a load of this part resolved to the branch Word reads,
	 * each whole, with where it stood ({@link ResolvedAlternateContent}; CR-051 section 3.2), so
	 * that nothing is lost to inspection in {@link McLoadMode#WORD} mode: the inspector and the
	 * text model's branch comparison read every branch from here.  Empty for a part that held
	 * none, or loaded in {@link McLoadMode#PRESERVE} mode.  Unmodifiable; in the order resolved.
	 *
	 * @since 17.3.4 (CR-051 phase 1)
	 */
	public List<ResolvedAlternateContent> getResolvedAlternateContent() {
		return Collections.unmodifiableList(resolvedAlternateContent);
	}

	/**
	 * CR-051 section 3.2, step 2, when an unmarshal returns: the block-, row- and cell-level
	 * mc:AlternateContent elements the listener recorded are spliced by the mode in force for the
	 * package ({@link McLoadMode#of}), each replaced at its index in its live parent by the
	 * content of the branch Word reads ({@link McSplice#WORD_READS}); the selected Choices'
	 * prefixes are added to the root's mc:Ignorable; and each element taken out is recorded
	 * ({@link #getResolvedAlternateContent}).  Nothing where the listener is not docx4j's.
	 *
	 * @return the records of this unmarshal's splice; empty where nothing changed
	 * @since 17.3.4 (CR-051 phase 1)
	 */
	protected List<ResolvedAlternateContent> resolveAlternateContent(Unmarshaller.Listener listener) throws JAXBException {
		warnRepeated(listener);
		AlternateContent root = resolveRootElement();
		if (!(listener instanceof Docx4jUnmarshallerListener)) return Collections.emptyList();
		List<AlternateContent> found = ((Docx4jUnmarshallerListener) listener).takeBlockLevelElements();
		found.addAll(bindBranchSdts(listener));
		if (root != null) found.removeIf(ac -> McSplice.under(ac, root));
		return resolveAlternateContent(found);
	}

	/**
	 * An mc:AlternateContent standing as this part's root (WD REQ-317; CR-079): the branch Word reads gives the part its root,
	 * in both {@link McLoadMode} modes, as the part has to hold one (D3), and the element is recorded whole
	 * ({@link #getResolvedAlternateContent}), so that what wasn't read stays open to inspection (D2). A branch that gives no
	 * root fails the read, naming it, and no other branch stands in, as none does in Word.
	 *
	 * @return the element that stood, or null where the root was the part's own
	 * @throws UnexpectedRootException where the branch gives no root
	 * @since 17.3.6
	 */
	protected AlternateContent resolveRootElement() throws JAXBException {
		Object stood = jaxbElement;
		if (!(stood instanceof AlternateContent)) {
			resolveOtherRoot();
			return null;
		}
		AlternateContent element = (AlternateContent) stood;
		Object branch = McSplice.WORD_READS.select(element);
		List<Object> stored = McSplice.branchContent(branch);
		List<Object> held = new ArrayList<Object>();
		for (Object o : stored) held.add(XmlUtils.unwrap(o));
		Object root = rootFrom(held);
		if (root == null) {
			jaxbElement = null;
			throw new UnexpectedRootException(getPartName() + ": the mc:AlternateContent at its root gives no root it can hold, of "
					+ held.size() + " elements in the branch read", stored.isEmpty() ? null : stored.get(0));
		}
		if (root instanceof org.jvnet.jaxb.lang.Child) ((org.jvnet.jaxb.lang.Child) root).setParent(null);
		jaxbElement = (E) root;
		ResolvedAlternateContent record = McSplice.rootRecord(element, branch);
		resolvedAlternateContent.add(record);
		McSplice.addIgnorable(jaxbElement, McSplice.ignorablePrefixes(Collections.singletonList(record)));
		log.warn(getPartName() + ": mc:AlternateContent at the root, read as Word reads it; a save writes the part without it");
		return element;
	}

	/**
	 * A root that is neither the part's own nor an mc:AlternateContent: nothing here, as Word hasn't been asked about one
	 * outside the main document part.
	 *
	 * @since 17.3.6
	 */
	protected void resolveOtherRoot() throws JAXBException {
	}

	/**
	 * The root a branch at the part's root gives it: the one object of the part's own class, else null. A part with more to say
	 * says it here.
	 *
	 * @since 17.3.6
	 */
	protected Object rootFrom(List<Object> held) {
		Class<?> own = rootClass();
		Object root = null;
		for (Object o : held) {
			if (own != null && own.isInstance(o)) {
				if (root != null) return null; // two, unmeasured outside the main part
				root = o;
			}
		}
		return root;
	}

	/** The class this part holds, from the type its class declares; null where it doesn't name one. */
	private Class<?> rootClass() {
		for (Class<?> c = getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
			java.lang.reflect.Type t = c.getGenericSuperclass();
			if (t instanceof java.lang.reflect.ParameterizedType) {
				java.lang.reflect.Type a = ((java.lang.reflect.ParameterizedType) t).getActualTypeArguments()[0];
				if (a instanceof Class) return (Class<?>) a;
			}
		}
		return null;
	}

	/**
	 * CR-051 section 11.3: each {@code w:sdt} directly in a branch, delivered as a DOM element by
	 * the unmarshal this listener served, is bound by the kind its container asks for, with an
	 * unmarshaller of this part's own (so its listener records what is nested in the control:
	 * further such elements, bound in their turn, and block-level elements, which are returned
	 * for the splice).
	 *
	 * @return the block-, row- and cell-level elements found inside the controls bound
	 * @since 17.3.4
	 */
	protected List<AlternateContent> bindBranchSdts(Unmarshaller.Listener listener) {
		List<AlternateContent> nested = new ArrayList<AlternateContent>();
		if (!(listener instanceof Docx4jUnmarshallerListener)) return nested;
		List<AlternateContent> pending = ((Docx4jUnmarshallerListener) listener).takeBranchSdtElements();
		if (pending.isEmpty()) return nested;
		try {
			Unmarshaller u = getConfiguredUnmarshaller(false);
			Docx4jUnmarshallerListener inner = (Docx4jUnmarshallerListener) u.getListener();
			int n = 0;
			for (int round = 0; !pending.isEmpty() && round < 64; round++) {
				n += McBranchSdt.rebind(pending, u);
				nested.addAll(inner.takeBlockLevelElements());
				pending = inner.takeBranchSdtElements();
			}
			if (log.isDebugEnabled()) log.debug(n + " w:sdt directly in an mc:AlternateContent branch bound by their containers' kinds");
		} catch (JAXBException e) {
			log.warn("Couldn't bind w:sdt directly in an mc:AlternateContent branch: " + e.getMessage());
		}
		return nested;
	}

	/**
	 * As {@link #resolveAlternateContent(Unmarshaller.Listener)}, for elements already taken from
	 * the listener (a binder path matches their Choices' Requires by URI first).
	 *
	 * @since 17.3.4 (CR-051 phase 1)
	 */
	protected List<ResolvedAlternateContent> resolveAlternateContent(List<AlternateContent> found) {
		if (found == null || found.isEmpty()) return Collections.emptyList();
		// an element directly inside another's branch counts by the container it would stand in
		// once that one is resolved (McSplice.effectiveContainer): in a run or a paragraph, it is
		// not in scope
		List<AlternateContent> inScope = new ArrayList<AlternateContent>(found.size());
		for (AlternateContent ac : found) {
			if (McSplice.inScope(McSplice.effectiveContainer(ac))) inScope.add(ac);
		}
		found = inScope;
		if (found.isEmpty()) return Collections.emptyList();
		String name = this.getPartName() == null ? this.getClass().getSimpleName() : this.getPartName().getName();
		McLoadMode mode = McLoadMode.of(this.getPackage());
		if (mode == McLoadMode.PRESERVE) {
			// every element stays whole, at block, row and cell level (CR-051 phase 2); the
			// consumers choose a branch at use
			log.info(name + ": " + found.size() + " mc:AlternateContent at block, row or cell level kept whole ("
					+ McLoadMode.PROPERTY + "=preserve)");
			return Collections.emptyList();
		}
		List<ResolvedAlternateContent> records = McSplice.apply(found, McSplice.WORD_READS);
		if (records.isEmpty()) {
			log.info(name + ": " + found.size() + " mc:AlternateContent at block, row or cell level not resolved");
			return records;
		}
		resolvedAlternateContent.addAll(records);
		McSplice.addIgnorable(jaxbElement, McSplice.ignorablePrefixes(records));
		log.info(name + ": " + records.size() + " of " + found.size()
				+ " mc:AlternateContent at block, row or cell level resolved as Word reads them ("
				+ McLoadMode.PROPERTY + "=word)");
		return records;
	}
    
	/**
	 * An Unmarshaller configured with our event handler and listener.
	 * 
	 * @param eventHandlerContinue
	 * @return
	 * @throws JAXBException
	 */
	protected Unmarshaller getConfiguredUnmarshaller(boolean eventHandlerContinue) throws JAXBException {
		return getConfiguredUnmarshaller(eventHandlerContinue, null);
	}

	/**
	 * As {@link #getConfiguredUnmarshaller(boolean)}, for unmarshalling from this reader: the
	 * listener resolves each {@code mc:Choice}'s {@code Requires} by URI through the reader's
	 * namespace context (CR-046).
	 *
	 * @since 17.3.4
	 */
	protected Unmarshaller getConfiguredUnmarshaller(boolean eventHandlerContinue, XMLStreamReader reader) throws JAXBException {
		
		Unmarshaller u = jc.createUnmarshaller();
		
		JaxbValidationEventHandler eventHandler = new JaxbValidationEventHandler();
		eventHandler.setContinue(eventHandlerContinue);
		u.setEventHandler(eventHandler);
		
		Unmarshaller.Listener docx4jUnmarshallerListener = new Docx4jUnmarshallerListener(this, reader);
		u.setListener(docx4jUnmarshallerListener);
		
		return u;		
	}
	
    /**
	 * Unmarshal XML data from the specified InputStream and return the
	 * resulting content tree. Validation event location information may be
	 * incomplete when using this form of the unmarshal API.
	 * 
	 * <p>
	 * Implements <a href="#unmarshalGlobal">Unmarshal Global Root Element</a>.
	 * 
	 * @param is
	 *            the InputStream to unmarshal XML data from
	 * @return the newly created root object of the java content tree
	 * 
	 * @throws JAXBException
	 *             If any unexpected errors occur while unmarshalling
	 */
    public E unmarshal( java.io.InputStream is ) throws JAXBException {

		String transformParts = Docx4jProperties.getProperty("docx4j.jaxb.preprocess.always");
		boolean transformFirst = this.getPackage().isWasStrict() || 
				(transformParts!=null 
				&& transformParts.contains(this.getClass().getSimpleName()));
    	
		try {
	        if (transformFirst) {
	        	log.info("Preprocessing (transforming) this part");
	        	
				preprocess(is, true); // try to continue, since we've transformed
				
				return jaxbElement;
	        }
	        									
			try {
				XMLStreamReader xsr = inputStreamToXSR(is);
				Unmarshaller u = getConfiguredUnmarshaller(false, xsr);
				jaxbElement = (E) XmlUtils.unwrap(u.unmarshal( xsr ));
				
				// unmarshalled, so no need to flag for later.
				this.getPackage().getDrawingPropsIdTracker().deregisterPart(this);
				resolveAlternateContent(u.getListener()); // CR-051 section 3.2
				
			} catch (UnmarshalException ue) {
				log.error(ue.getMessage(), ue);
				
				if (XmlUtils.isEntityError(ue)) {
					
					/*
						Caused by: javax.xml.stream.XMLStreamException: ParseError at [row,col]:[10,19]
						Message: The entity "xxe" was referenced, but not declared.
							at com.sun.org.apache.xerces.internal.impl.XMLStreamReaderImpl.next(Unknown Source)
							at com.sun.xml.internal.bind.v2.runtime.unmarshaller.StAXStreamConnector.bridge(Unknown Source)
						 */
					throw ue;
				}
				
				if (is.markSupported() ) {
					// When reading from zip, we use a ByteArrayInputStream,
					// which does support this.
				
					log.info("encountered unexpected content; pre-processing");
										
					try {
						is.reset();
					} catch (IOException e) {
						throw new JAXBException("Preprocessing exception", e);
					}
					preprocess(is, true);
											
				} else {
					throw new UnmarshalException("Mark not supported",ue);
				}
			}
			

		} catch (XMLStreamException e1) {
			throw new JAXBException(e1);
		}
		return jaxbElement;
    	
    }

	/**
	 * Transform the content through mcPreprocessorXslt 
	 * @param is
	 * @param eventHandlerContinue
	 * @throws JAXBException
	 */
	protected void preprocess(InputStream is, boolean eventHandlerContinue) throws JAXBException {

		// Internally here, we want to unmarshall a DOM node (as opposed to a JAXBResult), since we can set a listener on DOM input.
		try {
			Unmarshaller u = getConfiguredUnmarshaller(eventHandlerContinue);
			jaxbElement = (E) XmlUtils.unwrap(
					u.unmarshal( 
							transformToDom(is) ));
			// unmarshalled, so no need to flag for later.
			this.getPackage().getDrawingPropsIdTracker().deregisterPart(this);
			resolveAlternateContent(u.getListener()); // CR-051 section 3.2
			
		} catch (Exception e) {
			throw new JAXBException("Preprocessing exception", e);
		}
	}	
	
	/**
	 * Prepare input by transforming via mcPreprocessorXslt,
	 * outputting a DOM node, which we can use docx4jUnmarshallerListener on.
	 * 
	 * @param xsr
	 * @return
	 * @throws FactoryConfigurationError
	 * @throws JAXBException
	 */
	protected org.w3c.dom.Document transformToDom(final XMLStreamReader xsr)
			throws FactoryConfigurationError, JAXBException {

		org.w3c.dom.Document doc = null;
		try {

			Templates preprocessorXslt = JaxbValidationEventHandler.getPreprocessor(this.getPackage());
			DOMResult result = new DOMResult();

			// a reader can't be read twice, so how deep the part is can't be found on this thread first:
			// on a stack sized for the depth limit (transformToDom(InputStream) is the one to use)
			org.docx4j.utils.DeepStack.transform(new StAXSource(xsr),
					preprocessorXslt, preprocessorParameters(), result);
			doc = (org.w3c.dom.Document) result.getNode();
			McBranchSdt.rename(doc); // CR-051 section 11.3
			if (log.isDebugEnabled()) {
				log.debug("Transformation result:");
				log.debug(XmlUtils.w3CDomNodeToString(doc));
			}
		} catch (Exception e) {
			throw new JAXBException("Preprocessing exception", e);
		}
		return doc;
	}

	/**
	 * Prepare input by transforming via mcPreprocessorXslt, outputting a DOM node, which we can use
	 * docx4jUnmarshallerListener on.
	 *
	 * <p>The stylesheet recurses once per level of the part's nesting, in more stack a level than a 1 MB thread has
	 * for the deepest part the parsers accept.  So the transform runs on this thread while the part, counted as it
	 * is read, is nested no deeper than a threshold; a part which proves deeper is read again from where the
	 * stream was, and transformed on a thread with stack for it ({@link org.docx4j.utils.DeepStack#fromStream}).</p>
	 *
	 * @param is the part's XML; where it supports mark and reset (the zip store's streams do), it is read on this
	 *           thread first
	 * @since 17.3.8
	 */
	protected org.w3c.dom.Document transformToDom(InputStream is)
			throws FactoryConfigurationError, JAXBException {

		org.w3c.dom.Document doc = null;
		try {

			final Templates preprocessorXslt = JaxbValidationEventHandler.getPreprocessor(this.getPackage());
			final Map<String, Object> parameters = preprocessorParameters();

			doc = org.docx4j.utils.DeepStack.fromStream("mc-preprocessor", is,
					new org.docx4j.utils.DeepStack.Readers() {
						@Override
						public XMLStreamReader open(InputStream stream) throws Exception {
							return inputStreamToXSR(stream);
						}
					},
					new org.docx4j.utils.DeepStack.StreamWork<org.w3c.dom.Document>() {
						@Override
						public org.w3c.dom.Document from(XMLStreamReader xsr) throws Exception {
							DOMResult result = new DOMResult();
							XmlUtils.transform(new StAXSource(xsr), preprocessorXslt, parameters, result);
							return (org.w3c.dom.Document) result.getNode();
						}
					});
			McBranchSdt.rename(doc); // CR-051 section 11.3
			if (log.isDebugEnabled()) {
				log.debug("Transformation result:");
				log.debug(XmlUtils.w3CDomNodeToString(doc));
			}
		} catch (Exception e) {
			throw new JAXBException("Preprocessing exception", e);
		}
		return doc;
	}

	protected XMLStreamReader inputStreamToXSR(InputStream is) throws XMLStreamException {

		/* To avoid possible XML External Entity Injection attack,
		 * we need to configure the processor.
		 * 
		 * We use STAX XMLInputFactory to do that.
		 * 
		 * createXMLStreamReader(is) is 40% slower than unmarshal(is).
		 * 
		 * But it seems to be the best we can do ... 
		 * 
		 *   org.w3c.dom.Document doc = XmlUtils.getNewDocumentBuilder().parse(is)
		 *   unmarshal(doc)
		 * 
		 * ie DOM is 5x slower than unmarshal(is)
		 * 
		 */

		// Guard against XXE
	    XMLInputFactory xif = StaXInputFactoryUtils.getXMLInputFactory();  
		// a w:sdt directly in an mc branch arrives as a DOM element, to bind by its container (CR-051 section 11.3);
		// xsi:nil hidden, as Word ignores it (17.3.8, CR-089 phase 9: XsiNil).  McBranchSdt's reader stays outermost.
		return McBranchSdt.wrap(org.docx4j.jaxb.XsiNil.hide(xif.createXMLStreamReader(is)));
		
	}
	
    
    public E unmarshal(org.w3c.dom.Element el) throws JAXBException {

		try {
			// a caller's DOM: each w:sdt directly in a branch is renamed for the unmarshal (CR-051
			// section 11.3) and put back after it (JAXB copies the subtree it keeps); xsi:nil likewise
			// taken off and put back (17.3.8, CR-089 phase 9: Word ignores it)
			List<org.w3c.dom.Element> renamed = McBranchSdt.rename(el);
			List<org.docx4j.jaxb.XsiNil.Removed> nils = org.docx4j.jaxb.XsiNil.strip(el);
			try {
				Unmarshaller u = getConfiguredUnmarshaller(false);
				jaxbElement = (E) XmlUtils.unwrap(u.unmarshal( el ) );
				
				// unmarshalled, so no need to flag for later.
				this.getPackage().getDrawingPropsIdTracker().deregisterPart(this);
				resolveAlternateContent(u.getListener()); // CR-051 section 3.2
				
			} catch (UnmarshalException ue) {
				log.info("encountered unexpected content; pre-processing");
				try {
					org.w3c.dom.Document doc;
					if (el instanceof org.w3c.dom.Document) {
						doc = (org.w3c.dom.Document) el;
					} else {
						// Hope for the best. Dodgy though; what if this is
						// being used on something deep in the tree?
						// TODO: revisit
						doc = el.getOwnerDocument();
					}
					// eventHandler.setContinue(true);
					// JAXBResult result = XmlUtils.prepareJAXBResult(jc);
					DOMResult result = new DOMResult();
					Templates mcPreprocessorXslt = JaxbValidationEventHandler
							.getMcPreprocessor();
					org.docx4j.utils.DeepStack.transform(doc, mcPreprocessorXslt, null, result);
					McBranchSdt.rename(result.getNode()); // CR-051 section 11.3
					
					Unmarshaller u = getConfiguredUnmarshaller(true);
					jaxbElement = (E) XmlUtils.unwrap(
							u.unmarshal(
									(org.w3c.dom.Document) result.getNode() ));
					
					// unmarshalled, so no need to flag for later.
					this.getPackage().getDrawingPropsIdTracker().deregisterPart(this);
					resolveAlternateContent(u.getListener()); // CR-051 section 3.2
					
				} catch (Exception e) {
					throw new JAXBException("Preprocessing exception", e);
				}
			} finally {
				org.docx4j.jaxb.XsiNil.restore(nils);
				McBranchSdt.restore(renamed);
			}
			return jaxbElement;
			
		} catch (JAXBException e) {
			log.error(e.getMessage(), e);
			throw e;
		}
	}	
    

    public boolean isContentEqual(Part other) throws Docx4JException {

		log.debug("Comparing " + getPartName().getName() + " : " + other.getPartName().getName() );
    	
    	if (!(other instanceof JaxbXmlPart)) {
    		log.debug(other.getPartName().getName() + " is not a JaxbXmlPart");
    		return false;
    	}
    	
    	/* Implementation notes: Either we implement
    	 * a notion of equality for all content trees
    	 * (ie wml, dml etc), or we marshal to something
    	 * and compare that.
    	 * 
    	 * Let's take the marshal approach.
    	 * 
    	 * Question becomes, what is it most efficient
    	 * to marshal to?
    	 * 
    	 * Looking at JAXB, probably SAX or a stream.
    	 * 
    	 * Then we want an equality test for one of those,
    	 * which returns as soon as inequality is established.
    	 * 
    	 * diffx contains a method boolean equivalent(InputStream xml1, InputStream xml2)
    	 * which will do what we want.
    	 * 
    	 * We marshal to an output stream, then need a 
    	 * way to get an input stream from that.
    	 * 
    	 * Since for now I'm just going to use a byte array for that
    	 * (though pipes would be more efficient and possibly worth it for large 
    	 * MainDocumentPart - calling code could just assume that part is different
    	 * though?),
    	 * I'll just test the equality of the byte arrays
    	 * and be done with it. 
    	 */
    	ByteArrayOutputStream baos = new ByteArrayOutputStream(); 
    	ByteArrayOutputStream baos2 = new ByteArrayOutputStream(); 
    	try {
        	marshal(baos);
			((JaxbXmlPart)other).marshal(baos2);
		} catch (JAXBException e) {
			throw new Docx4JException("Error marshalling parts", e);
		}
    	
    	return java.util.Arrays.equals(baos.toByteArray(), baos2.toByteArray());

    }
	
}
