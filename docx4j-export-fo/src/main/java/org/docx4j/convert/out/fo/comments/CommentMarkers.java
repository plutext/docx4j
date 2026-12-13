/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo.comments;

import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.convert.out.common.RendererHints;
import org.docx4j.convert.out.fo.FopCapabilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.traversal.NodeIterator;

/**
 * The anchors of comment balloons in the FO (docx4j CR-100 &#xa7;4, phase 2b; fork fop/CR-082 &#xa7;3.3, drop 2): for each
 * comment the main story references, three markers where Word's {@code w:commentRangeStart}, {@code
 * w:commentRangeEnd} and {@code w:commentReference} sit, each an empty
 * {@code <fo:wrapper id="..." docx4j:anchor="true"/>}, whose page and line the renderer reports while rendering
 * (capability {@code anchor-positions}).
 *
 * <ul>
 * <li><b>Written only</b> where balloons are drawn ({@link CommentMarkup}: asked, the markup view, a referenced
 * comment, the page transform) and the renderer reports anchors; otherwise nothing, and the FO is as before.</li>
 * <li><b>One rule for both routes:</b> the visitor calls {@link #marker}, the XSLT {@link #markerId}.</li>
 * <li><b>At run boundaries only</b>, where Word's elements sit, so a marker cuts no text that isn't already cut
 * (fop/CR-082 &#xa7;3.3, the review's M7).</li>
 * <li><b>Not in a note, a text box or a field's instruction</b>, nor for a comment the main story doesn't reference:
 * Word draws no balloon for those (CR-100 &#xa7;3.5).</li>
 * <li><b>Not where FO allows no inline</b> (between a table's rows): the range's end then falls back to the
 * reference.</li>
 * <li><b>An end or reference marker after the white space that ends its paragraph</b> is moved before it by
 * {@link #finish}, once the FO is written: written after it, the space would be drawn and the marker could land on
 * the next line (the review's S4, measured by the fork).</li>
 * </ul>
 *
 * @since 17.3.9
 */
public final class CommentMarkers {

	private static final Logger log = LoggerFactory.getLogger(CommentMarkers.class);

	static final String FO_NS = "http://www.w3.org/1999/XSL/Format";
	static final String WORD_LAYOUT_NS = org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer.WORD_LAYOUT_NAMESPACE;

	/** The markers' ids: {@code docx4j-comment-<id>-start}, {@code -end}, {@code -ref}. */
	public static final String ID_PREFIX = "docx4j-comment-";

	public static String startId(int id) {
		return ID_PREFIX + id + "-start";
	}

	public static String endId(int id) {
		return ID_PREFIX + id + "-end";
	}

	public static String refId(int id) {
		return ID_PREFIX + id + "-ref";
	}

	/**
	 * A dead range's tint end ({@code -tint}): where a range ending straight after a table would have ended, the end of
	 * the table's last block. Word's balloon stands on the range's start, but its "[" is drawn and its tint runs from the
	 * start to the table's end (gold-n5's cell-to-body, cell-to-next-first, before-to-body-after-table; CR-100 phase 3).
	 * Not an anchor: nothing is placed by it.
	 */
	public static String tintEndId(int id) {
		return ID_PREFIX + id + "-tint";
	}

	private CommentMarkers() {
	}

	/** Per conversion: the referenced comments that get markers, or an empty set where none are written. */
	private static final Map<AbstractWmlConversionContext, Set<Integer>> ACTIVE = new WeakHashMap<>();

	/** The comments that get markers in this conversion; empty where markers aren't written. */
	static Set<Integer> markedComments(AbstractWmlConversionContext context) {
		synchronized (ACTIVE) {
			Set<Integer> ids = ACTIVE.get(context);
			if (ids == null) {
				ids = Collections.emptySet();
				try {
					if (CommentMarkup.applies(context)
							&& RendererHints.has(FopCapabilities.Capability.PAGE_PAINT_TRANSFORM.key())
							&& RendererHints.has(FopCapabilities.Capability.ANCHOR_POSITIONS.key())) {
						ids = new HashSet<>(CommentMarkup.references(context.getWmlPackage()));
					}
				} catch (RuntimeException e) {
					log.warn("Comment anchors left out: " + e.getMessage());
				}
				ACTIVE.put(context, ids);
			}
			return ids;
		}
	}

