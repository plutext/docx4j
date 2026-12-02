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

package org.docx4j.openpackaging.parts;


import java.io.InputStream;
import java.util.List;
import java.util.Locale;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.transform.TransformerException;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;

import org.docx4j.org.apache.xpath.CachedXPathAPI;
import org.docx4j.org.apache.xpath.objects.XBoolean;
import org.docx4j.org.apache.xpath.objects.XObject;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.NamespacePrefixMappings;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.exceptions.InvalidFormatException;
import org.docx4j.utils.XPathFactoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Text;
import org.w3c.dom.traversal.NodeIterator;

/** OPC Parts are either XML, or binary (or text) documents.
 * 
 *  Most are XML documents.
 *  
 *  docx4j aims to represent XML parts using JAXB.  However, 
 *  at present there are some parts for which we don't have
 *  JAXB representations. 
 *  
 *  Until such time as a JAXB representation for an XML Part exists,
 *  the Part should extend this class.   
 *  
 * */
public abstract class XmlPart extends Part {
	
	protected static Logger log = LoggerFactory.getLogger(XmlPart.class);	
	
	public XmlPart(PartName partName) throws InvalidFormatException {
		super(partName);
	}

	public XmlPart() throws InvalidFormatException {
		super();
	}

	/**
	 * This part's XML contents.  Not guaranteed to be up to date.
	 * Whether it is or not will depend on how the class which extends
	 * Part chooses to treat it.  It may be that the class uses some
	 * other internal representation for its data. 
	 */
	protected Document doc;
	
	private static XPath xPath = XPathFactoryUtil.newXPath();
//	private static Pattern p = Pattern.compile("\\[.*\\]");
	

	public void setDocument(InputStream is) throws Docx4JException {
		try {
            DocumentBuilder documentBuilder = XmlUtils.getNewDocumentBuilder();  
            doc = documentBuilder.parse(is);
            discardCacheXPathObject(); // its DTM is of the old document (issue 703)
		} catch (Exception e) {
			throw new Docx4JException("Problems parsing InputStream for part " + this.getPartName().getName(), e);
		} 
	}	

	public void setDocument( org.w3c.dom.Document doc ) {
		this.doc = doc;
		discardCacheXPathObject(); // its DTM is of the old document (issue 703)
	}
	
	/** @since 17.3.8 */
	@Override
	public boolean isContentMissing() {
		return super.isContentMissing() && doc == null;
	}

	/**
	 * @throws org.docx4j.openpackaging.exceptions.PartContentMissingException (unchecked) where the package this part was
	 * loaded from names the part in a relationship but doesn't hold it ({@link #isContentMissing()}); until 17.3.8
	 * such a package didn't load ("Problems parsing InputStream for part").
	 */
	public abstract Document getDocument() throws Docx4JException;
	
	/**
	 * Get the XML as a String.
	 * @throws Docx4JException 
	 * 
	 * @since 3.0.1
	 */
	public String getXML() throws Docx4JException {
		return XmlUtils.w3CDomNodeToString(getDocument());
	}
	
	/**
	 * Note: If the result is an empty node-set, it will be converted to an
	 * empty string, rather than null.
	 * 
	 * @param xpathString
	 * @param prefixMappings
	 * @return
	 * @throws Docx4JException
	 */
	public String xpathGetString(String xpathString, String prefixMappings)  throws Docx4JException {
		
		try {
			
			String result;
			synchronized(xPath) {
				// CR-054: a context for this evaluation, the binding's mappings first
				xPath.setNamespaceContext(NamespacePrefixMappings.of(prefixMappings));
				result = xPath.evaluate(xpathString, doc );
				if (result.equals("") && log.isWarnEnabled()) {
					// Provide diagnostics as to cause of '' result 
					NodeList nl = (NodeList) xPath.evaluate(xpathString, doc, XPathConstants.NODESET );
					if (nl.getLength()==0) {
						// empty node-set is converted to empty string
						log.warn("No match for " + xpathString + " so result is empty string");
					} else {
						log.debug(xpathString + " ---> '" + result + "'");
					}
				} else {
					log.debug(xpathString + " ---> '" + result + "'");
				}
			}
			return result;
		} catch (Exception e) {
			throw new Docx4JException("Problems evaluating xpath '" + xpathString + "'", e);
		}
	}
	
	private CachedXPathAPI cachedXPathAPI = null;
	
