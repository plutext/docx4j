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
package org.docx4j.model.datastorage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;

import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.McMode;
import org.docx4j.mce.AlternateContent;
import org.docx4j.model.sdt.QueryString;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.SdtPr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlSchema;

/**
 * What a position condition (od:RptPosCon) is evaluated against: for each repeat instance (od:rptd) of a part, its
 * position among the instances of its repeat which are shown, and their number (CR-097).
 *
 * <p>An instance is shown when something in it is left to show.  The rule, which is here and nowhere else:
 * <ul>
 * <li>a placeholder (an od:resultConditionFalse or od:resultRepeatZero control) is ignored, with what it holds
 * (an emptied cell, kept for the table's shape, or the paragraph OpenDoPEIntegrity gives it);</li>
 * <li>any other content control is looked through, with w:customXml and mc:AlternateContent and its branches
 * ({@link #isLookedThrough}): they don't count, what they hold does.  Their properties (w:sdtPr, w:sdtEndPr,
 * w:customXmlPr) don't count either;</li>
 * <li>a mark with nothing to show doesn't count ({@link #MARKS}: the schema's EG_RangeMarkupElements, and
 * w:permStart, w:permEnd and w:proofErr);</li>
 * <li>anything else counts: a paragraph, even an empty one, a run, a table, a row, a cell.</li>
 * </ul>
 * An instance which holds an instance which is shown is shown.
 *
 * <p>Position is the instance's rank among the shown instances which have its parent and, exactly, its tag (the
 * tag carries od:RptOcc, so the instances of one occurrence of a repeat); last is the number of those.  An
 * instance which isn't shown has position 0.
 *
 * <p>The rule is applied to a stream of elements ({@link Scanner}), fed from an XMLStreamReader, a DOM tree or a
 * JAXB tree, once for the part, so finding a position is a lookup: the three binding implementations share it.
 * From a stream or a DOM tree an instance is known by its w:id; from a JAXB tree, by the object.
 *
 * @since 17.3.8
 */
final class RepeatInstancePositions {

	private static Logger log = LoggerFactory.getLogger(RepeatInstancePositions.class);

	private static final String W = Namespaces.NS_WORD12;
	private static final String MC = "http://schemas.openxmlformats.org/markup-compatibility/2006";

	/**
	 * The elements with nothing to show, which don't make an instance shown: wml.xsd's EG_RangeMarkupElements, and
	 * the three others of EG_RunLevelElements which are marks.
	 */
	static final Set<String> MARKS = new HashSet<String>(Arrays.asList(
			"bookmarkStart", "bookmarkEnd",
			"commentRangeStart", "commentRangeEnd",
			"moveFromRangeStart", "moveFromRangeEnd", "moveToRangeStart", "moveToRangeEnd",
			"customXmlInsRangeStart", "customXmlInsRangeEnd", "customXmlDelRangeStart", "customXmlDelRangeEnd",
			"customXmlMoveFromRangeStart", "customXmlMoveFromRangeEnd", "customXmlMoveToRangeStart", "customXmlMoveToRangeEnd",
			"permStart", "permEnd",
			"proofErr"));

	/**
	 * The wrappers which show nothing of their own, besides a content control and its w:sdtContent: what they hold
	 * counts, they don't.
	 */
	static boolean isLookedThrough(String namespace, String localName) {
		if (W.equals(namespace)) return "customXml".equals(localName);
		if (MC.equals(namespace)) {
			return "AlternateContent".equals(localName) || "Choice".equals(localName) || "Fallback".equals(localName);
		}
		return false;
	}

	/**
	 * The key for an instance known by its w:id: the id as a number's digits, however it is written.
	 *
	 * @return null for no id
	 */
	static Object idKey(String id) {
		if (id == null) return null;
		id = id.trim();
		if (id.isEmpty()) return null;
		try {
			return new java.math.BigInteger(id).toString();
		} catch (NumberFormatException e) {
			return id;
		}
	}

