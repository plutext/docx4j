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
package org.docx4j.convert.out.html;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Unmarshaller;
import javax.xml.transform.TransformerException;

import org.docx4j.UnitsOfMeasurement;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.common.HiddenText;
import org.docx4j.convert.out.common.XsltCommonFunctions;
import org.docx4j.jaxb.Context;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.listnumbering.Emulator.NumberingResult;
import org.docx4j.model.properties.AdHocProperty;
import org.docx4j.model.properties.Property;
import org.docx4j.model.properties.PropertyFactory;
import org.docx4j.model.properties.paragraph.Indent;
import org.docx4j.model.properties.table.BorderBottom;
import org.docx4j.model.properties.table.BorderLeft;
import org.docx4j.model.properties.table.BorderRight;
import org.docx4j.model.properties.table.BorderTop;
import org.docx4j.model.styles.StyleTree;
import org.docx4j.model.styles.StyleTree.AugmentedStyle;
import org.docx4j.model.styles.Tree;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase;
import org.docx4j.wml.PPrBase.Ind;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.CTVerticalAlignRun;
import org.docx4j.wml.RPr;
import org.docx4j.wml.STBorder;
import org.docx4j.wml.STVerticalAlignRun;
import org.docx4j.wml.Style;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.TblBorders;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Text;
import org.w3c.dom.traversal.NodeIterator;


/** 
 * This class contains static functions that are specific to the HTML xsl-transformation and 
 * are called from docx2html-core.xslt. 
 *  
 */
public class XsltHTMLFunctions {
	
	private static Logger log = LoggerFactory.getLogger(XsltHTMLFunctions.class);
    
	
	/*
		<head><meta http-equiv="Content-Type" content="text/html; charset=utf-8" />
			<style>
				<xsl:comment>

					/#paged media #/ div.header {display: none }
					div.footer {display: none } /#@media print { #/
					<xsl:if
						test="java:org.docx4j.convert.out.common.XsltCommonFunctions.hasDefaultHeader($conversionContext)">
						div.header {display: block; position: running(header) }
					</xsl:if>
					<xsl:if
						test="java:org.docx4j.convert.out.common.XsltCommonFunctions.hasDefaultFooter($conversionContext)">
						div.footer {display: block; position: running(footer) }
					</xsl:if>

					@page { size: A4; margin: 10%; @top-center {
					content: element(header) } @bottom-center {
					content: element(footer) } }


					/#font definitions#/

					/#element styles#/ .del
					{text-decoration:line-through;color:red;}
					<xsl:choose>
						<xsl:when test="/w:document/w:settings/w:trackRevisions">
  					          .ins {text-decoration:none;background:#c0ffc0;padding:1px;}
						</xsl:when>
						<xsl:otherwise>
						  .ins {text-decoration:none;background:#c0ffc0;padding:1px;}
						</xsl:otherwise>
					</xsl:choose>


					/# Word style definitions #/
					<xsl:copy-of
						select="java:org.docx4j.convert.out.html.XsltHTMLFunctions.getCssForStyles( 
		  											$conversionContext)" />

					/# TABLE CELL STYLES #/
					<xsl:variable name="tables" select="./w:body//w:tbl" />
					<xsl:copy-of
						select="java:org.docx4j.convert.out.html.XsltHTMLFunctions.getCssForTableCells( 
		  											$conversionContext, $tables)" />

					
				</xsl:comment>
			</style>

			<xsl:value-of select="$userCSS" disable-output-escaping="yes" />

			<script type="text/javascript">
				<!-- For collapsible content controls -->
				function toggleDiv(divid){
					if(document.getElementById(divid).style.display == 'none'){
						document.getElementById(divid).style.display = 'block';
					}else{
						document.getElementById(divid).style.display = 'none';
					}
				}
								
			</script>
			
			<!-- User script -->
			<xsl:value-of select="$userScript" disable-output-escaping="yes" />
			
		</head>
	 */
	
	public static DocumentFragment appendHeadElement(HTMLConversionContext conversionContext) {
		// There is a similar method for the non XSLT case, in HTMLExporterVisitorDelegate
		
        // Create a DOM document to take the results			
		Document document = XmlUtils.getNewDocumentBuilder().newDocument();
		
	    Element	headEl = document.createElement("head");
		Element meta = document.createElement("meta");
		Element element = null;
		StringBuilder buffer = new StringBuilder(10240);
		
    	document.appendChild(headEl);   
    	
    	// <meta http-equiv="Content-Type" content="text/html; charset=utf-8" />
    	meta.setAttribute("http-equiv", "Content-Type");
    	meta.setAttribute("content", "text/html; charset=utf-8");
    	headEl.appendChild(meta);
    	
    	// <style..
    	element = createStyleElement(conversionContext, document, buffer);
		if (element != null) {
			headEl.appendChild(element);
		}

		
		// <script
		buffer.setLength(0);
		element = createScriptElement(conversionContext, document, buffer);
		if (element != null) {
			headEl.appendChild(element);
		}
		
		DocumentFragment docfrag = document.createDocumentFragment();
		docfrag.appendChild(document.getDocumentElement());

		return docfrag;


	}

	/**
	 * Convert an {@code m:oMath} / {@code m:oMathPara} node to native MathML, so
	 * the XSLT HTML pathway can emit MathML without Microsoft's non-
	 * redistributable OMML2MML.XSL. Called from docx2xhtml-core.xslt; mirrors the
	 * visitor pathway's {@code HTMLExporterVisitorGenerator}. On failure returns
	 * null (the equation is simply omitted from the MathML output), so one exotic
	 * equation never fails the document.
	 *
	 * @since 17.0.4
	 */
	public static DocumentFragment convertMathML(HTMLConversionContext context, NodeIterator ommlNodeIt) {

		Node n = (ommlNodeIt == null) ? null : ommlNodeIt.nextNode();
		if (n == null) {
			return null;
		}
		try {
			String[] enclosing = enclosingRevision(n);
			Unmarshaller u = Context.jc.createUnmarshaller();
			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
			Object jaxb = XmlUtils.unwrap(u.unmarshal(n));

			org.docx4j.convert.out.mathml.OmmlToMathML converter = mathConverter(context);
			if (enclosing != null) {
				converter.setEnclosingRevision("del".equals(enclosing[0]), enclosing[1]);
			}
			org.w3c.dom.Document mathDoc;
			if (jaxb instanceof org.docx4j.math.CTOMathPara) {
				mathDoc = converter.toMathMLDocument((org.docx4j.math.CTOMathPara) jaxb);
			} else if (jaxb instanceof org.docx4j.math.CTOMath) {
				mathDoc = converter.toMathMLDocument((org.docx4j.math.CTOMath) jaxb);
			} else {
				context.getLog().warn("Unexpected math node "
						+ (jaxb == null ? "null" : jaxb.getClass().getName()));
				return null;
			}

			DocumentFragment frag = mathDoc.createDocumentFragment();
			frag.appendChild(mathDoc.getDocumentElement());
			return frag;

		} catch (Exception e) {
			context.getLog().warn("OMML->MathML failed; omitting equation: " + e.getMessage());
			return null;
		}
	}

	/** The WML namespace, as the tracked-change ancestors of an equation are named. */
	private static final String W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	/**
	 * The tracked changes enclosing math node {@code n}, as {kind, author} where kind is
	 * {@code ins} or {@code del}; null where none encloses it.  A deletion wins, as the
	 * enclosing revision of a run does (RevisionsAsRuns.within).
	 */
	private static String[] enclosingRevision(Node n) {
		List<String[]> chain = new ArrayList<String[]>();
		for (Node p = n == null ? null : n.getParentNode(); p != null; p = p.getParentNode()) {
			if (p.getNodeType() != Node.ELEMENT_NODE || !W_NS.equals(p.getNamespaceURI())) continue;
			String name = p.getLocalName();
			if (!"ins".equals(name) && !"del".equals(name)
					&& !"moveTo".equals(name) && !"moveFrom".equals(name)) continue;
			boolean deletion = "del".equals(name) || "moveFrom".equals(name);
			String author = ((Element) p).getAttributeNS(W_NS, "author");
			chain.add(new String[] { deletion ? "del" : "ins", author });
		}
		String kind = null;
		String author = null;
		for (int i = chain.size() - 1; i >= 0; i--) {
			String[] rev = chain.get(i);
			if (kind == null) {
				kind = rev[0];
				author = rev[1];
			} else if (!"del".equals(kind)) {
				kind = rev[0];
				author = rev[1];
			}
		}
		return kind == null ? null : new String[] { kind, author };
	}

