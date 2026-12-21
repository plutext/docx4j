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

import java.util.List;

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.common.AbstractVisitorExporterDelegate;
import org.docx4j.convert.out.common.AbstractVisitorExporterDelegate.AbstractVisitorExporterGeneratorFactory;
import org.docx4j.convert.out.common.AbstractVisitorExporterGenerator;
import org.docx4j.convert.out.common.writer.AbstractBrWriter;
import org.docx4j.model.images.WordXmlPictureE10;
import org.docx4j.model.images.WordXmlPictureE20;
import org.docx4j.convert.out.common.XsltCommonFunctions;
import org.docx4j.wml.Br;
import org.docx4j.wml.CTFtnEdnRef;
import org.docx4j.wml.CTMoveBookmark;
import org.docx4j.wml.CTMoveFromRangeEnd;
import org.docx4j.wml.CTMoveToRangeEnd;
import org.docx4j.wml.DelText;
import org.docx4j.wml.P;
import org.docx4j.wml.PPr;
import org.docx4j.wml.R;
import org.docx4j.wml.RPr;
import org.docx4j.wml.RunDel;
import org.docx4j.wml.RunIns;
import org.docx4j.wml.RunTrackChange;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.SdtElement;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

public class HTMLExporterVisitorGenerator extends AbstractVisitorExporterGenerator<HTMLConversionContext>{

	public static final AbstractVisitorExporterDelegate.AbstractVisitorExporterGeneratorFactory<HTMLConversionContext> GENERATOR_FACTORY = 
			new AbstractVisitorExporterGeneratorFactory<HTMLConversionContext>() {
				@Override
				public AbstractVisitorExporterGenerator<HTMLConversionContext> createInstance(
						HTMLConversionContext conversionContext,
						Document document, Node parentNode) {
					return new HTMLExporterVisitorGenerator(conversionContext, document, parentNode);
				}
			};
			
	
	private HTMLExporterVisitorGenerator(HTMLConversionContext conversionContext, Document document, Node parentNode) {
		super(conversionContext, document, parentNode);
	}

	@Override
	protected AbstractVisitorExporterGeneratorFactory<HTMLConversionContext> getFactory() {
		return GENERATOR_FACTORY;
	}

