/*
 *  Copyright 2010-2011, Plutext Pty Ltd.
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
package org.docx4j;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape;
import org.docx4j.dml.CTHyperlink;
import org.docx4j.dml.CTNonVisualDrawingProps;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.jaxb.Context;
import org.docx4j.jaxb.McMode;
import org.docx4j.jaxb.McSelection;
import org.docx4j.mce.AlternateContent;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.utils.CompoundTraversalUtilVisitorCallback;
import org.docx4j.utils.SingleTraversalUtilVisitorCallback;
import org.docx4j.utils.TraversalUtilVisitor;
import org.docx4j.wml.Br;
import org.docx4j.wml.CTBookmark;
import org.docx4j.wml.CTMarkupRange;
import org.docx4j.wml.CTObject;
import org.docx4j.wml.Comments.Comment;
import org.docx4j.wml.FldChar;
import org.docx4j.wml.Pict;
import org.docx4j.wml.ProofErr;
import org.docx4j.wml.R;
import org.jvnet.jaxb.lang.Child;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * Traverse a list of JAXB objects (eg document.xml's document/body 
 * children), and do something to them.
 * 
 * This is similar to what one could do via XSLT,
 * but avoids marshalling/unmarshalling.  The downside is that
 * not everything will necessarily get traversed here
 * since visitChildren is not (yet) comprehensive.
 * 
 * This utility might be redundant if we used
 * http://code.google.com/p/jaxb-visitor/ or 
 * https://github.com/ops4j/org.ops4j.xvisitor
 * at XJC time. Haven't tried them though.
 * 
 * See also org.docx4j.utils.SingleTraversalUtilVisitorCallback
 * and CompoundTraversalUtilVisitorCallback
 * 
 * <p><b>mc:AlternateContent</b> (since 17.2.0, CR-021): a walk visits ONE branch of
 * each mc:AlternateContent by default, which is {@link McMode#READ}: since 17.3.4 the
 * branch docx4j reads for text ({@link org.docx4j.jaxb.McPurpose#TEXT}, CR-046 phase 3),
 * before it the branch docx4j draws, which a walk serving an output's layout asks for
 * with {@link McMode#DRAW} (see {@link McSelection}).  A walk that edits the tree
 * (binding, field update, merge, anonymisation, find and replace) must ask for
 * {@link McMode#ALL} through the constructor or visit overload that takes a mode,
 * or by {@link CallbackImpl#setMcMode}, so its edit reaches every branch.  Before
 * 17.2.0 every walk saw every branch, and a text box's paragraphs twice.</p>
 * 
 * @author jharrop, alberto
 *
 */
public class TraversalUtil {

	private static Logger log = LoggerFactory.getLogger(TraversalUtil.class);
	
	public interface Callback {

		void walkJAXBElements(Object parent);

		List<Object> getChildren(Object o);

		/**
		 * Visits a node in pre order (before its children have been visited).
		 * 
		 * A node is visited only if all its parents have been traversed (
		 * {@link #shouldTraverse(Object)}).</p>
		 * 
		 * <p>
		 * Implementations can have side effects.
		 * </p>
		 */
		List<Object> apply(Object o);

		/**
		 * Decide whether this node's children should be traversed.
		 * 
		 * @return whether the children of this node should be visited
		 */
		boolean shouldTraverse(Object o);
		
		// TODO for next gen interface, add
		// List<Object> applyAfterWalkChildren(Object o);

	}	

	public static abstract class CallbackImpl implements Callback {
		