	/** The OMML converter set to this conversion's revision view, marking revisions with CSS classes. */
	private static org.docx4j.convert.out.mathml.OmmlToMathML mathConverter(HTMLConversionContext context) {
		org.docx4j.convert.out.mathml.OmmlToMathML converter =
				new org.docx4j.convert.out.mathml.OmmlToMathML().setHtml(true);
		if (context == null) {
			return converter;
		}
		org.docx4j.convert.out.AbstractConversionSettings settings = context.getConversionSettings();
		org.docx4j.openpackaging.packages.WordprocessingMLPackage pkg = context.getWmlPackage();
		if (settings != null && settings.getOpcPackage() instanceof org.docx4j.openpackaging.packages.WordprocessingMLPackage) {
			pkg = (org.docx4j.openpackaging.packages.WordprocessingMLPackage) settings.getOpcPackage();
		}
		return converter.configure(settings, pkg);
	}

	/**
	 * A customised XSLT might just want the <style> element, because it customises
	 * the rest of the <head> element.
	 * 
	 * @param conversionContext
	 * @return
	 */
	public static DocumentFragment appendStyleElement(HTMLConversionContext conversionContext) {
		
        // Create a DOM document to take the results			
		Document document = XmlUtils.getNewDocumentBuilder().newDocument();

		StringBuilder buffer = new StringBuilder(10240);
		
    	// <style..
    	Element element = createStyleElement(conversionContext, document, buffer);
		if (element == null) {
			return null;
		}
		document.appendChild(element);
	
		DocumentFragment docfrag = document.createDocumentFragment();
		docfrag.appendChild(document.getDocumentElement());

		return docfrag;
	}

	/**
	 * A customised XSLT might just want the &lt;script> element, because it customises
	 * the rest of the <head> element.
	 * 
	 * @param conversionContext
	 * @return
	 */
	public static DocumentFragment appendScriptElement(HTMLConversionContext conversionContext) {
		// This method is necessary, since it is how the customised XSLT
		// actually invokes ConversionHTMLScriptElementHandler
		
        // Create a DOM document to take the results			
		Document document = XmlUtils.getNewDocumentBuilder().newDocument();

		StringBuilder buffer = new StringBuilder(10240);
		
    	// <script..
    	Element element = createScriptElement(conversionContext, document, buffer);
		if (element == null) {
			return null;
		}
		document.appendChild(element);
	
		DocumentFragment docfrag = document.createDocumentFragment();
		docfrag.appendChild(document.getDocumentElement());

		return docfrag;

	}
	
	private static Element createStyleElement(HTMLConversionContext conversionContext, Document document, StringBuilder buffer) {

		String userCSS = conversionContext.getUserCSS();
		
		boolean hasDefaultHeader = false;
		boolean hasDefaultFooter = false;

		//TODO: This doesn't quite work as the defaultHeader and defaultFooter are per section,
    	//but this definition is on the document level. 
    	//To access the first section, we have to call first a next() and later return to start()
    	// NB the caller must have positioned the section iterator on the first
    	// section (the XSLT pathway's moveNextSection; the visitor delegate's
    	// next()/start() around its call)
    	hasDefaultHeader = XsltCommonFunctions.hasDefaultHeader(conversionContext);
    	hasDefaultFooter = XsltCommonFunctions.hasDefaultFooter(conversionContext);
    		// (was hasDefaultHeader - a copy/paste bug, so div.footer never got
    		// its print CSS when there was a footer but no header)
    	HtmlCssHelper.createDefaultCss(hasDefaultHeader, hasDefaultFooter, buffer);
		HtmlCssHelper.createCssForStyles(conversionContext.getWmlPackage(), 
										 conversionContext.getStyleTree(), 
										 buffer);
		if ((userCSS != null) && (userCSS.length() > 0)) {
			buffer.append(userCSS);
		}
		return conversionContext.createStyleElement(document, buffer.toString());
	}

	private static Element createScriptElement(HTMLConversionContext conversionContext, Document document, StringBuilder buffer) {
		
		String userScript = conversionContext.getUserScript();
		HtmlScriptHelper.createDefaultScript(buffer);
		if ((userScript != null) && (userScript.length() > 0)) {
			buffer.append(userScript);
		}
		return conversionContext.createScriptElement(document, buffer.toString());
	}
	
    /**
	 * The method used by the XSLT extension function during HTML export.
	 * 
	 * If there is no number, it returns an empty span element.
	 * 
	 * @param em
	 * @param levelId
	 * @param numId
	 * @return
	 */
    public static String getNumberXmlNode(HTMLConversionContext context,
    		NodeIterator pPrNodeIt,
    		String pStyleVal, String numId, String levelId) {
    	
    	
    	// Note that this is invoked for every paragraph with a pPr node.

    	/* Since 17.2.0 the label is written by createBlock, as a span at the head of the
    	 * paragraph, for every numbered paragraph - so that a paragraph numbered by its
    	 * style gets one, so that the label carries the level's lvlText, numFmt and rPr
    	 * (numFmt none / "NOTE", "Appendix A", a coloured bullet) rather than the
    	 * browser's marker, and so that the hanging indent does in HTML what it does in
    	 * Word.  This function, still called by the XSLT and the visitor before
    	 * createBlock, must not number the paragraph a second time (Emulator.getNumber
    	 * advances the counter), so it writes nothing.  Kept for the stylesheet's sake.
    	 * (CR-003, the list-marker defect of 2026-09-18.) */
    	if (LABEL_IN_BLOCK) {
    		return null;
    	}

    	context.getLog().debug("numbering, using style '" + pStyleVal + "'; numId=" + numId + "; ilvl " + levelId);    	
    	
        try {
        	        	
        	// counted in this conversion's state for the part (or text box) being
        	// converted, not the package's shared counters (@since 17.2.0, CR-014)
        	NumberingResult triple = org.docx4j.model.listnumbering.Emulator.getNumber(
        			context.getWmlPackage(), pStyleVal, numId, levelId,
        			numId != null && !numId.equals(""), context.getNumberingState());   
        	

			if (triple==null) {
				context.getLog().debug("computed number NumberingResult was null");
        		return null;
        	}
			
			String styleVal = "";
			
    		if (triple.getBullet()!=null ) {
    			//return (triple.getBullet() + " " );  
    			// The old code did that:-
    			// https://github.com/plutext/docx4j/commit/7627863e47c5dc7b3c91290b8d993ae5a7cd9fab#docx4j/src/main/java/org/docx4j/convert/out/html/AbstractHtmlExporter.java
    			//What is wrong with that approach?
    			// 
    			return "\u2022  "; 
				// see notes in docx2xhtmlNG2.xslt as to why we don't use &bull;
    			
    		} else if (triple.getNumString()==null) {
	    		context.getLog().debug("computed NumString was null (which may be ok)");
	    		return " ";
	    		
	    	} else {
				return triple.getNumString() + " " ;
	    	}
			
		} catch (Exception e) {
			e.printStackTrace();
			// System.out.println(e.toString() );
			context.getLog().error(e.getMessage(), e);
		} 
    	
		return "?  ";
    	
    }
    
    
    public static String getCssForStyles(HTMLConversionContext context) {
    	StringBuilder result = new StringBuilder();
    	
    	StyleTree styleTree = null;
		try {
			styleTree = context.getWmlPackage().getMainDocumentPart().getStyleTree();
		} catch (Exception e) {
			context.getLog().error("Couldn't getStyleTree", e);
    		return result.toString();			
		}

		HtmlCssHelper.createCssForStyles(context.getWmlPackage(), styleTree, result);
		
    	
    	if (context.getLog().isDebugEnabled()) {
    		return result.toString();
    	} else {
    		String debug = result.toString();
    		return debug;
    	}
    }
    
