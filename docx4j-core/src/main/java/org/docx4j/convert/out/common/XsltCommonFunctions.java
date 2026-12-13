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

import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Unmarshaller;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.Br;
import org.docx4j.wml.ContentAccessor;
import java.util.ArrayList;
import org.docx4j.XmlUtils;
import org.docx4j.fonts.GlyphCheck;
import org.docx4j.fonts.Mapper;
import org.docx4j.fonts.PhysicalFont;
import org.docx4j.fonts.PhysicalFonts;
import org.docx4j.jaxb.Context;
import org.docx4j.model.styles.StyleUtil;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.CTFootnotes;
import org.docx4j.wml.CTFtnEdn;
import org.docx4j.wml.Ftr;
import org.docx4j.wml.Hdr;
import org.docx4j.wml.PPr;
import org.docx4j.wml.ParaRPr;
import org.docx4j.wml.RPr;
import org.docx4j.wml.STFldCharType;
import org.docx4j.wml.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.traversal.NodeIterator;

/** 
 * This class contains common static functions, that get called from the PDF and HTML xsl-transformations. 
 * Methods, that are specific to a certain conversion, get implemented in their corresponding XsltxxxFunction classes.<br/>
 * The normal behaviour is to delegate this functions to the current context, that gets passed in.
 */
public class XsltCommonFunctions {
	
	private static Logger log = LoggerFactory.getLogger(XsltCommonFunctions.class);
	
	
	private XsltCommonFunctions() {
	}
	
    public static DocumentFragment fontSelector(AbstractWmlConversionContext conversionContext, 
    		NodeIterator pPrNodeIt,
    		NodeIterator rPrNodeIt,
    		NodeIterator textNodeIt) {

		PPr pPr = toPPr(pPrNodeIt);
		RPr rPr = toRPr(conversionContext, rPrNodeIt, pPr);
		Text text = null;

		{ 
    		Node n = textNodeIt.nextNode();
    		if (n!=null) {
    			try {
        			Unmarshaller u = Context.jc.createUnmarshaller();			
        			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
        			Object jaxb = u.unmarshal(n);
    				text =  (Text)jaxb;
    			} catch (ClassCastException e) {
    				log.error("Couldn't cast  to Text!");
    			} catch (JAXBException e) {
    				log.error(e.getMessage(), e);
				}        	        			
    		}
    	}
		
    	
    	return (DocumentFragment) conversionContext.getRunFontSelector().fontSelector(pPr, rPr, text);

    }

    /**
     * The font selection of a {@code w:delText}, as a {@code w:t} of the same run would have it: the run's own
     * font per script, {@code w:caps} and {@code w:smallCaps}, the no-ligature declaration, kerned spaces.
     *
     * <p>Until 17.3.9 deleted text was written as it stood into an inline of its colour and strike-through,
     * so it was set in whatever font its block had - the paragraph mark's, where the whole paragraph was
     * deleted - in mixed case where its run said {@code w:caps}, and with the ligatures the other text does
     * not get.  Word (all markup, inline) sets it in its run's properties, struck through.  Measured on a cut
     * of Word compare documents: about 310 lines in 9 documents (Arial 8 drawn in Tinos, Times New Roman 9 in
     * Carlito at a 13.0pt pitch for Word's 12.3pt, a heading in capitals drawn in mixed case).</p>
     *
     * @since 17.3.9
     */
    public static DocumentFragment fontSelectorForDeletedText(AbstractWmlConversionContext conversionContext,
    		NodeIterator pPrNodeIt,
    		NodeIterator rPrNodeIt,
    		NodeIterator delTextNodeIt) {

		PPr pPr = toPPr(pPrNodeIt);
		RPr rPr = toRPr(conversionContext, rPrNodeIt, pPr);
		Text text = null;
		Node n = delTextNodeIt.nextNode();
		if (n!=null) {
			try {
				Unmarshaller u = Context.jc.createUnmarshaller();
				u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
				text = asText((org.docx4j.wml.DelText) XmlUtils.unwrap(u.unmarshal(n)));
			} catch (ClassCastException e) {
				log.error("Couldn't cast to DelText!");
			} catch (JAXBException e) {
				log.error(e.getMessage(), e);
			}
		}
    	return (DocumentFragment) conversionContext.getRunFontSelector().fontSelector(pPr, rPr, text);
    }

    /** A {@code w:delText}'s text as a {@code w:t}, its white space preserved or not as it says.  @since 17.3.9 */
    public static Text asText(org.docx4j.wml.DelText deleted) {
    	if (deleted==null) return null;
    	Text text = Context.getWmlObjectFactory().createText();
    	text.setValue(deleted.getValue());
    	text.setSpace(deleted.getSpace());
    	return text;
    }