	/**
	 * The CachedXPathAPI, made once per part. The prefix resolver is passed per evaluation
	 * (CR-054), so no mappings are registered here.
	 */
	private void setupCache() {
		
		if (cachedXPathAPI==null) {
			cachedXPathAPI = new CachedXPathAPI();
		}
	}
	
	/**
	 * (Unless you are using Saxon as your XPath implementation (XPathFactoryUtil.setxPathFactory))
	 * this uses org.apache.xpath.CachedXPathAPI for better performance, since Apache's old XPathAPI class, 
	 * have the drawback of instantiating a new XPathContext 
	 * (and thus building a new DTMManager, and new DTMs) each time it was called. 
	 * XPathAPIObject instead retains its context as long as the object persists, 
	 * reusing the DTMs. 
	 * 
	 * If you are using Saxon, then the cache won't be used.
	 *
	 * The DTM of the document is kept between calls (with xalan-interpretive 11.0.1 or later, whose
	 * CachedXPathAPI caches it: issue 703) until discardCacheXPathObject(), which setDocument and
	 * setNodeValueAtXPath call;
	 * after changing the document's DOM in place any other way, call it yourself.
	 * 
	 * @see discardCacheXPathObject

	 * @param xpath
	 * @param prefixMappings
	 * @return
	 * @throws Docx4JException
	 * @since 3.3.1
	 */
	public synchronized String cachedXPathGetString(String xpath, String prefixMappings) throws Docx4JException {

		
		if (xPath.getClass().getName().equals("net.sf.saxon.xpath.XPathEvaluator")) {
			return xpathGetString( xpath, prefixMappings);
		}
		
		// eg org.apache.xpath.jaxp.XPathImpl
		
		setupCache();
				
		try {
			
			XObject xo = cachedXPathAPI.eval(doc, xpath, NamespacePrefixMappings.of(prefixMappings));

			if (Docx4jProperties.getProperty("docx4j.openpackaging.parts.XmlPart.cachedXPathGetString.heuristic", true) ) {
				
				if (log.isDebugEnabled()) {
					log.debug("may use cachedXPathGetString.heuristic for: " + xpath);
				}
				
				String trimmedXPath = xpath.trim();
	 
//				// Detect =, <, > inside [  ] 
//				// eg count(*[@foo='1'])
//				boolean complexCase = false;
//				Matcher m = p.matcher(xpath);		
//				while (m.find() && !complexCase) {
//					if (m.group().contains("=")
//							|| m.group().contains("<")
//							|| m.group().contains(">")
//							) {
//						log.debug("Complex case " + m.group());
//						complexCase = true;
//					}
//				}
				
	//			if (complexCase) {
	//
	//				// fall through to catch handling
				
					// this is commented out because although the above regex works 
					// fine, the extra complexity and time is probably not warranted
	//				
	//			} else 
					if (trimmedXPath.startsWith("boolean")
						|| trimmedXPath.startsWith("not")) {
					
					/* Conservative in what we handle as boolean here, since 
					 * per https://www.w3.org/TR/xpath/#section-Boolean-Functions
					 * numbers, node-sets and strings all convert to boolean,
					 * which often isn't what you want.
					 * 
					 * NB: This would still match something like:
					 * 
					 *    boolean(//foo) + string(//fileNumber[1])
					 *    
					 * which is NaN, which evaluates to false.
					 */
										
					try {
						if (xo.bool(cachedXPathAPI.getXPathContext())) {
							return "true";
						} else {
							return "false";					
						}
					} catch (org.docx4j.org.apache.xpath.XPathException e) {
						log.debug(e.getMessage());
						// handle below
					}
						
				} else if (trimmedXPath.startsWith("count(")) {
	
					/*
					 * Consider:
					 * 
					 *     count(path1) > 0 or count(path2 > 0)  which is boolean
					 * 
					 * versus
					 * 
					 *     count(path1 or path2) which is number
					 * 
					 * Let's not try to tell which we want here.
					 */
					if (xpath.contains("=")
							|| xpath.contains(">")
							|| xpath.contains("<")
							) {
						
						log.debug("complex path detected: " + xpath);
						// fall through to catch handling
							
					} else {
						// Reasonably confident this is a number
						try {
							double d = xo.num(cachedXPathAPI.getXPathContext());
							if (xpath.trim().startsWith("count(")
									&& /* it looks like it should be an integer */ d == Math.rint(d)) {
								return "" + Math.round(d); // convert eg 2.0
								
							} else {
								return "" + d;
							}
						} catch (org.docx4j.org.apache.xpath.XPathException e) {
							log.debug(e.getMessage());
							// handle below
						}
					}
				}
				
			}
			
			try {
				// This is our usual case...
				// get the first node or null, from NodeSetDTM
				Node result;
				if (log.isDebugEnabled() /* verify just a single result */) {
					NodeIterator ni = xo.nodeset();
					result = ni.nextNode();
					Node nextNode = ni.nextNode();
					if (nextNode!=null) {
						log.debug( xpath + " returned multiple results. Did you intend that?");
						//log.debug(nextNode.getTextContent());
					}
				} else {
					result = xo.nodeset().nextNode();
				}
			    
				if (result==null) {
					log.debug(xpath + " returned null; returning empty string");
					return "";
				}				
				
				return result.getTextContent();
				
			} catch (org.docx4j.org.apache.xpath.XPathException e) {
								
				/* Here we handle the cases where the result is not a nodelist
				 * 
				 * 
				    error(XPATHErrorResources.ER_CANT_CONVERT_TO_NODELIST,
				          new Object[]{ getTypeString() });  //"Can not convert "+getTypeString()+" to a NodeList!");
				          
				    which uses eg org.apache.xpath.res XPATHErrorResources_de
				    
				  { ER_CANT_CONVERT_TO_NODELIST,
				      "{0} kann nicht in NodeList konvertiert werden!"},
				 */
				
				if (e.getMessage().contains("#BOOLEAN") ) {
										
					log.debug("Fallback handling XPath of form: " + xpath + " in case of " + e.getMessage() );
					if (xo.bool(cachedXPathAPI.getXPathContext())) {
						// Note: XObject.bool() always returns false, which would be a worry,
						// but this uses subclass org.docx4j.org.apache.xpath.objects.XBoolean
						// (found in our xalan-interpretive jar) 
						return "true";
					} else {
						return "false";					
					}
				} else if (e.getMessage().contains("#NUMBER") ) { 

					log.debug("Fallback handling XPath of form: " + xpath  + " in case of " + e.getMessage() );
					double d = xo.num(cachedXPathAPI.getXPathContext());
					if (xpath.trim().startsWith("count(")
							&& /* it looks like it should be an integer */ d == Math.rint(d)) {
						return "" + Math.round(d); // convert eg 2.0
						
					} else {
						return "" + d;
					}
				} else if (e.getMessage().contains("#STRING") ) { 

					log.debug("Fallback handling XPath of form: " + xpath  + " in case of " + e.getMessage() );
					return xo.xstr(cachedXPathAPI.getXPathContext()).toString();
				} else {
					log.error(e.getMessage());
					log.error("Handle XPath of form: " + xpath);
					throw e;
				}
				
			}
			
			
		} catch (TransformerException e) {
			log.error(System.getProperty("java.vendor"));
			log.error(System.getProperty("java.version"));
			log.error(Locale.getDefault().toString());				
			throw new Docx4JException("Exception executing " + xpath, e);
		}
	}	
	
