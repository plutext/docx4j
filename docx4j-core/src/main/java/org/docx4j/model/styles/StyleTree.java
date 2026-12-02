package org.docx4j.model.styles;

import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.model.PropertyResolver;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.wml.DocDefaults;
import org.docx4j.wml.HpsMeasure;
import org.docx4j.wml.PPr;
import org.docx4j.wml.RPr;
import org.docx4j.wml.Style;
import org.docx4j.wml.Styles;
import org.docx4j.wml.PPrBase.Spacing;
import org.docx4j.wml.Style.BasedOn;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.xml.bind.JAXBException;

/**
 * Represent a style hierarchy as a tree.
 * 
 * TODO - need a way to update/refresh.
 * 
 * This is useful for creating certain representations
 * (eg CSS).
 * 
 * @author jharrop
 *
 */
public class StyleTree {
	
	private static Logger log = LoggerFactory.getLogger(StyleTree.class);

	/**
	 * Tree of table styles
	 */
	private Tree<AugmentedStyle> tableTree = new Tree<AugmentedStyle>();
	public Tree<AugmentedStyle> getTableStylesTree() {
		return tableTree;
	}
	
	/**
	 * Tree of paragraph styles
	 */
	private Tree<AugmentedStyle> pTree = new Tree<AugmentedStyle>();
	public Tree<AugmentedStyle> getParagraphStylesTree() {
		return pTree;
	}

	/**
	 * Tree of character styles
	 */
	private Tree<AugmentedStyle> cTree = new Tree<AugmentedStyle>();
	public Tree<AugmentedStyle> getCharacterStylesTree() {
		return cTree;
	}

	private StyleTree() {};
	
	String ROOT_NAME = "DocDefaults";
	
	
	/**
	 * Build a StyleTree for stylesInUse.
	 * 
	 * @param stylesInUse styles actually in use in the main document part,
	 *                    headers/footers, footnotes/endnotes
	 * @param allStyles   styles defined in the style definitions part
	 * @throws CyclicStylesException 
	 */
	public StyleTree(Set<String> stylesInUse, Map<String, Style> allStyles, DocDefaults docDefaults, Style normal) throws CyclicStylesException {

		init(stylesInUse, allStyles, docDefaults, normal, null, null);

	}

	/**
	 * Build a StyleTree for stylesInUse.
	 * 
	 * @param stylesInUse styles actually in use in the main document part,
	 *                    headers/footers, footnotes/endnotes
	 * @param allStyles   styles defined in the style definitions part
	 * @throws CyclicStylesException 
	 * @since 11.1.3
	 */
	public StyleTree(Set<String> stylesInUse, Map<String, Style> allStyles, DocDefaults docDefaults, Style normal,
			Style defaultCharStyle, Style defaultTableStyle) throws CyclicStylesException {

		init(stylesInUse, allStyles, docDefaults, normal, defaultCharStyle, defaultTableStyle);
	}

