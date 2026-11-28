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
package org.docx4j.convert.out.common.writer;

import javax.xml.transform.TransformerException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** This class combines the generation of hyperlinks for 
 *  html and pdf.  
 *  A target whose scheme {@link LinkTargets#isSafe} refuses (a script scheme, CR-056)
 *  gives the link's content without a link.
 *
 */
public class HyperlinkUtil {
	private final static Logger log = LoggerFactory.getLogger(HyperlinkUtil.class);
	public static final int HTML_OUTPUT = 1;
	public static final int FO_OUTPUT = 2;

	public static Node toNode(int outputType, AbstractWmlConversionContext context, AbstractHyperlinkWriterModel model, Node content, Document doc) throws TransformerException {
	Node ret = content;
		try {
			context.handleHyperlink(model); // extension point: you can pass your own handler in settings
			
			switch (outputType) {
				case HTML_OUTPUT:
					ret = toHtmlNode(context, model, content, doc);
					break;
				case FO_OUTPUT:
					ret = toFoNode(context, model, content, doc);
					break;
				default:
					throw new IllegalArgumentException("Invalid output type: " + outputType);
			}
			XmlUtils.treeCopy(content.getChildNodes(), ret);
		} catch (Docx4JException e) {
			//If handleHyperlink throws an exception should the old model
			//be used or should the hyperlink be surpressed?
			//current solution: no hyperlink
			log.error("Excetion handling the hyperlinkModel: " + model, e);
		}
		return ret;
	}

	/**
	 * Whether FOP's PDF output can make a URI of this link target, as its {@code PDFFactory.getTargetUri} tries: as a
	 * URI, else as a file name (the three-argument {@code java.net.URI}, which quotes what a URI can't hold).  FOP
	 * throws where both fail, and the whole document is lost: a scheme with nothing after it ({@code mailto:}) is one.
	 * @since 17.3.8 (CR-089 round 2, class N)
	 */
	static boolean fopCanLink(String target) {
		try {
			new java.net.URI(target);
			return true;
		} catch (java.net.URISyntaxException e) {
			try {
				new java.net.URI(null, target.replace('\\', '/'), null);
				return true;
			} catch (java.net.URISyntaxException e2) {
				return false;
			}
		}
	}

	private static Node toFoNode(AbstractWmlConversionContext context, AbstractHyperlinkWriterModel model, Node content, Document doc) {
		
		Element ret = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:basic-link");
		String internalTarget = model.getInternalTarget();
		String externalTarget = model.getExternalTarget();
		
		// a destination that is empty is none (XSL-FO 1.1 6.9.8: a basic-link needs one): a HYPERLINK field whose
		// target is a nested field, or an empty w:anchor; until 17.3.7 internal-destination="" lost the whole PDF
		// (CR-089, class F)
		if (isEmpty(internalTarget) && isEmpty(externalTarget)) {
			log.info("hyperlink missing target; ignoring. " );
			ret = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:inline");
			return ret;
		}
		
		String location = null;
		
		if (model.isExternal()) {
			if (!LinkTargets.isSafe(externalTarget)) {
				// CR-056: a script-scheme target; the text, with no link
				context.linkRefused(externalTarget);
				return doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:inline");
			}
			location = externalTarget;
			if ((internalTarget != null) && (internalTarget.length() > 0)) {
				location = location + "#" + internalTarget;
			}
			if (!fopCanLink(location)) {
				// a target FOP can't make a URI of (a scheme with nothing after it: "mailto:"), which until 17.3.8 lost
				// the whole PDF at its link (CR-089 round 2, class N): the text, with no link, as for an empty one (F)
				log.info("hyperlink target '" + location + "' is not a URI FOP can link to; its text is kept, with no link");
				return doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:inline");
			}
			location = "url(" + location + ")";
			ret.setAttribute("external-destination", location);
		}
		else {
			ret.setAttribute("internal-destination", internalTarget);
		}
		if ((model.getTooltip() != null) && (model.getTooltip().length() > 0)) {
			ret.setAttribute("role", model.getTooltip());
		}
		return ret;
	}

	private static boolean isEmpty(String s) {
		return s == null || s.isEmpty();
	}

	private static Node toHtmlNode(AbstractWmlConversionContext context, AbstractHyperlinkWriterModel model, Node content, Document doc) {
		
		Element ret = doc.createElement("a");
		String internalTarget = model.getInternalTarget();
		String externalTarget = model.getExternalTarget();
		String location = null;
		
		if (model.isExternal()) {
			if (!LinkTargets.isSafe(externalTarget)) {
				// CR-056: a script-scheme target; the text, with no link
				context.linkRefused(externalTarget);
				return doc.createElement("span");
			}
			location = externalTarget;
			if ((internalTarget != null) && (internalTarget.length() > 0)) {
				location = location + "#" + internalTarget;
			}
			ret.setAttribute("href", location);
		}
		else {
			ret.setAttribute("href", "#" + internalTarget);
		}
		if ((model.getTgtFrame() != null) && (model.getTgtFrame().length() > 0)) {
			ret.setAttribute("target", model.getTgtFrame());
		}
		
		if ((model.getTooltip() != null) && (model.getTooltip().length() > 0)) {
			ret.setAttribute("alt", model.getTooltip());
		}
		return ret;
	}
	
}