		// Depth first
		public void walkJAXBElements(Object parent) {
			
			List children = getChildren(parent);
			if (children != null) {

				Object o2;
				for (Object o : children) {
					
					// In 3.3.4, we don't expect to do any parent fixes here.
					if (o instanceof jakarta.xml.bind.JAXBElement) {
						// get its value; this is ok, 
						// provided the results of the Callback
						// won't be marshalled
						o2 = ((JAXBElement)o).getValue();
						
						if (o2 instanceof Child) {
							
							if (parent instanceof List){
								// It shouldn't be (as ArrayListWml usually handles), but do nothing 
								if (log.isDebugEnabled()) {
									if ( ((Child)o2).getParent()==null) {
										log.debug("Unknown parent for " + o2.getClass().getName());	
									} else  {
										log.debug("Parent of " + o2.getClass().getName()
												+ " is currently " + ((Child)o2).getParent().getClass().getName());
									}
								}
							} else {
								
								if (parent==((Child)o2).getParent()) {
									// all good
									
								} else {
									
									// workaround for broken getParent in cases where ArrayListWml doesn't help
									// (ie we're not in a content list)
									if ( ((Child)o2).getParent()==null) {
										
										// 3.3.4: to setParent, or not?
										// Yes, let's, since something is better than null.
										// But note, we could be setting it to some other ancestor because of how getChildren works
										// When does this ever happen? Log at warn level to find out..
										// I think it would only ever happen if there was foo.setBar(JAXBElement z)
										if (log.isWarnEnabled()) {
											log.warn("Unknown parent for " + o2.getClass().getName()
													+ "; setting to " + parent.getClass().getName()
													);
										}
										((Child)o2).setParent(parent);
										
									} else if (((Child)o2).getParent() instanceof org.docx4j.dml.GraphicData) {
										// by design: handleGraphicData flattens a:graphicData's content (a chart's
										// c:chart or cx:chart) into the anchor's children, so the child's own parent
										// is the GraphicData while the walk's is the anchor; not a defect (a chartex
										// chart's CTRelId warned here once per chart, Enterprise's finding 2026-10-28)
										if (log.isDebugEnabled()) {
											log.debug("Parent of " + o2.getClass().getName() + " is its GraphicData; the walk's is "
													+ parent.getClass().getName());
										}
									} else  {
										// If this happens, we need to understand why
										// eg Parent of org.docx4j.wml.Tc is currently org.docx4j.wml.CTSdtContentCell
										if (log.isWarnEnabled()) {
											log.warn("Parent of " + o2.getClass().getName()
													+ " is currently " + ((Child)o2).getParent().getClass().getName()
													+ " not " + parent.getClass().getName()													
													);
										}
										// We don't things in this case
										//((Child)o2).setParent(parent);									
									}
									if (log.isInfoEnabled()) {
										log.info("setting to  " + parent.getClass().getName() );
									}
									
								}
								
								
							}
						}
						
					} else /* not wrapped in JAXBElement, so getParent should be OK.  We never change in this case. */ {
						o2 = o;
						if (log.isDebugEnabled()) {
							
							if (o2 instanceof Child) {
								if (((Child) o2).getParent() == null) {

									log.debug("Unknown parent for "
											+ o2.getClass().getName());
									
								} else if (parent != ((Child) o2).getParent()) {
									
									// This can happen because getChildren() skips layers,
									// so the 'parent' passed in here might actually be the grandparent
									log.debug("Parent of "
											+ o2.getClass().getName()
											+ " is currently "
											+ ((Child) o2).getParent().getClass()
													.getName()
									+ " not " + parent.getClass().getName() );	
									//  Parent of org.docx4j.wml.P is org.docx4j.wml.Body 
									//  (org.docx4j.wml.ArrayListWml should never be the parent; that's an implementation detail)
								}
							} else {
								log.info(o2.getClass().getName() + " not an instanceof Child!");
								// eg org.docx4j.wml.STFldCharType								
							}
							
						}
					}										
					
					step(o2);

				}
			}
		}

		/**
		 * The walk's step for one child (unwrapped from its JAXBElement): {@link #apply} it, then walk its children
		 * where {@link #shouldTraverse} says to.  A callback that wants each child's step whole (to undo what it
		 * wrote for a child that failed, say) overrides this and calls it.
		 *
		 * @since 17.3.8 (CR-089 D1: the PDF and HTML exporters' guard)
		 */
		protected void step(Object o) {
			this.apply(o);

			if (this.shouldTraverse(o)) {
				walkJAXBElements(o);
			}
		}

		private McMode mcMode = McMode.READ;

		/** How this walk treats mc:AlternateContent; {@link McMode#READ} unless set.
		 *  @since 17.2.0 */
		public McMode getMcMode() {
			return mcMode;
		}

		/** A walk that edits the tree sets {@link McMode#ALL} before walking, so its
		 *  edit lands in every branch of each mc:AlternateContent.  @since 17.2.0 */
		public void setMcMode(McMode mcMode) {
			this.mcMode = mcMode == null ? McMode.READ : mcMode;
		}

		public List<Object> getChildren(Object o) {
			return TraversalUtil.getChildrenImpl(o, mcMode);
		}

		/**
		 * Visits a node in pre order (before its children have been visited).

		 * 
		 * A node is visited only if all its parents have been traversed (
		 * {@link #shouldTraverse(Object)}).</p>
		 * 
		 * <p>
		 * Implementations can have side effects.
		 * </p>
		 */
		public abstract List<Object> apply(Object o);

		/**
		 * Decide whether this node's children should be traversed.
		 * 
		 * @return whether the children of this node should be visited
		 */
		public boolean shouldTraverse(Object o) {
			return true;
		}

	}

	Callback cb;

	/**
	 * Traverse the object using your callback.  Invoking this constructor starts the 
	 * traverse, by invoking the callback's walkJAXBElements method.
	 * 
	 * @param parent
	 * @param cb
	 */
	public TraversalUtil(Object parent, Callback cb) {

		this.cb = cb;
		cb.walkJAXBElements(parent);
	}

	/**
	 * As {@link #TraversalUtil(Object, Callback)}, with the walk's treatment of
	 * mc:AlternateContent: {@link McMode#ALL} for a callback that edits the tree.
	 * The mode is set on a {@link CallbackImpl}; a callback implementing
	 * {@link Callback} directly applies it in its own getChildren, by calling
	 * {@link #getChildrenImpl(Object, McMode)}.
	 * 
	 * @since 17.2.0 (CR-021)
	 */
	public TraversalUtil(Object parent, Callback cb, McMode mcMode) {
		this.cb = cb;
		if (cb instanceof CallbackImpl) {
			((CallbackImpl) cb).setMcMode(mcMode);
		} else if (mcMode == McMode.ALL) {
			log.debug(cb.getClass().getName() + " does not extend CallbackImpl; it applies McMode.ALL itself or not at all");
		}
		cb.walkJAXBElements(parent);
	}
	
