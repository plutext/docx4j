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
package org.docx4j.jaxb;

import java.util.ArrayList;
import java.util.List;

import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.util.StreamReaderDelegate;

import org.w3c.dom.Attr;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/**
 * {@code xsi:nil}, hidden from JAXB as a part is read, on every element: Word ignores the attribute wherever it is
 * (CR-089 phase 9; Word rounds xsinil-w1 and cr089-nil1, CR-089's U19 and U20: {@code w:t}, {@code w:p}, {@code w:r},
 * a block {@code w:sdt}, {@code w:tbl}, {@code w:tr}, {@code w:tc}, a style, a comment and the {@code w:hdr} root, each
 * holding content and marked nil, drawn and saved as without the mark).  JAXB honours it where docx4j's model is a
 * {@code JAXBElement} ({@code w:t}, {@code w:tbl}, {@code w:tc}, a comment, a style), so that until 17.3.8 that
 * element's content was lost at load, an empty {@code <w:t xsi:nil="true"/>} (Apache POI's) was a text of null that
 * the PDF output left out with its paragraph (round 6's AR), and a nil {@code w:tbl} or style lost the whole PDF; a
 * docx4j save wrote {@code <w:t xsi:nil="true"/>} for the text it lost.  Now each reads as Word reads it, and a save
 * writes no {@code xsi:nil}.
 *
 * <p>Two ways in: a part's StAX reader ({@link #hide}, in {@code JaxbXmlPart.inputStreamToXSR}, which serves the
 * direct unmarshal and the mc preprocessor's), and a DOM about to be bound ({@link #strip}: the binder's, and a
 * caller's element, put back after with {@link #restore}).</p>
 *
 * @since 17.3.8
 */
public final class XsiNil {

	/** The XML Schema instance namespace */
	public static final String XSI_NS = "http://www.w3.org/2001/XMLSchema-instance";

	private XsiNil() {}

	private static boolean isNil(String namespace, String localName) {
		return "nil".equals(localName) && XSI_NS.equals(namespace);
	}

	// --- StAX -------------------------------------------------------------------------------------

	/** The reader with every {@code xsi:nil} attribute hidden; other attributes, and everything else, passed through. */
	public static XMLStreamReader hide(XMLStreamReader reader) {
		return reader instanceof Hider ? reader : new Hider(reader);
	}

	private static final class Hider extends StreamReaderDelegate {

		/** At the current start tag: the parent's indices of the attributes shown, or null where none is hidden */
		private int[] shown;
		/** Whether {@link #shown} has been worked out for the current event */
		private boolean known;

		Hider(XMLStreamReader reader) {
			super(reader);
		}

		@Override
		public int next() throws XMLStreamException {
			known = false;
			shown = null;
			return super.next();
		}

		@Override
		public int nextTag() throws XMLStreamException {
			known = false;
			shown = null;
			return super.nextTag();
		}

		/** The parent's index of the i-th attribute shown */
		private int index(int i) {
			compute();
			return shown == null ? i : shown[i];
		}

		/** Works out, once a start tag, which of the parent's attributes are shown */
		private void compute() {
			if (!known) {
				XMLStreamReader r = getParent();
				int n = r.getAttributeCount();
				int[] idx = null;
				int k = 0;
				for (int j = 0; j < n; j++) {
					if (isNil(r.getAttributeNamespace(j), r.getAttributeLocalName(j))) {
						if (idx == null) {
							idx = new int[n];
							for (int m = 0; m < j; m++) idx[m] = m;
							k = j;
						}
					} else if (idx != null) {
						idx[k++] = j;
					}
				}
				shown = idx == null ? null : java.util.Arrays.copyOf(idx, k);
				known = true;
			}
		}

		@Override
		public int getAttributeCount() {
			compute();
			return shown == null ? super.getAttributeCount() : shown.length;
		}

		@Override
		public QName getAttributeName(int i) {
			return super.getAttributeName(index(i));
		}

		@Override
		public String getAttributeNamespace(int i) {
			return super.getAttributeNamespace(index(i));
		}

		@Override
		public String getAttributeLocalName(int i) {
			return super.getAttributeLocalName(index(i));
		}

		@Override
		public String getAttributePrefix(int i) {
			return super.getAttributePrefix(index(i));
		}

		@Override
		public String getAttributeType(int i) {
			return super.getAttributeType(index(i));
		}

		@Override
		public String getAttributeValue(int i) {
			return super.getAttributeValue(index(i));
		}

		@Override
		public boolean isAttributeSpecified(int i) {
			return super.isAttributeSpecified(index(i));
		}

		@Override
		public String getAttributeValue(String namespaceURI, String localName) {
			return isNil(namespaceURI, localName) ? null : super.getAttributeValue(namespaceURI, localName);
		}
	}

	// --- DOM --------------------------------------------------------------------------------------

	/** An {@code xsi:nil} taken off its element, to be put back ({@link #restore}) */
	public static final class Removed {
		final Element owner;
		final Attr attr;

		Removed(Element owner, Attr attr) {
			this.owner = owner;
			this.attr = attr;
		}
	}

	/**
	 * Removes every {@code xsi:nil} attribute from the node and the elements under it.
	 *
	 * @return what was removed, for {@link #restore} where the DOM is a caller's (empty where there was none)
	 */
	public static List<Removed> strip(Node node) {
		List<Removed> removed = new ArrayList<Removed>();
		if (node == null) return removed;
		// in document order, without recursion
		Node n = node;
		while (n != null) {
			if (n.getNodeType() == Node.ELEMENT_NODE) {
				Element e = (Element) n;
				NamedNodeMap attrs = e.getAttributes();
				for (int i = attrs.getLength() - 1; i >= 0; i--) {
					Attr a = (Attr) attrs.item(i);
					if (isNil(a.getNamespaceURI(), a.getLocalName())) {
						e.removeAttributeNode(a);
						removed.add(new Removed(e, a));
					}
				}
			}
			if (n.getFirstChild() != null) {
				n = n.getFirstChild();
				continue;
			}
			while (n != null && n != node && n.getNextSibling() == null) n = n.getParentNode();
			n = (n == null || n == node) ? null : n.getNextSibling();
		}
		return removed;
	}

	/** Puts back what {@link #strip} removed */
	public static void restore(List<Removed> removed) {
		if (removed == null) return;
		for (Removed r : removed) r.owner.setAttributeNodeNS(r.attr);
	}
}
