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
package org.docx4j.convert.out.common.preprocess;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import jakarta.xml.bind.JAXBElement;
import javax.xml.namespace.QName;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.docx4j.TraversalUtil;
import org.docx4j.jaxb.McMode;
import org.docx4j.XmlUtils;
import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.utils.AbstractTraversalUtilVisitorCallback;
import org.docx4j.wml.CTBookmark;
import org.docx4j.wml.CTMarkupRange;
import org.docx4j.wml.CTTxbxContent;
import org.docx4j.wml.P;


/** This class moves w:bookmarkStart into the next paragraph if they 
 *  are outside of a paragraph. This is done so that the BoomarkStartModelWriter
 *  are able to generate a correct output. 
 *  If w:bookmarkStart is moved, then a corresponding w:bookmarkEnd is written after
 *  it and it's w:bookmarkEnd deleted (as the conversion ignores any bookmarkEnd, it doesn't
 *  matter where they are).
 *  <p>A text box's content (w:txbxContent, in a v:textbox or a wps:txbx) is a block container of its
 *  own, though it lies inside the paragraph the box is anchored in: a bookmark among its blocks moves
 *  into the next paragraph in the box (since 17.3.8; CR-089, class AS).
 * 
 */
public class BookmarkMover {
	
	protected static Logger log = LoggerFactory.getLogger(BookmarkMover.class);	
	
	
	/** Move bookmarks into a paragraph
	 * 
	 */
	public static void process(WordprocessingMLPackage wmlPackage) {
		// CR-021: ALL - rewrites the exporter's copy, so bookmarks move in every branch
		TraversalUtil.visit(wmlPackage, false, new BookmarkMoverVisitor(), McMode.ALL);
	}
	
	protected static class BookmarkMoverVisitor extends AbstractTraversalUtilVisitorCallback {
		
		protected static final QName QNAME_BOOKMARK_START = new QName(Namespaces.NS_WORD12, "bookmarkStart");
		protected static final QName QNAME_BOOKMARK_END = new QName(Namespaces.NS_WORD12, "bookmarkEnd");
		protected List<Object> bookmarksStartToMove = new ArrayList<Object>();
		protected Set<BigInteger> bookmarksEndToRemove = new TreeSet<BigInteger>();
		protected P currentParagraph = null;

		@Override
		public void walkJAXBElements(Object parent) {
			Object unwrapped = XmlUtils.unwrap(parent);
			CTTxbxContent box = textBoxContent(unwrapped);
			if (box == null) {
				walkChildren(getChildren(unwrapped));
				return;
			}
			// A text box's content is a block container of its own (CR-089, class AS): the paragraph the box is
			// anchored in is set aside while inside, so a bookmark among the box's blocks (before a paragraph, or
			// before a table cell's) moves into the next paragraph there, as one does in the body; and what is waiting
			// outside the box stays outside it.
			P anchorParagraph = currentParagraph;
			List<Object> waitingOutside = bookmarksStartToMove;
			currentParagraph = null;
			bookmarksStartToMove = new ArrayList<Object>();
			try {
				// the content's own list: getChildren gives a copy for a wp:anchor or wp:inline, from which
				// nothing can be removed
				walkChildren(box.getContent());
			}
			finally {
				// a bookmark after the box's last paragraph: to the anchor's paragraph (or the next one)
				waitingOutside.addAll(bookmarksStartToMove);
				bookmarksStartToMove = waitingOutside;
				currentParagraph = anchorParagraph;
			}
		}

		/** The w:txbxContent this object's children are (TraversalUtil.getChildren gives a text box's blocks as the
		 *  children of its v:textbox, wps:wsp, or wp:anchor / wp:inline); null if it isn't a text box. */
		private CTTxbxContent textBoxContent(Object o) {
			if (o instanceof org.docx4j.vml.CTTextbox) {
				return ((org.docx4j.vml.CTTextbox)o).getTxbxContent();
			}
			org.docx4j.dml.Graphic graphic = null;
			if (o instanceof org.docx4j.dml.wordprocessingDrawing.Anchor) {
				graphic = ((org.docx4j.dml.wordprocessingDrawing.Anchor)o).getGraphic();
			}
			else if (o instanceof org.docx4j.dml.wordprocessingDrawing.Inline) {
				graphic = ((org.docx4j.dml.wordprocessingDrawing.Inline)o).getGraphic();
			}
			if (graphic != null) {
				// as TraversalUtil.handleGraphicData: a picture's blip comes before a shape
				org.docx4j.dml.GraphicData data = graphic.getGraphicData();
				if (data == null || (data.getPic() != null && data.getPic().getBlipFill() != null
						&& data.getPic().getBlipFill().getBlip() != null)) {
					return null;
				}
				o = data.getWordprocessingShape();
			}
			if (o instanceof CTWordprocessingShape) {
				CTWordprocessingShape wsp = (CTWordprocessingShape)o;
				return (wsp.getTxbx() == null ? null : wsp.getTxbx().getTxbxContent());
			}
			return null;
		}