	static void visitChildrenImpl(Object o) {

	}

	
	private static List<Object> handleGraphicData(org.docx4j.dml.GraphicData graphicData) {
        // Added by Peter Buil
        List<Object> tmpArtificialList = new ArrayList<Object>();
        if (graphicData.getPic() != null) {
            //GraphicData can have a hyperlink reference, which can be found this way
            CTNonVisualDrawingProps picNonVisual = graphicData.getPic().getNvPicPr().getCNvPr();
            if (picNonVisual != null) {
                handleCTNonVisualDrawingProps(picNonVisual, tmpArtificialList);
            }
        }
        // Its not graphicData.getAny() we're typically interested in
        if (graphicData.getPic() != null && graphicData.getPic().getBlipFill() != null
                && graphicData.getPic().getBlipFill().getBlip() != null) {
            log.debug("found CTBlip");
            List<Object> artificialList = new ArrayList<Object>();
            if (!tmpArtificialList.isEmpty())
                artificialList.addAll(tmpArtificialList);
            artificialList.add(graphicData.getPic().getBlipFill().getBlip());
            return artificialList;
        } else if (graphicData.getWordprocessingShape() != null) {
        	CTWordprocessingShape wsp = graphicData.getWordprocessingShape();
        	if (wsp.getTxbx()==null) {
        		return null;
        	} else {
        		return wsp.getTxbx().getTxbxContent().getContent();
        		// grandchildren, like we do for vml textbox
        	}
        } else {
            // Chart is in here
            return graphicData.getAny();
        }
    }
	
	 
	/**
	 * There can be hyperlinks references in CTNonVisualDrawingProps.
	 * @param drawingProps
	 * @param artificialList
	 */
	private static void handleCTNonVisualDrawingProps(CTNonVisualDrawingProps drawingProps, List<Object> artificialList){
      if (drawingProps != null) {
          CTHyperlink docPrHyperLink = drawingProps.getHlinkClick();
          if (docPrHyperLink != null)
              artificialList.add(docPrHyperLink);
      } 
	}
	
	
	/**
	 * Get the children of some docx content object
	 * (as opposed to pptx, xlsx content).
	 * 
	 * @param o
	 * @return
	 */
	public static List<Object> getChildrenImpl(Object o) {
		return getChildrenImpl(o, McMode.READ);
	}