    /** As above, but for text we generate ourselves (a footnote or endnote number),
     *  as opposed to the contents of a w:t.
     *
     *  Without this, the number would be rendered in the renderer's default font,
     *  rather than the font of the run it belongs to.
     *
     * @param conversionContext
     * @param pPrNodeIt the w:pPr of the containing w:p (may be empty)
     * @param rPrNodeIt the w:rPr of the containing w:r (may be empty)
     * @param text the text to be rendered
     * @since 17.0.3
     */
    public static DocumentFragment fontSelectorForGeneratedText(AbstractWmlConversionContext conversionContext,
    		NodeIterator pPrNodeIt,
    		NodeIterator rPrNodeIt,
    		String text) {

		PPr pPr = toPPr(pPrNodeIt);
		RPr rPr = toRPr(conversionContext, rPrNodeIt, pPr);

		return fontSelectorForGeneratedText(conversionContext, pPr, rPr, text);
    }

    /** JAXB-typed form of the above, for the visitor pathway.
     *
     * @since 17.0.4
     */
    public static DocumentFragment fontSelectorForGeneratedText(AbstractWmlConversionContext conversionContext,
    		PPr pPr,
    		RPr rPr,
    		String text) {

    	// the String overload: generated text, its white space never preserved
    	DocumentFragment df =
    			(DocumentFragment) conversionContext.getRunFontSelector().fontSelector(pPr, rPr, text);

    	// the font we resolved may not actually have these characters; see fontCanRender
    	if (df!=null && df.getFirstChild() instanceof Element) {
    		Element styled = (Element)df.getFirstChild();
    		if (!fontCanRender(conversionContext.getWmlPackage().getFontMapper(), styled, text)) {
    			removeFont(styled);
    		}
    	}
    	return df;
    }

    private static final Pattern FONT_FAMILY_IN_CSS = Pattern.compile("font-family:\\s*([^;]*);?");

    /** Whether the font RunFontSelector chose for 'styled' can actually render this text.
     *
     *  Only worth asking for text we generate ourselves.  For the contents of a w:t the
     *  question doesn't arise: where the document embeds a subsetted font (w:subsetted="1"),
     *  the subset covers the text it was subsetted from.  But a page number, a footnote
     *  number or a tab leader is produced at render time, so there is no guarantee the
     *  author's subset contains it.  Apache FOP doesn't fall back to another font; it
     *  warns 'Glyph "1" (0x31, one) not available in font ...' and renders .notdef.
     *
     *  Where this returns false, the caller should leave the font unset, so that the text
     *  is rendered in whatever font it inherits - legible, if not what was asked for.
     *
     * @since 17.0.3
     */
    public static boolean fontCanRender(Mapper fontMapper, Element styled, String text) {

    	if ((styled==null) || (text==null) || (text.length()==0)) return true;

    	String fontName = physicalFontNameOf(styled);
    	if ((fontName==null) || (fontName.length()==0)) return true;  // no font was set anyway

    	PhysicalFont pf = null;
    	// html names a stack since 17.2.0 ('Calibri','Carlito',sans-serif): the physical font
    	// is whichever entry this machine has; fo names the physical font alone
    	for (String candidate : fontName.split(",")) {
    		pf = physicalFontFor(fontMapper, candidate.trim().replace("'", "").replace("\"", ""));
    		if (pf!=null) break;
    	}
    	if (pf==null) {
    		// We can't tell, so use the font: dropping it would be worse.
    		log.debug("Couldn't resolve " + fontName + "; assuming it can render " + text);
    		return true;
    	}

    	try {
    		for (int i=0; i<text.length(); ) {
    			int cp = text.codePointAt(i);
    			if (!GlyphCheck.hasCodepoint(pf, cp)) {
    				log.debug(fontName + " has no glyph for '" + new String(Character.toChars(cp))
    						+ "'; leaving the font unset");
    				return false;
    			}
    			i += Character.charCount(cp);
    		}
    	} catch (Exception e) {
    		// not fatal; better to set the font than to fail the conversion
    		log.warn("Couldn't glyph check " + fontName + ": " + e.getMessage(), e);
    	}
    	return true;
    }

    /** The PhysicalFont this name refers to.
     *
     *  A font embedded in the document is deliberately NOT added to PhysicalFonts (those are
     *  available to all documents; see ObfuscatedFontPart.extract), so it has to be found via
     *  this document's Mapper, by the physical name we have ({@link Mapper#physicalFontNamed}).
     */
    private static PhysicalFont physicalFontFor(Mapper fontMapper, String physicalFontName) {

    	if (fontMapper!=null) return fontMapper.physicalFontNamed(physicalFontName);
    	return PhysicalFonts.get(physicalFontName);
    }

    /** The font-family RunFontSelector put on this element: @font-family for fo (the
     *  physical font), or the font-family declaration in @style for html (a stack, since
     *  17.2.0: the document font, the physical family, the generic class). */
    private static String physicalFontNameOf(Element styled) {

    	String fontFamily = styled.getAttribute("font-family");  // fo
    	if ((fontFamily!=null) && (fontFamily.length()>0)) return fontFamily;

    	String style = styled.getAttribute("style");  // html, eg font-family: 'Courier New','Cousine',monospace;
    	if (style==null) return null;
    	Matcher m = FONT_FAMILY_IN_CSS.matcher(style);
    	return (m.find() ? m.group(1).trim() : null);
    }

