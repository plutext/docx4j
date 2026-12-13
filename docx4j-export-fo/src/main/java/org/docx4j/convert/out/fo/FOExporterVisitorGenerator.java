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

import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.common.AbstractVisitorExporterDelegate;
import org.docx4j.convert.out.common.AbstractVisitorExporterDelegate.AbstractVisitorExporterGeneratorFactory;
import org.docx4j.convert.out.common.AbstractVisitorExporterGenerator;
import org.docx4j.convert.out.common.XsltCommonFunctions;
import org.docx4j.convert.out.common.writer.AbstractBrWriter;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.images.WordXmlPictureE10;
import org.docx4j.model.images.WordXmlPictureE20;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.wml.Br;
import org.docx4j.wml.CTFtnEdn;
import org.docx4j.wml.CTFtnEdnRef;
import org.docx4j.wml.DelText;
import org.docx4j.wml.P;
import org.docx4j.wml.PPr;
import org.docx4j.wml.R;
import org.docx4j.wml.RPr;
import org.docx4j.wml.RunDel;
import org.docx4j.wml.RunIns;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.STBrType;
import org.docx4j.wml.STPTabAlignment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

public class FOExporterVisitorGenerator extends AbstractVisitorExporterGenerator<FOConversionContext>{
	
	private static Logger log = LoggerFactory.getLogger(FOExporterVisitorGenerator.class);
	
	
	private static String XSL_FO = "http://www.w3.org/1999/XSL/Format";

	public static final AbstractVisitorExporterDelegate.AbstractVisitorExporterGeneratorFactory<FOConversionContext> GENERATOR_FACTORY = 
			new AbstractVisitorExporterGeneratorFactory<FOConversionContext>() {
				@Override
				public AbstractVisitorExporterGenerator<FOConversionContext> createInstance(
						FOConversionContext conversionContext,
						Document document, Node parentNode) {
					return new FOExporterVisitorGenerator(conversionContext, document, parentNode);
				}
			};
			
	
	private FOExporterVisitorGenerator(FOConversionContext conversionContext, Document document, Node parentNode) {
		super(conversionContext, document, parentNode);
	}

	@Override
	protected AbstractVisitorExporterGeneratorFactory<FOConversionContext> getFactory() {
		return GENERATOR_FACTORY;
	}

