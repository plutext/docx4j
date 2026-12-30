/*
 *  Copyright 2026, Plutext Pty Ltd.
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
package org.docx4j.model.text;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.XmlUtils;
import org.docx4j.model.datastorage.BindingHandler;
import org.docx4j.model.datastorage.BindingTraverserXSLT;
import org.docx4j.model.datastorage.ListControls;
import org.docx4j.model.datastorage.OpenDoPEHandler;
import org.docx4j.model.sdt.QueryString;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.CustomXmlPart;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.utils.XPathFactoryUtil;
import org.docx4j.w14.CTSdtCheckbox;
import org.docx4j.w14.CTSdtCheckboxSymbol;
import org.docx4j.wml.CTDataBinding;
import org.docx4j.wml.CTSdtDate;
import org.docx4j.wml.SdtPr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Attr;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * A data-bound control's bound value (WD REQ-509): {@code BindingTraverser}'s rule, read-only. The
 * binding's XPath is evaluated, with its own prefix mappings, against the custom XML part its
 * {@code w:storeItemID} names (or the core or application properties, by their well-known store item
 * ids); the value is the string value of the first node selected. A binding resolves when the part
 * exists and the XPath selects a node; one that does not resolve gives null, and the control's
 * surface is read instead.
 */
final class BoundValues {

	private static final Logger log = LoggerFactory.getLogger(BoundValues.class);

	private final WordprocessingMLPackage pkg;
	/** Each part's document, by store item id; a properties part marshalled once. */
	private final Map<String, org.w3c.dom.Document> documents = new HashMap<String, org.w3c.dom.Document>();

	BoundValues(WordprocessingMLPackage pkg) {
		this.pkg = pkg;
	}

	/** The bound value, or null where the binding doesn't resolve. */
	String value(CTDataBinding binding) {
		return value(binding, binding == null ? null : binding.getXpath());
	}

	/** {@link #value(CTDataBinding)} by another XPath, the binding's own rewritten for a repeated item. */
	String value(CTDataBinding binding, String path) {
		NodeList nodes = nodes(binding, path);
		if (nodes == null || nodes.getLength() == 0) return null;
		Node n = nodes.item(0);
		return n instanceof Attr ? ((Attr) n).getValue() : n.getTextContent();
	}