    /** Undo the font RunFontSelector set, leaving the text in whatever font it inherits.
     *
     * @since 17.0.3
     */
    public static void removeFont(Element styled) {

    	styled.removeAttribute("font-family");
    	String style = styled.getAttribute("style");
    	if ((style!=null) && (style.length()>0)) {
    		String stripped = FONT_FAMILY_IN_CSS.matcher(style).replaceAll("");
    		if (stripped.length()==0) {
    			styled.removeAttribute("style");
    		} else {
    			styled.setAttribute("style", stripped);
    		}
    	}
    }

    /** Unmarshal the w:pPr, if there is one. */
    // ------------------------------------------------------------ paragraph leaves

    /** The w:p an object within a paragraph belongs to, or null. @since 17.0.5 */
    public static P paragraphOf(Object o) {
    	Object cur = o;
    	for (int guard = 0; cur != null && guard < 32; guard++) {
    		if (cur instanceof P) return (P) cur;
    		if (!(cur instanceof org.jvnet.jaxb.lang.Child)) return null;
    		cur = ((org.jvnet.jaxb.lang.Child) cur).getParent();
    	}
    	return null;
    }

    /** The run-level leaves of a paragraph in document order (text, tabs, breaks,
     *  drawings...), looking into runs, hyperlinks, fields, smart tags, inline
     *  content controls and, since 17.3.9, revisions (w:ins, w:del, w:moveFrom, w:moveTo).  @since 17.0.5
     *
     *  <p>Not a field's code ({@code w:instrText}, {@code w:delInstrText}), which is never
     *  drawn: as a {@code Text} it counted as visible, so a tab after a check box's
     *  {@code FORMCHECKBOX} code was no leading tab on the visitor pathway (the XSLT's
     *  count is of {@code w:t} alone).  Measured on corpus document 7235 (ledger8 item 10).
     *  @since 17.3.1</p> */
    public static List<Object> paragraphLeaves(P p) {
    	List<Object> out = new ArrayList<Object>();
    	if (p != null) collectLeaves(p.getContent(), out, 0);
    	return out;
    }

    private static void collectLeaves(List<Object> content, List<Object> out, int depth) {
    	if (content == null || depth > 16) return;
    	for (Object c : content) {
    		Object o = XmlUtils.unwrap(c);
    		if (o instanceof R) {
    			for (Object rc : ((R) o).getContent()) {
    				if (isFieldCode(rc)) continue;
    				out.add(XmlUtils.unwrap(rc));
    			}
    		} else if (o instanceof org.docx4j.wml.SdtRun) {
    			org.docx4j.wml.SdtContent sc = ((org.docx4j.wml.SdtRun) o).getSdtContent();
    			if (sc != null) collectLeaves(sc.getContent(), out, depth + 1);
    		} else if (o instanceof ContentAccessor) {
    			collectLeaves(((ContentAccessor) o).getContent(), out, depth + 1);
    		} else if (o instanceof org.docx4j.wml.RunIns) {
    			// a revision's runs are the paragraph's (17.3.9): none of the three is a ContentAccessor, so a tab or
    			// break in one was no leaf, and a contents line's first tab in a w:ins drew the leader
    			collectLeaves(((org.docx4j.wml.RunIns) o).getCustomXmlOrSmartTagOrSdt(), out, depth + 1);
    		} else if (o instanceof org.docx4j.wml.RunDel) {
    			collectLeaves(((org.docx4j.wml.RunDel) o).getCustomXmlOrSmartTagOrSdt(), out, depth + 1);
    		} else if (o instanceof org.docx4j.wml.RunTrackChange) {
    			collectLeaves(((org.docx4j.wml.RunTrackChange) o).getAccOrBarOrBox(), out, depth + 1);
    		}
    	}
    }

    private static boolean isFieldCode(Object runContent) {
    	if (!(runContent instanceof jakarta.xml.bind.JAXBElement)) return false;
    	String name = ((jakarta.xml.bind.JAXBElement<?>) runContent).getName().getLocalPart();
    	return "instrText".equals(name) || "delInstrText".equals(name);
    }

    /** Whether a run leaf takes up space on the line (text, tab, break, picture,
     *  symbol, note reference); run properties and markers do not.  @since 17.0.5 */
    public static boolean isVisibleLeaf(Object leaf) {
    	if (leaf instanceof org.docx4j.wml.Text) {
    		String v = ((org.docx4j.wml.Text) leaf).getValue();
    		return v != null && v.length() > 0;
    	}
    	if (leaf instanceof org.docx4j.wml.DelText) {
    		// deleted text is drawn, struck through, where the revisions are (17.3.9)
    		String v = ((org.docx4j.wml.DelText) leaf).getValue();
    		return v != null && v.length() > 0;
    	}
    	// w:cr is a line break as w:br is (17.3.9)
    	return leaf instanceof R.Tab || leaf instanceof Br || leaf instanceof R.Cr
    			|| leaf instanceof org.docx4j.wml.Drawing
    			|| leaf instanceof org.docx4j.wml.Pict || leaf instanceof R.Sym
    			|| leaf instanceof org.docx4j.wml.CTObject || leaf instanceof org.docx4j.wml.CTFtnEdnRef
    			|| leaf instanceof org.docx4j.wml.R.Ptab || leaf instanceof org.docx4j.wml.R.NoBreakHyphen
    			|| leaf instanceof org.docx4j.wml.R.SoftHyphen;
    }