	/** Whether this conversion writes comment markers. */
	public static boolean active(AbstractWmlConversionContext context) {
		return !markedComments(context).isEmpty();
	}

	/** Whether a marker may be written for this element: comment markers are, or it is a tracked change's
	 *  ({@link ChangeBars}).  @since 17.3.9 */
	public static boolean marks(AbstractWmlConversionContext context, Object o) {
		return ChangeBars.isMarker(o) || active(context);
	}

	/** A comment's marker or a tracked change's. */
	private static boolean isMarkerId(String id) {
		return id.startsWith(ID_PREFIX) || ChangeBars.isMarkerId(id);
	}

	/**
	 * The marker for a {@code w:commentRangeStart}, {@code w:commentRangeEnd} or {@code w:commentReference} (the JAXB
	 * object), or null where none is written: inactive, outside the main story, a comment not referenced there, or
	 * its id already used.
	 */
	public static Element marker(AbstractWmlConversionContext context, Document doc, Object o) {
		String kind;
		BigInteger id;
		if (o instanceof org.docx4j.wml.CommentRangeStart) {
			kind = "start";
			id = ((org.docx4j.wml.CommentRangeStart) o).getId();
		} else if (o instanceof org.docx4j.wml.CommentRangeEnd) {
			kind = "end";
			id = ((org.docx4j.wml.CommentRangeEnd) o).getId();
		} else if (o instanceof org.docx4j.wml.R.CommentReference) {
			kind = "ref";
			id = ((org.docx4j.wml.R.CommentReference) o).getId();
		} else if (ChangeBars.isMarker(o)) {
			// a tracked change's marker, for its bar (CR-100 phase 7): a w:bookmarkEnd of an id no bookmark has
			String markerId = ChangeBars.claim(context, ((org.docx4j.wml.CTMarkupRange) o).getId().intValue());
			return markerId == null ? null : wrapper(doc, markerId);
		} else {
			return null;
		}
		return marker(context, doc, kind, id == null ? -1 : id.intValue());
	}

	/** The marker's id where one is written here, claimed for it; null where none is. Both routes go through it. */
	private static String claim(AbstractWmlConversionContext context, String kind, int id) {
		if (id < 0 || !markedComments(context).contains(id)) return null;
		if (context.isInNote() || context.isInTextBox() || context.isInComplexFieldDefinition()) return null;
		String markerId = ID_PREFIX + id + "-" + kind;
		if (!context.claimId(markerId)) return null; // a second start or end for one comment: the first counts
		return markerId;
	}

	private static Element marker(AbstractWmlConversionContext context, Document doc, String kind, int id) {
		String markerId = claim(context, kind, id);
		if (markerId == null) return null;
		return wrapper(doc, markerId);
	}

	private static Element wrapper(Document doc, String markerId) {
		Element w = doc.createElementNS(FO_NS, "fo:wrapper");
		w.setAttribute("id", markerId);
		w.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:docx4j", WORD_LAYOUT_NS);
		w.setAttributeNS(WORD_LAYOUT_NS, "docx4j:anchor", "true");
		return w;
	}

	/**
	 * Whether the WordprocessingML element sits where a marker can go: not directly in a {@code w:tbl} or {@code w:tr},
	 * among the table's rows (the XSLT's template asks the same of the source). There the visitor's current parent is
	 * the table writer's own fragment, which a marker among the rows throws out (measured: the next row's content was
	 * lost).
	 */
	public static boolean inFlow(Object o) {
		Object parent = o instanceof org.jvnet.jaxb.lang.Child ? ((org.jvnet.jaxb.lang.Child) o).getParent() : null;
		return !(parent instanceof org.docx4j.wml.Tbl || parent instanceof org.docx4j.wml.Tr);
	}