    public static String getCssForTableCells(HTMLConversionContext context, 
    		NodeIterator tables) {
    	
    	// The only way we seem to be able to make rules which
    	// apply to all the cells in a particular table
    	
    	Tbl tbl;
    	StringBuffer result = new StringBuffer();		
    	
		//DTMNodeProxy n = (DTMNodeProxy)tables.nextNode();
    	Element n = (Element)tables.nextNode();
		if (n==null) {
			// No tables in this document
			return "";
		}    	
    	int idx = 0;
		do {
			if (n.getNodeName().equals("w:tbl" )) {
				// n.getLocalName() -> tbl
				// n.getNodeName() -> w:tbl

    			Object jaxb;
				try {
					Unmarshaller u = Context.jc.createUnmarshaller();			
					u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
					jaxb = u.unmarshal(n);
    				tbl =  (Tbl)jaxb;
    				
    				result.append(getCssForTableCells(context, tbl,  idx) );
    				
				} catch (JAXBException e1) {
					context.getLog().error("JAXB error", e1);
    			} catch (ClassCastException e) {
    				context.getLog().error("Couldn't cast to Tbl!");
    			}        	        			
				
			} else {
				context.getLog().warn("Expected table but encountered: " + n.getNodeName() );
			}
			// next 
			idx++;
			n = (Element)tables.nextNode();
			
		} while ( n !=null ); 
    	
		return result.toString();
    }
    
    
    private static String getCssForTableCells(HTMLConversionContext context, 
    		Tbl tbl, int idx) {
    	
    	StringBuffer result = new StringBuffer();		
		PropertyResolver pr;
		try {
			pr = context.getPropertyResolver();
		} catch (Docx4JException e) {
			log.error("Couldn't getPropertyResolver", e);
			return "";
		}
		Style s = null;
		try {
			s = pr.getEffectiveTableStyle(tbl.getTblPr() );
		} catch (CyclicStylesException e) {
			log.error(e.getMessage(),e);
			return "";
		}
		
		result.append("#" + TableWriter.getId(idx) + " td { ");
    	List<Property> properties =  new ArrayList<Property>();
    	if (s.getTblPr()!=null
    			&& s.getTblPr().getTblBorders()!=null ) {
    		TblBorders tblBorders = s.getTblPr().getTblBorders();
    		if (tblBorders.getInsideH()!=null) {
    			if (tblBorders.getInsideH().getVal()==STBorder.NONE
    					|| tblBorders.getInsideH().getVal()==STBorder.NIL
    					|| tblBorders.getInsideH().getSz()==BigInteger.ZERO ) {
    				properties.add( new AdHocProperty("border-top-style", "none", null, null));
    				properties.add( new AdHocProperty("border-top-width", "0mm", null, null));
    				properties.add( new AdHocProperty("border-bottom-style", "none", null, null));
    				properties.add( new AdHocProperty("border-bottom-width", "0mm", null, null));
    			} else {
    				properties.add( new BorderTop(tblBorders.getTop() ));
    				properties.add( new BorderBottom(tblBorders.getBottom() ));
    			}
    		}
    		if (tblBorders.getInsideV()!=null) { 
    			if (tblBorders.getInsideV().getVal()==STBorder.NONE
    					|| tblBorders.getInsideV().getVal()==STBorder.NIL
    					|| tblBorders.getInsideV().getSz()==BigInteger.ZERO ) {
    				properties.add( new AdHocProperty("border-left-style", "none", null, null));
    				properties.add( new AdHocProperty("border-left-width", "0mm", null, null));
    				properties.add( new AdHocProperty("border-right-style", "none", null, null));
    				properties.add( new AdHocProperty("border-right-width", "0mm", null, null));
    			} else {
    				properties.add( new BorderRight(tblBorders.getRight() ));
    				properties.add( new BorderLeft(tblBorders.getLeft() ));
    			}
    		}
    	}
    	if (s.getTcPr()!=null ) {
    		PropertyFactory.createProperties(properties, s.getTcPr() );
    	}
		// Ensure empty cells have a sensible height
    	// TODO - this is no good with IE8, which doesn't treat this 
    	// as a minimum; it won't resize if there is more :-(
    	properties.add(new AdHocProperty("height", "5mm", null, null));
    	PropertyFactory.setThemeColors(properties, pr.getThemeColors()); // CR-034
    	
		for( Property p :  properties ) {
			if (p!=null) {
				result.append(p.getCssProperty());
			}
		}
		result.append("}\n");
		return result.toString();
    	
    }
    
	public static Node toSdtNode(HTMLConversionContext context,
    		NodeIterator sdtPrNodeIt,
			NodeIterator childResults) throws TransformerException {
		return SdtWriter.toNode(context, sdtPrNodeIt, childResults);
	}
    
    private static DocumentFragment createBlockForSdt( 
    		HTMLConversionContext context,
    		NodeIterator pPrNodeIt,
    		String pStyleVal, NodeIterator childResults, String tag) {
    	
    	DocumentFragment docfrag = createBlock( context,
        		 pPrNodeIt,
        		 pStyleVal,  childResults,
        		 "div");
    	    	    
    	return docfrag;
    }	    

    public static DocumentFragment createBlockForPPr( 
    		HTMLConversionContext context,
    		NodeIterator pPrNodeIt,
    		String pStyleVal, NodeIterator childResults ) {

    	return createBlockForPPr(context, pPrNodeIt, pStyleVal, childResults, false);
    }

    /**
     * @param endsCell whether the paragraph is the last of its table cell, which keeps its
     *   line though wholly hidden ({@link HiddenText#endsCell})
     * @since 17.3.7
     */
    public static DocumentFragment createBlockForPPr( 
    		HTMLConversionContext context,
    		NodeIterator pPrNodeIt,
    		String pStyleVal, NodeIterator childResults, boolean endsCell ) {

    	return createBlock( 
        		 context,
        		 pPrNodeIt,
        		 pStyleVal,  childResults,
        		  "p", endsCell );
    	
    }

    /**
     * JAXB-typed form of createBlockForPPr, for the visitor pathway
     * (HTMLExporterVisitorGenerator).
     *
     * @param pPr the paragraph's own pPr (may be null)
     * @param childResults the already converted contents of the paragraph
     * @since 17.0.4
     */
    public static DocumentFragment createBlockForPPr(
    		HTMLConversionContext context,
    		PPr pPr,
    		String pStyleVal, Node childResults ) {

    	return createBlock(context, pPr, pStyleVal, childResults, "p", false);
    }

    /**
     * @param endsCell whether the paragraph is the last of its table cell, which keeps its
     *   line though wholly hidden ({@link HiddenText#endsCell})
     * @since 17.3.7
     */
    public static DocumentFragment createBlockForPPr(
    		HTMLConversionContext context,
    		PPr pPr,
    		String pStyleVal, Node childResults, boolean endsCell ) {

    	return createBlock(context, pPr, pStyleVal, childResults, "p", endsCell);
    }

    public static DocumentFragment createListItemBlockForPPr( 
    		HTMLConversionContext context,
    		NodeIterator pPrNodeIt,
    		String pStyleVal, NodeIterator childResults ) {

    	return createBlock( 
        		 context,
        		 pPrNodeIt,
        		 pStyleVal,  childResults,
        		  "li" );
    	
    }

    /**
     * JAXB-typed form of createListItemBlockForPPr, for the visitor pathway.
     *
     * @since 17.0.4
     */
    public static DocumentFragment createListItemBlockForPPr(
    		HTMLConversionContext context,
    		PPr pPr,
    		String pStyleVal, Node childResults ) {

    	return createBlock(context, pPr, pStyleVal, childResults, "li");
    }
    
    private static DocumentFragment createBlock( 
    		HTMLConversionContext context,
    		NodeIterator pPrNodeIt,
    		String pStyleVal, NodeIterator childResults,
    		String htmlElementName ) {

    	return createBlock(context, pPrNodeIt, pStyleVal, childResults, htmlElementName, false);
    }

    private static DocumentFragment createBlock( 
    		HTMLConversionContext context,
    		NodeIterator pPrNodeIt,
    		String pStyleVal, NodeIterator childResults,
    		String htmlElementName, boolean endsCell ) {

    	// Note that this is invoked for every paragraph with a pPr node.

    	// incoming objects are org.apache.xml.dtm.ref.DTMNodeIterator
    	// which implements org.w3c.dom.traversal.NodeIterator

    	// Get the pPr node as a JAXB object,
    	// so we can read it using our standard
    	// methods.  Its a bit sad that we
    	// can't just adorn our DOM tree with the
    	// original JAXB objects?
    	PPr pPr = null;
    	if (pPrNodeIt!=null) { //It is never null
    		Node n = pPrNodeIt.nextNode();
    		if (n!=null) {
    			try {
	    			Unmarshaller u = Context.jc.createUnmarshaller();
	    			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
	    			Object jaxb = u.unmarshal(n);
	    			try {
	    				pPr =  (PPr)jaxb;
	    			} catch (ClassCastException e) {
	    				context.getLog().error("Couldn't cast " + jaxb.getClass().getName() + " to PPr!");
	    			}
			} catch (JAXBException e) {
				context.getLog().error(e.getMessage(), e);
				return null;
			}
    		}
    	}

    	return createBlock(context, pPr, pStyleVal,
    			(childResults==null ? null : childResults.nextNode()), htmlElementName, endsCell);
    }