    /**
     * A paragraph's leaves ({@link #paragraphLeaves(P)}) read once, with what the tab and break readers below ask of
     * a leaf's place among them: so that a converter asking of each tab and break in a paragraph asks in constant
     * time.  Collecting the leaves again for each was quadratic in a paragraph's breaks: a corpus document of 16,383
     * breaks in 25 paragraphs took past 300 s to reach FOP (CR-089 round 4, class AA).  The visitor's generator keeps
     * one for the paragraph it is in; it reads the paragraph as it was made, so it is made again for a paragraph
     * whose content has changed.
     *
     * <p>Each reader answers as its static namesake, which makes an index for the one question.  A leaf the
     * paragraph holds twice (one object added at two places) is read as before, by a walk of the leaves.</p>
     *
     * @since 17.3.8
     */
    public static final class ParagraphLeafIndex {

    	private final P paragraph;
    	private final List<Object> leaves;
    	/** each leaf's first place */
    	private final java.util.IdentityHashMap<Object, Integer> place;
    	/** the leaves held at more than one place */
    	private final java.util.Set<Object> repeated;
    	/** at i: how many of the leaves before place i are tabs, are visible, are visible and not tabs */
    	private final int[] tabsBefore;
    	private final int[] visibleBefore;
    	private final int[] otherVisibleBefore;

    	private ParagraphLeafIndex(P paragraph) {
    		this.paragraph = paragraph;
    		this.leaves = paragraphLeaves(paragraph);
    		int n = leaves.size();
    		place = new java.util.IdentityHashMap<Object, Integer>(n * 2);
    		repeated = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
    		tabsBefore = new int[n + 1];
    		visibleBefore = new int[n + 1];
    		otherVisibleBefore = new int[n + 1];
    		for (int i = 0; i < n; i++) {
    			Object leaf = leaves.get(i);
    			if (place.containsKey(leaf)) repeated.add(leaf);
    			else place.put(leaf, i);
    			boolean tab = leaf instanceof R.Tab;
    			boolean visible = isVisibleLeaf(leaf);
    			tabsBefore[i + 1] = tabsBefore[i] + (tab ? 1 : 0);
    			visibleBefore[i + 1] = visibleBefore[i] + (visible ? 1 : 0);
    			otherVisibleBefore[i + 1] = otherVisibleBefore[i] + (visible && !tab ? 1 : 0);
    		}
    	}

    	/** The index of a paragraph's leaves (null for a null paragraph). */
    	public static ParagraphLeafIndex of(P p) {
    		return p == null ? null : new ParagraphLeafIndex(p);
    	}

    	/** The paragraph indexed. */
    	public P paragraph() {
    		return paragraph;
    	}

    	/** Whether the leaf is among the paragraph's leaves. */
    	public boolean contains(Object leaf) {
    		return place.containsKey(leaf);
    	}

    	/** As {@link XsltCommonFunctions#leadingTabOrdinal(R.Tab)}. */
    	public int leadingTabOrdinal(R.Tab tab) {
    		Integer i = place.get(tab);
    		if (i == null) return -1;
    		return otherVisibleBefore[i] > 0 ? -1 : tabsBefore[i];
    	}

    	/** As {@link XsltCommonFunctions#tabOrdinal(R.Tab)}. */
    	public int tabOrdinal(R.Tab tab) {
    		Integer i = place.get(tab);
    		return i == null ? tabsBefore[leaves.size()] : tabsBefore[i];
    	}

    	/** As {@link XsltCommonFunctions#followingTabs(R.Tab)}. */
    	public int followingTabs(R.Tab tab) {
    		Integer i = place.get(tab);
    		if (i == null) return 0;
    		if (repeated.contains(tab)) {
    			int tabs = 0;
    			for (int k = i + 1; k < leaves.size(); k++) {
    				Object leaf = leaves.get(k);
    				if (leaf != tab && leaf instanceof R.Tab) tabs++;
    			}
    			return tabs;
    		}
    		return tabsBefore[leaves.size()] - tabsBefore[i + 1];
    	}

    	/** As {@link XsltCommonFunctions#isTrailingBreak(Br)}. */
    	public boolean isTrailingBreak(Br br) {
    		return trailing(br);
    	}

    	/** Whether nothing visible follows this w:cr in its paragraph: Word draws it as it does a w:br, and gives it
    	 *  the same empty line at a paragraph's end.  @since 17.3.9 */
    	public boolean isTrailingBreak(R.Cr cr) {
    		return trailing(cr);
    	}

    	/** Whether nothing visible precedes this w:cr in its paragraph (see {@link #isLeadingBreak(Br)}).
    	 *  @since 17.3.9 */
    	public boolean isLeadingBreak(R.Cr cr) {
    		Integer i = place.get(cr);
    		return i != null && visibleBefore[i] == 0;
    	}

