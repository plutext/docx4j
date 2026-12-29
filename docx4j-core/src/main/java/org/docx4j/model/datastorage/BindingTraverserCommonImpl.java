package org.docx4j.model.datastorage;

import jakarta.xml.bind.JAXBElement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;

import org.docx4j.TraversalUtil;
import org.docx4j.jaxb.McMode;
import org.docx4j.jaxb.McSelection;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.model.sdt.QueryString;
import org.docx4j.model.table.TableRules;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.opendope.XPathsPart;
import org.docx4j.utils.XPathFactoryUtil;
import org.docx4j.wml.CTDataBinding;
import org.docx4j.wml.CTSdtText;
import org.docx4j.wml.P;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.SdtPr;
import org.docx4j.wml.Tag;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.NodeList;

public abstract class BindingTraverserCommonImpl implements BindingTraverserInterface {
	
	private static Logger log = LoggerFactory.getLogger(BindingTraverserCommonImpl.class);		
	
	
	public abstract Object traverseToBind(JaxbXmlPart part,
			org.docx4j.openpackaging.packages.OpcPackage pkg,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap)
			throws Docx4JException;
	
	
	protected AtomicInteger bookmarkId = null;

	@Override
	public void setStartingIdForNewBookmarks(AtomicInteger bookmarkId) {
		this.bookmarkId = bookmarkId;
		
	}
	
	
	@Override
	public AtomicInteger getNextBookmarkId() {
		return bookmarkId;

	}

	protected static boolean isMultiline(SdtPr sdtPr) {

		for (Object o : sdtPr.getRPrOrAliasOrLock() ) {
			o = XmlUtils.unwrap(o);
			if (o instanceof CTSdtText) {
				return ((CTSdtText)o).isMultiLine();
			}
		}
		return false;
	}

	protected static boolean isRichText(SdtPr sdtPr) {

		for (Object o : sdtPr.getRPrOrAliasOrLock() ) {
			o = XmlUtils.unwrap(o);
			if (o instanceof SdtPr.RichText) return true;
		}
		return false;
	}

	/**
	 * Generate the content for a text-bound sdt, routing through
	 * BindingTraverserXSLT.xpathGenerateRuns / the pluggable ValueInserterPlainText
	 * exactly as the XSLT pathway does - so the sdtPr's w:rPr is applied to the
	 * generated runs, an empty result restores the placeholder, and a custom
	 * inserter set via BindingHandler.setValueInserterPlainText is honoured.
	 *
	 * The binding is resolved from the od:xpath tag id via xpathsMap where present
	 * (as bind.xslt does), falling back to the sdt's own w:dataBinding (which also
	 * covers w15:dataBinding, since SdtPr.getDataBinding() returns either).
	 *
	 * @return the generated content objects, or null where the value could not be
	 * obtained (in which case leave the sdt as it is)
	 * @since 17.0.4
	 */
	protected List<Object> generateBoundContent(
			org.docx4j.openpackaging.packages.OpcPackage pkg,
			JaxbXmlPart sourcePart,
			SdtPr sdtPr,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap,
			boolean multiLine) {

		org.opendope.xpaths.Xpaths.Xpath.DataBinding resolved = resolveBinding(sdtPr, xpathsMap);
		if (resolved==null) return null;
		String storeItemId = resolved.getStoreItemID();
		String xpath = resolved.getXpath();
		String prefixMappings = resolved.getPrefixMappings();

		DocumentFragment frag = BindingTraverserXSLT.xpathGenerateRuns(
				domToXPathMap==null ? null : domToXPathMap.getPathMap(),
				(WordprocessingMLPackage)pkg, sourcePart,
				pkg.getCustomXmlDataStorageParts(),
				storeItemId, xpath, prefixMappings,
				sdtPr, null, null, multiLine,
				new BindingTraverserXSLT.BookmarkCounter(
						bookmarkId==null ? new AtomicInteger() : bookmarkId));
		if (frag==null) return null;

		List<Object> contents = fragmentToJaxb(frag);
		if (contents!=null) {
			postBindSdtPrHygiene(pkg, sdtPr, contents);
			writeBackStoreItemId(pkg, sdtPr);
		}
		return contents;
	}

	/**
	 * CR-058 D5: a {@code w:storeItemID} that named no part, resolved to the part the XPath fits, is
	 * written into the control's {@code w:dataBinding} as Word's save writes it, so the saved document
	 * binds without the repair next time. Whether the document is saved is the caller's business.
	 *
	 * @since 17.3.5
	 */
	protected static void writeBackStoreItemId(org.docx4j.openpackaging.packages.OpcPackage pkg, SdtPr sdtPr) {
		CTDataBinding db = sdtPr == null ? null : sdtPr.getDataBinding();
		if (db == null || db.getStoreItemID() == null || pkg == null) return;
		String id = StoreItemResolver.resolvedStoreItemId(pkg.getCustomXmlDataStorageParts(), db.getStoreItemID(), db.getXpath(), db.getPrefixMappings());
		if (id != null && !id.equalsIgnoreCase(db.getStoreItemID())) {
			log.info("Store item " + db.getStoreItemID() + " of " + db.getXpath() + " rewritten to " + id + ", as Word's save does");
			db.setStoreItemID(id);
		}
	}