	@Override
	public List<Object> apply(Object o) {

		// FO-specific handling of elements the shared visitor has no case for;
		// the output matches the corresponding docx2fo.xslt templates.

		if (o instanceof P) {

			// Since 17.0.4, the paragraph block is built by the same code as the
			// XSLT pathway (children first, then wrap), rather than by handlePPr
			handleP((P)o);
			return null;

		} else if (((o instanceof org.docx4j.wml.CommentRangeStart || o instanceof org.docx4j.wml.CommentRangeEnd
				|| o instanceof org.docx4j.wml.R.CommentReference)
				&& org.docx4j.convert.out.fo.comments.CommentMarkers.active(conversionContext))
				|| org.docx4j.convert.out.fo.comments.ChangeBars.isMarker(o)) {

			// a tracked change's marker, for its bar (CR-100 phase 7), or
			// a comment balloon's anchor, where balloons are drawn (CR-100 phase 2b; the XSLT's template for these
			// elements writes the same); never among a table's rows, where FO takes no inline
			Node parent = getCurrentParent();
			if (org.docx4j.convert.out.fo.comments.ChangeBars.isMarker(o)
					&& ((org.jvnet.jaxb.lang.Child) o).getParent() instanceof P) {
				// a change's marker stands between the paragraph's runs, as the XSLT writes it, not inside the inline of
				// the run before it (the current parent): there it kept an empty run's inline, which is dropped
				// otherwise, and a line moved (gate x766, the ndb's 8ee210e927)
				parent = currentP != null ? currentP : parentNode;
			}
			if (parent != null && org.docx4j.convert.out.fo.comments.CommentMarkers.inFlow(o)
					&& org.docx4j.convert.out.fo.comments.CommentMarkers.canHold(parent)) {
				// made in the parent's own document: a table cell's content is built in one of its own
				Document owner = parent instanceof Document ? (Document) parent : parent.getOwnerDocument();
				Element marker = org.docx4j.convert.out.fo.comments.CommentMarkers.marker(conversionContext, owner, o);
				if (marker != null) parent.appendChild(marker);
			}
			return null;

		} else if (o instanceof org.docx4j.wml.CTPictureBase
				&& FOShapes.group((org.docx4j.wml.CTPictureBase)o)!=null) {

			// a VML group, in a w:pict or a w:object: drawn as one, its text boxes' text each in a container at its
			// shape's box (17.3.7, CR-086 phase 4)
			handleVmlGroup((org.docx4j.wml.CTPictureBase)o);
			return null;

		} else if ((o instanceof org.docx4j.dml.wordprocessingDrawing.Anchor
				|| o instanceof org.docx4j.dml.wordprocessingDrawing.Inline)
				&& (XsltFOFunctions.shapeTextBox(o)!=null || XsltFOFunctions.isDrawnShape(o))) {

			// a DrawingML shape's text box (wps:wsp/wps:txbx): its text, in a
			// container WordLayoutFixups positions as it does an anchored picture,
			// over the shape drawn (17.3.7, CR-080 phase 2); or, a shape with no
			// text to show, the drawing as a picture of its extent (phase 4).
			// @since 17.0.5
			handleShapeTextBox(o);
			return null;

		} else if ((o instanceof org.docx4j.dml.wordprocessingDrawing.Anchor
				|| o instanceof org.docx4j.dml.wordprocessingDrawing.Inline)
				&& XsltFOFunctions.isShapeGroup(o)) {

			// a DrawingML group or canvas: drawn as one, its shapes' text each in a container at its box
			// (17.3.7, CR-080 phase 3)
			handleShapeGroup(o);
			return null;

		} else if (o instanceof DelText) {

			if (!conversionContext.isInComplexFieldDefinition()) {
				// struck through and red, and otherwise as a w:t of its run: the run's font, its caps, no ligatures
				// (XsltCommonFunctions.fontSelectorForDeletedText, the XSLT's form, says what was measured).
				// Until 17.3.9 the text as it stood, which took the block's font.
				Element inline = createNode(document, NODE_INLINE);
				// red, or the run's own colour where the marks are drawn by author (its author's ink: CR-100 phase 7)
				inline.setAttribute("color", org.docx4j.convert.out.fo.comments.ChangeBars.deletedColour(conversionContext));
				inline.setAttribute("text-decoration", "line-through");
				org.docx4j.wml.Text text = XsltCommonFunctions.asText((DelText)o);
				DocumentFragment df = (DocumentFragment) (effectiveRPr!=null
						? conversionContext.getRunFontSelector().fontSelector(pPr, effectiveRPr, text, true)
						: conversionContext.getRunFontSelector().fontSelector(pPr, rPr, text));
				if (df != null) XmlUtils.treeCopy(df, inline);
				getCurrentParent().appendChild(inline);
			}
			return null;

		} else if (o instanceof RunIns || o instanceof RunDel) {

			// RunIns gets its styling wrapper in walkJAXBElements (its runs are
			// appended while walking); RunDel content is just traversed, with the
			// visible marking on the w:delText above.
			return null;

		} else if (o instanceof R.SoftHyphen) {

			if (!conversionContext.isInComplexFieldDefinition()) {
				getCurrentParent().appendChild(document.createTextNode("\u00AD"));
			}
			return null;

		} else if (o instanceof R.NoBreakHyphen) {

			/* An ordinary hyphen, and nothing else.  There is no glyph for NON-BREAKING
			 * HYPHEN U+2011 in many of the fonts these documents use, and the
			 * zero-width no-break space (U+FEFF) that used to follow the hyphen here is
			 * worse than nothing: FOP charges it the font's notdef advance wherever the
			 * glyph path is taken (an embedded TrueType with complex-script features on,
			 * which is every document in the corpora) and paints no ink for it, so every
			 * non-breaking hyphen opened a hole - measured 7.99pt at 10pt Tinos, 0.8em -
			 * and PDF text extraction read a word space in it: "Table 1-1 : Terms"
			 * against Word's "Table 1-1: Terms" (CR-001 ledger4 cause M44).
			 *
			 * Nothing is lost by dropping it.  FOP offers no break opportunity at a
			 * hyphen inside a word in the first place - the corpora's standing G15 gap,
			 * where Word breaks "multi-source" at its hyphen and we do not - so the
			 * joiner was suppressing a break that was never offered.  Should FOP's
			 * UAX #14 support gain that break, the non-breaking hyphen will need
			 * expressing some other way (U+2011 where the font has it, else a
			 * keep-together on the run). */
			if (!conversionContext.isInComplexFieldDefinition()) {
				getCurrentParent().appendChild(document.createTextNode("-"));
			}
			return null;

		} else if (o instanceof R.Cr) {

			if (!conversionContext.isInComplexFieldDefinition()) {
				/* Word draws a w:cr as it does a w:br, so one which opens or ends a paragraph has the empty line a
				 * w:br has there (see handleBr).  Measured on a bench document (95e967cf7b, Word for Mac): a heading
				 * ending <w:r><w:cr/></w:r> is one line taller in Word (39.36pt to the next heading's baseline
				 * where ours had 27.12), and the four pages after it sat 12 to 14pt above Word's.  @since 17.3.9 */
				XsltCommonFunctions.ParagraphLeafIndex leaves = leafIndex(o);
				if (leaves != null && leaves.isLeadingBreak((R.Cr) o)) {
					DocumentFragment line = XsltCommonFunctions.fontSelectorForGeneratedText(conversionContext, pPr, rPr, "\u00A0");
					if (line != null) getCurrentParent().appendChild(document.importNode(line, true));
				}
				if (footnoteNumber >= 0) {
					// no block inside a footnote's inline (see handleBr): an explicit break character
					getCurrentParent().appendChild(document.createTextNode("\u2028"));
				} else {
					// an empty block suffices for the line break (matching the XSLT,
					// whose template's literal space is stripped as stylesheet whitespace)
					Element block = createNode(document, NODE_BLOCK);
					block.setAttribute("white-space-treatment", "preserve");
					getCurrentParent().appendChild(block);
				}
				if (leaves != null && leaves.isTrailingBreak((R.Cr) o)) {
					DocumentFragment line = XsltCommonFunctions.fontSelectorForGeneratedText(conversionContext, pPr, rPr, "\u00A0");
					if (line != null) getCurrentParent().appendChild(document.importNode(line, true));
				}
			}
			return null;

		} else if (o instanceof CTFtnEdnRef) {

			// w:footnoteReference and w:endnoteReference share this class; look at
			// the JAXBElement wrapper in the containing run to tell them apart.
			// In a note's body, nothing: no mark, no note, no number used, as Word draws it
			// (AbstractWmlConversionContext.isInNote)
			if (!conversionContext.isInComplexFieldDefinition() && !conversionContext.isInNote()) {
				if ("endnoteReference".equals(refKind((CTFtnEdnRef)o))) {
					handleEndnoteReference();
				} else {
					handleFootnoteReference((CTFtnEdnRef)o);
				}
			}
			return null;

		} else if (o instanceof R.EndnoteRef) {

			// the number in the endnote itself; endnoteNumber is set by
			// FOExporterVisitorDelegate.appendSectionFooter when rendering endnotes
			if (endnoteNumber>=0 && !conversionContext.isInComplexFieldDefinition()) {
				appendNoteNumber(endnoteNumber);
			}
			return null;

		} else if (o instanceof R.FootnoteRef) {

			// the number in the footnote itself, styled by its own run (Word's
			// FootnoteReference style makes it a superscript); footnoteNumber is
			// set by handleFootnoteReference on the generator for the note's content
			if (footnoteNumber>=0 && !conversionContext.isInComplexFieldDefinition()) {
				DocumentFragment styled = XsltCommonFunctions.fontSelectorForGeneratedText(
						conversionContext, pPr, rPr, Integer.toString(footnoteNumber));
				XmlUtils.treeCopy(styled, getCurrentParent());
			}
			return null;

		} else if (o instanceof R.Separator
				|| o instanceof R.ContinuationSeparator) {

			// separators are generated (xsl-footnote-separator), not copied
			return null;

		} else if (o instanceof SdtElement) {

			// A borders/shading container inserted by the Containerization preprocess
			// (tag XSLT_PBdr/XSLT_Shd/XSLT_RPr) is rendered as a block/inline carrying
			// the borders/shading; any other sdt is traversed transparently, as in the
			// XSLT's w:sdt template
			SdtElement sdt = (SdtElement)o;
			if (partContainer(sdt)!=null) {
				// a merged continuous section at which the page-sequence's vertical margins
				// change (ConversionSectionWrapperFactory, CR-031): its content as it stands,
				// marked for the page masters chosen by content
				DocumentFragment part = document.createDocumentFragment();
				if (sdt.getSdtContent()!=null) {
					new TraversalUtil(sdt.getSdtContent().getContent(), childGenerator(part));
				}
				XsltFOFunctions.stampPart(conversionContext, part, partContainer(sdt));
				getCurrentParent().appendChild(part);
				return null;
			}
			if (isSpanAllContainer(sdt)) {
				// a part of a merged page-sequence with fewer columns than the
				// sequence (ConversionSectionWrapperFactory): a block spanning them all
				Element block = document.createElementNS(XSL_FO, "block");
				block.setAttribute("span", "all");
				XsltFOFunctions.stampSpanMarks(block, sdt.getSdtPr().getTag().getVal());
				getCurrentParent().appendChild(block);
				FOExporterVisitorGenerator generator = childGenerator(block);
				if (sdt.getSdtContent()!=null) {
					new TraversalUtil(sdt.getSdtContent().getContent(), generator);
				}
				return null;
			}
			if (indentContainer(sdt)!=null) {
				// a part of a merged page-sequence with other page margins
				// (ConversionSectionWrapperFactory): the difference is added to the
				// indents of its own paragraphs and tables
				DocumentFragment part = document.createDocumentFragment();
				if (sdt.getSdtContent()!=null) {
					new TraversalUtil(sdt.getSdtContent().getContent(), childGenerator(part));
				}
				XsltFOFunctions.shiftIndents(part, indentContainer(sdt));
				getCurrentParent().appendChild(part);
				return null;
			}
			String tag = containerTag(sdt);
			if (tag!=null) {
				handleXsltContainer(sdt, tag);
			}
			return null;

		} else if (o instanceof R.Ptab) {

			if (conversionContext.isInComplexFieldDefinition()) {
				return null;
			}
			// a tab stop at the end of the line, or at its centre; see
			// XsltFOFunctions.ptabToFO.  A centre ptab produced nothing at all until
			// 17.2.0, so the field it should have centred ran on from the one before it
			// (CR-001 batch 43, M43).
			STPTabAlignment alignment = ((R.Ptab)o).getAlignment();
			String kind = STPTabAlignment.RIGHT.equals(alignment) ? XsltFOFunctions.TAB_PTAB_RIGHT
					: STPTabAlignment.CENTER.equals(alignment) ? XsltFOFunctions.TAB_PTAB_CENTER
					: null;
			if (kind != null) {
				org.w3c.dom.DocumentFragment ptab = XsltFOFunctions.ptabToFO(conversionContext, kind);
				if (ptab != null) {
					getCurrentParent().appendChild(document.importNode(ptab, true));
				}
				return null;
			}
			return super.apply(o); // w:alignment="left": warn, as the XSLT does

		} else if (o instanceof org.docx4j.math.CTOMathPara
				|| o instanceof org.docx4j.math.CTOMath) {

			// equation -> MathML in fo:instream-foreign-object (rendered by the
			// jeuclid-fop plugin), or the equation's text if no renderer is present
			org.w3c.dom.DocumentFragment frag = XsltFOFunctions.mathToFO(conversionContext, o);
			if (frag != null) {
				getCurrentParent().appendChild(document.importNode(frag, true));
			}
			return null;

		} else if (o instanceof org.docx4j.wml.CTBookmark && (takesOnlyBlocks(getCurrentParent())
				|| (blockLevelContent && getCurrentParent() == parentNode))) {

			// a bookmark among blocks that no preprocess moved into a paragraph (BookmarkMover didn't reach a text
			// box's content until 17.3.8, and may be switched off): its anchor as an fo:block of its own, which takes
			// no space, as an fo:inline there is FO that XSL forbids.  Until 17.3.7 the whole PDF was lost (CR-089, class G: a content control's bookmarks
			// in a header's text box).
			org.w3c.dom.DocumentFragment frag = document.createDocumentFragment();
			convertToNode(conversionContext, o,
					org.docx4j.convert.out.common.writer.AbstractBookmarkStartWriter.WRITER_ID, document, frag);
			Node n = frag.getFirstChild();
			if (n == null) return null; // _GoBack, or a name used before
			Element block = createNode(document, NODE_BLOCK);
			if (n instanceof Element && n.getNextSibling() == null && !n.hasChildNodes()
					&& ((Element) n).hasAttribute("id")) {
				block.setAttribute("id", ((Element) n).getAttribute("id"));
			} else {
				block.appendChild(frag); // a writer of the caller's own: what it wrote, in a block
			}
			getCurrentParent().appendChild(block);
			return null;
		}

		return super.apply(o);
	}