    	private boolean trailing(Object br) {
    		Integer i = place.get(br);
    		if (i == null) return false;
    		if (repeated.contains(br)) {
    			for (int k = i + 1; k < leaves.size(); k++) {
    				Object leaf = leaves.get(k);
    				if (leaf != br && isVisibleLeaf(leaf)) return false;
    			}
    			return true;
    		}
    		return visibleBefore[leaves.size()] == visibleBefore[i + 1];
    	}

    	/** As {@link XsltCommonFunctions#isLeadingBreak(Br)}. */
    	public boolean isLeadingBreak(Br br) {
    		Integer i = place.get(br);
    		return i != null && visibleBefore[i] == 0;
    	}
    }

    /** How many tabs precede this one at the start of its paragraph (0 for the
     *  first), or -1 when anything visible other than tabs comes before it.
     *  For each tab of a paragraph, {@link ParagraphLeafIndex} reads the paragraph once.
     *  @since 17.0.5 */
    public static int leadingTabOrdinal(R.Tab tab) {
    	P p = paragraphOf(tab);
    	if (p == null) return -1;
    	return ParagraphLeafIndex.of(p).leadingTabOrdinal(tab);
    }

    /** How many tabs precede this one in its paragraph (whatever else is between
     *  them); the n-th tab of a paragraph takes its leader from the n-th tab stop.
     *  @since 17.0.5 */
    public static int tabOrdinal(R.Tab tab) {
    	P p = paragraphOf(tab);
    	if (p == null) return 0;
    	return ParagraphLeafIndex.of(p).tabOrdinal(tab);
    }

    /**
     * How many tabs follow this one in its paragraph.  The last tab of a
     * table-of-contents entry is the one that reaches the entry's right dot-leader stop;
     * an earlier one reaches whatever stop lies before it and paints no leader of its own
     * (CR-001 batch 43, M21).
     *
     * @since 17.2.0
     */
    public static int followingTabs(R.Tab tab) {
    	P p = paragraphOf(tab);
    	if (p == null) return 0;
    	return ParagraphLeafIndex.of(p).followingTabs(tab);
    }

    /** Whether nothing visible follows this break in its paragraph.
     *  For each break of a paragraph, {@link ParagraphLeafIndex} reads the paragraph once.
     *  @since 17.0.5 */
    public static boolean isTrailingBreak(Br br) {
    	P p = paragraphOf(br);
    	if (p == null) return false;
    	return ParagraphLeafIndex.of(p).isTrailingBreak(br);
    }

    /**
     * Whether nothing visible precedes this break in its paragraph, and something
     * follows it: Word gives such a break a line of its own, the same way it does a
     * trailing one.  Measured (CR-001 &#xa7;4.3): a paragraph opening
     * <code>&lt;w:r&gt;&lt;w:br/&gt;&lt;/w:r&gt;</code> leaves Word a 25.7pt gap - two
     * 12.85pt lines - where ours was 13.1pt, and the text below it 13.8pt high.
     *
     * @since 17.1.0
     */
    public static boolean isLeadingBreak(Br br) {
    	P p = paragraphOf(br);
    	if (p == null) return false;
    	/* nothing visible before it (ParagraphLeafIndex: visibleBefore 0).
    	 * A paragraph of nothing but this break is two lines in Word - the empty line
    	 * before the break and the paragraph mark's line after it - so the break opens
    	 * the paragraph whether or not anything follows it.  Measured on a 311-page
    	 * corpus report whose every table is followed by such a paragraph, 152 of them
    	 * before a heading: Word's gap from the table's last row to the heading is the
    	 * row, two 11.15pt lines and the heading's 10pt before (53.8pt); with the line
    	 * before the break missing, ours was one line short (42.9).  A break which ends
    	 * a paragraph after text is not this case (something visible precedes it).
    	 * @since 17.2.0 */
    	return ParagraphLeafIndex.of(p).isLeadingBreak(br);
    }

    /**
     * Whether a run with no w:rPr of its own is hidden text: its paragraph's style, or the
     * document defaults, can carry w:vanish.  For the w:r templates, which hand a run with a
     * w:rPr to createBlockForRPr (where it is tested) and until 17.3.7 drew every other run.
     *
     * @param pPrNodeIt the w:pPr of the run's w:p (may be empty)
     * @since 17.3.7
     */
    public static boolean isHiddenRunWithoutRPr(AbstractWmlConversionContext conversionContext,
    		NodeIterator pPrNodeIt) {

    	try {
    		return HiddenText.isHiddenRun(conversionContext.getPropertyResolver(), toPPr(pPrNodeIt), null,
    				conversionContext.getCellContext());
    	} catch (Docx4JException e) {
    		log.warn("Couldn't resolve effective rPr for w:vanish: " + e.getMessage());
    		return false;
    	}
    }