	/**
	 * The {@code w:commentRangeEnd} elements between this paragraph's cell and the next cell of its row, where the
	 * paragraph is its cell's last block; otherwise none. Word ends such a range on that paragraph's last line (gold-n5's
	 * before-to-cell-level), so the visitor writes their markers at the end of the paragraph (the XSLT's {@code w:p}
	 * template the same), as no marker can stand between cells.
	 */
	public static List<Object> endsAfterCell(org.docx4j.wml.P p) {
		Object tc = p.getParent();
		if (!(tc instanceof org.docx4j.wml.Tc)) return Collections.emptyList();
		List<Object> cell = ((org.docx4j.wml.Tc) tc).getContent();
		for (int i = cell.size() - 1; i >= 0; i--) {
			Object u = org.docx4j.XmlUtils.unwrap(cell.get(i));
			if (u instanceof org.docx4j.wml.P || u instanceof org.docx4j.wml.Tbl || u instanceof org.docx4j.wml.SdtBlock) {
				if (u != p) return Collections.emptyList();
				break;
			}
		}
		Object tr = ((org.docx4j.wml.Tc) tc).getParent();
		if (!(tr instanceof org.docx4j.wml.Tr)) return Collections.emptyList();
		List<Object> ends = new ArrayList<>();
		boolean after = false;
		for (Object o : ((org.docx4j.wml.Tr) tr).getContent()) {
			Object u = org.docx4j.XmlUtils.unwrap(o);
			if (u == tc) {
				after = true;
			} else if (after) {
				if (u instanceof org.docx4j.wml.Tc) break;
				if (u instanceof org.docx4j.wml.CommentRangeEnd) ends.add(u);
			}
		}
		return ends;
	}

	/** Whether an fo element of this local name can hold a marker among its children (not a table's or a list's
	 *  structure, which take rows, cells or items only). */
	public static boolean canHold(Node parent) {
		if (parent == null || !(parent instanceof Element)) return true;
		if (!FO_NS.equals(parent.getNamespaceURI())) return true;
		switch (parent.getLocalName()) {
		case "table": case "table-body": case "table-header": case "table-footer": case "table-row":
		case "list-block": case "list-item": case "table-and-caption":
			return false;
		default:
			return true;
		}
	}

	/**
	 * The XSLT route's call for {@code w:commentRangeStart}, {@code w:commentRangeEnd} and {@code w:commentReference}:
	 * the id of the marker to write there, claimed, or the empty string where none is written. The stylesheet writes
	 * the {@code fo:wrapper} itself, declaring the word-layout namespace on it (a node copied in from Java loses its
	 * namespace declaration there). Xalan hands the context node as its node iterator, typed Object.
	 */
	public static String markerId(AbstractWmlConversionContext context, Object nodes) {
		Node n = nodes instanceof NodeIterator ? ((NodeIterator) nodes).nextNode() : nodes instanceof Node ? (Node) nodes : null;
		if (!(n instanceof Element)) return "";
		String local = n.getLocalName();
		String kind = "commentRangeStart".equals(local) ? "start" : "commentRangeEnd".equals(local) ? "end"
				: "commentReference".equals(local) ? "ref" : null;
		String idAttr = ((Element) n).getAttributeNS("http://schemas.openxmlformats.org/wordprocessingml/2006/main", "id");
		if ("bookmarkEnd".equals(local)) {
			// a tracked change's marker (CR-100 phase 7); any other bookmark's end writes nothing
			try {
				String id = ChangeBars.claim(context, Integer.parseInt(idAttr.trim()));
				return id == null ? "" : id;
			} catch (NumberFormatException e) {
				return "";
			}
		}
		if (kind == null) return "";
		try {
			String id = claim(context, kind, Integer.parseInt(idAttr.trim()));
			return id == null ? "" : id;
		} catch (NumberFormatException e) {
			return "";
		}
	}