	/**
	 * As {@link #getChildrenImpl(Object)}, with the treatment of mc:AlternateContent:
	 * in {@link McMode#READ} its children are the one branch docx4j reads for text (since
	 * 17.3.4; {@link McSelection#branches(AlternateContent, McMode)}), in {@link McMode#DRAW}
	 * the one it draws ({@link McSelection#selectedBranch}); in {@link McMode#ALL} every
	 * Choice and the Fallback.  Everything else is the same in every mode.
	 * 
	 * @since 17.2.0 (CR-021)
	 */
	public static List<Object> getChildrenImpl(Object o, McMode mcMode) {
		
		if (o==null) {
			log.warn("null passed to getChildrenImpl");
			return null;
		}

		if (o instanceof JAXBElement) {
			log.debug(".. unwrapping");
			o = XmlUtils.unwrap(o);
		}
		
		if (log.isDebugEnabled()) log.debug("getting children of " + o.getClass().getName() );
		if (o instanceof org.docx4j.wml.Text) return null;
		
		// Short circuit for common elements
		if (o instanceof List) {
			// Handy if you have your own list of objects you wish to process
			return (List<Object>) o;
			
		} else if (o instanceof org.docx4j.wml.Document) {
			// since 3.3.4, so traverse visits Body as well.  This is more correct, and potentially useful.
            List<Object> artificialList = new ArrayList<Object>();
            artificialList.add( ((org.docx4j.wml.Document)o).getBody() );
            return artificialList;
			
        } else if (o instanceof Br
        		|| o instanceof CTBookmark
        		|| o instanceof CTMarkupRange) {			
        	return null;
        } else if (o instanceof R.Tab
        		|| o instanceof R.LastRenderedPageBreak) {			
        	return null;
		} else if (o instanceof org.docx4j.wml.ContentAccessor) {
			return ((org.docx4j.wml.ContentAccessor) o).getContent();
			
		} else if (o instanceof org.docx4j.wml.SdtElement) {
			if (((org.docx4j.wml.SdtElement) o).getSdtContent()!=null) {
				return ((org.docx4j.wml.SdtElement) o).getSdtContent().getContent();
			} else {
				log.warn("SdtElement is missing content element");
				return null;						
			}

// For 3.3.4, I'd prefer to do the following, but it breaks OpenDoPE repeat handling!!
			
//		} else if (o instanceof org.docx4j.wml.SdtElement) {
//			// 3.3.4: don't just return ((org.docx4j.wml.SdtElement) o).getSdtContent().getContent()
//			// since then we're passing the grandparent as the parent,
//			// and we don't want to use that in any parent fix...
//            List<Object> artificialList = new ArrayList<Object>();
//            artificialList.add(
//            		((org.docx4j.wml.SdtElement) o).getSdtContent());
//            return artificialList;
			
		} else if (o instanceof org.docx4j.dml.wordprocessingDrawing.Anchor) {
            org.docx4j.dml.wordprocessingDrawing.Anchor anchor = (org.docx4j.dml.wordprocessingDrawing.Anchor) o;
            List<Object> artificialList = new ArrayList<Object>();
            CTNonVisualDrawingProps drawingProps = anchor.getDocPr();
            if (drawingProps != null) {
                handleCTNonVisualDrawingProps(drawingProps, artificialList);
            }
            if (anchor.getGraphic() != null) {
                log.debug("found a:graphic");
                org.docx4j.dml.Graphic graphic = anchor.getGraphic();
                if (graphic.getGraphicData() != null) {
                	List<Object> handledGraphicData = handleGraphicData(graphic.getGraphicData());
                	if (handledGraphicData==null) {
//                		log.info("handleGraphicData returned an empty list");
                		if (log.isDebugEnabled()) {
                			log.debug(XmlUtils.marshaltoString(graphic, true, true, Context.jc, 
                					"http://schemas.openxmlformats.org/drawingml/2006/main", "graphic", org.docx4j.dml.Graphic.class));
                		}
                	} else {
                		artificialList.addAll(handledGraphicData);
                	}
                }
            }
            if (!artificialList.isEmpty())
                return artificialList;
            
        } else if (o instanceof org.docx4j.dml.wordprocessingDrawing.Inline) {
            org.docx4j.dml.wordprocessingDrawing.Inline inline = (org.docx4j.dml.wordprocessingDrawing.Inline) o;
            List<Object> artificialList = new ArrayList<Object>();
            CTNonVisualDrawingProps drawingProps = inline.getDocPr();
            if (drawingProps != null) {
                handleCTNonVisualDrawingProps(drawingProps, artificialList);
            }
            if (inline.getGraphic() != null) {
                log.debug("found a:graphic");
                org.docx4j.dml.Graphic graphic = inline.getGraphic();
                if (graphic.getGraphicData() != null) {
                	List<Object> handledGraphicData = handleGraphicData(graphic.getGraphicData());
                	if (handledGraphicData==null) {
//                		log.info("handleGraphicData returned an empty list");
                		if (log.isDebugEnabled()) {
                			log.debug(XmlUtils.marshaltoString(graphic, true, true, Context.jc, 
                					"http://schemas.openxmlformats.org/drawingml/2006/main", "graphic", org.docx4j.dml.Graphic.class));
                		}
                	} else {
                		artificialList.addAll(handledGraphicData);
                	}
                }
            }
            if (!artificialList.isEmpty())
                return artificialList;

        } else if (o instanceof Pict) {
			return ((Pict)o).getAnyAndAny(); // (why didn't the reflection below find this?)

        } else if (o instanceof ProofErr) {			
        	return null;
        	
		} else if (o instanceof org.docx4j.dml.picture.Pic) { // Post 2.7.1; untested
			
			org.docx4j.dml.picture.Pic dmlPic = ((org.docx4j.dml.picture.Pic)o);
			if (dmlPic.getBlipFill()!=null
					&& dmlPic.getBlipFill().getBlip()!=null) {
					log.debug("found DML Blip");
					List<Object> artificialList = new ArrayList<Object>();
					artificialList.add(dmlPic.getBlipFill().getBlip());
					return artificialList;
			} else {
				return null;						
			}		
		} else if (o instanceof org.docx4j.dml.CTGvmlPicture) {  // Post 2.7.1
			
			org.docx4j.dml.CTGvmlPicture dmlPic = ((org.docx4j.dml.CTGvmlPicture)o);
			if (dmlPic.getBlipFill()!=null
					&& dmlPic.getBlipFill().getBlip()!=null) {
					log.debug("found DML Blip");
					List<Object> artificialList = new ArrayList<Object>();
					artificialList.add(dmlPic.getBlipFill().getBlip());
					return artificialList;
			} else {
				return null;						
			}		
			
		} else if (o instanceof org.docx4j.vml.CTShape) {				
//			return ((org.docx4j.vml.CTShape)o).getAny();
			List<Object> artificialList = new ArrayList<Object>();
			for (JAXBElement<?> j : ((org.docx4j.vml.CTShape)o).getPathOrFormulasOrHandles() ) {
//				System.out.println(XmlUtils.unwrap(j).getClass().getName() );
				artificialList.add(j);				
			}
			return artificialList;
		} else if (o instanceof CTDataModel) {
			CTDataModel dataModel = (CTDataModel)o;
			List<Object> artificialList = new ArrayList<Object>();
			// We're going to create a list merging two children ..			
			artificialList.addAll(dataModel.getPtLst().getPt());
			artificialList.addAll(dataModel.getCxnLst().getCxn());			
			return artificialList;
		} else if (o instanceof org.docx4j.dml.diagram2008.CTDrawing) {
			return ((org.docx4j.dml.diagram2008.CTDrawing)o).getSpTree().getSpOrGrpSp();
		} else if (o instanceof org.docx4j.vml.CTTextbox) {				
//			return ((org.docx4j.vml.CTTextbox)o).getAny();			
			org.docx4j.vml.CTTextbox textBox = ((org.docx4j.vml.CTTextbox)o);
			if (textBox.getTxbxContent()==null) {
				return null;
			} else {
				return textBox.getTxbxContent().getContent();
				// grandchildren
			}
//		} else if (o instanceof org.docx4j.wml.CTTxbxContent) {				
//			return ((org.docx4j.wml.CTTxbxContent)o).getEGBlockLevelElts();
		} else if (o instanceof CTObject) {
			
			CTObject ctObject = (CTObject)o;
			List<Object> artificialList = new ArrayList<Object>();
			artificialList.addAll(ctObject.getAnyAndAny());
			if (ctObject.getControl()!=null) {
				artificialList.add(ctObject.getControl() ); // CTControl
			}
			return artificialList;
			
		} else if (o instanceof org.docx4j.dml.CTGvmlGroupShape) {
			return ((org.docx4j.dml.CTGvmlGroupShape)o).getTxSpOrSpOrCxnSp();

		} else if (o instanceof org.docx4j.dml.CTGvmlShape) {
			
			org.docx4j.dml.CTGvmlShape sp = (org.docx4j.dml.CTGvmlShape)o; 
			if (sp!=null
					&& sp.getTxSp()!=null
					&& sp.getTxSp().getTxBody()!=null) {

				List<Object> artificialList = new ArrayList<Object>();
				artificialList.addAll(sp.getTxSp().getTxBody().getP());
				
				return artificialList;				
			}
			return null;
			
		} else if(o instanceof FldChar) {
			FldChar fldChar = ((FldChar)o);
			List<Object> artificialList = new ArrayList<Object>();
			artificialList.add(fldChar.getFldCharType());
			if(fldChar.getFfData() != null) {
				artificialList.add(fldChar.getFfData());
			}
			if(fldChar.getFldData() != null) {
				artificialList.add(fldChar.getFldData());
			}
			if(fldChar.getNumberingChange() != null) {
				artificialList.add(fldChar.getNumberingChange());
			}
			return artificialList;
		} else if (o instanceof org.docx4j.mce.AlternateContent) {
			// CR-021: one branch (the one docx4j draws) unless the walk asked for ALL
			return McSelection.branches((AlternateContent)o, mcMode);
		} else if (o instanceof org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape) {
			org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape sp = (org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape)o;
			if (sp!=null
					&& sp.getTxbx()!=null
					&& sp.getTxbx().getTxbxContent()!=null) {

				return sp.getTxbx().getTxbxContent().getContent();
			}
			return null;
			
		}

		// OK, what is this? Use reflection ..
		// This should work for things including w:drawing
		if (log.isDebugEnabled()) log.debug(o.getClass().getName() + " .. looking for method which returns list "  );
		try {
			// the class's list of children (childListGetter), looked up once per class (before
			// 17.3.4 on every call, which made a walk's cost mostly reflection: CR-052 phase 1)
			Method listGetter = LIST_GETTERS.get(o.getClass());
			if (listGetter == null) {
				listGetter = childListGetter(o.getClass());
				if (listGetter == null) listGetter = NO_LIST_GETTER;
				LIST_GETTERS.put(o.getClass(), listGetter);
			}
			if (listGetter != NO_LIST_GETTER) {
				return (List<Object>)listGetter.invoke(o);
			}
			
		} catch (Exception e) {
			log.error(e.getMessage(), e);
		}
		log.debug(".. no list member");
		return null;
	}