	/**
	 * The sdtPr adjustments bind.xslt makes for a bound text sdt:
	 * - where the content contains a w:hyperlink, strip w:dataBinding and
	 *   w:text (Word 2007 can't open the docx otherwise);
	 * - where the content is the restored placeholder, add w:showingPlcHdr
	 *   (so RemovalHandler does the right thing for ALL_BUT_PLACEHOLDERS), and show
	 *   the placeholder in Word's form (CR-063): the control names a glossary entry
	 *   (the one it names, else Word's default, added to the glossary where missing),
	 *   and the contents become a copy of the entry's: its first paragraph's run-level
	 *   content, then its further paragraphs as w:p objects, which applyBoundContent
	 *   places after the control's paragraph (a run-level control shows the first).
	 * w:placeholder is kept (until 17.3.5 it was stripped here; CR-063 D1).
	 */
	private static void postBindSdtPrHygiene(org.docx4j.openpackaging.packages.OpcPackage pkg,
			SdtPr sdtPr, List<Object> contents) {

		boolean hasHyperlink = false;
		boolean isPlaceholderContent = false;
		for (Object o : contents) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof P.Hyperlink) hasHyperlink = true;
			if (u instanceof org.docx4j.wml.R) {
				org.docx4j.wml.R r = (org.docx4j.wml.R)u;
				if (r.getRPr()!=null && r.getRPr().getRStyle()!=null
						&& "PlaceholderText".equals(r.getRPr().getRStyle().getVal())) {
					isPlaceholderContent = true;
				}
			}
		}
		if (hasHyperlink) {
			removeFromSdtPr(sdtPr, CTDataBinding.class);
			removeFromSdtPr(sdtPr, CTSdtText.class);
		}
		if (isPlaceholderContent) {
			sdtPr.setShowingPlcHdr(true);
			if (pkg instanceof WordprocessingMLPackage) {
				String entry = PlaceholderEntries.referenceFor((WordprocessingMLPackage) pkg, sdtPr);
				List<P> paragraphs = entry == null ? null : PlaceholderEntries.contentOf((WordprocessingMLPackage) pkg, entry);
				if (paragraphs != null) {
					contents.clear();
					contents.addAll(new ArrayList<Object>(paragraphs.get(0).getContent()));
					for (int i = 1; i < paragraphs.size(); i++) contents.add(paragraphs.get(i));
				}
			}
		} else {
			// a drop-down list or combo box: w:lastValue, as Word's save writes it (bind.xslt's w:dropDownList template)
			ListControls.setLastValue(sdtPr, textOf(contents));
		}
	}

	private static String textOf(List<Object> contents) {
		StringBuilder sb = new StringBuilder();
		for (Object o : contents) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof org.docx4j.wml.R) {
				for (Object c : ((org.docx4j.wml.R) u).getContent()) {
					Object t = XmlUtils.unwrap(c);
					if (t instanceof org.docx4j.wml.Text) sb.append(((org.docx4j.wml.Text) t).getValue());
				}
			}
		}
		return sb.toString().trim();
	}

	private static void removeFromSdtPr(SdtPr sdtPr, Class<?> clazz) {
		java.util.Iterator<Object> it = sdtPr.getRPrOrAliasOrLock().iterator();
		while (it.hasNext()) {
			if (clazz.isInstance(XmlUtils.unwrap(it.next()))) it.remove();
		}
	}

	/**
	 * The XPath result cache built during preprocessing; see DomToXPathMap.
	 * Set by BindingHandler (all implementations, since 17.0.4).
	 */
	protected DomToXPathMap domToXPathMap = null;

	public void setDomToXPathMap(DomToXPathMap domToXPathMap) {
		this.domToXPathMap = domToXPathMap;
	}

	/**
	 * Bridge a DocumentFragment produced by one of the BindingTraverserXSLT
	 * extension functions into JAXB content objects; null on failure.
	 */
	private static List<Object> fragmentToJaxb(DocumentFragment frag) {

		List<Object> contents = new ArrayList<Object>();
		for (org.w3c.dom.Node n = frag.getFirstChild(); n!=null; n = n.getNextSibling()) {
			if (n.getNodeType()!=org.w3c.dom.Node.ELEMENT_NODE) continue;
			Class<?> declaredType = declaredTypeFor(n.getLocalName());
			if (declaredType==null) {
				log.warn("Skipping unexpected generated element " + n.getLocalName());
				continue;
			}
			try {
				contents.add(XmlUtils.unmarshal(n, Context.jc, declaredType));
			} catch (jakarta.xml.bind.JAXBException e) {
				log.error(e.getMessage(), e);
				return null;
			}
		}
		return contents;
	}

	/**
	 * Resolve an sdt's binding: the od:xpath tag id via xpathsMap where present
	 * (as bind.xslt does), falling back to the sdt's own w:dataBinding (which also
	 * covers w15:dataBinding, since SdtPr.getDataBinding() returns either).
	 * Null where there is no binding.
	 */
	private static org.opendope.xpaths.Xpaths.Xpath.DataBinding resolveBinding(
			SdtPr sdtPr, Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap) {

		Tag tag = sdtPr.getTag();
		if (tag!=null && xpathsMap!=null) {
			HashMap<String, String> map = QueryString.parseQueryString(tag.getVal(), true);
			String xpathId = map.get(OpenDoPEHandler.BINDING_ROLE_XPATH);
			if (xpathId!=null) {
				org.opendope.xpaths.Xpaths.Xpath xp = xpathsMap.get(xpathId);
				if (xp==null) {
					log.warn("Couldn't find xpath with id " + xpathId);
				} else {
					return xp.getDataBinding();
				}
			}
		}
		CTDataBinding binding = sdtPr.getDataBinding();
		if (binding==null) {
			log.warn("No binding found for " + (tag==null ? "(no tag)" : tag.getVal()));
			return null;
		}
		org.opendope.xpaths.Xpaths.Xpath.DataBinding result
				= new org.opendope.xpaths.Xpaths.Xpath.DataBinding();
		result.setStoreItemID(binding.getStoreItemID());
		result.setXpath(binding.getXpath());
		result.setPrefixMappings(binding.getPrefixMappings());
		return result;
	}

	/**
	 * CR-063 D11 (check 71): a picture control whose bound node is empty shows docx4j's placeholder
	 * picture in Word's form ({@link PicturePlaceholder}): the content replaced by the placeholder
	 * drawing (in a paragraph where the control is block-level) and {@code w:showingPlcHdr} set; a
	 * control already showing a placeholder drawing (the flag on, a blip in the content) is left as it
	 * is. Where the node holds a value the flag is removed and nothing else is done here, so the
	 * callers' blip and image paths run.
	 *
	 * @return true where the placeholder was applied
	 * @since 17.3.5
	 */
	protected boolean applyPicturePlaceholderIfEmpty(SdtElement sdt,
			org.docx4j.openpackaging.packages.OpcPackage pkg,
			JaxbXmlPart sourcePart,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap) {

		if (!(pkg instanceof WordprocessingMLPackage)) return false;
		org.opendope.xpaths.Xpaths.Xpath.DataBinding binding = resolveBinding(sdt.getSdtPr(), xpathsMap);
		if (binding==null) return false;
		org.docx4j.openpackaging.parts.CustomXmlPart part = StoreItemResolver.resolve(
				pkg.getCustomXmlDataStorageParts(), binding.getStoreItemID(), binding.getXpath(), binding.getPrefixMappings());
		if (part==null) return false;
		try {
			String value = part.xpathGetString(binding.getXpath(), binding.getPrefixMappings());
			if (!PicturePlaceholder.isEmpty(value)) {
				PicturePlaceholder.setShowingPlaceholder(sdt.getSdtPr(), false);
				return false;
			}
			writeBackStoreItemId(pkg, sdt.getSdtPr());
			if (PicturePlaceholder.isShowingPlaceholder(sdt.getSdtPr()) && findBlip(sdt.getSdtContent().getContent())!=null) {
				// already in Word's form (docx4j's or Word's own placeholder drawing): left as it is, so a
				// rebinding changes nothing and adds no part (core-ts's rule; parity)
				return true;
			}
			Object content = PicturePlaceholder.placeholderContent((WordprocessingMLPackage)pkg, sourcePart,
					!(sdt instanceof org.docx4j.wml.SdtRun));
			sdt.getSdtContent().getContent().clear();
			sdt.getSdtContent().getContent().add(content);
			PicturePlaceholder.setShowingPlaceholder(sdt.getSdtPr(), true);
			return true;
		} catch (Exception e) {
			log.error(e.getMessage(), e);
			return false;
		}
	}

	/**
	 * Where the sdt content contains an authored drawing, replace just its
	 * a:blip/@r:embed with a rel to a new image part created from the bound
	 * base64 value, preserving everything else about the drawing - as
	 * bind.xslt's picture3/picture3richtext modes do.
	 *
	 * @return true if a blip was found (the drawing is preserved even where the
	 * value couldn't be obtained); false if there is no blip to replace
	 * @since 17.0.4
	 */
	protected boolean replaceBlipEmbed(SdtElement sdt,
			org.docx4j.openpackaging.packages.OpcPackage pkg,
			JaxbXmlPart sourcePart,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap) {

		org.docx4j.dml.CTBlip blip = findBlip(sdt.getSdtContent().getContent());
		if (blip==null) return false;

		org.opendope.xpaths.Xpaths.Xpath.DataBinding binding = resolveBinding(sdt.getSdtPr(), xpathsMap);
		if (binding==null) return true; // nothing we can do; leave the drawing alone

		org.docx4j.openpackaging.parts.CustomXmlPart part = StoreItemResolver.resolve(
				pkg.getCustomXmlDataStorageParts(), binding.getStoreItemID(), binding.getXpath(), binding.getPrefixMappings());
		if (part==null) {
			log.warn("Couldn't locate part by storeItemId " + binding.getStoreItemID() + ", and no custom XML part fits; the picture is left as it is");
			return true;
		}
		writeBackStoreItemId(pkg, sdt.getSdtPr());
		try {
			String base64 = part.xpathGetString(binding.getXpath(), binding.getPrefixMappings());
			if (base64==null || base64.trim().length()==0) {
				log.warn(binding.getXpath() + " yielded no image data");
				return true;
			}
			String relId = BindingTraverserXSLT.createImagePartReturnRelId(
					(WordprocessingMLPackage)pkg, sourcePart, base64);
			if (relId!=null) {
				blip.setEmbed(relId);
			}
		} catch (Docx4JException e) {
			log.error(e.getMessage(), e);
		}
		return true;
	}

	/**
	 * The first a:blip in the content: drawing/(inline|anchor)/graphic/graphicData/pic/blipFill/blip.
	 */
	private static org.docx4j.dml.CTBlip findBlip(List<Object> content) {

		for (Object o : content) {
			o = XmlUtils.unwrap(o);
			if (o instanceof org.docx4j.wml.Drawing) {
				for (Object di : ((org.docx4j.wml.Drawing)o).getAnchorOrInline()) {
					di = XmlUtils.unwrap(di);
					org.docx4j.dml.Graphic graphic = null;
					if (di instanceof org.docx4j.dml.wordprocessingDrawing.Inline) {
						graphic = ((org.docx4j.dml.wordprocessingDrawing.Inline)di).getGraphic();
					} else if (di instanceof org.docx4j.dml.wordprocessingDrawing.Anchor) {
						graphic = ((org.docx4j.dml.wordprocessingDrawing.Anchor)di).getGraphic();
					}
					if (graphic==null || graphic.getGraphicData()==null) continue;
					for (Object any : graphic.getGraphicData().getAny()) {
						any = XmlUtils.unwrap(any);
						if (any instanceof org.docx4j.dml.picture.Pic) {
							org.docx4j.dml.picture.Pic pic = (org.docx4j.dml.picture.Pic)any;
							if (pic.getBlipFill()!=null && pic.getBlipFill().getBlip()!=null) {
								return pic.getBlipFill().getBlip();
							}
						}
					}
				}
			} else {
				// CR-021: ALL - the picture's blip may sit in either branch
				List<Object> children = TraversalUtil.getChildrenImpl(o, McMode.ALL);
				if (children!=null) {
					org.docx4j.dml.CTBlip blip = findBlip(children);
					if (blip!=null) return blip;
				}
			}
		}
		return null;
	}

	/**
	 * Handle an od:Handler=picture sdt (rich text cc containing a w:drawing).
	 * With a width param, the content is replaced with a freshly sized image
	 * (as bind.xslt's 11.1.8 branch does); otherwise just the blip's r:embed
	 * is replaced, preserving the authored drawing.
	 * @since 17.0.4
	 */
	protected void applyHandlerPicture(SdtElement sdt,
			org.docx4j.openpackaging.packages.OpcPackage pkg,
			JaxbXmlPart sourcePart,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap,
			Map<String, String> tagMap) {

		if (tagMap.containsKey("width")) {
			@SuppressWarnings({ "unchecked", "rawtypes" })
			Map<String, org.docx4j.openpackaging.parts.CustomXmlDataStoragePart> parts
					= (Map)pkg.getCustomXmlDataStorageParts();
			DocumentFragment frag = null;
			try {
				frag = BindingTraverserXSLT.xpathInjectImage(
						(WordprocessingMLPackage)pkg, sourcePart, parts, xpathsMap,
						sdt.getSdtPr().getTag().getVal(),
						"p", "r"); // request the run form; applyBoundContent does the shaping
			} catch (RuntimeException e) {
				log.error(e.getMessage(), e);
			}
			if (frag==null) return; // leave as is
			List<Object> contents = new ArrayList<Object>();
			for (org.w3c.dom.Node n = frag.getFirstChild(); n!=null; n = n.getNextSibling()) {
				if (n.getNodeType()!=org.w3c.dom.Node.ELEMENT_NODE) continue;
				Class<?> declaredType = declaredTypeFor(n.getLocalName());
				if (declaredType==null) continue;
				try {
					contents.add(XmlUtils.unmarshal(n, Context.jc, declaredType));
				} catch (jakarta.xml.bind.JAXBException e) {
					log.error(e.getMessage(), e);
					return;
				}
			}
			applyBoundContent(sdt, contents);
		} else {
			replaceBlipEmbed(sdt, pkg, sourcePart, xpathsMap);
		}
	}

	private static Class<?> declaredTypeFor(String localName) {
		if ("r".equals(localName)) return org.docx4j.wml.R.class;
		if ("hyperlink".equals(localName)) return P.Hyperlink.class;
		if ("p".equals(localName)) return P.class;
		if ("tbl".equals(localName)) return Tbl.class;
		if ("tr".equals(localName)) return Tr.class;
		if ("tc".equals(localName)) return Tc.class;
		if ("altChunk".equals(localName)) return org.docx4j.wml.CTAltChunk.class;
		if ("bookmarkStart".equals(localName)) return org.docx4j.wml.CTBookmark.class;
		if ("bookmarkEnd".equals(localName)) return org.docx4j.wml.CTMarkupRange.class;
		return null;
	}

	// per-traversal state for the XHTML import extension functions
	private final Map<String, Integer> sequenceCounters = new HashMap<String, Integer>();
	private final BindingTraverserState xhtmlTraverserState = new BindingTraverserState();

	/**
	 * Handle an od:ContentType=application/xhtml+xml sdt: convert the bound
	 * XHTML via docx4j-ImportXHTML where available, else inject it as an
	 * altChunk - exactly as bind.xslt does.
	 * @since 17.0.4
	 */
	protected void applyXHTMLBinding(SdtElement sdt,
			org.docx4j.openpackaging.packages.OpcPackage pkg,
			JaxbXmlPart sourcePart,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap) {

		refuseRow(sdt);
		try {
			org.w3c.dom.Document sdtPrDoc = XmlUtils.marshaltoW3CDomDocument(sdt.getSdtPr());
			String[] hints = shapeHints(sdt);

			BindingTraverserXSLT.BookmarkCounter counter = new BindingTraverserXSLT.BookmarkCounter(
					bookmarkId==null ? new AtomicInteger() : bookmarkId);

			DocumentFragment frag;
			if (BindingTraverserXSLT.importXHTMLMissing()) {
				frag = BindingTraverserXSLT.convertXHTMLtoAltChunk(xhtmlTraverserState,
						(WordprocessingMLPackage)pkg, sourcePart,
						pkg.getCustomXmlDataStorageParts(), xpathsMap,
						singleNodeIterator(sdtPrDoc.getDocumentElement()),
						hints[0], hints[1], sequenceCounters, counter);
			} else {
				frag = BindingTraverserXSLT.convertXHTML(xhtmlTraverserState,
						(WordprocessingMLPackage)pkg, sourcePart,
						pkg.getCustomXmlDataStorageParts(), xpathsMap,
						singleNodeIterator(sdtPrDoc.getDocumentElement()),
						hints[0], hints[1], sequenceCounters, counter);
			}
			if (frag==null) return; // leave as is

			List<Object> contents = fragmentToJaxb(frag);
			if (contents!=null) applyImportedContent(sdt, contents);

		} catch (Exception e) {
			log.error(e.getMessage(), e);
		}
	}

	/**
	 * Handle an od:progid=Word.Document sdt: inject the bound Flat OPC XML as
	 * an altChunk, as bind.xslt does.
	 * @since 17.0.4
	 */
	protected void applyFlatOPCBinding(SdtElement sdt,
			org.docx4j.openpackaging.packages.OpcPackage pkg,
			JaxbXmlPart sourcePart,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap) {

		if (sdt.getSdtPr().getTag()==null) return;
		refuseRow(sdt);
		String[] hints = shapeHints(sdt);

		DocumentFragment frag = BindingTraverserXSLT.convertFlatOPC(
				(WordprocessingMLPackage)pkg, sourcePart,
				pkg.getCustomXmlDataStorageParts(), xpathsMap,
				hints[0], hints[1],
				null, // rPrNodeIt: unused by convertFlatOPC
				sdt.getSdtPr().getTag().getVal());
		if (frag==null) return; // leave as is

		List<Object> contents = fragmentToJaxb(frag);
		if (contents!=null) applyImportedContent(sdt, contents);
	}

	/**
	 * Place imported content (which unlike a text bind may be block level -
	 * w:p, w:tbl, w:altChunk) into the sdt: block content replaces the
	 * sdtContent (within the tc, where the template content is a table cell, which is
	 * then given a last paragraph where it would end with a table: Word can't read it without);
	 * run-level content is shaped as for a text bind.
	 */
	private void applyImportedContent(SdtElement sdt, List<Object> contents) {

		boolean blockLevel = false;
		for (Object o : contents) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof P || u instanceof Tbl
					|| u instanceof org.docx4j.wml.CTAltChunk) {
				blockLevel = true;
				break;
			}
		}
		if (!blockLevel) {
			applyBoundContent(sdt, contents);
			return;
		}

		List<Object> sdtContent = sdt.getSdtContent().getContent();
		Object first = firstOf(sdtContent);
		if (first instanceof Tc) {
			Tc tc = (Tc)first;
			tc.getContent().clear();
			tc.getContent().addAll(contents);
			if (XmlUtils.unwrap(contents.get(contents.size()-1)) instanceof Tbl) TableRules.endWithParagraph(tc);
		} else {
			sdtContent.clear();
			sdtContent.addAll(contents);
		}
	}

	/**
	 * Refuses a control round a table row which its tag binds to XHTML or to a Word document: neither can take a row's
	 * place, so the template is wrong whatever the data.
	 * @throws UnbindableControlException which traverseToBind makes a Docx4JException
	 */
	private static void refuseRow(SdtElement sdt) {
		if (rowsAndCells(sdt.getSdtContent().getContent())[0] == 0) return;
		SdtPr sdtPr = sdt.getSdtPr();
		throw new UnbindableControlException(aliasOf(sdtPr), sdtPr.getTag() == null ? null : sdtPr.getTag().getVal());
	}

	/** A control in the template which can't be bound as it is; unchecked, to pass through a traversal. */
	static class UnbindableControlException extends RuntimeException {
		private static final long serialVersionUID = 1L;

		UnbindableControlException(String alias, String tag) {
			super("The content control " + (alias != null && !alias.isEmpty() ? "titled \"" + alias : "tagged \"" + tag)
					+ "\" is around a table row, but it is bound to XHTML or a Word document, which can't replace a row."
					+ " In the template, put the control inside a cell instead.");
		}
	}

	/** What to call a control in a message: its title, else its tag. */
	static String nameOf(String alias, String tag) {
		return alias != null && !alias.isEmpty() ? alias : tag != null && !tag.isEmpty() ? tag : "with no title or tag";
	}

	private static String aliasOf(SdtPr sdtPr) {
		for (Object o : sdtPr.getRPrOrAliasOrLock()) {
			if (o instanceof JAXBElement && ((JAXBElement<?>) o).getValue() instanceof SdtPr.Alias) {
				return ((SdtPr.Alias) ((JAXBElement<?>) o).getValue()).getVal();
			}
		}
		return null;
	}

	/**
	 * The first object of a content list, looking through an {@code mc:AlternateContent} into the
	 * branch docx4j draws (CR-051 section 10.3, item 6): a control whose content starts with such an
	 * element is shaped by the branch, not taken as run-level.
	 */
	private static Object firstOf(List<Object> content) {
		Object first = content.isEmpty() ? null : XmlUtils.unwrap(content.get(0));
		if (first instanceof org.docx4j.mce.AlternateContent) {
			return firstOf(McSelection.select((org.docx4j.mce.AlternateContent) first));
		}
		return first;
	}

	/**
	 * Approximate the $parent/$child strings bind.xslt computes from the sdt's
	 * ancestors/descendants, from the template content's shape. For a control round a cell the
	 * parent is given as the cell, since what is generated goes inside the one there is.
	 */
	private static String[] shapeHints(SdtElement sdt) {
		List<Object> content = sdt.getSdtContent().getContent();
		Object first = firstOf(content);
		if (first instanceof P) return new String[]{"body", "p"};
		if (first instanceof Tc) return new String[]{"tc", "p"};
		if (first instanceof Tr) return new String[]{"tbl", "tr"};
		if (first instanceof Tbl) return new String[]{"body", "tbl"};
		return new String[]{"p", "r"};
	}

	/**
	 * A NodeIterator serving the one node, as the XSLT extension function
	 * signatures expect.
	 */
	private static org.w3c.dom.traversal.NodeIterator singleNodeIterator(final org.w3c.dom.Node node) {
		return XmlUtils.singleNodeIterator(node);
	}

	/**
	 * Put the generated content into the sdt, rebuilding the existing content's
	 * structure as bind.xslt does: the generated runs land in the (first) paragraph
	 * of whatever p / tc / tr / tbl skeleton the template content had; other
	 * template content is replaced outright, the control's later blocks included
	 * (since 17.3.10; {@link #onlyFirst}). Any w:p objects in the contents are a
	 * placeholder entry's further paragraphs (CR-063 D2), placed after that paragraph
	 * (and dropped where the control is run-level, which shows the first paragraph).
	 * @since 17.0.4
	 */
	protected void applyBoundContent(SdtElement sdt, List<Object> contents) {

		List<Object> runs = new ArrayList<Object>(contents.size());
		List<Object> paragraphs = new ArrayList<Object>();
		for (Object o : contents) {
			(XmlUtils.unwrap(o) instanceof P ? paragraphs : runs).add(o);
		}

		List<Object> sdtContent = sdt.getSdtContent().getContent();
		Object first = firstOf(sdtContent);

		if (first instanceof P) {
			P p = (P)first;
			p.getContent().clear();
			p.getContent().addAll(runs);
			List<Object> further = underPPrOf(p, paragraphs);
			if (!onlyFirst(sdtContent, first, further)) {
				sdtContent.addAll(sdtContent.indexOf(first) + 1, further);
			}

		} else if (first instanceof Tc) {
			fillTc((Tc)first, runs, paragraphs);
			onlyFirst(sdtContent, first, Collections.emptyList());

		} else if (first instanceof Tr) {
			Tr tr = (Tr)first;
			Tc tc = firstDescendant(tr.getContent(), Tc.class);
			tr.getContent().clear();
			if (tc==null) tc = Context.getWmlObjectFactory().createTc();
			fillTc(tc, runs, paragraphs);
			tr.getContent().add(tc);
			onlyFirst(sdtContent, first, Collections.emptyList());

		} else if (first instanceof Tbl) {
			Tbl tbl = (Tbl)first;
			Tr tr = firstDescendant(tbl.getContent(), Tr.class);
			Tc tc = tr==null ? null : firstDescendant(tr.getContent(), Tc.class);
			tbl.getContent().clear();
			if (tr==null) tr = Context.getWmlObjectFactory().createTr();
			tr.getContent().clear();
			if (tc==null) tc = Context.getWmlObjectFactory().createTc();
			fillTc(tc, runs, paragraphs);
			tr.getContent().add(tc);
			tbl.getContent().add(tr);
			onlyFirst(sdtContent, first, Collections.emptyList());

		} else {
			// run-level sdt (content is run(s) directly), or empty
			sdtContent.clear();
			sdtContent.addAll(runs);
		}
	}

	/**
	 * Whether a control with a {@code w:dataBinding} wraps a table row, or several cells, which binding leaves as they
	 * are (CR-106). Word says it found unreadable content in a document with a bound control round a row, whatever the row
	 * holds, one cell holding the value already included, and one round several cells (Word 365, docx4j-python's round
	 * cr049-w0). Until 17.3.10 the value was written into the first cell and the others were taken out, which lost their
	 * text and mended nothing. Not a {@code w15:repeatingSection}, which wraps rows by design; nor an {@code od:RptPosCon},
	 * whose {@code w:dataBinding} is a condition on the item's position, not a value.
	 *
	 * @since 17.3.10
	 */
	static boolean isBoundRowOrCells(SdtElement sdt) {
		SdtPr sdtPr = sdt.getSdtPr();
		if (sdtPr == null || sdtPr.getDataBinding() == null || sdt.getSdtContent() == null) return false;
		if (sdtPr.getTag() != null && sdtPr.getTag().getVal() != null && sdtPr.getTag().getVal().contains(OpenDoPEHandler.BINDING_ROLE_RPT_POS_CON)) return false;
		for (Object o : sdtPr.getRPrOrAliasOrLock()) {
			if (o instanceof JAXBElement) {
				String name = ((JAXBElement<?>) o).getName().getLocalPart();
				if (name.equals("repeatingSection") || name.equals("repeatingSectionItem")) return false;
			}
		}
		int[] rowsAndCells = rowsAndCells(sdt.getSdtContent().getContent());
		return rowsAndCells[0] > 0 || rowsAndCells[1] > 1;
	}

	/** The rows and the cells a control wraps, through the controls inside it; of an mc:AlternateContent, the branch with most. */
	private static int[] rowsAndCells(List<Object> content) {
		int[] n = new int[2];
		for (Object o : content) {
			Object v = XmlUtils.unwrap(o);
			if (v instanceof Tr) {
				n[0]++;
			} else if (v instanceof Tc) {
				n[1]++;
			} else if (v instanceof SdtElement && ((SdtElement) v).getSdtContent() != null) {
				int[] inner = rowsAndCells(((SdtElement) v).getSdtContent().getContent());
				n[0] += inner[0];
				n[1] += inner[1];
			} else if (v instanceof org.docx4j.mce.AlternateContent) {
				org.docx4j.mce.AlternateContent ac = (org.docx4j.mce.AlternateContent) v;
				int[] most = new int[2];
				List<List<Object>> branches = new ArrayList<List<Object>>();
				for (org.docx4j.mce.AlternateContent.Choice c : ac.getChoice()) branches.add(c.getAny());
				if (ac.getFallback() != null) branches.add(ac.getFallback().getAny());
				for (List<Object> branch : branches) {
					int[] inner = rowsAndCells(branch);
					most[0] = Math.max(most[0], inner[0]);
					most[1] = Math.max(most[1], inner[1]);
				}
				n[0] += most[0];
				n[1] += most[1];
			}
		}
		return n;
	}

	/** Says which control was left as it is ({@link #isBoundRowOrCells}). */
	static void warnLeftAsItIs(SdtElement sdt) {
		SdtPr sdtPr = sdt.getSdtPr();
		BindingTraverserXSLT.leftAsItIs(aliasOf(sdtPr),
				sdtPr.getTag() == null ? null : sdtPr.getTag().getVal(), sdtPr.getDataBinding().getXpath());
	}

	/**
	 * The control's content cut to its first block, now holding the value, then {@code further}: what bind.xslt
	 * writes, one paragraph, cell, row or table.  Word won't open a document whose bound block control holds more
	 * than one paragraph, or a table and a paragraph (Jason's runs of 2026-10-23; core-ts's check 56): until 17.3.10
	 * the template's later blocks were kept after the value, so binding left such a template unopenable where bind.xslt
	 * mended it.  A control round one cell follows bind.xslt too, and Word opens what it writes (docx4j-python's round
	 * cr049-w0); one round a row or several cells isn't bound ({@link #isBoundRowOrCells}), unless by its tag alone.
	 * @return false, and nothing changed, where the first block came from inside an {@code mc:AlternateContent}
	 */
	private static boolean onlyFirst(List<Object> sdtContent, Object first, List<Object> further) {
		Object item = null;
		for (Object o : sdtContent) {
			if (XmlUtils.unwrap(o) == first) {
				item = o;
				break;
			}
		}
		if (item == null) return false;
		sdtContent.clear();
		sdtContent.add(item);
		sdtContent.addAll(further);
		return true;
	}

	private void fillTc(Tc tc, List<Object> contents, List<Object> paragraphs) {
		P p = firstDescendant(tc.getContent(), P.class);
		tc.getContent().clear();
		if (p==null) p = Context.getWmlObjectFactory().createP();
		p.getContent().clear();
		p.getContent().addAll(contents);
		tc.getContent().add(p);
		tc.getContent().addAll(underPPrOf(p, paragraphs));
	}

	/** The further paragraphs, each given a copy of the control's paragraph's w:pPr (as bind.xslt gives them). */
	private static List<Object> underPPrOf(P p, List<Object> paragraphs) {
		for (Object o : paragraphs) {
			P extra = (P)XmlUtils.unwrap(o);
			if (extra.getPPr()==null && p.getPPr()!=null) {
				extra.setPPr(XmlUtils.deepCopy(p.getPPr()));
			}
		}
		return paragraphs;
	}

	private static <T> T firstDescendant(List<Object> list, Class<T> type) {
		for (Object o : list) {
			o = XmlUtils.unwrap(o);
			if (type.isInstance(o)) return type.cast(o);
		}
		return null;
	}

	/**
	 * Bind a w14:checkbox content control: set w14:checked per the bound value,
	 * and replace the content with the appropriate glyph run, as bind.xslt does.
	 * @since 17.0.4
	 */
	protected void applyCheckboxBinding(SdtElement sdt,
			org.docx4j.openpackaging.packages.OpcPackage pkg) {

		SdtPr sdtPr = sdt.getSdtPr();
		writeBackStoreItemId(pkg, sdt.getSdtPr()); // CR-058 D5; a no-op where the ID names a part
		Boolean result = BindingTraverserXSLT.getCheckboxResult(
				pkg.getCustomXmlDataStorageParts(), sdtPr);

		List<Object> contents = new ArrayList<Object>(1);
		if (result==null) {
			contents.add(missingRun());
		} else {
			org.docx4j.w14.CTSdtCheckbox checkbox
					= (org.docx4j.w14.CTSdtCheckbox)sdtPr.getByClass(org.docx4j.w14.CTSdtCheckbox.class);
			if (checkbox.getChecked()==null) {
				checkbox.setChecked(new org.docx4j.w14.CTOnOff());
			}
			checkbox.getChecked().setVal(result);

			contents.add(BindingTraverserXSLT.checkboxRun(result.booleanValue(),
					(org.docx4j.wml.RPr)sdtPr.getByClass(org.docx4j.wml.RPr.class)));
		}
		applyBoundContent(sdt, contents);
	}

	/**
	 * Bind a w:date content control: replace the content with the value
	 * formatted per the w:date settings, as bind.xslt does.
	 * @since 17.0.4
	 */
	protected void applyDateBinding(SdtElement sdt,
			org.docx4j.openpackaging.packages.OpcPackage pkg) {

		org.docx4j.wml.R run = BindingTraverserXSLT.xpathDateRun(
				pkg.getCustomXmlDataStorageParts(), sdt.getSdtPr(),
				pkg instanceof WordprocessingMLPackage ? (WordprocessingMLPackage) pkg : null);

		if (run != null) writeBackStoreItemId(pkg, sdt.getSdtPr());
		List<Object> contents = new ArrayList<Object>(1);
		if (run != null && run.getContent().isEmpty()) {
			// an empty stored value: the placeholder, as for an empty text binding (Word 365, CR-058 D3)
			try {
				contents = fragmentToJaxb(BindingTraverserXSLT.createPlaceholder(run.getRPr(), "p"));
				postBindSdtPrHygiene(pkg, sdt.getSdtPr(), contents);
			} catch (Exception e) {
				log.error(e.getMessage(), e);
				contents.add(run);
			}
		} else {
			contents.add(run==null ? missingRun() : run);
		}
		applyBoundContent(sdt, contents);
	}

	/**
	 * Equivalent of BindingTraverserXSLT.nullResultParagraph's marker content.
	 */
	private static org.docx4j.wml.R missingRun() {
		org.docx4j.wml.R run = Context.getWmlObjectFactory().createR();
		org.docx4j.wml.Text text = Context.getWmlObjectFactory().createText();
		text.setValue("[missing!]");
		run.getContent().add(text);
		return run;
	}

	/**
	 * Evaluate an od:RptPosCon condition (eg "position()&lt;last()-1") for the repeat
	 * instance at 1-based position pos, in a repeat with size instances.
	 *
	 * The expression is applied as an XPath predicate over a node-set of size nodes,
	 * so position() and last() behave as in bind.xslt (which evaluates the expression
	 * against the node-set of repeat instances).
	 *
	 * @since 17.0.4
	 */
	protected static boolean evaluateRptPosCon(String expression, int pos, int size) {
		return evaluateRptPosCon(null, expression, pos, size);
	}

	/**
	 * As {@link #evaluateRptPosCon(String, int, int)}, the expression evaluated once for a repeat of this size,
	 * whatever the number of its instances which ask: the positions it holds at are kept in the cache (CR-097).
	 *
	 * @param cache by expression and size; null for none
	 * @since 17.3.8
	 */
	static boolean evaluateRptPosCon(Map<String, java.util.BitSet> cache, String expression, int pos, int size) {

		if (expression==null) return false;
		if (pos<1 || size<1 || pos>size) {
			log.warn("Unexpected repeat position " + pos + " of " + size);
			return false;
		}
		String key = size + " " + expression;
		java.util.BitSet holdsAt = cache==null ? null : cache.get(key);
		if (holdsAt==null) {
			holdsAt = new java.util.BitSet(size+1);
			try {
				org.w3c.dom.Document doc = XmlUtils.neww3cDomDocument();
				org.w3c.dom.Element root = doc.createElement("r");
				doc.appendChild(root);
				for (int i=1; i<=size; i++) {
					org.w3c.dom.Element item = doc.createElement("i");
					item.setAttribute("n", Integer.toString(i)); // its position, to read back from those matched
					root.appendChild(item);
				}
				NodeList matched = (NodeList)XPathFactoryUtil.newXPath().evaluate(
						"i[" + expression + "]", root, XPathConstants.NODESET);
				for (int m=0; m<matched.getLength(); m++) {
					holdsAt.set(Integer.parseInt(((org.w3c.dom.Element)matched.item(m)).getAttribute("n")));
				}
			} catch (XPathExpressionException e) {
				log.error("Can't evaluate repeat position condition '" + expression + "'", e);
				return false;
			}
			if (cache!=null) cache.put(key, holdsAt);
		}
		return holdsAt.get(pos);
	}

}