	/**
	 * For OpenDope Conditions, use XPath's conversion rules for boolean rather than Java's, since
	 * XPath's define useful behaviour for node-set and number.  Note that this changes behaviour 
	 * for string, since XPath only returns false if the string is zero length.
	 *   
	 * Whether this is used is controlled by property opendope.conditions.Xpathref.XPathBoolean
	 * which defaults to false (to preserve existing behaviour).
	 * 
	 * (Unless you are using Saxon as your XPath implementation (XPathFactoryUtil.setxPathFactory))
	 * this uses org.apache.xpath.CachedXPathAPI for better performance, since Apache's old XPathAPI class, 
	 * have the drawback of instantiating a new XPathContext 
	 * (and thus building a new DTMManager, and new DTMs) each time it was called. 
	 * XPathAPIObject instead retains its context as long as the object persists, 
	 * reusing the DTMs. 
	 * 
	 * If you are using Saxon, then the cache won't be used.
	 *
	 * The DTM of the document is kept between calls (with xalan-interpretive 11.0.1 or later, whose
	 * CachedXPathAPI caches it: issue 703) until discardCacheXPathObject(), which setDocument and
	 * setNodeValueAtXPath call;
	 * after changing the document's DOM in place any other way, call it yourself.
	 * 
	 * @see discardCacheXPathObject

	 * @param xpath
	 * @param prefixMappings
	 * @return
	 * @throws Docx4JException
	 * @since 11.5.5
	 */
	public synchronized boolean cachedXPathGetBoolean(String xpath, String prefixMappings) throws Docx4JException {

		// @since 11.5.9, standardise on property names starting with docx4j, not org.docx4j
		String approach = Docx4jProperties.getProperty("opendope.conditions.Xpathref.XPathBoolean");
		if (approach==null) {
			approach = Docx4jProperties.getProperty("org.opendope.conditions.Xpathref.XPathBoolean", "false");
		}
		String booleanXPath = xpath;
		if (approach.equals("cast1")
				|| approach.equals("true") ) {

			// Use XPath 1.0 conversion rules for boolean.
			// Notably:-
			//   string: false only for empty string.  ie the string "false" would return true!
			//   node-set: true if non-empty
			//   number: true if greater than zero
		
			booleanXPath = "boolean(" + xpath.trim() + ")";		
			// always force XPath boolean handling;
			// if we only did it in cases which don't start with boolean|not,
			// how would we catch, for example: boolean(//foo) + string(//fileNumber[1])		
			
		} else if (approach.equals("cast2") ) {
			String prefix = NamespacePrefixMappings.of(prefixMappings).getPrefix("http://www.w3.org/2001/XMLSchema");
			if (prefix==null) {
				// can't honour intended cast
				log.debug("http://www.w3.org/2001/XMLSchema not in " + prefixMappings);
				throw new Docx4JException("Can't cast expression to boolean using XPath 2.0 semantics because namespace not provided");
			} else {
				booleanXPath = prefix + ":boolean(" + xpath.trim() + ")";		
			}
			
		} else {
			log.error("Shouldn't happen");
		}
		
		
		if (xPath.getClass().getName().equals("net.sf.saxon.xpath.XPathEvaluator")) {
			return xpathGetAsBoolean( booleanXPath, prefixMappings);
		}
		
		// eg org.apache.xpath.jaxp.XPathImpl		
		setupCache();

		XObject xo;
		try {
			xo = cachedXPathAPI.eval(doc, booleanXPath, NamespacePrefixMappings.of(prefixMappings));
		} catch (TransformerException e) {
			log.error(System.getProperty("java.vendor"));
			log.error(System.getProperty("java.version"));
			log.error(Locale.getDefault().toString());				
			throw new Docx4JException("Exception executing " + xpath + "; " + e.getMessage(), e);
		}
		
		if (xo instanceof XBoolean) {
			return ((XBoolean)xo).bool();
		} else {
			throw new Docx4JException("XPath " + booleanXPath + " evaluated to " + xo.getClass().getName() + ", not boolean.");
		}
		
	}	
	