    /**
     * JAXB-typed form: build the html block (p, li or div) for these paragraph
     * properties, around the already converted content.  Used by both the XSLT
     * pathway (above, after unmarshalling) and the visitor pathway.
     *
     * @param childResults the converted content: the result tree fragment root
     *   (XSLT pathway) or a DocumentFragment (visitor pathway)
     * @since 17.0.4
     */
    /** The label is written by createBlock (17.2.0); false restores the pre-17.2.0
     *  text-node number and the browser's marker.  Not a public switch. */
    static final boolean LABEL_IN_BLOCK = true;

    /** The class of the label span createBlock writes at the head of a numbered
     *  paragraph.  @since 17.2.0 */
    public static final String LIST_LABEL_CLASS = "ListLabel";

    /**
     * The label of a numbered paragraph - "1.", "(a)", "NOTE", "Appendix A", a bullet -
     * as an HTML span at the head of the paragraph, or null where the paragraph is not
     * numbered.
     *
     * <p>Word draws the label at the paragraph's number position (the left indent
     * less the hanging indent) and the text from the left indent, the two joined by
     * the level's {@code w:suff}.  In HTML the paragraph's own {@code margin-left} and
     * negative {@code text-indent} put the first line at the number position, so the
     * label is an {@code inline-block} whose {@code min-width} is the hanging indent:
     * the text then begins at the left indent, as in Word, and a label wider than the
     * indent pushes it on, as Word's tab does.  The span resets {@code text-indent},
     * which inherits and would otherwise be applied again inside the label's own
     * first line box.  A {@code w:suff} of {@code space} is
     * written as a space; {@code nothing} as nothing.</p>
     *
     * <p>The label takes the level's own {@code w:rPr} (font, size, colour, weight)
     * through {@link HtmlCssHelper#createCss(OpcPackage, RPr, StringBuilder)}.  A
     * bullet in a symbol font is mapped to its Unicode replacement as the
     * {@code ListsToContentControls} preprocess maps it, so that Symbol's and
     * Wingdings' private-use code points do not reach the browser.</p>
     *
     * <p>Until 17.2.0 the number was a bare text node ahead of the content for a
     * paragraph numbered directly, nothing for one numbered by its style, and the
     * browser's marker for an {@code li} - which the paragraph style's own hanging
     * indent then collided with (CR-003).</p>
     *
     * @since 17.2.0
     */
    protected static Element createListLabel(HTMLConversionContext context, Document document,
    		PPr pPr, String pStyleVal, Ind mergedInd) {
    	NumberingResult triple = numberOf(context, pPr, pStyleVal);
    	if (triple==null) {
    		return null;
    	}
    	return createListLabel(context, document, pPr, pStyleVal, mergedInd, triple);
    }

    /** The paragraph's number, counted: each call advances the list's counter, so once a
     *  paragraph, written or not (a wholly hidden one uses up its number).  Null where
     *  it has none.  @since 17.3.7 (extracted from createListLabel) */
    private static NumberingResult numberOf(HTMLConversionContext context, PPr pPr, String pStyleVal) {
    	String numId = "";
    	String levelId = "";
    	if (pPr!=null && pPr.getNumPr()!=null) {
    		if (pPr.getNumPr().getNumId()!=null && pPr.getNumPr().getNumId().getVal()!=null) {
    			numId = pPr.getNumPr().getNumId().getVal().toString();
    		}
    		if (pPr.getNumPr().getIlvl()!=null && pPr.getNumPr().getIlvl().getVal()!=null) {
    			levelId = pPr.getNumPr().getIlvl().getVal().toString();
    		}
    	}
    	if ("0".equals(numId)) {
    		return null; // numId 0 removes the style's numbering
    	}
    	NumberingResult triple;
    	try {
    		triple = org.docx4j.model.listnumbering.Emulator.getShownNumber(
    				context.getWmlPackage(), pPr, pStyleVal, numId, levelId,
    				numId != null && !numId.equals(""), context.getNumberingState());
    	} catch (Exception e) {
    		context.getLog().error(e.getMessage(), e);
    		return null;
    	}
    	return triple;
    }

    private static Element createListLabel(HTMLConversionContext context, Document document,
    		PPr pPr, String pStyleVal, Ind mergedInd, NumberingResult triple) {
    	String text;
    	if (triple.getBullet()!=null) {
    		text = triple.getBullet();
    		if (triple.getNumFont()!=null && text.length()>0) {
    			// a symbol font's private-use code point, to its Unicode replacement
    			byte[] valBytes = org.docx4j.convert.out.common.writer.SymbolUtils.hexStringToByteArray(
    					Integer.toHexString(text.codePointAt(0)));
    			String replacement = SymbolWriter.getReplacement(valBytes, triple.getNumFont());
    			if (replacement!=null && replacement.length()>0) {
    				text = replacement;
    			}
    		}
    		if (text.length()==0 || (text.codePointAt(0) >= 0xE000 && text.codePointAt(0) <= 0xF8FF)) {
    			text = "\u2022";
    		}
    	} else {
    		text = triple.getNumString()==null ? "" : triple.getNumString();
    	}
    	Element span = document.createElement("span");
    	span.setAttribute("class", LIST_LABEL_CLASS);
    	// text-indent inherits, and an inline-block is a block container with a first
    	// line of its own, so without this the paragraph's negative text-indent is
    	// applied a second time inside the label and pushes it out of its box (a NOTE
    	// label under a 42.5pt hang rendered as "OTE" against the page edge)
    	StringBuilder css = new StringBuilder("display: inline-block;text-indent: 0;");
    	Ind ind = mergedInd!=null ? mergedInd : triple.getIndent();
    	org.docx4j.wml.Lvl lvl = triple.getLvl();
    	String suff = (lvl!=null && lvl.getSuff()!=null && lvl.getSuff().getVal()!=null) ? lvl.getSuff().getVal() : "tab";
    	if (ind!=null && ind.getHanging()!=null && ind.getHanging().intValue() > 0) {
    		css.append("min-width: ").append(UnitsOfMeasurement.twipToBest(ind.getHanging().intValue())).append(';');
    		if ("tab".equals(suff)) {
    			// a label wider than the hang: Word's tab runs on to the next stop, so the
    			// text never touches the label; border-box keeps a short label at exactly
    			// the hang, and the padding gives a long one a gap
    			css.append("box-sizing: border-box;padding-right: 0.5em;");
    		}
    	}
    	if (lvl!=null && lvl.getRPr()!=null) {
    		HtmlCssHelper.createCss(context.getWmlPackage(), lvl.getRPr(), css);
    	}
    	span.setAttribute("style", css.toString());
    	span.appendChild(document.createTextNode(text));
    	if ("space".equals(suff)) {
    		span.appendChild(document.createTextNode(" "));
    	}
    	return span;
    }

    protected static DocumentFragment createBlock(
    		HTMLConversionContext context,
    		PPr pPr,
    		String pStyleVal, Node childResults,
    		String htmlElementName ) {

    	return createBlock(context, pPr, pStyleVal, childResults, htmlElementName, false);
    }

