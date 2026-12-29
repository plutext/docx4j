package org.docx4j.model.datastorage;

import java.util.LinkedList;
import java.util.Map;

import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Unmarshaller;

import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.traversal.NodeIterator;

/**
 * @author jharrop
 * @since 3.3.0
 */
public class BindingTraverserState {
	
	private static Logger log = LoggerFactory.getLogger(BindingTraverserState.class);
	
	
	LinkedList<Tc> tcStack = new LinkedList<Tc>();
	LinkedList<Tbl> tblStack = new LinkedList<Tbl>();

	/** The first control bind.xslt found which can't be bound as it is; binding fails once the transform ends. */
	BindingTraverserCommonImpl.UnbindableControlException unbindable;
	
	public static void enteredTc(BindingTraverserState btState, NodeIterator nodeIterator) {
		Node n = nodeIterator.nextNode(); //It is never null
		btState.tcStack.push(n == null ? null : unmarshal(n, Tc.class)); // pushed even so, for exitedTc's pop
	}

	public static void exitedTc(BindingTraverserState btState) {
		
		btState.tcStack.pop();
	}
	
    public static void enteredTbl(BindingTraverserState btState, NodeIterator nodeIterator) {
        Node n = nodeIterator.nextNode(); //It is never null
        btState.tblStack.push(n == null ? null : unmarshal(n, Tbl.class)); // pushed even so, for exitedTbl's pop
    }

	private static final String MC_NS = "http://schemas.openxmlformats.org/markup-compatibility/2006";

	/**
	 * The w:tc or w:tbl the transform has entered, as an object (for an XHTML import's width).  A w:sdt directly in
	 * an mc:Choice or mc:Fallback kept whole (docx4j.jaxb.mc.onLoad=preserve, CR-051 phase 2) is bound by the kind
	 * its container asks for (McBranchSdt), as a part's unmarshal binds it, on a copy of the node, since renaming
	 * the control for the unmarshal would change the transform's source; the copy is made only where there is an
	 * mc:AlternateContent.  A plain unmarshal bound such a control as a row control, which failed on a cell or a
	 * paragraph in it; nothing was pushed, and the exit's pop failed the bind (until 17.3.10).  Null where the node
	 * can't be unmarshalled, logged: the stack still matches the exits, and an XHTML import there goes without the
	 * cell's width.
	 */
	private static <T> T unmarshal(Node n, Class<T> type) {
		try {
			if (n instanceof Element
					&& ((Element) n).getElementsByTagNameNS(MC_NS, "AlternateContent").getLength() > 0) {
				Document copy = XmlUtils.neww3cDomDocument();
				Node node = copy.appendChild(copy.importNode(n, true));
				return type.cast(XmlUtils.unmarshal(node, Context.jc, type));
			}
			Unmarshaller u = Context.jc.createUnmarshaller();
			u.setEventHandler(new org.docx4j.jaxb.JaxbValidationEventHandler());
			return type.cast(XmlUtils.unwrap(u.unmarshal(n)));
		} catch (JAXBException | RuntimeException e) {
			log.error("Couldn't unmarshal the " + type.getSimpleName() + " entered: " + e.getMessage(), e);
			return null;
		}
	}

    public static void exitedTbl(BindingTraverserState btState) {
        btState.tblStack.pop();
    }
	
	/**
	 *  Our cache of XPath values, available 
	 *  if ENABLE_XPATH_CACHE = true.
	 *  
	 *  @since 3.3.1
	 */
	private Map<String, String> pathMap;

	protected Map<String, String> getPathMap() {
		return pathMap;
	}

	protected void setPathMap(Map<String, String> pathMap) {
		this.pathMap = pathMap;
	}
	
}