	/** FO formatting objects whose children are blocks only (XSL-FO 1.1's (%block;)+ content), where an fo:inline is
	 *  invalid: content docx4j converts into one of these directly is at block level.  @since 17.3.7 */
	private static final java.util.Set<String> BLOCKS_ONLY = new java.util.HashSet<>(java.util.Arrays.asList(
			"flow", "static-content", "block-container", "table-cell", "list-item-label", "list-item-body",
			"footnote-body", "float"));

	static boolean takesOnlyBlocks(Node parent) {
		if (!(parent instanceof Element)) return false;
		if (XSL_FO.equals(parent.getNamespaceURI())) return BLOCKS_ONLY.contains(parent.getLocalName());
		// the w:tc a cell's content is collected under during the walk, for the table model: its children become
		// those of the fo:table-cell, or of the fo:block-container of an exact-height row (CR-089, class AS)
		return org.docx4j.openpackaging.parts.relationships.Namespaces.NS_WORD12.equals(parent.getNamespaceURI())
				&& "tc".equals(parent.getLocalName());
	}

	/** the number of the endnote whose content is being rendered (for w:endnoteRef);
	 *  set by FOExporterVisitorDelegate when appending the Endnotes block */
	protected int endnoteNumber = -1;

	/** the number of the footnote whose content is being rendered (for w:footnoteRef);
	 *  set by handleFootnoteReference.  @since 17.0.5 */
	protected int footnoteNumber = -1;

	/** the local name of the JAXBElement wrapping this reference in its run */
	private String refKind(CTFtnEdnRef ref) {
		return jaxbElementName(ref);
	}