	/**
	 * The getter the reflective fallback of {@link #getChildrenImpl(Object, McMode)} takes a class's
	 * children from, or null: of the class's own public instance methods that take no argument and
	 * return a {@code java.util.List}, those not backed by an XML attribute, the first by its field's
	 * place in the class's {@code @XmlType} propOrder, then by name.
	 *
	 * <p>A list-valued attribute's getter is never taken: a JAXB getter creates the list it returns,
	 * which then marshals as {@code attr=""} (an XSL-FO {@code layout-master-set} got
	 * {@code keep-together=""}, which FOP logs as an ERROR), and the walk would miss the children.
	 * Before 17.3.7 the getter was the first in {@code getDeclaredMethods()}, whose order changes
	 * between JVM starts (issue 704).</p>
	 */
	static Method childListGetter(Class<?> c) {
		List<String> propOrder = java.util.Collections.emptyList();
		jakarta.xml.bind.annotation.XmlType xmlType = c.getAnnotation(jakarta.xml.bind.annotation.XmlType.class);
		if (xmlType != null) propOrder = java.util.Arrays.asList(xmlType.propOrder());
		java.lang.reflect.Field[] fields = c.getDeclaredFields();

		Method best = null;
		int bestRank = Integer.MAX_VALUE;
		for (Method m : c.getDeclaredMethods()) {
			int mod = m.getModifiers();
			if (m.getReturnType() != List.class || m.getParameterCount() != 0
					|| !java.lang.reflect.Modifier.isPublic(mod) || java.lang.reflect.Modifier.isStatic(mod)
					|| m.isSynthetic()
					|| m.isAnnotationPresent(jakarta.xml.bind.annotation.XmlAttribute.class)) continue;
			// its field: XJC names it for the property (getDPt, dPt), a Java keyword with _ (getIf, _if)
			String property = m.getName().startsWith("get") ? m.getName().substring(3) : m.getName();
			java.lang.reflect.Field field = null;
			for (java.lang.reflect.Field f : fields) {
				if (f.getName().equalsIgnoreCase(property) || f.getName().equalsIgnoreCase("_" + property)) {
					field = f;
					break;
				}
			}
			if (field != null && field.isAnnotationPresent(jakarta.xml.bind.annotation.XmlAttribute.class)) continue;
			int rank = field == null ? -1 : propOrder.indexOf(field.getName());
			if (rank < 0) rank = propOrder.size(); // after the schema's, by name
			if (best == null || rank < bestRank || (rank == bestRank && m.getName().compareTo(best.getName()) < 0)) {
				best = m;
				bestRank = rank;
			}
		}
		return best;
	}