	/**
	 * Once the FO is written, before anything parses it: the word-layout prefix bound on the root, no marker left among
	 * blocks ({@link #leaveNoneAmongBlocks}), and each end or reference marker which only white space (and other
	 * markers) separates from its block's end moved before that white space. Returns the FO unchanged where this
	 * conversion wrote no markers.
	 */
	public static String finish(String fo, AbstractWmlConversionContext context) {
		if ((!active(context) || fo.indexOf(ID_PREFIX) < 0) && fo.indexOf(ChangeBars.ID_PREFIX) < 0) return fo;
		fo = bindWordLayoutPrefix(fo);
		try {
			// as WordLayoutFixups reads and writes the FO
			Document doc = org.docx4j.XmlUtils.getNewDocumentBuilder().parse(new org.xml.sax.InputSource(new StringReader(fo)));
			int changed = leaveNoneAmongBlocks(doc);
			changed += moveEndsFirstInTheirParagraph(doc);
			changed += moveBeforeTrailingSpace(doc);
			if (changed == 0) return fo;
			javax.xml.transform.Transformer t = org.docx4j.XmlUtils.getTransformerFactory().newTransformer();
			t.setOutputProperty(javax.xml.transform.OutputKeys.INDENT, "no");
			t.setOutputProperty(javax.xml.transform.OutputKeys.ENCODING, "UTF-8");
			StringWriter out = new StringWriter(fo.length() + 256);
			t.transform(new javax.xml.transform.dom.DOMSource(doc), new javax.xml.transform.stream.StreamResult(out));
			return out.toString();
		} catch (Exception e) {
			log.warn("Comment anchors not moved before trailing white space: " + e.getMessage());
			return fo;
		}
	}

	/**
	 * Declares the word-layout namespace on the FO's root where it isn't, so that every marker's {@code docx4j:anchor}
	 * is bound. On the XSLT route a marker reaches the FO through the Java functions that copy a run's or a
	 * paragraph's results in ({@code XmlUtils.treeCopy}), which keep a namespaced attribute but leave its declaration
	 * behind. Called only where markers were written, so other FO is untouched. Package visible for its test.
	 */
	static String bindWordLayoutPrefix(String fo) {
		int root = fo.indexOf("<fo:root");
		if (root < 0) root = fo.indexOf("<root");
		if (root < 0) return fo;
		int end = fo.indexOf('>', root);
		if (end < 0) return fo;
		String tag = fo.substring(root, end);
		if (tag.contains("xmlns:docx4j=")) return fo;
		int at = tag.endsWith("/") ? end - 1 : end;
		return fo.substring(0, at) + " xmlns:docx4j=\"" + WORD_LAYOUT_NS + "\"" + fo.substring(at);
	}

	/** Elements which lay blocks out, not lines: a marker directly in one stands among blocks. */
	private static final Set<String> BLOCK_CONTAINERS = new HashSet<>(java.util.Arrays.asList("flow", "static-content",
			"table-cell", "block-container", "list-item-body", "list-item-label", "float", "footnote-body"));

	/** Block-level FO elements: a marker beside one, even inside an fo:block, stands among blocks. */
	private static final Set<String> BLOCK_LEVEL = new HashSet<>(java.util.Arrays.asList("block", "block-container",
			"table", "table-and-caption", "list-block"));