	/**
	 * fo:footnote at the reference position: the number, styled by the
	 * reference's run (Word's FootnoteReference style makes it a superscript),
	 * and the note's paragraphs as the footnote body, as Word lays them out:
	 * no hanging indent, the number (w:footnoteRef) inline in the first
	 * paragraph.  Mirrors the XSLT's w:footnoteReference template.
	 */
	private void handleFootnoteReference(CTFtnEdnRef ref) {

		int fn = conversionContext.getNextFootnoteNumber();
		DocumentFragment fnStyled = XsltCommonFunctions.fontSelectorForGeneratedText(
				conversionContext, pPr, rPr, Integer.toString(fn));

		Element footnote = document.createElementNS(XSL_FO, "footnote");

		Element marker = document.createElementNS(XSL_FO, "inline");
		XmlUtils.treeCopy(fnStyled, marker);
		footnote.appendChild(marker);

		Element body = document.createElementNS(XSL_FO, "footnote-body");
		// the note's formatting is its own, not that of the paragraph it is referenced
		// from, which is where the body is written (CR-030 D10)
		XsltFOFunctions.resetInheritedFormatting(body);
		footnote.appendChild(body);

		// the footnote's content, found by w:id as the XSLT's getFootnote does
		try {
			CTFtnEdn ftn = XsltCommonFunctions.findNote(
					conversionContext.getWmlPackage().getMainDocumentPart()
					.getFootnotesPart().getJaxbElement().getFootnote(),
					ref.getId().toString());
			FOExporterVisitorGenerator generator = childGenerator(body);
			generator.footnoteNumber = fn;
			// numbered paragraphs in footnotes count in the footnotes part's own story,
			// across all the footnotes (CR-014 P7), not the body's
			conversionContext.enterStory(conversionContext.getNumberingStates().forPart(
					conversionContext.getWmlPackage().getMainDocumentPart().getFootnotesPart()));
			// the footnotes part current while it is converted: its relationships are its pictures' and links' (17.3.7)
			conversionContext.enterPart(conversionContext.getWmlPackage().getMainDocumentPart().getFootnotesPart());
			conversionContext.enterNote(); // a reference to a note in this one's body is written as nothing
			try {
				new TraversalUtil(ftn.getContent(), generator);
			} finally {
				conversionContext.exitNote();
				conversionContext.exitPart();
				conversionContext.exitStory();
			}
		} catch (Exception e) {
			log.error("Couldn't get footnote " + (ref.getId()==null ? "(no id)" : ref.getId())
					+ ": " + e.getMessage(), e);
		}

		getCurrentParent().appendChild(footnote);
	}

	/** superscript endnote number at the reference position */
	private void handleEndnoteReference() {

		appendNoteNumber(conversionContext.getNextEndnoteNumber());
	}

	private void appendNoteNumber(int number) {

		// styled by the run alone: Word raises it only if the run (usually via the
		// EndnoteReference style) is a superscript
		DocumentFragment styled = XsltCommonFunctions.fontSelectorForGeneratedText(
				conversionContext, pPr, rPr, Integer.toString(number));
		XmlUtils.treeCopy(styled, getCurrentParent());
	}

	/** A group or canvas, drawn, with its shapes' text. @since 17.3.7 (CR-080 phase 3) */
	private void handleShapeGroup(Object anchorOrInline) {

		XsltFOFunctions.ShapeGroup g = XsltFOFunctions.createShapeGroup(conversionContext, anchorOrInline, document);
		if (g==null) return;
		getCurrentParent().appendChild(XsltFOFunctions.placeInline(document, g.container, anchorOrInline));
		for (int i = 0; i < g.shapes.size(); i++) {
			Element container = g.texts.get(i);
			if (container==null) continue;
			conversionContext.enterTextBox();
			try {
				new TraversalUtil(g.shapes.get(i).getTxbx().getTxbxContent().getContent(), childGenerator(container));
			} finally {
				conversionContext.exitTextBox();
			}
		}
	}

	/** A VML group, drawn, with its text boxes' text. @since 17.3.7 (CR-086 phase 4) */
	private void handleVmlGroup(org.docx4j.wml.CTPictureBase pict) {

		FOShapes.VmlGroupFo g = FOShapes.vmlGroup(conversionContext, FOShapes.group(pict));
		if (g==null) return;
		for (int i = 0; i < g.boxes.size(); i++) {
			Element container = g.texts.get(i);
			if (container==null) continue;
			// converted here, then copied into the group's container, which is in the group's own document
			DocumentFragment text = document.createDocumentFragment();
			conversionContext.enterTextBox();
			try {
				new TraversalUtil(g.boxes.get(i).getTxbxContent().getContent(), childGenerator(text));
			} finally {
				conversionContext.exitTextBox();
			}
			XmlUtils.treeCopy(text.getChildNodes(), container);
		}
		if (g.frag.hasChildNodes()) getCurrentParent().appendChild(document.importNode(g.frag, true));
	}

	/** The shape's text box, as a positioned container of the box's paragraphs. @since 17.0.5 */
	private void handleShapeTextBox(Object anchorOrInline) {

		Element container = XsltFOFunctions.createShapeTextBox(conversionContext, anchorOrInline, document);
		if (container==null) return;
		// an inline shape on its line, in an fo:inline-container of its extent (17.3.7)
		getCurrentParent().appendChild(XsltFOFunctions.placeInline(document, container, anchorOrInline));
		// WordArt's text is in its drawing (17.3.7, CR-083)
		if (XsltFOFunctions.takeWordArt(container)) return;
		// a box too low for a line shows none of its text (17.3.8, CR-089 phase 9, AP)
		if (XsltFOFunctions.takeNoText(container)) return;
		org.docx4j.wml.CTTxbxContent txbx = XsltFOFunctions.shapeTextBox(anchorOrInline);
		if (txbx!=null) {
			conversionContext.enterTextBox();
			try {
				new TraversalUtil(txbx.getContent(), childGenerator(container));
			} finally {
				conversionContext.exitTextBox();
			}
		}
	}

	private static boolean isSpanAllContainer(SdtElement sdt) {
		return sdt.getSdtPr()!=null && sdt.getSdtPr().getTag()!=null && sdt.getSdtPr().getTag().getVal()!=null
				&& sdt.getSdtPr().getTag().getVal().startsWith(
						org.docx4j.convert.out.common.wrappers.ConversionSectionWrapperFactory.TAG_SPAN_ALL);
	}