	/** What the map holds for a key which more than one instance has, with different positions */
	private static final int[] AMBIGUOUS = new int[0];

	// ---- the rule

	/**
	 * Applies the rule to a document's elements, given in document order: {@link #startElement} and
	 * {@link #endElement} for each.
	 */
	static final class Scanner {

		private static final class Sdt {
			final int parent;
			String tag;
			Object key;
			boolean classified;
			boolean instance;
			boolean placeholder;
			boolean open; // among openInstances
			boolean shown;
			Sdt(int parent) {
				this.parent = parent;
			}
		}

		private static final class Element {
			final int number;
			Sdt sdt; // this element is a w:sdt
			Sdt sdtPrOf; // this element is that control's w:sdtPr
			boolean skip; // nothing in or under this element counts
			Element(int number) {
				this.number = number;
			}
		}

		private final ArrayDeque<Element> open = new ArrayDeque<Element>();
		private final ArrayDeque<Sdt> openInstances = new ArrayDeque<Sdt>();
		/** The instances, by their parent element and tag, in document order */
		private final Map<String, List<Sdt>> groups = new LinkedHashMap<String, List<Sdt>>();
		private int next = 0;

		/**
		 * @param val the element's w:val, wanted for a w:tag and a w:id (it may be given, or null, for any other)
		 */
		void startElement(String namespace, String localName, String val) {

			Element parent = open.peek();
			Element e = new Element(next++);
			boolean isW = W.equals(namespace);

			if (parent != null && parent.skip) {
				e.skip = true;

			} else if (isW && "sdt".equals(localName)) {
				e.sdt = new Sdt(parent == null ? -1 : parent.number);

			} else if (parent != null && parent.sdt != null && isW && "sdtPr".equals(localName)) {
				e.sdtPrOf = parent.sdt;

			} else if (parent != null && parent.sdt != null && isW && "sdtContent".equals(localName)) {
				Sdt sdt = parent.sdt;
				classify(sdt);
				if (sdt.placeholder) {
					e.skip = true;
				} else if (sdt.instance && !sdt.open) {
					sdt.open = true;
					openInstances.push(sdt);
				}

			} else if (parent != null && parent.sdt != null && isW) {
				e.skip = true; // w:sdtEndPr

			} else if (parent != null && parent.sdtPrOf != null) {
				if (isW && "tag".equals(localName) && parent.sdtPrOf.tag == null) {
					parent.sdtPrOf.tag = val;
				} else if (isW && "id".equals(localName) && parent.sdtPrOf.key == null) {
					parent.sdtPrOf.key = idKey(val);
				}
				e.skip = true;

			} else if (isW && "customXmlPr".equals(localName)) {
				e.skip = true;

			} else if (isLookedThrough(namespace, localName)) {
				// what it holds counts

			} else if (isW && MARKS.contains(localName)) {
				e.skip = true;

			} else {
				// something to show
				Sdt instance = openInstances.peek();
				if (instance != null) instance.shown = true;
			}
			open.push(e);
		}

		/** For a feeder which knows the control just started by something other than its w:id */
		void sdtKey(Object key) {
			open.peek().sdt.key = key;
		}

		void endElement() {
			Element e = open.pop();
			Sdt sdt = e.sdt;
			if (sdt == null) return;
			classify(sdt); // one with no w:sdtContent
			if (!sdt.instance) return;
			if (sdt.open) openInstances.pop();
			if (sdt.shown) {
				Sdt outer = openInstances.peek();
				if (outer != null) outer.shown = true;
			}
			String group = sdt.parent + "\u0000" + sdt.tag;
			List<Sdt> instances = groups.get(group);
			if (instances == null) {
				instances = new ArrayList<Sdt>();
				groups.put(group, instances);
			}
			instances.add(sdt);
		}