    private static PPr toPPr(NodeIterator pPrNodeIt) {

    	PPr pPr = null;
		if (pPrNodeIt!=null) 
		{ 
    		Node n = pPrNodeIt.nextNode(); 
    		if (n!=null) {
    			try {
        			Unmarshaller u = Context.jc.createUnmarshaller();			
        			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
        			Object jaxb = u.unmarshal(n);
    				pPr =  (PPr)jaxb;
    			} catch (ClassCastException e) {
    				log.error("Couldn't cast  to PPr!");
    			} catch (JAXBException e) {
    				log.error(e.getMessage(), e);
				}        	        			
    		}
    	}
		return pPr;
    }

    /** Unmarshal the w:rPr, if there is one.  A w:paraRPr (ie the properties of the
     *  paragraph mark) is applied to the effective rPr of the paragraph. */
    private static RPr toRPr(AbstractWmlConversionContext conversionContext, NodeIterator rPrNodeIt, PPr pPr) {

    	RPr rPr = null;
		if (rPrNodeIt!=null) 
		{ 
    		Node n = rPrNodeIt.nextNode();
    		if (n!=null) {
    			try {
        			Unmarshaller u = Context.jc.createUnmarshaller();			
        			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
        			Object jaxb = u.unmarshal(n);
    				
    				if (jaxb instanceof RPr) {
    					rPr = (RPr)jaxb;
    				} else if (jaxb instanceof ParaRPr) {
    					// the paragraph mark's properties (CR-015 phase 2: an explicit call, no longer
    					// the run resolver's side effect for a null rPr)
    					rPr = conversionContext.getPropertyResolver().getEffectiveParagraphMarkRPr(pPr, conversionContext.getCellContext()); 
    	        		StyleUtil.apply((ParaRPr)jaxb, rPr); 				
    				}    				
    				
    			} catch (ClassCastException e) {
    				log.error("Couldn't cast  to RPr!");
    			} catch (JAXBException e) {
    				log.error(e.getMessage(), e);
				} catch (Docx4JException e) {
    				log.error(e.getMessage(), e);
				}        	        			
    		}
    	}
		return rPr;
    }
	
	
	/** Conversion of Nodes via Models and Converters
	 * 
	 * @param context 
	 * @param node
	 * @param childResults the already transformed node (element) content
	 * @return
	 */
	public static Node toNode(AbstractWmlConversionContext context, Node node, NodeList childResults) {
		return context.getWriterRegistry().toNode(context, node, childResults);
	}

	/** As above, but also making the pPr of the containing w:p available to the writer.
	 *
	 *  A writer which generates content of its own (a field) has no w:t to hang a font
	 *  off, and can't reach the containing paragraph itself (it is given the node
	 *  unmarshalled on its own), so it needs this in order to resolve the font the
	 *  same way an ordinary run's text is resolved.
	 *
	 * @param context
	 * @param node
	 * @param childResults the already transformed node (element) content
	 * @param pPrNodeIt the w:pPr of the containing w:p (may be empty)
	 * @since 17.0.3
	 */
	public static Node toNode(AbstractWmlConversionContext context, Node node, NodeList childResults,
			NodeIterator pPrNodeIt) {

		context.setCurrentPPr(toPPr(pPrNodeIt));
		try {
			return context.getWriterRegistry().toNode(context, node, childResults);
		} finally {
			context.setCurrentPPr(null);
		}
	}
	
	/** Next number of a footnote
	 * 
	 * @param context
	 * @return
	 */
    public static int getNextFootnoteNumber(AbstractWmlConversionContext context) {
    	return context.getNextFootnoteNumber();
    }
    
	public static int getCurrentFootnoteNumber(AbstractWmlConversionContext context) {
    	return context.getCurrentFootnoteNumber();
    }

	/**
	 * The footnote (or endnote) a w:footnoteReference/w:endnoteReference points at, by
	 * w:id.  Word numbers its separator w:id="-1" and continuation separator
	 * w:id="0", so a note's id is not its position in the part: fetching by position
	 * returned the note before the one referenced.  Falls back to position for a
	 * part whose ids don't resolve.
	 *
	 * @since 17.0.5
	 */
	public static CTFtnEdn findNote(List<CTFtnEdn> notes, String id) {
		for (CTFtnEdn note : notes) {
			if (note.getId() != null && note.getId().toString().equals(id)) {
				return note;
			}
		}
		int pos = Integer.parseInt(id);
		if (pos >= 0 && pos < notes.size()) {
			log.warn("Note with w:id " + id + " not found; using position " + pos);
			return notes.get(pos);
		}
		throw new IllegalArgumentException("No note with w:id " + id);
	}

	public static Node getFootnote(AbstractWmlConversionContext context, String id) {	
		WordprocessingMLPackage wmlPackage = context.getWmlPackage();
		CTFootnotes footnotes = wmlPackage.getMainDocumentPart().getFootnotesPart().getJaxbElement();
		
		// No @XmlRootElement on CTFtnEdn, so .. 
		CTFtnEdn ftn = findNote(footnotes.getFootnote(), id);
		Document d = XmlUtils.marshaltoW3CDomDocument( ftn,
				Context.jc, Namespaces.NS_WORD12, "footnote",  CTFtnEdn.class );
		if (log.isDebugEnabled()) {
			log.debug("Footnote " + id + ": " + XmlUtils.w3CDomNodeToString(d));
		}
		return d;
	}