	private static final java.util.concurrent.ConcurrentHashMap<Class<?>, Method> LIST_GETTERS
			= new java.util.concurrent.ConcurrentHashMap<Class<?>, Method>();
	private static final Method NO_LIST_GETTER;
	static {
		try {
			NO_LIST_GETTER = Object.class.getMethod("hashCode");
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException(e);
		}
	}
	


	public static void replaceChildren(Object o, List<Object> newChildren) {
		
		// Available if you need something like this.  Would be used with
		// something like:
		
		/*
		 * 	  public void walkJAXBElements(Object parent){
		  // Breadth first
				
			  List<Object> newChildren = new ArrayList<Object>(); 
			  
				List children = getChildren(parent);
				if (children==null) {
					log.warn("no children: " + parent.getClass().getName() );
				} else {
					for (Object o : getChildren(parent) ) {

						// if its wrapped in jakarta.xml.bind.JAXBElement, get its value
						o = XmlUtils.unwrap(o);
						
						newChildren.addAll(this.apply(o));
					}
				}				
				// Replace list, so we'll traverse all the new sdts we've just created
				replaceChildren(parent, newChildren);
				
				
				for (Object o : getChildren(parent) ) {
					
					this.apply(o);
					
					if ( this.shouldTraverse(o) ) {
						walkJAXBElements(o);
					}
					
				}
				
			}

		 */

		//log.debug("Clearing " + o.getClass().getName() );
		
		if (o instanceof org.docx4j.wml.ContentAccessor) {

			((org.docx4j.wml.ContentAccessor) o).getContent().clear();
			((org.docx4j.wml.ContentAccessor) o).getContent().addAll(newChildren);

		} else if (o instanceof List /* eg org.docx4j.wml.ArrayListWml */) {
			// a little unexpected? Would happen if you pass walkJAXBElements a list, 
			// and your walkJAXBElements invokes replaceChildren
			// That is best avoided, since this was not added until after 6.1.0
			log.debug("replaceChildren invoked on list object");
			
			((List) o).clear();
			((List) o).addAll(newChildren);
			
		} else if (o instanceof org.docx4j.wml.SdtElement) {
			
			((org.docx4j.wml.SdtElement) o).getSdtContent().getContent().clear();
			((org.docx4j.wml.SdtElement) o).getSdtContent().getContent().addAll(newChildren);
			
		} else if (o instanceof org.docx4j.wml.CTTxbxContent) {
			
			((org.docx4j.wml.CTTxbxContent) o).getContent().clear();
			((org.docx4j.wml.CTTxbxContent) o).getContent().addAll(newChildren);

		} else if (o instanceof AlternateContent.Choice) {
			// a walk in McMode.ALL (OpenDoPE's) edits a branch's content too (CR-051 section 10.5)
			((AlternateContent.Choice) o).getAny().clear();
			((AlternateContent.Choice) o).getAny().addAll(newChildren);

		} else if (o instanceof AlternateContent.Fallback) {
			((AlternateContent.Fallback) o).getAny().clear();
			((AlternateContent.Fallback) o).getAny().addAll(newChildren);

		} else {
			
			log.info("Don't know how to replaceChildren in " + o.getClass().getName() ); 

			if (o instanceof org.w3c.dom.Node) {
				log.warn(" IGNORED " + ((org.w3c.dom.Node) o).getNodeName());
			} else {
//				log.warn(" IGNORED " + o.getClass().getName());
			}

		}
	}
	