		private static void classify(Sdt sdt) {
			if (sdt.classified) return;
			sdt.classified = true;
			if (sdt.tag == null) return;
			HashMap<String, String> map = QueryString.parseQueryString(sdt.tag, true);
			sdt.placeholder = map.containsKey(OpenDoPEHandler.BINDING_RESULT_CONDITION_FALSE)
					|| map.containsKey(OpenDoPEHandler.BINDING_RESULT_RPTD_ZERO);
			sdt.instance = !sdt.placeholder && map.containsKey(OpenDoPEHandler.BINDING_RESULT_RPTD);
		}

		/**
		 * Each instance's {position, last} by its key: position 0 where it isn't shown.  An instance with no key
		 * isn't there, and a key which instances with different results share is not answered for
		 * ({@link RepeatInstancePositions#get}).
		 */
		Map<Object, int[]> result() {
			Map<Object, int[]> result = new HashMap<Object, int[]>();
			int unkeyed = 0;
			int ambiguous = 0;
			for (List<Sdt> instances : groups.values()) {
				int last = 0;
				for (Sdt sdt : instances) {
					if (sdt.shown) last++;
				}
				int position = 0;
				for (Sdt sdt : instances) {
					int[] value = new int[] { sdt.shown ? ++position : 0, last };
					if (sdt.key == null) {
						unkeyed++;
						continue;
					}
					int[] existing = result.put(sdt.key, value);
					if (existing != null && !Arrays.equals(existing, value)) {
						result.put(sdt.key, AMBIGUOUS);
						ambiguous++;
					}
				}
			}
			if (unkeyed > 0 || ambiguous > 0) {
				log.warn(unkeyed + " repeat instance(s) with no w:id, and " + ambiguous + " sharing a w:id with another:"
						+ " an od:RptPosCon in one of them is kept whatever its position");
			}
			return result;
		}
	}

	// ---- the feeders

	/** From a part's XML, read to its end; the instances are known by their w:id (as a String) */
	static Map<Object, int[]> scan(XMLStreamReader xmlr) throws XMLStreamException {
		Scanner scanner = new Scanner();
		while (xmlr.hasNext()) {
			int event = xmlr.next();
			if (event == XMLStreamConstants.START_ELEMENT) {
				String localName = xmlr.getLocalName();
				scanner.startElement(xmlr.getNamespaceURI(), localName,
						"tag".equals(localName) || "id".equals(localName) ? xmlr.getAttributeValue(W, "val") : null);
			} else if (event == XMLStreamConstants.END_ELEMENT) {
				scanner.endElement();
			}
		}
		return scanner.result();
	}

	/** From a DOM tree; the instances are known by their w:id (as a String) */
	static Map<Object, int[]> scan(org.w3c.dom.Node root) {
		Scanner scanner = new Scanner();
		feed(scanner, root);
		return scanner.result();
	}

	private static void feed(Scanner scanner, org.w3c.dom.Node node) {
		boolean element = node.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE;
		if (element) {
			String localName = node.getLocalName();
			String val = null;
			if ("tag".equals(localName) || "id".equals(localName)) {
				org.w3c.dom.Attr attr = ((org.w3c.dom.Element) node).getAttributeNodeNS(W, "val");
				if (attr != null) val = attr.getValue();
			}
			scanner.startElement(node.getNamespaceURI(), localName, val);
		}
		for (org.w3c.dom.Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
			short type = child.getNodeType();
			if (type == org.w3c.dom.Node.ELEMENT_NODE) feed(scanner, child);
		}
		if (element) scanner.endElement();
	}

	/**
	 * From a JAXB tree (a part's content, or a piece of it); the instances are known by their objects, so a w:id
	 * missing or not unique doesn't matter.
	 */
	static Map<Object, int[]> scanJaxb(Object root) {
		Scanner scanner = new Scanner();
		feedJaxb(scanner, root);
		return scanner.result();
	}