	@Override
	public List<Object> apply(Object o) {

		// HTML-specific handling of elements the shared visitor has no case for;
		// the output matches the corresponding docx2xhtml-core.xslt templates.

		if ((o instanceof org.docx4j.dml.wordprocessingDrawing.Anchor
				|| o instanceof org.docx4j.dml.wordprocessingDrawing.Inline)
				&& HtmlShapes.graphic(o)!=null) {

			// a DrawingML shape, group or canvas: its box, its drawing, its text over it
			// (17.3.7, CR-080 phase 5); until then its text was written as paragraphs in
			// its anchor's, and nothing drawn
			handleShape(o);
			return null;

		} else if (o instanceof P) {

			// Since 17.0.4, the paragraph element is built by the same code as the
			// XSLT pathway (children first, then wrap), rather than by handlePPr
			handleP((P)o);
			return null;

		} else if (o instanceof DelText) {

			if (!conversionContext.isInComplexFieldDefinition()) {
				if (deletionDepth > 0) {
					// in a <del> already (CR-046 phase 3)
					getCurrentParent().appendChild(document.createTextNode(((DelText)o).getValue()));
				} else {
					Element span = createNode(document, NODE_INLINE);
					span.setAttribute("class", "del");
					span.setTextContent(((DelText)o).getValue());
					getCurrentParent().appendChild(span);
				}
			}
			return null;

		} else if (o instanceof RunIns || o instanceof RunDel
				|| o instanceof RunTrackChange) {

			// w:ins/w:moveTo and w:del/w:moveFrom get their <ins> or <del> wrapper in
			// walkJAXBElements (their runs are appended while walking)
			return null;

		} else if (o instanceof R.SoftHyphen) {

			if (!conversionContext.isInComplexFieldDefinition()) {
				getCurrentParent().appendChild(document.createTextNode("\u00AD"));
			}
			return null;

		} else if (o instanceof R.NoBreakHyphen) {

			// U+2011 NON-BREAKING HYPHEN (browsers can be trusted to have a glyph,
			// unlike the FO pathway's PDF fonts)
			if (!conversionContext.isInComplexFieldDefinition()) {
				getCurrentParent().appendChild(document.createTextNode("\u2011"));
			}
			return null;

		} else if (o instanceof R.Cr) {

			if (!conversionContext.isInComplexFieldDefinition()) {
				Element br = document.createElement("br");
				br.setAttribute("clear", "all");
				getCurrentParent().appendChild(br);
			}
			return null;

		} else if (o instanceof CTFtnEdnRef) {

			// w:footnoteReference and w:endnoteReference share this class; the
			// JAXBElement wrapper in the containing run tells them apart
			if (!conversionContext.isInComplexFieldDefinition()) {
				if ("endnoteReference".equals(jaxbElementName((CTFtnEdnRef)o))) {
					appendNoteReference("es", "en", conversionContext.getNextEndnoteNumber());
				} else {
					appendNoteReference("fs", "fn", conversionContext.getNextFootnoteNumber());
				}
			}
			return null;

		} else if (o instanceof R.FootnoteRef) {

			// the number in the footnote itself, linked back to the reference;
			// noteNumber is set by HTMLExporterVisitorDelegate when rendering notes
			if (noteNumber>=0 && !conversionContext.isInComplexFieldDefinition()) {
				appendNoteReference("fn", "fs", noteNumber);
			}
			return null;

		} else if (o instanceof R.EndnoteRef) {

			if (noteNumber>=0 && !conversionContext.isInComplexFieldDefinition()) {
				appendNoteReference("en", "es", noteNumber);
			}
			return null;

		} else if (o instanceof R.Separator
				|| o instanceof R.ContinuationSeparator) {

			// nothing is output for these in the XSLT pathway either
			return null;

		} else if (o instanceof SdtElement) {

			// dispatch through SdtWriter, so registered SdtTagHandlers (borders/
			// shading TagSingleBox, list SdtToListSdtTagHandler, user handlers)
			// apply in this pathway too, as they do via the w:sdt template
			handleSdt((SdtElement)o);
			return null;

		} else if (o instanceof org.docx4j.wml.Pict
				|| o instanceof org.docx4j.wml.CTObject) {

			// VML: a group, a text box, a rule or a shape drawn, a text box's text over its
			// drawing (17.3.7, CR-086 phase 5); else WordArt or a picture. Until 17.3.7 a
			// w:pict was a picture or nothing ("VML textboxes are not supported in HTML
			// output"), and the base class's w:object route the same
			handleVml((org.docx4j.wml.CTPictureBase)o);
			return null;

		} else if (o instanceof CTMoveBookmark
				|| o instanceof CTMoveFromRangeEnd
				|| o instanceof CTMoveToRangeEnd) {

			// move range markers are skipped, as in the XSLT (NB CTMoveBookmark
			// extends CTBookmark, so without this it would reach the bookmark
			// writer and emit an anchor)
			return null;

		} else if (o instanceof org.docx4j.math.CTOMathPara) {

			// display equation (m:oMathPara) -> native MathML, no XSLT needed
			appendMathML(convertMath((org.docx4j.math.CTOMathPara)o), o);
			return null;

		} else if (o instanceof org.docx4j.math.CTOMath) {

			// inline equation (m:oMath) -> native MathML
			appendMathML(convertMath((org.docx4j.math.CTOMath)o), o);
			return null;

		}

		return super.apply(o);
	}

	@Override
	public boolean shouldTraverse(Object o) {

		if (o instanceof P || o instanceof SdtElement) {
			// its contents were already converted in apply (handleP / handleSdt)
			return false;
		}
		if ((o instanceof org.docx4j.dml.wordprocessingDrawing.Anchor
				|| o instanceof org.docx4j.dml.wordprocessingDrawing.Inline)
				&& HtmlShapes.graphic(o)!=null) {
			// its text was already converted in apply (handleShape)
			return false;
		}
		if (o instanceof org.docx4j.wml.CTPictureBase) {
			// a w:pict or w:object: converted whole in apply (handleVml), its text boxes'
			// text included; its VML elements have nothing more to emit (17.3.7, CR-086 phase 5)
			return false;
		}
		if (o instanceof org.docx4j.math.CTOMath
				|| o instanceof org.docx4j.math.CTOMathPara) {
			// converted whole in apply(); don't descend into the OMML children
			// (the base class would warn on each unhandled m:* element)
			return false;
		}
		return super.shouldTraverse(o);
	}