	/** 
	 * Use this if there is only a single object type (eg just P's)
	 * you are interested in doing something with.  
	 * 
	 * This method allows you to traverse just the main document
	 * part, or also headers/footers, footnotes/endnotes, and comments
	 * as well. 
	 * 
	 * @param wmlPackage
	 * @param bodyOnly
	 * @param visitor
	 */
	public static void visit(WordprocessingMLPackage wmlPackage, 
			boolean bodyOnly, TraversalUtilVisitor visitor) {
		
		if (visitor != null) {
			visit(wmlPackage, bodyOnly, new SingleTraversalUtilVisitorCallback(visitor));
		}
	}

	/** 
	 * Use this if there is only a single object type (eg just P's)
	 * you are interested in doing something with.
	 * 
	 * This method is for traversing an arbitrary WML object (eg a table), as opposed to
	 * eg the main document part, or a header.
	 * 
	 * @param parent
	 * @param visitor
	 */
	public static void visit(Object parent, TraversalUtilVisitor visitor) {
		
		if (visitor != null) {
			visit(parent, new SingleTraversalUtilVisitorCallback(visitor));
		}
	}
	
	/** 
	 * Use this if there is more than one object type (eg Tables and Paragraphs)
	 * you are interested in doing something with during the traversal.
	 * 
	 * This method allows you to traverse just the main document
	 * part, or also headers/footers, footnotes/endnotes, and comments
	 * as well. 
	 * 
	 * @param wmlPackage
	 * @param bodyOnly
	 * @param visitorList
	 */
	public static void visit(WordprocessingMLPackage wmlPackage,
			boolean bodyOnly, List<TraversalUtilVisitor> visitorList) {
		
		CompoundTraversalUtilVisitorCallback callback = null;
		if ((visitorList != null) && (!visitorList.isEmpty())) {
			if (visitorList.size() > 1) {
				visit(wmlPackage, bodyOnly,
						new CompoundTraversalUtilVisitorCallback(visitorList));
			} else {
				visit(wmlPackage, bodyOnly, visitorList.get(0));
			}
		}
	}

	/** 
	 * Use this if there is more than one object type (eg Tables and Paragraphs)
	 * you are interested in doing something with during the traversal.
	 * 
	 * This method is for traversing an arbitrary WML object (eg a table), as opposed to
	 * eg the main document part, or a header.
	 * 
	 * @param parent
	 * @param visitorList
	 */
	public static void visit(Object parent,
			List<TraversalUtilVisitor> visitorList) {
		
		CompoundTraversalUtilVisitorCallback callback = null;
		if ((visitorList != null) && (!visitorList.isEmpty())) {
			if (visitorList.size() > 1) {
				visit(parent, new CompoundTraversalUtilVisitorCallback(
						visitorList));
			} else {
				visit(parent, visitorList.get(0));
			}
		}
	}

	public static void visit(Object parent, Callback callback) {
		
		if ((parent != null) && (callback != null)) {
			callback.walkJAXBElements(parent);
		}
	}

	/** As {@link #visit(Object, Callback)}, in this {@link McMode} (see
	 *  {@link #TraversalUtil(Object, Callback, McMode)}).  @since 17.2.0 */
	public static void visit(Object parent, Callback callback, McMode mcMode) {
		if (callback instanceof CallbackImpl) ((CallbackImpl) callback).setMcMode(mcMode);
		visit(parent, callback);
	}

	/** As {@link #visit(Object, TraversalUtilVisitor)}, in this {@link McMode}.  @since 17.2.0 */
	public static void visit(Object parent, TraversalUtilVisitor visitor, McMode mcMode) {
		if (visitor != null) {
			visit(parent, new SingleTraversalUtilVisitorCallback(visitor), mcMode);
		}
	}

	/** As {@link #visit(WordprocessingMLPackage, boolean, Callback)}, in this {@link McMode}.  @since 17.2.0 */
	public static void visit(WordprocessingMLPackage wmlPackage, boolean bodyOnly, Callback callback, McMode mcMode) {
		if (callback instanceof CallbackImpl) ((CallbackImpl) callback).setMcMode(mcMode);
		visit(wmlPackage, bodyOnly, callback);
	}

	/** As {@link #visit(WordprocessingMLPackage, boolean, TraversalUtilVisitor)}, in this {@link McMode}.  @since 17.2.0 */
	public static void visit(WordprocessingMLPackage wmlPackage, boolean bodyOnly, TraversalUtilVisitor visitor, McMode mcMode) {
		if (visitor != null) {
			visit(wmlPackage, bodyOnly, new SingleTraversalUtilVisitorCallback(visitor), mcMode);
		}
	}

	/** As {@link #visit(WordprocessingMLPackage, boolean, List)}, in this {@link McMode}.  @since 17.2.0 */
	public static void visit(WordprocessingMLPackage wmlPackage, boolean bodyOnly, List<TraversalUtilVisitor> visitorList, McMode mcMode) {
		if ((visitorList != null) && (!visitorList.isEmpty())) {
			if (visitorList.size() > 1) {
				visit(wmlPackage, bodyOnly, new CompoundTraversalUtilVisitorCallback(visitorList), mcMode);
			} else {
				visit(wmlPackage, bodyOnly, visitorList.get(0), mcMode);
			}
		}
	}