	private static void feedJaxb(Scanner scanner, Object wrapped) {

		Object o = XmlUtils.unwrap(wrapped);
		if (o == null) return;

		if (o instanceof SdtElement) {
			SdtElement sdt = (SdtElement) o;
			scanner.startElement(W, "sdt", null);
			scanner.sdtKey(sdt);
			SdtPr sdtPr = sdt.getSdtPr();
			if (sdtPr != null) {
				scanner.startElement(W, "sdtPr", null);
				if (sdtPr.getTag() != null) {
					scanner.startElement(W, "tag", sdtPr.getTag().getVal());
					scanner.endElement();
				}
				scanner.endElement();
			}
			if (sdt.getSdtContent() != null) {
				scanner.startElement(W, "sdtContent", null);
				for (Object child : sdt.getSdtContent().getContent()) {
					feedJaxb(scanner, child);
				}
				scanner.endElement();
			}
			scanner.endElement();
			return;
		}

		if (o instanceof org.w3c.dom.Node) {
			// content JAXB kept as DOM
			feed(scanner, (org.w3c.dom.Node) o);
			return;
		}

		String[] name = nameOf(wrapped, o);
		scanner.startElement(name[0], name[1], null);
		// CR-021: ALL - an instance in any branch is found
		List<Object> children = TraversalUtil.getChildrenImpl(o, McMode.ALL);
		if (children != null) {
			for (Object child : children) {
				feedJaxb(scanner, child);
			}
		}
		scanner.endElement();
	}

	private static final ConcurrentHashMap<Class<?>, String[]> NAMES = new ConcurrentHashMap<Class<?>, String[]>();

	/** The element's namespace and local name, as far as the rule needs them: an object it can't name counts */
	private static String[] nameOf(Object wrapped, Object o) {

		if (wrapped instanceof JAXBElement) {
			QName name = ((JAXBElement<?>) wrapped).getName();
			return new String[] { name.getNamespaceURI(), name.getLocalPart() };
		}
		if (o instanceof AlternateContent.Choice) return new String[] { MC, "Choice" };
		if (o instanceof AlternateContent.Fallback) return new String[] { MC, "Fallback" };

		Class<?> clazz = o.getClass();
		String[] name = NAMES.get(clazz);
		if (name == null) {
			XmlRootElement root = clazz.getAnnotation(XmlRootElement.class);
			if (root == null) {
				name = new String[] { "", clazz.getName() };
			} else {
				String namespace = root.namespace();
				if ("##default".equals(namespace)) {
					XmlSchema schema = clazz.getPackage() == null ? null : clazz.getPackage().getAnnotation(XmlSchema.class);
					namespace = schema == null ? "" : schema.namespace();
				}
				name = new String[] { namespace, root.name() };
			}
			NAMES.put(clazz, name);
		}
		return name;
	}

	// ---- for a binding implementation

	private Callable<Map<Object, int[]>> scan;
	private Map<Object, int[]> positions;

	/** The matching positions of an expression in a repeat of some size, kept for the part */
	final Map<String, BitSet> conditionCache = new HashMap<String, BitSet>();

	/**
	 * @param scan gives the part's positions; called once, when a position is first asked for, so a part with no
	 *     position condition costs nothing
	 */
	RepeatInstancePositions(Callable<Map<Object, int[]>> scan) {
		this.scan = scan;
	}

	/**
	 * @return this instance's {position, last}, its position 0 where it isn't shown; null where that isn't known
	 *     (the key is null, no instance has it, or instances which differ share it)
	 */
	int[] get(Object key) {
		if (positions == null) {
			try {
				positions = scan.call();
			} catch (Exception e) {
				log.error("Couldn't work out the repeat instances' positions; each od:RptPosCon is kept", e);
				positions = new HashMap<Object, int[]>();
			}
			scan = null;
		}
		if (key == null) return null;
		int[] result = positions.get(key);
		return result == AMBIGUOUS ? null : result;
	}
}