    /**
     * @param endsCell whether the paragraph is the last of its table cell, which keeps its
     *   line though wholly hidden ({@link HiddenText#endsCell})
     * @since 17.3.7
     */
    protected static DocumentFragment createBlock(
    		HTMLConversionContext context,
    		PPr pPr,
    		String pStyleVal, Node childResults,
    		String htmlElementName, boolean endsCell ) {

		StyleTree styleTree;
		try {
			styleTree = context.getWmlPackage().getMainDocumentPart().getStyleTree();
		} catch (CyclicStylesException e) {
			log.error("Couldn't getStyleTree", e);
			return null;
		}

		// The paragraph's style as the resolver has it: the default paragraph style where the w:pStyle is absent or
		// names no paragraph style, and none (null) where the package has no default (CR-085 phase 1b).  Until
		// 17.3.9 the id "Normal" stood in where no default was marked, which gave a paragraph the CSS class of a
		// style of that id that Word doesn't take for the default (one named otherwise, or a custom one).
		try {
			pStyleVal = context.getPropertyResolver().paragraphStyleIdFor(pStyleVal);
		} catch (Docx4JException e) {
			log.error(e.getMessage(), e);
		}
    	context.getLog().debug("style '" + pStyleVal );     		

    	// A paragraph whose mark is hidden text and whose content came to nothing (its runs
    	// were all hidden, or it had none) leaves no line in Word; until 17.3.7 it was written
    	// as a p holding a no-break space, a visible line.  As XsltFOFunctions has it: the
    	// last paragraph of a table cell keeps its line, and a numbered one uses up its number.
    	if (!endsCell && isEmptyContent(childResults) && isHiddenParagraph(context, pPr)) {
    		if (LABEL_IN_BLOCK) {
    			numberOf(context, pPr, pStyleVal);
    		}
    		return null;
    	}

        try {
        	
            // Create a DOM document to take the results			
			Document document = XmlUtils.getNewDocumentBuilder().newDocument();			
				//log.info("Document: " + document.getClass().getName() );
			Element xhtmlBlock = document.createElement(htmlElementName);			
			document.appendChild(xhtmlBlock);
							
			if (context.getLog().isDebugEnabled() && pPr!=null) {					
				context.getLog().debug(XmlUtils.marshaltoString(pPr, true, true));					
			}				
		    
			// Set @class
			context.getLog().debug(pStyleVal);
			Tree<AugmentedStyle> pTree = styleTree.getParagraphStylesTree();		
			org.docx4j.model.styles.Node<AugmentedStyle> asn = pStyleVal == null ? null : pTree.get(pStyleVal);
			// no paragraph style at all: the document defaults' class alone
			String classVal = asn == null && pStyleVal == null
					? StyleTree.getHtmlClassAttributeValue(pTree, pTree.getRootElement())
					: StyleTree.getHtmlClassAttributeValue(pTree, asn);
			xhtmlBlock.setAttribute("class", classVal);
		
			
			// Does our pPr contain anything else?
			// a paragraph writes all its borders: they used to be left (top and bottom) to a
			// container for Containerization's border group, which by default drew nothing, so
			// they were lost.  TagSingleBox, registered for the group by default since 17.3.3,
			// keeps the group's top border on its first paragraph and its bottom on its last.
			boolean ignoreBorders = false;
			Ind mergedInd = (pPr!=null) ? pPr.getInd() : null;
			if (pPr!=null) {
				
				// Is there numbering indentation to honour?
				if (pPr.getNumPr()!=null
						&& pPr.getNumPr().getNumId()!=null
						&& pPr.getNumPr().getNumId().getVal()!=null
						&& pPr.getNumPr().getNumId().getVal().longValue()!=0 //zero means no numbering
						) {
					// w:ilvl (and its w:val) is optional; Word treats its absence as level 0
					Ind numInd = org.docx4j.model.listnumbering.Emulator.getInd(
	        			context.getWmlPackage(), pStyleVal,
	        			pPr.getNumPr().getNumId().getVal().toString(),
	        			(pPr.getNumPr().getIlvl()==null || pPr.getNumPr().getIlvl().getVal()==null)
	        				? "0" : pPr.getNumPr().getIlvl().getVal().toString() );
					if (numInd!=null) {
						Indent indent = new Indent(pPr.getInd(), numInd);
						pPr.setInd((Ind)indent.getObject());
						mergedInd = pPr.getInd();
					}
				}

				StringBuilder inlineStyle =  new StringBuilder();
				// the indent is kept for an li as for a p (17.2.0): the label is ours, not
				// the browser's marker, so the hanging indent no longer collides with one
				// the effective borders, so that a paragraph's own hanging indent under a
				// bordered style is shifted as the style's class rule is (CR-003)
				PPr effectivePPr = null;
				boolean ownHang = pPr.getInd()!=null && pPr.getInd().getHanging()!=null;
				boolean ownBorder = pPr.getPBdr()!=null && pPr.getPBdr().getLeft()!=null;
				if ((ownHang && pPr.getPBdr()==null) || (ownBorder && pPr.getInd()==null)) {
					try {
						effectivePPr = context.getWmlPackage().getMainDocumentPart()
								.getPropertyResolver().getEffectivePPr(pPr);
					} catch (Exception e) {
						context.getLog().warn("effective pPr for the border/hanging shift: " + e.getMessage());
					}
				}
				HtmlCssHelper.createCss(context.getWmlPackage(), pPr, inlineStyle, ignoreBorders,
						!LABEL_IN_BLOCK && xhtmlBlock.getNodeName().equals("li"), effectivePPr);
				if (LABEL_IN_BLOCK && xhtmlBlock.getNodeName().equals("li")) {
					inlineStyle.append("list-style: none;");
				}
				if (!inlineStyle.toString().equals("") ) {
					xhtmlBlock.setAttribute("style", inlineStyle.toString() );
				}
			} else if (LABEL_IN_BLOCK && xhtmlBlock.getNodeName().equals("li")) {
				xhtmlBlock.setAttribute("style", "list-style: none;");
			}
			if (LABEL_IN_BLOCK) {
				Element label = createListLabel(context, document, pPr, pStyleVal, mergedInd);
				if (label!=null) {
					xhtmlBlock.appendChild(label);
				}
			}

			// Our element (eg <p>) wraps whatever result tree fragment
			// our style sheet produced when it applied-templates
			// to the child nodes
			Node n = childResults;
			
			if (xhtmlBlock.getNodeName().equals("p") 
					&& context.getBookmarkStart()!=null ) {
				
				xhtmlBlock.setAttribute("id", context.getBookmarkStart().getName() );
				context.setBookmarkStart(null);
			}
			
			
			if (xhtmlBlock.getNodeName().equals("p")
					&& n!=null
					&& n.hasChildNodes()
					&& isRunElement(n.getChildNodes().item(0))) {
					// old XSLT won't produce a span for w:r unless there is w:rPr
				
				mergeSpans(n.getChildNodes(), document, xhtmlBlock);
				
			} else if (n!=null
					&& (n.getNodeType()==Node.DOCUMENT_NODE
							|| n.getNodeType()==Node.DOCUMENT_FRAGMENT_NODE)) {

				// a result tree fragment presents as a document node; the visitor
				// pathway passes a document fragment
				context.getLog().debug("handling DOCUMENT_NODE");

				// Skip any empty <span/>
                NodeList nodes = n.getChildNodes();
                if (nodes != null) {
                    for (int i=0; i<nodes.getLength(); i++) {
                    	
        				if (isRunElement(nodes.item(i))
        						&& ! ((Node)nodes.item(i)).hasChildNodes() ) {
        					// ignore
        					context.getLog().debug(".. ignoring <span/> ");
        				} else {
        					XmlUtils.treeCopy( (Node)nodes.item(i),  xhtmlBlock );	        					
        				}
                    }
                }	
                
			} else if (n!=null) {
				
	//					log.info("Node we are importing: " + n.getClass().getName() );
	//					foBlockElement.appendChild(
	//							document.importNode(n, true) );
				/*
				 * Node we'd like to import is of type org.apache.xml.dtm.ref.DTMNodeProxy
				 * which causes
				 * org.w3c.dom.DOMException: NOT_SUPPORTED_ERR: The implementation does not support the requested type of object or operation.
				 * 
				 * See http://osdir.com/ml/text.xml.xerces-j.devel/2004-04/msg00066.html
				 * 
				 * So instead of importNode, use 
				 */
				XmlUtils.treeCopy( n,  xhtmlBlock );
			}
			
			
			if (xhtmlBlock.getNodeName().equals("p")
					&& !xhtmlBlock.hasChildNodes() ) {
				// browsers don't display an empty p, so add a space to it
				
				Text t = document.createTextNode("\u00A0"); //= &nbsp; = &#160;
					// see notes in docx2xhtmlNG2.xslt as to why it is done this way!
				xhtmlBlock.appendChild(t);
			}
			
//			System.out.println(XmlUtils.w3CDomNodeToString(document));
			
			DocumentFragment docfrag = document.createDocumentFragment();
			docfrag.appendChild(document.getDocumentElement());

			return docfrag;
						
		} catch (Exception e) {
			context.getLog().error(e.getMessage(), e);
		} 
    	
    	return null;
    }

    /** Whether the paragraph's mark is hidden text: its effective run properties, so by the
     *  paragraph's style or the document defaults as well.  @since 17.3.7 */
    private static boolean isHiddenParagraph(HTMLConversionContext context, PPr pPr) {
    	if (HiddenText.isPrinted()) return false;
    	try {
    		PropertyResolver propertyResolver = context.getPropertyResolver();
    		return propertyResolver!=null && HiddenText.isHiddenParagraph(
    				propertyResolver.getEffectiveParagraphMarkRPr(pPr, context.getCellContext()));
    	} catch (Exception e) {
    		log.warn("Couldn't resolve the paragraph mark's rPr for w:vanish: " + e.getMessage());
    		return false;
    	}
    }