	/**
	 * Leaves no marker standing among blocks, where FOP makes it a zero-height block: measured on the fork's drop 2
	 * (x685), one between a list paragraph and a keep-with-next heading moved the heading's line 9.6pt.
	 * <ul>
	 * <li>A start goes to the start of the next block's first line, where Word's tint begins, or is removed where no
	 * block follows.</li>
	 * <li>An end goes to the end of the paragraph before it, where Word ends the range: its tint reaches that
	 * paragraph's mark, and the balloon and its connector stand on that paragraph's last line (gold-n3's dead-body,
	 * gold-n6's body-control, gold-n5's table body-control). After a table it becomes the range's tint end
	 * ({@link #deadEnd}): Word's balloon then stands on the range's start (gold-n5's cell-to-body); with no paragraph
	 * before it, it is removed.</li>
	 * <li>A reference is removed.</li>
	 * </ul>
	 * Returns how many it moved or removed. Package visible for its test.
	 */
	static int leaveNoneAmongBlocks(Document doc) {
		List<Element> markers = new ArrayList<>();
		org.w3c.dom.NodeList ws = doc.getElementsByTagNameNS(FO_NS, "wrapper");
		for (int i = 0; i < ws.getLength(); i++) {
			Element w = (Element) ws.item(i);
			if (isMarkerId(w.getAttribute("id")) && amongBlocks(w)) markers.add(w);
		}
		for (Element w : markers) {
			Node parent = w.getParentNode();
			if (w.getAttribute("id").endsWith("-start")) {
				Element target = firstLineBlock(nextBlockLevel(w));
				if (target != null) {
					parent.removeChild(w);
					target.insertBefore(w, target.getFirstChild());
					continue;
				}
			} else if (w.getAttribute("id").endsWith("-end")) {
				Element previous = previousBlockLevel(w);
				Element target = lastLineBlock(previous);
				if (target != null) {
					parent.removeChild(w);
					target.appendChild(w);
					continue;
				}
				if (endsWithTable(previous) && w.getAttribute("id").startsWith(ID_PREFIX)) {
					deadEnd(w, previous);
					continue;
				}
			}
			parent.removeChild(w);
		}
		return markers.size();
	}

	/**
	 * An end marker first in its paragraph (nothing but other markers before it; a run's space is content) goes to the
	 * end of the paragraph before, where Word ends the range (gold-n3's dead-first, reply-dead-parent; the 118's
	 * 66dcec3e49, an empty range opening its paragraph, its end then before its start). In the paragraph after
	 * a table it stays, Word's balloon standing on its own line (gold-n5's corpus-shape, after another comment's
	 * reference), unless only bookmark and range starts come before it: then the range ends straight after the table,
	 * is dead, and the end becomes its tint end ({@link #deadEnd}), its balloon standing on the start (gold-n5's
	 * cell-to-next-after-bookmark; the 118's 1072677c3a, comment 67), as on the Mac (&#xa7;3.7). Returns how many it
	 * moved or removed. Package visible for its test.
	 */
	static int moveEndsFirstInTheirParagraph(Document doc) {
		List<Element> markers = new ArrayList<>();
		org.w3c.dom.NodeList ws = doc.getElementsByTagNameNS(FO_NS, "wrapper");
		for (int i = 0; i < ws.getLength(); i++) {
			Element w = (Element) ws.item(i);
			if (!w.getAttribute("id").startsWith(ID_PREFIX) || !w.getAttribute("id").endsWith("-end")) continue;
			Element block = enclosingBlock(w);
			if (block != null && nothingBefore(block, w)) markers.add(w);
		}
		int moved = 0;
		for (Element w : markers) {
			Element block = enclosingBlock(w);
			Element previous = previousBlockLevel(block);
			Element target = lastLineBlock(previous);
			if (target == null) {
				if (previous != null && endsWithTable(previous) && onlyStartsBefore(block, w)) {
					deadEnd(w, previous);
					moved++;
				}
				continue;
			}
			w.getParentNode().removeChild(w);
			target.appendChild(w);
			moved++;
		}
		return moved;
	}

	/**
	 * A dead range's end marker, straight after a table: no longer an end (the balloon stands on the range's start) but
	 * its tint end ({@link #tintEndId}), at the end of the table's last block; removed where the table holds no block.
	 */
	private static void deadEnd(Element w, Element table) {
		String id = w.getAttribute("id");
		w.getParentNode().removeChild(w);
		org.w3c.dom.NodeList blocks = table == null ? null : table.getElementsByTagNameNS(FO_NS, "block");
		if (blocks == null || blocks.getLength() == 0) return;
		Element last = (Element) blocks.item(blocks.getLength() - 1);
		w.setAttribute("id", id.substring(0, id.length() - "-end".length()) + "-tint");
		w.removeAttributeNS(WORD_LAYOUT_NS, "anchor");
		last.appendChild(w);
	}