	/**
	 * Build a StyleTree for stylesInUse.
	 * 
	 * @param stylesInUse styles actually in use in the main document part,
	 *                    headers/footers, footnotes/endnotes
	 * @param allStyles   styles defined in the style definitions part
	 * @throws CyclicStylesException 
	 */
	public void init(Set<String> stylesInUse, Map<String, Style> allStyles, DocDefaults docDefaults, Style normal,
			Style defaultCharStyle, Style defaultTableStyle) throws CyclicStylesException {

		// each style's effective base; the map's order is taken for the styles part's (a cycle is broken at its
		// first style), and a default style the caller didn't give is looked for among the styles
		effective = BasedOnChains.of(allStyles,
				normal != null ? normal : defaultOf(allStyles, "paragraph", "Normal"),
				defaultCharStyle != null ? defaultCharStyle : defaultOf(allStyles, "character", "DefaultParagraphFont"),
				defaultTableStyle != null ? defaultTableStyle : defaultOf(allStyles, "table", null),
				new ArrayList<Style>(allStyles.values()));

//		new Throwable().printStackTrace();
		
		// Set up Table style tree
		if (defaultTableStyle == null) {
			tableTree.setRootElement(new Node<AugmentedStyle>(tableTree, "table-root", null));
		} else {
			AugmentedStyle as = new AugmentedStyle(defaultTableStyle);
			tableTree.setRootElement(new Node<AugmentedStyle>(tableTree, "table-root", as));
		}
		for (String styleId : stylesInUse) {
        	if (tableTree.get(styleId)==null) {
        		
            	Style style = allStyles.get(styleId);
                if (style == null ) {
                	log.warn("Couldn't find style: " + styleId);
                	continue;
                } else if (style.getType()==null) {
                    if(log.isWarnEnabled()) {
                        log.warn("missing type: " + XmlUtils.marshaltoString(style));
                    }
                } else
        		// Is it a table style?
        		if (style.getType().equals("table")) {                
	            	// Need to create a node for this
	        		this.addNode(styleId, allStyles, tableTree);
        		}
        	}
        }
		

		// Set up Paragraph style tree 
        try {
			createVirtualStylesForDocDefaults(docDefaults, normal);
		} catch (Docx4JException e) {
			// shouldn't happen
			log.error(e.getMessage(), e);
			return;
		}
        Style rootStyle = this.styleDocDefaults;
        if (rootStyle==null) {
        	pTree.setRootElement(new Node<AugmentedStyle>(pTree, "p-root", null));
        } else {
        	AugmentedStyle as = new AugmentedStyle(rootStyle);        	
        	pTree.setRootElement(new Node<AugmentedStyle>(pTree, ROOT_NAME, as));        	
        }
        	
        for (String styleId : stylesInUse ) {
        	if (pTree.get(styleId)==null) {
        		
            	Style style = allStyles.get(styleId);
                if (style == null ) {
                	log.warn("Couldn't find style: " + styleId);
                	// See BrokenStyleRemediator for some causes of this, and potential fix
                	continue;
                } 
                                
        		// Is it a paragraph style?
        		if (style.getType()!=null 
        				&& style.getType().equals("paragraph")) {                
	            	// Need to create a node for this
        			log.debug("Adding '" +  styleId + "' to paragraph tree" );
	        		this.addNode(styleId, allStyles, pTree);
        		}
        	} else {
        		log.debug(styleId + " is already in paragraph tree");
        	}
        }
        
		// Set up Character style tree
		if (defaultCharStyle == null) {
			cTree.setRootElement(new Node<AugmentedStyle>(cTree, "c-root", null));
		} else {
			AugmentedStyle as = new AugmentedStyle(defaultCharStyle);
			cTree.setRootElement(new Node<AugmentedStyle>(cTree, "c-root", as));
		}
		for (String styleId : stylesInUse) {
        	if (cTree.get(styleId)==null) {
        		
            	Style style = allStyles.get(styleId);
                if (style == null ) {
                	log.warn("Couldn't find style: " + styleId);
                	continue;
                } 	        		
        		// Is it a character style?
        		if (style.getType()!=null 
        				&& style.getType().equals("character")) {                
	            	// Need to create a node for this
	        		this.addNode(styleId, allStyles, cTree);
        		}
        	} else {
        		log.debug(styleId + " is already in character tree");
        	}
        }        
	}
	
	/** The style each style is in effect based on, as Word has it once loaded: the tree's parents */
	private BasedOnChains effective;

	/** The default style of a type among the styles, where the caller gave none */
	private static Style defaultOf(Map<String, Style> allStyles, String type, String usualId) {
		for (Style s : allStyles.values()) {
			if (s != null && type.equals(s.getType()) && s.isDefault()) return s;
		}
		Style usual = usualId == null ? null : allStyles.get(usualId);
		return usual != null && type.equals(usual.getType()) ? usual : null;
	}