    /** Whether the paragraph's converted content is nothing at all: no elements but empty
     *  spans (which createBlock drops), and no text beyond white space the stylesheet may
     *  have contributed.  @since 17.3.7 */
    private static boolean isEmptyContent(Node childResults) {
    	if (childResults==null) return true;
    	NodeList nodes = childResults.getChildNodes();
    	for (int i=0; nodes!=null && i<nodes.getLength(); i++) {
    		Node n = nodes.item(i);
    		if (n.getNodeType()==Node.ELEMENT_NODE) {
    			if (isRunElement(n) && !n.hasChildNodes()) continue;
    			return false;
    		}
    		if (n.getNodeType()==Node.TEXT_NODE || n.getNodeType()==Node.CDATA_SECTION_NODE) {
    			String text = n.getNodeValue();
    			if (text!=null && text.trim().length()>0) return false;
    		}
    	}
    	return true;
    }

    /** Is this a span element?  NB safe for plain DOM nodes as well as Xalan's
     *  DTMNodeProxy (which implements Element whatever the node type); a span
     *  created with the DOM level 1 createElement has a null local name, so fall
     *  back to the node name. */
    private static boolean isSpan(Node n) {

    	if (!(n instanceof Element)) return false;
    	if (n.getNodeType()!=Node.ELEMENT_NODE) return false;
    	String name = (n.getLocalName()!=null ? n.getLocalName() : n.getNodeName());
    	return "span".equals(name);
    }

    /** A run's element: a span, or a sup or sub (since 17.3.5, CR-069), each merged with its like. */
    /**
     * A DrawingML shape's box (HtmlShapes; a SmartArt diagram's too, whose class has a second token): copied whole,
     * never merged into or collapsed with a run's span
     */
    private static boolean isShapeBox(Node n) {
    	if (!(n instanceof Element) || !"span".equals(n.getLocalName()!=null ? n.getLocalName() : n.getNodeName())) return false;
    	for (String c : ((Element) n).getAttribute("class").trim().split("\\s+")) {
    		if (HtmlShapes.BOX_CLASS.equals(c)) return true;
    	}
    	return false;
    }

    private static boolean isRunElement(Node n) {
    	return runElementName(n)!=null;
    }

    private static String runElementName(Node n) {

    	if (!(n instanceof Element)) return null;
    	if (n.getNodeType()!=Node.ELEMENT_NODE) return null;
    	String name = (n.getLocalName()!=null ? n.getLocalName() : n.getNodeName());
    	// a DrawingML shape's box is no run: it is copied whole, as an img is, its role and
    	// label kept, never merged with the box beside it (17.3.7, CR-080 phase 5)
    	if (isShapeBox(n)) return null;
    	return ("span".equals(name) || "sup".equals(name) || "sub".equals(name)) ? name : null;
    }

    
    /**
     * Merge adjacent spans if @class and @style are the same; a sup or a sub likewise with its like
     * (since 17.3.5)
     * @param nodes
     * @param result
     */
    private static void mergeSpans(NodeList nodes, Document document, Element xhtmlBlock) {
    	
    	if (nodes==null || nodes.getLength()==0) return;
    	
    	// init .. skip children until we find a span
    	// (NB items need not be elements: eg a soft hyphen is a text node between
    	// spans; isSpan is safe for those, where a plain cast is not)
    	int startIndex = 0;
    	Element currentEl; 
    	while (true) {
    		Node item = nodes.item(startIndex);

        	if (isRunElement(item)) {
        		currentEl = (Element)item;
            	break;        		
        	} else {
            	XmlUtils.treeCopy( item,  xhtmlBlock );
        	}
        	
        	startIndex++;
        	if (startIndex == nodes.getLength() ) return;
    	}
    	
    	Element currentSpan = currentEl;
    	String currentName = runElementName(currentSpan);
    	String currentClass = currentSpan.getAttribute("class");
    	String currentStyle = currentSpan.getAttribute("style");
    		// should work for anything with @class, @style
    	
    	// Can't reuse existing span, since we'll get org.apache.xml.dtm.DTMDOMException
		Element newSpan = document.createElement(currentName);	
		if (currentClass!=null) {
			newSpan.setAttribute("class", currentClass);
		}
		if (currentStyle!=null) {
			newSpan.setAttribute("style", currentStyle);
		}

    	XmlUtils.treeCopy( currentSpan.getChildNodes(),  newSpan );
    	xhtmlBlock.appendChild(newSpan);
    	
    	//System.out.println(XmlUtils.w3CDomNodeToString(xhtmlBlock));
    	
//    	if (nodes.getLength()==1) return;
    	
    	for (int i=(startIndex+1); i<nodes.getLength(); i++) {
    		
        	Node item = nodes.item(i);
        	
        	// Handle nodes other than span, eg an img, or a text node
        	if (!isRunElement(item)) {
            	XmlUtils.treeCopy( item,  xhtmlBlock );
        		
            	// Get read for next span
        		newSpan = document.createElement(currentName);	
            	xhtmlBlock.appendChild(newSpan); // might end up with an empty span
        		if (currentClass!=null) {
        			newSpan.setAttribute("class", currentClass);
        		}
        		if (currentStyle!=null) {
        			newSpan.setAttribute("style", currentStyle);
        		}
        		continue;
        	}
        	Element thisSpan = (Element)item;
        	
        	// Handle span
        	if (!thisSpan.hasChildNodes()) continue;
        	
        	String thisName = runElementName(thisSpan);
        	String thisClass = thisSpan.getAttribute("class");
        	String thisStyle = thisSpan.getAttribute("style");
    		
        	boolean nameSame = currentName.equals(thisName);
        	boolean classSame = (currentClass==null && thisClass==null)
        			|| (currentClass!=null && currentClass.equals(thisClass));
        	boolean styleSame = (currentStyle==null && thisStyle==null)
        			|| (currentStyle!=null && currentStyle.equals(thisStyle));
        		// TODO handle case where only difference is "white-space:pre-wrap;"
        	
        	if (nameSame && classSame && styleSame) {
        		// add to existing
				XmlUtils.treeCopy( thisSpan.getChildNodes(),  newSpan );
        		
        	} else {
        		newSpan = document.createElement(thisName);	
        		if (thisClass!=null) {
        			newSpan.setAttribute("class", thisClass);
        		}
        		if (thisStyle!=null) {
        			newSpan.setAttribute("style", thisStyle);
        		}
            	
            	XmlUtils.treeCopy( thisSpan.getChildNodes(),  newSpan );
            	xhtmlBlock.appendChild(newSpan);
            	currentName = thisName;
            	currentClass = thisClass;
            	currentStyle = thisStyle;
        	}
    	}
    }
    

    /**
     * Apply the createBlockForRPr composition to a span whose children are the
     * run's converted content, in place: @class (the rStyle, or the default
     * character style), style from the rPr, merged with the w:t font-selection
     * span so there is no unnecessary nested span.  For the visitor pathway
     * (HTMLExporterVisitorGenerator).
     *
     * @since 17.0.4
     */
    public static void composeRunSpan(HTMLConversionContext context, RPr rPr, Element span) {
    	composeRunSpan(context, null, rPr, span, false);
    }