	/** The tag value of an XSLT_Part container (a merged continuous section at which the
	 *  vertical margins change), or null.  @since 17.3.1 */
	private static String partContainer(SdtElement sdt) {
		if (sdt.getSdtPr()==null || sdt.getSdtPr().getTag()==null || sdt.getSdtPr().getTag().getVal()==null) return null;
		String val = sdt.getSdtPr().getTag().getVal();
		return val.startsWith(
				org.docx4j.convert.out.common.wrappers.ConversionSectionWrapperFactory.TAG_PART) ? val : null;
	}

	/** The tag value of an XSLT_Ind container (a merged continuous section with other
	 *  page margins), or null.  @since 17.0.5 */
	private static String indentContainer(SdtElement sdt) {
		if (sdt.getSdtPr()==null || sdt.getSdtPr().getTag()==null || sdt.getSdtPr().getTag().getVal()==null) return null;
		String val = sdt.getSdtPr().getTag().getVal();
		return val.startsWith(
				org.docx4j.convert.out.common.wrappers.ConversionSectionWrapperFactory.TAG_INDENT) ? val : null;
	}

	@Override
	protected String runFoId(R r) {
		return conversionContext.runFoId(r);
	}

	@Override
	public boolean shouldTraverse(Object o) {

		if (o instanceof P) {
			// its contents were already converted in apply (handleP)
			return false;
		}
		if (o instanceof SdtElement && (isSpanAllContainer((SdtElement)o) || indentContainer((SdtElement)o)!=null
				|| partContainer((SdtElement)o)!=null
				|| containerTag((SdtElement)o)!=null)) {
			// its contents were already converted in apply (handleXsltContainer)
			return false;
		}
		if ((o instanceof org.docx4j.dml.wordprocessingDrawing.Anchor
				|| o instanceof org.docx4j.dml.wordprocessingDrawing.Inline)
				&& (XsltFOFunctions.isShape(o) || XsltFOFunctions.isShapeGroup(o))) {
			// its text box was already converted in apply (handleShapeTextBox, handleShapeGroup), or Word shows none (CR-080)
			return false;
		}
		if (o instanceof org.docx4j.wml.CTPictureBase && FOShapes.group((org.docx4j.wml.CTPictureBase)o)!=null) {
			// a VML group: drawn, its text boxes converted, in apply (handleVmlGroup)
			return false;
		}
		if (o instanceof org.docx4j.math.CTOMath
				|| o instanceof org.docx4j.math.CTOMathPara) {
			// handled whole in apply(); don't descend into the OMML children
			return false;
		}
		return super.shouldTraverse(o);
	}

	/**
	 * Convert the paragraph's children into a fragment first (cf the XSLT's
	 * childResults), then wrap them in the paragraph's fo:block (or fo:list-block)
	 * via the shared XsltFOFunctions.createBlockForPPr — the same code the XSLT
	 * pathway uses, so list structure, empty-paragraph preservation, the
	 * paragraph-mark sz/lang line-height contribution, hyphenation, leader handling
	 * and the bidi block-container all behave identically.
	 *
	 * @since 17.0.4
	 */
	/** A table's cells and a text box's paragraphs, in a note, are converted as in the note: the note numbers carried,
	 *  as {@link #childGenerator} carries them.  A w:br in a table in a footnote was the block-in-inline idiom, which
	 *  FOP refuses anywhere inside fo:footnote, and the document was lost (CR-089 round 3, class X).  @since 17.3.8 */
	@Override
	protected void inheritInto(AbstractVisitorExporterGenerator<FOConversionContext> child) {
		if (child instanceof FOExporterVisitorGenerator) {
			((FOExporterVisitorGenerator) child).footnoteNumber = footnoteNumber;
			((FOExporterVisitorGenerator) child).endnoteNumber = endnoteNumber;
		}
	}

	/** A generator for nested content, carrying the note numbers w:footnoteRef and
	 *  w:endnoteRef render (a note's paragraphs are converted by child generators). */
	private FOExporterVisitorGenerator childGenerator(Node parent) {
		FOExporterVisitorGenerator generator = (FOExporterVisitorGenerator)
				getFactory().createInstance(conversionContext, document, parent);
		generator.footnoteNumber = footnoteNumber;
		generator.endnoteNumber = endnoteNumber;
		return generator;
	}

	private void handleP(P p) {

		// CR-012: the paragraph's id (null unless PP_FO_PARAGRAPH_IDS), and the count its
		// runs' ids are taken from, open while its content is converted
		String foId = conversionContext.beginParagraph(p.getParaId());
		// the paragraph's table context, for every resolution while it is converted (CR-030)
		org.docx4j.model.table.CellContext outer = conversionContext.enterParagraph(p);
		try {
			handleP(p, foId);
		} finally {
			conversionContext.exitParagraph(outer);
			conversionContext.endParagraph();
		}
	}

	private void handleP(P p, String foId) {

		DocumentFragment childResults = document.createDocumentFragment();
		FOExporterVisitorGenerator generator = childGenerator(childResults);
		try {
			// the effective pPr, for font selection within the paragraph (as before)
			generator.pPr = conversionContext.getPropertyResolver().getEffectivePPr(p.getPPr(), conversionContext.getCellContext());
			// the resolved pPr has no w:pStyle; RunFontSelector needs it to apply the
			// paragraph style's run properties (fonts, size, w:kern) to the runs, as
			// the XSLT pathway does with the raw pPr (found by KernedRunsTest, 17.0.5)
			if (generator.pPr != null && generator.pPr.getPStyle() == null
					&& p.getPPr() != null && p.getPPr().getPStyle() != null) {
				generator.pPr = XmlUtils.deepCopy(generator.pPr);
				generator.pPr.setPStyle(p.getPPr().getPStyle());
			}
		} catch (Docx4JException e) {
			log.error(e.getMessage(), e);
		}
		new TraversalUtil(p.getContent(), generator);
		if (org.docx4j.convert.out.fo.comments.CommentMarkers.active(conversionContext)) {
			// a range's end between this paragraph's cell and the next ends on its last line (CR-100; the XSLT's
			// w:p template writes the same)
			for (Object end : org.docx4j.convert.out.fo.comments.CommentMarkers.endsAfterCell(p)) {
				Element marker = org.docx4j.convert.out.fo.comments.CommentMarkers.marker(conversionContext, document, end);
				if (marker != null) childResults.appendChild(marker);
			}
		}

		String pStyleVal = (p.getPPr()!=null && p.getPPr().getPStyle()!=null
				? p.getPPr().getPStyle().getVal() : null);
		DocumentFragment block = XsltFOFunctions.createBlockForPPr(
				conversionContext, p.getPPr(), pStyleVal, childResults,
				org.docx4j.convert.out.common.HiddenText.endsCell(p));
		if (block!=null) {
			// CR-012: the paragraph's id on its outermost block (fo:block, fo:list-block
			// or the bidi fo:block-container), so that FOP's area tree names, in prod-id,
			// the paragraph each block area came from
			if (foId!=null && block.getFirstChild() instanceof Element) {
				((Element)block.getFirstChild()).setAttribute("id", foId);
			}
			(tc.peek()!=null ? tc.peek() : parentNode)
					.appendChild(document.importNode(block, true));
		}
		currentP = null;
		currentSpan = null;
	}