	/**
	 * Adds the style to the tree, with the styles it is based on that are not there yet.
	 *
	 * <p>A style's parent is the style it is in effect based on, as Word has it once it has loaded the styles
	 * ({@link BasedOnChains}): the style its w:basedOn names, or, where that would put it more than
	 * {@value BasedOnChains#MAX_LEVEL} levels from its chain's root, the default style of its type.  So no style is
	 * deeper in the tree than that, and its HTML class attribute lists the styles which apply to it.  A style
	 * based on nothing, on a style that doesn't exist, or at which a cycle is broken, hangs from the root, as if
	 * based on the document defaults.  The chain is climbed in a loop, not by recursion.</p>
	 *
	 * @return the style's node, or null if it is not added (it doesn't exist, or its w:basedOn has no w:val)
	 */
	private Node<AugmentedStyle> addNode(String styleId, Map<String, Style> allStyles,
			Tree<AugmentedStyle> tree) throws CyclicStylesException {

		if (effective.inCycle(styleId)) {
			// reports the cycle (throws if docx4j.properties says so)
			StyleUtil.isCyclic(styleId, java.util.Collections.singletonList(styleId), log);
		}

		List<Style> chain = new ArrayList<Style>(); // styleId's style first, then the style it is based on, ...
		Node<AugmentedStyle> anchor = null; // a node already in the tree that the chain hangs from; null: the root
		String id = styleId;
		while (id != null) {
			Style style = allStyles.get(id);
			if (style == null) {
				log.error("Couldn't find style: " + id);
				break;
			}
			if (style.getBasedOn() != null && style.getBasedOn().getVal() == null) {
				log.error("No basedOn set for: " + style.getStyleId());
				break;
			}
			chain.add(style);
			String basedOn = effective.effectiveBase(id);
			if (basedOn == null) {
				break;
			}
			log.debug(id + " ..based on " + basedOn);
			anchor = tree.get(basedOn);
			if (anchor != null) {
				break;
			}
			id = basedOn;
		}

		if (chain.isEmpty()) {
			return null;
		}

		// Attach from the top of the chain down
		Node<AugmentedStyle> parent = anchor;
		Node<AugmentedStyle> n = null;
		for (int i = chain.size() - 1; i >= 0; i--) {
			Style style = chain.get(i);
			if (parent == null) {
				// Based on nothing (or on nothing usable): make it basedOn DocDefaults, on a clone, so as not to
				// alter the document proper. You can have more than 1 node which isn't based on anything.
				if (style.getBasedOn() != null) {
					log.warn("Couldn't find parent style " + style.getBasedOn().getVal() + " for "
							+ style.getStyleId() + ", so attaching to root.");
				} else {
					log.debug("Style " + style.getStyleId() + " is not based on anything; attaching to root.");
				}
				Style clonedStyle = XmlUtils.deepCopy(style);
				BasedOn based = Context.getWmlObjectFactory().createStyleBasedOn();
				based.setVal(ROOT_NAME);
				clonedStyle.setBasedOn(based);
				n = new Node<AugmentedStyle>(tree, style.getStyleId(), new AugmentedStyle(clonedStyle));
				tree.getRootElement().addChild(n);
			} else {
				n = new Node<AugmentedStyle>(tree, style.getStyleId(), new AugmentedStyle(style));
				log.debug("Adding " + n.styleId + " as child of " + parent.styleId);
				parent.addChild(n);
			}
			parent = n;
		}
		return n;
	}
	
/*	
	public static void main(String[] args) throws Exception {

		String inputfilepath = System.getProperty("user.dir") + "/sample-docs/StyleResolution.xml";
		WordprocessingMLPackage wmlPackage = WordprocessingMLPackage.load(new java.io.File(inputfilepath));		

		// Setup
    	Set<String> stylesInUse = wmlPackage.getMainDocumentPart().getStylesInUse();

    	
		Map<String, Style> allStyles = new HashMap<String, Style>();
		Styles styles = wmlPackage.getMainDocumentPart().getStyleDefinitionsPart(false).getJaxbElement();		
		for ( org.docx4j.wml.Style s : styles.getStyle() ) {				
			allStyles.put(s.getStyleId(), s);	
			log.debug("live style: " + s.getStyleId() );
		}
		
    	
		StyleTree st = new StyleTree(stylesInUse, allStyles,
				styles.getDocDefaults(), allStyles.get("Normal"));
		
		log.debug("\nParagraph styles\n");
		log.debug(st.pTree.toString());
		log.debug("\nCharacter styles\n");
		log.debug(st.cTree.toString());
		
		log.debug("\nParagraph classes\n");
		Iterator it = st.pTree.nodes.entrySet().iterator();
	    while (it.hasNext()) {
	        Map.Entry pairs = (Map.Entry)it.next();
	        
	        // Eclipse is fine with this, but not Ant.
	        // Underlying problem is http://bugs.sun.com/bugdatabase/view_bug.do?bug_id=6665356 (fixed in  7(b44) )   
	        // Preview Milestone 4 is b66.  
	        // Which fixes this problem (remember, you need jdk1.7.0/jre/lib/endorsed/jaxb-*
	        
	        Node<AugmentedStyle> n 
	        	= (Node<AugmentedStyle>)pairs.getValue();
	        List<Node<AugmentedStyle>> classVals =  st.pTree.climb(n);
	        
	        log.debug(n.name + ":'" + 
	        		getHtmlClassAttributeValue(st.pTree, n)
	        		+ "'");
	    }

	    log.debug("\nRun classes\n");
		it = st.cTree.nodes.entrySet().iterator();
	    while (it.hasNext()) {
	        Map.Entry pairs = (Map.Entry)it.next();
	        	        
	        Node<AugmentedStyle> n 
	        	= (Node<AugmentedStyle>)pairs.getValue();
	        List<Node<AugmentedStyle>> classVals =  st.cTree.climb(n);
	        
	        log.debug(n.name + ":'" + 
	        		getHtmlClassAttributeValue(st.cTree, n)
	        		+ "'");
	    }
	    
	}
*/
	