	/** A shape, group or canvas: its box, and each shape's text walked into its container.  @since 17.3.7 */
	private void handleShape(Object anchorOrInline) {
		HtmlShapes.Box box = HtmlShapes.create(conversionContext, anchorOrInline, document);
		if (box==null) return;
		getCurrentParent().appendChild(box.element);
		for (int i = 0; i < box.shapes.size(); i++) {
			Element container = box.texts.get(i);
			if (container==null) continue;
			AbstractVisitorExporterGenerator<HTMLConversionContext> generator = childGenerator(container);
			new TraversalUtil(box.shapes.get(i).getTxbx().getTxbxContent().getContent(), generator);
			HtmlShapes.phrasing(container);
		}
	}

	/**
	 * A w:pict or w:object: its VML drawn, and each text box's text walked into its container ({@link HtmlShapes#vml});
	 * else WordArt or a picture ({@link #createImage}).  @since 17.3.7 (CR-086 phase 5)
	 */
	private void handleVml(org.docx4j.wml.CTPictureBase pict) {
		if (HtmlShapes.vmlElement(pict)==null) {
			// no shape: a w:pict holding only a v:shapetype (for a w:object after it, say), which
			// Word draws nothing of; the picture route would write its "[null img]" (the XSLT
			// writes nothing)
			getLog().debug("w:pict or w:object with no VML shape: nothing to render");
			return;
		}
		HtmlShapes.VmlBox box = HtmlShapes.vml(conversionContext, pict, document);
		if (box!=null) {
			for (int i = 0; i < box.boxes.size(); i++) {
				Element container = box.texts.get(i);
				if (container==null) continue;
				AbstractVisitorExporterGenerator<HTMLConversionContext> generator = childGenerator(container);
				new TraversalUtil(box.boxes.get(i).getTxbxContent().getContent(), generator);
				HtmlShapes.phrasing(container);
			}
			if (box.fragment.hasChildNodes()) getCurrentParent().appendChild(box.fragment);
			return;
		}
		DocumentFragment foreignFragment = createImage(IMAGE_E10, conversionContext, pict);
		if (foreignFragment==null) {
			getLog().warn("Couldn't render w:pict content (VML neither drawn nor a picture)");
		} else {
			getCurrentParent().appendChild(document.importNode(foreignFragment, true));
		}
	}

	// ---------------------------------------------------------------- MathML

	private org.w3c.dom.Document convertMath(org.docx4j.math.CTOMath oMath) {
		try {
			return mathConverter().toMathMLDocument(oMath);
		} catch (org.docx4j.convert.out.mathml.MathConversionException e) {
			getLog().warn("OMML->MathML failed; emitting equation text instead: " + e.getMessage());
			return null;
		}
	}

	private org.w3c.dom.Document convertMath(org.docx4j.math.CTOMathPara oMathPara) {
		try {
			return mathConverter().toMathMLDocument(oMathPara);
		} catch (org.docx4j.convert.out.mathml.MathConversionException e) {
			getLog().warn("OMML->MathML failed; emitting equation text instead: " + e.getMessage());
			return null;
		}
	}

	/** The OMML converter set to this conversion's revision view, marking revisions with CSS classes. */
	private org.docx4j.convert.out.mathml.OmmlToMathML mathConverter() {
		org.docx4j.convert.out.mathml.OmmlToMathML converter =
				new org.docx4j.convert.out.mathml.OmmlToMathML().setHtml(true);
		org.docx4j.convert.out.AbstractConversionSettings settings = conversionContext.getConversionSettings();
		org.docx4j.openpackaging.packages.WordprocessingMLPackage pkg = conversionContext.getWmlPackage();
		if (settings != null && settings.getOpcPackage() instanceof org.docx4j.openpackaging.packages.WordprocessingMLPackage) {
			pkg = (org.docx4j.openpackaging.packages.WordprocessingMLPackage) settings.getOpcPackage();
		}
		converter.configure(settings, pkg);
		if (enclosingTrackChange != null) {
			converter.setEnclosingRevision("del".equals(enclosingTrackChange), enclosingTrackAuthor);
		}
		return converter;
	}

	/** The enclosing w:ins/w:del/w:moveTo/w:moveFrom while walking, {@code ins}/{@code del}, or null. */
	private String enclosingTrackChange;
	private String enclosingTrackAuthor;