	/**
	 * The Containerization tag if this sdt is a borders/shading container in a shape
	 * we can render (cf the cases of the XSLT's w:sdt template); null otherwise.
	 */
	private String containerTag(SdtElement sdt) {

		if (sdt.getSdtPr()==null
				|| sdt.getSdtPr().getTag()==null
				|| sdt.getSdtPr().getTag().getVal()==null) return null;
		String tag = sdt.getSdtPr().getTag().getVal();
		if (!tag.contains("XSLT_")) return null;
		if (firstPPPr(sdt)!=null || sdtPrRPr(sdt)!=null) return tag;
		return null;
	}

	/** the pPr of the container's first paragraph (looking through a nested
	 *  container, as a borders container may directly hold a shading one) */
	private PPr firstPPPr(SdtElement sdt) {
		P first = firstP(sdt);
		return first == null ? null : first.getPPr();
	}

	/** The paragraph whose w:pPr a container takes: its first, or its inner sdt's first. */
	private P firstP(SdtElement sdt) {

		if (sdt.getSdtContent()==null) return null;
		P p = firstP(sdt.getSdtContent().getContent());
		if (p!=null) return p;
		for (Object o : sdt.getSdtContent().getContent()) {
			o = XmlUtils.unwrap(o);
			if (o instanceof SdtElement) {
				SdtElement inner = (SdtElement)o;
				return (inner.getSdtContent()==null ? null
						: firstP(inner.getSdtContent().getContent()));
			}
		}
		return null;
	}

	private P firstP(List<Object> content) {

		for (Object o : content) {
			o = XmlUtils.unwrap(o);
			if (o instanceof P) return (P)o;
		}
		return null;
	}

	private RPr sdtPrRPr(SdtElement sdt) {

		if (sdt.getSdtPr()==null) return null;
		for (Object o : sdt.getSdtPr().getRPrOrAliasOrLock()) {
			o = XmlUtils.unwrap(o);
			if (o instanceof RPr) return (RPr)o;
		}
		return null;
	}

	private void handleXsltContainer(SdtElement sdt, String tag) {

		// convert the contents first (cf the XSLT's childResults)
		DocumentFragment childResults = document.createDocumentFragment();
		if (sdt.getSdtContent()!=null) {
			FOExporterVisitorGenerator generator = childGenerator(childResults);
			generator.pPr = pPr; // a run-level container keeps its paragraph context
			new TraversalUtil(sdt.getSdtContent().getContent(), generator);
		}

		PPr containerPPr = firstPPPr(sdt);
		if (containerPPr!=null) {
			// pStyleVal: the XSLT evaluates w:pPr/w:pStyle relative to the w:sdt,
			// which selects nothing, so pass null (default paragraph style)
			// the container's block is the first paragraph's, so it is resolved in that
			// paragraph's table context: in a cell, the table style's spacing is the
			// container's too (CR-030 phase 3; through the preprocess's synthetic style,
			// which the container's w:pPr named, until then)
			org.docx4j.model.table.CellContext outer = conversionContext.enterParagraph(firstP(sdt));
			DocumentFragment result;
			try {
				result = XsltFOFunctions.createBlockForSdt(
					conversionContext, containerPPr, null, childResults, tag);
			} finally {
				conversionContext.exitParagraph(outer);
			}
			if (result!=null) {
				(tc.peek()!=null ? tc.peek() : parentNode)
						.appendChild(document.importNode(result, true));
			}
		} else {
			DocumentFragment result = XsltFOFunctions.createInlineForSdt(
					conversionContext, sdtPrRPr(sdt), childResults);
			if (result!=null) {
				(currentP!=null ? currentP : parentNode)
						.appendChild(document.importNode(result, true));
			}
		}
	}

	@Override
	public void walkJAXBElements(Object o) {

		if (o instanceof RunIns
				&& !conversionContext.isInComplexFieldDefinition()) {

			Element wrapper = createNode(document, NODE_INLINE);
			wrapper.setAttribute("color", "blue");
			wrapper.setAttribute("text-decoration", "underline");
			(currentP != null ? currentP : parentNode).appendChild(wrapper);

			// the w:ins contains runs; have them append their spans to the wrapper
			Element savedP = currentP;
			Element savedSpan = currentSpan;
			currentP = wrapper;
			try {
				super.walkJAXBElements(o);
			} finally {
				currentP = savedP;
				currentSpan = savedSpan;
			}
			return;
		}

		super.walkJAXBElements(o);
	}

	@Override
	protected DocumentFragment createImage(int imgType, FOConversionContext conversionContext, Object anchorOrInline) {
			switch (imgType) {
			case IMAGE_E10:
				if (anchorOrInline instanceof org.docx4j.wml.CTPictureBase) {
					// VML WordArt: drawn, not taken for a picture (CR-083 phase 4)
					DocumentFragment art = XsltFOFunctions.createVmlWordArt(conversionContext, anchorOrInline);
					if (art != null) return art;
				}
				DocumentFragment e10 = WordXmlPictureE10.createXslFoImgE10(conversionContext, anchorOrInline);
				if (anchorOrInline instanceof org.docx4j.wml.CTPictureBase) {
					// an absolutely positioned VML picture is placed as Word places it,
					// instead of taking a line at the end of its paragraph.  @since 17.1.0
					// (w:pict and, since 17.1.0, w:object alike)
					org.docx4j.vml.VmlShapeElements shape
							= vmlShape((org.docx4j.wml.CTPictureBase)anchorOrInline);
					if (shape instanceof org.docx4j.vml.VmlAllCoreAttributes) {
						e10 = XsltFOFunctions.anchorVmlPicture(conversionContext, e10,
								((org.docx4j.vml.VmlAllCoreAttributes)shape).getStyle(), vmlWrapType(shape),
								(org.docx4j.wml.CTPictureBase)anchorOrInline);
					}
				}
				return e10;
			case IMAGE_E20:
				return WordXmlPictureE20.createXslFoImgE20(conversionContext, anchorOrInline);
			}
		return null;
	}

