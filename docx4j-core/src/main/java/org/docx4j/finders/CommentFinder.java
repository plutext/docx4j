package org.docx4j.finders;

import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.XmlUtils;
import org.docx4j.TraversalUtil.CallbackImpl;
import org.docx4j.wml.CommentRangeEnd;
import org.docx4j.wml.CommentRangeStart;
import org.docx4j.wml.R.CommentReference;
import org.jvnet.jaxb.lang.Child;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Finds the comment markers ({@code w:commentRangeStart}, {@code w:commentRangeEnd}, {@code w:commentReference}) in
 * content.  Taking these out doesn't remove a comment: its text and author are in the comments part, and stay in
 * the file.  To remove all of a document's comments, see
 * {@link org.docx4j.model.revisions.CommentRemover#removeAll}.
 */
public  class CommentFinder extends CallbackImpl {
	
	protected static Logger log = LoggerFactory.getLogger(CommentFinder.class);	
	

    List<Child> commentElements = new ArrayList<Child>();

    /**
	 * @return the commentElements
	 */
	public List<Child> getCommentElements() {
		return commentElements;
	}

	@Override
    public List<Object> apply(Object o) {

        if (o instanceof jakarta.xml.bind.JAXBElement /* note this should never happen since it will arrive unwrapped */ 
                && (((JAXBElement)o).getName().getLocalPart().equals("commentReference")
                		|| ((JAXBElement)o).getName().getLocalPart().equals("commentRangeStart")
                		|| ((JAXBElement)o).getName().getLocalPart().equals("commentRangeEnd")	                            		
                		)) {
//        		log.debug(((JAXBElement)o).getName().getLocalPart());
                commentElements.add( (Child)XmlUtils.unwrap(o) );
            } 
        else if ( /* usual case */
        	o instanceof CommentReference || 
            o instanceof CommentRangeStart || 
            o instanceof CommentRangeEnd) {
//        	log.debug(o.getClass().getName());
            commentElements.add((Child)o);
        }
        return null;
    }

}	