	/** The fo:block whose line the marker is on. */
	private static Element enclosingBlock(Element w) {
		for (Node n = w.getParentNode(); n instanceof Element; n = n.getParentNode()) {
			if (FO_NS.equals(n.getNamespaceURI()) && "block".equals(n.getLocalName())) return (Element) n;
			if (BLOCK_CONTAINERS.contains(n.getLocalName())) return null;
		}
		return null;
	}

	/**
	 * Whether a text node is content: any text but white space, or a run's white space (in an fo:inline). A range
	 * holding a single space is live, its end staying in its paragraph (the 118's 64bdd3aded and faa7c6b110,
	 * comment 2: Word's box on that line). White space directly in the block is an empty paragraph's filler.
	 */
	private static boolean isContent(Node t) {
		String v = t.getNodeValue();
		if (v == null || v.isEmpty()) return false;
		if (!v.trim().isEmpty()) return true;
		Node parent = t.getParentNode();
		return parent instanceof Element && "inline".equals(parent.getLocalName());
	}

	/** Whether nothing but comment markers (and an empty paragraph's filler) comes before {@code w} in {@code block}. */
	private static boolean nothingBefore(Element block, Element w) {
		for (Node n = next(block, block); n != null && n != w; n = next(n, block)) {
			if (n.getNodeType() == Node.TEXT_NODE && isContent(n)) return false;
			if (n instanceof Element && FO_NS.equals(n.getNamespaceURI())) {
				String ln = n.getLocalName();
				if (BLOCK_LEVEL.contains(ln)) return false;
				if (!ln.equals("inline") && !ln.equals("wrapper") && !ln.equals("basic-link")) return false;
			}
		}
		return true;
	}

	/** Whether only bookmark starts (an empty inline with an id) and range starts come before {@code w} in its block. */
	private static boolean onlyStartsBefore(Element block, Element w) {
		for (Node n = next(block, block); n != null && n != w; n = next(n, block)) {
			if (n.getNodeType() == Node.TEXT_NODE && isContent(n)) return false;
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			String id = e.getAttribute("id");
			if ("wrapper".equals(e.getLocalName())) {
				if (!id.startsWith(ID_PREFIX) || !id.endsWith("-start")) return false;
			} else if ("inline".equals(e.getLocalName())) {
				if (!id.isEmpty() && e.getTextContent().trim().isEmpty() && !e.hasChildNodes()) continue; // a bookmark
			} else {
				return false;
			}
		}
		return true;
	}

	/** Whether the block-level element ends with a table. */
	private static boolean endsWithTable(Element e) {
		if (e == null) return false;
		String ln = e.getLocalName();
		if ("table".equals(ln) || "table-and-caption".equals(ln)) return true;
		for (Node c = e.getLastChild(); c != null; c = c.getPreviousSibling()) {
			if (c.getNodeType() == Node.TEXT_NODE && !c.getNodeValue().trim().isEmpty()) return false;
			if (c instanceof Element && FO_NS.equals(c.getNamespaceURI())) {
				String cl = c.getLocalName();
				if (BLOCK_LEVEL.contains(cl) || "list-item".equals(cl) || "list-item-body".equals(cl)) {
					return endsWithTable((Element) c);
				}
				return false;
			}
		}
		return false;
	}

	/** The next node in document order within {@code root}. */
	private static Node next(Node n, Node root) {
		if (n.getFirstChild() != null) return n.getFirstChild();
		for (; n != null && n != root; n = n.getParentNode()) {
			if (n.getNextSibling() != null) return n.getNextSibling();
		}
		return null;
	}