	/**
	 * The HTML class attribute for a style's node: the style and the styles it is in effect based on, nearest
	 * first (the tree's parents: never more than {@link StyleUtil#BASED_ON_CHAIN_LIMIT}), then the root's (the
	 * document defaults), each followed by a space. The CSS rules come in tree order, a style's after those it is based on.
	 */
	public static String getHtmlClassAttributeValue(Tree<AugmentedStyle> tree,
			Node<AugmentedStyle> n) {
    	if (n==null) {
    		log.error("Null node passed");
    		return null;
    	}
    	Node<AugmentedStyle> root = tree.getRootElement();
    	StringBuilder sb = new StringBuilder();
    	int styles = 0;
    	// up from the node: no further than the styles that apply (a chain may be far longer)
    	for (Node<AugmentedStyle> valNode = n; valNode != null && !valNode.equals(root)
    			&& styles < StyleUtil.BASED_ON_CHAIN_LIMIT; valNode = valNode.getParent()) {
        	if (valNode.getData()!=null) {
        		sb.append(valNode.styleId + " ");
        		styles++;
        	}
    	}
    	// the root (the document defaults); not a dummy root of no data (eg the character root node)
    	if (root != null && root.getData() != null) {
    		sb.append(root.styleId + " ");
    	}
        return sb.toString();
	}
	
	
	public class AugmentedStyle {
		
		private Style s;		
		
		public AugmentedStyle(Style s) {
			this.s = s;
		}

		public Style getStyle() {
			return s;
		}
		
	}
	
	Style styleDocDefaults;
	