    /**
     * As {@link #composeRunSpan(HTMLConversionContext, RPr, Element)}, given the run's paragraph style, so that a
     * toggle property its styles turn off is written off (ECMA-376-1 17.7.3), and whether the run holds a note's
     * reference or its mark. A run its {@code w:vertAlign} (its own, else its styles') raises or lowers, holding
     * neither, then has its span replaced in its parent by a {@code sup} or {@code sub} with the same attributes and
     * children (CR-069).
     *
     * @since 17.3.5
     */
    public static void composeRunSpan(HTMLConversionContext context, String pStyleVal, RPr rPr, Element span,
    		boolean noteReference) {

		// the package's styles, or docx4j's defaults held apart where it has no styles part (CR-085 D3 (c))
		Style defaultRunStyle =
				context.getWmlPackage().getMainDocumentPart().getStylesForReading().getDefaultCharacterStyle();
		
    	String defaultCharacterStyleId;
    	if (defaultRunStyle.getStyleId()==null) // possible, for non MS source docx
    		defaultCharacterStyleId = "DefaultParagraphFont";
    	else defaultCharacterStyleId = defaultRunStyle.getStyleId();

        try {
	    	StyleTree styleTree = context.getWmlPackage().getMainDocumentPart().getStyleTree();

    		// Avoid unnecessary nested span for common case of single child
    		// (not a DrawingML shape's box, which keeps its own attributes: 17.3.7, CR-080 phase 5)
	    	if (span.getChildNodes().getLength()==1
	    			&& isSpan(span.getFirstChild()) && !isShapeBox(span.getFirstChild())) {

	    		Element child = (Element)span.getFirstChild();
				String existingStyle = child.getAttribute("style");
				span.setAttribute("style", existingStyle );
				setSpanAttr(context, defaultCharacterStyleId, styleTree, rPr, span, pStyleVal);
				while (child.getFirstChild()!=null) {
					span.insertBefore(child.getFirstChild(), child);
				}
				span.removeChild(child);

	    	} else {

				setSpanAttr(context, defaultCharacterStyleId, styleTree, rPr, span, pStyleVal);

				// merge adjacent identical child spans, as createBlockForRPr does
				DocumentFragment tmp = span.getOwnerDocument().createDocumentFragment();
				while (span.getFirstChild()!=null) {
					tmp.appendChild(span.getFirstChild());
				}
				mergeSpans(tmp.getChildNodes(), span.getOwnerDocument(), span);
	    	}

	    	String name = runElementName(context, pStyleVal, rPr, noteReference);
	    	if (!"span".equals(name) && span.getParentNode()!=null) {
	    		Element element = span.getOwnerDocument().createElement(name);
	    		for (int i=0; i<span.getAttributes().getLength(); i++) {
	    			Node a = span.getAttributes().item(i);
	    			element.setAttribute(a.getNodeName(), a.getNodeValue());
	    		}
	    		while (span.getFirstChild()!=null) {
	    			element.appendChild(span.getFirstChild());
	    		}
	    		span.getParentNode().replaceChild(element, span);
	    	}

		} catch (Exception e) {
			context.getLog().error(e.getMessage(), e);
		}
    }

    /**
     * The element a run is written in: {@code sup} or {@code sub} where its {@code w:vertAlign}, its own else its
     * styles', raises or lowers it, as the text model's flag and Markdown's tags have it (WD REQ-710); {@code span}
     * otherwise (CR-069 D4). A run holding a note's reference or its mark stays a span: it is a reference, not a
     * superscript (REQ-710). The element keeps the run's class and CSS, {@code vertical-align} and
     * {@code font-size: smaller} among it, which are the browser's own for the two elements, so the page is drawn
     * as before; a text-scraping reader of the HTML sees the mark, as a Markdown one does. Before 17.3.5 a span.
     *
     * @since 17.3.5
     */
    static String runElementName(HTMLConversionContext context, String pStyleVal, RPr rPr, boolean noteReference) {

    	if (rPr==null || noteReference) return "span";
    	CTVerticalAlignRun vertAlign = rPr.getVertAlign();
    	boolean styled = (rPr.getRStyle() != null && rPr.getRStyle().getVal() != null) || (pStyleVal != null && pStyleVal.length() > 0);
    	if (vertAlign==null && styled) {
    		try {
    			RPr effective = context.getPropertyResolver().getEffectiveRPr(rPr, pPrForStyle(pStyleVal));
    			if (effective != null) vertAlign = effective.getVertAlign();
    		} catch (Exception e) {
    			context.getLog().debug("No effective run properties for the vertical alignment: " + e.getMessage());
    		}
    	}
    	if (vertAlign==null) return "span";
    	if (vertAlign.getVal()==STVerticalAlignRun.SUPERSCRIPT) return "sup";
    	if (vertAlign.getVal()==STVerticalAlignRun.SUBSCRIPT) return "sub";
    	return "span";
    }

	/**
	 * A tracked change's {@code datetime} in the HTML markup view: its date in the text model's form
	 * ({@link org.docx4j.model.revisions.RevisionDates#text}, WD REQ-702), as WD 0.57's REQ-705 asks: the author's
	 * clock from {@code w:date}, with the author's offset where {@code w16du:dateUtc} gives it, never the {@code Z}
	 * Word writes on {@code w:date}. Given the two attributes' values (empty where absent); empty where there is
	 * neither, or a value is no date. For the XSLT pathway; the visitor pathway calls RevisionDates itself.
	 *
	 * @since 17.3.5
	 */
	public static String revisionDate(String date, String dateUtc) {
		String text = org.docx4j.model.revisions.RevisionDates.text(calendar(date), calendar(dateUtc));
		return text == null ? "" : text;
	}

	private static javax.xml.datatype.XMLGregorianCalendar calendar(String value) {
		if (value == null || value.trim().isEmpty()) return null;
		try {
			return javax.xml.datatype.DatatypeFactory.newInstance().newXMLGregorianCalendar(value.trim());
		} catch (Exception e) {
			return null;
		}
	}

	/** A pPr carrying just this paragraph style, so that a run's effective properties
	 *  can be resolved the way the visitor pathway resolves them.  @since 17.0.5 */
	/**
	 * A toggle property the run's styles both set, which ECMA-376-1 17.7.3 turns off (a bold character style in a
	 * bold paragraph style is not bold, as Word, PropertyResolver and the PDF output have it), written off inline:
	 * the span's class and its paragraph's class each say on, so the browser would show it on. Only where the run
	 * does not state the property itself (direct formatting isn't toggled, and its own CSS is already written).
	 *
	 * <p>Strike set by the paragraph's style is drawn by the paragraph element, which a descendant's CSS can't
	 * undo; there the run stays struck in HTML. Bold, italic, caps and small caps are fixed in every case.</p>
	 *
	 * @since 17.3.5
	 */
	private static void appendTogglesTurnedOff(HTMLConversionContext context, String pStyleVal, RPr rPr, StringBuilder css) {
		boolean styled = (rPr.getRStyle() != null && rPr.getRStyle().getVal() != null) || (pStyleVal != null && pStyleVal.length() > 0);
		if (!styled) return;
		RPr effective;
		try {
			effective = context.getPropertyResolver().getEffectiveRPr(rPr, pPrForStyle(pStyleVal));
		} catch (Exception e) {
			context.getLog().debug("No effective run properties for the toggles: " + e.getMessage());
			return;
		}
		if (effective == null) return;
		for (org.docx4j.model.styles.PropertyCatalogue.Property<Object, BooleanDefaultTrue> p : org.docx4j.model.styles.PropertyCatalogue.TOGGLES) {
			if (p.get(rPr) != null) continue; // stated on the run: its own CSS says so
			BooleanDefaultTrue value = p.get(effective);
			if (value == null || value.isVal()) continue; // nothing sets it, or it is on
			String off = toggleOffCss(p.name(), effective);
			if (off == null) continue;
			if (css.length() > 0 && css.charAt(css.length() - 1) != ';') css.append(';');
			css.append(off);
		}
	}

	/** The CSS that turns a toggle property off, or null where HTML output doesn't express it. */
	private static String toggleOffCss(String toggle, RPr effective) {
		switch (toggle) {
			case "b": return "font-weight: normal;";
			case "i": return "font-style: normal;";
			case "caps": return "text-transform: none;";
			case "smallCaps": return "font-variant: normal;";
			case "strike":
				// keep an underline the same styles give: only the line-through goes
				boolean underline = effective.getU() != null && effective.getU().getVal() != null
						&& effective.getU().getVal() != org.docx4j.wml.UnderlineEnumeration.NONE;
				return "text-decoration-line: " + (underline ? "underline" : "none") + ";";
			default: return null; // bCs, iCs (complex script), emboss, imprint, outline, shadow (not written), vanish (hidden text is dropped)
		}
	}

	private static org.docx4j.wml.PPr pPrForStyle(String pStyleVal) {
		if (pStyleVal==null || pStyleVal.length()==0) return null;
		org.docx4j.wml.PPr pPr = Context.getWmlObjectFactory().createPPr();
		org.docx4j.wml.PPrBase.PStyle pStyle = Context.getWmlObjectFactory().createPPrBasePStyle();
		pStyle.setVal(pStyleVal);
		pPr.setPStyle(pStyle);
		return pPr;
	}

    public static DocumentFragment createBlockForRPr(
    		HTMLConversionContext context,
    		String pStyleVal,
    		NodeIterator rPrNodeIt,
    		NodeIterator childResults ) {
    	return createBlockForRPr(context, pStyleVal, rPrNodeIt, childResults, false);
    }