    /** Next number of a endnote
     * 
     * @param context
     * @return
     */
    public static int getNextEndnoteNumber(AbstractWmlConversionContext context) {
    	return context.getNextEndnoteNumber();
    }

    //=====================================================
    // Handling of the PartTracker
    //=====================================================
	public static void setCurrentPart(AbstractWmlConversionContext context, Part currentPart) {
		context.setCurrentPart(currentPart);
	}

	public static Part getCurrentPart(AbstractWmlConversionContext context) {
		return context.getCurrentPart();
	}
	
	public static void setCurrentPartMainDocument(AbstractWmlConversionContext context) {
		context.setCurrentPartMainDocument();
	}

	/**
	 * The footnotes part made current while a footnote is converted (see
	 * {@link AbstractWmlConversionContext#enterPart}); an empty string, so that it can be called from inside the
	 * variable the note's content is built in, before it, with {@link #exitPart} after.
	 *
	 * @since 17.3.7
	 */
	public static String enterFootnotesPart(AbstractWmlConversionContext context) {
		context.enterPart(context.getWmlPackage().getMainDocumentPart().getFootnotesPart());
		return "";
	}

	/** As {@link #enterFootnotesPart}, the endnotes part.  @since 17.3.7 */
	public static String enterEndnotesPart(AbstractWmlConversionContext context) {
		context.enterPart(context.getWmlPackage().getMainDocumentPart().getEndNotesPart());
		return "";
	}

	/**
	 * For a stylesheet: a note's body is about to be converted ({@link AbstractWmlConversionContext#enterNote()});
	 * an empty string.  Called in the variable the body is built in, before it, with {@link #exitNote} after.
	 * @since 17.3.8
	 */
	public static String enterNote(AbstractWmlConversionContext context) {
		context.enterNote();
		return "";
	}

	/** The note's body is done; an empty string.  @since 17.3.8 */
	public static String exitNote(AbstractWmlConversionContext context) {
		context.exitNote();
		return "";
	}

	/**
	 * Whether the content being converted is in a note's body, where a reference to a note is written as nothing
	 * ({@link AbstractWmlConversionContext#isInNote()}).  @since 17.3.8
	 */
	public static boolean isInNote(AbstractWmlConversionContext context) {
		return context.isInNote();
	}

	/** The part current before the last enter...Part made current again; an empty string.  @since 17.3.7 */
	public static String exitPart(AbstractWmlConversionContext context) {
		context.exitPart();
		return "";
	}

	public static void setCurrentPartDefaultHeader(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		context.setCurrentPart(currentSection.getHeaderFooterPolicy().getDefaultHeader());
	}
	
	public static void setCurrentPartDefaultFooter(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		context.setCurrentPart(currentSection.getHeaderFooterPolicy().getDefaultFooter());
	}
	
    //=====================================================
    // Keeping track of headers and footers 
    //=====================================================
	
	// Yuck! Getting rid of as many of these as possible ....
	
	public static void moveNextSection(AbstractWmlConversionContext context) {
		context.getSections().next();
	}
	
	public static boolean hasDefaultHeaderOrFooter(AbstractWmlConversionContext context) {
	ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		return (currentSection.getHeaderFooterPolicy().getDefaultHeader()!=null) || 
			   (currentSection.getHeaderFooterPolicy().getDefaultFooter()!=null);     		
	}

	public static boolean hasFirstHeader(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		return (currentSection.getHeaderFooterPolicy().getFirstHeader() != null);
	}

	public static boolean hasEvenHeader(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		return (currentSection.getHeaderFooterPolicy().getEvenHeader() != null);
	}

	public static boolean hasDefaultHeader(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		return (currentSection.getHeaderFooterPolicy().getDefaultHeader() != null);
	}

	public static boolean hasFirstFooter(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		return (currentSection.getHeaderFooterPolicy().getFirstFooter() != null);
	}

	public static boolean hasEvenFooter(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		return (currentSection.getHeaderFooterPolicy().getEvenFooter() != null);
	}

	public static boolean hasDefaultFooter(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		return (currentSection.getHeaderFooterPolicy().getDefaultFooter() != null);
	}

	public static Node getFirstHeader(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		Hdr hdr = (Hdr)currentSection.getHeaderFooterPolicy().getFirstHeader().getJaxbElement();
		return XmlUtils.marshaltoW3CDomDocument(hdr);
	}

	public static Node getFirstFooter(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		Ftr ftr = (Ftr)currentSection.getHeaderFooterPolicy().getFirstFooter().getJaxbElement();
		return XmlUtils.marshaltoW3CDomDocument(ftr);
	}

	public static Node getEvenHeader(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		Hdr hdr = (Hdr)currentSection.getHeaderFooterPolicy().getEvenHeader().getJaxbElement();
		return XmlUtils.marshaltoW3CDomDocument(hdr);
	}