	/**
	 * Manufacture a paragraph style from the following, so it can be used as the 
	 * root of our paragraph style tree.
	 * 
	 * 	<w:docDefaults>
			<w:rPrDefault>
				<w:rPr>
					<w:rFonts w:asciiTheme="minorHAnsi" w:eastAsiaTheme="minorHAnsi" w:hAnsiTheme="minorHAnsi" w:cstheme="minorBidi" />
					<w:sz w:val="22" />
					<w:szCs w:val="22" />
					<w:lang w:val="en-US" w:eastAsia="en-US" w:bidi="ar-SA" />
				</w:rPr>
			</w:rPrDefault>
			<w:pPrDefault>
				<w:pPr>
					<w:spacing w:after="200" w:line="276" w:lineRule="auto" />
				</w:pPr>
			</w:pPrDefault>
		</w:docDefaults>
		
		BEWARE: in a table, paragraph style ppr generally trumps table style ppr (but see below).
		The effect of including w:docDefaults in the style hierarchy
		is that they trump table style ppr, but they should not!
		
	 * There is no need for a doc defaults character style.
	 * The reason for this is that Word seems to ignore Default Paragraph Style!
	 * So the run formatting comes from paragraph style + explicit character style (if any),
	 * plus direct formatting.
	 * 
	 * ------------------
	 * 		
     * w:compatSetting[w:name="overrideTableStyleFontSizeAndJustification"]
     * is defined in [MS-DOCX] 
     * 
     * If this value is true, then the style hierarchy of the document is evaluated as specified 
     * in [ISO/IEC29500-1:2011] section 17.7.2.
     * 
		If this value is false, which is the default, then the following additional rules apply:
		
		If the default paragraph style (as specified in [ISO/IEC29500-1:2011] section 17.7.4.17) 
		specifies a font size of 11pt or 12pt, then that setting will not override the font size 
		specified by the table style for paragraphs in tables.
		
		If the default paragraph style (as specified in [ISO/IEC29500-1:2011] section 17.7.4.17) 
		specifies a justification of left, then that setting will not override the justification 
		specified by the table style for paragraphs in tables.
		

		Note org.docx4j.convert.out.common.preprocess.ParagraphStylesInTableFix		
		

	 */
    private void createVirtualStylesForDocDefaults(DocDefaults docDefaults, Style normal) throws Docx4JException {
    	
    	if (styleDocDefaults!=null) return; // been done already
    	
    	styleDocDefaults = Context.getWmlObjectFactory().createStyle();
    	styleDocDefaults.setStyleId(ROOT_NAME);
    	
    	styleDocDefaults.setType("paragraph");
    	
		org.docx4j.wml.Style.Name n = Context.getWmlObjectFactory().createStyleName();
    	n.setVal(ROOT_NAME);
    	styleDocDefaults.setName(n);
    					
		if (docDefaults == null) {
			log.info("No DocDefaults present");
			// The only way this can happen is if the
			// styles definition part is missing the docDefaults element
			// (these are present in docs created from Word, and
			// in our default styles, so maybe the user created it using
			// some 3rd party program?)
			try {

				docDefaults = (DocDefaults) XmlUtils
						.unmarshalString(StyleDefinitionsPart.docDefaultsString);
			} catch (JAXBException e) {
				throw new Docx4JException("Problem unmarshalling "
						+ StyleDefinitionsPart.docDefaultsString, e);
			}
		}

		// Setup documentDefaultPPr
		PPr documentDefaultPPr;
		if (docDefaults.getPPrDefault() == null) {
			log.info("No PPrDefault present");
			try {
				documentDefaultPPr = (PPr) XmlUtils
						.unmarshalString(StyleDefinitionsPart.pPrDefaultsString);
			} catch (JAXBException e) {
				throw new Docx4JException("Problem unmarshalling "
						+ StyleDefinitionsPart.pPrDefaultsString, e);
			}

		} else {
			documentDefaultPPr = docDefaults.getPPrDefault().getPPr();
			if (documentDefaultPPr==null) {
				documentDefaultPPr = Context.getWmlObjectFactory().createPPr();
			}
		}
		
		// If the docDefaults have no setting for w:spacing
		// then add it:
		if (documentDefaultPPr.getSpacing()==null) {
			Spacing spacing = Context.getWmlObjectFactory().createPPrBaseSpacing();
			documentDefaultPPr.setSpacing(spacing);
			spacing.setBefore(BigInteger.ZERO);
			spacing.setAfter(BigInteger.ZERO);
			spacing.setLine(BigInteger.valueOf(240));
		}

		// Setup documentDefaultRPr
		RPr documentDefaultRPr;
		if (docDefaults.getRPrDefault() == null) {
			log.info("No RPrDefault present");
			try {
				documentDefaultRPr = (RPr) XmlUtils
						.unmarshalString(StyleDefinitionsPart.rPrDefaultsString);
					// that includes font size 10
			} catch (JAXBException e) {
				throw new Docx4JException("Problem unmarshalling "
						+ StyleDefinitionsPart.rPrDefaultsString, e);
			}
		} else {
			documentDefaultRPr = docDefaults.getRPrDefault().getRPr();
			if (documentDefaultRPr==null) {
				documentDefaultRPr = Context.getWmlObjectFactory().createRPr();
			}
			// If default font size is not specified, set it to match Word default when unspecified (ie 10)
			// It is useful to have this explicitly, especially for XHTML Import
//	        <w:sz w:val="20"/>
//	        <w:szCs w:val="20"/>			
			if (documentDefaultRPr.getSz()==null) {
				HpsMeasure s10pt = Context.getWmlObjectFactory().createHpsMeasure();
				s10pt.setVal(BigInteger.valueOf(20));
				documentDefaultRPr.setSz(s10pt);
			}
			if (documentDefaultRPr.getSzCs()==null) {
				HpsMeasure s10pt = Context.getWmlObjectFactory().createHpsMeasure();
				s10pt.setVal(BigInteger.valueOf(20));
				documentDefaultRPr.setSzCs(s10pt);
			}
		}
    	
		styleDocDefaults.setPPr(documentDefaultPPr);
		styleDocDefaults.setRPr(documentDefaultRPr);
		
		// Now point Normal at this
//		Style normal = getDefaultParagraphStyle();
		if (normal==null) {
			log.info("No default paragraph style!!");
			normal = Context.getWmlObjectFactory().createStyle();
			normal.setType("paragraph");
			normal.setStyleId("Normal");
			
			n = Context.getWmlObjectFactory().createStyleName();
			n.setVal("Normal");
			normal.setName(n);
//			this.getJaxbElement().getStyle().add(normal);	
			
			normal.setDefault(Boolean.TRUE); // @since 3.2.0
		}
		

        if(log.isDebugEnabled()) {
            log.debug("Set virtual style, id '" + styleDocDefaults.getStyleId() + "', name '" + styleDocDefaults.getName().getVal() + "'");
            log.debug(XmlUtils.marshaltoString(styleDocDefaults, true, true));
        }
		
		
    	
    }
	

}