	/** A generator for a nested fragment, carrying this walk's enclosing tracked change. */
	private AbstractVisitorExporterGenerator<HTMLConversionContext> childGenerator(Node parent) {
		HTMLExporterVisitorGenerator generator = (HTMLExporterVisitorGenerator)
				getFactory().createInstance(conversionContext, document, parent);
		generator.enclosingTrackChange = enclosingTrackChange;
		generator.enclosingTrackAuthor = enclosingTrackAuthor;
		return generator;
	}

	/**
	 * Append the converted MathML into the output, importing its {@code <math>}
	 * root into this document. On a conversion failure ({@code mathDoc == null})
	 * fall back to the equation's plain text, so one exotic equation never fails
	 * the whole document (see the CR's failure policy).
	 */
	private void appendMathML(org.w3c.dom.Document mathDoc, Object omml) {
		if (mathDoc != null && mathDoc.getDocumentElement() != null) {
			Node imported = document.importNode(mathDoc.getDocumentElement(), true);
			getCurrentParent().appendChild(imported);
		} else {
			String text = mathText(omml);
			if (!text.isEmpty()) {
				getCurrentParent().appendChild(document.createTextNode(text));
			}
		}
	}

	/** Concatenate the {@code m:t} text of an OMath/OMathPara, for the fallback. */
	private String mathText(Object omml) {
		try {
			org.docx4j.math.ObjectFactory of = new org.docx4j.math.ObjectFactory();
			Object toMarshal = (omml instanceof org.docx4j.math.CTOMathPara)
					? of.createOMathPara((org.docx4j.math.CTOMathPara) omml)
					: of.createOMath((org.docx4j.math.CTOMath) omml);
			org.w3c.dom.Document d = XmlUtils.marshaltoW3CDomDocument(toMarshal);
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
	 * Convert the sdt's contents into a fragment, then hand them to SdtWriter,
	 * whose registered tag handlers shape the output (identity by default).
	 *
	 * @since 17.0.4
	 */
	private void handleSdt(SdtElement sdt) {

		// an sdt around cells (w:tr/w:sdt/w:tc) is met in a row, between its cells: the
		// cells it holds belong in that row.  Until 17.3.1 they were walked with no row
		// to go in, and the export failed.
		Element row = (sdt instanceof org.docx4j.wml.CTSdtCell && tc.peek()==null) ? tr.peek() : null;

		DocumentFragment childResults = document.createDocumentFragment();
		if (sdt.getSdtContent()!=null) {
			HTMLExporterVisitorGenerator generator = (HTMLExporterVisitorGenerator) childGenerator(childResults);
			generator.pPr = pPr; // a run-level sdt keeps its paragraph context
			generator.noteNumber = noteNumber;
			if (row==null) {
				new TraversalUtil(sdt.getSdtContent().getContent(), generator);
			} else {
				// the cells are walked into a stand-in row, then handed to SdtWriter as
				// the sdt's content, as the XSLT's w:sdt template hands it the w:tc
				Element standIn = document.createElementNS(Namespaces.NS_WORD12, "tr");
				generator.tr.push(standIn);
				new TraversalUtil(sdt.getSdtContent().getContent(), generator);
				while (standIn.getFirstChild()!=null) {
					childResults.appendChild(standIn.getFirstChild());
				}
			}
		}

		try {
			Node result = SdtWriter.toNode(conversionContext, sdt.getSdtPr(), childResults);
			if (result!=null) {
				(tc.peek()!=null ? tc.peek() : (row!=null ? row : getCurrentParent()))
						.appendChild(document.importNode(result, true));
			}
		} catch (javax.xml.transform.TransformerException e) {
			getLog().error(e.getMessage(), e);
		}
	}

	/**
	 * Convert the paragraph's children into a fragment first (cf the XSLT's
	 * childResults), then wrap them in the paragraph's element via the shared
	 * XsltHTMLFunctions.createBlockForPPr — the same code the XSLT pathway uses,
	 * so the class attribute (incl. for default-styled paragraphs), numbering
	 * (incl. style-based) and its indentation, empty-paragraph nbsp, span merging
	 * and the bookmarkStart mapTo=id contract all behave identically.  A w:p
	 * inside an HTML_ELEMENT list sdt becomes an li, per the w:p template.
	 *
	 * @since 17.0.4
	 */
	private void handleP(P p) {

		DocumentFragment childResults = document.createDocumentFragment();

		PPr pPrDirect = p.getPPr();
		String pStyleVal = (pPrDirect!=null && pPrDirect.getPStyle()!=null
				? pPrDirect.getPStyle().getVal() : "");
		boolean htmlElement = isInHtmlElementSdt(p);

		// the number text comes first (cf the w:p template); not in the li case
		// (the li numbers itself), nor for a completely empty paragraph in a table
		// (see the template's comment about microscopic row heights)
		boolean emptyInTable = (tc.peek()!=null && pPrDirect==null && p.getContent().isEmpty());
		if (!htmlElement && !emptyInTable) {
			String numId = "";
			String levelId = "";
			if (pPrDirect!=null && pPrDirect.getNumPr()!=null) {
				if (pPrDirect.getNumPr().getNumId()!=null
						&& pPrDirect.getNumPr().getNumId().getVal()!=null) {
					numId = pPrDirect.getNumPr().getNumId().getVal().toString();
				}
				if (pPrDirect.getNumPr().getIlvl()!=null
						&& pPrDirect.getNumPr().getIlvl().getVal()!=null) {
					levelId = pPrDirect.getNumPr().getIlvl().getVal().toString();
				}
			}
			String numberText = XsltHTMLFunctions.getNumberXmlNode(
					conversionContext, null, pStyleVal, numId, levelId);
			if (numberText!=null) {
				childResults.appendChild(document.createTextNode(numberText));
			}
		}

		HTMLExporterVisitorGenerator generator = (HTMLExporterVisitorGenerator) childGenerator(childResults);
		generator.pPr = pPrDirect;
		generator.noteNumber = noteNumber; // in case we are inside a footnote/endnote
		new TraversalUtil(p.getContent(), generator);

		// createBlock merges the numbering indentation into the pPr's ind, so give
		// it a copy (the XSLT pathway works on a freshly unmarshalled copy anyway)
		PPr pPrCopy = (pPrDirect==null ? null : XmlUtils.deepCopy(pPrDirect));
		DocumentFragment block = (htmlElement
				? XsltHTMLFunctions.createListItemBlockForPPr(conversionContext, pPrCopy, pStyleVal, childResults)
				: XsltHTMLFunctions.createBlockForPPr(conversionContext, pPrCopy, pStyleVal, childResults,
						org.docx4j.convert.out.common.HiddenText.endsCell(p)));
		if (block!=null) {
			(tc.peek()!=null ? tc.peek() : parentNode)
					.appendChild(document.importNode(block, true));
		}
		currentP = null;
		currentSpan = null;
	}

	/** is this paragraph directly inside an sdt whose tag contains HTML_ELEMENT
	 *  (the ListsToContentControls markup)?  cf the w:p template's
	 *  contains(../../w:sdtPr/w:tag/@w:val, 'HTML_ELEMENT') */
	private boolean isInHtmlElementSdt(P p) {

		Object parent = p.getParent();
		if (!(parent instanceof org.jvnet.jaxb.lang.Child)) return false;
		Object grandparent = ((org.jvnet.jaxb.lang.Child)parent).getParent();
		if (!(grandparent instanceof SdtElement)) return false;
		SdtElement sdt = (SdtElement)grandparent;
		return sdt.getSdtPr()!=null
				&& sdt.getSdtPr().getTag()!=null
				&& sdt.getSdtPr().getTag().getVal()!=null
				&& sdt.getSdtPr().getTag().getVal().contains("HTML_ELEMENT");
	}

	/**
	 * The composition createBlockForRPr performs in the XSLT pathway, applied to
	 * the streamed run span after its children have been walked: no span at all
	 * for a run without rPr, otherwise class/style incl. merging with the w:t
	 * font-selection span.
	 */
	private void postProcessRunSpan(R r, Element span) {

		if (span==null || span.getParentNode()==null) return;

		if (r.getRPr()==null) {
			// the XSLT emits no span for a run without rPr; unwrap
			Node parent = span.getParentNode();
			while (span.getFirstChild()!=null) {
				parent.insertBefore(span.getFirstChild(), span);
			}
			parent.removeChild(span);
		} else {
			// the paragraph's style, for the toggle properties its styles turn off (17.7.3)
			String pStyleVal = null;
			Object parent = r.getParent();
			if (parent instanceof org.docx4j.wml.P && ((org.docx4j.wml.P) parent).getPPr() != null
					&& ((org.docx4j.wml.P) parent).getPPr().getPStyle() != null) {
				pStyleVal = ((org.docx4j.wml.P) parent).getPPr().getPStyle().getVal();
			}
			XsltHTMLFunctions.composeRunSpan(conversionContext, pStyleVal, r.getRPr(), span, holdsNoteReference(r));
		}
		currentSpan = null;
	}

	/** Whether a run holds a note's reference or its mark, which stays a span whatever raises it (WD REQ-710). */
	private static boolean holdsNoteReference(R r) {
		for (Object o : r.getContent()) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof org.docx4j.wml.CTFtnEdnRef || u instanceof R.FootnoteRef || u instanceof R.EndnoteRef) return true;
		}
		return false;
	}