	/** A w:object's VML shape, drawn as a w:pict's is (CR-086 phase 2).  @since 17.3.7 */
	@Override
	protected DocumentFragment createVmlShape(FOConversionContext conversionContext, Object object) {
		return XsltFOFunctions.createVmlShape(conversionContext, object);
	}

	/** A chart's box: an fo:instream-foreign-object of its extent, anchored as a picture
	 *  would be (CR-035).  @since 17.3.3 */
	@Override
	protected DocumentFragment createChartBox(FOConversionContext conversionContext, Object anchorOrInline) {
		return org.docx4j.model.chart.ChartBox.createXslFo(conversionContext, anchorOrInline);
	}

	/** A SmartArt diagram: a picture of its extent, its shapes drawn from its cache (the XSLT's createSmartArt).
	 *  @since 17.3.7 (CR-082 phase 1) */
	@Override
	protected DocumentFragment createDiagramBox(FOConversionContext conversionContext, Object anchorOrInline) {
		Element picture;
		try {
			picture = XsltFOFunctions.createSmartArt(conversionContext, anchorOrInline, document);
		} catch (RuntimeException e) {
			// as the XSLT's form: logged, and the conversion goes on
			log.error(e.getMessage(), e);
			return null;
		}
		if (picture==null) return null;
		DocumentFragment f = document.createDocumentFragment();
		f.appendChild(picture);
		return f;
	}

	// vmlShape and vmlWrapType moved to AbstractVisitorExporterGenerator in 17.1.0,
	// so the w:object branch there can use them too.

	@Override
	protected Element createNode(Document doc, int nodeType) {
		switch (nodeType) {
			case NODE_BLOCK:
				return document.createElementNS(XSL_FO, "block");
			case NODE_INLINE:
				return document.createElementNS(XSL_FO, "inline");
		}
		return null;
	}
	
	@Override
	protected void handleBr(Br br) {
		
		
		/* Is there a w:br immediately before this one?
		
	      If this is the first child of this w:r, and the w:r is preceded by another w:r, look at its last child
	
		  If this is not the first child of this w:r, look at the preceding sibling
*/
		
		boolean firstBr = true; // until proven otherwise

		/* Whether the break is drawn as a line break: a text-wrapping one, and in a note a page or column break too, as
		 * Word draws them there (round cr089-p7b, x01 to x04: the note's next text on its next line, where a w:br puts it;
		 * the body and the page unmoved; its save keeps the type).  In a footnote a page break had been the block
		 * BrWriter writes, which FOP refuses in an fo:inline under fo:footnote, and the whole PDF was lost (CR-089 round
		 * 5's class X2); in an endnote, a page break.  @since 17.3.8 */
		boolean lineBreak = br.getType()==null || br.getType().equals(STBrType.TEXT_WRAPPING)
				|| footnoteNumber >= 0 || endnoteNumber >= 0;
		
		R r = (R)br.getParent();
		int pos = getPos(r.getContent(), br);
		if (pos<0) {
			log.error("Couldn't locate w:br in w:r");
		}
		else if (pos==0) {
			// Need to look in preceding run
			Object rParent = r.getParent();
			// Handle just the case where this is w:p for now
			if(rParent instanceof P) {
				P parentP = (P)rParent;
				pos = getPos(parentP.getContent(), r);
				if (pos<0) {
					log.error("Couldn't locate w:r in w:p");
				} else if (pos>0) {
					// the run before, past any empty run, which lays out nothing: an empty one there had been an index of
					// -1, which lost the paragraph (the whole PDF until 17.3.8; CR-089 round 2's guard found it)
					int k = pos - 1;
					while (k > 0 && parentP.getContent().get(k) instanceof R
							&& ((R) parentP.getContent().get(k)).getContent().isEmpty()) {
						k--;
					}
					Object beforeR = parentP.getContent().get(k);
					if (beforeR instanceof R) {
						List list = ((R)beforeR).getContent();
						Object previous = list.isEmpty() ? null : list.get(list.size()-1);
						if (previous instanceof Br) {
							firstBr=false;
						}
					} else {
//						System.out.println(beforeR.getClass().getName());
						
					}
				}
			} else {
				log.info("TODO: handle run parent " + rParent.getClass().getName());
			}
		} else {
			Object previous = r.getContent().get(pos-1);
			if (previous instanceof Br) {
				firstBr=false;
			} else {
//				System.out.println("previous: " + previous.getClass().getName());
			}
		}
		
		if (lineBreak
				&& leafIndex(br) != null && leafIndex(br).isLeadingBreak(br)) {
			// Word gives a break which opens a paragraph an empty line of its own, as it
			// does one which ends it (measured, CR-001 §4.3); a no-break space makes one
			DocumentFragment line = XsltCommonFunctions.fontSelectorForGeneratedText(conversionContext, pPr, rPr, "\u00A0");
			if (line != null) getCurrentParent().appendChild(document.importNode(line, true));
		}

		if (footnoteNumber >= 0
				&& lineBreak) {
			// in a footnote the block-in-inline idiom BrWriter writes is forbidden (XSL 1.1 6.6.7: an fo:inline
			// descending from fo:footnote may not have block-level children; FOP throws a ValidationException and
			// the whole export is lost, measured on a manual whose footnote held two URLs on a w:br); U+2028 LINE
			// SEPARATOR is an explicit break for FOP's line breaker (CharUtilities.isExplicitBreak), no glyph drawn
			getCurrentParent().appendChild(document.createTextNode("\u2028"));
		} else if ((!firstBr) &&
				lineBreak) {

			// ie  a soft-return following another
			// 
			Element ret = createNode(document, NODE_BLOCK);
			// see http://stackoverflow.com/a/3664468/1031689 answer
			// at http://stackoverflow.com/questions/3661483/inserting-a-line-break-in-a-pdf-generated-from-xsl-fo-using-xslvalue-of
			ret.setAttribute("linefeed-treatment", "preserve");
			ret.setAttribute("white-space-treatment", "preserve");
			ret.setTextContent("\n");
			BrWriter.markClear(ret, br); // @since 17.3.9

			getCurrentParent().appendChild(ret); // should be spanEl
			
		} else {
			// Usual case
			// a typed break drawn as a line break goes as a plain one, keeping its w:clear (@since 17.3.9)
			Br lineBr = br;
			if (lineBreak && br.getType()!=null) {
				lineBr = new Br();
				if (br.getType().equals(STBrType.TEXT_WRAPPING)) lineBr.setClear(br.getClear());
			}
			convertToNode(conversionContext,
					  lineBr, AbstractBrWriter.WRITER_ID,
					  document, getCurrentParent() );
			
		}

		if (lineBreak
				&& leafIndex(br) != null && leafIndex(br).isTrailingBreak(br)) {
			// Word gives a break at the end of a paragraph an empty line of its own
			// (measured, CR-001 §6.10); a no-break space in the run's font makes one
			DocumentFragment line = XsltCommonFunctions.fontSelectorForGeneratedText(conversionContext, pPr, rPr, "\u00A0");
			if (line != null) getCurrentParent().appendChild(document.importNode(line, true));
		}
		
		if (!lineBreak && (br.getType()!=null
				  && (br.getType().equals(STBrType.PAGE)
				      || br.getType().equals(STBrType.COLUMN)))) {
			// the break is a block, so the inline it would otherwise continue is finished
			// (a column break as much as a page break; @since 17.1.0)
			currentSpan=null;
		}
	}
	
	
	@Override
	protected void convertTabToNode(FOConversionContext conversionContext, Document document, org.docx4j.wml.R.Tab tab) throws DOMException {
		XsltCommonFunctions.ParagraphLeafIndex leaves = leafIndex(tab);
		leadingTabOrdinal = leaves == null ? -1 : leaves.leadingTabOrdinal(tab);
		tabOrdinal = leaves == null ? 0 : leaves.tabOrdinal(tab);
		followingTabs = leaves == null ? 0 : leaves.followingTabs(tab);
		try {
			convertTabToNode(conversionContext, document);
		} finally {
			leadingTabOrdinal = -1;
			tabOrdinal = 0;
			followingTabs = 0;
		}
	}

