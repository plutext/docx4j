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

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.common.writer.AbstractBookmarkStartWriter;
import org.docx4j.convert.out.common.writer.AbstractFldSimpleWriter;
import org.docx4j.convert.out.common.writer.AbstractHyperlinkWriter;
import org.docx4j.convert.out.common.writer.AbstractPictWriter;
import org.docx4j.convert.out.common.writer.AbstractSymbolWriter;
import org.docx4j.convert.out.common.writer.AbstractTableWriter;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.Br;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.P;
import org.docx4j.wml.PPr;
import org.docx4j.wml.R;
import org.docx4j.wml.RPr;
import org.docx4j.wml.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.util.LinkedList;
import java.util.List;

/**
 * The …ExporterGenerator is the visitor, that gets used in those cases where a document is done 
 * as a NonXSLT.  (docx4j supports convert.out via both xslt and non-xslt based approaches)
 * 
 * @since 3.0
 */
public abstract class AbstractVisitorExporterGenerator<CC extends AbstractWmlConversionContext> extends TraversalUtil.CallbackImpl {
	
	private static Logger log = LoggerFactory.getLogger(AbstractVisitorExporterGenerator.class);
	
	protected static final String TAB_DUMMY = "\u00A0\u00A0\u00A0";
	protected static final int NODE_BLOCK = 1;
	protected static final int NODE_INLINE = 2;
	
	protected static final int IMAGE_E10 = 1;
	protected static final int IMAGE_E20 = 2;
	
	
	protected CC conversionContext = null;
	
	protected Document document = null;
	
	protected Node parentNode = null;
	
	protected Element currentP = null; 
	protected Element currentSpan = null;

	/** Whether this generator's content is block-level although its parentNode is a DocumentFragment: a VML text box's
	 *  content, which its writer places in the box's container afterwards.  An output whose block-level containers
	 *  take no inline content (XSL-FO) reads it.  @since 17.3.7 (CR-089) */
	protected boolean blockLevelContent = false;
	
	protected LinkedList<Element> tr = new LinkedList<Element>();
	protected LinkedList<Element> tc = new LinkedList<Element>();

	//current paragraph style to inherit styles in rPr
	protected PPr pPr = null;
	protected RPr rPr = null;
	/** The current run's effective properties, where the format's handleRPr resolved them
	 *  (the FO one does); null otherwise.  Handed to RunFontSelector so that a run is
	 *  resolved once (CR-016 phase 1).  @since 17.2.0 */
	protected RPr effectiveRPr = null;
	
	// E20 image
	protected Object anchorOrInline;

	
	protected AbstractVisitorExporterGenerator(CC conversionContext, Document document, Node parentNode) {
		this.conversionContext = conversionContext;
		this.document = document;
		this.parentNode = parentNode;
		// the branch drawn, wherever the walk asks for children (walkJAXBElements selects it too)
		setMcMode(org.docx4j.jaxb.McMode.DRAW);
	}

	/** set by apply for a run which is hidden text ({@link HiddenText}), so that its
	 *  content is not walked either.  @since 17.0.5 */
	private boolean skipHiddenRun = false;

	@Override
	public boolean shouldTraverse(Object o) {
		if (skipHiddenRun) {
			skipHiddenRun = false;
			return false;
		}
		if ((o instanceof org.docx4j.wml.Tbl) ||
			(o instanceof org.docx4j.wml.P.Hyperlink) ||
			(o instanceof org.docx4j.wml.CTSimpleField) ||
			(o instanceof org.docx4j.vml.CTTextbox) ||
			// w:object: apply() renders its preview picture whole, as the XSLT's
			// w:object template does; descending would only reach the v:shape and
			// its o:OLEObject, for which there is nothing to emit.  @since 17.1.0
			(o instanceof org.docx4j.wml.CTObject) ||
			// VML WordArt: apply() drew it whole; its v:shapetype, v:path and v:textpath have nothing to emit
			// (17.3.7, CR-083 phase 4)
			(o instanceof org.docx4j.wml.Pict && isVmlWordArt((org.docx4j.wml.Pict) o)) ||
			(o instanceof org.docx4j.wml.FldChar)) {
			return false;
		} else {
			return true;
		}
	}
	
	/** Whether a VML group holds a shape with a text path, in it or a group in it */
	private static boolean holdsWordArt(org.docx4j.vml.CTGroup g, int depth) {
		if (depth > 16) return false;
		for (jakarta.xml.bind.JAXBElement<?> j : g.getPathOrFormulasOrHandles()) {
			Object u = j.getValue();
			if (u instanceof org.docx4j.vml.CTGroup && holdsWordArt((org.docx4j.vml.CTGroup) u, depth + 1)) return true;
			if (u instanceof org.docx4j.vml.CTShape) {
				for (jakarta.xml.bind.JAXBElement<?> k : ((org.docx4j.vml.CTShape) u).getPathOrFormulasOrHandles()) {
					if (k.getValue() instanceof org.docx4j.vml.CTTextPath) return true;
				}
			}
		}
		return false;
	}