	public static Node getEvenFooter(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		Ftr ftr = (Ftr)currentSection.getHeaderFooterPolicy().getEvenFooter().getJaxbElement();
		return XmlUtils.marshaltoW3CDomDocument(ftr);

	}

	public static Node getDefaultHeader(AbstractWmlConversionContext context) {		
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		Hdr hdr = currentSection.getHeaderFooterPolicy().getDefaultHeader().getJaxbElement();
		return XmlUtils.marshaltoW3CDomDocument(hdr);

	}

	public static Node getDefaultFooter(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		Ftr ftr = (Ftr)currentSection.getHeaderFooterPolicy().getDefaultFooter().getJaxbElement();
		return XmlUtils.marshaltoW3CDomDocument(ftr);

	}

	public static void inFirstHeader(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		setCurrentPart(context, currentSection.getHeaderFooterPolicy().getFirstHeader());
	}

	public static void inEvenHeader(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		setCurrentPart(context, currentSection.getHeaderFooterPolicy().getEvenHeader());
	}

	public static void inDefaultHeader(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		setCurrentPart(context, currentSection.getHeaderFooterPolicy().getDefaultHeader());
	}

	public static void inFirstFooter(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		setCurrentPart(context, currentSection.getHeaderFooterPolicy().getFirstFooter());
	}

	public static void inEvenFooter(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		setCurrentPart(context, currentSection.getHeaderFooterPolicy().getEvenFooter());
	}

	public static void inDefaultFooter(AbstractWmlConversionContext context) {
		ConversionSectionWrapper currentSection = context.getSections().getCurrentSection();
		setCurrentPart(context, currentSection.getHeaderFooterPolicy().getDefaultFooter());
	}

    //=====================================================
    // Keeping track of footnotes and endnotes 
    //=====================================================
	public static boolean hasEndnotesPart(AbstractWmlConversionContext context) {
		return context.getWmlPackage().getMainDocumentPart().hasEndnotesPart();
	}
	
	public static Node getEndnotes(AbstractWmlConversionContext context) {
		return XmlUtils.marshaltoW3CDomDocument(
				context.getWmlPackage().getMainDocumentPart().getEndNotesPart().getJaxbElement());		
	}
	
	public static boolean hasFootnotesPart(AbstractWmlConversionContext context) {
		return context.getWmlPackage().getMainDocumentPart().hasFootnotesPart();
	}

	public static Node getFootnotes(AbstractWmlConversionContext context) {
		return XmlUtils.marshaltoW3CDomDocument(
				context.getWmlPackage().getMainDocumentPart().getFootnotesPart().getJaxbElement());		
	}

    //=====================================================
    // Keeping track of complex field definitions 
    //=====================================================
	public static void updateComplexFieldDefinition(AbstractWmlConversionContext context, NodeIterator fldCharNodeIt) {
	org.docx4j.wml.FldChar field = null;
	Node node = fldCharNodeIt.nextNode();
    	
		try {
			field = (org.docx4j.wml.FldChar)XmlUtils.unmarshal(
						node, 
						Context.jc, 
						org.docx4j.wml.FldChar.class);
		} catch (JAXBException e1) {
			e1.printStackTrace();
		}			
		
		STFldCharType fieldCharType = field.getFldCharType();
		
		if (fieldCharType==null) {
			if (log.isDebugEnabled()) {
				log.debug("Ignoring unrecognised: " + XmlUtils.w3CDomNodeToString(node));
			}
			
		} else {
			context.updateComplexFieldDefinition(fieldCharType);
		}
		
	}

	public static boolean isInComplexFieldDefinition(AbstractWmlConversionContext context) {
		return context.isInComplexFieldDefinition();
	}
	
	//=======================================================
	// Output of (debug) messages into the generated document
	//=======================================================
	public static DocumentFragment notImplemented(AbstractConversionContext context, NodeIterator nodes, String message) {
		return context.getMessageWriter().notImplemented(context, nodes, message);
	}
	
	public static DocumentFragment message(AbstractConversionContext context, String message) {
		return context.getMessageWriter().message(context, message);
	}
    
	//=======================================================
	// Logging support
	//=======================================================
	public static boolean isLoggingEnabled(AbstractConversionContext context) {
		return context.getLog().isDebugEnabled();
	}

	public static void logDebug(AbstractConversionContext context, String message) {
		context.getLog().debug(message);
	}	

	public static void logDebug(AbstractConversionContext context, NodeIterator ni, String message) {
		
		context.getLog().debug(message);
		Node n;
        while ((n = ni.nextNode()) != null) {
    		context.getLog().debug( XmlUtils.w3CDomNodeToString(n));
        }		
	}	
	
	public static void logInfo(AbstractConversionContext context, String message) {
		context.getLog().info(message);
	}	
	
	public static void logWarn(AbstractConversionContext context, String message) {
		
//		if (message.startsWith("XSLT_")) {
//			(new Throwable()).printStackTrace();
//		}
		
		context.getLog().warn(message);
	}
	
	
	
}