	/** the number of the note whose content is being rendered (for w:footnoteRef /
	 *  w:endnoteRef); set by HTMLExporterVisitorDelegate when appending the notes */
	protected int noteNumber = -1;

	/**
	 * A note number as the XSLT emits it: a small superscript-ish span holding
	 * bidirectional anchors, eg for a footnote reference
	 * &lt;a name="fs1"&gt;&lt;a href="#fn1"&gt; around the styled number.
	 */
	private void appendNoteReference(String herePrefix, String therePrefix, int number) {

		Element span = createNode(document, NODE_INLINE);
		span.setAttribute("style", "vertical-align: top; font-size: xx-small");
		Element aName = document.createElement("a");
		aName.setAttribute("name", herePrefix + number);
		Element aHref = document.createElement("a");
		aHref.setAttribute("href", "#" + therePrefix + number);
		aName.appendChild(aHref);
		span.appendChild(aName);

		// the number is generated, so it has no w:t to hang a font off; resolve it
		// from the run this reference belongs to (17.0.3 behavior)
		DocumentFragment styled = XsltCommonFunctions.fontSelectorForGeneratedText(
				conversionContext, pPr, rPr, Integer.toString(number));
		if (styled!=null) {
			XmlUtils.treeCopy(styled, aHref);
		}

		getCurrentParent().appendChild(span);
	}

