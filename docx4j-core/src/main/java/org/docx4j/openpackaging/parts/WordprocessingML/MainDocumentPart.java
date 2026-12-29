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

package org.docx4j.openpackaging.parts.WordprocessingML;



import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.xml.bind.JAXBException;

import org.docx4j.TraversalUtil;
import org.docx4j.jaxb.McMode;
import org.docx4j.TraversalUtil.CallbackImpl;
import org.docx4j.XmlUtils;
import org.docx4j.fonts.CJKToEnglish;
import org.docx4j.fonts.RunFontSelector;
import org.docx4j.jaxb.Context;
import org.docx4j.jaxb.McIgnorableNamespaceDeclarator;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.styles.StyleTree;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.exceptions.InvalidFormatException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.ThemePart;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.Body;
import org.docx4j.wml.Br;
import org.docx4j.wml.CTEndnotes;
import org.docx4j.wml.CTFootnotes;
import org.docx4j.wml.Comments;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.Ftr;
import org.docx4j.wml.Hdr;
import org.docx4j.wml.Lvl;
import org.docx4j.wml.Numbering;
import org.docx4j.wml.P;
import org.docx4j.wml.P.Hyperlink;
import org.docx4j.wml.PPr;
import org.docx4j.wml.R;
import org.docx4j.wml.CTLanguage;
import org.docx4j.wml.RFonts;
import org.docx4j.wml.RPr;
import org.docx4j.wml.RStyle;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.SdtPr;
import org.docx4j.wml.Style;
import org.docx4j.wml.Styles;
import org.docx4j.wml.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;


/**
 * @author jharrop
 *
 */
public class MainDocumentPart extends DocumentPart<org.docx4j.wml.Document> implements ContentAccessor  {

	private static final String MC = "http://schemas.openxmlformats.org/markup-compatibility/2006";
	private static final String WORD_2003 = "http://schemas.microsoft.com/office/word/2003/wordml";
	private static final String XML_PACKAGE = "http://schemas.microsoft.com/office/2006/xmlPackage";

	/**
	 * What a branch at this part's root gives (WD REQ-317, CR-079): nothing an empty document, as Word reads it; one
	 * {@code w:document} that one; several joined, each body's content before the next's, as Word joins them (WD REQ-322),
	 * a property a later one doesn't state standing from an earlier. A {@code w:body} or a {@code w:p} goes in a document of
	 * its own, as Word reads it (WD REQ-319). Anything else gives no root.
	 *
	 * @since 17.3.6
	 */
	@Override
	protected Object rootFrom(List<Object> held) {
		if (held.isEmpty()) {
			org.docx4j.wml.Document empty = Context.getWmlObjectFactory().createDocument();
			org.docx4j.wml.Body body = Context.getWmlObjectFactory().createBody();
			body.setParent(empty);
			empty.setBody(body);
			return empty;
		}
		org.docx4j.wml.Document joined = null;
		for (Object o : held) {
			org.docx4j.wml.Document next = o instanceof org.w3c.dom.Element ? documentOf((org.w3c.dom.Element) o) : documentOf(o);
			if (next == null) continue;
			if (joined != null) join(joined, next);
			joined = next;
		}
		return joined;
	}

	/** The object as a document, or null where it can't stand as one. */
	private static org.docx4j.wml.Document documentOf(Object o) {
		if (o instanceof org.docx4j.wml.Document) return (org.docx4j.wml.Document) o;
		org.docx4j.wml.Body body;
		if (o instanceof org.docx4j.wml.Body) {
			body = (org.docx4j.wml.Body) o;
		} else if (o instanceof org.docx4j.wml.P) {
			body = Context.getWmlObjectFactory().createBody();
			((org.docx4j.wml.P) o).setParent(body);
			body.getContent().add(o);
		} else {
			return null;
		}
		org.docx4j.wml.Document document = Context.getWmlObjectFactory().createDocument();
		body.setParent(document);
		document.setBody(body);
		return document;
	}

	/**
	 * An element nothing binds, in a branch at the root, reads as it does standing as the root (WD REQ-317): an unknown one (mr-40),
	 * and a w:sdt, which arrives under its private name and is given its own back, so that a block one stands as the body (rq-30).
	 * Null where it reads as no document.
	 */
	private org.docx4j.wml.Document documentOf(org.w3c.dom.Element element) {
		org.w3c.dom.Document source = XmlUtils.neww3cDomDocument();
		source.appendChild(org.docx4j.jaxb.McBranchSdt.restore((org.w3c.dom.Element) source.importNode(element, true)));
		javax.xml.transform.dom.DOMResult result = new javax.xml.transform.dom.DOMResult();
		try {
			org.docx4j.utils.DeepStack.transform(source, org.docx4j.jaxb.JaxbValidationEventHandler.getMcPreprocessor(), preprocessorParameters(), result);
			Object read = XmlUtils.unwrap(XmlUtils.unmarshal(result.getNode()));
			return read instanceof org.docx4j.wml.Document ? (org.docx4j.wml.Document) read : null;
		} catch (Docx4JException | JAXBException | java.io.IOException | javax.xml.transform.TransformerConfigurationException e) {
			log.debug(getPartName() + ": " + element.getNodeName() + " in the branch at the root doesn't read as a document", e);
			return null;
		}
	}

	/** Tells {@code mc-preprocessor.xslt} this is the part its rule for a root applies to (CR-079 D9). */
	@Override
	protected java.util.Map<String, Object> preprocessorParameters() {
		return java.util.Collections.<String, Object>singletonMap("mainDocumentPart", Boolean.TRUE);
	}

	/**
	 * A failed read's root, where it is one Word opens and shows nothing of (WD REQ-320), and null where Word refuses it
	 * (WD REQ-318) or the failure isn't the root's. Asked once, after a read has failed, so a document that reads pays nothing.
	 */
	@Override
	protected String unexpectedRootOf(JAXBException e) {
		org.docx4j.jaxb.UnexpectedRootException unexpected = null;
		for (Throwable t = e; t != null && unexpected == null; t = t.getCause() == t ? null : t.getCause()) {
			if (t instanceof org.docx4j.jaxb.UnexpectedRootException) unexpected = (org.docx4j.jaxb.UnexpectedRootException) t;
		}
		Object held = unexpected == null ? null : unexpected.getHeld();
		if (held != null && !(held instanceof org.w3c.dom.Element)) return boundRoot(held);
		// JAXB knowing the name is what parts a known root from an unknown: their rules differ
		boolean known = unexpected != null && held == null;
		org.w3c.dom.Element root = held != null
				? org.docx4j.jaxb.McBranchSdt.restore((org.w3c.dom.Element) XmlUtils.neww3cDomDocument().importNode((org.w3c.dom.Element) held, true))
				: sourceRoot();
		if (root == null || isReadRoot(root) || refusedRoot(root, known)) return null;
		return root.getNodeName();
	}