	/** The leaves of the paragraph whose tabs and breaks are being converted, read once for the paragraph, not once
	 *  for each tab and break: that was quadratic in a paragraph's breaks (CR-089 round 4, class AA: 16,383 breaks in
	 *  25 paragraphs, past 300 s).  @since 17.3.8 */
	private XsltCommonFunctions.ParagraphLeafIndex leafIndex;

	/** The index of the leaf's paragraph (null where it is in none), made again for another paragraph, or for a leaf
	 *  the one made doesn't hold.  @since 17.3.8 */
	private XsltCommonFunctions.ParagraphLeafIndex leafIndex(Object leaf) {
		P p = XsltCommonFunctions.paragraphOf(leaf);
		if (p == null) return null;
		if (leafIndex == null || leafIndex.paragraph() != p || !leafIndex.contains(leaf)) {
			leafIndex = XsltCommonFunctions.ParagraphLeafIndex.of(p);
		}
		return leafIndex;
	}

	/** the tab being converted: how many tabs precede it at its paragraph's start, or -1 */
	private int leadingTabOrdinal = -1;
	/** the tab being converted: how many tabs precede it in its paragraph */
	private int tabOrdinal = 0;
	/** the tab being converted: how many tabs follow it in its paragraph.  @since 17.2.0 */
	private int followingTabs = 0;

	@Override
	protected void convertTabToNode(FOConversionContext conversionContext, Document document) throws DOMException {

		if (!conversionContext.isInComplexFieldDefinition()) {

			// shared with the XSLT pathway's w:tab template
			org.w3c.dom.DocumentFragment frag = XsltFOFunctions.tabToFO(conversionContext, pPr, rPr,
					tabOrdinal, leadingTabOrdinal < 0 ? 1 : 0, followingTabs);
			if (frag!=null) getCurrentParent().appendChild(document.importNode(frag, true));
		}
	}

	
    /**
     * Not used by this generator since 17.0.4: the paragraph block is built via
     * XsltFOFunctions.createBlockForPPr (see handleP), the same code as the XSLT
     * pathway, and sdt containers via createBlockForSdt (see handleXsltContainer).
     */
    @Override
	protected Element handlePPr(FOConversionContext conversionContext, PPr pPrDirect, boolean sdt,
			Element currentParent) throws Docx4JException {

        return currentParent;
    }
	

    
    /**
     * The run's effective properties as attributes of its fo:inline: the document
     * defaults, the paragraph style's run properties, the run's character style and its
     * direct formatting.  Called for every run since 17.2.0, rPr or not, so each inline
     * carries its own size and font instead of inheriting the block's.
     *
     * @param pPrDirect the paragraph's own w:pPr, or null
     * @param rPrDirect the run's own w:rPr, or null
     * @throws Docx4JException 
     */
    @Override
	protected void handleRPr(
    		FOConversionContext conversionContext,
    		PPr pPrDirect,
    		RPr rPrDirect, Element currentParent ) throws Docx4JException {

    	PropertyResolver propertyResolver = conversionContext.getPropertyResolver();
    	
    	
        try {
        	RPr rPr = propertyResolver.getEffectiveRPr(rPrDirect, pPrDirect, conversionContext.getCellContext());
        	effectiveRPr = rPr; // for RunFontSelector: the run is resolved once (CR-016 phase 1)
        	
				
			if (getLog().isDebugEnabled() && rPr!=null) {					
				getLog().debug(XmlUtils.marshaltoString(rPr, true, true));					
			}
			
			//if (rPr!=null) {
				XsltFOFunctions.createFoAttributes(conversionContext.getWmlPackage(), rPr, ((Element)currentParent) );
			//}
			// a run's text effects, through the renderer's painter (CR-083 phase 5)
			TextEffectsFo.mark(conversionContext.getWmlPackage(), conversionContext.getConversionSettings(), rPr,
					(Element) currentParent);
			StyleRefMarkers.hintRunStyle(rPrDirect, (Element) currentParent);
			
						
		} catch (Exception e) {
			getLog().error(e.getMessage(), e);
		} 
    	
    }

	// Note: prior to 17.0.1, rtlAwareAppendChildToCurrentP was overridden here to
	// wrap a w:rtl run's inline in <fo:bidi-override direction="rtl"
	// unicode-bidi="embed">.  That actively broke FOP's own bidi processing
	// (unshaped Arabic, and wrong run order in mixed RTL/LTR paragraphs); see
	// issue 660 and the TextDirection class.  The base implementation now does
	// what the interim override did.
}