	/** inside a {@code <del>}: a w:delText there is its text, not a span of its own */
	private int deletionDepth;

	/**
	 * The element for a tracked-changes wrapper element, {@code ins} (w:ins, w:moveTo) or
	 * {@code del} (w:del, w:moveFrom), or null if o isn't one.  Before 17.3.4 a span, of the
	 * class this names; the class is kept for the stylesheet.
	 */
	private String trackChangeElement(Object o) {

		if (o instanceof RunIns) return "ins";
		if (o instanceof RunDel) return "del";
		if (o instanceof RunTrackChange) {
			// w:moveTo and w:moveFrom share this class; the JAXBElement wrapper
			// in the parent's content list distinguishes them
			String name = jaxbElementName((RunTrackChange)o);
			if ("moveTo".equals(name)) return "ins";
			if ("moveFrom".equals(name)) return "del";
		}
		return null;
	}

	@Override
	public void walkJAXBElements(Object o) {

		String trackElement = trackChangeElement(o);
		if (trackElement!=null
				&& !conversionContext.isInComplexFieldDefinition()) {

			// <ins>/<del> with the change's author and date (CR-046 phase 3, WD REQ-705)
			Element wrapper = document.createElement(trackElement);
			wrapper.setAttribute("class", trackElement);
			org.docx4j.wml.CTTrackChange change = (org.docx4j.wml.CTTrackChange)o;
			if (change.getAuthor() != null) wrapper.setAttribute("data-author", change.getAuthor());
			// the date in the text model's form (WD 0.57 REQ-705, REQ-702): never the Z Word writes on w:date
			String datetime = org.docx4j.model.revisions.RevisionDates.text(change.getDate(), change.getDateUtc());
			if (datetime != null) wrapper.setAttribute("datetime", datetime);
			(currentP != null ? currentP : parentNode).appendChild(wrapper);

			// the w:ins/w:del/w:moveTo/w:moveFrom contains runs; have them append their
			// spans to the wrapper
			Element savedP = currentP;
			Element savedSpan = currentSpan;
			String savedTrack = enclosingTrackChange;
			String savedAuthor = enclosingTrackAuthor;
			currentP = wrapper;
			boolean deletion = "del".equals(trackElement);
			if (deletion) deletionDepth++;
			if (!"del".equals(enclosingTrackChange)) {
				enclosingTrackChange = trackElement;
				enclosingTrackAuthor = change.getAuthor();
			}
			try {
				super.walkJAXBElements(o);
			} finally {
				if (deletion) deletionDepth--;
				currentP = savedP;
				currentSpan = savedSpan;
				enclosingTrackChange = savedTrack;
				enclosingTrackAuthor = savedAuthor;
			}
			return;
		}

		if (o instanceof R
				&& !conversionContext.isInComplexFieldDefinition()) {

			Element runSpan = currentSpan; // just created by apply(R)
			super.walkJAXBElements(o);
			postProcessRunSpan((R)o, runSpan);
			return;
		}

		super.walkJAXBElements(o);
	}