	/** The previous block-level sibling of the node, or of its block parents, within its flow or cell; or null. */
	private static Element previousBlockLevel(Node w) {
		for (Node n = w; n != null && !(n instanceof Document); n = n.getParentNode()) {
			for (Node c = n.getPreviousSibling(); c != null; c = c.getPreviousSibling()) {
				if (c instanceof Element && FO_NS.equals(c.getNamespaceURI())
						&& (BLOCK_LEVEL.contains(c.getLocalName()) || "list-item".equals(c.getLocalName()))) {
					return (Element) c;
				}
			}
			Node parent = n.getParentNode();
			if (parent instanceof Element && (BLOCK_CONTAINERS.contains(parent.getLocalName())
					&& !"list-item-body".equals(parent.getLocalName()))) break;
		}
		return null;
	}

	/** The fo:block, at or under this element, whose content ends its last line; null where the element ends with a
	 *  table (a range ending straight after one is dead) or holds no block. */
	private static Element lastLineBlock(Element e) {
		if (e == null || !FO_NS.equals(e.getNamespaceURI())) return null;
		String ln = e.getLocalName();
		if ("table".equals(ln) || "table-and-caption".equals(ln)) return null;
		if ("block".equals(ln)) {
			for (Node c = e.getLastChild(); c != null; c = c.getPreviousSibling()) {
				if (c instanceof Element && FO_NS.equals(c.getNamespaceURI())
						&& (BLOCK_LEVEL.contains(c.getLocalName()) || "list-item".equals(c.getLocalName()))) {
					return lastLineBlock((Element) c);
				}
				if (c.getNodeType() == Node.TEXT_NODE && !c.getNodeValue().trim().isEmpty()) return e;
				if (c instanceof Element) return e; // an inline last
			}
			return e;
		}
		if ("list-item".equals(ln)) {
			for (Node c = e.getLastChild(); c != null; c = c.getPreviousSibling()) {
				if (c instanceof Element && "list-item-body".equals(c.getLocalName())) return lastLineBlock((Element) c);
			}
			return null;
		}
		// a list-block, block-container or list-item-body: its last block-level child
		for (Node c = e.getLastChild(); c != null; c = c.getPreviousSibling()) {
			if (c instanceof Element && FO_NS.equals(c.getNamespaceURI())
					&& (BLOCK_LEVEL.contains(c.getLocalName()) || "list-item".equals(c.getLocalName()))) {
				return lastLineBlock((Element) c);
			}
		}
		return null;
	}