	/** What JAXB bound in a branch at the root, by its element name: not every global element can be marshalled on its own. */
	private static String boundRoot(Object held) {
		javax.xml.namespace.QName name = Context.jc.createJAXBIntrospector().getElementName(held);
		if (name == null || refusedByName(name.getNamespaceURI(), name.getLocalPart())) return null;
		String prefix = org.docx4j.jaxb.NamespacePrefixMappings.getPreferredPrefixStatic(name.getNamespaceURI(), null, false);
		return prefix == null || prefix.isEmpty() ? name.getLocalPart() : prefix + ":" + name.getLocalPart();
	}

	/** The part's root as the file has it; null where it isn't well formed. */
	private org.w3c.dom.Element sourceRoot() {
		if (getPackage() == null || getPackage().getSourcePartStore() == null) return null; // read from a caller's stream
		try (java.io.InputStream is = getPackage().getSourcePartStore().loadPart(getPartName().getName().substring(1))) {
			return XmlUtils.getNewDocumentBuilder().parse(is).getDocumentElement();
		} catch (Docx4JException | java.io.IOException | org.xml.sax.SAXException ex) {
			return null;
		}
	}

	/** A root whose read failed for some other reason than being the root. */
	private static boolean isReadRoot(org.w3c.dom.Element root) {
		return Namespaces.NS_WORD12.equals(root.getNamespaceURI()) && "document".equals(root.getLocalName())
				|| MC.equals(root.getNamespaceURI()) && "AlternateContent".equals(root.getLocalName());
	}

	/** WD REQ-318: a root Word refuses, by its name or by what it holds. */
	private static boolean refusedRoot(org.w3c.dom.Element root, boolean known) {
		String ns = root.getNamespaceURI();
		if (refusedByName(ns, root.getLocalName())) return true;
		if (Namespaces.NS_WORD12.equals(ns)) {
			// a w:sdtContent JAXB took as a row control's holds rows, which Word refuses (rq-21, rq-22); an empty one was read already
			if (known) return "sdtContent".equals(root.getLocalName());
			// a run, or a control of runs, where a body's content stands (rq-11)
			return holds(root, "document") || holds(root, "r") || holdsRunControl(root);
		}
		if (ns != null && org.docx4j.jaxb.McSelection.understoodNamespaces().contains(ns)) return false;
		return !ignorable(root) && (holds(root, "document") || holds(root, "p"));
	}

	private static boolean refusedByName(String ns, String local) {
		// w:txbxContent, a text box's content where a body's content stands, as Word refuses it in a branch (rq-31; WD 0.103)
		return Namespaces.NS_WORD12.equals(ns) && ("footnotes".equals(local) || "endnotes".equals(local) || "tc".equals(local) || "txbxContent".equals(local))
				|| WORD_2003.equals(ns) && "wordDocument".equals(local) || XML_PACKAGE.equals(ns) && "package".equals(local);
	}