	@Override
	protected Element createNode(Document doc, int nodeType) {
		switch (nodeType) {
			case NODE_BLOCK:
				return document.createElement("p");
			case NODE_INLINE:
				return document.createElement("span");
		}
		return null;
	}
	
	@Override
	protected DocumentFragment createImage(int imgType, HTMLConversionContext conversionContext, Object anchorOrInline) {
			switch (imgType) {
			case IMAGE_E10:
				if (anchorOrInline instanceof org.docx4j.wml.CTPictureBase) {
					// VML WordArt: drawn, not taken for a picture (CR-083 phase 4)
					DocumentFragment art = HtmlShapes.vmlWordArt(conversionContext, anchorOrInline);
					if (art != null) return art;
					// a picture, its frame drawn over it where its shape is stroked (CR-086 phase 5)
					return HtmlShapes.vmlPicture(conversionContext, anchorOrInline);
				}
				return WordXmlPictureE10.createHtmlImgE10(conversionContext, anchorOrInline);
			case IMAGE_E20:
				return WordXmlPictureE20.createHtmlImgE20(conversionContext, anchorOrInline);
			}
		return null;
	}

	/** A chart's box: an empty inline svg of its extent (CR-035).  @since 17.3.3 */
	@Override
	protected DocumentFragment createChartBox(HTMLConversionContext conversionContext, Object anchorOrInline) {
		return org.docx4j.model.chart.ChartBox.createHtml(conversionContext, anchorOrInline);
	}

	/** A SmartArt diagram: its box, the diagram drawn in it ({@link HtmlShapes#diagram}).  @since 17.3.7 (CR-082 phase 3) */
	@Override
	protected DocumentFragment createDiagramBox(HTMLConversionContext conversionContext, Object anchorOrInline) {
		Element box = HtmlShapes.diagram(conversionContext, anchorOrInline, document);
		if (box==null) return null;
		DocumentFragment f = document.createDocumentFragment();
		f.appendChild(box);
		return f;
	}
	
	/**
	 * Not used by this generator since 17.0.4: the paragraph element is built via
	 * XsltHTMLFunctions.createBlockForPPr (see handleP), the same code as the XSLT
	 * pathway.
	 */
	@Override
	protected Element handlePPr(HTMLConversionContext conversionContext, PPr pPrDirect, boolean sdt, Element currentParent) {

		return currentParent;
	}

	/**
	 * Not used by this generator since 17.0.4: the run span's attributes are
	 * applied after its children are walked, via XsltHTMLFunctions.composeRunSpan
	 * (see postProcessRunSpan), the same composition as the XSLT pathway.
	 */
    @Override
	protected void handleRPr(
    		HTMLConversionContext conversionContext,
    		PPr pPrDirect,
    		RPr rPrDirect, Element currentParent ) {
	}

	@Override
	protected void handleBr(Br o) {

		// Just the usual case (unlike XSL FO, no attempt is made here to manage vertical space)
		//
		// getCurrentParent, so the br goes INSIDE the run's span, as it does in the
		// XSLT pathway (where w:br is just another child of w:r, so it lands inside
		// whatever createBlockForRPr wraps the run's children in).  Before 17.1.0
		// this appended to currentP and then set currentSpan=null, which closed the
		// run early: any w:t after the break in the same run - the shape Word writes
		// for a soft return mid-run - got a bare span with none of the run's
		// formatting (and logged "null currentSpan!").
		convertToNode(conversionContext,
				  o, AbstractBrWriter.WRITER_ID,
				  document, getCurrentParent());

	}
}