		private void walkChildren(List<Object> srcChildren) {
		List<Object> destChildren = null;
		Object child = null;
			if ((srcChildren != null) && (!srcChildren.isEmpty())) {
				destChildren = new ArrayList<Object>(srcChildren.size());
				for (int c=0; c<srcChildren.size(); c++) {
					child = srcChildren.get(c);
					if (isBookmarkStart(child)) {
						if (currentParagraph == null) {
							appendBookmarksToMove(child);
						}
						else {
							destChildren.add(child);
						}
					}
					else if (isBookmarkEnd(child)) {
						if (!removeBookmarkEnd(child)) {
							destChildren.add(child);
						}
					}
					else {
						destChildren.add(child);
						if (isParagraph(child)) {
							P outer = currentParagraph;
							try {
								currentParagraph = (P)child;
								walkJAXBElements(child);
								moveBookmarks(child);
							}
							finally {
								// (null until 17.3.8, whatever it had been)
								currentParagraph = outer;
							}
						}
						else {
							walkJAXBElements(child);
						}
					}
				}
				if ((destChildren.size() != srcChildren.size())) {
					srcChildren.clear();
					srcChildren.addAll(destChildren);
				}
			}
		}

		private boolean isBookmarkStart(Object child) {
			return (child instanceof JAXBElement
					&& ((JAXBElement)child).getName().equals(QNAME_BOOKMARK_START));
		}

		private void appendBookmarksToMove(Object child) {
			
			CTBookmark bm = (CTBookmark)XmlUtils.unwrap(child);
			JAXBElement<CTMarkupRange> jaxbBmEnd = null;
			CTMarkupRange bmEnd = null;
			bookmarksStartToMove.add(child);
			if (bm.getId() == null) {
				// an id that isn't a number (a converter's slug, w:id="the-heading-text"), read as none: moved without an
				// end, since there is no id to pair (its own end, read as none too, is removed as malformed); the writers
				// use its name.  Until 17.3.8 a null key in bookmarksEndToRemove, and the document lost (CR-089, class Q)
				return;
			}
		
			//The bookmarkEnd is put directly after a moved bookmarkStart in the paragraph.
			//the corresponding bookmarkEnd is later deleted 
			//(this ensures that the bookmarkEnd isn't before the bookmarkStart  
			bmEnd = Context.getWmlObjectFactory().createCTMarkupRange();
			bmEnd.setId(bm.getId());
			jaxbBmEnd = Context.getWmlObjectFactory().createPBookmarkEnd(bmEnd);
			bookmarksStartToMove.add(jaxbBmEnd);
			
			bookmarksEndToRemove.add(bm.getId());
		}

		private boolean isBookmarkEnd(Object child) {
			return (child instanceof JAXBElement
					&& ((JAXBElement)child).getName().equals(QNAME_BOOKMARK_END));
		}

		private boolean removeBookmarkEnd(Object child) {
			CTMarkupRange bmEnd = (CTMarkupRange)XmlUtils.unwrap(child);
			if (bmEnd.getId()==null) {
				// malformed -> remove it
				return true;
			} else {
				return bookmarksEndToRemove.remove(bmEnd.getId());
			}
		}

		private boolean isParagraph(Object child) {
			return (child instanceof P);
		}

		private void moveBookmarks(Object child) {
		P p = null;
		List<Object> content = null;
			if (!bookmarksStartToMove.isEmpty()) {
				p = (P)XmlUtils.unwrap(child);
				content = p.getContent();
				content.addAll(0, bookmarksStartToMove);
				bookmarksStartToMove.clear();
			}
		}

		@Override
		protected List<Object> apply(Object child, Object parent, List children) {
			// noop apply would be called from the overwritten walkJAXBElements,
			// it isn't called in this subclass.
			return null;
		}
		
	}
	
}