	/**
	 * @param xpathB
	 * @param prefixMappings
	 * @return
	 * @throws Docx4JException
	 * @since 11.5.5
	 */
	public boolean xpathGetAsBoolean(String xpathB, String prefixMappings)  throws Docx4JException {
		
		Object result;
		synchronized(xPath) {
			NamespacePrefixMappings context = NamespacePrefixMappings.of(prefixMappings); // CR-054
			xPath.setNamespaceContext(context);
			try {
				result = xPath.evaluate(xpathB, doc, XPathConstants.BOOLEAN );
			} catch (XPathExpressionException e) {

				// Try to support legacy implementation migrating to XPath 2.0
				// which hit Saxon's "cannot compare xs:boolean to xs:string"
				// TODO this isn't going to help with something like "//Sender[@class='1']/id"
				// or "string(//fileNumber[1])= 'xxxx' and string(//fileNumber[1])= 'xxxx'"
				int pos = xpathB.indexOf("=")+1;
				if (e.getMessage().toLowerCase().contains("cannot compare xs:boolean to xs:string")
						&& pos>0) {

					
			    	 // @since 11.5.9, standardise on property names starting with docx4j, not org.docx4j
					String setting = Docx4jProperties.getProperty("docx4j.openpackaging.parts.XmlPart.xpath2.typechecking");
					if (setting ==null) {
						setting = Docx4jProperties.getProperty("org.docx4j.openpackaging.parts.XmlPart.xpath2.typechecking", "strict");
					}
					
					if (setting.equals("strict")) {
						// usual Saxon behaviour
						throw new Docx4JException("Exception executing " + xpathB + ";" + e.getMessage(), e);					
					}
					
					String prefix = context.getPrefix("http://www.w3.org/2001/XMLSchema");
					if (setting.equals("cast2")) {
						if (prefix==null) {
							// can't honour intended cast
							log.debug("http://www.w3.org/2001/XMLSchema not in " + prefixMappings);
							throw new Docx4JException("Can't cast string to boolean using XPath 2.0 semantics while handling exception executing " + xpathB + ";" + e.getMessage(), e);
						} else {
							log.debug("Casting string to boolean using XPath 2.0 semantics");
							xpathB=xpathB.substring(0, pos) + prefix + ":boolean(" + xpathB.substring(pos) + ")";							
						}
					} else if (setting.equals("cast1")) {				
						log.debug("Casting string to boolean using XPath 1.0 semantics");
						xpathB=xpathB.substring(0, pos) + "boolean(" + xpathB.substring(pos) + ")";
					} else {
						throw new Docx4JException("Unexpected value for property org.docx4j.openpackaging.parts.XmlPart.xpath2.typechecking while handling exception executing " + xpathB, e);						
					}
					log.info("compare xs:boolean to xs:string using " + xpathB);
					try {
						result = xPath.evaluate(xpathB, doc, XPathConstants.BOOLEAN );
					} catch (XPathExpressionException e2) {
						throw new Docx4JException("Exception executing " + xpathB + ";" + e2.getMessage() , e2);
					}
				} else {
				
					throw new Docx4JException("Exception executing " + xpathB + ";" + e.getMessage(), e);
				}
			}
		}
		if (result instanceof XBoolean) {
			return ((XBoolean)result).bool();
		} else if (result instanceof Boolean /* as expected */) {
			return ((Boolean)result).booleanValue();
		} else {
			throw new Docx4JException("XPath " + xpathB + " evaluated to " + result.getClass().getName() + ", not boolean.");
		}
	}
	