    /**
     * As {@link #createBlockForRPr(HTMLConversionContext, String, NodeIterator, NodeIterator)}, given whether the
     * run holds a note's reference or its mark: a run its {@code w:vertAlign} (its own, else its styles') raises or
     * lowers is a {@code sup} or {@code sub} where it holds neither (CR-069).
     *
     * @since 17.3.5
     */
    public static DocumentFragment createBlockForRPr(
    		HTMLConversionContext context,
    		String pStyleVal,
    		NodeIterator rPrNodeIt,
    		NodeIterator childResults,
    		boolean noteReference ) {

		// the package's styles, or docx4j's defaults held apart where it has no styles part (CR-085 D3 (c))
		Style defaultRunStyle =
				context.getWmlPackage().getMainDocumentPart().getStylesForReading().getDefaultCharacterStyle();
		
    	String defaultCharacterStyleId;
    	if (defaultRunStyle.getStyleId()==null) // possible, for non MS source docx
    		defaultCharacterStyleId = "DefaultParagraphFont";
    	else defaultCharacterStyleId = defaultRunStyle.getStyleId();
    	
        try {
    	
	    	StyleTree styleTree = context.getWmlPackage().getMainDocumentPart().getStyleTree();
	    	    	
	    	// Note that this is invoked for every paragraph with a pPr node.
	    	
	    	// incoming objects are org.apache.xml.dtm.ref.DTMNodeIterator 
	    	// which implements org.w3c.dom.traversal.NodeIterator

    	
//    	log.info("rPrNode:" + rPrNodeIt.getClass().getName() ); // org.apache.xml.dtm.ref.DTMNodeIterator    	
//    	log.info("childResults:" + childResults.getClass().getName() ); 
    	
    	

        	// Get the rPr node as a JAXB object,
        	// so we can read it using our standard
        	// methods.  Its a bit sad that we 
        	// can't just adorn our DOM tree with the
        	// original JAXB objects?
			RPr rPr = null;
        	if (rPrNodeIt!=null) { //It is never null
        		Node n = rPrNodeIt.nextNode();
        		if (n!=null) {
        			Unmarshaller u = Context.jc.createUnmarshaller();			
        			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
        			Object jaxb = u.unmarshal(n);
        			try {
        				rPr =  (RPr)jaxb;
        			} catch (ClassCastException e) {
        				context.getLog().error("Couldn't cast " + jaxb.getClass().getName() + " to RPr!");
        			}        	        			
        		}
        	}

			// Word prints nothing for hidden text; the visitor pathway does this in
			// AbstractVisitorExporterGenerator, so both pathways agree.  @since 17.0.5
			if (rPr!=null && HiddenText.isHiddenRun(context.getPropertyResolver(), pPrForStyle(pStyleVal), rPr)) {
				return null;
			}

			// Our span wraps whatever result tree fragment
			// our style sheet produced when it applied-templates
			// to the child nodes
			Node n = childResults.nextNode();
			
//	    	System.out.println(XmlUtils.w3CDomNodeToString(n));
			

            // Create a DOM builder and parse the fragment
			Document document = XmlUtils.getNewDocumentBuilder().newDocument();
				
			Element span = document.createElement(runElementName(context, pStyleVal, rPr, noteReference));
			document.appendChild(span);
			
    		// Avoid unnecessary nested span for common case of single child
    		// (not a DrawingML shape's box, which keeps its own attributes: 17.3.7, CR-080 phase 5)
        	if (n.hasChildNodes() && n.getChildNodes().getLength()==1
        			&& n.getChildNodes().item(0).getLocalName().equals("span")
        			&& !isShapeBox(n.getChildNodes().item(0))) {
        		        		
        		String existingStyle = ((Element)n.getChildNodes().item(0)).getAttribute("style");
				span.setAttribute("style", existingStyle );				
				setSpanAttr(context, defaultCharacterStyleId, styleTree, rPr, span, pStyleVal);
				XmlUtils.treeCopy( n.getChildNodes().item(0).getChildNodes(),  span );			
        		
//        	} else if (!n.getChildNodes().item(0).getLocalName().equals("span")) {
//        		
//        		// EXP - for backwards compat with old code where w:t didn't create span
//				XmlUtils.treeCopy( n,  span );

        	} else {
        		
				setSpanAttr(context, defaultCharacterStyleId, styleTree, rPr, span, pStyleVal);
				//XmlUtils.treeCopy( n,  span );
				mergeSpans(n.getChildNodes(), document, span);
				
        	}
			DocumentFragment docfrag = document.createDocumentFragment();
			docfrag.appendChild(document.getDocumentElement());

			return docfrag;
        	
						
		} catch (Exception e) {
			context.getLog().error(e.getMessage(), e);
		} 
    	
    	return null;
    	
    }

	/**
	 * @param context
	 * @param defaultCharacterStyleId
	 * @param styleTree
	 * @param rPr
	 * @param span
	 */
	private static void setSpanAttr(HTMLConversionContext context,
			String defaultCharacterStyleId, StyleTree styleTree, RPr rPr,
			Element span, String pStyleVal) {
		
		// Set @class	
		String rStyleVal = defaultCharacterStyleId;
		if ( rPr!=null && rPr.getRStyle()!=null) {
			rStyleVal = rPr.getRStyle().getVal();
		}
		Tree<AugmentedStyle> cTree = styleTree.getCharacterStylesTree();		
		org.docx4j.model.styles.Node<AugmentedStyle> asn = cTree.get(rStyleVal);
		if (asn==null) {
			context.getLog().warn("Can't set @class; No style node for: " + rStyleVal);
		} else {
			String classVal = StyleTree.getHtmlClassAttributeValue(cTree, asn);
			if (classVal!=null && !classVal.equals("")) {
				((Element)span).setAttribute("class", classVal);
			}
		}
		
		if (rPr!=null) {
			
			if (context.getLog().isDebugEnabled()) {					
				context.getLog().debug(XmlUtils.marshaltoString(rPr, true, true));					
			}
			
			// Does our rPr contain anything else?
			StringBuilder inlineStyle =  new StringBuilder();
			HtmlCssHelper.createCss(context.getWmlPackage(), rPr, inlineStyle);				
			appendTogglesTurnedOff(context, pStyleVal, rPr, inlineStyle);
			if (inlineStyle.toString().equals("") ) {
				// Do nothing here - just keep existing style
				// (which if present, is a font definition obtained at w:t level)
			} else {
				String existingStyle = span.getAttribute("style");
				if (existingStyle==null
						|| existingStyle.trim().equals("")) {
					span.setAttribute("style", inlineStyle.toString() );
				} else {
					span.setAttribute("style", inlineStyle.toString() + ";" + existingStyle );					
				}
			}
		}
	}

    /**
     * The XSLT pathway's form of the HTML visitor's shapes ({@link HtmlShapes}): a DrawingML shape's, group's or
     * canvas's box, holding its drawing and its shapes' text. childResults holds one element for each of its shapes
     * with a text box, in document order (the XSLT's {@code box}), with that text box's converted content.
     *
     * @since 17.3.7 (CR-080 phase 5)
     */
    public static org.w3c.dom.DocumentFragment createShape(HTMLConversionContext context,
			org.w3c.dom.traversal.NodeIterator anchorIt, org.w3c.dom.traversal.NodeIterator childResultsIt) {
		try {
			org.w3c.dom.Node anchorNode = (anchorIt==null) ? null : anchorIt.nextNode();
			if (anchorNode==null) return null;
			Unmarshaller u = Context.jc.createUnmarshaller();
			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
			Object anchorOrInline = XmlUtils.unwrap(u.unmarshal(anchorNode));
			Document document = XmlUtils.getNewDocumentBuilder().newDocument();
			HtmlShapes.Box box = HtmlShapes.create(context, anchorOrInline, document);
			if (box==null) return null;
			document.appendChild(box.element);
			org.w3c.dom.Node results = (childResultsIt==null) ? null : childResultsIt.nextNode();
			List<org.w3c.dom.Node> boxes = new ArrayList<org.w3c.dom.Node>();
			if (results!=null) {
				for (org.w3c.dom.Node n = results.getFirstChild(); n!=null; n = n.getNextSibling()) {
					if (n.getNodeType()==org.w3c.dom.Node.ELEMENT_NODE && "box".equals(n.getLocalName())) boxes.add(n);
				}
			}
			for (int i = 0; i < box.texts.size() && i < boxes.size(); i++) {
				org.w3c.dom.Element container = box.texts.get(i);
				if (container==null) continue;
				for (org.w3c.dom.Node n = boxes.get(i).getFirstChild(); n!=null; n = n.getNextSibling()) XmlUtils.treeCopy(n, container);
				HtmlShapes.phrasing(container);
			}
			org.w3c.dom.DocumentFragment docfrag = document.createDocumentFragment();
			docfrag.appendChild(document.getDocumentElement());
			return docfrag;
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return null;
		}
    }
}