	public static void visit(WordprocessingMLPackage wmlPackage,
			boolean bodyOnly, Callback callback) {
		
		MainDocumentPart mainDocument = null;
		RelationshipsPart relPart = null;
		List<Relationship> relList = null;
		List<Object> elementList = null;
		
		if ((wmlPackage != null) && (callback != null)) {
			mainDocument = wmlPackage.getMainDocumentPart();
			if (mainDocument == null) {
				log.warn("No main document part: nothing to walk");
				return;
			}
			org.docx4j.wml.Document document = mainDocument.getJaxbElement();
			if (document == null || document.getBody() == null) {
				// content missing or unreadable (its getContents() says why): no body to walk; its stories still are
				log.warn("Main document part " + mainDocument.getPartName().getName() + " has no readable body: not walked");
			} else {
				callback.walkJAXBElements(document.getBody());
			}
			if (!bodyOnly && mainDocument.getRelationshipsPart() != null) {
				relPart = mainDocument.getRelationshipsPart();
				relList = relPart.getRelationships().getRelationship();
				for (Relationship rs : relList) {
					elementList = null;
					if (!holdsStory(relPart.getPart(rs), rs.getType())) {
						// a story the package doesn't hold (its part missing, or left out of a conversion's copy), or whose
						// content is null or couldn't be read: nothing to walk; until 17.3.8 an NPE (CR-089, class R)
						continue;
					}
					if (Namespaces.HEADER.equals(rs.getType())) {
						elementList = ((HeaderPart) relPart.getPart(rs))
								.getJaxbElement().getContent();
					} else if (Namespaces.FOOTER.equals(rs.getType())) {
						elementList = ((FooterPart) relPart.getPart(rs))
								.getJaxbElement().getContent();
					} else if (Namespaces.ENDNOTES.equals(rs.getType())) {
						//elementList = ((EndnotesPart) relPart.getPart(rs)).getContent();
						elementList = new ArrayList();
						elementList.addAll(
								((EndnotesPart) relPart.getPart(rs)).getJaxbElement().getEndnote() );
					} else if (Namespaces.FOOTNOTES.equals(rs.getType())) {
						//elementList =  ((FootnotesPart) relPart.getPart(rs)).getContent();
						elementList = new ArrayList();
						elementList.addAll(
								((FootnotesPart) relPart.getPart(rs)).getJaxbElement().getFootnote() );
					} else if (Namespaces.COMMENTS.equals(rs.getType())) {
						elementList = new ArrayList();
						for (Comment comment : ((CommentsPart) relPart
								.getPart(rs)).getJaxbElement().getComment()) {
							elementList.addAll(comment.getContent());
						}
					}
					if ((elementList != null) && (!elementList.isEmpty())) {
						log.debug("Processing target: "
								+ rs.getTarget() + ", type: " + rs.getType());
						callback.walkJAXBElements(elementList);
					}
				}
			}
		}
	}

	/**
	 * Whether a relationship of one of the story types {@link #visit(WordprocessingMLPackage, boolean, Callback)}
	 * walks (header, footer, endnotes, footnotes, comments) reaches a part of the story's class holding content: not
	 * where the part is missing, of another class, or its content null or unreadable.  True for every other type.
	 * @since 17.3.8 (CR-089, class R)
	 */
	public static boolean holdsStory(org.docx4j.openpackaging.parts.Part part, String type) {
		Class<?> story;
		if (Namespaces.HEADER.equals(type)) story = HeaderPart.class;
		else if (Namespaces.FOOTER.equals(type)) story = FooterPart.class;
		else if (Namespaces.ENDNOTES.equals(type)) story = EndnotesPart.class;
		else if (Namespaces.FOOTNOTES.equals(type)) story = FootnotesPart.class;
		else if (Namespaces.COMMENTS.equals(type)) story = CommentsPart.class;
		else return true;
		return story.isInstance(part) && ((org.docx4j.openpackaging.parts.JaxbXmlPart<?>) part).getJaxbElement() != null;
	}
	
	// private void describeDrawing( org.docx4j.wml.Drawing d) {
	//			
	// log.info("In wml.Drawing" );
	//			
	// if ( d.getAnchorOrInline().get(0) instanceof Anchor ) {
	//				
	// log.info(" ENCOUNTERED w:drawing/wp:anchor " );
	// // That's all for now...
	//				
	// } else if ( d.getAnchorOrInline().get(0) instanceof Inline ) {
	//				
	// // Extract
	// w:drawing/wp:inline/a:graphic/a:graphicData/pic:pic/pic:blipFill/a:blip/@r:embed
	//				
	// Inline inline = (Inline )d.getAnchorOrInline().get(0);
	//				
	// Pic pic = inline.getGraphic().getGraphicData().getPic();
	//					
	// if (pic!=null) {
	// log.info("image relationship: " + pic.getBlipFill().getBlip().getEmbed()
	// );
	// }
	//				
	//				
	// } else {
	//				
	// log.info(" Didn't get Inline :(  How to handle " +
	// d.getAnchorOrInline().get(0).getClass().getName() );
	// }
	//			
	// }

}