	private static boolean amongBlocks(Element w) {
		Node parent = w.getParentNode();
		if (!(parent instanceof Element) || !FO_NS.equals(parent.getNamespaceURI())) return false;
		if (BLOCK_CONTAINERS.contains(parent.getLocalName())) return true;
		if (!"block".equals(parent.getLocalName())) return false;
		for (Node c = parent.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c instanceof Element && FO_NS.equals(c.getNamespaceURI()) && BLOCK_LEVEL.contains(c.getLocalName())) {
				return true; // a block holding blocks: the marker stands beside them
			}
		}
		return false;
	}

	/** The next block-level sibling of the marker, or of its block-container parents, or null. */
	private static Element nextBlockLevel(Element w) {
		for (Node n = w; n != null && !(n instanceof Document); n = n.getParentNode()) {
			for (Node c = n.getNextSibling(); c != null; c = c.getNextSibling()) {
				if (c instanceof Element && FO_NS.equals(c.getNamespaceURI()) && BLOCK_LEVEL.contains(c.getLocalName())) {
					return (Element) c;
				}
			}
			if (n.getParentNode() instanceof Element && "flow".equals(n.getParentNode().getLocalName())) break;
		}
		return null;
	}

	/** The fo:block, at or under this element, whose content starts its first line: descending through blocks that
	 *  hold only blocks, tables and lists to the first that holds text or inlines. */
	private static Element firstLineBlock(Element e) {
		if (e == null) return null;
		if ("block".equals(e.getLocalName())) {
			for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (c instanceof Element && FO_NS.equals(c.getNamespaceURI()) && BLOCK_LEVEL.contains(c.getLocalName())) {
					return firstLineBlock((Element) c);
				}
				if (c.getNodeType() == Node.TEXT_NODE && !c.getNodeValue().trim().isEmpty()) return e;
				if (c instanceof Element) return e; // an inline first
			}
			return e;
		}
		org.w3c.dom.NodeList blocks = e.getElementsByTagNameNS(FO_NS, "block");
		return blocks.getLength() == 0 ? null : firstLineBlock((Element) blocks.item(0));
	}

	/** Moves the markers in each block; returns how many moved.  Package visible for its test. */
	static int moveBeforeTrailingSpace(Document doc) {
		int moved = 0;
		org.w3c.dom.NodeList blocks = doc.getElementsByTagNameNS(FO_NS, "block");
		List<Element> all = new ArrayList<>();
		for (int i = 0; i < blocks.getLength(); i++) all.add((Element) blocks.item(i));
		for (Element block : all) moved += moveInBlock(block);
		return moved;
	}

	/** In one block: the trailing markers (end and reference) past the last non-blank character go before its blank
	 *  tail. */
	private static int moveInBlock(Element block) {
		// the block's leaves in document order, not descending into nested blocks (their own turn)
		List<Node> leaves = new ArrayList<>();
		collect(block, leaves);
		// from the end: markers and blank text only, until the first non-blank character
		List<Element> trailing = new ArrayList<>();
		Node lastInk = null;
		int inkOffset = -1;
		boolean blankSeen = false;
		for (int i = leaves.size() - 1; i >= 0; i--) {
			Node n = leaves.get(i);
			if (n instanceof Element) {
				Element e = (Element) n;
				String id = e.getAttribute("id");
				if (isMarkerId(id) && (id.endsWith("-end") || id.endsWith("-ref"))) {
					trailing.add(0, e);
					continue;
				}
				if (isMarkerId(id)) continue; // a start marker: neither ink nor moved
				return 0; // something else (a graphic, a leader, a page number): leave the line as it is
			}
			String text = n.getNodeValue();
			int k = text.length() - 1;
			while (k >= 0 && isBlank(text.charAt(k))) k--;
			if (k < 0) {
				if (!text.isEmpty()) blankSeen = true;
				continue;
			}
			if (k < text.length() - 1) blankSeen = true;
			lastInk = n;
			inkOffset = k + 1;
			break;
		}
		if (trailing.isEmpty() || !blankSeen || lastInk == null) return 0;
		// split the ink's text node after its last non-blank character, and put the markers there in their order
		Node after = lastInk;
		String text = lastInk.getNodeValue();
		if (inkOffset < text.length()) {
			lastInk.setNodeValue(text.substring(0, inkOffset));
			Node tail = lastInk.getOwnerDocument().createTextNode(text.substring(inkOffset));
			lastInk.getParentNode().insertBefore(tail, lastInk.getNextSibling());
		}
		for (Element m : trailing) {
			m.getParentNode().removeChild(m);
			after.getParentNode().insertBefore(m, after.getNextSibling());
			after = m;
		}
		return trailing.size();
	}

	private static void collect(Node n, List<Node> leaves) {
		for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c.getNodeType() == Node.TEXT_NODE || c.getNodeType() == Node.CDATA_SECTION_NODE) {
				leaves.add(c);
			} else if (c instanceof Element) {
				Element e = (Element) c;
				if (FO_NS.equals(e.getNamespaceURI()) && "block".equals(e.getLocalName())) {
					leaves.clear(); // a nested block: what counts is what follows it
					continue;
				}
				if (FO_NS.equals(e.getNamespaceURI()) && "wrapper".equals(e.getLocalName())
						&& isMarkerId(e.getAttribute("id")) && !e.hasChildNodes()) {
					leaves.add(e);
				} else if (FO_NS.equals(e.getNamespaceURI())
						&& ("inline".equals(e.getLocalName()) || "wrapper".equals(e.getLocalName())
								|| "basic-link".equals(e.getLocalName()))) {
					collect(e, leaves);
				} else {
					leaves.add(e); // anything else ends the search: a graphic, a leader, a footnote
				}
			}
		}
	}

	private static boolean isBlank(char c) {
		return c == ' ' || c == '\t' || c == ' ' || c == ' ' || c == ' ' || c == '　';
	}
}