	/** A w:tr directly in the element, or a w:sdt there whose w:sdtContent holds one: content for a table, not a body. */
	private static boolean holdsRows(org.w3c.dom.Element root) {
		if (root == null) return false;
		if (holds(root, "tr")) return true;
		for (org.w3c.dom.Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n.getNodeType() != org.w3c.dom.Node.ELEMENT_NODE || !Namespaces.NS_WORD12.equals(n.getNamespaceURI()) || !"sdt".equals(n.getLocalName())) continue;
			for (org.w3c.dom.Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (c.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE && "sdtContent".equals(c.getLocalName()) && holds((org.w3c.dom.Element) c, "tr")) return true;
			}
		}
		return false;
	}

	/** A w:sdt directly in the element whose w:sdtContent holds a w:r. */
	private static boolean holdsRunControl(org.w3c.dom.Element root) {
		for (org.w3c.dom.Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n.getNodeType() != org.w3c.dom.Node.ELEMENT_NODE || !Namespaces.NS_WORD12.equals(n.getNamespaceURI()) || !"sdt".equals(n.getLocalName())) continue;
			for (org.w3c.dom.Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (c.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE && "sdtContent".equals(c.getLocalName()) && holds((org.w3c.dom.Element) c, "r")) return true;
			}
		}
		return false;
	}

	private static boolean holds(org.w3c.dom.Element root, String local) {
		for (org.w3c.dom.Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE && Namespaces.NS_WORD12.equals(n.getNamespaceURI()) && local.equals(n.getLocalName())) return true;
		}
		return false;
	}

	/** Whether the root's own namespace is one its mc:Ignorable names. */
	private static boolean ignorable(org.w3c.dom.Element root) {
		String ns = root.getNamespaceURI();
		if (ns == null) return false;
		for (String prefix : root.getAttributeNS(MC, "Ignorable").trim().split("\\s+")) {
			if (!prefix.isEmpty() && ns.equals(root.lookupNamespaceURI(prefix))) return true;
		}
		return false;
	}

	/**
	 * A root that isn't a {@code w:document} (WD REQ-319; CR-079 D9): one Word reads as a document stands as one, and any other
	 * fails the read, naming it, in place of a ClassCastException at the first use.
	 *
	 * @since 17.3.6
	 */
	@Override
	protected void resolveOtherRoot() throws JAXBException {
		Object root = jaxbElement;
		if (root == null || root instanceof org.docx4j.wml.Document) return;
		org.docx4j.wml.Document document = documentOf(root);
		// an empty w:sdtContent is an empty document, as Word reads it (rq-20). The source decides, not the class JAXB bound: the
		// Reference Implementation binds a row control's, MOXy a block's, which drops the rows Word refuses (rq-21, rq-22)
		if (document == null && root instanceof org.docx4j.wml.SdtContent && ((org.docx4j.wml.SdtContent) root).getContent().isEmpty()
				&& !holdsRows(sourceRoot())) {
			document = (org.docx4j.wml.Document) rootFrom(java.util.Collections.emptyList());
		}
		if (document == null) {
			jaxbElement = null;
			org.w3c.dom.Element source = sourceRoot();
			throw new org.docx4j.jaxb.UnexpectedRootException(getPartName() + " has a root it can't hold, "
					+ (source == null ? root.getClass().getName() : source.getNodeName()));
		}
		log.warn(getPartName() + ": a " + root.getClass().getSimpleName() + " at the root, read as Word reads it; a save writes a w:document");
		jaxbElement = document;
	}

	private static void join(org.docx4j.wml.Document earlier, org.docx4j.wml.Document later) {
		if (later.getBackground() == null && earlier.getBackground() != null) {
			earlier.getBackground().setParent(later);
			later.setBackground(earlier.getBackground());
		}
		org.docx4j.wml.Body from = earlier.getBody();
		if (from == null) return;
		org.docx4j.wml.Body to = later.getBody();
		if (to == null) {
			from.setParent(later);
			later.setBody(from);
			return;
		}
		// as two w:body in one document join: the final w:sectPr merged, a body with none passed over (WD REQ-322)
		org.docx4j.jaxb.RepeatedChildren.joinBodies(from, to);
	}

	
	private static Logger log = LoggerFactory.getLogger(MainDocumentPart.class);
		
	
	public MainDocumentPart(PartName partName) throws InvalidFormatException {
		super(partName);
		init();
	}
	public MainDocumentPart() throws InvalidFormatException {
		super(new PartName("/word/document.xml"));
		init();
	}
		
	public void init() {
		// Used if this Part is added to [Content_Types].xml 
		setContentType(new  org.docx4j.openpackaging.contenttype.ContentType( 
				org.docx4j.openpackaging.contenttype.ContentTypes.WORDPROCESSINGML_DOCUMENT));
		
		/*
		 * From [MS-OE376]
		 * 
		 * 2.1.8 Part 1 Section 11.3.10, Main Document Part
		 * 
		 * a. The standard states that the content type for the Main Document part is: 
		 * 
		 *        application/vnd.openxmlformats-officedocument.wordprocessingml.main+xml.
		 *        
		 *    Office uses the following content type for the Main Document part: 
		 *    
		 *        application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml.
		 *        
		 * This note applies to the following products: 2007, 2007 SP1, 2007 SP2.
		 */

		// Used when this Part is added to a rels 
		setRelationshipType(Namespaces.DOCUMENT);
	}	
	
	@Override
    protected void setMceIgnorable(McIgnorableNamespaceDeclarator namespacePrefixMapper) {

		// NB it is up to you to jaxbElement.setIgnorable; see further McIgnorableNamespaceDeclarator
		
//		MainDocumentPartMceIgnorableHelper helper = new MainDocumentPartMceIgnorableHelper();
//		this.jaxbElement.setIgnorable(
//				helper.getMceIgnorable(this.getJaxbElement().getBody()));
		
		namespacePrefixMapper.setMcIgnorable(
				this.getJaxbElement().getIgnorable() );
	}

	@Override
	public String getMceIgnorable() {
    	return this.getJaxbElement().getIgnorable();
    }
	
    
    

    /**
     * Convenience method to getJaxbElement().getBody().getContent()
     * @since 2.7
     */
    public List<Object> getContent() {
    	
    	// a document that could not be read is not replaced by an empty one (CR-065 D1)
    	contentsOrNew(() -> Context.getWmlObjectFactory().createDocument());
    	if (this.getJaxbElement().getBody()==null) {
    		this.getJaxbElement().setBody(
    				Context.getWmlObjectFactory().createBody() );
    	}
    	
    	return this.getJaxbElement().getContent();
    }	
	
	private volatile PropertyResolver propertyResolver;

	/**
	 * get the PropertyResolver, creating if necessary.
	 *
	 * <p>Since 17.3.9 this adds nothing to the package (CR-085 D3 (c), WD REQ-204): where the package has no styles
	 * part, the resolver is {@link #getPropertyResolverAddingNothing()}'s, over docx4j's default styles held apart
	 * ({@link #getDefaultStylesHeldApart()}) with Word's document defaults
	 * ({@link org.docx4j.model.styles.DocumentDefaults}), so a render (PDF, HTML) leaves such a package without a
	 * styles part, and a save afterwards writes what was loaded.  Until 17.3.9 it added docx4j's default styles
	 * part, which states Word 2010's defaults.  An edit still gets the part: activating a style through this
	 * resolver ({@code activateStyle}) adds docx4j's default styles part to the package and puts the style there, and
	 * other code that wants the part asks for it, {@code getStyleDefinitionsPart(true)}.  Once the package has a
	 * styles part, the resolver this method gives is a new one, over it (and {@link #getStyleTree()}'s tree is made
	 * again), so ask again rather than keep a resolver from before.</p>
	 *
	 * @throws Docx4JException
	 */
	public PropertyResolver getPropertyResolver() throws Docx4JException {
		return getPropertyResolver(true);
	}

	private volatile StyleDefinitionsPart defaultStylesHeldApart;

	/**
	 * docx4j's default styles (its {@code styles.xml} resource: Normal, the headings, Normal Table ..) in a part
	 * which is NOT in the package, and without the resource's {@code w:docDefaults}: what a package that has no styles
	 * part is read with.  Such a package states no document defaults, so Word's apply
	 * ({@link org.docx4j.model.styles.DocumentDefaults}, CR-085).  One per main document part, made on first use.
	 *
	 * @since 17.3.9
	 */
	public StyleDefinitionsPart getDefaultStylesHeldApart() {
		StyleDefinitionsPart p = defaultStylesHeldApart;
		if (p == null) {
			synchronized (this) {
				if (defaultStylesHeldApart == null) {
					try {
						StyleDefinitionsPart made = new StyleDefinitionsPart();
						made.unmarshalDefaultStyles();
						made.getJaxbElement().setDocDefaults(null);
						defaultStylesHeldApart = made;
					} catch (Exception e) {
						// the resource is docx4j's own: unreadable, the installation is broken
						throw new IllegalStateException("docx4j's default styles couldn't be read", e);
					}
				}
				p = defaultStylesHeldApart;
			}
		}
		return p;
	}

	/**
	 * The styles to read this package with: its styles part, or, where it has none,
	 * {@link #getDefaultStylesHeldApart()}, which is not in the package.  For a reader (an exporter, the font
	 * discovery), which mustn't add a part to the package it reads; the resolver ({@link #getPropertyResolver()})
	 * and the style tree ({@link #getStyleTree()}) are over the same styles.  A style added to the part held apart
	 * is not saved.
	 *
	 * @return never null
	 * @since 17.3.9
	 */
	public StyleDefinitionsPart getStylesForReading() {
		StyleDefinitionsPart own = getStyleDefinitionsPart(false);
		return own != null ? own : getDefaultStylesHeldApart();
	}

	/**
	 * The document defaults in effect: what the styles part's {@code w:docDefaults} states, and Word's own where an
	 * element (or the styles part) is absent (CR-085).  A snapshot.
	 *
	 * @since 17.3.9
	 */
	public org.docx4j.model.styles.DocumentDefaults getDocumentDefaults() {
		return org.docx4j.model.styles.DocumentDefaults.of(getStyleDefinitionsPart(false));
	}

	/**
	 * get the PropertyResolver
	 * 
	 * @param create whether to create if null
	 * @return
	 * @throws Docx4JException 
	 * @since 11.5.2
	 */
	private volatile PropertyResolver resolverAddingNothing;

	/**
	 * For a reader, which mustn't change the package it reads (WD REQ-204): {@link #getPropertyResolver()} where the package has a
	 * styles part, as it has once that resolver exists, and otherwise one over docx4j's default styles that, unlike it, doesn't add them to the
	 * package, so that a later save writes no styles part the reading made.
	 *
	 * @since 17.3.6
	 */
	public PropertyResolver getPropertyResolverAddingNothing() throws Docx4JException {
		if (getStyleDefinitionsPart(false) != null) return getPropertyResolver();
		PropertyResolver r = resolverAddingNothing;
		if (r == null) {
			synchronized (this) {
				if (resolverAddingNothing == null) resolverAddingNothing = PropertyResolver.overDefaultStyles((WordprocessingMLPackage) this.pack);
				r = resolverAddingNothing;
			}
		}
		return r;
	}

	public PropertyResolver getPropertyResolver(boolean create) throws Docx4JException {
		
		// create=false is only really necessary where a StackOverflow is a possibility;
		// eg getPropertyResolver() being invoked from PropertyResolver's constructor.

		/* NB once created, this is kept for the life of the package.  Since 17.0.4, a
		 * style added to the styles part later is still found (see
		 * PropertyResolver.getLiveStyle); for a style modified or removed, use
		 * PropertyResolver.refresh(). */
		if (create && propertyResolver == null) {
			// a package with no styles part: a resolver that adds none (CR-085 D3 (c)); it isn't kept as
			// propertyResolver, so that once the package has a styles part the resolver is over that
			if (getStyleDefinitionsPart(false) == null) return getPropertyResolverAddingNothing();
			synchronized (this) { // two threads exporting at once share one resolver (CR-015 phase 3)
				if (propertyResolver == null) {
					propertyResolver = new PropertyResolver((WordprocessingMLPackage) this.pack);
				}
			}
		}
		return propertyResolver;
	}
	
	private StyleTree styleTree;
	/** The styles the cached tree was built over: the package's part, or the one held apart.  A tree built over the
	 *  styles held apart is made again once the package has a styles part (CR-085). */
	private StyleDefinitionsPart styleTreeOver;
	public StyleTree getStyleTree() throws CyclicStylesException {
		return getStyleTree(false); // preserve existing behaviour
	}
	
	public StyleTree getStyleTree(boolean refresh) throws CyclicStylesException {
		// refresh is post 2.7.1
		
		if (refresh || styleTree==null || styleTreeOver != getStylesForReading()) {
			
			log.debug("Preparing StyleTree");

//		    try {
//				getStyleDefinitionsPart().createVirtualStylesForDocDefaults();
//			} catch (Docx4JException e) {
//				// Shouldn't happen, so catch here
//				log.error(e.getMessage(), e);
//			}
	    	
//			// Get these first, so we can be sure they are defined... 
//			Style defaultParagraphStyle = getStyleDefinitionsPart().getDefaultParagraphStyle();
//			Style defaultCharacterStyle = getStyleDefinitionsPart().getDefaultCharacterStyle();
			
			// Styles defined in StyleDefinitionsPart
			Map<String, Style> allStyles = new java.util.LinkedHashMap<String, Style>(); // in the part's order
			// the package's styles, or docx4j's defaults held apart where it has no styles part: this adds
			// nothing to the package (CR-085 D3 (c))
			StyleDefinitionsPart sdp = getStylesForReading();
			Styles styles = sdp.getJaxbElement();
			for ( org.docx4j.wml.Style s : styles.getStyle() ) {
				allStyles.put(s.getStyleId(), s);
				//log.debug("live style: " + s.getStyleId() );
			}
			styleTree = new StyleTree(getStylesInUse(), allStyles,
					styles.getDocDefaults(),
					sdp.getDefaultParagraphStyle());
			styleTreeOver = sdp;
				
		}
		return styleTree;
		
	}
	
		
    
    /**
     * The fonts the document uses, by name: what the font mapper is populated with and
     * the FOP configuration is built from.
     *
     * <p>A walk for names, since 17.2.0: the four slots of every {@code w:rFonts} on the
     * runs, the paragraph marks and the styles in use (with what they are based on), in
     * the body, headers, footers, footnotes, endnotes and comments; {@code w:sym} fonts;
     * the numbering levels' fonts; the document defaults; the default font.  Each theme
     * reference is resolved through the theme part for the document's themeFontLang, as
     * the selector resolves it ({@link RunFontSelector#documentFontsOf}); a CJK font name
     * is collected by its English name ({@link CJKToEnglish}).</p>
     *
     * <p>Until 17.2.0 this ran a {@link RunFontSelector} in its DISCOVERY mode over every
     * run, which decided among the run's fonts by glyph checks it could not yet answer
     * (the mapper is populated from this list, so nothing was mapped), took
     * {@code w:ascii} alone from the numbering levels, and cost a selection per run
     * (165 ms on a 311-page document).  The conversion declares the fonts it actually
     * reaches to FOP itself, late (see FopConfigUtil.declareFallbackFonts), so discovery
     * needs no selection; what it needs is every name the document could ask for, so
     * that the mapper can map it.</p>
     *
     * @return the names, never null
     */
    public Set<String> fontsInUse() {
    	
    	log.debug("fontsInUse..");
    	
    	Set<String> fontsDiscovered = new java.util.HashSet<String>();
    	CTLanguage themeFontLang = null;
    	if (getDocumentSettingsPart()!=null) {
    		try {
    			themeFontLang = getDocumentSettingsPart().getContents().getThemeFontLang();
    		} catch (Docx4JException e) {
    			log.warn("Settings part unreadable: " + e.getMessage());
    		}
    	}
    	FontNames names = new FontNames(fontsDiscovered, getThemePart(), themeFontLang);
    	// the styles the package is read with: its own, or docx4j's defaults held apart where it has no styles
    	// part, as the resolver has them (CR-085)
    	StyleDefinitionsPart sdp = getStylesForReading();

    	// the runs, paragraph marks and w:sym of the body and the other story parts, and
    	// the styles they use
		Set<String> stylesInUse = new java.util.HashSet<String>();
		FontAndStyleFinder finder = new FontAndStyleFinder(names, stylesInUse);
		// CR-021: ALL - fonts and styles used only in a fallback are still used, and still saved
		finder.setMcMode(McMode.ALL);
		if (sdp!=null) {
			finder.defaultCharacterStyle = sdp.getDefaultCharacterStyle();
			finder.defaultParagraphStyle = sdp.getDefaultParagraphStyle();	
			finder.defaultTableStyle = sdp.getDefaultTableStyle();
			finder.styleDefinitionsPart = sdp;
		}
		walkStories(finder);
		finder.finish();

		// the document defaults' fonts: the stated ones, or Word's (the minor theme font) where the package has
		// no w:rPrDefault, so that the face Word sets such a document in is offered to the mapper (CR-085)
		RFonts docDefaultsRFonts = org.docx4j.model.styles.DocumentDefaults.of(sdp).getRPr().getRFonts();
		names.add(docDefaultsRFonts);
		if (sdp!=null && sdp.getJaxbElement()!=null) {
			org.docx4j.wml.Styles styles = sdp.getJaxbElement();

			// the styles by id: the first of an id, as getStyleById finds it
			Map<String, Style> byId = new HashMap<String, Style>();
			for (Style s : styles.getStyle()) {
				if (s.getStyleId()==null) org.docx4j.model.styles.BrokenStyleRemediator.remediate(s);
				if (s.getStyleId()!=null && !byId.containsKey(s.getStyleId())) byId.put(s.getStyleId(), s);
			}
			// the styles in use, each with the styles it is in effect based on (as Word has them once loaded:
			// a chain is followed 23 levels from its root, BasedOnChains); a style read once, however many
			// chains it is in.  Until 17.3.8 each chain was read anew, up to 64 styles, each found by a
			// scan of the styles part: quadratic in a long chain's length
			// (the default character style as the styles declare it: sdp.getDefaultCharacterStyle() would add one
			// to a part which has none, and this only reads)
			org.docx4j.model.styles.BasedOnChains effective = org.docx4j.model.styles.BasedOnChains.of(byId,
					sdp.getDefaultParagraphStyle(), null, sdp.getDefaultTableStyle(),
					styles.getStyle());
			Set<String> read = new HashSet<String>();
			for (String styleId : stylesInUse) {
				Style style = byId.get(styleId);
				while (style!=null && read.add(style.getStyleId())) {
					if (style.getRPr()!=null) names.add(style.getRPr().getRFonts());
					for (org.docx4j.wml.CTTblStylePr tblStylePr : style.getTblStylePr()) {
						if (tblStylePr.getRPr()!=null) names.add(tblStylePr.getRPr().getRFonts());
					}
					String basedOn = effective.effectiveBase(style.getStyleId());
					style = basedOn==null ? null : byId.get(basedOn);
				}
			}
		}
	    
	    // Fonts can also be used in the numbering part.
	    // For now, treat any font mentioned in that part as in use.
	    // Ideally, we'd only register fonts used in numbering levels
	    // that were actually used in the document
    	if (getNumberingDefinitionsPart()!=null) {
    		Numbering numbering = getNumberingDefinitionsPart().getJaxbElement();
            for (Numbering.AbstractNum abstractNumNode : numbering.getAbstractNum() ) {
            	for (Lvl lvl : abstractNumNode.getLvl() ) {
            		if (lvl.getRPr()!=null) {
            			names.add(lvl.getRPr().getRFonts());
            		}
            	}
            }    		
    	}	

    	fontsDiscovered.add(RunFontSelector.defaultFontOf(docDefaultsRFonts, getThemePart(), themeFontLang));
    	
    	if (log.isDebugEnabled()) {
    		for (String fontName : fontsDiscovered) {
    			log.debug(fontName);
    		}
    	}
		    	
		return fontsDiscovered;
    }

    /** The body, then the headers and footers, the endnotes, footnotes and comments. */
    private void walkStories(FontAndStyleFinder finder) {

		org.docx4j.wml.Document wmlDocumentEl = (org.docx4j.wml.Document)this.getJaxbElement();
		// a body that could not be read (CR-065 D1) gives no fonts; an export of it says why (getReadableContents) @since 17.3.6
		if (wmlDocumentEl != null && wmlDocumentEl.getBody() != null) {
			new TraversalUtil(wmlDocumentEl.getBody().getContent(), finder, McMode.ALL);
		}
		
		RelationshipsPart rp = this.getRelationshipsPart();
		if (rp!=null) {
			for ( Relationship r : rp.getRelationships().getRelationship() ) {
				Part part = rp.getPart(r);
				if ( part instanceof FooterPart ) {
					Ftr ftr = ((FooterPart)part).getJaxbElement();
					finder.walkJAXBElements(ftr);
				} else if (part instanceof HeaderPart) {
					Hdr hdr = ((HeaderPart)part).getJaxbElement();
					finder.walkJAXBElements(hdr);
				}
			}
		}
		if (this.getEndNotesPart()!=null) {
			log.debug("Looking at endnotes");
			CTEndnotes endnotes= this.getEndNotesPart().getJaxbElement();
			finder.walkJAXBElements(endnotes);
		}
		if (this.getFootnotesPart()!=null) {
			log.debug("Looking at footnotes");
			CTFootnotes footnotes= this.getFootnotesPart().getJaxbElement();
			finder.walkJAXBElements(footnotes);
		}
		if (this.getCommentsPart()!=null) {
			log.debug("Looking at comments");			
			Comments comments = this.getCommentsPart().getJaxbElement();
			finder.walkJAXBElements(comments);
		}
    }

    /**
     * Collects the document font names a walk finds: each w:rFonts' four slots with the
     * theme references resolved ({@link RunFontSelector#documentFontsOf}), a CJK name by
     * its English name ({@link CJKToEnglish}, as the discovery visitor did until 17.2.0),
     * blanks skipped.
     */
    private static class FontNames {

    	private final Set<String> names;
    	private final ThemePart themePart;
    	private final CTLanguage themeFontLang;

    	FontNames(Set<String> names, ThemePart themePart, CTLanguage themeFontLang) {
    		this.names = names;
    		this.themePart = themePart;
    		this.themeFontLang = themeFontLang;
    	}

    	void add(RFonts rFonts) {
    		if (rFonts==null) return;
    		for (String name : RunFontSelector.documentFontsOf(rFonts, themePart, themeFontLang)) {
    			add(name);
    		}
    	}

    	void add(String fontName) {
    		if (fontName==null) return;
    		fontName = fontName.trim();
    		if (fontName.length()==0) return;
			String englishFromCJK = CJKToEnglish.toEnglish(fontName);
			// where there is an English name, no point adding the original CJK name
			names.add(englishFromCJK==null ? fontName : englishFromCJK);
    	}
    }
    

	/**
	 * Traverse the document, and return a map of all styles which are used
	 * directly in the document.  (IE this does not include styles on which 
	 * others are just BasedOn).
	 * @return
	 */
	public Set<String> getStylesInUse(){

		
		org.docx4j.wml.Document wmlDocumentEl = (org.docx4j.wml.Document)this.getJaxbElement();
		Body body =  wmlDocumentEl.getBody();

		List <Object> bodyChildren = body.getContent();
		
		Set<String> stylesInUse = new HashSet<String>();
		FontAndStyleFinder finder = new FontAndStyleFinder(null, stylesInUse);
		// CR-021: ALL - fonts and styles used only in a fallback are still used, and still saved
		finder.setMcMode(McMode.ALL);
		// the package's styles, or docx4j's defaults held apart where it has no styles part (CR-085)
		StyleDefinitionsPart sdp = getStylesForReading();
		finder.defaultCharacterStyle = sdp.getDefaultCharacterStyle();
		finder.defaultParagraphStyle = sdp.getDefaultParagraphStyle();
		finder.defaultTableStyle = sdp.getDefaultTableStyle();

		finder.styleDefinitionsPart = sdp;
		
		new TraversalUtil(bodyChildren, finder, McMode.ALL);
		
		// Styles in headers, footers?
		RelationshipsPart rp = this.getRelationshipsPart();
		if (rp!=null) {
			for ( Relationship r : rp.getRelationships().getRelationship() ) {
				Part part = rp.getPart(r);
				if ( part instanceof FooterPart ) {
					
					Ftr ftr = ((FooterPart)part).getJaxbElement();
					finder.walkJAXBElements(ftr);
					
				} else if (part instanceof HeaderPart) {
					
					Hdr hdr = ((HeaderPart)part).getJaxbElement();
					finder.walkJAXBElements(hdr);
				}
			}
		}
		
		// Styles in endnotes, footnotes?
		if (this.getEndNotesPart()!=null) {
			log.debug("Looking at endnotes");
			CTEndnotes endnotes= this.getEndNotesPart().getJaxbElement();
			finder.walkJAXBElements(endnotes);
		}
		if (this.getFootnotesPart()!=null) {
			log.debug("Looking at footnotes");
			CTFootnotes footnotes= this.getFootnotesPart().getJaxbElement();
			finder.walkJAXBElements(footnotes);
		}
		
		// Comments
		if (this.getCommentsPart()!=null) {
			log.debug("Looking at comments");			
			Comments comments = this.getCommentsPart().getJaxbElement();
			finder.walkJAXBElements(comments);
		}

		finder.finish();
		
		return stylesInUse;
	}
    
	
    /**
     * Traverse looking for fonts and/or styles
     *
     */
    private static class FontAndStyleFinder extends CallbackImpl {
		
    	FontNames fontsDiscovered; // null: not collecting fonts
    	Set<String> stylesInUse; // by ID; null: not collecting styles
    	
    	FontAndStyleFinder(FontNames fontsDiscovered, 
    			Set<String> stylesInUse) {
    		
    		this.fontsDiscovered = fontsDiscovered;
    		this.stylesInUse = stylesInUse;
    	}
    	
    	StyleDefinitionsPart styleDefinitionsPart;
    	
        Style defaultParagraphStyle;
        Style defaultCharacterStyle;
        Style defaultTableStyle;
    	
    	private boolean defaultParagraphStyleUsed = false;
    	private boolean defaultCharacterStyleUsed = false;
    	private boolean defaultTableStyleUsed = false;
    	
    	private PPr pPr; 
    	private RPr rPr;

    	private final Map<String, Boolean> paragraphStyles = new HashMap<String, Boolean>();

    	/**
    	 * Whether this w:pStyle names a paragraph style.  One naming another kind of style, or none, is read as
    	 * the default paragraph style, by Word and by PropertyResolver, so that style is in use: until 17.3.10
    	 * it wasn't counted, and its font, where nothing else named it, was not mapped (Arial text was drawn in
    	 * Times New Roman on a machine with Arial).
    	 */
    	private boolean isParagraphStyle(String styleId) {
    		if (styleId == null) return false;
    		if (styleDefinitionsPart == null || styleDefinitionsPart.getJaxbElement() == null) return true; // can't tell
    		Boolean known = paragraphStyles.get(styleId);
    		if (known == null) {
    			Style style = styleDefinitionsPart.getStyleById(styleId);
    			known = style != null && (style.getType() == null || "paragraph".equals(style.getType()));
    			paragraphStyles.put(styleId, known);
    		}
    		return known;
    	}

    	
    	public void finish() {
    		if (stylesInUse != null) {
    			if ((defaultParagraphStyleUsed) && (defaultParagraphStyle != null)) {
					stylesInUse.add(defaultParagraphStyle.getStyleId() );
					if (defaultParagraphStyle.getRPr()!=null
							&& defaultParagraphStyle.getRPr().getRStyle()!=null ) {
						
						stylesInUse.add(defaultParagraphStyle.getRPr().getRStyle().getVal() );
					}
    			}
    			if ((defaultCharacterStyleUsed) && (defaultCharacterStyle != null)) {
    				stylesInUse.add(defaultCharacterStyle.getStyleId());
    			}
    			if ((defaultTableStyleUsed) && (defaultTableStyle != null)) {
    				stylesInUse.add(defaultTableStyle.getStyleId());
    			}
    			
    		}
    	}

		@Override
		public List<Object> apply(Object o) {
			
			if (o instanceof org.docx4j.wml.P) {
				pPr = ((P)o).getPPr();
				if (fontsDiscovered != null && pPr != null && pPr.getRPr() != null) {
					fontsDiscovered.add(pPr.getRPr().getRFonts()); // the paragraph mark's
				}
				if (stylesInUse != null) { //do the styles
					boolean customPStyle = false;
					if (pPr != null) {
						if (pPr.getPStyle() != null) {
							// Note this paragraph style
							// log.debug("put style " + pPr.getPStyle().getVal());
							// (one naming no paragraph style: the paragraph is set in the default one)
							customPStyle = isParagraphStyle(pPr.getPStyle().getVal());
							stylesInUse.add(pPr.getPStyle().getVal());
						}
						if ((pPr.getRPr() != null) && (pPr.getRPr().getRStyle() != null)) {
			        		// 	Note this run style
			        		//log.debug("put style " + pPr.getRPr().getRStyle().getVal() );
							stylesInUse.add(pPr.getRPr().getRStyle().getVal());
						}
					}
					defaultParagraphStyleUsed = defaultParagraphStyleUsed || (!customPStyle);
				}
		
			} else if ( o instanceof org.docx4j.wml.R) {
				rPr = ((R)o).getRPr();
				if (fontsDiscovered != null && rPr != null) {
					fontsDiscovered.add(rPr.getRFonts());
				}
				if (stylesInUse != null) {
					if (rPr != null) {
						if (rPr.getRStyle() == null) {
							defaultCharacterStyleUsed = true;
						}
						else {
							stylesInUse.add(rPr.getRStyle().getVal());
						}
					}
				}
				
			} else if (o instanceof org.docx4j.wml.R.Sym ) { 
				
				if ( fontsDiscovered !=null ) {
					org.docx4j.wml.R.Sym sym = (org.docx4j.wml.R.Sym)o;
					fontsDiscovered.add(sym.getFont());
				}
				
			} else if (o instanceof org.docx4j.wml.Tbl ) {
				
				// The table could have a table style;
				// Tables created in Word 2007 default to table style "TableGrid",
				// which is based on "TableNormal".
				org.docx4j.wml.Tbl tbl = (org.docx4j.wml.Tbl)o;
				
				if (stylesInUse != null) { //do the styles
					boolean customTblStyle = false;
					if (tbl.getTblPr() != null) {
						if (tbl.getTblPr().getTblStyle() != null) {
							// Note this tbl style
							// log.debug("put style " + tbl.getTblPr().getTblStyle().getVal());
							customTblStyle = true;
							stylesInUse.add(tbl.getTblPr().getTblStyle().getVal());
						}
					}
					defaultTableStyleUsed = defaultTableStyleUsed || (!customTblStyle);
				}				
				
				// There is no such thing as a tr or a tc style,
				// so we don't need to look for them,
				// but since a tc can contain w:p or nested table,
				// we still need to recurse
				
			} else if (o instanceof SdtElement ) {
				
				SdtPr sdtPr = ((SdtElement)o).getSdtPr();
				if (sdtPr!=null) {
					Object o2 = sdtPr.getByClass(RPr.class);
					if (o2!=null) {
						RPr rPr = (RPr)o2;
						if (fontsDiscovered != null) {
							fontsDiscovered.add(rPr.getRFonts());
						}
						RStyle rStyle = rPr.getRStyle();
						if (rStyle!=null) {
							// Add it
							if (stylesInUse !=null) { 
								stylesInUse.add(rStyle.getVal());
								// and linked p style (if any), useful for OpenDoPE XHTML
								Style pStyle = styleDefinitionsPart.getLinkedStyle(rStyle.getVal());
								if (pStyle!=null) {
									stylesInUse.add(pStyle.getStyleId());
								}
							}
						}
					}
				}
				
				
			}
			return null;
		}
    	
    	@Override
		public boolean shouldTraverse(Object o) {
    		
    		if (o instanceof org.docx4j.wml.Br
    				|| o instanceof org.docx4j.wml.R.Tab
    				|| o instanceof org.docx4j.wml.R.LastRenderedPageBreak) {
    			return false;
    		}
			return true;
		}
    	
	}	
	
	

	/**
	 * Create a paragraph containing the string simpleText, styled 
	 * using the specified style
	 * (up to user to ensure it is a paragraph style)
	 * and add it to the document.
	 * 
	 * @param styleId
	 * @param text
	 * @return
	 */
	public org.docx4j.wml.P addStyledParagraphOfText(String styleId, String text) {
		
		org.docx4j.wml.P p = createStyledParagraphOfText(styleId, text);
		addObject(p);
		
		return p;

	}

	/**
	 * Create a paragraph containing the string simpleText, styled 
	 * using the specified style (up to user to ensure it is a paragraph style)
	 * without adding it to the document.
	 * 
	 * @param styleId
	 * @param text
	 * @return
	 */
	public org.docx4j.wml.P createStyledParagraphOfText(String styleId, String text) {
		
		org.docx4j.wml.P p = createParagraphOfText(text);

		try {
			// an edit, which needs the style in the package: where it has no styles part, docx4j's default one
			// is added, as getPropertyResolver() added it until 17.3.9
			getStyleDefinitionsPart(true);
			String documentsId = getPropertyResolver().activateStyleForId(styleId); // the document may have it under another id
			if (documentsId!=null) {
				// Style is available 
				org.docx4j.wml.ObjectFactory factory = Context.getWmlObjectFactory();			
				org.docx4j.wml.PPr  pPr = factory.createPPr();
				p.setPPr(pPr);
				org.docx4j.wml.PPrBase.PStyle pStyle = factory.createPPrBasePStyle();
				pPr.setPStyle(pStyle);
				pStyle.setVal(documentsId);
			}
		} catch (Docx4JException e) {
			log.error(e.getMessage(), e);
		} 		
		
		return p;

	}
	
	
	/**
	 * Create a paragraph containing the string simpleText,
	 * and add it to the document.  If passed null, the result
	 * is an empty P.
	 * 
	 * @param simpleText
	 * @return
	 */
	public org.docx4j.wml.P addParagraphOfText(String simpleText) {
		
		org.docx4j.wml.P  para = createParagraphOfText(simpleText);
		addObject(para);
		
		return para;
		
	}

	/**
	 * Create a paragraph containing the string simpleText,
	 * without adding it to the document.  If passed null, the result
	 * is an empty P.
	 * 
	 * @param simpleText
	 * @return
	 */
	public org.docx4j.wml.P createParagraphOfText(String simpleText) {
		
		org.docx4j.wml.ObjectFactory factory = Context.getWmlObjectFactory();
		org.docx4j.wml.P  para = factory.createP();

		if (simpleText!=null) {
			
			String[] splits = simpleText.replaceAll("\r", "").split("\n"); 
			boolean afterNewline = false;
			org.docx4j.wml.R  run = factory.createR();
			for (String s : splits ) {

				if (afterNewline) {
					 Br br = factory.createBr();
					 run.getContent().add(br);
				}
				
				org.docx4j.wml.Text  t = factory.createText();
				t.setValue(s);
				
				if (s.startsWith(" ")) {
					t.setSpace("preserve");
				} else if (s.endsWith(" ")) {
					t.setSpace("preserve");
				}
				
				run.getContent().add(t); // ContentAccessor					
				
				afterNewline = true;
			}
			
			para.getContent().add(run); // ContentAccessor
		}
		
		return para;
	}
	
	
	/**
	 * Add the object o to the document.
	 * The same as getContent().add, except that   
	 * this will ensure any style used
     * is activated.
     * 
	 * @param o
	 */
	public void addObject(Object o) {
		
		this.getContent().add( o );
		
		// If this object contains paragraphs, make sure any style used
		// is activated
    	Set<String> stylesInUse = new java.util.HashSet<String>();
//    	Set<String> fontsDiscovered = new java.util.HashSet<String>(); 
		List list = new java.util.ArrayList<Object>();
		list.add(o);
		
//		FontDiscoveryCharacterVisitor visitor = new FontDiscoveryCharacterVisitor(fontsDiscovered);
//		RunFontSelector runFontSelector = new RunFontSelector((WordprocessingMLPackage) this.pack, visitor, OutputType.NA); 

        if (styleDefinitionsPart==null) {        	
        	log.info("Style definitions part was null!");
        	return;
        }
		
		FontAndStyleFinder finder = new FontAndStyleFinder(null, stylesInUse);
		// CR-021: ALL - fonts and styles used only in a fallback are still used, and still saved
		finder.setMcMode(McMode.ALL);
		finder.defaultCharacterStyle = this.getStyleDefinitionsPart().getDefaultCharacterStyle();
		finder.defaultParagraphStyle = this.getStyleDefinitionsPart().getDefaultParagraphStyle();
		finder.styleDefinitionsPart = this.getStyleDefinitionsPart();		
		
		finder.walkJAXBElements(list);
		finder.finish();
		
		for( String styleName : stylesInUse) {
	        log.debug("Inspecting style: " + styleName );
	        
	        try {
				if (getPropertyResolver().activateStyle(styleName)) {
					// Cool
				} else {
					log.info(styleName + " couldn't be activated!");
				}
			} catch (Docx4JException e) {
				log.error(e.getMessage(), e);
			}
	        
	    }
	}
	
	/**
	 * Create a paragraph from the xml string <w:p>...</w:p> ,
	 * and add it to the document.  You'll need to ensure the 
	 * string contains namespace declarations (including for w:)
	 * 
	 * @param simpleText
	 * @return
	 */
	public org.docx4j.wml.P addParagraph(String pXml) throws JAXBException {
		
		org.docx4j.wml.P  para = (org.docx4j.wml.P)org.docx4j.XmlUtils.unmarshalString(pXml);
		this.getContent().add( para );
		return para;
	}
	
	/**
	 * Create a Hyperlink object, which is suitable for adding to a w:p
	 * @param bookmarkName
	 * @param linkText
	 * @return
	 */
	public static Hyperlink hyperlinkToBookmark(String bookmarkName, String linkText) {
		
		try {

			
			String hpl = "<w:hyperlink w:anchor=\"" + bookmarkName + "\" xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" " +
            "w:history=\"1\" >" +
            "<w:r>" +
            "<w:rPr>" +
            "<w:rStyle w:val=\"Hyperlink\" />" +  // TODO: enable this style in the document!
            "</w:rPr>" +
            "<w:t>" + linkText + "</w:t>" +
            "</w:r>" +
            "</w:hyperlink>";

			return (Hyperlink)XmlUtils.unmarshalString(hpl);
			
		} catch (Exception e) {
			// Shouldn't happen
			e.printStackTrace();
			return null;
		}
				
	}

	/**
	 * Attach a template to this document.
	 * This is just an easy way to access the same method in DocumentSettingsPart 
	 * 
	 * @param templatePath
	 * @since 6.1.0
	 */
	public void attachTemplate(String templatePath) {
		
		DocumentSettingsPart dsp = null;
		try {
			dsp = this.getDocumentSettingsPart(true);
		} catch (InvalidFormatException e) {
			// shouldn't happen
			log.error(e.getMessage(), e);
		}
		dsp.attachTemplate(templatePath);
	}
	
	
	GlossaryDocumentPart glossaryDocumentPart;
	/**
	 * @since 3.0.0
	 */
	public GlossaryDocumentPart getGlossaryDocumentPart() {
		return glossaryDocumentPart;
	}

	KeyMapCustomizationsPart keyMapCustomizationsPart;
	/**
	 * @since 8.2.8
	 */	
	public KeyMapCustomizationsPart getKeyMapCustomizationsPart() {
		return keyMapCustomizationsPart;
	}
	
	@Override
	public boolean setPartShortcut(Part part, String relationshipType) {

		if (relationshipType.equals(Namespaces.GLOSSARY_DOCUMENT)) {
			glossaryDocumentPart = (GlossaryDocumentPart)part;
			return true;			
		} else if (relationshipType.equals(Namespaces.KEYMAP)) {
			keyMapCustomizationsPart = (KeyMapCustomizationsPart)part;
			return true;			
		} else {
			return super.setPartShortcut(part, relationshipType);
		}
	}
	
}

	