	/** Whether the node a binding names holds elements: Word doesn't put the text of all of them in place of what a control holds. */
	boolean hasElements(CTDataBinding binding, String path) {
		NodeList nodes = nodes(binding, path);
		if (nodes == null || nodes.getLength() == 0) return false;
		for (Node n = nodes.item(0).getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n.getNodeType() == Node.ELEMENT_NODE) return true;
		}
		return false;
	}

	/** The nodes a binding's store has at an XPath; null where the store or the XPath can't be read. */
	NodeList nodes(CTDataBinding binding, String path) {
		if (pkg == null || binding == null || path == null || binding.getStoreItemID() == null) return null;
		org.w3c.dom.Document doc = document(binding);
		if (doc == null) return null;
		try {
			XPath xpath = XPathFactoryUtil.newXPath();
			xpath.setNamespaceContext(new Mappings(binding.getPrefixMappings()));
			synchronized (doc) {
				return (NodeList) xpath.evaluate(path, doc, XPathConstants.NODESET);
			}
		} catch (Exception e) {
			log.debug("The binding " + path + " doesn't resolve: " + e.getMessage());
			return null;
		}
	}

	// --- what Word shows for a value (CR-072) ------------------------------------------------------------

	/** The types whose content isn't a value's text; Word's document property controls and the rest have none of these. */
	private static final java.util.Set<String> NOT_TEXT = java.util.Set.of("picture", "group", "docPartObj", "docPartList",
			"citation", "bibliography", "equation", "repeatingSection", "repeatingSectionItem", "entityPicker");

	/**
	 * Whether the control shows its bound value as text (REQ-509): with {@code w:text}, a list, a date or a check box; or
	 * with {@code w:richText} or no type, which Word binds as plain text. Not a control whose tag says it holds OpenDoPE's
	 * XHTML or Flat OPC, nor a {@code w:richText} one bound by {@code w15:dataBinding}, whose value is a document (Word
	 * 2013's rich-text binding), not its text; with no type, that depends on the value ({@link #shown}).
	 */
	static boolean showsText(SdtPr pr) {
		if (pr == null || pr.getDataBinding() == null) return false;
		boolean typed = false, w15 = false, rich = false;
		for (Object o : pr.getRPrOrAliasOrLock()) {
			String name = Extractor.name(o);
			if (NOT_TEXT.contains(name)) return false;
			rich |= "richText".equals(name);
			if ("text".equals(name) || "date".equals(name) || "dropDownList".equals(name) || "comboBox".equals(name) || "checkbox".equals(name)) typed = true;
			if (o instanceof JAXBElement && ((JAXBElement<?>) o).getValue() == pr.getDataBinding()) {
				w15 = !WML.equals(((JAXBElement<?>) o).getName().getNamespaceURI());
			}
		}
		if (w15 && !typed && rich) return false;
		if (pr.getTag() == null || pr.getTag().getVal() == null || !pr.getTag().getVal().contains("od:")) return true;
		Map<String, String> tag = QueryString.parseQueryString(pr.getTag().getVal(), true);
		return !"application/xhtml+xml".equals(tag.get(OpenDoPEHandler.BINDING_CONTENTTYPE))
				&& !"Word.Document".equals(tag.get(OpenDoPEHandler.BINDING_PROGID));
	}

	private static final String WML = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	/**
	 * What the control shows for a bound value: a date in its format, a list's item by its display text, a check box's
	 * character, else the value itself. Null where that can't be said: a date control with no format, or a Flat OPC document
	 * linked by {@code w15:dataBinding}.
	 */
	static String shown(SdtPr pr, String value, WordprocessingMLPackage pkg, String defaultLanguage) {
		if (value.contains(FLAT_OPC) && holdsADocument(pr)) return null;
		CTSdtCheckbox checkbox = (CTSdtCheckbox) pr.getByClass(CTSdtCheckbox.class);
		if (checkbox != null) {
			boolean checked = "true".equals(value) || "1".equals(value); // Word reads anything else as false
			return checked ? character(checkbox.getCheckedState(), "\u2612") : character(checkbox.getUncheckedState(), "\u2610");
		}
		CTSdtDate date = (CTSdtDate) pr.getByClass(CTSdtDate.class);
		if (date != null) return value.trim().isEmpty() ? "" : BindingTraverserXSLT.dateText(date, value, pkg, defaultLanguage);
		return ListControls.displayTextFor(pr, value);
	}

	/** Whether Word would put a value in place of what the control holds: a {@code w:dataBinding}, or a {@code w15:dataBinding} on a control with a value's type. */
	static boolean isValueLink(SdtPr pr) {
		return pr.getDataBinding() != null && !holdsADocument(pr);
	}

	private static final String FLAT_OPC = "http://schemas.microsoft.com/office/2006/xmlPackage";

	/** Whether a control has a {@code w15:dataBinding} and no type: what it shows for a Flat OPC value is that document. */
	private static boolean holdsADocument(SdtPr pr) {
		boolean w15 = false;
		for (Object o : pr.getRPrOrAliasOrLock()) {
			String name = Extractor.name(o);
			if ("dataBinding".equals(name)) w15 = o instanceof JAXBElement && !WML.equals(((JAXBElement<?>) o).getName().getNamespaceURI());
			else if ("text".equals(name) || "date".equals(name) || "dropDownList".equals(name) || "comboBox".equals(name) || "checkbox".equals(name)) return false;
		}
		return w15;
	}

	/** The character a check box declares for a state ({@code w14:val}, in hex), else Word's usual one. */
	private static String character(CTSdtCheckboxSymbol state, String usual) {
		if (state == null || state.getVal() == null) return usual;
		try {
			int cp = Integer.parseInt(state.getVal().trim(), 16);
			return cp > 0 && Character.isValidCodePoint(cp) ? new String(Character.toChars(cp)) : usual;
		} catch (NumberFormatException e) {
			return usual;
		}
	}

	private org.w3c.dom.Document document(CTDataBinding binding) {
		String storeItemId = binding.getStoreItemID();
		String key = storeItemId.toUpperCase(java.util.Locale.ROOT);
		CustomXmlPart part = null;
		if (!key.equals(BindingHandler.CORE_PROPERTIES_STOREITEMID) && !key.equals(BindingHandler.EXTENDED_PROPERTIES_STOREITEMID)
				&& pkg.getCustomXmlDataStorageParts() != null) {
			// the part named, or, where none is, the one the XPath fits, as Word repairs it (CR-058 D4); the
			// text model writes nothing back and never fails the document (strict = false)
			part = org.docx4j.model.datastorage.StoreItemResolver.resolve(pkg.getCustomXmlDataStorageParts(),
					storeItemId, binding.getXpath(), binding.getPrefixMappings(), false);
			if (part == null) return null;
			if (part.getItemId() != null) key = part.getItemId().toUpperCase(java.util.Locale.ROOT);
		}
		if (documents.containsKey(key)) return documents.get(key);
		org.w3c.dom.Document doc = null;
		try {
			if (key.equals(BindingHandler.CORE_PROPERTIES_STOREITEMID)) {
				doc = marshal(pkg.getDocPropsCorePart());
			} else if (key.equals(BindingHandler.EXTENDED_PROPERTIES_STOREITEMID)) {
				doc = marshal(pkg.getDocPropsExtendedPart());
			} else {
				if (part instanceof CustomXmlDataStoragePart && ((CustomXmlDataStoragePart) part).getData() != null) {
					doc = ((CustomXmlDataStoragePart) part).getData().getDocument();
				} else if (part instanceof JaxbXmlPart) {
					// a part docx4j binds (the cover-page properties, DocPropsCoverPagePart; OpenDoPE's own parts):
					// marshalled, as the core and extended properties are. Until 17.3.4 it gave null, so a
					// control bound to a cover-page property showed its stored surface where Word shows the
					// value (docx4j-portfolio's finding on its bind-props probe, 2026-10-22).
					doc = marshal((JaxbXmlPart<?>) part);
				}
			}
		} catch (Exception e) {
			log.debug("No document for the store item " + storeItemId + ": " + e.getMessage());
		}
		documents.put(key, doc);
		return doc;
	}

	private static org.w3c.dom.Document marshal(JaxbXmlPart<?> part) {
		if (part == null || part.getJaxbElement() == null) return null;
		return XmlUtils.marshaltoW3CDomDocument(part.getJaxbElement(), part.getJAXBContext());
	}

	/** A binding's {@code w:prefixMappings}: {@code xmlns:p='uri'}, whitespace apart, for its XPath only. */
	static final class Mappings implements NamespaceContext {
		private final Map<String, String> uris = new HashMap<String, String>();

		Mappings(String prefixMappings) {
			uris.putAll(org.docx4j.jaxb.NamespacePrefixMappings.parse(prefixMappings)); // the one parser (CR-054)
		}

		@Override
		public String getNamespaceURI(String prefix) {
			if (prefix == null) throw new IllegalArgumentException();
			if (XMLConstants.XML_NS_PREFIX.equals(prefix)) return XMLConstants.XML_NS_URI;
			String uri = uris.get(prefix);
			return uri == null ? XMLConstants.NULL_NS_URI : uri;
		}

		@Override
		public String getPrefix(String namespaceURI) {
			for (Map.Entry<String, String> e : uris.entrySet()) if (e.getValue().equals(namespaceURI)) return e.getKey();
			return null;
		}

		@Override
		public Iterator<String> getPrefixes(String namespaceURI) {
			String p = getPrefix(namespaceURI);
			return p == null ? java.util.Collections.<String>emptyIterator() : java.util.Collections.singleton(p).iterator();
		}
	}
}
