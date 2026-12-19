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
package org.docx4j.convert.out.fo;

import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.Unmarshaller;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.convert.out.common.ConversionSectionWrapper;
import org.docx4j.convert.out.common.HiddenText;
import org.docx4j.convert.out.common.XsltCommonFunctions;
import org.docx4j.convert.out.common.preprocess.Containerization;
import org.docx4j.fonts.RunFontSelector;
import org.docx4j.jaxb.Context;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.fields.FormattingSwitchHelper;
import org.docx4j.model.listnumbering.Emulator.NumberingResult;
import org.docx4j.model.properties.Property;
import org.docx4j.model.properties.PropertyFactory;
import org.docx4j.model.properties.paragraph.Bidi;
import org.docx4j.UnitsOfMeasurement;
import org.docx4j.model.properties.paragraph.Indent;
import org.docx4j.model.properties.paragraph.Justification;
import org.docx4j.model.properties.paragraph.PBorderBottom;
import org.docx4j.model.properties.paragraph.PBorderTop;
import org.docx4j.model.properties.paragraph.PShading;
import org.docx4j.model.styles.StyleUtil;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart;
import org.docx4j.wml.CTPageNumber;
import org.docx4j.wml.CTTabStop;
import org.docx4j.wml.CTTwipsMeasure;
import org.docx4j.wml.HpsMeasure;
import org.docx4j.wml.JcEnumeration;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase;
import org.docx4j.wml.PPrBase.NumPr.Ilvl;
import org.docx4j.wml.ParaRPr;
import org.docx4j.wml.RPr;
import org.docx4j.wml.STTabJc;
import org.docx4j.wml.SectPr;
import org.docx4j.wml.Style;
import org.docx4j.wml.Tabs;
import org.docx4j.wml.TcPr;
import org.docx4j.wml.TrPr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Text;
import org.w3c.dom.traversal.NodeIterator;


/** 
 * This class contains static functions that are specific to the FO xsl-transformation and 
 * are called from docx2fo.xslt. 
 *  
 */
public class XsltFOFunctions {
	
	private static Logger log = LoggerFactory.getLogger(XsltFOFunctions.class);

    /** The paragraph style a (synthetic) style id stands for; the id itself if the package
     *  has no resolver.  @since 17.3.1 */
    private static String sourceStyleOf(WordprocessingMLPackage wmlPackage, String styleId) {
		if (styleId == null || wmlPackage == null) return styleId;
		try {
			return wmlPackage.getMainDocumentPart().getPropertyResolver().sourceStyleOf(styleId);
		} catch (Docx4JException e) {
			return styleId;
		}
    }
	

	/**
	 * Which list a numbered paragraph is of, for automatic spacing (WordLayoutFixups.HINT_LIST_ID): the list its
	 * numbering continues.  Two {@code w:num} over one {@code w:abstractNum} count on as one sequence
	 * (org.docx4j.model.listnumbering: the shared counter), and Word sets them as one list, with no automatic
	 * space between them; a {@code w:num} over another {@code w:abstractNum} is another list.  Measured (round
	 * tier2l2, Word 365 for Windows; Word for Mac the same but for ln02): numId 1 then 2 on one abstractNum, items
	 * 14.64 apart throughout, numbered 1 to 4 (ln01; ln05 with automatic space after only); two abstractNums,
	 * 28.80 between the two (ln03).  Where the second w:num restarts the count ({@code w:lvlOverride/
	 * w:startOverride}, ln02) Word for Windows still sets one list, 14.64 throughout, its labels 1, 2, 1, 2 - and
	 * Word for Mac two, 28.80 between them (WD-014).  docx4j follows the Word it is asked for
	 * (CommentMarkup.target: Word for Windows unless the conversion's target is "mac"): the key is the abstractNum's
	 * id, and under the Mac target the w:num's with it where that num carries a w:startOverride at any level.
	 *
	 * @param mac whether the conversion follows Word for Mac
	 *
	 * @return the key; the numId itself where the numbering part does not say; null for no numId
	 * @since 17.3.9
	 */
	static String listKey(WordprocessingMLPackage wmlPackage, String numId, boolean mac) {
		if (numId == null) return null;
		try {
			org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart ndp
					= wmlPackage.getMainDocumentPart().getNumberingDefinitionsPart();
			org.docx4j.model.listnumbering.ListNumberingDefinition instance
					= ndp == null ? null : ndp.getInstanceListDefinitions().get(numId);
			if (instance == null || instance.getAbstractListDefinition() == null) return "num" + numId;
			String key = "abstract" + instance.getAbstractListDefinition().getID();
			org.docx4j.wml.Numbering.Num num = instance.getNumNode();
			if (mac && num != null) {
				for (org.docx4j.wml.Numbering.Num.LvlOverride override : num.getLvlOverride()) {
					if (override.getStartOverride() != null) return key + "/num" + numId;
				}
			}
			return key;
		} catch (RuntimeException e) {
			return "num" + numId;
		}
	}

	/**
	 * The hints w:contextualSpacing needs of a paragraph's style beyond its id (WordLayoutFixups.HINT_PSTYLE):
	 * whether it is the document's default paragraph style stated by name (HINT_PSTYLE_DEFAULT, so that it is of
	 * one style with a paragraph stating none), and whether it is Normal, the style of a table row's end mark
	 * (HINT_PSTYLE_NORMAL: "1" where it is; "0" where the paragraph is of the default style and that is not
	 * Normal; unwritten for a paragraph of another stated style, or where there are no styles to say).
	 *
	 * <p>Normal is the built-in style of that name ({@code w:name}, not a custom style), whatever its id (a German
	 * document's is "Standard"): by its name only, as Word knows it.  Measured (round tier2rm2): a default style
	 * with id Standard named Normal, contextual, loses its space at the mark (nm01); one with id Normal named Plain
	 * keeps it (nm02), also beside a style named Normal with another id (nm03).  Where no style is named Normal no
	 * paragraph is of the mark's style.</p>
	 *
	 * @param styleId the paragraph's stated style, "" or null where it states none
	 * @since 17.3.9
	 */
	private static void hintContextualStyle(WordprocessingMLPackage wmlPackage, String styleId, Element foBlockElement) {
		if (wmlPackage == null) return;
		try {
			org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart sdp
				= wmlPackage.getMainDocumentPart().getStyleDefinitionsPart(false);
			if (sdp == null) return;
			org.docx4j.wml.Style def = sdp.getDefaultParagraphStyle();
			String defaultId = def == null ? null : def.getStyleId();
			String normalId = null;
			org.docx4j.wml.Style stated = null;
			for (org.docx4j.wml.Style st : sdp.getJaxbElement().getStyle()) {
				if (st == null || !"paragraph".equals(st.getType()) || st.getStyleId() == null) continue;
				if (normalId == null && !st.isCustomStyle() && st.getName() != null && "Normal".equals(st.getName().getVal())) {
					normalId = st.getStyleId();
				}
				if (st.getStyleId().equals(styleId)) stated = st;
			}
			// a paragraph stating no style, or one the document doesn't have, is of the default style
			boolean ofDefault = stated == null || stated.getStyleId().equals(defaultId);
			if (ofDefault && styleId != null && !styleId.isEmpty()) {
				foBlockElement.setAttribute(WordLayoutFixups.HINT_PSTYLE_DEFAULT, "1");
			}
			String resolved = ofDefault ? defaultId : stated.getStyleId();
			if (resolved != null && resolved.equals(normalId)) {
				foBlockElement.setAttribute(WordLayoutFixups.HINT_PSTYLE_NORMAL, "1");
			} else if (ofDefault && defaultId != null) {
				foBlockElement.setAttribute(WordLayoutFixups.HINT_PSTYLE_NORMAL, "0");
			}
		} catch (RuntimeException e) {
			log.debug("no style hints for contextual spacing: " + e.getMessage());
		}
	}

	public static DocumentFragment getLayoutMasterSetFragment(AbstractWmlConversionContext context) {
		return LayoutMasterSetBuilder.getLayoutMasterSetFragment(context);
	}
	
    public static DocumentFragment createBlockForSdt(FOConversionContext context,
			NodeIterator pPrNodeIt,
			String pStyleVal, NodeIterator childResults, String tag) {

		DocumentFragment docfrag = createBlock(context,
        		 pPrNodeIt,
        		 pStyleVal,  childResults,
        		 true, false);

		keepBetweenBorderOnBordersOnly(docfrag, tag);
		applySdtContainerMargins(docfrag, tag);
		dropContainerInheritedText(docfrag);
		resetContainerIndents(docfrag, tag);
		dropContainerKeeps(docfrag);
		borderAgainstHangingIndent(docfrag);
		wrapInBidiBlockContainer(docfrag);

		return docfrag;
    }

    /** The w:between hint (WordLayoutFixups.hintBetweenBorder) is a borders wrapper's: off any other container's
     *  root, so that only the paragraphs of one border group take it.  @since 17.3.8 */
    private static void keepBetweenBorderOnBordersOnly(DocumentFragment docfrag, String tag) {
		if (docfrag == null || org.docx4j.convert.out.common.preprocess.Containerization.TAG_BORDERS.equals(tag)) return;
		for (Node n = docfrag.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			Element root = (Element) n;
			org.w3c.dom.NamedNodeMap attrs = root.getAttributes();
			for (int i = attrs.getLength() - 1; i >= 0; i--) {
				String name = attrs.item(i).getNodeName();
				if (name.startsWith(WordLayoutFixups.HINT_BETWEEN)) root.removeAttribute(name);
			}
		}
    }

    /**
     * JAXB-typed form of createBlockForSdt, for the visitor pathway
     * (FOExporterVisitorGenerator).
     *
     * @param pPrDirect the pPr of the first paragraph inside the container
     * @param childResults the already converted contents of the sdt
     * @since 17.0.4
     */
    public static DocumentFragment createBlockForSdt(FOConversionContext context,
			PPr pPrDirect, String pStyleVal, Node childResults, String tag) {

		DocumentFragment docfrag = createBlock(context, pPrDirect, pStyleVal, childResults, true);

		keepBetweenBorderOnBordersOnly(docfrag, tag);
		applySdtContainerMargins(docfrag, tag);
		dropContainerInheritedText(docfrag);
		resetContainerIndents(docfrag, tag);
		dropContainerKeeps(docfrag);
		borderAgainstHangingIndent(docfrag);
		wrapInBidiBlockContainer(docfrag);

		return docfrag;
    }

	/**
	 * Set margins, but only for a shading container, not a borders container
	 * (so there isn't a white strip between shaded paragraphs).
	 *
	 * <p>{@code margin} is a shorthand for the space properties, and FOP 2.11 lets it win
	 * over a {@code space-before}/{@code space-after} set on the same element - so
	 * writing it here silently cancelled the paragraph's own spacing.  Proved by
	 * running two blocks through FOP: one with {@code margin-top="0in"
	 * space-before="30pt" space-before.conditionality="retain"} rendered at y=80.6,
	 * level with its sibling; the identical block without {@code margin-top} rendered
	 * at 122.6, exactly 30pt down.  Measured on two corpus documents of one template,
	 * whose row-1 cells Word puts on baseline 145.3 and we put at 142.0; the -3.3pt
	 * grew to -14.0pt by y=695 and moved the closing paragraph onto the wrong page.
	 * So the shorthand is written only where there is no space of that side to lose.
	 * @since 17.1.0</p>
	 */
	private static void applySdtContainerMargins(DocumentFragment docfrag, String tag) {

		if (tag.equals(Containerization.TAG_SHADING) && docfrag!=null) {
			// docfrag.getNodeName() is  #document-fragment
		    Node foBlock = docfrag.getFirstChild();
		    if (foBlock instanceof Element) {
		    	Element block = (Element)foBlock;
		    	if (isZeroOrAbsent(block.getAttribute("space-before"))) {
		    		block.setAttribute("margin-top", "0in");
		    	}
		    	if (isZeroOrAbsent(block.getAttribute("space-after"))) {
		    		block.setAttribute("margin-bottom", "0in");
		    	}
		    }
		}
	}

	/**
	 * {@code start-indent}, {@code end-indent} and {@code text-indent} are inherited
	 * XSL-FO properties, and a shading container is built from the pPr of the
	 * <em>first</em> paragraph in it - so every later paragraph of the group which does
	 * not set its own is displaced by the first one's indents.  Measured: a shaded group
	 * opening with a {@code ListParagraph} (w:ind left=1440 hanging=360) put its
	 * following body paragraphs at x=126.0..236.0 where Word draws them at
	 * 72.0..182.3 - the same width, 54pt right (72 inherited less the 18pt
	 * text-indent), on eight such blocks in one document.  The paragraphs inside keep
	 * their own indents, so the wrapper is reset.
	 *
	 * @since 17.1.0
	 */
	private static void resetContainerIndents(DocumentFragment docfrag, String tag) {
		if (!Containerization.TAG_SHADING.equals(tag) || docfrag == null) return;
		Node foBlock = docfrag.getFirstChild();
		if (!(foBlock instanceof Element)) return;
		Element block = (Element) foBlock;
		block.setAttribute("start-indent", "0pt");
		block.setAttribute("end-indent", "0pt");
		block.setAttribute("text-indent", "0pt");
	}

	/**
	 * A shading or border container is built from the pPr of its <em>first</em> paragraph,
	 * so it took that paragraph's {@code w:keepNext} and {@code w:keepLines} for the whole
	 * group: keep-together on the container holds every paragraph of it on one page, and
	 * keep-with-next binds the last of them to what follows.  Word keeps each paragraph by
	 * its own properties, the group being only how it is drawn.  Measured on the
	 * shaded-group-keeps probes (CR-001 batch 53, corpus document 1152): ten shaded
	 * paragraphs of about three lines after 236pt of a page, keepNext and keepLines on the
	 * first - Word breaks the group after its third paragraph; docx4j moved all ten to
	 * page 2.  With the keeps on the fifth paragraph, or on none, the two already agreed.
	 * The paragraphs inside keep their own keeps, and FOP carries the last one's
	 * keep-with-next out of the container.
	 *
	 * @since 17.3.1
	 */
	private static void dropContainerKeeps(DocumentFragment docfrag) {
		if (docfrag == null) return;
		Node foBlock = docfrag.getFirstChild();
		if (!(foBlock instanceof Element)) return;
		Element block = (Element) foBlock;
		java.util.List<String> keeps = new java.util.ArrayList<String>();
		org.w3c.dom.NamedNodeMap attrs = block.getAttributes();
		for (int i = 0; i < attrs.getLength(); i++) {
			String name = attrs.item(i).getNodeName();
			if (name.startsWith("keep-together") || name.startsWith("keep-with-next")) keeps.add(name);
		}
		for (String name : keeps) block.removeAttribute(name);
	}

	/**
	 * Inherited properties of a container's first paragraph which the container itself has no use for (it holds blocks,
	 * not text) and which its other paragraphs would take: the text's colour, weight, style, variant, decoration,
	 * transform and letter spacing, and the alignment.  A paragraph block sets these only where
	 * they aren't the defaults (in the corpora's FOs, 98.5% of paragraph blocks have no font-weight and 91% no color), so
	 * under a container built from a bold, coloured heading every paragraph after it was bold and coloured: an
	 * ONLYOFFICE contract's clauses, signature blocks and schedule in a Heading's bold dark blue.  The container now
	 * leaves them to the paragraphs, which take them as they would outside it.  Its size, font family and line height
	 * stay: every paragraph block sets its own.  So does its text-indent: {@link #borderAgainstHangingIndent} places a
	 * left border by the first paragraph's hanging indent as the container states it (probe border-hanging), and a
	 * shading container's is zeroed ({@link #resetContainerIndents}).
	 *
	 * @since 17.3.7
	 */
	private static void dropContainerInheritedText(DocumentFragment docfrag) {
		if (docfrag == null) return;
		Node foBlock = docfrag.getFirstChild();
		if (!(foBlock instanceof Element)) return;
		Element block = (Element) foBlock;
		for (String name : new String[] { "color", "font-weight", "font-style", "font-variant", "text-decoration",
				"text-transform", "letter-spacing", "text-align", "text-align-last" }) {
			block.removeAttribute(name);
		}
	}

	/** Whether an FO length attribute is absent, empty or a zero of any unit. */
	private static boolean isZeroOrAbsent(String length) {
		if (length == null || length.length() == 0) return true;
		String v = length.trim();
		int i = 0;
		while (i < v.length() && (Character.isDigit(v.charAt(i)) || v.charAt(i) == '.'
				|| v.charAt(i) == '-' || v.charAt(i) == '+')) {
			i++;
		}
		if (i == 0) return false;
		try {
			return Double.parseDouble(v.substring(0, i)) == 0d;
		} catch (NumberFormatException e) {
			return false;
		}
	}

    public static DocumentFragment createInlineForSdt(
			FOConversionContext context,
			NodeIterator rPrNodeIt,
			NodeIterator childResults, String tag) {

		DocumentFragment docfrag = createBlockForRPr(
        		context,
        		null,
        		rPrNodeIt,
        		childResults);

		return docfrag;
    }

    /**
     * JAXB-typed form of createInlineForSdt, for the visitor pathway: an fo:inline
     * carrying the effective run properties of the sdtPr's rPr (a run borders/shading
     * container created by the Containerization preprocess).
     *
     * @since 17.0.4
     */
    public static DocumentFragment createInlineForSdt(
			FOConversionContext context,
			RPr rPrDirect, Node childResults) {

        try {
			RPr rPr = context.getPropertyResolver().getEffectiveRPr(rPrDirect, null, context.getCellContext());

			Document document = XmlUtils.getNewDocumentBuilder().newDocument();
			Element foInlineElement = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:inline");
			document.appendChild(foInlineElement);

			createFoAttributes(context.getWmlPackage(), rPr, foInlineElement);

			if (childResults!=null) {
				XmlUtils.treeCopy(childResults, foInlineElement);
			}

			DocumentFragment docfrag = document.createDocumentFragment();
			docfrag.appendChild(document.getDocumentElement());
			return docfrag;

		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return null;
		}
    }

    /**
     * A w:pict holding a picture (v:shape/v:imagedata), for the XSLT pathway.  Word
     * writes an absolutely positioned VML picture exactly as it writes a text box - a
     * v:shape @style with position:absolute, mso-position-*, margin-left/top, width and
     * height - and places it accordingly; docx4j rendered every such picture inline at
     * the end of its paragraph, which took a line the picture does not take.  Measured:
     * a first-page header with a 66pt picture at position:absolute and ten right-aligned
     * address lines had Word's first header line at y=34.3 and ours at y=94.3, with the
     * alignment lost as well.
     *
     * @since 17.1.0
     */
    public static DocumentFragment createVmlPicture(FOConversionContext context,
			NodeIterator wpict, String style, String wrapType) {

		DocumentFragment frag = org.docx4j.model.images.WordXmlPictureE10.createXslFoImgE10(context, wpict);
		return anchorVmlPicture(context, frag, style, wrapType);
    }

    /**
     * As {@link #createVmlPicture(FOConversionContext, NodeIterator, String, String)}, with the picture's frame drawn
     * where its shape is stroked (CR-086 phase 3, {@link #anchorVmlPicture(AbstractWmlConversionContext,
     * DocumentFragment, String, String, org.docx4j.wml.CTPictureBase)}).
     *
     * @param again the same w:pict or w:object, read for its shape
     * @since 17.3.7
     */
    public static DocumentFragment createVmlPicture(FOConversionContext context,
			NodeIterator wpict, NodeIterator again, String style, String wrapType) {

		DocumentFragment frag = org.docx4j.model.images.WordXmlPictureE10.createXslFoImgE10(context, wpict);
		return anchorVmlPicture(context, frag, style, wrapType, pictureBase(again));
    }

    /** The w:pict or w:object the iterator is over, as JAXB; null where it can't be read */
    private static org.docx4j.wml.CTPictureBase pictureBase(NodeIterator it) {
		org.w3c.dom.Node n = it == null ? null : it.nextNode();
		if (n == null) return null;
		try {
			Object jaxb = XmlUtils.unwrap(XmlUtils.unmarshal(n, Context.jc,
					"object".equals(n.getLocalName()) ? org.docx4j.wml.CTObject.class : org.docx4j.wml.Pict.class));
			return jaxb instanceof org.docx4j.wml.CTPictureBase ? (org.docx4j.wml.CTPictureBase) jaxb : null;
		} catch (Exception e) {
			log.warn("A w:pict or w:object couldn't be read (its VML picture's frame, its group): " + e.getMessage());
			return null;
		}
    }

    /**
     * A w:pict or w:object holding VML WordArt, drawn (CR-083 phase 4): for the visitor's picture route and the XSLT's
     * w:pict template alike.
     *
     * @param pict the w:pict or w:object as JAXB, or (XSLT) a NodeIterator over it
     * @return the fragment, empty where Word draws nothing; null where it isn't VML WordArt
     * @since 17.3.7
     */
    public static DocumentFragment createVmlWordArt(FOConversionContext context, NodeIterator pict) {
		return createVmlWordArt((AbstractWmlConversionContext) context, (Object) pict);
    }

    /** As above, for the visitor (a w:pict or w:object as JAXB) */
    public static DocumentFragment createVmlWordArt(AbstractWmlConversionContext context, Object pict) {
		org.docx4j.wml.CTPictureBase p = null;
		if (pict instanceof org.docx4j.wml.CTPictureBase) {
			p = (org.docx4j.wml.CTPictureBase) pict;
		} else if (pict instanceof org.w3c.dom.traversal.NodeIterator) {
			org.w3c.dom.Node n = ((org.w3c.dom.traversal.NodeIterator) pict).nextNode();
			if (n == null) return null;
			try {
				Object jaxb = XmlUtils.unmarshal(n, Context.jc,
						"object".equals(n.getLocalName()) ? org.docx4j.wml.CTObject.class : org.docx4j.wml.Pict.class);
				jaxb = XmlUtils.unwrap(jaxb);
				if (jaxb instanceof org.docx4j.wml.CTPictureBase) p = (org.docx4j.wml.CTPictureBase) jaxb;
			} catch (Exception e) {
				log.warn("VML WordArt couldn't be read: " + e.getMessage());
				return null;
			}
		}
		DocumentFragment frag = FOShapes.vmlWordArt(context, p);
		if (frag == null && pict instanceof org.w3c.dom.traversal.NodeIterator) {
			// the XSLT's test found a text path: what isn't drawn as WordArt is nothing, as no picture route follows
			return XmlUtils.neww3cDomDocument().createDocumentFragment();
		}
		return frag;
    }

    /**
     * A w:pict or w:object holding a VML group, drawn as one with its text boxes' text (CR-086 phase 4,
     * {@link FOShapes#vmlGroup}), for the XSLT's w:pict and w:object templates. childResults holds one element for each
     * text box in the group (its {@code v:textbox}es with a {@code w:txbxContent}, nested groups' too, in document
     * order: the XSLT's {@code box}), with that text box's converted content.
     *
     * @return the fragment, empty where nothing is drawn
     * @since 17.3.7
     */
    public static DocumentFragment createVmlGroup(FOConversionContext context, NodeIterator pict, NodeIterator childResultsIt) {
		org.docx4j.wml.CTPictureBase p = pictureBase(pict);
		FOShapes.VmlGroupFo g = p == null ? null : FOShapes.vmlGroup(context, FOShapes.group(p));
		if (g == null) return XmlUtils.neww3cDomDocument().createDocumentFragment();
		Node results = (childResultsIt==null) ? null : childResultsIt.nextNode();
		List<Node> boxes = new ArrayList<Node>();
		if (results!=null) {
			for (Node n = results.getFirstChild(); n!=null; n = n.getNextSibling()) {
				if (n.getNodeType()==Node.ELEMENT_NODE && "box".equals(n.getLocalName())) boxes.add(n);
			}
		}
		if (boxes.size() != g.texts.size()) {
			log.warn("A VML group's " + g.texts.size() + " text boxes, but " + boxes.size() + " converted: each where it falls");
		}
		for (int i = 0; i < g.texts.size() && i < boxes.size(); i++) {
			if (g.texts.get(i)!=null) {
				for (Node n = boxes.get(i).getFirstChild(); n!=null; n = n.getNextSibling()) XmlUtils.treeCopy(n, g.texts.get(i));
			}
		}
		return g.frag;
    }

    /**
     * A w:pict or w:object holding a VML shape, drawn (CR-086 phase 2): a preset element ({@code v:rect},
     * {@code v:oval}, {@code v:line}, ...) or a {@code v:shape}, with no picture and no text box, for the XSLT's
     * w:pict and w:object templates and the visitor's w:object route; WordArt and a group holding WordArt as
     * {@link #createVmlWordArt(AbstractWmlConversionContext, Object)} draws them.
     *
     * @param pict the w:pict or w:object as JAXB, or (XSLT) a NodeIterator over it
     * @return the fragment, empty where nothing is drawn
     * @since 17.3.7
     */
    public static DocumentFragment createVmlShape(FOConversionContext context, NodeIterator pict) {
		return createVmlShape((AbstractWmlConversionContext) context, (Object) pict);
    }

    /** As above, for the visitor (a w:pict or w:object as JAXB) */
    public static DocumentFragment createVmlShape(AbstractWmlConversionContext context, Object pict) {
		DocumentFragment frag = createVmlWordArt(context, pict);
		return frag != null ? frag : XmlUtils.neww3cDomDocument().createDocumentFragment();
    }

    /**
     * The fo:external-graphic of an absolutely positioned VML picture, in the
     * fo:block-container WordLayoutFixups places (the same treatment a VML text box
     * gets, see {@link FOTextBoxes}).  A picture the shape lays out in the line, or a
     * fragment which is not a picture, is returned unchanged.
     *
     * @param style the v:shape's @style; @param wrapType the w10:wrap type, or ""
     * @since 17.1.0
     */
    public static DocumentFragment anchorVmlPicture(AbstractWmlConversionContext context,
			DocumentFragment frag, String style, String wrapType) {
		return anchorVmlPicture(context, frag, style, wrapType, null);
    }

    /**
     * As {@link #anchorVmlPicture(AbstractWmlConversionContext, DocumentFragment, String, String)}, the picture's frame
     * drawn where its shape is stroked (CR-086 phase 3, {@link FOShapes#vmlPictureFrame}): over a positioned picture, in
     * its container, as Word draws it. Round a picture in its line Word draws none (cr086-phase3a's vs41), but its
     * borders in Word 2003's form ({@link FOShapes#inlineBorders}).
     *
     * @param pict the w:pict or w:object holding the picture, or null for no frame
     * @since 17.3.7
     */
    public static DocumentFragment anchorVmlPicture(AbstractWmlConversionContext context,
			DocumentFragment frag, String style, String wrapType, org.docx4j.wml.CTPictureBase pict) {

		if (frag==null) return frag;
		Element graphic = null;
		for (Node n = frag.getFirstChild(); n!=null; n = n.getNextSibling()) {
			// instream-foreign-object too: a WMF/EMF picture is drawn as SVG inside
			// one of those since 17.1.0 (CR-011)
			if (n instanceof Element && ("external-graphic".equals(n.getLocalName())
					|| "instream-foreign-object".equals(n.getLocalName()))) {
				graphic = (Element)n;
				break;
			}
		}
		java.util.Map<String, String> props = FOTextBoxes.parseStyle(style);
		// a picture in its line: Word draws no frame round it, stroked or not, and the line is the unframed one's
		// (cr086-phase3a's vs41: 3 pt solid, dashed and dotted, 8 pt, and the default 0.75 pt); it draws its borders in
		// Word 2003's form, w10:border* (cr086-phase3b's vs44)
		if (!FOTextBoxes.isPositioned(props)) {
			FOShapes.inlineBorders(context, pict, graphic);
			return frag;
		}
		if (!FOTextBoxes.isEnabled()) return frag;
		org.docx4j.chart.render.api.ShapeRenderer.Drawn frame = graphic == null ? null : FOShapes.vmlPictureFrame(context, pict);
		try {
	    	if (graphic==null) return frag;

	    	Document doc = frag.getOwnerDocument();
	    	org.docx4j.model.structure.PageDimensions pd
	    			= context.getSections().getCurrentSection().getPageDimensions();
	    	Element container = FOTextBoxes.createVmlPictureContainer(doc, props,
	    			(wrapType==null || wrapType.length()==0) ? "none" : wrapType, pd);
	    	// in a table cell Word measures the position from the cell; the shape's
	    	// o:allowincell is not to hand here, so below mode 15 the page's reading stays
	    	// (@since 17.3.3)
	    	FOTextBoxes.stampCellPlacement(container, props, org.docx4j.openpackaging.parts.WordprocessingML
	    			.DocumentSettingsPart.getCompatibilityMode(context.getWmlPackage()) >= 15);

	    	// the picture at the shape's own extent (E10 rounds the style to whole points)
	    	double w = FOTextBoxes.pts(props.get("width"), 0);
	    	double h = FOTextBoxes.pts(props.get("height"), 0);
	    	if (w > 0) graphic.setAttribute("content-width", FOTextBoxes.pt(w));
	    	if (h > 0) graphic.setAttribute("content-height", FOTextBoxes.pt(h));

	    	Element holder = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:block");
	    	holder.setAttribute("font-size", "0.1pt");
	    	holder.setAttribute("line-height", "0pt");
	    	frag.removeChild(graphic);
	    	holder.appendChild(graphic);
	    	container.appendChild(holder);
	    	// the frame over the picture, the container's content rectangle being the picture's box (CR-086 phase 3)
	    	if (frame != null) FOShapes.appendFrame(doc, container, frame);
	    	frag.appendChild(container);
	    	return frag;
		} catch (Exception e) {
			log.warn("Absolutely positioned VML picture left in the flow: " + e.getMessage(), e);
			return frag;
		}
    }

    /**
     * The text box of a DrawingML shape (wps:wsp/wps:txbx/w:txbxContent) in this
     * wp:anchor or wp:inline, or null where there is none.  Word puts the text of a
     * shape there; until 17.0.5 it never reached the FO at all (only a:graphic
     * containing pic:pic was handled), so shape text was simply lost.
     *
     * @since 17.0.5
     */
    public static org.docx4j.wml.CTTxbxContent shapeTextBox(Object anchorOrInline) {

		org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape wsp
				= shape(anchorOrInline);
		// Word draws no text in a line or a connector, whatever its text box holds (CR-080 phase 0)
		if (!FOShapes.hasText(wsp)) return null;
		return wsp.getTxbx().getTxbxContent();
    }

    /** Whether this wp:anchor or wp:inline holds a DrawingML shape (wps:wsp).  @since 17.3.7 (CR-080) */
    public static boolean isShape(Object anchorOrInline) {
		return shape(anchorOrInline)!=null;
    }

    /**
     * Whether this is a DrawingML shape with no text to show, anchored or inline: it is drawn as a picture of its
     * extent and placed and wrapped as a picture is (CR-080 phase 4, {@link #createShapePicture}).  @since 17.3.7
     */
    public static boolean isDrawnShape(Object anchorOrInline) {
		return shape(anchorOrInline)!=null && !FOShapes.hasText(shape(anchorOrInline));
    }

    /** The DrawingML shape (wps:wsp) in this wp:anchor or wp:inline, or null. */
    private static org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape
			shape(Object anchorOrInline) {

		org.docx4j.dml.Graphic graphic = null;
		if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Anchor) {
			graphic = ((org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline).getGraphic();
		} else if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Inline) {
			graphic = ((org.docx4j.dml.wordprocessingDrawing.Inline)anchorOrInline).getGraphic();
		}
		if (graphic==null || graphic.getGraphicData()==null) return null;
		return graphic.getGraphicData().getWordprocessingShape();
    }

    /**
     * The fo:block-container a DrawingML shape's text box is rendered in, carrying
     * the anchor's geometry as hints for WordLayoutFixups (the same treatment an
     * anchored picture gets).  The caller adds the converted w:txbxContent.  A shape
     * with no text to show is instead a picture of its extent, an
     * fo:instream-foreign-object ({@link #createShapePicture}, CR-080 phase 4).
     *
     * @since 17.0.5
     */
    public static Element createShapeTextBox(FOConversionContext context,
			Object anchorOrInline, Document document) {

		anchorOrInline = sizedAsDrawn(context, anchorOrInline);
		org.docx4j.dml.CTPositiveSize2D extent = null;
		if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Anchor) {
			extent = ((org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline).getExtent();
		} else if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Inline) {
			extent = ((org.docx4j.dml.wordprocessingDrawing.Inline)anchorOrInline).getExtent();
		}
		double w = (extent==null) ? 0 : extent.getCx() / 12700d;
		double h = (extent==null) ? 0 : extent.getCy() / 12700d;

		// the shape drawn, under its text (CR-080 phase 2); a shape with no text to show is a picture (phase 4)
		org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape wsp
				= shape(anchorOrInline);
		if (wsp==null) return null;
		// a text box drawn as WordArt: its box Word's, its text in the drawing (CR-083)
		if (extent!=null && FOShapes.hasText(wsp)) {
			org.docx4j.chart.render.api.WordArtRenderer.Drawn art = FOShapes.wordArt(context, wsp, extent.getCx(), extent.getCy());
			if (art!=null) return createWordArtBox(context, anchorOrInline, document, art);
		}
		org.docx4j.chart.render.api.ShapeRenderer.Drawn drawn = (extent==null) ? null
				: FOShapes.draw(context, wsp, extent.getCx(), extent.getCy());
		boolean text = FOShapes.hasText(wsp);
		if (!text) return createShapePicture(context, anchorOrInline, document, drawn);

		// a wp:inline shape is in the flow; a wp:anchor is positioned, and
		// stampAnchorHints works out where from its wrap and position elements
		// the text is set in by half the line as well as by the insets (17.3.1), in the geometry's text rectangle
		// (CR-080 phase 2)
		double[] insets = FOShapes.textInsets(shapeInsets(anchorOrInline), drawn, wsp, w, h);
		double[] textInsets = FOTextBoxes.withStroke(insets, shapeLinePt(anchorOrInline));
		Element container = FOTextBoxes.createContainer(document, "inline", w, h, 0, "p:0", 0, 0, textInsets);
		// a box too low for a line: drawn, its text not, as Word draws it (CR-089 phase 9, AP)
		if (extent!=null && FOTextBoxes.holdsNoLine(h, textInsets) && !growsWithText(wsp) && linesAcross(wsp)) {
			container.setAttribute(HINT_NO_TEXT, "");
		}
		if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Anchor
				&& FOTextBoxes.isEnabled()) {
			org.docx4j.model.images.WordXmlPictureE20.stampAnchorHints(container,
					(org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline, context);
			// topAndBottom stays: the fixups clear the lines that meet the box (CR-086 phase 4a)
			stampTextBeside(container, (org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline);
			/* Text its box is too low for: a:spAutoFit grows the shape to hold it, a:noAutofit clips it at the shape's
			 * bounds (issue 705's item 2, Word round dx17-i705-w1; WordLayoutFixups.growTextBoxes and clipTextBoxes).
			 * Until 17.3.8 docx4j painted it below the box in both.  An anchored shape with its lines across it and not
			 * turned, as measured; a shape with neither element (the schema's default is no autofit), a:normAutofit,
			 * an inline shape and a group's are not measured, and stay as they were.  */
			if (extent!=null && linesAcross(wsp) && !turned(wsp) && container.hasAttribute("height")
					&& !container.hasAttribute(HINT_NO_TEXT)) {
				if (growsWithText(wsp)) {
					container.setAttribute(WordLayoutFixups.HINT_TEXTBOX_FIT, "grow");
				} else if (wsp.getBodyPr()!=null && wsp.getBodyPr().getNoAutofit()!=null) {
					container.setAttribute(WordLayoutFixups.HINT_TEXTBOX_FIT, "clip " + FOTextBoxes.fmt(w) + " " + FOTextBoxes.fmt(h));
				}
			}
		}
		// the text where the shape anchors it in its text rectangle: top, middle or foot (CR-080 phase 2)
		FOShapes.anchorText(container, wsp);
		if (drawn!=null && !drawn.isEmpty()) FOShapes.addDrawing(document, container, drawn);
		return container;
    }

    /**
     * An anchored shape at the size Word draws it where its relative size ({@code wp14:sizeRelH}, {@code sizeRelV})
     * gives one (WordXmlPictureE20.relativeSize): a copy with that extent, which the shape is drawn, filled and placed
     * at; else the shape itself.  One that resizes to fit its text ({@code a:spAutoFit}) keeps its stored height, which
     * WordLayoutFixups.growTextBoxes makes its text's: Word draws it as tall as its text whatever its relative height
     * (round sizes1, fz257).  Until 17.3.9 the stored extent stood, so that corpus ndb badc3ff7cc's text box, 40% of a
     * landscape page's margin box, was drawn 186 wide where Word draws 259.  @since 17.3.9
     */
    static Object sizedAsDrawn(AbstractWmlConversionContext context, Object anchorOrInline) {
		if (!(anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Anchor)) return anchorOrInline;
		org.docx4j.dml.wordprocessingDrawing.Anchor anchor = (org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline;
		org.docx4j.dml.CTPositiveSize2D extent = anchor.getExtent();
		if (extent==null || anchor.getSizeRelH()==null && anchor.getSizeRelV()==null || context==null) return anchorOrInline;
		double[] size;
		try {
			size = org.docx4j.model.images.WordXmlPictureE20.relativeSize(anchor,
					context.getSections().getCurrentSection().getPageDimensions());
		} catch (RuntimeException e) {
			log.debug("A shape's relative size could not be read; its stored extent stands: " + e);
			return anchorOrInline;
		}
		if (size==null) return anchorOrInline;
		org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape wsp = shape(anchor);
		if (wsp!=null && growsWithText(wsp)) size[1] = Double.NaN;
		long cx = Double.isNaN(size[0]) ? extent.getCx() : Math.max(1, Math.round(size[0] * 12700));
		long cy = Double.isNaN(size[1]) ? extent.getCy() : Math.max(1, Math.round(size[1] * 12700));
		if (cx==extent.getCx() && cy==extent.getCy()) return anchorOrInline;
		org.docx4j.dml.wordprocessingDrawing.Anchor copy = XmlUtils.deepCopy(anchor);
		org.docx4j.dml.CTPositiveSize2D drawnSize = new org.docx4j.dml.CTPositiveSize2D();
		drawnSize.setCx(cx);
		drawnSize.setCy(cy);
		copy.setExtent(drawnSize);
		return copy;
    }

    /**
     * The container's mark that it holds WordArt (CR-083), its box's width and height in points: its text is in its
     * drawing, so the caller doesn't convert the text box's paragraphs into it, and {@link #placeInline} sizes an inline
     * one by it. The caller removes it ({@link #takeWordArt}).
     */
    static final String HINT_WORDART = "docx4j-wordart";

    /**
     * A text box drawn as WordArt (CR-083 phases 1 and 2): a container of the box Word draws ({@code wrap="none"}: as
     * wide as its text, {@code a:spAutoFit}: as tall, its stored extent being stale in Word's own WordArt), placed and
     * wrapped by its anchor as a text box is, at that size; the drawing in it, and no text, the text being in the
     * drawing (real or invisible, as Word's PDF has it).
     */
    private static Element createWordArtBox(FOConversionContext context, Object anchorOrInline, Document document,
			org.docx4j.chart.render.api.WordArtRenderer.Drawn art) {
		double w = art.getWidth(), h = art.getHeight();
		Element container = FOTextBoxes.createContainer(document, "inline", w, h, 0, "p:0", 0, 0, new double[] { 0, 0, 0, 0 });
		if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Anchor && FOTextBoxes.isEnabled()) {
			// placed by its anchor as Word places the box it draws, not the extent it stores
			org.docx4j.dml.wordprocessingDrawing.Anchor anchor = XmlUtils.deepCopy((org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline);
			org.docx4j.dml.CTPositiveSize2D size = new org.docx4j.dml.CTPositiveSize2D();
			size.setCx(Math.max(1, Math.round(w * 12700)));
			size.setCy(Math.max(1, Math.round(h * 12700)));
			anchor.setExtent(size);
			org.docx4j.model.images.WordXmlPictureE20.stampAnchorHints(container, anchor, context);
			// topAndBottom stays: the fixups clear the lines that meet the box (CR-086 phase 4a)
			stampTextBeside(container, anchor);
		}
		FOShapes.addWordArt(document, container, art);
		container.appendChild(document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:block"));
		container.setAttribute(HINT_WORDART, FOTextBoxes.fmt(w) + " " + FOTextBoxes.fmt(h));
		return container;
    }

    /** Whether the container holds WordArt (its text in its drawing); the mark is removed.  @since 17.3.7 (CR-083) */
    static boolean takeWordArt(Element container) {
		if (container==null || !container.hasAttribute(HINT_WORDART)) return false;
		container.removeAttribute(HINT_WORDART);
		return true;
    }

    /**
     * The container's mark that its box is too low for a line ({@link FOTextBoxes#holdsNoLine}): the caller doesn't
     * convert the text box's paragraphs into it.  The caller removes it ({@link #takeNoText}).  @since 17.3.8
     */
    static final String HINT_NO_TEXT = "docx4j-no-text";

    /** Whether the container's box shows none of its text (CR-089 phase 9, AP); the mark is removed.  @since 17.3.8 */
    static boolean takeNoText(Element container) {
		if (container==null || !container.hasAttribute(HINT_NO_TEXT)) return false;
		container.removeAttribute(HINT_NO_TEXT);
		if (log.isDebugEnabled()) log.debug("A text box too low for a line: drawn without its text, as Word draws it");
		return true;
    }

    /** Whether the shape's box grows to hold its text ({@code a:spAutoFit}), its stored height then no limit */
    private static boolean growsWithText(org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape wsp) {
		return wsp.getBodyPr()!=null && wsp.getBodyPr().getSpAutoFit()!=null;
    }

    /** Whether the shape is turned (a:xfrm/@rot): its extent is then not its text's box.  @since 17.3.8 */
    private static boolean turned(org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape wsp) {
		return wsp.getSpPr()!=null && wsp.getSpPr().getXfrm()!=null && wsp.getSpPr().getXfrm().getRot()!=0;
    }

    /** Whether the shape's lines run across its box (its text not turned), so that its height holds its lines */
    private static boolean linesAcross(org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape wsp) {
		return wsp.getBodyPr()==null || wsp.getBodyPr().getVert()==null
				|| wsp.getBodyPr().getVert()==org.docx4j.dml.STTextVerticalType.HORZ;
    }

    /** The least extent a shape drawn as a picture is given, in pt: a line has no height (or no width), and an SVG
     *  viewport of none paints nothing, nor does FOP's scaling of a drawing to one. */
    private static final double LEAST_EXTENT_PT = 0.01;

    /**
     * A DrawingML shape, group or canvas with no text to show, as a picture of its extent (CR-080 phase 4, D4): an
     * fo:instream-foreign-object holding its drawing, which reaches past the box where its line, its arrowheads or a
     * callout's leader do (the SVG's viewBox is the box, its overflow visible), carrying the anchor hints
     * WordXmlPictureE20 gives an anchored picture, so that WordLayoutFixups places and wraps it as it does a picture
     * (square, tight and through as a square, top and bottom, behind the text, none); a wp:inline one is in its line
     * at its extent with its effect extent round it, as an inline picture is.  Until 17.3.7 an anchored shape with no
     * text was drawn out of the flow whatever its wrap, and an inline one not at all (phase 2).  One that paints
     * nothing keeps its space, the drawing empty (as a chart's box does), unless it takes none: anchored with no wrap.
     * Null where it neither paints nor takes space, or has no extent.
     *
     * @param drawn the shape drawn at its extent (FOShapes.draw or drawGroup), or null where it couldn't be
     * @since 17.3.7
     */
    static Element createShapePicture(AbstractWmlConversionContext context, Object anchorOrInline, Document document,
			org.docx4j.chart.render.api.ShapeRenderer.Drawn drawn) {
		org.docx4j.dml.CTPositiveSize2D extent = null;
		org.docx4j.dml.wordprocessingDrawing.Anchor anchor = null;
		org.docx4j.dml.wordprocessingDrawing.Inline inline = null;
		if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Anchor) {
			anchor = (org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline;
			extent = anchor.getExtent();
		} else if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Inline) {
			inline = (org.docx4j.dml.wordprocessingDrawing.Inline)anchorOrInline;
			extent = inline.getExtent();
		}
		if (extent==null || extent.getCx() <= 0 && extent.getCy() <= 0) return null;
		boolean paints = drawn!=null && !drawn.isEmpty();
		if (!paints && anchor!=null && takesNoSpace(anchor)) return null;

		double w = Math.max(LEAST_EXTENT_PT, extent.getCx() / 12700d);
		double h = Math.max(LEAST_EXTENT_PT, extent.getCy() / 12700d);
		final String svgNs = "http://www.w3.org/2000/svg";
		Element svg = paints ? (Element) document.importNode(drawn.toSvg().getDocumentElement(), true)
				: document.createElementNS(svgNs, "svg");
		svg.setAttributeNS(null, "width", FOTextBoxes.pt(w));
		svg.setAttributeNS(null, "height", FOTextBoxes.pt(h));
		// a user unit a point from the box's top left, as the drawing's frame is: what it paints past the box shows
		svg.setAttributeNS(null, "viewBox", "0 0 " + FOTextBoxes.fmt(w) + " " + FOTextBoxes.fmt(h));
		svg.setAttributeNS(null, "preserveAspectRatio", "none");
		svg.setAttributeNS(null, "overflow", "visible");

		Element ifo = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:instream-foreign-object");
		ifo.setAttribute("content-width", FOTextBoxes.pt(w));
		ifo.setAttribute("content-height", FOTextBoxes.pt(h));
		ifo.setAttribute("scaling", "non-uniform");
		ifo.appendChild(svg);
		if (anchor!=null) {
			org.docx4j.model.images.WordXmlPictureE20.stampAnchorHints(ifo, anchor, context);
			// the box as the picture's frame, a line's least extent included
			if (ifo.hasAttribute(WordLayoutFixups.HINT_ANCHOR)) {
				ifo.setAttribute(WordLayoutFixups.HINT_ANCHOR_W, FOTextBoxes.fmt(w));
				ifo.setAttribute(WordLayoutFixups.HINT_ANCHOR_H, FOTextBoxes.fmt(h));
			}
		} else if (inline.getEffectExtent()!=null) {
			// as WordXmlPictureE20.stampEffectExtent sets an inline picture's: its line is taller by the top and bottom
			// extents, the text after it further right by the left and right (17.3.5)
			org.docx4j.dml.wordprocessingDrawing.CTEffectExtent e = inline.getEffectExtent();
			if (e.getT() > 0) ifo.setAttribute("padding-top", FOTextBoxes.pt(e.getT() / 12700d));
			if (e.getB() > 0) ifo.setAttribute("padding-bottom", FOTextBoxes.pt(e.getB() / 12700d));
			if (e.getL() > 0) ifo.setAttribute("padding-left", FOTextBoxes.pt(e.getL() / 12700d));
			if (e.getR() > 0) ifo.setAttribute("padding-right", FOTextBoxes.pt(e.getR() / 12700d));
		}
		return ifo;
    }

    /** An anchor that takes no space: one with no wrap (in front of the text or behind it) */
    private static boolean takesNoSpace(org.docx4j.dml.wordprocessingDrawing.Anchor anchor) {
		return anchor.getWrapSquare()==null && anchor.getWrapTight()==null && anchor.getWrapThrough()==null
				&& anchor.getWrapTopAndBottom()==null;
    }

    /**
     * Where the shape's container goes: a wp:inline shape's in an fo:inline-container of its extent, on its line
     * with its foot on the baseline as an inline picture's, the line growing to hold it, as Word sets it (probe
     * mc-textbox-branches-bound-sdt: a 250 x 60pt box that fits after its paragraph's text sits beside it, the
     * text at its foot; one that doesn't is on the next line, which is the box's height).  The container is
     * absolutely positioned at the top left of a block-container of the extent inside it, below its own
     * padding-top, as an anchored box is in its wrapper (FOP measures an absolute position in an
     * inline-container itself from the page).  Until 17.3.7 the container stayed in the run's fo:inline, where FOP paints a block-container not at
     * all and reserves it no height, so an inline text box's text was lost once its wps Choice was drawn
     * (CR-080 D12).  A wp:anchor's container is returned as it is, and so is a shape drawn as a picture (an
     * fo:instream-foreign-object, phase 4), which is in its line already.  @since 17.3.7
     */
    static Element placeInline(Document document, Element container, Object anchorOrInline) {
		if (!(anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Inline)) return container;
		if (!"block-container".equals(container.getLocalName())) return container;
		org.docx4j.dml.CTPositiveSize2D extent = ((org.docx4j.dml.wordprocessingDrawing.Inline)anchorOrInline).getExtent();
		if (extent==null || extent.getCx() <= 0 || extent.getCy() <= 0) return container;
		double w = extent.getCx() / 12700d, h = extent.getCy() / 12700d;
		if (container.hasAttribute(HINT_WORDART)) {
			// WordArt: the box Word draws (CR-083)
			String[] wh = container.getAttribute(HINT_WORDART).trim().split("\\s+");
			try {
				w = Double.parseDouble(wh[0]);
				h = Double.parseDouble(wh[1]);
			} catch (RuntimeException e) {
				// the extent
			}
		}
		// its stated effect extent round it, as an inline picture's (17.3.5): Word sets the line taller by its top and
		// bottom, the text after it further right by its left and right, the box in from the line's top by its top; for
		// whether the line fits the page too (WordArt: rounds inline-overflow-2, top-and-wordart; 17.3.7)
		double el = 0, et = 0, er = 0, eb = 0;
		org.docx4j.dml.wordprocessingDrawing.CTEffectExtent e = ((org.docx4j.dml.wordprocessingDrawing.Inline)anchorOrInline).getEffectExtent();
		if (e!=null) {
			el = Math.max(0, e.getL()) / 12700d;
			et = Math.max(0, e.getT()) / 12700d;
			er = Math.max(0, e.getR()) / 12700d;
			eb = Math.max(0, e.getB()) / 12700d;
		}
		Element holder = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:inline-container");
		holder.setAttribute("width", FOTextBoxes.pt(el + w + er));
		holder.setAttribute("height", FOTextBoxes.pt(et + h + eb));
		holder.setAttribute("alignment-adjust", "after-edge");
		holder.setAttribute("overflow", "visible");
		Element box = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:block-container");
		box.setAttribute("width", holder.getAttribute("width"));
		box.setAttribute("height", holder.getAttribute("height"));
		box.setAttribute("start-indent", "0pt");
		box.setAttribute("end-indent", "0pt");
		box.setAttribute("overflow", "visible");
		container.setAttribute("absolute-position", "absolute");
		container.setAttribute("left", FOTextBoxes.pt(el));
		double paddingTop = container.hasAttribute("padding-top") ? WordLayoutFixups.lengthPt(container.getAttribute("padding-top")) : 0;
		container.setAttribute("top", FOTextBoxes.pt(et + paddingTop));
		box.appendChild(container);
		holder.appendChild(box);
		return holder;
    }

    /** A shape wrapped square, tight or through lets text run beside it: its distL, distR
     *  and distB and the wrap's wrapText side, for WordLayoutFixups.textBesideBand.
     *  @since 17.3.1 */
    private static void stampTextBeside(Element container, org.docx4j.dml.wordprocessingDrawing.Anchor anchor) {
		org.docx4j.dml.wordprocessingDrawing.STWrapText side;
		if (anchor.getWrapSquare()!=null) side = anchor.getWrapSquare().getWrapText();
		else if (anchor.getWrapTight()!=null) side = anchor.getWrapTight().getWrapText();
		else if (anchor.getWrapThrough()!=null) side = anchor.getWrapThrough().getWrapText();
		else return;
		String s = side==org.docx4j.dml.wordprocessingDrawing.STWrapText.LEFT ? "left"
				: side==org.docx4j.dml.wordprocessingDrawing.STWrapText.RIGHT ? "right"
				: side==org.docx4j.dml.wordprocessingDrawing.STWrapText.LARGEST ? "largest" : "both";
		container.setAttribute(WordLayoutFixups.HINT_TEXTBOX_BESIDE,
				FOTextBoxes.pt(org.docx4j.model.images.WordXmlPictureE20.wrapDistance(anchor.getDistL())) + " "
				+ FOTextBoxes.pt(org.docx4j.model.images.WordXmlPictureE20.wrapDistance(anchor.getDistR())) + " "
				+ FOTextBoxes.pt(org.docx4j.model.images.WordXmlPictureE20.wrapDistance(anchor.getDistB())) + " " + s);
		// which of them, as a picture's anchor says (WordLayoutFixups.anchorTextBox's narrow box)  @since 17.3.9
		container.setAttribute(WordLayoutFixups.HINT_ANCHOR_WRAP,
				anchor.getWrapSquare()!=null ? "square" : anchor.getWrapTight()!=null ? "tight" : "through");
    }

    /** The width in points of the line round the shape (wps:spPr/a:ln): 0 where there is
     *  none or it is a:noFill, its w where it gives one, DrawingML's default of 0.75pt
     *  where it does not.  A shape with no a:ln at all is drawn by its wps:style's
     *  a:lnRef, which Word's text boxes give idx 0 (no line) unless styled; that case is
     *  taken as 0.75pt only where the lnRef names a line.  @since 17.3.1 */
    private static double shapeLinePt(Object anchorOrInline) {
		return shapeLinePt(shape(anchorOrInline));
    }

    private static double shapeLinePt(org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape wsp) {
		return org.docx4j.model.shapes.ShapeText.linePt(wsp);
    }

    /** The shape's text insets (wps:bodyPr lIns/tIns/rIns/bIns, EMU) in points, or null
     *  for Word's defaults. */
    private static double[] shapeInsets(Object anchorOrInline) {
		return shapeInsets(shape(anchorOrInline));
    }

    private static double[] shapeInsets(org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape wsp) {
		return org.docx4j.model.shapes.ShapeText.bodyInsets(wsp);
    }

    /**
     * The XSLT pathway's form of createShapeTextBox: the shape's text box with its
     * already converted content.
     *
     * @since 17.0.5
     */
    public static DocumentFragment createShapeTextBox(FOConversionContext context,
			NodeIterator anchorIt, NodeIterator childResultsIt) {

		try {
			Node anchorNode = (anchorIt==null) ? null : anchorIt.nextNode();
			if (anchorNode==null) return null;
			Unmarshaller u = Context.jc.createUnmarshaller();
			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
			Object anchorOrInline = XmlUtils.unwrap(u.unmarshal(anchorNode));

			Document document = XmlUtils.getNewDocumentBuilder().newDocument();
			Element container = createShapeTextBox(context, anchorOrInline, document);
			if (container==null) return null;
			document.appendChild(placeInline(document, container, anchorOrInline));
			// WordArt's text is in its drawing (CR-083)
			boolean art = takeWordArt(container);
			// a box too low for a line shows none of its text (CR-089 phase 9, AP)
			boolean none = takeNoText(container);
			Node childResults = (art || none || childResultsIt==null || !FOShapes.hasText(shape(anchorOrInline))) ? null : childResultsIt.nextNode();
			if (childResults!=null) {
				XmlUtils.treeCopy(childResults, container);
			}
			DocumentFragment docfrag = document.createDocumentFragment();
			docfrag.appendChild(document.getDocumentElement());
			return docfrag;
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return null;
		}
    }

    // ------------------------------------------------------------------ SmartArt (CR-082 phase 1)

    /**
     * A SmartArt diagram (a:graphicData's dgm:relIds) as a picture of its extent, placed and wrapped as a picture is
     * ({@link #createShapePicture}): its shapes and their text drawn from its drawing cache (phases 1 and 2). One with
     * no cache is its data model's text as a list in its extent, and is reported (render.smartart.no_engine; D1, phase
     * 2). Until 17.3.7 a diagram was nothing at all, so the text after it moved up into its place. Null where the anchor
     * holds no diagram, or the diagram takes no space.
     *
     * @since 17.3.7 (CR-082 phases 1 and 2)
     */
    static Element createSmartArt(AbstractWmlConversionContext context, Object anchorOrInline, Document document) {
		org.docx4j.model.diagram.DiagramRef ref = org.docx4j.model.diagram.DiagramRef.of(context.getCurrentPart(), anchorOrInline);
		if (ref==null || ref.getWidth()==null || ref.getHeight()==null) return null;
		org.docx4j.chart.render.api.ShapeRenderer.Drawn drawn = FOShapes.drawDiagram(context, ref);
		return createShapePicture(context, drawnEffectExtent(anchorOrInline, drawn, ref.getWidth(), ref.getHeight()), document, drawn);
    }

    /**
     * How far a diagram's drawing must reach past its extent, on some side, for a stated effect extent of 0 on every side
     * to be taken as not worked out (in EMU, 8pt). Word's own saves state 0 where docx4j's drawing of the cache reaches
     * up to 1.6pt past (line widths); real documents up to 5.3pt (CR-082 phase 0's sample, 411 diagrams); a node turned
     * 30 degrees 65pt. The 8pt between is a judgement from those, not a rule of Word's.  @since 17.3.7
     */
    static final long SMARTART_EFFECT_TOLERANCE = 8 * 12700;

    /**
     * The anchor or inline with the effect extent Word lays a SmartArt diagram out with. Word works it out from its own
     * layout of the diagram, and in a Word-saved file the stated wp:effectExtent is that, so it is kept: on real
     * documents Word's save keeps the stated value, and docx4j's drawing of the cache is the poorer estimate (a cache
     * laid out at another size, its text not yet drawn; round sa-effect-extent-survey). A producer that doesn't
     * work it out states 0 on every side; where the drawing then reaches more than {@link #SMARTART_EFFECT_TOLERANCE}
     * past the extent (a node turned 30 degrees, 66pt), the drawn overhang is taken, as Word lays it out (rounds
     * inline-overflow-2, sa20-rotation). A picture's is always the stated one, as Word's is. The anchor or inline as it
     * is where nothing changes; else a copy.  @since 17.3.7 (CR-082)
     */
    static Object drawnEffectExtent(Object anchorOrInline, org.docx4j.chart.render.api.ShapeRenderer.Drawn drawn, long cx, long cy) {
		if (drawn==null || drawn.isEmpty()) return anchorOrInline;
		org.docx4j.dml.wordprocessingDrawing.CTEffectExtent stated = null;
		if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Inline) {
			stated = ((org.docx4j.dml.wordprocessingDrawing.Inline)anchorOrInline).getEffectExtent();
		} else if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Anchor) {
			stated = ((org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline).getEffectExtent();
		} else {
			return anchorOrInline;
		}
		// a stated extent other than 0 is Word's (or at least worked out): kept
		if (stated!=null && (stated.getL()!=0 || stated.getT()!=0 || stated.getR()!=0 || stated.getB()!=0)) return anchorOrInline;
		java.awt.geom.Rectangle2D b = drawn.getBounds();
		long[] over = { emuUp(-b.getX()), emuUp(-b.getY()), emuUp(b.getMaxX() - cx / 12700d), emuUp(b.getMaxY() - cy / 12700d) };
		long most = Math.max(Math.max(over[0], over[1]), Math.max(over[2], over[3]));
		if (most <= SMARTART_EFFECT_TOLERANCE) return anchorOrInline;
		org.docx4j.dml.wordprocessingDrawing.CTEffectExtent e = new org.docx4j.dml.wordprocessingDrawing.CTEffectExtent();
		e.setL(over[0]);
		e.setT(over[1]);
		e.setR(over[2]);
		e.setB(over[3]);
		log.debug("A SmartArt diagram's effect extent, stated 0, taken from its drawing: " + java.util.Arrays.toString(over));
		if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Inline) {
			org.docx4j.dml.wordprocessingDrawing.Inline copy = XmlUtils.deepCopy((org.docx4j.dml.wordprocessingDrawing.Inline)anchorOrInline);
			copy.setEffectExtent(e);
			return copy;
		}
		org.docx4j.dml.wordprocessingDrawing.Anchor copy = XmlUtils.deepCopy((org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline);
		copy.setEffectExtent(e);
		return copy;
    }

    /** Points past the box, as whole EMU rounded up; none where it doesn't reach past */
    private static long emuUp(double pt) {
		return pt <= 0 ? 0 : (long)Math.ceil(pt * 12700 - 1e-6);
    }

    /** The XSLT pathway's form of createSmartArt.  @since 17.3.7 (CR-082 phase 1) */
    public static DocumentFragment createSmartArt(FOConversionContext context, NodeIterator anchorIt) {
		try {
			Node anchorNode = (anchorIt==null) ? null : anchorIt.nextNode();
			if (anchorNode==null) return null;
			Unmarshaller u = Context.jc.createUnmarshaller();
			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
			Object anchorOrInline = XmlUtils.unwrap(u.unmarshal(anchorNode));
			Document document = XmlUtils.getNewDocumentBuilder().newDocument();
			Element picture = createSmartArt(context, anchorOrInline, document);
			if (picture==null) return null;
			document.appendChild(picture);
			DocumentFragment docfrag = document.createDocumentFragment();
			docfrag.appendChild(document.getDocumentElement());
			return docfrag;
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return null;
		}
    }

    // ------------------------------------------------------------------ groups and canvases (CR-080 phase 3)

    /** The group (wpg:wgp) or canvas (wpc:wpc) in this wp:anchor or wp:inline, or null */
    static Object shapeGroup(Object anchorOrInline) {
		org.docx4j.dml.Graphic graphic = null;
		if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Anchor) {
			graphic = ((org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline).getGraphic();
		} else if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Inline) {
			graphic = ((org.docx4j.dml.wordprocessingDrawing.Inline)anchorOrInline).getGraphic();
		}
		return graphic==null ? null : FOShapes.group(graphic.getGraphicData());
    }

    /** Whether this wp:anchor or wp:inline holds a group or a canvas docx4j draws.  @since 17.3.7 (CR-080 phase 3) */
    public static boolean isShapeGroup(Object anchorOrInline) {
		return FOTextBoxes.isEnabled() && shapeGroup(anchorOrInline)!=null;
    }

    /** A group or canvas in the FO: its container (or, with no text shown, its picture), and its shapes' text boxes
     *  with the containers their text goes in */
    static final class ShapeGroup {
		final Element container;
		/** Every shape with a text box, in document order (FOShapes.textBoxes) */
		final List<org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape> shapes;
		/** Each one's container, or null where Word shows no text (a connector, a line) or it isn't drawn */
		final List<Element> texts;

		ShapeGroup(Element container, List<org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape> shapes,
				List<Element> texts) {
			this.container = container;
			this.shapes = shapes;
			this.texts = texts;
		}
    }

    /**
     * A DrawingML group or canvas, drawn as one drawing in a container of its extent, which is placed as a shape's is:
     * anchored, where its wrap and position say; inline, on its line. The container has no padding; its first child is
     * the drawing, and each child shape with text gets a container of its own at its box (FOShapes.childText), which
     * the caller fills.  Where no child shows text the group is a picture of its extent instead, as a shape with none
     * is ({@link #createShapePicture}, phase 4), and the lists are empty.  Null where nothing is drawn or shown.
     *
     * @since 17.3.7 (CR-080 phase 3)
     */
    static ShapeGroup createShapeGroup(FOConversionContext context, Object anchorOrInline, Document document) {
		Object group = shapeGroup(anchorOrInline);
		if (group==null || !FOTextBoxes.isEnabled()) return null;
		org.docx4j.dml.CTPositiveSize2D extent = null;
		if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Anchor) {
			extent = ((org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline).getExtent();
		} else if (anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Inline) {
			extent = ((org.docx4j.dml.wordprocessingDrawing.Inline)anchorOrInline).getExtent();
		}
		if (extent==null) return null;
		double w = extent.getCx() / 12700d, h = extent.getCy() / 12700d;
		org.docx4j.chart.render.api.ShapeRenderer.Drawn drawn = FOShapes.drawGroup(context, group, extent.getCx(), extent.getCy());

		java.util.Map<Object, org.docx4j.chart.render.api.ShapeRenderer.Placed> where
				= new java.util.IdentityHashMap<Object, org.docx4j.chart.render.api.ShapeRenderer.Placed>();
		if (drawn!=null) for (org.docx4j.chart.render.api.ShapeRenderer.Placed p : drawn.getChildren()) where.put(p.getChild(), p);
		List<org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape> shapes = FOShapes.textBoxes(group);
		boolean text = false;
		for (org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape wsp : shapes) {
			if (FOShapes.hasText(wsp) && where.containsKey(wsp)) text = true;
		}
		if (!text) {
			// no child shows text: the group is a picture of its extent, placed and wrapped as one (phase 4)
			Element picture = createShapePicture(context, anchorOrInline, document, drawn);
			return picture==null ? null : new ShapeGroup(picture,
					java.util.Collections.<org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape>emptyList(),
					java.util.Collections.<Element>emptyList());
		}
		boolean inline = anchorOrInline instanceof org.docx4j.dml.wordprocessingDrawing.Inline;

		Element container = FOTextBoxes.createContainer(document, "inline", w, h, 0, "p:0", 0, 0, new double[] { 0, 0, 0, 0 });
		if (!inline) {
			org.docx4j.model.images.WordXmlPictureE20.stampAnchorHints(container,
					(org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline, context);
			// topAndBottom stays: the fixups clear the lines that meet the box (CR-086 phase 4a)
			stampTextBeside(container, (org.docx4j.dml.wordprocessingDrawing.Anchor)anchorOrInline);
		}
		if (drawn!=null && !drawn.isEmpty()) FOShapes.addDrawing(document, container, drawn);
		List<Element> texts = new ArrayList<Element>();
		for (org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape wsp : shapes) {
			org.docx4j.chart.render.api.ShapeRenderer.Placed p = where.get(wsp);
			if (p==null || !FOShapes.hasText(wsp)) {
				texts.add(null);
				continue;
			}
			Element child = FOShapes.childText(document, p, wsp, FOTextBoxes.withStroke(shapeInsets(wsp), shapeLinePt(wsp)));
			container.appendChild(child);
			texts.add(child);
		}
		return new ShapeGroup(container, shapes, texts);
    }

    /**
     * The XSLT pathway's form of createShapeGroup: the group's or canvas's container, holding its drawing and its
     * shapes' text. childResults holds one element for each of its shapes with a text box, in document order (the
     * XSLT's {@code box}), with that text box's converted content.
     *
     * @since 17.3.7 (CR-080 phase 3)
     */
    public static DocumentFragment createShapeGroup(FOConversionContext context, NodeIterator anchorIt, NodeIterator childResultsIt) {
		try {
			Node anchorNode = (anchorIt==null) ? null : anchorIt.nextNode();
			if (anchorNode==null) return null;
			Unmarshaller u = Context.jc.createUnmarshaller();
			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
			Object anchorOrInline = XmlUtils.unwrap(u.unmarshal(anchorNode));
			Document document = XmlUtils.getNewDocumentBuilder().newDocument();
			ShapeGroup g = createShapeGroup(context, anchorOrInline, document);
			if (g==null) return null;
			document.appendChild(placeInline(document, g.container, anchorOrInline));
			Node results = (childResultsIt==null) ? null : childResultsIt.nextNode();
			List<Node> boxes = new ArrayList<Node>();
			if (results!=null) {
				for (Node n = results.getFirstChild(); n!=null; n = n.getNextSibling()) {
					if (n.getNodeType()==Node.ELEMENT_NODE && "box".equals(n.getLocalName())) boxes.add(n);
				}
			}
			for (int i = 0; i < g.texts.size() && i < boxes.size(); i++) {
				if (g.texts.get(i)!=null) {
					for (Node n = boxes.get(i).getFirstChild(); n!=null; n = n.getNextSibling()) XmlUtils.treeCopy(n, g.texts.get(i));
				}
			}
			DocumentFragment docfrag = document.createDocumentFragment();
			docfrag.appendChild(document.getDocumentElement());
			return docfrag;
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return null;
		}
    }

    /**
     * The XSLT pathway's form of createShapeTextBox for a shape with no text to show: its drawing as a picture of its
     * extent ({@link #createShapePicture}, phase 4), or null.
     *
     * @since 17.3.7 (CR-080 phase 2)
     */
    public static DocumentFragment createShapeDrawing(FOConversionContext context, NodeIterator anchorIt) {
		return createShapeTextBox(context, anchorIt, (NodeIterator) null);
    }

    /**
     * A merged continuous section with its own page margins keeps them by having the
     * difference added to the indents of its own paragraphs and tables (tag
     * XSLT_Ind=start,end in twips, relative to the page-sequence's margins; see
     * ConversionSectionWrapperFactory).
     *
     * <p>An fo:block-container carrying the indents would be tidier - it is a
     * reference area, so the indents inside it would go on working unchanged - but a
     * block-container in a multi-column flow makes FOP throw when it balances the
     * last page's columns (NullPointerException in TraitSetter.setVisibility, from
     * BlockContainerLayoutManager.addAreas), and an fo:block carrying them would not
     * contain the indents its children set for themselves (indents are measured from
     * the reference area, not from the parent block).</p>
     *
     * @since 17.0.5
     */
    public static void shiftIndents(Node parent, String tagVal) {

		int[] indents = indents(tagVal);
		if (parent==null || (indents[0]==0 && indents[1]==0)) return;
		double start = indents[0] / 20d, end = indents[1] / 20d;
		for (Node n = parent.getFirstChild(); n!=null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			shift((Element)n, "start-indent", start);
			shift((Element)n, "end-indent", end);
		}
    }

    private static void shift(Element child, String name, double delta) {
		double value = WordLayoutFixups.lengthPt(child.getAttribute(name)) + delta;
		child.setAttribute(name, org.docx4j.fonts.WordLineMetrics.format(value));
    }

    /**
     * The XSLT pathway's form of shiftIndents: the part's already converted content,
     * with the section's margin difference added to its indents.
     *
     * @since 17.0.5
     */
    /**
     * The XSLT pathway's {@code fo:block span="all"} for a merged part with fewer columns than its
     * page-sequence (tag XSLT_Cols), with the dropped break paragraph's spacing as hints
     * ({@link #stampSpanMarks}).  @since 17.3.5
     */
    public static DocumentFragment spanAllBlock(String tagVal, NodeIterator childResultsIt) {
		Node childResults = (childResultsIt==null) ? null : childResultsIt.nextNode();
		Document document = XmlUtils.getNewDocumentBuilder().newDocument();
		DocumentFragment docfrag = document.createDocumentFragment();
		Element block = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:block");
		block.setAttribute("span", "all");
		stampSpanMarks(block, tagVal);
		docfrag.appendChild(block);
		if (childResults!=null) {
			XmlUtils.treeCopy(childResults, block);
		}
		return docfrag;
    }

    /**
     * The spacing of the empty paragraph carrying a merged part's break, which is dropped, as hints on
     * the part's {@code fo:block span="all"}: {@code docx4j-span-mark-before} and {@code -after}, in
     * points, from the tag's {@code ;mark=before,after} (twips; ConversionSectionWrapperFactory).
     * WordLayoutFixups.retainSpaceAtSpanBoundaries spaces the boundary by them and removes them.
     * Measured on the span-boundary probe (Word 365, 2026-10-30): the paragraph is not drawn, but its
     * before and after still space its neighbours, overlapping by the smaller of the two.
     * @since 17.3.5
     */
    public static void stampSpanMarks(Element block, String tagVal) {
		if (block==null || tagVal==null) return;
		int i = tagVal.indexOf(";mark=");
		if (i < 0) return;
		String[] v = tagVal.substring(i + 6).split(",");
		if (v.length != 2) return;
		try {
			block.setAttribute(WordLayoutFixups.HINT_SPAN_MARK_BEFORE, org.docx4j.fonts.WordLineMetrics.format(Integer.parseInt(v[0].trim()) / 20.0));
			block.setAttribute(WordLayoutFixups.HINT_SPAN_MARK_AFTER, org.docx4j.fonts.WordLineMetrics.format(Integer.parseInt(v[1].trim()) / 20.0));
		} catch (NumberFormatException e) {
			log.warn("Span mark not read from tag " + tagVal);
		}
    }

    public static DocumentFragment shiftIndents(String tagVal, NodeIterator childResultsIt) {

		Node childResults = (childResultsIt==null) ? null : childResultsIt.nextNode();
		try {
			Document document = XmlUtils.getNewDocumentBuilder().newDocument();
			DocumentFragment docfrag = document.createDocumentFragment();
			if (childResults!=null) {
				XmlUtils.treeCopy(childResults, docfrag);
			}
			shiftIndents(docfrag, tagVal);
			return docfrag;
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return null;
		}
    }

    /**
     * The inheritable properties a footnote's body is reset to, each at its XSL-FO initial
     * value.  The body is written where the note is referenced, inside the referencing
     * paragraph's fo:block and run's fo:inline, so XSL-FO inheritance would carry into the
     * note whatever those state and the note's own blocks leave unstated: a reference in a
     * bold or italic paragraph gave a bold or italic note, and one in a centred, indented or
     * coloured paragraph would centre, indent or colour it.  Word keeps a note's formatting
     * its own (CR-030 D10, measured with probe tables-footnote-in-cell, T8).
     *
     * <p>These are the inheritable properties docx4j writes on a block or an inline and
     * omits at their initial value.  The ones every block states (font-family, font-size,
     * line-height, language, country, white-space-collapse) need no reset; nor do those set
     * on fo:root for the whole document (line-height-shift-adjustment), which the note
     * should inherit.  text-decoration is not inherited but propagates to descendant text,
     * so it takes the values which stop that.</p>
     *
     * @since 17.3.1
     */
    private static final String[][] FOOTNOTE_BODY_RESETS = {
		{ "font-weight", "normal" },
		{ "font-style", "normal" },
		{ "color", "black" },
		{ "text-decoration", "no-underline no-overline no-line-through no-blink" },
		{ "letter-spacing", "normal" },
		{ "word-spacing", "normal" },
		{ "text-align", "start" },
		{ "text-align-last", "relative" },
		{ "text-indent", "0pt" },
		{ "start-indent", "0pt" },
		{ "end-indent", "0pt" },
		{ "hyphenate", "false" },
		{ "visibility", "visible" },
		{ "keep-together.within-page", "auto" },
		{ "white-space-treatment", "ignore-if-surrounding-linefeed" },
		{ "linefeed-treatment", "treat-as-space" } };

    /**
     * Stop a footnote's body inheriting the formatting of the paragraph and run it is
     * referenced from (see FOOTNOTE_BODY_RESETS).  The visitor pathway calls this on the
     * fo:footnote-body it builds; the XSLT pathway gets it through {@link #footnoteBody}.
     *
     * @since 17.3.1
     */
    public static void resetInheritedFormatting(Element footnoteBody) {
		for (String[] reset : FOOTNOTE_BODY_RESETS) {
			footnoteBody.setAttribute(reset[0], reset[1]);
		}
    }

    /**
     * The XSLT pathway's fo:footnote-body: the note's converted paragraphs, in a body
     * which inherits nothing of where the note is referenced
     * ({@link #resetInheritedFormatting}).
     *
     * @since 17.3.1
     */
    public static DocumentFragment footnoteBody(NodeIterator childResultsIt) {

		Node childResults = (childResultsIt==null) ? null : childResultsIt.nextNode();
		try {
			Document document = XmlUtils.getNewDocumentBuilder().newDocument();
			DocumentFragment docfrag = document.createDocumentFragment();
			Element body = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:footnote-body");
			resetInheritedFormatting(body);
			docfrag.appendChild(body);
			if (childResults!=null) {
				XmlUtils.treeCopy(childResults, body);
			}
			return docfrag;
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return null;
		}
    }

    /** The private attribute {@link #stampPart} puts on a merged part's FOs, naming the page
     *  master its pages take; {@code WordLayoutFixups.pageMastersByContent} turns it into the
     *  renderer's attribute and removes it.  @since 17.3.1 */
    public static final String HINT_PART_MASTER = "docx4j-psm";

    /** The private attribute {@link #stampPart} puts on a restarting merged part's FOs: the
     *  start number, the part's own number, and "keep" where the document has odd and even
     *  headers.  {@code WordLayoutFixups.pageMastersByContent} turns it into the renderer's
     *  {@code fox:page-number-restart} and {@code fox:page-number-restart-parity}.  @since 17.3.1 */
    public static final String HINT_PART_RESTART = "docx4j-restart";

    /**
     * Whether a merged continuous section restarting its page numbers has the renderer restart
     * them on its marker (fork CR-017.2, CR-031 phase 3): where page masters are chosen by
     * content ({@link #pageMasterByContent}) and the renderer has
     * {@link FopCapabilities.Capability#PAGE_NUMBER_RESTART} - or the property says {@code true},
     * for tests.  Otherwise the page-sequence takes the first restart any part declares, as before.
     *
     * @since 17.3.1
     */
    public static boolean pageNumberRestart(AbstractWmlConversionContext context) {
		if (!pageMasterByContent(context)) return false;
		if ("true".equalsIgnoreCase(Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.pageMasterByContent", "auto"))) return true;
		return FopCapabilities.has(FopCapabilities.Capability.PAGE_NUMBER_RESTART);
    }

    /**
     * Whether a page-sequence's merged continuous sections get page masters of their own,
     * chosen by the content a page starts with (CR-031 phase 2): where the FO renderer has
     * {@code fox:page-sequence-master-reference} (fork CR-017,
     * {@link FopCapabilities.Capability#PAGE_MASTER_BY_CONTENT}), unless
     * {@code docx4j.convert.out.fo.wordLayout.pageMasterByContent} is {@code false}
     * ({@code true} writes them whatever the renderer, which ignores what it does not know).
     * Not without the Word layout fixups, which place the attribute.  The header and footer
     * extent pre-pass writes them too, each merged part on a page of its own
     * (FOPAreaTreeHelper.trimContent), so that a part whose headers and footers are its own
     * (CR-031 phase 3) has its masters measured; where the renderer does not choose masters by
     * content, the parts' masters take the page-sequence's extents.
     *
     * @since 17.3.1
     */
    public static boolean pageMasterByContent(AbstractWmlConversionContext context) {
		if (!WordLayoutFixups.isEnabled()) return false;
		String setting = Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.pageMasterByContent", "auto");
		if ("false".equalsIgnoreCase(setting)) return false;
		if ("true".equalsIgnoreCase(setting)) return true;
		return FopCapabilities.has(FopCapabilities.Capability.PAGE_MASTER_BY_CONTENT);
    }

    /**
     * Marks the FOs a merged part rendered to (tag XSLT_Part=m, ConversionSectionWrapperFactory)
     * with the page-sequence-master its pages take, {@code <section id>-p<m>}
     * (LayoutMasterSetBuilder).  Every top-level FO of the part is marked, so that a fixup which
     * drops the first of them moves the part's start to the next instead of losing it;
     * {@code WordLayoutFixups.pageMastersByContent} decides which FO carries the renderer's
     * attribute.
     *
     * @since 17.3.1
     */
    public static void stampPart(AbstractWmlConversionContext context, Node parent, String tagVal) {
		if (parent == null || tagVal == null || !pageMasterByContent(context)) return;
		ConversionSectionWrapper section = context.getSections().getCurrentSection();
		int eq = tagVal.indexOf('=');
		if (section == null || eq < 0) return;
		// "m", or "m,start,part" for a part restarting its page numbers, "m,start,part,r" where it is
		// tagged for the restart alone (ConversionSectionWrapperFactory)
		String[] values = tagVal.substring(eq + 1).trim().split(",");
		boolean restartOnly = values.length > 3 && "r".equals(values[3]);
		if (restartOnly && !pageNumberRestart(context)) return; // nothing changes at it
		String master = section.getId() + "-p" + values[0];
		String restart = null;
		if (values.length >= 3 && pageNumberRestart(context)) {
			boolean evenOdd = context instanceof FOConversionContext && evenAndOddHeaders((FOConversionContext) context);
			restart = values[1] + "," + values[2] + (evenOdd ? ",keep" : "");
		}
		for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (!(n instanceof Element)) continue;
			((Element) n).setAttribute(HINT_PART_MASTER, master);
			if (restart != null) ((Element) n).setAttribute(HINT_PART_RESTART, restart);
		}
    }

    /**
     * The XSLT pathway's form of stampPart: the part's already converted content, marked.
     *
     * @since 17.3.1
     */
    public static DocumentFragment stampPart(AbstractWmlConversionContext context, String tagVal,
			NodeIterator childResultsIt) {
		Node childResults = (childResultsIt==null) ? null : childResultsIt.nextNode();
		try {
			Document document = XmlUtils.getNewDocumentBuilder().newDocument();
			DocumentFragment docfrag = document.createDocumentFragment();
			if (childResults!=null) {
				XmlUtils.treeCopy(childResults, docfrag);
			}
			stampPart(context, docfrag, tagVal);
			return docfrag;
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return null;
		}
    }

    /* The XSLT pathway's static content for the merged parts whose headers and footers are
     * their own (CR-031 phase 3): docx2fo.xslt's part-static-content template walks these by
     * index, as FOExporterVisitorDelegate.appendSectionHeader walks the map.  A region kind is
     * "before-" or "after-" and "firstpage", "evenpage" or "default".  @since 17.3.1 */

    private static List<java.util.Map.Entry<Integer, org.docx4j.model.structure.HeaderFooterPolicy>> partHeadersAndFooters(
			AbstractWmlConversionContext context) {
		if (!pageMasterByContent(context)) return java.util.Collections.emptyList();
		return new java.util.ArrayList<java.util.Map.Entry<Integer, org.docx4j.model.structure.HeaderFooterPolicy>>(
				context.getSections().getCurrentSection().getPartHeaderFooterPolicies().entrySet());
    }

    private static org.docx4j.openpackaging.parts.JaxbXmlPart<?> partHeaderFooter(
			AbstractWmlConversionContext context, double index, String kind) {
		List<java.util.Map.Entry<Integer, org.docx4j.model.structure.HeaderFooterPolicy>> parts =
				partHeadersAndFooters(context);
		int i = (int) index;
		if (i < 1 || i > parts.size()) return null;
		org.docx4j.model.structure.HeaderFooterPolicy hf = parts.get(i - 1).getValue();
		switch (kind) {
			case "before-firstpage": return hf.getFirstHeader();
			case "after-firstpage": return hf.getFirstFooter();
			case "before-evenpage": return hf.getEvenHeader();
			case "after-evenpage": return hf.getEvenFooter();
			case "before-default": return hf.getDefaultHeader();
			case "after-default": return hf.getDefaultFooter();
			default: return null;
		}
    }

    /** How many merged parts of the current page-sequence have headers and footers of their
     *  own.  @since 17.3.1 */
    public static int partStaticContentCount(AbstractWmlConversionContext context) {
		return partHeadersAndFooters(context).size();
    }

    /** @since 17.3.1 */
    public static boolean hasPartHeaderFooter(AbstractWmlConversionContext context, double index, String kind) {
		return partHeaderFooter(context, index, kind) != null;
    }

    /** Makes the part's header or footer the current part, as inDefaultHeader does.  @since 17.3.1 */
    public static void inPartHeaderFooter(AbstractWmlConversionContext context, double index, String kind) {
		context.setCurrentPart(partHeaderFooter(context, index, kind));
    }

    /** The flow name of the part's static content, which is its masters' region name
     *  (LayoutMasterSetBuilder.partRegionSuffix).  @since 17.3.1 */
    public static String partFlowName(AbstractWmlConversionContext context, double index, String kind) {
		List<java.util.Map.Entry<Integer, org.docx4j.model.structure.HeaderFooterPolicy>> parts =
				partHeadersAndFooters(context);
		return "xsl-region-" + kind + LayoutMasterSetBuilder.partRegionSuffix(parts.get((int) index - 1).getKey());
    }

    /** The part's header or footer, for the XSLT to apply its templates to, as getDefaultHeader
     *  gives the section's.  @since 17.3.1 */
    public static Node getPartHeaderFooter(AbstractWmlConversionContext context, double index, String kind) {
		org.docx4j.openpackaging.parts.JaxbXmlPart<?> part = partHeaderFooter(context, index, kind);
		return part == null ? null : XmlUtils.marshaltoW3CDomDocument(part.getJaxbElement());
    }

    /** The start and end indents (in twips) in an XSLT_Ind=start,end tag value. */
    private static int[] indents(String tagVal) {

		int[] result = new int[2];
		try {
			String vals = tagVal.substring(tagVal.indexOf('=')+1);
			result[0] = Integer.parseInt(vals.substring(0, vals.indexOf(',')).trim());
			result[1] = Integer.parseInt(vals.substring(vals.indexOf(',')+1).trim());
		} catch (Exception e) {
			log.error("Couldn't read indents from " + tagVal, e);
		}
		return result;
    }

    /**
     * Convert an m:oMath / m:oMathPara node to FO for PDF. When a MathML renderer
     * (jeuclid-fop) is on the classpath, emits fo:instream-foreign-object wrapping
     * the MathML from OmmlToMathML (FOP + the plugin render it); otherwise falls
     * back to the equation's text so PDF export never fails on math. Shared by the
     * XSLT pathway (docx2fo.xslt, via this NodeIterator form) and the visitor
     * pathway (FOExporterVisitorGenerator, via the Object form). See CR-008-math-pdf-fo.
     *
     * @since 17.0.4
     */
    public static DocumentFragment mathToFO(FOConversionContext context, NodeIterator ommlNodeIt) {
		Node n = (ommlNodeIt == null) ? null : ommlNodeIt.nextNode();
		if (n == null) {
			return null;
		}
		try {
			Unmarshaller u = Context.jc.createUnmarshaller();
			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
			return mathToFO(context, XmlUtils.unwrap(u.unmarshal(n)));
		} catch (Exception e) {
			log.warn("MathML->FO failed; omitting equation: " + e.getMessage());
			return null;
		}
    }

    public static DocumentFragment mathToFO(FOConversionContext context, Object omml) {
		// Xalan resolves the stylesheet's call to this overload and passes its node
		// iterator (a DTMNodeIterator) as the Object, not to the NodeIterator form
		// above; the equation then went unconverted in the XSLT pathway (17.0.4).
		if (omml instanceof NodeIterator) {
			return mathToFO(context, (NodeIterator) omml);
		}
		if (omml instanceof Node) {
			try {
				Unmarshaller u = Context.jc.createUnmarshaller();
				u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
				omml = XmlUtils.unwrap(u.unmarshal((Node) omml));
			} catch (Exception e) {
				log.warn("MathML->FO failed; omitting equation: " + e.getMessage());
				return null;
			}
		}
		Document document = XmlUtils.getNewDocumentBuilder().newDocument();
		DocumentFragment frag = document.createDocumentFragment();

		if (org.docx4j.convert.out.fo.renderers.FORendererApacheFOP.isMathMLRendererAvailable()) {
			try {
				org.docx4j.convert.out.mathml.OmmlToMathML converter = mathConverter(context);
				Document mathDoc;
				if (omml instanceof org.docx4j.math.CTOMathPara) {
					mathDoc = converter.toMathMLDocument((org.docx4j.math.CTOMathPara) omml);
				} else {
					mathDoc = converter.toMathMLDocument((org.docx4j.math.CTOMath) omml);
				}
				addJEUclidNotations(mathDoc.getDocumentElement());
				Element ifo = document.createElementNS(
						"http://www.w3.org/1999/XSL/Format", "fo:instream-foreign-object");
				ifo.appendChild(document.importNode(mathDoc.getDocumentElement(), true));
				frag.appendChild(ifo);
				return frag;
			} catch (org.docx4j.convert.out.mathml.MathConversionException e) {
				log.warn("OMML->MathML failed; emitting equation text: " + e.getMessage());
				// fall through to text
			}
		}

		String text = mathText(omml);
		if (!text.isEmpty()) {
			frag.appendChild(document.createTextNode(text));
		}
		return frag;
    }

    /**
     * Adapts the menclose notations JEuclid 3.1.14 cannot draw, so revisions are still drawn in PDF.
     * JEuclid 3.1.14's Menclose implements only radical, longdiv, updiagonalstrike,
     * downdiagonalstrike and actuarial (MathMLPdfTest records each notation's rendering): it logs
     * "Unsupported notation" and lays the content out plain for both horizontalstrike and bottom.
     * Word draws a horizontal strike for a deletion, but JEuclid cannot draw a horizontal line
     * through arbitrary content (its mtable rowline draws only at row boundaries), so keep the
     * standard horizontalstrike notation and put inside it the diagonal strikes JEuclid draws
     * (updiagonalstrike downdiagonalstrike): the deleted part is crossed out in its revision
     * colour.  For bottom (an inserted part's underline), wrap the content in a two-row table with
     * a solid rowline and a zero-height second row: JEuclid draws that rowline as one continuous
     * horizontal line, in the inherited mathcolor, with no underscore text character.
     */
    private static void addJEUclidNotations(Element math) {
		String mml = org.docx4j.convert.out.mathml.OmmlToMathML.MML_NS;
		NodeList encloses = math.getElementsByTagNameNS(mml, "menclose");
		for (int i = 0; i < encloses.getLength(); i++) {
			Element menclose = (Element) encloses.item(i);
			String notation = menclose.getAttribute("notation");
			if (notation.contains("horizontalstrike") && !notation.contains("downdiagonalstrike")) {
				Element strike = menclose.getOwnerDocument().createElementNS(mml, "menclose");
				strike.setAttribute("notation", "updiagonalstrike downdiagonalstrike");
				while (menclose.getFirstChild() != null) {
					strike.appendChild(menclose.getFirstChild());
				}
				menclose.appendChild(strike);
			} else if (notation.contains("bottom") && !hasRowLineTable(menclose, mml)) {
				org.w3c.dom.Document owner = menclose.getOwnerDocument();
				Element table = owner.createElementNS(mml, "mtable");
				table.setAttribute("rowlines", "solid");
				table.setAttribute("columnlines", "none");
				table.setAttribute("frame", "none");
				table.setAttribute("framespacing", "0");
				table.setAttribute("rowspacing", "0");
				table.setAttribute("columnspacing", "0");

				Element contentRow = owner.createElementNS(mml, "mtr");
				Element contentCell = owner.createElementNS(mml, "mtd");
				while (menclose.getFirstChild() != null) {
					contentCell.appendChild(menclose.getFirstChild());
				}
				contentRow.appendChild(contentCell);
				table.appendChild(contentRow);

				Element lineRow = owner.createElementNS(mml, "mtr");
				Element lineCell = owner.createElementNS(mml, "mtd");
				Element space = owner.createElementNS(mml, "mspace");
				space.setAttribute("width", "0");
				space.setAttribute("height", "0");
				space.setAttribute("depth", "0");
				lineCell.appendChild(space);
				lineRow.appendChild(lineCell);
				table.appendChild(lineRow);

				menclose.appendChild(table);
			}
		}
    }

    private static boolean hasRowLineTable(Element menclose, String mml) {
		org.w3c.dom.Node child = menclose.getFirstChild();
		return child instanceof Element && mml.equals(child.getNamespaceURI())
				&& "mtable".equals(child.getLocalName())
				&& "solid".equals(((Element) child).getAttribute("rowlines"));
    }

    /** The OMML converter set to this conversion's revision view and (where byAuthor) its authors' inks. */
    private static org.docx4j.convert.out.mathml.OmmlToMathML mathConverter(FOConversionContext context) {
		org.docx4j.convert.out.mathml.OmmlToMathML converter =
				new org.docx4j.convert.out.mathml.OmmlToMathML();
		if (context == null) {
			return converter;
		}
		org.docx4j.convert.out.AbstractConversionSettings settings = context.getConversionSettings();
		WordprocessingMLPackage pkg = context.getWmlPackage();
		if (settings != null && settings.getOpcPackage() instanceof WordprocessingMLPackage) {
			pkg = (WordprocessingMLPackage) settings.getOpcPackage();
		}
		return converter.configure(settings, pkg);
	}

    /** Plain text of an OMath/OMathPara, for the no-renderer / failure fallback. */
    private static String mathText(Object omml) {
		try {
			org.docx4j.math.ObjectFactory of = new org.docx4j.math.ObjectFactory();
			Object toMarshal = (omml instanceof org.docx4j.math.CTOMathPara)
					? of.createOMathPara((org.docx4j.math.CTOMathPara) omml)
					: of.createOMath((org.docx4j.math.CTOMath) omml);
			Document d = XmlUtils.marshaltoW3CDomDocument(toMarshal);
			org.w3c.dom.NodeList ts = d.getElementsByTagNameNS(
					"http://schemas.openxmlformats.org/officeDocument/2006/math", "t");
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < ts.getLength(); i++) {
				sb.append(ts.item(i).getTextContent());
			}
			return sb.toString();
		} catch (Exception e) {
			return "";
		}
    }

    /**
     * This is invoked on every paragraph, whether it has a pPr or not.
     * 
     * @param wmlPackage
     * @param pPrNodeIt
     * @param pStyleVal
     * @param childResults - the already transformed contents of the paragraph.
     * @return
     */
    public static DocumentFragment createBlockForPPr(
			FOConversionContext context,
			NodeIterator pPrNodeIt,
			String pStyleVal, NodeIterator childResults) {

		return createBlockForPPr(context, pPrNodeIt, pStyleVal, childResults, false);
    }

    /**
     * @param endsCell whether the paragraph is the last of its table cell, which keeps its
     *   line though wholly hidden ({@link HiddenText#endsCell})
     * @since 17.3.7
     */
    public static DocumentFragment createBlockForPPr(
			FOConversionContext context,
			NodeIterator pPrNodeIt,
			String pStyleVal, NodeIterator childResults, boolean endsCell) {

		DocumentFragment df = createBlock(
        		context,
        		pPrNodeIt,
        		pStyleVal, childResults,
        		false, endsCell);

		return postProcessBlockForPPr(df);
    }

    /**
     * JAXB-typed form of createBlockForPPr, for the visitor pathway
     * (FOExporterVisitorGenerator).
     *
     * @param pPrDirect the paragraph's own pPr (may be null)
     * @param childResults the already converted contents of the paragraph
     * @since 17.0.4
     */
    public static DocumentFragment createBlockForPPr(
			FOConversionContext context,
			PPr pPrDirect,
			String pStyleVal, Node childResults) {

		return createBlockForPPr(context, pPrDirect, pStyleVal, childResults, false);
    }

    /**
     * @param endsCell whether the paragraph is the last of its table cell, which keeps its
     *   line though wholly hidden ({@link HiddenText#endsCell})
     * @since 17.3.7
     */
    public static DocumentFragment createBlockForPPr(
			FOConversionContext context,
			PPr pPrDirect,
			String pStyleVal, Node childResults, boolean endsCell) {

		DocumentFragment df = createBlock(context, pPrDirect, pStyleVal, childResults, false, endsCell);

		return postProcessBlockForPPr(df);
    }

    private static DocumentFragment postProcessBlockForPPr(DocumentFragment df) {

		// Note: prior to 17.0.1, an inline with direction="rtl" (as then created by
		// the TextDirection class for a w:rtl run) was wrapped here in
		//    <fo:bidi-override direction="rtl" unicode-bidi="embed">
		// That actively broke FOP's own bidi processing (unshaped Arabic, and wrong
		// run order in mixed RTL/LTR paragraphs); see issue 660.  Instead, a w:bidi
		// paragraph now gets an RTL paragraph embedding level; see wrapInBidiBlockContainer.

		if (df==null || !(df.getFirstChild() instanceof Element)) return df;

		Element block = (Element)df.getFirstChild();

		// the indents are final here, which is what the border rule reads
		borderAgainstHangingIndent(df);

		if (foContainsStretchingLeader(block)) {
			// ptab to leader implementation:
			// for leader to work as expected in fop, we need text-align-last; see http://xmlgraphics.apache.org/fop/faq.html#leader-expansion
			// this code adds that.
			// Note that it doesn't seem to be necessary for leader in TOC, but it doesn't hurt
			// (a leader of fixed length, standing in for a leading tab, must not justify the last line)
			block.setAttribute("text-align-last", "justify");
		}

		// (hyphenation is applied in createBlock, where the document's settings and the
		//  effective pPr are both to hand; see applyHyphenation)

		wrapInBidiBlockContainer(df);

		return df;
    }

    /**
     * If this paragraph has w:bidi set, the Bidi class will have put a
     * writing-mode attribute on its fo:block (where the property does not
     * apply, and FOP ignores it).  Move it to an fo:block-container wrapped
     * around the fragment's content, which is where it takes effect: it
     * gives FOP's Unicode bidi algorithm implementation an RTL paragraph
     * embedding level, so that RTL and LTR runs are ordered correctly.
     * See issue 660.
     *
     * @since 17.0.1
     */
    protected static void wrapInBidiBlockContainer(DocumentFragment df) {

		if (df==null || !(df.getFirstChild() instanceof Element)) return;
		Element first = (Element)df.getFirstChild();

		// The attribute is on the block carrying the pPr properties: the first
		// child itself, or, in the list item case, a block inside the list-block.
		Element marked = findElementWithWritingMode(first);
		if (marked==null) return;

		marked.removeAttribute(Bidi.FO_WRITING_MODE_NAME);

		Element container = df.getOwnerDocument().createElementNS("http://www.w3.org/1999/XSL/Format",
				"fo:block-container");
		container.setAttribute(Bidi.FO_WRITING_MODE_NAME, Bidi.FO_WRITING_MODE_RTL);

		df.replaceChild(container, first);
		container.appendChild(first);
    }

    private static Element findElementWithWritingMode(Element el) {

		if (el.hasAttribute(Bidi.FO_WRITING_MODE_NAME)) return el;

		// Only descend the list item structure (the marked block sits inside
		// fo:list-item-body there).  In particular, don't descend into an
		// fo:block: anything below it is the paragraph's content, which may
		// contain already-wrapped nested paragraphs of its own.
		String localName = el.getLocalName();
		if ("list-block".equals(localName)
				|| "list-item".equals(localName)
				|| "list-item-body".equals(localName)) {

	    	NodeList children = el.getChildNodes();
	    	for (int i=0; i<children.getLength(); i++) {
	    		if (children.item(i) instanceof Element) {
	    			Element found = findElementWithWritingMode((Element)children.item(i));
	    			if (found!=null) return found;
	    		}
	    	}
		}
		return null;
    }
    
    
    /**
     * Recurse sourceNode looking to see whether it contains element with local name elementName
     * @param sourceNode
     * @param elementName
     * @return
     */
	/** a leader with a range of lengths (dot leaders, ptabs): FOP expands it only on a justified last line */
	private static boolean foContainsStretchingLeader(Element block) {
		NodeList nl = block.getElementsByTagNameNS(XSL_FO, "leader");
		for (int i = 0; i < nl.getLength(); i++) {
			Element l = (Element) nl.item(i);
			if (l.hasAttribute("leader-length.maximum") || l.hasAttribute("leader-length.optimum")) return true;
		}
		return false;
	}

    private static boolean foContainsElement(Node sourceNode, String elementName) {

        switch (sourceNode.getNodeType() ) {

	    	case Node.DOCUMENT_NODE: // type 9
        	case Node.DOCUMENT_FRAGMENT_NODE: // type 11
        
                // recurse on each child
                NodeList nodes = sourceNode.getChildNodes();
                if (nodes != null) {
                    for (int i=0; i<nodes.getLength(); i++) {
                    	if (foContainsElement(nodes.item(i), elementName)) {
                    		return true;
                    	}
                    }
                }
                return false;
                
            case Node.ELEMENT_NODE:
                
                // Do it...
            	Element el = (Element)sourceNode;
            	if (el.getLocalName().equals(elementName)) {
//            		log.debug("Got " + elementName);
            		return true;
            	}

                // recurse on each child
                NodeList children = sourceNode.getChildNodes();
                if (children != null) {
                    for (int i=0; i<children.getLength(); i++) {
                    	if (foContainsElement(children.item(i), elementName)) {
                    		return true;
                    	}
                    }
                }

                return false;

            case Node.TEXT_NODE:
            	
                return false;
                
            default:
            	
                return false;
        }
    }
    
    private static DocumentFragment createBlock(
			FOConversionContext context,
			NodeIterator pPrNodeIt,
			String pStyleVal, NodeIterator childResults,
			boolean sdt, boolean endsCell) {

		// Note that this is invoked for every paragraph with a pPr node.

		// incoming objects are org.apache.xml.dtm.ref.DTMNodeIterator
		// which implements org.w3c.dom.traversal.NodeIterator

		// Get the pPr node as a JAXB object,
		// so we can read it using our standard
		// methods.  Its a bit sad that we
		// can't just adorn our DOM tree with the
		// original JAXB objects?
		PPr pPrDirect = null;
		if (pPrNodeIt!=null) {
			Node n = pPrNodeIt.nextNode();
			if (n==null) {
				if (log.isDebugEnabled()) {
					log.debug("pPrNodeIt.nextNode() was null (ie there is no pPr in this p)");
				}
			} else {
				if (log.isDebugEnabled()) {
					log.debug( "P actual pPr: "+ XmlUtils.w3CDomNodeToString(n) );
				}
				try {
	    			Unmarshaller u = Context.jc.createUnmarshaller();
	    			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
					pPrDirect =  (PPr)u.unmarshal(n);
				} catch (Exception e) {
					log.error(e.getMessage(), e);
			    	return null;
				}
			}
		}
		return createBlock(context, pPrDirect, pStyleVal, childResults.nextNode(), sdt, endsCell);
    }

    /**
     * JAXB-typed form: determine the effective paragraph and run properties for
     * pPrDirect, and format the block.  Used by both the XSLT pathway (above, after
     * unmarshalling) and the visitor pathway.
     *
     * @since 17.0.4
     */
    protected static DocumentFragment createBlock(
			FOConversionContext context,
			PPr pPrDirect,
			String pStyleVal, Node childResults,
			boolean sdt) {

		return createBlock(context, pPrDirect, pStyleVal, childResults, sdt, false);
    }

    /**
     * @param endsCell whether the paragraph is the last of its table cell, which keeps its
     *   line though wholly hidden ({@link HiddenText#endsCell})
     * @since 17.3.7
     */
    protected static DocumentFragment createBlock(
			FOConversionContext context,
			PPr pPrDirect,
			String pStyleVal, Node childResults,
			boolean sdt, boolean endsCell) {

		PropertyResolver propertyResolver;
		try {
			propertyResolver = context.getPropertyResolver();
		} catch (Docx4JException e) {
			log.error(e.getMessage(), e);
	    	return null;
		}

		// The paragraph's style as the resolver has it: the default paragraph style where the w:pStyle is absent or
		// names no paragraph style, and none (null) where the package has no default (CR-085 phase 1b).  Until
		// 17.3.9 the id "Normal" stood in where no default was marked, whatever style had that id.
		pStyleVal = propertyResolver.paragraphStyleIdFor(pStyleVal);
		if (log.isDebugEnabled()) {
			log.debug("style '" + pStyleVal );
		}

		/* First, determine effective paragraph and run properties (pPr, rPr) */
		PPr pPr = null;
		RPr rPr = null;
		RPr rPrParagraphMark = null;  // required for list item label
        try {

        	// in a table cell, the table style's contribution comes with the cell context
        	// (the FO visitor's; null on the XSLT pathway, whose synthetic styles carry it): CR-030
        	org.docx4j.model.table.CellContext cellContext = context.getCellContext();
        	if (pPrDirect==null) {
            	pPr = propertyResolver.getEffectivePPr((PPr)null, cellContext);
            	rPr = propertyResolver.getEffectiveRPr(null, null, cellContext);
            	rPrParagraphMark = rPr;
        		// TODO - in this case, we should be able to compute once,
        		// and on subsequent calls, just return pre computed value
        	} else {
				pPr = propertyResolver.getEffectivePPr(pPrDirect, cellContext);
				if ((pPr==null) && (log.isDebugEnabled())) {
					log.debug("pPr null; obtained from: " + XmlUtils.marshaltoString(pPrDirect, true, true) );
				}

				// On the block representing the w:p, we want to put both
			    // pPr and rPr attributes.

				if (log.isDebugEnabled()) {
					log.debug("getting rPr for paragraph style");
				}

				// rPr in pPr direct formatting only applies to paragraph mark,
				// and by virtue of that, to list item label, so it is not passed here.
				// (Since 17.2.0 getEffectiveRPr never applies it in any case; the mark
				//  itself is getEffectiveParagraphMarkRPr, used for rPrParagraphMark below.)
				// 2018 05 .. 17.0.4: the paragraph mark's sz was applied to the block too,
        		// on the theory that a 12pt mark on 11pt runs gives more line spacing.
        		// Measured against Word 365 (CR-001 harness, line-mixed probe): it does
        		// not; Word ignores the mark's size for a paragraph that has text, and
        		// putting it on the block made FOP use it as a floor for every line
        		// (a 36pt mark gave 36pt lines).  Since 17.0.5 line heights come from
        		// the runs (see WordLineMetrics / applyBlockLineHeight below); the mark
        		// only sizes an empty paragraph, via rPrParagraphMark.  Lang is kept.
        		RPr fontSzOnlyRPr = new RPr();
        		if (pPrDirect.getRPr()!=null) {
        			// Assume no need to clone
        			fontSzOnlyRPr.setLang(pPrDirect.getRPr().getLang());
        		}

        		rPr = propertyResolver.getEffectiveRPr(fontSzOnlyRPr, pPrDirect, cellContext);

				// Now, work out the value for list item label: the resolver's mark, which
        		// since 17.3.2 resolves the mark's own w:rStyle before its direct formatting
        		// (an empty paragraph whose mark names a 9pt character style was laid at
        		// its paragraph style's 12pt - corpus 9698, 87 lines; until then the mark was
        		// the runs' rPr with the direct w:pPr/w:rPr applied over it, the style unread)
        		rPrParagraphMark = propertyResolver.getEffectiveParagraphMarkRPr(pPrDirect, cellContext);
        		if (rPrParagraphMark == null) {
        			rPrParagraphMark = XmlUtils.deepCopy(rPr);
        			StyleUtil.apply(pPrDirect.getRPr(), rPrParagraphMark);
        		}
        	}

			if (log.isDebugEnabled() && pPr!=null) {
				log.debug("P effective pPr: "+ XmlUtils.marshaltoString(pPr, true, true));
			}
		} catch (Exception e) {
			//log.error(e.getLocalizedMessage(), e);
			log.error(e.getMessage(), e);
	    	return null;
		}

		// A paragraph whose mark is hidden text and whose content came to nothing (its
		// runs were all hidden, or it had none) leaves no line at all in Word, where an
		// empty block here would push everything below it down.  @since 17.0.5
		// Not the last paragraph of a table cell, which keeps its line, so that a cell
		// keeps at least one; and a numbered paragraph which goes uses up its number, the
		// item after it numbered as if it were there (Word 365, probe hidepara1; 17.3.7).
		if (!endsCell && HiddenText.isHiddenParagraph(rPrParagraphMark) && isEmptyContent(childResults)) {
			try {
				// counted where the block would have numbered it
				if (!sdt && numIdVal(pPr)!=null && pPr.getNumPr().getNumId().getVal().longValue()!=0) {
					numberFor(context.getWmlPackage(), pStyleVal, pPrDirect, pPr, context.getNumberingState());
				}
			} catch (Exception e) {
				log.warn("Couldn't count a hidden paragraph's number: " + e.getMessage());
			}
			return null;
		}

		/* Now that we have pPr, we can format the block. */
		DocumentFragment block = createBlock(context.getWmlPackage(), context.getRunFontSelector(), pStyleVal, childResults, sdt, pPrDirect, pPr, rPr, rPrParagraphMark, context.getNumberingState(),
				context.getConversionSettings());
		if (block != null && !sdt) applyDocumentGrid(context, pPr, block);
		return block;

    }

	/**
	 * The section's document grid ({@code w:docGrid}) and spacing in line units ({@code w:beforeLines},
	 * {@code w:afterLines}) on a paragraph's block.
	 *
	 * <p><b>Spacing in line units.</b>  A {@code w:beforeLines} / {@code w:afterLines} above 0 is the paragraph's
	 * space before / after, whatever its {@code w:before} / {@code w:after} says, in hundredths of a line; at 0
	 * the points apply.  A line is 12pt where the section has no line grid, and the grid's pitch where it has.
	 * Measured (round tier2, Word 365 for Windows and Word for Mac; Normal Aptos 12 at 1.16 lines, so 5.70 below a
	 * baseline and 11.27 above the next): with no grid (t2g05), before=240 beforeLines=0 is 12pt (26.67 below a
	 * single-spaced line), before=0 beforeLines=100 12pt (29.04), before=480 beforeLines=50 6pt (22.80, not 24),
	 * and after=480 afterLines=50 6pt (23.04); with {@code w:docGrid w:type="lines" w:linePitch="400"} (t2g04)
	 * the same four are 12, 20, 10 and 10pt.  docx4j read the points alone (PropertyFactory).  A grid with no
	 * type is taken as none (not measured); automatic spacing is left to its own rule.</p>
	 *
	 * <p><b>The line grid</b> is stamped on the block for WordLayoutFixups.snapLinesToGrid where the section's
	 * grid is of type lines or linesAndChars, the paragraph does not say {@code w:snapToGrid="0"}, and it is not
	 * in a table cell - unless the document says {@code w:compat/w:adjustLineHeightInTable}, with which Word sets
	 * the cells' lines on the grid too (corpus ndb 2cf5d3545b, WordLayoutFixups.snapLinesToGrid).</p>
	 *
	 * @since 17.3.9
	 */
	static void applyDocumentGrid(FOConversionContext context, PPr pPr, DocumentFragment frag) {
		if (!WordLayoutFixups.isEnabled() || pPr == null) return;
		Element outer = null;
		for (Node n = frag.getFirstChild(); n != null && outer == null; n = n.getNextSibling()) {
			if (n instanceof Element) outer = (Element) n;
		}
		if (outer == null) return;
		double pitch = 0;
		try {
			org.docx4j.wml.SectPr sectPr = context.getSections().getCurrentSection().getSectPr();
			org.docx4j.wml.CTDocGrid grid = sectPr == null ? null : sectPr.getDocGrid();
			if (grid != null && grid.getLinePitch() != null && (grid.getType() == org.docx4j.wml.STDocGrid.LINES
					|| grid.getType() == org.docx4j.wml.STDocGrid.LINES_AND_CHARS)) {
				pitch = grid.getLinePitch().doubleValue() / 20d;
			}
		} catch (RuntimeException e) {
			log.debug("no section for the document grid: " + e.getMessage());
		}
		PPrBase.Spacing spacing = pPr.getSpacing();
		if (spacing != null) {
			double unit = pitch > 0 ? pitch : 12;
			if (!Boolean.TRUE.equals(spacing.isBeforeAutospacing())) lineUnits(outer, "space-before", spacing.getBeforeLines(), unit);
			if (!Boolean.TRUE.equals(spacing.isAfterAutospacing())) lineUnits(outer, "space-after", spacing.getAfterLines(), unit);
		}
		if (pitch > 0 && (pPr.getSnapToGrid() == null || pPr.getSnapToGrid().isVal())) {
			// whether the block is in a cell is the fixup's to see (the conversion's cell context is a styled table's)
			String hint = org.docx4j.fonts.WordLineMetrics.format(pitch)
					+ (adjustsLineHeightInTable(context.getWmlPackage()) ? "" : " " + WordLayoutFixups.GRID_NOT_IN_CELLS);
			if (outer.hasAttribute(WordLayoutFixups.HINT_PSTYLE)) {
				outer.setAttribute(WordLayoutFixups.HINT_GRID, hint);
			}
			NodeList blocks = outer.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block");
			for (int i=0; i<blocks.getLength(); i++) {
				Element b = (Element) blocks.item(i);
				if (b.hasAttribute(WordLayoutFixups.HINT_PSTYLE)) {
					b.setAttribute(WordLayoutFixups.HINT_GRID, hint);
				}
			}
		}
	}

	/** {@code w:compat/w:adjustLineHeightInTable} ("Add Document Grid Line Pitch To Lines in Table Cells",
	 *  ECMA-376-1 17.15.1.1): with it Word sets a table cell's lines on the section's line grid, as the body's.
	 *  @since 17.3.9 */
	private static boolean adjustsLineHeightInTable(WordprocessingMLPackage wmlPackage) {
		try {
			org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart settings
					= wmlPackage.getMainDocumentPart().getDocumentSettingsPart();
			if (settings == null || settings.getJaxbElement() == null) return false;
			org.docx4j.wml.CTCompat compat = settings.getJaxbElement().getCompat();
			return compat != null && compat.getAdjustLineHeightInTable() != null && compat.getAdjustLineHeightInTable().isVal();
		} catch (Exception e) {
			return false;
		}
	}

	/** Sets the space where the line units are above 0: on the element of the paragraph's fragment which carries
	 *  the space, else on its outermost. */
	private static void lineUnits(Element outer, String name, java.math.BigInteger lines, double unit) {
		if (lines == null || lines.signum() <= 0) return;
		Element target = outer;
		if (!outer.hasAttribute(name)) {
			NodeList all = outer.getElementsByTagName("*");
			for (int i=0; i<all.getLength(); i++) {
				Element e = (Element) all.item(i);
				if (e.hasAttribute(name) && e.hasAttribute(WordLayoutFixups.HINT_PSTYLE)) { target = e; break; }
			}
		}
		target.setAttribute(name, org.docx4j.fonts.WordLineMetrics.format(lines.doubleValue() / 100d * unit));
	}

	/** Whether the paragraph's converted content is nothing at all: no elements, and no
	 *  text beyond white space the stylesheet may have contributed.  @since 17.0.5 */
	private static boolean isEmptyContent(Node childResults) {
		if (childResults==null) return true;
		for (Node n = childResults.getFirstChild(); n!=null; n = n.getNextSibling()) {
			if (org.docx4j.convert.out.fo.comments.ChangeBars.isMarkerElement(n)) continue; // a tracked change's marker is nothing (CR-100 phase 7)
			if (n.getNodeType()==Node.ELEMENT_NODE) return false;
			if (n.getNodeType()==Node.TEXT_NODE || n.getNodeType()==Node.CDATA_SECTION_NODE) {
				String v = n.getNodeValue();
				if (v!=null && v.trim().length()>0) return false;
			}
		}
		return true;
	}

	/** The font-family which applies to text we generate ourselves - a tab leader, or
	 *  the space we put in an otherwise empty block - as opposed to the contents of a
	 *  w:t.  Empty string where it can't be determined.
	 *
	 *  For use from the stylesheet; see also XsltCommonFunctions.fontSelectorForGeneratedText,
	 *  which is what you want if you can emit the text itself, rather than needing to set
	 *  a font on an element of your own.
	 *
	 * @since 17.0.3
	 */
	public static String getFontFamily(FOConversionContext context,
			NodeIterator pPrNodeIt, NodeIterator rPrNodeIt) {

		return fontFamilyOf(
				XsltCommonFunctions.fontSelectorForGeneratedText(context, pPrNodeIt, rPrNodeIt, "."));
	}

	/** JAXB-typed form of the above, for the visitor pathway.
	 *
	 * @since 17.0.4
	 */
	public static String getFontFamily(FOConversionContext context, PPr pPr, RPr rPr) {

		return fontFamilyOf(
				XsltCommonFunctions.fontSelectorForGeneratedText(context, pPr, rPr, "."));
	}

	/**
	 * The font a block's own content is to be measured in.
	 *
	 * <p>Where the sample is <b>only a space</b> - which is what an empty paragraph's
	 * content is - {@code RunFontSelector} adds the character to the span it is building
	 * without ever firing a font action (a space belongs to whatever run it falls in), so
	 * for text that is nothing else there is no span and no font, and this returned "".
	 * The block then carried no {@code font-family} at all, and FOP's own default for the
	 * property - {@code sans-serif}, which its base-14 collection answers with
	 * <b>Helvetica</b> - both measured the line and was written into the PDF.  Measured:
	 * a document's first, empty paragraph in Helvetica has a line box <b>10.2pt short</b>
	 * of the one Word gives it, and every line of that page carried the -10.2 (Word
	 * 143.1 / 340.7 / 472.9, docx4j 132.9 / 330.5 / 462.9).  <b>137 of the three
	 * corpora's 449 renders referenced base-14 Helvetica</b>, 121 of them drawing nothing
	 * but blanks in it, and every one of the 137 has such a block; 465 of 465 of those
	 * blocks also carried no {@code docx4j:line-box}, because
	 * {@link #applyEmptyParagraphLineHeight} has no font to take metrics from either.
	 *
	 * <p>So a whitespace-only sample falls back to a character the selector does act on.
	 * The font is the same one the paragraph mark would set any other character in; only
	 * the sample differs.
	 *
	 * @since 17.1.0 the whitespace fallback
	 */
	private static String resolveFontFamily(WordprocessingMLPackage wmlPackage,
			RunFontSelector runFontSelector, PPr pPr, RPr rPr, String sampleText) {

		String family = resolveFontFamilyFor(wmlPackage, runFontSelector, pPr, rPr, sampleText);
		if (family.length()==0 && sampleText!=null && sampleText.trim().isEmpty()) {
			family = resolveFontFamilyFor(wmlPackage, runFontSelector, pPr, rPr, ".");
		}
		return family;
	}

	private static String resolveFontFamilyFor(WordprocessingMLPackage wmlPackage,
			RunFontSelector runFontSelector, PPr pPr, RPr rPr, String sampleText) {

		if (runFontSelector==null) return "";
		try {
			org.docx4j.wml.Text sample = Context.getWmlObjectFactory().createText();
			sample.setValue(sampleText);
			Object result = runFontSelector.fontSelector(pPr, rPr, sample);
			if (!(result instanceof DocumentFragment)) return "";
			// the font may not have these characters; see XsltCommonFunctions.fontCanRender
			Node styled = ((DocumentFragment)result).getFirstChild();
			if (styled instanceof Element
					&& !XsltCommonFunctions.fontCanRender(
							(wmlPackage==null ? null : wmlPackage.getFontMapper()),
							(Element)styled, sampleText)) return "";
			return fontFamilyOf((DocumentFragment)result);
		} catch (Exception e) {
			// Not fatal; the renderer's default font is used, as it was before
			log.warn("Couldn't determine font: " + e.getMessage(), e);
			return "";
		}
	}

	private static String fontFamilyOf(DocumentFragment df) {

		if (df==null) return "";
		Node n = df.getFirstChild();
		if (n instanceof Element) {
			String fontFamily = ((Element)n).getAttribute("font-family");
			if (fontFamily!=null) return fontFamily;
		}
		return "";
	}

	/**
	 * Automatic hyphenation.  Word hyphenates a paragraph when the document asks
	 * for it (w:settings/w:autoHyphenation) and the paragraph does not suppress it
	 * (w:pPr/w:suppressAutoHyphens, resolved through the style hierarchy).  The
	 * zone, the consecutive-line limit and the all-caps rule are document-level, so
	 * they go on fo:root (WordLayoutFixups.lineBoxAttributes) for the line manager
	 * to read.
	 *
	 * The docx4j property {@code docx4j.convert.out.fo.hyphenate} overrides the
	 * document: {@code true} hyphenates every paragraph that does not suppress
	 * hyphenation (what the property has always done), {@code false} hyphenates
	 * nothing, and where it is not set at all the document's own setting decides.
	 *
	 * FOP chooses its hyphenation patterns by the block's {@code language} and
	 * {@code country} properties, which docx4j already writes from the paragraph's
	 * effective w:lang (org.docx4j.model.properties.run.Lang), so nothing is done
	 * about them here.  Two limitations follow: Word chooses its patterns per run,
	 * while FOP reads the hyphenation properties from the block, so a paragraph
	 * mixing languages is hyphenated in the paragraph's own.  (Until 17.2.0 a w:lang
	 * carried only by the paragraph mark did not reach the effective rPr at all,
	 * because StyleUtil.isEmpty(RPr) did not count w:lang; CR-015 phase 1.)
	 *
	 * @since 17.1.0
	 */
	static void applyHyphenation(WordprocessingMLPackage wmlPackage, PPr pPr, Element foBlockElement) {

		String override = Docx4jProperties.getProperty("docx4j.convert.out.fo.hyphenate");
		boolean hyphenate;
		if (override == null || override.trim().length() == 0) {
			hyphenate = org.docx4j.model.HyphenationSettings.of(wmlPackage).hyphenates(pPr);
		} else if (Boolean.parseBoolean(override.trim())) {
			// force on, but a paragraph which suppresses hyphenation still suppresses it
			hyphenate = !org.docx4j.model.HyphenationSettings.isSuppressed(pPr);
		} else {
			hyphenate = false;
		}
		if (hyphenate) {
			foBlockElement.setAttribute("hyphenate", "true");
		}
	}

	protected static DocumentFragment createBlock(WordprocessingMLPackage wmlPackage, RunFontSelector runFontSelector,
			String pStyleVal, NodeIterator childResults,
			boolean sdt, PPr pPrDirect, PPr pPr, RPr rPr, RPr rPrParagraphMark) {

		return createBlock(wmlPackage, runFontSelector, pStyleVal, childResults.nextNode(),
				sdt, pPrDirect, pPr, rPr, rPrParagraphMark);
	}

	protected static DocumentFragment createBlock(WordprocessingMLPackage wmlPackage, RunFontSelector runFontSelector,
			String pStyleVal, Node childResults,
			boolean sdt, PPr pPrDirect, PPr pPr, RPr rPr, RPr rPrParagraphMark) {
		return createBlock(wmlPackage, runFontSelector, pStyleVal, childResults, sdt, pPrDirect, pPr, rPr,
				rPrParagraphMark, null);
	}

	/** @param state the conversion's numbering state for the story being converted
	 *  (null: the numbering part's shared default).  @since 17.2.0 */
	protected static DocumentFragment createBlock(WordprocessingMLPackage wmlPackage, RunFontSelector runFontSelector,
			String pStyleVal, Node childResults,
			boolean sdt, PPr pPrDirect, PPr pPr, RPr rPr, RPr rPrParagraphMark,
			org.docx4j.model.listnumbering.NumberingState state) {
		return createBlock(wmlPackage, runFontSelector, pStyleVal, childResults, sdt, pPrDirect, pPr, rPr,
				rPrParagraphMark, state, null);
	}

	/** @param settings the conversion's settings, which hold its text-effects table (TextEffectsFo) for a numbered
	 *  paragraph's label; null where there are none.  @since 17.3.7 */
	protected static DocumentFragment createBlock(WordprocessingMLPackage wmlPackage, RunFontSelector runFontSelector,
			String pStyleVal, Node childResults,
			boolean sdt, PPr pPrDirect, PPr pPr, RPr rPr, RPr rPrParagraphMark,
			org.docx4j.model.listnumbering.NumberingState state,
			org.docx4j.convert.out.AbstractConversionSettings settings) {

        try {
			// the paragraph mark as it sizes an empty paragraph's line: a right-to-left paragraph's mark, or one
			// that says w:rtl or w:cs, at w:szCs (17.3.9; ComplexScriptFormatting)
			final RPr markDrawn = org.docx4j.model.properties.run.ComplexScriptFormatting.markAsDrawn(pPr,
					rPrParagraphMark!=null ? rPrParagraphMark : rPr);
            // Create a DOM builder and parse the fragment			
			Document document = XmlUtils.getNewDocumentBuilder().newDocument();
			//log.info("Document: " + document.getClass().getName() );
			
			Element foBlockElement = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:block");
			Element foListBlock = null;
			boolean indentHandledByNumbering = false;
			// a list item's indent comes from the numbering where the paragraph does not
			// give one, and its tab stops are measured from it
			PPrBase.Ind[] listInd = new PPrBase.Ind[1];
			// Is it a list item?
			if (sdt) { 
				// Don't convert an SDT into an extra fo:list-block!
				document.appendChild(foBlockElement);
			} else if (numIdVal(pPr)!=null
					&& pPr.getNumPr().getNumId().getVal().longValue()!=0 //zero means no numbering
					) {

				if (labelDrawnInline(pPr)) {

					// Word draws a centred or right-aligned number on the line with the
					// paragraph's text, where an fo:list-block would pin it at the list
					// indent (§2.8).  @since 17.1.0
					document.appendChild(foBlockElement);
					indentHandledByNumbering = createInlineLabel(wmlPackage, runFontSelector, pStyleVal,
							pPrDirect, pPr, rPr, rPrParagraphMark, document, foBlockElement, listInd, state, settings);

				} else {

					foListBlock = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:list-block");
					document.appendChild(foListBlock);

					// Its a list item.  At present we make a new list-block for
					// each list-item. This is not great; DocumentModel will ultimately
					// allow us to use fo:list-block properly.

					indentHandledByNumbering = createListBlock(wmlPackage, runFontSelector, pStyleVal, pPrDirect, pPr, rPr,
							rPrParagraphMark, document, foBlockElement, foListBlock, listInd, state, settings);

					if (log.isDebugEnabled()) {
						log.debug("bare list result: " + XmlUtils.w3CDomNodeToString(foListBlock) );
					}
				}

			} else /* its not a list item */ {
				document.appendChild(foBlockElement);
			}
			
						/* Now apply pPr (whether its a list or not) */				
			if (pPr!=null) {
				// Ignore paragraph borders once inside the container
				boolean ignoreBorders = !sdt;
				createFoAttributes(wmlPackage, pPr, ((Element)foBlockElement), indentHandledByNumbering, ignoreBorders );
				// a borders wrapper: its paragraphs' w:between border, which WordLayoutFixups.betweenBorders draws
				// above each paragraph but the first (17.3.8)
				if (sdt && WordLayoutFixups.isEnabled()) {
					WordLayoutFixups.hintBetweenBorder(pPr, (Element) foBlockElement);
				}
			}
						// Hints for WordLayoutFixups (removed there, so FOP never sees them): the
			// paragraph style, and whether w:contextualSpacing applies, which needs the
			// neighbours.  Plain attribute names: a namespaced attribute loses its
			// declaration when Xalan copies the fragment in the XSLT pathway.  @since 17.0.5
			// (not on a borders/shading container: its paragraphs carry their own, and
			// a hint on the wrapper would make it look like a paragraph of the default
			// style next to its neighbours)
			if (WordLayoutFixups.isEnabled() && !sdt) {
				// the document's own style, where a table paragraph carries a synthetic one
				// (HTML and the XSLT pathway): STYLEREF and contextual spacing compare it
				// (until 17.3.1 a heading in a table cell was invisible to STYLEREF: CR-030 D7)
				String hintStyle = sourceStyleOf(wmlPackage, pStyleVal);
				foBlockElement.setAttribute(WordLayoutFixups.HINT_PSTYLE, hintStyle==null ? "" : hintStyle);
				hintContextualStyle(wmlPackage, hintStyle, (Element) foBlockElement);
				if (pPr!=null && pPr.getContextualSpacing()!=null && pPr.getContextualSpacing().isVal()) {
					foBlockElement.setAttribute(WordLayoutFixups.HINT_CONTEXTUAL, "1");
				}
				if (pPr!=null && pPr.getSpacing()!=null
						&& (Boolean.TRUE.equals(pPr.getSpacing().isBeforeAutospacing()) || Boolean.TRUE.equals(pPr.getSpacing().isAfterAutospacing()))) {
					foBlockElement.setAttribute(WordLayoutFixups.HINT_AUTOSPACING,
							(Boolean.TRUE.equals(pPr.getSpacing().isBeforeAutospacing()) ? "b" : "") + (Boolean.TRUE.equals(pPr.getSpacing().isAfterAutospacing()) ? "a" : ""));
				}
				if (foListBlock!=null) {
					foBlockElement.setAttribute(WordLayoutFixups.HINT_LIST, "1");
					// which list: automatic spacing goes between two items of one list only (17.3.9)
					boolean mac = org.docx4j.convert.out.fo.comments.CommentMarkup.target(
							settings instanceof org.docx4j.convert.out.FOSettings ? (org.docx4j.convert.out.FOSettings) settings : null)
							== org.docx4j.convert.out.fo.comments.MarkupGeometry.Target.MAC;
					String listId = listKey(wmlPackage, numIdVal(pPr), mac);
					if (listId != null) foBlockElement.setAttribute(WordLayoutFixups.HINT_LIST_ID, listId);
				}
				// a w:pageBreakBefore the paragraph states itself, as against one its style
				// gives it: a w:br w:type="page" at the head of the paragraph reaches here in
				// that form (the PageBreak preprocess), and listItemPageBreaks tells the two
				// apart by it (§3.3).  @since 17.2.0
				if (pPrDirect!=null && pPrDirect.getPageBreakBefore()!=null
						&& pPrDirect.getPageBreakBefore().isVal()) {
					foBlockElement.setAttribute(WordLayoutFixups.HINT_BREAK_DIRECT, "1");
				}
			}

			// automatic hyphenation, from w:settings/w:autoHyphenation and the
			// paragraph's w:suppressAutoHyphens.  @since 17.1.0
			applyHyphenation(wmlPackage, pPr, foBlockElement);

			// w:pPr/w:framePr: a positioned text frame (§9.5).  WordLayoutFixups reads
			// this and lifts the paragraph out of the flow.  The *effective* w:framePr:
			// a style which carries a frame does put every paragraph of that style into
			// one, and the attributes inherit singly (a paragraph stating only w:w keeps
			// its style's anchors and x/y), which is what the corpus letterhead needs.
			// Not on a borders/shading container: Containerization builds it from the
			// *first* paragraph's pPr, so the frame hint landed on both the wrapper and
			// the paragraph inside it - the wrapper was positioned, then the paragraph
			// was positioned again inside it (a container nested in a copy of itself),
			// dragging the container's other, unframed, paragraphs to the frame's x.
			// @since 17.1.0
			if (!sdt) applyFrameHint(foBlockElement, pPr);

			// the tab stops this paragraph's tabs are laid out against (only where it
			// has one: the line manager needs them, nothing else does).  @since 17.0.5
			if (realTabs() && containsTabLeader(childResults)) {
				applyTabStopHints(foBlockElement, pPr, listInd[0],
						wmlPackage==null ? null : wmlPackage.getMainDocumentPart().getDocumentSettingsPart());
			}

			// a table-of-contents entry's stretching leader ends on the entry's own right
			// dot stop, not on the paragraph's right indent (§4.4); the stop's position
			// goes on the block and WordLayoutFixups, which has the page masters, turns
			// it into an end-indent
			applyTocStopHint(foBlockElement, pPr);
			
			/* Now apply rPr */				
			if (rPr!=null) {
				
				if (foListBlock==null) {
					createFoAttributes(wmlPackage, rPr, ((Element)foBlockElement) );
				} else {
					createFoAttributes(wmlPackage, rPr, ((Element)foListBlock) );					
				}
	        }

			if (log.isDebugEnabled()) {
				log.debug("after createFoAttributes: " + XmlUtils.w3CDomNodeToString(foBlockElement) );
			}
			
			// Our fo:block wraps whatever result tree fragment
			// our style sheet produced when it applied-templates
			// to the child nodes
			Node n = childResults;

			// Handle empty case - want the block to be preserved!
			// (an inline label is content of its own: the paragraph mark's placeholder
			//  would overwrite it, @since 17.1.0)
			// (a paragraph holding nothing but a tracked change's markers, an inserted empty paragraph's, is as empty as
			//  it was: its block is the empty paragraph's, the markers in front of the mark's space; CR-100 phase 7)
			boolean markersOnly = org.docx4j.convert.out.fo.comments.ChangeBars.holdsOnlyMarkers(n);
			if ((n.getChildNodes().getLength()==0 || markersOnly) && !foBlockElement.hasChildNodes()) {
				
				((Element)foBlockElement).setAttribute( "white-space-treatment", "preserve");
				
				/* The space we're about to put in the block is the block's own content,
				 * and what it represents is the paragraph mark, so it is one of the few
				 * places where the paragraph mark's rPr is the right thing to format
				 * with.  Without a font, it would be measured in the renderer's default
				 * font, and the height of an empty paragraph would be wrong.
				 * @since 17.0.3 */
				String fontFamily = resolveFontFamily(wmlPackage, runFontSelector, pPr,
						markDrawn, " ");
				if (fontFamily.length()>0) {
					((Element)foBlockElement).setAttribute("font-family", fontFamily);
				}
				
				foBlockElement.setTextContent(" ");
				// the room its mark's shadow, glow or reflection takes (CR-083 phase 5; wb81-23)
				TextEffectsFo.markEmpty(wmlPackage, rPrParagraphMark!=null ? rPrParagraphMark : rPr, (Element) foBlockElement);
				applyEmptyParagraphLineHeight(foBlockElement, fontFamily, pPr,
						markDrawn,
						runFontSelector==null ? null : runFontSelector.lineMetricsFontName(markDrawn));
				if (markersOnly) org.docx4j.convert.out.fo.comments.ChangeBars.copyMarkers(n, (Element) foBlockElement);
			} else {
			
	            /* Word renders every space in a run of spaces (documents use them to
	             * line things up, especially after tabs); XSL-FO collapses a run to one
	             * unless white-space-collapse is false, so a line could come out ~21pt
	             * short.  FOP reads the property from the nearest ancestor fo:block
	             * (XMLWhiteSpaceHandler takes it from currentBlock), so it has to go
	             * here and not on the fo:inline holding the spaces.
	             *
	             * white-space-treatment must stay at its default
	             * (ignore-if-surrounding-linefeed).  That is what makes this safe, and
	             * it is also what Word does: with the default, FOP's
	             * LineLayoutManager.addInlineArea drops glue at the start and end of
	             * every line, so a run of spaces at a line end hangs there and the next
	             * line starts flush - no indent after a wrapped line, which is what
	             * white-space-treatment="preserve" used to cause here (issue 369, and
	             * https://stackoverflow.com/questions/57475550).  Measured with FOP
	             * 2.11: TextLayoutManager.processWhitespace turns a run of n spaces into
	             * one glue of n space widths, so the run is atomic - it cannot be broken
	             * in the middle, and it is discarded whole at a line boundary.
	             *
	             * See also https://www.docx4java.org/forums/docx-java-f6/export-fo-preserve-whitespaces-t2762.html
	             * and https://www.docx4java.org/forums/pdf-output-f27/converting-docx-to-pdf-not-preserving-whitespace-t2752.html
	             * @since 17.0.5 */
	            ((Element)foBlockElement).setAttribute( "white-space-collapse", "false");

	            /* Turning collapsing off is not enough for whitespace at the very start of
	             * the paragraph's content, or at the start of the text after a w:br: the
	             * XSL-FO default white-space-treatment is ignore-if-surrounding-linefeed,
	             * and FOP's XMLWhiteSpaceHandler treats the start of a block, and the
	             * position after a nested block, as "after a linefeed", so it deletes
	             * those characters outright.  Word paints them.  Measured: a run whose
	             * w:t is xml:space="preserve" with eighteen leading spaces at 13pt Times
	             * New Roman starts 58.8pt left of Word's line, and five leading spaces in
	             * a right-aligned cell cost 19.96pt, the line being right-aligned on text
	             * that no longer holds them.
	             *
	             * white-space-treatment="preserve" on the block would do it, but it also
	             * keeps the space that falls at a *line-break opportunity*, so every
	             * wrapped line starts one space to the right of Word's (and on a
	             * justified line that space is stretched too).  Measured on a document
	             * whose first body paragraph is justified and begins with ten literal
	             * spaces: Word's continuation lines all start at x=113.3, ours at 119.0 /
	             * 117.0 / 117.9 / 120.0 - a spread of up to 4.6pt, on 92 of its 142
	             * matched runs of lines, and on six documents of a 103-document corpus.
	             * Isolated on a probe: preserve buys the ten leading spaces (x0 144.7
	             * against Word's 146.9, the default's 113.3) and costs one space,
	             * 2.8-3.0pt, at every wrap.
	             *
	             * So the property is written here, and
	             * WordLayoutFixups.leadingWhitespaceLeader then replaces the whitespace
	             * itself with an fo:leader of exactly its width - which is what a leading
	             * tab already is - and takes the property off again.  It runs there
	             * because the block's font-family is not settled until this method
	             * returns.  Where the width cannot be measured the property stands.
	             * @since 17.1.0 */
	//				log.info("Node we are importing: " + n.getClass().getName() );
	//				foBlockElement.appendChild(
	//						document.importNode(n, true) );
				/*
				 * Node we'd like to import is of type org.apache.xml.dtm.ref.DTMNodeProxy
				 * which causes
				 * org.w3c.dom.DOMException: NOT_SUPPORTED_ERR: The implementation does not support the requested type of object or operation.
				 * 
				 * See http://osdir.com/ml/text.xml.xerces-j.devel/2004-04/msg00066.html
				 * 
				 * So instead of importNode, use 
				 */
	            XmlUtils.treeCopy( n,  foBlockElement );
	            if (startsWithWhitespace(foBlockElement)) {
	            	((Element)foBlockElement).setAttribute( "white-space-treatment", "preserve");
	            }
	            // a paragraph of spaces only, or of line breaks only: its line is the paragraph mark's (17.3.9)
	            boolean blank = WordLayoutFixups.isEnabled() && holdsOnlyBlanks((Element) foBlockElement);
	            if (blank) markLineAfterTrailingBreak((Element) foBlockElement);
	            if (blank || !applyBlockLineHeight(foBlockElement, pPr)) {
	            	// no run text to size the lines from (a paragraph holding only a
	            	// picture): the paragraph's own font, as for an empty paragraph, so
	            	// the line manager still applies Word's rules (the picture's line
	            	// then has the picture's height and no descent)
					String fontFamily = resolveFontFamily(wmlPackage, runFontSelector, pPr,
							markDrawn, " ");
					if (fontFamily.length()>0) {
						((Element)foBlockElement).setAttribute("font-family", fontFamily);
					}
					applyEmptyParagraphLineHeight(foBlockElement, fontFamily, pPr,
							markDrawn,
							runFontSelector==null ? null : runFontSelector.lineMetricsFontName(markDrawn));
					if (blank) lineOfLeadingBreak((Element) foBlockElement);
	            }
			}
			// FOP doesn't support "ignore-if-surrounding-linefeed", and "pre" is no good, since wrapping does not happen
			// (so paragraph continues right over edge of page)
			//((Element)foBlockElement).setAttribute( "white-space", "ignore");
			
			DocumentFragment docfrag = document.createDocumentFragment();
			docfrag.appendChild(document.getDocumentElement());

			return docfrag;
						
		} catch (Exception e) {
			//log.error(e.getLocalizedMessage(), e);
			log.error(e.getMessage(), e);
		}
        return null;
	}

	/**
	 * Whether a paragraph's block holds nothing but spaces, or nothing but line breaks (and the no-break
	 * spaces written for the empty lines round them, and spaces): no other text, picture, tab, field or
	 * break of another kind.
	 *
	 * <p><b>Word sizes such a paragraph's line by its paragraph mark, not by the runs holding the spaces.</b>
	 * Measured (round tier2, Word 365 for Windows, Word for Mac within 0.25pt): a Normal paragraph (Aptos 12,
	 * 1.16 lines) of five spaces in a 24pt run, its mark 12pt, between two 12pt paragraphs, puts their
	 * baselines 33.87 apart (t2b03: 108.26 and 142.13), and with the spaces in an 8pt run exactly the same
	 * (t2b04): the 12pt mark's 16.97 line, where the block took the size of the run holding most of its text
	 * and gave 50.90 and 28.28.  Corpus 3115 opens with one such paragraph, a 22pt space on an 11pt mark, its
	 * space drawn 10.4 below the top margin.  And a paragraph holding only a break in a 24pt run (t2b05) is a
	 * 24pt line, the break's, and a 12pt one, the mark's: 108.26 to 176.21 = 67.95, where docx4j drew two 24pt
	 * lines (84.84).  The line a break is alone on is its run's (the no-break space written before a
	 * paragraph's leading break, WordLayoutFixups.breakOnlyLineHeights for one between two breaks).</p>
	 *
	 * <p>A no-break space counts as blank only beside line breaks, where it is one written for them; one a
	 * document holds in a paragraph of its own is not measured.</p>
	 *
	 * @since 17.3.9
	 */
	static boolean holdsOnlyBlanks(Element block) {
		int[] seen = new int[3]; // spaces, no-break spaces, line breaks
		if (!onlyBlanks(block, seen)) return false;
		if (seen[1] > 0 && seen[2] == 0) return false;
		return seen[0] + seen[2] > 0;
	}

	private static boolean onlyBlanks(Element el, int[] seen) {
		NodeList children = el.getChildNodes();
		for (int i=0; i<children.getLength(); i++) {
			Node c = children.item(i);
			if (c.getNodeType()==Node.TEXT_NODE || c.getNodeType()==Node.CDATA_SECTION_NODE) {
				String t = c.getNodeValue();
				for (int k=0; t!=null && k<t.length(); k++) {
					char ch = t.charAt(k);
					if (ch==' ') seen[0]++;
					else if (ch=='\u00A0') seen[1]++;
					else if (ch!='\n' && ch!='\r' && ch!='\t') return false; // those: formatting white space, a break's linefeed
				}
				continue;
			}
			if (!(c instanceof Element)) continue;
			Element child = (Element)c;
			String localName = child.getLocalName();
			if (isLineBreakBlock(child)) {
				if (child.hasAttribute(WordLayoutFixups.HINT_COLUMN_BREAK)) return false;
				seen[2]++;
				continue;
			}
			if ("inline".equals(localName) || "wrapper".equals(localName) || "bidi-override".equals(localName)) {
				if (!onlyBlanks(child, seen)) return false;
				continue;
			}
			return false;
		}
		return true;
	}

	/** A text-wrapping break as BrWriter, the visitor and the stylesheet write it. */
	private static boolean isLineBreakBlock(Element el) {
		return "block".equals(el.getLocalName()) && "preserve".equals(el.getAttribute("linefeed-treatment"))
				&& !el.hasAttribute("break-before");
	}

	/**
	 * In a paragraph of line breaks only ({@link #holdsOnlyBlanks}), the empty line after the last break is
	 * the paragraph mark's: the no-break space written for it in the break's run is moved out of the run, to
	 * the block, which takes the mark's font, size and line height (t2b05, see there).
	 * @since 17.3.9
	 */
	static void markLineAfterTrailingBreak(Element block) {
		List<Node> leaves = new ArrayList<Node>();
		blankLeaves(block, leaves);
		int n = leaves.size();
		if (n < 2 || leaves.get(n-1).getNodeType()!=Node.TEXT_NODE || !"\u00A0".equals(leaves.get(n-1).getNodeValue())
				|| !(leaves.get(n-2) instanceof Element)) return;
		Node nbsp = leaves.get(n-1);
		Node parent = nbsp.getParentNode();
		if (parent == block) return;
		parent.removeChild(nbsp);
		while (parent != block && !parent.hasChildNodes() && !((Element)parent).hasAttribute("id")) {
			Node up = parent.getParentNode();
			up.removeChild(parent);
			parent = up;
		}
		block.appendChild(nbsp);
	}

	/**
	 * In a paragraph of line breaks only ({@link #holdsOnlyBlanks}), the line its first break ends is that
	 * break's own: the break's block gives up its 0pt line-height and makes the line, which
	 * WordLayoutFixups.breakOnlyLineHeights sizes by the break's run.  The no-break space written before the
	 * break for that line goes where the run's size is not the block's (now the paragraph mark's): a space,
	 * breaking or not, does not make its line any taller than the block's, so the 24pt line of t2b05 came out
	 * a 12pt one.  Where the sizes agree the no-break space's line is the right one and stays; where none was
	 * written (the stylesheet writes none for a paragraph holding nothing but the break) the line was missing.
	 * @since 17.3.9
	 */
	static void lineOfLeadingBreak(Element block) {
		List<Node> leaves = new ArrayList<Node>();
		blankLeaves(block, leaves);
		int i = 0;
		while (i < leaves.size() && !(leaves.get(i) instanceof Element)) i++;
		if (i == leaves.size() || i > 1) return;
		Element br = (Element) leaves.get(i);
		if (!"0pt".equals(br.getAttribute("line-height"))) return;
		if (i == 1) {
			Node nbsp = leaves.get(0);
			if (!"\u00A0".equals(nbsp.getNodeValue())) return;
			String runSize = inheritedAttribute((Element) nbsp.getParentNode(), "font-size"), markSize = block.getAttribute("font-size");
			if (!runSize.endsWith("pt") || !markSize.endsWith("pt")) return;
			try {
				if (Math.abs(Double.parseDouble(runSize.substring(0, runSize.length()-2))
						- Double.parseDouble(markSize.substring(0, markSize.length()-2))) < 0.01) return;
			} catch (NumberFormatException e) {
				return;
			}
			Node parent = nbsp.getParentNode();
			parent.removeChild(nbsp);
			while (parent != block && !parent.hasChildNodes() && !((Element)parent).hasAttribute("id")) {
				Node up = parent.getParentNode();
				up.removeChild(parent);
				parent = up;
			}
		}
		br.removeAttribute("line-height");
	}

	/** Text nodes holding a space or a no-break space, and line breaks, in document order. */
	private static void blankLeaves(Element el, List<Node> leaves) {
		NodeList children = el.getChildNodes();
		for (int i=0; i<children.getLength(); i++) {
			Node c = children.item(i);
			if (c.getNodeType()==Node.TEXT_NODE) {
				String t = c.getNodeValue();
				if (t!=null && (t.indexOf(' ')>=0 || t.indexOf('\u00A0')>=0)) leaves.add(c);
			} else if (c instanceof Element) {
				if (isLineBreakBlock((Element)c)) leaves.add(c);
				else blankLeaves((Element)c, leaves);
			}
		}
	}

	/**
	 * {@code w:pPr/w:framePr} (ECMA-376 17.3.1.11): the paragraph is a text frame, which
	 * Word takes out of the flow and puts at {@code w:x} / {@code w:y} against
	 * {@code w:hAnchor} / {@code w:vAnchor} in a box {@code w:w} wide.  The properties
	 * are stamped on the block for {@link WordLayoutFixups#positionFrames}, which is
	 * where the page geometry (and the paragraph's neighbours, since consecutive
	 * paragraphs carrying the same {@code w:framePr} are one frame) can be seen.
	 *
	 * <p>The value is {@code hAnchor:vAnchor:x:y:xAlign:yAlign:w:h:hRule:wrap:dropCap},
	 * lengths in twips, an empty field where the attribute is absent.  Written for both
	 * pathways, since both build their paragraph blocks here.</p>
	 *
	 * @since 17.1.0
	 */
	protected static void applyFrameHint(Element foBlockElement, PPr pPr) {
		if (!WordLayoutFixups.isEnabled()) return;
		if (pPr == null || pPr.getFramePr() == null) return;
		org.docx4j.wml.CTFramePr f = pPr.getFramePr();
		StringBuilder sb = new StringBuilder();
		sb.append(f.getHAnchor() == null ? "" : f.getHAnchor().value()).append(':');
		sb.append(f.getVAnchor() == null ? "" : f.getVAnchor().value()).append(':');
		sb.append(f.getX() == null ? "" : f.getX().toString()).append(':');
		sb.append(f.getY() == null ? "" : f.getY().toString()).append(':');
		sb.append(f.getXAlign() == null ? "" : f.getXAlign().value()).append(':');
		sb.append(f.getYAlign() == null ? "" : f.getYAlign().value()).append(':');
		sb.append(f.getW() == null ? "" : f.getW().toString()).append(':');
		sb.append(f.getH() == null ? "" : f.getH().toString()).append(':');
		sb.append(f.getHRule() == null ? "" : f.getHRule().value()).append(':');
		sb.append(f.getWrap() == null ? "" : f.getWrap().value()).append(':');
		sb.append(f.getDropCap() == null ? "" : f.getDropCap().value()).append(':');
		// w:hSpace / w:vSpace, the gaps the text keeps from the frame, and w:lines, the
		// number of lines a drop cap spans (§9.5's float route).  @since 17.1.0
		sb.append(f.getHSpace() == null ? "" : f.getHSpace().toString()).append(':');
		sb.append(f.getVSpace() == null ? "" : f.getVSpace().toString()).append(':');
		sb.append(f.getLines() == null ? "" : f.getLines().toString());
		foBlockElement.setAttribute(WordLayoutFixups.HINT_FRAME, sb.toString());
	}

		/**
	 * Give the block the font and line-height of the run that owns most of the
	 * paragraph's text.
	 *
	 * Why the block: measured with FOP 2.11 (CR-001 harness), a line's height is
	 * the union of the block's nominal line rectangle (the block's font plus its
	 * line-height) and the bare glyph boxes of the inlines; the line-height on an
	 * fo:inline is ignored for line stacking.  So a block whose font differs from
	 * its runs' adds a per-line error (0.7pt for 11pt default vs 12pt Liberation
	 * Serif) however good the inline values are, while a block in the run's font
	 * with Word's line-height reproduces Word's pitch exactly (13.80pt at 12pt).
	 *
	 * RunFontSelector puts font-family, font-size and the Word line-height (from
	 * the physical font's metrics, the run size and the paragraph's w:spacing) on
	 * every span it creates; this picks the combination carrying the most
	 * characters, which is the whole paragraph in the common uniform case.  A
	 * larger run inside such a paragraph still enlarges its own line through its
	 * glyph box (as in Word, though by its ascent+descent rather than Word's full
	 * line height for that size); a smaller run does not shrink anything.
	 *
	 * @since 17.0.5
	 */
	/** @return whether a run font was found to size the block's lines from */
	protected static boolean applyBlockLineHeight(Element foBlockElement, PPr pPr) {
		// insertion order, so that a tie is broken by document order and not by the hash
		// of the family name (measured 2026-09-30: a paragraph holding one space, whose
		// paragraph mark is a larger font, took the run's line or the mark's according to
		// whether the run's family carried a "+noliga" suffix; Word takes the run's)
		java.util.Map<String, long[]> weights = new java.util.LinkedHashMap<>(); // key -> {chars}
		java.util.Map<String, String[]> attrs = new java.util.HashMap<>();
		collectRunFonts(foBlockElement, weights, attrs);
		String best = null;
		long bestWeight = -1;
		for (java.util.Map.Entry<String, long[]> e : weights.entrySet()) {
			if (e.getValue()[0] > bestWeight) {
				bestWeight = e.getValue()[0];
				best = e.getKey();
			}
		}
		if (best==null) return false;
		String[] a = attrs.get(best);
		if (a[0]!=null && a[0].length()>0) foBlockElement.setAttribute("font-family", a[0]);
		if (a[1]!=null && a[1].length()>0) {
			/* Since CR-015 phase 2 the visitor pathway resolves every run, w:rPr or not, so
			 * its inlines carry their own font-size and the pin below is a no-op for them
			 * (ParagraphMarkRunSizeTest passes without it under FLAG_NONE; the corpora are
			 * unchanged without it).  The XSLT pathway still emits no fo:inline for a run
			 * without a w:rPr, so for it the pin is what keeps such runs at the style
			 * chain's size; it stays for that pathway. */
			pinInheritedFontSize(foBlockElement, a[1]);
			foBlockElement.setAttribute("font-size", a[1]);
		}
		foBlockElement.setAttribute("line-height", a[2]);
		applyLineBoxHints(foBlockElement, a[0], a[1], a[2], pPr, a[3]);
		return true;
	}

	/**
	 * Word's text box and baseline for the block's lines, as hints for
	 * WordLayoutFixups (which passes them to org.docx4j.fop.wordlayout's line manager
	 * when Word layout is on, or drops them): for "auto" spacing the box is the font's
	 * single-spacing pitch and the extra leading goes below it, where Word drops it
	 * at a page bottom; the baseline sits at ascent + external leading.  Exact and
	 * atLeast spacing keep the whole line as the box, with Word's baseline in it.
	 * Measured against Word 365 (CR-001 §6.3, §6.9).  The physical font is the
	 * document's where it embeds one of that name ({@link ConversionFonts}, 17.3.9);
	 * until then a paragraph set in such a font got no hints unless Word's metrics
	 * table knew the document font.
	 *
	 * @since 17.0.5
	 */
	static void applyLineBoxHints(Element foBlockElement, String physicalFontFamily, String fontSize,
			String lineHeight, PPr pPr) {
		applyLineBoxHints(foBlockElement, physicalFontFamily, fontSize, lineHeight, pPr, null);
	}

	/** @param documentFont the font the docx asks for (its Word metrics, when known, size the box) */
	static void applyLineBoxHints(Element foBlockElement, String physicalFontFamily, String fontSize,
			String lineHeight, PPr pPr, String documentFont) {
		if (!WordLayoutFixups.isEnabled()) return;
		if (physicalFontFamily==null || physicalFontFamily.length()==0 || fontSize==null || !fontSize.endsWith("pt")
				|| lineHeight==null || !lineHeight.endsWith("pt")) return;
		org.docx4j.fonts.PhysicalFont pf = ConversionFonts.physicalFontNamed(physicalFontFamily);
		org.docx4j.fonts.WordLineMetrics.Metrics m = org.docx4j.fonts.WordLineMetrics.get(documentFont, pf);
		if (m==null || m.fallback) return;
		double sizePt, lhPt;
		try {
			sizePt = Double.parseDouble(fontSize.substring(0, fontSize.length()-2));
			lhPt = Double.parseDouble(lineHeight.substring(0, lineHeight.length()-2));
		} catch (NumberFormatException e) {
			return;
		}
		org.docx4j.wml.PPrBase.Spacing spacing = pPr==null ? null : pPr.getSpacing();
		// on Word's 600 dpi grid, like the line-height the block carries (WordLineMetrics)
		double single = org.docx4j.fonts.WordLineMetrics.singleLineHeightPt(documentFont, pf, sizePt);
		double natural = (m.winAscent + m.externalLeading) * sizePt;
		// (m already carries the document font's metrics when the table knows it)
		org.docx4j.wml.STLineSpacingRule rule = (spacing==null || spacing.getLine()==null) ? org.docx4j.wml.STLineSpacingRule.AUTO
				: (spacing.getLineRule()==null ? org.docx4j.wml.STLineSpacingRule.AUTO : spacing.getLineRule());
		double box, baseline;
		String ruleName;
		switch (rule) {
		case EXACT:
			// the line is the given height and Word sets the baseline 0.80 of the way down it,
			// whatever the face and the text's size (round exactgrid, 2026-12-14: Aptos, Calibri,
			// Times New Roman, Arial, Cambria, Courier New, Georgia and Segoe UI, text 8 to 24pt on
			// exact lines of 12 to 36pt, a line shorter than its text and a line of mixed sizes
			// alike).  The face's usWinAscent:usWinDescent, taken until 17.3.9, agreed only where
			// the face's ratio is near 0.80 (Liberation Serif 0.81, where it was fitted); Aptos was
			// 0.4 to 1.1pt high, Courier New up to 2.4.
			box = lhPt;
			baseline = lhPt * 0.8;
			ruleName = "exact";
			break;
		case AT_LEAST:
			// the natural line; the line manager puts any shortfall against the
			// block's line-height above the text
			box = single;
			baseline = natural;
			ruleName = "atLeast";
			break;
		default:
			// the natural line; the block's line-height / box is the multiple, whose
			// extra goes below the text as droppable leading.  Multiples below 1
			// shrink the box, off the top.
			box = Math.min(single, lhPt);
			baseline = lhPt < single ? Math.max(0, natural - (single - lhPt)) : natural;
			ruleName = "auto";
		}
		foBlockElement.setAttribute(WordLayoutFixups.HINT_LINE_BOX, org.docx4j.fonts.WordLineMetrics.format(box));
		foBlockElement.setAttribute(WordLayoutFixups.HINT_BASELINE, org.docx4j.fonts.WordLineMetrics.format(baseline));
		foBlockElement.setAttribute(WordLayoutFixups.HINT_LINE_RULE, ruleName);
		/* The paragraph's own multiple (pPr is the effective one), so that the line manager
		 * need not recover it as line-height / box: that ratio is the multiple only where
		 * both came from one run at one size, and a block sized from a sub/superscript run
		 * (line-height at the run's declared size, box at the 65% it is drawn at) gave 1.77
		 * for a 1.15 paragraph, and every line of the paragraph took it (bench convert_1000
		 * 9082a99ee8, c5b63f5273).  Word sizes each line from the tallest run on it (CR-001
		 * line-mixed); the multiple is the paragraph's.  @since 17.3.9 */
		/* Not below 1: such a block's line-height is its box already (box = min(single, lhPt) above),
		 * so the multiple is applied to nothing, and a renderer taking 0.9 as stated made every line
		 * 11% tall (fork r135 on real 536, 1 page to 2).  Stated as 1.  (fop/CR-083 reading, 2026-12-13) */
		if ("auto".equals(ruleName)) {
			double multiple = (spacing==null || spacing.getLine()==null) ? 1.0 : Math.max(1.0, spacing.getLine().doubleValue() / 240.0);
			foBlockElement.setAttribute(WordLayoutFixups.HINT_LINE_MULTIPLE,
					new java.math.BigDecimal(multiple).setScale(6, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString());
		} else {
			foBlockElement.removeAttribute(WordLayoutFixups.HINT_LINE_MULTIPLE);
		}
		if ("auto".equals(ruleName) && natural - baseline > 0.001) {
			foBlockElement.setAttribute(WordLayoutFixups.HINT_AUTO_CUT, org.docx4j.fonts.WordLineMetrics.format(natural - baseline));
		} else {
			foBlockElement.removeAttribute(WordLayoutFixups.HINT_AUTO_CUT);
		}
	}

	/**
	 * Keep the size the block's own children were measured at, before the block takes
	 * the size of the run that owns most of its text.
	 *
	 * <p>In the XSLT pathway a {@code w:r} with no {@code w:rPr} gets no
	 * {@code font-size} of its own - it is not even wrapped in an {@code fo:inline} - so
	 * it inherits the block's, which is the paragraph's effective size
	 * (docDefaults, then the paragraph style's {@code w:rPr}).  That is right until
	 * {@link #applyBlockLineHeight} replaces the block's size with the dominant run's,
	 * at which point the sizeless runs silently change size with it.  Word does not: a
	 * run takes its size from the style chain, and the paragraph mark's {@code w:rPr}
	 * sizes the mark alone.
	 *
	 * <p>Measured on a corpus header of {@code [image][45 spaces][24pt text]} whose
	 * paragraph mark carries {@code w:sz="48"}: the 45 spaces are 45 x 2.5 = 111.6pt in
	 * Word and were 45 x 5.42 = 244.1pt for us, which wrapped the heading, made the
	 * header two lines on every page and 8 Word pages 10 of ours.
	 *
	 * <p>The visitor pathway no longer depends on this: since 17.2.0 it resolves every
	 * run, {@code w:rPr} or not, so its inlines carry their own size (CR-015 phase 2b,
	 * evaluated on the corpora).  The pin stays for the XSLT pathway; see the call.</p>
	 *
	 * @since 17.1.0
	 */
	private static void pinInheritedFontSize(Element foBlockElement, String newSize) {
		String old = foBlockElement.getAttribute("font-size");
		if (old==null || old.length()==0 || old.equals(newSize)) return;
		NodeList children = foBlockElement.getChildNodes();
		for (int i=0; i<children.getLength(); i++) {
			Node c = children.item(i);
			if (!(c instanceof Element)) continue;
			Element el = (Element)c;
			String localName = el.getLocalName();
			// a nested block is its own reference area; its own rules gave it a size
			if ("block".equals(localName) || "table".equals(localName)
					|| "block-container".equals(localName) || "list-block".equals(localName)
					|| "footnote".equals(localName)) continue;
			// only text needs a size.  A bookmark anchor is an empty fo:inline, and giving
			// one a size of its own makes FOP build an empty inline area that size and take
			// the line's height from it: measured, three corpus documents fell from 1.000
			// when their <inline id="..."/> anchors were pinned
			String text = el.getTextContent();
			if (text==null || text.length()==0) continue;
			String own = el.getAttribute("font-size");
			if (own==null || own.length()==0) el.setAttribute("font-size", old);
		}
	}

	/** Accumulate, per (font-family, font-size, line-height) of the spans carrying a
	 *  line-height, the number of characters they hold; not descending into nested blocks. */
	private static void collectRunFonts(Node node, java.util.Map<String, long[]> weights, java.util.Map<String, String[]> attrs) {
		NodeList children = node.getChildNodes();
		for (int i=0; i<children.getLength(); i++) {
			Node c = children.item(i);
			if (!(c instanceof Element)) continue;
			Element el = (Element)c;
			String localName = el.getLocalName();
			// nested blocks, tables, footnotes: their lines are their own
			if ("block".equals(localName) || "table".equals(localName)
					|| "block-container".equals(localName) || "list-block".equals(localName)
					|| "footnote".equals(localName)) continue;
			String lh = el.getAttribute("line-height");
			if (lh!=null && lh.endsWith("pt")) {
				String family = el.getAttribute("font-family");
				String size = inheritedAttribute(el, "font-size");
				String docFont = el.getAttribute(org.docx4j.fonts.RunFontSelector.HINT_FONT);
				String key = family + "|" + size + "|" + lh + "|" + docFont;
				// the characters this inline draws itself - not those of a nested inline with
				// a line-height of its own, which is counted on its own visit.  Since CR-016
				// phase 2 a run's span holds every character sharing a document font, with
				// the stretches the coverage pass substituted for nested inside it, so
				// getTextContent() credited the span's font with the Greek its P052 inlines
				// draw and the block took the wrong face (measured: the corpus's Greek
				// document, 68 pages -> 69).
				// text outweighs an empty inline (the paragraph mark's, a bookmark's): a run
				// of one character and the mark's empty inline must not tie
				long chars = ownTextLength(el);
				weights.computeIfAbsent(key, k -> new long[1])[0] += chars > 0 ? 1 + chars : 1;
				attrs.putIfAbsent(key, new String[] { family, size, lh, docFont.length()==0 ? null : docFont });
			}
			collectRunFonts(el, weights, attrs);
		}
	}

	/** The length of the text an element draws in its own font: its text nodes, and those
	 *  of nested elements which carry no line-height (so no font choice) of their own. */
	private static long ownTextLength(Element el) {
		long n = 0;
		NodeList children = el.getChildNodes();
		for (int i=0; i<children.getLength(); i++) {
			Node c = children.item(i);
			if (c.getNodeType()==Node.TEXT_NODE) {
				n += c.getNodeValue()==null ? 0 : c.getNodeValue().length();
			} else if (c instanceof Element) {
				String lh = ((Element)c).getAttribute("line-height");
				if (lh==null || !lh.endsWith("pt")) n += ownTextLength((Element)c);
			}
		}
		return n;
	}

	/** The attribute on this element or its nearest ancestor within the fragment (font-size
	 *  sits on the run's fo:inline, the font-family/line-height on the span inside it). */
	private static String inheritedAttribute(Element el, String name) {
		Node n = el;
		while (n instanceof Element) {
			String v = ((Element)n).getAttribute(name);
			if (v!=null && v.length()>0) return v;
			n = n.getParentNode();
		}
		return "";
	}

	/**
	 * An empty paragraph is as tall as its paragraph mark: the mark's font and
	 * size under the paragraph's w:spacing.
	 *
	 * @since 17.0.5
	 */
	/** Word's footnote separator is a rule 2in long. */
	public static final double FOOTNOTE_SEPARATOR_LENGTH_PT = 144;
	/** ... 0.6pt thick (measured from Word 365 PDF output) ... */
	public static final double FOOTNOTE_SEPARATOR_THICKNESS_PT = 0.6;

	/**
	 * The content of the xsl-footnote-separator static-content, as Word draws
	 * it: the separator note is a paragraph in the document's default font whose
	 * line holds a 2in rule, vertically centred in that line (measured: rule
	 * top at 6.5pt of a 13.44pt Carlito 11pt line).  A block-container as tall
	 * as that line, holding a 2in-wide block-container whose bottom border is
	 * the rule.
	 *
	 * @since 17.0.5
	 */
	public static DocumentFragment footnoteSeparator(AbstractWmlConversionContext context) {
		double lineHeightPt = 0;
		try {
			org.docx4j.wml.CTFootnotes footnotes = context.getWmlPackage().getMainDocumentPart()
					.getFootnotesPart().getJaxbElement();
			PPr pPr = null;
			for (org.docx4j.wml.CTFtnEdn note : footnotes.getFootnote()) {
				if (note.getType()==org.docx4j.wml.STFtnEdn.SEPARATOR) {
					for (Object o : note.getContent()) {
						o = XmlUtils.unwrap(o);
						if (o instanceof org.docx4j.wml.P) {
							pPr = ((org.docx4j.wml.P)o).getPPr();
							break;
						}
					}
					break;
				}
			}
			RPr rPr = context.getPropertyResolver().getEffectiveRPr(null, pPr);
			DocumentFragment styled = XsltCommonFunctions.fontSelectorForGeneratedText(context, pPr, rPr, " ");
			String lh = findAttribute(styled, "line-height");
			if (lh!=null && lh.endsWith("pt")) {
				lineHeightPt = Double.parseDouble(lh.substring(0, lh.length()-2));
			} else if (rPr!=null && rPr.getSz()!=null) {
				lineHeightPt = rPr.getSz().getVal().doubleValue()/2 * org.docx4j.fonts.WordLineMetrics.FALLBACK_FACTOR;
			}
		} catch (Exception e) {
			log.warn("Footnote separator line height: " + e.getMessage(), e);
		}
		if (lineHeightPt<=0) lineHeightPt = 13.8;

		Document d = XmlUtils.getNewDocumentBuilder().newDocument();
		DocumentFragment frag = d.createDocumentFragment();
		Element line = d.createElementNS(XSL_FO, "block-container");
		line.setAttribute("height", org.docx4j.fonts.WordLineMetrics.format(lineHeightPt));
		Element rule = d.createElementNS(XSL_FO, "block-container");
		rule.setAttribute("width", org.docx4j.fonts.WordLineMetrics.format(FOOTNOTE_SEPARATOR_LENGTH_PT));
		rule.setAttribute("height", org.docx4j.fonts.WordLineMetrics.format(
				(lineHeightPt - FOOTNOTE_SEPARATOR_THICKNESS_PT)/2));
		rule.setAttribute("border-bottom", org.docx4j.fonts.WordLineMetrics.format(FOOTNOTE_SEPARATOR_THICKNESS_PT)
				+ " solid black");
		rule.appendChild(d.createElementNS(XSL_FO, "block"));
		line.appendChild(rule);
		frag.appendChild(line);
		return frag;
	}

	/** The text of the heading docx4j writes above a section's endnotes. */
	public static final String ENDNOTES_HEADING = "Endnotes";

	/**
	 * Whether the current section ends with the document's endnotes (their heading and the
	 * notes).  Word prints endnotes only where there are some - a part holding nothing but its
	 * separators, continuation separator or continuation notice prints nothing - and, by
	 * default ({@code w:endnotePr/w:pos} docEnd), once, at the end of the document; only
	 * {@code sectEnd} puts them at each section's end.  Until 17.3.1 they were written wherever
	 * an endnotes part existed and at the end of every section: measured on the four corpora,
	 * 10 documents printed an "Endnotes" heading which Word does not (one of them, 6251, at the
	 * end of each of its two sections, its front matter's last page then too full for the
	 * break paragraph after it), and 8695, which has two endnotes and six sections, printed
	 * its heading twice.
	 *
	 * @since 17.3.1
	 */
	public static boolean endnotesHere(AbstractWmlConversionContext context) {
		org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart mdp =
				context.getWmlPackage().getMainDocumentPart();
		if (!mdp.hasEndnotesPart() || mdp.getEndNotesPart().getJaxbElement() == null) return false;
		boolean any = false;
		for (org.docx4j.wml.CTFtnEdn note : mdp.getEndNotesPart().getJaxbElement().getEndnote()) {
			if (note.getType() == null || note.getType() == org.docx4j.wml.STFtnEdn.NORMAL) {
				any = true;
				break;
			}
		}
		if (!any) return false;
		boolean sectEnd = false;
		try {
			org.docx4j.wml.CTSettings settings = mdp.getDocumentSettingsPart() == null ? null
					: mdp.getDocumentSettingsPart().getJaxbElement();
			sectEnd = settings != null && settings.getEndnotePr() != null
					&& settings.getEndnotePr().getPos() != null
					&& settings.getEndnotePr().getPos().getVal() == org.docx4j.wml.STEdnPos.SECT_END;
		} catch (Exception e) {
			log.debug("w:endnotePr: " + e.getMessage());
		}
		if (sectEnd) return true;
		List<ConversionSectionWrapper> sections = context.getSections().getList();
		return sections.isEmpty() || context.getSections().getCurrentSection() == sections.get(sections.size() - 1);
	}

	/**
	 * The heading docx4j writes above a section's endnotes, in the document's default font.
	 *
	 * <p>Word writes no such heading - it has no endnotes story in the page at all, it
	 * lays the notes out itself - so this is docx4j's own text, and there is nothing in
	 * the document to take its formatting from beyond the document defaults.</p>
	 *
	 * <p>It carried {@code font-weight} and {@code font-size} and no {@code font-family}
	 * at all, and neither does {@code fo:root}, so FOP drew it in the initial value of the
	 * property: one of its base-14 fonts, which is not a font FOP embeds. The PDF then
	 * named a font it did not carry - it fails PDF/A, and a reader without Helvetica
	 * substitutes - for the sake of one word. Measured over a 449-document corpus, 13
	 * documents were in this state and nothing else in any of them was wrong
	 * (CR-001, non-embedded fonts).</p>
	 *
	 * <p>Both pathways build the heading here, so the answer is the same in each:
	 * {@code docx2fo.xslt} copies this fragment, and so does
	 * {@code FOExporterVisitorDelegate.appendSectionFooter}.</p>
	 *
	 * @since 17.2.0
	 */
	public static DocumentFragment endnotesHeading(AbstractWmlConversionContext context) {

		String family = null;
		try {
			// the document default run properties: the heading is docx4j's own text
			RPr rPr = context.getPropertyResolver().getEffectiveRPr(null, null);
			DocumentFragment styled = XsltCommonFunctions.fontSelectorForGeneratedText(
					context, (PPr)null, rPr, ENDNOTES_HEADING);
			// the selector registers whatever font it chose, so FOP is told about it
			// even where the document itself never names it (declareFallbackFonts)
			family = findAttribute(styled, "font-family");
		} catch (Exception e) {
			log.warn("Endnotes heading font: " + e.getMessage(), e);
		}

		Document d = XmlUtils.getNewDocumentBuilder().newDocument();
		DocumentFragment frag = d.createDocumentFragment();
		Element heading = d.createElementNS(XSL_FO, "block");
		heading.setAttribute("space-before", "44pt");
		heading.setAttribute("font-weight", "bold");
		heading.setAttribute("font-size", "14pt");
		if (family!=null && family.length()>0) {
			heading.setAttribute("font-family", family);
		}
		heading.setTextContent(ENDNOTES_HEADING);
		frag.appendChild(heading);
		return frag;
	}

	private static final String XSL_FO = "http://www.w3.org/1999/XSL/Format";

	/**
	 * Whether this paragraph's converted content begins - at the start of the block, or
	 * at the start of the text after a nested block (a w:br) - with whitespace that
	 * positions text on the line, and which FOP's default white-space-treatment would
	 * delete.  Out-of-flow children (a positioned fo:block-container, an fo:float) are
	 * skipped: they are not on the block's own line.
	 *
	 * @since 17.1.0
	 */
	static boolean startsWithWhitespace(Node childResults) {
		boolean[] state = new boolean[] { true, false }; // atBoundary, leading whitespace found
		scanLeadingWhitespace(childResults, state);
		return state[1];
	}

	/** @param state [0] true while the next character would be "after a linefeed" for
	 *        FOP; [1] set once whitespace was found in such a position. */
	private static void scanLeadingWhitespace(Node n, boolean[] state) {
		NodeList children = n.getChildNodes();
		for (int i=0; i<children.getLength(); i++) {
			Node child = children.item(i);
			if (child.getNodeType()==Node.TEXT_NODE || child.getNodeType()==Node.CDATA_SECTION_NODE) {
				String v = child.getNodeValue();
				if (v==null || v.isEmpty()) continue;
				if (state[0] && isXmlWhitespace(v.charAt(0))) state[1] = true;
				state[0] = false;
				continue;
			}
			if (!(child instanceof Element)) continue;
			Element el = (Element)child;
			String name = el.getLocalName()!=null ? el.getLocalName() : el.getNodeName();
			if (name.endsWith("block-container") || name.endsWith("float")) {
				continue; // out of the flow, and it leaves us at a boundary
			}
			/* An anchored drawing, which WordLayoutFixups takes out of the line: as out of the flow.  Until 17.3.9 its
			 * graphic counted as the line's first content, so the paragraph's leading spaces after it were dropped:
			 * corpus ndb 559dcf675c's title, ten preserved spaces after its two drawings (44.5pt at 16pt bold), which
			 * Word keeps (the text at 137.1).  */
			if (el.hasAttribute(WordLayoutFixups.HINT_ANCHOR)) {
				continue;
			}
			if (name.endsWith("inline") || name.endsWith("wrapper")
					|| name.endsWith("basic-link") || name.endsWith("bidi-override")) {
				scanLeadingWhitespace(el, state);
				continue;
			}
			if (name.endsWith("block") || name.endsWith("list-block") || name.endsWith("table")) {
				// a nested block (the block a w:br becomes) ends the line sequence, so
				// what follows it is "after a linefeed" again.  Its own content is not
				// examined: it is its own currentBlock for FOP, and measured over the
				// corpus, preserving whitespace inside it costs more than it buys.
				state[0] = true;
				continue;
			}
			state[0] = false; // a leader, an external-graphic, a page-number, ...
		}
	}

	private static boolean isXmlWhitespace(char c) {
		return c==' ' || c=='\t' || c=='\n' || c=='\r';
	}

	private static String findAttribute(Node n, String name) {
		if (n instanceof Element && ((Element)n).hasAttribute(name)) return ((Element)n).getAttribute(name);
		NodeList children = n.getChildNodes();
		for (int i=0; i<children.getLength(); i++) {
			String v = findAttribute(children.item(i), name);
			if (v!=null) return v;
		}
		return null;
	}

	protected static void applyEmptyParagraphLineHeight(Element foBlockElement, String physicalFontFamily,
			PPr pPr, RPr markRPr) {
		applyEmptyParagraphLineHeight(foBlockElement, physicalFontFamily, pPr, markRPr, null);
	}

	/** @param documentFont the mark's document font (RunFontSelector.asciiFontName), for Word's metrics when a substitute renders it */
	protected static void applyEmptyParagraphLineHeight(Element foBlockElement, String physicalFontFamily,
			PPr pPr, RPr markRPr, String documentFont) {
		if (markRPr==null || markRPr.getSz()==null || markRPr.getSz().getVal()==null) return;
		double sizePt = markRPr.getSz().getVal().doubleValue()/2;
		org.docx4j.fonts.PhysicalFont pf = (physicalFontFamily==null || physicalFontFamily.length()==0)
				? null : ConversionFonts.physicalFontNamed(physicalFontFamily);
		foBlockElement.setAttribute("font-size", org.docx4j.fonts.WordLineMetrics.format(sizePt));
		foBlockElement.setAttribute("line-height", org.docx4j.fonts.WordLineMetrics.lineHeightPtString(
				documentFont, pf, sizePt, pPr==null ? null : pPr.getSpacing()));
		applyLineBoxHints(foBlockElement, physicalFontFamily, foBlockElement.getAttribute("font-size"),
				foBlockElement.getAttribute("line-height"), pPr, documentFont);
	}

	/**
	 * The numbering level of a w:numPr as a string.  Both w:ilvl and its w:val are
	 * optional; Word treats their absence as level 0.
	 *
	 * @since 17.0.5
	 */
	static String ilvlVal(PPrBase.NumPr numPr) {
		if (numPr == null || numPr.getIlvl() == null || numPr.getIlvl().getVal() == null) return "0";
		return numPr.getIlvl().getVal().toString();
	}

	/**
	 * The w:numId of a pPr's numbering as a string, or null when there isn't one.
	 *
	 * @since 17.0.5
	 */
	static String numIdVal(PPrBase pPr) {
		if (pPr == null || pPr.getNumPr() == null
				|| pPr.getNumPr().getNumId() == null
				|| pPr.getNumPr().getNumId().getVal() == null) return null;
		return pPr.getNumPr().getNumId().getVal().toString();
	}

	/**
	 * The number or bullet this paragraph is numbered with, from its own w:numPr where it
	 * has one and from the effective properties otherwise.
	 *
	 * <p>w:ilvl is optional (and so is its w:val); a paragraph numbered with just a
	 * w:numId is at level 0.  Likewise w:numId/@w:val: without it there is no numbering
	 * to apply.</p>
	 *
	 * @since 17.1.0 (extracted from createListBlock, which the inline label shares)
	 */
	protected static NumberingResult numberFor(WordprocessingMLPackage wmlPackage, String pStyleVal,
			PPr pPrDirect, PPr pPr) {
		return numberFor(wmlPackage, pStyleVal, pPrDirect, pPr, null);
	}

	/**
	 * @param state the conversion's counters for the story being converted
	 *        ({@link FOConversionContext#getNumberingState()}); null for the
	 *        numbering part's shared default
	 * @since 17.2.0 (CR-014 phase 4)
	 */
	protected static NumberingResult numberFor(WordprocessingMLPackage wmlPackage, String pStyleVal,
			PPr pPrDirect, PPr pPr, org.docx4j.model.listnumbering.NumberingState state) {

		String directNumId = numIdVal(pPrDirect);
		if (directNumId != null) {
			return org.docx4j.model.listnumbering.Emulator.getNumber(
					wmlPackage, pStyleVal, directNumId, ilvlVal(pPrDirect.getNumPr()), true, state );
		}
		// Get the effective values; since we already know this,
		// save the effort of doing this again in Emulator
		String numIdString = numIdVal(pPr);
		if (numIdString == null) return null;
		// not the paragraph's own w:numPr: a level linked to another paragraph style
		// does not number it (§2.8)
		return org.docx4j.model.listnumbering.Emulator.getNumber(
				wmlPackage, pStyleVal, numIdString, ilvlVal(pPr.getNumPr()), false, state );
	}

	/**
	 * The indent a numbered paragraph's label and body are laid out on: the
	 * <em>effective</em> one, which style resolution has already built from the level's
	 * {@code w:ind}, the paragraph style's own, and the paragraph's direct formatting,
	 * in that order of precedence (&#xa7;2.8).  The level's indent alone was used until
	 * 17.1.0, so a style which states a {@code w:ind} beside its {@code w:numPr} lost
	 * it.  Measured on {@code numbering-label-ilvl0}, whose style carries the
	 * {@code w:numPr} and {@code w:ind w:left="227" w:hanging="227"} through
	 * {@code w:basedOn}: Word draws the label at x=72.0 and the wrapped line at 83.3 -
	 * the style's 227 twips - where docx4j used the level's 720/360 and drew them at
	 * 90.0 and 108.0.
	 *
	 * <p>It applies to a paragraph's own {@code w:numPr} as well.  A gate which sent a
	 * direct {@code w:numPr} to the level's indent instead was carried through several
	 * rounds of 17.1.0 because the effective indent was wrong on two documents; the cause
	 * turned out to be
	 * {@link org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart#getInd(String, String)}
	 * reading a <em>style-linked</em> level's indent from the style it names rather than
	 * from the level, which put a style the paragraph does not use into its effective
	 * indent.  With that fixed the effective indent is right in both, measured glyph by
	 * glyph against Word (&#xa7;2.8).</p>
	 *
	 * <p>The paragraph's direct {@code w:ind} is merged over the result by
	 * {@link org.docx4j.model.styles.Indent}, and {@code w:firstLine} and
	 * {@code w:hanging} are one property there, so a {@code w:ind} stating only
	 * {@code w:left} leaves an inherited hanging indent exactly where it was - Word's own
	 * rule, since its Paragraph dialog offers "Special: (none) / First line / Hanging"
	 * rather than two boxes ({@code IndMergeTest} records it).</p>
	 *
	 * @since 17.1.0
	 */
	private static PPrBase.Ind numberingIndent(PPr pPr, NumberingResult triple, PPr pPrDirect) {
		PPrBase.Ind effective = pPr == null ? null : pPr.getInd();
		PPrBase.Ind level = triple == null ? null : triple.getIndent();
		if (effective == null) return level;
		if (level == null) return effective;
		PPrBase.Ind merged = Context.getWmlObjectFactory().createPPrBaseInd();
		merged.setLeft(effective.getLeft() != null ? effective.getLeft() : level.getLeft());
		merged.setRight(effective.getRight() != null ? effective.getRight() : level.getRight());
		merged.setStart(effective.getStart() != null ? effective.getStart() : level.getStart());
		merged.setEnd(effective.getEnd() != null ? effective.getEnd() : level.getEnd());
		/* hanging and firstLine are alternatives, so the pair is taken whole from
		 * whichever states either of them */
		if (effective.getHanging() != null || effective.getFirstLine() != null) {
			merged.setHanging(effective.getHanging());
			merged.setFirstLine(effective.getFirstLine());
		} else {
			merged.setHanging(level.getHanging());
			merged.setFirstLine(level.getFirstLine());
		}
		return merged;
	}

	/**
	 * The level's own w:rPr, as it is read for the label: a w:rFonts which names no font
	 * - Word writes {@code <w:rFonts w:hint="default"/>} on a level whose label is in the
	 * paragraph's own font - is not a font of its own, and reading it as one reset the
	 * label to the document default.  Measured on a document whose level rPr is
	 * {@code <w:rFonts w:hint="default"/><w:b/><w:i w:val="0"/>} in Arial headings: Word
	 * draws the whole line in Arial-BoldMT where docx4j drew the label in Tinos-Bold
	 * beside an Arimo-Bold heading.
	 *
	 * @return a copy, so the level definition is never altered; null where the level
	 *         states no rPr
	 * @since 17.1.0
	 */
	protected static RPr levelRPr(NumberingResult triple, RPr rPr, RPr rPrParagraphMark) {

		if (triple==null || triple.getLabelRPr()==null) return null;
		RPr actual = XmlUtils.deepCopy(triple.getLabelRPr()); // clone, so the ilvl rpr is not altered
		if (namesNoFont(actual.getRFonts())) {
			org.docx4j.wml.RFonts inherited = null;
			if (rPrParagraphMark!=null && !namesNoFont(rPrParagraphMark.getRFonts())) {
				inherited = rPrParagraphMark.getRFonts();
			} else if (rPr!=null && !namesNoFont(rPr.getRFonts())) {
				inherited = rPr.getRFonts();
			}
			actual.setRFonts(inherited==null ? null : XmlUtils.deepCopy(inherited));
		}
		return actual;
	}

	/**
	 * What the number is drawn with: the paragraph mark's rPr with the level's applied
	 * over it (the level wins where both state a property, as Word draws it - CR-014
	 * probe P3; before 17.2.0 the mark won, the font excepted: it comes
	 * from the numbering, since anything else would change the bullet, and is taken from
	 * the level before this).  The level's rPr formats the <b>number</b> alone (ECMA-376
	 * 17.9.24), so what this returns never reaches the paragraph's text.
	 *
	 * <p>The other order - the level's over the paragraph mark's - was tried and dropped:
	 * it cost three corpus documents 0.002 to 0.065 of line parity and two of them their
	 * page count, and gained nothing.</p>
	 *
	 * @since 17.1.0
	 */
	/**
	 * The number's rPr with its paragraph mark's revision drawn over the level's: where the conversion draws tracked
	 * changes and the mark is inserted, deleted or moved, the ink and line RevisionsAsRuns gave the mark replace the
	 * level's own, as Word draws the number of such a paragraph whatever colour its level states (the neurotic bench's
	 * Word for Mac PDFs, 2026-12-16: 048870ce18's deleted bullets in the author's ink, struck through, where the
	 * level's bullets are purple).  Where the level states none, the merged rPr has the mark's already.
	 *
	 * @since 17.3.9
	 */
	static RPr revisionOverLevel(RPr label, PPr pPrDirect, org.docx4j.convert.out.AbstractConversionSettings settings) {
		org.docx4j.wml.ParaRPr m = pPrDirect==null ? null : pPrDirect.getRPr();
		if (label==null || m==null || settings==null
				|| (m.getIns()==null && m.getDel()==null && m.getMoveFrom()==null && m.getMoveTo()==null)
				|| !org.docx4j.convert.out.common.preprocess.RevisionsAsRuns.drawn(settings.getFeatures())) {
			return label;
		}
		RPr out = XmlUtils.deepCopy(label);
		if (m.getColor()!=null) out.setColor(XmlUtils.deepCopy(m.getColor()));
		if (m.getU()!=null) out.setU(XmlUtils.deepCopy(m.getU()));
		if (m.getStrike()!=null) out.setStrike(XmlUtils.deepCopy(m.getStrike()));
		if (m.getDstrike()!=null) out.setDstrike(XmlUtils.deepCopy(m.getDstrike()));
		return out;
	}

	protected static RPr labelRPr(RPr level, RPr rPrParagraphMark) {

		if (level==null) return rPrParagraphMark;
		/* The level's rPr over the paragraph mark's, since 17.2.0: measured on CR-014
		 * probe P3 (2026-09-12), an override level stating w:b and w:sz 36 gives Word an
		 * 18pt bold label beside a 12pt paragraph mark, where the mark applied over the
		 * level (the merge before 17.2.0) kept the label at the mark's 12pt. */
		RPr merged = rPrParagraphMark==null ? XmlUtils.deepCopy(level) : XmlUtils.deepCopy(rPrParagraphMark);
		if (rPrParagraphMark!=null) StyleUtil.apply(level, merged);
		return merged;
	}

	protected static boolean createListBlock(WordprocessingMLPackage wmlPackage, RunFontSelector runFontSelector,
			String pStyleVal, PPr pPrDirect, PPr pPr, RPr rPr, RPr rPrParagraphMark, Document document,
			Element foBlockElement, Element foListBlock) {

		return createListBlock(wmlPackage, runFontSelector, pStyleVal, pPrDirect, pPr, rPr,
				rPrParagraphMark, document, foBlockElement, foListBlock, null, null);
	}

	/** @param indOut receives the item's resolved indent (the paragraph's, filled out by
	 *  the numbering's), which is what its tab stops are measured from.  @since 17.0.5 */
	protected static boolean createListBlock(WordprocessingMLPackage wmlPackage, RunFontSelector runFontSelector,
			String pStyleVal, PPr pPrDirect, PPr pPr, RPr rPr, RPr rPrParagraphMark, Document document,
			Element foBlockElement, Element foListBlock, PPrBase.Ind[] indOut) {
		return createListBlock(wmlPackage, runFontSelector, pStyleVal, pPrDirect, pPr, rPr,
				rPrParagraphMark, document, foBlockElement, foListBlock, indOut, null);
	}

	/** @param state the conversion's numbering state for the story being converted;
	 *  null for the numbering part's shared default.  @since 17.2.0 */
	protected static boolean createListBlock(WordprocessingMLPackage wmlPackage, RunFontSelector runFontSelector,
			String pStyleVal, PPr pPrDirect, PPr pPr, RPr rPr, RPr rPrParagraphMark, Document document,
			Element foBlockElement, Element foListBlock, PPrBase.Ind[] indOut,
			org.docx4j.model.listnumbering.NumberingState state) {
		return createListBlock(wmlPackage, runFontSelector, pStyleVal, pPrDirect, pPr, rPr, rPrParagraphMark,
				document, foBlockElement, foListBlock, indOut, state, null);
	}

	/** @param settings the conversion's settings, for the label's text effects (TextEffectsFo.labelInline); null
	 *  where there are none.  @since 17.3.7 */
	protected static boolean createListBlock(WordprocessingMLPackage wmlPackage, RunFontSelector runFontSelector,
			String pStyleVal, PPr pPrDirect, PPr pPr, RPr rPr, RPr rPrParagraphMark, Document document,
			Element foBlockElement, Element foListBlock, PPrBase.Ind[] indOut,
			org.docx4j.model.listnumbering.NumberingState state,
			org.docx4j.convert.out.AbstractConversionSettings settings) {

		/* Create something like:
		 * 			
			<fo:list-block provisional-distance-between-starts="0.5in" start-indent="0.5in">
			  <fo:list-item>
			    <fo:list-item-label>
			      <fo:block font-family="Times New Roman">-</fo:block>
			    </fo:list-item-label>
			    <fo:list-item-body start-indent="body-start()">
			      <fo:block font-family="Times New Roman" font-size="9.0pt" line-height="100%" space-after="0.08in" space-before="0.08in" text-align="justify">
			        <inline xmlns="http://www.w3.org/1999/XSL/Format" id="clauseDPI5123341"/>Content goes here...
			      </fo:block>
			    </fo:list-item-body>
			  </fo:list-item>
			</fo:list-block>
		 */				
						
//				foListBlock.setAttribute("provisional-distance-between-starts", "0.5in");
		
		boolean indentHandledByNumbering = false;
		
		// Need to apply shading at fo:list-block level
		if (pPr.getShd()!=null) {
			PShading pShading = new PShading(pPr.getShd());
			pShading.setThemeColors(PropertyFactory.themeColors(wmlPackage)); // CR-034
			pShading.setXslFO(foListBlock);
		}
		
		Element foListItem = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:list-item");
		foListBlock.appendChild(foListItem);				

		
		Element foListItemLabel = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:list-item-label");
		foListItem.appendChild(foListItemLabel);
		
		Element foListItemLabelBody = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:block");
		foListItemLabel.appendChild(foListItemLabelBody);
		// the following applies to the label the same ppr props as are applied to the body
		// but it needs testing
		// createFoAttributes(wmlPackage, pPr, foListItemLabelBody, true, true );				
		
		
		Element foListItemBody = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:list-item-body");
		foListItem.appendChild(foListItemBody);	
		foListItemBody.setAttribute(Indent.FO_NAME, "body-start()");
		
		NumberingResult triple = numberFor(wmlPackage, pStyleVal, pPrDirect, pPr, state);

		if (triple==null) {
			log.warn("computed number NumberingResult was null");
			if (log.isDebugEnabled() ) {
				foListItemLabelBody.setAttribute("color", "red");
				foListItemLabelBody.setTextContent("null#");
			} 
		} else {

			/* Format the list item label
			 * 
			 * Since it turns out (in FOP at least) that the label and the body
			 * don't have the same vertical alignment
			 * unless font size is applied at the same level
			 * (ie to both -label and -body, or to the block inside each),
			 * we have to format the list-item-body as well.
			 * This issue only manifests itself if the font size on
			 * the outer list-block is larger than the font sizes
			 * set inside it.
			 *
			 * What goes on the body is the paragraph mark's rPr; the numbering level's
			 * formats the number alone (ECMA-376 17.9.24), and since 17.1.0 reaches the
			 * label only.  The body's own fo:block carries the paragraph's font size,
			 * so the alignment above still holds.
			 */
			
			// OK just to override specific values
			// Values come from numbering rPr, unless overridden in p-level rpr
			DocumentFragment rfsFrag = null;
			RPr labelFx = rPrParagraphMark; // what the label's text effects come from (TextEffectsFo.labelInline)
			if(triple.getLabelRPr()==null) {

				if (pPr.getRPr()==null) {
					// do nothing, since we're already inheriting the formatting in the style
					// (as opposed to the paragraph mark formatting)
					// EXCEPT for font
					// (in a w:bidi paragraph the label takes the complex-script set, here and below: 17.3.9,
					// ComplexScriptFormatting.labelAsDrawn)
					RPr labelDrawn = org.docx4j.model.properties.run.ComplexScriptFormatting.labelAsDrawn(pPr, rPr);
					rfsFrag = (DocumentFragment)runFontSelector.fontSelector(pPr, labelDrawn, triple.getNumString());
					applyRunFontSelection(rfsFrag, foListItemLabelBody);
					if (labelDrawn!=rPr) createFoAttributes(wmlPackage, labelDrawn, foListItemLabel );
				} else {
					
					createFoAttributes(wmlPackage, org.docx4j.model.properties.run.ComplexScriptFormatting.labelAsDrawn(pPr, rPrParagraphMark), foListItemLabel );	        				
					createFoAttributes(wmlPackage, alignmentRPr(rPrParagraphMark), foListItemBody );	
					
					rfsFrag = (DocumentFragment)runFontSelector.fontSelector(pPr, org.docx4j.model.properties.run.ComplexScriptFormatting.labelAsDrawn(pPr, rPrParagraphMark), triple.getNumString());
					applyRunFontSelection(rfsFrag, foListItemLabelBody);
				}
				
			} else {
				RPr actual = org.docx4j.model.properties.run.ComplexScriptFormatting.labelAsDrawn(pPr, levelRPr(triple, rPr, rPrParagraphMark));

				// the font comes from the numbering (anything else would change the bullet)
				rfsFrag = (DocumentFragment)runFontSelector.fontSelector(pPr, actual, triple.getNumString());
				applyRunFontSelection(rfsFrag, foListItemLabelBody);

				/* The level's w:rPr formats the <b>number</b> alone (ECMA-376 17.9.24);
				 * the paragraph's text is formatted by the paragraph.  Until 17.1.0 the
				 * merged rPr was written on the fo:list-item-body as well, so a level
				 * <w:b/> made the whole paragraph bold - measured on a real document,
				 * Word draws the number in Tahoma-Bold and the text after it in Tahoma,
				 * and reading the level's rPr for both cost that document 0.074 of line
				 * parity.  @since 17.1.0 */
				labelFx = revisionOverLevel(org.docx4j.model.properties.run.ComplexScriptFormatting.labelAsDrawn(pPr,
						labelRPr(actual, rPrParagraphMark)), pPrDirect, settings);
				createFoAttributes(wmlPackage, labelFx, foListItemLabel );
				if (rPrParagraphMark!=null) {
					createFoAttributes(wmlPackage, alignmentRPr(rPrParagraphMark), foListItemBody );
				}

			}

			/* The label painted with its mark's text effects (CR-083 phase 5; wb82-30, -31): its text goes in
			 * an fo:inline carrying the effect's id where the renderer paints them, and straight into its
			 * block, as before, everywhere else.  @since 17.3.7 */
			Element labelFxInline = TextEffectsFo.labelInline(wmlPackage, settings, labelFx, foListItemLabelBody);

			int numChars=1;
			if (triple.getBullet()!=null ) {
//				foListItemLabelBody.setTextContent(triple.getBullet() );
		    	// give effect to any character mapping performed by RFS; where it made
		    	// none for a symbol font, symbolLabelFallback does (@since 17.1.0)
		    	setLabelText(foListItemLabelBody, labelFxInline,
		    			symbolLabelFallback(triple, rfsFrag.getTextContent(), foListItemLabelBody, wmlPackage));

			} else if (triple.getNumString()==null) {
				log.debug("computed NumString was null!");
				if (log.isDebugEnabled() ) {
					foListItemLabelBody.setAttribute("color", "red");
					foListItemLabelBody.setTextContent("null#");
				}
				numChars=0;
			} else {
				setLabelText(foListItemLabelBody, labelFxInline, triple.getNumString());
				numChars = triple.getNumString().length();
			}
			
			// Indent (setting provisional-distance-between-starts)
			// Indent on direct pPr (trumps indent specified in
			// direct numbering??) which trumps indent in pPr in style, 
			// which trumps indent specified in a style's numbering.  
			// Well, not exactly, components which aren't set in
			// the direct formatting will be contributed by the numbering's indent settings
			Indent indent = new Indent(pPrDirect.getInd(), numberingIndent(pPr, triple, pPrDirect));
			if (indOut!=null && indent.getObject() instanceof PPrBase.Ind) {
				indOut[0] = (PPrBase.Ind)indent.getObject();
			}
			/* The label measured in its own face and size, with §2.8's 90 twips a character
			 * as the fallback (labelWidthTwips) - for a NUMBER only.  A bullet is drawn in a
			 * symbol font this machine usually does not have, so what is measured is the
			 * substitute's glyph and not Word's: measured on three corpus documents whose
			 * w:lvlText is a Symbol asterisk in a 5.65pt hanging indent, DejaVu Serif's
			 * glyph is 6.8pt where the estimate is 4.5pt, which flipped the "does the label
			 * fit its hanging indent" test, sent the label column to the next default tab
			 * stop (375.65pt) and took two of those documents from 1.0000 of Word's lines to
			 * 0.5975 and 0.8133, with four pages added to one of them.  Word draws their text
			 * at the hanging indent, so for a bullet the estimate stands. */
			int[] measured = triple.getBullet() != null
					? new int[] { 90 * numChars, 90 }
					: labelWidthTwips(wmlPackage, foListItemLabelBody,
							foListItemLabelBody.getTextContent(), 90 * numChars);
			int numWidth = numChars == 0 ? 0 : measured[0];
			/* For deciding which tab stop the numbering tab reaches, the label is as wide as
			 * the WIDER of the estimate and the measurement: a stop behind the label's end is
			 * one the tab has already passed, and a bullet's estimate can be narrower than
			 * the glyph.  Measured on a corpus specification whose level 1 is w:ind left 1800
			 * hanging 360 with a Courier New "o" bullet and whose paragraphs carry their own
			 * left stop at 1560: the estimate puts the label's end at 1530 and would take
			 * that stop, where the glyph is 144 twips wide, ends at 1584, and Word goes on to
			 * w:ind left - its text is 12pt to the right of the stop.
			 *
			 * Where the bullet's own font is not on the machine, neither reading is Word's,
			 * and a stop inside the difference is decided wrongly: measured on a CV whose
			 * level is w:ind left 1713 hanging 360 with a Symbol arrow bullet and whose
			 * paragraphs carry a stop at 1548, Word's glyph is 0.987 em = 218 twips at 11pt
			 * and ends at 1571, past the stop, where the substitute this machine draws is
			 * 0.838 em = 184 twips and ends at 1537, 11 twips short of it.  A wider bound
			 * would not be one: Symbol's widest glyph is 1.042 em and Wingdings' 1.443.
			 * @since 17.2.0 (CR-001 batch 48 item 6) */
			int stopWidth = numChars == 0 ? 0 : Math.max(numWidth,
					labelWidthTwips(wmlPackage, foListItemLabelBody,
							foListItemLabelBody.getTextContent(), 90 * numChars)[0]);
			/* Unless the document's OWN face can be measured.  Where
			 * docx4j.fonts.metricsOnly.dirs offers the symbol font the level declares, the
			 * label's width is read from that file - Word's own number, not the substitute's
			 * - and nothing else changes: the face is never registered, so every Symbol run
			 * still draws in whatever it drew in before and no document's class moves.  It
			 * replaces the pair above rather than joining the max(): the point is to stop
			 * guessing, and the estimate and the substitute are both guesses at it.
			 * @since 17.2.0 (CR-001 batch 49 item 2) */
			int declared = numChars == 0 ? 0
					: declaredFaceWidthTwips(triple, foListItemLabelBody,
							foListItemLabelBody.getTextContent());
			if (declared > 0) stopWidth = declared;
			int pdbs = labelColumnTwips(wmlPackage, indent, pPrDirect, triple, numWidth, measured[1]);
			// -1 in the hanging case where the label fits, so the hanging indent stands
			/* A label wider than its hanging indent, followed by a tab: the tab takes the FIRST line's text to the
			 * next stop past the label, and the lines after it stay at w:ind left - the hanging indent is the
			 * paragraph's, whatever the label's width.  Until 17.3.9 the label column itself grew to the stop, and
			 * the whole body with it.  Measured on a bench redline (a1899173ff, Word for Mac; level w:ind left 735
			 * hanging 375, a 14pt "5.1" 19.5pt wide, margin 70.8): Word draws the label at 88.80, the first line's
			 * text at 142.80 (the default stop at 72pt) and the second line at 107.55, w:ind left, where ours was at
			 * 142.90; the next item ("5.2") then took a line more than Word's, and the pages after it ran 24 to 60pt
			 * off.  The triage ledgers had the same reading from corpus documents (10502: 48 lines; "continuation
			 * lines start at the label column's end, not the left indent").  As the body block's own text-indent,
			 * like the numbering tab's stop below.  A w:suff of space or nothing is left as it was (unmeasured). */
			int firstLineAdvance = wideLabelFirstLineAdvance(indent, triple, pdbs);
			if (firstLineAdvance > 0) pdbs = -1;
			indent.setXslFOListBlock(foListBlock, pdbs);
			if (firstLineAdvance > 0) {
				foBlockElement.setAttribute("text-indent", UnitsOfMeasurement.twipToBest(firstLineAdvance));
			}
			indentHandledByNumbering = true;

			/* The numbering tab's own stop, where the level declares one which comes before
			 * w:ind left: it moves the FIRST line's text to the stop and leaves the lines
			 * after it at the paragraph's indent, which is how Word draws it.  Measured on
			 * the tab-leader-in-cell golden, level 0 being w:ind left 720 hanging 360 with a
			 * 560-twip stop: Word puts the cell paragraph's first line at x=105.89 - the stop,
			 * 28.11pt from the cell's text origin - and its second and third lines at 113.81,
			 * which is w:ind left (36.03pt); in the body, 100.13 then 108.05, the same two
			 * numbers from the margin.  A stop past w:ind left (the golden's 1000-twip case)
			 * is ignored, and a level with no stop puts the first line at w:ind left too.
			 *
			 * As the body block's own text-indent, because that is the line the tab is on:
			 * the list block's provisional-distance-between-starts still puts the label in
			 * its column and the body at w:ind left, and this pulls the first line back into
			 * the label's column as far as the stop.
			 *
			 * Only where the label sits in a hanging indent (pdbs < 0, the label fits it):
			 * a paragraph indented by a w:firstLine has no w:ind left for the tab to stop
			 * short of, and labelColumnTwips already sends its label to the first stop past
			 * it (the §2.8 path).  Measured: reading the rule there as well moved a corpus
			 * document's w:ind left="0" firstLine="851" numbered paragraph 17.35pt left and
			 * re-wrapped it, where Word's own break is the one we had.
			 * @since 17.2.0 (CR-001 batch 47 item 3) */
			if (pdbs < 0 && firstLineAdvance == 0) {
				int numberPosition = indent.getNumberPosition();
				int indLeft = numberPosition + hangingTwips(indent);
				int labelEnd = numberPosition + stopWidth;
				org.docx4j.wml.CTTabStop tabStop = numberingTabStop(triple, labelEnd, indLeft,
						pPr, pPrDirect);
				if (tabStop != null) {
					int stop = tabStop.getPos().intValue();
					foBlockElement.setAttribute("text-indent",
							"-" + UnitsOfMeasurement.twipToBest(indLeft - stop));
					/* and Word paints that stop's own w:leader over the advance, from the
					 * end of the label to the stop (appendNumberingTabLeader) */
					appendNumberingTabLeader(document, foListItemLabelBody,
							tabStop, stop - labelEnd, wmlPackage);
				}
			}

			/* The w:suff separator (ECMA-376 17.9.29) between the number and the text.
			 * Here the label and the body are separate blocks, so the separator is the
			 * geometry between them and nothing is written for it; Word's PDF carries a
			 * space glyph.  The label block records which separator the level asks for
			 * and WordListItemLayoutManager writes the space, of exactly the gap's
			 * width, into the label's line.  "nothing" is not recorded: Word writes no
			 * character for it.  @since 17.2.0 */
			String suff = triple.getLvl()!=null && triple.getLvl().getSuff()!=null
					&& triple.getLvl().getSuff().getVal()!=null
					? triple.getLvl().getSuff().getVal() : "tab";
			/* The separator is asked for whether or not the numbering tab's leader was
			 * written: whether that leader paints a character at all depends on its
			 * face's step against the advance, which is known when the areas exist and
			 * not here, and WordListItemLayoutManager drops the space only where the
			 * leader did paint - Word's text follows the last leader
			 * character with no space between them (the tab-leader-in-cell-2 golden's
			 * dots end at 149.76 and its text begins at 149.83), but over the first
			 * probe's 2pt advance, which is under one cell of the grid, neither side
			 * paints a dot and Word's space is still there.
			 * @since 17.2.0 (CR-001 batch 47 item 5b) */
			if (WordLayoutFixups.isEnabled() && ("tab".equals(suff) || "space".equals(suff))) {
				foListItemLabelBody.setAttribute(WordLayoutFixups.HINT_LABEL_SUFFIX, suff);
			}
			/* A label is one line, whatever its width: Word does not break it at its spaces where it is wider
			 * than the room it has - a table cell narrower than the label - but draws it on, past the cell's
			 * edge.  Measured on Word for Mac (round labelcell, modes 15 and 14): "Clause N18.10.1", 74.5pt of
			 * Arial 10, in a cell whose text width is 64pt stays on the first line, and the paragraph's text
			 * starts on that line at the next tab stop; wrapped, as it was until 17.3.9, the label took two
			 * lines ("Clause" / "N18.10.1") and its second overprinted the paragraph's second line.  Elsewhere
			 * the label's area is as wide as the list block and nothing changes.
			 * @since 17.3.9 */
			if (WordLayoutFixups.isEnabled()) {
				foListItemLabelBody.setAttribute("wrap-option", "no-wrap");
			}
			
//	        		// Set the font
//	        		if (triple.getNumFont()!=null) {
//	        			String font = PhysicalFonts.getPhysicalFont(context.getWmlPackage(), triple.getNumFont() );
//	        			if (font!=null) {
//	        				foListItemLabelBody.setAttribute("font-family", font );
//	        			}
//	        		}
			
		}
		foListItemBody.appendChild(foBlockElement);
		return indentHandledByNumbering;
	}

	/** The label's text into its (empty) block: inside the inline {@link TextEffectsFo#labelInline} made, where it
	 *  made one, else as the block's own text.  @since 17.3.7 */
	private static void setLabelText(Element labelBlock, Element fxInline, String text) {
		if (fxInline == null) {
			labelBlock.setTextContent(text);
		} else {
			fxInline.setTextContent(text);
			labelBlock.appendChild(fxInline);
		}
	}

	/**
	 * Whether Word draws this paragraph's number <b>on the line with its text</b> rather
	 * than at the list indent: a centred or right-aligned numbered paragraph.
	 *
	 * <p>Measured on three corpus documents (CR-001 &#xa7;2.8).  On a centred TOC entry in a
	 * 4920tw cell Word puts "1." at x=129.4 and the entry's text at 147.5 - 18.1pt apart,
	 * which is the level's hanging indent - and the three entries' first lines all share
	 * one centre, 198.6, the centre of the cell.  The label and the gap after it are part
	 * of what is centred.  Ours, in an fo:list-block, pinned every label at the cell's
	 * content edge, x=90.0, while centring the text alone: -39.4, -26.0 and -77.8pt on the
	 * three labels.  On a right-aligned Cyrillic heading the label was 152.1pt left of
	 * Word's, and in one table cell 5.2pt outside the page's own left margin.</p>
	 *
	 * <p>Justified ({@code w:jc="both"}) and left-aligned paragraphs keep the hanging-indent
	 * geometry, where the label does stand at the list indent.</p>
	 *
	 * @since 17.1.0
	 */
	protected static boolean labelDrawnInline(PPr pPr) {

		if (pPr==null || pPr.getJc()==null || pPr.getJc().getVal()==null) return false;
		org.docx4j.wml.JcEnumeration jc = pPr.getJc().getVal();
		return jc==org.docx4j.wml.JcEnumeration.CENTER
				|| jc==org.docx4j.wml.JcEnumeration.RIGHT
				|| jc==org.docx4j.wml.JcEnumeration.END;
	}

	/**
	 * The number drawn inline, at the head of the paragraph's own block: what
	 * {@link #labelDrawnInline} describes.  The block keeps the list's geometry - it
	 * begins where the number does, at the level's number position - so that the label,
	 * the gap after it and the text are centred (or right-aligned) together, as Word
	 * does.
	 *
	 * <p>The gap is the {@code w:suff} separator (ECMA-376 17.9.29): a tab, which takes
	 * the text to the level's text position, so the label and the gap together are the
	 * hanging width; a space; or nothing.  The tab is an {@code fo:leader} whose length
	 * WordLayoutFixups sets once the label's font is settled and its width can be
	 * measured.</p>
	 *
	 * @return whether the block's indents have been set here
	 * @since 17.1.0
	 */
	protected static boolean createInlineLabel(WordprocessingMLPackage wmlPackage, RunFontSelector runFontSelector,
			String pStyleVal, PPr pPrDirect, PPr pPr, RPr rPr, RPr rPrParagraphMark,
			Document document, Element foBlockElement, PPrBase.Ind[] indOut) {
		return createInlineLabel(wmlPackage, runFontSelector, pStyleVal, pPrDirect, pPr, rPr, rPrParagraphMark,
				document, foBlockElement, indOut, null);
	}

	/** @param state the conversion's numbering state for the story being converted;
	 *  null for the numbering part's shared default.  @since 17.2.0 */
	protected static boolean createInlineLabel(WordprocessingMLPackage wmlPackage, RunFontSelector runFontSelector,
			String pStyleVal, PPr pPrDirect, PPr pPr, RPr rPr, RPr rPrParagraphMark,
			Document document, Element foBlockElement, PPrBase.Ind[] indOut,
			org.docx4j.model.listnumbering.NumberingState state) {
		return createInlineLabel(wmlPackage, runFontSelector, pStyleVal, pPrDirect, pPr, rPr, rPrParagraphMark,
				document, foBlockElement, indOut, state, null);
	}

	/** @param settings the conversion's settings, for the label's text effects (TextEffectsFo.markInlineLabel);
	 *  null where there are none.  @since 17.3.7 */
	protected static boolean createInlineLabel(WordprocessingMLPackage wmlPackage, RunFontSelector runFontSelector,
			String pStyleVal, PPr pPrDirect, PPr pPr, RPr rPr, RPr rPrParagraphMark,
			Document document, Element foBlockElement, PPrBase.Ind[] indOut,
			org.docx4j.model.listnumbering.NumberingState state,
			org.docx4j.convert.out.AbstractConversionSettings settings) {

		NumberingResult triple = numberFor(wmlPackage, pStyleVal, pPrDirect, pPr, state);
		if (triple==null) {
			log.warn("computed number NumberingResult was null");
			return false;
		}

		Element label = document.createElementNS(XSL_FO, "fo:inline");
		RPr level = levelRPr(triple, rPr, rPrParagraphMark);
		// in a w:bidi paragraph the label takes the complex-script set (17.3.9, ComplexScriptFormatting.labelAsDrawn)
		RPr forFont = org.docx4j.model.properties.run.ComplexScriptFormatting.labelAsDrawn(pPr, level!=null ? level : (pPr.getRPr()!=null ? rPrParagraphMark : rPr));
		DocumentFragment rfsFrag = (DocumentFragment)runFontSelector.fontSelector(pPr, forFont, triple.getNumString());
		applyRunFontSelection(rfsFrag, label);
		RPr labelFx = rPrParagraphMark;
		if (level!=null) {
			labelFx = revisionOverLevel(org.docx4j.model.properties.run.ComplexScriptFormatting.labelAsDrawn(pPr,
					labelRPr(level, rPrParagraphMark)), pPrDirect, settings);
			createFoAttributes(wmlPackage, labelFx, label );
		} else if (pPr.getRPr()!=null) {
			createFoAttributes(wmlPackage, org.docx4j.model.properties.run.ComplexScriptFormatting.labelAsDrawn(pPr, rPrParagraphMark), label );
		}
		// the label painted with its mark's text effects (CR-083 phase 5), as a list block's label is
		TextEffectsFo.markInlineLabel(wmlPackage, settings, labelFx, label);

		String text = triple.getBullet()!=null
				? (rfsFrag==null ? triple.getBullet() : rfsFrag.getTextContent())
				: triple.getNumString();
		if (text==null || text.length()==0) return false;
		label.setTextContent(text);
		foBlockElement.appendChild(label);

		Indent indent = new Indent(pPrDirect.getInd(), numberingIndent(pPr, triple, pPrDirect));
		if (indOut!=null && indent.getObject() instanceof PPrBase.Ind) {
			indOut[0] = (PPrBase.Ind)indent.getObject();
		}

		String suff = triple.getLvl()!=null && triple.getLvl().getSuff()!=null
				&& triple.getLvl().getSuff().getVal()!=null
				? triple.getLvl().getSuff().getVal() : "tab";
		if ("space".equals(suff)) {
			foBlockElement.appendChild(document.createTextNode(" "));
		} else if (!"nothing".equals(suff)) {
			// the label measured in its own face and size (labelWidthTwips), with §2.8's
			// 90 twips a character as the fallback
			int gap = labelGapTwips(wmlPackage, indent, indOut==null ? null : indOut[0],
					pPr, pPrDirect, labelWidthTwips(wmlPackage, label, text, 90 * text.length())[0],
					triple);
			if (gap > 0 && WordLayoutFixups.isEnabled()) {
				Element leader = document.createElementNS(XSL_FO, "fo:leader");
				leader.setAttribute("leader-pattern", "space");
				leader.setAttribute("leader-length", "0pt"); // sized in WordLayoutFixups
				leader.setAttribute(WordLayoutFixups.HINT_LABEL_GAP,
						UnitsOfMeasurement.twipToBest(gap));
				foBlockElement.appendChild(leader);
			} else {
				foBlockElement.appendChild(document.createTextNode(" "));
			}
		}

		// the block begins where the number does, and its first line is not indented
		// again: that is the list-block's own geometry
		indent.setXslFOListBlock(foBlockElement, indent.isHanging() ? -1 : 0);
		return true;
	}

	/** From the number's position to the text's: the numbering tab's own stop where the
	 *  level declares one before {@code w:ind} left ({@link #numberingTabStopTwips}), else
	 *  the level's hanging indent, or where the level has none, the distance to the tab stop
	 *  the label's width reaches (as createListBlock computes it for
	 *  provisional-distance-between-starts). */
	private static int labelGapTwips(WordprocessingMLPackage wmlPackage, Indent indent,
			PPrBase.Ind resolved, PPr pPr, PPr pPrDirect, int numWidth, NumberingResult triple) {

		if (indent.isHanging() && resolved!=null && resolved.getHanging()!=null
				&& resolved.getHanging().intValue() >= numWidth) {
			int stop = numberingTabStopTwips(triple, indent.getNumberPosition() + numWidth,
					indent.getNumberPosition() + resolved.getHanging().intValue(), pPr, pPrDirect);
			if (stop > 0) return stop - indent.getNumberPosition();
			return resolved.getHanging().intValue();
		}
		if (wmlPackage==null) return 0;
		return getDistanceToNextTabStop(indent.getNumberPosition(), numWidth,
				pPrDirect.getTabs(), wmlPackage.getMainDocumentPart().getDocumentSettingsPart());
	}

	/**
	 * Where the tab which follows a numbering label lands, in twips from the left margin:
	 * the <b>first</b> of {the level's own explicit tab stops, the paragraph's {@code w:ind}
	 * left} which lies past the end of the label - i.e. {@code w:ind} left behaves as an
	 * implicit stop and an explicit stop only counts if it comes before it.  0 where
	 * {@code w:ind} left is the answer, which is the common case.
	 *
	 * <p>Measured on the {@code tab-leader-in-cell} golden, whose level 0 is {@code w:ind
	 * w:left="720" w:hanging="360"} with {@code w:suff w:val="tab"}, so the label
	 * {@code 1.} runs from 360 to 540 twips and the paragraph's text indent is at 720.  The
	 * x of the first glyph after the label, in a table cell and in the body:</p>
	 * <ul>
	 * <li>a level stop at 560 twips: Word 105.89 in the cell (28.11pt = 562tw from the cell's
	 *     text origin) and 100.13 in the body (28.11pt from the margin) - <b>the stop</b>;
	 * <li>a level stop at 1000 twips, past {@code w:ind} left: Word 113.81 and 108.05 -
	 *     36.03pt = 720tw, <b>{@code w:ind} left</b>, and the stop is ignored;
	 * <li>no {@code w:tabs} at all: the same 720tw.
	 * </ul>
	 * <p>The cell and the body behave identically.  docx4j sent all three to {@code w:ind}
	 * left, so its first-case text began 7.77pt (cell) and 7.87pt (body) to the right of
	 * Word's, and the cell's first line held one word fewer than Word's.</p>
	 *
	 * <p>Only the <b>level's</b> stops are read, which is what the golden measures; the
	 * paragraph's own {@code w:tabs} are left to the tab machinery proper.  A
	 * {@code w:val="clear"} stop is not a stop.</p>
	 *
	 * @param labelEnd the end of the label, in twips from the left margin
	 * @param indLeft the paragraph's {@code w:ind} left, in twips from the left margin
	 * @since 17.2.0 (CR-001 batch 47 item 3)
	 */
	/**
	 * The width of a numbering label in twips, measured in the very face and size the label
	 * is set in, with the width of one space in it: {@code {label, space}}.
	 *
	 * <p>&#xa7;2.8 estimated a label at <b>90 twips a character</b> - 4.5pt, about a digit of
	 * an 11pt face - and every use of that estimate is a layout decision: the label column of
	 * a list block, the gap an inline label leaves before the text, and whether the numbering
	 * tab's stop falls past the end of the label.  The estimate is wrong in both directions.
	 * On a level which states {@code lvlText "Appendix %1"} with {@code w:suff space} and no
	 * hanging indent, in a 20pt bold heading, it gives a 990-twip column (ten characters plus
	 * a space) where the label itself is nearly twice that, so the label wrapped inside its
	 * own column as {@code Appendix} / {@code A} and the body was set beside it on three
	 * lines, where Word draws one line with the text one space after the label.  In the other
	 * direction, on corpus document {@code 9458} the estimate is <em>wider</em> than the
	 * label, so a level tab stop just past the real label reads as already passed.
	 *
	 * <p>The measurement is the one the table autofit pass already uses -
	 * {@link org.docx4j.fonts.TextMeasurer} over the physical face
	 * {@code RunFontSelector} resolved, at the size and weight on the label's own element, so
	 * the width here is the width the label will have on the page.  Where the face cannot be
	 * measured the estimate stands.
	 *
	 * @param labelEl the label's own FO element, carrying its font-family and font-size
	 * @param text the label as it will be drawn
	 * @param fallbackTwips the &#xa7;2.8 estimate, used where nothing can be measured
	 * @since 17.2.0 (CR-001 batch 47 item 5)
	 */
	private static int[] labelWidthTwips(WordprocessingMLPackage wmlPackage, Element labelEl,
			String text, int fallbackTwips) {

		int[] fallback = new int[] { fallbackTwips, 90 };
		if (labelEl == null || text == null || text.length() == 0) return fallback;
		try {
			org.docx4j.fonts.Mapper mapper = wmlPackage == null ? null : wmlPackage.getFontMapper();
			org.docx4j.fonts.PhysicalFont pf = TableWriter.fontFor(labelEl, mapper);
			if (pf == null) return fallback;
			double sizePt = TableWriter.sizeFor(labelEl);
			if (sizePt <= 0) return fallback;
			double label = org.docx4j.fonts.TextMeasurer.widthPt(text, pf, sizePt);
			double space = org.docx4j.fonts.TextMeasurer.widthPt(" ", pf, sizePt);
			if (label <= 0) return fallback;
			return new int[] { (int) Math.ceil(label * 20), (int) Math.ceil(space * 20) };
		} catch (RuntimeException e) {
			log.debug("Label not measured (" + e.getMessage() + "); using the estimate");
			return fallback;
		}
	}

	/**
	 * The label's width in twips measured in the face the <b>document</b> declares for it,
	 * where {@code docx4j.fonts.metricsOnly.dirs} offers that face; 0 otherwise.
	 *
	 * <p>This exists for the symbol fonts a bullet is set in. Word's Symbol
	 * {@code arrowdblright} is 0.987 em, 218 twips at 11pt; the substitute this machine
	 * draws is 0.838 em, 184 twips, and a level tab stop 11 twips inside that difference is
	 * taken when Word passes it (CR-001 batch 48 item 6 §6). Reading the advance out of the
	 * font file settles it without drawing in the font: see
	 * {@link org.docx4j.fonts.MetricsOnlyFonts}, which deliberately keeps these faces out of
	 * {@code PhysicalFonts}.</p>
	 *
	 * <p>The face is the one the <b>level</b> declares ({@code w:lvl/w:rPr/w:rFonts}), which
	 * is where a bullet's symbol font is named; the size is the label's own, as
	 * {@link #labelWidthTwips} takes it.</p>
	 *
	 * @since 17.2.0 (CR-001 batch 49 item 2)
	 */
	private static int declaredFaceWidthTwips(NumberingResult triple, Element labelEl, String text) {

		if (triple == null || labelEl == null || text == null || text.length() == 0) return 0;
		try {
			String face = declaredLabelFace(triple);
			if (face == null) return 0;
			/* Only where this machine has NOT got the face. Where it has, docx4j draws the
			 * label in it and the measurement above is already Word's own width; reading the
			 * same metrics twice would be noise. So a directory may hold the whole of an
			 * authoring machine's font folder and only the absent faces are consulted. */
			if (org.docx4j.fonts.PhysicalFonts.get(face) != null) return 0;
			double sizePt = TableWriter.sizeFor(labelEl);
			if (sizePt <= 0) return 0;
			/* In the DOCUMENT's own characters, not the FO's.  A symbol bullet is written as
			 * the code point of the symbol font's own encoding - Word's Symbol arrow is
			 * U+F0DE in the private use area - and docx4j maps it to the Unicode character
			 * the glyph stands for (U+21D2) so that a substitute can draw something. Symbol
			 * has no U+21D2, so measuring the FO's text gives the half-em a font gives a
			 * character it lacks: measured on symbol.ttf, U+F0DE is 0.987 em (217 twips at
			 * 11pt, Word's own 218) where U+21D2 is 0.500 em (110). */
			String raw = rawLabelText(triple, text);
			double w = org.docx4j.fonts.MetricsOnlyFonts.widthPt(raw, face, sizePt);
			if (w <= 0) return 0;
			return (int) Math.ceil(w * 20);
		} catch (RuntimeException e) {
			log.debug("Label not measured in its declared face (" + e.getMessage() + ")");
			return 0;
		}
	}

	/** The label as the <b>document</b> writes it: the level's own {@code w:lvlText} where
	 *  that names no placeholder (a bullet, whose character is the symbol font's own code
	 *  point), else the FO's text, which for a number is the same characters.
	 *  @since 17.2.0 */
	private static String rawLabelText(NumberingResult triple, String foText) {
		if (triple.getLvl() == null || triple.getLvl().getLvlText() == null) return foText;
		String lvlText = triple.getLvl().getLvlText().getVal();
		if (lvlText == null || lvlText.length() == 0) return foText;
		return lvlText.indexOf('%') >= 0 ? foText : lvlText;
	}

	/** The face the level declares for its label, or null: {@code w:lvl/w:rPr/w:rFonts},
	 *  {@code w:ascii} for a Latin label and {@code w:hAnsi} for a symbol one (Word writes
	 *  a bullet's font in both).  @since 17.2.0 */
	private static String declaredLabelFace(NumberingResult triple) {
		if (triple.getLvl() == null || triple.getLvl().getRPr() == null) return null;
		org.docx4j.wml.RFonts rFonts = triple.getLvl().getRPr().getRFonts();
		if (rFonts == null) return null;
		String name = rFonts.getAscii();
		if (name == null || name.trim().length() == 0) name = rFonts.getHAnsi();
		if (name == null || name.trim().length() == 0) name = rFonts.getCs();
		return name == null || name.trim().length() == 0 ? null : name.trim();
	}

	/** The level's (or the paragraph's) hanging indent in twips, 0 where there is none. */
	private static int hangingTwips(Indent indent) {
		PPrBase.Ind ind = indent.getObject() instanceof PPrBase.Ind ? (PPrBase.Ind) indent.getObject() : null;
		return ind != null && ind.getHanging() != null ? ind.getHanging().intValue() : 0;
	}

	private static int numberingTabStopTwips(NumberingResult triple, int labelEnd, int indLeft,
			PPr pPr, PPr pPrDirect) {
		org.docx4j.wml.CTTabStop stop = numberingTabStop(triple, labelEnd, indLeft, pPr, pPrDirect);
		return stop == null ? 0 : stop.getPos().intValue();
	}

	/** The stop {@link #numberingTabStopTwips} picks, or null: the first stop past the end
	 *  of the label and before {@code w:ind} left, of the level's own <b>and the
	 *  paragraph's</b>.  The stop itself, because its {@code w:leader} is painted over the
	 *  numbering tab ({@link #appendNumberingTabLeader}).
	 *
	 *  <p>The paragraph's stops were not read until 17.2.0: measured on a corpus CV whose
	 *  bulleted paragraphs are {@code w:ind w:left="993" w:hanging="567"} with their own
	 *  {@code w:tab w:val="left" w:pos="709"} (and two {@code w:val="num"} stops at -996
	 *  and 1548) over a level whose only stop is {@code w:tab w:val="num" w:pos="786"},
	 *  Word puts the text of those lines at x=72.74 - the paragraph's 709 stop, 35.45pt
	 *  from a 37.28pt text origin - where we put it at 76.50, the level's 786.  The two
	 *  {@code num} stops need no rule of their own: -996 is behind the label and 1548 is
	 *  past {@code w:ind} left, so the filters below drop both, and what is left is the
	 *  first stop either of them declares.  @since 17.2.0 (CR-001 batch 47 item 5b, the
	 *  paragraph's own stops in batch 48 item 6) */
	private static org.docx4j.wml.CTTabStop numberingTabStop(NumberingResult triple, int labelEnd,
			int indLeft, PPr pPr, PPr pPrDirect) {
		org.docx4j.wml.CTTabStop best = null;
		best = firstTabStopBetween(triple == null || triple.getLvl() == null ? null
				: (triple.getLvl().getPPr() == null ? null : triple.getLvl().getPPr().getTabs()),
				labelEnd, indLeft, best);
		org.docx4j.wml.Tabs paragraph = pPr != null && pPr.getTabs() != null ? pPr.getTabs()
				: (pPrDirect == null ? null : pPrDirect.getTabs());
		best = firstTabStopBetween(paragraph, labelEnd, indLeft, best);
		return best;
	}

	/** The earliest stop of {@code tabs} which lies past {@code labelEnd} and before
	 *  {@code indLeft}, against a stop already found.  @since 17.2.0 */
	private static org.docx4j.wml.CTTabStop firstTabStopBetween(org.docx4j.wml.Tabs tabs,
			int labelEnd, int indLeft, org.docx4j.wml.CTTabStop best) {
		if (tabs == null) return best;
		for (org.docx4j.wml.CTTabStop stop : tabs.getTab()) {
			if (stop == null || stop.getPos() == null) continue;
			if (stop.getVal() == org.docx4j.wml.STTabJc.CLEAR) continue;
			int pos = stop.getPos().intValue();
			if (pos <= labelEnd) continue;      // behind the label: the tab has passed it
			if (pos >= indLeft) continue;       // w:ind left comes first
			if (best == null || pos < best.getPos().intValue()) best = stop;
		}
		return best;
	}

	/**
	 * Paint the numbering tab's leader: the {@code w:leader} of the stop the tab reaches,
	 * from the end of the label to that stop, inside the label's own block.
	 *
	 * <p>Word draws it, cell and body alike.  Measured on the {@code tab-leader-in-cell-2}
	 * golden, a level of {@code w:ind w:left="2880" w:hanging="2520"} with one
	 * {@code w:leader="dot"} stop at 1440 twips: in the cell Word sets the label
	 * {@code 1.} in Calibri 11.04pt from 95.808 to 104.110, then <b>fourteen</b> dots
	 * stepping <b>3.120pt</b> from 106.130 to 146.690, and the paragraph's first line of
	 * text at 149.830, which is the stop; in the body, the label at 90.048, the same
	 * fourteen dots from 99.888 to 140.448 and the text at 144.070.  The same golden's
	 * control level, which declares no stop at all, gets no dots, and neither side paints
	 * any over the first probe's 560-twip stop, whose advance past the label is 1.0pt -
	 * less than one cell of the grid.
	 *
	 * <p>The 2.02pt between the label's end and the first dot in the cell is the grid:
	 * Word steps a leader run on the character's advance rounded to 1/300 inch and starts
	 * the run on a whole multiple of that step from the page's edge
	 * ({@code WordLineLayoutManager.gridTocLeaders}, which is why the leader carries
	 * {@link WordLayoutFixups#HINT_TOC_LEADER}: that mark is what the grid pass looks for,
	 * and it is not {@code HINT_TAB}, which marks a tab the line manager gives its width).
	 *
	 * <p>The characters are drawn in <b>Arial</b> at the <b>label's</b> size, which is
	 * neither the paragraph's font nor the label's face - see
	 * {@link #numberingTabLeaderFont}, which carries the readings. That decides the step
	 * and through the step the count.
	 *
	 * <p>The leader goes in the <b>label's</b> block, and its length is fixed, because
	 * that is where the advance is: the label runs from the level's number position, the
	 * stop is inside the label's column by construction ({@link #numberingTabStop} takes
	 * only a stop before {@code w:ind} left), and the paragraph's first line is pulled
	 * back to the stop by the body block's own {@code text-indent}. Where the level's stop
	 * carries no leader nothing is written, and the {@code w:suff} separator's space is
	 * written as before.
	 *
	 * @param advanceTwips the stop less the end of the measured label
	 * @since 17.2.0 (CR-001 batch 47 item 5b)
	 */
	private static void appendNumberingTabLeader(Document document, Element labelBody,
			org.docx4j.wml.CTTabStop stop, int advanceTwips,
			WordprocessingMLPackage wmlPackage) {

		if (!WordLayoutFixups.isEnabled() || labelBody == null || stop == null) return;
		if (advanceTwips <= 0) return;
		String glyph = numberingLeaderGlyph(stop.getLeader());
		if (glyph == null) return;                      // w:leader="none", or none declared
		Element leader = document.createElementNS(XSL_FO, "fo:leader");
		leader.setAttribute("leader-length", UnitsOfMeasurement.twipToBest(advanceTwips));
		/* Every kind is a run of that kind's own character, so the leader carries the
		 * character and FOP repeats it - not "rule" for the three the paragraph-tab path
		 * draws as a rule.  See numberingLeaderGlyph. */
		leader.setAttribute("leader-pattern", "use-content");
		leader.appendChild(document.createTextNode(glyph));
		// the XSL FO property for Word's own anchoring; FOP 2.11 reads it in its RTF
		// renderer alone, so the grid is applied by the line manager (see the javadoc)
		leader.setAttribute("leader-alignment", "reference-area");
		leader.setAttribute(WordLayoutFixups.HINT_TOC_LEADER,
				stop.getLeader() == null ? "dot" : stop.getLeader().value());
		numberingTabLeaderFont(leader, labelBody, wmlPackage);
		labelBody.appendChild(leader);
	}

	/**
	 * The character Word repeats for a numbering tab's {@code w:leader}, or null where it
	 * paints nothing.
	 *
	 * <p>Every kind is painted as a run of <b>glyphs</b> on Word's 1/300 inch grid, in
	 * Arial at the label's size ({@link #numberingTabLeaderFont}) - not as a rule.
	 * Measured on the {@code numbering-leader-kinds} golden (Word 365, fields off; five
	 * numbered paragraphs, one kind each on the level's 1440-twip stop, the label drawn in
	 * Aptos 11.04pt and the text in Liberation Serif 12pt):</p>
	 *
	 * <table><caption>Word's own leader runs, all ArialMT 11.04pt</caption>
	 * <tr><th>{@code w:leader}</th><th>character</th><th>step</th><th>cells</th><th>count</th><th>x</th></tr>
	 * <tr><td>dot</td><td>{@code .}</td><td>3.12</td><td>13</td><td>14</td><td>99.888 .. 140.448</td></tr>
	 * <tr><td>hyphen</td><td>{@code -}</td><td>3.60</td><td>15</td><td>12</td><td>100.850 .. 140.450</td></tr>
	 * <tr><td>underscore</td><td>{@code _}</td><td>6.24</td><td>26</td><td>7</td><td>99.888 .. 137.329</td></tr>
	 * <tr><td>heavy</td><td>{@code _}</td><td>6.24</td><td>26</td><td>7</td><td>99.888 .. 137.329</td></tr>
	 * <tr><td>middleDot</td><td>U+00B7</td><td>3.60</td><td>15</td><td>12</td><td>100.850 .. 140.450</td></tr>
	 * </table>
	 *
	 * <p>So <b>heavy is an underscore</b>, glyph for glyph and position for position - the
	 * two rows are identical - and <b>middleDot is a middle dot</b> and not a full stop,
	 * stepping 3.60 where the dot steps 3.12 because Arial's middle dot advances 3.676pt
	 * at that size against the period's 3.067.</p>
	 *
	 * <p>docx4j mapped hyphen, underscore and heavy to {@code leader-pattern="rule"}, which
	 * draws a line and no characters - and a rule has no repeating unit, so
	 * {@code WordListItemLayoutManager.leaderPaints} reported nothing painted and the
	 * {@code w:suff} separator space was written over it as well; and it mapped middleDot
	 * to the full stop. Every kind now names its own character and
	 * {@code leader-pattern="use-content"} repeats it, which is the same
	 * {@code FilledArea} the dot pattern builds, so the grid pass
	 * ({@code WordLineLayoutManager.gridTocLeaders}) and {@code leaderPaints} both read it
	 * as they already read the dots.</p>
	 *
	 * <p>The <b>paragraph</b>-tab path ({@link #leaderPattern}) is deliberately left alone:
	 * it is not the same construct. On the {@code tab-leader-kinds} golden Word draws every
	 * paragraph-tab leader in the paragraph's own face (Calibri 11.04pt there, dots stepping
	 * 2.88, hyphens 3.36, underscores 5.52), where a numbering tab's is always Arial's.</p>
	 *
	 * @since 17.2.0 (CR-001 batch 48 item 2)
	 */
	private static String numberingLeaderGlyph(org.docx4j.wml.STTabTlc leader) {
		if (leader == null) return null;
		switch (leader) {
		case DOT:
			return ".";
		case MIDDLE_DOT:
			// U+00B7 MIDDLE DOT, built from its code point so the source stays ASCII
			return String.valueOf((char) 0x00B7);
		case HYPHEN:
			return "-";
		case UNDERSCORE:
		case HEAVY:
			return "_";
		default:
			return null;                                // w:leader="none"
		}
	}

	/**
	 * A numbering tab's leader is drawn in <b>Arial</b>, at the <b>label's</b> size.
	 *
	 * <p>Measured on the {@code tab-leader-sizes} golden (Word 365, fields off, three
	 * numbered paragraphs whose level states a {@code w:sz} the paragraph does not):</p>
	 *
	 * <table><caption>Word's own leader runs</caption>
	 * <tr><th>level</th><th>paragraph</th><th>label drawn in</th><th>leader drawn in</th><th>step</th><th>dots</th></tr>
	 * <tr><td>8pt, no face</td><td>16pt Times New Roman</td><td>LiberationSerif 7.92</td><td><b>ArialMT 7.92</b></td><td>2.16</td><td>21</td></tr>
	 * <tr><td>16pt, no face</td><td>8pt Times New Roman</td><td>LiberationSerif 16.08</td><td><b>ArialMT 16.08</b></td><td>4.56</td><td>8</td></tr>
	 * <tr><td>8pt Arial</td><td>16pt Times New Roman</td><td>ArialMT 7.92</td><td><b>ArialMT 7.92</b></td><td>2.16</td><td>21</td></tr>
	 * </table>
	 *
	 * <p>So the size is the <b>label's</b> and not the paragraph's - which is what
	 * CR-001 batch 47 item 5(b) gave it, and the inverse of Word - and the face is
	 * <b>Arial</b> whatever the label is set in: in the first two rows Word draws the
	 * label in Liberation Serif and the dots in Arial in the same run. The same holds on
	 * the {@code tab-leader-in-cell-2} golden, whose level names neither face nor size:
	 * the label is Calibri 11.04pt, the dots ArialMT 11.04pt stepping 3.12. And Arial is
	 * this construct's own: on the {@code tab-leader-kinds} golden, where the leaders
	 * belong to <em>paragraph</em> tabs, Word draws every one of them in the paragraph's
	 * own Calibri (dots stepping 2.88, hyphens 3.36, underscores 5.52) - so a paragraph
	 * tab's leader and a numbering tab's leader are not the same construct.</p>
	 *
	 * <p>The step follows from the face and the size and not from this: Word steps a
	 * leader run on the character's advance rounded to 1/300 inch, which the line manager
	 * applies ({@code WordLineLayoutManager.gridTocLeaders}). Arial's period advance is
	 * 569/2048 em, so 8pt gives 2.2226pt = 9.26 cells and Word's 9 = 2.16pt; 16pt gives
	 * 4.4453 = 18.52 cells and Word's 19 = 4.56pt; 11.04pt gives 3.0672 = 12.78 cells and
	 * Word's 13 = 3.12pt. (The sizes in Word's PDF are themselves on that grid - 8 becomes
	 * 7.92, 16 becomes 16.08, 11 becomes 11.04, each an exact multiple of 0.24pt - which
	 * is a fact about how Word writes a PDF and makes no difference to the step.)</p>
	 *
	 * <p>Arial is found as {@link #numberingLeaderFace} finds it, so an environment without
	 * it draws the leader in Arial's metric clone and the advance, and so the step, is
	 * still Word's; the face is registered as a last-resort fallback for the same reason
	 * {@code RunFontSelector} registers the faces it names - the FOP configuration is
	 * built from the fonts the FO mentions, and a face nothing else mentions would
	 * otherwise be reported "not found" and drawn in a default font.</p>
	 *
	 * @since 17.2.0 (CR-001 batch 48 item 1; it corrects batch 47 item 5b)
	 */
	private static void numberingTabLeaderFont(Element leader, Element labelBody,
			WordprocessingMLPackage wmlPackage) {

		// (the target as the property states it: a setting on the conversion alone is not seen here)
		boolean mac = org.docx4j.convert.out.fo.comments.CommentMarkup.target(null)
				== org.docx4j.convert.out.fo.comments.MarkupGeometry.Target.MAC;
		double sizePt = gridSizePt(TableWriter.sizeFor(labelBody), mac);
		if (sizePt > 0) {
			// format() already carries the unit
			leader.setAttribute("font-size", org.docx4j.fonts.WordLineMetrics.format(sizePt));
		}
		try {
			org.docx4j.fonts.Mapper mapper = wmlPackage == null ? null : wmlPackage.getFontMapper();
			if (mapper == null) return;
			org.docx4j.fonts.PhysicalFont arial = numberingLeaderFace(mapper);
			if (arial == null || arial.getName() == null) return;
			mapper.registerLastResortFallback(arial);
			leader.setAttribute("font-family", arial.getName());
		} catch (RuntimeException e) {
			log.debug("Numbering tab leader font not resolved (" + e.getMessage()
					+ "); the label's own face stands");
		}
	}

	/** The face Word draws a numbering tab's leader in, whatever the label is set in.
	 *  @see #numberingTabLeaderFont */
	private static final String LEADER_FONT = "Arial";

	/**
	 * The face a numbering tab's leader is drawn in: Arial as this document's mapper has it where the document names
	 * Arial; else the installed Arial; else the first of Arial's metric clones the machine has (the substitution
	 * table's row for Arial: Arimo, Liberation Sans).  Until 17.3.9 only the mapper was asked, and a mapper holds only
	 * the faces its document names, so in a document that never names Arial - most - the leader kept the label's own
	 * face, on every machine, Arial installed or not.
	 *
	 * @param mapper the document's font mapper, or null
	 * @return the face, or null where the machine has neither Arial nor a clone of it
	 * @since 17.3.9
	 */
	public static org.docx4j.fonts.PhysicalFont numberingLeaderFace(org.docx4j.fonts.Mapper mapper) {
		org.docx4j.fonts.PhysicalFont pf = mapper == null ? null : mapper.get(LEADER_FONT);
		if (pf == null) pf = org.docx4j.fonts.PhysicalFonts.get(LEADER_FONT);
		if (pf == null) {
			for (org.docx4j.fonts.FontSubstitutionTable.Row row : org.docx4j.fonts.FontSubstitutionTable.substitutes()) {
				if (!LEADER_FONT.equalsIgnoreCase(row.getDocumentFont())) continue;
				for (String candidate : row.substituteNames()) {
					pf = org.docx4j.fonts.PhysicalFonts.get(candidate);
					if (pf != null) break;
				}
				if (pf != null) break;
			}
		}
		return pf;
	}

	/**
	 * A font size rounded to Word's 1/300 inch grid, which is the size Word draws at.
	 *
	 * <p>Measured on the two leader goldens: an 8pt label is written 7.92, an 11pt label
	 * 11.04, a 12pt one 12.00 and a 16pt one 16.08 - 33, 46, 50 and 67 cells, every one
	 * exact. It matters because the leader's step is the character's advance rounded to the
	 * same grid, so a step can turn on the size's own rounding: Arial's underscore is
	 * 1139/2048 em, which at Word's 11.04pt is 6.140pt = 25.58 cells and so Word's
	 * <b>26</b> = 6.24pt, where at a nominal 11pt it is 6.118 = 25.49 cells and 25 = 6.00pt.
	 * On {@code numbering-leader-kinds} that was the whole of the difference between our
	 * underscore run and Word's. The other kinds round the same either way (the dot 12.78
	 * or 12.79 cells, the hyphen 15.26 or 15.32).</p>
	 *
	 * <p>The grid is the device's ({@link org.docx4j.convert.out.DeviceResolution}): those goldens are a 300 dpi
	 * printer's, and on a 600 dpi one Word draws 8pt as 8.04 and 16 as 15.96 (round dpiaudit, da05).  Word for
	 * Mac's is 300.</p>
	 *
	 * @since 17.2.0 (CR-001 batch 48 item 2)
	 */
	private static double gridSizePt(double sizePt, boolean mac) {
		return org.docx4j.convert.out.DeviceResolution.nearestDot(sizePt,
				mac ? org.docx4j.convert.out.DeviceResolution.DEFAULT_DPI : org.docx4j.convert.out.DeviceResolution.dpi());
	}

	/**
	 * The width of a list block's label column: the numbering tab's own stop where the
	 * level declares one before {@code w:ind} left ({@link #numberingTabStopTwips}), the
	 * level's hanging indent where the label fits inside it (-1, which
	 * {@link Indent#setXslFOListBlock} reads as "the hanging indent"), and otherwise what
	 * {@code w:suff} says - the next tab stop past the label, the label plus one space, or
	 * the label itself.
	 *
	 * <p>&#xa7;2.8 took the tab-stop path only where the level has no hanging indent at all;
	 * a hanging indent narrower than the label was not covered, and the label overprinted
	 * the text.  Measured (CR-001 &#xa7;2.8): with {@code w:ind w:left="40" w:hanging="6"},
	 * a {@code w:tab w:pos="358"} and a "(%1)" label, Word puts "(" at x=56.66 and the
	 * text at 72.98 - the 358tw stop - where our 0.3pt label column produced
	 * "(M2i)tverpachtet".</p>
	 *
	 * @since 17.1.0
	 */
	/** How far past w:ind left the first line's text starts, where the level's label is wider than its hanging
	 *  indent and a tab follows it: the label column {@link #labelColumnTwips} worked out, less the hanging indent;
	 *  0 where the rule does not apply (no hanging indent, the label fits, or w:suff is not a tab).
	 *  @since 17.3.9 */
	static int wideLabelFirstLineAdvance(Indent indent, NumberingResult triple, int pdbs) {
		PPrBase.Ind ind = indent.getObject() instanceof PPrBase.Ind ? (PPrBase.Ind)indent.getObject() : null;
		if (ind==null || ind.getHanging()==null) return 0;
		int hanging = ind.getHanging().intValue();
		if (hanging < 0 || pdbs <= hanging) return 0;
		String suff = triple!=null && triple.getLvl()!=null && triple.getLvl().getSuff()!=null
				&& triple.getLvl().getSuff().getVal()!=null
				? triple.getLvl().getSuff().getVal() : "tab";
		return "tab".equals(suff) ? pdbs - hanging : 0;
	}

	private static int labelColumnTwips(WordprocessingMLPackage wmlPackage, Indent indent,
			PPr pPrDirect, NumberingResult triple, int numWidth, int spaceWidth) {

		PPrBase.Ind ind = indent.getObject() instanceof PPrBase.Ind ? (PPrBase.Ind)indent.getObject() : null;
		int hanging = (ind!=null && ind.getHanging()!=null) ? ind.getHanging().intValue() : -1;
		/* w:compat/w:doNotUseIndentAsNumberingTabStop, "Ignore Hanging Indent When Creating
		 * Tab Stop After Numbering" (ECMA-376-1 17.15.1), would send the label's text to
		 * the first real tab stop past the label rather than to the hanging indent.  It is
		 * deliberately NOT read: keying this rule on it was measured over the three corpora
		 * and every document it moved got worse, none better - eight of them, the largest
		 * losses 0.922 -> 0.778 and 0.855 -> 0.702 of Word's lines - so Word's own PDFs of
		 * documents that state the flag show the hanging indent standing anyway.  See
		 * word-layout-settings.md §4(d).  @since 17.1.0 */
		/* The label fits the hanging indent: the label column is the hanging indent, and a
		 * level tab stop which comes before w:ind left moves the FIRST line's text only
		 * (createListBlock writes that as the body block's own text-indent - Word keeps the
		 * paragraph's indent for the lines after it; see numberingTabStopTwips). */
		if (hanging >= numWidth) return -1;

		String suff = triple!=null && triple.getLvl()!=null && triple.getLvl().getSuff()!=null
				&& triple.getLvl().getSuff().getVal()!=null
				? triple.getLvl().getSuff().getVal() : "tab";
		if ("nothing".equals(suff)) return numWidth;
		// one space, measured in the label's own face (§2.8 counted 90 twips for it)
		if ("space".equals(suff)) return numWidth + Math.max(1, spaceWidth);
		return getDistanceToNextTabStop(indent.getNumberPosition(), numWidth,
				pPrDirect.getTabs(), wmlPackage.getMainDocumentPart().getDocumentSettingsPart());
	}
    
    
    /**
     * Use RunFontSelector result to set the correct font for the list item label.
     */
	/** The fonts {@link org.docx4j.convert.out.common.writer.SymbolMapper} knows. */
	private static final java.util.Set<String> SYMBOL_LABEL_FONTS = new java.util.HashSet<String>(
			java.util.Arrays.asList("Symbol", "Wingdings", "Wingdings 2", "Wingdings 3", "Webdings"));

	/**
	 * A bullet the level states as a code point of a symbol font, where run font selection
	 * did not map it (&#xa7;5.7).
	 *
	 * <p>{@code RunFontSelector.fontSelector} maps such a character to its Unicode
	 * equivalent and draws it in the substitute font that has the glyph - the same thing it
	 * does for a {@code w:sym} run - which is why most of these bullets are already right
	 * (a Wingdings 0xF0A7 comes out {@code &#x25AA;} in Noto Sans Symbols 2).  It is
	 * reached through the run's {@code w:rFonts/@w:hAnsi}, though, and a numbering label's
	 * comes from the level's {@code w:rPr}, which does not always survive to it: where it
	 * does not, the private-use code point reaches FOP unmapped, no installed face can draw
	 * it, and FOP paints its {@code NOT_FOUND} glyph, {@code #}.  Measured, Word's PDF has
	 * U+F0A8 in SymbolMT at x=144.05..297.82 where ours had {@code #} in Arimo at
	 * 144.00..297.54 - the geometry agreed and the glyph did not - and <b>923 lines of 116
	 * of the three corpora's 449 documents</b> carried such a {@code #}, none of which
	 * Word's own PDF has.
	 *
	 * <p>This is the fallback for exactly that case, and it can only fire there: a label
	 * which still holds a private-use character after run font selection is one the symbol
	 * path did not take.  Mapping every such label ahead of run font selection instead -
	 * &#xa7;5.7's first reading of the fix - was measured over the three corpora and is
	 * much worse: it bypasses the mapping that works, turning correct {@code &#x25AA;}
	 * labels into the missing-symbol box, and cost 0.025 of mean line parity on each
	 * corpus over 111 documents with no document improved.
	 *
	 * @param rendered the label as run font selection left it
	 * @param wmlPackage the document, for its mapper (null asks the installed fonts alone)
	 * @return the label to draw, mapped where this could map it
	 * @since 17.1.0; with the package since 17.3.1
	 */
	protected static String symbolLabelFallback(NumberingResult triple, String rendered, Element foListItemLabelBody,
			WordprocessingMLPackage wmlPackage) {

		if (rendered==null || rendered.isEmpty() || triple==null) return rendered;
		boolean unmapped = false;
		for (int i = 0; i < rendered.length(); i++) {
			char c = rendered.charAt(i);
			if (c >= '\uF000' && c <= '\uF8FF') { unmapped = true; break; }
		}
		if (!unmapped) return rendered; // run font selection mapped it, and chose the font
		String font = triple.getNumFont();
		if (font==null || !SYMBOL_LABEL_FONTS.contains(font)) return rendered;

		/* The real font, where this machine has it: the label keeps its own code points
		 * and is drawn in that face - which is what run font selection did where the
		 * level's font reached it (RunFontSelector.symbolRun, 17.3.1), and what it would
		 * have done where it did not.  @since 17.3.1 */
		org.docx4j.fonts.PhysicalFont real = org.docx4j.fonts.PhysicalFonts.getSymbolEncodedFace(font,
				wmlPackage==null ? null : wmlPackage.getFontMapper());
		if (real!=null) {
			boolean has = true;
			try {
				for (int i = 0; i < rendered.length() && has; i++) {
					char c = rendered.charAt(i);
					if (c >= '\uF000' && c <= '\uF8FF') has = org.docx4j.fonts.GlyphCheck.hasCodepoint(real, c);
				}
			} catch (java.util.concurrent.ExecutionException e) {
				has = false;
			}
			if (has) {
				foListItemLabelBody.setAttribute("font-family", real.getName());
				return rendered;
			}
		}

		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < rendered.length(); i++) {
			char c = rendered.charAt(i);
			String mapped = (c >= '\uF000' && c <= '\uF8FF')
					? org.docx4j.convert.out.common.writer.SymbolMapper.getUnicodeReplacementChar(font, (short)(c - 0xF000))
					: String.valueOf(c);
			if (mapped==null) {
				log.debug(font + " has no replacement for U+" + Integer.toHexString(c) + "; leaving the label alone");
				return rendered;
			}
			sb.append(mapped);
		}
		String mapped = sb.toString();

		org.docx4j.fonts.PhysicalFont pf = "Symbol".equals(font)
				? org.docx4j.fonts.PhysicalFonts.getSymbolFont()
				: org.docx4j.fonts.PhysicalFonts.getWDingsFont();
		org.docx4j.fonts.PhysicalFont pf2 = "Symbol".equals(font)
				? null : org.docx4j.fonts.PhysicalFonts.getWDingsFont2();
		try {
			if (pf!=null && org.docx4j.fonts.GlyphCheck.hasCodepoint(pf, mapped.codePointAt(0))) {
				// good, it is there
			} else if (pf2!=null && org.docx4j.fonts.GlyphCheck.hasCodepoint(pf2, mapped.codePointAt(0))) {
				pf = pf2;
			} else {
				log.debug("no substitute font has " + font + " " + mapped + "; leaving the label alone");
				return rendered;
			}
		} catch (java.util.concurrent.ExecutionException e) {
			log.error(e.getMessage(), e);
			return rendered;
		}
		foListItemLabelBody.setAttribute("font-family", pf.getName());
		return mapped;
	}

    protected static void applyRunFontSelection(DocumentFragment frag, Element foListItemLabelBody) {
		
		if (log.isDebugEnabled()) {
			log.debug(XmlUtils.w3CDomNodeToString(frag));
		}
		// eg <fo:inline xmlns:fo="http://www.w3.org/1999/XSL/Format" font-family="Times New Roman">1)</fo:inline>
		
		// Now get the attribute value
		if (frag!=null && frag.getFirstChild()!=null) {
			Attr attr = ((Element)frag.getFirstChild()).getAttributeNode("font-family");
			if (attr!=null) {
				foListItemLabelBody.setAttribute("font-family", attr.getValue());
			}
			// and its line pitch and document font (WordLayoutFixups.listLabelLines
			// sizes the item's first line from the label's metrics too, as Word does)
			for (String name : new String[] { "line-height", org.docx4j.fonts.RunFontSelector.HINT_FONT }) {
				Attr a = ((Element)frag.getFirstChild()).getAttributeNode(name);
				if (a!=null) foListItemLabelBody.setAttribute(name, a.getValue());
			}
		}
			
    }
    
	/**
	 * The length of the leader standing in for a tab at the start of a paragraph
	 * (nothing but tabs before it), as Word lays it out: from the first line's
	 * start to the next tab stop.  Stops are the paragraph's w:tabs (cleared
	 * ones excepted), the implicit stop a hanging indent makes at the left
	 * indent, and the document's default interval (w:defaultTabStop, 720 twips
	 * if absent), all measured from the left margin.  Measured on the Getting
	 * Started guide (CR-001 §6.10): its code blocks begin with tabs, and Word's
	 * text starts at 0.5in per tab.  A tab after text is not handled here
	 * (its start is not known before layout).
	 *
	 * @param precedingTabs how many tabs already began the paragraph
	 * @param precedingText how many text runs precede it (any: not a leading tab)
	 * @return the leader length such as "36pt", or "" when it does not apply
	 * @since 17.0.5
	 */
	public static String leadingTabLeaderLength(FOConversionContext context, PPr effectivePPr,
			int precedingTabs, int precedingText) {
		if (precedingText > 0 || effectivePPr == null) return "";
		int pos = firstLineStartTwips(effectivePPr);
		DocumentSettingsPart settings = null;
		try {
			settings = context.getWmlPackage().getMainDocumentPart().getDocumentSettingsPart();
		} catch (Exception e) {
			log.debug(e.getMessage());
		}
		int from = pos;
		int stop = pos;
		for (int i = 0; i <= precedingTabs; i++) {
			from = stop;
			stop = nextTabStop(stop, effectivePPr, settings);
		}
		if (stop <= from) return "";
		return org.docx4j.fonts.WordLineMetrics.format((stop - from) / 20.0);
	}

	/**
	 * Whether the tab which begins a paragraph reaches a stop only layout can settle:
	 * a centre, right or decimal one.
	 *
	 * <p>{@link #leadingTabLeaderLength} advances such a tab to the stop, which lays a
	 * right stop out as a left one - the text after the tab <i>begins</i> on the stop
	 * where Word makes it <i>end</i> there.  Measured on a corpus footer whose only
	 * content is {@code <w:tab w:val="right" w:pos="9356"/>} then "Page 1 von 2": Word
	 * ends that text at x=540.3, and a leader of the stop's full 467.8pt began it at
	 * 539.8, 46pt past the margin.  It went unnoticed while such a line merely
	 * overflowed; 17.1.0's rule that a tab which can reach no stop breaks the line turns
	 * the overflow into a wrap, and cost a footer line on every page of three documents.
	 * It is masked wherever the block is itself {@code text-align="right"}.
	 *
	 * <p>So such a tab takes the ordinary zero-length {@code docx4j-tab} leader instead,
	 * and {@code WordLineLayoutManager.tabWidth} gives it the stop less the width of the
	 * text it aligns - which is exactly what it does for a right stop anywhere else in
	 * the line.  A left stop (and the hanging indent's implicit stop, and the default
	 * grid, which are left) keeps the fixed leader: nothing about it depends on layout.
	 *
	 * @since 17.1.0
	 */
	static boolean leadingTabNeedsLayout(FOConversionContext context, PPr effectivePPr,
			int precedingTabs, int precedingText) {
		if (precedingText > 0 || effectivePPr == null) return false;
		if (effectivePPr.getTabs() == null || effectivePPr.getTabs().getTab().isEmpty()) return false;
		DocumentSettingsPart settings = null;
		try {
			settings = context.getWmlPackage().getMainDocumentPart().getDocumentSettingsPart();
		} catch (Exception e) {
			log.debug(e.getMessage());
		}
		int stop = firstLineStartTwips(effectivePPr);
		for (int i = 0; i <= precedingTabs; i++) {
			stop = nextTabStop(stop, effectivePPr, settings);
		}
		for (CTTabStop t : effectivePPr.getTabs().getTab()) {
			if (t.getPos() == null || STTabJc.CLEAR.equals(t.getVal())) continue;
			if (t.getPos().intValue() != stop) continue;
			return STTabJc.RIGHT.equals(t.getVal()) || STTabJc.CENTER.equals(t.getVal())
					|| STTabJc.DECIMAL.equals(t.getVal());
		}
		return false;
	}

	// ---------------------------------------------------------------- w:tab

	/**
	 * Whether a tab in the middle of a line can be laid out for real: the Word
	 * layout managers (org.docx4j.fop.wordlayout) must be on, since only they know
	 * the x at which the tab starts.  Without them a tab after text keeps the old
	 * stand-in of three no-break spaces.
	 *
	 * @since 17.0.5
	 */
	public static boolean realTabs() {
		return WordLayoutFixups.isEnabled() && WordLayoutFixups.extensionNamespace()!=null;
	}

	/** {@code docx4j.convert.out.fo.wordLayout.tocBreakBeforeTab}, default true: a
	 *  table-of-contents entry may break before its page number's tab, as Word's does
	 *  (see {@link #tabToFO}).  @since 17.3.1 */
	static boolean tocBreakBeforeTab() {
		return org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.tocBreakBeforeTab", true);
	}

	/** the FO leader standing in for a tab carries this, so the line manager can tell
	 *  it from a ptab or a fixed leading-tab leader (WordLayoutFixups moves it into the
	 *  docx4j: namespace).  @since 17.0.5 */
	static final String HINT_TAB = WordLayoutFixups.HINT_TAB;

	/** {@link #HINT_TAB} value marking the leader of a right {@code w:ptab}. @since 17.0.5 */
	public static final String TAB_PTAB_RIGHT = "ptab-right";

	/** {@link #HINT_TAB} value marking the leader of a centre {@code w:ptab}. @since 17.2.0 */
	public static final String TAB_PTAB_CENTER = "ptab-center";

	/** {@link #HINT_TAB} value marking a leading tab's fixed leader, which the renderer measures again only beside
	 *  an obstacle ({@link #fixedTabBesideObstacle()}).  @since 17.3.7 */
	public static final String TAB_FIXED = WordLayoutFixups.TAB_FIXED;

	/** Tests only: whether the renderer measures a leading tab's fixed leader again beside an obstacle, null to
	 *  ask it.  @since 17.3.7 */
	static Boolean fixedTabBesideObstacleForTest;

	/**
	 * Whether a leading tab's fixed leader is marked {@link #TAB_FIXED}: the renderer has the fork's
	 * {@link FopCapabilities.Capability#FIXED_TAB_BESIDE_OBSTACLE}.  A renderer without it takes any mark for a
	 * tab it lays out itself, so the mark waits for the hook.  @since 17.3.7
	 */
	static boolean fixedTabBesideObstacle() {
		if (fixedTabBesideObstacleForTest != null) return fixedTabBesideObstacleForTest;
		return FopCapabilities.has(FopCapabilities.Capability.FIXED_TAB_BESIDE_OBSTACLE);
	}

	/**
	 * The FO for a right {@code w:ptab}, for both pathways.
	 *
	 * <p>A right ptab is a right tab stop at the end of the line - the right page
	 * margin or the paragraph's right indent, which come to the same thing in the
	 * line manager's coordinates - so with the Word layout managers on it is a
	 * zero-length {@code fo:leader} marked {@code docx4j-tab=ptab-right}, and the
	 * line manager advances it to the end of the line less the width of the text
	 * that follows it.  Until 17.0.5 it was a stretching leader; FOP expands one
	 * only on a justified last line, and its optimum has to stay small or the line
	 * measures over-full and breaks - so the text after the tab advanced by the
	 * optimum instead of reaching the margin.</p>
	 *
	 * @since 17.0.5
	 */
	public static DocumentFragment ptabToFO(FOConversionContext context) {
		return ptabToFO(context, TAB_PTAB_RIGHT);
	}

	/**
	 * As {@link #ptabToFO(FOConversionContext)}, for a <b>centre</b> {@code w:ptab} as
	 * well: {@code kind} is {@link #TAB_PTAB_RIGHT} or {@link #TAB_PTAB_CENTER}.
	 *
	 * <p>A centre ptab is a centre tab stop at the middle of the line. Until 17.2.0 only
	 * the right one was written and a centre one produced nothing at all, so the field it
	 * should have centred ran straight on from the field before it. Measured on a corpus
	 * document whose running head is the three-field
	 * {@code text &lt;ptab center&gt; text &lt;ptab right&gt; text} shape Word's own header
	 * gallery writes: Word centres the middle field on x=297.75, the exact centre of the
	 * page, and docx4j started it at x=158.1 where the first field ended - 95.7pt short,
	 * with the two fields' text touching, on every one of the document's 35 pages. The
	 * right ptab beside it was already landing to 0.1pt.</p>
	 *
	 * <p>Without the Word layout managers both kinds keep the stretching leader they had,
	 * which centres nothing; there is nothing to defer to there.</p>
	 *
	 * @since 17.2.0
	 */
	public static DocumentFragment ptabToFO(FOConversionContext context, String kind) {

		Document d;
		try {
			d = XmlUtils.getNewDocumentBuilder().newDocument();
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return null;
		}
		DocumentFragment df = d.createDocumentFragment();
		Element leader = d.createElementNS(XSL_FO, "fo:leader");
		leader.setAttribute("leader-pattern", "space");
		leader.setAttribute("leader-alignment", "reference-area");
		if (realTabs()) {
			leader.setAttribute("leader-length", "0pt");
			leader.setAttribute(HINT_TAB, kind == null ? TAB_PTAB_RIGHT : kind);
		} else {
			// legacy (docx4j.convert.out.fo.wordLayout=false): a stretching leader,
			// with text-align-last="justify" from createBlockForPPr's leader check
			leader.setAttribute("leader-length.minimum", "12pt");
			leader.setAttribute("leader-length.maximum", "100%");
			leader.setAttribute("leader-length.optimum", "12pt");
		}
		df.appendChild(leader);
		return df;
	}

	/**
	 * The FO for a {@code w:tab}, for both pathways.
	 *
	 * <p>With the Word layout managers on, every tab becomes a zero-length
	 * {@code fo:leader} marked {@code docx4j-tab}; the line manager gives it the width
	 * from the x it starts at to the tab stop it reaches (the stops travel on the
	 * paragraph's block, see {@link #applyTabStopHints}).  The leader's pattern is the
	 * stop's leader: {@code dots} for a dot leader (FOP repeats the font's own dot, as
	 * Word does; a {@code rule} with {@code rule-style="dotted"} draws square dots at
	 * the rule thickness instead), {@code rule} for a hyphen/underscore/heavy leader,
	 * else {@code space}.  Which stop a tab reaches is not known before layout, so the
	 * pattern is the paragraph's own ({@link #tabLeaderPattern}) and the line manager
	 * decides, from the stop the tab actually reaches, whether to keep it, blank it or
	 * replace it.
	 *
	 * <p>Without them, a tab that begins a paragraph is still a fixed leader
	 * ({@link #leadingTabLeaderLength}), and any other tab the old three no-break
	 * spaces.
	 *
	 * @param precedingTabs how many tabs precede this one in the paragraph
	 * @param precedingText how many text runs precede it (0: nothing but tabs so far)
	 * @since 17.0.5
	 */
	public static DocumentFragment tabToFO(FOConversionContext context, PPr effectivePPr, RPr rPr,
			int precedingTabs, int precedingText) {
		return tabToFO(context, effectivePPr, rPr, precedingTabs, precedingText, 0);
	}

	/**
	 * As {@link #tabToFO(FOConversionContext, PPr, RPr, int, int)}, knowing how many tabs
	 * follow this one in its paragraph, which is what decides whether a tab in a
	 * table-of-contents entry is the one that reaches the entry's right dot-leader stop.
	 *
	 * <p>A TOC entry for a numbered heading is {@code number &lt;tab&gt; title
	 * &lt;tab&gt; page}, and its style declares one stop: the right dot-leader stop at
	 * the margin. Word sends the <b>first</b> tab to whatever stop lies before that one -
	 * in the corpus, the implicit stop a hanging indent makes at the left indent - and an
	 * implicit stop draws no leader; only the second tab reaches the dot stop. docx4j
	 * gave the stretching dot leader to <i>every</i> tab of such a paragraph, so the
	 * first one drew a run of dots from the number to the title and pushed the title onto
	 * a second line: measured on a corpus document (CR-001 batch 43, M21) whose 280
	 * {@code toc 2} entries are that shape with {@code w:ind w:left="624"
	 * w:hanging="624"} and {@code &lt;w:tab w:val="right" w:leader="dot" w:pos="9627"/&gt;},
	 * Word sets the whole entry on one baseline with a pitch of 15.9pt and ours took two
	 * lines at 34.2 - two pages of that document.
	 *
	 * <p>Which stop a tab reaches is not knowable before layout, and the ordinary path
	 * already defers exactly that: a zero-length {@code docx4j-tab} leader whose pattern
	 * the line manager keeps, blanks or replaces from the stop the tab actually reaches
	 * ({@code WordLineLayoutManager}, {@code LBP.setLeaderPattern}), with the width an
	 * unresolved {@code fo:page-number-citation} loses charged to the tab
	 * ({@code pageNumberTabs}). So only the paragraph's <b>last</b> tab keeps the
	 * stretching leader now; every earlier one takes the ordinary path. With the Word
	 * layout managers off there is nothing to defer to, and the old behaviour stands.
	 *
	 * <p>Two corpus documents settle the discriminator between them, and it is the
	 * <b>hanging indent</b>. In the first, whose {@code toc 2} style carries
	 * {@code w:ind w:left="624" w:hanging="624"}, the number's tab reaches the implicit
	 * stop that hanging indent makes at the left indent, and Word paints no dots: its
	 * entry reads {@code 4.86 Constante} from x=70.82 to 154.14. In the second, whose
	 * {@code toc 1} style carries no {@code w:ind} at all, there is no stop before the dot
	 * stop, the number's tab reaches the dot stop itself, and Word <i>does</i> paint the
	 * dots: its entry reads {@code ................2.4.2 Output...}. So the test is
	 * whether a stop lies between the line's start and the dot stop, not which tab it is.
	 *
	 * @param followingTabs how many tabs follow this one in the paragraph
	 * @since 17.2.0
	 */
	public static DocumentFragment tabToFO(FOConversionContext context, PPr effectivePPr, RPr rPr,
			int precedingTabs, int precedingText, int followingTabs) {

		Document d;
		try {
			d = XmlUtils.getNewDocumentBuilder().newDocument();
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return null;
		}
		DocumentFragment df = d.createDocumentFragment();
		String fontFamily = getFontFamily(context, effectivePPr, rPr);

		// A table of contents (the first stop right-aligned with a dot leader) keeps the
		// stretching leader it has always had: its stop is the right margin, so FOP's own
		// text-align-last="justify" puts the number there — and, unlike a leader of a
		// width we fix now, that leader absorbs the width an unresolved
		// fo:page-number-citation loses when it resolves ("MMM" while the line is
		// measured), which is how the page numbers of a TOC line up at all.
		// ... and only for a tab which reaches that stop.  See this method's javadoc.
		if (isTocDotLeader(effectivePPr)
				&& (!realTabs() || !tocTabStopsShort(context, effectivePPr, precedingTabs, precedingText, followingTabs))) {
			Element foLeader = d.createElementNS(XSL_FO, "fo:leader");
			/* The leader is as wide as the gap Word leaves, and no width of its own is
			 * preferred: measured on Word's PDF of a 222-page corpus report, its TOC
			 * leader runs are 7.55pt to 436.82pt wide (282 runs over twelve pages,
			 * median 148.13), of which 35 are narrower than the 40pt this asked for as
			 * its optimum and four narrower than the 12pt it asked for as a minimum - so
			 * an entry whose leader had less than 12pt of room could not be set on one
			 * line at all, and Knuth broke it in two.  A natural width of zero with the
			 * whole remainder to stretch into is what "fill the gap" means, and the
			 * justified last line still puts the number at the stop.
			 * @since 17.2.0 (CR-001 batch 48 item 5) */
			foLeader.setAttribute("leader-length.minimum",  "0pt");
			foLeader.setAttribute("leader-length.maximum",  "100%");
			foLeader.setAttribute("leader-length.optimum",  "0pt");
			foLeader.setAttribute("leader-pattern",  "dots");
			if (fontFamily.length()>0) foLeader.setAttribute("font-family", fontFamily);
			/* It is not a tab the line manager lays out - the justification gives it its
			 * width - but its characters are still Word's leader characters, and Word puts
			 * those on its 1/300 inch grid anchored on the page edge.  The mark tells the
			 * line manager's grid pass which leaders are its business.  @since 17.2.0 */
			foLeader.setAttribute(WordLayoutFixups.HINT_TOC_LEADER, "dot");
			/* Word writes the partial cell at each end of a leader run as a space glyph -
			 * measured on a corpus document's entries, its space is at x=139.730 and its
			 * first dot at 140.450 - and the line manager writes that space for a tab it
			 * lays out itself (WordLayoutCustomizer.tabSpaces).  A stretching leader does
			 * NOT get one: two spaces in the FO cost a 222-page corpus report a page
			 * (223 -> 224) and 119 matched lines, and they buy nothing, because the
			 * harness's own leader-run normalisation already swallows the whitespace at
			 * each end of a run (PdfLayout.Line.LEADER_RUN).  Measured, CR-001 batch 45. */
			/* Word breaks a line at the tab: where the page number does not fit after the
			 * entry's text, the tab goes down with it and its dots run on the next line from
			 * the indent.  FOP allows no break before a leader, so the entry broke inside its
			 * text instead (a long token taken down to the number) or ran the number past the
			 * margin with no dots.  A zero-width space is the break; it leaves no glyph and no
			 * width (TextLayoutManager adds no zero-width space to the text area), and the
			 * line manager's greedy breaking takes it only when the number does not fit.
			 * Measured on corpus document 11657's 222 contents entries: Word's entry 4.43
			 * "Constante" / "«...type»" / "...... 63" where ours was "«...type»63" over the
			 * margin, and 4.46 "Constante «...type»" / "...... 65".  @since 17.3.1 */
			if (realTabs() && tocBreakBeforeTab()) df.appendChild(d.createTextNode("\u200b"));
			df.appendChild(foLeader);
			return df;
		}

		if (realTabs()) {
			// a tab before any text which reaches a left stop is already right without the
			// layout managers, and nothing about it depends on them; leave it a fixed
			// leader.  One reaching a centre/right/decimal stop does depend on them: the
			// text it aligns has to be measured first (see leadingTabNeedsLayout)
			String leadingLength = leadingTabNeedsLayout(context, effectivePPr, precedingTabs, precedingText)
					? "" : leadingTabLeaderLength(context, effectivePPr, precedingTabs, precedingText);
			/* ... unless the paragraph's stops draw a leader.  A fixed leader is written
			 * leader-pattern="space" and paints nothing, so a paragraph which opens with a
			 * tab to a stop with a leader had none: measured on the tab-leader-kinds
			 * golden, Word paints its leading dot, middleDot, hyphen, underscore and heavy
			 * runs from the margin and ours painted five empty lines.  Such a tab takes the
			 * layout path instead, where the line manager gives it both its width and the
			 * leader of the stop it reaches.  @since 17.2.0 */
			if (leadingLength.length() > 0 && !"space".equals(tabLeaderPattern(effectivePPr))) {
				leadingLength = "";
			}
			Element leader = d.createElementNS(XSL_FO, "fo:leader");
			if (leadingLength.length()>0) {
				leader.setAttribute("leader-pattern", "space");
				leader.setAttribute("leader-length", leadingLength);
				/* Its length assumes the line starts at the paragraph's start.  Beside an obstacle the
				 * line can start in a segment past it, and Word then measures the tab from the margin,
				 * the stops under the object skipped (round fop-cr024-bothsides-r4: K1 288.1 where the
				 * length gave 292.0; K2's stop at 226.8pt 298.9, not 482.8).  The mark lets the renderer
				 * measure it again there, from the block's stops, which it then gets (containsTabLeader);
				 * on every other line the length stands.  @since 17.3.7 */
				if (fixedTabBesideObstacle()) leader.setAttribute(HINT_TAB, TAB_FIXED);
			} else {
				leader.setAttribute("leader-length", "0pt");
				leader.setAttribute("leader-pattern", tabLeaderPattern(effectivePPr));
				// Word's dots sit on a fixed grid, every line's dots in the same columns;
				// leader-alignment="reference-area" asks for that.  (FOP 2.11 reads the
				// property only in its RTF renderer, so this is inert in PDF output; the
				// dots start at the leader's own left edge.)
				leader.setAttribute("leader-alignment", "reference-area");
				leader.setAttribute(HINT_TAB, "1");
			}
			if (fontFamily.length()>0) leader.setAttribute("font-family", fontFamily);
			df.appendChild(leader);
			return df;
		}

		// legacy (docx4j.convert.out.fo.wordLayout=false)
		String length = leadingTabLeaderLength(context, effectivePPr, precedingTabs, precedingText);
		if (length.length()>0) {
			Element leader = d.createElementNS(XSL_FO, "fo:leader");
			leader.setAttribute("leader-pattern", "space");
			leader.setAttribute("leader-length", length);
			if (fontFamily.length()>0) leader.setAttribute("font-family", fontFamily);
			df.appendChild(leader);
			return df;
		}
		Element inline = d.createElementNS(XSL_FO, "fo:inline");
		if (fontFamily.length()>0) inline.setAttribute("font-family", fontFamily);
		inline.setTextContent("   ");
		df.appendChild(inline);
		return df;
	}

	/** XSLT form of the above (the direct pPr, resolved here). @since 17.0.5 */
	public static DocumentFragment tabToFO(FOConversionContext context, NodeIterator pPrNodeIt,
			NodeIterator rPrNodeIt, int precedingTabs, int precedingText) {
		return tabToFO(context, pPrNodeIt, rPrNodeIt, precedingTabs, precedingText, 0);
	}

	/** XSLT form of the above, with the tabs that follow this one. @since 17.2.0 */
	public static DocumentFragment tabToFO(FOConversionContext context, NodeIterator pPrNodeIt,
			NodeIterator rPrNodeIt, int precedingTabs, int precedingText, int followingTabs) {

		PPr pPr = null;
		RPr rPr = null;
		try {
			Node n = pPrNodeIt == null ? null : pPrNodeIt.nextNode();
			if (n != null) pPr = (PPr) XmlUtils.unwrap(XmlUtils.unmarshal(n));
			pPr = context.getPropertyResolver().getEffectivePPr(pPr, context.getCellContext());
			Node r = rPrNodeIt == null ? null : rPrNodeIt.nextNode();
			if (r != null) rPr = (RPr) XmlUtils.unwrap(XmlUtils.unmarshal(r));
		} catch (Exception e) {
			log.warn("Couldn't resolve pPr for a tab: " + e.getMessage());
		}
		return tabToFO(context, pPr, rPr, precedingTabs, precedingText, followingTabs);
	}

	/**
	 * {@code docx4j.convert.out.fo.wordLayout.tocStretchingLeader}: whether a
	 * table-of-contents entry keeps the stretching {@code fo:leader} and
	 * {@code text-align-last="justify"} docx4j gave it before 17.1.0, rather than being
	 * laid out against its tab stops like any other tab.
	 *
	 * <p>The stretching leader was kept for one reason: FOP measures an unresolved
	 * {@code fo:page-number-citation} as the placeholder "MMM", and only a leader that
	 * can stretch gives that width back when the citation resolves.  17.1.0 moves the
	 * difference to the tab itself ({@code TabPageNumberWidth}, &#xa7;4.4), so a resolved
	 * tab now lands on its stop too - and it gets the dot grid's phase with it, which a
	 * stretching leader cannot have: its width is settled by FOP's justification, after
	 * the line manager has been and gone, so its dots begin on the text where Word's
	 * begin on the reference area's grid.  Measured over the corpora, 18 documents and
	 * about 797 lines carry that shape.</p>
	 *
	 * <p><b>Measured, and it is a wash</b>, which is why the default is still the
	 * stretching leader.  On the corpus document with the most of them (98 entries),
	 * Word's first dot on five consecutive entries is at 132.05 / 126.77 / 248.26 /
	 * 190.15 / 142.61; the stretching leader puts it at 132.45 / 126.07 / 249.59 /
	 * 190.92 / 143.24 (mean error 0.77pt) and the resolved tab at 132.00 / 127.00 /
	 * 247.00 / 189.50 / 144.50 (0.82pt).  Line parity did not move on any of the four
	 * documents holding the most of them (0.8494, 0.7651, 0.9212 unchanged, 0.9240 ->
	 * 0.9220).  The parity these lines had been losing was the harness pairing them on
	 * a dot count, which its leader-run normalisation now settles.</p>
	 *
	 * @since 17.1.0
	 */
	static boolean tocStretchingLeader() {
		return org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.tocStretchingLeader", true);
	}

	/**
	 * Whether this tab of a table-of-contents entry stops <em>short</em> of the entry's
	 * right dot-leader stop, and so must not take its leader.
	 *
	 * <p>Two things have to hold. The tab must be followed by another tab in the
	 * paragraph - the last tab of an entry is the page-number tab and always reaches the
	 * dot stop. And the stop it reaches, walked from the first line's start with
	 * {@link #nextTabStop} (which knows the explicit stops, the implicit stop a hanging
	 * indent makes at the left indent, and the default grid), must lie before the dot
	 * stop. That walk assumes each tab advances one stop, which is all that can be known
	 * before layout; the {@code followingTabs} half keeps it from ever taking the leader
	 * off the tab that carries the page number.</p>
	 *
	 * <p>A <b>leading</b> tab (nothing but tabs and fields before it) is the exception to the
	 * first condition: the walk from the line's start is exact for it, and it is no page-number
	 * tab.  Measured on corpus document 7235, whose check-box paragraphs ({@code FORMCHECKBOX
	 * <tab> text}) are in a style whose first stop is right-aligned with dots and which hangs
	 * 284 twips: Word sends the tab to the hanging indent's stop and starts the text there, where
	 * the stretching leader started each line 14.2pt to the left and stretched its last line
	 * across the column; with the tab laid out, 0.6544 -> 0.8481 (ledger8 item 10).
	 * @since 17.3.1</p>
	 *
	 * @since 17.2.0
	 */
	static boolean tocTabStopsShort(FOConversionContext context, PPr effectivePPr,
			int precedingTabs, int precedingText, int followingTabs) {
		if (followingTabs <= 0 && precedingText > 0) return false;
		CTTabStop dotStop = effectivePPr.getTabs().getTab().get(0);
		if (dotStop.getPos() == null) return false;
		DocumentSettingsPart settings = null;
		try {
			settings = context.getWmlPackage().getMainDocumentPart().getDocumentSettingsPart();
		} catch (Exception e) {
			log.debug(e.getMessage());
		}
		int stop = firstLineStartTwips(effectivePPr);
		for (int i = 0; i <= precedingTabs; i++) {
			stop = nextTabStop(stop, effectivePPr, settings);
		}
		return stop < dotStop.getPos().intValue();
	}

	/** The table-of-contents shape: the paragraph's first tab stop is right-aligned
	 *  with a dot leader.  Its tabs are rendered as a stretching dot leader with
	 *  text-align-last="justify", not laid out against the stops; see
	 *  {@link #tabToFO}.  @since 17.0.5 */
	static boolean isTocDotLeader(PPr pPr) {
		if (!tocStretchingLeader()) return false;
		if (pPr==null || pPr.getTabs()==null || pPr.getTabs().getTab().isEmpty()) return false;
		CTTabStop tabStop = pPr.getTabs().getTab().get(0);
		return tabStop!=null
				&& STTabJc.RIGHT.equals(tabStop.getVal())
				&& org.docx4j.wml.STTabTlc.DOT.equals(tabStop.getLeader());
	}

	/**
	 * For a table-of-contents entry keeping the stretching leader, its own right dot
	 * stop, in twips from the left margin, as {@code docx4j-toc-stop} on the block.
	 *
	 * <p>A stretching leader stretches to the block's end-indent, which is the
	 * paragraph's right <em>indent</em>; Word stretches it to the stop the tab reaches,
	 * and where that stop lies outside the text column Word lets the entry overhang the
	 * margin.  Measured on an A4 document with 72pt margins - a right edge at x=523.35 -
	 * whose TOC1 style declares {@code <w:tab w:val="right" w:leader="dot" w:pos="9350"/>}
	 * (x=539.5): every one of Word's 308 entry lines ends at 539.6 where ours ended at
	 * 523.3, and being 16.2pt short of Word's measure six entries took two lines where
	 * Word takes one.  9 documents of three corpora have a TOC stop more than 2pt from
	 * their text column.  {@link WordLayoutFixups#tocLeaderEndIndent} does the sum, since
	 * the page masters are what the text column has to be measured against.</p>
	 *
	 * @since 17.1.0
	 */
	static void applyTocStopHint(Element foBlockElement, PPr pPr) {
		if (!isTocDotLeader(pPr)) return;
		CTTabStop stop = pPr.getTabs().getTab().get(0);
		if (stop.getPos() == null) return;
		foBlockElement.setAttribute(WordLayoutFixups.HINT_TOC_STOP, stop.getPos().toString());
	}

	/**
	 * The leader FOP is to build the area for: "dots", "rule" or "space".
	 *
	 * <p>Which stop a tab reaches is decided at layout time, so the pattern cannot be
	 * chosen per tab here.  Every tab of the paragraph therefore gets the paragraph's
	 * own leader - the first non-clear stop that draws one - and the line manager
	 * blanks the leader of a tab whose resolved stop draws none, or replaces it where
	 * the resolved stop draws the other kind ({@code LBP.setLeaderPattern}).  The
	 * paragraph's stops, on its block as docx4j:tabs, are the single source of truth;
	 * this only decides which area FOP builds, and an unused one costs nothing (a
	 * leader of no width paints no dots).
	 *
	 * <p>Until 17.1.0 the n-th tab took the n-th stop's leader, which lost the dots of
	 * every TOC entry whose tab count differs from its stop count.
	 *
	 * @since 17.1.0
	 */
	private static String tabLeaderPattern(PPr pPr) {

		if (pPr==null || pPr.getTabs()==null) return "space";
		for (CTTabStop t : pPr.getTabs().getTab()) {
			if (t.getPos()==null || STTabJc.CLEAR.equals(t.getVal())) continue;
			String pattern = leaderPattern(t.getLeader());
			if (!"space".equals(pattern)) return pattern;
		}
		return "space";
	}

	private static String leaderPattern(org.docx4j.wml.STTabTlc leader) {
		if (leader==null) return "space";
		switch (leader) {
		case DOT:
		case MIDDLE_DOT:
			return "dots";
		case HYPHEN:
		case UNDERSCORE:
		case HEAVY:
			return "rule";
		default:
			return "space";
		}
	}

	/**
	 * The paragraph's tab stops, for the line manager, as hints on its block:
	 * {@code docx4j-tabs} = {@code pos:align:leader;...} in twips from the left
	 * margin (custom stops, {@code w:val="clear"} ones included so they can clear
	 * the defaults), {@code docx4j-tab-default} the default interval
	 * ({@code w:defaultTabStop}, 720 twips if absent) and {@code docx4j-tab-ind} =
	 * {@code left:firstLineOffset}, the paragraph's left indent and what its first
	 * line adds to it (a negative offset is a hanging indent, which makes an implicit
	 * stop at the left indent).
	 *
	 * @since 17.0.5
	 */
	static void applyTabStopHints(Element foBlockElement, PPr pPr, PPrBase.Ind numberingInd,
			DocumentSettingsPart settings) {

		StringBuilder sb = new StringBuilder();
		if (pPr!=null && pPr.getTabs()!=null) {
			for (CTTabStop t : pPr.getTabs().getTab()) {
				if (t.getPos()==null) continue;
				if (sb.length()>0) sb.append(';');
				sb.append(t.getPos().intValue()).append(':')
					.append(t.getVal()==null ? "left" : t.getVal().value()).append(':')
					.append(t.getLeader()==null ? "none" : t.getLeader().value());
			}
		}
		foBlockElement.setAttribute(WordLayoutFixups.HINT_TABS, sb.toString());
		foBlockElement.setAttribute(WordLayoutFixups.HINT_TAB_DEFAULT, Integer.toString(defaultTabStop(settings)));
		PPrBase.Ind ind = numberingInd!=null ? numberingInd : (pPr==null ? null : pPr.getInd());
		int left = 0, firstLine = 0;
		if (ind!=null) {
			left = ind.getLeft()!=null ? ind.getLeft().intValue()
					: ind.getStart()!=null ? ind.getStart().intValue() : 0;
			if (ind.getHanging()!=null) firstLine = -ind.getHanging().intValue();
			else if (ind.getFirstLine()!=null) firstLine = ind.getFirstLine().intValue();
		}
		foBlockElement.setAttribute(WordLayoutFixups.HINT_TAB_IND,
				left + ":" + firstLine + ":" + decimalSymbol(settings));
	}

	/** w:decimalSymbol, which a decimal tab stop aligns on; "." if it is not set. */
	private static String decimalSymbol(DocumentSettingsPart settings) {
		try {
			if (settings!=null && settings.getJaxbElement()!=null
					&& settings.getJaxbElement().getDecimalSymbol()!=null
					&& settings.getJaxbElement().getDecimalSymbol().getVal()!=null
					&& settings.getJaxbElement().getDecimalSymbol().getVal().length()>0) {
				return settings.getJaxbElement().getDecimalSymbol().getVal().substring(0, 1);
			}
		} catch (Exception e) {
			log.debug(e.getMessage());
		}
		return ".";
	}

	/** w:defaultTabStop, or 720 twips (Word's own default) when it is absent. @since 17.0.5 */
	static int defaultTabStop(DocumentSettingsPart settings) {
		try {
			if (settings!=null && settings.getJaxbElement()!=null
					&& settings.getJaxbElement().getDefaultTabStop()!=null
					&& settings.getJaxbElement().getDefaultTabStop().getVal()!=null) {
				int v = settings.getJaxbElement().getDefaultTabStop().getVal().intValue();
				if (v > 0) return v;
			}
		} catch (Exception e) {
			log.debug(e.getMessage());
		}
		return 720;
	}

	/** whether the paragraph's content holds a tab we laid out as a leader */
	private static boolean containsTabLeader(Node n) {
		if (n==null) return false;
		if (n instanceof Element && ((Element)n).hasAttribute(WordLayoutFixups.HINT_TAB)) return true;
		// a tab after a check box is laid out from where the box ends (WordLayoutFixups.tabsAfterCheckBoxes)
		if (n instanceof Element && WordLayoutFixups.CHECK_BOX_CLASS.equals(((Element)n).getAttribute("class"))) return true;
		for (Node c = n.getFirstChild(); c!=null; c = c.getNextSibling()) {
			if (containsTabLeader(c)) return true;
		}
		return false;
	}

	/** XSLT form of the above (the direct pPr, resolved here). @since 17.0.5 */
	public static String leadingTabLeaderLength(FOConversionContext context, NodeIterator pPrNodeIt,
			int precedingTabs, int precedingText) {
		if (precedingText > 0) return "";
		PPr pPr = null;
		try {
			Node n = pPrNodeIt == null ? null : pPrNodeIt.nextNode();
			if (n != null) pPr = (PPr) XmlUtils.unwrap(XmlUtils.unmarshal(n));
			pPr = context.getPropertyResolver().getEffectivePPr(pPr, context.getCellContext());
		} catch (Exception e) {
			log.warn("Couldn't resolve pPr for a leading tab: " + e.getMessage());
			return "";
		}
		return leadingTabLeaderLength(context, pPr, precedingTabs, precedingText);
	}

	/** where the first line's text starts, in twips from the left margin */
	static int firstLineStartTwips(PPr pPr) {
		PPrBase.Ind ind = pPr == null ? null : pPr.getInd();
		if (ind == null) return 0;
		int left = ind.getLeft() != null ? ind.getLeft().intValue()
				: ind.getStart() != null ? ind.getStart().intValue() : 0;
		if (ind.getHanging() != null) return left - ind.getHanging().intValue();
		if (ind.getFirstLine() != null) return left + ind.getFirstLine().intValue();
		return left;
	}

	/** the first tab stop after pos (twips), as Word finds it: a custom stop (or a
	 *  hanging indent's) clears the default stops before it; the default interval
	 *  resumes beyond the last of them */
	static int nextTabStop(int pos, PPr pPr, DocumentSettingsPart settings) {
		int best = Integer.MAX_VALUE;
		if (pPr != null && pPr.getTabs() != null) {
			for (CTTabStop t : pPr.getTabs().getTab()) {
				if (t.getPos() == null || STTabJc.CLEAR.equals(t.getVal())) continue;
				int p = t.getPos().intValue();
				if (p > pos && p < best) best = p;
			}
		}
		PPrBase.Ind ind = pPr == null ? null : pPr.getInd();
		if (ind != null && ind.getHanging() != null) {
			int left = ind.getLeft() != null ? ind.getLeft().intValue()
					: ind.getStart() != null ? ind.getStart().intValue() : 0;
			if (left > pos && left < best) best = left;
		}
		if (best < Integer.MAX_VALUE) return best;
		int defaultTab = defaultTabStop(settings);
		return pos < 0 ? 0 : (pos / defaultTab + 1) * defaultTab;
	}

    /**
     * A w:rFonts which names no font at all: only w:hint (or nothing), which says how to
     * choose between the fonts it does not state.  Such an element is not a font of its
     * own, so whatever carries it inherits the font it would otherwise have.
     *
     * @since 17.1.0
     */
    static boolean namesNoFont(org.docx4j.wml.RFonts rFonts) {
		if (rFonts==null) return false;
		return rFonts.getAscii()==null && rFonts.getHAnsi()==null
				&& rFonts.getCs()==null && rFonts.getEastAsia()==null
				&& rFonts.getAsciiTheme()==null && rFonts.getHAnsiTheme()==null
				&& rFonts.getCstheme()==null && rFonts.getEastAsiaTheme()==null;
    }

    protected static int getDistanceToNextTabStop( int pos, int numWidth, Tabs pprTabs, DocumentSettingsPart settings) {

		int pdbs = 0; 
		/* ECMA-376-1 17.15.1.25: a document with no w:defaultTabStop has stops every 720
		 * twips, which is what Word writes into every document it saves.  This read 360
		 * until 17.2.0, and a generated document with no settings entry sent the text
		 * after a wide label to a half-inch stop no default stop exists at: measured on
		 * the list-label-width golden, a 22-character label ending at 2374 twips has its
		 * text at 2880 in Word (216.10pt) where 360 gave 2520 (198.00pt).  @since 17.2.0 */
		int defaultTab = 720;
		if (pprTabs!=null
				&& pprTabs.getTab()!=null
				&& pprTabs.getTab().size()>0) {

			/* The nearest stop past the label, which is the first in *position* order:
			 * a w:tabs need not be sorted, and a w:val="clear" entry is not a stop at
			 * all - it removes the inherited one at that position (ECMA-376 17.3.1.37).
			 * Measured on a document whose numbered paragraph carries
			 * <w:tabs><w:tab w:val="clear" w:pos="9072"/><w:tab w:val="left"
			 * w:pos="4536"/>...: the label came out 453.6pt wide (the cleared stop, and
			 * the first in document order) where Word's list text starts at 19.85pt.
			 * @since 17.1.0 */
			int best = Integer.MAX_VALUE;
			for ( CTTabStop tabStop : pprTabs.getTab() ) {
					if (tabStop.getPos()==null) continue;
					if (STTabJc.CLEAR.equals(tabStop.getVal())) continue;
					int p = tabStop.getPos().intValue();
					if (p > (pos + numWidth) && p < best) best = p;
			}
			if (best < Integer.MAX_VALUE) {
				log.debug("tab stop: using specified");
				return best - pos;
			}

		}
		
		// The default tabs continue to apply after the specified ones
		if (settings!=null
				&& settings.getJaxbElement().getDefaultTabStop()!=null ) {
			CTTwipsMeasure twips = settings.getJaxbElement().getDefaultTabStop();
			defaultTab = twips.getVal().intValue();
			
			if (defaultTab>0) {
				log.debug("tab stop: using default from docx");
				int tabNUmber = (int)Math.floor((pos+numWidth)/defaultTab);
				int nextTabPos = defaultTab*(tabNUmber+1);
				return nextTabPos - pos;
			}
		}

		log.debug("tab stop: assuming default tab 720");
		int tabNUmber = (int)Math.floor((pos+numWidth)/defaultTab);
		int nextTabPos = defaultTab*(tabNUmber+1);
		return nextTabPos - pos;
    }

	private static void createFoAttributes(OpcPackage opcPackage, PPr pPr, Element foBlockElement, boolean inList, boolean ignoreBorders){
		
		List<Property> properties = PropertyFactory.createProperties(opcPackage, pPr);
		
		for( Property p :  properties ) {
			if (p!=null) {
				
				if (ignoreBorders &&
						((p instanceof PBorderTop)
								|| (p instanceof PBorderBottom))) {
					continue;
				}
								
				if (inList && !(p instanceof Indent) ) { 
					// Don't set start-indent in 
					// fo:list-item-body/fo:block.
					// This has to be handled above using something like 
					//  <fo:list-block provisional-distance-between-starts="0.5in" start-indent="2in">
					p.setXslFO(foBlockElement);
				} else if (!inList) {
					p.setXslFO(foBlockElement);
				}
			}
		}
		
		if (pPr==null) return;
		
		// Special case, since bidi is translated to align right
		// Handle interaction between w:pPr/w:bidi and w:pPr/w:jc/@w:val='right'
		if (pPr.getBidi()!=null && pPr.getBidi().isVal()) {
			
			if (pPr.getJc()!=null) {
				if (pPr.getJc().getVal().equals(JcEnumeration.RIGHT)) {
					// set it to left!
					foBlockElement.setAttribute(Justification.FO_NAME,  "left");
				} else if (pPr.getJc().getVal().equals(JcEnumeration.LEFT)) {
					// set it to right!
					foBlockElement.setAttribute(Justification.FO_NAME,  "right");
				}
			}
		}
		
		// The stretching dot leader of a table of contents needs text-align-last="justify"
		// (PStyle is not included in our effective pPr, so the stops are the test).
		// With real tabs the leader has the width the line manager gave it, and justifying
		// the last line would stretch the spaces around it; only the TOC shape, which keeps
		// its stretching leader (XsltFOFunctions.tabToFO), still needs this.  @since 17.0.5
		if (pPr.getTabs()!=null && !pPr.getTabs().getTab().isEmpty()) {

			CTTabStop tabStop = pPr.getTabs().getTab().get(0);
			if (tabStop!=null
					&& STTabJc.RIGHT.equals(tabStop.getVal())
					&& (!realTabs() || isTocDotLeader(pPr)) ) {

				foBlockElement.setAttribute("text-align-last",  "justify");
			}
		}
		
	}
	
	/** The attribute a border's {@code w:space} becomes on the block ({@code PBorderLeft}). */
	private static final String PADDING_LEFT = "padding-left";

	/**
	 * Word stands a left paragraph border against the paragraph's <b>leftmost</b> text
	 * edge - min(w:ind left, left - hanging) - less the border's {@code w:space}, and a
	 * hanging indent's first line is that leftmost edge.
	 *
	 * <p>The FO box model measures a block's border and padding from its <em>content</em>
	 * rectangle, whose start edge is the start-indent: a block with a hanging indent puts
	 * its content edge at {@code w:ind left} and runs the first line back over the border
	 * with a negative text-indent, so the bar was drawn between the first line's start and
	 * the rest of its text instead of to the left of both.  Measured on a plain FOP render
	 * of the two shapes (start-indent 56.7pt, text-indent -56.7pt, padding-start 8pt,
	 * 2.25pt border): the lines open at 70.900 and 127.600 and the bar is stroked down
	 * x=117.350, in the middle of the first line; the same block with the padding carrying
	 * the hanging indent as well (64.7pt) leaves both lines where they were and strokes the
	 * bar down x=60.650, which is the leftmost text edge less the 8pt space.  Word's own
	 * PDF of that paragraph (w:ind left 1134 hanging 1134, w:space 8, w:sz 18) draws its
	 * first line at 70.82, its later lines at 127.49 and its bar at 59.30..61.46.</p>
	 *
	 * <p>So the correction is the padding alone: the start-indent and the text-indent are
	 * what put the text where Word puts it and they are not touched.  Nothing happens
	 * without a left border, or where the first line is indented <em>forward</em> by a
	 * {@code w:firstLine} - then {@code w:ind left} is the leftmost edge and the bar
	 * already stands against it.  A right-to-left paragraph is left alone: the border FO
	 * names are the absolute sides, where its start edge is the right one, and what Word
	 * does there is unmeasured.</p>
	 *
	 * <p>Word's own PDF of the {@code border-hanging} probe (2026-09-18): with
	 * {@code w:ind left 1134 hanging 1134}, {@code w:space} 8 and {@code w:sz} 18 it puts
	 * the first line at 72.024, the later lines at 128.690 and the bar at 60.504..62.664;
	 * the same paragraph numbered, the label at 72.024 and the bar in the same place; the
	 * {@code w:firstLine} and no-first-line controls at 117.170..119.330; and with
	 * {@code w:space} 0, 68.424..70.584.</p>
	 *
	 * <p><b>Never further left than the text area's own start edge</b>, which is Word's
	 * clamp: measured on three corpus documents whose hanging indent is wider than their
	 * {@code w:ind left}, so that the first line would hang to the <em>left</em> of the
	 * area - a cell's text edge in one, the page's left margin in the others - Word hangs
	 * nothing and sets every line at the area's edge, its bar against that edge less the
	 * space.  One of them (9 such paragraphs, hanging 709 twips and no {@code w:ind
	 * left}) has Word's bar at x=32.664 with all of its text at 49.46; unclamped, ours
	 * went to x=-1.105, off the page, our own first line hanging there - the missing
	 * clamp on the <em>text</em> being a defect of its own, which this one must not
	 * follow off the page.</p>
	 *
	 * <p>It is read off the <b>finished</b> FO rather than the pPr, because the indents
	 * are still being rewritten while the block is built: a shading container's are
	 * zeroed after its attributes are set ({@link #resetContainerIndents}), and a
	 * container whose padding had been shifted for indents it no longer has drew a second
	 * bar of its own, measured 18pt to the left of the paragraph's on eight headings of a
	 * corpus document.</p>
	 *
	 * @since 17.2.0 (CR-001 batch 48 item 9)
	 */
	static void borderAgainstHangingIndent(DocumentFragment docfrag) {

		if (docfrag==null) return;
		Node first = docfrag.getFirstChild();
		if (!(first instanceof Element)) return;
		Element outer = (Element) first;

		Element block = outer;
		int raw;
		int contentEdge;
		if ("list-block".equals(outer.getLocalName())) {
			/* A numbered paragraph's label stands at the list block's start-indent and
			 * its body a label column further on, so that column is the shift and the two
			 * together are the body block's content edge. */
			Element body = firstFoDescendant(outer, "list-item-body");
			block = body==null ? null : firstFoDescendant(body, "block");
			if (block==null) return;
			int pdbs = twipsOf(outer.getAttribute("provisional-distance-between-starts"));
			contentEdge = twipsOf(outer.getAttribute(Indent.FO_NAME)) + pdbs;
			raw = pdbs;
		} else {
			// the hanging indent, as the finished FO states it
			raw = -twipsOf(outer.getAttribute(Indent.FO_NAME_TEXT_INDENT));
			contentEdge = twipsOf(outer.getAttribute(Indent.FO_NAME));
		}

		String style = block.getAttribute("border-left-style");
		if (style==null || style.length()==0 || "none".equals(style)) return;
		if (Bidi.FO_WRITING_MODE_RTL.equals(block.getAttribute(Bidi.FO_WRITING_MODE_NAME))
				|| Bidi.FO_WRITING_MODE_RTL.equals(outer.getAttribute(Bidi.FO_WRITING_MODE_NAME))) {
			return;
		}

		int shift = Math.min(raw, Math.max(0, contentEdge));
		if (shift<=0) return;

		double space = lengthToPoints(block.getAttribute(PADDING_LEFT));
		block.setAttribute(PADDING_LEFT,
				UnitsOfMeasurement.format2DP.format(space + shift/20.0) + "pt");
	}

	/** The first FO descendant of {@code from} with this local name, or null. */
	private static Element firstFoDescendant(Element from, String localName) {
		org.w3c.dom.NodeList children = from.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			if (localName.equals(e.getLocalName())) return e;
			Element deeper = firstFoDescendant(e, localName);
			if (deeper!=null) return deeper;
		}
		return null;
	}

	/** An FO length in twips.  @since 17.2.0 */
	private static int twipsOf(String length) {
		return (int) Math.round(lengthToPoints(length) * 20);
	}

	/** An FO length as points ({@code UnitsOfMeasurement.twipToBest} writes inches or
	 *  points); 0 for an absent or unreadable one.  @since 17.2.0 */
	private static double lengthToPoints(String length) {

		if (length==null) return 0;
		String v = length.trim();
		if (v.length()==0) return 0;
		double factor = 1;
		if (v.endsWith("pt")) v = v.substring(0, v.length()-2);
		else if (v.endsWith("in")) { v = v.substring(0, v.length()-2); factor = 72; }
		else if (v.endsWith("mm")) { v = v.substring(0, v.length()-2); factor = 72/25.4; }
		else if (v.endsWith("cm")) { v = v.substring(0, v.length()-2); factor = 72/2.54; }
		else if (v.endsWith("px")) { v = v.substring(0, v.length()-2); factor = 0.75; }
		try {
			return Double.parseDouble(v.trim()) * factor;
		} catch (NumberFormatException e) {
			log.debug("not a length: " + length);
			return 0;
		}
	}

	/*
	 *  @since 3.0.0
	 */
	public static void applyFoAttributes(List<Property> properties, Element foElement) {
		if ((properties != null) && (!properties.isEmpty())) {
			for (int i=0; i<properties.size(); i++) {
				properties.get(i).setXslFO(foElement);
			}
		}
	}
	
    private static void createFoAttributes(TrPr trPr, Element foBlockElement){
		if (trPr == null) {
			return;
		}
		applyFoAttributes(PropertyFactory.createProperties(trPr), foBlockElement);
    }
	
    private static void createFoAttributes(TcPr tcPr, Element foBlockElement){
		// includes TcPrInner.TcBorders, CTShd, TcMar, CTVerticalJc
		
		if (tcPr==null) {
			return;
		}
		applyFoAttributes(PropertyFactory.createProperties(tcPr), foBlockElement);
    }
	

    /**
     * On a block representing a run, we just put run properties
     * from this rPr node. The paragraph style rPr's have been
     * taken care of on the fo block which represents the paragraph.
     * 
     * @param wmlPackage
     * @param rPrNodeIt
     * @param childResults
     * @return
     */
    public static DocumentFragment createBlockForRPr( 
			FOConversionContext context,
			NodeIterator pPrNodeIt,
			NodeIterator rPrNodeIt,
			NodeIterator childResults ) {

        try {
        	PropertyResolver propertyResolver = context.getPropertyResolver();
		
		// Note that this is invoked for every paragraph with a pPr node.
		
		// incoming objects are org.apache.xml.dtm.ref.DTMNodeIterator 
		// which implements org.w3c.dom.traversal.NodeIterator

		
//    	log.info("rPrNode:" + rPrNodeIt.getClass().getName() ); // org.apache.xml.dtm.ref.DTMNodeIterator    	
//    	log.info("childResults:" + childResults.getClass().getName() ); 
		
		
        	
			Unmarshaller u = Context.jc.createUnmarshaller();			
			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());

			// If there is w:pPr/w:pStyle,			
			// we need to honour any rPr in the pStyle
			PPr pPrDirect = null;
        	if (pPrNodeIt!=null) {
        		Node n = pPrNodeIt.nextNode();
        		if (n!=null) {
        			Object jaxb = u.unmarshal(n);
        			try {
        				pPrDirect =  (PPr)jaxb;
        			} catch (ClassCastException e) {
        		    	log.error("Couldn't cast to PPr " + jaxb.getClass().getName() + " to PPr!");
        			}        	        			
        		}
        	}
        	
			Object jaxbR = u.unmarshal(rPrNodeIt.nextNode());			
			//RPr rPrDirect = null;
			RPr rPr = null;
			if (jaxbR instanceof RPr) {
				//rPrDirect =  (RPr)jaxbR;
				rPr = propertyResolver.getEffectiveRPr((RPr)jaxbR, pPrDirect, context.getCellContext());
			} else if (jaxbR instanceof ParaRPr) {
//				if (log.isDebugEnabled()) {
//					Throwable t = new Throwable();
//					log.debug("passed ParaRPr", t);
//				}
				
				// the paragraph mark's properties (CR-015 phase 2)
				rPr = propertyResolver.getEffectiveParagraphMarkRPr(pPrDirect, context.getCellContext()); 
        		StyleUtil.apply((ParaRPr)jaxbR, rPr); 				
				
			} else {
				log.error("TODO handle  .." + jaxbR.getClass().getName());
			}

			// Word prints nothing for hidden text, and leaves no space for it.  The
			// visitor pathway does this in AbstractVisitorExporterGenerator.  @since 17.0.5
			if (!HiddenText.isPrinted() && HiddenText.isHidden(rPr)) {
				return null;
			}

            // Create a DOM builder and parse the fragment
			Document document = XmlUtils.getNewDocumentBuilder().newDocument();
			
			//log.info("Document: " + document.getClass().getName() );

			Node foInlineElement = document.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:inline");			
			document.appendChild(foInlineElement);
			
				
//			if (log.isDebugEnabled() && rPr!=null) {					
//				log.debug(XmlUtils.marshaltoString(rPr, true, true));					
//			}
			
			//if (rPr!=null) {				
				createFoAttributes(context.getWmlPackage(), rPr, ((Element)foInlineElement) );
			//}
			// a run's text effects, through the renderer's painter (CR-083 phase 5)
			if (jaxbR instanceof RPr) {
				TextEffectsFo.mark(context.getWmlPackage(), context.getConversionSettings(), rPr, (Element) foInlineElement);
				StyleRefMarkers.hintRunStyle((RPr) jaxbR, (Element) foInlineElement);
			}
			
			// Our fo:block wraps whatever result tree fragment
			// our style sheet produced when it applied-templates
			// to the child nodes
			Node n = childResults.nextNode();
			XmlUtils.treeCopy( n,  foInlineElement );			
			
			DocumentFragment docfrag = document.createDocumentFragment();
			docfrag.appendChild(document.getDocumentElement());

			return docfrag;
						
		} catch (Exception e) {
			log.error(e.getMessage(), e);
		} 
		
		return null;
		
    }

	/**
	 * What of the paragraph mark's run properties belongs on the {@code fo:list-item-body}:
	 * the <b>size</b>, and nothing else.
	 *
	 * <p>The body is formatted at all for one reason, which
	 * {@link #createListBlock}'s comment gives: FOP aligns a list item's label and its body
	 * on their baselines only where the <b>font size</b> is set at the same level on both.
	 * Everything else the paragraph mark carries was riding along with it, and the body is
	 * the wrapper the paragraph's <em>text</em> sits in, so the text inherited it.</p>
	 *
	 * <p>Measured on a corpus document whose numbered paragraphs carry {@code <w:b/>} on
	 * the paragraph mark and nothing bold anywhere else - not the document defaults, not
	 * {@code Normal}, not {@code ListParagraph}, not the runs, and the numbering level's
	 * own {@code w:rPr} says {@code <w:b w:val="0"/>}: <b>62 of its 175</b>
	 * {@code fo:list-item-body} elements came out {@code font-weight="bold"} and Word
	 * draws that text in {@code ArialMT}, not {@code Arial-BoldMT} (CR-001 batch 46 item
	 * 4). The paragraph mark's properties are the <b>mark's</b>, and through
	 * {@code w:lvl/w:rPr} the <b>number's</b> (ECMA-376-1 &#xa7;17.9.24); they are not the
	 * paragraph's text's.</p>
	 *
	 * <p>The label keeps the whole of them, which is where they belong and where they were
	 * already going.</p>
	 *
	 * <p>{@code w:lang} is kept beside the size, and it is the one thing here that is not
	 * about the alignment: it is not a visual property of the mark at all but the language
	 * the content is in, which FOP's line breaking consults.  Measured over the three
	 * corpora, keeping it or dropping it makes <b>no</b> difference to any document's
	 * score; it is kept because leaving the language on the body is the narrower change
	 * and because the property is not the mark's to begin with.</p>
	 *
	 * <p>One measured cost, which belongs to the line box and not here: where the runs of
	 * such a paragraph are themselves bold, the body's inherited {@code font-weight} was
	 * also what sized the block's line box.  On a corpus document of 271 numbered
	 * paragraphs, 11 of which carry {@code <w:b/>} on the mark and hold bold runs, the
	 * baseline-to-baseline step of those lines goes 10.35pt to 10.15pt at 9pt when the
	 * weight leaves the body, where Word's is 10.32pt; five such items then pull back onto
	 * the page before and the document loses 11 matched lines (its page count, its line
	 * count and every face on it are unchanged).  The line box wants the metrics of the
	 * font actually on the line, which is a matter for the line layout and not for what
	 * the mark writes on the body.</p>
	 *
	 * @return an rPr carrying only {@code w:sz}, {@code w:szCs} and {@code w:lang}, or
	 *         null where the mark states none of them (the body then inherits them, as it
	 *         did)
	 * @since 17.2.0
	 */
	private static RPr alignmentRPr(RPr rPrParagraphMark) {
		if (rPrParagraphMark == null) return null;
		if (rPrParagraphMark.getSz() == null && rPrParagraphMark.getSzCs() == null
				&& rPrParagraphMark.getLang() == null) {
			return null;
		}
		RPr out = Context.getWmlObjectFactory().createRPr();
		out.setSz(rPrParagraphMark.getSz());
		out.setSzCs(rPrParagraphMark.getSzCs());
		out.setLang(rPrParagraphMark.getLang());
		return out;
	}

	/** Apply the FO attributes for these run properties.  Public since 17.0.4, so
	 *  the visitor pathway shares it (previously FOExporterVisitorGenerator had its
	 *  own copy). */
	public static void createFoAttributes(OpcPackage opcPackage,
			RPr rPr, Element foInlineElement){
		if (rPr == null) return;

		List<Property> properties = PropertyFactory.createProperties(opcPackage, rPr);

		for( Property p :  properties ) {
			p.setXslFO(foInlineElement);
		}

	}
	
    public static String getPageNumberFormat(FOConversionContext context) {
		String pageFormat = 
				context.getSections().getCurrentSection().getPageNumberInformation().getPageFormat();
		//may return empty string if no page number format supplied
		pageFormat = FormattingSwitchHelper.getFoPageNumberFormat(pageFormat);
		return (pageFormat == null ? "" : pageFormat);
    }
	
    public static String getPageNumberInitial(FOConversionContext context) {
		int ret = 
				context.getSections().getCurrentSection().getPageNumberInformation().getPageStart();
		//may return empty string if no start page number supplied
		return (ret == -1 ? "" : Integer.toString(ret));
    }
    
    /**
     * Whether the page sequence ends with a blank page Word would insert, as
     * {@code fo:page-sequence/@force-page-count}.
     *
     * <p>Where the next section's numbering <b>continues</b>, an oddPage or evenPage section
     * starts on the next folio of its parity, and Word inserts a blank page where the next
     * folio has the other (the page-blank probe, no {@code w:evenAndOddHeaders}: a second
     * evenPage section after a page with folio 4 gets a blank page 5; its first, after
     * folio 3, none): {@code end-on-even} or {@code end-on-odd}.  A nextPage section never
     * gets one.</p>
     *
     * <p>Where it <b>restarts</b> ({@code w:pgNumType/@w:start}), the restart number takes
     * the section's parity ({@link #initialPageNumber}) and no folio is skipped, so the
     * question is only whether two pages in a row may have folios of one parity.  Word
     * inserts a blank page between them in a document with different odd and even headers
     * and footers, and in no other: measured on the page-number-restart-parity probes
     * (eight one-page sections: nextPage restarting at 7, 7 and 8, oddPage at 3 and 4,
     * evenPage at 5 and 6), Word's PDF without the setting has 8 pages and folios 1 7 7 8
     * 3 5 6 6, and with it 12, a blank page before each section whose folio repeats the
     * previous page's parity (7 after 1, 7 after 7, 5 after 3, 6 after 6) - which is
     * XSL-FO's {@code auto} against the next sequence's {@code initial-page-number}.
     * docx4j had forced a blank page around a restarting oddPage or evenPage section
     * whatever the setting, and none around a nextPage one: 10 pages for both probes, and
     * a blank page 2 in corpus document 8695 (an oddPage section restarting at 3, no
     * evenAndOddHeaders) which Word does not have.  (17.3.1)</p>
     *
     * <p>For a <b>nextPage</b> section that half is behind
     * {@code docx4j.convert.out.fo.wordLayout.restartParityBlankPage}, on by default since
     * 17.3.1 (CR-031 phase 1): FOP decides the parity from its own folios, which follow
     * Word's only where docx4j's sections paginate as Word's do.  Corpus document 9539 -
     * evenAndOddHeaders, three nextPage sections restarting at 7 - went from a page short
     * of Word to two over with it on alone, because docx4j also gave its first sequence a
     * page Word does not (the empty half of a split page-break paragraph, which
     * {@code WordLayoutFixups.mergePageBreakParagraphs} now removes); with both it has
     * Word's 22 pages.  An oddPage or evenPage restart takes it regardless, which is what
     * docx4j had always done there, now with the parity right.</p>
     *
     * @param context
     * @return
     * @since 3.2.2
     */
    public static String getForcePageCount(FOConversionContext context) {

		// see http://www.w3.org/TR/xsl/#force-page-count
		ConversionSectionWrapper next = context.getSections().peekNextSection();
		if (next == null) return "no-force";
		String type = sectionType(next.getSectPr());
		if ("continuous".equals(type)) return "no-force";
		if (next.getSectPr().getPgNumType() != null && next.getSectPr().getPgNumType().getStart() != null) {
			if (!evenAndOddHeaders(context)) return "no-force";
			// an oddPage or evenPage restart always forced a page here; a nextPage one waits on
			// the property (see below)
			boolean typed = "oddPage".equals(type) || "evenPage".equals(type);
			return typed || restartParityBlankPage() ? "auto" : "no-force";
		}
		if ("oddPage".equals(type)) return "end-on-even";
		if ("evenPage".equals(type)) return "end-on-odd";
		return "no-force";
    }

    /**
     * The current section's {@code fo:page-sequence/@initial-page-number}, or "" for none.
     *
     * <p>A restart number is the section's {@code w:pgNumType/@w:start}, except that an
     * oddPage section starts on an odd folio and an evenPage section on an even one:
     * Word takes the next number of that parity (measured on the
     * page-number-restart-parity probes: oddPage at 4 prints 5, evenPage at 5 prints 6).
     * Without a restart the numbering continues, the preceding sequence's
     * {@link #getForcePageCount} giving it the parity.  The first section has no break
     * before it.  @since 17.3.1</p>
     */
    public static String initialPageNumber(FOConversionContext context) {
		ConversionSectionWrapper current = context.getSections().getCurrentSection();
		int start = current.getPageNumberInformation().getPageStart();
		// a merged run whose later parts the renderer restarts itself takes its first part's own
		// restart, or none (CR-031 phase 3).  @since 17.3.1
		if (current.getPartPageStarts() != null && pageNumberRestart(context)) {
			Integer first = current.getPartPageStarts().get(1);
			start = first == null ? -1 : first;
		}
		if (start < 0) return "";
		boolean first = context.getSections().getList().isEmpty()
				|| context.getSections().getList().get(0) == current;
		String type = first ? "nextPage" : sectionType(current.getSectPr());
		if ("oddPage".equals(type) && start % 2 == 0) return Integer.toString(start + 1);
		if ("evenPage".equals(type) && start % 2 != 0) return Integer.toString(start + 1);
		return Integer.toString(start);
    }

    /** The current section's {@link #sectionMarkSpaceAfter(ConversionSectionWrapper)}, for
     *  the XSLT pathway.  @since 17.3.1 */
    public static String sectionMarkSpaceAfter(FOConversionContext context) {
		return sectionMarkSpaceAfter(context.getSections().getCurrentSection());
    }

    /**
     * The space-after of the empty paragraph carrying this section's break, which is not
     * rendered, as a length for the {@code docx4j-mark-after} hint on the section's fo:flow;
     * "" where the paragraph is rendered (its block is the flow's last), where its space-after
     * is automatic, or where the layout fixups are off.  The next section's first paragraph
     * reduces its space-before by it (WordLayoutFixups.retainSpaceBeforeAtFlowStart).
     * @since 17.3.1
     */
    public static String sectionMarkSpaceAfter(ConversionSectionWrapper section) {
		if (section == null || section.getDroppedMarkSpaceAfter() == null || !WordLayoutFixups.isEnabled()) return "";
		return org.docx4j.fonts.WordLineMetrics.format(section.getDroppedMarkSpaceAfter().intValue() / 20.0);
    }

    /** {@code docx4j.convert.out.fo.wordLayout.restartParityBlankPage}, default true: see
     *  {@link #getForcePageCount}.  @since 17.3.1 */
    static boolean restartParityBlankPage() {
		return org.docx4j.Docx4jProperties.getProperty(
				"docx4j.convert.out.fo.wordLayout.restartParityBlankPage", true);
    }

    /** w:sectPr/w:type, "nextPage" where it is not stated.  @since 17.3.1 */
    private static String sectionType(SectPr sectPr) {
		if (sectPr == null || sectPr.getType() == null || sectPr.getType().getVal() == null) return "nextPage";
		return sectPr.getType().getVal();
    }

    /** w:settings/w:evenAndOddHeaders.  @since 17.3.1 */
    static boolean evenAndOddHeaders(FOConversionContext context) {
		try {
			DocumentSettingsPart settings = context.getWmlPackage().getMainDocumentPart().getDocumentSettingsPart();
			if (settings == null || settings.getJaxbElement() == null) return false;
			org.docx4j.wml.BooleanDefaultTrue eo = settings.getJaxbElement().getEvenAndOddHeaders();
			return eo != null && eo.isVal();
		} catch (Exception e) {
			return false;
		}
    }
    
    private static boolean isOdd(SectPr sectPr) {
		
		CTPageNumber pgNumType = sectPr.getPgNumType();
		
		return true;
    }

    public static boolean hasPgNumTypeStart(FOConversionContext context) {
		return (context.getSections().getCurrentSection().getPageNumberInformation().getPageStart() > -1);
    }
}