	/** Whether this w:pict's shape has a text path: VML WordArt, which apply() draws whole (CR-083 phase 4) */
	private static boolean isVmlWordArt(org.docx4j.wml.Pict pict) {
		for (Object o : pict.getAnyAndAny()) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof org.docx4j.vml.CTShape) {
				for (jakarta.xml.bind.JAXBElement<?> j : ((org.docx4j.vml.CTShape) u).getPathOrFormulasOrHandles()) {
					if (j.getValue() instanceof org.docx4j.vml.CTTextPath) return true;
				}
				return false;
			}
		}
		return false;
	}

	protected Node getCurrentParent() {
		//this might be executed within a new level of traversal util
		//currentSpan or currentP might be null
		return (currentSpan != null ? 
				   currentSpan :
				   (currentP != null ? currentP : parentNode)
			   );
	}

	// ------------------------------------------------ the guard (CR-089 D1)

	/**
	 * The kind of element the guard converts whole or not at all, named as its report names it; null for any other
	 * (a run, a field, a row: a failure in one is its paragraph's or table's).  @since 17.3.8
	 */
	protected String guardedKind(Object o) {
		if (o instanceof P) return "a paragraph (w:p)";
		if (o instanceof org.docx4j.wml.Tbl) return "a table (w:tbl)";
		if (o instanceof org.docx4j.wml.SdtBlock) return "a content control (w:sdt)";
		if (o instanceof org.docx4j.wml.Drawing) return "a drawing (w:drawing)";
		if (o instanceof org.docx4j.wml.Pict) return "a drawing (w:pict)";
		if (o instanceof org.docx4j.wml.CTObject) return "an embedded object (w:object)";
		return null;
	}

	/** Where this generator was before an element, for {@link #step}: its own state, the context's, and the last
	 *  child of each node the element's output can go in, after which what it wrote is taken out. */
	private final class Guard {
		final AbstractWmlConversionContext.Mark context = conversionContext.mark();
		final Element p = currentP;
		final Element span = currentSpan;
		final PPr pPr0 = pPr;
		final RPr rPr0 = rPr;
		final RPr effectiveRPr0 = effectiveRPr;
		final Object anchorOrInline0 = anchorOrInline;
		final int trs = tr.size();
		final int tcs = tc.size();
		final Node[] nodes = { parentNode, tc.peek(), currentP, currentSpan };
		final Node[] lastChildren = new Node[nodes.length];
		Guard() {
			for (int i = 0; i < nodes.length; i++) {
				if (nodes[i] != null) lastChildren[i] = nodes[i].getLastChild();
			}
		}
		void restore() {
			for (int i = 0; i < nodes.length; i++) {
				Node n = nodes[i];
				if (n == null) continue;
				Node last = lastChildren[i];
				if (last != null && last.getParentNode() != n) continue; // moved since: leave it
				for (Node c = last == null ? n.getFirstChild() : last.getNextSibling(); c != null;) {
					Node next = c.getNextSibling();
					n.removeChild(c);
					c = next;
				}
			}
			while (tr.size() > trs) tr.pop();
			while (tc.size() > tcs) tc.pop();
			currentP = p;
			currentSpan = span;
			pPr = pPr0;
			rPr = rPr0;
			effectiveRPr = effectiveRPr0;
			anchorOrInline = anchorOrInline0;
			skipHiddenRun = false;
			conversionContext.reset(context);
		}
	}

	/**
	 * One element of the walk, guarded (CR-089 D1): a paragraph, a table, a content control or a drawing whose
	 * conversion throws a {@code RuntimeException} is, under {@link org.docx4j.convert.out.ErrorHandling#BEST_EFFORT},
	 * written as nothing, what it had written taken out, and reported ({@code render.element.failed}, with its kind);
	 * the conversion goes on.  Under {@link org.docx4j.convert.out.ErrorHandling#STRICT} the conversion stops, as
	 * before 17.3.8, its exception naming the element.  The innermost such element is the one left out: a paragraph
	 * in a table's cell, not the table.
	 *
	 * @since 17.3.8
	 */
	@Override
	protected void step(Object o) {
		String kind = guardedKind(o);
		if (kind == null) {
			super.step(o);
			return;
		}
		Guard guard = new Guard();
		try {
			super.step(o);
		} catch (org.docx4j.convert.out.OutputIncompleteException e) {
			throw e; // an element inside this one, under strict
		} catch (RuntimeException e) {
			org.docx4j.convert.out.ConversionReport report = conversionContext.getConversionSettings() == null ? null
					: conversionContext.getConversionSettings().getReport();
			if (report == null) throw e; // not in an exporter's conversion: as before
			Part part = conversionContext.getCurrentPart();
			String detail = kind + (part == null || part.getPartName() == null ? "" : " in " + part.getPartName().getName())
					+ ": " + e;
			// a walk past its bound in the element has its own code (render.limit.exceeded)
			String code = org.docx4j.convert.out.ConversionReport.codeFor(e,
					org.docx4j.convert.out.ConversionReport.ELEMENT_FAILED);
			org.docx4j.convert.out.ConversionReport.Entry entry = report.add(code, detail, true, e);
			if (entry.isFatal()) throw new org.docx4j.convert.out.OutputIncompleteException(entry, e);
			getLog().warn(code + ": " + detail + "; left out", e);
			guard.restore();
		}
	}

	
	/**
	 * What a generator for nested content (a table's cells, a text box's paragraphs) takes from this one, which
	 * converts the element holding it: nothing here.  The FO generator's note numbers, so that a table in a footnote is
	 * converted as in a footnote (CR-089 round 3, class X).
	 * @since 17.3.8
	 */
	protected void inheritInto(AbstractVisitorExporterGenerator<CC> child) {
	}

	protected void convertToNode(CC conversionContext, 
							   Object unmarshalledNode, String modelId, 
							   Document document, Node parentNode) throws DOMException {

		// To use our existing model, first we need childResults.
		// We get these using a new Generator object.
		log.debug(modelId);
		
		DocumentFragment childResults = null;
		if (unmarshalledNode instanceof ContentAccessor) {
			childResults = document.createDocumentFragment();
			AbstractVisitorExporterGenerator<CC> generator = getFactory().createInstance(conversionContext, document, childResults);
			inheritInto(generator);
			// the content (a hyperlink's runs, say) is still in this paragraph: a w:tab
			// inside a TOC hyperlink needs the paragraph's tab stops for its dot leader
			generator.pPr = pPr;
			generator.rPr = rPr;
			// a table's rows are walked here: its context is the cells' (CR-030 phase 3)
			boolean table = unmarshalledNode instanceof org.docx4j.wml.Tbl;
			if (table) conversionContext.enterTable((org.docx4j.wml.Tbl)unmarshalledNode);
			try {
				new TraversalUtil(((ContentAccessor)unmarshalledNode).getContent(), generator);
			} finally {
				if (table) conversionContext.exitTable();
			}
			
		} else if (unmarshalledNode instanceof org.docx4j.wml.Pict) {
			// if it contains a textbox..
			
			// repeating this...
			org.docx4j.vml.CTTextbox textBox = getTextBox((org.docx4j.wml.Pict)unmarshalledNode);
			
			// a v:textbox with no w:txbxContent (Word writes one) has no text to convert: until 17.3.7 an NPE that
			// lost the whole document (CR-082 phase 6, five load-survey documents)
			if (textBox!=null && textBox.getTxbxContent()!=null) {
				
				childResults = document.createDocumentFragment();
				AbstractVisitorExporterGenerator<CC> generator = getFactory().createInstance(conversionContext, document, childResults);
				inheritInto(generator);
				generator.blockLevelContent = true;
				conversionContext.enterTextBox();
				try {
					new TraversalUtil(textBox.getTxbxContent().getContent(), generator);
				} finally {
					conversionContext.exitTextBox();
				}
			}
			
		}
		
		// The writer may need the pPr of the containing w:p, to resolve the font of
		// content it generates itself (a field).  NB childResults above are already
		// converted, so nothing else can be using this in the meantime.
		conversionContext.setCurrentPPr(pPr);
		Node resultNode = null;
		try {
			resultNode =
				 conversionContext.getWriterRegistry().toNode(
						 conversionContext,
						 unmarshalledNode,
						 modelId,
						 childResults,
						 document);
		} finally {
			conversionContext.setCurrentPPr(null);
		}
		

    	
 
		
		if (resultNode != null) {
			log.debug("Appending " + XmlUtils.w3CDomNodeToString(resultNode));
			if (resultNode.getOwnerDocument()!=document) {
				// eg the registry's no-writer fallback marshals into its own
				// document; appending that directly throws WRONG_DOCUMENT_ERR
				resultNode = document.importNode(resultNode, true);
			}
			parentNode.appendChild(resultNode);
		}
		
	}
	
	
	protected void rtlAwareAppendChildToCurrentP(Element child) {

		// currentP, as before this method was extracted (in the 17.0.1 bidi work,
		// whose base implementation appended to parentNode instead - so the HTML
		// visitor pathway put run spans NEXT TO the p element rather than inside it)
		currentP.appendChild(child);
	}

	/**
	 * The local name of the JAXBElement wrapping this object in its parent's
	 * content list.  Needed where several element names share one class, eg
	 * w:footnoteReference/w:endnoteReference (CTFtnEdnRef) and
	 * w:moveTo/w:moveFrom (RunTrackChange).
	 *
	 * @return the local name, or null if it can't be determined
	 * @since 17.0.4
	 */
	protected static String jaxbElementName(org.jvnet.jaxb.lang.Child value) {

		Object parent = value.getParent();
		if (parent instanceof ContentAccessor) {
			for (Object c : ((ContentAccessor)parent).getContent()) {
				if (c instanceof jakarta.xml.bind.JAXBElement
						&& ((jakarta.xml.bind.JAXBElement<?>)c).getValue()==value) {
					return ((jakarta.xml.bind.JAXBElement<?>)c).getName().getLocalPart();
				}
			}
		}
		return null;
	}
	
	
	@Override
	public void walkJAXBElements(Object o) {

		if (o instanceof org.docx4j.mce.AlternateContent) {
			// For export, process one branch only, as the XSLT pathway does: the branch
			// McSelection chooses (CR-021; the rule and its measurement are documented
			// there).  This walk is McMode.DRAW, so getChildren would give the same
			// branch; walking it here keeps the exporter explicit about it, and gives the
			// rule the current part, which a chartex chart's Choice needs (CR-039).
			Object branch = org.docx4j.jaxb.McSelection.selectedBranch((org.docx4j.mce.AlternateContent)o,
					conversionContext.getCurrentPart());
			if (branch != null) {
				super.walkJAXBElements(branch);
			}
			return;
		}

		Node existingParentNode = parentNode;

		if (o instanceof org.docx4j.wml.Tr) {
			
			conversionContext.enterRow((org.docx4j.wml.Tr)o);
			tr.push(document.createElementNS(Namespaces.NS_WORD12, "tr"));
			//parentNode is in this case the DocumentFragment, that get's passed 
			//to the TableModel/TableModelWriter
			parentNode.appendChild(tr.peek());
			
		} else if (o instanceof org.docx4j.wml.Tc) {
			
			conversionContext.enterCell((org.docx4j.wml.Tc)o);
			tc.push(document.createElementNS(Namespaces.NS_WORD12, "tc"));
			(tr.peek()).appendChild(tc.peek());
			// now the html p content will go temporarily go in w:tc,
			// which is what we need for our existing table model.
			
			parentNode = tc.peek();
			
		}		
		
		try {
			super.walkJAXBElements(o);
		} finally {
			// in a finally since 17.3.8: a cell whose paragraph failed (CR-089 D1) leaves the row and table as they were
			if (o instanceof org.docx4j.wml.Tr) {
				
				tr.pop();
				conversionContext.exitRow();
				
			} else if (o instanceof org.docx4j.wml.Tc) {
				
				tc.pop();
				conversionContext.exitCell();
				
				parentNode = existingParentNode; // restore
			}		
		}
		
		
	}
	
	
	@Override
	public List<Object> apply(Object o) {
		
		if (o instanceof P) {
			
			currentP = createNode(document, NODE_BLOCK);
			
			// "pre" is no good, since wrapping does not happen
			// (so paragraph continues right over edge of page)
			//currentP.setAttribute( "white-space", "pre");
			
			currentSpan = null;
			if (tc.peek()!=null) {
				tc.peek().appendChild( currentP  );
			} else {
				parentNode.appendChild( currentP  );					
			}
			
			pPr = ((P)o).getPPr();
			try {
				currentP = handlePPr(conversionContext, pPr, false, currentP);
			} catch (Docx4JException e) {
				log.error(e.getMessage(), e);
			}
			
		} else if (o instanceof org.docx4j.wml.R) {

			// every run counts off the paragraph's text, converted or not (CR-012)
			String runId = runFoId((R)o);

			if (isHiddenRun((R)o)) {
				// Word prints nothing for hidden text, and leaves no space for it
				skipHiddenRun = true;
				return null;
			}
			if (!conversionContext.isInComplexFieldDefinition()) {
				// Convert run to span
				Element spanEl = createNode(document, NODE_INLINE);
				if (runId!=null) spanEl.setAttribute("id", runId);
				currentSpan = spanEl;
				
				rPr = ((R)o).getRPr();
				effectiveRPr = null;
				// every run, w:rPr or not: a run with none still has effective properties (the
				// paragraph style's, the document defaults') and its inline carries them itself
				// rather than inheriting the block's (CR-015 phase 2; the FO block's size is later
				// replaced by the dominant run's, see XsltFOFunctions.applyBlockLineHeight)
				try {
					handleRPr(conversionContext, pPr, rPr, currentSpan);
				} catch (Docx4JException e) {
					log.error(e.getMessage(), e);
				}

				if (currentP==null) {
					// Hyperlink special case
					parentNode.appendChild(spanEl);
				} else {
					rtlAwareAppendChildToCurrentP(spanEl);
				}

				
				// To merge nested span (which we could do if there is a single child span),
				// TraversalUtil Callback would need an after walk children
			}
			
		} else if (o instanceof org.docx4j.wml.FldChar) {
			conversionContext.updateComplexFieldDefinition(((org.docx4j.wml.FldChar)o).getFldCharType());

		} else if (o instanceof org.docx4j.wml.Text) {
			
			if (!conversionContext.isInComplexFieldDefinition()) {
				
				if (currentSpan==null) {
					// Legitimate, not an error: a w:t need not be inside a run
					// whose span we are still filling.  The FO generator closes
					// the span at a page break (so the text after it starts a new
					// inline), and w:t is legal outside w:r at all (the XSLT has
					// its own w:t[not(parent::w:r)] template for that).  Either
					// way the text is kept: we just open an inline for it here.
					// (Until 17.1.0 the HTML generator also got here for a soft
					// return mid-run, which WAS a defect - see its handleBr.)
					log.debug("null currentSpan; opening one for: " + ((Text)o).getValue() );
					Element spanEl = createNode(document, NODE_INLINE);
					if (currentP==null) {
						// Hyperlink special case
						parentNode.appendChild(spanEl);
					} else {
						currentP.appendChild( spanEl  );
					}
					currentSpan = spanEl;
				}

				log.debug(((Text)o).getValue());
				
				DocumentFragment df = (DocumentFragment) (effectiveRPr!=null
						? conversionContext.getRunFontSelector().fontSelector(pPr, effectiveRPr, ((Text)o), true)
						: conversionContext.getRunFontSelector().fontSelector(pPr, rPr, ((Text)o)));
				XmlUtils.treeCopy(df, currentSpan);
				// TODO would be more efficient without the treeCopy
				// but fontSelector would need to be refactored a bit
				
			}

		} else if (o instanceof org.docx4j.wml.R.Tab) {
			convertTabToNode(conversionContext, document, (org.docx4j.wml.R.Tab) o);
			
		} else if (o instanceof org.docx4j.wml.CTSimpleField) {

			convertToNode(conversionContext, 
						  o, AbstractFldSimpleWriter.WRITER_ID,
						  document, getCurrentParent());
			
		} else if (o instanceof org.docx4j.wml.P.Hyperlink) {
			
			convertToNode(conversionContext, 
						  o, AbstractHyperlinkWriter.WRITER_ID,
						  document, getCurrentParent());
			
		} else if (o instanceof org.docx4j.wml.CTBookmark) {

			convertToNode(conversionContext, 
						  o, AbstractBookmarkStartWriter.WRITER_ID,
						  document, getCurrentParent());
			

		} else if (o instanceof org.docx4j.wml.Tbl) {

			convertToNode(conversionContext, 
						  o, AbstractTableWriter.WRITER_ID,
						  document, (currentP != null ? currentP : parentNode));
			
			currentP=null;
			currentSpan=null;
			
		} else if (o instanceof org.docx4j.wml.Tr) {
			
			// done in walkJAXBElements
			
//			tr = document.createElementNS(Namespaces.NS_WORD12, "tr");
//			//parentNode is in this case the DocumentFragment, that get's passed 
//			//to the TableModel/TableModelWriter
//			parentNode.appendChild(tr);
			
		} else if (o instanceof org.docx4j.wml.Tc) {
			
			// done in walkJAXBElements

//			tc = document.createElementNS(Namespaces.NS_WORD12, "tc");
//			tr.appendChild(tc);
//			// now the html p content will go temporarily go in w:tc,
//			// which is what we need for our existing table model.
			
//			System.out.println("#wrapped in w:tc OK");
			
		} else if (o instanceof org.docx4j.wml.Drawing) {

			// The w:drawing wrapper needs no handling of its own: we descend into
			// it (shouldTraverse returns true) and its wp:inline/wp:anchor and
			// a:blip are handled below.  Match it here so it doesn't fall to the
			// notImplemented catch-all (which warns, and in debug injects a
			// spurious NOT IMPLEMENTED node), as Tr/Tc are matched above.

		} else if (o instanceof org.docx4j.dml.wordprocessingDrawing.Inline
				|| o instanceof org.docx4j.dml.wordprocessingDrawing.Anchor) {

			anchorOrInline = o;  // keep this until we handle CTBlip
			
		} else if (o instanceof org.docx4j.dml.CTBlip) {
            /*<w:drawing>
                <wp:inline distT="0" distB="0" distL="0" distR="0">
                  <a:graphic xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                    <a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
                      <pic:pic xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
                        <pic:blipFill>
                          <a:blip r:embed="rId10" cstate="print"/> */
			
			DocumentFragment foreignFragment = createImage(IMAGE_E20, conversionContext, anchorOrInline);
			anchorOrInline = null;

			// getCurrentParent, not currentP: inside content converted by a
			// sub-generator (a hyperlink's, or since 17.0.4 a paragraph's), currentP
			// is null; and the XSLT puts the image in the run's inline anyway
			if (foreignFragment==null) {
				log.warn("createImage returned null for a:blip");
			} else {
				getCurrentParent().appendChild( document.importNode(foreignFragment, true) );
			}
			
		} else if (o instanceof org.docx4j.wml.Pict) {
	      /*<w:pict>
	          <v:shape id="_x0000_i1025" type="#_x0000_t75" style="width:428.25pt;height:321pt">
	            <v:imagedata r:id="rId4" o:title=""/>
	          </v:shape> */
			
			org.docx4j.vml.CTTextbox textBox = getTextBox((org.docx4j.wml.Pict)o);
			
			if (textBox==null) {
				// Assume it contains an image!
				DocumentFragment foreignFragment = createImage(IMAGE_E10, conversionContext, o);
				if (foreignFragment==null) {
					// eg a v:rect horizontal rule (o:hr), or other VML with neither
					// textbox nor imagedata
					log.warn("Couldn't render w:pict content (no textbox, no image)");
				} else {
					getCurrentParent().appendChild( document.importNode(foreignFragment, true) );
				}
				
			} else {

				convertToNode(conversionContext,
				  o, AbstractPictWriter.WRITER_ID,
				  document, getCurrentParent());

			}


		} else if (o instanceof org.docx4j.wml.CTObject) {
		  /*<w:object w:dxaOrig="1520" w:dyaOrig="680">
		      <v:shape id="_x0000_i1025" type="#_x0000_t75" style="width:76pt;height:34pt" o:ole="">
		        <v:imagedata r:id="rId5" o:title=""/>
		      </v:shape>
		      <o:OLEObject Type="Embed" ProgID="Equation.3" ShapeID="_x0000_i1025" .../>
		    </w:object>

		    Word draws an embedded object as the preview picture v:imagedata points
		    at - an Equation Editor or MathType picture (usually WMF/EMF), the
		    thumbnail of an embedded workbook or Visio drawing, or an OLE icon.  So
		    it goes through the same VML picture path as w:pict.  Until 17.1.0
		    neither FO exporter matched w:object at all (CR-011).  Where there is no
		    v:imagedata (an inline control, say) nothing is emitted, as in the XSLT. */

			org.docx4j.vml.VmlShapeElements shape = vmlShape((org.docx4j.wml.CTPictureBase)o);
			if (shape instanceof org.docx4j.vml.CTGroup && holdsWordArt((org.docx4j.vml.CTGroup) shape, 0)) {
				// a VML group holding WordArt: drawn (CR-083 phase 4, D18); any other, nothing, as before
				DocumentFragment foreignFragment = createImage(IMAGE_E10, conversionContext, o);
				if (foreignFragment != null && foreignFragment.hasChildNodes()) {
					getCurrentParent().appendChild( document.importNode(foreignFragment, true) );
				}
			} else if (hasImageData(shape)) {
				DocumentFragment foreignFragment = createImage(IMAGE_E10, conversionContext, o);
				if (foreignFragment==null) {
					log.warn("createImage returned null for w:object");
				} else {
					getCurrentParent().appendChild( document.importNode(foreignFragment, true) );
				}
			} else {
				// a VML shape (CR-086 phase 2), where this output draws one
				DocumentFragment drawn = createVmlShape(conversionContext, o);
				if (drawn != null && drawn.hasChildNodes()) {
					getCurrentParent().appendChild( document.importNode(drawn, true) );
				} else {
					log.debug("w:object without v:imagedata: nothing to render");
				}
			}


		} else if (o instanceof Br) {
			
			handleBr((Br)o);
			
		} else if (o instanceof org.docx4j.wml.R.Sym) {

			convertToNode(conversionContext, 
						  o, AbstractSymbolWriter.WRITER_ID,
						  document, getCurrentParent());
			
		} else if (o instanceof org.docx4j.mce.AlternateContent) {

			// walkJAXBElements walks the one branch McSelection chose (CR-021)
			log.debug("mc:AlternateContent: walking the branch McSelection chose");

		} else if (org.docx4j.model.chart.ChartBox.isChartReference(o)) {
			/* A chart (c:chart; or cx:chart, where a user prefers chartex's mc:Choice): its
			 * box, a space of the drawing's extent, holding the chart drawn where
			 * docx4j-chart-render draws it (CR-037 phase 3).  Until 17.3.3 it fell to the
			 * catch-all below, which wrote nothing, so the text after a chart moved up into
			 * its place.  @since 17.3.3 (CR-035 phase 0) */
			DocumentFragment box = createChartBox(conversionContext, anchorOrInline);
			anchorOrInline = null;
			if (box != null) {
				getCurrentParent().appendChild(document.importNode(box, true));
			}

		} else if (XmlUtils.unwrap(o) instanceof org.docx4j.dml.diagram.CTRelIds) {
			/* A SmartArt diagram (dgm:relIds): in PDF, its shapes drawn from its drawing cache as a
			 * picture of its extent (CR-082 phase 1).  Until 17.3.7 it fell to the catch-all below.
			 * @since 17.3.7 */
			DocumentFragment box = createDiagramBox(conversionContext, anchorOrInline);
			anchorOrInline = null;
			if (box != null) {
				getCurrentParent().appendChild(document.importNode(box, true));
			}

		} else if ((o instanceof org.docx4j.wml.ProofErr) ||
				   (o instanceof org.docx4j.wml.R.LastRenderedPageBreak) ||
				   (o instanceof org.docx4j.wml.CTMarkupRange)) {
		//Ignore theese types, they don't need to be outputed/handled
		//CTMarkupRange is the w:bookmarkEnd

		} else {
			log.warn("Need to handle " + o.getClass().getName() );
            if(log.isDebugEnabled()) {
                try {
                    log.debug(XmlUtils.marshaltoString(o));
                } catch (RuntimeException e) {
                    // a type with no root element of its own (a v:shapetype)
                    log.debug("(can't be marshalled alone: " + e.getMessage() + ")");
                }
            }
			// as the XSLT's no-match template (notImplemented): in debug mode, make
			// the gap visible in the output itself (message returns null otherwise)
			DocumentFragment msg = conversionContext.getMessageWriter().message(
					conversionContext, "NOT IMPLEMENTED: support for " + o.getClass().getName());
			if (msg!=null) {
				getCurrentParent().appendChild(document.importNode(msg, true));
			}
		}
		
		return null;
	}
	
	/**
	 * An id for this run's inline, or null for none.  Called for every run the
	 * generator meets in a paragraph, in order, whether or not it is converted; the FO
	 * generator counts the paragraph's text off with it, so that FOP's area tree can
	 * report where in the paragraph a page boundary fell (CR-012).
	 *
	 * @since 17.2.0
	 */
	protected String runFoId(R r) {
		return null;
	}

	/**
	 * Whether this run is hidden text (w:vanish), which Word does not print.  A run
	 * with no w:rPr of its own is tested too (since 17.3.7): its paragraph's style, or
	 * the document defaults, can hide it, and until then it was drawn, which kept its
	 * paragraph as well.  The XSLT pathways test it likewise
	 * ({@link XsltCommonFunctions#isHiddenRunWithoutRPr}), so the pathways agree.
	 *
	 * @since 17.0.5
	 */
	protected boolean isHiddenRun(R r) {
		try {
			return HiddenText.isHiddenRun(conversionContext.getPropertyResolver(), pPr, r.getRPr(),
					conversionContext.getCellContext());
		} catch (Exception e) {
			log.warn("Couldn't resolve effective rPr for w:vanish: " + e.getMessage());
			return false;
		}
	}

	abstract protected void handleBr(Br o);
	
	protected int getPos(List list, Object wanted) {
		
		int index = 0;
		for(Object o : list) {
			
			if (o==wanted) {
				return index;
			}
			index++;
		}
		return -1;
	}
	
	/** As {@link #convertTabToNode(AbstractWmlConversionContext, Document)}, with the tab
	 *  itself (its place in the paragraph decides how the FO exporter renders it).
	 *  @since 17.0.5 */
	protected void convertTabToNode(CC conversionContext, Document document, org.docx4j.wml.R.Tab tab) throws DOMException {
		convertTabToNode(conversionContext, document);
	}

	protected void convertTabToNode(CC conversionContext, Document document) throws DOMException {
		
		if (!conversionContext.isInComplexFieldDefinition()) {
			getCurrentParent().appendChild(document.createTextNode(TAB_DUMMY));
		}
	}
	
	
	/**
	 * The VML shape of this w:pict or w:object: v:shape, but also v:rect (as Word
	 * uses for certain textboxes and horizontal rules), v:oval etc, and never the
	 * v:shapetype.  Null where there is none.
	 *
	 * @since 17.1.0 (w:object as well as w:pict, and shared with the FO generator)
	 */
	protected static org.docx4j.vml.VmlShapeElements vmlShape(org.docx4j.wml.CTPictureBase pict) {

		for (Object o2 : pict.getAnyAndAny() ) {

			o2 = XmlUtils.unwrap(o2);
			if (o2 instanceof org.docx4j.vml.VmlShapeElements
					&& !(o2 instanceof org.docx4j.vml.CTShapetype)) {
				return (org.docx4j.vml.VmlShapeElements)o2;
			}
		}
		return null;
	}

	/** Whether this shape has a v:imagedata that names a picture, ie a picture to draw
	 *  (one naming none, an embosscolor alone, leaves it a shape: 17.3.7, CR-086 findings
	 *  14.3).  @since 17.1.0 */
	protected static boolean hasImageData(org.docx4j.vml.VmlShapeElements shape) {

		if (shape==null) return false;
		for (Object o2 : shape.getEGShapeElements() ) {
			Object u = XmlUtils.unwrap(o2);
			if (u instanceof org.docx4j.vml.CTImageData
					&& org.docx4j.model.shapes.VmlShapes.namesPicture((org.docx4j.vml.CTImageData) u)) return true;
		}
		return false;
	}

	/** The shape's w10:wrap type ("square", "topAndBottom", ...), or "" where it has
	 *  none.  @since 17.1.0 */
	protected static String vmlWrapType(org.docx4j.vml.VmlShapeElements shape) {

		if (shape==null) return "";
		for (Object o2 : shape.getEGShapeElements()) {
			o2 = XmlUtils.unwrap(o2);
			if (o2 instanceof org.docx4j.vml.wordprocessingDrawing.CTWrap) {
				org.docx4j.vml.wordprocessingDrawing.CTWrap w
						= (org.docx4j.vml.wordprocessingDrawing.CTWrap)o2;
				if (w.getType()!=null) return w.getType().value();
			}
		}
		return "";
	}

	private org.docx4j.vml.CTTextbox getTextBox(org.docx4j.wml.Pict pict) {

		org.docx4j.vml.VmlShapeElements shape = vmlShape(pict);
		if (shape==null) {
			log.warn("no shape in pict " );
			return null;
		} else {

			for (Object o2 : shape.getEGShapeElements() ) {

				o2 = XmlUtils.unwrap(o2);

				if (o2 instanceof org.docx4j.vml.CTTextbox) {
					return (org.docx4j.vml.CTTextbox)o2;
				}
			}

			return null;

		}

	}

    protected abstract Element handlePPr(CC conversionContext, PPr pPrDirect, boolean sdt, Element currentParent) throws Docx4JException;

    
    /**
     * Put on the element representing a run the properties which apply to it.  Called
     * for every run since 17.2.0, whether or not it has a w:rPr of its own: what applies
     * is resolved from the document defaults, the paragraph's style, and the run's own
     * character style and direct formatting, so the element can carry them itself rather
     * than inherit them from the block.  (Until 17.2.0 a run without a w:rPr was not
     * resolved at all, and took the block's.)
     *
     * @param rPrDirect the run's own w:rPr, or null
     * @throws Docx4JException 
     */
    protected abstract void handleRPr(CC conversionContext, PPr pPrDirect, RPr rPrDirect, Element currentParent ) throws Docx4JException;
    
	protected abstract AbstractVisitorExporterDelegate.AbstractVisitorExporterGeneratorFactory<CC> getFactory();
	
	protected abstract DocumentFragment createImage(int imgType, CC conversionContext, Object anchorOrInline);

	/**
	 * A chart's box in this output (see {@link org.docx4j.model.chart.ChartBox}); the default
	 * writes nothing, as before 17.3.3.
	 *
	 * @param anchorOrInline the chart's wp:inline or wp:anchor
	 * @since 17.3.3
	 */
	protected DocumentFragment createChartBox(CC conversionContext, Object anchorOrInline) {
		return null;
	}

	/**
	 * A SmartArt diagram in this output (CR-082); the default draws nothing and says so, as the
	 * catch-all did before 17.3.7.
	 *
	 * @param anchorOrInline the diagram's wp:inline or wp:anchor
	 * @since 17.3.7 (CR-082 phase 1)
	 */
	protected DocumentFragment createDiagramBox(CC conversionContext, Object anchorOrInline) {
		org.docx4j.convert.out.ConversionReport.warn(log, "render.smartart.not_drawn", "a SmartArt diagram isn't drawn in this output (CR-082)");
		return null;
	}

	/**
	 * A w:object's VML shape drawn in this output, where it holds a shape and no picture (CR-086 phase 2); the default
	 * writes nothing, as before 17.3.7.
	 *
	 * @param object the w:object
	 * @return the fragment, empty where nothing is drawn; null where the output doesn't draw VML shapes
	 * @since 17.3.7
	 */
	protected DocumentFragment createVmlShape(CC conversionContext, Object object) {
		return null;
	}
	
	protected abstract Element createNode(Document doc, int nodeType);
	
	
	
	protected Logger getLog() {
		return log;
	}
}