	public synchronized void discardCacheXPathObject() {
		
		cachedXPathAPI = null;
	}
	
	public List<Node> xpathGetNodes(String xpathString, String prefixMappings) {
		
		synchronized(xPath) {
			return XmlUtils.xpath(doc, xpathString, NamespacePrefixMappings.of(prefixMappings)); // CR-054
		}		
	}
	
	
	/**
	 * Set the value of the node referenced in the xpath expression.
	 * 
	 * @param xpath
	 * @param value
	 * @param prefixMappings a string such as "xmlns:ns0='http://schemas.medchart'"
	 * @return
	 * @throws Docx4JException
	 */
	public boolean setNodeValueAtXPath(String xpath, String value, String prefixMappings) throws Docx4JException {

		try {
			Node n;
			synchronized(xPath) {
				xPath.setNamespaceContext(NamespacePrefixMappings.of(prefixMappings)); // CR-054
				n = (Node)xPath.evaluate(xpath, doc, XPathConstants.NODE );
			}
			if (n==null) {
				log.debug("xpath returned null");
				return false;
			}
			log.debug(n.getClass().getName());
			
			// Method 1: Crimson throws error
			// Could avoid with System.setProperty("javax.xml.parsers.DocumentBuilderFactory",
			// 		"com.sun.org.apache.xerces.internal.jaxp.DocumentBuilderFactoryImpl");
			//n.setTextContent(value);
			
			// Method 2: crimson ignores
			// n.setNodeValue(value);

			// Method 3: createTextNode, then append it
			// First, need to delete/replace existing text node 
			if (n.getChildNodes() !=null
					&& n.getChildNodes().getLength() > 0) {
				NodeList nodes = n.getChildNodes();
				for (int i = nodes.getLength(); i>0; i--) {
					n.removeChild( nodes.item(i-1));
				}
			}
			Text t = n.getOwnerDocument().createTextNode(value);
			n.appendChild(t);			
			
			discardCacheXPathObject(); // the cache's DTM holds the replaced text node (issue 703)
			return true;
		} catch (Exception e) {
			throw new Docx4JException("Problem setting value at xpath " + xpath);
		} 
		
	}
	
	
    public boolean isContentEqual(Part other) throws Docx4JException {

    	if (!(other instanceof XmlPart))
    		return false;
    	
    	Document doc1 = getDocument();
    	Document doc2 = ((XmlPart)other).getDocument();
    	
    	return doc1.isEqualNode(doc2);

    }
		
}
